-- BandPlan: Einrichtung einer eigenen Supabase-Datenbank (Fassung 1).
-- Im SQL-Editor des eigenen Projekts einfügen und einmal ausführen. Darf wiederholt werden;
-- vorhandene Daten bleiben dabei erhalten.

grant usage on schema public to anon;

create table if not exists public.member_state (
    room       text        not null check (room ~ '^[0-9a-f]{64}$'),
    member     text        not null check (char_length(member) between 1 and 64),
    data       text        not null check (char_length(data) <= 300000),
    updated_at timestamptz not null default now(),
    primary key (room, member)
);

alter table public.member_state enable row level security;
revoke all on public.member_state from anon, authenticated;

create or replace function public.bp_put(p_room text, p_member text, p_data text)
returns void
language plpgsql
security definer
set search_path = public
as $$
begin
    if (select count(*) from member_state where room = p_room and member <> p_member) >= 50 then
        raise exception 'Zu viele Mitglieder in dieser Band';
    end if;
    insert into member_state (room, member, data, updated_at)
    values (p_room, p_member, p_data, now())
    on conflict (room, member) do update set data = excluded.data, updated_at = now();
    -- Aufräumen: Stände, die ein halbes Jahr nicht erneuert wurden
    delete from member_state where updated_at < now() - interval '180 days';
end;
$$;

create or replace function public.bp_get(p_room text)
returns table (member text, data text)
language sql
stable
security definer
set search_path = public
as $$
    select m.member, m.data from member_state m where m.room = p_room;
$$;

create or replace function public.bp_leave(p_room text, p_member text)
returns void
language sql
security definer
set search_path = public
as $$
    delete from member_state where room = p_room and member = p_member;
$$;

revoke all on function public.bp_put(text, text, text) from public;
revoke all on function public.bp_get(text) from public;
revoke all on function public.bp_leave(text, text) from public;
grant execute on function public.bp_put(text, text, text) to anon;
grant execute on function public.bp_get(text) to anon;
grant execute on function public.bp_leave(text, text) to anon;

create or replace function public.bp_stamp(p_room text)
returns text
language sql
stable
security definer
set search_path = public
as $$
    select coalesce(max(updated_at)::text, '') || '#' || count(*)::text
    from member_state
    where room = p_room;
$$;

revoke all on function public.bp_stamp(text) from public;
grant execute on function public.bp_stamp(text) to anon;

insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('bp-files', 'bp-files', true, 52428800, array['application/octet-stream'])
on conflict (id) do update
    set public = true,
        file_size_limit = 52428800,
        allowed_mime_types = array['application/octet-stream'];

drop policy if exists bp_files_insert on storage.objects;
create policy bp_files_insert on storage.objects
    for insert to anon
    with check (bucket_id = 'bp-files' and name ~ '^[0-9a-f]{64}/[0-9a-f]{32}$');

drop policy if exists bp_files_select_delete on storage.objects;
create policy bp_files_select_delete on storage.objects
    for select to anon
    using (
        storage.allow_only_operation('object.delete_many')
        and bucket_id = 'bp-files' and name ~ '^[0-9a-f]{64}/[0-9a-f]{32}$'
    );

drop policy if exists bp_files_delete on storage.objects;
create policy bp_files_delete on storage.objects
    for delete to anon
    using (
        storage.allow_only_operation('object.delete_many')
        and bucket_id = 'bp-files' and name ~ '^[0-9a-f]{64}/[0-9a-f]{32}$'
    );

create or replace function public.bp_version()
returns integer
language sql
immutable
set search_path = public
as $$ select 1; $$;

revoke all on function public.bp_version() from public;
grant execute on function public.bp_version() to anon;

notify pgrst, 'reload schema';

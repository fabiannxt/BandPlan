-- BandPlan: Ablage für verschlüsselte Stände der Bandmitglieder.
-- Der Server kann die Daten nicht lesen (Ende-zu-Ende-verschlüsselt).
-- Zugriff nur über die Funktionen unten und nur mit der geheimen Raum-Kennung.
-- Niemand kann die Tabelle direkt lesen oder alle Einträge auflisten.

create table if not exists public.member_state (
    room       text        not null check (room ~ '^[0-9a-f]{64}$'),
    member     text        not null check (char_length(member) between 1 and 64),
    data       text        not null check (char_length(data) <= 300000),
    updated_at timestamptz not null default now(),
    primary key (room, member)
);

alter table public.member_state enable row level security;
-- Absichtlich keine Policies: direkter Tabellenzugriff ist gesperrt.
revoke all on public.member_state from anon, authenticated;

-- Eigenen Stand speichern (überschreibt den alten).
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

-- Alle Stände einer Band holen.
create or replace function public.bp_get(p_room text)
returns table (member text, data text)
language sql
stable
security definer
set search_path = public
as $$
    select m.member, m.data from member_state m where m.room = p_room;
$$;

-- Eigenen Stand löschen (beim Verlassen einer Band).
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

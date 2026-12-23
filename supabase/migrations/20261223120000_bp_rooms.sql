-- BandPlan: neue Bands auf dieser Datenbank nur noch mit Gründungscode (abgesprochen am 23.12.2026).
--
-- Reine Ergänzung: Vorhandene Einträge und Dateien werden weder geändert noch gelöscht.
-- Alle Bands, die es jetzt schon gibt, kommen auf die Liste und bleiben dauerhaft freigeschaltet.
-- Ein Code gilt für eine Band und 7 Tage. Erstellen können ihn nur Bands von heute (can_invite).

create table if not exists public.bp_rooms (
    room       text        primary key check (room ~ '^[0-9a-f]{64}$'),
    can_invite boolean     not null default false,
    created_at timestamptz not null default now()
);
alter table public.bp_rooms enable row level security;
revoke all on public.bp_rooms from anon, authenticated;

-- Gespeichert wird nur der Fingerabdruck (SHA-256) eines Codes.
create table if not exists public.bp_codes (
    hash       bytea       primary key,
    expires_at timestamptz not null
);
alter table public.bp_codes enable row level security;
revoke all on public.bp_codes from anon, authenticated;

-- Bestehende Bands: aus den Ständen und (falls ein Stand abgelaufen ist) aus den Dateien.
-- Die Raum-Kennung aus lauter Nullen gehört den automatischen Prüfungen, nicht einer Band.
insert into public.bp_rooms (room, can_invite)
select r, true
from (
    select room as r from public.member_state
    union
    select split_part(name, '/', 1) from storage.objects where bucket_id = 'bp-files'
) x
where r ~ '^[0-9a-f]{64}$' and r <> repeat('0', 64)
on conflict (room) do nothing;

-- Ist diese Band freigeschaltet?
create or replace function public.bp_room_ok(p_room text)
returns boolean
language sql
stable
security definer
set search_path = public
as $$
    select exists (select 1 from bp_rooms where room = p_room);
$$;

-- Zufälligen Gründungscode erstellen. null = diese Band darf keine Codes erstellen.
create or replace function public.bp_code(p_room text)
returns text
language plpgsql
security definer
set search_path = public
as $$
declare
    letters constant text := 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
    raw     bytea := uuid_send(gen_random_uuid());
    code    text := '';
    i       integer;
begin
    if not exists (select 1 from bp_rooms where room = p_room and can_invite) then
        return null;
    end if;
    delete from bp_codes where expires_at < now();
    if (select count(*) from bp_codes) >= 200 then
        raise exception 'Zu viele offene Codes';
    end if;
    -- 12 Zeichen aus rein zufälligen Bytes (Byte 6 und 8 enthalten feste Teile der UUID)
    foreach i in array array[0, 1, 2, 3, 4, 5, 9, 10, 11, 12, 13, 14] loop
        code := code || substr(letters, get_byte(raw, i) % 32 + 1, 1);
    end loop;
    insert into bp_codes (hash, expires_at) values (sha256(convert_to(code, 'UTF8')), now() + interval '7 days');
    return substr(code, 1, 4) || '-' || substr(code, 5, 4) || '-' || substr(code, 9, 4);
end;
$$;

-- Neue Band mit Code freischalten (der Code ist danach verbraucht).
create or replace function public.bp_open(p_room text, p_code text)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare
    clean text := regexp_replace(upper(coalesce(p_code, '')), '[^A-Z0-9]', '', 'g');
begin
    if p_room is null or p_room !~ '^[0-9a-f]{64}$' or p_room = repeat('0', 64) then
        return false;
    end if;
    if exists (select 1 from bp_rooms where room = p_room) then
        return true;
    end if;
    delete from bp_codes where hash = sha256(convert_to(clean, 'UTF8')) and expires_at > now();
    if not found then
        return false;
    end if;
    insert into bp_rooms (room) values (p_room) on conflict (room) do nothing;
    return true;
end;
$$;

-- Eigenen Stand speichern: wie bisher, aber nur in freigeschalteten Bands.
create or replace function public.bp_put(p_room text, p_member text, p_data text)
returns void
language plpgsql
security definer
set search_path = public
as $$
begin
    if not exists (select 1 from bp_rooms where room = p_room)
       -- Platz der automatischen Prüfungen
       and not (p_room = repeat('0', 64) and p_member = 'ci-test' and char_length(p_data) <= 10) then
        raise exception 'Band nicht freigeschaltet (Gründungscode fehlt)';
    end if;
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

-- Fassung der Datenbank-Einrichtung (die App prüft damit eigene Datenbanken).
create or replace function public.bp_version()
returns integer
language sql
immutable
set search_path = public
as $$ select 1; $$;

revoke all on function public.bp_room_ok(text) from public;
revoke all on function public.bp_code(text) from public;
revoke all on function public.bp_open(text, text) from public;
revoke all on function public.bp_version() from public;
grant execute on function public.bp_room_ok(text) to anon;
grant execute on function public.bp_code(text) to anon;
grant execute on function public.bp_open(text, text) to anon;
grant execute on function public.bp_version() to anon;

-- Dateien ebenfalls nur für freigeschaltete Bands (plus eine feste Testdatei der Prüfungen).
-- Lesen und Löschen bleiben unverändert.
alter policy bp_files_insert on storage.objects
    with check (
        bucket_id = 'bp-files' and name ~ '^[0-9a-f]{64}/[0-9a-f]{32}$'
        and (public.bp_room_ok(split_part(name, '/', 1)) or name = repeat('0', 64) || '/' || repeat('0', 32))
    );

-- Kleiner Änderungsstempel einer Band: Die App fragt alle paar Sekunden nur
-- diesen Stempel ab und lädt die Daten nur dann neu, wenn er sich geändert hat.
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

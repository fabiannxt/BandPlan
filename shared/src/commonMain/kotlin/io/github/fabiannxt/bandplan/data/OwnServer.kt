package io.github.fabiannxt.bandplan.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/*
 * Eigene Supabase-Datenbank je Band (abgesprochen 23.12.2026). Ohne Angabe gilt immer die
 * BandPlan-Datenbank. Erlaubt sind nur Adressen der Form https://….supabase.co und nur der
 * öffentliche Schlüssel; der Inhalt bleibt wie überall Ende-zu-Ende-verschlüsselt.
 */

/** Adresse und öffentlicher Schlüssel einer Datenbank. */
@Serializable
data class DbServer(val url: String, val key: String) {
    /** Projekt-Kennung (Teil der Adresse vor „.supabase.co“) */
    val ref get() = url.removePrefix("https://").substringBefore('.')
}

object OwnServer {
    private val REF = Regex("[a-z0-9]{20}")
    private val URL_REF = Regex("https://([a-z0-9]{20})\\.supabase\\.co(?:[/?#].*)?")
    private val DASHBOARD = Regex("https://supabase\\.com/dashboard/project/([a-z0-9]{20})(?:[/?#].*)?")
    private val PUBLISHABLE = Regex("sb_publishable_[A-Za-z0-9_-]{10,200}")
    private val JWT = Regex("eyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+")

    /** Projekt-Adresse, Link aus dem Supabase-Dashboard oder nur die Projekt-Kennung → Adresse, sonst null. */
    fun url(input: String): String? {
        val t = input.trim()
        val ref = REF.matchEntire(t)?.value
            ?: URL_REF.matchEntire(t)?.groupValues?.get(1)
            ?: DASHBOARD.matchEntire(t)?.groupValues?.get(1)
        return ref?.let { "https://$it.supabase.co" }
    }

    /** Geheimer Admin-Schlüssel? Der darf nie in die App oder in eine Einladung. */
    fun isSecretKey(input: String): Boolean {
        val t = input.trim()
        return t.startsWith("sb_secret_") || claim(t, "role").let { it != null && it != "anon" }
    }

    fun isPublicKey(input: String): Boolean {
        val t = input.trim()
        return PUBLISHABLE.matches(t) || (JWT.matches(t) && claim(t, "role") == "anon")
    }

    /** Geprüfte Datenbank oder null, wenn Adresse oder Schlüssel nicht passen. */
    fun of(url: String, key: String): DbServer? {
        val u = url(url) ?: return null
        val k = key.trim()
        if (k.length > 1000 || !isPublicKey(k)) return null
        val server = DbServer(u, k)
        // Alter Schlüssel nennt sein Projekt: muss zur Adresse passen
        if (k.startsWith("eyJ") && claim(k, "ref").let { it != null && it != server.ref }) return null
        return server
    }

    @OptIn(ExperimentalEncodingApi::class)
    private fun claim(jwt: String, name: String): String? {
        if (!JWT.matches(jwt)) return null
        return runCatching {
            val part = jwt.split('.')[1]
            val text = Base64.UrlSafe.decode(part + "=".repeat((4 - part.length % 4) % 4)).decodeToString()
            Json.parseToJsonElement(text).jsonObject[name]?.jsonPrimitive?.content
        }.getOrNull()
    }

    /** Fassung der Einrichtung, die diese App-Version braucht (bp_version). */
    const val VERSION = 1

    /**
     * Einrichtung für den SQL-Editor. Gleich mit `supabase/eigene-datenbank/einrichten.sql`
     * (ein Test prüft das).
     */
    val SETUP_SQL = """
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
""".trimStart()
}

/** Antwort auf „neue Band auf der BandPlan-Datenbank freischalten“. */
enum class OpenResult { OK, NEEDS_CODE, WRONG_CODE, FAILED }

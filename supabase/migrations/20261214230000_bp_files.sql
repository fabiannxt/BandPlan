-- BandPlan: Dateispeicher für Demo-Tonspuren (abgesprochen am 14.12.2026).
-- Die Dateien werden auf dem Handy mit dem Bandschlüssel verschlüsselt; Supabase sieht
-- nur unlesbare Daten. Pfad: Raum-Kennung/zufällige Datei-ID.
--
-- - Lesen nur über die öffentliche Adresse mit genauem Pfad (wer den Pfad nicht kennt,
--   findet die Datei nicht).
-- - Auflisten ist nicht möglich (keine SELECT-Regel).
-- - Nur neue Dateien hochladen; Überschreiben und Löschen sind nicht möglich.
-- - Höchstens 50 MB pro Datei, nur verschlüsselte Daten (application/octet-stream).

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

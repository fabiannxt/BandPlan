-- BandPlan: gelöschte Aufnahmen geben ihren Platz frei (abgesprochen am 16.12.2026).
-- Wird in der App eine Aufnahme (Version) oder ein Song gelöscht, löscht die App die
-- verschlüsselte Datei auch aus dem Speicher.
--
-- Supabase verlangt zum Löschen eine SELECT- und eine DELETE-Regel. Beide gelten NUR für
-- den Löschvorgang selbst (storage.allow_only_operation) und nur für Pfade der Form
-- Raum-Kennung/Datei-ID. Auflisten bleibt damit unmöglich, Überschreiben ebenso.
-- Löschen kann nur, wer den genauen Pfad kennt – und der entsteht aus dem geheimen
-- Bandschlüssel (also nur aktuelle oder ehemalige Bandmitglieder). Lesen kann die Dateien
-- ohne Bandschlüssel niemand.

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

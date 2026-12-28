# BandPlan – Projektregeln

Planungs-App für Bands (Android). Erste Funktionen: eigenes Profil,
Band gründen und einladen, gemeinsamer Kalender zur Probenzeitfindung.
Bauplan: `docs/ARCHITEKTUR.md`.
Alle Prinzipien ausführlich (auch als Vorlage für neue Apps): `docs/PRINZIPIEN.md` –
neue Absprachen dort mit eintragen.
Aktueller Stand, offene Punkte, verworfene Ideen: `docs/OFFEN.md` – immer aktuell halten.

## Datenschutz (nicht verhandelbar)

- Kein Tracking, keine Analytics, keine Werbung,
  keine Crash-Reporting-Dienste, in keiner Form.
- Keine Google Play Services, kein Firebase, keine Google-Bibliotheken
  mit Datenübertragung. Die App muss auf GrapheneOS / LineageOS
  ohne Google-Dienste laufen. (AndroidX ohne Netzwerkzugriff ist erlaubt.)
- Keine Verbindungen zu Drittservern.
  **Abgesprochene Ausnahme (14.12.2026):** `INTERNET`-Berechtigung
  ausschließlich für die bandeigene Supabase-Datenbank
  (Projekt `gyalqpcdlpnljnyfgyoq`, Frankfurt; Tabelle in `supabase/migrations/`).
  Dort liegen nur Ende-zu-Ende-verschlüsselte Stände; Supabase kann nichts lesen.
  Zugriff nur über die Funktionen `bp_get`, `bp_put`, `bp_leave`.
  Kein Supabase-SDK, kein Supabase-Login.
  **Zusätzlich abgesprochen (14.12.2026):** Supabase Realtime (Broadcast) nur für
  das inhaltslose Signal „in Raum X hat sich etwas geändert“. Keine weiteren
  Supabase-Dienste.
  **Zusätzlich abgesprochen (14.12.2026):** Supabase Storage (Bucket `bp-files`) für die
  Tonspuren der Demos. Dateien werden auf dem Handy mit dem Bandschlüssel verschlüsselt,
  Pfad = Raum-Kennung/zufällige ID; nicht auflistbar, nur neue Dateien hochladen,
  kein Überschreiben, max. 50 MB. WAV/FLAC und Dateien über 20 MB werden vorher
  in M4A umgewandelt.
  **Erweitert (21.12.2026):** im selben Bucket, genauso verschlüsselt, auch Audio-Notizen und die
  Songlisten der Musik-Schnittmenge (Titel/Künstler/Spotify-/TIDAL-Kennung, seit 0.17.4 auch
  Cover-Adresse/Länge/ISRC, eine Datei je
  Mitglied und Schnittmenge) – keine Größengrenze durch den Bandstand. Ebenso die Spuren der Songideen.
  **Geändert (16.12.2026):** Löschen ist erlaubt, damit gelöschte Aufnahmen/Songs ihren
  Platz freigeben (Regeln SELECT+DELETE nur für Pfade Raum/Datei-ID; Risiko besprochen:
  (Ex-)Mitglieder mit Bandschlüssel könnten Dateien ihres Raums löschen, nie lesen).
  **Eigene Datenbank je Band (abgesprochen 23.12.2026):** Eine Band kann ein anderes Supabase-Projekt
  nutzen (`Band.server`, beim Gründen gewählt, steckt in der Einladung). Erlaubt nur
  `https://<Projekt>.supabase.co` und nur öffentliche Schlüssel (`OwnServer.of`), dieselben Funktionen und
  dieselbe Verschlüsselung. **Auswahl beim Gründen vorerst ausgeblendet (23.12.2026, gewünscht):**
  `OWN_DB_UI = false` in `ui/CreateBandScreen.kt`; der Code bleibt vollständig, zum Wiedereinschalten nur den
  Schalter umlegen. Neue Bands auf der BandPlan-Datenbank nur mit Gründungscode
  (`bp_rooms`, `bp_code`, `bp_open`); bestehende Bands sind dauerhaft freigeschaltet und dürfen von
  Datenbank-Änderungen nie etwas merken. Ändert sich die Datenbank: Migration **und**
  `supabase/eigene-datenbank/einrichten.sql` + `OwnServer.SETUP_SQL` anpassen, Fassung (`bp_version`) erhöhen.
  **Zusätzlich abgesprochen (14.12.2026):** Spotify Web API und TIDAL API
  (nur nach Anmeldung des Mitglieds, OAuth mit PKCE ohne Secret, ohne SDK)
  für Setlists ↔ Playlists. Zugangsdaten bleiben nur auf dem Handy und kommen
  nicht in die Sicherungsdatei. Album-Cover nur von deren Bild-Servern
  (`*.scdn.co`, `*.spotifycdn.com`, `*.tidal.com`), nur im Arbeitsspeicher.
  **Zusätzlich abgesprochen (17.12.2026):** Benachrichtigungen ohne Push-Dienst: Android
  WorkManager (AndroidX) holt im eingestellten Abstand
  (Standard 30 min, mindestens 15) dieselben verschlüsselten Stände; der Text entsteht auf dem
  Gerät. Sind Benachrichtigungen aus, wird im Hintergrund **gar nicht** nachgeschaut.
  Kein Vordergrunddienst, kein Google/FCM, kein UnifiedPush.
  **Ausnahme Paare (abgesprochen 28.12.2026):** Gibt es ein Paar (`Band.pair`), gleicht Android dessen Playlists mit
  Spotify/TIDAL auch im Hintergrund ab (WorkManager, `PairWorker`), unabhängig von den Benachrichtigungen: Standard
  30 min, wählbar 15/30/60/aus. Erst die kleine Abfrage „geändert?“, Songs nur bei Änderungen. Bands bleiben, wie sie sind.
  Zugänge beider Personen liegen nur auf diesem Gerät; der Partner (`MemberState.local`) steht nie auf dem Server
  (nur seine Songlisten der Schnittmenge, verschlüsselt wie bei allen).
  **Ausnahme Wiedergabe (abgesprochen 17.12.2026):** Ein Wiedergabe-Dienst (Android
  `mediaPlayback`, AndroidX Media) zeigt die Abspiel-Benachrichtigung – nur solange eine
  eigene Aufnahme läuft oder pausiert ist. Wegwischen aus „Zuletzt verwendet“ = Stopp.
  **Zusätzlich abgesprochen (17.12.2026), Windows-App:** eine Anfrage an `api.github.com`
  (neuestes Release dieses Repos); eine neuere MSI wird erst nach Bestätigung („Jetzt
  aktualisieren“) von den eigenen GitHub-Releases geladen und installiert. Keine Band-Daten an GitHub.
  **Erweitert (21.12.2026, gewünscht):** auch die Android-App fragt beim Öffnen `api.github.com`,
  ob es eine neuere Version gibt (beide höchstens einmal pro Stunde) und zeigt einen Hinweis;
  heruntergeladen wird nur, wenn man auf „Herunterladen“ tippt (Browser, eigene GitHub-Releases).
  **Zusätzlich abgesprochen (18.12.2026), nur Windows-App:** eigener Kalender über einen
  Outlook-Abo-Link (ICS), nur lesen, nur von `outlook.office365.com`, `outlook.live.com`,
  `outlook.office.com`; der Link bleibt nur auf dem PC. Spotify/TIDAL-Anmeldung am PC über eine
  lokale Rücksprung-Adresse `http://127.0.0.1:43117/auth/…` (nur auf dem PC erreichbar).
  **Zusammen aufnehmen (abgesprochen 28.12.2026):** drei Ausnahmen, alle nur während einer Sitzung, die man selbst
  startet oder der man selbst beitritt:
  1. **Direkte Verbindung** der Geräte im selben WLAN/Hotspot (Anschluss 43118, `together/Lan.kt`), mit dem
     Bandschlüssel verschlüsselt (`Channel`). Gesucht wird nur im eigenen WLAN, nur solange die Seite offen ist.
  2. **Mikrofon-Dienst** (Android `microphone`, `RecordingService`) mit sichtbarer Benachrichtigung, damit die
     Aufnahme bei gesperrtem Bildschirm weiterläuft. Endet mit der Sitzung.
  3. **Verschlüsselte Nachrichten über Supabase Realtime** (`Realtime.sendText`: Angebot, Anmeldung, Start, Stopp),
     sparsam. Das Signal „etwas hat sich geändert“ bleibt inhaltslos.
  Aufnahmen bleiben auf den Geräten; hochgeladen wird erst bei „Behalten“ (Ausnahme: Ohne gemeinsames WLAN geht die
  Spur verschlüsselt über `bp-files` zum leitenden Gerät und wird danach gelöscht). Der Vorlauf bleibt im
  Arbeitsspeicher und ist anfangs aus.
  **Microsoft Graph verworfen (21.12.2026):** Die Besitzerin will keine Azure-Registrierung
  (Kreditkarte). Outlook nur über den Abo-Link (lesen).
- So wenige Berechtigungen wie möglich; jede im Manifest mit Kommentar begründen.
- Daten bleiben lokal auf dem Gerät. `allowBackup="false"`
  + `data_extraction_rules.xml`; die App sichert selbst (Datei).
- Vom Kalender wird nur „belegt von–bis“ geteilt, nie Titel, Ort oder Grund.
- Persönliche Daten nie in Logs, Absturzmeldungen, Dateinamen
  oder Testdaten aus echten Exporten. Testdaten immer künstlich erzeugen.
  Echte Exporte der Besitzerin nie ins Repository.
- Der Signaturschlüssel kommt nie ins Repository.
- **Keine GitHub-Erwähnungen (17.12.2026):** In Texten, die auf GitHub erscheinen (Release-
  Notizen, Commit-Nachrichten), nie ein nacktes `@Wort` schreiben – GitHub hält das für ein
  fremdes Konto, benachrichtigt es und zeigt es als „Contributor“. Im CHANGELOG `@Name` immer in
  Backticks; `release.yml` setzt das zusätzlich automatisch um.

## Arbeitsweise

- Quellcode offen.
- Immer `CHANGELOG.md` pflegen (verständliche Sprache, mit Datum).
- Bei jedem Release `docs/UEBERGABE.md` mitpflegen.
- Die Besitzerin ist eher Laie: Entscheidungen kurz und verständlich erklären
  und ihr die Programmierarbeit abnehmen.
- **Frage ≠ Auftrag (abgesprochen 17.12.2026):** Programmiert wird nur, was die Besitzerin
  ausdrücklich als Funktion/Änderung wünscht. Stellt sie nur eine Frage („passiert X, wenn …?“),
  erst beantworten (gern mit Vorschlag) und **auf ihr Ok warten** – nichts auf Vermutung umsetzen.
- Bei einem Auftrag gilt: Gibt es eine klare Empfehlung, keine Auswahlfrage stellen:
  Empfehlung nennen und umsetzen. Fragen nur, wenn es wirklich ihre Entscheidung ist.
- Sprache: Texte in der App auf Deutsch, in der Du-Form.
- Testen: Bei jeder Änderung Build und Unit-Tests.
  Vor jedem Release ein Emulator-Durchlauf.
  Neue Bildschirme bekommen dabei eigene Testschritte.
- **So sparsam und effizient wie möglich (bekräftigt 21.12.2026, gilt für alle Anfragen):**
  - Claude-Token: nur die Dateien/Abschnitte lesen, die für die Aufgabe nötig sind (erst `grep`, dann
    gezielt), nichts doppelt lesen, kurze Antworten, keine Unter-Agenten.
  - GitHub-Minuten: Änderungen sammeln und mit **einem** Push nach `main` bringen; Logik vorher lokal
    prüfen (siehe `docs/OFFEN.md`, Hinweise). Keine zusätzlichen CI-Läufe auf Nebenzweigen, außer bei
    großen, riskanten Umbauten. Reine Doku-Änderungen lösen keine CI aus.
  - **Tests ja, Release nein (geklärt 22.12.2026):** Nach dem Programmieren die Testläufe (CI auf `main`)
    abwarten – ein einziger wartender Befehl – und Fehler beheben. Releases nur anstoßen: nie warten,
    nie nachschauen, keine geplanten Nachschauen. Die Besitzerin meldet sich, wenn etwas fehlschlägt.
- **Ziehen und Ablegen am PC (22.12.2026):** Alles, was man am PC hochladen oder als Datei wählen kann,
  muss auch per Drag-and-drop gehen (`Modifier.dropFiles`) – bei jeder neuen Upload-Stelle mitbauen.
- Auf sinnvolle und schöne Zeilenumbrüche achten.
- **Android und Windows immer auf demselben Stand (geändert 18.12.2026):** Das iPhone ist
  eingestellt (iPhone-App, -Prüfung, -Release, SideStore entfernt – gewünscht). Jede Funktion
  wird für Android **und** Windows umgesetzt (Gemeinsames in `shared/`), soweit am PC sinnvoll.
  Am PC gibt es keine Benachrichtigungen (abgesprochen). Die Windows-App ist vollwertig;
  ein PC kann beim Start als „Zweitgerät nur für Demos“ beitreten.
  **Release Windows wird NICHT automatisch gestartet** – nur wenn die Besitzerin es sagt.
- **Benachrichtigungen mitdenken (abgesprochen 21.12.2026):** Bei jeder neuen Funktion überlegen,
  welche Neuigkeit/Benachrichtigung sinnvoll ist (`Notifier.items`, Neuigkeiten-Seite), und sie
  gleich mit einbauen.
- **„Neu in BandPlan“ pflegen (abgesprochen 21.12.2026):** Jede neue Funktion bekommt einen Eintrag
  in `data/AppNews.kt` (Version, Wichtigkeit 1–3, Titel, ein Satz wie benutzen). Die Version im
  Eintrag = die kommende Release-Version; `versionName` in `app/build.gradle.kts` steht schon auf
  dieser Version, damit die Besitzerin es in Android Studio sieht – beim Release dann nicht noch
  einmal erhöhen.
- **Anleitungen pflegen (abgesprochen 21.12.2026):** „Funktionen kennenlernen“ (ⓘ auf der
  Startseite, `ui/Guides.kt`) laufend aktuell halten: jede neue Funktion bekommt eine Anleitung
  (was ist das, Schritte, „Ausprobieren“-Ziel); ändert sich die Bedienung, Schritte anpassen.
  **Ebenso (21.12.2026):** die Info-Knöpfe (i) auf den einzelnen Seiten und die Einführungen
  (Onboarding) bei jedem neuen oder geänderten Feature mitpflegen – nie veraltet ausliefern.
- **„Neu in BandPlan“ nur das Wichtigste (21.12.2026):** Angezeigt wird nur Wichtigkeit 3
  (höchstens 4 Einträge). Wichtigkeit 3 nur für Dinge, die Nutzer wirklich bemerken und benutzen –
  keine Fehlerbehebungen, Feinschliff oder Technik.
- **Ähnliche Stellen vorschlagen (abgesprochen 17.12.2026):** Wünscht die Besitzerin eine
  Funktion (z. B. Wischen), nennen, wo sie sonst noch sinnvoll wäre – sie entscheidet.
- **Keine bestehende Funktion entfernen**, solange die Besitzerin das nicht ausdrücklich
  sagt – auch nicht beim Umbauen oder Aufräumen. Vor jedem Commit im Diff prüfen,
  ob etwas Bedienbares wegfällt.
- Während der Entwicklung können diese Regeln nach Absprache angepasst werden.

## Release

- GitHub-Secrets: `BANDPLAN_KEYSTORE_BASE64`, `BANDPLAN_KEYSTORE_PASSWORD`,
  `BANDPLAN_KEY_ALIAS`, `BANDPLAN_PASSWORD`.
- Zwei getrennte Releases, beide von Hand (Actions → … → Run workflow auf `main`,
  oder `gh workflow run release.yml` bzw. `release-windows.yml`):
  - **Release Android** (`release.yml`): baut, testet im Emulator, signiert, legt
    Versions-Tag und Release mit APK an.
  - **Release Windows** (`release-windows.yml`): baut die Windows-App auf dem Stand des neuesten
    Android-Releases, prüft sie auf dem Windows-Rechner von GitHub (Selbsttest, Fenstertest) und
    hängt die MSI an dieses Release. **Nur auf ausdrücklichen Wunsch** („Windows-Release“,
    „beide“).
- Wenn die Besitzerin „jetzt neues release“ schreibt:
  Versionsnummer erhöhen, `CHANGELOG.md` und `docs/UEBERGABE.md` pflegen,
  **Release Android** starten. **Release Windows** nur, wenn sie es ausdrücklich sagt.
  In Android Studio muss sie nichts tun.
- **Ablauf bei allen Releases (geändert 22.12.2026):** Nur anstoßen, nicht warten, nicht prüfen, keine
  Nachschau. Android und Windows zusammen mit einem Befehl:
  `gh workflow run release.yml -f windows=true` (Windows startet nach Android von selbst). Beim
  Anstoßen gleich die kurze Liste der Änderungen schicken. Meldet die Besitzerin einen Fehler: beheben
  und neu starten, nach 3 Fehlversuchen berichten.
- **Testbarer Stand immer auf `main` (abgesprochen 21.12.2026):** Nebenzweige sind erlaubt, wenn
  sinnvoll – aber alles Fertige kommt sofort nach `main`; die Besitzerin testet in Android Studio
  immer `main`. CI (Android + Windows-Tests) läuft bei jedem Push auf `main`. Release nur, wenn sie
  es sagt – und nur für die Systeme, die sie nennt.
- **CI-Stand von der Besitzerin:** Schickt sie einen Screenshot/Text vom Actions-Stand, darauf
  reagieren (Fehler beheben) und die geplanten Nachschauen prüfen: überholte löschen,
  nötige anpassen oder neu anlegen.
- Die letzte Änderung vor einem Android-Release darf nicht `.github/workflows/` betreffen
  (GitHub verweigert dann den Versions-Tag) – notfalls erst CHANGELOG nachziehen.

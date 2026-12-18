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
  **Geändert (16.12.2026):** Löschen ist erlaubt, damit gelöschte Aufnahmen/Songs ihren
  Platz freigeben (Regeln SELECT+DELETE nur für Pfade Raum/Datei-ID; Risiko besprochen:
  (Ex-)Mitglieder mit Bandschlüssel könnten Dateien ihres Raums löschen, nie lesen).
  **Zusätzlich abgesprochen (14.12.2026):** Spotify Web API und TIDAL API
  (nur nach Anmeldung des Mitglieds, OAuth mit PKCE ohne Secret, ohne SDK)
  für Setlists ↔ Playlists. Zugangsdaten bleiben nur auf dem Handy und kommen
  nicht in die Sicherungsdatei. Album-Cover nur von deren Bild-Servern
  (`*.scdn.co`, `*.spotifycdn.com`, `*.tidal.com`), nur im Arbeitsspeicher.
  **Zusätzlich abgesprochen (17.12.2026):** Benachrichtigungen ohne Push-Dienst: Android
  WorkManager (AndroidX) bzw. iPhone-Hintergrundaktualisierung holen im eingestellten Abstand
  (Standard 30 min, mindestens 15) dieselben verschlüsselten Stände; der Text entsteht auf dem
  Gerät. Sind Benachrichtigungen aus, wird im Hintergrund **gar nicht** nachgeschaut.
  Kein Vordergrunddienst, kein Google/FCM, kein UnifiedPush.
  **Ausnahme Wiedergabe (abgesprochen 17.12.2026):** Ein Wiedergabe-Dienst (Android
  `mediaPlayback`, AndroidX Media) zeigt die Abspiel-Benachrichtigung – nur solange eine
  eigene Aufnahme läuft oder pausiert ist. Wegwischen aus „Zuletzt verwendet“ = Stopp.
  **Zusätzlich abgesprochen (17.12.2026), nur Windows-App:** höchstens einmal am Tag eine
  Anfrage an `api.github.com` (neuestes Release dieses Repos); eine neuere MSI wird erst nach
  Bestätigung („Jetzt aktualisieren“) von den eigenen GitHub-Releases geladen und installiert.
  Keine Band-Daten an GitHub.
  **Zusätzlich abgesprochen (18.12.2026), nur Windows-App:** eigener Kalender über einen
  Outlook-Abo-Link (ICS), nur lesen, nur von `outlook.office365.com`, `outlook.live.com`,
  `outlook.office.com`; der Link bleibt nur auf dem PC. Spotify/TIDAL-Anmeldung am PC über eine
  lokale Rücksprung-Adresse `http://127.0.0.1:43117/auth/…` (nur auf dem PC erreichbar).
  Geplant und freigegeben, noch nicht gebaut: Microsoft Graph (`login.microsoftonline.com`,
  `graph.microsoft.com`) – Termine lesen; beim Eintragen einer Probe nur Zeitraum + Titel
  „Probe“ an Microsoft, sonst nichts.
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
- Sparsam sein, sowohl bei Claude-Token als auch bei GitHub-Minuten
  (CI nur bei Push auf `main` und beim Release, Caches nutzen).
- Auf sinnvolle und schöne Zeilenumbrüche achten.
- **Android und iPhone immer auf demselben Stand (abgesprochen 16.12.2026):** Jede Funktion
  wird für beide umgesetzt – Gemeinsames in `shared/`, Gerätefunktionen jeweils für Android
  *und* iPhone. Nur Prüfen und Veröffentlichen sind getrennt (siehe „iPhone-Test“ unten).
  **Ausnahme Windows (abgesprochen 17.12.2026):** Eine Windows-App kann vorerst nur Demos
  (hören, hochladen); der PC tritt als eigenes Mitglied bei. Sie muss nicht alles können.
  **Abgesprochen 17.12.2026:** Was die Windows-App betrifft (Demos, Gemeinsames, Bedienung),
  wird **automatisch auch für Windows** umgesetzt und mitgeprüft – ohne Nachfrage.
  **Release Windows wird NICHT automatisch gestartet** – auch nicht nach einem Android-Release
  mit Änderungen für Windows. Nur wenn die Besitzerin es ausdrücklich sagt.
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
  oder `gh workflow run release.yml` bzw. `release-iphone.yml`):
  - **Release Android** (`release.yml`): baut, testet im Emulator, signiert, legt
    Versions-Tag und Release mit APK an.
  - **Release iPhone** (`release-iphone.yml`): baut die iPhone-App auf dem Stand des
    **neuesten Android-Releases**, prüft sie im iPhone-Simulator, hängt die IPA an dieses
    Release und aktualisiert die SideStore-Quelle (mit allen Änderungen seit der letzten
    iPhone-Version). So sind beide danach auf demselben Stand.
  - **Release Windows** (`release-windows.yml`, abgesprochen 17.12.2026): baut die
    Windows-App (nur Demos) auf dem Stand des neuesten Android-Releases, prüft sie auf dem
    Windows-Rechner von GitHub (Selbsttest, Fenstertest) und hängt die MSI an dieses Release.
    **Nur auf ausdrücklichen Wunsch** („Windows-Release“, „alle“), nie automatisch
    (abgesprochen 17.12.2026). Nachschau nach ca. 15 min.
- Wenn die Besitzerin „jetzt neues release“ schreibt:
  Versionsnummer erhöhen, `CHANGELOG.md` und `docs/UEBERGABE.md` pflegen,
  **Release Android** starten. **Release iPhone** nur, wenn sie es ausdrücklich sagt
  („iPhone-/Apple-Release“, „beide“). In Android Studio muss sie nichts tun.
- **Ablauf bei allen Releases (abgesprochen 16.12.2026):** Nicht warten, sondern
  weiterarbeiten und per geplanter Nachschau (send_later) prüfen – Android nach 5 min,
  dann alle 5 min; iPhone nach ca. 45 min, dann alle 20 min (geändert 16.12.2026:
  so wenige Nachschauen wie möglich, spart Claude-Kontingent). Fertig → Besitzerin kurz
  benachrichtigen, **immer mit einer kurzen Liste, was sich in diesem Release geändert hat**
  (abgesprochen 17.12.2026). Fehlgeschlagen → selbst beheben und automatisch neu starten; nach
  3 Fehlversuchen aufhören und sie über den Stand informieren (was schiefging, was
  versucht wurde).
- **iPhone-Test nur auf Wunsch (abgesprochen 17.12.2026):** Neue Funktionen werden weiter für
  Android, iPhone und ggf. Windows programmiert. Android und Windows werden sofort geprüft
  (CI bei jedem Push), **auf das iPhone wird dabei nicht gewartet.** Die iPhone-Prüfung
  (Workflow „iPhone“, `ios.yml`) läuft nicht mehr bei jedem Push, sondern nur, wenn die
  Besitzerin „iPhone-Test“ / „Apple-Test“ sagt (`gh workflow run ios.yml`): dann wird alles seit
  dem letzten iPhone-Test auf einmal geprüft (voller Durchlauf mit Simulator). Nachschau nach
  ca. 20 min, Fehler beheben und neu starten. Welche Änderungen noch ungeprüft sind, steht in
  `docs/OFFEN.md`. Der Release iPhone prüft ohnehin selbst noch einmal.
- **CI-Stand von der Besitzerin:** Schickt sie einen Screenshot/Text vom Actions-Stand, darauf
  reagieren (Fehler beheben) und die geplanten Nachschauen prüfen: überholte löschen,
  nötige anpassen oder neu anlegen.
- Die letzte Änderung vor einem Android-Release darf nicht `.github/workflows/` betreffen
  (GitHub verweigert dann den Versions-Tag) – notfalls erst CHANGELOG nachziehen.

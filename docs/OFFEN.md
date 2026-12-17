# Offene Punkte und Arbeitsstand

Kurzer Stand für die Weiterarbeit in einem neuen Chat.
Bitte bei jeder Änderung aktuell halten (Erledigtes löschen).

Stand: 17.12.2026

## Offen

- **Windows-App 0.14.0 (fertig 17.12.2026, nur Demos):** Android 0.14.0 und die
  Windows-MSI hängen am Release v0.14.0. Auf GitHub automatisch geprüft (Selbsttest,
  Fenstertest), **am echten PC noch nicht ausprobiert** → Rückmeldung der Besitzerin
  abwarten (Testschritte 143–152 in `docs/TESTSCHRITTE.md`). Ton über FFmpeg in der App
  statt Windows Media Foundation (zuverlässiger ohne eigenen Windows-PC; ihr erklärt).
- **iPhone-Release 0.14.0 noch nicht gemacht** (nur auf ausdrücklichen Wunsch): Bevor der
  PC einer Band beitritt, sollten alle Handys 0.14.0 haben, sonst warten ältere Versionen
  bei Proben auf die Zustimmung des PCs. Gibt es iPhones in der Band → iPhone-Release
  empfehlen.
- **Benachrichtigungen umgesetzt (17.12.2026, auf `main`, noch nicht veröffentlicht):**
  Hintergrund-Abfrage (Android WorkManager, iPhone BGAppRefreshTask), Abstand einstellbar
  (Standard 30 min), aus = keine Abfrage. Standard an: neue Songs, Erwähnungen; alles andere
  aus, aber einschaltbar. Im App-Design (BP-Symbol, Signalfarbe), Knopf
  „Test-Benachrichtigung“ (5 s verzögert). Am echten Handy noch nicht ausprobiert
  (Testschritte 153–158). iPhone-Teil (BGTaskScheduler, UNUserNotificationCenter) nur per
  CI gebaut – iPhone-Prüfung für dacf777 lief am 17.12. um 08:45.
  iPhone: Antippen öffnet nur die App (nicht die Stelle).
- **iPhone-Fehler gefunden (17.12.2026, behoben auf `main`):** Erwähnungen (@Name) nutzten
  einen regulären Ausdruck mit `\p{L}`, den das iPhone nicht kennt → Absturzgefahr bei Songs
  mit Kommentaren/Notizen anderer (seit 0.13.0). Jetzt ohne Regex. iPhone-Release empfohlen.
- **Windows-Fehler „Name der Spur bearbeiten geht nicht“:** Ursache unklar, nachgefragt,
  was genau passiert. (Fenster war evtl. höher als der Bildschirm – jetzt angepasst.)
- **0.15.0 ist veröffentlicht (17.12.2026):** Android, iPhone (SideStore) und Windows.
- Zweig `windows` (Entwicklung) liegt noch auf GitHub; Löschen ist aus der
  Claude-Umgebung nicht erlaubt. Kann die Besitzerin auf GitHub löschen, schadet aber nicht.
- **Kalender bei Paul** (Pixel 10, Google Kalender, „keine Kalender gefunden“):
  Vorschläge sind gegeben, wir warten auf seine Zeile „Diagnose: …“
  (Mein Kalender → Aktualisieren).

- **Noch nicht veröffentlicht (auf `main` seit 17.12.2026 ~10:55):** Wiedergabe bei geschlossener
  App (Android `PlaybackService`, iPhone `IosNowPlaying`; Wegwischen = Stopp) und Windows-Updates.
  Workflows auf aktuelle Bausteine gehoben (Releases damit noch nicht gelaufen – beim nächsten
  Release genau hinsehen).
- **Als Nächstes (von der Besitzerin, „hat Zeit bis die Releases fertig sind“):**
  - **Bug Mischpult:** bei 8 Spuren gleichzeitig spielte manchmal eine Spur stark abgehackt
    (nach Neustart eine andere); einzeln angespielt alles normal. Vermutung: Nachstellen
    (`MixPlayer.tick`, Abstand > 120 ms → seekTo) springt bei einer Spur immer wieder.
  - **Abspiel-Leiste auch auf der Song-Seite** zeigen, wenn etwas läuft (bisher dort ausgeblendet).
- **Windows-Updates (17.12.2026, auf `main`):** Abfrage bei GitHub höchstens 1×/Tag,
  Installation nur nach Bestätigung; neue Ausnahme in CLAUDE.md. Wirkt ab der ersten Windows-
  Version, die es enthält (0.16.0) – 0.14/0.15 muss man noch einmal von Hand aktualisieren.

## Bewusst nicht umgesetzt (von der Besitzerin abgelehnt)

- Suche in der App.
- Foto zu Text (Noten/Texte abfotografieren).
- Vordergrunddienst (Dauer-Symbol) für den Abgleich im Hintergrund.
  (Benachrichtigungen selbst sind seit 17.12.2026 gewünscht, siehe oben.)

## Hinweise für die Arbeit

- Vor Spotify-/Tidal-Funktionen und vor Änderungen an Abfrage-Häufigkeiten
  die Besitzerin fragen.
- Keine lokale Android-Umgebung: Bauen und Testen läuft über GitHub Actions.
  Supabase ist aus der Claude-Umgebung nicht erreichbar, Datenbanktests laufen in CI.
- Mac von GitHub: `macos-26` (Standard seit 16.12.2026). Auf `macos-15` gab es am
  16.12. stundenlang keine freien Macs, `macos-14` gibt es nicht mehr.
  Ob ein Mac frei ist, zeigt sich nach höchstens 15 Minuten.
- Statusabfragen mit `gh` nur über REST (`gh api …`), GraphQL ist gesperrt
  (`gh release view` geht nicht).
- Windows-App: Code in `shared/src/desktopMain` (+ `desktopApp/` nur Verpackung).
  Linux-Tests brauchen `libpulse0` (FFmpeg). Gradle und Maven Central sind aus der
  Claude-Umgebung nicht erreichbar → Bauen nur über GitHub Actions; Testberichte
  (Artefakte) lassen sich nicht herunterladen, Fehler deshalb im Protokoll ausgeben.
- Neue `UiActions`-Methoden auch in `app/.../Previews.kt` (Platzhalter) ergänzen.

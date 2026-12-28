# BandPlan – Bauplan

## Überblick

```
Handy A ──┐                          ┌── Handy B
          │  verschlüsselt (AES)     │
          └──► Supabase-Datenbank ◄──┘
               (Frankfurt, eigenes Projekt)
               speichert nur unlesbare Stände
```

## App (Android, Kotlin, Jetpack Compose)

- **Profil statt Konto:** Name und Profilbild werden auf dem Handy angelegt.
  Es gibt kein zentrales Konto und kein Passwort. Jedes Handy bekommt eine
  zufällige Geräte-ID.
- **Band gründen:** Die App erzeugt einen zufälligen Band-Schlüssel (256 Bit).
- **Einladen:** Der Einladungslink enthält Bandname und Band-Schlüssel
  (`bandplan://beitreten?...`). Er wird über das normale Teilen-Menü
  verschickt (Messenger, E-Mail). Wer den Link öffnet, ist in der Band.
  Eine Person kann in mehreren Bands sein und selbst Bands gründen.
- **Kalender lesen:** nur wenn das Mitglied auf „Meinen Kalender laden und
  teilen“ tippt. Dann wird über den Android-Kalenderspeicher
  (`CalendarContract`) gelesen, nur Lesen. Die Termine (mit Titel) bleiben auf
  dem Handy, die belegten Zeiten (ohne Titel) gehen an die Bands. Den Stand
  der anderen sieht jedes Mitglied jederzeit. Dort landen Google-, Samsung- und DAVx⁵-Kalender.
  Jede Person wählt, welche Kalender zählen (z. B. ohne „Geburtstage“).
  Termine mit Status „frei“ blockieren nicht.
- **Geteilt wird nur:** Name, Profilbild und Liste „belegt von–bis“
  für die nächsten 8 Wochen.
- **Gemeinsamer Kalender:** Wochenansicht in 30-Minuten-Schritten.
  Grün = alle frei. Rot = jemand kann nicht, mit Namen dazu.
- **Eigener Kalender:** Wochenansicht der eigenen Termine (mit Titeln,
  nur auf dem eigenen Handy).
- **Speicher:** JSON-Dateien im privaten App-Ordner.
  Sicherung und Wiederherstellung als Datei über den System-Dateidialog
  (keine Speicher-Berechtigung nötig).

### Berechtigungen

| Berechtigung     | Grund                                                 |
|------------------|-------------------------------------------------------|
| `READ_CALENDAR`  | Eigene belegte Zeiten lesen                           |
| `WRITE_CALENDAR` | Nur nach Zustimmung: feste Proben eintragen/löschen   |
| `INTERNET`      | Nur Verbindung zur bandeigenen Datenbank      |
| `RECORD_AUDIO` | Aufnehmen, nur nach Antippen |
| `FOREGROUND_SERVICE_MICROPHONE`, `WAKE_LOCK`, `ACCESS_NETWORK_STATE` | „Zusammen aufnehmen“, nur während einer Sitzung |

### Bibliotheken

Nur quelloffen und ohne Google-Datenübertragung:
AndroidX/Compose, kotlinx.serialization, OkHttp.
Verschlüsselung mit dem in Android eingebauten `javax.crypto` (AES-GCM).

## Gemeinsamer Teil für Android und Windows (`shared/`)

Seit Dezember 2026 liegt alles ohne Gerätebezug im Modul
`shared` (Kotlin Multiplatform, Ziele: Android und `jvm("desktop")` für Windows):
Datenmodell, Setlists, Demos, Proben, Rollen, Raum, Transponieren, Tabs,
Verschlüsselung (`Crypto`), Einladungslinks, Speichern (`Store`), Abgleich (`Sync`),
Sofort-Signal (`Realtime`), Tonspuren-Speicher (`FileStore`) und Spotify/Tidal (`Music`).
Gerätespezifisches steckt hinter `expect`/`actual`: `Platform` (Zufall, SHA-256, AES-GCM),
`Sign` (ECDSA), `Net` (HTTP und WebSocket; Android: OkHttp), `LocalFiles` (Dateien),
`sleepMs`, `countryCode`. Sperren über `kotlinx.atomicfu`, Zeitgeber über Coroutinen.
Oberfläche: alle Bildschirme in `shared/…/ui` (Compose Multiplatform). Gerätefunktionen
für die Oberfläche in `PlatformUi` (Dateiauswahl, Fotos, Berechtigung, Zurück, Bildschirm an,
Abspielen, Bilder) und `Dates` (Datum/Uhrzeit auf Deutsch, kotlinx-datetime).
Steuerung: `AppCore` (gemeinsam) setzt `UiActions` um und bekommt Gerätefunktionen über
`AppPlatform` (Kalender über `CalendarAccess`, Tonspuren vorbereiten, Dateien, Teilen, Links).
Android-App: `BandPlanApp` erzeugt `AppCore` mit `AndroidPlatform`, `CalendarReader`, `Audio`;
`MainActivity` zeigt `AppRoot` und steuert den Abgleich-Takt. Dazu die Vorschauen.
Formate sind auf allen Systemen gleich; `CompatTest` prüft das gegen die alte Android-Umsetzung.
`CrossPlatformTest` (commonTest) enthält feste Prüfwerte aus der Android-Krypto und läuft für
Android und Windows.
Die CI prüft mit `compileCommonMainKotlinMetadata`, dass im gemeinsamen Teil
keine reinen Java-/Android-Funktionen landen.

## Rollen

- Jedes Handy hat ein eigenes Schlüsselpaar für digitale Unterschriften
  (ECDSA P-256, in Android eingebaut). Der öffentliche Teil wird mit der
  Band geteilt, der geheime bleibt auf dem Handy.
- Der **Gründer** steht fest: Sein öffentlicher Schlüssel steckt in jeder
  Einladung.
- **Co-Gründer** werden durch unterschriebene Ernennungen bestimmt. Eine
  Ernennung gilt nur, wenn sie über eine Kette bis zum Gründer zurückführt.
- Die gemeinsamen Band-Einstellungen (Name, Bild, Ernennungen, entfernte
  Mitglieder, aufgelöst) liegen verschlüsselt im Platz `_band` und werden nur
  übernommen, wenn sie von Gründer oder Co-Gründer unterschrieben und neuer
  sind. „Aufgelöst“ zählt nur mit Unterschrift des Gründers.
- Einschränkung: Wer entfernt wurde, kennt den Band-Schlüssel noch. Die Apps
  der anderen zeigen die Person nicht mehr an; ein Schlüsselwechsel ist für
  später möglich.

## Supabase-Datenbank (`supabase/`)

- Eigenes kostenloses Supabase-Projekt in Frankfurt. Die Tabelle wird über
  `supabase/migrations/` angelegt; Supabase übernimmt Änderungen beim Push
  auf `main` automatisch (GitHub-Verbindung).
- Pro Band und Mitglied ein Eintrag: Raum-Kennung, Mitglieds-ID,
  verschlüsselter Stand. Supabase kann den Inhalt nicht lesen.
- Die App spricht nur drei Funktionen an: `bp_put` (eigenen Stand speichern),
  `bp_get` (Stände einer Band holen), `bp_leave` (eigenen Stand löschen).
  Direkter Zugriff auf die Tabelle ist gesperrt, niemand kann alles auflisten.
- Kein Supabase-SDK, kein Login: einfache HTTPS-Aufrufe mit OkHttp.
- **Sofort-Abgleich:** Solange die App sichtbar ist, hält sie eine
  Realtime-Verbindung (WebSocket, Broadcast) zu Supabase. Nach jedem Schreiben
  schickt sie ein inhaltsloses Signal „geändert“ an den Kanal der Band
  (Kanalname = Raum-Kennung); die anderen holen daraufhin die Daten.
  Als Sicherheitsnetz fragt die App zusätzlich einmal pro Minute den kleinen
  Änderungsstempel `bp_stamp` ab.
- Stände, die 180 Tage nicht erneuert wurden, werden gelöscht.
- Kostenlose Projekte pausieren nach einer Woche ohne Nutzung.
  Supabase warnt vorher per E-Mail; dann im Dashboard wieder starten.

## Eigene Datenbank je Band und Gründungscode (seit 0.18.0)

- `Band.server` (`DbServer`: Adresse, öffentlicher Schlüssel); `null` = BandPlan-Datenbank. `Sync`, `FileStore`
  und `RealtimeHub` wählen je Band die richtige. Bands auf der BandPlan-Datenbank werden zuerst abgeglichen.
  `AppData.roomServers` merkt die Datenbank auch nach dem Verlassen (ausstehende Datei-Löschungen).
- Einladung dafür: `bandplan://eigene-db?…&s=Projekt&a=Schlüssel`. Ältere Versionen erkennen sie absichtlich nicht.
  **Auswahl beim Gründen ist seit 0.18.1 ausgeblendet** (`OWN_DB_UI = false`); der ganze Unterbau bleibt und wird
  weiter getestet, nur der Weg, eine eigene Datenbank einzutragen, fehlt in der Oberfläche.
- Einrichtung: `supabase/eigene-datenbank/einrichten.sql`, in der App als `OwnServer.SETUP_SQL` (ein Test
  vergleicht beide). `Sync.checkServer` prüft Fassung, Speichern, Hochladen und Löschen mit Zufallsdaten.
- BandPlan-Datenbank: `bp_rooms` = freigeschaltete Räume. Bei der Umstellung kamen alle vorhandenen hinein
  (`can_invite`). `bp_code` erstellt über so einen Raum einen Einmal-Code (nur als SHA-256 gespeichert, 7 Tage),
  `bp_open` löst ihn ein. `bp_put` und das Hochladen verlangen einen freigeschalteten Raum.
- Grenze: Der Server kennt keine Rollen. Den Knopf sieht nur der Gründer, technisch könnte jedes Mitglied einer
  Band von damals einen Code holen.

## Proben

- Vorschläge liegen im Stand des Vorschlagenden (`MemberState.proposals`),
  Antworten im Stand jedes Mitglieds (`answers`, Schlüssel `id#fassung`).
- Ändert sich die Zeit, steigt die Fassung (`rev`) → alte Zusagen gelten nicht mehr.
- Gründer/Co-Gründer können fremde Proben über `BandInfo.cancelled` löschen.
- Feste Proben schreibt die App auf Wunsch in einen gewählten eigenen Kalender
  und merkt sich die Termin-IDs (`AppData.written`). Nur diese Termine werden
  geändert oder gelöscht; sie zählen beim Teilen nicht als „belegt“.

## Setlists

- Jedes Mitglied speichert nur seine eigenen Änderungen an Listen mit Zeitstempel
  (`MemberState.setlists`); alle Handys führen sie gleich zusammen (neuester
  Titel gewinnt; ein Song ist drin, wenn sein letztes Hinzufügen nach dem letzten
  Entfernen liegt). Löschen zählt nur von Ersteller, Gründer oder Co-Gründer.
- Spotify/Tidal: Anmeldung im Browser (OAuth mit PKCE, Rücksprung
  `bandplan://auth/…`), Zugangsdaten nur lokal. Jede verknüpfte Liste hat eine
  eigene Playlist im Konto des Mitglieds; beim Abgleich merkt sich die App, welche
  Songs zuletzt in beiden waren, und erkennt so Änderungen auf beiden Seiten.
- Gleiche Songs über ISRC (`isrc:…`), sonst `spotify:…`/`tidal:…`.

## Demos

- Metadaten wie bei den Setlists: jedes Mitglied speichert nur eigene Beiträge
  (`MemberState.demos`, `data/Demos.kt`). Versionen werden nur ergänzt, nie
  überschrieben; aktuell ist je Spur die neueste. „Zurücksetzen“ legt eine neue
  Version mit derselben Datei an. Stände = Spur → Version.
- Dateien: `data/Audio.kt` prüft das Format und wandelt WAV/FLAC/große Dateien mit
  MediaCodec in M4A (AAC) um. `data/FileStore.kt` verschlüsselt mit dem
  Bandschlüssel (AES-GCM) und lädt nach Supabase Storage (`bp-files`,
  Pfad Raum-Kennung/zufällige ID; nicht auflistbar, nur Hinzufügen).
  Heruntergeladene Dateien liegen entschlüsselt im privaten App-Speicher.
- Abspielen mit dem eingebauten `MediaPlayer`.

## Später möglich

- Probentermin direkt in den Kalender eintragen (Schreibrecht)
- QR-Code zum Einladen

## Songideen (`data/Ideas.kt`, seit 21.12.2026)

- Aufbau wie Demos (`DemoPart`), eigene Listen `Band.myIdeas` / `MemberState.ideas`; Kennung `idea-…`.
  `Ideas.merge` ordnet die Teile zu und nutzt dann `Demos.merge`.
- `movedTo` + `movedAt`: Ziel-Idee (Zusammenlegen) oder `demo:<id>` (umgewandelt). Beim Lesen landen
  alle Teile einer zusammengelegten Idee beim Ziel, auch später hinzugekommene.
- Umwandeln kopiert Aufnahmen (dieselben Dateien), Kommentare, Notizen und Versatz in den eigenen
  Demo-Teil; beides in einem Schritt, damit keine Datei als „unbenutzt“ gilt.
- Versatz: `DemoPart.offsets` je Aufnahme; `OffsetSource` verschiebt die Spur im Mischpult.

## Zusammen aufnehmen (`together/`, seit 28.12.2026)
- Ein Gerät leitet die Sitzung, die anderen treten bei. Jedes nimmt sich selbst auf (Rohdaten, laufend auf die Platte).
- Verbindung: TCP im selben WLAN, verschlüsselt mit dem Bandschlüssel; gefunden über eine Suchanfrage (UDP) oder das
  Sofort-Signal. Ohne gemeinsames WLAN laufen Nachrichten über Realtime und die Spur kurz über den Dateispeicher.
- Nach dem Stopp schicken alle ihre Spur (M4A) ans leitende Gerät. `Align` vergleicht viele Stellen (Kreuzkorrelation)
  und findet Versatz und Drift; reicht der Klang nicht, gilt der Uhrenvergleich. Versatz und Drift werden fest in die
  fertigen Dateien gerechnet, deshalb passen sie überall ohne Zusatzangaben zusammen.
- Ältere Versionen reagieren auf die Realtime-Nachrichten nur mit einem normalen Abgleich.

## Windows-App (`desktopApp/` und `shared/src/desktopMain/`)

Seit 18.12.2026 zeigt die Windows-App die ganze App (`AppRoot`); ein PC kann aber auch **nur Demos**
nutzen (`DesktopRoot`: hören, hochladen, aufnehmen, Songideen, Notizen/Kommentare/Blätter). Der PC tritt per Einladungslink als
**eigenes Mitglied** bei (z. B. „Fabian (PC)“) und kennt danach den Bandschlüssel.

- `shared` hat dafür das Ziel `jvm("desktop")`. `data/` (Net, LocalFiles, Platform, Sign)
  wie Android über Java/OkHttp; `LocalFiles` ersetzt Dateien mit `Files.move`
  (Windows kann nicht über vorhandene Dateien umbenennen).
- **Computer nur für Demos:** `Profile.demosOnly` → wird als `MemberState.demosOnly`
  geteilt. Solche Mitglieder müssen Proben nicht zustimmen (`Proposals.views`), werden
  nicht eingeladen (`AppCore.propose`) und erscheinen nicht im Bandkalender
  (`Band.calendarMembers`). In der Mitgliederliste steht „Computer, nur für Demos“.
  Ältere Handy-Versionen (bis 0.13.0) kennen das noch nicht.
- `desktop/DesktopRoot.kt`: eigene kleine Oberfläche (Start mit Bands, Beitreten, Profil;
  dann die gemeinsamen `DemosScreen`/`DemoScreen`/`SheetScreen`/`IdeasScreen`). Dateien ins Fenster
  ziehen → Dialog „Song/Spur/Notiz“ → `uploadTrack`. Esc = Zurück (`DesktopBack`).
- `desktop/DesktopAudio.kt`: **FFmpeg** (JavaCPP `org.bytedeco:ffmpeg`, steckt in der App,
  läuft nur lokal) liest alle üblichen Formate, wandelt WAV/AIFF/FLAC und Dateien über
  20 MB in M4A (AAC 256 kbit/s) und liefert Rohdaten zum Abspielen.
  `DesktopPlayer` spielt sie über Java Sound ab (Springen = FFmpeg neu starten),
  `DesktopRecorder` nimmt über Java Sound als WAV auf.
- `desktop/DesktopPlatform.kt`: Daten in `%LOCALAPPDATA%\BandPlan-Daten`, Kalender nur lesend über den Outlook-Abo-Link (`DesktopIcs`),
  Teilen = Zwischenablage. Datei-Dialoge von Windows in `DesktopDialogs`.
- `desktop/DesktopApp.kt`: Fenster, Abgleich alle 30 s und Sofort-Signal, solange offen.
  `--selbsttest DATEI` (Verschlüsselung, Ton) und `--fenstertest` (künstliche Daten,
  ohne Server: Demos und Song öffnen) für GitHub.
- Einstellungen (Supabase, Version) erzeugt `shared/build.gradle.kts` als `DesktopConfig`.
- `desktopApp/`: nur Einstieg und Verpackung (Compose Desktop, MSI, ohne
  Administrator-Rechte, feste `upgradeUuid` für Updates). Bauen nur auf Windows.
- Tests: `:shared:desktopTest` läuft im CI unter Linux (FFmpeg für Linux, `libpulse0`).

## Benachrichtigungen (abgesprochen 17.12.2026)

- Ohne Push-Dienst: Android `NewsWorker` (WorkManager, `app/…/data/Notify.kt`) ruft im eingestellten Abstand
  `AppCore.backgroundCheck()` auf: abgleichen, dann `Notifier` (gemeinsam) bestimmt Neues.
- `Notifier.items` gibt jeder Neuigkeit anderer einen festen Schlüssel (z. B. `u:<Upload>`,
  `mc:<Kommentar>` für Erwähnungen, `p:<Vorschlag#Fassung>`). `AppData.notifySeen` merkt
  bekannte Schlüssel je Band; gemeldet wird nur Unbekanntes einer eingeschalteten Art.
  Beim Abgleich in der offenen App werden alle Schlüssel als bekannt gemerkt.
- Seit 0.18.4: `News` baut aus denselben Einträgen den Verlauf der Neuigkeiten-Seite. `AppData.newsSeen` merkt, was
  dort gesehen wurde; Zahl in der Leiste und Benachrichtigungen betreffen nur Ungesehenes.
- Meldung über `AppPlatform.notify` (eine je Band, ersetzt die vorige), Antippen setzt
  `NotifyOpen.target` → `AppRoot` öffnet Song bzw. Neuigkeiten. Windows: keine.
- Einstellungen `NotifySettings` (nur auf dem Gerät), Bildschirm `ui/NotifyScreens.kt`.

## Paare (28.12.2026)

- `data/Pairs.kt`: Ein Paar ist eine `Band` mit `pair = true`. Der Partner ist ein Mitglied mit `local = true` in
  `Band.members`; `Sync.refresh` behält ihn, verschickt wird er nie. So laufen Schnittmenge, Statistik, Setlists und
  Neuigkeiten über denselben Code wie bei Bands.
- Konto-Schlüssel: meine Konten „spotify“/„tidal“, die des Partners „spotify~<Band-ID>“. Der Schlüssel steht in
  `AppData.music`, `PlaylistLink.service`, `Band.myLinks` („Liste|Konto“) und `BlendPart.picks`.
- `AppCore.linkPairs` legt jede gemeinsame Playlist in jedem verbundenen Konto an; `Band.linkOff` merkt Gelöstes.
  Änderungen aus dem Konto des Partners landen in dessen Beitrag (`MemberState.setlists`).
- `AppCore.backgroundPairs` (Android `PairWorker`): `MusicService.stamp` und `PlaylistLink.stamp` erkennen Änderungen.
- Oberfläche: `ui/PairScreens.kt`, sonst Weichen über `band.pair`.

## Windows-Updates und Wiedergabe im Hintergrund (17.12.2026)

- `desktop/DesktopUpdater.kt`: `watch()` beim Start und stündlich (Zeitstempel und Fund in
  `update-geprueft.txt`), fragt `api.github.com/repos/…/releases/latest`, vergleicht mit
  `DesktopConfig.VERSION`; MSI nur von `github.com/fabiannxt/BandPlan/releases/download/…`,
  Installation über `msiexec /i` nach Bestätigung, dann beendet sich die App.
- Android `data/PlaybackService.kt`: Wiedergabe-Dienst (`mediaPlayback`) mit
  `MediaSessionCompat` und `MediaStyle`-Benachrichtigung; spiegelt `AudioHub` zweimal pro
  Sekunde, Audiofokus/Kopfhörer abziehen → Pause, `onTaskRemoved` → Stopp.
  `MainActivity` startet ihn, sobald `AudioHub.now` gesetzt ist.
- `AudioHub` hat dafür `isPlaying`, `toggle`, `seekTo`, `skip`, `tick` (ohne Oberfläche).

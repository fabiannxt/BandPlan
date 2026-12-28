# Offene Punkte und Arbeitsstand

Kurzer Stand für die Weiterarbeit in einem neuen Chat.
Bitte bei jeder Änderung aktuell halten (Erledigtes löschen).

Stand: 28.12.2026 (0.19.0 für Android und Windows angestoßen)

## Zusammen aufnehmen (0.18.5, 28.12.2026) – so lässt es sich zurücknehmen

- **Ausblenden:** `TOGETHER_UI = false` in `together/Together.kt`. Kachel, Leiste, Anleitung, Neuigkeiten und die neuen
  Mischpult-Werkzeuge verschwinden; behaltene Aufnahmen bleiben normale Songideen/Demos.
- **Ganz entfernen:** Alles steckt in **einem** Commit (`babf3f4`): `git revert <Commit>`. Die spätere
  Mischpult-Änderungen („Verstärkung je Spur“, „Mischpult merkt sich Einstellungen“, „Klang je Spur“) bauen darauf auf, deshalb deren
  Commits zuerst zurücknehmen. Danach
  sind auch Dienst, Berechtigungen und Regeln weg. Gespeicherte Daten passen weiter (neue Felder werden übergangen).
- Mischpult-Einstellungen: `data/Mixes.kt`, `AppData.mixes` (nur auf dem Gerät), geladen/gemerkt in `MixPlayer`.
- **Aufbau** (`shared/.../together/`): `Together` (Ablauf), `Wire` (Verschlüsselung, Uhrenvergleich), `Rig` (Rekorder),
  `Align` (Klangvergleich, Drift), `Takes` (Speicher, Rechnen, Songs finden, Auto-Mix), `Device`/`Lan` (je System).
  Oberfläche: `ui/TogetherScreens.kt`, `ui/TakeScreen.kt`, `ui/MixTools.kt`. Android-Dienst: `RecordingService`.
- **Nur mit künstlichen Mikrofonen getestet** (Drift bis 70 ppm, Abweichung unter 8 ms). **Mit echten Handys noch nicht
  ausprobiert** (Testschritte 216–224, 228). Kritisch: Klangvergleich im echten Proberaum, gesperrter Bildschirm, Hotspot.
- **28.12.2026, erster echter Test (eine Stimme, zwei Handys):** klang teils wie zwei Personen. Ursache: Einschwing-Zeit
  der AAC-Umwandlung auf dem zweiten Handy; behoben mit `Probe` (Originalausschnitt reist mit). Neuer Test mit 1 min war gut; mit der Band noch offen.
- Klang je Spur: `data/TrackFx.kt` (Einstellungen), `together/Fx.kt` (Rechnen), `ui/SoundSheet.kt`. Läuft in `PcmMixLoop.mixChunk`,
  deshalb klingt „Fertiger Mix“ gleich. Am Handy noch nicht auf Rechenlast geprüft (Testschritt 231).
- **Wartet auf ihr Ok:** eigene Spur auf Mitspieler-Handys früher löschen (heute 7 Tage nach dem Übertragen).
- Ab Android-Ziel 37 braucht die WLAN-Verbindung die Berechtigung `ACCESS_LOCAL_NETWORK` (heute Ziel 35: nicht nötig).
- Ältere App-Versionen in der Band sehen behaltene Aufnahmen ganz normal, können aber nicht mit aufnehmen.

## Zuletzt umgesetzt (0.19.0)

- **Paare** (`data/Pairs.kt`, `ui/PairScreens.kt`, Aufbau in `docs/ARCHITEKTUR.md`): zwei Personen, ein Gerät, bis zu vier Konten.
- **Mit echten Konten noch nicht ausprobiert:** zweite Spotify-Anmeldung („Nicht du?“), zweite TIDAL-Anmeldung, Abgleich im
  Hintergrund und die Meldung „nicht freigeschaltet“ (Testschritte 234–241).
- Bewusst noch nicht: Der Partner kann nicht zusätzlich mit einem eigenen Gerät beitreten.
- Spotify (Personal-Stufe, Stand 28.12.2026): Besitzerin **plus** 5 weitere Konten je App, einzeln unter „User Management“.
  Mehrere Kennungen für dieselbe App verbieten die Regeln. Für mehr bräuchte es ein angemeldetes Unternehmen.
  Weiterer Weg für weitere Paare (nicht gebaut): Spotifys Datenauskunft als Datei einlesen, nur für die Schnittmenge.

## Zuletzt umgesetzt (0.18.5)

- Automatische Setlists der Schnittmenge (`Blends.autoLists`) melden keine Änderungen mehr (`Notifier.items`).
  „Liste ‚genau N‘ ist da“ kommt weiterhin, aber nur einmal je Liste.

## Zuletzt umgesetzt (0.18.4)

- **Verlauf in den Neuigkeiten** (`News.kt`, `NewsScreen`): entsteht aus `Notifier.items` (mit `at`), nichts wird
  extra geteilt. Gelöschte Songs/Kommentare fallen auch aus dem Verlauf. `AppData.newsSeen` = auf der Seite gesehen,
  `newsAt` = zuerst aufgetaucht (für Einträge ohne Zeitpunkt, z. B. Beitritte und Zusagen).
- Zahl an „Neues“/Glocke = nur Ungesehenes (`News.count`), auch offene Proben zählen nach dem Ansehen nicht mehr.

## Zuletzt umgesetzt (0.18.3)

- **Wellenform** (`ui/Waveform.kt`, Rechnen in `data/WaveGrid.kt`, Daten `Loudness.wave`, 5 ms je Wert): gewünscht
  vorerst **nur für Songideen**. Verschieben = Versatz bis ±30 s (`Demos.MAX_MOVE_MS`); `moveTrack` hält dabei die „Eins“ fest.
- **Kommentare im Mischpult** (`MixComments`), in Demos und Songideen.
- **Tempo mit Komma:** `DemoPart.bpmFine` (Hundertstel) neben `bpm`, weil ältere Versionen nur ganze Zahlen lesen.
- **Schnittmenge täglich** (`AppCore.updateMyBlendNow`, `AppData.blendChecks`): nur beim Öffnen der Setlists.

- Automatische Setlists bis 400 Songs (`Blends.autoSongs`): 150 sicher, darüber nach freiem Platz im Bandstand
  (`Sync.stateChars`, Grenze 300 000 Zeichen, ~500 je Song). Noch mehr bräuchte eine höhere Grenze in der Datenbank.

## Zuletzt umgesetzt (0.18.2)

- Leiser Loop-Anfang: AAC/MP3 brauchen nach einem Sprung Vorlauf (0,2 s, wird verworfen):
  `DesktopAudio.decoder`, `AndroidPcmSource` (schneidet auch `encoder-delay`/`-padding` selbst weg).
  Windows per Test geprüft, **am Handy noch von der Besitzerin zu prüfen** (Testschritt 206).
- `Blends.perLevel` in der Statistik; `maintainBlends` wartet, bis alle Songlisten geladen sind.

## Zuletzt umgesetzt (0.18.0 / 0.18.1)

- Gründungscode für neue Bands auf der BandPlan-Datenbank (`bp_rooms`, `bp_code`, `bp_open`), bestehende Bands
  dauerhaft freigeschaltet. Bleibt aktiv.
- Statistik der Schnittmenge: `Blends.pairs`, `Blends.mostUnique`, `BlendStats`.
- Eigene Datenbank je Band: vollständig gebaut (`OwnServer`, `Band.server`, `RealtimeHub`, Einrichtungs-Skript),
  **Auswahl in der Oberfläche aber seit 0.18.1 ausgeblendet** (`OWN_DB_UI = false` in `ui/CreateBandScreen.kt`).
  Wiedereinschalten = Schalter umlegen. Vorher mit einem echten fremden Supabase-Projekt ausprobieren
  (Testschritte 204). Mögliche Erweiterung: bestehende Band auf eine andere Datenbank umziehen.

## Zuletzt umgesetzt (0.17.4)

- **Songideen** (`data/Ideas.kt`, `ui/IdeaScreens.kt`): eine Idee ist aufgebaut wie eine Demo
  (`DemoPart`), liegt aber in `Band.myIdeas`/`MemberState.ideas`. Kennung beginnt mit `idea-`; daran
  leitet `AppCore.updateDemos` alle Demo-Funktionen (Umbenennen, Kommentare, Notizen …) auf Ideen um.
  Zusammenlegen und Umwandeln über `DemoPart.movedTo`.
- **Versatz** je Aufnahme (`DemoPart.offsets`, `OffsetSource` im Mischpult), wandert mit in die Demo.
- **„In Arbeit“ / „Fertig“** je Song (`DemoPart.finished`), Filter über der Demo-Liste. Bestehende
  Songs sind zuerst „In Arbeit“. Name bewusst nicht „Idee“, wegen der Songideen.
- Schnittmenge: Cover/Länge/ISRC in der Songliste; ältere Listen werden beim Öffnen der Setlist-Seite
  einmal nachgetragen (`addBlendCovers`, liest dafür die gewählten Playlists einmal neu).
- Neu-verbinden-Hinweis (`AppData.musicExpired`), Vorstellung nach Updates (`ui/Hints.kt`),
  erweiterte Kalender-Diagnose, PC-Punkte (Outlook-Link ändern, nur Demos, Hinweistexte, Fotos).

## Zuletzt umgesetzt (0.17.5)

- Loop im Mischpult (`PcmMixLoop.setLoop`, `LoopHead` überbrückt das Zurückspringen), Tonart/BPM
  (`ui/SongFacts.kt`, `DemoPart.bpm`), Drag-and-drop am PC (`Modifier.dropFiles`, `DropHost`).

## Zuletzt umgesetzt (0.17.6)

- `ui/Loop.kt` (`LoopPlayer` für Mischpult und Einzelaufnahme), `ClickSource` (Metronom als Spur),
  Schnittmenge: `Blends.ownersOf`, Kachel und Filter einklappbar, Griff links.

## Zuletzt umgesetzt (0.17.7)

- **Antworten** (`CommentReply` in `DemoPart.replies`, `ui/Replies.kt`): eigene Liste je Mitglied, damit
  gleichzeitige Antworten sich nie überschreiben; `parentId` = Kommentar oder Notiz. Benachrichtigung
  `Notifier.Kind.REPLY` hängt am Schalter „Erwähnungen und Antworten“. Ändern/löschen nur eigene.
- **Zeiten im Text** (`Demos.timeMarks`, `mentionText(… onTime)`): bei Notizen `DemoView.songUpload`
  („Gesamt“, sonst erste Spur mit Aufnahme).
- **Loop-Raster** (`data/LoopRaster.kt`, `LoopPlayer.useRaster`), „Eins“ je Aufnahme in
  `DemoPart.downbeats`; im Mischpult für alle Spuren zugleich (`mixDownbeat`, mit Versatz verrechnet).

## Zuletzt umgesetzt (0.17.8)

- Update-Prüfung beim Öffnen: Android `AppCore.checkUpdateOnOpen` (aus `MainActivity`), gemerkt in
  `AppData.updateCheckedAt/updateVersion`; Windows `DesktopUpdater.watch`. Test-App prüft nie von selbst.
  Bis einschließlich 0.17.7 wurde die Prüfung am Handy beim Öffnen nie aufgerufen.

## Offen

- **Pauls Kalender** (Pixel 10, Android 17, 0 Kalender trotz Erlaubnis): Paul soll in 0.17.4 die
  Diagnose schicken. Steht dort „Arbeitsprofil“ oder „eigener Bereich“, liegt BandPlan in einem
  anderen Bereich als Google Kalender → dort installieren, wo der Kalender ist.
- **Windows „Name der Spur bearbeiten geht nicht“:** Ursache nicht bestätigt. Seit 0.17.4 gewinnt eine
  Änderung auch dann, wenn die Uhr des PCs nachgeht (mögliche Ursache). Besitzerin fragen, ob es klappt.
- **Am echten Gerät noch nicht ausprobiert:** Songideen, besonders Aufnehmen zu laufenden Spuren und
  Versatz (Testschritte 179–189); Antworten, Zeiten und Loop-Raster (198–200); Windows-App (143–152, 165, 167); Benachrichtigungen (153–158);
  Wiedergabe bei geschlossener App (159–164); Mischpult mit Ableton-Spuren (166).
- Falls im Mischpult ein fester kleiner Versatz bleibt: Am Handy umgewandelte Spuren könnten am Anfang
  ~25–50 ms Stille haben (AAC) – dann bei der Umwandlung ausgleichen.
- Optional später: schnellere Benachrichtigungen (UnifiedPush) – bräuchte eine neue Ausnahme.

### Vorschläge – die Besitzerin entscheidet

- Wellenform auch für Demos (bisher nur Songideen, so gewünscht).
- Songidee direkt an eine bestehende Demo als neue Spur anhängen.
- „Fertig“ auch beim Hinzufügen eigener Songs zu einer Setlist anzeigen.
- Aufnehmen zu laufenden Spuren auch in Demos (heute nur bei Songideen).

### Nur die Besitzerin kann es

- Zweige `windows` und `medien` auf GitHub löschen (schadet nicht, wenn sie bleiben).

**Sicherheit / „Contributors“ (geprüft 17.12.2026):** Es gab keinen fremden Zugriff.
- Ursache: In den Notizen von v0.13.0 und v0.15.0 stand „@Name“/„@DICH“. GitHub hat deshalb
  gleichnamige fremde Konten benachrichtigt und als Contributors angezeigt.
- Geprüft: Alle Commits stammen von Claude bzw. github-actions, alle Abläufe hat fabiannxt
  gestartet. Es gibt keine PRs, Issues oder Forks.
- Die Besitzerin hat bestätigt: keine Collaborators, keine Webhooks oder Deploy keys, nur die
  vier `BANDPLAN_…`-Secrets.
- Das Repo ist öffentlich, ändern kann nur sie. Die Datenbank ist Ende-zu-Ende-verschlüsselt,
  und der anon-Schlüssel darf nur `bp_*`-Funktionen und Dateipfade im festen Format nutzen.
- Restrisiken (erklärt): Spam könnte das Supabase-Kontingent verbrauchen, und Ex-Mitglieder
  könnten Dateien löschen, aber nicht lesen.
- Optional: In den Settings Issues und Wiki abschalten.
- Die zwei alten Release-Notizen zu bearbeiten wurde aus der Claude-Umgebung blockiert. Das kann
  die Besitzerin selbst (Release → Bearbeiten → `@Name` in Backticks).

**Aufräumen (nur die Besitzerin kann es):** Die Zweige `windows` und `medien` auf GitHub
löschen (Branches → Mülleimer). Es schadet aber nicht, wenn sie bleiben.

## Bewusst nicht umgesetzt (von der Besitzerin abgelehnt)

- Suche in der App.
- Foto zu Text (Noten/Texte abfotografieren).
- Vordergrunddienst (Dauer-Symbol) für den Abgleich im Hintergrund.
  (Benachrichtigungen selbst sind seit 17.12.2026 gewünscht.)
- Microsoft Graph für Outlook (21.12.2026: keine Azure-Registrierung mit Kreditkarte).
- iPhone-App (seit 21.12.2026 eingestellt, alles entfernt). Auch keine Web-App fürs iPhone (22.12.2026).

## Hinweise für die Arbeit

- Vor Spotify-/Tidal-Funktionen und vor Änderungen an Abfrage-Häufigkeiten
  die Besitzerin fragen.
- Keine lokale Android-Umgebung: Bauen und Testen läuft über GitHub Actions.
  Supabase ist aus der Claude-Umgebung nicht erreichbar, Datenbanktests laufen in CI.
- Statusabfragen mit `gh` nur über REST (`gh api …`), GraphQL ist gesperrt
  (`gh release view` geht nicht).
- Windows-App: Code in `shared/src/desktopMain` (+ `desktopApp/` nur Verpackung).
  Linux-Tests brauchen `libpulse0` (FFmpeg). Gradle und Maven Central sind aus der
  Claude-Umgebung nicht erreichbar → Bauen nur über GitHub Actions; Testberichte
  (Artefakte) lassen sich nicht herunterladen, Fehler deshalb im Protokoll ausgeben.
- Reine Logik lässt sich hier trotzdem testen: `kotlinc` von den GitHub-Releases von JetBrains laden
  und die Dateien aus `data/` mit kleinen Platzhaltern für Serialization/atomicfu übersetzen.
- Neue `UiActions`-Methoden auch in `app/.../Previews.kt` (Platzhalter) ergänzen.

# Offene Punkte und Arbeitsstand

Kurzer Stand für die Weiterarbeit in einem neuen Chat.
Bitte bei jeder Änderung aktuell halten (Erledigtes löschen).

Stand: 22.12.2026 (0.17.6)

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

## Offen

- **Pauls Kalender** (Pixel 10, Android 17, 0 Kalender trotz Erlaubnis): Paul soll in 0.17.4 die
  Diagnose schicken. Steht dort „Arbeitsprofil“ oder „eigener Bereich“, liegt BandPlan in einem
  anderen Bereich als Google Kalender → dort installieren, wo der Kalender ist.
- **Windows „Name der Spur bearbeiten geht nicht“:** Ursache nicht bestätigt. Seit 0.17.4 gewinnt eine
  Änderung auch dann, wenn die Uhr des PCs nachgeht (mögliche Ursache). Besitzerin fragen, ob es klappt.
- **Am echten Gerät noch nicht ausprobiert:** Songideen, besonders Aufnehmen zu laufenden Spuren und
  Versatz (Testschritte 179–189); Windows-App (143–152, 165, 167); Benachrichtigungen (153–158);
  Wiedergabe bei geschlossener App (159–164); Mischpult mit Ableton-Spuren (166).
- Falls im Mischpult ein fester kleiner Versatz bleibt: Am Handy umgewandelte Spuren könnten am Anfang
  ~25–50 ms Stille haben (AAC) – dann bei der Umwandlung ausgleichen.
- Optional später: schnellere Benachrichtigungen (UnifiedPush) – bräuchte eine neue Ausnahme.

### Gewünschte Ideen (gesammelt 22.12.2026) – noch nicht umsetzen, erst auf ihr Startsignal

- **Loop aufs Raster setzen:** Ist ein Tempo (BPM) eingetragen, kann man Start und Ende des Loops
  einrasten lassen. Abschaltbar, denn es soll nur passieren, wenn die Person das will; ohne BPM alles
  wie bisher. Heute gibt es nur feste Längen (1/2/4/8 Takte ab dem Start), der Start selbst ist frei.
  Entschieden (22.12.2026): Raster wählbar, ganze Takte oder einzelne Schläge. Wo die erste „Eins“
  liegt, setzt man einmal je Aufnahme mit „Eins hier“ (BPM allein sagt das nicht, viele Aufnahmen
  beginnen mit Stille). Die gesetzte Eins wird mit der Band abgeglichen und gilt für alle Mitglieder;
  neueste Angabe gewinnt (wie `DemoPart.offsets`), geht bei Idee → Demo mit.
  Stellen: `ui/Loop.kt` (Mischpult und Einzelaufnahme).
- **Auf Kommentare antworten:** Bei Kommentaren jeder Art (an Aufnahmen in Demos und Songideen, auch
  Notizen und Audio-Notizen) antworten können; die Antworten stehen als Unterhaltung im Kommentar.
  Mitdenken: Benachrichtigung bei Antworten, Neuigkeiten, `@Name`, „NEU“, Löschen eines Kommentars mit
  Antworten, Abhaken gilt für die ganze Unterhaltung, Umwandeln Idee → Demo nimmt Antworten mit.
  Stellen: `TrackComment`/`DemoNote` in `data/Demos.kt`, `TrackComments` in `ui/DemoScreens.kt`.
- **Zeitstempel in Kommentaren antippen:** springt direkt an die gemeinte Songstelle, in der
  richtigen Spur. Heute spielt schon das Antippen eines Kommentars unter der Aufnahme ab seiner
  Stelle. Neu wären Zeiten im Text („bei 1:23“), auch in Antworten und Notizen.
  Entschieden (22.12.2026): Notizen gehören zum Song und nicht zu einer Aufnahme, dort gilt deshalb
  die Spur „Gesamt“, wenn es sie gibt.

### Vorschläge – die Besitzerin entscheidet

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

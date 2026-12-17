# Offene Punkte und Arbeitsstand

Kurzer Stand für die Weiterarbeit in einem neuen Chat.
Bitte bei jeder Änderung aktuell halten (Erledigtes löschen).

Stand: 17.12.2026

## Offen

### Übergabe an den nächsten Chat (17.12.2026, 12:15)

**iPhone-Test nur auf Wunsch (neu, 17.12.2026):** Die iPhone-Prüfung läuft nicht mehr bei jedem
Push, sondern erst, wenn die Besitzerin „iPhone-Test“/„Apple-Test“ sagt (`gh workflow run ios.yml`).
**Noch nicht auf dem iPhone geprüft** (beim nächsten iPhone-Test alles auf einmal):
- Swift-`NotifyDelegate` (Tippen auf Benachrichtigung), `IosNowPlaying` (Sperrbildschirm),
  `audioEnvelope` (Mischpult-Pegel) – der volle Lauf `50038671677` kam nicht zustande (GitHub hatte 15 min keinen Mac frei).
- Neues Mischpult `MixEngine.ios.kt` (AVAudioEngine, alle Spuren im selben Takt).

**Mischpult neu (17.12.2026, in 0.16.3 Android/Windows):** Spuren liefen leicht versetzt (ein
Abspieler je Spur). Jetzt `MixEngine`: Android/Windows mischen selbst (`PcmMixLoop`, ein
AudioTrack bzw. eine Java-Sound-Leitung), iPhone über AVAudioEngine. Am Gerät prüfen
(Testschritt 166). Falls danach noch ein fester kleiner Versatz bleibt: Am Handy in M4A
umgewandelte Spuren (WAV > 20 MB) könnten am Anfang ~25–50 ms AAC-Einschwing-Stille haben,
die MediaMuxer nicht vermerkt – dann bei der Umwandlung ausgleichen.

**Windows-Daten neu (17.12.2026, in 0.16.3):** Daten bis 0.16.0 lagen in
`%LOCALAPPDATA%\BandPlan` = Installationsordner → Update/Neuinstallation löschte sie. Jetzt
`%LOCALAPPDATA%\BandPlan-Daten` (Umzug beim ersten Start, `DesktopPaths.moveOldData`), Update über
PowerShell-Skript mit `msiexec /passive` und Neustart der App. **Der Schritt von 0.16.0 auf die
nächste Version** läuft noch mit dem alten Updater und kann die Daten ein letztes Mal löschen –
der Besitzerin vorher erklärt: Ordner `BandPlan` in `%LOCALAPPDATA%` kopieren und die Kopie
`BandPlan-Daten` nennen, dann aktualisieren. Am PC prüfen (Testschritt 167).

**Mitglied entfernen (17.12.2026, in 0.16.4):**
Demo-Beiträge Entfernter verschwanden (Stand Entfernter wird nicht gelesen). Jetzt übernimmt der
Entfernende sie (`Demos.adopt`), Namen in `BandInfo.formerNames`. Konkret: alter PC „fabs“ soll
entfernt werden – erst, wenn die Besitzerin 0.16.4 installiert hat.

**Stand der Veröffentlichung:**
- **Android und Windows 0.16.4** sind veröffentlicht (17.12.). **0.16.5** (nur iPhone-Fix) für das iPhone-Release gestartet ~15:01. Bei HTTP 403 „Resource not
  accessible by integration“: einfach neu starten; hilft das nicht, Settings → Actions → General →
  Workflow permissions = „Read and write“ prüfen.
- **iPhone/SideStore 0.15.0.** Alles danach ist auf `main`, aber nicht veröffentlicht:
  - Wiedergabe bei geschlossener App und Sperrbildschirm-Steuerung
  - Antippen einer Benachrichtigung öffnet die richtige Stelle
  - Griffbrett bis Bund 20
  - Mischpult-Pegel
  - Mischpult ruckelt nicht mehr
  - Mischpult deckungsgleich (0.16.3)
  - Mitglied entfernen behält Beiträge (0.16.4)
  - Abspiel-Leiste auf der Song-Seite

**Neue Absprachen in diesem Chat (alle in CLAUDE.md):**
- Release-Meldung immer mit kurzer Liste der Änderungen.
- Keine nackten `@Wörter` in Release-Notizen und Commits (Contributors-Problem).
- Windows-Änderungen werden automatisch mitprogrammiert, „Release Windows“ nur auf Wunsch.
- Ähnliche Stellen vorschlagen.
- Frage ≠ Auftrag: bei reinen Fragen erst antworten, dann auf Ok warten.
- iPhone-Test nur auf Wunsch („iPhone-Test“), gesammelt für alle Änderungen seitdem.
- Auf CI-Screenshots reagieren.

**Release-Verlauf heute:**
- 0.14.0: Windows-App neu
- 0.15.0: Benachrichtigungen, Wischen, einklappbare Einstellungen; für alle drei Systeme
- 0.16.0: Wiedergabe im Hintergrund, Windows-Selbstaktualisierung; Android und Windows
- 0.16.1: Griffbrett 20 Bünde; Android
- 0.16.2: Abspiel-Anzeige mit Knöpfen und App-Bild, Mischpult-Pegel; Android
- 0.16.3: Mischpult deckungsgleich, Windows-Update behält Daten; Android und Windows
- 0.16.4: Mitglied entfernen behält Beiträge; Android und Windows

**Noch nicht umgesetzt / Lücken:**
- Windows-Fehler „Name der Spur bearbeiten geht nicht“: Ursache unklar, wartet auf genaue
  Beschreibung der Besitzerin.
- Optional später: schnellere Benachrichtigungen über eigenen Push-Dienst (UnifiedPush). Das
  bräuchte eine neue Ausnahme, also nur bei Bedarf.

**Am echten Gerät noch nicht ausprobiert:**
- Windows-App am PC (Testschritte 143–152, 165)
- Benachrichtigungen (153–158)
- Wiedergabe bei geschlossener App (159–164)
- Neue Abspiel-Anzeige auf One UI (Knöpfe −10/+10/Beenden, App-Bild)
- Mischpult-Pegel mit Ableton-Spuren

**Wartet auf andere:** Kalender bei Paul (Pixel 10, „keine Kalender gefunden“). Gebraucht wird
seine Zeile „Diagnose: …“ (Mein Kalender → Aktualisieren).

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
- iOS/Kotlin-Native: Für Zeiger-Zugriffe (`ptr[i]`) `import kotlinx.cinterop.get` nötig.
  Enum-Werte aus Apple-Frameworks oft als eigener Import (z. B.
  `platform.MediaPlayer.MPRemoteCommandHandlerStatusSuccess`). Kein `\p{L}` in Regex
  (stürzt auf dem iPhone ab).
- Neue `UiActions`-Methoden auch in `app/.../Previews.kt` (Platzhalter) ergänzen.

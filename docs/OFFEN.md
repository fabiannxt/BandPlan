# Offene Punkte und Arbeitsstand

Kurzer Stand für die Weiterarbeit in einem neuen Chat.
Bitte bei jeder Änderung aktuell halten (Erledigtes löschen).

Stand: 18.12.2026

## Erledigt 21.12.2026 (0.17.1)

- Funktionen kennenlernen (ⓘ neben dem Zahnrad, Anleitung je Funktion mit „Ausprobieren“).
- Update-Hinweis beim Öffnen (Android-Banner, Windows-Prüfung bei jedem Start, je höchstens stündlich).

## Offen

### NÄCHSTER AUFTRAG: Wünsche vom 21.12.2026 (abends) – freigegeben, noch nicht begonnen

Punkte 1–4 sind klare Aufträge, Punkt 5 ist als Konzept freigegeben. Alles umsetzen, dann
auf `main`; Release nur, wenn die Besitzerin es sagt. Details zu 1–4 vorher im Code ansehen
(`BlendScreens.kt`, Setlist-/Playlist-Bildschirme).

1. **Schnittmengen-Playlists ohne Cover:** Cover fehlen, sollen wie bei Setlisten angezeigt werden.
2. **Playlist-Ansicht:** Songname und Interpret eine Zeile **unter** Cover, Abspielknopf,
   Nummerierung usw. – heute auf der Playlist-Seite kaum lesbar.
3. **Tipp aufs Cover öffnet den Song in der verknüpften Playlist** (Spotify/TIDAL) – überall,
   auch in Schnittmengen-Playlists (geht dort noch nicht).
4. **„Schnittmenge neu erstellen“ ins Plus-Menü der Setlist-Seite** verschieben. Die Kachel mit
   dem Stand (wie viele gewählt haben, wer zugesagt hat und wer nicht) bleibt auf der Seite.
5. **Songideen – Konzept von der Besitzerin freigegeben (21.12.2026, „passt so“).**
   Ziel: eine Sammlung kleiner Ideenschnipsel (Riffs, Melodien, Basslinien), die die ganze Band
   anhören kann, wenn jemand einen neuen Song schreiben will. Android **und** Windows.
   - **Kachel „Songideen“** fest ganz oben im Demo-Tab, sieht aus wie eine Demo-Kachel
     (z. B. „SONGIDEEN · 7“), mit NEU-Markierung/Zahl wie die anderen Kacheln (`demoBadge`).
     Nimmt nicht an der Sortierung/am Ziehen der Demos teil. In beiden Designs (TE + Klassisch).
   - **Ideen-Seite:** Liste der Ideen, je Idee: Abspielen, Name, wer, wann, Notiz, Kommentare
     (wie bei Demo-Spuren, inkl. @Erwähnungen und NEU). Plus-Menü: „Aufnehmen“ (vorhandener
     RecordDialog) und „Datei hochladen“ (gleiche Umwandlung wie Demo-Spuren: WAV/FLAC und
     > 20 MB → M4A). Dateien verschlüsselt in `bp-files` wie Demo-Aufnahmen (keine neue
     Ausnahme nötig – Tonspuren der Band). Name und Notiz änderbar.
   - **Mehrere Spuren pro Idee (der gewünschte Zwischenschritt):** „Spur dazu“ → aufnehmen
     (während die vorhandenen Spuren laufen) oder Datei hochladen. Jedes Bandmitglied darf
     Spuren zu jeder Idee hinzufügen. Abspielen über die vorhandene `MixEngine`/Mischpult
     (Lautstärke, Stumm, Solo). Regler **„Versatz“** je Spur (z. B. −500…+500 ms), weil
     Aufnahmen zu laufender Musik am Handy verzögert ankommen (bei Bluetooth deutlich);
     der Versatz wird beim Abspielen und beim Umwandeln berücksichtigt.
   - **Zusammenlegen:** langes Drücken = Auswahlmodus (Prinzip), mehrere Ideen wählen →
     „Zusammenlegen“ → eine Idee mit allen Spuren, Notizen und Kommentaren; Rückfrage.
   - **In Demo umwandeln:** eine Spur → wird die Gesamtspur (MIX) der neuen Demo; mehrere
     Spuren → jede wird eine eigene Demo-Spur. Notizen/Kommentare gehen mit. Danach
     verschwindet die Idee aus der Sammlung (Dateien werden weiterverwendet, nicht neu
     hochgeladen und nicht gelöscht). Rückfrage + Rückgängig wie beim Löschen.
   - **Löschen:** Rückfrage + Rückgängig (`Confirm.delete`); Dateien geben ihren Platz frei
     (`queueFileRemovals`), nur wer hochgeladen hat oder Admin.
   - **Daten:** wie Demos – jedes Mitglied schreibt nur seinen eigenen Teil
     (z. B. `IdeaPart` mit eigenen Ideen/Spuren/Notizen), Zusammenführen nach neuestem `at`,
     Grabsteine fürs Löschen. Spuren anderer an „meiner“ Idee liegen im Teil der Person, die
     sie hochgeladen hat. Unit-Tests für Zusammenführen, Zusammenlegen, Umwandeln.
   - **Mitpflegen (Regeln):** Neuigkeit/Benachrichtigung „Neue Songidee von X“ bzw. „X hat eine
     Spur zu deiner Idee hinzugefügt“; Eintrag in `AppNews.kt` (Wichtigkeit 3); Anleitung in
     `Guides.kt` mit „Ausprobieren“; Info-Knopf (i) der Demo-Seite und der neuen Ideen-Seite;
     Einführung/Onboarding; CHANGELOG; Testschritte für die neue Seite; `Previews.kt`.
   - **Ähnliche Stellen** (nach Regel vorschlagen, Besitzerin entscheidet): z. B. Idee direkt
     an eine bestehende Demo als neue Spur anhängen.

### Stand 21.12.2026 – veröffentlicht als 0.17.0 (Android + Windows)

0.17.0 ist für Android und Windows veröffentlicht (21.12., APK und MSI an v0.17.0). Am Gerät noch kaum getestet.
- 21.12.: PC-Hinweis „Kalender nicht mehr aktuell“ (`AppData.icsExported`, `IcsExport.stale`).
- Neuigkeiten an Demo-Kacheln (`demoBadge` mit Zahl, Tag in Kachel-Textfarbe).
- iPhone komplett entfernt (iosApp, iosMain, Workflows, SideStore; Regeln angepasst).
  UEBERGABE/ARCHITEKTUR/PRINZIPIEN erwähnen das iPhone noch – beim Release aufräumen.
- Audio-Notizen (`DemoNote.audio`, `addAudioNote`, RecordDialog wiederverwendet).
- Klassisches Design (`AppData.design`, `BandPlanTheme(design=)`; Demo-Kacheln in beiden Designs).
- Musik-Schnittmenge (`Blends.kt`, `BlendScreens.kt`, oben auf der Setlists-Seite; Spotify-Scope
  `user-library-read` neu → für Lieblingssongs einmal neu verbinden). TIDAL-Favoriten noch nicht.
- Passive Mitglieder (`BandInfo.passive`) + verknüpfte Konten (`MemberState.linkedTo`,
  `Persons.kt`): Abstimmungen, Kalender, Schnittmenge, Mitgliederzahl. Liste der Teilfunktionen an
  die Besitzerin geschickt – sie entscheidet, was bleibt.
- Demo-Version „aktuell machen“ = nach oben schieben (`DemoPart.promoted`).
- Responsiv (`responsiveWidth`, max. 860 dp, PC-Fenster min. 360×480).
- 21.12. nachgezogen: Schnittmenge pflegt je Genauigkeit automatisch eine Setlist (`maintainBlends`,
  nur auf dem Gerät der startenden Person); TIDAL-Lieblingssongs (Scope `collection.read`, muss im
  TIDAL-Dashboard erlaubt sein, danach neu verbinden); Verknüpfungs-Anfrage + Schnittmenge als
  Neuigkeit/Benachrichtigung; klassisches Design eigenständig (BottomNav, TeTag, SegmentMeter,
  DemoTile, Farben).
- 21.12.: Passive Mitglieder werden bei der Schnittmenge nicht gefragt (dürfen freiwillig).
- 21.12.: Songlisten der Schnittmenge als verschlüsselte Datei in `bp-files` (`BlendPart.file`,
  `Blends.cache`, `loadBlendFiles`) – Ausnahme in CLAUDE.md erweitert. PC: „Als Kalenderdatei“
  (`IcsExport`) bei festen Proben.
- **Erledigt 21.12. (auf main, noch nicht veröffentlicht, versionName schon 0.17.1):** die drei
  Punkte zu verknüpften Konten, Schnittmenge bearbeiten, „Neu in BandPlan“ (`AppNews.kt`),
  Speicher-Aufteilung, Mitglieder nach Rang, neue Benachrichtigungen.
- **Vorgeschlagen, wartet auf Besprechung:** Onboarding „Was ist neu“ nach Update (kurze Seiten).
- ~~Vorgeschlagen 21.12. (verknüpfte Konten):~~ (1) Kalender-Status je Person
  („über dein Handy geteilt“) statt „nicht verbunden“ beim PC-Konto; (2) Playlist-Verknüpfungen
  zwischen verknüpften Konten teilen, damit nicht zwei gleiche Playlists im selben Spotify-Konto
  entstehen; (3) @Erwähnungen gelten für beide Namen.
- **Vorgeschlagen, wartet auf Ok:** Hinweis „Für Lieblingssongs Spotify/TIDAL neu verbinden“ schon
  vorher anzeigen (heute erst als Fehlermeldung nach dem Versuch).
- **Verworfen 21.12.:** Microsoft Graph (Besitzerin will keine Azure-Registrierung mit Kreditkarte).
- **Offen:** Abo-Link ändern-Knopf,
  Hinweistexte am PC.

### NÄCHSTER AUFTRAG – abgestimmt am 18.12.2026, Start ab Mo 21.12. 14:00 (Claude-Limit)

Die Besitzerin hat alles freigegeben: **alles in einem Durchgang programmieren, dann EIN Release
Android + Windows.** Nicht mehr nachfragen, außer es tauchen echte neue Entscheidungen auf.
**Arbeitsweise:** auf eigenem Zweig `feature/paket-dez` arbeiten, oft committen + pushen, diesen
Abschnitt laufend mit dem Stand pflegen (was fertig, was offen). Erst wenn alles fertig und grün
ist: in `main` zusammenführen, Version erhöhen, Release Android, danach Release Windows. So macht
ein Abbruch (Limit) nichts kaputt. Nach jedem Feature Android-/Windows-CI auf dem Zweig prüfen.

1. **Neuigkeiten an den Song-Kacheln (Demo-Tab):** Punkt mit Zahl der neuen Dinge (Kommentare,
   Aufnahmen, Notizen …) je Song; verschwindet beim Öffnen. **Reihenfolge der Songs bleibt.**
   (Heute zeigt nur die Navigationsleiste, dass es Neues gibt.)
2. **iPhone komplett entfernen:** `iosApp/`, `iosMain`, Workflows `ios.yml` und
   `release-iphone.yml`, SideStore-Quelle, iPhone-Teile in CLAUDE.md/PRINZIPIEN/ARCHITEKTUR/
   UEBERGABE/TESTSCHRITTE. Ausdrücklich gewünscht (Ausnahme zu „keine Funktion entfernen“).
   Regel „Android und iPhone gleicher Stand“ wird zu „Android und Windows gleicher Stand“.
   Hinweis an die Besitzerin im Release: iPhone-App bekommt keine Updates mehr; das Mitglied
   wechselt auf den PC, iPhone erst danach entfernen (Beiträge bleiben seit 0.16.4).
3. **Windows wird vollwertig:** **Teil 1 erledigt (0.16.6, 18.12.):** Windows zeigt `AppRoot`
   (alle Bildschirme), wenn das Profil nicht `demosOnly` ist; Start-Auswahl „Zweitgerät nur
   Demos“, Knopf „Ganze App nutzen“ auf der Demo-Startseite; `UiActions.isComputer` blendet
   Kalender-Eintrag-Frage und Benachrichtigungs-Frage aus. Kalender am PC noch leer (`NoCalendar`).
   **Teil 2 erledigt (0.16.7, 18.12.):** Outlook-Abo-Link (`DesktopIcs`, nur lesen, fragt beim
   ersten Teilen), Spotify/TIDAL-Anmeldung am PC (`DesktopAuthListener`, Port 43117). Die
   Besitzerin muss `http://127.0.0.1:43117/auth/spotify` im Spotify-Dashboard und
   `http://127.0.0.1:43117/auth/tidal` bei TIDAL als Redirect-URI eintragen (erklärt 18.12.).
   **Noch offen:** Microsoft Graph (Lesen + Eintragen) – braucht zuerst eine App-Registrierung
   der Besitzerin bei Microsoft (Client-ID). Abo-Link ändern/trennen (Dialog `IcsLinkDialog`
   gibt es, aber noch kein Knopf dafür), Fotos per Dateiauswahl prüfen, Weg zurück zu „nur
   Demos“, Hinweistexte am PC (z. B. „Kalender teilen“ erklärt teils Android-Schritte).
   Ursprünglicher Auftrag: alle Funktionen, die am PC sinnvoll sind (Kalender, Setlisten,
   Neuigkeiten, Einstellungen, Sicherung …). Fast alle Bildschirme sind schon gemeinsamer Code
   (`AppRoot`); bisher nutzt Windows nur `DesktopRoot` (Demos).
   - **Keine Benachrichtigungen am PC** (kein Hintergrund, kein Tray) – ausdrücklich okay.
   - Fotos über Dateiauswahl statt Kamera. Sperrbildschirm-Steuerung/Vibration entfallen.
   - Spotify/TIDAL-Anmeldung am PC über Loopback-Weiterleitung (`http://127.0.0.1:<port>/…`);
     die Besitzerin muss die Adresse einmal im Spotify-Entwicklerbereich (und ggf. bei TIDAL)
     eintragen – Schritt-für-Schritt erklären.
   - **Kalender mit Outlook über Microsoft Graph** (OAuth PKCE, ohne SDK, ohne Secret). Konto:
     privat oder Uni (kein Firmenkonto); Uni-Konten können Fremd-Apps sperren → dann Ersatz.
     **Datenschutz (von der Besitzerin so freigegeben, in CLAUDE.md als Ausnahme eintragen):**
     Lesen der Termine nur auf dem PC; an die Band weiter nur „belegt von–bis“. Beim Eintragen
     einer Probe bekommt Microsoft **nur Zeitraum + Titel „Probe“** – kein Ort, keine
     Teilnehmer, kein Bandname, keine Notizen. Keine anderen Daten an Microsoft.
     Nur `login.microsoftonline.com` + `graph.microsoft.com`. Die Besitzerin (oder das Mitglied)
     muss einmal eine kostenlose App-Registrierung bei Microsoft anlegen – anleiten.
   - **Ersatz/zusätzlich: Kalender-Abo-Link (ICS)** von Outlook, nur lesen (falls Uni sperrt).
4. **Klassisches Design wieder wählbar:** Einstellungen → Anzeige → Design: „TE“ und
   „Klassisch“ (ohne „Nothing“). Gab es bis 15.12.2026 (siehe CHANGELOG „Nur noch TE-Design“;
   alten Code ggf. per `git fetch --depth=…` aus der Geschichte holen). Alle Funktionen gleich,
   nur Aussehen anders – auch die seit dem 15.12. neuen Bildschirme.
5. **Audio-Notizen pro Song** auf der Notizen-Seite: aufnehmen, mit Text versehen, einklappen
   und abhaken wie Textnotizen. **Ganze Band sieht sie.** Verschlüsselt hochladen wie
   Demo-Aufnahmen (Bucket `bp-files`). Android und Windows.
6. **Musik-Schnittmenge (Spotify UND TIDAL gleichwertig):** 5 Mitglieder, 4 mit Spotify, 1 mit
   TIDAL. Spotify-Grenze: max. 5 Nutzer je Client-ID, Premium für die Besitzerin des Zugangs
   (reicht). Spotify-eigene Listen (Mix der Woche, Daily Mix) evtl. nicht lesbar.
   - Ablauf: Ein Mitglied startet, wählt eigene Playlists (wenn möglich auch Lieblingssongs) und
     die **Genauigkeit k**. Alle anderen bekommen eine Mitteilung (Neuigkeiten/Benachrichtigung)
     und wählen ihre Playlists aus ihrem eigenen Konto. Auswerten, sobald alle mitgemacht haben,
     oder vorher per „Jetzt auswerten“.
   - Ergebnis: **je eine Liste für „genau k“, „genau k+1“ … „genau n“ Leute** (jeder Song nur in
     einer Liste). Bsp. k=3, 5 Teilnehmende → 3 Listen.
   - Songs über Titel + Hauptkünstler abgleichen (normalisiert, „Remaster“ u. Ä. ignorieren),
     nicht nur über Kennungen – wegen Fassungen und Spotify↔TIDAL.
   - Ergebnislisten verhalten sich wie Setlisten (zu Spotify/TIDAL übertragen usw.).
   - Songlisten gehen verschlüsselt an die Band, angezeigt wird nur das Ergebnis.
   - TIDAL-API vorab prüfen (Playlists/Favoriten des Nutzers lesen); wenn nicht möglich,
     Besitzerin informieren.

### Übergabe an den nächsten Chat (17.12.2026, 12:15)

**iPhone-Test nur auf Wunsch (neu, 17.12.2026):** Die iPhone-Prüfung läuft nicht mehr bei jedem
Push, sondern erst, wenn die Besitzerin „iPhone-Test“/„Apple-Test“ sagt (`gh workflow run ios.yml`).
**Noch nicht auf dem iPhone geprüft:** nichts (Stand 0.16.5, iPhone-Test und Release iPhone grün).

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
- **Android und Windows 0.16.7** sind veröffentlicht (18.12., Windows: Outlook-Abo-Link, Spotify/TIDAL). **0.16.5** (nur iPhone-Fix) ist die Grundlage des iPhone-Release. Bei HTTP 403 „Resource not
  accessible by integration“: einfach neu starten; hilft das nicht, Settings → Actions → General →
  Workflow permissions = „Read and write“ prüfen.
- **iPhone/SideStore 0.16.5** ist veröffentlicht (17.12., IPA an v0.16.5) – auf demselben Stand wie Android.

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

**Wartet auf andere:** Kalender bei Paul (Pixel 10, Android 17 = API 37, Google Kalender). Diagnose:
Lesen/Schreiben ja, Kalenderspeicher erreichbar, aber 0 Kalender und 0 Termine; Sync-Einstellungen
laut Paul korrekt. Vermutung: BandPlan und Google Kalender in verschiedenen Bereichen
(Arbeitsprofil, Privater Bereich, zweiter Nutzer). Paul soll das prüfen. Vorschlag an die
Besitzerin (wartet auf ihr Ok): Diagnose um Bereich/Profil und Anzahl sichtbarer Konten erweitern.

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

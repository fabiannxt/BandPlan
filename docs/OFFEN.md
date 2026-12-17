# Offene Punkte und Arbeitsstand

Kurzer Stand für die Weiterarbeit in einem neuen Chat.
Bitte bei jeder Änderung aktuell halten (Erledigtes löschen).

Stand: 17.12.2026

## Offen

Stand der Veröffentlichung: Android **0.16.2** (Abspiel-Anzeige, Mischpult-Pegel), Windows **0.16.0**,
iPhone/SideStore **0.15.0**.
iPhone-Prüfung für 05bb303 bekam keinen Mac (GitHub-Engpass) → am 17.12. 11:31 von Hand neu
gestartet; Ergebnis prüfen.

**0.16.0 (17.12.2026): Android und Windows veröffentlicht, iPhone ausdrücklich nicht**
(bleibt auf 0.15.0, bis die Besitzerin ein iPhone-Release möchte). Enthält:
- Wiedergabe bei geschlossener App (Android `PlaybackService`, iPhone `IosNowPlaying`;
  Wegwischen = Stopp).
- Windows-App aktualisiert sich selbst (GitHub 1×/Tag, Installation nach Bestätigung) – wirkt
  ab 0.16.0, 0.14/0.15 einmal von Hand aktualisieren.
- Mischpult ruckelt nicht mehr bei vielen Spuren; Abspiel-Leiste auch auf der Song-Seite.
- Workflows auf aktuelle GitHub-Bausteine; iPhone-Prüfung ohne Simulator-Start, wenn `iosApp/`
  unverändert (beim nächsten Release genau hinsehen).

**In Android 0.16.2, noch nicht für iPhone/Windows veröffentlicht:** Abspiel-Anzeige mit eigenen
Knöpfen und App-Bild; Mischpult-Punkt nach echtem Ton (`Loudness`, `audioEnvelope` je Plattform).

**Noch nicht umgesetzt / Lücken:**
- iPhone: Antippen einer Benachrichtigung öffnet jetzt Song/Neuigkeiten (auf `main`, Swift-
  `NotifyDelegate`) – erreicht iPhones erst mit dem nächsten iPhone-Release.
- Windows-Fehler „Name der Spur bearbeiten geht nicht“: Ursache unklar, wartet auf genaue
  Beschreibung der Besitzerin.
- Optional später: schnellere Benachrichtigungen über eigenen Push-Dienst (UnifiedPush) –
  bräuchte neue Ausnahme, nur bei Bedarf.

**Am echten Gerät noch nicht ausprobiert:** Windows-App am PC (Testschritte 143–152, 165),
Benachrichtigungen (153–158), Wiedergabe bei geschlossener App (159–164), Mischpult mit
vielen Spuren.

**Wartet auf andere:** Kalender bei Paul (Pixel 10, „keine Kalender gefunden“) – seine Zeile
„Diagnose: …“ (Mein Kalender → Aktualisieren).

**„Contributors“ bei Releases (geprüft 17.12.2026):** Kein fremder Zugriff. Ursache: In den
Notizen von v0.13.0 und v0.15.0 stand „@Name“/„@DICH“ (aus dem CHANGELOG) → GitHub zeigt die
gleichnamigen fremden Konten als Contributors und hat sie benachrichtigt. Alle 219 Commits sind
von Claude bzw. github-actions, alle Abläufe von fabiannxt gestartet, keine PRs/Issues/Forks,
alle Releases von github-actions. Künftige Notizen werden entschärft (`release.yml`). Die zwei
alten Notizen zu bearbeiten wurde aus der Claude-Umgebung blockiert → Besitzerin kann das
selbst (Release → Bearbeiten → `@Name` in Backticks) oder ausdrücklich darum bitten.
Nicht prüfbar von hier: Mitarbeiter, Webhooks, Deploy-Keys, Secrets (Settings).

**Aufräumen (nur die Besitzerin kann es):** Zweige `windows` und `medien` auf GitHub löschen
(Branches → Mülleimer); schadet aber nicht, wenn sie bleiben.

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

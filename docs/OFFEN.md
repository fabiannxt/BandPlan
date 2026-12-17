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
- **In Besprechung (17.12.2026), noch nichts umsetzen:**
  - **Benachrichtigungen** (früher abgelehnt, jetzt neu gewünscht): Vorschlag = Abfrage im
    Hintergrund (Android WorkManager, ~15–30 min, keine Google-Dienste, kein Dauer-Symbol),
    iPhone nur unzuverlässig (Hintergrundaktualisierung), Windows nur bei offener App.
    Einstellungen je Art (Proben, Aufnahmen, Kommentare, Notizen, @Erwähnung, Setlists,
    Mitglieder), je Band, Ruhezeiten. Wartet auf ihre Entscheidung.
  - **Mischpult-Anzeige:** einfache Markierung „spielt“ oder echter Pegel je Spur
    (Lautstärkekurve einmal aus der Datei berechnen, ohne Mikrofon). Wartet auf Entscheidung.
  - **Wischen woanders** vorgeschlagen: Blätter eines Songs (Akkorde/Text/Tabs), zwischen
    Setlists; am PC Pfeiltasten. Wartet auf Entscheidung.
  - **Windows-Fehler „Name der Spur bearbeiten geht nicht“:** Ursache unklar, nachgefragt,
    was genau passiert. (Fenster war evtl. höher als der Bildschirm – jetzt angepasst.)
- **Noch nicht veröffentlicht (auf `main`):** Wischen in „Mein Kalender“, Enter speichert,
  Windows-Fenster passt sich an. Mit dem nächsten Release (danach auch Release Windows).
- Zweig `windows` (Entwicklung) liegt noch auf GitHub; Löschen ist aus der
  Claude-Umgebung nicht erlaubt. Kann die Besitzerin auf GitHub löschen, schadet aber nicht.
- **Kalender bei Paul** (Pixel 10, Google Kalender, „keine Kalender gefunden“):
  Vorschläge sind gegeben, wir warten auf seine Zeile „Diagnose: …“
  (Mein Kalender → Aktualisieren).

## Bewusst nicht umgesetzt (von der Besitzerin abgelehnt)

- Suche in der App.
- Foto zu Text (Noten/Texte abfotografieren).
- Benachrichtigungen oder Vordergrunddienst für den Abgleich im Hintergrund.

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

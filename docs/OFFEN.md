# Offene Punkte und Arbeitsstand

Kurzer Stand für die Weiterarbeit in einem neuen Chat.
Bitte bei jeder Änderung aktuell halten (Erledigtes löschen).

Stand: 16.12.2026

## Offen

- **Noch nicht veröffentlicht (auf `main`):** Wiedergabe läuft beim Sperren
  des iPhones weiter; Mac-Typ beim iPhone-Release wählbar, Standard jetzt `macos-26`.
  Kommt mit dem nächsten Release.
- **Windows-App für Demos (geplant 17.12.2026, noch nicht begonnen):** Demos am PC
  hören und hochladen (direkt aus Ableton). Entschieden: PC tritt als **eigenes Mitglied**
  per Einladungslink bei; Umfang erst **nur Demos** (später evtl. mehr); Windows ist
  **Ausnahme** von „Android und iPhone gleich“. Vorgehen vorgeschlagen (Desktop-Ziel in
  `shared/`, Modul `desktopApp/`, Audio über Windows Media Foundation, Workflow
  „Release Windows“), wartet auf ihr Okay zum Start.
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
- Neue `UiActions`-Methoden auch in `app/.../Previews.kt` (Platzhalter) ergänzen.

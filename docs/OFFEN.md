# Offene Punkte und Arbeitsstand

Kurzer Stand für die Weiterarbeit in einem neuen Chat.
Bitte bei jeder Änderung aktuell halten (Erledigtes löschen).

Stand: 16.12.2026

## Offen

- **iPhone-Release 0.13.0:** Android 0.13.0 ist draußen. Das iPhone-Release
  scheiterte dreimal an GitHub (kein Mac verfügbar bzw. falscher Mac-Typ),
  nicht am Code: Die iPhone-Prüfung vom 16.12. lief durch.
  4. Start am 16.12. um 19:15 Uhr (Lauf 49869310117). Prüfen, ob die IPA an
  v0.13.0 hängt und `sidestore/source.json` auf 0.13.0 steht.
- **Noch nicht veröffentlicht (auf `main`):** Wiedergabe läuft beim Sperren
  des iPhones weiter; Mac-Typ beim iPhone-Release wählbar.
  Kommt mit dem nächsten Release.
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
- Neue `UiActions`-Methoden auch in `app/.../Previews.kt` (Platzhalter) ergänzen.

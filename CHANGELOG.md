# Änderungen

## Unveröffentlicht

### 14.12.2026 (abends)
- Die App liest deinen Kalender jetzt nur noch, wenn du auf
  „Meinen Kalender laden und teilen“ tippst. Vorher passiert gar nichts.
- „Mein Kalender“ zeigt den zuletzt geladenen Stand.
- Bei jedem Mitglied steht, wann es seinen Kalender zuletzt geladen hat.
- Die Kalender-Liste in den Einstellungen erscheint erst auf Knopfdruck.

### 14.12.2026
- Erste Version der App:
  - Eigenes Profil mit Name und Bild
  - Band gründen und Mitglieder per Einladung (Link zum Einfügen) aufnehmen
  - Mehrere Bands gleichzeitig möglich
  - „Mein Kalender“: zeigt deine Termine aus Google-, Samsung- oder
    anderen Kalendern auf dem Handy (nur lesen)
  - „Gemeinsamer Kalender“: grün = alle haben Zeit,
    rot = jemand kann nicht, mit Namen dazu
  - Auswahl, welche Kalender zählen (z. B. ohne Geburtstage)
  - Sicherung als Datei speichern und laden
- Kleiner Weiterleitungs-Server (`server/`): leitet nur verschlüsselt weiter,
  merkt sich nichts auf der Festplatte.
- Automatischer Build mit Tests auf GitHub.
- Entschieden: Die Handys gleichen sich über einen eigenen kleinen
  Weiterleitungs-Server ab. Alles ist verschlüsselt, der Server kann
  nichts lesen.
- Lizenz: GNU GPL v3. Damit muss jede veränderte Version
  ebenfalls offen bleiben.

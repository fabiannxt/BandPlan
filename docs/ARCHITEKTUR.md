# BandPlan – Bauplan

## Überblick

```
Handy A ──┐                         ┌── Handy B
          │  verschlüsselt (AES)    │
          └──► Weiterleitungs- ◄────┘
               Server (eigener)
               liest nichts, speichert nichts auf Platte
```

## App (Android, Kotlin, Jetpack Compose)

- **Profil statt Konto:** Name und Profilbild werden auf dem Handy angelegt.
  Es gibt kein zentrales Konto und kein Passwort. Jedes Handy bekommt eine
  zufällige Geräte-ID.
- **Band gründen:** Die App erzeugt einen zufälligen Band-Schlüssel (256 Bit).
- **Einladen:** Der Einladungslink enthält Server-Adresse und Band-Schlüssel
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

| Berechtigung    | Grund                                         |
|-----------------|-----------------------------------------------|
| `READ_CALENDAR` | Eigene belegte Zeiten lesen                   |
| `INTERNET`      | Nur Verbindung zum bandeigenen Server         |

### Bibliotheken

Nur quelloffen und ohne Google-Datenübertragung:
AndroidX/Compose, kotlinx.serialization, OkHttp (WebSocket).
Verschlüsselung mit dem in Android eingebauten `javax.crypto` (AES-GCM).

## Weiterleitungs-Server (`server/`)

- Kleines Kotlin-Programm (Ktor), läuft als einzelne Datei oder Docker-Container.
- Jede Band ist ein „Raum“. Die Raum-Kennung ist ein Hash des Band-Schlüssels,
  der Server kennt den Schlüssel selbst nicht.
- Nachrichten werden an alle verbundenen Handys im Raum weitergeleitet.
- Damit der Abgleich auch klappt, wenn nicht alle gleichzeitig online sind,
  hält der Server **pro Person den letzten verschlüsselten Stand im
  Arbeitsspeicher** (nicht auf Festplatte). Er wird bei jeder Änderung
  überschrieben und nach 14 Tagen ohne Aktualisierung gelöscht.
  Bei einem Neustart des Servers ist alles weg; die Handys schicken
  ihren Stand dann einfach neu.
- Keine Logs mit Inhalten oder IP-Adressen.

## Später möglich

- Probentermin direkt in den Kalender eintragen (Schreibrecht)
- QR-Code zum Einladen

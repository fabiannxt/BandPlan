# BandPlan auf dem iPhone – Schritt-für-Schritt-Anleitung

BandPlan gibt es nicht im App Store (das kostet 99 € im Jahr). Stattdessen kommt
die App über **SideStore** aufs iPhone: eine kostenlose, quelloffene „App-Store-App“,
die Apps mit einer normalen, kostenlosen Apple-ID selbst unterschreibt.

Dauer beim ersten Mal: etwa **30–45 Minuten**. Danach kommen Updates mit
zwei Fingertipps.

---

## Was du brauchst

- **Das iPhone** des Bandmitglieds, mit iOS 15 oder neuer
  (*Einstellungen → Allgemein → Info → iOS-Version*).
- **Einen Computer** (Windows oder Mac) – nur für die Ersteinrichtung.
- **Ein USB-Kabel**, das Daten überträgt (am besten das Original-Ladekabel).
- **Eine Apple-ID** mit Passwort (die normale des Mitglieds genügt).
  Tipp: Wer möchte, legt sich für SideStore eine eigene, zweite Apple-ID an.
- **WLAN** für Computer und iPhone.
- **Den iPhone-Code** (wird mehrmals abgefragt).

> **Gut zu wissen:** Mit einer kostenlosen Apple-ID gelten Apps nur **7 Tage**.
> SideStore verlängert sie automatisch im Hintergrund, wenn die App
> **LocalDevVPN** verbunden ist (Teil 6). Läuft BandPlan doch einmal ab, startet die App
> nicht mehr. Die Daten bleiben aber erhalten: einmal verlängern, und alles ist wieder da.

---

## Teil 1 – Am iPhone vorbereiten (2 Minuten)

1. **App Store** öffnen, nach **LocalDevVPN** suchen und die App installieren
   (kostenlos, Entwickler „jkcoxson“).
2. LocalDevVPN **noch nicht** einrichten – das kommt in Teil 4.

## Teil 2 – Am Computer vorbereiten (10 Minuten)

**Nur bei Windows:**

1. **iTunes** von Apple installieren (Microsoft Store → „iTunes“ suchen → Laden).
   iTunes muss nicht benutzt werden; es bringt nur den Treiber für das iPhone mit.

**Windows und Mac:**

2. **iloader** herunterladen – nur von der offiziellen Seite <https://iloader.app>
   oder von <https://github.com/nab138/iloader/releases/latest>:
   - Windows: Datei `iloader-windows-x64.msi`
   - Mac: Datei `….dmg`
3. Installieren und öffnen.

## Teil 3 – SideStore aufs iPhone bringen (10 Minuten)

1. In iloader auf **Add Account +** klicken und mit der **Apple-ID** anmelden.
   (Falls ein Bestätigungscode kommt: vom iPhone abtippen.)
2. Das iPhone **per Kabel** an den Computer anschließen und entsperren.
   Fragt das iPhone **„Diesem Computer vertrauen?“** → **Vertrauen** → Code eingeben.
3. In iloader unter **Devices** das iPhone auswählen
   (falls es fehlt: **Refresh Devices**).
4. Unter **Installers** auf **SideStore (Stable)** klicken und warten, bis
   „fertig“ erscheint. iloader legt dabei auch die **Kopplungsdatei** (pairing file)
   aufs iPhone. Sie verbindet iPhone und SideStore, damit es später ohne Computer geht.
5. Kabel abziehen. Der Computer wird ab jetzt nur noch im Notfall gebraucht.

## Teil 4 – SideStore auf dem iPhone freischalten (5 Minuten)

1. **Einstellungen → Allgemein → VPN & Geräteverwaltung** öffnen. Dort auf die
   E-Mail der Apple-ID tippen, dann auf **„… vertrauen“** und noch einmal
   **Vertrauen**.
2. **Einstellungen → Datenschutz & Sicherheit** öffnen, ganz nach unten scrollen
   und **Entwicklermodus** einschalten. Das iPhone startet neu. Danach
   **Aktivieren** antippen und den Code eingeben.
   (Ab iOS 16; bei iOS 15 gibt es diesen Schalter nicht, einfach überspringen.)
3. **LocalDevVPN** öffnen → **Connect** → **Erlauben** → Code eingeben.
   Oben erscheint jetzt „VPN“. **Diese App bleibt ab jetzt immer verbunden.**
4. **SideStore** öffnen. Mitteilungen und „Geräte im lokalen Netzwerk“ **erlauben**.
5. Unten auf **Meine Apps** tippen und dann rechts neben SideStore auf
   **7 TAGE**. Mit **derselben Apple-ID** wie in iloader anmelden.
   SideStore verlängert sich jetzt selbst.

## Teil 5 – BandPlan installieren (3 Minuten)

1. In SideStore unten auf **Quellen** (Sources) → oben **+** tippen.
2. Diese Adresse eingeben (genau so):

   ```
   https://raw.githubusercontent.com/fabiannxt/BandPlan/main/sidestore/source.json
   ```

   → **Hinzufügen**. Nachfragen bestätigen.
3. Unten auf **Durchsuchen** (Browse) → **BandPlan** → **Laden** (Free).
   Warten, bis die Installation fertig ist (LocalDevVPN muss verbunden sein).
4. BandPlan erscheint auf dem Home-Bildschirm.

**Plan B (falls die Quelle nicht klappt):** In Safari
<https://github.com/fabiannxt/BandPlan/releases/latest> öffnen, die Datei
`BandPlan-….ipa` laden. In SideStore → **Meine Apps** → oben **+** → die Datei aus
„Downloads“ wählen. Updates kommen dann allerdings nicht automatisch.

## Teil 6 – BandPlan einrichten

1. **BandPlan öffnen** → Profil anlegen (Name, Instrument, auf Wunsch Foto).
2. **Kalender verbinden:** Wenn BandPlan fragt, **Vollzugriff erlauben**.
   BandPlan teilt mit der Band nur **„belegt von–bis“**, nie Titel, Ort oder Grund.
3. **Outlook-Kalender einbinden** (privates Outlook-/Hotmail-Konto):
   *Einstellungen → Apps → Kalender → Kalenderaccounts → Account hinzufügen →
   Outlook.com* → anmelden → **Kalender** einschalten → Sichern.
   (Bei älterem iOS: *Einstellungen → Kalender → Accounts*.)
   Der **iCloud-Kalender** ist normalerweise schon da.
   Danach in BandPlan unter **Mein Kalender** die gewünschten Kalender anhaken.
4. **Der Band beitreten:** Die Besitzerin erstellt in BandPlan eine Einladung und
   schickt sie (z. B. per Messenger). Auf dem iPhone den Text **kopieren** →
   in BandPlan **„Einladung einfügen“**. Ist die Einladung ein antippbarer Link,
   öffnet BandPlan sich auch direkt.
5. **Spotify (optional):** Die Besitzerin trägt vorher die Spotify-E-Mail des
   Mitglieds im Spotify-Entwicklerbereich unter **User Management** ein
   (höchstens 5 Personen, siehe UEBERGABE.md). Dann in BandPlan Spotify verbinden.
   Für **Tidal** ist nichts vorzubereiten.

**Bedienung wie auf Android**, mit einem Unterschied: Es gibt keine Zurück-Taste.
Zurück geht es mit dem **Pfeil oben links** oder durch **Wischen vom linken
Bildschirmrand nach rechts**.

---

## Pflege: so bleibt BandPlan aktuell und läuft weiter

### Jede Woche: verlängern (meist automatisch)

- **LocalDevVPN immer verbunden lassen.** Dann verlängert SideStore die Apps
  im Hintergrund von selbst.
- Zur Sicherheit etwa **einmal pro Woche**: LocalDevVPN öffnen (verbunden?) →
  SideStore → **Meine Apps** → oben **Alle aktualisieren** (Refresh All).
  Rechts neben jeder App steht, wie viele Tage sie noch gilt.
- Bequem: In der **Kurzbefehle**-App eine Automation anlegen
  (*Automation → Tageszeit, täglich → SideStore „Refresh All“*).

### Neue BandPlan-Version installieren

1. SideStore öffnen → **Meine Apps**. Gibt es eine neue Version, steht bei
   BandPlan **Aktualisieren** (Update).
2. Antippen, warten – fertig. **Alle Daten bleiben erhalten.**

### Daten sichern (wichtig!)

BandPlan speichert alles nur auf dem iPhone, nicht in der iCloud.
Wird die App gelöscht, sind die Daten weg. Deshalb ab und zu:
**BandPlan → Einstellungen → Sicherung speichern** (z. B. in „Dateien“ → iCloud
Drive oder auf dem iPhone). Spotify-/Tidal-Anmeldung ist bewusst nicht in der Sicherung.

---

## Wenn etwas nicht klappt

| Problem | Lösung |
|---|---|
| BandPlan startet nicht / schließt sofort | App ist abgelaufen. LocalDevVPN verbinden → SideStore → Meine Apps → **Alle aktualisieren**. Daten sind noch da. |
| SideStore selbst startet nicht mehr | SideStore ist abgelaufen. Am Computer iloader öffnen, iPhone anschließen, **SideStore (Stable)** erneut installieren (Teil 3). Danach BandPlan in SideStore aktualisieren. |
| SideStore meldet Fehler beim Verlängern/Installieren | 1. LocalDevVPN verbunden? 2. WLAN an? 3. iPhone neu starten. 4. Nach einem **iOS-Update** ist oft die Kopplungsdatei ungültig: iloader → iPhone anschließen → Kopplungsdatei neu setzen (**Pairing**/**Manage Pairing File** → SideStore). |
| „Maximale Anzahl Apps“ | Mit kostenloser Apple-ID gehen höchstens 3 Apps gleichzeitig (SideStore zählt mit). Andere SideStore-Apps entfernen. |
| Verlängern klappt gar nicht mehr (neue iOS-Version) | Apple ändert manchmal etwas, bis SideStore nachzieht. Übergangsweise **am Computer verlängern**: iloader öffnen, iPhone anschließen, unter **Installers** die BandPlan-Datei (`.ipa` von der Release-Seite) installieren. Die Daten bleiben erhalten. |
| Termine fehlen | BandPlan → Mein Kalender: richtige Kalender angehakt? *Einstellungen → Apps → BandPlan → Kalender*: **Vollzugriff**? Outlook-Konto: in *Einstellungen → Apps → Kalender → Kalenderaccounts* ist „Kalender“ eingeschaltet? |
| Eine Demo-Spur spielt nicht | Das iPhone spielt kein OGG/Opus. Die Spur am besten als MP3, M4A oder WAV hochladen. |

---

## Was auf dem iPhone anders ist als auf Android

- **Zurück:** Pfeil oben links oder vom linken Rand wischen.
- **Terminfarben:** Der iPhone-Kalender kennt keine Farben pro Termin; eingetragene
  Proben nehmen die Farbe des gewählten Kalenders.
- **Audioformate:** MP3, M4A/AAC, WAV, FLAC, AIFF gehen; OGG/Opus nicht.
- **Kein Hintergrund:** Wie auf Android arbeitet BandPlan nur, solange die App offen ist.

## Datenschutz

Auf dem iPhone gelten dieselben Regeln wie auf Android: kein Tracking, keine Werbung,
keine Analyse-Dienste. Die App verbindet sich nur mit der bandeigenen Datenbank (nur
verschlüsselte Daten) und, wenn verbunden, mit Spotify/Tidal. Die App-Daten sind
von der iCloud-Sicherung ausgenommen. SideStore und LocalDevVPN sind nötig, um die App ohne
App Store zu installieren; der VPN-Tunnel bleibt **auf dem iPhone** und leitet keinen
Internetverkehr woandershin.

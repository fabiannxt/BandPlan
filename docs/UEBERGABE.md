# BandPlan – Übergabe und Betrieb

Alles, was man braucht, um BandPlan zu verteilen, zu installieren und am Laufen
zu halten. Wird bei jedem Release mitgepflegt.

Aktuelle Version: **0.16.6** (18.12.2026; Windows 0.16.6, iPhone 0.16.5 – iPhone wird eingestellt)

## Für Bandmitglieder: installieren und aktuell halten

BandPlan gibt es nicht im Play Store. Die App kommt direkt von der Release-Seite
auf GitHub: <https://github.com/fabiannxt/BandPlan/releases>

**Empfohlen: mit Obtainium (automatische Update-Hinweise, kostenlos)**

1. Obtainium installieren – aus F-Droid oder von
   <https://github.com/ImranR98/Obtainium/releases> (Datei `…arm64-v8a….apk`).
   Android fragt, ob der Browser Apps installieren darf → erlauben.
2. In Obtainium: **App hinzufügen** → Quelle
   `https://github.com/fabiannxt/BandPlan` → **Hinzufügen** → **Installieren**.
3. Fertig. Obtainium meldet sich, sobald es eine neue Version gibt; ein Tipp
   auf **Aktualisieren** genügt. Deine Daten bleiben dabei erhalten.

**Ohne Obtainium:** Auf der Release-Seite die neueste `BandPlan-….apk`
herunterladen und öffnen. Für Updates dasselbe mit der neuen Version.

Danach: BandPlan öffnen → Profil anlegen → Einladungslink der Band antippen.

**Windows-PC (nur Demos):** Auf der Release-Seite die neueste `BandPlan-….msi`
herunterladen und öffnen. Windows warnt einmal, weil die App nicht von Microsoft
signiert ist: **Weitere Informationen → Trotzdem ausführen**. Installiert wird ohne
Administrator-Rechte, nur für dich; danach im Startmenü **BandPlan**. Beim ersten Start
einen Namen für den PC wählen (z. B. „Fabian (PC)“) und die Einladung der Band einfügen –
der PC wird ein eigenes Mitglied, nur für Demos (kein Kalender, keine Proben).
Tonspuren (z. B. Ableton-Export als WAV) einfach ins Fenster ziehen.
**Wichtig:** Vorher sollten alle Handys der Band mindestens Version 0.14.0 haben –
ältere Versionen warten sonst bei Proben auf die Zustimmung des PCs.
Updates: Ab Version 0.16.0 fragt die Windows-App von selbst (höchstens einmal am Tag), wenn es
eine neue Version gibt, und installiert sie auf Wunsch. Sonst: neue MSI herunterladen und öffnen
(Daten bleiben erhalten).

**Benachrichtigungen (ab 0.15.0):** Einstellungen → Benachrichtigungen. Android fragt einmal nach
der Erlaubnis. Manche Samsung-/Xiaomi-Handys bremsen Apps im Hintergrund: dann in den
Android-Einstellungen bei BandPlan Akku → „Nicht eingeschränkt“ wählen. iPhone: Mitteilungen
erlauben und „Hintergrundaktualisierung“ für BandPlan anlassen; iOS bestimmt, wie oft.

**iPhone:** über SideStore (kostenlos, mit normaler Apple-ID). Ausführliche
Schritt-für-Schritt-Anleitung mit Pflege und Hilfe bei Problemen:
[`docs/IPHONE.md`](IPHONE.md). Kurzfassung: einmalig am Computer mit *iloader*
SideStore installieren, auf dem iPhone LocalDevVPN verbinden, in SideStore die Quelle
`https://raw.githubusercontent.com/fabiannxt/BandPlan/main/sidestore/source.json`
hinzufügen und BandPlan laden. Updates: SideStore → Meine Apps → Aktualisieren.
Apps mit kostenloser Apple-ID gelten 7 Tage; SideStore verlängert automatisch,
solange LocalDevVPN verbunden ist.

## Für die Besitzerin: einmalige Einrichtung

### 1. Signaturschlüssel anlegen (einmalig, niemals verlieren!)

Mit diesem Schlüssel wird jede Version „unterschrieben“. Android installiert
Updates nur, wenn die Unterschrift gleich bleibt. **Geht der Schlüssel verloren,
können keine Updates mehr ausgeliefert werden** – alle müssten neu installieren
und verlieren ihre Daten auf dem Handy.

1. Android Studio → Menü **Build → Generate Signed App Bundle / APK…**
   → **APK** → **Next**.
2. Bei „Key store path“ auf **Create new…**:
   - Speicherort: z. B. `Dokumente\BandPlan-Schluessel\bandplan.jks`
     (**nicht** im Projektordner!)
   - Passwort ausdenken (= Keystore-Passwort)
   - Alias: `bandplan`, Passwort (= Schlüssel-Passwort, darf gleich sein),
     Gültigkeit: 50 Jahre, Vorname/Nachname: beliebig (z. B. „BandPlan“)
   - **OK** → im nächsten Fenster **Abbrechen** (wir brauchen nur die Datei).
3. Die Datei `bandplan.jks` und beide Passwörter zusätzlich sicher aufbewahren
   (Passwort-Manager, USB-Stick).

### 2. Schlüssel als GitHub-Secrets hinterlegen

1. In Windows **PowerShell** öffnen und eingeben (Pfad anpassen):
   `[Convert]::ToBase64String([IO.File]::ReadAllBytes("$HOME\Documents\BandPlan-Schluessel\bandplan.jks")) | Set-Clipboard`
   → der Schlüssel liegt jetzt als Text in der Zwischenablage.
2. GitHub → Repository **BandPlan** → **Settings → Secrets and variables →
   Actions → New repository secret**, vier Stück anlegen:
   - `BANDPLAN_KEYSTORE_BASE64` → einfügen (Strg+V)
   - `BANDPLAN_KEYSTORE_PASSWORD` → Keystore-Passwort
   - `BANDPLAN_KEY_ALIAS` → `bandplan`
   - `BANDPLAN_PASSWORD` → Schlüssel-Passwort
3. Zwischenablage leeren (irgendein anderes Wort kopieren).

### 3. Eigene Test-App umstellen (einmalig beim ersten Release)

Die Test-App aus Android Studio hat eine andere Unterschrift als die
Release-Version. Deshalb: BandPlan → Einstellungen → **Sicherung erstellen** →
Test-App deinstallieren → Release-Version installieren → Sicherung einspielen.

## Testen neben der echten App

- ▶ in Android Studio installiert **„BandPlan Test“** – eine eigene App neben der
  echten BandPlan (aus Obtainium). Eigene Daten, eigene Einladungslinks
  (`bandplantest://…`), keine Berührung mit der echten App.
  Unterscheiden: Die echte App hat „BP“-Punkte auf Graphit, die Test-App auf Schwarz.
- Zum Testen in der Test-App ein eigenes Test-Profil und eine **Test-Band** anlegen
  (zweites Handy einladen), nicht der echten Band beitreten.
- Spotify/Tidal in der Test-App: Im jeweiligen Entwicklerbereich zusätzlich die
  Rücksprung-Adressen `bandplantest://auth/spotify` bzw. `bandplantest://auth/tidal`
  eintragen.

## Updates und Daten

Ein normales Update (Obtainium → Aktualisieren) behält **alle** Daten: Profil,
Bands, Spotify-/Tidal-Verbindung, Einstellungen, heruntergeladene Aufnahmen.
Nur ein Wechsel auf eine anders signierte App (einmalig von der alten Test-App zur
Release-Version) braucht Neuinstallation; dann über die Sicherung umziehen.
Nicht in der Sicherung: Spotify-/Tidal-Anmeldung (Sicherheit) und heruntergeladene
Aufnahmen (werden bei Bedarf neu geladen). Die Kalender-Berechtigung fragt Android
nach einer Neuinstallation neu ab.

**Windows (ab 0.16.3):** Die Daten liegen in `%LOCALAPPDATA%\BandPlan-Daten`, getrennt vom
Programm (`%LOCALAPPDATA%\BandPlan`). Update und Neuinstallieren lassen sie stehen; die App bleibt
in der Band angemeldet. „Jetzt aktualisieren“ installiert ohne Assistent und öffnet die App
danach wieder. Bis 0.16.0 lagen die Daten im Programmordner – beim Wechsel von 0.16.0 vorher den
Ordner `BandPlan` kopieren und die Kopie `BandPlan-Daten` nennen, sonst ist eine neue Einladung
nötig.

## Ein neues Release

„jetzt neues release“ an Claude schreiben. Claude erhöht die Versionsnummer,
pflegt CHANGELOG und diese Datei und startet **Actions → Release**. GitHub baut,
testet (Unit-Tests, Android-Emulator, iPhone-Simulator), unterschreibt und
veröffentlicht die APK und die iPhone-Datei (IPA). Obtainium (Android) und SideStore
(iPhone) melden die neue Version dann bei allen. Android und iPhone werden **getrennt**
veröffentlicht: **Release Android** (APK, etwa 10 Minuten) und, wann immer du willst,
**Release iPhone**. Das iPhone-Release baut immer den Stand des neuesten
Android-Releases – das iPhone bekommt damit alle Funktionen, egal wie viele
Android-Releases dazwischen lagen. Es dauert wegen des Macs von GitHub 30–90 Minuten.
Genauso gibt es **Release Windows** (MSI für den PC, etwa 10–15 Minuten): baut ebenfalls
den Stand des neuesten Android-Releases und hängt die MSI daran.

## Betrieb

- **Supabase (kostenloser Tarif):** wird nach einer Woche ohne Nutzung pausiert.
  Der Ablauf **Supabase wachhalten** ruft die Datenbank alle drei Tage kurz auf.
  Hinweis: GitHub schaltet geplante Abläufe ab, wenn 60 Tage lang nichts am
  Repository geändert wurde – dann unter Actions wieder einschalten.
  Grenzen: 500 MB Datenbank, 1 GB Dateien (Demos), 50 MB pro Datei.
- **Spotify (Development Mode, kostenlos):** Das Spotify-Konto der Besitzerin
  braucht Premium. Höchstens 5 Personen; jede, die Spotify verbinden will, im
  Spotify-Entwicklerbereich unter **User Management** mit Namen und
  Spotify-E-Mail eintragen.
- **Tidal:** keine Freischaltung einzelner Personen nötig.
- **iPhone (SideStore):** kostenlos, kein Apple-Entwicklerkonto nötig. Die IPA ist
  unsigniert; SideStore unterschreibt sie auf dem iPhone mit der Apple-ID des Mitglieds.
  Die SideStore-Quelle liegt in `sidestore/source.json` und wird beim Release
  automatisch aktualisiert. Die iPhone-App wird auf dem Mac von GitHub gebaut
  (Ablauf **iPhone**; bei öffentlichem Repository kostenlos).
- **Windows-App:** unsigniert (ein Zertifikat von Microsoft kostet jährlich Geld),
  deshalb die einmalige Warnung beim Installieren. Enthält FFmpeg (freie Software, LGPL)
  zum Umwandeln und Abspielen; es läuft nur auf dem PC. Daten liegen in
  `%LOCALAPPDATA%\BandPlan`. Gebaut auf dem Windows-Rechner von GitHub
  (bei öffentlichem Repository kostenlos).
- **Android-Entwicklerbestätigung (ab 2027 auch in Deutschland geplant):** Für
  Apps außerhalb des Play Stores gibt es ein **kostenloses Konto für begrenzte
  Verteilung** (bis 50 Geräte). Rechtzeitig vorher anlegen; Claude erinnert daran.
  GrapheneOS/LineageOS sind nicht betroffen.

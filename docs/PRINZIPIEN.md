# Prinzipien für die App-Entwicklung

Dieses Dokument hält alle Regeln und Prinzipien fest, nach denen BandPlan entwickelt
wird – die von Anfang an und die, die im Laufe der Zeit dazugekommen sind. Es ist so
geschrieben, dass es **als Grundlage für neue Apps** taugt: einfach komplett zu Beginn
eines neuen Projekts einfügen und den Abschnitt „Projektsteckbrief“ anpassen.

> **Für die KI / Entwicklerin, die das hier liest:** Alle Regeln gelten, bis die
> Besitzerin ausdrücklich etwas anderes sagt. Ausnahmen werden mit Datum im
> Projekt festgehalten (z. B. in `CLAUDE.md`). Stand dieses Dokuments: 16.12.2026.

---

## 0. Projektsteckbrief (für jede neue App anpassen)

- **Name:** …
- **Zweck in einem Satz:** …
- **Erste Funktionen:** …
- **Plattformen:** Android zuerst; weitere (z. B. Windows) über gemeinsamen Code (siehe Abschnitt 6).
- **Wer benutzt sie:** eine kleine Gruppe (Band, Verein, Familie, Freunde) – keine Massen-App.
- **Ausnahmen von den Datenschutzregeln** (mit Datum): keine / …

---

## 1. Grundhaltung

1. **Datenschutz ist nicht verhandelbar.** Er geht vor Bequemlichkeit, vor Funktionen
   und vor schnellerer Entwicklung.
2. **Kostenlos.** Keine laufenden Kosten: kein bezahlter Server, kein Abo, kein
   kostenpflichtiges Entwicklerkonto, keine kostenpflichtigen Bibliotheken. Wo ein Dienst
   eine Gratis-Stufe hat, wird so gebaut, dass sie reicht.
3. **Quellcode offen** (z. B. GPLv3, öffentliches GitHub-Repository).
4. **Die Besitzerin ist Laie.** Die Entwicklung nimmt ihr die Programmierarbeit
   vollständig ab. Sie soll nichts installieren, nichts kompilieren, nichts in Android
   Studio einstellen müssen (außer zum Ausprobieren, wenn sie will).
5. **Nichts geht verloren.** Weder Daten noch Funktionen (siehe Abschnitte 4 und 8).

---

## 2. Datenschutz und Sicherheit

### 2.1 Keine Fremden
- **Kein Tracking, keine Analytics, keine Werbung, keine Absturzmelde-Dienste** –
  in keiner Form, auch nicht „anonym“.
- **Keine Google Play Services, kein Firebase, keine Google-Bibliotheken mit
  Datenübertragung.** Die App muss auf GrapheneOS/LineageOS ohne Google-Dienste laufen.
  AndroidX und andere Bibliotheken ohne Netzwerkzugriff sind erlaubt.
- **Keine Verbindungen zu Drittservern.** Jede Ausnahme wird einzeln mit der Besitzerin
  abgesprochen, mit Datum festgehalten und so eng wie möglich beschrieben
  (welcher Dienst, wofür, welche Daten, welche Zugriffswege).
- Kein SDK eines Dienstes, wenn es auch mit einfachen HTTP-Anfragen geht
  (SDKs bringen oft Tracking und unnötige Rechte mit).

### 2.2 Wenn ein Server nötig ist
- Der Server ist **dumm**: Er speichert nur **Ende-zu-Ende-verschlüsselte** Daten und
  kann nichts lesen. Schlüssel entstehen und bleiben auf den Handys.
- Zugriff nur über wenige, eng definierte Funktionen (z. B. `get`, `put`, `leave`),
  kein direkter Tabellenzugriff, kein Login-System des Anbieters.
- Echtzeit-Signale sind **inhaltslos** („hier hat sich etwas geändert“) – die Daten
  holt sich die App danach verschlüsselt selbst.
  Ausnahme (28.12.2026): „Zusammen aufnehmen“ schickt darüber kurze, mit dem Bandschlüssel verschlüsselte Nachrichten.
- **Mikrofon** (28.12.2026): Niemand wird aufgenommen, ohne selbst zu starten oder beizutreten; eine laufende Aufnahme
  ist immer sichtbar (Benachrichtigung). Geräte dürfen im selben WLAN direkt miteinander reden, nur verschlüsselt.
- **Große neue Funktionen abschaltbar bauen** (28.12.2026): eigener Ordner, ein Hauptschalter, ein einziger Commit –
  damit sie sich leicht wieder zurücknehmen lassen.
- Dateien (z. B. Audio) werden **vor dem Hochladen auf dem Handy verschlüsselt**;
  Dateinamen sind zufällig, Ordner für Fremde nicht auflistbar, nur neue Dateien anlegen
  (kein Überschreiben), Größenbegrenzung. Gelöschtes darf seinen Platz freigeben –
  das ist eine bewusste Abwägung mit der Besitzerin (wer den Pfad kennt, könnte löschen).
- Server-Standort möglichst in der EU.

### 2.3 Externe Dienste mit Konto (z. B. Spotify, Tidal)
- Nur nach ausdrücklicher Anmeldung des Mitglieds, **OAuth mit PKCE ohne Secret**,
  ohne SDK.
- Zugangsdaten bleiben **nur auf dem Handy** und kommen **nicht** in Sicherungsdateien.
- Bilder (z. B. Cover) nur von den offiziellen Bild-Servern des Dienstes, nur im
  Arbeitsspeicher, nicht dauerhaft gespeichert.
- **Erst prüfen, dann bauen:** Bei jeder neuen Funktion mit einem externen Dienst zuerst
  klären, ob und wie sie technisch und nach den Regeln des Dienstes geht (Grenzen,
  Freischaltungen, Kontingente), der Besitzerin berichten – und erst nach ihrem Okay umsetzen.
- **Anfrage-Raten** (wie oft die App beim Dienst nachfragt) nur nach Rücksprache ändern.
  Sperren des Dienstes wegen zu vieler Anfragen werden erkannt, angezeigt und abgewartet.

### 2.4 Berechtigungen und Daten auf dem Gerät
- **So wenige Berechtigungen wie möglich.** Jede Berechtigung steht im Manifest mit
  einem Kommentar, warum sie nötig ist.
- **Daten bleiben lokal.** Android: `allowBackup="false"` und
  `data_extraction_rules.xml`.
  Die App bietet eine **eigene Sicherung als Datei** an (speichern und laden).
- Nur teilen, was nötig ist. Beispiel Kalender: Es wird **nur „belegt von–bis“** geteilt,
  nie Titel, Ort oder Grund.
- Fotos werden vor dem Teilen verkleinert (z. B. 160×160 px) und richtig gedreht.
- Systemauswahl statt Vollzugriff: z. B. Fotoauswahl des Systems statt Zugriff auf
  die ganze Mediathek, Dateiauswahl statt Speicherberechtigung.

### 2.5 Persönliche Daten in Technik und Tests
- **Persönliche Daten nie** in Logs, Absturzmeldungen, Dateinamen, Diagnosen,
  Commit-Nachrichten oder Testdaten.
- **Testdaten immer künstlich erzeugen** („Testperson A“, „Testband“). Echte Exporte
  der Besitzerin kommen **nie** ins Repository.
- **Diagnosen** (z. B. „warum sieht die App keinen Kalender?“) enthalten nur Zahlen,
  Ja/Nein, Arten und Fehlertypen – keine Namen – und können so gefahrlos weitergegeben
  werden.
- **Signaturschlüssel und Passwörter nie ins Repository**, nur als GitHub-Secrets.

---

## 3. Zusammenarbeit mit der Besitzerin

- **Sprache:** Deutsch. Texte in der App in der **Du-Form**.
- **Entscheidungen kurz und verständlich erklären** – ohne Fachchinesisch, mit dem
  „Warum“ in einem Satz.
- **Gibt es eine klare Empfehlung, keine Auswahlfrage stellen:** Empfehlung nennen und
  umsetzen. Fragen nur, wenn es wirklich ihre Entscheidung ist (Geschmack, Kosten,
  Datenschutz-Ausnahmen, Löschen von Funktionen).
- **Frage ≠ Auftrag:** Nur umsetzen, was ausdrücklich gewünscht ist. Bei einer reinen Frage erst
  antworten (gern mit Vorschlag) und auf das Ok warten.
- **Viele Wünsche auf einmal** sind normal: alle abarbeiten, am Ende kurz je Punkt
  sagen, was jetzt geht und wo man es findet.
- **Rückmeldung bei Fehlern ernst nehmen:** Ein gemeldeter Fehler wird nicht nur
  behoben, sondern es wird verhindert, dass er wiederkommt (Test oder Regel).
- **Wenn sie „mach weiter“ sagt:** selbstständig die nächsten sinnvollen Schritte gehen,
  gern mehrere auf einmal, und zwischendurch kurz berichten.
- **Wenn sie nicht da ist** (z. B. nachts): die vernünftigste Auslegung wählen, aufschreiben,
  welche, und weitermachen. Nicht Umkehrbares erst nach Rückfrage.
- **Ehrlich sein:** sagen, was nicht getestet werden konnte (z. B. „nur im Simulator,
  noch nicht auf einem echten Gerät“), und was Grenzen hat.

---

## 4. Funktionen und Daten erhalten

- **Keine bestehende Funktion entfernen**, solange die Besitzerin das nicht ausdrücklich
  sagt – auch nicht beim Umbauen, Aufräumen oder Neugestalten. Vor jedem Commit im
  Diff prüfen, ob etwas Bedienbares wegfällt.
  *(Entstanden, nachdem beim Umbau einmal eine Funktion verschwunden war.)*
- **Daten gehen nie verloren:**
  - Versionen werden nicht überschrieben, nur ergänzt („Wiederherstellen“ legt eine
    neue Version an).
  - Löschen setzt eine Markierung (Grabstein mit Zeitpunkt), damit es sich auf allen
    Geräten richtig auswirkt.
  - Wichtige gemeinsame Angaben (z. B. Titel, Spurliste) werden zusätzlich im eigenen
    Teil gespiegelt, damit sie nicht fehlen, wenn ein anderes Mitglied ausfällt.
  - Warnen, wenn dasselbe Profil auf zwei Geräten gleichzeitig benutzt wird.
  - Größen prüfen, bevor etwas hochgeladen wird; bei Überschreitung klare Meldung statt
    stillem Abbruch.
  - Beim Laden einer Sicherung warnen, dass der aktuelle Stand ersetzt wird.
- **Externe Dienste dürfen eigene Daten nicht zerstören:** z. B. wird eine in Spotify
  gelöschte Playlist nicht zur leeren Setlist, sondern nur „getrennt“. Bei auffälligen
  Änderungen (viele Songs auf einmal weg) erst nachprüfen.

---

## 5. Gemeinsame Daten ohne zentralen Server-Verstand

- **Jedes Mitglied schreibt nur seinen eigenen Teil**; die App setzt daraus den
  gemeinsamen Stand zusammen. So gibt es keine Schreibkonflikte auf dem Server.
- **Neueste Änderung gewinnt** (je Eintrag mit Zeitpunkt `at`), auch über Mitglieder
  hinweg: Wer einen fremden Eintrag ändert, legt eine eigene Fassung mit neuerem
  Zeitpunkt an.
- **Rechte über Rollen** (Gründer, Co-Gründer, Mitglied) mit digitalen Unterschriften,
  die jedes Gerät selbst prüft.
- **Ausnahme Paare (28.12.2026):** Playlists von Paaren gleicht Android auch im Hintergrund ab (abschaltbar,
  siehe `CLAUDE.md`).
- **Abgleich nur, solange die App offen ist** – keine Hintergrundarbeit, keine
  Dauerbenachrichtigung, kein Vordergrund-Dienst. Beim Öffnen wird sofort abgeglichen;
  Echtzeit-Signale sorgen für schnelle Aktualisierung, solange sie offen ist.
- Zeitpläne für Abgleiche mit externen Diensten sparsam (häufiger nur für die gerade
  geöffnete Liste).

---

## 6. Technik und Aufbau

- **Kotlin Multiplatform + Compose Multiplatform:** Datenmodell, Logik, Verschlüsselung,
  Netzwerk, Abgleich **und die gesamte Oberfläche** liegen in einem gemeinsamen Modul
  (`shared`). Android und Windows sind nur dünne Rahmen mit Gerätefunktionen
  (Kalender, Dateien, Audio, Teilen …) über `expect/actual`.
- **Beide Plattformen immer gleich:** Jede Funktion wird für Android und Windows gebaut, soweit am PC
  sinnvoll; die CI prüft beide bei jedem Push.
- **Eine Steuerung (`AppCore`)** hinter einer Schnittstelle (`UiActions`) – die Oberfläche
  ruft nur diese auf. So lässt sich die Oberfläche auch mit Vorschau-Daten zeigen.
- **Verschlüsselung plattformübergreifend testen:** feste Prüfwerte (mit der einen
  Plattform erzeugt) müssen auf der anderen lesbar sein – Test läuft auf beiden.
- **Nur Standard-Schnittstellen der Systeme:** Android-Kalenderspeicher,
  Systemdateiauswahl usw. – damit alle Konten funktionieren (Google, iCloud, Outlook,
  DAVx⁵ …) ohne eigene Anbindung.
- **Nicht-Kopplung an einen Kalenderanbieter:** Termine immer über das, was das Handy
  ohnehin synchronisiert.
- Bauen ohne lokale Werkzeuge: alles läuft über **GitHub Actions** (Linux für Android,
  Windows-Rechner von GitHub für die MSI). Lokale Builds sind nicht nötig.

---

## 7. Gestaltung und Bedienung

### 7.1 Stil
- **Ein Design, konsequent:** (hier: TE-Stil – Punktraster, Doto/Space Grotesk/Space Mono,
  Signalfarbe, Kacheln wie Geräte-Tasten, kleine Etiketten). Alte Designs werden nur
  entfernt, wenn die Besitzerin es sagt.
- **Keine weißen Flächen und keine schwarze Schrift auf dunklem Grund** – Farben immer aus
  dem Farbschema, auch im Hell-/Dunkel-Wechsel. Startbildschirm in App-Farben.
- Ruhige Flächen, eine Signalfarbe für Wichtiges; nicht alles hervorheben
  (z. B. keine riesigen orangen Karten).
- **Auf sinnvolle und schöne Zeilenumbrüche achten** – in Texten, Knöpfen und im Code.
  Etiketten dürfen umbrechen statt abgeschnitten zu werden.
- Kurze, klare Beschriftungen; Fachbegriffe vermeiden oder im Info-Knopf erklären.

### 7.2 Bedienregeln (gelten überall)
- **Auf-/Zuklapp-Zustände werden dauerhaft gemerkt** (universell, auf diesem Gerät).
- **Langes Drücken** auf Einträge = Auswahlmodus, **mehrere auswählbar**; Aktionen oben
  (Umbenennen nur bei einem Eintrag, Löschen für alle ausgewählten).
- **Löschen immer mit Rückfrage**, die sagt, was genau passiert (z. B. „auch die
  verknüpften Playlists werden gelöscht“).
- **Info-Knopf (i)** auf jeder Seite mit einer kurzen Erklärung der Funktionen.
  Info-Knöpfe, Anleitungen und Einführungen werden mit jedem neuen Feature aktualisiert.
- **Die Tastatur verdeckt nie das Feld, in das man tippt;** wenn sie zugeht, sieht alles
  wieder aus wie vorher.
- **Zurück:** Android-Zurück-Taste und Pfeil oben links; am PC die Esc-Taste.
- **Wischen zwischen Geschwisterseiten** (z. B. Band- ↔ App-Einstellungen).
- **Entscheidungen merken** anbieten, wenn sie sich ständig wiederholen
  (z. B. „Abspielen in Spotify oder Tidal?“ mit „Diese Entscheidung merken“) – und in den
  Einstellungen an passender Stelle änderbar machen.
- **Vorschläge statt Tipparbeit:** zuletzt benutzte Titel/Orte, eigene Namen, die es schon
  gibt (verschwinden, wenn es sie nicht mehr gibt).
- **Kurze Bestätigungen** (Toast unten) nach Aktionen wie „hinzugefügt“.
- **Laufende Vorgänge überleben das Verlassen der Seite** (z. B. Hochladen läuft weiter),
  Fehler kommen als verständliche Meldung.
- **Einstellungen nach Häufigkeit sortieren**, Zusammengehöriges zusammen.
- **Seitenleisten** (z. B. Notizen) kommen von der Seite, schließen per Wischen, Tippen
  daneben oder Zurück.
- **Verlauf („Was ist passiert?“)** zeigt alle wichtigen Änderungen mit wem und wann.
- **Sortierung von Neuigkeiten:** zuerst, was eine Antwort braucht; dann Anstehendes
  nach Datum; dann Vergangenes.
- **Neuigkeiten verschwinden nicht (26.12.2026):** Der Verlauf zeigt immer alles. Zahl in der Leiste und
  Benachrichtigungen gibt es nur für das, was man noch nicht gesehen hat.

### 7.3 Texte in der App
- Deutsch, Du-Form, freundlich und knapp.
- Fehlermeldungen sagen, **was** passiert ist und **was man tun kann**.
- Keine Schuldzuweisung an die Nutzerin; bei Problemen mit dem Handy konkrete Wege
  nennen (Einstellungen → … → …).

### 7.4 Neues zeigen und erklären
- „Funktionen kennenlernen“: zu jeder Funktion eine kurze Anleitung (was ist das, Schritte,
  „Ausprobieren“ springt hin) – laufend mit jeder neuen Funktion pflegen.
- „Neu in …“ nach Updates zeigt nur das Wichtigste (wenige Einträge, die Nutzer wirklich
  bemerken); Fehlerbehebungen und Feinschliff gehören ins CHANGELOG, nicht dorthin.
- Update-Hinweis beim Öffnen; herunterladen nur auf Tipp.

---

## 8. Arbeitsweise im Code

- **Immer `CHANGELOG.md` pflegen** – in verständlicher Sprache, mit Datum; je Version
  eine „Kurz zusammengefasst“-Liste und darunter Einzelheiten. Noch nicht veröffentlichte
  Änderungen stehen unter „Unveröffentlicht“.
- **`docs/UEBERGABE.md`** bei jedem Release mitpflegen (aktueller Stand, wie man
  installiert, Konten/Freischaltungen, was man wissen muss).
- **`docs/ARCHITEKTUR.md`** beschreibt den Aufbau; bei größeren Umbauten aktualisieren.
- **`docs/TESTSCHRITTE.md`**: nummerierte Schritte zum Ausprobieren von Hand;
  **neue Bildschirme und Funktionen bekommen eigene Testschritte.**
- **Projektregeln in `CLAUDE.md`** (bzw. einer Regeldatei im Repo); neue Absprachen
  dort mit Datum eintragen.
- **Bei jeder Änderung: Build und Unit-Tests** (über CI). Neue Logik bekommt
  Unit-Tests mit künstlichen Daten.
- **Kleine, klare Commits** mit deutscher Beschreibung, was sich für die Nutzerin ändert.
- **Sparsam sein** – mit KI-Token und mit GitHub-Minuten: CI nur bei Push auf `main`
  und beim Release, Caches nutzen, teure Abläufe (Mac) nur wenn nötig und mit
  Pfadfilter.
- **Nichts kaputt-schreiben:** Dateien erst fertig berechnen, dann schreiben; bei
  Umbauten im Diff prüfen, dass nichts wegfällt.
- **Diagnose einbauen**, wo Geräte unterschiedlich sind (Kalender, Dateien, Audio) –
  mit Anzeige in der App, die man weitergeben kann.

---

## 9. Testen

- **Unit-Tests** für Logik, Zusammenführen, Verschlüsselung, Zeitrechnung – mit
  künstlichen Testdaten; plattformübergreifende Tests laufen für Android und Windows.
- **Vor jedem Release ein Emulator-Durchlauf** (Android): installieren, starten, darf
  nicht abstürzen. Windows: Selbsttest und Fenstertest auf dem Windows-Rechner von GitHub.
- **Von Hand testen** nach `docs/TESTSCHRITTE.md` auf echten Geräten (z. B. zwei
  Android-Handys verschiedener Hersteller + ein Windows-PC).
- Probleme einzelner Geräte mit der eingebauten Diagnose eingrenzen, dann gezielt
  Lösungswege vorschlagen (und Gegenproben mit anderen Apps).

---

## 10. Veröffentlichen und Verteilen

- **Kein Play Store / App Store** (Kosten, Tracking-Pflichten, Google-Abhängigkeit).
- **Android:** signierte APK als **GitHub-Release**; Installation und Updates über
  **Obtainium** (holt neue Versionen direkt von GitHub).
- **Windows:** unsignierte MSI im selben GitHub-Release; die App meldet neue Versionen selbst.
- **Releases startet die Besitzerin per Satz** („jetzt neues release“) – die Entwicklung
  erhöht die Version, pflegt CHANGELOG und UEBERGABE und startet den Ablauf.
- **Android und Windows getrennt veröffentlichen:** Android zuerst (≈10 Minuten); das
  Windows-Release baut immer den **Stand des neuesten Android-Releases**, damit beide gleich sind.
- **Zusätzliche Plattform nur mit Teilumfang (Beispiel Windows, 17.12.2026):** Eine weitere
  Plattform darf weniger können (hier nur Demos). Das Gerät tritt als eigenes Mitglied bei
  und ist als solches gekennzeichnet, damit es Abläufe wie Proben-Zustimmungen nicht
  blockiert. Release ebenfalls getrennt, auf dem Stand des neuesten Android-Releases.
  Änderungen, die diese Plattform betreffen, werden automatisch mit umgesetzt; ihr Release
  startet aber nur auf ausdrücklichen Wunsch, nie automatisch.
- **Ähnliche Stellen mitdenken:** Bei jedem Funktionswunsch vorschlagen, wo dieselbe Idee
  noch passt (z. B. Wischen auch in anderen Wochen-/Listenansichten); die Besitzerin entscheidet.
- **Sparsam arbeiten (21.12.2026):** möglichst wenige Claude-Token und GitHub-Minuten – gezielt lesen,
  Änderungen bündeln, ein Push statt vieler, lokal vorprüfen, nicht auf Abläufe warten.
- **Releases nicht abwarten (22.12.2026):** nur anstoßen; niemand schaut nach. Die Besitzerin meldet
  Fehler, dann beheben und neu starten, nach 3 Fehlversuchen berichten.
- **Signieren in der CI** mit Secrets; der Schlüssel kommt nie ins Repo.
- **GitHub-Eigenheit:** Die letzte Änderung vor einem Release darf nicht nur die
  Abläufe (`.github/workflows/`) betreffen – sonst verweigert GitHub den Versions-Tag.
- **Versionsnummern:** neue Funktionen → zweite Stelle (0.8.0 → 0.9.0), nur Fehlerbehebungen
  → dritte Stelle.

---

## 11. Checkliste für eine neue App

1. Diesen Text ins neue Projekt kopieren, Abschnitt 0 ausfüllen.
2. Öffentliches GitHub-Repository mit offener Lizenz anlegen.
3. Regeldatei (`CLAUDE.md`) mit den Kernregeln aus Abschnitt 2, 3, 4, 8, 10 anlegen.
4. `CHANGELOG.md`, `docs/ARCHITEKTUR.md`, `docs/TESTSCHRITTE.md`, `docs/UEBERGABE.md`
   anlegen.
5. Kotlin Multiplatform-Gerüst mit `shared` (Logik + Oberfläche) und Android-Rahmen;
   Windows-Rahmen, sobald gewünscht.
6. CI: Build + Tests bei Push auf `main`; Release-Abläufe von Hand (Android, Windows getrennt).
7. Signaturschlüssel erzeugen, als Secrets hinterlegen, nie ins Repo.
8. Erst wenn ein Server wirklich nötig ist: Ausnahme absprechen, Ende-zu-Ende
   verschlüsseln, Zugriff eng begrenzen.
9. Erste Version über Obtainium verteilen; Testschritte gemeinsam durchgehen.

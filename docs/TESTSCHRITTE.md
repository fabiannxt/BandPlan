# Testschritte im Emulator (vor jedem Release)

Testdaten immer künstlich anlegen (z. B. Namen „Testperson A“).

1. **Profil anlegen:** Name eingeben, Bild auswählen, Speichern
   → Startseite „Willkommen!“ mit „Band gründen“ / „Band beitreten“.
2. **Profil bearbeiten:** Profilbild oben rechts → Name ändern → Speichern.
3. **Band gründen:** Name „Testband“ → Startseite zeigt direkt die Band,
   Titel „Testband“, „Auf dem neuesten Stand“.
4. **Seitenmenü:** Menü-Symbol oben links → „Testband“ ist markiert,
   „Bands verwalten“, „Mein Kalender“, „Einstellungen und Sicherung“ sind da.
5. **Bands verwalten:** Zweite Band „Testband 2“ gründen → Startseite zeigt
   „Testband 2“. Im Menü zu „Testband“ wechseln. Umbenennen → neuer Name
   steht im Menü und im Titel.
6. **Einladen / Beitreten:** „Mitglieder einladen“ → Teilen-Menü mit Link.
   „Band beitreten“: Unsinn → Fehlermeldung; echter Link → „Beitreten“.
   Gleicher Link nochmal → „Du bist schon in …“.
7. **Kalender teilen:** Vor dem ersten Tippen darf die App nicht nach dem
   Kalender fragen. „Meinen Kalender teilen“ → Zugriff erlauben →
   „Zuletzt geteilt: …“ erscheint nur bei dieser Band, nicht bei der anderen.
   Zugriff verweigern → Hinweistext erscheint.
8. **Gemeinsamer Kalender (alt, siehe 30):** Startseite zeigt „Nächste freie Zeit für alle“.
   Karte antippen → Balken pro Tag; Testtermin rot, Rest grün, Vergangenes grau.
   Tag antippen → Zeiten mit Namen. In der Band ohne geteilten Kalender
   erscheint der Hinweis. ⓘ-Symbole öffnen Erklärungen.
9. **Mein Kalender:** Menü → „Mein Kalender“ → „Kalender neu laden“
   → Testtermine mit Titel; Wochen blättern.
10. **Einstellungen:** „Kalender-Liste anzeigen“ → Kalender abwählen →
    neu teilen → Termine verschwinden aus dem gemeinsamen Kalender.
    Sicherung speichern, Band verlassen, Sicherung laden → Band ist wieder da.
11. **Band verlassen:** Bands verwalten → „Verlassen“ → bestätigen →
    Startseite zeigt die nächste Band bzw. „Willkommen!“.
12. **Seitenmenü schließen:** Menü öffnen → Zurück-Pfeil oben → Menü schließt.
13. **Rollen (zwei Geräte):** Gerät A gründet → „Gründer“-Schild bei A.
    Gerät B tritt bei → kein Einladen-Symbol, kein Bearbeiten-Stift bei B.
    A tippt auf B → „Zum Co-Gründer ernennen“ → nach Aktualisieren hat B
    das Schild „Co-Gründer“ und den Stift. B ändert den Bandnamen → bei A
    erscheint der neue Name. B sieht in „Band bearbeiten“ kein „Band auflösen“.
    A entfernt B → B bekommt die Meldung „Du wurdest … entfernt“.
    A löst die Band auf → bei B erscheint „… wurde vom Gründer aufgelöst“.
14. **„Frei“-Termine:** Ganztägigen Testtermin mit Status „frei“ anlegen →
    zählt als belegt. Einstellungen → „Frei“-Markierung beachten → neu teilen
    → zählt nicht mehr.
15. **Anzeige:** Einstellungen → Hell / Dunkel / Wie Handy umschalten,
    Akzentfarben durchtippen → Farben ändern sich sofort.
16. **Mitglieder einklappen:** Startseite → „Mitglieder“ antippen → Liste
    klappt auf und wieder zu.
17. **Probenzeiten:** Band bearbeiten → Regler auf 11–22 Uhr → Speichern →
    gemeinsamer Kalender zeigt nur 11–22 Uhr, auch auf dem zweiten Gerät.
18. **Vorschlag (zwei Geräte):** A: gemeinsamer Kalender → Tag antippen →
    grüne Zeit antippen → Titel „Testprobe“, Ort „Testraum“ → Vorschlagen.
    B: Glocke zeigt „1“ (innerhalb von ca. 10 Sekunden) → Neuigkeiten →
    Zustimmen. A: Karte zeigt „Probe steht fest“, Startseite „Nächste Probe“,
    Bandkalender zeigt „♪ Testprobe“. Zweiter Vorschlag, B lehnt ab →
    „Abgelehnt von …“. A zieht einen Vorschlag zurück → verschwindet bei B.
19. **Sofort-Abgleich:** A ernennt B zum Co-Gründer → bei B erscheint das
    Schild ohne Neustart innerhalb von ca. 1–2 Sekunden. Flugmodus bei B
    kurz an und wieder aus → Änderungen kommen spätestens nach 1 Minute an.
20. **Farben frei/belegt:** Einstellungen → Blau / Orange → Bandkalender
    zeigt blau/orange.
21. **Probe vorschlagen (bequem):** Gemeinsamer Kalender → Plus oben rechts →
    „Tag“ antippen → Kalender, vergangene Tage nicht wählbar → Tag wählen.
    „Beginn“ → Uhr: Stunde, dann Minute → OK. „Ende“ vor Beginn → Hinweis,
    Vorschlagen gesperrt. Nach einem ersten Vorschlag erscheinen Titel und Ort
    beim nächsten Mal als antippbare Vorschläge.
22. **Probe bearbeiten:** Eigene Probe in den Neuigkeiten oder im Bandkalender
    antippen → „Probe bearbeiten“. Nur Ort ändern → Zusagen bleiben. Uhrzeit
    ändern → beim anderen Gerät wieder „wartet auf …“. Papierkorb → Probe weg.
    Als Co-Gründer: fremde Probe in den Neuigkeiten mit Papierkorb löschen.
23. **In eigenen Kalender:** Probe von allen bestätigen lassen → Frage
    „Proben in deinen Kalender?“ → Ja → Zugriff erlauben → Kalender wählen →
    Termin erscheint in der Kalender-App (Titel, Ort, Zeit). Probe verschieben →
    Termin wandert mit. Probe löschen → Termin weg. Kalender neu teilen →
    die Probe zählt im Bandkalender nicht als belegt (Akzentfarbe statt Rot).
    Einstellungen → Schalter aus → neue Proben werden nicht mehr eingetragen.
24. **Serie:** Probe vorschlagen → „Wiederholen“ → „Jede Woche“, „Bis“ in 4
    Wochen → Vorschlagen. Bandkalender zeigt sie jede Woche. Anderes Gerät
    stimmt einmal zu → alle Termine fest; im eigenen Kalender je ein Eintrag.
25. **Serie bearbeiten:** Einen Termin antippen → Uhrzeit ändern → Speichern →
    „Nur diese Probe“ → nur dieser Termin verschoben, keine neue Abstimmung.
    Ort ändern → „Diese und alle folgenden“ → ab hier neuer Ort.
    Löschen → „Nur diese Probe“ → nur dieser Termin weg (auch im Kalender).
26. **Notizen:** Notiz eintragen → erscheint in Neuigkeiten, auf der Startseite
    („Nächste Probe“) und in der Beschreibung des Kalendertermins.
27. **Konflikt-Warnung:** Gerät B teilt Kalender mit Testtermin. A schlägt
    eine Probe genau dann vor → Fenster „Nicht alle können“ mit Namen von B →
    „Zeit ändern“ bleibt im Formular, „Trotzdem vorschlagen“ sendet. Bei B in
    den Neuigkeiten erscheint der rote Hinweis.
28. **Lange Serie:** Wöchentliche Serie bis in 3 Monaten → im eigenen Kalender
    stehen alle Termine bis zum Enddatum.
29. **Ab hier verschieben:** In einer bestätigten Serie den 3. Termin antippen →
    Uhrzeit ändern → „Diese und alle folgenden“ → Termine 1–2 bleiben
    unverändert und bestätigt, ab Termin 3 neue Uhrzeit als neuer Vorschlag.
30. **Kalender-Ansichten:** Gemeinsamer Kalender → Umschalter Tag/Woche/Monat.
    Woche: Balken pro Tag, Tag antippen → Tagesansicht dieses Tages.
    Tag: Blöcke mit „alle frei“/Namen/♪ Probe; freien Block antippen →
    „Probe vorschlagen“ mit dieser Zeit; Probe antippen → bearbeiten.
    Monat: Punkte bei Proben, Mini-Balken; Tag antippen → Tagesansicht.
    Pfeile blättern, „Heute“ springt zurück; über 8 Wochen hinaus grau.
31. **Eigene Farbe:** „Proben in meinen Kalender“ an → Band-Seite → Zahnrad →
    „Nur für dich“ → Farbe wählen → Proben dieser Band erscheinen in der
    Kalender-App in dieser Farbe (auch nach dem Abgleich mit Google, z. B. im
    Browser unter calendar.google.com prüfen). „–“ → wieder Standardfarbe.
    Als normales Mitglied: Zahnrad zeigt nur „Nur für dich“.
32. **Wischen:** In Tag/Woche/Monat nach links wischen → weiter, nach rechts →
    zurück (nicht vor heute). Senkrecht scrollen bleibt dabei möglich.
33. **Tagesansicht:** Alle Stunden mit Linien; heute: rote Jetzt-Linie, Ansicht
    steht bei der aktuellen Uhrzeit. Zwei Finger auseinander → Stunden weiter
    auseinander, zusammen → enger. Freie Fläche antippen → Vorschlag; Probe
    antippen → bearbeiten.
34. **Echtes Wischen:** Tagesansicht → langsam wischen → nächster Tag gleitet
    mit dem Finger herein, Stundenraster steht auf gleicher Höhe. Zoomen,
    dann wischen → Zoom bleibt. Gleiches in Woche und Monat.
35. **Wochenraster:** 7 Spalten nebeneinander, heute farbig markiert, Proben
    als Kästchen; Wochentag oben antippen → Tagesansicht.
36. **Ansicht merken:** Monatsansicht wählen → zurück zur Startseite → Kalender
    wieder öffnen → Monatsansicht ist gewählt (auch nach App-Neustart).
37. **Kopfzeile:** „Heute“ oben rechts nur aktiv, wenn nicht auf heute; die
    Datumszeile verschiebt sich beim Blättern nicht.
38. **Rahmen ziehen:** Tagesansicht → in eine Stunde tippen → Rahmen mit Uhrzeit
    erscheint (1 Std., auf Viertelstunde gerundet). Oberen/unteren Griff ziehen →
    springt in 15-Minuten-Schritten. Haken → „Probe vorschlagen“ mit genau
    dieser Zeit. Gleiches in der Wochenansicht (Haken in der Mitte des Rahmens).
39. **Zustand bleibt:** Woche 3 vorblättern, zoomen, scrollen → Probe vorschlagen
    → zurück → gleiche Woche, gleicher Zoom, gleiche Position. Ebenso über
    Startseite → Kalender.
40. **Setlists ohne Musikdienst:** Startseite → Setlists → Plus → Titel → Liste
    öffnet sich. Song von Hand eintragen, zweiten Song, Pfeile hoch/runter,
    X entfernt. Umbenennen. Als normales Mitglied: kein Papierkorb bei fremden
    Listen. Zweites Gerät: neue Liste erscheint unter Neuigkeiten.
41. **Spotify/Tidal (mit echten Client-IDs):** Einstellungen → Verbinden →
    Browser-Anmeldung → zurück → „Verbunden“. Liste → „In Spotify“ → Playlist
    erscheint privat in Spotify. Song in BandPlan hinzufügen → erscheint in
    der Playlist (bei allen Verknüpften). Song in Spotify hinzufügen → nach
    App-Öffnen in BandPlan und bei den anderen. Liste umbenennen/löschen →
    Playlist folgt. Gleiches mit Tidal.
42. **Lange drücken:** Setlists → Liste lange drücken → hervorgehoben, Titel oben
    = Listenname, Stift und Papierkorb erscheinen; Zurück hebt die Auswahl auf.
    Umbenennen und Löschen funktionieren. Geöffnete Liste hat keine Symbole oben.
43. **Playlist → App:** Verknüpfte Liste mit 3 Songs. In Spotify/Tidal einen Song
    löschen und zwei umsortieren → spätestens nach 30 s zeigt BandPlan (und die
    andere verknüpfte Playlist) dieselbe Änderung.
44. **Live-Suche:** Song hinzufügen → tippen → nach kurzer Pause Vorschläge,
    die sich beim Weitertippen ändern. Tipp auf einen Song → hinzugefügt,
    Suchfeld leer, Vorschläge zu. X leert das Feld.
45. **Abspielen:** In einer Liste aufs Cover tippen. Nur Spotify verbunden →
    Song startet (Premium) bzw. öffnet sich in Spotify. Beide verbunden →
    Auswahl „Spotify / Tidal“. Tidal → Song öffnet sich in der Tidal-App.
46. **Demos – Song anlegen:** Startseite → Demos → + → Titel. Song erscheint mit
    5 Spuren (Gesamt, Bass, Gitarre, Schlagzeug, Gesang) und eigenen Symbolen.
    Auf dem zweiten Handy erscheint der Song ebenfalls.
47. **Demos – Hochladen und Abspielen:** Bei „Bass“ Hochladen-Symbol → MP3 wählen →
    Notiz → Hochladen. Danach Play: Song spielt, Schieberegler läuft und lässt
    sich verschieben. Eine WAV-Datei wird als M4A hochgeladen. Eine AIFF-Datei
    wird mit Hinweis abgelehnt. Zweites Handy kann die Aufnahme abspielen.
48. **Demos – Versionen:** Zweite Aufnahme bei „Bass“ → Uhr-Symbol zeigt v1 und v2;
    v1 abspielen, „Zurücksetzen“ → v3 (wie v1) ist aktuell. Lesezeichen → Stand
    „Test“ speichern → erscheint unter „Gespeicherte Stände“; antippen,
    „Wiederherstellen“. „Was ist passiert?“ listet alles.
49. **Demos – Spuren bearbeiten:** + Spur → Name, Symbol „Keys“. Lange drücken auf
    eine Spur → Stift (Name/Symbol ändern) und Papierkorb. „Gesamt“ hat keinen
    Papierkorb. Lange drücken auf einen Song in der Übersicht → umbenennen/löschen.
50. **Demos – Herunterladen:** Lange auf eine Spur mit Aufnahme drücken → Pfeil nach
    unten → Ordner wählen (z. B. Downloads) → Meldung „Gespeichert als …“, Datei
    liegt im Ordner und spielt in anderen Apps. Im Verlauf geht das je Version.
51. **Demos – Aufräumen:** Song mit abgespielter Aufnahme löschen → nach spätestens
    30 s ist die Datei aus dem App-Speicher weg (Android Studio → Device Explorer →
    data/data/io.github.fabiannxt.bandplan/files/demos). Ebenso nach Band verlassen.
52. **Proberaum:** Band-Einstellungen → Link zum Buchungsplan eintragen (mit
    „http://“ → Fehlerhinweis) → speichern. Nächste Probe auf der Startseite und
    Proben in den Neuigkeiten zeigen „Raum reservieren ↗“ → Browser öffnet die
    richtige Woche. „Reserviert“ → „Raum reserviert“, auf dem zweiten Handy mit
    Name. „Rückgängig“ entfernt die Markierung. Ohne Link: keine Raum-Zeile.
53. **Proberaum-Symbol:** Mit hinterlegtem Link zeigt der gemeinsame Kalender oben
    ein Tür-Symbol → öffnet den Plan in der angezeigten Woche. Ohne Link fehlt es.
54. **Proben abgleichen:** Proben-Eintragen an. Im Google-Kalender eine eingetragene
    Probe löschen und eine duplizieren → Band-Einstellungen → „Proben aktualisieren“ → Meldung
    „1 eingetragen, 1 gelöscht“, Kalender stimmt. Nochmal tippen → „Alles stimmt“.
    Eigene, fremde Termine bleiben unberührt. Bei ausgeschaltetem Eintragen führt der
    Knopf zu den Einstellungen.
55. **Test-App-Symbol:** „BandPlan Test“ hat das Symbol in Schwarz, die echte App lila.
56. **Playlist übernehmen:** Setlists → + → „Playlist aus Spotify übernehmen“ →
    eigene Playlist wählen → neue Liste mit allen Songs in gleicher Reihenfolge,
    als „In Spotify – wird abgeglichen“ verbunden; in Spotify ändert sich nichts.
    Fremde (nur gefolgte) Playlists erscheinen nicht. Dasselbe mit Tidal.
57. **Playlists aktualisieren:** Verbundene Liste → in Spotify einen Song löschen und
    umsortieren → „Playlists aktualisieren“ → Meldung, was abgeglichen wurde; danach
    „Alles stimmt.“ Playlist in Spotify löschen → Knopf → Hinweis, Spotify-Knopf
    legt sie neu an.
56b. **Fehlermeldungen Kalender:** In den Android-Einstellungen die
    Kalender-Synchronisierung des Kontos ausschalten (oder Emulator ohne Konto) →
    „Feste Proben eintragen“ → Erklärung, Diagnose-Zeile und Knopf „Konto-Einstellungen
    öffnen“. „Zeiten hochladen“ → Meldung mit Anzahl bzw. Grund. Flugmodus →
    „Zeiten hochladen“ → „Hochladen hat nicht geklappt: Keine Internetverbindung.“
58. **Songtext:** Demo öffnen → „Songtext“ → + Teil → Verse, Chorus, Verse → Überschriften
    „Verse 1“, „Chorus 1“, „Verse 2“. Text eintragen, Teil verschieben (Pfeile), Art über
    die Überschrift ändern, „Eigener Name“ zeigt ein Namensfeld. Zurück ohne Speichern →
    Abfrage. „Speichern“ → zurück zum Demo, Knopf zeigt „3 Teile“; zweites Handy sieht es.
59. **Akkorde:** „Akkorde“ → „Aufbau vom Songtext übernehmen“ → + Takt → Takt antippen →
    A + Moll → „Am“ hinzufügen, dazu F → Fertig → Takt zeigt „Am  F“. „Takt wiederholen“,
    lange drücken entfernt einen Takt, ×2 wählen. Basston: C + /E → „C/E“.
60. **Tabs:** „Tabs“ → + Teil → sechs Saiten in Festbreiten-Schrift, seitlich wischbar,
    „+ Zeile“ hängt sechs weitere an. Speichern.
61. **Ansicht zum Singen:** Gespeicherten Songtext öffnen → durchgehender Text, kleine
    Überschriften, kein Kartenrahmen; A−/A+ ändert die Schrift; Bildschirm geht nicht
    aus. Stift → Bearbeiten, Speichern → zurück zur Ansicht. Akkorde als Taktzeile mit
    „×2“ an der Überschrift, Tabs seitlich wischbar.
62. **Progressionen:** Akkorde bearbeiten → in einem Teil „+ Progression“ → zwei
    Progressionen mit eigenen Takten, Wiederholung mit −/+ (×1…×16), ✕ entfernt eine.
    Ansicht: je Progression eine Zeile mit „×n“.
63. **Tab-Spuren:** Tabs bearbeiten → „+ Lead“, „+ Rhythm.“, „+ Bass“ → Bass mit 4 Saiten,
    Gitarren mit 6; Instrument über den Namen änderbar, ✕ entfernt. Ansicht: oben
    „Alle / Lead-Gitarre / Rhythmus-Gitarre / Bass“ filtert.
64. **Automatisch scrollen:** Langen Songtext in der Ansicht öffnen → unten Leiste mit ▶
    und Tempo-Regler → ▶ scrollt gleichmäßig, Regler ändert das Tempo sofort, Pause hält
    an, am Ende stoppt es, ▶ beginnt von vorne. Kurzer Text: keine Leiste.
65. **Transponieren:** Akkord-Ansicht → + → „+1“, Am wird Bbm, C/E wird C#/F; Tabs-Ansicht
    zeigt Bünde +1, Spalten bleiben gerade; Tipp auf „+1“ → „Original“. Nach Neustart
    bleibt die Einstellung für diesen Song. Bearbeiten zeigt immer das Original.
66. **Übernehmen aus …:** Akkorde bearbeiten → Verse 2 → „Übernehmen aus …“ → Verse 1 →
    Progressionen werden kopiert (unabhängig änderbar). Ebenso bei Tabs.
67. **Einstellungszeile:** Akkord-Ansicht → oben „Einstellungen ▾“ → aufklappen:
    Transponieren, „Wiederholungen ausschreiben“; einklappen → Zeile zeigt z. B.
    „Einstellungen · Transponiert +2“. Schalter an → Progression mit ×3 steht dreimal
    untereinander, ohne „×3“. Tabs: Spur-Auswahl in derselben Zeile.
68. **Griffbrett:** Tabs bearbeiten → Spur „+ Lead“ → „Griffbrett“ → e/5, B/8 antippen →
    Töne erscheinen nacheinander, Spalten gerade. „h“ nach einem Ton, dann 7 → „5h7“.
    Akkord-Modus: drei Saiten antippen → übereinander, „Weiter →“. Pause, „| Takt“,
    „↶ Zurück“. Bass-Spur: 4 Saiten. Bund 12 zweistellig bleibt ausgerichtet.
69. **Tabs aus Akkorden:** Akkorde für Verse 1 und Chorus 1 eintragen → Tabs bearbeiten →
    „Tabs aus Akkorden erzeugen“ → Rhythmus (offen) + Bass (Grundton) → Teile Verse 1 und
    Chorus 1 mit beiden Spuren, Griffe passend (Am = x02210), Takte mit „|“, ×n darüber.
    Nochmal erzeugen → „übersprungen (gab es schon)“.
70. **Tabs nach Instrument:** Tabs-Ansicht → Umschalter Rhythmus/Lead/Bass unter den
    Einstellungen → nur Teile mit Tabs dieses Instruments, Nummerierung bleibt (Verse 2
    bleibt „Verse 2“). Bearbeiten → gleicher Umschalter; „+ Bass-Tab für diesen Teil“
    legt 4 Saiten an und öffnet das Griffbrett. Wahl bleibt nach Neustart.
71. **Anschlag:** Akkorde bearbeiten → Progression → Anschlag ↓ · ↓ ↑ antippen bzw.
    „Vorlage ▾ → Pop“ → Ansicht zeigt „Anschlag ↓ · ↓ ↑ · ↑ ↓ ↑“. Tabs → Rhythmus →
    „Aus Akkorden übernehmen“ beim Anschlag.
72. **Erzeugen je Teil:** Tabs → Rhythmus → in Verse 1 „Aus Akkorden erzeugen“ → Quelle
    „Verse 1“, Stil offen → nur Verse 1 bekommt Tabs, mit Pfeilen über den Schlägen.
    Nochmal → Hinweis „Ersetzt die vorhandenen …“. Bass → Grundton/Oktave.
73. **Rückfragen:** Teil löschen, Progression ✕, Takt lange drücken, Tab ✕,
    Anschlag ✕, Stand löschen → jeweils Rückfrage „… entfernen?“.
74. **Kein seitlicher Überlauf:** Progression mit 12 Takten → Ansicht bricht zwischen Takten
    um; erzeugte Rhythmus-Tabs mit vielen Takten → mehrere Abschnitte untereinander, jeweils
    mit e B G D A E, Bundzahlen ganz, Pfeile über den passenden Schlägen. A+ → mehr Umbrüche.
75. **Songtext-Editor:** Kästen mit Überschrift, ↑ ↓ und ✕ je Teil, ✕ fragt nach.
76. **Tabs aus Akkorden:** Im Bass-Fenster → nur „Bass“ angehakt; Rhythmus zuschaltbar.
77. **Griffbrett anhängen:** Mehrere Töne nacheinander tippen → alle stehen hintereinander
    im Tab (nicht nur der erste). Bis etwa Bund 7–8 ohne Wischen sichtbar.
78. **Kalender automatisch:** Mit Handy A schon einmal Zeiten hochgeladen. In Googles
    Kalender einen Termin anlegen → BandPlan öffnen (oder aus dem Hintergrund holen) →
    Handy B zeigt die neue belegte Zeit nach wenigen Sekunden. Ohne Änderung erneut
    öffnen → kein Hochladen. Band, mit der noch nie geteilt wurde → bekommt nichts.
79. **Neues Design:** Start zeigt Punktraster, runde Knöpfe, Punktmatrix-Titel und die
    Leiste unten. Jeden Reiter antippen → richtige Seite; Zurück → Start. In Unterseiten
    (z. B. eine Setlist) ist die Leiste weg. Hell, Dunkel und jede Signalfarbe einmal
    ansehen; Texte überall lesbar.
80. **Zuklappen gemerkt:** Spuren zuklappen → Seite verlassen → wiederkommen (auch nach
    App-Neustart) → bleiben zu. Gleiches für Mitglieder und Teile beim Bearbeiten.
81. **TE-Design:** Einstellungen → Design „TE“. Hintergrund grau mit kleinen Kreuzen,
    nichts grell Weißes. Start zeigt drei Tasten (Kalender mit KW, Setlists, Demos) →
    jede öffnet die richtige Seite. Knöpfe eckig. Hell und dunkel, Text gut lesbar.
    Keine Design-Auswahl mehr in den Einstellungen.
82. **TE dunkel:** Handy auf Dunkel → jede Unterseite (Demo, Einstellungen, Mein Kalender,
    Band-Einstellungen, Tabs, Setlist) hat dunklen Hintergrund, nirgends Weiß.
83. **TE-Kacheln:** Setlists zeigen Mosaik bzw. Nummer, Etiketten passen in eine Zeile;
    lange drücken markiert weiterhin. In einer Liste: Nummern 01, 02 … abwechselnd farbig,
    ↑ ↓ ✕ funktionieren. Seitenmenü und Mitglieder-Leiste ansehen, Antippen klappt auf.
84. **TE-Demos:** Liste zeigt Kacheln mit Pegel und Speicher-Anzeige; lange drücken markiert.
    Song öffnen → Kanäle, Abspielen/Hochladen/Verlauf funktionieren, Player-Leiste
    erscheint, lange drücken auf eine Spur markiert. Songtext/Akkorde/Tabs-Tasten öffnen
    das Blatt. In Hell und Dunkel nirgends schwarze Schrift auf dunklem Grund.
85. **Spuren einklappen:** Im Song „Spuren“ antippen → zu (Pegel sichtbar), nochmal → auf.
86. **Akkorde bearbeiten:** Gefüllte Teile sind zu und zeigen die Akkorde in einer Zeile.
    Aufklappen, ⋮ → Art ändern, Übernehmen aus …, Nach oben/unten, Löschen (fragt nach).
    „+ Takt“ und „wiederholen“ hinter den Takten; Anschlag antippen → Tasten, „Fertig“.
87. **Tabs bearbeiten:** ⋮ → „Aus Akkorden erzeugen …“ und „Übernehmen aus …“ funktionieren
    wie vorher; Griffbrett und „+ Zeile“ unverändert.
88. **App-Symbol:** Nach Installation zeigt der Startbildschirm „BP“ aus Punkten auf
    Graphit (Test-App: auf Schwarz).
89. **Tabs Wiederholungen:** Tab mit „×4“ → Einstellungen → „Wiederholungen ausschreiben“
    → Block steht viermal da. Bei Akkorden weiterhin vorhanden.
90. **Anpassen an Anschlag:** Akkorde eintragen, Rhythmus-Tab erzeugen, danach Anschlag
    ändern → „Akkorde an dieses Anschlagmuster anpassen“ → Tab folgt dem neuen Muster.
91. **Erzeugen-Fenster:** Bei Bass nur Bass-Möglichkeiten, bei Rhythmus nur Rhythmus.
92. **Kurzer Songtext öffnen:** Keine Scroll-Leiste blitzt auf.
93. **Einstellungen:** Zahnrad auf Start → Einstellungen mit „Band | App“. Auf „App“
    wechseln, zurück, Seitenmenü → Einstellungen → öffnet wieder „App“. Zurück führt
    immer zur vorherigen Seite (kein Hin und Her durch die Reiter). Alle früheren
    Einstellungen (beide Seiten) sind vorhanden.
94. **Seitenmenü:** Kopf-Taste, Bands wechseln (LED wandert), Bands verwalten, Mein
    Kalender, Einstellungen, Name antippen → Profil.
95. **Startbildschirm:** App kalt starten → kein Weiß, BP-Punkte auf Graphit-Kreis
    (hell: graues Umfeld, dunkel: schwarzes).
96. **Eigene Songs:** Setlist → Song hinzufügen → oben „Eigene Songs“ → Demo antippen →
    steht in der Liste mit oranger Taste; Taste spielt die Master-Spur (Pause geht).
    Liste ist mit Spotify verknüpft → eigener Song bleibt nach dem Abgleich in BandPlan,
    erscheint nicht in Spotify. Demo ohne Master → „noch keine Master-Aufnahme“.
97. **Foto:** Hochkant aufgenommenes Handyfoto als Profilbild → steht richtig herum.
98. **Dunkelmodus Neuigkeiten / Nächste Probe:** keine grellweißen Kacheln, Probe-Karte grau
    mit orangem Streifen.
99. **Nach dem Umbau (gemeinsamer Teil):** Band öffnen → Daten der anderen kommen;
    etwas ändern → anderes Handy sieht es nach Sekunden (Sofort-Signal); Einladung
    erstellen und auf zweitem Handy einfügen; Demo-Spur hochladen und auf anderem Handy
    abspielen; Spur in Ordner speichern; Spotify/Tidal-Liste abgleichen und Song suchen;
    Sicherung speichern und laden; App neu starten → alles noch da.
100. **Nach dem Oberflächen-Umzug:** Kalender (Tag/Woche/Monat, Datum oben, KW), Probe
     vorschlagen mit Datum- und Uhrzeitwahl, Wiederholung „bis“; Neuigkeiten-Texte
     („jeden Montag“); Profil- und Bandbild wählen; Demo-Spur hochladen, abspielen
     (Pause, Spulen), in Ordner speichern; Songtext ansehen (Bildschirm bleibt an);
     Sicherung speichern/laden; Einladung teilen; Spotify verbinden (Browser öffnet);
     Kalender-Berechtigung neu erteilen (App-Daten löschen) → Abfrage erscheint;
     Zurück-Taste überall.
101. **Playlist gelöscht:** Verknüpfte Liste, Playlist in Spotify löschen → BandPlan meldet
     „wurde gelöscht“, Liste bleibt mit allen Songs. In Spotify einen einzelnen Song entfernen
     → verschwindet auch in BandPlan.
102. **Keine Doppelten:** Spotify trennen, neu verbinden → keine neue Playlist, Abgleich läuft
     weiter. Liste mit Namen einer vorhandenen Spotify-Playlist verbinden → Hinweis, keine zweite.
103. **Meldung:** Song hinzufügen → unten „„Titel“ hinzugefügt“ für 2 Sekunden.
(104–109: iPhone, entfallen)

110. **Demo-Verlauf:** Akkorde/Tabs/Songtext speichern → unter „Was ist passiert?“ steht
     „… hat die Akkorde hinzugefügt/bearbeitet“ (Tabs mit Instrument).
111. **Kalenderblöcke:** Zwei Mitglieder direkt nacheinander belegt → eine Fläche, beide
     Texte an ihrer Zeit.
112. **Raum reserviert:** Nach „Reserviert“ den Text „Raum reserviert ↗“ antippen →
     Buchungsplan öffnet sich; „Rückgängig“ geht weiter.
113. **Setlist-Kachel:** Liste mit Spotify und Tidal → „SPOTIFY · TIDAL“ lesbar.
114. **Abspielen merken:** Song antippen → „Diese Entscheidung merken“ + Spotify → nächstes
     Mal ohne Frage; Einstellungen → Musikdienste → „Fragen“ → fragt wieder.
115. **Aufbau übernehmen:** Leeres Tab-Blatt → „Aufbau von „Akkorde“ übernehmen“ → gleiche
     Teile in gleicher Reihenfolge.
116. **Notizen:** Demo öffnen → Notizblock oben (Zahl = offene Notizen) bzw. vom rechten Rand
     nach links wischen → Notiz anlegen, abhaken (wandert zu „Erledigt“), antippen → ändern
     und löschen; nach rechts wischen / außerhalb tippen / Zurück schließt. Anderes Handy
     sieht die Notizen.
117. **Tonart:** Akkorde → „Tonart“ antippen → G + Moll → „G-Moll“; transponieren +2 →
     „A-Moll (Original G-Moll)“; auch in Tabs sichtbar; „Entfernen“ geht.
118. **Tab-Wiederholung:** Tab bearbeiten → − ×2 + → Ansicht zeigt „×2“; mit
     „Wiederholungen ausschreiben“ steht der Tab zweimal da.
119. **Eigene Teil-Namen:** Teil „Prechorus“ anlegen, speichern → in einem anderen Song bei
     „+ Teil“ und „Art ändern“ vorgeschlagen; zwei „Prechorus“ → „Prechorus 1/2“; alle
     löschen → Vorschlag weg.
120. **Mehrfachauswahl:** Demos bzw. Setlists lange drücken, zweite antippen → „2 ausgewählt“,
     kein Stift, Löschen löscht beide (Playlists wie gewohnt mit).
121. **Tastatur:** Tab-Text unten im Bildschirm antippen → Feld rückt über die Tastatur;
     eigener Teil-Name ebenso; Tastatur zu → alles wie vorher.
122. **Einstellungen wischen:** Band-Einstellungen nach links wischen → App; nach rechts → Band.
123. **Zählt nicht als belegt:** Mein Kalender → Termin antippen → „Zählt nicht als belegt“ →
     Etikett „ZÄHLT NICHT“; im Bandkalender (anderes Handy) ist die Zeit frei; erneut
     antippen → „Wieder als belegt zählen“ → wieder belegt.
124. **Kommentare:** Spur abspielen → „Kommentar bei …“ → Text → Marke am Regler, Eintrag
     darunter; antippen springt hin; lange drücken → ändern/löschen; anderes Handy sieht ihn;
     „Was ist passiert?“ zeigt ihn.
125. **Griffbilder:** Akkorde → Einstellungen → „Griffbilder (Gitarre)“ an → Leiste mit allen
     Akkorden; antippen/‹ › wechselt Griffe (1/n); transponieren → Griffe passen; Wahl bleibt
     nach Neustart.
126. **Aufnehmen:** Mikrofon-Knopf an einer Spur → beim ersten Mal Mikrofon erlauben → 10 s
     aufnehmen (Zeit läuft, Pegel bewegt sich) → stoppen → anhören → Notiz → hochladen →
     neue Version erscheint, anderes Handy kann sie abspielen. „Neu aufnehmen“ und
     „Verwerfen“ prüfen. Ohne Erlaubnis: verständliche Meldung.
127. **Proben-Karussell:** Startseite mit mehreren festen Proben → nach links wischen zeigt die
     nächste („DANACH“), Punkte wandern mit; Karte antippen öffnet die Neuigkeiten.
128. **Notizen wischen:** Song öffnen → irgendwo nach links wischen → Notizen gehen auf; den
     Abspiel-Regler ziehen öffnet sie nicht.
129. **Kommentare = Notizen:** Kommentar an einer Spur → erscheint in den Notizen mit Spur und
     Zeit; dort abhaken → an der Spur unter „✓ 1 erledigt“ zugeklappt; an der Spur wieder
     abhaken/aufheben geht auch; Kommentar antippen (ohne Abspielen) startet ab der Stelle.
130. **Spurzeile:** Master-Spur: Name gut lesbar; „+“ → Aufnehmen / Datei hochladen / Verlauf.
131. **Wischen überall:** Song öffnen → auf einer Spurkarte, einem Text oder einem Knopf
     beginnend nach links wischen → Notizen gehen auf; Regler ziehen → keine Notizen.
132. **„+“-Menü:** An einer Spur „+“ → Aufnehmen, Datei hochladen, Verlauf (ab 2 Versionen),
     Herunterladen, Name und Symbol ändern, Spur löschen (nicht bei Gesamt). Langes Drücken
     auf eine Spur macht nichts mehr.
133. **Weiterspielen:** Spur abspielen → zurück zu Demos/Start → läuft weiter, Leiste über der
     Navigation erscheint; −10/+10, Pause, Beenden (Leiste verschwindet); Leiste antippen öffnet
     den Song; auf der Song-Seite selbst keine Leiste; App wechseln → Wiedergabe stoppt.
     Master eines eigenen Songs in einer Setlist abspielen → ebenso.
134. **Version löschen:** Spur mit 2 Versionen → „+“ → „Versionen“ → Mülleimer bei v2 →
     Rückfrage → v2 weg, v1 aktuell, anderes Handy ebenso; Spur mit nur 1 Version → löschen →
     „LEER“. Als normales Mitglied fremde Version: kein Mülleimer.
135. **Leisten:** Etwas abspielen → Abspiel-Leiste und Navigation unten gleich breit.
136. **Pause im Hintergrund:** Aufnahme abspielen → Home-Taste → Ton stoppt → App wieder
     öffnen → Leiste zeigt Song und dieselbe Stelle, Abspielen geht weiter; App ganz beenden
     (aus „Zuletzt verwendet“ wischen) → beim Öffnen keine Leiste.
137. **Sperren:** Aufnahme abspielen → Bildschirm sperren → Ton läuft weiter; entsperren →
     App zeigt weiter die Leiste.
138. **Mischpult:** Song mit ≥ 2 Spuren (ohne Gesamt) → „Mischpult“ ▶ → alle Spuren laufen
     synchron; Lautstärke ziehen, M stummt, S nur diese Spur(en); Regler spulen; Song
     verlassen → Leiste unten zeigt „Mischpult“, Pause/±10 s gehen; ✕ beendet.
139. **NEU:** Handy B lädt eine Aufnahme hoch / kommentiert → auf Handy A trägt der Song „NEU“,
     Demos-Reiter zeigt 1; Song öffnen → neue Aufnahme/Kommentar mit „NEU“; zurück → Kachel
     ohne „NEU“.
140. **Rückfrage + Rückgängig:** Song löschen → Rückfrage → „Löschen“ → verschwindet, unten
     „Rückgängig“ → antippen → wieder da;
     nochmal löschen und 5 s warten → endgültig weg (auch am anderen Handy). Ebenso Liste,
     Spur, Version, Stand, Notiz, Kommentar.
141. **Ziehen:** Songs am ≡ verschieben → neue Reihenfolge, anderes Handy gleich; Spuren
     ebenso, „Gesamt“ lässt sich nicht verschieben.
142. **@Name:** Kommentar/Notiz → Knopf „@Paul“ fügt „@Paul “ ein → speichern → bei Paul:
     Neuigkeiten-Karte „@DICH …“, Kachel „@DICH“, Text hervorgehoben; Song öffnen → weg.

## Windows-App (vor dem ersten Einsatz und nach größeren Änderungen, am PC)

Automatisch bei jedem Windows-Release: Selbsttest (Verschlüsselung, WAV → M4A, Lesen) und
Fenstertest (künstliche Daten, ohne Server). Von Hand am PC:

143. **Installieren:** `BandPlan-….msi` öffnen → Windows-Warnung „Weitere Informationen“ →
     „Trotzdem ausführen“ → Startmenü „BandPlan“ öffnet das Fenster.
144. **Profil:** Hinweis „eigenes Mitglied, nur für Demos“ → Name „Testperson (PC)“ → Speichern.
145. **Beitreten:** Einladung einer **Test-Band** einfügen → Beitreten → Demos der Band
     erscheinen. Am Handy: Mitgliederliste zeigt „Computer, nur für Demos“.
146. **Proben:** Am Handy eine Probe vorschlagen → der PC wird nicht gefragt; stimmen alle
     Handys zu, steht die Probe fest. Bandkalender zeigt den PC nicht.
147. **Hochladen per Ziehen:** WAV aus dem Explorer ins Fenster ziehen → Dialog → neuer Song
     „Test“, Spur „Gesamt“ → Hochladen → Song erscheint, am Handy auch, spielt ab.
148. **Hochladen per Knopf:** Im Song bei einer Spur eine Datei hochladen (Auswahl zeigt nur
     Tonformate) → Notiz → Hochladen → neue Version.
149. **Abspielen:** ▶, Pause, Springen auf dem Regler, Mischpult mit 2 Spuren.
150. **Aufnehmen:** Spur → Aufnehmen → Mikrofon erlauben (Windows-Datenschutz) → Stopp →
     Hochladen → am Handy abspielbar.
151. **Esc:** In einem Song Esc → zurück zur Liste.
152. **Update:** Neuere MSI installieren → Daten (Profil, Band) bleiben.

## Benachrichtigungen (Android, zwei Geräte, Test-Band)

153. **Frage nach dem Update:** App öffnen → „Benachrichtigungen?“ → Einschalten → Android
     fragt nach der Berechtigung → erlauben. „Nein“ → kommt nicht wieder.
154. **Einstellungen:** Benachrichtigungen an → Arten erscheinen (an: Songs, Erwähnungen);
     „Wie oft nachschauen?“ steht auf 30 min, Hinweis zu Akku ist sichtbar; Abstand 15 min wählen.
154a. **Test:** „Test-Benachrichtigung schicken“ → nach ~5 s Benachrichtigung mit BP-Symbol in
     der Signalfarbe; Signalfarbe in Einstellungen → Design ändern → nächster Test in der neuen
     Farbe.
155. **Melden:** Handy A schließen. Handy B legt einen Song an und erwähnt A mit @Name → nach
     spätestens etwa 15–30 min auf A eine Benachrichtigung „Testband: @Dich erwähnt · 1 neuer
     Song“ → antippen → der Song öffnet sich.
156. **Nicht doppelt, nichts Eigenes:** Erneut warten → keine zweite Meldung. A lädt selbst etwas
     hoch → keine Meldung auf A.
157. **Aus heißt aus:** Benachrichtigungen aus → B ändert etwas → auf A kommt nichts.
158. **Ruhezeiten und Sperrbildschirm:** Ruhezeit um die aktuelle Stunde → nichts; danach
     gesammelt. „Auf dem Sperrbildschirm verbergen“ → gesperrt nur „Neues in deiner Band“.

## Wiedergabe bei geschlossener App

159. **Android:** Aufnahme abspielen → Home-Taste → Ton läuft weiter, Benachrichtigung mit Song,
     Spur, Band und ⏪ ⏯ ⏩ ✕; Knöpfe wirken; Sperrbildschirm zeigt dieselbe Steuerung.
160. **Pause/Wegwischen:** ⏯ → pausiert, Benachrichtigung lässt sich wegwischen → weg, nichts läuft.
161. **Ton-Störungen:** Kopfhörer abziehen → Pause. Andere App spielt Musik → BandPlan pausiert.
162. **Wegwischen der App:** In „Zuletzt verwendet“ BandPlan wegwischen → Ton stoppt,
     Benachrichtigung verschwindet.
163. **Mischpult:** im Hintergrund weiter synchron; Benachrichtigung zeigt „Mischpult · n Spuren“.
165. **Windows-Update:** Startseite → „Nach Updates suchen“ → mit neuester Version: „Du hast die
     neueste Version“; mit älterer: Hinweis „Version … ist da“ → „Jetzt aktualisieren“ → App
     schließt sich, Installation läuft, danach neue Version mit allen Daten.
166. **Mischpult deckungsgleich:** Song mit 8 Ableton-Spuren → „Mischpult“ ▶ → kein Versatz, kein
     Flanger/Hall-Effekt zwischen den Spuren; mehrmals springen, Pause/Weiter, Solo/Stumm → bleibt
     deckungsgleich. Auch mit App im Hintergrund und auf Windows.
167. **Windows-Update behält Daten:** In der Band angemeldet → „Nach Updates suchen“ → „Jetzt
     aktualisieren“ → kein Assistent, nur kurzer Fortschrittsbalken → BandPlan öffnet sich von
     selbst wieder, weiter in der Band angemeldet, Aufnahmen da. Daten liegen in
     `%LOCALAPPDATA%\BandPlan-Daten`.
168. **Demo-Kacheln:** Jemand anderes kommentiert/lädt hoch → Kachel zeigt „● 1 NEU“ (auch auf orangen Kacheln lesbar), nach dem Öffnen weg.
169. **Audio-Notiz:** Song → Notizen → „Audio-Notiz aufnehmen“ → aufnehmen, Text → erscheint mit ▶ bei allen; abhaken.
170. **Klassisches Design:** Einstellungen → Anzeige → Design „Klassisch“ → alle Seiten bedienbar, zurück zu „TE“.
171. **Schnittmenge:** Setlists → „+“ → „Neue Musik-Schnittmenge“ (Genauigkeit) → Playlists wählen → zweites Gerät wählt auch → Listen „genau …“ → „Als Setlist“.
172. **Passiv:** Gründer → Mitglied antippen → „Passives Mitglied“ → bei neuer Probe nicht unter „wartet“, Kalender ohne die Person.
173. **Verknüpfen:** Handy: Mitglied „PC“ → „Das bin auch ich“; PC: Mitglied „Handy“ → dasselbe → eine Person, eine Stimme reicht, Mitgliederzahl −1.
174. **Version hochschieben:** Spur → Verlauf → ältere Version „aktuell“ → steht oben, keine Kopie.
175. **Responsiv:** PC-Fenster ganz schmal und ganz breit ziehen (Demos-only und ganze App) → nichts abgeschnitten, Inhalt mittig.
176. **Funktionen kennenlernen:** Startseite → ⓘ neben dem Zahnrad → Funktion wählen → „Weiter“ bis zum Ende → „Ausprobieren“ öffnet die richtige Seite; „Zurück“/„Übersicht“ funktionieren.
177. **Update-Hinweis:** Mit älterer Version öffnen → oben auf der Startseite „Update verfügbar“ → „Herunterladen“ öffnet die Release-Seite/APK im Browser.
178. **Nach Updates suchen:** Einstellungen → Über BandPlan → „Nach Updates suchen“ → Meldung „neueste Version“ (bzw. Update-Hinweis); am PC in der vollständigen App ebenso.

## Songideen, „Fertig“ und Setlists (0.17.4, zwei Geräte)

179. **Idee aufnehmen:** Demos → „Songideen“ → „+“ → Aufnehmen → Stopp → Weiter → Name und Notiz →
     Hochladen → Idee steht in der Liste, spielt mit ▶; das andere Gerät zeigt „NEU“ an der Kachel und
     eine Karte in den Neuigkeiten, nach dem Öffnen weg. Dasselbe mit „Datei hochladen“ (WAV).
180. **Spur dazu:** Am anderen Gerät Idee öffnen → „Spur dazu“ → Aufnehmen → Name/Symbol → Haken
     „Vorhandene Spuren dabei abspielen“ → Aufnahme startet zusammen mit der ersten Spur, stoppt mit
     ihr zusammen. „Verwerfen“ während der Aufnahme → nichts spielt weiter.
181. **Versatz:** Mischpult ▶ → Regler „Versatz“ verschieben → sofort hörbar, Stelle bleibt; „−“/„+“
     ändern um 10 ms; das andere Gerät hört es genauso.
182. **Kommentare und Notizen:** Spur abspielen → „Kommentar bei …“ mit @Name → Erwähnung beim anderen,
     Antippen öffnet die Idee. Notiz ändern und abhaken.
183. **Zusammenlegen:** Zwei Ideen lange drücken → „Zusammenlegen“ → Rückfrage nennt den Namen →
     eine Idee mit allen Spuren. „Rückgängig“ in 5 s → beide wieder da.
184. **In Demo umwandeln:** Idee mit einer Spur → Aufnahme ist „Gesamt“; mit mehreren → je eine Spur,
     Versatz stimmt im Mischpult. Kommentare und Notizen sind da, die Idee ist weg, Aufnahmen spielen
     auf beiden Geräten.
185. **Löschen:** Eigene Idee löschen → weg bei allen; fremde Idee als normales Mitglied → kein
     Mülleimer.
186. **Fertig / In Arbeit:** Song öffnen → „Als fertig markieren“ → in der Liste gefüllte Taste mit Haken, beim
     anderen Gerät auch. Zwei Songs lange drücken → „✓ Fertig“. Filter „In Arbeit“/„Fertig“/„Alle“ mit
     richtigen Zahlen; gefiltert am Griff verschieben → ausgeblendete Songs behalten ihren Platz.
     Beide Designs, hell und dunkel.
187. **Setlist-Zeilen:** Langer Titel und Interpret gut lesbar unter Cover und Tasten; Pfeile, ✕ und
     Abspielen eigener Songs funktionieren.
188. **Schnittmenge:** Cover sichtbar (bestehende nach kurzer Zeit); Tipp aufs Cover öffnet den Song in
     Spotify/TIDAL, mit verknüpfter Setlist in dieser Playlist. Karte zeigt „Dabei“ und „Noch nicht
     gewählt“ auch zugeklappt.
189. **Hinweise und PC:** Nach dem Update erscheint einmal die Vorstellung, „Ausprobieren“ springt
     richtig. PC: „Outlook-Link ändern“ → Speichern/Trennen; Einstellungen → Über BandPlan → „Auf diesem
     PC nur Demos nutzen“ und zurück mit „Ganze App nutzen“; Songideen auch in „nur Demos“; hochkantes
     Handyfoto als Profilbild steht richtig herum.

## Loop, Tonart/BPM, Ziehen am PC (0.17.5)

190. **Loop:** Mischpult ▶ → „Loop“ → Song läuft am Ende ohne Pause von vorn. „Start hier“/„Ende hier“
     → nur diese Stelle, ohne Lücke oder Knacken, auch mit 8 Spuren und am PC. Regler verschieben,
     Stumm/Solo und Versatz währenddessen; „Loop“ aus → läuft normal weiter.
191. **Tonart und BPM:** Im Song, in einer Idee und in den Notizen setzen, im Takt tippen, entfernen →
     beim anderen Gerät gleich, steht in den Listen; Idee umwandeln → beides ist in der Demo.
192. **Ziehen am PC:** WAV auf eine Spur → Notiz-Dialog dieser Spur; daneben → Auswahl mit diesem Song;
     zwei Dateien auf die Songideen → nacheinander Namen; in eine Idee → neue Spur; Bild auf Profil-
     und Bandbild; Sicherung auf „Sicherung“. Der Rand leuchtet beim Darüberziehen.

## Genauer Loop, Metronom, Einklappen (0.17.6)

193. **Loop genau:** „Start hier“/„Ende hier“ im Takt tippen → sitzt; −/+ ändert um 0,05 s und springt an
     den Anfang; mit BPM „2 Takte“ → genau zwei Takte. Blaue Leiste direkt unter der Abspielleiste.
194. **Loop bei einer Aufnahme:** Spur ▶ → „Loop“ → läuft an derselben Stelle weiter, ohne Lücke;
     Pause, Springen, „Loop“ aus → Ende stoppt wie gewohnt.
195. **Metronom:** Aufnehmen → „Nur vorzählen“ → 4 Klicks, dann Aufnahme; „Durchgehend“ mit Kopfhörern.
     In einer Songidee mit vorhandener Spur: beide liegen im Mischpult übereinander. Dialog während des
     Vorzählens schließen → Stille.
196. **Demo-Liste:** Griff links, Scrollen rechts verschiebt nichts; Songideen und Filter zuklappen →
     bleibt nach Neustart so; schmal und breit ansehen.
197. **Schnittmenge:** zuklappen; Stift → Playlists/Name/Genauigkeit ändern, auch wenn alle gewählt haben;
     in der Setlist „… · genau n“ steht „Bei: …“ mit den richtigen Namen.

## Antworten, Zeiten antippen, Loop im Takt (0.17.7)

198. **Antworten:** Kommentar an einer Aufnahme → „Antworten“ → beim anderen Gerät steht die Antwort
     darunter, mit „NEU“ und in den Neuigkeiten („ANTWORT · …“). Beide antworten gleichzeitig → beide
     Antworten bleiben. Auch bei Notiz und Audio-Notiz und in einer Songidee; Idee umwandeln → alles da.
     Eigene Antwort ändern/löschen; Kommentar löschen → Hinweis auf die Antworten. Mehr als 4 Antworten →
     ältere aufklappbar. Beide Designs, hell und dunkel.
199. **Zeiten antippen:** „bei 0:10 zu laut“ als Kommentar, Antwort und Notiz → Tipp auf 0:10 spielt die
     richtige Spur ab dort (Notiz: „Gesamt“), auch wenn sie pausiert ist. In den Notizen „▶ 0:10“ antippen.
     „19:30 Uhr“ bleibt normaler Text.
200. **Loop im Takt:** Song mit BPM → „Loop“ → „Takte“ → Regler ziehen rastet ein; „Eins hier“ beim ersten
     Schlag → Loop sitzt im Takt; −/+ bei Start/Ende springt taktweise. „Schläge“, dann noch mal antippen =
     aus. Beim anderen Gerät gilt dieselbe Eins, auch im Mischpult. Ohne BPM: alles wie bisher.

## Update-Hinweis (0.17.8)

201. **Update-Hinweis:** Gibt es eine neuere Version, steht nach dem Öffnen (Release-App, ein paar Sekunden)
     ganz oben „Update verfügbar“, auch nach Neustart. Ohne Internet öffnen, dann mit → Hinweis kommt.
     PC: „Später“ → erst beim nächsten Start wieder; bleibt BandPlan offen, kommt der Hinweis nach
     spätestens gut einer Stunde.

## Eigene Datenbank, Gründungscode, Statistik (0.18.0)

202. **Bestehende Band:** nach dem Update ist alles da; Änderung auf Gerät A erscheint auf B, auch wenn B noch
     0.17.8 hat. Aufnahme hochladen und anhören. Alter Einladungslink geht weiter.
203. **Gründungscode:** als Gründer Einstellungen → Band → „Datenbank“ → Code erstellen, kopieren, teilen. Auf einem
     Gerät ohne eigene Band gründen → Code wird verlangt; falscher Code → Meldung; richtiger → Band ist da; derselbe
     Code ein zweites Mal → abgelehnt. Als Gründer selbst gründen → keine Frage nach dem Code.
204. **Eigene Datenbank:** neues Supabase-Projekt, drei Schritte in der App. Ohne Skript → verständliche Meldung;
     geheimer Schlüssel → abgelehnt. Gründen, zweites Gerät einladen (0.18.0): Kalender, Demo, Sofort-Abgleich gehen.
     Gleichzeitig in der bisherigen Band sein → beide laufen. Version 0.17.8 nimmt den Link nicht an.
205. **Statistik:** Schnittmenge aufklappen → „Statistik: Wer mit wem?“ → alle Paare derer, die gewählt haben, auch mit
     0 Songs; verknüpfte Konten zählen als eine Person. Beide Designs, hell und dunkel.

## Loop-Anfang, Songs je Genauigkeit (0.18.2)

206. **Loop-Anfang:** M4A- und MP3-Aufnahme mit deutlichem Schlag → Loop genau auf den Schlag setzen → er ist bei jedem
     Durchlauf gleich laut, auch gleich nach −/+; 1 s nach dem Anfang kein Aussetzer. Ebenso im Mischpult mit
     mehreren Spuren und bei „Loop“ über den ganzen Song. Handy und PC.
207. **Songs je Genauigkeit:** Schnittmenge → „Statistik“ → „Genau 4 Leute“ … „Genau 2 Leute“ mit Anzahl, auch 0; die
     Zahlen passen zu den Listen darüber, bei fehlender Setlist steht der Grund. Beide Designs, hell und dunkel.

## Längere Schnittmengen-Listen (0.18.3)

208. **Bis 400 Songs:** Schnittmenge mit mehr als 150 Treffern auf dem Gerät der startenden Person öffnen → Setlist wächst
     (höchstens 400), vorhandene Songs bleiben; öffnet flüssig, Scrollen geht. Anderes Gerät sieht dieselbe Liste.
     Mit Spotify/TIDAL verknüpft: neue Songs kommen in die Playlist, nichts verschwindet.

## Wellenform, Kommentare im Mischpult, tägliche Schnittmenge (0.18.3)

209. **Kommentare im Mischpult:** Kommentare an zwei Spuren → im Mischpult nach Zeit sortiert, mit Spurname. Antippen
     spielt alle Spuren ab dort; bei Versatz stimmt die Stelle. Einklappen bleibt. Antworten, Abhaken, Ändern gehen.
210. **Wellenform:** Songidee mit BPM → Linien passen nach „Eins hier“ zu den Schlägen; Größer/Kleiner, Ziehen, Antippen.
     Scrollen der Seite geht weiter. Mit 92,5 BPM auch am Ende des Songs. Idee mit nur einer Spur. Beide Designs.
211. **Verschieben:** Spur ziehen → sofort zu hören, Gitter bleibt stehen; „Einrasten“ trifft den angefassten Schlag;
     −/+, Rückgängig, Zurücksetzen. Zweites Gerät hört dasselbe. Idee in Demo umwandeln → Versatz bleibt.
212. **Schnittmenge aktualisieren:** Song in eigener Playlist ergänzen → Stift → „Jetzt aktualisieren“ → Zahl ändert
     sich. Ohne Internet → Meldung, alte Songs bleiben. Am nächsten Tag Setlists öffnen → geht von selbst.

## Verlauf in den Neuigkeiten (0.18.4)

213. **Verlauf:** Neuigkeiten öffnen → unter „Verlauf“ steht Vergangenes, das Neueste oben; „Ältere anzeigen“ lädt mehr.
     Song, Idee und Setlist antippen öffnet sie. Beide Designs, hell und dunkel, Handy und PC.
214. **Nur Ungesehenes zählt:** Gerät B kommentiert → A: Zahl an „Neues“. Seite öffnen → Zahl weg, Eintrag mit „NEU“ im
     Verlauf. App neu starten → Zahl bleibt weg. Nach dem Ansehen kommt dazu keine Benachrichtigung mehr.
     Nach dem Update von 0.18.3 zählt Altes nicht als neu, eine unbeantwortete Probe schon.

## Schnittmenge ohne Meldungen (0.18.5)

215. **Stille Schnittmenge:** Gerät B hat bei „Setlists“ die Benachrichtigung an. A fügt seiner gewählten Playlist einen
     Song hinzu und öffnet die Setlists → die Schnittmengen-Liste ändert sich, bei B kommt nichts und „Neues“ zählt
     nicht hoch. Ändert A eine normale Setlist → bei B kommt die Meldung.

## Zusammen aufnehmen (0.18.5)

216. **Technikprobe:** Zwei Handys im selben WLAN. A: Demos → „Zusammen aufnehmen“ → „Sitzung starten“; B sieht A nach
     wenigen Sekunden und tippt „Beitreten“. 10 min etwas spielen, stoppen → Spuren werden ausgerichtet. Anfang **und**
     Ende im Mischpult anhören: kein hörbares Echo zwischen den Spuren.
217. **Hotspot ohne Internet:** A macht einen Hotspot an, mobile Daten aus, B verbindet sich damit → Beitreten, aufnehmen,
     Übertragen gehen. Findet B nichts: „Adresse eingeben“ mit der Adresse von A.
218. **Gesperrter Bildschirm:** Beide Handys während der Aufnahme sperren, 5 min warten → Aufnahme ist vollständig, die
     Benachrichtigung war sichtbar und verschwindet nach dem Beenden der Sitzung.
219. **Störungen:** WLAN bei B mitten in der Aufnahme aus- und wieder einschalten → B nimmt weiter auf und liefert
     nach. B während der Aufnahme anrufen → A zeigt „Mikrofon blockiert“. App bei B beenden → Spur bis dahin ist da.
220. **Soundcheck:** Leise, normal, sehr laut → „Zu leise“, „Gut“, „Übersteuert“ auf allen Geräten.
221. **Vorzählen und Vorlauf:** Tempo 120 → vier Klicks, dann beginnt der Take. Vorlauf an, 30 s spielen, dann erst
     starten → „Vorlauf mitnehmen“ beim Behalten enthält die Zeit davor.
222. **Ganze Probe:** Zwei Songs mit Pause dazwischen → beide werden vorgeschlagen; Anfang/Ende ändern, einen behalten.
223. **Behalten:** Als neue Songidee und als Spuren einer Demo → alle in der Band hören sie, „Gute Stelle!“ steht als
     Kommentar da. Papierkorb: ablegen, zurückholen, endgültig löschen.
224. **Mischpult:** Panning, Auto-Mix, Mix speichern (Handy und PC) und Mix teilen. „Nach Klang ausrichten“ mit zwei
     selbst gestarteten Aufnahmen desselben Songs. PC mit Mikrofon tritt einer Sitzung bei. Beide Designs.
225. **Verstärkung:** Mischpult → „Verstärkung“ → leise Spur auf +12 dB: sofort lauter. Laute Spur auf +18 dB: Zahl rot, Hinweis,
     kein hartes Knacksen. „Mix speichern“ klingt wie das Mischpult. „Auto-Mix“ ändert nur die Verstärkung.
226. **Mischpult merkt sich:** Regler ändern, bis zum Ende hören → Mischpult bleibt offen, ▶ beginnt von vorn. Schließen, App
     neu starten, wieder abspielen → alles wie eingestellt. Andere Aufnahme hat eigene Werte. „Übernehmen von …“ nur mit
     Panning; „Zurücksetzen“ einzeln und alles; Wert antippen setzt nur diese Spur zurück. „Behalten“ → Werte bleiben.
227. **Papierkorb:** Aufnahme hineinlegen → Hinweis. „Papierkorb“ unten öffnet ein Fenster: zurückholen, endgültig löschen.
228. **Eine Stimme, zwei Handys:** Zwei Handys 0,5 m und 2 m entfernt, 1 min sprechen → klingt im Mischpult wie eine Person
     (mit etwas Raumklang), nicht wie zwei. „Messwerte vom Ausrichten“: alle Abweichungen unter 10 ms.
229. **Pegelanzeige:** Balken folgen dem Ton, Stumm/Solo → Balken leer. Nach Auto-Mix liegen die Ø-Werte nah beieinander.
230. **Mehrfachauswahl und Papierkorb leeren:** Mitspieler-Handy: lange drücken, „Alle auswählen“, löschen → Papierkorb leeren.
     Songideen und Demos aus diesen Aufnahmen spielen weiter.
231. **Klang:** Bei jeder Spur „Klang“ → „Vorschlag“, „Original hören“; jedes Werkzeug einzeln an/aus (Werte bleiben), Wert antippen
     setzt zurück. „Hintergrund absenken“: Strich im Pegel verschieben, Pausen werden leiser. „Übersprechen mindern“ mit
     zwei Instrumenten in einem Raum. „Fertiger Mix“ klingt genauso. Läuft auf dem Handy ohne Aussetzer (5 Spuren, alles an).
232. **Scrollposition:** Auf Start, Demos, Song, Idee, Setlist, Neues, Einstellungen nach unten scrollen, etwas öffnen, zurück →
     gleiche Stelle; auch beim Reiterwechsel und erneuten Öffnen. „Probe vorschlagen“ und Profil: keine alten Eingaben.
233. **Auswahl in der Kopfzeile:** Aufnahme lange drücken → oben Anzahl, „Alle“, ✕, Papierkorb. Zurück-Taste hebt die Auswahl auf.

## Paare (0.19.0)

234. **Paar gründen:** Bands verwalten → „Gründen“ → „Paar“, Name der zweiten Person, Code → Startseite zeigt „Eure Konten“, unten
     nur Start, Playlists, Neues. Die eigene Band ist unverändert (alle Reiter, Setlists, Verknüpfungen).
235. **Zwei Spotify-Konten:** Person 1 verbinden, dann Person 2: Hinweis → Browser → „Nicht du?“ → anderes Konto → beide „Verbunden“.
     Einmal absichtlich dasselbe Konto nehmen → Meldung „schon bei der anderen Person verbunden“.
236. **Nicht freigeschaltet:** Konto ohne Eintrag unter „User Management“ verbinden → verständliche Meldung, bleibt „Nicht verbunden“.
     Anmeldung im Browser abbrechen → „wurde abgebrochen“.
237. **Gemeinsame Playlist:** „Neue Liste“ → erscheint in jedem verbundenen Konto. Song hier, bei Person 1 und bei Person 2 hinzufügen und
     löschen → überall gleich. „Lösen“ bei einem Konto → entsteht dort nicht von selbst neu.
238. **Spotify + TIDAL:** wie 237 mit einem TIDAL-Konto; ein Song, den es dort nicht gibt, fehlt nur dort.
239. **Schnittmenge:** „+“ → „Neue Musik-Schnittmenge“ → erst Person 1, dann Person 2 (mit „♥ Lieblingssongs“) → Ergebnis als Playlist, „In
     alle Konten“ überträgt sie. Statistik nennt beide Namen.
240. **Hintergrund (Android):** App schließen, bei Person 2 in Spotify einen Song hinzufügen, gut 30 min warten → Song ist auch im Konto
     von Person 1. Benachrichtigung nur, wenn „Setlists“ eingeschaltet ist. „Aus“ → nichts passiert.
241. **Paar löschen:** Playlists in Spotify/TIDAL bleiben, das Konto der zweiten Person ist abgemeldet.

# Testschritte im Emulator (vor jedem Release)

Testdaten immer künstlich anlegen (z. B. Namen „Testperson A“).

1. **Profil anlegen:** Name eingeben, Bild auswählen, Speichern → Hauptmenü erscheint.
2. **Profil bearbeiten:** Hauptmenü → Profil-Karte → Name ändern → Speichern.
3. **Band gründen:** Name „Testband“, Server `ws://10.0.2.2:8080` (Test-Version)
   → Band-Seite zeigt „Mit dem Server verbunden“.
4. **Einladen:** „Mitglieder einladen“ → Teilen-Menü öffnet sich mit Link.
5. **Beitreten:** Hauptmenü → „Band beitreten“ → Unsinn einfügen → Fehlermeldung;
   echten Link einfügen → Bandname erscheint → „Beitreten“.
   Gleicher Link nochmal → „Du bist schon in …“.
6. **Kalender laden:** Vor dem ersten Tippen darf die App nicht nach dem
   Kalender fragen. „Meinen Kalender laden und teilen“ → Zugriff erlauben
   → „Zuletzt geladen: …“ erscheint. „Mein Kalender“ zeigt die Testtermine;
   Wochen vor/zurück blättern. Zugriff verweigern → Hinweistext erscheint.
7. **Gemeinsamer Kalender:** Testtermin erscheint rot mit Namen,
   freie Zeiten grün. Zweites Testgerät tritt bei → dessen Zeiten erscheinen.
8. **Einstellungen:** „Kalender-Liste anzeigen“ → Kalender abwählen →
   Kalender neu laden → Termine verschwinden aus dem gemeinsamen Kalender. Sicherung speichern, Band verlassen,
   Sicherung laden → Band ist wieder da.
9. **Band verlassen:** Bestätigen → Band verschwindet aus dem Hauptmenü.

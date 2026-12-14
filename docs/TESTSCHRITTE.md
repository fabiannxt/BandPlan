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
8. **Gemeinsamer Kalender:** Startseite zeigt „Nächste freie Zeit für alle“.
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

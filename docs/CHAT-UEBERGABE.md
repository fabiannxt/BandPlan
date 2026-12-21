# Übergabe für einen neuen Chat (Stand 21.12.2026)

Zum Start eines neuen Chats einfügen:

> Checke das GitHub-Repo `fabiannxt/BandPlan` aus. Lies `CLAUDE.md`, `docs/CHAT-UEBERGABE.md`
> und `docs/OFFEN.md` und arbeite dann an BandPlan weiter.

## Stand

- Android **0.17.2** und Windows **0.17.1** sind veröffentlicht. Die Windows-App für 0.17.2
  wurde nicht gebaut, weil es keinen Wunsch dafür gab.
- Das iPhone ist eingestellt. Es gibt nur noch Android und Windows, beide immer mit denselben
  Funktionen; was beide gemeinsam haben, liegt in `shared/`.
- Nächste Version: `versionName` muss vor der ersten neuen Funktion auf **0.17.3** gesetzt werden
  (versionCode 30). Danach stehen die neuen Einträge in `AppNews.kt` auf dieser Version.

## Wichtige Dateien

- Regeln: `CLAUDE.md`; ausführlich in `docs/PRINZIPIEN.md`.
- Offene Punkte und verworfene Ideen: `docs/OFFEN.md`.
- Release-Anleitung: `docs/UEBERGABE.md`. Testschritte: `docs/TESTSCHRITTE.md`
  (zuletzt Nr. 177).
- „Neu in BandPlan“: `shared/.../data/AppNews.kt`. Angezeigt wird nur Wichtigkeit 3,
  höchstens 4 Einträge.
- „Funktionen kennenlernen“ (der ⓘ-Knopf): `shared/.../ui/Guides.kt`. Jede neue Funktion
  bekommt dort eine Anleitung.
- Benachrichtigungen: `shared/.../Notifier.kt`.
- Neuigkeiten: `ui/NewsScreens.kt`.
- Update-Prüfung:
  - Android: `data/AppUpdate.kt`.
  - Windows: `desktop/DesktopUpdater.kt`.
- Kernlogik: `AppCore.kt`.
- Datenmodell: `data/Model.kt`.
- Musik-Schnittmenge: `data/Blends.kt` mit `ui/BlendScreens.kt`.
- Verknüpfte Konten und passive Mitglieder: `data/Persons.kt`.

## Arbeitsweise (Kurzfassung)

- Eine **Frage ist kein Auftrag**: erst antworten, dann auf ihr Ok warten.
- Alles Fertige kommt sofort auf `main`. Die CI-Prüfung muss grün sein; testen tut sie in
  Android Studio.
- Release nur, wenn sie es sagt:
  - Android mit `gh workflow run release.yml`.
  - Windows (`release-windows.yml`) nur, wenn sie es ausdrücklich sagt.
- Bei jeder neuen Funktion:
  - Eintrag in `AppNews.kt`.
  - Anleitung in `Guides.kt`.
  - Benachrichtigungen mitdenken.
  - CHANGELOG, OFFEN und TESTSCHRITTE pflegen.
- Nach einem Release bekommt sie eine kurze Liste, was sich geändert hat.
- `gh release view` geht in dieser Umgebung nicht, stattdessen
  `gh api repos/fabiannxt/BandPlan/releases/tags/vX.Y.Z`.

## Wartet auf ihr Ok

- Nach einem Update von selbst eine kurze Vorstellung der neuen Funktionen zeigen
  (Seiten mit „Ausprobieren“).
- Hinweis „Spotify/TIDAL neu verbinden“, wenn die Anmeldung abläuft.
- Pauls Kalender (0 Kalender auf dem Pixel, Android 17): Die Diagnose soll erweitert werden;
  vermutlich liegt es an unterschiedlichen Profilen.

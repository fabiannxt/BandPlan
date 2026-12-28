# Übergabe für einen neuen Chat (Stand 28.12.2026)

Zum Start eines neuen Chats einfügen:

> Checke das GitHub-Repo `fabiannxt/BandPlan` aus. Lies `CLAUDE.md`, `docs/CHAT-UEBERGABE.md`
> und `docs/OFFEN.md` und arbeite dann an BandPlan weiter.

## Stand

- **0.19.0** ist für Android und Windows angestoßen (28.12.2026).
- Das iPhone ist eingestellt. Es gibt nur noch Android und Windows, beide immer mit denselben
  Funktionen; was beide gemeinsam haben, liegt in `shared/`.
- Bei der nächsten Funktion: `versionName` auf **0.19.1** und versionCode auf 43 setzen; neue Einträge in
  `AppNews.kt` bekommen diese Version.

## Wichtige Dateien

- Regeln: `CLAUDE.md`; ausführlich in `docs/PRINZIPIEN.md`.
- Offene Punkte und verworfene Ideen: `docs/OFFEN.md`.
- Release-Anleitung: `docs/UEBERGABE.md`. Testschritte: `docs/TESTSCHRITTE.md`
  (zuletzt Nr. 241).
- „Neu in BandPlan“: `shared/.../data/AppNews.kt`. Angezeigt wird nur Wichtigkeit 3,
  höchstens 4 Einträge.
- „Funktionen kennenlernen“ (der ⓘ-Knopf): `shared/.../ui/Guides.kt`. Jede neue Funktion
  bekommt dort eine Anleitung.
- Benachrichtigungen: `shared/.../Notifier.kt`.
- Neuigkeiten: `ui/NewsScreens.kt`, Verlauf und „gesehen“: `News.kt`.
- Update-Prüfung:
  - Android: `data/AppUpdate.kt`.
  - Windows: `desktop/DesktopUpdater.kt`.
- Kernlogik: `AppCore.kt`.
- Datenmodell: `data/Model.kt`.
- Songideen: `data/Ideas.kt` mit `ui/IdeaScreens.kt`.
- Antworten auf Kommentare: `ui/Replies.kt`. Loop-Raster: `data/LoopRaster.kt` mit `ui/Loop.kt`.
- Wellenform: `ui/Waveform.kt` mit `data/WaveGrid.kt`.
- Hinweise und Vorstellung nach Updates: `ui/Hints.kt`.
- Musik-Schnittmenge: `data/Blends.kt` mit `ui/BlendScreens.kt`.
- Zusammen aufnehmen: Ordner `together/` mit `ui/TogetherScreens.kt`, `ui/TakeScreen.kt`, `ui/MixTools.kt`
  (Hauptschalter `TOGETHER_UI`; Zurücknehmen siehe `docs/OFFEN.md`).
- Paare: `data/Pairs.kt` mit `ui/PairScreens.kt`.
- Verknüpfte Konten und passive Mitglieder: `data/Persons.kt`.

## Arbeitsweise (Kurzfassung)

- **Sparsam:** möglichst wenige Token und GitHub-Minuten (Einzelheiten in `CLAUDE.md`).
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

## Wartet

- **Zusammen aufnehmen** (0.18.5): auf `main`, aber noch nicht mit echten Handys ausprobiert (Testschritte 216–224).
- Vorschläge und offene Rückmeldungen (Paul, Windows-Spurname): siehe `docs/OFFEN.md`.

import SwiftUI
import Shared

// Rahmen der iPhone-App. Alles Weitere (Oberfläche, Daten, Abgleich) steckt im
// gemeinsamen Kotlin-Teil „Shared“ – derselbe Code wie auf Android.
@main
struct BandPlanApp: App {
    @Environment(\.scenePhase) private var phase

    var body: some Scene {
        WindowGroup {
            ComposeView()
                .ignoresSafeArea()
                // Einladungslinks und Rücksprung aus der Spotify-/Tidal-Anmeldung (bandplan://…)
                .onOpenURL { url in BandPlanIos.shared.openUrl(url: url.absoluteString) }
        }
        .onChange(of: phase) { now in
            // Nur arbeiten, solange die App sichtbar ist (keine Hintergrund-Arbeit)
            switch now {
            case .active: BandPlanIos.shared.foreground()
            case .background: BandPlanIos.shared.background()
            default: break
            }
        }
    }
}

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainKt.MainViewController()
    }

    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}

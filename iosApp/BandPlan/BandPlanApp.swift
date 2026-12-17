import SwiftUI
import BackgroundTasks
import Shared

// Rahmen der iPhone-App. Alles Weitere (Oberfläche, Daten, Abgleich) steckt im
// gemeinsamen Kotlin-Teil „Shared“ – derselbe Code wie auf Android.
@main
struct BandPlanApp: App {
    @Environment(\.scenePhase) private var phase

    /** Hintergrundaktualisierung für Benachrichtigungen (abgesprochen 17.12.2026). */
    static let refreshTask = "io.github.fabiannxt.bandplan.neues"

    init() {
        BGTaskScheduler.shared.register(forTaskWithIdentifier: BandPlanApp.refreshTask, using: nil) { task in
            BandPlanApp.scheduleRefresh()
            task.expirationHandler = { task.setTaskCompleted(success: false) }
            DispatchQueue.global(qos: .utility).async {
                BandPlanIos.shared.backgroundCheck()
                task.setTaskCompleted(success: true)
            }
        }
    }

    /** Nächste Abfrage frühestens nach dem eingestellten Abstand; wann genau, entscheidet iOS.
        Sind Benachrichtigungen aus, wird nichts eingeplant (kein Nachschauen im Hintergrund). */
    static func scheduleRefresh() {
        guard BandPlanIos.shared.notifyOn() else {
            BGTaskScheduler.shared.cancel(taskRequestWithIdentifier: refreshTask)
            return
        }
        let request = BGAppRefreshTaskRequest(identifier: refreshTask)
        let minutes = max(15, Int(BandPlanIos.shared.notifyMinutes()))
        request.earliestBeginDate = Date(timeIntervalSinceNow: TimeInterval(minutes * 60))
        try? BGTaskScheduler.shared.submit(request)
    }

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
            case .background:
                BandPlanIos.shared.background()
                BandPlanApp.scheduleRefresh()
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

import SwiftUI
import BackgroundTasks
import Combine
import AVFoundation
import UIKit
import UserNotifications
import AapsShared

/// The app shell, built once into both AAPSClient and AAPSClient2.
///
/// The two products differ only in bundle id, name and icon, exactly as the Android `aapsclient`
/// and `aapsclient2` flavours do, so that one phone can follow two Nightscout sites at once. None
/// of that belongs in the code: the name is read back from the bundle, so this file does not know
/// or care which of the two it is running as.
@main
struct ClientApp: App {

    /// Firebase is started here, before SwiftUI builds anything.
    ///
    /// Crashlytics does not need an `AppDelegate` - an `init()` on the `App` is early enough, and
    /// early is the point: its signal handlers have to be installed before there is anything to
    /// crash. It also puts Kotlin's own terminate handler on top of Crashlytics', because the Kotlin
    /// runtime does not start until the first call into the framework, which happens later in
    /// `AapsAppView.makeUIViewController`. That ordering is what keeps a Kotlin crash readable.
    ///
    /// `start()` never raises. A missing or broken `GoogleService-Info.plist` means no crash
    /// reporting, not no app.
    init() {
        CrashlyticsCrashReporter.start()
        BackgroundKeepAlive.shared.install()
        // Fork addition: ask for notification permission at first launch. The Kotlin side asks only when
        // the first notification is posted, so until an alarm fires the app is missing from iOS settings.
        UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge]) { granted, _ in
            NSLog("Notification permission granted=\(granted)")
        }
    }

    var body: some SwiftUI.Scene {
        WindowGroup {
            ShellView()
        }
    }
}

/// Hosts AAPS itself inside SwiftUI.
///
/// Compose Multiplatform hands back a plain UIViewController, so SwiftUI shows it the way it shows
/// any UIKit screen. Nothing here is drawn by SwiftUI: this is the real `AapsAppRoot` from
/// `appshell/commonMain` - the same theme, splash gate, dialog hosts and navigation the Android app
/// runs - built by the Kotlin graph on the other side of this call.
struct AapsAppView: UIViewControllerRepresentable {

    func makeUIViewController(context: Context) -> UIViewController {
        // The Nightscout socket is handed to the Kotlin graph from here, because it is written in
        // Swift and cannot carry a Kotlin annotation. Android and desktop contribute their own
        // socket.io client automatically; this is the same project's Swift client, so both platforms
        // speak to Nightscout identically.
        AapsAppHostKt.aapsAppViewController(
            nsSocketFactory: SwiftNsSocketFactory(),
            crashReporter: CrashlyticsCrashReporter.shared
        )
    }

    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}

/// The whole screen is AAPS.
///
/// The diagnostic page that used to live here - module count, DI check, database round trip - was
/// scaffolding for proving the pieces worked one at a time. They do, so the app shows the app.
/// `ShellInfo`'s checks are still there and still callable if a single layer needs isolating again.
struct ShellView: View {

    @State private var showDiagnostics = false

    var body: some View {
        AapsAppView()
            .onReceive(NotificationCenter.default.publisher(for: Notification.Name("SakharokDiagnostics"))) { _ in
                showDiagnostics = true
            }
            .sheet(isPresented: $showDiagnostics) {
                NavigationStack {
                    TimelineView(.periodic(from: .now, by: 5)) { _ in
                        ScrollView {
                            Text(BackgroundKeepAlive.shared.diagnostics)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .padding()
                        }
                    }
                    .navigationTitle("Фоновая работа")
                    .navigationBarTitleDisplayMode(.inline)
                    .toolbar {
                        ToolbarItem(placement: .confirmationAction) {
                            Button("Готово") { showDiagnostics = false }
                        }
                    }
                }
            }
            .ignoresSafeArea()
    }
}

/// Keeps the client running while it is in the background (fork addition).
///
/// iOS suspends an app a few seconds after it leaves the screen. For a follower that is fatal: the
/// Nightscout socket closes, so Nightscout's own alarms (high, low, urgent, forecast, stale data,
/// loop not running, pump and uploader battery) never reach the phone until someone opens the app.
///
/// While in the background this loops one second of silence through `AVAudioPlayer`, on category
/// `playback` with `mixWithOthers`, so it neither makes a sound nor stops music or a call. iOS keeps
/// a playing app alive (Info.plist `UIBackgroundModes` = `audio`), so the socket stays open and
/// `IosAlarmSoundPlayer` can ring when an alarm arrives. xDrip4iOS and LoopFollow use the same method.
///
/// Limits: it does not survive the app being swiped away in the app switcher or a phone restart, and
/// iOS may still end it under heavy memory pressure. It costs some battery.
final class BackgroundKeepAlive {

    static let shared = BackgroundKeepAlive()

    private var player: AVAudioPlayer?
    private var observers: [NSObjectProtocol] = []

    private init() {}

    private var watchdog: Timer?
    private var alarmActive = false
    private var generation = 0
    private var recovering = false
    private var lastPulse = Date()
    private var lastGap: Int?
    private var lastMemoryWarning: Date?
    private var refresh: BGAppRefreshTask?
    private let refreshID = "app.aaps.sakharok.refresh"
    private var registered = false
    private var refreshState = "Ещё не запускалось"
    private var scheduleState = "Не запланировано"
    private var notificationIssue = false

    private func age(_ date: Date?) -> String {
        guard let date else { return "нет отметки" }
        return "\(max(0, Int(-date.timeIntervalSinceNow))) с назад"
    }

    var diagnostics: String {
        let sound = alarmActive ? "тревога" : (player?.isPlaying == true ? "воспроизводится" : "остановлен")
        let gap = lastGap.map { "\($0) с" } ?? "не замечена"
        return [
            "Последний замер: " + age(latestReading),
            "Проверка процесса: " + age(lastPulse),
            "Последняя пауза ≥ 60 с: " + gap,
            "Фоновый звук: " + sound,
            "Резервная проверка: " + refreshState,
            "Планировщик iOS: " + scheduleState,
            "Предупреждение о памяти: " + age(lastMemoryWarning),
            "Таймер уведомлений: " + (notificationIssue ? "была ошибка" : age(lastArmed)),
            "Работа процесса не подтверждает связь с Nightscout. Проверяйте время замера."
        ].joined(separator: "\n\n")
    }

    private func scheduleRefresh() {
        guard registered else { return }
        let request = BGAppRefreshTaskRequest(identifier: refreshID)
        request.earliestBeginDate = Date(timeIntervalSinceNow: 15 * 60)
        do {
            try BGTaskScheduler.shared.submit(request)
            scheduleState = "запрос принят"
        } catch {
            scheduleState = "запрос отклонён"
            NSLog("Sakharok refresh submit: %@", error.localizedDescription)
        }
    }

    private func beginRefresh(_ task: BGAppRefreshTask) {
        guard refresh == nil else { task.setTaskCompleted(success: false); return }
        refresh = task
        refreshState = "проверяем свежесть замера"
        task.expirationHandler = { [weak self, weak task] in
            DispatchQueue.main.async {
                guard let self, let task, self.refresh === task else { return }
                self.finishRefresh(false)
            }
        }
        scheduleRefresh()
        checkRefresh()
        DispatchQueue.main.asyncAfter(deadline: .now() + 22) { [weak self, weak task] in
            guard let self, let task, self.refresh === task else { return }
            self.finishRefresh(false)
        }
    }

    private func checkRefresh() {
        guard refresh != nil else { return }
        if let latestReading, abs(latestReading.timeIntervalSinceNow) < 90 {
            finishRefresh(true)
        } else {
            NotificationCenter.default.post(name: Notification.Name("SakharokRefreshRequested"), object: nil)
        }
    }

    private func finishRefresh(_ fresh: Bool) {
        guard let task = refresh else { return }
        refresh = nil
        refreshState = fresh ? "свежий замер подтверждён" : "свежий замер не подтверждён"
        task.setTaskCompleted(success: fresh)
    }


    /// Starts the silent loop at launch and keeps it running for the life of the process.
    ///
    /// The first version only started it from `didEnterBackground` and stopped it on return. iOS
    /// does not reliably let an app *begin* playback once it is already on its way to the
    /// background, so the loop never ran and the app was suspended as before. LoopFollow and
    /// xDrip4iOS play continuously for the same reason. The loop is silent and mixed with other
    /// audio, so playing it in the foreground as well costs nothing audible.
    func install() {
        guard observers.isEmpty else { return }
        let center = NotificationCenter.default
        registered = BGTaskScheduler.shared.register(forTaskWithIdentifier: refreshID, using: .main) { [weak self] task in
            guard let self, let request = task as? BGAppRefreshTask else {
                task.setTaskCompleted(success: false)
                return
            }
            self.beginRefresh(request)
        }
        if !registered { scheduleState = "регистрация недоступна" }
        observers.append(center.addObserver(forName: UIApplication.didEnterBackgroundNotification, object: nil, queue: .main) { [weak self] _ in
            self?.scheduleRefresh()
        })
        observers.append(center.addObserver(forName: UIApplication.didReceiveMemoryWarningNotification, object: nil, queue: .main) { [weak self] _ in
            self?.lastMemoryWarning = Date()
            // Avoid clearing shared auth/network caches or releasing an active alarm.
            if let self, !self.alarmActive, self.player?.isPlaying == false {
                self.player = nil
            }
        })
        observers.append(center.addObserver(forName: Notification.Name("SakharokGraphReady"), object: nil, queue: .main) { [weak self] _ in
            self?.checkRefresh()
        })
        observers.append(center.addObserver(forName: Notification.Name("SakharokAlarmBegan"), object: nil, queue: .main) { [weak self] _ in
            self?.alarmActive = true
            self?.cancelRecovery()
        })
        observers.append(center.addObserver(forName: Notification.Name("SakharokAlarmEnded"), object: nil, queue: .main) { [weak self] _ in
            self?.alarmActive = false
            self?.start()
        })
        observers.append(center.addObserver(forName: Notification.Name("SakharokReadingTime"), object: nil, queue: .main) { [weak self] note in
            guard let raw = note.object as? String, let milliseconds = Double(raw) else { return }
            self?.scheduleMissingReading(Date(timeIntervalSince1970: milliseconds / 1000))
        })
        for name in [UIApplication.didEnterBackgroundNotification,
                     UIApplication.willEnterForegroundNotification,
                     UIApplication.didBecomeActiveNotification] {
            observers.append(center.addObserver(forName: name, object: nil, queue: .main) { [weak self] _ in
                self?.start()
            })
        }
        observers.append(center.addObserver(forName: AVAudioSession.interruptionNotification, object: nil, queue: .main) { [weak self] note in
            self?.handleInterruption(note)
        })
        // Bluetooth or a car disconnecting can pause playback without an interruption.
        observers.append(center.addObserver(forName: AVAudioSession.routeChangeNotification, object: nil, queue: .main) { [weak self] note in
            guard let raw = note.userInfo?[AVAudioSessionRouteChangeReasonKey] as? UInt,
                  let reason = AVAudioSession.RouteChangeReason(rawValue: raw) else { return }
            // A category change is reported as a route change too, and start() may change the
            // category: reacting to it would loop.
            switch reason {
            case .oldDeviceUnavailable, .newDeviceAvailable, .wakeFromSleep, .noSuitableRouteForCategory:
                NSLog("BackgroundKeepAlive: route change \(raw)")
                self?.restartLoop()
            default:
                break
            }
        })
        observers.append(center.addObserver(forName: AVAudioSession.mediaServicesWereResetNotification, object: nil, queue: .main) { [weak self] _ in
            self?.player = nil
            self?.start()
        })
        // An alarm sound reconfigures the shared audio session; check now and then that the loop
        // is still playing and restart it if not.
        watchdog = Timer.scheduledTimer(withTimeInterval: 15, repeats: true) { [weak self] _ in
            guard let self else { return }
            let now = Date()
            let gap = now.timeIntervalSince(self.lastPulse)
            if gap >= 60 { self.lastGap = Int(gap) }
            self.lastPulse = now
            NotificationCenter.default.post(name: Notification.Name("SakharokRuntimePulse"), object: nil)
            self.start()
        }
        start()
    }

    private func start() {
        armDeadManAlert()
        guard !alarmActive else { return }
        let session = AVAudioSession.sharedInstance()
        if session.category != .playback || !session.categoryOptions.contains(.mixWithOthers) || session.categoryOptions.contains(.duckOthers) {
            do {
                try session.setCategory(.playback, mode: .default, options: [.mixWithOthers])
            } catch {
                NSLog("BackgroundKeepAlive: setCategory error: \(error.localizedDescription)")
                return
            }
        }
        do {
            try session.setActive(true)
        } catch {
            NSLog("BackgroundKeepAlive: setActive error: \(error.localizedDescription)")
            return
        }
        if player == nil {
            do {
                let created = try AVAudioPlayer(data: BackgroundKeepAlive.silentWav())
                created.numberOfLoops = -1
                created.volume = 1.0
                created.prepareToPlay()
                player = created
            } catch {
                NSLog("BackgroundKeepAlive: cannot create player: \(error.localizedDescription)")
                return
            }
        }
        if player?.isPlaying != true {
            let started = player?.play() ?? false
            NSLog("BackgroundKeepAlive: started=\(started)")
        }
        if player?.isPlaying == true && recovering { cancelRecovery() }
    }

    /// A safety net for when iOS suspends or ends the app anyway.
    ///
    /// Every check pushes local notifications 10, 20 and 30 minutes into the future. While the app is alive
    /// the requests are renewed about every 30 seconds. When the app stops running (suspended,
    /// killed for memory, crashed), nothing pushes it any more and iOS delivers it, so the parent
    /// learns that nobody is watching the BG instead of trusting a silent phone. Opening the app
    /// pushes it again. Swiping the app away on purpose also fires it, which is the point.
    private func armDeadManAlert() {
        let now = Date()
        if let last = lastArmed, now.timeIntervalSince(last) < 25 { return }
        lastArmed = now
        let content = UNMutableNotificationContent()
        content.title = "Проверьте «Сахарок»"
        content.body = "Нет подтверждения фоновой работы. Откройте приложение и проверьте время замера."
        content.sound = .default
        if #available(iOS 15.0, *) { content.interruptionLevel = .timeSensitive }
        // A chain instead of one banner: a single missed notification left the parent with no
        // warning at all. While the app runs, every one of them keeps being pushed forward.
        let center = UNUserNotificationCenter.current()
        for (id, delay) in BackgroundKeepAlive.deadManChain {
            let trigger = UNTimeIntervalNotificationTrigger(timeInterval: delay, repeats: false)
            center.add(UNNotificationRequest(identifier: id, content: content, trigger: trigger)) { error in
                if let error {
                    DispatchQueue.main.async { self.notificationIssue = true }
                    NSLog("BackgroundKeepAlive: dead-man alert error: \(error.localizedDescription)") }
            }
        }
    }

    // An independent one-shot deadline. A running audio player, duplicate entry
    // or an old history backfill must never postpone it.
    private var latestReading: Date?
    private func scheduleMissingReading(_ sample: Date) {
        let age = Date().timeIntervalSince(sample)
        guard age >= -60 else { return }
        if let latest = latestReading, sample <= latest { return }
        latestReading = sample
        if age < 90 {
            NotificationCenter.default.post(name: Notification.Name("SakharokFreshSample"), object: nil)
            finishRefresh(true)
        }
        guard age < 15 * 60 else { return }
        let content = UNMutableNotificationContent()
        content.title = "Сахарок · Нет свежих замеров"
        content.body = "Проверьте время последнего замера и связь с Nightscout."
        content.sound = .default
        if #available(iOS 15.0, *) { content.interruptionLevel = .timeSensitive }
        let trigger = UNTimeIntervalNotificationTrigger(timeInterval: max(1, 15 * 60 - age), repeats: false)
        let id = "sakharok.missingReading"
        let center = UNUserNotificationCenter.current()
        center.removeDeliveredNotifications(withIdentifiers: [id])
        center.add(UNNotificationRequest(identifier: id, content: content, trigger: trigger)) { error in
            if let error {
                DispatchQueue.main.async { self.notificationIssue = true }
                NSLog("Sakharok missing reading alert: %@", error.localizedDescription)
            }
        }
    }

    private var lastArmed: Date?
    private static let deadManChain: [(String, TimeInterval)] = [
        ("sakharok.deadman.10", 10 * 60),
        ("sakharok.deadman", 20 * 60),
        ("sakharok.deadman.30", 30 * 60),
    ]

    private var interruptionTask: UIBackgroundTaskIdentifier = .invalid

    private func handleInterruption(_ note: Notification) {
        guard let raw = note.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt,
              let type = AVAudioSession.InterruptionType(rawValue: raw) else { return }
        NSLog("BackgroundKeepAlive: interruption \(type == .began ? "began" : "ended")")
        cancelRecovery()
        guard !alarmActive else { return }
        recovering = true
        let token = generation
        interruptionTask = UIApplication.shared.beginBackgroundTask(withName: "SakharokAudioInterruption") { [weak self] in
            guard let self, self.generation == token else { return }
            self.cancelRecovery()
        }
        let delays: [Double] = type == .began ? [1, 3, 5, 8, 12, 18, 25] : [0.5, 2, 5]
        for (index, delay) in delays.enumerated() {
            DispatchQueue.main.asyncAfter(deadline: .now() + delay) { [weak self] in
                guard let self, self.generation == token, !self.alarmActive else { return }
                self.restartLoop()
                if self.generation == token && index == delays.count - 1 { self.cancelRecovery() }
            }
        }
    }

    private func restartLoop() {
        guard !alarmActive else { return }
        player?.stop()
        player = nil
        start()
    }

    private func cancelRecovery() {
        recovering = false
        generation &+= 1
        endInterruptionTask()
    }

    private func endInterruptionTask() {
        guard interruptionTask != .invalid else { return }
        UIApplication.shared.endBackgroundTask(interruptionTask)
        interruptionTask = .invalid
    }

    /// One second of 8 kHz, 16-bit mono silence as a WAV file, built in memory.
    private static func silentWav() -> Data {
        let sampleRate: UInt32 = 8000
        let dataSize: UInt32 = sampleRate * 2
        var wav = Data()
        func append32(_ value: UInt32) { var v = value.littleEndian; wav.append(Data(bytes: &v, count: 4)) }
        func append16(_ value: UInt16) { var v = value.littleEndian; wav.append(Data(bytes: &v, count: 2)) }
        wav.append("RIFF".data(using: .ascii)!)
        append32(36 + dataSize)
        wav.append("WAVE".data(using: .ascii)!)
        wav.append("fmt ".data(using: .ascii)!)
        append32(16)
        append16(1)
        append16(1)
        append32(sampleRate)
        append32(sampleRate * 2)
        append16(2)
        append16(16)
        wav.append("data".data(using: .ascii)!)
        append32(dataSize)
        wav.append(Data(count: Int(dataSize)))
        return wav
    }
}

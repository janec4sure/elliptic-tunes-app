import SwiftUI
import AVFoundation
import MediaPlayer
import UniformTypeIdentifiers
import Shared

final class ReleaseUpdates: NSObject, UpdateDriver {
    func check() {
        let url = URL(string: "https://api.github.com/repos/janec4sure/elliptic-tunes-app/releases/latest")!
        var request = URLRequest(url: url)
        request.timeoutInterval = 20
        request.setValue("EllipticTunes-Update", forHTTPHeaderField: "User-Agent")
        request.setValue("application/vnd.github+json", forHTTPHeaderField: "Accept")
        URLSession.shared.dataTask(with: request) { data, response, _ in
            guard let http = response as? HTTPURLResponse, http.statusCode == 200,
                  let data = data, data.count <= 100_000, let body = String(data: data, encoding: .utf8) else {
                Updates.shared.fail(message: "Could not check GitHub Releases. Check your connection and try again.")
                return
            }
            let current = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? ""
            Updates.shared.receive(content: body, current: current)
        }.resume()
    }
    func openRelease(tag: String) {
        guard Updates.shared.version(tag: tag) != nil,
              let url = URL(string: "https://github.com/janec4sure/elliptic-tunes-app/releases/tag/" + tag) else { return }
        DispatchQueue.main.async { UIApplication.shared.open(url) }
    }
}

final class PresetDocuments: NSObject, PresetFileDriver, UIDocumentPickerDelegate {
    private func presenter() -> UIViewController? {
        let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
        var view = scenes.flatMap { $0.windows }.first { $0.isKeyWindow }?.rootViewController
        while let presented = view?.presentedViewController { view = presented }
        return view
    }
    func importFile() {
        let type = UTType("app.elliptictunes.preset") ?? .json
        let picker = UIDocumentPickerViewController(forOpeningContentTypes: [type], asCopy: true)
        picker.delegate = self
        presenter()?.present(picker, animated: true)
    }
    func documentPicker(_ controller: UIDocumentPickerViewController, didPickDocumentsAt urls: [URL]) {
        if let url = urls.first { Self.receive(url) }
    }
    static func receive(_ url: URL) {
        let access = url.startAccessingSecurityScopedResource()
        defer { if access { url.stopAccessingSecurityScopedResource() } }
        let size = (try? url.resourceValues(forKeys: [.fileSizeKey]).fileSize) ?? 0
        guard size <= 1_000_000, let data = try? Data(contentsOf: url),
              let content = String(data: data, encoding: .utf8) else {
            PresetFiles.shared.receive(content: "")
            return
        }
        PresetFiles.shared.receive(content: content)
    }
    func exportFile(name: String, content: String) {
        let safe = name.components(separatedBy: CharacterSet.alphanumerics.union(CharacterSet(charactersIn: " _-")).inverted).joined(separator: "_")
        let url = FileManager.default.temporaryDirectory.appendingPathComponent(safe + ".etpreset")
        do {
            try Data(content.utf8).write(to: url, options: .atomic)
            let sheet = UIActivityViewController(activityItems: [url], applicationActivities: nil)
            if let popover = sheet.popoverPresentationController, let view = presenter()?.view {
                popover.sourceView = view
                popover.sourceRect = CGRect(x: view.bounds.midX, y: view.bounds.midY, width: 1, height: 1)
            }
            presenter()?.present(sheet, animated: true)
        } catch { PresetFiles.shared.receive(content: "") }
    }
}

final class EngineDriver: NSObject, NativeAudioDriver {
    private let engine = AVAudioEngine()
    private let player = AVAudioPlayerNode()
    private let format: AVAudioFormat
    private let lock = NSLock()
    private var queued = 0
    private var closed = false

    init(rate: Int32) {
        format = AVAudioFormat(standardFormatWithSampleRate: Double(rate), channels: 2)!
        super.init()
        engine.attach(player)
        engine.connect(player, to: engine.mainMixerNode, format: format)
    }
    func start() {
        guard !closed else { return }
        do {
            try AVAudioSession.sharedInstance().setCategory(.playback, mode: .default)
            try AVAudioSession.sharedInstance().setActive(true)
            if !engine.isRunning { try engine.start() }
            player.play()
        } catch {
            NSLog("Elliptic audio start failed: %@", error.localizedDescription)
        }
    }
    func enqueue(interleaved: KotlinFloatArray) -> Bool {
        lock.lock()
        if closed || queued >= 3 { lock.unlock(); return false }
        queued += 1
        lock.unlock()
        let frames = Int(interleaved.size) / 2
        guard let buffer = AVAudioPCMBuffer(pcmFormat: format, frameCapacity: AVAudioFrameCount(frames)),
              let channels = buffer.floatChannelData else {
            lock.lock(); queued -= 1; lock.unlock()
            return false
        }
        buffer.frameLength = AVAudioFrameCount(frames)
        for i in 0..<frames {
            channels[0][i] = interleaved.get(index: Int32(i * 2))
            channels[1][i] = interleaved.get(index: Int32(i * 2 + 1))
        }
        player.scheduleBuffer(buffer, completionCallbackType: .dataPlayedBack) { [weak self] _ in
            guard let self = self else { return }
            self.lock.lock(); self.queued -= 1; self.lock.unlock()
        }
        return true
    }
    func isBluetooth() -> Bool {
        AVAudioSession.sharedInstance().currentRoute.outputs.contains {
            $0.portType == .bluetoothA2DP || $0.portType == .bluetoothHFP || $0.portType == .bluetoothLE
        }
    }
    func playedFrames() -> Int64 {
        guard let renderTime = player.lastRenderTime,
              let time = player.playerTime(forNodeTime: renderTime),
              time.isSampleTimeValid else { return 0 }
        // playerTime is the render position. Account for the downstream output
        // pipeline before placing the visual playhead.
        let latencyFrames = Int64(max(0, player.outputPresentationLatency) * time.sampleRate)
        return max(0, time.sampleTime - latencyFrames)
    }
    func pause() { player.pause() }
    func close() {
        lock.lock(); closed = true; lock.unlock()
        player.stop()
        engine.stop()
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
    }
}

final class AudioCoordinator {
    private var observers: [NSObjectProtocol] = []
    init() {
        PlatformKt.configureIosAudio(factory: { rate in EngineDriver(rate: rate.int32Value) }, listener: { status in
            DispatchQueue.main.async {
                var info: [String: Any] = [
                    MPMediaItemPropertyTitle: "Elliptic Tunes",
                    MPMediaItemPropertyArtist: "Generative ambient music"
                ]
                info[MPNowPlayingInfoPropertyPlaybackRate] = status == "Playing" ? 1.0 : 0.0
                MPNowPlayingInfoCenter.default().nowPlayingInfo = status == "Stopped" ? nil : info
            }
        })
        let commands = MPRemoteCommandCenter.shared()
        commands.playCommand.addTarget { _ in
            DispatchQueue.main.async { Tunes.shared.controller.play() }; return .success
        }
        commands.pauseCommand.addTarget { _ in
            DispatchQueue.main.async { Tunes.shared.controller.pause() }; return .success
        }
        commands.stopCommand.addTarget { _ in
            DispatchQueue.main.async { Tunes.shared.controller.stop() }; return .success
        }
        let center = NotificationCenter.default
        observers.append(center.addObserver(forName: AVAudioSession.interruptionNotification, object: nil, queue: .main) { note in
            if let raw = note.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt,
               raw == AVAudioSession.InterruptionType.began.rawValue {
                Tunes.shared.controller.pause()
            }
        })
        observers.append(center.addObserver(forName: AVAudioSession.routeChangeNotification, object: nil, queue: .main) { note in
            if let raw = note.userInfo?[AVAudioSessionRouteChangeReasonKey] as? UInt,
               raw == AVAudioSession.RouteChangeReason.oldDeviceUnavailable.rawValue {
                Tunes.shared.controller.pause()
            }
        })
    }
    deinit { observers.forEach { NotificationCenter.default.removeObserver($0) } }
}

struct SharedScreen: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }
    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

@main struct EllipticTunesApp: App {
    private let audio = AudioCoordinator()
    private let documents = PresetDocuments()
    private let updates = ReleaseUpdates()
    init() {
        HdrOverlay.shared.driver = MetalHdrDriver()
        PresetFiles.shared.driver = documents
        Updates.shared.driver = updates
        Updates.shared.check()
    }
    var body: some Scene {
        WindowGroup {
            SharedScreen().ignoresSafeArea().preferredColorScheme(.dark).onOpenURL { url in
                if url.isFileURL { PresetDocuments.receive(url) }
            }
        }
    }
}

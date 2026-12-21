import SwiftUI
import AVFoundation
import MediaPlayer
import Shared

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
    var body: some Scene {
        WindowGroup { SharedScreen().ignoresSafeArea() }
    }
}

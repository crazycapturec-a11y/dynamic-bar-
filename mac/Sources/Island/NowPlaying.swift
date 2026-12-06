import AppKit
import SwiftUI

enum MediaCommand {
    case playPause, next, previous

    var mediaRemote: UInt32 {
        switch self {
        case .playPause: return 2
        case .next: return 4
        case .previous: return 5
        }
    }

    var script: String {
        switch self {
        case .playPause: return "playpause"
        case .next: return "next track"
        case .previous: return "previous track"
        }
    }
}

/**
 * What's playing. macOS's own Now Playing (MediaRemote) covers every app,
 * browsers included, on macOS 12 to 15.3. From 15.4 Apple only shares it with
 * its own apps, so Spotify and Music are also read directly (AppleScript; the
 * Mac asks once to allow it).
 */
final class NowPlaying {
    static let shared = NowPlaying()

    private typealias GetInfo = @convention(c) (DispatchQueue, @escaping @convention(block) (CFDictionary?) -> Void) -> Void
    private typealias Register = @convention(c) (DispatchQueue) -> Void
    private typealias Send = @convention(c) (UInt32, CFDictionary?) -> Bool

    private var getInfo: GetInfo?
    private var register: Register?
    private var send: Send?
    private var timer: Timer?
    private let scriptQueue = DispatchQueue(label: "island.applescript")
    private var lastScript = Date.distantPast
    private var artworkKey = ""
    private var artwork: NSImage?
    private var accent = defaultAccent
    /** When a track was last reported (see nothingPlaying). */
    private var lastSeen = Date()

    func start() {
        if let handle = dlopen("/System/Library/PrivateFrameworks/MediaRemote.framework/MediaRemote", RTLD_NOW) {
            if let s = dlsym(handle, "MRMediaRemoteGetNowPlayingInfo") { getInfo = unsafeBitCast(s, to: GetInfo.self) }
            if let s = dlsym(handle, "MRMediaRemoteRegisterForNowPlayingNotifications") { register = unsafeBitCast(s, to: Register.self) }
            if let s = dlsym(handle, "MRMediaRemoteSendCommand") { send = unsafeBitCast(s, to: Send.self) }
        }
        register?(DispatchQueue.main)
        let names = [
            "kMRMediaRemoteNowPlayingInfoDidChangeNotification",
            "kMRMediaRemoteNowPlayingApplicationIsPlayingDidChangeNotification",
            "kMRMediaRemoteNowPlayingApplicationDidChangeNotification",
        ]
        for name in names {
            NotificationCenter.default.addObserver(forName: Notification.Name(name), object: nil, queue: .main) { [weak self] _ in
                self?.refresh()
            }
        }
        // Spotify and Music announce every change themselves.
        for name in ["com.spotify.client.PlaybackStateChanged", "com.apple.Music.playerInfo"] {
            DistributedNotificationCenter.default().addObserver(forName: Notification.Name(name), object: nil, queue: .main) { [weak self] _ in
                self?.lastScript = .distantPast
                self?.refresh()
            }
        }
        timer = Timer.scheduledTimer(withTimeInterval: 1, repeats: true) { [weak self] _ in self?.refresh() }
        refresh()
    }

    func refresh() {
        guard Prefs.shared.music else { return }
        guard let getInfo else {
            readApps()
            return
        }
        getInfo(DispatchQueue.main) { [weak self] dict in
            guard let self else { return }
            let info = (dict as NSDictionary?) as? [String: Any] ?? [:]
            guard let title = info["kMRMediaRemoteNowPlayingInfoTitle"] as? String, !title.isEmpty else {
                self.readApps()
                return
            }
            let artist = info["kMRMediaRemoteNowPlayingInfoArtist"] as? String ?? ""
            let album = info["kMRMediaRemoteNowPlayingInfoAlbum"] as? String ?? ""
            let duration = (info["kMRMediaRemoteNowPlayingInfoDuration"] as? NSNumber)?.doubleValue ?? 0
            let elapsed = (info["kMRMediaRemoteNowPlayingInfoElapsedTime"] as? NSNumber)?.doubleValue ?? 0
            let rate = (info["kMRMediaRemoteNowPlayingInfoPlaybackRate"] as? NSNumber)?.doubleValue ?? 0
            let stamp = info["kMRMediaRemoteNowPlayingInfoTimestamp"] as? Date ?? Date()
            let key = title + "|" + artist
            if key != self.artworkKey, let data = info["kMRMediaRemoteNowPlayingInfoArtworkData"] as? Data {
                self.setArtwork(NSImage(data: data), key: key)
            }
            self.lastSeen = Date()
            IslandModel.shared.nowPlaying = NowPlayingInfo(
                title: title, artist: artist, album: album,
                artwork: key == self.artworkKey ? self.artwork : nil,
                accent: key == self.artworkKey ? self.accent : defaultAccent,
                duration: duration, elapsed: elapsed, timestamp: stamp, playing: rate > 0,
                source: .mediaRemote
            )
        }
    }

    func command(_ command: MediaCommand) {
        let model = IslandModel.shared
        if command == .playPause, var current = model.nowPlaying {
            // Answer the click at once; the real state follows.
            current.elapsed = current.position(at: Date())
            current.timestamp = Date()
            current.playing.toggle()
            model.nowPlaying = current
        }
        switch model.nowPlaying?.source ?? .mediaRemote {
        case .mediaRemote:
            _ = send?(command.mediaRemote, nil)
        case .spotify:
            scriptQueue.async { _ = self.run("tell application \"Spotify\" to \(command.script)") }
        case .music:
            scriptQueue.async { _ = self.run("tell application \"Music\" to \(command.script)") }
        }
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) {
            self.lastScript = .distantPast
            self.refresh()
        }
    }

    private func setArtwork(_ image: NSImage?, key: String) {
        artworkKey = key
        artwork = image
        accent = image?.accentColor ?? defaultAccent
    }

    // MARK: Spotify and Music

    /**
     * Nothing is reported as playing. Apps (Safari especially) often stop
     * reporting a paused track, so the last one stays in the island, paused,
     * for up to 30 minutes, or until Spotify/Music quits if it came from there.
     */
    private func nothingPlaying() {
        let model = IslandModel.shared
        guard var last = model.nowPlaying else { return }
        let running = Set(NSWorkspace.shared.runningApplications.compactMap { $0.bundleIdentifier })
        let appQuit = (last.source == .spotify && !running.contains("com.spotify.client"))
            || (last.source == .music && !running.contains("com.apple.Music"))
        if appQuit || Date().timeIntervalSince(lastSeen) > 30 * 60 {
            model.nowPlaying = nil
        } else if last.playing {
            last.elapsed = last.position(at: Date())
            last.timestamp = Date()
            last.playing = false
            model.nowPlaying = last
        }
    }

    private func readApps() {
        let running = Set(NSWorkspace.shared.runningApplications.compactMap { $0.bundleIdentifier })
        let spotify = running.contains("com.spotify.client")
        let music = running.contains("com.apple.Music")
        guard spotify || music else {
            nothingPlaying()
            return
        }
        guard Date().timeIntervalSince(lastScript) > 1.5 else { return }
        lastScript = Date()
        scriptQueue.async {
            let fromSpotify = spotify ? self.readSpotify() : nil
            let fromMusic = music ? self.readMusic() : nil
            let candidates = [fromSpotify, fromMusic].compactMap { $0 }
            let best = candidates.first { $0.playing } ?? candidates.first
            DispatchQueue.main.async { self.publish(best) }
        }
    }

    private struct AppTrack {
        var source: NowPlayingSource
        var title: String
        var artist: String
        var album: String
        var duration: Double
        var position: Double
        var playing: Bool
        var artworkURL: String
    }

    private func publish(_ track: AppTrack?) {
        guard let track else {
            nothingPlaying()
            return
        }
        lastSeen = Date()
        let key = track.title + "|" + track.artist
        if key != artworkKey {
            setArtwork(nil, key: key)
            loadArtwork(for: track, key: key)
        }
        IslandModel.shared.nowPlaying = NowPlayingInfo(
            title: track.title, artist: track.artist, album: track.album,
            artwork: artwork, accent: accent,
            duration: track.duration, elapsed: track.position, timestamp: Date(), playing: track.playing,
            source: track.source
        )
    }

    private func loadArtwork(for track: AppTrack, key: String) {
        if track.source == .spotify, let url = URL(string: track.artworkURL), !track.artworkURL.isEmpty {
            URLSession.shared.dataTask(with: url) { data, _, _ in
                guard let data, let image = NSImage(data: data) else { return }
                DispatchQueue.main.async { self.applyArtwork(image, key: key) }
            }.resume()
        } else if track.source == .music {
            scriptQueue.async {
                let script = "tell application \"Music\"\ntry\nreturn raw data of artwork 1 of current track\nend try\nend tell"
                guard let data = self.run(script)?.data, let image = NSImage(data: data) else { return }
                DispatchQueue.main.async { self.applyArtwork(image, key: key) }
            }
        }
    }

    private func applyArtwork(_ image: NSImage, key: String) {
        guard key == artworkKey else { return }
        setArtwork(image, key: key)
        if var current = IslandModel.shared.nowPlaying {
            current.artwork = image
            current.accent = accent
            IslandModel.shared.nowPlaying = current
        }
    }

    private func readSpotify() -> AppTrack? {
        let script = """
        tell application "Spotify"
            if player state is stopped then return "stopped"
            set t to current track
            return (player state as string) & linefeed & (name of t) & linefeed & (artist of t) & linefeed & (album of t) & linefeed & (duration of t) & linefeed & (player position) & linefeed & (artwork url of t)
        end tell
        """
        guard let lines = run(script)?.stringValue?.components(separatedBy: "\n"), lines.count >= 6 else { return nil }
        return AppTrack(
            source: .spotify, title: lines[1], artist: lines[2], album: lines[3],
            duration: number(lines[4]) / 1000, position: number(lines[5]),
            playing: lines[0] == "playing", artworkURL: lines.count > 6 ? lines[6] : ""
        )
    }

    private func readMusic() -> AppTrack? {
        let script = """
        tell application "Music"
            if player state is stopped then return "stopped"
            set t to current track
            return (player state as string) & linefeed & (name of t) & linefeed & (artist of t) & linefeed & (album of t) & linefeed & (duration of t) & linefeed & (player position)
        end tell
        """
        guard let lines = run(script)?.stringValue?.components(separatedBy: "\n"), lines.count >= 6 else { return nil }
        return AppTrack(
            source: .music, title: lines[1], artist: lines[2], album: lines[3],
            duration: number(lines[4]), position: number(lines[5]),
            playing: lines[0] == "playing", artworkURL: ""
        )
    }

    private func number(_ text: String) -> Double {
        Double(text.trimmingCharacters(in: .whitespaces).replacingOccurrences(of: ",", with: ".")) ?? 0
    }

    private func run(_ source: String) -> NSAppleEventDescriptor? {
        var error: NSDictionary?
        let result = NSAppleScript(source: source)?.executeAndReturnError(&error)
        return error == nil ? result : nil
    }
}

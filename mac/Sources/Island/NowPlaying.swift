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
    private typealias SetElapsed = @convention(c) (Double) -> Void
    private typealias GetPID = @convention(c) (DispatchQueue, @escaping @convention(block) (Int32) -> Void) -> Void

    private var getInfo: GetInfo?
    private var register: Register?
    private var send: Send?
    private var setElapsed: SetElapsed?
    private var getPID: GetPID?
    /** The app MediaRemote says is playing, and its icon. */
    private var clientPID: Int32 = 0
    private var clientBundle: String?
    private var clientIcon: NSImage?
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
            if let s = dlsym(handle, "MRMediaRemoteSetElapsedTime") { setElapsed = unsafeBitCast(s, to: SetElapsed.self) }
            if let s = dlsym(handle, "MRMediaRemoteGetNowPlayingApplicationPID") { getPID = unsafeBitCast(s, to: GetPID.self) }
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
        getPID?(DispatchQueue.main) { [weak self] pid in self?.setClient(pid) }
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
            // Don't jump back while you are dragging the bar or just let go of it.
            if IslandModel.shared.seekPreview != nil { return }
            var liked = (info["kMRMediaRemoteNowPlayingInfoIsLiked"] as? NSNumber)?.boolValue
            if liked == nil, let previous = IslandModel.shared.nowPlaying, previous.title == title { liked = previous.liked }
            var track = NowPlayingInfo(
                title: title, artist: artist, album: album,
                artwork: key == self.artworkKey ? self.artwork : nil,
                accent: key == self.artworkKey ? self.accent : defaultAccent,
                duration: duration, elapsed: elapsed, timestamp: stamp, playing: rate > 0,
                source: .mediaRemote
            )
            track.appIcon = self.clientIcon
            track.bundleID = self.clientBundle
            track.liked = liked
            IslandModel.shared.nowPlaying = track
            if track.canLike, liked == nil { self.readMusicLiked() }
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

    // MARK: Seek, ☆ and the player's icon

    /** Drag-to-skip: jumps the song to `seconds`. */
    func seek(to seconds: Double) {
        let model = IslandModel.shared
        guard var current = model.nowPlaying else { return }
        let target = max(0, current.duration > 0 ? min(seconds, current.duration - 0.5) : seconds)
        current.elapsed = target
        current.timestamp = Date()
        model.nowPlaying = current
        let position = String(format: "%.2f", target)
        switch current.source {
        case .mediaRemote:
            if current.bundleID == "com.apple.Music" {
                scriptQueue.async { _ = self.run("tell application \"Music\" to set player position to \(position)") }
            } else if current.bundleID == "com.spotify.client" {
                scriptQueue.async { _ = self.run("tell application \"Spotify\" to set player position to \(position)") }
            } else {
                setElapsed?(target)
            }
        case .spotify:
            scriptQueue.async { _ = self.run("tell application \"Spotify\" to set player position to \(position)") }
        case .music:
            scriptQueue.async { _ = self.run("tell application \"Music\" to set player position to \(position)") }
        }
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.8) {
            self.lastScript = .distantPast
            self.refresh()
        }
    }

    /** Called when you let go of the progress bar. */
    func finishSeek() {
        let model = IslandModel.shared
        guard let target = model.seekPreview else { return }
        seek(to: target)
        // Keep the preview a moment so the bar doesn't flick back before the player catches up.
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) { model.seekPreview = nil }
    }

    /** ☆: love / favourite the song in Apple Music. */
    func toggleLike() {
        let model = IslandModel.shared
        guard var current = model.nowPlaying, current.canLike else { return }
        let on = !(current.liked ?? false)
        current.liked = on
        model.nowPlaying = current
        if Prefs.shared.haptics {
            NSHapticFeedbackManager.defaultPerformer.perform(.generic, performanceTime: .now)
        }
        let value = on ? "true" : "false"
        let script = """
        tell application "Music"
            try
                set favorited of current track to \(value)
            on error
                try
                    set loved of current track to \(value)
                end try
            end try
        end tell
        """
        scriptQueue.async { _ = self.run(script) }
    }

    private func readMusicLiked() {
        guard Date().timeIntervalSince(lastScript) > 1.5 else { return }
        lastScript = Date()
        scriptQueue.async {
            let value = self.run(Self.musicLikedScript)?.stringValue
            DispatchQueue.main.async {
                guard let value, var current = IslandModel.shared.nowPlaying, current.canLike else { return }
                current.liked = value == "true"
                IslandModel.shared.nowPlaying = current
            }
        }
    }

    private static let musicLikedScript = """
    tell application "Music"
        set lv to "?"
        try
            set lv to (favorited of current track) as string
        on error
            try
                set lv to (loved of current track) as string
            end try
        end try
        return lv
    end tell
    """

    private func setClient(_ pid: Int32) {
        guard pid != clientPID else { return }
        clientPID = pid
        let app = pid > 0 ? NSRunningApplication(processIdentifier: pid) : nil
        clientBundle = app?.bundleIdentifier
        clientIcon = app?.icon
    }

    private func icon(forBundle id: String) -> NSImage? {
        guard let url = NSWorkspace.shared.urlForApplication(withBundleIdentifier: id) else { return nil }
        return NSWorkspace.shared.icon(forFile: url.path)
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
        var liked: Bool? = nil
    }

    private func publish(_ track: AppTrack?) {
        guard let track else {
            nothingPlaying()
            return
        }
        lastSeen = Date()
        if IslandModel.shared.seekPreview != nil { return }
        let key = track.title + "|" + track.artist
        if key != artworkKey {
            setArtwork(nil, key: key)
            loadArtwork(for: track, key: key)
        }
        let bundle = track.source == .spotify ? "com.spotify.client" : "com.apple.Music"
        var info = NowPlayingInfo(
            title: track.title, artist: track.artist, album: track.album,
            artwork: artwork, accent: accent,
            duration: track.duration, elapsed: track.position, timestamp: Date(), playing: track.playing,
            source: track.source
        )
        info.bundleID = bundle
        info.appIcon = icon(forBundle: bundle)
        info.liked = track.liked
        IslandModel.shared.nowPlaying = info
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
            set lv to "?"
            try
                set lv to (favorited of t) as string
            on error
                try
                    set lv to (loved of t) as string
                end try
            end try
            return (player state as string) & linefeed & (name of t) & linefeed & (artist of t) & linefeed & (album of t) & linefeed & (duration of t) & linefeed & (player position) & linefeed & lv
        end tell
        """
        guard let lines = run(script)?.stringValue?.components(separatedBy: "\n"), lines.count >= 6 else { return nil }
        return AppTrack(
            source: .music, title: lines[1], artist: lines[2], album: lines[3],
            duration: number(lines[4]), position: number(lines[5]),
            playing: lines[0] == "playing", artworkURL: "",
            liked: lines.count > 6 && lines[6] != "?" ? lines[6] == "true" : nil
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

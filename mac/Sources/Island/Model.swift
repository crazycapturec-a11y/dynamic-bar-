import AppKit
import ApplicationServices
import SwiftUI

/** Where the island sits: the real notch, or a notch-sized spot on Macs without one. */
struct NotchGeometry: Equatable {
    var hasNotch: Bool
    var notchWidth: CGFloat
    var notchHeight: CGFloat

    static let fallback = NotchGeometry(hasNotch: false, notchWidth: 170, notchHeight: 26)

    init(hasNotch: Bool, notchWidth: CGFloat, notchHeight: CGFloat) {
        self.hasNotch = hasNotch
        self.notchWidth = notchWidth
        self.notchHeight = notchHeight
    }

    init(screen: NSScreen) {
        let top = screen.safeAreaInsets.top
        if top > 0, let left = screen.auxiliaryTopLeftArea, let right = screen.auxiliaryTopRightArea {
            hasNotch = true
            notchWidth = max(120, screen.frame.width - left.width - right.width)
            notchHeight = top
        } else {
            hasNotch = false
            notchWidth = 170
            let bar = screen.frame.maxY - screen.visibleFrame.maxY
            notchHeight = max(24, min(bar, 40))
        }
    }

    /** The built-in screen with the notch if there is one, else the main screen. */
    static func screen() -> NSScreen? {
        NSScreen.screens.first { $0.safeAreaInsets.top > 0 } ?? NSScreen.main ?? NSScreen.screens.first
    }
}

enum NowPlayingSource: Equatable { case mediaRemote, spotify, music }

struct NowPlayingInfo: Equatable {
    var title: String
    var artist: String
    var album: String
    var artwork: NSImage?
    var accent: Color
    var duration: Double
    var elapsed: Double
    var timestamp: Date
    var playing: Bool
    var source: NowPlayingSource
    /** The player's own icon, shown when the song has no artwork. */
    var appIcon: NSImage? = nil
    /** ☆ Loved / favourite (Music reports it; nil when unknown). */
    var liked: Bool? = nil
    /** The player app, e.g. com.apple.Music (nil when unknown). */
    var bundleID: String? = nil

    /** ☆ only works where the player lets Island set it: Apple Music. */
    var canLike: Bool { source == .music || bundleID == "com.apple.Music" }

    func position(at date: Date) -> Double {
        let p = elapsed + (playing ? date.timeIntervalSince(timestamp) : 0)
        return duration > 0 ? min(max(0, p), duration) : max(0, p)
    }
}

struct BatteryInfo: Equatable {
    var level: Int
    var charging: Bool
    var pluggedIn: Bool
}

enum HUDKind: Equatable { case volume, brightness }

struct HUDInfo: Equatable {
    var kind: HUDKind
    var value: Double
    var muted: Bool
}

struct NoticeInfo: Equatable {
    let id = UUID()
    var app: String
    var title: String
    var body: String
    var icon: NSImage?
    var accent: Color
    /** The macOS banner it came from: clicking the island presses it. */
    var element: AXUIElement?
    /** Island's own notices (timer done, update ready): what a click does. */
    var action: (() -> Void)? = nil
    /** SF Symbol drawn on the accent circle when there is no icon. */
    var symbol: String? = nil

    static func == (a: NoticeInfo, b: NoticeInfo) -> Bool { a.id == b.id }
}

enum Presentation: Hashable {
    case hidden, idle, privacy, music, timer, charging, hud, notice, headphones, focus, auth, expanded
}

enum IslandTab: Hashable { case home, timer, shelf }

/** A countdown started from the island (iPhone-style timer). */
struct TimerState: Equatable {
    var endsAt: Date
    var total: Double
    /** Seconds left while paused; nil while running. */
    var pausedLeft: Double?

    var paused: Bool { pausedLeft != nil }

    func left(at date: Date) -> Double {
        pausedLeft ?? max(0, endsAt.timeIntervalSince(date))
    }

    static func clock(_ seconds: Double) -> String {
        let total = Int(seconds.rounded(.up))
        let h = total / 3600
        let m = (total % 3600) / 60
        let s = total % 60
        return h > 0 ? String(format: "%d:%02d:%02d", h, m, s) : String(format: "%d:%02d", m, s)
    }
}

/** AirPods or other Bluetooth headphones that just connected. */
struct HeadphonesInfo: Equatable {
    struct Part: Equatable {
        var label: String
        var level: Int
    }
    var name: String
    var parts: [Part]

    var symbol: String {
        let n = name.lowercased()
        if n.contains("airpods max") { return "airpodsmax" }
        if n.contains("airpods pro") { return "airpodspro" }
        if n.contains("airpods") { return "airpods" }
        if n.contains("beats") { return "beats.headphones" }
        return "headphones"
    }
}

/** Touch ID / password prompt, shown in the island like the phone's Face ID square. */
enum AuthPhase: Equatable { case scanning, processing, done }

/** Camera and microphone in use: the green and orange dots. */
struct PrivacyState: Equatable {
    var camera = false
    var mic = false
    var any: Bool { camera || mic }
}

let defaultAccent = Color(red: 0.72, green: 0.61, blue: 0.96)
/** iOS timer orange. */
let timerOrange = Color(red: 1.0, green: 0.62, blue: 0.04)
/** Touch ID green, like the phone's Face ID. */
let authGreen = Color(red: 0.2, green: 0.84, blue: 0.42)

/** Everything the island shows, and what it is showing right now. */
final class IslandModel: ObservableObject {
    static let shared = IslandModel()

    @Published var geometry = NotchGeometry.fallback
    @Published var expanded = false
    @Published var tab: IslandTab = .home
    @Published private(set) var hovering = false
    @Published var nowPlaying: NowPlayingInfo?
    @Published var battery: BatteryInfo?
    @Published var chargingFlash = false
    @Published var hud: HUDInfo?
    @Published var notice: NoticeInfo?
    /** Output volume 0...1 and mute, kept current by HUDWatcher. */
    @Published var volume: Double = 0.5
    @Published var muted = false
    /** Built-in screen brightness 0...1; nil when it can't be read (desktop Macs, external screens). */
    @Published var brightness: Double?
    /** The slider being dragged ("brightness" / "volume"). */
    @Published var dragging: String?
    @Published var timer: TimerState?
    @Published var headphones: HeadphonesInfo?
    /** "Focus On" / "Focus Off" pill for a moment after it changes. */
    @Published var focusFlash: Bool?
    @Published var auth: AuthPhase?
    @Published var privacy = PrivacyState()
    /** Where the song is being dragged to (seconds), while you drag the bar. */
    @Published var seekPreview: Double?
    /** A newer Island that is downloaded and ready to install (its version). */
    @Published var updateReady: String?
    /** ☆ state for players that don't report it (Spotify), per song. */
    var likedLocal: [String: Bool] = [:]
    @Published var shelf: [URL] = [] {
        didSet { UserDefaults.standard.set(shelf.map { $0.path }, forKey: "shelfPaths") }
    }

    /** Where each control is (see Pressable); not @Published, it changes every layout. */
    var hitTargets: [HitTarget] = []
    /** The control being clicked, for its press animation. */
    @Published var pressed: String?
    private var pressWork: DispatchWorkItem?

    private var hudWork: DispatchWorkItem?
    private var noticeWork: DispatchWorkItem?
    private var chargeWork: DispatchWorkItem?
    private var hoverWork: DispatchWorkItem?
    private var leaveWork: DispatchWorkItem?
    private var timerWork: DispatchWorkItem?
    private var headphonesWork: DispatchWorkItem?
    private var focusWork: DispatchWorkItem?

    private init() {
        let paths = UserDefaults.standard.stringArray(forKey: "shelfPaths") ?? []
        shelf = paths.filter { FileManager.default.fileExists(atPath: $0) }.map { URL(fileURLWithPath: $0) }
    }

    var presentation: Presentation {
        let prefs = Prefs.shared
        if expanded { return .expanded }
        if auth != nil { return .auth }
        if hud != nil { return .hud }
        if notice != nil { return .notice }
        if headphones != nil { return .headphones }
        if focusFlash != nil { return .focus }
        if chargingFlash { return .charging }
        // Playing music wins over a timer (the timer shows in the music pill too).
        if prefs.music, nowPlaying?.playing == true { return .music }
        if timer != nil { return .timer }
        // Paused music stays in the island (with a pause sign) instead of disappearing.
        if prefs.music, nowPlaying != nil { return .music }
        if prefs.privacyDots, privacy.any { return .privacy }
        if !geometry.hasNotch && prefs.hideWhenIdle { return .hidden }
        return .idle
    }

    func size(for presentation: Presentation) -> CGSize {
        let w = geometry.notchWidth
        let h = geometry.notchHeight
        switch presentation {
        case .hidden: return CGSize(width: w * 0.7, height: 0)
        case .idle: return CGSize(width: w, height: h)
        case .privacy: return CGSize(width: w + 40, height: h)
        case .music: return CGSize(width: w + (timer != nil ? 124 : 84), height: h)
        case .timer: return CGSize(width: w + 124, height: h)
        case .headphones: return CGSize(width: max(w + 190, 390), height: h + 62)
        case .focus: return CGSize(width: w + 150, height: h)
        case .auth: return CGSize(width: max(w + 10, 160), height: h + 100)
        case .charging: return CGSize(width: w + 130, height: h)
        case .hud: return CGSize(width: w + 200, height: h)
        case .notice: return CGSize(width: max(w + 170, 390), height: h + 66)
        case .expanded: return CGSize(width: 600, height: h + 150)
        }
    }

    var currentSize: CGSize { size(for: presentation) }

    func showHUD(_ info: HUDInfo) {
        guard Prefs.shared.hud else { return }
        hud = info
        hudWork?.cancel()
        let work = DispatchWorkItem { [weak self] in self?.hud = nil }
        hudWork = work
        DispatchQueue.main.asyncAfter(deadline: .now() + 1.6, execute: work)
    }

    func showNotice(_ info: NoticeInfo) {
        notice = info
        scheduleNoticeEnd(after: 5.5)
    }

    private func scheduleNoticeEnd(after seconds: Double) {
        noticeWork?.cancel()
        let work = DispatchWorkItem { [weak self] in
            guard let self else { return }
            // Still under the pointer: keep it until the pointer leaves.
            if self.hovering { self.scheduleNoticeEnd(after: 1.5) } else { self.notice = nil }
        }
        noticeWork = work
        DispatchQueue.main.asyncAfter(deadline: .now() + seconds, execute: work)
    }

    func openNotice() {
        guard let current = notice else { return }
        if let action = current.action {
            notice = nil
            action()
            return
        }
        if let element = current.element {
            AXUIElementPerformAction(element, kAXPressAction as CFString)
        }
        notice = nil
    }

    func press(_ target: HitTarget) {
        pressed = target.id
        target.action()
        pressWork?.cancel()
        let work = DispatchWorkItem { [weak self] in self?.pressed = nil }
        pressWork = work
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.16, execute: work)
    }

    // MARK: Timer

    func startTimer(minutes: Double) {
        let total = minutes * 60
        timer = TimerState(endsAt: Date().addingTimeInterval(total), total: total, pausedLeft: nil)
        scheduleTimerEnd()
    }

    func toggleTimerPause() {
        guard var t = timer else { return }
        if let left = t.pausedLeft {
            t.endsAt = Date().addingTimeInterval(left)
            t.pausedLeft = nil
        } else {
            t.pausedLeft = t.left(at: Date())
        }
        timer = t
        scheduleTimerEnd()
    }

    func cancelTimer() {
        timerWork?.cancel()
        timer = nil
    }

    private func scheduleTimerEnd() {
        timerWork?.cancel()
        guard let t = timer, !t.paused else { return }
        let work = DispatchWorkItem { [weak self] in self?.timerDone() }
        timerWork = work
        DispatchQueue.main.asyncAfter(deadline: .now() + t.left(at: Date()), execute: work)
    }

    private func timerDone() {
        timer = nil
        NSSound(named: "Glass")?.play()
        if Prefs.shared.haptics {
            NSHapticFeedbackManager.defaultPerformer.perform(.levelChange, performanceTime: .now)
        }
        showNotice(NoticeInfo(
            app: "Timer", title: "Timer", body: "Time's up.",
            icon: nil, accent: timerOrange, element: nil, symbol: "timer"
        ))
    }

    // MARK: Headphones, Focus, Touch ID

    func showHeadphones(_ info: HeadphonesInfo) {
        guard Prefs.shared.headphones else { return }
        let fresh = headphones?.name != info.name
        headphones = info
        guard fresh else { return }
        headphonesWork?.cancel()
        let work = DispatchWorkItem { [weak self] in self?.headphones = nil }
        headphonesWork = work
        DispatchQueue.main.asyncAfter(deadline: .now() + 4.5, execute: work)
    }

    /** Batteries arrive a moment after the connect pop-up (system_profiler is slow). */
    func updateHeadphoneBatteries(name: String, parts: [HeadphonesInfo.Part]) {
        guard var current = headphones, current.name == name else { return }
        current.parts = parts
        headphones = current
    }

    func flashFocus(_ on: Bool) {
        guard Prefs.shared.focus else { return }
        focusFlash = on
        focusWork?.cancel()
        let work = DispatchWorkItem { [weak self] in self?.focusFlash = nil }
        focusWork = work
        DispatchQueue.main.asyncAfter(deadline: .now() + 2.5, execute: work)
    }

    func flashCharging() {
        guard Prefs.shared.charging else { return }
        chargingFlash = true
        chargeWork?.cancel()
        let work = DispatchWorkItem { [weak self] in self?.chargingFlash = false }
        chargeWork = work
        DispatchQueue.main.asyncAfter(deadline: .now() + 3.5, execute: work)
    }

    /** The pointer came over the island or left it (see IslandPanel). */
    func setHovering(_ inside: Bool) {
        guard inside != hovering else { return }
        hovering = inside
        if inside {
            leaveWork?.cancel()
            let work = DispatchWorkItem { [weak self] in
                guard let self, self.hovering, Prefs.shared.hoverToOpen, !self.expanded, self.notice == nil else { return }
                self.expand()
            }
            hoverWork = work
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.18, execute: work)
        } else {
            hoverWork?.cancel()
            let work = DispatchWorkItem { [weak self] in
                guard let self, !self.hovering else { return }
                self.expanded = false
                self.tab = .home
            }
            leaveWork = work
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.6, execute: work)
        }
    }

    func expand(tab: IslandTab? = nil) {
        if let tab { self.tab = tab }
        guard !expanded else { return }
        expanded = true
        if Prefs.shared.haptics {
            NSHapticFeedbackManager.defaultPerformer.perform(.levelChange, performanceTime: .now)
        }
    }
}

extension NSImage {
    /** The most vivid colour in the image, brightened to read on black. */
    var accentColor: Color? {
        guard let cg = cgImage(forProposedRect: nil, context: nil, hints: nil) else { return nil }
        let side = 12
        var pixels = [UInt8](repeating: 0, count: side * side * 4)
        let drawn: Bool = pixels.withUnsafeMutableBytes { raw -> Bool in
            guard let ctx = CGContext(
                data: raw.baseAddress, width: side, height: side, bitsPerComponent: 8, bytesPerRow: side * 4,
                space: CGColorSpaceCreateDeviceRGB(), bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
            ) else { return false }
            ctx.draw(cg, in: CGRect(x: 0, y: 0, width: side, height: side))
            return true
        }
        guard drawn else { return nil }
        var red = 0.0, green = 0.0, blue = 0.0, total = 0.0
        for i in 0..<(side * side) {
            let r = Double(pixels[i * 4]) / 255
            let g = Double(pixels[i * 4 + 1]) / 255
            let b = Double(pixels[i * 4 + 2]) / 255
            let a = Double(pixels[i * 4 + 3]) / 255
            guard a > 0.5 else { continue }
            let hi = max(r, g, b)
            let lo = min(r, g, b)
            guard hi > 0.15 else { continue }
            let saturation = (hi - lo) / hi
            let weight = saturation * saturation * hi
            red += r * weight
            green += g * weight
            blue += b * weight
            total += weight
        }
        guard total > 0.05 else { return nil }
        let color = NSColor(srgbRed: red / total, green: green / total, blue: blue / total, alpha: 1)
        var hue: CGFloat = 0, sat: CGFloat = 0, bri: CGFloat = 0, alpha: CGFloat = 0
        color.getHue(&hue, saturation: &sat, brightness: &bri, alpha: &alpha)
        return Color(hue: Double(hue), saturation: Double(max(sat, 0.45)), brightness: Double(max(bri, 0.85)))
    }
}

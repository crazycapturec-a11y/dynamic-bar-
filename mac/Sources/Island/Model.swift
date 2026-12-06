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

    static func == (a: NoticeInfo, b: NoticeInfo) -> Bool { a.id == b.id }
}

enum Presentation: Hashable { case hidden, idle, music, charging, hud, notice, expanded }

enum IslandTab: Hashable { case home, shelf }

let defaultAccent = Color(red: 0.72, green: 0.61, blue: 0.96)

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

    private init() {
        let paths = UserDefaults.standard.stringArray(forKey: "shelfPaths") ?? []
        shelf = paths.filter { FileManager.default.fileExists(atPath: $0) }.map { URL(fileURLWithPath: $0) }
    }

    var presentation: Presentation {
        let prefs = Prefs.shared
        if expanded { return .expanded }
        if hud != nil { return .hud }
        if notice != nil { return .notice }
        if chargingFlash { return .charging }
        // Paused music stays in the island (with a pause sign) instead of disappearing.
        if prefs.music, nowPlaying != nil { return .music }
        if !geometry.hasNotch && prefs.hideWhenIdle { return .hidden }
        return .idle
    }

    func size(for presentation: Presentation) -> CGSize {
        let w = geometry.notchWidth
        let h = geometry.notchHeight
        switch presentation {
        case .hidden: return CGSize(width: w * 0.7, height: 0)
        case .idle: return CGSize(width: w, height: h)
        case .music: return CGSize(width: w + 84, height: h)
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

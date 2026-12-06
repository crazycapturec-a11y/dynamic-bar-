import SwiftUI

enum MotionStyle: Int, CaseIterable, Identifiable {
    case smooth, ios, bouncy
    var id: Int { rawValue }
    var label: String {
        switch self {
        case .smooth: return "Smooth"
        case .ios: return "iOS"
        case .bouncy: return "Bouncy"
        }
    }
}

enum MotionSpeed: Int, CaseIterable, Identifiable {
    case slow, normal, fast
    var id: Int { rawValue }
    var label: String {
        switch self {
        case .slow: return "Slow"
        case .normal: return "Normal"
        case .fast: return "Fast"
        }
    }
    var factor: Double {
        switch self {
        case .slow: return 0.6
        case .normal: return 1
        case .fast: return 1.6
        }
    }
}

enum Outline: Int, CaseIterable, Identifiable {
    case glow, glass
    var id: Int { rawValue }
    var label: String { self == .glow ? "Glow" : "Glass" }
}

/** The open island: see-through Liquid Glass (iOS 27) or solid black. */
enum IslandLook: Int, CaseIterable, Identifiable {
    case glass, black
    var id: Int { rawValue }
    var label: String { self == .glass ? "Glass" : "Black" }
}

/** Settings, saved in UserDefaults; every change applies straight away. */
final class Prefs: ObservableObject {
    static let shared = Prefs()
    private let defaults = UserDefaults.standard

    @Published var music: Bool { didSet { defaults.set(music, forKey: "music") } }
    @Published var charging: Bool { didSet { defaults.set(charging, forKey: "charging") } }
    @Published var hud: Bool { didSet { defaults.set(hud, forKey: "hud") } }
    @Published var shelf: Bool { didSet { defaults.set(shelf, forKey: "shelf") } }
    @Published var notifications: Bool { didSet { defaults.set(notifications, forKey: "notifications") } }
    @Published var hoverToOpen: Bool { didSet { defaults.set(hoverToOpen, forKey: "hoverToOpen2") } }
    @Published var hideWhenIdle: Bool { didSet { defaults.set(hideWhenIdle, forKey: "hideWhenIdle") } }
    @Published var haptics: Bool { didSet { defaults.set(haptics, forKey: "haptics") } }
    @Published var motionBlur: Bool { didSet { defaults.set(motionBlur, forKey: "motionBlur") } }
    @Published var motionStyle: MotionStyle { didSet { defaults.set(motionStyle.rawValue, forKey: "motionStyle") } }
    @Published var motionSpeed: MotionSpeed { didSet { defaults.set(motionSpeed.rawValue, forKey: "motionSpeed") } }
    @Published var outline: Outline { didSet { defaults.set(outline.rawValue, forKey: "outline") } }
    @Published var backgroundKind: BackgroundKind { didSet { defaults.set(backgroundKind.rawValue, forKey: "backgroundKind") } }
    @Published var backgroundPath: String { didSet { defaults.set(backgroundPath, forKey: "backgroundPath") } }
    @Published var backgroundDim: Double { didSet { defaults.set(backgroundDim, forKey: "backgroundDim") } }
    @Published var backgroundWhen: BackgroundWhen { didSet { defaults.set(backgroundWhen.rawValue, forKey: "backgroundWhen") } }
    @Published var islandLook: IslandLook { didSet { defaults.set(islandLook.rawValue, forKey: "islandLook") } }
    @Published var headphones: Bool { didSet { defaults.set(headphones, forKey: "headphones") } }
    @Published var privacyDots: Bool { didSet { defaults.set(privacyDots, forKey: "privacyDots") } }
    @Published var focus: Bool { didSet { defaults.set(focus, forKey: "focus") } }
    @Published var touchID: Bool { didSet { defaults.set(touchID, forKey: "touchID") } }
    @Published var autoUpdate: Bool { didSet { defaults.set(autoUpdate, forKey: "autoUpdate") } }
    /** Liquid Glass: 0 = Ultra-Clear … 1 = Fully Tinted. */
    @Published var glassTint: Double { didSet { defaults.set(glassTint, forKey: "glassTint") } }

    private init() {
        defaults.register(defaults: [
            "music": true, "charging": true, "hud": true, "shelf": true,
            "notifications": true, "hoverToOpen2": false, "hideWhenIdle": true, "haptics": true,
            "motionBlur": true, "motionStyle": MotionStyle.ios.rawValue,
            "motionSpeed": MotionSpeed.normal.rawValue, "outline": Outline.glass.rawValue,
            "backgroundKind": BackgroundKind.off.rawValue, "backgroundPath": "", "backgroundDim": 0.4,
            "backgroundWhen": BackgroundWhen.open.rawValue,
            "islandLook": IslandLook.glass.rawValue, "headphones": true, "privacyDots": true,
            "focus": true, "touchID": true, "autoUpdate": true, "glassTint": 0.35,
        ])
        music = defaults.bool(forKey: "music")
        charging = defaults.bool(forKey: "charging")
        hud = defaults.bool(forKey: "hud")
        shelf = defaults.bool(forKey: "shelf")
        notifications = defaults.bool(forKey: "notifications")
        // Opening is click-only by default (v1.2); a new key so 1.0/1.1 settings don't carry over.
        hoverToOpen = defaults.bool(forKey: "hoverToOpen2")
        hideWhenIdle = defaults.bool(forKey: "hideWhenIdle")
        haptics = defaults.bool(forKey: "haptics")
        motionBlur = defaults.bool(forKey: "motionBlur")
        motionStyle = MotionStyle(rawValue: defaults.integer(forKey: "motionStyle")) ?? .ios
        motionSpeed = MotionSpeed(rawValue: defaults.integer(forKey: "motionSpeed")) ?? .normal
        outline = Outline(rawValue: defaults.integer(forKey: "outline")) ?? .glass
        backgroundKind = BackgroundKind(rawValue: defaults.integer(forKey: "backgroundKind")) ?? .off
        backgroundPath = defaults.string(forKey: "backgroundPath") ?? ""
        backgroundDim = defaults.double(forKey: "backgroundDim")
        backgroundWhen = BackgroundWhen(rawValue: defaults.integer(forKey: "backgroundWhen")) ?? .open
        islandLook = IslandLook(rawValue: defaults.integer(forKey: "islandLook")) ?? .glass
        headphones = defaults.bool(forKey: "headphones")
        privacyDots = defaults.bool(forKey: "privacyDots")
        focus = defaults.bool(forKey: "focus")
        touchID = defaults.bool(forKey: "touchID")
        autoUpdate = defaults.bool(forKey: "autoUpdate")
        glassTint = defaults.double(forKey: "glassTint")
    }

    /** The island's spring, from Settings → Animations. */
    var spring: Animation {
        let f = motionSpeed.factor
        switch motionStyle {
        case .smooth: return .spring(response: 0.42 / f, dampingFraction: 1.0)
        case .ios: return .spring(response: 0.42 / f, dampingFraction: 0.76)
        case .bouncy: return .spring(response: 0.5 / f, dampingFraction: 0.56)
        }
    }
}

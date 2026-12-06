import SwiftUI
import UniformTypeIdentifiers

/** Notch outline: flat top that flares into the screen edge, rounded bottom corners. */
struct NotchShape: Shape {
    var topRadius: CGFloat
    var bottomRadius: CGFloat

    var animatableData: AnimatablePair<CGFloat, CGFloat> {
        get { AnimatablePair(topRadius, bottomRadius) }
        set {
            topRadius = newValue.first
            bottomRadius = newValue.second
        }
    }

    func path(in rect: CGRect) -> Path {
        var path = Path()
        let t = max(0, min(topRadius, rect.height / 2, rect.width / 4))
        let b = max(0, min(bottomRadius, rect.height - t, (rect.width - 2 * t) / 2))
        path.move(to: CGPoint(x: rect.minX, y: rect.minY))
        path.addQuadCurve(to: CGPoint(x: rect.minX + t, y: rect.minY + t), control: CGPoint(x: rect.minX + t, y: rect.minY))
        path.addLine(to: CGPoint(x: rect.minX + t, y: rect.maxY - b))
        path.addQuadCurve(to: CGPoint(x: rect.minX + t + b, y: rect.maxY), control: CGPoint(x: rect.minX + t, y: rect.maxY))
        path.addLine(to: CGPoint(x: rect.maxX - t - b, y: rect.maxY))
        path.addQuadCurve(to: CGPoint(x: rect.maxX - t, y: rect.maxY - b), control: CGPoint(x: rect.maxX - t, y: rect.maxY))
        path.addLine(to: CGPoint(x: rect.maxX - t, y: rect.minY + t))
        path.addQuadCurve(to: CGPoint(x: rect.maxX, y: rect.minY), control: CGPoint(x: rect.maxX - t, y: rect.minY))
        path.closeSubpath()
        return path
    }
}

/** iOS motion blur: content is soft while it moves in or out and sharp once it lands. */
struct IslandBlur: ViewModifier {
    var radius: CGFloat
    var opacity: Double
    var scale: CGFloat

    func body(content: Content) -> some View {
        content
            .blur(radius: radius)
            .opacity(opacity)
            .scaleEffect(scale, anchor: .top)
    }
}

extension AnyTransition {
    static func islandBlur(_ blur: Bool) -> AnyTransition {
        .modifier(
            active: IslandBlur(radius: blur ? 12 : 0, opacity: 0, scale: 0.92),
            identity: IslandBlur(radius: 0, opacity: 1, scale: 1)
        )
    }
}

struct IslandRoot: View {
    static let space = "island"
    @ObservedObject private var model = IslandModel.shared
    @ObservedObject private var prefs = Prefs.shared

    var body: some View {
        let presentation = model.presentation
        let size = model.size(for: presentation)
        VStack(spacing: 0) {
            IslandBody(presentation: presentation)
                .frame(width: size.width, height: size.height)
            Spacer(minLength: 0)
        }
        .frame(width: IslandPanel.size.width, height: IslandPanel.size.height, alignment: .top)
        .coordinateSpace(name: Self.space)
        .onPreferenceChange(HitTargetsKey.self) { targets in
            IslandModel.shared.hitTargets = targets
        }
        .animation(prefs.spring, value: presentation)
        .animation(prefs.spring, value: model.tab)
    }
}

struct IslandBody: View {
    let presentation: Presentation
    @ObservedObject private var model = IslandModel.shared
    @ObservedObject private var prefs = Prefs.shared
    @State private var dropTargeted = false

    private var large: Bool {
        presentation == .expanded || presentation == .notice || presentation == .headphones || presentation == .auth
    }

    /** Settings → Look: the open island and cards are Liquid Glass; the small island stays black. */
    private var glassy: Bool {
        prefs.islandLook == .glass
            && (presentation == .expanded || presentation == .notice || presentation == .headphones)
    }

    /** Settings → Background: behind the open island, or behind every pill. */
    private var showsBackdrop: Bool {
        switch presentation {
        case .hidden: return false
        case .idle: return prefs.backgroundWhen == .always && !model.geometry.hasNotch
        case .expanded: return true
        default: return prefs.backgroundWhen == .always
        }
    }

    var body: some View {
        let shape = NotchShape(topRadius: large ? 10 : 6, bottomRadius: large ? 28 : 12)
        ZStack(alignment: .top) {
            shape.fill(Color.black).opacity(glassy ? 0 : 1)
            if glassy {
                LiquidGlass()
                    .transition(.opacity)
            }
            if showsBackdrop {
                IslandBackdrop()
                    .transition(.opacity)
            }
            content
                .id(presentation)
                .transition(.islandBlur(prefs.motionBlur))
        }
        .clipShape(shape)
        .overlay(glassy && presentation != .notice ? AnyView(GlassEdge(shape: shape)) : AnyView(EmptyView()))
        .overlay(outline(shape))
        .shadow(color: Color.black.opacity(large ? 0.45 : 0), radius: 16, x: 0, y: 6)
        .contentShape(shape)
        .onDrop(of: [UTType.fileURL], isTargeted: $dropTargeted) { providers in
            Shelf.accept(providers)
        }
        .onChange(of: dropTargeted) { targeted in
            if targeted { model.expand(tab: .shelf) }
        }
    }

    @ViewBuilder private var content: some View {
        switch presentation {
        case .hidden, .idle:
            Color.clear
        case .privacy:
            PrivacyCompact()
        case .music:
            MusicCompact()
        case .timer:
            TimerCompact()
        case .headphones:
            HeadphonesView()
        case .focus:
            FocusCompact()
        case .auth:
            AuthView()
        case .charging:
            ChargingCompact()
        case .hud:
            HUDCompact()
        case .notice:
            NoticeView()
        case .expanded:
            ExpandedView()
        }
    }

    @ViewBuilder private func outline(_ shape: NotchShape) -> some View {
        if presentation == .notice, let notice = model.notice {
            if prefs.outline == .glow {
                shape
                    .stroke(notice.accent, lineWidth: 1.6)
                    .shadow(color: notice.accent.opacity(0.9), radius: 6)
                    .shadow(color: notice.accent.opacity(0.5), radius: 14)
            } else {
                shape.stroke(
                    LinearGradient(
                        colors: [Color.white.opacity(0.7), Color(red: 0.79, green: 0.72, blue: 1).opacity(0.38), Color.white.opacity(0.22)],
                        startPoint: .top,
                        endPoint: .bottom
                    ),
                    lineWidth: 1.4
                )
            }
        }
    }

}

/** Left and right of the camera: the parts of a compact island you can see. */
struct Wings<Left: View, Right: View>: View {
    private let left: Left
    private let right: Right
    @ObservedObject private var model = IslandModel.shared

    init(@ViewBuilder left: () -> Left, @ViewBuilder right: () -> Right) {
        self.left = left()
        self.right = right()
    }

    var body: some View {
        HStack(spacing: 0) {
            left
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.leading, 14)
            Color.clear.frame(width: max(0, model.geometry.notchWidth - 12))
            right
                .frame(maxWidth: .infinity, alignment: .trailing)
                .padding(.trailing, 14)
        }
        .frame(height: model.geometry.notchHeight)
    }
}

struct Artwork: View {
    var image: NSImage?
    var size: CGFloat
    var corner: CGFloat
    /** The player's icon, used when the song has no artwork. */
    var appIcon: NSImage? = nil

    var body: some View {
        Group {
            if let image {
                Image(nsImage: image).resizable().aspectRatio(contentMode: .fill)
            } else if let appIcon {
                ZStack {
                    LinearGradient(colors: [Color(white: 0.22), Color(white: 0.1)], startPoint: .top, endPoint: .bottom)
                    Image(nsImage: appIcon)
                        .resizable()
                        .aspectRatio(contentMode: .fit)
                        .padding(size * 0.14)
                }
            } else {
                ZStack {
                    LinearGradient(colors: [Color(white: 0.25), Color(white: 0.12)], startPoint: .top, endPoint: .bottom)
                    Image(systemName: "music.note")
                        .font(.system(size: size * 0.42, weight: .semibold))
                        .foregroundColor(.white.opacity(0.7))
                }
            }
        }
        .frame(width: size, height: size)
        .clipShape(RoundedRectangle(cornerRadius: corner, style: .continuous))
    }
}

/** The dancing bars next to the camera while music plays. */
struct Bars: View {
    var color: Color
    var playing: Bool

    var body: some View {
        TimelineView(.animation(minimumInterval: 1.0 / 30.0, paused: !playing)) { context in
            let t = context.date.timeIntervalSinceReferenceDate
            HStack(alignment: .center, spacing: 2) {
                ForEach(0..<4, id: \.self) { i in
                    Capsule()
                        .fill(color)
                        .frame(width: 3, height: barHeight(t: t, index: i))
                }
            }
            .frame(height: 16)
        }
    }

    private func barHeight(t: Double, index: Int) -> CGFloat {
        guard playing else { return 3 }
        let speed = 5.0 + Double(index) * 1.1
        let wave = abs(sin(t * speed + Double(index) * 1.3))
        return CGFloat(4 + 11 * wave)
    }
}

struct MusicCompact: View {
    @ObservedObject private var model = IslandModel.shared

    var body: some View {
        let track = model.nowPlaying
        Wings {
            Artwork(image: track?.artwork, size: 20, corner: 5, appIcon: track?.appIcon)
        } right: {
            HStack(spacing: 5) {
                if let timer = model.timer {
                    TimelineView(.periodic(from: Date(), by: 1)) { context in
                        Text(TimerState.clock(timer.left(at: context.date)))
                            .font(.system(size: 11, weight: .semibold).monospacedDigit())
                            .foregroundColor(timerOrange)
                    }
                }
                if track?.playing ?? false {
                    Bars(color: track?.accent ?? defaultAccent, playing: true)
                } else {
                    Image(systemName: "pause.fill")
                        .font(.system(size: 11, weight: .bold))
                        .foregroundColor((track?.accent ?? defaultAccent).opacity(0.85))
                }
                PrivacyDots()
            }
        }
    }
}

struct ChargingCompact: View {
    @ObservedObject private var model = IslandModel.shared

    var body: some View {
        let level = model.battery?.level ?? 0
        Wings {
            HStack(spacing: 4) {
                Image(systemName: "bolt.fill").foregroundColor(.green)
                Text("Charging").foregroundColor(.white.opacity(0.85))
            }
            .font(.system(size: 12, weight: .semibold))
        } right: {
            HStack(spacing: 5) {
                Text("\(level)%").foregroundColor(.green)
                BatteryGlyph(level: level, color: .green)
            }
            .font(.system(size: 12, weight: .semibold))
        }
    }
}

struct BatteryGlyph: View {
    var level: Int
    var color: Color

    var body: some View {
        HStack(spacing: 1) {
            ZStack(alignment: .leading) {
                RoundedRectangle(cornerRadius: 3.5).stroke(Color.white.opacity(0.45), lineWidth: 1)
                RoundedRectangle(cornerRadius: 2)
                    .fill(color)
                    .frame(width: max(2, 20 * CGFloat(level) / 100))
                    .padding(2)
            }
            .frame(width: 26, height: 12)
            RoundedRectangle(cornerRadius: 1).fill(Color.white.opacity(0.45)).frame(width: 2, height: 4)
        }
    }
}

struct HUDCompact: View {
    @ObservedObject private var model = IslandModel.shared

    var body: some View {
        let hud = model.hud ?? HUDInfo(kind: .volume, value: 0, muted: false)
        Wings {
            Image(systemName: symbol(hud))
                .font(.system(size: 13, weight: .semibold))
                .foregroundColor(.white)
        } right: {
            ZStack(alignment: .leading) {
                Capsule().fill(Color.white.opacity(0.2))
                Capsule()
                    .fill(Color.white)
                    .frame(width: 80 * CGFloat(hud.muted ? 0 : min(max(hud.value, 0), 1)))
            }
            .frame(width: 80, height: 6)
            .animation(.easeOut(duration: 0.12), value: hud.value)
        }
    }

    private func symbol(_ hud: HUDInfo) -> String {
        switch hud.kind {
        case .brightness: return hud.value < 0.4 ? "sun.min.fill" : "sun.max.fill"
        case .volume:
            if hud.muted || hud.value <= 0.001 { return "speaker.slash.fill" }
            if hud.value < 0.34 { return "speaker.wave.1.fill" }
            if hud.value < 0.67 { return "speaker.wave.2.fill" }
            return "speaker.wave.3.fill"
        }
    }
}

struct NoticeView: View {
    @ObservedObject private var model = IslandModel.shared

    var body: some View {
        let notice = model.notice
        VStack(spacing: 0) {
            Color.clear.frame(height: model.geometry.notchHeight)
            HStack(spacing: 12) {
                NoticeIcon(icon: notice?.icon, accent: notice?.accent ?? defaultAccent, letter: notice?.title.first, symbol: notice?.symbol)
                VStack(alignment: .leading, spacing: 2) {
                    HStack {
                        Text(notice?.title ?? "")
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundColor(.white)
                            .lineLimit(1)
                        Spacer(minLength: 4)
                        Text(notice?.app.isEmpty == false ? (notice?.app ?? "") : "now")
                            .font(.system(size: 11))
                            .foregroundColor(.white.opacity(0.5))
                            .lineLimit(1)
                    }
                    Text(notice?.body ?? "")
                        .font(.system(size: 12))
                        .foregroundColor(.white.opacity(0.75))
                        .lineLimit(2)
                }
            }
            .padding(.horizontal, 20)
            .padding(.vertical, 10)
            .modifier(StaggerIn(index: 0))
        }
    }
}

struct NoticeIcon: View {
    var icon: NSImage?
    var accent: Color
    var letter: Character?
    var symbol: String? = nil

    var body: some View {
        if let icon {
            Image(nsImage: icon).resizable().frame(width: 38, height: 38)
        } else {
            ZStack {
                Circle().fill(accent)
                if let symbol {
                    Image(systemName: symbol)
                        .font(.system(size: 16, weight: .bold))
                        .foregroundColor(.white)
                } else {
                    Text(letter.map { String($0).uppercased() } ?? "•")
                        .font(.system(size: 16, weight: .semibold))
                        .foregroundColor(.white)
                }
            }
            .frame(width: 36, height: 36)
        }
    }
}

/** iOS card content: each part rises a few points and sharpens, one after another. */
struct StaggerIn: ViewModifier {
    var index: Int
    @State private var shown = false
    @ObservedObject private var prefs = Prefs.shared

    func body(content: Content) -> some View {
        content
            .opacity(shown ? 1 : 0)
            .blur(radius: shown || !prefs.motionBlur ? 0 : 6)
            .offset(y: shown ? 0 : 8)
            .onAppear {
                withAnimation(prefs.spring.delay(0.08 + 0.06 * Double(index))) { shown = true }
            }
    }
}

struct ExpandedView: View {
    @ObservedObject private var model = IslandModel.shared
    @ObservedObject private var prefs = Prefs.shared

    var body: some View {
        VStack(spacing: 0) {
            Wings {
                HStack(spacing: 6) {
                    TabButton(symbol: "house.fill", selected: model.tab == .home) { model.tab = .home }
                    TabButton(symbol: "timer", selected: model.tab == .timer) { model.tab = .timer }
                    if prefs.shelf {
                        TabButton(symbol: "tray.fill", selected: model.tab == .shelf) { model.tab = .shelf }
                    }
                }
            } right: {
                HStack(spacing: 8) {
                    if let version = model.updateReady {
                        HStack(spacing: 4) {
                            Image(systemName: "arrow.down.circle.fill")
                            Text("Install \(version)")
                        }
                        .font(.system(size: 10, weight: .semibold))
                        .foregroundColor(.black)
                        .padding(.horizontal, 8)
                        .frame(height: 18)
                        .background(Capsule().fill(authGreen))
                        .pressable("installUpdate") { Updater.shared.install() }
                    }
                    if let battery = model.battery {
                        HStack(spacing: 5) {
                        Text("\(battery.level)%")
                            .font(.system(size: 11, weight: .semibold))
                            .foregroundColor(battery.pluggedIn ? .green : .white.opacity(0.8))
                            BatteryGlyph(level: battery.level, color: battery.pluggedIn ? .green : (battery.level <= 20 ? .red : .white))
                        }
                    }
                    Image(systemName: "gearshape.fill")
                        .font(.system(size: 11, weight: .semibold))
                        .foregroundColor(.white.opacity(0.6))
                        .frame(width: 22, height: 20)
                        .contentShape(Rectangle())
                        .pressable("settings") {
                            (NSApp.delegate as? AppDelegate)?.openSettings()
                        }
                }
            }
            Group {
                if model.tab == .shelf && prefs.shelf {
                    ShelfView()
                } else if model.tab == .timer {
                    TimerPanel()
                } else {
                    HomeView()
                }
            }
            .padding(.horizontal, 22)
            .padding(.top, 8)
            .padding(.bottom, 16)
            .frame(maxHeight: .infinity)
        }
    }
}

struct TabButton: View {
    var symbol: String
    var selected: Bool
    var action: () -> Void

    var body: some View {
        Image(systemName: symbol)
            .font(.system(size: 11, weight: .semibold))
            .foregroundColor(selected ? .white : .white.opacity(0.45))
            .frame(width: 26, height: 20)
            .background(Capsule().fill(Color.white.opacity(selected ? 0.16 : 0)))
            .pressable("tab." + symbol, action: action)
    }
}

struct HomeView: View {
    @ObservedObject private var model = IslandModel.shared
    @ObservedObject private var prefs = Prefs.shared

    var body: some View {
        HStack(alignment: .center, spacing: 18) {
            MusicPanel()
                .modifier(StaggerIn(index: 0))
            Rectangle().fill(Color.white.opacity(0.1)).frame(width: 1, height: 84)
            LevelsPanel()
                .frame(width: 160)
                .modifier(StaggerIn(index: 1))
        }
    }
}

struct MusicPanel: View {
    @ObservedObject private var model = IslandModel.shared

    var body: some View {
        if let track = model.nowPlaying {
            HStack(spacing: 14) {
                Artwork(image: track.artwork, size: 78, corner: 14, appIcon: track.appIcon)
                VStack(alignment: .leading, spacing: 4) {
                    HStack {
                        VStack(alignment: .leading, spacing: 1) {
                            Text(track.title)
                                .font(.system(size: 14, weight: .semibold))
                                .foregroundColor(.white)
                                .lineLimit(1)
                            Text(track.artist)
                                .font(.system(size: 12))
                                .foregroundColor(.white.opacity(0.6))
                                .lineLimit(1)
                        }
                        Spacer(minLength: 6)
                        Bars(color: track.accent, playing: track.playing)
                    }
                    TrackProgress(track: track)
                    HStack(spacing: 0) {
                        if track.canLike {
                            ControlButton(symbol: track.liked == true ? "star.fill" : "star", size: 13, id: "like",
                                          color: track.liked == true ? track.accent : .white.opacity(0.75)) {
                                NowPlaying.shared.toggleLike()
                            }
                        } else {
                            Color.clear.frame(width: 30, height: 26)
                        }
                        Spacer(minLength: 4)
                        HStack(spacing: 22) {
                            ControlButton(symbol: "backward.fill", size: 15) { NowPlaying.shared.command(.previous) }
                            ControlButton(symbol: track.playing ? "pause.fill" : "play.fill", size: 21, id: "playPause") { NowPlaying.shared.command(.playPause) }
                            ControlButton(symbol: "forward.fill", size: 15) { NowPlaying.shared.command(.next) }
                        }
                        Spacer(minLength: 4)
                        ControlButton(symbol: "airplayaudio", size: 13, id: "airplay", color: .white.opacity(0.75)) {
                            AudioOutputs.showPicker()
                        }
                    }
                    .frame(maxWidth: .infinity)
                }
            }
        } else {
            HStack(spacing: 14) {
                Artwork(image: nil, size: 78, corner: 14)
                VStack(alignment: .leading, spacing: 3) {
                    Text("Not Playing")
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundColor(.white)
                    Text("Play something in Spotify, Music or your browser.")
                        .font(.system(size: 12))
                        .foregroundColor(.white.opacity(0.55))
                        .lineLimit(2)
                }
                Spacer(minLength: 0)
            }
        }
    }
}

/** Song position with both times; press and drag along the bar to skip. */
struct TrackProgress: View {
    var track: NowPlayingInfo
    @ObservedObject private var model = IslandModel.shared

    var body: some View {
        let dragging = model.dragging == "seek"
        TimelineView(.periodic(from: Date(), by: 0.5)) { context in
            let position = model.seekPreview ?? track.position(at: context.date)
            let fraction = track.duration > 0 ? min(1, position / track.duration) : 0
            VStack(spacing: 3) {
                GeometryReader { geo in
                    ZStack(alignment: .leading) {
                        Capsule().fill(Color.white.opacity(0.2))
                        Capsule().fill(Color.white).frame(width: max(dragging ? 8 : 0, geo.size.width * CGFloat(fraction)))
                    }
                    .frame(height: dragging ? 8 : 4)
                    .frame(maxHeight: .infinity)
                    .background(
                        Color.clear.preference(
                            key: HitTargetsKey.self,
                            value: track.duration > 0
                                ? [HitTarget(id: "slider.seek", rect: geo.frame(in: .named(IslandRoot.space)).insetBy(dx: 0, dy: -4), action: {}, onValue: { f in
                                    IslandModel.shared.seekPreview = f * track.duration
                                })]
                                : []
                        )
                    )
                }
                .frame(height: 10)
                .animation(.spring(response: 0.25, dampingFraction: 0.7), value: dragging)
                HStack {
                    Text(Self.clock(position))
                    Spacer()
                    Text("-" + Self.clock(max(0, track.duration - position)))
                }
                .font(.system(size: 9, weight: .medium).monospacedDigit())
                .foregroundColor(.white.opacity(0.5))
            }
        }
    }

    static func clock(_ seconds: Double) -> String {
        let total = Int(seconds.rounded(.down))
        return String(format: "%d:%02d", total / 60, total % 60)
    }
}

struct ControlButton: View {
    var symbol: String
    var size: CGFloat
    /** Stays the same when the symbol changes (play ↔ pause). */
    var id: String? = nil
    var color: Color = .white
    var action: () -> Void

    var body: some View {
        Image(systemName: symbol)
            .font(.system(size: size, weight: .semibold))
            .foregroundColor(color)
            .frame(width: 30, height: 26)
            .contentShape(Rectangle())
            .pressable(id ?? symbol, action: action)
    }
}

/**
 * The island is a floating window that never becomes the active app, and on
 * some macOS versions (12 especially) SwiftUI buttons there ignore clicks. So
 * every control reports where it is, and IslandPanel runs the one you click.
 */
struct HitTarget: Equatable {
    let id: String
    let rect: CGRect
    let action: () -> Void
    /** Sliders: called with 0...1 as you press and drag along the bar. */
    var onValue: ((Double) -> Void)? = nil

    static func == (a: HitTarget, b: HitTarget) -> Bool { a.id == b.id && a.rect == b.rect }
}

struct HitTargetsKey: PreferenceKey {
    static var defaultValue: [HitTarget] = []
    static func reduce(value: inout [HitTarget], nextValue: () -> [HitTarget]) {
        value.append(contentsOf: nextValue())
    }
}

/** Shrinks briefly when its HitTarget is clicked. */
struct Pressable: ViewModifier {
    let id: String
    let action: () -> Void
    @ObservedObject private var model = IslandModel.shared

    func body(content: Content) -> some View {
        let down = model.pressed == id
        content
            .scaleEffect(down ? 0.8 : 1)
            .opacity(down ? 0.65 : 1)
            .animation(.spring(response: 0.25, dampingFraction: 0.6), value: down)
            .background(
                GeometryReader { geo in
                    Color.clear.preference(
                        key: HitTargetsKey.self,
                        value: [HitTarget(id: id, rect: geo.frame(in: .named(IslandRoot.space)), action: action)]
                    )
                }
            )
    }
}

extension View {
    func pressable(_ id: String, action: @escaping () -> Void) -> some View {
        modifier(Pressable(id: id, action: action))
    }
}

/** Brightness and volume, right in the open island. Drag or click along a bar to set it. */
struct LevelsPanel: View {
    @ObservedObject private var model = IslandModel.shared

    var body: some View {
        VStack(alignment: .leading, spacing: 18) {
            LevelSlider(
                id: "brightness",
                symbol: (model.brightness ?? 1) < 0.4 ? "sun.min.fill" : "sun.max.fill",
                value: model.brightness ?? 0,
                enabled: model.brightness != nil,
                onIcon: nil
            ) { HUDWatcher.shared.setBrightness($0) }
            LevelSlider(
                id: "volume",
                symbol: Self.speaker(model.muted ? 0 : model.volume),
                value: model.muted ? 0 : model.volume,
                enabled: true,
                onIcon: { HUDWatcher.shared.toggleMute() }
            ) { HUDWatcher.shared.setVolume($0) }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    static func speaker(_ value: Double) -> String {
        if value <= 0.001 { return "speaker.slash.fill" }
        if value < 0.34 { return "speaker.wave.1.fill" }
        if value < 0.67 { return "speaker.wave.2.fill" }
        return "speaker.wave.3.fill"
    }
}

struct LevelSlider: View {
    let id: String
    let symbol: String
    let value: Double
    let enabled: Bool
    let onIcon: (() -> Void)?
    let onChange: (Double) -> Void
    @ObservedObject private var model = IslandModel.shared

    var body: some View {
        let active = model.dragging == id
        HStack(spacing: 10) {
            icon
            GeometryReader { geo in
                ZStack(alignment: .leading) {
                    Capsule().fill(Color.white.opacity(0.18))
                    Capsule()
                        .fill(Color.white)
                        .frame(width: max(active ? 10 : 7, geo.size.width * CGFloat(min(max(value, 0), 1))))
                }
                .frame(height: active ? 10 : 7)
                .frame(maxHeight: .infinity)
                .background(
                    Color.clear.preference(
                        key: HitTargetsKey.self,
                        value: enabled
                            ? [HitTarget(id: "slider." + id, rect: geo.frame(in: .named(IslandRoot.space)), action: {}, onValue: onChange)]
                            : []
                    )
                )
            }
            .frame(height: 22)
            .animation(.spring(response: 0.25, dampingFraction: 0.7), value: active)
        }
        .opacity(enabled ? 1 : 0.35)
        .help(enabled ? "" : "Brightness can only be set on the Mac's own screen")
    }

    @ViewBuilder private var icon: some View {
        let image = Image(systemName: symbol)
            .font(.system(size: 13, weight: .semibold))
            .foregroundColor(.white.opacity(0.85))
            .frame(width: 22, height: 22)
            .contentShape(Rectangle())
        if let onIcon {
            image.pressable("icon." + id, action: onIcon)
        } else {
            image
        }
    }
}

struct ShelfView: View {
    @ObservedObject private var model = IslandModel.shared

    var body: some View {
        HStack(spacing: 14) {
            if model.shelf.isEmpty {
                ZStack {
                    RoundedRectangle(cornerRadius: 16, style: .continuous)
                        .strokeBorder(Color.white.opacity(0.25), style: StrokeStyle(lineWidth: 1.5, dash: [6, 5]))
                    VStack(spacing: 6) {
                        Image(systemName: "tray.and.arrow.down.fill")
                            .font(.system(size: 22, weight: .semibold))
                        Text("Drop files here")
                            .font(.system(size: 12, weight: .medium))
                    }
                    .foregroundColor(.white.opacity(0.6))
                }
                .modifier(StaggerIn(index: 0))
            } else {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 10) {
                        ForEach(model.shelf, id: \.self) { url in
                            ShelfItem(url: url)
                        }
                    }
                    .padding(.vertical, 4)
                }
                VStack(spacing: 10) {
                    ControlButton(symbol: "dot.radiowaves.left.and.right", size: 15) { Shelf.airDrop(model.shelf) }
                        .help("AirDrop")
                    ControlButton(symbol: "xmark.circle.fill", size: 15) { model.shelf = [] }
                        .help("Clear shelf")
                }
            }
        }
    }
}

struct ShelfItem: View {
    /** Shelf items keep normal clicks (so you can drag them out); IslandPanel gives them a right-click menu. */
    static let prefix = "shelf:"
    var url: URL

    var body: some View {
        VStack(spacing: 4) {
            Image(nsImage: NSWorkspace.shared.icon(forFile: url.path))
                .resizable()
                .frame(width: 44, height: 44)
            Text(url.lastPathComponent)
                .font(.system(size: 10))
                .foregroundColor(.white.opacity(0.85))
                .lineLimit(2)
                .multilineTextAlignment(.center)
                .frame(width: 72)
        }
        .padding(6)
        .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(Color.white.opacity(0.06)))
        .onDrag { NSItemProvider(contentsOf: url) ?? NSItemProvider() }
        .background(
            GeometryReader { geo in
                Color.clear.preference(
                    key: HitTargetsKey.self,
                    value: [HitTarget(id: ShelfItem.prefix + url.path, rect: geo.frame(in: .named(IslandRoot.space)), action: {})]
                )
            }
        )
    }
}

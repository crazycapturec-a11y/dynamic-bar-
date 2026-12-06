import AppKit
import SwiftUI

// MARK: Liquid Glass

/** See-through frosted glass: whatever is behind the island, blurred and tinted (iOS 27 look). */
struct LiquidGlass: View {
    @ObservedObject private var prefs = Prefs.shared

    var body: some View {
        ZStack {
            VisualEffectBlur()
            // Settings → Look → Clear … Tinted.
            Color.black.opacity(0.12 + 0.6 * prefs.glassTint)
            LinearGradient(
                colors: [Color.white.opacity(0.10), Color.white.opacity(0.02), Color.white.opacity(0.05)],
                startPoint: .top, endPoint: .bottom
            )
        }
    }
}

struct VisualEffectBlur: NSViewRepresentable {
    func makeNSView(context: Context) -> NSVisualEffectView {
        let view = NSVisualEffectView()
        view.material = .hudWindow
        view.blendingMode = .behindWindow
        view.state = .active // the island never becomes the active app
        view.appearance = NSAppearance(named: .darkAqua)
        return view
    }

    func updateNSView(_ view: NSVisualEffectView, context: Context) {}
}

/** The bright specular rim of Liquid Glass: light on top, darker refraction lower down. */
struct GlassEdge: View {
    var shape: NotchShape

    var body: some View {
        ZStack {
            shape.stroke(
                LinearGradient(
                    colors: [Color.white.opacity(0.75), Color.white.opacity(0.18), Color.white.opacity(0.08), Color.white.opacity(0.45)],
                    startPoint: .topLeading, endPoint: .bottomTrailing
                ),
                lineWidth: 1.3
            )
            shape.stroke(Color.black.opacity(0.25), lineWidth: 3)
                .blur(radius: 2)
                .mask(shape.fill(LinearGradient(colors: [.clear, .black], startPoint: .top, endPoint: .bottom)))
        }
        .allowsHitTesting(false)
    }
}

// MARK: Camera and microphone dots

struct PrivacyDots: View {
    @ObservedObject private var model = IslandModel.shared
    @ObservedObject private var prefs = Prefs.shared

    var body: some View {
        if prefs.privacyDots, model.privacy.any {
            HStack(spacing: 3) {
                if model.privacy.camera {
                    Circle().fill(Color.green).frame(width: 6, height: 6)
                }
                if model.privacy.mic {
                    Circle().fill(Color.orange).frame(width: 6, height: 6)
                }
            }
            .help(model.privacy.camera ? "Camera is on" : "Microphone is on")
        }
    }
}

struct PrivacyCompact: View {
    var body: some View {
        Wings {
            EmptyView()
        } right: {
            PrivacyDots()
        }
    }
}

// MARK: Timer

struct TimerCompact: View {
    @ObservedObject private var model = IslandModel.shared

    var body: some View {
        let timer = model.timer
        Wings {
            HStack(spacing: 6) {
                TimerCircleButton(id: "timer.pause.small", symbol: timer?.paused == true ? "play.fill" : "pause.fill",
                                  tint: timerOrange, size: 20) { model.toggleTimerPause() }
                TimerCircleButton(id: "timer.cancel.small", symbol: "xmark", tint: .gray, size: 20) { model.cancelTimer() }
            }
        } right: {
            TimelineView(.periodic(from: Date(), by: 1)) { context in
                Text(TimerState.clock(timer?.left(at: context.date) ?? 0))
                    .font(.system(size: 13, weight: .semibold).monospacedDigit())
                    .foregroundColor(timerOrange)
            }
        }
    }
}

/** iPhone timer buttons: a tinted circle with the symbol in the same colour. */
struct TimerCircleButton: View {
    var id: String
    var symbol: String
    var tint: Color
    var size: CGFloat
    var action: () -> Void

    var body: some View {
        ZStack {
            Circle().fill(tint.opacity(0.28))
            Image(systemName: symbol)
                .font(.system(size: size * 0.42, weight: .bold))
                .foregroundColor(tint == .gray ? Color.white.opacity(0.85) : tint)
        }
        .frame(width: size, height: size)
        .contentShape(Circle())
        .pressable(id, action: action)
    }
}

/** The timer tab in the open island: presets, or the running countdown with ⏸ and ✕. */
struct TimerPanel: View {
    @ObservedObject private var model = IslandModel.shared
    private static let presets: [Double] = [1, 3, 5, 10, 15, 30, 60]

    var body: some View {
        if let timer = model.timer {
            HStack(spacing: 18) {
                TimelineView(.periodic(from: Date(), by: 0.5)) { context in
                    let left = timer.left(at: context.date)
                    HStack(spacing: 16) {
                        ZStack {
                            Circle().stroke(timerOrange.opacity(0.25), lineWidth: 6)
                            Circle()
                                .trim(from: 0, to: CGFloat(timer.total > 0 ? left / timer.total : 0))
                                .stroke(timerOrange, style: StrokeStyle(lineWidth: 6, lineCap: .round))
                                .rotationEffect(.degrees(-90))
                            Image(systemName: "timer")
                                .font(.system(size: 20, weight: .semibold))
                                .foregroundColor(timerOrange)
                        }
                        .frame(width: 70, height: 70)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(timer.paused ? "Paused" : "Timer")
                                .font(.system(size: 12, weight: .medium))
                                .foregroundColor(.white.opacity(0.6))
                            Text(TimerState.clock(left))
                                .font(.system(size: 40, weight: .light).monospacedDigit())
                                .foregroundColor(timerOrange)
                        }
                    }
                }
                Spacer(minLength: 0)
                TimerCircleButton(id: "timer.pause", symbol: timer.paused ? "play.fill" : "pause.fill",
                                  tint: timerOrange, size: 48) { model.toggleTimerPause() }
                TimerCircleButton(id: "timer.cancel", symbol: "xmark", tint: .gray, size: 48) { model.cancelTimer() }
            }
            .modifier(StaggerIn(index: 0))
        } else {
            VStack(alignment: .leading, spacing: 12) {
                Text("Timer")
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundColor(.white)
                HStack(spacing: 8) {
                    ForEach(Self.presets, id: \.self) { minutes in
                        Text(minutes >= 60 ? "1 hr" : "\(Int(minutes)) min")
                            .font(.system(size: 12, weight: .semibold))
                            .foregroundColor(timerOrange)
                            .padding(.horizontal, 10)
                            .frame(height: 30)
                            .background(Capsule().fill(timerOrange.opacity(0.2)))
                            .pressable("timer.preset.\(Int(minutes))") { model.startTimer(minutes: minutes) }
                    }
                }
                Text("The countdown stays in the island; you'll hear a sound when it ends.")
                    .font(.system(size: 11))
                    .foregroundColor(.white.opacity(0.5))
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .modifier(StaggerIn(index: 0))
        }
    }
}

// MARK: AirPods

struct HeadphonesView: View {
    @ObservedObject private var model = IslandModel.shared

    var body: some View {
        let info = model.headphones ?? HeadphonesInfo(name: "Headphones", parts: [])
        VStack(spacing: 0) {
            Color.clear.frame(height: model.geometry.notchHeight)
            HStack(spacing: 12) {
                ZStack {
                    Circle().fill(Color.white.opacity(0.12))
                    Image(systemName: info.symbol)
                        .font(.system(size: 20, weight: .medium))
                        .foregroundColor(.white)
                }
                .frame(width: 42, height: 42)
                VStack(alignment: .leading, spacing: 2) {
                    Text(info.name)
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundColor(.white)
                        .lineLimit(1)
                    Text("Connected")
                        .font(.system(size: 11))
                        .foregroundColor(.white.opacity(0.6))
                }
                Spacer(minLength: 6)
                HStack(spacing: 10) {
                    ForEach(info.parts, id: \.label) { part in
                        BatteryRing(level: part.level, label: part.label)
                    }
                }
            }
            .padding(.horizontal, 20)
            .padding(.vertical, 8)
            .modifier(StaggerIn(index: 0))
        }
    }
}

struct BatteryRing: View {
    var level: Int
    var label: String

    var body: some View {
        let color: Color = level <= 20 ? .red : .green
        VStack(spacing: 2) {
            ZStack {
                Circle().stroke(color.opacity(0.25), lineWidth: 3)
                Circle()
                    .trim(from: 0, to: CGFloat(level) / 100)
                    .stroke(color, style: StrokeStyle(lineWidth: 3, lineCap: .round))
                    .rotationEffect(.degrees(-90))
                Text("\(level)")
                    .font(.system(size: 9, weight: .bold).monospacedDigit())
                    .foregroundColor(.white)
            }
            .frame(width: 28, height: 28)
            if !label.isEmpty {
                Text(label)
                    .font(.system(size: 9, weight: .medium))
                    .foregroundColor(.white.opacity(0.6))
            }
        }
    }
}

// MARK: Focus

struct FocusCompact: View {
    @ObservedObject private var model = IslandModel.shared
    private let indigo = Color(red: 0.42, green: 0.42, blue: 1.0)

    var body: some View {
        let on = model.focusFlash ?? false
        Wings {
            HStack(spacing: 5) {
                Image(systemName: "moon.fill").foregroundColor(on ? indigo : .white.opacity(0.6))
                Text("Focus").foregroundColor(.white.opacity(0.85))
            }
            .font(.system(size: 12, weight: .semibold))
        } right: {
            Text(on ? "On" : "Off")
                .font(.system(size: 12, weight: .semibold))
                .foregroundColor(on ? indigo : .white.opacity(0.5))
        }
    }
}

// MARK: Touch ID

/** Same three steps as the phone's Face ID square: scanning → processing → unlocked. */
struct AuthView: View {
    @ObservedObject private var model = IslandModel.shared

    var body: some View {
        let phase = model.auth ?? .scanning
        VStack(spacing: 8) {
            Color.clear.frame(height: model.geometry.notchHeight)
            ZStack {
                switch phase {
                case .scanning:
                    TimelineView(.animation) { context in
                        let t = context.date.timeIntervalSinceReferenceDate
                        Image(systemName: "touchid")
                            .font(.system(size: 40, weight: .regular))
                            .foregroundColor(.white.opacity(0.55 + 0.45 * abs(sin(t * 2.4))))
                    }
                case .processing:
                    TimelineView(.animation) { context in
                        let t = context.date.timeIntervalSinceReferenceDate
                        Circle()
                            .trim(from: 0, to: 0.72)
                            .stroke(Color.white, style: StrokeStyle(lineWidth: 3.5, lineCap: .round))
                            .rotationEffect(.degrees(t * 360 * 1.4))
                            .frame(width: 38, height: 38)
                    }
                case .done:
                    ZStack {
                        Circle().fill(authGreen.opacity(0.2))
                        Image(systemName: "lock.open.fill")
                            .font(.system(size: 22, weight: .semibold))
                            .foregroundColor(authGreen)
                    }
                    .frame(width: 48, height: 48)
                    .transition(.scale.combined(with: .opacity))
                }
            }
            .frame(height: 50)
            .animation(.spring(response: 0.35, dampingFraction: 0.6), value: phase)
            Text(phase == .scanning ? "Touch ID" : (phase == .processing ? "Checking…" : "Unlocked"))
                .font(.system(size: 12, weight: .semibold))
                .foregroundColor(phase == .done ? authGreen : .white.opacity(0.8))
        }
    }
}

import Combine
import SwiftUI

/** Same three tabs as the phone: General, Animations, Notifications. */
struct SettingsView: View {
    var body: some View {
        TabView {
            GeneralTab().tabItem { Label("General", systemImage: "capsule") }
            AnimationsTab().tabItem { Label("Animations", systemImage: "wand.and.stars") }
            BackgroundTab().tabItem { Label("Background", systemImage: "photo") }
            NotificationsTab().tabItem { Label("Notifications", systemImage: "bell.badge") }
        }
        .padding(20)
        .frame(width: 520, height: 560)
    }
}

struct GeneralTab: View {
    @ObservedObject private var prefs = Prefs.shared
    @ObservedObject private var model = IslandModel.shared
    @State private var updateStatus = Updater.shared.status
    private let updates = NotificationCenter.default.publisher(for: Updater.statusChanged)

    var body: some View {
        Form {
            Section {
                Picker("Open island", selection: $prefs.islandLook) {
                    ForEach(IslandLook.allCases) { Text($0.label).tag($0) }
                }
                .pickerStyle(.segmented)
                if prefs.islandLook == .glass {
                    HStack {
                        Text("Ultra-Clear").font(.caption).foregroundColor(.secondary)
                        Slider(value: $prefs.glassTint, in: 0...1)
                        Text("Fully Tinted").font(.caption).foregroundColor(.secondary)
                    }
                }
            } header: {
                Text("Look")
            } footer: {
                Text("Glass: the open island and pop-ups are see-through Liquid Glass. The small island over the camera stays black.")
                    .font(.caption)
                    .foregroundColor(.secondary)
            }
            Section {
                Toggle("Now playing (Spotify, Music, browser)", isOn: $prefs.music)
                Toggle("Charging", isOn: $prefs.charging)
                Toggle("Volume and brightness", isOn: $prefs.hud)
                Toggle("File shelf (drop files on the notch)", isOn: $prefs.shelf)
            } header: {
                Text("Live Pills")
            }
            Section {
                Toggle("AirPods pop-up with battery", isOn: $prefs.headphones)
                Toggle("Green / orange dot when the camera or mic is on", isOn: $prefs.privacyDots)
                Toggle("Focus on / off", isOn: $prefs.focus)
                Toggle("Touch ID and password prompts", isOn: $prefs.touchID)
            } header: {
                Text("Live Activities")
            } footer: {
                Text("Timer: open the island and pick the timer tab. Focus and the Touch ID Cancel button use the Accessibility permission (Notifications tab).")
                    .font(.caption)
                    .foregroundColor(.secondary)
            }
            Section {
                Toggle("Also open when the pointer is over it (otherwise click to open)", isOn: $prefs.hoverToOpen)
                Toggle("Hide when nothing is happening (no-notch screens)", isOn: $prefs.hideWhenIdle)
                Toggle("Trackpad tap when it opens", isOn: $prefs.haptics)
            } header: {
                Text("Behavior")
            }
            Section {
                Toggle("Download updates automatically", isOn: $prefs.autoUpdate)
                HStack {
                    if let version = model.updateReady {
                        Button("Install \(version) Now") { Updater.shared.install() }
                    } else {
                        Button("Check for Updates") { Updater.shared.check(manual: true) }
                    }
                    Spacer()
                    Button("Quit Island") { NSApp.terminate(nil) }
                }
                if !updateStatus.isEmpty {
                    Text(updateStatus).font(.caption).foregroundColor(.secondary)
                }
                Text("Version \(Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "?")")
                    .foregroundColor(.secondary)
            } header: {
                Text("Island")
            }
            .onReceive(updates) { _ in updateStatus = Updater.shared.status }
            Section {
                Text(model.geometry.hasNotch
                     ? "Notch found: the island lives around your camera."
                     : "No notch on this screen: the island floats at the top centre.")
                    .foregroundColor(.secondary)
            }
        }
    }
}

struct AnimationsTab: View {
    @ObservedObject private var prefs = Prefs.shared
    @State private var demoOpen = false

    var body: some View {
        Form {
            Section {
                Picker("Style", selection: $prefs.motionStyle) {
                    ForEach(MotionStyle.allCases) { Text($0.label).tag($0) }
                }
                .pickerStyle(.segmented)
                Picker("Speed", selection: $prefs.motionSpeed) {
                    ForEach(MotionSpeed.allCases) { Text($0.label).tag($0) }
                }
                .pickerStyle(.segmented)
                Toggle("Motion blur", isOn: $prefs.motionBlur)
            } header: {
                Text("Motion")
            }
            Section {
                VStack(spacing: 12) {
                    ZStack(alignment: .top) {
                        RoundedRectangle(cornerRadius: 12).fill(Color(white: 0.16))
                        NotchShape(topRadius: demoOpen ? 10 : 6, bottomRadius: demoOpen ? 24 : 10)
                            .fill(Color.black)
                            .frame(width: demoOpen ? 300 : 120, height: demoOpen ? 80 : 22)
                            .overlay(
                                Group {
                                    if demoOpen {
                                        HStack(spacing: 10) {
                                            Artwork(image: nil, size: 40, corner: 9)
                                            VStack(alignment: .leading) {
                                                Text("Preview").font(.system(size: 12, weight: .semibold)).foregroundColor(.white)
                                                Text("Island animation").font(.system(size: 11)).foregroundColor(.white.opacity(0.6))
                                            }
                                            Spacer()
                                        }
                                        .padding(.horizontal, 18)
                                        .padding(.top, 18)
                                        .transition(.islandBlur(prefs.motionBlur))
                                    }
                                },
                                alignment: .top
                            )
                            .clipped()
                    }
                    .frame(height: 110)
                    Button("Play") {
                        withAnimation(prefs.spring) { demoOpen = true }
                        DispatchQueue.main.asyncAfter(deadline: .now() + 1.4) {
                            withAnimation(prefs.spring) { demoOpen = false }
                        }
                    }
                }
            } header: {
                Text("Preview")
            }
        }
    }
}

struct NotificationsTab: View {
    @ObservedObject private var prefs = Prefs.shared
    @State private var trusted = NotificationWatcher.trusted
    private let poll = Timer.publish(every: 1, on: .main, in: .common).autoconnect()

    var body: some View {
        Form {
            Section {
                Toggle("Show notifications in the island", isOn: $prefs.notifications)
                Picker("Outline", selection: $prefs.outline) {
                    ForEach(Outline.allCases) { Text($0.label).tag($0) }
                }
                .pickerStyle(.segmented)
                Button("Show a test notification") {
                    IslandModel.shared.showNotice(NoticeInfo(
                        app: "Island", title: "Hello from Island",
                        body: "This is how your notifications will look.",
                        icon: NSApp.applicationIconImage, accent: defaultAccent, element: nil
                    ))
                }
            } header: {
                Text("Notifications")
            } footer: {
                Text("macOS doesn't let apps read other apps' notifications, so Island picks up the banners as they appear. Keep Do Not Disturb off, and set apps to \"Banners\" in System Settings → Notifications.")
                    .font(.caption)
                    .foregroundColor(.secondary)
            }
            Section {
                AccessRow(
                    title: "Accessibility",
                    detail: "Needed for notifications in the island.",
                    granted: trusted
                ) {
                    NotificationWatcher.requestAccess()
                    NotificationWatcher.openAccessibilitySettings()
                }
            } header: {
                Text("Access")
            }
        }
        .onReceive(poll) { _ in
            trusted = NotificationWatcher.trusted
        }
    }
}

struct AccessRow: View {
    var title: String
    var detail: String
    var granted: Bool
    var action: () -> Void

    var body: some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                Text(detail).font(.caption).foregroundColor(.secondary)
            }
            Spacer()
            if granted {
                Label("Allowed", systemImage: "checkmark.circle.fill").foregroundColor(.green)
            } else {
                Button("Allow…", action: action)
            }
        }
    }
}

/** A picture, GIF, video or the song's artwork behind the island's content. */
struct BackgroundTab: View {
    @ObservedObject private var prefs = Prefs.shared
    @ObservedObject private var store = BackgroundStore.shared
    @ObservedObject private var model = IslandModel.shared

    var body: some View {
        Form {
            Section {
                Picker("Background", selection: $prefs.backgroundKind) {
                    ForEach(BackgroundKind.allCases) { Text($0.label).tag($0) }
                }
                .pickerStyle(.segmented)
                if prefs.backgroundKind == .media {
                    HStack {
                        Button(store.hasMedia ? "Change…" : "Choose image or video…") { store.choose() }
                        if store.hasMedia {
                            Button("Remove") { store.clear() }
                        }
                        Spacer()
                        Text(store.isVideo ? "Video (muted, loops)" : (store.image != nil ? "Image" : "Nothing chosen"))
                            .foregroundColor(.secondary)
                    }
                }
                if prefs.backgroundKind == .artwork {
                    Text("A blurred copy of the playing song's cover fills the island.")
                        .foregroundColor(.secondary)
                }
                Picker("Show", selection: $prefs.backgroundWhen) {
                    ForEach(BackgroundWhen.allCases) { Text($0.label).tag($0) }
                }
                .pickerStyle(.segmented)
                HStack {
                    Text("Dim")
                    Slider(value: $prefs.backgroundDim, in: 0...0.85)
                    Text("\(Int(prefs.backgroundDim * 100))%")
                        .monospacedDigit()
                        .frame(width: 40, alignment: .trailing)
                }
            } header: {
                Text("Island background")
            } footer: {
                Text("Pictures, GIFs and videos (MP4, MOV) work. Videos play muted on a loop, only while the island shows them.")
                    .font(.caption)
                    .foregroundColor(.secondary)
            }
            Section {
                ZStack(alignment: .top) {
                    RoundedRectangle(cornerRadius: 12).fill(Color(white: 0.16))
                    ZStack(alignment: .top) {
                        Color.black
                        if prefs.backgroundKind != .off {
                            IslandBackdrop()
                        }
                        HStack(spacing: 10) {
                            Artwork(image: model.nowPlaying?.artwork, size: 44, corner: 10)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(model.nowPlaying?.title ?? "Song title")
                                    .font(.system(size: 12, weight: .semibold))
                                    .foregroundColor(.white)
                                    .lineLimit(1)
                                Text(model.nowPlaying?.artist ?? "Artist")
                                    .font(.system(size: 11))
                                    .foregroundColor(.white.opacity(0.65))
                                    .lineLimit(1)
                            }
                            Spacer()
                        }
                        .padding(.horizontal, 18)
                        .padding(.top, 26)
                    }
                    .frame(width: 320, height: 96)
                    .clipShape(NotchShape(topRadius: 10, bottomRadius: 24))
                }
                .frame(height: 110)
            } header: {
                Text("Preview")
            }
        }
    }
}

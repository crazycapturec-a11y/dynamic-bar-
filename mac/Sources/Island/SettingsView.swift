import Combine
import EventKit
import SwiftUI

/** Same three tabs as the phone: General, Animations, Notifications. */
struct SettingsView: View {
    var body: some View {
        TabView {
            GeneralTab().tabItem { Label("General", systemImage: "capsule") }
            AnimationsTab().tabItem { Label("Animations", systemImage: "wand.and.stars") }
            NotificationsTab().tabItem { Label("Notifications", systemImage: "bell.badge") }
        }
        .padding(20)
        .frame(width: 480, height: 430)
    }
}

struct GeneralTab: View {
    @ObservedObject private var prefs = Prefs.shared
    @ObservedObject private var model = IslandModel.shared

    var body: some View {
        Form {
            Section {
                Toggle("Now playing (Spotify, Music, browser)", isOn: $prefs.music)
                Toggle("Charging", isOn: $prefs.charging)
                Toggle("Volume and brightness", isOn: $prefs.hud)
                Toggle("Next calendar event", isOn: $prefs.calendar)
                    .onChange(of: prefs.calendar) { on in
                        if on { CalendarWatcher.shared.start() }
                        CalendarWatcher.shared.refresh()
                    }
                Toggle("File shelf (drop files on the notch)", isOn: $prefs.shelf)
            } header: {
                Text("Live Pills")
            }
            Section {
                Toggle("Also open when the pointer is over it (otherwise click to open)", isOn: $prefs.hoverToOpen)
                Toggle("Hide when nothing is happening (no-notch screens)", isOn: $prefs.hideWhenIdle)
                Toggle("Trackpad tap when it opens", isOn: $prefs.haptics)
            } header: {
                Text("Behavior")
            }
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
    @State private var calendarStatus = EKEventStore.authorizationStatus(for: .event)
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
                AccessRow(
                    title: "Calendar",
                    detail: "Needed for your next event.",
                    granted: calendarGranted
                ) {
                    CalendarWatcher.shared.start()
                    if let url = URL(string: "x-apple.systempreferences:com.apple.preference.security?Privacy_Calendars") {
                        NSWorkspace.shared.open(url)
                    }
                }
            } header: {
                Text("Access")
            }
        }
        .onReceive(poll) { _ in
            trusted = NotificationWatcher.trusted
            calendarStatus = EKEventStore.authorizationStatus(for: .event)
        }
    }

    private var calendarGranted: Bool {
        if calendarStatus == .authorized { return true }
        if #available(macOS 14.0, *) { return calendarStatus == .fullAccess }
        return false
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

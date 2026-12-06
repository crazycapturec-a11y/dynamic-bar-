import AppKit
import ApplicationServices
import SwiftUI

/**
 * macOS has no way for an app to read other apps' notifications, so Island
 * watches the banners Notification Centre puts on screen (with your
 * Accessibility permission) and shows each new one in the island. Clicking it
 * in the island clicks the banner, which opens the message.
 */
final class NotificationWatcher {
    static let shared = NotificationWatcher()
    private var timer: Timer?
    private var previous = Set<String>()
    /** Reading another app's windows can be slow, so it never runs on the main thread. */
    private let queue = DispatchQueue(label: "island.notifications", qos: .utility)
    private var scanning = false
    private var visited = 0

    static var trusted: Bool { AXIsProcessTrusted() }

    static func requestAccess() {
        let key = kAXTrustedCheckOptionPrompt.takeUnretainedValue() as String
        _ = AXIsProcessTrustedWithOptions([key: true] as CFDictionary)
    }

    static func openAccessibilitySettings() {
        if let url = URL(string: "x-apple.systempreferences:com.apple.preference.security?Privacy_Accessibility") {
            NSWorkspace.shared.open(url)
        }
    }

    func start() {
        timer = Timer.scheduledTimer(withTimeInterval: 0.7, repeats: true) { [weak self] _ in
            guard let self, !self.scanning, Prefs.shared.notifications else { return }
            self.scanning = true
            self.queue.async {
                self.scan()
                DispatchQueue.main.async { self.scanning = false }
            }
        }
    }

    private func scan() {
        guard AXIsProcessTrusted(),
              let center = NSRunningApplication.runningApplications(withBundleIdentifier: "com.apple.notificationcenterui").first
        else { return }
        let app = AXUIElementCreateApplication(center.processIdentifier)
        AXUIElementSetMessagingTimeout(app, 0.25)
        visited = 0
        var banners: [(key: String, element: AXUIElement, texts: [String])] = []
        for window in elements(app, kAXWindowsAttribute) {
            var found: [AXUIElement] = []
            findBanners(window, depth: 0, into: &found)
            for banner in found {
                var texts: [String] = []
                collectTexts(banner, depth: 0, into: &texts)
                texts = texts.map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty }
                guard !texts.isEmpty else { continue }
                banners.append((texts.joined(separator: "\u{1F}"), banner, texts))
            }
        }
        let keys = Set(banners.map { $0.key })
        defer { previous = keys }
        // The full Notification Centre list is open: those are not new banners.
        guard banners.count <= 3 else { return }
        if let fresh = banners.first(where: { !previous.contains($0.key) }) {
            show(texts: fresh.texts, element: fresh.element)
        }
    }

    private func show(texts: [String], element: AXUIElement) {
        let description = string(element, kAXDescriptionAttribute) ?? ""
        var appName = ""
        if let first = description.components(separatedBy: ", ").first, !first.isEmpty, first != texts.first,
           description.contains(", ") {
            appName = first
        }
        let icon = Self.icon(forApp: appName)
        let title = texts.first ?? ""
        let body = texts.dropFirst().joined(separator: " ")
        let notice = NoticeInfo(
            app: appName, title: title, body: body, icon: icon,
            accent: icon?.accentColor ?? defaultAccent, element: element
        )
        DispatchQueue.main.async { IslandModel.shared.showNotice(notice) }
    }

    static func icon(forApp name: String) -> NSImage? {
        guard !name.isEmpty else { return nil }
        if let running = NSWorkspace.shared.runningApplications.first(where: { $0.localizedName == name }), let icon = running.icon {
            return icon
        }
        for folder in ["/Applications", "/System/Applications", "/Applications/Utilities"] {
            let path = "\(folder)/\(name).app"
            if FileManager.default.fileExists(atPath: path) { return NSWorkspace.shared.icon(forFile: path) }
        }
        return nil
    }

    // MARK: Accessibility tree

    private func findBanners(_ element: AXUIElement, depth: Int, into out: inout [AXUIElement]) {
        visited += 1
        guard depth < 12, visited < 600 else { return }
        let subrole = string(element, kAXSubroleAttribute) ?? ""
        if subrole.hasPrefix("AXNotificationCenter"), subrole.contains("Banner") || subrole.contains("Alert") {
            out.append(element)
            return
        }
        for child in elements(element, kAXChildrenAttribute) {
            findBanners(child, depth: depth + 1, into: &out)
        }
    }

    private func collectTexts(_ element: AXUIElement, depth: Int, into out: inout [String]) {
        guard depth < 8, out.count < 8 else { return }
        if string(element, kAXRoleAttribute) == (kAXStaticTextRole as String), let value = string(element, kAXValueAttribute) {
            out.append(value)
        }
        for child in elements(element, kAXChildrenAttribute) {
            collectTexts(child, depth: depth + 1, into: &out)
        }
    }

    private func elements(_ element: AXUIElement, _ attribute: String) -> [AXUIElement] {
        var value: CFTypeRef?
        guard AXUIElementCopyAttributeValue(element, attribute as CFString, &value) == .success else { return [] }
        return value as? [AXUIElement] ?? []
    }

    private func string(_ element: AXUIElement, _ attribute: String) -> String? {
        var value: CFTypeRef?
        guard AXUIElementCopyAttributeValue(element, attribute as CFString, &value) == .success else { return nil }
        return value as? String
    }
}

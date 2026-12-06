import AppKit
import SwiftUI

final class AppDelegate: NSObject, NSApplicationDelegate {
    private var panel: IslandPanel?
    private var statusItem: NSStatusItem?
    private var settingsWindow: NSWindow?

    func applicationDidFinishLaunching(_ notification: Notification) {
        let island = IslandPanel()
        island.orderFrontRegardless()
        panel = island
        setUpMenu()

        NowPlaying.shared.start()
        PowerWatcher.shared.start()
        HUDWatcher.shared.start()
        NotificationWatcher.shared.start()
        PrivacyWatcher.shared.start()
        HeadphonesWatcher.shared.start()
        FocusWatcher.shared.start()
        AuthWatcher.shared.start()
        Updater.shared.start()

        if !UserDefaults.standard.bool(forKey: "openedBefore") {
            UserDefaults.standard.set(true, forKey: "openedBefore")
            openSettings()
        }
    }

    private func setUpMenu() {
        let item = NSStatusBar.system.statusItem(withLength: NSStatusItem.squareLength)
        item.button?.image = NSImage(systemSymbolName: "capsule.fill", accessibilityDescription: "Island")
        let menu = NSMenu()
        let settings = NSMenuItem(title: "Settings…", action: #selector(openSettings), keyEquivalent: ",")
        settings.target = self
        menu.addItem(settings)
        let update = NSMenuItem(title: "Update to the Newest Version", action: #selector(update), keyEquivalent: "")
        update.target = self
        menu.addItem(update)
        let check = NSMenuItem(title: "Check for Updates", action: #selector(checkUpdates), keyEquivalent: "")
        check.target = self
        menu.addItem(check)
        let timer = NSMenuItem(title: "Start a 5-Minute Timer", action: #selector(startTimer), keyEquivalent: "")
        timer.target = self
        menu.addItem(timer)
        let clear = NSMenuItem(title: "Clear Shelf", action: #selector(clearShelf), keyEquivalent: "")
        clear.target = self
        menu.addItem(clear)
        menu.addItem(.separator())
        menu.addItem(NSMenuItem(title: "Quit Island", action: #selector(NSApplication.terminate(_:)), keyEquivalent: "q"))
        item.menu = menu
        statusItem = item
    }

    @objc func openSettings() {
        if settingsWindow == nil {
            let window = NSWindow(contentViewController: NSHostingController(rootView: SettingsView()))
            window.title = "Island Settings"
            window.styleMask = [.titled, .closable, .miniaturizable]
            window.isReleasedWhenClosed = false
            window.center()
            settingsWindow = window
        }
        NSApp.activate(ignoringOtherApps: true)
        settingsWindow?.makeKeyAndOrderFront(nil)
    }

    /**
     * Runs mac/install.sh, which closes Island, downloads the newest Mac
     * release into Applications and opens it. The script outlives this app.
     */
    @objc func update() {
        let alert = NSAlert()
        alert.messageText = "Update Island?"
        alert.informativeText = "Island will close, download the newest version into Applications and open again in about half a minute."
        alert.addButton(withTitle: "Update")
        alert.addButton(withTitle: "Cancel")
        NSApp.activate(ignoringOtherApps: true)
        guard alert.runModal() == .alertFirstButtonReturn else { return }
        let task = Process()
        task.executableURL = URL(fileURLWithPath: "/bin/bash")
        task.arguments = ["-c", "curl -fsSL https://raw.githubusercontent.com/crazycapturec-a11y/dynamic-bar-/main/mac/install.sh | bash > /tmp/island-update.log 2>&1"]
        do {
            try task.run()
        } catch {
            let failed = NSAlert()
            failed.messageText = "Couldn't start the update"
            failed.informativeText = error.localizedDescription
            failed.runModal()
        }
    }

    @objc func checkUpdates() {
        Updater.shared.check(manual: true)
    }

    @objc func startTimer() {
        IslandModel.shared.startTimer(minutes: 5)
    }

    @objc func clearShelf() {
        IslandModel.shared.shelf = []
    }
}

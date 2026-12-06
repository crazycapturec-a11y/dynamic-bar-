import AppKit
import SwiftUI

/** Hosting view that takes the first click even though the island never becomes the active app. */
final class FirstMouseHostingView<Content: View>: NSHostingView<Content> {
    override func acceptsFirstMouse(for event: NSEvent?) -> Bool { true }
}

/**
 * A transparent, borderless panel over the menu bar at the top centre of the
 * screen. It is larger than the island so the island can grow inside it;
 * clicks only land on it while the pointer is over the island itself, so the
 * menu bar and apps underneath keep working.
 */
final class IslandPanel: NSPanel {
    static let size = NSSize(width: 760, height: 330)

    private var tracker: Timer?
    private var dragCount = NSPasteboard(name: .drag).changeCount

    init() {
        super.init(
            contentRect: NSRect(origin: .zero, size: Self.size),
            styleMask: [.borderless, .nonactivatingPanel],
            backing: .buffered,
            defer: false
        )
        isFloatingPanel = true
        level = NSWindow.Level(rawValue: NSWindow.Level.mainMenu.rawValue + 3)
        collectionBehavior = [.canJoinAllSpaces, .stationary, .fullScreenAuxiliary, .ignoresCycle]
        backgroundColor = .clear
        isOpaque = false
        hasShadow = false
        isMovable = false
        hidesOnDeactivate = false
        ignoresMouseEvents = true
        acceptsMouseMovedEvents = true
        contentView = FirstMouseHostingView(rootView: IslandRoot())
        reposition()
        NotificationCenter.default.addObserver(
            self, selector: #selector(reposition),
            name: NSApplication.didChangeScreenParametersNotification, object: nil
        )
        tracker = Timer.scheduledTimer(withTimeInterval: 1.0 / 30.0, repeats: true) { [weak self] _ in
            self?.track()
        }
    }

    override var canBecomeKey: Bool { true }
    override var canBecomeMain: Bool { false }

    @objc func reposition() {
        guard let screen = NotchGeometry.screen() else { return }
        IslandModel.shared.geometry = NotchGeometry(screen: screen)
        let frame = NSRect(
            x: screen.frame.midX - Self.size.width / 2,
            y: screen.frame.maxY - Self.size.height,
            width: Self.size.width,
            height: Self.size.height
        )
        setFrame(frame, display: true)
    }

    /** Follows the pointer: over the island it takes clicks, elsewhere they pass through. */
    private func track() {
        let model = IslandModel.shared
        let mouse = NSEvent.mouseLocation
        let size = model.currentSize
        let island = NSRect(
            x: frame.midX - size.width / 2 - 6,
            y: frame.maxY - size.height - 8,
            width: size.width + 12,
            height: size.height + 8
        )
        var inside = island.contains(mouse)

        // Dragging files towards the notch opens the shelf to drop them in.
        let pasteboard = NSPasteboard(name: .drag)
        let buttonDown = NSEvent.pressedMouseButtons & 1 != 0
        if !buttonDown {
            dragCount = pasteboard.changeCount
        } else if Prefs.shared.shelf, pasteboard.changeCount != dragCount,
                  pasteboard.types?.contains(.fileURL) == true {
            let zone = NSRect(x: frame.midX - 220, y: frame.maxY - 100, width: 440, height: 100)
            if zone.contains(mouse) {
                inside = true
                model.expand(tab: .shelf)
            }
        }

        if ignoresMouseEvents == inside { ignoresMouseEvents = !inside }
        model.setHovering(inside)
    }
}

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

    /**
     * Clicks are handled here rather than by SwiftUI: buttons in a window that
     * never becomes active don't reliably get them (macOS 12 in particular).
     */
    override func sendEvent(_ event: NSEvent) {
        switch event.type {
        case .leftMouseDown:
            if handleClick(event) { return }
        case .rightMouseDown:
            if handleRightClick(event) { return }
        case .leftMouseDragged:
            if let slider = activeSlider {
                setSlider(slider, event)
                return
            }
        case .leftMouseUp:
            if activeSlider != nil {
                activeSlider = nil
                if IslandModel.shared.dragging == "seek" { NowPlaying.shared.finishSeek() }
                IslandModel.shared.dragging = nil
                return
            }
        default:
            break
        }
        super.sendEvent(event)
    }

    /** The click in SwiftUI's coordinates: points from the panel's top-left corner. */
    private func islandPoint(_ event: NSEvent) -> CGPoint {
        let p = event.locationInWindow
        return CGPoint(x: p.x, y: frame.height - p.y)
    }

    private func handleClick(_ event: NSEvent) -> Bool {
        let model = IslandModel.shared
        let point = islandPoint(event)
        let hits = model.hitTargets.filter { $0.rect.insetBy(dx: -5, dy: -5).contains(point) }
        if hits.contains(where: { $0.id.hasPrefix(ShelfItem.prefix) }) {
            return false // let SwiftUI start dragging the file out
        }
        if let target = hits.min(by: { distance($0.rect, point) < distance($1.rect, point) }) {
            if target.onValue != nil {
                activeSlider = target
                model.dragging = String(target.id.dropFirst("slider.".count))
                setSlider(target, event)
            } else {
                model.press(target)
            }
            return true
        }
        switch model.presentation {
        case .notice:
            model.openNotice()
            return true
        case .expanded:
            return true
        default:
            model.expand()
            return true
        }
    }

    /** The slider being dragged; it keeps the pointer until the button is released. */
    private var activeSlider: HitTarget?

    private func setSlider(_ target: HitTarget, _ event: NSEvent) {
        let point = islandPoint(event)
        let fraction = (point.x - target.rect.minX) / max(1, target.rect.width)
        target.onValue?(Double(min(max(fraction, 0), 1)))
    }

    private func distance(_ rect: CGRect, _ point: CGPoint) -> CGFloat {
        hypot(rect.midX - point.x, rect.midY - point.y)
    }

    private func handleRightClick(_ event: NSEvent) -> Bool {
        let point = islandPoint(event)
        guard let view = contentView else { return false }
        guard let target = IslandModel.shared.hitTargets.first(where: {
            $0.id.hasPrefix(ShelfItem.prefix) && $0.rect.contains(point)
        }) else {
            // Anywhere else on the island: Settings, Update and Quit, in case the
            // menu bar icon is hidden behind other icons.
            let app = NSApp.delegate as? AppDelegate
            let menu = NSMenu()
            menu.addItem(ClosureMenuItem(title: "Settings…") { app?.openSettings() })
            menu.addItem(ClosureMenuItem(title: "Update to the Newest Version") { app?.update() })
            menu.addItem(.separator())
            menu.addItem(ClosureMenuItem(title: "Quit Island") { NSApp.terminate(nil) })
            NSMenu.popUpContextMenu(menu, with: event, for: view)
            return true
        }
        let url = URL(fileURLWithPath: String(target.id.dropFirst(ShelfItem.prefix.count)))
        let menu = NSMenu()
        menu.addItem(ClosureMenuItem(title: "Open") { NSWorkspace.shared.open(url) })
        menu.addItem(ClosureMenuItem(title: "Show in Finder") { NSWorkspace.shared.activateFileViewerSelecting([url]) })
        menu.addItem(ClosureMenuItem(title: "AirDrop") { Shelf.airDrop([url]) })
        menu.addItem(.separator())
        menu.addItem(ClosureMenuItem(title: "Remove from Shelf") { Shelf.remove(url) })
        NSMenu.popUpContextMenu(menu, with: event, for: view)
        return true
    }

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

        // Dragging a slider past the island's edge mustn't close it.
        if activeSlider != nil { inside = true }
        if ignoresMouseEvents == inside { ignoresMouseEvents = !inside }
        model.setHovering(inside)
    }
}

/** A menu item that runs a closure. */
final class ClosureMenuItem: NSMenuItem {
    private let handler: () -> Void

    init(title: String, handler: @escaping () -> Void) {
        self.handler = handler
        super.init(title: title, action: #selector(run), keyEquivalent: "")
        target = self
    }

    required init(coder: NSCoder) {
        fatalError("init(coder:) is not used")
    }

    @objc private func run() { handler() }
}

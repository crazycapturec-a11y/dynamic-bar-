import AppKit
import ApplicationServices
import CoreAudio
import CoreMediaIO
import IOBluetooth

// MARK: Camera and microphone

/** iPhone's green (camera) and orange (microphone) dots. */
final class PrivacyWatcher {
    static let shared = PrivacyWatcher()
    private var timer: Timer?

    func start() {
        timer = Timer.scheduledTimer(withTimeInterval: 1.5, repeats: true) { [weak self] _ in self?.poll() }
        poll()
    }

    private func poll() {
        guard Prefs.shared.privacyDots else {
            if IslandModel.shared.privacy.any { IslandModel.shared.privacy = PrivacyState() }
            return
        }
        let state = PrivacyState(camera: Self.cameraOn(), mic: Self.micOn())
        if state != IslandModel.shared.privacy { IslandModel.shared.privacy = state }
    }

    // CoreMediaIO four-char codes, written out so older SDKs build too.
    private static let devicesSelector: UInt32 = 0x6465_7623 // 'dev#'
    private static let runningSomewhere: UInt32 = 0x676F_6E65 // 'gone'
    private static let wildcardScope: UInt32 = 0x2A2A_2A2A // '****'
    private static let wildcardElement: UInt32 = 0xFFFF_FFFF

    static func cameraOn() -> Bool {
        var addr = CMIOObjectPropertyAddress(mSelector: devicesSelector, mScope: wildcardScope, mElement: wildcardElement)
        let system = CMIOObjectID(1) // kCMIOObjectSystemObject
        var size: UInt32 = 0
        guard CMIOObjectGetPropertyDataSize(system, &addr, 0, nil, &size) == 0, size > 0 else { return false }
        var ids = [CMIOObjectID](repeating: 0, count: Int(size) / MemoryLayout<CMIOObjectID>.size)
        var used: UInt32 = 0
        guard CMIOObjectGetPropertyData(system, &addr, 0, nil, size, &used, &ids) == 0 else { return false }
        for id in ids {
            var running = CMIOObjectPropertyAddress(mSelector: runningSomewhere, mScope: wildcardScope, mElement: wildcardElement)
            var value: UInt32 = 0
            var got: UInt32 = 0
            if CMIOObjectGetPropertyData(id, &running, 0, nil, UInt32(MemoryLayout<UInt32>.size), &got, &value) == 0, value != 0 {
                return true
            }
        }
        return false
    }

    private static let processList: UInt32 = 0x7072_7323 // 'prs#' kAudioHardwarePropertyProcessObjectList
    private static let processRunningInput: UInt32 = 0x7069_7269 // 'piri' kAudioProcessPropertyIsRunningInput
    private static let processPID: UInt32 = 0x7070_6964 // 'ppid' kAudioProcessPropertyPID

    static func micOn() -> Bool {
        // macOS 14.2+: ask which apps are recording, so speakers that also have a mic
        // (AirPods playing music) don't count.
        var addr = AudioObjectPropertyAddress(mSelector: processList, mScope: kAudioObjectPropertyScopeGlobal, mElement: kAudioObjectPropertyElementMain)
        var size: UInt32 = 0
        let system = AudioObjectID(kAudioObjectSystemObject)
        if AudioObjectGetPropertyDataSize(system, &addr, 0, nil, &size) == noErr, size > 0 {
            var ids = [AudioObjectID](repeating: 0, count: Int(size) / MemoryLayout<AudioObjectID>.size)
            if AudioObjectGetPropertyData(system, &addr, 0, nil, &size, &ids) == noErr {
                let me = ProcessInfo.processInfo.processIdentifier
                for id in ids where AudioOutputs.uint32(id, processRunningInput) != 0 {
                    if Int32(bitPattern: AudioOutputs.uint32(id, processPID)) != me { return true }
                }
                return false
            }
        }
        // Older macOS: is the default microphone running for anyone?
        var input = AudioObjectPropertyAddress(mSelector: kAudioHardwarePropertyDefaultInputDevice, mScope: kAudioObjectPropertyScopeGlobal, mElement: kAudioObjectPropertyElementMain)
        var device = AudioObjectID(kAudioObjectUnknown)
        var deviceSize = UInt32(MemoryLayout<AudioObjectID>.size)
        guard AudioObjectGetPropertyData(system, &input, 0, nil, &deviceSize, &device) == noErr,
              device != AudioObjectID(kAudioObjectUnknown) else { return false }
        return AudioOutputs.uint32(device, kAudioDevicePropertyDeviceIsRunningSomewhere) != 0
    }
}

// MARK: AirPods

/** AirPods (and other Bluetooth headphones) connecting: a pop-up with their batteries. */
final class HeadphonesWatcher: NSObject {
    static let shared = HeadphonesWatcher()
    private var connectNote: IOBluetoothUserNotification?
    private var startedAt = Date()

    func start() {
        startedAt = Date()
        connectNote = IOBluetoothDevice.register(forConnectNotifications: self, selector: #selector(connected(_:device:)))
    }

    @objc private func connected(_ note: IOBluetoothUserNotification, device: IOBluetoothDevice) {
        // Already-connected devices are reported once at launch; that's not "just connected".
        guard Date().timeIntervalSince(startedAt) > 4 else { return }
        guard device.deviceClassMajor == UInt32(kBluetoothDeviceClassMajorAudio) else { return }
        let name = device.name ?? "Headphones"
        let quick = Self.batteries(device)
        DispatchQueue.main.async {
            IslandModel.shared.showHeadphones(HeadphonesInfo(name: name, parts: quick))
        }
        // The levels often arrive a second or two after connecting.
        for delay in [1.5, 3.5] {
            DispatchQueue.global(qos: .utility).asyncAfter(deadline: .now() + delay) {
                var parts = Self.batteries(device)
                if parts.isEmpty { parts = Self.profilerBatteries(name: name) }
                guard !parts.isEmpty else { return }
                DispatchQueue.main.async {
                    IslandModel.shared.updateHeadphoneBatteries(name: name, parts: parts)
                }
            }
        }
    }

    /** IOBluetooth knows AirPods batteries but keeps the getters private; read them only if they exist. */
    private static func batteries(_ device: IOBluetoothDevice) -> [HeadphonesInfo.Part] {
        typealias Getter = @convention(c) (AnyObject, Selector) -> UInt8
        func level(_ name: String) -> Int {
            let selector = NSSelectorFromString(name)
            guard device.responds(to: selector) else { return 0 }
            let getter = unsafeBitCast(device.method(for: selector), to: Getter.self)
            return Int(getter(device, selector))
        }
        var parts: [HeadphonesInfo.Part] = []
        let left = level("batteryPercentLeft"), right = level("batteryPercentRight")
        let caseLevel = level("batteryPercentCase"), single = level("batteryPercentSingle")
        if left > 0 { parts.append(.init(label: "L", level: left)) }
        if right > 0 { parts.append(.init(label: "R", level: right)) }
        if caseLevel > 0 { parts.append(.init(label: "Case", level: caseLevel)) }
        if parts.isEmpty, single > 0 { parts.append(.init(label: "", level: single)) }
        return parts
    }

    /** Fallback: System Information lists the same levels ("device_batteryLevelLeft": "80%"). */
    private static func profilerBatteries(name: String) -> [HeadphonesInfo.Part] {
        let task = Process()
        task.executableURL = URL(fileURLWithPath: "/usr/sbin/system_profiler")
        task.arguments = ["SPBluetoothDataType", "-json"]
        let pipe = Pipe()
        task.standardOutput = pipe
        task.standardError = FileHandle.nullDevice
        guard (try? task.run()) != nil else { return [] }
        let data = pipe.fileHandleForReading.readDataToEndOfFile()
        task.waitUntilExit()
        guard let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else { return [] }
        var found: [String: Any]?
        func search(_ value: Any) {
            if found != nil { return }
            if let dict = value as? [String: Any] {
                if let info = dict[name] as? [String: Any], info["device_batteryLevelLeft"] != nil
                    || info["device_batteryLevelMain"] != nil || info["device_batteryLevelRight"] != nil {
                    found = info
                    return
                }
                dict.values.forEach(search)
            } else if let list = value as? [Any] {
                list.forEach(search)
            }
        }
        search(root)
        guard let info = found else { return [] }
        func level(_ key: String) -> Int {
            Int((info[key] as? String ?? "").replacingOccurrences(of: "%", with: "")) ?? 0
        }
        var parts: [HeadphonesInfo.Part] = []
        if level("device_batteryLevelLeft") > 0 { parts.append(.init(label: "L", level: level("device_batteryLevelLeft"))) }
        if level("device_batteryLevelRight") > 0 { parts.append(.init(label: "R", level: level("device_batteryLevelRight"))) }
        if level("device_batteryLevelCase") > 0 { parts.append(.init(label: "Case", level: level("device_batteryLevelCase"))) }
        if parts.isEmpty, level("device_batteryLevelMain") > 0 { parts.append(.init(label: "", level: level("device_batteryLevelMain"))) }
        return parts
    }
}

// MARK: Focus

/**
 * macOS has no public "is Focus on" for apps like this one. Island reads the
 * Focus file when macOS lets it, otherwise it looks for the Focus icon that
 * appears in the menu bar while a Focus is on (needs Accessibility, which the
 * notifications already use).
 */
final class FocusWatcher {
    static let shared = FocusWatcher()
    private var timer: Timer?
    private var last: Bool?
    private let queue = DispatchQueue(label: "island.focus", qos: .utility)

    func start() {
        timer = Timer.scheduledTimer(withTimeInterval: 2, repeats: true) { [weak self] _ in self?.poll() }
        poll()
    }

    private func poll() {
        guard Prefs.shared.focus else { return }
        queue.async {
            let on = Self.focusOn()
            DispatchQueue.main.async {
                guard let on else { return }
                defer { self.last = on }
                if let last = self.last, last != on { IslandModel.shared.flashFocus(on) }
            }
        }
    }

    private static func focusOn() -> Bool? {
        let file = FileManager.default.homeDirectoryForCurrentUser
            .appendingPathComponent("Library/DoNotDisturb/DB/Assertions.json")
        if let data = try? Data(contentsOf: file),
           let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
           let entries = root["data"] as? [[String: Any]] {
            return entries.contains { ($0["storeAssertionRecords"] as? [Any])?.isEmpty == false }
        }
        guard AXIsProcessTrusted(),
              let center = NSRunningApplication.runningApplications(withBundleIdentifier: "com.apple.controlcenter").first
        else { return nil }
        let app = AXUIElementCreateApplication(center.processIdentifier)
        var bar: CFTypeRef?
        guard AXUIElementCopyAttributeValue(app, "AXExtrasMenuBar" as CFString, &bar) == .success, let bar else { return nil }
        var children: CFTypeRef?
        guard AXUIElementCopyAttributeValue(bar as! AXUIElement, kAXChildrenAttribute as CFString, &children) == .success,
              let items = children as? [AXUIElement] else { return nil }
        return items.contains { item in
            var identifier: CFTypeRef?
            AXUIElementCopyAttributeValue(item, "AXIdentifier" as CFString, &identifier)
            return (identifier as? String)?.lowercased().contains("focus") == true
        }
    }
}

// MARK: Touch ID

/**
 * When the Mac asks for Touch ID or your password (the system's prompt
 * window), the island shows the same three steps as the phone's Face ID:
 * scanning, processing, then a green unlocked tick. Cancelling shows nothing.
 */
final class AuthWatcher {
    static let shared = AuthWatcher()
    private var timer: Timer?
    private var promptBounds: CGRect?
    private var cancelled = false
    private var keyMonitor: Any?
    private var mouseMonitor: Any?

    private static let owners: Set<String> = [
        "coreautha", "SecurityAgent", "LocalAuthenticationRemoteService",
        "LocalAuthenticationUIService", "authorizationhost",
    ]

    func start() {
        timer = Timer.scheduledTimer(withTimeInterval: 0.35, repeats: true) { [weak self] _ in self?.poll() }
        keyMonitor = NSEvent.addGlobalMonitorForEvents(matching: .keyDown) { [weak self] event in
            if event.keyCode == 53, self?.promptBounds != nil { self?.cancelled = true } // Esc
        }
        mouseMonitor = NSEvent.addGlobalMonitorForEvents(matching: .leftMouseDown) { [weak self] _ in
            self?.checkCancelClick()
        }
    }

    private func poll() {
        guard Prefs.shared.touchID else { return }
        let model = IslandModel.shared
        let bounds = Self.findPrompt()
        if let bounds {
            if promptBounds == nil {
                cancelled = false
                model.auth = .scanning
            }
            promptBounds = bounds
        } else if promptBounds != nil {
            promptBounds = nil
            finish()
        }
    }

    private func finish() {
        let model = IslandModel.shared
        guard !cancelled else {
            model.auth = nil
            return
        }
        model.auth = .processing
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) {
            guard model.auth == .processing else { return }
            model.auth = .done
            if Prefs.shared.haptics {
                NSHapticFeedbackManager.defaultPerformer.perform(.levelChange, performanceTime: .now)
            }
            DispatchQueue.main.asyncAfter(deadline: .now() + 1.3) {
                if model.auth == .done { model.auth = nil }
            }
        }
    }

    /** The prompt's window, if one is on screen (owner names don't need Screen Recording). */
    private static func findPrompt() -> CGRect? {
        guard let list = CGWindowListCopyWindowInfo([.optionOnScreenOnly, .excludeDesktopElements], kCGNullWindowID) as? [[String: Any]] else { return nil }
        for window in list {
            guard let owner = window[kCGWindowOwnerName as String] as? String, owners.contains(owner),
                  let dict = window[kCGWindowBounds as String] as? NSDictionary,
                  let rect = CGRect(dictionaryRepresentation: dict),
                  rect.width > 120, rect.height > 80 else { continue }
            return rect
        }
        return nil
    }

    /** A click on the prompt's Cancel button means no green tick. */
    private func checkCancelClick() {
        guard promptBounds != nil, AXIsProcessTrusted() else { return }
        let location = NSEvent.mouseLocation
        guard let screen = NSScreen.screens.first else { return }
        let point = CGPoint(x: location.x, y: screen.frame.maxY - location.y)
        var element: AXUIElement?
        guard AXUIElementCopyElementAtPosition(AXUIElementCreateSystemWide(), Float(point.x), Float(point.y), &element) == .success,
              let element else { return }
        var title: CFTypeRef?
        AXUIElementCopyAttributeValue(element, kAXTitleAttribute as CFString, &title)
        let text = (title as? String ?? "").lowercased()
        let localized = (Bundle(identifier: "com.apple.AppKit")?.localizedString(forKey: "Cancel", value: "Cancel", table: "Common") ?? "Cancel").lowercased()
        if text == "cancel" || text == localized || text.contains("cancel") {
            cancelled = true
        }
    }
}

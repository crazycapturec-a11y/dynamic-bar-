import Foundation
import IOKit.ps

/** Battery level and charger: the island flashes a charging pill when you plug in. */
final class PowerWatcher {
    static let shared = PowerWatcher()
    private var source: CFRunLoopSource?
    private var wasPlugged: Bool?

    func start() {
        let context = Unmanaged.passUnretained(self).toOpaque()
        if let loop = IOPSNotificationCreateRunLoopSource({ context in
            guard let context else { return }
            Unmanaged<PowerWatcher>.fromOpaque(context).takeUnretainedValue().read()
        }, context)?.takeRetainedValue() {
            CFRunLoopAddSource(CFRunLoopGetMain(), loop, .defaultMode)
            source = loop
        }
        read()
    }

    func read() {
        guard let blob = IOPSCopyPowerSourcesInfo()?.takeRetainedValue(),
              let list = IOPSCopyPowerSourcesList(blob)?.takeRetainedValue() as? [CFTypeRef] else { return }
        for item in list {
            guard let description = IOPSGetPowerSourceDescription(blob, item)?.takeUnretainedValue() as? [String: Any],
                  description["Type"] as? String == "InternalBattery" else { continue }
            let current = description["Current Capacity"] as? Int ?? 0
            let maximum = max(1, description["Max Capacity"] as? Int ?? 100)
            let level = Int((Double(current) / Double(maximum) * 100).rounded())
            let charging = description["Is Charging"] as? Bool ?? false
            let plugged = description["Power Source State"] as? String == "AC Power"
            let info = BatteryInfo(level: level, charging: charging, pluggedIn: plugged)
            DispatchQueue.main.async {
                let model = IslandModel.shared
                model.battery = info
                if let was = self.wasPlugged, !was, plugged { model.flashCharging() }
                self.wasPlugged = plugged
            }
            return
        }
    }
}

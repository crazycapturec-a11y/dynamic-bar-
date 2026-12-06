import AppKit
import CoreAudio
import IOKit
import IOKit.graphics

/** Volume and display brightness: a pill in the island whenever they change. */
final class HUDWatcher {
    static let shared = HUDWatcher()

    private static let virtualMainVolume: AudioObjectPropertySelector = 0x766D_7663 // 'vmvc'
    private var device = AudioObjectID(kAudioObjectUnknown)
    private var volumeBlock: AudioObjectPropertyListenerBlock?
    private var muteBlock: AudioObjectPropertyListenerBlock?
    private var quietUntil = Date()

    private typealias GetBrightness = @convention(c) (UInt32, UnsafeMutablePointer<Float>) -> Int32
    private typealias SetBrightness = @convention(c) (UInt32, Float) -> Int32
    private var getBrightness: GetBrightness?
    private var setBrightnessFn: SetBrightness?
    /** Brightness you just set from the island, so the poll doesn't pop up the HUD for it. */
    private var ownBrightnessUntil = Date.distantPast
    private var lastBrightness: Float = -1
    private var brightnessTimer: Timer?

    func start() {
        var address = AudioObjectPropertyAddress(
            mSelector: kAudioHardwarePropertyDefaultOutputDevice,
            mScope: kAudioObjectPropertyScopeGlobal,
            mElement: kAudioObjectPropertyElementMain
        )
        AudioObjectAddPropertyListenerBlock(AudioObjectID(kAudioObjectSystemObject), &address, DispatchQueue.main) { [weak self] _, _ in
            self?.attach()
        }
        attach()

        if let handle = dlopen("/System/Library/PrivateFrameworks/DisplayServices.framework/DisplayServices", RTLD_NOW) {
            if let symbol = dlsym(handle, "DisplayServicesGetBrightness") {
                getBrightness = unsafeBitCast(symbol, to: GetBrightness.self)
            }
            if let symbol = dlsym(handle, "DisplayServicesSetBrightness") {
                setBrightnessFn = unsafeBitCast(symbol, to: SetBrightness.self)
            }
        }
        brightnessTimer = Timer.scheduledTimer(withTimeInterval: 0.2, repeats: true) { [weak self] _ in
            self?.pollBrightness()
        }
    }

    private func outputAddress(_ selector: AudioObjectPropertySelector) -> AudioObjectPropertyAddress {
        AudioObjectPropertyAddress(
            mSelector: selector,
            mScope: kAudioDevicePropertyScopeOutput,
            mElement: kAudioObjectPropertyElementMain
        )
    }

    private func attach() {
        detach()
        var address = AudioObjectPropertyAddress(
            mSelector: kAudioHardwarePropertyDefaultOutputDevice,
            mScope: kAudioObjectPropertyScopeGlobal,
            mElement: kAudioObjectPropertyElementMain
        )
        var id = AudioObjectID(kAudioObjectUnknown)
        var size = UInt32(MemoryLayout<AudioObjectID>.size)
        guard AudioObjectGetPropertyData(AudioObjectID(kAudioObjectSystemObject), &address, 0, nil, &size, &id) == noErr else { return }
        device = id
        // Switching outputs reports a volume change; that is not you pressing a key.
        quietUntil = Date().addingTimeInterval(0.8)

        let onVolume: AudioObjectPropertyListenerBlock = { [weak self] _, _ in self?.volumeChanged() }
        var volume = outputAddress(Self.virtualMainVolume)
        if AudioObjectAddPropertyListenerBlock(id, &volume, DispatchQueue.main, onVolume) == noErr {
            volumeBlock = onVolume
        }
        let onMute: AudioObjectPropertyListenerBlock = { [weak self] _, _ in self?.volumeChanged() }
        var mute = outputAddress(kAudioDevicePropertyMute)
        if AudioObjectAddPropertyListenerBlock(id, &mute, DispatchQueue.main, onMute) == noErr {
            muteBlock = onMute
        }
        volumeChanged() // read the starting level for the island's volume bar
    }

    private func detach() {
        guard device != AudioObjectID(kAudioObjectUnknown) else { return }
        if let block = volumeBlock {
            var volume = outputAddress(Self.virtualMainVolume)
            AudioObjectRemovePropertyListenerBlock(device, &volume, DispatchQueue.main, block)
        }
        if let block = muteBlock {
            var mute = outputAddress(kAudioDevicePropertyMute)
            AudioObjectRemovePropertyListenerBlock(device, &mute, DispatchQueue.main, block)
        }
        volumeBlock = nil
        muteBlock = nil
        device = AudioObjectID(kAudioObjectUnknown)
    }

    private func volumeChanged() {
        let quiet = Date() < quietUntil
        var level = Float32(0)
        var size = UInt32(MemoryLayout<Float32>.size)
        var volume = outputAddress(Self.virtualMainVolume)
        AudioObjectGetPropertyData(device, &volume, 0, nil, &size, &level)
        var muted = UInt32(0)
        size = UInt32(MemoryLayout<UInt32>.size)
        var mute = outputAddress(kAudioDevicePropertyMute)
        AudioObjectGetPropertyData(device, &mute, 0, nil, &size, &muted)
        let model = IslandModel.shared
        model.volume = Double(level)
        model.muted = muted != 0
        // The open island has its own volume bar; no pop-up while it's open.
        guard !quiet, !model.expanded else { return }
        model.showHUD(HUDInfo(kind: .volume, value: Double(level), muted: muted != 0))
    }

    /** Sets the output volume (0...1); turning it up also unmutes. */
    func setVolume(_ value: Double) {
        guard device != AudioObjectID(kAudioObjectUnknown) else { return }
        var level = Float32(min(max(value, 0), 1))
        var volume = outputAddress(Self.virtualMainVolume)
        AudioObjectSetPropertyData(device, &volume, 0, nil, UInt32(MemoryLayout<Float32>.size), &level)
        if level > 0, IslandModel.shared.muted { setMuted(false) }
        IslandModel.shared.volume = Double(level)
    }

    func toggleMute() {
        setMuted(!IslandModel.shared.muted)
    }

    private func setMuted(_ on: Bool) {
        guard device != AudioObjectID(kAudioObjectUnknown) else { return }
        var flag = UInt32(on ? 1 : 0)
        var mute = outputAddress(kAudioDevicePropertyMute)
        AudioObjectSetPropertyData(device, &mute, 0, nil, UInt32(MemoryLayout<UInt32>.size), &flag)
        IslandModel.shared.muted = on
    }

    /** The Mac's own screen if it has one (only that one's brightness can be set), else the main one. */
    private var display: CGDirectDisplayID {
        var count: UInt32 = 0
        CGGetActiveDisplayList(0, nil, &count)
        var ids = [CGDirectDisplayID](repeating: 0, count: Int(count))
        CGGetActiveDisplayList(count, &ids, &count)
        return ids.first { CGDisplayIsBuiltin($0) != 0 } ?? CGMainDisplayID()
    }

    /** Current brightness, from DisplayServices or (older Intel Macs) IOKit. */
    private func readBrightness() -> Float? {
        if let get = getBrightness {
            var value: Float = 0
            if get(display, &value) == 0 { return value }
        }
        var result: Float?
        forEachDisplayService { service in
            var value: Float = 0
            if result == nil, IODisplayGetFloatParameter(service, 0, kIODisplayBrightnessKey as CFString, &value) == kIOReturnSuccess {
                result = value
            }
        }
        return result
    }

    func setBrightness(_ value: Double) {
        let level = Float(min(max(value, 0.01), 1))
        ownBrightnessUntil = Date().addingTimeInterval(1)
        var done = false
        if let set = setBrightnessFn {
            done = set(display, level) == 0
        }
        if !done {
            forEachDisplayService { service in
                IODisplaySetFloatParameter(service, 0, kIODisplayBrightnessKey as CFString, level)
            }
        }
        IslandModel.shared.brightness = Double(level)
        lastBrightness = level
    }

    private func forEachDisplayService(_ body: (io_service_t) -> Void) {
        var iterator: io_iterator_t = 0
        guard IOServiceGetMatchingServices(kIOMainPortDefault, IOServiceMatching("IODisplayConnect"), &iterator) == kIOReturnSuccess else { return }
        defer { IOObjectRelease(iterator) }
        var service = IOIteratorNext(iterator)
        while service != 0 {
            body(service)
            IOObjectRelease(service)
            service = IOIteratorNext(iterator)
        }
    }

    private func pollBrightness() {
        let model = IslandModel.shared
        guard model.dragging != "brightness" else { return }
        guard let value = readBrightness() else {
            if model.brightness != nil { model.brightness = nil }
            return
        }
        if abs(Double(value) - (model.brightness ?? -1)) > 0.002 { model.brightness = Double(value) }
        defer { lastBrightness = value }
        guard Prefs.shared.hud, lastBrightness >= 0, !model.expanded, Date() > ownBrightnessUntil else { return }
        let step = abs(value - lastBrightness)
        let showing = IslandModel.shared.hud?.kind == .brightness
        // Brightness keys jump in 1/16 steps; auto-brightness drifts slowly and is ignored.
        if step >= 0.03 || (showing && step > 0.002) {
            IslandModel.shared.showHUD(HUDInfo(kind: .brightness, value: Double(value), muted: false))
        }
    }
}

import AppKit
import CoreAudio

/** The AirPlay button on the music card: pick which speaker plays the sound. */
enum AudioOutputs {
    struct Device {
        var id: AudioObjectID
        var name: String
        var airPlay: Bool
        var bluetooth: Bool
    }

    private static func address(_ selector: AudioObjectPropertySelector,
                                _ scope: AudioObjectPropertyScope = kAudioObjectPropertyScopeGlobal) -> AudioObjectPropertyAddress {
        AudioObjectPropertyAddress(mSelector: selector, mScope: scope, mElement: kAudioObjectPropertyElementMain)
    }

    static func defaultOutput() -> AudioObjectID {
        var addr = address(kAudioHardwarePropertyDefaultOutputDevice)
        var id = AudioObjectID(kAudioObjectUnknown)
        var size = UInt32(MemoryLayout<AudioObjectID>.size)
        AudioObjectGetPropertyData(AudioObjectID(kAudioObjectSystemObject), &addr, 0, nil, &size, &id)
        return id
    }

    static func allDevices() -> [AudioObjectID] {
        var addr = address(kAudioHardwarePropertyDevices)
        var size: UInt32 = 0
        guard AudioObjectGetPropertyDataSize(AudioObjectID(kAudioObjectSystemObject), &addr, 0, nil, &size) == noErr, size > 0 else { return [] }
        var ids = [AudioObjectID](repeating: 0, count: Int(size) / MemoryLayout<AudioObjectID>.size)
        guard AudioObjectGetPropertyData(AudioObjectID(kAudioObjectSystemObject), &addr, 0, nil, &size, &ids) == noErr else { return [] }
        return ids
    }

    static func hasStreams(_ id: AudioObjectID, input: Bool) -> Bool {
        var addr = address(kAudioDevicePropertyStreams, input ? kAudioDevicePropertyScopeInput : kAudioDevicePropertyScopeOutput)
        var size: UInt32 = 0
        return AudioObjectGetPropertyDataSize(id, &addr, 0, nil, &size) == noErr && size > 0
    }

    static func uint32(_ id: AudioObjectID, _ selector: AudioObjectPropertySelector) -> UInt32 {
        var addr = address(selector)
        var value: UInt32 = 0
        var size = UInt32(MemoryLayout<UInt32>.size)
        AudioObjectGetPropertyData(id, &addr, 0, nil, &size, &value)
        return value
    }

    static func name(_ id: AudioObjectID) -> String {
        var addr = address(kAudioObjectPropertyName)
        var name: Unmanaged<CFString>?
        var size = UInt32(MemoryLayout<Unmanaged<CFString>?>.size)
        guard AudioObjectGetPropertyData(id, &addr, 0, nil, &size, &name) == noErr, let value = name else { return "Speaker" }
        return value.takeRetainedValue() as String
    }

    static func outputs() -> [Device] {
        allDevices().compactMap { id in
            guard hasStreams(id, input: false), uint32(id, kAudioDevicePropertyIsHidden) == 0 else { return nil }
            let transport = uint32(id, kAudioDevicePropertyTransportType)
            return Device(
                id: id, name: name(id),
                airPlay: transport == kAudioDeviceTransportTypeAirPlay,
                bluetooth: transport == kAudioDeviceTransportTypeBluetooth || transport == kAudioDeviceTransportTypeBluetoothLE
            )
        }
    }

    static func setDefaultOutput(_ id: AudioObjectID) {
        var device = id
        var addr = address(kAudioHardwarePropertyDefaultOutputDevice)
        AudioObjectSetPropertyData(AudioObjectID(kAudioObjectSystemObject), &addr, 0, nil, UInt32(MemoryLayout<AudioObjectID>.size), &device)
        var system = address(kAudioHardwarePropertyDefaultSystemOutputDevice)
        AudioObjectSetPropertyData(AudioObjectID(kAudioObjectSystemObject), &system, 0, nil, UInt32(MemoryLayout<AudioObjectID>.size), &device)
    }

    /** Pops the speaker list up under the pointer. */
    static func showPicker() {
        let current = defaultOutput()
        let menu = NSMenu()
        let header = NSMenuItem(title: "Play sound on", action: nil, keyEquivalent: "")
        header.isEnabled = false
        menu.addItem(header)
        for device in outputs() {
            let item = ClosureMenuItem(title: device.name) { setDefaultOutput(device.id) }
            let symbol = device.airPlay ? "airplayaudio" : (device.bluetooth ? "headphones" : "speaker.wave.2.fill")
            item.image = NSImage(systemSymbolName: symbol, accessibilityDescription: nil)
            item.state = device.id == current ? .on : .off
            menu.addItem(item)
        }
        menu.addItem(.separator())
        menu.addItem(ClosureMenuItem(title: "Sound Settings…") {
            if let url = URL(string: "x-apple.systempreferences:com.apple.preference.sound") {
                NSWorkspace.shared.open(url)
            }
        })
        menu.popUp(positioning: nil, at: NSEvent.mouseLocation, in: nil)
    }
}

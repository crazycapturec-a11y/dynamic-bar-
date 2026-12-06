import AppKit
import CoreAudio

/** Volume and display brightness: a pill in the island whenever they change. */
final class HUDWatcher {
    static let shared = HUDWatcher()

    private static let virtualMainVolume: AudioObjectPropertySelector = 0x766D_7663 // 'vmvc'
    private var device = AudioObjectID(kAudioObjectUnknown)
    private var volumeBlock: AudioObjectPropertyListenerBlock?
    private var muteBlock: AudioObjectPropertyListenerBlock?
    private var quietUntil = Date()

    private typealias GetBrightness = @convention(c) (UInt32, UnsafeMutablePointer<Float>) -> Int32
    private var getBrightness: GetBrightness?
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

        if let handle = dlopen("/System/Library/PrivateFrameworks/DisplayServices.framework/DisplayServices", RTLD_NOW),
           let symbol = dlsym(handle, "DisplayServicesGetBrightness") {
            getBrightness = unsafeBitCast(symbol, to: GetBrightness.self)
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
        guard Date() > quietUntil else { return }
        var level = Float32(0)
        var size = UInt32(MemoryLayout<Float32>.size)
        var volume = outputAddress(Self.virtualMainVolume)
        AudioObjectGetPropertyData(device, &volume, 0, nil, &size, &level)
        var muted = UInt32(0)
        size = UInt32(MemoryLayout<UInt32>.size)
        var mute = outputAddress(kAudioDevicePropertyMute)
        AudioObjectGetPropertyData(device, &mute, 0, nil, &size, &muted)
        IslandModel.shared.showHUD(HUDInfo(kind: .volume, value: Double(level), muted: muted != 0))
    }

    private func pollBrightness() {
        guard Prefs.shared.hud, let get = getBrightness else { return }
        var value: Float = 0
        guard get(CGMainDisplayID(), &value) == 0 else { return }
        defer { lastBrightness = value }
        guard lastBrightness >= 0 else { return }
        let step = abs(value - lastBrightness)
        let showing = IslandModel.shared.hud?.kind == .brightness
        // Brightness keys jump in 1/16 steps; auto-brightness drifts slowly and is ignored.
        if step >= 0.03 || (showing && step > 0.002) {
            IslandModel.shared.showHUD(HUDInfo(kind: .brightness, value: Double(value), muted: false))
        }
    }
}

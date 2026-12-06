import AppKit

// Island: a Dynamic Island for the Mac's notch (or the top of the screen on
// Macs without one). No Dock icon; it lives in the notch and the menu bar.
let app = NSApplication.shared
let delegate = AppDelegate()
app.delegate = delegate
app.setActivationPolicy(.accessory)
app.run()

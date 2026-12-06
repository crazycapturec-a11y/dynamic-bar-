import AppKit

/**
 * Auto update, like the phone app: on launch (and every few hours) Island asks
 * GitHub for the newest mac-v release, downloads it quietly, then shows an
 * Install banner in the island. One click swaps the app and reopens it.
 */
final class Updater {
    static let shared = Updater()
    private let repo = "crazycapturec-a11y/dynamic-bar-"
    private var timer: Timer?
    private var downloading = false
    private var zip: URL?
    private var announced: String?
    /** Shown in Settings. */
    private(set) var status = ""

    static var currentVersion: String {
        Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "0"
    }

    func start() {
        DispatchQueue.main.asyncAfter(deadline: .now() + 8) { self.check(manual: false) }
        timer = Timer.scheduledTimer(withTimeInterval: 6 * 3600, repeats: true) { [weak self] _ in
            self?.check(manual: false)
        }
    }

    /** "1.10" > "1.9": compares the numbers one by one. */
    static func isNewer(_ a: String, than b: String) -> Bool {
        let x = a.split(separator: ".").map { Int($0) ?? 0 }
        let y = b.split(separator: ".").map { Int($0) ?? 0 }
        for i in 0..<max(x.count, y.count) {
            let p = i < x.count ? x[i] : 0
            let q = i < y.count ? y[i] : 0
            if p != q { return p > q }
        }
        return false
    }

    func check(manual: Bool) {
        guard manual || Prefs.shared.autoUpdate, !downloading else { return }
        setStatus("Checking for updates…")
        guard let url = URL(string: "https://api.github.com/repos/\(repo)/releases?per_page=50") else { return }
        var request = URLRequest(url: url)
        request.setValue("application/vnd.github+json", forHTTPHeaderField: "Accept")
        request.setValue("Island-mac", forHTTPHeaderField: "User-Agent")
        URLSession.shared.dataTask(with: request) { data, _, _ in
            guard let data, let releases = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]] else {
                DispatchQueue.main.async { self.setStatus("Couldn't reach GitHub. Try again later.") }
                return
            }
            let versions = releases.compactMap { release -> String? in
                guard let tag = release["tag_name"] as? String, tag.hasPrefix("mac-v"),
                      release["draft"] as? Bool != true else { return nil }
                return String(tag.dropFirst("mac-v".count))
            }
            guard let newest = versions.max(by: { Self.isNewer($1, than: $0) }) else {
                DispatchQueue.main.async { self.setStatus("No Mac release found.") }
                return
            }
            DispatchQueue.main.async {
                if Self.isNewer(newest, than: Self.currentVersion) {
                    self.download(newest)
                } else {
                    self.setStatus("Island \(Self.currentVersion) is the newest version.")
                }
            }
        }.resume()
    }

    private func download(_ version: String) {
        let folder = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("Island", isDirectory: true)
        let target = folder.appendingPathComponent("Island-\(version).zip")
        if FileManager.default.fileExists(atPath: target.path) {
            ready(version, target)
            return
        }
        guard let url = URL(string: "https://github.com/\(repo)/releases/download/mac-v\(version)/Island-mac.zip") else { return }
        downloading = true
        setStatus("Downloading Island \(version)…")
        URLSession.shared.downloadTask(with: url) { file, response, _ in
            var saved: URL?
            if let file, (response as? HTTPURLResponse)?.statusCode == 200 {
                try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
                try? FileManager.default.removeItem(at: target)
                if (try? FileManager.default.moveItem(at: file, to: target)) != nil { saved = target }
            }
            DispatchQueue.main.async {
                self.downloading = false
                if let saved {
                    self.ready(version, saved)
                } else {
                    self.setStatus("The download didn't finish. Island will try again later.")
                }
            }
        }.resume()
    }

    private func ready(_ version: String, _ file: URL) {
        zip = file
        setStatus("Island \(version) is ready to install.")
        let model = IslandModel.shared
        model.updateReady = version
        guard announced != version else { return }
        announced = version
        model.showNotice(NoticeInfo(
            app: "Update", title: "Island \(version) is ready",
            body: "Click to install. Island reopens in a few seconds.",
            icon: NSApp.applicationIconImage, accent: authGreen, element: nil,
            action: { Updater.shared.install() }
        ))
    }

    /** Swaps in the downloaded app and reopens it; the little script outlives Island. */
    func install() {
        guard let zip, FileManager.default.fileExists(atPath: zip.path) else {
            (NSApp.delegate as? AppDelegate)?.update()
            return
        }
        var app = Bundle.main.bundlePath
        if !app.hasSuffix(".app") { app = "/Applications/Island.app" }
        let pid = ProcessInfo.processInfo.processIdentifier
        let script = """
        while kill -0 \(pid) 2>/dev/null; do sleep 0.2; done
        tmp=$(mktemp -d)
        ditto -x -k "$ZIP" "$tmp" || { open "$APP"; exit 1; }
        new=$(find "$tmp" -maxdepth 2 -name '*.app' -type d | head -1)
        [ -n "$new" ] || { open "$APP"; exit 1; }
        rm -rf "$APP"
        mv "$new" "$APP"
        xattr -cr "$APP" 2>/dev/null
        rm -rf "$tmp" "$ZIP"
        open "$APP"
        """
        let task = Process()
        task.executableURL = URL(fileURLWithPath: "/bin/bash")
        task.arguments = ["-c", script]
        task.environment = ["ZIP": zip.path, "APP": app, "PATH": "/usr/bin:/bin:/usr/sbin:/sbin"]
        task.standardOutput = FileHandle.nullDevice
        task.standardError = FileHandle.nullDevice
        do {
            try task.run()
            NSApp.terminate(nil)
        } catch {
            (NSApp.delegate as? AppDelegate)?.update()
        }
    }

    private func setStatus(_ text: String) {
        status = text
        NotificationCenter.default.post(name: Self.statusChanged, object: nil)
    }

    static let statusChanged = Notification.Name("IslandUpdaterStatus")
}

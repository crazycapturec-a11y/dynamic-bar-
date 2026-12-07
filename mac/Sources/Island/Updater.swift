import AppKit
import CryptoKit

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
            // Newest mac-v release that publishes both the zip and its checksum.
            var newest: (version: String, zip: String, checksum: String)?
            for release in releases {
                guard let tag = release["tag_name"] as? String, tag.hasPrefix("mac-v"),
                      release["draft"] as? Bool != true,
                      release["prerelease"] as? Bool != true,
                      let assets = release["assets"] as? [[String: Any]] else { continue }
                var byName: [String: String] = [:]
                for asset in assets {
                    if let name = asset["name"] as? String,
                       let href = asset["browser_download_url"] as? String {
                        byName[name] = href
                    }
                }
                guard let zip = byName["Island-mac.zip"],
                      let checksum = byName["Island-mac.zip.sha256"] else { continue }
                let version = String(tag.dropFirst("mac-v".count))
                if newest == nil || Self.isNewer(version, than: newest!.version) {
                    newest = (version, zip, checksum)
                }
            }
            DispatchQueue.main.async {
                guard let newest else {
                    self.setStatus("No Mac release found.")
                    return
                }
                if Self.isNewer(newest.version, than: Self.currentVersion) {
                    self.download(newest.version, zipURL: newest.zip, checksumURL: newest.checksum)
                } else {
                    self.setStatus("Island \(Self.currentVersion) is the newest version.")
                }
            }
        }.resume()
    }

    private func download(_ version: String, zipURL: String, checksumURL: String) {
        let folder = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("Island", isDirectory: true)
        let target = folder.appendingPathComponent("Island-\(version).zip")
        if FileManager.default.fileExists(atPath: target.path) {
            ready(version, target)
            return
        }
        guard let url = URL(string: zipURL), let checksum = URL(string: checksumURL) else { return }
        downloading = true
        setStatus("Downloading Island \(version)…")
        // The published SHA-256 comes first; the zip is only kept when it matches.
        // This updater replaces /Applications/Island.app, so an unverified
        // download would be arbitrary code execution with the user's blessing.
        URLSession.shared.dataTask(with: checksum) { data, _, _ in
            let expected = data.flatMap { String(data: $0, encoding: .utf8) }?
                .trimmingCharacters(in: .whitespacesAndNewlines)
                .lowercased()
            guard let expected, expected.count == 64 else {
                DispatchQueue.main.async {
                    self.downloading = false
                    self.setStatus("The update could not be verified. Island will try again later.")
                }
                return
            }
            URLSession.shared.downloadTask(with: url) { file, response, _ in
                var saved: URL?
                if let file, (response as? HTTPURLResponse)?.statusCode == 200 {
                    try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
                    if Self.sha256(of: file) == expected {
                        try? FileManager.default.removeItem(at: target)
                        if (try? FileManager.default.moveItem(at: file, to: target)) != nil { saved = target }
                    } else {
                        try? FileManager.default.removeItem(at: file)
                    }
                }
                DispatchQueue.main.async {
                    self.downloading = false
                    if let saved {
                        self.ready(version, saved)
                    } else {
                        self.setStatus("The download did not finish, or did not match its checksum.")
                    }
                }
            }.resume()
        }.resume()
    }

    /** SHA-256 of a file as lowercase hex, the same form as `shasum -a 256`. */
    private static func sha256(of url: URL) -> String? {
        guard let handle = try? FileHandle(forReadingFrom: url) else { return nil }
        defer { try? handle.close() }
        var hasher = SHA256()
        while true {
            guard let chunk = try? handle.read(upToCount: 1 << 20), !chunk.isEmpty else { break }
            hasher.update(data: chunk)
        }
        return hasher.finalize().map { String(format: "%02x", $0) }.joined()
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

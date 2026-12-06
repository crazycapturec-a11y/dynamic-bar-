import AppKit
import AVFoundation
import SwiftUI
import UniformTypeIdentifiers

enum BackgroundKind: Int, CaseIterable, Identifiable {
    case off, artwork, media
    var id: Int { rawValue }
    var label: String {
        switch self {
        case .off: return "None"
        case .artwork: return "Song artwork"
        case .media: return "Image or video"
        }
    }
}

enum BackgroundWhen: Int, CaseIterable, Identifiable {
    case open, always
    var id: Int { rawValue }
    var label: String { self == .open ? "When open" : "Always" }
}

/**
 * The picture or video behind the island's content. The chosen file is copied
 * into Application Support, so moving or deleting the original doesn't break it.
 */
final class BackgroundStore: ObservableObject {
    static let shared = BackgroundStore()

    @Published private(set) var image: NSImage?
    @Published private(set) var player: AVQueuePlayer?
    private var looper: AVPlayerLooper?
    private var viewers = 0

    private var folder: URL {
        let base = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        return base.appendingPathComponent("Island", isDirectory: true)
    }

    private init() {
        load()
    }

    var hasMedia: Bool { image != nil || player != nil }
    var isVideo: Bool { player != nil }

    static func isVideo(_ url: URL) -> Bool {
        guard let type = UTType(filenameExtension: url.pathExtension.lowercased()) else { return false }
        return type.conforms(to: .movie) || type.conforms(to: .video)
    }

    /** Asks for a picture, GIF or video and makes it the background. */
    func choose() {
        let panel = NSOpenPanel()
        panel.title = "Choose an island background"
        panel.allowedContentTypes = [.image, .movie, .gif]
        panel.allowsMultipleSelection = false
        panel.canChooseDirectories = false
        NSApp.activate(ignoringOtherApps: true)
        guard panel.runModal() == .OK, let url = panel.url else { return }
        set(url)
    }

    func set(_ source: URL) {
        let fm = FileManager.default
        do {
            try fm.createDirectory(at: folder, withIntermediateDirectories: true)
            for old in (try? fm.contentsOfDirectory(at: folder, includingPropertiesForKeys: nil)) ?? []
            where old.lastPathComponent.hasPrefix("background") {
                try? fm.removeItem(at: old)
            }
            let ext = source.pathExtension.isEmpty ? "dat" : source.pathExtension.lowercased()
            // A new name each time so nothing caches the old file.
            let target = folder.appendingPathComponent("background-\(Int(Date().timeIntervalSince1970)).\(ext)")
            try fm.copyItem(at: source, to: target)
            Prefs.shared.backgroundPath = target.path
            Prefs.shared.backgroundKind = .media
            load()
        } catch {
            let alert = NSAlert()
            alert.messageText = "Couldn't use that file"
            alert.informativeText = error.localizedDescription
            alert.runModal()
        }
    }

    func clear() {
        let path = Prefs.shared.backgroundPath
        if !path.isEmpty { try? FileManager.default.removeItem(atPath: path) }
        Prefs.shared.backgroundPath = ""
        if Prefs.shared.backgroundKind == .media { Prefs.shared.backgroundKind = .off }
        load()
    }

    private func load() {
        player?.pause()
        player = nil
        looper = nil
        image = nil
        let path = Prefs.shared.backgroundPath
        guard !path.isEmpty, FileManager.default.fileExists(atPath: path) else { return }
        let url = URL(fileURLWithPath: path)
        if Self.isVideo(url) {
            let item = AVPlayerItem(url: url)
            let queue = AVQueuePlayer()
            queue.isMuted = true
            queue.preventsDisplaySleepDuringVideoPlayback = false
            looper = AVPlayerLooper(player: queue, templateItem: item)
            player = queue
            if viewers > 0 { queue.play() }
        } else {
            image = NSImage(contentsOf: url)
        }
    }

    /** The video only plays while some island or preview is showing it. */
    func viewerAppeared() {
        viewers += 1
        player?.play()
    }

    func viewerDisappeared() {
        viewers = max(0, viewers - 1)
        if viewers == 0 { player?.pause() }
    }
}

/** What goes behind the island's content: blurred artwork, a picture/GIF or a looping video, dimmed. */
struct IslandBackdrop: View {
    @ObservedObject private var prefs = Prefs.shared
    @ObservedObject private var store = BackgroundStore.shared
    @ObservedObject private var model = IslandModel.shared

    var body: some View {
        ZStack {
            switch prefs.backgroundKind {
            case .off:
                EmptyView()
            case .artwork:
                if let art = model.nowPlaying?.artwork {
                    Image(nsImage: art)
                        .resizable()
                        .aspectRatio(contentMode: .fill)
                        .blur(radius: 26)
                        .saturation(1.4)
                        .scaleEffect(1.3)
                    Color.black.opacity(prefs.backgroundDim)
                }
            case .media:
                if let player = store.player {
                    VideoLayerView(player: player)
                    Color.black.opacity(prefs.backgroundDim)
                } else if let image = store.image {
                    FillImageView(image: image)
                    Color.black.opacity(prefs.backgroundDim)
                }
            }
        }
        .allowsHitTesting(false)
    }

    /** Whether there is anything to draw for the current settings. */
    static func visible(prefs: Prefs, store: BackgroundStore, model: IslandModel) -> Bool {
        switch prefs.backgroundKind {
        case .off: return false
        case .artwork: return model.nowPlaying?.artwork != nil
        case .media: return store.hasMedia
        }
    }
}

/** Looping, muted video that fills its frame. */
struct VideoLayerView: NSViewRepresentable {
    let player: AVPlayer

    final class PlayerView: NSView {
        let playerLayer = AVPlayerLayer()

        override init(frame: NSRect) {
            super.init(frame: frame)
            wantsLayer = true
            playerLayer.videoGravity = .resizeAspectFill
            layer?.addSublayer(playerLayer)
        }

        required init?(coder: NSCoder) { nil }

        override func layout() {
            super.layout()
            CATransaction.begin()
            CATransaction.setDisableActions(true)
            playerLayer.frame = bounds
            CATransaction.commit()
        }

        override func hitTest(_ point: NSPoint) -> NSView? { nil }

        override func viewDidMoveToWindow() {
            super.viewDidMoveToWindow()
            if window != nil { BackgroundStore.shared.viewerAppeared() } else { BackgroundStore.shared.viewerDisappeared() }
        }
    }

    func makeNSView(context: Context) -> PlayerView {
        let view = PlayerView()
        view.playerLayer.player = player
        return view
    }

    func updateNSView(_ view: PlayerView, context: Context) {
        if view.playerLayer.player !== player { view.playerLayer.player = player }
    }
}

/** A picture (animated GIFs keep playing) scaled to fill its frame, cropping the edges. */
struct FillImageView: NSViewRepresentable {
    let image: NSImage

    final class FillView: NSView {
        let imageView = NSImageView()

        override init(frame: NSRect) {
            super.init(frame: frame)
            wantsLayer = true
            layer?.masksToBounds = true
            imageView.imageScaling = .scaleAxesIndependently
            imageView.animates = true
            imageView.isEditable = false
            addSubview(imageView)
        }

        required init?(coder: NSCoder) { nil }

        override func layout() {
            super.layout()
            guard let size = imageView.image?.size, size.width > 0, size.height > 0,
                  bounds.width > 0, bounds.height > 0 else {
                imageView.frame = bounds
                return
            }
            let scale = max(bounds.width / size.width, bounds.height / size.height)
            let w = size.width * scale
            let h = size.height * scale
            imageView.frame = NSRect(x: (bounds.width - w) / 2, y: (bounds.height - h) / 2, width: w, height: h)
        }

        override func hitTest(_ point: NSPoint) -> NSView? { nil }
    }

    func makeNSView(context: Context) -> FillView {
        let view = FillView()
        view.imageView.image = image
        return view
    }

    func updateNSView(_ view: FillView, context: Context) {
        if view.imageView.image !== image {
            view.imageView.image = image
            view.needsLayout = true
        }
    }
}

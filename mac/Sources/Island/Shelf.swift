import AppKit
import UniformTypeIdentifiers

/** Files dropped on the notch wait here until you drag them somewhere else or AirDrop them. */
enum Shelf {
    static func accept(_ providers: [NSItemProvider]) -> Bool {
        var accepted = false
        for provider in providers where provider.hasItemConformingToTypeIdentifier(UTType.fileURL.identifier) {
            accepted = true
            provider.loadItem(forTypeIdentifier: UTType.fileURL.identifier, options: nil) { item, _ in
                var url: URL?
                if let data = item as? Data {
                    url = URL(dataRepresentation: data, relativeTo: nil)
                } else if let direct = item as? URL {
                    url = direct
                }
                guard let file = url else { return }
                DispatchQueue.main.async {
                    let model = IslandModel.shared
                    if !model.shelf.contains(file) { model.shelf.append(file) }
                }
            }
        }
        return accepted
    }

    static func airDrop(_ urls: [URL]) {
        guard !urls.isEmpty else { return }
        NSSharingService(named: .sendViaAirDrop)?.perform(withItems: urls)
    }

    static func remove(_ url: URL) {
        IslandModel.shared.shelf.removeAll { $0 == url }
    }
}

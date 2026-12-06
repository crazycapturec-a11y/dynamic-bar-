import EventKit
import SwiftUI

/** Your next calendar event, shown when the island opens. */
final class CalendarWatcher {
    static let shared = CalendarWatcher()
    private let store = EKEventStore()
    private var timer: Timer?
    private var started = false

    func start() {
        guard Prefs.shared.calendar, !started else { return }
        started = true
        let done: (Bool) -> Void = { granted in
            guard granted else { return }
            DispatchQueue.main.async { self.refresh() }
        }
        if #available(macOS 14.0, *) {
            store.requestFullAccessToEvents { granted, _ in done(granted) }
        } else {
            store.requestAccess(to: .event) { granted, _ in done(granted) }
        }
        NotificationCenter.default.addObserver(forName: .EKEventStoreChanged, object: store, queue: .main) { [weak self] _ in
            self?.refresh()
        }
        timer = Timer.scheduledTimer(withTimeInterval: 60, repeats: true) { [weak self] _ in self?.refresh() }
    }

    func refresh() {
        guard Prefs.shared.calendar else {
            IslandModel.shared.nextEvent = nil
            return
        }
        let now = Date()
        let predicate = store.predicateForEvents(withStart: now, end: now.addingTimeInterval(2 * 24 * 3600), calendars: nil)
        let next = store.events(matching: predicate)
            .filter { !$0.isAllDay && $0.endDate > now }
            .sorted { $0.startDate < $1.startDate }
            .first
        IslandModel.shared.nextEvent = next.map { event in
            EventInfo(
                title: event.title ?? "Event",
                start: event.startDate,
                end: event.endDate,
                color: Color(nsColor: event.calendar?.color ?? .systemRed)
            )
        }
    }
}

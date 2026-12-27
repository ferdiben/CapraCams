import Combine
import Foundation

final class CamLayout: ObservableObject {
    static let shared = CamLayout()

    enum Kind: String, CaseIterable {
        case webcams = "WEBCAMS"
        case live = "LIVE"
    }

    struct Layout: Equatable {
        var order: [String] = []
        var disabled: Set<String> = []
    }

    @Published private(set) var layouts: [Kind: Layout]

    private init() {
        let defaults = UserDefaults.standard
        layouts = Dictionary(uniqueKeysWithValues: Kind.allCases.map { ($0, Self.read($0, defaults)) })
    }

    func ordered<T>(_ kind: Kind, _ items: [T], id: (T) -> String) -> [T] {
        let order = layouts[kind]?.order ?? []
        var rank: [String: Int] = [:]
        for (index, key) in order.enumerated() {
            rank[key] = index
        }
        return items.enumerated().sorted { a, b in
            let ra = rank[id(a.element)] ?? Int.max
            let rb = rank[id(b.element)] ?? Int.max
            return ra != rb ? ra < rb : a.offset < b.offset
        }.map(\.element)
    }

    func visible<T>(_ kind: Kind, _ items: [T], id: (T) -> String) -> [T] {
        let disabled = disabledIds(kind)
        return ordered(kind, items, id: id).filter { !disabled.contains(id($0)) }
    }

    func disabledIds(_ kind: Kind) -> Set<String> {
        layouts[kind]?.disabled ?? []
    }

    func isEnabled(_ kind: Kind, id: String) -> Bool {
        !disabledIds(kind).contains(id)
    }

    func save(_ kind: Kind, ids: [String], disabled: Set<String>) {
        layouts[kind] = Layout(order: ids, disabled: disabled)
        let defaults = UserDefaults.standard
        defaults.set(ids.joined(separator: ","), forKey: Self.orderKey(kind))
        defaults.set(Array(disabled), forKey: Self.disabledKey(kind))
    }

    private static func read(_ kind: Kind, _ defaults: UserDefaults) -> Layout {
        let order = (defaults.string(forKey: orderKey(kind)) ?? "")
            .split(separator: ",")
            .map(String.init)
            .filter { !$0.isEmpty }
        let disabled = Set(defaults.stringArray(forKey: disabledKey(kind)) ?? [])
        return Layout(order: order, disabled: disabled)
    }

    private static func orderKey(_ kind: Kind) -> String { "cam_layout.order_" + kind.rawValue }
    private static func disabledKey(_ kind: Kind) -> String { "cam_layout.disabled_" + kind.rawValue }
}

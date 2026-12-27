import SwiftUI

private struct CamRow: Identifiable {
    let id: String
    let title: String
    let subtitle: String
}

struct CamSettingsView: View {
    @Environment(\.dismiss) private var dismiss
    @ObservedObject private var layout = CamLayout.shared
    @State private var editMode: EditMode = .active

    private let webcamItems: [CamRow] = WebcamSources.all.map {
        CamRow(id: $0.id, title: $0.name, subtitle: $0.source)
    }
    private let liveItems: [CamRow] = LiveStreamRepository.catalog.map {
        CamRow(id: $0.id, title: $0.title, subtitle: $0.subtitle)
    }

    var body: some View {
        NavigationStack {
            List {
                section(kind: .webcams, title: "Webcam", allItems: webcamItems)
                section(kind: .live, title: "Dirette Live", allItems: liveItems)
            }
            .listStyle(.insetGrouped)
            .scrollContentBackground(.hidden)
            .background(Color.cam(0xE3EBF6))
            .environment(\.editMode, $editMode)
            .navigationTitle("Impostazioni")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button("Chiudi") { dismiss() }
                }
            }
        }
    }

    private func section(kind: CamLayout.Kind, title: String, allItems: [CamRow]) -> some View {
        let rows = CamLayout.shared.ordered(kind, allItems) { $0.id }
        return Section {
            ForEach(rows) { row in
                HStack(spacing: 10) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(row.title)
                            .font(.body.weight(.semibold))
                            .foregroundColor(Color.cam(0x1A3147))
                            .lineLimit(1)
                        Text(row.subtitle)
                            .font(.caption)
                            .foregroundColor(Color.cam(0x5D7388))
                            .lineLimit(1)
                    }
                    Spacer(minLength: 8)
                    Toggle("", isOn: Binding(
                        get: { !CamLayout.shared.disabledIds(kind).contains(row.id) },
                        set: { enabled in
                            var disabled = CamLayout.shared.disabledIds(kind)
                            if enabled {
                                disabled.remove(row.id)
                            } else {
                                disabled.insert(row.id)
                            }
                            let ids = rows.map { $0.id }
                            CamLayout.shared.save(kind, ids: ids, disabled: disabled)
                        }
                    ))
                    .labelsHidden()
                    .tint(Color.cam(0x5D8EC1))
                }
                .listRowBackground(Color.white)
            }
            .onMove { source, destination in
                var ids = rows.map { $0.id }
                ids.move(fromOffsets: source, toOffset: destination)
                CamLayout.shared.save(kind, ids: ids, disabled: CamLayout.shared.disabledIds(kind))
            }
        } header: {
            Text(title)
                .font(.headline)
                .foregroundColor(Color.cam(0x1A3147))
                .textCase(nil)
        }
    }
}

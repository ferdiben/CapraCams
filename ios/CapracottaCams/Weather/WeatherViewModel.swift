import Foundation

@MainActor
final class WeatherViewModel: ObservableObject {
    @Published private(set) var state = WeatherUiState()

    func run() async {
        while !Task.isCancelled {
            await load(isManualRefresh: false)
            try? await Task.sleep(nanoseconds: 15 * 60 * 1_000_000_000)
        }
    }

    func refresh() async {
        await load(isManualRefresh: true)
    }

    private func load(isManualRefresh: Bool) async {
        state.loading = state.data == nil
        state.isRefreshing = isManualRefresh && state.data != nil
        if state.data == nil {
            state.error = nil
        }

        do {
            let weather = try await WeatherRepository.fetchCapracottaWeather()
            state = WeatherUiState(data: weather, loading: false, isRefreshing: false, error: nil)
        } catch where Task.isCancelled {
            state.loading = false
            state.isRefreshing = false
        } catch {
            state.loading = false
            state.isRefreshing = false
            let message = error.localizedDescription
            state.error = message.isEmpty ? "Impossibile caricare il meteo" : message
        }
    }
}

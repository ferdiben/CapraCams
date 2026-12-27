import Foundation

enum LiveStreamRepository {
    static let catalog: [LiveStream] = [
        LiveStream(
            id: "meteo2-falconi",
            title: "Piazza Falconi · Live",
            subtitle: "1.421 m s.l.m. · Capracotta centro",
            source: "meteo2.it",
            label: "Piazza Falconi",
            posterURL: URL(string: "https://player.meteo2.it/thumb/capracotta-falconi.jpg")!,
            playlistURL: URL(string: "https://player.meteo2.it/hls-clean/webcam7-clean.m3u8")!,
            referer: nil,
            timelapseWebcamId: "falconi"
        ),
        LiveStream(
            id: "meteo2-santantonio",
            title: "Sant'Antonio · Live",
            subtitle: "1.421 m s.l.m. · Capracotta centro",
            source: "meteo2.it",
            label: "Sant'Antonio",
            posterURL: URL(string: "https://player.meteo2.it/thumb/capracotta-santantonio.jpg")!,
            playlistURL: URL(string: "https://player.meteo2.it/hls-clean/webcam8-clean.m3u8")!,
            referer: nil,
            timelapseWebcamId: "santantonio"
        ),
        LiveStream(
            id: "turismometeo-prato-gentile",
            title: "Prato Gentile · Turismometeo",
            subtitle: "1.573 m s.l.m. · Piste da fondo · Stream video",
            source: "turismometeo.it",
            label: "Prato Gentile",
            posterURL: URL(string: "https://streaming-02.dyndns.org/hls/pratogentile.jpg")!,
            playlistURL: URL(string: "https://streaming-02.dyndns.org/hls/pratogentile.m3u8")!,
            referer: "https://www.turismometeo.it/",
            timelapseWebcamId: "prato-gentile"
        ),
        LiveStream(
            id: "turismometeo-prato-gentile-piste",
            title: "Prato Gentile · Piste da fondo",
            subtitle: "1.573 m s.l.m. · Piste e bosco · Stream video",
            source: "turismometeo.it",
            label: "Piste e bosco",
            posterURL: URL(string: "https://streaming-02.dyndns.org/hls/pratogentile2.jpg")!,
            playlistURL: URL(string: "https://streaming-02.dyndns.org/hls/pratogentile2.m3u8")!,
            referer: "https://www.turismometeo.it/",
            timelapseWebcamId: "prato-gentile-piste"
        ),
    ]
}

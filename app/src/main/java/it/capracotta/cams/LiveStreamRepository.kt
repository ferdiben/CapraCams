package it.capracotta.cams

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup

object LiveStreamRepository {
    private const val METEO2_CAPRACOTTA_PAGE = "https://www.meteo2.it/webcam-capracotta/"

    val all: List<LiveWebcam> = listOf(
        LiveWebcam(
            id = "meteo2-falconi",
            title = "Piazza Falconi · Live",
            subtitle = "1.421 m s.l.m. · Capracotta centro",
            source = "meteo2.it",
            views = listOf(
                LiveViewOption(
                    id = "capracotta-falconi",
                    label = "Piazza Falconi",
                    directStreamUrl = "https://player.meteo2.it/hls-clean/webcam7-clean.m3u8",
                    posterUrl = "https://player.meteo2.it/thumb/capracotta-falconi.jpg",
                ),
            ),
        ),
        LiveWebcam(
            id = "meteo2-santantonio",
            title = "Sant'Antonio · Live",
            subtitle = "1.421 m s.l.m. · Capracotta centro",
            source = "meteo2.it",
            views = listOf(
                LiveViewOption(
                    id = "capracotta-santantonio",
                    label = "Sant'Antonio",
                    directStreamUrl = "https://player.meteo2.it/hls-clean/webcam8-clean.m3u8",
                    posterUrl = "https://player.meteo2.it/thumb/capracotta-santantonio.jpg",
                ),
            ),
        ),
        LiveWebcam(
            id = "turismometeo-prato-gentile",
            title = "Prato Gentile · Turismometeo",
            subtitle = "1.573 m s.l.m. · Piste da fondo · Stream video",
            source = "turismometeo.it",
            views = listOf(
                LiveViewOption(
                    id = "prato-gentile-tm",
                    label = "Prato Gentile",
                    directStreamUrl = "https://streaming-02.dyndns.org/hls/pratogentile.m3u8",
                    posterUrl = "https://streaming-02.dyndns.org/hls/pratogentile.jpg",
                    referrer = "https://www.turismometeo.it/",
                ),
            ),
        ),
        LiveWebcam(
            id = "turismometeo-prato-gentile-piste",
            title = "Prato Gentile · Piste da fondo",
            subtitle = "1.573 m s.l.m. · Piste e bosco · Stream video",
            source = "turismometeo.it",
            views = listOf(
                LiveViewOption(
                    id = "prato-gentile-piste-tm",
                    label = "Piste e bosco",
                    directStreamUrl = "https://streaming-02.dyndns.org/hls/pratogentile2.m3u8",
                    posterUrl = "https://streaming-02.dyndns.org/hls/pratogentile2.jpg",
                    referrer = "https://www.turismometeo.it/",
                ),
            ),
        ),
    )

    val catalog: List<LiveWebcam>
        get() = all.sortedByDescending { it.isActive }

    suspend fun resolveStreamUrl(view: LiveViewOption): String = withContext(Dispatchers.IO) {
        view.directStreamUrl?.let { return@withContext it }

        val pageUrl = view.scrapePageUrl ?: error("URL sorgente live non configurato")
        val referrer = when {
            pageUrl.contains("turismometeo.it") -> pageUrl
            else -> METEO2_CAPRACOTTA_PAGE
        }
        val doc = Jsoup.connect(pageUrl)
            .userAgent(WebcamScraper.USER_AGENT)
            .referrer(referrer)
            .timeout(15_000)
            .get()

        val sourceFromTag = doc.selectFirst("video source[src*=m3u8], source[src*=m3u8], a[href*=m3u8]")
            ?.absUrl("src")
            ?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("a[href*=m3u8]")?.absUrl("href")?.takeIf { it.isNotBlank() }

        if (sourceFromTag != null) {
            return@withContext sourceFromTag
        }

        val regexMatch = Regex("""https?://[^\s"'<>]+\.m3u8[^\s"'<>]*""")
            .find(doc.html())
            ?.value

        regexMatch ?: error("Flusso live non disponibile al momento")
    }
}

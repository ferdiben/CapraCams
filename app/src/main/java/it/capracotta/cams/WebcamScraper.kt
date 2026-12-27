package it.capracotta.cams

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup

object WebcamScraper {
    const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/124.0 Mobile Safari/537.36"

    /** Restituisce l'URL assoluto dell'immagine della webcam. */
    suspend fun resolveImageUrl(w: Webcam): String = withContext(Dispatchers.IO) {
        w.directImageUrl?.let { return@withContext it }

        val doc = Jsoup.connect(w.pageUrl)
            .userAgent(USER_AGENT)
            .timeout(15_000)
            .get()

        val fromSelector = w.imageSelector
            ?.let { doc.selectFirst(it) }
            ?.absUrl("src")
            ?.takeIf { it.isNotBlank() }

        fromSelector
            ?: doc.selectFirst("meta[property=og:image]")?.absUrl("content")?.takeIf { it.isNotBlank() }
            ?: error("Immagine non trovata nella pagina")
    }

    /** Aggiunge un parametro per evitare che la cache restituisca un'immagine vecchia. */
    fun bust(url: String, stamp: Long): String =
        url + (if ('?' in url) "&" else "?") + "t=" + stamp
}

package it.capracotta.cams

/**
 * Descrive una webcam.
 * - [directImageUrl]: se l'URL dell'immagine è stabile, si usa direttamente (nessuno scraping).
 * - [imageSelector]: selettore CSS (Jsoup) per trovare l'<img> nella [pageUrl].
 *   Se non trova nulla, si ripiega su <meta property="og:image">.
 * - [liveStreamUrl]: se presente, l'immagine viene estratta da un fotogramma del flusso HLS live.
 */
data class Webcam(
    val id: String,
    val name: String,
    val source: String,
    val pageUrl: String,
    val directImageUrl: String? = null,
    val imageSelector: String? = null,
    val liveStreamUrl: String? = null,
    val liveStreamReferrer: String? = null,
)

data class WebcamState(
    val webcam: Webcam,
    val imageUrl: String? = null,
    val loading: Boolean = true,
    val error: String? = null,
    val updatedAt: Long = 0L,
)

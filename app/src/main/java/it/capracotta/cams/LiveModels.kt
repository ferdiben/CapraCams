package it.capracotta.cams

data class LiveViewOption(
    val id: String,
    val label: String,
    val directStreamUrl: String?,
    val posterUrl: String,
    val scrapePageUrl: String? = null,
    val referrer: String? = null,
)

data class LiveWebcam(
    val id: String,
    val title: String,
    val subtitle: String,
    val source: String,
    val views: List<LiveViewOption>,
    val isActive: Boolean = true,
)

data class LiveWebcamState(
    val webcam: LiveWebcam,
    val selectedViewIndex: Int = 0,
    val streamUrl: String? = null,
    val loading: Boolean = true,
    val error: String? = null,
    val updatedAt: Long = 0L,
) {
    val activeView: LiveViewOption
        get() = webcam.views[selectedViewIndex.coerceIn(0, webcam.views.lastIndex)]
}

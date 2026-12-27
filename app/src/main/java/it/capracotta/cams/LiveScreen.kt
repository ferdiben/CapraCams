@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package it.capracotta.cams

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.view.TextureView
import android.view.ViewGroup
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AccessAlarm
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Timelapse
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import coil.compose.AsyncImage
import coil.request.ImageRequest
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveScreen(
    liveCams: List<LiveWebcamState>,
    isRefreshing: Boolean,
    onRefreshAll: () -> Unit,
    onRefreshCam: (String) -> Unit,
    onScheduleTimelapse: (webcamId: String, webcamName: String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    var fullscreenCamId by remember { mutableStateOf<String?>(null) }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefreshAll,
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFE3EBF6)),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(liveCams, key = { it.webcam.id }) { camState ->
                val context = LocalContext.current
                val viewIdx = camState.selectedViewIndex
                val schedWebcamId = timelapseWebcamIdForLive(camState.webcam.id)
                val schedWebcamName = schedWebcamId?.let { id ->
                    WebcamSources.all.firstOrNull { it.id == id }?.name
                        ?: camState.webcam.views[viewIdx].label
                }
                LiveWebcamCard(
                    state = camState,
                    pauseBecauseFullscreen = fullscreenCamId != null,
                    onReload = { onRefreshCam(camState.webcam.id) },
                    onFullscreen = { fullscreenCamId = camState.webcam.id },
                    onScheduleTimelapse = {
                        if (schedWebcamId == null) {
                            Toast.makeText(
                                context,
                                "Timelapse non disponibile per questa inquadratura",
                                Toast.LENGTH_SHORT,
                            ).show()
                        } else {
                            onScheduleTimelapse(schedWebcamId, schedWebcamName ?: camState.webcam.title)
                        }
                    },
                )
            }
        }
    }

    val activeIndex = liveCams.indexOfFirst { it.webcam.id == fullscreenCamId }
    val activeFullscreen = liveCams.getOrNull(activeIndex)
    if (activeFullscreen != null) {
        val fsSchedWebcamId = timelapseWebcamIdForLive(activeFullscreen.webcam.id)
        val fsSchedWebcamName = fsSchedWebcamId?.let { id ->
            WebcamSources.all.firstOrNull { it.id == id }?.name
                ?: activeFullscreen.webcam.title
        }
        val context = LocalContext.current
        LiveFullscreenDialog(
            state = activeFullscreen,
            hasPrevious = activeIndex > 0,
            hasNext = activeIndex < liveCams.lastIndex,
            onPrevious = { fullscreenCamId = liveCams[activeIndex - 1].webcam.id },
            onNext = { fullscreenCamId = liveCams[activeIndex + 1].webcam.id },
            onReload = { onRefreshCam(activeFullscreen.webcam.id) },
            onScheduleTimelapse = {
                if (fsSchedWebcamId == null) {
                    Toast.makeText(
                        context,
                        "Timelapse non disponibile per questa inquadratura",
                        Toast.LENGTH_SHORT,
                    ).show()
                } else {
                    onScheduleTimelapse(
                        fsSchedWebcamId,
                        fsSchedWebcamName ?: activeFullscreen.webcam.title,
                    )
                }
            },
            onDismiss = { fullscreenCamId = null },
        )
    }
}

@Composable
private fun LiveWebcamCard(
    state: LiveWebcamState,
    pauseBecauseFullscreen: Boolean,
    onReload: () -> Unit,
    onFullscreen: () -> Unit,
    onScheduleTimelapse: () -> Unit,
) {
    val activeView = state.activeView
    var isPlaying by remember(state.webcam.id) { mutableStateOf(true) }
    var isMuted by remember(state.webcam.id) { mutableStateOf(true) }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color(0xFFE8F0F8),
        border = BorderStroke(1.dp, Color(0xFFDCE7F5)),
        shadowElevation = 3.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                    .background(Color(0xFF102235)),
            ) {
                val streamUrl = state.streamUrl
                if (streamUrl != null && state.error == null) {
                    HlsLiveVideoPlayer(
                        streamUrl = streamUrl,
                        posterUrl = activeView.posterUrl,
                        referrerUrl = activeView.referrer,
                        playWhenReady = isPlaying && !pauseBecauseFullscreen,
                        isMuted = isMuted,
                        onError = { /* visualizzato sullo stato o gestito dal bottone ricarica */ },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(activeView.posterUrl)
                            .addHeader("User-Agent", WebcamScraper.USER_AGENT)
                            .addHeader("Referer", "https://www.meteo2.it/")
                            .build(),
                        contentDescription = activeView.label,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // Gradiente leggero in alto e in basso per leggibilità controlli
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.42f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.55f),
                                )
                            )
                        )
                )

                // Badge LIVE + vista attiva
                Surface(
                    shape = CircleShape,
                    color = if (state.error == null && state.webcam.isActive) Color(0xD9C93A3A) else Color(0xCC6B7280),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (!state.webcam.isActive) {
                                "INATTIVA · ${activeView.label}"
                            } else if (state.error == null) {
                                "LIVE · ${activeView.label}"
                            } else {
                                "OFFLINE"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                }

                // Controlli player in alto a destra
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.48f),
                    ) {
                        IconButton(
                            onClick = { isMuted = !isMuted },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = if (isMuted) {
                                    Icons.AutoMirrored.Filled.VolumeOff
                                } else {
                                    Icons.AutoMirrored.Filled.VolumeUp
                                },
                                contentDescription = if (isMuted) "Attiva audio" else "Muto",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.48f),
                    ) {
                        IconButton(
                            onClick = onReload,
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Ricarica diretta",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.48f),
                    ) {
                        IconButton(
                            onClick = onFullscreen,
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Fullscreen,
                                contentDescription = "Schermo intero",
                                tint = Color.White,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.48f),
                    ) {
                        IconButton(
                            onClick = onScheduleTimelapse,
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = "Programma timelapse",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                }

                // Stato loading o errore
                if (state.loading) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.35f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = Color.White)
                    }
                } else if (state.error != null) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        
                    ) {
                        Text(
                            text = state.error,
                            color = Color.White,
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                        )
                        Button(
                            onClick = onReload,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFD6E8FA),
                                contentColor = Color(0xFF1A3A5C),
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Riprova", fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    // Pulsante Play/Pausa compatto in basso a sinistra
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.52f),
                        onClick = { isPlaying = !isPlaying },
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "Pausa" else "Riproduci",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (isPlaying) "In diretta" else "In pausa",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            // Footer info webcam
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFE3EBF4))
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.webcam.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1A3147),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = state.webcam.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = CircleShape,
                    color = Color(0xFFDCEBFB),
                ) {
                    Text(
                        text = state.webcam.source,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF285582),
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveFullscreenDialog(
    state: LiveWebcamState,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onReload: () -> Unit,
    onScheduleTimelapse: () -> Unit,
    onDismiss: () -> Unit,
) {
    val activeView = state.activeView
    var isMuted by remember(state.webcam.id) { mutableStateOf(true) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            val streamUrl = state.streamUrl
            if (streamUrl != null && state.error == null) {
                HlsLiveVideoPlayer(
                    streamUrl = streamUrl,
                    posterUrl = activeView.posterUrl,
                    referrerUrl = activeView.referrer,
                    playWhenReady = true,
                    isMuted = isMuted,
                    onError = {},
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                AsyncImage(
                    model = activeView.posterUrl,
                    contentDescription = activeView.label,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.62f))
                    .statusBarsPadding()
                    .padding(horizontal = 6.dp, vertical = 8.dp)
                    .align(Alignment.TopCenter),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Chiudi",
                        tint = Color.White,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.webcam.title,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = state.webcam.source,
                        color = Color.White.copy(alpha = 0.78f),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                IconButton(onClick = { isMuted = !isMuted }) {
                    Icon(
                        imageVector = if (isMuted) {
                            Icons.AutoMirrored.Filled.VolumeOff
                        } else {
                            Icons.AutoMirrored.Filled.VolumeUp
                        },
                        contentDescription = "Audio",
                        tint = Color.White,
                    )
                }
                IconButton(onClick = onReload) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Ricarica",
                        tint = Color.White,
                    )
                }

                IconButton(
                    onClick = onScheduleTimelapse,
                ) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = "Programma timelapse",
                        tint = Color.White,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 40.dp),
                horizontalArrangement = Arrangement.spacedBy(32.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (hasPrevious) {
                    LiveSwitchButton(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        description = "Live precedente",
                        onClick = onPrevious,
                    )
                }
                if (hasNext) {
                    LiveSwitchButton(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        description = "Live successiva",
                        mirrored = true,
                        onClick = onNext,
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveSwitchButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    mirrored: Boolean = false,
) {
    Surface(
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.55f),
        onClick = onClick,
        modifier = modifier.size(44.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = description,
                tint = Color.White,
                modifier = Modifier
                    .size(28.dp)
                    .graphicsLayer(scaleX = if (mirrored) -1f else 1f),
            )
        }
    }
}

@OptIn(UnstableApi::class, ExperimentalFoundationApi::class)
@Composable
private fun HlsLiveVideoPlayer(
    streamUrl: String,
    posterUrl: String,
    referrerUrl: String? = null,
    playWhenReady: Boolean,
    isMuted: Boolean,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isFirstFrameRendered by remember(streamUrl) { mutableStateOf(false) }
    var isStuck by remember(streamUrl) { mutableStateOf(false) }
    var isRetrying by remember(streamUrl) { mutableStateOf(false) }
    var retryCount by remember(streamUrl) { mutableIntStateOf(0) }
    var videoAspect by remember(streamUrl) { mutableFloatStateOf(0f) }

    // Stato zoom (pinch-to-zoom, doppio tocco, pulsanti +/- e panoramica)
    var scale by remember(streamUrl) { mutableFloatStateOf(1f) }
    var offset by remember(streamUrl) { mutableStateOf(Offset.Zero) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }

    val maxZoom = 10f
    val doubleTapZoom = 3.5f

    fun clampOffset(o: Offset, s: Float): Offset {
        val maxX = boxSize.width * (s - 1f) / 2f
        val maxY = boxSize.height * (s - 1f) / 2f
        return Offset(
            o.x.coerceIn(-maxX, maxX),
            o.y.coerceIn(-maxY, maxY),
        )
    }

    fun setZoom(target: Float) {
        val next = target.coerceIn(1f, maxZoom)
        scale = next
        offset = if (next > 1.02f) clampOffset(offset, next) else Offset.Zero
    }

    // Soglie di stabilità
    val maxRetryAttempts = 5
    val baseRetryDelayMs = 3_000L
    val stuckBufferMs = 15_000L // se resta in buffering >15s, si considera bloccato

    // Referer usato per la richiesta HLS (default meteo2.it, sovrascritto per sorgenti esterne)
    val effectiveReferrer = referrerUrl ?: "https://www.meteo2.it/"

    val exoPlayer = remember(context, streamUrl, effectiveReferrer) {
        val dataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(WebcamScraper.USER_AGENT)
            .setDefaultRequestProperties(mapOf("Referer" to effectiveReferrer))
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(15_000)

        ExoPlayer.Builder(context)
            .setMediaSourceFactory(HlsMediaSource.Factory(dataSourceFactory))
            .build()
    }

    // Se il player rimane bloccato in buffering troppo a lungo, lo forziamo a ripartire
    val stuckScope = rememberCoroutineScope()
    var lastPlaybackStateChangeMs by remember(streamUrl) { mutableLongStateOf(0L) }

    fun scheduleRetry() {
        if (retryCount >= maxRetryAttempts) {
            isRetrying = false
            onError("Impossibile riprodurre il flusso dopo $maxRetryAttempts tentativi")
            return
        }
        retryCount++
        isRetrying = true
        // Backoff progressivo: 3s, 6s, 9s, 12s, 15s
        val delayMs = baseRetryDelayMs * retryCount
        stuckScope.launch {
            delay(delayMs)
            try {
                isFirstFrameRendered = false
                exoPlayer.seekToDefaultPosition()
                exoPlayer.prepare()
                exoPlayer.playWhenReady = playWhenReady
            } catch (e: Exception) {
                onError(e.localizedMessage ?: "Errore ripartenza player")
            }
        }
    }

    LaunchedEffect(streamUrl) {
        isFirstFrameRendered = false
        isStuck = false
        isRetrying = false
        retryCount = 0
        lastPlaybackStateChangeMs = System.currentTimeMillis()
        exoPlayer.setMediaItem(MediaItem.fromUri(streamUrl))
        exoPlayer.prepare()
    }

    LaunchedEffect(playWhenReady) {
        exoPlayer.playWhenReady = playWhenReady
    }

    LaunchedEffect(isMuted) {
        exoPlayer.volume = if (isMuted) 0f else 1f
    }

    DisposableEffect(exoPlayer, lifecycleOwner, stuckScope) {
        val playerListener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                isFirstFrameRendered = true
                isStuck = false
                isRetrying = false
                retryCount = 0
                lastPlaybackStateChangeMs = System.currentTimeMillis()
            }

            override fun onPlayerError(error: PlaybackException) {
                isFirstFrameRendered = false
                isStuck = true
                scheduleRetry()
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoAspect = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                }
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                // Le playlist HLS possono causare discontinuità: non è un errore, riposizioniamo
                lastPlaybackStateChangeMs = System.currentTimeMillis()
            }

            override fun onPlaybackStateChanged(@Player.State playbackState: Int) {
                when (playbackState) {
                    Player.STATE_READY -> {
                        isFirstFrameRendered = true
                        isStuck = false
                        isRetrying = false
                        retryCount = 0
                        lastPlaybackStateChangeMs = System.currentTimeMillis()
                    }
                    Player.STATE_BUFFERING -> {
                        lastPlaybackStateChangeMs = System.currentTimeMillis()
                    }
                    Player.STATE_IDLE -> {
                        // Se finisce in idle mentre dovrebbe suonare, qualcosa è andato storto
                        if (playWhenReady && exoPlayer.playbackState == Player.STATE_IDLE) {
                            scheduleRetry()
                        }
                    }
                    else -> Unit
                }
            }
        }
        exoPlayer.addListener(playerListener)

        // Watchdog: se resta in buffering oltre la soglia, forza il retry
        val watchdogJob = stuckScope.launch {
            while (true) {
                delay(2_000L)
                if (!playWhenReady || !exoPlayer.isPlaying) continue
                val now = System.currentTimeMillis()
                if (exoPlayer.playbackState == Player.STATE_BUFFERING &&
                    now - lastPlaybackStateChangeMs > stuckBufferMs &&
                    retryCount < maxRetryAttempts &&
                    !isRetrying
                ) {
                    isStuck = true
                    scheduleRetry()
                }
            }
        }

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    exoPlayer.playWhenReady = false
                }
                Lifecycle.Event.ON_RESUME -> {
                    exoPlayer.playWhenReady = playWhenReady
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        onDispose {
            watchdogJob.cancel()
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            exoPlayer.removeListener(playerListener)
            exoPlayer.release()
        }
    }

    Box(modifier = modifier) {
        val transformState = rememberTransformableState { zoomChange, panChange, _ ->
            val nextScale = (scale * zoomChange).coerceIn(1f, maxZoom)
            scale = nextScale
            offset = if (nextScale > 1.02f) clampOffset(offset + panChange, nextScale) else Offset.Zero
        }

        @kotlin.OptIn(ExperimentalFoundationApi::class)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { boxSize = it }
                .transformable(state = transformState, canPan = { scale > 1.02f })
                .pointerInput(streamUrl) {
                    detectTapGestures(
                        onTap = null,
                        onDoubleTap = {
                            setZoom(if (scale > 1.05f) 1f else doubleTapZoom)
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                // TextureView (non SurfaceView) per poter applicare zoom e pan al video
                key(exoPlayer) {
                    AndroidView(
                        factory = { ctx ->
                            AspectRatioFrameLayout(ctx).apply {
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                addView(
                                    TextureView(ctx).also { exoPlayer.setVideoTextureView(it) },
                                    ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                    ),
                                )
                            }
                        },
                        update = { frame ->
                            if (videoAspect > 0f) frame.setAspectRatio(videoAspect)
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                if (!isFirstFrameRendered && !isRetrying) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(posterUrl)
                            .addHeader("User-Agent", WebcamScraper.USER_AGENT)
                            .addHeader("Referer", "https://www.meteo2.it/")
                            .build(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            // Indicatore di riconnessione in corso
            if (isRetrying) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.35f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(color = Color.White)
                        Text(
                            text = "Riconnessione al flusso... (${retryCount}/$maxRetryAttempts)",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }

        }
    }
}

// ===== Schedulazione timelapse dalla sezione Live =====

private data class SchedDurationOption(val minutes: Int, val label: String)
private data class SchedIntervalOption(val seconds: Int, val label: String)
private data class SchedFpsOption(val fps: Int, val label: String)

private val schedDurationOptions = listOf(
    SchedDurationOption(30, "30 min"),
    SchedDurationOption(60, "1 ora"),
    SchedDurationOption(120, "2 ore"),
    SchedDurationOption(240, "4 ore"),
    SchedDurationOption(720, "12 ore"),
    SchedDurationOption(1440, "24 ore"),
)

private val schedIntervalOptions = listOf(
    SchedIntervalOption(60, "1 min"),
    SchedIntervalOption(120, "2 min"),
    SchedIntervalOption(300, "5 min"),
    SchedIntervalOption(600, "10 min"),
)

private val schedFpsOptions = listOf(
    SchedFpsOption(6, "6 fps · Lento"),
    SchedFpsOption(10, "10 fps · Normale"),
    SchedFpsOption(15, "15 fps · Fluido"),
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ScheduleTimelapseDialog(
    webcamId: String,
    webcamName: String,
    onConfirm: (
        webcamId: String,
        durationMinutes: Int,
        intervalSeconds: Int,
        fps: Int,
        startAtMillis: Long,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current

    var durationMinutes by rememberSaveable { mutableIntStateOf(60) }
    var intervalSeconds by rememberSaveable { mutableIntStateOf(60) }
    var fps by rememberSaveable { mutableIntStateOf(10) }
    var startAtMillis by rememberSaveable {
        mutableLongStateOf(System.currentTimeMillis() + 3_600_000L)
    }
    var dateTimeLabel by remember { mutableStateOf(formatSchedDateTime(startAtMillis)) }

    fun pickDateTime() {
        val cal = Calendar.getInstance().apply { timeInMillis = startAtMillis }
        DatePickerDialog(
            context,
            { _, year, month, day ->
                cal.set(year, month, day)
                TimePickerDialog(
                    context,
                    { _, hour, minute ->
                        cal.set(Calendar.HOUR_OF_DAY, hour)
                        cal.set(Calendar.MINUTE, minute)
                        cal.set(Calendar.SECOND, 0)
                        cal.set(Calendar.MILLISECOND, 0)
                        startAtMillis = cal.timeInMillis
                        dateTimeLabel = formatSchedDateTime(startAtMillis)
                    },
                    cal.get(Calendar.HOUR_OF_DAY),
                    cal.get(Calendar.MINUTE),
                    true,
                ).show()
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH),
        ).show()
    }

    val expectedShots = ((durationMinutes * 60) / intervalSeconds + 1).coerceAtLeast(1)
    val estimatedVideoSec = expectedShots.toDouble() / fps
    val startLabel = formatSchedDateTime(startAtMillis)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFFF6F9FE),
            modifier = Modifier.fillMaxWidth().padding(20.dp),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFE4DCF8),
                        modifier = Modifier.size(36.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Videocam,
                                contentDescription = null,
                                tint = Color(0xFF4A3480),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Programma Timelapse",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1A3147),
                        )
                        Text(
                            text = webcamName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF5D7388),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // 1. Data e ora di inizio
                SchedSectionHeader(
                    icon = Icons.Default.Schedule,
                    title = "Inizio",
                    tint = Color(0xFF2D7D8C),
                    bg = Color(0xFFCEEBF0),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFEAF3F8),
                        onClick = { pickDateTime() },
                        modifier = Modifier.weight(1f),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                tint = Color(0xFF2D7D8C),
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = dateTimeLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1A3147),
                            )
                        }
                    }
                    IconButton(onClick = { pickDateTime() }) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Modifica data e ora",
                            tint = Color(0xFF2D7D8C),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                HorizontalDivider(color = Color(0xFFE1EAF5))

                // 2. Durata
                SchedSectionHeader(
                    icon = Icons.Default.AccessAlarm,
                    title = "Durata",
                    tint = Color(0xFF2D7D8C),
                    bg = Color(0xFFCEEBF0),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    
                ) {
                    schedDurationOptions.forEach { option ->
                        val selected = durationMinutes == option.minutes
                        Surface(
                            shape = CircleShape,
                            color = if (selected) Color(0xFFD2EEF2) else Color.White,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) Color(0xFF63B3C1) else Color(0xFFD7E3F0),
                            ),
                            onClick = { durationMinutes = option.minutes },
                        ) {
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color(0xFF1C5B66) else Color(0xFF425970),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            )
                        }
                    }
                }

                HorizontalDivider(color = Color(0xFFE1EAF5))

                // 3. Intervallo di scatto
                SchedSectionHeader(
                    icon = Icons.Default.Timer,
                    title = "Ogni quanto scattare",
                    tint = Color(0xFF6B58A6),
                    bg = Color(0xFFE4DCF8),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    
                ) {
                    schedIntervalOptions.forEach { option ->
                        val selected = intervalSeconds == option.seconds
                        Surface(
                            shape = CircleShape,
                            color = if (selected) Color(0xFFE6DDFB) else Color.White,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) Color(0xFF9E8BD6) else Color(0xFFD7E3F0),
                            ),
                            onClick = { intervalSeconds = option.seconds },
                        ) {
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color(0xFF45327A) else Color(0xFF425970),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
                AnimatedVisibility(visible = intervalSeconds < 60) {
                    Text(
                        text = "Nota: molte webcam aggiornano l'immagine ogni 1–5 minuti.",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF6A5D8F),
                    )
                }

                HorizontalDivider(color = Color(0xFFE1EAF5))

                // 4. Velocità video finale
                SchedSectionHeader(
                    icon = Icons.Default.Speed,
                    title = "Velocità video finale",
                    tint = Color(0xFFC4752B),
                    bg = Color(0xFFFFE5C4),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    
                ) {
                    schedFpsOptions.forEach { option ->
                        val selected = fps == option.fps
                        Surface(
                            shape = CircleShape,
                            color = if (selected) Color(0xFFFFE9CC) else Color.White,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) Color(0xFFE0A75E) else Color(0xFFD7E3F0),
                            ),
                            onClick = { fps = option.fps },
                        ) {
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color(0xFF7D4914) else Color(0xFF425970),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            )
                        }
                    }
                }

                // Riepilogo
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFEEF5FD),
                    border = BorderStroke(1.dp, Color(0xFFD2E4F8)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "Scatti previsti: $expectedShots",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1D3B59),
                            )
                            Text(
                                text = "Ogni ${formatSchedInterval(intervalSeconds)} per ${formatSchedDuration(durationMinutes)}, dalle $startLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF56708A),
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFFD6E8FA),
                        ) {
                            Text(
                                text = String.format(Locale.ITALY, "Video ~%.1fs", estimatedVideoSec),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1E4A75),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Annulla", fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = {
                            if (expectedShots >= 2) {
                                onConfirm(
                                    webcamId,
                                    durationMinutes,
                                    intervalSeconds,
                                    fps,
                                    startAtMillis,
                                )
                            }
                        },
                        enabled = expectedShots >= 2,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF5E8EC2),
                            contentColor = Color.White,
                        ),
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Text("Conferma programmazione", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SchedSectionHeader(
    icon: ImageVector,
    title: String,
    tint: Color,
    bg: Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            shape = CircleShape,
            color = bg,
            modifier = Modifier.size(26.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF1D3853),
        )
    }
}

private fun formatSchedDateTime(millis: Long): String =
    SimpleDateFormat("dd/MM/yyyy · HH:mm", Locale.ITALY).format(Date(millis))

private fun formatSchedDuration(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> {
        val h = minutes / 60
        if (h == 1) "1 ora" else "$h ore"
    }
    else -> "${minutes / 60}h ${minutes % 60}m"
}

private fun formatSchedInterval(seconds: Int): String = when {
    seconds < 60 -> "$seconds sec"
    seconds % 60 == 0 -> "${seconds / 60} min"
    else -> "${seconds / 60}m ${seconds % 60}s"
}

/**
 * Risolve l'id della sorgente usata per il timelapse a partire dalla webcam live selezionata.
 * Le dirette HLS di meteo2.it inquadrano le stesse scene delle sorgenti di scatto.
 */
private fun timelapseWebcamIdForLive(webcamId: String): String? = when (webcamId) {
    "meteo2-falconi" -> "falconi"
    "meteo2-santantonio" -> "santantonio"
    "turismometeo-prato-gentile" -> "prato-gentile"
    "turismometeo-prato-gentile-piste" -> "prato-gentile-piste"
    else -> null
}

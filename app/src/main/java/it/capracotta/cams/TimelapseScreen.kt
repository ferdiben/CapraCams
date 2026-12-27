package it.capracotta.cams

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timelapse
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class DurationOption(val minutes: Int, val label: String)
private data class IntervalOption(val seconds: Int, val label: String)
private data class FpsOption(val fps: Int, val label: String)

private val durationOptions = listOf(
    DurationOption(5, "5 min"),
    DurationOption(15, "15 min"),
    DurationOption(30, "30 min"),
    DurationOption(60, "1 ora"),
    DurationOption(120, "2 ore"),
    DurationOption(240, "4 ore"),
    DurationOption(360, "6 ore"),
    DurationOption(720, "12 ore"),
    DurationOption(1440, "24 ore"),
)

private val intervalOptions = listOf(
    IntervalOption(15, "15 sec"),
    IntervalOption(30, "30 sec"),
    IntervalOption(60, "1 min"),
    IntervalOption(120, "2 min"),
    IntervalOption(300, "5 min"),
    IntervalOption(600, "10 min"),
    IntervalOption(900, "15 min"),
)

private val fpsOptions = listOf(
    FpsOption(6, "6 fps · Lento"),
    FpsOption(10, "10 fps · Normale"),
    FpsOption(15, "15 fps · Fluido"),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimelapseScreen(
    progress: TimelapseProgress?,
    records: List<TimelapseRecord>,
    statusMessage: String?,
    openRecordId: String?,
    onClearOpenRecordId: () -> Unit,
    onStartTimelapse: (webcamId: String, durationMinutes: Int, intervalSeconds: Int, fps: Int) -> Unit,
    onFinishNow: () -> Unit,
    onCancelTimelapse: () -> Unit,
    onDeleteRecord: (String) -> Unit,
    onDismissStatusMessage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val webcams = WebcamSources.all

    var selectedWebcamId by rememberSaveable { mutableStateOf(webcams.first().id) }
    var durationMinutes by rememberSaveable { mutableIntStateOf(30) }
    var intervalSeconds by rememberSaveable { mutableIntStateOf(60) }
    var fps by rememberSaveable { mutableIntStateOf(10) }

    var playingRecord by remember { mutableStateOf<TimelapseRecord?>(null) }

    LaunchedEffect(openRecordId, records) {
        if (openRecordId != null) {
            val match = records.firstOrNull { it.id == openRecordId }
            if (match != null) {
                playingRecord = match
                onClearOpenRecordId()
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            Toast.makeText(
                context,
                "Notifiche disabilitate: il timelapse verrà comunque salvato in Galleria",
                Toast.LENGTH_LONG,
            ).show()
        }
        onStartTimelapse(selectedWebcamId, durationMinutes, intervalSeconds, fps)
    }

    fun launchTimelapse() {
        val totalSeconds = durationMinutes * 60
        if (totalSeconds < intervalSeconds) {
            Toast.makeText(
                context,
                "La durata deve essere maggiore o uguale all'intervallo",
                Toast.LENGTH_SHORT,
            ).show()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        onStartTimelapse(selectedWebcamId, durationMinutes, intervalSeconds, fps)
    }

    val selectedWebcam = webcams.firstOrNull { it.id == selectedWebcamId } ?: webcams.first()
    val expectedShots = ((durationMinutes * 60) / intervalSeconds + 1).coerceAtLeast(1)
    val estimatedVideoSec = expectedShots.toDouble() / fps

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFF5F8FC)),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (statusMessage != null) {
            item(key = "statusBanner") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFE7F5EE),
                    border = BorderStroke(1.dp, Color(0xFFC3E6D3)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = null,
                            tint = Color(0xFF2D7654),
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF1F543B),
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = onDismissStatusMessage,
                            modifier = Modifier.size(26.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Chiudi",
                                tint = Color(0xFF2D7654),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }

        if (progress != null) {
            item(key = "activeProgress") {
                ActiveTimelapseCard(
                    progress = progress,
                    onFinishNow = onFinishNow,
                    onCancel = onCancelTimelapse,
                )
            }
        }

        item(key = "configCard") {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFFF6F9FE),
                border = BorderStroke(1.dp, Color(0xFFDCE7F5)),
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFFE6DDFB),
                            modifier = Modifier.size(36.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Timelapse,
                                    contentDescription = null,
                                    tint = Color(0xFF5A4396),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "Crea nuovo Timelapse",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1A3147),
                            )
                            Text(
                                text = "Scatta in background e avvisa a fine creazione",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF5D7388),
                            )
                        }
                    }

                    // 1. Scelta Webcam
                    SectionHeader(
                        icon = Icons.Default.PhotoCamera,
                        title = "1. Quale webcam",
                        tint = Color(0xFF3B76A8),
                        bg = Color(0xFFD6EAFB),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        webcams.forEach { cam ->
                            val isSelected = cam.id == selectedWebcam.id
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) Color(0xFFDFEEFC) else Color(0xFFFFFFFF),
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) Color(0xFF6B9FD1) else Color(0xFFDDE7F3),
                                ),
                                onClick = { selectedWebcamId = cam.id },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = cam.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = Color(0xFF1A3147),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = cam.source,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF5D7388),
                                        )
                                    }
                                    if (isSelected) {
                                        Surface(
                                            shape = CircleShape,
                                            color = Color(0xFF4A78A8),
                                            modifier = Modifier.size(22.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = "Selezionata",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = Color(0xFFE1EAF5))

                    // 2. Durata totale
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SectionHeader(
                            icon = Icons.Default.Schedule,
                            title = "2. Per quanto tempo",
                            tint = Color(0xFF2D7D8C),
                            bg = Color(0xFFCEEBF0),
                        )
                        StepperBadge(
                            valueText = formatDurationMinutes(durationMinutes),
                            onDecrease = {
                                durationMinutes = (durationMinutes - stepForDuration(durationMinutes))
                                    .coerceAtLeast(2)
                            },
                            onIncrease = {
                                durationMinutes = (durationMinutes + stepForDuration(durationMinutes))
                                    .coerceAtMost(1440)
                            },
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        durationOptions.forEach { option ->
                            val selected = durationMinutes == option.minutes
                            PastelOptionChip(
                                label = option.label,
                                selected = selected,
                                selectedBg = Color(0xFFD2EEF2),
                                selectedBorder = Color(0xFF63B3C1),
                                selectedText = Color(0xFF1C5B66),
                                onClick = { durationMinutes = option.minutes },
                            )
                        }
                    }

                    HorizontalDivider(color = Color(0xFFE1EAF5))

                    // 3. Intervallo di scatto
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SectionHeader(
                            icon = Icons.Default.Timelapse,
                            title = "3. Ogni quanto scattare",
                            tint = Color(0xFF6B58A6),
                            bg = Color(0xFFE4DCF8),
                        )
                        StepperBadge(
                            valueText = formatIntervalSeconds(intervalSeconds),
                            onDecrease = {
                                intervalSeconds = (intervalSeconds - stepForInterval(intervalSeconds))
                                    .coerceAtLeast(10)
                            },
                            onIncrease = {
                                intervalSeconds = (intervalSeconds + stepForInterval(intervalSeconds))
                                    .coerceAtMost(3600)
                            },
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        intervalOptions.forEach { option ->
                            val selected = intervalSeconds == option.seconds
                            PastelOptionChip(
                                label = option.label,
                                selected = selected,
                                selectedBg = Color(0xFFE6DDFB),
                                selectedBorder = Color(0xFF9E8BD6),
                                selectedText = Color(0xFF45327A),
                                onClick = { intervalSeconds = option.seconds },
                            )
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

                    // 4. Velocità riproduzione
                    SectionHeader(
                        icon = Icons.Default.Speed,
                        title = "4. Velocità video finale",
                        tint = Color(0xFFC4752B),
                        bg = Color(0xFFFFE5C4),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        fpsOptions.forEach { option ->
                            val selected = fps == option.fps
                            PastelOptionChip(
                                label = option.label,
                                selected = selected,
                                selectedBg = Color(0xFFFFE9CC),
                                selectedBorder = Color(0xFFE0A75E),
                                selectedText = Color(0xFF7D4914),
                                onClick = { fps = option.fps },
                            )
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
                                    text = "Ogni ${formatIntervalSeconds(intervalSeconds)} per ${formatDurationMinutes(durationMinutes)}",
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

                    Button(
                        onClick = ::launchTimelapse,
                        enabled = progress == null && expectedShots >= 2,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF5E8EC2),
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Movie,
                            contentDescription = null,
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (progress != null) {
                                "Timelapse già in esecuzione"
                            } else if (expectedShots < 2) {
                                "Aumenta durata o riduci intervallo"
                            } else {
                                "Avvia Timelapse in background"
                            },
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        item(key = "historyHeader") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, start = 4.dp, end = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "I miei Timelapse",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1A3147),
                )
                Text(
                    text = "${records.size} video",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF5D7388),
                )
            }
        }

        if (records.isEmpty()) {
            item(key = "emptyRecords") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFFF6F9FE),
                    border = BorderStroke(1.dp, Color(0xFFDCE7F5)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Movie,
                            contentDescription = null,
                            tint = Color(0xFF8AA4BE),
                            modifier = Modifier.size(34.dp),
                        )
                        Text(
                            text = "Nessun timelapse creato",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF334E68),
                        )
                        Text(
                            text = "Configura webcam, durata e intervallo qui sopra. Riceverai una notifica appena il video è pronto.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF5D7388),
                        )
                    }
                }
            }
        } else {
            items(records, key = { it.id }) { record ->
                TimelapseRecordCard(
                    record = record,
                    onPlay = { playingRecord = record },
                    onShare = { shareTimelapseVideo(context, record) },
                    onDelete = { onDeleteRecord(record.id) },
                )
            }
        }
    }

    val activePlay = playingRecord
    if (activePlay != null) {
        TimelapsePlayerDialog(
            record = activePlay,
            onShare = { shareTimelapseVideo(context, activePlay) },
            onDismiss = { playingRecord = null },
        )
    }
}

@Composable
private fun ActiveTimelapseCard(
    progress: TimelapseProgress,
    onFinishNow: () -> Unit,
    onCancel: () -> Unit,
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(progress.sessionId, progress.phase) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val thumbBitmap by produceState<Bitmap?>(initialValue = null, progress.lastThumbnailPath) {
        value = withContext(Dispatchers.IO) {
            progress.lastThumbnailPath?.let { path ->
                val f = File(path)
                if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, Color(0xFFC5B8EB)),
        shadowElevation = 3.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFE7DFFA),
                            Color(0xFFDCEAFB),
                        )
                    )
                )
                .padding(18.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val preview = thumbBitmap
                    if (preview != null) {
                        Image(
                            bitmap = preview.asImageBitmap(),
                            contentDescription = "Ultimo scatto",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(62.dp)
                                .clip(RoundedCornerShape(12.dp)),
                        )
                    } else {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.6f),
                            modifier = Modifier.size(62.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Timelapse,
                                    contentDescription = null,
                                    tint = Color(0xFF5A4396),
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (progress.phase == TimelapsePhase.CAPTURING) {
                                "Cattura in corso"
                            } else {
                                "Creazione video MP4..."
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF4A3480),
                        )
                        Text(
                            text = progress.webcamName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1A3147),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val detailText = if (progress.phase == TimelapsePhase.CAPTURING) {
                            val nextSec = ((progress.nextCaptureAt - nowMs) / 1000L).coerceAtLeast(0L)
                            val remMin = ((progress.endsAt - nowMs).coerceAtLeast(0L) / 60_000L) + 1
                            "Scatti: ${progress.capturedFrames}/${progress.expectedFrames} · Prossimo: ${nextSec}s · ~$remMin min"
                        } else {
                            "Codifica fotogrammi: ${progress.encodingPercent}%"
                        }
                        Text(
                            text = detailText,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF394F66),
                        )
                    }
                }

                val fraction = if (progress.phase == TimelapsePhase.CAPTURING) {
                    progress.capturedFrames.toFloat() / progress.expectedFrames.coerceAtLeast(1)
                } else {
                    progress.encodingPercent / 100f
                }

                LinearProgressIndicator(
                    progress = { fraction.coerceIn(0f, 1f) },
                    color = Color(0xFF5A4396),
                    trackColor = Color.White.copy(alpha = 0.65f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(CircleShape),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (progress.phase == TimelapsePhase.CAPTURING) {
                        Button(
                            onClick = onFinishNow,
                            enabled = progress.capturedFrames >= 2,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF5A4396),
                                contentColor = Color.White,
                            ),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Movie,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Genera ora", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    OutlinedButton(
                        onClick = onCancel,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0xFFB85C5C)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = Color(0xFF8C3636),
                            containerColor = Color.White.copy(alpha = 0.5f),
                        ),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Annulla", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelapseRecordCard(
    record: TimelapseRecord,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    val thumbBitmap by produceState<Bitmap?>(initialValue = null, record.thumbnailPath) {
        value = withContext(Dispatchers.IO) {
            record.thumbnailPath?.let { path ->
                val f = File(path)
                if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
            }
        }
    }

    val dateLabel = remember(record.createdAt) {
        SimpleDateFormat("dd MMM · HH:mm", Locale.ITALY).format(Date(record.createdAt))
    }
    val sizeMb = record.fileSizeBytes / (1024.0 * 1024.0)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFFF6F9FE),
        border = BorderStroke(1.dp, Color(0xFFDCE7F5)),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(width = 88.dp, height = 64.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFDDE9F7)),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = thumbBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = record.webcamName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.55f),
                    modifier = Modifier.size(32.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Riproduci",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = record.webcamName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1A3147),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (record.isPartial) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFFFFE5C4),
                        ) {
                            Text(
                                text = "Parziale",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF7D4914),
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Text(
                    text = "$dateLabel · ${record.frameCount} scatti",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF5D7388),
                )
                Text(
                    text = String.format(
                        Locale.ITALY,
                        "%.1fs (%d fps) · %.1f MB",
                        record.videoDurationSec,
                        record.fps,
                        sizeMb,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF3E6C9B),
                )
            }

            IconButton(onClick = onShare) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = "Condividi video",
                    tint = Color(0xFF4A78A8),
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Elimina video",
                    tint = Color(0xFFB55D5D),
                )
            }
        }
    }
}

@Composable
private fun TimelapsePlayerDialog(
    record: TimelapseRecord,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
) {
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
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        val controller = MediaController(ctx)
                        controller.setAnchorView(this)
                        setMediaController(controller)
                        setVideoURI(Uri.fromFile(File(record.localFilePath)))
                        setOnPreparedListener { mp ->
                            mp.isLooping = true
                            start()
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f)
                    .align(Alignment.Center),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.65f))
                    .statusBarsPadding()
                    .navigationBarsPadding()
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
                        text = record.webcamName,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = String.format(
                            Locale.ITALY,
                            "%d scatti · %.1fs · %d fps",
                            record.frameCount,
                            record.videoDurationSec,
                            record.fps,
                        ),
                        color = Color.White.copy(alpha = 0.78f),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                IconButton(onClick = onShare) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = "Condividi",
                        tint = Color.White,
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(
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

@Composable
private fun StepperBadge(
    valueText: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
) {
    Surface(
        shape = CircleShape,
        color = Color(0xFFEDF3FA),
        border = BorderStroke(1.dp, Color(0xFFD0DFEF)),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        ) {
            IconButton(
                onClick = onDecrease,
                modifier = Modifier.size(26.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Remove,
                    contentDescription = "Riduci",
                    tint = Color(0xFF3E6894),
                    modifier = Modifier.size(15.dp),
                )
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1A3147),
                modifier = Modifier.padding(horizontal = 6.dp),
            )
            IconButton(
                onClick = onIncrease,
                modifier = Modifier.size(26.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Aumenta",
                    tint = Color(0xFF3E6894),
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

@Composable
private fun PastelOptionChip(
    label: String,
    selected: Boolean,
    selectedBg: Color,
    selectedBorder: Color,
    selectedText: Color,
    onClick: () -> Unit,
) {
    Surface(
        shape = CircleShape,
        color = if (selected) selectedBg else Color.White,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) selectedBorder else Color(0xFFD7E3F0),
        ),
        onClick = onClick,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) selectedText else Color(0xFF425970),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
        )
    }
}

private fun shareTimelapseVideo(context: Context, record: TimelapseRecord) {
    runCatching {
        val file = File(record.localFilePath)
        val authority = "${context.packageName}.fileprovider"
        val uri = FileProvider.getUriForFile(context, authority, file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "Timelapse ${record.webcamName} – Capracotta")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Condividi timelapse"))
    }.onFailure { e ->
        Toast.makeText(
            context,
            "Impossibile condividere: ${e.localizedMessage}",
            Toast.LENGTH_LONG,
        ).show()
    }
}

private fun formatDurationMinutes(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> {
        val h = minutes / 60
        if (h == 1) "1 ora" else "$h ore"
    }
    else -> "${minutes / 60}h ${minutes % 60}m"
}

private fun formatIntervalSeconds(seconds: Int): String = when {
    seconds < 60 -> "$seconds sec"
    seconds % 60 == 0 -> "${seconds / 60} min"
    else -> "${seconds / 60}m ${seconds % 60}s"
}

private fun stepForDuration(minutes: Int): Int = when {
    minutes < 30 -> 5
    minutes < 120 -> 15
    else -> 60
}

private fun stepForInterval(seconds: Int): Int = when {
    seconds < 60 -> 15
    seconds < 300 -> 30
    else -> 60
}

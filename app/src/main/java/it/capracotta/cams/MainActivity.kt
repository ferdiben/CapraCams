package it.capracotta.cams

import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Timelapse
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Timelapse
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.ImageLoader
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.sp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import kotlinx.coroutines.delay
class MainActivity : ComponentActivity() {
    private val pendingOpenTab = mutableStateOf<AppTab?>(null)
    private val pendingRecordId = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        handleIntent(intent)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Color(0xFF4A78A8),
                    onPrimary = Color.White,
                    primaryContainer = Color(0xFFD6E8FA),
                    onPrimaryContainer = Color(0xFF1A3A5C),
                    secondary = Color(0xFF6FA88A),
                    onSecondary = Color.White,
                    secondaryContainer = Color(0xFFD8EFE2),
                    onSecondaryContainer = Color(0xFF1E4D36),
                    background = Color(0xFFF5F8FC),
                    surface = Color(0xFFF9FBFE),
                    surfaceContainerLowest = Color(0xFFFFFFFF),
                    surfaceContainerLow = Color(0xFFF0F5FB),
                    surfaceContainer = Color(0xFFE9F1FA),
                    surfaceVariant = Color(0xFFE4EDF7),
                    onSurfaceVariant = Color(0xFF4F6276),
                    outlineVariant = Color(0xFFCDD9E8),
                )
            ) {
                App(
                    requestedTab = pendingOpenTab.value,
                    requestedRecordId = pendingRecordId.value,
                    onConsumeRequestedTab = { pendingOpenTab.value = null },
                    onConsumeRequestedRecordId = { pendingRecordId.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getStringExtra(TimelapseService.EXTRA_OPEN_TAB) == TimelapseService.TAB_TIMELAPSE) {
            pendingOpenTab.value = AppTab.TIMELAPSE
            pendingRecordId.value = intent.getStringExtra(TimelapseService.EXTRA_RECORD_ID)
        }
    }
}

enum class AppTab {
    WEBCAMS,
    LIVE,
    WEATHER,
    TIMELAPSE,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(
    requestedTab: AppTab? = null,
    requestedRecordId: String? = null,
    onConsumeRequestedTab: () -> Unit = {},
    onConsumeRequestedRecordId: () -> Unit = {},
    vm: WebcamViewModel = viewModel(),
    liveVm: LiveViewModel = viewModel(),
    weatherVm: WeatherViewModel = viewModel(),
    timelapseVm: TimelapseViewModel = viewModel(),
) {
    val cams by vm.state.collectAsStateWithLifecycle()
    val isRefreshing by vm.isRefreshing.collectAsStateWithLifecycle()
    val liveCams by liveVm.state.collectAsStateWithLifecycle()
    val isLiveRefreshing by liveVm.isRefreshing.collectAsStateWithLifecycle()
    val weatherState by weatherVm.state.collectAsStateWithLifecycle()
    val timelapseProgress by timelapseVm.progress.collectAsStateWithLifecycle()
    val timelapseRecords by timelapseVm.records.collectAsStateWithLifecycle()
    val timelapseStatus by timelapseVm.statusMessage.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableStateOf(AppTab.WEBCAMS) }
    var fullscreenId by remember { mutableStateOf<String?>(null) }
    var scheduleRequest by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showBoot by remember { mutableStateOf(true) }
    var showSettings by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(requestedTab) {
        if (requestedTab != null) {
            selectedTab = requestedTab
            showBoot = false
            onConsumeRequestedTab()
        }
    }

    LaunchedEffect(Unit) {
        delay(380L)
        showBoot = false
    }

    val initialIndex = fullscreenId?.let { id ->
        cams.indexOfFirst { it.webcam.id == id }.takeIf { it >= 0 }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color(0xFFEDF3FA),
                        titleContentColor = Color(0xFF1A344D),
                        actionIconContentColor = Color(0xFF3E6894),
                    ),
                    title = {
                        Column {
                            Text(
                                text = when (selectedTab) {
                                    AppTab.WEBCAMS -> "Capracotta Webcam"
                                    AppTab.LIVE -> "Capracotta Live"
                                    AppTab.WEATHER -> "Meteo Capracotta"
                                    AppTab.TIMELAPSE -> "Timelapse Capracotta"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = when (selectedTab) {
                                    AppTab.WEBCAMS -> "Appennino Molisano · ${cams.size} punti attivi"
                                    AppTab.LIVE -> "Dirette streaming · ${liveCams.size} webcam live"
                                    AppTab.WEATHER -> "1.421 m s.l.m. · Appennino Molisano"
                                    AppTab.TIMELAPSE -> {
                                        val p = timelapseProgress
                                        if (p != null) {
                                            "In corso: ${p.webcamName} (${p.capturedFrames}/${p.expectedFrames})"
                                        } else {
                                            "Registrazione in background · MP4"
                                        }
                                    }
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFF5A748F),
                            )
                        }
                    },
                    actions = {
                        if (selectedTab == AppTab.WEBCAMS || selectedTab == AppTab.LIVE) {
                            IconButton(onClick = { showSettings = true }) {
                                Icon(
                                    imageVector = Icons.Default.Settings,
                                    contentDescription = "Impostazioni",
                                )
                            }
                        }
                        if (selectedTab != AppTab.TIMELAPSE) {
                            IconButton(
                                onClick = {
                                    when (selectedTab) {
                                        AppTab.WEBCAMS -> vm.refresh()
                                        AppTab.LIVE -> liveVm.refreshAll()
                                        AppTab.WEATHER -> weatherVm.refresh()
                                        AppTab.TIMELAPSE -> Unit
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = when (selectedTab) {
                                        AppTab.WEBCAMS -> "Aggiorna tutte"
                                        AppTab.LIVE -> "Aggiorna dirette"
                                        AppTab.WEATHER -> "Aggiorna meteo"
                                        AppTab.TIMELAPSE -> ""
                                    },
                                )
                            }
                        }
                    },
                )
            },
            bottomBar = {
                CompactBottomBar(
                    selectedTab = selectedTab,
                    hasActiveTimelapse = timelapseProgress != null,
                    onSelectTab = { selectedTab = it },
                )
            },
        ) { padding ->
            when (selectedTab) {
                AppTab.WEBCAMS -> {
                    PullToRefreshBox(
                        isRefreshing = isRefreshing,
                        onRefresh = { vm.refresh() },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding),
                    ) {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            items(cams, key = { it.webcam.id }) { cam ->
                                WebcamCard(
                                    cam = cam,
                                    onClick = { fullscreenId = cam.webcam.id },
                                )
                            }
                        }
                    }
                }

                AppTab.LIVE -> {
                    LiveScreen(
                        liveCams = liveCams,
                        isRefreshing = isLiveRefreshing,
                        onRefreshAll = { liveVm.refreshAll() },
                        onRefreshCam = { id -> liveVm.refreshCam(id) },
                        onScheduleTimelapse = { webcamId, webcamName ->
                            scheduleRequest = Pair(webcamId, webcamName)
                        },
                        modifier = Modifier.padding(padding),
                    )
                }

                AppTab.WEATHER -> {
                    WeatherScreen(
                        uiState = weatherState,
                        onRefresh = { weatherVm.refresh() },
                        modifier = Modifier.padding(padding),
                    )
                }

                AppTab.TIMELAPSE -> {
                    TimelapseScreen(
                        progress = timelapseProgress,
                        records = timelapseRecords,
                        statusMessage = timelapseStatus,
                        openRecordId = requestedRecordId,
                        onClearOpenRecordId = onConsumeRequestedRecordId,
                        onStartTimelapse = { webcamId, durationMinutes, intervalSeconds, fps ->
                            timelapseVm.startTimelapse(webcamId, durationMinutes, intervalSeconds, fps)
                        },
                        onFinishNow = { timelapseVm.finishNow() },
                        onCancelTimelapse = { timelapseVm.cancelTimelapse() },
                        onDeleteRecord = { timelapseVm.deleteRecord(it) },
                        onDismissStatusMessage = { timelapseVm.clearStatusMessage() },
                        modifier = Modifier.padding(padding),
                    )
                }
            }
        }

        // Dialog di programmazione timelapse aperto dalla sezione Live
        scheduleRequest?.let { (webcamId, webcamName) ->
            ScheduleTimelapseDialog(
                webcamId = webcamId,
                webcamName = webcamName,
                onConfirm = { id, durationMinutes, intervalSeconds, fps, startAtMillis ->
                    timelapseVm.startTimelapse(id, durationMinutes, intervalSeconds, fps, startAtMillis)
                    scheduleRequest = null
                },
                onDismiss = { scheduleRequest = null },
            )
        }

        AnimatedVisibility(
            visible = showBoot,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(200)),
        ) {
            CapracottaBootScreen()
        }
    }

    if (showSettings) {
        CamSettingsDialog(onDismiss = { showSettings = false })
    }

    if (initialIndex != null && cams.isNotEmpty()) {
        WebcamFullscreenDialog(
            cams = cams,
            initialIndex = initialIndex,
            onReload = { id -> vm.refreshSingle(id) },
            onDismiss = { fullscreenId = null },
        )
    }
}

@Composable
private fun CompactBottomBar(
    selectedTab: AppTab,
    hasActiveTimelapse: Boolean,
    onSelectTab: (AppTab) -> Unit,
) {
    Surface(
        color = Color(0xFFEDF3FA),
        tonalElevation = 2.dp,
        shadowElevation = 6.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = Color(0xFFC9D8E8),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .height(50.dp)
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CompactNavItem(
                    selected = selectedTab == AppTab.WEBCAMS,
                    icon = if (selectedTab == AppTab.WEBCAMS) Icons.Default.PhotoCamera else Icons.Outlined.PhotoCamera,
                    label = "Webcam",
                    selectedContainerColor = Color(0xFFD4E6FA),
                    selectedContentColor = Color(0xFF1F4B7A),
                    showBadge = false,
                    onClick = { onSelectTab(AppTab.WEBCAMS) },
                    modifier = Modifier.weight(1f),
                )
                CompactNavItem(
                    selected = selectedTab == AppTab.LIVE,
                    icon = if (selectedTab == AppTab.LIVE) Icons.Default.Videocam else Icons.Outlined.Videocam,
                    label = "Live",
                    selectedContainerColor = Color(0xFFFAD8D8),
                    selectedContentColor = Color(0xFF7D2828),
                    showBadge = false,
                    onClick = { onSelectTab(AppTab.LIVE) },
                    modifier = Modifier.weight(1f),
                )
                CompactNavItem(
                    selected = selectedTab == AppTab.WEATHER,
                    icon = if (selectedTab == AppTab.WEATHER) Icons.Default.WbSunny else Icons.Outlined.WbSunny,
                    label = "Meteo",
                    selectedContainerColor = Color(0xFFFFECC6),
                    selectedContentColor = Color(0xFF7D4E15),
                    showBadge = false,
                    onClick = { onSelectTab(AppTab.WEATHER) },
                    modifier = Modifier.weight(1f),
                )
                CompactNavItem(
                    selected = selectedTab == AppTab.TIMELAPSE,
                    icon = if (selectedTab == AppTab.TIMELAPSE) Icons.Default.Timelapse else Icons.Outlined.Timelapse,
                    label = "Timelapse",
                    selectedContainerColor = Color(0xFFE6DDFB),
                    selectedContentColor = Color(0xFF4A3480),
                    showBadge = hasActiveTimelapse,
                    onClick = { onSelectTab(AppTab.TIMELAPSE) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun CompactNavItem(
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selectedContainerColor: Color,
    selectedContentColor: Color,
    showBadge: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val contentColor = if (selected) {
        selectedContentColor
    } else {
        Color(0xFF5D7288)
    }
    Surface(
        shape = CircleShape,
        color = if (selected) selectedContainerColor else Color.Transparent,
        onClick = onClick,
        modifier = modifier.height(36.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp),
        ) {
            Box {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = contentColor,
                    modifier = Modifier.size(17.dp),
                )
                if (showBadge) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .align(Alignment.TopEnd)
                            .clip(CircleShape)
                            .background(Color(0xFF7C5CD6)),
                    )
                }
            }
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun CapracottaBootScreen() {
    var startAnim by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { startAnim = true }

    val scale by animateFloatAsState(
        targetValue = if (startAnim) 1f else 0.92f,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "bootScale",
    )
    val alpha by animateFloatAsState(
        targetValue = if (startAnim) 1f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "bootAlpha",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0F2942),
                        Color(0xFF1B4D7E),
                        Color(0xFF2E6B62),
                    )
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        // Silhouette montagne sullo sfondo in basso
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .align(Alignment.BottomCenter)
        ) {
            val backRidge = Path().apply {
                moveTo(0f, size.height)
                lineTo(0f, size.height * 0.55f)
                lineTo(size.width * 0.28f, size.height * 0.22f)
                lineTo(size.width * 0.58f, size.height * 0.50f)
                lineTo(size.width * 0.85f, size.height * 0.18f)
                lineTo(size.width, size.height * 0.42f)
                lineTo(size.width, size.height)
                close()
            }
            val frontRidge = Path().apply {
                moveTo(0f, size.height)
                lineTo(0f, size.height * 0.72f)
                lineTo(size.width * 0.42f, size.height * 0.35f)
                lineTo(size.width * 0.75f, size.height * 0.65f)
                lineTo(size.width, size.height * 0.48f)
                lineTo(size.width, size.height)
                close()
            }
            drawPath(backRidge, Color.White.copy(alpha = 0.08f))
            drawPath(frontRidge, Color.White.copy(alpha = 0.14f))
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .scale(scale)
                .alpha(alpha)
                .padding(horizontal = 32.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = Color.White.copy(alpha = 0.14f),
                modifier = Modifier.size(96.dp),
            ) {
                Canvas(modifier = Modifier.padding(20.dp)) {
                    val peak = Path().apply {
                        moveTo(size.width * 0.1f, size.height * 0.85f)
                        lineTo(size.width * 0.48f, size.height * 0.18f)
                        lineTo(size.width * 0.88f, size.height * 0.85f)
                        close()
                    }
                    val secondPeak = Path().apply {
                        moveTo(size.width * 0.45f, size.height * 0.85f)
                        lineTo(size.width * 0.72f, size.height * 0.38f)
                        lineTo(size.width * 0.96f, size.height * 0.85f)
                        close()
                    }
                    drawPath(secondPeak, Color.White.copy(alpha = 0.55f))
                    drawPath(peak, Color.White)
                }
            }

            Spacer(Modifier.height(24.dp))

            Text(
                text = "CAPRACOTTA",
                color = Color.White,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 3.sp,
            )

            Spacer(Modifier.height(6.dp))

            Text(
                text = "1.421 m s.l.m. · Live Webcams",
                color = Color.White.copy(alpha = 0.8f),
                style = MaterialTheme.typography.bodyMedium,
            )

            Spacer(Modifier.height(32.dp))

            LinearProgressIndicator(
                color = Color.White,
                trackColor = Color.White.copy(alpha = 0.22f),
                modifier = Modifier
                    .width(140.dp)
                    .height(3.dp)
                    .clip(CircleShape),
            )
        }
    }
}

@Composable
fun WebcamCard(cam: WebcamState, onClick: () -> Unit) {
    ElevatedCard(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = Color(0xFFF6F9FE),
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 3.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f)
                    .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)),
            ) {
                CamImage(
                    cam = cam,
                    scale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )

                // Gradiente in basso per migliorare il contrasto del testo
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.25f),
                                    Color.Black.copy(alpha = 0.78f),
                                ),
                            )
                        )
                )

                // Badge stato in alto a sinistra
                Surface(
                    shape = CircleShape,
                    color = if (cam.error == null) Color(0xCC2E7D5B) else Color(0xCCB94A48),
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
                                .background(if (cam.error == null) Color(0xFF86EFAC) else Color(0xFFFECACA))
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                }

                // Titolo sovrapposto in basso
                Text(
                    text = cam.webcam.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFF3F7FD))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = cam.webcam.source,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                val time = if (cam.updatedAt > 0)
                    SimpleDateFormat("HH:mm", Locale.ITALY).format(Date(cam.updatedAt)) else "--:--"
                Surface(
                    shape = CircleShape,
                    color = Color(0xFFDCEBFB),
                ) {
                    Text(
                        text = "Agg. $time",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF285582),
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun WebcamFullscreenDialog(
    cams: List<WebcamState>,
    initialIndex: Int,
    onReload: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, (cams.size - 1).coerceAtLeast(0)),
        pageCount = { cams.size },
    )
    val currentCam = cams[pagerState.currentPage]

    var currentScale by remember { mutableFloatStateOf(1f) }
    var resetZoomSignal by remember { mutableIntStateOf(0) }
    var showControls by remember { mutableStateOf(true) }
    var busyAction by remember { mutableStateOf(false) }

    LaunchedEffect(pagerState.currentPage) {
        currentScale = 1f
    }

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
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = currentScale <= 1.02f,
                beyondViewportPageCount = 1,
                key = { page -> cams[page].webcam.id },
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val pageCam = cams[page]
                val isCurrentPage = pagerState.currentPage == page
                ZoomableWebcamPage(
                    cam = pageCam,
                    isCurrentPage = isCurrentPage,
                    resetZoomSignal = resetZoomSignal,
                    onScaleChange = { newScale ->
                        if (pagerState.currentPage == page) {
                            currentScale = newScale
                        }
                    },
                    onTap = { showControls = !showControls },
                )
            }

            // Barra superiore con azioni
            AnimatedVisibility(
                visible = showControls,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.65f))
                        .statusBarsPadding()
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Chiudi",
                            tint = Color.White,
                        )
                    }

                    Column(modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                        Text(
                            text = currentCam.webcam.name,
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val time = if (currentCam.updatedAt > 0)
                            SimpleDateFormat("HH:mm:ss", Locale.ITALY).format(Date(currentCam.updatedAt)) else "--:--:--"
                        Text(
                            text = "${pagerState.currentPage + 1}/${cams.size} · ${currentCam.webcam.source} · $time",
                            color = Color.White.copy(alpha = 0.75f),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    IconButton(onClick = { onReload(currentCam.webcam.id) }) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Aggiorna scatto",
                            tint = Color.White,
                        )
                    }

                    val imageUrl = currentCam.imageUrl
                    IconButton(
                        enabled = imageUrl != null && !busyAction,
                        onClick = {
                            if (imageUrl != null) {
                                scope.launch {
                                    busyAction = true
                                    shareWebcamImage(context, currentCam, imageUrl)
                                    busyAction = false
                                }
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Condividi",
                            tint = Color.White,
                        )
                    }

                    IconButton(
                        enabled = imageUrl != null && !busyAction,
                        onClick = {
                            if (imageUrl != null) {
                                scope.launch {
                                    busyAction = true
                                    saveWebcamToGallery(context, currentCam, imageUrl)
                                    busyAction = false
                                }
                            }
                        },
                    ) {
                        if (busyAction) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = Color.White,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = "Scarica in galleria",
                                tint = Color.White,
                            )
                        }
                    }
                }
            }

            // Controlli in basso: reset zoom e carosello
            AnimatedVisibility(
                visible = showControls,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 20.dp, start = 16.dp, end = 16.dp),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AnimatedVisibility(
                        visible = currentScale > 1.05f,
                        enter = fadeIn(),
                        exit = fadeOut(),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.75f),
                            onClick = { resetZoomSignal++ },
                        ) {
                            Text(
                                text = String.format(Locale.ITALY, "%.1fx · Tocca per reset", currentScale),
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                    }

                    if (cams.size > 1) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.65f),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                val canGoPrev = pagerState.currentPage > 0
                                IconButton(
                                    enabled = canGoPrev,
                                    onClick = {
                                        scope.launch {
                                            pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                        }
                                    },
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                        contentDescription = "Webcam precedente",
                                        tint = Color.White.copy(alpha = if (canGoPrev) 1f else 0.3f),
                                    )
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 6.dp),
                                ) {
                                    cams.forEachIndexed { index, _ ->
                                        val isSelected = index == pagerState.currentPage
                                        val dotWidth by animateDpAsState(
                                            targetValue = if (isSelected) 20.dp else 7.dp,
                                            label = "carouselDotWidth",
                                        )
                                        Box(
                                            modifier = Modifier
                                                .height(7.dp)
                                                .width(dotWidth)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isSelected) Color.White
                                                    else Color.White.copy(alpha = 0.4f)
                                                )
                                                .clickable {
                                                    scope.launch {
                                                        pagerState.animateScrollToPage(index)
                                                    }
                                                },
                                        )
                                    }
                                }

                                val canGoNext = pagerState.currentPage < cams.lastIndex
                                IconButton(
                                    enabled = canGoNext,
                                    onClick = {
                                        scope.launch {
                                            pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                        }
                                    },
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = "Webcam successiva",
                                        tint = Color.White.copy(alpha = if (canGoNext) 1f else 0.3f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val MAX_ZOOM = 10f
private const val DOUBLE_TAP_ZOOM = 3.5f

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ZoomableWebcamPage(
    cam: WebcamState,
    isCurrentPage: Boolean,
    resetZoomSignal: Int,
    onScaleChange: (Float) -> Unit,
    onTap: () -> Unit,
) {
    var scale by remember(cam.webcam.id) { mutableFloatStateOf(1f) }
    var offset by remember(cam.webcam.id) { mutableStateOf(Offset.Zero) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }

    // Limita lo spostamento in modo che l'immagine non esca dai bordi
    fun clampOffset(o: Offset, s: Float): Offset {
        val maxX = boxSize.width * (s - 1f) / 2f
        val maxY = boxSize.height * (s - 1f) / 2f
        return Offset(
            o.x.coerceIn(-maxX, maxX),
            o.y.coerceIn(-maxY, maxY),
        )
    }

    LaunchedEffect(isCurrentPage) {
        if (!isCurrentPage) {
            scale = 1f
            offset = Offset.Zero
        }
    }

    LaunchedEffect(resetZoomSignal) {
        if (isCurrentPage && resetZoomSignal > 0) {
            scale = 1f
            offset = Offset.Zero
            onScaleChange(1f)
        }
    }

    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        val nextScale = (scale * zoomChange).coerceIn(1f, MAX_ZOOM)
        scale = nextScale
        offset = if (nextScale > 1f) clampOffset(offset + panChange, nextScale) else Offset.Zero
        if (isCurrentPage) onScaleChange(nextScale)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { boxSize = it }
            // transformable PRIMA di graphicsLayer: i gesti restano in pixel schermo (pan 1:1)
            .transformable(
                state = transformState,
                canPan = { scale > 1.02f },
            )
            .pointerInput(cam.webcam.id) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = {
                        val nextScale = if (scale > 1.05f) 1f else DOUBLE_TAP_ZOOM
                        scale = nextScale
                        offset = if (nextScale > 1.05f) clampOffset(offset, nextScale) else Offset.Zero
                        if (isCurrentPage) onScaleChange(nextScale)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        CamImage(
            cam = cam,
            scale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y,
                ),
        )
    }
}
private suspend fun fetchWebcamBitmap(
    context: Context,
    cam: WebcamState,
    imageUrl: String,
): Bitmap = withContext(Dispatchers.IO) {
    val loader = ImageLoader(context)
    val request = ImageRequest.Builder(context)
        .data(imageUrl)
        .addHeader("User-Agent", WebcamScraper.USER_AGENT)
        .addHeader("Referer", cam.webcam.pageUrl)
        .allowHardware(false)
        .build()

    val result = loader.execute(request) as? SuccessResult
        ?: error("Impossibile scaricare l'immagine")
    result.drawable.toBitmap()
}

private suspend fun saveWebcamToGallery(
    context: Context,
    cam: WebcamState,
    imageUrl: String,
) {
    withContext(Dispatchers.IO) {
        try {
            val bitmap = fetchWebcamBitmap(context, cam, imageUrl)
            val safeName = cam.webcam.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val fileName = "capracotta_${safeName}_${System.currentTimeMillis()}.jpg"

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(
                        MediaStore.MediaColumns.RELATIVE_PATH,
                        "${Environment.DIRECTORY_PICTURES}/CapracottaCams",
                    )
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }

            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Impossibile creare il file nella galleria")

            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }

            withContext(Dispatchers.Main) {
                Toast.makeText(context, "Salvata in Galleria (CapracottaCams)", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            withContext(Dispatchers.Main) {
                Toast.makeText(context, "Errore salvataggio: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
            }
        }
    }
}

private suspend fun shareWebcamImage(
    context: Context,
    cam: WebcamState,
    imageUrl: String,
) {
    withContext(Dispatchers.IO) {
        try {
            val bitmap = fetchWebcamBitmap(context, cam, imageUrl)
            val cacheDir = File(context.cacheDir, "shared_cams").apply { mkdirs() }
            val file = File(cacheDir, "${cam.webcam.id}_${System.currentTimeMillis()}.jpg")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }

            val authority = "${context.packageName}.fileprovider"
            val uri = FileProvider.getUriForFile(context, authority, file)

            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, "${cam.webcam.name} – Capracotta")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            withContext(Dispatchers.Main) {
                context.startActivity(Intent.createChooser(intent, "Condividi scatto"))
            }
        } catch (e: Exception) {
            withContext(Dispatchers.Main) {
                Toast.makeText(context, "Errore condivisione: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
            }
        }
    }
}

@Composable
fun CamImage(cam: WebcamState, scale: ContentScale, modifier: Modifier) {
    val url = cam.imageUrl
    when {
        url != null -> SubcomposeAsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(url)
                .addHeader("User-Agent", WebcamScraper.USER_AGENT)
                .addHeader("Referer", cam.webcam.pageUrl)
                .memoryCachePolicy(CachePolicy.DISABLED)
                .diskCachePolicy(CachePolicy.DISABLED)
                .crossfade(true)
                .build(),
            contentDescription = cam.webcam.name,
            contentScale = scale,
            modifier = modifier,
            loading = { Placeholder(modifier) { CircularProgressIndicator() } },
            error = { Placeholder(modifier) { Text("Immagine non disponibile") } },
        )
        cam.loading -> Placeholder(modifier) { CircularProgressIndicator() }
        else -> Placeholder(modifier) { Text(cam.error ?: "Errore", color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun Placeholder(modifier: Modifier, content: @Composable () -> Unit) {
    Box(
        modifier.background(MaterialTheme.colorScheme.surfaceVariant).heightIn(min = 120.dp),
        contentAlignment = Alignment.Center,
    ) { content() }
}
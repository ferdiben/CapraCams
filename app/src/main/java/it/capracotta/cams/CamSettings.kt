package it.capracotta.cams

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt

private data class CamRowItem(val id: String, val title: String, val subtitle: String)

@Composable
fun CamSettingsDialog(onDismiss: () -> Unit) {
    val webcams = WebcamSources.all.map { CamRowItem(it.id, it.name, it.source) }
    val lives = LiveStreamRepository.catalog.map { CamRowItem(it.id, it.title, it.subtitle) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFFE3EBF6),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFEDF3FA))
                        .statusBarsPadding()
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Chiudi",
                            tint = Color(0xFF1A344D),
                        )
                    }
                    Text(
                        text = "Impostazioni",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1A344D),
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    CamOrderSection(kind = CamLayout.Kind.WEBCAMS, title = "Webcam", entries = webcams)
                    CamOrderSection(kind = CamLayout.Kind.LIVE, title = "Dirette Live", entries = lives)
                }
            }
        }
    }
}

@Composable
private fun CamOrderSection(kind: CamLayout.Kind, title: String, entries: List<CamRowItem>) {
    val layout by CamLayout.flow(kind).collectAsStateWithLifecycle()
    val ordered = CamLayout.ordered(kind, entries) { it.id }

    var dragIndex by remember { mutableIntStateOf(-1) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var rowHeight by remember { mutableFloatStateOf(0f) }

    val dragTarget = if (dragIndex < 0 || rowHeight <= 0f) {
        dragIndex
    } else {
        (dragIndex + (dragOffset / rowHeight).roundToInt()).coerceIn(0, ordered.lastIndex)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.White,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1A3147),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            )
            ordered.forEachIndexed { index, item ->
                val shift = when {
                    dragIndex < 0 || index == dragIndex || rowHeight <= 0f -> 0f
                    dragIndex < dragTarget && index in dragIndex + 1..dragTarget -> -rowHeight
                    dragIndex > dragTarget && index in dragTarget until dragIndex -> rowHeight
                    else -> 0f
                }
                val translation = if (index == dragIndex) dragOffset else shift

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .zIndex(if (index == dragIndex) 1f else 0f)
                        .offset { IntOffset(0, translation.roundToInt()) }
                        .background(Color.White)
                        .onSizeChanged { rowHeight = it.height.toFloat() },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.DragHandle,
                            contentDescription = "Trascina per riordinare",
                            tint = Color(0xFF7A90A8),
                            modifier = Modifier
                                .padding(horizontal = 8.dp)
                                .pointerInput(index, ordered) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            dragIndex = index
                                            dragOffset = 0f
                                        },
                                        onDrag = { change, amount ->
                                            change.consume()
                                            dragOffset += amount.y
                                        },
                                        onDragEnd = {
                                            val from = dragIndex
                                            val to = (from + (dragOffset / rowHeight).roundToInt())
                                                .coerceIn(0, ordered.lastIndex)
                                            if (from >= 0 && to != from) {
                                                val ids = ordered.map { it.id }.toMutableList()
                                                val moved = ids.removeAt(from)
                                                ids.add(to, moved)
                                                CamLayout.save(kind, ids, layout.disabled)
                                            }
                                            dragIndex = -1
                                            dragOffset = 0f
                                        },
                                        onDragCancel = {
                                            dragIndex = -1
                                            dragOffset = 0f
                                        },
                                    )
                                },
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF1A3147),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = item.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF5D7388),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Switch(
                            checked = item.id !in layout.disabled,
                            onCheckedChange = { enabled ->
                                val disabled = if (enabled) layout.disabled - item.id else layout.disabled + item.id
                                CamLayout.save(kind, ordered.map { it.id }, disabled)
                            },
                        )
                    }
                    HorizontalDivider(color = Color(0xFFDCE7F5))
                }
            }
        }
    }
}

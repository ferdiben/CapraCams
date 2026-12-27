package it.capracotta.cams

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Grain
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Thunderstorm
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbCloudy
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeatherScreen(
    uiState: WeatherUiState,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFF5F8FC)),
    ) {
        val data = uiState.data
        when {
            data == null && uiState.loading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = "Caricamento meteo Capracotta...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            data == null && uiState.error != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    ElevatedCard(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.elevatedCardColors(containerColor = Color(0xFFFDFEFE)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Cloud,
                                contentDescription = null,
                                tint = Color(0xFFD4726A),
                                modifier = Modifier.size(44.dp),
                            )
                            Text(
                                text = "Impossibile recuperare i dati meteo",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = uiState.error,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            Button(onClick = onRefresh) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Riprova")
                            }
                        }
                    }
                }
            }

            data != null -> {
                var selectedDayIndex by rememberSaveable { mutableIntStateOf(0) }
                val safeIndex = selectedDayIndex.coerceIn(0, (data.daily.size - 1).coerceAtLeast(0))
                val day = data.daily.getOrNull(safeIndex)
                val weekMin = data.daily.minOfOrNull { it.tempMinC } ?: data.current.temperatureC
                val weekMax = data.daily.maxOfOrNull { it.tempMaxC } ?: data.current.temperatureC

                val listState = rememberLazyListState()
                val scope = rememberCoroutineScope()

                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (uiState.error != null) {
                        item(key = "errorBanner") {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFFFCE4E4),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "Aggiornamento non riuscito: ${uiState.error}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF8C3636),
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }



                    item(key = "current") {
                        CurrentBlock(data = data, day = day)
                    }

                    if (data.daily.isNotEmpty()) {
                        item(key = "dayTabs") {
                            DaySelectorBar(
                                daily = data.daily,
                                selectedIndex = safeIndex,
                                onSelectDay = { selectedDayIndex = it },
                            )
                        }
                    }

                    item(key = "hourly") {
                        AnimatedContent(
                            targetState = safeIndex,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "hourlyTransition",
                        ) { dayIdx ->
                            val dayHourly = if (dayIdx == 0) {
                                data.next24Hours
                            } else {
                                data.daily.getOrNull(dayIdx)?.let { data.hourlyByDate[it.dateIso] }.orEmpty()
                            }
                            HourlyTable(
                                title = if (dayIdx == 0) {
                                    "Prossime ore"
                                } else {
                                    "Previsioni · ${data.daily.getOrNull(dayIdx)?.dayLabel.orEmpty()}"
                                },
                                hours = dayHourly.filterIndexed { i, _ -> i % 3 == 0 },
                            )
                        }
                    }

                    if (data.daily.isNotEmpty()) {
                        item(key = "daily") {
                            DailyForecastCard(
                                daily = data.daily,
                                selectedIndex = safeIndex,
                                weekMin = weekMin,
                                weekMax = weekMax,
                                onSelectDay = { index ->
                                    selectedDayIndex = index
                                    scope.launch { listState.animateScrollToItem(0) }
                                },
                            )
                        }
                    }

                    item(key = "footer") {
                        Text(
                            text = "Dati meteo Open-Meteo · Quota 1.421 m s.l.m. · Trascina per aggiornare",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WeatherHeader(updatedAt: Long) {
    val updatedTime = if (updatedAt > 0L) {
        SimpleDateFormat("HH:mm", Locale.ITALY).format(Date(updatedAt))
    } else "--:--"

}

@Composable
private fun CurrentBlock(data: WeatherData, day: DailyForecast?) {
    val current = data.current
    val gradientColors = heroPastelGradient(current.weatherCode, current.isDay)
    val inkColor = Color(0xFF17314A)
    val subtleInk = Color(0xFF2F4E6B)

    ElevatedCard(
        shape = RoundedCornerShape(24.dp),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 3.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(colors = gradientColors))
                .padding(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "${current.temperatureC.roundToInt()}°",
                            color = inkColor,
                            fontSize = 56.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 58.sp,
                        )
                        Text(
                            text = weatherCodeDescription(current.weatherCode),
                            color = subtleInk,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.45f),
                        modifier = Modifier.size(82.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = weatherCodeIcon(current.weatherCode, current.isDay),
                                contentDescription = weatherCodeDescription(current.weatherCode),
                                tint = weatherIconTint(current.weatherCode, current.isDay, onHero = true),
                                modifier = Modifier.size(48.dp),
                            )
                        }
                    }
                }

                if (day != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Min ${day.tempMinC.roundToInt()}° · Max ${day.tempMaxC.roundToInt()}°",
                            color = inkColor,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Percepita ${current.apparentTemperatureC.roundToInt()}°",
                            color = subtleInk,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.5f))

                Row(modifier = Modifier.fillMaxWidth()) {
                    HeroStat("Vento", "${current.windSpeedKmh.roundToInt()} km/h ${windDirectionLabel(current.windDirectionDeg)}", Modifier.weight(1.4f))
                    HeroStat("Raffiche", "${current.windGustsKmh.roundToInt()} km/h", Modifier.weight(1f))
                    HeroStat("Umidità", "${current.humidityPercent}%", Modifier.weight(1f))
                }

                if (day != null) {
                    Text(
                        text = "Alba ${day.sunrise.substringAfter('T').take(5)} · Tramonto ${day.sunset.substringAfter('T').take(5)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = subtleInk,
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF2F4E6B),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF17314A),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun DaySelectorBar(
    daily: List<DailyForecast>,
    selectedIndex: Int,
    onSelectDay: (Int) -> Unit,
) {
    val rowState = rememberLazyListState()

    LaunchedEffect(selectedIndex) {
        if (selectedIndex in daily.indices) {
            rowState.animateScrollToItem(selectedIndex)
        }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFFEAF1FA),
        border = BorderStroke(1.dp, Color(0xFFD5E3F4)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
        ) {
            val canGoPrev = selectedIndex > 0
            IconButton(
                enabled = canGoPrev,
                onClick = { onSelectDay(selectedIndex - 1) },
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "Giorno precedente",
                    tint = if (canGoPrev) Color(0xFF4573A3) else Color(0xFFA0B4C8),
                )
            }

            LazyRow(
                state = rowState,
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 4.dp),
            ) {
                itemsIndexed(daily, key = { _, item -> item.dateIso }) { index, day ->
                    val isSelected = index == selectedIndex
                    Surface(
                        shape = CircleShape,
                        color = if (isSelected) Color(0xFF5D8EC1) else Color(0xFFF8FBFF),
                        border = if (isSelected) {
                            null
                        } else {
                            BorderStroke(1.dp, Color(0xFFD4E1F0))
                        },
                        onClick = { onSelectDay(index) },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = day.dayLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) Color.White else Color(0xFF28415B),
                            )
                            Icon(
                                imageVector = weatherCodeIcon(day.weatherCode, isDay = true),
                                contentDescription = null,
                                tint = if (isSelected) {
                                    Color.White
                                } else {
                                    weatherIconTint(day.weatherCode, isDay = true, onHero = false)
                                },
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "${day.tempMaxC.roundToInt()}°",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isSelected) Color.White else Color(0xFF5C728A),
                            )
                        }
                    }
                }
            }

            val canGoNext = selectedIndex < daily.lastIndex
            IconButton(
                enabled = canGoNext,
                onClick = { onSelectDay(selectedIndex + 1) },
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Giorno successivo",
                    tint = if (canGoNext) Color(0xFF4573A3) else Color(0xFFA0B4C8),
                )
            }
        }
    }
}

@Composable
private fun HourlyTable(title: String, hours: List<HourlyForecast>) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFFF6F9FE),
        border = BorderStroke(1.dp, Color(0xFFDCE7F5)),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1D3853),
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            if (hours.isEmpty()) {
                Text(
                    text = "Nessun dato orario disponibile",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF5D7388),
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                return@Surface
            }
            Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                HourlyRow(label = "Ora", count = hours.size, shaded = true) { i ->
                    val isNow = hours[i].hourLabel == "Ora"
                    Text(
                        text = if (isNow) "Adesso" else hours[i].hourLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isNow) Color(0xFF1B4570) else Color(0xFF4B6278),
                    )
                }
                HourlyRow(label = "Cielo", count = hours.size, shaded = false) { i ->
                    val h = hours[i]
                    Icon(
                        imageVector = weatherCodeIcon(h.weatherCode, h.isDay),
                        contentDescription = weatherCodeDescription(h.weatherCode),
                        tint = weatherIconTint(h.weatherCode, h.isDay, onHero = false),
                        modifier = Modifier.size(24.dp),
                    )
                }
                HourlyRow(label = "Temp.", count = hours.size, shaded = true) { i ->
                    Text(
                        text = "${hours[i].temperatureC.roundToInt()}°",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF19324A),
                    )
                }
                HourlyRow(label = "Pioggia", count = hours.size, shaded = false) { i ->
                    val prob = hours[i].precipitationProbability
                    Text(
                        text = if (prob > 0) "$prob%" else "–",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF4B77A6),
                    )
                }
                HourlyRow(label = "Neve", count = hours.size, shaded = true) { i ->
                    val snow = hours[i].snowfallCm
                    Text(
                        text = if (snow >= 0.1) String.format(Locale.ITALY, "%.1fcm", snow) else "–",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (snow >= 0.1) Color(0xFF348AC7) else Color(0xFF4B77A6),
                    )
                }
            }
        }
    }
}

@Composable
private fun HourlyRow(
    label: String,
    count: Int,
    shaded: Boolean,
    cell: @Composable (Int) -> Unit,
) {
    Row(
        modifier = Modifier.background(if (shaded) Color(0xFFEDF3FA) else Color.Transparent),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(84.dp)
                .height(40.dp)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF4B6278),
            )
        }
        repeat(count) { i ->
            Box(
                modifier = Modifier
                    .width(60.dp)
                    .height(40.dp),
                contentAlignment = Alignment.Center,
            ) {
                cell(i)
            }
        }
    }
}

@Composable
private fun DailyForecastCard(
    daily: List<DailyForecast>,
    selectedIndex: Int,
    weekMin: Double,
    weekMax: Double,
    onSelectDay: (Int) -> Unit,
) {
    val span = (weekMax - weekMin).coerceAtLeast(1.0)

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFFF6F9FE),
        border = BorderStroke(1.dp, Color(0xFFDCE7F5)),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Prossimi ${daily.size} giorni",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1D3853),
                )
                Text(
                    text = "Tocca un giorno",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF5D7388),
                )
            }

            Spacer(Modifier.height(2.dp))

            daily.forEachIndexed { index, day ->
                val isSelected = index == selectedIndex
                if (index > 0) {
                    HorizontalDivider(color = Color(0xFFDCE6F2))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) Color(0xFFDFEEFC) else Color.Transparent)
                        .clickable { onSelectDay(index) }
                        .padding(horizontal = 8.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = day.dayLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isSelected || index == 0) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) Color(0xFF285582) else Color(0xFF1F3851),
                        modifier = Modifier.width(72.dp),
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.width(70.dp),
                    ) {
                        Icon(
                            imageVector = weatherCodeIcon(day.weatherCode, isDay = true),
                            contentDescription = weatherCodeDescription(day.weatherCode),
                            tint = weatherIconTint(day.weatherCode, isDay = true, onHero = false),
                            modifier = Modifier.size(22.dp),
                        )
                        val infoText = when {
                            day.snowfallSumCm >= 0.5 -> "${day.snowfallSumCm.roundToInt()}cm"
                            day.precipitationProbMax >= 15 -> "${day.precipitationProbMax}%"
                            else -> ""
                        }
                        if (infoText.isNotEmpty()) {
                            Text(
                                text = infoText,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (day.snowfallSumCm >= 0.5) Color(0xFF348AC7) else Color(0xFF4B77A6),
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    Text(
                        text = "${day.tempMinC.roundToInt()}°",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF5D7388),
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(34.dp),
                    )

                    val startFraction = ((day.tempMinC - weekMin) / span).toFloat().coerceIn(0f, 1f)
                    val endFraction = ((day.tempMaxC - weekMin) / span).toFloat().coerceIn(startFraction, 1f)
                    val barFraction = (endFraction - startFraction).coerceAtLeast(0.08f)

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFE2ECF7)),
                    ) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            if (startFraction > 0f) {
                                Spacer(modifier = Modifier.weight(startFraction))
                            }
                            Box(
                                modifier = Modifier
                                    .weight(barFraction)
                                    .height(6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = listOf(Color(0xFF7EC8F2), Color(0xFFF4A982))
                                        )
                                    )
                            )
                            val trailing = (1f - startFraction - barFraction).coerceAtLeast(0f)
                            if (trailing > 0f) {
                                Spacer(modifier = Modifier.weight(trailing))
                            }
                        }
                    }

                    Text(
                        text = "${day.tempMaxC.roundToInt()}°",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1A3147),
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(34.dp),
                    )
                }
            }
        }
    }
}

private fun heroPastelGradient(code: Int, isDay: Boolean): List<Color> = when {
    !isDay -> listOf(
        Color(0xFFB5C4E8),
        Color(0xFFC9D5F0),
        Color(0xFFDADFF2),
    )
    code in listOf(0, 1) -> listOf(
        Color(0xFFA7D3F5),
        Color(0xFFCBE6F7),
        Color(0xFFFFE5B8),
    )
    code in listOf(56, 57, 66, 67, 71, 73, 75, 77, 85, 86) -> listOf(
        Color(0xFFB3DBF2),
        Color(0xFFCFEBF9),
        Color(0xFFE6F4FA),
    )
    code in listOf(61, 63, 65, 80, 81, 82, 95, 96, 99) -> listOf(
        Color(0xFFA8C6E4),
        Color(0xFFC3DAEE),
        Color(0xFFD6E6EB),
    )
    else -> listOf(
        Color(0xFFAECFE9),
        Color(0xFFC6DFEF),
        Color(0xFFD4ECE2),
    )
}

private fun weatherCodeDescription(code: Int): String = when (code) {
    0 -> "Cielo sereno"
    1 -> "Prevalentemente sereno"
    2 -> "Parzialmente nuvoloso"
    3 -> "Nuvoloso"
    45, 48 -> "Nebbia"
    51, 53, 55 -> "Pioviggine"
    56, 57 -> "Pioviggine gelata"
    61 -> "Pioggia debole"
    63 -> "Pioggia moderata"
    65 -> "Pioggia forte"
    66, 67 -> "Pioggia gelata"
    71 -> "Neve debole"
    73 -> "Neve moderata"
    75 -> "Neve forte"
    77 -> "Nevischio"
    80, 81, 82 -> "Rovesci"
    85, 86 -> "Rovesci di neve"
    95 -> "Temporale"
    96, 99 -> "Temporale con grandine"
    else -> "Variabile"
}

private fun weatherCodeIcon(code: Int, isDay: Boolean): ImageVector = when (code) {
    0, 1 -> if (isDay) Icons.Default.WbSunny else Icons.Default.NightsStay
    2 -> Icons.Default.WbCloudy
    3, 45, 48 -> Icons.Default.Cloud
    51, 53, 55 -> Icons.Default.Grain
    56, 57, 66, 67, 71, 73, 75, 77, 85, 86 -> Icons.Default.AcUnit
    61, 63, 65, 80, 81, 82 -> Icons.Default.WaterDrop
    95, 96, 99 -> Icons.Default.Thunderstorm
    else -> Icons.Default.Cloud
}

private fun weatherIconTint(code: Int, isDay: Boolean, onHero: Boolean): Color = when (code) {
    0, 1 -> if (isDay) Color(0xFFE09F3E) else if (onHero) Color(0xFF475C8C) else Color(0xFF5D729E)
    2 -> Color(0xFF6B849E)
    56, 57, 66, 67, 71, 73, 75, 77, 85, 86 -> Color(0xFF3E8EC7)
    61, 63, 65, 80, 81, 82, 51, 53, 55 -> Color(0xFF4478AB)
    95, 96, 99 -> Color(0xFFD9863B)
    else -> Color(0xFF6F859B)
}

private fun windDirectionLabel(deg: Int): String {
    val dirs = arrayOf("N", "NE", "E", "SE", "S", "SO", "O", "NO")
    val index = (((deg % 360) + 360) % 360 + 22) / 45 % 8
    return dirs[index]
}

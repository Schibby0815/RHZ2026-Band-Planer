package com.rhz2026bandplaner.ui

import android.content.SharedPreferences
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FavoriteTimelineItem
import com.rhz2026bandplaner.data.FestivalBand
import com.rhz2026bandplaner.logic.buildFavoriteTimeline
import java.time.Duration
import java.time.LocalDateTime
import java.util.*

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RunningOrderScreen(
    bands: List<FestivalBand>,
    sharedPreferences: SharedPreferences,
    onToggleFavorite: (String) -> Unit,
) {
    val groupedBands = remember(bands) {
        bands.groupBy { band ->
            if (!band.dayDate.isNullOrBlank()) {
                band.dayDate
            } else if (band.startTime != null) {
                val st = band.startTime
                if (st.hour < 5) st.toLocalDate().minusDays(1).toString() else st.toLocalDate().toString()
            } else {
                "Unbekannter Tag"
            }
        }
            .mapValues { (_, bandsInDay) ->
                bandsInDay.sortedWith(Comparator { a, b ->
                    val aTime = a.startTime
                    val bTime = b.startTime
                    if (aTime != null && bTime != null) {
                        val aSort = if (aTime.hour < 5) aTime.plusDays(1) else aTime
                        val bSort = if (bTime.hour < 5) bTime.plusDays(1) else bTime
                        aSort.compareTo(bSort)
                    } else if (aTime != null) {
                        -1
                    } else if (bTime != null) {
                        1
                    } else {
                        a.name.compareTo(b.name, ignoreCase = true)
                    }
                })
            }
            .toSortedMap()
    }

    var collapsedDaysStr by remember {
        mutableStateOf(sharedPreferences.getString("collapsed_days", "") ?: "")
    }
    val collapsedDaysList = collapsedDaysStr.split(",")
        .asSequence()
        .filter { it.isNotEmpty() }
        .toSet()

    // State für den Detail-Dialog
    var selectedBandForDetail by remember { mutableStateOf<FestivalBand?>(null) }

    if (selectedBandForDetail != null) {
        val currentBand = bands.find { it.id == selectedBandForDetail!!.id } ?: selectedBandForDetail!!
        BandDetailDialog(
            band = currentBand,
            onDismiss = { selectedBandForDetail = null },
            onToggleFavorite = onToggleFavorite,
        )
    }

    LazyColumn(modifier = Modifier.fillMaxSize().padding(8.dp)) {
        groupedBands.forEach { (dateKey, bandsInDay) ->
            val isCollapsed = dateKey in collapsedDaysList

            stickyHeader {
                val headerTextColor = MaterialTheme.colorScheme.onSecondaryContainer
                val headerBgColor = MaterialTheme.colorScheme.secondaryContainer

                val favoriteBandsCount = bandsInDay.count { it.isFavorite && it.type == EventType.BAND }
                val favoriteSigningsCount = bandsInDay.count { it.isFavorite && it.type == EventType.SIGNING }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(headerBgColor)
                        .clickable {
                            val newSet = if (isCollapsed) {
                                collapsedDaysList - dateKey
                            } else {
                                collapsedDaysList + dateKey
                            }
                            collapsedDaysStr = newSet.joinToString(",")
                            sharedPreferences.edit { putString("collapsed_days", collapsedDaysStr) }
                        }
                        .padding(12.dp),
                ) {
                    val formatter = java.time.format.DateTimeFormatter.ofPattern("EEEE, dd. MMMM", Locale.GERMAN)
                    val displayDate = try {
                        java.time.LocalDate.parse(dateKey).format(formatter)
                    } catch (e: Exception) {
                        dateKey
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(text = displayDate, fontWeight = FontWeight.Bold, color = headerTextColor)

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (favoriteBandsCount > 0) {
                                Text(
                                    text = "🎸 $favoriteBandsCount",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = headerTextColor,
                                    modifier = Modifier.padding(end = 8.dp),
                                )
                            }
                            if (favoriteSigningsCount > 0) {
                                Text(
                                    text = "✍️ $favoriteSigningsCount",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = headerTextColor,
                                    modifier = Modifier.padding(end = 8.dp),
                                )
                            }
                            Text(text = if (isCollapsed) "▶" else "▼", color = headerTextColor, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (!isCollapsed) {
                items(bandsInDay) { band ->
                    BandRow(
                        band = band,
                        onToggleFavorite = onToggleFavorite,
                        onCardClick = { selectedBandForDetail = band },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FavoritesScreen(
    bands: List<FestivalBand>,
    allBands: List<FestivalBand> = bands,
    sharedPreferences: SharedPreferences,
    onEnableSignings: () -> Unit = {},
    onToggleFavorite: ((String) -> Unit)? = null,
) {
    val visibleFavorites = remember(bands) { bands.filter { it.isFavorite } }
    val allFavorites = remember(allBands) { allBands.filter { it.isFavorite } }
    val hiddenSigningFavoritesCount = remember(allFavorites, visibleFavorites) {
        allFavorites.count { it.type == EventType.SIGNING } - visibleFavorites.count { it.type == EventType.SIGNING }
    }

    // State für den Detail-Dialog
    var selectedBandForDetail by remember { mutableStateOf<FestivalBand?>(null) }

    if (selectedBandForDetail != null) {
        val currentBand = allBands.find { it.id == selectedBandForDetail!!.id } ?: selectedBandForDetail!!
        BandDetailDialog(
            band = currentBand,
            onDismiss = { selectedBandForDetail = null },
            onToggleFavorite = onToggleFavorite,
        )
    }

    if (allFavorites.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "Noch keine Favoriten markiert.\nTippe auf das Herz bei deinen Bands!",
                color = Color.Gray,
                fontSize = 16.sp,
                textAlign = TextAlign.Center,
            )
        }
    } else if (visibleFavorites.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(24.dp),
            ) {
                Text(
                    text = "Deine favorisierten Autogrammstunden sind ausgeblendet.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 16.sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(onClick = onEnableSignings) {
                    Text("Autogrammstunden anzeigen")
                }
            }
        }
    } else {
        val sortedDays = remember(visibleFavorites) {
            visibleFavorites.groupBy { band ->
                val st = band.startTime
                if (st != null) {
                    if (st.hour < 5) st.toLocalDate().minusDays(1).toString() else st.toLocalDate().toString()
                } else if (band.dayDate != null) {
                    band.dayDate
                } else {
                    "Unbekannter Tag"
                }
            }.keys.sorted()
        }

        var collapsedFavoritesStr by remember {
            mutableStateOf(sharedPreferences.getString("collapsed_favorites", "") ?: "")
        }
        val collapsedFavoritesList = collapsedFavoritesStr.split(",")
            .asSequence()
            .filter { it.isNotEmpty() }
            .toSet()

        val isLightTheme = MaterialTheme.colorScheme.background.luminance() > 0.5f
        val pauseBackground = if (isLightTheme) Color(0xFF1B5E20) else Color(0xFF141F14)
        val pauseText = Color.White

        LazyColumn(modifier = Modifier.fillMaxSize().padding(8.dp)) {
            if (hiddenSigningFavoritesCount > 0) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "✍️ $hiddenSigningFavoritesCount Autogrammstunden-Favorit(en) ausgeblendet",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            TextButton(onClick = onEnableSignings) {
                                Text("Anzeigen", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }

            sortedDays.forEach { dateKey ->
                val isCollapsed = dateKey in collapsedFavoritesList

                val bandsInDay = visibleFavorites.filter { band ->
                    val st = band.startTime
                    val bandDateKey = if (st != null) {
                        if (st.hour < 5) st.toLocalDate().minusDays(1).toString() else st.toLocalDate().toString()
                    } else if (band.dayDate != null) {
                        band.dayDate
                    } else {
                        "Unbekannter Tag"
                    }
                    bandDateKey == dateKey
                }

                stickyHeader {
                    val headerTextColor = MaterialTheme.colorScheme.onSecondaryContainer
                    val headerBgColor = MaterialTheme.colorScheme.secondaryContainer

                    val favoriteBandsCount = bandsInDay.count { it.type == EventType.BAND }
                    val favoriteSigningsCount = bandsInDay.count { it.type == EventType.SIGNING }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(headerBgColor)
                            .clickable {
                                val currentSet = collapsedFavoritesList
                                val newSet = if (isCollapsed) {
                                    currentSet - dateKey
                                } else {
                                    currentSet + dateKey
                                }
                                collapsedFavoritesStr = newSet.joinToString(",")
                                sharedPreferences.edit { putString("collapsed_favorites", collapsedFavoritesStr) }
                            }
                            .padding(12.dp),
                    ) {
                        val formatter = java.time.format.DateTimeFormatter.ofPattern("EEEE, dd. MMMM", Locale.GERMAN)
                        val displayDate = try {
                            java.time.LocalDate.parse(dateKey).format(formatter)
                        } catch (e: Exception) {
                            dateKey
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(text = displayDate, fontWeight = FontWeight.Bold, color = headerTextColor)

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (favoriteBandsCount > 0) {
                                    Text(
                                        text = "🎸 $favoriteBandsCount",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = headerTextColor,
                                        modifier = Modifier.padding(end = 8.dp),
                                    )
                                }
                                if (favoriteSigningsCount > 0) {
                                    Text(
                                        text = "✍️ $favoriteSigningsCount",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = headerTextColor,
                                        modifier = Modifier.padding(end = 8.dp),
                                    )
                                }
                                Text(text = if (isCollapsed) "▶" else "▼", color = headerTextColor, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                if (!isCollapsed) {
                    val timelineForDay = buildFavoriteTimeline(bandsInDay)

                    items(timelineForDay) { item ->
                        when (item) {
                            is FavoriteTimelineItem.BandItem -> {
                                CompactBandCard(
                                    band = item.band,
                                    modifier = Modifier.fillMaxWidth(),
                                    isConflict = false,
                                    onClick = { selectedBandForDetail = item.band },
                                )
                            }
                            is FavoriteTimelineItem.ConflictItem -> {
                                val allStartTimes = (item.bands + item.signings).mapNotNull { it.startTime }
                                if (allStartTimes.isNotEmpty()) {
                                    val blockStart = allStartTimes.minOrNull()!!
                                    val validEndTimes = (item.bands + item.signings).mapNotNull { it.endTime }
                                    val blockEnd = if (validEndTimes.isNotEmpty()) validEndTimes.maxOrNull()!! else allStartTimes.maxOrNull()!!

                                    val totalDuration = Duration.between(blockStart, blockEnd).toMinutes().coerceAtLeast(15L)
                                    val blockHeight = (totalDuration * 3).toInt().dp

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(blockHeight)
                                            .padding(vertical = 4.dp),
                                    ) {
                                        TimelineColumn(
                                            items = item.bands,
                                            blockStart = blockStart,
                                            modifier = Modifier.weight(1f).fillMaxHeight(),
                                            onBandClick = { selectedBandForDetail = it },
                                        )
                                        TimelineColumn(
                                            items = item.signings,
                                            blockStart = blockStart,
                                            modifier = Modifier.weight(1f).fillMaxHeight(),
                                            onBandClick = { selectedBandForDetail = it },
                                        )
                                    }
                                }
                            }
                            is FavoriteTimelineItem.FreeTimeItem -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp, horizontal = 16.dp)
                                        .background(pauseBackground, shape = MaterialTheme.shapes.small)
                                        .padding(8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    val hours = item.durationInMinutes / 60
                                    val minutes = item.durationInMinutes % 60
                                    val displayTime = if (hours > 0) {
                                        if (minutes > 0) "$hours Std. $minutes Min" else "$hours Std."
                                    } else {
                                        "$minutes Min"
                                    }

                                    Text(text = "⏱️ Pause: $displayTime (${item.from} - ${item.to})", fontSize = 13.sp, color = pauseText, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TimelineColumn(
    items: List<FestivalBand>,
    blockStart: LocalDateTime,
    modifier: Modifier,
    onBandClick: (FestivalBand) -> Unit,
) {
    Column(modifier = modifier) {
        var currentTime = blockStart

        items.forEach { band ->
            val gapMinutes = Duration.between(currentTime, band.startTime!!).toMinutes()
            if (gapMinutes > 0) {
                Spacer(modifier = Modifier.height((gapMinutes * 3).toInt().dp))
            }

            val bandEndTime = band.endTime
            if (bandEndTime != null) {
                val durationMinutes = Duration.between(band.startTime!!, bandEndTime).toMinutes().coerceAtLeast(15L)
                CompactBandCard(
                    band = band,
                    modifier = Modifier.height((durationMinutes * 3).toInt().dp).fillMaxWidth(),
                    isConflict = true,
                    onClick = { onBandClick(band) },
                )
                currentTime = bandEndTime
            } else {
                CompactBandCard(
                    band = band,
                    modifier = Modifier.fillMaxWidth(),
                    isConflict = true,
                    onClick = { onBandClick(band) },
                )
                currentTime = band.startTime!!
            }
        }
    }
}

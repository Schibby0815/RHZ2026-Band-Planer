package com.rhz2026bandplaner.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rhz2026bandplaner.data.EventStatus
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FestivalBand
import com.rhz2026bandplaner.data.ImageCacheManager
import com.rhz2026bandplaner.data.SpotifyHelper
import com.rhz2026bandplaner.data.SpotifyLinkResult
import com.rhz2026bandplaner.ui.theme.LocalExtendedFestivalColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun openSpotifyLink(
    context: Context,
    uriHandler: UriHandler,
    result: SpotifyLinkResult,
) {
    val appUri = result.appFallbackUri
    if (!result.isVerified && !appUri.isNullOrBlank()) {
        try {
            val appIntent = Intent(Intent.ACTION_VIEW, appUri.toUri()).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(appIntent)
            return
        } catch (_: ActivityNotFoundException) {
            // Spotify-App nicht installiert -> weiter mit mobilem Web-Suchfallback
        } catch (_: Exception) {
            // Sicherer Fallback auf HTTPS-Web-Suchlink
        }
    }
    uriHandler.openUri(result.url)
}

@Composable
fun InfoDialog(
    onOpenThemeEditor: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val ext = LocalExtendedFestivalColors.current
    val paypalUrl = "https://paypal.me/andreasvolkhausen"

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        title = {
            Text(text = "Willkommen!", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Danke das du die App Benutzt! Sie ist ein reines Hobby Projekt, kostenfrei und ohne Werbung. Die App steht in keiner Verbindung mit dem Rockharz oder den Veranstaltern. Falls Dir die App gefällt spendier mir gerne ein Bier.",
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                )
                Text(
                    text = "🍻 Bier spendieren (PayPal)🍻",
                    color = ext.linkColor,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable { uriHandler.openUri(paypalUrl) }
                        .padding(vertical = 4.dp),
                )
                if (onOpenThemeEditor != null) {
                    HorizontalDivider()
                    OutlinedButton(
                        onClick = onOpenThemeEditor,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "🎨 Design & Theme-Editor öffnen",
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Text(
                        text = "Tipp: Langes Drücken auf das Sonne-/Mond-Symbol oben rechts öffnet den Theme-Editor jederzeit direkt.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Schließen")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BandDetailDialog(
    band: FestivalBand,
    onDismiss: () -> Unit,
    onToggleFavorite: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val ext = LocalExtendedFestivalColors.current
    val stageTextColor = MaterialTheme.colorScheme.primary
    val textColor = MaterialTheme.colorScheme.onSurface
    val isSigning = band.type == EventType.SIGNING
    val isScheduled = band.startTime != null
    val displayName = if (isSigning) band.name.removeSuffix(" (Signing)") else band.name

    val bandBitmap by produceState<ImageBitmap?>(initialValue = null, key1 = band.bandId, key2 = band.images) {
        value = withContext(Dispatchers.IO) {
            ImageCacheManager.getOrLoadBandImageBitmap(context, band)
        }
    }

    var showFullscreenZoom by remember { mutableStateOf(false) }

    if (showFullscreenZoom) {
        FullscreenImageZoomDialog(
            bitmap = bandBitmap,
            bandName = displayName,
            countryEmoji = band.countryEmoji,
            onDismiss = { showFullscreenZoom = false }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // 1. Top Bar mit Zurück-Button, Bandnamen und Favorit
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (band.countryEmoji.isNotBlank()) {
                                Text(text = band.countryEmoji, fontSize = 20.sp)
                            }
                            Text(
                                text = displayName,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Zurück",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    },
                    actions = {
                        if (onToggleFavorite != null) {
                            IconButton(onClick = { onToggleFavorite(band.id) }) {
                                Icon(
                                    imageVector = if (band.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = "Favorit",
                                    tint = if (band.isFavorite) MaterialTheme.colorScheme.primary else ext.inactiveIcon
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        navigationIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                )

                // 2. Scrollbarer Hauptinhalt
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Bandfoto / Bandlogo Platzhalter (tippbar für Vollbild-Zoom)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .clickable { showFullscreenZoom = true },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            val loadedBitmap = bandBitmap
                            if (loadedBitmap != null) {
                                Image(
                                    bitmap = loadedBitmap,
                                    contentDescription = displayName,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(8.dp)
                                        .background(Color.Black.copy(alpha = 0.7f), shape = MaterialTheme.shapes.extraSmall)
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(text = "🔍 Tippen für Vollbildansicht & Zoom", color = Color.White, style = MaterialTheme.typography.labelSmall)
                                }
                            } else {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(16.dp)
                                ) {
                                    Text(
                                        text = if (band.countryEmoji.isNotBlank()) "${band.countryEmoji} 🎸" else "🎸",
                                        fontSize = 48.sp
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = displayName,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Kein freigegebenes Bandfoto vorhanden",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                    )
                                }
                            }
                        }
                    }

                    // Kerndaten-Karte (Herkunft, Gründungsjahr, Genre)
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Bandprofil",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            HorizontalDivider()

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(text = "Herkunftsland:", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                val countryText = if (band.countryEmoji.isNotBlank() || band.countryName.isNotBlank()) {
                                    "${band.countryEmoji} ${band.countryName}".trim()
                                } else {
                                    "Unbekannt"
                                }
                                Text(text = countryText, fontSize = 14.sp)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(text = "Gründungsjahr:", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                val yearText = if (band.foundedYear.isNotBlank()) band.foundedYear else "Unbekannt"
                                Text(text = yearText, fontSize = 14.sp)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(text = "Genre:", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                val genreText = if (band.genre.isNotBlank()) band.genre else "Unbekannt"
                                Text(text = genreText, fontSize = 14.sp)
                            }

                            if (band.subgenres.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(text = "Subgenres:", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    Text(
                                        text = band.subgenres.joinToString(", "),
                                        fontSize = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // Auftrittsdaten-Karte
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (isSigning) "✍️ Autogrammstunde" else "📅 Festival-Auftritt",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = stageTextColor
                            )
                            HorizontalDivider()

                            if (band.status == EventStatus.CANCELLED) {
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = "ABGESAGT – Dieser Auftritt findet nicht statt",
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                        )
                                        if (!band.replacedEventId.isNullOrBlank()) {
                                            Text(
                                                text = "Eine Ersatzband wurde bestätigt. Bestehende Favoriten werden nicht automatisch übertragen.",
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                fontSize = 12.sp,
                                            )
                                        }
                                    }
                                }
                            } else if (band.status == EventStatus.SHIFTED) {
                                Surface(
                                    color = ext.warningContainer,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "ℹ️ Auftrittsdaten wurden aktualisiert (geänderter Slot)",
                                        color = ext.onWarningContainer,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp,
                                        modifier = Modifier.padding(8.dp),
                                    )
                                }
                            }

                            val stageDisplayName = when {
                                isSigning -> "Ort: Signing Area"
                                band.stage.isBlank() || band.stage == "Bühne" -> "Bühne noch nicht bekannt"
                                else -> "Bühne: ${band.stage}"
                            }

                            if (isSigning) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Create, null, tint = stageTextColor, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(text = stageDisplayName, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                }
                            } else {
                                Text(text = stageDisplayName, fontSize = 15.sp, color = stageTextColor, fontWeight = FontWeight.Medium)
                            }

                            if (!band.dayDate.isNullOrBlank()) {
                                val displayDate = try {
                                    java.time.LocalDate.parse(band.dayDate).format(DateTimeFormatter.ofPattern("EEEE, dd. MMMM yyyy", Locale.GERMAN))
                                } catch (_: Exception) {
                                    band.dayDate
                                }
                                Text(text = "Tag: $displayDate", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            }

                            Text(
                                text = if (isScheduled) "Zeit: ${band.formattedTime}" else "Zeit: Auftrittszeit noch offen",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = textColor
                            )

                            if (band.startTime != null && band.endTime != null) {
                                val duration = java.time.Duration.between(band.startTime, band.endTime).toMinutes()
                                if (duration > 0) {
                                    Text(
                                        text = "Dauer: $duration Minuten",
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // Bandbeschreibung
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Über die Band",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            HorizontalDivider()
                            val descText = if (band.description.isNotBlank()) band.description else "Keine deutschsprachige Beschreibung verfügbar."
                            Text(
                                text = descText,
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                color = textColor
                            )
                        }
                    }

                    // Wissenswertes / Trivia (falls vorhanden)
                    if (band.trivia.isNotBlank()) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "💡 Wissenswertes",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                HorizontalDivider()
                                Text(
                                    text = band.trivia,
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Spotify-Verlinkung Button
                    val spotifyResult = SpotifyHelper.resolveSpotifyLink(
                        bandId = band.bandId.ifBlank { band.id },
                        bandName = band.name,
                        spotifyId = band.spotifyId,
                        spotifyUrl = band.spotifyUrl,
                        packageVerification = band.spotifyVerification,
                        isFromTrustedPackage = band.isFromTrustedPackage,
                    )
                    val isVerified = spotifyResult.isVerified

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Button(
                            onClick = { openSpotifyLink(context, uriHandler, spotifyResult) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ext.spotifyBrand,
                                contentColor = ext.onSpotifyBrand,
                            )
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(text = "🎧", fontSize = 18.sp)
                                Text(
                                    text = "Auf Spotify reinhören",
                                    fontWeight = FontWeight.Bold,
                                    color = ext.onSpotifyBrand,
                                )
                            }
                        }
                        if (!isVerified) {
                            Text(
                                text = "Öffnet die Spotify-Suche",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                            )
                        }
                    }

                    // Schließen-Button am Ende
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("← Zurück zur Übersicht")
                    }
                }
            }
        }
    }
}

@Composable
fun FullscreenImageZoomDialog(
    bitmap: ImageBitmap?,
    bandName: String,
    countryEmoji: String,
    onDismiss: () -> Unit
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Black
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(0.8f, 5f)
                                offset += pan
                            }
                        }
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offset.x,
                            translationY = offset.y
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = bandName,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Text(
                                text = if (countryEmoji.isNotBlank()) "$countryEmoji 🎸" else "🎸",
                                fontSize = 80.sp
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = bandName,
                                color = Color.White,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Vollbildansicht (Gesten-Zoom & Verschieben aktiv)",
                                color = Color.LightGray,
                                fontSize = 14.sp
                            )
                        }
                    }
                }

                // Steuerungsleiste
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.background(Color.Black.copy(alpha = 0.6f), shape = MaterialTheme.shapes.small)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Schließen",
                            tint = Color.White
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { scale = (scale + 0.5f).coerceAtMost(5f) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.2f))
                        ) {
                            Text("+", color = Color.White, fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = { scale = (scale - 0.5f).coerceAtLeast(0.8f) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.2f))
                        ) {
                            Text("-", color = Color.White, fontWeight = FontWeight.Bold)
                        }

                        TextButton(
                            onClick = {
                                scale = 1f
                                offset = Offset.Zero
                            },
                            colors = ButtonDefaults.textButtonColors(contentColor = Color.White)
                        ) {
                            Text("Reset")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BandRow(
    band: FestivalBand,
    onToggleFavorite: (String) -> Unit,
    onCardClick: () -> Unit
) {
    val ext = LocalExtendedFestivalColors.current
    val stageTextColor = MaterialTheme.colorScheme.primary
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current

    val isSigning = band.type == EventType.SIGNING
    val isScheduled = band.startTime != null
    val isCancelled = band.status == EventStatus.CANCELLED
    val isShifted = band.status == EventStatus.SHIFTED
    val cardBgColor = when {
        isCancelled -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
        isSigning -> ext.signingSurface
        else -> MaterialTheme.colorScheme.surface
    }
    val textColor = when {
        isCancelled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
        isSigning -> ext.onSigningSurface
        else -> MaterialTheme.colorScheme.onSurface
    }

    val displayName = if (isSigning) band.name.removeSuffix(" (Signing)") else band.name

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clickable { onCardClick() },
        colors = CardDefaults.cardColors(containerColor = cardBgColor),
        border = if (isCancelled) BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)) else null,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = displayName,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = textColor,
                        textDecoration = if (isCancelled) TextDecoration.LineThrough else TextDecoration.None,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isCancelled) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.extraSmall,
                        ) {
                            Text(
                                text = "ABGESAGT",
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    } else if (isShifted) {
                        Surface(
                            color = ext.warningContainer,
                            shape = MaterialTheme.shapes.extraSmall,
                        ) {
                            Text(
                                text = "Geändert",
                                color = ext.onWarningContainer,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                if (isCancelled) {
                    Text(
                        text = "Auftritt abgesagt",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                } else if (isSigning) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Icon(Icons.Default.Create, null, tint = stageTextColor, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = "Autogrammstunde", fontSize = 12.sp, color = stageTextColor)
                    }
                } else if (isScheduled) {
                    Text(
                        text = band.stage,
                        fontSize = 12.sp,
                        color = stageTextColor,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                } else {
                    Text(
                        text = "Auftrittszeit noch offen",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }

            if (!isSigning) {
                Text(
                    text = "🎧",
                    fontSize = 22.sp,
                    modifier = Modifier
                        .clickable {
                            val spotifyResult = SpotifyHelper.resolveSpotifyLink(
                                bandId = band.bandId.ifBlank { band.id },
                                bandName = band.name,
                                spotifyId = band.spotifyId,
                                spotifyUrl = band.spotifyUrl,
                                packageVerification = band.spotifyVerification,
                                isFromTrustedPackage = band.isFromTrustedPackage,
                            )
                            openSpotifyLink(context, uriHandler, spotifyResult)
                        }
                        .padding(horizontal = 12.dp)
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isScheduled && !isCancelled) {
                    Text(
                        text = band.formattedTime,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = textColor
                    )
                }
                IconButton(onClick = { onToggleFavorite(band.id) }) {
                    Icon(
                        imageVector = if (band.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Favorit",
                        tint = if (band.isFavorite) MaterialTheme.colorScheme.primary else ext.inactiveIcon,
                    )
                }
            }
        }
    }
}

@Composable
fun CompactBandCard(
    band: FestivalBand,
    modifier: Modifier = Modifier,
    isConflict: Boolean = false,
    onClick: () -> Unit = {}
) {
    val ext = LocalExtendedFestivalColors.current
    val stageTextColor = MaterialTheme.colorScheme.primary
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val isSigning = band.type == EventType.SIGNING
    val isScheduled = band.startTime != null
    val isCancelled = band.status == EventStatus.CANCELLED
    val cardBgColor = when {
        isCancelled -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
        isSigning -> ext.signingSurface
        else -> MaterialTheme.colorScheme.surface
    }
    val textColor = when {
        isCancelled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
        isSigning -> ext.onSigningSurface
        else -> MaterialTheme.colorScheme.onSurface
    }

    val displayName = if (isSigning) band.name.removeSuffix(" (Signing)") else band.name

    Card(
        modifier = (if (isConflict) modifier else modifier.padding(vertical = 4.dp))
            .clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = cardBgColor),
        border = when {
            isCancelled -> BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f))
            isConflict -> BorderStroke(1.dp, ext.conflictBorder.copy(alpha = 0.75f))
            else -> null
        },
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (isConflict) 12.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = displayName,
                        fontSize = if (isConflict) 16.sp else 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = textColor,
                        textDecoration = if (isCancelled) TextDecoration.LineThrough else TextDecoration.None,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = if (isConflict) 18.sp else 20.sp,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isCancelled) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.extraSmall,
                        ) {
                            Text(
                                text = "ABGESAGT",
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
                if (isCancelled) {
                    Text(
                        text = "Auftritt abgesagt",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                } else if (isSigning) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Icon(Icons.Default.Create, null, tint = stageTextColor, modifier = Modifier.size(if (isConflict) 12.dp else 14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = "Autogramm", fontSize = if (isConflict) 11.sp else 12.sp, color = stageTextColor)
                    }
                } else if (isScheduled) {
                    Text(
                        text = band.stage,
                        fontSize = if (isConflict) 11.sp else 12.sp,
                        color = stageTextColor,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                } else {
                    Text(
                        text = "Auftrittszeit noch offen",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                if (isConflict && isScheduled && !isCancelled) {
                    Text(
                        text = band.formattedTime,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = textColor
                    )
                }
            }
            if (!isSigning) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(if (isConflict) 40.dp else 50.dp)
                        .clickable {
                            val spotifyResult = SpotifyHelper.resolveSpotifyLink(
                                bandId = band.bandId.ifBlank { band.id },
                                bandName = band.name,
                                spotifyId = band.spotifyId,
                                spotifyUrl = band.spotifyUrl,
                                packageVerification = band.spotifyVerification,
                                isFromTrustedPackage = band.isFromTrustedPackage,
                            )
                            openSpotifyLink(context, uriHandler, spotifyResult)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = "🎧", fontSize = if (isConflict) 20.sp else 24.sp)
                }
            }
            if (!isConflict && isScheduled && !isCancelled) {
                Text(
                    text = band.formattedTime,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = textColor,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }
    }
}

package com.rhz2026bandplaner.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rhz2026bandplaner.data.BandImage
import com.rhz2026bandplaner.data.BandImageLoadState
import com.rhz2026bandplaner.data.EventStatus
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FestivalBand
import com.rhz2026bandplaner.data.ImageCacheManager
import com.rhz2026bandplaner.data.LicenseInfo
import com.rhz2026bandplaner.data.MediaValidator
import com.rhz2026bandplaner.data.SpotifyHelper
import com.rhz2026bandplaner.data.SpotifyLinkResult
import com.rhz2026bandplaner.ui.theme.LocalExtendedFestivalColors
import com.rhz2026bandplaner.ui.theme.RockharzPlanerTheme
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
    onToggleFavorite: ((String) -> Unit)? = null,
    useActivityWindowOverlay: Boolean = false,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val ext = LocalExtendedFestivalColors.current
    val stageTextColor = MaterialTheme.colorScheme.primary
    val textColor = MaterialTheme.colorScheme.onSurface
    val isSigning = band.type == EventType.SIGNING
    val isScheduled = band.startTime != null
    val displayName = if (isSigning) band.name.removeSuffix(" (Signing)") else band.name

    val imageState by produceState<BandImageLoadState>(
        initialValue = BandImageLoadState.Loading,
        key1 = band.bandId,
        key2 = band.images,
        key3 = band.revokedImages,
    ) {
        value = withContext(Dispatchers.IO) {
            ImageCacheManager.loadBandImageState(
                context = context,
                band = band,
                allowNetworkFetch = false,
            )
        }
    }

    val loadedImageState = imageState as? BandImageLoadState.Loaded
    val activeImageMeta: BandImage? = loadedImageState?.image
        ?: (imageState as? BandImageLoadState.OfflineUnavailable)?.image

    var showFullscreenZoom by remember { mutableStateOf(false) }
    var showLicenseDialog by remember { mutableStateOf(false) }

    if (showLicenseDialog && activeImageMeta != null) {
        BandImageLicenseDialog(
            bandName = displayName,
            image = activeImageMeta,
            onDismiss = { showLicenseDialog = false },
        )
    }

    val detailAndFullscreenContent: @Composable () -> Unit = {
        Box(modifier = Modifier.fillMaxSize()) {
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

                // 2. Scrollbarer Hauptinhalt (inkl. Navigationsleisten-Abstand am unteren Ende)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Bandfoto / Platzhalter mit differenzierten Lade-, Offline-, Fehler- & Widerrufszuständen
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .then(
                                    if (loadedImageState != null) {
                                        Modifier.clickable(
                                            role = Role.Image,
                                            onClickLabel = "Bandfoto im Vollbild öffnen",
                                        ) { showFullscreenZoom = true }
                                    } else {
                                        Modifier
                                    }
                                ),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                when (val st = imageState) {
                                    is BandImageLoadState.Loading -> {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.padding(16.dp)
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(32.dp),
                                                strokeWidth = 3.dp,
                                            )
                                            Text(
                                                text = "Bandfoto wird geladen…",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }

                                    is BandImageLoadState.Loaded -> {
                                        val isPortrait = st.bitmap.height > st.bitmap.width
                                        val imgDescription = st.image.caption?.takeIf { it.isNotBlank() }
                                            ?: "Bandfoto von $displayName"
                                        if (isPortrait) {
                                            // Hochformat: dezenter Hintergrund + unverzerrtes Fit ohne abgeschnittene Gesichter
                                            Image(
                                                bitmap = st.bitmap,
                                                contentDescription = null,
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.Crop,
                                                alpha = 0.25f,
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(Color.Black.copy(alpha = 0.45f))
                                            )
                                            Image(
                                                bitmap = st.bitmap,
                                                contentDescription = imgDescription,
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.Fit,
                                            )
                                        } else {
                                            // Querformat: füllend mit oberem Fokus (keine abgeschnittenen Köpfe)
                                            val biasY = ((st.image.focalBiasY ?: 0.3f).coerceIn(0f, 1f) * 2f) - 1f
                                            Image(
                                                bitmap = st.bitmap,
                                                contentDescription = imgDescription,
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.Crop,
                                                alignment = BiasAlignment(0f, biasY),
                                            )
                                        }

                                        // Untere Info- & Zoom-Leiste
                                        Row(
                                            modifier = Modifier
                                                .align(Alignment.BottomCenter)
                                                .fillMaxWidth()
                                                .padding(8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Surface(
                                                onClick = { showLicenseDialog = true },
                                                color = Color.Black.copy(alpha = 0.72f),
                                                shape = MaterialTheme.shapes.extraSmall,
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Info,
                                                        contentDescription = "Bildinfo und Lizenz anzeigen",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(14.dp),
                                                    )
                                                    Text(
                                                        text = "Bildinfo & Lizenz",
                                                        color = Color.White,
                                                        style = MaterialTheme.typography.labelSmall,
                                                    )
                                                }
                                            }

                                            Box(
                                                modifier = Modifier
                                                    .background(
                                                        Color.Black.copy(alpha = 0.72f),
                                                        shape = MaterialTheme.shapes.extraSmall,
                                                    )
                                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                            ) {
                                                Text(
                                                    text = "🔍 Vollbild",
                                                    color = Color.White,
                                                    style = MaterialTheme.typography.labelSmall,
                                                )
                                            }
                                        }
                                    }

                                    is BandImageLoadState.OfflineUnavailable -> {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center,
                                            modifier = Modifier.padding(16.dp)
                                        ) {
                                            Text(
                                                text = if (band.countryEmoji.isNotBlank()) "${band.countryEmoji} 🎸" else "🎸",
                                                fontSize = 44.sp
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = displayName,
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                textAlign = TextAlign.Center
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = "Bandfoto aktuell nicht offline verfügbar",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                                textAlign = TextAlign.Center,
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            TextButton(onClick = { showLicenseDialog = true }) {
                                                Text("ⓘ Bildinfo & Lizenz", style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }

                                    is BandImageLoadState.InvalidOrCorrupted -> {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center,
                                            modifier = Modifier.padding(16.dp)
                                        ) {
                                            Text(
                                                text = if (band.countryEmoji.isNotBlank()) "${band.countryEmoji} 🎸" else "🎸",
                                                fontSize = 44.sp
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Text(
                                                text = displayName,
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                textAlign = TextAlign.Center
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = "Bandfoto konnte nicht sicher geprüft werden",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.error,
                                                textAlign = TextAlign.Center,
                                            )
                                        }
                                    }

                                    is BandImageLoadState.Revoked -> {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center,
                                            modifier = Modifier.padding(16.dp)
                                        ) {
                                            Text(
                                                text = if (band.countryEmoji.isNotBlank()) "${band.countryEmoji} 🎸" else "🎸",
                                                fontSize = 44.sp
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Text(
                                                text = displayName,
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                textAlign = TextAlign.Center
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = "Bandfoto wurde zurückgezogen",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                                textAlign = TextAlign.Center,
                                            )
                                        }
                                    }

                                    is BandImageLoadState.NoApprovedImage -> {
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
                        }

                        // Kompakter Urheber- & Lizenzhinweis direkt unter dem freigegebenen Bandfoto
                        if (loadedImageState != null) {
                            val imgMeta = loadedImageState.image
                            val creditLine = buildString {
                                append("Foto: ")
                                append(imgMeta.author?.takeIf { it.isNotBlank() } ?: "Unbekannt")
                                val licName = imgMeta.license?.licenseName?.takeIf { it.isNotBlank() }
                                if (licName != null) {
                                    append(" · ")
                                    append(licName)
                                }
                            }
                            Text(
                                text = creditLine,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showLicenseDialog = true }
                                    .padding(horizontal = 4.dp),
                            )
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

            // Vollbild-Bildbetrachter direkt im selben Activity-Fenster (kein fehleranfälliger
            // Compose-1.7-Dialog mit festem displayHeight-Layout auf Android 15+/API 37).
            if (showFullscreenZoom && loadedImageState != null) {
                BackHandler(enabled = !showLicenseDialog) {
                    showFullscreenZoom = false
                }
                FullscreenImageZoomContent(
                    bitmap = loadedImageState.bitmap,
                    bandName = displayName,
                    countryEmoji = band.countryEmoji,
                    imageMeta = loadedImageState.image,
                    onShowLicenseInfo = { showLicenseDialog = true },
                    onDismiss = { showFullscreenZoom = false },
                )
            }
        }
    }

    if (useActivityWindowOverlay) {
        BackHandler(enabled = !showFullscreenZoom && !showLicenseDialog) {
            onDismiss()
        }
        detailAndFullscreenContent()
    } else {
        Dialog(
            onDismissRequest = {
                if (showFullscreenZoom) {
                    showFullscreenZoom = false
                } else {
                    onDismiss()
                }
            },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            detailAndFullscreenContent()
        }
    }
}

/**
 * Vollbild-Bildbetrachter direkt für das Activity-Fenster (Edge-to-Edge mit echten [WindowInsets.safeDrawing]).
 *
 * Architektur-Garantien (Phase 09D – 2. Korrekturlauf):
 * - Wird innerhalb des regulären Activity-Fensters gerendert (statt Compose-1.7-`Dialog` mit
 *   `usePlatformDefaultWidth = false`, dessen private `DialogLayout.internalOnMeasure`/`internalOnLayout`
 *   auf Android 15+/API 37 das schwebende Fenster auf volle `screenHeightDp` festnagelt und die untere
 *   Urheber-/Lizenzleiste aus dem sichtbaren Bereich bzw. hinter die Gestenleiste schiebt).
 * - Strikte 3-Zonen-Aufteilung innerhalb von [contentWindowInsets] (`WindowInsets.safeDrawing`):
 *   1. Obere Steuerungsleiste (`TOP_CONTROLS`),
 *   2. Geklippter, streng begrenzter Zoom-/Pan-Viewport (`VIEWPORT`, `weight(1f)` + `clipToBounds()`),
 *   3. Dedizierte untere Bildunterschrifts- & Urheber-/Lizenzleiste (`ATTRIBUTION_BAR`), stets vollständig
 *      oberhalb der Android-Navigationsleiste.
 * - Bei langen Bildunterschriften oder großer Systemschrift scrollt die Bildunterschrift in einem
 *   eigenen begrenzten Bereich, sodass Fotograf/Urheber und Lizenz direkt beim Öffnen sichtbar bleiben.
 */
@Composable
fun FullscreenImageZoomContent(
    bitmap: ImageBitmap?,
    bandName: String,
    countryEmoji: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    imageMeta: BandImage? = null,
    onShowLicenseInfo: (() -> Unit)? = null,
    contentWindowInsets: WindowInsets = WindowInsets.safeDrawing,
    applyDarkSystemBarIcons: Boolean = true,
) {
    var transform by remember(bitmap, imageMeta?.imageId) { mutableStateOf(FullscreenZoomMath.reset()) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var safeAreaSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current

    val imageWidth = remember(bitmap, imageMeta, viewportSize) {
        when {
            bitmap != null && bitmap.width > 0 -> bitmap.width.toFloat()
            (imageMeta?.width ?: 0) > 0 -> imageMeta!!.width!!.toFloat()
            viewportSize.width > 0 -> viewportSize.width.toFloat()
            else -> 1f
        }
    }
    val imageHeight = remember(bitmap, imageMeta, viewportSize) {
        when {
            bitmap != null && bitmap.height > 0 -> bitmap.height.toFloat()
            (imageMeta?.height ?: 0) > 0 -> imageMeta!!.height!!.toFloat()
            viewportSize.height > 0 -> viewportSize.height.toFloat()
            else -> 1f
        }
    }

    // Aktuelle Dimensionen für Gesten-Coroutines aktuell halten (ohne Gesture-Detector neu zu starten)
    val latestViewportSize by rememberUpdatedState(viewportSize)
    val latestImageWidth by rememberUpdatedState(imageWidth)
    val latestImageHeight by rememberUpdatedState(imageHeight)

    // Bei Orientierungs- oder Viewport-Änderung Versatz sofort auf neue Grenzen klemmen
    LaunchedEffect(viewportSize, imageWidth, imageHeight) {
        if (viewportSize.width > 0 && viewportSize.height > 0) {
            transform = FullscreenZoomMath.reclampForViewport(
                current = transform,
                viewportWidth = viewportSize.width.toFloat(),
                viewportHeight = viewportSize.height.toFloat(),
                imageWidth = imageWidth,
                imageHeight = imageHeight,
            )
        }
    }

    val view = LocalView.current
    if (applyDarkSystemBarIcons && !view.isInEditMode) {
        DisposableEffect(view) {
            val window = (view.context as? Activity)?.window
            val controller = window?.let { WindowCompat.getInsetsController(it, view) }
            val previousLightStatus = controller?.isAppearanceLightStatusBars
            val previousLightNav = controller?.isAppearanceLightNavigationBars
            if (controller != null) {
                controller.isAppearanceLightStatusBars = false
                controller.isAppearanceLightNavigationBars = false
            }
            onDispose {
                if (controller != null) {
                    if (previousLightStatus != null) {
                        controller.isAppearanceLightStatusBars = previousLightStatus
                    }
                    if (previousLightNav != null) {
                        controller.isAppearanceLightNavigationBars = previousLightNav
                    }
                }
            }
        }
    }

    val imageDescription = imageMeta?.caption?.takeIf { it.isNotBlank() } ?: "Bandfoto von $bandName"
    val safeHeightDp = with(density) { safeAreaSize.height.toDp() }
    val isCompactHeight = safeAreaSize.height > 0 && safeHeightDp < 500.dp
    val captionMaxHeight = if (isCompactHeight) 44.dp else 88.dp
    val attributionMaxHeight = if (isCompactHeight) 40.dp else 64.dp

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag(FullscreenImageTestTags.ROOT),
        color = Color.Black,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .windowInsetsPadding(contentWindowInsets)
                .onSizeChanged { safeAreaSize = it }
                .testTag(FullscreenImageTestTags.SAFE_AREA),
        ) {

            Column(modifier = Modifier.fillMaxSize()) {
                // 1. Obere Steuerungsleiste (niemals vom Bild überdeckt, horizontal scrollbar als Fallback bei großer Schrift)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF101010))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag(FullscreenImageTestTags.TOP_CONTROLS),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .background(Color.White.copy(alpha = 0.14f), shape = MaterialTheme.shapes.small)
                            .testTag(FullscreenImageTestTags.CLOSE_BUTTON),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Schließen",
                            tint = Color.White,
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (imageMeta != null && onShowLicenseInfo != null) {
                            TextButton(
                                onClick = onShowLicenseInfo,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
                                modifier = Modifier
                                    .background(Color.White.copy(alpha = 0.14f), shape = MaterialTheme.shapes.small)
                                    .testTag(FullscreenImageTestTags.LICENSE_BUTTON),
                            ) {
                                Text("ⓘ Lizenz", maxLines = 1, softWrap = false)
                            }
                        }

                        Button(
                            onClick = {
                                transform = FullscreenZoomMath.applyZoomButtonStep(
                                    current = transform,
                                    deltaScale = FullscreenZoomMath.ZOOM_BUTTON_STEP,
                                    viewportWidth = viewportSize.width.toFloat(),
                                    viewportHeight = viewportSize.height.toFloat(),
                                    imageWidth = imageWidth,
                                    imageHeight = imageHeight,
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.2f)),
                            modifier = Modifier.testTag(FullscreenImageTestTags.ZOOM_IN_BUTTON),
                        ) {
                            Text("+", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }

                        Button(
                            onClick = {
                                transform = FullscreenZoomMath.applyZoomButtonStep(
                                    current = transform,
                                    deltaScale = -FullscreenZoomMath.ZOOM_BUTTON_STEP,
                                    viewportWidth = viewportSize.width.toFloat(),
                                    viewportHeight = viewportSize.height.toFloat(),
                                    imageWidth = imageWidth,
                                    imageHeight = imageHeight,
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.2f)),
                            modifier = Modifier.testTag(FullscreenImageTestTags.ZOOM_OUT_BUTTON),
                        ) {
                            Text("-", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }

                        TextButton(
                            onClick = { transform = FullscreenZoomMath.reset() },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
                            modifier = Modifier.testTag(FullscreenImageTestTags.RESET_BUTTON),
                        ) {
                            Text("Reset", maxLines = 1, softWrap = false)
                        }
                    }
                }

                // 2. Geklippter Zoom- und Verschiebebereich (strikte Pan-Grenzen, Doppeltipp + Pinch + Pan)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clipToBounds()
                        .testTag(FullscreenImageTestTags.VIEWPORT)
                        .semantics {
                            stateDescription = String.format(Locale.US, "Zoom %.2fx", transform.scale)
                        }
                        .onSizeChanged { viewportSize = it }
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onDoubleTap = { tapOffset ->
                                    transform = FullscreenZoomMath.toggleDoubleTapZoom(
                                        current = transform,
                                        tapPosition = tapOffset,
                                        viewportWidth = latestViewportSize.width.toFloat(),
                                        viewportHeight = latestViewportSize.height.toFloat(),
                                        imageWidth = latestImageWidth,
                                        imageHeight = latestImageHeight,
                                    )
                                }
                            )
                        }
                        .pointerInput(Unit) {
                            detectTransformGestures { centroid, pan, zoom, _ ->
                                transform = FullscreenZoomMath.applyTransformGesture(
                                    current = transform,
                                    centroid = centroid,
                                    pan = pan,
                                    zoomChange = zoom,
                                    viewportWidth = latestViewportSize.width.toFloat(),
                                    viewportHeight = latestViewportSize.height.toFloat(),
                                    imageWidth = latestImageWidth,
                                    imageHeight = latestImageHeight,
                                )
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag(FullscreenImageTestTags.IMAGE_CONTENT)
                            .graphicsLayer(
                                scaleX = transform.scale,
                                scaleY = transform.scale,
                                translationX = transform.offset.x,
                                translationY = transform.offset.y,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap,
                                contentDescription = imageDescription,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Fit,
                            )
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(24.dp),
                            ) {
                                Text(
                                    text = if (countryEmoji.isNotBlank()) "$countryEmoji 🎸" else "🎸",
                                    fontSize = 80.sp,
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = bandName,
                                    color = Color.White,
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Vollbildansicht (Pinch-Zoom, Doppeltipp & begrenztes Verschieben)",
                                    color = Color.LightGray,
                                    fontSize = 14.sp,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }

                // 3. Dedizierte untere Urheber-/Lizenzleiste (vollständig oberhalb der Android-Navigationsleiste;
                //    Bildunterschrift eigenständig begrenzt scrollbar, Fotograf & Lizenz immer sofort sichtbar)
                if (imageMeta != null) {
                    HorizontalDivider(color = Color.White.copy(alpha = 0.16f))
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(FullscreenImageTestTags.ATTRIBUTION_BAR)
                            .then(
                                if (onShowLicenseInfo != null) {
                                    Modifier.clickable(
                                        onClickLabel = "Bildinfo und Lizenz anzeigen",
                                        onClick = onShowLicenseInfo,
                                    )
                                } else {
                                    Modifier
                                }
                            ),
                        color = Color(0xFF141414),
                        contentColor = Color.White,
                    ) {
                        val captionLine = imageMeta.caption?.takeIf { it.isNotBlank() }
                        val attributionLine = FullscreenZoomMath.formatAttributionLine(
                            author = imageMeta.author,
                            licenseName = imageMeta.license?.licenseName,
                            attributionText = imageMeta.license?.attributionText,
                            spdxId = imageMeta.license?.spdxId,
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (captionLine != null) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = captionMaxHeight)
                                        .verticalScroll(rememberScrollState()),
                                ) {
                                    Text(
                                        text = captionLine,
                                        color = Color.White,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.testTag(FullscreenImageTestTags.CAPTION_TEXT),
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = attributionMaxHeight)
                                    .verticalScroll(rememberScrollState()),
                            ) {
                                Text(
                                    text = attributionLine,
                                    color = Color.White.copy(alpha = 0.9f),
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.testTag(FullscreenImageTestTags.ATTRIBUTION_TEXT),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Kompatibilitäts-Wrapper für eigenständige Dialog-Aufrufe. Produktiv rendert [BandDetailDialog]
 * die Vollbildansicht direkt über [FullscreenImageZoomContent] im Activity-Fenster.
 */
@Composable
fun FullscreenImageZoomDialog(
    bitmap: ImageBitmap?,
    bandName: String,
    countryEmoji: String,
    imageMeta: BandImage? = null,
    onShowLicenseInfo: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        FullscreenImageZoomContent(
            bitmap = bitmap,
            bandName = bandName,
            countryEmoji = countryEmoji,
            imageMeta = imageMeta,
            onShowLicenseInfo = onShowLicenseInfo,
            onDismiss = onDismiss,
            applyDarkSystemBarIcons = false,
        )
    }
}

/**
 * Offline lesbarer Dialog für Bildinformationen, Urheber-, Lizenz-, Namensnennungs- und Änderungshinweise.
 * Externe Quellen- und Lizenzlinks werden ausschließlich auf ausdrücklichen Klick des Nutzers geöffnet.
 */
@Composable
fun BandImageLicenseDialog(
    bandName: String,
    image: BandImage,
    onDismiss: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val license = image.license

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "Bildinfo & Lizenz",
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = bandName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )

                val titleDisplay = image.caption?.takeIf { it.isNotBlank() }
                    ?: image.title?.takeIf { it.isNotBlank() }
                if (titleDisplay != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Bildbeschreibung:", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
                        Text(titleDisplay, style = MaterialTheme.typography.bodySmall)
                    }
                }

                if (!image.title.isNullOrBlank() && image.title != image.caption) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Dateititel:", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
                        Text(image.title, style = MaterialTheme.typography.bodySmall)
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Urheber / Fotograf:", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
                    Text(image.author?.takeIf { it.isNotBlank() } ?: "Unbekannt", style = MaterialTheme.typography.bodySmall)
                }

                if (license != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Lizenz:", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
                        val licLabel = buildString {
                            append(license.licenseName)
                            if (!license.spdxId.isNullOrBlank()) {
                                append(" (${license.spdxId})")
                            }
                        }
                        Text(licLabel, style = MaterialTheme.typography.bodySmall)
                    }

                    if (!license.attributionText.isNullOrBlank()) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Namensnennung:", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
                            Text(license.attributionText, style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    if (!license.modificationNotice.isNullOrBlank()) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Bearbeitungshinweis:", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
                            Text(license.modificationNotice, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                val verification = image.mediaVerification
                if (verification != null || !image.checksum.isNullOrBlank()) {
                    HorizontalDivider()
                    val techMeta = buildString {
                        if (verification != null) {
                            append("Geprüft am: ${verification.verifiedAt}")
                        }
                        if (!image.checksum.isNullOrBlank()) {
                            if (isNotEmpty()) append("\n")
                            append("SHA-256: ${image.checksum.take(16)}…")
                        }
                    }
                    Text(
                        text = techMeta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                val safeSourceUrl = image.sourceUrl?.takeIf { MediaValidator.isSafeImageUrl(it) }
                val safeLicenseUrl = license?.url?.takeIf { MediaValidator.isSafeImageUrl(it) }
                if (safeSourceUrl != null || safeLicenseUrl != null) {
                    HorizontalDivider()
                    Text(
                        text = "Externe Links werden erst beim ausdrücklichen Antippen im Browser geöffnet.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (safeSourceUrl != null) {
                        OutlinedButton(
                            onClick = { uriHandler.openUri(safeSourceUrl) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Originalquelle öffnen (Wikimedia Commons)")
                        }
                    }
                    if (safeLicenseUrl != null) {
                        OutlinedButton(
                            onClick = { uriHandler.openUri(safeLicenseUrl) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Lizenztext öffnen (${license.licenseName})")
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Schließen")
            }
        },
    )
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

@Preview(
    name = "Fullscreen 1-Zeile (Pixel-10-Insets)",
    widthDp = 412,
    heightDp = 915,
    showBackground = true,
)
@Composable
private fun PreviewFullscreenImageZoomOneLine() {
    RockharzPlanerTheme(darkTheme = true, applySystemBars = false) {
        FullscreenImageZoomContent(
            bitmap = null,
            bandName = "Sabaton",
            countryEmoji = "🇸🇪",
            onDismiss = {},
            imageMeta = BandImage(
                imageId = "img_sabaton_norway_2010",
                url = "https://commons.wikimedia.org/wiki/File:Sabaton_2010.jpg",
                caption = "Sabaton live beim Norway Rock Festival 2010",
                author = "Dark Apostrophe",
                license = LicenseInfo(
                    licenseName = "CC BY 3.0",
                    spdxId = "CC-BY-3.0",
                    attributionText = "Dark Apostrophe, CC BY 3.0, via Wikimedia Commons",
                ),
            ),
            onShowLicenseInfo = {},
            contentWindowInsets = WindowInsets(top = 52.dp, bottom = 24.dp),
            applyDarkSystemBarIcons = false,
        )
    }
}

@Preview(
    name = "Fullscreen 2-Zeilen Accept v2 (Pixel-10-Insets)",
    widthDp = 412,
    heightDp = 915,
    showBackground = true,
)
@Composable
private fun PreviewFullscreenImageZoomTwoLineAcceptV2() {
    RockharzPlanerTheme(darkTheme = true, applySystemBars = false) {
        FullscreenImageZoomContent(
            bitmap = null,
            bandName = "Accept",
            countryEmoji = "🇩🇪",
            onDismiss = {},
            imageMeta = BandImage(
                imageId = "img_accept_wacken_2024_v2",
                url = "https://commons.wikimedia.org/wiki/File:Accept_2024.jpg",
                caption = "Accept live beim Wacken Open Air 2024 (Bühnenaufnahme Hochformat)",
                author = "Sven Mandel",
                license = LicenseInfo(
                    licenseName = "CC BY-SA 4.0",
                    spdxId = "CC-BY-SA-4.0",
                    attributionText = "Sven Mandel / CC-BY-SA-4.0, via Wikimedia Commons",
                ),
            ),
            onShowLicenseInfo = {},
            contentWindowInsets = WindowInsets(top = 52.dp, bottom = 24.dp),
            applyDarkSystemBarIcons = false,
        )
    }
}

@Preview(
    name = "Fullscreen Große Schrift 1.8x",
    widthDp = 360,
    heightDp = 640,
    fontScale = 1.8f,
    showBackground = true,
)
@Composable
private fun PreviewFullscreenImageZoomLargeFont() {
    RockharzPlanerTheme(darkTheme = true, applySystemBars = false) {
        FullscreenImageZoomContent(
            bitmap = null,
            bandName = "Accept",
            countryEmoji = "🇩🇪",
            onDismiss = {},
            imageMeta = BandImage(
                imageId = "img_accept_wacken_2024_v2",
                url = "https://commons.wikimedia.org/wiki/File:Accept_2024.jpg",
                caption = "Accept live beim Wacken Open Air 2024 (Bühnenaufnahme Hochformat) – sehr lange Bildunterschrift zur Prüfung von Umbruch und Scrollbarkeit",
                author = "Sven Mandel",
                license = LicenseInfo(
                    licenseName = "CC BY-SA 4.0",
                    spdxId = "CC-BY-SA-4.0",
                    attributionText = "Sven Mandel / CC-BY-SA-4.0, via Wikimedia Commons",
                ),
            ),
            onShowLicenseInfo = {},
            contentWindowInsets = WindowInsets(top = 48.dp, bottom = 48.dp),
            applyDarkSystemBarIcons = false,
        )
    }
}

@Preview(
    name = "Fullscreen Querformat-Fenster kompakt",
    widthDp = 800,
    heightDp = 360,
    showBackground = true,
)
@Composable
private fun PreviewFullscreenImageZoomCompactLandscape() {
    RockharzPlanerTheme(darkTheme = true, applySystemBars = false) {
        FullscreenImageZoomContent(
            bitmap = null,
            bandName = "Feuerschwanz",
            countryEmoji = "🇩🇪",
            onDismiss = {},
            imageMeta = BandImage(
                imageId = "img_feuerschwanz_wacken_2024",
                url = "https://commons.wikimedia.org/wiki/File:Feuerschwanz_2024.jpg",
                caption = "Feuerschwanz live beim Wacken Open Air 2024",
                author = "Sven Mandel",
                license = LicenseInfo(
                    licenseName = "CC BY-SA 4.0",
                    spdxId = "CC-BY-SA-4.0",
                    attributionText = "Sven Mandel / CC-BY-SA-4.0, via Wikimedia Commons",
                ),
            ),
            onShowLicenseInfo = {},
            contentWindowInsets = WindowInsets(left = 48.dp, top = 24.dp, right = 48.dp, bottom = 24.dp),
            applyDarkSystemBarIcons = false,
        )
    }
}

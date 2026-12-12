package com.rhz2026bandplaner.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size

/**
 * Unveränderlicher Zoom- und Verschiebungszustand für den Vollbild-Bildbetrachter.
 */
data class FullscreenZoomTransform(
    val scale: Float = FullscreenZoomMath.MIN_SCALE,
    val offset: Offset = Offset.Zero,
)

/**
 * Reine, UI-unabhängige Berechnungslogik für den Vollbild-Zoom und begrenztes Verschieben (Pan).
 *
 * Sicherheits- und UX-Invarianten:
 * - Minimaler Zoomfaktor ist [MIN_SCALE] (`1f`, passend eingepasst via `ContentScale.Fit`).
 * - Maximaler Zoomfaktor ist [MAX_SCALE] (`5f`).
 * - Solange das Bild (horizontal oder vertikal) in den Viewport passt, ist der zulässige
 *   Verschiebebereich in der jeweiligen Achse exakt `0f` – das Bild kann niemals aus dem
 *   sichtbaren Bereich geschoben werden.
 * - Bei Verkleinerung (Pinch-out, `-`-Button, Orientierungs- oder Viewport-Änderung) wird der
 *   Versatz automatisch auf die neuen Grenzen zurückgeklemmt.
 */
object FullscreenZoomMath {

    const val MIN_SCALE: Float = 1f
    const val MAX_SCALE: Float = 5f
    const val ZOOM_BUTTON_STEP: Float = 0.5f
    const val DOUBLE_TAP_ZOOM_SCALE: Float = 2.5f
    private const val ZOOMED_EPSILON: Float = 0.05f

    /**
     * Berechnet die effektiv gerenderte Bildgröße innerhalb eines Viewports bei `ContentScale.Fit`.
     */
    fun calculateFittedSize(
        viewportWidth: Float,
        viewportHeight: Float,
        imageWidth: Float,
        imageHeight: Float,
    ): Size {
        if (!viewportWidth.isFinite() || !viewportHeight.isFinite() || viewportWidth <= 0f || viewportHeight <= 0f) {
            return Size.Zero
        }
        if (!imageWidth.isFinite() || !imageHeight.isFinite() || imageWidth <= 0f || imageHeight <= 0f) {
            return Size(viewportWidth, viewportHeight)
        }
        val fitFactor = minOf(viewportWidth / imageWidth, viewportHeight / imageHeight)
        return Size(
            width = imageWidth * fitFactor,
            height = imageHeight * fitFactor,
        )
    }

    /**
     * Berechnet die maximal zulässigen horizontalen (`x >= 0`) und vertikalen (`y >= 0`)
     * Pan-Grenzen unabhängig je Achse aus Viewport-Größe, tatsächlicher eingepasster Bildgröße
     * und aktivem Zoomfaktor.
     */
    fun calculateMaxPanBounds(
        viewportWidth: Float,
        viewportHeight: Float,
        imageWidth: Float,
        imageHeight: Float,
        scale: Float,
    ): Offset {
        if (!scale.isFinite()) return Offset.Zero
        val clampedScale = scale.coerceIn(MIN_SCALE, MAX_SCALE)
        if (clampedScale <= MIN_SCALE) return Offset.Zero

        val fitted = calculateFittedSize(viewportWidth, viewportHeight, imageWidth, imageHeight)
        if (fitted.width <= 0f || fitted.height <= 0f) return Offset.Zero

        val maxX = ((fitted.width * clampedScale - viewportWidth) / 2f).coerceAtLeast(0f)
        val maxY = ((fitted.height * clampedScale - viewportHeight) / 2f).coerceAtLeast(0f)
        return Offset(maxX, maxY)
    }

    /**
     * Begrenzt einen Versatz unabhängig auf `[-maxX, +maxX]` und `[-maxY, +maxY]`.
     */
    fun clampOffset(
        offset: Offset,
        viewportWidth: Float,
        viewportHeight: Float,
        imageWidth: Float,
        imageHeight: Float,
        scale: Float,
    ): Offset {
        val bounds = calculateMaxPanBounds(
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            imageWidth = imageWidth,
            imageHeight = imageHeight,
            scale = scale,
        )
        val safeX = if (offset.x.isFinite()) offset.x.coerceIn(-bounds.x, bounds.x) else 0f
        val safeY = if (offset.y.isFinite()) offset.y.coerceIn(-bounds.y, bounds.y) else 0f
        return Offset(safeX, safeY)
    }

    /**
     * Wendet eine Pinch-/Pan-Geste (inkl. Fokus-Zoom um [centroid]) an und klemmt Ergebnis sauber.
     */
    fun applyTransformGesture(
        current: FullscreenZoomTransform,
        centroid: Offset,
        pan: Offset,
        zoomChange: Float,
        viewportWidth: Float,
        viewportHeight: Float,
        imageWidth: Float,
        imageHeight: Float,
    ): FullscreenZoomTransform {
        val safeZoom = if (zoomChange.isFinite() && zoomChange > 0f) zoomChange else 1f
        val safePan = Offset(
            x = if (pan.x.isFinite()) pan.x else 0f,
            y = if (pan.y.isFinite()) pan.y else 0f,
        )
        val oldScale = current.scale.coerceIn(MIN_SCALE, MAX_SCALE)
        val newScale = (oldScale * safeZoom).coerceIn(MIN_SCALE, MAX_SCALE)

        if (newScale <= MIN_SCALE) {
            return FullscreenZoomTransform(scale = MIN_SCALE, offset = Offset.Zero)
        }

        val scaleRatio = newScale / oldScale
        val rawOffset = if (
            viewportWidth > 0f && viewportHeight > 0f &&
            centroid.x.isFinite() && centroid.y.isFinite()
        ) {
            val viewportCenter = Offset(viewportWidth / 2f, viewportHeight / 2f)
            val centroidFromCenter = centroid - viewportCenter
            Offset(
                x = current.offset.x * scaleRatio + centroidFromCenter.x * (1f - scaleRatio) + safePan.x,
                y = current.offset.y * scaleRatio + centroidFromCenter.y * (1f - scaleRatio) + safePan.y,
            )
        } else {
            Offset(
                x = current.offset.x * scaleRatio + safePan.x,
                y = current.offset.y * scaleRatio + safePan.y,
            )
        }

        val clampedOffset = clampOffset(
            offset = rawOffset,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            imageWidth = imageWidth,
            imageHeight = imageHeight,
            scale = newScale,
        )
        return FullscreenZoomTransform(scale = newScale, offset = clampedOffset)
    }

    /**
     * Wendet einen schrittweisen Zoom-Befehl (`+` / `-`-Buttons) an und klemmt den Versatz nach.
     */
    fun applyZoomButtonStep(
        current: FullscreenZoomTransform,
        deltaScale: Float,
        viewportWidth: Float,
        viewportHeight: Float,
        imageWidth: Float,
        imageHeight: Float,
    ): FullscreenZoomTransform {
        if (!deltaScale.isFinite()) {
            return reclampForViewport(current, viewportWidth, viewportHeight, imageWidth, imageHeight)
        }
        val oldScale = current.scale.coerceIn(MIN_SCALE, MAX_SCALE)
        val newScale = (oldScale + deltaScale).coerceIn(MIN_SCALE, MAX_SCALE)
        if (newScale <= MIN_SCALE) {
            return FullscreenZoomTransform(scale = MIN_SCALE, offset = Offset.Zero)
        }
        val scaleRatio = newScale / oldScale
        val scaledOffset = Offset(
            x = current.offset.x * scaleRatio,
            y = current.offset.y * scaleRatio,
        )
        val clampedOffset = clampOffset(
            offset = scaledOffset,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            imageWidth = imageWidth,
            imageHeight = imageHeight,
            scale = newScale,
        )
        return FullscreenZoomTransform(scale = newScale, offset = clampedOffset)
    }

    /**
     * Schaltet per Doppeltipp zwischen `1f` (eingepasst & zentriert) und [targetScale] um.
     * Beim Hineinzoomen wird auf die angetippte Stelle fokussiert und strikt auf die Grenzen geklemmt.
     */
    fun toggleDoubleTapZoom(
        current: FullscreenZoomTransform,
        tapPosition: Offset,
        viewportWidth: Float,
        viewportHeight: Float,
        imageWidth: Float,
        imageHeight: Float,
        targetScale: Float = DOUBLE_TAP_ZOOM_SCALE,
    ): FullscreenZoomTransform {
        if (current.scale > MIN_SCALE + ZOOMED_EPSILON) {
            return reset()
        }
        val boundedTarget = targetScale.coerceIn(MIN_SCALE, MAX_SCALE)
        return applyTransformGesture(
            current = reset(),
            centroid = tapPosition,
            pan = Offset.Zero,
            zoomChange = boundedTarget / MIN_SCALE,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            imageWidth = imageWidth,
            imageHeight = imageHeight,
        )
    }

    /**
     * Klemmt einen bestehenden Zustand nach Größen- oder Orientierungswechsel auf den neuen Viewport.
     */
    fun reclampForViewport(
        current: FullscreenZoomTransform,
        viewportWidth: Float,
        viewportHeight: Float,
        imageWidth: Float,
        imageHeight: Float,
    ): FullscreenZoomTransform {
        val clampedScale = current.scale.coerceIn(MIN_SCALE, MAX_SCALE)
        val clampedOffset = clampOffset(
            offset = current.offset,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            imageWidth = imageWidth,
            imageHeight = imageHeight,
            scale = clampedScale,
        )
        return FullscreenZoomTransform(scale = clampedScale, offset = clampedOffset)
    }

    fun reset(): FullscreenZoomTransform = FullscreenZoomTransform(scale = MIN_SCALE, offset = Offset.Zero)

    /**
     * Erzeugt eine kompakte, immer vollständige Urheber- & Lizenzzeile für die untere Vollbild-Leiste.
     *
     * Regeln:
     * - Ein vorhandener `attributionText` bleibt vollständig und unverändert erhalten.
     * - Gleichwertige Lizenzschreibweisen (z. B. SPDX `CC-BY-SA-4.0` vs. Anzeigename `CC BY-SA 4.0`,
     *   `CC-BY-3.0` vs. `CC BY 3.0`, `CC0-1.0` vs. `CC0 1.0`, Groß-/Kleinschreibung und Trenner
     *   wie Leerzeichen, `-`, `_`) werden erkannt und nicht doppelt angehängt.
     * - Unterschiedliche Lizenzbedingungen (`CC BY 4.0` vs. `CC BY-SA 4.0` vs. `CC BY-NC 4.0`),
     *   unterschiedliche Versionen (`3.0` vs. `4.0`) oder Portierungen (`3.0 DE` vs. `3.0`) bleiben
     *   strikt unterscheidbar; im Zweifel wird die Lizenzangabe nicht unterdrückt.
     */
    fun formatAttributionLine(
        author: String?,
        licenseName: String?,
        attributionText: String?,
        spdxId: String? = null,
    ): String {
        val explicitAttr = attributionText?.trim().orEmpty()
        val cleanAuthor = author?.trim().orEmpty()
        val cleanLicense = licenseName?.trim().orEmpty()
        val cleanSpdx = spdxId?.trim().orEmpty()
        return buildString {
            if (explicitAttr.isNotEmpty()) {
                append(explicitAttr)
                if (cleanAuthor.isNotEmpty() && !containsNormalizedAuthor(explicitAttr, cleanAuthor)) {
                    append(" · ")
                    append(cleanAuthor)
                }
                if (
                    cleanLicense.isNotEmpty() &&
                    !containsEquivalentLicense(
                        text = explicitAttr,
                        licenseName = cleanLicense,
                        spdxId = cleanSpdx.ifEmpty { null },
                    )
                ) {
                    append(" · ")
                    append(cleanLicense)
                }
            } else {
                append(cleanAuthor.ifEmpty { "Unbekannt" })
                if (cleanLicense.isNotEmpty()) {
                    append(" · ")
                    append(cleanLicense)
                }
            }
        }
    }

    private data class LicenseToken(
        val norm: String,
        val start: Int,
        val endExclusive: Int,
    )

    private val licenseTokenRegex = Regex("""[A-Za-z0-9]+(?:\.[0-9]+)*\+?""")
    private val internalLicenseSeparatorRegex = Regex("""[\s\-_]+""")
    private val whitespaceCollapseRegex = Regex("""\s+""")
    private val versionTokenRegex = Regex("""\d+(?:\.[0-9]+)*\+?""")
    private val twoLetterPortCodeRegex = Regex("""[a-z]{2}""")
    private val ccClauseOrPrefixTokens = setOf("cc", "cc0", "by", "sa", "nc", "nd")
    private val ccClauseTokens = setOf("by", "sa", "nc", "nd")
    private val nonRestrictiveCcDisplaySuffixes = setOf("international", "unported", "generic", "universal")

    private fun tokenizeLicenseText(raw: String): List<LicenseToken> =
        licenseTokenRegex.findAll(raw).map { match ->
            LicenseToken(
                norm = match.value.lowercase(java.util.Locale.ROOT),
                start = match.range.first,
                endExclusive = match.range.last + 1,
            )
        }.toList()

    private fun containsNormalizedAuthor(text: String, author: String): Boolean {
        val normalizedText = text.replace(whitespaceCollapseRegex, " ")
        val normalizedAuthor = author.replace(whitespaceCollapseRegex, " ")
        return normalizedText.contains(normalizedAuthor, ignoreCase = true)
    }

    /**
     * Prüft konservativ und grenzenbewusst, ob [text] bereits eine zu [licenseName] (oder einem dazu
     * konsistenten [spdxId]) gleichwertige Lizenzbezeichnung enthält.
     */
    internal fun containsEquivalentLicense(
        text: String,
        licenseName: String?,
        spdxId: String? = null,
    ): Boolean {
        val cleanLicense = licenseName?.trim().orEmpty()
        if (text.isBlank() || cleanLicense.isEmpty()) return false

        val textTokens = tokenizeLicenseText(text)
        if (textTokens.isEmpty()) return false

        val licenseTokens = tokenizeLicenseText(cleanLicense).map { it.norm }
        if (licenseTokens.isEmpty()) return false

        val candidateSequences = mutableListOf(licenseTokens)

        // Optional: Nicht-einschränkenden CC-Anzeigesuffix (z. B. "International" / "Unported" / "Universal")
        // nur dann als Äquivalent zulassen, wenn die Kern-Lizenz (inkl. Version) vollständig erhalten bleibt.
        val trimmedLicenseTokens = if (
            licenseTokens.size >= 3 &&
            licenseTokens.last() in nonRestrictiveCcDisplaySuffixes &&
            versionTokenRegex.matches(licenseTokens[licenseTokens.lastIndex - 1])
        ) {
            licenseTokens.dropLast(1)
        } else {
            licenseTokens
        }
        if (trimmedLicenseTokens != licenseTokens) {
            candidateSequences.add(trimmedLicenseTokens)
        }

        val cleanSpdx = spdxId?.trim().orEmpty()
        if (cleanSpdx.isNotEmpty()) {
            val spdxTokens = tokenizeLicenseText(cleanSpdx).map { it.norm }
            // spdxId nur berücksichtigen, wenn er semantisch exakt dem licenseName (ggf. ohne Standard-Suffix) entspricht
            if (spdxTokens.isNotEmpty() && (spdxTokens == licenseTokens || spdxTokens == trimmedLicenseTokens)) {
                candidateSequences.add(spdxTokens)
            }
        }

        return candidateSequences.distinct().any { candidate ->
            matchesLicenseTokenSequenceWithBoundaries(text, textTokens, candidate)
        }
    }

    private fun matchesLicenseTokenSequenceWithBoundaries(
        rawText: String,
        textTokens: List<LicenseToken>,
        candidate: List<String>,
    ): Boolean {
        val k = candidate.size
        if (k == 0 || textTokens.size < k) return false

        for (start in 0..(textTokens.size - k)) {
            var tokensEqual = true
            for (j in 0 until k) {
                if (textTokens[start + j].norm != candidate[j]) {
                    tokensEqual = false
                    break
                }
            }
            if (!tokensEqual) continue

            // Interne Trennzeichen zwischen den Lizenztokens dürfen nur Leerzeichen, '-' oder '_' sein
            var validInternalSeps = true
            for (j in 0 until k - 1) {
                val sep = rawText.substring(textTokens[start + j].endExclusive, textTokens[start + j + 1].start)
                if (!internalLicenseSeparatorRegex.matches(sep)) {
                    validInternalSeps = false
                    break
                }
            }
            if (!validInternalSeps) continue

            // Linke Grenze prüfen: Kein abgeschnittener Teil einer größeren CC-Lizenz (z. B. "BY-SA 4.0" in "CC-BY-NC-SA-4.0")
            if (start > 0) {
                val prevToken = textTokens[start - 1]
                val prevSep = rawText.substring(prevToken.endExclusive, textTokens[start].start)
                if (internalLicenseSeparatorRegex.matches(prevSep) && prevToken.norm in ccClauseOrPrefixTokens) {
                    continue
                }
            }

            // Rechte Grenze prüfen: Keine nachfolgende CC-Klausel, Version, "plus" oder 2-Buchstaben-Portierung (z. B. "3.0 DE")
            if (start + k < textTokens.size) {
                val lastMatched = textTokens[start + k - 1]
                val nextToken = textTokens[start + k]
                val nextSep = rawText.substring(lastMatched.endExclusive, nextToken.start)
                if (internalLicenseSeparatorRegex.matches(nextSep)) {
                    val nextNorm = nextToken.norm
                    val isDistinctTrailingQualifier =
                        nextNorm in ccClauseTokens ||
                            nextNorm == "plus" ||
                            versionTokenRegex.matches(nextNorm) ||
                            twoLetterPortCodeRegex.matches(nextNorm)
                    if (isDistinctTrailingQualifier) {
                        continue
                    }
                }
            }

            return true
        }
        return false
    }
}

/**
 * Stabile Semantik-Test-Tags für automatisierte Compose-UI-Sichtbarkeits- und Bounds-Tests
 * des Vollbild-Bildbetrachters.
 */
object FullscreenImageTestTags {
    const val ROOT = "fullscreen_image_root"
    const val SAFE_AREA = "fullscreen_image_safe_area"
    const val TOP_CONTROLS = "fullscreen_top_controls"
    const val CLOSE_BUTTON = "fullscreen_close_button"
    const val LICENSE_BUTTON = "fullscreen_license_button"
    const val ZOOM_IN_BUTTON = "fullscreen_zoom_in_button"
    const val ZOOM_OUT_BUTTON = "fullscreen_zoom_out_button"
    const val RESET_BUTTON = "fullscreen_reset_button"
    const val VIEWPORT = "fullscreen_image_viewport"
    const val IMAGE_CONTENT = "fullscreen_image_content"
    const val ATTRIBUTION_BAR = "fullscreen_attribution_bar"
    const val CAPTION_TEXT = "fullscreen_caption_text"
    const val ATTRIBUTION_TEXT = "fullscreen_attribution_text"
}

package com.rhz2026bandplaner

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rhz2026bandplaner.data.BandImage
import com.rhz2026bandplaner.data.LicenseInfo
import com.rhz2026bandplaner.ui.FullscreenImageTestTags
import com.rhz2026bandplaner.ui.FullscreenImageZoomContent
import com.rhz2026bandplaner.ui.theme.RockharzPlanerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Automatisierte Compose-UI-Sichtbarkeits-, Semantik- und Bounds-Tests für den Vollbild-Bildbetrachter (Phase 09D).
 *
 * Prüft nicht bloß `assertExists()`, sondern tatsächliche `assertIsDisplayed()`-Sichtbarkeit sowie
 * reale, dynamisch am tatsächlich gerenderten `ROOT`-Container gemessene Fenster-/Safe-Area-Grenzen
 * (`getBoundsInRoot` / `getUnclippedBoundsInRoot`), inkl. `useUnmergedTree = true` für die innerhalb
 * der klickbaren `ATTRIBUTION_BAR` zusammengeführten Kind-Textknoten:
 * 1. Bildunterschrift, Fotograf/Urheber und Lizenz liegen vollständig oberhalb der Android-Navigationsleiste,
 * 2. reale `#10`-Metadaten (`Sabaton` mit `CC BY 3.0`, `Accept v2` / `Feuerschwanz` mit `Sven Mandel / CC-BY-SA-4.0`)
 *    erscheinen ohne Lizenzdopplung,
 * 3. Top-Leiste, geklippter Zoom-Viewport und untere Attributionsleiste überlappen sich niemals,
 * 4. Zweifinger-Pinch-Zoom, `+`, `-`, Doppeltipp, `Reset` und Pan lassen den geklippten Bildbereich
 *    strikt im Viewport oberhalb der unteren Leiste und verschieben `ATTRIBUTION_BAR` um `0 dp`,
 * 5. lange Texte, große Systemschrift (`1.8x`), 3-Button-Leisten und kompakte Querformat-Fenster
 *    bleiben auf jeder realen Emulator-Fenstergröße nutzbar und ohne Abschneiden.
 */
@RunWith(AndroidJUnit4::class)
class Phase09DFullscreenImageUiAndroidTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val toleranceDp: Dp = 1.dp

    private fun sabatonMeta() = BandImage(
        imageId = "img_sabaton_norway_2010",
        url = "https://commons.wikimedia.org/wiki/File:Sabaton_Norway_Rock_2010.jpg",
        caption = "Sabaton live beim Norway Rock Festival 2010",
        author = "Dark Apostrophe",
        width = 960,
        height = 720,
        license = LicenseInfo(
            licenseName = "CC BY 3.0",
            spdxId = "CC-BY-3.0",
            url = "https://creativecommons.org/licenses/by/3.0/",
            attributionText = "Dark Apostrophe, CC BY 3.0, via Wikimedia Commons",
        ),
    )

    private fun acceptV2PortraitMeta() = BandImage(
        imageId = "img_accept_wacken_2024_v2",
        url = "https://commons.wikimedia.org/wiki/File:Accept_Wacken_2024_v2.jpg",
        caption = "Accept live beim Wacken Open Air 2024 (Bühnenaufnahme Hochformat)",
        author = "Sven Mandel",
        width = 960,
        height = 1440,
        license = LicenseInfo(
            licenseName = "CC BY-SA 4.0",
            spdxId = "CC-BY-SA-4.0",
            url = "https://creativecommons.org/licenses/by-sa/4.0/",
            attributionText = "Sven Mandel / CC-BY-SA-4.0, via Wikimedia Commons",
        ),
    )

    private fun feuerschwanzMeta() = BandImage(
        imageId = "img_feuerschwanz_wacken_2024",
        url = "https://commons.wikimedia.org/wiki/File:Feuerschwanz_Wacken_2024.jpg",
        caption = "Feuerschwanz live beim Wacken Open Air 2024",
        author = "Sven Mandel",
        width = 960,
        height = 1440,
        license = LicenseInfo(
            licenseName = "CC BY-SA 4.0",
            spdxId = "CC-BY-SA-4.0",
            url = "https://creativecommons.org/licenses/by-sa/4.0/",
            attributionText = "Sven Mandel / CC-BY-SA-4.0, via Wikimedia Commons",
        ),
    )

    private fun heavysaurusMeta() = BandImage(
        imageId = "img_heavysaurus_live_2026",
        url = "https://commons.wikimedia.org/wiki/File:Heavysaurus_2026.jpg",
        caption = "Heavysaurus live in Erfurt (2026)",
        author = "Steffen Prößdorf",
        width = 960,
        height = 640,
        license = LicenseInfo(
            licenseName = "CC BY-SA 4.0",
            spdxId = "CC-BY-SA-4.0",
            url = "https://creativecommons.org/licenses/by-sa/4.0/",
            attributionText = "Steffen Prößdorf, CC BY-SA 4.0, via Wikimedia Commons",
        ),
    )

    private data class SafeAreaSnapshot(
        val root: DpRect,
        val topBar: DpRect,
        val viewport: DpRect,
        val attributionBar: DpRect,
        val usableBottom: Dp,
    )

    private fun readViewportZoomScale(): Float {
        val node = composeRule.onNodeWithTag(FullscreenImageTestTags.VIEWPORT)
            .fetchSemanticsNode("Viewport-Knoten für Zoom-Prüfung nicht gefunden")
        val stateDesc = node.config.getOrElse(SemanticsProperties.StateDescription) { "" }
        val match = Regex("""Zoom\s+([0-9]+(?:\.[0-9]+)?)x""").find(stateDesc)
        assertNotNull("Unerwartetes Zoom-Format in StateDescription: '$stateDesc'", match)
        return match!!.groupValues[1].toFloat()
    }

    private fun assertStrictSafeAreaLayout(
        leftInset: Dp = 0.dp,
        topInset: Dp,
        rightInset: Dp = 0.dp,
        bottomInset: Dp,
        expectCaption: Boolean = true,
        expectedAttributionText: String? = null,
    ): SafeAreaSnapshot {
        val rootBounds = composeRule.onNodeWithTag(FullscreenImageTestTags.ROOT)
            .assertIsDisplayed()
            .getBoundsInRoot()
        assertTrue("ROOT-Breite muss positiv sein (war ${rootBounds.width})", rootBounds.width >= 240.dp)
        assertTrue("ROOT-Höhe muss positiv sein (war ${rootBounds.height})", rootBounds.height >= 240.dp)

        val topBar = composeRule.onNodeWithTag(FullscreenImageTestTags.TOP_CONTROLS)
            .assertIsDisplayed()
            .getBoundsInRoot()
        val viewport = composeRule.onNodeWithTag(FullscreenImageTestTags.VIEWPORT)
            .assertIsDisplayed()
            .getBoundsInRoot()
        val attributionBar = composeRule.onNodeWithTag(FullscreenImageTestTags.ATTRIBUTION_BAR)
            .assertIsDisplayed()
            .getBoundsInRoot()

        // ATTRIBUTION_BAR trägt Modifier.clickable(...) und führt Kind-Semantikknoten im Merged Tree zusammen;
        // CAPTION_TEXT und ATTRIBUTION_TEXT müssen daher über useUnmergedTree = true geprüft werden.
        val attributionTextNode = composeRule.onNodeWithTag(
            FullscreenImageTestTags.ATTRIBUTION_TEXT,
            useUnmergedTree = true,
        ).assertIsDisplayed()
        if (expectedAttributionText != null) {
            attributionTextNode.assertTextEquals(expectedAttributionText)
        }
        val attributionText = attributionTextNode.getBoundsInRoot()

        val usableLeft = rootBounds.left + leftInset
        val usableTop = rootBounds.top + topInset
        val usableRight = rootBounds.right - rightInset
        val usableBottom = rootBounds.bottom - bottomInset

        // Top-Leiste liegt vollständig unterhalb der Statusleiste/Cutout
        assertTrue(
            "Top-Leiste (${topBar.top}) darf nicht in die Statusleiste ($usableTop) ragen",
            topBar.top >= usableTop - toleranceDp,
        )
        // Keine Überlappung zwischen Top-Leiste und Bild-Viewport
        assertTrue(
            "Bild-Viewport (${viewport.top}) darf Top-Leiste (${topBar.bottom}) nicht überlappen",
            viewport.top >= topBar.bottom - toleranceDp,
        )
        assertTrue(
            "Bild-Viewport muss sichtbare Höhe behalten (war ${viewport.height})",
            viewport.height >= 100.dp,
        )
        // Keine Überlappung zwischen Bild-Viewport und unterer Urheber-/Lizenzleiste
        assertTrue(
            "Untere Leiste (${attributionBar.top}) darf Bild-Viewport (${viewport.bottom}) nicht überlappen",
            attributionBar.top >= viewport.bottom - toleranceDp,
        )
        // Kritische Abnahmebedingung: Untere Leiste liegt VOLLSTÄNDIG oberhalb der Android-Navigationsleiste
        assertTrue(
            "Untere Leiste (${attributionBar.bottom}) ragt in die Navigationsleiste / aus dem Fenster (usableBottom=$usableBottom)",
            attributionBar.bottom <= usableBottom + toleranceDp,
        )
        assertTrue(
            "Untere Leiste muss innerhalb horizontaler Insets liegen (${attributionBar.left}..${attributionBar.right} vs $usableLeft..$usableRight)",
            attributionBar.left >= usableLeft - toleranceDp && attributionBar.right <= usableRight + toleranceDp,
        )

        // Geklippter Bildinhalt bleibt strikt innerhalb des Viewports und oberhalb der unteren Leiste
        val imageClipped = composeRule.onNodeWithTag(
            FullscreenImageTestTags.IMAGE_CONTENT,
            useUnmergedTree = true,
        ).assertIsDisplayed().getBoundsInRoot()
        assertTrue(
            "Geklippter Bildinhalt (${imageClipped.top}..${imageClipped.bottom}) darf Viewport (${viewport.top}..${viewport.bottom}) nicht verlassen",
            imageClipped.top >= viewport.top - toleranceDp && imageClipped.bottom <= viewport.bottom + toleranceDp,
        )
        assertTrue(
            "Geklippter Bildinhalt (${imageClipped.bottom}) darf untere Leiste (${attributionBar.top}) nicht überdecken",
            imageClipped.bottom <= attributionBar.top + toleranceDp && imageClipped.bottom <= usableBottom + toleranceDp,
        )

        // Fotograf & Lizenz sind sofort sichtbar und innerhalb der unteren Leiste oberhalb der Navigationsleiste
        assertTrue(
            "Urheber-/Lizenzzeile muss positive Höhe besitzen (war ${attributionText.height})",
            attributionText.height > 8.dp,
        )
        assertTrue(
            "Urheber-/Lizenzzeile (${attributionText.bottom}) muss vollständig oberhalb der Navigationsleiste ($usableBottom) liegen",
            attributionText.bottom <= usableBottom + toleranceDp,
        )
        assertTrue(
            "Urheber-/Lizenzzeile (${attributionText.top}..${attributionText.bottom}) muss innerhalb der unteren Leiste (${attributionBar.top}..${attributionBar.bottom}) liegen",
            attributionText.top >= attributionBar.top - toleranceDp &&
                attributionText.bottom <= attributionBar.bottom + toleranceDp,
        )

        if (expectCaption) {
            val caption = composeRule.onNodeWithTag(
                FullscreenImageTestTags.CAPTION_TEXT,
                useUnmergedTree = true,
            ).assertIsDisplayed().getBoundsInRoot()
            assertTrue("Bildunterschrift muss positive Höhe besitzen", caption.height > 8.dp)
            assertTrue(
                "Bildunterschrift (${caption.bottom}) muss oberhalb der Urheberzeile (${attributionText.top}) liegen",
                caption.bottom <= attributionText.top + toleranceDp,
            )
            assertTrue(
                "Bildunterschrift muss vollständig innerhalb der unteren Leiste liegen",
                caption.top >= attributionBar.top - toleranceDp &&
                    caption.bottom <= usableBottom + toleranceDp,
            )
        }

        return SafeAreaSnapshot(
            root = rootBounds,
            topBar = topBar,
            viewport = viewport,
            attributionBar = attributionBar,
            usableBottom = usableBottom,
        )
    }

    @Test
    fun oneLineCaption_pixel10Insets_attributionBarCompletelyAboveNavigationBar() {
        val bitmap = ImageBitmap(960, 720)
        composeRule.setContent {
            RockharzPlanerTheme(darkTheme = true, applySystemBars = false) {
                Box(
                    modifier = Modifier
                        .widthIn(max = 412.dp)
                        .heightIn(max = 915.dp)
                        .fillMaxSize(),
                ) {
                    FullscreenImageZoomContent(
                        bitmap = bitmap,
                        bandName = "Sabaton",
                        countryEmoji = "🇸🇪",
                        onDismiss = {},
                        imageMeta = sabatonMeta(),
                        onShowLicenseInfo = {},
                        contentWindowInsets = WindowInsets(top = 52.dp, bottom = 24.dp),
                        applyDarkSystemBarIcons = false,
                    )
                }
            }
        }

        assertStrictSafeAreaLayout(
            topInset = 52.dp,
            bottomInset = 24.dp,
            expectedAttributionText = "Dark Apostrophe, CC BY 3.0, via Wikimedia Commons",
        )
        val unclippedAttr = composeRule.onNodeWithTag(
            FullscreenImageTestTags.ATTRIBUTION_TEXT,
            useUnmergedTree = true,
        ).getUnclippedBoundsInRoot()
        val clippedAttr = composeRule.onNodeWithTag(
            FullscreenImageTestTags.ATTRIBUTION_TEXT,
            useUnmergedTree = true,
        ).getBoundsInRoot()
        assertTrue(
            "Urheber-/Lizenztext darf bei 1-zeiliger Bildunterschrift nicht abgeschnitten sein",
            unclippedAttr.bottom <= clippedAttr.bottom + toleranceDp,
        )
    }

    @Test
    fun twoLineAcceptV2Portrait_gestureAndThreeButtonNavBar_allLinesVisibleAboveNavBar() {
        val bitmap = ImageBitmap(960, 1440)
        // Strengerer Test mit 48.dp (3-Button-Navigationsleiste) auf Hochformat-Motiv + realer Sven-Mandel-Schreibweise
        composeRule.setContent {
            RockharzPlanerTheme(darkTheme = true, applySystemBars = false) {
                Box(
                    modifier = Modifier
                        .widthIn(max = 412.dp)
                        .heightIn(max = 915.dp)
                        .fillMaxSize(),
                ) {
                    FullscreenImageZoomContent(
                        bitmap = bitmap,
                        bandName = "Accept",
                        countryEmoji = "🇩🇪",
                        onDismiss = {},
                        imageMeta = acceptV2PortraitMeta(),
                        onShowLicenseInfo = {},
                        contentWindowInsets = WindowInsets(top = 52.dp, bottom = 48.dp),
                        applyDarkSystemBarIcons = false,
                    )
                }
            }
        }

        assertStrictSafeAreaLayout(
            topInset = 52.dp,
            bottomInset = 48.dp,
            expectedAttributionText = "Sven Mandel / CC-BY-SA-4.0, via Wikimedia Commons",
        )
        val unclippedCaption = composeRule.onNodeWithTag(
            FullscreenImageTestTags.CAPTION_TEXT,
            useUnmergedTree = true,
        ).getUnclippedBoundsInRoot()
        val clippedCaption = composeRule.onNodeWithTag(
            FullscreenImageTestTags.CAPTION_TEXT,
            useUnmergedTree = true,
        ).getBoundsInRoot()
        assertTrue(
            "2-zeilige Accept-v2-Bildunterschrift muss im Hochformat vollständig ohne Abschneiden lesbar sein",
            unclippedCaption.bottom <= clippedCaption.bottom + toleranceDp,
        )
        val unclippedAttr = composeRule.onNodeWithTag(
            FullscreenImageTestTags.ATTRIBUTION_TEXT,
            useUnmergedTree = true,
        ).getUnclippedBoundsInRoot()
        val clippedAttr = composeRule.onNodeWithTag(
            FullscreenImageTestTags.ATTRIBUTION_TEXT,
            useUnmergedTree = true,
        ).getBoundsInRoot()
        assertTrue(
            "Accept-v2-Attributionszeile muss ohne Lizenzdopplung und ohne Abschneiden lesbar sein",
            unclippedAttr.bottom <= clippedAttr.bottom + toleranceDp,
        )
    }

    @Test
    fun zoomButtonsDoubleTapAndPan_neverMoveOrOverlapAttributionBar() {
        val bitmap = ImageBitmap(960, 1440)
        composeRule.setContent {
            RockharzPlanerTheme(darkTheme = true, applySystemBars = false) {
                Box(
                    modifier = Modifier
                        .widthIn(max = 412.dp)
                        .heightIn(max = 915.dp)
                        .fillMaxSize(),
                ) {
                    FullscreenImageZoomContent(
                        bitmap = bitmap,
                        bandName = "Feuerschwanz",
                        countryEmoji = "🇩🇪",
                        onDismiss = {},
                        imageMeta = feuerschwanzMeta(),
                        onShowLicenseInfo = {},
                        contentWindowInsets = WindowInsets(top = 52.dp, bottom = 24.dp),
                        applyDarkSystemBarIcons = false,
                    )
                }
            }
        }

        val before = assertStrictSafeAreaLayout(
            topInset = 52.dp,
            bottomInset = 24.dp,
            expectedAttributionText = "Sven Mandel / CC-BY-SA-4.0, via Wikimedia Commons",
        )

        // 1. + Button zweimal antippen -> Zoom erhöhen
        composeRule.onNodeWithTag(FullscreenImageTestTags.ZOOM_IN_BUTTON).performClick()
        composeRule.onNodeWithTag(FullscreenImageTestTags.ZOOM_IN_BUTTON).performClick()
        composeRule.waitForIdle()
        assertEquals(2.0f, readViewportZoomScale(), 0.02f)

        // 2. Verschiebegeste nach unten Richtung Navigationsleiste
        composeRule.onNodeWithTag(FullscreenImageTestTags.VIEWPORT).performTouchInput {
            swipe(
                start = Offset(centerX, top + 40f),
                end = Offset(centerX, bottom - 10f),
                durationMillis = 150L,
            )
        }
        composeRule.waitForIdle()

        val afterZoomAndPan = assertStrictSafeAreaLayout(
            topInset = 52.dp,
            bottomInset = 24.dp,
            expectedAttributionText = "Sven Mandel / CC-BY-SA-4.0, via Wikimedia Commons",
        )
        assertEquals(before.attributionBar.top.value, afterZoomAndPan.attributionBar.top.value, 1f)
        assertEquals(before.attributionBar.bottom.value, afterZoomAndPan.attributionBar.bottom.value, 1f)

        // 3. Doppeltipp (Zoom zurück auf 1x) & Reset
        composeRule.onNodeWithTag(FullscreenImageTestTags.VIEWPORT).performTouchInput {
            doubleClick(center)
        }
        composeRule.onNodeWithTag(FullscreenImageTestTags.ZOOM_OUT_BUTTON).performClick()
        composeRule.onNodeWithTag(FullscreenImageTestTags.RESET_BUTTON).performClick()
        composeRule.waitForIdle()
        assertEquals(1.0f, readViewportZoomScale(), 0.02f)

        val afterReset = assertStrictSafeAreaLayout(
            topInset = 52.dp,
            bottomInset = 24.dp,
            expectedAttributionText = "Sven Mandel / CC-BY-SA-4.0, via Wikimedia Commons",
        )
        assertEquals(before.attributionBar.top.value, afterReset.attributionBar.top.value, 1f)
        assertEquals(before.attributionBar.bottom.value, afterReset.attributionBar.bottom.value, 1f)
    }

    @Test
    fun twoFingerPinchZoomAndPan_keepsImageClippedAndAttributionBarUnmoved() {
        val bitmap = ImageBitmap(960, 1440)
        composeRule.setContent {
            RockharzPlanerTheme(darkTheme = true, applySystemBars = false) {
                Box(
                    modifier = Modifier
                        .widthIn(max = 412.dp)
                        .heightIn(max = 915.dp)
                        .fillMaxSize(),
                ) {
                    FullscreenImageZoomContent(
                        bitmap = bitmap,
                        bandName = "Accept",
                        countryEmoji = "🇩🇪",
                        onDismiss = {},
                        imageMeta = acceptV2PortraitMeta(),
                        onShowLicenseInfo = {},
                        contentWindowInsets = WindowInsets(top = 52.dp, bottom = 24.dp),
                        applyDarkSystemBarIcons = false,
                    )
                }
            }
        }

        val before = assertStrictSafeAreaLayout(
            topInset = 52.dp,
            bottomInset = 24.dp,
            expectedAttributionText = "Sven Mandel / CC-BY-SA-4.0, via Wikimedia Commons",
        )
        assertEquals(1.0f, readViewportZoomScale(), 0.02f)

        // 1. Echte Zweifinger-Pinch-Out-Geste (Auseinanderziehen) zum Hineinzoomen
        composeRule.onNodeWithTag(FullscreenImageTestTags.VIEWPORT).performTouchInput {
            val minSide = minOf(width, height).toFloat()
            val startHalfSpan = minSide * 0.10f
            val endHalfSpan = minSide * 0.36f
            pinch(
                start0 = Offset(centerX - startHalfSpan, centerY),
                end0 = Offset(centerX - endHalfSpan, centerY),
                start1 = Offset(centerX + startHalfSpan, centerY),
                end1 = Offset(centerX + endHalfSpan, centerY),
                durationMillis = 300L,
            )
        }
        composeRule.waitForIdle()

        val scaleAfterPinchOut = readViewportZoomScale()
        assertTrue(
            "Zweifinger-Pinch-Out muss den Zoomfaktor deutlich erhöhen (war $scaleAfterPinchOut)",
            scaleAfterPinchOut > 1.25f,
        )

        // 2. Anschließendes Verschieben Richtung unterer Leiste darf Bild nicht aus Viewport schieben
        composeRule.onNodeWithTag(FullscreenImageTestTags.VIEWPORT).performTouchInput {
            swipe(
                start = Offset(centerX, top + 30f),
                end = Offset(centerX, bottom - 15f),
                durationMillis = 180L,
            )
        }
        composeRule.waitForIdle()

        val afterPinchAndPan = assertStrictSafeAreaLayout(
            topInset = 52.dp,
            bottomInset = 24.dp,
            expectedAttributionText = "Sven Mandel / CC-BY-SA-4.0, via Wikimedia Commons",
        )
        assertEquals(before.attributionBar.top.value, afterPinchAndPan.attributionBar.top.value, 1f)
        assertEquals(before.attributionBar.bottom.value, afterPinchAndPan.attributionBar.bottom.value, 1f)

        // 3. Zweifinger-Pinch-In-Geste (Zusammenziehen) verkleinert wieder sauber
        composeRule.onNodeWithTag(FullscreenImageTestTags.VIEWPORT).performTouchInput {
            val minSide = minOf(width, height).toFloat()
            val startHalfSpan = minSide * 0.34f
            val endHalfSpan = minSide * 0.12f
            pinch(
                start0 = Offset(centerX - startHalfSpan, centerY),
                end0 = Offset(centerX - endHalfSpan, centerY),
                start1 = Offset(centerX + startHalfSpan, centerY),
                end1 = Offset(centerX + endHalfSpan, centerY),
                durationMillis = 300L,
            )
        }
        composeRule.waitForIdle()

        val scaleAfterPinchIn = readViewportZoomScale()
        assertTrue(
            "Zweifinger-Pinch-In muss Zoomfaktor wieder verringern ($scaleAfterPinchIn < $scaleAfterPinchOut)",
            scaleAfterPinchIn < scaleAfterPinchOut,
        )

        // 4. Reset stellt exakt 1.00x wieder her, untere Leiste unverändert
        composeRule.onNodeWithTag(FullscreenImageTestTags.RESET_BUTTON).performClick()
        composeRule.waitForIdle()
        assertEquals(1.0f, readViewportZoomScale(), 0.02f)

        val afterReset = assertStrictSafeAreaLayout(
            topInset = 52.dp,
            bottomInset = 24.dp,
            expectedAttributionText = "Sven Mandel / CC-BY-SA-4.0, via Wikimedia Commons",
        )
        assertEquals(before.attributionBar.top.value, afterReset.attributionBar.top.value, 1f)
        assertEquals(before.attributionBar.bottom.value, afterReset.attributionBar.bottom.value, 1f)
    }

    @Test
    fun largeSystemFontAndLongCaption_smallDisplay_photographerAndLicenseImmediatelyVisible() {
        val bitmap = ImageBitmap(960, 640)
        val longCaptionMeta = acceptV2PortraitMeta().copy(
            caption = "Accept live beim Wacken Open Air 2024 – sehr ausführliche Konzertbeschreibung über mehrere Zeilen zur Überprüfung von großer Systemschrift, kleinem Display und sicherer Begrenzung ohne Verdrängen der Urheber- und Lizenzzeile.",
        )

        composeRule.setContent {
            // Host-Displaydichte unverändert übernehmen (wichtig z. B. für 160-dpi-Testemulatoren),
            // nur fontScale gezielt auf 1.8x anheben.
            val hostDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = hostDensity.density, fontScale = 1.8f),
            ) {
                RockharzPlanerTheme(darkTheme = true, applySystemBars = false) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 360.dp)
                            .heightIn(max = 640.dp)
                            .fillMaxSize(),
                    ) {
                        FullscreenImageZoomContent(
                            bitmap = bitmap,
                            bandName = "Accept",
                            countryEmoji = "🇩🇪",
                            onDismiss = {},
                            imageMeta = longCaptionMeta,
                            onShowLicenseInfo = {},
                            contentWindowInsets = WindowInsets(top = 48.dp, bottom = 48.dp),
                            applyDarkSystemBarIcons = false,
                        )
                    }
                }
            }
        }

        // Fotograf & Lizenz müssen TROTZ 1.8x-Schrift und extrem langer Bildunterschrift
        // sofort beim Öffnen oberhalb der Navigationsleiste sichtbar sein.
        assertStrictSafeAreaLayout(
            topInset = 48.dp,
            bottomInset = 48.dp,
            expectedAttributionText = "Sven Mandel / CC-BY-SA-4.0, via Wikimedia Commons",
        )
    }

    @Test
    fun compactLandscapeWindow_withHorizontalCutouts_noClippingAndAttributionVisible() {
        val bitmap = ImageBitmap(960, 640)
        composeRule.setContent {
            RockharzPlanerTheme(darkTheme = true, applySystemBars = false) {
                Box(
                    modifier = Modifier
                        .widthIn(max = 800.dp)
                        .heightIn(max = 360.dp)
                        .fillMaxSize(),
                ) {
                    FullscreenImageZoomContent(
                        bitmap = bitmap,
                        bandName = "Heavysaurus",
                        countryEmoji = "🇩🇪",
                        onDismiss = {},
                        imageMeta = heavysaurusMeta(),
                        onShowLicenseInfo = {},
                        contentWindowInsets = WindowInsets(
                            left = 48.dp,
                            top = 24.dp,
                            right = 48.dp,
                            bottom = 24.dp,
                        ),
                        applyDarkSystemBarIcons = false,
                    )
                }
            }
        }

        assertStrictSafeAreaLayout(
            leftInset = 48.dp,
            topInset = 24.dp,
            rightInset = 48.dp,
            bottomInset = 24.dp,
            expectedAttributionText = "Steffen Prößdorf, CC BY-SA 4.0, via Wikimedia Commons",
        )
    }

    @Test
    fun licenseButtonAndAttributionRow_triggerLicenseInfoCallback() {
        var licenseClicks = 0
        var dismissClicks = 0

        composeRule.setContent {
            RockharzPlanerTheme(darkTheme = true, applySystemBars = false) {
                Box(
                    modifier = Modifier
                        .widthIn(max = 412.dp)
                        .heightIn(max = 915.dp)
                        .fillMaxSize(),
                ) {
                    FullscreenImageZoomContent(
                        bitmap = ImageBitmap(960, 720),
                        bandName = "Sabaton",
                        countryEmoji = "🇸🇪",
                        onDismiss = { dismissClicks++ },
                        imageMeta = sabatonMeta(),
                        onShowLicenseInfo = { licenseClicks++ },
                        contentWindowInsets = WindowInsets(top = 52.dp, bottom = 24.dp),
                        applyDarkSystemBarIcons = false,
                    )
                }
            }
        }

        composeRule.onNodeWithTag(FullscreenImageTestTags.LICENSE_BUTTON).performClick()
        assertEquals(1, licenseClicks)

        composeRule.onNodeWithTag(FullscreenImageTestTags.ATTRIBUTION_BAR).performClick()
        assertEquals(2, licenseClicks)

        composeRule.onNodeWithTag(FullscreenImageTestTags.CLOSE_BUTTON).performClick()
        assertEquals(1, dismissClicks)
    }
}

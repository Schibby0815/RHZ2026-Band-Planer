package com.rhz2026bandplaner

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rhz2026bandplaner.data.JsonSchemaValidator
import com.rhz2026bandplaner.data.SchemaType
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class JsonSchemaValidatorAndroidTest {

    @Test
    fun testProductionSchemas_loadAndValidateValidManifest_onAndroidRuntime() {
        val sampleManifestJson = """
            {
              "schemaVersion": 1,
              "latestYear": 2027,
              "years": [
                {
                  "festivalId": "rhz-2026",
                  "year": 2026,
                  "dataVersion": 1,
                  "dataUrl": "festival_2026.json",
                  "checksumSha256": "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
                }
              ]
            }
        """.trimIndent()

        val result = JsonSchemaValidator.validate(sampleManifestJson, SchemaType.MANIFEST)
        assertTrue("Manifest schema validation on Android runtime must succeed: ${result.errors}", result.isValid)
    }

    @Test
    fun testProductionSchemas_loadAndValidateValidThemes_onAndroidRuntime() {
        val sampleThemesJson = """
            [
              {
                "themeId": "theme_rockharz_2026",
                "name": "ROCKHARZ 2026 Theme",
                "festivalYearRef": 2026,
                "lightColors": {
                  "background": "#FFFFFF",
                  "surface": "#F5F5F5",
                  "primaryText": "#000000",
                  "secondaryText": "#666666",
                  "accent": "#FF5722",
                  "warning": "#FFC107",
                  "error": "#F44336"
                },
                "darkColors": {
                  "background": "#121212",
                  "surface": "#1E1E1E",
                  "primaryText": "#FFFFFF",
                  "secondaryText": "#AAAAAA",
                  "accent": "#FF7043",
                  "warning": "#FFD54F",
                  "error": "#E57373"
                }
              }
            ]
        """.trimIndent()

        val result = JsonSchemaValidator.validate(sampleThemesJson, SchemaType.THEMES)
        assertTrue("Themes schema validation on Android runtime must succeed: ${result.errors}", result.isValid)
    }
}

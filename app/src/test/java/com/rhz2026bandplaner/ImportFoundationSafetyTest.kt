package com.rhz2026bandplaner

import com.rhz2026bandplaner.data.CentralIdRegistry
import com.rhz2026bandplaner.data.EventType
import com.rhz2026bandplaner.data.FavoritesMigrationHelper
import com.rhz2026bandplaner.data.JsonSchemaValidator
import com.rhz2026bandplaner.data.Legacy2026IdentitySeed
import com.rhz2026bandplaner.data.MappingValidationEntry
import com.rhz2026bandplaner.data.RegisteredBandIdentity
import com.rhz2026bandplaner.data.RegisteredEventIdentity
import com.rhz2026bandplaner.data.SchemaType
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ImportFoundationSafetyTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    // --- 2A: Konkurrierende Registry-Instanzen & Dateischutz ---

    @Test
    fun testMultiInstance_saveToFile_preservesIntermediaryAdditions() {
        val file = File(tempFolder.root, "registry_multi_instance.json")
        val reg1 = Legacy2026IdentitySeed.createCentralIdRegistry()
        reg1.saveToFile(file)

        // Instance 2 loads file
        val reg2 = CentralIdRegistry.loadFromFile(file)

        // Instance 1 adds band A and saves
        val bandA = reg1.getOrRegisterBand("Multi Band A", internalSourceKey = "src_multi_a")
        reg1.saveToFile(file)

        // Instance 2 adds band B and saves to the same file
        val bandB = reg2.getOrRegisterBand("Multi Band B", internalSourceKey = "src_multi_b")
        reg2.saveToFile(file)

        // Reload from file - MUST contain both band A and band B!
        val reloaded = CentralIdRegistry.loadFromFile(file)
        val bandIds = reloaded.getAllBands().map { it.bandId }.toSet()
        assertTrue("Band A muss nach Mehrinstanzen-Speicherung erhalten geblieben sein", bandIds.contains(bandA.bandId))
        assertTrue("Band B muss nach Mehrinstanzen-Speicherung erhalten geblieben sein", bandIds.contains(bandB.bandId))
    }

    @Test
    fun testMultiInstance_outdatedSnapshotDoesNotOverwriteDiskRegistry() {
        val file = File(tempFolder.root, "registry_outdated_snapshot.json")
        val regInitial = Legacy2026IdentitySeed.createCentralIdRegistry()
        regInitial.saveToFile(file)

        // Snapshot A (older instance)
        val regSnapshotA = CentralIdRegistry.loadFromFile(file)

        // Instance B adds band and saves
        val regInstanceB = CentralIdRegistry.loadFromFile(file)
        val newBandB = regInstanceB.getOrRegisterBand("Band From Instance B", internalSourceKey = "src_b")
        regInstanceB.saveToFile(file)

        // Snapshot A saves without explicit reinitialization
        regSnapshotA.saveToFile(file)

        // File must still contain newBandB
        val reloaded = CentralIdRegistry.loadFromFile(file)
        val bandsMap = reloaded.getAllBands().associateBy { it.bandId }
        assertNotNull("Veralteter Snapshot darf zwischenzeitlich ergänzte Band nicht löschen", bandsMap[newBandB.bandId])
    }

    @Test
    fun testMultiInstance_corruptedExistingFileIsNotOverwritten_unlessExplicitReinit() {
        val file = File(tempFolder.root, "corrupted_registry.json")
        file.writeText("{ invalid json string }", Charsets.UTF_8)

        val reg = Legacy2026IdentitySeed.createCentralIdRegistry()
        try {
            reg.saveToFile(file, isExplicitReinitialization = false)
            fail("Speichern über beschädigte bestehende Registry-Datei muss fehlschlagen")
        } catch (e: IllegalStateException) {
            assertTrue("Fehlerursache muss Beschädigung erwähnen", e.message?.contains("Beschädigte bestehende Registry-Datei") == true)
        }

        // Must succeed with explicit reinitialization
        reg.saveToFile(file, isExplicitReinitialization = true)
        assertTrue(file.length() > 0)
        val reloaded = CentralIdRegistry.loadFromFile(file)
        assertEquals(58, reloaded.getAllBands().size)
    }

    // --- 2B: Tatsächlicher Migrationsabbruch & JSON-Validierung ohne Standardwerte ---

    @Test
    fun testControlledMigrationAbort_onInvalidFoundation_throwsIllegalStateException() {
        val invalidEntries = listOf(
            MappingValidationEntry(
                legacyEventId = "1",
                newEventId = "evt_rhz_2026_band_heavysaurus_live_1",
                bandId = "band_heavysaurus",
                cleanedArtistName = "Heavysaurus",
                festivalId = "invalid_festival_id", // Ungültig!
                festivalYear = 2026,
                eventTypeStr = "BAND"
            )
        )

        try {
            FavoritesMigrationHelper.migrateFavoritesWithMapping(
                legacyFavoriteIds = setOf("1"),
                mappingEntries = invalidEntries
            )
            fail("Migration mit ungültiger Migrationsgrundlage muss IllegalStateException werfen")
        } catch (e: IllegalStateException) {
            assertTrue("Fehlermeldung muss Abbrechen-Hinweis enthalten", e.message?.contains("Produktive Favoriten-Migration abgebrochen") == true)
        }
    }

    @Test
    fun testValidateMappingJson_doesNotReplaceMissingFieldsWithDefaults() {
        val jsonArrayWithMissingFields = JSONArray().apply {
            put(JSONObject().apply {
                put("legacyEventId", "1")
                // "festivalId" und "eventType" fehlen absichtlich!
            })
        }

        val issues = FavoritesMigrationHelper.validateMappingJson(jsonArrayWithMissingFields)
        assertFalse("Fehlende Pflichtfelder in JSON müssen als Fehler gemeldet werden", issues.isEmpty())
        assertTrue("Sollte Fehler wegen fehlender Pflichtfelder enthalten", issues.any { it.contains("Fehlendes Pflichtfeld") })
    }

    // --- 2C: Registry-Identitäten & Schlüsselerfordernis ---

    @Test
    fun testPersistedBandIdentity_requiresAtLeastOneIdentityKey() {
        val bandWithoutKeys = RegisteredBandIdentity(
            bandId = "band_no_keys",
            canonicalName = "No Key Band",
            internalSourceKey = null,
            musicBrainzId = null,
            spotifyId = null,
            wikidataId = null
        )

        val issues = CentralIdRegistry.detectCorruptedState(listOf(bandWithoutKeys), emptyList())
        assertFalse("Band ohne jeglichen Identitätsschlüssel muss abgelehnt werden", issues.isEmpty())
        assertTrue("Fehlermeldung muss fehlenden Schlüssel erwähnen", issues.any { it.contains("keinen internen oder externen Identitätsschlüssel") })
    }

    @Test
    fun testIdentityKeys_whitespaceTrimming_preventsContradictoryAssignments() {
        val band1 = RegisteredBandIdentity(
            bandId = "band_1",
            canonicalName = "Band One",
            musicBrainzId = " MB-100-TEST "
        )
        val band2 = RegisteredBandIdentity(
            bandId = "band_2",
            canonicalName = "Band Two",
            musicBrainzId = "MB-100-TEST"
        )

        val issues = CentralIdRegistry.detectCorruptedState(listOf(band1, band2), emptyList())
        assertFalse("Identische MusicBrainz-IDs mit Leerzeichen müssen als Doppel erkannt werden", issues.isEmpty())
        assertTrue("Doppelte MusicBrainz-ID muss gemeldet werden", issues.any { it.contains("Doppelte MusicBrainz-ID") })
    }

    // --- 2D: Schema-Sicherheit & Referenzprüfung ---

    @Test
    fun testSchema_validInternalRef_compilesAndEvaluatesCorrectly() {
        val schemaJson = """
            {
              "${'$'}schema": "http://json-schema.org/draft-07/schema#",
              "type": "object",
              "required": ["item"],
              "properties": {
                "item": { "${'$'}ref": "#/definitions/ItemType" }
              },
              "definitions": {
                "ItemType": {
                  "type": "object",
                  "required": ["id"],
                  "properties": {
                    "id": { "type": "string" }
                  }
                }
              }
            }
        """.trimIndent()

        val schema = JsonSchemaValidator.loadSchemaFromJsonString(schemaJson)
        assertNotNull("Gültiges Schema mit interner ${'$'}ref muss kompiliert werden", schema)
    }

    @Test
    fun testSchema_externalRef_isRejectedWithExplicitCause() {
        val schemaJson = """
            {
              "${'$'}schema": "http://json-schema.org/draft-07/schema#",
              "type": "object",
              "properties": {
                "external": { "${'$'}ref": "http://example.com/external.json#/definitions/Type" }
              }
            }
        """.trimIndent()

        try {
            JsonSchemaValidator.loadSchemaFromJsonString(schemaJson)
            fail("Schema mit externer ${'$'}ref muss abgelehnt werden")
        } catch (e: IllegalArgumentException) {
            assertTrue("Fehlermeldung muss unzulässige ${'$'}ref erwähnen: ${e.message}", e.message?.contains("Unzulässige \$ref-Referenz") == true)
        }
    }

    @Test
    fun testSchema_relativeRef_isRejected() {
        val schemaJson = """
            {
              "${'$'}schema": "http://json-schema.org/draft-07/schema#",
              "type": "object",
              "properties": {
                "relative": { "${'$'}ref": "other_schema.json#/type" }
              }
            }
        """.trimIndent()

        try {
            JsonSchemaValidator.loadSchemaFromJsonString(schemaJson)
            fail("Schema mit relativer ${'$'}ref muss abgelehnt werden")
        } catch (e: IllegalArgumentException) {
            assertTrue("Fehlermeldung muss unzulässige ${'$'}ref erwähnen", e.message?.contains("Unzulässige \$ref-Referenz") == true)
        }
    }

    @Test
    fun testSchema_externalOrRelativeId_isRejected() {
        val schemaJson = """
            {
              "${'$'}schema": "http://json-schema.org/draft-07/schema#",
              "${'$'}id": "http://example.com/schemas/my-schema.json",
              "type": "object"
            }
        """.trimIndent()

        try {
            JsonSchemaValidator.loadSchemaFromJsonString(schemaJson)
            fail("Schema mit externer ${'$'}id muss abgelehnt werden")
        } catch (e: IllegalArgumentException) {
            assertTrue("Fehlermeldung muss unzulässige Schema-ID erwähnen", e.message?.contains("Unzulässige Schema-ID") == true)
        }
    }

    @Test
    fun testSchema_unknownMetaSchema_isRejected() {
        val schemaJson = """
            {
              "${'$'}schema": "http://example.com/custom-unknown-metaschema#",
              "type": "object"
            }
        """.trimIndent()

        try {
            JsonSchemaValidator.loadSchemaFromJsonString(schemaJson)
            fail("Schema mit unbekanntem Metaschema muss abgelehnt werden")
        } catch (e: IllegalArgumentException) {
            assertTrue("Fehlermeldung muss unbekanntes Metaschema erwähnen", e.message?.contains("Unbekanntes oder nicht unterstütztes Metaschema") == true)
        }
    }
}

package com.rhz2026bandplaner.data

import com.fasterxml.jackson.core.JsonFactory
import com.fasterxml.jackson.core.JsonParser
import com.fasterxml.jackson.core.StreamReadConstraints
import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.MapperFeature
import com.fasterxml.jackson.databind.ObjectMapper
import com.networknt.schema.JsonSchema
import com.networknt.schema.JsonSchemaFactory
import com.networknt.schema.SpecVersion
import com.networknt.schema.ValidationMessage
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.concurrent.ConcurrentHashMap

enum class SchemaType(val schemaFileName: String) {
    MANIFEST("manifest.schema.json"),
    BANDS("bands.schema.json"),
    FESTIVAL_YEAR("festival_year.schema.json"),
    THEMES("themes.schema.json"),
    CHANGELOG("changelog.schema.json"),
    ID_REGISTRY("id_registry.schema.json"),
    PACKAGE_INDEX("package_index.schema.json")
}

data class SchemaValidationError(
    val schemaType: SchemaType,
    val path: String,
    val message: String
)

data class SchemaValidationResult(
    val isValid: Boolean,
    val errors: List<SchemaValidationError> = emptyList()
)

object JsonSchemaValidator {

    private const val MAX_PAYLOAD_BYTES: Int = 10 * 1024 * 1024 // 10 Megabyte Max Limit
    private const val MAX_NESTING_DEPTH: Int = 64

    private val strictDateFormatter: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
        .withResolverStyle(ResolverStyle.STRICT)

    private val jsonFactory = JsonFactory().apply {
        enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
        setStreamReadConstraints(
            StreamReadConstraints.builder()
                .maxNestingDepth(MAX_NESTING_DEPTH)
                .build()
        )
    }

    private val objectMapper = ObjectMapper(jsonFactory).apply {
        configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, true)
        configure(MapperFeature.ALLOW_COERCION_OF_SCALARS, false)
    }

    private val schemaFactory: JsonSchemaFactory by lazy {
        JsonSchemaFactory.builder(JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V7))
            .uriFetcher({ uri: java.net.URI ->
                throw IllegalArgumentException("Externe Schema-Referenzen sind unzulässig: '$uri'")
            }, "http", "https", "file", "ftp")
            .build()
    }

    private val schemaCache = ConcurrentHashMap<SchemaType, JsonSchema>()

    private fun checkSchemaForExternalRefs(node: JsonNode) {
        when {
            node.isObject -> {
                node.fields().forEach { (key, child) ->
                    if (key == "${'$'}ref" && child.isTextual) {
                        val refVal = child.asText()
                        if (!refVal.startsWith("#")) {
                            throw IllegalArgumentException("Unzulässige ${'$'}ref-Referenz: '$refVal'. Nur interne JSON-Pointer-Referenzen (beginnend mit '#') sind erlaubt.")
                        }
                    }
                    if ((key == "${'$'}id" || key == "id") && child.isTextual) {
                        val idVal = child.asText()
                        if (idVal.startsWith("http://") || idVal.startsWith("https://") ||
                            idVal.startsWith("file:") || idVal.startsWith("ftp:") ||
                            idVal.startsWith("classpath:") || idVal.startsWith("jar:") ||
                            idVal.contains("/") || idVal.endsWith(".json")
                        ) {
                            throw IllegalArgumentException("Unzulässige Schema-ID: '$idVal'")
                        }
                    }
                    if (key == "${'$'}schema" && child.isTextual) {
                        val schemaVal = child.asText()
                        val isKnown = schemaVal == "http://json-schema.org/draft-07/schema#" ||
                            schemaVal == "https://json-schema.org/draft-07/schema#" ||
                            schemaVal == "http://json-schema.org/draft-06/schema#" ||
                            schemaVal == "http://json-schema.org/draft-04/schema#"
                        if (!isKnown) {
                            throw IllegalArgumentException("Unbekanntes oder nicht unterstütztes Metaschema: '$schemaVal'")
                        }
                    }
                    checkSchemaForExternalRefs(child)
                }
            }
            node.isArray -> {
                node.forEach { checkSchemaForExternalRefs(it) }
            }
        }
    }

    internal fun loadSchemaFromJsonString(schemaJson: String): JsonSchema {
        val schemaNode = try {
            objectMapper.readTree(schemaJson)
                ?: throw IllegalArgumentException("Leeres Schema-Dokument.")
        } catch (e: Exception) {
            throw IllegalArgumentException("Beschädigtes Schema-JSON: ${e.message}", e)
        }
        checkSchemaForExternalRefs(schemaNode)
        return schemaFactory.getSchema(schemaNode)
    }

    private fun getSchema(type: SchemaType): JsonSchema {
        return schemaCache.computeIfAbsent(type) {
            val resourcePath = "/schema/${type.schemaFileName}"
            val inputStream = javaClass.getResourceAsStream(resourcePath)
                ?: throw IllegalArgumentException("Schema-Datei '$resourcePath' nicht im Classpath gefunden.")

            inputStream.use { stream ->
                val schemaJson = stream.readBytes().toString(Charsets.UTF_8)
                loadSchemaFromJsonString(schemaJson)
            }
        }
    }

    /**
     * Strikte Kalender-, Integer- und Datentypprüfungen in JSON-Bäumen.
     */
    private fun validateNodeTypesAndDates(jsonNode: JsonNode, type: SchemaType): List<SchemaValidationError> {
        val errors = mutableListOf<SchemaValidationError>()

        fun checkNode(node: JsonNode, currentPath: String) {
            when {
                node.isObject -> {
                    node.fields().forEach { (key, child) ->
                        val fieldPath = if (currentPath == "$") "$.$key" else "$currentPath.$key"

                        // Strict integer check
                        if (key == "year" || key == "dataVersion" || key == "foundedYear" ||
                            key == "schemaVersion" || key == "latestYear" || key == "festivalYearRef" ||
                            key == "slotIndex" || key == "version" || key == "packageSequence" || key == "sizeBytes"
                        ) {
                            if (child.isFloat || child.isDouble || child.isBigDecimal) {
                                errors.add(SchemaValidationError(type, fieldPath, "Integer-Feld '$key' darf keine Fließkommazahl sein: '${child.asText()}'"))
                            } else if (child.isIntegralNumber && !child.canConvertToInt()) {
                                errors.add(SchemaValidationError(type, fieldPath, "Integer-Wert '${child.asText()}' liegt außerhalb des 32-Bit Integer-Wertebereichs"))
                            }
                        }

                        if (child.isTextual) {
                            val textVal = child.asText()
                            if (key == "startDate" || key == "endDate" || key == "dayDate") {
                                try {
                                    LocalDate.parse(textVal, strictDateFormatter)
                                } catch (e: Exception) {
                                    errors.add(SchemaValidationError(type, fieldPath, "Ungültiges oder unmögliches Kalenderdatum '$textVal': ${e.message}"))
                                }
                            } else if (key == "startTime" || key == "endTime") {
                                try {
                                    LocalDateTime.parse(textVal)
                                } catch (e: Exception) {
                                    errors.add(SchemaValidationError(type, fieldPath, "Ungültiges oder unmögliches LocalDateTime-Format '$textVal': ${e.message}"))
                                }
                            } else if (key == "timestamp" || key == "publishedAt") {
                                try {
                                    OffsetDateTime.parse(textVal)
                                } catch (e: Exception) {
                                    errors.add(SchemaValidationError(type, fieldPath, "Ungültiger Zeitstempel mit erforderlicher Zeitzonen-Offset '$textVal': ${e.message}"))
                                }
                            }
                        }
                        checkNode(child, fieldPath)
                    }
                }
                node.isArray -> {
                    node.forEachIndexed { idx, item ->
                        checkNode(item, "$currentPath[$idx]")
                    }
                }
            }
        }

        checkNode(jsonNode, "$")
        return errors
    }

    /**
     * Validiert den übergebenen JSON-String und gibt das SchemaValidationResult sowie bei Erfolg den JsonNode zurück.
     */
    fun validateAndGetNode(jsonString: String, type: SchemaType): Pair<SchemaValidationResult, JsonNode?> {
        if (jsonString.toByteArray(Charsets.UTF_8).size > MAX_PAYLOAD_BYTES) {
            val res = SchemaValidationResult(
                isValid = false,
                errors = listOf(SchemaValidationError(type, "$", "JSON-Payload überschreitet maximale Größe von 10MB."))
            )
            return Pair(res, null)
        }

        val trimmed = jsonString.trim()
        if (trimmed.isEmpty()) {
            val res = SchemaValidationResult(
                isValid = false,
                errors = listOf(SchemaValidationError(type, "$", "JSON-String ist leer."))
            )
            return Pair(res, null)
        }

        // Strikte Jackson-Parsing-Verarbeitung auf Wurzelebene & Nachlauf-Prüfung
        val jsonNode: JsonNode = try {
            jsonFactory.createParser(jsonString).use { parser ->
                val node: JsonNode? = objectMapper.readTree(parser)
                if (node == null) {
                    val res = SchemaValidationResult(
                        isValid = false,
                        errors = listOf(SchemaValidationError(type, "$", "Leeres JSON-Dokument."))
                    )
                    return Pair(res, null)
                }
                if (parser.nextToken() != null) {
                    val res = SchemaValidationResult(
                        isValid = false,
                        errors = listOf(SchemaValidationError(type, "$", "Zusätzlicher Inhalt nach dem vollständigen JSON-Dokument erkannt."))
                    )
                    return Pair(res, null)
                }
                node
            }
        } catch (e: Exception) {
            val res = SchemaValidationResult(
                isValid = false,
                errors = listOf(SchemaValidationError(type, "$", "JSON-Syntaxfehler: ${e.message}"))
            )
            return Pair(res, null)
        }

        // Kontrollierter Schema-Abruf
        val schema = try {
            getSchema(type)
        } catch (e: Exception) {
            val res = SchemaValidationResult(
                isValid = false,
                errors = listOf(SchemaValidationError(type, "$", "Schema konnte nicht geladen werden: ${e.message}"))
            )
            return Pair(res, null)
        }

        // Kontrollierte Schema-Validierung
        val validationMessages: Set<ValidationMessage> = try {
            schema.validate(jsonNode)
        } catch (e: Exception) {
            val res = SchemaValidationResult(
                isValid = false,
                errors = listOf(SchemaValidationError(type, "$", "Fehler während der Schema-Validierung: ${e.message}"))
            )
            return Pair(res, null)
        }

        val schemaErrors = validationMessages.map { msg ->
            SchemaValidationError(
                schemaType = type,
                path = msg.path ?: "$",
                message = msg.message ?: "Unbekannter Schema-Validierungsfehler"
            )
        }

        val nodeTypeErrors = validateNodeTypesAndDates(jsonNode, type)
        val allErrors = schemaErrors + nodeTypeErrors

        return if (allErrors.isEmpty()) {
            Pair(SchemaValidationResult(isValid = true), jsonNode)
        } else {
            Pair(SchemaValidationResult(isValid = false, errors = allErrors), null)
        }
    }

    /**
     * Validiert den übergebenen JSON-String vollumfänglich und sicher gegen das angegebene Schema.
     */
    fun validate(jsonString: String, type: SchemaType): SchemaValidationResult {
        return validateAndGetNode(jsonString, type).first
    }
}

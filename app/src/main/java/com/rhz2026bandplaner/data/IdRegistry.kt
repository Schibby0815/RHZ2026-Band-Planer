package com.rhz2026bandplaner.data

import android.content.Context

object BandIdRegistry {
    private const val PREFS_NAME = "rockharz_band_id_registry"
    private val inMemoryMap = mutableMapOf<String, String>()

    fun getOrRegisterBandId(
        context: Context?,
        bandName: String,
        disambiguation: String? = null,
    ): String {
        val registryKey = bandName.lowercase().trim() + if (!disambiguation.isNullOrBlank()) "_$disambiguation" else ""
        if (inMemoryMap.containsKey(registryKey)) {
            return inMemoryMap[registryKey]!!
        }

        val prefs = context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs != null && prefs.contains(registryKey)) {
            val savedId = prefs.getString(registryKey, null)
            if (savedId != null) {
                inMemoryMap[registryKey] = savedId
                return savedId
            }
        }

        val generatedId = StableIdGenerator.generateBandId(bandName, disambiguation)
        inMemoryMap[registryKey] = generatedId
        prefs?.edit()?.putString(registryKey, generatedId)?.apply()

        return generatedId
    }

    fun clearRegistry() {
        inMemoryMap.clear()
    }
}

object EventIdRegistry {
    private const val PREFS_NAME = "rockharz_event_id_registry"
    private val inMemoryMap = mutableMapOf<String, String>()

    fun getOrRegisterEventId(
        context: Context?,
        festivalId: String,
        bandId: String,
        type: EventType,
        slotIndex: Int = 1,
    ): String {
        val registryKey = "${festivalId.lowercase()}_${bandId}_${type.name}_$slotIndex"
        if (inMemoryMap.containsKey(registryKey)) {
            return inMemoryMap[registryKey]!!
        }

        val prefs = context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs != null && prefs.contains(registryKey)) {
            val savedId = prefs.getString(registryKey, null)
            if (savedId != null) {
                inMemoryMap[registryKey] = savedId
                return savedId
            }
        }

        val generatedId = StableIdGenerator.generateEventId(festivalId, bandId, type, slotIndex)
        inMemoryMap[registryKey] = generatedId
        prefs?.edit()?.putString(registryKey, generatedId)?.apply()

        return generatedId
    }

    fun clearRegistry() {
        inMemoryMap.clear()
    }
}

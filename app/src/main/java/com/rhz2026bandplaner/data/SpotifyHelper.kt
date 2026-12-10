package com.rhz2026bandplaner.data

import java.net.URLEncoder

data class SpotifyLinkResult(
    val url: String,
    val isVerified: Boolean
)

object SpotifyHelper {

    val VERIFIED_ARTIST_MAP: Map<String, String> = mapOf(
        "band_arch_enemy" to "0DCw6lHkzh9t7f8Hb4Z0Sx",
        "band_tyr" to "6TmGNPW2oDM5uaXBILozGa"
    )

    val VERIFIED_ARTISTS: Map<String, String> = mapOf(
        "0DCw6lHkzh9t7f8Hb4Z0Sx" to "Arch Enemy",
        "6TmGNPW2oDM5uaXBILozGa" to "Týr"
    )

    private val VERIFIED_IDENTIFIERS: Map<String, Set<String>> = mapOf(
        "0DCw6lHkzh9t7f8Hb4Z0Sx" to setOf("arch enemy", "band_arch_enemy"),
        "6TmGNPW2oDM5uaXBILozGa" to setOf("týr", "tyr", "band_tyr", "band_t_r")
    )

    fun resolveSpotifyLink(bandId: String, bandName: String, spotifyId: String? = null): SpotifyLinkResult {
        val cleanBandId = bandId.trim()
        val cleanName = bandName.removeSuffix(" (Signing)").trim()
        val cleanSpId = spotifyId?.trim()?.takeIf { it.isNotEmpty() }

        if (cleanBandId.isNotEmpty()) {
            val expectedSpId = VERIFIED_ARTIST_MAP[cleanBandId]
            if (expectedSpId != null && (cleanSpId == null || cleanSpId == expectedSpId)) {
                return SpotifyLinkResult(
                    url = "https://open.spotify.com/artist/$expectedSpId",
                    isVerified = true
                )
            }
        } else if (cleanSpId != null && isVerifiedArtistCombination(cleanName, cleanSpId)) {
            // Nur wenn keine stabile bandId vorliegt, darf eine exakt verifizierte Name+Spotify-ID-Kombination greifen.
            return SpotifyLinkResult(
                url = "https://open.spotify.com/artist/$cleanSpId",
                isVerified = true
            )
        }

        val encodedQuery = try {
            URLEncoder.encode(cleanName, "UTF-8").replace("+", "%20")
        } catch (_: Exception) {
            cleanName.replace(" ", "%20")
        }

        return SpotifyLinkResult(
            url = "https://open.spotify.com/search/$encodedQuery",
            isVerified = false
        )
    }

    fun isVerifiedArtistId(spotifyId: String?): Boolean {
        if (spotifyId.isNullOrBlank()) return false
        return spotifyId.trim() in VERIFIED_ARTISTS
    }

    fun isVerifiedArtistCombination(bandNameOrId: String, spotifyId: String?): Boolean {
        if (spotifyId.isNullOrBlank()) return false
        val cleanId = spotifyId.trim()
        val validIdentifiers = VERIFIED_IDENTIFIERS[cleanId] ?: return false
        val cleanIdentifier = bandNameOrId.removeSuffix(" (Signing)").trim().lowercase()
        return validIdentifiers.contains(cleanIdentifier)
    }

    fun buildSpotifyUrl(bandName: String, spotifyId: String? = null, spotifyUrl: String? = null, bandId: String = ""): String {
        return resolveSpotifyLink(bandId, bandName, spotifyId).url
    }
}

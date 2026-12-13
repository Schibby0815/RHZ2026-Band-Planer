package com.rhz2026bandplaner.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

sealed class TransportFetchResult {
    data class Success(val bytes: ByteArray) : TransportFetchResult()
    data class Offline(val reason: String) : TransportFetchResult()
    data class Failure(val reason: String) : TransportFetchResult()
}

/**
 * Abstrahierter Transport für vertrauenswürdige Online-Datenpakete (Produktiv-HTTPS oder RHZ Archiv-Test-Simulation).
 */
interface OnlineFeedTransport {
    fun isNetworkAvailable(context: Context): Boolean
    fun fetchRelativeFile(relativePath: String, maxBytes: Long): TransportFetchResult
}

/**
 * Abgesicherter HTTPS-Client für Online-Datenpakete (Phase 08).
 *
 * Sicherheitsregeln:
 * - Ausschließlich fest definierte vertrauenswürdige HTTPS-Basis-URLs (`trustedBaseUrls`).
 * - Keine HTTP-Verbindungen, keine Zugangsdaten in URLs, kein Path-Traversal.
 * - Manuelle Weiterleitungsprüfung (maximal 3 Hops, jedes Ziel muss HTTPS + erlaubter Host sein).
 * - Feste Connect-/Read-Timeouts sowie strikte Byte-Obergrenzen beim Streaming.
 */
class SafeOnlineHttpClient(
    private val baseUrl: String,
    private val trustedBaseUrls: Set<String> = OnlineUpdateEnvironment.trustedBaseUrls,
    private val connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS,
    private val readTimeoutMs: Int = DEFAULT_READ_TIMEOUT_MS,
    private val maxRedirects: Int = DEFAULT_MAX_REDIRECTS,
) : OnlineFeedTransport {

    companion object {
        const val DEFAULT_CONNECT_TIMEOUT_MS = 8_000
        const val DEFAULT_READ_TIMEOUT_MS = 15_000
        const val DEFAULT_MAX_REDIRECTS = 3
        const val MAX_INDEX_BYTES = 512 * 1024L
        const val MAX_SIGNATURE_BYTES = 2 * 1024L
        private const val USER_AGENT = "RHZ-Band-Planer-Android/1.4.0-alpha.14"

        fun isTrustedHttpsUrl(urlString: String, allowedBaseUrls: Set<String>): Boolean {
            if (urlString.isBlank() || urlString.any { it.isWhitespace() }) return false
            val uri = try {
                URI(urlString)
            } catch (_: Exception) {
                return false
            }
            if (!uri.scheme.equals("https", ignoreCase = true)) return false
            if (uri.userInfo != null) return false
            val host = uri.host?.lowercase() ?: return false
            if (host.isBlank()) return false

            val normalized = uri.normalize().toString()
            return allowedBaseUrls.any { allowed ->
                val cleanAllowed = if (allowed.endsWith("/")) allowed else "$allowed/"
                normalized.startsWith(cleanAllowed, ignoreCase = false)
            }
        }

        fun resolveSafeUrl(baseUrl: String, relativePath: String, allowedBaseUrls: Set<String>): String? {
            if (!SignedPackageIndexParser.isSafePackageRelativePath(relativePath)) return null
            val cleanBase = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
            if (!isTrustedHttpsUrl(cleanBase, allowedBaseUrls)) return null
            val candidate = cleanBase + relativePath
            if (!isTrustedHttpsUrl(candidate, allowedBaseUrls)) return null
            return candidate
        }
    }

    override fun isNetworkAvailable(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val activeNetwork = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            false
        }
    }

    override fun fetchRelativeFile(relativePath: String, maxBytes: Long): TransportFetchResult {
        val initialUrl = resolveSafeUrl(baseUrl, relativePath, trustedBaseUrls)
            ?: return TransportFetchResult.Failure("Endpunkt oder Dateipfad nicht vertrauenswürdig: '$relativePath'.")

        var currentUrl = initialUrl
        var redirects = 0

        while (true) {
            if (!isTrustedHttpsUrl(currentUrl, trustedBaseUrls)) {
                return TransportFetchResult.Failure("Weiterleitung auf nicht vertrauenswürdige URL blockiert.")
            }

            var connection: HttpURLConnection? = null
            try {
                val url = URL(currentUrl)
                connection = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = false
                    useCaches = false
                    connectTimeout = connectTimeoutMs
                    readTimeout = readTimeoutMs
                    setRequestProperty("User-Agent", USER_AGENT)
                    setRequestProperty("Accept", "application/json, text/plain, image/jpeg, image/png, image/webp")
                }

                val statusCode = connection.responseCode
                if (statusCode in 300..399) {
                    val location = connection.getHeaderField("Location")
                        ?: return TransportFetchResult.Failure("Weiterleitung ohne Zieladresse (HTTP $statusCode).")
                    redirects++
                    if (redirects > maxRedirects) {
                        return TransportFetchResult.Failure("Zu viele Weiterleitungen (> $maxRedirects).")
                    }
                    val resolvedRedirect = try {
                        URI(currentUrl).resolve(location).toString()
                    } catch (_: Exception) {
                        return TransportFetchResult.Failure("Ungültige Weiterleitungsadresse.")
                    }
                    currentUrl = resolvedRedirect
                    continue
                }

                if (statusCode != HttpURLConnection.HTTP_OK) {
                    return TransportFetchResult.Failure("Server antwortete mit HTTP $statusCode für '$relativePath'.")
                }

                val declaredLength = connection.contentLengthLong
                if (declaredLength > maxBytes) {
                    return TransportFetchResult.Failure("Datei '$relativePath' überschreitet das Größenlimit ($declaredLength > $maxBytes Bytes).")
                }

                val bytes = connection.inputStream.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0L
                    var read: Int
                    while (input.read(buf).also { read = it } != -1) {
                        total += read
                        if (total > maxBytes) {
                            return TransportFetchResult.Failure("Datei '$relativePath' überschreitet das zulässige Größenlimit ($maxBytes Bytes).")
                        }
                        out.write(buf, 0, read)
                    }
                    out.toByteArray()
                }
                return TransportFetchResult.Success(bytes)
            } catch (e: IOException) {
                return TransportFetchResult.Failure("Netzwerkfehler beim Laden von '$relativePath': ${e.message ?: e.javaClass.simpleName}")
            } catch (e: Exception) {
                return TransportFetchResult.Failure("Unerwarteter Übertragungsfehler für '$relativePath': ${e.message ?: e.javaClass.simpleName}")
            } finally {
                connection?.disconnect()
            }
        }
    }
}

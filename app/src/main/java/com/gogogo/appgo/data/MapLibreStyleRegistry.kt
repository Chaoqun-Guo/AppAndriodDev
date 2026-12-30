package com.gogogo.appgo.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import okhttp3.Dispatcher
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.maplibre.android.module.http.HttpRequestUtil
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Single source of truth for MapLibre basemap style URLs and offline-safe local serving.
 *
 * MapLibre Native Android 13.x validates `OfflineTilePyramidRegionDefinition` style URLs
 * through OkHttp (`Mbgl-HttpRequest`), rejecting `file://` and `asset://` schemes.
 * We serve bundled `assets/map_styles/<name>.json` via an in-process OkHttp interceptor under
 * `https://appgo-styles.local/map_styles/<name>.json` — zero external hosting, zero open ports,
 * 100% offline-capable.
 */
object MapLibreStyleRegistry {
    const val LOCAL_STYLE_HOST = "appgo-styles.local"
    val TILE_USER_AGENT: String = "AppGo/${com.gogogo.appgo.BuildConfig.VERSION_NAME} (Android; outdoor-gps)"
    const val MAX_RETRY_ATTEMPTS = 3
    private const val MAX_REQUESTS = 12
    private const val MAX_REQUESTS_PER_HOST = 4
    private const val MAX_RETRY_DELAY_MS = 5_000L
    const val OPENFREEMAP_VECTOR_URL = "https://tiles.openfreemap.org/styles/liberty"
    const val OPENTOPO_HIKING_URL = "https://$LOCAL_STYLE_HOST/map_styles/opentopo_hiking.json"
    const val OPENTOPO_HILLSHADE_URL = "https://$LOCAL_STYLE_HOST/map_styles/opentopo_hillshade.json"
    const val OPENTOPO_URL = "https://$LOCAL_STYLE_HOST/map_styles/opentopo.json"
    const val OSM_URL = "https://$LOCAL_STYLE_HOST/map_styles/osm.json"

    // Keep legacy asset aliases for backwards reference clarity
    const val OPENTOPO_HIKING_ASSET_URI = OPENTOPO_HIKING_URL
    const val OPENTOPO_ASSET_URI = OPENTOPO_URL
    const val OSM_ASSET_URI = OSM_URL

    private val interceptorInstalled = AtomicBoolean(false)

    fun shouldRetryStatus(code: Int): Boolean = code == 429 || code == 502 || code == 503 || code == 504

    /**
     * Detects captive-portal HTML login pages or truncated 0-byte HTTP 200 responses for map tiles
     * so MapLibre never poisons the local offline SQLite cache with broken tiles.
     */
    fun isPoisonedTileResponse(
        encodedPath: String,
        httpCode: Int,
        contentType: String?,
        contentLength: Long,
    ): Boolean {
        if (httpCode != 200) return false
        val lower = encodedPath.lowercase()
        val isTile = lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") ||
            lower.endsWith(".webp") || lower.endsWith(".pbf") || lower.endsWith(".mvt")
        if (!isTile) return false
        val ct = contentType?.lowercase().orEmpty()
        if (ct.startsWith("text/html") || ct.contains("xhtml")) return true
        return contentLength == 0L
    }

    fun computeRetryDelayMs(attempt: Int, retryAfterHeader: String?): Long {
        val headerSec = retryAfterHeader?.trim()?.toLongOrNull()
        if (headerSec != null && headerSec > 0L) {
            return (headerSec * 1000L).coerceAtMost(MAX_RETRY_DELAY_MS)
        }
        return when (attempt) {
            0 -> 500L
            1 -> 1_500L
            else -> 3_500L
        }.coerceAtMost(MAX_RETRY_DELAY_MS)
    }

    /**
     * Returns true when the device has a validated internet connection suitable
     * for fetching live online map tiles before falling back to local offline cache.
     */
    fun isOnlineForMaps(context: Context): Boolean = runCatching {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }.getOrDefault(false)

    fun installOfflineStyleInterceptor(context: Context) {
        if (!interceptorInstalled.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        // MapLibre must be initialized before touching HttpRequestUtil/HttpRequestImpl
        org.maplibre.android.MapLibre.getInstance(appContext)
        val jsonMediaType = "application/json; charset=utf-8".toMediaType()
        val localStyleInterceptor = Interceptor { chain ->
            val req = chain.request()
            if (req.url.host == LOCAL_STYLE_HOST && req.url.encodedPath.startsWith("/map_styles/")) {
                val fileName = req.url.encodedPath.substringAfterLast("/map_styles/")
                val body = runCatching {
                    appContext.assets.open("map_styles/$fileName").use { it.readBytes() }
                }.getOrNull()
                if (body != null) {
                    return@Interceptor Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(body.toResponseBody(jsonMediaType))
                        .build()
                }
            }
            chain.proceed(req)
        }
        val tilePolicyInterceptor = Interceptor { chain ->
            val req = chain.request().newBuilder()
                .header("User-Agent", TILE_USER_AGENT)
                .build()
            var response = chain.proceed(req)
            var attempt = 0
            while (true) {
                val poisoned = isPoisonedTileResponse(
                    encodedPath = req.url.encodedPath,
                    httpCode = response.code,
                    contentType = response.header("Content-Type"),
                    contentLength = response.body?.contentLength() ?: -1L,
                )
                val retryable = poisoned || shouldRetryStatus(response.code)
                if (!retryable) break
                if (attempt >= MAX_RETRY_ATTEMPTS) {
                    if (poisoned) {
                        response.close()
                        response = Response.Builder()
                            .request(req)
                            .protocol(Protocol.HTTP_1_1)
                            .code(502)
                            .message("Rejected invalid tile payload")
                            .body("".toResponseBody(null))
                            .build()
                    }
                    break
                }
                val delayMs = computeRetryDelayMs(attempt, response.header("Retry-After"))
                response.close()
                try {
                    Thread.sleep(delayMs)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    break
                }
                response = chain.proceed(req)
                attempt += 1
            }
            response
        }
        val dispatcher = Dispatcher().apply {
            maxRequests = MAX_REQUESTS
            maxRequestsPerHost = MAX_REQUESTS_PER_HOST
        }
        val client = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .dispatcher(dispatcher)
            .addInterceptor(localStyleInterceptor)
            .addInterceptor(tilePolicyInterceptor)
            .build()
        HttpRequestUtil.setOkHttpClient(client)
    }

    fun styleUriFor(basemap: OfflineBasemapOption): String = when (basemap) {
        OfflineBasemapOption.OPENTOPO_HIKING -> OPENTOPO_HIKING_URL
        OfflineBasemapOption.OPENTOPO_HILLSHADE -> OPENTOPO_HILLSHADE_URL
        OfflineBasemapOption.OPENTOPO_RASTER -> OPENTOPO_URL
        OfflineBasemapOption.OPENFREEMAP_VECTOR -> OPENFREEMAP_VECTOR_URL
        OfflineBasemapOption.OSM_RASTER -> OSM_URL
    }

    fun isLegacyNonHttpStyleUri(rawUrl: String?): Boolean {
        val url = rawUrl?.trim().orEmpty()
        return (url.startsWith("file://") || url.startsWith("asset://")) && url.contains("map_styles/")
    }

    /**
     * Migrates legacy `file://` and `asset://` style URIs to `https://appgo-styles.local/map_styles/<name>.json`
     * so MapLibre OfflineManager downloads real raster tiles with zero parse errors.
     */
    fun normalizeLegacyStyleUri(rawUrl: String?, styleId: String? = null): String {
        val url = rawUrl?.trim().orEmpty()
        if (isLegacyNonHttpStyleUri(url)) {
            val fileName = url.substringAfterLast("map_styles/").substringBefore("?")
            if (fileName.endsWith(".json")) {
                return "https://$LOCAL_STYLE_HOST/map_styles/$fileName"
            }
        }
        if (url.isNotBlank()) return url
        return when (styleId) {
            OfflineBasemapOption.OPENTOPO_HIKING.id -> OPENTOPO_HIKING_URL
            OfflineBasemapOption.OPENTOPO_RASTER.id -> OPENTOPO_URL
            OfflineBasemapOption.OSM_RASTER.id -> OSM_URL
            else -> OPENFREEMAP_VECTOR_URL
        }
    }
}

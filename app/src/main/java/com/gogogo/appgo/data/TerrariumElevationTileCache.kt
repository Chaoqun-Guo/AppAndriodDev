package com.gogogo.appgo.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.graphics.get
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URL
import javax.net.ssl.HttpsURLConnection

data class ElevationLookupResult(
    val meters: Double,
    val sourceLabel: String,
    val fromOfflineCache: Boolean,
)

/**
 * High-resolution local cache for AWS Open Data Terrarium PNG Raster-DEM tiles.
 * At Z12 (~24m/px at 40°N), each ~80KB tile covers ~7.7km x 7.7km and enables
 * sub-second, 100% offline ridge/gully elevation lookup once fetched.
 * Zero API key, zero third-party commercial SDKs.
 */
object TerrariumElevationTileCache {
    private const val DIR_NAME = "terrarium_dem"
    const val DEFAULT_ZOOM = 12
    const val MAX_CACHED_FILES = 120 // ~10 MB cap
    private const val CONNECT_TIMEOUT_MS = 5_000
    private const val READ_TIMEOUT_MS = 6_000

    private val bitmapMemoryCache = object : LruCache<String, Bitmap>(12) {}

    private fun rootDir(context: Context): File =
        File(context.applicationContext.filesDir, DIR_NAME).apply { mkdirs() }

    fun tileRelativePath(zoom: Int, x: Int, y: Int): String = "$zoom/$x/$y.png"

    private fun tileFile(context: Context, zoom: Int, x: Int, y: Int): File =
        File(rootDir(context), tileRelativePath(zoom, x, y))

    /** Fast local-only lookup (zero network). Returns null if tile not yet cached locally. */
    fun lookupCachedOnly(
        context: Context,
        latitude: Double,
        longitude: Double,
        zoom: Int = DEFAULT_ZOOM,
    ): Double? {
        val coord = TerrariumDemDecoder.latLonToTilePixel(latitude, longitude, zoom)
        val bmp = loadBitmapFromCache(context, coord) ?: return null
        if (coord.pixelX !in 0 until bmp.width || coord.pixelY !in 0 until bmp.height) return null
        val argb = bmp[coord.pixelX, coord.pixelY]
        return TerrariumDemDecoder.decodeArgbPixel(argb).takeIf { it.isFinite() && it in -500.0..9000.0 }
    }

    /**
     * Offline-first high-res Terrarium elevation lookup:
     * 1. Checks in-memory LRU bitmap cache & local disk tile.
     * 2. If missing and [allowNetwork] is true, downloads & persists the tile once.
     */
    suspend fun lookupElevation(
        context: Context,
        latitude: Double,
        longitude: Double,
        zoom: Int = DEFAULT_ZOOM,
        allowNetwork: Boolean = true,
    ): ElevationLookupResult? = withContext(Dispatchers.IO) {
        val coord = TerrariumDemDecoder.latLonToTilePixel(latitude, longitude, zoom)
        loadBitmapFromCache(context, coord)?.let { bmp ->
            val ele = readSafePixel(bmp, coord)
            if (ele != null) {
                return@withContext ElevationLookupResult(
                    meters = ele,
                    sourceLabel = "Terrarium离线",
                    fromOfflineCache = true,
                )
            }
        }
        if (!allowNetwork) return@withContext null

        val downloaded = downloadAndStoreTile(context, coord) ?: return@withContext null
        val ele = readSafePixel(downloaded, coord) ?: return@withContext null
        ElevationLookupResult(
            meters = ele,
            sourceLabel = "Terrarium DEM",
            fromOfflineCache = false,
        )
    }

    private fun readSafePixel(bmp: Bitmap, coord: SlippyTileCoord): Double? {
        if (coord.pixelX !in 0 until bmp.width || coord.pixelY !in 0 until bmp.height) return null
        return TerrariumDemDecoder.decodeArgbPixel(bmp[coord.pixelX, coord.pixelY])
            .takeIf { it.isFinite() && it in -500.0..9000.0 }
    }

    private fun loadBitmapFromCache(context: Context, coord: SlippyTileCoord): Bitmap? {
        val key = tileRelativePath(coord.zoom, coord.x, coord.y)
        bitmapMemoryCache.get(key)?.let { if (!it.isRecycled) return it }
        val file = tileFile(context, coord.zoom, coord.x, coord.y)
        if (!file.exists() || file.length() <= 100L) return null
        return runCatching {
            BitmapFactory.decodeFile(file.absolutePath)?.also { bmp ->
                bitmapMemoryCache.put(key, bmp)
            }
        }.getOrNull()
    }

    private fun downloadAndStoreTile(context: Context, coord: SlippyTileCoord): Bitmap? {
        val url = TerrariumDemDecoder.buildTileUrl(coord.zoom, coord.x, coord.y)
        val bytes = runCatching {
            val conn = (URL(url).openConnection() as HttpsURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", MapLibreStyleRegistry.TILE_USER_AGENT)
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                conn.inputStream.use { stream ->
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val read = stream.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > 4 * 1024 * 1024) return@runCatching null
                        out.write(buf, 0, read)
                    }
                    out.toByteArray()
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull() ?: return null

        val bmp = runCatching {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull() ?: return null

        runCatching {
            val target = tileFile(context, coord.zoom, coord.x, coord.y)
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, "${target.name}.tmp")
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(target)) {
                target.writeBytes(bytes)
                tmp.delete()
            }
            evictOldestIfNeeded(rootDir(context))
            bitmapMemoryCache.put(tileRelativePath(coord.zoom, coord.x, coord.y), bmp)
        }
        return bmp
    }

    private fun evictOldestIfNeeded(root: File) {
        val all = root.walkTopDown().filter { it.isFile && it.name.endsWith(".png") }.toList()
        if (all.size <= MAX_CACHED_FILES) return
        all.sortedBy { it.lastModified() }
            .take(all.size - MAX_CACHED_FILES)
            .forEach { file ->
                runCatching { file.delete() }
            }
    }

    fun countCachedTiles(context: Context): Int =
        rootDir(context).walkTopDown().count { it.isFile && it.name.endsWith(".png") }

    /**
     * Samples a local-only [OfflineDemGrid] from already-cached Z12 Terrarium PNG tiles
     * for [bounds] (zero network calls). Returns null if no local pixels cover [bounds].
     */
    fun sampleLocalGridForBounds(
        context: Context,
        bounds: OfflineBounds,
        rows: Int = 29,
        cols: Int = 29,
        zoom: Int = DEFAULT_ZOOM,
    ): OfflineDemGrid? {
        val safeRows = rows.coerceIn(5, 49)
        val safeCols = cols.coerceIn(5, 49)
        val values = ArrayList<Double?>(safeRows * safeCols)
        var hitCount = 0
        for (r in 0 until safeRows) {
            val tLat = r.toDouble() / (safeRows - 1).toDouble()
            val lat = bounds.north + (bounds.south - bounds.north) * tLat
            for (c in 0 until safeCols) {
                val tLon = c.toDouble() / (safeCols - 1).toDouble()
                val lon = bounds.west + (bounds.east - bounds.west) * tLon
                val ele = lookupCachedOnly(context, lat, lon, zoom = zoom)
                if (ele != null) hitCount++
                values.add(ele)
            }
        }
        if (hitCount < 4) return null
        // Apply light 3x3 Gaussian-like smoothing (2 passes) to suppress 1m SRTM quantization diamonds
        val smoothed = smoothElevationGrid(values, safeRows, safeCols, passes = 2)
        return OfflineDemGrid(
            regionId = -2L,
            north = bounds.north,
            south = bounds.south,
            east = bounds.east,
            west = bounds.west,
            rows = safeRows,
            cols = safeCols,
            values = smoothed,
            updatedAtMillis = System.currentTimeMillis(),
        )
    }

    private fun smoothElevationGrid(
        src: List<Double?>,
        rows: Int,
        cols: Int,
        passes: Int,
    ): List<Double?> {
        var cur = src.toMutableList()
        repeat(passes) {
            val next = ArrayList<Double?>(rows * cols)
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val center = cur[r * cols + c]
                    if (center == null) {
                        next.add(null)
                        continue
                    }
                    var sum = 0.0
                    var wSum = 0.0
                    for (dr in -1..1) {
                        val nr = r + dr
                        if (nr !in 0 until rows) continue
                        for (dc in -1..1) {
                            val nc = c + dc
                            if (nc !in 0 until cols) continue
                            val v = cur[nr * cols + nc] ?: continue
                            val w = when {
                                dr == 0 && dc == 0 -> 4.0
                                dr == 0 || dc == 0 -> 2.0
                                else -> 1.0
                            }
                            sum += v * w
                            wSum += w
                        }
                    }
                    next.add(if (wSum > 0.0) sum / wSum else center)
                }
            }
            cur = next
        }
        return cur
    }

    /**
     * Computes the Z[zoom] Terrarium tile coordinates covering [bounds] (capped at [maxTiles]).
     */
    fun tilesForBounds(
        bounds: OfflineBounds,
        zoom: Int = DEFAULT_ZOOM,
        maxTiles: Int = 25,
    ): List<SlippyTileCoord> {
        val nw = TerrariumDemDecoder.latLonToTilePixel(bounds.north, bounds.west, zoom)
        val se = TerrariumDemDecoder.latLonToTilePixel(bounds.south, bounds.east, zoom)
        val minX = minOf(nw.x, se.x)
        val maxX = maxOf(nw.x, se.x)
        val minY = minOf(nw.y, se.y)
        val maxY = maxOf(nw.y, se.y)
        val out = ArrayList<SlippyTileCoord>()
        for (x in minX..maxX) {
            for (y in minY..maxY) {
                if (out.size >= maxTiles) return out
                out.add(SlippyTileCoord(zoom = zoom, x = x, y = y, pixelX = 0, pixelY = 0))
            }
        }
        return out
    }

    /**
     * Prefetches missing AWS Open Data Terrarium Z12 DEM PNG tiles for an offline region
     * so ~24m/px elevation lookups & drawn-route profiles work 100% offline immediately.
     */
    suspend fun prefetchBounds(
        context: Context,
        bounds: OfflineBounds,
        zoom: Int = DEFAULT_ZOOM,
        maxTiles: Int = 25,
    ): Int = withContext(Dispatchers.IO) {
        val targets = tilesForBounds(bounds, zoom = zoom, maxTiles = maxTiles)
        var fetchedCount = 0
        targets.forEach { coord ->
            val f = tileFile(context, coord.zoom, coord.x, coord.y)
            if (f.exists() && f.length() > 100L) {
                fetchedCount++
            } else if (downloadAndStoreTile(context, coord) != null) {
                fetchedCount++
            }
        }
        fetchedCount
    }
}

package com.gogogo.appgo.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.Inflater
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.tan

data class OfflineRegionIntegrityReport(
    val regionId: Long,
    val expectedTiles: Long,
    val storedTiles: Long,
    val missingTiles: Long,
    val emptyTiles: Long,
    val corruptTiles: Long,
    val regionBytes: Long,
    val errorMessage: String? = null,
) {
    val isHealthy: Boolean
        get() = errorMessage == null &&
            missingTiles == 0L &&
            emptyTiles == 0L &&
            corruptTiles == 0L &&
            storedTiles > 0L
}

/**
 * Life-safety read-only integrity verifier for MapLibre's `mbgl-offline.db`.
 * Checks every downloaded offline region for:
 *  1. Missing `(z, x, y)` tiles against each source's exact `(zoom + zoomShift, maxZoom)` grid
 *  2. Null or zero-byte tile blobs
 *  3. Corrupted PNG / JPEG / WebP headers (after zlib inflation) or HTML captive-portal payloads
 *
 * Strictly opens the database with `OPEN_READONLY` so it can never mutate or corrupt cached tiles.
 */
object OfflineMapIntegrityVerifier {

    private val PNG_MAGIC = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    private val JPEG_MAGIC = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
    private val RIFF_MAGIC = "RIFF".toByteArray(Charsets.US_ASCII)
    private val WEBP_MAGIC = "WEBP".toByteArray(Charsets.US_ASCII)

    fun isValidTilePayload(rawBytes: ByteArray?, isVector: Boolean): Boolean {
        if (rawBytes == null || rawBytes.isEmpty()) return false
        if (startsWithHtml(rawBytes)) return false
        if (isVector) return rawBytes.size >= 4
        if (rawBytes.size >= 8 && PNG_MAGIC.indices.all { rawBytes[it] == PNG_MAGIC[it] }) return true
        if (rawBytes.size >= 3 && JPEG_MAGIC.indices.all { rawBytes[it] == JPEG_MAGIC[it] }) return true
        if (rawBytes.size >= 12 &&
            RIFF_MAGIC.indices.all { rawBytes[it] == RIFF_MAGIC[it] } &&
            WEBP_MAGIC.indices.all { rawBytes[8 + it] == WEBP_MAGIC[it] }
        ) return true
        return false
    }

    fun startsWithHtml(rawBytes: ByteArray): Boolean {
        val sampleLen = min(rawBytes.size, 64)
        val prefix = String(rawBytes, 0, sampleLen, Charsets.US_ASCII).trimStart().lowercase()
        return prefix.startsWith("<!doctype html") ||
            prefix.startsWith("<html") ||
            prefix.startsWith("<?xml") && prefix.contains("error")
    }

    fun inflateZlib(compressed: ByteArray): ByteArray? = runCatching {
        val inflater = Inflater()
        try {
            inflater.setInput(compressed)
            val out = ByteArrayOutputStream(compressed.size.coerceAtLeast(1024))
            val buf = ByteArray(4096)
            while (!inflater.finished()) {
                val n = inflater.inflate(buf)
                if (n <= 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) break
                } else {
                    out.write(buf, 0, n)
                }
            }
            out.toByteArray()
        } finally {
            inflater.end()
        }
    }.getOrNull()

    suspend fun verifyRegions(
        context: Context,
        regions: List<OfflineMapRegionItem>,
    ): Map<Long, OfflineRegionIntegrityReport> = withContext(Dispatchers.IO) {
        if (regions.isEmpty()) return@withContext emptyMap()
        val dbFile = File(context.applicationContext.filesDir, "mbgl-offline.db")
        if (!dbFile.isFile) {
            return@withContext regions.associate { reg ->
                reg.id to OfflineRegionIntegrityReport(
                    regionId = reg.id,
                    expectedTiles = 0L,
                    storedTiles = 0L,
                    missingTiles = 0L,
                    emptyTiles = 0L,
                    corruptTiles = 0L,
                    regionBytes = 0L,
                    errorMessage = "mbgl-offline.db not found",
                )
            }
        }
        val results = LinkedHashMap<Long, OfflineRegionIntegrityReport>(regions.size)
        runCatching {
            val db = SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            db.use { sqlite ->
                regions.forEach { region ->
                    results[region.id] = verifySingleRegion(sqlite, region)
                }
            }
        }.onFailure { err ->
            regions.forEach { reg ->
                if (!results.containsKey(reg.id)) {
                    results[reg.id] = OfflineRegionIntegrityReport(
                        regionId = reg.id,
                        expectedTiles = 0L,
                        storedTiles = 0L,
                        missingTiles = 0L,
                        emptyTiles = 0L,
                        corruptTiles = 0L,
                        regionBytes = reg.sizeBytes,
                        errorMessage = err.message ?: "verify failed",
                    )
                }
            }
        }
        results
    }

    private fun verifySingleRegion(db: SQLiteDatabase, region: OfflineMapRegionItem): OfflineRegionIntegrityReport {
        val basemap = OfflineBasemapOption.entries.firstOrNull { it.id == region.styleId }
            ?: OfflineBasemapOption.OPENTOPO_HIKING
        val norm = OfflineMapEstimator.normalizeBounds(region.north, region.east, region.south, region.west)
        val clampedMin = region.minZoom.coerceIn(6, basemap.maxSupportedZoom)
        val clampedMax = region.maxZoom.coerceIn(clampedMin, basemap.maxSupportedZoom)

        val storedByKind = HashMap<OfflineSourceKind, MutableSet<Triple<Int, Int, Int>>>()
        var storedTiles = 0L
        var emptyTiles = 0L
        var corruptTiles = 0L
        var regionBytes = 0L

        val cursor = db.rawQuery(
            """
            SELECT t.z, t.x, t.y, t.url_template, t.compressed, t.data
            FROM region_tiles rt
            JOIN tiles t ON rt.tile_id = t.id
            WHERE rt.region_id = ?
            """.trimIndent(),
            arrayOf(region.id.toString()),
        )
        cursor.use { c ->
            while (c.moveToNext()) {
                storedTiles++
                val z = c.getInt(0)
                val x = c.getInt(1)
                val y = c.getInt(2)
                val url = c.getString(3).orEmpty().lowercase()
                val compressed = c.getInt(4) != 0
                val data = c.getBlob(5)
                if (data == null || data.isEmpty()) {
                    emptyTiles++
                    continue
                }
                regionBytes += data.size.toLong()
                val kind = classifySourceKind(url, basemap)
                storedByKind.getOrPut(kind) { HashSet() }.add(Triple(z, x, y))
                val isVector = kind == OfflineSourceKind.OPENFREEMAP_VECTOR
                // Validate full header after zlib inflation (tiles are stored deflated by MapLibre)
                val raw = if (compressed) inflateZlib(data) else data
                if (!isValidTilePayload(raw, isVector)) {
                    corruptTiles++
                }
            }
        }

        var expectedTotal = 0L
        var missingTotal = 0L
        for (spec in basemap.sourceSpecs) {
            val effMin = min(clampedMin + spec.zoomShift, spec.maxZoom)
            val effMax = min(clampedMax + spec.zoomShift, spec.maxZoom)
            if (effMax < effMin) continue
            val have = storedByKind[spec.kind].orEmpty()
            for (z in effMin..effMax) {
                val n = 2.0.pow(z)
                val xMin = floor((norm.west + 180.0) / 360.0 * n).toInt()
                val xMax = floor((norm.east + 180.0) / 360.0 * n).toInt()
                val yMin = floor(latToTileY(norm.north, n)).toInt()
                val yMax = floor(latToTileY(norm.south, n)).toInt()
                for (x in xMin..xMax) {
                    for (y in yMin..yMax) {
                        expectedTotal++
                        if (Triple(z, x, y) !in have) {
                            missingTotal++
                        }
                    }
                }
            }
        }

        return OfflineRegionIntegrityReport(
            regionId = region.id,
            expectedTiles = expectedTotal,
            storedTiles = storedTiles,
            missingTiles = missingTotal,
            emptyTiles = emptyTiles,
            corruptTiles = corruptTiles,
            regionBytes = regionBytes,
        )
    }

    private fun classifySourceKind(urlLower: String, fallbackBasemap: OfflineBasemapOption): OfflineSourceKind = when {
        "waymarkedtrails" in urlLower -> OfflineSourceKind.WAYMARKED_OVERLAY
        "terrarium" in urlLower || "hillshade" in urlLower -> OfflineSourceKind.HILLSHADE_RASTER
        "opentopomap" in urlLower -> OfflineSourceKind.OPENTOPO_RASTER
        "openfreemap" in urlLower -> OfflineSourceKind.OPENFREEMAP_VECTOR
        "openstreetmap" in urlLower -> OfflineSourceKind.OSM_RASTER
        else -> fallbackBasemap.sourceSpecs.firstOrNull()?.kind ?: OfflineSourceKind.OPENTOPO_RASTER
    }

    private fun latToTileY(latDeg: Double, n: Double): Double {
        val latRad = Math.toRadians(latDeg.coerceIn(-85.0511, 85.0511))
        return (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / Math.PI) / 2.0 * n
    }
}

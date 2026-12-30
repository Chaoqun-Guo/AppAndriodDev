package com.gogogo.appgo.data

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionError
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.tan

enum class OfflineSourceKind {
    /** Full-coverage topographic raster PNG (OpenTopoMap, compresses sharply at over-zoomed Z14..Z17). */
    OPENTOPO_RASTER,
    /** Transparent hiking trail PNG overlay (WaymarkedTrails, ~0.3 KB/tile avg). */
    WAYMARKED_OVERLAY,
    /** Hillshade terrain relief raster PNG. */
    HILLSHADE_RASTER,
    /** Standard street raster PNG (OpenStreetMap). */
    OSM_RASTER,
    /** Planet vector tiles (OpenFreeMap MVT, capped at Z14 + shared fonts/sprites). */
    OPENFREEMAP_VECTOR,
}

data class OfflineSourceSpec(
    val kind: OfflineSourceKind,
    val maxZoom: Int,
    /**
     * MapLibre Native maps `tileSize: 256` raster sources onto a 512px virtual grid, so requesting
     * region zoom `z` actually downloads raster tiles at `z + 1` (clamped at [maxZoom]).
     */
    val zoomShift: Int = 1,
) {
    fun kbPerTile(effectiveZoom: Int): Double = when (kind) {
        OfflineSourceKind.OPENTOPO_RASTER -> when {
            effectiveZoom <= 12 -> 48.0
            effectiveZoom == 13 -> 44.0
            effectiveZoom == 14 -> 36.0
            effectiveZoom == 15 -> 27.0
            effectiveZoom == 16 -> 20.0
            else -> 13.5
        }
        OfflineSourceKind.WAYMARKED_OVERLAY -> 0.3
        OfflineSourceKind.HILLSHADE_RASTER -> when {
            effectiveZoom <= 13 -> 16.0
            effectiveZoom == 14 -> 12.0
            else -> 9.0
        }
        OfflineSourceKind.OSM_RASTER -> when {
            effectiveZoom <= 14 -> 26.0
            effectiveZoom == 15 -> 20.0
            effectiveZoom == 16 -> 14.0
            else -> 10.0
        }
        OfflineSourceKind.OPENFREEMAP_VECTOR -> 60.0
    }
}

enum class OfflineBasemapOption(
    val id: String,
    val label: String,
    // Legacy coarse fallback retained for callers referencing average KB/tile directly.
    val approxKbPerTile: Double,
    val maxSupportedZoom: Int,
    val hasContours: Boolean = false,
    val hasHikingTrails: Boolean = false,
    // Per-source maxzoom matching bundled assets/map_styles/*.json.
    val sourceMaxZooms: List<Int>,
    val sourceSpecs: List<OfflineSourceSpec>,
    /** Shared style/glyphs/sprites payload downloaded alongside vector styles (MB). */
    val styleResourcesMb: Double = 0.0,
) {
    OPENTOPO_HIKING(
        id = "opentopo_hiking",
        label = "等高线+徒步路线",
        approxKbPerTile = 16.0,
        maxSupportedZoom = 17,
        hasContours = true,
        hasHikingTrails = true,
        sourceMaxZooms = listOf(17, 17),
        sourceSpecs = listOf(
            OfflineSourceSpec(OfflineSourceKind.OPENTOPO_RASTER, maxZoom = 17, zoomShift = 1),
            OfflineSourceSpec(OfflineSourceKind.WAYMARKED_OVERLAY, maxZoom = 17, zoomShift = 1),
        ),
    ),
    OPENTOPO_HILLSHADE(
        id = "opentopo_hillshade",
        label = "地形山体阴影",
        approxKbPerTile = 18.0,
        maxSupportedZoom = 15,
        hasContours = true,
        hasHikingTrails = true,
        sourceMaxZooms = listOf(17, 15, 17),
        sourceSpecs = listOf(
            OfflineSourceSpec(OfflineSourceKind.OPENTOPO_RASTER, maxZoom = 17, zoomShift = 1),
            OfflineSourceSpec(OfflineSourceKind.HILLSHADE_RASTER, maxZoom = 15, zoomShift = 1),
            OfflineSourceSpec(OfflineSourceKind.WAYMARKED_OVERLAY, maxZoom = 17, zoomShift = 1),
        ),
    ),
    OPENTOPO_RASTER(
        id = "opentopo",
        label = "OpenTopoMap 等高线",
        approxKbPerTile = 24.0,
        maxSupportedZoom = 17,
        hasContours = true,
        sourceMaxZooms = listOf(17),
        sourceSpecs = listOf(
            OfflineSourceSpec(OfflineSourceKind.OPENTOPO_RASTER, maxZoom = 17, zoomShift = 1),
        ),
    ),
    OPENFREEMAP_VECTOR(
        id = "openfreemap",
        label = "OpenFreeMap 矢量",
        approxKbPerTile = 60.0,
        maxSupportedZoom = 16,
        sourceMaxZooms = listOf(14),
        sourceSpecs = listOf(
            OfflineSourceSpec(OfflineSourceKind.OPENFREEMAP_VECTOR, maxZoom = 14, zoomShift = 0),
        ),
        styleResourcesMb = 6.2,
    ),
    OSM_RASTER(
        id = "osm",
        label = "OSM 标准",
        approxKbPerTile = 22.0,
        maxSupportedZoom = 18,
        sourceMaxZooms = listOf(18),
        sourceSpecs = listOf(
            OfflineSourceSpec(OfflineSourceKind.OSM_RASTER, maxZoom = 18, zoomShift = 1),
        ),
    ),
}

data class OfflineBounds(
    val north: Double,
    val south: Double,
    val east: Double,
    val west: Double,
) {
    val centerLat: Double get() = (north + south) / 2.0
    val centerLon: Double get() = (east + west) / 2.0

    fun approxRadiusKm(): Int {
        val latKm = abs(north - south) * 110.574 / 2.0
        val lonKm = abs(east - west) * 111.320 * cos(Math.toRadians(centerLat)).coerceAtLeast(0.15) / 2.0
        return max(latKm, lonKm).roundToInt().coerceAtLeast(1)
    }

    fun approxAreaKm2(): Double {
        val heightKm = abs(north - south) * 110.574
        val widthKm = abs(east - west) * 111.320 * cos(Math.toRadians(centerLat)).coerceAtLeast(0.15)
        return (heightKm * widthKm).coerceAtLeast(0.1)
    }

    fun isRoughlyEqual(other: OfflineBounds, epsilonDeg: Double = 0.0005): Boolean {
        return abs(north - other.north) <= epsilonDeg &&
            abs(south - other.south) <= epsilonDeg &&
            abs(east - other.east) <= epsilonDeg &&
            abs(west - other.west) <= epsilonDeg
    }
}

data class OfflineDownloadRequest(
    val name: String,
    val centerLat: Double,
    val centerLon: Double,
    val radiusKm: Int,
    val minZoom: Int,
    val maxZoom: Int,
    val basemap: OfflineBasemapOption,
    val customBounds: OfflineBounds? = null,
    val prefetchTerrariumDem: Boolean = true,
)

data class OfflineTileEstimate(
    val tileCount: Long,
    val estimatedMb: Double,
    val bounds: OfflineBounds,
    val sourceCount: Int = 1,
)

data class OfflineMapRegionItem(
    val id: Long,
    val name: String,
    val styleId: String,
    val styleLabel: String,
    val styleUrl: String,
    val radiusKm: Int,
    val centerLat: Double,
    val centerLon: Double,
    val north: Double,
    val south: Double,
    val east: Double,
    val west: Double,
    val minZoom: Int,
    val maxZoom: Int,
    val completedResources: Long,
    val requiredResources: Long,
    val sizeBytes: Long,
    val isComplete: Boolean,
) {
    val bounds: OfflineBounds get() = OfflineBounds(north = north, south = south, east = east, west = west)
}

/**
 * Pure JVM estimator for offline bounding boxes and approximate Slippy-map tile counts.
 */
object OfflineMapEstimator {

    fun boundsFromCenterRadius(centerLat: Double, centerLon: Double, radiusKm: Int): OfflineBounds {
        val safeRadius = radiusKm.coerceIn(1, 50)
        val latDelta = safeRadius / 110.574
        val cosLat = cos(Math.toRadians(centerLat)).coerceAtLeast(0.15)
        val lonDelta = safeRadius / (111.320 * cosLat)
        return OfflineBounds(
            north = (centerLat + latDelta).coerceAtMost(85.0),
            south = (centerLat - latDelta).coerceAtLeast(-85.0),
            east = (centerLon + lonDelta).coerceAtMost(180.0),
            west = (centerLon - lonDelta).coerceAtLeast(-180.0),
        )
    }

    fun normalizeBounds(lat1: Double, lon1: Double, lat2: Double, lon2: Double): OfflineBounds =
        OfflineBounds(
            north = max(lat1, lat2).coerceIn(-85.0, 85.0),
            south = min(lat1, lat2).coerceIn(-85.0, 85.0),
            east = max(lon1, lon2).coerceIn(-180.0, 180.0),
            west = min(lon1, lon2).coerceIn(-180.0, 180.0),
        )

    /**
     * Computes a padded rectangular corridor around a list of GPX track points
     * for one-tap trail offline map downloading.
     */
    fun boundsForTrack(
        points: List<com.gogogo.appgo.model.GpsTrackPoint>,
        paddingKm: Double = 2.0,
    ): OfflineBounds? {
        if (points.isEmpty()) return null
        val minLat = points.minOf { it.latitude }
        val maxLat = points.maxOf { it.latitude }
        val minLon = points.minOf { it.longitude }
        val maxLon = points.maxOf { it.longitude }
        val meanLat = (minLat + maxLat) / 2.0
        val latPad = paddingKm.coerceAtLeast(0.5) / 110.574
        val cosLat = cos(Math.toRadians(meanLat)).coerceAtLeast(0.15)
        val lonPad = paddingKm.coerceAtLeast(0.5) / (111.320 * cosLat)
        return OfflineBounds(
            north = (maxLat + latPad).coerceAtMost(85.0),
            south = (minLat - latPad).coerceAtLeast(-85.0),
            east = (maxLon + lonPad).coerceAtMost(180.0),
            west = (minLon - lonPad).coerceAtLeast(-180.0),
        )
    }

    fun estimate(
        centerLat: Double,
        centerLon: Double,
        radiusKm: Int,
        minZoom: Int,
        maxZoom: Int,
        basemap: OfflineBasemapOption,
    ): OfflineTileEstimate = estimateBounds(
        bounds = boundsFromCenterRadius(centerLat, centerLon, radiusKm),
        minZoom = minZoom,
        maxZoom = maxZoom,
        basemap = basemap,
    )

    fun estimateBounds(
        bounds: OfflineBounds,
        minZoom: Int,
        maxZoom: Int,
        basemap: OfflineBasemapOption,
    ): OfflineTileEstimate {
        val clampedMin = minZoom.coerceIn(6, basemap.maxSupportedZoom)
        val clampedMax = maxZoom.coerceIn(clampedMin, basemap.maxSupportedZoom)

        val norm = normalizeBounds(bounds.north, bounds.east, bounds.south, bounds.west)
        var totalTiles = 0L
        var totalKb = 0.0
        val specs = basemap.sourceSpecs.ifEmpty {
            listOf(OfflineSourceSpec(OfflineSourceKind.OPENTOPO_RASTER, maxZoom = basemap.maxSupportedZoom, zoomShift = 0))
        }
        for (spec in specs) {
            val effMin = min(clampedMin + spec.zoomShift, spec.maxZoom)
            val effMax = min(clampedMax + spec.zoomShift, spec.maxZoom)
            if (effMax < effMin) continue
            for (z in effMin..effMax) {
                val n = 2.0.pow(z)
                val xMin = floor((norm.west + 180.0) / 360.0 * n).toLong()
                val xMax = floor((norm.east + 180.0) / 360.0 * n).toLong()
                val yMin = floor(latToTileY(norm.north, n)).toLong()
                val yMax = floor(latToTileY(norm.south, n)).toLong()
                val w = (xMax - xMin + 1).coerceAtLeast(1L)
                val h = (yMax - yMin + 1).coerceAtLeast(1L)
                val count = w * h
                totalTiles += count
                totalKb += count * spec.kbPerTile(z)
            }
        }
        val estimatedMb = ceil((totalKb / 1024.0 + basemap.styleResourcesMb) * 10.0) / 10.0
        return OfflineTileEstimate(
            tileCount = totalTiles,
            estimatedMb = estimatedMb,
            bounds = norm,
            sourceCount = specs.size,
        )
    }

    private fun latToTileY(latDeg: Double, n: Double): Double {
        val latRad = Math.toRadians(latDeg.coerceIn(-85.0511, 85.0511))
        return (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / Math.PI) / 2.0 * n
    }
}

/**
 * Wraps MapLibre Native OfflineManager so downloaded regions work
 * seamlessly across DataPanel minimap, live Record map, History track view,
 * and dedicated offline region preview with zero API keys and open-source stack.
 */
class OfflineMapManager(private val context: Context) {

    private fun manager(): OfflineManager {
        MapLibre.getInstance(context.applicationContext)
        MapLibreStyleRegistry.installOfflineStyleInterceptor(context)
        return OfflineManager.getInstance(context.applicationContext).apply {
            setOfflineMapboxTileCountLimit(OFFLINE_TILE_COUNT_LIMIT)
        }
    }

    fun resolveStyleUrl(basemap: OfflineBasemapOption): String = MapLibreStyleRegistry.styleUriFor(basemap)

    fun listRegions(onResult: (List<OfflineMapRegionItem>) -> Unit, onError: (String) -> Unit) {
        runCatching {
            manager().listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
                override fun onList(offlineRegions: Array<OfflineRegion>?) {
                    if (offlineRegions.isNullOrEmpty()) {
                        onResult(emptyList())
                        return
                    }
                    val items = mutableListOf<OfflineMapRegionItem>()
                    val remaining = AtomicInteger(offlineRegions.size)
                    offlineRegions.forEach { region ->
                        val def = region.definition as? OfflineTilePyramidRegionDefinition
                        val bounds = def?.bounds
                        val meta = parseMetadata(region.metadata)
                        region.getStatus(object : OfflineRegion.OfflineRegionStatusCallback {
                            override fun onStatus(status: OfflineRegionStatus?) {
                                val ready = synchronized(items) {
                                    items += buildRegionItem(region.id, meta, bounds, def, status)
                                    if (remaining.decrementAndGet() == 0) items.sortedByDescending { it.id } else null
                                }
                                if (ready != null) onResult(ready)
                            }

                            override fun onError(error: String?) {
                                val ready = synchronized(items) {
                                    items += buildRegionItem(region.id, meta, bounds, def, null)
                                    if (remaining.decrementAndGet() == 0) items.sortedByDescending { it.id } else null
                                }
                                if (ready != null) onResult(ready)
                            }
                        })
                    }
                }

                override fun onError(error: String) {
                    onError(error)
                }
            })
        }.onFailure {
            onError(it.message ?: "无法读取离线地图列表")
        }
    }

    private fun buildRegionItem(
        id: Long,
        meta: JSONObject,
        bounds: LatLngBounds?,
        def: OfflineTilePyramidRegionDefinition?,
        status: OfflineRegionStatus?,
    ): OfflineMapRegionItem {
        // Prefer exact metadata coordinates/bounds first to avoid any SDK rounding ambiguity.
        val north = if (meta.has(KEY_NORTH)) meta.optDouble(KEY_NORTH) else (bounds?.latitudeNorth ?: 39.95)
        val south = if (meta.has(KEY_SOUTH)) meta.optDouble(KEY_SOUTH) else (bounds?.latitudeSouth ?: 39.90)
        val east = if (meta.has(KEY_EAST)) meta.optDouble(KEY_EAST) else (bounds?.longitudeEast ?: 116.38)
        val west = if (meta.has(KEY_WEST)) meta.optDouble(KEY_WEST) else (bounds?.longitudeWest ?: 116.30)
        val centerLat = meta.optDouble(KEY_CENTER_LAT, (north + south) / 2.0)
        val centerLon = meta.optDouble(KEY_CENTER_LON, (east + west) / 2.0)
        val minZoom = def?.minZoom?.toInt() ?: meta.optInt(KEY_MIN_ZOOM, 10)
        val maxZoom = def?.maxZoom?.toInt() ?: meta.optInt(KEY_MAX_ZOOM, 14)
        val styleId = meta.optString(KEY_STYLE_ID, OfflineBasemapOption.OPENFREEMAP_VECTOR.id)
        val rawStyleUrl = meta.optString(KEY_STYLE_URL).takeIf { it.isNotBlank() } ?: def?.styleURL
        val styleUrl = MapLibreStyleRegistry.normalizeLegacyStyleUri(rawStyleUrl, styleId)

        return OfflineMapRegionItem(
            id = id,
            name = meta.optString(KEY_NAME, "未命名区域 #$id"),
            styleId = styleId,
            styleLabel = meta.optString(KEY_STYLE, "OpenFreeMap 矢量"),
            styleUrl = styleUrl,
            radiusKm = meta.optInt(KEY_RADIUS, 5),
            centerLat = centerLat,
            centerLon = centerLon,
            north = north,
            south = south,
            east = east,
            west = west,
            minZoom = minZoom,
            maxZoom = maxZoom,
            completedResources = status?.completedResourceCount ?: 0L,
            requiredResources = status?.requiredResourceCount ?: 0L,
            sizeBytes = status?.completedResourceSize ?: 0L,
            isComplete = status?.isComplete == true,
        )
    }

    fun downloadRegion(
        request: OfflineDownloadRequest,
        onCreated: (regionId: Long) -> Unit = {},
        onProgress: (percent: Int, completed: Long, required: Long) -> Unit,
        onComplete: () -> Unit,
        onError: (String) -> Unit,
    ) {
        if (activeRegions.size >= MAX_CONCURRENT_DOWNLOADS) {
            onError("同时最多支持 $MAX_CONCURRENT_DOWNLOADS 个离线下载任务，请先暂停一个任务")
            return
        }
        val rawBounds = request.customBounds
            ?: OfflineMapEstimator.boundsFromCenterRadius(request.centerLat, request.centerLon, request.radiusKm)
        val estimate = OfflineMapEstimator.estimateBounds(
            bounds = rawBounds,
            minZoom = request.minZoom,
            maxZoom = request.maxZoom,
            basemap = request.basemap,
        )
        val targetBounds = estimate.bounds
        val safeMin = request.minZoom.coerceIn(6, request.basemap.maxSupportedZoom)
        val safeMax = request.maxZoom.coerceIn(safeMin, request.basemap.maxSupportedZoom)
        val styleUrl = resolveStyleUrl(request.basemap)
        val effectiveRadius = if (request.customBounds != null) {
            targetBounds.approxRadiusKm()
        } else {
            request.radiusKm.coerceIn(1, 50)
        }

        // Prevent accidentally creating duplicate identical offline regions
        listRegions(
            onResult = { existing ->
                val duplicate = existing.firstOrNull { item ->
                    item.styleId == request.basemap.id &&
                        item.minZoom == safeMin &&
                        item.maxZoom == safeMax &&
                        item.bounds.isRoughlyEqual(targetBounds)
                }
                if (duplicate != null) {
                    onError("与已有离线区域「${duplicate.name}」范围和缩放完全相同，请在地图上重新选点或框选其他区域")
                    return@listRegions
                }
                createAndStartRegion(
                    request = request,
                    targetBounds = targetBounds,
                    effectiveRadius = effectiveRadius,
                    safeMin = safeMin,
                    safeMax = safeMax,
                    styleUrl = styleUrl,
                    onCreated = onCreated,
                    onProgress = onProgress,
                    onComplete = onComplete,
                    onError = onError,
                )
            },
            onError = {
                // Proceed even if listing fails unexpectedly
                createAndStartRegion(
                    request = request,
                    targetBounds = targetBounds,
                    effectiveRadius = effectiveRadius,
                    safeMin = safeMin,
                    safeMax = safeMax,
                    styleUrl = styleUrl,
                    onCreated = onCreated,
                    onProgress = onProgress,
                    onComplete = onComplete,
                    onError = onError,
                )
            },
        )
    }

    private fun createAndStartRegion(
        request: OfflineDownloadRequest,
        targetBounds: OfflineBounds,
        effectiveRadius: Int,
        safeMin: Int,
        safeMax: Int,
        styleUrl: String,
        onCreated: (regionId: Long) -> Unit,
        onProgress: (percent: Int, completed: Long, required: Long) -> Unit,
        onComplete: () -> Unit,
        onError: (String) -> Unit,
    ) {
        val bounds = LatLngBounds.Builder()
            .include(LatLng(targetBounds.north, targetBounds.east))
            .include(LatLng(targetBounds.south, targetBounds.west))
            .build()

        // Use 1.0f pixelRatio for standard 256px raster tiles (prevents blurry downsampling),
        // and native density for vector styles.
        val isVector = request.basemap == OfflineBasemapOption.OPENFREEMAP_VECTOR
        val pixelRatio = if (isVector) context.resources.displayMetrics.density.coerceIn(1f, 2f) else 1f
        val definition = OfflineTilePyramidRegionDefinition(
            styleUrl,
            bounds,
            safeMin.toDouble(),
            safeMax.toDouble(),
            pixelRatio,
        )

        val metadata = JSONObject().apply {
            put(KEY_NAME, request.name.ifBlank { "${request.basemap.label}_${effectiveRadius}km" })
            put(KEY_STYLE_ID, request.basemap.id)
            put(KEY_STYLE, request.basemap.label)
            put(KEY_STYLE_URL, styleUrl)
            put(KEY_RADIUS, effectiveRadius)
            put(KEY_CENTER_LAT, targetBounds.centerLat)
            put(KEY_CENTER_LON, targetBounds.centerLon)
            put(KEY_NORTH, targetBounds.north)
            put(KEY_SOUTH, targetBounds.south)
            put(KEY_EAST, targetBounds.east)
            put(KEY_WEST, targetBounds.west)
            put(KEY_MIN_ZOOM, safeMin)
            put(KEY_MAX_ZOOM, safeMax)
            put(KEY_CREATED_AT, System.currentTimeMillis())
        }.toString().toByteArray(Charsets.UTF_8)

        runCatching {
            manager().createOfflineRegion(
                definition,
                metadata,
                object : OfflineManager.CreateOfflineRegionCallback {
                    override fun onCreate(offlineRegion: OfflineRegion) {
                        activeRegions[offlineRegion.id] = offlineRegion
                        onCreated(offlineRegion.id)
                        attachObserverAndStart(offlineRegion, onProgress, onComplete, onError)
                    }

                    override fun onError(error: String) {
                        onError(error)
                    }
                },
            )
        }.onFailure {
            onError(it.message ?: "创建离线地图任务失败")
        }
    }

    private val activeRegions = ConcurrentHashMap<Long, OfflineRegion>()

    fun activeDownloadIds(): Set<Long> = activeRegions.keys.toSet()

    /**
     * Pauses one specific offline map download while preserving its cached tiles
     * and keeping all other concurrent downloads running uninterrupted.
     */
    fun pauseRegion(regionId: Long) {
        val region = activeRegions.remove(regionId) ?: return
        runCatching {
            region.setObserver(null)
            region.setDownloadState(OfflineRegion.STATE_INACTIVE)
        }
    }

    /**
     * Pauses all currently active offline map downloads while preserving all fetched tiles
     * in MapLibre's local SQLite cache so each can be resumed independently later.
     */
    fun pauseActiveDownload() {
        val snapshot = activeRegions.keys.toList()
        snapshot.forEach { pauseRegion(it) }
    }

    /**
     * Resumes an incomplete offline region from the exact tiles already persisted locally,
     * without blocking or cancelling other active downloads.
     */
    fun resumeRegion(
        regionId: Long,
        onRegionIdMigrated: (newRegionId: Long) -> Unit = {},
        onProgress: (percent: Int, completed: Long, required: Long) -> Unit,
        onComplete: () -> Unit,
        onError: (String) -> Unit,
    ) {
        if (activeRegions.containsKey(regionId)) return
        if (activeRegions.size >= MAX_CONCURRENT_DOWNLOADS) {
            onError("同时最多支持 $MAX_CONCURRENT_DOWNLOADS 个离线下载任务，请先暂停一个任务")
            return
        }
        runCatching {
            manager().listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
                override fun onList(offlineRegions: Array<OfflineRegion>?) {
                    val target = offlineRegions?.firstOrNull { it.id == regionId }
                    if (target == null) {
                        onError("未找到该离线区域")
                        return
                    }
                    // Transparently migrate legacy file:// or asset:// style URIs to https://appgo-styles.local/... on resume
                    val def = target.definition as? OfflineTilePyramidRegionDefinition
                    val legacyUrl = def?.styleURL
                    val legacyBounds = def?.bounds
                    if (legacyUrl != null && legacyBounds != null && MapLibreStyleRegistry.isLegacyNonHttpStyleUri(legacyUrl)) {
                        val meta = parseMetadata(target.metadata)
                        val migratedUrl = MapLibreStyleRegistry.normalizeLegacyStyleUri(legacyUrl, meta.optString(KEY_STYLE_ID))
                        val newDef = OfflineTilePyramidRegionDefinition(
                            migratedUrl,
                            legacyBounds,
                            def.minZoom,
                            def.maxZoom,
                            def.pixelRatio,
                        )
                        meta.put(KEY_STYLE_URL, migratedUrl)
                        manager().createOfflineRegion(
                            newDef,
                            meta.toString().toByteArray(Charsets.UTF_8),
                            object : OfflineManager.CreateOfflineRegionCallback {
                                override fun onCreate(offlineRegion: OfflineRegion) {
                                    // Clean up broken legacy region record
                                    target.setDownloadState(OfflineRegion.STATE_INACTIVE)
                                    target.delete(object : OfflineRegion.OfflineRegionDeleteCallback {
                                        override fun onDelete() = Unit
                                        override fun onError(error: String) = Unit
                                    })
                                    activeRegions[offlineRegion.id] = offlineRegion
                                    onRegionIdMigrated(offlineRegion.id)
                                    attachObserverAndStart(offlineRegion, onProgress, onComplete, onError)
                                }

                                override fun onError(error: String) {
                                    activeRegions[target.id] = target
                                    attachObserverAndStart(target, onProgress, onComplete, onError)
                                }
                            },
                        )
                        return
                    }
                    activeRegions[target.id] = target
                    attachObserverAndStart(target, onProgress, onComplete, onError)
                }

                override fun onError(error: String) {
                    onError(error)
                }
            })
        }.onFailure {
            onError(it.message ?: "续传离线地图失败")
        }
    }

    private fun attachObserverAndStart(
        offlineRegion: OfflineRegion,
        onProgress: (percent: Int, completed: Long, required: Long) -> Unit,
        onComplete: () -> Unit,
        onError: (String) -> Unit,
    ) {
        val completedOnce = AtomicBoolean(false)
        offlineRegion.setObserver(object : OfflineRegion.OfflineRegionObserver {
            override fun onStatusChanged(status: OfflineRegionStatus) {
                val required = status.requiredResourceCount
                val completed = status.completedResourceCount
                val percent = if (required > 0) {
                    ((completed * 100.0) / required).toInt().coerceIn(0, 100)
                } else 0
                onProgress(percent, completed, required)
                if (status.isComplete && completedOnce.compareAndSet(false, true)) {
                    offlineRegion.setObserver(null)
                    offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE)
                    activeRegions.remove(offlineRegion.id)
                    onComplete()
                }
            }

            override fun onError(error: OfflineRegionError) {
                if (!completedOnce.get()) {
                    onError("${error.reason}: ${error.message}")
                }
            }

            override fun mapboxTileCountLimitExceeded(limit: Long) {
                if (!completedOnce.get()) {
                    activeRegions.remove(offlineRegion.id)
                    onError("超出离线瓦片数量上限（$limit），请缩小区域或降低最大缩放级别")
                }
            }
        })
        offlineRegion.setDownloadState(OfflineRegion.STATE_ACTIVE)
    }

    fun renameRegion(
        regionId: Long,
        newName: String,
        onDone: () -> Unit,
        onError: (String) -> Unit,
    ) {
        val cleanName = newName.trim()
        if (cleanName.isBlank()) {
            onError("区域名称不能为空")
            return
        }
        runCatching {
            manager().listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
                override fun onList(offlineRegions: Array<OfflineRegion>?) {
                    val target = offlineRegions?.firstOrNull { it.id == regionId }
                    if (target == null) {
                        onError("未找到对应离线区域")
                        return
                    }
                    val meta = parseMetadata(target.metadata).apply {
                        put(KEY_NAME, cleanName)
                    }
                    target.updateMetadata(
                        meta.toString().toByteArray(Charsets.UTF_8),
                        object : OfflineRegion.OfflineRegionUpdateMetadataCallback {
                            override fun onUpdate(metadata: ByteArray) {
                                onDone()
                            }

                            override fun onError(error: String) {
                                onError(error)
                            }
                        },
                    )
                }

                override fun onError(error: String) {
                    onError(error)
                }
            })
        }.onFailure {
            onError(it.message ?: "重命名离线地图失败")
        }
    }

    fun deleteRegion(regionId: Long, onDone: () -> Unit, onError: (String) -> Unit) {
        activeRegions.remove(regionId)?.let { active ->
            runCatching {
                active.setObserver(null)
                active.setDownloadState(OfflineRegion.STATE_INACTIVE)
            }
        }
        runCatching {
            manager().listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
                override fun onList(offlineRegions: Array<OfflineRegion>?) {
                    val target = offlineRegions?.firstOrNull { it.id == regionId }
                    if (target == null) {
                        onDone()
                        return
                    }
                    target.setObserver(null)
                    target.setDownloadState(OfflineRegion.STATE_INACTIVE)
                    target.delete(object : OfflineRegion.OfflineRegionDeleteCallback {
                        override fun onDelete() {
                            onDone()
                        }

                        override fun onError(error: String) {
                            onError(error)
                        }
                    })
                }

                override fun onError(error: String) {
                    onError(error)
                }
            })
        }.onFailure {
            onError(it.message ?: "删除离线地图失败")
        }
    }

    private fun parseMetadata(bytes: ByteArray?): JSONObject {
        if (bytes == null || bytes.isEmpty()) return JSONObject()
        return runCatching { JSONObject(String(bytes, Charsets.UTF_8)) }.getOrElse { JSONObject() }
    }

    companion object {
        const val OFFLINE_VECTOR_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"
        const val MAX_CONCURRENT_DOWNLOADS = 3
        const val OFFLINE_TILE_COUNT_LIMIT = 50_000L
        private const val KEY_NAME = "region_name"
        private const val KEY_STYLE_ID = "style_id"
        private const val KEY_STYLE = "style_label"
        private const val KEY_STYLE_URL = "style_url"
        private const val KEY_RADIUS = "radius_km"
        private const val KEY_CENTER_LAT = "center_lat"
        private const val KEY_CENTER_LON = "center_lon"
        private const val KEY_NORTH = "north"
        private const val KEY_SOUTH = "south"
        private const val KEY_EAST = "east"
        private const val KEY_WEST = "west"
        private const val KEY_MIN_ZOOM = "min_zoom"
        private const val KEY_MAX_ZOOM = "max_zoom"
        private const val KEY_CREATED_AT = "created_at"

        val OSM_STYLE_JSON = """
            {
              "version": 8,
              "sources": {
                "osm-raster": {
                  "type": "raster",
                  "tiles": ["https://tile.openstreetmap.org/{z}/{x}/{y}.png"],
                  "tileSize": 256,
                  "maxzoom": 19,
                  "attribution": "© OpenStreetMap contributors"
                }
              },
              "layers": [
                { "id": "osm-layer", "type": "raster", "source": "osm-raster" }
              ]
            }
        """.trimIndent()

        val OPENTOPO_STYLE_JSON = """
            {
              "version": 8,
              "sources": {
                "opentopo-raster": {
                  "type": "raster",
                  "tiles": [
                    "https://a.tile.opentopomap.org/{z}/{x}/{y}.png",
                    "https://b.tile.opentopomap.org/{z}/{x}/{y}.png",
                    "https://c.tile.opentopomap.org/{z}/{x}/{y}.png"
                  ],
                  "tileSize": 256,
                  "maxzoom": 17,
                  "attribution": "© OpenTopoMap (CC-BY-SA), © OpenStreetMap contributors"
                }
              },
              "layers": [
                { "id": "opentopo-layer", "type": "raster", "source": "opentopo-raster" }
              ]
            }
        """.trimIndent()

        /**
         * Outdoor composite basemap combining OpenTopoMap (contour lines, elevation labels,
         * hillshade) with Waymarked Trails transparent hiking route overlay.
         * Downloaded offline regions automatically cache both sources together.
         */
        val OPENTOPO_HIKING_STYLE_JSON = """
            {
              "version": 8,
              "sources": {
                "opentopo-raster": {
                  "type": "raster",
                  "tiles": [
                    "https://a.tile.opentopomap.org/{z}/{x}/{y}.png",
                    "https://b.tile.opentopomap.org/{z}/{x}/{y}.png",
                    "https://c.tile.opentopomap.org/{z}/{x}/{y}.png"
                  ],
                  "tileSize": 256,
                  "maxzoom": 17,
                  "attribution": "© OpenTopoMap (CC-BY-SA), © OpenStreetMap"
                },
                "hiking-trails": {
                  "type": "raster",
                  "tiles": [
                    "https://tile.waymarkedtrails.org/hiking/{z}/{x}/{y}.png"
                  ],
                  "tileSize": 256,
                  "maxzoom": 17,
                  "attribution": "© Waymarked Trails (CC-BY-SA)"
                }
              },
              "layers": [
                { "id": "opentopo-layer", "type": "raster", "source": "opentopo-raster" },
                { "id": "hiking-trails-layer", "type": "raster", "source": "hiking-trails", "paint": { "raster-opacity": 0.9 } }
              ]
            }
        """.trimIndent()
    }
}

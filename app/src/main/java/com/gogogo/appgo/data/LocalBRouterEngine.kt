package com.gogogo.appgo.data

import android.content.Context
import btools.router.OsmNodeNamed
import btools.router.ProfileCache
import btools.router.RoutingContext
import btools.router.RoutingEngine
import com.gogogo.appgo.domain.navigation.BRouterSegmentTileHelper
import com.gogogo.appgo.model.GpsTrackPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/**
 * Pure-Java local offline routing engine powered by `brouter-1.7.10-ro.jar` (338 KB, zero native deps).
 * Uses user-downloaded `.rd5` segments in `files/brouter_segments/` and bundled `.brf` profiles
 * in `assets/brouter/` to compute dynamic routes & off-route reroutes with zero internet access.
 */
object LocalBRouterEngine {
    private const val PROFILES_ASSET_DIR = "brouter"
    private const val PROFILES_DISK_DIR = "brouter_profiles"
    private const val ROUTING_TIMEOUT_MS = 15_000L
    private val PROFILE_FILES = listOf(
        "lookups.dat",
        "hiking-mountain.brf",
        "fastbike.brf",
        "car-fast.brf",
        "trekking.brf",
        "shortest.brf",
    )

    private val engineMutex = Mutex()

    fun toILat(lat: Double): Int = ((lat + 90.0) * 1_000_000.0).roundToInt()
    fun toILon(lon: Double): Int = ((lon + 180.0) * 1_000_000.0).roundToInt()
    fun fromILat(iLat: Int): Double = iLat / 1_000_000.0 - 90.0
    fun fromILon(iLon: Int): Double = iLon / 1_000_000.0 - 180.0

    fun missingSegmentFiles(
        context: Context,
        waypoints: List<Pair<Double, Double>>,
    ): List<String> {
        if (waypoints.size < 2) return emptyList()
        val minLat = waypoints.minOf { it.first }
        val maxLat = waypoints.maxOf { it.first }
        val minLon = waypoints.minOf { it.second }
        val maxLon = waypoints.maxOf { it.second }
        return BRouterSegmentTileHelper.tilesForBounds(minLat, minLon, maxLat, maxLon)
            .filterNot { BRouterSegmentManager.isDownloaded(context, it) }
            .map { it.fileName }
    }

    fun hasCoveringSegments(
        context: Context,
        waypoints: List<Pair<Double, Double>>,
    ): Boolean = waypoints.size >= 2 && missingSegmentFiles(context, waypoints).isEmpty()

    private fun ensureProfilesExtracted(context: Context): File {
        val dir = File(context.applicationContext.filesDir, PROFILES_DISK_DIR).apply { mkdirs() }
        val assets = context.applicationContext.assets
        PROFILE_FILES.forEach { name ->
            val out = File(dir, name)
            if (!out.exists() || out.length() == 0L) {
                assets.open("$PROFILES_ASSET_DIR/$name").use { input ->
                    out.outputStream().use { output -> input.copyTo(output) }
                }
            }
        }
        return dir
    }

    suspend fun computeRoute(
        context: Context,
        waypoints: List<Pair<Double, Double>>,
        profile: BRouterProfile,
        alternativeIdx: Int = 0,
    ): Result<List<GpsTrackPoint>> = withContext(Dispatchers.Default) {
        if (waypoints.size < 2) {
            return@withContext Result.failure(IllegalArgumentException("至少需要起点和终点两个坐标"))
        }
        val missing = missingSegmentFiles(context, waypoints)
        if (missing.isNotEmpty()) {
            return@withContext Result.failure(
                IllegalStateException("缺少离线算路切片：${missing.joinToString(", ")}")
            )
        }
        engineMutex.withLock {
            runCatching {
                val profilesDir = ensureProfilesExtracted(context)
                val brfFile = File(profilesDir, "${profile.id}.brf")
                if (!brfFile.isFile) error("离线配置文件缺失: ${brfFile.name}")

                val rc = RoutingContext().apply {
                    localFunction = brfFile.absolutePath
                    profileTimestamp = brfFile.lastModified()
                    this.alternativeIdx = alternativeIdx.coerceIn(0, 3)
                    memoryclass = 64
                }
                ProfileCache.parseProfile(rc)
                val osmWaypoints = waypoints.mapIndexed { idx, (lat, lon) ->
                    OsmNodeNamed().apply {
                        name = when (idx) {
                            0 -> "from"
                            waypoints.lastIndex -> "to"
                            else -> "via$idx"
                        }
                        ilat = toILat(lat)
                        ilon = toILon(lon)
                    }
                }
                val segDir = BRouterSegmentManager.segmentsDir(context)
                val engine = RoutingEngine(null, null, segDir, osmWaypoints, rc)
                engine.quite = true
                try {
                    engine.doRun(ROUTING_TIMEOUT_MS)
                } finally {
                    ProfileCache.releaseProfile(rc)
                }

                val err = engine.errorMessage
                val track = engine.foundTrack
                if (track == null || track.nodes == null || track.nodes.size < 2) {
                    error(err?.takeIf { it.isNotBlank() } ?: "本地离线算路未找到可行路径")
                }
                track.nodes.map { el ->
                    val rawEle = el.elev
                    val ele = if (rawEle.isFinite() && rawEle > -9000.0 && rawEle < 9000.0) rawEle else null
                    GpsTrackPoint(
                        latitude = fromILat(el.iLat),
                        longitude = fromILon(el.iLon),
                        altitudeMeters = ele,
                        timestampMillis = 0L,
                        speedMps = null,
                    )
                }
            }
        }
    }
}

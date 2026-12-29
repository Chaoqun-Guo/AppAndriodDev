package com.gogogo.appgo

import com.gogogo.appgo.data.GpsLogRepository
import com.gogogo.appgo.model.GpsTrackPoint
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.time.LocalDateTime

class GpsLogRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun createRepo(): Pair<GpsLogRepository, File> {
        val logs = tempFolder.newFolder("gps_logs")
        val exports = tempFolder.newFolder("gps_exports")
        return GpsLogRepository(logs, exports) to logs
    }

    @Test
    fun normalizeGpxFileName_sanitizesAndAppendsExtension() {
        assertEquals("morning_hike.gpx", GpsLogRepository.normalizeGpxFileName("morning hike"))
        assertEquals("西山徒步.gpx", GpsLogRepository.normalizeGpxFileName("西山徒步.gpx"))
        assertEquals("a_b_c.gpx", GpsLogRepository.normalizeGpxFileName("../a/b\\c"))
        assertTrue(GpsLogRepository.normalizeGpxFileName("   ").endsWith(".gpx"))
        assertTrue(GpsLogRepository.normalizeGpxFileName("...").startsWith("gps_"))
    }

    @Test
    fun createAndAppendTrackPoints_preservesValidGpxWithoutFakeWeather() = runBlocking {
        val (repo, logs) = createRepo()
        val created = repo.createFile("trail_01", LocalDateTime.of(2026, 4, 24, 9, 30, 0)).getOrThrow()
        assertFalse(created.alreadyExisted)
        assertEquals("trail_01.gpx", created.fileItem.name)
        assertEquals(0, created.pointCount)

        repo.appendTrackPoint(
            "trail_01.gpx",
            GpsTrackPoint(
                latitude = 31.230416,
                longitude = 121.473701,
                altitudeMeters = 12.34,
                timestampMillis = 1_776_994_200_000L,
                speedMps = 1.5,
                pressureHpa = 1011.2f,
            ),
        ).getOrThrow()

        repo.appendTrackPoint(
            "trail_01.gpx",
            GpsTrackPoint(
                latitude = 31.230516,
                longitude = 121.473801,
                altitudeMeters = null,
                timestampMillis = 1_776_994_260_000L,
                speedMps = null,
                pressureHpa = null,
            ),
        ).getOrThrow()

        assertEquals(2, repo.countTrackPoints("trail_01.gpx"))
        val xml = File(logs, "trail_01.gpx").readText(StandardCharsets.UTF_8)
        assertTrue(xml.contains("lat=\"31.2304160\""))
        assertTrue(xml.contains("lon=\"121.4737010\""))
        assertTrue(xml.contains("<pressure_hpa>1011.20</pressure_hpa>"))
        assertFalse(xml.contains("temperature_c"))
        assertFalse(xml.contains("wind_speed_ms"))
        assertFalse(xml.contains("precipitation_mm"))
        assertTrue(xml.trimEnd().endsWith("</gpx>"))
    }

    @Test
    fun appendTrackPoint_fallsBackForExternalGpxFormat() = runBlocking {
        val (repo, logs) = createRepo()
        val externalGpx = """
            <?xml version="1.0" encoding="UTF-8"?>
            <gpx version="1.1"><trk><trkseg><trkpt lat="30.0" lon="120.0"><time>2026-01-01T00:00:00Z</time></trkpt></trkseg></trk></gpx>
        """.trimIndent()
        File(logs, "ext.gpx").writeText(externalGpx, StandardCharsets.UTF_8)

        repo.appendTrackPoint(
            "ext.gpx",
            GpsTrackPoint(30.1, 120.1, 50.0, 1_776_994_200_000L, 2.0),
        ).getOrThrow()

        assertEquals(2, repo.countTrackPoints("ext.gpx"))
    }

    @Test
    fun renameDeleteImportExport_workSafely() = runBlocking {
        val (repo, _) = createRepo()
        repo.createFile("one", LocalDateTime.of(2026, 4, 24, 10, 0, 0)).getOrThrow()

        // Same-name rename is a no-op success
        assertEquals("one.gpx", repo.renameFile("one.gpx", "one").getOrThrow())

        // Rename to new name
        assertEquals("two.gpx", repo.renameFile("one.gpx", "two").getOrThrow())
        assertEquals(listOf("two.gpx"), repo.listFiles().map { it.name })

        // Export to stream
        val out = ByteArrayOutputStream()
        repo.exportToStream("two.gpx", out).getOrThrow()
        assertTrue(out.toString(StandardCharsets.UTF_8).contains("<gpx"))

        // Import valid GPX avoids overwriting existing file name
        val imported = repo.importFromStream("two.gpx", ByteArrayInputStream(out.toByteArray())).getOrThrow()
        assertEquals("two_1.gpx", imported.fileItem.name)

        // Import invalid content fails
        val bad = repo.importFromStream("bad.gpx", ByteArrayInputStream("hello world".toByteArray()))
        assertTrue(bad.isFailure)

        // Reject path traversal
        assertTrue(repo.deleteFile("../secret.gpx").isFailure)

        // Delete works
        repo.deleteFile("two.gpx").getOrThrow()
        assertEquals(listOf("two_1.gpx"), repo.listFiles().map { it.name })
    }

    @Test
    fun appendTrackPoint_splitsNewTrksegAfterFiveMinuteGap() = runBlocking {
        val (repo, logs) = createRepo()
        repo.createFile("gap_split", LocalDateTime.of(2026, 12, 28, 13, 0, 0)).getOrThrow()
        val t0 = 1_798_434_000_000L
        repo.appendTrackPoint("gap_split.gpx", GpsTrackPoint(39.9500, 116.3000, 50.0, t0, 1.2)).getOrThrow()
        // 30s later -> same <trkseg>
        repo.appendTrackPoint("gap_split.gpx", GpsTrackPoint(39.9503, 116.3000, 51.0, t0 + 30_000L, 1.2)).getOrThrow()
        // 10m later -> new <trkseg>
        repo.appendTrackPoint("gap_split.gpx", GpsTrackPoint(39.9700, 116.3000, 60.0, t0 + 630_000L, 1.2)).getOrThrow()
        // 30s after resumed point -> stays inside second <trkseg>
        repo.appendTrackPoint("gap_split.gpx", GpsTrackPoint(39.9703, 116.3000, 61.0, t0 + 660_000L, 1.2)).getOrThrow()

        val xml = File(logs, "gap_split.gpx").readText(StandardCharsets.UTF_8)
        assertEquals(2, Regex("<trkseg>").findAll(xml).count())
        assertEquals(2, Regex("</trkseg>").findAll(xml).count())
        assertEquals(4, repo.countTrackPoints("gap_split.gpx"))
        assertTrue(xml.trimEnd().endsWith("</gpx>"))
    }

    @Test
    fun createFile_withEnsureUniqueNeverOverwritesExistingSameDayTrack() = runBlocking {
        val (repo, _) = createRepo()
        val first = repo.createFile("20261229_徒步", LocalDateTime.of(2026, 12, 29, 8, 15, 0), ensureUnique = true).getOrThrow()
        repo.appendTrackPoint(first.fileItem.name, GpsTrackPoint(39.95, 116.30, 50.0, 1_798_500_000_000L, 1.0)).getOrThrow()

        val second = repo.createFile("20261229_徒步", LocalDateTime.of(2026, 12, 29, 10, 20, 0), ensureUnique = true).getOrThrow()
        assertFalse(second.alreadyExisted)
        assertEquals("20261229_徒步_1.gpx", second.fileItem.name)
        assertEquals(0, second.pointCount)
        assertEquals(1, repo.countTrackPoints(first.fileItem.name))
    }
}

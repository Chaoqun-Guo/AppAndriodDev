package com.gogogo.appgo

import com.gogogo.appgo.data.AppBackupManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class AppBackupManagerTest {

    @Test
    fun exportAndRestore_roundTripsTracksAndPhotos() {
        val srcDir = Files.createTempDirectory("appgo_bak_src").toFile()
        val dstDir = Files.createTempDirectory("appgo_bak_dst").toFile()
        try {
            val gpxDir = srcDir.resolve("gps_logs").apply { mkdirs() }
            val photoDir = srcDir.resolve("waypoint_photos").apply { mkdirs() }
            gpxDir.resolve("hike.gpx").writeText("<gpx/>")
            photoDir.resolve("wpt_1.jpg").writeBytes(byteArrayOf(1, 2, 3, 4))

            val baos = ByteArrayOutputStream()
            val configPayload = """{"theme":"DARK","offRouteMeters":25}""".toByteArray()
            val exported = AppBackupManager.exportToZip(
                srcDir,
                baos,
                extraConfigEntries = mapOf("app_config.json" to configPayload),
            ).getOrThrow()
            assertEquals(1, exported.gpxCount)
            assertEquals(1, exported.photoCount)
            assertEquals(1, exported.configCount)

            val restoredConfigs = mutableMapOf<String, String>()
            val restored = AppBackupManager.restoreFromZip(
                dstDir,
                ByteArrayInputStream(baos.toByteArray()),
                onConfigEntry = { name, bytes -> restoredConfigs[name] = bytes.decodeToString() },
            ).getOrThrow()
            assertEquals(1, restored.gpxCount)
            assertEquals(1, restored.photoCount)
            assertEquals(1, restored.configCount)
            assertEquals("<gpx/>", dstDir.resolve("gps_logs/hike.gpx").readText())
            assertTrue(dstDir.resolve("waypoint_photos/wpt_1.jpg").exists())
            assertEquals("""{"theme":"DARK","offRouteMeters":25}""", restoredConfigs["app_config.json"])
        } finally {
            srcDir.deleteRecursively()
            dstDir.deleteRecursively()
        }
    }

    @Test
    fun restoreFromZip_blocksZipSlipAndDisallowedPaths() {
        val dstDir = Files.createTempDirectory("appgo_bak_slip").toFile()
        try {
            val baos = ByteArrayOutputStream()
            ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(ZipEntry("gps_logs/../../evil.txt"))
                zos.write("nope".toByteArray())
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("shared_prefs/secrets.xml"))
                zos.write("secret".toByteArray())
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("gps_logs/safe.gpx"))
                zos.write("<gpx/>".toByteArray())
                zos.closeEntry()
            }
            val restored = AppBackupManager.restoreFromZip(dstDir, ByteArrayInputStream(baos.toByteArray())).getOrThrow()
            assertEquals(1, restored.gpxCount)
            assertEquals(0, restored.photoCount)
            assertTrue(dstDir.resolve("gps_logs/safe.gpx").exists())
            assertFalse(dstDir.resolve("shared_prefs/secrets.xml").exists())
            assertFalse(dstDir.parentFile?.resolve("evil.txt")?.exists() == true)
        } finally {
            dstDir.deleteRecursively()
        }
    }

    @Test
    fun restoreFromZip_rejectsNestedSubdirsAndRollsBackOnCorruptZip() {
        val dstDir = Files.createTempDirectory("appgo_bak_atomic").toFile()
        try {
            val gpxDir = dstDir.resolve("gps_logs").apply { mkdirs() }
            gpxDir.resolve("existing.gpx").writeText("<gpx>original</gpx>")

            // Nested path should be ignored
            val nestedZip = ByteArrayOutputStream()
            ZipOutputStream(nestedZip).use { zos ->
                zos.putNextEntry(ZipEntry("gps_logs/sub/nested.gpx"))
                zos.write("<gpx/>".toByteArray())
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("gps_logs/flat.gpx"))
                zos.write("<gpx>flat</gpx>".toByteArray())
                zos.closeEntry()
            }
            val nestedRes = AppBackupManager.restoreFromZip(dstDir, ByteArrayInputStream(nestedZip.toByteArray())).getOrThrow()
            assertEquals(1, nestedRes.gpxCount)
            assertFalse(dstDir.resolve("gps_logs/sub/nested.gpx").exists())
            assertTrue(dstDir.resolve("gps_logs/flat.gpx").exists())

            // Truncated/corrupt archive inside the entry payload must NOT overwrite existing file
            val corrupt = ByteArrayOutputStream()
            ZipOutputStream(corrupt).use { zos ->
                zos.putNextEntry(ZipEntry("gps_logs/existing.gpx"))
                zos.write("<gpx>${"corrupt".repeat(40)}</gpx>".toByteArray())
                zos.closeEntry()
            }
            val truncated = corrupt.toByteArray().copyOf(45)
            val failRes = AppBackupManager.restoreFromZip(dstDir, ByteArrayInputStream(truncated))
            assertTrue(failRes.isFailure)
            assertEquals("<gpx>original</gpx>", dstDir.resolve("gps_logs/existing.gpx").readText())
            // Staging directory must be cleaned up
            assertTrue(dstDir.listFiles()?.none { it.name.startsWith(".restore_staging_") } == true)
        } finally {
            dstDir.deleteRecursively()
        }
    }
}

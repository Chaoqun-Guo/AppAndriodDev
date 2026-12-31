package com.gogogo.appgo.data

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class BackupSummary(
    val gpxCount: Int,
    val photoCount: Int,
    val totalBytes: Long,
    val configCount: Int = 0,
)

/**
 * Pure JVM ZIP backup & restore utility for AppGo local data:
 * backs up `gps_logs/` (all GPX tracks), `waypoint_photos/` (linked waypoint photos),
 * and non-secret `config/` JSON files (settings, presets, contacts, weather favorites,
 * map UI memory, language preference).
 * Intentionally excludes Keystore-encrypted SMTP & WebDAV credentials for security.
 */
object AppBackupManager {

    private const val MAX_ENTRY_BYTES = 50L * 1024L * 1024L // 50 MB safety cap per file
    internal const val MAX_TOTAL_BYTES = 500L * 1024L * 1024L // 500 MB total extraction cap (Zip-bomb guard)
    internal const val MAX_ENTRIES = 5_000 // Max entries per archive (Zip-bomb guard)
    private val ALLOWED_ROOTS = setOf("gps_logs/", "waypoint_photos/", "config/")

    fun exportToZip(
        filesDir: File,
        outputStream: OutputStream,
        extraConfigEntries: Map<String, ByteArray> = emptyMap(),
    ): Result<BackupSummary> = runCatching {
        var gpxCount = 0
        var photoCount = 0
        var configCount = 0
        var totalBytes = 0L

        ZipOutputStream(outputStream.buffered()).use { zos ->
            listOf("gps_logs", "waypoint_photos").forEach { dirName ->
                val dir = File(filesDir, dirName)
                if (!dir.exists() || !dir.isDirectory) return@forEach
                dir.listFiles()?.forEach { file ->
                    if (!file.isFile) return@forEach
                    val entryName = "$dirName/${file.name}"
                    zos.putNextEntry(ZipEntry(entryName))
                    file.inputStream().use { input ->
                        totalBytes += input.copyTo(zos)
                    }
                    zos.closeEntry()
                    if (dirName == "gps_logs") gpxCount += 1 else photoCount += 1
                }
            }
            extraConfigEntries.forEach { (name, bytes) ->
                val safeName = name.replace('\\', '/').trimStart('/')
                if (safeName.isNotBlank() && !safeName.contains("..") && !safeName.contains('/')) {
                    zos.putNextEntry(ZipEntry("config/$safeName"))
                    zos.write(bytes)
                    zos.closeEntry()
                    totalBytes += bytes.size
                    configCount += 1
                }
            }
        }
        BackupSummary(gpxCount = gpxCount, photoCount = photoCount, totalBytes = totalBytes, configCount = configCount)
    }

    /**
     * Restores backed-up files from [inputStream] into [filesDir] with strict Zip-Slip,
     * single-segment filename, total-size, and entry-count protection.
     * Stages extracted files into a temp directory and commits ONLY after the entire ZIP validates cleanly.
     */
    fun restoreFromZip(
        filesDir: File,
        inputStream: InputStream,
        onConfigEntry: ((String, ByteArray) -> Unit)? = null,
    ): Result<BackupSummary> {
        val canonicalRoot = filesDir.canonicalFile
        val stagingRoot = File(canonicalRoot, ".restore_staging_${System.nanoTime()}")
        return runCatching {
            val stagedFiles = mutableListOf<Pair<File, String>>() // staged file -> relative path ("gps_logs/a.gpx")
            val stagedConfigs = mutableListOf<Pair<String, ByteArray>>()
            var gpxCount = 0
            var photoCount = 0
            var configCount = 0
            var totalBytes = 0L
            var entryCount = 0

            stagingRoot.mkdirs()
            val canonicalStaging = stagingRoot.canonicalFile

            ZipInputStream(inputStream.buffered()).use { zis ->
                var entry: ZipEntry? = zis.nextEntry
                while (entry != null) {
                    entryCount += 1
                    if (entryCount > MAX_ENTRIES) {
                        error("Backup exceeds max entry count ($MAX_ENTRIES)")
                    }
                    val rawName = entry.name.replace('\\', '/')
                    val matchedRoot = ALLOWED_ROOTS.firstOrNull { rawName.startsWith(it) }
                    if (!entry.isDirectory && matchedRoot != null && !rawName.contains("..")) {
                        val leaf = rawName.removePrefix(matchedRoot)
                        // Enforce single-segment regular filenames inside each allowed folder
                        if (leaf.isNotBlank() && !leaf.contains('/')) {
                            if (matchedRoot == "config/") {
                                val buf = ByteArrayOutputStream()
                                val chunk = ByteArray(4096)
                                var written = 0L
                                while (true) {
                                    val read = zis.read(chunk)
                                    if (read <= 0) break
                                    written += read
                                    totalBytes += read
                                    if (written > MAX_ENTRY_BYTES) {
                                        error("Config entry exceeds 50 MB limit: $rawName")
                                    }
                                    if (totalBytes > MAX_TOTAL_BYTES) {
                                        error("Backup exceeds 500 MB total extraction limit")
                                    }
                                    buf.write(chunk, 0, read)
                                }
                                stagedConfigs += leaf to buf.toByteArray()
                                configCount += 1
                            } else {
                                val stagedFile = File(canonicalStaging, rawName).canonicalFile
                                if (stagedFile.path.startsWith(canonicalStaging.path + File.separator)) {
                                    stagedFile.parentFile?.mkdirs()
                                    var written = 0L
                                    val buf = ByteArray(8192)
                                    stagedFile.outputStream().use { out ->
                                        while (true) {
                                            val read = zis.read(buf)
                                            if (read <= 0) break
                                            written += read
                                            totalBytes += read
                                            if (written > MAX_ENTRY_BYTES) {
                                                error("Backup entry exceeds 50 MB limit: $rawName")
                                            }
                                            if (totalBytes > MAX_TOTAL_BYTES) {
                                                error("Backup exceeds 500 MB total extraction limit")
                                            }
                                            out.write(buf, 0, read)
                                        }
                                    }
                                    stagedFiles += stagedFile to rawName
                                    if (matchedRoot == "gps_logs/") gpxCount += 1 else photoCount += 1
                                }
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            // Commit atomically after entire ZIP parsed cleanly
            stagedFiles.forEach { (src, relPath) ->
                val dest = File(canonicalRoot, relPath).canonicalFile
                if (dest.path.startsWith(canonicalRoot.path + File.separator)) {
                    dest.parentFile?.mkdirs()
                    src.copyTo(dest, overwrite = true)
                }
            }
            stagedConfigs.forEach { (name, bytes) ->
                onConfigEntry?.invoke(name, bytes)
            }

            BackupSummary(gpxCount = gpxCount, photoCount = photoCount, totalBytes = totalBytes, configCount = configCount)
        }.also {
            runCatching { stagingRoot.deleteRecursively() }
        }
    }
}

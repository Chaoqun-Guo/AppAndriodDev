package com.gogogo.appgo.data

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
 * and non-secret `config/` JSON files (settings, presets, contacts, weather favorites).
 * Intentionally excludes Keystore-encrypted SMTP credentials for security.
 */
object AppBackupManager {

    private const val MAX_ENTRY_BYTES = 50L * 1024L * 1024L // 50 MB safety cap per file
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
                if (safeName.isNotBlank() && !safeName.contains("..")) {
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
     * Restores backed-up files from [inputStream] into [filesDir] with strict Zip-Slip protection.
     * Only restores regular files inside `gps_logs/`, `waypoint_photos/`, and `config/`.
     */
    fun restoreFromZip(
        filesDir: File,
        inputStream: InputStream,
        onConfigEntry: ((String, ByteArray) -> Unit)? = null,
    ): Result<BackupSummary> = runCatching {
        val canonicalRoot = filesDir.canonicalFile
        var gpxCount = 0
        var photoCount = 0
        var configCount = 0
        var totalBytes = 0L

        ZipInputStream(inputStream.buffered()).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            while (entry != null) {
                val rawName = entry.name.replace('\\', '/')
                if (!entry.isDirectory && ALLOWED_ROOTS.any { rawName.startsWith(it) } && !rawName.contains("..")) {
                    if (rawName.startsWith("config/")) {
                        val buf = java.io.ByteArrayOutputStream()
                        val chunk = ByteArray(4096)
                        var written = 0L
                        while (true) {
                            val read = zis.read(chunk)
                            if (read <= 0) break
                            written += read
                            if (written > MAX_ENTRY_BYTES) {
                                error("备份配置超过 50MB 安全上限: $rawName")
                            }
                            buf.write(chunk, 0, read)
                        }
                        val bytes = buf.toByteArray()
                        totalBytes += bytes.size
                        configCount += 1
                        onConfigEntry?.invoke(rawName.removePrefix("config/"), bytes)
                    } else {
                        val outFile = File(canonicalRoot, rawName).canonicalFile
                        if (outFile.path.startsWith(canonicalRoot.path + File.separator)) {
                            outFile.parentFile?.mkdirs()
                            var written = 0L
                            val buf = ByteArray(8192)
                            outFile.outputStream().use { out ->
                                while (true) {
                                    val read = zis.read(buf)
                                    if (read <= 0) break
                                    written += read
                                    if (written > MAX_ENTRY_BYTES) {
                                        error("备份文件单条超过 50MB 安全上限: $rawName")
                                    }
                                    out.write(buf, 0, read)
                                }
                            }
                            totalBytes += written
                            if (rawName.startsWith("gps_logs/")) gpxCount += 1 else photoCount += 1
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        BackupSummary(gpxCount = gpxCount, photoCount = photoCount, totalBytes = totalBytes, configCount = configCount)
    }
}

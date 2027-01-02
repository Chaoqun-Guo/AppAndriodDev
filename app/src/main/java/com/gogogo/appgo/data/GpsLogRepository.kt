package com.gogogo.appgo.data

import com.gogogo.appgo.model.GpsLogFileItem
import com.gogogo.appgo.model.GpsTrackPoint
import com.gogogo.appgo.model.GpsWaypoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.BasicFileAttributes
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Thread-safe, IO-dispatched GPX file storage repository.
 *
 * Uses O(1) tail patching for standard AppGo GPX files and falls back to
 * atomic temp-file replacement for externally formatted GPX files.
 */
class GpsLogRepository(
    private val logsDir: File,
    private val exportsDir: File,
) {
    private val fileMutex = Mutex()

    init {
        logsDir.mkdirs()
        exportsDir.mkdirs()
    }

    suspend fun listFiles(): List<GpsLogFileItem> = withContext(Dispatchers.IO) {
        fileMutex.withLock {
            logsDir.mkdirs()
            logsDir.listFiles()
                ?.filter { it.isFile && it.extension.lowercase(Locale.ROOT) == "gpx" }
                ?.map { toFileItem(it) }
                ?.sortedByDescending { it.createdAtMillis }
                ?: emptyList()
        }
    }

    suspend fun createFile(
        fileNameInput: String,
        dateTime: LocalDateTime,
        ensureUnique: Boolean = false,
    ): Result<CreateFileResult> = withContext(Dispatchers.IO) {
        fileMutex.withLock {
            runCatching {
                logsDir.mkdirs()
                val normalized = normalizeGpxFileName(fileNameInput)
                val fileName = if (ensureUnique) uniqueFileName(normalized) else normalized
                val target = resolveSafeFile(logsDir, fileName)
                    ?: error("非法文件名: $fileNameInput")
                if (target.exists()) {
                    return@runCatching CreateFileResult(
                        fileItem = toFileItem(target),
                        pointCount = countTrackPointsLocked(target),
                        alreadyExisted = true,
                    )
                }
                val content = buildInitialGpxContent(fileName, dateTime)
                writeTextAtomic(target, content)
                CreateFileResult(
                    fileItem = toFileItem(target),
                    pointCount = 0,
                    alreadyExisted = false,
                )
            }
        }
    }

    suspend fun appendTrackPoint(
        fileName: String,
        point: GpsTrackPoint,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        fileMutex.withLock {
            runCatching {
                val target = resolveSafeFile(logsDir, fileName)
                    ?: error("非法文件名")
                if (!target.exists() || !target.isFile) {
                    error("文件不存在: $fileName")
                }
                val pointXml = buildTrackPointXml(point)
                val lastTs = readTailTimestampMillis(target)
                val shouldSplitSegment = lastTs != null &&
                    point.timestampMillis > lastTs &&
                    (point.timestampMillis - lastTs) > SEGMENT_GAP_SPLIT_MS
                val payloadXml = if (shouldSplitSegment) {
                    "    </trkseg>\n    <trkseg>\n$pointXml"
                } else {
                    pointXml
                }
                if (!tryAppendAtStandardFooter(target, payloadXml)) {
                    appendByAtomicRewrite(target, payloadXml)
                }
            }
        }
    }

    suspend fun appendWaypoint(
        fileName: String,
        waypoint: GpsWaypoint,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        fileMutex.withLock {
            runCatching {
                val target = resolveSafeFile(logsDir, fileName)
                    ?: error("非法文件名")
                if (!target.exists() || !target.isFile) {
                    error("文件不存在: $fileName")
                }
                val wptXml = buildWaypointXml(waypoint)
                val original = target.readText(StandardCharsets.UTF_8)
                val trkIdx = original.indexOf("<trk")
                val gpxEndIdx = original.lastIndexOf("</gpx>")
                val insertIdx = when {
                    trkIdx >= 0 -> trkIdx
                    gpxEndIdx >= 0 -> gpxEndIdx
                    else -> error("GPX 结构异常")
                }
                val merged = original.substring(0, insertIdx) + wptXml + original.substring(insertIdx)
                writeTextAtomic(target, merged)
            }
        }
    }

    suspend fun countTrackPoints(fileName: String): Int = withContext(Dispatchers.IO) {
        fileMutex.withLock {
            val target = resolveSafeFile(logsDir, fileName) ?: return@withLock 0
            if (!target.exists() || !target.isFile) return@withLock 0
            countTrackPointsLocked(target)
        }
    }

    suspend fun readFileDetail(fileName: String): Result<GpxTrackDetail> = withContext(Dispatchers.IO) {
        fileMutex.withLock {
            runCatching {
                val target = resolveSafeFile(logsDir, fileName)
                    ?: error("非法文件名")
                if (!target.exists() || !target.isFile) {
                    error("文件不存在: $fileName")
                }
                GpxParser.parse(fileName, target.inputStream())
            }
        }
    }

    suspend fun renameFile(
        oldName: String,
        newNameInput: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        fileMutex.withLock {
            runCatching {
                val oldFile = resolveSafeFile(logsDir, oldName)
                    ?: error("原文件名非法")
                if (!oldFile.exists() || !oldFile.isFile) {
                    error("文件不存在: $oldName")
                }
                val newName = normalizeGpxFileName(newNameInput)
                if (newName == oldName) {
                    return@runCatching oldName
                }
                val newFile = resolveSafeFile(logsDir, newName)
                    ?: error("目标文件名非法")
                if (newFile.exists()) {
                    error("目标文件已存在: $newName")
                }
                val moved = runCatching {
                    Files.move(oldFile.toPath(), newFile.toPath())
                    true
                }.getOrElse {
                    oldFile.renameTo(newFile)
                }
                if (!moved) error("重命名失败")
                newName
            }
        }
    }

    suspend fun deleteFile(fileName: String): Result<Unit> = withContext(Dispatchers.IO) {
        fileMutex.withLock {
            runCatching {
                val target = resolveSafeFile(logsDir, fileName)
                    ?: error("非法文件名")
                if (!target.exists()) error("文件不存在: $fileName")
                if (!target.delete()) error("删除失败: $fileName")
            }
        }
    }

    suspend fun exportToStream(
        fileName: String,
        outputStream: OutputStream,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        fileMutex.withLock {
            runCatching {
                val source = resolveSafeFile(logsDir, fileName)
                    ?: error("非法文件名")
                if (!source.exists() || !source.isFile) error("文件不存在: $fileName")
                source.inputStream().use { input ->
                    outputStream.use { output ->
                        input.copyTo(output)
                        output.flush()
                    }
                }
            }
        }
    }

    suspend fun rewriteCleanedTrack(
        fileName: String,
        trackName: String,
        points: List<GpsTrackPoint>,
        waypoints: List<GpsWaypoint>,
    ): Result<Int> = withContext(Dispatchers.IO) {
        fileMutex.withLock {
            runCatching {
                val target = resolveSafeFile(logsDir, fileName) ?: error("非法文件名")
                if (!target.exists() || !target.isFile) error("文件不存在: $fileName")
                val startMillis = points.firstOrNull { it.timestampMillis > 0L }?.timestampMillis
                    ?: System.currentTimeMillis()
                val isoTime = Instant.ofEpochMilli(startMillis).toString()
                val safeName = xmlEscape(trackName.ifBlank { fileName.removeSuffix(".gpx") })
                val content = buildString {
                    append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
                    append("<gpx version=\"1.1\" creator=\"AppGo\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
                    append("  <metadata>\n")
                    append("    <name>").append(safeName).append("</name>\n")
                    append("    <time>").append(isoTime).append("</time>\n")
                    append("  </metadata>\n")
                    waypoints.forEach { append(buildWaypointXml(it)) }
                    append("  <trk>\n")
                    append("    <name>").append(safeName).append("</name>\n")
                    append("    <trkseg>\n")
                    points.forEach { append(buildTrackPointXml(it)) }
                    append(STANDARD_FOOTER)
                }
                writeTextAtomic(target, content)
                points.size
            }
        }
    }

    suspend fun saveTrackAsNewFile(
        desiredName: String,
        trackName: String,
        points: List<GpsTrackPoint>,
        waypoints: List<GpsWaypoint>,
    ): Result<String> = withContext(Dispatchers.IO) {
        fileMutex.withLock {
            runCatching {
                logsDir.mkdirs()
                val baseName = normalizeGpxFileName(desiredName).removeSuffix(".gpx").ifBlank { "merged_track" }
                val candidate = uniqueFileName("$baseName.gpx")
                val target = resolveSafeFile(logsDir, candidate) ?: error("非法文件名")
                val startMillis = points.firstOrNull { it.timestampMillis > 0L }?.timestampMillis
                    ?: System.currentTimeMillis()
                val isoTime = Instant.ofEpochMilli(startMillis).toString()
                val safeName = xmlEscape(trackName.ifBlank { baseName })
                val content = buildString {
                    append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
                    append("<gpx version=\"1.1\" creator=\"AppGo\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
                    append("  <metadata>\n")
                    append("    <name>").append(safeName).append("</name>\n")
                    append("    <time>").append(isoTime).append("</time>\n")
                    append("  </metadata>\n")
                    waypoints.forEach { append(buildWaypointXml(it)) }
                    append("  <trk>\n")
                    append("    <name>").append(safeName).append("</name>\n")
                    append("    <trkseg>\n")
                    points.forEach { append(buildTrackPointXml(it)) }
                    append(STANDARD_FOOTER)
                }
                writeTextAtomic(target, content)
                candidate
            }
        }
    }

    suspend fun resolveShareFile(fileName: String): Result<File> = withContext(Dispatchers.IO) {
        fileMutex.withLock {
            runCatching {
                val source = resolveSafeFile(logsDir, fileName)
                    ?: error("非法文件名")
                if (!source.exists() || !source.isFile) error("文件不存在: $fileName")
                source
            }
        }
    }

    suspend fun exportToInternal(fileName: String): Result<File> = withContext(Dispatchers.IO) {
        fileMutex.withLock {
            runCatching {
                exportsDir.mkdirs()
                val source = resolveSafeFile(logsDir, fileName)
                    ?: error("非法文件名")
                if (!source.exists() || !source.isFile) error("文件不存在: $fileName")
                val target = resolveSafeFile(exportsDir, fileName)
                    ?: error("目标文件名非法")
                source.copyTo(target, overwrite = true)
                target
            }
        }
    }

    suspend fun importFromStream(
        suggestedName: String,
        inputStream: InputStream,
        convertGcj02ToWgs84: Boolean = false,
    ): Result<CreateFileResult> = withContext(Dispatchers.IO) {
        fileMutex.withLock {
            runCatching {
                logsDir.mkdirs()
                val rawBytes = inputStream.use { stream ->
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val read = stream.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > FitTrackParser.MAX_FIT_BYTES) {
                            error("导入文件超过 25 MB 安全上限")
                        }
                        out.write(buf, 0, read)
                    }
                    out.toByteArray()
                }
                val normalized = TrackImportParser.parseToCanonicalGpx(
                    suggestedName = suggestedName,
                    rawBytes = rawBytes,
                    convertGcj02ToWgs84 = convertGcj02ToWgs84,
                ).getOrThrow()
                val targetName = uniqueFileName(normalizeGpxFileName(normalized.baseName))
                val target = resolveSafeFile(logsDir, targetName)
                    ?: error("目标文件名非法")
                writeBytesAtomic(target, normalized.gpxBytes)
                CreateFileResult(
                    fileItem = toFileItem(target),
                    pointCount = countTrackPointsLocked(target),
                    alreadyExisted = false,
                    importFormat = normalized.format,
                    convertedFromGcj02 = normalized.convertedFromGcj02,
                )
            }
        }
    }

    suspend fun importFromPath(
        rawPath: String,
        convertGcj02ToWgs84: Boolean = false,
    ): Result<CreateFileResult> = withContext(Dispatchers.IO) {
        val path = rawPath.trim()
        if (path.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("请输入待导入文件路径"))
        }
        val source = File(path)
        if (!source.exists() || !source.isFile || !source.canRead()) {
            return@withContext Result.failure(
                IllegalArgumentException("路径无效或无读取权限（建议使用“从手机选择导入”）")
            )
        }
        runCatching {
            source.inputStream()
        }.fold(
            onSuccess = { stream -> importFromStream(source.name, stream, convertGcj02ToWgs84) },
            onFailure = { Result.failure(it) },
        )
    }

    private fun readTailTimestampMillis(file: File): Long? {
        val fileLength = file.length()
        if (fileLength <= 0L) return null
        val readSize = minOf(fileLength, 2048L).toInt()
        val buf = ByteArray(readSize)
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                raf.seek(fileLength - readSize)
                raf.readFully(buf)
            }
            val tail = String(buf, StandardCharsets.UTF_8)
            val trkptIdx = tail.lastIndexOf("<trkpt")
            if (trkptIdx < 0) return null
            val timeStart = tail.indexOf("<time>", trkptIdx)
            val timeEnd = if (timeStart >= 0) tail.indexOf("</time>", timeStart + 6) else -1
            if (timeStart < 0 || timeEnd < 0) return null
            Instant.parse(tail.substring(timeStart + 6, timeEnd).trim()).toEpochMilli()
        }.getOrNull()
    }

    private fun tryAppendAtStandardFooter(file: File, pointXml: String): Boolean {
        val footerBytes = STANDARD_FOOTER.toByteArray(StandardCharsets.UTF_8)
        val fileLength = file.length()
        if (fileLength < footerBytes.size) return false

        RandomAccessFile(file, "rw").use { raf ->
            val startPos = fileLength - footerBytes.size
            raf.seek(startPos)
            val tail = ByteArray(footerBytes.size)
            raf.readFully(tail)
            if (!tail.contentEquals(footerBytes)) return false

            raf.seek(startPos)
            val payload = (pointXml + STANDARD_FOOTER).toByteArray(StandardCharsets.UTF_8)
            raf.write(payload)
            raf.fd.sync()
        }
        return true
    }

    private fun appendByAtomicRewrite(file: File, pointXml: String) {
        val original = file.readText(StandardCharsets.UTF_8)
        val idx = original.lastIndexOf(TRKSEG_END)
        if (idx < 0) error("GPX 结构异常：缺少 </trkseg>")
        val merged = original.substring(0, idx) + pointXml + original.substring(idx)
        writeTextAtomic(file, merged)
    }

    private fun writeTextAtomic(target: File, content: String) {
        writeBytesAtomic(target, content.toByteArray(StandardCharsets.UTF_8))
    }

    private fun writeBytesAtomic(target: File, bytes: ByteArray) {
        val tmp = File(target.parentFile, ".${target.name}.${System.nanoTime()}.tmp")
        try {
            tmp.outputStream().use { out ->
                out.write(bytes)
                out.fd.sync()
            }
            try {
                Files.move(
                    tmp.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (_: Exception) {
                Files.move(
                    tmp.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
            }
        } catch (t: Throwable) {
            runCatching { tmp.delete() }
            throw t
        }
    }

    private fun countTrackPointsLocked(file: File): Int {
        var count = 0
        file.bufferedReader(StandardCharsets.UTF_8).useLines { lines ->
            lines.forEach { line ->
                var fromIndex = 0
                while (true) {
                    val found = line.indexOf("<trkpt", fromIndex)
                    if (found < 0) break
                    val afterChar = line.getOrNull(found + 6)
                    if (afterChar == ' ' || afterChar == '\t' || afterChar == '>') {
                        count += 1
                    }
                    fromIndex = found + 6
                }
            }
        }
        return count
    }

    private fun uniqueFileName(candidate: String): String {
        val existing = resolveSafeFile(logsDir, candidate) ?: return candidate
        if (!existing.exists()) return candidate
        val stem = candidate.removeSuffix(".gpx")
        var idx = 1
        while (idx < 10_000) {
            val next = "${stem}_$idx.gpx"
            val nextFile = resolveSafeFile(logsDir, next)
            if (nextFile != null && !nextFile.exists()) return next
            idx += 1
        }
        return "${stem}_${System.currentTimeMillis()}.gpx"
    }

    private fun resolveSafeFile(folder: File, fileName: String): File? {
        if (fileName.isBlank() || fileName.contains('/') || fileName.contains('\\') || fileName.contains("..")) {
            return null
        }
        val canonicalFolder = folder.canonicalFile
        val candidate = File(canonicalFolder, fileName).canonicalFile
        return if (candidate.parentFile == canonicalFolder) candidate else null
    }

    private fun toFileItem(file: File): GpsLogFileItem {
        val attrs = runCatching {
            Files.readAttributes(file.toPath(), BasicFileAttributes::class.java)
        }.getOrNull()
        val firstCoord = runCatching {
            GpxParser.peekFirstCoordinate(file.inputStream())
        }.getOrNull()
        val lastMod = file.lastModified()
        val rawCreated = attrs?.creationTime()?.toMillis() ?: 0L
        // Guard against Android 16 F2FS/statx returning epoch seconds or invalid 1970 values.
        val createdAt = when {
            rawCreated >= 946_684_800_000L -> rawCreated
            lastMod >= 946_684_800_000L -> lastMod
            rawCreated in 946_684_800L..4_102_444_800L -> rawCreated * 1000L
            else -> lastMod
        }
        return GpsLogFileItem(
            name = file.name,
            createdAtMillis = createdAt,
            lastModifiedMillis = if (lastMod >= 946_684_800_000L) lastMod else createdAt,
            sizeBytes = file.length(),
            startLatitude = firstCoord?.first,
            startLongitude = firstCoord?.second,
        )
    }

    data class CreateFileResult(
        val fileItem: GpsLogFileItem,
        val pointCount: Int,
        val alreadyExisted: Boolean,
        val importFormat: TrackImportFormat = TrackImportFormat.GPX,
        val convertedFromGcj02: Boolean = false,
    )

    companion object {
        private const val TRKSEG_END = "</trkseg>"
        private const val STANDARD_FOOTER = "    </trkseg>\n  </trk>\n</gpx>\n"
        private const val SEGMENT_GAP_SPLIT_MS = 5L * 60L * 1000L
        private val DEFAULT_NAME_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")

        fun normalizeGpxFileName(input: String): String {
            val stripped = input
                .trim()
                .removeSuffix(".gpx")
                .removeSuffix(".GPX")
                .trim()
            val sanitized = stripped
                .replace(Regex("[^a-zA-Z0-9_\\-\\u4e00-\\u9fa5 ]"), "_")
                .trim()
                .replace(Regex("\\s+"), "_")
                .trim('_')
            val base = sanitized.ifBlank {
                "gps_${LocalDateTime.now().format(DEFAULT_NAME_FORMATTER)}"
            }
            return "$base.gpx"
        }

        fun buildInitialGpxContent(fileName: String, dateTime: LocalDateTime): String {
            val isoTime = dateTime.atZone(ZoneId.systemDefault()).toInstant().toString()
            val safeName = xmlEscape(fileName.removeSuffix(".gpx"))
            return buildString {
                append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
                append("<gpx version=\"1.1\" creator=\"AppGo\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
                append("  <metadata>\n")
                append("    <name>").append(safeName).append("</name>\n")
                append("    <time>").append(isoTime).append("</time>\n")
                append("  </metadata>\n")
                append("  <trk>\n")
                append("    <name>").append(safeName).append("</name>\n")
                append("    <trkseg>\n")
                append(STANDARD_FOOTER)
            }
        }

        fun buildTrackPointXml(point: GpsTrackPoint): String {
            val lat = String.format(Locale.US, "%.7f", point.latitude)
            val lon = String.format(Locale.US, "%.7f", point.longitude)
            val timeIso = Instant.ofEpochMilli(point.timestampMillis).toString()
            return buildString {
                append("      <trkpt lat=\"").append(lat).append("\" lon=\"").append(lon).append("\">\n")
                point.altitudeMeters?.takeIf { it.isFinite() }?.let { ele ->
                    append("        <ele>").append(String.format(Locale.US, "%.2f", ele)).append("</ele>\n")
                }
                append("        <time>").append(timeIso).append("</time>\n")
                val hasSpeed = point.speedMps != null && point.speedMps.isFinite()
                val hasPressure = point.pressureHpa != null && point.pressureHpa.isFinite()
                val hasHr = point.heartRateBpm != null && point.heartRateBpm in 20..260
                if (hasSpeed || hasPressure || hasHr) {
                    append("        <extensions>")
                    if (hasSpeed) {
                        append("<speed>").append(String.format(Locale.US, "%.2f", point.speedMps)).append("</speed>")
                    }
                    if (hasPressure) {
                        append("<pressure_hpa>").append(String.format(Locale.US, "%.2f", point.pressureHpa)).append("</pressure_hpa>")
                    }
                    if (hasHr) {
                        append("<hr>").append(point.heartRateBpm).append("</hr>")
                    }
                    append("</extensions>\n")
                }
                append("      </trkpt>\n")
            }
        }

        fun buildWaypointXml(waypoint: GpsWaypoint): String {
            val lat = String.format(Locale.US, "%.7f", waypoint.latitude)
            val lon = String.format(Locale.US, "%.7f", waypoint.longitude)
            val timeIso = Instant.ofEpochMilli(waypoint.timestampMillis).toString()
            val safeName = xmlEscape(waypoint.name.ifBlank { waypoint.category.label })
            val safeSym = xmlEscape(waypoint.category.symbol)
            return buildString {
                append("  <wpt lat=\"").append(lat).append("\" lon=\"").append(lon).append("\">\n")
                waypoint.altitudeMeters?.takeIf { it.isFinite() }?.let { ele ->
                    append("    <ele>").append(String.format(Locale.US, "%.2f", ele)).append("</ele>\n")
                }
                append("    <time>").append(timeIso).append("</time>\n")
                append("    <name>").append(safeName).append("</name>\n")
                if (waypoint.note.isNotBlank()) {
                    append("    <desc>").append(xmlEscape(waypoint.note.trim())).append("</desc>\n")
                }
                append("    <sym>").append(safeSym).append("</sym>\n")
                waypoint.photoFileName?.takeIf { it.isNotBlank() }?.let { photo ->
                    val safePhoto = xmlEscape(File(photo).name)
                    append("    <link href=\"waypoint_photos/").append(safePhoto).append("\"/>\n")
                }
                append("  </wpt>\n")
            }
        }

        fun isLikelyValidGpx(content: String): Boolean =
            content.contains("<gpx", ignoreCase = true) && content.contains("</gpx>", ignoreCase = true)

        private fun xmlEscape(value: String): String = value
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }
}

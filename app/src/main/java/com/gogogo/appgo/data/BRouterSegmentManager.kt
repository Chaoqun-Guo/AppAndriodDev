package com.gogogo.appgo.data

import android.content.Context
import com.gogogo.appgo.domain.navigation.BRouterSegmentTile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

data class DownloadedSegment(
    val fileName: String,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
)

/**
 * Manages local BRouter 5°×5° offline routing graph tiles (`.rd5`) under `files/brouter_segments/`.
 * Streams downloads via OkHttp to a temporary `.part` file with cancellation support and atomic rename.
 */
object BRouterSegmentManager {
    private const val DIR_NAME = "brouter_segments"
    private val VALID_NAME_REGEX = Regex("^[EW]\\d{1,3}_[NS]\\d{1,2}\\.rd5$")

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    fun segmentsDir(context: Context): File =
        File(context.applicationContext.filesDir, DIR_NAME).apply { mkdirs() }

    fun isValidSegmentFileName(name: String): Boolean = VALID_NAME_REGEX.matches(name)

    fun listDownloaded(dir: File): List<DownloadedSegment> {
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        return dir.listFiles()
            ?.filter { it.isFile && isValidSegmentFileName(it.name) && it.length() > 0L }
            ?.sortedBy { it.name }
            ?.map { DownloadedSegment(it.name, it.length(), it.lastModified()) }
            ?: emptyList()
    }

    fun listDownloaded(context: Context): List<DownloadedSegment> = listDownloaded(segmentsDir(context))

    fun totalBytes(context: Context): Long = listDownloaded(context).sumOf { it.sizeBytes }

    fun isDownloaded(context: Context, tile: BRouterSegmentTile): Boolean {
        val file = File(segmentsDir(context), tile.fileName)
        return file.isFile && file.length() > 0L
    }

    fun delete(dir: File, fileName: String): Boolean {
        if (!isValidSegmentFileName(fileName)) return false
        val target = File(dir, fileName)
        val part = File(dir, "$fileName.part")
        if (part.exists()) runCatching { part.delete() }
        return if (target.exists()) target.delete() else false
    }

    fun delete(context: Context, fileName: String): Boolean = delete(segmentsDir(context), fileName)

    fun formatSizeMb(bytes: Long): String = "%.1f MB".format(bytes / (1024.0 * 1024.0))

    suspend fun downloadTile(
        context: Context,
        tile: BRouterSegmentTile,
        cancelled: AtomicBoolean,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ): Result<DownloadedSegment> = withContext(Dispatchers.IO) {
        if (!isValidSegmentFileName(tile.fileName)) {
            return@withContext Result.failure(IllegalArgumentException("非法切片文件名: ${tile.fileName}"))
        }
        val dir = segmentsDir(context)
        val finalFile = File(dir, tile.fileName)
        val partFile = File(dir, "${tile.fileName}.part")
        runCatching {
            val req = Request.Builder()
                .url(tile.downloadUrl)
                .header("User-Agent", MapLibreStyleRegistry.TILE_USER_AGENT)
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("下载失败：HTTP ${resp.code}")
                val body = resp.body ?: error("服务端返回空响应")
                val total = body.contentLength()
                var downloaded = 0L
                var lastEmit = 0L
                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { out ->
                        val buf = ByteArray(32 * 1024)
                        while (true) {
                            if (cancelled.get()) {
                                error("已取消下载")
                            }
                            val n = input.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            downloaded += n
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 120L || (total > 0 && downloaded >= total)) {
                                lastEmit = now
                                onProgress(downloaded, total)
                            }
                        }
                        out.flush()
                    }
                }
                if (downloaded <= 0L) error("下载文件为空")
                if (finalFile.exists()) finalFile.delete()
                if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                }
                DownloadedSegment(finalFile.name, finalFile.length(), finalFile.lastModified())
            }
        }.onFailure {
            runCatching { partFile.delete() }
        }
    }
}

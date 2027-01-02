package com.gogogo.appgo.data

import android.content.Context
import androidx.core.content.edit
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.File
import java.io.StringReader
import java.net.URI
import java.net.URLDecoder
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

data class WebDavConfig(
    val serverUrl: String = "",
    val remoteDir: String = DEFAULT_REMOTE_DIR,
    val username: String = "",
    val password: String = "",
) {
    val isConfigured: Boolean
        get() = serverUrl.trim().isNotBlank() && username.trim().isNotBlank() && password.isNotEmpty()

    companion object {
        const val DEFAULT_REMOTE_DIR = "AppGoBackup"
        const val PRESET_JIANGUOYUN = "https://dav.jianguoyun.com/dav/"
    }
}

data class WebDavBackupItem(
    val fileName: String,
    val fullUrl: String,
    val sizeBytes: Long,
    val lastModified: String,
)

/**
 * Pure JVM WebDAV helper functions (URL normalization, path-traversal guard,
 * and XXE-hardened PROPFIND XML parsing) — independently unit-testable.
 */
object WebDavBackupHelper {
    private val BACKUP_PREFIX = "AppGo_backup_"
    private val BACKUP_SUFFIX = ".zip"
    private val STAMP_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.US)

    fun buildBackupFileName(nowMillis: Long = System.currentTimeMillis()): String {
        val stamp = Instant.ofEpochMilli(nowMillis)
            .atZone(ZoneOffset.UTC)
            .format(STAMP_FORMAT)
        return "$BACKUP_PREFIX$stamp$BACKUP_SUFFIX"
    }

    /**
     * Validates and normalizes a WebDAV base folder URL (always ending with `/`).
     * Rejects embedded credentials, query strings, and fragments.
     */
    fun normalizeFolderUrl(rawServerUrl: String, rawRemoteDir: String): Result<String> = runCatching {
        val server = rawServerUrl.trim().trimEnd('/')
        require(server.isNotBlank()) { "Server URL is empty" }
        val lower = server.lowercase(Locale.ROOT)
        require(lower.startsWith("https://") || lower.startsWith("http://")) {
            "Server URL must start with https:// or http://"
        }
        val parsed = URI(server)
        require(!parsed.host.isNullOrBlank()) { "Invalid server host" }
        require(parsed.rawUserInfo.isNullOrBlank()) { "Server URL must not embed credentials" }
        require(parsed.rawQuery.isNullOrBlank()) { "Server URL must not contain query parameters" }
        require(parsed.rawFragment.isNullOrBlank()) { "Server URL must not contain fragments" }

        val dirClean = rawRemoteDir.trim()
            .replace('\\', '/')
            .split('/')
            .map { it.trim() }
            .filter { it.isNotBlank() && it != "." && it != ".." }
            .joinToString("/")

        if (dirClean.isEmpty()) "$server/" else "$server/$dirClean/"
    }

    fun isInsecureRemoteHttp(rawServerUrl: String): Boolean {
        val s = rawServerUrl.trim().lowercase(Locale.ROOT)
        if (!s.startsWith("http://")) return false
        val host = runCatching { URI(s).host?.lowercase(Locale.ROOT).orEmpty() }.getOrDefault("")
        return host != "localhost" && host != "127.0.0.1" && host != "::1"
    }

    fun sanitizeBackupFileName(rawName: String): String? {
        val decoded = runCatching { URLDecoder.decode(rawName, "UTF-8") }.getOrDefault(rawName)
        val trimmed = decoded.trim().replace('\\', '/').trimEnd('/')
        if (trimmed.contains("..")) return null
        val base = trimmed.substringAfterLast('/')
        if (base.isBlank() || base.contains('/')) return null
        if (!base.startsWith(BACKUP_PREFIX) || !base.endsWith(BACKUP_SUFFIX)) return null
        return base
    }

    /**
     * Parses WebDAV PROPFIND XML safely with DOCTYPE & external entities strictly disabled.
     * Filters entries down to valid `AppGo_backup_*.zip` files and sorts newest-first.
     */
    fun parsePropFindXml(xml: String, folderUrl: String): List<WebDavBackupItem> {
        if (xml.isBlank()) return emptyList()
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            isXIncludeAware = false
            isExpandEntityReferences = false
            runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        }
        val doc = runCatching {
            factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
        }.getOrNull() ?: return emptyList()

        val responses = doc.getElementsByTagNameNS("*", "response")
        val items = mutableListOf<WebDavBackupItem>()
        val cleanFolder = if (folderUrl.endsWith("/")) folderUrl else "$folderUrl/"

        for (i in 0 until responses.length) {
            val el = responses.item(i) as? Element ?: continue
            val href = firstChildText(el, "href").orEmpty()
            if (href.isBlank() || href.endsWith("/")) continue
            val fileName = sanitizeBackupFileName(href) ?: continue
            val sizeBytes = firstChildText(el, "getcontentlength")?.trim()?.toLongOrNull() ?: 0L
            val lastMod = firstChildText(el, "getlastmodified")?.trim().orEmpty()
            val fullUrl = "$cleanFolder$fileName"
            items += WebDavBackupItem(
                fileName = fileName,
                fullUrl = fullUrl,
                sizeBytes = sizeBytes.coerceAtLeast(0L),
                lastModified = lastMod,
            )
        }
        return items.distinctBy { it.fileName }.sortedByDescending { it.fileName }
    }

    private fun firstChildText(parent: Element, localName: String): String? {
        val list = parent.getElementsByTagNameNS("*", localName)
        if (list.length == 0) return null
        return list.item(0)?.textContent
    }

    fun formatBytes(bytes: Long): String = when {
        bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        bytes >= 1024L -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
        else -> "$bytes B"
    }
}

/**
 * Hardware-backed Keystore-encrypted local storage for WebDAV credentials.
 * Excluded from Android Auto Backup (`backup_rules.xml` & `data_extraction_rules.xml`)
 * and intentionally excluded from AppGo ZIP backups.
 */
object WebDavConfigStore {
    private const val PREFS_NAME = "appgo_webdav_prefs"
    private const val KEY_URL = "server_url"
    private const val KEY_DIR = "remote_dir"
    private const val KEY_USER = "username"
    private const val KEY_PASS = "password_enc"
    private const val KEY_AUTO_ON_FINISH = "auto_backup_on_finish"
    private const val KEY_WIFI_ONLY = "auto_backup_wifi_only"
    private const val KEY_MAX_RETAINED = "auto_backup_max_retained"
    private const val KEY_PERIODIC_DAYS = "auto_backup_periodic_days"

    fun loadAutoPolicy(context: Context): AutoBackupPolicy {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val rawPeriodic = prefs.getInt(KEY_PERIODIC_DAYS, 0)
        return AutoBackupPolicy(
            autoBackupOnFinish = prefs.getBoolean(KEY_AUTO_ON_FINISH, false),
            wifiOnly = prefs.getBoolean(KEY_WIFI_ONLY, true),
            maxRetainedCount = prefs.getInt(KEY_MAX_RETAINED, AutoBackupPolicy.DEFAULT_MAX_RETAINED)
                .coerceIn(0, 100),
            periodicDays = if (rawPeriodic in AutoBackupPolicy.PERIODIC_PRESETS) rawPeriodic else 0,
        )
    }

    fun saveAutoPolicy(context: Context, policy: AutoBackupPolicy) {
        val safePeriodic = if (policy.periodicDays in AutoBackupPolicy.PERIODIC_PRESETS) policy.periodicDays else 0
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_AUTO_ON_FINISH, policy.autoBackupOnFinish)
            putBoolean(KEY_WIFI_ONLY, policy.wifiOnly)
            putInt(KEY_MAX_RETAINED, policy.maxRetainedCount.coerceIn(0, 100))
            putInt(KEY_PERIODIC_DAYS, safePeriodic)
        }
    }

    fun load(context: Context): WebDavConfig {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val rawPass = prefs.getString(KEY_PASS, "").orEmpty()
        return WebDavConfig(
            serverUrl = prefs.getString(KEY_URL, "").orEmpty(),
            remoteDir = prefs.getString(KEY_DIR, WebDavConfig.DEFAULT_REMOTE_DIR)
                .orEmpty()
                .ifBlank { WebDavConfig.DEFAULT_REMOTE_DIR },
            username = prefs.getString(KEY_USER, "").orEmpty(),
            password = if (rawPass.isNotEmpty()) SecureSecretStore.decrypt(rawPass) else "",
        )
    }

    fun save(context: Context, config: WebDavConfig): Boolean {
        val encrypted = SecureSecretStore.encryptOrNull(config.password)
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putString(KEY_URL, config.serverUrl.trim())
            putString(KEY_DIR, config.remoteDir.trim().ifBlank { WebDavConfig.DEFAULT_REMOTE_DIR })
            putString(KEY_USER, config.username.trim())
            if (encrypted != null) {
                putString(KEY_PASS, encrypted)
            }
        }
        return encrypted != null
    }
}

/**
 * Lightweight, open-source WebDAV client built strictly on OkHttp (Apache-2.0).
 * Compatible with Nextcloud, ownCloud, Jianguoyun, Alist, Koofr, Synology NAS, etc.
 */
object WebDavBackupClient {
    private const val MAX_DOWNLOAD_BYTES = 200L * 1024L * 1024L // 200 MB safety cap
    private val XML_MEDIA = "application/xml; charset=utf-8".toMediaType()
    private val ZIP_MEDIA = "application/zip".toMediaType()
    private const val PROPFIND_BODY = """<?xml version="1.0" encoding="utf-8" ?>
<d:propfind xmlns:d="DAV:">
  <d:prop>
    <d:getcontentlength/>
    <d:getlastmodified/>
  </d:prop>
</d:propfind>"""

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            // Prevent accidental HTTPS -> HTTP redirect downgrade leaking Basic Auth headers
            .followSslRedirects(false)
            .build()
    }

    private fun authHeader(config: WebDavConfig): String =
        Credentials.basic(config.username.trim(), config.password, Charsets.UTF_8)

    private fun userAgent(): String =
        "AppGo/${com.gogogo.appgo.BuildConfig.VERSION_NAME} (Android; WebDAV-Backup)"

    private fun ensureRemoteDir(config: WebDavConfig, folderUrl: String): Result<Unit> = runCatching {
        val serverBase = WebDavBackupHelper.normalizeFolderUrl(config.serverUrl, "").getOrThrow()
        val relPath = folderUrl.removePrefix(serverBase).trim('/')
        if (relPath.isEmpty()) {
            if (!checkFolderExists(config, serverBase)) error("Remote folder unreachable")
            return@runCatching
        }
        // Create nested remote folders step by step so parent 409 conflicts are avoided
        var running = serverBase
        relPath.split('/').filter { it.isNotBlank() }.forEach { seg ->
            running = "$running$seg/"
            val req = Request.Builder()
                .url(running)
                .header("Authorization", authHeader(config))
                .header("User-Agent", userAgent())
                .method("MKCOL", ByteArray(0).toRequestBody(null))
                .build()
            client.newCall(req).execute().use { resp ->
                when (resp.code) {
                    200, 201, 204, 405 -> Unit
                    401 -> error("HTTP 401")
                    403 -> error("HTTP 403")
                    else -> {
                        if (!checkFolderExists(config, running)) {
                            error("HTTP ${resp.code}")
                        }
                    }
                }
            }
        }
    }

    private fun checkFolderExists(config: WebDavConfig, folderUrl: String): Boolean {
        val req = Request.Builder()
            .url(folderUrl)
            .header("Authorization", authHeader(config))
            .header("User-Agent", userAgent())
            .header("Depth", "0")
            .method("PROPFIND", PROPFIND_BODY.toRequestBody(XML_MEDIA))
            .build()
        return runCatching {
            client.newCall(req).execute().use { resp -> resp.code in listOf(200, 207) }
        }.getOrDefault(false)
    }

    fun testConnection(config: WebDavConfig): Result<Int> = runCatching {
        val folderUrl = WebDavBackupHelper.normalizeFolderUrl(config.serverUrl, config.remoteDir).getOrThrow()
        ensureRemoteDir(config, folderUrl).getOrThrow()
        listBackups(config).getOrThrow().size
    }

    fun listBackups(config: WebDavConfig): Result<List<WebDavBackupItem>> = runCatching {
        val folderUrl = WebDavBackupHelper.normalizeFolderUrl(config.serverUrl, config.remoteDir).getOrThrow()
        val req = Request.Builder()
            .url(folderUrl)
            .header("Authorization", authHeader(config))
            .header("User-Agent", userAgent())
            .header("Depth", "1")
            .method("PROPFIND", PROPFIND_BODY.toRequestBody(XML_MEDIA))
            .build()
        client.newCall(req).execute().use { resp ->
            when (resp.code) {
                200, 207 -> {
                    val body = resp.body?.string().orEmpty()
                    WebDavBackupHelper.parsePropFindXml(body, folderUrl)
                }
                404 -> emptyList()
                else -> error("HTTP ${resp.code}")
            }
        }
    }

    fun uploadBackup(config: WebDavConfig, fileName: String, zipFile: File): Result<WebDavBackupItem> = runCatching {
        val safeName = WebDavBackupHelper.sanitizeBackupFileName(fileName)
            ?: error("Invalid backup filename")
        val folderUrl = WebDavBackupHelper.normalizeFolderUrl(config.serverUrl, config.remoteDir).getOrThrow()
        ensureRemoteDir(config, folderUrl).getOrThrow()
        val targetUrl = "$folderUrl$safeName"
        val req = Request.Builder()
            .url(targetUrl)
            .header("Authorization", authHeader(config))
            .header("User-Agent", userAgent())
            .put(zipFile.asRequestBody(ZIP_MEDIA))
            .build()
        client.newCall(req).execute().use { resp ->
            if (resp.code !in 200..299) {
                error("HTTP ${resp.code}")
            }
        }
        WebDavBackupItem(
            fileName = safeName,
            fullUrl = targetUrl,
            sizeBytes = zipFile.length(),
            lastModified = "",
        )
    }

    fun downloadBackup(config: WebDavConfig, item: WebDavBackupItem, targetFile: File): Result<File> = runCatching {
        val safeName = WebDavBackupHelper.sanitizeBackupFileName(item.fileName)
            ?: error("Invalid backup filename")
        val folderUrl = WebDavBackupHelper.normalizeFolderUrl(config.serverUrl, config.remoteDir).getOrThrow()
        val req = Request.Builder()
            .url("$folderUrl$safeName")
            .header("Authorization", authHeader(config))
            .header("User-Agent", userAgent())
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            val body = resp.body ?: error("Empty response")
            targetFile.outputStream().use { out ->
                body.byteStream().use { input ->
                    val buf = ByteArray(8192)
                    var total = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_DOWNLOAD_BYTES) {
                            error("Backup exceeds 200MB safety limit")
                        }
                        out.write(buf, 0, read)
                    }
                }
            }
        }
        targetFile
    }.onFailure {
        runCatching { if (targetFile.exists()) targetFile.delete() }
    }

    fun deleteBackup(config: WebDavConfig, item: WebDavBackupItem): Result<Unit> = runCatching {
        val safeName = WebDavBackupHelper.sanitizeBackupFileName(item.fileName)
            ?: error("Invalid backup filename")
        val folderUrl = WebDavBackupHelper.normalizeFolderUrl(config.serverUrl, config.remoteDir).getOrThrow()
        val req = Request.Builder()
            .url("$folderUrl$safeName")
            .header("Authorization", authHeader(config))
            .header("User-Agent", userAgent())
            .delete()
            .build()
        client.newCall(req).execute().use { resp ->
            if (resp.code !in listOf(200, 204, 404)) {
                error("HTTP ${resp.code}")
            }
        }
    }
}

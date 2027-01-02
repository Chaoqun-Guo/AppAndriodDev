package com.gogogo.appgo.data

/**
 * Settings controlling automatic post-recording cloud backup and remote version retention.
 * Stored inside `appgo_webdav_prefs` (excluded from backups/cloud sync).
 */
data class AutoBackupPolicy(
    val autoBackupOnFinish: Boolean = false,
    val wifiOnly: Boolean = true,
    /** Maximum remote backup archives to retain (`0` = unlimited). */
    val maxRetainedCount: Int = DEFAULT_MAX_RETAINED,
) {
    companion object {
        const val DEFAULT_MAX_RETAINED = 5
        val RETAINED_PRESETS = listOf(3, 5, 10, 0)
    }
}

object BackupRetentionPolicy {
    /**
     * Returns expired backups that should be deleted after a successful upload,
     * keeping the newest [maxRetainedCount] archives (sorted newest-first by UTC filename).
     * When [maxRetainedCount] <= 0, nothing is ever deleted.
     */
    fun selectExpired(
        items: List<WebDavBackupItem>,
        maxRetainedCount: Int,
    ): List<WebDavBackupItem> {
        if (maxRetainedCount <= 0 || items.size <= maxRetainedCount) return emptyList()
        return items
            .distinctBy { it.fileName }
            .sortedByDescending { it.fileName }
            .drop(maxRetainedCount)
    }
}

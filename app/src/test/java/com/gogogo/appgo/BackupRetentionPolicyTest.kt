package com.gogogo.appgo

import com.gogogo.appgo.data.BackupRetentionPolicy
import com.gogogo.appgo.data.WebDavBackupItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupRetentionPolicyTest {

    private fun item(stamp: String) = WebDavBackupItem(
        fileName = "AppGo_backup_$stamp.zip",
        fullUrl = "https://dav.example.com/AppGoBackup/AppGo_backup_$stamp.zip",
        sizeBytes = 1024L,
        lastModified = "",
    )

    @Test
    fun selectExpired_prunesOnlyOldestBeyondLimit() {
        val list = listOf(
            item("20270101_080000"),
            item("20270103_080000"),
            item("20270102_080000"),
            item("20270105_080000"),
            item("20270104_080000"),
        )
        val expired = BackupRetentionPolicy.selectExpired(list, maxRetainedCount = 3)
        assertEquals(
            listOf("AppGo_backup_20270102_080000.zip", "AppGo_backup_20270101_080000.zip"),
            expired.map { it.fileName },
        )
        assertTrue(BackupRetentionPolicy.selectExpired(list, maxRetainedCount = 0).isEmpty())
        assertTrue(BackupRetentionPolicy.selectExpired(list, maxRetainedCount = 10).isEmpty())
        assertTrue(BackupRetentionPolicy.selectExpired(emptyList(), maxRetainedCount = 3).isEmpty())
    }
}

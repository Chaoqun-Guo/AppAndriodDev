package com.gogogo.appgo

import com.gogogo.appgo.data.CrashLogStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class CrashLogStoreTest {

    @Test
    fun recordsLogsWithRingBufferEvictionAndClear() {
        val dir = Files.createTempDirectory("appgo_crash_test").toFile()
        try {
            for (i in 1..7) {
                CrashLogStore.record(dir, "main", IllegalStateException("boom-$i"), nowMillis = 1_700_000_000_000L + i * 1000L)
            }
            val logs = CrashLogStore.listLogs(dir)
            assertEquals(5, logs.size)

            val latest = CrashLogStore.readLatest(dir)
            assertNotNull(latest)
            assertTrue(latest!!.contains("boom-7"))
            assertTrue(latest.contains("IllegalStateException"))

            CrashLogStore.clearAll(dir)
            assertTrue(CrashLogStore.listLogs(dir).isEmpty())
            assertNull(CrashLogStore.readLatest(dir))
        } finally {
            dir.deleteRecursively()
        }
    }
}

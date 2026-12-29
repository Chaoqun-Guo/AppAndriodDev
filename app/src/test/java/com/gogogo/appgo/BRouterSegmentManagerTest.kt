package com.gogogo.appgo

import com.gogogo.appgo.data.BRouterSegmentManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class BRouterSegmentManagerTest {

    @Test
    fun isValidSegmentFileName_blocksTraversalAndAcceptsValidNames() {
        assertTrue(BRouterSegmentManager.isValidSegmentFileName("E115_N35.rd5"))
        assertTrue(BRouterSegmentManager.isValidSegmentFileName("W75_S35.rd5"))
        assertFalse(BRouterSegmentManager.isValidSegmentFileName("../E115_N35.rd5"))
        assertFalse(BRouterSegmentManager.isValidSegmentFileName("E115_N35.rd5.part"))
        assertFalse(BRouterSegmentManager.isValidSegmentFileName("random.bin"))
    }

    @Test
    fun listAndDelete_operatesOnlyOnValidSegmentFiles() {
        val tmp = createTempDirectory("rd5test").toFile()
        try {
            File(tmp, "E115_N35.rd5").writeBytes(ByteArray(1024))
            File(tmp, "E110_N35.rd5.part").writeBytes(ByteArray(256))
            File(tmp, "notes.txt").writeText("ignore")

            val list = BRouterSegmentManager.listDownloaded(tmp)
            assertEquals(1, list.size)
            assertEquals("E115_N35.rd5", list[0].fileName)
            assertEquals(1024L, list[0].sizeBytes)

            assertFalse(BRouterSegmentManager.delete(tmp, "../evil.rd5"))
            assertTrue(BRouterSegmentManager.delete(tmp, "E115_N35.rd5"))
            assertTrue(BRouterSegmentManager.listDownloaded(tmp).isEmpty())
        } finally {
            tmp.deleteRecursively()
        }
    }
}

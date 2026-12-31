package com.gogogo.appgo

import com.gogogo.appgo.data.WebDavBackupHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebDavBackupTest {

    @Test
    fun normalizeFolderUrl_handlesTrailingSlashesAndTraversal() {
        val url = WebDavBackupHelper.normalizeFolderUrl(
            rawServerUrl = "https://dav.example.com/dav///",
            rawRemoteDir = "/AppGoBackup/../SafeDir/",
        ).getOrThrow()
        assertEquals("https://dav.example.com/dav/AppGoBackup/SafeDir/", url)

        val emptyDir = WebDavBackupHelper.normalizeFolderUrl("https://dav.example.com/dav", "").getOrThrow()
        assertEquals("https://dav.example.com/dav/", emptyDir)

        assertTrue(WebDavBackupHelper.normalizeFolderUrl("", "AppGoBackup").isFailure)
        assertTrue(WebDavBackupHelper.normalizeFolderUrl("ftp://dav.example.com", "AppGoBackup").isFailure)
        assertTrue(WebDavBackupHelper.normalizeFolderUrl("https://user:pass@dav.example.com/dav", "AppGoBackup").isFailure)
        assertTrue(WebDavBackupHelper.normalizeFolderUrl("https://dav.example.com/dav?token=1", "AppGoBackup").isFailure)
        assertTrue(WebDavBackupHelper.normalizeFolderUrl("https://dav.example.com/dav#frag", "AppGoBackup").isFailure)
    }

    @Test
    fun buildBackupFileName_usesUtcTimestampFormat() {
        assertEquals("AppGo_backup_20261231_000000.zip", WebDavBackupHelper.buildBackupFileName(1798675200000L))
    }

    @Test
    fun isInsecureRemoteHttp_allowsLocalhostAndFlagsRemoteHttp() {
        assertFalse(WebDavBackupHelper.isInsecureRemoteHttp("https://dav.jianguoyun.com/dav/"))
        assertFalse(WebDavBackupHelper.isInsecureRemoteHttp("http://localhost:8080/dav"))
        assertFalse(WebDavBackupHelper.isInsecureRemoteHttp("http://127.0.0.1:8080/dav"))
        assertTrue(WebDavBackupHelper.isInsecureRemoteHttp("http://nas.example.com:5005/webdav"))
    }

    @Test
    fun sanitizeBackupFileName_blocksTraversalAndNonBackupFiles() {
        assertEquals(
            "AppGo_backup_20261231_213000.zip",
            WebDavBackupHelper.sanitizeBackupFileName("/dav/AppGoBackup/AppGo_backup_20261231_213000.zip"),
        )
        assertNull(WebDavBackupHelper.sanitizeBackupFileName("../AppGo_backup_20261231_213000.zip"))
        assertNull(WebDavBackupHelper.sanitizeBackupFileName("notes.txt"))
        assertNull(WebDavBackupHelper.sanitizeBackupFileName("/dav/AppGoBackup/"))
    }

    @Test
    fun parsePropFindXml_parsesNamespacedResponsesAndSortsNewestFirst() {
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <d:multistatus xmlns:d="DAV:">
              <d:response>
                <d:href>/dav/AppGoBackup/</d:href>
                <d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat>
              </d:response>
              <d:response>
                <d:href>/dav/AppGoBackup/AppGo_backup_20261201_080000.zip</d:href>
                <d:propstat><d:prop>
                  <d:getcontentlength>102400</d:getcontentlength>
                  <d:getlastmodified>Tue, 01 Dec 2026 08:00:00 GMT</d:getlastmodified>
                </d:prop></d:propstat>
              </d:response>
              <d:response>
                <d:href>/dav/AppGoBackup/AppGo_backup_20261231_213000.zip</d:href>
                <d:propstat><d:prop>
                  <d:getcontentlength>2048000</d:getcontentlength>
                  <d:getlastmodified>Thu, 31 Dec 2026 21:30:00 GMT</d:getlastmodified>
                </d:prop></d:propstat>
              </d:response>
              <d:response>
                <d:href>/dav/AppGoBackup/unrelated.zip</d:href>
                <d:propstat><d:prop><d:getcontentlength>555</d:getcontentlength></d:prop></d:propstat>
              </d:response>
            </d:multistatus>
        """.trimIndent()

        val items = WebDavBackupHelper.parsePropFindXml(xml, "https://dav.example.com/dav/AppGoBackup/")
        assertEquals(2, items.size)
        assertEquals("AppGo_backup_20261231_213000.zip", items[0].fileName)
        assertEquals(2048000L, items[0].sizeBytes)
        assertEquals("AppGo_backup_20261201_080000.zip", items[1].fileName)
    }

    @Test
    fun parsePropFindXml_rejectsXxeDoctypePayload() {
        val evil = """
            <?xml version="1.0"?>
            <!DOCTYPE foo [ <!ENTITY xxe SYSTEM "file:///etc/passwd"> ]>
            <d:multistatus xmlns:d="DAV:">
              <d:response><d:href>/dav/AppGoBackup/AppGo_backup_20261231_213000.zip</d:href></d:response>
            </d:multistatus>
        """.trimIndent()
        val items = WebDavBackupHelper.parsePropFindXml(evil, "https://dav.example.com/dav/AppGoBackup/")
        assertTrue(items.isEmpty())
    }
}

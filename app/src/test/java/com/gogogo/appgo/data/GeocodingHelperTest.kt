package com.gogogo.appgo.data

import org.junit.Assert.assertEquals
import org.junit.Test

class GeocodingHelperTest {

    @Test
    fun deduplicatesTrimsAndDropsBlankAddressParts() {
        val line = GeocodingHelper.formatAddressLine(
            listOf("中国", " 北京市 ", "北京市", null, "", "海淀区", "海淀区", "火器营路"),
        )
        assertEquals("中国 北京市 海淀区 火器营路", line)
    }

    @Test
    fun returnsEmptyWhenAllPartsMissing() {
        assertEquals("", GeocodingHelper.formatAddressLine(listOf(null, "", "   ")))
    }
}

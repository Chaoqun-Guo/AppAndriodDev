package com.gogogo.appgo

import com.gogogo.appgo.domain.navigation.GpxNamePreset
import com.gogogo.appgo.domain.navigation.GpxNameTemplate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class GpxNamePresetTest {

    private val sampleTime = LocalDateTime.of(2026, 12, 25, 13, 54, 0)

    @Test
    fun buildsDateAndDateTimePresets() {
        assertEquals(
            "20261225_徒步",
            GpxNamePreset.build(GpxNameTemplate.DATE, sampleTime, "", "徒步"),
        )
        assertEquals(
            "20261225_1354_越野",
            GpxNamePreset.build(GpxNameTemplate.DATE_TIME, sampleTime, "", "越野"),
        )
    }

    @Test
    fun parsesChineseAndInternationalAddresses() {
        assertEquals(
            "中国_北京_徒步",
            GpxNamePreset.build(GpxNameTemplate.LOCATION, sampleTime, "中国北京市海淀区香山路", "徒步"),
        )
        assertEquals(
            "20261225_深圳_骑行",
            GpxNamePreset.build(GpxNameTemplate.DATE_LOCATION, sampleTime, "中国广东省深圳市南山区", "骑行"),
        )
        assertEquals(
            "Switzerland_Zermatt_攀登",
            GpxNamePreset.build(GpxNameTemplate.LOCATION, sampleTime, "Zermatt, Valais, Switzerland", "攀登"),
        )
    }

    @Test
    fun fallsBackGracefullyWhenAddressMissing() {
        val result = GpxNamePreset.build(
            GpxNameTemplate.LOCATION,
            sampleTime,
            "经纬度 39.90000, 116.40000",
            "徒步",
            fallbackLat = 39.90,
            fallbackLon = 116.40,
        )
        assertTrue("Expected coordinate fallback, got $result", result.contains("39p90") && result.endsWith("_徒步"))
    }
}

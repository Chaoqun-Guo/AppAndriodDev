package com.gogogo.appgo

import com.gogogo.appgo.domain.navigation.GpxNamePreset
import com.gogogo.appgo.domain.navigation.GpxNameTemplate
import com.gogogo.appgo.domain.navigation.GpxNameToken
import com.gogogo.appgo.domain.navigation.GpxNameTokenType
import com.gogogo.appgo.domain.navigation.SavedGpxPreset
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

    @Test
    fun buildFromTokens_composesCustomOrderWithAltitudeAndLiteral() {
        val tokens = listOf(
            GpxNameToken(GpxNameTokenType.DATE),
            GpxNameToken(GpxNameTokenType.TIME),
            GpxNameToken(GpxNameTokenType.CUSTOM, "西山大环线"),
            GpxNameToken(GpxNameTokenType.LOCATION),
            GpxNameToken(GpxNameTokenType.ALTITUDE),
            GpxNameToken(GpxNameTokenType.ACTIVITY),
        )
        val built = GpxNamePreset.buildFromTokens(
            tokens = tokens,
            dateTime = sampleTime,
            addressText = "中国北京市海淀区",
            activityTag = "越野",
            altitudeMeters = 456.7,
        )
        assertEquals("20261225_1354_西山大环线_北京_457m_越野", built)
    }

    @Test
    fun encodeDecodePresets_roundTripsCustomPresets() {
        val list = listOf(
            SavedGpxPreset(
                name = "周末拉练",
                tokens = listOf(
                    GpxNameToken(GpxNameTokenType.DATE),
                    GpxNameToken(GpxNameTokenType.CUSTOM, "香山线"),
                    GpxNameToken(GpxNameTokenType.ACTIVITY),
                ),
            ),
        )
        val encoded = GpxNamePreset.encodePresets(list)
        val decoded = GpxNamePreset.decodePresets(encoded)
        assertEquals(1, decoded.size)
        assertEquals("周末拉练", decoded[0].name)
        assertEquals(3, decoded[0].tokens.size)
        assertEquals("香山线", decoded[0].tokens[1].customText)
    }
}

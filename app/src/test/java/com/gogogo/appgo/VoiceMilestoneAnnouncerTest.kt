package com.gogogo.appgo

import com.gogogo.appgo.service.VoiceMilestoneAnnouncer
import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceMilestoneAnnouncerTest {

    @Test
    fun formatsMinutesSecondsAndGain() {
        val text = VoiceMilestoneAnnouncer.formatMilestoneText(
            kilometer = 3,
            elapsedSeconds = 1850L,
            elevationGainMeters = 142.4,
        )
        assertEquals("已完成第3公里，用时30分50秒，累计爬升142米。", text)
    }

    @Test
    fun formatsHoursWithoutGain() {
        val text = VoiceMilestoneAnnouncer.formatMilestoneText(
            kilometer = 10,
            elapsedSeconds = 3720L,
            elevationGainMeters = 0.0,
        )
        assertEquals("已完成第10公里，用时1小时2分。", text)
    }

    @Test
    fun formatsEnglishMilestoneWithGain() {
        val text = VoiceMilestoneAnnouncer.formatMilestoneText(
            kilometer = 5,
            elapsedSeconds = 1925L,
            elevationGainMeters = 210.2,
            isZh = false,
        )
        assertEquals("Kilometer 5 completed in 32 minutes 5 seconds, total climb 210 meters.", text)
    }
}

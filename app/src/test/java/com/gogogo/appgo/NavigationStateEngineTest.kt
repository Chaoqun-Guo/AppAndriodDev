package com.gogogo.appgo

import com.gogogo.appgo.domain.navigation.NavSessionStatus
import com.gogogo.appgo.domain.navigation.NavigationStateEngine
import com.gogogo.appgo.model.GpsTrackPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationStateEngineTest {

    private fun rightTurnRoute() = listOf(
        GpsTrackPoint(39.9500, 116.3000, 50.0, 1000L, 1.2),
        GpsTrackPoint(39.9505, 116.3000, 52.0, 2000L, 1.2),
        GpsTrackPoint(39.9510, 116.3000, 54.0, 3000L, 1.2),
        GpsTrackPoint(39.9510, 116.3008, 56.0, 4000L, 1.2),
        GpsTrackPoint(39.9510, 116.3016, 58.0, 5000L, 1.2),
    )

    @Test
    fun update_handlesOffRouteHysteresisRejoinAndRecovery() {
        val engine = NavigationStateEngine()
        engine.start("测试路线", rightTurnRoute())

        // On route
        val on1 = engine.update(39.9502, 116.3000, thresholdMeters = 30.0, nowMillis = 1000L)
        assertEquals(NavSessionStatus.FOLLOWING, on1.status)

        // Single stray point > 30m does NOT flip status immediately (hysteresis)
        val off1 = engine.update(39.9502, 116.3008, thresholdMeters = 30.0, nowMillis = 2000L)
        assertEquals(NavSessionStatus.FOLLOWING, off1.status)

        // Second consecutive point > 30m flips to OFF_ROUTE and provides rejoinPoint + voice prompt
        val off2 = engine.update(39.9502, 116.3008, thresholdMeters = 30.0, nowMillis = 3000L)
        assertEquals(NavSessionStatus.OFF_ROUTE, off2.status)
        assertNotNull(off2.rejoinPoint)
        assertTrue(off2.voicePromptToSpeak?.contains("偏离") == true)

        // Back inside threshold * 0.7 (2 consecutive hits) recovers FOLLOWING
        engine.update(39.9504, 116.3000, thresholdMeters = 30.0, nowMillis = 4000L)
        val back = engine.update(39.95045, 116.3000, thresholdMeters = 30.0, nowMillis = 5000L)
        assertEquals(NavSessionStatus.FOLLOWING, back.status)
        assertEquals("已回到航线", back.voicePromptToSpeak)
    }

    @Test
    fun update_throttlesTurnPromptsAndAnnouncesArrivalOnce() {
        val engine = NavigationStateEngine()
        engine.start("右转测试", rightTurnRoute())

        // ~60m before corner at (39.9510, 116.3000) -> 80m preview fires once
        val p1 = engine.update(39.95045, 116.3000, nowMillis = 1000L)
        assertTrue(p1.voicePromptToSpeak?.contains("右转") == true)
        val p1Repeat = engine.update(39.95050, 116.3000, nowMillis = 2000L)
        assertNull(p1Repeat.voicePromptToSpeak)

        // ~15m before corner -> 25m imminent prompt fires once
        val p2 = engine.update(39.95088, 116.3000, nowMillis = 3000L)
        assertTrue(p2.voicePromptToSpeak?.contains("右转") == true)

        // At destination -> ARRIVED once
        engine.update(39.9510, 116.3012, nowMillis = 4000L)
        val arr1 = engine.update(39.9510, 116.30155, nowMillis = 5000L)
        assertEquals(NavSessionStatus.ARRIVED, arr1.status)
        assertEquals("已到达目的地", arr1.voicePromptToSpeak)
        val arr2 = engine.update(39.9510, 116.30158, nowMillis = 6000L)
        assertNull(arr2.voicePromptToSpeak)
    }

    @Test
    fun computeAdaptiveZoom_scalesByTurnDistanceAndMode() {
        assertEquals(17.0, NavigationStateEngine.computeAdaptiveZoom(50.0, 12.0, isDriving = true), 1e-6)
        assertEquals(16.0, NavigationStateEngine.computeAdaptiveZoom(180.0, 12.0, isDriving = true), 1e-6)
        assertEquals(15.5, NavigationStateEngine.computeAdaptiveZoom(600.0, 1.2), 1e-6)
        assertEquals(14.6, NavigationStateEngine.computeAdaptiveZoom(600.0, 5.5, isCycling = true), 1e-6)
        assertEquals(13.6, NavigationStateEngine.computeAdaptiveZoom(900.0, 12.0, isDriving = true), 1e-6)
        assertEquals(12.8, NavigationStateEngine.computeAdaptiveZoom(2000.0, 25.0, isDriving = true), 1e-6)
    }

    @Test
    fun modeAwareEta_differentiatesHikeBikeDriveAndExposesFollowingManeuver() {
        val hikeEta = com.gogogo.appgo.domain.navigation.RouteProgressCalculator.estimateRemainingSeconds(
            remainingDistanceMeters = 1000.0,
            remainingElevationGainMeters = 10.0,
            travelMode = com.gogogo.appgo.domain.navigation.NavTravelMode.HIKE,
        )!!
        val bikeEta = com.gogogo.appgo.domain.navigation.RouteProgressCalculator.estimateRemainingSeconds(
            remainingDistanceMeters = 1000.0,
            remainingElevationGainMeters = 10.0,
            travelMode = com.gogogo.appgo.domain.navigation.NavTravelMode.BIKE,
        )!!
        val driveEta = com.gogogo.appgo.domain.navigation.RouteProgressCalculator.estimateRemainingSeconds(
            remainingDistanceMeters = 1000.0,
            remainingElevationGainMeters = 10.0,
            travelMode = com.gogogo.appgo.domain.navigation.NavTravelMode.DRIVE,
        )!!
        assertTrue("Expected hike > bike > drive ETA: $hikeEta / $bikeEta / $driveEta", hikeEta > bikeEta && bikeEta > driveEta)

        val engine = NavigationStateEngine()
        engine.start("预览测试", rightTurnRoute(), travelMode = com.gogogo.appgo.domain.navigation.NavTravelMode.BIKE)
        val snap = engine.update(39.9502, 116.3000, nowMillis = 1000L)
        assertNotNull(snap.nextManeuver)
        assertNotNull(snap.followingManeuver)
        assertTrue((snap.distanceToFollowingManeuverMeters ?: 0.0) > 0.0)
    }
}

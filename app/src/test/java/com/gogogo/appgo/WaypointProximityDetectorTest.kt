package com.gogogo.appgo

import com.gogogo.appgo.domain.navigation.WaypointProximityDetector
import com.gogogo.appgo.model.GpsWaypoint
import com.gogogo.appgo.model.WaypointCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WaypointProximityDetectorTest {

    @Test
    fun check_alertsOnceOnEnterAndResetsAfterLeavingDoubleRadius() {
        val water = GpsWaypoint(
            name = "山泉水",
            category = WaypointCategory.WATER,
            note = "",
            latitude = 39.9000,
            longitude = 116.3000,
            altitudeMeters = 200.0,
            timestampMillis = 1L,
        )

        // Far away (~300m)
        val r0 = WaypointProximityDetector.check(39.9027, 116.3000, listOf(water), emptySet(), 80.0)
        assertTrue(r0.newlyEntered.isEmpty())

        // Enter within ~45m -> triggers alert
        val r1 = WaypointProximityDetector.check(39.9004, 116.3000, listOf(water), r0.updatedAlertedKeys, 80.0)
        assertEquals(1, r1.newlyEntered.size)
        assertEquals("山泉水", r1.newlyEntered[0].waypoint.name)

        // Still inside (~30m) -> does not re-alert
        val r2 = WaypointProximityDetector.check(39.90025, 116.3000, listOf(water), r1.updatedAlertedKeys, 80.0)
        assertTrue(r2.newlyEntered.isEmpty())
        assertEquals(1, r2.updatedAlertedKeys.size)

        // Leave to ~110m (between radius and 2x radius) -> hysteresis keeps alerted
        val r3 = WaypointProximityDetector.check(39.9010, 116.3000, listOf(water), r2.updatedAlertedKeys, 80.0)
        assertTrue(r3.newlyEntered.isEmpty())
        assertEquals(1, r3.updatedAlertedKeys.size)

        // Leave past 2x radius (~220m) -> resets so returning later alerts again
        val r4 = WaypointProximityDetector.check(39.9020, 116.3000, listOf(water), r3.updatedAlertedKeys, 80.0)
        assertTrue(r4.newlyEntered.isEmpty())
        assertTrue(r4.updatedAlertedKeys.isEmpty())
    }
}

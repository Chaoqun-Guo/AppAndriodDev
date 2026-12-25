package com.gogogo.appgo

import com.gogogo.appgo.ui.AppViewModel
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BarometerCalibrationTest {

    @Test
    fun rejectsNetworkProviderZeroAltitude() {
        assertFalse(
            AppViewModel.shouldTrustGpsAltitude(
                provider = "network",
                hasAltitude = true,
                altitudeMeters = 0.0,
                hasAccuracy = true,
                accuracyMeters = 20f,
                hasVerticalAccuracy = false,
                verticalAccuracyMeters = 0f,
            )
        )
    }

    @Test
    fun acceptsAccurateGpsProviderAltitudeAndRejectsCoarse() {
        assertTrue(
            AppViewModel.shouldTrustGpsAltitude(
                provider = "gps",
                hasAltitude = true,
                altitudeMeters = 58.2,
                hasAccuracy = true,
                accuracyMeters = 12f,
                hasVerticalAccuracy = true,
                verticalAccuracyMeters = 8f,
            )
        )
        assertFalse(
            AppViewModel.shouldTrustGpsAltitude(
                provider = "gps",
                hasAltitude = true,
                altitudeMeters = 58.2,
                hasAccuracy = true,
                accuracyMeters = 80f,
                hasVerticalAccuracy = true,
                verticalAccuracyMeters = 8f,
            )
        )
        assertFalse(
            AppViewModel.shouldTrustGpsAltitude(
                provider = "gps",
                hasAltitude = true,
                altitudeMeters = 58.2,
                hasAccuracy = true,
                accuracyMeters = 15f,
                hasVerticalAccuracy = true,
                verticalAccuracyMeters = 45f,
            )
        )
    }
}

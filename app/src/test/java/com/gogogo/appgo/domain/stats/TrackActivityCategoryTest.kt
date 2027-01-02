package com.gogogo.appgo.domain.stats

import org.junit.Assert.assertEquals
import org.junit.Test

class TrackActivityCategoryTest {

    @Test
    fun keywordClassificationTakesPriority() {
        assertEquals(TrackActivityCategory.HIKE, TrackActivityClassifier.classify("20261231_1647_徒步.gpx", 1000.0, 600L))
        assertEquals(TrackActivityCategory.BIKE, TrackActivityClassifier.classify("morning_bike_ride.gpx", 500.0, 600L))
        assertEquals(TrackActivityCategory.RUN, TrackActivityClassifier.classify("trail_run_5k.gpx", 5000.0, 3000L))
        assertEquals(TrackActivityCategory.DRIVE, TrackActivityClassifier.classify("周末自驾_G109.gpx", 2000.0, 600L))
    }

    @Test
    fun speedHeuristicFallbackWhenUnlabeled() {
        assertEquals(TrackActivityCategory.HIKE, TrackActivityClassifier.classify("track_01.gpx", 4000.0, 3600L)) // 4 km/h
        assertEquals(TrackActivityCategory.RUN, TrackActivityClassifier.classify("track_02.gpx", 9000.0, 3600L)) // 9 km/h
        assertEquals(TrackActivityCategory.BIKE, TrackActivityClassifier.classify("track_03.gpx", 18000.0, 3600L)) // 18 km/h
        assertEquals(TrackActivityCategory.DRIVE, TrackActivityClassifier.classify("track_04.gpx", 45000.0, 3600L)) // 45 km/h
        assertEquals(TrackActivityCategory.OTHER, TrackActivityClassifier.classify("tiny.gpx", 10.0, 10L))
    }
}

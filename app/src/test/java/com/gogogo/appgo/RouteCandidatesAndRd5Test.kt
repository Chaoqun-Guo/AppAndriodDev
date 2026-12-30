package com.gogogo.appgo

import com.gogogo.appgo.data.BRouterClient
import com.gogogo.appgo.data.BRouterProfile
import com.gogogo.appgo.domain.navigation.BRouterSegmentTileHelper
import com.gogogo.appgo.domain.navigation.RouteDetourAnalyzer
import com.gogogo.appgo.model.GpsTrackPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteCandidatesAndRd5Test {

    @Test
    fun buildRequestUrl_includesAlternativeIndex() {
        val url = BRouterClient.buildRequestUrl(
            waypoints = listOf(39.95 to 116.30, 39.96 to 116.31),
            profile = BRouterProfile.FASTBIKE,
            alternativeIdx = 2,
        )
        assertTrue(url.contains("profile=fastbike"))
        assertTrue(url.contains("alternativeidx=2"))
    }

    @Test
    fun deduplicatePaths_removesIdenticalAndKeepsDistinct() {
        val pA = listOf(
            GpsTrackPoint(39.9500, 116.3000, 50.0, 0L, null),
            GpsTrackPoint(39.9550, 116.3000, 55.0, 0L, null),
            GpsTrackPoint(39.9600, 116.3000, 60.0, 0L, null),
        )
        val pADup = listOf(
            GpsTrackPoint(39.9500, 116.3000, 50.0, 0L, null),
            GpsTrackPoint(39.95502, 116.30002, 55.0, 0L, null),
            GpsTrackPoint(39.9600, 116.3000, 60.0, 0L, null),
        )
        val pAlt = listOf(
            GpsTrackPoint(39.9500, 116.3000, 50.0, 0L, null),
            GpsTrackPoint(39.9550, 116.3060, 62.0, 0L, null),
            GpsTrackPoint(39.9600, 116.3000, 60.0, 0L, null),
        )
        val unique = BRouterClient.deduplicatePaths(listOf(pA, pADup, pAlt))
        assertEquals(2, unique.size)
    }

    @Test
    fun segmentTileHelper_mapsCoordinatesAndBoundsCorrectly() {
        val bj = BRouterSegmentTileHelper.tileForCoordinate(39.95, 116.30)
        assertEquals("E115_N35.rd5", bj.fileName)
        assertTrue(bj.downloadUrl.endsWith("/E115_N35.rd5"))

        val sw = BRouterSegmentTileHelper.tileForCoordinate(-33.86, -70.66)
        assertEquals("W75_S35.rd5", sw.fileName)

        val grid = BRouterSegmentTileHelper.tilesForBounds(39.0, 114.0, 41.0, 116.0)
        assertEquals(4, grid.size)
        assertEquals(
            setOf("E110_N35.rd5", "E115_N35.rd5", "E110_N40.rd5", "E115_N40.rd5"),
            grid.map { it.fileName }.toSet(),
        )
    }

    @Test
    fun detourAnalyzer_flagsSevereDisconnectedFootwayDetour() {
        val waypoints = listOf(39.956957 to 116.299397, 39.949586 to 116.297272)
        val hike = RouteDetourAnalyzer.analyze(waypoints, routeDistanceMeters = 8031.0)
        assertTrue(hike != null && hike.isSevereDetour)
        assertTrue(hike!!.ratio in 9.3..9.8)

        val car = RouteDetourAnalyzer.analyze(waypoints, routeDistanceMeters = 1002.0)
        assertTrue(car != null && !car.isSevereDetour)
        assertTrue(car!!.ratio in 1.1..1.3)
    }

    @Test
    fun detourAnalyzer_skipsShortRoutesAndIdenticalEndpoints() {
        val shortWpts = listOf(39.9500 to 116.3000, 39.9527 to 116.3000) // ~300m
        val shortDetour = RouteDetourAnalyzer.analyze(shortWpts, routeDistanceMeters = 1100.0)
        assertTrue(shortDetour != null && !shortDetour.isSevereDetour)

        val same = listOf(39.9500 to 116.3000, 39.9500 to 116.3000)
        assertEquals(null, RouteDetourAnalyzer.analyze(same, routeDistanceMeters = 3000.0))
    }

    @Test
    fun detourAnalyzer_sumsMultiStopLoopChain() {
        val loop = listOf(
            39.9500 to 116.3000,
            39.9600 to 116.3000, // ~1.11km
            39.9500 to 116.3000, // ~1.11km back -> ~2.22km total
        )
        val res = RouteDetourAnalyzer.analyze(loop, routeDistanceMeters = 2800.0)
        assertTrue(res != null && !res.isSevereDetour)
        assertTrue(res!!.straightLineMeters > 2000.0)
    }
}

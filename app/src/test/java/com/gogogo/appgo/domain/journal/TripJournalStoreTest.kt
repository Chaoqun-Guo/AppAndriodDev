package com.gogogo.appgo.domain.journal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TripJournalStoreTest {

    @Test
    fun jsonRoundTripAndMarkdownFormattingWork() {
        val entries = listOf(
            TripJournalEntry(
                id = "1",
                title = "Day 1 Miaofeng Shan",
                dateLabel = "2027-01-02",
                distanceKm = 12.5,
                climbMeters = 680,
                weatherNote = "Clear, windy",
                campStatus = "Flat tent pad",
                waterSupply = "Dry spring",
                notes = "Pack extra layers",
                updatedAtMs = 1000L,
            ),
        )
        val decoded = TripJournalStore.fromJson(TripJournalStore.toJson(entries))
        assertEquals(entries, decoded)

        val mdZh = TripJournalStore.formatMarkdown(entries, isZh = true)
        assertTrue(mdZh.contains("AppGo 行程日志"))
        assertTrue(mdZh.contains("12.50 km"))
        assertTrue(mdZh.contains("+680 m"))

        val mdEn = TripJournalStore.formatMarkdown(entries, isZh = false)
        assertTrue(mdEn.contains("AppGo Trip Journal"))
    }
}

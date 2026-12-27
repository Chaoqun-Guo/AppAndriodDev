package com.gogogo.appgo.domain.checklist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GearChecklistTest {

    @Test
    fun toggleAndResetUpdateCheckedCounts() {
        var list = GearChecklist.defaultItems(GearTemplate.DAY_HIKE, isZh = true)
        assertEquals(0 to list.size, GearChecklist.progress(list))
        val firstId = list.first().id
        list = GearChecklist.toggle(list, firstId)
        assertTrue(list.first().checked)
        assertEquals(1 to list.size, GearChecklist.progress(list))

        list = GearChecklist.resetAll(list)
        assertFalse(list.first().checked)
        assertEquals(0 to list.size, GearChecklist.progress(list))
    }

    @Test
    fun addRemoveAndBlankGuardWork() {
        val base = GearChecklist.defaultItems(GearTemplate.OVERNIGHT, isZh = false)
        val unchanged = GearChecklist.addCustom(base, "   ")
        assertEquals(base.size, unchanged.size)

        val added = GearChecklist.addCustom(base, "Extra batteries", idSeed = 42L)
        assertEquals(base.size + 1, added.size)
        assertEquals("custom_42", added.last().id)

        val removed = GearChecklist.remove(added, "custom_42")
        assertEquals(base.size, removed.size)
    }

    @Test
    fun jsonRoundTripPreservesState() {
        val original = GearChecklist.toggle(
            GearChecklist.addCustom(
                GearChecklist.defaultItems(GearTemplate.WINTER_ALPINE, isZh = true),
                "雪铲",
                idSeed = 7L,
            ),
            "custom_7",
        )
        val parsed = GearChecklist.fromJson(GearChecklist.toJson(original))
        assertEquals(original, parsed)
        assertTrue(GearChecklist.fromJson("not-json").isEmpty())
    }
}

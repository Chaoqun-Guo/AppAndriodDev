package com.gogogo.appgo

import com.gogogo.appgo.ui.OfflineDownloadTaskState
import com.gogogo.appgo.ui.coordinator.OfflineMapStateReducer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineMapStateReducerTest {

    @Test
    fun concurrentTasks_upsertAverageAndRemoveIndependently() {
        var map = emptyMap<Long, OfflineDownloadTaskState>()
        map = OfflineMapStateReducer.upsertTask(map, OfflineDownloadTaskState(1L, "香山", 40, 40, 100))
        map = OfflineMapStateReducer.upsertTask(map, OfflineDownloadTaskState(2L, "麦理浩", 80, 80, 100))
        assertEquals(2, map.size)
        assertEquals(60, OfflineMapStateReducer.averageProgressPercent(map))

        map = OfflineMapStateReducer.removeTask(map, 1L)
        assertFalse(map.containsKey(1L))
        assertTrue(map.containsKey(2L))
        assertEquals(80, OfflineMapStateReducer.averageProgressPercent(map))

        map = OfflineMapStateReducer.removeTask(map, 2L)
        assertEquals(0, OfflineMapStateReducer.averageProgressPercent(map))
        assertEquals(100, OfflineMapStateReducer.averageProgressPercent(map, idlePercent = 100))
    }

    @Test
    fun migrateTaskId_rekeysActiveTaskCleanly() {
        val initial = mapOf(10L to OfflineDownloadTaskState(10L, "香山", 25, 1, 4))
        val migrated = OfflineMapStateReducer.migrateTaskId(initial, oldId = 10L, newId = 99L, fallbackName = "香山")
        assertFalse(migrated.containsKey(10L))
        assertTrue(migrated.containsKey(99L))
        assertEquals(99L, migrated[99L]!!.regionId)
        assertEquals(25, migrated[99L]!!.percent)
    }
}

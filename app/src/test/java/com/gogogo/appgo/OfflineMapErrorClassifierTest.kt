package com.gogogo.appgo

import com.gogogo.appgo.ui.coordinator.OfflineMapErrorClassifier
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineMapErrorClassifierTest {

    @Test
    fun classifiesCommonBackcountryAndRateLimitErrors() {
        assertTrue(OfflineMapErrorClassifier.formatActionableMessage("HTTP 429 Too Many Requests").contains("限流"))
        assertTrue(OfflineMapErrorClassifier.formatActionableMessage("HTTP 403 Forbidden").contains("403"))
        assertTrue(OfflineMapErrorClassifier.formatActionableMessage("write failed: ENOSPC (No space left on device)").contains("存储空间不足"))
        assertTrue(OfflineMapErrorClassifier.formatActionableMessage("Unable to resolve host tile.opentopomap.org").contains("网络不可用"))
        assertTrue(OfflineMapErrorClassifier.formatActionableMessage("SocketTimeoutException: timed out").contains("超时"))
        assertTrue(OfflineMapErrorClassifier.formatActionableMessage("HTTP 404 Not Found").contains("404"))
        assertTrue(OfflineMapErrorClassifier.formatActionableMessage("mapbox tile count limit exceeded").contains("瓦片数量上限"))
        assertTrue(OfflineMapErrorClassifier.formatActionableMessage("unexpected error").contains("续传"))
    }
}

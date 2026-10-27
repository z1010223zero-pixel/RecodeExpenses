package com.example.recordexpenses.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnomalyPolicyTest {

    @Test
    fun firesWhenTodayExceedsThreshold() {
        // 近 30 天合计 1000（含今天 100）→ 前期日均 30，阈值 54 → 今天 100 触发
        assertTrue(AnomalyPolicy.isAnomaly(100.0, 1000.0, AnomalyPolicy.DEFAULT_THRESHOLD))
    }

    @Test
    fun doesNotFireBelowThreshold() {
        // 今天 50，前期日均 (1000-50)/30≈31.7，阈值 57 → 不触发
        assertFalse(AnomalyPolicy.isAnomaly(50.0, 1000.0, AnomalyPolicy.DEFAULT_THRESHOLD))
    }

    @Test
    fun doesNotFireOnExactThreshold() {
        // 前期日均 100，今天 180 = 1.8 倍，严格大于才触发
        assertFalse(AnomalyPolicy.isAnomaly(180.0, 30 * 100.0 + 180.0, AnomalyPolicy.DEFAULT_THRESHOLD))
        assertTrue(AnomalyPolicy.isAnomaly(180.01, 30 * 100.0 + 180.01, AnomalyPolicy.DEFAULT_THRESHOLD))
    }

    @Test
    fun ignoresZeroAndNegativeToday() {
        assertFalse(AnomalyPolicy.isAnomaly(0.0, 1000.0, AnomalyPolicy.DEFAULT_THRESHOLD))
        assertFalse(AnomalyPolicy.isAnomaly(-5.0, 1000.0, AnomalyPolicy.DEFAULT_THRESHOLD))
    }

    @Test
    fun doesNotFireWithoutHistory() {
        // 近 30 天只有今天这笔：剔除后前期日均 0，无法判定
        assertFalse(AnomalyPolicy.isAnomaly(999.0, 999.0, AnomalyPolicy.DEFAULT_THRESHOLD))
    }

    @Test
    fun customThresholdWorks() {
        // 前期日均 100，今天 250：1.8 倍触发，3 倍阈值不触发
        assertTrue(AnomalyPolicy.isAnomaly(250.0, 30 * 100.0 + 250.0, 1.8))
        assertFalse(AnomalyPolicy.isAnomaly(250.0, 30 * 100.0 + 250.0, 3.0))
    }
}

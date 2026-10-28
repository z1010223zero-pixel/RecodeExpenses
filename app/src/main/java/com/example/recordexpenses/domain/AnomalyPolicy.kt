package com.example.recordexpenses.domain

/**
 * 异常消费判定（PRD §5.4）：某类当日消费超近 30 天日均阈值（默认 1.8 倍）。
 * 纯 JVM 逻辑便于单元测试。
 */
object AnomalyPolicy {

    const val DEFAULT_THRESHOLD = 1.8
    const val WINDOW_DAYS = 30

    /**
     * 近 30 天日均（剔除今天，避免当日大额拉高基准）。
     * 判定与通知文案共用这一口径，避免两处实现漂移。
     */
    @JvmStatic
    fun priorDailyAvg(last30DaysTotalIncludingToday: Double, todayCategoryAmount: Double): Double {
        return (last30DaysTotalIncludingToday - todayCategoryAmount) / WINDOW_DAYS
    }

    /**
     * @param todayCategoryAmount 当日该类目支出合计（含刚记入的一笔）
     * @param last30DaysTotalIncludingToday 近 30 天（含今天）该类目支出合计
     */
    @JvmStatic
    fun isAnomaly(
        todayCategoryAmount: Double,
        last30DaysTotalIncludingToday: Double,
        threshold: Double
    ): Boolean {
        if (todayCategoryAmount <= 0) {
            return false
        }
        val priorDailyAvg = priorDailyAvg(last30DaysTotalIncludingToday, todayCategoryAmount)
        if (priorDailyAvg <= 0) {
            return false
        }
        return todayCategoryAmount > priorDailyAvg * threshold
    }
}

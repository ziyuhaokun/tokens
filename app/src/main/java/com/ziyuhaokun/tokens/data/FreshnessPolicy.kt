package com.ziyuhaokun.tokens.data

/**
 * 一份数据多久算新鲜。只由「上次成功」计时：失败不延长新鲜期，
 * 否则一次网络错误会让重试白白等满一个周期。
 */
@JvmInline
value class FreshnessPolicy(private val freshForMillis: Long) {
    fun isFresh(nowMillis: Long, lastSuccessAt: Long): Boolean =
        lastSuccessAt > 0 && nowMillis - lastSuccessAt < freshForMillis
}

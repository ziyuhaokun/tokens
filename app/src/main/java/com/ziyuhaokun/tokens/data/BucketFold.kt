package com.ziyuhaokun.tokens.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** 一个槽位的折段结果。有没有这个 key 就代表槽位有没有数据，金额为 0 也一样。 */
internal data class BucketTotal(val cost: Double, val tokens: Long)

/**
 * 两个聚合器共用的 bucket 折段。
 *
 * 守卫（`bucketStartMillis <= 0` 跳过）与「按 zone 归日」只写这一份：
 * - [byDay]：按日历日归并，给 YearAgg 与天档位的 trend；
 * - [byHour]：按绝对小时归槽，给 TODAY / 24H（夏令时 23/25 格由调用方生成）。
 *
 * 补位是视图语义，留在一侧：这里只回答「哪些槽位真的有 bucket、各是多少」。
 */
internal object BucketFold {

    fun byDay(buckets: List<Bucket>, zone: ZoneId): Map<LocalDate, BucketTotal> {
        val out = HashMap<LocalDate, BucketTotal>()
        for (bucket in buckets) {
            if (bucket.bucketStartMillis <= 0L) continue
            val day = Instant.ofEpochMilli(bucket.bucketStartMillis).atZone(zone).toLocalDate()
            out.accumulate(day, bucket)
        }
        return out
    }

    fun byHour(buckets: List<Bucket>): Map<Instant, BucketTotal> {
        val out = HashMap<Instant, BucketTotal>()
        for (bucket in buckets) {
            if (bucket.bucketStartMillis <= 0L) continue
            val slot = Instant.ofEpochMilli(bucket.bucketStartMillis).truncatedTo(ChronoUnit.HOURS)
            out.accumulate(slot, bucket)
        }
        return out
    }

    private fun <K> MutableMap<K, BucketTotal>.accumulate(key: K, bucket: Bucket) {
        val current = this[key] ?: BucketTotal(0.0, 0L)
        this[key] = BucketTotal(current.cost + bucket.estimatedCost, current.tokens + bucket.tokens)
    }
}

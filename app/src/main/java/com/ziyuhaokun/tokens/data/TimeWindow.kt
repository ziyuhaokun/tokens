package com.ziyuhaokun.tokens.data

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * 一次查询的时间身份：本地哪一天、哪个时区。
 *
 * 缓存键与在途去重都必须带上它。只写「today / 7d」不够：
 * 跨过零点后，昨天的 today 缓存会被当成今天；改系统时区后，
 * 同一份字节会被新时区重新归日。身份相同，才允许复用。
 */
data class TimeWindow(val date: LocalDate, val zone: ZoneId) {
    companion object {
        fun now(
            zone: ZoneId = ZoneId.systemDefault(),
            now: ZonedDateTime = ZonedDateTime.now(zone),
        ): TimeWindow = TimeWindow(now.toLocalDate(), zone)
    }
}

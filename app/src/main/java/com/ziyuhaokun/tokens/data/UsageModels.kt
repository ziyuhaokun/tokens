package com.ziyuhaokun.tokens.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.OffsetDateTime
import java.time.ZoneId

/** token 分项口径：缓存读和缓存写都算进总量。小票和聚合共用这一处定义。 */
data class TokenBreakdown(
    val input: Long,
    val output: Long,
    val cacheRead: Long,
    val cacheWrite5m: Long,
    val cacheWrite1h: Long,
    val reasoning: Long,
) {
    val cacheWrite: Long get() = cacheWrite5m + cacheWrite1h
    val total: Long get() = input + output + cacheRead + cacheWrite + reasoning

    operator fun plus(other: TokenBreakdown): TokenBreakdown = TokenBreakdown(
        input + other.input,
        output + other.output,
        cacheRead + other.cacheRead,
        cacheWrite5m + other.cacheWrite5m,
        cacheWrite1h + other.cacheWrite1h,
        reasoning + other.reasoning,
    )

    companion object {
        val ZERO = TokenBreakdown(0L, 0L, 0L, 0L, 0L, 0L)
    }
}

/**
 * 云端用量契约（GET /api/usage）。字段全部防御式读取：
 * 服务端没有版本号，多一个少一个字段都不能让整页崩掉。
 */
data class Bucket(
    val source: String,
    val model: String,
    val project: String,
    val hostname: String,
    val bucketStartMillis: Long,
    val inputTokens: Long,
    val outputTokens: Long,
    val cachedInputTokens: Long,
    val reasoningOutputTokens: Long,
    val cacheCreation5m: Long,
    val cacheCreation1h: Long,
    val estimatedCost: Double,
) {
    /** 唯一的 token 口径来源，小票分项和总量都从这里派生。 */
    val breakdown: TokenBreakdown
        get() = TokenBreakdown(
            input = inputTokens,
            output = outputTokens,
            cacheRead = cachedInputTokens,
            cacheWrite5m = cacheCreation5m,
            cacheWrite1h = cacheCreation1h,
            reasoning = reasoningOutputTokens,
        )

    val tokens: Long get() = breakdown.total
}

data class Session(
    val source: String,
    val project: String,
    val activeSeconds: Long,
    /** 会话开始时间（毫秒）。服务端没给就为 0：热力图就没法按天摆放它。 */
    val startMillis: Long = 0L,
    /** 这段会话里的消息条数；服务端没给就为 0。 */
    val messageCount: Long = 0L,
)

data class UsageNames(
    val sources: Map<String, String> = emptyMap(),
    val models: Map<String, String> = emptyMap(),
    val modelFamilies: Map<String, String> = emptyMap(),
)

data class Usage(
    val accountHandle: String?,
    val buckets: List<Bucket>,
    val sessions: List<Session>,
    val hasAnyData: Boolean,
    val names: UsageNames,
    val rawJson: String,
) {
    fun sourceName(id: String): String = names.sources[id] ?: id
    fun modelName(id: String): String = names.models[id] ?: id

    companion object {
        val EMPTY = Usage(null, emptyList(), emptyList(), false, UsageNames(), "")

        fun parse(json: String, zone: ZoneId = ZoneId.systemDefault()): Usage {
            val root = JSONObject(json)
            // 契约要求顶层 buckets 必须是数组。缺了它，说明拿到的不是用量响应
            // （网关页、空对象、被截断的 JSON），不能当成「账号没有用量」：
            // 那会把上一份好缓存覆盖成 0，正是这个 App 最不该做的事。
            val buckets = root.optJSONArray("buckets")
                ?: throw IllegalArgumentException("响应缺少 buckets")
            return Usage(
                accountHandle = root.optJSONObject("account")
                    ?.let { it.text("handle").ifBlank { it.text("name") } }
                    ?.ifBlank { null },
                buckets = buckets.objects { it.toBucket(zone) },
                sessions = root.optJSONArray("sessions").objects {
                    Session(
                        source = it.text("source"),
                        project = it.text("project", "unknown").ifBlank { "unknown" },
                        activeSeconds = it.optLong("activeSeconds", 0L),
                        startMillis = it.text("firstMessageAt").toEpochMillis(),
                        messageCount = it.optLong("messageCount", 0L),
                    )
                },
                hasAnyData = root.optBoolean("hasAnyData", false),
                names = root.optJSONObject("names")?.let {
                    UsageNames(
                        sources = it.optJSONObject("sources").stringMap(),
                        models = it.optJSONObject("models").stringMap(),
                        modelFamilies = it.optJSONObject("modelFamilies").stringMap(),
                    )
                } ?: UsageNames(),
                rawJson = json,
            )
        }

        private fun <T> JSONArray?.objects(map: (JSONObject) -> T): List<T> {
            if (this == null) return emptyList()
            return buildList {
                for (i in 0 until length()) {
                    optJSONObject(i)?.let { o -> runCatching { add(map(o)) } }
                }
            }
        }

        /** "2026-11-20T09:55:00.000Z" 或带偏移的 ISO 都能吃，解析不了就当没有。 */
        private fun String.toEpochMillis(): Long {
            if (isBlank()) return 0L
            return runCatching { OffsetDateTime.parse(this).toInstant().toEpochMilli() }
                .recoverCatching { java.time.Instant.parse(this).toEpochMilli() }
                .getOrDefault(0L)
        }

        private fun JSONObject?.stringMap(): Map<String, String> {
            if (this == null) return emptyMap()
            val out = LinkedHashMap<String, String>()
            for (key in keys()) {
                val value = text(key)
                if (value.isNotBlank()) out[key] = value
            }
            return out
        }

        /**
         * org.json 对 JSON null 调 optString 会得到字面量 "null"，
         * 不是 fallback。名字字段因此可能显示成 "null"，这里统一挡住。
         */
        private fun JSONObject.text(key: String, fallback: String = ""): String =
            if (isNull(key)) fallback else optString(key, fallback)

        private fun JSONObject.toBucket(zone: ZoneId): Bucket {
            val start = text("bucketStart")
            val millis = runCatching {
                OffsetDateTime.parse(start).toInstant().toEpochMilli()
            }.recoverCatching {
                java.time.Instant.parse(start).toEpochMilli()
            }.getOrDefault(0L)
            return Bucket(
                source = text("source", "unknown"),
                model = text("model", "unknown"),
                project = text("project", "unknown").ifBlank { "unknown" },
                hostname = text("hostname"),
                bucketStartMillis = millis,
                inputTokens = optLong("inputTokens", 0L),
                outputTokens = optLong("outputTokens", 0L),
                cachedInputTokens = optLong("cachedInputTokens", 0L),
                reasoningOutputTokens = optLong("reasoningOutputTokens", 0L),
                cacheCreation5m = optLong("cacheCreation5mTokens", 0L),
                cacheCreation1h = optLong("cacheCreation1hTokens", 0L),
                estimatedCost = optDouble("estimatedCost", 0.0),
            )
        }
    }
}

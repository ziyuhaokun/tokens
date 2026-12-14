package com.ziyuhaokun.tokens.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.time.ZoneId

/** 拼请求、解析用量。网络策略与错误翻译在 Http.kt。 */
class UsageApi(
    private val client: OkHttpClient = HttpClients.api(),
) {
    /** GET {baseUrl}/api/usage，自动带 tz。失败一律以 UsageApiException 抛出。 */
    suspend fun fetch(
        baseUrl: String,
        apiKey: String,
        params: Map<String, String>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Usage = withContext(Dispatchers.IO) {
        val query = buildList {
            params.forEach { (k, v) -> add("$k=${URLEncoder.encode(v, "UTF-8")}") }
            add("tz=${URLEncoder.encode(zone.id, "UTF-8")}")
        }.joinToString("&")
        val url = baseUrl.trimEnd('/') + "/api/usage?" + query
        val request = try {
            Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $apiKey")
                .header("Accept", "application/json")
                .get()
                .build()
        } catch (e: IllegalArgumentException) {
            // 地址拼不出合法 URL（没 scheme、带空格等）：别再让底层异常裸奔到界面上。
            throw UsageApiException.Decode("服务器地址无效，检查「API 地址」")
        }

        val body = executeText(request, client)
        runCatching { Usage.parse(body, zone) }
            // 不把 org.json 的原文（可能含整段响应内容）带给用户。
            .getOrElse { throw UsageApiException.Decode("数据格式不正确") }
    }

    /** 只验证 key 是否可用（最省的请求：1 天、只要聚合）。失败抛 UsageApiException。 */
    suspend fun verify(baseUrl: String, apiKey: String) {
        fetch(baseUrl, apiKey, mapOf("days" to "1", "bucketsOnly" to "true"))
    }
}

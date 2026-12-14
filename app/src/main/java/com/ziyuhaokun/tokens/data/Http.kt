package com.ziyuhaokun.tokens.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okio.Buffer
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * 网络出入的唯一 module：client 策略、限量读体、HTTP 错误翻译、一次请求的执行。
 *
 * 三个 adapter（UsageApi / DeviceLoginApi / UpdateApi）只保留「发什么、怎么解析」，
 * 改超时、重定向或错误文案只动这里。
 */

sealed class UsageApiException(message: String) : Exception(message) {
    data object Unauthorized : UsageApiException("API Key 无效")
    class Http(val code: Int, detail: String) : UsageApiException(describe(code, detail))
    class Network(message: String) : UsageApiException("网络错误：$message")
    class Decode(message: String) : UsageApiException("响应解析失败：$message")

    private companion object {
        /**
         * 给用户看的 HTTP 错误。网关报错常常回一整页 HTML，原样显示出来是一堆标签，
         * 所以只保留纯文本 / JSON 里的一句话。
         */
        fun describe(code: Int, detail: String): String {
            val head = when (code) {
                in 500..599 -> "服务端出错（HTTP $code）"
                429 -> "请求太频繁（HTTP 429）"
                403 -> "没有权限（HTTP 403）"
                404 -> "接口不存在（HTTP 404），检查服务器地址"
                else -> "HTTP $code"
            }
            val text = detail.trim()
            if (text.isEmpty() || text.startsWith("<")) return head
            val message = runCatching { org.json.JSONObject(text).optString("error").ifBlank { null } }.getOrNull()
                ?: text.lineSequence().first()
            return "$head · ${message.take(120)}"
        }
    }
}

/** 单次响应体上限：最大的请求（365 天）约 1.5MB，留 8MB 余量。 */
internal const val MAX_RESPONSE_BYTES = 8L * 1024 * 1024

/**
 * 限量读取响应体。不信任服务端声明的 contentLength，边读边计数：
 * 超大响应（网关报错页、被污染的接口、无限流式响应）直接判失败，
 * 不然一次请求就能把内存和缓存文件打爆。
 */
internal fun Response.readTextLimited(limit: Long = MAX_RESPONSE_BYTES): String {
    val body = body ?: return ""
    val declared = body.contentLength()
    if (declared > limit) throw UsageApiException.Decode("响应过大（$declared 字节）")
    val source = body.source()
    val buffer = Buffer()
    var total = 0L
    try {
        while (true) {
            val read = source.read(buffer, 64L * 1024)
            if (read == -1L) break
            total += read
            if (total > limit) throw UsageApiException.Decode("响应过大")
        }
        return buffer.readUtf8()
    } catch (e: IOException) {
        // 读取过程中的网络/解码异常不要让原始 message（可能是整段响应）裸奔到界面。
        throw UsageApiException.Decode("读取响应失败")
    }
}

/** HTTP 状态翻译：2xx 返回 null，401 单独一类，其余非 2xx 带上响应体。 */
internal object ApiErrors {
    fun interpret(code: Int, body: String): UsageApiException? = when {
        code == 401 -> UsageApiException.Unauthorized
        code !in 200..299 -> UsageApiException.Http(code, body)
        else -> null
    }
}

/**
 * 三份策略只有三个出处：
 *
 * - [api] / [meta]：用户填的地址与 GitHub 元数据，**不跟重定向**（带 key / 带设备码）。
 * - [download]：GitHub 会跳到文件域名，必须跟重定向，但每一跳都过域名白名单。
 */
internal object HttpClients {
    /** 用量请求：30s 整体上限。 */
    private val apiClient: OkHttpClient by lazy { noRedirect(readSeconds = 25, callSeconds = 30) }

    /** 设备登录：沿用原来的 20s 读 / 25s 整体上限（未获准前不改行为）。 */
    private val loginClient: OkHttpClient by lazy { noRedirect(readSeconds = 20, callSeconds = 25) }

    /** GitHub 元数据：响应小，25s 整体上限。 */
    private val metaClient: OkHttpClient by lazy { noRedirect(readSeconds = 20, callSeconds = 25) }

    private fun noRedirect(readSeconds: Long, callSeconds: Long): OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(readSeconds, TimeUnit.SECONDS)
            .callTimeout(callSeconds, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()

    private val redirecting: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            // 不设整体超时：慢网下 3MB 也可能要一会儿，卡住由读超时兜底。
            .addNetworkInterceptor { chain ->
                val request = chain.request()
                if (!UpdateLogic.isAllowedDownloadUrl(request.url)) {
                    throw IOException("blocked host ${request.url.host}")
                }
                chain.proceed(request)
            }
            .build()
    }

    /** 用量请求：不跟重定向。 */
    fun api(): OkHttpClient = apiClient

    /** 设备登录：凭据是 deviceCode，同样不跟重定向。 */
    fun login(): OkHttpClient = loginClient

    /** 更新检查：不带凭据，不跟重定向。 */
    fun meta(): OkHttpClient = metaClient

    /** APK 下载：跟重定向 + 逐跳白名单。 */
    fun download(): OkHttpClient = redirecting
}

/**
 * 异步发请求，并让协程取消真正 cancel 掉 OkHttp 的 Call。
 *
 * 之前设备登录与更新检查用阻塞的 execute()：协程被取消后请求照样跑完，
 * 最长要等满 25 秒。
 */
internal suspend fun Call.awaitResponse(): Response = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation { runCatching { cancel() } }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (cont.isActive) cont.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            if (cont.isActive) cont.resume(response) else response.close()
        }
    })
}

/**
 * 发一次请求并读回文本：网络异常翻成 [UsageApiException.Network]，
 * 非 2xx 由 [ApiErrors] 翻译。调用方只负责拼 request 和解析 body。
 */
internal suspend fun executeText(
    request: Request,
    client: OkHttpClient,
    limit: Long = MAX_RESPONSE_BYTES,
): String {
    val response = try {
        client.newCall(request).awaitResponse()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        throw UsageApiException.Network((e.message ?: e::class.java.simpleName).take(120))
    }
    response.use { res ->
        val body = res.readTextLimited(limit)
        ApiErrors.interpret(res.code, body)?.let { throw it }
        return body
    }
}

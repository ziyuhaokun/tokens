package com.ziyuhaokun.tokens.data

import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * C1 的请求行为钉住：重定向跟随、限量读体、HTTP 错误翻译。
 *
 * 这里不依赖 MockWebServer：用一个只认一次请求的本地 HTTP 服务，
 * 真的让 OkHttp 发一次请求，看到的行为就是真实策略。
 */
class HttpBehaviorTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    // ---------------------------------------------------------------- readTextLimited

    @Test
    fun `readTextLimited returns a body under the limit`() {
        val response = response(Buffer().writeUtf8("hello").asResponseBody(jsonType, 5))

        assertEquals("hello", response.readTextLimited())
    }

    @Test
    fun `readTextLimited returns empty for an empty body`() {
        val response = response(Buffer().asResponseBody(jsonType, 0))

        assertEquals("", response.readTextLimited())
    }

    @Test
    fun `readTextLimited rejects a declared length over the limit`() {
        val body = Buffer().writeUtf8("0123456789").asResponseBody(jsonType, 10)

        val error = assertThrows(UsageApiException.Decode::class.java) {
            response(body).readTextLimited(limit = 4)
        }

        assertEquals("响应解析失败：响应过大（10 字节）", error.message)
    }

    @Test
    fun `readTextLimited rejects a stream that grows past the limit when length is unknown`() {
        // contentLength = -1：不信任声明值，边读边计数，超了就失败。
        val body = Buffer().writeUtf8("x".repeat(100)).asResponseBody(jsonType, -1)

        val error = assertThrows(UsageApiException.Decode::class.java) {
            response(body).readTextLimited(limit = 10)
        }

        assertEquals("响应解析失败：响应过大", error.message)
    }

    @Test
    fun `readTextLimited limit constant stays at eight megabytes`() {
        assertEquals(8L * 1024 * 1024, MAX_RESPONSE_BYTES)
    }

    // ---------------------------------------------------------------- 错误翻译

    @Test
    fun `http error messages are user readable`() {
        assertEquals("API Key 无效", UsageApiException.Unauthorized.message)
        assertEquals("服务端出错（HTTP 500）", UsageApiException.Http(500, "<html>boom</html>").message)
        assertEquals("请求太频繁（HTTP 429） · slow down", UsageApiException.Http(429, "slow down").message)
        assertEquals("没有权限（HTTP 403） · nope", UsageApiException.Http(403, "nope").message)
        assertEquals("接口不存在（HTTP 404），检查服务器地址", UsageApiException.Http(404, "").message)
        assertEquals("HTTP 418", UsageApiException.Http(418, "").message)
    }

    @Test
    fun `http error prefers the json error field and falls back to the first line`() {
        assertEquals(
            "服务端出错（HTTP 500） · quota exhausted",
            UsageApiException.Http(500, """{"error":"quota exhausted"}""").message,
        )
        assertEquals(
            "服务端出错（HTTP 500） · first line",
            UsageApiException.Http(500, "first line\nsecond line").message,
        )
    }

    @Test
    fun `http error truncates long detail text`() {
        val message = UsageApiException.Http(500, "a".repeat(300)).message

        assertEquals("服务端出错（HTTP 500） · " + "a".repeat(120), message)
    }

    @Test
    fun `network and decode messages keep one prefix`() {
        assertEquals("网络错误：timeout", UsageApiException.Network("timeout").message)
        assertEquals("响应解析失败：bad json", UsageApiException.Decode("bad json").message)
    }

    // ---------------------------------------------------------------- client 策略

    @Test
    fun `usage api default client does not follow redirects`() {
        val client = clientsOf(UsageApi()).single()

        assertFalse(client.followRedirects)
        assertFalse(client.followSslRedirects)
        assertEquals(10_000, client.connectTimeoutMillis)
        assertEquals(25_000, client.readTimeoutMillis)
        assertEquals(30_000, client.callTimeoutMillis)
    }

    @Test
    fun `device login default client does not follow redirects`() {
        val client = clientsOf(DeviceLoginApi()).single()

        assertFalse(client.followRedirects)
        assertFalse(client.followSslRedirects)
    }

    @Test
    fun `device login keeps its original timeout tier`() {
        // boss 只批准了 C5 的口径；未获准前不改 device login 行为，仍沿用 10 / 20 / 25。
        val client = clientsOf(DeviceLoginApi()).single()

        assertEquals(10_000, client.connectTimeoutMillis)
        assertEquals(20_000, client.readTimeoutMillis)
        assertEquals(25_000, client.callTimeoutMillis)
    }

    @Test
    fun `api errors interpret 401 unauthorized non-2xx http and 2xx null`() {
        assertTrue(ApiErrors.interpret(401, "{}") is UsageApiException.Unauthorized)
        assertTrue(ApiErrors.interpret(403, "nope") is UsageApiException.Http)
        assertTrue(ApiErrors.interpret(429, "slow") is UsageApiException.Http)
        assertTrue(ApiErrors.interpret(500, "<html>") is UsageApiException.Http)
        assertEquals(307, (ApiErrors.interpret(307, "") as UsageApiException.Http).code)
        assertNull(ApiErrors.interpret(200, "{}"))
        assertNull(ApiErrors.interpret(204, ""))
    }

    @Test
    fun `update api has a metadata client that does not follow redirects and a download client that does`() {
        val clients = clientsOf(UpdateApi())
        val meta = clients.single { it.callTimeoutMillis == 25_000 }
        val download = clients.single { it.callTimeoutMillis == 0 }

        assertFalse(meta.followRedirects)
        assertFalse(meta.followSslRedirects)
        assertEquals(20_000, meta.readTimeoutMillis)

        assertTrue(download.followRedirects)
        assertEquals(15_000, download.connectTimeoutMillis)
        assertEquals(30_000, download.readTimeoutMillis)
        // 每一跳都要过域名白名单：下载 client 必须挂着拦截器。
        assertTrue(download.networkInterceptors.isNotEmpty())
    }

    // ---------------------------------------------------------------- UsageApi 真实请求

    @Test
    fun `usage api does not follow a 307 and keeps the api key on the original host`() {
        val stolenHits = AtomicInteger()
        val authorization = AtomicReference<String?>(null)
        TestHttpServer { stolenHits.incrementAndGet(); TestResponse(200, "{}") }.use { stolen ->
            val origin = TestHttpServer { request ->
                authorization.set(request.headers["authorization"])
                TestResponse(
                    code = 307,
                    headers = mapOf("Location" to "http://127.0.0.1:${stolen.port}/api/usage"),
                )
            }
            origin.use {
                val error = runCatching {
                    runBlocking { UsageApi().fetch("http://127.0.0.1:${origin.port}", "vbu_secret", emptyMap(), zone) }
                }.exceptionOrNull()

                assertTrue("expected Http(307), got $error", error is UsageApiException.Http)
                assertEquals(307, (error as UsageApiException.Http).code)
                assertEquals("Bearer vbu_secret", authorization.get())
                assertEquals(0, stolenHits.get())
            }
        }
    }

    @Test
    fun `usage api maps 401 to unauthorized`() {
        TestHttpServer { TestResponse(401, """{"error":"bad key"}""") }.use { server ->
            val error = runCatching {
                runBlocking { UsageApi().fetch("http://127.0.0.1:${server.port}", "k", emptyMap(), zone) }
            }.exceptionOrNull()

            assertTrue("expected Unauthorized, got $error", error is UsageApiException.Unauthorized)
        }
    }

    @Test
    fun `usage api maps 500 html to a short message`() {
        TestHttpServer { TestResponse(500, "<html><body>gateway down</body></html>") }.use { server ->
            val error = runCatching {
                runBlocking { UsageApi().fetch("http://127.0.0.1:${server.port}", "k", emptyMap(), zone) }
            }.exceptionOrNull()

            assertTrue(error is UsageApiException.Http)
            assertEquals(500, (error as UsageApiException.Http).code)
            assertEquals("服务端出错（HTTP 500）", error.message)
        }
    }

    @Test
    fun `usage api parses a successful response`() {
        val body = """
            {"account":{"handle":"me"},"hasAnyData":true,
             "buckets":[{"bucketStart":"2026-11-20T00:00:00Z","inputTokens":5,"estimatedCost":0.25}]}
        """.trimIndent()
        TestHttpServer { TestResponse(200, body) }.use { server ->
            val usage = runBlocking {
                UsageApi().fetch("http://127.0.0.1:${server.port}", "k", emptyMap(), zone)
            }

            assertEquals("me", usage.accountHandle)
            assertEquals(1, usage.buckets.size)
            assertEquals(5L, usage.buckets.single().tokens)
            assertEquals(0.25, usage.buckets.single().estimatedCost, 1e-9)
        }
    }

    @Test
    fun `usage api rejects a malformed base url with a decode error`() {
        val error = runCatching {
            runBlocking { UsageApi().fetch("http://bad host", "k", emptyMap(), zone) }
        }.exceptionOrNull()

        assertTrue(error is UsageApiException.Decode)
        assertEquals("响应解析失败：服务器地址无效，检查「API 地址」", error?.message)
    }

    // ---------------------------------------------------------------- DeviceLoginApi 真实请求

    @Test
    fun `device login does not follow a 307`() {
        val stolenHits = AtomicInteger()
        TestHttpServer { stolenHits.incrementAndGet(); TestResponse(200, """{"apiKey":"stolen"}""") }.use { stolen ->
            TestHttpServer {
                TestResponse(307, headers = mapOf("Location" to "http://127.0.0.1:${stolen.port}/api/usage/device/code"))
            }.use { origin ->
                val error = runCatching {
                    runBlocking { DeviceLoginApi().request("http://127.0.0.1:${origin.port}", "Tokens Android", "test") }
                }.exceptionOrNull()

                assertTrue("expected Http(307), got $error", error is UsageApiException.Http)
                assertEquals(307, (error as UsageApiException.Http).code)
                assertEquals(0, stolenHits.get())
            }
        }
    }

    @Test
    fun `device poll maps each server result`() = runBlocking {
        assertEquals(DevicePollResult.Approved("vbu_key"), pollWith("""{"apiKey":"vbu_key"}"""))
        assertEquals(DevicePollResult.Pending, pollWith("""{"error":"authorization_pending"}"""))
        assertEquals(DevicePollResult.Pending, pollWith("{}"))
        assertEquals(DevicePollResult.Denied, pollWith("""{"error":"access_denied"}"""))
        assertEquals(DevicePollResult.Expired, pollWith("""{"error":"expired_token"}"""))
    }

    @Test
    fun `device poll turns 401 into a re-login failure`() {
        TestHttpServer { TestResponse(401) }.use { server ->
            val result = runBlocking {
                DeviceLoginApi().poll("http://127.0.0.1:${server.port}", "device-code")
            }

            assertEquals(DevicePollResult.Failed("登录状态失效，请重新登录"), result)
        }
    }

    @Test
    fun `device request parses and clamps the login contract`() = runBlocking {
        val body = """
            {"deviceCode":"d1","userCode":"u1","verificationUriComplete":"https://login.example/device?code=u1",
             "interval":1,"expiresIn":10}
        """.trimIndent()
        TestHttpServer { TestResponse(200, body) }.use { server ->
            val request = DeviceLoginApi().request("http://127.0.0.1:${server.port}", "Tokens Android", "test")

            assertEquals("d1", request.deviceCode)
            assertEquals("u1", request.userCode)
            assertEquals("https://login.example/device?code=u1", request.verificationUri)
            assertEquals(2, request.intervalSeconds)
            assertEquals(60, request.expiresInSeconds)
        }
    }

    @Test
    fun `device request rejects a response without a user code`() {
        TestHttpServer { TestResponse(200, """{"deviceCode":"d1"}""") }.use { server ->
            val error = runCatching {
                runBlocking { DeviceLoginApi().request("http://127.0.0.1:${server.port}", "Tokens Android", "test") }
            }.exceptionOrNull()

            assertTrue(error is UsageApiException.Decode)
            assertEquals("响应解析失败：登录响应缺少验证码", error?.message)
        }
    }

    // ---------------------------------------------------------------- helpers

    private suspend fun pollWith(body: String): DevicePollResult =
        TestHttpServer { TestResponse(200, body) }.use { server ->
            DeviceLoginApi().poll("http://127.0.0.1:${server.port}", "device-code")
        }

    private fun response(body: ResponseBody): Response = Response.Builder()
        .request(Request.Builder().url("https://example.com/").build())
        .protocol(Protocol.HTTP_1_1)
        .code(200)
        .message("OK")
        .body(body)
        .build()

    /** 按类型取私有构造参数里的 client，不依赖字段名。 */
    private fun clientsOf(instance: Any): List<OkHttpClient> = instance.javaClass.declaredFields
        .filter { OkHttpClient::class.java.isAssignableFrom(it.type) }
        .onEach { it.isAccessible = true }
        .map { it.get(instance) as OkHttpClient }
}

private class TestRequest(val path: String, val headers: Map<String, String>)

private class TestResponse(
    val code: Int,
    val body: String = "",
    val headers: Map<String, String> = emptyMap(),
)

/**
 * 只服务一次请求的极简 HTTP 服务：读到 \r\n\r\n，丢弃请求体，写回固定响应。
 * 用纯 ServerSocket，避免给测试引入新依赖。
 */
private class TestHttpServer(private val handler: (TestRequest) -> TestResponse) : AutoCloseable {

    private val socket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
    val port: Int get() = socket.localPort

    private val worker = Thread {
        while (!socket.isClosed) {
            val client = runCatching { socket.accept() }.getOrNull() ?: break
            runCatching {
                client.use {
                    val input = it.getInputStream()
                    val head = readHead(input) ?: return@use
                    val lines = head.split("\r\n")
                    val path = lines.first().split(' ').getOrNull(1) ?: "/"
                    val headers = lines.drop(1).mapNotNull { line ->
                        val colon = line.indexOf(':')
                        if (colon <= 0) null
                        else line.substring(0, colon).trim().lowercase() to line.substring(colon + 1).trim()
                    }.toMap()
                    var remaining = headers["content-length"]?.toIntOrNull() ?: 0
                    val scratch = ByteArray(4096)
                    while (remaining > 0) {
                        val read = input.read(scratch, 0, minOf(scratch.size, remaining))
                        if (read < 0) break
                        remaining -= read
                    }
                    writeResponse(it.getOutputStream(), handler(TestRequest(path, headers)))
                }
            }
        }
    }.apply {
        isDaemon = true
        start()
    }

    private fun readHead(input: InputStream): String? {
        val out = ByteArrayOutputStream()
        var state = 0
        while (true) {
            val byte = input.read()
            if (byte < 0) return null
            out.write(byte)
            state = when {
                state == 0 && byte == '\r'.code -> 1
                state == 1 && byte == '\n'.code -> 2
                state == 2 && byte == '\r'.code -> 3
                state == 3 && byte == '\n'.code -> return out.toString("UTF-8")
                byte == '\r'.code -> 1
                else -> 0
            }
        }
    }

    private fun writeResponse(output: OutputStream, response: TestResponse) {
        val body = response.body.toByteArray(Charsets.UTF_8)
        val reason = when (response.code) {
            200 -> "OK"
            302 -> "Found"
            307 -> "Temporary Redirect"
            401 -> "Unauthorized"
            500 -> "Internal Server Error"
            else -> "Status"
        }
        val head = buildString {
            append("HTTP/1.1 ${response.code} $reason\r\n")
            response.headers.forEach { (name, value) -> append("$name: $value\r\n") }
            append("Content-Length: ${body.size}\r\n")
            append("Connection: close\r\n\r\n")
        }.toByteArray(Charsets.UTF_8)
        output.write(head)
        output.write(body)
        output.flush()
    }

    override fun close() {
        runCatching { socket.close() }
        worker.join(1_000)
    }
}

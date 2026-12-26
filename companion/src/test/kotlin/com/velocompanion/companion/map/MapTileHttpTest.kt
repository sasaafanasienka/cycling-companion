package com.velocompanion.companion.map

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import org.junit.After
import org.junit.Test
import org.maplibre.android.http.HttpRequest
import org.maplibre.android.http.HttpResponder
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Собственный HTTP карты (E03-REQ-25, 40..43): сеть только через этот клиент,
 * кэш отдаётся без запроса, `Cache-Control`/304 уважаются, офлайн — только
 * кэш, HTTP 429 защёлкивает квоту и прекращает запросы, одновременно идёт не
 * больше двух запросов.
 */
class MapTileHttpTest {

    private val root: File = Files.createTempDirectory("velo-map-http").toFile()
    private val clients = mutableListOf<MapTileHttpClient>()

    @After
    fun cleanUp() {
        clients.forEach { it.shutdown() }
        root.deleteRecursively()
    }

    private fun newClient(
        networkAvailable: () -> Boolean = { true },
        onQuota: () -> Unit = {},
    ): MapTileHttpClient {
        val client = MapTileHttpClient(
            cache = TileCache(File(root, "cache-${clients.size}")),
            networkAvailable = networkAvailable,
            onQuotaExceeded = onQuota,
        )
        clients += client
        return client
    }

    private fun request(
        client: MapTileHttpClient,
        url: String,
        etag: String = "",
        modified: String = "",
    ): RecordingResponder {
        val responder = RecordingResponder()
        client.newRequest().executeRequest(responder, 0L, url, "", etag, modified, false)
        return responder
    }

    private fun <T> withServer(handler: (RawRequest) -> RawResponse, block: (String) -> T): T {
        val server = RawHttpServer(handler).start()
        try {
            return block("http://127.0.0.1:${server.port}")
        } finally {
            server.stop()
        }
    }

    @Test
    fun `a fresh cached tile is served without a second network request`() {
        val requests = AtomicInteger()
        withServer(
            handler = {
                requests.incrementAndGet()
                RawResponse(
                    200,
                    "tile-one".toByteArray(),
                    mapOf("Cache-Control" to "max-age=600", "ETag" to "\"v1\""),
                )
            },
        ) { base ->
            val client = newClient()
            val url = "$base/tiles/3/4/5.pbf"
            val first = request(client, url).await()
            assertEquals(200, first.code)
            assertEquals("tile-one", first.bodyText())
            assertEquals("\"v1\"", first.etag)

            val second = request(client, url).await()
            assertEquals(200, second.code)
            assertEquals("tile-one", second.bodyText())
            assertEquals(1, requests.get(), "fresh tile must come from the file cache")
            assertTrue(client.cache.fileFor("tiles/3/4/5").isFile)
        }
    }

    @Test
    fun `stale cache revalidates with etag and a 304 refreshes the cached body`() {
        val requests = AtomicInteger()
        val seenEtag = AtomicReference<String?>(null)
        withServer(
            handler = { req ->
                requests.incrementAndGet()
                val ifNoneMatch = req.headers["if-none-match"]
                seenEtag.set(ifNoneMatch)
                if (ifNoneMatch == "\"v1\"") {
                    RawResponse(304, ByteArray(0), mapOf("Cache-Control" to "max-age=600"))
                } else {
                    RawResponse(
                        200,
                        "tile-v1".toByteArray(),
                        mapOf("Cache-Control" to "max-age=0", "ETag" to "\"v1\""),
                    )
                }
            },
        ) { base ->
            val client = newClient()
            val url = "$base/tiles/3/4/5.pbf"
            val first = request(client, url).await()
            assertEquals(200, first.code)
            assertEquals("tile-v1", first.bodyText())

            val second = request(client, url).await()
            assertEquals(200, second.code, "304 is turned into a 200 with the cached body")
            assertEquals("tile-v1", second.bodyText())
            assertEquals("\"v1\"", seenEtag.get())

            val third = request(client, url).await()
            assertEquals(200, third.code)
            assertEquals(2, requests.get(), "the refreshed max-age=600 makes the third request a cache hit")
        }
    }

    @Test
    fun `offline serves cached tiles only and opens no socket`() {
        val requests = AtomicInteger()
        withServer(
            handler = {
                requests.incrementAndGet()
                RawResponse(
                    200,
                    "cached".toByteArray(),
                    mapOf("Cache-Control" to "max-age=600"),
                )
            },
        ) { base ->
            var online = true
            val client = newClient(networkAvailable = { online })
            val cachedUrl = "$base/tiles/3/4/5.pbf"
            assertEquals(200, request(client, cachedUrl).await().code)

            online = false
            val fromCache = request(client, cachedUrl).await()
            assertEquals(200, fromCache.code)
            assertEquals("cached", fromCache.bodyText())

            val uncached = request(client, "$base/tiles/3/4/6.pbf").await()
            assertEquals(HttpRequest.CONNECTION_ERROR, uncached.failureType)
            assertEquals(1, requests.get(), "no socket may be opened while offline")
        }
    }

    @Test
    fun `no-store is never cached and cannot be served offline`() {
        val requests = AtomicInteger()
        withServer(
            handler = {
                requests.incrementAndGet()
                RawResponse(
                    200,
                    "ephemeral".toByteArray(),
                    mapOf("Cache-Control" to "no-store"),
                )
            },
        ) { base ->
            var online = true
            val client = newClient(networkAvailable = { online })
            val url = "$base/tiles/3/4/5.pbf"
            assertEquals(200, request(client, url).await().code)
            assertEquals(200, request(client, url).await().code)
            assertEquals(2, requests.get(), "no-store must not satisfy the second request from cache")

            online = false
            val offline = request(client, url).await()
            assertEquals(HttpRequest.CONNECTION_ERROR, offline.failureType)
            assertEquals(2, requests.get())
        }
    }

    @Test
    fun `429 latches quota and stops further tile requests`() {
        val requests = AtomicInteger()
        var quotaCallbacks = 0
        withServer(
            handler = {
                requests.incrementAndGet()
                RawResponse(429, "quota".toByteArray(), mapOf("Retry-After" to "60"))
            },
        ) { base ->
            val client = newClient(onQuota = { quotaCallbacks += 1 })
            val first = request(client, "$base/tiles/3/4/5.pbf").await()
            assertEquals(429, first.code)
            assertTrue(client.isQuotaExceeded)
            assertEquals(1, quotaCallbacks)

            val second = request(client, "$base/tiles/3/4/6.pbf").await()
            assertEquals(HttpRequest.TEMPORARY_ERROR, second.failureType)
            assertEquals(1, requests.get(), "quota must stop all further provider requests")
        }
    }

    @Test
    fun `at most two tile requests run concurrently`() {
        val active = AtomicInteger()
        val peak = AtomicInteger()
        withServer(
            handler = {
                val now = active.incrementAndGet()
                peak.accumulateAndGet(now) { current, next -> maxOf(current, next) }
                try {
                    Thread.sleep(150)
                    RawResponse(200, "ok".toByteArray(), mapOf("Cache-Control" to "max-age=600"))
                } finally {
                    active.decrementAndGet()
                }
            },
        ) { base ->
            val client = newClient()
            val responders = (0 until 4).map { index ->
                request(client, "$base/tiles/1/2/$index.pbf")
            }
            responders.forEach { it.await() }
            assertEquals(2, peak.get(), "the tile pool is bounded to exactly two concurrent requests")
            responders.forEach { assertEquals(200, it.code) }
        }
    }

    private data class RawRequest(val path: String, val headers: Map<String, String>)

    private data class RawResponse(
        val code: Int,
        val body: ByteArray,
        val headers: Map<String, String> = emptyMap(),
    )

    /** Minimal HTTP/1.1 server on the JVM: the Android test classpath has no jdk.httpserver. */
    private class RawHttpServer(private val handler: (RawRequest) -> RawResponse) {

        private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        private val executor: ExecutorService = Executors.newFixedThreadPool(8)
        @Volatile private var running = true

        val port: Int get() = socket.localPort

        fun start(): RawHttpServer {
            executor.submit { acceptLoop() }
            return this
        }

        private fun acceptLoop() {
            while (running) {
                val client = try {
                    socket.accept()
                } catch (closed: Exception) {
                    break
                }
                executor.submit { handle(client) }
            }
        }

        private fun handle(client: Socket) {
            client.use { connection ->
                connection.soTimeout = 10_000
                val input = connection.getInputStream()
                val requestLine = readLine(input) ?: return
                val path = requestLine.split(' ').getOrNull(1) ?: "/"
                val headers = LinkedHashMap<String, String>()
                while (true) {
                    val line = readLine(input) ?: break
                    if (line.isEmpty()) break
                    val colon = line.indexOf(':')
                    if (colon > 0) {
                        headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
                    }
                }
                val response = handler(RawRequest(path, headers))
                val status = when (response.code) {
                    200 -> "OK"
                    304 -> "Not Modified"
                    429 -> "Too Many Requests"
                    else -> "Response"
                }
                val head = StringBuilder("HTTP/1.1 ${response.code} $status\r\n")
                response.headers.forEach { (name, value) -> head.append("$name: $value\r\n") }
                if (response.code != 304) head.append("Content-Length: ${response.body.size}\r\n")
                head.append("Connection: close\r\n\r\n")
                val output = connection.getOutputStream()
                output.write(head.toString().toByteArray(Charsets.US_ASCII))
                if (response.code != 304) output.write(response.body)
                output.flush()
            }
        }

        private fun readLine(input: InputStream): String? {
            val out = ByteArrayOutputStream()
            while (true) {
                val byte = input.read()
                if (byte < 0) return if (out.size() == 0) null else out.toString("US-ASCII")
                if (byte == '\n'.code) break
                if (byte != '\r'.code) out.write(byte)
            }
            return out.toString("US-ASCII")
        }

        fun stop() {
            running = false
            try {
                socket.close()
            } catch (ignored: Exception) {
                // already closed
            }
            executor.shutdownNow()
        }
    }

    private class RecordingResponder : HttpResponder {

        private val done = CountDownLatch(1)

        @Volatile var code: Int = -1
            private set
        @Volatile var body: ByteArray? = null
            private set
        @Volatile var etag: String? = null
            private set
        @Volatile var cacheControl: String? = null
            private set
        @Volatile var failureType: Int = -1
            private set
        @Volatile var failureMessage: String? = null
            private set

        override fun onResponse(
            code: Int,
            etag: String?,
            lastModified: String?,
            cacheControl: String?,
            expires: String?,
            retryAfter: String?,
            xRateLimitReset: String?,
            body: ByteArray?,
        ) {
            this.code = code
            this.etag = etag
            this.cacheControl = cacheControl
            this.body = body
            done.countDown()
        }

        override fun handleFailure(type: Int, message: String?) {
            failureType = type
            failureMessage = message
            done.countDown()
        }

        fun await(): RecordingResponder {
            assertTrue(done.await(10, TimeUnit.SECONDS), "request did not complete in time")
            return this
        }

        fun bodyText(): String = String(assertNotNull(body), Charsets.UTF_8)
    }
}

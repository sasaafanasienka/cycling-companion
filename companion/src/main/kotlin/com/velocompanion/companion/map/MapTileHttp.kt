package com.velocompanion.companion.map

import org.maplibre.android.http.HttpRequest
import org.maplibre.android.http.HttpResponder
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadFactory
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Решение по `Cache-Control`/`Expires` провайдера (E03-REQ-41, ADR-013).
 *
 * `no-store` запрещает запись; `no-cache`/`max-age=0` пишутся, но считаются
 * устаревшими сразу и требуют перепроверки, когда сеть есть; `max-age`/`Expires`
 * задают срок свежести; без заголовков действует суточная эвристика, чтобы
 * офлайн-кэш не оставался пустым.
 */
data class CachePolicy(
    val store: Boolean,
    val expiresAtMillis: Long?,
) {
    fun isFresh(nowMillis: Long): Boolean = expiresAtMillis != null && expiresAtMillis > nowMillis
}

object HttpCachePolicy {

    const val DEFAULT_FRESH_MILLIS: Long = 24L * 60L * 60L * 1000L

    fun decide(cacheControl: String?, expires: String?, nowMillis: Long): CachePolicy {
        val directives = parseDirectives(cacheControl)
        if ("no-store" in directives.keys) {
            return CachePolicy(store = false, expiresAtMillis = null)
        }
        val maxAgeSeconds = directives["max-age"]?.toLongOrNull()
        val expiresAt = when {
            "no-cache" in directives.keys -> nowMillis
            maxAgeSeconds != null -> nowMillis + maxAgeSeconds.coerceAtLeast(0L) * 1000L
            !expires.isNullOrBlank() -> parseHttpDate(expires) ?: nowMillis
            else -> nowMillis + DEFAULT_FRESH_MILLIS
        }
        return CachePolicy(store = true, expiresAtMillis = expiresAt)
    }

    /** Разбор RFC 7234 `Cache-Control`: имена директив в нижнем регистре. */
    fun parseDirectives(header: String?): Map<String, String?> {
        if (header.isNullOrBlank()) return emptyMap()
        val out = LinkedHashMap<String, String?>()
        header.split(',').forEach { part ->
            val token = part.trim()
            if (token.isEmpty()) return@forEach
            val eq = token.indexOf('=')
            if (eq < 0) {
                out[token.lowercase()] = null
            } else {
                val name = token.substring(0, eq).trim().lowercase()
                val value = token.substring(eq + 1).trim().trim('"')
                out[name] = value
            }
        }
        return out
    }

    fun parseHttpDate(value: String): Long? = try {
        ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli()
    } catch (invalid: Exception) {
        null
    }
}

/**
 * Собственный HTTP карты `companion` (E03-REQ-25, 40..42, ADR-013).
 *
 * Устанавливается в MapLibre через `ModuleProvider.createHttpRequest()`:
 * рендерер не ходит в сеть своей встроенной реализацией, а получает этот
 * клиент. Запросы идут только через `HttpURLConnection` этого приложения
 * (`INTERNET` в манифесте), не больше двух одновременно (пул из двух потоков),
 * сначала отдаётся свежий кэш, устаревший перепроверяется через ETag/304,
 * офлайн обслуживается только кэш. `HTTP 429` провайдера — квота: она
 * защёлкивается, и новые запросы больше не уходят в сеть (E03-REQ-35).
 */
class MapTileHttpClient(
    val cache: TileCache,
    @Volatile var networkAvailable: () -> Boolean,
    @Volatile var onQuotaExceeded: (() -> Unit)? = null,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {

    private val quotaExceeded = AtomicBoolean(false)
    private val executor = Executors.newFixedThreadPool(MAX_CONCURRENT_REQUESTS, DAEMON_FACTORY)

    /** Квота провайдера уже исчерпана — сеть больше не трогаем. */
    val isQuotaExceeded: Boolean get() = quotaExceeded.get()

    /** Один экземпляр на запрос: так MapLibre может отменить именно его. */
    fun newRequest(): HttpRequest = MapTileHttpRequest(this)

    internal fun execute(
        request: MapTileHttpRequest,
        responder: HttpResponder,
        resourceUrl: String,
        dataRange: String,
        etag: String,
        modified: String,
    ) {
        if (request.isCancelled()) return
        if (quotaExceeded.get()) {
            responder.handleFailure(HttpRequest.TEMPORARY_ERROR, "provider quota exceeded")
            return
        }
        val now = clock()
        val key = TileCacheKeys.keyFor(resourceUrl)
        val cached = key?.let { cache.read(it) }
        if (!networkAvailable()) {
            // Offline: cache only, never open a socket (E03-REQ-42, 43).
            if (cached != null && dataRange.isEmpty()) {
                respondFromCache(responder, cached)
            } else {
                responder.handleFailure(HttpRequest.CONNECTION_ERROR, "offline: no cached tile")
            }
            return
        }
        if (cached != null && dataRange.isEmpty() && cached.isFresh(now)) {
            respondFromCache(responder, cached)
            return
        }

        val connection = try {
            (URL(resourceUrl).openConnection() as HttpURLConnection)
        } catch (failure: Exception) {
            fallBackOrFail(responder, cached, dataRange, failure)
            return
        }
        request.attach(connection)
        try {
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", USER_AGENT)
            connection.setRequestProperty("Accept-Encoding", "identity")
            if (dataRange.isNotEmpty()) connection.setRequestProperty("Range", dataRange)
            val validator = cached?.etag?.takeIf { it.isNotEmpty() }
                ?: etag.takeIf { it.isNotEmpty() }
            if (validator != null && dataRange.isEmpty()) {
                connection.setRequestProperty("If-None-Match", validator)
            } else {
                val modifiedSince = cached?.lastModified?.takeIf { it.isNotEmpty() }
                    ?: modified.takeIf { it.isNotEmpty() }
                if (modifiedSince != null && dataRange.isEmpty()) {
                    connection.setRequestProperty("If-Modified-Since", modifiedSince)
                }
            }

            val code = connection.responseCode
            val responseEtag = connection.getHeaderField("ETag")
            val responseModified = connection.getHeaderField("Last-Modified")
            val cacheControl = connection.getHeaderField("Cache-Control")
            val expires = connection.getHeaderField("Expires")
            val retryAfter = connection.getHeaderField("Retry-After")
            val rateLimitReset = connection.getHeaderField("x-rate-limit-reset")
            val body = if (code == HTTP_NOT_MODIFIED) {
                ByteArray(0)
            } else {
                readBody(connection, code)
            }

            if (code == HTTP_TOO_MANY_REQUESTS) {
                if (quotaExceeded.compareAndSet(false, true)) {
                    onQuotaExceeded?.invoke()
                }
            }

            if (code == HTTP_NOT_MODIFIED && cached != null && key != null && dataRange.isEmpty()) {
                // Revalidated: refresh metadata from the 304 response and answer 200.
                val policy = HttpCachePolicy.decide(cacheControl ?: cached.cacheControl, expires, now)
                val refreshed = cached.copy(
                    etag = responseEtag ?: cached.etag,
                    lastModified = responseModified ?: cached.lastModified,
                    cacheControl = cacheControl ?: cached.cacheControl,
                    expiresAtMillis = policy.expiresAtMillis,
                )
                if (policy.store) cache.write(key, refreshed)
                responder.onResponse(
                    200,
                    refreshed.etag,
                    refreshed.lastModified,
                    refreshed.cacheControl,
                    expires,
                    null,
                    null,
                    refreshed.body,
                )
                return
            }

            if (code in 200..299 && key != null && dataRange.isEmpty()) {
                val policy = HttpCachePolicy.decide(cacheControl, expires, now)
                if (policy.store) {
                    cache.write(
                        key,
                        CachedTile(
                            key = key,
                            body = body,
                            etag = responseEtag,
                            lastModified = responseModified,
                            cacheControl = cacheControl,
                            expiresAtMillis = policy.expiresAtMillis,
                        ),
                    )
                }
            }
            if (!request.isCancelled()) {
                responder.onResponse(
                    code,
                    responseEtag,
                    responseModified,
                    cacheControl,
                    expires,
                    retryAfter,
                    rateLimitReset,
                    body,
                )
            }
        } catch (failure: Exception) {
            if (!request.isCancelled()) {
                fallBackOrFail(responder, cached, dataRange, failure)
            }
        } finally {
            request.detach(connection)
            connection.disconnect()
        }
    }

    private fun fallBackOrFail(
        responder: HttpResponder,
        cached: CachedTile?,
        dataRange: String,
        failure: Exception,
    ) {
        if (cached != null && dataRange.isEmpty()) {
            // A failed network revalidation falls back to the retained tile, so a
            // transient provider error does not blank an already cached map.
            respondFromCache(responder, cached)
        } else {
            val type = if (failure is IOException) {
                HttpRequest.CONNECTION_ERROR
            } else {
                HttpRequest.PERMANENT_ERROR
            }
            responder.handleFailure(type, failure.message ?: failure.javaClass.simpleName)
        }
    }

    private fun respondFromCache(responder: HttpResponder, cached: CachedTile) {
        responder.onResponse(
            200,
            cached.etag,
            cached.lastModified,
            cached.cacheControl,
            null,
            null,
            null,
            cached.body,
        )
    }

    private fun readBody(connection: HttpURLConnection, code: Int): ByteArray {
        val stream: InputStream? = if (code in 200..299) {
            connection.inputStream
        } else {
            connection.errorStream
        }
        if (stream == null) return ByteArray(0)
        stream.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                out.write(buffer, 0, read)
            }
            return out.toByteArray()
        }
    }

    /** Остановить пул (в приложении живёт до конца процесса). */
    fun shutdown() {
        executor.shutdownNow()
    }

    internal fun <T> submit(task: () -> T): Future<T>? = try {
        executor.submit(task)
    } catch (rejected: RejectedExecutionException) {
        null
    }

    companion object {
        /** Максимум одновременных tile-запросов (E03-REQ-40, ADR-013). */
        const val MAX_CONCURRENT_REQUESTS: Int = 2

        private const val CONNECT_TIMEOUT_MS: Int = 10_000
        private const val READ_TIMEOUT_MS: Int = 15_000
        private const val HTTP_NOT_MODIFIED: Int = 304
        private const val HTTP_TOO_MANY_REQUESTS: Int = 429
        private const val USER_AGENT: String = "Velocompanion/companion map"

        private val DAEMON_FACTORY = ThreadFactory { runnable ->
            Thread(runnable, "velo-map-http").apply { isDaemon = true }
        }
    }
}

/**
 * Один запрос MapLibre поверх [MapTileHttpClient]. Сеть и кэш решает клиент;
 * этот класс только держит связь/будущее для отмены рендерером.
 */
internal class MapTileHttpRequest(private val client: MapTileHttpClient) : HttpRequest {

    @Volatile private var future: Future<*>? = null
    @Volatile private var connection: HttpURLConnection? = null
    @Volatile private var cancelled: Boolean = false

    override fun executeRequest(
        httpRequest: HttpResponder,
        nativePtr: Long,
        resourceUrl: String?,
        dataRange: String?,
        etag: String?,
        modified: String?,
        offlineUsage: Boolean,
    ) {
        if (cancelled) {
            httpRequest.handleFailure(HttpRequest.CONNECTION_ERROR, "cancelled")
            return
        }
        val url = resourceUrl ?: run {
            httpRequest.handleFailure(HttpRequest.PERMANENT_ERROR, "missing resource url")
            return
        }
        future = client.submit {
            client.execute(
                request = this,
                responder = httpRequest,
                resourceUrl = url,
                dataRange = dataRange ?: "",
                etag = etag ?: "",
                modified = modified ?: "",
            )
        }
        if (future == null) {
            httpRequest.handleFailure(HttpRequest.TEMPORARY_ERROR, "http executor stopped")
        }
    }

    override fun cancelRequest() {
        cancelled = true
        future?.cancel(true)
        connection?.disconnect()
    }

    fun isCancelled(): Boolean = cancelled

    fun attach(connection: HttpURLConnection) {
        this.connection = connection
        if (cancelled) connection.disconnect()
    }

    fun detach(connection: HttpURLConnection) {
        if (this.connection === connection) this.connection = null
    }
}

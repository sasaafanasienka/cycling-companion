package com.velocompanion.companion.map

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Ответ провайдера, сохранённый в файловом кэше (E03-REQ-38..42, ADR-013).
 *
 * Метaданные (ETag, Last-Modified, Cache-Control, срок свежести) лежат в том же
 * файле перед телом, поэтому кэш не заводит базу данных: ключи — имена файлов.
 */
data class CachedTile(
    val key: String,
    val body: ByteArray,
    val etag: String?,
    val lastModified: String?,
    val cacheControl: String?,
    val expiresAtMillis: Long?,
) {

    /** Свежесть по `Cache-Control`/`Expires`: до срока ответ можно отдать без сети. */
    fun isFresh(nowMillis: Long): Boolean =
        expiresAtMillis != null && expiresAtMillis > nowMillis

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CachedTile) return false
        return key == other.key &&
            body.contentEquals(other.body) &&
            etag == other.etag &&
            lastModified == other.lastModified &&
            cacheControl == other.cacheControl &&
            expiresAtMillis == other.expiresAtMillis
    }

    override fun hashCode(): Int {
        var result = key.hashCode()
        result = 31 * result + body.contentHashCode()
        result = 31 * result + (etag?.hashCode() ?: 0)
        result = 31 * result + (lastModified?.hashCode() ?: 0)
        result = 31 * result + (cacheControl?.hashCode() ?: 0)
        result = 31 * result + (expiresAtMillis?.hashCode() ?: 0)
        return result
    }
}

/**
 * Дисковый LRU-кэш тайлов, глифов и спрайтов (E03-REQ-38, 39, ADR-013).
 *
 * Только файлы: ключ `tiles/z/x/y` (или `glyphs/<font>/<range>`,
 * `sprites/...`) превращается в путь из сегментов, без Room/SQLite. Лимит по
 * умолчанию 200 МБ; перед записью освобождается место удалением самых старых
 * по обращению файлов, поэтому суммарный размер каталога не превышает лимит.
 * Обращение обновляет время файла — это и есть LRU-порядок.
 */
class TileCache(
    private val directory: File,
    val maxBytes: Long = MapStyleConfig.CACHE_LIMIT_MB * 1024L * 1024L,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {

    init {
        require(maxBytes > 0) { "cache limit must be positive" }
        directory.mkdirs()
    }

    /** Файл ключа; недопустимый ключ (пустой сегмент, `..`, абсолютный путь) отклоняется. */
    fun fileFor(key: String): File {
        val segments = key.split('/')
        require(key.isNotEmpty() && segments.all { isValidSegment(it) }) { "invalid cache key: $key" }
        var target = directory
        segments.forEach { target = File(target, it) }
        return target
    }

    /** Прочитать запись и отметить её как недавно использованную. */
    fun read(key: String): CachedTile? {
        val file = try {
            fileFor(key)
        } catch (invalid: IllegalArgumentException) {
            return null
        }
        if (!file.isFile) return null
        val decoded = try {
            decode(file.readBytes())
        } catch (broken: Exception) {
            // Damaged or truncated entry: drop it instead of serving garbage.
            file.delete()
            return null
        } ?: return null
        file.setLastModified(clock())
        return decoded.copy(key = key)
    }

    /**
     * Записать ответ; `false` — запись не помещается в лимит или запрещена
     * вызывающим (например, `Cache-Control: no-store` не доходит до записи).
     */
    fun write(key: String, tile: CachedTile): Boolean {
        val file = try {
            fileFor(key)
        } catch (invalid: IllegalArgumentException) {
            return false
        }
        val encoded = encode(tile.copy(key = key))
        if (encoded.size.toLong() > maxBytes) return false
        evictFor(encoded.size.toLong(), protectedKey = key)
        file.parentFile?.mkdirs()
        val temp = File(file.parentFile, file.name + ".tmp")
        return try {
            temp.writeBytes(encoded)
            Files.move(
                temp.toPath(),
                file.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
            )
            file.setLastModified(clock())
            true
        } catch (failure: Exception) {
            temp.delete()
            false
        }
    }

    /** Суммарный размер всех файлов кэша в байтах (без временных). */
    fun sizeBytes(): Long = files().sumOf { it.length() }

    /** Ключи всех записей (пути относительно каталога). */
    fun keys(): List<String> = files().map { it.relativeTo(directory).invariantSeparatorsPath }

    /** Полная очистка (например, смена лимита/провайдера). */
    fun clear() {
        files().forEach { it.delete() }
    }

    private fun evictFor(incomingBytes: Long, protectedKey: String) {
        var total = sizeBytes()
        if (total + incomingBytes <= maxBytes) return
        val protectedFile = fileFor(protectedKey)
        files()
            .filter { it != protectedFile }
            .sortedWith(compareBy<File> { it.lastModified() }.thenBy { it.relativeTo(directory).invariantSeparatorsPath })
            .forEach { old ->
                if (total + incomingBytes <= maxBytes) return
                total -= old.length()
                old.delete()
                pruneEmptyParents(old.parentFile)
            }
    }

    private fun pruneEmptyParents(start: File?) {
        var current = start
        while (current != null && current != directory && current.isDirectory && current.list().isNullOrEmpty()) {
            current.delete()
            current = current.parentFile
        }
    }

    private fun files(): List<File> =
        directory.walkTopDown().filter { it.isFile && !it.name.endsWith(".tmp") }.toList()

    private fun encode(tile: CachedTile): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.writeInt(MAGIC)
            out.writeLong(tile.expiresAtMillis ?: NO_EXPIRY)
            out.writeUtf8OrEmpty(tile.etag)
            out.writeUtf8OrEmpty(tile.lastModified)
            out.writeUtf8OrEmpty(tile.cacheControl)
            out.writeInt(tile.body.size)
            out.write(tile.body)
        }
        return bytes.toByteArray()
    }

    private fun decode(raw: ByteArray): CachedTile? {
        DataInputStream(ByteArrayInputStream(raw)).use { input ->
            if (input.readInt() != MAGIC) return null
            val expires = input.readLong().let { if (it == NO_EXPIRY) null else it }
            val etag = input.readUtf8OrNull()
            val lastModified = input.readUtf8OrNull()
            val cacheControl = input.readUtf8OrNull()
            val length = input.readInt()
            if (length < 0 || length > raw.size) return null
            val body = ByteArray(length)
            input.readFully(body)
            return CachedTile(
                key = "",
                body = body,
                etag = etag,
                lastModified = lastModified,
                cacheControl = cacheControl,
                expiresAtMillis = expires,
            )
        }
    }

    private fun DataOutputStream.writeUtf8OrEmpty(value: String?) {
        writeBoolean(value != null)
        if (value != null) writeUTF(value)
    }

    private fun DataInputStream.readUtf8OrNull(): String? = if (readBoolean()) readUTF() else null

    companion object {
        private const val MAGIC: Int = 0x56454C4F // "VELO"
        private const val NO_EXPIRY: Long = Long.MIN_VALUE
        private const val MAX_SEGMENT_LENGTH: Int = 96

        private fun isValidSegment(segment: String): Boolean =
            segment.isNotEmpty() &&
                segment.length <= MAX_SEGMENT_LENGTH &&
                segment != "." &&
                segment != ".." &&
                segment.all { it.isLetterOrDigit() || it == '.' || it == '_' || it == '-' }

        private fun sanitize(segment: String): String {
            val cleaned = segment.map { ch ->
                if (ch.isLetterOrDigit() || ch == '.' || ch == '_' || ch == '-') ch else '_'
            }.joinToString("").trim('.')
            return cleaned.ifEmpty { "_" }.take(MAX_SEGMENT_LENGTH)
        }
    }
}

/**
 * Ключи файлов кэша из URL провайдера (E03-REQ-39): тайлы адресуются `z/x/y`,
 * глифы — `glyphs/<fontstack>/<range>`, спрайты — `sprites/...`. Стилевой JSON и
 * TileJSON не кладутся в этот кэш: они перепроверяются у провайдера, а тайлы
 * остаются доступны офлайн из своих файлов.
 */
object TileCacheKeys {

    fun keyFor(url: String): String? {
        val uri = try {
            URI(url)
        } catch (invalid: Exception) {
            return null
        }
        val segments = uri.path?.split('/')?.filter { it.isNotEmpty() } ?: return null
        if (segments.size >= 3) {
            val z = segments[segments.size - 3]
            val x = segments[segments.size - 2]
            val y = segments.last().substringBefore('.')
            if (z.all { it.isDigit() } && x.all { it.isDigit() } && y.all { it.isDigit() }) {
                return "tiles/$z/$x/$y"
            }
        }
        val path = uri.path ?: return null
        return when {
            path.contains("/font/") || path.contains("/fonts/") -> {
                if (segments.size < 2) return null
                val font = sanitizeKeySegment(segments[segments.size - 2])
                val range = sanitizeKeySegment(segments.last().substringBefore('.'))
                "glyphs/$font/$range"
            }

            path.contains("/sprite") -> {
                if (segments.isEmpty()) return null
                val host = sanitizeKeySegment(uri.host ?: "provider")
                val tail = segments.takeLast(3).joinToString("/") { sanitizeKeySegment(it) }
                "sprites/$host/$tail"
            }

            else -> null
        }
    }

    private fun sanitizeKeySegment(segment: String): String {
        val cleaned = segment.map { ch ->
            if (ch.isLetterOrDigit() || ch == '.' || ch == '_' || ch == '-') ch else '_'
        }.joinToString("").trim('.')
        return cleaned.ifEmpty { "_" }.take(96)
    }
}

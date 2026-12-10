package com.velocompanion.protocol

import com.velocompanion.protocol.payload.MediaMetadataPayload
import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * `SCHEMA-v1.md` — канонический реестр, и он обязан совпадать с `FrameType` не
 * только кодами, но и размерами (E01-REQ-17). Тест читает документ, а не
 * константы рядом с кодом.
 */
class SchemaRegistryTest {

    private val registryRow = Regex("""^\|\s*`(0x[0-9A-F]{2})`\s*\|\s*`([a-z_]+)`\s*\|\s*([^|]+?)\s*\|\s*([^|]+?)\s*\|""")
    private val sectionHeading = Regex("""^###\s*`([a-z_]+)`\s*\((0x[0-9A-F]{2})\)\s*—\s*(.+)$""")
    private val exactBytes = Regex("""ровно\s+(\d+)\s+байт""")
    private val maxBytes = Regex("""≤\s*(\d+)\s+байт""")
    // В колонке реестра единицы не пишутся: «ровно 20», «bulk ≤ 180».
    private val exactRowBytes = Regex("""ровно\s+(\d+)""")
    private val maxRowBytes = Regex("""≤\s*(\d+)""")
    private val payloadRange = Regex("""payload\s+(\d+)…(\d+)""")
    private val payloadSingle = Regex("""payload\s+(\d+)""")
    private val maxForm = Regex("""максимальная форма\s+(\d+)\s*\(payload\s+(\d+)\)""")

    @Test
    fun `schema lists exactly thirteen types with registry codes and sizes`() {
        val rows = readLines().mapNotNull { line ->
            registryRow.find(line)?.let { match ->
                RegistryRow(
                    code = match.groupValues[1].removePrefix("0x").toInt(16),
                    name = match.groupValues[2],
                    sizeText = match.groupValues[4],
                )
            }
        }
        assertEquals(13, rows.size, "SCHEMA-v1.md должен перечислять ровно тринадцать типов")
        assertEquals(13, rows.map { it.code }.distinct().size, "коды типов уникальны")
        assertEquals(13, rows.map { it.name }.distinct().size, "имена типов уникальны")

        rows.forEach { row ->
            val type = assertNotNull(FrameType.fromCode(row.code), "код ${row.code} в кодеке")
            assertEquals(type.wireName, row.name, "имя типа ${row.code}")
            val exact = exactRowBytes.find(row.sizeText)?.groupValues?.get(1)?.toInt()
            val max = maxRowBytes.find(row.sizeText)?.groupValues?.get(1)?.toInt()
            if (type.fixedFrameBytes != null) {
                assertEquals(type.fixedFrameBytes, exact, "точная длина ${type.wireName}")
            } else {
                assertEquals(type.maxFrameBytes, max, "максимум ${type.wireName}")
            }
        }
    }

    @Test
    fun `per type sections declare the same frame and payload sizes as the code`() {
        val sections = readLines().mapNotNull { line ->
            sectionHeading.find(line)?.let { match ->
                Section(
                    name = match.groupValues[1],
                    code = match.groupValues[2].removePrefix("0x").toInt(16),
                    text = match.groupValues[3],
                )
            }
        }
        assertEquals(13, sections.size, "у каждого типа своя секция с размером")

        sections.forEach { section ->
            val type = assertNotNull(FrameType.fromCode(section.code), "код ${section.code}")
            assertEquals(type.wireName, section.name, "секция ${section.name}")
            val frameExact = exactBytes.find(section.text)?.groupValues?.get(1)?.toInt()
            val frameMax = maxBytes.find(section.text)?.groupValues?.get(1)?.toInt()
            if (type.fixedFrameBytes != null) {
                assertEquals(type.fixedFrameBytes, frameExact, "размер кадра ${type.wireName}")
                val payload = payloadSingle.find(section.text)?.groupValues?.get(1)?.toInt()
                assertEquals(type.fixedFrameBytes - FrameType.FRAME_HEADER_BYTES, payload, "payload ${type.wireName}")
            } else {
                assertEquals(type.maxFrameBytes, frameMax, "потолок кадра ${type.wireName}")
                val range = payloadRange.find(section.text)
                if (range != null) {
                    assertEquals(
                        type.maxPayloadBytes,
                        range.groupValues[2].toInt(),
                        "максимальный payload ${type.wireName}",
                    )
                }
                val maxFormMatch = maxForm.find(section.text)
                if (maxFormMatch != null) {
                    val frame = maxFormMatch.groupValues[1].toInt()
                    val payload = maxFormMatch.groupValues[2].toInt()
                    assertEquals(frame, payload + FrameType.FRAME_HEADER_BYTES, "арифметика максимальной формы ${type.wireName}")
                    assertTrue(frame <= type.maxFrameBytes, "максимальная форма не выше потолка ${type.wireName}")
                }
            }
        }

        val media = FrameType.MEDIA_METADATA
        assertEquals(136, MediaMetadataPayload.MAX_FRAME_BYTES, "ADR-008: 48/48/32 → 136")
        assertEquals(132, MediaMetadataPayload.MAX_PAYLOAD_BYTES)
        assertEquals(media.maxFrameBytes, 180, "потолок типа остаётся контрактным 180")
    }

    @Test
    fun `documented truncation and fragment rules are present`() {
        val text = readText()
        assertTrue(text.contains("attPayload − 6"), "чанк фрагмента описан")
        assertTrue(text.contains("Максимум 16 фрагментов"), "потолок фрагментов описан")
        assertTrue(text.contains("400 мс"), "таймаут сборки описан")
        assertTrue(text.contains("TRUNCATED"), "бит обрезки описан")
        assertTrue(text.contains("bad_fragment"), "счётчик невалидного фрагмента описан")
        assertTrue(text.contains("player` ≤ 48"), "лимит player из ADR-008")
        assertTrue(text.contains("title` ≤ 48"), "лимит title из ADR-008")
        assertTrue(text.contains("artist` ≤ 32"), "лимит artist из ADR-008")
    }

    private fun schemaFile(): File {
        val candidates = listOf(
            File("SCHEMA-v1.md"),
            File("../protocol/SCHEMA-v1.md"),
            File("protocol/SCHEMA-v1.md"),
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("SCHEMA-v1.md не найден; рабочий каталог: ${File(".").absolutePath}")
    }

    private fun readText(): String = schemaFile().readText()

    private fun readLines(): List<String> = schemaFile().readLines()

    private data class RegistryRow(val code: Int, val name: String, val sizeText: String)

    private data class Section(val name: String, val code: Int, val text: String)
}

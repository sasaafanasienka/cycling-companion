package com.velocompanion.protocol

import com.velocompanion.protocol.payload.MediaMetadataPayload
import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * `SCHEMA-v2.md` is the canonical registry and must match `FrameType` not only
 * by code but also by size. The test reads the document, not constants next to
 * the code: a layout change that forgets the schema fails here.
 */
class SchemaRegistryTest {

    private val registryRow = Regex("""^\|\s*`(0x[0-9A-F]{2})`\s*\|\s*`([a-z_]+)`\s*\|\s*([^|]+?)\s*\|\s*([^|]+?)\s*\|""")
    private val sectionHeading = Regex("""^###\s*`([a-z_]+)`\s*\((0x[0-9A-F]{2})\)\s*—\s*(.+)$""")
    private val exactRowBytes = Regex("""exactly\s+(\d+)""")
    private val maxRowBytes = Regex("""bulk\s*≤\s*(\d+)""")
    private val plainRowBytes = Regex("""^(\d+)$""")
    private val exactSectionBytes = Regex("""(\d+)\s+bytes""")
    private val maxSectionBytes = Regex("""bulk\s*≤\s*(\d+)\s+bytes""")

    @Test
    fun `schema lists exactly eleven types with registry codes and sizes`() {
        val rows = registryRows()
        assertEquals(11, rows.size, "SCHEMA-v2.md must list exactly eleven types")
        assertEquals(11, rows.map { it.code }.distinct().size, "type codes are unique")
        assertEquals(11, rows.map { it.name }.distinct().size, "type names are unique")

        rows.forEach { row ->
            val type = assertNotNull(FrameType.fromCode(row.code), "code ${row.code} is in the codec")
            assertEquals(type.wireName, row.name, "type name ${row.code}")
            val exact = exactRowBytes.find(row.sizeText)?.groupValues?.get(1)?.toInt()
                ?: plainRowBytes.find(row.sizeText.trim())?.groupValues?.get(1)?.toInt()
            val max = maxRowBytes.find(row.sizeText)?.groupValues?.get(1)?.toInt()
            if (type.fixedFrameBytes != null) {
                assertEquals(type.fixedFrameBytes, exact, "exact length of ${type.wireName}")
            } else {
                assertEquals(type.maxFrameBytes, max, "maximum of ${type.wireName}")
            }
        }
    }

    @Test
    fun `per type sections declare the same frame sizes as the code`() {
        val sections = readLines().mapNotNull { line ->
            sectionHeading.find(line)?.let { match ->
                Section(
                    name = match.groupValues[1],
                    code = match.groupValues[2].removePrefix("0x").toInt(16),
                    text = match.groupValues[3],
                )
            }
        }
        assertEquals(11, sections.size, "every type has its own section with a size")

        sections.forEach { section ->
            val type = assertNotNull(FrameType.fromCode(section.code), "code ${section.code}")
            assertEquals(type.wireName, section.name, "section ${section.name}")
            if (type.fixedFrameBytes != null) {
                val declared = exactSectionBytes.find(section.text)?.groupValues?.get(1)?.toInt()
                assertEquals(type.fixedFrameBytes, declared, "frame size of ${type.wireName}")
            } else {
                val declared = maxSectionBytes.find(section.text)?.groupValues?.get(1)?.toInt()
                assertEquals(type.maxFrameBytes, declared, "frame ceiling of ${type.wireName}")
            }
        }

        val media = FrameType.MEDIA_METADATA
        assertEquals(136, MediaMetadataPayload.MAX_FRAME_BYTES, "ADR-008: 48/48/32 → 136")
        assertEquals(132, MediaMetadataPayload.MAX_PAYLOAD_BYTES)
        assertEquals(media.maxFrameBytes, 180, "the type ceiling stays contractually 180")
    }

    @Test
    fun `pairing frames are gone and their type bytes stay retired`() {
        val rows = registryRows()
        assertTrue(rows.none { it.name.startsWith("pair_") }, "no pairing frame is in the registry")
        FrameType.RETIRED_CODES.forEach { code ->
            assertTrue(rows.none { it.code == code }, "0x${code.toString(16)} is not a live row")
            assertEquals(null, FrameType.fromCode(code), "0x${code.toString(16)} is not in the codec")
        }
        val text = readText()
        assertTrue(text.contains("0x30..0x32"), "the document names the retired type bytes")
        assertTrue(text.contains("0x20"), "the document names the v2.0 wire byte")
        assertTrue(text.contains("0x21"), "the document names the v2.1 wire byte")
        assertTrue(text.contains("Registry (11 types)"), "the document names the eleven-type registry")
        assertTrue(text.contains("ride_session"), "the document names the v2.1 frame")
    }

    @Test
    fun `retired type bytes are exactly 0x30 to 0x32 and stay absent`() {
        val retired = setOf(0x30, 0x31, 0x32)
        assertEquals(retired, FrameType.RETIRED_CODES, "the retired set is pinned literally")
        val live = FrameType.entries.map { it.code }.toSet()
        val rows = registryRows().map { it.code }.toSet()
        retired.forEach { code ->
            assertTrue(code !in live, "0x${code.toString(16)} is not a live type")
            assertTrue(code !in rows, "0x${code.toString(16)} has no registry row")
            assertEquals(null, FrameType.fromCode(code), "0x${code.toString(16)} never decodes")
        }
    }

    @Test
    fun `documented truncation fragment and identity rules are present`() {
        val text = readText()
        assertTrue(text.contains("attPayload − 6"), "the fragment chunk is described")
        assertTrue(text.contains("At most 16 fragments"), "the fragment ceiling is described")
        assertTrue(text.contains("400 ms"), "the reassembly timeout is described")
        assertTrue(text.contains("TRUNCATED"), "the truncation bit is described")
        assertTrue(text.contains("bad_fragment"), "the invalid-fragment counter is described")
        assertTrue(text.contains("player` ≤ 48"), "the player limit from ADR-008")
        assertTrue(text.contains("title` ≤ 48"), "the title limit from ADR-008")
        assertTrue(text.contains("artist` ≤ 32"), "the artist limit from ADR-008")
        assertTrue(text.contains("peer-identity-mismatch"), "ack status 5 is described")
        assertTrue(text.contains("no in-app key, no PIN"), "the system bond is the only ceremony")
    }

    private fun registryRows(): List<RegistryRow> = readLines().mapNotNull { line ->
        registryRow.find(line)?.let { match ->
            RegistryRow(
                code = match.groupValues[1].removePrefix("0x").toInt(16),
                name = match.groupValues[2],
                sizeText = match.groupValues[4],
            )
        }
    }

    private fun schemaFile(): File {
        val candidates = listOf(
            File("SCHEMA-v2.md"),
            File("../protocol/SCHEMA-v2.md"),
            File("protocol/SCHEMA-v2.md"),
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("SCHEMA-v2.md not found; working directory: ${File(".").absolutePath}")
    }

    private fun readText(): String = schemaFile().readText()

    private fun readLines(): List<String> = schemaFile().readLines()

    private data class RegistryRow(val code: Int, val name: String, val sizeText: String)

    private data class Section(val name: String, val code: Int, val text: String)
}

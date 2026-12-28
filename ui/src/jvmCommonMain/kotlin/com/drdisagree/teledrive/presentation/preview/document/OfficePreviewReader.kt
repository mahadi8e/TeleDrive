package com.drdisagree.teledrive.presentation.preview.document

import com.drdisagree.teledrive.presentation.preview.PreviewContent
import org.w3c.dom.Element
import org.xml.sax.SAXException
import java.io.File
import java.util.zip.ZipFile
import javax.xml.parsers.DocumentBuilderFactory

/** Read-only, bounded previews. Never extract package paths or execute embedded content. */
internal object OfficePreviewReader {
    private const val PART_LIMIT = 4 * 1024 * 1024
    private const val TOTAL_LIMIT = 24 * 1024 * 1024
    private const val TEXT_LIMIT = 256 * 1024
    private const val SHEET_LIMIT = 16
    private const val ROW_LIMIT = 1000
    private const val COLUMN_LIMIT = 100
    private const val CELL_LIMIT = 50_000
    private const val SLIDE_LIMIT = 100

    fun read(file: File, format: DocumentFormat): PreviewContent = ZipFile(file).use { zip ->
        val parts = Parts(zip)
        when (format) {
            DocumentFormat.DOCX -> text(parts.xml("word/document.xml").elements("p").map { it.words() })
            DocumentFormat.ODT -> text(parts.xml("content.xml").elements("p").map { it.textContent })
            DocumentFormat.PPTX -> {
                val names = zip.entries().asSequence().map { it.name }
                    .filter { it.matches(Regex("ppt/slides/slide[0-9]+\\.xml")) }
                    .sortedBy { it.substringAfterLast("slide").substringBefore(".").toIntOrNull() ?: Int.MAX_VALUE }
                    .toList()
                require(names.isNotEmpty())
                text(names.take(SLIDE_LIMIT).asSequence().flatMapIndexed { index, name ->
                    sequenceOf("Slide ${index + 1}") + parts.xml(name).elements("p").map { it.words() }
                }, names.size > SLIDE_LIMIT)
            }
            DocumentFormat.ODP -> {
                val pages = parts.xml("content.xml").elements("page").toList()
                text(pages.take(SLIDE_LIMIT).asSequence().flatMapIndexed { index, page ->
                    sequenceOf("Slide ${index + 1}") + page.elements("p").map { it.textContent }
                }, pages.size > SLIDE_LIMIT)
            }
            DocumentFormat.XLSX -> sheets(xlsx(parts))
            DocumentFormat.ODS -> sheets(ods(parts))
            else -> PreviewContent.OpenExternally(file.absolutePath)
        }
    }

    private fun text(lines: Sequence<String>, alreadyTruncated: Boolean = false): PreviewContent {
        val out = StringBuilder()
        var truncated = alreadyTruncated
        for (line in lines) {
            if (line.isBlank()) continue
            val remaining = TEXT_LIMIT - out.length
            if (remaining <= 0) { truncated = true; break }
            if (line.length + 1 > remaining) {
                out.append(line.take(remaining))
                truncated = true
                break
            }
            out.append(line).append('\n')
        }
        require(out.isNotBlank())
        return PreviewContent.PlainText(out.toString().trimEnd(), truncated)
    }

    private fun sheets(sheets: List<SheetContent>): PreviewContent {
        require(sheets.any { sheet -> sheet.rows.any { row -> row.any(String::isNotBlank) } })
        return PreviewContent.Spreadsheet(sheets)
    }

    private fun xlsx(parts: Parts): List<SheetContent> {
        val strings = if (parts.has("xl/sharedStrings.xml")) {
            parts.xml("xl/sharedStrings.xml").elements("si").take(20_000)
                .map { it.words().take(DocumentLimits.MAX_CELL_CHARS) }.toList()
        } else emptyList()
        val rels = parts.xml("xl/_rels/workbook.xml.rels").elements("Relationship")
            .filter { it.getAttribute("TargetMode") != "External" }
            .associate { it.getAttribute("Id") to it.getAttribute("Target") }
        val definitions = parts.xml("xl/workbook.xml").elements("sheet").toList()
        var cellsLeft = CELL_LIMIT
        return definitions.take(SHEET_LIMIT).mapIndexed { index, sheet ->
            val id = sheet.getAttributeNS("http://schemas.openxmlformats.org/officeDocument/2006/relationships", "id")
                .ifBlank { sheet.getAttribute("r:id") }
            val target = rels[id] ?: error("Missing worksheet")
            val name = if (target.startsWith("/")) target.trimStart('/') else "xl/$target"
            require(name.startsWith("xl/worksheets/") && name.split('/').none { it == ".." || it == "." })
            val rows = mutableListOf<List<String>>()
            var truncated = definitions.size > SHEET_LIMIT
            for (row in parts.xml(name).elements("row")) {
                if (rows.size >= ROW_LIMIT || cellsLeft <= 0) { truncated = true; break }
                val rowNumber = row.getAttribute("r").toIntOrNull() ?: (rows.size + 1)
                if (rowNumber > ROW_LIMIT) { truncated = true; break }
                while (rows.size < rowNumber - 1) rows.add(emptyList())
                val values = mutableListOf<String>()
                for (cell in row.elements("c")) {
                    if (cellsLeft <= 0) { truncated = true; break }
                    val ref = cell.getAttribute("r")
                    val col = column(ref) ?: values.size
                    if (col !in 0 until COLUMN_LIMIT) { truncated = true; continue }
                    while (values.size <= col) values.add("")
                    val v = cell.elements("v").firstOrNull()?.textContent.orEmpty()
                    val value = when (cell.getAttribute("t")) {
                        "s" -> strings.getOrNull(v.toIntOrNull() ?: -1).orEmpty()
                        "inlineStr" -> cell.words()
                        "b" -> when(v) { "1" -> "TRUE"; "0" -> "FALSE"; else -> v }
                        else -> v
                    }
                    if (value.length > DocumentLimits.MAX_CELL_CHARS) truncated = true
                    values[col] = value.take(DocumentLimits.MAX_CELL_CHARS)
                    cellsLeft--
                }
                rows.add(values)
            }
            SheetContent(sheet.getAttribute("name").ifBlank { "Sheet ${index + 1}" }, rows, truncated)
        }
    }

    private fun column(ref: String): Int? {
        val letters = ref.takeWhile { it in 'A'..'Z' }
        if (letters.isEmpty()) return null
        if (letters.length > 3) return Int.MAX_VALUE
        return letters.fold(0) { n, c -> n * 26 + (c - 'A' + 1) } - 1
    }

    private fun ods(parts: Parts): List<SheetContent> {
        val tables = parts.xml("content.xml").elements("table").toList()
        var cellsLeft = CELL_LIMIT
        return tables.take(SHEET_LIMIT).mapIndexed { index, table ->
            val rows = mutableListOf<List<String>>()
            var truncated = tables.size > SHEET_LIMIT
            for (row in table.elements("table-row")) {
                if (rows.size >= ROW_LIMIT || cellsLeft <= 0) { truncated = true; break }
                val values = mutableListOf<String>()
                for (cell in row.elements("table-cell")) {
                    val repetitions = cell.getAttribute("table:number-columns-repeated").toIntOrNull()?.coerceAtLeast(1) ?: 1
                    val count = minOf(repetitions, COLUMN_LIMIT - values.size, cellsLeft)
                    if (count < repetitions) truncated = true
                    if (count <= 0) break
                    val v = cell.elements("p").joinToString("\n") { it.textContent }
                        .ifBlank { cell.getAttribute("office:value") }
                    if (v.length > DocumentLimits.MAX_CELL_CHARS) truncated = true
                    repeat(count) { values.add(v.take(DocumentLimits.MAX_CELL_CHARS)) }
                    cellsLeft -= count
                }
                val repetitions = row.getAttribute("table:number-rows-repeated").toIntOrNull()?.coerceAtLeast(1) ?: 1
                val count = minOf(repetitions, ROW_LIMIT - rows.size, if (values.isEmpty()) ROW_LIMIT else 1 + cellsLeft / values.size)
                if (count < repetitions) truncated = true
                repeat(count) { rows.add(values.toList()) }
                cellsLeft -= (count - 1).coerceAtLeast(0) * values.size
            }
            SheetContent(table.getAttribute("table:name").ifBlank { "Sheet ${index + 1}" }, rows, truncated)
        }
    }

    private fun Element.elements(name: String): Sequence<Element> {
        val nodes = getElementsByTagNameNS("*", name)
        return (0 until nodes.length).asSequence().map { nodes.item(it) as Element }
    }

    private fun Element.words(): String = elements("t").joinToString("") { it.textContent }

    private class Parts(private val zip: ZipFile) {
        private var remaining = TOTAL_LIMIT
        fun has(name: String) = zip.getEntry(name) != null

        fun xml(name: String): Element {
            val entry = zip.getEntry(name) ?: error("Missing document part")
            require(entry.size in 0L..minOf(PART_LIMIT, remaining).toLong())
            val bytes = zip.getInputStream(entry).use { input ->
                val result = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    require(result.size() + n <= PART_LIMIT && result.size() + n <= remaining)
                    result.write(buffer, 0, n)
                }
                result.toByteArray()
            }
            remaining -= bytes.size
            // Check the actual bounded bytes as well as parser features, including UTF-16 XML.
            require(!bytes.toString(Charsets.ISO_8859_1).replace("\u0000", "").contains("<!DOCTYPE"))
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                isExpandEntityReferences = false
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
                runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
                runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
                runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
            }
            val builder = factory.newDocumentBuilder()
            builder.setEntityResolver { _, _ -> throw SAXException("External entities are not allowed") }
            return bytes.inputStream().use { builder.parse(it).documentElement }
        }
    }
}

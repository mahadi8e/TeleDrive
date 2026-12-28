package com.drdisagree.teledrive.presentation.preview

import com.drdisagree.teledrive.core.files.MimeTypes
import com.drdisagree.teledrive.presentation.preview.document.DocumentFormat
import com.drdisagree.teledrive.presentation.preview.document.OfficePreviewReader
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.*
import org.junit.Test

class ExtendedFormatPreviewTest {
    @Test fun wordTextPreview() = withZip(".docx", mapOf(
        "word/document.xml" to """<w:document xmlns:w="urn:word"><w:body>
          <w:p><w:r><w:t>Hello </w:t></w:r><w:r><w:t>world</w:t></w:r></w:p>
          <w:p><w:r><w:t>Second line</w:t></w:r></w:p></w:body></w:document>"""
    )) { file ->
        val result = OfficePreviewReader.read(file, DocumentFormat.DOCX) as PreviewContent.PlainText
        assertEquals("Hello world\nSecond line", result.text)
        assertFalse(result.truncated)
    }

    @Test fun excelValuesAndGaps() = withZip(".xlsx", mapOf(
        "xl/workbook.xml" to """<workbook xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Totals" r:id="rId1"/></sheets></workbook>""",
        "xl/_rels/workbook.xml.rels" to """<Relationships><Relationship Id="rId1" Target="worksheets/sheet1.xml"/></Relationships>""",
        "xl/sharedStrings.xml" to """<sst><si><t>Product</t></si></sst>""",
        "xl/worksheets/sheet1.xml" to """<worksheet><sheetData><row r="1"><c r="A1" t="s"><v>0</v></c><c r="C1"><v>42</v></c></row><row r="3"><c r="B3" t="inlineStr"><is><t>ok</t></is></c></row></sheetData></worksheet>"""
    )) { file ->
        val result = OfficePreviewReader.read(file, DocumentFormat.XLSX) as PreviewContent.Spreadsheet
        assertEquals("Totals", result.sheets.single().name)
        assertEquals(listOf("Product", "", "42"), result.sheets.single().rows[0])
        assertEquals(emptyList<String>(), result.sheets.single().rows[1])
        assertEquals(listOf("", "ok"), result.sheets.single().rows[2])
    }

    @Test fun powerpointTextPreview() = withZip(".pptx", mapOf(
        "ppt/slides/slide2.xml" to """<slide><p><t>Second</t></p></slide>""",
        "ppt/slides/slide1.xml" to """<slide><p><t>First</t></p></slide>"""
    )) { file ->
        val result = OfficePreviewReader.read(file, DocumentFormat.PPTX) as PreviewContent.PlainText
        assertEquals("Slide 1\nFirst\nSlide 2\nSecond", result.text)
    }

    @Test fun rejectsDocumentTypeDeclarations() = withZip(".docx", mapOf(
        "word/document.xml" to """<!DOCTYPE document [<!ENTITY injected "unsafe">]><document><p><t>&injected;</t></p></document>"""
    )) { file ->
        assertTrue(runCatching { OfficePreviewReader.read(file, DocumentFormat.DOCX) }.isFailure)
    }

    @Test fun splitPackageFallbackMetadata() = withZip(".xapk", mapOf(
        "manifest.json" to """{"name":"Example","package_name":"example.app","version_name":"2.0"}""",
        "config.arm64.apk" to "placeholder",
        "config.en.apk" to "placeholder"
    )) { file ->
        val result = SplitPackagePreview.read(file) as PreviewContent.PackageInfo
        assertTrue(result.details.contains("example.app"))
        assertTrue(result.details.contains("2.0"))
        assertTrue(result.details.contains("config.en.apk"))
    }

    @Test fun formatRouting() {
        assertTrue(MimeTypes.isSplitPackage("bundle.APKS"))
        assertTrue(MimeTypes.isRawImageName("photo.DNG"))
        assertTrue(MimeTypes.isArchive(MimeTypes.GENERIC, "backup.tar.xz"))
        assertTrue(MimeTypes.isArchive(MimeTypes.GENERIC, "comic.cbz"))
        assertEquals("image/svg+xml", MimeTypes.fromFileName("image.svg"))
        assertEquals(DocumentFormat.LEGACY_OFFICE, DocumentFormat.of("old.xls"))
        assertEquals(DocumentFormat.EXTERNAL_BOOK, DocumentFormat.of("book.mobi"))
    }

    private fun withZip(suffix: String, entries: Map<String, String>, test: (File) -> Unit) {
        val file = File.createTempFile("format-preview-", suffix)
        try {
            ZipOutputStream(file.outputStream()).use { zip ->
                entries.forEach { (name, value) ->
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(value.toByteArray())
                    zip.closeEntry()
                }
            }
            test(file)
        } finally {
            file.delete()
        }
    }
}

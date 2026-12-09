package com.example.rizoustanofkaai.products.data

import com.example.rizoustanofkaai.products.domain.Product
import com.example.rizoustanofkaai.products.domain.ProductExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

import java.io.OutputStream
import java.io.Writer
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal object ExcelExport : ProductExporter {
    const val MimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

    private const val SheetNamespace = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private const val PackageRelationships = "http://schemas.openxmlformats.org/package/2006/relationships"
    private const val OfficeRelationships = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"

    override suspend fun export(products: List<Product>, openDestination: () -> OutputStream) {
        withContext(Dispatchers.IO) {
            write(openDestination(), products.map(Product::name))
        }
    }

    private fun write(output: OutputStream, names: List<String>) {
        ZipOutputStream(output).use { zip ->
            zip.entry("[Content_Types].xml") {
                write("""
                    <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                      <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                      <Default Extension="xml" ContentType="application/xml"/>
                      <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
                      <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
                    </Types>
                """.trimIndent())
            }
            zip.entry("_rels/.rels") {
                write("""
                    <Relationships xmlns="$PackageRelationships">
                      <Relationship Id="rId1" Type="$OfficeRelationships/officeDocument" Target="xl/workbook.xml"/>
                    </Relationships>
                """.trimIndent())
            }
            zip.entry("xl/workbook.xml") {
                write("""
                    <workbook xmlns="$SheetNamespace" xmlns:r="$OfficeRelationships">
                      <sheets><sheet name="Tovarlar" sheetId="1" r:id="rId1"/></sheets>
                    </workbook>
                """.trimIndent())
            }
            zip.entry("xl/_rels/workbook.xml.rels") {
                write("""
                    <Relationships xmlns="$PackageRelationships">
                      <Relationship Id="rId1" Type="$OfficeRelationships/worksheet" Target="worksheets/sheet1.xml"/>
                    </Relationships>
                """.trimIndent())
            }
            zip.entry("xl/worksheets/sheet1.xml") {
                write("<worksheet xmlns=\"$SheetNamespace\"><cols><col min=\"1\" max=\"1\" width=\"42\" customWidth=\"1\"/></cols><sheetData>")
                textRow(1, "Tovar nomi")
                names.forEachIndexed { index, name -> textRow(index + 2, name) }
                write("</sheetData></worksheet>")
            }
        }
    }

    private fun ZipOutputStream.entry(path: String, content: Writer.() -> Unit) {
        putNextEntry(ZipEntry(path))
        val writer = bufferedWriter(Charsets.UTF_8)
        writer.write("<?xml version=\"1.0\" encoding=\"UTF-8\"?>")
        writer.content()
        writer.flush()
        closeEntry()
    }

    private fun Writer.textRow(row: Int, text: String) {
        write("<row r=\"$row\"><c r=\"A$row\" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
        var offset = 0
        while (offset < text.length) {
            val code = text.codePointAt(offset)
            when (code) {
                '&'.code -> write("&amp;")
                '<'.code -> write("&lt;")
                '>'.code -> write("&gt;")
                '\r'.code -> write("&#13;")
                9, 10, in 32..0xD7FF, in 0xE000..0xFFFD, in 0x10000..0x10FFFF -> write(Character.toChars(code))
                else -> write("\uFFFD")
            }
            offset += Character.charCount(code)
        }
        write("</t></is></c></row>")
    }
}

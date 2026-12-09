package com.example.rizoustanofkaai

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

class ExcelExportTest {
    @Test
    fun productCodesAndSymbolsAreWrittenAsText() {
        val names = listOf("Nasos 200-2", "0021", "O‘zbek & <Z>", "=1+1")
        val buffer = ByteArrayOutputStream()
        ExcelExport.write(buffer, names)
        val entryContents = ZipInputStream(buffer.toByteArray().inputStream()).use { archive ->
            buildMap {
                while (true) {
                    val entry = archive.nextEntry ?: break
                    put(entry.name, archive.readBytes())
                }
            }
        }
        assertEquals(5, entryContents.size)
        val sheet = entryContents.getValue("xl/worksheets/sheet1.xml")
        val xml = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(sheet.inputStream())
        val cells = xml.getElementsByTagName("c")
        assertEquals(listOf("Tovar nomi") + names, List(cells.length) { cells.item(it).textContent })
        assertEquals(List(cells.length) { "inlineStr" }, List(cells.length) {
            cells.item(it).attributes.getNamedItem("t").nodeValue
        })
        assertEquals(0, xml.getElementsByTagName("f").length)
    }
}

package com.example

import com.example.data.document.DocxGenerator
import com.example.domain.DateFormulaEngine
import com.example.domain.SampleGuidancePreset
import com.example.domain.model.UnitConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

class DateAndDocxUnitTest {

    @Test
    fun december2026DateFormulasMatchUnitRules() {
        val w1 = DateFormulaEngine.computeWeekDates("30/11", "06/12", targetMonth = 12, targetYear = 2026, weekNumber = 1)
        assertEquals("30/11/2026", w1.startDateStr)
        assertEquals("06/12/2026", w1.endDateStr)
        assertEquals("29/11/2026", w1.headerDateStr)
        assertEquals("01/12/2026", w1.sessionDateStr)

        val w2 = DateFormulaEngine.computeWeekDates("07/12", "13/12", targetMonth = 12, targetYear = 2026, weekNumber = 2)
        assertEquals("06/12/2026", w2.headerDateStr)
        assertEquals("08/12/2026", w2.sessionDateStr)

        val w3 = DateFormulaEngine.computeWeekDates("14/12", "20/12", targetMonth = 12, targetYear = 2026, weekNumber = 3)
        assertEquals("13/12/2026", w3.headerDateStr)
        assertEquals("15/12/2026", w3.sessionDateStr)

        val w4 = DateFormulaEngine.computeWeekDates("21/12", "27/12", targetMonth = 12, targetYear = 2026, weekNumber = 4)
        assertEquals("20/12/2026", w4.headerDateStr)
        assertEquals("22/12/2026", w4.sessionDateStr)
    }

    @Test
    fun docxAndZipGeneratorProduceStrictValidOoxmlStructure() {
        val batch = SampleGuidancePreset.createDecember2026Sample(UnitConfig())
        val week1 = batch.weeks.first()

        val docxBytes = DocxGenerator.buildDocxBytes(batch, week1)
        assertTrue(docxBytes.size > 500)
        // ZIP magic bytes PK\x03\x04
        assertEquals(0x50.toByte(), docxBytes[0])
        assertEquals(0x4B.toByte(), docxBytes[1])
        assertEquals(0x03.toByte(), docxBytes[2])
        assertEquals(0x04.toByte(), docxBytes[3])

        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(docxBytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                entries[entry.name] = zip.readBytes()
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }

        val requiredParts = listOf(
            "[Content_Types].xml",
            "_rels/.rels",
            "docProps/core.xml",
            "docProps/app.xml",
            "word/_rels/document.xml.rels",
            "word/styles.xml",
            "word/settings.xml",
            "word/fontTable.xml",
            "word/document.xml"
        )
        requiredParts.forEach { part ->
            assertTrue("Missing OOXML part: $part", entries.containsKey(part))
        }

        // Parse EVERY XML entry strictly to ensure well-formed XML
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val builder = factory.newDocumentBuilder()
        entries.forEach { (name, bytes) ->
            val doc = builder.parse(ByteArrayInputStream(bytes))
            assertTrue("Empty XML document for $name", doc.documentElement != null)
        }

        // Verify word/_rels/document.xml.rels links styles, settings, fontTable
        val relsXml = entries.getValue("word/_rels/document.xml.rels").toString(Charsets.UTF_8)
        assertTrue(relsXml.contains("styles.xml"))
        assertTrue(relsXml.contains("settings.xml"))
        assertTrue(relsXml.contains("fontTable.xml"))

        // Verify ECMA-376 <w:rPr> ordering: <w:u> must ALWAYS come after <w:sz> and <w:szCs>
        val docDom = builder.parse(ByteArrayInputStream(entries.getValue("word/document.xml")))
        val rPrNodes = docDom.getElementsByTagName("w:rPr")
        assertTrue(rPrNodes.length > 0)
        for (i in 0 until rPrNodes.length) {
            val rPr = rPrNodes.item(i) as Element
            val childNames = (0 until rPr.childNodes.length)
                .map { rPr.childNodes.item(it) }
                .filterIsInstance<Element>()
                .map { it.tagName }
            val uIdx = childNames.indexOf("w:u")
            val szCsIdx = childNames.indexOf("w:szCs")
            if (uIdx >= 0 && szCsIdx >= 0) {
                assertTrue("w:u must follow w:szCs in w:rPr", uIdx > szCsIdx)
            }
        }

        val documentContent = entries.getValue("word/document.xml").toString(Charsets.UTF_8)
        assertTrue(documentContent.contains("TIỂU ĐOÀN 2"))
        assertTrue(documentContent.contains("ĐẠI ĐỘI 8"))
        assertTrue(documentContent.contains("Bắc Ninh, ngày 29 tháng 11 năm 2026"))
        assertTrue(documentContent.contains("20 giờ 00 ngày 01 tháng 12 năm 2026"))
        assertTrue(documentContent.contains("Điều 28. Vi phạm các quy định về bảo đảm an toàn"))
        assertTrue(documentContent.contains("Thượng úy Dương Văn Hợi"))

        // Verify ZIP bundle of all 4 weeks
        val zipBytes = DocxGenerator.buildBatchZipBytes(batch)
        assertEquals(0x50.toByte(), zipBytes[0])
        assertEquals(0x4B.toByte(), zipBytes[1])

        var docxFileCount = 0
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { outer ->
            var entry = outer.nextEntry
            while (entry != null) {
                if (entry.name.endsWith(".docx")) {
                    val innerBytes = outer.readBytes()
                    assertTrue(innerBytes.size > 500)
                    assertEquals(0x50.toByte(), innerBytes[0])
                    assertEquals(0x4B.toByte(), innerBytes[1])
                    docxFileCount++
                }
                outer.closeEntry()
                entry = outer.nextEntry
            }
        }
        assertEquals(4, docxFileCount)
    }
}

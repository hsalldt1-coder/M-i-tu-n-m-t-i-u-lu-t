package com.example.data.document

import com.example.domain.DateFormulaEngine
import com.example.domain.model.GuidanceBatch
import com.example.domain.model.WeeklyLawDraft
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object DocxGenerator {

    fun suggestedDocxFileName(batch: GuidanceBatch, week: WeeklyLawDraft): String {
        val monthStr = batch.month.toString().padStart(2, '0')
        return "Moi_tuan_1_dieu_luat_Tuan_${week.weekNumber}_Thang_${monthStr}_${batch.year}.docx"
    }

    fun suggestedZipFileName(batch: GuidanceBatch): String {
        val monthStr = batch.month.toString().padStart(2, '0')
        return "Moi_tuan_1_dieu_luat_Thang_${monthStr}_${batch.year}_4_Tuan.zip"
    }

    fun buildDocxBytes(batch: GuidanceBatch, week: WeeklyLawDraft): ByteArray {
        val baos = ByteArrayOutputStream()
        writeDocx(batch, week, baos)
        return baos.toByteArray()
    }

    fun buildBatchZipBytes(batch: GuidanceBatch): ByteArray {
        val baos = ByteArrayOutputStream()
        writeBatchZip(batch, baos)
        return baos.toByteArray()
    }

    fun writeDocx(batch: GuidanceBatch, week: WeeklyLawDraft, outputStream: OutputStream) {
        val zip = ZipOutputStream(outputStream)
        try {
            writeZipEntry(zip, "[Content_Types].xml", contentTypesXml())
            writeZipEntry(zip, "_rels/.rels", rootRelsXml())
            writeZipEntry(zip, "docProps/core.xml", corePropsXml(batch, week))
            writeZipEntry(zip, "docProps/app.xml", appPropsXml())
            writeZipEntry(zip, "word/_rels/document.xml.rels", documentRelsXml())
            writeZipEntry(zip, "word/styles.xml", stylesXml())
            writeZipEntry(zip, "word/settings.xml", settingsXml())
            writeZipEntry(zip, "word/fontTable.xml", fontTableXml())
            writeZipEntry(zip, "word/document.xml", buildDocumentXml(batch, week))
            zip.finish()
            zip.flush()
        } finally {
            zip.close()
        }
    }

    fun writeBatchZip(batch: GuidanceBatch, outputStream: OutputStream) {
        val outerZip = ZipOutputStream(outputStream)
        try {
            batch.weeks.sortedBy { it.weekNumber }.forEach { week ->
                val docxBytes = buildDocxBytes(batch, week)
                val entryName = suggestedDocxFileName(batch, week)
                outerZip.putNextEntry(ZipEntry(entryName))
                outerZip.write(docxBytes)
                outerZip.closeEntry()
            }
            outerZip.finish()
            outerZip.flush()
        } finally {
            outerZip.close()
        }
    }

    private fun writeZipEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun buildDocumentXml(batch: GuidanceBatch, week: WeeklyLawDraft): String {
        val unit = batch.unitConfig
        val headerParts = DateFormulaEngine.splitDateParts(week.headerDateStr)
        val sessionParts = DateFormulaEngine.splitDateParts(week.sessionDateStr)

        val battalionUpper = "TIỂU ĐOÀN ${unit.battalionNumber.trim()}"
        val companyUpper = "ĐẠI ĐỘI ${unit.companyNumber.trim()}"
        val companyTitle = "Đại đội ${unit.companyNumber.trim()}"
        val provinceText = unit.province.trim().ifBlank { "Bắc Ninh" }
        val headerDateLine = "$provinceText, ngày ${headerParts.day} tháng ${headerParts.month} năm ${headerParts.year}"
        val attendanceDisplay = if (week.attendanceCount.isBlank()) "     " else week.attendanceCount.trim()

        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append(
            """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" """ +
                """xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">"""
        )
        sb.append("<w:body>")

        // 1. Top 2-column borderless administrative header table
        sb.append(
            """
            <w:tbl>
              <w:tblPr>
                <w:tblW w:w="9355" w:type="dxa"/>
                <w:tblBorders>
                  <w:top w:val="none" w:sz="0" w:space="0" w:color="auto"/>
                  <w:left w:val="none" w:sz="0" w:space="0" w:color="auto"/>
                  <w:bottom w:val="none" w:sz="0" w:space="0" w:color="auto"/>
                  <w:right w:val="none" w:sz="0" w:space="0" w:color="auto"/>
                  <w:insideH w:val="none" w:sz="0" w:space="0" w:color="auto"/>
                  <w:insideV w:val="none" w:sz="0" w:space="0" w:color="auto"/>
                </w:tblBorders>
                <w:tblLayout w:type="fixed"/>
              </w:tblPr>
              <w:tblGrid>
                <w:gridCol w:w="3600"/>
                <w:gridCol w:w="5755"/>
              </w:tblGrid>
              <w:tr>
                <w:tc>
                  <w:tcPr><w:tcW w:w="3600" w:type="dxa"/></w:tcPr>
                  ${paragraphXml(battalionUpper, align = "center", bold = false, sizeHalfPt = 26, spaceAfter = 20)}
                  ${paragraphXml(companyUpper, align = "center", bold = true, underline = true, sizeHalfPt = 26, spaceAfter = 40)}
                </w:tc>
                <w:tc>
                  <w:tcPr><w:tcW w:w="5755" w:type="dxa"/></w:tcPr>
                  ${paragraphXml("CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM", align = "center", bold = true, sizeHalfPt = 26, spaceAfter = 20)}
                  ${paragraphXml("Độc lập – Tự do – Hạnh phúc", align = "center", bold = true, underline = true, sizeHalfPt = 28, spaceAfter = 40)}
                </w:tc>
              </w:tr>
            </w:tbl>
            """.trimIndent()
        )

        // 2. Date line (right aligned, italic)
        sb.append(
            paragraphXml(
                text = headerDateLine,
                align = "right",
                italic = true,
                sizeHalfPt = 28,
                spaceBefore = 80,
                spaceAfter = 180
            )
        )

        // 3. Document title block
        sb.append(paragraphXml("NỘI DUNG", align = "center", bold = true, sizeHalfPt = 28, spaceAfter = 40))
        sb.append(
            paragraphXml(
                "Thực hiện “Mỗi tuần một điều luật”",
                align = "center",
                bold = true,
                sizeHalfPt = 28,
                spaceAfter = 40
            )
        )
        sb.append(
            paragraphXml(
                "(Tuần ${week.weekNumber} tháng ${batch.month})",
                align = "center",
                bold = true,
                italic = true,
                sizeHalfPt = 28,
                spaceAfter = 160
            )
        )

        // 4. Three "Căn cứ" paragraphs
        val base1 = ensurePrefix(batch.baseCircularRef, "Căn cứ vào ")
        val base2 = ensurePrefix(batch.divisionPlanRef, "Căn cứ ")
        val base3 = ensurePrefix(batch.regimentGuideRef, "Căn cứ vào ")

        sb.append(paragraphXml(ensureEndsWith(base1, ";"), align = "both", firstLine = 450, sizeHalfPt = 28, spaceAfter = 60))
        sb.append(paragraphXml(ensureEndsWith(base2, ";"), align = "both", firstLine = 450, sizeHalfPt = 28, spaceAfter = 60))
        sb.append(paragraphXml(ensureEndsWith(base3, "."), align = "both", firstLine = 450, sizeHalfPt = 28, spaceAfter = 80))

        // 5. Company execution + law document summary
        val introText =
            "$companyTitle, tổ chức thực hiện tốt nội dung “Mỗi tuần một điều luật” " +
                "tuần ${week.weekNumber} tháng ${batch.month} năm ${batch.year}. " +
                "Tập trung phổ biến giáo dục: ${week.lawDocumentTitle.trim().trimEnd('.')}."
        sb.append(paragraphXml(introText, align = "both", firstLine = 450, sizeHalfPt = 28, spaceAfter = 80))

        // 6. * Thời gian: Từ ... - ...
        sb.append(
            mixedRunsParagraphXml(
                runs = listOf(
                    RunSpec("* Thời gian: ", bold = true),
                    RunSpec("Từ ${week.startDateStr} - ${week.endDateStr}.", bold = false)
                ),
                align = "both",
                firstLine = 450,
                spaceAfter = 60
            )
        )

        // 7. * Nội dung:
        sb.append(paragraphXml("* Nội dung:", align = "left", bold = true, firstLine = 450, sizeHalfPt = 28, spaceAfter = 60))

        // 8. Article Title (bold)
        sb.append(
            paragraphXml(
                week.articleTitle.trim(),
                align = "both",
                bold = true,
                firstLine = 450,
                sizeHalfPt = 28,
                spaceAfter = 60
            )
        )

        // 9. Article body paragraphs
        val bodyLines = week.articleBody
            .replace("\r\n", "\n")
            .split("\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        for (line in bodyLines) {
            val isSubClause = Regex("^[a-zđ]\\)").containsMatchIn(line)
            val indentLeft = if (isSubClause) 450 else 0
            val firstLine = 450
            sb.append(
                paragraphXml(
                    text = line,
                    align = "both",
                    leftIndent = indentLeft,
                    firstLine = firstLine,
                    sizeHalfPt = 28,
                    spaceAfter = 60
                )
            )
        }

        // 10. Closing details: Hình thức, Thời gian quán triệt, Quân số
        sb.append(
            mixedRunsParagraphXml(
                runs = listOf(
                    RunSpec("* Hình thức: ", bold = true),
                    RunSpec("Quán triệt tập trung.", bold = false)
                ),
                align = "left",
                firstLine = 450,
                spaceBefore = 60,
                spaceAfter = 60
            )
        )
        sb.append(
            mixedRunsParagraphXml(
                runs = listOf(
                    RunSpec("* Thời gian: ", bold = true),
                    RunSpec(
                        "20 giờ 00 ngày ${sessionParts.day} tháng ${sessionParts.month} năm ${sessionParts.year}.",
                        bold = false
                    )
                ),
                align = "left",
                firstLine = 450,
                spaceAfter = 60
            )
        )
        sb.append(
            mixedRunsParagraphXml(
                runs = listOf(
                    RunSpec("* Quân số tham gia: ", bold = true),
                    RunSpec("$attendanceDisplay đ/c", bold = false)
                ),
                align = "left",
                firstLine = 450,
                spaceAfter = 220
            )
        )

        // 11. Signature block (2-column borderless table)
        sb.append(
            """
            <w:tbl>
              <w:tblPr>
                <w:tblW w:w="9355" w:type="dxa"/>
                <w:tblBorders>
                  <w:top w:val="none" w:sz="0" w:space="0" w:color="auto"/>
                  <w:left w:val="none" w:sz="0" w:space="0" w:color="auto"/>
                  <w:bottom w:val="none" w:sz="0" w:space="0" w:color="auto"/>
                  <w:right w:val="none" w:sz="0" w:space="0" w:color="auto"/>
                  <w:insideH w:val="none" w:sz="0" w:space="0" w:color="auto"/>
                  <w:insideV w:val="none" w:sz="0" w:space="0" w:color="auto"/>
                </w:tblBorders>
                <w:tblLayout w:type="fixed"/>
              </w:tblPr>
              <w:tblGrid>
                <w:gridCol w:w="4355"/>
                <w:gridCol w:w="5000"/>
              </w:tblGrid>
              <w:tr>
                <w:tc>
                  <w:tcPr><w:tcW w:w="4355" w:type="dxa"/></w:tcPr>
                  ${paragraphXml("", align = "center", sizeHalfPt = 28, spaceAfter = 20)}
                </w:tc>
                <w:tc>
                  <w:tcPr><w:tcW w:w="5000" w:type="dxa"/></w:tcPr>
                  ${paragraphXml("NGƯỜI TỔNG HỢP", align = "center", bold = true, sizeHalfPt = 28, spaceAfter = 20)}
                  ${paragraphXml(unit.compilerRole.displayTitle, align = "center", bold = true, sizeHalfPt = 28, spaceAfter = 720)}
                  ${paragraphXml(unit.signerName.trim(), align = "center", bold = true, sizeHalfPt = 28, spaceAfter = 40)}
                </w:tc>
              </w:tr>
            </w:tbl>
            """.trimIndent()
        )

        // A4 page setup with standard administrative margins
        sb.append(
            """
            <w:sectPr>
              <w:pgSz w:w="11906" w:h="16838"/>
              <w:pgMar w:top="1134" w:right="850" w:bottom="1134" w:left="1701" w:header="708" w:footer="708" w:gutter="0"/>
            </w:sectPr>
            """.trimIndent()
        )
        sb.append("</w:body></w:document>")
        return sb.toString()
    }

    private data class RunSpec(
        val text: String,
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false,
        val sizeHalfPt: Int = 28
    )

    private fun mixedRunsParagraphXml(
        runs: List<RunSpec>,
        align: String = "left",
        leftIndent: Int = 0,
        firstLine: Int = 0,
        spaceBefore: Int = 0,
        spaceAfter: Int = 60
    ): String {
        val runsXml = runs.joinToString("") { run ->
            // Strict ECMA-376 CT_RPr element sequence:
            // rFonts -> b -> bCs -> i -> iCs -> sz -> szCs -> u
            val bXml = if (run.bold) "<w:b/><w:bCs/>" else ""
            val iXml = if (run.italic) "<w:i/><w:iCs/>" else ""
            val uXml = if (run.underline) """<w:u w:val="single"/>""" else ""
            """
            <w:r>
              <w:rPr>
                <w:rFonts w:ascii="Times New Roman" w:hAnsi="Times New Roman" w:cs="Times New Roman"/>
                $bXml$iXml<w:sz w:val="${run.sizeHalfPt}"/><w:szCs w:val="${run.sizeHalfPt}"/>$uXml
              </w:rPr>
              <w:t xml:space="preserve">${escapeXml(run.text)}</w:t>
            </w:r>
            """.trimIndent()
        }
        return """
            <w:p>
              <w:pPr>
                <w:spacing w:before="$spaceBefore" w:after="$spaceAfter" w:line="276" w:lineRule="auto"/>
                <w:ind w:left="$leftIndent" w:firstLine="$firstLine"/>
                <w:jc w:val="$align"/>
              </w:pPr>
              $runsXml
            </w:p>
        """.trimIndent()
    }

    private fun paragraphXml(
        text: String,
        align: String = "left",
        bold: Boolean = false,
        italic: Boolean = false,
        underline: Boolean = false,
        sizeHalfPt: Int = 28,
        leftIndent: Int = 0,
        firstLine: Int = 0,
        spaceBefore: Int = 0,
        spaceAfter: Int = 60
    ): String = mixedRunsParagraphXml(
        runs = listOf(RunSpec(text, bold, italic, underline, sizeHalfPt)),
        align = align,
        leftIndent = leftIndent,
        firstLine = firstLine,
        spaceBefore = spaceBefore,
        spaceAfter = spaceAfter
    )

    private fun ensurePrefix(raw: String, prefix: String): String {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("căn cứ", ignoreCase = true)) {
            trimmed.replaceFirstChar { it.uppercase() }
        } else {
            prefix + trimmed
        }
    }

    private fun ensureEndsWith(raw: String, suffix: String): String {
        val cleaned = raw.trim().trimEnd('.', ';', ',')
        return "$cleaned$suffix"
    }

    private fun escapeXml(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> {
                    // Strip characters illegal in XML 1.0
                    val code = ch.code
                    val validXmlChar = code == 0x9 || code == 0xA || code == 0xD ||
                        (code in 0x20..0xD7FF) || (code in 0xE000..0xFFFD)
                    if (validXmlChar) {
                        sb.append(ch)
                    }
                }
            }
        }
        return sb.toString()
    }

    private fun contentTypesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
  <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
  <Override PartName="/word/settings.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.settings+xml"/>
  <Override PartName="/word/fontTable.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.fontTable+xml"/>
  <Override PartName="/docProps/core.xml" ContentType="application/vnd.openxmlformats-package.core-properties+xml"/>
  <Override PartName="/docProps/app.xml" ContentType="application/vnd.openxmlformats-officedocument.extended-properties+xml"/>
</Types>"""

    private fun rootRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties" Target="docProps/core.xml"/>
  <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/extended-properties" Target="docProps/app.xml"/>
</Relationships>"""

    private fun documentRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/settings" Target="settings.xml"/>
  <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/fontTable" Target="fontTable.xml"/>
</Relationships>"""

    private fun stylesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:docDefaults>
    <w:rPrDefault>
      <w:rPr>
        <w:rFonts w:ascii="Times New Roman" w:hAnsi="Times New Roman" w:cs="Times New Roman"/>
        <w:sz w:val="28"/>
        <w:szCs w:val="28"/>
      </w:rPr>
    </w:rPrDefault>
    <w:pPrDefault>
      <w:pPr/>
    </w:pPrDefault>
  </w:docDefaults>
  <w:style w:type="paragraph" w:default="1" w:styleId="Normal">
    <w:name w:val="Normal"/>
    <w:qFormat/>
  </w:style>
</w:styles>"""

    private fun settingsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:settings xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:defaultTabStop w:val="720"/>
</w:settings>"""

    private fun fontTableXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:fonts xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:font w:name="Times New Roman">
    <w:charset w:val="00"/>
    <w:family w:val="roman"/>
    <w:pitch w:val="variable"/>
  </w:font>
</w:fonts>"""

    private fun corePropsXml(batch: GuidanceBatch, week: WeeklyLawDraft): String {
        val title = escapeXml("Mỗi tuần một điều luật - Tuần ${week.weekNumber} tháng ${batch.month}/${batch.year}")
        val creator = escapeXml(batch.unitConfig.signerName.trim().ifBlank { "Đơn vị" })
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<cp:coreProperties xmlns:cp="http://schemas.openxmlformats.org/package/2006/metadata/core-properties" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:dcterms="http://purl.org/dc/terms/" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance">
  <dc:title>$title</dc:title>
  <dc:creator>$creator</dc:creator>
</cp:coreProperties>"""
    }

    private fun appPropsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Properties xmlns="http://schemas.openxmlformats.org/officeDocument/2006/extended-properties">
  <Application>Moi Tuan Mot Dieu Luat</Application>
</Properties>"""
}

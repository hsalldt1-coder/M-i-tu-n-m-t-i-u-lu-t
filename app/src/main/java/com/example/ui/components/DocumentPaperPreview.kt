package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.DateFormulaEngine
import com.example.domain.model.GuidanceBatch
import com.example.domain.model.WeeklyLawDraft
import com.example.ui.theme.DocumentSerifFamily

@Composable
fun DocumentPaperPreview(
    batch: GuidanceBatch,
    week: WeeklyLawDraft,
    modifier: Modifier = Modifier
) {
    val unit = batch.unitConfig
    val headerParts = DateFormulaEngine.splitDateParts(week.headerDateStr)
    val sessionParts = DateFormulaEngine.splitDateParts(week.sessionDateStr)
    val provinceText = unit.province.trim().ifBlank { "Bắc Ninh" }
    val attendanceDisplay = if (week.attendanceCount.isBlank()) "     " else week.attendanceCount.trim()

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = Color.White,
        shadowElevation = 3.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp)
        ) {
            // 1. Official 2-column administrative header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(0.42f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "TIỂU ĐOÀN ${unit.battalionNumber.trim()}",
                        fontFamily = DocumentSerifFamily,
                        fontSize = 12.sp,
                        color = Color(0xFF1A1A1A),
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "ĐẠI ĐỘI ${unit.companyNumber.trim()}",
                        fontFamily = DocumentSerifFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        textDecoration = TextDecoration.Underline,
                        color = Color(0xFF1A1A1A),
                        textAlign = TextAlign.Center
                    )
                }
                Column(
                    modifier = Modifier.weight(0.58f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM",
                        fontFamily = DocumentSerifFamily,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1A1A1A),
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Độc lập – Tự do – Hạnh phúc",
                        fontFamily = DocumentSerifFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        textDecoration = TextDecoration.Underline,
                        color = Color(0xFF1A1A1A),
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 2. Right-aligned italic date (Preceding Sunday)
            Text(
                text = "$provinceText, ngày ${headerParts.day} tháng ${headerParts.month} năm ${headerParts.year}",
                modifier = Modifier.fillMaxWidth(),
                fontFamily = DocumentSerifFamily,
                fontSize = 13.sp,
                fontStyle = FontStyle.Italic,
                color = Color(0xFF1A1A1A),
                textAlign = TextAlign.End
            )

            Spacer(modifier = Modifier.height(16.dp))

            // 3. Title Block
            Text(
                text = "NỘI DUNG",
                modifier = Modifier.fillMaxWidth(),
                fontFamily = DocumentSerifFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1A1A1A),
                textAlign = TextAlign.Center
            )
            Text(
                text = "Thực hiện “Mỗi tuần một điều luật”",
                modifier = Modifier.fillMaxWidth(),
                fontFamily = DocumentSerifFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1A1A1A),
                textAlign = TextAlign.Center
            )
            Text(
                text = "(Tuần ${week.weekNumber} tháng ${batch.month})",
                modifier = Modifier.fillMaxWidth(),
                fontFamily = DocumentSerifFamily,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                fontStyle = FontStyle.Italic,
                color = Color(0xFF1A1A1A),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(14.dp))

            // 4. Legal bases ("Căn cứ")
            val base1 = formatBasis(batch.baseCircularRef, "Căn cứ vào ", ";")
            val base2 = formatBasis(batch.divisionPlanRef, "Căn cứ ", ";")
            val base3 = formatBasis(batch.regimentGuideRef, "Căn cứ vào ", ".")

            DocumentBodyParagraph(base1)
            Spacer(modifier = Modifier.height(6.dp))
            DocumentBodyParagraph(base2)
            Spacer(modifier = Modifier.height(6.dp))
            DocumentBodyParagraph(base3)

            Spacer(modifier = Modifier.height(8.dp))

            // 5. Unit implementation & legal document focus
            val intro = "    Đại đội ${unit.companyNumber.trim()}, tổ chức thực hiện tốt nội dung “Mỗi tuần một điều luật” " +
                "tuần ${week.weekNumber} tháng ${batch.month} năm ${batch.year}. " +
                "Tập trung phổ biến giáo dục: ${week.lawDocumentTitle.trim().trimEnd('.')}."
            DocumentBodyParagraph(intro)

            Spacer(modifier = Modifier.height(8.dp))

            // 6. Week Period
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("    * Thời gian: ") }
                    append("Từ ${week.startDateStr} - ${week.endDateStr}.")
                },
                fontFamily = DocumentSerifFamily,
                fontSize = 13.5.sp,
                lineHeight = 20.sp,
                color = Color(0xFF1A1A1A)
            )

            Spacer(modifier = Modifier.height(6.dp))

            // 7. Content Header & Article Title
            Text(
                text = "    * Nội dung:",
                fontFamily = DocumentSerifFamily,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1A1A1A)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "    ${week.articleTitle.trim()}",
                fontFamily = DocumentSerifFamily,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 20.sp,
                color = Color(0xFF1A1A1A)
            )

            Spacer(modifier = Modifier.height(6.dp))

            // 8. Article Body
            val lines = week.articleBody.replace("\r\n", "\n").split("\n").map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.isEmpty()) {
                BoxMissingNotice()
            } else {
                lines.forEach { line ->
                    val isSubClause = Regex("^[a-zđ]\\)").containsMatchIn(line)
                    Text(
                        text = if (isSubClause) "        $line" else "    $line",
                        modifier = Modifier.padding(bottom = 5.dp),
                        fontFamily = DocumentSerifFamily,
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp,
                        color = Color(0xFF1A1A1A),
                        textAlign = TextAlign.Justify
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 9. Closing metadata
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("    * Hình thức: ") }
                    append("Quán triệt tập trung.")
                },
                fontFamily = DocumentSerifFamily,
                fontSize = 13.5.sp,
                lineHeight = 20.sp,
                color = Color(0xFF1A1A1A)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("    * Thời gian: ") }
                    append("20 giờ 00 ngày ${sessionParts.day} tháng ${sessionParts.month} năm ${sessionParts.year}.")
                },
                fontFamily = DocumentSerifFamily,
                fontSize = 13.5.sp,
                lineHeight = 20.sp,
                color = Color(0xFF1A1A1A)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("    * Quân số tham gia: ") }
                    append("$attendanceDisplay đ/c")
                },
                fontFamily = DocumentSerifFamily,
                fontSize = 13.5.sp,
                lineHeight = 20.sp,
                color = Color(0xFF1A1A1A)
            )

            Spacer(modifier = Modifier.height(22.dp))

            // 10. Signature Block
            Row(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.weight(0.45f))
                Column(
                    modifier = Modifier.weight(0.55f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "NGƯỜI TỔNG HỢP",
                        fontFamily = DocumentSerifFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1A1A1A),
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = unit.compilerRole.displayTitle,
                        fontFamily = DocumentSerifFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1A1A1A),
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(44.dp))
                    Text(
                        text = unit.signerName.trim(),
                        fontFamily = DocumentSerifFamily,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1A1A1A),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun DocumentBodyParagraph(text: String) {
    Text(
        text = text,
        fontFamily = DocumentSerifFamily,
        fontSize = 13.5.sp,
        lineHeight = 20.sp,
        color = Color(0xFF1A1A1A),
        textAlign = TextAlign.Justify
    )
}

@Composable
private fun BoxMissingNotice() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(8.dp))
            .padding(12.dp)
    ) {
        Text(
            text = "Chưa có nội dung chi tiết điều luật. Bấm \"Tra cứu & đối chiếu\" hoặc \"Chỉnh sửa\" để bổ sung.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            fontWeight = FontWeight.Medium
        )
    }
}

private fun formatBasis(raw: String, prefix: String, suffix: String): String {
    val trimmed = raw.trim().trimEnd('.', ';', ',')
    if (trimmed.isEmpty()) return ""
    val body = if (trimmed.startsWith("căn cứ", ignoreCase = true)) {
        trimmed.replaceFirstChar { it.uppercase() }
    } else {
        prefix + trimmed
    }
    return "    $body$suffix"
}

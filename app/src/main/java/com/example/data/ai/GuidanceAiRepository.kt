package com.example.data.ai

import android.util.Log
import com.example.data.document.PreparedAiPayload
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class ExtractedWeekItem(
    val weekNumber: Int,
    val rawStartDate: String,
    val rawEndDate: String,
    val lawDocumentTitle: String,
    val articleTitle: String,
    val articleBody: String,
    val hasCompleteArticleText: Boolean
)

data class ExtractedGuidanceResult(
    val month: Int,
    val year: Int,
    val baseCircularRef: String,
    val divisionPlanRef: String,
    val regimentGuideRef: String,
    val weeks: List<ExtractedWeekItem>
)

data class ResearchedArticleResult(
    val articleTitle: String,
    val articleBody: String,
    val verificationNote: String,
    val isVerifiedMatch: Boolean
)

class GuidanceAiRepository {

    companion object {
        private const val TAG = "GuidanceAiRepo"
        private const val PRIMARY_MODEL = "gemini-4-hydrogen"
        private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }

    private val guidanceSchema = Schema.obj(
        properties = mapOf(
            "month" to Schema.integer(description = "Tháng thực hiện (1-12)"),
            "year" to Schema.integer(description = "Năm thực hiện (4 chữ số, VD 2026)"),
            "baseCircularRef" to Schema.string(
                description = "Trích dẫn công văn gốc (VD: công văn số 599/HĐ - TH ngày 16 tháng 4 năm 2013...)"
            ),
            "divisionPlanRef" to Schema.string(
                description = "Kế hoạch của Sư đoàn nằm ngay phía trên mục I. MỤC ĐÍCH, YÊU CẦU (VD: kế hoạch số 140/KH-SĐ ngày 18/01/2026 của Sư đoàn...)"
            ),
            "regimentGuideRef" to Schema.string(
                description = "Hướng dẫn số ... của Trung đoàn về thực hiện Mỗi tuần một điều luật tháng xx năm xxxx"
            ),
            "weeks" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "weekNumber" to Schema.integer(description = "Số thứ tự tuần (1, 2, 3 hoặc 4)"),
                        "rawStartDate" to Schema.string(description = "Ngày bắt đầu tuần trong bảng II (VD: 30/11 hoặc 30/11/2026)"),
                        "rawEndDate" to Schema.string(description = "Ngày kết thúc tuần trong bảng II (VD: 06/12 hoặc 06/12/2026)"),
                        "lawDocumentTitle" to Schema.string(description = "Tên đầy đủ văn bản pháp luật/Thông tư/Nghị định cho tuần này"),
                        "articleTitle" to Schema.string(description = "Tên điều luật, bắt đầu bằng Điều ... (VD: Điều 28. Vi phạm các quy định về bảo đảm an toàn)"),
                        "articleBody" to Schema.string(description = "Toàn bộ nội dung chi tiết các khoản, điểm của điều luật nếu có trong ảnh/tài liệu đính kèm. Để rỗng nếu tài liệu không kèm nội dung chi tiết."),
                        "hasCompleteArticleText" to Schema.boolean(description = "true nếu tài liệu đính kèm có đầy đủ nội dung các khoản/điểm của điều luật này, false nếu bị thiếu hoặc cắt cụt")
                    )
                ),
                description = "Danh sách đủ 4 tuần (Tuần 1 đến Tuần 4) trích xuất từ bảng II. NỘI DUNG, CHƯƠNG TRÌNH, THỜI GIAN và văn bản đính kèm"
            )
        )
    )

    private val researchSchema = Schema.obj(
        properties = mapOf(
            "articleTitle" to Schema.string(description = "Tiêu đề chuẩn xác của điều luật (Điều X. ...)"),
            "articleBody" to Schema.string(description = "Nội dung đầy đủ, nguyên văn các khoản (1., 2., ...) và điểm (a), b), c)...) của điều luật trong văn bản pháp luật Việt Nam"),
            "verificationNote" to Schema.string(description = "Ghi chú đối chiếu văn bản quy phạm và số điều"),
            "isVerifiedMatch" to Schema.boolean(description = "true nếu nội dung tra cứu khớp chính xác với tên văn bản và số điều luật yêu cầu")
        )
    )

    private fun createGuidanceModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = guidanceSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private fun createResearchModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = researchSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryGuidanceModel by lazy {
        createGuidanceModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackGuidanceModel by lazy {
        createGuidanceModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private val primaryResearchModel by lazy {
        createResearchModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackResearchModel by lazy {
        createResearchModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    suspend fun analyzeGuidance(payload: PreparedAiPayload): ExtractedGuidanceResult {
        val systemInstructionText = """
            Bạn là trợ lý văn thư chính trị quân đội giàu kinh nghiệm tại Trung đoàn 2, Sư đoàn 3 Sao Vàng.
            Hãy đọc kỹ toàn bộ ảnh chụp và nội dung tệp đính kèm của văn bản "HƯỚNG DẪN Thực hiện 'Mỗi tuần một điều luật'".
            Quy tắc trích xuất bắt buộc:
            1. Xác định chính xác tháng và năm thực hiện.
            2. Ở phần mở đầu ngay phía trên mục "I. MỤC ĐÍCH, YÊU CẦU", trích xuất:
               - baseCircularRef: Công văn gốc (ví dụ: công văn số 599/HĐ - TH ngày 16 tháng 4 năm 2013 của Hội đồng phối hợp phổ biến giáo dục pháp luật về triển khai thực hiện mô hình "Mỗi tuần một điều luật" tại đơn vị)
               - divisionPlanRef: Kế hoạch của Sư đoàn (ví dụ: kế hoạch số 140/KH-SĐ ngày 18/01/2026 của Sư đoàn về công tác phổ biến, giáo dục pháp luật năm 2026)
               - regimentGuideRef: Số hiệu, ngày ban hành và tiêu đề Hướng dẫn của Trung đoàn (ví dụ: Hướng dẫn số 782 /HD-TrĐ, ngày 27 tháng 11 năm 2026 của Trung đoàn về thực hiện "Mỗi tuần một điều luật" tháng 12 năm 2026)
            3. Từ bảng "II. NỘI DUNG, CHƯƠNG TRÌNH, THỜI GIAN", trích xuất đủ 4 tuần (weekNumber = 1, 2, 3, 4), giữ nguyên ngày bắt đầu và kết thúc của từng tuần (VD: "30/11", "06/12").
            4. Với mỗi tuần, đối chiếu với các trang/tệp đính kèm "NỘI DUNG MỖI TUẦN MỘT ĐIỀU LUẬT" (nếu có) để chép nguyên văn toàn bộ nội dung các khoản (1., 2., ...) và điểm (a), b), c)...) vào articleBody. Không tóm tắt. Nếu không thấy nội dung chi tiết hoặc bị thiếu/cắt mất một phần của điều luật, đặt hasCompleteArticleText = false.
        """.trimIndent()

        val prompt = content {
            text(systemInstructionText)
            payload.images.forEach { bitmap ->
                image(bitmap)
            }
            payload.pdfParts.forEach { (_, bytes) ->
                inlineData(bytes, "application/pdf")
            }
            if (payload.extractedText.isNotBlank()) {
                text("Nội dung văn bản đọc từ tệp đính kèm:\n${payload.extractedText}")
            }
            text("Trả về JSON đúng theo schema quy định.")
        }

        val jsonText = runWithFallback(primaryGuidanceModel, fallbackGuidanceModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                }
            }
            sb.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("AI không trả về dữ liệu phân tích. Vui lòng thử lại với ảnh rõ nét hơn.")
        }

        return parseGuidanceJson(jsonText)
    }

    suspend fun researchMissingArticle(
        lawDocumentTitle: String,
        articleTitle: String,
        existingSnippet: String = ""
    ): ResearchedArticleResult {
        val prompt = """
            Bạn là chuyên gia pháp luật quân sự Việt Nam.
            Tài liệu hướng dẫn đầu vào bị thiếu hoặc chưa đầy đủ nội dung chi tiết của điều luật sau:
            - Văn bản quy phạm: $lawDocumentTitle
            - Tên điều luật cần tra cứu: $articleTitle
            ${if (existingSnippet.isNotBlank()) "- Đoạn nội dung hiện có (cần đối chiếu & bổ sung phần thiếu):\n$existingSnippet" else ""}

            Yêu cầu:
            1. Tra cứu chính xác nguyên văn tiếng Việt các khoản (1., 2., 3., ...) và các điểm (a), b), c)...) của đúng "$articleTitle" thuộc "$lawDocumentTitle".
            2. Đối chiếu kỹ số Điều và tiêu đề Điều để bảo đảm khớp 100% với văn bản hướng dẫn.
            3. Không bịa đặt hoặc tự ý sửa đổi câu chữ pháp lý; nếu có điểm chưa chắc chắn, ghi rõ trong verificationNote và đặt isVerifiedMatch phù hợp.
        """.trimIndent()

        val jsonText = runWithFallback(primaryResearchModel, fallbackResearchModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                }
            }
            sb.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("Không nhận được kết quả tra cứu điều luật.")
        }

        val obj = JSONObject(jsonText)
        return ResearchedArticleResult(
            articleTitle = obj.optString("articleTitle", articleTitle).ifBlank { articleTitle },
            articleBody = obj.optString("articleBody", existingSnippet).trim(),
            verificationNote = obj.optString("verificationNote", "Đã tra cứu và đối chiếu theo văn bản quy phạm."),
            isVerifiedMatch = obj.optBoolean("isVerifiedMatch", true)
        )
    }

    private fun parseGuidanceJson(rawJson: String): ExtractedGuidanceResult {
        val json = JSONObject(rawJson)
        val month = json.optInt("month", 12).coerceIn(1, 12)
        val year = json.optInt("year", 2026).coerceIn(2020, 2100)
        val baseCircular = json.optString("baseCircularRef", "")
        val divisionPlan = json.optString("divisionPlanRef", "")
        val regimentGuide = json.optString("regimentGuideRef", "")

        val weeksArray = json.optJSONArray("weeks")
        val extractedWeeks = mutableListOf<ExtractedWeekItem>()
        if (weeksArray != null) {
            for (i in 0 until weeksArray.length()) {
                val item = weeksArray.getJSONObject(i)
                extractedWeeks.add(
                    ExtractedWeekItem(
                        weekNumber = item.optInt("weekNumber", i + 1).coerceIn(1, 5),
                        rawStartDate = item.optString("rawStartDate", ""),
                        rawEndDate = item.optString("rawEndDate", ""),
                        lawDocumentTitle = item.optString("lawDocumentTitle", ""),
                        articleTitle = item.optString("articleTitle", ""),
                        articleBody = item.optString("articleBody", "").trim(),
                        hasCompleteArticleText = item.optBoolean("hasCompleteArticleText", false)
                    )
                )
            }
        }

        return ExtractedGuidanceResult(
            month = month,
            year = year,
            baseCircularRef = baseCircular,
            divisionPlanRef = divisionPlan,
            regimentGuideRef = regimentGuide,
            weeks = extractedWeeks.sortedBy { it.weekNumber }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }
}

package com.example.domain.model

enum class CompilerRole(val displayTitle: String) {
    CHINH_TRI_VIEN("CHÍNH TRỊ VIÊN"),
    CHINH_TRI_VIEN_PHO("CHÍNH TRỊ VIÊN PHÓ");

    companion object {
        fun fromString(value: String): CompilerRole {
            return entries.firstOrNull {
                it.name.equals(value, ignoreCase = true) ||
                    it.displayTitle.equals(value.trim(), ignoreCase = true)
            } ?: CHINH_TRI_VIEN
        }
    }
}

data class UnitConfig(
    val battalionNumber: String = "2",
    val companyNumber: String = "8",
    val province: String = "Bắc Ninh",
    val compilerRole: CompilerRole = CompilerRole.CHINH_TRI_VIEN,
    val signerName: String = "Thượng úy Dương Văn Hợi"
)

data class AttachedSource(
    val uriString: String,
    val displayName: String,
    val mimeType: String,
    val isImage: Boolean
)

data class WeeklyLawDraft(
    val id: Long = 0L,
    val weekNumber: Int,
    val startDateStr: String,
    val endDateStr: String,
    val headerDateStr: String,
    val sessionDateStr: String,
    val lawDocumentTitle: String,
    val articleTitle: String,
    val articleBody: String,
    val attendanceCount: String = "",
    val isSupplementedByAi: Boolean = false,
    val needsVerification: Boolean = false,
    val verificationNote: String = ""
)

data class GuidanceBatch(
    val id: Long = 0L,
    val month: Int,
    val year: Int,
    val baseCircularRef: String,
    val divisionPlanRef: String,
    val regimentGuideRef: String,
    val unitConfig: UnitConfig,
    val weeks: List<WeeklyLawDraft>,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

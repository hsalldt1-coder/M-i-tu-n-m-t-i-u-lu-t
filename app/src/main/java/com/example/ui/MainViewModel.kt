package com.example.ui

import android.app.Application
import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import com.example.data.ai.GuidanceAiRepository
import com.example.data.document.DocxGenerator
import com.example.data.document.InputDocumentReader
import com.example.data.local.AppDatabase
import com.example.data.local.LocalRepository
import com.example.domain.DateFormulaEngine
import com.example.domain.SampleGuidancePreset
import com.example.domain.model.AttachedSource
import com.example.domain.model.CompilerRole
import com.example.domain.model.GuidanceBatch
import com.example.domain.model.UnitConfig
import com.example.domain.model.WeeklyLawDraft
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppTab {
    COMPOSE,
    PREVIEW,
    ARCHIVE
}

sealed interface AnalysisState {
    data object Idle : AnalysisState
    data class Loading(val stageMessage: String) : AnalysisState
    data class Success(val message: String) : AnalysisState
    data class Error(val message: String) : AnalysisState
}

data class MainUiState(
    val activeTab: AppTab = AppTab.COMPOSE,
    val unitConfig: UnitConfig = UnitConfig(),
    val attachments: List<AttachedSource> = emptyList(),
    val activeBatch: GuidanceBatch? = null,
    val selectedWeekIndex: Int = 0,
    val analysisState: AnalysisState = AnalysisState.Idle,
    val researchingWeekNumber: Int? = null,
    val archiveSearchQuery: String = "",
    val toastMessage: String? = null,
    val exportedWeeks: Set<Int> = emptySet()
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "MainViewModel"
    }

    private val database = AppDatabase.getInstance(application)
    private val localRepo = LocalRepository(database.lawAppDao())
    private val aiRepo = GuidanceAiRepository()

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    val savedBatches: StateFlow<List<GuidanceBatch>> = localRepo.allBatches
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            localRepo.unitConfig.collect { savedConfig ->
                _uiState.update { state ->
                    val updatedBatch = state.activeBatch?.copy(unitConfig = savedConfig)
                    state.copy(unitConfig = savedConfig, activeBatch = updatedBatch)
                }
            }
        }
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun selectWeek(index: Int) {
        _uiState.update { it.copy(selectedWeekIndex = index.coerceIn(0, 3)) }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun showMessage(message: String) {
        _uiState.update { it.copy(toastMessage = message) }
    }

    fun dismissAnalysisBanner() {
        _uiState.update { it.copy(analysisState = AnalysisState.Idle) }
    }

    fun updateArchiveSearch(query: String) {
        _uiState.update { it.copy(archiveSearchQuery = query) }
    }

    fun setBattalion(value: String) = saveUnitUpdate { it.copy(battalionNumber = value) }
    fun setCompany(value: String) = saveUnitUpdate { it.copy(companyNumber = value) }
    fun setProvince(value: String) = saveUnitUpdate { it.copy(province = value) }
    fun setCompilerRole(role: CompilerRole) = saveUnitUpdate { it.copy(compilerRole = role) }
    fun setSignerName(value: String) = saveUnitUpdate { it.copy(signerName = value) }

    private fun saveUnitUpdate(mapper: (UnitConfig) -> UnitConfig) {
        val next = mapper(_uiState.value.unitConfig)
        _uiState.update { state ->
            state.copy(
                unitConfig = next,
                activeBatch = state.activeBatch?.copy(unitConfig = next)
            )
        }
        viewModelScope.launch {
            localRepo.saveUnitConfig(next)
            _uiState.value.activeBatch?.let { batch ->
                if (batch.id != 0L) {
                    localRepo.saveBatch(batch)
                }
            }
        }
    }

    fun addAttachments(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            val existingCount = _uiState.value.attachments.size
            val imported = uris.mapNotNull { uri ->
                InputDocumentReader.importPickedUri(ctx, uri)
            }
            if (imported.isNotEmpty()) {
                _uiState.update { state ->
                    state.copy(attachments = state.attachments + imported)
                }
            } else if (existingCount == _uiState.value.attachments.size) {
                _uiState.update {
                    it.copy(toastMessage = "Không thể đọc tệp đã chọn. Vui lòng thử lại hoặc chọn tệp khác.")
                }
            }
        }
    }

    fun removeAttachment(uriString: String) {
        _uiState.update { state ->
            state.copy(attachments = state.attachments.filterNot { it.uriString == uriString })
        }
    }

    fun clearAttachments() {
        _uiState.update { it.copy(attachments = emptyList()) }
    }

    fun loadDecemberPreset() {
        viewModelScope.launch {
            val config = _uiState.value.unitConfig
            val preset = SampleGuidancePreset.createDecember2026Sample(config)
            val savedId = localRepo.saveBatch(preset)
            val saved = localRepo.getBatchById(savedId) ?: preset.copy(id = savedId)
            _uiState.update {
                it.copy(
                    activeBatch = saved,
                    selectedWeekIndex = 0,
                    activeTab = AppTab.PREVIEW,
                    exportedWeeks = emptySet(),
                    analysisState = AnalysisState.Success("Đã nạp bộ văn bản mẫu Trung đoàn 2 (Tháng 12/2026).")
                )
            }
        }
    }

    fun analyzeAndGenerateBatch() {
        val sources = _uiState.value.attachments
        if (sources.isEmpty()) {
            _uiState.update {
                it.copy(
                    analysisState = AnalysisState.Error(
                        "Vui lòng tải lên ít nhất 1 ảnh chụp hoặc tệp hướng dẫn (.docx, .pdf, .txt)."
                    )
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    analysisState = AnalysisState.Loading(
                        "Đang chuẩn bị ${sources.size} tài liệu đầu vào..."
                    )
                )
            }

            try {
                val ctx = getApplication<Application>()
                val payload = InputDocumentReader.preparePayloads(ctx, sources)
                if (payload.images.isEmpty() && payload.pdfParts.isEmpty() && payload.extractedText.isBlank()) {
                    _uiState.update {
                        it.copy(
                            analysisState = AnalysisState.Error(
                                "Không đọc được nội dung từ tệp đã chọn. Vui lòng kiểm tra lại định dạng ảnh hoặc tài liệu."
                            )
                        )
                    }
                    return@launch
                }

                _uiState.update {
                    it.copy(
                        analysisState = AnalysisState.Loading(
                            "AI đang đọc hướng dẫn và bóc tách 4 tuần điều luật..."
                        )
                    )
                }

                val extracted = aiRepo.analyzeGuidance(payload)
                val normalizedWeeks = (1..4).map { weekNum ->
                    val item = extracted.weeks.firstOrNull { it.weekNumber == weekNum }
                    val computedDates = DateFormulaEngine.computeWeekDates(
                        rawStartDate = item?.rawStartDate.orEmpty(),
                        rawEndDate = item?.rawEndDate.orEmpty(),
                        targetMonth = extracted.month,
                        targetYear = extracted.year,
                        weekNumber = weekNum
                    )
                    WeeklyLawDraft(
                        weekNumber = weekNum,
                        startDateStr = computedDates.startDateStr,
                        endDateStr = computedDates.endDateStr,
                        headerDateStr = computedDates.headerDateStr,
                        sessionDateStr = computedDates.sessionDateStr,
                        lawDocumentTitle = item?.lawDocumentTitle.orEmpty(),
                        articleTitle = item?.articleTitle.orEmpty(),
                        articleBody = item?.articleBody.orEmpty(),
                        isSupplementedByAi = false,
                        needsVerification = !(item?.hasCompleteArticleText ?: false) ||
                            item?.articleBody.isNullOrBlank()
                    )
                }.toMutableList()

                // Auto-research missing or incomplete law articles
                var supplementedCount = 0
                for (idx in normalizedWeeks.indices) {
                    val week = normalizedWeeks[idx]
                    if (week.needsVerification && week.articleTitle.isNotBlank()) {
                        _uiState.update {
                            it.copy(
                                analysisState = AnalysisState.Loading(
                                    "Đang tra cứu bổ sung nội dung Tuần ${week.weekNumber}: ${week.articleTitle}..."
                                )
                            )
                        }
                        try {
                            val researched = aiRepo.researchMissingArticle(
                                lawDocumentTitle = week.lawDocumentTitle,
                                articleTitle = week.articleTitle,
                                existingSnippet = week.articleBody
                            )
                            normalizedWeeks[idx] = week.copy(
                                articleTitle = researched.articleTitle,
                                articleBody = researched.articleBody,
                                isSupplementedByAi = true,
                                needsVerification = !researched.isVerifiedMatch,
                                verificationNote = researched.verificationNote
                            )
                            supplementedCount++
                        } catch (researchErr: Exception) {
                            if (researchErr is CancellationException) throw researchErr
                            Log.w(TAG, "Auto-research skipped for week ${week.weekNumber}", researchErr)
                            normalizedWeeks[idx] = week.copy(
                                verificationNote = "Thiếu nội dung chi tiết — bấm Tra cứu lại hoặc nhập tay."
                            )
                        }
                    }
                }

                val batch = GuidanceBatch(
                    month = extracted.month,
                    year = extracted.year,
                    baseCircularRef = extracted.baseCircularRef.ifBlank {
                        "công văn số 599/HĐ - TH ngày 16 tháng 4 năm 2013 của Hội đồng phối hợp phổ biến giáo dục pháp luật về triển khai thực hiện mô hình \"Mỗi tuần một điều luật\" tại đơn vị"
                    },
                    divisionPlanRef = extracted.divisionPlanRef,
                    regimentGuideRef = extracted.regimentGuideRef,
                    unitConfig = _uiState.value.unitConfig,
                    weeks = normalizedWeeks
                )

                val savedId = localRepo.saveBatch(batch)
                val persisted = localRepo.getBatchById(savedId) ?: batch.copy(id = savedId)

                val summaryMsg = if (supplementedCount > 0) {
                    "Đã tạo 4 biên bản Tháng ${batch.month}/${batch.year} (đã tra cứu bổ sung $supplementedCount điều luật còn thiếu)."
                } else {
                    "Đã phân tích xong và tạo đủ 4 biên bản Tháng ${batch.month}/${batch.year}."
                }

                _uiState.update {
                    it.copy(
                        activeBatch = persisted,
                        selectedWeekIndex = 0,
                        activeTab = AppTab.PREVIEW,
                        exportedWeeks = emptySet(),
                        analysisState = AnalysisState.Success(summaryMsg)
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI analysis timed out", e)
                _uiState.update {
                    it.copy(
                        analysisState = AnalysisState.Error(
                            "Quá thời gian xử lý AI. Vui lòng kiểm tra kết nối mạng và thử lại."
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Guidance analysis failed", e)
                _uiState.update {
                    it.copy(
                        analysisState = AnalysisState.Error(
                            e.localizedMessage ?: "Không thể phân tích tài liệu. Vui lòng thử lại."
                        )
                    )
                }
            }
        }
    }

    fun researchWeekArticle(weekNumber: Int) {
        val batch = _uiState.value.activeBatch ?: return
        val week = batch.weeks.firstOrNull { it.weekNumber == weekNumber } ?: return
        if (week.articleTitle.isBlank() && week.lawDocumentTitle.isBlank()) {
            _uiState.update {
                it.copy(toastMessage = "Vui lòng nhập tên văn bản hoặc tên điều luật trước khi tra cứu.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(researchingWeekNumber = weekNumber) }
            try {
                val researched = aiRepo.researchMissingArticle(
                    lawDocumentTitle = week.lawDocumentTitle,
                    articleTitle = week.articleTitle,
                    existingSnippet = week.articleBody
                )
                val updatedWeeks = batch.weeks.map { w ->
                    if (w.weekNumber == weekNumber) {
                        w.copy(
                            articleTitle = researched.articleTitle,
                            articleBody = researched.articleBody,
                            isSupplementedByAi = true,
                            needsVerification = !researched.isVerifiedMatch,
                            verificationNote = researched.verificationNote
                        )
                    } else {
                        w
                    }
                }
                val updatedBatch = batch.copy(weeks = updatedWeeks)
                localRepo.saveBatch(updatedBatch)
                _uiState.update {
                    it.copy(
                        activeBatch = updatedBatch,
                        researchingWeekNumber = null,
                        toastMessage = "Đã tra cứu và đối chiếu điều luật Tuần $weekNumber."
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Article research timed out", e)
                _uiState.update {
                    it.copy(
                        researchingWeekNumber = null,
                        toastMessage = "Tra cứu quá thời gian. Vui lòng thử lại."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Article research failed", e)
                _uiState.update {
                    it.copy(
                        researchingWeekNumber = null,
                        toastMessage = "Lỗi tra cứu: ${e.localizedMessage ?: "Không xác định"}"
                    )
                }
            }
        }
    }

    fun updateWeekDraft(updatedWeek: WeeklyLawDraft, recalculateDates: Boolean = false) {
        val batch = _uiState.value.activeBatch ?: return
        val finalWeek = if (recalculateDates) {
            val recalculated = DateFormulaEngine.computeWeekDates(
                rawStartDate = updatedWeek.startDateStr,
                rawEndDate = updatedWeek.endDateStr,
                targetMonth = batch.month,
                targetYear = batch.year,
                weekNumber = updatedWeek.weekNumber
            )
            updatedWeek.copy(
                startDateStr = recalculated.startDateStr,
                endDateStr = recalculated.endDateStr,
                headerDateStr = recalculated.headerDateStr,
                sessionDateStr = recalculated.sessionDateStr
            )
        } else {
            updatedWeek
        }

        val updatedBatch = batch.copy(
            weeks = batch.weeks.map { if (it.weekNumber == finalWeek.weekNumber) finalWeek else it },
            updatedAt = System.currentTimeMillis()
        )
        _uiState.update { it.copy(activeBatch = updatedBatch) }
        viewModelScope.launch {
            localRepo.saveBatch(updatedBatch)
        }
    }

    fun updateBatchMetadata(
        month: Int,
        year: Int,
        baseCircularRef: String,
        divisionPlanRef: String,
        regimentGuideRef: String
    ) {
        val batch = _uiState.value.activeBatch ?: return
        val updatedBatch = batch.copy(
            month = month.coerceIn(1, 12),
            year = year.coerceIn(2020, 2100),
            baseCircularRef = baseCircularRef,
            divisionPlanRef = divisionPlanRef,
            regimentGuideRef = regimentGuideRef,
            updatedAt = System.currentTimeMillis()
        )
        _uiState.update { it.copy(activeBatch = updatedBatch) }
        viewModelScope.launch {
            localRepo.saveBatch(updatedBatch)
        }
    }

    fun saveWeekToDownloads(weekNumber: Int) {
        val batch = _uiState.value.activeBatch ?: return
        val week = batch.weeks.firstOrNull { it.weekNumber == weekNumber } ?: return
        viewModelScope.launch {
            try {
                val fileName = DocxGenerator.suggestedDocxFileName(batch, week)
                val locationLabel = withContext(Dispatchers.IO) {
                    val bytes = DocxGenerator.buildDocxBytes(batch, week)
                    saveBytesToDownloadsFolder(
                        fileName = fileName,
                        mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                        bytes = bytes
                    )
                }
                _uiState.update {
                    it.copy(
                        exportedWeeks = it.exportedWeeks + weekNumber,
                        toastMessage = "Đã lưu Tuần $weekNumber vào $locationLabel"
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Save week to Downloads failed", e)
                _uiState.update {
                    it.copy(toastMessage = "Lỗi lưu file Word: ${e.localizedMessage ?: "Không thể ghi tệp"}")
                }
            }
        }
    }

    fun saveAllWeeksZipToDownloads() {
        val batch = _uiState.value.activeBatch ?: return
        viewModelScope.launch {
            try {
                val fileName = DocxGenerator.suggestedZipFileName(batch)
                val locationLabel = withContext(Dispatchers.IO) {
                    val bytes = DocxGenerator.buildBatchZipBytes(batch)
                    saveBytesToDownloadsFolder(
                        fileName = fileName,
                        mimeType = "application/zip",
                        bytes = bytes
                    )
                }
                _uiState.update {
                    it.copy(
                        exportedWeeks = setOf(1, 2, 3, 4),
                        toastMessage = "Đã lưu gói 4 file ZIP vào $locationLabel"
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Save ZIP to Downloads failed", e)
                _uiState.update {
                    it.copy(toastMessage = "Lỗi lưu gói ZIP: ${e.localizedMessage ?: "Không thể ghi tệp"}")
                }
            }
        }
    }

    private fun saveBytesToDownloadsFolder(
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ): String {
        require(bytes.isNotEmpty()) { "Dữ liệu tệp bị rỗng." }
        val ctx = getApplication<Application>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val resolver = ctx.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(
                        MediaStore.MediaColumns.RELATIVE_PATH,
                        "${Environment.DIRECTORY_DOWNLOADS}/MoiTuanMotDieuLuat"
                    )
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    try {
                        writeBytesToUri(uri, bytes)
                        values.clear()
                        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                        resolver.update(uri, values, null, null)
                        return "Downloads/MoiTuanMotDieuLuat/$fileName"
                    } catch (e: Exception) {
                        try {
                            resolver.delete(uri, null, null)
                        } catch (_: Exception) {
                        }
                        Log.w(TAG, "MediaStore.Downloads write failed, falling back to app folder", e)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "MediaStore.Downloads insert failed, falling back to app folder", e)
            }
        }

        val fallbackBase = ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: ctx.filesDir
        val outDir = File(fallbackBase, "MoiTuanMotDieuLuat").apply { mkdirs() }
        val outFile = File(outDir, fileName)
        outFile.writeBytes(bytes)
        return outFile.absolutePath
    }

    fun exportWeekToDocx(weekNumber: Int, targetUri: Uri) {
        val batch = _uiState.value.activeBatch ?: return
        val week = batch.weeks.firstOrNull { it.weekNumber == weekNumber } ?: return
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val bytes = DocxGenerator.buildDocxBytes(batch, week)
                    writeBytesToUri(targetUri, bytes)
                }
                _uiState.update {
                    it.copy(
                        exportedWeeks = it.exportedWeeks + weekNumber,
                        toastMessage = "Đã lưu file Word Tuần $weekNumber thành công!"
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "DOCX export failed", e)
                _uiState.update {
                    it.copy(toastMessage = "Lỗi xuất Word: ${e.localizedMessage ?: "Không thể ghi tệp"}")
                }
            }
        }
    }

    fun exportAllWeeksToZip(targetUri: Uri) {
        val batch = _uiState.value.activeBatch ?: return
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val bytes = DocxGenerator.buildBatchZipBytes(batch)
                    writeBytesToUri(targetUri, bytes)
                }
                _uiState.update {
                    it.copy(
                        exportedWeeks = setOf(1, 2, 3, 4),
                        toastMessage = "Đã lưu gói ZIP gồm đủ 4 file Word thành công!"
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "ZIP export failed", e)
                _uiState.update {
                    it.copy(toastMessage = "Lỗi xuất gói ZIP: ${e.localizedMessage ?: "Không thể ghi tệp"}")
                }
            }
        }
    }

    fun prepareShareWeekDocx(weekNumber: Int, onReady: (Uri, String) -> Unit) {
        val batch = _uiState.value.activeBatch ?: return
        val week = batch.weeks.firstOrNull { it.weekNumber == weekNumber } ?: return
        viewModelScope.launch {
            try {
                val (uri, fileName) = withContext(Dispatchers.IO) {
                    val ctx = getApplication<Application>()
                    val exportDir = File(ctx.cacheDir, "exports").apply { mkdirs() }
                    val name = DocxGenerator.suggestedDocxFileName(batch, week)
                    val outFile = File(exportDir, name)
                    val bytes = DocxGenerator.buildDocxBytes(batch, week)
                    outFile.writeBytes(bytes)
                    val contentUri = FileProvider.getUriForFile(
                        ctx,
                        "${ctx.packageName}.fileprovider",
                        outFile
                    )
                    contentUri to name
                }
                onReady(uri, fileName)
            } catch (e: Exception) {
                Log.e(TAG, "Share DOCX failed", e)
                _uiState.update {
                    it.copy(toastMessage = "Không thể mở chia sẻ file: ${e.localizedMessage ?: "Lỗi tạo tệp"}")
                }
            }
        }
    }

    private fun writeBytesToUri(targetUri: Uri, bytes: ByteArray) {
        require(bytes.isNotEmpty()) { "Dữ liệu file tạo ra bị rỗng." }
        val resolver = getApplication<Application>().contentResolver
        val stream = try {
            resolver.openOutputStream(targetUri, "wt")
        } catch (_: Exception) {
            resolver.openOutputStream(targetUri)
        } ?: throw IllegalStateException("Không thể mở tệp đích để ghi.")
        stream.use { out ->
            out.write(bytes)
            out.flush()
        }
    }

    fun openSavedBatch(batch: GuidanceBatch) {
        _uiState.update {
            it.copy(
                activeBatch = batch,
                unitConfig = batch.unitConfig,
                selectedWeekIndex = 0,
                exportedWeeks = emptySet(),
                activeTab = AppTab.PREVIEW
            )
        }
    }

    fun deleteSavedBatch(batchId: Long) {
        viewModelScope.launch {
            localRepo.deleteBatch(batchId)
            _uiState.update { state ->
                val cleared = if (state.activeBatch?.id == batchId) null else state.activeBatch
                state.copy(
                    activeBatch = cleared,
                    toastMessage = "Đã xóa bộ biên bản khỏi kho lưu trữ."
                )
            }
        }
    }
}

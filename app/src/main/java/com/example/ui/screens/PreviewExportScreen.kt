package com.example.ui.screens

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.filled.Share
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.ManageSearch
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.document.DocxGenerator
import com.example.domain.model.GuidanceBatch
import com.example.domain.model.WeeklyLawDraft
import com.example.ui.MainUiState
import com.example.ui.components.DocumentPaperPreview

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreviewExportScreen(
    uiState: MainUiState,
    onSelectWeek: (Int) -> Unit,
    onUpdateWeek: (WeeklyLawDraft, Boolean) -> Unit,
    onUpdateBatchMetadata: (Int, Int, String, String, String) -> Unit,
    onResearchWeek: (Int) -> Unit,
    onExportDocx: (Int, Uri) -> Unit,
    onExportZip: (Uri) -> Unit,
    onSaveWeekToDownloads: (Int) -> Unit,
    onSaveZipToDownloads: () -> Unit,
    onShareWeekDocx: (Int, (Uri, String) -> Unit) -> Unit,
    onShowMessage: (String) -> Unit,
    onGoToCompose: () -> Unit,
    onLoadSamplePreset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val batch = uiState.activeBatch
    if (batch == null || batch.weeks.isEmpty()) {
        EmptyPreviewState(
            onGoToCompose = onGoToCompose,
            onLoadSamplePreset = onLoadSamplePreset,
            modifier = modifier
        )
        return
    }

    val context = LocalContext.current
    val selectedWeek = batch.weeks.getOrElse(uiState.selectedWeekIndex) { batch.weeks.first() }
    var pendingDocxWeekNumber by rememberSaveable { mutableIntStateOf(selectedWeek.weekNumber) }
    var showEditSheet by remember { mutableStateOf(false) }
    var missingViewerFileName by remember { mutableStateOf<String?>(null) }

    val launchViewOrShareDocx: (Int) -> Unit = { weekNum ->
        onShareWeekDocx(weekNum) { shareUri, fileName ->
            val docxMime = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            val uriClip = try {
                ClipData.newUri(context.contentResolver, fileName, shareUri)
            } catch (_: Exception) {
                ClipData.newRawUri(fileName, shareUri)
            }
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(shareUri, docxMime)
                clipData = uriClip
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val canView = try {
                viewIntent.resolveActivity(context.packageManager) != null
            } catch (_: Exception) {
                false
            }
            if (canView) {
                try {
                    context.startActivity(viewIntent)
                    return@onShareWeekDocx
                } catch (_: Exception) {
                    // Fall through to share / dialog
                }
            }

            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = docxMime
                putExtra(Intent.EXTRA_STREAM, shareUri)
                putExtra(Intent.EXTRA_SUBJECT, fileName)
                clipData = uriClip
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val canSend = try {
                sendIntent.resolveActivity(context.packageManager) != null
            } catch (_: Exception) {
                false
            }
            if (canSend) {
                try {
                    context.startActivity(Intent.createChooser(sendIntent, "Mở hoặc chia sẻ $fileName"))
                    return@onShareWeekDocx
                } catch (_: Exception) {
                    // Fall through to info dialog
                }
            }

            // No Word viewer or share target installed (e.g. clean emulator): save to Downloads & inform user safely
            onSaveWeekToDownloads(weekNum)
            missingViewerFileName = fileName
        }
    }

    val createDocxLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        )
    ) { uri ->
        if (uri != null) {
            onExportDocx(pendingDocxWeekNumber, uri)
        }
    }

    val createZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            onExportZip(uri)
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 820.dp

        if (isWideScreen) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.38f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    WeekSelectorPanel(
                        batch = batch,
                        selectedIndex = uiState.selectedWeekIndex,
                        exportedWeeks = uiState.exportedWeeks,
                        onSelectWeek = onSelectWeek
                    )
                    WeekControlPanel(
                        week = selectedWeek,
                        isResearching = uiState.researchingWeekNumber == selectedWeek.weekNumber,
                        onAttendanceChange = { count ->
                            onUpdateWeek(selectedWeek.copy(attendanceCount = count), false)
                        },
                        onResearchClick = { onResearchWeek(selectedWeek.weekNumber) },
                        onEditClick = { showEditSheet = true }
                    )
                    ExportActionsCard(
                        batch = batch,
                        selectedWeek = selectedWeek,
                        exportedWeeks = uiState.exportedWeeks,
                        onSaveWeekDownloads = { w -> onSaveWeekToDownloads(w.weekNumber) },
                        onSaveZipDownloads = onSaveZipToDownloads,
                        onSaveWeekCustomFolder = { w ->
                            pendingDocxWeekNumber = w.weekNumber
                            try {
                                createDocxLauncher.launch(DocxGenerator.suggestedDocxFileName(batch, w))
                            } catch (_: Exception) {
                                onShowMessage("Trình chọn thư mục không khả dụng, đang lưu vào Downloads...")
                                onSaveWeekToDownloads(w.weekNumber)
                            }
                        },
                        onSaveZipCustomFolder = {
                            try {
                                createZipLauncher.launch(DocxGenerator.suggestedZipFileName(batch))
                            } catch (_: Exception) {
                                onShowMessage("Trình chọn thư mục không khả dụng, đang lưu vào Downloads...")
                                onSaveZipToDownloads()
                            }
                        },
                        onShareWeekClick = { w -> launchViewOrShareDocx(w.weekNumber) }
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(0.62f)
                        .verticalScroll(rememberScrollState())
                ) {
                    DocumentPaperPreview(batch = batch, week = selectedWeek)
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                WeekSelectorPanel(
                    batch = batch,
                    selectedIndex = uiState.selectedWeekIndex,
                    exportedWeeks = uiState.exportedWeeks,
                    onSelectWeek = onSelectWeek
                )

                WeekControlPanel(
                    week = selectedWeek,
                    isResearching = uiState.researchingWeekNumber == selectedWeek.weekNumber,
                    onAttendanceChange = { count ->
                        onUpdateWeek(selectedWeek.copy(attendanceCount = count), false)
                    },
                    onResearchClick = { onResearchWeek(selectedWeek.weekNumber) },
                    onEditClick = { showEditSheet = true }
                )

                DocumentPaperPreview(batch = batch, week = selectedWeek)

                ExportActionsCard(
                    batch = batch,
                    selectedWeek = selectedWeek,
                    exportedWeeks = uiState.exportedWeeks,
                    onSaveWeekDownloads = { w -> onSaveWeekToDownloads(w.weekNumber) },
                    onSaveZipDownloads = onSaveZipToDownloads,
                    onSaveWeekCustomFolder = { w ->
                        pendingDocxWeekNumber = w.weekNumber
                        try {
                            createDocxLauncher.launch(DocxGenerator.suggestedDocxFileName(batch, w))
                        } catch (_: Exception) {
                            onShowMessage("Trình chọn thư mục không khả dụng, đang lưu vào Downloads...")
                            onSaveWeekToDownloads(w.weekNumber)
                        }
                    },
                    onSaveZipCustomFolder = {
                        try {
                            createZipLauncher.launch(DocxGenerator.suggestedZipFileName(batch))
                        } catch (_: Exception) {
                            onShowMessage("Trình chọn thư mục không khả dụng, đang lưu vào Downloads...")
                            onSaveZipToDownloads()
                        }
                    },
                    onShareWeekClick = { w -> launchViewOrShareDocx(w.weekNumber) }
                )

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showEditSheet) {
        EditWeekBottomSheet(
            batch = batch,
            week = selectedWeek,
            onDismiss = { showEditSheet = false },
            onSave = { updatedWeek, recalcDates, m, y, c1, c2, c3 ->
                onUpdateBatchMetadata(m, y, c1, c2, c3)
                onUpdateWeek(updatedWeek, recalcDates)
                showEditSheet = false
            }
        )
    }

    missingViewerFileName?.let { fileName ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { missingViewerFileName = null },
            title = { Text("Đã lưu file Word thành công") },
            text = {
                Text(
                    "Tệp \"$fileName\" đã được lưu tại thư mục Downloads/MoiTuanMotDieuLuat.\n\n" +
                        "Thiết bị hiện chưa cài ứng dụng đọc Word (Microsoft Word, WPS Office hoặc Google Docs) để mở trực tiếp. " +
                        "Bạn có thể kiểm tra nội dung ở ngay bản xem trước A4 phía trên hoặc sao chép file từ thư mục Downloads sang máy tính."
                )
            },
            confirmButton = {
                TextButton(onClick = { missingViewerFileName = null }) {
                    Text("Đã hiểu")
                }
            }
        )
    }
}

@Composable
private fun WeekSelectorPanel(
    batch: GuidanceBatch,
    selectedIndex: Int,
    exportedWeeks: Set<Int>,
    onSelectWeek: (Int) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Tháng ${batch.month}/${batch.year} • Chọn tuần xem trước",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                batch.weeks.forEachIndexed { idx, week ->
                    val selected = idx == selectedIndex
                    val isDone = week.weekNumber in exportedWeeks
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectWeek(idx) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("week_chip_${week.weekNumber}"),
                        label = {
                            Text(
                                text = "T${week.weekNumber}",
                                maxLines = 1,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        leadingIcon = if (isDone) {
                            {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "Đã xuất",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        } else null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.secondaryContainer
                        )
                    )
                }
            }
            val current = batch.weeks.getOrElse(selectedIndex) { batch.weeks.first() }
            Text(
                text = "Tuần ${current.weekNumber}: ${current.startDateStr} – ${current.endDateStr} | Quán triệt: 20h00 ngày ${current.sessionDateStr}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun WeekControlPanel(
    week: WeeklyLawDraft,
    isResearching: Boolean,
    onAttendanceChange: (String) -> Unit,
    onResearchClick: () -> Unit,
    onEditClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (week.isSupplementedByAi || week.needsVerification || week.verificationNote.isNotBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (week.needsVerification) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (week.needsVerification) {
                                Icons.Filled.WarningAmber
                            } else {
                                Icons.Filled.Verified
                            },
                            contentDescription = null,
                            tint = if (week.needsVerification) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.secondary
                            },
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = week.verificationNote.ifBlank {
                                if (week.isSupplementedByAi) {
                                    "Điều luật đã được AI tra cứu bổ sung & đối chiếu."
                                } else {
                                    "Thiếu nội dung điều luật trong tài liệu đầu vào."
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = week.attendanceCount,
                    onValueChange = onAttendanceChange,
                    label = { Text("Quân số (đ/c)") },
                    placeholder = { Text("Để trống = chừa trống") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("attendance_input")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onResearchClick,
                    enabled = !isResearching,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("research_article_button"),
                    contentPadding = PaddingValues(horizontal = 10.dp)
                ) {
                    if (isResearching) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = Icons.Filled.ManageSearch,
                            contentDescription = "Tra cứu điều luật"
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("Tra cứu luật")
                }

                OutlinedButton(
                    onClick = onEditClick,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("edit_week_button"),
                    contentPadding = PaddingValues(horizontal = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = "Chỉnh sửa tuần"
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Chỉnh sửa")
                }
            }
        }
    }
}

@Composable
private fun ExportActionsCard(
    batch: GuidanceBatch,
    selectedWeek: WeeklyLawDraft,
    exportedWeeks: Set<Int>,
    onSaveWeekDownloads: (WeeklyLawDraft) -> Unit,
    onSaveZipDownloads: () -> Unit,
    onSaveWeekCustomFolder: (WeeklyLawDraft) -> Unit,
    onSaveZipCustomFolder: () -> Unit,
    onShareWeekClick: (WeeklyLawDraft) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Xuất văn bản Word (.docx) về Downloads",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { onSaveWeekDownloads(selectedWeek) },
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("export_single_docx_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = "Lưu file Word tuần này"
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Lưu Tuần ${selectedWeek.weekNumber}")
                }

                Button(
                    onClick = onSaveZipDownloads,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("export_zip_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Filled.FolderZip,
                        contentDescription = "Lưu cả 4 file Word dạng ZIP"
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Lưu 4 file (.ZIP)")
                }
            }

            OutlinedButton(
                onClick = { onShareWeekClick(selectedWeek) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("share_single_docx_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = "Mở hoặc chia sẻ file Word Tuần ${selectedWeek.weekNumber}"
                )
                Spacer(Modifier.width(8.dp))
                Text("Mở / Chia sẻ file Word Tuần ${selectedWeek.weekNumber}")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(onClick = { onSaveWeekCustomFolder(selectedWeek) }) {
                    Text("Chọn thư mục khác (.docx)")
                }
                TextButton(onClick = onSaveZipCustomFolder) {
                    Text("Chọn thư mục khác (.zip)")
                }
            }

            HorizontalDivider()

            Text(
                text = "Lưu nhanh từng tuần vào Downloads:",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                batch.weeks.forEach { w ->
                    val done = w.weekNumber in exportedWeeks
                    OutlinedButton(
                        onClick = { onSaveWeekDownloads(w) },
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("quick_export_week_${w.weekNumber}"),
                        contentPadding = PaddingValues(horizontal = 4.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = if (done) "✓ T${w.weekNumber}" else "T${w.weekNumber}.docx",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditWeekBottomSheet(
    batch: GuidanceBatch,
    week: WeeklyLawDraft,
    onDismiss: () -> Unit,
    onSave: (WeeklyLawDraft, Boolean, Int, Int, String, String, String) -> Unit
) {
    var startDate by remember(week) { mutableStateOf(week.startDateStr) }
    var endDate by remember(week) { mutableStateOf(week.endDateStr) }
    var lawDocTitle by remember(week) { mutableStateOf(week.lawDocumentTitle) }
    var articleTitle by remember(week) { mutableStateOf(week.articleTitle) }
    var articleBody by remember(week) { mutableStateOf(week.articleBody) }
    var recalcDates by remember { mutableStateOf(true) }

    var monthText by remember(batch) { mutableStateOf(batch.month.toString()) }
    var yearText by remember(batch) { mutableStateOf(batch.year.toString()) }
    var baseCircular by remember(batch) { mutableStateOf(batch.baseCircularRef) }
    var divisionPlan by remember(batch) { mutableStateOf(batch.divisionPlanRef) }
    var regimentGuide by remember(batch) { mutableStateOf(batch.regimentGuideRef) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Chỉnh sửa nội dung Tuần ${week.weekNumber}",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = startDate,
                    onValueChange = { startDate = it },
                    label = { Text("Ngày đầu tuần (dd/MM/yyyy)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = endDate,
                    onValueChange = { endDate = it },
                    label = { Text("Ngày cuối tuần (dd/MM/yyyy)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Tự động tính lại Ngày văn bản (CN trước) & Quán triệt (+2 ngày)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = recalcDates,
                    onClick = { recalcDates = !recalcDates },
                    label = { Text(if (recalcDates) "Bật" else "Tắt") }
                )
            }

            OutlinedTextField(
                value = lawDocTitle,
                onValueChange = { lawDocTitle = it },
                label = { Text("Văn bản pháp luật tập trung phổ biến") },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = articleTitle,
                onValueChange = { articleTitle = it },
                label = { Text("Tiêu đề Điều luật") },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = articleBody,
                onValueChange = { articleBody = it },
                label = { Text("Nội dung chi tiết điều luật") },
                minLines = 5,
                maxLines = 12,
                modifier = Modifier.fillMaxWidth()
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            Text(
                text = "Căn cứ chung của tháng",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = monthText,
                    onValueChange = { monthText = it },
                    label = { Text("Tháng") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = yearText,
                    onValueChange = { yearText = it },
                    label = { Text("Năm") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = divisionPlan,
                onValueChange = { divisionPlan = it },
                label = { Text("Kế hoạch Sư đoàn") },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = regimentGuide,
                onValueChange = { regimentGuide = it },
                label = { Text("Hướng dẫn Trung đoàn") },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = baseCircular,
                onValueChange = { baseCircular = it },
                label = { Text("Công văn gốc (599/HĐ-TH)") },
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Hủy")
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        val updated = week.copy(
                            startDateStr = startDate.trim(),
                            endDateStr = endDate.trim(),
                            lawDocumentTitle = lawDocTitle.trim(),
                            articleTitle = articleTitle.trim(),
                            articleBody = articleBody.trim(),
                            needsVerification = articleBody.isBlank()
                        )
                        onSave(
                            updated,
                            recalcDates,
                            monthText.toIntOrNull() ?: batch.month,
                            yearText.toIntOrNull() ?: batch.year,
                            baseCircular.trim(),
                            divisionPlan.trim(),
                            regimentGuide.trim()
                        )
                    },
                    modifier = Modifier.testTag("save_edit_week_button")
                ) {
                    Text("Lưu thay đổi")
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun EmptyPreviewState(
    onGoToCompose: () -> Unit,
    onLoadSamplePreset: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.NoteAdd,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(56.dp)
            )
            Text(
                text = "Chưa có biên bản nào được tạo",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Tải ảnh hoặc file Hướng dẫn ở mục Soạn thảo để AI tạo tự động 4 biên bản tuần.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onGoToCompose,
                    modifier = Modifier.testTag("empty_go_compose_button")
                ) {
                    Text("Về Soạn thảo")
                }
                OutlinedButton(
                    onClick = onLoadSamplePreset,
                    modifier = Modifier.testTag("empty_load_sample_button")
                ) {
                    Text("Xem mẫu T12/2026")
                }
            }
        }
    }
}

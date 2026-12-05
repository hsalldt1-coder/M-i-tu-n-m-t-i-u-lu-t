package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.screens.ArchiveScreen
import com.example.ui.screens.ComposeTabScreen
import com.example.ui.screens.PreviewExportScreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoiTuanMotDieuLuatApp(
    viewModel: MainViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val savedBatches by viewModel.savedBatches.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.toastMessage) {
        val msg = uiState.toastMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    LaunchedEffect(uiState.analysisState) {
        val state = uiState.analysisState
        if (state is AnalysisState.Success) {
            snackbarHostState.showSnackbar(state.message)
            viewModel.dismissAnalysisBanner()
        }
    }

    // Back navigation returns from secondary tabs to Compose tab
    BackHandler(enabled = uiState.activeTab != AppTab.COMPOSE) {
        viewModel.selectTab(AppTab.COMPOSE)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = when (uiState.activeTab) {
                                AppTab.COMPOSE -> "Soạn Thảo Hướng Dẫn"
                                AppTab.PREVIEW -> "Xem Trước & Xuất Word"
                                AppTab.ARCHIVE -> "Kho Lưu Trữ Nội Bộ"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    navigationIcon = {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = "Biểu tượng Sao Vàng",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(start = 12.dp)
                        )
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.primary
                    )
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        NavigationBarItem(
                            selected = uiState.activeTab == AppTab.COMPOSE,
                            onClick = { viewModel.selectTab(AppTab.COMPOSE) },
                            icon = {
                                Icon(
                                    imageVector = if (uiState.activeTab == AppTab.COMPOSE) {
                                        Icons.Filled.EditNote
                                    } else {
                                        Icons.Outlined.EditNote
                                    },
                                    contentDescription = "Soạn thảo"
                                )
                            },
                            label = { Text("Soạn thảo") },
                            modifier = Modifier.testTag("nav_compose"),
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        )
                        NavigationBarItem(
                            selected = uiState.activeTab == AppTab.PREVIEW,
                            onClick = { viewModel.selectTab(AppTab.PREVIEW) },
                            icon = {
                                Icon(
                                    imageVector = if (uiState.activeTab == AppTab.PREVIEW) {
                                        Icons.AutoMirrored.Filled.Article
                                    } else {
                                        Icons.AutoMirrored.Outlined.Article
                                    },
                                    contentDescription = "Xem trước"
                                )
                            },
                            label = { Text("Xem & Xuất") },
                            modifier = Modifier.testTag("nav_preview"),
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        )
                        NavigationBarItem(
                            selected = uiState.activeTab == AppTab.ARCHIVE,
                            onClick = { viewModel.selectTab(AppTab.ARCHIVE) },
                            icon = {
                                Icon(
                                    imageVector = if (uiState.activeTab == AppTab.ARCHIVE) {
                                        Icons.Filled.History
                                    } else {
                                        Icons.Outlined.History
                                    },
                                    contentDescription = "Lưu trữ"
                                )
                            },
                            label = { Text("Lưu trữ (${savedBatches.size})") },
                            modifier = Modifier.testTag("nav_archive"),
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        NavigationRailItem(
                            selected = uiState.activeTab == AppTab.COMPOSE,
                            onClick = { viewModel.selectTab(AppTab.COMPOSE) },
                            icon = {
                                Icon(Icons.Filled.EditNote, contentDescription = "Soạn thảo")
                            },
                            label = { Text("Soạn thảo") },
                            modifier = Modifier.testTag("rail_compose"),
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        )
                        NavigationRailItem(
                            selected = uiState.activeTab == AppTab.PREVIEW,
                            onClick = { viewModel.selectTab(AppTab.PREVIEW) },
                            icon = {
                                Icon(Icons.AutoMirrored.Filled.Article, contentDescription = "Xem và xuất")
                            },
                            label = { Text("Xem & Xuất") },
                            modifier = Modifier.testTag("rail_preview"),
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        )
                        NavigationRailItem(
                            selected = uiState.activeTab == AppTab.ARCHIVE,
                            onClick = { viewModel.selectTab(AppTab.ARCHIVE) },
                            icon = {
                                Icon(Icons.Filled.History, contentDescription = "Lưu trữ")
                            },
                            label = { Text("Lưu trữ") },
                            modifier = Modifier.testTag("rail_archive"),
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        )
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (uiState.activeTab) {
                        AppTab.COMPOSE -> ComposeTabScreen(
                            uiState = uiState,
                            onBattalionChange = viewModel::setBattalion,
                            onCompanyChange = viewModel::setCompany,
                            onProvinceChange = viewModel::setProvince,
                            onCompilerRoleChange = viewModel::setCompilerRole,
                            onSignerNameChange = viewModel::setSignerName,
                            onAddAttachments = viewModel::addAttachments,
                            onRemoveAttachment = viewModel::removeAttachment,
                            onClearAttachments = viewModel::clearAttachments,
                            onAnalyzeClick = viewModel::analyzeAndGenerateBatch,
                            onLoadSamplePreset = viewModel::loadDecemberPreset,
                            onDismissError = viewModel::dismissAnalysisBanner,
                            onShowMessage = viewModel::showMessage
                        )

                        AppTab.PREVIEW -> PreviewExportScreen(
                            uiState = uiState,
                            onSelectWeek = viewModel::selectWeek,
                            onUpdateWeek = viewModel::updateWeekDraft,
                            onUpdateBatchMetadata = viewModel::updateBatchMetadata,
                            onResearchWeek = viewModel::researchWeekArticle,
                            onExportDocx = viewModel::exportWeekToDocx,
                            onExportZip = viewModel::exportAllWeeksToZip,
                            onSaveWeekToDownloads = viewModel::saveWeekToDownloads,
                            onSaveZipToDownloads = viewModel::saveAllWeeksZipToDownloads,
                            onShareWeekDocx = viewModel::prepareShareWeekDocx,
                            onShowMessage = viewModel::showMessage,
                            onGoToCompose = { viewModel.selectTab(AppTab.COMPOSE) },
                            onLoadSamplePreset = viewModel::loadDecemberPreset
                        )

                        AppTab.ARCHIVE -> ArchiveScreen(
                            batches = savedBatches,
                            searchQuery = uiState.archiveSearchQuery,
                            onSearchQueryChange = viewModel::updateArchiveSearch,
                            onOpenBatch = viewModel::openSavedBatch,
                            onDeleteBatch = viewModel::deleteSavedBatch
                        )
                    }
                }
            }
        }
    }
}

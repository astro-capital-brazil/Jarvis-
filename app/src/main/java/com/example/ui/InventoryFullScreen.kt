package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.intelligence.AutonomousDevPipelineState
import com.example.intelligence.CodeExecutionResult
import com.example.intelligence.CodeLanguage
import com.example.intelligence.GlobalHistoryEvent
import com.example.intelligence.HistoryDomain
import com.example.intelligence.LabPrototypeItem
import com.example.intelligence.VerifiedAppRecord
import com.example.ui.inventory.AppsAndMapWorkspacePane
import com.example.ui.inventory.AppsSubSection
import com.example.ui.inventory.CodeBaseTopTab
import com.example.ui.inventory.CodeBaseWorkspacePane
import com.example.ui.inventory.LabSubSection
import com.example.ui.inventory.LabWorkspacePane
import com.example.ui.inventory.TestSubSection
import com.example.ui.inventory.TestWorkspacePane
import com.example.ui.inventory.languageAccentColor
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HudSurface
import com.example.ui.theme.HudSurfaceBorder
import com.example.ui.theme.HudSurfaceElevated
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.StarkGold
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.JarvisViewModel

enum class InventoryCategoryTab(val label: String) {
    CODE_BASE("CODE BASE"),
    LAB("LAB"),
    TEST("TEST"),
    APPS("APPS")
}

@Composable
fun InventoryFullScreen(
    viewModel: JarvisViewModel,
    prototypes: List<LabPrototypeItem>,
    verifiedApps: List<VerifiedAppRecord>,
    autonomousPipeline: AutonomousDevPipelineState,
    codeExecutionResult: CodeExecutionResult?,
    globalHistory: List<GlobalHistoryEvent>,
    onBack: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    var activeCategory by remember { mutableStateOf(InventoryCategoryTab.CODE_BASE) }
    var codeBaseTab by remember { mutableStateOf(CodeBaseTopTab.CODE_EDITOR) }
    var labSubSection by remember { mutableStateOf(LabSubSection.PROTOTYPES) }
    var testSubSection by remember { mutableStateOf(TestSubSection.TEST_SUITES) }
    var appsSubSection by remember { mutableStateOf(AppsSubSection.VERIFIED_APPS) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var showLanguagePicker by remember { mutableStateOf(false) }

    // Shared CODE BASE / workspace state preserved across sections
    var selectedLang by remember { mutableStateOf(CodeLanguage.HTML) }
    var fileNameInput by remember { mutableStateOf("app_preview.html") }
    var codeEditorContent by remember { mutableStateOf(CodeLanguage.HTML.starterSnippet) }

    // Floating Code Base Support Dialog state
    var supportQuestion by remember { mutableStateOf("") }
    var supportReply by remember { mutableStateOf("") }
    var showFloatingSupportDialog by remember { mutableStateOf(false) }

    // Verified App inspection dialog state
    var openedVerifiedApp by remember { mutableStateOf<VerifiedAppRecord?>(null) }

    val requestedDestination by viewModel.requestedInventoryDestination.collectAsState()
    LaunchedEffect(requestedDestination) {
        when (requestedDestination) {
            "CODE_BASE" -> {
                activeCategory = InventoryCategoryTab.CODE_BASE
                viewModel.clearRequestedInventoryDestination()
            }
            "LAB" -> {
                activeCategory = InventoryCategoryTab.LAB
                viewModel.clearRequestedInventoryDestination()
            }
            "TEST" -> {
                activeCategory = InventoryCategoryTab.TEST
                viewModel.clearRequestedInventoryDestination()
            }
            "APPS" -> {
                activeCategory = InventoryCategoryTab.APPS
                viewModel.clearRequestedInventoryDestination()
            }
        }
    }

    val currentLangAccent = languageAccentColor(selectedLang)

    val menuSections = remember(activeCategory, codeBaseTab, labSubSection, testSubSection, appsSubSection, selectedLang, showHistorySheet) {
        val list = mutableListOf<GptMenuSection>()

        // 1. ACTIVE WORKSPACE SUB-SECTIONS (Contextual at top)
        when (activeCategory) {
            InventoryCategoryTab.CODE_BASE -> {
                list.add(
                    GptMenuSection(
                        heading = "CODE BASE TOOLS",
                        items = listOf(
                            GptMenuActionItem(
                                label = "Language (${selectedLang.displayName})",
                                icon = Icons.Filled.Translate,
                                testTag = "inventory_menu_language_btn",
                                badgeText = ".${selectedLang.extension}",
                                accentColor = currentLangAccent,
                                onClick = {
                                    showLanguagePicker = true
                                    activeCategory = InventoryCategoryTab.CODE_BASE
                                    showHistorySheet = false
                                }
                            ),
                            GptMenuActionItem(
                                label = "Code Editor",
                                icon = Icons.Filled.Code,
                                testTag = "codebase_subtab_code_editor",
                                selected = activeCategory == InventoryCategoryTab.CODE_BASE && codeBaseTab == CodeBaseTopTab.CODE_EDITOR && !showHistorySheet,
                                accentColor = currentLangAccent,
                                onClick = {
                                    activeCategory = InventoryCategoryTab.CODE_BASE
                                    codeBaseTab = CodeBaseTopTab.CODE_EDITOR
                                    showHistorySheet = false
                                }
                            ),
                            GptMenuActionItem(
                                label = "AI Lab",
                                icon = Icons.Filled.AutoAwesome,
                                testTag = "codebase_subtab_ai_lab",
                                selected = activeCategory == InventoryCategoryTab.CODE_BASE && codeBaseTab == CodeBaseTopTab.AI_LAB && !showHistorySheet,
                                accentColor = StarkGold,
                                onClick = {
                                    activeCategory = InventoryCategoryTab.CODE_BASE
                                    codeBaseTab = CodeBaseTopTab.AI_LAB
                                    showHistorySheet = false
                                }
                            ),
                            GptMenuActionItem(
                                label = "Live Preview",
                                icon = Icons.Filled.Visibility,
                                testTag = "codebase_subtab_preview",
                                selected = activeCategory == InventoryCategoryTab.CODE_BASE && codeBaseTab == CodeBaseTopTab.PREVIEW && !showHistorySheet,
                                accentColor = ArcCyan,
                                onClick = {
                                    activeCategory = InventoryCategoryTab.CODE_BASE
                                    codeBaseTab = CodeBaseTopTab.PREVIEW
                                    showHistorySheet = false
                                }
                            ),
                            GptMenuActionItem(
                                label = "Support Docs",
                                icon = Icons.Filled.SupportAgent,
                                testTag = "codebase_subtab_support",
                                selected = activeCategory == InventoryCategoryTab.CODE_BASE && codeBaseTab == CodeBaseTopTab.SUPPORT && !showHistorySheet,
                                accentColor = EmeraldOnline,
                                onClick = {
                                    activeCategory = InventoryCategoryTab.CODE_BASE
                                    codeBaseTab = CodeBaseTopTab.SUPPORT
                                    showHistorySheet = false
                                }
                            )
                        )
                    )
                )
            }
            InventoryCategoryTab.LAB -> {
                list.add(
                    GptMenuSection(
                        heading = "LAB SECTIONS",
                        items = listOf(
                            GptMenuActionItem(
                                label = "AI Tools (21)",
                                icon = Icons.Filled.AutoAwesome,
                                testTag = "lab_subtab_ai_tools",
                                selected = labSubSection == LabSubSection.AI_TOOLS && !showHistorySheet,
                                onClick = { labSubSection = LabSubSection.AI_TOOLS; showHistorySheet = false }
                            ),
                            GptMenuActionItem(
                                label = "Ethical Hacking Lab",
                                icon = Icons.Filled.Security,
                                testTag = "lab_subtab_ethical_hacking",
                                selected = labSubSection == LabSubSection.ETHICAL_HACKING && !showHistorySheet,
                                onClick = { labSubSection = LabSubSection.ETHICAL_HACKING; showHistorySheet = false }
                            ),
                            GptMenuActionItem(
                                label = "Prototypes & Sim",
                                icon = Icons.Filled.Science,
                                testTag = "lab_subtab_prototypes",
                                selected = labSubSection == LabSubSection.PROTOTYPES && !showHistorySheet,
                                onClick = { labSubSection = LabSubSection.PROTOTYPES; showHistorySheet = false }
                            ),
                            GptMenuActionItem(
                                label = "Lab Sandbox",
                                icon = Icons.Filled.Shield,
                                testTag = "lab_subtab_lab_sandbox",
                                selected = labSubSection == LabSubSection.LAB_SANDBOX && !showHistorySheet,
                                onClick = { labSubSection = LabSubSection.LAB_SANDBOX; showHistorySheet = false }
                            )
                        )
                    )
                )
            }
            InventoryCategoryTab.TEST -> {
                list.add(
                    GptMenuSection(
                        heading = "TEST SECTIONS",
                        items = listOf(
                            GptMenuActionItem(
                                label = "6 Test Suites",
                                icon = Icons.Filled.FactCheck,
                                testTag = "test_subtab_test_suites",
                                selected = testSubSection == TestSubSection.TEST_SUITES && !showHistorySheet,
                                onClick = { testSubSection = TestSubSection.TEST_SUITES; showHistorySheet = false }
                            ),
                            GptMenuActionItem(
                                label = "Prototype QA Pipeline",
                                icon = Icons.Filled.Science,
                                testTag = "test_subtab_prototype_qa",
                                selected = testSubSection == TestSubSection.PROTOTYPE_QA && !showHistorySheet,
                                onClick = { testSubSection = TestSubSection.PROTOTYPE_QA; showHistorySheet = false }
                            ),
                            GptMenuActionItem(
                                label = "Test Sandbox",
                                icon = Icons.Filled.Shield,
                                testTag = "test_subtab_test_sandbox",
                                selected = testSubSection == TestSubSection.TEST_SANDBOX && !showHistorySheet,
                                onClick = { testSubSection = TestSubSection.TEST_SANDBOX; showHistorySheet = false }
                            )
                        )
                    )
                )
            }
            InventoryCategoryTab.APPS -> {
                list.add(
                    GptMenuSection(
                        heading = "APPS SECTIONS",
                        items = listOf(
                            GptMenuActionItem(
                                label = "Verified Apps",
                                icon = Icons.Filled.Verified,
                                testTag = "apps_subtab_verified_apps",
                                selected = appsSubSection == AppsSubSection.VERIFIED_APPS && !showHistorySheet,
                                onClick = { appsSubSection = AppsSubSection.VERIFIED_APPS; showHistorySheet = false }
                            ),
                            GptMenuActionItem(
                                label = "Live Project Map",
                                icon = Icons.Filled.Map,
                                testTag = "apps_subtab_project_map",
                                selected = appsSubSection == AppsSubSection.PROJECT_MAP && !showHistorySheet,
                                onClick = { appsSubSection = AppsSubSection.PROJECT_MAP; showHistorySheet = false }
                            ),
                            GptMenuActionItem(
                                label = "Self-Dev & Evolution",
                                icon = Icons.Filled.AutoFixHigh,
                                testTag = "apps_subtab_self_dev",
                                selected = appsSubSection == AppsSubSection.SELF_DEV && !showHistorySheet,
                                onClick = { appsSubSection = AppsSubSection.SELF_DEV; showHistorySheet = false }
                            )
                        )
                    )
                )
            }
        }

        // 2. PRIMARY WORKSPACES (Always available)
        list.add(
            GptMenuSection(
                heading = "WORKSPACES",
                items = listOf(
                    GptMenuActionItem(
                        label = "CODE BASE",
                        icon = Icons.Filled.Code,
                        testTag = "inventory_tab_code_base",
                        selected = activeCategory == InventoryCategoryTab.CODE_BASE && !showHistorySheet,
                        accentColor = ArcCyan,
                        onClick = {
                            activeCategory = InventoryCategoryTab.CODE_BASE
                            showHistorySheet = false
                        }
                    ),
                    GptMenuActionItem(
                        label = "LAB",
                        icon = Icons.Filled.Science,
                        testTag = "inventory_tab_lab",
                        selected = activeCategory == InventoryCategoryTab.LAB && !showHistorySheet,
                        accentColor = ArcCyan,
                        onClick = {
                            activeCategory = InventoryCategoryTab.LAB
                            showHistorySheet = false
                        }
                    ),
                    GptMenuActionItem(
                        label = "TEST",
                        icon = Icons.Filled.FactCheck,
                        testTag = "inventory_tab_test",
                        selected = activeCategory == InventoryCategoryTab.TEST && !showHistorySheet,
                        accentColor = ArcCyan,
                        onClick = {
                            activeCategory = InventoryCategoryTab.TEST
                            showHistorySheet = false
                        }
                    ),
                    GptMenuActionItem(
                        label = "APPS",
                        icon = Icons.Filled.Apps,
                        testTag = "inventory_tab_apps",
                        selected = activeCategory == InventoryCategoryTab.APPS && !showHistorySheet,
                        accentColor = ArcCyan,
                        onClick = {
                            activeCategory = InventoryCategoryTab.APPS
                            showHistorySheet = false
                        }
                    ),
                    GptMenuActionItem(
                        label = "Workspace History",
                        icon = Icons.Filled.History,
                        testTag = "inventory_menu_history_btn",
                        selected = showHistorySheet,
                        accentColor = StarkGold,
                        onClick = {
                            showHistorySheet = true
                        }
                    )
                )
            )
        )

        list
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .navigationBarsPadding()
            .testTag("inventory_fullscreen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // GPT-style Workspace Top Bar with ☰ Menu
            GptWorkspaceTopBar(
                title = "Inventory",
                subtitle = when {
                    showHistorySheet -> "Global Activity History"
                    activeCategory == InventoryCategoryTab.CODE_BASE -> "${selectedLang.displayName} • $fileNameInput"
                    activeCategory == InventoryCategoryTab.LAB -> "LAB • ${labSubSection.label}"
                    activeCategory == InventoryCategoryTab.TEST -> "TEST • ${testSubSection.label}"
                    activeCategory == InventoryCategoryTab.APPS -> "APPS • ${appsSubSection.label}"
                    else -> activeCategory.label
                },
                accentColor = if (activeCategory == InventoryCategoryTab.CODE_BASE) currentLangAccent else ArcCyan,
                menuButtonTestTag = "inventory_gpt_menu_btn",
                rightBadgeText = if (showHistorySheet) "History" else activeCategory.label,
                onOpenMenu = { menuOpen = true }
            )

            if (showHistorySheet) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        GlobalHistorySection(
                            events = globalHistory,
                            domainFilter = HistoryDomain.INVENTORY,
                            historyStore = viewModel.globalHistoryStore,
                            onClearDomain = { viewModel.clearHistoryForDomain(it) }
                        )
                    }
                }
            } else {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (activeCategory) {
                        InventoryCategoryTab.CODE_BASE -> {
                            CodeBaseWorkspacePane(
                                viewModel = viewModel,
                                activeSubTab = codeBaseTab,
                                onSelectSubTab = { codeBaseTab = it },
                                selectedLang = selectedLang,
                                onSelectLang = { selectedLang = it },
                                fileNameInput = fileNameInput,
                                onUpdateFileName = { fileNameInput = it },
                                codeEditorContent = codeEditorContent,
                                onUpdateCodeContent = { codeEditorContent = it },
                                codeExecutionResult = codeExecutionResult,
                                onSentToLab = { activeCategory = InventoryCategoryTab.LAB },
                                onSentToTest = { activeCategory = InventoryCategoryTab.TEST },
                                showLanguagePicker = showLanguagePicker,
                                onDismissLanguagePicker = { showLanguagePicker = false }
                            )
                        }

                        InventoryCategoryTab.LAB -> {
                            LabWorkspacePane(
                                viewModel = viewModel,
                                subSection = labSubSection,
                                prototypes = prototypes,
                                selectedLang = selectedLang,
                                activeCodeContent = codeEditorContent,
                                onEditPrototypeInCodeBase = { proto ->
                                    selectedLang = proto.primaryLanguage
                                    fileNameInput = proto.entryFilePath.ifBlank { "${proto.name.lowercase().replace(" ", "_")}.${proto.primaryLanguage.extension}" }
                                    codeEditorContent = proto.sourceCode
                                    activeCategory = InventoryCategoryTab.CODE_BASE
                                    codeBaseTab = CodeBaseTopTab.CODE_EDITOR
                                },
                                onSentPrototypeToTest = { activeCategory = InventoryCategoryTab.TEST }
                            )
                        }

                        InventoryCategoryTab.TEST -> {
                            TestWorkspacePane(
                                viewModel = viewModel,
                                subSection = testSubSection,
                                prototypes = prototypes,
                                autonomousPipeline = autonomousPipeline,
                                activeFileName = fileNameInput,
                                activeLanguage = selectedLang,
                                activeCodeContent = codeEditorContent,
                                onPromotedToApps = { activeCategory = InventoryCategoryTab.APPS }
                            )
                        }

                        InventoryCategoryTab.APPS -> {
                            AppsAndMapWorkspacePane(
                                viewModel = viewModel,
                                subSection = appsSubSection,
                                verifiedApps = verifiedApps,
                                activeFileName = fileNameInput,
                                activeLanguage = selectedLang,
                                activeCodeContent = codeEditorContent,
                                onOpenVerifiedApp = { app -> openedVerifiedApp = app },
                                onOpenSourceInEditor = { app ->
                                    fileNameInput = app.entryFilePath
                                    selectedLang = app.primaryLanguage
                                    codeEditorContent = app.sourceCode
                                    activeCategory = InventoryCategoryTab.CODE_BASE
                                    codeBaseTab = CodeBaseTopTab.CODE_EDITOR
                                }
                            )
                        }
                    }
                }
            }
        }

        // STRICT VISIBILITY RULE: Floating Support Icon appears inside CODE BASE tabs except during full-screen Preview
        if (!showHistorySheet && activeCategory == InventoryCategoryTab.CODE_BASE && codeBaseTab != CodeBaseTopTab.PREVIEW) {
            FloatingActionButton(
                onClick = { showFloatingSupportDialog = true },
                containerColor = ArcCyan,
                contentColor = Color.Black,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(18.dp)
                    .testTag("codebase_floating_support_btn")
            ) {
                Icon(Icons.Filled.SupportAgent, contentDescription = "Code Base Support")
            }
        }

        if (showFloatingSupportDialog && activeCategory == InventoryCategoryTab.CODE_BASE && codeBaseTab != CodeBaseTopTab.PREVIEW) {
            BackHandler { showFloatingSupportDialog = false }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.65f))
                    .clickable { showFloatingSupportDialog = false }
                    .padding(18.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = HudSurface,
                    border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 520.dp)
                        .clickable(enabled = false) {}
                        .testTag("codebase_support_dialog")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Code Base Support • $fileNameInput",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedTextField(
                            value = supportQuestion,
                            onValueChange = { supportQuestion = it },
                            label = { Text("Ask about this code, syntax, or how to build something") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("codebase_support_popup_input")
                        )
                        if (supportReply.isNotBlank()) {
                            Surface(
                                color = HudSurfaceElevated,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 220.dp)
                            ) {
                                Text(
                                    text = supportReply,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ArcCyan,
                                    modifier = Modifier
                                        .verticalScroll(rememberScrollState())
                                        .padding(10.dp)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = { showFloatingSupportDialog = false }) {
                                Text("Close")
                            }
                            Spacer(Modifier.size(8.dp))
                            Button(
                                onClick = {
                                    val codeAnswer = viewModel.inventoryWorkspaceEngine.answerCodeBaseQuestion(
                                        fileNameInput, selectedLang, codeEditorContent, supportQuestion
                                    )
                                    val docSupport = viewModel.aiLabEngine.querySupportDocumentation(
                                        language = selectedLang,
                                        query = supportQuestion,
                                        currentCode = codeEditorContent
                                    )
                                    supportReply = "$codeAnswer\n\n$docSupport"
                                },
                                modifier = Modifier.testTag("codebase_support_popup_submit")
                            ) { Text("Inspect") }
                        }
                    }
                }
            }
        }

        // GPT-Style Workspace Menu Drawer with top Dashboard button
        GptWorkspaceMenuDrawer(
            visible = menuOpen,
            workspaceTitle = "Inventory",
            dashboardTestTag = "inventory_back_btn",
            sections = menuSections,
            onDashboardClick = onBack,
            onDismiss = { menuOpen = false }
        )
    }

    openedVerifiedApp?.let { app ->
        AlertDialog(
            onDismissRequest = { openedVerifiedApp = null },
            containerColor = HudSurface,
            title = {
                Text(
                    "${app.name} (v${app.versionHistory.firstOrNull() ?: "1.0.0"})",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Architecture: ${app.architectureSummary}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Text("Config: ${app.configurationSummary}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Text("QA Evidence: ${app.qaReportSummary}", style = MaterialTheme.typography.labelSmall, color = EmeraldOnline)
                    Text("Versions: ${app.versionHistory.joinToString(" -> ")}", style = MaterialTheme.typography.labelSmall, color = StarkGold)
                }
            },
            confirmButton = {
                Button(onClick = {
                    fileNameInput = app.entryFilePath
                    selectedLang = app.primaryLanguage
                    codeEditorContent = app.sourceCode
                    viewModel.executeInventoryCode(app.primaryLanguage, app.entryFilePath, app.sourceCode)
                    openedVerifiedApp = null
                    activeCategory = InventoryCategoryTab.CODE_BASE
                    codeBaseTab = CodeBaseTopTab.PREVIEW
                }) { Text("Launch in Preview") }
            },
            dismissButton = {
                TextButton(onClick = { openedVerifiedApp = null }) { Text("Close") }
            }
        )
    }
}

package com.testradar.app.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.testradar.app.data.local.SettingsRepository
import com.testradar.app.data.local.TestRadarDatabase
import com.testradar.app.data.local.TestRepository
import com.testradar.app.data.model.AppSettings
import com.testradar.app.data.model.ColorSeed
import com.testradar.app.data.model.ParsedTestDraft
import com.testradar.app.data.model.TestItem
import com.testradar.app.data.model.TestType
import com.testradar.app.data.model.ThemeMode
import com.testradar.app.data.parser.ParseResult
import com.testradar.app.data.parser.ParserEngine
import com.testradar.app.data.parser.PolishDateParser
import com.testradar.app.data.parser.ScreenshotParserCoordinator
import com.testradar.app.notifications.ReminderScheduler
import com.testradar.app.ui.components.AppTab
import com.testradar.app.util.IcsExporter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

enum class ScheduleViewMode {
    LIST,
    WEEKLY
}

data class TestRadarUiState(
    val tests: List<TestItem> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val selectedTab: AppTab = AppTab.SCHEDULE,
    val viewMode: ScheduleViewMode = ScheduleViewMode.LIST,
    val selectedSubject: String? = null,
    val hideStudied: Boolean = false,
    val isParsing: Boolean = false,
    val parsingStatus: String = "",
    val reviewDrafts: List<ParsedTestDraft>? = null,
    val lastParserEngine: ParserEngine? = null,
    val editingTest: TestItem? = null,
    val showAddModal: Boolean = false,
    val snackbarMessage: String? = null
)

private data class LocalUiState(
    val selectedTab: AppTab = AppTab.SCHEDULE,
    val viewMode: ScheduleViewMode = ScheduleViewMode.LIST,
    val selectedSubject: String? = null,
    val hideStudied: Boolean = false,
    val isParsing: Boolean = false,
    val parsingStatus: String = "",
    val reviewDrafts: List<ParsedTestDraft>? = null,
    val lastParserEngine: ParserEngine? = null,
    val editingTest: TestItem? = null,
    val showAddModal: Boolean = false,
    val snackbarMessage: String? = null
)

class TestRadarViewModel(application: Application) : AndroidViewModel(application) {

    private val db = TestRadarDatabase.getInstance(application)
    private val testRepo = TestRepository(db.testDao())
    private val settingsRepo = SettingsRepository(application)
    private val coordinator = ScreenshotParserCoordinator(application)

    private val localState = MutableStateFlow(LocalUiState())

    val uiState: StateFlow<TestRadarUiState> = combine(
        testRepo.observeTests(),
        settingsRepo.settings,
        localState
    ) { tests, settings, local ->
        TestRadarUiState(
            tests = tests,
            settings = settings,
            selectedTab = local.selectedTab,
            viewMode = local.viewMode,
            selectedSubject = local.selectedSubject,
            hideStudied = local.hideStudied,
            isParsing = local.isParsing,
            parsingStatus = local.parsingStatus,
            reviewDrafts = local.reviewDrafts,
            lastParserEngine = local.lastParserEngine,
            editingTest = local.editingTest,
            showAddModal = local.showAddModal,
            snackbarMessage = local.snackbarMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TestRadarUiState()
    )

    init {
        // Keep native Android alarms synced off the main thread whenever tests or reminder settings change
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            combine(testRepo.observeTests(), settingsRepo.settings) { tests, settings ->
                tests to settings
            }.collect { (tests, settings) ->
                runCatching {
                    ReminderScheduler.syncAll(getApplication(), tests, settings)
                }
            }
        }
    }

    fun selectTab(tab: AppTab) = localState.update { it.copy(selectedTab = tab) }

    fun setViewMode(mode: ScheduleViewMode) = localState.update { it.copy(viewMode = mode) }

    fun selectSubjectFilter(subject: String?) = localState.update {
        it.copy(selectedSubject = if (it.selectedSubject == subject) null else subject)
    }

    fun toggleHideStudied() = localState.update { it.copy(hideStudied = !it.hideStudied) }

    fun clearSnackbar() = localState.update { it.copy(snackbarMessage = null) }

    fun parseScreenshots(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val currentSettings = settingsRepo.current()
            val willUseOffline = currentSettings.useOfflineOcr || currentSettings.geminiApiKey.isBlank()
            val status = if (willUseOffline) {
                "Running offline OCR on ${uris.size} screenshot${if (uris.size > 1) "s" else ""}..."
            } else {
                "Extracting Polish Vulcan schedule with Gemini Vision..."
            }

            localState.update {
                it.copy(
                    selectedTab = AppTab.SCHEDULE,
                    isParsing = true,
                    parsingStatus = status
                )
            }

            val existing = testRepo.getAllTests()
            val result = coordinator.parseUris(
                uris = uris,
                settings = currentSettings,
                existingTests = existing
            )

            when (result) {
                is ParseResult.Error -> {
                    localState.update {
                        it.copy(
                            isParsing = false,
                            snackbarMessage = result.message
                        )
                    }
                }
                is ParseResult.Success -> {
                    if (result.drafts.isEmpty()) {
                        val hint = if (result.engineUsed == ParserEngine.OFFLINE_OCR && currentSettings.geminiApiKey.isBlank()) {
                            "No tests detected via Offline OCR. Try adding a free Gemini API key in Settings for higher accuracy."
                        } else {
                            "No upcoming tests found in the selected screenshot(s)."
                        }
                        localState.update {
                            it.copy(
                                isParsing = false,
                                snackbarMessage = hint
                            )
                        }
                    } else {
                        localState.update {
                            it.copy(
                                isParsing = false,
                                reviewDrafts = result.drafts,
                                lastParserEngine = result.engineUsed
                            )
                        }
                    }
                }
            }
        }
    }

    fun updateReviewDraft(updated: ParsedTestDraft) {
        localState.update { state ->
            val current = state.reviewDrafts ?: return@update state
            state.copy(reviewDrafts = current.map { if (it.id == updated.id) updated else it })
        }
    }

    fun removeReviewDraft(draftId: String) {
        localState.update { state ->
            val remaining = state.reviewDrafts?.filterNot { it.id == draftId }
            state.copy(reviewDrafts = remaining?.takeIf { it.isNotEmpty() })
        }
    }

    fun addEmptyReviewDraft() {
        val tomorrow = LocalDate.now().plusDays(1).format(DateTimeFormatter.ISO_LOCAL_DATE)
        val blank = ParsedTestDraft(
            subject = "",
            type = TestType.SPRAWDZIAN,
            dateIso = tomorrow,
            topic = ""
        )
        localState.update { state ->
            val list = state.reviewDrafts.orEmpty() + blank
            state.copy(reviewDrafts = list)
        }
    }

    fun dismissReviewSheet() = localState.update { it.copy(reviewDrafts = null) }

    fun saveReviewedDrafts() {
        val drafts = localState.value.reviewDrafts ?: return
        viewModelScope.launch {
            val normalized = drafts.mapNotNull { draft ->
                val iso = PolishDateParser.parseToIso(draft.dateIso) ?: return@mapNotNull null
                val subject = draft.subject.trim()
                if (subject.isBlank()) return@mapNotNull null
                draft.copy(subject = subject, dateIso = iso, topic = draft.topic.trim())
            }
            val count = testRepo.saveDraftsWithDedupe(normalized)
            localState.update {
                it.copy(
                    reviewDrafts = null,
                    snackbarMessage = if (count > 0) "Saved $count test${if (count == 1) "" else "s"} to your radar"
                    else "No valid tests to save"
                )
            }
        }
    }

    fun openAddModal() = localState.update { it.copy(showAddModal = true, editingTest = null) }

    fun openEditModal(item: TestItem) = localState.update { it.copy(editingTest = item, showAddModal = false) }

    fun dismissEditModal() = localState.update { it.copy(editingTest = null, showAddModal = false) }

    fun saveTestItem(
        existingId: Long?,
        subject: String,
        type: TestType,
        rawDate: String,
        topic: String,
        isStudied: Boolean
    ) {
        val cleanSubject = subject.trim()
        val isoDate = PolishDateParser.parseToIso(rawDate)
        if (cleanSubject.isBlank() || isoDate == null) {
            localState.update { it.copy(snackbarMessage = "Enter a subject and valid date (YYYY-MM-DD or DD.MM.YYYY).") }
            return
        }

        viewModelScope.launch {
            if (existingId != null && existingId > 0L) {
                testRepo.updateTest(
                    TestItem(
                        id = existingId,
                        subject = cleanSubject,
                        type = type,
                        dateIso = isoDate,
                        topic = topic.trim(),
                        isStudied = isStudied
                    )
                )
            } else {
                testRepo.saveDraftsWithDedupe(
                    listOf(
                        ParsedTestDraft(
                            subject = cleanSubject,
                            type = type,
                            dateIso = isoDate,
                            topic = topic.trim()
                        )
                    )
                )
            }
            localState.update {
                it.copy(
                    editingTest = null,
                    showAddModal = false,
                    snackbarMessage = "Saved $cleanSubject"
                )
            }
        }
    }

    fun toggleStudied(item: TestItem) {
        viewModelScope.launch {
            testRepo.setStudied(item.id, !item.isStudied)
        }
    }

    fun deleteTest(item: TestItem) {
        viewModelScope.launch {
            testRepo.deleteTest(item.id)
            localState.update { it.copy(snackbarMessage = "Removed ${item.subject}") }
        }
    }

    fun seedSampleVulcanTests() {
        viewModelScope.launch {
            val today = LocalDate.now()
            val fmt = DateTimeFormatter.ISO_LOCAL_DATE
            val samples = listOf(
                ParsedTestDraft(
                    subject = "Matematyka",
                    type = TestType.SPRAWDZIAN,
                    dateIso = today.plusDays(1).format(fmt),
                    topic = "Funkcja kwadratowa, postać kanoniczna i równania"
                ),
                ParsedTestDraft(
                    subject = "Fizyka",
                    type = TestType.KARTKOWKA,
                    dateIso = today.plusDays(2).format(fmt),
                    topic = "Zasady dynamiki Newtona i tarcie"
                ),
                ParsedTestDraft(
                    subject = "Język angielski",
                    type = TestType.SPRAWDZIAN,
                    dateIso = today.plusDays(4).format(fmt),
                    topic = "Unit 5: Conditionals, Passive Voice & słownictwo"
                ),
                ParsedTestDraft(
                    subject = "Historia",
                    type = TestType.PRACA_KLASOWA,
                    dateIso = today.plusDays(8).format(fmt),
                    topic = "Dwudziestolecie międzywojenne w Polsce"
                )
            )
            testRepo.saveDraftsWithDedupe(samples)
            localState.update { it.copy(snackbarMessage = "Loaded 4 sample Vulcan tests") }
        }
    }

    fun exportSingleIcs(context: Context, item: TestItem) {
        val ok = IcsExporter.shareIcs(
            context = context,
            tests = listOf(item),
            settings = uiState.value.settings,
            fileName = "testradar_${item.dateIso}.ics"
        )
        if (!ok) {
            localState.update { it.copy(snackbarMessage = "Unable to export calendar file.") }
        }
    }

    fun exportAllUpcomingIcs(context: Context) {
        val today = LocalDate.now()
        val upcoming = uiState.value.tests.filter { it.daysUntil(today) >= 0L }
        if (upcoming.isEmpty()) {
            localState.update { it.copy(snackbarMessage = "No upcoming tests to export.") }
            return
        }
        val ok = IcsExporter.shareIcs(
            context = context,
            tests = upcoming,
            settings = uiState.value.settings,
            fileName = "testradar_upcoming.ics"
        )
        if (!ok) {
            localState.update { it.copy(snackbarMessage = "Unable to export calendar file.") }
        }
    }

    // Settings updates
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { settingsRepo.setThemeMode(mode) }
    fun setColorSeed(seed: ColorSeed) = viewModelScope.launch { settingsRepo.setColorSeed(seed) }
    fun setGeminiApiKey(key: String) = viewModelScope.launch { settingsRepo.setGeminiApiKey(key) }
    fun setGeminiModel(model: String) = viewModelScope.launch { settingsRepo.setGeminiModel(model) }
    fun setUseOfflineOcr(enabled: Boolean) = viewModelScope.launch { settingsRepo.setUseOfflineOcr(enabled) }
    fun setRemindersEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.setRemindersEnabled(enabled) }

    fun toggleReminderOffset(days: Int) = viewModelScope.launch {
        val current = uiState.value.settings.reminderOffsetsDays.toMutableList()
        if (days in current) {
            if (current.size > 1) current.remove(days)
        } else {
            current.add(days)
        }
        settingsRepo.setReminderOffsets(current)
    }

    fun setReminderTime(hour: Int, minute: Int) = viewModelScope.launch {
        settingsRepo.setReminderTime(hour, minute)
    }
}

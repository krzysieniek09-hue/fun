package com.testradar.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.testradar.app.data.local.SettingsRepository
import com.testradar.app.data.local.TestRadarDatabase
import com.testradar.app.data.local.TestRepository
import com.testradar.app.data.model.AppLanguage
import com.testradar.app.data.model.AppSettings
import com.testradar.app.data.model.ColorSeed
import com.testradar.app.data.model.ParsedTestDraft
import com.testradar.app.data.model.StudyCheckItem
import com.testradar.app.data.model.TestItem
import com.testradar.app.data.model.TestType
import com.testradar.app.data.model.ThemeMode
import com.testradar.app.data.parser.ApiKeyCheckResult
import com.testradar.app.data.parser.GeminiVisionParser
import com.testradar.app.data.parser.ParseResult
import com.testradar.app.data.parser.ParserEngine
import com.testradar.app.data.parser.PolishDateParser
import com.testradar.app.data.parser.ScreenshotParserCoordinator
import com.testradar.app.notifications.ReminderScheduler
import com.testradar.app.ui.components.AppTab
import com.testradar.app.ui.theme.stringsFor
import com.testradar.app.util.IcsExporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

enum class ScheduleViewMode {
    LIST,
    WEEKLY,
    MONTHLY
}

sealed interface ApiKeyTestState {
    data object Idle : ApiKeyTestState
    data object Testing : ApiKeyTestState
    data class Success(val message: String) : ApiKeyTestState
    data class Error(val message: String) : ApiKeyTestState
}

sealed interface UiEffect {
    data class ShareIcsUri(val uri: Uri, val isPolish: Boolean) : UiEffect
    data class SharePlainText(val text: String, val chooserTitle: String) : UiEffect
}

data class TestRadarUiState(
    val tests: List<TestItem> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val today: LocalDate = LocalDate.now(),
    val selectedTab: AppTab = AppTab.SCHEDULE,
    val viewMode: ScheduleViewMode = ScheduleViewMode.LIST,
    val selectedSubject: String? = null,
    val searchQuery: String = "",
    val hideStudied: Boolean = false,
    val onlyHighPriority: Boolean = false,
    val showStatsSheet: Boolean = false,
    val isParsing: Boolean = false,
    val parsingStatus: String = "",
    val reviewDrafts: List<ParsedTestDraft>? = null,
    val lastParserEngine: ParserEngine? = null,
    val editingTest: TestItem? = null,
    val prefillDateIso: String? = null,
    val showAddModal: Boolean = false,
    val snackbarMessage: String? = null,
    val snackbarId: Long = 0L,
    val canUndoDelete: Boolean = false,
    val canRetryOfflineOcr: Boolean = false,
    val pendingQuickScan: Boolean = false,
    val apiKeyTestState: ApiKeyTestState = ApiKeyTestState.Idle
)

private data class LocalUiState(
    val today: LocalDate = LocalDate.now(),
    val selectedTab: AppTab = AppTab.SCHEDULE,
    val viewMode: ScheduleViewMode = ScheduleViewMode.LIST,
    val selectedSubject: String? = null,
    val searchQuery: String = "",
    val hideStudied: Boolean = false,
    val onlyHighPriority: Boolean = false,
    val showStatsSheet: Boolean = false,
    val isParsing: Boolean = false,
    val parsingStatus: String = "",
    val reviewDrafts: List<ParsedTestDraft>? = null,
    val lastParserEngine: ParserEngine? = null,
    val editingTest: TestItem? = null,
    val prefillDateIso: String? = null,
    val showAddModal: Boolean = false,
    val snackbarMessage: String? = null,
    val snackbarId: Long = 0L,
    val canUndoDelete: Boolean = false,
    val canRetryOfflineOcr: Boolean = false,
    val pendingQuickScan: Boolean = false,
    val apiKeyTestState: ApiKeyTestState = ApiKeyTestState.Idle
)

private data class ReminderSyncSlice(
    val remindersEnabled: Boolean,
    val reminderOffsetsDays: List<Int>,
    val reminderHour: Int,
    val reminderMinute: Int,
    val morningBriefingEnabled: Boolean,
    val morningBriefingHour: Int,
    val morningBriefingMinute: Int,
    val language: AppLanguage
)

class TestRadarViewModel(application: Application) : AndroidViewModel(application) {

    private val db = TestRadarDatabase.getInstance(application)
    private val testRepo = TestRepository(db.testDao(), db)
    private val settingsRepo = SettingsRepository(application)
    private val geminiParser = GeminiVisionParser()
    private val coordinator = ScreenshotParserCoordinator(application, geminiParser)

    private val localState = MutableStateFlow(LocalUiState())
    private val effectChannel = Channel<UiEffect>(Channel.BUFFERED)
    val effects: Flow<UiEffect> = effectChannel.receiveAsFlow()

    private var lastDeletedTest: TestItem? = null
    private var lastFailedGeminiUris: List<Uri> = emptyList()
    private var parseJob: Job? = null
    private var nextSnackbarId = 1L

    val uiState: StateFlow<TestRadarUiState> = combine(
        testRepo.observeTests(),
        settingsRepo.settings,
        localState
    ) { tests, settings, local ->
        TestRadarUiState(
            tests = tests,
            settings = settings,
            today = local.today,
            selectedTab = local.selectedTab,
            viewMode = local.viewMode,
            selectedSubject = local.selectedSubject,
            searchQuery = local.searchQuery,
            hideStudied = local.hideStudied,
            onlyHighPriority = local.onlyHighPriority,
            showStatsSheet = local.showStatsSheet,
            isParsing = local.isParsing,
            parsingStatus = local.parsingStatus,
            reviewDrafts = local.reviewDrafts,
            lastParserEngine = local.lastParserEngine,
            editingTest = local.editingTest,
            prefillDateIso = local.prefillDateIso,
            showAddModal = local.showAddModal,
            snackbarMessage = local.snackbarMessage,
            snackbarId = local.snackbarId,
            canUndoDelete = local.canUndoDelete,
            canRetryOfflineOcr = local.canRetryOfflineOcr,
            pendingQuickScan = local.pendingQuickScan,
            apiKeyTestState = local.apiKeyTestState
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TestRadarUiState()
    )

    init {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                settingsRepo.migratePlaintextApiKeyIfNeeded()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Non-fatal on startup
            }
        }

        // Sync reminders ONLY when tests or reminder-relevant settings actually change
        viewModelScope.launch(Dispatchers.IO) {
            combine(
                testRepo.observeTests(),
                settingsRepo.settings.map {
                    ReminderSyncSlice(
                        remindersEnabled = it.remindersEnabled,
                        reminderOffsetsDays = it.reminderOffsetsDays,
                        reminderHour = it.reminderHour,
                        reminderMinute = it.reminderMinute,
                        morningBriefingEnabled = it.morningBriefingEnabled,
                        morningBriefingHour = it.morningBriefingHour,
                        morningBriefingMinute = it.morningBriefingMinute,
                        language = it.language
                    )
                }.distinctUntilChanged()
            ) { tests, slice -> tests to slice }
                .collect { (tests, slice) ->
                    try {
                        val effectiveSettings = AppSettings(
                            remindersEnabled = slice.remindersEnabled,
                            reminderOffsetsDays = slice.reminderOffsetsDays,
                            reminderHour = slice.reminderHour,
                            reminderMinute = slice.reminderMinute,
                            morningBriefingEnabled = slice.morningBriefingEnabled,
                            morningBriefingHour = slice.morningBriefingHour,
                            morningBriefingMinute = slice.morningBriefingMinute,
                            language = slice.language
                        )
                        ReminderScheduler.syncAll(getApplication(), tests, effectiveSettings)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        // Never crash background sync
                    }
                }
        }

        // Refresh home-screen widgets ONLY when tests or language change
        viewModelScope.launch(Dispatchers.IO) {
            combine(
                testRepo.observeTests(),
                settingsRepo.settings.map { it.language }.distinctUntilChanged()
            ) { tests, language -> tests to language }
                .collect {
                    try {
                        com.testradar.app.widget.WidgetUpdater.refreshAll(getApplication())
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        // Never crash background sync
                    }
                }
        }
    }

    private fun isPolish(): Boolean = uiState.value.settings.language == AppLanguage.PL

    private fun emitSnackbar(
        message: String,
        canUndoDelete: Boolean = false,
        canRetryOfflineOcr: Boolean = false
    ) {
        val id = nextSnackbarId++
        localState.update {
            it.copy(
                snackbarMessage = message,
                snackbarId = id,
                canUndoDelete = canUndoDelete,
                canRetryOfflineOcr = canRetryOfflineOcr
            )
        }
    }

    fun refreshToday() {
        val now = LocalDate.now()
        if (localState.value.today != now) {
            localState.update { it.copy(today = now) }
        }
    }

    fun selectTab(tab: AppTab) = localState.update { it.copy(selectedTab = tab) }

    fun setViewMode(mode: ScheduleViewMode) = localState.update { it.copy(viewMode = mode) }

    fun setSearchQuery(query: String) = localState.update { it.copy(searchQuery = query) }

    fun selectSubjectFilter(subject: String?) = localState.update {
        it.copy(selectedSubject = if (it.selectedSubject == subject) null else subject)
    }

    fun toggleHideStudied() = localState.update { it.copy(hideStudied = !it.hideStudied) }

    fun toggleHighPriorityFilter() = localState.update { it.copy(onlyHighPriority = !it.onlyHighPriority) }

    fun openStatsSheet() = localState.update { it.copy(showStatsSheet = true) }

    fun dismissStatsSheet() = localState.update { it.copy(showStatsSheet = false) }

    fun shareScheduleToClassChat() {
        viewModelScope.launch {
            val settings = settingsRepo.current()
            val isPl = settings.language == AppLanguage.PL
            val tests = testRepo.getAllTests()
            val text = com.testradar.app.util.ClassChatFormatter.formatUpcomingSchedule(
                tests = tests,
                today = LocalDate.now(),
                isPolish = isPl
            )
            val title = if (isPl) "Udostępnij plan klasie" else "Share schedule to class chat"
            effectChannel.send(UiEffect.SharePlainText(text = text, chooserTitle = title))
        }
    }

    fun exportBackupToUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val isPl = isPolish()
            val result = runCatching {
                val tests = testRepo.getAllTests()
                val json = com.testradar.app.util.ScheduleBackupCodec.encode(tests)
                getApplication<Application>().contentResolver.openOutputStream(uri, "wt")?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                    out.flush()
                } ?: error("Cannot open output stream")
                tests.size
            }
            val msg = result.fold(
                onSuccess = { count ->
                    if (isPl) "Zapisano kopię zapasową ($count wpisów)"
                    else "Exported backup ($count tests)"
                },
                onFailure = {
                    if (isPl) "Nie udało się zapisać kopii JSON."
                    else "Unable to save JSON backup."
                }
            )
            emitSnackbar(msg)
        }
    }

    fun importBackupFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val isPl = isPolish()
            val result = runCatching {
                val raw = getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
                    val maxBytes = 2_000_000
                    val buffer = ByteArray(8_192)
                    val out = java.io.ByteArrayOutputStream()
                    var total = 0
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        total += read
                        if (total > maxBytes) error("Backup file exceeds 2 MB limit")
                        out.write(buffer, 0, read)
                    }
                    out.toString(Charsets.UTF_8.name())
                } ?: error("Cannot read backup file")
                val decoded = com.testradar.app.util.ScheduleBackupCodec.decode(raw).getOrThrow()
                testRepo.importBackupTests(decoded)
            }
            val msg = result.fold(
                onSuccess = { count ->
                    if (isPl) "Przywrócono $count wpisów z kopii JSON"
                    else "Restored $count tests from JSON backup"
                },
                onFailure = {
                    if (isPl) "Nieprawidłowy plik kopii JSON."
                    else "Invalid JSON backup file."
                }
            )
            emitSnackbar(msg)
        }
    }

    fun clearSnackbar() = localState.update {
        it.copy(snackbarMessage = null, canUndoDelete = false, canRetryOfflineOcr = false)
    }

    fun showMessage(message: String) = emitSnackbar(message)

    fun showUnsupportedShareError(multiple: Boolean) {
        val isPl = isPolish()
        val msg = when {
            isPl && multiple -> "Nieobsługiwane pliki — udostępnij zrzuty ekranu (obrazy)."
            isPl -> "Nieobsługiwany plik — udostępnij zrzut ekranu (obraz)."
            multiple -> "Unsupported shared files — please share screenshot images."
            else -> "Unsupported shared file — please share a screenshot image."
        }
        emitSnackbar(msg)
    }

    fun requestQuickScan() = localState.update {
        it.copy(selectedTab = AppTab.SCHEDULE, pendingQuickScan = true)
    }

    fun consumeQuickScan() = localState.update {
        it.copy(pendingQuickScan = false)
    }

    fun retryLastScanWithOfflineOcr() {
        val uris = lastFailedGeminiUris
        lastFailedGeminiUris = emptyList()
        if (uris.isNotEmpty()) {
            parseScreenshots(uris, forceOfflineOcr = true)
        }
    }

    fun sendTestNotification() {
        val lang = uiState.value.settings.language
        val isPl = lang == AppLanguage.PL
        val strings = stringsFor(lang)
        val ok = ReminderScheduler.sendTestNotification(getApplication(), isPl)
        emitSnackbar(if (ok) strings.testNotificationSent else strings.testNotificationDenied)
    }

    fun parseScreenshots(uris: List<Uri>, forceOfflineOcr: Boolean = false) {
        if (uris.isEmpty()) return
        parseJob?.cancel()
        parseJob = viewModelScope.launch {
            val currentSettings = settingsRepo.current()
            val isPl = currentSettings.language == AppLanguage.PL
            val willUseOffline = forceOfflineOcr || currentSettings.useOfflineOcr || currentSettings.geminiApiKey.isBlank()
            val status = when {
                willUseOffline && isPl -> "Uruchamianie offline OCR (${uris.size})..."
                willUseOffline -> "Running offline OCR on ${uris.size} screenshot${if (uris.size > 1) "s" else ""}..."
                isPl -> "Odczytywanie planu Vulcan przez Gemini Vision..."
                else -> "Extracting Polish Vulcan schedule with Gemini Vision..."
            }

            localState.update {
                it.copy(
                    selectedTab = AppTab.SCHEDULE,
                    isParsing = true,
                    parsingStatus = status,
                    canRetryOfflineOcr = false
                )
            }

            val result = try {
                val existing = testRepo.getAllTests()
                coordinator.parseUris(
                    uris = uris,
                    settings = currentSettings,
                    existingTests = existing,
                    forceOfflineOcr = forceOfflineOcr
                )
            } catch (e: CancellationException) {
                localState.update { it.copy(isParsing = false) }
                throw e
            } catch (t: Throwable) {
                ParseResult.Error(
                    if (isPl) "Błąd analizy zrzutu: ${t.localizedMessage ?: "spróbuj ponownie."}"
                    else "Parsing failed: ${t.localizedMessage ?: "please try again."}"
                )
            }

            when (result) {
                is ParseResult.Error -> {
                    val offerOfflineRetry = !willUseOffline
                    lastFailedGeminiUris = if (offerOfflineRetry) uris else emptyList()
                    localState.update { it.copy(isParsing = false) }
                    emitSnackbar(
                        message = result.message,
                        canRetryOfflineOcr = offerOfflineRetry
                    )
                }
                is ParseResult.Success -> {
                    lastFailedGeminiUris = emptyList()
                    if (result.drafts.isEmpty()) {
                        val hint = when {
                            result.engineUsed == ParserEngine.OFFLINE_OCR && currentSettings.geminiApiKey.isBlank() && isPl ->
                                "Nie wykryto sprawdzianów (Offline OCR). Dodaj darmowy klucz Gemini w Ustawieniach dla lepszej dokładności."
                            result.engineUsed == ParserEngine.OFFLINE_OCR && currentSettings.geminiApiKey.isBlank() ->
                                "No tests detected via Offline OCR. Add a free Gemini API key in Settings for higher accuracy."
                            isPl -> "Nie znaleziono nadchodzących sprawdzianów na wybranych zrzutach."
                            else -> "No upcoming tests found in the selected screenshot(s)."
                        }
                        localState.update { it.copy(isParsing = false) }
                        emitSnackbar(hint)
                    } else {
                        localState.update {
                            it.copy(
                                isParsing = false,
                                reviewDrafts = result.drafts,
                                lastParserEngine = result.engineUsed,
                                canRetryOfflineOcr = false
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
            val isPl = isPolish()
            val normalized = drafts.mapNotNull { draft ->
                val iso = PolishDateParser.parseToIso(draft.dateIso) ?: return@mapNotNull null
                val subject = draft.subject.trim()
                if (subject.isBlank()) return@mapNotNull null
                draft.copy(subject = subject, dateIso = iso, topic = draft.topic.trim())
            }
            val count = testRepo.saveDraftsWithDedupe(normalized)
            localState.update { it.copy(reviewDrafts = null) }
            val msg = when {
                count <= 0 && isPl -> "Brak poprawnych sprawdzianów do zapisania"
                count <= 0 -> "No valid tests to save"
                isPl -> "Zapisano $count w radarze"
                else -> "Saved $count test${if (count == 1) "" else "s"} to your radar"
            }
            emitSnackbar(msg)
        }
    }

    fun openAddModal() = localState.update {
        it.copy(showAddModal = true, editingTest = null, prefillDateIso = null)
    }

    fun openAddModalForDate(date: LocalDate) = localState.update {
        it.copy(
            showAddModal = true,
            editingTest = null,
            prefillDateIso = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
        )
    }

    fun openEditModal(item: TestItem) = localState.update {
        it.copy(editingTest = item, showAddModal = false, prefillDateIso = null)
    }

    fun dismissEditModal() = localState.update {
        it.copy(editingTest = null, showAddModal = false, prefillDateIso = null)
    }

    fun saveTestItem(
        existingId: Long?,
        subject: String,
        type: TestType,
        rawDate: String,
        topic: String,
        isStudied: Boolean,
        priority: com.testradar.app.data.model.TestPriority = com.testradar.app.data.model.TestPriority.MEDIUM,
        customReminderOffsetsCsv: String? = null
    ) {
        val isPl = isPolish()
        val cleanSubject = subject.trim()
        val isoDate = PolishDateParser.parseToIso(rawDate)
        if (cleanSubject.isBlank() || isoDate == null) {
            emitSnackbar(
                if (isPl) "Wpisz przedmiot i poprawną datę (RRRR-MM-DD lub DD.MM.RRRR)."
                else "Enter a subject and valid date (YYYY-MM-DD or DD.MM.YYYY)."
            )
            return
        }

        viewModelScope.launch {
            if (existingId != null && existingId > 0L) {
                val existing = testRepo.getById(existingId)
                if (existing != null) {
                    testRepo.updateTest(
                        existing.copy(
                            subject = cleanSubject,
                            type = type,
                            dateIso = isoDate,
                            topic = topic.trim(),
                            isStudied = isStudied,
                            priority = priority,
                            customReminderOffsetsCsv = customReminderOffsetsCsv
                        )
                    )
                } else {
                    testRepo.addManualTest(
                        TestItem(
                            subject = cleanSubject,
                            type = type,
                            dateIso = isoDate,
                            topic = topic.trim(),
                            isStudied = isStudied,
                            priority = priority,
                            customReminderOffsetsCsv = customReminderOffsetsCsv
                        )
                    )
                }
            } else {
                testRepo.addManualTest(
                    TestItem(
                        subject = cleanSubject,
                        type = type,
                        dateIso = isoDate,
                        topic = topic.trim(),
                        isStudied = isStudied,
                        priority = priority,
                        customReminderOffsetsCsv = customReminderOffsetsCsv
                    )
                )
            }
            localState.update {
                it.copy(
                    editingTest = null,
                    showAddModal = false,
                    prefillDateIso = null
                )
            }
            emitSnackbar(if (isPl) "Zapisano: $cleanSubject" else "Saved $cleanSubject")
        }
    }

    fun toggleStudied(item: TestItem) {
        viewModelScope.launch {
            testRepo.setStudied(item.id, !item.isStudied)
        }
    }

    fun updateChecklist(item: TestItem, checklist: List<StudyCheckItem>) {
        viewModelScope.launch {
            testRepo.updateChecklist(item.id, checklist)
        }
    }

    fun deleteTest(item: TestItem) {
        viewModelScope.launch {
            val isPl = isPolish()
            lastDeletedTest = item
            testRepo.deleteTest(item.id)
            emitSnackbar(
                message = if (isPl) "Usunięto: ${item.subject}" else "Removed ${item.subject}",
                canUndoDelete = true
            )
        }
    }

    fun undoLastDelete() {
        val toRestore = lastDeletedTest ?: return
        lastDeletedTest = null
        viewModelScope.launch {
            val isPl = isPolish()
            testRepo.addManualTest(toRestore.copy(id = 0L))
            emitSnackbar(if (isPl) "Przywrócono: ${toRestore.subject}" else "Restored ${toRestore.subject}")
        }
    }

    fun clearPastTests() {
        viewModelScope.launch {
            val isPl = isPolish()
            val todayIso = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
            val clearedCount = testRepo.clearPastTests(todayIso)
            val msg = when {
                clearedCount == 0 && isPl -> "Brak minionych sprawdzianów do usunięcia"
                clearedCount == 0 -> "No past tests to clear"
                isPl -> "Usunięto minione ($clearedCount)"
                else -> "Cleared $clearedCount past test${if (clearedCount == 1) "" else "s"}"
            }
            emitSnackbar(msg)
        }
    }

    fun clearAllTests() {
        viewModelScope.launch {
            val isPl = isPolish()
            testRepo.deleteAll()
            lastDeletedTest = null
            localState.update {
                it.copy(selectedSubject = null, searchQuery = "")
            }
            emitSnackbar(
                if (isPl) "Wyczyszczono wszystkie sprawdziany z radaru"
                else "Cleared all tests from your radar"
            )
        }
    }

    fun seedSampleVulcanTests() {
        viewModelScope.launch {
            val isPl = isPolish()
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
            emitSnackbar(
                if (isPl) "Wczytano 4 przykładowe sprawdziany"
                else "Loaded 4 sample Vulcan tests"
            )
        }
    }

    fun exportSingleIcs(item: TestItem) {
        viewModelScope.launch {
            val settings = settingsRepo.current()
            val isPl = settings.language == AppLanguage.PL
            val uri = IcsExporter.writeIcsToCacheUri(
                context = getApplication(),
                tests = listOf(item),
                settings = settings,
                fileName = "testradar_${item.dateIso}.ics"
            )
            if (uri != null) {
                effectChannel.send(UiEffect.ShareIcsUri(uri, isPl))
            } else {
                emitSnackbar(
                    if (isPl) "Nie udało się wyeksportować pliku kalendarza."
                    else "Unable to export calendar file."
                )
            }
        }
    }

    fun exportAllUpcomingIcs() {
        viewModelScope.launch {
            val settings = settingsRepo.current()
            val isPl = settings.language == AppLanguage.PL
            val today = LocalDate.now()
            val upcoming = testRepo.getAllTests().filter { it.daysUntil(today) >= 0L }
            if (upcoming.isEmpty()) {
                emitSnackbar(
                    if (isPl) "Brak nadchodzących sprawdzianów do eksportu."
                    else "No upcoming tests to export."
                )
                return@launch
            }
            val uri = IcsExporter.writeIcsToCacheUri(
                context = getApplication(),
                tests = upcoming,
                settings = settings,
                fileName = "testradar_upcoming.ics"
            )
            if (uri != null) {
                effectChannel.send(UiEffect.ShareIcsUri(uri, isPl))
            } else {
                emitSnackbar(
                    if (isPl) "Nie udało się wyeksportować pliku kalendarza."
                    else "Unable to export calendar file."
                )
            }
        }
    }

    // Settings updates
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { settingsRepo.setThemeMode(mode) }
    fun setColorSeed(seed: ColorSeed) = viewModelScope.launch { settingsRepo.setColorSeed(seed) }
    fun setLanguage(language: AppLanguage) = viewModelScope.launch {
        settingsRepo.setLanguage(language)
    }

    fun setGeminiApiKey(key: String) = viewModelScope.launch {
        localState.update { it.copy(apiKeyTestState = ApiKeyTestState.Idle) }
        val saved = settingsRepo.setGeminiApiKey(key)
        if (!saved) {
            emitSnackbar(
                if (isPolish()) "Nie udało się zaszyfrować klucza w Android Keystore."
                else "Unable to encrypt API key in Android Keystore."
            )
        }
    }

    fun setGeminiModel(model: String) = viewModelScope.launch {
        localState.update { it.copy(apiKeyTestState = ApiKeyTestState.Idle) }
        settingsRepo.setGeminiModel(model)
    }

    fun testGeminiApiKey() = viewModelScope.launch {
        val current = settingsRepo.current()
        localState.update { it.copy(apiKeyTestState = ApiKeyTestState.Testing) }
        when (val result = geminiParser.testApiKey(current.geminiApiKey, current.geminiModel)) {
            is ApiKeyCheckResult.Success -> {
                if (result.resolvedModel != current.geminiModel &&
                    GeminiVisionParser.isValidModelId(result.resolvedModel)
                ) {
                    settingsRepo.setGeminiModel(result.resolvedModel)
                }
                localState.update { it.copy(apiKeyTestState = ApiKeyTestState.Success(result.message)) }
            }
            is ApiKeyCheckResult.Error -> {
                localState.update { it.copy(apiKeyTestState = ApiKeyTestState.Error(result.message)) }
            }
        }
    }

    fun setUseOfflineOcr(enabled: Boolean) = viewModelScope.launch { settingsRepo.setUseOfflineOcr(enabled) }
    fun setRemindersEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.setRemindersEnabled(enabled) }

    fun toggleReminderOffset(days: Int) = viewModelScope.launch {
        settingsRepo.toggleReminderOffset(days)
    }

    fun setReminderTime(hour: Int, minute: Int) = viewModelScope.launch {
        settingsRepo.setReminderTime(hour, minute)
    }

    fun setMorningBriefingEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.setMorningBriefingEnabled(enabled)
    }

    fun setMorningBriefingTime(hour: Int, minute: Int) = viewModelScope.launch {
        settingsRepo.setMorningBriefingTime(hour, minute)
    }
}

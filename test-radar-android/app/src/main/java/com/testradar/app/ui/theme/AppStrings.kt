package com.testradar.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import com.testradar.app.data.model.AppLanguage
import com.testradar.app.data.model.ColorSeed
import com.testradar.app.data.model.TestType
import java.util.Locale

data class AppStrings(
    val isPolish: Boolean,
    val locale: Locale,
    val weekdaysShort: List<String>,

    // Nav & general
    val navRadar: String,
    val navSettings: String,
    val cancel: String,
    val select: String,
    val undo: String,
    val add: String,
    val clear: String,
    val clearAll: String,
    val active: String,
    val today: String,

    // Countdown badge
    val badgeDone: String,
    val badgeAgo: String,
    val badgeToday: String,
    val badgeTmrw: String,
    val badgeLeft: String,

    // Dashboard
    val searchPlaceholder: String,
    val nextUpPrefix: String,
    val markStudied: String,
    val thisWeekLabel: String,
    val upcomingTestSingular: String,
    val upcomingTestPlural: String,
    val upcomingTestsLabel: (Int) -> String,
    val readyLabel: String,
    val allPrepared: String,
    val leftToStudy: (Int) -> String,
    val viewList: String,
    val viewWeek: String,
    val viewMonth: String,
    val filterAll: String,
    val hideStudied: String,
    val hidingStudied: String,
    val noTestsMatchFilter: String,
    val pastTests: (Int) -> String,
    val emptyTitle: String,
    val emptyBody: String,
    val scanScreenshotsCta: String,
    val loadSampleSchedule: String,

    // Calendar views
    val clearWeek: String,
    val testsThisWeek: (Int) -> String,
    val clearMonth: String,
    val testsCount: (Int) -> String,
    val noTestsOnDay: (String) -> String,
    val pickAnotherDayHint: String,
    val noTestsScheduledDay: String,
    val addTestShort: String,

    // Test Card & Study Checklist
    val calendarIcs: String,
    val studyChecklist: String,
    val splitFromTopic: String,
    val addSubtopicPlaceholder: String,

    // Review & Edit Sheets
    val reviewTitle: String,
    val itemsReady: (Int) -> String,
    val updatesExisting: String,
    val newTest: String,
    val subjectLabel: String,
    val subjectHint: String,
    val dateLabel: String,
    val dateHint: String,
    val topicLabel: String,
    val saveTestsCta: (Int) -> String,
    val addTestManually: String,
    val editTest: String,
    val addToRadar: String,
    val saveChanges: String,

    // Parsing overlay
    val scanningTitle: String,

    // Settings
    val settingsTitle: String,
    val settingsSubtitle: String,
    val sectionWallpaperStyle: String,
    val appearanceTitle: String,
    val appearanceSubtitle: String,
    val themeDark: String,
    val themeLight: String,
    val themeSystem: String,
    val languageTitle: String,
    val languageSubtitle: String,
    val paletteTitle: String,
    val paletteSubtitle: String,
    val sectionScanning: String,
    val offlineOcrTitle: String,
    val offlineOcrSubtitle: String,
    val geminiKeyTitle: String,
    val geminiKeySubtitle: String,
    val geminiKeyFieldLabel: String,
    val testApiKey: String,
    val testingApiKey: String,
    val visionModelLabel: String,
    val sectionReminders: String,
    val bgAlertsTitle: String,
    val bgAlertsSubtitle: String,
    val alertScheduleTitle: String,
    val alertScheduleSubtitle: String,
    val dayOf: String,
    val testNotificationCta: String,
    val testNotificationSent: String,
    val testNotificationDenied: String,
    val tryOfflineOcr: String,
    val calendarExportTitle: String,
    val calendarExportSubtitle: String,
    val exportAllIcsCta: String,
    val sectionCleanup: String,
    val clearPastTitle: String,
    val clearPastSubtitle: String,
    val clearAllTitle: String,
    val noTestsStored: String,
    val testsStoredCount: (Int) -> String,
    val clearAllDialogTitle: String,
    val clearAllDialogBody: (Int) -> String,

    // Accessibility contentDescriptions
    val cdScanScreenshots: String,
    val cdAddTest: String,
    val cdClearSearch: String,
    val cdExportAll: String,
    val cdPreviousWeek: String,
    val cdNextWeek: String,
    val cdPreviousMonth: String,
    val cdNextMonth: String,
    val cdPickDate: String,
    val cdDiscardDraft: String,
    val cdEditTest: String,
    val cdDeleteTest: String,
    val cdRemoveSubtopic: String,
    val cdAddSubtopic: String,
    val cdToggleKeyVisibility: String,
    val cdToggleStudied: String,
    val cdClose: String,

    // v1.8.0: Priority, Class Chat, Stats, Backup, Morning Briefing & Custom Reminders
    val priorityLabel: String,
    val hardOnlyFilter: String,
    val shareClassChat: String,
    val cdShareClassChat: String,
    val statsTitle: String,
    val cdOpenStats: String,
    val streakLabel: String,
    val streakDays: (Int) -> String,
    val busiestWeekLabel: String,
    val checklistRateLabel: String,
    val bySubjectLabel: String,
    val backupRestoreTitle: String,
    val backupRestoreSubtitle: String,
    val exportBackupJson: String,
    val importBackupJson: String,
    val morningBriefingTitle: String,
    val morningBriefingSubtitle: String,
    val customRemindersLabel: String,
    val useGlobalSchedule: String
) {
    fun testTypeLabel(type: TestType): String = type.label(isPolish)

    fun priorityText(priority: com.testradar.app.data.model.TestPriority): String = priority.label(isPolish)

    fun colorSeedLabel(seed: ColorSeed): String = if (isPolish) {
        when (seed) {
            ColorSeed.DYNAMIC -> "Tapeta"
            ColorSeed.PIXEL_BLUE -> "Pixel Blue"
            ColorSeed.SAGE -> "Szałwia"
            ColorSeed.TERRACOTTA -> "Terakota"
            ColorSeed.LAVENDER -> "Lawenda"
        }
    } else {
        seed.label
    }
}

/**
 * Correct Polish 3-form pluralization:
 * - 1 -> singular ("sprawdzian wkrótce")
 * - 2..4, 22..24, ... (excluding 12..14) -> paucal ("sprawdziany wkrótce")
 * - 0, 5..21, ... -> genitive plural ("sprawdzianów wkrótce")
 */
internal fun polishUpcomingTestsLabel(count: Int): String {
    val abs = kotlin.math.abs(count)
    val mod10 = abs % 10
    val mod100 = abs % 100
    return when {
        abs == 1 -> "sprawdzian wkrótce"
        mod10 in 2..4 && mod100 !in 12..14 -> "sprawdziany wkrótce"
        else -> "sprawdzianów wkrótce"
    }
}

val EnglishStrings = AppStrings(
    isPolish = false,
    locale = Locale.ENGLISH,
    weekdaysShort = listOf("MO", "TU", "WE", "TH", "FR", "SA", "SU"),

    navRadar = "Radar",
    navSettings = "Settings",
    cancel = "Cancel",
    select = "Select",
    undo = "Undo",
    add = "Add",
    clear = "Clear",
    clearAll = "Clear all",
    active = "Active",
    today = "Today",

    badgeDone = "DONE",
    badgeAgo = "AGO",
    badgeToday = "TODAY",
    badgeTmrw = "TMRW",
    badgeLeft = "LEFT",

    searchPlaceholder = "Search subject, topic, or type...",
    nextUpPrefix = "NEXT UP",
    markStudied = "Mark studied",
    thisWeekLabel = "THIS WEEK",
    upcomingTestSingular = "upcoming test",
    upcomingTestPlural = "upcoming tests",
    upcomingTestsLabel = { n -> if (n == 1) "upcoming test" else "upcoming tests" },
    readyLabel = "READY",
    allPrepared = "All prepared!",
    leftToStudy = { n -> "$n left to study" },
    viewList = "List",
    viewWeek = "Week",
    viewMonth = "Month",
    filterAll = "All",
    hideStudied = "Hide studied",
    hidingStudied = "Hiding studied",
    noTestsMatchFilter = "No tests match the active filter.",
    pastTests = { n -> "Past tests ($n)" },
    emptyTitle = "Your radar is clear",
    emptyBody = "Upload screenshots from Vulcan (Sprawdziany / Terminarz), or share any screenshot straight to TestRadar.",
    scanScreenshotsCta = "Scan Vulcan Screenshots",
    loadSampleSchedule = "Load Sample Schedule",

    clearWeek = "Clear week",
    testsThisWeek = { n -> "$n test${if (n == 1) "" else "s"} this week" },
    clearMonth = "Clear month",
    testsCount = { n -> "$n test${if (n == 1) "" else "s"}" },
    noTestsOnDay = { d -> "No tests on $d" },
    pickAnotherDayHint = "Pick another day above or switch to List view.",
    noTestsScheduledDay = "No tests scheduled for this day.",
    addTestShort = "Add test",

    calendarIcs = "Calendar .ics",
    studyChecklist = "Study checklist",
    splitFromTopic = "Split from topic",
    addSubtopicPlaceholder = "Add chapter or sub-topic...",

    reviewTitle = "Review Extracted Tests",
    itemsReady = { n -> "$n item${if (n == 1) "" else "s"} ready" },
    updatesExisting = "Updates existing entry",
    newTest = "New test",
    subjectLabel = "Subject",
    subjectHint = "Subject (e.g., Matematyka)",
    dateLabel = "Date",
    dateHint = "Date (YYYY-MM-DD or tap calendar)",
    topicLabel = "Topic / Scope (optional)",
    saveTestsCta = { n -> "Save $n Test${if (n == 1) "" else "s"}" },
    addTestManually = "Add Test Manually",
    editTest = "Edit Test",
    addToRadar = "Add to Radar",
    saveChanges = "Save Changes",

    scanningTitle = "Scanning Vulcan Schedule",

    settingsTitle = "Settings",
    settingsSubtitle = "Wallpaper & style, Vulcan scanning & reminders",
    sectionWallpaperStyle = "Wallpaper & style",
    appearanceTitle = "Appearance",
    appearanceSubtitle = "Tonal dark surface or light theme",
    themeDark = "Dark",
    themeLight = "Light",
    themeSystem = "System",
    languageTitle = "Language",
    languageSubtitle = "Switch interface between English and Polish",
    paletteTitle = "Color palette",
    paletteSubtitle = "Match your Pixel wallpaper or choose a seed",
    sectionScanning = "Vulcan screenshot scanning",
    offlineOcrTitle = "Offline on-device OCR",
    offlineOcrSubtitle = "Extract tests locally with zero internet or API key",
    geminiKeyTitle = "Gemini Vision key",
    geminiKeySubtitle = "Free at aistudio.google.com — stored only on this phone",
    geminiKeyFieldLabel = "Google AI Studio API Key",
    testApiKey = "Test API Key",
    testingApiKey = "Testing Gemini API key...",
    visionModelLabel = "Vision model",
    sectionReminders = "Reminders & calendar",
    bgAlertsTitle = "Background alerts",
    bgAlertsSubtitle = "Native Android alarms even when closed or rebooted",
    alertScheduleTitle = "Alert schedule",
    alertScheduleSubtitle = "Choose days ahead and notification time",
    dayOf = "Day of",
    testNotificationCta = "Send Test Notification",
    testNotificationSent = "Test notification sent!",
    testNotificationDenied = "Allow notifications in Android settings first.",
    tryOfflineOcr = "Offline OCR",
    calendarExportTitle = "Google Calendar export",
    calendarExportSubtitle = "Export all upcoming tests with built-in alerts (.ics)",
    exportAllIcsCta = "Export All Upcoming (.ics)",
    sectionCleanup = "Data & cleanup",
    clearPastTitle = "Clear past tests",
    clearPastSubtitle = "Remove tests whose date has already passed",
    clearAllTitle = "Clear all tests",
    noTestsStored = "No tests stored",
    testsStoredCount = { n -> "$n test${if (n == 1) "" else "s"} on this device" },
    clearAllDialogTitle = "Clear all tests?",
    clearAllDialogBody = { n ->
        "This will delete all $n saved tests and cancel their scheduled reminders. Your API key and theme settings will stay untouched."
    },

    cdScanScreenshots = "Scan Vulcan screenshots",
    cdAddTest = "Add test manually",
    cdClearSearch = "Clear search",
    cdExportAll = "Export upcoming tests to calendar",
    cdPreviousWeek = "Previous week",
    cdNextWeek = "Next week",
    cdPreviousMonth = "Previous month",
    cdNextMonth = "Next month",
    cdPickDate = "Pick date",
    cdDiscardDraft = "Discard draft",
    cdEditTest = "Edit test",
    cdDeleteTest = "Delete test",
    cdRemoveSubtopic = "Remove sub-topic",
    cdAddSubtopic = "Add sub-topic",
    cdToggleKeyVisibility = "Toggle API key visibility",
    cdToggleStudied = "Toggle studied status",
    cdClose = "Close",

    priorityLabel = "Difficulty / Priority",
    hardOnlyFilter = "Hard only",
    shareClassChat = "Share to class chat",
    cdShareClassChat = "Share upcoming tests to class chat",
    statsTitle = "Study Stats",
    cdOpenStats = "Open study statistics",
    streakLabel = "STUDY STREAK",
    streakDays = { n -> if (n == 1) "1 day" else "$n days" },
    busiestWeekLabel = "BUSIEST WEEK",
    checklistRateLabel = "CHECKLISTS",
    bySubjectLabel = "By subject",
    backupRestoreTitle = "JSON backup & restore",
    backupRestoreSubtitle = "Save or restore all tests, checklists & priorities",
    exportBackupJson = "Export JSON",
    importBackupJson = "Restore JSON",
    morningBriefingTitle = "Morning daily briefing",
    morningBriefingSubtitle = "Summary alert on mornings with tests today or tomorrow",
    customRemindersLabel = "Custom reminders (optional)",
    useGlobalSchedule = "Use global schedule"
)

val PolishStrings = AppStrings(
    isPolish = true,
    locale = Locale.forLanguageTag("pl-PL"),
    weekdaysShort = listOf("PN", "WT", "ŚR", "CZ", "PT", "SO", "ND"),

    navRadar = "Radar",
    navSettings = "Ustawienia",
    cancel = "Anuluj",
    select = "Wybierz",
    undo = "Cofnij",
    add = "Dodaj",
    clear = "Wyczyść",
    clearAll = "Usuń wszystko",
    active = "Aktywny",
    today = "Dziś",

    badgeDone = "OK",
    badgeAgo = "TEMU",
    badgeToday = "DZIŚ",
    badgeTmrw = "JUTRO",
    badgeLeft = "DNI",

    searchPlaceholder = "Szukaj przedmiotu, tematu lub typu...",
    nextUpPrefix = "NAJBLIŻSZY",
    markStudied = "Oznacz jako nauczone",
    thisWeekLabel = "TEN TYDZIEŃ",
    upcomingTestSingular = "sprawdzian wkrótce",
    upcomingTestPlural = "sprawdziany wkrótce",
    upcomingTestsLabel = ::polishUpcomingTestsLabel,
    readyLabel = "GOTOWOŚĆ",
    allPrepared = "Wszystko opanowane!",
    leftToStudy = { n -> "Zostało do nauki: $n" },
    viewList = "Lista",
    viewWeek = "Tydzień",
    viewMonth = "Miesiąc",
    filterAll = "Wszystkie",
    hideStudied = "Ukryj nauczone",
    hidingStudied = "Ukryto nauczone",
    noTestsMatchFilter = "Brak sprawdzianów pasujących do filtra.",
    pastTests = { n -> "Minione ($n)" },
    emptyTitle = "Radar jest czysty",
    emptyBody = "Wgraj zrzuty ekranu z Vulcana (Sprawdziany / Terminarz) lub udostępnij zrzut bezpośrednio do TestRadar.",
    scanScreenshotsCta = "Skanuj zrzuty z Vulcana",
    loadSampleSchedule = "Wczytaj przykładowy plan",

    clearWeek = "Spokojny tydzień",
    testsThisWeek = { n -> "Sprawdziany w tym tyg.: $n" },
    clearMonth = "Spokojny miesiąc",
    testsCount = { n -> "Liczba wpisów: $n" },
    noTestsOnDay = { d -> "Brak sprawdzianów ($d)" },
    pickAnotherDayHint = "Wybierz inny dzień powyżej lub przełącz na Listę.",
    noTestsScheduledDay = "Brak zaplanowanych sprawdzianów na ten dzień.",
    addTestShort = "Dodaj",

    calendarIcs = "Kalendarz .ics",
    studyChecklist = "Lista zagadnień",
    splitFromTopic = "Podziel z tematu",
    addSubtopicPlaceholder = "Dodaj dział lub zagadnienie...",

    reviewTitle = "Sprawdź wykryte wpisy",
    itemsReady = { n -> "Wykryto pozycji: $n" },
    updatesExisting = "Aktualizuje istniejący wpis",
    newTest = "Nowy wpis",
    subjectLabel = "Przedmiot",
    subjectHint = "Przedmiot (np. Matematyka)",
    dateLabel = "Data",
    dateHint = "Data (RRRR-MM-DD lub ikona kalendarza)",
    topicLabel = "Zakres / temat (opcjonalnie)",
    saveTestsCta = { n -> "Zapisz ($n)" },
    addTestManually = "Dodaj ręcznie",
    editTest = "Edytuj wpis",
    addToRadar = "Dodaj do radaru",
    saveChanges = "Zapisz zmiany",

    scanningTitle = "Skanowanie planu Vulcan",

    settingsTitle = "Ustawienia",
    settingsSubtitle = "Styl Pixel, skanowanie Vulcan i przypomnienia",
    sectionWallpaperStyle = "Tapeta i styl",
    appearanceTitle = "Wygląd",
    appearanceSubtitle = "Ciemny motyw tonalny lub jasny",
    themeDark = "Ciemny",
    themeLight = "Jasny",
    themeSystem = "System",
    languageTitle = "Język aplikacji",
    languageSubtitle = "Przełącz interfejs między angielskim a polskim",
    paletteTitle = "Paleta kolorów",
    paletteSubtitle = "Dopasuj do tapety lub wybierz motyw",
    sectionScanning = "Skanowanie zrzutów Vulcan",
    offlineOcrTitle = "OCR offline na telefonie",
    offlineOcrSubtitle = "Odczytuj zrzuty bez internetu i bez klucza API",
    geminiKeyTitle = "Klucz Gemini Vision",
    geminiKeySubtitle = "Darmowy na aistudio.google.com — zapisany tylko na telefonie",
    geminiKeyFieldLabel = "Klucz API Google AI Studio",
    testApiKey = "Testuj klucz API",
    testingApiKey = "Sprawdzanie klucza Gemini...",
    visionModelLabel = "Model analizy obrazu",
    sectionReminders = "Przypomnienia i kalendarz",
    bgAlertsTitle = "Powiadomienia w tle",
    bgAlertsSubtitle = "Natywne alarmy Androida działające nawet po restarcie",
    alertScheduleTitle = "Harmonogram powiadomień",
    alertScheduleSubtitle = "Wybierz ile dni wcześniej i o której godzinie",
    dayOf = "W dniu",
    testNotificationCta = "Wyślij testowe powiadomienie",
    testNotificationSent = "Wysłano testowe powiadomienie!",
    testNotificationDenied = "Najpierw włącz powiadomienia w ustawieniach Androida.",
    tryOfflineOcr = "OCR offline",
    calendarExportTitle = "Eksport do Kalendarza Google",
    calendarExportSubtitle = "Eksportuj nadchodzące sprawdziany z alarmami (.ics)",
    exportAllIcsCta = "Eksportuj nadchodzące (.ics)",
    sectionCleanup = "Dane i czyszczenie",
    clearPastTitle = "Usuń minione",
    clearPastSubtitle = "Usuwa sprawdziany, których data już minęła",
    clearAllTitle = "Wyczyść wszystkie wpisy",
    noTestsStored = "Brak zapisanych wpisów",
    testsStoredCount = { n -> "Zapisane na urządzeniu: $n" },
    clearAllDialogTitle = "Usunąć wszystkie wpisy?",
    clearAllDialogBody = { n ->
        "Spowoduje to usunięcie wszystkich $n zapisanych sprawdzianów i anulowanie powiadomień. Klucz API i motyw pozostaną zachowane."
    },

    cdScanScreenshots = "Skanuj zrzuty ekranu z Vulcana",
    cdAddTest = "Dodaj sprawdzian ręcznie",
    cdClearSearch = "Wyczyść wyszukiwanie",
    cdExportAll = "Eksportuj nadchodzące sprawdziany do kalendarza",
    cdPreviousWeek = "Poprzedni tydzień",
    cdNextWeek = "Następny tydzień",
    cdPreviousMonth = "Poprzedni miesiąc",
    cdNextMonth = "Następny miesiąc",
    cdPickDate = "Wybierz datę",
    cdDiscardDraft = "Odrzuć wpis",
    cdEditTest = "Edytuj sprawdzian",
    cdDeleteTest = "Usuń sprawdzian",
    cdRemoveSubtopic = "Usuń zagadnienie",
    cdAddSubtopic = "Dodaj zagadnienie",
    cdToggleKeyVisibility = "Pokaż lub ukryj klucz API",
    cdToggleStudied = "Zmień status nauki",
    cdClose = "Zamknij",

    priorityLabel = "Trudność / Priorytet",
    hardOnlyFilter = "Tylko trudne",
    shareClassChat = "Udostępnij klasie",
    cdShareClassChat = "Udostępnij plan sprawdzianów na czat klasowy",
    statsTitle = "Statystyki nauki",
    cdOpenStats = "Otwórz statystyki nauki",
    streakLabel = "SERIA NAUKI",
    streakDays = { n -> if (n == 1) "1 dzień" else "$n dni" },
    busiestWeekLabel = "NAJCIĘŻSZY TYDZIEŃ",
    checklistRateLabel = "LISTY ZAGADNIEŃ",
    bySubjectLabel = "Według przedmiotu",
    backupRestoreTitle = "Kopia zapasowa JSON",
    backupRestoreSubtitle = "Zapisz lub przywróć sprawdziany, listy i priorytety",
    exportBackupJson = "Eksportuj JSON",
    importBackupJson = "Przywróć JSON",
    morningBriefingTitle = "Poranny raport dnia",
    morningBriefingSubtitle = "Podsumowanie rano, gdy masz sprawdzian dziś lub jutro",
    customRemindersLabel = "Własne przypomnienia (opcjonalnie)",
    useGlobalSchedule = "Użyj globalnego harmonogramu"
)

fun stringsFor(language: AppLanguage): AppStrings = when (language) {
    AppLanguage.EN -> EnglishStrings
    AppLanguage.PL -> PolishStrings
}

val LocalStrings = compositionLocalOf { EnglishStrings }

@Composable
fun appStrings(): AppStrings = LocalStrings.current

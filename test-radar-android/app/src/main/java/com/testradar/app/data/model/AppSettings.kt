package com.testradar.app.data.model

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System")
}

enum class ColorSeed(val label: String) {
    DYNAMIC("Wallpaper"),
    PIXEL_BLUE("Pixel Blue"),
    SAGE("Sage"),
    TERRACOTTA("Terracotta"),
    LAVENDER("Lavender")
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val colorSeed: ColorSeed = ColorSeed.DYNAMIC,
    val geminiApiKey: String = "",
    val geminiModel: String = DEFAULT_GEMINI_MODEL,
    val useOfflineOcr: Boolean = false,
    val remindersEnabled: Boolean = true,
    val reminderOffsetsDays: List<Int> = listOf(3, 1),
    val reminderHour: Int = 18,
    val reminderMinute: Int = 0
) {
    companion object {
        const val DEFAULT_GEMINI_MODEL = "gemini-helium"
        val AVAILABLE_MODELS = listOf(
            "gemini-helium",
            "gemini-3.8-flash",
            "gemini-3.5-flash-lite",
            "gemini-4-hydrogen"
        )
    }
}

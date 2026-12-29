package com.smolkat.osrscompanion.worlds.data

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Dark"),
    AMOLED("AMOLED"),
    LIGHT("Light")
}

enum class AccentPalette(val label: String, val hex: Long) {
    GOLD("Gold", 0xFFF5B942L),
    EMERALD("Emerald", 0xFF34D399L),
    CYAN("Cyan", 0xFF22D3EEL),
    AMBER("Amber", 0xFFFB923CL),
    ROSE("Rose", 0xFFFB7185L),
    VIOLET("Violet", 0xFFA78BFAL)
}

enum class RowDensity(val label: String) {
    COMPACT("Compact"),
    COMFORTABLE("Normal")
}

enum class PingPortMode(val label: String, val subtitle: String) {
    AUTO("Auto", "43594 → 443 fallback"),
    GAME_43594("43594", "Jagex game port"),
    HTTPS_443("443", "Firewall-friendly")
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accentPalette: AccentPalette = AccentPalette.GOLD,
    val rowDensity: RowDensity = RowDensity.COMFORTABLE,
    val pingPortMode: PingPortMode = PingPortMode.AUTO,
    val pingTimeoutMs: Int = 1200,
    val pingConcurrency: Int = 12,
    val autoRefreshSeconds: Int = 60,
    val autoPingOnRefresh: Boolean = false,
    val pinFavoritesTop: Boolean = true,
    val showNotesInline: Boolean = true,
    val userTotalLevel: Int = 0,
    val goodPingMaxMs: Int = 60,
    val fairPingMaxMs: Int = 130,
    val highPingMaxMs: Int = 220
)

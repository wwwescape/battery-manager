package com.wwwescape.batterymanager.data.settings

enum class ThemeMode { LIGHT, DARK, SYSTEM }

/** [seedHue] is a 0-359 HSV hue driving [com.wwwescape.batterymanager.ui.theme.generateColorScheme].
 * DEFAULT (null) keeps the app's own hand-authored static palette (see Color.kt) instead of a
 * generated one. Ignored entirely when dynamic color is on, which takes precedence. */
enum class ColorTheme(val seedHue: Float?) {
    DEFAULT(null),
    OCEAN(205f),
    FOREST(140f),
    SUNSET(25f),
    GRAPE(280f),
    ROSE(340f),
    SLATE(220f),
    GOLD(45f),
    TEAL(175f),
    PLUM(300f),
    MOSS(95f),
    CORAL(12f),
    INDIGO(245f),
    MUSTARD(55f),
    CRIMSON(355f),
    MINT(160f),
    PERIWINKLE(230f),
}

/** Only affects (or only makes sense for) dark theme. */
enum class ThemeContrast { STANDARD, MEDIUM, HIGH }

data class TrackingSettings(
    /** Take a battery reading about every 15 minutes. */
    val enabled: Boolean = true,
    /** One quiet notification when the battery falls fast with the screen off. */
    val drainAlert: Boolean = false,
    val lastAlertAt: Long = 0L,
)

/** What the user decided about the advice on the Fixes tab. Keys are `Fix.key`. */
data class FixDecisions(
    /** When each piece of advice was followed. */
    val done: Map<String, Long> = emptyMap(),
    val dismissed: Set<String> = emptySet(),
    /** Settings pages opened from a fix, so a switch found changed afterwards counts as done. */
    val opened: Set<String> = emptySet(),
    /** Apps that must keep working in the background. */
    val needed: Set<String> = emptySet(),
)

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val useDynamicColor: Boolean = true,
    val colorTheme: ColorTheme = ColorTheme.DEFAULT,
    val themeContrast: ThemeContrast = ThemeContrast.STANDARD,
    val pureDark: Boolean = false,
    val absoluteDark: Boolean = false,
    val tracking: TrackingSettings = TrackingSettings(),
    val fixes: FixDecisions = FixDecisions(),
)

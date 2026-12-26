package dev.amply.player.ui.theme

enum class AmplyDividerStyle(val label: String) {
    SEGMENTS("Сегменты"),
    LINES("Линии"),
    NONE("Выкл.")
}

enum class AmplyGlassBorderStyle(val label: String) {
    HIGHLIGHTS("Блики"),
    OUTLINE("Контур"),
    NONE("Выкл.")
}

enum class AmplyHeaderBlurStyle(val label: String) {
    GRADIENT("Градиент"),
    SOLID("Сплошное"),
    NONE("Выкл.")
}

data class AmplyAppearanceSettings(
    val sectionCornerDp: Int = 20,
    val separateHeaders: Boolean = false,
    val dividerStyle: AmplyDividerStyle = AmplyDividerStyle.SEGMENTS,
)

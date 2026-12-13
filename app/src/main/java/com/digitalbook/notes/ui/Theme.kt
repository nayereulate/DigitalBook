package com.digitalbook.notes.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * App colors, light or dark. Reading them inside composition or drawing makes the UI
 * follow the switch automatically.
 */
internal object Ui {
    var dark by mutableStateOf(false)

    /** Main text/icon color, and the background of selected buttons. */
    val ink: Color get() = if (dark) Color(0xFFECECEC) else Color(0xFF1A1A1A)
    /** Panels, bars and the text on selected buttons. */
    val surface: Color get() = if (dark) Color(0xFF2A2A2D) else Color.White
    /** Unselected chips and buttons. */
    val chip: Color get() = if (dark) Color(0xFF3A3A3E) else Color(0xFFF2F2F2)
    val muted: Color get() = if (dark) Color(0xFFA0A0A6) else Color(0xFF7A7A7A)
    val line: Color get() = if (dark) Color(0xFF48484D) else Color(0xFFE4E4E4)
    val disabled: Color get() = if (dark) Color(0xFF5E5E63) else Color(0xFFC4C4C4)
    /** Background of full-screen screens (library, editors). */
    val backdrop: Color get() = if (dark) Color(0xFF1C1C1E) else Color(0xFFF6F3EE)
    /** The notebook paper. */
    val page: Color get() = if (dark) Color(0xFF1E1E20) else Color.White
}

internal fun paperColor(dark: Boolean) = if (dark) Color(0xFF1E1E20) else Color.White

/**
 * Ink as shown on screen. On dark paper, dark ink (black, navy, dark gray…) is shown light so
 * it stays readable; the stored color doesn't change and exports always use the real one.
 */
internal fun inkOnPaper(argb: Long, dark: Boolean): Color {
    val c = Color(argb)
    if (!dark) return c
    return if (c.luminance() < 0.12f) Color(0xFFE8E8E8) else c
}

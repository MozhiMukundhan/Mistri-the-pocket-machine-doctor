package com.example.mistri

import androidx.compose.ui.graphics.Color

/**
 * Mistri's light palette.
 *
 * Warm off-white instead of pure white, so it reads well in a bright shed without glare.
 * Green, red, blue and amber are kept for the machine's status only, and are darker shades
 * so they stay readable on a light background. Status is never shown by colour alone:
 * the circle also has a symbol and the screen says it in words.
 */
object Palette {
    val Background = Color(0xFFFAF7F2)
    val Card = Color.White
    val Line = Color(0xFFE5DFD5)
    val Ink = Color(0xFF1F2937)
    val Muted = Color(0xFF6B7280)
    val Yellow = Color(0xFFF5B700)
    val Blue = Color(0xFF2563EB)
    val Green = Color(0xFF16A34A)
    val Amber = Color(0xFFD97706)
    val Red = Color(0xFFDC2626)
    val Grey = Color(0xFF6B7280)
    val ErrorText = Color(0xFFB91C1C)
}

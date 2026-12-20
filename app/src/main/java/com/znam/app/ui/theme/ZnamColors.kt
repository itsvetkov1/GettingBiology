package com.znam.app.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * The one palette of the app, taken from the quiz Reel. Screen files use these names
 * and never colour literals of their own.
 */
object ZnamColors {
    val bgTop = Color(0xFF062630)
    val bgBottom = Color(0xFF031420)
    val text = Color(0xFFFFFFFF)
    val label = Color(0xFFC4D8E0)
    val dim = Color(0xFFA8BCC6)
    val mint = Color(0xFF7EE8A8)
    val arc = Color(0xFF60E2C8)
    val track = Color(0xFF18424A)

    val cardFill = Color(0xFF082C36).copy(alpha = 0.91f)
    val cardEdge = Color(0xFF48A2A8)
    val cardPressed = Color(0xFF0D3D4A)
    val badgeFill = Color(0xFF144E5A)
    val badgeEdge = Color(0xFF70CACA)

    val fadedFill = Color(0xFF06181E).copy(alpha = 0.93f)
    val fadedEdge = Color(0xFF28525A)
    val fadedBadge = Color(0xFF0E242C)

    val rightFill = Color(0xFF167042)
    val rightEdge = Color(0xFF7EE8A8)

    val wrongFill = Color(0xFF74303A)
    val wrongEdge = Color(0xFFEBA0A6)
    val wrongBadge = Color(0xFF56222B)

    val pillFill = Color(0xFF106E40)
    val pillPressed = Color(0xFF0C5933)
    val pillEdge = Color(0xFF7EE8A8)
}

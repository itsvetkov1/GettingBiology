package com.znam.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val SolidCard = ZnamColors.cardFill.copy(alpha = 1f)

private val ZnamColorScheme = darkColorScheme(
    primary = ZnamColors.arc,
    onPrimary = ZnamColors.bgBottom,
    primaryContainer = ZnamColors.badgeFill,
    onPrimaryContainer = ZnamColors.text,
    inversePrimary = ZnamColors.pillFill,
    secondary = ZnamColors.mint,
    onSecondary = ZnamColors.bgBottom,
    secondaryContainer = ZnamColors.pillFill,
    onSecondaryContainer = ZnamColors.text,
    tertiary = ZnamColors.badgeEdge,
    onTertiary = ZnamColors.bgBottom,
    tertiaryContainer = ZnamColors.badgeFill,
    onTertiaryContainer = ZnamColors.text,
    background = ZnamColors.bgBottom,
    onBackground = ZnamColors.text,
    surface = ZnamColors.bgBottom,
    onSurface = ZnamColors.text,
    surfaceVariant = ZnamColors.track,
    onSurfaceVariant = ZnamColors.label,
    surfaceTint = ZnamColors.arc,
    inverseSurface = ZnamColors.text,
    inverseOnSurface = ZnamColors.bgBottom,
    error = ZnamColors.wrongEdge,
    onError = ZnamColors.wrongBadge,
    errorContainer = ZnamColors.wrongFill,
    onErrorContainer = ZnamColors.text,
    outline = ZnamColors.cardEdge,
    outlineVariant = ZnamColors.fadedEdge,
    scrim = ZnamColors.bgBottom,
    surfaceBright = ZnamColors.cardPressed,
    surfaceDim = ZnamColors.bgBottom,
    surfaceContainer = SolidCard,
    surfaceContainerHigh = SolidCard,
    surfaceContainerHighest = SolidCard,
    surfaceContainerLow = ZnamColors.bgTop,
    surfaceContainerLowest = ZnamColors.bgBottom
)

/** The app theme: one dark look for everyone, no dynamic colour, no light variant. */
@Composable
fun ZnamTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ZnamColorScheme,
        typography = ZnamTypography,
        content = content
    )
}

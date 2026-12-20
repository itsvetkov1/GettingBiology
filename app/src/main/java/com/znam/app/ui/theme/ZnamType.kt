package com.znam.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.znam.app.R

/** Montserrat in the two weights that ship with the app: 400 and 700. */
val ZnamFontFamily = FontFamily(
    Font(R.font.montserrat_regular, FontWeight.Normal),
    Font(R.font.montserrat_bold, FontWeight.Bold)
)

/** A text style of the app: Montserrat in [weight] (400 or 700), [size] in sp, in [color]. */
fun znamText(
    size: Float,
    weight: FontWeight,
    color: Color,
    align: TextAlign = TextAlign.Unspecified,
    lineHeight: TextUnit = TextUnit.Unspecified
): TextStyle = TextStyle(
    fontFamily = ZnamFontFamily,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight,
    color = color,
    textAlign = align
)

private fun TextStyle.znam(): TextStyle = copy(
    fontFamily = ZnamFontFamily,
    fontWeight = if ((fontWeight?.weight ?: FontWeight.Normal.weight) >= FontWeight.SemiBold.weight) {
        FontWeight.Bold
    } else {
        FontWeight.Normal
    }
)

private val BaseTypography = Typography()

/** Material typography whose every style uses [ZnamFontFamily] with weight 400 or 700 only. */
val ZnamTypography = Typography(
    displayLarge = BaseTypography.displayLarge.znam(),
    displayMedium = BaseTypography.displayMedium.znam(),
    displaySmall = BaseTypography.displaySmall.znam(),
    headlineLarge = BaseTypography.headlineLarge.znam(),
    headlineMedium = BaseTypography.headlineMedium.znam(),
    headlineSmall = BaseTypography.headlineSmall.znam(),
    titleLarge = BaseTypography.titleLarge.znam(),
    titleMedium = BaseTypography.titleMedium.znam(),
    titleSmall = BaseTypography.titleSmall.znam(),
    bodyLarge = BaseTypography.bodyLarge.znam(),
    bodyMedium = BaseTypography.bodyMedium.znam(),
    bodySmall = BaseTypography.bodySmall.znam(),
    labelLarge = BaseTypography.labelLarge.znam(),
    labelMedium = BaseTypography.labelMedium.znam(),
    labelSmall = BaseTypography.labelSmall.znam()
)

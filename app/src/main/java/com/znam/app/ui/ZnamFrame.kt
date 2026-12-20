package com.znam.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp

/** Widest a screen's content gets, in dp, on tablets and in landscape. */
internal val MaxContentWidth = 560.dp

/**
 * Keeps the content clear of the system bars and cutouts, at most [MaxContentWidth] wide and
 * centred. The background behind it fills the whole window.
 */
@Composable
internal fun ZnamFrame(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxHeight()
                .widthIn(max = MaxContentWidth)
                .fillMaxWidth(),
            content = content
        )
    }
}

/** A text size that stays [dp] high whatever the system font size is. */
@Composable
internal fun fixedSp(dp: Float): TextUnit = with(LocalDensity.current) { dp.dp.toSp() }

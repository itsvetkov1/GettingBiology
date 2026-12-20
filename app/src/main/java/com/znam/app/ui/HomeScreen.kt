package com.znam.app.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.znam.app.R
import com.znam.app.ui.icons.AppIcons
import com.znam.app.ui.theme.ZnamColors
import com.znam.app.ui.theme.znamText

/** What the home screen shows of the player's profile. */
internal data class HomeProfile(val level: Int, val totalXp: Int, val currentStreak: Int)

/**
 * The home screen except the shared background. Scrolls when it is taller than the screen;
 * otherwise the logo group is centred in the free space and the buttons stand at the bottom.
 *
 * [challengeNameRes] is today's challenge name; [challengeDone] turns its button into the faded,
 * disabled "done" form.
 */
@Composable
internal fun HomeContent(
    languageIsBulgarian: Boolean,
    profile: HomeProfile?,
    @StringRes challengeNameRes: Int,
    challengeDone: Boolean,
    onToggleLanguage: () -> Unit,
    onStart: () -> Unit,
    onDailyChallenge: () -> Unit,
    onStats: () -> Unit,
    modifier: Modifier = Modifier
) {
    ZnamFrame(modifier) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val viewport = maxHeight
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = viewport)
                        .padding(start = 24.dp, end = 24.dp, bottom = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    LanguageButton(
                        showsEnglish = languageIsBulgarian,
                        onClick = onToggleLanguage,
                        modifier = Modifier
                            .align(Alignment.End)
                            .padding(top = 24.dp)
                    )
                    // Spacers take what is left; the group itself is never given less than it needs.
                    Spacer(Modifier.weight(1f))
                    LogoGroup(
                        profile = profile,
                        modifier = Modifier.padding(top = 8.dp, bottom = 20.dp)
                    )
                    Spacer(Modifier.weight(1f))
                    HomeButtons(
                        challengeNameRes = challengeNameRes,
                        challengeDone = challengeDone,
                        onStart = onStart,
                        onDailyChallenge = onDailyChallenge,
                        onStats = onStats
                    )
                }
            }
        }
    }
}

@Composable
private fun LanguageButton(
    showsEnglish: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(24.dp)
    val description = stringResource(R.string.language_toggle_content_description)
    Box(
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .background(ZnamColors.fadedFill, shape)
            .border(1.dp, ZnamColors.fadedEdge, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = stringResource(
                if (showsEnglish) R.string.language_toggle_to_en else R.string.language_toggle_to_bg
            ),
            style = znamText(13f, FontWeight.Bold, ZnamColors.label, TextAlign.Center)
        )
    }
}

@Composable
private fun LogoGroup(profile: HomeProfile?, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ZnamLogo(
            size = 148.dp,
            image = R.drawable.logo_mark,
            contentDescription = stringResource(R.string.app_logo_description)
        )
        Text(
            text = stringResource(R.string.home_title),
            style = znamText(38f, FontWeight.Bold, ZnamColors.text, TextAlign.Center, 38.sp),
            modifier = Modifier
                .padding(top = 24.dp, bottom = 10.dp)
                .semantics { heading() }
        )
        Text(
            text = stringResource(R.string.welcome_subtitle),
            style = znamText(16f, FontWeight.Bold, ZnamColors.text, TextAlign.Center)
        )
        if (profile != null) ProfileRow(profile)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileRow(profile: HomeProfile) {
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 22.dp),
        horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = stringResource(R.string.level_format, profile.level),
            style = znamText(14f, FontWeight.Bold, ZnamColors.text, TextAlign.Center)
        )
        Text(
            text = stringResource(R.string.xp_total_format, profile.totalXp),
            style = znamText(14f, FontWeight.Normal, ZnamColors.label, TextAlign.Center)
        )
        if (profile.currentStreak > 0) {
            val streak = pluralStringResource(R.plurals.day_streak_format, profile.currentStreak, profile.currentStreak)
            Row(
                modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = streak },
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = AppIcons.Flame,
                    contentDescription = null,
                    tint = ZnamColors.mint,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = profile.currentStreak.toString(),
                    style = znamText(14f, FontWeight.Bold, ZnamColors.text, TextAlign.Center)
                )
            }
        }
    }
}

@Composable
private fun HomeButtons(
    @StringRes challengeNameRes: Int,
    challengeDone: Boolean,
    onStart: () -> Unit,
    onDailyChallenge: () -> Unit,
    onStats: () -> Unit
) {
    val challengeName = stringResource(challengeNameRes)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ZnamPill(
            text = stringResource(R.string.start_button),
            onClick = onStart,
            modifier = Modifier.fillMaxWidth()
        )
        ZnamPill(
            text = if (challengeDone) {
                stringResource(R.string.daily_challenge_done_label, challengeName)
            } else {
                challengeName
            },
            onClick = onDailyChallenge,
            modifier = Modifier.fillMaxWidth(),
            style = if (challengeDone) PillStyle.Quiet else PillStyle.Card,
            enabled = !challengeDone,
            icon = if (challengeDone) AppIcons.Check else AppIcons.Bolt,
            iconTint = if (challengeDone) ZnamColors.mint else ZnamColors.arc
        )
        ZnamPill(
            text = stringResource(R.string.stats_title),
            onClick = onStats,
            modifier = Modifier.fillMaxWidth(),
            style = PillStyle.Quiet
        )
    }
}

package com.znam.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.znam.app.GamificationManager
import com.znam.app.R
import com.znam.app.data.Achievements
import com.znam.app.data.achievementDescription
import com.znam.app.data.achievementDisplayName
import com.znam.app.ui.icons.AppIcons
import com.znam.app.ui.theme.ZnamColors
import com.znam.app.ui.theme.znamText

/**
 * XP progress bar showing current level progress.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun XpProgressBar(
    totalXp: Int,
    modifier: Modifier = Modifier
) {
    val level = GamificationManager.levelFromXp(totalXp)
    val progress = GamificationManager.levelProgress(totalXp)
    val nextLevelXp = GamificationManager.xpForLevel(level + 1)
    val currentLevelXp = GamificationManager.xpForLevel(level)

    var shownProgress by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(progress) { shownProgress = progress }

    Column(modifier = modifier.fillMaxWidth()) {
        // The XP text goes to its own line when both do not fit side by side.
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(2.dp),
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            FitText(
                text = stringResource(R.string.level_format, level),
                style = znamText(16f, FontWeight.Bold, ZnamColors.text),
                modifier = Modifier.padding(end = 12.dp)
            )
            Text(
                text = stringResource(
                    R.string.xp_progress_format,
                    totalXp - currentLevelXp,
                    nextLevelXp - currentLevelXp
                ),
                style = znamText(13f, FontWeight.Normal, ZnamColors.label)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        ZnamBar(fraction = shownProgress, height = 8.dp)
    }
}

/**
 * Streak badge — shows current streak with the flame icon.
 */
@Composable
fun StreakBadge(
    currentStreak: Int,
    modifier: Modifier = Modifier
) {
    if (currentStreak <= 0) return

    ZnamPanel(modifier = modifier, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = AppIcons.Flame,
                contentDescription = null,
                tint = ZnamColors.mint,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = pluralStringResource(R.plurals.streak_days_format, currentStreak, currentStreak),
                    style = znamText(14f, FontWeight.Bold, ZnamColors.text)
                )
                Text(
                    text = stringResource(R.string.streak_label),
                    style = znamText(13f, FontWeight.Normal, ZnamColors.label)
                )
            }
        }
    }
}

/**
 * Level badge — circular badge showing the user's level.
 */
@Composable
fun LevelBadge(
    level: Int,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(48.dp)
            .background(ZnamColors.badgeFill, CircleShape)
            .border(1.dp, ZnamColors.badgeEdge, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = level.toString(),
            style = znamText(16f, FontWeight.Bold, ZnamColors.text)
        )
    }
}

/**
 * Single achievement card.
 */
@Composable
fun AchievementCard(
    achievementId: String,
    isUnlocked: Boolean,
    modifier: Modifier = Modifier
) {
    val name = achievementName(achievementId)
    val icon = Achievements.icons[achievementId] ?: "⭐"
    val description = achievementDescription(achievementId)

    ZnamPanel(
        modifier = modifier,
        fill = if (isUnlocked) ZnamColors.cardFill else ZnamColors.fadedFill,
        edge = if (isUnlocked) ZnamColors.cardEdge else ZnamColors.fadedEdge,
        contentPadding = PaddingValues(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (isUnlocked) icon else "🔒",  // lock emoji if locked
                fontSize = 28.sp,
                modifier = Modifier.size(40.dp),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    style = znamText(14f, FontWeight.Bold, if (isUnlocked) ZnamColors.text else ZnamColors.dim)
                )
                Text(
                    text = description,
                    style = znamText(13f, FontWeight.Normal, if (isUnlocked) ZnamColors.label else ZnamColors.dim)
                )
            }
        }
    }
}

/**
 * Post-quiz XP reward summary card — shows XP earned, level up, new achievements.
 */
@Composable
fun QuizRewardSummary(
    result: GamificationManager.GamificationResult,
    modifier: Modifier = Modifier
) {
    val visibleState = remember { MutableTransitionState(false).apply { targetState = true } }
    AnimatedVisibility(
        visibleState = visibleState,
        enter = fadeIn(tween(300, easing = LinearEasing))
    ) {
        ZnamPanel(modifier = modifier) {
            // XP earned
            Text(
                text = stringResource(R.string.xp_earned_format, result.xpEarned),
                style = znamText(24f, FontWeight.Bold, ZnamColors.mint),
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )

            Spacer(modifier = Modifier.height(8.dp))

            result.xpBreakdown.forEach { component ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = xpLabel(component.label),
                        style = znamText(13f, FontWeight.Normal, ZnamColors.label),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.xp_earned_format, component.amount),
                        style = znamText(13f, FontWeight.Bold, ZnamColors.text)
                    )
                }
            }

            if (result.xpBreakdown.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Level info
            if (result.leveledUp) {
                Text(
                    text = stringResource(R.string.level_up_format, result.newLevel),
                    style = znamText(16f, FontWeight.Bold, ZnamColors.mint)
                )
                Spacer(modifier = Modifier.height(4.dp))
            }

            // XP progress bar
            XpProgressBar(totalXp = result.newTotalXp)

            Spacer(modifier = Modifier.height(8.dp))

            // Streak
            if (result.currentStreak > 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = AppIcons.Flame,
                        contentDescription = null,
                        tint = ZnamColors.mint,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = pluralStringResource(R.plurals.day_streak_format, result.currentStreak, result.currentStreak),
                        style = znamText(14f, FontWeight.Normal, ZnamColors.text)
                    )
                }
            }

            // New achievements
            if (result.newAchievements.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.new_achievements_title),
                    style = znamText(14f, FontWeight.Bold, ZnamColors.text)
                )
                Spacer(modifier = Modifier.height(4.dp))
                result.newAchievements.forEach { id ->
                    val icon = Achievements.icons[id] ?: "⭐"
                    val name = achievementName(id)
                    Text(
                        text = "$icon $name",
                        style = znamText(14f, FontWeight.Normal, ZnamColors.text)
                    )
                }
            }
        }
    }
}


/** Maps an XP label, which is a key set by GamificationManager, to its text; unknown labels show as they are. */
@Composable
private fun xpLabel(label: String): String {
    val id = when (label) {
        "Correct answers" -> R.string.xp_label_correct_answers
        "Perfect score" -> R.string.xp_label_perfect_score
        "No hints" -> R.string.xp_label_no_hints
        "Speed bonus" -> R.string.xp_label_speed_bonus
        "Daily challenge" -> R.string.xp_label_daily_challenge
        "Streak bonus" -> R.string.xp_label_streak_bonus
        else -> return label
    }
    return stringResource(id)
}

@Composable
private fun achievementName(achievementId: String): String {
    return LocalContext.current.achievementDisplayName(achievementId)
}

@Composable
private fun achievementDescription(achievementId: String): String {
    return LocalContext.current.achievementDescription(achievementId)
}

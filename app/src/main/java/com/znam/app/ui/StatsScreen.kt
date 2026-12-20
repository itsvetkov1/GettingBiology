package com.znam.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.znam.app.GamificationManager
import com.znam.app.R
import com.znam.app.StatsUiState
import com.znam.app.StatsViewModel
import com.znam.app.data.Achievement
import com.znam.app.data.Achievements
import com.znam.app.data.CategoryStats
import com.znam.app.data.QuizSession
import com.znam.app.data.UserProfile
import com.znam.app.ui.icons.AppIcons
import com.znam.app.ui.theme.ZnamColors
import com.znam.app.ui.theme.znamText
import kotlinx.coroutines.delay
import kotlin.math.max

/** The statistics: collects the view model's state and wraps [StatsScreenContent] in the shared background. */
@Composable
fun StatsScreen(
    viewModel: StatsViewModel,
    onNavigateBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ZnamBackground {
        StatsScreenContent(state = state, onBack = onNavigateBack)
    }
}

/** The whole statistics screen except the background: header, and loading, empty or filled state. */
@Composable
internal fun StatsScreenContent(
    state: StatsUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    ZnamFrame(modifier) {
        StatsHeader(onBack)
        when {
            state.isLoading -> CenteredMessage {
                Text(
                    text = stringResource(R.string.loading),
                    style = znamText(16f, FontWeight.Normal, ZnamColors.label)
                )
            }
            !state.hasData -> EmptyStatsView()
            else -> StatsContent(state)
        }
    }
}

@Composable
private fun StatsHeader(onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, top = 16.dp, end = 24.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = AppIcons.ArrowBack,
                contentDescription = stringResource(R.string.back_content_description),
                tint = ZnamColors.text
            )
        }
        Text(
            text = stringResource(R.string.stats_title),
            style = znamText(22f, FontWeight.Bold, ZnamColors.text),
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp)
                .semantics { heading() }
        )
    }
}

@Composable
private fun CenteredMessage(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun EmptyStatsView() {
    CenteredMessage {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = AppIcons.School,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = ZnamColors.label
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.empty_stats_title),
                style = znamText(16f, FontWeight.Bold, ZnamColors.text, TextAlign.Center)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.empty_stats_subtitle),
                style = znamText(14f, FontWeight.Normal, ZnamColors.label, TextAlign.Center)
            )
        }
    }
}

/** The opacity of a section: it appears with a fade only, no slide; the layout does not move. */
@Composable
private fun sectionAlpha(visible: Boolean, delayMillis: Int): State<Float> = animateFloatAsState(
    targetValue = if (visible) 1f else 0f,
    animationSpec = tween(450, delayMillis, LinearEasing),
    label = "section"
)

private fun Modifier.fade(alpha: State<Float>): Modifier = graphicsLayer { this.alpha = alpha.value }

@Composable
private fun StatsContent(state: StatsUiState) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(100)
        visible = true
    }
    val profile = state.userProfile

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // The width left for the cards, counted at the normal font size.
        val compact = (maxWidth - 48.dp).value / LocalDensity.current.fontScale < COMPACT_WIDTH_DP
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, top = 8.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            AccuracyCard(
                accuracy = state.overallAccuracy,
                totalCorrect = state.totalCorrectAnswers,
                totalQuestions = state.totalQuestionsAnswered,
                modifier = Modifier.fade(sectionAlpha(visible, 0))
            )

            if (profile != null) {
                GamificationOverviewCard(
                    profile = profile,
                    achievements = state.achievements,
                    compact = compact,
                    modifier = Modifier.fade(sectionAlpha(visible, 50))
                )
            }

            if (compact) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fade(sectionAlpha(visible, 100)),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MiniCards(state, Modifier)
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max)
                        .fade(sectionAlpha(visible, 100)),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MiniCards(state, Modifier.weight(1f).fillMaxHeight())
                }
            }

            WeekActivityCard(
                sessionsThisWeek = state.sessionsThisWeek,
                modifier = Modifier.fade(sectionAlpha(visible, 200))
            )

            CategoryBreakdownCard(
                categories = state.categoryStats,
                modifier = Modifier.fade(sectionAlpha(visible, 300))
            )

            RecentSessionsCard(
                sessions = state.recentSessions,
                modifier = Modifier.fade(sectionAlpha(visible, 400))
            )
        }
    }
}

/** Below this width in dp (divided by the font scale) the small cards and the profile card stack. */
private const val COMPACT_WIDTH_DP = 260f

@Composable
private fun MiniCards(state: StatsUiState, modifier: Modifier) {
    StatMiniCard(
        icon = AppIcons.QuestionAnswer,
        value = state.totalSessions.toString(),
        label = stringResource(R.string.tests_label),
        modifier = modifier
    )
    StatMiniCard(
        icon = AppIcons.Schedule,
        value = formatDuration(state.totalTimeSeconds),
        label = stringResource(R.string.total_time_label),
        modifier = modifier
    )
    StatMiniCard(
        icon = AppIcons.EmojiEvents,
        value = state.bestScore.toString(),
        label = stringResource(R.string.best_score_label),
        modifier = modifier
    )
}

/** Accuracy colour: 80 and above mint, 60 and above label, below that the soft red. */
private fun accuracyColor(accuracy: Float): Color = when {
    accuracy >= 80f -> ZnamColors.mint
    accuracy >= 60f -> ZnamColors.label
    else -> ZnamColors.wrongEdge
}

@Composable
private fun AccuracyCard(
    accuracy: Float,
    totalCorrect: Int,
    totalQuestions: Int,
    modifier: Modifier = Modifier
) {
    ZnamPanel(modifier = modifier, contentPadding = PaddingValues(24.dp)) {
        Text(
            text = stringResource(R.string.overall_accuracy_label),
            style = znamText(16f, FontWeight.Bold, ZnamColors.text, TextAlign.Center),
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        Spacer(modifier = Modifier.height(16.dp))
        ProgressRing(
            fraction = accuracy / 100f,
            size = 160.dp,
            strokeWidth = 14.dp,
            arcColor = accuracyColor(accuracy),
            fromZero = true,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = stringResource(R.string.accuracy_percent_format, accuracy.toInt()),
                    style = znamText(32f, FontWeight.Bold, ZnamColors.text).copy(fontSize = fixedSp(32f))
                )
                Text(
                    text = stringResource(R.string.score_display_format, totalCorrect, totalQuestions),
                    style = znamText(13f, FontWeight.Normal, ZnamColors.label).copy(fontSize = fixedSp(13f))
                )
            }
        }
    }
}

@Composable
private fun StatMiniCard(
    icon: ImageVector,
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    ZnamPanel(modifier = modifier, contentPadding = PaddingValues(12.dp)) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = ZnamColors.arc,
            modifier = Modifier
                .size(24.dp)
                .align(Alignment.CenterHorizontally)
        )
        Spacer(modifier = Modifier.height(8.dp))
        FitText(
            text = value,
            style = znamText(16f, FontWeight.Bold, ZnamColors.text, TextAlign.Center),
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        FitText(
            text = label,
            style = znamText(12f, FontWeight.Normal, ZnamColors.label, TextAlign.Center),
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
    }
}

@Composable
private fun WeekActivityCard(sessionsThisWeek: Int, modifier: Modifier = Modifier) {
    ZnamPanel(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = AppIcons.TrendingUp,
                contentDescription = null,
                tint = ZnamColors.arc,
                modifier = Modifier.size(32.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = stringResource(R.string.this_week_label),
                    style = znamText(13f, FontWeight.Normal, ZnamColors.label)
                )
                Text(
                    text = stringResource(
                        if (sessionsThisWeek == 1) R.string.week_sessions_one else R.string.week_sessions_many,
                        sessionsThisWeek
                    ),
                    style = znamText(16f, FontWeight.Bold, ZnamColors.text)
                )
            }
        }
    }
}

@Composable
private fun CategoryBreakdownCard(categories: List<CategoryStats>, modifier: Modifier = Modifier) {
    ZnamPanel(modifier = modifier) {
        Text(
            text = stringResource(R.string.by_category_label),
            style = znamText(16f, FontWeight.Bold, ZnamColors.text)
        )
        Spacer(modifier = Modifier.height(12.dp))

        if (categories.isEmpty()) {
            Text(
                text = stringResource(R.string.no_data),
                style = znamText(14f, FontWeight.Normal, ZnamColors.label)
            )
        } else {
            categories.forEachIndexed { index, category ->
                CategoryRow(stats = category)
                if (index < categories.lastIndex) {
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun CategoryRow(stats: CategoryStats) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = localizedCategoryName(stats.quizType),
                style = znamText(14f, FontWeight.Normal, ZnamColors.text),
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = stringResource(
                    R.string.category_accuracy_format,
                    stats.accuracy.toInt(),
                    stats.correct,
                    stats.questions
                ),
                style = znamText(13f, FontWeight.Normal, ZnamColors.label)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        ZnamBar(fraction = stats.accuracy / 100f, height = 6.dp)
    }
}

@Composable
private fun RecentSessionsCard(sessions: List<QuizSession>, modifier: Modifier = Modifier) {
    ZnamPanel(modifier = modifier) {
        Text(
            text = stringResource(R.string.recent_tests_label),
            style = znamText(16f, FontWeight.Bold, ZnamColors.text)
        )
        Spacer(modifier = Modifier.height(12.dp))

        if (sessions.isEmpty()) {
            Text(
                text = stringResource(R.string.no_data),
                style = znamText(14f, FontWeight.Normal, ZnamColors.label)
            )
        } else {
            sessions.take(10).forEachIndexed { index, session ->
                if (index > 0) Spacer(modifier = Modifier.height(8.dp))
                RecentSessionRow(session = session)
            }
        }
    }
}

@Composable
private fun RecentSessionRow(session: QuizSession) {
    val accuracyColor = accuracyColor(session.accuracyPercent)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = AppIcons.CheckCircle,
                contentDescription = null,
                tint = accuracyColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = localizedCategoryName(session.quizType),
                    style = znamText(14f, FontWeight.Normal, ZnamColors.text)
                )
                Text(
                    text = formatTimeAgo(session.timestamp),
                    style = znamText(12f, FontWeight.Normal, ZnamColors.label)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = stringResource(R.string.question_counter_format, session.score, session.totalQuestions),
            style = znamText(14f, FontWeight.Bold, accuracyColor)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GamificationOverviewCard(
    profile: UserProfile,
    achievements: List<Achievement>,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    val currentLevelXp = GamificationManager.xpForLevel(profile.level)
    val nextLevelXp = GamificationManager.xpForLevel(profile.level + 1)
    val xpRange = nextLevelXp - currentLevelXp
    val xpProgress = if (xpRange > 0) (profile.totalXp - currentLevelXp).toFloat() / xpRange else 0f
    var shownXp by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(xpProgress) { shownXp = xpProgress }

    val levelText = stringResource(R.string.level_format, profile.level)
    val xpText = stringResource(
        R.string.xp_to_next_level_format,
        profile.totalXp,
        nextLevelXp - profile.totalXp
    )
    val xpStyle = znamText(13f, FontWeight.Normal, ZnamColors.label)

    ZnamPanel(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ProgressRing(
                fraction = GamificationManager.levelProgress(profile.totalXp),
                size = 52.dp,
                strokeWidth = 4.dp,
                fromZero = true
            ) {
                Text(
                    text = profile.level.toString(),
                    style = znamText(16f, FontWeight.Bold, ZnamColors.text).copy(fontSize = fixedSp(16f))
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                FitText(
                    text = levelText,
                    style = znamText(16f, FontWeight.Bold, ZnamColors.text)
                )
                // Wide enough: the XP line stands under the level; otherwise under the whole row.
                if (!compact) FitText(text = xpText, style = xpStyle)
            }

            if (profile.currentStreak > 0) {
                Spacer(modifier = Modifier.width(8.dp))
                Row(
                    modifier = Modifier
                        .background(ZnamColors.fadedFill, CardShape)
                        .border(1.dp, ZnamColors.fadedEdge, CardShape)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = AppIcons.Flame,
                        contentDescription = null,
                        tint = ZnamColors.mint,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = profile.currentStreak.toString(),
                        style = znamText(14f, FontWeight.Bold, ZnamColors.text)
                    )
                }
            }
        }

        if (compact) {
            Spacer(modifier = Modifier.height(8.dp))
            FitText(text = xpText, style = xpStyle, modifier = Modifier.fillMaxWidth())
        }

        Spacer(modifier = Modifier.height(12.dp))
        ZnamBar(fraction = shownXp, height = 8.dp)

        Spacer(modifier = Modifier.height(12.dp))
        GamificationStats(
            listOf(
                profile.totalQuizzesCompleted to stringResource(R.string.gamification_quizzes_label),
                profile.longestStreak to stringResource(R.string.gamification_best_streak_label),
                profile.perfectScoreCount to stringResource(R.string.gamification_perfects_label),
                achievements.size to stringResource(R.string.gamification_badges_label)
            )
        )

        if (achievements.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.recent_achievements_label),
                    style = znamText(13f, FontWeight.Normal, ZnamColors.label)
                )
                achievements.take(5).forEach { achievement ->
                    Text(
                        text = Achievements.icons[achievement.achievementId] ?: "⭐",
                        style = znamText(18f, FontWeight.Normal, ZnamColors.text)
                    )
                }
            }
        }
    }
}

@Composable
private fun GamificationStat(value: Int, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value.toString(),
            style = znamText(16f, FontWeight.Bold, ZnamColors.text)
        )
        FitText(
            text = label,
            style = znamText(12f, FontWeight.Normal, ZnamColors.label, TextAlign.Center)
        )
    }
}

private val StatGap = 8.dp

/**
 * The numbers of the profile card. In one row when every one fits at its natural width with at
 * least [StatGap] between neighbours (spread evenly); otherwise two per row, equal widths.
 */
@Composable
private fun GamificationStats(stats: List<Pair<Int, String>>) {
    Layout(
        content = { stats.forEach { (value, label) -> GamificationStat(value, label) } },
        modifier = Modifier.fillMaxWidth()
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val gap = StatGap.roundToPx()
        val natural = measurables.map { it.maxIntrinsicWidth(constraints.maxHeight) }
        val oneRow = natural.sum() + gap * (measurables.size - 1) <= width

        if (oneRow) {
            val placeables = measurables.mapIndexed { i, m -> m.measure(Constraints(maxWidth = natural[i])) }
            val free = width - placeables.sumOf { it.width }
            val between = max(gap, free / (placeables.size + 1))
            val start = (free - between * (placeables.size - 1)) / 2
            layout(width, placeables.maxOf { it.height }) {
                var x = start
                placeables.forEach {
                    it.placeRelative(x, 0)
                    x += it.width + between
                }
            }
        } else {
            val cell = (width - gap) / 2
            val placeables = measurables.map { it.measure(Constraints.fixedWidth(cell)) }
            val rows = placeables.chunked(2)
            val height = rows.sumOf { row -> row.maxOf { it.height } } + gap * (rows.size - 1)
            layout(width, height) {
                var y = 0
                rows.forEach { row ->
                    row.forEachIndexed { i, p -> p.placeRelative(i * (cell + gap), y) }
                    y += row.maxOf { it.height } + gap
                }
            }
        }
    }
}

@Composable
private fun localizedCategoryName(quizType: String): String {
    return when (quizType) {
        "class8.db" -> stringResource(R.string.category_class8_short)
        "class9.db" -> stringResource(R.string.category_class9_short)
        "class10.db" -> stringResource(R.string.category_class10_short)
        "db_entrance_exam.db" -> stringResource(R.string.category_entrance_exam_short)
        else -> quizType
    }
}

@Composable
private fun formatDuration(totalSeconds: Int): String {
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    return when {
        hours > 0 -> stringResource(R.string.duration_hours_minutes, hours, minutes)
        minutes > 0 -> stringResource(R.string.duration_minutes, minutes)
        else -> stringResource(R.string.duration_seconds, totalSeconds)
    }
}

@Composable
private fun formatTimeAgo(timestampMillis: Long): String {
    val diffMs = System.currentTimeMillis() - timestampMillis
    val diffMinutes = diffMs / (1000 * 60)
    val diffHours = diffMinutes / 60
    val diffDays = diffHours / 24

    return when {
        diffMinutes < 1 -> stringResource(R.string.time_just_now)
        diffMinutes < 60 -> stringResource(R.string.time_minutes_ago, diffMinutes)
        diffHours < 24 -> stringResource(R.string.time_hours_ago, diffHours)
        diffDays < 7 -> pluralStringResource(R.plurals.time_days_ago, diffDays.toInt(), diffDays)
        else -> {
            val formatter = java.text.SimpleDateFormat("dd.MM", java.util.Locale.getDefault())
            formatter.format(java.util.Date(timestampMillis))
        }
    }
}

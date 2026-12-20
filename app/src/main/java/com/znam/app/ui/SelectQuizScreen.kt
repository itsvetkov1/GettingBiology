package com.znam.app.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.znam.app.R
import com.znam.app.ui.icons.AppIcons
import com.znam.app.ui.theme.ZnamColors
import com.znam.app.ui.theme.ZnamFontFamily

/** One test to choose: the database it starts, its name and what its badge shows. */
internal class QuizChoice(
    val quizType: String,
    @StringRes val label: Int,
    val badge: String?
)

/** The four tests of the app, in the order they are shown. */
internal val QuizChoices = listOf(
    QuizChoice("class8.db", R.string.category_class8, "8"),
    QuizChoice("class9.db", R.string.category_class9, "9"),
    QuizChoice("class10.db", R.string.category_class10, "10"),
    QuizChoice("db_entrance_exam.db", R.string.category_entrance_exam, null)
)

/** Class selection except the shared background: logo, heading and four cards. */
@Composable
internal fun SelectQuizContent(
    onSelect: (String) -> Unit,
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
                        .padding(horizontal = 24.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    ZnamLogo(size = 96.dp)
                    Spacer(Modifier.height(20.dp))
                    Text(
                        text = stringResource(R.string.select_quiz_title),
                        style = TextStyle(
                            fontFamily = ZnamFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 28.sp,
                            color = ZnamColors.text,
                            textAlign = TextAlign.Center
                        ),
                        modifier = Modifier.semantics { heading() }
                    )
                    Spacer(Modifier.height(24.dp))
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuizChoices.forEach { choice ->
                            ChoiceCard(choice = choice, onClick = { onSelect(choice.quizType) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChoiceCard(choice: QuizChoice, onClick: () -> Unit) {
    ZnamChoiceCard(
        onClick = onClick,
        minHeight = 60.dp,
        description = stringResource(choice.label)
    ) { palette ->
        CardBadge(palette) {
            if (choice.badge != null) {
                Text(
                    text = choice.badge,
                    style = TextStyle(
                        fontFamily = ZnamFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = fixedSp(13f)
                    ),
                    color = palette.text
                )
            } else {
                Icon(
                    imageVector = AppIcons.School,
                    contentDescription = null,
                    tint = palette.text,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        FitText(
            text = stringResource(choice.label),
            style = TextStyle(
                fontFamily = ZnamFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                color = ZnamColors.text
            ),
            modifier = Modifier.weight(1f)
        )
    }
}

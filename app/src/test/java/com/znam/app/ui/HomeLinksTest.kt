package com.znam.app.ui

import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.znam.app.ComposeStatsActivity
import com.znam.app.R
import com.znam.app.ui.theme.ZnamTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import java.time.Duration

/**
 * The privacy links at the foot of Home.
 *
 * One test method on purpose, see [TextFitsTest]; the SDK differs from those of the other Compose
 * tests for the reason given in [QuizTapTest].
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33])
class HomeLinksTest {

    private val calls = ArrayList<String>()
    private lateinit var activity: ComponentActivity

    @After
    fun tearDown() = stopKoin()

    @Test
    fun linksShowAndCallTheirOwnCallbacks() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        RuntimeEnvironment.setQualifiers("bg-w360dp-h800dp-port-xhdpi")
        show(showAdChoices = false)

        val privacy = activity.getString(R.string.privacy_policy_link)
        val choices = activity.getString(R.string.ad_choices_link)
        assertEquals(1, nodes(privacy).size)
        assertEquals(0, nodes(choices).size)

        show(showAdChoices = true)

        for ((text, call) in listOf(privacy to "privacy", choices to "choices")) {
            val link = nodes(text).single()
            assertEquals(text, Role.Button, link.config.getOrNull(SemanticsProperties.Role))
            val height = link.size.height / activity.resources.displayMetrics.density
            assertTrue("$text is $height dp high", height >= 48f)
            calls.clear()
            link.config[SemanticsActions.OnClick].action!!.invoke()
            frames()
            assertEquals(text, listOf(call), calls.toList())
        }
    }

    /** A new screen each time: a link added to a screen on show gets no size under Robolectric. */
    private fun show(showAdChoices: Boolean) {
        activity = Robolectric.buildActivity(ComposeStatsActivity::class.java).setup().get()
        activity.setContent {
            ZnamTheme {
                ZnamBackground {
                    HomeContent(
                        profile = HomeProfile(5, 1240, 5),
                        challengeNameRes = R.string.daily_challenge_class9,
                        challengeDone = false,
                        onStart = { calls.add("start") },
                        onDailyChallenge = { calls.add("challenge") },
                        onStats = { calls.add("stats") },
                        showAdChoices = showAdChoices,
                        onPrivacyPolicy = { calls.add("privacy") },
                        onAdChoices = { calls.add("choices") }
                    )
                }
            }
        }
        frames()
    }

    private fun frames() = repeat(40) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)) }

    /** The nodes of the merged tree, as TalkBack sees it, that carry [text]. */
    private fun nodes(text: String): List<SemanticsNode> {
        fun all(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::all)
        return roots(activity.window.decorView)
            .flatMap { all(it.semanticsOwner.rootSemanticsNode) }
            .filter { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text } }
    }

    private fun roots(view: View): List<RootForTest> =
        (if (view is RootForTest) listOf(view) else emptyList()) +
            (if (view is ViewGroup) (0 until view.childCount).flatMap { roots(view.getChildAt(it)) } else emptyList())
}

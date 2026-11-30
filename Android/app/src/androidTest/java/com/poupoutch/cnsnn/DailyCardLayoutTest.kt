package com.poupoutch.cnsnn

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.poupoutch.cnsnn.ui.DailyFoundTitle
import com.poupoutch.cnsnn.ui.DailyResult
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import androidx.compose.foundation.layout.Box

/** The found daily word stays whole next to its time and rank (or above them when long), even on a narrow phone (Galaxy S9 width and less). */
@RunWith(AndroidJUnit4::class)
class DailyCardLayoutTest {
    @get:Rule val rule = createComposeRule()

    private fun layout(tag: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.first()
    }

    /** The line drawn wider than the space it was given, so cut on the right. Measured on the line itself:
     *  without soft wrap the paragraph is laid out on an unbounded width, so its own width says nothing. */
    private fun overflowsWidth(layout: TextLayoutResult) = layout.getLineRight(0) > layout.size.width + 0.5f

    private fun check(word: String, width: Int) {
        // The widest result: a time past 10 minutes and a place among 1 234 players.
        rule.setContent { Box(Modifier.width(width.dp)) { DailyFoundTitle(word, correct = true, result = { DailyResult(true, 754_000, 456 to 1234, it) }) } }
        val shown = layout("dailyWord")
        assertFalse("$word coupé à ${width}dp", overflowsWidth(shown))
        assertFalse("$word tronqué à ${width}dp", shown.isLineEllipsized(0))
    }

    @Test fun gyrophareOnGalaxyS9() = check("GYROPHARE", 284)
    @Test fun eightLettersNextToTheResult() = check("ESCARGOT", 284)
    @Test fun longWordOnSmallPhone() = check("ANTICONSTITUTION", 250)
}

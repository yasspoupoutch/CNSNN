package com.poupoutch.cnsnn.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em

// CNSNN's own lightning, the sign of the Éclairs: one drawing everywhere, from the small one after a number to the big
// one that cuts the screen when an opponent arrives. Never the phone's emoji, which changes from one brand to another.
// The twin of the iPhone's Bolt.swift (same points).

object Bolt {
    /** The small sign's width for a height of 1. */
    const val WIDTH = 0.62f
    /**
     * In parts of its frame: the left edge down to the tip, then the right edge back up. Shape "B · Massif" chosen by
     * Yasin on 25 Dec 2026: the first one was too thin next to the points and on "Trouver un adversaire".
     */
    private val points = floatArrayOf(0.532f, 0f, 0.016f, 0.628f, 0.403f, 0.628f, 0.21f, 1f, 0.984f, 0.319f, 0.613f, 0.319f, 0.919f, 0f)
    /** The outline filling a frame of [wide] by [high] whose top left corner is at ([x], [y]). */
    fun path(wide: Float, high: Float, x: Float = 0f, y: Float = 0f) = Path().apply {
        for (i in points.indices step 2) if (i == 0) moveTo(x + points[i] * wide, y + points[i + 1] * high) else lineTo(x + points[i] * wide, y + points[i + 1] * high)
        close()
    }
    /** Small, in one colour, with soft corners. */
    fun DrawScope.drawBolt(color: Color) {
        val round = size.height * 0.05f; val high = minOf(size.height, size.width / WIDTH) - round
        val path = path(high * WIDTH, high, (size.width - high * WIDTH) / 2, (size.height - high) / 2)
        drawPath(path, color, style = Fill); drawPath(path, color, style = Stroke(round, join = StrokeJoin.Round))
    }
}

/** The lightning alone, [size] tall. */
@Composable
fun BoltSign(size: Dp, modifier: Modifier = Modifier, color: Color = Palette.accent) = Canvas(modifier.size(size)) { with(Bolt) { drawBolt(color) } }

/** A text where each "⚡" is CNSNN's own lightning ([bolt]: its colour). Screen readers and tests still find "⚡". */
@Composable
fun BoltText(text: String, modifier: Modifier = Modifier, fontSize: TextUnit = TextUnit.Unspecified, fontWeight: FontWeight? = null, color: Color = Color.Unspecified, bolt: Color = Palette.accent,
             textAlign: TextAlign? = null, maxLines: Int = Int.MAX_VALUE) =
    BoltText(AnnotatedString(text), modifier, fontSize, fontWeight, color, bolt, textAlign, maxLines)

@Composable
fun BoltText(text: AnnotatedString, modifier: Modifier = Modifier, fontSize: TextUnit = TextUnit.Unspecified, fontWeight: FontWeight? = null, color: Color = Color.Unspecified, bolt: Color = Palette.accent,
             textAlign: TextAlign? = null, maxLines: Int = Int.MAX_VALUE, lineHeight: TextUnit = TextUnit.Unspecified) {
    val drawn = buildAnnotatedString {
        var from = 0
        while (true) {
            val at = text.text.indexOf('⚡', from)
            if (at < 0) { append(text.subSequence(from, text.length)); break }
            append(text.subSequence(from, at)); appendInlineContent("bolt", "⚡"); from = at + 1
        }
    }
    Text(drawn, modifier, color, fontSize, fontWeight = fontWeight, textAlign = textAlign, maxLines = maxLines, lineHeight = lineHeight, style = LocalTextStyle.current,
        inlineContent = mapOf("bolt" to InlineTextContent(Placeholder(0.70.em, 1.0.em, PlaceholderVerticalAlign.TextCenter)) { Canvas(Modifier.fillMaxSize()) { with(Bolt) { drawBolt(bolt) } } }))
}

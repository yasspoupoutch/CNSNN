package com.poupoutch.cnsnn.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.poupoutch.cnsnn.core.DuelEmote
import com.poupoutch.cnsnn.core.LiveDuel
import com.poupoutch.cnsnn.state.AppViewModel

// The pieces the Duel screen, the duel itself and its result share (notes/duel/nouvel-ecran).

/** The Duel screens' night blue, next to the gold of the Éclairs. */
object DuelBlue {
    val color = Color(0xFF729FC5)
    val text = Color(0xFFCFE2F5)
    val card = Brush.linearGradient(listOf(color.copy(alpha = 0.22f), color.copy(alpha = 0.06f)))
    val border = BorderStroke(1.dp, color.copy(alpha = 0.36f))
    val faint = Color(0xFFB9B6C8)
}

/** "42 ⚡", the way every screen writes the Éclairs. */
fun bolts(count: Int) = "$count ⚡"
/** "1er", "12e". */
fun place(rank: Int) = if (rank == 1) "1er" else "${rank}e"

/** A player of a duel: the avatar, a crown above for the winner, an emote that plays in its place. */
@Composable
fun DuelFace(state: AppViewModel, side: LiveDuel.Side, name: String, size: Dp, emote: DuelEmote?, modifier: Modifier = Modifier,
             crowned: Boolean = false, faded: Boolean = false, below: @Composable () -> Unit = {}) {
    val reduce = rememberReduceMotion()
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (crowned) Icon(CrownIcon, "Gagnant", Modifier.size(size * 0.32f), tint = Palette.accent)
        Box(contentAlignment = Alignment.Center) {
            // Yoyo takes the avatar's place while it plays, bigger, never over the word.
            val seen by animateFloatAsState(if (emote != null) 0f else if (faded) 0.75f else 1f, label = "avatar")
            Avatar(side.name, state.avatarOf(side.uid), size, Modifier.alpha(seen)
                .then(if (crowned) Modifier.border(3.dp, Palette.accent, CircleShape) else Modifier), sign = state.signOf(side.uid))
            Box(Modifier.size(size), contentAlignment = Alignment.Center) {
                androidx.compose.animation.AnimatedVisibility(emote != null, Modifier.requiredSize(size * 1.65f).offset(y = -size * (if (size > 75.dp) 0.24f else 0.14f)),
                    enter = if (reduce) fadeIn() else scaleIn(spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), 0.4f) + fadeIn(), exit = fadeOut()) {
                    EmoteSticker(emote, side.name)
                }
            }
        }
        if (name.isNotEmpty()) Text(name, fontSize = if (size > 70.dp) 17.sp else 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = if (size > 70.dp) 8.dp else 3.dp).width(size * 1.7f).align(Alignment.CenterHorizontally),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        below()
    }
}

@Composable
internal fun EmoteSticker(emote: DuelEmote?, from: String) {
    // Kept while it fades out: the emote is already null then.
    val last = androidx.compose.runtime.remember { arrayOfNulls<DuelEmote>(1) }
    if (emote != null) last[0] = emote
    val shown = last[0] ?: return
    androidx.compose.runtime.key(shown.id) { EmoteMovie(shown, Modifier.fillMaxSize().semantics { contentDescription = "$from : ${shown.label}" }.testTag("emoteBubble")) }
}

/** The emotes the player owns, small and side by side (they slide when there are many); faint until the next one can go. */
@Composable
fun EmoteRow(emotes: List<DuelEmote>, ready: Boolean, size: Dp, modifier: Modifier = Modifier, send: (DuelEmote) -> Unit) {
    val slide = rememberScrollState()
    // The last one fades out when others are hidden after it.
    val edge = if (slide.canScrollForward) Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent { drawContent(); drawRect(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), this.size.width - 34.dp.toPx(), this.size.width), blendMode = BlendMode.DstIn) } else Modifier
    Row(modifier.then(edge).horizontalScroll(slide), horizontalArrangement = Arrangement.spacedBy(size * 0.14f), verticalAlignment = Alignment.CenterVertically) {
        for (emote in emotes) {
            val shape = RoundedCornerShape(size * 0.34f)
            Box(Modifier.size(size).alpha(if (ready) 1f else 0.4f).clip(shape).background(Palette.fill1).border(1.dp, Palette.line, shape)
                .clickable(enabled = ready, onClickLabel = "Envoyer") { send(emote) }.semantics(mergeDescendants = true) { contentDescription = emote.label }.testTag("emote-${emote.id}"),
                contentAlignment = Alignment.Center) {
                Image(painterResource(emotePicture(emote)), null, Modifier.size(size * 0.9f))
            }
        }
    }
}

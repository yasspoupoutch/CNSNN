package com.poupoutch.cnsnn.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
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

/** A player of a duel: the avatar, a crown above for the winner, an emote that pops beside it. */
@Composable
fun DuelFace(state: AppViewModel, side: LiveDuel.Side, name: String, size: Dp, emote: DuelEmote?, emoteOnLeft: Boolean, modifier: Modifier = Modifier,
             crowned: Boolean = false, faded: Boolean = false, below: @Composable () -> Unit = {}) {
    val reduce = rememberReduceMotion()
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (crowned) Icon(CrownIcon, "Gagnant", Modifier.size(size * 0.32f), tint = Palette.accent)
        Box(contentAlignment = Alignment.Center) {
            Avatar(side.name, state.avatarOf(side.uid), size, Modifier.alpha(if (faded) 0.75f else 1f)
                .then(if (crowned) Modifier.border(3.dp, Palette.accent, CircleShape) else Modifier), sign = state.signOf(side.uid))
            // Beside the player, towards the middle of the screen, never over the word.
            Box(Modifier.align(if (emoteOnLeft) Alignment.TopStart else Alignment.TopEnd).offset(x = if (emoteOnLeft) -size * 0.55f else size * 0.55f, y = -size * 0.12f)) {
                androidx.compose.animation.AnimatedVisibility(emote != null,
                    enter = if (reduce) fadeIn() else scaleIn(spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow)) + fadeIn(), exit = fadeOut()) {
                    EmoteBubble(emote, side.name, size * 0.72f)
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
private fun EmoteBubble(emote: DuelEmote?, from: String, size: Dp) {
    // Kept while it fades out: the emote is already null then.
    val last = androidx.compose.runtime.remember { arrayOfNulls<DuelEmote>(1) }
    if (emote != null) last[0] = emote
    val shown = last[0] ?: return
    Box(Modifier.size(size).background(Color.White, RoundedCornerShape(size * 0.4f)).semantics { contentDescription = "$from : ${shown.label}" }.testTag("emoteBubble"),
        contentAlignment = Alignment.Center) {
        Text(shown.emoji, fontSize = (size.value * 0.56f).sp, lineHeight = (size.value * 0.7f).sp, modifier = Modifier.semantics { contentDescription = "" })
    }
}

/** The emotes the player owns, small and side by side; faint until the next one can go. */
@Composable
fun EmoteRow(emotes: List<DuelEmote>, ready: Boolean, size: Dp, modifier: Modifier = Modifier, send: (DuelEmote) -> Unit) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(size * 0.14f), verticalAlignment = Alignment.CenterVertically) {
        for (emote in emotes) {
            val shape = RoundedCornerShape(size * 0.34f)
            Box(Modifier.size(size).alpha(if (ready) 1f else 0.4f).clip(shape).background(Palette.fill1).border(1.dp, Palette.line, shape)
                .clickable(enabled = ready, onClickLabel = "Envoyer") { send(emote) }.semantics(mergeDescendants = true) { contentDescription = emote.label }.testTag("emote-${emote.id}"),
                contentAlignment = Alignment.Center) {
                Text(emote.emoji, fontSize = (size.value * 0.5f).sp, lineHeight = (size.value * 0.62f).sp)
            }
        }
    }
}

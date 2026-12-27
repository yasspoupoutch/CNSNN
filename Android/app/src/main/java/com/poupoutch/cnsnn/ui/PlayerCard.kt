package com.poupoutch.cnsnn.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.poupoutch.cnsnn.core.DuelRating
import com.poupoutch.cnsnn.data.CloudError
import com.poupoutch.cnsnn.state.AppViewModel
import kotlinx.coroutines.launch

/** Who a player card is about, from the ranking line that was touched (nothing read for it but the Éclairs). iPhone: PlayerCardInfo. */
data class PlayerCardInfo(
    val uid: String,
    val name: String,
    val avatar: Int,
    val sign: String?,
    /** "3e du jour", "12e de la semaine"... null where no place makes sense. */
    val place: String? = null,
    val streak: Int = 0,
    /** Known already (the Éclairs ranking): not read again. */
    val rating: DuelRating? = null,
)

/** A card for a ranking line: the colour and sign as the line shows them. */
fun AppViewModel.card(uid: String, name: String, avatar: Int?, sign: String?, place: String? = null, streak: Int = 0, rating: DuelRating? = null) =
    PlayerCardInfo(uid, name, avatarOf(uid, avatar), signOf(uid, avatar, sign), place, streak, rating)

/**
 * The player card (Yasin 24 Dec, mockup notes/profil/propositions-2026-12-24.png): touch a pseudo in a ranking and
 * their card comes up: colour and sign, badge with the Mot d'or star, Éclairs and duel tally, and "Défier" for a
 * friend or an opponent already met. One read: the player's Éclairs line.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerCardSheet(state: AppViewModel, info: PlayerCardInfo, close: () -> Unit) {
    var rating by remember(info.uid) { mutableStateOf(info.rating) }
    var read by remember(info.uid) { mutableStateOf(info.rating != null) }
    var asking by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var befriending by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val me = state.uid
    val isMe = info.uid == me
    // A friend: the usual 48-hour challenge. Someone met in a duel, not a friend: the "Revanche" of the last duel with them.
    val friend = state.rankings.friends.any { it.uid == info.uid }
    val lastDuel = me?.let { user -> state.duels.log.firstOrNull { it.theirs(user).uid == info.uid && it.cardIds.isNotEmpty() && it.id !in state.duels.revenged } }
    val canChallenge = !isMe && !state.isSuspended && (friend || lastDuel != null)
    LaunchedEffect(info.uid) {
        if (!isMe) state.refreshFriendRequests()
        if (read) return@LaunchedEffect
        rating = if (isMe && state.duels.ready) state.duels.rating else runCatching { state.cloud.duelRating(info.uid) }.getOrNull()
        read = true
    }
    ModalBottomSheet(close, containerColor = Palette.surfaceHigh) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            PlayerCardFace(info, state.champions?.badge(info.uid), rating, read)
            if (canChallenge) {
                androidx.compose.material3.Button({ haptics.selection(); asking = true }, Modifier.padding(top = 16.dp).fillMaxWidth().height(56.dp).testTag("playerCard.challenge"),
                    enabled = !sending, shape = RoundedCornerShape(28.dp)) {
                    BoltText(if (sending) "…" else "⚡ Défier " + info.name, fontSize = 17.sp, fontWeight = FontWeight.Bold, bolt = Palette.onAccent, maxLines = 1)
                }
            }
            // 1.7.3 (Yasin 24 Dec): a stranger gets a friend request; once accepted, Défier works for both.
            if (!isMe && !friend && !state.isSuspended && me != null) {
                val asked = state.friendRequestsIn.firstOrNull { it.from == info.uid }
                fun befriend(action: suspend () -> Unit) {
                    if (befriending) return
                    haptics.selection(); befriending = true; message = null
                    scope.launch { try { action() } catch (e: Exception) { message = CloudError.message(e); haptics.retry() }; befriending = false }
                }
                val top = Modifier.padding(top = if (canChallenge) 8.dp else 16.dp)
                when {
                    asked != null -> TonalButton("Accepter la demande", top.fillMaxWidth().testTag("playerCard.accept"), enabled = !befriending) { befriend { state.acceptFriendRequest(asked) } }
                    state.friendRequestsSent.any { it.to == info.uid } ->
                        Text("Demande envoyée", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Palette.secondary, modifier = top.height(46.dp).testTag("playerCard.sent"))
                    else -> TonalButton("Ajouter en ami", top.fillMaxWidth().testTag("playerCard.addFriend"), enabled = !befriending) { befriend { state.sendFriendRequest(info.uid, info.name) } }
                }
            }
            message?.let { Text(it, fontSize = 13.sp, color = Palette.secondary, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp)) }
        }
    }
    // The clock of a 48-hour challenge starts at once: said before, with the words of "Revanche".
    if (asking) AlertDialog({ asking = false }, title = { Text("Défier ${info.name} ?") },
        text = { Text("Vous jouez 5 mots tout de suite, puis ${info.name} a 48 h pour vous répondre.") },
        confirmButton = { TextButton({
            asking = false; sending = true; message = null
            scope.launch {
                try {
                    val made = if (friend) state.sendChallenge(info.uid, info.name) else lastDuel?.let { state.duels.revenge(it, state) }
                    if (made != null) { close(); state.liveDuelRequest = "challenge:" + made.id }
                } catch (e: Exception) { message = CloudError.message(e); haptics.retry() }
                sending = false
            }
        }) { Text("Jouer") } },
        dismissButton = { TextButton({ asking = false }) { Text("Annuler") } })
}

/** The card itself, the same for the others and at the top of my Profil ("comme les autres te voient"). */
@Composable
fun PlayerCardFace(info: PlayerCardInfo, badge: Pair<Int, Boolean>?, rating: DuelRating?, ready: Boolean = true, editAvatar: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (editAvatar != null) {
            Box(Modifier.clickable(onClick = editAvatar).testTag("profile.avatar")) {
                Avatar(info.name, info.avatar, 84.dp, sign = info.sign)
                Box(Modifier.align(Alignment.BottomEnd).offset(2.dp, 2.dp).size(26.dp)
                    .background(Palette.accent, CircleShape).border(2.dp, Palette.background, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Edit, "Couleur et signe de l’avatar", tint = Palette.onAccent, modifier = Modifier.size(14.dp))
                }
            }
        } else Avatar(info.name, info.avatar, 84.dp, sign = info.sign)
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(info.name, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (badge?.second == true) SparklePicto(16.dp)
        }
        cardSubtitle(info)?.let { Text(it, fontSize = 13.sp, color = Palette.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp)) }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (badge != null) CardTile(com.poupoutch.cnsnn.core.DailyBadge.name(badge.first)) { DailyBadgeImage(badge.first, 30.dp) }
            CardTile("Éclairs") { BoltText(if (ready) "⚡ ${rating?.bolts ?: 0}" else "⚡ …", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Palette.accent) }
            CardTile("V · D en duel") { Text("${rating?.wins ?: 0} · ${rating?.losses ?: 0}", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold) }
        }
    }
}

/** "3e du jour · série de 12 jours 🔥" (wording OK Yasin 24 Dec). */
fun cardSubtitle(info: PlayerCardInfo): String? =
    listOfNotNull(info.place, if (info.streak > 0) "série de ${info.streak} jour${if (info.streak > 1) "s" else ""} 🔥" else null)
        .takeIf { it.isNotEmpty() }?.joinToString(" · ")

@Composable
private fun RowScope.CardTile(label: String, top: @Composable () -> Unit) {
    Column(Modifier.weight(1f).background(Palette.fill1, RoundedCornerShape(18.dp)).padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.height(30.dp), contentAlignment = Alignment.Center) { top() }
        Text(label, fontSize = 11.5.sp, color = Palette.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

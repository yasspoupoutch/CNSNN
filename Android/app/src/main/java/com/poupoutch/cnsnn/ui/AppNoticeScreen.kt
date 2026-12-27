package com.poupoutch.cnsnn.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.poupoutch.cnsnn.R
import com.poupoutch.cnsnn.core.AppNotice

/**
 * 1.7.2 (Yasin 20-21 Dec 2026, notes/mise-a-jour): what CNSNN says at launch, from `meta/app` (core/AppNotice.kt).
 * A new version or Yasin's message: a card from the bottom, once. A forced update: the whole screen, no way around it.
 * Same texts as the iPhone's AppNoticeView.
 */
@Composable
fun AppNoticeScreen(notice: AppNotice, seeNews: (AppNotice.WhatsNew) -> Unit = {}, close: () -> Unit) {
    val context = LocalContext.current
    val forced = notice is AppNotice.Forced
    fun openStore() {
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.poupoutch.cnsnn")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(market) }.onFailure {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=com.poupoutch.cnsnn")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }
    val title = when (notice) {
        AppNotice.Forced -> "Une nouvelle version vous attend"
        is AppNotice.Update -> "Nouvelle version de CNSNN"
        is AppNotice.Message -> notice.message.title
        is AppNotice.WhatsNew -> "Du nouveau dans CNSNN !"
    }
    val text = when (notice) {
        AppNotice.Forced -> "Mettez CNSNN à jour pour continuer à jouer. Votre progression est gardée."
        is AppNotice.Update -> "Elle est prête dans le store, avec plein de nouveautés."
        is AppNotice.Message -> notice.message.text
        is AppNotice.WhatsNew -> ""
    }
    val button = when (notice) {
        is AppNotice.Message -> notice.message.button?.takeIf { it.isNotBlank() } ?: "Super !"
        is AppNotice.WhatsNew -> "Voir"
        else -> "Mettre à jour"
    }
    val primary = {
        when (notice) {
            AppNotice.Forced -> openStore()
            is AppNotice.Update -> { openStore(); close() }
            is AppNotice.Message -> close()
            is AppNotice.WhatsNew -> { seeNews(notice); close() }
        }
    }
    val content: @Composable () -> Unit = {
        Column(Modifier.widthIn(max = 420.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Image(painterResource(if (notice is AppNotice.Update) R.drawable.emote_facile else R.drawable.emote_eureka), null,
                Modifier.size(if (forced) 130.dp else 96.dp))
            Text(title, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Palette.foreground, textAlign = TextAlign.Center)
            if (text.isNotBlank()) Text(text, fontSize = 15.sp, color = Palette.secondary, textAlign = TextAlign.Center)
            (notice as? AppNotice.WhatsNew)?.let { news ->
                // 1.7.2 news: one line per new thing open for this player (texts of notes/nouveautes-maj, variant B).
                Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    if (news.duel) NewsRow("Le Duel", "Gagnez des Éclairs, défiez en Chrono 1 min") { BoltSign(22.dp) }
                    if (news.grids) NewsRow("Grilles en illimité", "Une nouvelle grille à chaque partie") { PictoIcon(Picto.DEFI, Palette.accent, 22.dp) }
                }
            }
            (notice as? AppNotice.Message)?.message?.signature?.takeIf { it.isNotBlank() }?.let {
                Text(it, fontSize = 13.sp, color = Palette.tertiary, textAlign = TextAlign.Center)
            }
            PrimaryButton(button, Modifier.padding(top = 12.dp).testTag("appNotice.primary")) { primary() }
            if (notice is AppNotice.Update) {
                TextButton(close, Modifier.heightIn(min = 44.dp).testTag("appNotice.later")) { Text("Plus tard", fontSize = 14.sp, color = Palette.secondary) }
            }
        }
    }
    FullScreenDialog({ if (!forced) close() }, DialogProperties(dismissOnBackPress = !forced, dismissOnClickOutside = false,
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) { bars ->
        if (forced) {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Palette.backgroundTop, Palette.background))).then(bars)
                .verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 40.dp).testTag("appNotice"),
                contentAlignment = Alignment.Center) { content() }
        } else {
            val tap = remember { MutableInteractionSource() }
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.42f)).clickable(tap, null) { close() }.testTag("appNotice"),
                contentAlignment = Alignment.BottomCenter) {
                val shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
                Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFF2E2660), Color(0xFF10122A))), shape)
                    .border(1.dp, Color.White.copy(alpha = 0.16f), shape).clickable(remember { MutableInteractionSource() }, null) {}
                    .then(bars).padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 26.dp), contentAlignment = Alignment.TopCenter) { content() }
            }
        }
    }
}

@Composable
private fun NewsRow(title: String, line: String, icon: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.12f)))
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) { icon() }
            Column(Modifier.padding(start = 12.dp)) {
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Palette.foreground)
                Text(line, fontSize = 13.sp, color = Palette.secondary)
            }
        }
    }
}

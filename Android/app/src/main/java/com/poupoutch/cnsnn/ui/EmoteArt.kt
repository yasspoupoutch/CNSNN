package com.poupoutch.cnsnn.ui

import android.content.Context
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.widget.ImageView
import androidx.annotation.DrawableRes
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.viewinterop.AndroidView
import com.poupoutch.cnsnn.R
import com.poupoutch.cnsnn.core.DuelEmote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Yoyo's emotes, made by Yasin: the still picture of the buttons and the animation (assets/emotes/<id>.webp,
// 320 px, transparent, played once). The same files as the iPhone's App/Resources/Emotes.

@DrawableRes
fun emotePicture(emote: DuelEmote): Int = when (emote.id) {
    "mdr" -> R.drawable.emote_mdr
    "pleure" -> R.drawable.emote_pleure
    "facile" -> R.drawable.emote_facile
    "respect" -> R.drawable.emote_respect
    "reflexion" -> R.drawable.emote_reflexion
    "quoi" -> R.drawable.emote_quoi
    "eureka" -> R.drawable.emote_eureka
    "tictac" -> R.drawable.emote_tictac
    else -> R.drawable.emote_rage
}

/** The animation, once. Before Android 9, with animations turned off, or if it cannot be read: the still picture. */
@Composable
fun EmoteMovie(emote: DuelEmote, modifier: Modifier) {
    val context = LocalContext.current
    if (Build.VERSION.SDK_INT < 28 || rememberReduceMotion()) { Image(painterResource(emotePicture(emote)), null, modifier); return }
    // Null while it loads, a few milliseconds.
    val film by produceState<Result<Drawable>?>(null, emote.id) { value = withContext(Dispatchers.IO) { runCatching { readFilm(context, emote) } } }
    val drawable = film?.getOrNull()
    if (film?.isFailure == true) Image(painterResource(emotePicture(emote)), null, modifier)
    else AndroidView({ ImageView(it) }, modifier) { view -> if (drawable != null && view.drawable !== drawable) { view.setImageDrawable(drawable); startFilm(drawable) } }
}

@RequiresApi(28)
private fun readFilm(context: Context, emote: DuelEmote): Drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(context.assets, "emotes/${emote.id}.webp"))

@RequiresApi(28)
private fun startFilm(drawable: Drawable) { (drawable as? AnimatedImageDrawable)?.run { repeatCount = 0; start() } }

package com.poupoutch.cnsnn.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * A full-screen Dialog drawn under the system bars. Some phones give the dialog's own window no bar insets
 * (Ingrid7, Sunday 6 Dec 2026: the Mot d'or's Valider key under the three-button bar, so no way to answer):
 * [content] gets a padding that keeps clear of the app's bars and of the dialog's, whichever is larger.
 */
@Composable
fun FullScreenDialog(onDismiss: () -> Unit, properties: DialogProperties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
                     content: @Composable (bars: Modifier) -> Unit) {
    val app = WindowInsets.systemBars
    Dialog(onDismiss, properties) {
        if (GoldTestHooks.demo) GoldTestHooks.dialogBottom = WindowInsets.navigationBars.getBottom(LocalDensity.current)
        content(Modifier.windowInsetsPadding(app.union(WindowInsets.systemBars)))
    }
}

/** Interface tests: the Mot d'or screen opens over the home page with a sample word (like iOS --gold-screen). */
object GoldTestHooks {
    @Volatile var demo = false
    /** The navigation bar height the dialog's own window reported, in pixels (tests only). */
    @Volatile var dialogBottom = -1
}

package com.poupoutch.cnsnn.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.poupoutch.cnsnn.core.GameLanguage
import com.poupoutch.cnsnn.state.AppViewModel

/**
 * 2.0: the language of the words, at first launch then from Profil > Aide, règles et confidentialité
 * (same as LanguagePickerView on the iPhone). Both languages are written in their own words.
 * The first-launch question cannot be dismissed without a choice.
 */
@Composable
fun LanguagePicker(state: AppViewModel) {
    val firstTime = !state.languageChosen
    Dialog(onDismissRequest = { if (!firstTime) state.askLanguage = false },
        properties = DialogProperties(dismissOnBackPress = !firstTime, dismissOnClickOutside = !firstTime)) {
        SectionCard(padding = 0.dp, radius = 24.dp) {
            Column(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Choisis ta langue\nChoose your language", fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Spacer(Modifier.heightIn(min = 4.dp))
                GameLanguage.entries.forEachIndexed { index, language ->
                    if (index > 0) Divider()
                    Row(Modifier.fillMaxWidth().clickable { state.chooseLanguage(language) }.heightIn(min = 60.dp).padding(horizontal = 18.dp)
                        .testTag("language." + language.code), verticalAlignment = Alignment.CenterVertically) {
                        Text(language.title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        if (state.language == language) Icon(Icons.Filled.Check, null, tint = Palette.mint)
                    }
                }
            }
        }
    }
}

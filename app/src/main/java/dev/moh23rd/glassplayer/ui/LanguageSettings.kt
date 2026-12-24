package dev.moh23rd.glassplayer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.R
import dev.moh23rd.glassplayer.i18n.AppLanguage
import dev.moh23rd.glassplayer.i18n.AppLocaleStore

/** System default, English and the 15 translated languages, in picker order. */
val languageChoices: List<AppLanguage> =
    listOf(AppLanguage.System, AppLanguage.English) + AppLanguage.translated

/** The label of a language choice: the localized "System default" or the language's own name. */
@Composable
fun languageLabel(language: AppLanguage): String =
    if (language == AppLanguage.System) stringResource(R.string.language_system) else language.nativeName

/**
 * A plain Material single-choice list of the app languages. Used by the
 * Language card in Settings → Appearance and by the setup wizard. Selecting a
 * language applies it at once through [AppLocaleStore], which recreates the
 * activity so every screen uses the chosen language.
 */
@Composable
fun LanguagePicker(
    selected: AppLanguage,
    onSelect: (AppLanguage) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        languageChoices.forEach { language ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(
                        selected = language == selected,
                        onClick = { onSelect(language) },
                        role = Role.RadioButton,
                    )
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = language == selected, onClick = null)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = languageLabel(language),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

/**
 * The Language card content in Settings → Appearance: a short body text and
 * the language picker. The chosen language is saved by [AppLocaleStore].
 */
@Composable
fun LanguageSection() {
    val context = LocalContext.current
    var selected by remember { mutableStateOf(AppLocaleStore.current(context)) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.language_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LanguagePicker(
            selected = selected,
            onSelect = { language ->
                selected = language
                AppLocaleStore.apply(context, language)
            },
        )
    }
}

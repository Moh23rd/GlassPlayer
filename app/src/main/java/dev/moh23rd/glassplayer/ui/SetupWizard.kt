package dev.moh23rd.glassplayer.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import dev.moh23rd.glassplayer.R
import dev.moh23rd.glassplayer.i18n.AppLanguage
import dev.moh23rd.glassplayer.i18n.AppLocaleStore
import dev.moh23rd.glassplayer.library.MediaStoreSource
import dev.moh23rd.glassplayer.onboarding.OnboardingStore
import dev.moh23rd.glassplayer.onboarding.SetupStep
import dev.moh23rd.glassplayer.onboarding.sanitizeSetupStep
import dev.moh23rd.glassplayer.onboarding.stepAfter
import dev.moh23rd.glassplayer.settings.AppSettings
import dev.supergooey.materialglass.ui.theme.ThemeMode
import dev.supergooey.materialglass.ui.theme.ThemeSettings

/**
 * The first-run setup wizard: Welcome, Language, Look, Music and Ready. It
 * shows on a fresh install after the splash screen, and can be opened again
 * from Settings → About → Open setup wizard. It is plain Material on the
 * theme surface; no glass and no network.
 *
 * The current page is saved with [OnboardingStore.setWizardStep], so choosing
 * a language (which recreates the activity) resumes on the same page. Finish
 * and Skip both call [onDone]; the caller marks setup done.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SetupWizard(onDone: () -> Unit, reopen: Boolean = false) {
    val context = LocalContext.current
    var step by remember {
        mutableStateOf(sanitizeSetupStep(if (reopen) 0 else OnboardingStore.wizardStep(context)))
    }
    var language by remember { mutableStateOf(AppLocaleStore.current(context)) }
    var hasMusic by remember { mutableStateOf(MediaStoreSource.hasPermission(context)) }
    var hasNotifications by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    val musicLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasMusic = granted || MediaStoreSource.hasPermission(context)
    }
    val notifyLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasNotifications = granted ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }
    val goTo: (SetupStep) -> Unit = { next ->
        step = next
        OnboardingStore.setWizardStep(context, next.position)
    }
    BackHandler {
        if (step == SetupStep.Welcome) onDone() else goTo(stepAfter(step, -1))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 24.dp, vertical = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.setup_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onDone) {
                    Text(stringResource(R.string.setup_skip))
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.setup_step, step.position + 1, SetupStep.entries.size),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { (step.position + 1).toFloat() / SetupStep.entries.size.toFloat() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp),
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(top = 20.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                when (step) {
                    SetupStep.Welcome -> SetupHeader(
                        icon = true,
                        title = stringResource(R.string.setup_welcome_title),
                        body = stringResource(R.string.setup_welcome_body),
                    )

                    SetupStep.Language -> {
                        SetupHeader(
                            icon = false,
                            title = stringResource(R.string.setup_language_title),
                            body = stringResource(R.string.setup_language_body),
                        )
                        LanguagePicker(
                            selected = language,
                            onSelect = { chosen ->
                                language = chosen
                                OnboardingStore.setWizardStep(context, step.position)
                                AppLocaleStore.apply(context, chosen)
                            },
                        )
                    }

                    SetupStep.Look -> {
                        SetupHeader(
                            icon = false,
                            title = stringResource(R.string.setup_look_title),
                            body = stringResource(R.string.setup_look_body),
                        )
                        val mode = ThemeSettings.mode
                        val options = listOf(
                            ThemeMode.System to R.string.setup_theme_system,
                            ThemeMode.Light to R.string.setup_theme_light,
                            ThemeMode.Dark to R.string.setup_theme_dark,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            options.forEach { (option, label) ->
                                FilterChip(
                                    selected = mode == option,
                                    onClick = { AppSettings.setThemeMode(context, option) },
                                    label = { Text(stringResource(label)) },
                                )
                            }
                        }
                    }

                    SetupStep.Music -> {
                        SetupHeader(
                            icon = false,
                            title = stringResource(R.string.setup_music_title),
                            body = stringResource(R.string.setup_music_body),
                        )
                        PermissionButton(
                            granted = hasMusic,
                            label = stringResource(
                                if (hasMusic) R.string.setup_music_allowed else R.string.setup_allow_music,
                            ),
                            onClick = { musicLauncher.launch(Manifest.permission.READ_MEDIA_AUDIO) },
                        )
                        PermissionButton(
                            granted = hasNotifications,
                            label = stringResource(
                                if (hasNotifications) {
                                    R.string.setup_notifications_allowed
                                } else {
                                    R.string.setup_allow_notifications
                                },
                            ),
                            onClick = { notifyLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                        )
                    }

                    SetupStep.Ready -> SetupHeader(
                        icon = true,
                        title = stringResource(R.string.setup_ready_title),
                        body = stringResource(R.string.setup_ready_body),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (step != SetupStep.Welcome) {
                    OutlinedButton(
                        onClick = { goTo(stepAfter(step, -1)) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(R.string.common_back))
                    }
                }
                Button(
                    onClick = {
                        if (step == SetupStep.Ready) onDone() else goTo(stepAfter(step, 1))
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        stringResource(
                            if (step == SetupStep.Ready) R.string.setup_finish else R.string.common_next,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun SetupHeader(icon: Boolean, title: String, body: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp, bottom = 8.dp),
    ) {
        if (icon) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(56.dp),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun PermissionButton(granted: Boolean, label: String, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (granted) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.size(8.dp))
        }
        Text(label)
    }
}

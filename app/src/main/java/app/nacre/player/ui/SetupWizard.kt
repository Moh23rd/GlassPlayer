package app.nacre.player.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import app.nacre.player.R
import app.nacre.player.i18n.AppLanguage
import app.nacre.player.i18n.AppLocaleStore
import app.nacre.player.library.MediaStoreSource
import app.nacre.player.onboarding.OnboardingStore
import app.nacre.player.onboarding.SetupStep
import app.nacre.player.onboarding.sanitizeSetupStep
import app.nacre.player.onboarding.stepAfter
import app.nacre.player.settings.AppSettings
import app.nacre.player.ui.icons.Lucide as Icons
import dev.supergooey.materialglass.ui.theme.ThemeMode
import dev.supergooey.materialglass.ui.theme.ThemeSettings

/**
 * The first-run setup wizard: Welcome, Language, Look, Music and Ready. It
 * shows on a fresh install after the splash screen, and can be opened again
 * from Settings → About → Open setup wizard.
 *
 * It uses the same full-bleed Nacre backdrop and editorial type scale as the
 * rest of the app, with one inset content column and the action buttons
 * pinned above the navigation bar. No glass and no network.
 *
 * The current page is saved with [OnboardingStore.setWizardStep], so choosing
 * a language (which recreates the activity) resumes on the same page. Finish
 * and Skip both call [onDone]; the caller marks setup done.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SetupWizard(onDone: () -> Unit) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    // Always resume from the saved step: a language change recreates the
    // activity, and the caller resets the step to 0 before reopening the wizard.
    var step by remember {
        mutableStateOf(sanitizeSetupStep(OnboardingStore.wizardStep(context)))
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

    val total = SetupStep.entries.size
    val fraction = (step.position + 1).toFloat() / total.toFloat()

    Box(modifier = Modifier.fillMaxSize()) {
        NacreBackdrop(Modifier.matchParentSize())

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 24.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NacreWordmark(modifier = Modifier.weight(1f))
                TextButton(onClick = onDone) {
                    Text(stringResource(R.string.setup_skip), maxLines = 1)
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.setup_step, step.position + 1, total),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(50))
                    .background(scheme.outlineVariant.copy(alpha = 0.4f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(3.dp)
                        .clip(RoundedCornerShape(50))
                        .background(scheme.primary),
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(top = 28.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                when (step) {
                    SetupStep.Welcome -> SetupHeader(
                        mark = true,
                        title = stringResource(R.string.setup_welcome_title),
                        body = stringResource(R.string.setup_welcome_body),
                    )

                    SetupStep.Language -> {
                        SetupHeader(
                            mark = false,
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
                            mark = false,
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
                                NacreChip(
                                    text = stringResource(label),
                                    selected = mode == option,
                                    onClick = { AppSettings.setThemeMode(context, option) },
                                )
                            }
                        }
                    }

                    SetupStep.Music -> {
                        SetupHeader(
                            mark = false,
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
                        mark = true,
                        title = stringResource(R.string.setup_ready_title),
                        body = stringResource(R.string.setup_ready_body),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (step != SetupStep.Welcome) {
                    OutlinedButton(
                        onClick = { goTo(stepAfter(step, -1)) },
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.common_back),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Button(
                    onClick = {
                        if (step == SetupStep.Ready) onDone() else goTo(stepAfter(step, 1))
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                ) {
                    Text(
                        text = stringResource(
                            if (step == SetupStep.Ready) R.string.setup_finish else R.string.common_next,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun SetupHeader(mark: Boolean, title: String, body: String) {
    val scheme = MaterialTheme.colorScheme
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp),
    ) {
        if (mark) {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF0C1F19))
                    .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(22.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_launcher_foreground),
                    contentDescription = null,
                    modifier = Modifier.size(104.dp),
                )
            }
            Spacer(Modifier.height(4.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.displaySmall,
            color = scheme.onSurface,
            textAlign = TextAlign.Start,
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyLarge,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Start,
        )
    }
}

@Composable
private fun PermissionButton(granted: Boolean, label: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    FilledTonalButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    ) {
        if (granted) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                modifier = Modifier.size(NacreIconSize.medium),
            )
            Spacer(Modifier.size(10.dp))
        } else {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .background(MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.16f), CircleShape),
            )
            Spacer(Modifier.size(10.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Start,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

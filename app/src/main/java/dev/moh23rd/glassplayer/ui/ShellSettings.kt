package dev.moh23rd.glassplayer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.moh23rd.glassplayer.settings.AppSettings
import dev.moh23rd.glassplayer.shell.AppTab
import dev.moh23rd.glassplayer.shell.resolveDefaultTab
import dev.moh23rd.glassplayer.shell.sanitizeTabs

/**
 * The App shell card inside Settings → Appearance: hide, reorder and pick the
 * default bottom tab, and turn the shortcuts sidebar on or off. Uses the
 * plain Material switch, chip and icon button rows of the settings screen.
 */
@Composable
fun AppShellSection() {
    val context = LocalContext.current
    val visibleTabs = sanitizeTabs(AppSettings.visibleTabsState)
    val hiddenTabs = AppTab.entries.filter { it !in visibleTabs }
    val defaultTab = resolveDefaultTab(AppSettings.defaultTabState, visibleTabs)
    val sidebar = AppSettings.sidebarShortcutsState

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Tabs in the bottom bar. Hide a tab to remove it, and move tabs up or down to change their order. At least one tab stays visible.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        visibleTabs.forEachIndexed { index, tab ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(tab.icon(), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(12.dp))
                Text(
                    text = tab.label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = { AppSettings.moveVisibleTab(context, tab, true) },
                    enabled = index > 0,
                ) {
                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move ${tab.label} up")
                }
                IconButton(
                    onClick = { AppSettings.moveVisibleTab(context, tab, false) },
                    enabled = index < visibleTabs.lastIndex,
                ) {
                    Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move ${tab.label} down")
                }
                Switch(
                    checked = true,
                    onCheckedChange = { checked ->
                        if (!checked) AppSettings.setTabVisible(context, tab, false)
                    },
                    enabled = visibleTabs.size > 1,
                )
            }
        }

        hiddenTabs.forEach { tab ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(tab.icon(), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(12.dp))
                Text(
                    text = tab.label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = false,
                    onCheckedChange = { checked ->
                        if (checked) AppSettings.setTabVisible(context, tab, true)
                    },
                )
            }
        }

        Text(
            text = "Default tab (opening the app and pressing Back returns here)",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 8.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            visibleTabs.forEach { tab ->
                FilterChip(
                    selected = tab == defaultTab,
                    onClick = { AppSettings.setDefaultTab(context, tab) },
                    label = { Text(tab.label) },
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Sidebar shortcuts",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Show the shortcuts button in the tab headers.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = sidebar,
                onCheckedChange = { AppSettings.setSidebarShortcuts(context, it) },
            )
        }
    }
}

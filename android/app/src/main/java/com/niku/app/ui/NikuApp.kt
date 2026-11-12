package com.niku.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.niku.app.state.AppTab
import com.niku.app.state.NikuStateHolder
import com.niku.app.ui.theme.NikuIcons
import com.niku.app.ui.theme.NikuTheme

@Composable
fun NikuApp(
    state: NikuStateHolder,
    reducedMotion: Boolean = false
) {
    NikuTheme(
        appearanceMode = state.persisted.appearanceMode,
        reducedMotion = reducedMotion
    ) {
        val unreadCount = state.unreadNotificationCount()

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    AppTab.entries.forEach { tab ->
                        val selected = state.selectedTab == tab
                        val iconVector = when (tab) {
                            AppTab.HOME -> Icons.Filled.Home
                            AppTab.COURSES -> NikuIcons.Book
                            AppTab.PLANNER -> Icons.Filled.DateRange
                            AppTab.UPDATES -> Icons.Filled.Notifications
                            AppTab.SETTINGS -> Icons.Filled.Settings
                        }
                        NavigationBarItem(
                            selected = selected,
                            onClick = { state.selectTab(tab) },
                            icon = {
                                if (tab == AppTab.UPDATES && unreadCount > 0) {
                                    BadgedBox(
                                        badge = {
                                            Badge {
                                                Text(
                                                    text = if (unreadCount > 99) "99+" else unreadCount.toString()
                                                )
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = iconVector,
                                            contentDescription = "${tab.label}, $unreadCount unread"
                                        )
                                    }
                                } else {
                                    Icon(
                                        imageVector = iconVector,
                                        contentDescription = tab.label
                                    )
                                }
                            },
                            label = { Text(tab.label, maxLines = 1) }
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.semantics {
                            contentDescription = state.institution.demoIndicatorLabel
                        }
                    ) {
                        Text(
                            text = state.institution.demoIndicatorLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Text(
                        text = state.selectedTab.label,
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = "${state.institution.shortName} • ${state.institution.demoProfile.name}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

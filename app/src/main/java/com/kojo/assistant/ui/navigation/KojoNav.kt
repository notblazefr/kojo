package com.kojo.assistant.ui.navigation

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class KojoTab(val title: String) { HOME("Orb"), CHAT("AI Chat"), HISTORY("History"), SETTINGS("Settings") }

val LocalKojoNav = staticCompositionLocalOf<(KojoTab) -> Unit> { {} }

@Composable
fun KojoBottomBar(selected: KojoTab) {
    val navigate = LocalKojoNav.current
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceAround) {
            KojoTab.entries.forEach { tab ->
                val active = tab == selected
                TextButton({ if (!active) navigate(tab) }, Modifier.heightIn(min = 48.dp)) {
                    Text(
                        if (active) "● ${tab.title}" else tab.title,
                        fontSize = 14.sp,
                        color = if (active) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

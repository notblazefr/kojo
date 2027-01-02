package com.kojo.assistant

import androidx.compose.runtime.CompositionLocalProvider
import com.kojo.assistant.ui.activity.KojoHistory
import com.kojo.assistant.ui.chat.AiChatScreen
import com.kojo.assistant.ui.navigation.KojoTab
import com.kojo.assistant.ui.navigation.LocalKojoNav
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kojo.assistant.service.KojoOverlayService
import com.kojo.assistant.ui.home.HomeScreen
import com.kojo.assistant.ui.permissions.PermissionsScreen
import com.kojo.assistant.ui.settings.SettingsScreen
import com.kojo.assistant.ui.splash.KojoSplash
import com.kojo.assistant.ui.theme.KojoTheme

class MainActivity : ComponentActivity() {
    private var overlayPermissionGranted by mutableStateOf(false)
    private var currentScreen by mutableStateOf(AppScreen.HOME)
    private var permissionsReturnScreen by mutableStateOf(AppScreen.HOME)
    private var kojoEnabled by mutableStateOf(false)
    private var showSplash by mutableStateOf(false)
    private var historyRefreshToken by mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        refreshOverlayPermission()
        refreshActivationState()
        showSplash = savedInstanceState == null

        setContent {
            KojoTheme {
                BackHandler(enabled = currentScreen != AppScreen.HOME) {
                    currentScreen = if (currentScreen == AppScreen.PERMISSIONS) permissionsReturnScreen else AppScreen.HOME
                }
                CompositionLocalProvider(LocalKojoNav provides { tab ->
                    currentScreen = when (tab) {
                        KojoTab.HOME -> AppScreen.HOME
                        KojoTab.CHAT -> AppScreen.CHAT
                        KojoTab.HISTORY -> AppScreen.HISTORY
                        KojoTab.SETTINGS -> AppScreen.SETTINGS
                    }
                }) {
                when (currentScreen) {
                    AppScreen.HOME -> HomeScreen(
                        overlayPermissionGranted = overlayPermissionGranted,
                        onOpenPermissions = { permissionsReturnScreen = AppScreen.HOME; currentScreen = AppScreen.PERMISSIONS },
                        onOpenSettings = { currentScreen = AppScreen.SETTINGS },
                        onOpenSpeechTest = { startActivity(Intent(this, SpeechEngineTestActivity::class.java)) },
                        onOpenCommands = { startActivity(Intent(this, CommandActivity::class.java)) },
                        kojoEnabled = kojoEnabled,
                        onToggleKojo = ::handleKojoToggle,
                        historyRefreshToken = historyRefreshToken,
                    )
                    AppScreen.PERMISSIONS -> PermissionsScreen(
                        overlayPermissionGranted = overlayPermissionGranted,
                        onBack = { currentScreen = permissionsReturnScreen },
                        onRequestOverlayPermission = ::openOverlayPermissionSettings,
                    )
                    AppScreen.SETTINGS -> SettingsScreen(
                        onBack = { currentScreen = AppScreen.HOME },
                        onOpenPermissions = { permissionsReturnScreen = AppScreen.SETTINGS; currentScreen = AppScreen.PERMISSIONS },
                        kojoEnabled = kojoEnabled,
                        onToggleKojo = ::handleKojoToggle,
                    )
                    AppScreen.HISTORY -> KojoHistory(historyRefreshToken)
                    AppScreen.CHAT -> AiChatScreen(onOpenSettings = { currentScreen = AppScreen.SETTINGS })
                }
                }
                if (showSplash) {
                    KojoSplash(onFinished = { showSplash = false })
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshOverlayPermission()
        refreshActivationState()
        historyRefreshToken++
    }

    private fun refreshActivationState() {
        kojoEnabled = getSharedPreferences(KojoOverlayService.PREFS, MODE_PRIVATE)
            .getBoolean(KojoOverlayService.KEY_ENABLED, false)
    }

    private fun handleKojoToggle(enabled: Boolean) {
        if (enabled && !Settings.canDrawOverlays(this)) {
            permissionsReturnScreen = currentScreen
            currentScreen = AppScreen.PERMISSIONS
            return
        }
        val intent = Intent(this, KojoOverlayService::class.java).apply {
            action = if (enabled) null else KojoOverlayService.ACTION_STOP
        }
        if (enabled) startForegroundService(intent) else startService(intent)
        kojoEnabled = enabled
    }

    private fun refreshOverlayPermission() {
        overlayPermissionGranted = Settings.canDrawOverlays(this)
    }

    private fun openOverlayPermissionSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName"),
        )
        startActivity(intent)
    }
}

private enum class AppScreen {
    HOME,
    PERMISSIONS,
    SETTINGS,
    HISTORY,
    CHAT,
}

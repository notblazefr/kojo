package com.kojo.assistant

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kojo.assistant.service.KojoOverlayService\nimport com.kojo.assistant.ui.home.HomeScreen
import com.kojo.assistant.ui.permissions.PermissionsScreen
import com.kojo.assistant.ui.settings.SettingsScreen
import com.kojo.assistant.ui.theme.KojoTheme

class MainActivity : ComponentActivity() {
    private var overlayPermissionGranted by mutableStateOf(false)
    private var currentScreen by mutableStateOf(AppScreen.HOME)\n    private var kojoEnabled by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        refreshOverlayPermission()\n        refreshActivationState()

        setContent {
            KojoTheme {
                when (currentScreen) {
                    AppScreen.HOME -> HomeScreen(
                        overlayPermissionGranted = overlayPermissionGranted,
                        onOpenPermissions = { currentScreen = AppScreen.PERMISSIONS },
                        onOpenSettings = { currentScreen = AppScreen.SETTINGS },
                        onOpenSpeechTest = { startActivity(Intent(this, SpeechEngineTestActivity::class.java)) },
                        onOpenCommands = { startActivity(Intent(this, CommandActivity::class.java)) },\n                        kojoEnabled = kojoEnabled,\n                        onToggleKojo = ::setKojoEnabled,
                    )
                    AppScreen.PERMISSIONS -> PermissionsScreen(
                        overlayPermissionGranted = overlayPermissionGranted,
                        onBack = { currentScreen = AppScreen.HOME },
                        onRequestOverlayPermission = ::openOverlayPermissionSettings,
                    )
                    AppScreen.SETTINGS -> SettingsScreen(
                        onBack = { currentScreen = AppScreen.HOME },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshOverlayPermission()
    }

    private fun refreshActivationState() {\n        kojoEnabled = getSharedPreferences(KojoOverlayService.PREFS, MODE_PRIVATE)\n            .getBoolean(KojoOverlayService.KEY_ENABLED, false)\n    }\n\n    private fun setKojoEnabled(enabled: Boolean) {\n        if (enabled && !Settings.canDrawOverlays(this)) {\n            currentScreen = AppScreen.PERMISSIONS\n            return\n        }\n        val intent = Intent(this, KojoOverlayService::class.java).apply {\n            action = if (enabled) null else KojoOverlayService.ACTION_STOP\n        }\n        if (enabled) startForegroundService(intent) else startService(intent)\n        kojoEnabled = enabled\n    }\n\n    private fun refreshOverlayPermission() {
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
}

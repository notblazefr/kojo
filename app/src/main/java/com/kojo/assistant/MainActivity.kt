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
import com.kojo.assistant.ui.home.HomeScreen
import com.kojo.assistant.ui.permissions.PermissionsScreen
import com.kojo.assistant.ui.settings.SettingsScreen
import com.kojo.assistant.ui.theme.KojoTheme

class MainActivity : ComponentActivity() {
    private var overlayPermissionGranted by mutableStateOf(false)
    private var currentScreen by mutableStateOf(AppScreen.HOME)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        refreshOverlayPermission()

        setContent {
            KojoTheme {
                when (currentScreen) {
                    AppScreen.HOME -> HomeScreen(
                        overlayPermissionGranted = overlayPermissionGranted,
                        onOpenPermissions = { currentScreen = AppScreen.PERMISSIONS },
                        onOpenSettings = { currentScreen = AppScreen.SETTINGS },
                        onOpenSpeechTest = { startActivity(Intent(this, SpeechEngineTestActivity::class.java)) },
                        onOpenCommands = { startActivity(Intent(this, CommandActivity::class.java)) },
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
}

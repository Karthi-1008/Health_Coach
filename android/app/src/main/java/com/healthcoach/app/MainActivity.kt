package com.healthcoach.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.healthcoach.app.ui.AppViewModel
import com.healthcoach.app.ui.Stage
import com.healthcoach.app.ui.screens.ChatScreen
import com.healthcoach.app.ui.screens.HomeScreen
import com.healthcoach.app.ui.screens.OnboardingScreen
import com.healthcoach.app.ui.screens.ProviderScreen
import com.healthcoach.app.ui.screens.SettingsScreen
import com.healthcoach.app.ui.theme.HealthTheme

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { HealthTheme { Root(vm) } }
    }

    override fun onResume() {
        super.onResume()
        vm.onResume()
    }
}

@Composable
private fun Root(vm: AppViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()

    BackHandler(enabled = ui.showChat) { vm.closeChat() }
    BackHandler(enabled = ui.showSettings && !ui.showChat) { vm.closeSettings() }
    BackHandler(enabled = ui.stage == Stage.Provider && ui.canCancelProvider) { vm.cancelProvider() }
    BackHandler(enabled = ui.stage == Stage.Onboarding && ui.editingProfile) { vm.cancelEditProfile() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when (ui.stage) {
            Stage.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }

            Stage.Onboarding -> OnboardingScreen(
                initial = if (ui.editingProfile) ui.profile else null,
                saving = ui.savingProfile,
                error = ui.error,
                onSave = vm::saveProfile,
                onCancel = if (ui.editingProfile) vm::cancelEditProfile else null,
            )

            Stage.Provider -> ProviderScreen(
                providers = ui.providers,
                connecting = ui.connecting,
                error = ui.error,
                canCancel = ui.canCancelProvider,
                onConnect = vm::connect,
                onCancel = vm::cancelProvider,
            )

            Stage.Home -> Box(Modifier.fillMaxSize()) {
                HomeScreen(ui, vm)
                AnimatedVisibility(
                    visible = ui.showSettings,
                    enter = slideInVertically { it / 4 } + fadeIn(),
                    exit = slideOutVertically { it / 4 } + fadeOut(),
                ) { SettingsScreen(ui, vm) }
                AnimatedVisibility(
                    visible = ui.showChat,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut(),
                ) { ChatScreen(ui, vm) }
            }
        }
    }
}

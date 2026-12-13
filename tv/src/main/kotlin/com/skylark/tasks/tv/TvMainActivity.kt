package com.skylark.tasks.tv

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.skylark.tasks.core.data.repository.AuthRepository
import com.skylark.tasks.core.designsystem.component.LoadingStateView
import com.skylark.tasks.core.designsystem.theme.SkylarkTheme
import com.skylark.tasks.tv.ui.dashboard.TvDashboardScreen
import com.skylark.tasks.tv.ui.pairing.TvPairingScreen
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class TvMainActivity : ComponentActivity() {
    @Inject
    lateinit var authRepository: AuthRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Kiosk behavior: keep TV screen awake continuously
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            SkylarkTheme(darkTheme = true) {
                var checking by remember { mutableStateOf(true) }
                var isPaired by remember { mutableStateOf(false) }

                LaunchedEffect(Unit) {
                    isPaired = authRepository.currentProfileOrNull() != null
                    checking = false
                }

                when {
                    checking -> LoadingStateView("Starting Skylark Tasks TV...")
                    !isPaired -> TvPairingScreen(onPaired = { isPaired = true })
                    else -> TvDashboardScreen()
                }
            }
        }
    }
}

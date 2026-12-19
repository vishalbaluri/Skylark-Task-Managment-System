package com.skylark.tasks.tv.ui.pairing

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.skylark.tasks.core.data.repository.AuthRepository
import com.skylark.tasks.core.data.repository.TvRepository
import com.skylark.tasks.core.designsystem.theme.SkylarkColors
import com.skylark.tasks.core.designsystem.theme.SkylarkSpacing
import com.skylark.tasks.tv.data.TvSessionStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TvPairingUiState(
    val pairingCode: String = "------",
    val statusMessage: String = "Requesting pairing code...",
    val isExpired: Boolean = false,
    val isPaired: Boolean = false,
)

@HiltViewModel
class TvPairingViewModel @Inject constructor(
    private val tvRepository: TvRepository,
    private val authRepository: AuthRepository,
    private val tvSessionStore: TvSessionStore,
) : ViewModel() {
    private val _uiState = MutableStateFlow(TvPairingUiState())
    val uiState: StateFlow<TvPairingUiState> = _uiState.asStateFlow()

    fun startPairing() {
        viewModelScope.launch {
            _uiState.update { it.copy(isExpired = false, statusMessage = "Requesting pairing code...") }
            val deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".take(50)
            tvRepository.requestPairingCode(deviceName)
                .onSuccess { res ->
                    _uiState.update {
                        it.copy(
                            pairingCode = res.code,
                            statusMessage = "Enter this code in Skylark Tasks → Settings → Pair TV",
                        )
                    }
                    pollApproval(res.code)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isExpired = true, statusMessage = err.message ?: "Unable to connect. Check Wi-Fi.")
                    }
                }
        }
    }

    private suspend fun pollApproval(code: String) {
        repeat(200) { // ~10 minutes @ 3s interval
            delay(3000)
            val check = tvRepository.checkPairingStatus(code).getOrNull() ?: return@repeat
            when (check.status) {
                "APPROVED" -> {
                    val email = check.email
                    val pass = check.password
                    if (!email.isNullOrBlank() && !pass.isNullOrBlank()) {
                        authRepository.signIn(email, pass)
                            .onSuccess {
                                tvSessionStore.saveCredentials(email, pass)
                                _uiState.update { it.copy(isPaired = true, statusMessage = "Paired!") }
                                return
                            }
                            .onFailure { err ->
                                _uiState.update {
                                    it.copy(isExpired = true, statusMessage = err.message ?: "Sign-in failed")
                                }
                                return
                            }
                    }
                }
                "EXPIRED" -> {
                    _uiState.update { it.copy(isExpired = true, statusMessage = "Code expired. Press Retry to generate a new code.") }
                    return
                }
            }
        }
        _uiState.update { it.copy(isExpired = true, statusMessage = "Code expired.") }
    }
}

@Composable
fun TvPairingScreen(
    onPaired: () -> Unit,
    viewModel: TvPairingViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.startPairing() }
    LaunchedEffect(state.isPaired) {
        if (state.isPaired) onPaired()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SkylarkColors.DarkBackground)
            .padding(horizontal = SkylarkSpacing.tvOverscanH, vertical = SkylarkSpacing.tvOverscanV),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(SkylarkSpacing.lg),
        ) {
            Text(
                text = "SKYLARK TASKS TV",
                color = SkylarkColors.TealSecondaryDark,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 3.sp,
            )
            Text(
                text = "Pair This Display",
                color = Color.White,
                fontSize = 36.sp,
                fontWeight = FontWeight.Bold,
            )
            Surface(
                color = SkylarkColors.DarkSurface,
                shape = MaterialTheme.shapes.large,
            ) {
                Text(
                    text = state.pairingCode.chunked(3).joinToString("  "),
                    color = Color.White,
                    fontSize = 68.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 8.sp,
                    modifier = Modifier.padding(horizontal = 48.dp, vertical = 24.dp),
                )
            }
            Text(
                text = state.statusMessage,
                color = Color(0xFF94A3B8),
                fontSize = 20.sp,
            )
            if (state.isExpired) {
                Spacer(modifier = Modifier.height(8.dp))
                Button(onClick = viewModel::startPairing) {
                    Text("Generate New Code", fontSize = 18.sp)
                }
            }
        }
    }
}

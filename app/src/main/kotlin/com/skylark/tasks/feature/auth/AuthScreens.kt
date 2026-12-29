package com.skylark.tasks.feature.auth

import android.util.Patterns
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.skylark.tasks.core.common.text.TaskTextFormatter
import com.skylark.tasks.core.data.repository.AuthRepository
import com.skylark.tasks.core.designsystem.theme.SkylarkSpacing
import com.skylark.tasks.core.model.UserProfile
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class AuthMode {
    LOGIN,
    SIGN_UP,
}

data class LoginUiState(
    val mode: AuthMode = AuthMode.LOGIN,
    val displayName: String = "",
    val department: String = "",
    val designation: String = "",
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val isPasswordVisible: Boolean = false,
    val isConfirmPasswordVisible: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null,
    val resetEmailSent: Boolean = false,
    val savedCredentials: List<SavedCredential> = emptyList(),
    val pendingSaveProfile: UserProfile? = null,
    val pendingSaveEmail: String = "",
    val pendingSavePassword: String = "",
)

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val savedCredentialsStore: SavedCredentialsStore,
) : ViewModel() {
    private val _uiState = MutableStateFlow(LoginUiState(savedCredentials = savedCredentialsStore.loadAll()))
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    fun selectSavedCredential(cred: SavedCredential) {
        _uiState.update {
            it.copy(
                email = cred.email,
                password = cred.password,
                errorMessage = null,
                successMessage = null,
            )
        }
    }

    fun removeSavedCredential(email: String) {
        savedCredentialsStore.remove(email)
        _uiState.update { it.copy(savedCredentials = savedCredentialsStore.loadAll()) }
    }

    fun confirmSaveCredentials(save: Boolean, onProceed: (UserProfile) -> Unit) {
        val state = _uiState.value
        val profile = state.pendingSaveProfile ?: return
        if (save) {
            savedCredentialsStore.save(
                email = state.pendingSaveEmail,
                displayName = profile.displayName,
                password = state.pendingSavePassword,
            )
        }
        _uiState.update {
            it.copy(
                savedCredentials = savedCredentialsStore.loadAll(),
                pendingSaveProfile = null,
                pendingSaveEmail = "",
                pendingSavePassword = "",
            )
        }
        onProceed(profile)
    }

    fun switchMode(mode: AuthMode) {
        _uiState.update {
            it.copy(
                mode = mode,
                password = "",
                confirmPassword = "",
                errorMessage = null,
                successMessage = null,
                resetEmailSent = false,
            )
        }
    }

    fun onDisplayNameChange(value: String) {
        val upper = TaskTextFormatter.formatTitle(value)
        if (upper.length <= 60) {
            _uiState.update { it.copy(displayName = upper, errorMessage = null) }
        }
    }

    fun onDepartmentChange(value: String) {
        _uiState.update { it.copy(department = value, errorMessage = null) }
    }

    fun onDesignationChange(value: String) {
        _uiState.update { it.copy(designation = value, errorMessage = null) }
    }

    fun onEmailChange(value: String) {
        _uiState.update {
            it.copy(
                email = value,
                errorMessage = null,
                successMessage = null,
                resetEmailSent = false,
            )
        }
    }

    fun onPasswordChange(value: String) = _uiState.update { it.copy(password = value, errorMessage = null) }
    fun onConfirmPasswordChange(value: String) = _uiState.update { it.copy(confirmPassword = value, errorMessage = null) }
    fun togglePasswordVisibility() = _uiState.update { it.copy(isPasswordVisible = !it.isPasswordVisible) }
    fun toggleConfirmPasswordVisibility() = _uiState.update { it.copy(isConfirmPasswordVisible = !it.isConfirmPasswordVisible) }

    fun signIn(onSuccess: (UserProfile) -> Unit) {
        val state = _uiState.value
        if (state.email.isBlank() || state.password.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Enter both email and password.") }
            return
        }
        viewModelScope.launch {
            val enteredEmail = state.email.trim().lowercase()
            val enteredPassword = state.password
            _uiState.update { it.copy(isLoading = true, errorMessage = null, successMessage = null) }
            authRepository.signIn(enteredEmail, enteredPassword)
                .onSuccess { profile ->
                    if (savedCredentialsStore.isAlreadySaved(enteredEmail, enteredPassword)) {
                        _uiState.update { it.copy(isLoading = false) }
                        onSuccess(profile)
                    } else {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                pendingSaveProfile = profile,
                                pendingSaveEmail = enteredEmail,
                                pendingSavePassword = enteredPassword,
                            )
                        }
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = err.message ?: "Sign-in failed.") }
                }
        }
    }

    fun signUp() {
        val state = _uiState.value
        val name = TaskTextFormatter.formatTitle(state.displayName.trim())
        val email = state.email.trim().lowercase()
        val password = state.password
        val confirm = state.confirmPassword

        when {
            name.isEmpty() -> {
                _uiState.update { it.copy(errorMessage = "Full name is required.") }
                return
            }
            email.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(email).matches() -> {
                _uiState.update { it.copy(errorMessage = "Enter a valid email address.") }
                return
            }
            password.length < 6 -> {
                _uiState.update { it.copy(errorMessage = "Password must be at least 6 characters.") }
                return
            }
            password != confirm -> {
                _uiState.update { it.copy(errorMessage = "Passwords do not match.") }
                return
            }
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, successMessage = null) }
            authRepository.signUpEmployee(
                displayName = name,
                email = email,
                password = password,
                department = state.department.ifBlank { null },
                designation = state.designation.ifBlank { null },
            ).onSuccess {
                _uiState.update {
                    it.copy(
                        mode = AuthMode.LOGIN,
                        email = email,
                        password = "",
                        confirmPassword = "",
                        isLoading = false,
                        errorMessage = null,
                        successMessage = "Account created! Please sign in with your new credentials.",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "Sign-up failed. Please try again.",
                    )
                }
            }
        }
    }

    fun sendPasswordReset() {
        val email = _uiState.value.email
        if (email.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Enter your email first to receive a reset link.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            authRepository.sendPasswordReset(email)
                .onSuccess { _uiState.update { it.copy(isLoading = false, resetEmailSent = true) } }
                .onFailure { err -> _uiState.update { it.copy(isLoading = false, errorMessage = err.message) } }
        }
    }
}

@Composable
fun LoginScreen(
    onSignedIn: (UserProfile) -> Unit,
    viewModel: AuthViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(SkylarkSpacing.xl),
        contentAlignment = Alignment.Center,
    ) {
        Card(
            modifier = Modifier
                .widthIn(max = 440.dp)
                .fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        ) {
            Column(
                modifier = Modifier.padding(SkylarkSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(SkylarkSpacing.md),
            ) {
                Text(
                    text = "Skylark Tasks",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "Skylark Embedded Systems • Internal Workspace",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                // Login / Sign Up mode selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.sm),
                ) {
                    if (state.mode == AuthMode.LOGIN) {
                        Button(
                            onClick = { viewModel.switchMode(AuthMode.LOGIN) },
                            enabled = !state.isLoading,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Login")
                        }
                        OutlinedButton(
                            onClick = { viewModel.switchMode(AuthMode.SIGN_UP) },
                            enabled = !state.isLoading,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Sign Up")
                        }
                    } else {
                        OutlinedButton(
                            onClick = { viewModel.switchMode(AuthMode.LOGIN) },
                            enabled = !state.isLoading,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Login")
                        }
                        Button(
                            onClick = { viewModel.switchMode(AuthMode.SIGN_UP) },
                            enabled = !state.isLoading,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Sign Up")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(SkylarkSpacing.xs))

                if (state.mode == AuthMode.LOGIN && state.savedCredentials.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(SkylarkSpacing.xs)) {
                        Text(
                            text = "Saved accounts",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        state.savedCredentials.forEach { cred ->
                            Surface(
                                onClick = { viewModel.selectSavedCredential(cred) },
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = SkylarkSpacing.md, end = SkylarkSpacing.xs, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.sm),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Person,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = cred.displayName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = cred.email,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(
                                        onClick = { viewModel.removeSavedCredential(cred.email) },
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Remove saved account ${cred.email}",
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(SkylarkSpacing.xs))
                }

                if (state.mode == AuthMode.SIGN_UP) {
                    OutlinedTextField(
                        value = state.displayName,
                        onValueChange = viewModel::onDisplayNameChange,
                        label = { Text("Full name") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = state.department,
                        onValueChange = viewModel::onDepartmentChange,
                        label = { Text("Department (optional)") },
                        placeholder = { Text("Railways / Healthcare / Banking / Firmware") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = state.designation,
                        onValueChange = viewModel::onDesignationChange,
                        label = { Text("Designation (optional)") },
                        placeholder = { Text("Embedded Engineer / QA Lead / Manager") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                OutlinedTextField(
                    value = state.email,
                    onValueChange = viewModel::onEmailChange,
                    label = { Text("Work email") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = state.password,
                    onValueChange = viewModel::onPasswordChange,
                    label = { Text(if (state.mode == AuthMode.SIGN_UP) "Password (min 6 chars)" else "Password") },
                    singleLine = true,
                    visualTransformation = if (state.isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = viewModel::togglePasswordVisibility) {
                            Icon(
                                imageVector = if (state.isPasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Toggle password visibility",
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                if (state.mode == AuthMode.SIGN_UP) {
                    OutlinedTextField(
                        value = state.confirmPassword,
                        onValueChange = viewModel::onConfirmPasswordChange,
                        label = { Text("Confirm password") },
                        singleLine = true,
                        visualTransformation = if (state.isConfirmPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = viewModel::toggleConfirmPasswordVisibility) {
                                Icon(
                                    imageVector = if (state.isConfirmPasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = "Toggle confirm password visibility",
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                state.errorMessage?.let { msg ->
                    Text(
                        text = msg,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                state.successMessage?.let { msg ->
                    Text(
                        text = msg,
                        color = MaterialTheme.colorScheme.secondary,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                }
                if (state.resetEmailSent) {
                    Text(
                        text = "Password reset link sent to your email.",
                        color = MaterialTheme.colorScheme.secondary,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }

                Button(
                    onClick = {
                        if (state.mode == AuthMode.LOGIN) {
                            viewModel.signIn(onSignedIn)
                        } else {
                            viewModel.signUp()
                        }
                    },
                    enabled = !state.isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                ) {
                    if (state.isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Text(
                            text = if (state.mode == AuthMode.LOGIN) "Sign In" else "Create Account",
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                if (state.mode == AuthMode.LOGIN) {
                    TextButton(
                        onClick = viewModel::sendPasswordReset,
                        enabled = !state.isLoading,
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Text("Forgot password?")
                    }
                } else {
                    TextButton(
                        onClick = { viewModel.switchMode(AuthMode.LOGIN) },
                        enabled = !state.isLoading,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) {
                        Text("Already have an account? Login")
                    }
                }
            }
        }
    }

    if (state.pendingSaveProfile != null) {
        AlertDialog(
            onDismissRequest = { viewModel.confirmSaveCredentials(save = false, onProceed = onSignedIn) },
            title = { Text("Save Login Credentials?") },
            text = {
                Text("Do you want to save your login credentials for ${state.pendingSaveEmail} on this device for quicker login next time?")
            },
            confirmButton = {
                Button(onClick = { viewModel.confirmSaveCredentials(save = true, onProceed = onSignedIn) }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.confirmSaveCredentials(save = false, onProceed = onSignedIn) }) {
                    Text("Not Now")
                }
            },
        )
    }
}

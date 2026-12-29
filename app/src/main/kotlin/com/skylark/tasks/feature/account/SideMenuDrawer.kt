package com.skylark.tasks.feature.account

import android.util.Patterns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skylark.tasks.BuildConfig
import com.skylark.tasks.core.common.text.TaskTextFormatter
import com.skylark.tasks.core.data.repository.AuthRepository
import com.skylark.tasks.core.data.repository.TvRepository
import com.skylark.tasks.core.designsystem.theme.SkylarkColors
import com.skylark.tasks.core.designsystem.theme.SkylarkSpacing
import com.skylark.tasks.core.designsystem.theme.parseHexColor
import com.skylark.tasks.core.model.UserProfile
import com.skylark.tasks.core.model.UserRole
import kotlinx.coroutines.launch

@Composable
fun SkylarkDrawerContent(
    user: UserProfile,
    avatarVersion: Int,
    navItems: List<Pair<String, ImageVector>>,
    selectedTab: Int,
    isDarkTheme: Boolean,
    overdueRemindersEnabled: Boolean,
    tvOnlineCount: Int,
    tvOfflineCount: Int,
    onSelectTab: (Int) -> Unit,
    onToggleTheme: () -> Unit,
    onToggleReminders: (Boolean) -> Unit,
    onCloseDrawer: () -> Unit,
    onEditProfile: () -> Unit,
    onChangePassword: () -> Unit,
    onChangeEmail: () -> Unit,
    onExportExcel: () -> Unit,
    onPairTvClick: () -> Unit,
    onSyncNow: () -> Unit,
    onSignOutClick: () -> Unit,
) {
    val isAdmin = user.role == UserRole.ADMIN

    ModalDrawerSheet(
        modifier = Modifier.width(300.dp),
        drawerContainerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(vertical = SkylarkSpacing.md),
        ) {
            // Drawer Header (matches reference: Title + Theme Toggle + Close)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SkylarkSpacing.lg, vertical = SkylarkSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (isAdmin) "SKYLARK ADMIN" else "SKYLARK TASKS",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onToggleTheme) {
                    Icon(
                        imageVector = if (isDarkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                        contentDescription = if (isDarkTheme) "Switch to light mode" else "Switch to dark mode",
                    )
                }
                IconButton(onClick = onCloseDrawer) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close menu",
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = SkylarkSpacing.sm))

            // Primary Navigation Section
            Column(
                modifier = Modifier.padding(horizontal = SkylarkSpacing.md),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                navItems.forEachIndexed { idx, (label, icon) ->
                    val selected = selectedTab == idx
                    Surface(
                        onClick = {
                            onSelectTab(idx)
                            onCloseDrawer()
                        },
                        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = SkylarkSpacing.md, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.md),
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = label.uppercase(),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.6.sp,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = SkylarkSpacing.md))

            // User Profile Card (matches reference: Avatar + Name + Email + Role)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onEditProfile)
                    .padding(horizontal = SkylarkSpacing.lg, vertical = SkylarkSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.md),
            ) {
                ProfileAvatar(
                    user = user,
                    avatarVersion = avatarVersion,
                    size = 48.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = TaskTextFormatter.formatTitle(user.displayName),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = user.email,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val roleLabel = if (isAdmin) "ADMIN" else "EMPLOYEE"
                    val desigText = user.designation?.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
                    val deptSuffix = user.department?.takeIf { it.isNotBlank() }?.let { " • ${it.uppercase()}" }.orEmpty()
                    Text(
                        text = "$roleLabel$desigText$deptSuffix",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = SkylarkSpacing.md))

            // Account & Workspace Actions
            Column(
                modifier = Modifier.padding(horizontal = SkylarkSpacing.md),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                DrawerActionItem(
                    icon = Icons.Default.Edit,
                    label = "EDIT PROFILE & PHOTO",
                    onClick = onEditProfile,
                )
                DrawerActionItem(
                    icon = Icons.Default.Lock,
                    label = "CHANGE PASSWORD",
                    onClick = onChangePassword,
                )
                DrawerActionItem(
                    icon = Icons.Default.AlternateEmail,
                    label = "CHANGE EMAIL",
                    onClick = onChangeEmail,
                )
                if (isAdmin) {
                    DrawerActionItem(
                        icon = Icons.Default.Download,
                        label = "DOWNLOAD EXCEL (.XLSX)",
                        onClick = {
                            onExportExcel()
                            onCloseDrawer()
                        },
                    )
                }
                DrawerActionItem(
                    icon = Icons.Default.Tv,
                    label = "PAIR TV DISPLAY",
                    onClick = onPairTvClick,
                )
                DrawerActionItem(
                    icon = Icons.Default.Sync,
                    label = "SYNC NOW",
                    onClick = {
                        onSyncNow()
                        onCloseDrawer()
                    },
                )
                // Overdue Reminders Preference Toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onToggleReminders(!overdueRemindersEnabled) }
                        .padding(horizontal = SkylarkSpacing.md, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.md),
                ) {
                    Icon(
                        imageVector = Icons.Default.Notifications,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "OVERDUE REMINDERS",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.5.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = overdueRemindersEnabled,
                        onCheckedChange = onToggleReminders,
                    )
                }
                if (isAdmin && (tvOnlineCount + tvOfflineCount) > 0) {
                    Surface(
                        onClick = {
                            onSelectTab(2)
                            onCloseDrawer()
                        },
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = SkylarkSpacing.md, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.sm),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tv,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "TV DISPLAYS",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                            )
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(SkylarkColors.StatusDone),
                            )
                            Text(
                                text = "$tvOnlineCount",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.error),
                            )
                            Text(
                                text = "$tvOfflineCount",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
                DrawerActionItem(
                    icon = Icons.AutoMirrored.Filled.Logout,
                    label = "LOG OUT",
                    tint = MaterialTheme.colorScheme.error,
                    onClick = onSignOutClick,
                )
            }

            Spacer(modifier = Modifier.weight(1f, fill = true))
            Spacer(modifier = Modifier.height(SkylarkSpacing.lg))

            Text(
                text = "Skylark Embedded Systems • v${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = SkylarkSpacing.lg),
            )
        }
    }
}

@Composable
private fun DrawerActionItem(
    icon: ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = SkylarkSpacing.md, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.md),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.5.sp,
            color = tint,
        )
    }
}

private val AVATAR_COLORS = listOf(
    "#0E7490",
    "#2563EB",
    "#7C3AED",
    "#16A34A",
    "#EA580C",
    "#DC2626",
)

@Composable
fun EditProfileDialog(
    user: UserProfile,
    avatarVersion: Int,
    authRepository: AuthRepository,
    onAvatarChanged: () -> Unit,
    onProfileUpdated: (UserProfile) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var displayName by remember { mutableStateOf(TaskTextFormatter.formatTitle(user.displayName)) }
    var department by remember { mutableStateOf(user.department.orEmpty()) }
    var designation by remember { mutableStateOf(user.designation.orEmpty()) }
    var selectedColor by remember { mutableStateOf(user.avatarColorHex) }
    var hasLocalPhoto by remember(user.id, avatarVersion) {
        mutableStateOf(ProfileAvatarStore.hasAvatar(context, user.id, user.avatarUrl))
    }
    var isSaving by remember { mutableStateOf(false) }
    var isUploadingPhoto by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            val bytes = ProfileAvatarStore.encodeAndCacheFromUri(context, user.id, uri)
            if (bytes != null) {
                hasLocalPhoto = true
                onAvatarChanged()
                isUploadingPhoto = true
                errorMsg = null
                scope.launch {
                    authRepository.uploadAvatar(user.id, bytes)
                        .onSuccess { updated ->
                            isUploadingPhoto = false
                            onProfileUpdated(updated)
                        }
                        .onFailure { err ->
                            isUploadingPhoto = false
                            errorMsg = "Saved locally; cloud sync failed: ${err.message}"
                        }
                }
            } else {
                errorMsg = "Could not load selected image."
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text("Edit Profile & Photo") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SkylarkSpacing.md),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.md),
                ) {
                    ProfileAvatar(
                        user = user.copy(displayName = displayName.ifBlank { user.displayName }, avatarColorHex = selectedColor),
                        avatarVersion = avatarVersion,
                        size = 64.dp,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                        ) {
                            Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (hasLocalPhoto) "Change Photo" else "Upload Photo")
                        }
                        if (hasLocalPhoto) {
                            TextButton(
                                enabled = !isUploadingPhoto,
                                onClick = {
                                    ProfileAvatarStore.remove(context, user.id)
                                    hasLocalPhoto = false
                                    onAvatarChanged()
                                    scope.launch {
                                        authRepository.removeAvatar(user.id)
                                            .onSuccess { onProfileUpdated(it) }
                                    }
                                },
                            ) {
                                Text("Use Initials Instead", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = displayName,
                    onValueChange = {
                        val upper = TaskTextFormatter.formatTitle(it)
                        if (upper.length <= 60) displayName = upper
                        errorMsg = null
                    },
                    label = { Text("Display name") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = department,
                    onValueChange = { department = it },
                    label = { Text("Department (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = designation,
                    onValueChange = { designation = it },
                    label = { Text("Designation (optional)") },
                    placeholder = { Text("e.g. Embedded Engineer") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text("Initials badge color", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.sm)) {
                    AVATAR_COLORS.forEach { hex ->
                        val isSelected = selectedColor.equals(hex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(parseHexColor(hex))
                                .then(
                                    if (isSelected) {
                                        Modifier.border(2.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable { selectedColor = hex },
                        )
                    }
                }

                errorMsg?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSaving,
                onClick = {
                    val trimmedName = TaskTextFormatter.formatTitle(displayName.trim())
                    if (trimmedName.isEmpty()) {
                        errorMsg = "Display name cannot be empty."
                        return@Button
                    }
                    isSaving = true
                    errorMsg = null
                    scope.launch {
                        authRepository.updateProfileDetails(
                            userId = user.id,
                            displayName = trimmedName,
                            department = department.ifBlank { null },
                            designation = designation.ifBlank { null },
                            avatarColorHex = selectedColor,
                        ).onSuccess { updated ->
                            isSaving = false
                            onProfileUpdated(updated)
                            onDismiss()
                        }.onFailure { err ->
                            isSaving = false
                            errorMsg = err.message ?: "Failed to update profile."
                        }
                    }
                },
            ) {
                if (isSaving) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text("Save")
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !isSaving, onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
fun ChangePasswordDialog(
    authRepository: AuthRepository,
    onSuccess: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text("Change Password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(SkylarkSpacing.sm)) {
                OutlinedTextField(
                    value = newPassword,
                    onValueChange = { newPassword = it; errorMsg = null },
                    label = { Text("New password (min 6 chars)") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Toggle password visibility",
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it; errorMsg = null },
                    label = { Text("Confirm new password") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                errorMsg?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSaving,
                onClick = {
                    when {
                        newPassword.length < 6 -> {
                            errorMsg = "Password must be at least 6 characters."
                            return@Button
                        }
                        newPassword != confirmPassword -> {
                            errorMsg = "Passwords do not match."
                            return@Button
                        }
                    }
                    isSaving = true
                    scope.launch {
                        authRepository.updatePassword(newPassword)
                            .onSuccess {
                                isSaving = false
                                onSuccess("Password updated successfully.")
                                onDismiss()
                            }
                            .onFailure { err ->
                                isSaving = false
                                errorMsg = err.message ?: "Failed to update password."
                            }
                    }
                },
            ) {
                if (isSaving) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text("Update")
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !isSaving, onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
fun ChangeEmailDialog(
    user: UserProfile,
    authRepository: AuthRepository,
    onEmailUpdated: (UserProfile) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var newEmail by remember { mutableStateOf(user.email) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text("Change Email") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(SkylarkSpacing.sm)) {
                Text(
                    text = "Update the work email used to sign in to your account.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = newEmail,
                    onValueChange = { newEmail = it; errorMsg = null },
                    label = { Text("New work email") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                errorMsg?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSaving,
                onClick = {
                    val trimmed = newEmail.trim().lowercase()
                    if (!Patterns.EMAIL_ADDRESS.matcher(trimmed).matches()) {
                        errorMsg = "Enter a valid email address."
                        return@Button
                    }
                    if (trimmed == user.email.lowercase()) {
                        errorMsg = "Enter a different email address."
                        return@Button
                    }
                    isSaving = true
                    scope.launch {
                        authRepository.updateEmail(trimmed, user.id)
                            .onSuccess { updated ->
                                isSaving = false
                                onEmailUpdated(updated)
                                onDismiss()
                            }
                            .onFailure { err ->
                                isSaving = false
                                errorMsg = err.message ?: "Failed to update email."
                            }
                    }
                },
            ) {
                if (isSaving) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text("Update")
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !isSaving, onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
fun PairTvDialog(
    tvRepository: TvRepository,
    onPaired: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var isPairing by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isPairing) onDismiss() },
        title = { Text("Pair Skylark Tasks TV") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(SkylarkSpacing.sm)) {
                Text(
                    "Enter the 6-digit pairing code shown on your Android TV screen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = { input ->
                        code = input.filter { it.isDigit() }.take(6)
                        errorMsg = null
                    },
                    label = { Text("6-digit code") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        errorMsg = null
                    },
                    label = { Text("Display name (e.g. Lab Wall TV)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("Location (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                errorMsg?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isPairing,
                onClick = {
                    if (code.length != 6) {
                        errorMsg = "Enter a valid 6-digit code."
                        return@Button
                    }
                    if (name.isBlank()) {
                        errorMsg = "Enter a display name."
                        return@Button
                    }
                    isPairing = true
                    errorMsg = null
                    scope.launch {
                        tvRepository.approvePairing(code, name, location)
                            .onSuccess {
                                isPairing = false
                                onPaired()
                                onDismiss()
                            }
                            .onFailure { err ->
                                isPairing = false
                                errorMsg = err.message ?: "Pairing failed."
                            }
                    }
                },
            ) {
                if (isPairing) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text("Approve & Pair TV")
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !isPairing, onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

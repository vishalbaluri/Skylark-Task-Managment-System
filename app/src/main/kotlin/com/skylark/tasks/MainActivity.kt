package com.skylark.tasks

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.skylark.tasks.core.common.time.OrgClock
import com.skylark.tasks.core.data.repository.AuthRepository
import com.skylark.tasks.core.data.repository.TvRepository
import com.skylark.tasks.core.designsystem.component.LoadingStateView
import com.skylark.tasks.core.designsystem.theme.SkylarkSpacing
import com.skylark.tasks.core.designsystem.theme.SkylarkTheme
import com.skylark.tasks.core.model.Task
import com.skylark.tasks.core.model.TvDevice
import com.skylark.tasks.core.model.UserProfile
import com.skylark.tasks.core.model.UserRole
import com.skylark.tasks.feature.account.ChangeEmailDialog
import com.skylark.tasks.feature.account.ChangePasswordDialog
import com.skylark.tasks.feature.account.EditProfileDialog
import com.skylark.tasks.feature.account.PairTvDialog
import com.skylark.tasks.feature.account.ProfileAvatar
import com.skylark.tasks.feature.account.SkylarkDrawerContent
import com.skylark.tasks.feature.admin.AdminDashboardScreen
import com.skylark.tasks.feature.admin.AdminSettingsScreen
import com.skylark.tasks.feature.admin.AdminViewModel
import com.skylark.tasks.feature.admin.EmployeesScreen
import com.skylark.tasks.feature.admin.XlsxExporter
import com.skylark.tasks.feature.auth.LoginScreen
import com.skylark.tasks.feature.notifications.OverdueReminderWorker
import com.skylark.tasks.feature.shared.TaskEditorSheet
import com.skylark.tasks.feature.user.UserTasksScreen
import com.skylark.tasks.feature.user.UserTasksViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import javax.inject.Inject
import kotlin.time.Duration.Companion.minutes

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var authRepository: AuthRepository

    @Inject
    lateinit var tvRepository: TvRepository

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefs = getSharedPreferences("skylark_prefs", Context.MODE_PRIVATE)
        if (prefs.getBoolean("overdue_reminders_enabled", false)) {
            // Re-align existing schedules to 9:30 AM IST.
            OverdueReminderWorker.schedule(this)
        }
        setContent {
            var isDarkTheme by remember {
                mutableStateOf(prefs.getBoolean("dark_theme", false))
            }

            var overdueRemindersEnabled by remember {
                mutableStateOf(prefs.getBoolean("overdue_reminders_enabled", false))
            }

            SideEffect {
                val style = if (isDarkTheme) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    )
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            val sizeClass = calculateWindowSizeClass(this)
            val useNavRail = sizeClass.widthSizeClass != WindowWidthSizeClass.Compact
            SkylarkTheme(darkTheme = isDarkTheme) {
                SkylarkRootApp(
                    authRepository = authRepository,
                    tvRepository = tvRepository,
                    useNavRail = useNavRail,
                    isDarkTheme = isDarkTheme,
                    overdueRemindersEnabled = overdueRemindersEnabled,
                    onToggleTheme = {
                        val next = !isDarkTheme
                        isDarkTheme = next
                        prefs.edit().putBoolean("dark_theme", next).apply()
                    },
                    onSetOverdueReminders = { enabled ->
                        overdueRemindersEnabled = enabled
                        prefs.edit().putBoolean("overdue_reminders_enabled", enabled).apply()
                        if (enabled) {
                            OverdueReminderWorker.schedule(this@MainActivity)
                        } else {
                            OverdueReminderWorker.cancel(this@MainActivity)
                        }
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SkylarkRootApp(
    authRepository: AuthRepository,
    tvRepository: TvRepository,
    useNavRail: Boolean,
    isDarkTheme: Boolean,
    overdueRemindersEnabled: Boolean,
    onToggleTheme: () -> Unit,
    onSetOverdueReminders: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checkingSession by remember { mutableStateOf(true) }
    var currentUser by remember { mutableStateOf<UserProfile?>(null) }

    LaunchedEffect(Unit) {
        currentUser = authRepository.currentProfileOrNull()
        checkingSession = false
    }

    if (checkingSession) {
        LoadingStateView("Checking session...")
        return
    }

    val user = currentUser
    if (user == null) {
        LoginScreen(onSignedIn = { profile -> currentUser = profile })
        return
    }

    val isAdmin = user.role == UserRole.ADMIN
    var selectedTab by remember(user.id) { mutableIntStateOf(0) }
    var showEditor by remember(user.id) { mutableStateOf(false) }
    var editingTask by remember(user.id) { mutableStateOf<Task?>(null) }
    var showLogoutDialog by remember(user.id) { mutableStateOf(false) }
    var showEditProfileDialog by remember(user.id) { mutableStateOf(false) }
    var showChangePasswordDialog by remember(user.id) { mutableStateOf(false) }
    var showChangeEmailDialog by remember(user.id) { mutableStateOf(false) }
    var showPairTvDialog by remember(user.id) { mutableStateOf(false) }
    var avatarVersion by remember(user.id) { mutableIntStateOf(0) }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        onSetOverdueReminders(granted)
        scope.launch {
            snackbarHostState.showSnackbar(
                if (granted) "Daily overdue reminders enabled" else "Notification permission denied",
            )
        }
    }

    val handleToggleReminders: (Boolean) -> Unit = { enable ->
        if (!enable) {
            onSetOverdueReminders(false)
            scope.launch { snackbarHostState.showSnackbar("Daily overdue reminders turned off") }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onSetOverdueReminders(true)
            scope.launch { snackbarHostState.showSnackbar("Daily overdue reminders enabled") }
        }
    }

    val adminVm: AdminViewModel? = if (isAdmin) hiltViewModel(key = "admin_${user.id}") else null
    val userVm: UserTasksViewModel? = if (!isAdmin) hiltViewModel(key = "user_${user.id}") else null
    val adminState = adminVm?.uiState?.collectAsStateWithLifecycle()?.value
    val userState = userVm?.uiState?.collectAsStateWithLifecycle()?.value

    val (tvOnlineCount, tvOfflineCount) = remember(adminState?.tvDevices) {
        val devices = adminState?.tvDevices.orEmpty()
        val now = Clock.System.now()
        val online = devices.count { it.isTvOnline(now) }
        online to (devices.size - online)
    }

    val triggerExportExcel: () -> Unit = {
        val tasksToExport = adminVm?.getTasksForExport().orEmpty()
        if (tasksToExport.isEmpty()) {
            scope.launch { snackbarHostState.showSnackbar("No tasks to export") }
        } else {
            scope.launch {
                val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    XlsxExporter.saveTasksToDownloads(context, tasksToExport)
                }
                result.onSuccess { exported ->
                    val action = snackbarHostState.showSnackbar(
                        message = "Saved to Downloads/${exported.fileName}",
                        actionLabel = "Open",
                        duration = SnackbarDuration.Long,
                    )
                    if (action == SnackbarResult.ActionPerformed) {
                        val openIntent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(exported.uri, XlsxExporter.MIME_XLSX)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        runCatching {
                            context.startActivity(
                                Intent.createChooser(
                                    openIntent,
                                    "Open Excel Report"
                                )
                            )
                        }.onFailure {
                            snackbarHostState.showSnackbar("No Excel viewer app found. Check your Downloads folder.")
                        }
                    }
                }.onFailure { err ->
                    snackbarHostState.showSnackbar("Export failed: ${err.message ?: "Unknown error"}")
                }
            }
        }
    }

    LaunchedEffect(user.id, isAdmin) {
        if (isAdmin) adminVm?.refreshAll() else userVm?.refresh()
    }

    val navItems = if (isAdmin) {
        listOf(
            "Dashboard" to Icons.Default.Dashboard,
            "Employees" to Icons.Default.People,
            "Settings" to Icons.Default.Settings
        )
    } else {
        listOf("Today" to Icons.Default.Today, "History" to Icons.Default.History)
    }

    val firstName = user.displayName
        .trim()
        .split(Regex("\\s+"))
        .firstOrNull()
        ?.takeIf { it.isNotBlank() }
        ?.replaceFirstChar { it.uppercaseChar() }
        ?: "there"

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            SkylarkDrawerContent(
                user = user,
                avatarVersion = avatarVersion,
                navItems = navItems,
                selectedTab = selectedTab,
                isDarkTheme = isDarkTheme,
                overdueRemindersEnabled = overdueRemindersEnabled,
                tvOnlineCount = tvOnlineCount,
                tvOfflineCount = tvOfflineCount,
                onSelectTab = { selectedTab = it },
                onToggleTheme = onToggleTheme,
                onToggleReminders = handleToggleReminders,
                onCloseDrawer = { scope.launch { drawerState.close() } },
                onEditProfile = {
                    scope.launch { drawerState.close() }
                    showEditProfileDialog = true
                },
                onChangePassword = {
                    scope.launch { drawerState.close() }
                    showChangePasswordDialog = true
                },
                onChangeEmail = {
                    scope.launch { drawerState.close() }
                    showChangeEmailDialog = true
                },
                onExportExcel = triggerExportExcel,
                onPairTvClick = {
                    scope.launch { drawerState.close() }
                    showPairTvDialog = true
                },
                onSyncNow = {
                    if (isAdmin) adminVm?.refreshAll() else userVm?.refresh()
                    scope.launch { snackbarHostState.showSnackbar("Synced latest tasks") }
                },
                onSignOutClick = {
                    scope.launch { drawerState.close() }
                    showLogoutDialog = true
                },
            )
        },
    ) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Default.Menu, contentDescription = "Open menu")
                        }
                    },
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.sm),
                        ) {
                            ProfileAvatar(
                                user = user,
                                avatarVersion = avatarVersion,
                                size = 40.dp,
                                onClick = { showEditProfileDialog = true },
                            )
                            Column {
                                Text(
                                    text = "Hey $firstName",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                                Text(
                                    text = if (isAdmin) "Skylark Admin" else "Skylark Tasks",
                                    style = MaterialTheme.typography.titleLarge,
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = onToggleTheme) {
                            Icon(
                                imageVector = if (isDarkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                                contentDescription = if (isDarkTheme) "Switch to light mode" else "Switch to dark mode",
                            )
                        }
                        IconButton(onClick = { showLogoutDialog = true }) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Sign out")
                        }
                    },
                )
            },
            floatingActionButton = {
                if (!isAdmin || selectedTab == 0) {
                    FloatingActionButton(onClick = { editingTask = null; showEditor = true }) {
                        Icon(Icons.Default.Add, contentDescription = "Create task")
                    }
                }
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar {
                        navItems.forEachIndexed { idx, (label, icon) ->
                            NavigationBarItem(
                                selected = selectedTab == idx,
                                onClick = { selectedTab = idx },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label) },
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavRail) {
                    NavigationRail {
                        navItems.forEachIndexed { idx, (label, icon) ->
                            NavigationRailItem(
                                selected = selectedTab == idx,
                                onClick = { selectedTab = idx },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label) },
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                ) {
                    if (isAdmin && adminVm != null && adminState != null) {
                        when (selectedTab) {
                            0 -> AdminDashboardScreen(
                                state = adminState,
                                onSearchChange = adminVm::onSearchChange,
                                onStatusFilter = adminVm::onStatusFilter,
                                onCategoryFilter = adminVm::onCategoryFilter,
                                onEmployeeFilter = adminVm::onEmployeeFilter,
                                onEditTask = { editingTask = it; showEditor = true },
                                onUpdateStatus = adminVm::updateStatus,
                            )

                            1 -> EmployeesScreen(
                                state = adminState,
                                onCreateEmployee = adminVm::createEmployee,
                                onToggleActive = adminVm::toggleEmployeeActive,
                            )

                            else -> AdminSettingsScreen(
                                state = adminState,
                                onPairTv = adminVm::pairTv,
                                onToggleTvActive = adminVm::toggleTvActive,
                                onAddCategory = adminVm::addCategory,
                                onUpdateCategory = adminVm::updateCategory,
                                onDeleteCategory = adminVm::deleteCategory,
                                onExportExcel = triggerExportExcel,
                            )
                        }
                    } else if (userVm != null) {
                        UserTasksScreen(
                            user = user,
                            isHistoryMode = selectedTab == 1,
                            onEditTask = { editingTask = it; showEditor = true },
                            viewModel = userVm,
                        )
                    }
                }
            }
        }
    }

    if (showEditor) {
        TaskEditorSheet(
            existingTask = editingTask,
            currentUser = user,
            dateKey = OrgClock.todayDateKey(),
            categories = if (isAdmin) adminState?.categories.orEmpty() else userState?.categories.orEmpty(),
            employees = if (isAdmin) adminState?.employees ?: emptyList() else emptyList(),
            onDismiss = { showEditor = false },
            onSave = { task ->
                if (isAdmin) adminVm?.saveTask(task) else userVm?.saveTask(task)
                showEditor = false
            },
            onDelete = { id ->
                if (isAdmin) adminVm?.deleteTask(id) else userVm?.deleteTask(id)
                showEditor = false
            },
        )
    }

    if (showPairTvDialog) {
        PairTvDialog(
            tvRepository = tvRepository,
            onPaired = {
                if (isAdmin) adminVm?.refreshAll()
                scope.launch { snackbarHostState.showSnackbar("TV display paired successfully") }
            },
            onDismiss = { showPairTvDialog = false },
        )
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = { Text("Log Out") },
            text = { Text("Are you sure you want to log out?") },
            confirmButton = {
                Button(
                    onClick = {
                        showLogoutDialog = false
                        scope.launch {
                            authRepository.signOut()
                            currentUser = null
                            selectedTab = 0
                        }
                    },
                ) {
                    Text("Yes")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) {
                    Text("No")
                }
            },
        )
    }

    if (showEditProfileDialog) {
        EditProfileDialog(
            user = user,
            avatarVersion = avatarVersion,
            authRepository = authRepository,
            onAvatarChanged = { avatarVersion++ },
            onProfileUpdated = { updated ->
                currentUser = updated
                if (isAdmin) adminVm?.refreshAll()
                scope.launch { snackbarHostState.showSnackbar("Profile updated") }
            },
            onDismiss = { showEditProfileDialog = false },
        )
    }

    if (showChangePasswordDialog) {
        ChangePasswordDialog(
            authRepository = authRepository,
            onSuccess = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
            onDismiss = { showChangePasswordDialog = false },
        )
    }

    if (showChangeEmailDialog) {
        ChangeEmailDialog(
            user = user,
            authRepository = authRepository,
            onEmailUpdated = { updated ->
                currentUser = updated
                if (isAdmin) adminVm?.refreshAll()
                scope.launch { snackbarHostState.showSnackbar("Email updated to ${updated.email}") }
            },
            onDismiss = { showChangeEmailDialog = false },
        )
    }
}

private fun TvDevice.isTvOnline(now: Instant): Boolean {
    val seen = lastSeenAtIso?.takeIf { it.isNotBlank() } ?: return false
    if (!isActive) return false
    return runCatching {
        val lastSeen = Instant.parse(seen)
        (now - lastSeen) <= 20.minutes
    }.getOrDefault(false)
}

package com.skylark.tasks

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.skylark.tasks.core.common.time.OrgClock
import com.skylark.tasks.core.data.repository.AuthRepository
import com.skylark.tasks.core.designsystem.component.LoadingStateView
import com.skylark.tasks.core.designsystem.theme.SkylarkTheme
import com.skylark.tasks.core.model.Task
import com.skylark.tasks.core.model.UserProfile
import com.skylark.tasks.core.model.UserRole
import com.skylark.tasks.feature.admin.AdminDashboardScreen
import com.skylark.tasks.feature.admin.AdminSettingsScreen
import com.skylark.tasks.feature.admin.AdminViewModel
import com.skylark.tasks.feature.admin.EmployeesScreen
import com.skylark.tasks.feature.auth.LoginScreen
import com.skylark.tasks.feature.shared.TaskEditorSheet
import com.skylark.tasks.feature.user.UserTasksScreen
import com.skylark.tasks.feature.user.UserTasksViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var authRepository: AuthRepository

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val sizeClass = calculateWindowSizeClass(this)
            val useNavRail = sizeClass.widthSizeClass != WindowWidthSizeClass.Compact
            SkylarkTheme {
                SkylarkRootApp(authRepository = authRepository, useNavRail = useNavRail)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SkylarkRootApp(
    authRepository: AuthRepository,
    useNavRail: Boolean,
) {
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
    var selectedTab by remember { mutableIntStateOf(0) }
    var showEditor by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<Task?>(null) }

    val userVm: UserTasksViewModel = hiltViewModel()
    val adminVm: AdminViewModel = hiltViewModel()
    val adminState by adminVm.uiState.collectAsStateWithLifecycle()

    val navItems = if (isAdmin) {
        listOf("Dashboard" to Icons.Default.Dashboard, "Employees" to Icons.Default.People, "Settings" to Icons.Default.Settings)
    } else {
        listOf("Today" to Icons.Default.Today, "History" to Icons.Default.History)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isAdmin) "Skylark Admin" else "Skylark Tasks") },
                actions = {
                    IconButton(onClick = {
                        scope.launch {
                            authRepository.signOut()
                            currentUser = null
                            selectedTab = 0
                        }
                    }) {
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

            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                if (isAdmin) {
                    when (selectedTab) {
                        0 -> AdminDashboardScreen(
                            state = adminState,
                            onSearchChange = adminVm::onSearchChange,
                            onStatusFilter = adminVm::onStatusFilter,
                            onEditTask = { editingTask = it; showEditor = true },
                            onCycleStatus = adminVm::cycleStatus,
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
                        )
                    }
                } else {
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

    if (showEditor) {
        TaskEditorSheet(
            existingTask = editingTask,
            currentUser = user,
            dateKey = OrgClock.todayDateKey(),
            categories = adminState.categories,
            employees = if (isAdmin) adminState.employees else emptyList(),
            onDismiss = { showEditor = false },
            onSave = { task ->
                if (isAdmin) adminVm.saveTask(task) else userVm.saveTask(task)
                showEditor = false
            },
            onDelete = { id ->
                if (isAdmin) adminVm.deleteTask(id) else userVm.deleteTask(id)
                showEditor = false
            },
        )
    }
}

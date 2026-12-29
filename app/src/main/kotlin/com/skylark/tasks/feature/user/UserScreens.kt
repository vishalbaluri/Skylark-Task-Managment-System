package com.skylark.tasks.feature.user

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.skylark.tasks.core.common.text.TaskTextFormatter
import com.skylark.tasks.core.common.time.OrgClock
import com.skylark.tasks.core.data.repository.ConfigRepository
import com.skylark.tasks.core.data.repository.TaskRepository
import com.skylark.tasks.core.designsystem.component.EmptyStateView
import com.skylark.tasks.core.designsystem.component.LoadingStateView
import com.skylark.tasks.core.designsystem.component.OfflineSyncBanner
import com.skylark.tasks.core.designsystem.component.PriorityBadge
import com.skylark.tasks.core.designsystem.component.StatusChip
import com.skylark.tasks.core.designsystem.theme.SkylarkSpacing
import com.skylark.tasks.core.designsystem.theme.color
import com.skylark.tasks.core.designsystem.theme.parseHexColor
import com.skylark.tasks.core.model.Category
import com.skylark.tasks.core.model.SyncState
import com.skylark.tasks.core.model.Task
import com.skylark.tasks.core.model.TaskStatus
import com.skylark.tasks.core.model.UserProfile
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

data class UserTasksUiState(
    val selectedDateKey: String = OrgClock.todayDateKey(),
    val tasks: List<Task> = emptyList(),
    val categories: List<Category> = emptyList(),
    val categoryFilterId: String? = null,
    val statusFilter: TaskStatus? = null,
    val pendingSyncCount: Int = 0,
    val isLoading: Boolean = true,
    val isOffline: Boolean = false,
    val errorMessage: String? = null,
) {
    val filteredTasks: List<Task>
        get() = tasks.filter { task ->
            val categoryMatch = categoryFilterId == null || task.categoryId == categoryFilterId
            val statusMatch = statusFilter == null || task.status == statusFilter
            categoryMatch && statusMatch
        }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class UserTasksViewModel @Inject constructor(
    private val taskRepository: TaskRepository,
    private val configRepository: ConfigRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(UserTasksUiState())
    val uiState: StateFlow<UserTasksUiState> = _uiState.asStateFlow()

    private val currentUserId = MutableStateFlow("")
    private val selectedDate = MutableStateFlow(OrgClock.todayDateKey())
    private val historyMode = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            taskRepository.pendingSyncCount.collect { count ->
                _uiState.update { it.copy(pendingSyncCount = count) }
            }
        }
        viewModelScope.launch {
            combine(currentUserId, selectedDate, historyMode) { uid, date, isHistory ->
                Triple(uid, date, isHistory)
            }
                .filter { (uid, _, _) -> uid.isNotBlank() }
                .flatMapLatest { (uid, date, isHistory) ->
                    if (isHistory) {
                        taskRepository.observeUserTasksForDate(uid, date)
                    } else {
                        taskRepository.observeUserTodayAndCarryOverTasks(uid, date)
                    }
                }.collect { list ->
                    val sorted = list.sortedWith(
                        compareByDescending<Task> { it.priority.sortWeight }
                            .thenByDescending { it.dateKey },
                    )
                    _uiState.update { it.copy(tasks = sorted, isLoading = false) }
                }
        }
    }

    fun bindUser(userId: String) {
        if (currentUserId.value != userId) {
            currentUserId.value = userId
        }
        refresh()
    }

    fun setHistoryMode(isHistory: Boolean) {
        historyMode.value = isHistory
        if (!isHistory) {
            resetToToday()
        }
    }

    fun shiftDate(deltaDays: Int) {
        val next = OrgClock.shiftDateKey(selectedDate.value, deltaDays)
        selectedDate.value = next
        _uiState.update { it.copy(selectedDateKey = next) }
    }

    fun resetToToday() {
        val today = OrgClock.todayDateKey()
        selectedDate.value = today
        _uiState.update { it.copy(selectedDateKey = today) }
    }

    fun onCategoryFilter(categoryId: String?) {
        _uiState.update { it.copy(categoryFilterId = categoryId) }
    }

    fun onStatusFilter(status: TaskStatus?) {
        _uiState.update { it.copy(statusFilter = status) }
    }

    fun refresh() {
        viewModelScope.launch {
            configRepository.fetchCategories()
                .onSuccess { list -> _uiState.update { it.copy(categories = list) } }
            taskRepository.refreshActiveTasks()
                .onSuccess { _uiState.update { it.copy(isOffline = false, errorMessage = null, isLoading = false) } }
                .onFailure { err ->
                    val offline = err is IOException
                    _uiState.update {
                        it.copy(
                            isOffline = offline,
                            errorMessage = if (offline) null else (err.message ?: "Failed to refresh tasks."),
                            isLoading = false,
                        )
                    }
                }
        }
    }

    fun updateStatus(task: Task, newStatus: TaskStatus) {
        viewModelScope.launch {
            taskRepository.updateTaskStatusOfflineFirst(task, newStatus)
                .onSuccess { _uiState.update { it.copy(isOffline = false, errorMessage = null) } }
                .onFailure { err ->
                    val offline = err is IOException
                    _uiState.update {
                        it.copy(
                            isOffline = offline,
                            errorMessage = if (offline) null else (err.message ?: "Failed to update status."),
                        )
                    }
                }
        }
    }


    fun saveTask(task: Task) {
        viewModelScope.launch {
            taskRepository.upsertTaskOfflineFirst(task, isAdmin = false)
                .onSuccess { _uiState.update { it.copy(isOffline = false, errorMessage = null) } }
                .onFailure { err ->
                    val offline = err is IOException
                    _uiState.update {
                        it.copy(
                            isOffline = offline,
                            errorMessage = if (offline) null else (err.message ?: "Failed to save task."),
                        )
                    }
                }
        }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            taskRepository.deleteTaskOfflineFirst(taskId)
                .onSuccess { _uiState.update { it.copy(isOffline = false, errorMessage = null) } }
                .onFailure { err ->
                    val offline = err is IOException
                    _uiState.update {
                        it.copy(
                            isOffline = offline,
                            errorMessage = if (offline) null else (err.message ?: "Failed to delete task."),
                        )
                    }
                }
        }
    }
}

@Composable
fun UserTasksScreen(
    user: UserProfile,
    isHistoryMode: Boolean,
    onEditTask: (Task) -> Unit,
    viewModel: UserTasksViewModel = hiltViewModel(),
) {
    LaunchedEffect(user.id) { viewModel.bindUser(user.id) }
    LaunchedEffect(isHistoryMode) {
        viewModel.setHistoryMode(isHistoryMode)
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var statusDialogTask by remember { mutableStateOf<Task?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        OfflineSyncBanner(isOffline = state.isOffline, pendingCount = state.pendingSyncCount)
        state.errorMessage?.let { msg ->
            Text(
                text = msg,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = SkylarkSpacing.lg, vertical = SkylarkSpacing.xs),
            )
        }

        if (isHistoryMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SkylarkSpacing.md, vertical = SkylarkSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = { viewModel.shiftDate(-1) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous day")
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(state.selectedDateKey, style = MaterialTheme.typography.titleMedium)
                    val done = state.tasks.count { it.status == TaskStatus.COMPLETED }
                    Text(
                        "$done / ${state.tasks.size} completed",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { viewModel.shiftDate(1) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next day")
                }
            }
        }

        val categoryScopedTasks = state.tasks.filter {
            state.categoryFilterId == null || it.categoryId == state.categoryFilterId
        }
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = SkylarkSpacing.lg, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.sm),
        ) {
            FilterChip(
                selected = state.statusFilter == null,
                onClick = { viewModel.onStatusFilter(null) },
                label = { Text("All (${categoryScopedTasks.size})") },
            )
            listOf(
                TaskStatus.TODO to "To-Do",
                TaskStatus.IN_PROGRESS to "In Progress",
                TaskStatus.COMPLETED to "Completed",
            ).forEach { (status, label) ->
                val count = categoryScopedTasks.count { it.status == status }
                FilterChip(
                    selected = state.statusFilter == status,
                    onClick = {
                        viewModel.onStatusFilter(if (state.statusFilter == status) null else status)
                    },
                    label = { Text("$label ($count)") },
                )
            }
        }

        if (state.categories.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = SkylarkSpacing.lg, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.sm),
            ) {
                FilterChip(
                    selected = state.categoryFilterId == null,
                    onClick = { viewModel.onCategoryFilter(null) },
                    label = { Text("All Categories") },
                )
                state.categories.filter { it.isActive }.forEach { cat ->
                    FilterChip(
                        selected = state.categoryFilterId == cat.id,
                        onClick = {
                            viewModel.onCategoryFilter(if (state.categoryFilterId == cat.id) null else cat.id)
                        },
                        label = { Text(cat.name) },
                    )
                }
            }
        }

        val visibleTasks = state.filteredTasks
        when {
            state.isLoading -> LoadingStateView("Loading tasks...")
            visibleTasks.isEmpty() -> EmptyStateView(
                title = when {
                    state.statusFilter != null && state.categoryFilterId != null -> "No matching tasks"
                    state.statusFilter != null -> "No ${state.statusFilter!!.defaultLabel.lowercase()} tasks"
                    state.categoryFilterId != null -> "No tasks in this category"
                    isHistoryMode -> "No tasks on ${state.selectedDateKey}"
                    else -> "All clear for today"
                },
                subtitle = when {
                    state.statusFilter != null || state.categoryFilterId != null -> "Select another filter or clear it to view all tasks."
                    isHistoryMode -> "Use the arrows to pick another date."
                    else -> "Tap + to add your first task for today."
                },
            )
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(SkylarkSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(SkylarkSpacing.md),
            ) {
                items(visibleTasks, key = { it.id }) { task ->
                    TaskRowCard(
                        task = task,
                        onClick = { onEditTask(task) },
                        onStatusClick = { statusDialogTask = task },
                    )
                }
            }
        }
    }

    statusDialogTask?.let { task ->
        StatusChangeDialog(
            task = task,
            onSelectStatus = { newStatus ->
                viewModel.updateStatus(task, newStatus)
                statusDialogTask = null
            },
            onDismiss = { statusDialogTask = null },
        )
    }
}

@Composable
fun StatusChangeDialog(
    task: Task,
    onSelectStatus: (TaskStatus) -> Unit,
    onDismiss: () -> Unit,
) {
    val options = listOf(
        TaskStatus.TODO to "To-do",
        TaskStatus.IN_PROGRESS to "In progress",
        TaskStatus.COMPLETED to "Completed",
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Change Task Status") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(SkylarkSpacing.sm)) {
                Text("Do you want to change the status of the task?")
                Spacer(modifier = Modifier.height(4.dp))
                options.forEach { (status, label) ->
                    if (task.status == status) {
                        Button(
                            onClick = { onSelectStatus(status) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(label)
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onSelectStatus(status) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(label)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
fun TaskRowCard(
    task: Task,
    onClick: () -> Unit,
    onStatusClick: () -> Unit,
    showAssignee: Boolean = false,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
        ) {
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .fillMaxHeight()
                    .background(task.priority.color()),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(SkylarkSpacing.md),
                verticalArrangement = Arrangement.spacedBy(SkylarkSpacing.xs),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = TaskTextFormatter.formatTitle(task.title),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    if (task.syncState == SyncState.PENDING) {
                        Icon(
                            imageVector = Icons.Default.CloudQueue,
                            contentDescription = "Pending sync",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                    IconButton(
                        onClick = onClick,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit task",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                val descriptionPoints = remember(task.description) {
                    TaskTextFormatter.parseDescriptionPoints(task.description)
                }
                if (descriptionPoints.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        descriptionPoints.forEach { point ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Text(
                                    text = "•",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = point,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.sm)) {
                        PriorityBadge(task.priority)
                        task.categoryName?.takeIf { it.isNotBlank() }?.let { catName ->
                            val catColor = parseHexColor(task.categoryColorHex ?: "#0E7490")
                            Surface(
                                color = catColor.copy(alpha = 0.14f),
                                shape = MaterialTheme.shapes.small,
                            ) {
                                Text(
                                    text = catName,
                                    color = catColor,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                        if (task.isAssignedByAdmin) {
                            Surface(
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                shape = MaterialTheme.shapes.small,
                            ) {
                                Text(
                                    text = "Assigned",
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                        if (task.dateKey < OrgClock.todayDateKey() && task.status != TaskStatus.COMPLETED) {
                            Text(
                                text = task.dateKey,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.align(Alignment.CenterVertically),
                            )
                        }
                        if (showAssignee && task.assigneeName.isNotBlank()) {
                            Text(
                                text = TaskTextFormatter.formatTitle(task.assigneeName),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.align(Alignment.CenterVertically),
                            )
                        }
                    }
                    StatusChip(status = task.status, onClick = onStatusClick)
                }
            }
        }
    }
}

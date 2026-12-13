package com.skylark.tasks.feature.user

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.skylark.tasks.core.common.time.OrgClock
import com.skylark.tasks.core.data.repository.TaskRepository
import com.skylark.tasks.core.designsystem.component.EmptyStateView
import com.skylark.tasks.core.designsystem.component.LoadingStateView
import com.skylark.tasks.core.designsystem.component.OfflineSyncBanner
import com.skylark.tasks.core.designsystem.component.PriorityBadge
import com.skylark.tasks.core.designsystem.component.StatusChip
import com.skylark.tasks.core.designsystem.theme.SkylarkSpacing
import com.skylark.tasks.core.designsystem.theme.color
import com.skylark.tasks.core.model.SyncState
import com.skylark.tasks.core.model.Task
import com.skylark.tasks.core.model.UserProfile
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class UserTasksUiState(
    val selectedDateKey: String = OrgClock.todayDateKey(),
    val tasks: List<Task> = emptyList(),
    val pendingSyncCount: Int = 0,
    val isLoading: Boolean = true,
    val isOffline: Boolean = false,
)

@HiltViewModel
class UserTasksViewModel @Inject constructor(
    private val taskRepository: TaskRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(UserTasksUiState())
    val uiState: StateFlow<UserTasksUiState> = _uiState.asStateFlow()

    private val currentUserId = MutableStateFlow("")
    private val selectedDate = MutableStateFlow(OrgClock.todayDateKey())

    init {
        viewModelScope.launch {
            taskRepository.pendingSyncCount.collect { count ->
                _uiState.update { it.copy(pendingSyncCount = count) }
            }
        }
        viewModelScope.launch {
            selectedDate.flatMapLatest { date ->
                taskRepository.observeUserTasksForDate(currentUserId.value, date)
            }.collect { list ->
                val sorted = list.sortedByDescending { it.priority.sortWeight }
                _uiState.update { it.copy(tasks = sorted, isLoading = false) }
            }
        }
    }

    fun bindUser(userId: String) {
        if (currentUserId.value == userId) return
        currentUserId.value = userId
        refresh()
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

    fun refresh() {
        viewModelScope.launch {
            taskRepository.refreshActiveTasks()
                .onSuccess { _uiState.update { it.copy(isOffline = false, isLoading = false) } }
                .onFailure { _uiState.update { it.copy(isOffline = true, isLoading = false) } }
        }
    }

    fun cycleStatus(task: Task) {
        saveTask(task.copy(status = task.status.next()))
    }

    fun saveTask(task: Task) {
        viewModelScope.launch { taskRepository.upsertTaskOfflineFirst(task) }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch { taskRepository.deleteTaskOfflineFirst(taskId) }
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
        if (!isHistoryMode) viewModel.resetToToday()
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize()) {
        OfflineSyncBanner(isOffline = state.isOffline, pendingCount = state.pendingSyncCount)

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
                    val done = state.tasks.count { it.status.name == "DONE" }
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

        when {
            state.isLoading -> LoadingStateView("Loading tasks...")
            state.tasks.isEmpty() -> EmptyStateView(
                title = if (isHistoryMode) "No tasks on ${state.selectedDateKey}" else "All clear for today",
                subtitle = if (isHistoryMode) "Use the arrows to pick another date." else "Tap + to add your first task for today.",
            )
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(SkylarkSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(SkylarkSpacing.md),
            ) {
                items(state.tasks, key = { it.id }) { task ->
                    TaskRowCard(
                        task = task,
                        onClick = { onEditTask(task) },
                        onStatusClick = { viewModel.cycleStatus(task) },
                    )
                }
            }
        }
    }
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
        Row(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .height(92.dp)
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
                        text = task.title,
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
                }
                if (task.description.isNotBlank()) {
                    Text(
                        text = task.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.sm)) {
                        PriorityBadge(task.priority)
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
                        if (showAssignee && task.assigneeName.isNotBlank()) {
                            Text(
                                text = task.assigneeName,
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

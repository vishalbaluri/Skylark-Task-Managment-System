package com.skylark.tasks.tv.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.skylark.tasks.core.common.time.OrgClock
import com.skylark.tasks.core.data.repository.TaskRepository
import com.skylark.tasks.core.data.repository.TvRepository
import com.skylark.tasks.core.designsystem.component.AvatarInitials
import com.skylark.tasks.core.designsystem.theme.SkylarkColors
import com.skylark.tasks.core.designsystem.theme.SkylarkSpacing
import com.skylark.tasks.core.designsystem.theme.color
import com.skylark.tasks.core.model.DashboardSummary
import com.skylark.tasks.core.model.Task
import com.skylark.tasks.core.model.TaskStatus
import com.skylark.tasks.core.model.TvLayoutMode
import com.skylark.tasks.tv.BuildConfig
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import javax.inject.Inject

data class TvDashboardUiState(
    val dateKey: String = OrgClock.todayDateKey(),
    val tasks: List<Task> = emptyList(),
    val summary: DashboardSummary = DashboardSummary(),
    val layoutMode: TvLayoutMode = TvLayoutMode.BY_STATUS,
    val pageIndex: Int = 0,
    val isAutoRotate: Boolean = true,
    val isLive: Boolean = false,
    val lastUpdatedLabel: String = "--:--:--",
    val clockLabel: String = "--:--",
)

@HiltViewModel
class TvDashboardViewModel @Inject constructor(
    private val taskRepository: TaskRepository,
    private val tvRepository: TvRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(TvDashboardUiState())
    val uiState: StateFlow<TvDashboardUiState> = _uiState.asStateFlow()

    init {
        val today = OrgClock.todayDateKey()
        // Live Realtime task stream
        viewModelScope.launch {
            taskRepository.observeRealtimeTaskChanges(today)
                .catch { _uiState.update { it.copy(isLive = false) } }
                .collect { tasks ->
                    val sorted = tasks.sortedByDescending { it.priority.sortWeight }
                    _uiState.update {
                        it.copy(
                            tasks = sorted,
                            summary = DashboardSummary.from(sorted, today),
                            isLive = true,
                            lastUpdatedLabel = OrgClock.formatTimeHms(Clock.System.now()),
                        )
                    }
                }
        }
        // Live clock tick
        viewModelScope.launch {
            while (true) {
                _uiState.update { it.copy(clockLabel = OrgClock.formatTimeHm(Clock.System.now())) }
                delay(15_000)
            }
        }
        // Auto-pagination every 15s
        viewModelScope.launch {
            while (true) {
                delay(15_000)
                if (_uiState.value.isAutoRotate) {
                    _uiState.update { it.copy(pageIndex = it.pageIndex + 1) }
                }
            }
        }
        // Heartbeat every 15 min
        viewModelScope.launch {
            while (true) {
                tvRepository.sendHeartbeat(BuildConfig.VERSION_NAME)
                delay(15 * 60_000L)
            }
        }
    }

    fun toggleLayout() {
        _uiState.update {
            it.copy(
                layoutMode = if (it.layoutMode == TvLayoutMode.BY_STATUS) TvLayoutMode.BY_EMPLOYEE else TvLayoutMode.BY_STATUS,
                pageIndex = 0,
            )
        }
    }

    fun toggleAutoRotate() {
        _uiState.update { it.copy(isAutoRotate = !it.isAutoRotate) }
    }
}

@Composable
fun TvDashboardScreen(
    viewModel: TvDashboardViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SkylarkColors.DarkBackground)
            .padding(horizontal = SkylarkSpacing.tvOverscanH, vertical = SkylarkSpacing.tvOverscanV),
    ) {
        // Header bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = "SKYLARK TASKS",
                    color = SkylarkColors.TealSecondaryDark,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp,
                )
                Text(
                    text = "Today • ${state.dateKey}",
                    color = Color.White,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                )
            }

            // KPI pills
            Row(horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.md)) {
                TvKpiPill("TOTAL", state.summary.total, Color(0xFF93C5FD))
                TvKpiPill("DONE", state.summary.completed, SkylarkColors.StatusDone)
                TvKpiPill("PENDING", state.summary.pending, SkylarkColors.StatusInProgress)
                TvKpiPill("OVERDUE", state.summary.overdue, SkylarkColors.PriorityCritical)
            }

            // Clock + Live indicator + D-pad controls
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.md),
            ) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(state.clockLabel, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(if (state.isLive) SkylarkColors.StatusDone else SkylarkColors.ErrorDark),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (state.isLive) "LIVE • ${state.lastUpdatedLabel}" else "OFFLINE • ${state.lastUpdatedLabel}",
                            color = Color(0xFF94A3B8),
                            fontSize = 14.sp,
                        )
                    }
                }
                Button(
                    onClick = viewModel::toggleLayout,
                    colors = ButtonDefaults.buttonColors(containerColor = SkylarkColors.DarkSurfaceVariant),
                ) {
                    Text(if (state.layoutMode == TvLayoutMode.BY_STATUS) "By Employee" else "By Status", fontSize = 14.sp)
                }
                Button(
                    onClick = viewModel::toggleAutoRotate,
                    colors = ButtonDefaults.buttonColors(containerColor = SkylarkColors.DarkSurfaceVariant),
                ) {
                    Text(if (state.isAutoRotate) "Pause" else "Resume", fontSize = 14.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(SkylarkSpacing.lg))

        // Board body
        if (state.layoutMode == TvLayoutMode.BY_STATUS) {
            StatusColumnsBoard(tasks = state.tasks, pageIndex = state.pageIndex)
        } else {
            EmployeeGridBoard(tasks = state.tasks, pageIndex = state.pageIndex)
        }
    }
}

@Composable
private fun TvKpiPill(label: String, value: Int, color: Color) {
    Surface(
        color = SkylarkColors.DarkSurface,
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(value.toString(), color = color, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
            Text(label, color = Color(0xFF94A3B8), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun StatusColumnsBoard(tasks: List<Task>, pageIndex: Int) {
    val pageSize = 4
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.lg),
    ) {
        TaskStatus.entries.forEach { status ->
            val colTasks = tasks.filter { it.status == status }
            val pageCount = ((colTasks.size + pageSize - 1) / pageSize).coerceAtLeast(1)
            val currentPage = pageIndex % pageCount
            val slice = colTasks.drop(currentPage * pageSize).take(pageSize)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(SkylarkSpacing.md),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${status.defaultLabel} (${colTasks.size})",
                        color = status.color(),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    if (pageCount > 1) {
                        Text(
                            text = "${currentPage + 1}/$pageCount",
                            color = Color(0xFF64748B),
                            fontSize = 14.sp,
                        )
                    }
                }
                slice.forEach { task -> TvTaskCard(task = task) }
            }
        }
    }
}

@Composable
private fun EmployeeGridBoard(tasks: List<Task>, pageIndex: Int) {
    val grouped = tasks.groupBy { it.assigneeName.ifBlank { "Unassigned" } }.entries.toList()
    if (grouped.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No tasks scheduled for today", color = Color(0xFF94A3B8), fontSize = 24.sp)
        }
        return
    }
    val pageSize = 3
    val pageCount = ((grouped.size + pageSize - 1) / pageSize).coerceAtLeast(1)
    val currentPage = pageIndex % pageCount
    val visible = grouped.drop(currentPage * pageSize).take(pageSize)

    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.lg),
    ) {
        visible.forEach { (employee, empTasks) ->
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(SkylarkSpacing.md),
            ) {
                Text(
                    text = "$employee (${empTasks.size})",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
                empTasks.take(4).forEach { task -> TvTaskCard(task = task) }
            }
        }
    }
}

@Composable
private fun TvTaskCard(task: Task) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = SkylarkColors.DarkSurface,
        shape = RoundedCornerShape(12.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .width(7.dp)
                    .height(106.dp)
                    .background(task.priority.color()),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(SkylarkSpacing.md),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = task.title,
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val initials = task.assigneeName
                            .split(" ")
                            .filter { it.isNotBlank() }
                            .take(2)
                            .joinToString("") { it.first().uppercaseChar().toString() }
                            .ifEmpty { "SK" }
                        AvatarInitials(initials, task.assigneeAvatarColor, size = 28.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = task.assigneeName.ifBlank { "Unassigned" },
                            color = Color(0xFFCBD5E1),
                            fontSize = 14.sp,
                        )
                    }
                    Text(
                        text = task.priority.defaultLabel,
                        color = task.priority.color(),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

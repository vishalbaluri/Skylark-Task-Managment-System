package com.skylark.tasks.tv.ui.dashboard

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.skylark.tasks.core.common.text.TaskTextFormatter
import com.skylark.tasks.core.common.time.OrgClock
import com.skylark.tasks.core.data.repository.AuthRepository
import com.skylark.tasks.core.data.repository.TaskRepository
import com.skylark.tasks.core.data.repository.TvRepository
import com.skylark.tasks.core.designsystem.theme.SkylarkColors
import com.skylark.tasks.core.designsystem.theme.SkylarkSpacing
import com.skylark.tasks.core.designsystem.theme.parseHexColor
import com.skylark.tasks.core.model.DashboardSummary
import com.skylark.tasks.core.model.Task
import com.skylark.tasks.core.model.TaskPriority
import com.skylark.tasks.core.model.TaskStatus
import com.skylark.tasks.core.model.TvLayoutMode
import com.skylark.tasks.tv.BuildConfig
import com.skylark.tasks.tv.R
import com.skylark.tasks.tv.data.TvSessionStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock
import java.io.File
import java.net.URL
import javax.inject.Inject

// Proportional table column weights matching the reference sketch
private const val COL_WEIGHT_EMPLOYEE = 1.7f
private const val COL_WEIGHT_TASK = 4.3f
private const val COL_WEIGHT_DATE = 1.3f
private const val COL_WEIGHT_CATEGORY = 1.2f
private const val COL_WEIGHT_PRIORITY = 1.0f
private const val COL_WEIGHT_STATUS = 1.2f

private val TABLE_BORDER_COLOR = Color(0xFF2D3F5F)
private val TABLE_HEADER_BG = Color(0xFF1A2942)
private val TABLE_ROW_ALT_BG = Color(0xFF101A2C)

data class TvDashboardUiState(
    val dateKey: String = OrgClock.todayDateKey(),
    val tasks: List<Task> = emptyList(),
    val summary: DashboardSummary = DashboardSummary(),
    val settings: TvDisplaySettings = TvDisplaySettings(),
    val pageIndex: Int = 0,
    val effectivePageSize: Int = 4,
    val showSettings: Boolean = false,
    val isInitialLoading: Boolean = true,
    val isLive: Boolean = false,
    val isSyncing: Boolean = false,
    val isRevoked: Boolean = false,
    val lastUpdatedLabel: String = "--:--:--",
    val clockLabel: String = "--:--",
)

private fun TaskStatus.tvSortOrder(): Int = when (this) {
    TaskStatus.TODO -> 0
    TaskStatus.IN_PROGRESS -> 1
    TaskStatus.COMPLETED -> 2
}

private fun sortTasksForTvTable(tasks: List<Task>, enabledStatuses: Set<TaskStatus>): List<Task> =
    tasks
        .filter { it.status in enabledStatuses }
        .sortedWith(
            compareBy<Task> { it.status.tvSortOrder() }
                .thenBy { it.dateKey }
                .thenByDescending { it.priority.sortWeight },
        )

@HiltViewModel
class TvDashboardViewModel @Inject constructor(
    private val taskRepository: TaskRepository,
    private val tvRepository: TvRepository,
    private val authRepository: AuthRepository,
    private val tvSessionStore: TvSessionStore,
    private val settingsStore: TvDisplaySettingsStore,
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        TvDashboardUiState(settings = settingsStore.load()),
    )
    val uiState: StateFlow<TvDashboardUiState> = _uiState.asStateFlow()

    private fun applyTasks(tasks: List<Task>, today: String) {
        _uiState.update {
            it.copy(
                dateKey = today,
                tasks = tasks,
                summary = DashboardSummary.from(tasks, today),
                isInitialLoading = false,
                isLive = true,
                lastUpdatedLabel = OrgClock.formatTimeHms(Clock.System.now()),
            )
        }
    }

    init {
        val initialToday = OrgClock.todayDateKey()

        // 1. Show cached tasks immediately (<10ms) so the TV board is never blank on boot
        viewModelScope.launch(Dispatchers.IO) {
            val cached = taskRepository.loadCachedTvTasks(initialToday)
            if (cached.isNotEmpty()) {
                applyTasks(cached, initialToday)
            }
        }

        // 2. Serialize Auth -> Revocation check -> Realtime stream + 20s safety-net poll
        viewModelScope.launch(Dispatchers.IO) {
            if (!authRepository.hasLocalSession()) {
                val creds = tvSessionStore.getCredentials()
                if (creds != null) {
                    authRepository.signIn(creds.email, creds.password)
                }
            } else {
                authRepository.currentProfileOrNull()
                if (!authRepository.hasLocalSession()) {
                    tvSessionStore.clear()
                    _uiState.update { it.copy(isRevoked = true) }
                    return@launch
                }
            }

            // Start Realtime stream AFTER session JWT is guaranteed active
            launch {
                taskRepository.observeRealtimeTaskChanges(OrgClock.todayDateKey())
                    .catch { _uiState.update { it.copy(isInitialLoading = false, isLive = false) } }
                    .collect { tasks ->
                        applyTasks(tasks, OrgClock.todayDateKey())
                    }
            }

            // Dismiss splash even if DB has zero tasks
            launch {
                val today = OrgClock.todayDateKey()
                taskRepository.refreshTvTasks(today)
                    .onSuccess { tasks -> applyTasks(tasks, today) }
                    .onFailure { _uiState.update { it.copy(isInitialLoading = false, isLive = false) } }
            }

            // Safety-net periodic sync every 20s (handles dropped WebSockets & midnight rollover)
            launch {
                while (true) {
                    delay(20_000L)
                    val today = OrgClock.todayDateKey()
                    taskRepository.refreshTvTasks(today)
                        .onSuccess { tasks -> applyTasks(tasks, today) }
                        .onFailure { _uiState.update { it.copy(isLive = false) } }
                }
            }
        }

        // Live date + time clock tick
        viewModelScope.launch {
            while (true) {
                val now = Clock.System.now()
                _uiState.update {
                    it.copy(
                        dateKey = OrgClock.dateKeyFor(now),
                        clockLabel = OrgClock.formatTimeHm(now),
                    )
                }
                delay(15_000)
            }
        }

        // Auto-pagination rotation using configured interval
        viewModelScope.launch {
            while (true) {
                val intervalMs = (_uiState.value.settings.statusIntervalSec.coerceAtLeast(5)) * 1000L
                delay(intervalMs)
                val current = _uiState.value
                if (current.settings.isAutoRotate && !current.showSettings) {
                    advancePage()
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

    private fun advancePage() {
        _uiState.update { state ->
            val enabled = state.settings.enabledStatuses().toSet()
            val totalItems = if (state.settings.layoutMode == TvLayoutMode.BY_EMPLOYEE) {
                state.tasks.groupBy { it.assigneeName.ifBlank { "Unassigned" } }.size
            } else {
                sortTasksForTvTable(state.tasks, enabled).size
            }
            val pageSize = if (state.settings.layoutMode == TvLayoutMode.BY_EMPLOYEE) {
                3
            } else {
                state.effectivePageSize.coerceAtLeast(1)
            }
            val pageCount = ((totalItems + pageSize - 1) / pageSize).coerceAtLeast(1)
            state.copy(pageIndex = (state.pageIndex + 1) % pageCount)
        }
    }

    fun updateEffectivePageSize(size: Int) {
        val safe = size.coerceAtLeast(1)
        if (_uiState.value.effectivePageSize != safe) {
            _uiState.update { it.copy(effectivePageSize = safe) }
        }
    }

    fun syncNow() {
        if (_uiState.value.isSyncing) return
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isSyncing = true) }
            val today = OrgClock.todayDateKey()
            taskRepository.refreshTvTasks(today)
                .onSuccess { tasks -> applyTasks(tasks, today) }
                .onFailure { _uiState.update { it.copy(isLive = false) } }
            _uiState.update { it.copy(isSyncing = false) }
        }
    }

    fun toggleLayout() {
        _uiState.update { state ->
            val nextMode = if (state.settings.layoutMode == TvLayoutMode.BY_STATUS) {
                TvLayoutMode.BY_EMPLOYEE
            } else {
                TvLayoutMode.BY_STATUS
            }
            val updated = state.settings.copy(layoutMode = nextMode)
            settingsStore.save(updated)
            state.copy(settings = updated, pageIndex = 0)
        }
    }

    fun openSettings() = _uiState.update { it.copy(showSettings = true) }
    fun closeSettings() = _uiState.update { it.copy(showSettings = false) }

    fun updateSettings(newSettings: TvDisplaySettings) {
        settingsStore.save(newSettings)
        _uiState.update { it.copy(settings = newSettings, pageIndex = 0) }
    }

    fun resetSettingsToDefault() {
        val defaults = TvDisplaySettings()
        settingsStore.save(defaults)
        _uiState.update { it.copy(settings = defaults, pageIndex = 0) }
    }
}

@Composable
fun TvDashboardScreen(
    onRevoked: () -> Unit = {},
    viewModel: TvDashboardViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.isRevoked) {
        if (state.isRevoked) onRevoked()
    }

    if (state.isInitialLoading) {
        TvSplashLoadingView()
        return
    }

    if (state.showSettings) {
        TvSettingsScreen(
            settings = state.settings,
            onUpdateSettings = viewModel::updateSettings,
            onResetDefault = viewModel::resetSettingsToDefault,
            onClose = viewModel::closeSettings,
        )
        return
    }

    val bgColor = parseHexColor(state.settings.boardColorHex, SkylarkColors.DarkBackground)
    val liveSummary = remember(state.tasks, state.dateKey) {
        DashboardSummary.from(state.tasks, state.dateKey)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .padding(horizontal = 24.dp, vertical = 16.dp),
    ) {
        // 1. SINGLE-ROW HEADER BAR (matches reference sketch)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Left: Title + live date & time (yyyy-MM-dd  HH:mm)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "SKYLARK TASKS",
                    color = SkylarkColors.TealSecondaryDark,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.5.sp,
                    maxLines = 1,
                )
                Text(
                    text = "${state.dateKey}  ${state.clockLabel}",
                    color = Color(0xFFCBD5E1),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }

            // Center/Right: 4 Summary Stat Cards (Total, Done, Pending, Overdue)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TvStatCard("Total", liveSummary.total, Color(0xFF93C5FD))
                TvStatCard("Done", liveSummary.completed, Color(0xFF22C55E))
                TvStatCard("Pending", liveSummary.pending, Color(0xFFF59E0B))
                TvStatCard("Overdue", liveSummary.overdue, Color(0xFFEF4444))
            }

            // View-mode selector chip ("By Employee" / "Table View")
            Button(
                onClick = viewModel::toggleLayout,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SkylarkColors.DarkSurfaceVariant),
            ) {
                Text(
                    text = if (state.settings.layoutMode == TvLayoutMode.BY_STATUS) "By Employee" else "Table View",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                )
            }

            // Two small circular icon buttons at far right: Sync + Settings
            IconButton(
                onClick = viewModel::syncNow,
                enabled = !state.isSyncing,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = SkylarkColors.DarkSurfaceVariant,
                    contentColor = Color.White,
                ),
                modifier = Modifier
                    .size(40.dp)
                    .border(1.dp, TABLE_BORDER_COLOR, CircleShape),
            ) {
                if (state.isSyncing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = Color.White,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Sync,
                        contentDescription = "Refresh tasks",
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            IconButton(
                onClick = viewModel::openSettings,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = SkylarkColors.DarkSurfaceVariant,
                    contentColor = Color.White,
                ),
                modifier = Modifier
                    .size(40.dp)
                    .border(1.dp, TABLE_BORDER_COLOR, CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Display Settings",
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 2. MAIN CONTENT: Structured Full-Screen Task Table (or By Employee view)
        if (state.settings.layoutMode == TvLayoutMode.BY_STATUS) {
            TvTaskTableBoard(
                tasks = state.tasks,
                todayDateKey = state.dateKey,
                settings = state.settings,
                pageIndex = state.pageIndex,
                effectivePageSize = state.effectivePageSize,
                isLive = state.isLive,
                lastUpdatedLabel = state.lastUpdatedLabel,
                onEffectivePageSizeChange = viewModel::updateEffectivePageSize,
                modifier = Modifier.weight(1f),
            )
        } else {
            EmployeeGridBoard(
                tasks = state.tasks,
                todayDateKey = state.dateKey,
                settings = state.settings,
                pageIndex = state.pageIndex,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun TvStatCard(label: String, value: Int, accent: Color) {
    Surface(
        color = SkylarkColors.DarkSurface,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .border(1.dp, TABLE_BORDER_COLOR, RoundedCornerShape(10.dp))
            .width(78.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value.toString(),
                color = accent,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
            )
            Text(
                text = label,
                color = Color(0xFF94A3B8),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun TvTaskTableBoard(
    tasks: List<Task>,
    todayDateKey: String,
    settings: TvDisplaySettings,
    pageIndex: Int,
    effectivePageSize: Int,
    isLive: Boolean,
    lastUpdatedLabel: String,
    onEffectivePageSizeChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val enabled = settings.enabledStatuses().toSet()
    val sortedTasks = remember(tasks, enabled) {
        sortTasksForTvTable(tasks, enabled)
    }
    val scale = settings.textScale.multiplier
    val rowHeight: Dp = when (settings.textScale) {
        TvTextScale.COMPACT -> 126.dp
        TvTextScale.MEDIUM -> 142.dp
        TvTextScale.LARGE -> 158.dp
    }
    val avatarSize: Dp = when (settings.textScale) {
        TvTextScale.COMPACT -> 68.dp
        TvTextScale.MEDIUM -> 76.dp
        TvTextScale.LARGE -> 84.dp
    }

    val pageSize = effectivePageSize.coerceAtLeast(1)
    val pageCount = ((sortedTasks.size + pageSize - 1) / pageSize).coerceAtLeast(1)
    val currentPage = pageIndex % pageCount
    val visibleTasks = sortedTasks.drop(currentPage * pageSize).take(pageSize)

    Column(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(12.dp))
            .background(SkylarkColors.DarkSurface)
            .border(1.dp, TABLE_BORDER_COLOR, RoundedCornerShape(12.dp)),
    ) {
        // Fixed Header Row
        TvTableHeaderRow(scale = scale)
        HorizontalDivider(thickness = 1.5.dp, color = TABLE_BORDER_COLOR)

        // Dynamic Body Rows (auto-calculates rows per page for 720p and 1080p, no scrolling)
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            val computedRows = (maxHeight / rowHeight).toInt().coerceAtLeast(1)
            LaunchedEffect(computedRows) {
                onEffectivePageSizeChange(computedRows)
            }

            if (sortedTasks.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No tasks to display",
                        color = Color(0xFF94A3B8),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    visibleTasks.forEachIndexed { idx, task ->
                        val rowBg = if (idx % 2 == 0) SkylarkColors.DarkSurface else TABLE_ROW_ALT_BG
                        TvTableDataRow(
                            task = task,
                            todayDateKey = todayDateKey,
                            rowBg = rowBg,
                            rowHeight = rowHeight,
                            avatarSize = avatarSize,
                            scale = scale,
                        )
                        HorizontalDivider(thickness = 1.dp, color = TABLE_BORDER_COLOR)
                    }
                }
            }
        }

        // Slim Footer: Live indicator + Page indicator
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(TABLE_HEADER_BG)
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (isLive) Color(0xFF22C55E) else Color(0xFFEF4444)),
                )
                Text(
                    text = if (isLive) "LIVE • Updated $lastUpdatedLabel" else "OFFLINE • Last updated $lastUpdatedLabel",
                    color = Color(0xFF94A3B8),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
            }

            Text(
                text = if (pageCount > 1) {
                    "Page ${currentPage + 1} / $pageCount  •  ${sortedTasks.size} tasks"
                } else {
                    "${sortedTasks.size} task${if (sortedTasks.size == 1) "" else "s"}"
                },
                color = Color(0xFFCBD5E1),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun TvTableHeaderRow(scale: Float) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(TABLE_HEADER_BG),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TableHeaderCell("Employee", COL_WEIGHT_EMPLOYEE, scale)
        VerticalTableDivider()
        TableHeaderCell("Task", COL_WEIGHT_TASK, scale)
        VerticalTableDivider()
        TableHeaderCell("Assigned Date", COL_WEIGHT_DATE, scale)
        VerticalTableDivider()
        TableHeaderCell("Category", COL_WEIGHT_CATEGORY, scale)
        VerticalTableDivider()
        TableHeaderCell("Priority", COL_WEIGHT_PRIORITY, scale)
        VerticalTableDivider()
        TableHeaderCell("Status", COL_WEIGHT_STATUS, scale)
    }
}

@Composable
private fun RowScope.TableHeaderCell(title: String, weight: Float, scale: Float) {
    Box(
        modifier = Modifier
            .weight(weight)
            .fillMaxHeight()
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = title,
            color = Color.White,
            fontSize = (16 * scale).sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TvTableDataRow(
    task: Task,
    todayDateKey: String,
    rowBg: Color,
    rowHeight: Dp,
    avatarSize: Dp,
    scale: Float,
) {
    val isOverdue = task.dateKey < todayDateKey && task.status != TaskStatus.COMPLETED

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .heightIn(min = rowHeight)
            .background(rowBg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 1. EMPLOYEE CELL: Large photo + Bold Name + Designation (center-aligned)
        Column(
            modifier = Modifier
                .weight(COL_WEIGHT_EMPLOYEE)
                .fillMaxHeight()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            val initials = task.assigneeName
                .split(" ")
                .filter { it.isNotBlank() }
                .take(2)
                .joinToString("") { it.first().uppercaseChar().toString() }
                .ifEmpty { "SK" }
            TvEmployeePhoto(
                avatarUrl = task.assigneeAvatarUrl,
                initials = initials,
                colorHex = task.assigneeAvatarColor,
                size = avatarSize,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = TaskTextFormatter.formatTitle(task.assigneeName.ifBlank { "UNASSIGNED" }),
                color = Color.White,
                fontSize = (18 * scale).sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                lineHeight = (21 * scale).sp,
                softWrap = true,
            )
            task.assigneeDesignation?.takeIf { it.isNotBlank() }?.let { designation ->
                Text(
                    text = designation,
                    color = Color(0xFF94A3B8),
                    fontSize = (14 * scale).sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    lineHeight = (17 * scale).sp,
                    softWrap = true,
                )
            }
        }

        VerticalTableDivider()

        // 2. TASK CELL
        Column(
            modifier = Modifier
                .weight(COL_WEIGHT_TASK)
                .fillMaxHeight()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = TaskTextFormatter.formatTitle(task.title),
                color = Color.White,
                fontSize = (18 * scale).sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = (22 * scale).sp,
                softWrap = true,
            )
            val descriptionPoints = remember(task.description) {
                TaskTextFormatter.parseDescriptionPoints(task.description)
            }
            if (descriptionPoints.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    descriptionPoints.forEach { point ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Text(
                                text = "•",
                                color = SkylarkColors.TealSecondaryDark,
                                fontSize = (15 * scale).sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = point,
                                color = Color(0xFFCBD5E1),
                                fontSize = (15 * scale).sp,
                                lineHeight = (19 * scale).sp,
                                softWrap = true,
                            )
                        }
                    }
                }
            }
        }

        VerticalTableDivider()

        // 3. ASSIGNED DATE CELL (yyyy-MM-dd)
        Box(
            modifier = Modifier
                .weight(COL_WEIGHT_DATE)
                .fillMaxHeight()
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = task.dateKey,
                color = if (isOverdue) Color(0xFFF87171) else Color(0xFFE2E8F0),
                fontSize = (16 * scale).sp,
                fontWeight = if (isOverdue) FontWeight.Bold else FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }

        VerticalTableDivider()

        // 4. CATEGORY CELL
        Box(
            modifier = Modifier
                .weight(COL_WEIGHT_CATEGORY)
                .fillMaxHeight()
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            val catName = task.categoryName?.takeIf { it.isNotBlank() }
            if (catName != null) {
                val catColor = parseHexColor(task.categoryColorHex ?: "#0E7490")
                TvChip(text = catName, color = catColor, scale = scale)
            } else {
                Text("—", color = Color(0xFF64748B), fontSize = (16 * scale).sp)
            }
        }

        VerticalTableDivider()

        // 5. PRIORITY CELL (High/Critical = red, Medium = orange, Low = green)
        Box(
            modifier = Modifier
                .weight(COL_WEIGHT_PRIORITY)
                .fillMaxHeight()
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            val (prioColor, prioLabel) = when (task.priority) {
                TaskPriority.CRITICAL -> Color(0xFFDC2626) to "Critical"
                TaskPriority.HIGH -> Color(0xFFEF4444) to "High"
                TaskPriority.MEDIUM -> Color(0xFFF97316) to "Medium"
                TaskPriority.LOW -> Color(0xFF22C55E) to "Low"
            }
            TvChip(text = prioLabel, color = prioColor, scale = scale)
        }

        VerticalTableDivider()

        // 6. STATUS CELL (To-Do = blue, In-Progress = amber, Done = green)
        Box(
            modifier = Modifier
                .weight(COL_WEIGHT_STATUS)
                .fillMaxHeight()
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            val (statusColor, statusLabel) = when (task.status) {
                TaskStatus.TODO -> Color(0xFF3B82F6) to "To-Do"
                TaskStatus.IN_PROGRESS -> Color(0xFFF59E0B) to "In-Progress"
                TaskStatus.COMPLETED -> Color(0xFF16A34A) to "Done"
            }
            TvChip(text = statusLabel, color = statusColor, scale = scale)
        }
    }
}

@Composable
private fun VerticalTableDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .fillMaxHeight()
            .background(TABLE_BORDER_COLOR),
    )
}

@Composable
private fun TvChip(text: String, color: Color, scale: Float) {
    Surface(
        color = color.copy(alpha = 0.22f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.border(1.dp, color.copy(alpha = 0.55f), RoundedCornerShape(10.dp)),
    ) {
        Text(
            text = text,
            color = color,
            fontSize = (15 * scale).sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun EmployeeGridBoard(
    tasks: List<Task>,
    todayDateKey: String,
    settings: TvDisplaySettings,
    pageIndex: Int,
    modifier: Modifier = Modifier,
) {
    val grouped = tasks.groupBy { it.assigneeName.ifBlank { "Unassigned" } }.entries.toList()
    if (grouped.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No tasks to display", color = Color(0xFF94A3B8), fontSize = 24.sp)
        }
        return
    }
    val pageSize = 3
    val pageCount = ((grouped.size + pageSize - 1) / pageSize).coerceAtLeast(1)
    val currentPage = pageIndex % pageCount
    val visible = grouped.drop(currentPage * pageSize).take(pageSize)
    val scale = settings.textScale.multiplier

    Row(
        modifier = modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.md),
    ) {
        visible.forEach { (employee, empTasks) ->
            val firstTask = empTasks.first()
            val initials = employee
                .split(" ")
                .filter { it.isNotBlank() }
                .take(2)
                .joinToString("") { it.first().uppercaseChar().toString() }
                .ifEmpty { "SK" }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SkylarkColors.DarkSurface)
                    .border(1.dp, TABLE_BORDER_COLOR, RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TvEmployeePhoto(
                        avatarUrl = firstTask.assigneeAvatarUrl,
                        initials = initials,
                        colorHex = firstTask.assigneeAvatarColor,
                        size = 56.dp,
                    )
                    Column {
                        Text(
                            text = "${TaskTextFormatter.formatTitle(employee)} (${empTasks.size})",
                            color = Color.White,
                            fontSize = (18 * scale).sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = (21 * scale).sp,
                            softWrap = true,
                        )
                        firstTask.assigneeDesignation?.takeIf { it.isNotBlank() }?.let { d ->
                            Text(
                                text = d,
                                color = Color(0xFF94A3B8),
                                fontSize = (14 * scale).sp,
                                lineHeight = (17 * scale).sp,
                                softWrap = true,
                            )
                        }
                    }
                }
                HorizontalDivider(color = TABLE_BORDER_COLOR)
                empTasks.take(5).forEach { task ->
                    val statusColor = when (task.status) {
                        TaskStatus.TODO -> Color(0xFF3B82F6)
                        TaskStatus.IN_PROGRESS -> Color(0xFFF59E0B)
                        TaskStatus.COMPLETED -> Color(0xFF16A34A)
                    }
                    Surface(
                        color = TABLE_ROW_ALT_BG,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, TABLE_BORDER_COLOR, RoundedCornerShape(8.dp)),
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = TaskTextFormatter.formatTitle(task.title),
                                    color = Color.White,
                                    fontSize = (16 * scale).sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = task.dateKey,
                                    color = if (task.dateKey < todayDateKey && task.status != TaskStatus.COMPLETED) {
                                        Color(0xFFF87171)
                                    } else {
                                        Color(0xFF94A3B8)
                                    },
                                    fontSize = (13 * scale).sp,
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            TvChip(
                                text = when (task.status) {
                                    TaskStatus.TODO -> "To-Do"
                                    TaskStatus.IN_PROGRESS -> "In-Progress"
                                    TaskStatus.COMPLETED -> "Done"
                                },
                                color = statusColor,
                                scale = 0.85f * scale,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvEmployeePhoto(
    avatarUrl: String?,
    initials: String,
    colorHex: String,
    size: Dp,
) {
    val context = LocalContext.current
    var bitmap by remember(avatarUrl) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(avatarUrl) {
        if (avatarUrl.isNullOrBlank()) {
            bitmap = null
        } else {
            bitmap = withContext(Dispatchers.IO) {
                runCatching {
                    val cacheDir = File(context.cacheDir, "tv_avatars").apply { mkdirs() }
                    val cacheFile = File(cacheDir, "${avatarUrl.hashCode()}.jpg")
                    val bytes = if (cacheFile.exists() && cacheFile.length() > 0) {
                        cacheFile.readBytes()
                    } else {
                        URL(avatarUrl).openStream().use { it.readBytes() }.also { downloaded ->
                            if (downloaded.isNotEmpty()) cacheFile.writeBytes(downloaded)
                        }
                    }
                    val decodeOpts = BitmapFactory.Options().apply {
                        inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
                        inScaled = false
                    }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)?.asImageBitmap()
                }.getOrNull()
            }
        }
    }

    val shape = RoundedCornerShape(14.dp)
    val loaded = bitmap
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(parseHexColor(colorHex)),
        contentAlignment = Alignment.Center,
    ) {
        if (loaded != null) {
            Image(
                bitmap = loaded,
                contentDescription = initials,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.High,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = initials,
                color = Color.White,
                fontSize = (size.value * 0.36f).sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun TvSplashLoadingView() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF252C38)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Image(
                painter = painterResource(id = R.drawable.skylark_logo),
                contentDescription = "Skylark Embedded Systems",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(220.dp),
            )
            Text(
                text = "Skylark Tasks",
                color = Color.White,
                fontSize = 36.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp,
            )
            Spacer(modifier = Modifier.height(8.dp))
            CircularProgressIndicator(
                color = SkylarkColors.TealSecondaryDark,
                strokeWidth = 3.dp,
                modifier = Modifier.size(34.dp),
            )
            Text(
                text = "Loading tasks...",
                color = Color(0xFFCBD5E1),
                fontSize = 18.sp,
            )
        }
    }
}

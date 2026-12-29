package com.skylark.tasks.feature.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.skylark.tasks.core.common.text.TaskTextFormatter
import com.skylark.tasks.core.common.time.OrgClock
import com.skylark.tasks.core.data.repository.ConfigRepository
import com.skylark.tasks.core.data.repository.TaskRepository
import com.skylark.tasks.core.data.repository.TvRepository
import com.skylark.tasks.core.data.repository.UserRepository
import com.skylark.tasks.core.designsystem.component.AvatarInitials
import com.skylark.tasks.core.designsystem.component.EmptyStateView
import com.skylark.tasks.core.designsystem.component.KpiSummaryCard
import com.skylark.tasks.core.designsystem.theme.SkylarkColors
import com.skylark.tasks.core.designsystem.theme.SkylarkSpacing
import com.skylark.tasks.core.designsystem.theme.parseHexColor
import com.skylark.tasks.core.model.Category
import com.skylark.tasks.core.model.DashboardSummary
import com.skylark.tasks.core.model.Task
import com.skylark.tasks.core.model.TaskStatus
import com.skylark.tasks.core.model.TvDevice
import com.skylark.tasks.core.model.UserProfile
import com.skylark.tasks.core.model.UserRole
import com.skylark.tasks.feature.user.StatusChangeDialog
import com.skylark.tasks.feature.user.TaskRowCard
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AdminUiState(
    val allTasks: List<Task> = emptyList(),
    val summary: DashboardSummary = DashboardSummary(),
    val employees: List<UserProfile> = emptyList(),
    val categories: List<Category> = emptyList(),
    val tvDevices: List<TvDevice> = emptyList(),
    val searchQuery: String = "",
    val statusFilter: TaskStatus? = null,
    val categoryFilterId: String? = null,
    val employeeFilterId: String? = null,
    val message: String? = null,
) {
    val filteredTasks: List<Task>
        get() = allTasks.filter { task ->
            val matchesStatus = statusFilter == null || task.status == statusFilter
            val matchesCategory = categoryFilterId == null || task.categoryId == categoryFilterId
            val matchesEmployee = employeeFilterId == null || task.assigneeId == employeeFilterId
            val matchesQuery = searchQuery.isBlank() ||
                task.title.contains(searchQuery, ignoreCase = true) ||
                task.assigneeName.contains(searchQuery, ignoreCase = true)
            matchesStatus && matchesCategory && matchesEmployee && matchesQuery
        }.sortedByDescending { it.priority.sortWeight }
}

@HiltViewModel
class AdminViewModel @Inject constructor(
    private val taskRepository: TaskRepository,
    private val userRepository: UserRepository,
    private val configRepository: ConfigRepository,
    private val tvRepository: TvRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(AdminUiState())
    val uiState: StateFlow<AdminUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            taskRepository.observeAllActiveTasks().collect { tasks ->
                val today = OrgClock.todayDateKey()
                _uiState.update {
                    it.copy(
                        allTasks = tasks,
                        summary = DashboardSummary.from(tasks, today),
                    )
                }
            }
        }
        refreshAll()
    }

    fun refreshAll() {
        viewModelScope.launch {
            taskRepository.refreshActiveTasks()
            userRepository.fetchAllProfiles().onSuccess { list -> _uiState.update { it.copy(employees = list) } }
            configRepository.fetchCategories().onSuccess { list -> _uiState.update { it.copy(categories = list) } }
            tvRepository.fetchTvDevices().onSuccess { list -> _uiState.update { it.copy(tvDevices = list) } }
        }
    }

    fun onSearchChange(q: String) = _uiState.update { it.copy(searchQuery = q) }
    fun onStatusFilter(status: TaskStatus?) = _uiState.update { it.copy(statusFilter = status) }
    fun onCategoryFilter(categoryId: String?) = _uiState.update { it.copy(categoryFilterId = categoryId) }
    fun onEmployeeFilter(employeeId: String?) = _uiState.update { it.copy(employeeFilterId = employeeId) }

    fun getTasksForExport(): List<Task> = _uiState.value.filteredTasks

    fun saveTask(task: Task) {
        viewModelScope.launch {
            taskRepository.upsertTaskOfflineFirst(task, isAdmin = true)
                .onSuccess { _uiState.update { it.copy(message = null) } }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(message = "Sync failed (queued): ${err.message ?: "Check connection"}")
                    }
                }
        }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            taskRepository.deleteTaskOfflineFirst(taskId)
                .onSuccess { _uiState.update { it.copy(message = null) } }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(message = "Delete failed (queued): ${err.message ?: "Check connection"}")
                    }
                }
        }
    }

    fun updateStatus(task: Task, newStatus: TaskStatus) {
        viewModelScope.launch {
            taskRepository.updateTaskStatusOfflineFirst(task, newStatus)
                .onSuccess { _uiState.update { it.copy(message = null) } }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(message = "Status sync failed (queued): ${err.message ?: "Check connection"}")
                    }
                }
        }
    }


    fun createEmployee(email: String, password: String, name: String, dept: String, designation: String, isAdmin: Boolean) {
        viewModelScope.launch {
            userRepository.createEmployee(
                email = email,
                password = password,
                displayName = TaskTextFormatter.formatTitle(name.trim()),
                role = if (isAdmin) UserRole.ADMIN else UserRole.USER,
                department = dept.ifBlank { null },
                designation = designation.ifBlank { null },
            ).onSuccess {
                _uiState.update { it.copy(message = "Employee created.") }
                refreshAll()
            }.onFailure { err ->
                _uiState.update { it.copy(message = err.message ?: "Failed to create employee") }
            }
        }
    }

    fun toggleEmployeeActive(emp: UserProfile) {
        viewModelScope.launch {
            userRepository.setEmployeeActive(emp.id, !emp.isActive)
                .onSuccess { refreshAll() }
        }
    }

    fun addCategory(name: String, colorHex: String) {
        viewModelScope.launch {
            configRepository.addCategory(name, colorHex)
                .onSuccess {
                    _uiState.update { it.copy(message = "Category added.") }
                    refreshAll()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(message = err.message ?: "Failed to add category") }
                }
        }
    }

    fun updateCategory(categoryId: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            configRepository.updateCategory(categoryId, trimmed)
                .onSuccess {
                    _uiState.update { it.copy(message = "Category updated.") }
                    refreshAll()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(message = err.message ?: "Failed to update category") }
                }
        }
    }

    fun deleteCategory(categoryId: String) {
        viewModelScope.launch {
            configRepository.deleteCategory(categoryId)
                .onSuccess {
                    _uiState.update { it.copy(message = "Category deleted.") }
                    refreshAll()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(message = err.message ?: "Failed to delete category") }
                }
        }
    }

    fun pairTv(code: String, name: String, location: String) {
        viewModelScope.launch {
            tvRepository.approvePairing(code, name, location)
                .onSuccess {
                    _uiState.update { it.copy(message = "TV display paired successfully!") }
                    refreshAll()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(message = err.message ?: "Pairing failed") }
                }
        }
    }

    fun toggleTvActive(tv: TvDevice) {
        viewModelScope.launch {
            tvRepository.setTvDeviceActive(tv.id, !tv.isActive).onSuccess { refreshAll() }
        }
    }
}

@Composable
fun AdminDashboardScreen(
    state: AdminUiState,
    onSearchChange: (String) -> Unit,
    onStatusFilter: (TaskStatus?) -> Unit,
    onCategoryFilter: (String?) -> Unit,
    onEmployeeFilter: (String?) -> Unit,
    onEditTask: (Task) -> Unit,
    onUpdateStatus: (Task, TaskStatus) -> Unit,
) {
    var statusDialogTask by remember { mutableStateOf<Task?>(null) }
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SkylarkSpacing.lg, vertical = SkylarkSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.sm),
        ) {
            KpiSummaryCard("Total", state.summary.total, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            KpiSummaryCard("Done", state.summary.completed, SkylarkColors.StatusDone, Modifier.weight(1f))
            KpiSummaryCard("Pending", state.summary.pending, SkylarkColors.StatusInProgress, Modifier.weight(1f))
            KpiSummaryCard("Overdue", state.summary.overdue, SkylarkColors.PriorityCritical, Modifier.weight(1f))
        }

        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = onSearchChange,
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            placeholder = { Text("Search tasks or employee...") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SkylarkSpacing.lg, vertical = SkylarkSpacing.xs),
        )

        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = SkylarkSpacing.lg, vertical = SkylarkSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.sm),
        ) {
            FilterChip(
                selected = state.statusFilter == null,
                onClick = { onStatusFilter(null) },
                label = { Text("All") },
            )
            TaskStatus.entries.forEach { s ->
                FilterChip(
                    selected = state.statusFilter == s,
                    onClick = { onStatusFilter(s) },
                    label = { Text(s.defaultLabel) },
                )
            }
        }

        if (state.categories.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = SkylarkSpacing.lg, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.sm),
            ) {
                FilterChip(
                    selected = state.categoryFilterId == null,
                    onClick = { onCategoryFilter(null) },
                    label = { Text("All Categories") },
                )
                state.categories.filter { it.isActive }.forEach { cat ->
                    FilterChip(
                        selected = state.categoryFilterId == cat.id,
                        onClick = { onCategoryFilter(if (state.categoryFilterId == cat.id) null else cat.id) },
                        label = { Text(cat.name) },
                    )
                }
            }
        }

        if (state.employees.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = SkylarkSpacing.lg, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.sm),
            ) {
                FilterChip(
                    selected = state.employeeFilterId == null,
                    onClick = { onEmployeeFilter(null) },
                    label = { Text("All Employees") },
                )
                state.employees.filter { it.isActive }.forEach { emp ->
                    FilterChip(
                        selected = state.employeeFilterId == emp.id,
                        onClick = { onEmployeeFilter(if (state.employeeFilterId == emp.id) null else emp.id) },
                        label = { Text(TaskTextFormatter.formatTitle(emp.displayName)) },
                    )
                }
            }
        }

        state.message?.let { msg ->
            Text(
                text = msg,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = SkylarkSpacing.lg, vertical = SkylarkSpacing.xs),
            )
        }

        val tasks = state.filteredTasks
        if (tasks.isEmpty()) {
            EmptyStateView("No matching tasks", "Adjust filters or tap + to assign a new task.")
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(SkylarkSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(SkylarkSpacing.md),
            ) {
                items(tasks, key = { it.id }) { task ->
                    TaskRowCard(
                        task = task,
                        onClick = { onEditTask(task) },
                        onStatusClick = { statusDialogTask = task },
                        showAssignee = true,
                    )
                }
            }
        }
    }

    statusDialogTask?.let { task ->
        StatusChangeDialog(
            task = task,
            onSelectStatus = { newStatus ->
                onUpdateStatus(task, newStatus)
                statusDialogTask = null
            },
            onDismiss = { statusDialogTask = null },
        )
    }
}

@Composable
fun EmployeesScreen(
    state: AdminUiState,
    onCreateEmployee: (email: String, password: String, name: String, dept: String, designation: String, isAdmin: Boolean) -> Unit,
    onToggleActive: (UserProfile) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var dept by remember { mutableStateOf("") }
    var designation by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(SkylarkSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(SkylarkSpacing.md),
    ) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(
                    modifier = Modifier.padding(SkylarkSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(SkylarkSpacing.sm),
                ) {
                    Text("Add Employee", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Work email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Temporary password") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = dept, onValueChange = { dept = it }, label = { Text("Department (R&D / PRODUCTION)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = designation, onValueChange = { designation = it }, label = { Text("Designation (e.g. Embedded Engineer)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            if (name.isNotBlank() && email.isNotBlank() && password.length >= 6) {
                                onCreateEmployee(email, password, name, dept, designation, false)
                                name = ""; email = ""; password = ""; dept = ""; designation = ""
                            }
                        },
                        modifier = Modifier.align(Alignment.End),
                    ) { Text("Create Account") }
                }
            }
        }
        items(state.employees, key = { it.id }) { emp ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(SkylarkSpacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.md),
                ) {
                    AvatarInitials(emp.initials, emp.avatarColorHex)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(TaskTextFormatter.formatTitle(emp.displayName), style = MaterialTheme.typography.titleMedium)
                        val metaParts = listOfNotNull(
                            emp.email,
                            emp.designation?.takeIf { it.isNotBlank() },
                            emp.department?.takeIf { it.isNotBlank() } ?: emp.role.name,
                        )
                        Text(
                            metaParts.joinToString(" • "),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = emp.isActive, onCheckedChange = { onToggleActive(emp) })
                }
            }
        }
    }
}

@Composable
fun AdminSettingsScreen(
    state: AdminUiState,
    onPairTv: (code: String, name: String, location: String) -> Unit,
    onToggleTvActive: (TvDevice) -> Unit,
    onAddCategory: (name: String, colorHex: String) -> Unit,
    onUpdateCategory: (categoryId: String, newName: String) -> Unit,
    onDeleteCategory: (categoryId: String) -> Unit,
    onExportExcel: () -> Unit,
) {
    var pairingCode by remember { mutableStateOf("") }
    var tvName by remember { mutableStateOf("") }
    var tvLocation by remember { mutableStateOf("") }
    var catName by remember { mutableStateOf("") }
    var editingCategory by remember { mutableStateOf<Category?>(null) }
    var editedCategoryName by remember { mutableStateOf("") }
    var deletingCategory by remember { mutableStateOf<Category?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(SkylarkSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(SkylarkSpacing.lg),
    ) {
        state.message?.let {
            Text(it, color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.SemiBold)
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(
                modifier = Modifier.padding(SkylarkSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(SkylarkSpacing.sm),
            ) {
                Text("Pair Skylark Tasks TV", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Enter the 6-digit code shown on your Android TV screen.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(value = pairingCode, onValueChange = { if (it.length <= 6) pairingCode = it }, label = { Text("6-digit code") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = tvName, onValueChange = { tvName = it }, label = { Text("Display name (e.g. Lab Wall TV)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = tvLocation, onValueChange = { tvLocation = it }, label = { Text("Location") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = {
                        if (pairingCode.length == 6 && tvName.isNotBlank()) {
                            onPairTv(pairingCode, tvName, tvLocation)
                            pairingCode = ""; tvName = ""; tvLocation = ""
                        }
                    },
                    modifier = Modifier.align(Alignment.End),
                ) { Text("Approve & Pair TV") }
            }
        }

        if (state.tvDevices.isNotEmpty()) {
            Text("Paired TV Displays", style = MaterialTheme.typography.titleMedium)
            state.tvDevices.forEach { tv ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(SkylarkSpacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tv.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${tv.location.ifBlank { "Office" }} • ${tv.layoutMode.name}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OutlinedButton(onClick = { onToggleTvActive(tv) }) {
                            Text(if (tv.isActive) "Revoke" else "Enable")
                        }
                    }
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(
                modifier = Modifier.padding(SkylarkSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(SkylarkSpacing.sm),
            ) {
                Text("Reports", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Download active tasks as an Excel (.xlsx) file to your Downloads folder.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = onExportExcel,
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text("Download Excel (.xlsx)")
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(
                modifier = Modifier.padding(SkylarkSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(SkylarkSpacing.sm),
            ) {
                Text("Categories", style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = catName,
                        onValueChange = { catName = it },
                        label = { Text("New category") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Button(onClick = {
                        if (catName.isNotBlank()) {
                            onAddCategory(catName, "#0E7490")
                            catName = ""
                        }
                    }) { Text("Add") }
                }
                Spacer(modifier = Modifier.height(4.dp))
                if (state.categories.isEmpty()) {
                    Text(
                        text = "No categories yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(SkylarkSpacing.sm)) {
                        state.categories.forEach { cat ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = SkylarkSpacing.md, end = SkylarkSpacing.xs, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.sm),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(parseHexColor(cat.colorHex)),
                                    )
                                    Text(
                                        text = cat.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(
                                        onClick = {
                                            editingCategory = cat
                                            editedCategoryName = cat.name
                                        },
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = "Edit category ${cat.name}",
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    IconButton(
                                        onClick = { deletingCategory = cat },
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "Delete category ${cat.name}",
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingCategory?.let { cat ->
        AlertDialog(
            onDismissRequest = { editingCategory = null },
            title = { Text("Edit Category") },
            text = {
                OutlinedTextField(
                    value = editedCategoryName,
                    onValueChange = { if (it.length <= 40) editedCategoryName = it },
                    label = { Text("Category name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = editedCategoryName.trim()
                        if (trimmed.isNotEmpty()) {
                            onUpdateCategory(cat.id, trimmed)
                            editingCategory = null
                        }
                    },
                    enabled = editedCategoryName.isNotBlank(),
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingCategory = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    deletingCategory?.let { cat ->
        AlertDialog(
            onDismissRequest = { deletingCategory = null },
            title = { Text("Delete Category") },
            text = { Text("Are you sure you want to delete \"${cat.name}\"? Existing tasks using it will keep working with no category assigned.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteCategory(cat.id)
                        deletingCategory = null
                    },
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingCategory = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

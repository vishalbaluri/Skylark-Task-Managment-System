package com.skylark.tasks.feature.shared

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.skylark.tasks.core.common.text.TaskTextFormatter
import com.skylark.tasks.core.designsystem.theme.SkylarkSpacing
import com.skylark.tasks.core.model.Category
import com.skylark.tasks.core.model.RecurrenceType
import com.skylark.tasks.core.model.Task
import com.skylark.tasks.core.model.TaskPriority
import com.skylark.tasks.core.model.TaskStatus
import com.skylark.tasks.core.model.UserProfile
import com.skylark.tasks.core.model.UserRole
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskEditorSheet(
    existingTask: Task?,
    currentUser: UserProfile,
    dateKey: String,
    categories: List<Category> = emptyList(),
    employees: List<UserProfile> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (Task) -> Unit,
    onDelete: ((String) -> Unit)? = null,
) {
    val isAdmin = currentUser.role == UserRole.ADMIN
    val isAdminAssignedReadOnlyFields = !isAdmin && existingTask != null && existingTask.createdByRole == UserRole.ADMIN

    var title by remember { mutableStateOf(TaskTextFormatter.formatTitle(existingTask?.title.orEmpty())) }
    var descriptionPoints by remember {
        val parsed = TaskTextFormatter.parseDescriptionPoints(existingTask?.description.orEmpty())
        mutableStateOf(if (parsed.isEmpty()) listOf("") else parsed)
    }
    val formattedDescription = remember(descriptionPoints) {
        TaskTextFormatter.formatPointsForStorage(descriptionPoints)
    }
    var priority by remember { mutableStateOf(existingTask?.priority ?: TaskPriority.MEDIUM) }
    var status by remember { mutableStateOf(existingTask?.status ?: TaskStatus.TODO) }
    var selectedCategoryId by remember { mutableStateOf(existingTask?.categoryId) }
    var selectedAssigneeId by remember { mutableStateOf(existingTask?.assigneeId ?: currentUser.id) }
    var recurrence by remember { mutableStateOf(existingTask?.recurrenceType ?: RecurrenceType.NONE) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var assigneeExpanded by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = SkylarkSpacing.lg, vertical = SkylarkSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(SkylarkSpacing.md),
        ) {
            Text(
                text = when {
                    existingTask == null && isAdmin -> "Create / Assign Task"
                    existingTask == null -> "New Task for Today"
                    else -> "Edit Task"
                },
                style = MaterialTheme.typography.titleLarge,
            )

            if (isAdminAssignedReadOnlyFields) {
                Text(
                    text = "Assigned by admin — you can update status below.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OutlinedTextField(
                value = title,
                onValueChange = {
                    val upper = TaskTextFormatter.formatTitle(it)
                    if (upper.length <= 80) title = upper
                    errorMsg = null
                },
                label = { Text("Title (${title.length}/80)") },
                enabled = !isAdminAssignedReadOnlyFields,
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                modifier = Modifier.fillMaxWidth(),
            )

            Column(verticalArrangement = Arrangement.spacedBy(SkylarkSpacing.xs)) {
                Text(
                    text = "Points (${formattedDescription.length}/200)",
                    style = MaterialTheme.typography.labelMedium,
                )
                descriptionPoints.forEachIndexed { index, point ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        OutlinedTextField(
                            value = point,
                            onValueChange = { input ->
                                val cleaned = input.replace("\n", " ").replace("\r", " ")
                                val candidate = descriptionPoints.toMutableList().apply { set(index, cleaned) }
                                if (TaskTextFormatter.formatPointsForStorage(candidate).length <= 200 || cleaned.length < point.length) {
                                    descriptionPoints = candidate
                                }
                            },
                            placeholder = { Text("Point ${index + 1}") },
                            enabled = !isAdminAssignedReadOnlyFields,
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        if (!isAdminAssignedReadOnlyFields && (descriptionPoints.size > 1 || point.isNotBlank())) {
                            IconButton(
                                onClick = {
                                    descriptionPoints = if (descriptionPoints.size > 1) {
                                        descriptionPoints.toMutableList().apply { removeAt(index) }
                                    } else {
                                        listOf("")
                                    }
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Remove point",
                                )
                            }
                        }
                    }
                }
                if (!isAdminAssignedReadOnlyFields && formattedDescription.length < 195) {
                    TextButton(
                        onClick = { descriptionPoints = descriptionPoints + "" },
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                        )
                        Spacer(modifier = Modifier.padding(start = 4.dp))
                        Text("Add point")
                    }
                }
            }

            if (isAdmin && employees.isNotEmpty()) {
                val selectedEmp = employees.firstOrNull { it.id == selectedAssigneeId }
                ExposedDropdownMenuBox(
                    expanded = assigneeExpanded,
                    onExpandedChange = { assigneeExpanded = !assigneeExpanded },
                ) {
                    OutlinedTextField(
                        value = TaskTextFormatter.formatTitle(selectedEmp?.displayName ?: currentUser.displayName),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Assign to") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = assigneeExpanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth(),
                    )
                    ExposedDropdownMenu(
                        expanded = assigneeExpanded,
                        onDismissRequest = { assigneeExpanded = false },
                    ) {
                        employees.filter { it.isActive }.forEach { emp ->
                            DropdownMenuItem(
                                text = {
                                    val meta = listOfNotNull(
                                        emp.designation?.takeIf { it.isNotBlank() },
                                        emp.department?.takeIf { it.isNotBlank() } ?: emp.role.name,
                                    ).joinToString(" • ")
                                    Text("${TaskTextFormatter.formatTitle(emp.displayName)} ($meta)")
                                },
                                onClick = {
                                    selectedAssigneeId = emp.id
                                    assigneeExpanded = false
                                },
                            )
                        }
                    }
                }
            }

            Text("Priority", style = MaterialTheme.typography.labelMedium)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.sm),
            ) {
                TaskPriority.entries.forEach { p ->
                    FilterChip(
                        selected = priority == p,
                        onClick = { if (!isAdminAssignedReadOnlyFields) priority = p },
                        label = { Text(p.defaultLabel) },
                    )
                }
            }

            Text("Status", style = MaterialTheme.typography.labelMedium)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.sm),
            ) {
                TaskStatus.entries.forEach { s ->
                    FilterChip(
                        selected = status == s,
                        onClick = { status = s },
                        label = { Text(s.defaultLabel) },
                    )
                }
            }

            if (categories.isNotEmpty() && !isAdminAssignedReadOnlyFields) {
                Text("Category", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.sm),
                ) {
                    FilterChip(
                        selected = selectedCategoryId == null,
                        onClick = { selectedCategoryId = null },
                        label = { Text("None") },
                    )
                    categories.filter { it.isActive }.forEach { cat ->
                        FilterChip(
                            selected = selectedCategoryId == cat.id,
                            onClick = { selectedCategoryId = cat.id },
                            label = { Text(cat.name) },
                        )
                    }
                }
            }

            if (isAdmin) {
                Text("Repeat", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.sm),
                ) {
                    RecurrenceType.entries.forEach { r ->
                        FilterChip(
                            selected = recurrence == r,
                            onClick = { recurrence = r },
                            label = { Text(r.displayLabel) },
                        )
                    }
                }
            }

            errorMsg?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.sm),
            ) {
                if (existingTask != null && onDelete != null && (isAdmin || existingTask.createdByRole == UserRole.USER)) {
                    TextButton(
                        onClick = { onDelete(existingTask.id) },
                    ) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                OutlinedButton(onClick = onDismiss) { Text("Cancel") }
                Button(onClick = {
                    if (title.isBlank()) {
                        errorMsg = "Title is required."
                        return@Button
                    }
                    val emp = employees.firstOrNull { it.id == selectedAssigneeId }
                    val cat = categories.firstOrNull { it.id == selectedCategoryId }
                    val task = Task(
                        id = existingTask?.id ?: UUID.randomUUID().toString(),
                        title = TaskTextFormatter.formatTitle(title.trim()),
                        description = TaskTextFormatter.formatPointsForStorage(descriptionPoints),
                        status = status,
                        priority = priority,
                        assigneeId = selectedAssigneeId,
                        assigneeName = TaskTextFormatter.formatTitle(emp?.displayName ?: existingTask?.assigneeName ?: currentUser.displayName),
                        assigneeAvatarColor = emp?.avatarColorHex ?: existingTask?.assigneeAvatarColor ?: currentUser.avatarColorHex,
                        createdById = existingTask?.createdById ?: currentUser.id,
                        createdByRole = existingTask?.createdByRole ?: currentUser.role,
                        categoryId = selectedCategoryId,
                        categoryName = cat?.name,
                        categoryColorHex = cat?.colorHex,
                        dateKey = existingTask?.dateKey ?: dateKey,
                        dueAtIso = existingTask?.dueAtIso,
                        completedAtIso = existingTask?.completedAtIso,
                        recurrenceType = recurrence,
                        recurrenceEndDate = existingTask?.recurrenceEndDate,
                        isArchived = existingTask?.isArchived ?: false,
                        updatedAtIso = existingTask?.updatedAtIso,
                    )
                    onSave(task)
                }) {
                    Text("Save")
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

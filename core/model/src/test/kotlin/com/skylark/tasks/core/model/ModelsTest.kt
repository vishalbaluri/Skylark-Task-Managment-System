package com.skylark.tasks.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ModelsTest {
    @Test
    fun dashboardSummary_computesCountsAndOverdue() {
        val tasks = listOf(
            Task(
                id = "1",
                title = "Done today",
                assigneeId = "u1",
                createdById = "u1",
                dateKey = "2026-12-12",
                status = TaskStatus.DONE,
            ),
            Task(
                id = "2",
                title = "Pending today",
                assigneeId = "u1",
                createdById = "a1",
                createdByRole = UserRole.ADMIN,
                dateKey = "2026-12-12",
                status = TaskStatus.IN_PROGRESS,
            ),
            Task(
                id = "3",
                title = "Overdue task",
                assigneeId = "u1",
                createdById = "u1",
                dateKey = "2026-12-10",
                status = TaskStatus.TODO,
            ),
        )
        val summary = DashboardSummary.from(tasks, todayDateKey = "2026-12-12")
        assertEquals(3, summary.total)
        assertEquals(1, summary.completed)
        assertEquals(2, summary.pending)
        assertEquals(1, summary.overdue)
    }

    @Test
    fun userProfile_extractsInitials() {
        val user = UserProfile(
            id = "u1",
            email = "arjun.mehta@skylarkembedded.com",
            displayName = "Arjun Mehta",
            role = UserRole.USER,
        )
        assertEquals("AM", user.initials)
    }

    @Test
    fun taskStatus_cyclesProperly() {
        assertEquals(TaskStatus.IN_PROGRESS, TaskStatus.TODO.next())
        assertEquals(TaskStatus.DONE, TaskStatus.IN_PROGRESS.next())
        assertEquals(TaskStatus.TODO, TaskStatus.DONE.next())
    }
}

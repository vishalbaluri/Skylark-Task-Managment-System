package com.skylark.tasks.tv.ui.dashboard

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skylark.tasks.core.designsystem.theme.SkylarkColors
import com.skylark.tasks.core.designsystem.theme.SkylarkSpacing
import com.skylark.tasks.core.designsystem.theme.parseHexColor
import com.skylark.tasks.core.model.TaskStatus
import com.skylark.tasks.core.model.TvLayoutMode
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

enum class TvTextScale(val label: String, val multiplier: Float) {
    COMPACT("Compact", 0.9f),
    MEDIUM("Medium", 1.0f),
    LARGE("Large", 1.15f),
}

data class TvDisplaySettings(
    val statusIntervalSec: Int = 10,
    val isAutoRotate: Boolean = true,
    val showTodo: Boolean = true,
    val showInProgress: Boolean = true,
    val showCompleted: Boolean = true,
    val cardsPerPage: Int = 6,
    val textScale: TvTextScale = TvTextScale.MEDIUM,
    val boardColorHex: String = "#0B1220",
    val layoutMode: TvLayoutMode = TvLayoutMode.BY_STATUS,
) {
    fun enabledStatuses(): List<TaskStatus> = buildList {
        if (showTodo) add(TaskStatus.TODO)
        if (showInProgress) add(TaskStatus.IN_PROGRESS)
        if (showCompleted) add(TaskStatus.COMPLETED)
    }.ifEmpty { listOf(TaskStatus.TODO, TaskStatus.IN_PROGRESS, TaskStatus.COMPLETED) }
}

val TV_INTERVAL_OPTIONS = listOf(5, 10, 15, 20, 30, 45, 60)
val TV_CARDS_PER_PAGE_OPTIONS = listOf(4, 6, 8)
val TV_BOARD_COLORS = listOf(
    "#0B1220" to "Slate",
    "#0A192F" to "Navy",
    "#111827" to "Charcoal",
    "#090D16" to "Midnight",
)

@Singleton
class TvDisplaySettingsStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences("skylark_tv_display_prefs", Context.MODE_PRIVATE)

    fun load(): TvDisplaySettings {
        val textScaleName = prefs.getString("text_scale", TvTextScale.MEDIUM.name) ?: TvTextScale.MEDIUM.name
        val layoutName = prefs.getString("layout_mode", TvLayoutMode.BY_STATUS.name) ?: TvLayoutMode.BY_STATUS.name
        return TvDisplaySettings(
            statusIntervalSec = prefs.getInt("status_interval_sec", 10).coerceIn(5, 60),
            isAutoRotate = prefs.getBoolean("auto_rotate", true),
            showTodo = prefs.getBoolean("show_todo", true),
            showInProgress = prefs.getBoolean("show_in_progress", true),
            showCompleted = prefs.getBoolean("show_completed", true),
            cardsPerPage = prefs.getInt("cards_per_page", 6).coerceIn(4, 8),
            textScale = runCatching { TvTextScale.valueOf(textScaleName) }.getOrDefault(TvTextScale.MEDIUM),
            boardColorHex = prefs.getString("board_color_hex", "#0B1220") ?: "#0B1220",
            layoutMode = runCatching { TvLayoutMode.valueOf(layoutName) }.getOrDefault(TvLayoutMode.BY_STATUS),
        )
    }

    fun save(settings: TvDisplaySettings) {
        prefs.edit()
            .putInt("status_interval_sec", settings.statusIntervalSec)
            .putBoolean("auto_rotate", settings.isAutoRotate)
            .putBoolean("show_todo", settings.showTodo)
            .putBoolean("show_in_progress", settings.showInProgress)
            .putBoolean("show_completed", settings.showCompleted)
            .putInt("cards_per_page", settings.cardsPerPage)
            .putString("text_scale", settings.textScale.name)
            .putString("board_color_hex", settings.boardColorHex)
            .putString("layout_mode", settings.layoutMode.name)
            .apply()
    }
}

@Composable
fun TvSettingsScreen(
    settings: TvDisplaySettings,
    onUpdateSettings: (TvDisplaySettings) -> Unit,
    onResetDefault: () -> Unit,
    onClose: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(parseHexColor(settings.boardColorHex, SkylarkColors.DarkBackground))
            .padding(horizontal = SkylarkSpacing.tvOverscanH, vertical = SkylarkSpacing.tvOverscanV)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(SkylarkSpacing.lg),
    ) {
        // Header bar (matches reference DISPLAY SETTINGS layout)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = "DISPLAY SETTINGS",
                    color = Color.White,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                )
                Text(
                    text = "Configure status rotation timing, visible statuses, and board appearance",
                    color = Color(0xFF94A3B8),
                    fontSize = 15.sp,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.md)) {
                OutlinedButton(onClick = onResetDefault) {
                    Text("RESET TO DEFAULT", color = Color(0xFFFBBF24), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = onClose,
                    colors = ButtonDefaults.buttonColors(containerColor = SkylarkColors.StatusInProgress),
                ) {
                    Text("Close", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // TIMING & DENSITY STEPPERS
        Text(
            text = "TIMING & DENSITY",
            color = SkylarkColors.TealSecondaryDark,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.md),
        ) {
            TvStepperCard(
                label = "Status Switch Interval",
                valueText = "Secs ${settings.statusIntervalSec}",
                onPrev = {
                    val idx = TV_INTERVAL_OPTIONS.indexOf(settings.statusIntervalSec).let { if (it <= 0) TV_INTERVAL_OPTIONS.lastIndex else it - 1 }
                    onUpdateSettings(settings.copy(statusIntervalSec = TV_INTERVAL_OPTIONS[idx]))
                },
                onNext = {
                    val idx = (TV_INTERVAL_OPTIONS.indexOf(settings.statusIntervalSec) + 1) % TV_INTERVAL_OPTIONS.size
                    onUpdateSettings(settings.copy(statusIntervalSec = TV_INTERVAL_OPTIONS[idx]))
                },
                modifier = Modifier.weight(1f),
            )
            TvStepperCard(
                label = "Tasks Per Screen",
                valueText = "${settings.cardsPerPage} Cards",
                onPrev = {
                    val idx = TV_CARDS_PER_PAGE_OPTIONS.indexOf(settings.cardsPerPage).let { if (it <= 0) TV_CARDS_PER_PAGE_OPTIONS.lastIndex else it - 1 }
                    onUpdateSettings(settings.copy(cardsPerPage = TV_CARDS_PER_PAGE_OPTIONS[idx]))
                },
                onNext = {
                    val idx = (TV_CARDS_PER_PAGE_OPTIONS.indexOf(settings.cardsPerPage) + 1) % TV_CARDS_PER_PAGE_OPTIONS.size
                    onUpdateSettings(settings.copy(cardsPerPage = TV_CARDS_PER_PAGE_OPTIONS[idx]))
                },
                modifier = Modifier.weight(1f),
            )
            TvStepperCard(
                label = "Text Size",
                valueText = settings.textScale.label,
                onPrev = {
                    val entries = TvTextScale.entries
                    val idx = (entries.indexOf(settings.textScale) - 1 + entries.size) % entries.size
                    onUpdateSettings(settings.copy(textScale = entries[idx]))
                },
                onNext = {
                    val entries = TvTextScale.entries
                    val idx = (entries.indexOf(settings.textScale) + 1) % entries.size
                    onUpdateSettings(settings.copy(textScale = entries[idx]))
                },
                modifier = Modifier.weight(1f),
            )
            Surface(
                color = SkylarkColors.DarkSurface,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Auto-Rotate", color = Color(0xFF94A3B8), fontSize = 14.sp)
                    Switch(
                        checked = settings.isAutoRotate,
                        onCheckedChange = { onUpdateSettings(settings.copy(isAutoRotate = it)) },
                    )
                }
            }
        }

        // VISIBLE STATUSES
        Text(
            text = "VISIBLE STATUSES",
            color = SkylarkColors.TealSecondaryDark,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.md),
        ) {
            TvToggleCard(
                title = "TO DO",
                checked = settings.showTodo,
                onCheckedChange = { next ->
                    if (next || settings.showInProgress || settings.showCompleted) {
                        onUpdateSettings(settings.copy(showTodo = next))
                    }
                },
                modifier = Modifier.weight(1f),
            )
            TvToggleCard(
                title = "IN PROGRESS",
                checked = settings.showInProgress,
                onCheckedChange = { next ->
                    if (next || settings.showTodo || settings.showCompleted) {
                        onUpdateSettings(settings.copy(showInProgress = next))
                    }
                },
                modifier = Modifier.weight(1f),
            )
            TvToggleCard(
                title = "DONE / COMPLETED",
                checked = settings.showCompleted,
                onCheckedChange = { next ->
                    if (next || settings.showTodo || settings.showInProgress) {
                        onUpdateSettings(settings.copy(showCompleted = next))
                    }
                },
                modifier = Modifier.weight(1f),
            )
        }

        // BOARD COLOURS
        Text(
            text = "BOARD BACKGROUND",
            color = SkylarkColors.TealSecondaryDark,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
        )
        Surface(
            color = SkylarkColors.DarkSurface,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SkylarkSpacing.lg),
            ) {
                Text("Board background", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                TV_BOARD_COLORS.forEach { (hex, name) ->
                    val selected = settings.boardColorHex.equals(hex, ignoreCase = true)
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) SkylarkColors.DarkSurfaceVariant else Color.Transparent)
                            .clickable { onUpdateSettings(settings.copy(boardColorHex = hex)) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(parseHexColor(hex))
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) Color.White else Color(0xFF475569),
                                    shape = CircleShape,
                                ),
                        )
                        Text(name, color = Color.White, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun TvStepperCard(
    label: String,
    valueText: String,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = SkylarkColors.DarkSurface,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(label, color = Color(0xFF94A3B8), fontSize = 14.sp)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onPrev,
                    colors = ButtonDefaults.buttonColors(containerColor = SkylarkColors.DarkSurfaceVariant),
                ) {
                    Text("◀", fontSize = 14.sp)
                }
                Text(valueText, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Button(
                    onClick = onNext,
                    colors = ButtonDefaults.buttonColors(containerColor = SkylarkColors.DarkSurfaceVariant),
                ) {
                    Text("▶", fontSize = 14.sp)
                }
            }
        }
    }
}

@Composable
private fun TvToggleCard(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = SkylarkColors.DarkSurface,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

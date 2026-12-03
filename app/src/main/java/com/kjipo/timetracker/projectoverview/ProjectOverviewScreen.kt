package com.kjipo.timetracker.projectoverview

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.kjipo.timetracker.database.Project
import com.kjipo.timetracker.formatDuration
import com.kjipo.timetracker.reports.TaskReportData
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

private val dateDisplayFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectOverviewScreen(model: ProjectOverviewModel) {
    val uiState by model.uiState.collectAsState()

    var showStartDatePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }

    if (showStartDatePicker) {
        DatePickerModal(
            initialDate = uiState.startDate,
            onDateSelected = { date ->
                val currentEnd = uiState.endDate
                model.setStartDate(date)
                if (currentEnd != null && date.isAfter(currentEnd)) {
                    model.setEndDate(date)
                }
            },
            onDismiss = { showStartDatePicker = false }
        )
    }

    if (showEndDatePicker) {
        DatePickerModal(
            initialDate = uiState.endDate,
            onDateSelected = { date ->
                val currentStart = uiState.startDate
                model.setEndDate(date)
                if (currentStart != null && date.isBefore(currentStart)) {
                    model.setStartDate(date)
                }
            },
            onDismiss = { showEndDatePicker = false }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Project overview") })
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .padding(paddingValues)
                .padding(16.dp)
                .fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                ProjectDropdown(
                    projects = uiState.projects,
                    selectedProject = uiState.selectedProject,
                    onProjectSelected = { projectId -> model.selectProject(projectId) }
                )
            }

            if (uiState.selectedProjectId != null) {
                item {
                    DateRangeSection(
                        startDate = uiState.startDate,
                        endDate = uiState.endDate,
                        onStartDateClick = { showStartDatePicker = true },
                        onEndDateClick = { showEndDatePicker = true }
                    )
                }

                if (uiState.hasData && uiState.startDate != null && uiState.endDate != null) {
                    item {
                        ActivityHeatmap(
                            startDate = uiState.startDate!!,
                            endDate = uiState.endDate!!,
                            activityData = uiState.activityData
                        )
                    }

                    item {
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Total: ${formatDuration(uiState.totalDuration)}",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    items(uiState.tasks) { task ->
                        TaskRow(task = task)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProjectDropdown(
    projects: List<Project>,
    selectedProject: Project?,
    onProjectSelected: (Long) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it }
    ) {
        OutlinedTextField(
            value = selectedProject?.title ?: "Select a project",
            onValueChange = {},
            readOnly = true,
            label = { Text("Project") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor()
        )

        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            projects.forEach { project ->
                DropdownMenuItem(
                    text = { Text(project.title) },
                    onClick = {
                        onProjectSelected(project.projectId)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun DateRangeSection(
    startDate: LocalDate?,
    endDate: LocalDate?,
    onStartDateClick: () -> Unit,
    onEndDateClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        DateField(label = "Start date", date = startDate, onClick = onStartDateClick)
        DateField(label = "End date", date = endDate, onClick = onEndDateClick)
    }
}

@Composable
private fun DateField(label: String, date: LocalDate?, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = date?.format(dateDisplayFormatter) ?: "Not set",
            style = MaterialTheme.typography.bodyLarge
        )
    }
}

@Composable
private fun ActivityHeatmap(
    startDate: LocalDate,
    endDate: LocalDate,
    activityData: Map<LocalDate, Duration>
) {
    val cellSize = 14.dp
    val cellSpacing = 2.dp

    val firstMonday = startDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val lastSunday = endDate.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))

    val weeks = mutableListOf<List<LocalDate>>()
    var weekStart = firstMonday
    while (!weekStart.isAfter(lastSunday)) {
        weeks.add((0..6).map { weekStart.plusDays(it.toLong()) })
        weekStart = weekStart.plusWeeks(1)
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val surfaceVariantColor = MaterialTheme.colorScheme.surfaceVariant

    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(cellSpacing)
    ) {
        weeks.forEach { week ->
            Column(verticalArrangement = Arrangement.spacedBy(cellSpacing)) {
                week.forEach { day ->
                    val isInRange = !day.isBefore(startDate) && !day.isAfter(endDate)
                    val duration = if (isInRange) activityData[day] ?: Duration.ZERO else null
                    val cellColor = when {
                        !isInRange -> surfaceVariantColor.copy(alpha = 0.3f)
                        duration == null || duration == Duration.ZERO -> surfaceVariantColor
                        duration < Duration.ofHours(1) -> primaryColor.copy(alpha = 0.3f)
                        duration < Duration.ofHours(2) -> primaryColor.copy(alpha = 0.5f)
                        duration < Duration.ofHours(4) -> primaryColor.copy(alpha = 0.75f)
                        else -> primaryColor
                    }
                    Box(
                        modifier = Modifier
                            .size(cellSize)
                            .clip(RoundedCornerShape(2.dp))
                            .background(cellColor)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskRow(task: TaskReportData) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = task.taskTitle,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = formatDuration(task.totalDuration),
                style = MaterialTheme.typography.bodyLarge
            )
        }
        if (task.tags.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                task.tags.forEach { tag ->
                    SuggestionChip(
                        onClick = {},
                        label = { Text(tag, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatePickerModal(
    initialDate: LocalDate?,
    onDateSelected: (LocalDate) -> Unit,
    onDismiss: () -> Unit
) {
    val initialMillis = initialDate?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli()
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                datePickerState.selectedDateMillis?.let { millis ->
                    val date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                    onDateSelected(date)
                }
                onDismiss()
            }) {
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    ) {
        DatePicker(state = datePickerState)
    }
}

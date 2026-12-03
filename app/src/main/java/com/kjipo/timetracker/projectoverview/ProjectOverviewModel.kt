package com.kjipo.timetracker.projectoverview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kjipo.timetracker.database.Project
import com.kjipo.timetracker.database.TaskRepository
import com.kjipo.timetracker.reports.TaskReportData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class ProjectOverviewUiState(
    val projects: List<Project> = emptyList(),
    val selectedProjectId: Long? = null,
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
    val activityData: Map<LocalDate, Duration> = emptyMap(),
    val tasks: List<TaskReportData> = emptyList(),
    val totalDuration: Duration = Duration.ZERO,
    val hasData: Boolean = false
) {
    val selectedProject: Project?
        get() = projects.find { it.projectId == selectedProjectId }
}

class ProjectOverviewModel(private val taskRepository: TaskRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(ProjectOverviewUiState())
    val uiState: StateFlow<ProjectOverviewUiState> = _uiState.asStateFlow()

    init {
        loadProjects()
    }

    private fun loadProjects() {
        viewModelScope.launch {
            val projects = taskRepository.getProjects()
            _uiState.update { it.copy(projects = projects) }
        }
    }

    fun selectProject(projectId: Long) {
        viewModelScope.launch {
            val projectWithEntries = taskRepository.getProjectWithTimeEntries(projectId) ?: return@launch

            val zoneId = ZoneId.systemDefault()
            var minDate: LocalDate? = null
            var maxDate: LocalDate? = null

            projectWithEntries.taskEntries.forEach { taskWithEntries ->
                taskWithEntries.timeEntries.forEach { entry ->
                    val entryDate = entry.start.atZone(zoneId).toLocalDate()
                    minDate = minDate?.let { if (entryDate.isBefore(it)) entryDate else it } ?: entryDate
                    val stopDate = (entry.stop ?: Instant.now()).atZone(zoneId).toLocalDate()
                    maxDate = maxDate?.let { if (stopDate.isAfter(it)) stopDate else it } ?: stopDate
                }
                taskWithEntries.timeEntriesDay.forEach { day ->
                    minDate = minDate?.let { if (day.date.isBefore(it)) day.date else it } ?: day.date
                    maxDate = maxDate?.let { if (day.date.isAfter(it)) day.date else it } ?: day.date
                }
            }

            val start = minDate
            val end = maxDate

            _uiState.update {
                it.copy(
                    selectedProjectId = projectId,
                    startDate = start,
                    endDate = end,
                    hasData = false
                )
            }

            if (start != null && end != null) {
                loadProjectData(projectId, start, end)
            }
        }
    }

    fun setStartDate(date: LocalDate) {
        val state = _uiState.value
        _uiState.update { it.copy(startDate = date, hasData = false) }
        val endDate = state.endDate
        if (endDate != null && !date.isAfter(endDate) && state.selectedProjectId != null) {
            loadProjectData(state.selectedProjectId, date, endDate)
        }
    }

    fun setEndDate(date: LocalDate) {
        val state = _uiState.value
        _uiState.update { it.copy(endDate = date, hasData = false) }
        val startDate = state.startDate
        if (startDate != null && !date.isBefore(startDate) && state.selectedProjectId != null) {
            loadProjectData(state.selectedProjectId, startDate, date)
        }
    }

    private fun loadProjectData(projectId: Long, startDate: LocalDate, endDate: LocalDate) {
        viewModelScope.launch {
            val zoneId = ZoneId.systemDefault()
            val rangeStart = startDate.atStartOfDay(zoneId).toInstant()
            val rangeEnd = endDate.plusDays(1).atStartOfDay(zoneId).toInstant()

            val projectWithEntries = taskRepository.getProjectWithTimeEntries(projectId) ?: return@launch

            val activityMap = mutableMapOf<LocalDate, Duration>()
            var current = startDate
            while (!current.isAfter(endDate)) {
                activityMap[current] = Duration.ZERO
                current = current.plusDays(1)
            }

            val taskReports = mutableListOf<TaskReportData>()

            projectWithEntries.taskEntries.forEach { taskWithEntries ->
                var taskDuration = Duration.ZERO

                taskWithEntries.timeEntries.forEach { entry ->
                    val clampedStart = if (entry.start.isBefore(rangeStart)) rangeStart else entry.start
                    val stop = entry.stop ?: Instant.now()
                    val clampedEnd = if (stop.isAfter(rangeEnd)) rangeEnd else stop
                    if (clampedEnd.isAfter(clampedStart)) {
                        taskDuration += Duration.between(clampedStart, clampedEnd)
                        distributeEntryToDays(clampedStart, clampedEnd, startDate, endDate, zoneId, activityMap)
                    }
                }

                taskWithEntries.timeEntriesDay.forEach { day ->
                    if (!day.date.isBefore(startDate) && !day.date.isAfter(endDate)) {
                        taskDuration += day.duration
                        activityMap[day.date] = (activityMap[day.date] ?: Duration.ZERO) + day.duration
                    }
                }

                if (taskDuration > Duration.ZERO) {
                    taskReports.add(
                        TaskReportData(
                            taskTitle = taskWithEntries.task.title,
                            totalDuration = taskDuration,
                            tags = taskWithEntries.tags.map { it.title }
                        )
                    )
                }
            }

            val totalDuration = taskReports.fold(Duration.ZERO) { acc, t -> acc + t.totalDuration }

            _uiState.update {
                it.copy(
                    activityData = activityMap,
                    tasks = taskReports.sortedByDescending { it.totalDuration },
                    totalDuration = totalDuration,
                    hasData = true
                )
            }
        }
    }

    private fun distributeEntryToDays(
        clampedStart: Instant,
        clampedEnd: Instant,
        startDate: LocalDate,
        endDate: LocalDate,
        zoneId: ZoneId,
        activityMap: MutableMap<LocalDate, Duration>
    ) {
        var dayDate = clampedStart.atZone(zoneId).toLocalDate()
        val endDay = clampedEnd.atZone(zoneId).toLocalDate()
        while (!dayDate.isAfter(endDay)) {
            if (!dayDate.isBefore(startDate) && !dayDate.isAfter(endDate)) {
                val dayStart = dayDate.atStartOfDay(zoneId).toInstant()
                val dayEnd = dayDate.plusDays(1).atStartOfDay(zoneId).toInstant()
                val dayClampedStart = if (clampedStart.isBefore(dayStart)) dayStart else clampedStart
                val dayClampedEnd = if (clampedEnd.isAfter(dayEnd)) dayEnd else clampedEnd
                if (dayClampedEnd.isAfter(dayClampedStart)) {
                    activityMap[dayDate] = (activityMap[dayDate] ?: Duration.ZERO) +
                            Duration.between(dayClampedStart, dayClampedEnd)
                }
            }
            dayDate = dayDate.plusDays(1)
        }
    }

    companion object {
        fun provideFactory(taskRepository: TaskRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return ProjectOverviewModel(taskRepository) as T
                }
            }
    }
}

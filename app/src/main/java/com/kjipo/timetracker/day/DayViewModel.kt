package com.kjipo.timetracker.day

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kjipo.timetracker.database.Task
import com.kjipo.timetracker.database.TaskRepository
import com.kjipo.timetracker.database.TaskWithTimeEntries
import com.kjipo.timetracker.database.TimeEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

class DayModel(private val taskRepository: TaskRepository) : ViewModel() {

    private val selectedDate = MutableStateFlow(LocalDate.now())
    // Remove tasks MutableStateFlow as we will rely on the Flow from repository
    // private val tasks = MutableStateFlow<List<TaskWithTimeEntries>>(emptyList())

    val uiState = combine(
        selectedDate,
        taskRepository.getAllTasksWithTimeEntriesFlow()
    ) { date, tasks ->
        val zoneId = ZoneId.systemDefault()
        val startOfDay = date.atStartOfDay(zoneId).toInstant()
        val endOfDay = date.plusDays(1).atStartOfDay(zoneId).toInstant()

        val tasksForDay = tasks.mapNotNull { task ->
            val entriesForDay = task.timeEntries.filter { entry ->
                // Check if entry overlaps with the day
                val entryStart = entry.start
                val entryEnd = entry.stop

                entryStart.isBefore(endOfDay) && (entryEnd == null || entryEnd.isAfter(startOfDay))
            }

            if (entriesForDay.isNotEmpty()) {
                task.copy(timeEntries = entriesForDay)
            } else {
                null
            }
        }
        val totalMinutes = computeTotalMinutesForDay(
            tasksForDay.flatMap { it.timeEntries },
            startOfDay,
            endOfDay
        )

        DayUiState(date, tasksForDay, tasks.map { it.task }, totalMinutes)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        DayUiState(LocalDate.now(), emptyList(), emptyList(), 0L)
    )

    fun goToPreviousDay() {
        selectedDate.value = selectedDate.value.minusDays(1)
    }

    fun goToNextDay() {
        selectedDate.value = selectedDate.value.plusDays(1)
    }

    fun addTimeEntry(taskId: Long, start: Instant, stop: Instant?) {
        viewModelScope.launch {
            taskRepository.addTimeEntry(TimeEntry(taskId = taskId, start = start, stop = stop))
        }
    }

    companion object {
        fun computeTotalMinutesForDay(
            entries: List<TimeEntry>,
            startOfDay: Instant,
            endOfDay: Instant,
            now: Instant = Instant.now()
        ): Long {
            return entries.sumOf { entry ->
                val effectiveStart = if (entry.start.isBefore(startOfDay)) startOfDay else entry.start
                val effectiveEnd = entry.stop?.let { if (it.isAfter(endOfDay)) endOfDay else it }
                    ?: if (now.isAfter(endOfDay)) endOfDay else now
                ChronoUnit.MINUTES.between(effectiveStart, effectiveEnd).coerceAtLeast(0)
            }
        }

        fun provideFactory(
            taskRepository: TaskRepository
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return DayModel(taskRepository) as T
                }
            }
    }
}

data class DayUiState(
    val date: LocalDate,
    val tasks: List<TaskWithTimeEntries>,
    val allTasks: List<Task>,
    val totalMinutesForDay: Long = 0L
)

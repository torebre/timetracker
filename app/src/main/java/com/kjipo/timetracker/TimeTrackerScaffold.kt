package com.kjipo.timetracker

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.*
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.kjipo.timetracker.export.ExportScreen
import com.kjipo.timetracker.projectoverview.ProjectOverviewModel
import com.kjipo.timetracker.projectoverview.ProjectOverviewScreen
import com.kjipo.timetracker.reports.ProjectReportModel
import com.kjipo.timetracker.reports.ProjectReportScreen
import com.kjipo.timetracker.reports.ReportScreen
import com.kjipo.timetracker.reports.ReportsModel
import com.kjipo.timetracker.reports.SprintReportModel
import com.kjipo.timetracker.reports.SprintReportScreen
import com.kjipo.timetracker.sprints.SprintsViewModel
import com.kjipo.timetracker.sprints.SprintsScreen
import com.kjipo.timetracker.sprints.SprintEditScreen
import com.kjipo.timetracker.taskmarkelementlistscreen.TaskMarkerModel
import com.kjipo.timetracker.taskmarkelementlistscreen.TagListScreen
import com.kjipo.timetracker.tagscreen.ProjectScreen
import com.kjipo.timetracker.tagscreen.TaskMarkElementScreen
import com.kjipo.timetracker.tagscreen.TagScreenModel
import com.kjipo.timetracker.tagscreen.TaskMarkUiElement
import com.kjipo.timetracker.tasklist.SortOrder
import com.kjipo.timetracker.tasklist.TaskList
import com.kjipo.timetracker.tasklist.TaskListModel
import com.kjipo.timetracker.taskscreen.TaskScreen
import com.kjipo.timetracker.taskscreen.TaskScreenModel
import com.kjipo.timetracker.timeentryscreen.TimeEntryEditUiState
import com.kjipo.timetracker.timeentryscreen.TimeEntryScreen
import com.kjipo.timetracker.weekoverview.WeekOverviewScreen
import com.kjipo.timetracker.weekoverview.WeekOverviewViewModel
import com.kjipo.timetracker.weekview.WeekViewModel
import com.kjipo.timetracker.database.DayType
import com.kjipo.timetracker.day.DayModel
import com.kjipo.timetracker.day.DayScreen
import com.kjipo.timetracker.weekview.WeekViewScreen
import com.kjipo.timetracker.backup.BackupExportScreen
import com.kjipo.timetracker.backup.BackupRestoreScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import timber.log.Timber


@Composable
fun TimeTrackerScaffold(
    appState: TimeTrackerAppState,
    appContainer: AppContainer
) {
    val sprintsViewModel: SprintsViewModel = viewModel(
        factory = SprintsViewModel.provideFactory(appContainer.taskRepository)
    )
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val drawerItems = listOf(
        Screens.PROJECTS,
        Screens.TAGS,
        Screens.REPORTS,
        Screens.SPRINT_REPORT,
        Screens.PROJECT_REPORT,
        Screens.PROJECT_OVERVIEW,
        Screens.WEEK_OVERVIEW,
        Screens.SPRINTS,
        Screens.EXPORT,
        Screens.BACKUP_EXPORT,
        Screens.BACKUP_RESTORE
    )
    val scope = rememberCoroutineScope()
    val selectedItem = remember { mutableStateOf(drawerItems[0]) }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            SetupModalDrawer(
                drawerItems,
                selectedItem,
                scope,
                drawerState,
                appState,
                appContainer,
                sprintsViewModel
            )
        })
    {
        MainContentScaffold(appState, appContainer, sprintsViewModel)
    }
}

@Composable
private fun SetupModalDrawer(
    drawerItems: List<Screens>,
    selectedItem: MutableState<Screens>,
    scope: CoroutineScope,
    drawerState: DrawerState,
    appState: TimeTrackerAppState,
    appContainer: AppContainer,
    sprintsViewModel: SprintsViewModel
) {
    val context = LocalContext.current
    var showConfirmationDialog by remember { mutableStateOf(false) }
    var confirmationDialogTitle by remember { mutableStateOf("") }
    var confirmationDialogMessage by remember { mutableStateOf("") }
    var onConfirmAction by remember { mutableStateOf<() -> Unit>({}) }

    if (showConfirmationDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmationDialog = false },
            title = { Text(confirmationDialogTitle) },
            text = { Text(confirmationDialogMessage) },
            confirmButton = {
                TextButton(onClick = {
                    onConfirmAction()
                    showConfirmationDialog = false
                }) {
                    Text(stringResource(R.string.confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmationDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    ModalDrawerSheet {
        drawerItems.forEach { drawerItem ->
            NavigationDrawerItem(label = {
                val resourceId = context.resources.getIdentifier(
                    drawerItem.name.lowercase(),
                    "string",
                    context.packageName
                )
                if (resourceId != 0) {
                    Text(stringResource(resourceId))
                } else {
                    Text(drawerItem.name)
                }
            },
                selected = drawerItem == selectedItem.value,
                onClick = {
                    scope.launch {
                        drawerState.close()
                        selectedItem.value = drawerItem
                        appState.navigateToScreen(drawerItem.name)
                    }
                })
        }

        NavigationDrawerItem(label = {
            Text(stringResource(R.string.setup_test_data))
        },
            selected = false,
            onClick = {
                confirmationDialogTitle = context.getString(R.string.confirmation_title)
                confirmationDialogMessage = context.getString(R.string.setup_test_data_confirmation_message)
                onConfirmAction = {
                    scope.launch(Dispatchers.IO) {
                        appContainer.appDatabase.clearAllTables()
                        // Re-insert default day types as clearAllTables() wipes them out
                        // and they are needed for foreign key constraints in Sprints
                        appContainer.appDatabase.sprintDao()
                            .insertDayType(DayType(title = "Public holiday", workingHours = 0.0))
                        appContainer.appDatabase.sprintDao()
                            .insertDayType(DayType(title = "Half day", workingHours = 3.75))

                        addTestData(appContainer.appDatabase)
                        sprintsViewModel.refreshDayTypes()
                    }
                }
                showConfirmationDialog = true
            })

        NavigationDrawerItem(label = {
            Text(stringResource(R.string.clear_database))
        },
            selected = false,
            onClick = {
                confirmationDialogTitle = context.getString(R.string.confirmation_title)
                confirmationDialogMessage = context.getString(R.string.clear_database_confirmation_message)
                onConfirmAction = {
                    scope.launch(Dispatchers.IO) {
                        appContainer.appDatabase.clearAllTables()
                        sprintsViewModel.refreshDayTypes()
                    }
                }
                showConfirmationDialog = true
            })
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainContentScaffold(
    appState: TimeTrackerAppState,
    appContainer: AppContainer,
    sprintsViewModel: SprintsViewModel
) {
    val sheetState = rememberModalBottomSheetState()
    val scope = rememberCoroutineScope()
    var showBottomSheet by remember { mutableStateOf(false) }

    var showTagSelection by remember { mutableStateOf(false) }

    val taskListModel: TaskListModel = viewModel(
        factory = TaskListModel.provideFactory(
            appContainer.taskRepository
        )
    )

    val reportsModel: ReportsModel = viewModel(
        factory = ReportsModel.provideFactory(appContainer.taskRepository)
    )

    val dayModel: DayModel = viewModel(
        factory = DayModel.provideFactory(appContainer.taskRepository)
    )

    val sprintReportModel: SprintReportModel = viewModel(
        factory = SprintReportModel.provideFactory(
            appContainer.taskRepository,
            appContainer.appDatabase.sprintDao()
        )
    )

    val projectReportModel: ProjectReportModel = viewModel(
        factory = ProjectReportModel.provideFactory(appContainer.taskRepository)
    )

    val projectOverviewModel: ProjectOverviewModel = viewModel(
        factory = ProjectOverviewModel.provideFactory(appContainer.taskRepository)
    )

    val weekViewModel: WeekViewModel = viewModel(
        factory = WeekViewModel.provideFactory(appContainer.taskRepository)
    )

    val weekOverviewViewModel: WeekOverviewViewModel = viewModel(
        factory = WeekOverviewViewModel.provideFactory(appContainer.taskRepository)
    )

    Scaffold(
        topBar = {
            if (appState.screenShowing.value in setOf(Screens.TASKS, Screens.REPORTS)) {
                TopAppBar(title = {},
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        titleContentColor = MaterialTheme.colorScheme.primary
                    ), actions = {
                        if (appState.screenShowing.value == Screens.TASKS) {
                            IconButton(onClick = {
                                showBottomSheet = true
                            }) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = stringResource(R.string.search)
                                )
                            }
                        } else if (appState.screenShowing.value == Screens.REPORTS) {
                            Button(onClick = {
                                showTagSelection = true
                            }) { Text(stringResource(R.string.tags)) }
                        }
                    })
            }
        },
        bottomBar = {
            TimeTrackerBottomBar(appState.screenShowing.value, appState::navigateToScreen)
        },
        floatingActionButton = {
            AddTaskButton(appState.screenShowing,
                {
                    appState.navigateToScreen("${Screens.TASK.name}/0")
                },
                {
                    appState.navigateToScreen("${Screens.TAG.name}/0")
                },
                {
                    appState.navigateToScreen("${Screens.PROJECT.name}/0")
                },
//                {
//                    appState.navigateToScreen("${Screens.TIME_ENTRY_EDIT.name}/0")
//                }
            )
        }
    ) { paddingValues ->
        SetupNavHost(
            appState,
            paddingValues,
            appContainer,
            taskListModel,
            reportsModel,
            dayModel,
            sprintReportModel,
            projectReportModel,
            projectOverviewModel,
            sprintsViewModel,
            weekViewModel,
            weekOverviewViewModel
        )

        if (showTagSelection) {
            // TODO

        }

        if (showBottomSheet) {
            val uiState = taskListModel.uiState.collectAsStateWithLifecycle()

            ModalBottomSheet(onDismissRequest = {
                showBottomSheet = false
            }, sheetState = sheetState) {
                TaskListBottomSheetContent(
                    availableFilters = uiState.value.availableFilters,
                    initialSelectedFilters = uiState.value.selectedFilters,
                    initialFilterClosed = uiState.value.filterClosed,
                    searchQuery = uiState.value.searchQuery,
                    onApplyFilter = { filters, filterClosed ->
                        taskListModel.updateFilter(filters, filterClosed)
                    },
                    onSetSortOrder = { sortOrder ->
                        taskListModel.setSortOrder(sortOrder)
                        scope.launch { sheetState.hide() }.invokeOnCompletion {
                            if (!sheetState.isVisible) {
                                showBottomSheet = false
                            }
                        }
                    },
                    onUpdateSearchQuery = { query ->
                        taskListModel.updateSearchQuery(query)
                    }
                )
            }
        }
    }

}

@Composable
private fun SetupNavHost(
    appState: TimeTrackerAppState,
    paddingValues: PaddingValues,
    appContainer: AppContainer,
    taskListModel: TaskListModel,
    reportsModel: ReportsModel,
    dayModel: DayModel,
    sprintReportModel: SprintReportModel,
    projectReportModel: ProjectReportModel,
    projectOverviewModel: ProjectOverviewModel,
    sprintsViewModel: SprintsViewModel,
    weekViewModel: WeekViewModel,
    weekOverviewViewModel: WeekOverviewViewModel
) {
    NavHost(
        navController = appState.navController,
        startDestination = Screens.TASKS.name,
        modifier = Modifier.padding(paddingValues)
    ) {
        composable(Screens.TASKS.name) {
            GoToTasksScreen(appContainer, appState, taskListModel)
        }

        composable(Screens.REPORTS.name) {
            ReportScreen(reportsModel)
        }

        composable(Screens.SPRINT_REPORT.name) {
            SprintReportScreen(sprintReportModel) { taskId ->
                appState.navigateToScreen("${Screens.TASK.name}/$taskId")
            }
        }

        composable(Screens.PROJECT_REPORT.name) {
            ProjectReportScreen(projectReportModel)
        }

        composable(Screens.PROJECT_OVERVIEW.name) {
            ProjectOverviewScreen(projectOverviewModel)
        }

        composable(Screens.SPRINTS.name) {
            SprintsScreen(
                viewModel = sprintsViewModel,
                onAddSprint = {
                    sprintsViewModel.startCreatingSprint()
                    appState.navigateToScreen(Screens.SPRINT_EDIT.name)
                },
                onEditSprint = { sprint ->
                    sprintsViewModel.startEditingSprint(sprint)
                    appState.navigateToScreen(Screens.SPRINT_EDIT.name)
                }
            )
        }

        composable(Screens.SPRINT_EDIT.name) {
            SprintEditScreen(
                viewModel = sprintsViewModel,
                onBack = { appState.navController.popBackStack() }
            )
        }

        composable(Screens.DAY.name) {
            DayScreen(dayModel) { taskId ->
                appState.navigateToScreen("${Screens.TASK.name}/$taskId")
            }
        }

        composable(Screens.WEEKVIEW.name) {
            WeekViewScreen(weekViewModel)
        }

        composable(Screens.WEEK_OVERVIEW.name) {
            WeekOverviewScreen(weekOverviewViewModel)
        }

        composable(
            "${Screens.TASK.name}/{taskId}",
            arguments = listOf(navArgument("taskId") {
                type = NavType.LongType
            })
        ) { navBackStackEntry ->
            GoToTaskScreen(navBackStackEntry, appContainer, appState)
        }

        composable(
            "${Screens.TIME_ENTRY_EDIT.name}/{timeEntryId}",
            arguments = listOf(navArgument("timeEntryId") {
                type = NavType.LongType
            })
        ) { navBackStackEntry ->
            GoToTimeEntryScreen(navBackStackEntry, appContainer, appState)
        }

        composable(Screens.TAGS.name) {
            GoToTaskMarkersList(true, appContainer, appState)
        }

        composable(Screens.PROJECTS.name) {
            GoToTaskMarkersList(false, appContainer, appState)
        }

        composable(
            "${Screens.TAG.name}/{tagId}",
            arguments = listOf(navArgument("tagId") {
                type = NavType.LongType
            })
        ) { navBackStackEntry ->
            GoToTaskMarkerScreen(
                appContainer,
                true,
                navBackStackEntry.arguments?.getLong("tagId"),
                appState
            )
        }

        composable(
            "${Screens.PROJECT.name}/{projectId}",
            arguments = listOf(navArgument("projectId") {
                type = NavType.LongType
            })
        ) { navBackStackEntry ->
            GoToTaskMarkerScreen(
                appContainer,
                false,
                navBackStackEntry.arguments?.getLong("projectId"),
                appState
            )
        }

        composable(Screens.EXPORT.name) {
            ExportScreen(appContainer.taskRepository)
        }

        composable(Screens.BACKUP_EXPORT.name) {
            BackupExportScreen(appContainer.appDatabase)
        }

        composable(Screens.BACKUP_RESTORE.name) {
            BackupRestoreScreen(appContainer.appDatabase) {
                appState.navigateToScreen(Screens.TASKS.name)
            }
        }
    }
}

@Composable
private fun GoToTaskMarkerScreen(
    appContainer: AppContainer,
    isTag: Boolean,
    elementId: Long?,
    appState: TimeTrackerAppState
) {
    val taskMarkerModel: TagScreenModel = viewModel(
        factory = TagScreenModel.provideFactory(
            isTag,
            appContainer.taskRepository
        )
    )

    elementId?.let {
        taskMarkerModel.setCurrentTag(it)
    }

    if (isTag) {
        TaskMarkElementScreen(taskMarkerModel, navigateToElementList = {
            appState.navigateToScreen(Screens.TAGS.name)
        })
    } else {
        ProjectScreen(taskMarkerModel, navigateToElementList = {
            appState.navigateToScreen(Screens.PROJECTS.name)
        })
    }
}

@Composable
private fun GoToTaskMarkersList(
    isTag: Boolean,
    appContainer: AppContainer,
    appState: TimeTrackerAppState
) {
    val tagModel: TaskMarkerModel = viewModel(
        factory = TaskMarkerModel.provideFactory(
            isTag,
            appContainer.taskRepository
        )
    )

    TagListScreen(tagModel, goToTagScreen = { id: Long ->
        Timber.tag("TaskMarkerList").i("Going to element $id")

        if (isTag) {
            appState.navigateToScreen("${Screens.TAG.name}/${id}")
        } else {
            appState.navigateToScreen("${Screens.PROJECT.name}/${id}")
        }
    })
}


@Composable
private fun GoToTasksScreen(
    appContainer: AppContainer,
    appState: TimeTrackerAppState,
    taskListModel: TaskListModel
) {
//    val taskListModel: TaskListModel = viewModel(
//        factory = TaskListModel.provideFactory(
//            appContainer.taskRepository
//        )
//    )
    taskListModel.refresh()

    TaskList(taskListModel,
        navigateToTaskScreen = { taskId ->
            appState.navigateToScreen("${Screens.TASK.name}/$taskId")
        },
        toggleStartStop = { taskId ->
            taskListModel.toggleStartStop(taskId)
        }
    )
}

@Composable
private fun GoToTaskScreen(
    navBackStackEntry: NavBackStackEntry,
    appContainer: AppContainer,
    appState: TimeTrackerAppState
) {
    navBackStackEntry.arguments?.getLong("taskId")?.let { taskId ->
        val taskScreenModel: TaskScreenModel = viewModel(
            factory = TaskScreenModel.provideFactory(
                taskId,
                appContainer.taskRepository
            )
        )
        TaskScreen(taskScreenModel)
    }

}

@Composable
private fun GoToTimeEntryScreen(
    navBackStackEntry: NavBackStackEntry,
    appContainer: AppContainer,
    appState: TimeTrackerAppState
) {
    val coroutineScope = rememberCoroutineScope()

    val timeEntryId = navBackStackEntry.arguments?.getLong("timeEntryId")
    if (timeEntryId != null && timeEntryId != 0L) {
        val uiState by produceState(initialValue = TimeEntryEditUiState(waiting = true),
            producer = {
                coroutineScope.launch(Dispatchers.IO) {
                    val timeEntry = appContainer.taskRepository.getTimeEntry(timeEntryId)
                    value = TimeEntryEditUiState(timeEntry = timeEntry)
                }
            })

        TimeEntryScreen(uiState, updateOrCreateEntry = { currentTimeEntryId, start, stop ->
            coroutineScope.launch(Dispatchers.IO) {
                // On this time entry screen the timeEntry should not be null since an existing entry is being edited
                currentTimeEntryId?.let {
                    appContainer.taskRepository.updateTimeEntry(currentTimeEntryId, start, stop)
                        .let { updatedTimeEntry ->
                            if (updatedTimeEntry != null) {
                                coroutineScope.launch(Dispatchers.Main) {
                                    appState.navigateToScreen("${Screens.TASK.name}/${updatedTimeEntry.taskId}")
                                }
                            }
                        }
                }
            }
        },
            cancel = {
                coroutineScope.launch(Dispatchers.IO) {
                    val timeEntry = appContainer.taskRepository.getTimeEntry(timeEntryId)

                    if (timeEntry != null) {
                        coroutineScope.launch(Dispatchers.Main) {
                            appState.navigateToScreen("${Screens.TASK.name}/${timeEntry.taskId}")
                        }
                    } else {
                        coroutineScope.launch(Dispatchers.Main) {
                            appState.navController.popBackStack()
                        }
                    }
                }
            })

    }

}


@Composable
fun TimeTrackerBottomBar(
    currentScreen: Screens?,
    navigateToRoute: (String) -> Unit,
) {
    val bottomBarScreens = listOf(Screens.TASKS, Screens.DAY, Screens.WEEKVIEW)
    val labels = mapOf(Screens.TASKS to "Tasks", Screens.DAY to "Day", Screens.WEEKVIEW to "Week")

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center
    ) {
        bottomBarScreens.forEach { screen ->
            val isSelected = screen == currentScreen
            if (isSelected) {
                Button(
                    modifier = Modifier.padding(horizontal = 5.dp),
                    onClick = { navigateToRoute(screen.name) }
                ) {
                    Text(labels[screen] ?: screen.name)
                }
            } else {
                OutlinedButton(
                    modifier = Modifier.padding(horizontal = 5.dp),
                    onClick = { navigateToRoute(screen.name) }
                ) {
                    Text(labels[screen] ?: screen.name)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTaskButton(
    taskScreenShowing: MutableState<Screens?>,
    addTask: () -> Unit,
    addTag: () -> Unit,
    addProject: () -> Unit,
//    addTimeEntry: () -> Unit
) {
    when (taskScreenShowing.value) {
        Screens.TASKS -> {
            FloatingAddButton(contentDescription = "Add task", onClickHandler = addTask)
        }

        Screens.TAGS -> {
            FloatingAddButton(contentDescription = "Add tag", onClickHandler = addTag)
        }

        Screens.PROJECTS -> {
            FloatingAddButton(contentDescription = "Add project", onClickHandler = addProject)
        }

//        Screens.TASK -> {
//            FloatingAddButton(contentDescription = "Add time entry", onClickHandler = addTimeEntry)
//        }

        else -> {
            // Do not add a floating button
        }
    }
}


@Composable
fun FloatingAddButton(contentDescription: String, onClickHandler: () -> Unit) {
    FloatingActionButton(
        onClick = onClickHandler,
        modifier = Modifier.padding(top = 8.dp, bottom = 32.dp),
        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
    ) {
        Icon(
            imageVector = Icons.Default.AddCircle,
            contentDescription = contentDescription,
            modifier = Modifier.size(18.dp)
        )
    }

}


@Composable
fun TaskListBottomSheetContent(
    availableFilters: List<TaskMarkUiElement>,
    initialSelectedFilters: List<TaskMarkUiElement>,
    initialFilterClosed: Boolean,
    searchQuery: String,
    onApplyFilter: (List<TaskMarkUiElement>, Boolean) -> Unit,
    onSetSortOrder: (SortOrder) -> Unit,
    onUpdateSearchQuery: (String) -> Unit
) {
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        stringResource(R.string.filter),
        stringResource(R.string.sort),
        stringResource(R.string.search)
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
            .heightIn(min = 300.dp, max = 500.dp)
    ) {
        TabRow(selectedTabIndex = selectedTabIndex) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTabIndex == index,
                    onClick = { selectedTabIndex = index },
                    text = { Text(title) }
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        when (selectedTabIndex) {
            0 -> FilterTabContent(
                availableFilters,
                initialSelectedFilters,
                initialFilterClosed,
                onApplyFilter
            )

            1 -> SortTabContent(onSetSortOrder)
            2 -> SearchTabContent(searchQuery, onUpdateSearchQuery)
        }
    }
}

@Composable
private fun FilterTabContent(
    availableFilters: List<TaskMarkUiElement>,
    initialSelectedFilters: List<TaskMarkUiElement>,
    initialFilterClosed: Boolean,
    onApply: (List<TaskMarkUiElement>, Boolean) -> Unit
) {
    var selectedFilters by remember { mutableStateOf(initialSelectedFilters) }
    var filterClosed by remember { mutableStateOf(initialFilterClosed) }

    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    filterClosed = !filterClosed
                    onApply(selectedFilters, filterClosed)
                }
                .padding(vertical = 8.dp)
        ) {
            Checkbox(
                checked = filterClosed,
                onCheckedChange = { checked ->
                    filterClosed = checked
                    onApply(selectedFilters, filterClosed)
                }
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Filter out closed tasks")
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

        LazyColumn(
            modifier = Modifier
                .weight(1f)
        ) {
            items(availableFilters.size) { filter ->
                val currentFilter = availableFilters[filter]
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            selectedFilters = if (selectedFilters.contains(currentFilter)) {
                                selectedFilters - currentFilter
                            } else {
                                selectedFilters + currentFilter
                            }
                            onApply(selectedFilters, filterClosed)
                        }
                        .padding(vertical = 8.dp)
                ) {
                    Checkbox(
                        checked = selectedFilters.contains(currentFilter),
                        onCheckedChange = { checked ->
                            selectedFilters = if (checked) {
                                selectedFilters + currentFilter
                            } else {
                                selectedFilters - currentFilter
                            }
                            onApply(selectedFilters, filterClosed)
                        }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(currentFilter.title)
                }
            }
        }

        TextButton(
            onClick = {
                selectedFilters = emptyList()
                onApply(selectedFilters, filterClosed)
            },
            modifier = Modifier.align(Alignment.End)
        ) {
            Text(stringResource(R.string.clear_all))
        }
    }
}

@Composable
private fun SortTabContent(onSetSortOrder: (SortOrder) -> Unit) {
    Column {
        ListItem(
            headlineContent = { Text(stringResource(R.string.recently_used)) },
            modifier = Modifier.clickable { onSetSortOrder(SortOrder.RECENTLY_USED) }
        )
        ListItem(
            headlineContent = { Text(stringResource(R.string.default_sort)) },
            modifier = Modifier.clickable { onSetSortOrder(SortOrder.DEFAULT) }
        )
    }
}

@Composable
private fun SearchTabContent(
    searchQuery: String,
    onUpdateSearchQuery: (String) -> Unit
) {
    Column {
        TextField(
            value = searchQuery,
            onValueChange = onUpdateSearchQuery,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.search)) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true
        )
    }
}

@Composable
fun TagSelectionModal(
    tags: List<String>,
    updateTagFilterList: (List<String>) -> Unit,
    setShowDialog: (Boolean) -> Unit,
) {
    Dialog(onDismissRequest = { setShowDialog(false) }) {
        val checkboxStates = remember {
            tags.map { false }.toMutableStateList()
        }

        Column {
            tags.forEachIndexed { index, value ->
                Checkbox(checked = checkboxStates[index],
                    onCheckedChange = { isChecked ->
                        checkboxStates[index] = isChecked
                    })
            }

        }

        Button({
            updateTagFilterList(checkboxStates.mapIndexed { index, value ->
                if (value) {
                    tags[index]
                } else {
                    null
                }
            }.filterNotNull())

            setShowDialog(false)
        }) {
            Text("Close")
        }
    }
}

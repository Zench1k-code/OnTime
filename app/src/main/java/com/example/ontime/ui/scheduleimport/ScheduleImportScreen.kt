package com.example.ontime.ui.scheduleimport

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ontime.data.model.Lesson
import com.example.ontime.ui.components.AppTopBar
import com.example.ontime.ui.components.lessonTypeLabel
import com.example.ontime.util.dayNames

@Composable
fun ScheduleImportScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ScheduleImportViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val hasLessons by viewModel.hasLessons.collectAsState()
    var showDeleteDialog by remember { mutableStateOf(false) }

    // System windows: photo picker, "open file" and "save as"
    val pickScreenshot = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.scanScreenshot(uri)
    }
    val openPdf = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.scanPdf(uri)
    }
    val openJson = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importJson(uri)
    }
    val saveJson = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) viewModel.exportJson(uri)
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete all lessons?") },
            text = { Text("All lessons, their assignments and alarms will be deleted. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    viewModel.deleteAllLessons()
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            AppTopBar(
                title = "Import & export",
                canNavigateBack = true,
                onBackClick = onBackClick
            )
        }
    ) { innerPadding ->
        val contentModifier = Modifier
            .padding(innerPadding)
            .fillMaxSize()

        when (val state = uiState) {
            is ScheduleImportUiState.Preview -> PreviewContent(
                state = state,
                onRemove = viewModel::removeFromPreview,
                onAdd = viewModel::addPreviewLessons,
                onCancel = viewModel::dismiss,
                modifier = contentModifier
            )
            else -> ActionsContent(
                state = state,
                hasLessons = hasLessons,
                onScanClick = {
                    pickScreenshot.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onPdfClick = { openPdf.launch(arrayOf("application/pdf")) },
                onImportClick = {
                    openJson.launch(arrayOf("application/json", "application/octet-stream", "text/plain"))
                },
                onExportClick = { saveJson.launch("ontime_schedule.json") },
                onDeleteAllClick = { showDeleteDialog = true },
                modifier = contentModifier
            )
        }
    }
}

// ---------- Buttons ----------

@Composable
private fun ActionsContent(
    state: ScheduleImportUiState,
    hasLessons: Boolean,
    onScanClick: () -> Unit,
    onPdfClick: () -> Unit,
    onImportClick: () -> Unit,
    onExportClick: () -> Unit,
    onDeleteAllClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isWorking = state is ScheduleImportUiState.Working

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        ActionCard(
            title = "Scan a screenshot",
            description = "Take a screenshot of your timetable on the university portal. " +
                    "The app finds the lessons on it.",
            buttonText = "Choose a screenshot",
            enabled = !isWorking,
            onClick = onScanClick
        )
        ActionCard(
            title = "Scan a PDF",
            description = "Save the timetable page as PDF (Print → Save as PDF) and choose the file. " +
                    "The text in a PDF is sharp, so it is read better than a screenshot.",
            buttonText = "Choose a PDF",
            enabled = !isWorking,
            onClick = onPdfClick
        )
        ActionCard(
            title = "Import from a file",
            description = "Add lessons from an OnTime JSON file, for example one a classmate sent you.",
            buttonText = "Choose a JSON file",
            enabled = !isWorking,
            onClick = onImportClick
        )
        ActionCard(
            title = "Export to a file",
            description = "Save all your lessons to a JSON file to share them or keep a backup.",
            buttonText = "Save as JSON",
            enabled = !isWorking && hasLessons,
            onClick = onExportClick
        )
        ActionCard(
            title = "Delete all lessons",
            description = "Clear the schedule, for example before you scan a new term.",
            buttonText = "Delete all",
            enabled = !isWorking && hasLessons,
            onClick = onDeleteAllClick,
            isDestructive = true
        )

        when (state) {
            is ScheduleImportUiState.Working -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Text(text = state.message)
            }
            is ScheduleImportUiState.Message -> Text(
                text = state.text,
                color = MaterialTheme.colorScheme.primary
            )
            is ScheduleImportUiState.Error -> Text(
                text = state.message,
                color = MaterialTheme.colorScheme.error
            )
            else -> Unit
        }
    }
}

@Composable
private fun ActionCard(
    title: String,
    description: String,
    buttonText: String,
    enabled: Boolean,
    onClick: () -> Unit,
    isDestructive: Boolean = false
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = onClick,
                enabled = enabled,
                colors = if (isDestructive) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                } else {
                    ButtonDefaults.buttonColors()
                }
            ) {
                Text(buttonText)
            }
        }
    }
}

// ---------- Preview of found lessons ----------

@Composable
private fun PreviewContent(
    state: ScheduleImportUiState.Preview,
    onRemove: (Lesson) -> Unit,
    onAdd: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val count = state.lessons.size
    val countText = if (count == 1) "1 lesson" else "$count lessons"

    Column(modifier = modifier) {
        Text(
            text = "Found $countText in the ${state.source}. " +
                    "Remove the wrong ones. You can also edit a lesson later.",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(16.dp)
        )
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(state.lessons) { lesson ->
                PreviewItem(lesson = lesson, onRemove = { onRemove(lesson) })
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
                Text("Cancel")
            }
            Button(onClick = onAdd, modifier = Modifier.weight(1f)) {
                Text("Add $countText")
            }
        }
    }
}

@Composable
private fun PreviewItem(lesson: Lesson, onRemove: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${lesson.name} · ${lessonTypeLabel(lesson.type)}",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = "${dayNames[lesson.dayOfWeek - 1]} · ${lesson.startTime}–${lesson.endTime}",
                    style = MaterialTheme.typography.bodyMedium
                )
                val details = listOf(lesson.group, lesson.room)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                if (details.isNotEmpty()) {
                    Text(
                        text = details,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Filled.Close, contentDescription = "Remove")
            }
        }
    }
}
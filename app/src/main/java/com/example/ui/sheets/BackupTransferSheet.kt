package com.example.ui.sheets

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.FlightBackupManager
import com.example.data.FlightRecord
import com.example.ui.components.GlassIconButton
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassSurface
import com.example.ui.components.rememberHapticController
import com.example.ui.theme.LocalGlassPalette
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupTransferSheet(
    flights: List<FlightRecord>,
    onImportJsonText: (String) -> Unit,
    onExportStatus: (message: String, isError: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val palette = LocalGlassPalette.current
    val context = LocalContext.current
    val haptics = rememberHapticController()
    val scope = rememberCoroutineScope()

    val backupFileName = remember {
        val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        "AeroLog_Backup_$stamp.json"
    }

    val saveJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val json = FlightBackupManager.exportToJson(flights)
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(json.toByteArray(Charsets.UTF_8))
                        } ?: error("Cannot write to selected file")
                    }
                }
                if (result.isSuccess) {
                    haptics.confirm()
                    onExportStatus("Saved ${flights.size} flights to JSON backup", false)
                } else {
                    haptics.reject()
                    onExportStatus("Could not save JSON backup", true)
                }
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val jsonText = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    }.getOrNull()
                }
                if (!jsonText.isNullOrBlank()) {
                    haptics.confirm()
                    onImportJsonText(jsonText)
                } else {
                    haptics.reject()
                    onExportStatus("Unable to read selected JSON file", true)
                }
            }
        }
    }

    val cachedAircraftCount = remember(flights) {
        flights.count { it.aircraftRegistration.isNotBlank() || it.aircraftPhotoUrl.isNotBlank() }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (palette.isDark) Color(0xF20B1220) else Color(0xF5F6FAFF),
        contentColor = palette.inkPrimary,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(palette.divider)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.backup_sheet_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = palette.inkPrimary
                    )
                    Text(
                        text = "Move your flight log across phones or APK updates",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkSecondary
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                GlassIconButton(
                    onClick = onDismiss,
                    contentDescription = "Close",
                    size = 42.dp
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = palette.inkSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Local Vault Summary Card
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                subtle = true
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "ON-DEVICE LOGBOOK",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.inkMuted
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${flights.size} flights · $cachedAircraftCount cached aircraft",
                            fontFamily = MonoFontFamily,
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.inkPrimary
                        )
                    }
                }
            }

            // Share Backup (.json)
            GlassPrimaryButton(
                text = stringResource(R.string.action_share_backup),
                enabled = flights.isNotEmpty(),
                onClick = {
                    scope.launch {
                        val fileResult = withContext(Dispatchers.IO) {
                            runCatching {
                                val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
                                val file = File(exportDir, backupFileName)
                                file.writeText(FlightBackupManager.exportToJson(flights), Charsets.UTF_8)
                                file
                            }
                        }
                        fileResult.onSuccess { file ->
                            haptics.confirm()
                            val shareUri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                file
                            )
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "application/json"
                                putExtra(Intent.EXTRA_STREAM, shareUri)
                                putExtra(Intent.EXTRA_SUBJECT, "AeroLog Flight Backup")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(
                                Intent.createChooser(shareIntent, "Share Flight Backup (.json)")
                            )
                        }.onFailure {
                            haptics.reject()
                            onExportStatus("Unable to prepare backup file", true)
                        }
                    }
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("backup_share_json_button")
            )

            // Save Backup (.json) directly to device
            GlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("backup_save_json_button"),
                shape = CircleShape,
                elevated = false,
                contentAlignment = Alignment.Center,
                onClick = {
                    if (flights.isNotEmpty()) {
                        haptics.tap()
                        saveJsonLauncher.launch(backupFileName)
                    } else {
                        haptics.reject()
                        onExportStatus("No flights logged yet to export", true)
                    }
                }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        tint = palette.inkPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_save_backup),
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.inkPrimary,
                        maxLines = 1
                    )
                }
            }

            // Import / Restore Backup (.json) with duplicate-safe merge
            GlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("backup_import_json_button"),
                shape = CircleShape,
                subtle = false,
                contentAlignment = Alignment.Center,
                onClick = {
                    haptics.tap()
                    importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FileUpload,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_import_backup),
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.accent,
                        maxLines = 1
                    )
                }
            }

            Text(
                text = "Importing merges new flights without creating duplicates (matched by PNR, flight number, and date).",
                style = MaterialTheme.typography.bodySmall,
                color = palette.inkMuted
            )
        }
    }
}

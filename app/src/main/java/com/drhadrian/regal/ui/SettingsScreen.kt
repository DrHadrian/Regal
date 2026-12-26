package com.drhadrian.regal.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.drhadrian.regal.BuildConfig
import com.drhadrian.regal.R
import com.drhadrian.regal.RegalModel
import java.time.LocalDate

@Composable
fun SettingsScreen(model: RegalModel) {
    val resolver = LocalContext.current.applicationContext.contentResolver
    var asking by rememberSaveable { mutableStateOf(false) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri -> if (uri != null) model.export { resolver.openOutputStream(uri) } }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) model.restore { resolver.openInputStream(uri) } }
    // Some phones don't recognise a zip; a wrong file is refused anyway.
    val choose = { load.launch(arrayOf("application/zip", "application/octet-stream", "application/x-zip-compressed")) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Box(Modifier.heightIn(min = 56.dp).padding(horizontal = Side), Alignment.CenterStart) {
            Text(stringResource(R.string.tab_settings), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
        }
        Column(Modifier.padding(start = Side, end = Side, top = 16.dp, bottom = 8.dp), Arrangement.spacedBy(4.dp)) {
            Heading(stringResource(R.string.settings_backup))
            Text(stringResource(R.string.settings_backup_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Entry(stringResource(R.string.save_file), model.library.albums.isNotEmpty()) { save.launch("regal-${LocalDate.now()}.zip") }
        HorizontalDivider(Modifier.padding(horizontal = Side))
        Entry(stringResource(R.string.load_file)) { if (model.library.albums.isEmpty()) choose() else asking = true }
        Column(Modifier.padding(start = Side, end = Side, top = 32.dp, bottom = 16.dp), Arrangement.spacedBy(4.dp)) {
            Heading(stringResource(R.string.about))
            Text(stringResource(R.string.credits), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (asking) {
        AlertDialog(
            { asking = false },
            title = { Text(stringResource(R.string.load_ask)) },
            text = { Text(stringResource(R.string.load_ask_body)) },
            confirmButton = { TextButton({ asking = false; choose() }) { Text(stringResource(R.string.load_choose)) } },
            dismissButton = { TextButton({ asking = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun Entry(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().clickable(enabled, role = Role.Button, onClick = onClick).heightIn(min = 56.dp).padding(horizontal = Side, vertical = 8.dp), Alignment.CenterStart) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline)
    }
}

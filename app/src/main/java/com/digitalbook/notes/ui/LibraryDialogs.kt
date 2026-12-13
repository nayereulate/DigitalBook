package com.digitalbook.notes.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Dimmed backdrop with a centered card; tapping outside dismisses. */
@Composable
internal fun DialogCard(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.35f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
            .imePadding(),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = Ui.surface,
            shape = RoundedCornerShape(24.dp),
            shadowElevation = 16.dp,
            modifier = Modifier
                .width(330.dp)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) { content() }
        }
    }
}

@Composable
internal fun NameDialog(title: String, hint: String, onDone: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    DialogCard(onDismiss) {
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Ui.ink)
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(24) },
            singleLine = true,
            placeholder = { Text(hint, color = Ui.muted) },
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Ui.ink, cursorColor = Ui.ink,
                focusedTextColor = Ui.ink, unfocusedTextColor = Ui.ink
            )
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DialogButton("Cancelar", Modifier.weight(1f), onClick = onDismiss)
            DialogButton("Crear", Modifier.weight(1f), primary = true) { if (name.isNotBlank()) onDone(name) }
        }
    }
}

@Composable
internal fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    DialogCard(onDismiss) {
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Ui.ink)
        Text(text, fontSize = 14.sp, color = Ui.muted)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DialogButton("Cancelar", Modifier.weight(1f), onClick = onDismiss)
            DialogButton(confirm, Modifier.weight(1f), danger = true, onClick = onConfirm)
        }
    }
}

/**
 * Backups: save everything to a file now, restore from a file, or pick a folder where a
 * copy is written automatically once a day.
 */
@Composable
internal fun BackupDialog(viewModel: NotebookViewModel, onDismiss: () -> Unit) {
    var status by remember { mutableStateOf<String?>(null) }
    var confirmRestore by remember { mutableStateOf(false) }

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) {
            status = "Guardando…"
            viewModel.exportBackup(uri) { ok -> status = if (ok) "Copia guardada ✓" else "No se pudo guardar la copia" }
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            status = "Restaurando…"
            viewModel.restoreBackup(uri) { ok -> status = if (ok) "Copia restaurada ✓" else "Ese archivo no es una copia de DigitalBook" }
        }
    }
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            viewModel.setAutoBackupFolder(uri)
            status = "Copia automática activada ✓"
        }
    }

    DialogCard(onDismiss) {
        Text("Copia de seguridad", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Ui.ink)
        Text(
            "Guarda todos tus cuadernos, stickers y fotos en un archivo. Sirve para cambiar de dispositivo o por si algo pasa.",
            fontSize = 13.sp, color = Ui.muted
        )
        DialogButton("Guardar copia ahora", Modifier.fillMaxWidth(), primary = true) {
            val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            saveLauncher.launch("DigitalBook-copia-$date.zip")
        }
        if (confirmRestore) {
            Text(
                "Restaurar reemplaza TODOS tus cuadernos actuales por los de la copia.",
                fontSize = 13.sp, color = Color(0xFFD32F2F)
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DialogButton("Cancelar", Modifier.weight(1f)) { confirmRestore = false }
                DialogButton("Elegir copia", Modifier.weight(1f), danger = true) {
                    confirmRestore = false
                    restoreLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                }
            }
        } else {
            DialogButton("Restaurar una copia", Modifier.fillMaxWidth()) { confirmRestore = true }
        }

        PanelLabel("Copia automática diaria")
        val auto = viewModel.autoBackupUri
        if (auto == null) {
            Text(
                "Elige una carpeta (por ejemplo, una sincronizada con la nube) y DigitalBook guardará ahí una copia cada día al cerrar la app.",
                fontSize = 13.sp, color = Ui.muted
            )
            DialogButton("Elegir carpeta", Modifier.fillMaxWidth()) { folderLauncher.launch(null) }
        } else {
            val last = viewModel.lastAutoBackupMillis
            Text(
                if (last == 0L) "Activada. La primera copia se hará al salir de la app."
                else "Activada · última copia: " + SimpleDateFormat("d MMM yyyy, HH:mm", Locale("es")).format(Date(last)),
                fontSize = 13.sp, color = Ui.ink
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DialogButton("Cambiar carpeta", Modifier.weight(1f)) { folderLauncher.launch(null) }
                DialogButton("Desactivar", Modifier.weight(1f)) { viewModel.disableAutoBackup() }
            }
        }

        status?.let {
            Text(
                it, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Ui.ink,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Ui.chip).padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }
        DialogButton("Cerrar", Modifier.fillMaxWidth(), onClick = onDismiss)
    }
}

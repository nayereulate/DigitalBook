package com.digitalbook.notes.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.digitalbook.notes.data.CoverDesign
import com.digitalbook.notes.data.NotebookMeta
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Cover colors: muted, book-like tones that look good with a white label. */
internal val COVER_COLORS = listOf(
    0xFF3D5A80L, 0xFF98C1D9L, 0xFF293241L, 0xFF2A9D8FL,
    0xFF588157L, 0xFFE9C46AL, 0xFFF4A261L, 0xFFE76F51L,
    0xFFEE6C4DL, 0xFFB56576L, 0xFF6D597AL, 0xFF8D6E63L
)

private val CoverDesign.label: String
    get() = when (this) {
        CoverDesign.PLAIN -> "Liso"
        CoverDesign.STRIPES -> "Rayas"
        CoverDesign.DOTS -> "Puntos"
        CoverDesign.CHECKS -> "Cuadros"
        CoverDesign.BAND -> "Elástico"
    }

private val BOOK_SHAPE = RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp, topEnd = 14.dp, bottomEnd = 14.dp)
private val PAPER: Color get() = Ui.backdrop
private val INK: Color get() = Ui.ink

/** Full-screen bookshelf: every notebook as a cover; tap to open, pencil to customize. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LibraryScreen(viewModel: NotebookViewModel) {
    var editingId by remember { mutableStateOf<String?>(null) }
    var editingIsNew by remember { mutableStateOf(false) }
    // null = all notebooks; otherwise the folder being shown.
    var folder by remember { mutableStateOf<String?>(null) }
    var newFolderDialog by remember { mutableStateOf(false) }
    var folderToDelete by remember { mutableStateOf<String?>(null) }
    var backupVisible by remember { mutableStateOf(false) }

    Box(
        Modifier
            .fillMaxSize()
            .background(PAPER)
            // Block touches from reaching the page underneath.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 12.dp, top = 20.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Mi biblioteca", fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = INK)
                    val n = viewModel.notebooks.size
                    Text(
                        if (n == 1) "1 cuaderno" else "$n cuadernos",
                        fontSize = 14.sp, color = Ui.muted
                    )
                }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable { backupVisible = true },
                    contentAlignment = Alignment.Center
                ) {
                    BackupIcon(INK, Modifier.size(22.dp))
                }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable { viewModel.closeLibrary() },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(Modifier.size(16.dp)) {
                        drawLine(INK, Offset(0f, 0f), Offset(size.width, size.height), 2.dp.toPx(), StrokeCap.Round)
                        drawLine(INK, Offset(size.width, 0f), Offset(0f, size.height), 2.dp.toPx(), StrokeCap.Round)
                    }
                }
            }

            // Folders
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextChip("Todos", folder == null) { folder = null }
                viewModel.folders.forEach { name ->
                    val selected = folder == name
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (selected) INK else Ui.chip)
                            .combinedClickable(
                                onClick = { folder = name },
                                onLongClick = { folderToDelete = name }
                            )
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Text(name, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = if (selected) Ui.surface else INK, maxLines = 1)
                    }
                }
                TextChip("+ Carpeta", false) { newFolderDialog = true }
            }

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 140.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                items(viewModel.notebooks.filter { folder == null || it.folder == folder }, key = { it.id }) { notebook ->
                    BookItem(
                        notebook = notebook,
                        open = notebook.id == viewModel.currentNotebookId,
                        onOpen = { viewModel.switchNotebook(notebook.id) },
                        onEdit = { editingId = notebook.id; editingIsNew = false }
                    )
                }
                item(key = "new") {
                    NewBookCard(onClick = {
                        editingId = viewModel.createNotebook(folder ?: "")
                        editingIsNew = true
                    })
                }
            }
        }

        val editing = viewModel.notebooks.firstOrNull { it.id == editingId }
        if (editing != null) {
            NotebookEditor(
                notebook = editing,
                isNew = editingIsNew,
                canDelete = viewModel.notebooks.size > 1,
                folders = viewModel.folders,
                onDone = { name, color, design, folderName ->
                    viewModel.updateNotebook(editing.id, name, color, design, folderName)
                    editingId = null
                    if (editingIsNew) viewModel.closeLibrary()
                },
                onDelete = {
                    viewModel.deleteNotebook(editing.id)
                    editingId = null
                },
                onDismiss = { editingId = null }
            )
        }

        if (newFolderDialog) {
            NameDialog(
                title = "Nueva carpeta",
                hint = "Ej: Matemáticas",
                onDone = { name ->
                    viewModel.addFolder(name)?.let { folder = it }
                    newFolderDialog = false
                },
                onDismiss = { newFolderDialog = false }
            )
        }

        folderToDelete?.let { name ->
            ConfirmDialog(
                title = "¿Eliminar la carpeta \"$name\"?",
                text = "Los cuadernos no se borran: quedan en \"Todos\".",
                confirm = "Eliminar carpeta",
                onConfirm = {
                    viewModel.deleteFolder(name)
                    if (folder == name) folder = null
                    folderToDelete = null
                },
                onDismiss = { folderToDelete = null }
            )
        }

        if (backupVisible) {
            BackupDialog(viewModel = viewModel, onDismiss = { backupVisible = false })
        }
    }
}

@Composable
private fun BookItem(notebook: NotebookMeta, open: Boolean, onOpen: () -> Unit, onEdit: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            BookCover(
                name = notebook.name,
                colorArgb = notebook.coverArgb,
                design = notebook.coverDesign,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.72f)
                    .then(if (open) Modifier.border(3.dp, INK, BOOK_SHAPE) else Modifier)
                    .clickable(onClick = onOpen)
            )
            // Customize button
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
                    .size(36.dp)
                    .shadow(3.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Ui.surface)
                    .clickable(onClick = onEdit),
                contentAlignment = Alignment.Center
            ) {
                PencilIcon(INK, Modifier.size(18.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (open) "Abierto" else formatDate(notebook.createdAt),
            fontSize = 12.sp,
            fontWeight = if (open) FontWeight.SemiBold else FontWeight.Normal,
            color = if (open) INK else Ui.muted
        )
    }
}

private fun formatDate(millis: Long): String =
    SimpleDateFormat("d MMM yyyy", Locale("es")).format(Date(millis))

@Composable
private fun NewBookCard(onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.72f)
                .clip(BOOK_SHAPE)
                .background(Ui.chip)
                .border(2.dp, Ui.line, BOOK_SHAPE)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(Ui.surface),
                    contentAlignment = Alignment.Center
                ) {
                    PlusIcon(INK, Modifier.size(20.dp))
                }
                Spacer(Modifier.height(10.dp))
                Text("Nuevo cuaderno", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = INK)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(" ", fontSize = 12.sp)
    }
}

/** A notebook cover: spine, pattern, and a white label with the name. */
@Composable
internal fun BookCover(
    name: String,
    colorArgb: Long,
    design: CoverDesign,
    modifier: Modifier = Modifier,
    shape: Shape = BOOK_SHAPE,
    showLabel: Boolean = true
) {
    Box(
        modifier = modifier
            .shadow(6.dp, shape)
            .clip(shape)
            .background(Color(colorArgb))
    ) {
        Canvas(Modifier.fillMaxSize()) { drawCoverPattern(design) }
        if (showLabel) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 28.dp, start = 22.dp, end = 12.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xF2FFFFFF))
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = name,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF1A1A1A),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun DrawScope.drawCoverPattern(design: CoverDesign) {
    val w = size.width
    val h = size.height
    val light = Color.White.copy(alpha = 0.16f)
    when (design) {
        CoverDesign.PLAIN -> Unit
        CoverDesign.STRIPES -> {
            val step = w * 0.16f
            var x = -h
            while (x < w) {
                drawLine(light, Offset(x, h), Offset(x + h, 0f), strokeWidth = step * 0.35f)
                x += step
            }
        }
        CoverDesign.DOTS -> {
            val step = w * 0.11f
            var y = step / 2
            var row = 0
            while (y < h) {
                var x = if (row % 2 == 0) step / 2 else step
                while (x < w) {
                    drawCircle(Color.White.copy(alpha = 0.22f), step * 0.14f, Offset(x, y))
                    x += step
                }
                y += step * 0.8f
                row++
            }
        }
        CoverDesign.CHECKS -> {
            val step = w * 0.22f
            var x = 0f
            while (x < w) {
                drawRect(light, Offset(x, 0f), Size(step / 2, h))
                x += step
            }
            var y = 0f
            while (y < h) {
                drawRect(light, Offset(0f, y), Size(w, step / 2))
                y += step
            }
        }
        CoverDesign.BAND -> {
            drawRect(Color.Black.copy(alpha = 0.30f), Offset(w * 0.80f, 0f), Size(w * 0.06f, h))
        }
    }
    // Spine with a crease, so every cover reads as a book.
    val spine = w * 0.09f
    drawRect(Color.Black.copy(alpha = 0.18f), Offset.Zero, Size(spine, h))
    drawLine(Color.White.copy(alpha = 0.18f), Offset(spine, 0f), Offset(spine, h), 1.5.dp.toPx())
}

/** Rename, recolor, restyle or delete a notebook. Shown right after creating one too. */
@Composable
private fun NotebookEditor(
    notebook: NotebookMeta,
    isNew: Boolean,
    canDelete: Boolean,
    folders: List<String>,
    onDone: (String, Long, CoverDesign, String) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(notebook.id) { mutableStateOf(notebook.name) }
    var color by remember(notebook.id) { mutableStateOf(notebook.coverArgb) }
    var design by remember(notebook.id) { mutableStateOf(notebook.coverDesign) }
    var confirmDelete by remember(notebook.id) { mutableStateOf(false) }
    var folder by remember(notebook.id) { mutableStateOf(notebook.folder) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.35f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                onDone(name, color, design, folder)
            }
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
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    if (isNew) "Nuevo cuaderno" else "Personalizar",
                    fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = INK
                )
                BookCover(
                    name = name.ifBlank { " " },
                    colorArgb = color,
                    design = design,
                    modifier = Modifier.width(120.dp).aspectRatio(0.72f)
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    singleLine = true,
                    label = { Text("Nombre") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = INK,
                        focusedLabelColor = INK,
                        cursorColor = INK,
                        focusedTextColor = INK,
                        unfocusedTextColor = INK,
                        unfocusedLabelColor = Ui.muted
                    )
                )

                if (folders.isNotEmpty()) {
                    PanelLabel("Carpeta")
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TextChip("Ninguna", folder.isEmpty()) { folder = "" }
                        folders.forEach { f -> TextChip(f, folder == f) { folder = f } }
                    }
                }

                PanelLabel("Color de tapa")
                COVER_COLORS.chunked(6).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        row.forEach { argb ->
                            val selected = argb == color
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .then(if (selected) Modifier.border(2.5.dp, INK, CircleShape) else Modifier)
                                    .padding(if (selected) 5.dp else 2.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .clickable { color = argb }
                            )
                        }
                    }
                }

                PanelLabel("Diseño")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    CoverDesign.entries.forEach { d ->
                        val selected = d == design
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { design = d }
                                .padding(4.dp)
                        ) {
                            BookCover(
                                name = "",
                                colorArgb = color,
                                design = d,
                                showLabel = false,
                                shape = RoundedCornerShape(topStart = 2.dp, bottomStart = 2.dp, topEnd = 6.dp, bottomEnd = 6.dp),
                                modifier = Modifier
                                    .width(42.dp)
                                    .aspectRatio(0.72f)
                                    .then(
                                        if (selected) Modifier.border(
                                            2.5.dp, INK,
                                            RoundedCornerShape(topStart = 2.dp, bottomStart = 2.dp, topEnd = 6.dp, bottomEnd = 6.dp)
                                        ) else Modifier
                                    )
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                d.label, fontSize = 10.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = INK
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (canDelete) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (confirmDelete) Color(0xFFD32F2F) else Color(0xFFFDECEC))
                                .clickable { if (confirmDelete) onDelete() else confirmDelete = true }
                                .padding(vertical = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                if (confirmDelete) "¿Seguro? Toca otra vez" else "Eliminar",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (confirmDelete) Color.White else Color(0xFFD32F2F),
                                maxLines = 1
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(INK)
                            .clickable { onDone(name, color, design, folder) }
                            .padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (isNew) "Crear" else "Listo",
                            fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Ui.surface
                        )
                    }
                }
            }
        }
    }
}

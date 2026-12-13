package com.digitalbook.notes.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Every page of the notebook as a thumbnail: jump, reorder, duplicate, delete, bookmark, title. */
@Composable
internal fun PagesScreen(viewModel: NotebookViewModel, pageWidthPx: Float, pageHeightPx: Float) {
    var onlyMarked by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<Int?>(null) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Ui.backdrop)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 20.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Páginas", fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = Ui.ink)
                    Text(viewModel.currentNotebookName, fontSize = 14.sp, color = Ui.muted, maxLines = 1)
                }
                Box(
                    Modifier.size(44.dp).clip(CircleShape).clickable { viewModel.closePages() },
                    contentAlignment = Alignment.Center
                ) { CloseIcon(Ui.ink, Modifier.size(16.dp)) }
            }
            Row(
                Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextChip("Todas (${viewModel.pages.size})", !onlyMarked) { onlyMarked = false }
                TextChip("Con marcador (${viewModel.pages.count { it.bookmark != 0L }})", onlyMarked) { onlyMarked = true }
            }

            val indices = viewModel.pages.indices.filter { !onlyMarked || viewModel.pages[it].bookmark != 0L }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 120.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(20.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                items(indices, key = { System.identityHashCode(viewModel.pages[it]) }) { i ->
                    PageThumb(
                        page = viewModel.pages[i],
                        number = i + 1,
                        isCurrent = i == viewModel.currentPageIndex,
                        viewModel = viewModel,
                        pageWidthPx = pageWidthPx,
                        pageHeightPx = pageHeightPx,
                        onOpen = { viewModel.goToPage(i) },
                        onMenu = { menuFor = i }
                    )
                }
                if (!onlyMarked) {
                    item(key = "new") {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(pageWidthPx / pageHeightPx)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Ui.chip)
                                    .clickable { viewModel.addPageAtEnd() },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    PlusIcon(Ui.ink, Modifier.size(20.dp))
                                    Spacer(Modifier.height(8.dp))
                                    Text("Nueva página", fontSize = 12.sp, color = Ui.ink)
                                }
                            }
                        }
                    }
                }
            }
        }

        menuFor?.let { i ->
            if (i in viewModel.pages.indices) {
                PageMenu(
                    viewModel = viewModel,
                    index = i,
                    onMoved = { menuFor = it },
                    onDismiss = { menuFor = null }
                )
            } else {
                menuFor = null
            }
        }
    }
}

@Composable
private fun PageThumb(
    page: PageState,
    number: Int,
    isCurrent: Boolean,
    viewModel: NotebookViewModel,
    pageWidthPx: Float,
    pageHeightPx: Float,
    onOpen: () -> Unit,
    onMenu: () -> Unit
) {
    val density = LocalDensity.current
    val style = viewModel.pageStyle
    val dark = Ui.dark
    // Rendered off the main thread; redrawn when the page's content changes.
    val content = page.toPage()
    val thumb by produceState<ImageBitmap?>(null, content, style, dark) {
        value = withContext(Dispatchers.Default) {
            runCatching { renderPageBitmap(content, style, pageWidthPx.toInt(), pageHeightPx.toInt(), density, scale = 0.3f, dark = dark) }.getOrNull()
        }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(pageWidthPx / pageHeightPx)
                    .shadow(4.dp, RoundedCornerShape(10.dp))
                    .clip(RoundedCornerShape(10.dp))
                    .background(Ui.page)
                    .then(if (isCurrent) Modifier.border(3.dp, Ui.ink, RoundedCornerShape(10.dp)) else Modifier)
                    .clickable(onClick = onOpen)
            ) {
                thumb?.let {
                    Image(it, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .size(32.dp)
                    .shadow(3.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Ui.surface)
                    .clickable(onClick = onMenu),
                contentAlignment = Alignment.Center
            ) { MenuDotsIcon(Ui.ink, Modifier.size(16.dp)) }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            if (page.title.isBlank()) "Página $number" else "$number · ${page.title}",
            fontSize = 12.sp,
            fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
            color = if (isCurrent) Ui.ink else Ui.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Options for one page: title, bookmark color, move, duplicate, delete. */
@Composable
private fun PageMenu(viewModel: NotebookViewModel, index: Int, onMoved: (Int) -> Unit, onDismiss: () -> Unit) {
    val page = viewModel.pages[index]
    var title by remember(page) { mutableStateOf(page.title) }
    var confirmDelete by remember(page) { mutableStateOf(false) }

    fun saveTitle() {
        if (title != page.title) viewModel.setPageTitle(viewModel.pages.indexOf(page), title)
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.35f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                saveTitle()
                onDismiss()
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
                Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("Página ${index + 1}", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Ui.ink)
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(40) },
                    singleLine = true,
                    label = { Text("Título (opcional)") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Ui.ink, focusedLabelColor = Ui.ink, cursorColor = Ui.ink,
                        focusedTextColor = Ui.ink, unfocusedTextColor = Ui.ink, unfocusedLabelColor = Ui.muted
                    )
                )

                PanelLabel("Marcador")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Ui.chip)
                            .then(if (page.bookmark == 0L) Modifier.border(2.dp, Ui.ink, CircleShape) else Modifier)
                            .clickable { viewModel.setBookmark(index, 0L) },
                        contentAlignment = Alignment.Center
                    ) { CloseIcon(Ui.muted, Modifier.size(10.dp)) }
                    BOOKMARK_COLORS.forEach { argb ->
                        val selected = page.bookmark == argb
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .then(if (selected) Modifier.border(2.5.dp, Ui.ink, CircleShape) else Modifier)
                                .padding(if (selected) 5.dp else 2.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .clickable { viewModel.setBookmark(index, argb) }
                        )
                    }
                }

                PanelLabel("Ordenar")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DialogButton("‹ Antes", Modifier.weight(1f)) {
                        if (index > 0) {
                            viewModel.movePage(index, index - 1)
                            onMoved(index - 1)
                        }
                    }
                    DialogButton("Después ›", Modifier.weight(1f)) {
                        if (index < viewModel.pages.lastIndex) {
                            viewModel.movePage(index, index + 1)
                            onMoved(index + 1)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DialogButton("Duplicar", Modifier.weight(1f)) {
                        saveTitle()
                        viewModel.duplicatePage(index)
                        onDismiss()
                    }
                    DialogButton(
                        if (confirmDelete) "¿Seguro?" else "Eliminar",
                        Modifier.weight(1f),
                        danger = confirmDelete
                    ) {
                        if (confirmDelete) {
                            viewModel.deletePage(index)
                            onDismiss()
                        } else {
                            confirmDelete = true
                        }
                    }
                }
                DialogButton("Listo", Modifier.fillMaxWidth(), primary = true) {
                    saveTitle()
                    onDismiss()
                }
            }
        }
    }
}

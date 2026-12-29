package com.iamahmedgamal.reader

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import com.iamahmedgamal.reader.ui.LibraryView

/** One row of the library, already worked out: the screen has no rules of its own to get wrong. */
data class LibRow(
    val id: String,
    val title: String,
    val kind: LibraryView.Kind,
    val status: LibraryView.Status,
    /** Live position: page when the book has one, otherwise the chapter. 0 means "say nothing". */
    val position: String,
    val scanDone: Int,
    val scanTotal: Int,
    /** One line about a place that had to move, shown once; null when nothing moved. */
    val note: String? = null,
    /**
     * The same fact as a statement, for the shelf cell. A question with no button under it reads as a bug,
     * and the cell is where most books will show this line first.
     */
    val cellNote: String? = note,
    /** The rendered first page of the scan, when there is one; the drawn cover stands in until then. */
    val coverPath: String? = null,
    /** "About 12 minutes left", composed by the caller, and null until the book has a measured pace. */
    val timeLeft: String? = null,
    /** He read it to the end. The position is kept, so the action offers a new start rather than a rewind. */
    val finished: Boolean = false,
)

/**
 * The library: the books he has, the last one he read on top with the button that carries him back into
 * it, and adding a book kept apart from pasting a link or text. With nothing imported yet it is not an
 * empty list with a toolbar: the one thing to do is choose a file, and the one thing to know is that a
 * photographed book is prepared before it can be read.
 */
@Composable
fun LibraryScreen(
    rows: List<LibRow>,
    busy: Boolean,
    onPick: () -> Unit,
    onLink: () -> Unit,
    onText: () -> Unit,
    onOpen: (LibRow) -> Unit,
    onDelete: (LibRow) -> Unit,
    onDropScan: (LibRow) -> Unit,
    scanBytesOf: (String) -> Long,
    onListen: (LibRow) -> Unit,
    /** Password retry has its own protected-file gate, not a second animated progress indicator underneath. */
    showImportProgress: Boolean = true,
    /** Presence permits explicit testing only. Fail closed to document reading if no candidate is installed. */
    canRequestAudio: Boolean = false,
) {
    // one primary action, and the three ways to add a book live behind it in one sheet: three buttons
    // side by side made adding a book look like a decision he had to make every time he opened the library
    var addOpen by remember { mutableStateOf(false) }
    val sheet = @Composable {
        if (addOpen) AddSheet(onDismiss = { addOpen = false }, onPick = { addOpen = false; onPick() },
            onLink = { addOpen = false; onLink() }, onText = { addOpen = false; onText() })
    }
    if (rows.isEmpty()) { sheet(); FirstBook(busy, { addOpen = true }, showImportProgress, canRequestAudio); return }
    val last = rows.firstOrNull()
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = rows.filter { query.isBlank() || it.title.contains(query.trim(), ignoreCase = true) }
    // Phone libraries are compact document rows rather than huge synthetic cover tiles.
    // Wider screens have space for the visual shelf; both use exactly the same data and actions.
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val compact = maxWidth < 600.dp
    LazyVerticalGrid(
        columns = if (compact) GridCells.Fixed(1) else GridCells.Adaptive(minSize = 140.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 16.dp),
    ) {
        if (busy && showImportProgress) item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(stringResource(R.string.importing), Modifier.padding(vertical = 8.dp), fontSize = 15.sp)
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val stack = maxWidth < 330.dp || LocalDensity.current.fontScale >= 1.3f
                    val add: @Composable (Modifier) -> Unit = { placement ->
                        Button({ addOpen = true }, placement.heightIn(min = 48.dp), enabled = !busy,
                            shape = RoundedCornerShape(12.dp)) {
                            Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.lib_add))
                        }
                    }
                    if (stack) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.lib_your_books), style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold)
                        add(Modifier.fillMaxWidth())
                    } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.lib_your_books), style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        add(Modifier.widthIn(max = 180.dp))
                    }
                }
                OutlinedTextField(query, { query = it }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), leadingIcon = { Icon(Icons.Default.Search, null) },
                    label = { Text(stringResource(R.string.lib_search)) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Close, stringResource(R.string.lib_clear_search))
                        }
                    })
                if (!canRequestAudio) {
                    Text(stringResource(R.string.lib_audio_unavailable),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp)
                }
            }
        }
        last?.takeIf { query.isBlank() }?.let { r -> item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                // «بتقرأ دلوقتي» is a claim: a book he has opened and not finished earns it; a new or
                // finished book keeps the plainer heading
                Text(stringResource(if (r.status == LibraryView.Status.READING && !r.finished) R.string.lib_reading_now else R.string.lib_last_read),
                    Modifier.padding(top = 12.dp, bottom = 10.dp),
                    fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                ContinueCard(r, onOpen, onListen, canRequestAudio)
            }
        } }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text(stringResource(R.string.lib_all_books), Modifier.padding(top = 8.dp, bottom = 2.dp),
                fontSize = 16.sp, style = MaterialTheme.typography.titleMedium)
        }
        if (filtered.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
            Text(stringResource(R.string.lib_search_empty), Modifier.padding(vertical = 24.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(filtered, key = { it.id }) { r ->
            val showDrop = scanBytesOf(r.id) > 80L * 1024 * 1024
            if (compact) BookRow(r, onOpen = { onOpen(r) },
                onListen = if (canRequestAudio && r.status != LibraryView.Status.SCANNING) ({ onListen(r) }) else null,
                onDelete = { onDelete(r) },
                onDropScan = { onDropScan(r) }, showDrop = showDrop)
            else BookCell(r, onOpen = { onOpen(r) }, onDelete = { onDelete(r) },
                onDropScan = { onDropScan(r) }, showDrop = showDrop)
        }
    }
    }
    sheet()
}

/** A complete document row on compact screens. The entire row opens the book; its play and menu
 * buttons remain separate 48dp actions. Real scan progress is shown only when the source has a page count. */
@Composable
private fun BookRow(
    r: LibRow,
    onOpen: () -> Unit,
    onListen: (() -> Unit)? = null,
    onDelete: () -> Unit,
    onDropScan: () -> Unit,
    showDrop: Boolean,
) {
    Column {
        Row(Modifier.fillMaxWidth().heightIn(min = 88.dp).clickable(onClick = onOpen).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Cover(r, Modifier.width(54.dp).height(76.dp), compact = true)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(r.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                val type = kindLabel(r.kind)
                val status = cellState(r)
                Text(listOf(type, status).filter { it.isNotBlank() }.joinToString(" · "),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (r.status == LibraryView.Status.SCANNING && r.scanTotal > 0) {
                    ScanProgress(r.scanDone, r.scanTotal, Modifier.fillMaxWidth())
                    Text(numberLabel(R.string.lib_scanning_progress, r.scanDone, r.scanTotal),
                        fontSize = 15.sp, color = MaterialTheme.colorScheme.primary)
                }
            }
            if (onListen != null) {
                IconButton(onClick = onListen, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.PlayArrow, stringResource(R.string.lib_listen_row), tint = MaterialTheme.colorScheme.primary)
                }
            }
            RowMenu(onDelete, if (showDrop) onDropScan else null)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** One book on the shelf: its cover, its title, and where he got to, with the actions behind the ⋮. */
@Composable
private fun BookCell(r: LibRow, onOpen: () -> Unit, onDelete: () -> Unit, onDropScan: () -> Unit, showDrop: Boolean) {
    Column {
        Cover(r, Modifier.fillMaxWidth().aspectRatio(2f / 3f).clickable(onClick = onOpen))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(r.title, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            RowMenu(onDelete = onDelete, onDropScan = if (showDrop) onDropScan else null)
        }
        // One status per book, and it stays inside its own card. Two things went wrong without this: a long
        // status ran the full width of the card and sat on the same baseline as the next card's status, so
        // the two read as one sentence («...الصفحة ٤٢ خلصته»); and a finished book that still carried a note
        // showed the note instead of the end. The gap at the far edge keeps a neighbour's status from
        // reading as the same line, and two lines with an ellipsis keep any length inside the card.
        // 15sp, the copy rule's floor for helper text, not 11.5: at 11.5 the hamza in «لأول» disappeared in the
        // render and the line read «لاول». A letter that vanishes is a copy defect, not a size preference.
        // FitText ends a long status at a space: the renderer's own ellipsis cuts the word in half, and half a
        // word in Arabic reads as a broken screen.
        com.iamahmedgamal.reader.ui.FitText(
            cellState(r),
            Modifier.fillMaxWidth().padding(end = 8.dp),
            style = androidx.compose.ui.text.TextStyle(fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant),
            maxLines = 2,
        )
    }
}

/**
 * The state line under a cover: one sentence, chosen by LibraryView.cellOf. "لم تبدأ" for a book he has not
 * opened, the position for one he has, and «خلصته» for one he read to the end whatever else the store kept.
 */
@Composable
private fun numberLabel(id: Int, vararg args: Any): String =
    java.lang.String.format(java.util.Locale.US, stringResource(id), *args)

@Composable
private fun cellState(r: LibRow): String =
    when (LibraryView.cellOf(r.finished, r.status, r.cellNote != null, r.position)) {
        LibraryView.Cell.FINISHED -> stringResource(R.string.lib_finished)
        LibraryView.Cell.SCANNING -> stringResource(R.string.lib_status_scanning)
        // the note is the reason the book is where it is, so it is the state when there is one to give
        LibraryView.Cell.NOTE -> com.iamahmedgamal.reader.tools.TextTools.digitsToWestern(r.cellNote.orEmpty())
        LibraryView.Cell.PAGE -> numberLabel(R.string.lib_page, r.position.drop(1).toIntOrNull() ?: 0)
        LibraryView.Cell.CHAPTER -> numberLabel(R.string.lib_chapter_pos, r.position.drop(1).toIntOrNull() ?: 0)
        LibraryView.Cell.NEW -> stringResource(R.string.lib_status_new)
        LibraryView.Cell.READING -> stringResource(R.string.lib_status_reading)
    }

/**
 * A book's cover, drawn from its title rather than imported: the same warm family as the app, a shade
 * picked from the id so the shelf is not six identical blocks, and the title on it. It is not the real
 * cover - the app has no cover art - but it is the same book every time he sees it.
 */
@Composable
private fun Cover(r: LibRow, modifier: Modifier, compact: Boolean = false) {
    // The drawn cover is painted first and always, and the page image goes on top of it. A page that is
    // blank, or a render that failed, then falls back to the cover he already had instead of to a white
    // box, which is indistinguishable from a cover that never loaded.
    val shades = com.iamahmedgamal.reader.ui.Palette.coverShades
    val pair = shades[(r.id.hashCode() and 0x7fffffff) % shades.size]
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
    // decoded once per path, with the tone that decides whether the page has ink on it worth showing alone
    val page by produceState<Pair<androidx.compose.ui.graphics.ImageBitmap, com.iamahmedgamal.reader.data.Covers.Style>?>(null, r.coverPath) {
        value = withContext(Dispatchers.IO) { r.coverPath?.let { path ->
            runCatching {
                val options = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeFile(path, options)
                var sample = 1
                while (maxOf(options.outWidth, options.outHeight) / sample > 900) sample *= 2
                val bmp = android.graphics.BitmapFactory.decodeFile(path, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
                if (bmp == null) null else {
                    val w = bmp.width.coerceAtLeast(1)
                    val h = bmp.height.coerceAtLeast(1)
                    val stepX = (w / 20).coerceAtLeast(1)
                    val stepY = (h / 20).coerceAtLeast(1)
                    val rows = ((h - 1) / stepY) + 1
                    // Samples spread across the whole page: the full row is read and then thinned, because
                    // reading a narrow strip at x=0 measures the left margin and calls every page blank.
                    // Every sampled row counts too: a title page is paper at the top and ink at the bottom.
                    val px = IntArray(((w - 1) / stepX + 1) * rows)
                    val row = IntArray(w)
                    var i = 0
                    var y = 0
                    while (y < h) {
                        bmp.getPixels(row, 0, w, 0, y, w, 1)
                        var x = 0
                        while (x < w) { px[i++] = row[x]; x += stepX }
                        y += stepY
                    }
                    val tone = com.iamahmedgamal.reader.data.Covers.tone(if (i == px.size) px else px.copyOf(i))
                    bmp.asImageBitmap() to com.iamahmedgamal.reader.data.Covers.style(tone)
                }
            }.getOrNull()
        }
    }
    }
    val loadedPage = page
    Box(
        modifier.clip(shape).background(pair.first),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxHeight().width(4.dp).align(Alignment.CenterStart).background(pair.second))
        if (compact) Icon(painterResource(R.drawable.readvoxa_mark), contentDescription = null,
            tint = Color.White.copy(alpha = .94f), modifier = Modifier.size(30.dp))
        else Text(r.title, color = Color(0xFFFFFFFF).copy(alpha = .94f), fontSize = 15.sp, maxLines = 4,
            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(8.dp))
        if (loadedPage != null && loadedPage.second != com.iamahmedgamal.reader.data.Covers.Style.DRAWN) {
            Image(loadedPage.first, contentDescription = null, modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Crop)
            // a thin edge, so a page that is all paper still has a boundary against the shelf
            Box(Modifier.matchParentSize().border(1.dp, Color.Black.copy(alpha = .14f), shape))
            if (!compact && loadedPage.second == com.iamahmedgamal.reader.data.Covers.Style.IMAGE_WITH_TITLE) {
                // a title page is mostly paper: the drawn title stays, as a band over the bottom of the
                // image, rather than a cell of blank margin
                // the band is opaque enough to read over a page of text, and it sits under a short scrim so
                // it does not cut a line of the page in half at its top edge
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(min = 34.dp)
                        .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = .0f), Color.White.copy(alpha = .96f))))
                        .padding(top = 10.dp)
                        .background(Color.White.copy(alpha = .96f))
                        .padding(6.dp),
                ) {
                    Text(r.title, color = Color(0xFF1A1A1A), fontSize = 12.sp, maxLines = 3,
                        overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

/** One explicit listening action; ordinary shelf rows only open the document. */
@Composable
private fun ContinueCard(r: LibRow, onOpen: (LibRow) -> Unit, onListen: (LibRow) -> Unit, canRequestAudio: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val listen = canRequestAudio && r.status != LibraryView.Status.SCANNING
    val label = if (!listen) {
        if (r.status == LibraryView.Status.READING && !r.finished) R.string.lib_resume_reading else R.string.lib_open_document
    } else when (com.iamahmedgamal.reader.data.Library.action(
            finished = r.finished, started = r.status == LibraryView.Status.READING)) {
            com.iamahmedgamal.reader.data.Library.Action.START_OVER -> R.string.lib_start_over
            com.iamahmedgamal.reader.data.Library.Action.START -> R.string.lib_start
            com.iamahmedgamal.reader.data.Library.Action.CONTINUE -> R.string.lib_chip_continue
        }
    Card(Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(12.dp)) {
            // Preserve legible title and a 48dp action at 320dp and larger accessibility type.
            val stack = maxWidth < 340.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.3f
            val meta: @Composable () -> Unit = {
                Text(r.title, style = MaterialTheme.typography.titleMedium, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                RowSupport(r, scheme.onPrimaryContainer)
                if (listen) r.timeLeft?.let {
                    Text(com.iamahmedgamal.reader.tools.TextTools.digitsToWestern(it), fontSize = 15.sp, color = scheme.onPrimaryContainer)
                }
            }
            val action: @Composable (Modifier) -> Unit = { modifier ->
                Button(
                    onClick = { if (listen) onListen(r) else onOpen(r) },
                    modifier = modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                    shape = RoundedCornerShape(20.dp),
                ) { Text(stringResource(label), maxLines = if (stack) Int.MAX_VALUE else 2) }
            }
            if (stack) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Cover(r, Modifier.width(56.dp).height(78.dp), compact = true)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) { meta() }
                    }
                    action(Modifier.fillMaxWidth())
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Cover(r, Modifier.width(56.dp).height(78.dp), compact = true)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) { meta() }
                    Spacer(Modifier.width(8.dp))
                    action(Modifier.widthIn(max = 152.dp))
                }
            }
        }
    }
}

@Composable
private fun kindLabel(kind: LibraryView.Kind): String = when (kind) {
        LibraryView.Kind.PDF -> stringResource(R.string.kind_pdf)
        LibraryView.Kind.EPUB -> stringResource(R.string.kind_epub)
        LibraryView.Kind.DOCX -> stringResource(R.string.kind_docx)
        LibraryView.Kind.TEXT -> stringResource(R.string.kind_text)
        LibraryView.Kind.LINK -> stringResource(R.string.kind_link)
        LibraryView.Kind.UNKNOWN -> ""
    }

@Composable
private fun RowSupport(r: LibRow, ink: Color) {
    val kind = kindLabel(r.kind)
    val bits = ArrayList<String>()
    if (kind.isNotBlank()) bits.add(kind)
    when {
        r.position.startsWith("p") -> bits.add(numberLabel(R.string.lib_page, r.position.drop(1).toIntOrNull() ?: 0))
        r.position.startsWith("c") -> bits.add(numberLabel(R.string.lib_chapter_pos, r.position.drop(1).toIntOrNull() ?: 0))
    }
    if (r.position.isBlank() || r.status == LibraryView.Status.SCANNING) bits.add(stringResource(when (r.status) {
        LibraryView.Status.NEW -> R.string.lib_status_new
        LibraryView.Status.READING -> R.string.lib_status_reading
        LibraryView.Status.SCANNING -> R.string.lib_status_scanning
    }))
    Column {
        // what the file is and where he got to is support, not the point: secondary ink, so the title and
        // the note are the two things that read first
        Text(bits.joinToString(" · "), fontSize = 15.sp, color = ink)
        // the chip «كمل» asks the question by existing, so the card carries the statement: the question
        // form on top of the chip was the same sentence twice, and it wrapped a lone «هنا؟» onto its own line
        r.note?.let {
            Text(com.iamahmedgamal.reader.tools.TextTools.digitsToWestern(it), fontSize = 15.sp, color = ink)
        }
        if (r.status == LibraryView.Status.SCANNING && r.scanTotal > 0) {
            ScanProgress(r.scanDone, r.scanTotal, Modifier.fillMaxWidth().padding(top = 6.dp))
            Text(numberLabel(R.string.lib_scanning_progress, r.scanDone, r.scanTotal),
                fontSize = 15.sp, color = ink)
        }
    }
}

/** Animate only changes in measured scan progress. Compose's duration scale honours the
 * system animation setting; there is no repeating decoration. First render starts at the known value. */
@Composable
private fun ScanProgress(done: Int, total: Int, modifier: Modifier) {
    val target = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
    val progress by animateFloatAsState(target, animationSpec = tween(180), label = "scanProgress")
    LinearProgressIndicator(progress = { progress }, modifier = modifier)
}

@Composable
private fun FirstBook(busy: Boolean, onPick: () -> Unit, showImportProgress: Boolean, canRequestAudio: Boolean) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Original, theme-tinted book illustration; the existing toolbar owns the approved brand mark.
        // Small type screens keep the artwork; accessibility type leaves more space for the action.
        Icon(painterResource(R.drawable.readvox_first_book), contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(if (LocalDensity.current.fontScale >= 1.3f) 72.dp else 116.dp))
        Text(stringResource(R.string.lib_empty_title), style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Text(stringResource(R.string.lib_empty_body), style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onPick, Modifier.widthIn(max = 420.dp).fillMaxWidth().heightIn(min = 48.dp),
            enabled = !busy, shape = RoundedCornerShape(12.dp)) {
            Icon(Icons.Default.FileOpen, null); Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.lib_add))
        }
        Text(stringResource(R.string.lib_scan_hint), fontSize = 15.sp, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(if (canRequestAudio) R.string.lib_ready_tagline else R.string.lib_audio_unavailable),
            fontSize = 15.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (busy && showImportProgress) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(stringResource(R.string.importing), fontSize = 15.sp)
        }
    }
}

/** The one sheet behind "أضف كتاب": three rows, one decision, nothing else on it. */
@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
private fun AddSheet(onDismiss: () -> Unit, onPick: () -> Unit, onLink: () -> Unit, onText: () -> Unit) {
    // A sheet, not a dialog: it comes up from the bottom edge with a handle he can pull, which is what the
    // approved concept draws and what a phone user already knows how to dismiss. The handle lives in the
    // body so a test frame renders exactly what the sheet shows.
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
        dragHandle = null,
    ) { AddSheetBody(onPick, onLink, onText) }
}

/** The sheet's content, apart from the sheet that shows it, so it can be rendered in a test frame. */
@Composable
internal fun AddSheetBody(onPick: () -> Unit, onLink: () -> Unit, onText: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 26.dp)) {
        // the concept's handle: a short bar at the top edge that says this panel can be pulled down
        Box(Modifier.padding(top = 10.dp, bottom = 12.dp).align(Alignment.CenterHorizontally)
            .width(36.dp).height(4.dp)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(2.dp))
            // Material's own handle colour: onSurfaceVariant at 40 percent. outlineVariant was the faintest
            // token in the scheme on the lightest surface, and a handle nobody sees is a handle nobody pulls.
            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)))
        Text(stringResource(R.string.lib_add),
            Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
            fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
        AddRow(Icons.Default.FileOpen, stringResource(R.string.add_file), stringResource(R.string.add_file_desc), onPick)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        AddRow(Icons.Default.Link, stringResource(R.string.add_link), stringResource(R.string.add_link_desc), onLink)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        AddRow(Icons.Default.ContentPaste, stringResource(R.string.add_text), stringResource(R.string.add_text_desc), onText)
        // what happens to the file, before he picks it: where it goes, and that a scan is slow
        Text(stringResource(R.string.add_note), Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp),
            fontSize = 15.sp, style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AddRow(icon: androidx.compose.ui.graphics.vector.ImageVector, name: String, detail: String, onClick: () -> Unit) {
    // a 42dp tile per row, from the concept: at arm's length on a phone the tile is the thing the eye lands
    // on, and three rows of bare icons look like a list of settings rather than three ways to add a book
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(21.dp), tint = MaterialTheme.colorScheme.onSurface)
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(name, fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
            Text(detail, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 3.dp))
        }
    }
}

/** Deleting a book is behind the row's menu: it is not the thing he came to the row to do. */
@Composable
private fun RowMenu(onDelete: () -> Unit, onDropScan: (() -> Unit)? = null) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton({ open = true }, Modifier.size(48.dp)) { Icon(Icons.Default.MoreVert, stringResource(R.string.more_actions), Modifier.size(18.dp)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.delete)) },
                leadingIcon = { Icon(Icons.Default.Delete, null) },
                onClick = { open = false; onDelete() })
            if (onDropScan != null) DropdownMenuItem(text = { Text(stringResource(R.string.drop_scan)) },
                onClick = { open = false; onDropScan() })
        }
    }
}

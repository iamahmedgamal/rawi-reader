package com.iamahmedgamal.reader

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.iamahmedgamal.reader.data.DocMeta
import com.iamahmedgamal.reader.data.Covers
import com.iamahmedgamal.reader.data.Store
import com.iamahmedgamal.reader.extract.Importer
import com.iamahmedgamal.reader.player.Reader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private companion object {
        /** The licence name exactly as it appears in the Arabic string, so the tappable span is that text. */
        const val LICENCE_LINK_TEXT = "CC BY-SA 4.0"
        const val LICENCE_URL = "https://creativecommons.org/licenses/by-sa/4.0/"
    }
    private lateinit var store: Store
    private lateinit var importer: Importer
    private var docs by mutableStateOf(emptyList<DocMeta>())
    private var busy by mutableStateOf(false)
    private var errorMsg by mutableStateOf<String?>(null)
    // A PDF that needs a password: the file to retry, what kind it was, and whether a password was already
    // typed for it. The password itself is never kept here - it goes from the field to the importer once.
    private var lockedPdf by mutableStateOf<com.iamahmedgamal.reader.extract.PendingPdfImport<Uri>?>(null)
    private var screen by mutableStateOf("library")
    // The review screen: what the file is, and the two things about it that change what he will hear,
    // stated once before the reader opens. Null when no import is waiting to be reviewed.
    private var reviewDoc by mutableStateOf<com.iamahmedgamal.reader.data.Doc?>(null)
    private var reviewMachineRead by mutableStateOf(false)
    private var reviewPreview by mutableStateOf("")
    private var themeMode by mutableStateOf(0)
    // the reading keeps the phone awake through a notification, so a refused permission is not fatal but
    // it does cost him the stop button outside the app: say so once, in one line, instead of swallowing it
    private var notifBlocked by mutableStateOf(false)
    // the voice is checked when a book arrives, not when he first presses play: a book that cannot be read
    // aloud should say so while he is still holding the file, and offer the picker right there
    private var pendingVoice by mutableStateOf(false)
    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notifBlocked = !granted
    }

    /**
     * How long is left in a book, in words at the pace this book was actually listened at.
     *
     * Nothing until the store has five minutes of real listening on it: an estimate from a guessed speed is
     * worse than silence, and a number that appears after he has listened reads as knowledge, not a guess.
     */
    private fun timeLeftFor(id: String): String? {
        val wordsHeard = store.listenedWords(id)
        val listenedMs = store.listenedMs(id)
        if (listenedMs < com.iamahmedgamal.reader.data.Library.PACE_FLOOR_MS) return null
        val d = store.load(id) ?: return null
        val p = store.progress(id)
        var wordsLeft = 0
        d.chapters.forEachIndexed { i, c ->
            if (i < p.chapter) return@forEachIndexed
            val sentences = com.iamahmedgamal.reader.extract.Text.sentences(c.text)
            val from = if (i == p.chapter) p.sentence.coerceAtLeast(0) else 0
            for (j in from until sentences.size) {
                wordsLeft += sentences[j].trim().split(Regex("\\s+")).count { it.isNotEmpty() }
            }
        }
        return com.iamahmedgamal.reader.data.Library.minutesLeft(wordsLeft, wordsHeard, listenedMs)
            ?.let { String.format(java.util.Locale.US, getString(R.string.lib_time_left), it) }
    }

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.iamahmedgamal.reader.ui.LocaleChoice.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        store = Store(this)
        importer = Importer(this, store)
        themeMode = store.theme
        val pendingOcr = store.pendingOcr()
        docs = store.list()
        if (pendingOcr.isNotEmpty()) com.iamahmedgamal.reader.extract.OcrService.start(this)
        if (Build.VERSION.SDK_INT >= 33) {
            val granted = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
            notifBlocked = !granted
            if (!granted) runCatching { notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }
        } else {
            // before 13 the permission is granted at install, but the channel itself can still be off
            notifBlocked = !androidx.core.app.NotificationManagerCompat.from(this).areNotificationsEnabled()
        }
        handle(intent)
        setContent {
            // the mapping lives in ui/ThemeChoice so a JVM check can hold it, and the pure-black palette
            // follows the same mode rather than being decided twice
            val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
            val dark = com.iamahmedgamal.reader.ui.ThemeChoice.dark(themeMode, systemDark)
            // one palette, named in full: see ui/Palette.kt for why six slots was not enough
            val scheme = if (!dark) com.iamahmedgamal.reader.ui.Palette.light()
            else com.iamahmedgamal.reader.ui.Palette.dark(com.iamahmedgamal.reader.ui.ThemeChoice.amoled(themeMode))
            MaterialTheme(colorScheme = scheme) {
                Surface(Modifier.fillMaxSize()) { App() }
            }
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handle(intent) }

    private fun handle(i: Intent) {
        when (i.action) {
            Intent.ACTION_SEND -> {
                val stream: Uri? = if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                else @Suppress("DEPRECATION") i.getParcelableExtra(Intent.EXTRA_STREAM)
                val text = i.getStringExtra(Intent.EXTRA_TEXT)
                when {
                    stream != null -> importUri(stream, i.type)
                    text != null -> importSharedText(text, i.getStringExtra(Intent.EXTRA_SUBJECT))
                }
            }
            Intent.ACTION_VIEW -> i.data?.let { importUri(it, i.type) }
        }
        i.action = null
    }

    private fun importSharedText(text: String, subject: String?) {
        // A shared link usually comes with a headline; ShareText decides article link or plain text.
        when (val r = com.iamahmedgamal.reader.extract.ShareText.route(text)) {
            is com.iamahmedgamal.reader.extract.ShareText.Route.Link -> run(url_ = r.url)
            is com.iamahmedgamal.reader.extract.ShareText.Route.Plain -> run(text_ = r.text, title = subject)
        }
    }

    private fun importUri(uri: Uri, mime: String?) = run(uri_ = uri, mime = mime)

    /** The plain reason behind a failed import. Never the exception's own message. */
    private fun importReason(t: Throwable): Int = when (com.iamahmedgamal.reader.extract.ImportReason.of(t)) {
        com.iamahmedgamal.reader.extract.ImportReason.NETWORK -> R.string.import_reason_network
        com.iamahmedgamal.reader.extract.ImportReason.LINK_REFUSED -> R.string.import_reason_link_refused
        com.iamahmedgamal.reader.extract.ImportReason.SERVER_ERROR -> R.string.import_reason_server_error
        com.iamahmedgamal.reader.extract.ImportReason.UNSUPPORTED -> R.string.import_reason_unsupported
        com.iamahmedgamal.reader.extract.ImportReason.NOT_ARTICLE -> R.string.import_reason_not_article
        com.iamahmedgamal.reader.extract.ImportReason.UNREADABLE -> R.string.import_reason_unreadable
        com.iamahmedgamal.reader.extract.ImportReason.EMPTY -> R.string.import_reason_empty
        com.iamahmedgamal.reader.extract.ImportReason.CANNOT_OPEN -> R.string.import_reason_cannot_open
        com.iamahmedgamal.reader.extract.ImportReason.LOCKED -> R.string.import_reason_locked
        com.iamahmedgamal.reader.extract.ImportReason.OLD_DOC -> R.string.import_reason_old_doc
        com.iamahmedgamal.reader.extract.ImportReason.TOO_LARGE -> R.string.import_reason_too_large
        else -> R.string.import_reason_other
    }

    private fun run(
        url_: String? = null,
        text_: String? = null,
        uri_: Uri? = null,
        mime: String? = null,
        title: String? = null,
        password: String? = null,
    ) {
        if (busy) return // one import at a time; repeated taps cannot launch competing jobs
        errorMsg = null // an explicit new import supersedes a previous import error
        // Keep the protected-file gate mounted during a retry; an unrelated import supersedes it.
        lockedPdf = com.iamahmedgamal.reader.extract.PendingPdfImport.begin(
            lockedPdf, uri_, mime, !password.isNullOrEmpty())
        busy = true
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    when {
                        url_ != null -> importer.fromUrl(url_)
                        uri_ != null -> importer.fromUri(uri_, mime, password = password)
                        else -> importer.fromText(text_ ?: "", title)
                    }
                }
            }
            busy = false
            docs = store.list()
            result.onSuccess { doc ->
                lockedPdf = null
                // The import lands on the review screen, not in the reader: a person who has just opened a
                // book wants to read, not to answer questions about it. Everything the file has to say
                // about itself is said here, once, and the reader opens clean.
                reviewDoc = doc
                reviewMachineRead = store.machineRead(doc.id) && !store.machineReadKept(doc.id)
                reviewPreview = doc.chapters.firstOrNull()?.text?.lineSequence()
                    ?.firstOrNull { it.isNotBlank() }?.trim()?.take(160).orEmpty()
                screen = "review"
                // Importing a document does not request speech or probe a rejected device voice.
                if (BuildConfig.DEVICE_TTS && !com.iamahmedgamal.reader.player.VoiceCatalog.installed(this@MainActivity) &&
                    !com.iamahmedgamal.reader.player.VoiceCheck.hasArabicVoice(this@MainActivity)) pendingVoice = true
            }
                .onFailure {
                    // A locked PDF is the one import failure the reader can fix on the spot, so it does not
                    // get a sentence he can do nothing with: it gets a field for the password and a retry.
                    if (com.iamahmedgamal.reader.extract.ImportReason.of(it) ==
                        com.iamahmedgamal.reader.extract.ImportReason.LOCKED && uri_ != null) {
                        lockedPdf = com.iamahmedgamal.reader.extract.PendingPdfImport.rejected(uri_, mime, !password.isNullOrEmpty())
                    } else {
                        lockedPdf = null
                        // the reader gets a reason, not the exception's own text
                        errorMsg = getString(R.string.import_failed, getString(importReason(it)))
                    }
                }
        }
    }

    private fun canRequestAudio(): Boolean = com.iamahmedgamal.reader.player.VoiceChoice.canRequestListening(
        com.iamahmedgamal.reader.player.VoiceCatalog.installed(this),
        BuildConfig.DEVICE_TTS, store.phoneVoiceChosen, neuralEnabled = store.neuralOn)

    // ---------------------------------------------------------------- UI

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun App() {
        var dialog by remember { mutableStateOf<String?>(null) }
        var rep by remember { mutableStateOf<String?>(null) }
        var pendingDelete by remember { mutableStateOf<DocMeta?>(null) }
        // the over-80 MB scan warning, shown once per book; the row keeps the button afterwards
        var bigScan by remember { mutableStateOf<DocMeta?>(null) }
        var notice by remember { mutableStateOf<String?>(null) }
        // the first run gets one screen that says what the app does and what a scan costs, once
        var intro by remember { mutableStateOf(!store.seenIntro) }
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) importUri(uri, null)
        }
        val ocr by com.iamahmedgamal.reader.extract.Ocr.progress.collectAsStateWithLifecycle()
        // one look at the list for a book whose scan is over 80 MB and has not been warned about yet
        // the chapter count on a scanned book's row changes as the OCR replaces the placeholder blocks,
        // so the list is re-read when the reading moves on instead of showing a stale total
        LaunchedEffect(ocr) { docs = store.list() }
        LaunchedEffect(docs) {
            if (bigScan == null) docs.firstOrNull {
                val b = store.scanBytes(it.id)
                b > 80L * 1024 * 1024 && store.ocrNext(it.id) == null && !store.scanWarned(it.id)
            }?.let { bigScan = it }
        }
        // Imports can arrive while the library, intro, review or reader is open. The prompt belongs
        // above all four screens, not inside ReaderScreen. Never persist the typed password.
        val pending = lockedPdf
        if (pending != null) {
            key(pending.uri, pending.mime) {
                var pw by remember { mutableStateOf("") }
                PdfPasswordPrompt(
                    password = pw,
                    wrong = pending.wrong,
                    busy = busy,
                    onPassword = { pw = it },
                    onOpen = {
                        if (lockedPdf === pending && !busy) {
                            val given = pw
                            pw = ""
                            run(uri_ = pending.uri, mime = pending.mime, password = given)
                        }
                    },
                    onCancel = { if (!busy && lockedPdf === pending) { pw = ""; lockedPdf = null } },
                )
            }
            // No background controls, screen semantics, or other dialog can be interacted with.
            return
        }
        errorMsg?.let { m -> AlertDialog(onDismissRequest = { errorMsg = null }, confirmButton = { TextButton({ errorMsg = null }) { Text(stringResource(R.string.ok)) } }, text = { Text(m) }) }
        if (intro) { IntroScreen { store.seenIntro = true; intro = false }; return }
        if (screen == "review") { ReviewScreen(); return }
        if (screen == "reader") { ReaderScreen(); return }
        if (rep != null) AlertDialog(onDismissRequest = { rep = null },
            title = { Text(stringResource(R.string.replacements_title)) },
            text = { OutlinedTextField(rep!!, { rep = it }, Modifier.fillMaxWidth().heightIn(min = 160.dp), placeholder = { Text(stringResource(R.string.replacements_hint)) }) },
            confirmButton = { TextButton({ com.iamahmedgamal.reader.data.Replacements.save(this@MainActivity, rep!!); rep = null }) { Text(stringResource(R.string.save)) } },
            dismissButton = { TextButton({ rep = null }) { Text(stringResource(R.string.cancel)) } })
        // deleting a book throws away its text, its OCR boxes and its place; one stray tap must not do that
        pendingDelete?.let { d -> AlertDialog(onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.delete)) },
            text = { Text(stringResource(R.string.delete_ask, d.title)) },
            confirmButton = { TextButton({
                if (Reader.state.value.docId == d.id) Reader.send(this@MainActivity, Reader.ACTION_STOP)
                if (store.ocrNext(d.id) != null) com.iamahmedgamal.reader.extract.OcrService.cancel(this@MainActivity, d.id)
                else store.delete(d.id)
                docs = store.list(); pendingDelete = null
            }) { Text(stringResource(R.string.delete)) } },
            dismissButton = { TextButton({ pendingDelete = null }) { Text(stringResource(R.string.cancel)) } }) }
        // a scan is never deleted silently: above 80 MB it is one warning, once, and the choice is his
        bigScan?.let { d ->
            val bytes = store.scanBytes(d.id)
            AlertDialog(onDismissRequest = { store.markScanWarned(d.id); bigScan = null },
                title = { Text(stringResource(R.string.scan_big_title)) },
                text = { Text(stringResource(R.string.scan_big_body, d.title, com.iamahmedgamal.reader.data.Sizes.text(bytes))) },
                confirmButton = { TextButton({
                    val dropped = store.dropScan(d.id)
                    if (dropped) store.markScanWarned(d.id)
                    docs = store.list(); bigScan = null
                    notice = getString(if (dropped) R.string.scan_dropped else R.string.scan_drop_failed)
                }) { Text(stringResource(R.string.drop_scan)) } },
                dismissButton = { TextButton({ store.markScanWarned(d.id); bigScan = null }) { Text(stringResource(R.string.keep_scan)) } }) }
        notice?.let { m -> AlertDialog(onDismissRequest = { notice = null }, confirmButton = { TextButton({ notice = null }) { Text(stringResource(R.string.ok)) } }, text = { Text(m) }) }
        Scaffold(topBar = {
            // the bar is its own composable so a frame can render it: it holds the gear that opens the
            // settings sheet, and a control nobody has looked at is a control nobody knows is there
            com.iamahmedgamal.reader.ui.LibraryTopBar(
                onTools = { startActivity(Intent(this@MainActivity, com.iamahmedgamal.reader.tools.ToolsActivity::class.java)) },
                onLang = { dialog = "lang" },
                onReplacements = { rep = com.iamahmedgamal.reader.data.Replacements.load(this@MainActivity) },
                onSettings = { dialog = "settings" },
            )
        }) { pad ->
            Column(Modifier.padding(pad).fillMaxSize()) {
                val ocrNow = ocr
                // Covers are rendered after the import is already finished, a few per launch, and never on
                // the main thread: the shelf shows the drawn cover until each one lands.
                var coverTick by remember { mutableStateOf(0) }
                LaunchedEffect(docs, coverTick) {
                    val todo = Covers.missing(
                        docs.map { it.id },
                        hasScan = { store.sourcePdf(it).isFile },
                        hasCover = { store.coverOf(it) != null },
                        failed = { store.coverFailed(it) },
                    )
                    if (todo.isEmpty()) return@LaunchedEffect
                    withContext(Dispatchers.IO) {
                        todo.forEach { id ->
                            // a scan that will not render is remembered as such: retrying it on every
                            // launch would spend the same work to reach the same drawn cover
                            if (Covers.render(store.sourcePdf(id), store.coverFile(id)) == null) {
                                store.markCoverFailed(id)
                            }
                        }
                    }
                    coverTick++
                }
                val rows = remember(docs, ocrNow.done, ocrNow.total, coverTick) {
                    com.iamahmedgamal.reader.data.Library.order(docs) { store.openedAt(it) }.map { d ->
                        val p = store.progress(d.id)
                        LibRow(
                            id = d.id,
                            title = com.iamahmedgamal.reader.ui.Titles.show(d.title),
                            kind = com.iamahmedgamal.reader.ui.LibraryView.kindOf(d.kind),
                            status = com.iamahmedgamal.reader.ui.LibraryView.statusOf(
                                started = p.chapter > 0 || p.sentence > 0,
                                scanning = ocrNow.docId == d.id && ocrNow.total > 0),
                            position = com.iamahmedgamal.reader.ui.LibraryView.positionOf(store.savedPage(d.id), p.chapter),
                            scanDone = if (ocrNow.docId == d.id) ocrNow.done else 0,
                            scanTotal = if (ocrNow.docId == d.id) ocrNow.total else 0,
                            // the page-reading stop is the more urgent line: it is the reason the book is
                            // still being prepared, so it wins over a moved place
                            // the card carries the statement and the chip asks the question, so the card
                            // gets the full sentence; a shelf cell is a label under a cover, so it gets the
                            // short one that fits there without wrapping a number onto its own line
                            note = store.ocrNote(d.id)?.let { getString(R.string.ocr_stopped_short, it) }
                                ?: store.clampNote(d.id),
                            cellNote = store.ocrNote(d.id)?.let { getString(R.string.ocr_stopped_cell, it) }
                                ?: store.clampNote(d.id),
                            finished = store.finished(d.id),
                            coverPath = store.coverOf(d.id),
                            // only for the book on the card, and only once this book has a measured pace
                            timeLeft = if (d.id == docs.firstOrNull()?.id) timeLeftFor(d.id) else null,
                        )
                    }
                }
                LibraryScreen(
                    rows = rows,
                    busy = busy,
                    showImportProgress = lockedPdf == null,
                    canRequestAudio = canRequestAudio(),
                    onPick = {
                        // msword is here so an old .doc shows up and gets told to convert, instead of being
                        // invisible in the picker with no explanation
                        picker.launch(arrayOf("application/pdf", "application/epub+zip",
                            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                            "application/msword", "text/plain"))
                    },
                    onLink = { dialog = "link" },
                    onText = { dialog = "text" },
                    onOpen = { r -> Reader.open(this@MainActivity, r.id, play = false); screen = "reader" },
                    // Re-check on tap: a pack may have disappeared since the shelf was drawn.
                    onListen = { r -> Reader.open(this@MainActivity, r.id, play = canRequestAudio()); screen = "reader" },
                    onDelete = { r -> pendingDelete = docs.firstOrNull { it.id == r.id } },
                    onDropScan = { r ->
                        val dropped = store.dropScan(r.id); docs = store.list()
                        notice = getString(if (dropped) R.string.scan_dropped else R.string.scan_drop_failed)
                    },
                    scanBytesOf = { id -> if (store.ocrNext(id) != null) 0L else store.scanBytes(id) },
                )
            }
        }
        when (dialog) {
            "link" -> InputDialog(stringResource(R.string.link_hint), false, { dialog = null }) { v, _ -> dialog = null; run(url_ = v.trim()) }
            "text" -> InputDialog(stringResource(R.string.text_hint), true, { dialog = null }) { v, t -> dialog = null; run(text_ = v, title = t) }
            "settings" -> {
                // The old optional harakat model is used only by a private legacy-voice lab.
                // Normal builds carry no legacy voice; do not offer a useless 82MB download.
                val legacyLab = remember { com.iamahmedgamal.reader.player.TinyVoca.installed(this@MainActivity) }
                val dl = remember(legacyLab) { if (legacyLab) com.iamahmedgamal.reader.player.DiacritizerDownload(this@MainActivity) else null }
                var dstate by remember(dl) { mutableStateOf<com.iamahmedgamal.reader.player.Diacritizer.Status?>(null) }
                val settingsScope = rememberCoroutineScope()
                LaunchedEffect(dl) {
                    if (dl != null) while (true) {
                        dstate = withContext(Dispatchers.IO) { dl.status() }
                        kotlinx.coroutines.delay(1200)
                    }
                }
                com.iamahmedgamal.reader.ui.SettingsSheet(
                    mode = themeMode,
                    onPick = { m -> themeMode = m; store.theme = m },
                    onDismiss = { dialog = null },
                    diacritizer = dstate,
                    onDiacritizer = { dl?.let { download -> settingsScope.launch { dstate = withContext(Dispatchers.IO) { download.start(); download.status() } } } },
                    onLanguage = { dialog = "lang" },
                    onNarratorPack = { dialog = "voice" },
                    onPlayStore = if (BuildConfig.ISOLATED_LAB) null else {
                        { if (!com.iamahmedgamal.reader.data.PlayStore.open(this@MainActivity)) errorMsg = getString(R.string.play_store_unavailable) }
                    },
                )
            }
            "voice" -> VoicePicker(this@MainActivity, store) { dialog = null }
            "narrator" -> com.iamahmedgamal.reader.ui.NarratorPackDialog(
                onDismiss = { dialog = null },
                onReady = {
                    store.phoneVoiceChosen = false
                    if (Reader.state.value.docId != null) Reader.send(this@MainActivity, Reader.ACTION_MODEL_REFRESH)
                }
            )
            "lang" -> LangDialog(
                current = com.iamahmedgamal.reader.ui.LocaleChoice.stored(this@MainActivity),
                dismiss = { dialog = null }
            ) { tag ->
                com.iamahmedgamal.reader.ui.LocaleChoice.setChoice(this@MainActivity, tag)
                dialog = null; recreate()
            }
        }
    }

    /** The language setting: follow the phone, or pin Arabic or English. */
    @Composable
    fun LangDialog(current: String?, dismiss: () -> Unit, pick: (String?) -> Unit) {
        val options = listOf(
            null to R.string.lang_device,
            com.iamahmedgamal.reader.ui.LangTag.AR to R.string.lang_ar,
            com.iamahmedgamal.reader.ui.LangTag.EN to R.string.lang_en
        )
        AlertDialog(onDismissRequest = dismiss,
            confirmButton = { TextButton(dismiss) { Text(stringResource(R.string.cancel)) } },
            title = { Text(stringResource(R.string.lang_title)) },
            text = {
                Column {
                    options.forEach { (tag, label) ->
                        ListItem(
                            headlineContent = { Text(stringResource(label)) },
                            trailingContent = {
                                RadioButton(selected = current == tag, onClick = { pick(tag) })
                            },
                            modifier = Modifier.clickable { pick(tag) }
                        )
                    }
                }
            })
    }

    @Composable
    fun InputDialog(hint: String, withTitle: Boolean, dismiss: () -> Unit, ok: (String, String) -> Unit) {
        var v by remember { mutableStateOf("") }
        var t by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = dismiss,
            confirmButton = { TextButton({ ok(v, t) }, enabled = v.isNotBlank()) { Text(stringResource(R.string.import_action)) } },
            dismissButton = { TextButton(dismiss) { Text(stringResource(R.string.cancel)) } },
            text = {
                Column {
                    if (withTitle) OutlinedTextField(t, { t = it }, label = { Text(stringResource(R.string.title_hint)) }, singleLine = true)
                    OutlinedTextField(v, { v = it }, label = { Text(hint) }, minLines = if (withTitle) 6 else 1)
                }
            })
    }

    /**
     * First run, once. Says what the app does and, plainly, what a scanned book costs in time: the wait
     * is the thing a new reader is most likely to read as a hang. Colours come from the theme only, so it
     * sits right in the dark theme like every other screen.
     */
    @Composable
    fun IntroScreen(onDone: () -> Unit) {
        Scaffold { pad ->
            Column(
                Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                Text(stringResource(R.string.intro_title), style = MaterialTheme.typography.headlineMedium)
                IntroPoint(Icons.Default.FileOpen, stringResource(R.string.intro_import_title), stringResource(R.string.intro_import))
                IntroPoint(Icons.Default.List, stringResource(R.string.intro_scan_title), stringResource(R.string.intro_scan))
                IntroPoint(Icons.Default.RecordVoiceOver, stringResource(R.string.intro_voice_title), stringResource(R.string.intro_voice))
                IntroPoint(Icons.Default.Warning, stringResource(R.string.intro_battery_title), stringResource(R.string.intro_battery))
                FilledTonalButton(onDone, Modifier.fillMaxWidth()) { Text(stringResource(R.string.intro_start)) }
                // The word list the OCR repairs itself against is CC BY-SA 4.0, which requires attribution
                // visible to the user. There is no About screen and one is not being invented, so it lives
                // here, on the last thing a first run shows, as one line with the licence name itself as the
                // link: the URL costs no space, and the sentence claims nothing the build cannot back up.
                CreditLine(
                    text = stringResource(R.string.intro_credit),
                    link = LICENCE_LINK_TEXT,
                    url = LICENCE_URL,
                )
            }
        }
    }

    /**
     * One paragraph with one tappable span. ClickableText is used rather than three Texts in a Row because
     * the sentence is Arabic with Latin words inside it: split into pieces, the bidi order falls apart.
     */
    @Composable
    private fun CreditLine(text: String, link: String, url: String) {
        val open = LocalUriHandler.current
        val accent = MaterialTheme.colorScheme.primary
        val annotated = remember(text, link, accent) {
            buildAnnotatedString {
                append(text)
                val start = text.indexOf(link)
                if (start >= 0) {
                    addStyle(SpanStyle(color = accent, textDecoration = TextDecoration.Underline), start, start + link.length)
                    addStringAnnotation("licence", url, start, start + link.length)
                }
            }
        }
        ClickableText(
            text = annotated,
            style = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
            onClick = { offset ->
                annotated.getStringAnnotations("licence", offset, offset).firstOrNull()?.let { a ->
                    runCatching { open.openUri(a.item) }
                }
            },
        )
    }

    @Composable
    private fun IntroPoint(icon: ImageVector, title: String, body: String) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(body, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    /**
     * Re-derive a book's chapters from the text it arrived with, under the tashkeel rule the reader chose.
     *
     * Per chapter when the extractor gave one raw text per chapter, so an EPUB keeps the spine structure
     * that gave it its chapters; the whole book's text otherwise, which re-chapterizes and can move the
     * boundaries. Nothing is guessed: a book with no stored raw text keeps what it has.
     */
    private fun applyTashkeel(id: String, keep: Boolean) {
        store.setKeepTashkeel(id, keep)
        val perChapter = store.rawChapters(id)
        val whole = store.rawText(id)
        lifecycleScope.launch {
            val d = store.load(id) ?: return@launch
            val texts: List<String>? = withContext(Dispatchers.IO) {
                when {
                    perChapter != null && perChapter.size == d.chapters.size ->
                        perChapter.map { com.iamahmedgamal.reader.extract.ArabicFix.normalize(
                            com.iamahmedgamal.reader.extract.Text.clean(it), keep) }
                    whole != null ->
                        com.iamahmedgamal.reader.extract.Text.chapterize(
                            com.iamahmedgamal.reader.extract.ArabicFix.normalize(
                                com.iamahmedgamal.reader.extract.Text.clean(whole), keep), d.title)
                            .map { it.text }
                    else -> null
                }
            }
            if (texts != null) {
                withContext(Dispatchers.IO) { store.replaceChapterTexts(id, texts) }
                // the player holds the old text: reload asks it to read the book again rather than answer
                // "already open" and keep reading what it had
                Reader.open(this@MainActivity, id, play = false, reload = true)
            }
        }
    }

    /**
     * What the file is, before it is read: title, size, the first line, and at most two notices, each with
     * the decision it implies. Nothing here blocks the import; the book is already on the shelf.
     */
    @Composable
    private fun ReviewScreen() {
        val d = reviewDoc
        if (d == null) { screen = "library"; return }
        val pages = store.unreadable(d.id)?.second ?: 0
        val chapters = d.chapters.size
        val pagesText = resources.getQuantityString(R.plurals.review_pages, pages.coerceAtLeast(1), pages)
        val chaptersText = resources.getQuantityString(R.plurals.review_chapters, chapters.coerceAtLeast(1), chapters)
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp)
        ) {
            Text(stringResource(R.string.review_title), style = MaterialTheme.typography.titleLarge)
            Text(
                d.title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 12.dp)
            )
            Text(
                if (pages > 0) stringResource(R.string.review_meta, pagesText, chaptersText) else chaptersText,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 4.dp)
            )
            if (reviewPreview.isNotBlank()) {
                Text(
                    reviewPreview,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }
            // a scan is prepared in the background, so its notice is information, not a decision
            if (store.ocrNext(d.id) != null) {
                ReviewNotice(stringResource(R.string.review_scanned))
                // Pause at a page boundary and preserve the source and committed chapters.
                TextButton({
                    com.iamahmedgamal.reader.extract.OcrService.pause(this@MainActivity, d.id)
                    reviewDoc = null
                    reviewMachineRead = false
                    docs = store.list()
                    screen = "library"
                }) { Text(stringResource(R.string.ocr_pause_keep)) }
            }
            store.unreadable(d.id)?.let { (bad, total) ->
                if (bad > 0) ReviewNotice(
                    resources.getQuantityString(R.plurals.import_unreadable_pages, bad, bad, total)
                )
            }
            if (reviewMachineRead) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.padding(top = 12.dp).fillMaxWidth()
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            stringResource(R.string.import_machine_read),
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            Button({
                                store.markMachineReadKept(d.id)
                                reviewMachineRead = false
                            }) { Text(stringResource(R.string.import_machine_read_keep)) }
                            TextButton({
                                reviewDoc = null
                                reviewMachineRead = false
                                docs = store.list()
                                screen = "library"
                            }) { Text(stringResource(R.string.import_machine_read_other)) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Button(
                {
                    // from here on the book is one the reader has seen and accepted
                    store.markReviewed(d.id)
                    reviewDoc = null
                    reviewMachineRead = false
                    Reader.open(this@MainActivity, d.id, play = false)
                    screen = "reader"
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.review_start)) }
            TextButton(
                {
                    reviewDoc = null
                    reviewMachineRead = false
                    docs = store.list()
                    screen = "library"
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.review_another)) }
        }
    }

    @Composable
    private fun ReviewNotice(text: String) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.padding(top = 12.dp).fillMaxWidth()
        ) {
            Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
        }
    }

    @Composable
    fun ReaderScreen() {
        val st by Reader.state.collectAsStateWithLifecycle()
        val ocr by com.iamahmedgamal.reader.extract.Ocr.progress.collectAsStateWithLifecycle()
        // Playback's OCR polling intentionally stops when there is no listening intent.
        // A visible text-only reader still needs its completed/stopped checkpoint, without
        // starting audio or reloading the book on every page.
        LaunchedEffect(st.docId, st.preparing, st.playing, ocr) {
            val id = st.docId ?: return@LaunchedEffect
            if (st.preparing && !st.playing && (store.ocrNext(id) == null || store.ocrNote(id) != null)) {
                Reader.open(this@MainActivity, id, play = false, reload = true)
            }
        }
        val liveOcrDone = if (ocr.docId != null && ocr.docId == st.docId) ocr.done else st.preparingDone
        val liveOcrTotal = if (ocr.docId != null && ocr.docId == st.docId) ocr.total else st.preparingTotal
        var chapters by remember { mutableStateOf(false) }
        var timer by remember { mutableStateOf(false) }
        var voice by remember { mutableStateOf(false) }
        var speed by remember { mutableStateOf(false) }
        var voiceNotice by remember { mutableStateOf(false) }
        // The bundled voice is the voice. When it is in the APK there is nothing to choose, so the list of the
        // phone voices is not offered at all: a menu of voices beside a bundled one is a menu with no meaning.
        var bundledVoice by remember { mutableStateOf(com.iamahmedgamal.reader.player.VoiceCatalog.installed(this@MainActivity)) }
        var pack by remember { mutableStateOf(false) }
        // The reading size and leading belong to the reader, not to the phone's system text size: he sets
        // them while reading, and they are the same on the next book. Percentages, stored, applied by both
        // reading surfaces - the sentence column and the paginated page.
        var textPct by remember { mutableStateOf(com.iamahmedgamal.reader.ui.TextSizePrefs.size(this@MainActivity)) }
        var leadPct by remember { mutableStateOf(com.iamahmedgamal.reader.ui.TextSizePrefs.lead(this@MainActivity)) }
        var spacing by remember { mutableStateOf(false) }
        var accessibleText by remember { mutableStateOf(false) }
        var details by remember { mutableStateOf(false) }
        val timerLabel = when {
            st.timerEndsAt < 0 -> stringResource(R.string.timer_end_chapter)
            st.timerEndsAt > 0 -> java.lang.String.format(java.util.Locale.US, stringResource(R.string.minutes),
                (((st.timerEndsAt - System.currentTimeMillis()) / 60000).coerceAtLeast(0) + 1).toInt())
            else -> null
        }
        var search by remember { mutableStateOf(false) }
        LaunchedEffect(pendingVoice) {
            if (pendingVoice) {
                pendingVoice = false
                voiceNotice = true
                // A private listening test must not open the rejected phone-voice picker automatically.
                if (!BuildConfig.ISOLATED_LAB && BuildConfig.DEVICE_TTS) voice = true
            }
        }
        val chapterPosition = com.iamahmedgamal.reader.ui.ReaderChapterPosition.from(
            st.sentIdx, st.sentCount, st.chapterIdx, st.chapterTitles.size, st.bookFinished)
        val narratorSetupNeeded = !com.iamahmedgamal.reader.player.VoiceChoice.canRequestListening(
            bundledVoice, BuildConfig.DEVICE_TTS, store.phoneVoiceChosen, neuralEnabled = store.neuralOn)
        val showNarratorSetup = narratorSetupNeeded && !st.playing
        androidx.activity.compose.BackHandler { screen = "library"; docs = store.list() }
        Scaffold(topBar = {
            ReaderBar(st.title, st.chapterIdx, st.chapterTitles.size,
                chapterPosition?.percent ?: -1,
                onBack = { screen = "library"; docs = store.list() },
                onChapters = { chapters = true },
                onSearch = { search = true },
                onVoice = { voice = true })
        }, bottomBar = {
            ReaderPlayerRail(
                playing = st.playing, rateLabel = com.iamahmedgamal.reader.player.SpeedChoice.label(st.rate),
                timerLabel = timerLabel,
                voiceLoading = st.voiceLoading,
                onNarratorSetup = if (showNarratorSetup) ({ voice = true }) else null,
                onVoice = { voice = true },
                onPrevious = { Reader.send(this@MainActivity, Reader.ACTION_PREV) },
                onToggle = {
                    Reader.send(this@MainActivity, Reader.ACTION_TOGGLE)
                },
                onNext = { Reader.send(this@MainActivity, Reader.ACTION_NEXT) },
                onSpeed = { speed = true }, onTimer = { timer = true },
                onDisplay = { spacing = true }, onDetails = { details = true },
            )
        }) { pad ->
            BoxWithConstraints(Modifier.padding(pad).fillMaxSize().padding(horizontal = 16.dp)) {
            val statusLimit = maxHeight * .34f
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.fillMaxWidth().heightIn(max = statusLimit).verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                // where he is in the book belongs at the top, not next to the controls: it is the one
                // thing he glances at, and the bar costs a line instead of a row of its own
                if (chapterPosition != null) {
                    LinearProgressIndicator(progress = { chapterPosition.fraction },
                        Modifier.fillMaxWidth().height(3.dp), strokeCap = androidx.compose.ui.graphics.StrokeCap.Round)
                    Spacer(Modifier.height(10.dp))
                }
                // resume is only a feature if the screen says it happened: a book that opens mid-way
                // otherwise looks like it lost its beginning
                var resumeSeen by remember(st.docId) { mutableStateOf(false) }
                var showResume by remember(st.docId) { mutableStateOf(false) }
                LaunchedEffect(st.sentIdx, st.playing) {
                    if (!resumeSeen && !st.playing && st.sentIdx > 0) showResume = true
                    if (st.playing) { showResume = false; resumeSeen = true }
                }
                Text(st.chapterTitle, style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center, maxLines = 2)
                if (showResume) Text(stringResource(R.string.resume_here),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                // The page gets the remaining space. Only the most relevant status is shown here;
                // all secondary notices and their actions are preserved in Details.
                when {
                    st.ocrStoppedPage != null -> {
                        Text(stringResource(R.string.ocr_stopped_short, st.ocrStoppedPage ?: 0),
                            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                        if (st.ocrRetryable) TextButton({
                            st.docId?.let { id -> store.setOcrPaused(id, false); store.clearOcrNote(id) }
                            com.iamahmedgamal.reader.extract.OcrService.start(this@MainActivity)
                            st.docId?.let { id -> Reader.open(this@MainActivity, id, play = false, reload = true) }
                        }) { Text(stringResource(R.string.ocr_retry)) }
                    }
                    com.iamahmedgamal.reader.ReaderNotice.showPreparing(st.preparing, st.playing, st.sentCount) -> {
                        Text(stringResource(R.string.ocr_waiting), style = MaterialTheme.typography.bodyMedium)
                        if (liveOcrTotal > 0) {
                            LinearProgressIndicator(progress = { (liveOcrDone.toFloat() / liveOcrTotal).coerceIn(0f, 1f) }, Modifier.fillMaxWidth())
                            Text(java.lang.String.format(java.util.Locale.US, stringResource(R.string.ocr_progress),
                                liveOcrDone, liveOcrTotal), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    st.voiceMissing && !showNarratorSetup -> {
                        Text(stringResource(if (st.voiceWrongLocale) R.string.voice_not_arabic else R.string.no_voice), color = MaterialTheme.colorScheme.error)
                        if (BuildConfig.DEVICE_TTS) TextButton({ voice = true }) { Text(stringResource(R.string.pick_voice_here)) }
                    }
                    st.voiceNeedsNetwork && !showNarratorSetup -> {
                        Text(stringResource(R.string.voice_local_unavailable_title), color = MaterialTheme.colorScheme.error)
                        TextButton({ details = true }) { Text(stringResource(R.string.reader_details)) }
                    }
                    st.voiceLoading && !showNarratorSetup -> Text(stringResource(R.string.voice_loading), style = MaterialTheme.typography.bodyMedium)
                    st.bookFinished -> Text(stringResource(R.string.lib_finished), color = MaterialTheme.colorScheme.primary)
                    st.machineRead && st.docId?.let { !store.machineReadKept(it) && !store.reviewed(it) } == true -> {
                        Text(stringResource(R.string.import_machine_read), style = MaterialTheme.typography.labelMedium, maxLines = 2)
                        TextButton({ details = true }) { Text(stringResource(R.string.reader_details)) }
                    }
                    notifBlocked -> {
                        Text(stringResource(R.string.notif_blocked), style = MaterialTheme.typography.labelMedium, maxLines = 2)
                        TextButton({ details = true }) { Text(stringResource(R.string.reader_details)) }
                    }
                    else -> Unit
                }
                }
                // The page is the reading surface. A scan shows the page itself with the marker on the
                // word being read; a book with no page image (EPUB, Word, a PDF with real text) is laid
                // out as pages of our own, with the same marker. The floating sentence is gone: what is
                // on screen is the page, because that is what he asked to look at.
                val textId = st.docId
                val textChapter = st.chapterIdx
                // Key the state itself, not only the producer, so old book/page text is never
                // displayed under a new cursor while the private file is being loaded.
                val chapterText = key(textId, textChapter, st.sentCount) {
                    val loaded by produceState("") {
                        value = withContext(Dispatchers.IO) {
                            textId?.let { id -> store.load(id)?.chapters?.getOrNull(textChapter)?.text.orEmpty() }.orEmpty()
                        }
                    }
                    loaded
                }
                val hasScan = remember(st.docId, st.page) { st.docId?.let { store.sourcePdf(it).isFile } == true }
                if (accessibleText) {
                    val sourcePage = st.page
                    val extracted = key(textId, sourcePage, st.sentCount, hasScan) {
                        val loaded by produceState<String?>(null) {
                            // Do not run a full document or source-page read on the main thread.
                            value = if (!hasScan || sourcePage <= 0) null else withContext(Dispatchers.IO) {
                                textId?.let { store.readPageText(it, sourcePage) }
                            }
                        }
                        loaded
                    }
                    AccessibleReadingText(
                        text = if (hasScan) extracted else chapterText,
                        sourcePage = if (hasScan && sourcePage > 0) sourcePage else null,
                        scale = com.iamahmedgamal.reader.ui.TextSize.scale(textPct),
                        leading = com.iamahmedgamal.reader.ui.TextSize.leading(leadPct),
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                } else if (hasScan && st.page > 0) {
                    val shown = remember(st.docId, st.page, st.word, st.sentence) {
                        val id = st.docId
                        if (id == null) st.page to emptyList<com.iamahmedgamal.reader.extract.PageAlign.Word>()
                        else {
                            // the engine's word number only maps to a page word when the text it was handed
                            // has the same words as the sentence on the page: numbers become words and
                            // replacements rewrite phrases, so when they differ the marker stays on the
                            // sentence instead of jumping to the wrong word
                            val w = if (com.iamahmedgamal.reader.player.WordHighlight.alignsWithPage(st.spoken, st.sentence))
                                st.word else -1
                            com.iamahmedgamal.reader.player.WordHighlight.locate(st.sentence, w, st.page) { p -> store.boxes(id, p) }
                        }
                    }
                    val pageLabel = stringResource(R.string.reader_pdf_page, shown.first)
                    // the page keeps its aspect, so the slot is centred around it rather than the
                    // page being stretched to the slot
                    Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                        androidx.compose.ui.viewinterop.AndroidView(
                            factory = { c -> PageView(c) },
                            modifier = Modifier.fillMaxSize(),
                            update = { v ->
                                v.contentDescription = pageLabel
                                v.open(st.docId?.let { store.sourcePdf(it) })
                                v.showPage(shown.first)
                                v.setHighlight(shown.second.map { android.graphics.Rect(it.left, it.top, it.right, it.bottom) })
                            })
                    }
                } else {
                    // The page is the reading surface: the chapter paginated with the same paint the boxes
                    // were measured with, the page that holds the sentence on screen, and the word being
                    // spoken marked on it. The sentence column stays for a chapter that cannot be
                    // paginated at all, because a blank page would be worse than a line of text.
                    if (chapterText.isBlank()) {
                        SentenceColumn(chapterText, st.sentence, st.word,
                            scale = com.iamahmedgamal.reader.ui.TextSize.scale(textPct),
                            leading = com.iamahmedgamal.reader.ui.TextSize.leading(leadPct),
                            modifier = Modifier.weight(1f).fillMaxWidth())
                    } else {
                        val alignedWord = if (com.iamahmedgamal.reader.player.WordHighlight.alignsWithPage(st.spoken, st.sentence))
                            st.word else -1
                        TextPageSurface(chapterText, st.sentence, alignedWord,
                            sentenceIndex = st.sentIdx,
                            scale = com.iamahmedgamal.reader.ui.TextSize.scale(textPct),
                            leading = com.iamahmedgamal.reader.ui.TextSize.leading(leadPct),
                            modifier = Modifier.weight(1f).fillMaxWidth())
                    }
                }
            }
            }
        }
        if (details) AlertDialog(
            onDismissRequest = { details = false },
            title = { Text(stringResource(R.string.reader_details)) },
            confirmButton = { TextButton({ details = false }) { Text(stringResource(R.string.ok)) } },
            text = {
                Column(Modifier.fillMaxWidth().heightIn(max = 430.dp).verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                if (st.title.isNotBlank()) Text(st.title, style = MaterialTheme.typography.titleMedium)
                TextButton({
                    details = false
                    Reader.send(this@MainActivity, Reader.ACTION_CHAPTER) { putExtra("idx", 0) }
                }) { Text(stringResource(R.string.from_start)) }
                if (voiceNotice && !st.voiceMissing && !showNarratorSetup) Text(stringResource(R.string.import_no_voice), style = MaterialTheme.typography.bodyMedium)
                // a scanned chapter that is still being read from the scan has nothing to speak yet: say
                // what is happening and how far the reading has got, so the screen never looks stuck
                if (com.iamahmedgamal.reader.ReaderNotice.showPreparing(st.preparing, st.playing, st.sentCount)) {
                    Text(stringResource(R.string.ocr_waiting), Modifier.padding(top = 12.dp), textAlign = TextAlign.Center)
                    if (liveOcrTotal > 0) {
                        LinearProgressIndicator(progress = { (liveOcrDone.toFloat() / liveOcrTotal).coerceIn(0f, 1f) }, Modifier.fillMaxWidth().padding(top = 8.dp))
                        Text(java.lang.String.format(java.util.Locale.US,
                                stringResource(R.string.ocr_progress), liveOcrDone, liveOcrTotal),
                            Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelSmall)
                    }
                }
                st.ocrStoppedPage?.let { page ->
                    Text(stringResource(R.string.ocr_stopped_short, page), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    if (st.ocrRetryable) TextButton({
                        st.docId?.let { id -> store.setOcrPaused(id, false); store.clearOcrNote(id) }
                        com.iamahmedgamal.reader.extract.OcrService.start(this@MainActivity)
                        st.docId?.let { id -> Reader.open(this@MainActivity, id, play = false, reload = true) }
                    }) { Text(stringResource(R.string.ocr_retry)) }
                }
                val coverage = remember(st.docId, st.preparingDone, st.preparing, st.ocrStoppedPage) {
                    st.docId?.let { id -> store.unreadable(id) }
                }
                coverage?.let { (bad, total) ->
                    if (bad > 0) Text(resources.getQuantityString(R.plurals.import_unreadable_pages, bad, bad, total),
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
                val uncertain = remember(st.docId, st.preparingDone, st.preparing, st.ocrStoppedPage) {
                    st.docId?.let { id -> !st.preparing && store.scanBytes(id) > 0 && store.extractionUncertain(id) } == true
                }
                if (uncertain) Text(stringResource(R.string.ocr_coverage_keep_source),
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                if (st.bookFinished) Text(stringResource(R.string.lib_finished), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
                // One UI puts sideloaded apps to sleep and takes the foreground service with it; offer the
                // system switch that keeps reading alive with the screen off, only while it is still on
                val power = remember { getSystemService(android.os.PowerManager::class.java) }
                val unlimited = remember { power?.isIgnoringBatteryOptimizations(packageName) ?: true }
                if (!unlimited) {
                    TextButton({ startActivity(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }) {
                        Text(stringResource(R.string.battery_hint), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                    }
                }
                if (notifBlocked) {
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.notif_blocked), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                }
                // Missing optional audio is setup, not a text-reader error. A real failed voice still
                // has its own error branch; the private lab never offers the rejected device fallback.
                // The single setup action lives in the read-only rail, not in Details.
                if (showNarratorSetup) {
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.reader_narrator_setup), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                }
                if (st.voiceMissing && BuildConfig.DEVICE_TTS) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(if (st.voiceWrongLocale) R.string.voice_not_arabic else R.string.no_voice),
                        color = MaterialTheme.colorScheme.error
                    )
                    // the refusal and the fix belong together: pick an Arabic voice here, or go to the
                    // phone's own settings when the engine has none installed at all
                    if (!showNarratorSetup) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton({ details = false; voice = true }) { Text(stringResource(R.string.pick_voice_here)) }
                        TextButton({ startActivity(Intent("com.android.settings.TTS_SETTINGS")) }) { Text(stringResource(R.string.open_tts)) }
                    }
                }
                if (st.timerEndsAt < 0) Text(stringResource(R.string.timer_end_chapter), style = MaterialTheme.typography.labelMedium)
                if (st.timerEndsAt > 0) {
                    val mins = ((st.timerEndsAt - System.currentTimeMillis()) / 60000).coerceAtLeast(0) + 1
                    Text(java.lang.String.format(java.util.Locale.US, stringResource(R.string.minutes), mins.toInt()),
                        style = MaterialTheme.typography.labelMedium)
                }
                // hearing the voice must not need playback first: one control speaks a short sample in the
                // selected voice, on its own engine, and never prints an engine id
                // A device-voice sample is only a sample of that explicit fallback, never of the narrator.
                if (store.phoneVoiceChosen) VoiceSampleButton(store)
                // What reads the book: the bundled voice states itself, a build without one keeps the picker.
                // the voice that is reading, named: the neural voice when it is on, otherwise whatever the
                // phone is set to. A voice that needs a connection says so on the same line.
                val playingVoice = when {
                    store.useKemeTone && com.iamahmedgamal.reader.player.KemeToneEngine.installed(this@MainActivity) ->
                        stringResource(R.string.kemetone_active)
                    store.neuralOn -> when (store.neuralVoice) {
                        com.iamahmedgamal.reader.player.EdgeTts.VOICE_SHAKIR -> stringResource(R.string.voice_neural_shakir)
                        com.iamahmedgamal.reader.player.EdgeTts.VOICE_SALMA -> stringResource(R.string.voice_neural_salma)
                        com.iamahmedgamal.reader.player.EdgeTts.VOICE_HAMED -> stringResource(R.string.voice_neural_hamed)
                        com.iamahmedgamal.reader.player.EdgeTts.VOICE_ZARIYAH -> stringResource(R.string.voice_neural_zariyah)
                        com.iamahmedgamal.reader.player.EdgeTts.VOICE_ANDREW -> stringResource(R.string.voice_neural_andrew)
                        com.iamahmedgamal.reader.player.EdgeTts.VOICE_AVA -> stringResource(R.string.voice_neural_ava)
                        else -> stringResource(R.string.voice_neural_auto)
                    }
                    store.phoneVoiceChosen -> st.voiceName ?: stringResource(R.string.voice_phone_reading)
                    com.iamahmedgamal.reader.player.SupertonicEngine.installed(this@MainActivity) -> {
                        val preset = getSharedPreferences("supertonic_pack", MODE_PRIVATE).getInt("preset", 0).coerceIn(0, 9)
                        java.lang.String.format(java.util.Locale.US, stringResource(R.string.pack_current_preset), preset + 1)
                    }
                    else -> stringResource(if (bundledVoice) R.string.voice_experimental else R.string.voice_not_installed_label)
                }
                // Tashkeel is a property of the book, not of the app: a vocalised book keeps its marks and
                // prose does not. Shown only for a book that kept the text it arrived with, because only
                // that book can be re-derived.
                val tashkeelId = st.docId
                if (tashkeelId != null && store.rawText(tashkeelId) != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Text(
                            stringResource(R.string.tashkeel),
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                        androidx.compose.material3.Switch(
                            checked = store.keepTashkeel(tashkeelId),
                            onCheckedChange = { on -> applyTashkeel(tashkeelId, on) }
                        )
                    }
                }
                // A book whose text a recogniser produced is worth one sentence before it is read aloud:
                // the words are real, the order inside the line often is not. Shown once per book, and
                // the reader keeps the book or picks another; it never blocks the import.
                val machineReadId = st.docId
                if (st.machineRead && machineReadId != null && !store.machineReadKept(machineReadId) &&
                    !store.reviewed(machineReadId)) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.padding(top = 8.dp).fillMaxWidth()
                    ) {
                        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                stringResource(R.string.import_machine_read),
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                Button({ store.markMachineReadKept(machineReadId) }) {
                                    Text(stringResource(R.string.import_machine_read_keep))
                                }
                                TextButton({ details = false; screen = "library" }) {
                                    Text(stringResource(R.string.import_machine_read_other))
                                }
                            }
                        }
                    }
                }
                VoiceLine(playingVoice) { details = false; voice = true }
                if (st.voiceLoading && !showNarratorSetup) Text(stringResource(R.string.voice_loading), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                if (st.voiceFallback && BuildConfig.DEVICE_TTS) {
                    Column(Modifier.padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.voice_phone_reading), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                        TextButton({
                            store.phoneVoiceChosen = false
                            Reader.send(this@MainActivity, Reader.ACTION_RETRY_VOICE)
                        }) { Text(stringResource(R.string.voice_back_to_local)) }
                    }
                } else if (st.voiceNeedsNetwork) {
                    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.padding(top = 8.dp).fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            val isNet = st.voiceNeedsNetworkReason in setOf("offline", "refused", "rate", "silent", "paragraph")
                            Text(stringResource(if (isNet) R.string.voice_needs_network_title else R.string.voice_local_unavailable_title),
                                style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                            Text(stringResource(when {
                                st.voiceNeedsNetworkReason == "offline" -> R.string.voice_needs_network_offline
                                st.voiceNeedsNetworkReason == "rate" || st.voiceNeedsNetworkReason == "refused" -> R.string.voice_needs_network_busy
                                st.voiceNeedsNetworkReason == "paragraph" -> R.string.voice_needs_network_paragraph
                                st.voiceNeedsNetworkReason == "local-timeout" -> R.string.voice_local_timeout_body
                                st.voiceNeedsNetworkReason == "offline-voice-missing" -> R.string.voice_offline_missing
                                else -> if (isNet) R.string.voice_service_trouble else R.string.voice_local_unavailable_body
                            }),
                                style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
                            if (!showNarratorSetup) {
                                TextButton({ Reader.send(this@MainActivity, Reader.ACTION_RETRY_VOICE) }) { Text(stringResource(R.string.voice_retry)) }
                            }
                        }
                    }
                }
                }
            },
        )
        if (chapters) {
            val docId = st.docId
            // the page the scan has been read up to, so the list can show the part after the last finished
            // one as a real row instead of ending silently
            val next = remember(chapters, docId, ocr.done) { docId?.let { store.ocrNext(it) } }
            val running = docId != null && ocr.docId == docId && ocr.total > 0
            AlertDialog(onDismissRequest = { chapters = false }, confirmButton = {},
                title = { Text(stringResource(R.string.chapters)) },
                text = { LazyColumn {
                    items(st.chapterTitles.indices.toList()) { i ->
                        ListItem(headlineContent = { Text(st.chapterTitles[i], maxLines = 2) },
                            colors = ListItemDefaults.colors(containerColor = if (i == st.chapterIdx) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent),
                            modifier = Modifier.clickable { chapters = false; Reader.send(this@MainActivity, Reader.ACTION_CHAPTER) { putExtra("idx", i) } })
                    }
                    // one row for the part being read now, with the same page counter the reader and the
                    // library show, so the list tells one story and does not look like it stops for no reason
                    if (next != null) item {
                        val last = if (ocr.total > 0) minOf(next + 8, ocr.total) else next + 8
                        ListItem(
                            headlineContent = { Text(stringResource(R.string.pages_range, next + 1, last), maxLines = 1) },
                            supportingContent = {
                                Column {
                                    Text(stringResource(if (running) R.string.chapter_reading_now else R.string.chapter_not_read_yet),
                                        style = MaterialTheme.typography.labelMedium)
                                    if (running) Text(java.lang.String.format(java.util.Locale.US,
                                            stringResource(R.string.ocr_progress), ocr.done, ocr.total),
                                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            },
                            trailingContent = if (running) ({ CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) }) else null,
                            colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent)
                        )
                    }
                } })
        }
        if (voice) VoicePicker(this@MainActivity, store) { voice = false }
        if (speed) AlertDialog(onDismissRequest = { speed = false }, confirmButton = { TextButton({ speed = false }) { Text(stringResource(R.string.cancel)) } },
            title = { Text(stringResource(R.string.speed)) },
            text = { Column {
                for (r in com.iamahmedgamal.reader.player.SpeedChoice.ALL) {
                    val on = Math.abs(st.rate - r) < 0.01f
                    TextButton({ speed = false; Reader.send(this@MainActivity, Reader.ACTION_RATE) { putExtra("rate", r) } },
                        Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(on, null)
                            Spacer(Modifier.width(8.dp))
                            Text(com.iamahmedgamal.reader.player.SpeedChoice.label(r), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            } })
        if (pack) com.iamahmedgamal.reader.ui.NarratorPackDialog(
            onDismiss = { pack = false },
            onDeviceVoice = if (!BuildConfig.ISOLATED_LAB && BuildConfig.DEVICE_TTS) ({ voice = true }) else null,
            onReady = {
                store.phoneVoiceChosen = false
                bundledVoice = true
                Reader.send(this@MainActivity, Reader.ACTION_MODEL_REFRESH)
            }
        )
        if (spacing) AlertDialog(onDismissRequest = { spacing = false },
            confirmButton = { TextButton({ spacing = false }) { Text(stringResource(R.string.ok)) } },
            title = { Text(stringResource(R.string.reader_display)) },
            text = { Column(Modifier.heightIn(max = 430.dp).verticalScroll(rememberScrollState())) {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value = accessibleText,
                    role = androidx.compose.ui.semantics.Role.Switch, onValueChange = { accessibleText = it }),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.reader_accessible_text), Modifier.weight(1f))
                    Switch(checked = accessibleText, onCheckedChange = null)
                }
                Text(stringResource(R.string.reader_accessible_hint), style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(12.dp))
                val sysScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
                val capped = com.iamahmedgamal.reader.ui.TextSize.capped(textPct, sysScale)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    TextButton({
                        val v = com.iamahmedgamal.reader.ui.TextSize.step(textPct, -1)
                        textPct = v; com.iamahmedgamal.reader.ui.TextSizePrefs.setSize(this@MainActivity, v)
                    }) { Text(stringResource(R.string.text_smaller)) }
                    Text(java.lang.String.format(java.util.Locale.US, stringResource(R.string.pct),
                        com.iamahmedgamal.reader.ui.TextSize.effective(textPct, sysScale)))
                    TextButton({
                        val v = com.iamahmedgamal.reader.ui.TextSize.step(textPct, 1)
                        textPct = v; com.iamahmedgamal.reader.ui.TextSizePrefs.setSize(this@MainActivity, v)
                    }, enabled = !capped) { Text(stringResource(R.string.text_larger)) }
                }
                if (capped) Text(stringResource(R.string.text_cap_note), style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.text_spacing_hint), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton({
                        val v = com.iamahmedgamal.reader.ui.TextSize.step(leadPct, -1,
                            com.iamahmedgamal.reader.ui.TextSize.LEAD_MIN,
                            com.iamahmedgamal.reader.ui.TextSize.LEAD_MAX,
                            com.iamahmedgamal.reader.ui.TextSize.LEAD_STEP)
                        leadPct = v; com.iamahmedgamal.reader.ui.TextSizePrefs.setLead(this@MainActivity, v)
                    }) { Text(stringResource(R.string.text_less)) }
                    Text(java.lang.String.format(java.util.Locale.US, stringResource(R.string.pct), leadPct),
                        Modifier.padding(horizontal = 14.dp),
                        style = MaterialTheme.typography.labelLarge)
                    TextButton({
                        val v = com.iamahmedgamal.reader.ui.TextSize.step(leadPct, 1,
                            com.iamahmedgamal.reader.ui.TextSize.LEAD_MIN,
                            com.iamahmedgamal.reader.ui.TextSize.LEAD_MAX,
                            com.iamahmedgamal.reader.ui.TextSize.LEAD_STEP)
                        leadPct = v; com.iamahmedgamal.reader.ui.TextSizePrefs.setLead(this@MainActivity, v)
                    }) { Text(stringResource(R.string.text_more)) }
                }
            } })
        // Search inside the book: the whole book, not the chapter on screen, because "where does he say
        // this" is a question about the book. A hit moves the reader to its chapter; the sentence inside
        // the chapter is shown so the reader knows what he is being moved to.
        if (search) {
            val id = st.docId
            val chapters by androidx.compose.runtime.produceState(emptyList<String>(), search, id) {
                value = withContext(Dispatchers.IO) {
                    id?.let { d -> store.load(d)?.chapters?.map { c -> c.text } }.orEmpty()
                }
            }
            var q by remember { mutableStateOf("") }
            val hits = remember(q, chapters) {
                com.iamahmedgamal.reader.extract.SearchBook.find(chapters, q)
            }
            val enough = q.trim().length >= com.iamahmedgamal.reader.extract.SearchBook.MIN_QUERY
            AlertDialog(
                onDismissRequest = { search = false },
                confirmButton = { TextButton({ search = false }) { Text(stringResource(R.string.cancel)) } },
                title = { Text(stringResource(R.string.search_book)) },
                text = {
                    Column {
                        OutlinedTextField(q, { q = it }, singleLine = true,
                            label = { Text(stringResource(R.string.search_hint)) },
                            modifier = Modifier.fillMaxWidth())
                        if (enough) {
                            Text(java.lang.String.format(java.util.Locale.US,
                                    stringResource(R.string.search_results), hits.size),
                                Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelMedium)
                        }
                        if (enough && hits.isEmpty()) {
                            Text(stringResource(R.string.search_none), Modifier.padding(top = 8.dp),
                                style = MaterialTheme.typography.bodyMedium)
                        }
                        LazyColumn(Modifier.heightIn(max = 320.dp)) {
                            items(hits.size) { i ->
                                val h = hits[i]
                                ListItem(
                                    headlineContent = {
                                        Text(st.chapterTitles.getOrNull(h.chapter).orEmpty(), maxLines = 1)
                                    },
                                    supportingContent = { Text(h.text, maxLines = 2) },
                                    modifier = Modifier.clickable {
                                        search = false
                                        // the sentence too: the hit knows where in the chapter the word is,
                                        // and the service clamps it if the chapter changed under us
                                        Reader.send(this@MainActivity, Reader.ACTION_CHAPTER) {
                                            putExtra("idx", h.chapter)
                                            putExtra("sent", h.sentence)
                                        }
                                    },
                                )
                            }
                        }
                    }
                },
            )
        }
        if (timer) AlertDialog(onDismissRequest = { timer = false }, confirmButton = {},
            title = { Text(stringResource(R.string.sleep_timer)) },
            text = { Column {
                // a 15-minute floor is not a choice: a nap is 10, a chapter is 5
                listOf(0, -1, 1, 5, 10, 15, 30, 45, 60, 90).forEach { m ->
                    TextButton({ timer = false; Reader.send(this@MainActivity, Reader.ACTION_TIMER) { putExtra("min", m) } }) {
                        Text(if (m == 0) stringResource(R.string.timer_off) else if (m < 0) stringResource(R.string.timer_end_chapter) else java.lang.String.format(java.util.Locale.US, stringResource(R.string.minutes), m)) }
                }
            } })
    }
}
/**
 * True when the phone has a validated internet connection right now, and it keeps itself current.
 * The voice card uses it so a dropped connection to the voice service is never reported to the reader
 * as his own network failing: on 9 December the app said "needs internet" over a working Wi-Fi.
 */
@androidx.compose.runtime.Composable
private fun rememberIsOnline(): Boolean {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var online by remember { mutableStateOf(hasInternet(ctx)) }
    DisposableEffect(ctx) {
        val cm = ctx.getSystemService(android.content.Context.CONNECTIVITY_SERVICE)
            as? android.net.ConnectivityManager
        val cb = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: android.net.Network) { online = hasInternet(ctx) }
            override fun onLost(network: android.net.Network) { online = hasInternet(ctx) }
            override fun onCapabilitiesChanged(network: android.net.Network, caps: android.net.NetworkCapabilities) {
                online = hasInternet(ctx)
            }
        }
        val registered = runCatching { cm?.registerDefaultNetworkCallback(cb) }.isSuccess
        onDispose { if (registered) runCatching { cm?.unregisterNetworkCallback(cb) } }
    }
    return online
}

private fun hasInternet(ctx: android.content.Context): Boolean {
    val cm = ctx.getSystemService(android.content.Context.CONNECTIVITY_SERVICE)
        as? android.net.ConnectivityManager ?: return false
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}

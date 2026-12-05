package com.iamahmedgamal.reader.tools

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.iamahmedgamal.reader.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * The tools half of the app: same tools as the website plan, all local. Reader files untouched;
 * the only shared code is the pure logic (TextTools, PdfTools) and the strings.
 */
class ToolsActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.iamahmedgamal.reader.ui.LocaleChoice.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(this)
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(Modifier.fillMaxSize()) { ToolsApp() }
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun ToolsApp() {
        var screen by remember { mutableStateOf("home") }
        Scaffold(topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tools_title)) },
                navigationIcon = {
                    if (screen != "home") IconButton({ screen = "home" }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                })
        }) { pad ->
            Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
                when (screen) {
                    "text" -> TextToolsScreen()
                    "dates" -> DatesScreen()
                    "pdf" -> PdfScreen()
                    "ocr" -> OcrScreen()
                    else -> {
                        FilledTonalButton({ screen = "text" }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.tools_text)) }
                        Spacer(Modifier.height(8.dp))
                        FilledTonalButton({ screen = "pdf" }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.tools_pdf)) }
                        Spacer(Modifier.height(8.dp))
                        FilledTonalButton({ screen = "ocr" }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.tools_ocr)) }
                        Spacer(Modifier.height(8.dp))
                        FilledTonalButton({ screen = "dates" }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.tools_dates)) }
                    }
                }
            }
        }
    }

    @Composable
    fun TextToolsScreen() {
        var input by remember { mutableStateOf("") }
        var output by remember { mutableStateOf("") }
        OutlinedTextField(input, { input = it }, Modifier.fillMaxWidth().heightIn(min = 120.dp),
            label = { Text(stringResource(R.string.tools_input)) })
        Spacer(Modifier.height(8.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ output = TextTools.removeTashkeel(input) }) { Text(stringResource(R.string.tools_remove_tashkeel)) }
            OutlinedButton({ output = TextTools.removeTashkeel(input, andTatweel = true) }) { Text(stringResource(R.string.tools_remove_tatweel)) }
            OutlinedButton({ output = TextTools.normalizeLetters(input) }) { Text(stringResource(R.string.tools_normalize)) }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ output = TextTools.digitsToEastern(input) }) { Text(stringResource(R.string.tools_digits_east)) }
            OutlinedButton({ output = TextTools.digitsToWestern(input) }) { Text(stringResource(R.string.tools_digits_west)) }
            OutlinedButton({
                val n = TextTools.digitsToWestern(input).trim().toLongOrNull()
                output = if (n != null) TextTools.numberToWords(n) else input
            }) { Text(stringResource(R.string.tools_number_words)) }
        }
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.tools_output), style = MaterialTheme.typography.labelLarge)
        SelectionContainer { Text(output, Modifier.fillMaxWidth().padding(top = 4.dp)) }
    }

    @Composable
    fun DatesScreen() {
        var y by remember { mutableStateOf("") }
        var m by remember { mutableStateOf("") }
        var d by remember { mutableStateOf("") }
        var result by remember { mutableStateOf("") }
        fun fields(): Triple<Int, Int, Int>? {
            val yy = TextTools.digitsToWestern(y).trim().toIntOrNull()
            val mm = TextTools.digitsToWestern(m).trim().toIntOrNull()
            val dd = TextTools.digitsToWestern(d).trim().toIntOrNull()
            return if (yy != null && mm != null && dd != null) Triple(yy, mm, dd) else null
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(y, { y = it }, Modifier.weight(1f), label = { Text(stringResource(R.string.tools_year)) }, singleLine = true)
            OutlinedTextField(m, { m = it }, Modifier.weight(1f), label = { Text(stringResource(R.string.tools_month)) }, singleLine = true)
            OutlinedTextField(d, { d = it }, Modifier.weight(1f), label = { Text(stringResource(R.string.tools_day)) }, singleLine = true)
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({
                val f = fields(); if (f != null) {
                    val h = TextTools.gregorianToHijri(f.first, f.second, f.third)
                    result = "${h.y}/${h.m}/${h.d}"
                }
            }) { Text(stringResource(R.string.tools_to_hijri)) }
            OutlinedButton({
                val f = fields(); if (f != null) {
                    val g = TextTools.hijriToGregorian(f.first, f.second, f.third)
                    result = "${g.y}/${g.m}/${g.d}"
                }
            }) { Text(stringResource(R.string.tools_to_greg)) }
        }
        Spacer(Modifier.height(8.dp))
        SelectionContainer { Text(result, style = MaterialTheme.typography.titleMedium) }
        Text(stringResource(R.string.tools_hijri_note), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 8.dp))
    }

    @Composable
    fun OcrScreen() {
        val ctx = LocalContext.current
        val scope = rememberCoroutineScope()
        var status by remember { mutableStateOf<String?>(null) }
        var busy by remember { mutableStateOf(false) }
        var outText by remember { mutableStateOf<String?>(null) }

        fun read(uri: Uri): ByteArray = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw OcrTool.OcrError("cannot read this file")

        fun run(job: () -> Unit) {
            busy = true; status = null; outText = null
            scope.launch(Dispatchers.IO) {
                try { job() } catch (e: Exception) {
                    status = ctx.getString(R.string.tools_failed, e.message ?: e.javaClass.simpleName)
                }
                busy = false
            }
        }

        val txtSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
            val t = outText
            if (uri != null && t != null) scope.launch(Dispatchers.IO) {
                ctx.contentResolver.openOutputStream(uri)?.use { it.write(t.toByteArray()) }
                status = ctx.getString(R.string.tools_saved)
            }
        }
        val imagePick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) run { outText = OcrTool.image(ctx, read(uri)) }
        }
        val pdfPick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) run { outText = OcrTool.pdf(ctx, read(uri)) }
        }

        if (busy) { LinearProgressIndicator(Modifier.fillMaxWidth()); Text(stringResource(R.string.tools_working)) }
        status?.let { Text(it, Modifier.padding(vertical = 4.dp)) }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton({ imagePick.launch(arrayOf("image/*")) }, Modifier.fillMaxWidth(), enabled = !busy) {
                Text(stringResource(R.string.tools_ocr_image) + " — " + stringResource(R.string.tools_pick_images)) }
            FilledTonalButton({ pdfPick.launch(arrayOf("application/pdf")) }, Modifier.fillMaxWidth(), enabled = !busy) {
                Text(stringResource(R.string.tools_ocr_pdf) + " — " + stringResource(R.string.tools_pick_pdf)) }
        }
        outText?.let { t ->
            Spacer(Modifier.height(12.dp))
            Button({ txtSaver.launch("ocr.txt") }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.tools_save)) }
            Spacer(Modifier.height(8.dp))
            SelectionContainer { Text(t.take(6000), Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium) }
        }
    }

    @Composable
    fun PdfScreen() {
        val ctx = LocalContext.current
        val scope = rememberCoroutineScope()
        var ranges by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        var status by remember { mutableStateOf<String?>(null) }
        var busy by remember { mutableStateOf(false) }
        var outText by remember { mutableStateOf<String?>(null) }
        var parts by remember { mutableStateOf<List<Pair<String, ByteArray>>>(emptyList()) }
        var pending by remember { mutableStateOf<Pair<String, ByteArray>?>(null) }

        fun read(uri: Uri): ByteArray = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw PdfTools.PdfError("cannot read this file")

        fun run(job: () -> Unit) {
            busy = true; status = null
            scope.launch(Dispatchers.IO) {
                try { job() } catch (e: Exception) {
                    status = ctx.getString(R.string.tools_failed, e.message ?: e.javaClass.simpleName)
                }
                busy = false
            }
        }

        val pdfSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
            val p = pending; pending = null
            if (uri != null && p != null) scope.launch(Dispatchers.IO) {
                ctx.contentResolver.openOutputStream(uri)?.use { it.write(p.second) }
                status = ctx.getString(R.string.tools_saved)
            }
        }
        val txtSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
            val t = outText
            if (uri != null && t != null) scope.launch(Dispatchers.IO) {
                ctx.contentResolver.openOutputStream(uri)?.use { it.write(t.toByteArray()) }
                status = ctx.getString(R.string.tools_saved)
            }
        }

        val mergePick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            if (uris.size >= 2) run { pending = "merged.pdf" to PdfTools.merge(uris.map { read(it) }) }
        }
        val splitPick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) run {
                val bytes = read(uri)
                val rs = PdfTools.parseRanges(ranges, PdfTools.pageCount(bytes))
                val made = PdfTools.split(bytes, rs)
                parts = rs.mapIndexed { i, r -> "pages-${r.first}-${r.last}.pdf" to made[i] }
            }
        }
        val unlockPick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) run { pending = "unlocked.pdf" to PdfTools.unlock(read(uri), password.trim()) }
        }
        val textPick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) run { outText = PdfTools.extractText(read(uri)) }
        }
        val imagesPick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            if (uris.isNotEmpty()) run { pending = "images.pdf" to PdfTools.imagesToPdf(uris.map { read(it) }) }
        }
        val compressPick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) run {
                val bytes = read(uri)
                val slim = PdfTools.compressLight(bytes)
                pending = "smaller.pdf" to slim
                status = ctx.getString(R.string.tools_size, bytes.size / 1024, slim.size / 1024)
            }
        }

        if (busy) { LinearProgressIndicator(Modifier.fillMaxWidth()); Text(stringResource(R.string.tools_working)) }
        status?.let { Text(it, Modifier.padding(vertical = 4.dp)) }

        Text(stringResource(R.string.tools_ranges_hint), style = MaterialTheme.typography.labelMedium)
        OutlinedTextField(ranges, { ranges = it }, Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.tools_password_hint)) }, singleLine = true)
        Spacer(Modifier.height(8.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton({ mergePick.launch(arrayOf("application/pdf")) }, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.tools_merge) + " — " + stringResource(R.string.tools_pick_pdfs)) }
            FilledTonalButton({ splitPick.launch(arrayOf("application/pdf")) }, Modifier.fillMaxWidth(), enabled = ranges.isNotBlank()) {
                Text(stringResource(R.string.tools_split) + " — " + stringResource(R.string.tools_pick_pdf)) }
            FilledTonalButton({ unlockPick.launch(arrayOf("application/pdf")) }, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.tools_unlock) + " — " + stringResource(R.string.tools_pick_pdf)) }
            FilledTonalButton({ textPick.launch(arrayOf("application/pdf")) }, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.tools_to_text) + " — " + stringResource(R.string.tools_pick_pdf)) }
            FilledTonalButton({ imagesPick.launch(arrayOf("image/*")) }, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.tools_images_pdf) + " — " + stringResource(R.string.tools_pick_images)) }
            FilledTonalButton({ compressPick.launch(arrayOf("application/pdf")) }, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.tools_compress) + " — " + stringResource(R.string.tools_pick_pdf)) }
        }

        pending?.let { p ->
            Spacer(Modifier.height(12.dp))
            Button({ pdfSaver.launch(p.first) }, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.tools_save) + " — " + p.first) }
        }
        if (parts.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            for (part in parts) {
                OutlinedButton({ pending = part; pdfSaver.launch(part.first) }, Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.tools_save) + " — " + part.first) }
            }
        }
        outText?.let { t ->
            Spacer(Modifier.height(12.dp))
            Button({ txtSaver.launch("text.txt") }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.tools_save)) }
            Spacer(Modifier.height(8.dp))
            SelectionContainer { Text(t.take(4000), style = MaterialTheme.typography.bodySmall) }
        }
    }
}

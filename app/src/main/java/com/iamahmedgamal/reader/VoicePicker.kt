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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.iamahmedgamal.reader.data.DocMeta
import com.iamahmedgamal.reader.data.Store
import com.iamahmedgamal.reader.extract.Importer
import com.iamahmedgamal.reader.extract.Ocr
import com.iamahmedgamal.reader.extract.PageAlign
import com.iamahmedgamal.reader.player.Reader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private lateinit var store: Store
    private lateinit var importer: Importer
    private var themeMode by mutableStateOf(0)
    private var docs by mutableStateOf(emptyList<DocMeta>())
    private var busy by mutableStateOf(false)
    private var errorMsg by mutableStateOf<String?>(null)
    private var screen by mutableStateOf("library")
    private var update by mutableStateOf<com.iamahmedgamal.reader.data.Updater.Info?>(null)
    private var updateProgress by mutableStateOf(-1)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        store = Store(this)
        importer = Importer(this, store)
        themeMode = store.theme
        docs = store.list()
        if (store.pendingOcr().isNotEmpty()) com.iamahmedgamal.reader.extract.OcrService.start(this)
        if (Build.VERSION.SDK_INT >= 33) {
            registerForActivityResult(ActivityResultContracts.RequestPermission()) {}.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        handle(intent)
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) { update = com.iamahmedgamal.reader.data.Updater.check(this@MainActivity) }
        setContent {
            val dark = when (themeMode) { 1 -> false; 2, 3 -> true; else -> androidx.compose.foundation.isSystemInDarkTheme() }
            val c = androidx.compose.ui.graphics.Color
            val scheme = if (!dark) lightColorScheme(
                primary = c(0xFFB4532A), onPrimary = c(0xFFFFFFFF), primaryContainer = c(0xFFF3DCCB),
                background = c(0xFFFAF6EF), surface = c(0xFFFAF6EF), onSurface = c(0xFF1F1B16), secondaryContainer = c(0xFFEDE4D3))
            else darkColorScheme(
                primary = c(0xFFE8A07A), onPrimary = c(0xFF3A1A08), primaryContainer = c(0xFF5A3420),
                background = if (themeMode == 3) c(0xFF000000) else c(0xFF17130F),
                surface = if (themeMode == 3) c(0xFF000000) else c(0xFF17130F),
                onSurface = c(0xFFE9E1D6), onBackground = c(0xFFE9E1D6), secondaryContainer = c(0xFF3A3128))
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

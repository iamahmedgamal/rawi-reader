package com.rawi.reader

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.ContextCompat
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.rawi.reader.data.model.ImportResult
import com.rawi.reader.di.AppContainer
import com.rawi.reader.ui.screens.LibraryScreen
import com.rawi.reader.ui.screens.ReaderScreen
import com.rawi.reader.ui.screens.SettingsScreen
import com.rawi.reader.ui.theme.RawiTheme
import kotlinx.coroutines.flow.MutableStateFlow

sealed interface ImportRequest {
    data class File(val uri: Uri) : ImportRequest
    data class Text(val text: String) : ImportRequest
    data class Link(val url: String) : ImportRequest
}

/** Parses ACTION_SEND / ACTION_SEND_MULTIPLE / ACTION_VIEW from any app. */
fun parseShareIntent(intent: Intent?): ImportRequest? {
    if (intent == null) return null
    return when (intent.action) {
        Intent.ACTION_SEND -> {
            val stream: Uri? = intent.parcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            if (stream != null) return ImportRequest.File(stream)
            val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
            if (text.isEmpty()) null
            else if (text.startsWith("http://") || text.startsWith("https://")) ImportRequest.Link(text)
            else ImportRequest.Text(text)
        }
        Intent.ACTION_SEND_MULTIPLE -> {
            val streams = androidx.core.content.IntentCompat.getParcelableArrayListExtra(
                intent, Intent.EXTRA_STREAM, Uri::class.java)
            streams?.firstOrNull()?.let { ImportRequest.File(it) }
        }
        Intent.ACTION_VIEW -> intent.data?.let { ImportRequest.File(it) }
        else -> null
    }
}

@Suppress("DEPRECATION")
fun <T : Parcelable> Intent.parcelableExtra(name: String, clazz: Class<T>): T? =
    if (Build.VERSION.SDK_INT >= 33) getParcelableExtra(name, clazz)
    else getParcelableExtra(name)

class MainActivity : ComponentActivity() {

    private val pendingImport = MutableStateFlow<ImportRequest?>(null)

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as RawiApplication).container
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        // Only a fresh launch imports the shared file. On recreate
        // (rotation / process restore) the same intent would otherwise
        // import a duplicate copy of the book.
        if (savedInstanceState == null) {
            pendingImport.value = parseShareIntent(intent)
        }
        setContent {
            val darkTheme by container.settings.darkTheme.collectAsState(initial = false)
            RawiTheme(darkTheme = darkTheme) {
                // Arabic-first UI: force RTL layout direction.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    RawiNav(container, pendingImport)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingImport.value = parseShareIntent(intent)
    }
}

@Composable
private fun RawiNav(container: AppContainer, pendingImport: MutableStateFlow<ImportRequest?>) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val request by pendingImport.collectAsState()

    // Shakir is the default voice/engine (one-time migration for old
    // installs); after that the user's Settings choice is respected.
    LaunchedEffect(Unit) { container.settings.ensureShakirDefault() }

    // Handle a shared file / text / link: import, then open the reader.
    // Failures show a clear Arabic message instead of crashing.
    LaunchedEffect(request) {
        val req = request ?: return@LaunchedEffect
        pendingImport.value = null
        when (req) {
            is ImportRequest.File -> {
                when (val result = container.repository.importFromUri(req.uri)) {
                    is ImportResult.Success -> navController.navigate("reader/${result.bookId}")
                    is ImportResult.Failure -> snackbarHostState.showSnackbar(result.error.arabicMessage())
                }
            }
            is ImportRequest.Text -> {
                when (val result = container.repository.importFromText(req.text, "نص مشارَك")) {
                    is ImportResult.Success -> navController.navigate("reader/${result.bookId}")
                    is ImportResult.Failure -> snackbarHostState.showSnackbar(result.error.arabicMessage())
                }
            }
            is ImportRequest.Link -> {
                when (val result = container.repository.importFromUrl(req.url)) {
                    is ImportResult.Success -> navController.navigate("reader/${result.bookId}")
                    is ImportResult.Failure -> snackbarHostState.showSnackbar(result.error.arabicMessage())
                }
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            NavHost(navController = navController, startDestination = "library") {
                composable("library") {
                    LibraryScreen(
                        container = container,
                        onOpenBook = { id -> navController.navigate("reader/$id") },
                        onOpenSettings = { navController.navigate("settings") }
                    )
                }
                composable(
                    "reader/{bookId}",
                    arguments = listOf(navArgument("bookId") { type = NavType.LongType })
                ) { backStack ->
                    val bookId = backStack.arguments?.getLong("bookId") ?: return@composable
                    ReaderScreen(
                        bookId = bookId,
                        container = container,
                        onBack = { navController.popBackStack() },
                        onOpenSettings = { navController.navigate("settings") }
                    )
                }
                composable("settings") {
                    SettingsScreen(
                        container = container,
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }
    }
}

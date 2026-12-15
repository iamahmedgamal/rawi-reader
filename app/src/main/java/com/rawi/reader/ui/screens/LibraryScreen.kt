package com.rawi.reader.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rawi.reader.data.model.Book
import com.rawi.reader.data.model.ImportResult
import com.rawi.reader.di.AppContainer
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    container: AppContainer,
    onOpenBook: (Long) -> Unit,
    onOpenSettings: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    val books by (if (query.isBlank()) container.repository.books else container.repository.searchBooks(query))
        .collectAsState(initial = emptyList())
    var isImporting by remember { mutableStateOf(false) }
    var importMessage by remember { mutableStateOf<String?>(null) }
    var bookToDelete by remember { mutableStateOf<Book?>(null) }
    var showLinkDialog by remember { mutableStateOf(false) }
    var showTextDialog by remember { mutableStateOf(false) }

    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        isImporting = true
        importMessage = null
        scope.launch {
            when (val result = container.repository.importFromUri(uri)) {
                is ImportResult.Success -> {
                    isImporting = false
                    onOpenBook(result.bookId)
                }
                is ImportResult.Failure -> {
                    isImporting = false
                    importMessage = result.error.arabicMessage() +
                        (result.detail?.let { " ($it)" } ?: "")
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("راوي — مكتبتي") },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = "الإعدادات")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(12.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("ابحث في مكتبتك…") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { pickFile.launch(arrayOf("*/*")) },
                    enabled = !isImporting,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.UploadFile, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("استيراد ملف")
                }
                Button(
                    onClick = { showLinkDialog = true },
                    enabled = !isImporting,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Link, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("لصق رابط")
                }
                Button(
                    onClick = { showTextDialog = true },
                    enabled = !isImporting,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.TextFields, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("لصق نص")
                }
            }
            Text(
                "PDF و EPUB و TXT و Word — من غير حساب ومن غير اشتراك. ملفاتك على جهازك، وصوت شاكر الافتراضي بيولّد كل جملة أونلاين وبيخزنها عندك.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(vertical = 8.dp)
            )
            if (isImporting) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text("جارٍ استيراد الكتاب…", style = MaterialTheme.typography.bodySmall)
            }
            if (importMessage != null) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    colors = androidx.compose.material3.CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Text(importMessage ?: "", modifier = Modifier.padding(12.dp))
                }
            }
            if (books.isEmpty() && !isImporting) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (query.isNotBlank()) {
                            "مفيش كتاب بالاسم ده في مكتبتك."
                        } else {
                            "لسه مفيش كتب هنا.\nشارك ملف من أي تطبيق، أو استورد PDF أو EPUB أو Word."
                        },
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(books, key = { it.id }) { book ->
                        BookCard(
                            book = book,
                            onOpen = { onOpenBook(book.id) },
                            onDelete = { bookToDelete = book }
                        )
                    }
                }
            }
        }
    }

    if (showLinkDialog) {
        var url by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showLinkDialog = false },
            title = { Text("لصق رابط مقال") },
            text = {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    placeholder = { Text("https://…") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = url.trim().startsWith("http://") ||
                        url.trim().startsWith("https://"),
                    onClick = {
                    showLinkDialog = false
                    isImporting = true
                    scope.launch {
                        when (val result = container.repository.importFromUrl(url.trim())) {
                            is ImportResult.Success -> {
                                isImporting = false
                                onOpenBook(result.bookId)
                            }
                            is ImportResult.Failure -> {
                                isImporting = false
                                importMessage = result.error.arabicMessage()
                            }
                        }
                    }
                    }
                ) { Text("استيراد") }
            },
            dismissButton = {
                TextButton(onClick = { showLinkDialog = false }) { Text("إلغاء") }
            }
        )
    }

    if (showTextDialog) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showTextDialog = false },
            title = { Text("لصق نص") },
            text = {
                Column {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        placeholder = { Text("عنوان النص (اختياري)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        placeholder = { Text("الصق النص هنا…") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = body.isNotBlank(),
                    onClick = {
                    showTextDialog = false
                    isImporting = true
                    scope.launch {
                        when (val result = container.repository.importFromText(
                            body, title.ifBlank { "نص ملصوق" }
                        )) {
                            is ImportResult.Success -> {
                                isImporting = false
                                onOpenBook(result.bookId)
                            }
                            is ImportResult.Failure -> {
                                isImporting = false
                                importMessage = result.error.arabicMessage()
                            }
                        }
                    }
                    }
                ) { Text("استيراد") }
            },
            dismissButton = {
                TextButton(onClick = { showTextDialog = false }) { Text("إلغاء") }
            }
        )
    }

    if (bookToDelete != null) {
        AlertDialog(
            onDismissRequest = { bookToDelete = null },
            title = { Text("حذف الكتاب؟") },
            text = { Text("هيتمسح الكتاب وكل بياناته وتقدم القراءة من جهازك نهائياً.") },
            confirmButton = {
                TextButton(onClick = {
                    val id = bookToDelete?.id ?: return@TextButton
                    bookToDelete = null
                    scope.launch { container.repository.deleteBook(id) }
                }) { Text("حذف") }
            },
            dismissButton = {
                TextButton(onClick = { bookToDelete = null }) { Text("إلغاء") }
            }
        )
    }
}

@Composable
private fun BookCard(book: Book, onOpen: () -> Unit, onDelete: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpen() }
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .background(Color(book.coverColor), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    book.title.firstOrNull()?.toString() ?: "؟",
                    color = Color.White,
                    style = MaterialTheme.typography.headlineMedium
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(book.title, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                Text(
                    "${book.sourceName} • ${book.totalSentences} جملة",
                    style = MaterialTheme.typography.bodySmall
                )
                if (book.progressSentence > 0) {
                    val pct = if (book.totalSentences > 0) {
                        (book.progressSentence * 100 / book.totalSentences)
                    } else 0
                    LinearProgressIndicator(
                        progress = { pct / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                    )
                    Text("تقدّم القراءة: $pct%", style = MaterialTheme.typography.labelSmall)
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "حذف")
            }
        }
    }
}

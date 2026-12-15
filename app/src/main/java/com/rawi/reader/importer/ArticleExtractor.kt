package com.rawi.reader.importer

import com.rawi.reader.data.model.ImportError
import com.rawi.reader.data.model.ImportResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup

/**
 * Fetches an article from a pasted link and extracts its readable text.
 * Uses Mozilla-Readability-style heuristics by hand: drop nav/ads/scripts,
 * keep long paragraphs. Runs on IO dispatcher; 20s timeout.
 */
object ArticleExtractor {

    private const val MIN_ARTICLE_CHARS = 200

    data class Article(val title: String, val text: String)

    suspend fun fetch(url: String): Result<Article> = withContext(Dispatchers.IO) {
        runCatching {
            val doc = Jsoup.connect(url)
                .userAgent("Mozilla/5.0 (Android 14; Mobile) Rawi/1.0")
                .timeout(20_000)
                .followRedirects(true)
                .get()
            doc.select("script, style, nav, header, footer, aside, noscript, iframe, form, .ad, .ads, .share, .comments").remove()
            val title = doc.title().ifBlank { doc.select("h1").firstOrNull()?.text() ?: url }
            val paragraphs = doc.select("article p, main p, .post-content p, .entry-content p, p")
                .map { it.text().trim() }
                .filter { it.length > 40 }
            val text = paragraphs.joinToString("\n\n")
            if (text.length < MIN_ARTICLE_CHARS) {
                throw IllegalStateException("no readable article text")
            }
            Article(title.take(120), text)
        }
    }

    suspend fun importFromUrl(url: String): ImportResult {
        val result = fetch(url)
        return result.fold(
            onSuccess = { article ->
                val cleaned = TextCleaner.clean(article.text)
                if (cleaned.length < MIN_ARTICLE_CHARS) {
                    ImportResult.Failure(ImportError.EMPTY)
                } else {
                    val sentences = TextCleaner.process(cleaned)
                    if (sentences.isEmpty()) {
                        ImportResult.Failure(ImportError.EMPTY)
                    } else {
                        PendingImportStore.put(
                            article.title, FileImporter.Format.TXT, cleaned, article.title
                        )
                        ImportResult.Success(-1L, article.title, sentences.size)
                    }
                }
            },
            onFailure = { e ->
                val kind = if (e is IllegalStateException) ImportError.EMPTY else ImportError.NETWORK_ERROR
                ImportResult.Failure(kind, e.message)
            }
        )
    }
}

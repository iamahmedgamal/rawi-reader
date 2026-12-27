package com.iamahmedgamal.reader

import android.graphics.Rect
import android.graphics.Typeface
import android.text.TextPaint
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.iamahmedgamal.reader.extract.PageText
import com.iamahmedgamal.reader.pager.PageLayout
import com.iamahmedgamal.reader.pager.GeneratedPageCursor

/**
 * The reading surface for a book with no page image: paginates the chapter, shows the page the voice
 * is on, and marks the word being spoken.
 *
 * Pagination is measured with the same paint the page draws with, so the line breaks the reader sees
 * are the line breaks the boxes were computed on. The page follows the sentence, which is what keeps
 * the surface and the voice together after a resume.
 */
@Composable
fun TextPageSurface(
    text: String,
    sentence: String,
    word: Int,
    modifier: Modifier = Modifier,
    /** The reader's text size, 1f = the size this surface was designed at (ui/TextSize). */
    scale: Float = 1f,
    /** The reader's leading on top of that size, 1f = the designed line. */
    leading: Float = 1f,
    /** Reader service cursor, not a first matching occurrence in a book. */
    sentenceIndex: Int? = null,
) {
    // The guard's lines become the sentence a reader sees: the page keeps its place, the voice skips it.
    val approxLine = stringResource(R.string.page_text_approximate)
    val missingLine = stringResource(R.string.page_text_missing)
    val presentation = remember(text, approxLine, missingLine) {
        GeneratedPageCursor.present(text) { line ->
            val t = line.trim()
            if (!PageText.isMark(t)) null
            else if (PageText.markKind(t) == PageText.Quality.APPROXIMATE) approxLine
            else java.lang.String.format(java.util.Locale.US, missingLine, PageText.markPage(t))
        }
    }
    val shown = presentation.shown
    if (shown.isBlank()) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.page_none), style = MaterialTheme.typography.labelMedium)
        }
        return
    }
    // The page is a page: its own paper, a hairline edge, and the number at the foot, so what he is
    // looking at is the page of a book and not text floating on the app's background.
    val density = LocalDensity.current
    val colors = MaterialTheme.colorScheme
    androidx.compose.material3.Surface(
        modifier,
        // Generated text is UI, unlike an original PDF image. Use an opaque theme paper and its
        // matching ink; the native View must not keep a dark hardcoded paint in dark/AMOLED mode.
        color = colors.surface,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(3.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(2.dp)) {
        // The page follows the phone's text size, not just its density: a reader who set 200% gets a page
        // set at 200%, with fewer lines to the page, because the column and the leading both grow with
        // fontScale and the text is measured at the size it is painted. The margins stay in dp - they are
        // the page's edges, not its text. Re-pagination is what keeps this honest: the pages are measured
        // again, and the page number is derived from the sentence (PageLayout.pageOf), so the reader comes
        // back to the same sentence - and the same word - rather than to the same page number.
        // the phone's text size and the reader's own size are one size: the page is measured at the size it
        // is painted at, so the line breaks the reader sees are the ones the boxes were computed on
        // the cap is on the product of the two settings: see ui/TextSize.CAP
        val fontScale = (density.fontScale * scale)
            .coerceAtMost(com.iamahmedgamal.reader.ui.TextSize.CAP / 100f)
        val margin = with(density) { TextPageView.MARGIN_DP.dp.toPx() }
        val column = with(density) { maxWidth.toPx() } - margin * 2
        val lineHeight = with(density) { TextPageView.LINE_DP.dp.toPx() } * fontScale * leading
        val footerHeight = 13f * density.density * fontScale
        val lines = com.iamahmedgamal.reader.ui.TextSize.pageLines(
            with(density) { maxHeight.toPx() }, margin, lineHeight, footerHeight)
        if (lines == 0 || column <= 0f) {
            // Extreme font scale / landscape: do not draw a clipped page with a false page number.
            AccessibleReadingText(text = text, sourcePage = null, scale = scale,
                modifier = Modifier.fillMaxSize(), leading = leading)
            return@BoxWithConstraints
        }
        val spec = PageLayout.Spec(column, lineHeight, lines, PageLayout.isRtl(shown))
        val paint = remember(density.density, fontScale) {
            TextPaint().apply {
                textSize = TextPageView.BODY_SP * density.density * fontScale
                typeface = Typeface.create("serif", Typeface.NORMAL)
            }
        }
        val pages = remember(shown, spec) { PageLayout.paginate(shown, spec) { s -> paint.measureText(s) } }
        val position = remember(pages, presentation, sentenceIndex, sentence, word) {
            GeneratedPageCursor.locate(pages, presentation, sentenceIndex, sentence, word)
        }
        val page = position?.page ?: if (sentence.isBlank()) pages.firstOrNull() else null
        if (page == null && sentence.isNotBlank()) {
            // The chapter text may not have reached this frame after OCR/reload. Never pretend a
            // repeated phrase on another page is the current place.
            androidx.compose.foundation.layout.Column(
                Modifier.fillMaxSize().padding(12.dp).verticalScroll(rememberScrollState())
            ) {
                Text(stringResource(R.string.reader_page_pending), style = MaterialTheme.typography.labelMedium)
                Text(sentence, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp))
            }
        } else {
        val boxes = position?.boxes.orEmpty().map { Rect(it.left, it.top, it.right, it.bottom) }
        val pageDescription = page?.lines?.joinToString("\n") { it.text }.orEmpty()
        androidx.compose.ui.viewinterop.AndroidView(
            factory = { c -> TextPageView(c) },
            modifier = Modifier.fillMaxSize(),
            update = { v ->
                v.contentDescription = pageDescription
                v.show(page, pages.size, boxes, density.density, fontScale,
                    rtl = spec.rtl, ink = colors.onSurface.toArgb(),
                    pageNumberInk = colors.onSurfaceVariant.toArgb(), accent = colors.primary.toArgb())
            },
        )
        }
    }
    }
}

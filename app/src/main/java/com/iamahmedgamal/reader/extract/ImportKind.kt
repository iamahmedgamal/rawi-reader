package com.iamahmedgamal.reader.extract

/** What an incoming file or link is, decided from its name and MIME hint. Pure, so the dispatch is testable. */
enum class ImportKind { PDF, EPUB, DOCX, TEXT, UNSUPPORTED }

object ImportKinds {
    fun classify(displayName: String, mimeHint: String?): ImportKind {
        val mime = mimeHint.orEmpty()
        val lower = displayName.lowercase()
        return when {
            mime.contains("pdf") || lower.endsWith(".pdf") -> ImportKind.PDF
            mime.contains("epub") || lower.endsWith(".epub") -> ImportKind.EPUB
            mime.contains("wordprocessingml") || lower.endsWith(".docx") -> ImportKind.DOCX
            mime.startsWith("text/") || lower.endsWith(".markdown") || lower.endsWith(".txt") || lower.endsWith(".md") -> ImportKind.TEXT
            else -> ImportKind.UNSUPPORTED
        }
    }

    /** What a link points at, from its path alone (query and fragment ignored). */
    fun linkKind(url: String): ImportKind {
        val path = url.substringBefore('#').substringBefore('?').lowercase()
        return when {
            path.endsWith(".pdf") -> ImportKind.PDF
            path.endsWith(".epub") -> ImportKind.EPUB
            path.endsWith(".docx") -> ImportKind.DOCX
            path.endsWith(".txt") -> ImportKind.TEXT
            else -> ImportKind.UNSUPPORTED // an ordinary web page: read it as an article
        }
    }

    /** A pasted or shared link: only http(s) links are importable, and obvious file links route by extension. */
    fun classifyLink(url: String): Boolean =
        url.startsWith("http://") || url.startsWith("https://")
}

package com.iamahmedgamal.reader.data

/** The stored shape of a book: a title and its chapters. Pure, so the pipeline can be tested off-device. */
data class Chapter(val title: String, val text: String, /** 1-based PDF page this chapter starts on; 0 when unknown. */ val pageStart: Int = 0)
data class Doc(val id: String, val title: String, val chapters: List<Chapter>)
data class DocMeta(val id: String, val title: String, val chapterCount: Int, val createdAt: Long,
    /** The type recorded at import ("pdf", "epub", "docx", "text", "link"); empty for books imported before it was recorded. */
    val kind: String = "")
data class Progress(val chapter: Int, val sentence: Int)

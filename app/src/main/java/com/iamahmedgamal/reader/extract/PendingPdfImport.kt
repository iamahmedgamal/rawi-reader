package com.iamahmedgamal.reader.extract

/**
 * One pending protected PDF, never its password. Keep the same dialog through a retry, close it only
 * after success, cancellation or unrelated failure. The caller owns the URI grant and import job.
 */
data class PendingPdfImport<T>(val uri: T, val mime: String?, val wrong: Boolean = false) {
    companion object {
        /** A different import supersedes a pending prompt; retries must match exactly. */
        fun <T> begin(active: PendingPdfImport<T>?, uri: T?, mime: String?, hasPassword: Boolean): PendingPdfImport<T>? =
            active?.takeIf { hasPassword && it.uri == uri && it.mime == mime }

        /** Typed passwords are never retained; only whether this attempt was rejected. */
        fun <T> rejected(uri: T, mime: String?, hasPassword: Boolean): PendingPdfImport<T> =
            PendingPdfImport(uri, mime, wrong = hasPassword)
    }
}

package com.iamahmedgamal.reader.extract

import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Why an import failed, in words a person can act on.
 *
 * The exception messages in the import path are written for a log ("cannot open this PDF", "unsupported
 * file type (application/zip)", "server answered 403"): they name the mechanism, not the problem, and
 * showing them to a reader is how an app looks broken. This maps each of them to one plain reason, and
 * anything unrecognised to "something went wrong and we cannot tell why" rather than to raw text.
 */
enum class ImportReason {
    NETWORK, UNSUPPORTED, NOT_ARTICLE, UNREADABLE, EMPTY, CANNOT_OPEN, LOCKED, OLD_DOC, OTHER;

    companion object {
        /** The reason behind [t], from its own type first and its message second. */
        fun of(t: Throwable): ImportReason {
            var cause: Throwable? = t
            var depth = 0
            while (cause != null) {
                if (cause is UnknownHostException || cause is ConnectException || cause is SocketTimeoutException) {
                    return NETWORK
                }
                // an I/O failure wrapped inside something else came from the network or the stream: the
                // import path's own failures are ImportException, so this is not one of those
                if (depth > 0 && cause is IOException) return NETWORK
                cause = cause.cause
                depth++
            }
            val m = (t.message ?: "").lowercase()
            return when {
                m.contains("unsupported file type") || m.contains("not a valid epub") ||
                    m.contains("epub package file is missing") || m.contains("not a valid word") -> UNSUPPORTED
                m.contains("no readable article text") -> NOT_ARTICLE
                m.contains("no readable text") -> UNREADABLE
                m.contains("empty text") || m.contains("empty document") -> EMPTY
                m.contains("locked with a password") || m.contains("wrong password") -> LOCKED
                m.contains("old .doc format") -> OLD_DOC
                m.contains("cannot open") -> CANNOT_OPEN
                t is IOException -> NETWORK
                else -> OTHER
            }
        }
    }
}

package com.iamahmedgamal.reader.data

/**
 * A file size the way a person reads it: kilobytes under a megabyte, one decimal below 10 MB, whole
 * numbers above it, so a library row says "5.3 MB" and never "5557452 bytes". Pure, so the rounding is
 * testable without a phone.
 */
object Sizes {
    private const val KB = 1024L
    private const val MB = 1024L * 1024L

    fun text(bytes: Long): String {
        if (bytes <= 0L) return "0 KB"
        if (bytes < MB) return "${(bytes + KB - 1) / KB} KB"
        val tenths = (bytes * 10 + MB / 2) / MB
        return if (tenths < 100) "${tenths / 10}.${tenths % 10} MB" else "${(tenths + 5) / 10} MB"
    }
}

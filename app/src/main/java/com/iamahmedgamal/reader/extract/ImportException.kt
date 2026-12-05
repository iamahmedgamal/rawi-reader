package com.iamahmedgamal.reader.extract

/** Thrown when a file cannot be read as a book. Pure, so the readers that throw it compile on the JVM. */
class ImportException(msg: String) : Exception(msg)

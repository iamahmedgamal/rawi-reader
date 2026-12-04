package com.iamahmedgamal.reader.tools

/**
 * JVM aliases for the tests: PdfTools is written against the alias names in PdfEngine.kt, and the
 * tests compile it against Apache PDFBox (the same 2.0.27 the Android port mirrors).
 */
typealias PdfDoc = org.apache.pdfbox.pdmodel.PDDocument
typealias PdfPage = org.apache.pdfbox.pdmodel.PDPage
typealias PdfRectangle = org.apache.pdfbox.pdmodel.common.PDRectangle
typealias PdfStream = org.apache.pdfbox.pdmodel.common.PDStream
typealias PdfContentStream = org.apache.pdfbox.pdmodel.PDPageContentStream
typealias PdfImage = org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject
typealias PdfStripper = org.apache.pdfbox.text.PDFTextStripper
typealias PdfProtection = org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy
typealias PdfAccessPermission = org.apache.pdfbox.pdmodel.encryption.AccessPermission
typealias PdfDocInfo = org.apache.pdfbox.pdmodel.PDDocumentInformation
typealias PdfCosName = org.apache.pdfbox.cos.COSName

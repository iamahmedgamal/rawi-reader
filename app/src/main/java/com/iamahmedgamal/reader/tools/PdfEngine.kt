package com.iamahmedgamal.reader.tools

/**
 * The PDF engine the app ships: pdfbox-android (Apache PDFBox 2.0.27 ported to Android, Apache-2.0,
 * already a dependency of the reader). PdfTools is written against these aliases so the exact same
 * code runs on the JVM build of Apache PDFBox in the tests (tests/PdfJvmAliases.kt).
 */
typealias PdfDoc = com.tom_roush.pdfbox.pdmodel.PDDocument
typealias PdfPage = com.tom_roush.pdfbox.pdmodel.PDPage
typealias PdfRectangle = com.tom_roush.pdfbox.pdmodel.common.PDRectangle
typealias PdfStream = com.tom_roush.pdfbox.pdmodel.common.PDStream
typealias PdfContentStream = com.tom_roush.pdfbox.pdmodel.PDPageContentStream
typealias PdfImage = com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
typealias PdfStripper = com.tom_roush.pdfbox.text.PDFTextStripper
typealias PdfProtection = com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
typealias PdfAccessPermission = com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
typealias PdfDocInfo = com.tom_roush.pdfbox.pdmodel.PDDocumentInformation
typealias PdfCosName = com.tom_roush.pdfbox.cos.COSName

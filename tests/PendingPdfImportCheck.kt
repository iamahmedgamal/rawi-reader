import com.iamahmedgamal.reader.extract.PendingPdfImport

fun main() {
    val pending = PendingPdfImport.rejected("file-a", "application/pdf", false)
    check(!pending.wrong)
    check(PendingPdfImport.begin(pending, "file-a", "application/pdf", true) === pending)
    check(PendingPdfImport.begin(pending, "file-a", "application/pdf", false) == null)
    check(PendingPdfImport.begin(pending, "file-b", "application/pdf", true) == null)
    check(PendingPdfImport.begin(pending, "file-a", "text/plain", true) == null)
    check(PendingPdfImport.begin(pending, null, null, false) == null)
    val wrong = PendingPdfImport.rejected("file-a", "application/pdf", true)
    check(wrong.wrong && wrong.uri == pending.uri && wrong.mime == pending.mime)
    check(PendingPdfImport.begin(wrong, "file-a", "application/pdf", true) === wrong)
    println("ALL PASS: 8 pending protected PDF state checks")
}

import com.iamahmedgamal.reader.extract.ImportException
import com.iamahmedgamal.reader.extract.ImportReason
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * The sentence a person sees when an import fails, asserted for every exception the importer throws.
 *
 * Why this test exists, in one line: on 13 December a harness fed PDFBox's raw InvalidPasswordException
 * into ImportReason.of and got NETWORK, because that exception is an IOException and the fallthrough at
 * the bottom of the mapping catches IOExceptions. The reader would have been told «مفيش نت» about a
 * password. The importer does not pass that exception (it wraps it in ImportException with the sentence
 * first), so the app was correct and the harness was wrong - but the mapping was guarded only by a
 * comment, and a comment does not fail when someone adds a reason above the fallthrough. This test does.
 *
 * Every row below is an exception the importer or a reader actually throws, with the reason the reader's
 * dialog will name. If a row starts failing, the fix is the mapping, not the row.
 */
object ImportReasonCheck {
    private data class Row(val what: String, val thrown: Throwable, val expected: ImportReason)

    private fun rows(): List<Row> = listOf(
        Row("empty pasted text", ImportException("empty text"), ImportReason.EMPTY),
        Row("empty document", ImportException("empty document"), ImportReason.EMPTY),
        Row("link with no article", ImportException("no readable article text at this link"), ImportReason.NOT_ARTICLE),
        // A 4xx is the site refusing us; a 5xx is the site failing at its own end. Each gets its own reason
        // and its own sentence, because NETWORK would tell a person with a working connection that they
        // have no internet, and OTHER would tell them we cannot tell why when we can.
        Row("server answered 403", ImportException("server answered 403"), ImportReason.LINK_REFUSED),
        Row("server answered 404", ImportException("server answered 404"), ImportReason.LINK_REFUSED),
        Row("server answered 500", ImportException("server answered 500"), ImportReason.SERVER_ERROR),
        Row("server answered 502", ImportException("server answered 502"), ImportReason.SERVER_ERROR),
        Row("server answered 503", ImportException("server answered 503"), ImportReason.SERVER_ERROR),
        Row("unsupported mime", ImportException("unsupported file type (application/zip)"), ImportReason.UNSUPPORTED),
        Row("old .doc", ImportException("the old .doc format is not supported"), ImportReason.OLD_DOC),
        Row("cannot open the picked file", ImportException("cannot open file"), ImportReason.CANNOT_OPEN),
        Row("PDF needs a password", ImportException("this PDF is locked with a password"), ImportReason.LOCKED),
        Row("PDF password was wrong", ImportException("wrong password for this PDF"), ImportReason.LOCKED),
        Row("PDF will not parse", ImportException("cannot open this PDF"), ImportReason.CANNOT_OPEN),
        Row("PDF has no readable text", ImportException("this PDF has no readable text"), ImportReason.UNREADABLE),
        Row("EPUB has no readable text", ImportException("no readable text in EPUB"), ImportReason.UNREADABLE),
        Row("not a Word file", ImportException("not a valid Word file"), ImportReason.UNSUPPORTED),
        Row("not an EPUB", ImportException("not a valid epub"), ImportReason.UNSUPPORTED),
        // Upper case on purpose: the mapping lowercases the message, and this row is what proves it.
        Row("not an EPUB, shouted", ImportException("not a valid EPUB"), ImportReason.UNSUPPORTED),
        Row("EPUB package missing", ImportException("epub package file is missing"), ImportReason.UNSUPPORTED),
        Row("no DNS", UnknownHostException("example.com"), ImportReason.NETWORK),
        Row("connection refused", ConnectException("refused"), ImportReason.NETWORK),
        Row("read timed out", SocketTimeoutException("timeout"), ImportReason.NETWORK),
        Row("IO wrapped in something else", RuntimeException("boom", IOException("socket")), ImportReason.NETWORK),
        Row("unknown failure", RuntimeException("?"), ImportReason.OTHER),
        // No message at all: the mapping reads `t.message ?: ""`, and an empty message must still land on OTHER.
        Row("failure with no message", RuntimeException(), ImportReason.OTHER)
    )

    @JvmStatic
    fun main(args: Array<String>) {
        var failed = 0
        for (r in rows()) {
            val got = ImportReason.of(r.thrown)
            val ok = got == r.expected
            if (!ok) failed++
            println((if (ok) "PASS  " else "FAIL  ") + r.what.padEnd(34) + " -> " + got + if (ok) "" else " (expected ${r.expected})")
        }
        println(if (failed == 0) "ALL PASS (${rows().size} rows)" else "$failed of ${rows().size} FAILED")
        if (failed > 0) System.exit(1)
    }
}

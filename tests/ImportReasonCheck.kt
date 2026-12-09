/*
 * Why an import failed, said in words a person can act on instead of the exception's own text.
 * Run: bash tests/run-jvm.sh SUITES=importreason
 */
import com.iamahmedgamal.reader.extract.ImportReason
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

private var checks = 0
private var failures = 0
private fun ck(name: String, ok: Boolean, extra: String = "") {
    checks++
    if (ok) println("PASS $name $extra") else { println("FAIL $name $extra"); failures++ }
}

fun main() {
    // the messages the import path actually throws
    ck("unsupported type", ImportReason.of(Exception("unsupported file type (application/zip)")) == ImportReason.UNSUPPORTED)
    ck("bad epub", ImportReason.of(Exception("not a valid EPUB")) == ImportReason.UNSUPPORTED)
    ck("bad word file", ImportReason.of(Exception("not a valid Word file")) == ImportReason.UNSUPPORTED)
    ck("link is not an article", ImportReason.of(Exception("no readable article text at this link")) == ImportReason.NOT_ARTICLE)
    ck("pdf with no text", ImportReason.of(Exception("this PDF has no readable text")) == ImportReason.UNREADABLE)
    ck("epub with no text", ImportReason.of(Exception("no readable text in EPUB")) == ImportReason.UNREADABLE)
    ck("empty text", ImportReason.of(Exception("empty text")) == ImportReason.EMPTY)
    ck("empty document", ImportReason.of(Exception("empty document")) == ImportReason.EMPTY)
    ck("locked pdf", ImportReason.of(Exception("this PDF is locked with a password")) == ImportReason.LOCKED)
    ck("wrong password is still the locked reason", ImportReason.of(Exception("wrong password for this PDF")) == ImportReason.LOCKED)
    ck("old doc", ImportReason.of(Exception("the old .doc format is not supported")) == ImportReason.OLD_DOC)
    ck("cannot open", ImportReason.of(Exception("cannot open this PDF")) == ImportReason.CANNOT_OPEN)
    ck("cannot open file", ImportReason.of(Exception("cannot open file")) == ImportReason.CANNOT_OPEN)

    // the network, by type rather than by message, including when it is wrapped
    ck("no host", ImportReason.of(UnknownHostException("archive.example")) == ImportReason.NETWORK)
    ck("timeout", ImportReason.of(SocketTimeoutException("read timed out")) == ImportReason.NETWORK)
    ck("wrapped network error", ImportReason.of(RuntimeException("wrapped", IOException("broken pipe"))) == ImportReason.NETWORK)

    // anything unrecognised gets the honest sentence, never the raw text
    ck("unknown is other", ImportReason.of(IllegalStateException("kotlin.Unit is not a thing")) == ImportReason.OTHER)
    ck("null message is other", ImportReason.of(RuntimeException()) == ImportReason.OTHER)

    println("$checks checks, $failures failed")
    if (failures > 0) kotlin.system.exitProcess(1)
}

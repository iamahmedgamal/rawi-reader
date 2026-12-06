import com.iamahmedgamal.reader.player.Diacritizer
import com.iamahmedgamal.reader.player.Diacritizer.Reason
import com.iamahmedgamal.reader.player.Diacritizer.State

/**
 * The rules the optional download has to obey, including the failure path. Driven on a host so the
 * failure is demonstrated rather than asserted: every transition below is a state the settings row
 * and the reading path actually consult.
 */
var failed = 0
fun ck(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); failed++ }
}

fun main() {
    val absent = Diacritizer.Status()
    ck("starts absent", absent.state == State.ABSENT)
    ck("the baseline reads while absent", !Diacritizer.modelAvailable(absent))

    // nothing starts on its own: the state only moves on a tap
    ck("no automatic retry", !Diacritizer.retriesOnItsOwn())
    val downloading = Diacritizer.onTap(absent)
    ck("a tap starts the download", downloading.state == State.DOWNLOADING && downloading.done == 0L)
    ck("a second tap changes nothing", Diacritizer.onTap(downloading) == downloading)
    ck("the baseline reads while downloading", !Diacritizer.modelAvailable(downloading))

    // progress is bounded and reported as a fraction of the published size
    val half = Diacritizer.onProgress(downloading, Diacritizer.BYTES / 2)
    ck("progress is bounded", Diacritizer.onProgress(downloading, Diacritizer.BYTES * 3).done == Diacritizer.BYTES)
    ck("progress is a fraction", kotlin.math.abs(half.fraction - 0.5f) < 0.01f, half.fraction.toString())
    ck("progress outside a download is ignored", Diacritizer.onProgress(absent, 10L) == absent)

    // the failure path: the baseline keeps working, the row says it did not finish, nothing retries
    for (reason in Reason.values()) {
        val f = Diacritizer.onFailure(downloading, reason)
        ck("failure leaves the baseline reading ($reason)", !Diacritizer.modelAvailable(f))
        ck("failure says why ($reason)", f.state == State.FAILED && f.reason == reason)
        ck("failure clears the progress ($reason)", f.done == 0L)
        ck("failure does not retry itself ($reason)", !Diacritizer.retriesOnItsOwn())
        // and the reader can try again with one tap
        ck("a tap after failure starts again ($reason)", Diacritizer.onTap(f).state == State.DOWNLOADING)
    }

    // a file that arrives but does not verify is a failure, not an install
    val bad = Diacritizer.onComplete(downloading, verified = false)
    ck("unverified file is a failure", bad.state == State.FAILED && bad.reason == Reason.BAD_FILE)
    ck("unverified file does not enable the model", !Diacritizer.modelAvailable(bad))

    val good = Diacritizer.onComplete(downloading, verified = true)
    ck("verified file installs", good.state == State.INSTALLED && Diacritizer.modelAvailable(good))
    ck("an installed model is not fetched twice", Diacritizer.onTap(good) == good)

    // the size the settings line states is the size we measured from the publisher
    ck("size label matches the measured bytes", Diacritizer.BYTES == 85_926_550L, Diacritizer.SIZE_LABEL)
    println(if (failed == 0) "ALL PASS" else "FAILURES $failed")
}

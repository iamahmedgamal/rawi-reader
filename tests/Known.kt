import com.iamahmedgamal.reader.extract.PageFlow
import java.io.File

/** The shipped dictionary keyed the way OcrService keys it, for the watermark rule's real-words rescue. */
object Known {
    val words: Set<String> by lazy {
        File("app/src/main/assets/ar_freq.txt").readLines().mapNotNull { l ->
            val i = l.lastIndexOf(' '); if (i > 0) PageFlow.key(l.substring(0, i)) else null
        }.toHashSet()
    }
}

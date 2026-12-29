import com.iamahmedgamal.reader.player.ClipResume
import com.iamahmedgamal.reader.player.WordTimings
fun main() {
    val text = "one two three four"
    val timings = listOf(
        WordTimings.Word("one", 0, 300), WordTimings.Word("two", 300, 600),
        WordTimings.Word("three", 600, 900), WordTimings.Word("four", 900, 1200))
    check(ClipResume.charAt(text,timings, 760) == 4)
    check(ClipResume.seekMs(text,timings,4) == 300)
    check(ClipResume.seekMs(text,timings,5) == 300)
    check(ClipResume.seekMs(text,timings,text.length) == 0)
    check(ClipResume.charAt("two words",timings,760) == null)
    check(ClipResume.seekMs("two words",timings,4) == 0)
    check(ClipResume.charAt(text,null,600) == null)
    check(ClipResume.seekMs(text,timings.reversed(),4) == 0)
    println("8 checks, 0 failed")
}

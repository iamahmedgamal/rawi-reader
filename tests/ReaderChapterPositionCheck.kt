import com.iamahmedgamal.reader.ui.ReaderChapterPosition

fun main() {
    fun checkPosition(index: Int, count: Int, chapter: Int = 0, chapters: Int = 1,
                      finished: Boolean = false, expected: Int) {
        val p = ReaderChapterPosition.from(index, count, chapter, chapters, finished)
        check(p != null)
        check(p.percent == expected) { "index=$index count=$count: expected=$expected actual=${p.percent}" }
        check(p.fraction in 0f..1f)
        check(kotlin.math.abs(p.fraction * 100 - expected) < 1.01f)
    }
    checkPosition(0, 2, expected = 0)
    checkPosition(0, 1, expected = 0)
    checkPosition(1, 2, expected = 50)
    checkPosition(1, 3, expected = 33)
    checkPosition(2, 3, expected = 66)
    checkPosition(1, 2, finished = true, expected = 100)
    checkPosition(0, 1, finished = true, expected = 100)
    checkPosition(0, 2, finished = true, expected = 0)
    checkPosition(1, 2, chapter = 0, chapters = 2, finished = true, expected = 50)
    checkPosition(1, 2, chapter = 1, chapters = 2, finished = true, expected = 100)
    checkPosition(-9, 2, expected = 0)
    checkPosition(5, 2, expected = 100)
    checkPosition(Int.MAX_VALUE - 1, Int.MAX_VALUE, expected = 99)
    check(ReaderChapterPosition.from(0, 0, 0, 0, false) == null)
    check(ReaderChapterPosition.from(0, -1, 0, 0, false) == null)
    println("15 reader chapter cursor checks, 0 failed")
}

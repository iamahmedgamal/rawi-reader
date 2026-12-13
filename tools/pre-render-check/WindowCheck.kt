import com.iamahmedgamal.reader.player.PreRender

fun main() {
    val per = listOf(3,5,4,6,2,7,3,3,5,4,6,2)
    val starts = ArrayList<Int>(); var acc = 0
    for (n in per) { starts.add(acc); acc += n }
    val total = acc
    println("chapters=${per.size} paragraphs=$total starts=$starts")
    for (c in 0 until per.size) {
        val w = PreRender.window(c, starts, total)
        println("chapter=$c window=${w.first}..${w.last} count=${w.count()} chaptersInWindow=${per[c]} + ${if (c+1 < per.size) per[c+1] else 0}")
    }
    var bytes = 0L; val have = HashSet<Int>()
    val w = PreRender.window(4, starts, total)
    val r1 = PreRender.run(total, w.first, until = w.last + 1, { it in have }, { i -> if (i == w.first + 1) false else { have.add(i); bytes += 50_000; true } }, { bytes }, 1_000_000_000)
    println("window pass stop=${r1.stop} rendered=${r1.rendered} cursor=${r1.cursor} windowEnd=${w.last}")
    val r2 = PreRender.run(total, r1.cursor, until = w.last + 1, { it in have }, { i -> have.add(i); bytes += 50_000; true }, { bytes }, 1_000_000_000)
    println("resume stop=${r2.stop} rendered=${r2.rendered} skipped=${r2.skipped} cursor=${r2.cursor}")
    System.exit(0)
}

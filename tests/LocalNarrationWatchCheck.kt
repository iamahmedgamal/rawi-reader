import com.iamahmedgamal.reader.player.LocalNarrationWatch

fun main() {
    var tested = 0
    fun ck(name: String, result: Boolean) {
        check(result) { "FAIL $name" }
        println("PASS $name")
        tested++
    }

    val gate = LocalNarrationWatch()
    val a = requireNotNull(gate.begin())
    ck("first call starts", gate.shouldStart(a))
    ck("first call completes on time", gate.finish(a))
    ck("duplicate completion is stale", !gate.finish(a))
    val b = requireNotNull(gate.begin())
    ck("new ticket differs", a != b)
    ck("an old timer cannot block a new call", !gate.timeout(a))
    val c = requireNotNull(gate.begin())
    ck("superseded queued work will not start", !gate.shouldStart(b) && gate.shouldStart(c))
    ck("stale work completion cannot retire the new call", !gate.finish(b) && gate.shouldStart(c))
    ck("deadline retires permission to play", gate.timeout(c) && !gate.shouldStart(c))
    ck("timeout cannot fire twice", !gate.timeout(c))
    ck("no request queue behind hung call", (1..100).all { gate.begin() == null })
    ck("late native output never accepted", !gate.finish(c))
    val d = requireNotNull(gate.begin())
    ck("explicit retry resumes only after worker returned", gate.shouldStart(d))
    ck("old deadline cannot block retry", !gate.timeout(c))
    ck("new success accepted", gate.finish(d))
    ck("load is bounded", LocalNarrationWatch.LOAD_TIMEOUT_MS == 30_000L)
    ck("sentence synthesis is bounded", LocalNarrationWatch.RENDER_TIMEOUT_MS == 45_000L)

    // Separate initialization and render watches do not cross-retire each other's operations.
    val load = LocalNarrationWatch()
    val render = LocalNarrationWatch()
    val l = requireNotNull(load.begin())
    val r = requireNotNull(render.begin())
    ck("load timeout does not block independent render gate", load.timeout(l) && render.shouldStart(r))
    ck("render remains valid", render.finish(r))
    ck("load remains rejected", !load.finish(l))
    println("ALL PASS ($tested checks)")
}

import com.iamahmedgamal.reader.ui.ThemeChoice

/** The four stored theme modes, held to what the settings sheet offers and what the app reads at launch. */

var failed = 0
fun ck(name: String, ok: Boolean, detail: String = "") {
    if (!ok) { failed++; println("FAIL $name ${if (detail.isEmpty()) "" else "($detail)"}") }
}

fun main() {
    ck("mode 0 follows a dark phone", ThemeChoice.dark(0, systemDark = true))
    ck("mode 0 follows a light phone", !ThemeChoice.dark(0, systemDark = false))
    ck("mode 1 is light on a dark phone", !ThemeChoice.dark(1, systemDark = true))
    ck("mode 2 is dark on a light phone", ThemeChoice.dark(2, systemDark = false))
    ck("mode 3 is dark on a light phone", ThemeChoice.dark(3, systemDark = false))
    ck("only mode 3 is amoled", ThemeChoice.amoled(3) && !ThemeChoice.amoled(0) && !ThemeChoice.amoled(1) && !ThemeChoice.amoled(2))
    ck("an unknown mode falls back to the phone", ThemeChoice.dark(9, systemDark = true))
    ck("an unknown mode is not amoled", !ThemeChoice.amoled(9))
    println(if (failed == 0) "ALL PASS themechoice, 0 failed" else "themechoice $failed FAILED")
}

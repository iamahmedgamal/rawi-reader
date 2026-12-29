package com.iamahmedgamal.reader.player

/**
 * The button on the three-state voice screen must do what it says.
 *
 * The chain tries the online voice, then the bundled one, then the phone's. The bundled engine sits
 * before the phone's, so a person who presses "read with the phone voice" would otherwise hear the
 * bundled voice while the screen said otherwise. This checks the rule that prevents it.
 */
fun main() {
    var pass = 0
    var fail = 0
    fun check(name: String, ok: Boolean) {
        if (ok) pass++ else { fail++; println("FAIL: $name") }
    }

    // the ordinary case: nothing was chosen, the bundled voice reads when the online one cannot
    check("bundled reads when nothing was chosen",
        VoiceChoice.useBundled(true, false, false))

    // the defect this rule was written for: the person pressed the phone-voice button, so the bundled
    // engine must stand aside even though it is earlier in the chain
    check("bundled stands aside when the phone voice was chosen",
        !VoiceChoice.useBundled(true, false, true))

    // a sentence the bundled engine already failed on is not tried again, chosen or not
    check("bundled does not retry a sentence it failed on",
        !VoiceChoice.useBundled(true, true, false))

    // other providers are not the bundled voice, whatever else is true
    check("a cached clip is not the bundled voice",
        !VoiceChoice.useBundled(false, false, false))
    check("the system voice is not the bundled voice",
        !VoiceChoice.useBundled(false, false, false))
    check("the system voice stays the system voice when chosen",
        !VoiceChoice.useBundled(false, false, true))

    // Missing/installed candidate, build flag and persisted explicit selection are independent.
    for (installed in listOf(false, true)) for (enabled in listOf(false, true)) for (chosen in listOf(false, true)) {
        check("request gate $installed/$enabled/$chosen",
            VoiceChoice.canRequestListening(installed, enabled, chosen) == (installed || (enabled && chosen)))
        check("device gate $enabled/$chosen",
            VoiceChoice.phoneFallbackAllowed(enabled, chosen) == (enabled && chosen))
    }

    println(if (fail == 0) "ALL PASS ($pass checks)" else "FAILED ($fail of ${pass + fail})")
    if (fail != 0) kotlin.system.exitProcess(1)
}

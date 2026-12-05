import com.iamahmedgamal.reader.player.VoiceLabel

/**
 * The label a person reads instead of an engine id. The rule has to be boring and predictable: a voice
 * that declares no country is Fusha, one that declares a country is Arabic (that country), anything not
 * Arabic says so.
 */
var failed = 0
fun ck(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); failed++ }
}

fun main() {
    ck("a voice with no country is Fusha", VoiceLabel.kind("ar") == VoiceLabel.Kind.FUSHA)
    ck("the pseudo-region XA is Fusha, not a country", VoiceLabel.kind("ar-XA") == VoiceLabel.Kind.FUSHA)
    ck("an Egyptian voice is regional, not called Fusha", VoiceLabel.kind("ar-EG") == VoiceLabel.Kind.REGIONAL)
    ck("a Saudi voice is regional", VoiceLabel.kind("ar-SA") == VoiceLabel.Kind.REGIONAL)
    ck("an English voice is neither", VoiceLabel.kind("en-US") == VoiceLabel.Kind.OTHER)
    ck("a tag with no language at all is neither", VoiceLabel.kind("") == VoiceLabel.Kind.OTHER)
    ck("the region is extracted for the label", VoiceLabel.regionOf("ar-EG") == "EG")
    ck("no region is returned for a Fusha voice", VoiceLabel.regionOf("ar-XA") == null)
    ck("an underscore tag is understood", VoiceLabel.kind("ar_EG") == VoiceLabel.Kind.REGIONAL)
    ck("case does not matter", VoiceLabel.kind("AR-eg") == VoiceLabel.Kind.REGIONAL)
    ck("isFusha agrees with kind", VoiceLabel.isFusha("ar") && VoiceLabel.isFusha("ar-EG").not())
    println(if (failed == 0) "ALL PASS" else "FAILED $failed")
    if (failed != 0) kotlin.system.exitProcess(1)
}

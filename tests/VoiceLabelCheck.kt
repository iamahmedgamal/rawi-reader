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
    // one label rule, used by the picker and by the reader screen
    val fusha = "فصحى"
    val regional = { code: String -> "عربية ($code)" }
    ck("a Fusha voice is labelled Fusha", VoiceLabel.label("ar-XA", "Arabic", fusha, regional) == fusha)
    ck("a regional voice names its country", VoiceLabel.label("ar-EG", "Arabic", fusha, regional) == "عربية (EG)")
    ck("a non-Arabic voice keeps its own display name",
        VoiceLabel.label("en-US", "English (United States)", fusha, regional) == "English (United States)")
    ck("an empty display name falls back to the tag, not to nothing",
        VoiceLabel.label("fr-FR", "", fusha, regional) == "fr-FR")
    ck("the engine id never appears in a label for a known Arabic voice",
        VoiceLabel.label("ar-xa-x-arc-local", "Arabic", fusha, regional).contains("x-arc").not())

    // two voices can share a label; what the engine declares has to be able to tell them apart
    ck("a voice that says it is male says so", VoiceLabel.detail(listOf("gender=male"), "male", "female") == "male")
    ck("a voice that says it is female says so", VoiceLabel.detail(listOf("gender=female"), "male", "female") == "female")
    ck("a voice that declares nothing gets no word, not a guess",
        VoiceLabel.detail(emptySet(), "male", "female") == "")
    ck("no feature list at all is not a crash", VoiceLabel.detail(null, "male", "female") == "")
    ck("a contradictory engine gets no word", VoiceLabel.detail(listOf("gender=male", "gender=female"), "male", "female") == "")
    ck("an unrelated feature is ignored", VoiceLabel.detail(listOf("network", "notInstalled"), "male", "female") == "")

    println(if (failed == 0) "ALL PASS" else "FAILED $failed")
    if (failed != 0) kotlin.system.exitProcess(1)
}

# VoiceCast contract — what the voice lane must receive

Written 2026-12-06 by the reader lane. This is the handover: the segment shape, the cast rule, and what an
engine has to accept. The code is `app/src/main/java/com/iamahmedgamal/reader/player/VoiceCast.kt`, the checks
are `tests/VoiceCastCheck.kt` (suite `voicecast`, fourteen checks), and the speaker detection behind it is
`extract/DialogueCues.kt`.

## The segment shape

```kotlin
data class Segment(val start: Int, val end: Int, val speaker: DialogueCues.Gender) {
    val isQuote: Boolean get() = speaker != DialogueCues.Gender.UNKNOWN || quoted
    var quoted: Boolean = false
}

fun segments(sentence: String): List<Segment>
```

- Offsets are into **the sentence as it is spoken**, end exclusive, and the segments **cover it with no gaps**:
  `segments[i].end == segments[i + 1].start`, the first starts at 0, the last ends at `sentence.length`.
- A sentence with no quotes is one segment with `speaker = UNKNOWN` and `quoted = false`.
- A quoted span is its own segment with `quoted = true`, even when the speaker could not be settled — merging it
  into the narration would make the voice jump for nothing.
- `Gender` is `MALE`, `FEMALE` or `UNKNOWN`. It comes from the narration around the quote (a perfect-tense speech
  verb, then a known name, then nothing). It is a heuristic and it is allowed to be wrong; what it must never do
  is be *silently* wrong, which is why `UNKNOWN` exists and is common.

## The cast rule

```kotlin
fun castFor(speaker: Gender, narrator: String?, male: String?, female: String?): String?
```

| speaker | character voice available | result |
| --- | --- | --- |
| MALE | yes | the male voice id |
| FEMALE | yes | the female voice id |
| MALE / FEMALE | no | the narrator |
| UNKNOWN | either | the narrator |
| any | no narrator | `null` — no voice, and the caller must not invent one |

`needsCast(sentence, male, female)` answers whether any part of the sentence needs more than the narrator.

## What the engine must accept

1. **A voice id per segment, not per book.** The player will call the engine once per segment with the id
   `castFor` returned, so a voice must be switchable mid-sentence without a gap that is longer than a breath.
2. **The segment text, not the sentence.** The engine receives `sentence.substring(start, end)`. It must not
   re-split or re-order it, and it must not add text of its own: the offsets are how the marker on the page
   stays on the right word.
3. **Its own word boundaries.** If the engine returns per-word timings, they are for the segment it was given.
   The reader adds `start` to every offset before matching words to the page.
4. **Two voices minimum**: one narrator and one character voice. A book with only a narrator is a valid
   configuration and the default; the split must not change how that sounds.
5. **A missing voice is not an error.** If a voice id is unknown to the engine, the segment is spoken by the
   narrator and nothing is shown to the reader. A silent fallback is worse than a wrong voice; a dialog is worse
   than both.

## What the reader lane still owes

- The wiring: `ReadingService.speakCurrent` calling per segment, and the marker offset adjusted by `start`.
- Nothing else changes on the page: `WordHighlight` already treats a sentence as a run of words, and the split
  does not move word boundaries.

## Update 01:03 — what the engine receives

`plan(sentence, chapterOffset, narrator, male, female)` returns `List<Planned>`, and `Planned` is the shape the
engine gets: `start`, `end` (into the sentence), `speaker`, `quoted`, `voice` (already resolved by the cast rule),
and `chapterOffset` — the absolute position of the chunk inside the chapter, so a resumed chunk and a marker on
the page point at the same place.

Three rules that go with it: the engine must never resolve a voice again, because the cast rule owns that mapping
and what the reader sees has to be what is spoken; neighbouring chunks that share a voice are left unmerged for
the engine to merge, since merging here would hide the boundaries the marker uses; and an unknown speaker is
always the narrator, never a guess.

# Initial OCR durable queue — review checkpoint, tests pending

Exact source base 0b90ba33ad19269cb607d53249c79e7bf87aae35. Importer previously published blank chapter JSON and visible metadata before setOcrNext(0), which writes a SharedPreferences mirror asynchronously. A process death in this window can leave the saved private PDF and an exposed book with no queued OCR. Existing atomic batch cursor starts only after batch one.

New addOcr publishes initialized cursor and a small durable metadata queue index; recovery enumerates markers plus legacy preferences, reads authoritative atomic JSON only for marked books, restores pending work, repairs complete stale metadata, and shows missing-source stopped state without losing committed text. Recovery precedes listing. No guessing from ordinary legacy empty books, no extra voice or network behavior. The source's original URI is never needed for this path. A crash before metadata exposure remains an unexposed incomplete import, not a visible phantom book.

Added pure file-state regression and Android Store synthetic test. Cloud disconnected before tests could be executed; no compile, device verification or release is claimed. Source checkpoint only.

## Actual JVM verification

PASS 24/24 checks on exact source commit `c1a7ef3bfd102b1f39d4be7f1e8560b92554f4ce`, Kotlin 2.2.21 and org.json 20240303, with all 11 fetched source blobs independently checked against Git hashes. Seven added checks cover missing initial preferences, durable page-zero state, stale metadata vs committed cursor, missing private source with saved text retained, completed book no requeue without source, completion metadata, and reproduction of the original missing marker. This run used synthetic files only. Full Android build, Robolectric Store test and physical process-death exercise remain unverified.

## Malformed checkpoint follow-up

Reproduced `recover` incorrectly reporting PENDING for a JSON object in place of a chapter array. New validation requires real integer cursor/total/unreadable values, consistent counts, valid title and chapter arrays with textual chapter fields. Malformed records stay stopped and unmodified. Actual 31/31 JVM checks pass (7 additional malformed-state fixtures; original failure reproduced first). Android SDK, Gradle and AVD absent in current cloud after reset; no Android process-kill or full build claim. No TTS change.

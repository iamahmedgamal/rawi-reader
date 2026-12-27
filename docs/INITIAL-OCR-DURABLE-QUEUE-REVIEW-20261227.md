# Initial OCR durable queue — review checkpoint, tests pending

Exact source base 0b90ba33ad19269cb607d53249c79e7bf87aae35. Importer previously published blank chapter JSON and visible metadata before setOcrNext(0), which writes a SharedPreferences mirror asynchronously. A process death in this window can leave the saved private PDF and an exposed book with no queued OCR. Existing atomic batch cursor starts only after batch one.

New addOcr publishes initialized cursor and a small durable metadata queue index; recovery enumerates markers plus legacy preferences, reads authoritative atomic JSON only for marked books, restores pending work, repairs complete stale metadata, and shows missing-source stopped state without losing committed text. Recovery precedes listing. No guessing from ordinary legacy empty books, no extra voice or network behavior. The source's original URI is never needed for this path. A crash before metadata exposure remains an unexposed incomplete import, not a visible phantom book.

Added pure file-state regression and Android Store synthetic test. Cloud disconnected before tests could be executed; no compile, device verification or release is claimed. Source checkpoint only.

# Signing keys

One line each, newest first. The certificate SHA-256 is what `apksigner verify --print-certs` prints for
every APK this project ships, so a build that carries the wrong key is visible here before it reaches a phone.

| Key | Certificate SHA-256 | From | Why it changed |
| --- | --- | --- | --- |
| `rawi-upload-2026-12` (current) | `2D:C4:B0:FC:C7:3E:B8:F5:C0:77:53:C8:9D:6D:DB:78:C2:97:43:6D:49:F4:9B:67:8E:78:40:1C:A4:8A:3C:63` | 2026-12-15 | Replaces the key below, which was committed to this public repository with its password. |
| `test` (retired) | `5B:8D:D2:37:5A:F7:EE:40:6F:57:B9:A7:92:4D:00:23:AA:FF:60:4C:3B:BD:60:0F:2D:4C:2D:77:A3:EF:60:56` | 2026-12-05 | Retired 2026-12-15: the keystore and its password sat in the public history, so it is treated as compromised. Every APK published before that date is signed with it and cannot be updated over by a new-key build; those devices need one uninstall. |

Where the current key lives: the user's vault, plus four Actions secrets on this repository
(`RAWI_KEYSTORE_B64`, `RAWI_STORE_PASSWORD`, `RAWI_KEY_PASSWORD`, `RAWI_KEY_ALIAS`). Nothing key-shaped is in
the tree: `app/build.gradle.kts` builds its signing config from those environment names only.

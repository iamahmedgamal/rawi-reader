# Audio cache Worker (local only)

Cloudflare Worker + R2 implementation of the caching spec (2026-12-04), with Inworld TTS as the
online voice. **Not deployed, no account created, free tier only.** Plain ES module, no dependencies,
no build step.

## Routes
- `GET /health` -> `{ok:true}`
- `GET /manifest?book=ID&page=N` -> `{book,page,paragraphs:[{id,key,ext,present}]}` — `present` is
  checked against R2 on every call, so it is never stale.
- `POST /enqueue` `{book?, page?, voice, provider?, settings?|rate/pitch/style/lang/model, paragraphs:[{id,text}]}`
  -> `{results:[{id,key,ext,status}], used, cap, userUsed, userCap}` where status is `cached` | `generated` | `failed` |
  `off` | `capped` | `user_capped` | `too_long`. At most 5 paragraphs per request.
  Optional body field `client` (8-64 chars of A-Za-z0-9_-) identifies the user; without it the caller IP is used.
  Each user gets `USER_DAILY_CHAR_CAP` generated chars per day (default 4000); cache hits are free.
- `GET /audio/{voice}/{key[0:2]}/{key}.{ext}` -> bytes from R2 with an immutable cache header.
- `GET /timings?voice=..&key=..` -> `{words:[..],starts:[ms],ends:[ms]}` for one paragraph, or 404
  when that paragraph has no timings (cached before timings existed, or a provider that sent none).

## Bindings (wired at deploy time, not here)
- `AUDIO`: R2 bucket. Keys are `audio/...` for files, `timings/{voice}/{key}.json` for word timings,
  `index/{book}.json` for the page index, and `usage/YYYY-MM-DD.json` for the day's generated
  characters.
- `PROVIDERS`: list of descriptors, e.g. `[{name:'inworld', lang:'ar', model:'inworld-tts-2'}]`.
- `INWORLD_API_KEY`: the provider key, as a Worker secret. Never in code, never in the app.
- `TTS_OFF`: set to `"1"` to stop all generation immediately (cached audio keeps serving).
- `DAILY_CHAR_CAP`: characters allowed per UTC day. Default 20000. The free credit is finite
  (~40k characters), so this is a hard stop.
- `TTS` / `SLEEP` / `NOW`: optional injections. Tests pass their own; production uses the built-in
  `fetch` call and the real clock.

## Providers
- `inworld`: POST `https://api.inworld.ai/tts/v1/voice`, OGG Opus 48 kHz 64 kbps, response
  `audioContent` base64, plus `timestampInfo` when the request asks for `timestampType: WORD`.
  Stored as `.ogg`; timings stored beside it. Body builder is exported as `inworldBody` and tested.
- Anything else falls back to `.mp3`; the extension always comes from the provider that generated the
  file, and the answer carries it back so the app fetches exactly what exists.

## Rules implemented
- key = `sha256(voice|settings|normalized_text)` where settings is
  `rate=…;pitch=…;style=…;lang=…;model=…` (language and model change the audio, so they change the key).
  Path `audio/{voice}/{key[0:2]}/{key}.{ext}`. Normalization and formatting match the app byte for
  byte; the cross-implementation vector is
  `23467cc6879bc708f2f89e8cb5bdf13e412b475a2e06c129c571fe0d3f9f17a4`
  (voice `ar-1`, settings `rate=1.00;pitch=0.00;style=;lang=ar;model=inworld-tts-2`, text
  `نص عربي بسيط`).
- A cached paragraph is never re-rendered: existence is checked before any provider call, and the
  index is only updated for `cached`/`generated`.
- 429 -> backoff 1/2/4/8 s, three attempts per provider, then the next provider.
- A non-429 failure is not retried on the same provider.
- Text over 2000 UTF-16 units is refused (`too_long`) rather than split: concatenating Opus streams
  plays badly, and a paragraph is ~240 chars.

## Tests
```bash
node --test test.mjs   # 31 tests, mock R2 bucket and mock TTS provider, no network
```

## Free-tier ceilings (from the spec)
R2: 10 GB + 10M reads/month. Workers: 100k requests/day. Inworld: ~40k characters of free credit
left, 2 concurrent requests, so `DAILY_CHAR_CAP` and `TTS_OFF` are the spend guards.

## Tests
`node --test test.mjs` — 24 tests, no network, mock R2 and an injected TTS. Covers the cache-key
parity vector, normalization, provider body shape, timings parsing/storage/serving, the off switch,
the daily cap, the too-long refusal, provider fallback, the 429 ladder, the five-paragraph limit, the
manifest, the audio route and the error paths.

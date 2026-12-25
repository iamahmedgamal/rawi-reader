# ReadVoxa — product roadmap (proposal, not activated)

ReadVoxa / ريد فوكسا is a provisional display identity. The core is an offline-first Android document reader, distributed through Google Play only. No paid server, paid speech API, account requirement, or public upload of documents is planned. The existing package and signing identity remain stable.

## Free core — do not paywall
- Local PDF, Word, EPUB, text import; available local OCR, preparation progress and recovery.
- Read the full imported document; local listening when a voice is genuinely accepted, background playback, sleep timer and resume.
- RTL Arabic and LTR English, accessible controls, normal reading/voice settings, and offline library access.
- No ads interrupting reading or speech. Do not restrict or watermark user-owned books, break OCR, or advertise unsupported accents.

## Optional Pro: one-time purchase hypothesis
Test demand only after the free core and natural narrator pass the actual device/quality release gate. A prospective optional one-time upgrade could add advanced library organization, batch imports, additional pronunciation controls, and extra voices **only** when each voice has verified rights, listening quality and Android coverage. It must not gate the working basic narrator or scan access. No subscription initially.

Illustrative price experiment (not a checkout or promise): around EGP 129 (test EGP 99–149), with a possible USD $6.99 localized starting tier. Use the real store-provided localized price and validate demand and policy before setting anything live. No alternate payment flow for digital features in the Play app.

## Billing and app-scoped management — future work only
- Use official Google Play Billing for any digital upgrade. Verify a PURCHASED purchase and its correct app/product binding, never unlock PENDING transactions, acknowledge, restore and reconcile refunds/revocation. Verify on an auth-protected service within proven free allowances; do not create fake activations or client-only trusted entitlements. Signed offline rights may enable Pro without breaking the free reader when connectivity is unavailable. Test purchase callbacks, retries and refunds in authorized sandbox before taking money.
- A future ReadVoxa-scoped admin configuration may manage optional feature flags and an evidence-based voice/model catalog (version, hash, size, quality acceptance, rights, minimum build). Enforce app-specific authorization on the service, use safe default and last-known-good offline configuration, and validate revisions before publication. Remote switches must never stop basic reading or make private document processing depend on a server.
- Keep analytics anonymous/aggregate and explicitly optional. Never collect book text, page images, generated audio, filenames, paths, listening contents, purchase tokens in logs, or private keys. No user document storage in admin. No shared implicit admin access between apps.
- No paid infrastructure, deployed payment system, admin activation, fake entitlements, production settings changes or monetization gates are included in the current code. If the free limits and reliable entitlement verification cannot be demonstrated, keep the reader fully free and defer Pro.

Official reference points for future implementation (check then-current requirements): [Play payments](https://support.google.com/googleplay/android-developer/answer/9858738), [Billing security](https://developer.android.com/google/play/billing/security). No purchase, product creation, service deployment or Play submission is authorized by this document.

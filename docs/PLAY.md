# ReadVoxa — Google Play readiness (owner only)

- Provisional listing: ReadVoxa — PDF Voice Reader (ريد فوكسا). Final name/brand review before publication; no change to package/application identity.
- Personal account rules: new apps need a closed test with 12 testers for 14 days before production.
- Android phone app submissions and updates require targetSdk 36 from August 31, 2026. See the [official target API policy](https://support.google.com/googleplay/android-developer/answer/11926878). Match compileSdk 36; use AGP 8.10.1, Gradle 8.11.1, Kotlin + Compose compiler plugin 2.2.21, and JDK 17.
- Native libraries must support 16 KB pages on 64-bit devices. Run the local ELF + APK archive gate in `tests/check_native_alignment.py` and official `zipalign -c -P 16 -v 4`. Validate a bundle-generated split APK, not only a compact debug APK; `-Pverify16kPackaging` exercises uncompressed JNI entries in a private debug build. A passing archive audit is not a device runtime result. See [Android native page-size guidance](https://developer.android.com/guide/practices/page-sizes).
- Ship an AAB (`gradle :app:bundleRelease`) signed with a private upload key. Never commit it. Enrol in Play App Signing.
- Category: Books & Reference (not health/finance/VPN/government, which personal accounts cannot publish).
- Data safety: no account, no analytics, no ads SDK. Imported documents and generated speech stay on
  device. The app fetches article URLs that the user explicitly enters; remote speech is disabled.
  An optional Android platform voice must report that it works offline and must be explicitly selected;
  this is not the natural narrator. Review the behavior of the actual third-party engine on a device.
- Play is the only distribution channel. Direct APK sideload prompts, installer permission and updater
  file provider are removed. A debug APK is solely for private engineering validation.
- Release blocked: the previous TinyVoca checkpoint is not cleared for client use by its publisher and
  is excluded from normal APK packaging. A developer can opt into private lab-only testing explicitly
  with `-PexperimentalTinyVoca`. Do not redistribute the lab APK. Remove the release artifact gate
  only when a replacement is commercially cleared, its package integrity verified, and real Android
  listening/quality, privacy, and stability acceptance documented. MSA/English quality is not proof of
  natural Egyptian speech, and Egyptian support must not be claimed until separately accepted.
- Permissions: INTERNET, FOREGROUND_SERVICE_MEDIA_PLAYBACK (declare "media playback" in the foreground-service form), POST_NOTIFICATIONS, WAKE_LOCK.
- Needs: privacy policy URL, 512px icon, 1024x500 feature graphic, 2-8 phone screenshots, short and full description in Arabic and English.
- Content rights: the app reads files the user supplies. No book library, no sharing between users.
  Review and include the exact model/runtime terms and credits before distributing a replacement narrator.
- Ads (later): clean ad content only, no personal-data collection beyond the ad SDK, declare it in Data safety.

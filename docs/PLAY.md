# Google Play readiness (publish from the iJimmy personal account)

- Personal account rules: new apps need a closed test with 12 testers for 14 days before production.
- targetSdk 35 now. Bump yearly (Play requires the latest within a year of release).
- Ship an AAB (`gradle :app:bundleRelease`) signed with a private upload key. Never commit it. Enrol in Play App Signing.
- Category: Books & Reference (not health/finance/VPN/government, which personal accounts cannot publish).
- Data safety: no account, no analytics, no ads SDK. Documents stay on device, and article links are
  fetched from the site the user names. **One exception has to be declared:** when the online voice is
  used, the text of the paragraph being read is sent to the voice provider to be spoken, and the
  resulting audio is cached on our storage. Declare "app functionality: audio text sent to a
  third-party speech service" and link the provider's privacy policy in the listing. The offline
  system voice sends nothing.
- Permissions: INTERNET, FOREGROUND_SERVICE_MEDIA_PLAYBACK (declare "media playback" in the foreground-service form), POST_NOTIFICATIONS, WAKE_LOCK.
- Needs: privacy policy URL, 512px icon, 1024x500 feature graphic, 2-8 phone screenshots, short and full description in Arabic and English.
- Content rights: the app reads files the user supplies. No book library, no sharing between users.
  Generated audio is the provider's output under their terms; the attribution line in docs/NOTICE.md
  belongs in the About screen before release.
- Ads (later): clean ad content only, no personal-data collection beyond the ad SDK, declare it in Data safety.

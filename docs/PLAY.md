# Google Play readiness (publish from the iJimmy personal account)

- Personal account rules: new apps need a closed test with 12 testers for 14 days before production.
- targetSdk 35 now. Bump yearly (Play requires the latest within a year of release).
- Ship an AAB (`gradle :app:bundleRelease`) signed with a private upload key. Never commit it. Enrol in Play App Signing.
- Category: Books & Reference (not health/finance/VPN/government, which personal accounts cannot publish).
- Data safety: collects nothing. Documents stay on device. Article links are fetched directly from the site the user names. No analytics, no ads SDK yet.
- Permissions: INTERNET, FOREGROUND_SERVICE_MEDIA_PLAYBACK (declare "media playback" in the foreground-service form), POST_NOTIFICATIONS, WAKE_LOCK.
- Needs: privacy policy URL, 512px icon, 1024x500 feature graphic, 2-8 phone screenshots, short and full description in Arabic and English.
- Content rights: the app reads files the user supplies. No book library, no sharing between users.
- Ads (later): clean ad content only, no personal-data collection beyond the ad SDK, declare it in Data safety.

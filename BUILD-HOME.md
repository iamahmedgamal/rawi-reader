# rawi-builds

Private build home for Rawi (`com.rawi.reader`). It exists because the build box has 2 GB of RAM and dies at
`mergeExtDex`, so the APK has to be assembled on a runner, and because a signed build needs the upload key.

## What is here

- The app source this repository builds, taken from the `build/rawi-2026-12-15` branch of `iamahmedgamal/rawi-reader`.
- `app/build.gradle.kts` reads the upload key from the environment. Nothing key-shaped is committed, here or
  anywhere else: no keystore, no password, no fixed path.
- `.github/workflows/signed-build.yml` — dispatch it by hand. It builds release and debug, signs both with the
  upload key, and prints `apksigner verify --print-certs` plus the sha256 of each file.

## The four secrets it expects

`RAWI_KEYSTORE_B64` (base64 of the keystore), `RAWI_STORE_PASSWORD`, `RAWI_KEY_PASSWORD`, `RAWI_KEY_ALIAS`.
They are set on this repository. The keystore itself lives in `iamahmedgamal/rawi-signing`; its password lives
in the user's password manager. The certificate is `2D:C4:B0:FC:C7:3E:B8:F5:C0:77:53:C8:9D:6D:DB:78:C2:97:43:6D:49:F4:9B:67:8E:78:40:1C:A4:8A:3C:63`,
alias `rawi-upload-2026-12`.

## Rules

- Never make this repository public.
- Never commit a keystore, a password, or a `local.properties`.
- A signed build that prints a different certificate than the one above is a defect, not a detail.

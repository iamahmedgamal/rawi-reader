# How a Rawi release is built

The official path, as of 16 December 2026. It exists because Actions minutes on private
repositories run out, while public repositories have no limit — and because the signing key must
never sit in a public place.

1. **Compile on public minutes, unsigned.** The 1.1.0 source is mirrored to the public repository
   `iamahmedgamal/rawi-reader`, branch `sync/rawi-1.1.0`. Its workflow
   `.github/workflows/unsigned-release.yml` runs `assembleRelease` and `testDebugUnitTest` and
   uploads the unsigned APK as the `rawi-unsigned-apk` artifact. That workflow carries no keystore,
   no password and no token: a public build cannot touch the signing key.

2. **Sign on the owner's machine.** Pull the artifact, then:

       zipalign -f -p 4 app-release-unsigned.apk aligned.apk
       apksigner sign --ks rawi-upload-2026-12-b.jks --ks-key-alias rawi-upload-2026-12-b \
         --ks-pass file:pw1.txt --key-pass file:pw2.txt \
         --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true \
         --out rawi-signed.apk aligned.apk

   The keystore and its password live in the private repository `iamahmedgamal/rawi-signing`.
   `apksigner` reads one password per file, so `--ks-pass` and `--key-pass` need two files even
   when the password is the same.

3. **Verify before publishing.** `apksigner verify --print-certs` must print
   `27:47:60:10:AF:FF:F7:BE:61:4A:CD:78:5D:B3:62:F9:1A:CE:B0:AA:0C:90:A8:2E:B7:84:A9:AA:C9:1D:E7:87`,
   `aapt2 dump badging` must show the expected versionCode and versionName, `zipalign -c 4` must
   pass, and the published asset is downloaded again and re-hashed.

4. **Publish on the private repository** `iamahmedgamal/rawi-builds`: replace the asset on the
   release, update the notes with the sha256 and the certificate, and keep the source tree in sync
   with the branch that was built.

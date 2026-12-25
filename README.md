# PayamPak

Android SMS client for fast bulk deletion of read messages. Messages are removed without showing their text in the list; deleted messages stay in a recycle bin for 10 minutes and can be restored.

## Build

Requirements: JDK 17, Android SDK (compileSdk 35).

```bash
./gradlew :app:assembleDebug
```

Release build (signed with `keystore/REMOVED_SIGNING_SECRET.jks`; passwords via env vars or defaults):

```bash
./gradlew :app:assembleRelease
```

## download-site

Static download page plus APK files in `download-site/`. Deploy the folder to any static host (Cloudflare Pages, GitHub Pages, etc.). `index.html` points at the latest APK (`PayamPak-1.12.apk`).

## Notes

- Signing keystore (`keystore/`) is gitignored; keep it safe.
- `sites.manifest.json` describes the download-site deployment.

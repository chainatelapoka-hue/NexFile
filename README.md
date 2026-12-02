# NexFile

NexFile is a Kotlin + XML Android file manager (minimum Android 7.0 / API 24).

## Features

- SAF-based browsing for selected local/removable storage and installed cloud document providers (for example, Google Drive when installed).
- Persistent dark/light theme preference.
- File search, category filters and multi-selection.
- Copy, move, rename, delete, share and file properties.
- ZIP creation and extraction with ZIP path traversal checks.
- FTP/FTPS and SMB remote directory listing.
- WebDAV endpoint response check.
- R8 code shrinking and resource shrinking.
- GitHub Actions checks that the release APK is smaller than 15,000,000 bytes.

## Build

Use JDK 17, Gradle 8.13 and Android SDK 36:

```bash
gradle --no-daemon :app:assembleRelease
```

The release build expects these environment variables to point to a persistent signing keystore:

- `NEXFILE_KEYSTORE_PATH`
- `NEXFILE_STORE_PASSWORD`
- `NEXFILE_KEY_ALIAS`
- `NEXFILE_KEY_PASSWORD`

## GitHub Actions release signing

Add the following repository Actions secrets under **Settings → Secrets and variables → Actions**:

- `ANDROID_KEYSTORE_BASE64`: base64-encoded contents of the release `.jks` file.
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

The workflow builds a temporary-key APK for validation if these secrets are absent, but it deliberately does not publish that APK as a GitHub Release. A persistent key is required so future app updates can be signed with the same certificate. Keep a secure offline backup of the keystore and passwords; losing them prevents signing compatible updates.

## Current limitations

- FTP/FTPS and SMB currently list remote directory entries; remote upload/download is not implemented.
- Cloud access uses Android's installed document providers; it is not a built-in cloud account client.
- WebDAV currently checks the endpoint response only; file browsing and transfer are not implemented.
- RAR, 7z and encrypted ZIP are not supported.

# NexFile

Kotlin + XML Android file manager, minSdk 24.

- SAF browsing for local/removable storage and installed cloud document providers (Google Drive when installed)
- Default dark theme with persistent light/dark switching
- Search, category filtering and multi-select
- SAF copy/move, rename, delete, share and properties
- ZIP creation/extraction with traversal protection
- FTP over explicit TLS and SMB share directory listing
- WebDAV endpoint connectivity check
- R8/resource shrinking; GitHub Actions enforces APK below 15,000,000 bytes

Build using JDK 17, Gradle 8.13 and Android SDK 36:
\`gradle --no-daemon :app:assembleRelease\`

Limitations: FTP/SMB currently list remote directory entries; remote upload/download is not implemented. Cloud is accessed via Android's installed document providers. WebDAV currently checks endpoint response only. RAR/7z/encrypted ZIP are not included.

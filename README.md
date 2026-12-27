# Locally

A small Material 3 Android launcher for static frontends from GitHub. Android 12+.

## Use
1. Open Settings and enter `owner/repository`, branch (default `dev`), frontend directory (default `Frontend`), entry (default `index.html`). The prefilled repository is `koibitodev/chat`.
2. For private repositories, create a fine-grained GitHub personal access token with Contents read-only permission for that repository. Public repositories can work without a token. The token is encrypted with an Android Keystore AES-GCM key.
3. Fetch downloads a ZIP pinned to the current branch commit, extracts the chosen directory, checks the entry file, and activates it only after success. The previous snapshot is retained for rollback. Repeated fetches for the same commit are skipped.
4. Start hosts the saved snapshot on `127.0.0.1` and opens a nearly fullscreen WebView with a configurable status bar. Fetch & start combines both. Back navigates page history, then offers to return to the launcher. The server stops when the preview is closed. The Start chevron offers up to ten top-level HTML files from the downloaded snapshot. Back at the root opens Stay, Refresh, and Leave. Set the preview status bar hex color independently of the launcher.

## Preview behavior
- Plain HTML/CSS/JS or a precompiled static build (e.g. `dist`). No Node.js runtime or frontend build on the phone.
- External HTTPS assets, APIs and WebSockets use normal WebView rules; CORS and mixed-content limits are not bypassed. External top-level links open in the browser. Websites may use local storage, cookies and IndexedDB. Settings changes isolate the next preview by clearing browser data.
- The loopback server checks the Host and a random session cookie; it does not bind to Wi-Fi. It serves read-only files, handles MIME types and single byte ranges, and can fall back to the entry HTML for SPA navigation. Only trusted frontend code should be loaded.
- File inputs use Android's file picker; HTTP(S) downloads are delegated to DownloadManager after confirmation. Blob and data URL downloads are not supported. Keep the preview open for local-file downloads. Camera/microphone permissions are not requested.
- Archives are limited to 192 MiB compressed and unpacked, 20,000 entries. GitHub zipball downloads the entire repository but only the configured directory is extracted. LFS pointer files and Git submodules are not automatically expanded.

## Build
Java 17, Android SDK 35, Gradle 8.9. Run `gradle testDebugUnitTest lintDebug assembleDebug`. The `release.yml` workflow builds release and debug APKs on each main push, manual dispatch or `v*` tag. Set the repository Actions secret `KEY_JSON` to a JSON object with these nonempty string fields: `KEYSTORE_PASSWORD`, `KEY_PASSWORD`, `KEY_ALIAS`, `KEYSTORE_TYPE` (PKCS12 or JKS), and `KEYSTORE_BASE64`. Minified JSON is supported. Only the release APK signed and verified with that key is uploaded when signing succeeds; otherwise the workflow uploads the verified debug fallback. The artifact includes a checksum and signing result. Tags publish the chosen APK to a GitHub release. Keys are never committed or included in the artifact. Android requires the same certificate for upgrades; back up app data before uninstalling a differently signed build.

### Startup regression test
CI also launches the application on an Android 15 emulator, opens Settings, returns to the launcher and recreates the Activity. This checks window-insets initialization and Material layout inflation on a running Android system, not just the JVM build.

## Projects and local folders (1.2.0)
The old single project is preserved as **Default project**. Use the plus button to create a project and the left menu to switch. Names, source mode, repository settings, encrypted token, entry file, port, status bar and snapshots are independent. Ports are unique within the app, so origin-based website storage is separate; cookies on the same loopback host are not fully isolated.

Local mode opens Android's Storage Access Framework folder picker and retains read permission. It copies a bounded read-only snapshot (192 MiB, 20,000 items) of the selected tree on save, switch, Sync, Start, and preview Refresh. Relative assets and nested folders are included. No files in the original folder are modified or deleted. The app can fall back to the first top-level HTML when the configured entry is missing. Local folder access needs to be reselected if Android revokes the persisted permission. Project deletion removes only private data and requires at least one other project.

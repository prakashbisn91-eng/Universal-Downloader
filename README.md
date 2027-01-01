# Universal Downloader (Android)

A production-quality Android application built with **Kotlin, Jetpack Compose, Material 3, MVVM, SQLite, Coroutines, and Scoped Storage** for downloading legally accessible and authorized files.

## Features
- **5-Tab Modern Navigation:** Home, Browser, Downloads, Files, and Settings.
- **Smart Link Analyzer:** Validates URLs, blocks local/private SSRF addresses, follows safe redirects, inspects HTTP status, MIME type, content length, filename (`Content-Disposition`), and resumable (`Accept-Ranges`) support.
- **Resumable Download Engine:** Concurrent download limits, Pause/Resume via HTTP `Range` requests, Cancel, Retry, duplicate detection, progress bar, speed, and ETA.
- **In-App Web Browser:** Address bar with Google Search, Back/Forward/Refresh/Home, Bookmarks, Browsing History, Share page, and supported file detection.
- **Optional Floating Shortcut Button:** User-enabled draggable circular overlay (`SYSTEM_ALERT_WINDOW`) with customizable size & transparency. Never uses Accessibility Services or monitors private browser data.
- **Internal File Manager:** Grid/List view, search, sort, categories (`Videos`, `Music`, `Images`, `PDFs`, `Documents`, `Archives`, `Other`), long-press multi-select delete, rename, Share, and Open With via `FileProvider`.
- **Light (Default) & Dark Material 3 Themes** matching `#2563EB` primary, `#7C3AED` secondary, and `#F7F8FC` background.

## Project Architecture
```
app/src/main/java/com/universaldownloader/app/
├── model/          # Data classes & enums
├── security/       # URL validation, SSRF blocking, file naming, formatters
├── analyzer/       # Safe HTTP HEAD/GET link analyzer
├── database/       # SQLiteOpenHelper (downloads, bookmarks, history) + settings
├── download/       # Resumable coroutine download engine + FileProvider helpers
├── service/        # Optional movable floating overlay shortcut service
└── ui/
    ├── theme/      # Material 3 Light & Dark themes
    ├── components/ # Shared file-type badges & icons
    ├── viewmodel/  # MVVM MainViewModel
    └── screens/    # Home, Browser, Downloads, Files, Settings
```

## Build APK via GitHub Actions (No Local Android Studio Required)
1. Push this project to a GitHub repository.
2. Open the **Actions** tab → **Universal Downloader APK Build**.
3. Wait for `testDebugUnitTest` and `assembleDebug` to succeed.
4. Download the artifact **`Universal-Downloader-v1.0.0-Debug-APK`**.

## Legal & Security Notice
Universal Downloader only downloads legally accessible and authorized direct resources. It does **not** bypass DRM, authentication, paywalls, or platform restrictions.

# Nuclear Android

A native Android music player inspired by the Nuclear desktop project.

## Current implementation

- Native Android UI (Kotlin + Android Views).
- Media3 / ExoPlayer playback.
- Search through iTunes Search API (30-second preview streams).
- Search Internet Archive audio records and resolve MP3 files where available.
- Local favorites stored on device.
- In-memory playback queue.
- GitHub Actions debug APK build.

## Build

Push to `main` or run **Actions → Android Debug APK → Run workflow**.

Download the APK from the completed workflow run under **Artifacts → Nuclear-debug**.

## Important source limitations

This initial Android implementation does not embed yt-dlp, FFmpeg, libmpv, or proprietary streaming credentials. iTunes results are previews, not full tracks. Internet Archive playback depends on each record's public audio files and metadata. Provider coverage is not equivalent to the desktop Nuclear application yet.

## Package

- Debug application ID: `app.nuclear.android.debug`
- Minimum Android: 6.0 (API 23)
- Target Android: API 35

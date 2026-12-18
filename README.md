# Nuclear Android

Native Android music player inspired by Nuclear.

## Audio sources

- **Audius** — public catalog search and MP3 streaming. Audius exposes artist-enabled original downloads for tracks marked downloadable.
- **Internet Archive** — searches public audio records and lists available audio files, including MP3, FLAC, OGG, Opus and M4A when present.

iTunes has been removed. No 30-second preview provider is used.

## Playback and downloads

- Search providers in parallel and combine results.
- Choose from the stream or file formats exposed by each track.
- Download directly to the device Music folder with Android Download Manager and completion notifications.
- Audius original downloads appear only when the artist has enabled downloads.
- Internet Archive formats and bitrates depend on the files supplied by each record.

Quality selection cannot create a higher-quality source file. The app only offers actual formats/files returned by the provider. Audius streaming is MP3 320 kbps; original download is available only when the track allows it.

## Other features

- Native Android UI and Media3 / ExoPlayer.
- Favorites and playback queue.
- Lyrics lookup through lyrics.ovh.
- GitHub Actions Debug APK build.

## Limitations

This is a native provider integration, not the desktop Nuclear plugin runtime. Catalog availability, API limits, regional access and download permissions are controlled by each provider and track owner. Internet Archive records can include restricted or non-music audio; review the item details and license before reuse. No yt-dlp, FFmpeg or libmpv is included.

## Build

Push to `main` or run **Actions → Android Debug APK → Run workflow**. Download the artifact named **Nuclear-debug** from the completed run.

## Package

- Debug application ID: `app.nuclear.android.debug`
- Minimum Android: 6.0 (API 23)
- Target Android: API 35

# AllRounder Media Player (AllRounderPlayer)

[![Platform](https://img.shields.io/badge/Platform-Android%20(ARM64)-3DDC84.svg)](https://www.android.com/)
[![Min SDK](https://img.shields.io/badge/Android-7.0%2B%20(API%2024%2B)-22C55E.svg)](https://developer.android.com/about/versions/nougat)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0%2B-7F52FF.svg)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4.svg)](https://developer.android.com/jetpack/compose)
[![Media3 ExoPlayer](https://img.shields.io/badge/Engine-Media3%20%2B%20LibVLC-FF6D00.svg)](https://developer.android.com/media/media3)
[![Latest Release](https://img.shields.io/badge/Release-v3.5-6366F1.svg)](https://github.com/yashwantmandal26/AllRounderPlayer/releases/tag/v3.5)
[![Download APK](https://img.shields.io/badge/Download-APK%20v3.5-16A34A.svg)](https://github.com/yashwantmandal26/AllRounderPlayer/releases/download/v3.5/app-release.apk)

**AllRounder Media Player** is a fast, ad-free, all-in-one Android entertainment hub built with **100% Jetpack Compose**, **Media3 ExoPlayer**, and a **LibVLC fallback engine**. It unites three complete experiences inside one fluid app — **MYCinema** (movie/series discovery & streaming), **Video** (pro local video player), and **Music** (online streaming from JioSaavn & YouTube Music + offline library) — complete with in-app GitHub self-updates.

> **Quick Download:** Get the latest signed Android APK directly from the [**Website**](https://yashwantmandal26.github.io/AllRounderPlayer/) or [**GitHub Releases (v3.5)**](https://github.com/yashwantmandal26/AllRounderPlayer/releases/latest).

---

## ✨ What's New in v3.5 (`versionCode 50`)

- **Borderless Cinema Ambient Lighting (3 Modes — `Bright` Default)**: Replaced black letterbox & pillarbox borders with seamless 2D edge-reflected ambient composition across vertical (`9:16`), horizontal (`16:9` / `21:9`), pinch-zoomed-out, phone, and tablet layouts. Tap the Ambient control to cycle **`Bright` → `Dark` → `Off`** cleanly.
- **Circular Double-Tap Seek Ripples (`TouchEffectView`)**: Added expanding circular ripple animations anchored to the exact double-tap coordinates and clipped cleanly to left/right seek zones using the active theme accent and soft white highlight.
- **Landscape Top Controls & Taller Gesture Sliders**: Moved landscape top controls flush near the top edge for wider center viewing room and expanded vertical Brightness & Volume sliders across phones and tablets with the Auto-Brightness toggle positioned alongside the bar.
- **Reliability & Performance Upgrades**: Smoother online music downloading and queue handling, clean expandable sheet motion, boot brightness reset to system, and folder/video thumbnail polish.

---

## 📱 Complete Feature Guide

### 🎬 Video Player & Local Library
- **Dual Playback Engine (Media3 ExoPlayer + LibVLC Fallback)**:
  - Hardware-accelerated Media3 playback for 4K/60fps `MP4`, `MKV`, `WEBM`, `AVI`, etc., with automatic seamless fallback to `LibVLC` for uncommon codecs and audio formats.
  - Intelligent orientation detection (opens `9:16` reels/vertical clips in portrait and widescreen movies in landscape) + fit/zoom/fill aspect modes.
- **Pinch-to-Zoom (`0.5x` – `5.0x`) & Free Panning**:
  - Zoom in or zoom out smoothly around your pinch focal point and drag to inspect any part of the frame with bounded edge clamping.
- **Precision Gestures & Quick Controls**:
  - **Left vertical swipe**: Screen brightness with perceptual curve and one-tap **Auto (`A`)** mode.
  - **Right vertical swipe**: Media volume slider with instant mute/unmute support.
  - **Horizontal swipe**: Frame-accurate seek with cached LRU thumbnail preview (`VideoSeekPreview`).
  - **Double-tap**: Left/right edge skip (customizable step) and center play/pause with instant response and crisp pop animation.
  - **Press & Hold**: Temporary speed boost (e.g., `2.0x`), plus Screen Lock, Auto Picture-in-Picture (`PiP`), Background Audio Play, Night Filter, Sleep Timer, Audio Track selector, and `Play During Calls & Other Media` toggle.
- **Smooth Dithered Ambient Lighting (`VideoAmbientBackdrop`)**:
  - Real-time ambient color extraction extends video colors above and below letterboxed videos using raised-cosine alpha falloff and dithering to prevent gradient banding.
- **Online & Offline Subtitles (`OnlineSubtitleManager`, `VideoSubtitleTools`)**:
  - Search and load online subtitles (including Indonesian support), customize font size/background/position with live preview, and jump along a searchable dialogue timeline.
- **Software MEMC & Movie Haptics**:
  - Optional software motion smoothing (`SoftwareMemcView`) and real-time audio-driven haptic rumble (`VideoHaptics`, `VideoDynamicsProcessor`).
- **Smart Video Explorer (`FolderListScreen`, `FolderDetailScreen`)**:
  - Pinned folders, `Continue Watching` resume carousel, unlimited `Recently Added` strip, Card / 2-Col Grid / 3-Col Grid / List views, multi-select batch Share/Delete, swipe gestures, detailed codec/bitrate metadata copy, and recent search history (last 3 queries).

---

### 🎵 Music Player (Online Streaming + Offline Library)
- **Dual Online Music Platforms (`JioSaavn` & `YouTube Music`)**:
  - **Trending & Discovery**: Country-selectable **Today's Trending** (`Day` / `Week` / `Month`, including India, Global, USA, UK, Indonesia, and more), **New Releases**, and mood/vibe filters (`Trending`, `New Releases`, `Romantic`, `Workout`, etc.) with language filtering. Switching platforms automatically resets active filters back to default Trending.
  - **Smart Search & Collections**: Search **Songs**, **Albums**, **Playlists**, and **Artists** with autocomplete suggestions, 3-item search history, and popularity-sorted results (most-watched/played at top).
  - **Offline Music Download & Tagging**: Download online songs (`OnlineMusicDownloader`) with embedded ID3 metadata (`AudioFileTagWriter`), plus **100-song Online Play History** and **Online Favorites**.
  - **Rich Song Details (`OnlineSongDetails`)**: Fetch full artist credits, avatars, album/movie info, release date, and play counts.
- **Interactive Full-Screen Player & Visual Styles**:
  - Tap the player artwork anytime to cycle through **3D Square Card** → **Interactive DJ Vinyl Disc** → **Circular Pulse Spectrum** (plus adjustable player color themes).
  - **Live DJ Vinyl Scratching (`VinylScratchAudio`)**: Touch, hold, spin forward to speed up, or scratch backward in real time.
  - **Word-Synced Karaoke Lyrics (`LrclibLyricsManager`)**: Automatic LRC synced lyrics shown as a compact top Story pill (tap to expand into full-screen word-highlighted lyrics view).
  - **Song Beat Haptics (`FullMusicHapticDetector`)**: Beat-synchronized vibration feedback alongside a **5-Band Equalizer** (presets + Bass Boost + Virtualizer) and Sleep Timer.
- **Complete Offline Audio Library**:
  - Organize by `Explore`, `Tracks`, `Recent`, `Artists`, `Albums`, `Favorites`, `Playlists` & `Smart Mixes`, with optional filters for device recordings/ringtones and an animated persistent **Floating Mini Player** across tabs.

---

### 🍿 MYCinema (Discovery, Downloads & Torrent Streaming)
- **Curated Cinema Feeds (`MyCinemaRepository`, `TmdbApiClient`)**:
  - **Recently Released**, **Trending Movies**, **Popular in India**, **Top Web Series**, and **Upcoming Movies**, plus local **Watchlist**, **Favorites**, and **Watch History** with region-safe date handling.
  - **Offline Cinema Shelf**: Instantly access downloaded local movies at the top of MYCinema.
- **Torrent Source Discovery & Instant Streaming (`TorrentEngine`, `TorrentScraperClient`)**:
  - Multi-provider torrent search with DNS-over-HTTPS fallback, audio language filters (including Hindi, English, Indonesian, dual-audio), and size/seed prioritization.
  - **4-Frame Screenshot Previews (`TorrentScreenshotSampler`)**: Sample and preview video frames before committing to a full download.
  - **Stream While Downloading**: Sequential piece prioritization (`TorrentStreamDataSource`) lets you start watching in seconds or queue background downloads via `TorrentDownloadService` and `MyCinemaDownloadsModal`.

---

### 🎨 App-Wide Design, Smoothness & Self-Updating
- **3 Adaptive Surface Modes + Color Palettes**: Switch between **OLED Black**, **Dark Grey Comfort**, and **Clean Light (3-tier Luxury White)**, plus custom accent themes.
- **Floating Bottom Navigation Pill (`HomeSwitchNavPill`)**: Drag or tap smoothly across `MYCinema`, `Video`, and `Music` with synchronized parallax transitions and live refresh-rate frame pacing (`DisplayRefreshRateHelper`).
- **Built-In In-App Updater (`UpdateManager`)**: Automatically checks GitHub Releases (`yashwantmandal26/AllRounderPlayer`), displays release notes/version history, and downloads + triggers APK installation right from your phone.

---

## 🛠️ Tech Stack & Architecture

| Layer | Technology |
| :--- | :--- |
| **UI Framework** | Kotlin 2.0+, Jetpack Compose (Material 3, Custom Canvas & GraphicsLayer shaders) |
| **Media Playback** | AndroidX Media3 ExoPlayer, LibVLC fallback (`VlcVideoFallbackController`), MediaSessionService |
| **Audio & Haptics** | Android AudioFX (`Equalizer`, `BassBoost`, `Virtualizer`), real-time FFT/Envelope Haptic Detectors |
| **Networking & Parsing** | OkHttp, Kotlinx Serialization, DNS-over-HTTPS (`DnsOverHttpsClient`), YouTube Innertube, JioSaavn API, TMDB, LRCLIB |
| **Image & Video Frames** | Coil 3 + custom `VideoThumbnailFrame` LRU frame extraction |
| **Streaming / P2P** | Embedded libtorrent streaming (`TorrentEngine` & `TorrentStreamDataSource`) |

---

## 🚀 Build & Run Locally

### Prerequisites
- Android Studio (Meerkat / Ladybug or newer)
- JDK 17 & Android SDK (`compileSdk 37`, `minSdk 24`)
- ARM64 Android device (`arm64-v8a`, Android 7.0+)

### Setup Signing & Build
1. Clone the repository:
   ```bash
   git clone https://github.com/yashwantmandal26/AllRounderPlayer.git
   cd AllRounderPlayer
   ```
2. Copy `keystore.properties.example` to `keystore.properties` and configure your signing credentials.
3. Run unit tests & build APK:
   ```bash
   ./gradlew testDebugUnitTest assembleRelease
   ```
4. Install debug build directly to a connected device:
   ```bash
   ./gradlew installDebug
   ```

---

## 📜 Key Permissions
- `READ_MEDIA_VIDEO`, `READ_MEDIA_AUDIO` / `READ_EXTERNAL_STORAGE` — Local video, music, and cinema discovery
- `INTERNET`, `ACCESS_NETWORK_STATE` — Online music streaming (JioSaavn/YT Music), lyrics, subtitles, TMDB feeds, and GitHub app updates
- `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `FOREGROUND_SERVICE_DATA_SYNC`, `WAKE_LOCK` — Background music, PiP audio, and torrent downloads
- `POST_NOTIFICATIONS` — Playback controls, download progress, and update notifications
- `VIBRATE` — Music beat & movie action haptics
- `REQUEST_INSTALL_PACKAGES` — In-app self-update APK installation

---

## 👨‍💻 Author & License

**Yashwant Mandal** — [@yashwantmandal26](https://github.com/yashwantmandal26)  
Licensed under the [MIT License](LICENSE).

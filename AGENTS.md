# AllRounder Media Player

Read this guide before editing. It applies across the repository. Follow any more specific instructions in the affected directory. Keep this map current when moving a feature, changing state ownership or renaming tests.

## Start with the user's symptom

1. Identify the screen, entry point, action, expected result and actual result. Distinguish a cold launch from returning to an existing session. For a new feature, identify which existing behavior must survive.
2. Run `git status --short`. Inspect existing edits in the affected files and preserve unrelated work. Check the relevant tests and reproduce the issue when feasible. Record what already fails.
3. Use the map below, then trace the event from the UI through callbacks to the state writer and back to every reader. Search the whole module for callers, effects and tests before changing shared code.
4. Make the smallest coherent fix at the source. Keep unrelated refactors, formatting, dependency upgrades and release changes separate. For new features, reuse existing components and give new state a clear owner.
5. Test the reported path and at least one neighboring path that uses the same state. Review the final diff and report what was actually verified.

## Feature map

Production paths below are relative to `app/src/main/java/com/example/ymediaplayer/`. Search by symbol because several screens contain multiple features. Use the current source to resolve discrepancies with older docs.

| User's words or task | Start here | Follow through to |
| --- | --- | --- |
| Startup, permissions, intent, deep link, Back | `MainActivity.kt`, `NavigationKeys.kt` | `YMediaApplication.kt`, `app/src/main/AndroidManifest.xml` from repo root, destination screen |
| Neeche wala pill, bottom tabs, home swipe, tab animation | `ui/FolderListScreen.kt` → `HomeSwitchNavPill`, `mainTabs`, `pagerState` | `currentTab`, `isPillSliding`, `activeProgrammaticNavToken`, `ui/HomeNavigationBackdrop.kt` for background drawing |
| Video library, folders, missing files, selection | `ui/FolderListScreen.kt`, `ui/FolderDetailScreen.kt`, `ui/MediaViewItems.kt` | `data/VideoRepository.kt`, `util/MediaStoreVideoFetcher.kt`, `ui/FileOperationHandler.kt`, `data/FileManager.kt` |
| Video gestures, seek, zoom, rotation, player controls | `ui/VideoPlayerScreen.kt`, `ui/VideoPlayerActivity.kt` | `ui/VideoSeekPreview.kt`, `ui/VideoZoomMath.kt`, `ui/VideoOrientationPolicy.kt` |
| Video buffering, resume, background play, compatibility | `player/VideoPlaybackManager.kt`, `service/VideoPlaybackService.kt` | `player/PlaybackRecoveryPolicy.kt`, `player/VlcVideoFallbackController.kt`, `ui/CompatibilityPlayerActivity.kt` |
| Music home, now playing, mini player, queue | `ui/MusicScreen.kt`, `ui/MusicMiniPlayerPill.kt`, `FloatingMusicMiniPlayer` in `ui/FolderListScreen.kt` | `service/MusicService.kt`, `data/MusicRepository.kt`, `openMusicTrigger` |
| Online songs, stream URLs, downloads | `ui/OnlineMusicComponents.kt`, `data/OnlineMusicRepository.kt` | `data/online/OnlineStreamResolver.kt`, `data/online/OnlineMusicDownloader.kt`, provider clients in `data/online/` |
| Lyrics, subtitles and timing | `player/LrclibLyricsManager.kt` for songs, `ui/VideoSubtitleTools.kt` for video | `player/OnlineSubtitleManager.kt`, `ui/SubtitleTimeline.kt` |
| MYCinema browse, search, details, library | `mycinema/ui/MyCinemaScreen.kt`, `mycinema/ui/MyCinemaDetailModal.kt`, `mycinema/ui/MyCinemaLibraryModal.kt` | `mycinema/data/MyCinemaRepository.kt`, `mycinema/data/TmdbApiClient.kt`, `openCinemaDeepLink` |
| Cinema sources, streaming, download progress | `mycinema/ui/TorrentSourcesBottomSheet.kt`, `mycinema/ui/MyCinemaDownloadsModal.kt` | `mycinema/service/TorrentEngine.kt`, `mycinema/service/TorrentStreamDataSource.kt`, `mycinema/service/TorrentDownloadService.kt` |
| Audio output, sound processing, vibration | `player/AudioOutputController.kt`, `ui/VideoAudioRoute.kt`, `ui/Haptics.kt` | `player/MusicSoundProcessor.kt`, `player/HapticRoute.kt`, `player/HapticTuning.kt`, `ui/HapticsSettingsPanel.kt` |
| Settings, theme, narrow layouts, updates | `ui/SettingsScreen.kt`, `theme/ThemeController.kt`, `ui/AdaptiveLayout.kt` | `theme/AppColors.kt`, `ui/UpdateDialog.kt`, `update/UpdateManager.kt` |

Example searches from the repo root in PowerShell

```powershell
rg -n 'HomeSwitchNavPill|currentTab|openMusicTrigger|openCinemaDeepLink' app/src
rg -n 'LaunchedEffect|DisposableEffect|BackHandler|rememberSaveable' app/src/main/java/com/example/ymediaplayer/ui/FolderListScreen.kt
rg --files app/src/test app/src/androidTest | rg -i 'home|music|video|cinema|torrent'
```

## Prevent cross-feature regressions

- **Home navigation.** Keep the tab order consistent across labels, indices, pager and restore logic. The pill follows continuous pager position except during direct pill drag. Preserve that relationship through interrupted animations. An idle page during drag release must not overwrite the requested destination. Check both the visible indicator and displayed content.
- **Compose.** For each changed effect, check its keys, cancellation, restart and cleanup. Look for early returns that skip work without a later restart. In long-lived gesture handlers check for stale callbacks. Avoid delay-based race fixes and duplicate state mirroring.
- **Playback.** Distinguish hiding a UI from stopping playback. Trace audio focus, queue, session and service ownership before changing lifecycle callbacks. Check both Music and Video when touching shared audio or haptics.
- **Data and performance.** Keep scans, artwork decoding, network and disk work off the main thread. Preserve user files, queues, favorites, resume positions and existing preference defaults. Use disposable fixtures for file operations.
- **Scope.** Keep local signing material, credentials and machine-specific settings out of diffs and logs. Avoid editing generated outputs, APKs and captured frames as source. Do not deploy or publish a build as part of routine verification.

## Choose checks by impact

Add or extend a regression test that fails on the old behavior when feasible. Assert the user-visible outcome. For animation bugs, sample intermediate motion with the Compose test clock as well as the final position. A pill-only test cannot exercise all of the real home screen's effects.

| Changed area | Existing tests to locate by name | Exercise on a device or emulator |
| --- | --- | --- |
| Home, shared navigation, mini player | `UserFixesRegressionTest`, `HomeAndAudioRouteRegressionTest`, `HomeNavigationBackdropTest` | Tap Video → Music → MYCinema → Video, reverse mid-animation, swipe the body, drag the pill halfway and release, open Music from mini player, press Back. Check for jumps and mismatched labels. |
| Music or shared audio | `MusicPlaybackIntegrationTest`, `MusicQueueAndTimerRegressionTest`, `VideoAudioPipelineTest` | Play, minimize, reopen, skip, background and resume. Start video and verify audio ownership. |
| Video controls and lifecycle | `VideoInteractionRegressionTest`, `VideoZoomMathTest`, `VideoOrientationPolicyTest` | Seek, zoom, rotate, background, resume, return to folder and reopen. |
| Cinema and downloads | `CinemaBrowseTest`, `TorrentOwnershipTest`, `TorrentDataSourceStabilityTest` | Open details, go Back, switch tabs during loading, verify download and stream state independently. |
| Library, settings and shared visuals | `LibraryFileOperationsTest`, `PermissionScreenTest`, `HapticsSettingsTest` | Check empty and populated libraries, denied access, narrow width, large text, theme changes and restart. |

## Build and verify

Use the repository Gradle wrapper from the root. Choose the relevant checks for the change. For shared behavior run the full debug unit suite and compile both the app and instrumentation tests.

```powershell
# Example focused JVM test
.\gradlew.bat :app:testDebugUnitTest --tests "*HomeAndAudioRouteRegressionTest"

# Debug build, JVM tests and Android test compilation
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin

# Check available targets before running instrumentation
adb devices

# Focused pill test on a dedicated test device or emulator
.\gradlew.bat :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.example.ymediaplayer.ui.UserFixesRegressionTest#homeSwitchNavPillSlidesSmoothlyBetweenTabsOnNarrowWidth"
```

Connected tests install packages. Debug and release share the application ID. Use an isolated test target and never uninstall a user's app or clear their data to resolve a signing conflict. Check fixtures and side effects before running the entire connected suite.

If no suitable device is available, run the local checks and list the unverified interactions. Android test compilation alone does not execute UI tests. For documentation-only changes, verify referenced files, symbols and commands instead of rebuilding the app.

Finish with `git diff --check`, `git diff --stat` and `git status --short`. Review new files separately. Summarize the change, evidence for the cause, tests run, failures and remaining uncertainty. Only attribute a regression to a specific earlier edit when supported by history or reproduction.

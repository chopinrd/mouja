# Mouja · موجة

**ما يفوتك والو**: *you won't miss a thing.*

Mouja is an Android TV app for Moroccan radio. You can:
- catch up on shows you missed (replays),
- listen to live radio,
- watch the stations' YouTube channels, live or past videos.

Everything is built for the TV remote.

It is a private, sideloaded app. It is not on the Play Store.

## What's inside

| Tab | What you get |
|---|---|
| **Accueil** | Resume what you were listening to, the latest episodes, all shows, and live radios |
| **Direct** | About 50 Moroccan live radio stations, grouped by category |
| **Vidéo** | Radio YouTube channels: live streams, new videos, and past lives to rewatch, played inside the app |
| **Replays** | Every show of Radio 2M, Medi1 Radio and Hit Radio, with all their episodes |
| **Favoris** | Your favourite radios and shows (long-press a radio, or "Favoris" on a show) |

Other features:
- **Search** across radios, shows and cities.
- **Background playback.** Audio keeps playing when you leave the app, and the remote's play/pause keys work.
- **Resume.** The app remembers where you stopped in each episode.
- **Video player** with a time bar: left/right moves 10 s, holding speeds up, and ⏪ ⏩ move 30 s.

### Sources
| Kind | Sources |
|---|---|
| Replays | Radio 2M (`bo.radio2m.ma` API), Medi1 Radio, Hit Radio |
| Live radio | [Radio Browser](https://www.radio-browser.info/) catalogue, filtered to Morocco |
| Videos | Official YouTube channels (RSS feeds and live pages), played with YouTube's embedded player |

All audio, video, logos and covers belong to their stations. Mouja only links to what they publish.

## Design

- **Theme "Royal":** deep green `#04140E` with gold `#D4AF37` / `#F3D47E`.
- **Fonts:** Outfit and Reem Kufi.
- **Layout:** "Ciné" style, with a big hero area and rows of posters.
- **Background "Zellige lumière":** a faint zellige star pattern with a soft golden light gliding over it.
- **Covers:** glowing gold edges, with gentle animation.

A browser mock-up of the app lives in `design/preview/`. To see it:

```powershell
powershell -ExecutionPolicy Bypass -File design\serve.ps1
```

Then open http://localhost:8765/preview/index.html.

## Tech

- **Language and UI:** Kotlin, Jetpack Compose for TV (`androidx.tv.material3`).
- **Audio:** Media3 ExoPlayer and `MediaSessionService`.
- **Network and data:** OkHttp and kotlinx.serialization.
- **Images:** Coil, with SVG support.
- **Storage:** DataStore, for favourites and resume points.
- **YouTube:** official embed player in a WebView, shown full screen.
- **Speed and memory:** tuned for low-end TVs (about 2 GB RAM).
  - All ambient animations share one ~20 fps clock that pauses while you use the remote.
  - The background is cached on the GPU.
  - Release builds are shrunk with R8.

## Build

You need **JDK 17** and the **Android SDK** (platform 35). Android Studio provides both.

```powershell
.\gradlew.bat assembleRelease
```

The release build is signed with the debug key, so it installs without extra setup.

The build output goes to `%LOCALAPPDATA%\MoujaBuild\` instead of `app\build\`, because OneDrive locks files inside synced folders. The setting is in `build.gradle.kts`.

Run the tests with:

```powershell
.\gradlew.bat testDebugUnitTest
```

## Install on the TV

1. On the TV, turn on **Developer options**: Settings → System → About, then click "Build" 7 times.
2. Turn on **USB debugging / network debugging**, and note the TV's IP address.
3. From the PC, run these (replace `TV_IP` with the TV's IP address):

```powershell
adb connect TV_IP:5555
adb install -r "$env:LOCALAPPDATA\MoujaBuild\app\outputs\apk\release\app-release.apk"
adb shell cmd package compile -m speed -f app.radioreplay
```

The last line compiles the app ahead of time, which makes it start and scroll faster on the TV.

## Project layout

```
app/src/main/java/app/radioreplay/
  MainActivity.kt        app entry, navigation
  VideoActivity.kt       full-screen YouTube player with time bar
  data/                  station sources (Radio 2M, Medi1, Hit Radio), live catalogue, YouTube channels
  playback/              background audio service
  ui/                    screens, theme, animations, row navigation
app/src/main/assets/logos/   station logos
design/                  browser preview, logo/cover scripts, design assets
```

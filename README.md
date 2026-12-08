> [!WARNING]
> Rn Stube does not work because there is no Youtube Proxies withour captchas or that can stream Youtube videos. If you want to help finding how to make it work, pls write a PR or issue and obviosusly credit will be given and thanks.
# STube

A J2ME client for [S60Tube](https://s60tube.io.vn/) designed for the **Nokia E51** and other 240×320 Symbian S60 handsets. Search for videos and music, stream video using the native RealPlayer (hardware acceleration and direct RTSP/MP4 playback), and enjoy a built-in background-capable audio player.

<p align="center">
  <img src="res/logo160.png" width="128" alt="STube">
</p>

## Features

- **YouTube Search via S60Tube**: Browse results with thumbnails, channel names, duration, and pagination.
- **Flexible Playback Options**:
  - **Music** — Integrated MIDP MP3 audio player from S60Tube.
  - **MP4 Video** — Delegated via `MIDlet.platformRequest()` to RealPlayer without loading video streams into Java heap. The stream URL is checked first, so a video S60Tube is not serving yet is reported in the menu instead of opening a player that closes immediately.
  - **3GP Video** — Native lightweight video format if provided by S60Tube.
  - **Direct RTSP** — Real-Time Streaming Protocol for smooth network playback.
- **Full-Screen Audio Player**: Shows album art / cover, track title, elapsed time, progress bar, and softkey/D-pad controls.
- **Continuous Playlist**: Automatically advances to the next track upon completion, with next/previous track selection, pause, stop, and volume controls.
- **Custom Canvas UI**: Custom rendering tailored for low-spec handsets with splash screen, loading spinners, progress bars, memory-cached thumbnails, and "Now Playing" status bar.
- **Persistent Preferences (RMS)**: Stores server URL, volume, and preferred video format across launches.
- **Modular Architecture**: Clean separation between network, parsing, media, storage, and UI layers.

## Building

### Prerequisites

- **JDK 8** (required for `-source 1.3` / `-target 1.1` and ProGuard).
- CLDC 1.1 and MIDP 2.0 API stubs from MicroEmulator (compile-time only) and ProGuard.

Run the bootstrap script to download toolchain dependencies into `sdk/`:

```sh
./tools/bootstrap.sh
```

Then build:

```sh
./tools/build.sh
# Or with a specific version/artifact name:
./tools/build.sh -Version 1.0.1 -ArtifactName STube-1.0.1
```

Output:

```
dist/STube-1.0.1.jar
dist/STube-1.0.1.jad
```

Classes are compiled for CLDC 1.1 / MIDP 2.0, preverified using `ProGuard -microedition`, and packaged with application resources from `res/`.

## Installation on Nokia E51 (and S60 3rd Edition)

1. Copy both `.jar` and `.jad` files to your phone via USB, Bluetooth, or memory card.
2. Open the `.jad` file using the File Manager. (If the handset rejects the JAD, install directly from the `.jar`).
3. Grant network access permissions when prompted.
4. For video playback, ensure native RealPlayer is present (included standard in S60 firmware).

## Key Controls

| Screen | Left Softkey | Right Softkey | D-Pad |
|---|---|---|---|
| **Home** | Options (Settings, About, Open Link, Exit) | Search | Navigate focus; Center / OK to search |
| **Results** | Options (+ Back) | Open | Up / Down to scroll; loads more at bottom |
| **Video Menu** | Options (+ Back) | Play | Select output format (MP4 / 3GP / RTSP / Audio) |
| **Player** | Options (+ Back) | Play / Pause / Retry | Left / Right: Prev / Next; Up / Down: Volume |

On full-screen screens, the options menu includes **Back** because full-screen Canvas claims softkeys. Pressing Clear (`C` key, keycode `-8`) also acts as Back.

## S60Tube API Integration

The service provides WAP-friendly HTML rather than JSON. All request handling and HTML parsing resides in `stube/net/S60TubeApi.java`:

| Purpose | Endpoint |
|---|---|
| Search | `GET /search?q=<query>` |
| Next Page | Pagination link extracted from `action=next` |
| Video Details | `GET /video/<id>` |
| MP4 Stream | `GET /videoplayback?v=<id>` |
| Audio Details | `GET /audio/<id>` |
| MP3 Stream | `GET /audioplayback?v=<id>` |
| Thumbnail | `http://img.youtube.com/vi/<id>/default.jpg` |
| Large Cover | `http://img.youtube.com/vi/<id>/mqdefault.jpg` |

### Compatibility Notes

- **HTTP Thumbnails**: Thumbnails are fetched over plain HTTP (`http://img.youtube.com/...`) because older Symbian TLS stacks do not support modern cipher suites used by YouTube HTTPS endpoints.
- **Warm-up**: Opening `/video/<id>` prior to stream playback warms up S60Tube's proxy cache.
- **Audio Processing**: Audio streams for freshly requested videos may briefly show as "processing" on S60Tube. The player handles retries automatically.
- **Configurable Server**: Alternative instances or mirrors can be configured in the Settings screen.

## Project Structure

```
src/stube/
  app/StubeMidlet.java       Application lifecycle, navigation, and audio handling
  media/AudioEngine.java     MIDP Player management, volume, state, and end-of-media listener
  model/                     Data models: Video, VideoLinks, AudioState, SearchPage
  net/Http.java              HTTP GET client with redirect following and byte bounds
  net/S60TubeApi.java        S60Tube endpoints and HTML scraping
  net/ThumbnailLoader.java   Asynchronous downloader with LRU cache
  store/                     Settings and recent queries in RMS
  ui/                        Full-screen Canvas UI, custom widgets, and theme
  util/                      Text formatting, HTML unescaping, and image helpers
res/
  icon.png                   Application icon (48×48)
  logo.png / logo160.png     Branding for splash and about screens
tools/
  bootstrap.sh               Downloads pinned SDK and build dependencies
  build.sh                   Compiles, preverifies, and packages JAR/JAD
```

## Credits & Disclaimer

- Content and streaming powered by [S60Tube](https://s60tube.io.vn/).
- Video playback handled by Symbian RealPlayer.
- STube is an independent open-source project and is not affiliated with YouTube, Google, Nokia, or S60Tube.

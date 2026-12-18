<p align="center"><img src="docs/icon.png" width="128" alt="Subveil icon"></p>

<h1 align="center">Subveil</h1>

<p align="center">
External subtitles on top of any HDMI input — standalone, with optional Home Assistant sync.<br>
<a href="README.zh-CN.md">中文说明</a>
</p>

Subveil shows synchronized subtitles over what your Android TV displays, including HDMI inputs such as an Apple TV, game console, or set-top box. A single Android TV app draws a customizable transparent overlay, serves a mobile-friendly web control panel (`http://<tv-ip>:8765`), and can follow a paired Apple TV directly, sync automatically via your phone's microphone, or optionally be driven by Home Assistant.

```
Apple TV (optional direct pairing) ──┐
iPhone Mic Auto-Sync (web panel)  ───┼──> Subveil TV app (:8765 HTTP / :8766 HTTPS) ──> Overlay on TV
Home Assistant (optional)         ───┘          │
                                                └──> OpenSubtitles.com
```

## Features

- **Single unified edition**: One APK (`subveil-x.y.z.apk`, package `io.github.kgymhina.subveil`) works completely standalone from the built-in web page, while remaining 100% compatible with the optional Home Assistant integration.
- **Subtitles over HDMI inputs** and any app on Android TV / Google TV.
- **Adjustable positioning**: Move subtitles vertically (`0%–90%` from bottom, automatically clamped inside the visible display area), offset horizontally, and configure max width with a live 16:9 preview.
- **Customizable appearance**: Choose font family (including uploading your own `.ttf` / `.otf` font), bold, shadow, size, text color & opacity, and background color & opacity (including fully transparent).
- **Real-time microphone auto-sync**: Point your iPhone/phone toward the TV from the web panel; Subveil analyzes dialogue lengths and silence gaps in real time to automatically sync offset (`±60s` / `±5m`) or locate the exact position across the whole movie.
- **Automatic Apple TV sync** (direct LAN pairing via pyatv) or **optional Home Assistant sync** for any HA media player + Assist voice control.
- **OpenSubtitles search & local upload**: Search movies/series automatically or manually, or upload SRT, WebVTT, or ASS/SSA files (UTF-8, UTF-16, GBK).
- **Global on/off switch**, remembered per-file offsets, boot auto-start, and Android broadcast commands.

## Quick start

### 1. Install the TV app and grant overlay permission (once per TV)

Android TV has no settings screen for "display over other apps", so grant it once over ADB after installing:

1. On the TV, enable **Developer options** (Settings → Device preferences → About → press **Build** 7 times), then turn on **USB debugging** / **Network debugging**.
2. Connect from your computer, install `subveil-x.y.z.apk`, grant the permission, and start the service:

   ```sh
   adb connect <tv-ip>:5555        # accept the prompt on the TV the first time
   adb install -r subveil-0.6.0.apk
   adb shell appops set io.github.kgymhina.subveil SYSTEM_ALERT_WINDOW allow
   adb shell am start-foreground-service -n io.github.kgymhina.subveil/.OverlayService
   ```

3. Verify the permission (`allow` should appear):

   ```sh
   adb shell appops get io.github.kgymhina.subveil SYSTEM_ALERT_WINDOW
   ```

4. Open `http://<tv-ip>:8765` on your phone or computer (or open the Subveil app once on the TV to scan the QR code) and tap **Test overlay**. A test message appears on the TV for 5 seconds.

The overlay is transparent when no subtitle is showing. The permission survives updates and reboots.

Tested on: Xiaomi TV (HyperOS, Android 14) and Sony BRAVIA (Android 9).

> **Xiaomi TVs:** the system kills an app that owns an overlay when you leave its screen. Subveil works around this by detaching the overlay while its own screen is open and restoring it 3 seconds after you leave. Starting the service directly (the `adb` command above) avoids the issue entirely.

### 2. Configure and watch

1. Under **Settings**, save your free [OpenSubtitles.com API key](https://www.opensubtitles.com/en/consumers) and languages (e.g. `zh-cn,en` — for Chinese use `zh-cn`, `zh-tw`, `ze` bilingual, or `zh-ca`).
2. **Apple TV users**: Under **Apple TV & Home Assistant Sync**, press **Find Apple TVs**, press **Pair**, and enter the PIN shown on the Apple TV. Subveil will automatically search subtitles and follow playback.
3. **Other HDMI sources**: Search for a title or upload an SRT/VTT/ASS file, then either use **Auto-Sync by Microphone** or press **Play** when the video starts.
4. **Customize position & look**: Adjust vertical placement, font, size, text color, background color, and opacity under **Position & Appearance** with live preview on your phone and TV.

### 3. Auto-Sync by Microphone (iPhone / Safari)

1. Load a subtitle file on the TV.
2. Open the **Auto-Sync by Microphone** section in the web panel.
3. Because iOS Safari requires HTTPS for microphone access, tap **Switch to HTTPS for Microphone** to open `https://<tv-ip>:8766` (accept the TV's local self-signed certificate once via **Show Details → visit this website**).
4. Choose **Adjust offset** (when Apple TV / Home Assistant / manual clock is already running) or **Find position (scan entire movie)**, point your iPhone toward the TV during a dialogue scene, and tap **Start Listening**.
5. Watch the live speech/pause dual-track alignment bar lock onto the subtitle cadence (typically 10–25 seconds). When confidence is high, Subveil applies the timing automatically (or tap **Apply** on any candidate).

## Optional: Home Assistant integration

If you already use Home Assistant (2026.3+) to track your media player (or want Home Assistant Assist voice control), you can optionally connect the Subveil integration to the same unified TV app on port `8765`. Leave Apple TV unpaired in the TV app (or uncheck Apple TV auto-sync) so Home Assistant drives playback cleanly.

### Install

- **HACS**: [![Open in HACS](https://my.home-assistant.io/badges/hacs_repository.svg)](https://my.home-assistant.io/redirect/hacs_repository/?owner=Kgym-Hina&repository=Subveil&category=integration) or add `https://github.com/Kgym-Hina/Subveil` as a Custom Repository (**Integration**), download **Subveil**, and restart Home Assistant.
- **Manual**: Copy `custom_components/subveil` into `config/custom_components/` and restart.

### Configure

Go to **Settings → Devices & services → Add integration → Subveil** and enter the TV IP address, port `8765`, media player entity, OpenSubtitles API key, and languages.

### Entities & Actions

- Entities: `switch` Subtitles, `select` Subtitle, `number` Subtitle offset, `button` offset nudges & Search again, `text` Search query, `sensor` Status.
- Actions:
  - `subveil.upload_subtitle`: load a subtitle file by `path` or `content`.
  - `subveil.search`: search OpenSubtitles.
  - `subveil.set_text_size`: set text size in pixels.
  - `subveil.set_style`: customize placement (`vertical_pos_pct`, `horizontal_pos_pct`, `max_width_pct`), font (`font_family`, `font_bold`, `text_shadow`), size (`text_size_px`), and colors/opacity (`text_color`, `text_opacity`, `bg_color`, `bg_opacity`).

### Voice control & TV broadcasts

- **Home Assistant Assist**: Registers `SubveilSubtitlesOn`, `SubveilSubtitlesOff`, `SubveilMatchSubtitles`, `SubveilOffsetLater`, `SubveilOffsetEarlier`, `SubveilOffsetReset` with built-in English & Chinese sentences.
- **Android TV broadcasts** (for Tasker / routines / `adb`):
  ```sh
  adb shell am broadcast -p io.github.kgymhina.subveil -a io.github.kgymhina.subveil.action.SUBTITLES_OFF
  adb shell am broadcast -p io.github.kgymhina.subveil -a io.github.kgymhina.subveil.action.OFFSET_SHIFT --ef seconds -2.5
  ```

## TV app HTTP / HTTPS API

The app listens on HTTP port `8765` and HTTPS port `8766` (local self-signed TLS cert) without authentication; keep it on your local network.

| Method | Path | Body / Description |
|---|---|---|
| GET | `/` | Web control panel |
| GET | `/status` | Current playback, style, HA sync, and HTTPS status JSON |
| GET | `/cues` | Compact cue timings `[start_ms, end_ms, snippet]` for microphone auto-sync |
| POST | `/subtitle?name=file.srt` | Raw subtitle file (SRT / VTT / ASS) |
| POST | `/sync` | `{"position_ms": 132000, "playing": true, "visible": true}` |
| POST | `/offset[?notify=1]` | `{"offset_ms": 1500}` |
| POST | `/enabled` | `{"enabled": true}` |
| POST | `/visible` | `{"visible": false}` |
| GET / POST | `/style` | Position & appearance fields (`text_size_px`, `font_family`, `font_bold`, `text_color`, `text_opacity`, `bg_color`, `bg_opacity`, `text_shadow`, `vertical_pos_pct`, `horizontal_pos_pct`, `max_width_pct`, `preview`, `reset`) |
| POST | `/font?name=font.ttf` | Upload custom `.ttf` / `.otf` font (`POST /font/clear` removes it) |
| POST | `/clear` | Clear loaded subtitles |
| POST | `/test` | Show a 5-second test message on TV |
| GET / POST | `/settings` | `{"api_key": "...", "languages": "zh-cn,en"}` |
| POST | `/search`, `/download` | Search OpenSubtitles and load a result |
| POST | `/clock` | `{"action": "play" \| "pause" \| "toggle" \| "seek" \| "set", ...}` |
| GET / POST | `/atv`, `/atv/scan`, `/atv/pair/begin`, `/atv/pair/finish`, `/atv/reload`, `/atv/forget`, `/atv/options` | Direct Apple TV discovery, pairing, and sync |

## Building from source

```sh
# Needs JDK 17, the Android SDK, and Python 3.11
cd android
./build.sh              # builds build/subveil-0.6.0.apk
./install.sh            # installs on the TV connected via adb
```

Set `SUBVEIL_KEYSTORE`, `SUBVEIL_KEYSTORE_PASS`, and `SUBVEIL_KEY_ALIAS` to sign with your own key.

Integration tests:

```sh
pip install -r requirements_test.txt
pytest
```

## License

[MIT](LICENSE). Subtitles are provided by [OpenSubtitles.com](https://www.opensubtitles.com); Subveil is not affiliated with OpenSubtitles.

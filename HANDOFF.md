# Frame Camera — project handoff

**Status on 2026-12-11, Asia/Dhaka.** The Android controller, host bridge and rooted emulator are installed on this Mac. The installed APK matches the build in this folder. The emulator’s stock Camera app saved real JPEGs from both a selected photo and a selected video frame. The latest change fills a portrait camera frame with the center of landscape media and adds a feed switch inside the floating controls. The UI was then redesigned in a dark, minimal style (main screen, collapsed button and control card). A media library lets several photos and videos be kept, each with its own framing, switched from a thumbnail strip on the main screen and inside the floating card. Turning the feed off hands the back camera back to the emulator's own live virtual scene. The latest round adds: per-item image adjustments (mirror, fit mode, free rotation, brightness, contrast, saturation) in an Edit dialog; library management (rename, star, duplicate, reorder, remove); built-in test patterns; richer video controls in the floating card (frame-step, a live scrubber, playback speed, an A–B segment loop, on top of the existing jump points); a timestamp burn-in and overlay-opacity/snap settings; receiving shared images and videos from other apps; scriptable control over ADB broadcasts for automated testing; and the emulator's front camera now rendering the same injected image as the back camera.

**Project root** `/Users/atikullahwd/Documents/Codex/2026-12-11/ama/outputs/FrameCamera`

## Start here

1. Run [start-emulator.command](./start-emulator.command) on the Mac. Leave its Terminal open while using the camera. It starts or connects to the dedicated AVD, enables ADB root, waits for Android to boot, enables auto-rotation and runs the host bridge.
2. Open **Frame Camera** inside Android. Tap the **+** tile under **Library** to add photos or videos (the picker allows multiple) or a built-in **test pattern**. You can also **share** images or videos into the app from another app. Each item stays in the library with its own framing. Tap any thumbnail to make it live; long-press for a menu (Make live, **Edit & adjust…**, Rename, Star, Duplicate, Move left/right, Remove). The **⚙** button opens **Settings** (timestamp overlay, overlay opacity, snap-to-edge, bridge status, ADB control help). Then tap **Start floating controls**. On a fresh install, grant the requested display-over-other-apps permission.
3. Open the camera in the consuming app — the injected image shows on both the **back and front** cameras (the app mirrors the front preview). Tap the round floating button (green dot = feed live) to expand the control card; drag the button, or the card's header, to move it. The card's own thumbnail strip switches the live camera between library items without leaving the camera app; **+** there opens the main screen to add more. The **Portrait / Landscape** segment sets the camera orientation. Drag inside the pad to pan, pinch or tap +/− to zoom, and tap ↻ to rotate the media. **Reset** centers the media and restores its original scale and angle. Framing, zoom and rotation are remembered per item.
4. The switch in the card header turns the feed off: the back camera reverts to the emulator's own live camera (its virtual scene), so a consuming app sees a genuine moving feed rather than an injected still. The bubble stays available. Turning it back on restores the selected media and framing. A playing clip pauses while disabled and resumes on enable in the same process. **Stop floating controls** in the main activity only removes the overlay. ✕ collapses the card back to the button.
5. For videos the card has frame-step (**«** / **»**), **Play / Pause**, a **scrubber** (drag to seek; it tracks playback live), **Restart**, **Loop on/off**, a **speed** button (0.5–2×), an **A–B** segment loop (**Set A**, **Set B**, clear), and **Jump points** (**Pin spot** saves the current position; tap a time chip to jump and play from it, long-press to remove). The **⇋** button in the transform row mirrors the image. Per-video speed, jump points and framing survive restarts. The consuming app owns its shutter and saves its own captures.
6. **Edit & adjust…** (item long-press menu) opens sliders for mirror, fit mode, rotation, zoom, brightness, contrast and saturation, applied live and saved per item. **Scriptable control** for automated tests: `adb shell am broadcast -n personal.framecamera/.Control -e cmd <name>` where name is next, prev, select (with `--ei index N`), feed_on, feed_off, portrait, landscape, play, pause, restart, reset, stamp_on, stamp_off.

## Implementation map

| File | Responsibility |
| --- | --- |
| [Main.java](./src/personal/framecamera/Main.java) | Entry activity: multi-select picker, received shares, library thumbnail strip, item menu (rename/star/duplicate/reorder/remove), the Edit & adjust dialog, Settings dialog and overlay setup. |
| [Library.java](./src/personal/framecamera/Library.java) | The saved photos and videos and the active item. Copies photos and caches thumbnails under `files/media` and `files/thumbs`, keeps a persistable read grant per video, stores the list, per-item framing and per-video jump points (marks, in ms) as JSON in the `library` preferences, and activates, steps through or removes items. Migrates an older single selection on first run. |
| [Tiles.java](./src/personal/framecamera/Tiles.java) | Builds a square library thumbnail (centre-cropped preview, video badge, live ring) shared by the main strip and the floating card. |
| [Patterns.java](./src/personal/framecamera/Patterns.java) | Draws the built-in test images: colour bars, checkerboard, focus chart, grid + centre, grey ramp. |
| [Control.java](./src/personal/framecamera/Control.java) | Exported broadcast receiver for scriptable control (`personal.framecamera.CONTROL`, extra `cmd`). Runs on the app main thread. |
| [Ui.java](./src/personal/framecamera/Ui.java) | Shared dark, minimal palette and view helpers (rounded shapes, ripples, typography) used across the screens. |
| [Bubble.java](./src/personal/framecamera/Bubble.java) | Foreground service and draggable application overlay. Scrollable card (fixed header) hosting the media-switch strip, orientation, feed switch, frame-step, scrubber, speed, A–B loop, jump points, pan/zoom pad, mirror, rotation and library link. Reads overlay opacity and snap from the `ui` prefs. |
| [Frames.java](./src/personal/framecamera/Frames.java) | Renders the current image or decoded video frame into the 1280×960 host image, applying zoom, pan, free rotation, mirror, fit mode and a brightness/contrast/saturation colour filter, plus an optional timestamp burn-in. Stores the still, transform settings, rendered JPEG and revision. |
| [Clip.java](./src/personal/framecamera/Clip.java) | Decodes video with MediaMetadataRetriever on a delta clock. Supports playback speed, an A–B segment loop, frame stepping, scrub/seek and a `playFrom(ms)` jump; exposes the live position. Stores the clip URI, loop and speed. |
| [bridge.py](./bridge.py) | macOS process. Reads app-private state through ADB, rotates the virtual device and sends frame updates to the emulator over authenticated localhost gRPC. |
| [AndroidManifest.xml](./AndroidManifest.xml) | Package personal.framecamera. Minimum API 28, target API 32, debuggable personal build. Declares overlay and foreground-service permissions. Main also handles SEND / SEND_MULTIPLE image and video shares (singleTop); the exported `.Control` receiver takes CONTROL broadcasts. |
| [build.command](./build.command) | Builds, aligns, signs and verifies the APK using the installed JDK and Android SDK tools. Run this directly. |
| [FrameCamera.apk](./FrameCamera.apk) | Installable controller built from this source. Requires the companion bridge and configured emulator for camera output. |

## Local installation

| Component | Verified location or value |
| --- | --- |
| Android Studio and bundled JDK | `/Applications/Android Studio.app` and `/Applications/Android Studio.app/Contents/jbr/Contents/Home` |
| Android SDK | `/Users/atikullahwd/Library/Android/sdk` |
| Build dependencies | `platforms/android-35`, `build-tools/35.0.0`, `platform-tools`, Android Studio JDK, macOS zsh and /usr/bin/python3 |
| Emulator | Version 37.3.10.0, AVD `Pixel_7_Root`, Android 15 / API 35, AOSP ARM64 image `system-images;android-35;default;arm64-v8a`. Launched with both cameras in environment mode (`-camera-back environment -camera-front environment`), so the injected image shows on front and back. |
| AVD files | `/Users/atikullahwd/.android/avd/Pixel_7_Root.avd`, its `environment.ini`, and `config.ini` (`hw.camera.back=emulated`, `hw.camera.front=environment`; a `config.ini.bak` backup was kept) |
| ADB and camera control | Device `emulator-5564`, console port 5564, token-authenticated localhost gRPC port 8556 |
| Host cache | `/Users/atikullahwd/Library/Caches/FrameCamera` holds two alternating frame JPEGs and the bridge lock |
| Signing key | `/Users/atikullahwd/.android/framecamera-debug.keystore`. Retain it for compatible in-place updates. |
| Device state | App-private `files/source.jpg` (the active still), `files/frame.jpg`, `files/revision`, the `files/media` and `files/thumbs` library folders, plus preferences named `frame` (framing, adjustments, stamp), `clip` (uri, loop, speed), `library` (items, per-item framing/adjust/marks/label/star, current) and `ui` (overlay alpha, snap) |
| Test workspace | `/Users/atikullahwd/Documents/Codex/2026-12-11/ama/work` contains test media, captured JPEGs, local test scripts and build logs |

## Build, install and check

Run from a Mac terminal. The first terminal running the launcher can stay open while rebuilding in a second one.

```sh
cd "/Users/atikullahwd/Documents/Codex/2026-12-11/ama/outputs/FrameCamera"
./build.command
adb="$HOME/Library/Android/sdk/platform-tools/adb"
"$adb" -s emulator-5564 install -r FrameCamera.apk
"$adb" -s emulator-5564 shell am start -n personal.framecamera/.Main
"$adb" -s emulator-5564 shell id -u
"$adb" -s emulator-5564 shell run-as personal.framecamera cat files/revision
```

The root check returned `0`. The saved APK and installed base APK both had SHA-256 `5591fde54f6cfcb0efccf17c95706571fdad6c1ae3166b032c59d3c3c238488a` at handoff (this build adds the launcher icon). An in-place APK update restarts the Android process. Reopen Frame Camera and show the bubble again. Changes to bridge.py require restarting the running bridge process as well.

The launcher icon lives in `res/mipmap-*/ic_launcher.png` (5 densities, 48–192 px) with a 512 px master at `ic_launcher-512.png`; the manifest references it as `@mipmap/ic_launcher` (and `roundIcon`). The PNGs were drawn by a Java/AWT generator (viewfinder brackets + lens in the app green `#3DDC97` on a dark tile). `build.command` now runs `aapt2 compile --dir res` and passes the compiled zip to `aapt2 link`; to change the artwork, re-run the generator or replace the PNGs and rebuild.

## Camera pipeline and framing contract

The picker supplies a still or a video URI → Frames renders a JPEG → the Android app publishes a revision → the Mac bridge loads the JPEG into the emulator environment → the consuming Android app receives back-camera frames. Each JPEG is replaced atomically before its revision is published. The current revision format is `P|L on|off <monotonic number>`, for example `P on 123456`. The bridge also reads older revisions. The app-private files are readable by the bridge using `run-as` with this debuggable APK.

The host image is always 1280 × 960. On this Pixel 7 profile, the portrait camera samples the left 720 × 960 region of that host image. Frames composes within that region for portrait and uses the full canvas for landscape. At default zoom, landscape media in a portrait camera uses the larger of the horizontal and vertical scale factors, centered on the source. Other combinations fit the source within the output. Pan, zoom and rotation apply to both photos and video frames. Preserve this calibration when changing the renderer, and remeasure it when changing the AVD or emulator version.

The bridge takes its token from the emulator discovery file at runtime. It invokes VirtualSceneService/reloadEnvironment, with `scene.mode = imagefile:<path>` to show a frame and `scene.mode = default` when the feed is off, which restores the emulator's built-in virtual scene (the Toren1BD room under emulator/resources) as a live camera. The orientation control rotates the virtual handset so that the stock Camera app also changes saved JPEG dimensions.

## Verification record

| Check | Observed result |
| --- | --- |
| Root and install integrity | Android 15 booted, ADB shell UID was 0, installed APK hash matched the project artifact. |
| Portrait / landscape | Stock Camera saved 960 × 1280 and 1280 × 960 JPEGs respectively, both with EXIF orientation 1. |
| Wide still in portrait | Centered content filled the portrait capture. A horizontal drag changed the captured region. See work/center-on.jpg and work/center-panned.jpg. |
| Disable and enable from bubble | Earlier build: disabling switched the saved capture to the emulator default; after enabling, decoded pixels matched the pre-disable panned capture exactly (work/center-off.jpg, work/center-restored.jpg). Current build: disabling restores the emulator's live virtual scene (the Toren1BD room) in the Camera preview, and enabling brings the selected media and framing back. |
| Multiple media and switching | Three test files (Frame-Test.jpg, Wide-Test.jpg, Loop-Test.mp4) were added in one multi-select. Each became a library tile with its own thumbnail. Tapping tiles in the floating card switched the back-camera output between a photo and the clip; the revision and the stored `current` id changed with each switch, the clip's frames advanced over time when it was live, and switching to a photo correctly hid the playback controls. |
| Video jump points | On the test clip, **Pin spot** saved points at the live positions (stored sorted as `marks` in `library.xml`, e.g. 124/1662/2393/2781 ms). Each showed as a time chip. With playback paused the frame held static; tapping a chip resumed playback from that point (frames advanced again). Long-pressing a chip removed its mark from the saved list. |
| Image adjustments | In Edit & adjust, dragging Saturation to 0 and Brightness up turned the live feed grayscale and brighter; the per-item values persisted (`sat≈0.01`, `bright≈0.38` in `library.xml`) and the published `frame.jpg` showed the change. |
| Timestamp overlay | Enabling it in Settings burned `HH:mm:ss.SSS  #<counter>` into the bottom-left of the published frame. |
| Video controls | On the test clip the live scrubber tracked playback (0.8s → 2.5s while playing); the speed button cycled and persisted (`speed` 1.0→1.5→2.0 in `clip.xml`); **Set A** / **Set B** set a segment (A 2.0s / B 2.4s) that playback looped within; frame-step **»** paused and held a single frame. |
| Scriptable control | ADB broadcasts changed state as expected: next/prev and select changed the `current` id; portrait/landscape changed the revision orientation (and rotated the virtual handset); feed_off/feed_on toggled the on/off revision. |
| Library management | The long-press item menu, rename, star, duplicate, move and the Add → Test pattern flow were exercised; patterns were generated and made live. |
| Receive share | The SEND / SEND_MULTIPLE filters resolve to Main and the shared intent reached `onNewIntent`; import reuses the verified picker path. (A real share includes the read grant; `adb am` cannot grant a MediaStore URI, so an end-to-end add was not driven here.) |
| Front + back camera | After relaunching the emulator with `-camera-front environment`, the stock Camera app showed the injected colour-grid image on the back camera and, after switching, on the front camera as well (front preview mirrored by the app). |
| Wide video in portrait | A frame of the landscape test clip filled a 960 × 1280 capture. Top, middle and bottom samples showed the video color. Evidence in work/crop-video.jpg. |
| Playback controls | A red/blue test clip repeatedly alternated in the Camera preview with loop on. Pause held a frame. Restart with loop off played through and held the final blue frame. |
| Runtime at handoff | Emulator connected, bridge running (restarted after the bridge.py change), feed enabled, portrait selected. The library holds four test items (one video, three photos) left over from testing; the video is the active item with loop on. These are live settings and may change. |

## Limits and troubleshooting

- Validation covers the stock AOSP Camera app and the emulator back camera. Other apps can enforce their own orientation, crop or overlay restrictions. Capturing a video-source frame as a JPEG was tested. Recording a full video file inside a third-party camera app has not been verified.
- Both the front and back emulator cameras now render the injected image: the launcher starts the emulator with `-camera-front environment` (and `config.ini` sets `hw.camera.front=environment`). Both cameras read the same virtual scene, so they always show the same image; different images on front and back at the same time is not possible through this mechanism. The stock Camera app mirrors the front preview, which is its own behaviour. Front-camera framing is not separately calibrated — the 720×960 portrait region above is measured for the back camera.
- Deferred, by design, as larger host-pipeline changes that risk the verified camera path: audio injection for videos, multi-emulator auto-detect, and higher video FPS. These need a decision before building.
- Shared videos may arrive with a non-persistable read grant, so a shared video can stop working after the app process restarts (its source URI is no longer readable); re-share or re-pick it. Shared and picked photos are copied into `files/media`, so they are unaffected. Videos chosen through the document picker keep a persistable grant and do survive restarts.
- Video supplies sampled image frames. There is no source-audio routing or guaranteed playback frame rate. Playback position is in memory. Loop preference and source URI survive process restarts.
- If the bubble responds but the camera stays frozen, check the bridge Terminal, the revision command above and the emulator log at `$TMPDIR/framecamera-emulator.log`. The launcher expects the named AVD and ports above. If started separately through Studio without authenticated gRPC, close that emulator and reopen it with the project launcher.
- On this AVD, environment.ini existed before emulator startup. If recreating the AVD, create that file before launching, with `version = 1` and `scene.mode = imagefile:/absolute/path/to/default.jpg` pointing to the SDK's emulator/resources/default.jpg. The emulator can update the entry as frames change. The launcher assumes the AVD and SDK packages already exist.
- If framing looks unexpected, expand the bubble, check orientation and tap Reset. For regression tests, compare the JPEG saved by the consuming app with the expected crop. A controller thumbnail alone does not verify camera output.

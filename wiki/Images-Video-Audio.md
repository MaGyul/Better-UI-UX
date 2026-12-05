**English** · [한국어](Images-Video-Audio-ko)

# Images, Video and Audio

![A video with controls and an image](images/Images-Video-Audio-player.png)

Documents can show your own pictures with `<image>`, play video with `<video>` and sound with `<audio>`. The files come from the config folder,
from a [UI pack](UI-Packs), or from an `https://` address. This page covers formats, limits and behaviour; the tags' attributes are listed in
[Built-in Tags](Built-in-Tags#media-and-3d).

## Images

```xml
<image src="file:demo.png"/>                        <!-- no size given: the image's own size -->
<image src="file:spin.gif" width="24" height="24"/>  <!-- GIFs animate by themselves -->
<image src="assets/img/logo.png"/>                  <!-- a file in the same UI pack -->
<image src="https://cdn.example.com/banner.png#sha256=5776cd87…"/>
```

Where `src` can point:

| `src` | File |
|---|---|
| `file:<name>` | `config/better-uiux/images/<name>`, or a built-in image of that name |
| relative or `/` path | A file in the document's pack ([UI Packs → Paths inside a pack](UI-Packs#paths-inside-a-pack)) |
| `https://…` | Downloaded ([below](#loading-from-https)) |
| `namespace:path`, `sprite:…` | A game texture or GUI sprite, not an external image ([Built-in Tags](Built-in-Tags#display)) |

The same addresses work in UICSS `url(...)` (`background-image`, …).

- `file:` names may use letters, digits, `_`, `-`, `.`, spaces and `/` (subfolders), up to 160 characters. Paths that leave the folder (`..`) are refused.
- Formats: **png, jpg, bmp, gif** (animated GIFs included). WebP and APNG are not supported.
- Limits: 8 MB per file, 4096 px per side, 256 GIF frames, 16 million pixels in total (width × height × frames). An image over a limit
  is not drawn, and the log says why.
- Images are decoded in the background. While loading, the space is empty; once ready, the document is laid out again at the image's size.
- Up to 32 images (32 million pixel-frames) stay loaded; at the end of a frame the least recently used are closed first, but never one drawn in that frame,
  so a screen that shows more keeps them all while it is open. Editing a file (a new modification time) reloads it within a couple of seconds.

Demo: `/uiux open images`.

### Player faces (`head:`)

Use `head:self` (yourself) or `head:<name>` (another player) as an image address, e.g. `<icon src="head:self" size="18"/>`.
It draws that player's face with the hat layer (`head:self:nohat` leaves it out). It is drawn the same way as the head in chat (/fetchprofile),
so `opacity` and the alpha of `tint` apply. An item `player_head` cannot be drawn translucent. The skin is fetched by the game in the background;
until then the default skin shows. Names must be Minecraft names (letters, digits, `_`, up to 16).

## <video> and <audio>

```xml
<video src="file:demo.mp4"/>                       <!-- own size; plays automatically, looped and muted -->
<video src="file:intro.webm" width="160" height="90" muted="false" loop="false" controls="" poster="file:intro.png"/>
<audio src="file:bgm.ogg" autoplay="" loop="" volume="0.5"/>   <!-- no controls: invisible, takes no space -->
<audio src="file:click.mp3" controls=""/>          <!-- a 160-wide control bar -->
```

`src` and `poster` work as for images: `file:<name>` (also in `config/better-uiux/images/`), a path relative to the document in its pack, or `https://`.
The attributes (`autoplay`, `loop`, `muted`, `volume`, `controls`, `poster`, `category`, `playbackrate`, `preservespitch`) are listed in [Built-in Tags](Built-in-Tags#media-and-3d).

### Formats

| Kind | Extensions | Without FFmpeg (pure Java) |
|---|---|---|
| Video | `mp4` `m4v` `mov` | H.264 video with AAC sound |
| Video | `webm` `mkv` `avi` | No — needs FFmpeg |
| Audio | `ogg` `oga` `opus` | Vorbis and Opus |
| Audio | `mp3` `m4a` `wav` `flac` | Yes |
| Audio | `aac` (ADTS) | No — needs FFmpeg |

With FFmpeg almost everything plays: H.264, HEVC, VP8, VP9, AV1, MPEG-4, Theora video and AAC, MP3, Opus, Vorbis, FLAC, PCM sound.
How FFmpeg gets there, and what happens without it: [Decoders](#decoders). The file type is decided by the extension.

### Playback

- `<video>` with no attributes plays automatically, looped and muted. `<audio>` follows HTML: nothing happens until you write `autoplay`.
- On/off attributes are on when present with no value or `true` (`autoplay=""`), and off with `false`, `0`, `off` or `no`.
- Loudness is `volume` (0–1) × Minecraft's volume slider for the `category` (default `ui`; also `master`, `music`, `record`, `weather`, `block`,
  `hostile`, `neutral`, `player`, `ambient`, `voice`). Like vanilla music and UI sounds, the `ui` and `music` categories keep playing while the game is paused. In the other categories the game pauses the sound, and the element's video and time pause with it (it still counts as playing, so no `pause` event); it continues where it stopped. Volume and mute changes apply at once, also while the game is paused.
- **Playback speed** is `playbackrate` (default `1`, clamped to 0.25–4). Video follows it, and the sound keeps its pitch (like a video site's speed setting;
  the sound is time-stretched). With `preservespitch="false"` the pitch changes with the speed, like a tape, and the sound is silent outside 0.5–2
  (Minecraft's sound engine range) while the video keeps playing. Changing the speed restarts the sound at the current position, so there can be a short gap.
- **Every element plays on its own**, even with the same file — each has its own position and play state. A video used elsewhere,
  such as `background-image: url(intro.webm)`, is shared per `src`, silent and looped. If it can't be opened (missing file, a format that needs FFmpeg),
  it is tried again every 5 seconds while it is drawn, and at once when FFmpeg becomes ready (https videos back off, see [Loading from https](#loading-from-https)).
  If a video keeps failing to decode (for example the file was replaced by a broken one), it is retried after 2 s, then 4 s, and after 3 failures it shows as failed until the file changes.
- Closing the screen, switching documents (hot reload included) or changing the HUD stops that document's playback at once.
  `<audio>` plays even while invisible. A video that has not been drawn for a second pauses decoding and resumes from the current position when it is drawn again. A whole document that has not been drawn for 1.5 seconds (for example a HUD hidden with F1) has its playback cleaned up; when it is drawn again, its videos and sounds start again from the beginning.
- Video is decoded at the size it is drawn (in steps of 160, 240, 320, 480, 640 and at most 960 px on the longest side; sources up to 4096 px) and kept in sync with the sound; late frames are skipped. When a video is drawn larger it is reopened at once at the bigger size, when smaller after 2 seconds.
  Sound goes through Minecraft's streaming sound system.
- Limits: 4 sounds at the same time, 128 MB per file (https: 64 MB for `<video>`, 32 MB for `<audio>`, by the tag, not the file extension), and a number of `<video>` elements decoding at once across all screens and the HUD: half the CPU cores (3–8), or `[media] maxVideos` ([Configuration](Configuration)). Playing videos get a place first, then the ones drawn largest; the others show their first frame (or the last frame they showed) instead of staying empty. Their sound keeps playing.
  A sound that played to its end frees its place once Minecraft has played its last buffered part (at most about 6 s later, also while the game is paused);
  an element waiting for a place starts its sound by itself.
  Pack files and downloads are unpacked into `config/better-uiux/cache/media/` (up to 512 MB, oldest removed first).
- A `<video poster>` without `width`/`height` is 0×0 until the video's size is known (HTML would use the poster's size), so give it a size.

### Controls

`controls` adds a bar with ▶/❚❚, a speaker button, the time `0:12 / 1:30` (left out when narrow), a seek bar (drag to preview, release to jump)
and, on `<video>`, a fullscreen button.

- The speaker mutes and unmutes. Hovering it opens a volume slider next to it: drag it to set `volume` (raising it above 0 unmutes). Scrolling over the speaker or slider changes the volume by 0.1.
- Fullscreen draws that video over the whole screen (black background, aspect ratio kept) with the bar at the bottom; it is decoded at that size. Esc, the button or `f` return; Esc does not close the screen then. The element gets a `fullscreenchange` event.
- On `<video>` the bar is drawn over the bottom of the picture. While playing it shows only on hover, focus or while dragging. Clicking the picture plays/pauses.
- Keys when focused: Space/Enter/`k` play/pause, ←/→ 5 seconds, ↑/↓ volume, Home/End, `m` mute, `f` fullscreen (video).

### Scripts

Media elements follow HTML's `HTMLMediaElement`: `el.play()`, `el.pause()`, `el.currentTime`, `el.duration`, `el.paused` and the events
`loadedmetadata`, `canplay`, `play`, `pause`, `seeked`, `timeupdate`, `volumechange`, `ratechange`, `ended` and `error`, plus `el.playbackRate` and `el.preservesPitch`. See [Scripting](Scripting).

Demo: `/uiux open video`.

## Loading from https

Big files are better served from a web address than shipped in a pack or a server bundle:

```xml
<image src="https://cdn.example.com/banner.png#sha256=5776cd87…(64 hex digits)"/>
<video src="https://cdn.example.com/intro.mp4#sha256=…"/>
<audio src="https://cdn.example.com/theme.ogg#sha256=…" autoplay="" loop=""/>
```

The `#sha256=` **pin** says exactly which file is expected; anything else that arrives is thrown away. What is allowed is set in `config.toml`:

```toml
[media]
remote = "pinned"   # pinned (default): only pinned addresses | on: unpinned too | off: no downloads
```

The default refuses unpinned addresses so that a screen — including one a server sent — can't make your game contact any site it likes or swap the content later.
The setting applies immediately.

- Only `https`, only port 443, only host names: no IP addresses, `localhost`, `.local`, `.lan` or `.internal`, and no `user@` part. Addresses are at most 512 characters.
- If the name resolves to any private, loopback or link-local address, the download is refused. Redirects are followed by the mod itself (at most 3), checking every hop the same way.
- The response must be an image type for images, and `video/*`, `audio/*` or `application/ogg` for media (the decoder checks the real format).
  Size limits: images 8 MB, video 64 MB, audio 32 MB. Timeout 15 seconds.
- Downloads run in the background and are kept in `config/better-uiux/remote-cache/` (256 MB in total, oldest removed first). Pinned files are re-checked every
  time they are read; unpinned ones (`remote = "on"`) are fetched again after 24 hours.
- A failed download is not repeated at once. While it stays on screen, a failed https image is fetched again after 30 seconds (or as soon as `[media] remote` changes).
  A failed https video used as an image or background (`<image src="….mp4">`, `background-image: url(….webm)`) is tried again after 30 seconds, then 1, 2, 4 …
  minutes, up to every 10 minutes. `<video>` elements are not affected.

For servers sending screens that use https media, see [Server Sync](Server-Sync).

## Decoders

`<video>` and `<audio>` use two kinds of decoder:

1. **FFmpeg** (bytedeco build) plays almost every format. It is a native library — different for every OS and about 20–30 MB —
   so it is **not in the mod jar**: it is downloaded on first launch.
2. **Pure-Java decoders**, inside the mod jar, take over whenever FFmpeg is missing (still downloading, offline, turned off, unsupported OS).
   They play mp4/m4v/mov (H.264 + AAC), m4a, mp3, wav, ogg/oga/opus (Vorbis, Opus) and flac. webm, mkv, avi and ADTS aac need FFmpeg.

### Download and updates

```toml
[media]
ffmpeg = "auto"   # auto (default): download in the background at game start | off: never download, pure Java only
```

Changing this setting takes effect after a restart.

- **Source**: Maven Central (`https://repo1.maven.org`) only. Version, addresses, sizes and SHA-256 hashes are fixed inside the mod and cannot be changed
  by any remote list. A file with the wrong hash or size is discarded; redirects are not followed.
- **Location**: `config/better-uiux/natives/ffmpeg-<version>-<platform>/` plus `installed.properties`. Only the native libraries are unpacked, no executables.
  Nothing is written to `~/.javacpp` or system folders.
- **Platforms**: `windows-x86_64`, `linux-x86_64`, `linux-arm64`, `macosx-x86_64`, `macosx-arm64`. Anything else uses the pure-Java decoders.
- **Updates**: when a mod update pins a new FFmpeg version, it is downloaded on the next launch and old `ffmpeg-*` folders are deleted
  (on Windows, DLLs in use are deleted on the launch after that).
- **While downloading, or if it fails**: playback uses the pure-Java decoders. A file only FFmpeg can play shows its `poster` (if any) and
  is opened again once FFmpeg is ready.
- **Offline or stalled**: retries after 1 minute, then 2, … up to every 30 minutes. A download that receives no data for 30 seconds counts as failed. A version downloaded earlier keeps working offline.
- **Won't load on this system**: it is not retried during that session, and the log has a line ending in `- using the pure-Java decoders`.
- **Removing**: delete `config/better-uiux/natives/` with the game closed to download it again on the next launch (unless `ffmpeg = "off"`).

### Security

- FFmpeg only opens local files (`protocol_whitelist=file`: no network or other protocols). https files are first downloaded and checked by the mod
  (pin, size, type), written to the cache, and then opened.
- Only these containers are accepted: `mov, mp4, m4a, matroska, webm, avi, ogg, mp3, wav, flac, aac` — so, for example, an image renamed to `.mp4` is refused.
  Two decoding threads per video, plus size and length limits.
- The JDK may print a "restricted method" warning about `System.load`; it is only a warning. A future JDK may need the launch argument
  `--enable-native-access=ALL-UNNAMED`.

### License notices

Better UI/UX is licensed under the Apache License 2.0. Video and audio decoding uses these libraries:

| Library | Version | License | How it is distributed |
|---|---|---|---|
| FFmpeg (bytedeco `ffmpeg` natives, LGPL build — not `-gpl`) | 8.1.2-1.5.14 | LGPL 2.1 or later | Not in the mod jar. Downloaded unmodified from Maven Central at run time |
| bytedeco JavaCPP / JavaCV / FFmpeg Java bindings | 1.5.14 | Apache 2.0, or GPLv2 with Classpath Exception | In the mod jar |
| JCodec | 0.2.5 | BSD 2-Clause (FreeBSD) | In the mod jar |
| JOrbis / JOgg (`org.jcraft:jorbis`) | 0.0.17 | LGPL 2 or later | In the mod jar |
| jFLAC (`org.jflac:jflac-codec`) | 1.5.2 | LGPL 2.1 | In the mod jar |
| Concentus (`io.github.jaredmdobson:concentus`) | 1.0.2 | BSD 3-Clause | In the mod jar |
| JAAD fork (`com.tianscar.javasound:jaad`) | 0.9.4 | Apache 2.0 | In the mod jar, relocated to `dev.magyul.betteruiux.shaded.jaad` (`shaded-jaad`) |

About the LGPL libraries (FFmpeg, JOrbis, jFLAC):

- The FFmpeg natives are the unmodified bytedeco release, downloaded as separate files and loaded dynamically. To use a different build, replace the
  libraries of the same name in `config/better-uiux/natives/ffmpeg-<version>-<platform>/` and update `files` in `installed.properties`
  (name=size in bytes) to match the new files — if they don't match, the original files are downloaded again.
  Source: <https://ffmpeg.org>; build scripts: <https://github.com/bytedeco/javacpp-presets/tree/master/ffmpeg>.
- JOrbis and jFLAC are unmodified original classes. The Fabric build nests the original jars as they are (`META-INF/jars`), so they can be swapped.
  The NeoForge build merges the classes into the mod jar: to use another version, replace `com/jcraft/` and `org/jflac/` in the mod jar, or change the
  dependency versions in `neoforge/build.gradle.kts` in this repository and rebuild (the full build source is public).
- The full license texts are available from each project: JOrbis <http://www.jcraft.com/jorbis/>, jFLAC <https://github.com/nguillaumin/jflac>,
  Concentus <https://github.com/jaredmdobson/concentus> (original <https://github.com/lostromb/concentus>), JCodec <https://github.com/jcodec/jcodec>,
  JAAD fork <https://github.com/Tianscar/jaadec>, bytedeco <https://github.com/bytedeco>.

### Demo media

The `better_uiux:api_demo` pack ships two media files for its Video · Audio page:

- **"Aurea Carmina"** by Kevin MacLeod (<https://incompetech.com>), licensed under
  [Creative Commons Attribution 4.0](https://creativecommons.org/licenses/by/4.0/). Unmodified (`Aurea-Carmina.mp3`).
- **`av-sync-test.mp4`** and **`av-sync-test.webm`**, an audio/video sync test made for this mod with FFmpeg (`art/media/make_sync_test.py` in the repository). Every second the
  screen flashes and a beep sounds at the same moment, as the moving square crosses the centre line. Same license as the mod.

**English** · [한국어](Installation-ko)

# Installation

## Download

Download from **[GitHub Releases](https://github.com/MaGyul/Better-UI-UX/releases)**. A release contains:

| File | What it is | Needed? |
|---|---|---|
| `better-uiux-fabric-<version>.jar` or `better-uiux-neoforge-<version>.jar` | The mod | Yes |
| `better-uiux-script-graal-<version>.jar` | The JavaScript runtime (GraalJS, about 37 MB, mod id `better_uiux_script`). Works on both loaders. It has its own version, raised only when the runtime changes, so it can be older than the mod | Only for packs that use scripts ([Scripting](Scripting)) |
| `better-uiux-shader-glsl-<version>.jar` | The pack shader addon (mod id `better_uiux_shader`, about 1 MB, both loaders, **AGPL-3.0**). Install it on servers too if their packs use shaders | Only for packs that use shaders ([Shaders](Shaders)) |
| `better-uiux-<version>.vsix` | The VS Code extension ([VS Code Extension](VS-Code-Extension)) | Only for pack authors |
| `better-uiux-core-<version>.jar`, `better-uiux-api-<version>.jar` | Compile-time jars for mods that use the [Java API](Java-API) | Only for mod developers |

Put the jar(s) in your game's `mods/` folder, like any other mod. Without the script runtime, `<script>` in documents is ignored with a warning;
modpacks that don't need scripts can leave it out. The runtime cannot limit a script's memory use, so only enable scripting for packs you trust.

## Requirements

| Loader | Needs | Optional |
|---|---|---|
| Fabric | Minecraft 26.3, Fabric Loader 0.20.1+, [Fabric API](https://modrinth.com/mod/fabric-api), Java 25 | [Mod Menu](https://modrinth.com/mod/modmenu) — adds a config button in the mod list |
| NeoForge | Minecraft 26.3, NeoForge 26.3.0.101+, Java 25 | — |

The mod must be installed on the client. A server only needs it if it wants to send screens to players ([Server Sync](Server-Sync)).

## Config file

On first launch the mod creates `config/better-uiux/`:

| Path | What it is |
|---|---|
| `config/better-uiux/config.toml` | Settings. Also editable in game: Fabric **Mods → Better UI/UX → config button** (needs Mod Menu), NeoForge **Mods → Better UI/UX → Config**. See [Configuration](Configuration) |
| `config/better-uiux/ui/` | Loose screens (`<id>.uiml`), the simple alternative to packs |
| `config/better-uiux/types/` | Type definitions for script editors, written by the game ([VS Code Extension](VS-Code-Extension)) |
| `config/better-uiux/natives/` | Downloaded FFmpeg libraries (see below) |

UI packs go in a separate folder next to `mods/`: `<game folder>/uiuxpacks/`. See [UI Packs](UI-Packs).

Some features are **off by default** because they are meant for pack authors, not players:

```toml
[editor]
enabled = true      # F8 in-game editor

[scripting]
enabled = true      # run .uijs scripts in local screens

[screens]
enabled = true      # replace vanilla screens with packs
```

Hot reload (`[hotReload] enabled`) is on by default, and while it (or the editor) is on, errors are shown in the [Error Overlay](Error-Overlay).
If you build a modpack for players, turn hot reload off: that also turns the overlay off.

## FFmpeg for video and audio

`<video>` and `<audio>` can play almost any format through FFmpeg. FFmpeg is a native library (about 20–30 MB per OS), so it is **not inside the jar**:
the mod downloads it in the background on first launch.

- It is fetched only from Maven Central, with the version, size and SHA-256 fixed inside the mod. Files that don't match are discarded.
- It is stored in `config/better-uiux/natives/ffmpeg-<version>-<platform>/`. Nothing is written to system folders.
- Supported platforms: Windows x86-64, Linux x86-64 and arm64, macOS x86-64 and arm64.
- Until it is ready — or if you are offline, on another platform, or turned it off — a built-in pure-Java decoder plays
  mp4/m4v/mov (H.264 + AAC), m4a, mp3, wav, ogg/opus and flac. webm, mkv and avi need FFmpeg.

To never download it:

```toml
[media]
ffmpeg = "off"
```

Delete `config/better-uiux/natives/` (with the game closed) to download it again. Details and license notices: [Images, Video and Audio](Images-Video-Audio#decoders).

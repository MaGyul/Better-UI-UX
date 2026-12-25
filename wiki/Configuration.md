**English** · [한국어](Configuration-ko)

# Configuration

![The in-game config screen](images/Configuration-screen.png)

All settings live in `config/better-uiux/config.toml`. The file is created with comments and default values the first time the game starts.
You can edit it with any text editor or change most settings in the game's config screen.

```toml
# config/better-uiux/config.toml
[hotReload]
enabled = true

[scripting]
enabled = true
commands = "say, tellraw"
```

The file uses a small part of TOML: `[section]` headers, one `key = value` per line, and `#` comments.

- Text values go in double quotes. Escapes are not supported, so a value cannot contain `"`. Inside quotes, ` #` is part of the text; after the closing quote, ` #` starts a comment (`message = "See #rules" # note` reads `See #rules`). If other text follows the closing quote, the value is read as before: everything up to ` #`, outer quotes removed. A `\` right before a quote keeps that quote inside the text, so write folder paths with `/` (`"D:/packs/"`) rather than ending them in `\`.
- On/off values: `true`, `on`, `yes`, `1` mean on, and `false`, `off`, `no`, `0` mean off (any case, spaces ignored). Anything else uses the default and logs a warning.
- Word values such as `[media] remote`, `[screens] foreignWidgets` and `[server] policy` ignore case and surrounding spaces (`" Off "` is `off`). An unknown word uses the default and logs a warning.
- Lists inside a text value are comma separated (`"say, tellraw"`), except `[editor] linkedPacks`, which uses `|`.
- A key that is missing uses its default. The generated file does not contain every key: add `[server]`, `[scripting.storage]` and the script limits yourself when you need them.
- Most settings are read from the file each time they are used, so editing the file while the game runs works too (see [Saving](#saving) for when each change applies).

## Opening the config screen

| Loader | Where |
|---|---|
| Fabric | With [Mod Menu](https://modrinth.com/mod/modmenu) installed: **Mods → Better UI/UX → config button**. Mod Menu is optional; without it, edit the file |
| NeoForge | **Mods → Better UI/UX → Config** in NeoForge's mod list |

The screen has the tabs **General**, **Screens & HUD**, **Scripts**, **Media** and **Server**. Hover over a setting to see what it does. **Open config folder** opens `config/better-uiux`.

Not every key is in the screen — the [options](#options) below mark which ones are. The screen itself is a UI pack built into the mod (`better_uiux:config`), so packs in `uiuxpacks/` or packs a server sends cannot replace it.
If it fails to load, a plain vanilla screen says so (`Couldn't open the settings screen`); edit the file directly then.

### Saving

- **Save** writes only the values you changed. Comments and other lines stay as they are, missing keys and sections are added, and unchanged defaults are not written.
- **Cancel** or Esc goes back without saving.
- In text fields, `"`, `\` and line breaks are removed when saving (the file format has no escapes).
- When changes apply:
  - Most settings (hot reload, editor, error screen, scripts, screen replacement): the next time a screen opens.
  - `[displays]`, `[hud] ids`, `[editor] bridge`, `[editor] linkedPacks` and `[editor] types`: when you save in the config screen or run `/uiux packs reload` (the bridge opens or closes, types are written again). Edits to the file alone are picked up on the next restart or reload.
  - `[media] ffmpeg`: after restarting the game. `/uiux types` and `/uiux bridge` work at any time; a bridge opened with `/uiux bridge` stays open on a reload unless `bridge` is `off`.
  - `[server]` settings for hosting: the next time a server starts (singleplayer and LAN included).

### Locking values for modpacks

A JVM argument `-Dbetteruiux.<section>.<key>=<value>` overrides the file. Modpack makers can use it to fix a value regardless of the player's config.
The section and key can be written as in the file or in lower case: `-Dbetteruiux.hotReload.enabled=false` and `-Dbetteruiux.hotreload.enabled=false` both work. If both are set, the one written as in the file wins, and the config screen's lock message names the argument that is set.

```
-Dbetteruiux.hotReload.enabled=false
-Dbetteruiux.editor.enabled=false
-Dbetteruiux.screens.foreignWidgets=vanilla
-Dbetteruiux.scripting.storage.maxBytes=1048576
```

A locked setting is greyed out in the config screen (`Locked by a launch argument (…)`) and is never written when saving.

## Options

The **Screen** column names the config screen tab that has the setting; `—` means file only.

### [hotReload]

| Key | Default | Screen | Meaning |
|---|---|---|---|
| `enabled` | `true` | General | Watch `.uiml`, `.uicss` and `.uijs` files and apply changes to open screens at once ([Quick Start](Quick-Start)). Also turns on the [error screen](Error-Overlay) and the [VS Code](VS-Code-Extension) bridge in `auto` mode. Turn it off when you ship a modpack |

### [editor]

| Key | Default | Screen | Meaning |
|---|---|---|---|
| `enabled` | `false` | General | The in-game editor (F8, `/uiux edit`) ([In-Game Editor](In-Game-Editor)). Turn it off when you ship a modpack |
| `externalEditor` | `"auto"` | — | How "open in external editor" opens files, and what clicking a location in the error screen uses: `auto` (VS Code, then VSCodium, then the system default), `system`, `ingame` (the built-in code editor), or a command such as `"code -g {file}:{line}"` ([External editor](In-Game-Editor#external-editor)) |
| `types` | `"auto"` | — | Write script type definitions and `jsconfig.json` to `config/better-uiux/types/` at startup for VS Code: `auto` (while hot reload or the editor is on), `on`, `off`. `/uiux types` writes them at any time ([VS Code Extension](VS-Code-Extension)) |
| `bridge` | `"auto"` | — | The local bridge the VS Code extension connects to (`127.0.0.1`, token required): `auto` (while hot reload or the editor is on), `on`, `off` |
| `bridgeEval` | `false` | — | Let VS Code run code in the open screen's script ("Evaluate in the game screen's script") |
| `linkedPacks` | `""` | — | Pack folders outside the game that you allowed VS Code to link, separated by `\|`. Written by the game; delete an entry to unlink it. Only used while the bridge is on |

The editor also stores its panel state here (`leftCollapsed`, `rightCollapsed`, `toolbarHidden`); you don't need to set these.

### [errors]

| Key | Default | Screen | Meaning |
|---|---|---|---|
| `overlay` | `"auto"` | General | The [error screen](Error-Overlay): `auto` (while hot reload or the editor is on), `on`, `off` (only a one-line strip at the top) |

### [screens]

| Key | Default | Screen | Meaning |
|---|---|---|---|
| `enabled` | `false` | Screens & HUD | Replace vanilla screens with UI pack screens ([Replacing Vanilla Screens](Replacing-Vanilla-Screens)). If the key is missing (older files), it counts as on when `packs` is not empty |
| `packs` | `""` | Screens & HUD | Packs that replace vanilla screens, comma separated, earlier packs win. Each pack's `manifest.json` `replaces` decides which screens. Empty uses the bundled `better_uiux:vanilla` |
| `foreignWidgets` | `"overlay"` | Screens & HUD | When a replaced screen has no `<mod-widgets>` place for buttons other mods add: `overlay` (draw them where they were), `vanilla` (use the vanilla screen when there are such buttons), `hide`. A pack's manifest can set its own value |
| `reducedMotion` | `false` | Screens & HUD | Reduce motion: UI packs' `@media (prefers-reduced-motion: reduce)` rules apply (Minecraft has no such option). Open screens follow from their next restyle |

### [shaders]

| Key | Default | Tab | What it does |
|---|---|---|---|
| `enabled` | `true` | Screens & HUD | Draw UI packs' GLSL shaders (needs the `shader-glsl` addon). Off: shader layers stay empty, `image-shader` images are drawn plain ([Shaders](Shaders)) |
| `serverShaders` | `true` | Screens & HUD | Draw shaders of packs a server sent. Off: only your own packs' shaders |

### [hud]

| Key | Default | Screen | Meaning |
|---|---|---|---|
| `ids` | `""` | Screens & HUD | Document ids always drawn on the [HUD](HUD), comma separated, for example `"hud_demo"`. The `hud` entries of loaded packs' manifests are added to these |

### [displays]

[Displays](Java-API#displays-in-the-world) are UI documents that mods, [scripts](Script-Modules#uiuxdisplay), or [the server you play on](Server-Sync#displays-in-the-world) place in the world.

| Key | Default | Screen | Meaning |
|---|---|---|---|
| `enabled` | `true` | Screens & HUD | Show displays. Off: they are not drawn and their documents are closed |
| `server` | `true` | Screens & HUD | Show displays placed by servers. Off: only the ones from your own mods and scripts are shown |
| `maxVisible` | `32` | Screens & HUD | How many are shown at once; the nearest ones win. 1–256 |
| `maxTextureMB` | `128` | Screens & HUD | Graphics memory for their textures, nearest first. 1–2048 |
| `maxFps` | `30` | Screens & HUD | Upper limit of redraws per second for one display. Displays that look small are redrawn less often, and at most 8 are redrawn in one frame. 1–240 |
| `maxScripted` | `8` | Screens & HUD | How many display documents run scripts at once. The others are shown without their scripts until a place is free. 0–64 |
| `scale` | `2` | Screens & HUD | Texture points per GUI pixel. Higher is sharper up close, but memory use grows with its square. 1–4 |

### [scripting]

| Key | Default | Screen | Meaning |
|---|---|---|---|
| `enabled` | `false` | Scripts | Run `<script>` in UI documents ([Scripting](Scripting)). Needs the separate script module (better-uiux-script). Only enable it for UIs you trust. Replaced vanilla screens run their scripts regardless |
| `commands` | `""` | Scripts | First words of the Minecraft commands scripts may run, comma separated. Empty rejects all commands |
| `modules` | `"*"` | Scripts | Built-in modules scripts may `require`, comma separated: `*` is all, `uiux:*` a whole namespace, a leading `-` blocks (`"*, -uiux:chat"`). Screens a server opens only get read-only modules regardless ([Script Modules](Script-Modules#permissions)) |
| `defaultHoldMillis` | `250` | — | How long (ms) the default action of a cancelable event waits for the script's answer. 0–5000 |
| `initWaitMillis` | `300` | — | How long (ms) a screen waits for its scripts' `onInit` before its first frame, so elements the script builds don't pop in a moment later. The previous screen stays visible meanwhile. 0–2000; 0 draws at once |
| `maxWorkers` | `4` | — | Workers one document may run at once. `0` forbids workers. 0–64 |
| `maxCallMillis` | `1500` | — | Time limit (ms) for one script call, in documents with an [`<mc-viewer>`](MC-Viewer). 100–30000 |
| `maxStatements` | `5000000` | — | Statement limit for one call, in documents with an `<mc-viewer>`. 10000–100000000 |
| `maxHostCalls` | `200000` | — | How often one call may use the viewer's `mcv` API, in documents with an `<mc-viewer>`. 100–5000000 |

Numbers out of range are clamped to the nearest limit; values that are not numbers fall back to the default.

### [scripting.storage]

Limits for script `storage` and `globalStorage` ([Scripting](Scripting)).

| Key | Default | Screen | Meaning |
|---|---|---|---|
| `maxBytes` | `5242880` | — | Size limit of one pack's `storage` file, in bytes. 4096–268435456 |
| `globalMaxBytes` | `5242880` | — | Size limit of the `globalStorage` file, in bytes. 4096–268435456 |
| `maxEntries` | `10000` | — | Entries per storage. 1–1000000 |
| `debounceMillis` | `1000` | — | Save once nothing changed for this long (ms). 100–60000 |
| `maxWaitMillis` | `5000` | — | Save at the latest this long (ms) after the first change, even while values keep changing. `debounceMillis`–600000 |

### [media]

| Key | Default | Screen | Meaning |
|---|---|---|---|
| `remote` | `"pinned"` | Media | https images and videos: `pinned` (only URLs with a `#sha256=` pin), `on` (unpinned URLs too), `off` ([Images, Video and Audio](Images-Video-Audio)) |
| `ffmpeg` | `"auto"` | Media | FFmpeg for many video and audio formats (webm, mkv, ogg, opus, flac …). `auto` downloads it (about 20–30 MB) from Maven Central on first run into `config/better-uiux/natives`, with a pinned version and sha256 check. `off` uses only the pure-Java decoders. Needs a restart ([Installation](Installation#ffmpeg-for-video-and-audio)) |
| `maxVideos` | `0` | — | How many `<video>` elements decode at once across all screens and the HUD. `0` = half the CPU cores (3–8); 1–16 otherwise. The others show a still frame. Applies on config save or `/uiux packs reload` ([Images, Video and Audio](Images-Video-Audio#playback)) |

### [server]

See [Server Sync](Server-Sync) for how these fit together.

When joining a server (client):

| Key | Default | Screen | Meaning |
|---|---|---|---|
| `allowScripts` | `"ask"` | Server | Scripts in screens a server sends: `"ask"` (ask per server), `true` (always allow), `false` (always deny). `/uiux consent` lists or resets the remembered answers |
| `allowOverride` | `false` | Server | When the server asks for server-first, let its UI file win over a local file with the same id |

When this computer is the server (singleplayer, LAN or dedicated):

| Key | Default | Screen | Meaning |
|---|---|---|---|
| `scripts` | `"off"` | Server | Ask joining players to allow scripts: `"off"`, `"optional"` (players who decline still join), `"required"` (players who decline are disconnected) |
| `scriptsMessage` | `""` | Server | Note shown in the consent dialog (plain text, up to 256 characters) |
| `requireMod` | `false` | Server | Players without Better UI/UX cannot join |
| `requireModMessage` | `""` | Server | Message on the disconnect screen for those players |
| `sharePacks` | `true` | Server | Send `uiuxpacks/` and mod packs to joining players. Packs in `server-ui/` are always sent |
| `policy` | `"server-first"` | Server | Which file the server asks clients to prefer when both have the same id: `"server-first"` or `"local-first"`. The client still needs `allowOverride` for the server to win |

**English** · [한국어](Known-Limitations-ko)

# Known Limitations

Better UI/UX is in early development (0.1.x). This page collects what doesn't work yet or works differently from what you might expect, with a link to the page that has the details.
For fixes to things that should work, see [Troubleshooting](Troubleshooting).

## Platform status

| Area | Status |
|---|---|
| Minecraft | 26.3 only ([Supported versions](Home#supported-versions)) |
| Fabric | The tested platform. Features are checked here first, including automated in-game tests |
| NeoForge | Builds and runs the same code, but has had less hands-on testing. Report anything that behaves differently from Fabric |
| Renderers | The mod draws only through Minecraft's own rendering layer, so the OpenGL and Vulkan renderers should behave the same; this has been checked less than the features themselves |
| IME text input (Korean, Japanese, Chinese …) | Text fields use the same input path as the chat box, but it has been checked less than plain typing. |
| Loader differences | NeoForge has no per-screen tick event, so other mods' tick hooks on a replaced screen are not forwarded there, and a foreign widget's mod id is only known on Fabric ([Buttons added by other mods](Replacing-Vanilla-Screens#buttons-added-by-other-mods)). On Fabric, another mod's HUD layer can be hidden only after that mod registered it, and `uiux:hud`'s `layers()` lists it only once it has been hidden ([Hiding the vanilla HUD](HUD#hiding-the-vanilla-hud)) |
| Distribution | GitHub Releases only for now; Modrinth later. The VS Code extension is not on the Marketplace yet ([Install](VS-Code-Extension#install)) |

## Per feature

### UIML and built-in tags

- `<for-empty>` does not work after a `<list>`, and scripts cannot create `<list>` elements ([Built-in Tags → Not supported yet](Built-in-Tags#not-supported-yet)).
- `<item-slot>` and `<item-grid>` on pack screens, server screens and replaced menu screens show only the player's own inventory, not the open chest. Only `interactive="true"` cells can be clicked (no middle-button pick), and not in creative mode ([Clicking inventory slots](Built-in-Tags#clicking-inventory-slots)).
  On a HUD they only show items, with no tooltip. Items fade with `opacity`, but `<player-model>` ignores it, both ignore `filter`, and there is no hotbar "pop" animation on pickup.
  Other mods (recipe viewers, sorting mods) don't know these slots ([Inventory slots](Built-in-Tags#inventory-slots)).
- `<player-model>` follows only moves and even scaling of its ancestors; while rotated, flipped, skewed or scaled unevenly, or when its box grows larger than the screen, it is not drawn ([player-model](Built-in-Tags#player-model)).
- In an `<item-grid>` event handler, `offsetX`/`offsetY` don't account for CSS transforms, so the cell computed from them is wrong under a transform.
- `use` on a `<hud>` root draws no `blur` layer ([Root attributes](UIML-Reference#root-attributes)).
- XML tools (the XSD, IDEs) reject `class:name` and `style:prop` attributes as undeclared namespace prefixes; the game accepts them, and the lint suggests the dot form. Use `class.name` / `style.prop` ([Attribute bindings](UIML-Reference#attribute-bindings)).
- While you type in a UIML text field, Ctrl+B still turns the narrator on or off when the narrator hotkey option is on (vanilla checks that key before the screen gets it).
- A line break in a `tooltip` needs a real newline (`&#10;`, or `\n` inside a translated string); a typed `\n` in the XML stays as text ([Common attributes](UIML-Reference#common-attributes)).

### UICSS

The full list is in [UICSS Reference → Not supported yet](UICSS-Reference#not-supported-yet). In short:

- No `blur()` filter or `backdrop-filter` (use `<screen use="blur">`), no 3D transforms, blend modes, `clip-path: polygon()/path()`.
- No `@container`, `@layer`, `@scope`, `@font-face`, `@page`; no pseudo-elements besides `::before`/`::after`.
- No document flow layout: `display: inline/inline-block/contents` change nothing (with a warning); only flex and grid lay out ([Positioning and visibility](UICSS-Reference#positioning-and-visibility)).
- `overflow: scroll|auto` change nothing (with a warning) — use `<scroll>`. No logical properties, no `inset` shorthand.
- Some values are accepted but act like another ([Text](UICSS-Reference#text), [Grid](UICSS-Reference#grid)): `min-content`/`max-content` tracks act as `auto`, `word-break: keep-all` acts as `normal`,
  `text-shadow` blur is not drawn, `overflow-wrap` has no effect of its own (long words always break).
- Pack shaders ([Shaders](Shaders)) need the AGPL `shader-glsl` addon, draw backgrounds and images only (no post-processing of what is behind or inside an element),
  are not drawn under CSS `filter`, and heavy shaders draw less on slow computers because every loop has a frame-rate-based cap.

### Replacing vanilla screens

- The creative inventory is never replaced, and `minecraft:inventory` is not used in creative mode ([Screen ids](Replacing-Vanilla-Screens#screen-ids)).
- A mod screen that extends a vanilla screen does not get the vanilla id; name it with `class:` ([Screen ids](Replacing-Vanilla-Screens#screen-ids)).
- Foreign widgets (other mods' buttons) get mouse input only — a focused mod text field gets no keyboard input. Draw-only elements are not collected, and a mod that adds
  a vanilla `Button` with a vanilla translation key is taken for a vanilla widget ([Buttons added by other mods](Replacing-Vanilla-Screens#buttons-added-by-other-mods)).
- Because the replacement draws over the original screen, some things other mods draw may not show ([Turning it on](Replacing-Vanilla-Screens#turning-it-on)).
- Packs a server sends can never replace screens.
- On NeoForge, if another mod pushes a pack screen as a screen layer over an open container, closing that screen with no parent (Esc) closes the container below as well, because the container is closed on the server like Esc does. Better UI/UX itself never pushes layers.
- On replaced container screens, vanilla slots cannot be scaled or rotated: under a CSS scale/rotate the slot is placed at the transformed cell center (approximate, with a warning). Translations are exact ([item-slot / item-grid](Built-in-Tags#on-a-replaced-container-screen)).
- Twin detection for mods that decorate every container screen is a guess (same widget class, same text, nearest position and size). Under `foreignWidgets = "vanilla"`, such a mod still keeps the container screen vanilla ([Buttons added by other mods](Replacing-Vanilla-Screens#buttons-added-by-other-mods)).
- Recipe viewers (JEI, REI, EMI) place their panels by the GUI area, but handlers they register for one vanilla screen class (click areas, areas to avoid) may not apply to a replaced container screen ([Container screens](Replacing-Vanilla-Screens#container-screens)).
- On container screens `vanilla-input` works only together with `vanilla-slots="true"` (decoration mode), and pointer presses over a slot never reach the document ([Container screens](Replacing-Vanilla-Screens#container-screens)).
- Horse and nautilus inventories have `class:` ids, not `container/` ids, and menu screens without slots (the lectern) are never replaced ([Screen ids](Replacing-Vanilla-Screens#screen-ids)).

### HUD

- A HUD takes mouse input only while the player holds the HUD mouse key (Left Alt by default), and never keyboard input: text fields on a HUD can't be typed into ([Using the mouse on a HUD](HUD#using-the-mouse-on-a-hud)).
- The list `[hud] ids` is read once; after editing the file by hand run `/uiux packs reload` ([Turning a HUD on](HUD#turning-a-hud-on)).
- A data source a mod registers late does not appear in documents that are already open (HUDs included) until they are loaded again ([Data sources](HUD#data-sources)).

### Displays in the world

- Displays are visual only: no clicks, no collision, no sound, and nothing on the back ([Displays in the world](Java-API#displays-in-the-world)).
- What a display shows is one frame behind; its position is not.
- A script inside a display can't place other displays, and one document can place at most 64 ([uiux:display](Script-Modules#uiuxdisplay)).
- A display entity that a server gave a UI has no buttons: `server:` actions need a screen the server opened ([Displays in the world](Server-Sync#displays-in-the-world)).
- With "Improved Transparency" off, stained glass and water do not show through the see-through parts of a display. Vanilla `text_display` behaves the same.
- 3D previews that other mods add to GUIs (picture-in-picture renderers) are not drawn on displays, and neither is the `blur` background.

### Images, video and audio

- Images: png, jpg, bmp and gif only — no WebP or APNG. Limits of 8 MB, 4096 px per side and 256 GIF frames ([Images](Images-Video-Audio#images)).
- Without FFmpeg, webm, mkv, avi and ADTS `.aac` don't play. FFmpeg is only available for Windows x86-64, Linux x86-64/arm64 and macOS x86-64/arm64 ([Decoders](Images-Video-Audio#decoders)).
- Video is decoded at most 960 px on its longest side; only a limited number of videos decode at once (half the CPU cores, 3–8, or `[media] maxVideos`; the others show a still frame) and 4 sounds play at once ([Playback](Images-Video-Audio#playback)).
- A `<video poster>` without `width`/`height` is 0×0 until the video's size is known; give it a size.
- Scripts can set `src`/`poster` of `<video>`/`<audio>` only to paths in the document's pack, `file:` names (not on screens opened by a server) and game textures/sprites; network addresses throw `SecurityError`. `buffered`, `textTracks`, `load()` and `new Audio()` are not available ([Scripting → Video and audio](Scripting#video-and-audio)).
- The size limit of an `https://` download follows the file extension, not the tag: `<audio src="https://….webm">` gets the video limit.

### Scripting

- The JavaScript runtime cannot limit a script's memory use; enable scripting only for packs you trust ([Limits and security](Scripting#limits-and-security)).
- Scripts can't write network addresses into `src`, and file and pack addresses only into `<image>`, `<video>` and `<audio>` (`file:` not on screens a server opened). They can't create `<script>`, `<include>`, `<link>` or directives, and can't use `eval`/`new Function` ([Limits and security](Scripting#limits-and-security)).
- Workers have no `document`, storage or built-in modules ([Modules and workers](Scripting#modules-and-workers)).
- There is no change event on `document.data`; listen to the input's `change` event ([document.data](Scripting#documentdata)).
- In multiplayer `worldStorage` follows the server address you typed: the same server under another address (or after it moves) starts with empty storage.
  A server's dimensions and worlds share one storage ([Storage](Scripting#storage)).

### In-game editor

- The code editor has no syntax checks for `.uijs`/`.uicss`, no completion and no autosave ([Code editor](In-Game-Editor#code-editor)).
- Elements inside an `<include>` or `<use>` expansion can't be selected on their own; clicking selects the nearest element that is in the file ([Good to know](In-Game-Editor#good-to-know)).
- Zip and jar packs open, but saving is refused. Files inside them can't be opened in an external editor ([External editor](In-Game-Editor#external-editor)).
- While the editor is open on a replaced container screen the slots are hidden, so you can't check item placement there until you leave the editor. Screens a server opened, the config screen and the consent prompt can't be edited (F8 says so).

### MC Viewer

- The virtual world is not saved and not synced to a server ([MC Viewer](MC-Viewer)).
- Structure files: entities in the structure are ignored, and rotation/mirroring is not supported ([Structure files](MC-Viewer#structure-files)). Biomes are not blended ([Biome tint](MC-Viewer#biome-tint)).
- Vanilla mob goals and pathfinding are not used; every entity shares the same simple walk-and-wander behaviour ([Paths and AI](MC-Viewer#paths-and-ai)).
- Sounds are not positional. Pointer events have no touch, pen, multiple pointers or pointer capture ([Pointer events](MC-Viewer#pointer-events)).
- The world only ticks while its viewer is on screen ([Good to know](MC-Viewer#good-to-know)).

### Server sync

- Publishing only adds or overwrites files; files removed from a pack stay on the server ([Known limits](Server-Sync#known-limits)).
- The server reads `server-ui/` and `[server]` settings at start-up only. Only publishing from the editor updates the bundle live.
- Publishing a flat screen that refers to other packs (`packs:…` in `<include src>` or `<link href>`) is refused with "bad file name"; publish it as a pack instead.
- Media files in the bundle work only inside UI packs; flat server screens must use https ([Images, video and audio](Server-Sync#images-video-and-audio)).
- A client that has a pack with the same id never downloads the server's copy, so a different version may look different from what the server intended.
- The server trusts the client's consent answer; it can't check whether scripts actually run.

### Configuration

- The generated `config.toml` does not include `[server]`, `[scripting.storage]` or the script limits (`maxCallMillis` …); add them by hand ([Configuration](Configuration)).
- JVM overrides must use lower-case keys: `-Dbetteruiux.hotreload.enabled`, not `hotReload` ([Locking values for modpacks](Configuration#locking-values-for-modpacks)).
- On/off values accept only `true`; ` #` inside quotes starts a comment; values can't contain `"`.
- `[media] remote` and `[screens] foreignWidgets` are case-sensitive in `config.toml`: `"Off"` counts as `pinned`, `"Hide"` as `overlay` without a warning.
- Settings apply at different times — most when a screen next opens, some after a restart ([Saving](Configuration#saving)).
- `/uiux bridge` starts the VS Code bridge even when `[editor] bridge = "off"`.

### Translations and languages

- Warnings made while loading a document stay in the language of that moment; reopen the screen after switching ([Translations → Known limits](Translations#known-limits)).
- Error messages from `<mc-viewer>` depend on the client language — don't compare them in scripts.
- The comments in a freshly created `config.toml` are in Korean.

### VS Code extension

- TypeScript treats a `.uijs` file that contains `require(...)` as a separate module, so globals from another `<script>` may show "cannot find name" ([Known limitation](VS-Code-Extension#known-limitation)).
- Outside a game folder the extension uses its bundled baseline types, without your game's items, blocks and mod modules ([Where script types come from](VS-Code-Extension#where-script-types-come-from)).

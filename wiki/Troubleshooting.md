**English** · [한국어](Troubleshooting-ko)

# Troubleshooting

Find the symptom, check the causes in order. For questions that are not about something broken, see the [FAQ](FAQ); for things that don't work yet, see [Known Limitations](Known-Limitations).

## Where to look first

| Tool | What it tells you |
|---|---|
| The game log, `logs/latest.log` in the game folder | Every Better UI/UX line starts with `[better-uiux]`: skipped packs, manifest warnings, failed screen replacements, script and media problems |
| `/uiux packs` / `/uiux packs reload` | The packs that loaded. `reload` looks for packs again and lists each problem in chat as `! …` |
| `/uiux errors` | Recent UI errors (HUD problems, screens that failed to open) in the [error screen](Error-Overlay#hud-errors) |
| `/uiux screens` | The open screen's id and class, whether it was replaced and by what, and the result for the last screen that opened |
| The [Error Overlay](Error-Overlay) | File, line, column and code frame of the error on the open screen. Only in development mode |
| JVM argument `-Dbetteruiux.debug=true` | Logs the mouse, key and text events that UI screens and the editor receive. Use it when input behaves oddly |

## Pack not listed

`/uiux packs` doesn't show your pack, or `/uiux open packs:<name>` can't find it.

| Cause | Fix |
|---|---|
| The folder or zip was added while the game was running | Packs are found at start-up. Run `/uiux packs reload` |
| Wrong place | Packs go in `<game folder>/uiuxpacks/`, next to `mods/` — not in `config/better-uiux/` ([Where packs live](UI-Packs#where-packs-live)) |
| No `manifest.json` at the top of the folder (log: `no manifest.json; not loaded as a pack`) | Add one. In a zip it may also sit inside a single top-level folder |
| `format` missing or not `1` (log: `Unsupported format`), or the file is not valid JSON | `"format": 1` is required ([manifest.json](UI-Packs#manifestjson)) |
| Bad name (log: `pack names may only contain letters, digits, _, - and .`) | Rename the folder or zip: letters, digits, `_`, `-`, `.` only — no spaces |
| A folder and a zip with the same name | The folder wins if it is a valid pack and the zip is skipped. If the folder has no valid manifest.json, the zip is used (server-ui/ on a server: the folder's files are then left out) |
| A mod pack from a mod whose id is `packs` or `server` (log: `this id cannot be a pack namespace`) | Those namespaces are reserved. Use another mod id |

The pack loads but some manifest keys are ignored: a value of the wrong type falls back to its default with a warning in the log and in `/uiux packs reload`.

## A screen doesn't open

| Symptom | Cause and fix |
|---|---|
| `/uiux open` shows an error screen or a chat message | The id points at nothing. Pack screens are `<ns>:<pack>[/<path>]` (`packs:shop/pages/buy`); loose screens are the file name in `config/better-uiux/ui/` without `.uiml`, no subfolders ([Opening screens](UI-Packs#opening-screens)). Outside development mode the reason goes to chat instead of the error screen ([Screens that fail to open](Error-Overlay#screens-that-fail-to-open)) |
| The screen opens but an error panel covers it | An XML syntax error. Fix the line the panel shows and save |
| `/uiux open server:…` doesn't work | Packs a server sent can only be opened by the server (`/serverui open`) ([Server Sync](Server-Sync#ui-packs)) |
| `/serverui open` says the player has no server UI support | The player lacks the mod, the protocol versions differ, or server features were turned off for them after too many violations ([Security rules](Server-Sync#security-rules)) |
| A display placed with `/serverui display` isn't visible | It is read from one side only: with rotation 0 you see it from the south (+z). It is also hidden when it is closer than half a block, outside its `view_range`, not among the nearest `maxVisible`, or turned off in [`[displays]`](Configuration#displays). If the `data` tag can't be used, the server log says why ([Displays in the world](Server-Sync#displays-in-the-world)) |

## A replaced vanilla screen stays vanilla

Check `/uiux screens` while the screen is open, then:

| Cause | Fix |
|---|---|
| `[screens] enabled` is `false` (the default) | Turn it on ([Turning it on](Replacing-Vanilla-Screens#turning-it-on)) |
| Your pack is not in `[screens] packs`, or an earlier pack replaces the same id | List it, earlier packs win |
| The id in `replaces` doesn't match. A mod screen that extends a vanilla screen does not get the vanilla id | Use the id `/uiux screens` prints, e.g. `class:com.example.FancyTitleScreen` ([Screen ids](Replacing-Vanilla-Screens#screen-ids)) |
| The pack screen fails to load | No error screen appears here; the log has `screen replace failed: <screen id> -> <UI id>` with the location. It is logged once until `/uiux packs reload` |
| The screen has a `<script>` and the script runtime is not installed | Install `better-uiux-script-graal-<version>.jar` ([Installation](Installation#download)) |
| `foreignWidgets = "vanilla"` and another mod added a button | Add `<mod-widgets>` to the screen or use `overlay` ([Buttons added by other mods](Replacing-Vanilla-Screens#buttons-added-by-other-mods)) |
| The pack came from a server | Server packs can never replace screens |
| It is the creative inventory, or the player inventory in creative mode | Never replaced (`/uiux screens` shows "kept (creative)") |
| `/uiux screens` shows "kept (screen has own input: …)" | The screen handles input or slots itself (enchanting table, stonecutter, loom, villager trading, crafter, anvil, most mod machines). It stays vanilla ([Screen ids](Replacing-Vanilla-Screens#screen-ids)) |
| `/uiux screens` shows "kept (menu screen without slots)" | The lectern and other menu screens without slots are never replaced |
| A horse or nautilus inventory | Their id is `class:net.minecraft.client.gui.screens.inventory.HorseInventoryScreen` (or `NautilusInventoryScreen`), not a `container/` id |
| The built-in inventory, chest or furnace looks just like vanilla | That is on purpose: those documents are 1:1 with vanilla (`vanilla-slots`). Copy them and change them ([The built-in vanilla pack](Replacing-Vanilla-Screens#the-built-in-vanilla-pack)) |

## Container slots don't move

On a replaced container screen, check the warnings in the dev error badge or the log:

| Cause | Fix |
|---|---|
| The document has `<screen vanilla-slots="true">` | Vanilla keeps every slot in place there; `<item-slot>`/`<item-grid>` only draw a frame. Remove `vanilla-slots` to place slots yourself |
| A warning says the slot is not in this menu, or already placed by another element | Use the menu's numbers ([Slot numbers](Built-in-Tags#slot-numbers)); each slot can be in one visible cell only |
| A warning says a cell is covered | Give decorations over slots `pointer-events: none` ([Inventory slots](Built-in-Tags#on-a-replaced-container-screen)) |
| The cell is hidden or scrolled out of view | Its slot is moved off-screen on purpose |
| The log has `cannot move container slots` | Slots are moved by writing final fields. A Java runtime that forbids that (for example newer Java with `--illegal-final-field-mutation=deny`) blocks it, and the slots stay where vanilla puts them. Remove that option |

## Edits don't reload

| Cause | Fix |
|---|---|
| `[hotReload] enabled = false` | Turn it on (it is on by default) ([Configuration](Configuration#hotreload)) |
| The pack is a zip, or inside a mod jar | Only folder packs (and mod packs whose resources are a folder in a development environment) are watched. Unpack the zip into a folder ([Editing and hot reload](UI-Packs#editing-and-hot-reload)) |
| You edited `manifest.json` or added a pack | Run `/uiux packs reload` |
| You edited `[hud] ids` in `config.toml` by hand | Run `/uiux packs reload` or save from the config screen ([HUD](HUD#turning-a-hud-on)) |
| The HUD didn't change after saving | The new version didn't parse; the previous one stays and the log names the HUD ([HUD → Hot reload and errors](HUD#hot-reload-and-errors)) |
| The screen is open in the in-game editor | Hot reload of the edited document is held back while editing ([In-Game Editor](In-Game-Editor#new-screens-and-saving)) |
| Files in a server's `server-ui/` | The server reads them at start-up only. Restart, or publish from the editor ([Server Sync → Known limits](Server-Sync#known-limits)) |

## The error overlay

| Symptom | Explanation |
|---|---|
| A panel covers the screen and blocks all input | An error (XML, script exception, layout or drawing exception). Fix and save: it closes by itself. **Esc** or **X** closes it meanwhile; F8 still works ([How it works](Error-Overlay#how-it-works)) |
| A badge `n error(s) · n warning(s)` at the bottom right | Warnings (CSS, includes, images, `console.warn`/`console.error`). The screen stays usable; click the badge for the list |
| `HUD: n error(s) — /uiux errors` at the top right | A HUD document has problems. Run `/uiux errors` ([HUD errors](Error-Overlay#hud-errors)) |
| An error I closed doesn't come back | A closed error is not shown again until a hot reload or a new error |
| Errors go to the editor's status bar instead | The in-game editor is on |
| Only a one-line strip at the top, no panel | `[errors] overlay = "off"`, or `auto` while hot reload and the editor are both off ([Turning it on or off](Error-Overlay#turning-it-on-or-off)) |
| Players of my modpack see the panel | Turn `[hotReload] enabled` off when you ship (with `auto`, that turns the panel off too) |
| Clicking `file:line` opens the wrong program | Set `[editor] externalEditor`, or connect VS Code ([External editor](In-Game-Editor#external-editor)) |

## F8 does nothing

- **Chat says `The editor is turned off`** — set `[editor] enabled = true` ([Opening the editor](In-Game-Editor#opening-the-editor)). It applies the next time a screen opens.
- **Chat says `This screen can't be edited in the editor`** — screens a server opened, the config screen and the script consent prompt can't be edited, even with the editor on.
- **Chat says `Container screens (inventory, chests, furnaces) can't be edited in place`** — replaced container screens have no in-game editor. Run the `/uiux edit <id>` command the message names to open that document in the editor.
- **No message at all** — F8 works only on a Better UI/UX screen. It does nothing in the world, on vanilla screens that are not replaced and on HUDs. Use `/uiux edit <id>` to open a screen in the editor directly.
- **A JVM argument locks it off** — `-Dbetteruiux.editor.enabled=false` wins over the file.

## Scripts don't run

| Where | Check |
|---|---|
| Any screen | Is `better-uiux-script-graal-<version>.jar` in `mods/`? Without it `<script>` is ignored with a warning (`The script runtime … is not installed`) |
| Screens you open, HUDs | `[scripting] enabled = true` (off by default). The warning `Scripts are turned off` says the same |
| Replaced vanilla screens | They run scripts regardless of `enabled`, but the runtime must be installed |
| Screens a server opened | You must have allowed that server's scripts when joining; `[scripting] enabled` doesn't apply. The warning says why: `the server didn't ask to run scripts` (the server has scripts off), `they weren't allowed for this server` (run `/uiux consent reset` and join again to be asked again; `/uiux consent` lists remembered answers), or `Scripts in server screens are turned off` (`[server] allowScripts = false`; set it to `"ask"`) ([Script consent](Server-Sync#script-consent)) |
| A button right after opening | `Scripts are still starting up…` — the engine takes 1–2 seconds to warm up at game start; try again |
| `script:fn` does nothing | `fn` must be a global function. In a file loaded with `require()` functions are not global ([Modules and workers](Scripting#modules-and-workers)) |

Two more warnings on server screens:

- **`The script runtime (script-graal) is not installed`** — server screen scripts need the script runtime add-on too. Without it the client declines the server's consent request without asking, so `/uiux consent reset` doesn't help. Install the runtime and join again.
- **`the server's script consent request couldn't be read`** — the server probably runs a newer version of Better UI/UX. The client declined the request, so this server's screen scripts are off for this connection. Update the mod to match the server.

## Script errors

| Error | Cause |
|---|---|
| `SecurityError` (`DOMException`) | A [protection rule](Scripting#limits-and-security): setting `src` (or `<link href>`, `<import src>`) to anything but a game texture or sprite (on `<video>`/`<audio>`, `src` and `poster` also take paths in the document's pack and `file:` names, but never `https://`, and on a screen opened by a server not `file:`), putting something other than `script:` in `onClick`/`onChange`/`onSubmit`, creating `<script>`, `<include>`, `<link>`, `<for>` … or changing `template`. Write such values in the document itself |
| `SecurityError` from `require('uiux:…')` | The module is blocked by `[scripting] modules`, or it is a WRITE module on a screen a server opened ([Permissions](Script-Modules#permissions)) |
| `Command not allowed: …` | The command's first word is not in `[scripting] commands` (empty by default). Scripts on server screens can never run commands |
| `QuotaExceededError`, or the script restarts | A per-call limit (time, statements, document changes …) was exceeded ([Limits and security](Scripting#limits-and-security)) |
| `EvalError` | `eval` and `new Function` are not available |
| `NotSupportedError` from `play()` | The media file can't be opened — often a format that needs FFmpeg (below) |

## Video is black or has no sound

| Symptom | Cause and fix |
|---|---|
| A `<video>` plays without sound | `<video>` is muted by default. Write `muted="false"` ([Playback](Images-Video-Audio#playback)) |
| An `<audio>` never plays | `<audio>` needs `autoplay` (or a script calling `play()`) |
| Too quiet | Loudness is `volume` × the game's volume slider for the element's `category` (default `ui`) |
| Black, or only the poster, for webm/mkv/avi/`.aac` | These need FFmpeg. On first launch it is still downloading; the file opens once it is ready ([Download and updates](Images-Video-Audio#download-and-updates)) |
| FFmpeg never arrives | Offline (retried up to every 30 minutes), `[media] ffmpeg = "off"`, or an unsupported platform (only Windows x86-64, Linux x86-64/arm64, macOS x86-64/arm64). The log has a line ending in `- using the pure-Java decoders`. Convert to mp4 (H.264 + AAC) or ogg to play without FFmpeg ([Formats](Images-Video-Audio#formats)) |
| An `https://` file doesn't load | Without a `#sha256=` pin it is refused by the default `[media] remote = "pinned"`. IP addresses, `localhost`, ports other than 443 and private addresses are always refused ([Loading from https](Images-Video-Audio#loading-from-https)) |
| Some media stays black when many play | At most 3 videos decode and 4 sounds play at once |
| An image doesn't show | WebP and APNG are not supported; over 8 MB or 4096 px it is not drawn (the log says why) ([Images](Images-Video-Audio#images)) |

## HUD doesn't show

- `[hud] ids` was edited by hand: run `/uiux packs reload`.
- F1 hides it, and nothing is drawn without a loaded world.
- Packs a server sent are never used as a HUD.
- A parse error keeps the previous version; check `/uiux errors` ([HUD](HUD#hot-reload-and-errors)).

## The VS Code extension doesn't connect

| Cause | Fix |
|---|---|
| The bridge is off | With `[editor] bridge = "auto"` it runs only while hot reload or the editor is on, and the setting is read at start-up. `/uiux bridge` starts it at any time and shows its port and discovery file ([Connecting to the game](VS-Code-Extension#connecting-to-the-game)) |
| The workspace pack isn't one the game uses | The extension connects by itself only to a game that uses one of the workspace's packs. Click the status bar to pick a game, or **Link this pack folder to the running game** and accept in the game ([Linking a folder outside the game](VS-Code-Extension#linking-a-folder-outside-the-game)) |
| Errors appear but evaluating code doesn't work | Set `[editor] bridgeEval = true` |
| Completion doesn't know my items or mod modules | The extension uses the game's types only if the pack sits inside the game folder (it looks for `config/better-uiux/types/`); otherwise the bundled baseline types. Run `/uiux types` to write them ([Where script types come from](VS-Code-Extension#where-script-types-come-from)) |
| "cannot find name" for a function from another `<script>` | A file that contains `require(...)` is a separate module to TypeScript ([Known limitation](VS-Code-Extension#known-limitation)) |

## Config values ignored

| Symptom | Cause and fix |
|---|---|
| A `-Dbetteruiux.…` JVM argument has no effect | Check the section and key: write them as in the file or in lower case (`hotReload.enabled` and `hotreload.enabled` both work) ([Locking values for modpacks](Configuration#locking-values-for-modpacks)) |
| A setting is greyed out in the config screen | It is locked by a JVM argument |
| An on/off key uses its default | Only `true`, `on`, `yes`, `1` and `false`, `off`, `no`, `0` are understood; anything else uses the default and logs a warning |
| A text value is cut short | Text other than a comment follows the closing quote, so the value is read only up to ` #`. Put nothing but a comment after the closing quote. There are no escapes either |
| `remote` or `foreignWidgets` uses its default | The word is unknown (case and spaces don't matter); the log has a warning. Check the spelling against [Options](Configuration#options) |
| A `[server]` or `[scripting.storage]` key has no effect | The section is missing from the generated file; check the section header is there ([Configuration](Configuration#options)) |
| The change didn't apply yet | Most settings apply when a screen next opens; `[media] ffmpeg`, `[editor] types` and `[editor] bridge` after a restart; `[server]` when the server next starts ([Saving](Configuration#saving)) |
| The config screen says `Couldn't open the settings screen` | Edit `config/better-uiux/config.toml` directly |

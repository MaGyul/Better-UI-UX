**English** · [한국어](VS-Code-Extension-ko)

# VS Code Extension

The Better UI/UX extension for [Visual Studio Code](https://code.visualstudio.com/) understands UI packs: it checks and completes `.uiml`, `.uicss`, `.uijs`, `manifest.json` and translation keys,
and while the game runs it connects to it to show the game's errors, script console and live screen.

It works on its own for editing. The game connection is optional and only exists while the game is in development mode.

## Install

The extension is not listed on the Marketplace yet. Download `better-uiux-<version>.vsix` from [GitHub Releases](https://github.com/MaGyul/Better-UI-UX/releases), then in VS Code:

1. Open the Extensions view, click `...` at its top and choose **Install from VSIX…** (or run **Extensions: Install from VSIX…** from the command palette).
2. Pick the downloaded `.vsix`.

From a terminal: `code --install-extension better-uiux-<version>.vsix`. VS Code 1.90 or newer is required.

The extension's messages follow VS Code's display language: English by default, Korean when VS Code is set to Korean.

## Opening a pack

Open the pack folder — or any folder that contains packs, such as the game folder — in VS Code. Nothing has to be set up and nothing is written into your folders.

- A folder with a `manifest.json` that has `"format": 1` is a UI pack ([UI Packs](UI-Packs)). Other projects' `manifest.json` files are left alone because their `format` is different.
- A folder with `.uiml` files and no manifest, such as `config/better-uiux/ui`, is treated as the older loose-file layout.
- The status bar shows `UI/UX n`. Click it (or run **Better UI/UX: Show UI packs**) to see the packs found and where their types come from. **Better UI/UX: Find UI packs again** rescans; this also happens by itself when manifests or `.uiml` files appear or disappear.
- The log is in the output channel **Better UI/UX**.

### Where script types come from

- If the pack lives inside a game installation (the extension walks up looking for `config/better-uiux/types/`), it uses the **types the game generated**. They include that game's item and block ids, translation keys and the script modules other installed mods add.
- Otherwise it uses the **baseline types** bundled with the extension. Start the game once with the pack inside its folder to get the game-specific ones.
- The game writes these types at startup while it is in development mode (`[editor] types`, see [Configuration](Configuration)) and whenever you run `/uiux types`. It also writes a `jsconfig.json` into the UI folder and the pack roots; if that file is present, VS Code uses it as is.
- If the game's types are a newer format than the extension understands, a warning asks you to update the extension and the bundled types are used meanwhile.

## Completion and checks

### `.uijs` scripts

Scripts open as JavaScript with the game's types ([Scripting](Scripting), [Script Modules](Script-Modules)):

- Completion, errors for unknown functions and variables, and go to definition.
- `require('./x.uijs')` and the extensionless `require('./x')` resolve in the same order as in the game.
- The "Convert to ES module" suggestion is hidden — game scripts only support `require`.
- Functions that are only called from a document (`script:buy`) and hooks such as `onInit` are not greyed out as unused.
- `getElementById('x')` / `querySelector('#x')` warns when no screen that loads the script has that id (unless the script creates the element itself).

The checks only touch pack folders and `.uijs` files; other JavaScript and TypeScript projects in the same VS Code are not affected.

### `.uiml` documents

`.uiml` files open as **UIML** ([UIML Reference](UIML-Reference)): XML colouring, with JavaScript inside inline `<script>` and UICSS inside inline `<style>`.
The extension checks the file with the game's rules, so `if (a < b && c)` in an inline script, `syntax: '<length>'` in an inline style and `test="hp < 6"` are fine,
while a real mistake (an unclosed tag, `&` in a normal attribute) is an error. On top of that:

- `onClick="script:buy"`: go to the function's definition, completion of function names after `script:`, and a warning when the function does not exist.
- `<script src="…">`: go to the file, and a warning when the file is missing.
- Colour previews and a colour picker for colour values in attributes.
- **Make this .uiml valid for XML tools** (lightbulb, or the command): wraps inline scripts and styles in `<![CDATA[ … ]]>` and writes `<`/`&` in
  `test`/`each`/`key` as `&lt;`/`&amp;`, so XML tools and the [XSD schema](UIML-Reference#xsd-schema) accept the file. The game reads both forms the same.
- Setting `betterUiux.uimlAsXml`: open `.uiml` as XML instead (to use an XML extension's XSD completion). The XML extension then checks strictly, so use the command above first.

### `.uicss` stylesheets

`.uicss` files get their own language, `uicss`. Highlighting reuses VS Code's CSS grammar, but the regular CSS checker is not attached, so game-only properties are not reported as unknown ([UICSS Reference](UICSS-Reference)).

- Completion of properties and values, and hovers that list the accepted values.
- A warning for unknown properties, with a "did you mean" suggestion (`--variables` are not checked).
- Colour previews and a colour picker. Colours are `#RRGGBBAA` — **alpha last**, as in the game.
- `var(--x)` goes to the variable's definition: first in the same file, then in the pack's other `.uicss` files.
- Inside `shader("file.fsh", …)` (also in `.uiml` style attributes) the shader's `uniform`s show as argument hints, in order, with the value each takes ([Shaders](Shaders)).

### `.fsh` / `.glsl` shaders

Pack shaders open as `glsl`: highlighting, completion and hovers for the mod's inputs and helpers (`uTime`, `uPixel`, `uRadii`, `noise2`, …) and an `effect()` snippet.
Compile errors are shown in the game's error overlay, not in VS Code yet.

### `manifest.json`

Only for folders recognised as packs: warnings for unknown keys, missing `entry` / `styles` / `hud` / `replaces` files, and badly formed screen ids, pack references and `foreignWidgets` values.
File values support go to definition.

### Translation keys

Keys in `{t:key}`, and in scripts `i18n.t('key'` and `.translate('key'` ([Translations](Translations)):

- Completion together with the translated text, a hover with the pack's and the game's translations, and go to definition in the pack's `lang/*.json`.
- **Unknown keys are only reported when the extension knows the game's keys**: when the pack is inside a game installation (the game writes a snapshot of all vanilla and mod keys next to the types), or while connected to the game. The pack's own language files alone would give false warnings for vanilla keys.
- A key present in one of the pack's language files but missing from another (in `ko_kr.json` but not in `en_us.json`) is flagged in the language file.

### Known limitation

The game runs all `<script src>` files of one screen in the same global scope, but TypeScript treats a file that contains `require(...)` as a separate module.
In such a file, calling a global function from another `<script>` file can show "cannot find name". Move shared functions into a module and `require` it to get exact results.

## Connecting to the game

While the game is in development mode it opens a local bridge (`[editor] bridge`, default `auto` — on when hot reload or the in-game editor is enabled). It listens on `127.0.0.1` only, needs a token,
and announces itself with a discovery file in `~/.better-uiux/bridges/<pid>.json`. The bridge opens once the title screen is shown, even when a UI pack (such as the built-in `better_uiux:vanilla`) replaces it.

The extension checks for running games every two seconds and **connects by itself** to a game that uses one of the workspace's packs.

- The status bar shows `Minecraft: <where> · <screen>` (title, menu, world or paused, plus the open UI screen). Click it to disconnect, or, when no game matches, to pick one of the running games.
  **Better UI/UX: Connect to / disconnect from the running game** does the same.
- The game's script and style errors and warnings appear in the **Problems** panel with the source `Minecraft`, at the right file and line. They are cleared when the game disconnects.
- Script `console` output goes to the output channel **Better UI/UX: Game Console**.
- Translation keys use the game's current translation table, so unknown keys are reported even for packs outside the game folder.
- Saving a file is picked up by the game's hot reload as usual. If hot reload is off in the game, the status bar tooltip says so.
- Replaced container screens (inventory, chest, furnace ...) are supported too: the status bar shows their document, and diagnostics, the screen tree, element highlight and evaluating code (with `[editor] bridgeEval = true`) work on them. The highlight is drawn above the slot items. Reloading from the extension reloads a container screen too, in place: the container stays open and items stay where they are.

The game never waits for an editor: if the extension stops reading (for example while the extension host is paused at a breakpoint) and the game's messages pile up, the game drops that connection and the extension connects again on its next check.
A single bridge message may be up to 32 million characters. If one is larger (for example the translation tables of a very large modpack), the extension skips just that reply and stays connected; the output channel **Better UI/UX: Game Console** then says the translation table could not be received, and unknown-key checks fall back to the pack's own lang files. Socket errors (the game was killed, a stale port) are written to the same output channel, and the extension connects again on its next check.
Only a few connections that have not yet sent the token are accepted at a time, and each must send it within five seconds.

In the game, `/uiux bridge` shows the bridge's port, the number of connected editors and the discovery file. If the bridge is not running, the command starts it.

### Commands

| Command | What it does |
|---|---|
| **Open this screen in the game** | Opens the current `.uiml` in the game. Also the ▶ button in the editor title bar and the explorer context menu of `.uiml` files |
| **Reload the open screen in the game** | Reloads the UI screen that is open in the game, a replaced container screen included |
| **Link this pack folder to the running game** | See below |
| **Unlink this pack folder from the game** | Removes a linked folder again |
| **Evaluate in the game screen's script** | Runs code in the open screen's script (see below) |
| **Make this .uiml valid for XML tools** / **Make all .uiml files valid for XML tools** | CDATA for inline scripts and styles, `&lt;`/`&amp;` in expressions; the whole workspace is changed in open editors without saving |

### Linking a folder outside the game

If a game is running but does not know the open pack folder — for example a git repository somewhere else — the extension offers once to connect it.
**Link this pack folder to the running game** asks the game, and a confirmation screen appears **in the game**: the folder is only linked if you accept there (no answer within two minutes counts as no).
While the confirmation screen is open, the extension's other requests (screen tree, open, reload, highlight) keep working.

The accepted folder becomes the development pack `packs:<folder name>`, which takes precedence over a pack with the same id in `uiuxpacks/`. It is remembered in the game's `[editor] linkedPacks`
and linked again on the next start while the bridge is on. Remove it from that setting, or run **Unlink this pack folder from the game**, to undo it.

### Game screen tree

While connected, the Explorer shows the view **Game screen (Better UI/UX)**: the element tree of the screen open in the game, with each element's position and size.
Selecting an element outlines it in the game for two seconds and jumps to its line in the `.uiml`. The view's refresh button reloads the tree.

### Jumping from the game's error screen

Clicking a location (`file:line`) in the game's [error screen](Error-Overlay) opens that file and line in the connected VS Code.
Without a connection the game uses `[editor] externalEditor` instead ([In-Game Editor](In-Game-Editor#external-editor)).

### Evaluating code

**Evaluate in the game screen's script** asks for code and runs it in the sandbox of the script of the screen open in the game. The result is printed as `⇐ …` in the game console channel.
This is off by default; it only works after you set `[editor] bridgeEval = true` in the game's config.

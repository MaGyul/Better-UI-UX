**English** · [한국어](Quick-Start-ko)

# Quick Start

In about ten minutes you will make a UI pack with one screen, open it in game, change it while it is open, and edit it with the mouse.
You need the mod installed ([Installation](Installation)) and a text editor (VS Code with the [extension](VS-Code-Extension) is the most comfortable).

## Make a pack folder

A **UI pack** is a folder with a `manifest.json` in it. Packs live in `uiuxpacks/`, next to your `mods/` folder (create it if it isn't there):

```
<game folder>/
  mods/
  uiuxpacks/
    hello/
      manifest.json
      index.uiml
      style.uicss
```

The folder name becomes the pack id: this pack is **`packs:hello`**. Use only letters, digits, `_`, `-` and `.` in the name.

## manifest.json

```json
{
  "format": 1,
  "name": "Hello",
  "version": "1.0.0",
  "entry": "index.uiml"
}
```

`format` is required and must be `1`. `entry` is the screen opened when you open the pack by its id alone (`index.uiml` is the default, so you could leave it out).
All keys: [UI Packs → manifest.json](UI-Packs#manifestjson).

## Your first screen

`index.uiml` — the layout:

```xml
<screen use="dim">
  <link rel="style" href="style.uicss" />

  <panel class="card" anchor="center" width="180" height="80">
    <column gap="6" width="fill" height="fill" align="center">
      <label class="title" text="Hello, Better UI/UX!" />
      <spacer height="fill" />
      <button text="Close" onClick="close" />
    </column>
  </panel>
</screen>
```

- `<screen use="dim">` is a full screen with the game dimmed behind it (`blur` and `none` also work).
- `<panel anchor="center">` is placed in the middle of the window; `<column>` stacks its children vertically.
- `onClick="close"` runs the built-in `close` action. Actions can also call your scripts (`script:myFunction`) or the server (`server:buy`).

`style.uicss` — the look:

```css
panel.card {
  background: #202030E0;
  border: 1;
  border-color: #8888FF;
  padding: 8;
}

.title { color: #FFFF55; }
```

Numbers without a unit are GUI pixels. Colours are `#RRGGBB` or `#AARRGGBB`.

## Open it in game

Packs are found when the game starts. If the game was already running when you created the folder, open chat and run:

```
/uiux packs reload
/uiux packs                 lists the packs that loaded
/uiux open packs:hello
```

If `packs:hello` is missing from the list, the log says why — usually a missing or malformed `manifest.json`.

## Edit with F8 and hot reload

**Hot reload.** Leave the screen open and change `style.uicss` — for example `color: #55FFFF;` — then save. The screen updates at once.
The same goes for `index.uiml`. If you save something broken, the [Error Overlay](Error-Overlay) shows the file, line and column; fix it and save again.

**The editor.** Turn it on in `config/better-uiux/config.toml`:

```toml
[editor]
enabled = true
```

Open the screen again and press **F8** (or run `/uiux edit packs:hello`). Now you can:

- drag a block such as **Button** from the left panel onto the screen,
- drag elements to move them and pull the handles to resize them,
- click a value in the right panel, type, and press Enter,
- press **Ctrl+S** to save into `index.uiml` (your comments and formatting are kept), **F8** to close.

Everything about the editor: [In-Game Editor](In-Game-Editor).

## Commands

| Command | Does |
|---|---|
| `/uiux open <id>` | Open a screen: `packs:hello`, `packs:hello/other`, or a loose screen id such as `demo` |
| `/uiux edit <id>` | Open a screen with the editor on |
| `/uiux editor` | Open an empty editor and pick or create a screen there |
| `/uiux packs` / `/uiux packs reload` | List packs / look for packs again |
| `/uiux errors` | Show recent UI errors in the error overlay |
| `/uiux screens` | Show the current screen's id and whether it is replaced ([Replacing Vanilla Screens](Replacing-Vanilla-Screens)) |
| `/uiux types` | Rewrite the script type definitions ([VS Code Extension](VS-Code-Extension)) |
| `/uiux publish <id>` | Send a screen or pack to the server you are on ([Server Sync](Server-Sync)) |

## Next steps

- Add behaviour with a script: [Scripting](Scripting).
- Learn the tags and attributes: [UIML Reference](UIML-Reference), [Built-in Tags](Built-in-Tags).
- Style it properly: [UICSS Reference](UICSS-Reference).
- Replace the title screen or pause menu with your pack: [Replacing Vanilla Screens](Replacing-Vanilla-Screens).
- Try the bundled demos: `/uiux open demo`, `/uiux open better_uiux:api_demo`.

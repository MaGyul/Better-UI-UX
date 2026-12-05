**English** · [한국어](Home-ko)

# Better UI/UX

![The built-in slide menu pack replacing the pause screen](images/Home-slide-menu.png)

Better UI/UX is a Minecraft mod for building game screens the way you build a web page: markup for the layout (`.uiml`),
CSS for the look (`.uicss`) and JavaScript for behaviour (`.uijs`). Screens are packed into folders called **UI packs**,
reload the moment you save a file, and can be edited live inside the game.

## What it does

- **Declarative screens.** Write screens in an XML markup with rows, columns, panels, grids, tabs, scroll areas, dialogs and
  about thirty built-in widgets (buttons, text fields, sliders, item slots, video, a 3D world viewer …). See [UIML Reference](UIML-Reference) and [Built-in Tags](Built-in-Tags).
- **Real CSS.** Selectors, variables, `:hover`, transitions, keyframe animations, flex and grid layout, nesting. See [UICSS Reference](UICSS-Reference).
- **Scripting.** A browser-style DOM (`document`, `addEventListener`, `setTimeout`, `localStorage`) plus game modules loaded with `require('uiux:…')`. Off by default. See [Scripting](Scripting).
- **Hot reload and a live editor.** Save a file and the open screen updates. Press **F8** to drag, resize and restyle elements in game; changes are written back to your files with comments and formatting kept. See [In-Game Editor](In-Game-Editor).
- **Replace vanilla screens.** Swap the title screen, pause menu, inventory and more for your own, without losing buttons other mods add. See [Replacing Vanilla Screens](Replacing-Vanilla-Screens).
- **HUD overlays, images, video and sound.** See [HUD](HUD) and [Images, Video and Audio](Images-Video-Audio).
- **Server-driven UI.** A server can send screens and whole packs to players and react to button presses. See [Server Sync](Server-Sync).
- **Tooling.** A VS Code extension with completion and checks for all three file types, and an error overlay that points at the broken line. See [VS Code Extension](VS-Code-Extension) and [Error Overlay](Error-Overlay).

## Supported versions

| | |
|---|---|
| Minecraft | 26.3 |
| Fabric | Loader 0.20.1 or newer, Fabric API |
| NeoForge | 26.3.0.101 or newer |
| Java | 25 |

The mod is in early development (0.1.x). Fabric is the tested platform; NeoForge builds and runs the same code but has had less
hands-on testing. See [Known Limitations](Known-Limitations).

## Where to start

| I want to … | Read |
|---|---|
| install the mod | [Installation](Installation) |
| make my first screen in ten minutes | [Quick Start](Quick-Start) |
| understand packs, ids and file paths | [UI Packs](UI-Packs) |
| edit screens with the mouse | [In-Game Editor](In-Game-Editor) |
| look up a tag, attribute or CSS property | [UIML Reference](UIML-Reference), [Built-in Tags](Built-in-Tags), [UICSS Reference](UICSS-Reference) |
| ship screens with my own mod | [Java API](Java-API) |
| fix something that doesn't work | [Troubleshooting](Troubleshooting), [FAQ](FAQ) |

Better UI/UX is licensed under the [Apache License 2.0](https://github.com/MaGyul/Better-UI-UX/blob/main/LICENSE).

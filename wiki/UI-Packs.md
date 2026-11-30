**English** · [한국어](UI-Packs-ko)

# UI Packs

A UI pack bundles screens (`.uiml`), stylesheets (`.uicss`), scripts (`.uijs`), images and translations in a folder tree, like a small web site.
Any folder (or zip) with a `manifest.json` at its root is one pack.

```
shop/
  manifest.json
  index.uiml
  file_test.uiml
  folder_test/
    index.uiml
  assets/
    css/main.uicss
    js/main.uijs
    img/logo.png
  lang/
    en_us.json
    ko_kr.json
```

`lang/<language>.json` holds the pack's translated strings: `{t:key}` in documents, `i18n.t('key')` in scripts ([Translations](Translations)).

The older layout — loose `<id>.uiml` files in `config/better-uiux/ui/`, no subfolders — still works alongside packs.

## Pack layout and id

Every pack has an id of the form `<namespace>:<name>`. The namespace tells you where the pack came from.

| Kind | Location | Pack id | Editing / hot reload |
|---|---|---|---|
| Folder | `<game folder>/uiuxpacks/<folder>/` | `packs:<folder>` | Yes |
| Zip | `<game folder>/uiuxpacks/<name>.zip` | `packs:<name>` | Read-only |
| Mod | `uiux/<folder>/` in a mod's resources | `<modid>:<folder>` | Read-only inside a jar; editable in a dev environment where resources are a folder |
| Server | A pack the server you are on sent you ([Server Sync](Server-Sync)) | `server:<folder>`, or the original id of a pack you don't have | Read-only, only while connected; only the server can open it |

## Where packs live

- Every kind of pack is read starting from `manifest.json`. If it is missing or malformed, the folder or zip is not loaded and the log says why.
- In a zip, `manifest.json` may be at the top level, or inside a single top-level folder (when you zipped the folder itself).
- Pack names (the folder name, or the zip name without `.zip`) may contain only letters, digits, `_`, `-` and `.`. If a folder and a zip have the same name, the folder wins.
- `packs` and `server` are reserved namespaces: packs from a mod whose id is `packs` or `server` are not loaded.
- Packs are discovered at game start. After adding or removing one while the game runs, use `/uiux packs reload`. `/uiux packs` lists what loaded.

## Opening screens

```
/uiux open packs:shop                     the manifest's entry (index.uiml by default)
/uiux open packs:shop/file_test.uiml      a file in the pack
/uiux open packs:shop/file_test           .uiml can be left out
/uiux open packs:shop/folder_test         a folder opens its index.uiml
/uiux open mymod:shop/pages/buy.uiml      a pack shipped in a mod
/uiux edit packs:shop                     open in the editor
```

From Java: `UiApi.open("packs:shop/pages/buy.uiml")`. Document ids passed to `UiApi.onDocumentOpened` are normalised
(`packs:shop` → `packs:shop/index`, `packs:shop/folder_test` → `packs:shop/folder_test/index`).

A server can open a pack screen for a player (`/serverui open <player> packs:shop`), and a folder pack can be published to the server with
`/uiux publish packs:<pack>` — see [Server Sync](Server-Sync).

## manifest.json

```json
{
  "format": 1,
  "name": "Shop UI",
  "version": "1.0.0",
  "description": "Shop screens",
  "entry": "index.uiml",
  "styles": ["assets/css/base.uicss"],
  "hud": ["hud/main.uiml"],
  "dependencies": ["packs:common"]
}
```

| Key | Meaning |
|---|---|
| `format` | **Required.** Currently `1`. Any other value and the pack is not loaded |
| `name`, `version`, `description` | Shown by `/uiux packs`. `name` and `description` may use `{t:key}` |
| `entry` | The screen opened for `<ns>:<pack>` alone. Default `index.uiml` |
| `styles` | Stylesheets applied to **every screen** in the pack (paths from the pack root). They rank below a document's own `<link>` and `<style>` |
| `hud` | Screens to show as HUD. Merged with `[hud] ids` in `config.toml` ([HUD](HUD)) |
| `dependencies` | Other packs this pack may reference. A missing one only logs a warning |

Unknown keys are ignored. A value of the wrong type (a number where a string belongs, …) falls back to that key's default with a warning.
Keys for replacing vanilla screens are described in [Replacing Vanilla Screens](Replacing-Vanilla-Screens#choosing-screens-in-manifestjson).

## Paths inside a pack

The same rules apply to `<link href>`, `@import`, `<include src>`, `<import src>`, `<script src>` and image or video addresses (`<image src>`, `url(...)`).

| Form | Resolves from |
|---|---|
| `main.uicss`, `../assets/css/main.uicss` | the folder of **the file the reference is written in** |
| `/assets/css/main.uicss` | the pack root |
| `packs:common/theme.uicss` | another pack — only your own pack or one listed in `dependencies` |

- `url()` and `@import` inside a stylesheet resolve from that stylesheet; references inside an included fragment or an imported component resolve from that file
  (its `<import src>` and the `@import` lines of its `<style>` too). A file reference the fragment writes itself (`<link href>`, `<script src>`,
  `<import src>`, `<style>` `@import`) may also use the packs the fragment's own pack lists in `dependencies`. A value the including document passes in
  as a `${parameter}` always resolves from the including (main) document and its pack's `dependencies` only. This way a server pack cannot use a
  parameter to make a client's local fragment load other local files.
- A path that leaves the pack (`../../x`) or names an undeclared pack produces a "not found" warning.
- Paths may contain letters, digits, `_`, `-`, `.`, spaces and `/`.

### Images and video

```xml
<image src="assets/img/logo.png"/>                 <!-- a file in the pack -->
<panel style="background-image: url('/assets/img/bg.png')"/>
<image src="minecraft:textures/block/dirt.png"/>   <!-- with a colon: a game texture -->
<image src="file:demo.png"/>                       <!-- config/better-uiux/images -->
```

- Inside a pack, only **relative paths** point at pack files. `namespace:path` is a game texture even in a pack document.
- Formats and size limits are the same as for external images and video ([Images, Video and Audio](Images-Video-Audio)). Images in folder packs reload when changed.
- Addresses containing a `{binding}` or `${parameter}` are not rewritten to pack paths. When you pass an image address to an include as a parameter,
  prefer a root path starting with `/` — parameter values resolve relative to the including document.

## Editing and hot reload

- Folder packs (and mod packs in a dev environment) are watched, subfolders included, and reload as soon as a file changes. Packs inside a zip or jar are not watched.
  An open screen also reloads when a file it took from another pack changes (an include, component or stylesheet from a `dependencies` pack).
- The editor saves screens and their `<link>` stylesheets back into the pack. Zip and jar packs can be opened in the editor, but saving is refused as read-only.
- The editor's **File** menu lists the screens of the same pack, and new screens are created at the pack root. The empty editor (`/uiux editor`) lists screens from every pack.
- Image fields offer the pack's images as `/path` suggestions.

## Scripts in packs

`<script src>` follows the same path rules. Scripts only run when `[scripting] enabled = true`; being in a pack grants no extra permissions ([Scripting](Scripting)).
On a screen a server opened, what decides is instead **whether you allowed that server's scripts** (the prompt shown when you join — [Server Sync](Server-Sync#script-consent)).

`world.loadStructure('name')` in `<mc-viewer>` uses the same rules to find **structure files (`.nbt`) in the pack**: `'hut'` (the screen's folder),
`'/structures/house'` (pack root), `'packs:common/structures/tower'` (a pack in `dependencies`). `.nbt` can be left out. A plain name not found in the pack
is looked up in `config/better-uiux/structures` and the built-in structures. Packs sent by a server do not carry `.nbt` files. See [MC Viewer](MC-Viewer).

## Shipping a pack from a mod

```
src/main/resources/
  uiux/
    shop/
      manifest.json
      index.uiml
```

If your mod id is `mymod`, open it as `mymod:shop`. One mod may ship several packs (several `uiux/<folder>` directories). Works on Fabric and NeoForge.
More in [Java API](Java-API).

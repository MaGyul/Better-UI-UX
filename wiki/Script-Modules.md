**English** · [한국어](Script-Modules-ko)

# Script Modules

The game API is not put in the global scope. A script loads only the modules it needs with `require('uiux:...')`.
This page lists every built-in module. Scripting in general (enabling it, the DOM, timers, storage, `require` for pack files, workers) is on [Scripting](Scripting).

```js
const player = require('uiux:player');      // namespace:name → a built-in module
const util = require('./lib/util.js');      // anything else is a file in the pack

player.on('change', (p) => console.log(p.health));
```

The built-in pack `better_uiux:api_demo` calls every module from buttons: `/uiux open better_uiux:api_demo` (needs `[scripting] enabled = true`).
The VS Code extension ships TypeScript declarations for all modules, so editors show signatures and return types ([VS Code Extension](VS-Code-Extension)).

## Loading modules

- A module name is `namespace:name`. The namespace uses lowercase letters, digits and `_ . -` (up to 32 characters); the name may also use `/` (up to 64).
- A module is bound to the document the first time it is required and cleaned up (subscriptions, listeners, handles) when the document closes.
  Within one document, every `require` of the same name returns the same object — from the document's scripts and from other modules in the pack alike.
- Module objects are frozen. Values are plain data (objects, arrays, strings, numbers, booleans, `null`) and are fetched fresh on every call or property read.
- If a script is restarted for exceeding a limit, its module bindings survive; requiring again reuses them.
- Built-in modules are not available inside a Worker (requiring one throws).

| Error (`DOMException` name) | When |
|---|---|
| `NotFoundError` | No module with that name |
| `SecurityError` | The module is blocked by `[scripting] modules`, or it is a WRITE module/function on a screen a server opened |
| `TypeError` | A function got a bad argument (unknown id, out-of-range number, text too long) |
| `InvalidStateError` | The call makes no sense right now (not connected, no open menu, screen already closed) |
| `TimeoutError` | The game thread did not answer within 250 ms. The call did nothing (it is not run later) |
| `OperationError` | Something failed inside the module; details go to the log only |

## Promises and events

Functions that take time — changing the language, applying resource packs, waiting for a key press, reading the world list — return a `Promise`.
It rejects with a `DOMException` (or `TypeError`) on failure, including a bad argument found while the work runs (an unknown pack or language) and `TimeoutError`; these calls do not throw synchronously for that.

```js
const options = require('uiux:options');
const keybinds = require('uiux:keybinds');

await options.setLanguage('ko_kr');      // resolves once resources have reloaded
const key = await keybinds.capture();    // the next key the player presses
```

Every module object has the same event methods, even modules that send no events:

| Method | Meaning |
|---|---|
| `on(type, fn)` / `addEventListener(type, fn)` | Add a listener |
| `once(type, fn)` | Add a listener that runs once |
| `off(type, fn)` / `removeEventListener(type, fn)` | Remove a listener (a `once` listener can be removed with the original function) |
| `removeAllListeners(type?)` / `removeAllEventListeners(type?)` | Remove all listeners for one event, or for all events |

Event names are case-insensitive. Inside a listener `this` is the module object and the argument is the event payload.
An error thrown by a listener is shown in the console and the other listeners still run.

## Permissions

Each module, and each function within it, has a level.

| Level | Meaning | On a screen a server opened |
|---|---|---|
| READ | Reading state and harmless actions (UI sounds, navigating between screens) | Allowed |
| WRITE | Changing game state or reaching outside (saving options, connecting, sending chat or commands) | `require` throws `SecurityError` |

- A READ module can contain WRITE functions (`uiux:screen` `press`, `uiux:hud` `hide`/`show`, `uiux:inventory` `click`/`quickMove`/`drop`/`close`, `uiux:display` `show`). On a server-opened screen only those functions throw `SecurityError`.
- Players choose which modules scripts may load with `[scripting] modules` in `config.toml`. The setting applies on top of the rule above.

```toml
[scripting]
modules = "*"                        # all modules (default)
# modules = "uiux:*, -uiux:chat"     # the whole uiux namespace except chat
# modules = ""                       # block every module
```

Entries are separated by commas or spaces. `*` matches everything, `ns:*` a whole namespace, and a leading `-` blocks a name. Nothing is allowed unless some entry allows it.

- Commands sent with `uiux:chat` `send('/...')` must also pass `[scripting] commands`: a comma-separated list of allowed first words of a command (`commands = "gamemode, time"`). Empty (the default) refuses every command.

See [Configuration](Configuration) for the rest of the `[scripting]` section.

## Module list

| Module | Level | What it covers |
|---|---|---|
| [`uiux:screen`](#uiuxscreen) | READ (`press` WRITE) | The screen the script runs in; reading the replaced vanilla screen |
| [`uiux:game`](#uiuxgame) | WRITE | Game info, opening screens, links and folders, leaving and quitting |
| [`uiux:text`](#uiuxtext) | READ | Translations, formatted text, text width |
| [`uiux:sound`](#uiuxsound) | READ | UI sounds |
| [`uiux:options`](#uiuxoptions) | WRITE | Game options, language, resource packs, skin parts |
| [`uiux:keybinds`](#uiuxkeybinds) | WRITE | Key bindings |
| [`uiux:clipboard`](#uiuxclipboard) | WRITE | The system clipboard |
| [`uiux:worlds`](#uiuxworlds) | WRITE | Singleplayer worlds |
| [`uiux:servers`](#uiuxservers) | WRITE | The multiplayer server list and LAN worlds |
| [`uiux:player`](#uiuxplayer) | READ | The local player's state |
| [`uiux:item`](#uiuxitem) | READ | Item information |
| [`uiux:inventory`](#uiuxinventory) | READ (`click`/`quickMove`/`drop`/`close` WRITE) | The open container menu |
| [`uiux:hud`](#uiuxhud) | READ (`hide`/`show` WRITE) | HUD layers, boss bars, sidebar, tab list, titles |
| [`uiux:chat`](#uiuxchat) | WRITE | Chat history, sending, command suggestions |
| [`uiux:advancements`](#uiuxadvancements) | READ | Advancement tabs and trees |
| [`uiux:display`](#uiuxdisplay) | READ (`show` and changing a display WRITE) | Screens placed in the world |

Other mods can add their own modules — see [Modules added by mods](#modules-added-by-mods).

## Shared types

Several modules return the same shapes.

**Span** — one piece of formatted text, from `uiux:text` `format()`, item names and tooltips, chat, server MOTDs:

| Field | Type | Meaning |
|---|---|---|
| `text` | string | The text |
| `color` | string \| null | `#RRGGBB`, or `null` for no color |
| `bold`, `italic`, `underlined`, `strikethrough`, `obfuscated` | boolean | Styles |
| `font` | string \| null | Font id (`minecraft:uniform`), `null` for the default font |

**ItemInfo** — one item, from `uiux:item`, `uiux:inventory`, `uiux:hud` and `uiux:advancements` (an empty slot is `null`):

| Field | Type | Meaning |
|---|---|---|
| `id` | string | Item id (`minecraft:diamond_sword`) |
| `count` | number | Stack size |
| `name` / `nameSpans` | string / Span[] | Display name, plain and formatted |
| `tooltip` | Span[][] | Tooltip lines, one span list per line (the same lines as vanilla) |
| `damage`, `maxDamage` | number | Damage taken and max durability (`0` if the item has none) |
| `enchanted` | boolean | Has the enchantment glint |
| `rarity` | string | `common`, `uncommon`, `rare`, `epic` |
| `maxStack` | number | Max stack size |

## uiux:screen

READ. The screen the script belongs to.

| Member | Returns | Level | Notes |
|---|---|---|---|
| `info` (property) | `{id, replaces, title, width, height, pause, open, params}` | READ | `id` is the screen id (`packs:x/y`, `null` if not open); `replaces` is the vanilla screen id being replaced (`null` if not a replacement); `width`/`height` in GUI px; `pause` whether it pauses the game; `open` whether this document is on screen |
| `id`, `replaces`, `width`, `height` (properties) | as in `info` | READ | Shortcuts for the `info` fields |
| `params` (property) | object | READ | Values the server passed when it opened this screen (`ServerSync.open(player, id, params)`); `{}` otherwise |
| `back()` | — | READ | Closes the way the original screen would (to its parent screen, or to the game). `InvalidStateError` if the screen is already closed |
| `close()` | — | READ | Closes the screen (to the game; outside a world the title screen reopens). An open container (chest, furnace, player inventory) is also closed on the server, as Esc does; items on the cursor or in the 2x2 crafting grid go back to the inventory |
| `open(ref: string)` | — | READ | Opens another screen: a pack screen id (`packs:x/y`) or a path relative to this document (`./other.uiml`). Closing it returns here. In a screen a server opened, a pack id throws `SecurityError`; relative paths still work |
| `foreignWidgets()` | `ForeignWidget[]` | READ | Widgets other mods added to the original screen: `{id, mod, kind, text, key, active, x, y, width, height}`; `kind` is `button`, `checkbox`, `slider`, `edit` or `other` |
| `press(id: number)` | boolean | **WRITE** | Presses one foreign widget (`id` from `foreignWidgets()`). `true` if it was pressed |
| `vanilla()` | `{widgets, entries}` \| null | READ | The replaced screen's widgets and list rows, for building `vanilla="index:n"` / `vanilla="entry:n"` elements. `null` if not a replacement screen |
| `vanillaValue(path: string)` | any | READ | One value from the original screen, by a dotted path of field/method names (`'tabs.size'`, `'tabs.0.type'`, `'selectedTab.title'`). Only the [readable members](Replacing-Vanilla-Screens#readable-members) can be followed; other paths give `null`. Strings, numbers, booleans, enum names, item ids and lists (two levels); anything else is `null` |

`vanilla()` widgets: `{index, type, kind, key, text, active, visible, x, y, width, height, list, entry, value?}` — `type` is the Java class name;
`kind` is `list`, `slider`, `edit`, `checkbox`, `cycle`, `icon`, `button`, `text` or `other`; `key` is the translation key of the text (`''` if none);
`list`/`entry` are the index of the list widget and row containing it (`-1` if none); `value` is a slider's 0–1 position.
Entries: `{index, type, list, label, x, y, width, height}` (`label` is `null` if it can't be read).

| Event | Payload |
|---|---|
| `resize` | `{width, height}` |
| `foreign` | The new `foreignWidgets()` list (after a window resize, etc.) |
| `vanilla` | `{}` — the original screen's widgets or rows changed (world list finished loading, server added); call `vanilla()` again |

See [Replacing Vanilla Screens](Replacing-Vanilla-Screens) for how these fit into a replacement screen.

## uiux:game

WRITE.

| Member | Returns | Level | Notes |
|---|---|---|---|
| `info` (property) | `GameInfo` | WRITE | `{version, launchedVersion, inWorld, singleplayer, multiplayerServer, demo, multiplayerAllowed, paused, versionText}`. `versionText` is the title screen's bottom-left text, as in vanilla (`Minecraft 26.x (Modded)`) |
| `splash()` | string \| null | WRITE | The title screen splash, the same one the replaced title screen picked. `null` if splashes are turned off |
| `screens()` | string[] | WRITE | Vanilla screen ids `openScreen`/`openVanilla` accept |
| `openScreen(id: string)` | — | WRITE | A vanilla id (`minecraft:options`, …) opens its replacement if a pack provides one; a pack screen id (`packs:x`) opens that screen. Closing returns here. If a container (chest, furnace, player inventory) was open and the opened screen closes to the game, the container is closed on the server too. Unknown vanilla id: `TypeError` |
| `openVanilla(id: string)` | — | WRITE | Opens the original vanilla screen, never a replacement (for sub-screens not rebuilt yet) |
| `resume()` | — | WRITE | Closes the screen and returns to the game (in a world only). An open container (chest, furnace, player inventory) is also closed on the server, as Esc does; items on the cursor or in the 2x2 crafting grid go back to the inventory |
| `disconnect()` | — | WRITE | Leaves the world or server |
| `quit()` | — | WRITE | Quits the game |
| `openLink(url: string)` | — | WRITE | Opens an `http`/`https` link through vanilla's confirmation dialog. Other schemes: `TypeError` |
| `openFolder(name: string)` | — | WRITE | Opens a game folder in the file manager (created if missing): `screenshots`, `resourcepacks`, `saves`, `uiuxpacks`, `shaderpacks`, `logs`. Anything else: `TypeError` |

Vanilla ids include `minecraft:title`, `pause`, `options`, `select_world`, `multiplayer`, `realms`, `language`, `accessibility`, `credits`, `advancements`,
`stats`, `video_settings`, `sound_options`, `controls`, `keybinds`, `mouse_settings`, `chat_options`, `skin_customization`, `online_options`, `font_options`
(all `minecraft:`); `screens()` gives the exact list. No events.

## uiux:text

READ.

| Function | Returns | Level | Notes |
|---|---|---|---|
| `translate(key: string, ...args)` | string | READ | Game translation; args fill `%s` (up to 16, converted to strings). An unknown key returns the key |
| `has(key: string)` | boolean | READ | Whether the translation key exists |
| `format(text: string \| object \| array)` | Span[] | READ | A `§`-formatted string or a JSON text component (an object, an array, or a JSON string starting with `{`/`[`) as spans. Up to 32,768 characters and 2,048 spans |
| `strip(text: string)` | string | READ | The text with `§` codes removed |
| `width(text: string)` | number | READ | Width when drawn in the game font (GUI px) |

No events.

## uiux:sound

READ.

| Function | Returns | Level | Notes |
|---|---|---|---|
| `play(id: string, opts?: {volume?, pitch?})` | — | READ | Plays a UI sound (non-positional). `volume` 0–1, `pitch` 0.5–2 (both default 1). Resource pack sounds work by name |
| `click()` | — | READ | The vanilla button click |

Each document may play up to 20 sounds per second (`play` and `click` together); beyond that, `QuotaExceededError`. No events.
For music and longer audio, use the `<audio>` element ([Images, Video and Audio](Images-Video-Audio)).

## uiux:options

WRITE. The values vanilla's options screens use; changes apply to the game at once.
Option keys are `Options` field names (`renderDistance`, `fov`, `entityShadows`, …); sound volumes are `sound:<category>`
(`sound:master`, `music`, `record`, `weather`, `block`, `hostile`, `neutral`, `player`, `ambient`, `voice`, `ui`).

| Function | Returns | Level | Notes |
|---|---|---|---|
| `categories()` | `{id, title}[]` | WRITE | `video`, `sound`, `chat`, `mouse`, `accessibility`, `font` |
| `list(category: string)` | OptionItem[] | WRITE | The category's options in vanilla's order. Unknown category: `TypeError` |
| `get(key: string)` | OptionItem | WRITE | One option. Unknown key: `TypeError` |
| `set(key: string, value: boolean \| number)` | OptionItem | WRITE | `boolean` takes true/false, `enum` an index, `range` an integer, `slider` the real value. Fires `change` |
| `cycle(key: string, dir?: number)` | OptionItem | WRITE | Next value of a boolean/enum; a negative `dir` goes back. Fires `change` |
| `setSlider(key: string, pos: number)` | OptionItem | WRITE | Sets a range/slider by 0–1 position. Fires `change` |
| `save()` | — | WRITE | Writes `options.txt` (a replaced options screen also saves on close, like vanilla) |
| `languages()` | Language[] | WRITE | `{code, name, region, label, selected}` |
| `setLanguage(code: string)` | `Promise<true>` | WRITE | Switches language and reloads resources |
| `resourcePacks()` | `{available, selected}` | WRITE | `available`: `{id, title, description, compatible, required, fixed}[]`; `selected`: ids, bottom to top |
| `setResourcePacks(ids: string[])` | `Promise<boolean>` | WRITE | Enables these packs (bottom to top) and reloads. Required packs stay on. Resolves `false` if nothing changed |
| `modelParts()` | `{id, label, enabled}[]` | WRITE | Skin parts: `cape`, `jacket`, `left_sleeve`, `right_sleeve`, `left_pants_leg`, `right_pants_leg`, `hat` |
| `setModelPart(id: string, on: boolean)` | — | WRITE | Turns a skin part on or off |

**OptionItem**: `{key, caption, label, type, value, values?, valueLabel?, min?, max?, slider?, tooltip, group?}`

| `type` | `value` | Extra fields |
|---|---|---|
| `boolean` | true/false | `values`, `valueLabel` |
| `enum` | index into `values` (`[{index, label}]`) | `values`, `valueLabel` |
| `range` | integer | `min`, `max`, `slider` (0–1) |
| `slider` | the real value | `slider` (0–1 position) |
| `other` | text | — |

`caption` is the option name, `label` the text on vanilla's button (`Entity Shadows: ON`), `tooltip` the description or `null`.
In `video`, items carry `group`: `quality`, `display` or `preference`.

| Event | Payload |
|---|---|
| `change` | The OptionItem changed through this module (`set`/`cycle`/`setSlider`) |

## uiux:keybinds

WRITE. Key names are the ones in `options.txt` (`key.keyboard.w`, `key.keyboard.space`, `key.mouse.left`); `key.keyboard.unknown` means unbound.

| Function | Returns | Level | Notes |
|---|---|---|---|
| `list()` | Keybind[] | WRITE | Every binding in vanilla's Controls order: `{id, label, category, categoryLabel, key, keyLabel, defaultKey, isDefault, unbound, conflict}` |
| `set(id: string, key: string)` | Keybind | WRITE | Rebinds and saves: `set('key.jump', 'key.keyboard.space')`. Unknown action or key: `TypeError`. Fires `change` |
| `reset(id: string)` | Keybind | WRITE | Back to the default key. Fires `change` |
| `resetAll()` | — | WRITE | Every key back to default. Fires `change` with `{all: true}` |
| `capture()` | `Promise<string>` | WRITE | The name of the next key or mouse button pressed on this screen; Esc gives `key.keyboard.unknown`. Does not rebind anything. A newer `capture()` or `cancelCapture()` rejects the pending one with `AbortError` |
| `cancelCapture()` | — | WRITE | Ends a pending `capture()` with `AbortError` |

| Event | Payload |
|---|---|
| `change` | The Keybind changed through this module, or `{all: true}` after `resetAll()` |

## uiux:clipboard

WRITE.

| Function | Returns | Level | Notes |
|---|---|---|---|
| `read()` | string | WRITE | The clipboard text, cut at 32,768 characters |
| `write(text: string)` | — | WRITE | Puts text on the clipboard. Over 32,768 characters: `TypeError` |

No events.

## uiux:worlds

WRITE. Singleplayer worlds. `delete` asks nothing — the screen must confirm first.
`play`, `edit`, `rename`, `backup` and `delete` accept only a world `id` from `list()`; anything else (a path, `..`) throws as an unknown world.

| Function | Returns | Level | Notes |
|---|---|---|---|
| `list()` | `Promise<WorldInfo[]>` | WRITE | Most recently played first |
| `play(id: string)` | — | WRITE | Loads the world. Unknown id: `TypeError` |
| `create()` | — | WRITE | Opens vanilla's Create World screen (closing it returns here) |
| `edit(id: string)` | — | WRITE | Opens vanilla's Edit World screen |
| `rename(id: string, name: string)` | `Promise<true>` | WRITE | Changes the display name (1–128 characters) |
| `backup(id: string)` | `Promise<number>` | WRITE | Makes a backup; resolves with its size in bytes |
| `delete(id: string)` | `Promise<true>` | WRITE | Deletes the world. Cannot be undone |

**WorldInfo**

| Field | Meaning |
|---|---|
| `id` | World folder name (pass this to the other functions) |
| `name` | Display name |
| `lastPlayed` | Last played time (ms, Unix time) |
| `gameMode` / `gameModeLabel` | `survival`, `creative`, `adventure`, `spectator` / display text |
| `hardcore`, `commands` | Hardcore; cheats allowed |
| `version` | The world's game version name |
| `info` | The second line shown in vanilla's list |
| `locked`, `compatible`, `experimental`, `needsConversion` | State flags |
| `canEdit`, `canDelete` | Whether editing/deleting is possible |
| `icon` | Texture id for `<image src>`, or `null` |

No events.

## uiux:servers

WRITE. The multiplayer server list (`servers.dat`). Edits are saved immediately.

| Function | Returns | Level | Notes |
|---|---|---|---|
| `list()` | ServerEntry[] | WRITE | The server list |
| `add(name: string, ip: string)` | ServerEntry | WRITE | Appends a server (name 1–128 characters) |
| `edit(index: number, name: string, ip: string)` | ServerEntry | WRITE | Changes name and address. Unknown index: `TypeError` |
| `remove(index: number)` | — | WRITE | Removes a server |
| `move(from: number, to: number)` | — | WRITE | Moves entry `from` to position `to` |
| `ping(index: number)` | — | WRITE | Pings one server; the result arrives as a `ping` event |
| `pingAll()` | — | WRITE | Pings every server; one `ping` event each |
| `lan(on?: boolean)` | — | WRITE | Starts (default) or stops LAN world discovery; results arrive as `lan` events. Can fail if the network is blocked |
| `join(index: number)` | — | WRITE | Connects to a listed server |
| `connect(address: string)` | — | WRITE | Connects to an address directly (unlisted server, LAN world). Bad address: `TypeError` |

**ServerEntry**

| Field | Meaning |
|---|---|
| `index`, `name`, `ip` | Position in the list (changes when the list changes), name, address |
| `state` | `initial`, `pinging`, `unreachable`, `incompatible`, `successful` |
| `motd` / `motdJson` | MOTD as spans (empty before a ping) / raw JSON text component for `<rich-text json>` (or `null`) |
| `status` | Player count text (`3/20`, or `''`) |
| `ping` | Latency in ms, `-1` if unknown |
| `online`, `max` | Players online / max, `null` if unknown |
| `version`, `compatible` | Server version name; whether the protocol matches |
| `icon` | Server icon texture id, or `null` |

| Event | Payload |
|---|---|
| `ping` | The updated ServerEntry |
| `lan` | The full list of LAN worlds found so far: `[{motd, address}]` (`address` goes to `connect()`) |

## uiux:player

READ.

| Member | Returns | Level | Notes |
|---|---|---|---|
| `info` (property) | PlayerInfo \| null | READ | Current state; `null` outside a world |

**PlayerInfo**

| Field | Meaning |
|---|---|
| `name`, `uuid` | Name, UUID |
| `health`, `maxHealth` | Health |
| `food`, `saturation` | Hunger (0–20), saturation |
| `armor` | Armor points |
| `air`, `maxAir` | Remaining air (ticks) |
| `level`, `xp` | XP level; progress to the next level (0–1) |
| `gameMode` | `survival`, `creative`, `adventure`, `spectator` or `null` |
| `selectedSlot` | Selected hotbar slot 0–8 |
| `x`, `y`, `z`, `yaw`, `pitch`, `dimension` | Position (2 decimals), rotation (degrees, rounded), dimension id |
| `effects` | `[{id, name, amplifier, duration, ambient}]` — `amplifier` 0 is level I, `duration` in ticks |

| Event | Payload |
|---|---|
| `change` | A PlayerInfo, whenever something changed (checked every tick while the screen is open) |

## uiux:item

READ.

| Function | Returns | Level | Notes |
|---|---|---|---|
| `describe(id: string, count?: number)` | ItemInfo | READ | The default item for an id (`count` 1–99, default 1). Unknown id: `TypeError` |
| `exists(id: string)` | boolean | READ | Whether the item id exists |

No events. ItemInfo is described in [Shared types](#shared-types).

## uiux:inventory

READ, with `click`/`quickMove`/`drop`/`close` WRITE. The container menu open right now (`player.containerMenu`: a chest while one is open, otherwise the player inventory); slot numbers are that menu's numbers. Vanilla normally handles slot clicks (`<item-slot>`, see [Replacing Vanilla Screens](Replacing-Vanilla-Screens)), so scripts mostly use this for display and shortcuts. Server pack screens and HUDs can read `menu`/`slot`/`carried`/`progress`. To show the player's own inventory on any screen or HUD without a script, use `<item-slot>`/`<item-grid>` ([Built-in Tags → Inventory slots](Built-in-Tags#inventory-slots)).

**Who may change the inventory.** `click`, `quickMove`, `drop` and `close` work only:
- from the document of the screen open right now (a pack screen or a replaced vanilla or container screen), or
- from a document the player really used in the last 5 seconds.

Input means a mouse press on that document, the release of a button pressed on that document, or a key press of a key the document has already seen released. A key that was held before the screen opened (its auto-repeat) does not count. A release of a button pressed elsewhere does not count. Typed text does not count separately (the key press already counts). Moving the mouse, dragging, scrolling and clicks a script makes (`el.click()`) do not count.

A screen that a script opened without player input (for example a HUD calling `uiux:game` `openScreen`) does not count as the open screen: its scripts need real player input before they may click, drop or close. A screen it opens in turn follows the same rule. A HUD document counts as used only when the player, holding the HUD mouse key, presses something on it that takes the press (a button, a widget, an open dropdown or dialog, a context menu, or an element with a script press listener); a press that only passes through it to a HUD below does not count ([HUD](HUD#using-the-mouse-on-a-hud)). Until then its scripts can only read. A refused call throws `NotAllowedError`.

| Function | Returns | Level | Notes |
|---|---|---|---|
| `menu()` | MenuInfo \| null | READ | `{type, title, containerId, size, slots}`; `type` is the menu type id (`minecraft:generic_9x3`, or `null`). Each slot: `{index, container, containerSlot, active, item}` with `container` `player` or `menu`. `null` if no menu is open |
| `slot(index: number)` | ItemInfo \| null | READ | One slot's item. No menu: `InvalidStateError`; bad index: `TypeError` |
| `carried()` | ItemInfo \| null | READ | The item on the cursor |
| `progress()` | `{lit, burn, fuel}` \| null | READ | Furnace-type progress (0–1). `null` for other menus |
| `click(index: number, button?: number, mode?: string)` | — | WRITE | Clicks a slot. `button` 0 left / 1 right, or the hotbar number for `swap` (default 0). `mode`: `pickup` (default), `quick_move`, `swap`, `clone`, `throw`, `pickup_all`. Only the open screen or a just-used document (see above), otherwise `NotAllowedError` |
| `quickMove(index: number)` | — | WRITE | Shift-click (same as `click(index, 0, 'quick_move')`). Only the open screen or a just-used document (see above), otherwise `NotAllowedError` |
| `drop(index: number, all?: boolean)` | — | WRITE | Drops one item, or the whole stack with `all`. Only the open screen or a just-used document (see above), otherwise `NotAllowedError` |
| `close()` | — | WRITE | Closes the container (the player inventory closes the screen). It is closed on the server too, as Esc does; items on the cursor or in the 2x2 crafting grid go back to the inventory. Only the open screen or a just-used document (see above), otherwise `NotAllowedError` |

| Event | Payload |
|---|---|
| `slot` | `{index, item}` — a slot's item changed |
| `carried` | `{item}` — the cursor item changed |
| `progress` | `{lit, burn, fuel}` |

Checked every tick.

## uiux:hud

READ, with `hide`/`show` WRITE.

| Function | Returns | Level | Notes |
|---|---|---|---|
| `layers()` | string[] | READ | HUD layer ids drawn so far (`minecraft:hotbar`, …). On Fabric, other mods' layers appear only once seen (after a `hide`) |
| `hidden()` | string[] | READ | Layers hidden right now |
| `hide(layer: string)` | boolean | **WRITE** | Hides a vanilla or mod HUD layer. It comes back by itself when this screen closes. Returns `false` and hides nothing if the layer was never drawn and the loader does not know it (for example a mod that is not installed). Bad id: `TypeError` |
| `show(layer: string)` | — | **WRITE** | Shows a layer hidden with `hide` |
| `bossbars()` | BossBar[] | READ | `{name, nameSpans, progress, color, overlay}`; `progress` 0–1; `color` `pink`/`blue`/`red`/`green`/`yellow`/`purple`/`white`; `overlay` `progress`/`notched_6`/`notched_10`/`notched_12`/`notched_20` |
| `sidebar()` | Sidebar \| null | READ | `{title, titleSpans, entries: [{name, nameSpans, score}]}`, up to 15 lines, highest score first. `null` if none or outside a world |
| `tabList()` | TabListEntry[] | READ | `{name, displayName, latency, gameMode}`. Empty outside a server |
| `hotbar()` | `{selected, slots}` \| null | READ | `selected` 0–8, `slots` 9 ItemInfo or `null`. `null` outside a world |
| `title()` | `{title, subtitle}` \| null | READ | The title on screen as spans (`subtitle` may be `null`) |
| `actionbar()` | Span[] \| null | READ | The action bar message |

| Event | Payload |
|---|---|
| `title` | `{title, subtitle}`, or `null` when it disappears |
| `actionbar` | Span[], or `null` when it disappears |

Checked every tick. Layer ids include `minecraft:hotbar`, `health_bar`, `food_bar`, `armor_bar`, `experience_level`, `crosshair`, `chat`, `boss_bar`, `scoreboard`.
A HUD document can also hide layers without a script: `<hud hide="minecraft:health_bar, minecraft:food_bar">` ([HUD](HUD)).

## uiux:chat

WRITE.

| Function | Returns | Level | Notes |
|---|---|---|---|
| `history(limit?: number)` | ChatMessage[] | WRITE | Received messages, newest first. `limit` 1–500 (default 100) |
| `sent()` | string[] | WRITE | What the player sent (the up/down arrow history) |
| `send(text: string)` | — | WRITE | Sends chat (up to 256 characters; empty text is ignored). Text starting with `/` is a command and must pass the document's command allow-list (`[scripting] commands`) and the same limits as `mc.command` (8 per call; in game a burst of 8, then one every 2 seconds), otherwise `NotAllowedError` / `QuotaExceededError`. Plain chat allows a burst of 5, then one every 2 seconds, otherwise `NotAllowedError`. Both counts are shared by all screens and HUDs and keep the player below the vanilla spam kick (10 in a burst for non-ops). Control characters and `§` are refused with `NotAllowedError`. Not connected: `InvalidStateError` |
| `suggest(text: string, cursor?: number)` | `Promise<Suggestion[]>` | WRITE | Command completion: `{text, start, end, tooltip}` (replace `start` to `end`). `cursor` defaults to the end. Empty unless the text starts with `/` and you are connected (up to 100) |
| `draft()` | string | WRITE | The text a replaced chat screen opened with (`'/'` when opened with the `/` key), or `''` |

**ChatMessage**: `{text, spans, json}` — plain text, spans, and the raw JSON text component for `<rich-text json>` (or `null`).

| Event | Payload |
|---|---|
| `message` | A new ChatMessage (several arrive oldest first, up to 50 per tick) |

## uiux:advancements

READ. Only what the server has sent is visible; hidden advancements stay out until earned.

| Function | Returns | Level | Notes |
|---|---|---|---|
| `tabs()` | Advancement[] | READ | The tabs (root advancements). Empty outside a server |
| `tree(tab: string)` | Advancement[] | READ | The advancements of one tab, top to bottom, parents before children (up to 2,000). Unknown tab: `TypeError` |

**Advancement**: `{id, parent, depth, title, description, icon, frame, done, percent, progressText}` — `parent` is `null` for a root, `depth` 0 at the root,
`icon` an ItemInfo, `frame` `task`/`goal`/`challenge`, `percent` 0–1, `progressText` like `"3/10"` or `null`. No events.

## uiux:display

READ, with `show` and the display's `move`/`set`/`close` WRITE. Places a screen in the world, like a vanilla `text_display` that shows UIML. Displays are visual only: no clicks, no collision, no sound ([Displays in the world](Java-API#displays-in-the-world)).

```js
const display = require('uiux:display');
const sign = display.show('./sign.uiml', {x: 10.5, y: 65, z: -3.5, data: {price: 120}});
sign.set('price', 130);          // sign.uiml shows it with {price}
```

| Member | Returns | Level | Notes |
|---|---|---|---|
| `show(screen: string, options)` | Display | **WRITE** | `screen` is a screen id (`mypack:sign`) or a path from this document (`./sign.uiml`). Up to 64 per document, then `QuotaExceededError`. Outside a world, or from a script inside a display: `InvalidStateError`. Bad options: `TypeError` |
| `self` | object \| null | READ | For a script inside a display: `{screen, width, height, x, y, z, dimension, distance, visible, entity}`. `null` if this document is not in a display. If several displays share the document, the nearest one |

**Options** of `show`. Give `x`, `y` and `z`, or `entity`, but not both.

| Option | Default | Notes |
|---|---|---|
| `x`, `y`, `z` | — | Where the middle of the bottom edge goes |
| `entity` | — | Follow this entity: a UUID or a player name. The display closes when the entity is gone from this client |
| `offset` | `{x: 0, y: 0, z: 0}` | Distance from the entity's feet, in blocks |
| `yaw`, `pitch` | towards the player | Degrees. Only the front is drawn. Without `yaw` the display faces the player as they stand when it is placed |
| `dimension` | the current one | Dimension id. The display is only seen there |
| `width`, `height` | `160`, `90` | Document size, 1–1024. 40 pixels are one block |
| `billboard` | `fixed` | `fixed`, `vertical`, `horizontal` or `center`, as in vanilla |
| `viewRange` | `64` | How far away it is still seen, in blocks |
| `fullBright` | `false` | Ignore the light around it |
| `params` | `{}` | Open params: strings, numbers and booleans. Read with `{params.name}` |
| `data` | — | Values for this display only. They become `document.data` in its document: `{name}` |

**Display**

| Member | Notes |
|---|---|
| `move({x, y, z, yaw, pitch, dimension})` | Moves it. What you leave out stays as it is. A display that followed an entity stops there |
| `set(name, value)`, `set({name: value})` | Changes `document.data` of its document. Only if `show` got `data` (`{}` is enough), otherwise `InvalidStateError` |
| `close()` | Removes it |
| `closed` | `true` after `close()`, after leaving the world, and when the entity to follow does not exist or is gone |
| `screen` | What you passed to `show` |

After a display has closed, `move`, `set` and `close` do nothing.

Inside the display, read `self` in a timer rather than at the top level. Like other calls that ask the game, it throws `TimeoutError` if the game freezes for more than 250 ms, and at the top level that would stop the script:

```js
setInterval(() => {
  const me = display.self;
  if (me) document.getElementById('distance').setAttribute('text', me.distance.toFixed(1));
}, 500);
```

- A display closes together with the document that placed it. To keep one after a screen closes, place it from a [HUD](HUD) document.
- `show` does not wait. If the entity is not found, the document gets a warning and `closed` becomes `true`. If the screen can't be read, the display shows the error.
- Displays without `data` share one document when screen, size and `params` are the same, so many copies cost little. Prefer that when they all show the same thing.
- At most 8 display documents run scripts at once ([`[displays]`](Configuration#displays)).
- Editing a file of the pack reloads the document that placed the displays, so they close and its script starts again.
- If a script is rebuilt after running into the statement limit, the displays it had placed are removed. Top-level code runs again, `onInit` does not.

A HUD document stays when you change worlds, but its displays close. To keep one in place, check it with a top-level timer:

```js
const display = require('uiux:display');
const player = require('uiux:player');
let sign = null;
setInterval(() => {
  if (player.info && (!sign || sign.closed)) sign = display.show('./sign.uiml', {x: 10.5, y: 65, z: -3.5, yaw: 180});
}, 1000);
```

## Modules added by mods

Another mod can register its own module from Java with `UiApi.registerScriptModule(...)`; scripts then `require('mymod:shop')` like a built-in one.

- The `uiux:` namespace is reserved for built-in modules.
- A module declares its level (`READ`/`WRITE`) and may mark single functions WRITE; the permission rules above and `[scripting] modules` apply as for built-in modules.
- Only plain data (null, booleans, numbers, strings, and maps/lists of those) crosses between Java and JavaScript; slow calls return a `Promise`.
- A module can supply a JavaScript wrapper to shape its exports; without one, each declared function becomes a method of the same name, plus the event methods.

Details and a full example are on [Java API](Java-API).

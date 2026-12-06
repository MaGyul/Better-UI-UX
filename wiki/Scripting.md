**English** · [한국어](Scripting-ko)

# Scripting

Screens can carry JavaScript that reads and changes the document through a **browser-style DOM API** (`document`, `Element`, `addEventListener` …).
Scripts run in a sandbox: they can read and write the document, handle events, use timers and storage, and run Minecraft commands you allowed — nothing else.
Game data and actions (player, chat, options, world list …) come from built-in modules loaded with `require('uiux:...')`, listed on [Script Modules](Script-Modules).
A 3D virtual world for scripts is on [MC Viewer](MC-Viewer).

`/uiux open scripting` opens a demo screen.

## Turning it on

Scripting is **off by default**. Turn it on only for UI you trust:

```toml
# config/better-uiux/config.toml
[scripting]
enabled = true
commands = "say"          # first words of the commands scripts may run (comma-separated). Empty = every command refused (default)
modules = "*"             # built-in modules scripts may require; see Script Modules
defaultHoldMillis = 250   # how long a cancellable event's default action waits for listeners (ms, 0–5000)
maxWorkers = 4            # Workers one document may run at once (0 = no Workers, up to 64)
# Only for documents that contain <mc-viewer> (out-of-range values are clamped):
maxCallMillis = 1500      # time limit of one call (ms, 100–30000)
maxStatements = 5000000   # statement limit of one call (10000–100000000)
maxHostCalls = 200000     # mcv calls allowed in one call (100–5000000)

[scripting.storage]
maxBytes       = 5242880  # size limit of each pack's storage file (bytes, 4096–268435456)
globalMaxBytes = 5242880  # size limit of the globalStorage file (same range)
maxEntries     = 10000    # entries per storage (1–1000000)
debounceMillis = 1000     # save once nothing changed for this long (100–60000)
maxWaitMillis  = 5000     # but save at the latest this long after the first change (debounceMillis–600000)
```

Only `enabled`, `commands` and `modules` are in the default file; add the others when you need them.

**The runtime is a separate jar.** The JavaScript engine (GraalJS) ships as `better-uiux-script-graal-<version>.jar` (mod id `better_uiux_script`), next to the mod in `mods/`
([Installation](Installation#download)). Without it, `<script>` is ignored with a warning, and a [replaced vanilla screen](Replacing-Vanilla-Screens) that needs scripts stays vanilla.

Which screens run scripts:

| Screen | Runs scripts when |
|---|---|
| Screens you open (`/uiux open`, mods) and [HUD](HUD) documents | `[scripting] enabled = true` |
| Replacement screens from `[screens] packs` | Always (you chose those packs); `commands` still applies |
| Screens a server opened | You allowed **that server's** scripts in the prompt shown when joining ([Server Sync](Server-Sync)); `enabled` doesn't matter. Only READ modules are available ([Script Modules](Script-Modules#permissions)) |

The engine takes 1–2 seconds to start, so it warms up in the background at game start. A screen opens at once; a script button pressed before the
script is ready only shows a "preparing" warning.

## Attaching scripts

```xml
<screen>
  <script src="shop.uijs"/>
  <slider id="volume" onChange="script:volume"/>
  <textfield id="name"/>
  <label id="status"/>
  <button id="buy" text="Buy" onClick="script:buy"/>
</screen>
```

- `<script src>` loads a file; code can also go directly inside `<script>`. In a pack, `src` follows the pack path rules
  (`assets/js/shop.uijs`, `../js/x.uijs`, `/assets/js/x.uijs` — [UI Packs](UI-Packs#paths-inside-a-pack)). A loose screen in `config/better-uiux/ui/`
  reads `src` from that folder (then from the built-in resources).
- All `<script>` elements of a document run **in order in one global scope**: top-level functions and variables of one script are visible to the others.
- An event attribute whose value is `script:name` (`onClick`, `onChange`, `onSubmit`, `onPress` — [UIML Reference](UIML-Reference#events-and-actions))
  calls the global function `name` as `fn.call(element, event)`: `this` is the element, `event.type` is `'action'`. The editor's event fields autocomplete script functions.
- `function onInit()` (optional) runs once after the top-level code. Then `DOMContentLoaded` and `load` fire on `window`.
- Hot reload or a changed document restarts the scripts from scratch. Scripts don't run on the [In-Game Editor](In-Game-Editor) canvas (it edits a copy of the structure). The scripts of the screen you opened the editor from keep running while the editor is open.

```js
function onInit() {                                // once, after the top-level code
  document.getElementById('buy').addEventListener('click', async (e) => {
    if (!(await canBuy())) await e.cancel();       // stop the default action (the onClick action)
  });
}

function buy(event) {                              // onClick="script:buy"
  document.querySelector('#status').textContent = document.getElementById('name').value + ' bought';
  document.documentElement.style.setProperty('--accent', '#55FF55FF');
  mc.command('say hi');                            // needs "say" in [scripting] commands
}
```

## Editing in VS Code

The game writes TypeScript declarations for the whole script API to `config/better-uiux/types/` (DOM, globals, built-in and mod modules,
item/block/sound/entity ids of your game, style properties, translation keys) and a `jsconfig.json` into `config/better-uiux/ui/` and folder packs.
VS Code then autocompletes `document`, `mc`, `require('uiux:player')` … and flags unknown functions and properties.
They are written after the game has loaded (with `[editor] types = "auto"`, only while hot reload or the editor is on) and at any time with `/uiux types`.

Plain VS Code checks only `.js` files; install the [VS Code Extension](VS-Code-Extension) to get the same for `.uijs`, plus live connection to the game.
Hook functions like `onInit` are not declared globally — your script defines them.

## DOM API

Scripts read and write **the live document, synchronously**: a value you write reads back at once, and the same node is always the same object (`===`).
The document lives on the Java side; scripts can call only the methods listed here.

**`document`**: `documentElement` (= `body`, the root element), `getElementById`, `querySelector` / `querySelectorAll` (static list),
`getElementsByClassName` / `getElementsByTagName` (live), `createElement`, `createTextNode`, `createDocumentFragment`, `activeElement`, `children`,
`hasFocus()`, `normalize()`, `data` ([below](#documentdata)), `toast(text, options)` ([toasts](Built-in-Tags#toasts)), and event listeners.

**Element**

| Group | API |
|---|---|
| Tree | `parentElement` `parentNode` `children` (elements, live) `childNodes` (with text nodes, live) `firstChild` `lastChild` `nextSibling` `previousSibling` `firstElementChild` `lastElementChild` `nextElementSibling` `previousElementSibling` `childElementCount` `hasChildNodes()` `contains()` `isConnected` `getRootNode()` `compareDocumentPosition()` `isSameNode()` `isEqualNode()` |
| Changing | `appendChild` `insertBefore` `removeChild` `replaceChild` `append` `prepend` `before` `after` `replaceWith` `replaceChildren` `remove` `cloneNode(deep)` `normalize()` — a string argument (`append('text')`) becomes a text node |
| UIML | `innerHTML` / `outerHTML` (read and write) `insertAdjacentHTML(where, xml)` `insertAdjacentElement` — aliases `innerUIML` `outerUIML` `insertAdjacentUIML` |
| Attributes | `getAttribute` `setAttribute` `removeAttribute` `hasAttribute` `hasAttributes` `toggleAttribute` `getAttributeNames` `attributes` (a copy) `id` `className` `classList` `dataset` `title` |
| Text | `textContent` / `innerText`: reads the `text` attribute if present, otherwise the joined text of the children. Writing makes the children one text node and removes `text` |
| Style | `style.color = …`, `style.setProperty('--x', v)`, `style.removeProperty`, `style.cssText`, `getComputedStyle(el)` (read-only) |
| Queries | `querySelector` `querySelectorAll` `matches` `closest` `getElementsByClassName` `getElementsByTagName` |
| Layout | `getBoundingClientRect()` `getClientRects()` `offsetLeft/Top/Width/Height` `offsetParent` `clientWidth/Height` — lays the screen out on the spot if needed. `scrollIntoView()` does nothing yet |
| Inputs | `value` `checked` `disabled` `hidden` `focus()` `blur()` `click()` |
| Popover | `showPopover()` `hidePopover()` `togglePopover()` ([popover](Built-in-Tags#popover)) |
| Events | `addEventListener(type, fn, {capture, once, passive, signal})` `removeEventListener` `dispatchEvent`, handler properties such as `onclick = fn` |

- Selectors use the stylesheet syntax (combinators, attributes, `:nth-child`, `:has`, `:is` …; [UICSS Reference](UICSS-Reference)). An invalid selector throws `SyntaxError`.
- CSS variables are inline styles on the root: `document.documentElement.style.setProperty('--accent', '#55FF55FF')`.
- `window.innerWidth` / `innerHeight` are the screen size in GUI pixels; `devicePixelRatio` is always 1.

**Text nodes.** Text inside an element (`<label>Hello</label>`, `<column>before<label/>after</column>`) is a `Text` node with
`data` / `nodeValue` / `length`, `appendData` `insertData` `deleteData` `replaceData` `substringData`, `splitText(offset)`, `wholeText`,
`before` `after` `replaceWith` `remove`. `new Text('…')` also creates one.

```js
const label = document.getElementById('hp');   // <label id="hp">HP 20</label>
label.firstChild.data = 'HP ' + hp;            // change only the text
label.append(' ⚠');                            // adds another text node
label.normalize();                             // merges neighbouring text nodes
```

- A widget shows its `text` attribute if it has one, otherwise the joined text of **its own child text nodes** (trimmed). Elements between texts are laid out separately (there is no inline flow).
- Unlike a browser, **whitespace-only text in the source (indentation, line breaks) does not become a text node**, so `childNodes` has no blank nodes.

**`innerHTML` takes UIML (XML), not HTML**: close every tag (`<br/>`), write `&` as `&amp;`; HTML entities such as `&nbsp;` don't exist (numeric `&#160;` does).
A malformed fragment throws `SyntaxError`.

**Errors** are thrown as `DOMException` — `e.name` is `SyntaxError`, `NotFoundError`, `HierarchyRequestError`, `InvalidCharacterError`,
`SecurityError` (blocked attribute or element), `QuotaExceededError` (a limit) … Catch them with `try/catch`.

`MutationObserver` (`childList`, `attributes`, `characterData`, `subtree`, `attributeOldValue`, `characterDataOldValue`, `attributeFilter`) receives every change —
by scripts, by widgets and by server sync — at the end of each task.

## Events

Events travel capture → target → bubble (`stopPropagation`, `stopImmediatePropagation`, `composedPath()`, `eventPhase`, `isTrusted`); the path ends with `document` and `window`.
`new Event(...)` / `new CustomEvent(...)` with `dispatchEvent` work too. One target accepts up to 1024 listeners per event type.

| Kind | Events | Main fields |
|---|---|---|
| Pointer | `pointerdown/up/move/over/out/enter/leave` (also as `mouse*`), `click`, `dblclick`, `contextmenu`, `pointercancel` (the button was still held when the screen was left; no `click` follows) | `clientX/Y` `offsetX/Y` `button` `buttons` `shiftKey` `ctrlKey` `altKey` `metaKey` |
| Wheel | `wheel` | `deltaY` (positive when scrolling down) |
| Keyboard | `keydown`, `keyup` (focused element, or the root) | `key` (`"Enter"`, `"a"`, `"ArrowLeft"`) `code` (`"KeyA"`), modifiers |
| Text | `beforeinput` (before text is inserted, cancellable) | `data` `inputType` (`"insertText"`) |
| Values | `input`, `change` (a widget's value changed), `submit` (Enter in a field, or a `<form>` — `event.detail` holds the form values), `reset` | |
| Slots | `slotclick` (a slot filled with `items` was clicked: `index`, `button`, `shift`, `detail`, `item`, `carried`, `setItem()`, `setCarried()`), `slotdrag` (`pickup="true"` slots dragged while holding an item: `indices`, `button`, `carried`, `setCarried()`) | [Built-in Tags](Built-in-Tags#slots-filled-by-a-script-or-java) |
| Focus | `focus`, `blur` (don't bubble), `focusin`, `focusout` | |
| Popover | `toggle` | `newState` (`open` / `closed`) |
| Window | `load`, `DOMContentLoaded`, `storage` | |
| Media | `play`, `pause`, `ended`, `timeupdate` … ([below](#video-and-audio)) | |

> **Replaced container screens.** In a replaced inventory/chest/furnace screen, pointer listeners on `document`, `window` or the root element do not stop vanilla handling. A click on empty space (or on an element that does not take the press itself) goes to vanilla first, so clicking outside the GUI still drops the held item, and mod buttons on the screen still work. Your listeners then receive the same `pointerdown`/`pointerup`/`click` events. Only elements that take the press themselves (widgets, `<button>`/`onClick`, `context-menu`, or an element with its own pointer listener, on itself or an ancestor below the root) keep the click from vanilla. The mouse wheel works the same way: over a scroll area, a widget that takes the wheel or an element with its own `wheel` listener (below the root) the document gets it first; elsewhere vanilla gets it first (turning recipe book pages) and `wheel` listeners on the root, `document` or `window` get it only if vanilla doesn't use it. Mod widgets that other mods add to the screen get clicks before the UIML underneath them ([Container screens](Replacing-Vanilla-Screens#container-screens)).

### Cancelling the default action: `await event.cancel()`

The render thread never waits for a script. Instead, for a **cancellable event that has a non-passive listener**, the default action is held back until
the listeners — including the Promises they return — finish; then it runs, unless a listener called `cancel()`. After `defaultHoldMillis` (250 ms by default) it runs anyway.

```js
btn.addEventListener('click', async (e) => {
  const ok = await askServer();             // the default action waits (within the time limit)
  if (!ok) {
    const canceled = await e.cancel();      // true = stopped; false = already ran, not cancellable, or a passive listener
  }
});
```

| Event | Default action it can stop |
|---|---|
| `click` | The button's `onClick` action, toggling a checkbox/radio, the widget's release |
| `pointerdown` | Pressing the widget (e.g. starting a slider drag) and moving focus |
| `keydown` | The widget's key handling (Enter/Space press, text editing, Tab). Esc cannot be stopped |
| `beforeinput` | Inserting text |
| `wheel` | Scrolling |
| `submit` | The `onSubmit` action |

- Held actions run in the order they came in, so fast typing never gets reordered.
- `preventDefault()` does the same as `cancel()` without waiting for the result. A handler property (`el.onclick = …`) that returns `false` cancels too.
- `el.click()` sends a synthetic click (`isTrusted = false`) and performs the default action if nothing cancelled it. It does not press an inventory slot
  (`<item-slot>`, `<item-grid>`); use [`uiux:inventory`](Script-Modules#uiuxinventory) `click` for that.

## Video and audio

`<video>` and `<audio>` elements ([Images, Video and Audio](Images-Video-Audio)) work like the browser's HTMLMediaElement.

```js
const bgm = document.getElementById('bgm');          // <audio id="bgm" src="file:bgm.ogg" loop=""/>
bgm.addEventListener('canplay', () => bgm.play());
bgm.volume = 0.4;
document.getElementById('skip').onclick = () => { bgm.currentTime = 30; };
bgm.addEventListener('timeupdate', () => { bar.style.width = (bgm.currentTime / bgm.duration * 100) + '%'; });
bgm.play().catch((e) => console.warn(e.name, e.message));   // NotSupportedError: the file can't be opened (format, FFmpeg needed …)
```

| Group | API |
|---|---|
| Methods | `play()` (Promise; rejects with `NotSupportedError` if the file can't be opened) `pause()` `canPlayType(type)` (`'maybe'` or `''`) |
| State (read-only) | `paused` `ended` `duration` (seconds, `NaN` if unknown) `readyState` (0 = not yet, 4 = playable) `error` (`{code: 4, message}` or `null`) |
| Time | `currentTime` (seconds; writing seeks. `NaN`/infinity throws `TypeError`) |
| Attribute-backed | `muted` `volume` (0–1, otherwise `IndexSizeError`) `playbackRate` (default 1, clamped to 0.25–4; 0 or less is `NotSupportedError`) `preservesPitch` (default `true`) `loop` `autoplay` `controls` `src` `poster` — they read and write the element's attributes, so they match the control bar |

- **Events** (they don't bubble): `loadedmetadata` → `canplay` (opened), `play`, `pause`, `ended`, `seeked` (followed by `timeupdate`), `timeupdate` (every 0.25 s while playing),
  `volumechange`, `ratechange`, `error`, `fullscreenchange` (video). Handler properties work too: `onplay onpause onended ontimeupdate onloadedmetadata oncanplay onseeked onvolumechange onratechange`.
- No event is lost if the file opens before the script is ready: events are queued and delivered in order after the top-level code has run.
- Playback runs on the render thread, but its state is visible at once: `el.play(); el.paused === false`, `el.currentTime = 5; el.currentTime === 5`.
- Without the attributes, `<video>` is `muted`, `loop` and `autoplay`; `<audio>` is none of them.
- Writing `src`/`poster` follows the [protection rules](#limits-and-security). Besides game texture ids and sprites, a script may set a path in the document's UI pack
  (relative to the document, like `el.src = 'next.ogg'`, or `/media/a.ogg` from the pack root) or `file:<name>` (from `config/better-uiux/images/`).
  Network addresses (`https://`, `//host`), other packs' addresses and bindings throw `SecurityError`. Scripts of a screen opened by a server may use pack paths
  only (`file:` throws `SecurityError` too). Changing `src` starts a new player for that element.
- Not available: `buffered`, `played`, `seekable`, `textTracks`, `load()`, `new Audio()` (use `document.createElement('audio')`). There is no autoplay restriction.

## Timers and async

Shaped like Node's timers: `setTimeout(fn, ms, ...args)`, `setInterval`, `setImmediate`, `clearTimeout` / `clearInterval` / `clearImmediate`.
The returned `Timeout` has `ref()` `unref()` `hasRef()` `refresh()` `close()`, converts to its numeric id (`clearTimeout(+t)`), and supports `using` (`Symbol.dispose`).

- `requestAnimationFrame(fn)` / `cancelAnimationFrame` run each time the screen is drawn; `await nextFrame()` waits for the next frame.
- Promises, `async`/`await` and `queueMicrotask` work as usual.
- Timers use the document clock: minimum interval 1 ms, at most 1024 timers (and 1024 animation frames) at a time.

## Storage

```js
storage.visits = (storage.visits ?? 0) + 1;    // numbers stay numbers (no string conversion as in browsers)
storage.setItem('best', 12345678901234567890n);
globalStorage.theme = 'dark';                  // shared by every UI
if (worldStorage) worldStorage.home = 'base';  // this pack, this world only (null outside a world)
window.addEventListener('storage', (e) => console.log(e.key, e.oldValue, e.newValue));   // another screen changed it
```

`storage` (also `localStorage`) belongs to the UI pack; `globalStorage` is shared by all UI. Both survive restarts.
`worldStorage` belongs to the UI pack **and the world**: each world (singleplayer save, or multiplayer server) has its own.

- `worldStorage` is `null` outside a world (title screen, menus before joining). Entering or leaving a world sends `storage` to open documents
  with `key === null` and `e.storageArea === worldStorage`, so a HUD that stays open can read its values again. A `worldStorage` object kept from an
  earlier world throws `InvalidStateError` once you have left it.

- Values are **JS primitives** only: strings, numbers (`NaN`, `±Infinity`, `-0` included), booleans, `null`, `undefined`, `bigint`. They come back with the same type. Objects and functions throw `TypeError` — use `JSON.stringify` for objects.
- Methods: `getItem` `setItem` `removeItem` `clear` `key(i)` `length` `has(key)` `keys()`, plus `bytesUsed` `bytesLimit` `persistent`. Property access works as well (`storage.x = 1`, `delete storage.x`, `'x' in storage`). `getItem` returns `null` for a missing key; use `has()` to tell it from a stored `null`.
- A script can't choose the file; it follows where the UI came from:

| UI | `storage` | `globalStorage` |
|---|---|---|
| Folder pack | `<pack folder>/storage.uidat` | `config/better-uiux/storage.uidat` |
| `config/better-uiux/ui` | `config/better-uiux/ui/storage.uidat` | same |
| Built-in screens | `config/better-uiux/storage/builtin.uidat` | same |
| Zip or mod pack | `config/better-uiux/storage/<pack id>.uidat` | same |
| Pack sent by a server | `config/better-uiux/storage/server/<server>/<pack id>.uidat` | `…/storage/server/<server>/global.uidat` (per server) |

| World | `worldStorage` |
|---|---|
| Singleplayer (also when you open it to LAN) | `<save folder>/better-uiux/<pack id>.uidat` — copied and backed up with the world |
| Multiplayer | `config/better-uiux/storage/world/<server>/<pack id>.uidat` |
| Pack sent by a server | `<save folder>/better-uiux/server/<pack id>.uidat`, or `…/storage/server/<server>/world/<pack id>.uidat` |

So a UI someone else sent can't read your local UI's data. In `<pack id>` the `:` becomes `_` (`packs:shop` → `packs_shop.uidat`).
`worldStorage` uses the same limits as `storage`. Java reads and writes the same file with `doc.worldData()` ([Java API](Java-API#world-storage)).

- Data is kept in memory and written with a **debounce plus maximum wait** (`[scripting.storage]`). Closing the screen, leaving a world or a server and quitting the game write immediately.
- `.uidat` is a binary format with a CRC32C checksum. It is written to a temporary file, flushed and swapped in, keeping the previous file as `.bak`.
  A damaged file is restored from `.bak`; if both are damaged it is moved to `.broken-<time>` and the storage starts empty (with a warning).
- Size limits count real file bytes. Going over throws `QuotaExceededError` and leaves the data unchanged. Lowering a limit still loads existing files; only writes that grow them are refused.
- `storage.uidat` is not a pack file: hot reload, pack upload, server publishing and `require()` skip it. Workers have no storage.

## document.data

Scripts feed values into the document's `{name}` bindings, so text and progress bars change without touching the DOM.
The full binding syntax is in [UIML Reference](UIML-Reference#value-bindings).

```xml
<screen>
  <script src="quests.uijs"/>
  <label text="Coins {coins} · first quest {quests.0.name} ({quests.length})"/>
  <progress value="{quests.0.progress}" max="100"/>
</screen>
```

```js
document.data.coins = 120;
document.data.quests = [{ id: 1, name: 'Chop wood', progress: 40 }];
document.data.set('shop.open', true);      // a name containing dots
document.data.get('coins');                // 120
document.data.has('coins');                // true
document.data.keys();                      // ['coins', 'quests', 'shop.open']
delete document.data.coins;                // {coins} shows as written again
```

- Values are sent as JSON (no functions or `undefined`; at most 256 KB of JSON per value). Names use `letters digits _ . -`, up to 128 characters.
- Reading returns a **frozen copy**: changing it in place (`document.data.quests.push(...)`) throws `TypeError`. Assign a new value instead (`document.data.quests = [...old, item]`).
  Every read fetches the current value, so reading very large values often has a cost.
- A name already used by a built-in or mod value (`player.health`, `server.*`, `UiApi.registerDataSource`) is not replaced: `set` returns `false` with one warning, so scripts can't fake HUD values.
- Values belong to the document and are gone when it closes or reloads; keep lasting values in `storage`.
- With a two-way binding (`<textfield value="{=draft}"/>`) the user's edits appear in `document.data.draft`. There is no change event on `document.data`; listen to the input's `change` event.

## Modules and workers

```js
const math = require('./lib/math.js');   // a file in the pack (.js .cjs .uijs .json)
const greet = require('greet');          // node_modules/greet inside the pack
const player = require('uiux:player');   // namespace:name = a built-in module

const w = new Worker('worker.js');       // or new Worker('onmessage = …', {type: 'string'}), or new Worker(() => { … })
w.onmessage = (e) => console.log(e.data);
w.postMessage(21);
```

**Pack files.** `require` reads only through a read-only file system limited to the pack. Paths leaving the pack (`..`, absolute paths), Node core modules (`fs` …),
files over 1 MB and more than 256 modules are refused.

- Relative paths resolve like browser modules: inside `<script src="assets/js/page.uijs">` from **that file's folder** (`assets/js/`), in an inline `<script>` from the
  document's folder, inside a required module from that module's folder. A `require` called later from a function (`onInit`, an event handler) still resolves from the file the function is written in.
  Script files themselves still run as classic scripts — their top-level functions are global, which is how `script:fn` and `onInit` find them.
- Like Node: omitted extensions (`.js .cjs .uijs .json`), a folder's `package.json` `main` / `index.js`, `node_modules` in parent folders, cyclic requires, `require.resolve`.

**Built-in modules** (`require('uiux:player')`, `uiux:chat`, `uiux:options` …) expose game state and actions per screen instead of as globals, with READ/WRITE permissions
and the `[scripting] modules` filter. All of them are documented on [Script Modules](Script-Modules).

**Workers** run code on another thread. A document may run `[scripting] maxWorkers` (default 4) at once; more throws `QuotaExceededError`.
A worker has no `document`, storage or built-in modules — only `postMessage`, `onmessage` / `addEventListener('message')` and `self`. `terminate()` stops it; closing the document ends all of them.

## Built-ins

What GraalJS provides is available as is: `console.*` (`log` `info` `debug` `warn` `error` `trace` `dir` `assert` `count` `group` `time` …; `warn`/`error` also show as an on-screen warning) and `print`,
Promises, `Proxy`, `Reflect`, `WeakRef`, `Intl`, iterator helpers, `performance.now()`, `TextEncoder` / `TextDecoder`, `crypto.getRandomValues` / `randomUUID`,
`DisposableStack` / `using`, the regex `v` flag, class fields, `global`.

Added by Better UI/UX:

| Global | What it does |
|---|---|
| `i18n.t(key, ...args)` | A translated string of the current language; `%s` placeholders take the arguments; an unknown key returns the key ([Translations](Translations)) |
| `mc.command(line)` | Runs a command as the player (without `/`). Its first word must be in `[scripting] commands` |
| `structuredClone(v)` | Deep copy of JSON-like values, `Date`, `RegExp`, `Map`, `Set` and typed arrays (functions and symbols throw `DataCloneError`) |
| `queueMicrotask`, `MutationObserver`, `AbortController` / `AbortSignal` (`abort()`, `timeout()`) | As in browsers |
| `document.toast(text, {type, duration})` | A short notice at the top right ([toasts](Built-in-Tags#toasts)) |

Unhandled Promise rejections and uncaught errors in handlers and timers appear in the [Error Overlay](Error-Overlay) with file, line, code frame and JS stack.

## Limits and security

> **Note for pack and modpack authors:** scripts run in a sandbox without access to files, the network or game internals,
> but the JavaScript runtime (GraalVM Community) **cannot limit memory use**. A malicious script can use a lot of memory,
> so enable scripting **only for UI packs you trust** (it is off by default).

- **Sandbox**: no Java class lookup, no disk access (except pack-only `require`), no network, processes or environment variables. The only Java methods
  a script can reach are the document API bridge; reflection such as `getClass` is not visible. `eval` and `new Function` throw `EvalError`.
- **Protection rules** (for attributes, `style`, inline styles and UIML fragments alike):
  - The `template` attribute can't be changed.
  - Address attributes (`src`, `poster`, `<link href>`, `<import src>`) accept only game texture ids (`minecraft:textures/...`) and GUI sprites (`sprite:...`). File, network and pack addresses can only be written in the document itself. Exception: `src` and `poster` of `<video>`/`<audio>`, and `src` of `<image>`, also accept paths in the document's pack and `file:<name>` (`file:` not on screens opened by a server); network addresses stay refused ([Video and audio](#video-and-audio)).
  - Event and action attributes (`onClick`, `onChange`, `onSubmit`, `onPress` ...) accept only `script:` values.
  - Images in styles (`url()`, `minecraft()`, `sprite()`) written by a script, in any property including `--variables`, accept only game texture ids and sprites. Relative `url("a.png")` is refused.
  - Data bindings: a script can bind only plain attributes (`value`, `checked`, `text` ..., `data-*`, `aria-*`) with `bind:name` or `{=path}`. Address and event attributes, `style`, and CSS-property attributes can't be bound. `style:prop` / `style.prop` from a script must be a fixed value (no `{path}`). `class:name` bindings are fine. To set a style from data, have the script write `element.style` instead.
  - `<script>`, `<include>`, `<use>`, `<template>`, `<link>` and the directives (`<for>`, `<if>`, `<list>` …) can't be created or inserted; the root can't be removed or moved.
  - Breaking a rule throws `DOMException` (`SecurityError`).
- **Commands** are refused unless the player or modpack allow-lists their first word. At most 8 per call and, in game, a burst of 8, then one every 2 seconds (shared by all open screens and HUDs). 256 characters per line, no control characters and no `§` (the server would disconnect the player).
- **Chat** sent with `uiux:chat` `send` allows a burst of 5, then one every 2 seconds, shared by all open screens and HUDs. Control characters and `§` are refused.
  Both limits keep the player below the vanilla spam kick (10 in a burst for non-ops).
- **Limits per call** (one event, timer or `onInit`):

| Limit | Value |
|---|---|
| Statements / time | 500,000 / 300 ms per call; loading the scripts and the first `onInit` get 1.5 s, since the interpreter is slower the first time through code (documents with `<mc-viewer>`: `maxStatements` / `maxCallMillis`) |
| String length | 1,000,000 |
| Document changes | 20,000 |
| Text of one attribute or text node | 16,384 characters |
| UIML fragment | 256 KB, 5,000 nodes |
| Tree depth | 128 elements (inserting deeper throws `QuotaExceededError`) |
| Console | 500 lines |

  Going over stops that call or throws `QuotaExceededError`, and a short warning appears. After the **time** limit the script state stays as the call left it
  (a half-finished update can remain). After the **statement** limit the script files are run again from scratch, so all script state is reset;
  `onInit` is not run again, so listeners and timers added there are not restored. A script file that fails while being run again is reported and the others still load.
- **Run to completion**: scripts run on their own thread, but while one task runs, input is queued and the screen is not laid out again,
  so user input and widgets never change values under a running script (as in browsers). Drawing continues with the previous layout; changes appear on the next frame after the task ends.

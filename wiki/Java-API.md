**English** · [한국어](Java-API-ko)

# Java API

This page is for mod developers who want to use Better UI/UX from their own Fabric or NeoForge mod: ship screens, open them,
answer button clicks, feed values to documents, add tags and script modules, and drive screens from the server.

The API is plain static Java with no loader-specific types. The main entry points:

| Class | Side | What for |
|---|---|---|
| `dev.magyul.betteruiux.mc26.UiApi` | Client | Open screens, register actions, widgets, filters, data sources, script modules, document hooks |
| `dev.magyul.betteruiux.core.doc.UiDocument`, `UiElement`, `UiEvent` | Client | A loaded document: bindings, queries, attributes, events, toasts, forms |
| `dev.magyul.betteruiux.core.script.api.ScriptModule`, `ModuleContext` | Client | Modules that scripts load with `require('mymod:name')` |
| `dev.magyul.betteruiux.mc26.sync.ServerSync`, `core.sync.ActionSchema` | Server | Open screens for a player, set per-player values, receive button actions |
| `dev.magyul.betteruiux.core.i18n.I18n` | Both | Translate strings |

The mod is at version 0.1 and the API is not frozen yet: names may still change between releases.
Methods not listed here (for example `UiApi.init`, the `*Command` methods, `ServerSync.onJoin`/`tick`, `UiApi.fireOpened`) are called by
Better UI/UX's own loader glue; don't call them from your mod.

## Depending on Better UI/UX

There is **no Maven artifact** yet. Compile against local jars:

1. Build the repository (`./gradlew build`), or take the loader jar from a release.
2. Copy into your project's `libs/`:
   - the loader jar (`fabric/build/libs/fabric-<version>.jar` or `neoforge/build/libs/neoforge-<version>.jar`) — it holds `UiApi` and `ServerSync`;
   - `core/build/libs/core-<version>.jar` and `api/build/libs/api-<version>.jar` — the document model and the drawing interface.
     The NeoForge jar already contains the `core` and `api` classes; the Fabric jar carries `core` and `api` as nested jars, which the compiler does not see.
3. Add them as compile-only dependencies, and put the Better UI/UX mod jar in your dev run's `mods/` folder to run with it.

```kotlin
// build.gradle.kts
dependencies {
    compileOnly(files(
        "libs/better-uiux-fabric-1.0.0-beta.4.jar",   // or the NeoForge jar
        "libs/better-uiux-core-1.0.0-beta.4.jar",
        "libs/better-uiux-api-1.0.0-beta.4.jar",
    ))
}
```

Declare the dependency in your mod metadata. The mod id is `better_uiux`.

```json
// fabric.mod.json
"depends": { "better_uiux": "*" }
```

```toml
# META-INF/neoforge.mods.toml
[[dependencies.mymod]]
modId = "better_uiux"
type = "required"      # or "optional"
versionRange = "*"
ordering = "NONE"
side = "BOTH"
```

- **Optional integration**: use `"suggests"` on Fabric / `type = "optional"` on NeoForge, check `FabricLoader.getInstance().isModLoaded("better_uiux")`
  or `ModList.get().isLoaded("better_uiux")`, and keep every reference to Better UI/UX classes in a separate class that is only loaded after that check.
- **Client and server**: `UiApi` touches client classes. Call it only from client code (a Fabric `client` entrypoint, NeoForge `Dist.CLIENT`).
  `ServerSync` is safe on a dedicated server and on the integrated server.
- Scripts need the separate script runtime jar ([Installation](Installation)). Everything on this page except script modules works without it.

## Shipping packs and opening screens

Put a UI pack in your mod's resources at `src/main/resources/uiux/<folder>/` (with a `manifest.json`); it loads as `<modid>:<folder>`.
Layout, manifest and paths are on [UI Packs](UI-Packs#shipping-a-pack-from-a-mod). A server that has your mod also offers its packs to clients
that don't have them ([Server Sync](Server-Sync)).

```java
UiApi.open("mymod:shop");                    // the manifest's entry (index.uiml by default)
UiApi.open("mymod:shop/pages/buy");          // a screen in the pack (.uiml may be left out)
UiApi.edit("mymod:shop");                    // open it with the in-game editor (if [editor] enabled)
UiApi.editor();                              // the editor with no screen open
```

| Method | What it does |
|---|---|
| `open(String id)` | Opens a screen: a pack screen `<ns>:<pack>[/<path>]` or a loose `config/better-uiux/ui/<id>.uiml`. Can be called from any thread; the work runs on the client thread. Throws `IllegalStateException` before Better UI/UX has initialised |
| `edit(String id)`, `editor()` | The same, with the [In-Game Editor](In-Game-Editor) on |
| `current()` | The document of the screen open now, or `null`. This includes replaced container screens (inventory, chest, furnace ...), not only plain UI screens |
| `packs()` | The loaded packs (`UiPack`: `id()`, `kind()`, `manifest()`, `writable()`) |
| `reloadPacks()` | Scans packs again, like `/uiux packs reload`. Returns the warnings |

A missing screen does not throw: the player sees the error screen or a chat message. Packs a server sent (`server:…`) can only be opened by that server.

## Actions

An action is a name a document uses in `onClick`, `onChange` or `onSubmit` ([UIML Reference](UIML-Reference#events-and-actions)).

```java
UiApi.registerAction("mymod:buy", ctx -> {
    UiElement button = ctx.source();               // the element that fired it
    String item = button.attr("arg-item");         // any attribute of that element
    ctx.document().toast("Bought " + item, "success", 2000);
});
```

```xml
<screen title="Shop">
  <button text="Buy a sword" onClick="mymod:buy" arg-item="sword"/>
  <button text="Close" onClick="close"/>
</screen>
```

- `UiActions.Context` is a record: `document()`, `source()`, `action()`, plus `serverUi()` (true when the screen was opened by a server). Handlers run on the client thread.
- Use your mod id as a prefix (`mymod:buy`). Built-in ids (`close`, `hello`, `report`, `better_uiux:…`), `script:…` and `server:…` are taken
  (scripts and [server actions](#server-api)), and so is an id another mod already registered: `registerAction` throws `IllegalArgumentException` instead of replacing the handler.
  `UiActions.unregister(id, handler)` only removes the action when you pass the handler you registered.
- On a screen a server opened, your actions are **not** called unless you allow it: `UiApi.registerAction("mymod:buy", handler, true)`. A blocked action shows a warning in the document.
  The built-in `close` always works. A server can put any `onClick` on its screens, so allow only actions a server may trigger, and check `ctx.serverUi()` where it matters.

## Documents

`onDocumentOpened` runs every time a document is built: opening a screen, a hot reload, a HUD, a replaced vanilla screen, a screen a server opened, the editor.
This is where you attach values and listeners, because a reload builds a new `UiDocument`.

```java
UiApi.onDocumentOpened((id, doc) -> {
    if (!id.equals("mymod:shop/index")) return;
    doc.bind("coins", () -> Wallet.coins());                  // {coins} in the document
    doc.set("shopName", "Village Shop");                      // a constant
    doc.on("#amount", UiEvent.Type.CHANGE, ev -> System.out.println(ev.target().attr("value")));
    doc.query("#title").addClass("open");
});

UiApi.onDocumentClosed((id, doc) -> {                         // the document left the screen
    if (id.equals("mymod:shop/index")) ShopTimers.stop(doc);
});
```

`onDocumentClosed` runs when a document leaves the screen: the screen closes or another screen replaces it, a hot reload swaps in a new document (for the old one),
or a HUD document is reloaded or turned off. Use it to undo what `onDocumentOpened` set up. Opening a child screen (options …) and coming back shows the
same document again; `onDocumentOpened` is not called again then.

Ids are normalised: `mymod:shop` arrives as `mymod:shop/index`. A screen a server opened keeps the id the server sent.
The listener runs on the client thread before the first layout; an exception in it is logged and the other listeners still run.

| `UiDocument` | What it does |
|---|---|
| `bind(name, Supplier<?>)` | A value for `{name}`, read every time the document draws. `List` and `Map` values can be read by path and looped with `<for>` ([UIML Reference](UIML-Reference#value-bindings)) |
| `set(name, value)`, `unbind(name)` | A constant value; remove a value |
| `bindJson(name, Supplier<?>)` | Like `bind`, but text that looks like a JSON array or object is parsed, so paths and `<for>` work on it |
| `query(selector)`, `queryAll(selector)` | Elements by CSS selector (`null` / empty list when nothing matches) |
| `on(selector, type, handler)` | A delegated listener; also matches elements added later. Returns a `Runnable` that removes it |
| `setVariable(name, value)` | Sets a CSS variable (`var(--accent)`) for the whole document |
| `resolveText(text)`, `evaluate(expr)` | Resolve `{t:key}`, `{name}` and expressions with the document's current values |
| `toast(text, type, ms)` | A short notice at the top right; `type` is `info`, `success`, `warn` or `error` |
| `openPopover(el, x, y)`, `closePopover(el)` | Open a `<popover>` next to its `for` element, or at `x, y` when given |
| `formValues(form)`, `submitForm(form)`, `resetForm(form)` | Read, validate and submit, or reset a `<form>` ([Built-in Tags](Built-in-Tags#form)) |
| `focus(el)`, `focusedElement()`, `activate(el)` | Move focus; press an element as if clicked |
| `narration(el)`, `setNarrator(consumer)` | What the narrator reads for an element; where narration goes |
| `close()` | Close the screen |

`UiEvent.Type` is `CLICK`, `PRESS`, `RELEASE`, `HOVER_ENTER`, `HOVER_LEAVE`, `CHANGE` or `SLOT_CLICK` (a slot filled with `items` was clicked,
[Built-in Tags](Built-in-Tags#slots-filled-by-a-script-or-java)). A `UiEvent` has `target()`, `currentTarget()`, `x()`, `y()`,
`button()`, `slot()` and `shift()` (`SLOT_CLICK`) and `stopPropagation()`.

`UiElement` reads and changes one element: `attr`/`setAttr`, `text`/`setText`, `addClass`/`removeClass`/`toggleClass`, `setStyle(prop, value)`,
`setVisible`, `setEnabled`, `parent`, `children`, `query`, `closest`, `appendChild(xml)`, `remove`, `on(type, handler)`, and the laid-out box
`x()`, `y()`, `width()`, `height()`. Input values live in attributes (`value`, `checked`), so `doc.query("#volume").attr("value")` reads a slider.
`animate()` starts an animation from Java ([UICSS Reference](UICSS-Reference#animation)):

```java
ctx.source().animate().from("scale", 1.25).to("scale", 1).duration(350).easing("spring").play();
```

When the animation ends, its end values are written into the element's inline `style=""` so they stay. A painting property that already has that value
(no inline value and the computed value equals the end value, like `scale` back to 1 above) is not written, so `:hover`/`:active` rules for it keep working;
an inline value beats a normal state rule (see [Cascade](UICSS-Reference#cascade)). To let state rules apply again after an animation that changed a value,
clear it when it ends: `.onFinish(() -> el.setStyle("height", null))`.

## Data sources and filters

A data source is a read-only value every document can use, like the built-in `{player.health}` ([HUD](HUD#data-sources)).

```java
UiApi.registerDataSource("mymod.mana", () -> Mana.of(Minecraft.getInstance().player));
UiApi.registerDataSource("mymod.quests", () -> List.of(Map.of("name", "Find iron", "done", false)));
```

```xml
<hud>
  <label text="Mana {mymod.mana}"/>
  <for each="mymod.quests" as="q">
    <label text="{q.name}"/>
  </for>
</hud>
```

- Names may use letters, digits, `_`, `.` and `-`. Prefix them with your mod id. Built-in names (`fps`, `player.*`, `world.*` built-ins, `server.*`) and names already registered are refused with `IllegalArgumentException`.
- The supplier is called on the client thread **every time the document draws**: keep it cheap. Outside a world it may run with no player; an exception shows as an empty value.
- A source registered later also reaches documents that are already open, HUDs included (on the next frame). If that document already has its own binding with the same name
  (from an `onDocumentOpened` hook), that binding stays.
- A source wins over a script's `document.data` value of the same name.

A filter adds a `|` function for bindings ([UIML Reference](UIML-Reference#filters)). Built-in filter names can't be reused.
`args` are the values after `:`; an exception makes the result empty.

```java
UiApi.registerFilter("bars", (value, args) -> "|".repeat((int) Math.round(((Number) value).doubleValue())));
// {mymod.mana | bars}
```

## World storage

Each world (a singleplayer save, or a multiplayer server) has its own storage. A pack's document reads and writes the same file as its scripts' `worldStorage`
([Scripting](Scripting#storage)); a mod can keep its own file without a pack.

```java
doc.worldData().ifPresent(w -> w.set("visits", w.getNumber("visits", 0) + 1));     // the pack's file, shared with worldStorage
UiApi.worldData("mymod").ifPresent(w -> w.set("lastBiome", biomeName));             // the mod's own file
```

- Both are empty outside a world. Get them again after joining another world; an old `WorldData` keeps pointing at the world you left.
- Values are primitives: `String`, `Number` (stored as double), `Boolean`, `BigInteger`. `set(key, null)` removes the key. Other values and going over the
  `[scripting.storage]` limits throw `IllegalArgumentException`.
- Read with `get`, `getString`, `getNumber`, `getBoolean` (with a fallback), `has`, `keys`, `size`. A change from Java sends `storage` to scripts using the same file.
- The mod file is `<save folder>/better-uiux/mods/<mod id>.uidat` in singleplayer and `config/better-uiux/storage/world/<server>/mods/<mod id>.uidat` in multiplayer.
- The client thread is the usual place to call these; the methods themselves are thread-safe.

## Custom widgets

`registerWidget` adds your own tag. Built-in tags (including the ones the game backend draws, such as `rich-text`, `item-slot`, `item-grid`, `player-model`, `mc-viewer`, `mod-widgets`) and tags another mod already registered cannot be registered and throw `IllegalArgumentException`. Use a tag with your mod id in it, e.g. `mymod-mana-bar`. To remove your tag, call `UiWidgets.unregister(tag, factory)` with the same factory object you registered.
The factory runs once per element; the instance stays with the element.

```java
public final class ManaBar implements UiWidget {
    private final UiElement el;

    public ManaBar(UiElement el) { this.el = el; }

    @Override public int intrinsicWidth() { return 80; }
    @Override public int intrinsicHeight() { return 6; }

    @Override
    public void paint(UiGfx gfx, int x, int y, int w, int h, Frame frame) {
        String v = el.document().resolveText(el.attr("value"));     // value="{mymod.mana}" → "0.4"
        double fill = Math.max(0, Math.min(1, Double.parseDouble(v == null || v.isEmpty() ? "0" : v)));
        gfx.fillRect(x, y, w, h, 0xFF202040);
        gfx.fillRect(x, y, (int) Math.round(w * fill), h, 0xFF4080FF);
    }
}

UiApi.registerWidget("mana-bar", ManaBar::new,
        TagSpec.of("mana-bar", TagSpec.Kind.LEAF, TagSpec.AttrSpec.of("value", TagSpec.Type.NUMBER)));
```

```xml
<screen title="Stats">
  <mana-bar value="{mymod.mana}" style="width: 120"/>
</screen>
```

- Tags are lowercase letters, digits and `-`, starting with a letter. Built-in tag names are refused (`IllegalArgumentException`).
- `UiWidget` only requires `paint`. Optional: `intrinsicWidth`/`intrinsicHeight` (size when `width`/`height` are auto), `paintOver`, `container()`
  (lay out child elements), input (`mousePressed`, `mouseDragged`, `mouseReleased`, `mouseScrolled`, `keyPressed`, `charTyped`),
  `takesPress(el, x, y, button)` (whether `mousePressed` would take a press at that point and button; it must not change state. On replaced container screens a click
  outside the slots goes to the document first only when an element there takes it; otherwise vanilla gets it first, for example to drop the carried item.
  The default is `true`. Return `false` for parts that only display, such as a widget body that ignores clicks), `focusable`, `focusChanged`,
  `cursor`, and a popup (`popupOpen`, `paintPopup`, `popupPressed`, …) for drop-downs.
- `UiGfx` (in `dev.magyul.betteruiux.api`) draws: `fillRect`, `fillGradient`, `drawTexture`, `drawText`, `drawItem`, `pushClip`/`popClip`,
  `pushTransform`/`popTransform`. Colours are `0xAARRGGBB`.
- The `TagSpec` describes the tag's attributes so the [lint](UIML-Reference#lint) can flag unknown attributes and bad values
  (`Type`: `STRING`, `NUMBER`, `INT`, `BOOL`, `ENUM` via `AttrSpec.oneOf(name, values...)`, `ACTION`, `SRC`). Without one, the tag's attributes are not checked.
  Common attributes and CSS property names are always accepted. `Kind` is `LEAF`, `CONTAINER` or `META`.
- Register widgets before documents that use them are opened. A document opened earlier treats the tag as unknown until it reloads.

## Displays in the world

A UI display is a UIML document placed in the world, like a vanilla `text_display` that shows a screen instead of text. It has no collision, cannot be clicked and exists only on this client.
To place one for every player from the server, see [Displays placed by the server](#displays-placed-by-the-server). Scripts place them with [`uiux:display`](Script-Modules#uiuxdisplay).

```java
UiDisplay sign = UiApi.displays().show(UiDisplaySpec.of("mymod:shop/sign")
        .size(160, 90)                                          // GUI pixels; 40 px = 1 block
        .at(level.dimension(), pos, yaw, pitch)                 // or .follow(entity, new Vec3(0, 2.3, 0))
        .billboard(Display.BillboardConstraints.VERTICAL)
        .viewRange(48)
        .bind("price", () -> price));                           // {price}, for this display only

sign.move(newPos, yaw, pitch);
sign.close();
```

| `UiDisplaySpec` | What it does |
|---|---|
| `of(id)` | The screen, with the same ids as `UiApi.open`. Packs a server sent cannot be used |
| `size(width, height)` | The size the document is laid out in, in GUI pixels (default 160×90, up to 1024×1024) |
| `at(dimension, pos, yaw, pitch)` | A fixed place. `pos` is the bottom centre. With yaw 0 it is read from the south (+z) |
| `follow(entity, offset)`, `facing(yaw, pitch)` | Stays at the entity's position plus `offset` (world axes). It does not turn with the entity; set the direction with `facing` or `billboard` |
| `billboard(constraints)` | Turns towards the camera, like the vanilla option (default `FIXED`) |
| `viewRange(blocks)` | Not drawn farther away than this (default 64) |
| `fullBright(true)` | Ignores the light at its position |
| `params(map)` | Values for the document: `{params.key}`, and `params` of `uiux:screen` in scripts |
| `bind(name, supplier)` | A value for `{name}` in this display only. It is kept when the file is reloaded |

- Displays with the same screen, size and params share one document (and its scripts), so a hundred copies of a sign cost little more than one. A display with a `bind` gets its own document.
- A display closes when you call `close()`, when the player leaves the world, and when the entity it follows is gone from the client. In another dimension it stays open but is not shown.
- A screen that cannot be loaded shows an error panel of the same size instead of throwing. Fix the file and it updates.
- `show` throws `IllegalStateException` outside a world or off the client thread, and `IllegalArgumentException` when the spec has no place.
- `onDocumentOpened` and `onDocumentClosed` run for these documents too. The back of a display is not drawn, and videos play without sound.
- How many are shown and how often they are redrawn is limited by [`[displays]`](Configuration#displays) in the config. Animations keep their speed when a display is redrawn less often.

## Replaced screens

Packs that replace a screen read its values with `vanilla-field` and `uiux:screen.vanillaValue`, but only through an allow-list of members
([Replacing Vanilla Screens → Readable members](Replacing-Vanilla-Screens#readable-members)). To let packs read your own screen, open its members one by one:

```java
UiApi.allowVanillaPath(ManaScreen.class, "mana");         // a field
UiApi.allowVanillaPath(ManaScreen.class, "getMaxMana");   // a method with no arguments
```

- Open only members that return a value and change nothing. Static members are not accepted.

## Adding script modules

A script module is what scripts load with `require('mymod:shop')`. It is created per document the first time that document requires it, and closed with the document.

```java
UiApi.registerScriptModule(new ScriptModule() {
    @Override public String name() { return "mymod:shop"; }
    @Override public Access access() { return Access.READ; }
    @Override public Access access(String fn) { return fn.equals("buy") ? Access.WRITE : Access.READ; }
    @Override public List<String> functions() { return List.of("prices", "buy", "load"); }

    @Override
    public Session open(ModuleContext ctx) {
        Runnable unsubscribe = Shop.onChange(() -> ctx.emit("change", Map.of("coins", Shop.coins())));
        return new Session() {
            @Override
            public Object call(String fn, List<Object> args) {
                return switch (fn) {
                    case "prices" -> ctx.onRender(() -> Map.of("apple", 3, "sword", 40));     // waits for the client thread
                    case "buy" -> {
                        String item = ModuleArgs.str(args, 0, "item");                       // TypeError if not a string
                        ctx.onRenderLater(() -> Shop.buy(item));
                        yield null;
                    }
                    case "load" -> {
                        ModuleContext.Async job = ctx.async();                               // a Promise in the script
                        Shop.loadAsync().thenAccept(job::resolve);
                        yield job.marker();
                    }
                    default -> null;
                };
            }

            @Override public void close() { unsubscribe.run(); }
        };
    }
});
```

```js
const shop = require('mymod:shop');
const prices = shop.prices();          // {apple: 3, sword: 40}
await shop.load();
shop.on('change', (e) => console.log(e.coins));
```

- **Names**: `namespace:name`, lowercase letters, digits and `_ . -` (namespace up to 32 characters; the name may also use `/`, up to 64).
  Use your mod id as the namespace; `uiux:` is reserved. Modules in the global registry cannot be replaced or removed after registration (`IllegalStateException`); register each module once at startup.
  A bad or duplicate name throws `IllegalArgumentException`.
- **Levels**: `access()` is the module's level, `access(fn)` a single function's. On a screen a server opened only READ modules load, and WRITE functions throw
  `SecurityError` ([Script Modules](Script-Modules#permissions)). Players can also block your module with `[scripting] modules`.
- **Values**: only `null`, `Boolean`, `Number`, `String` and `Map`/`List` of those cross to JavaScript. Hand out long-lived objects as integer ids with
  `ctx.handle(obj)` / `ctx.resolve(id)` / `ctx.release(id)`; they are released when the document closes.
- **Threads**: `open` and `call` run on the script thread. Touch game objects only through `ctx.onRender(job)` (waits for the result, at most 250 ms,
  then the script gets a `TimeoutError` and a job that has not started by then never runs) or `ctx.onRenderLater(job)`. `ctx.emit(event, payload)` may be called from any thread. `close()` may come from another thread.
- **Errors**: throw `IllegalArgumentException` for a bad argument (the script sees a `TypeError`) or `ScriptDom.DomError(name, message)` for a named
  `DOMException` (`InvalidStateError`, `NotFoundError`, …). `ModuleArgs` has helpers: `str`, `optStr`, `num`, `integer`, `opts`, `optNum`.
- **Promises**: a call returns its value directly. To finish later, return `ctx.async().marker()` and call `resolve(value)` or `reject(name, message)` from any thread.
- **Exports**: without `wrapper()`, the module object has one method per name in `functions()` plus the event methods. `wrapper()` can return a CommonJS-style
  source that receives `exports, require, module, host`, and builds the exports with `host.call(fn, ...args)`, `host.release(id)`, `host.on/off/once` and `host.events`.
- **ModuleContext** also gives `document()` (the `UiDocument` that required it) and `origin()` (`serverPack()`, `packId()`).
- **Editor types**: put a TypeScript declaration body in your jar at `assets/<namespace>/types/modules/<name>.d.ts` (`/` in the name becomes `_`), or override
  `typings()`. The [VS Code Extension](VS-Code-Extension) and `/uiux types` then show your functions; without one they are typed `any`.

## Server API

On the server, everything goes through `ServerSync` (package `dev.magyul.betteruiux.mc26.sync`). It only reaches players whose client has Better UI/UX
with server features on. How the sync works for players and admins is on [Server Sync](Server-Sync).

```java
// Once, at mod start-up (common or server side):
ServerSync.registerAction("shop:buy",
        ActionSchema.none()
                .with("item", ActionSchema.Arg.string(32))
                .with("n", ActionSchema.Arg.integer(1, 64).optional()),
        Set.of("mymod:shop"),                       // only accepted from this screen
        (player, uiId, args) -> {
            long n = args.containsKey("n") ? (Long) args.get("n") : 1;
            Shop.sell(player, (String) args.get("item"), (int) n);
        });

// For one player, on the server thread:
try {
    if (!ServerSync.open(player, "mymod:shop", Map.of())) {
        player.sendSystemMessage(Component.literal("Your client has no Better UI/UX."));
    }
    ServerSync.set(player, "coins", 120);
    ServerSync.set(player, "top", "[{\"name\":\"Alex\"},{\"name\":\"Sam\"}]");
} catch (SyncException e) {
    LOGGER.warn("server UI: {}", e.getMessage());
}
ServerSync.close(player, "mymod:shop");
```

```xml
<screen title="Shop">
  <label text="Coins: {server.coins}"/>
  <button text="Buy" onClick="server:shop:buy" arg-item="sword" arg-n="2"/>
</screen>
```

| Method | What it does |
|---|---|
| `ServerSync.open(player, id, params)` | Opens a screen: a file in the server's `server-ui/`, a pack the server sent, or a pack the client has. Returns `false` if the player has no server features. `params` (strings, numbers, booleans) show in the document as `{params.key}` (a key not passed is empty) and in scripts as `screen.params` |
| `ServerSync.close(player, id)` | Closes that screen if it is open |
| `ServerSync.set(player, key, value)` | A per-player value, read as `{server.key}`. `String`, `Boolean` or a `Number`; use JSON text for lists and objects. At most 256 keys, values about 4 KB. Returns `true` if the value was sent and `false` if the player has no server features (no mod, or server features off) |
| `ServerSync.session(player).clear(key)` | Removes a value (`session` is `null` before the player joined) |
| `ServerSync.registerAction(id, schema, handler)` | Receives `onClick="server:<id>"` from any screen this server opened for the player |
| `ServerSync.registerAction(id, schema, uiIds, handler)` | The same, but only from the listed screen ids; the action sent from any other open screen is refused |
| `ServerSync.setDisplay(display, content)`, `clearDisplay(display)`, `display(display)` | Attaches a screen to a display entity, removes it, or reads it (see below) |
| `ServerSync.player(uuid)` | The connected player with server features, as the current `ServerPlayer` (or `null`). Also takes the UUID as a string |

- Ids may use letters, digits and `_ . : - /`, up to 128 characters. `open`/`set` throw `SyncException` for a bad id, a value of an unsupported type or one that is too long,
  or too many keys.
- Values belong to the player's connection and are gone when the player leaves. Set them before or after `open`; a key not yet set shows as an empty string.
- **Actions** run on the server thread. The handler gets the `ServerPlayer` that sent the action (always the current one, also after a respawn), the id of the screen it came from,
  and arguments that already passed the schema: `Arg.string(maxLen)` → `String`,
  `Arg.integer(min, max)` → `Long`, `Arg.number(min, max)` → `Double` (or `Long` for a whole number), `Arg.bool()` → `Boolean`; `.optional()` makes one optional.
  An unknown action, an unknown or missing argument, a value out of range, an action from a screen that is not open, or an action from a screen it is not allowed for
  (when `uiIds` were given) is dropped and counted as a violation. An exception in the handler counts too. Rapid repeats are dropped silently.
- Pass the screen ids when you register: otherwise any screen the server opened for that player (another mod's too) can send your action.
- Do not keep `ServerPlayer` objects: Minecraft replaces them on respawn and when leaving the End. Keep the UUID and look the player up with `ServerSync.player(uuid)` when you need it.
- Never trust the arguments beyond the schema: check that the player may do what the action asks.
- An action id and every screen id must be valid ids (see above), otherwise `registerAction` throws `IllegalArgumentException`. Registering an id again replaces the handler and its screen ids.
- `ServerSync.core().registerAction(id, schema[, uiIds], handler)` is the loader-free core form; its handler gets `(playerId, uiId, args)` with the player's UUID as a string.

### Displays placed by the server

`ServerSync.setDisplay` attaches a screen to a vanilla display entity. Everyone near it who has the mod sees it:

```java
var sign = new Display.ItemDisplay(EntityTypes.ITEM_DISPLAY, level);
sign.setPos(x, y, z);
ServerSync.setDisplay(sign, DisplayContent.of("server:shop")     // core.sync.DisplayContent
        .size(160, 90)                                           // GUI pixels, 16 to 1024; 40 px = 1 block
        .params(Map.of("who", "Alex")));                         // {params.who}
level.addFreshEntity(sign);

ServerSync.clearDisplay(sign);                                   // removes the UI, not the entity
```

- The content is written to the entity's `data` tag, so it is saved with the world. `ServerSync.display(entity)` reads it back (`null` if there is none or it can't be used).
- `DisplayContent` throws `IllegalArgumentException` for a bad id or size, more than 8 KB of params, or a param that is not a string, a number or a boolean.
- For values that change often use `ServerSync.set` and `{server.key}`: new params load the document again.
- The tag format, the commands and the limits are on [Server Sync](Server-Sync#displays-in-the-world). `UiApi.displays()` on the client does not list these displays.

## Translations

```java
String title = I18n.tr("mymod.shop.title");                 // current language, %s filled from the arguments
String line = doc.translate("shop.bought", item, count);    // the document's pack lang files first, then the game's
Msg later = I18n.msg("mymod.shop.sold", item);              // key + arguments, translated where it is shown
```

- On the client `I18n.tr` looks in the game's language table, so your mod's `assets/<modid>/lang/<language>.json` works. An unknown key returns the key.
- Where there is no game language table (a dedicated server, the English fallback of a `Msg` sent to a player), keys are looked up in the mod's own
  `assets/<modid>/lang/<language>.json`, then its `en_us.json`. The mod id is the key's first segment (`mymod.shop.title`), or the second (`item.mymod.gem`).
- `UiDocument.translate` uses the same order as `{t:key}`: the document's pack (`lang/<language>.json`, then `en_us`), then the game ([Translations](Translations)).
- Text you put into a document from Java with `setText` stays in the language of the moment. Prefer `{t:key}` in the document, which follows language changes.
- On the server, send your own keys with `Component.translatable(...)`; values set with `ServerSync.set` are shown as is, not translated.

## Threads

| Code | Thread |
|---|---|
| Action handlers, `onDocumentOpened`, `onDocumentClosed`, `UiEvent` handlers, data source and binding suppliers, widget methods | Client (render) thread |
| `UiApi.open`, `edit`, `editor` | Any thread (they hand over to the client thread) |
| `UiApi.displays()`, `UiDisplay` | The client thread |
| Other `UiDocument`/`UiElement` calls from your code | The client thread. From elsewhere, use `Minecraft.getInstance().execute(...)` |
| `ScriptModule.open`, `Session.call` | The document's script thread; use `ctx.onRender` / `ctx.onRenderLater` for game objects |
| Server action handlers, `ServerSync.open/close/set`, `setDisplay/clearDisplay` | Server thread |

## Known limits

- No Maven artifact and no API stability promise yet (see [Depending on Better UI/UX](#depending-on-better-uiux)).

More in [Known Limitations](Known-Limitations), [FAQ](FAQ) and [Troubleshooting](Troubleshooting).

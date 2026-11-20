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
        "libs/fabric-0.1.0-SNAPSHOT.jar",   // or the NeoForge jar
        "libs/core-0.1.0-SNAPSHOT.jar",
        "libs/api-0.1.0-SNAPSHOT.jar",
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
| `current()` | The document of the screen open now, or `null` |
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

- `UiActions.Context` is a record: `document()`, `source()`, `action()`. Handlers run on the client thread.
- Use your mod id as a prefix (`mymod:buy`). `script:` and `server:` are taken (scripts and [server actions](#server-api)). Registering an id again replaces the handler.
- Actions also fire on screens a server opened. Don't register actions that a server must not be able to trigger.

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
```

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

`UiEvent.Type` is `CLICK`, `PRESS`, `RELEASE`, `HOVER_ENTER`, `HOVER_LEAVE` or `CHANGE`. A `UiEvent` has `target()`, `currentTarget()`, `x()`, `y()`,
`button()` and `stopPropagation()`.

`UiElement` reads and changes one element: `attr`/`setAttr`, `text`/`setText`, `addClass`/`removeClass`/`toggleClass`, `setStyle(prop, value)`,
`setVisible`, `setEnabled`, `parent`, `children`, `query`, `closest`, `appendChild(xml)`, `remove`, `on(type, handler)`, and the laid-out box
`x()`, `y()`, `width()`, `height()`. Input values live in attributes (`value`, `checked`), so `doc.query("#volume").attr("value")` reads a slider.
`animate()` starts an animation from Java ([UICSS Reference](UICSS-Reference#animation)):

```java
ctx.source().animate().from("scale", 1.25).to("scale", 1).duration(350).easing("spring").play();
```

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

- Names may use letters, digits, `_`, `.` and `-`. Prefix them with your mod id. A name that already exists is replaced.
- The supplier is called on the client thread **every time the document draws**: keep it cheap. Outside a world it may run with no player; an exception shows as an empty value.
- A document picks up the sources registered when it opens. Register them during client start-up.
- A source wins over a script's `document.data` value of the same name.

A filter adds a `|` function for bindings ([UIML Reference](UIML-Reference#filters)). Built-in filter names can't be reused.
`args` are the values after `:`; an exception makes the result empty.

```java
UiApi.registerFilter("bars", (value, args) -> "|".repeat((int) Math.round(((Number) value).doubleValue())));
// {mymod.mana | bars}
```

## Custom widgets

`registerWidget` adds your own tag. The factory runs once per element; the instance stays with the element.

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
  (lay out child elements), input (`mousePressed`, `mouseDragged`, `mouseReleased`, `mouseScrolled`, `keyPressed`, `charTyped`), `focusable`, `focusChanged`,
  `cursor`, and a popup (`popupOpen`, `paintPopup`, `popupPressed`, …) for drop-downs.
- `UiGfx` (in `dev.magyul.betteruiux.api`) draws: `fillRect`, `fillGradient`, `drawTexture`, `drawText`, `drawItem`, `pushClip`/`popClip`,
  `pushTransform`/`popTransform`. Colours are `0xAARRGGBB`.
- The `TagSpec` describes the tag's attributes so the [lint](UIML-Reference#lint) can flag unknown attributes and bad values
  (`Type`: `STRING`, `NUMBER`, `INT`, `BOOL`, `ENUM` via `AttrSpec.oneOf(name, values...)`, `ACTION`, `SRC`). Without one, the tag's attributes are not checked.
  Common attributes and CSS property names are always accepted. `Kind` is `LEAF`, `CONTAINER` or `META`.
- Register widgets before documents that use them are opened. A document opened earlier treats the tag as unknown until it reloads.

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
  Use your mod id as the namespace; `uiux:` is reserved. A bad or duplicate name throws `IllegalArgumentException`.
- **Levels**: `access()` is the module's level, `access(fn)` a single function's. On a screen a server opened only READ modules load, and WRITE functions throw
  `SecurityError` ([Script Modules](Script-Modules#permissions)). Players can also block your module with `[scripting] modules`.
- **Values**: only `null`, `Boolean`, `Number`, `String` and `Map`/`List` of those cross to JavaScript. Hand out long-lived objects as integer ids with
  `ctx.handle(obj)` / `ctx.resolve(id)` / `ctx.release(id)`; they are released when the document closes.
- **Threads**: `open` and `call` run on the script thread. Touch game objects only through `ctx.onRender(job)` (waits for the result, at most 250 ms,
  then the script gets a `TimeoutError`) or `ctx.onRenderLater(job)`. `ctx.emit(event, payload)` may be called from any thread. `close()` may come from another thread.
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
ServerSync.core().registerAction("shop:buy",
        ActionSchema.none()
                .with("item", ActionSchema.Arg.string(32))
                .with("n", ActionSchema.Arg.integer(1, 64).optional()),
        (playerId, args) -> {
            // server: the MinecraftServer, kept from a server-start event
            ServerPlayer p = server.getPlayerList().getPlayer(UUID.fromString(playerId));
            if (p == null) return;
            long n = args.containsKey("n") ? (Long) args.get("n") : 1;
            Shop.sell(p, (String) args.get("item"), (int) n);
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
| `ServerSync.open(player, id, params)` | Opens a screen: a file in the server's `server-ui/`, a pack the server sent, or a pack the client has. Returns `false` if the player has no server features. `params` are not used by the client yet — pass `Map.of()` |
| `ServerSync.close(player, id)` | Closes that screen if it is open |
| `ServerSync.set(player, key, value)` | A per-player value, read as `{server.key}`. `String`, `Boolean` or a `Number`; use JSON text for lists and objects. At most 256 keys, values about 4 KB |
| `ServerSync.session(player).clear(key)` | Removes a value (`session` is `null` before the player joined) |
| `ServerSync.core().registerAction(id, schema, handler)` | Receives `onClick="server:<id>"` from screens this server opened |

- Ids may use letters, digits and `_ . : - /`, up to 128 characters. `open`/`set` throw `SyncException` for a bad id, a value of an unsupported type or one that is too long,
  or too many keys.
- Values belong to the player's connection and are gone when the player leaves. Set them before or after `open`; a key not yet set shows as an empty string.
- **Actions** run on the server thread. The handler gets the player's UUID as a string and arguments that already passed the schema: `Arg.string(maxLen)` → `String`,
  `Arg.integer(min, max)` → `Long`, `Arg.number(min, max)` → `Double` (or `Long` for a whole number), `Arg.bool()` → `Boolean`; `.optional()` makes one optional.
  An unknown action, an unknown or missing argument, a value out of range, or an action from a screen that is not open is dropped and counted as a violation.
  An exception in the handler counts too. Rapid repeats are dropped silently.
- Never trust the arguments beyond the schema: check that the player may do what the action asks.
- An action id must be a valid id (see above), otherwise `registerAction` throws `IllegalArgumentException`. Registering an id again replaces the handler.

## Translations

```java
String title = I18n.tr("mymod.shop.title");                 // current language, %s filled from the arguments
String line = doc.translate("shop.bought", item, count);    // the document's pack lang files first, then the game's
Msg later = I18n.msg("mymod.shop.sold", item);              // key + arguments, translated where it is shown
```

- On the client `I18n.tr` looks in the game's language table, so your mod's `assets/<modid>/lang/<language>.json` works. An unknown key returns the key.
- `UiDocument.translate` uses the same order as `{t:key}`: the document's pack (`lang/<language>.json`, then `en_us`), then the game ([Translations](Translations)).
- Text you put into a document from Java with `setText` stays in the language of the moment. Prefer `{t:key}` in the document, which follows language changes.
- On the server, send your own keys with `Component.translatable(...)`; values set with `ServerSync.set` are shown as is, not translated.

## Threads

| Code | Thread |
|---|---|
| Action handlers, `onDocumentOpened`, `UiEvent` handlers, data source and binding suppliers, widget methods | Client (render) thread |
| `UiApi.open`, `edit`, `editor` | Any thread (they hand over to the client thread) |
| Other `UiDocument`/`UiElement` calls from your code | The client thread. From elsewhere, use `Minecraft.getInstance().execute(...)` |
| `ScriptModule.open`, `Session.call` | The document's script thread; use `ctx.onRender` / `ctx.onRenderLater` for game objects |
| Server action handlers, `ServerSync.open/close/set` | Server thread |

## Known limits

- No Maven artifact and no API stability promise yet (see [Depending on Better UI/UX](#depending-on-better-uiux)).
- There is no hook for a document closing. A script module's `Session.close()` is the only Java callback tied to a document's end.
- An action handler can't tell whether its screen was opened by a server.
- The server action handler gets only the player's UUID; look the player up yourself.
- `params` of `ServerSync.open` are not used on the client.

More in [Known Limitations](Known-Limitations), [FAQ](FAQ) and [Troubleshooting](Troubleshooting).

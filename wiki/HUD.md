**English** · [한국어](HUD-ko)

# HUD

![A HUD document with health and food bars and coordinates](images/HUD-demo.png)

A HUD document is a `.uiml` file drawn on the game screen all the time while you play — health, coordinates, a clock, anything built from
[built-in tags](Built-in-Tags) and live values. It is display-only by default. While you hold the **Use Mouse on HUD** key (Left Alt unless you change it),
it takes mouse input — see [Using the mouse on a HUD](#using-the-mouse-on-a-hud). It never takes keyboard input.

```xml
<hud>
  <style>
    .box { background: #101018A0; padding: 4; }
  </style>
  <column class="box" anchor="top-left" margin="6" gap="3" width="132">
    <progress width="fill" height="9" value="{player.health}" max="{player.maxHealth}" bar-color="#E04040FF"/>
    <progress width="fill" height="7" value="{player.food}" max="20" bar-color="#D0A040FF"/>
    <label text="{player.x}, {player.y}, {player.z}"/>
  </column>
</hud>
```

## HUD documents

### Turning a HUD on

List the documents to show in `config/better-uiux/config.toml`:

```toml
[hud]
ids = "hud_demo, packs:myhud/hud/main"   # comma-separated; empty (the default) = no HUD
```

| Id form | File |
|---|---|
| `my_hud` | `config/better-uiux/ui/my_hud.uiml`, or a built-in document of that name (`hud_demo` is the demo) |
| `packs:myhud/hud/main` | A screen in a [UI pack](UI-Packs) (`.uiml` can be left out) |
| `better_uiux:vanilla/hud` | A screen in a pack shipped by a mod — this one replaces the health, food and armour bars with text |

A pack can also add its own HUD documents with the `hud` key in `manifest.json` (`"hud": ["hud/main.uiml"]`, paths from the pack root —
see [UI Packs → manifest.json](UI-Packs#manifestjson)). These are merged with `[hud] ids`; listing a document twice shows it once.

- Documents are drawn in list order (`[hud] ids` first, then pack manifests), so later ones are on top.
- Packs a server sent you are never used as a HUD.
- The list is read once. After editing `config.toml` by hand, run `/uiux packs reload` (or restart). Saving the in-game config screen reloads it for you.

### Writing one

- Use `<hud>` as the root. A `<screen>` root also works, but only `<hud>` accepts `hide` ([below](#hiding-the-vanilla-hud)).
- The document covers the whole game window (in GUI-scaled pixels). Place things with `anchor`, `margin`, `x`/`y` and rows/columns
  ([UICSS Reference](UICSS-Reference#positioning-and-visibility)); stylesheets, `<include>`, components and translations work as in any screen.
- Buttons, sliders, checkboxes and hover styles work only while the player holds the HUD mouse key ([below](#using-the-mouse-on-a-hud)). Text fields can't be typed into,
  because a HUD never gets keyboard input. Video and audio still play ([Images, Video and Audio](Images-Video-Audio)).
- `<item-slot>` and `<item-grid>` show the player's own inventory (count, durability, cooldown), display only: no clicks and no item tooltip.
  `<player-model>` faces forward, and looks at the cursor while the HUD mouse key is held ([Inventory slots](Built-in-Tags#inventory-slots)).
- Nothing is drawn while F1 hides the HUD, or when no world is loaded.

### Using the mouse on a HUD

Hold **Use Mouse on HUD (hold)** (default **Left Alt**; change it under Options → Controls → Key Binds, category *Better UI/UX*) to point at and click HUD documents:

- The cursor shows while you hold the key, and the mouse is captured again when you let go. If the mode ended because the game window lost focus (Alt+Tab),
  the mouse is captured again when you come back to the window.
- Moving, hover styles, clicks, dragging (sliders, scroll bars) and the mouse wheel go to the HUD. The wheel gets every scroll amount, even steps smaller than one notch
  (touchpads, low wheel sensitivity).
- Documents later in the list are on top and get a press or wheel first; one that lands on nothing in a document goes on to the document below. So does a press on a document's root or empty space, even when the root has a pointer listener (that listener still gets it): only an element below the root that takes the press (the same rule as [replaced container screens](Scripting#events)) stops it, so a full-screen HUD doesn't hide the buttons of the HUD under it. While a document's
  script is busy, whether it takes the press or wheel is decided from its current layout, so empty space still lets it through to lower HUDs.
- While the key is held, clicks and the wheel never reach the game, even over empty space: no attacking, using items, picking blocks or changing the hotbar slot.
  The keyboard still controls the game; HUD documents never get key presses. If you bind the key to a mouse button, that button still goes to the game.
- It works only in a world with no screen open, while the game window is focused and the HUD is not hidden with F1. If a screen opens (for example one a HUD script opens),
  the HUD lets go of the mouse and the screen stays open.
- When you let go of the key, a mouse button still held is cancelled with no click, open dropdowns, popovers and context menus on HUD documents close,
  and focus is cleared. Only `toggle`, `blur` and `focusout` events fire then — no `click` or `change`.
- A press counts as player input only for the HUD document that takes it: a button, a widget, an open dropdown or dialog, a context menu, or an element whose script
  listens for `pointerdown`, `pointerup`, `click`, `dblclick` or `contextmenu` (on it or an element around it). Right after that, the document's script may use
  `uiux:inventory` `click`/`quickMove`/`drop`/`close` ([Script Modules](Script-Modules#uiuxinventory)). A press that only passes through a document, turning the mode on,
  hovering and the wheel never count.

### Hot reload and errors

Saving the file reloads the HUD right away; this works for `config/better-uiux/ui` and for folder packs. If the new version doesn't parse,
the **previous one stays on screen** and the log gets a warning naming the HUD.

A HUD can't show the blocking error panel, because it never takes keyboard input and is normally not clickable. In development mode (`[errors] overlay`) a small badge appears in the
top-right corner instead — `HUD: 1 error(s) — /uiux errors` — and `/uiux errors` lists the HUD's problems together with the open screen's ([Error Overlay](Error-Overlay)).

## Data sources

Data sources are read-only values any document can bind to — not only HUDs: `text="HP {player.health}/{player.maxHealth}"`,
`<progress value="{player.food}" max="20"/>`. They are read every time the document is drawn, so they stay current without a script.
Outside a world (title screen, …) they are empty.

| Name | Value |
|---|---|
| `fps` | Frames per second |
| `player.health`, `player.maxHealth` | Health. A whole number when it is one, otherwise one decimal (`14.5`) |
| `player.food`, `player.saturation` | Hunger (0–20) and saturation |
| `player.air`, `player.maxAir` | Air supply |
| `player.armor` | Armour points |
| `player.xpLevel`, `player.xpProgress` | Experience level, and progress to the next level (0–100) |
| `player.slot` | Selected hotbar slot (1–9) |
| `player.x`, `player.y`, `player.z` | Block coordinates (rounded down) |
| `player.yaw`, `player.pitch` | Facing direction in degrees (rounded) |
| `player.name`, `player.gamemode` | Player name; game mode (`survival`, `creative`, `adventure`, `spectator`) |
| `world.time`, `world.day`, `world.dimension` | Time of day (0–23999), day number, dimension id (`minecraft:overworld`) |

Use them inside [expressions and filters](UIML-Reference#value-bindings) like any value: `{player.health / player.maxHealth | percent}`,
`class.low="player.health &lt; 6"`.

Other sources of values:

- **Mods** add their own: `UiApi.registerDataSource("mymod.coins", () -> coins)`. Names may use letters, digits, `_`, `.` and `-`.
  A `List` or `Map` value is read by path: `{mymod.quests.0.name}`, `{mymod.quests.length}`. See [Java API](Java-API).
  Built-in names can't be taken, and a name another mod registered is refused. A source registered after a HUD is already showing appears in it without a reload.
- **Scripts** provide values with `document.data` ([Scripting](Scripting)). A built-in or mod source with the same name wins.
- **Servers** send `{server.key}` values ([Server Sync](Server-Sync)).

Data sources can't be written. Changing game state is done by registered actions or scripts.

## Hiding the vanilla HUD

`hide` on the `<hud>` root hides vanilla (or mod) HUD layers for as long as this HUD is on. Turn the HUD off, or remove the attribute, and they come back.

```xml
<hud hide="minecraft:health_bar, minecraft:food_bar, minecraft:armor_bar">
  <row anchor="bottom" y="-26" gap="12">
    <label text="HP {player.health} / {player.maxHealth}"/>
    <label text="AR {player.armor}"/>
    <label text="FD {player.food}"/>
  </row>
</hud>
```

A hotbar of your own: hide the vanilla one and show the player's hotbar slots (inventory numbers 0–8) and, beside it, the selected item:

```xml
<hud hide="minecraft:hotbar">
  <row anchor="bottom" y="-2" gap="6">
    <item-grid numbering="inventory" from="0" count="9"/>
    <item-slot numbering="inventory" slot="{player.slot - 1}"/>
  </row>
</hud>
```

`player.slot` is 1–9, so the selected inventory slot is `{player.slot - 1}`. Write the spaces: `{player.slot-1}` is read as a data path.

- Layer ids are separated by commas or spaces. They are the loader's HUD layer names: `minecraft:hotbar`, `minecraft:health_bar`, `minecraft:food_bar`,
  `minecraft:armor_bar`, `minecraft:experience_level`, `minecraft:crosshair`, `minecraft:chat`, `minecraft:boss_bar`, `minecraft:scoreboard`, and so on.
  The `uiux:hud` module's `layers()` lists the layers drawn so far. On Fabric that is the vanilla layers and layers already wrapped for hiding: another mod's layer appears there only once it has been seen (hidden at least once).
- An id that matches no layer is simply ignored. On Fabric, another mod's layer can be hidden only once that mod has registered it: `<hud hide>` tries when the HUD is loaded, and a script's `hide()` tries again on every call.
- Scripts can hide and show layers on the fly with `require('uiux:hud')` `hide()`/`show()` (`hide()` returns `false` for a layer that was never drawn and the loader does not know), and also read boss bars, the sidebar, the tab list,
  titles and the action bar — see [Script Modules → uiux:hud](Script-Modules#uiuxhud).

## HUD scripts

A HUD document can have `<script>` like any screen, when `[scripting] enabled = true` ([Scripting](Scripting)). A HUD gets mouse input
only while the player holds the HUD mouse key, so its scripts mostly react to timers and module events — for example `require('uiux:player')` events or
`uiux:hud`'s `title` and `actionbar` — and update the document or `document.data`. While the key is held, pointer events (`click`, `pointerdown`, `pointerenter`,
`wheel`, …) and `onClick` actions fire as on a screen; `keydown` never does. The same module rules as for your own screens apply ([Script Modules](Script-Modules)).

When the HUD reloads or is turned off, its script stops, and layers it hid come back.

**English** · [한국어](HUD-ko)

# HUD

A HUD document is a `.uiml` file drawn on the game screen all the time while you play — health, coordinates, a clock, anything built from
[built-in tags](Built-in-Tags) and live values. It is display-only: it never takes mouse or keyboard input.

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
- Since there is no input, hover/focus styles, buttons and text fields have no effect. Video and audio still play ([Images, Video and Audio](Images-Video-Audio)).
- Nothing is drawn while F1 hides the HUD, or when no world is loaded.

### Hot reload and errors

Saving the file reloads the HUD right away; this works for `config/better-uiux/ui` and for folder packs. If the new version doesn't parse,
the **previous one stays on screen** and the log gets a warning naming the HUD.

A HUD can't show the blocking error panel, because it takes no input. In development mode (`[errors] overlay`) a small badge appears in the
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

- Layer ids are separated by commas or spaces. They are the loader's HUD layer names: `minecraft:hotbar`, `minecraft:health_bar`, `minecraft:food_bar`,
  `minecraft:armor_bar`, `minecraft:experience_level`, `minecraft:crosshair`, `minecraft:chat`, `minecraft:boss_bar`, `minecraft:scoreboard`, and so on.
  The `uiux:hud` module's `layers()` lists every layer drawn so far.
- An id that matches no layer is simply ignored. On Fabric, another mod's layer can be hidden only if that mod registered it before the HUD is loaded.
- Scripts can hide and show layers on the fly with `require('uiux:hud')` `hide()`/`show()`, and also read boss bars, the sidebar, the tab list,
  titles and the action bar — see [Script Modules → uiux:hud](Script-Modules#uiuxhud).

## HUD scripts

A HUD document can have `<script>` like any screen, when `[scripting] enabled = true` ([Scripting](Scripting)). Since a HUD gets no input,
its scripts react to timers and module events instead — for example `require('uiux:player')` events or `uiux:hud`'s `title` and `actionbar` —
and update the document or `document.data`. The same module rules as for your own screens apply ([Script Modules](Script-Modules)).

When the HUD reloads or is turned off, its script stops, and layers it hid come back.

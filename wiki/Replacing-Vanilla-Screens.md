**English** · [한국어](Replacing-Vanilla-Screens-ko)

# Replacing Vanilla Screens

![The title screen replaced by the built-in vanilla pack](images/Replacing-Vanilla-Screens-title.png)

A UI pack can swap Minecraft's own screens (title, pause, options, inventory, ...) for `.uiml` screens.
Buttons and overlays that other mods add to those screens do not disappear: the original screen keeps running invisibly behind the replacement.

## Turning it on

Replacement is **off by default** — no screen is touched until the player turns it on, in `config.toml` or on the Screens/HUD tab of the
in-game config screen ([Configuration](Configuration)).

```toml
[screens]
enabled = true                    # turn screen replacement on (default false)
packs = "better_uiux:vanilla"     # comma-separated, earlier packs win; empty means better_uiux:vanilla
foreignWidgets = "overlay"        # where other mods' buttons go when the screen has no place for them: overlay | vanilla | hide
```

- An older config file without `enabled` counts as on if `packs` is filled in.
- `packs = "*"` uses every loaded pack. Packs sent by a server ([Server Sync](Server-Sync)) can never replace screens.
- Because the replacement draws over the vanilla screen, some things other mods add may not show. The config screen shows this warning too.
- Scripts on a replacement screen run **regardless of `[scripting] enabled`** — the player chose the pack. The command allow-list (`[scripting] commands`) still applies.
- The vanilla screen is used as is when the replacement cannot be used:
  - the pack screen fails to load (missing file, XML error) — the error is logged once with its location and a code frame, no error screen is shown ([Error Overlay](Error-Overlay));
  - the screen has a `<script>` but the script runtime (script-graal) is not installed;
  - `foreignWidgets` is `vanilla` and another mod added a widget (see below).

### The slide menu pack

`better_uiux:slide_menu` replaces the pause menu with a side panel that slides in from the left and slides back out when it closes
(see "Close animation" in [UICSS Reference](UICSS-Reference)). Its tiles are bound to the vanilla pause buttons with `vanilla-place="element"`.
The button above the exit button on the left rail opens the Better UI/UX settings (`onClick="better_uiux:open_config"`).
Turn it on with `packs = "better_uiux:slide_menu"` (or put it before `better_uiux:vanilla` to keep the other rebuilt screens).

### The built-in vanilla pack

The mod ships a pack, `better_uiux:vanilla`, that rebuilds these screens. It is what `packs` falls back to when empty.

| Screen | Screen ids | File |
|---|---|---|
| Title | `minecraft:title` | `title.uiml` |
| Pause (game menu) | `minecraft:pause` | `pause.uiml` |
| Options | `minecraft:options` | `options.uiml` |
| Option lists: video, sound, chat, mouse, accessibility, font, controls, key binds | `minecraft:video_settings`, `minecraft:sound_options`, `minecraft:chat_options`, `minecraft:mouse_settings`, `minecraft:accessibility`, `minecraft:font_options`, `minecraft:controls`, `minecraft:keybinds` | `option-list.uiml` (one file for all) |
| Select world | `minecraft:select_world` | `select-world.uiml` |
| Multiplayer | `minecraft:multiplayer` | `multiplayer.uiml` |
| Player inventory | `minecraft:inventory` | `inventory.uiml` |
| Chests, barrels, ender chests, ... (1–6 rows) | `minecraft:container/generic_9x1` … `generic_9x6` | `chest.uiml` |
| Furnace, blast furnace, smoker | `minecraft:container/furnace`, `blast_furnace`, `smoker` | `furnace.uiml` |
| Chat | `minecraft:chat` | `chat.uiml` |
| Advancements | `minecraft:advancements` | `advancements.uiml` |

It also contains a HUD example, `hud.uiml`, turned on separately with `[hud] ids = "better_uiux:vanilla/hud"` ([HUD](HUD)).
Shared styles are in `assets/css/vanilla.uicss`; `assets/js/vanilla-list.uijs` is a generic script that builds option-list rows.

Most of these screens are 1:1 with vanilla: their elements are bound to the original screen's widgets (see [Binding to vanilla widgets](#binding-to-vanilla-widgets)),
so the pack only decides how things look. That makes the pack a good starting point:

1. Copy the folder `uiux/vanilla/` out of the mod jar (or from
   [the source tree](https://github.com/MaGyul/Better-UI-UX/tree/main/backend-mc26/src/main/resources/uiux/vanilla)) to `<game folder>/uiuxpacks/myvanilla/`.
2. Delete the screens you don't want to change from the files and from `replaces` in `manifest.json`.
3. List your pack first and the built-in one after it, so screens you removed still get the built-in version:
   `packs = "packs:myvanilla, better_uiux:vanilla"`.

A folder pack hot-reloads, so you can edit the copy while the screen is open ([UI Packs](UI-Packs#editing-and-hot-reload)). This includes container screens (inventory, chests, furnaces): the open container is not closed, and if the new file is broken the old screen stays until you fix it.

## Choosing screens in manifest.json

```json
{
  "format": 1,
  "replaces": {
    "minecraft:title": "title.uiml",
    "minecraft:pause": "pause.uiml"
  },
  "foreignWidgets": "overlay"
}
```

- Each key is a screen id, each value a `.uiml` path in the pack (`.uiml` may be left out). Several ids can point at the same file.
- `foreignWidgets` in the manifest wins over the config value. An unknown value is ignored with a warning.
- Only `replaces` of packs listed in `[screens] packs` take effect; the first listed pack that replaces a screen id wins.

### Screen ids

| id | Screen |
|---|---|
| `minecraft:title` | Title |
| `minecraft:pause` | Pause (game menu) |
| `minecraft:options` | Options |
| `minecraft:select_world` | Select world |
| `minecraft:multiplayer` | Multiplayer |
| `minecraft:realms` | Realms |
| `minecraft:language` | Language |
| `minecraft:accessibility` | Accessibility |
| `minecraft:credits` | Credits and attribution |
| `minecraft:advancements` | Advancements |
| `minecraft:stats` | Statistics |
| `minecraft:chat` | Chat |
| `minecraft:video_settings` | Video settings |
| `minecraft:sound_options` | Music & sounds |
| `minecraft:controls` | Controls |
| `minecraft:keybinds` | Key binds |
| `minecraft:mouse_settings` | Mouse settings |
| `minecraft:chat_options` | Chat settings |
| `minecraft:skin_customization` | Skin customization |
| `minecraft:online_options` | Online |
| `minecraft:font_options` | Font |
| `minecraft:inventory` | Player inventory (survival) |
| `<namespace>:container/<menu>` | A container screen, by its menu type: `minecraft:container/generic_9x3` (chest), `minecraft:container/furnace`, a mod menu such as `mymod:container/backpack` |
| `class:net.minecraft.client.gui.screens.inventory.HorseInventoryScreen` | Horse inventory (horses, donkeys, mules, llamas, …). Its menu has no menu type, so it gets a `class:` id |
| `class:net.minecraft.client.gui.screens.inventory.NautilusInventoryScreen` | Nautilus inventory (same reason) |
| `class:<class name>` | Any other screen, including other mods' screens |

- An id is `<namespace>:<path>` (namespace up to 32 characters of `a-z 0-9 _ . -`, path up to 96 of `a-z 0-9 _ . / -`) or `class:<class name>`.
  Any other key in `replaces` is ignored with a warning.
- Ids match the **exact class**. A mod screen that extends a vanilla screen does not get the vanilla id, so it is left alone by default.
  To replace it as well, name it: `class:com.example.FancyTitleScreen`.
- The same goes for containers: a mod container screen gets the menu id only if it extends `AbstractContainerScreen` or `AbstractRecipeBookScreen` directly.
- The creative inventory is never replaced, not even with a `class:` id (it runs on a client-only menu). In creative mode `minecraft:inventory` is not used either: pressing E opens the vanilla creative inventory.
- Container screens that handle input or slots themselves stay vanilla unless the document is in **decoration mode**: enchanting table, stonecutter, loom, villager trading, crafter, anvil, and most mod machine screens. `/uiux screens` shows "kept (screen has own input: …)".
  Decoration mode, `<screen vanilla-slots="true" vanilla-input="true">`, replaces them too: the original screen keeps its input and draws the slots, texts, buttons, tooltips and the carried item,
  and the document draws the background and decorations (add `use="vanilla"` to keep the original's own background, such as the enchanting rows). The document still takes presses on its own interactive elements and typing into its text fields.
  `vanilla-input` without `vanilla-slots` keeps the vanilla screen with a warning. Chests, shulker boxes, hoppers, dispensers, crafting tables, furnaces, brewing stands, cartography tables, grindstones, beacons, smithing tables, horse inventories and the player inventory can be replaced.
- Menu screens without slots, such as the lectern, are not replaced (`minecraft:container/lectern` matches nothing).
- `/uiux screens` prints the current screen's id and class, whether it was replaced and by what, the foreign widgets on it, and the result for the last screen that opened.
  It is the quickest way to find the id of a mod's screen.

## Buttons added by other mods

When a screen is replaced, the original screen is created invisibly and `init` runs on it as usual (the *shadow screen*). All other mods' init hooks run too,
so the widgets they add can be collected. These are **foreign widgets**. A widget counts as foreign if

1. it was not there yet at the loader's earliest post-init hook (an early phase of Fabric `AFTER_INIT`, NeoForge `Init.Post` at HIGHEST), or
2. its class is outside the Minecraft packages (a mod widget added with a mixin), or
3. on a known screen, it is a plain `Button` whose translation key is not one of that screen's vanilla keys.

Foreign widgets are placed where the document has a `<mod-widgets>` element ([attributes](Built-in-Tags#replaced-and-container-screens)):

```xml
<screen>
  <column gap="4">
    <label text="My title screen" />
    <mod-widgets direction="column" gap="4" fill="true" exclude="modmenu" />
  </column>
</screen>
```

- The widgets keep their own look, and mouse input goes to the original widget.
- A foreign widget that an element already binds with `vanilla="..."` (a tile bound to Mod Menu's button, for example) is left out of `<mod-widgets>`, so the element gets its clicks.
- Without `<mod-widgets>`, the `foreignWidgets` policy decides:
  - `overlay` (default): drawn at the position the original screen gave them, and they receive input there;
  - `vanilla`: if there is at least one foreign widget, the screen is not replaced and the vanilla screen opens;
  - `hide`: not drawn (a warning is logged).
- What other mods draw on top of the original screen (Fabric `ScreenEvents.afterExtract`, NeoForge `ScreenEvent.Render.Post`), tick and close events are still fired on the original screen.
- On replaced container screens, a mod that decorates every container screen (for example a sort button) attaches its widgets both to the original screen and to the replacing screen.
  Better UI/UX pairs each such widget with its copy on the replacing screen, one to one: same class, same text, nearest position and size. It keeps the replacing screen's copy.
  That copy stays in the foreign widget list with the same id, so `<mod-widgets>` can still place it, `foreignWidgets()` lists it and `press(id)` presses it. Only the original screen's duplicate is not drawn.
  When a `<mod-widgets>` element places that copy, the document draws it there and passes it the clicks, like any other foreign widget. Ancestor clipping (`overflow: hidden`, `<scroll>`), transforms and opacity apply to it, and inside a modal `<dialog>` or an open `<popover>` it is drawn above the overlay and can be clicked. Clicking a text box placed this way focuses it, as at its home spot.
  A widget the mod adds only to the original screen stays a normal foreign widget. When a `<mod-widgets>` element stops placing such a button (hidden or removed), the button returns to the position the mod gave it.
  The original screen's tick, draw and close events still fire, so such a mod's hooks run for both screens.
- From a script, `require('uiux:screen').foreignWidgets()` lists them and `press(id)` presses one (local packs only), so you can redraw mod buttons in your own style
  ([uiux:screen](Script-Modules#uiuxscreen)).

Limits:

- Foreign widgets get mouse input only; keyboard input for a focused text field is not forwarded yet.
- Draw-only elements (`addRenderableOnly`) are not collected.
- A mod that adds a vanilla `Button` with a mixin and uses a vanilla translation key is taken for a vanilla widget.
- NeoForge has no per-screen tick event, so other mods' tick hooks on a replaced screen do not run there. The original screen's own tick still runs on both loaders. A widget's mod id is only known on Fabric.

## Binding to vanilla widgets

To rebuild a screen 1:1, bind elements to the original screen's widgets with `vanilla="..."`. A bound element follows the widget's position and size
(as `position: fixed`), visibility, active state (`:disabled`) and tooltip, and clicks, drags, scrolling and typing are **handled by the vanilla widget itself**.
So window size, GUI scale, demo mode, singleplayer/multiplayer buttons and buttons moved by other mods all behave like vanilla — the pack only sets the look.
The built-in title and pause screens work this way.

```xml
<screen use="panorama">
  <stack class="mc-btn" vanilla="menu.singleplayer|menu.playdemo"><image /><label vanilla-message="" /></stack>
  <stack class="mc-btn" vanilla="options.language"><image /><image vanilla-icon="" /></stack>
  <stack class="mc-btn" vanilla="menu.quit"><image /><label vanilla-message="" /></stack>
  <stack vanilla="type:EditBox" vanilla-render="true" />
</screen>
```

| Selector | Picks |
|---|---|
| `menu.options`, `key:menu.options` | The widget whose text has this translation key. For repeats: `key:menu.options#2` |
| `text:...` | The widget showing exactly this text |
| `index:3` | The widget at this position in the screen's widget order (widgets inside lists included, from 0) |
| `type:EditBox` | The widget class's simple name (`#n` allowed) |
| `kind:list` | Widget kind: `list`, `slider`, `edit`, `checkbox`, `cycle`, `icon`, `button`, `text`, `other` (`#n` allowed) |
| `entry:4` | A list row (rows of all lists, in screen order). Follows the row's inner rectangle; `vanilla-message` is the row's name (e.g. the action name in key binds) |
| `a\|b` | The first of the alternatives that is found |

If no widget is found, the element is hidden. Bound widgets are removed from the foreign-widget list and from the overlay.
A 1:1 screen usually has no `<mod-widgets>`, so other mods' buttons show up in their original place through the `overlay` policy.

### Inside a bound element

| Attribute | Effect |
|---|---|
| `vanilla-message` | The element shows the widget's text. On `<rich-text>`, with formatting (colour, bold, underline) — e.g. "> key <" in key binds, option-list headers |
| `vanilla-icon` | On `<image>`: the icon button's sprite (active, inactive, hover) and size |
| `vanilla-handle` | In an element bound to a slider: its `left` follows the value (handle width 8). The slider element gets `vanilla-value` |
| `vanilla-list-background`, `vanilla-separator="top\|bottom"`, `vanilla-scroll-track`, `vanilla-scroller` | In an element bound to a list: placed exactly like the vanilla list's background tile (scrolls with the list), separators and scroll bar. The list element gets `vanilla-in-world`, `vanilla-scroll`, `vanilla-scroll-max` |
| `vanilla-place="element"` | The other way round: the vanilla widget is moved to where the document laid the element out. Clicks, tooltip and enabled state still come from vanilla, so a free layout (a side menu's tile grid) can leave the actions to the original screen. Moves from `translate` are not followed (the laid-out position is used) |
| `vanilla-render="true"` | The element draws nothing; the vanilla widget (or list row) itself is drawn in its place — for text fields, checkboxes, rows other mods added |
| `vanilla-field="serverData.motd"` | Shows a value of the bound row/widget, by a dotted path of fields or no-argument methods (see below) |
| `vanilla-same="selectedTab"` | With `vanilla-field`: sets `vanilla-selected="true"` when the value is the same object as this path's value |

`vanilla-field` puts the value where it fits: text into `text` (formatted on `<rich-text>`), an Identifier into `src` (a GUI sprite when `vanilla-sprite` is present),
world and server icons as their texture, a text widget drawn by the row (StringWidget) as its position and text, and anything else (booleans, states) into the
`vanilla-value` attribute; values that are not text, numbers, booleans, ids or item stacks show as `object`. Paths follow only the [readable members](#readable-members) below.
The built-in world and server rows are built this way.

Rows and the widgets inside them also get the row's boolean fields as `data-<name>` attributes (`data-has-collision` in key binds). Row elements get
`vanilla-selected` (the selected row) and `vanilla-focused` (the list has focus), so CSS can style them with attribute selectors.

#### Readable members

`vanilla-field`, `vanilla-left`, `vanilla-top`, `vanilla-same` and `uiux:screen.vanillaValue` follow only these members. Other paths give nothing.

| Object | Members |
|---|---|
| Advancements screen | `leftPos` `topPos` `tabs` `selectedTab` `tabPage` |
| Advancement tab | `type` `index` `icon` `title` `getPage` |
| World list row | `icon` `worldNameText` `idAndLastPlayedText` `infoText` `summary` |
| World summary (`summary`) | `isLocked` `isCompatible` `requiresManualConversion` `shouldBackup` `isDowngrade` |
| Server list row | `icon` `serverData` `statusIcon` |
| Server data (`serverData`) | `name` `motd` `status` |
| Container screens | `title` `playerInventoryTitle` `titleLabelX` `titleLabelY` `inventoryLabelX` `inventoryLabelY`, and `menu` (only as a step to its members) |
| Chest screen | `containerRows` |
| Furnace screens | `texture` `litProgressSprite` `burnProgressSprite` |
| Furnace menu (`menu`) | `isLit` `getLitProgress` `getBurnProgress` |
| Lists and maps | A number index (`tabs.0`) and `size` |

A mod can open members of its own screen with `UiApi.allowVanillaPath(Class, member)` ([Java API](Java-API#replaced-screens)).

### Lists and scripts

- List rows differ per screen and per mod, so a script builds them: `require('uiux:screen').vanilla()` returns the screen's widgets and rows, and you create
  `vanilla="entry:n"` / `vanilla="index:n"` elements from them. The built-in `assets/js/vanilla-list.uijs` does this for option lists, controls and key binds.
- When the original screen's widgets or rows change (world list finished loading, a server was added or removed), `uiux:screen` fires a `vanilla` event; rebuild the rows then.
- `uiux:screen.vanillaValue('tabs.0.type')` reads a value from the original screen (text, numbers, enum names, item ids, lists), through the same [readable members](#readable-members). The built-in advancement tabs use it.
- Put row elements inside an `overflow: hidden` element bound to the list to clip them to the list's rectangle. Input to widgets inside a list goes through the list, as in vanilla.
  Widgets of rows that are scrolled out of view are moved off-screen.
- A text field the original screen focused first (world search) is focused in the replacement too. While key binds wait for a key, the original screen gets keys and mouse.
- A focused UIML text field (`<textfield>`, `<textarea>`, `<number>`) gets keys and typed characters before a linked vanilla text field (`vanilla="kind:edit"`).
  Clicking somewhere else unfocuses a linked text field, as clicking another widget does in vanilla. Fields that never lose focus in vanilla (chat input, anvil-style name fields) are the exception.
  When the UIML field lets go of focus (Esc, a click elsewhere, a click on a slot or a vanilla control), typing goes back to such a field.

### Backgrounds

`<screen use="...">` can reproduce vanilla backgrounds: `vanilla` draws the background the original screen drew, at that point in the order; `panorama`
draws only the title panorama (outside a world, no blur). The blur the original screen applies only "when it is the top screen" (pause) is lost, so write it
first: `use="blur, vanilla"`. Blur can be applied once per frame, so on screens that blur by themselves (options, ...) `blur, vanilla` skips the original background and logs a warning.

### Leaving parts to the original screen: vanilla-input, vanilla-paint

Screens that aren't made of vanilla widgets (chat, advancements) hand the parts vanilla draws and handles itself to the original screen, so those parts keep
following vanilla across game versions. This is the built-in chat screen:

```xml
<screen use="none" vanilla-input="true">
  <stack vanilla="screen" vanilla-paint="chat" />
  <stack vanilla="kind:edit" vanilla-render="true" />
  <stack vanilla="screen" vanilla-paint="commandSuggestions.extractRenderState" />
</screen>
```

- `<screen vanilla-input="true">`: keys, typed characters and mouse (press, release, drag, scroll) go to the original screen first; only what it does not use reaches the document. The exception is a focused document text field (`<textfield>`, `<number>`, `<textarea>`): while it has focus it gets keys and typed characters first, like a vanilla edit box, so a chat input line that never loses focus cannot take what you type into it. A press the original screen takes (the chat input line, a chat link) takes focus away from the document field, so later keys (Enter, Up for history) go to the original screen again.
  On container screens (inventory, chests, …) `vanilla-input` works together with `vanilla-slots="true"` (decoration mode, see [Screen ids](#screen-ids)); otherwise the input order of [Container screens](#container-screens) applies.
- Without `vanilla-input`, Tab, the arrow keys, Enter and Space that the document does not use go to the original screen, as in vanilla: Tab moves focus between the original screen's widgets (a list scrolls to the focused row) and Enter/Space press the focused widget. Bound widgets get `vanilla-focused="true"` while they have focus (sliders also get `vanilla-editing="true"` while Enter changes their value), so a pack can draw the focus look; `better_uiux:vanilla` draws it like vanilla. Esc still closes the replaced screen.
- `vanilla="screen"` binds to the original screen itself. `vanilla-paint="method"` on it draws just that part with the original screen's method (first argument the
  draw context, then mouse x, y and frame time); `path.method` works too. `vanilla-paint-layer="below"` draws under the document, otherwise it draws in document order.
- `vanilla-paint="chat"` is the chat screen's input bar background and chat history. With chat replaced, the history still shows in its "chat open" form (all lines, scrolling).
- `vanilla-paint` calls only `extractInside` and `extractTooltips` (advancements), `commandSuggestions.extractRenderState`, `chat`, and `extractBackground` on vanilla container screens ([1:1 with vanilla](#11-with-vanilla-vanilla-slots)). Other names are ignored with a warning.

## Screen behaviour

- Closing (Esc, `uiux:screen.back()`) works the way the original screen closes: options go back to their parent, pause goes back to the game.
- `<screen pause="true|false">` decides whether the game pauses in singleplayer. Without it, the original screen decides.
- After opening a sub-screen (options, a pack screen, ...) and coming back, the same replacement opens again, container screens (inventory, chests, ...) included: same recipe book and slots. A document with scripts is read again from its file and its scripts start over, so what they built is not doubled (typed text and scroll position start fresh too); a document without scripts keeps its state.
- `uiux:screen.openVanilla(id)` opens a vanilla screen without replacing it ([uiux:screen](Script-Modules#uiuxscreen)). It also stays vanilla when its sub-screens return to it (for example Options -> Video Settings -> Done).

## Container screens

<img src="images/Replacing-Vanilla-Screens-inventory.png" alt="The inventory replaced by the vanilla pack" width="49%"> <img src="images/Replacing-Vanilla-Screens-chest.png" alt="A chest replaced by the vanilla pack" width="49%">

Screens with a menu — inventory, chests, furnaces, mod containers — become a container screen that uses the same menu. Slot clicks, drag-splitting, double-click
collecting, number keys, dropping, and drawing items, tooltips and the carried item are all **done by vanilla**. The document only decides where slots go,
with `<item-slot>`, `<item-grid>` and `<player-model>` ([Built-in Tags → Inventory slots](Built-in-Tags#inventory-slots)).

```xml
<screen>
  <column class="panel" container-area="true">
    <item-slot slot="0" />
    <item-grid from="9" count="27" columns="9" />
    <player-model scale="30" />
  </column>
</screen>
```

- `<item-slot>` and `<item-grid>` draw vanilla-style slot frames (`frame="false"` to hide them). Slots with no place in the document are moved off-screen.
- Each menu slot goes to one cell. If two visible cells name the same slot, the first one keeps it (`<item-slot>` before `<item-grid>`, then document order) and the other cell stays empty.
  Cells whose number is not in the menu (for example `slot="500"` on a chest) also stay empty. Both cases give one document warning per element.
- Slots with no visible cell are only moved off-screen; they are still part of the menu. Shift-click quick-move (vanilla's `quickMoveStack`) can still move items into them,
  so place every slot the menu's quick-move can target, or accept that items may land in a slot the document does not show.
- Slots follow their elements every frame, so a grid inside a `<scroll>` moves with the scroll, and slots stay in place when `{binding}` text, the language,
  a late image size or a popover moves the layout. Moving (translating) an ancestor moves the slots too, also during transitions and `animate()`; under scale or rotate
  a slot is placed at the transformed cell centre, with one warning. Rows scrolled out of the viewport (even partly), hidden cells and cells covered by another element
  are moved off-screen, so they can't be seen or clicked over other UI. Elements drawn over slots must use `pointer-events: none`, or the covered slots are not usable
  (one warning per element) ([details](Built-in-Tags#on-a-replaced-container-screen)).
- Visible elements with `container-area` on (`container-area`, `=""` or `="true"`, read as in HTML: only `"false"` is off) make up the GUI area (hidden ones are ignored: a hidden ancestor, an inactive tab, a closed dialog, `visibility: hidden`, `opacity: 0`).
  Without any, it is the nearest element that contains all the slots
  (usually your panel), or else the rectangle around the slots. A slot always counts as inside. Clicking outside the area drops the carried item as in vanilla.
  The area is also the screen's `leftPos`/`topPos`/`imageWidth`/`imageHeight`, which recipe viewers (JEI, REI, EMI, ...) use to place their panels beside the GUI.
  Handlers a viewer registers for the original screen class (exclusion areas, click areas such as the furnace arrow, the recipe book handler) do not attach to the
  replacement screen. Mods can pass `UiContainerScreen.extraAreas()` (the open recipe book, the effects column, document elements outside the GUI area) to a viewer as exclusion areas.
  Things a viewer registers for one vanilla screen class (click areas such as the furnace arrow, extra areas to avoid) may not apply to the replacing screen.
  With `vanilla-slots`, the original screen decides what is outside, and `container-area` elements add to it.
  A document with no `container-area` at all gets a hint about this fallback, in the log and the dev error badge only.
- Mouse input over a slot goes to vanilla. `pointerdown`, `pointerup` and `click` over a slot don't reach the document, so a script can't cancel a slot click there;
  hovering, `:hover`, `pointermove`, `pointerenter` and `pointerleave` still do. Elsewhere the document goes first only over something that takes the press: a button or `onClick`, an input widget
  (a `<scroll>` only on its scrollbar, `<tabs>` only on a tab header), an element with its own pointer/click listener, or a `context-menu` (the root's too, for the right button).
  On empty space, a screen-filling `<scroll>` body or a display-only widget, vanilla goes first (dropping the carried item outside the GUI area) and the document still gets the pointerdown.
  A document- or window-level listener alone does not take clicks away from vanilla ([Scripting](Scripting#events)).
- The mouse wheel over a slot first goes to vanilla (a bundle picks its item), and otherwise to the document, so a scroll full of slots scrolls over its slots.
- While a dropdown (`<select>`, color picker, ...) or a modal `<dialog>` is open, all mouse input goes to the document first, and so does input inside an open `<popover>`:
  the slots under them are not hovered, clicked or given a tooltip. A press on a slot outside an open popover closes the popover and still reaches the slot.
- Clicking a slot, the recipe book or a bound vanilla widget, or leaving the screen (a sub-screen, Options, JEI), takes focus away from the document's text fields.
  A linked vanilla field that keeps its focus then gets the typing back.
- Keys go first to the field being typed in: the document's `<textfield>`, `<textarea>` or `<number>`, or a linked vanilla text field (`vanilla="kind:edit"`).
  It gets every key, including E, Q and number keys, before the recipe book shortcuts (T, ...) and the container keys. Otherwise a focused document widget
  (checkbox, slider, select) gets the key first, and anything it does not use goes on. When no text field has focus, the vanilla container keys (E, Q, 1-9, F, pick block)
  go to vanilla. Other keys go to the document even when nothing is focused, so `<shortcut>`, keydown listeners and Tab work. Esc first closes an open popover or dropdown;
  the next Esc closes the screen.
- While a modal dialog or a dropdown is open, keys go to the document first and every key except Esc is blocked: the container keys and recipe book shortcuts do nothing,
  and keys, typed characters and IME composition do not reach the recipe book or other mods' widgets under it. Esc still closes the screen (after closing a dropdown).
- Dropdown lists, tooltips, toasts, popovers and modal dialogs are drawn above the slots and items, but below the item on the cursor. This holds wherever they are
  in the document, including inside `<for>`/`<if>` bodies, ones a script creates and dialogs nested in other elements. They keep their ancestors' opacity, transform and clipping.
- The original screen keeps ticking, opening and closing behind the replacement, on both loaders: beacon power and confirm buttons, the smithing table's cycling icons, the switch to the creative inventory when the game mode changes, and a mod screen's own container tick and clean-up all work. Elements bound with `vanilla="..."` follow that state (a beacon's confirm button becomes active once a payment is in the slot). If a mod screen overrides `onClose`, Esc runs it. `screen.close()`, `game.resume()` and `inventory.close()` always go back to the game, as they do for the screen when it is not replaced.

### Slot numbers

`slot` and `from` are numbers of the screen's menu, so the same number is a different slot on the inventory, a chest and a furnace.
The tables for each menu are in [Built-in Tags → Slot numbers](Built-in-Tags#slot-numbers). Two helpers make one document fit several menus:

- `numbering="inventory"` numbers the player's own inventory the same way on every menu (0–8 hotbar, 9–35 main, 36–39 armour, 40 offhand).
  The cells are placed on the menu's matching slots. Armour and offhand cells on a chest have no menu slot; they show the player's items without clicks.
- The document gets `{menu.size}`, `{menu.containerSlots}` (slots that are not the player's inventory) and `{menu.rows}` (chest rows).
- `{container.name}` is the screen title: the name given with a name tag (a chest renamed "Loot"), otherwise the default name in the player's language ("Chest").
  `{container.customName}` is only the name-tag name (empty otherwise), and `{menu.title}` is the same as `{container.name}`. Example: `<label text="{container.name}"/>`.

This chest document fits every chest from 1 to 6 rows:

```xml
<screen use="none">
  <column class="panel" container-area="true" gap="4">
    <item-grid from="0" count="{menu.containerSlots}" columns="9" />
    <item-grid numbering="inventory" from="9" count="27" />
    <item-grid numbering="inventory" from="0" count="9" />
  </column>
</screen>
```

For a mod container, use menu numbers. A mod whose player slots don't use the player's inventory directly (for example through a NeoForge item handler)
can't be matched by `numbering="inventory"`: you get one warning, and that menu's player slots are not placed.

### 1:1 with vanilla: vanilla-slots

`<screen vanilla-slots="true">` leaves the slots where vanilla puts them, and the GUI area (`leftPos`/`topPos`/`imageWidth`/`imageHeight`) follows the
original screen every frame. The document only draws.

`<item-slot>`/`<item-grid>` positions are not used here: vanilla keeps every slot in its own place, so these tags only draw an empty frame, and each one gives a document warning.
(`numbering="inventory"` cells the menu doesn't have, such as armour on a chest, still show the player's items.)
Use `vanilla="screen"` and the screen's own background for the slot look.

The built-in container documents use `use="none"`: the container screen already dims the world before the document draws, as vanilla does, and vanilla
container screens are not blurred. The default `blur` would blur the world as well.

This is the built-in furnace screen, shortened:

```xml
<screen vanilla-slots="true" use="none">
  <stack class="gui" vanilla="screen">
    <image class="bg" vanilla-field="texture" />
    <stack class="burn-clip" vanilla-field="menu.getBurnProgress" vanilla-scale="width 24">
      <image class="burn-sprite" vanilla-field="burnProgressSprite" vanilla-sprite="" />
    </stack>
    <label vanilla-field="title" vanilla-left="titleLabelX" vanilla-top="titleLabelY" />
  </stack>
  <stack vanilla="type:ImageButton" vanilla-render="true" />
</screen>
```

- `vanilla="screen"` is the GUI area here; `vanilla-field` inside it reads the screen's values (title, `menu.isLit`, `containerRows`, the background `texture`, ...).
- `vanilla-scale="property factor [add]"` turns a number into `ceil(value × factor) + add` px on that property (progress bars, a height per chest row).
  Put a sprite in an `overflow: hidden` box to show only part of it (furnace flame, arrow).
- `vanilla-left` / `vanilla-top` use a number field (`titleLabelX`, ...) as the position.
- If the original screen has a recipe book (inventory, furnace, crafting table), its recipe book handles drawing, input, ghost recipes and recipe updates from
  the server, and the inventory's status-effect list is drawn by the original screen too (the HUD effect icons hide, as in vanilla). The built-in inventory, chest and furnace screens work this way.
  The recipe book only works with `vanilla-slots`: in a document that moves the slots, an element bound to the recipe book button (`vanilla="type:ImageButton"`) is hidden with a warning.
- `<screen vanilla-slots="true" use="vanilla">` draws the original screen's whole background as the `vanilla` layer: the GUI texture plus what vanilla draws only there
  (brewing bubbles and fuel, the smithing table preview, the cartography table map, the grindstone error icon). The world is dimmed once, as in vanilla.
  Without `vanilla-slots` the layer is skipped with a warning, because the original screen draws its background at its own place. On the inventory the player model drawn this way does not follow the mouse.
- `vanilla-paint="extractBackground" vanilla-paint-layer="below"` on the `vanilla="screen"` element also draws the original background under the document, but it dims the world a second time; prefer `use="vanilla"`.

## Vanilla GUI sprites

`sprite:<id>` draws a sprite from the game's GUI atlas, with the sprite's own scaling (nine-slice, tile):

```xml
<screen>
  <stack class="mc-btn"><image src="sprite:minecraft:widget/button" /><label text="Play" /></stack>
</screen>
```

It works in CSS too, so each state can use a different sprite:

```css
.mc-btn > image { width: fill; height: fill; src: "sprite:minecraft:widget/button"; }
.mc-btn:hover > image { src: "sprite:minecraft:widget/button_highlighted"; }
```

Sprites are drawn over the whole box at once, without rounded corners or colour filters (`tint` does apply).

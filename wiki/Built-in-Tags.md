**English** · [한국어](Built-in-Tags-ko)

# Built-in Tags

![Widgets from the built-in API demo](images/Built-in-Tags-widgets.png)

Every tag built into Better UI/UX, with its own attributes and behaviour. All drawn tags also take the
[common attributes](UIML-Reference#common-attributes) (`id class style tooltip enabled visible onClick context-menu name type container-area`) and any CSS property as an attribute.
The language itself — events, bindings, reuse, directives — is in [UIML Reference](UIML-Reference).

`/uiux open widgets` opens a demo screen with most of these tags.

## Input

The value of an input lives in its attributes (`value`, `checked`), so selectors, scripts and Java see it like any other attribute.
When the user changes it, `onChange` runs. All of them accept `enabled="false"`.

| Tag | Attributes | Behaviour |
|---|---|---|
| `checkbox` | `text` `checked` `required` `onChange` | Click, Enter or Space toggles `checked` |
| `toggle` | `text` `checked` `required` `onChange` | On/off switch with the same value as a checkbox. Click, Enter, Space; ← turns off, → turns on |
| `radio` | `text` `checked` `group` `required` `onChange` | Only one radio of the same `group` is on |
| `slider` | `min` (0) `max` (100) `step` (1) `value` `text` `show-value` `required` `onChange` | Drag, or when focused ←/→ (Shift ×10), Home/End, mouse wheel. Shows `text: value`; with `show-value="false"` only `text` (when your text already contains the value) |
| `number` | `value` `min` `max` `step` (1) `readonly` `required` `onChange` `onSubmit` | Number field with +/− buttons, wheel, ↑/↓ (Shift ×10), Home/End (min/max). Typed numbers are snapped to range and step on Enter or when focus leaves; Esc cancels. From a value off the step grid, one step goes to the next valid value in that direction |
| `textfield` | `value` `placeholder` `maxlength` (256) `readonly` `required` `onChange` `onSubmit` | One-line text. Selection, copy/paste and IME work as in the chat box. Enter runs `onSubmit` |
| `textarea` | `value` `placeholder` `rows` (4) `maxlength` (2048) `readonly` `required` `onChange` `onSubmit` | Multi-line text. Long lines wrap at words and the box scrolls (wheel). Enter adds a line, **Ctrl+Enter runs `onSubmit`**. ↑/↓ move by visible line, Home/End to the line's start/end (with Ctrl: the whole text) |
| `select` | `options` `values` `value` `placeholder` `required` `onChange` | Drop-down. `options` is a comma-separated list. With `values`, `options` are the labels shown and `value` gets the matching entry of `values` — so labels can be translated with `{t:key}` while the value stays the same. ↑/↓ change the value directly |
| `color-input` | `value` `alpha` `required` `onChange` | Colour swatch and text, `#RRGGBB` (`#RRGGBBAA` with transparency). Click, Enter or Space opens a picker: saturation/brightness square, hue bar and, with `alpha="true"`, an alpha bar. Outside click, Esc or Enter closes it |
| `keybind` | `value` `placeholder` `required` `onChange` | Captures one key. Click, Enter or Space starts listening; the next key, with modifiers, becomes the value (`ctrl+k`, `shift+f1` — the same format as `<shortcut key>`). While listening, Esc cancels and Backspace/Delete clears |

Numbers in brackets are defaults.

`checked`, `readonly` and `required` (and `container-area`) are read as in HTML: the attribute is on when it is there and not `"false"` (any case). `checked`, `checked=""`, `checked="true"` and `checked="checked"` are all on;
leave it out or write `"false"` for off. Any other value (`checked="no"`) also counts as on, and the [lint](UIML-Reference#lint) says so.
A one-way binding (`checked="{opt.on}"`, `readonly="{locked}"`, `required="{need}"`) is resolved first, so the widget, form values, the narrator and `el.checked` follow the data.
A binding with no value yet counts as off. Selectors (`:checked`, `:read-only`, `:required`) see only the real attribute, so they treat a one-way bound flag as off.
If styles should follow the data, use a two-way binding (`checked="{=opt.on}"`), which writes the real attribute.

`readonly` on `<textfield>` and `<textarea>` keeps the caret, selection, copying (Ctrl+A, Ctrl+C) and submitting (`onSubmit`: Enter, Ctrl+Enter in a textarea),
but typing, pasting, cutting, deleting, new lines and IME input don't change the value. Letter keys go on to the game, as with a vanilla text box that can't be edited
(E still closes a container screen). It matches `:read-only`, and `required` skips it. Scripts can still set `value`.
`:read-write` matches only an enabled `<textfield>` or `<textarea>` without `readonly`. Everything else matches `:read-only`, including `<textfield enabled="false">` and every `<number>`.
Selectors read a one-way bound `readonly="{locked}"` as off (see above), so that field matches `:read-write`. Write `readonly="{=locked}"` if styles should follow.
Adding or removing `readonly` while the field has focus takes effect from the next frame: typing and IME switch on or off without refocusing.

`readonly` on `<number>` keeps the value as it is: typing, the +/− buttons, the wheel and the arrow keys don't change it.
A read-only field gets no `beforeinput` event. Scripts read and set the flag with `el.readOnly`.

**Keyboard**: Tab / Shift+Tab move focus (buttons too — Enter or Space presses them), Esc releases focus. A `<scroll>`/`<list>` scrolls so that the element Tab moves to is fully visible.

**Colours** of the built-in widgets are set with style properties: `fill-color` (slider), `bar-color` (progress), `check-color` (checkbox, radio, toggle — `accent-color` also works for toggle),
`border-color`, `background-color`, `color`. See [UICSS Reference](UICSS-Reference).

## Layout and display

### Containers

| Tag | Attributes | Behaviour |
|---|---|---|
| `panel`, `stack` | | Children are placed independently with `anchor` and `x`/`y`, and may overlap |
| `row` | | Lays children out left to right (flex). `gap`, `justify`, `align` and the other flex properties apply |
| `column` | | Lays children out top to bottom (flex) |
| `grid` | `columns` (2) | Cells in a grid. Column widths and row heights follow the largest child in them. `grid-template-columns` and friends also work |
| `scroll` | `direction` (`vertical`, `horizontal`) | Scroll container: wheel and draggable bar; it does not grow with its content. Vertical stacks children like `column`. `horizontal` places children side by side and scrolls sideways (bar at the bottom, wheel scrolls sideways, height = tallest child + bar). Bar look: `scrollbar-*` properties |
| `tabs` + `tab` | `title` on `tab` | Click a header to switch tabs. A `tab` fills the tab area by default. Without `title`, the header shows the tab's `id`, or "Tab N" |
| `dialog` | `modal` (true) | Box centred on the screen. A modal dialog darkens the screen behind it (`backdrop` colour) and blocks clicks outside; `modal="false"` does neither, like a non-modal HTML dialog |
| `spacer` | | Empty space. `width="fill"`/`height="fill"` pushes siblings apart |
| `separator` | | Divider: horizontal inside a column, vertical inside a row |

The root tags `<screen>` and `<hud>` and their attributes are in [UIML Reference → Root attributes](UIML-Reference#root-attributes).

### Display

| Tag | Attributes | Behaviour |
|---|---|---|
| `label` | `text` | Text |
| `button` | `text` | Push button. Runs `onClick` on click or Enter/Space when focused |
| `image` | `src` `uv` `tex` | Picture. `src` is a pack path, a game texture (`minecraft:textures/...`), `sprite:` for GUI sprites, `file:` for `config/better-uiux/images` ([Images, Video and Audio](Images-Video-Audio)). `uv="u v w h"` draws only that region of a texture whose size is `tex="w h"`. Colour it with `tint` |
| `icon` | `src` or `item`, `size` (16), `uv` `tex` | Square icon: `src` as for `image`, or `item` for an item icon. `tint` colours it |
| `item` | `item` `count` `size` (16) | Item icon (`item="minecraft:diamond"`). Scales to the box and is centred; `count` of 2 or more is drawn as in the inventory |
| `progress` | `value` `min` (0) `max` (100) `text` | Progress bar; bind it like `value="{player.health}"` |
| `rich-text` | `text` or `json`, `max-lines` `shadow` | Game-formatted text, as in server MOTDs and chat: colours, bold, italic, underline, strikethrough, obfuscated, fonts. `text="§aGreen §lbold"` or `json='{"text":"Hi","color":"gold"}'`. Unformatted parts use CSS `color`; lines wrap to the box width, `max-lines` limits them, `shadow="false"` turns off the shadow |

`onClick` works on any element. To build a custom button, put it on a container: a click on a child goes to the nearest ancestor with `onClick`.

```xml
<screen>
  <stack onClick="script:go" width="60" height="20">
    <image src="sprite:minecraft:widget/button" width="fill" height="fill"/>
    <label text="Go" anchor="center"/>
  </stack>
</screen>
```

### Media and 3D

| Tag | Attributes | Behaviour |
|---|---|---|
| `video` | `src` `autoplay` `loop` `muted` `controls` `volume` `poster` `category` `playbackrate` `preservespitch` | Plays a video file. Without attributes it plays automatically, looped and muted |
| `audio` | the same as `video` | Plays sound. Without `controls` it is invisible and takes no space |
| `mc-viewer` | `light` (`3d`, `flat`, `entity`) | Shows a virtual Minecraft world a script built, in an isometric view; drag to rotate, wheel to zoom. Scripts attach a world with `world.attach('#id')` |

Formats, decoders and the full meaning of each media attribute: [Images, Video and Audio](Images-Video-Audio). Building worlds: [MC Viewer](MC-Viewer).

### Replaced and container screens

`mod-widgets` only does something on a screen that replaces a vanilla screen ([Replacing Vanilla Screens](Replacing-Vanilla-Screens)).
The slot tags `item-slot`, `item-grid` and `player-model` work on every screen and on the HUD: see [Inventory slots](#inventory-slots) below.

| Tag | Attributes | Behaviour |
|---|---|---|
| `mod-widgets` | `direction` (`column`, `row`) `fill` `mod` `exclude` | Place for buttons other mods added to the replaced screen. `row` wraps to the next line when full; `fill="true"` stretches widgets to the width in a column; `mod`/`exclude` pick or drop widgets by mod id or translation key (comma-separated). `gap` defaults to 4 |

`container-area` (`container-area=""` or `"true"`, any element) marks the GUI area of a replaced container screen ([Container screens](Replacing-Vanilla-Screens#container-screens)).

### Document tags

These don't draw anything; they are covered in [UIML Reference](UIML-Reference).

| Tag | Attributes | See |
|---|---|---|
| `style` | `scoped` `type` | [Files and root tags](UIML-Reference#files-and-root-tags), [Components](UIML-Reference#components) |
| `link` | `rel` `href` | [Files and root tags](UIML-Reference#files-and-root-tags) |
| `script` | `src` `type` | [Scripting](Scripting) |
| `include`, `fragment` | `src` + parameters | [include](UIML-Reference#include) |
| `template`, `use` | `id`; `template` + parameters | [template and use](UIML-Reference#template-and-use) |
| `slot` | `name` | [Slots](UIML-Reference#slots) |
| `import`, `component` | `src` `as`; parameters, `required` | [Components](UIML-Reference#components) |
| `for`, `for-empty` | `each` `as` `index` `key` | [Directives](UIML-Reference#directives-for-and-if) |
| `if`, `else-if`, `else` | `test` | [Directives](UIML-Reference#directives-for-and-if) |
| `shortcut` | `key` `onPress` `enabled` | [&lt;shortcut&gt;](#shortcut) below |

## Inventory slots

| Tag | Attributes | Behaviour |
|---|---|---|
| `item-slot` | `slot` `numbering` (`menu`, `inventory`) `frame` `items` `interactive` | One slot, by number, in an 18×18 cell. `frame="false"` hides the vanilla slot frame (for a background image that has its own). `interactive="true"` lets it be clicked ([below](#clicking-inventory-slots)) |
| `item-grid` | `from` `count` `columns` (9) `numbering` `frame` `items` `interactive` | `count` slots in a row of numbers starting at `from`, in 18×18 cells, `columns` cells per line. `items` fills them from a list ([below](#slots-filled-by-a-script-or-java)) |
| `player-model` | `scale` (30) | The player model, drawn as in the vanilla inventory |

```xml
<hud hide="minecraft:hotbar">
  <item-grid anchor="bottom" y="-2" numbering="inventory" from="0" count="9"/>
</hud>
```

### Where they work

The tags work on every screen and on the HUD. What they do depends on where the document is:

| Where | Items and tooltips | Clicks | `player-model` |
|---|---|---|---|
| A replaced container screen ([Container screens](Replacing-Vanilla-Screens#container-screens)), cells of its menu | The vanilla slot moves into the cell. Vanilla draws the item, highlight, tooltip and carried item; the tag draws only the frame | Vanilla (dragging, Q, number keys, …) | Looks at the mouse |
| A replaced container screen, `numbering="inventory"` cells its menu doesn't have (armour and offhand in a chest) | The tag draws the player's own item and tooltip | No | — |
| Pack screens, screens a server opened, replaced menu screens (pause, options, …), a screen opened over a vanilla chest | The tag draws the player's own inventory (never the open chest) and the vanilla item tooltip | Only `interactive="true"` cells, and never over an open chest ([below](#clicking-inventory-slots)) | Looks at the mouse |
| HUD | The tag draws the items, no tooltip | No | Faces forward; looks at the cursor while the HUD mouse key is held |
| In-game editor | The tag draws the items, no tooltip | No | Faces forward |
| No world (title screen, world list) | Empty frames | No | Not drawn |

When the tag draws an item itself, it draws the real stack: count, durability bar and cooldown, as in the vanilla inventory. An empty armour or offhand slot shows
the vanilla empty-slot icon. The items are read every frame, so they follow pickups and moves without a script.

Outside a replaced container screen the tags only show items: a click on them goes to the element around them, and scripts get the usual pointer events.
`el.click()` doesn't press a slot. To move items from a script, use [`uiux:inventory`](Script-Modules#uiuxinventory).

### Slot numbers

By default (`numbering="menu"`) a number is a **menu slot**. On a replaced container screen that is the screen's menu. Everywhere else it is always the player's
own inventory menu, even while a chest is open below the screen. `uiux:inventory` always numbers the open menu, so its numbers are the same only on a replaced
container screen or while no other container is open.

| Menu | Slots |
|---|---|
| Player inventory (`InventoryMenu`) | 0 crafting result, 1–4 the 2×2 crafting grid, 5–8 armour (head to feet), 9–35 main inventory, 36–44 hotbar, 45 offhand |
| Chest, barrel, … with R rows | 0 to 9R−1 the chest, then 27 main inventory slots, then 9 hotbar slots. A 3-row chest: 0–26 chest, 27–53 main, 54–62 hotbar |
| Furnace, blast furnace, smoker | 0 ingredient, 1 fuel, 2 result, 3–29 main inventory, 30–38 hotbar. No armour or offhand slots |

With `numbering="inventory"` a number is a slot of the **player's inventory**, the same on every menu:

| Number | Slot |
|---|---|
| 0–8 | Hotbar, left to right. The selected slot is `{player.slot - 1}` |
| 9–35 | Main inventory, top row first |
| 36, 37, 38, 39 | Feet, legs, chest, head. For the vanilla order (head first) write 39, 38, 37, 36 |
| 40 | Offhand |

The tag finds the menu slot that holds that inventory slot, so one "player inventory" block works on the inventory screen, chests, furnaces, pack screens and the HUD:

```xml
<column gap="4">
  <item-grid numbering="inventory" from="9" count="27"/>
  <item-grid numbering="inventory" from="0" count="9"/>
</column>
```

- The same number means different slots in the two systems. `<item-grid from="9" count="27">` is the main inventory only on the inventory screen:
  on a 3-row chest it starts in the chest, and on a furnace it is off by six.
- The 2×2 crafting grid and its result have no inventory number; use menu numbers 0–4.
- A mod container whose player slots don't use the player's inventory directly (for example a NeoForge item handler) gets one warning for `numbering="inventory"`:
  its cells only show the items, and that menu's own player slots are not placed. Use menu numbers for such containers.

### Values and bindings

- `slot`, `from`, `count`, `columns` and `numbering` accept `{bindings}`, expressions and `<for>` variables (for example `count="{rows * 9}"`,
  `<for each="{list}" index="i"><item-slot slot="{i}"/></for>`). Write spaces in expressions (`{player.slot - 1}`, `{start + 9}`).
- A replaced container screen's document also gets `{menu.size}` (all slots), `{menu.containerSlots}` (slots that are not the player's inventory) and
  `{menu.rows}` (chest rows, 0 for other menus). One document then fits chests of 1 to 6 rows: `<item-grid count="{menu.containerSlots}"/>`.
  Other documents don't have these values, so such a `count` is 0 there.
- `count` is cut to the size of its numbering: the menu's slots on a replaced container screen, 46 elsewhere, 41 with `numbering="inventory"`. `columns` is cut to 1–64.
  A `count` above that size or `columns` above 64 gives one warning. A negative `count` (cut to 0) and `columns` below 1 (cut to 1) are cut without a warning.
- `from` is not cut. A cell whose number is outside the numbering stays empty and keeps its place: `from="-2"` puts slot 0 in the third cell (no warning;
  only numbers past the end get a warning). An `<item-slot>` whose `slot` is missing, not a number or outside the numbering draws an empty frame, with one warning.
- `scale` on `<player-model>` is cut to 1–200, with a warning. On this tag it is the model size, not the CSS `scale` transform.

### On a replaced container screen

The vanilla slot follows the cell where the document draws it, every frame. Slot cells follow ancestor translations; scale and rotation are
approximated at the transformed cell centre (with one warning). A cell cannot be used (its slot goes off-screen) when it is hidden (`display: none`, `visible="false"`,
an inactive tab or closed dialog, `visibility: hidden`, or `opacity: 0` on it or an ancestor, including values set by animations, transitions and `:hover`/`:focus` rules; a translucent cell keeps its slot and the item is drawn as translucent),
when it is clipped by a `<scroll>`, `<list>` or `overflow: hidden` ancestor (a half-visible cell counts as clipped), or when a box drawn above it at the cell centre
takes the pointer and paints something there (a background, a button, text, an image or a widget). A covered cell adds one warning per element.
Layout boxes without a background, such as an overlay row that only positions a button, do not hide the cells under them. To put a decoration over slots, give it `pointer-events: none`.

- If two visible cells name the same slot, the first one keeps it (`<item-slot>` before `<item-grid>`, then document order); the other cell stays empty, with a warning.
- With `<screen vanilla-slots="true">` vanilla keeps every slot in its place: cells of the menu only draw a frame, with a warning. `numbering="inventory"` cells the menu
  doesn't have still show the player's items.
- Hidden `container-area` elements don't count for the GUI area ([Container screens](Replacing-Vanilla-Screens#container-screens)).

### Tooltips

If the slot element or one of its ancestors has a `tooltip` attribute, that tooltip is shown and the vanilla item tooltip is not.
`tooltip=""` only hides the vanilla tooltip. Without the attribute the vanilla item tooltip shows as usual. No vanilla tooltip shows under an open dropdown, modal dialog or popover.
Outside a replaced container screen the tag shows the item tooltip only while the real mouse is over the cell and the document is the screen on top (so never on a HUD).

### player-model

The model looks at the mouse. Where there is no mouse (the in-game editor, under the error panel, a HUD while the HUD mouse key is up) it faces forward. It follows ancestor translations and
even scaling (`translate`, `scale`); while an ancestor is rotated, skewed, flipped or scaled unevenly it is not drawn, with one warning. Without a player (title screen) nothing is drawn.
A model whose box, after those moves and scaling, is larger than the screen (a large CSS `scale`, `width` or `height`) is not drawn either, with one warning:
vanilla would build a picture of that size.

### Clicking inventory slots

Outside a replaced container screen, `interactive="true"` cells take clicks like the vanilla inventory: left click picks up or puts down the stack,
right click half of it or one item, Shift+click moves the stack between the hotbar and the main inventory. Holding an item, drag over cells to split it evenly
(left button) or one per cell (right button); double-click a cell to gather the same items (with Shift: move all of them). The carried item is drawn at the mouse,
and the cell under the mouse is highlighted. Dragging works across several `interactive` elements.
Over a cell, the drop key (Q) throws one item and Ctrl+Q the whole stack; with an empty hand the hotbar keys (1-9) and the offhand key (F) swap the cell
with that hotbar slot or the offhand, also when those keys are bound to mouse buttons. Clicking outside while holding an item throws it (left: the stack, right: one):
outside means outside the visible `container-area="true"` elements, or, if the document has none, a press that hits no element at all (between cells or on a panel is not outside).

```xml
<item-grid numbering="inventory" from="0" count="9" interactive="true"/>
<item-grid numbering="inventory" from="9" count="27" interactive="true"/>
```

- Clicks only go through when the screen on top is this pack screen, the in-game editor is closed, the open menu is the player's inventory
  (not over an open chest), the player is alive, not a spectator and not in creative mode, and a singleplayer game is not paused. Otherwise the cell only shows the item.
- Replaced menu screens (pause, options, …) allow clicks only when the pack is named in `[screens] packs` or comes from a mod jar, not when it is only enabled through `"*"` ([Turning it on](Replacing-Vanilla-Screens#turning-it-on)).
  On a replaced container screen the attribute has no effect (one warning): vanilla already handles clicks on its slots.
- On slots filled with `items` the attribute has no effect either (one warning): their clicks are `slotclick` events ([below](#slots-filled-by-a-script-or-java)).
- The crafting result and the 2×2 crafting grid (menu numbers 0-4) can't be clicked. The middle button (creative pick) is not supported.
- Keys go to the cells only when the document didn't use them: a focused text field, a `<shortcut>` or a `keydown` handler that calls `preventDefault()` keeps them.
- A script can stop a click with `preventDefault()` in `pointerdown`. A script can't click a cell itself.
- When the screen closes on its own (Esc with no parent screen, `screen.close()`), the carried item goes back into the inventory.

### Slots filled by a script or Java

With `items="{binding}"` the slots show a list from the document instead of an inventory. The game's inventory is not touched:
clicks are reported, and your script or mod changes the list (moving, stacking, buying …).

```xml
<item-grid items="{shop.items}" count="9" columns="9"/>   <!-- from = first list index (0), count = cells (default: to the end of the list) -->
<item-slot items="{shop.items}" slot="2"/>                <!-- slot = list index (0) -->
```

```js
document.data.shop = { items: [
  { id: 'minecraft:diamond_sword', name: 'Excalibur', enchanted: true },
  null,                                      // an empty slot
  'minecraft:apple',                         // an id alone: one item
  { id: 'minecraft:emerald', count: 12, damage: 0 },
] };
document.querySelector('item-grid').addEventListener('slotclick', e => console.log(e.index, e.button, e.shift, e.item));
```

- Entries: `null` (empty), an item id, or `{id, count, name, enchanted, damage}`. From Java also an `ItemStack`: `doc.set("shop.items", List.of(...))`
  or a binding/data source. An unknown id leaves the slot empty with one warning. At most 1024 entries.
- Slots draw like inventory slots: count, durability bar, enchantment glint, the vanilla tooltip on hover, and they fade with `opacity`.
- Clicking a slot sends `slotclick` to scripts (`index` in the list, `button` 0 left / 1 middle / 2 right as in the DOM, `shift`, `item` as given; it bubbles) and `UiEvent.Type.SLOT_CLICK` to Java
  (`ev.slot()`, `ev.button()`, `ev.shift()`, `ev.item()`). Clicks between slots go to the elements behind.
- The game inventory never changes. Inside the handler you change the list yourself:
  - `e.setItem(value)` replaces the clicked entry in the list the `items` binding points at (no need to assign `document.data` again; past the end, the list grows with empty slots).
  - The document has a **virtual cursor** for moving items between these slots: `e.carried` / `e.setCarried(value)`, or `document.slotCursor` anywhere.
    While it holds an item, the item follows the mouse like a carried item and slot tooltips are hidden. It is emptied when the screen closes; giving the item back is up to your script.
  - Java: `ev.carried()`, `ev.setCarried(v)`, `ev.setItem(v)`, `doc.slotCursor()` / `doc.setSlotCursor(v)`. `setItem` writes script data paths, or changes a modifiable `List` from a Java binding in place.
- **`pickup="true"`** gives the slots vanilla-like pick-up and place without a script: left click picks up, places, merges the same item up to its stack size, or swaps;
  right click picks up half or places one. Shift+click only sends the event. It runs after `slotclick`, and `e.preventDefault()` cancels it.
  Items move only between data slots of the same document.
  - While holding an item, **drag** across slots of the same grid and release: left spreads the stack evenly, right puts one in each (as in vanilla).
    The slots show the result while you drag, and the cursor shows what is left. Scripts get `slotdrag` (`indices` in the order you dragged, `button`,
    `carried`, `setCarried()`), Java gets `UiEvent.Type.SLOT_DRAG` (`ev.slots()`); `e.preventDefault()` cancels the split.
  - **Double-click**: click a stack to pick it up, then click again within 250 ms to collect the same item from every `pickup="true"` slot
    of the document, up to the stack size (partial stacks first). The second click is a `slotclick` with `detail` 2 (Java `ev.detail()`).

```html
<item-grid items="{bag}" count="9" pickup="true"/>
```
- On a replaced container screen these elements are never used for the menu's slots.
- Set `count` when the list length changes: the grid's size is measured at layout.

### Limits

- Outside a replaced container screen only `interactive="true"` cells take clicks, like the vanilla inventory except the middle button ([Clicking inventory slots](#clicking-inventory-slots)). For full inventory input, replace the container screen instead.
- Items fade with `opacity` (count and durability bar too). The model ignores `opacity`; both ignore `filter`.
- There is no hotbar "pop" animation when an item is picked up.
- In an `<item-grid>` click handler, the cell is `from + floor(offsetY / 18) * columns + floor(offsetX / 18)`; `offsetX`/`offsetY` don't account for CSS transforms.
- Other mods (recipe viewers, sorting mods) don't know about slots on a pack screen.

## <list>

A virtual-scrolling list: a `scroll` and a `<for>` in one. Only the visible rows (plus 3 above and below) are created; empty space above and below keeps the
scroll length right. There is no 1,000-item limit.

```xml
<screen>
  <list each="players" as="p" index="i" key="p.uuid" item-height="12" width="200" height="120">
    <row class="player"><label text="{i}. {p.name}"/></row>
  </list>
</screen>
```

| Attribute | Meaning |
|---|---|
| `item-height` | **Required.** Height of every row in pixels (all rows are the same height). Missing or invalid: 16, with a warning |
| `each` `as` `index` `key` | As for [`<for>`](UIML-Reference#directives-for-and-if) |

- A row's root element gets `item-height` as its height unless it sets `height` itself. Put spacing between rows inside the row (padding) — `gap` would break the scroll length.
- When you scroll, rows that stay visible keep their nodes; only rows at the edges are created or removed (matched by `key`, or by position without it).
- Scroll bar, wheel and `scrollbar-*` styles are the same as `scroll`.

## <popover>, context menus, toasts

### popover

```xml
<screen>
  <button id="more" text="..." onClick="script:toggleMenu"/>
  <popover id="menu" for="#more" placement="bottom" open="{=menuOpen}">
    <button text="Copy" onClick="script:copy"/>
    <button text="Delete" onClick="script:remove"/>
  </popover>
</screen>
```

| Attribute | Meaning |
|---|---|
| `open` | Shown only while `true` (an empty value or `open` also counts). Two-way `open="{=x}"` works |
| `for` | Selector of the element to attach to, e.g. `#more`. Without it the popover is centred on the screen |
| `placement` | Side of that element: `bottom` (default), `top`, `left`, `right` |

- Children stack vertically like a `column` (a menu). It has a default box look (dark background, border, padding).
- If it would leave the screen it flips to the other side, then is pushed inside the screen.
- **A click outside or Esc closes it** (`open="false"`, and the data too when two-way). Clicking the element it is attached to is not "outside" — that element's `onClick` opens and closes it.
- Opening from a script: `el.showPopover()`, `hidePopover()`, `togglePopover()`. Opening and closing fires a `toggle` event (`event.newState` is `open` or `closed`).
- **When the document is built, popovers move to the end of the document.** They draw on top of everything and are not clipped by a `scroll`,
  but their parent changes for selectors: write `#menu .item`, not `.toolbar .menu .item`. Popovers created inside `<for>` are not moved.

### Context menus

`context-menu="#id"` on any element opens that popover at the mouse when the element (or a child) is right-clicked:

```xml
<screen>
  <panel context-menu="#ctx" width="100" height="60"/>
  <popover id="ctx"><button text="Refresh" onClick="script:refresh"/></popover>
</screen>
```

### Toasts

Short notices from a script: `document.toast('Saved', {type: 'success', duration: 2000})`.

- They stack at the top right of the screen (at most 5; the oldest goes first) and fade out. They cannot be clicked.
- `type`: `info` (default), `success`, `warn` (or `warning`), `error` — sets the accent colour.
- `duration` in milliseconds: default 3 seconds, at most 30.

## <form>

```xml
<screen>
  <form onSubmit="script:save" gap="4">
    <textfield name="name" required="true" placeholder="Name"/>
    <number name="age" value="20" min="0" max="120"/>
    <toggle name="news" text="Send me news"/>
    <row gap="4"><button type="submit" text="Save"/><button type="reset" text="Reset"/></row>
  </form>
</screen>
```

A `form` stacks its children like a `column` and collects the values of the inputs inside it that have a `name`
(`textfield textarea number slider select checkbox toggle radio color-input keybind`; inputs of a nested form are left out):

| Input | Value |
|---|---|
| `textfield` `textarea` `select` `color-input` `keybind` | Text |
| `number` `slider` | Number (empty if not a number) |
| `checkbox` `toggle` | true/false. With a `value`: that text when on, left out when off |
| `radio` | The `value` (or `text`) of the checked radio with that `name` |

**Sending**: `<button type="submit">`, or Enter in a field of the form (when the field has no `onSubmit` of its own).

1. Inputs with `required` (`required=""`, `"true"` or `"required"`) that are empty (unchecked, for checkboxes; no radio of the name checked) and enabled stop the send. They get
   `aria-invalid="true"` (selector `:invalid`) and the first one is focused. The mark goes away as soon as the input is fixed.
   `required` works on every input listed above, and the lint and the XSD accept it on all of them. A `readonly` text field is skipped, as in HTML.
   `:required` and `:optional` follow the same rule.
2. Otherwise a `submit` event goes to scripts with `event.detail` = the values; `event.preventDefault()` stops it.
3. Then the form's `onSubmit` action runs.

**Resetting**: `<button type="reset">` puts every input back to its value when the screen opened and clears the `:invalid` marks. Two-way inputs (`{=path}`) reset their data too. Scripts get a `reset` event.

A button without `type` (or `type="button"`) does neither: it only runs its `onClick`. Submit and reset buttons run their `onClick` first.

## <shortcut>

```xml
<screen>
  <shortcut key="ctrl+s" onPress="script:save"/>
  <shortcut key="F1" onPress="script:help"/>
  <shortcut key="escape" onPress="close"/>
</screen>
```

| Attribute | Meaning |
|---|---|
| `key` | Modifiers and one key joined with `+` |
| `onPress` | Action, as for `onClick` (`script:name`, `close`, `server:name`, a mod action) |
| `enabled` | `false` turns it off. Bindings work (`enabled="{dirty}"`). A binding with no value yet counts as off |

- Modifiers: `ctrl` (`control`), `shift`, `alt` (`option`), `meta` (`cmd`, `command`, `super`).
- Keys, case-insensitive: letters and digits (`s`, `1`), `F1`–`F12`, key names such as `Enter`, `Tab`, `ArrowUp`, `Delete`, or key codes such as `KeyS`, `Digit1`.
  Short names: `esc space up down left right del return plus` (`ctrl++` also means Ctrl and plus).
- Letter keys match with or without Shift unless `shift` is written; for other keys Shift must match exactly.
- The focused widget gets the key first. **While anything is focused** (the user may be typing), only shortcuts with Ctrl, Alt or Meta work.
- A shortcut takes no space and can be placed anywhere. If several match, the first in document order runs.

## Narrator

With the game's narrator turned on, an element is read aloud **when it gets focus** (Tab, click) and **when the mouse moves onto something you can press**
(buttons, elements with `onClick`, inputs).

- What is read: name, role, state — for example `Sound, checkbox, on` or `Volume, slider, 30`.
- The name is the first of: `aria-label`, `text` or the text of child labels/buttons, `placeholder`, `tooltip`. Formatting codes (`§`) are removed.
- Roles: button, checkbox (also toggle), radio button, slider (also number), text field (also textarea), list (select). State: on/off, or the current value.
- Give image-only buttons a name: `aria-label="Open settings"`. Elements with `aria-hidden="true"` and everything inside them are not read.

## Java API

Mods can read and set input values, listen to change events, open popovers, show toasts, read and submit forms, change the narrator output, and register
their own tags with an attribute description so the lint and schema know them. See [Java API](Java-API).

## Not supported yet

- `<for-empty>` does not work after a `<list>`.
- Scripts cannot create `<list>` elements.

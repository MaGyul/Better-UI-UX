**English** · [한국어](Built-in-Tags-ko)

# Built-in Tags

Every tag built into Better UI/UX, with its own attributes and behaviour. All drawn tags also take the
[common attributes](UIML-Reference#common-attributes) (`id class style tooltip enabled visible onClick context-menu name type`) and any CSS property as an attribute.
The language itself — events, bindings, reuse, directives — is in [UIML Reference](UIML-Reference).

`/uiux open widgets` opens a demo screen with most of these tags.

## Input

The value of an input lives in its attributes (`value`, `checked`), so selectors, scripts and Java see it like any other attribute.
When the user changes it, `onChange` runs. All of them accept `enabled="false"`.

| Tag | Attributes | Behaviour |
|---|---|---|
| `checkbox` | `text` `checked` `onChange` | Click, Enter or Space toggles `checked` |
| `toggle` | `text` `checked` `onChange` | On/off switch with the same value as a checkbox. Click, Enter, Space; ← turns off, → turns on |
| `radio` | `text` `checked` `group` `onChange` | Only one radio of the same `group` is on |
| `slider` | `min` (0) `max` (100) `step` (1) `value` `text` `show-value` `onChange` | Drag, or when focused ←/→ (Shift ×10), Home/End, mouse wheel. Shows `text: value`; with `show-value="false"` only `text` (when your text already contains the value) |
| `number` | `value` `min` `max` `step` (1) `onChange` `onSubmit` | Number field with +/− buttons, wheel, ↑/↓ (Shift ×10), Home/End (min/max). Typed numbers are snapped to range and step on Enter or when focus leaves; Esc cancels. From a value off the step grid, one step goes to the next valid value in that direction |
| `textfield` | `value` `placeholder` `maxlength` (256) `readonly` `required` `onChange` `onSubmit` | One-line text. Selection, copy/paste and IME work as in the chat box. Enter runs `onSubmit` |
| `textarea` | `value` `placeholder` `rows` (4) `maxlength` (2048) `required` `onChange` `onSubmit` | Multi-line text. Long lines wrap at words and the box scrolls (wheel). Enter adds a line, **Ctrl+Enter runs `onSubmit`**. ↑/↓ move by visible line, Home/End to the line's start/end (with Ctrl: the whole text) |
| `select` | `options` `values` `value` `placeholder` `onChange` | Drop-down. `options` is a comma-separated list. With `values`, `options` are the labels shown and `value` gets the matching entry of `values` — so labels can be translated with `{t:key}` while the value stays the same. ↑/↓ change the value directly |
| `color-input` | `value` `alpha` `onChange` | Colour swatch and text, `#RRGGBB` (`#RRGGBBAA` with transparency). Click, Enter or Space opens a picker: saturation/brightness square, hue bar and, with `alpha="true"`, an alpha bar. Outside click, Esc or Enter closes it |
| `keybind` | `value` `placeholder` `onChange` | Captures one key. Click, Enter or Space starts listening; the next key, with modifiers, becomes the value (`ctrl+k`, `shift+f1` — the same format as `<shortcut key>`). While listening, Esc cancels and Backspace/Delete clears |

Numbers in brackets are defaults.

**Keyboard**: Tab / Shift+Tab move focus (buttons too — Enter or Space presses them), Esc releases focus.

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
| `dialog` | `modal` (true) | Box centred on the screen with the screen behind it darkened. When modal, clicks outside the dialog are blocked |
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
| `video` | `src` `autoplay` `loop` `muted` `controls` `volume` `poster` `category` | Plays a video file. Without attributes it plays automatically, looped and muted |
| `audio` | the same as `video` | Plays sound. Without `controls` it is invisible and takes no space |
| `mc-viewer` | `light` (`3d`, `flat`, `entity`) | Shows a virtual Minecraft world a script built, in an isometric view; drag to rotate, wheel to zoom. Scripts attach a world with `world.attach('#id')` |

Formats, decoders and the full meaning of each media attribute: [Images, Video and Audio](Images-Video-Audio). Building worlds: [MC Viewer](MC-Viewer).

### Replaced and container screens

These only do something on a screen that replaces a vanilla screen ([Replacing Vanilla Screens](Replacing-Vanilla-Screens)).

| Tag | Attributes | Behaviour |
|---|---|---|
| `mod-widgets` | `direction` (`column`, `row`) `fill` `mod` `exclude` | Place for buttons other mods added to the replaced screen. `row` wraps to the next line when full; `fill="true"` stretches widgets to the width in a column; `mod`/`exclude` pick or drop widgets by mod id or translation key (comma-separated). `gap` defaults to 4 |
| `item-slot` | `slot` `frame` | One slot of the container menu, by number. `frame="false"` hides the vanilla slot frame |
| `item-grid` | `from` `count` `columns` (9) `frame` | A run of consecutive slots in 18×18 cells. `count` is at most 256 and `columns` at most 64 (larger values are cut, with a warning). Cells whose slot number falls outside the menu stay empty: `from="-2"` puts slot 0 in the third cell (this is not warned about; only cell numbers past the end of the menu get a warning) |
| `player-model` | `scale` (30) | The player model, looking at the mouse |

`slot`, `from`, `count` and `columns` accept `{bindings}`, expressions and `<for>` variables (for example `count="{rows * 9}"`,
`<for each="{list}" index="i"><item-slot slot="{i}"/></for>`); write spaces in expressions (`{start + 9}`).

On a replaced container screen the vanilla slot follows the cell where the document draws it. Slot cells follow ancestor translations; scale and rotation are
approximated at the transformed cell centre (with one warning). A cell cannot be used (its slot goes off-screen) when it is hidden (`display: none`, `visible="false"`,
an inactive tab or closed dialog, `visibility: hidden`, or `opacity: 0` on it or an ancestor, including values set by animations, transitions and `:hover`/`:focus` rules),
when it is clipped by a `<scroll>`, `<list>` or `overflow: hidden` ancestor (a half-visible cell counts as clipped), or when a box drawn above it at the cell centre
takes the pointer and paints something there (a background, a button, text, an image or a widget). A covered cell adds one warning per element.
Layout boxes without a background, such as an overlay row that only positions a button, do not hide the cells under them. To put a decoration over slots, give it `pointer-events: none`.

Tooltips over item slots: if the slot element or one of its ancestors has a `tooltip` attribute, that tooltip is shown and the vanilla item tooltip is not.
`tooltip=""` only hides the vanilla tooltip. Without the attribute the vanilla item tooltip shows as usual. No vanilla tooltip shows under an open dropdown, modal dialog or popover.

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

1. Inputs with `required="true"` that are empty (unchecked, for checkboxes; no radio of the name checked) and enabled stop the send. They get
   `aria-invalid="true"` (selector `:invalid`) and the first one is focused. The mark goes away as soon as the input is fixed.
   `required` is declared only for `textfield` and `textarea`; on other inputs it works too, but the lint reports it as an unknown attribute.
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

- `readonly` on `<textfield>` is accepted and matches the `:read-only` selector, but does not stop typing yet. Use `enabled="false"` to block input.
- `<for-empty>` does not work after a `<list>`.
- Scripts cannot create `<list>` elements.

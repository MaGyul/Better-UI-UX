**English** · [한국어](UIML-Reference-ko)

# UIML Reference

UIML (`.uiml`) is the markup language for screens and HUDs. This page covers the language itself: files, attributes, events, bindings, expressions,
reuse and directives. What each tag does and which attributes it takes is in [Built-in Tags](Built-in-Tags). Styling is in [UICSS Reference](UICSS-Reference),
scripts in [Scripting](Scripting).

## Files and root tags

A `.uiml` file is XML. Its root tag decides what kind of file it is.

| Root | File kind | Used by |
|---|---|---|
| `<screen>` | A screen you open (`/uiux open`, a replaced vanilla screen) | — |
| `<hud>` | A HUD layer drawn over the game ([HUD](HUD)) | — |
| `<fragment>` | A piece of markup to paste in with `<include>` | [include](#include) |
| `<component>` | A custom tag to use after `<import>` | [Components](#components) |

Files live in a [UI pack](UI-Packs) (folders and relative paths allowed) or, in the older layout, as `config/better-uiux/ui/<id>.uiml` (no subfolders).

Elements can be nested at most 128 levels deep (the root is level 1). The limit applies to each file and again while `<include>`, `<use>` and components are expanded, so files that are each within the limit can still be rejected together. A deeper document is rejected with an XML error at the first element that goes over.

Inside a document, three tags pull in other files:

```xml
<style> .title { color: #FFFF55; } </style>   <!-- inline UICSS -->
<link rel="stylesheet" href="style.uicss"/>   <!-- rel may be left out; "style" also works -->
<script src="main.uijs"/>                      <!-- or code in the body of <script> -->
```

Paths follow the pack rules ([UI Packs → Paths inside a pack](UI-Packs#paths-inside-a-pack)). Scripts only run when scripting is enabled ([Scripting](Scripting)).

### Root attributes

| Attribute | On | Meaning |
|---|---|---|
| `use` | `<screen>`, `<hud>` | Background layers, drawn in the order written, separated by commas or spaces (below). Default `blur` on a screen; a `<hud>` draws only what you write, without `blur` |
| `title` | `<screen>` | The screen title the narrator reads when it opens (`{t:key}` and bindings work). Without it, a replaced screen keeps the original title |
| `pause` | `<screen>` | `true` pauses a single-player game while the screen is open. If left out, a replaced vanilla screen keeps the original's choice; otherwise the game is not paused |
| `hide` | `<hud>` | Vanilla HUD layers to hide while this HUD is shown, e.g. `hide="minecraft:hotbar, minecraft:health_bar"` ([HUD](HUD)) |

`use` values:

| Value | Draws |
|---|---|
| `blur` | Blurs what was drawn so far (the world, earlier layers) |
| `dim` | Darkens, with the same gradient as the vanilla in-game menu |
| `block:<id>` | Tiles a block texture: `block:minecraft:dirt`, or `block:dirt` for the `minecraft` namespace. Tile size and tint come from the `block-size` (default 32) and `block-tint` (default `#808080FF`) properties. Only block texture ids work here (not `file:`, `uipack:` or URLs) |
| `panorama` | No layer; with no world loaded, the title-screen panorama without blur |
| `vanilla` | When replacing a vanilla screen, the original screen's own background at that position. Its blur is not included, so write `use="blur, vanilla"` |
| `none` | Nothing (use it alone) |

Example: `use="block:minecraft:dirt, blur"` tiles dirt, then blurs it.

## Common attributes

Every element that is drawn accepts these:

| Attribute | Meaning |
|---|---|
| `id` | Unique name, for `#id` selectors, scripts and references like `for="#id"` |
| `class` | Space-separated classes for `.class` selectors |
| `style` | Inline UICSS: `style="color: red; padding: 4"` |
| `tooltip` | Shown when the mouse rests on the element. For a line break write `&#10;`, or use a translated string (`{t:key}`) that contains `\n` |
| `enabled` | `false` disables the element: no clicks, no focus, `:disabled` matches |
| `visible` | `false` hides the element and removes it from the layout |
| `onClick` | Action run when the element is clicked ([Events and actions](#events-and-actions)) |
| `context-menu` | `#id` of a `<popover>` opened at the mouse on right-click ([Built-in Tags](Built-in-Tags)) |
| `name` | Field name inside a `<form>` |
| `type` | `button`, `submit` or `reset` — what a button does inside a `<form>` |
| `container-area` | On (`container-area`, `container-area=""`, `"true"`; read as in HTML) makes the element part of the GUI area of a replaced container screen ([Container screens](Replacing-Vanilla-Screens#container-screens)); elsewhere it does nothing |

**Every CSS property is also an attribute.** `<row gap="4" background="#000">` is the same as setting those properties in a stylesheet.
From weakest to strongest: the tag's default style < XML attributes < stylesheet rules < `style=""`.

These attributes are never checked and can be used on any tag:

- `data-*` — your own data; scripts read it as `el.dataset`.
- `aria-*` — accessibility hints such as `aria-label`, `aria-hidden` (see [Built-in Tags → Narrator](Built-in-Tags#narrator)).
- `vanilla*` — links to the replaced vanilla screen ([Replacing Vanilla Screens](Replacing-Vanilla-Screens)).

## Events and actions

| Attribute | Fires when |
|---|---|
| `onClick` | The element is clicked, or a focused button gets Enter/Space. Works on any element, not just `<button>`: a click on a child goes to the nearest ancestor that has `onClick`. Disabled elements don't receive it |
| `onChange` | The user changes an input's value |
| `onSubmit` | Enter in a `<textfield>`/`<number>`, Ctrl+Enter in a `<textarea>`, or a `<form>` is sent |
| `onPress` | A `<shortcut>`'s key is pressed |

The value is an action:

| Form | Runs |
|---|---|
| `close` | The built-in action: closes the screen |
| `better_uiux:open_config` | Opens the Better UI/UX settings screen over this screen; closing the settings returns here. Not available on screens a server opened |
| `script:name` | The function `name` in the document's scripts ([Scripting](Scripting)) |
| `server:name` | A server action registered with the server API ([Server Sync](Server-Sync)) |
| `mymod:buy` | An action a mod registered ([Java API](Java-API)) |

An unknown action or `script:` with scripting disabled logs a warning and does nothing. (`hello` and `report` are also registered, for the bundled demo screens.)

Input values are stored in the element's attributes (`value`, `checked`), so scripts and Java read them like any other attribute.

## Value bindings

Text in braces is replaced by a value, and kept up to date: values are read every time the screen is drawn.

| Syntax | Meaning | Example |
|---|---|---|
| `{name}` | A data value | `text="HP {player.health}"` |
| `{path}` | Inside lists and objects | `{quests.0.name}` `{quests.length}` |
| `{expression}` | A computed value | `{hp / maxHp * 100}` `{hp < 6 ? 'Low' : ''}` |
| `{expression \| filter}` | Formatting | `{coins \| number}` `{ratio \| percent:1}` |
| `{t:key}` | A translated string ([Translations](Translations)) | `{t:shop.title}` |
| `${name}` | A fragment parameter, replaced once at load time | [Parameters](#parameters) |
| `{=path}` | Two-way binding (the whole attribute value) | `<textfield value="{=draft}"/>` |
| `class:name="expr"` / `class.name` | Turns a class on and off | `class.low="hp &lt; 6"` |
| `style:prop="text"` / `style.prop` | Sets one inline style property | `style.width="{xp}%"` |

Where values come from:

- Built-in values: `player.*`, `world.*`, `fps` and more ([HUD](HUD)).
- Mods: data sources registered with the Java API ([Java API](Java-API)).
- The server: `{server.key}` ([Server Sync](Server-Sync)), and on a screen the server opened, the values it passed: `{params.key}`.
- Scripts: `document.data` ([Scripting](Scripting)).

If a built-in or mod value has the same name as a `document.data` key, the built-in or mod value wins.
An unknown name is left as written (`{name}` stays on screen), so plain text that happens to contain braces is safe.

### Expressions

Inside `{...}`, and in `test`, `each` and `key` of the directives:

| Kind | Syntax |
|---|---|
| Paths | `a.b`, `a.0` (list index), `{a.b}` (braces allowed) |
| Literals | numbers, `'text'` or `"text"`, `true` `false` `null` |
| Arithmetic | `+ - * / %` |
| Comparison | `== != === !== < <= > >=` |
| Logic | `&& \|\| !`, `a ? b : c`, parentheses |
| Filters | `value \| name:arg`, also inside parentheses: `(xs \| count) > 0` |

- Empty lists, empty objects, `0`, `""` and `null` count as false.
- Division by zero gives an empty value.
- An expression is evaluated only if at least one of its paths is a known value; otherwise the text is left as it is (`{1 + 2}` and `json='{"text":"Hi"}'` stay unchanged).
- A name containing `-` cannot be used in an expression (it reads as minus).
- XML does not allow `<` or a lone `&` in attribute values. In `test`, `each` and `key` you may write them as they are — they are escaped for you.
  Inline `<script>` and `<style>` are read as if wrapped in `<![CDATA[ … ]]>`: write `a < b && c` or `syntax: '<length>'` as they are
  (like HTML). Text already written as `&lt;` still reads as `<`, and an XML comment `<!-- -->` inside stays a comment. Comments and CDATA elsewhere are left as written.
  Everywhere else write `&lt;` and `&amp;&amp;`. Tools that check XML (the [schema](#xsd-schema), your IDE) still want the escaped form, so `&lt;` is the safe choice.

### Filters

`{value | filter}` or `{value | filter:arg}`. Filters can be chained: `{x | abs | round}`.

| Filter | Result |
|---|---|
| `round[:digits]` | Rounded number (`{3.14159 \| round:2}` → `3.14`) |
| `floor` `ceil` `abs` | Number |
| `fixed:digits` | Text with a fixed number of decimals (`3.142`) |
| `number[:digits]` | Thousands separators (`1,234,567`) |
| `percent[:digits]` | ×100 plus `%` (`0.457` → `45.7%` with `:1`) |
| `upper` `lower` `trim` | Text |
| `length` | Length of text, list or object |
| `count[:field]` | Number of list items; with a field, only items where that field is true (`{quests \| count:'done'}`) |
| `default:value` | Used when the value is missing or empty text |
| `join[:separator]` | List to text (default `, `) |
| `json` | JSON text |
| `clock` | Game time in ticks → `HH:MM` |

An unknown filter leaves the value unchanged and is reported by the [lint](#lint). Mods can add filters ([Java API](Java-API)).

### Attribute bindings

```xml
<screen>
  <column gap="2">
    <label text="HP {player.health / player.maxHealth * 100 | round}%  Coins {coins | number}  {world.time | clock}"/>
    <label class="hp" class.low="player.health &lt; 6" class.crit="player.health &lt;= 2" text="{player.health}"/>
    <panel class="xp-bar" height="2" style.width="{player.xpProgress}%"/>
    <textfield value="{=draft}"/>
    <checkbox text="Sound" checked="{=opt.sound}"/>
    <slider value="{=opt.volume}" min="0" max="1" step="0.05"/>
  </column>
</screen>
```

- **`class:name="expr"`** adds the class while the expression is true and removes it when false. Other classes (from `class`, or a script's `classList`) are left alone.
- **`style:prop="text"`** puts the text (with bindings resolved) into that inline style property, or removes it when empty. Being inline, it beats stylesheet rules.
  A bound value that contains `;`, `{` or `}` is ignored.
- `class.name` and `style.prop` (with a dot) are the same thing. Prefer the dot form: XML tools treat `class:` as an undeclared namespace prefix, and the [lint](#lint) suggests the dot form for every `class:`/`style:` it finds.
- `class:` and `style:` are recomputed only when data changes.
- **Two-way `{=path}`**: when the whole attribute value is `{=path}`, the attribute follows the data value, and when the widget (input, checkbox, slider…) or a script changes
  the attribute, the new value is written back to `document.data`. `checked` and a popover's `open` are written as true/false; `value` of `<slider>`, `<number>` and `<progress>` as a number;
  everything else as text. Inside `<for>`, `{=q.name}` writes into that list item.
- Built-in and mod values (`player.*` …) and items of a computed list cannot be written; trying logs a warning.
- After loading, a two-way attribute appears to scripts as `bind:value="draft"`, and `value` holds the current value.

## Assembly

These are expanded **once, when the document loads**. For content that follows data, use the [directives](#directives-for-and-if).

| Method | Usage | |
|---|---|---|
| `<include>` | `<include src="card" title="Hi"/>` | Pastes another file here |
| `<template>` + `<use>` | `<template id="item">…</template>` `<use template="item"/>` | Repeats a piece within one document |
| `<import>` + custom tag | `<import src="card.uiml" as="ui-card"/>` `<ui-card title="Shop"/>` | Uses a `<component>` file as a tag |

### include

```xml
<include src="card" title="Hi"/>
```

- `src` is `card` or `card.uiml`, relative to the file the `<include>` is written in (nested includes resolve from the included file).
- If the included file's root is `<fragment>` or `<screen>`, its children are inserted; otherwise the root element itself.
- All other attributes are [parameters](#parameters). `<include>` cannot be the document root. Circular includes are stopped with a warning.
- An `<include>` can be given as the content of another `<include>`, a `<use>` or a component tag. It is expanded first (relative to the file it is written in) and then placed into the slot; with `slot="name"` everything it expands to goes to `<slot name="name"/>`.
- Within one document each file is read once, however many times it is included; a file with an XML error is reported once.
- **Limit**: include, template and component expansion together may create at most 10,000 new nodes per document, and every include, use or custom tag counts at least 1 (so a component that uses itself cannot blow up). Past the limit the remaining include, use and custom tags are removed with one warning.

### template and use

```xml
<template id="item" text="Default">
  <button class="item" text="${text}"/>
</template>
<use template="item" text="A"/>
<use template="item"/>
```

The template's attributes (other than `id`) are the parameter defaults. A template is not drawn where it is defined.

### Parameters

`${name}` and `${name:default}` in attribute values and text of the fragment, template or component are replaced by the attribute of the same name on the
`<include>`, `<use>` or custom tag. A parameter with no value and no default becomes empty text, with a warning.
Text inside `<script>` is not substituted, so JS template literals such as `` `HP ${hp}` `` keep working (`<style>` text is substituted).
All substitutions in one document may produce at most 8,388,608 characters; a chain that multiplies a parameter at every level stops there with one warning.

### Slots

`<slot/>` marks where the children of the `<include>`, `<use>` or custom tag go. If nothing is given, the slot's own content is the default.

```xml
<!-- in the template / component -->
<column>
  <slot/>
  <row class="foot"><slot name="footer"><label text="(no footer)"/></slot></row>
</column>

<!-- where it is used -->
<ui-card>
  <label text="Body"/>
  <button slot="footer" text="OK"/>
</ui-card>
```

Children with `slot="footer"` go to `<slot name="footer"/>`; the unnamed slot gets the rest. If there is no slot of that name, `slot` stays an ordinary
attribute (so `<item-slot slot="0">` keeps working).

### Components

A component file has `<component>` as its root:

```xml
<component title="Untitled" required="body">
  <style scoped="true">.card { padding: 4; } .title { color: #FFFF55; }</style>
  <column class="card">
    <label class="title" text="${title}"/>
    <label text="${body}"/>
    <row class="foot"><slot name="footer"/></row>
  </column>
</component>
```

```xml
<screen>
  <import src="components/card.uiml" as="ui-card"/>
  <ui-card title="Shop" body="Welcome!" class="wide">
    <button slot="footer" text="Close" onClick="close"/>
  </ui-card>
</screen>
```

- Attributes of `<component>` are the parameter defaults; `required="a,b"` lists parameters that must be given.
- The tag name (`as`) must contain `-` and must not clash with a built-in or mod tag.
- Passing a parameter the component doesn't declare, or leaving out a required one, is reported by the [lint](#lint) — this catches typos.
- `class` and `style` on the custom tag are added to the component's root element, and `id` is set on it, when the component has a single root element.
- `<style>` and `<script>` inside a component are moved into the document once per component file. Scripts run in the same global scope as the document's other scripts.
- **Scoped style** `<style scoped="true">` applies only inside instances of that component: the instance root gets the class `uiux-c-<tag>` and selectors are narrowed to it.
  Rules inside `@media`/`@supports` are scoped too; `@keyframes` are not changed. Because they match descendants, scoped rules can also reach the content of other components used inside.
- A component may `<import>` other components (relative to its own file). Import cycles are stopped.

## Directives: <for> and <if>

Directives repeat or choose elements from bound values (`document.data`, data sources). When the values change, they are expanded again on the next frame.

```xml
<screen>
  <column>
    <for each="quests" as="q" index="i" key="q.id">
      <row class="quest"><label text="{i}. {q.name}"/><progress value="{q.progress}" max="100"/></row>
    </for>
    <for-empty><label text="No quests"/></for-empty>

    <if test="player.health &lt; 6"><label class="warn" text="Danger!"/></if>
    <else-if test="player.health &lt; 12"><label text="Careful"/></else-if>
    <else><label text="Fine"/></else>
  </column>
</screen>
```

| Tag | Attributes | Meaning |
|---|---|---|
| `<for>` | `each` (list expression), `as` (default `item`), `index`, `key` | Places its content once per list item. A value that is not a list gives nothing, with a warning |
| `<for-empty>` | | Right after a `<for>`: shown only when that list is empty |
| `<if>` / `<else-if>` | `test` (expression) | The first branch whose test is true is shown, and only that one |
| `<else>` | | Shown when all earlier branches are false |

- `<for-empty>`, `<else-if>` and `<else>` must come right after their `<for>`/`<if>`; otherwise they are ignored with a warning.
- **Position**: the directive tag stays as an invisible marker and the expanded elements become siblings right after it. Layout and selectors
  (`:first-child`, `row > label`) don't see the marker.
- **Updates**: if only values inside items change, only text is updated. Nodes are added or removed only when the count or the keys change.
  Items with the same `key` keep their nodes even when reordered — focus, text being typed and references held by scripts survive. Without `key`, items are matched by position.
  Duplicate keys fall back to position, with a warning.
- A nested `<for>` can use the outer variable (`<for each="g.items" as="x">`). With the same variable name, the inner one wins.
- The loop variable works in any expression, including filters with arguments (`{q.price | fixed:2}`, `{q.name | default:'-'}`) and `? :`.
  Translation tokens `{t:key}` are not expressions and are left as they are.
- **Limits**: 1,000 items per `<for>`, 10,000 expanded nodes per document. Items or branches that do not fit are left out with one warning
  (blocks already built stay in place), and they are filled in automatically as soon as room frees up (another `<for>`/`<if>` in the document
  shrinking, a virtual `<list>` scrolling), in the same update.
  For long lists use the virtual-scrolling `<list>` ([Built-in Tags → list](Built-in-Tags#list)).
- **Scripts** see expanded elements as normal DOM elements (`querySelectorAll('.quest')`). Changes to `document.data` show up on the next frame.
  `data-*` attributes read back with bindings resolved (`<button data-id="{q.id}">` → `this.dataset.id`). Other attributes of expanded elements
  show the loop variable under an internal name (`{__uiux3.name}`). Scripts cannot create `<for>`, `<if>` or `<list>` (`SecurityError`).

## Lint

When a document loads, the game reports likely mistakes as warnings. Nothing changes in behaviour: a bad attribute is ignored just as before.

- Unknown tags and attributes, with a suggestion: `Unknown tag <lable> (did you mean <label>?)`, `Unknown attribute 'colour' on <label> (did you mean 'color'?)`.
- Wrong values: booleans (`frame="yes"`), numbers (`<slider value="abc">`), whole numbers (`columns="three"`), fixed choices (`light="flatt"`,
  `justify="middle"`), `anchor` words, `<shortcut key>` format, and CSS values given as attributes (`opacity="red"`).
  `checked`, `readonly`, `required` and `container-area` are read as in HTML, so `checked="no"` gets a note that it is read as on ([Built-in Tags](Built-in-Tags#input)).
  Only these take their own name as a value (`checked="checked"`); `frame="frame"` is a wrong boolean. Case and surrounding spaces don't matter (`True`), in the lint and in the XSD alike.
- Attribute names in the wrong case: names are matched without case, but widgets read one spelling, so `maxLength` or `readOnly` would be ignored.
  Write the spelling in the docs or, for built-in tags and common attributes, all lower case (`onClick` and `onclick` both work).
  Attributes of mod widgets must use the declared spelling exactly.
- `class:name` and `style:prop`: a note to use the dot form (`class.name`), which XML tools accept.
- Unknown filters, undeclared or missing component parameters, and problems with include, template and import.
- Accepted on every tag: that tag's attributes, the [common attributes](#common-attributes) and every CSS property name.
- Not checked: `data-*`, `aria-*`, `vanilla*`, `bind:*`, schema attributes (`xmlns…`, `xsi:…`), values containing `{binding}` or `${parameter}`,
  parameters of `<use>`/`<include>`/`<template>`, and attributes of mod widgets registered without a description.

Where to see them: in **dev mode** (hot reload or the editor turned on) as a warning badge on the [Error Overlay](Error-Overlay), with file, line and a code excerpt.
Otherwise only in the log.

## XSD schema

[`uiml.xsd`](https://github.com/MaGyul/Better-UI-UX/blob/main/docs/schema/uiml.xsd) describes every built-in tag and attribute. It is generated from the same
tag list as the lint, so the two agree. Point your file at it to get completion and value checks in an XML-aware editor:

```xml
<screen xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
        xsi:noNamespaceSchemaLocation="https://raw.githubusercontent.com/MaGyul/Better-UI-UX/main/docs/schema/uiml.xsd">
  <label text="Hello"/>
</screen>
```

- Use the dot forms `class.low` and `style.width`: XML tools reject `class:` as an undeclared prefix (the game accepts both).
- XML tools only take strict XML: write `&lt;` and `&amp;&amp;` in expressions, even in `test`/`each`/`key`, and wrap inline scripts and styles in CDATA.
  The [VS Code extension](VS-Code-Extension#uiml-documents) does this with **Make this .uiml valid for XML tools**; the game reads both forms the same.
- The [VS Code extension](VS-Code-Extension) gives completion and checks without setting up the schema.

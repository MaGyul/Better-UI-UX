**English** · [한국어](UICSS-Reference-ko)

# UICSS Reference

`.uicss` is the stylesheet language of Better UI/UX: the part of CSS3 that makes sense for a game UI, plus a few Minecraft extras.
This page lists everything the engine understands. Styles can also be edited live in the [In-Game Editor](In-Game-Editor#style-rules-and-keyframes).

## Syntax

### Where styles come from

```xml
<screen use="dim">
  <link rel="style" href="main.uicss" />
  <style>
    .title { color: #FFFF55; }
  </style>
  <label class="title" text="Hello" font-size="12" style="letter-spacing: 1" />
</screen>
```

- `<link rel="style" href="x.uicss"/>` (`rel="stylesheet"` also works) loads a file; inside a pack the path is relative to the document ([UI Packs](UI-Packs)).
  A pack's `styles` in `manifest.json` apply to every screen and rank below the document's own sheets.
- `<style>` holds a sheet inside the document. You can write `&` (nesting) and `<` (`syntax: '<length>'`) directly; the block reads as if wrapped in `<![CDATA[ ]]>`, which also works.
- Every property can also be written as an XML attribute (`font-size="12"`) or in `style=""`.

### Cascade

From weakest to strongest: inherited value < tag default < XML attribute < stylesheet rules (by specificity, then order) < inline `style=""`.
A sheet's `!important` beats a normal inline value; an inline `!important` wins over everything.
Interaction-state rules (`:hover`, `:active`, `:focus` …) follow the same order: `#play { background: green }` stays green under `button:hover { background: gray }`,
and an inline `style=""` beats a normal state-rule declaration. To let a state rule win over them, mark it `!important` (an inline `!important` still wins).

Inherited properties: `color shadow text-align cursor font-style font-family font-size line-height letter-spacing font-weight white-space
text-transform visibility pointer-events accent-color text-indent word-break overflow-wrap` and all `--variables`.

### Rules and at-rules

| Feature | Supported |
|---|---|
| Rules | `selector, selector { prop: value; }`, comments `/* */`, `!important`. Quoted strings may contain `{`, `}`, `;` and `/*` (for example `content: "}"`); escape a quote inside a string with a backslash (`"a\"b"`). A string left unclosed ends at the end of its line. |
| Variables | `--name: value`, `var(--name, fallback)` — inherited like in CSS. Names are case-sensitive (`--mainColor` and `--maincolor` differ). A variable is invalid, so `var()` uses its fallback, when it refers to itself or is part of a cycle (references inside fallbacks count), refers to an undefined variable without a fallback, expands to more than 16K characters, or is more than 32 references away from a plain value. Fallbacks nest up to 8 levels. |
| `@import` | `@import "file.uicss" [media query];` or `@import url(file.uicss);` — the imported sheet comes first (lower priority) |
| `@media` | see below |
| `@supports` | `(prop: value)` (true for every property on this page), `selector(...)`, `not` / `and` / `or` |
| `@keyframes` | see [Animation](#animation) |
| `@property` | registers a typed variable that can animate, see [Registered variables](#registered-variables-property) |
| `@charset`, `@namespace` | accepted and ignored |
| Other at-rules | skipped with a warning |

`@media` features: `width`, `height`, `aspect-ratio`, `orientation` (with `min-`/`max-` or range syntax: `(width >= 300px)`, `(300px <= width)`, `(300px <= width < 800px)`), `hover` / `any-hover` (always `hover`),
`pointer` / `any-pointer` (always `fine`), `prefers-color-scheme` (always `dark`), `prefers-reduced-motion` (`reduce` when the player turns on [`[screens] reducedMotion`](Configuration#screens); Minecraft has no such option),
and the game-only `gui-scale` (`(min-gui-scale: 3)`, `(gui-scale >= 2)`). Combine with `and`, `not`, `only`, commas; media types `all` and `screen`.
The viewport is the screen size in GUI pixels, so it changes with the GUI scale.

### Values

| Kind | Accepted |
|---|---|
| Numbers | A bare number is GUI pixels: `padding: 4` = `padding: 4px` |
| Length units | `px em rem ch ex pt pc in cm mm q vw vh vmin vmax svw svh lvw lvh dvw dvh vi vb %`. `1rem = 8px` (the Minecraft font height); `1em` is the element's `font-size` (8px unless changed), `ch` = 0.75em, `ex` = 0.625em; all viewport variants equal `vw`/`vh` |
| Math | `calc() min() max() clamp()`. Size properties (`width height min-/max-* flex-basis top right bottom left`) accept percentages mixed in (`calc(100% - 20px)`, `calc(100% - 2vw)`, `calc(50% + 1em)`, linear only); elsewhere expressions must not contain `%` |
| Keywords | `inherit initial unset revert`, `currentColor` |
| Angles, times | `deg turn rad grad`; `s ms` |
| Colours | `#RGB #RGBA #RRGGBB #RRGGBBAA` (alpha **last**), `rgb() rgba() hsl() hsla() hwb() lab() lch() oklab() oklch()`, the 148 CSS colour names, `transparent`, the Minecraft palette `mc-black mc-dark-blue mc-dark-green mc-dark-aqua mc-dark-red mc-dark-purple mc-gold mc-gray mc-dark-gray mc-blue mc-green mc-aqua mc-red mc-light-purple mc-yellow mc-white` |
| Colour functions | `color-mix(in srgb, a [p%], b [p%])` (always mixed in sRGB, whatever space you name), `light-dark(light, dark)` (always the dark one) |

## Selectors

| Kind | Supported |
|---|---|
| Basic | `type`, `*`, `#id`, `.class` |
| Attributes | `[a]` `[a=v]` `[a~=v]` `[a\|=v]` `[a^=v]` `[a$=v]` `[a*=v]`, add ` i` for case-insensitive |
| Combinators | descendant (space), `>`, `+`, `~` |
| Structure | `:root :empty :first-child :last-child :only-child :first-of-type :last-of-type :only-of-type`, `:nth-child() :nth-last-child() :nth-of-type() :nth-last-of-type()` with `odd`, `even`, `an+b`, and `:nth-child(an+b of selector)` |
| Logic | `:not() :is() :where()` (`:matches()` = `:is()`), `:has()` with relative selectors: `:has(.x)`, `:has(> .x)`, `:has(+ .x)`, `:has(~ .x)`, `:has(a, b)` |
| Element state | `:disabled :enabled :checked :placeholder-shown :read-only :read-write :required :optional :valid :invalid` (`:invalid` is set by `<form>` validation). `:read-write` matches an enabled `<textfield>` or `<textarea>` without `readonly` (`readonly=""` and `readonly="readonly"` count as read-only); everything else is `:read-only`. `:checked` and `:required` use the HTML rule (present and not `"false"`). Selectors read the real attribute, so a one-way bound flag (`checked="{x}"`) counts as off ([Built-in Tags → Input](Built-in-Tags#input)) |
| Interaction | `:hover :active :focus :focus-visible :focus-within` |
| Pseudo-elements | `::before`, `::after` (old `:before`/`:after` accepted) |

**Interaction states** work at any step of a selector (`.card:hover .title`, `#a:hover + #b`, `:not(:hover)`) and are checked while drawing.
A state rule may also change layout properties (`width`, `margin`, `padding`, `gap`, `font-size`, `display` …) or start an `animation` whose keyframes move them: the screen is laid out again when the state changes.
If only painting properties change, nothing is re-laid out. `:focus-visible` matches focus moved with Tab and text inputs.

**`::before` / `::after`** need `content`:

```css
.item::before { content: "> "; color: mc-gray; }
.link::after  { content: " (" attr(title) ")"; }
```

- `content` takes strings (with `\201C`-style escapes), `attr(name)`, `counter()` and `counters()` (see [Counters](#counters-and-generated-content)); `none` and `normal` create nothing.
- On a `label`/`button` the text is added before/after its own text. On a container a virtual label becomes its first/last child.
  Leaves such as images and widgets have none. Pseudo-elements cannot be clicked, selected or edited, and their rules don't apply to the owner element.

## Box model and layout

### Size and spacing

| Property | Values | Notes |
|---|---|---|
| `width` `height` | length, `%`, `auto`, `fill` | `fill` takes the remaining space |
| `min-width` `max-width` `min-height` `max-height` | length, `%` | |
| `box-sizing` | `border-box` (default), `content-box` | |
| `aspect-ratio` | `16/9`, `1.5`, `auto 4/3` | |
| `margin`, `margin-top/-right/-bottom/-left` | 1–4 values, `auto` | `auto` centres on the main and cross axis inside `row`/`column`/flex |
| `padding`, `padding-top/-right/-bottom/-left` | 1–4 values | |

Borders take layout space (added to the padding).

### Flex

A `<row>`/`<column>` is a flex container, as is any container with `display: flex` (or `inline-flex`).

| Property | Values | Notes |
|---|---|---|
| `flex-direction` | `row row-reverse column column-reverse` | |
| `flex-wrap` | `nowrap wrap wrap-reverse` | |
| `gap` `row-gap` `column-gap` | length | `grid-gap` is an alias of `gap` |
| `justify-content` (= `justify`) | `start center end space-between space-around space-evenly` | `flex-start`/`flex-end` also accepted |
| `align-items` (= `align`), `align-self` | `start center end stretch` | `baseline`/`normal` act as `start` |
| `align-content` | `start end center stretch space-between space-around space-evenly normal` | distributes wrapped lines |
| `flex-grow` (= `grow`) | number | |
| `flex-shrink` | number | **default 0**: only items you mark shrink |
| `flex-basis` | length, `%`, `auto` | |
| `flex` | `1`, `0 0 auto`, `1 1 0`, `none`, `auto` | shorthand |
| `order` | integer | |

### Grid

A `<grid>` is a grid, as is any ordinary container with `display: grid` (or `inline-grid`).

| Property | Values |
|---|---|
| `grid-template-columns` `grid-template-rows` | lengths, `%`, `fr`, `auto`, `repeat(N, …)`, `repeat(auto-fill \| auto-fit, minmax(100px, 1fr))`, `minmax()`, line names `[name]`. At most 1000 tracks; `repeat()`/`minmax()` nested deeper than 8 levels make the whole list invalid |
| `grid-template-areas` | `"head head" "side main"` |
| `grid-auto-flow` | `row column dense`, `row dense`, `column dense` |
| `grid-auto-rows` `grid-auto-columns` | track sizes |
| `grid-column` `grid-row` | `2`, `span 2`, `1 / span 2`, `1 / 3`, negative lines (`1 / -1`). As in browsers a grid has at most 1000 rows and 1000 columns: lines and spans are clamped to 1000 (-1000), and an item that cannot be placed inside overlaps the last slot |
| `grid-column-start/-end` `grid-row-start/-end` | line number, name or `span N` |
| `grid-area` | area name, or `row / column / row-end / column-end` |
| `justify-items` `align-items`, `place-items` | alignment inside cells |
| `justify-self` `align-self`, `place-self` | per item |
| `justify-content` `align-content`, `place-content` | alignment of the tracks |
| `gap` `row-gap` `column-gap` | length |
| `columns` (attribute) | column count of a `<grid>` without a template |

Cell alignment defaults to `stretch` for `display: grid`, but stays `start` on the `<grid>` tag. `fit-content(L)` tracks take their content's size, at most `L` (px or %).
`min-content` and `max-content` tracks act as `auto` (`min-content` gives a warning).

### Positioning and visibility

| Property | Values | Notes |
|---|---|---|
| `position` | `static relative absolute fixed sticky` | `relative` shifts from its own place; `absolute` uses the nearest positioned ancestor (else the parent); `fixed` uses the screen; `sticky` works only on direct children of a `<scroll>` and is drawn over the siblings it passes |
| `top` `right` `bottom` `left` | length, `%` | |
| `z-index` | integer | drawing and click order |
| `anchor`, `x`, `y` | `top-left top top-right left center right bottom-left bottom bottom-right`; offsets | placement inside stack/panel containers |
| `display` | `none`, `flex`, `inline-flex`, `grid`, `inline-grid` | `block` keeps the default layout; `inline`, `inline-block` and `contents` change nothing and give a warning |
| `visible` (attribute) | `true` / `false` | `false` removes the element and its space |
| `visibility` | `visible hidden collapse` | keeps the space but draws nothing and takes no input; inherited |
| `pointer-events` | `auto none` | `none` lets clicks pass through (decorations over buttons); inherited, a child can set `auto` again |
| `overflow` | `visible`, `hidden`, `clip` | `hidden` and `clip` clip children (rounded when combined with `border-radius`). `scroll` and `auto` change nothing and give a warning — use the `<scroll>` tag |

## Painting

### Background and images

| Property | Values |
|---|---|
| `background-color` | colour |
| `background-image` | `url(file.png)`, `url(namespace:path)`, `minecraft("path")`, `sprite("path")`, gradients, `shader("file.fsh", args…)` ([Shaders](Shaders)); comma-separated layers (first on top) |
| `background-size` | `auto cover contain`, `<w> [<h>]` |
| `background-position` | keywords, length, `%`, `right 10px bottom 5px` |
| `background-repeat` | `repeat repeat-x repeat-y no-repeat space round`, or one value per axis (`repeat no-repeat`). `space` spreads whole tiles with even gaps, `round` stretches tiles so a whole number fits |
| `background-origin` `background-clip` | `border-box padding-box content-box` |
| `background` | full shorthand: `#102030 url(a.png) center / cover no-repeat, linear-gradient(…)` |
| `object-fit` | `fill contain cover none scale-down` (for `<image>`/`<video>`) |
| `object-position` | like `background-position` |
| `image-shader` | `shader("file.fsh", args…)`: draw the `<image>`/`<video>` through a pack shader ([Shaders](Shaders)); the plain image when shaders can't be used |

Image sources:

- `url()` paths are relative to the file inside a pack. Remote (`http`) addresses are not allowed.
- `minecraft("block/dirt")` is short for `minecraft:textures/block/dirt.png`. Another namespace: `minecraft("create:block/x")`. Nothing is added if the path already starts with `textures/` or ends in `.png`.
  Animated textures (`minecraft("block/water_still")`) use the current atlas frame and move at game speed.
- `sprite("widget/button")` (= `url(sprite:minecraft:widget/button)`) is a GUI atlas sprite (under `textures/gui/sprites/`); each tile follows the sprite's own nine-slice/tile scaling.

```css
.panel { background: minecraft("block/dirt") repeat; background-size: 32px; }
```

**Gradients**: `linear-gradient()` (`to top|bottom|left|right|top right …`, `Ndeg`), `radial-gradient([circle|ellipse] [closest-side|farthest-side|closest-corner|farthest-corner] [at position], …)`,
`conic-gradient([from angle] [at position], …)`, `repeating-linear-gradient()`, `repeating-radial-gradient()`; multiple stops with `%` positions.
With the mod's shader they are drawn exactly and anti-aliased. On a backend without it they are approximated: angles snap to the nearest axis,
radial becomes up to 6 centred bands, conic a single colour, repeating gradients one period.

### Borders, corners, shadows

| Property | Values | Notes |
|---|---|---|
| `border`, `border-top/-right/-bottom/-left` | `1px solid red`, or just a width | |
| `border-width`, `border-*-width` | 1–4 values; `thin medium thick` = 1 2 3 | |
| `border-color`, `border-*-color` | 1–4 colours | |
| `border-style` | `solid dashed dotted double hidden none` | `double` draws two lines when the border is at least 3px (solid when thinner); `dashed`/`dotted` only on square corners (solid when rounded); `hidden` is like `none` |
| `border-radius`, `border-top-left-radius` … | 1–4 values, px or `%` | with `/` only the first value is used |
| `border-image`, `border-image-source/-slice/-width/-outset/-repeat` | `url(a.png) <slice> [fill] [/ <width> [/ <outset>]] [stretch \| repeat \| round \| space]` | nine-slice frames; `sprite()` and `minecraft()` work too |
| `box-shadow` | `[inset] ox oy [blur [spread]] color`, comma list | drawn behind the box (shows through a translucent background) |
| `outline`, `outline-width/-color/-style/-offset` | like `border` | no layout effect; colour defaults to `color` |
| `clip-path` | `inset(t r b l [round r])`, `circle(r at x y)`, `ellipse(rx ry at x y)` | approximated with rectangular clips (stepped edges); not used for mouse hit tests |

Rounded corners, solid borders with equal widths, blurred shadows, `inset` shadows and rounded images/video are drawn smoothly in one pass by the mod's shader,
even with different radii per corner. Dotted borders, borders with different widths per side and partial image regions (`uv`) fall back to a rectangle-based approximation.
Each distinct combination of corner radii, border width, shadow blur/offset and gradient shape (angle, position, repeat) is a separate shader variant that is
compiled the first time it is drawn. The 64 most recently used are kept; past that, variants the last frame did not draw are freed at the end of the frame.
A newly opened screen compiles all the variants it needs right away. While variants are being replaced (animating `border-radius`, a shadow blur or a gradient),
at most 16 new ones are compiled per frame, and a frame that needs more draws the rest with the approximation for that frame only.
Opacity and fades never create new variants or gradient textures.
`overflow: hidden` together with `border-radius` clips children to the rounded shape by redrawing them per corner band; it costs more with many heavy children.

### Text

Applies to `label` and `button`; widgets follow some of these (see below).

| Property | Values | Notes |
|---|---|---|
| `color` | colour | |
| `font-size` | length, `em`, `rem`, `%`, `xx-small … xx-large`, `smaller`, `larger` | relative to the parent; uniform scaling, 2–64px |
| `font-weight` | `normal bold bolder lighter`, numbers | `bold`, `bolder` and 600+ are drawn bold |
| `font-style` | `normal italic oblique` | |
| `font-family` | `default`, `uniform`, `alt`, `illageralt`, `namespace:path` | the first known name in the list; `serif` and other names are skipped |
| `font` | `[italic] [bold\|N] <size>[/<line-height>] <family>` | shorthand |
| `line-height` | unitless factor or length | |
| `letter-spacing` | length | |
| `text-align` | `left center right start end justify` | `justify` skips the last line |
| `vertical-align` | `top middle bottom` (`center` = `middle`, `baseline` = `top`) | default `middle` on buttons, `top` elsewhere |
| `white-space` | `pre` (default), `nowrap`, `normal`, `pre-wrap`, `pre-line`, `break-spaces` | `normal`/`pre-wrap`/`pre-line`/`break-spaces` wrap at the box width |
| `word-break` | `normal`, `break-all`, `break-word` | `break-all` breaks anywhere; a single word wider than the box is always broken. `keep-all` gives a warning and acts as `normal` |
| `text-indent` | length | first line |
| `text-transform` | `none uppercase lowercase capitalize` | |
| `text-overflow` | `clip`, `ellipsis` | |
| `text-decoration`, `text-decoration-line` | `underline line-through overline` [style] [colour] | |
| `text-decoration-style` | `solid double dashed dotted wavy` | |
| `text-decoration-color` | colour | |
| `text-shadow` | `none`, `<x> <y> [blur] [colour]`, comma list | `none` removes the Minecraft text shadow. Offsets and colour (default: the text colour) draw that shadow instead; blur is not drawn (warning) |
| `shadow` | `true` / `false` | same switch as an attribute |

Wrapped text grows its box by the number of lines in stacks, flex rows/columns, grid cells, `scroll` and auto-height containers.
`overflow-wrap` (and the old `word-wrap`) is accepted but has no effect of its own: a word wider than the box is always broken, as with `break-word`.

Widgets (`checkbox radio slider progress tabs`) use `font-size font-weight letter-spacing text-transform color` for their text; this only changes drawing, not their default size.
`textfield` and `select` follow `font-size font-weight letter-spacing color` (`select` also `text-transform`).

### Transforms, opacity, filters

| Property | Values | Notes |
|---|---|---|
| `opacity` | `0`–`1` or `0%`–`100%` | whole subtree, widgets (progress bars …) and items included (`<player-model>` stays opaque) |
| `transform` | `translate() translateX() translateY() scale() scaleX() scaleY() rotate() rotateZ() skew() skewX() skewY() matrix()` | composed left to right |
| `transform-origin` | keywords, px, `%` | default centre |
| `translate` | `x [y]` | |
| `scale` | `sx [sy]` (numbers or `%`, e.g. `150%`) | |
| `rotate` | angle (`45deg`, `0.25turn`, `1rad`, `100grad`) | |
| `translate-x` `translate-y` | length (`px`, `em`, `%` of the box's own width/height) | older form, still works |
| `filter` | `brightness() contrast() grayscale() sepia() saturate() hue-rotate() invert() opacity() drop-shadow()` | applies to the element and its descendants |

Individual transforms combine in CSS order: `translate` → `rotate` → `scale` → `transform`.
Clicks and hover on a transformed box are tested where it appears, and widgets inside (sliders …) receive transformed coordinates.
The box is drawn with exactly the transform used for clicks, so `%`, `em`, `turn`, `rad` and `grad` work the same in the older properties as in `transform`.

Filters recolour solid fills, gradients and text, and change images per pixel with the shader (without it, only brightness is imitated with a tint).
`drop-shadow()` draws a box-shaped shadow for elements with a background; it does not follow the shape of text or images.

### Widget and element properties

| Property | Used by |
|---|---|
| `accent-color` | default accent of checkbox, slider and progress bar (inherited); `check-color`, `fill-color`, `bar-color` win when set |
| `check-color` `fill-color` `bar-color` | checkbox mark, slider fill, progress bar |
| `hover-background` `pressed-background` `disabled-background` | button default colours per state (a `background` you set wins) |
| `scrollbar-width` | `<scroll>` bar: `auto thin none` or px |
| `scrollbar-color` | `<scroll>` bar: `<thumb> [<track>]` |
| `tint` | colour multiplied into images |
| `backdrop` | colour that dims the screen behind a `<dialog>` |
| `cursor` | `default auto pointer text crosshair ew-resize col-resize ns-resize row-resize move grab grabbing all-scroll not-allowed no-drop`; inherited |
| `use`, `block-size`, `block-tint` | screen background on `<screen>` (`blur`, `dim`, `block:<id>` with a block texture id only; size and tint of block tiles) |

Element attributes such as `text src uv tex item count size value min max step placeholder options group title tooltip modal enabled checked onclick onchange onsubmit`
are also accepted as property names because attributes and styles share one map, but they belong in the markup — see [Built-in Tags](Built-in-Tags) and [UIML Reference](UIML-Reference).

### Counters and generated content

```css
.list   { counter-reset: item; }
.item   { counter-increment: item; }
.item::before { content: counter(item, upper-roman) ". "; }
```

`counter-reset`, `counter-increment`, `counter-set`; in `content`: `counter(name[, style])` and `counters(name, "separator")`. Counter values are 32-bit integers: a larger value is clamped to the limit, and `counter-increment` stops there instead of wrapping around.
Styles: `decimal decimal-leading-zero lower-alpha upper-alpha lower-latin upper-latin lower-roman upper-roman disc circle square none`.

## Animation

```css
button { transition: background 0.15s ease, width 0.2s ease-out; }
button:hover { background: #7777AA; width: 120; }

@keyframes pulse { from { opacity: 1; } 50% { opacity: 0.4; } to { opacity: 1; } }
.badge { animation: pulse 1s ease-in-out infinite; }
```

| Property | Values |
|---|---|
| `transition` | `prop duration [easing] [delay]`, comma list, `all`, `none` |
| `transition-property/-duration/-timing-function/-delay` | longhands |
| `animation` | `name duration [easing] [delay] [count \| infinite] [direction] [fill-mode]`, comma list (a later one wins on the same property) |
| `animation-name/-duration/-timing-function/-delay/-iteration-count/-direction/-fill-mode` | longhands; direction `normal reverse alternate alternate-reverse`, fill `none forwards backwards both` |
| `animation-play-state` | `running paused` |

A longhand overrides only its part of the shorthand (`:hover { transition-duration: 100ms }`); a shorthand written later clears earlier longhands.
Easings: `linear ease ease-in ease-out ease-in-out cubic-bezier() steps(n[, jump-*]) step-start step-end spring`.
Scripts and Java can animate too (`element.animate().to(...)`, see [Scripting](Scripting) and [Java API](Java-API)).
When such an animation finishes, its end values are written into the element's inline `style=""` (like `commitStyles()` in Web Animations), so they stay.
Like any inline value they then beat normal `:hover`/`:active`/`:focus` rules: after an animation to `height: 40`, `#p:hover { height: 60 }` no longer applies.
A painting property that has no inline value and ends on the element's current value (an entrance from `scale: 1.25` back to `1`) is not written, so state rules
for it keep working; layout properties are always written. To hand a property back to the state rules, clear its inline value when the animation ends
(`.onFinish(() -> el.setStyle("height", null))`).

**What can move:**

- Registered variables (`@property`, below) and the properties that use them.
- Painting properties (no re-layout): `opacity translate-x translate-y translate scale rotate transform transform-origin filter background color border-color border border-radius box-shadow outline-color outline-width outline-offset tint`.
- Layout properties: `width height min-/max-width min-/max-height margin padding gap row-gap column-gap x y font-size letter-spacing line-height`.
  The screen is laid out every frame while they move, so neighbours are pushed along.
  This stops when an animation has finished, also with `forwards`.

Multi-value margins (`4 8`), `%`, and `box-shadow` lists are interpolated item by item. `transform` lists interpolate function by function when names and counts match (`none` counts as the same list with no effect).
Pairs that cannot be interpolated (`auto`/`fill` ↔ a number) switch halfway. A unitless `0` takes the other value's unit (`translate: 0 -8px` → `0 0` moves smoothly).

A transition does not start from the very first style an element gets, so put `transition` in the base rule (`button { transition: … }`), not only in `:hover`.
A `transition` or `animation` set in a state rule (`.b:hover { animation: pulse 1s infinite; }`) keeps its progress when the screen is laid out again
(a binding or class change); it starts over only when the state itself changes.

**Timing.** A screen's animations start on its first painted frame, so the work of opening it doesn't use up the first stages.
In game the animation clock moves at most 34 ms per frame: a slow frame (for example the stall when singleplayer pauses) slows the animation down instead of skipping part of it.

### Registered variables (`@property`)

A variable registered with `@property` has a type, so transitions and `@keyframes` can move it, and every property that uses it follows frame by frame
(also through other variables and `calc()`). Layout properties that use it relayout the screen while it moves.

```css
@property --w { syntax: '<length>'; inherits: false; initial-value: 40px; }
.bar { --w: 40px; width: calc(var(--w) + 4px); transition: --w 200ms ease; }
.bar:hover { --w: 120px; }

@property --glow { syntax: '<color>'; inherits: true; initial-value: #000000; }
@keyframes pulse { 50% { --glow: #55FFFF; } }
.card { animation: pulse 2s infinite; border-color: var(--glow); }
```

- `syntax`: `<number>`, `<integer>`, `<length>`, `<percentage>`, `<length-percentage>`, `<color>`, `<angle>`, `<time>`, keywords, alternatives with `|`, or `*` (any value). `inherits` and, unless `syntax` is `*`, `initial-value` are required; a rule missing one is skipped with a warning.
- A value of the wrong type uses `initial-value`. `inherits: false` stops children inheriting it. When a parent's inherited variable moves, children using it move too.
- Unregistered variables work as before: they change at once, like in browsers.

### Close animation

A screen can animate out, not only in. When a pack screen is about to close back to the game, the mod adds a `closing` attribute to the root
`<screen>` and keeps the screen up until the animations it starts have finished:

```css
@keyframes slide-in  { from { translate: -40 0; opacity: 0 } to { translate: 0 0; opacity: 1 } }
@keyframes slide-out { from { translate: 0 0; opacity: 1 } to { translate: -40 0; opacity: 0 } }
.panel { animation: slide-in 220ms ease-out; }
screen[closing] .panel { animation: slide-out 180ms ease-in forwards; }
```

- It is on only when a selector in the screen's styles contains `[closing`, or the root has `close-delay="250ms"` (a fixed wait). `close-delay="none"` (or `0`) turns it off.
- The screen waits for the finite transitions, `@keyframes` and script animations that are running. `infinite` and `paused` ones are not waited for. The wait is capped at 2 s (5 s for `close-delay`).
- Use `forwards`, so the panel does not jump back to its open look. The document is not drawn in the frame just before the screen closes.
- Input is blocked while it closes. Pressing Esc again closes at once.
- It covers screens closing to the game: Esc, the `close` action, `screen.close()/back()`, `game.resume()`, and a bound vanilla "Back to Game" button.
  Going to another screen (a parent, a child, a screen the server or another mod opens) and leaving the world close at once.
- Replaced container screens (inventory, chests …) animate out too. The container is closed on the server at once (the carried item goes back, the chest closes),
  and only the document stays on screen: slots, items, the carried item and tooltips are no longer drawn while it closes.
  Container screens that some code closes without closing the container first still close at once.
- Items in slots fade with their cells. A slot whose cell is fully transparent is hidden (and can't be clicked).
  On a 1:1 screen (`vanilla-slots`) the opacity of the `container-area` elements (or the root) decides.

## Nesting

Rules can contain rules (CSS Nesting):

```css
.card {
  padding: 4;
  &:hover { background: #333344; }      /* .card:hover */
  .title { color: #FFFFFF; }            /* .card .title */
  > .icon { width: 16; }                /* .card > .icon */
  & + & { margin-top: 4; }              /* .card + .card */
  @media (max-width: 300px) { padding: 1; }
}
```

- `&` is the parent selector. Without `&` the inner rule is a descendant; starting with `>`, `+` or `~` gives that relation.
  With several parents (`a, b`) or `&` not at the start, the parent becomes `:is(parent)`.
- `@media` and `@supports` inside a rule apply to the parent selector. Other nested at-rules are skipped with a warning. Nesting goes up to 8 levels deep.
- In `<style>` you can write `&` without escaping it.

## Diagnostics

The parser is forgiving: a broken rule is skipped and reported, and the rest of the sheet still works. Warnings carry the file and line,
appear in the log, in the [Error Overlay](Error-Overlay) (dev mode) and in the [VS Code Extension](VS-Code-Extension).

- **Unknown property**: `Unknown property 'colour' (did you mean 'color'?)`. The value is still stored. `--variables` and `-vendor-` prefixed properties are never reported.
- **Bad value** for a known property (`width: abc`, `opacity: red`, `display: flexx`, `filter: blur(2px)`): a warning, the value is still stored.
  Lengths, numbers, colours, keyword lists and the main shorthands (`margin padding border border-radius box-shadow background font-weight flex grid-template-* transition animation content cursor font-family text-decoration filter`) are checked;
  values with `var()`, `calc()`, `min()`, `max()`, `clamp()`, `attr()` or bindings are not.
- **Unsupported selector or pseudo-class**, **unsupported at-rule**, **bad `@import`**, **nesting too deep**: the rule is skipped with a warning.
- The same checks run on style properties written as XML attributes in `.uiml` files.

## Not supported yet

- `blur()` in `filter`, and `backdrop-filter` (the game only offers one full-screen blur per frame; use `<screen use="blur">`). Using them gives a warning.
- 3D transforms (`rotateX`, `rotateY`, `perspective` …).
- `mix-blend-mode`, `background-blend-mode`.
- `clip-path: polygon()` and `path()`.
- `@container`, `@layer`, `@scope`, `@font-face` (use a resource pack font with `font-family: namespace:path`), `@page`.
- Pseudo-elements other than `::before`/`::after` (`::first-line`, `::first-letter`, `::placeholder` …); pseudo-classes `:target`, `:lang()`, `:any-link`.
- Document flow layout: `display: block/inline/inline-block` flow, `float`, tables, multi-column layout, `writing-mode`.
- Logical properties (`margin-inline`, `inline-size` …; note that `block-size` here is the screen background tile size) and the `inset` shorthand.
- `overflow: scroll|auto` on ordinary containers (use `<scroll>`), `scroll-snap`.
- `text-shadow` blur, `word-break: keep-all`, `min-content`/`max-content` grid tracks.

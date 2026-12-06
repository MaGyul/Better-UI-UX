**English** · [한국어](In-Game-Editor-ko)

# In-Game Editor

![Editing a screen with F8](images/In-Game-Editor-editing.png)

With a UI screen open, press **F8** to edit it with the mouse. Edits are applied to the original XML text, so **comments,
indentation and attribute order are kept** when you save.

On a replaced container screen (inventory, chest, furnace) F8 opens the editor in place. While you edit, the slots and items are not drawn and can't be clicked;
F8 or **Exit** returns to the same container (it stays open), and Esc closes it after that.
Screens a server opened, the config screen and the script consent prompt can't be edited: F8 says so.

## Opening the editor

The editor is off by default (so it never shows up in a modpack for players). Turn it on while you build screens:

| How | Notes |
|---|---|
| `[editor] enabled = true` in `config/better-uiux/config.toml` | Permanent |
| JVM argument `-Dbetteruiux.editor.enabled=true` | Overrides the file. Modpack makers can use it to force the setting either way |
| `/uiux edit <id>` | Opens a screen with the editor already on |
| `/uiux editor` | Opens an **empty editor** with no screen: pick a screen from the list (or the **File** menu) or create one |

While it is off, F8 only shows a hint and the editor code is never loaded.

Close the editor with **F8**, the **Exit** button, or **Esc** with nothing selected. Closing also closes the screen being edited.
If there are unsaved changes you are asked to **Save and close**, **Don't save** or **Cancel**.

## Layout

```
┌──────────────────────────────────────────────────────────┐
│ File Save Undo Redo Dup Del Wrap Align Grid View … Exit  │ ← toolbar
├────────────────┬─────────────────────────┬───────────────┤
│ Blocks         │                         │ Properties    │
│ Basic Input    │    (the screen being    │ tag  panel #1 │
│ Layout Misc    │         edited)         │ id    a       │
│ [Label][Button]│                         │ Width 50      │
├────────────────┤                         │ …             │
│ Tree       - + │                         │               │
│ ▣ screen       │                         │               │
│  ▣ panel#a     │                         │               │
└────────────────┴─────────────────────────┴───────────────┘
```

- **Blocks** (left, top): the common built-in tags, in four tabs — Basic, Input, Layout, Misc. Widgets are described in [Built-in Tags](Built-in-Tags).
  Tags that are not in the palette (`<rich-text>`, `<list>`, `<popover>`, `<form>`, `<shortcut>`, `<item-slot>`, `<item-grid>`, `<player-model>`, `<mod-widgets>`) are written in the file,
  for example in the [code editor](#code-editor).
- **Tree** (left, bottom): the document structure. `-`/`+` on a row collapses or expands it; the header's `-`/`+` collapses or expands all.
  Selecting an element on the screen expands its ancestors. The **Search** box filters by tag, id or text (parents of matches stay visible).
- **Properties** (right): the selected element's attributes and styles. Scroll it with the wheel; click a section header to fold it.
- The help line sits at the top centre; notifications such as "Saved" fade in at the bottom right. **F1** or **?** opens the full key list.

**Panels and toolbar.** The small `<` / `>` tabs on a panel's edge collapse it; hovering the screen edge for a moment slides a collapsed panel back
in over the canvas. **Hide** on the toolbar hides it until you hover the top edge (**Pin** keeps it shown). **Tab** hides or shows everything.
Collapsed states are remembered in `config.toml` (`[editor] leftCollapsed`, `rightCollapsed`, `toolbarHidden`).
On a narrow window, toolbar buttons that don't fit move into a `…` menu.

## Adding and arranging elements

| To … | Do |
|---|---|
| **Add an element** | Drag a block onto the screen or into the tree. The container it will go into gets a green outline |
| Place it exactly | Drop it on a free-layout container (such as `panel`): the element's centre lands where you dropped it (saved as `x`/`y`) |
| Insert between siblings | Drop it on a `row` or `column`: a green line shows where it will go |
| Add quickly | **Click** a block instead of dragging: it is added at the end of the selected container, in the middle of the visible area |
| **Restructure** | Drag a tree row onto another row's **top edge** (before), **middle** (inside) or **bottom edge** (after) |
| **Delete** | Drag an element (on screen or in the tree) onto the block panel — it turns red — or press **Delete** |
| Cancel a drag | **Esc** while dragging |

An element cannot be dropped inside itself (red outline). While you drag an element on the canvas, the side panels hide and a delete zone appears at the bottom left.

### Selecting, moving and resizing

| Action | How |
|---|---|
| Select | Click an element, or a tree row. **Ctrl/Shift+click** adds or removes; dragging on empty space selects everything fully inside the rectangle |
| Move | Drag the selection. In a free-layout parent this changes `x`/`y`; in a `row`/`column` it changes the order |
| Resize | Drag one of the eight handles (`width`/`height`). Hold **Shift** to keep the width:height ratio the element had when you started; a corner follows the axis you moved more, a side handle keeps the other axis centred. Shift on a handle of the selected element resizes instead of adding to the selection |
| Nudge | Arrow keys (1 px), **Shift**+arrows (8 px). Inside a `row`/`column` the arrows move the element one place in the order |
| Snap | Elements snap to the edges and centres of siblings and the parent (pink guide lines). **Grid** toggles an 8 px grid |
| Duplicate | **Ctrl+D** or **Dup**. The copy's `id` gets `_copy` so ids never clash |
| Copy / cut / paste | **Ctrl+C / Ctrl+X / Ctrl+V** work on whole elements. They go to the system clipboard as XML, so you can paste into another screen |
| Wrap / unwrap | **Wrap ▸ row/column/panel/stack**, or **Ctrl+G** (column). **Ctrl+Shift+G** unwraps. `x`, `y` and `anchor` move to the new container so nothing shifts |
| Align | **Align** menu (nine directions). In a free-layout parent it sets the anchor; in a row/column it sets `align-self` |
| Draw order | **[** back, **]** forward (within the same parent) |
| Undo / redo | **Ctrl+Z / Ctrl+Y** (or **Ctrl+Shift+Z**). One drag is one step; the last 200 document steps are kept |

With several elements selected, dragging, arrow keys, Delete, Ctrl+D and Align apply to all of them (one undo step). Esc keeps only the primary one;
the Properties panel shows the primary one.

**Staying on screen.** Dragging, resizing, arrow keys and dropped blocks keep elements **inside their parent** (or the game window for top-level elements).
Typing a number in the Properties panel is not limited.

**Automatic anchors.** Drop an element within 8 px of its parent's **right or bottom edge** and it is anchored there (`anchor="top-right"` and so on),
so it stays attached when the window size changes. Lining it up on a **centre line** (pink guide) anchors it to the centre; moving it back to the left edge returns to
left/top. An existing anchor is sticky — moving less than 12 px from its line doesn't change it. **Anchor:auto / Anchor:keep** on the toolbar turns this off.
Changing **Anchor** in the Properties panel keeps the element where it is and recomputes `x`/`y` for the new anchor.

**Panning.** Mouse **wheel** over the canvas or **middle-button drag** pans the view. **Fit!** (highlighted when panned) or **Home** returns.
While panned, the real game-window bounds are outlined in blue. Selecting an element in the tree scrolls the view just enough to reveal it.
Over a `scroll` element the wheel scrolls its content instead, and clicking a tab header switches tabs.

## Editing properties

Click a value to select all of it, type, and press **Enter** to confirm or **Esc** to cancel; clicking outside also confirms. Emptying a field removes the attribute.
Text fields behave like the chat box: click to place the caret, drag or double-click to select, **Ctrl+←/→** by word, **Ctrl+Backspace** deletes a word,
**Ctrl+A/C/X/V**. IME composition (Korean, Japanese, Chinese …) is shown in the usual Minecraft composition window.

Different kinds of values get different editors:

- **Choices** (Anchor, Align …) open a list; **switches** (Visible, Enabled, Checked) toggle on click.
- **Numbers** have `-`/`+` buttons, and **↑/↓** while editing (Shift = 8). A `row`/`column` cannot be made smaller than its content.
- **Colours** (Background, Text color, Border color, and fill colours such as Bar color) open a colour picker: saturation/brightness square, hue and alpha bars,
  and the 16 Minecraft colours. The preview updates live; Enter confirms (one undo step), Esc restores.
- **Events** (`onClick`, `onChange`) autocomplete registered action ids; **↑/↓** choose, **Tab** or click fills in.
- **Item id** (▦) opens an item grid you can search by typing. **Image/video `src`** (▦) lists files from `config/better-uiux/images/` and the pack.
- Elements made from a template (`<use>`) appear as `use` in the tree; their parameters (text, action …) are editable. Elements produced by `<for>`/`<if>` are marked
  **Repeated**: editing them changes the template.

**Advanced sections** at the bottom of the panel (fold open by clicking):

- **Size & position**: `min/max-width/height`, `box-sizing`, `position`, `z-index`, flex item properties (`grow`, `flex-shrink`, `align-self`, `order`), `flex-wrap`, grid properties.
- **Text** (label/button): `font-size`, `font-weight`, `line-height`, `letter-spacing`, `text-align`, `vertical-align`, `white-space`, `text-transform`, `text-overflow`, `text-decoration`.
- **Effects**: `border-style`, `border-radius`, `box-shadow`, `outline-width/color/offset`.

**Where a value is written.** If a value already lives in the inline `style`, it is changed there; if it is an XML attribute, the attribute is changed;
if a stylesheet sets it, the editor writes an inline `style` (XML attributes lose to stylesheets). Hovering a field shows its **source**
(inline, a stylesheet rule such as `.card { width: 9 }`, XML attribute, tag default, inherited, or a state rule like `:hover`).

### Style rules and keyframes

- **Style rules**: the rules from the document's `<style>` that match the selected element, grouped by selector. Edit a value, empty it to delete the declaration,
  or use `+ Add` with `property: value`.
- **Stylesheet: file**: the same for stylesheets loaded with `<link href="x.uicss"/>`, plus `+ New rule`. Changes are written to that file immediately.
- **Keyframes: name**: the `@keyframes` used by the element's `animation`, by stop (`from`, `50%`, `to`). Edit, delete, `+ Add` a declaration, `+ New stop`.

Comments and indentation in stylesheets are kept, and **Ctrl+Z/Y** undo file edits in the same timeline as document edits. If the file was changed outside the game after that edit (for example in VS Code), Ctrl+Z/Y writes nothing and warns first; press it again to overwrite the file anyway.

## Menus

| Menu | Items |
|---|---|
| **File** | Open another screen; **New screen: blank / dialog**; **Edit in game: file**; **Open in external editor: file** |
| **View** | **View XML** (read-only, the selected element's lines highlighted); **State preview: hover / active / focus** (forces that state, including ancestor and sibling state rules); **Size**: lay the screen out at 960×540 … 320×180 regardless of window size (not saved to the file); **Help** |
| **Wrap**, **Align** | See above |
| **Pub** | Save, then publish to the server you are on ([Server Sync](Server-Sync#publishing-from-the-editor)) |

Hovering a toolbar button shows a tooltip.

## New screens and saving

**Ctrl+S** or **Save** writes the file atomically:

- a screen in a folder pack → the file in the pack (and `<link>` stylesheets into their files),
- a loose screen → `config/better-uiux/ui/<id>.uiml`,
- a **built-in** screen (such as `demo`) → a copy in the user folder, which takes priority from then on. The original is never touched.

Zip and jar packs open in the editor, but saving is refused as read-only.

**File → New screen** does **not** create a file right away. The screen opens titled "(new file – not saved)", and `new_N.uiml` is created on the first save.
Close it without saving and nothing is left behind. In a pack, new screens are created at the pack root.

**Save conflicts.** If the file changed outside the editor since you opened it, the first save only warns; save again to overwrite.

**Autosave and recovery.** Unsaved edits are written every 5 seconds to a file in `config/better-uiux/autosave/`, one per screen id. The name starts with `~`; lowercase letters, digits, `.` and `-` are kept, and every other byte is written as `~xx` (for example `packs:p/sub/x` becomes `~packs~3ap~2fsub~2fx.uiml`). Files left by versions before this change are not read. They are removed when you save or close normally.
If the game ended without saving, opening the editor offers **Recover / Discard / Later**.

While editing, animations and hover effects are paused and hot reload of the edited document is held back.

## Code editor

**File → Edit in game: name** opens the document (`.uiml`) or a file it loads (`.uicss`, `.uijs`, fragments, shaders used by `shader("…")`) in a full-screen code editor.
Shaders (`.fsh`, `.glsl`) are coloured as GLSL and reload in the screen within half a second after saving ([Shaders](Shaders)).
With `[editor] externalEditor = "ingame"`, **Ctrl+E**, **Ctrl+Shift+E** and the `»` buttons open this instead of an outside editor.

| Action | Keys |
|---|---|
| Save / close | **Ctrl+S** / **Esc** (warns once if unsaved; press again to discard). F8 also closes the code editor first |
| Find / replace / go to line | **Ctrl+F** (Enter next, Shift+Enter previous, `Aa` match case) / **Ctrl+H** (Tab moves between fields, Enter replaces, Ctrl+Enter replaces all) / **Ctrl+G** |
| Edit | Undo **Ctrl+Z**, redo **Ctrl+Y** (**Ctrl+Shift+Z**), duplicate line **Ctrl+D**; **Ctrl+C/X** with no selection take the whole line; **Tab/Shift+Tab** indent (each line of a multi-line selection) |
| Move | Arrows, **Ctrl+←/→** by word, **Home** (first character ↔ line start), **Ctrl+Home/End**, **PageUp/Down** |
| Mouse | Click places the caret, drag selects (dragging past the edge scrolls), double-click selects a word and triple-click the line, **Shift+click** extends the selection; wheel or drag the scroll bar on the right, **Shift+wheel** (or a sideways touchpad swipe) scrolls long lines sideways; right-click for cut, copy, paste and select all |

- Enter keeps the indentation and adds a level after `{ [ (` or an opening XML tag; typing `}` on a blank line removes one. The indent unit (tab, 2 or 4 spaces)
  and line endings are detected from the file and kept: in a file that mixes CRLF and LF, lines you did not touch (including lines you moved) keep their own ending, and new lines use the more common one. If only the line endings change outside, the editor follows the file.
- XML/CSS/JS highlighting, line numbers, current-line highlight, matching-bracket underline, and a status line with line, column, language and indentation.
- **Saving the document** turns it into the visual editor's text (Ctrl+Z in the visual editor undoes it). If the XML is broken, nothing is saved and the error line turns red.
  If the document changes outside while open, it reloads when the code editor has no edits (also when the outside text is broken XML, so you can fix it here), and only warns when it does or when the visual editor has unsaved changes.
- **Saving a linked file** writes it at once and redraws. If it changed outside since you opened it, press Ctrl+S again to overwrite. The same applies to the document. If the file changes outside again after that warning, Ctrl+S asks again.
  If it changes outside while open, it reloads when you have no edits, and only warns when you do.
- Not yet: syntax checks for `.uijs`/`.uicss` (errors show in the [Error Overlay](Error-Overlay) when run), completion, autosave of code-editor text.

## External editor

For whole files, open them in an outside editor such as VS Code. Saving there reloads in the editor through hot reload (`[hotReload] enabled = true`, the default).

| Where | Opens |
|---|---|
| **Ctrl+E** | The current document (`.uiml`) |
| **Ctrl+Shift+E** | The first `<script src>` file (or the document) |
| **File → Open in external editor: name** | The document and every file it loads with `<link href>`, `<script src>`, `<include src>`, `<import src>` |
| `»` at the end of a **Stylesheet** or **Keyframes** section header | That stylesheet |
| `»` at the end of an event field whose value is `script:fn` | The file and line where `fn` is defined (falls back to the start of the first script) |

Which editor is used is set by `[editor] externalEditor`:

- `"auto"` (default): VS Code, then VSCodium (from PATH and common install locations), else the OS default. With VS Code, the UI folder or pack root opens as the workspace and the cursor goes to the line.
- `"system"`: the OS default (Windows file association, macOS `open -t`, Linux `xdg-open`).
- A command template, e.g. `"code -g {file}:{line}"` or `"\"C:/Program Files/Sublime Text/subl.exe\" {file}:{line}"`. `{file}`, `{line}` and `{dir}` (workspace) are substituted;
  without `{file}` the path is appended. It runs without a shell, so pipes and redirection don't work.
- `"ingame"`: the [code editor](#code-editor) above.

Notes:

- Opening a **built-in** file first copies it to `config/better-uiux/ui` and opens the copy; that screen uses the copy from then on. Files inside zip/jar packs cannot be opened.
- When the file is saved outside: with no unsaved editor changes the new version is taken (Ctrl+Z goes back); with unsaved changes it is not taken, you are told,
  and the next save asks before overwriting. If only a stylesheet or script changed, the screen redraws with your current edits. Broken XML keeps the current screen and reports the error.
- For safety only UI text files are opened (`.uiml .uicss .uijs .js .cjs .mjs .json .xml .css .txt .md`). On Windows, VS Code's `code.cmd` is bypassed so `cmd.exe` is never involved,
  and paths containing `& | < > ^ % ! "` are not passed to other `.cmd`/`.bat` editors.

## Good to know

- Property names appear translated in the panel (in Korean when the game language is Korean); files always get the real attribute names.
- Text input is only enabled while a property field is being edited (Minecraft 26.x receives text through SDL and needs text input switched on explicitly).
- If input behaves oddly, run with `-Dbetteruiux.debug=true`: the mouse, key and text events the editor receives are logged.
- The elements *inside* an `<include>` or `<use>` expansion are not in the source file; clicking one selects the nearest ancestor that is (for `<use>`, the `use` element itself).

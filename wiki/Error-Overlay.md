**English** · [한국어](Error-Overlay-ko)

# Error Overlay

![The error panel for an XML error](images/Error-Overlay-panel.png)

When something goes wrong while you build a UI, Better UI/UX covers the screen with an error panel, much like Vite's error overlay. It shows:

- the kind of problem (XML, CSS, Script, Runtime, Resource, Screen),
- the message,
- the location as `file:line:column`,
- a code frame: the source lines around the error, with the error line highlighted and a `^` under the column,
- the stack.

Fix the file and save it: hot reload reads it again, and the panel closes by itself once the error is gone.

## Turning it on or off

```toml
# config/better-uiux/config.toml
[errors]
overlay = "auto"     # auto | on | off
```

| Value | Behaviour |
|---|---|
| `auto` (default) | On while `[hotReload] enabled` or `[editor] enabled` is on — that is what counts as "building a UI" |
| `on` | Always on |
| `off` | No panel; only a one-line strip at the top of the screen, which also carries the location (`file:line`) |

Hot reload is on by default. When you ship a modpack, turn `[hotReload] enabled` off; with `auto` that also turns the panel off.
The setting is also in the config screen (**General → UI error screen**), and can be forced with `-Dbetteruiux.errors.overlay=on` ([Configuration](Configuration)).

## How it works

| Situation | What you see |
|---|---|
| Errors: XML syntax, script exceptions, layout or drawing exceptions, a document that fails to load | The error panel over the screen. While it is up it **blocks all input** to the screen beneath |
| Warnings: CSS properties or values, include/template problems, images or videos that fail to load, `console.warn` / `console.error` | A badge at the bottom right, such as `1 error(s) · 2 warning(s)`. The screen stays usable |

- **Esc** or **X** closes the panel.
  - An error you closed is not shown again when it happens again, so an error that fires every frame does not trap you.
  - A new error opens the panel again.
  - A hot reload forgets what you closed, so the same error shows again after you save.
- With the panel closed, Esc closes the screen as usual.
- With several errors, **← →** or the `<` `>` buttons switch between them. The mouse wheel, ↑ ↓, PageUp / PageDown and Home / End scroll the body.
- The stack shows 8 lines; click `… n more (click to show)` below it to expand it.
- Clicking the badge opens a panel with all errors and warnings.
- An error that repeats is shown once with `(happened n times)`.
- Clicking a location (`file:line`) opens the file at that line: in VS Code when the [VS Code extension](VS-Code-Extension) is connected, otherwise with `[editor] externalEditor` ([In-Game Editor](In-Game-Editor#external-editor)).
- While the in-game editor (F8) is on, errors go to the editor's status bar instead and the panel does not open. F8 still works while the panel is up, also on replaced container screens.

## Source locations

| Source | Location |
|---|---|
| XML syntax error | File, line and column, with a code frame |
| Syntax error in an `<include>`d file | Line and column in that file |
| include / template / use / parameter warnings | The file and line of the element |
| `.uicss` files and `<style>` in a document | Line and column in the sheet (for `<style>`, lines of the document) and a code frame |
| Script syntax errors and exceptions | The script file (or, for an inline `<script>`, the document line), line, column, code frame and JS stack |
| Uncaught errors in event handlers, timers and Promises | The first frame of your own code in the JS stack |
| Exceptions during layout or drawing | The Java stack. The render loop keeps running; the exception becomes an error |

- `console.error` and `console.warn` are warnings (badge). Only uncaught exceptions open the panel.
- Errors inside a module loaded with `require()` have a location and stack, but no code frame.

## HUD errors

A [HUD](HUD) never takes keyboard input and takes the mouse only while the HUD mouse key is held ([Using the mouse on a HUD](HUD#using-the-mouse-on-a-hud)), so it never opens the panel. Instead a badge appears at the top right: `HUD: 1 error(s) — /uiux errors`.

`/uiux errors` opens the recent UI errors in the error screen. It collects HUD load failures, errors and warnings from HUD documents, and screens that failed to open.
With nothing recorded it says `No recent UI errors`.

## Screens that fail to open

- When `/uiux open`, or a screen a server opens, cannot be opened — the file does not exist, it fails to load, or the pack has no such screen — the error screen appears. Closing it returns to the previous screen.
  Outside development mode the problem is reported in chat instead.
- An XML syntax error keeps the screen open and shows the panel on top of it. Fix the file and save, and the screen appears.
- When replacing a vanilla screen fails ([Replacing Vanilla Screens](Replacing-Vanilla-Screens)), no error screen appears, because the original vanilla screen is still shown.
  The **log** gets `screen replace failed: <screen id> -> <UI id>` with the location, code frame and stack instead.
  The same failure for the same screen is logged only once until `/uiux packs reload`.

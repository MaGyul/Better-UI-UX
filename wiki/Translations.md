**English** · [한국어](Translations-ko)

# Translations

Text the player sees is written as a **translation key** instead of literal text, and looked up in the game's current language.
If a string is missing in that language, the `en_us` string is used, and if it is missing there too, the key itself is shown.

## Language files

| What | Where |
|---|---|
| A UI pack's strings | `lang/<language>.json` at the pack root, next to `manifest.json` ([UI Packs](UI-Packs)) |
| Strings for loose screens in `config/better-uiux/ui` | `config/better-uiux/ui/lang/<language>.json` |
| A mod's strings | `assets/<namespace>/lang/<language>.json` in the mod, as for any Minecraft mod |

The format is the same as a Minecraft lang file: one flat JSON object of key → string. The file name is the game's language code
(`en_us`, `ko_kr`, `ja_jp`, ...).

```json
{
  "shop.title": "Shop",
  "shop.coins": "{coins} coins",
  "shop.bought": "Bought %s × %s"
}
```

- Placeholders: `%s` (in order), `%1$s` (by position), `%%` (a literal percent sign). Arguments come from `i18n.t` in scripts (or `I18n.tr` in Java);
  a placeholder with no argument is left as is.
- Better UI/UX's own strings (`better_uiux.*`) ship in English and Korean. A resource pack can override them or add a language with
  `assets/better_uiux/lang/<language>.json`.
- Editing a lang file in a folder pack reloads the screens that use it (hot reload).

## In documents: {t:key}

`{t:key}` works anywhere a `.uiml` takes text: `text`, `title`, `placeholder`, `tooltip`, `options`, element bodies, and `content` in CSS.

```xml
<screen>
  <label text="{t:shop.title}" />
  <label text="{t:shop.coins}" />
  <select options="{t:color.red},{t:color.blue}" values="red,blue" value="red" />
  <button text="{t:menu.options}" />
</screen>
```

Lookup order:

1. the document's own pack (or the ui folder): `lang/<current language>.json`, then `lang/en_us.json`;
2. the game's language table — vanilla keys, other mods' keys and resource packs (so `{t:menu.options}` gives the game's own "Options...");
3. Better UI/UX's own strings;
4. otherwise the key is shown.

- Translation happens first, then `{name}` bindings are filled in. To put a value into a string, write `{name}` inside the string (`"shop.coins": "{coins} coins"`);
  `{t:key}` itself takes no arguments. A key may contain only letters, digits, `_`, `.` and `-`.
- `{t:key}` inside an `<include>`d fragment is looked up in the language files of the **including** document's pack. Language files of packs listed in
  `dependencies` are not searched.
- In `<select>`, `options` are the labels shown and `values` the value for each one. The `value` attribute and what `onChange` receives come from `values`,
  so they don't change with the language. Without `values`, the label is the value.
- `name` and `description` in `manifest.json` may use `{t:key}` too (translated in `/uiux packs`).
- When the player changes the game language, open screens redraw in the new language right away.

## In scripts: i18n.t

`i18n.t(key, ...args)` is a global in every script:

```js
document.querySelector('#status').textContent = i18n.t('shop.bought', itemName, count);
```

It looks keys up in the same order as `{t:key}` in the document and fills `%s` placeholders with the arguments (up to 16, turned into strings).
An unknown key returns the key. When no arguments are needed, you can also assign `'{t:shop.title}'` to `textContent` and it is translated like document text.

Text from `uiux:text` (formatted text, translation components) is described in [Script Modules](Script-Modules#uiuxtext).

## Server packs

When a server sends packs ([Server Sync](Server-Sync)), the bundle includes `<language>.json` files directly under a `lang` folder
(`server-ui/lang/ko_kr.json`, `server-ui/<pack>/lang/en_us.json`). Other JSON files are not sent, apart from `manifest.json`.

Translation is always done in the **client's** language. Values a server pushes with `StateSet` are finished text and are not translated,
so text that needs translating belongs in the document as `{t:key}`, not in state values.

## From Java

Mods use `dev.magyul.betteruiux.core.i18n.I18n`: `I18n.tr(key, args...)` translates in the current language, and `I18n.msg(key, args...)` carries a key and arguments
so the receiving side translates it. Messages a server sends to clients (publish results, `/serverui` replies) travel as keys and are translated on the client;
clients without the mod and the server console see English. Strings an admin writes in `config.toml` are sent as is. See [Java API](Java-API).

## Known limits

- Warnings produced while loading a document (stylesheets, includes, manifest) are made in the language of that moment. After switching language, reopen the screen to see them in the new one.
- Text a screen filled from Java with `setText` (such as the script consent prompt) stays in the language the screen was opened in.
- Error messages from `<mc-viewer>` (`err.message`) depend on the client language — don't compare them in scripts.
- The explanatory comments in a freshly created `config.toml` are in Korean.

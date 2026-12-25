**English** · [한국어](Server-Sync-ko)

# Server Sync

A server running Better UI/UX can send screens and UI packs to players, open them, feed them values and receive button clicks.
This page is for server admins and pack authors.

- Server features turn on only when the mod is installed **on both sides**. If only one side has it, the player still joins and local features keep working; only the server features are off.
- The traffic uses the `better_uiux:sync` channel (optional on NeoForge, so clients without the mod can still join). If the protocol versions differ (currently 3), server features stay off: update the mod on the server and the clients together.

## Sending screens and packs

Put `*.uiml`, `*.uicss`, images and so on in the server's `config/better-uiux/server-ui/`. This folder is the **bundle**, read when the server starts.
Each file in it is a flat screen: `server-ui/shop.uiml` has the id `shop`.

The bundle is tracked by a manifest (path, sha256, size). Clients download **only the files that changed** and keep them in
`config/better-uiux/server-cache/<server address>/files/`, so rejoining is fast.
If the server has no bundle (an empty `server-ui/`, or a bundle rejected at start), the client empties its cache for that server, so old cached screens cannot be opened.

- Allowed types: `uiml`, `uicss`, `uijs`, `png`, `jpg`, `jpeg`, `gif`, video (`mp4`, `m4v`, `mov`, `webm`, `mkv`, `avi`) and sound (`ogg`, `oga`, `opus`, `mp3`, `m4a`, `aac`, `wav`, `flac`).
  JSON is allowed only as a pack's `manifest.json` and as language files (`lang/<language>.json`, [Translations](Translations)). Other files are skipped with a warning in the server log.
- Paths may not contain `..`, a leading `/`, `\` or `:`. Segments use letters, digits, `_`, `-`, `.` and spaces.

### UI packs

[UI packs](UI-Packs) can be sent as well. Relative paths inside the pack (styles, includes, scripts, **images**) work as they do locally.

| Put on the server | Id on the client | Sent |
|---|---|---|
| `config/better-uiux/server-ui/<folder>/manifest.json` | `server:<folder>` | Always |
| `config/better-uiux/server-ui/<name>.zip` | `server:<name>` (the server unpacks it) | Always |
| `uiuxpacks/<folder or zip>` in the server's game folder | `packs:<name>` (original id) | Only if the client **does not have** a pack with that id |
| `uiux/<folder>` in a server mod | `<modid>:<folder>` (original id) | Only if the client **does not have** a pack with that id |

- `uiuxpacks/` and mod packs are compared **by pack id only**. If the client has a pack with the same id, it keeps its own even if the content or version differs.
  To force the server's content, put the pack in `server-ui/<folder>/` instead (`server:<folder>` is always sent).
- This mod's own packs (`better_uiux:…`) are never sent: every client using server UI already has them.
- `[server] sharePacks = false` stops sending `uiuxpacks/` and mod packs. Packs in `server-ui/` are sent regardless.
- A pack whose `manifest.json` is invalid, or cannot be loaded (for example it hits a bundle limit), is not sent at all, and the server log says why. Its other files are not sent as a plain subfolder. `server-ui/_packs` (and `_packs.zip`) is a reserved name.
- If `server-ui/<name>/` and `server-ui/<name>.zip` both exist, the folder wins only when it is a valid pack (it has a valid `manifest.json`). Otherwise the zip is sent and the folder's files are left out. Either way the server log warns.
- A file that breaks a rule (path format, the 8 MB per-file limit, a path that differs from another only in letter case, the bundle limits) is left out on its own with a warning. The rest of the bundle is still sent.
- On the client, server packs are **read-only** and exist only while connected. `/uiux open` cannot open them; only the server can. The manifest's `hud` is ignored (joining a server never adds a HUD by itself).
- `dependencies` of a server pack can only point at other packs sent by the same server.

### Limits

| Limit | Value |
|---|---|
| Files in the bundle | 256 |
| Bundle total | 16 MB |
| One file | 8 MB |

`server-ui/` and the shared packs count together. In `server-ui/`, a file that breaks a rule (a type the bundle can't hold, over 8 MB, a Windows device name such as `CON`, `NUL`, `COM1` or `nul.png`, a path that differs from another only in upper/lower case, or a file past the file-count or size limit) is **left out on its own** with a warning in the server log. The rest of the bundle is still sent. Files are taken in path order, so the same files are kept every time. A shared pack that would cross a limit is **left out as a whole** (never half-sent), and the server log names it.
Files are sent in 16 KB chunks, 8 per tick (about 2.5 MB/s per player). Keep large media on https instead ([below](#images-video-and-audio)).

## Opening screens

```
/serverui open <player> <id>                  # flat screen: server-ui/<id>.uiml
/serverui open <player> server:shop           # the entry screen of a pack the server sent
/serverui open <player> mymod:shop/pages/buy  # a screen inside a pack (one the client has, or one the server sent)
/serverui close <player> <id>
/serverui state <player> <key> <value>        # read in documents as {server.<key>}
/serverui reload                              # re-read server-ui/, uiuxpacks/, mod packs and [server] settings
```

- `/serverui` needs the `better_uiux:serverui` permission (permission level 2 by default, see [Permission nodes](#permission-nodes)).
- `reload` also needs `better_uiux:publish` (the same as publishing). Connected clients get the new file list and download only what changed.
- `open`, `close` and `state` reply with the result. If the player has no server UI support (no mod, or server features off), they say so and nothing happens. `close` also says when that screen was not open for the player.
- Ids use letters, digits, `_ . : - /`, up to 128 characters. Pack screen ids are `<ns>:<pack>[/<path>]` ([UI Packs](UI-Packs#opening-screens)).
- If the client has neither the pack nor the screen, nothing opens and the client reports the screen as closed. A flat screen that is still downloading opens when the download finishes.
- The id stays exactly as the server sent it: unlike a local open, `packs:shop` is not turned into `packs:shop/index`. The server tracks actions and closing by that id.
- Server screens cannot be opened in the [In-Game Editor](In-Game-Editor).

### Displays in the world

A server can attach a screen to a vanilla display entity (`item_display`, `block_display` or `text_display`). It is drawn in the world at the entity, with no collision and no clicks.

```
/serverui display spawn <id> [<width> <height> [<pos> [<rotation>]]]
/serverui display set <entities> <id> [<width> <height>]
/serverui display clear <entities>
```

- `spawn` creates an empty `item_display` with the screen. Without a position it goes where the command runs, and without a rotation it faces whoever ran the command.
- `set` changes the screen of existing displays and keeps their params (and their size, unless you give one). `clear` removes the UI but **keeps the entity**; use `/kill` to remove both.
- The size is in GUI pixels, 16 to 1024 per side (default 160×90). 40 pixels are 1 block. The entity's position is the bottom centre.
- In these commands ids are lower case, and an id without a namespace is a flat screen (`shop` is `server-ui/shop.uiml`).

The screen is stored in the entity's `data` tag, so it is saved with the world and works with vanilla commands:

```
/summon item_display ~ ~2 ~ {billboard:"vertical",data:{better_uiux:{ui:"server:shop",width:160,height:90,params:{who:"Alex"}}}}
/data merge entity @e[type=item_display,limit=1,sort=nearest] {data:{better_uiux:{params:{who:"Sam"}}}}
```

- Position, rotation, `billboard`, `transformation` (with its interpolation), `brightness` and `view_range` come from the entity. `width`, `height` and the item, block or text of the entity work as in vanilla.
- `params` (strings, numbers and `true`/`false`) show in the document as `{params.<key>}`. Changing them loads the document again, so use [values](#values-and-button-actions) (`{server.<key>}`) for things that change often. Those can differ per player.
- A change made with `/data` appears within a second. Data that can't be used is ignored, and the server log says why.
- Players without the mod see the plain entity. Displays the server placed can be turned off by each player ([`[displays]`](Configuration#displays)).
- Scripts run only if the player [allowed them](#script-consent). Shaders that need the player's permission stay blank until the player has allowed them on a screen this server opened; a display never opens the prompt.
- One player is sent at most 512 displays at a time, and the client shows the nearest 32 by default. A display closer than half a block to the camera is not drawn.

### Screen closed notification

When the player closes a server screen (a button, Esc, disconnecting, the server's `close`), the client tells the server. From then on the server ignores actions from that screen.

### Local or server files

When a local file has the same id as a server screen (`config/better-uiux/ui/<id>.uiml`), one of them must win.

- **In practice the player's file wins** unless the player opted in (below), so players can restyle a server screen. Server values and actions still work.
- Packs work the same way, per pack: when opening `server:<pack>`, if a local `packs:<same name>` pack contains the same screen, the local one opens.
  `uiuxpacks/` and mod packs from the server are not affected: a client that has the same pack id always uses its own (it never downloads it).
- The server states its intent with `[server] policy = "server-first"` (default) or `"local-first"`.
- Server files win only if the server asks for server-first **and** the player allowed it with `[server] allowOverride = true`. A server cannot override local files on its own.

## Values and button actions

`/serverui state` (or `ServerSync.set` in Java) sets a value for one player. Documents read it as `{server.<key>}`:

```xml
<screen title="Shop">
  <label text="Coins: {server.coins}"/>
  <for each="server.top" as="p">
    <label text="{p.name}"/>
  </for>
  <button text="Buy" onClick="server:shop:buy" arg-item="sword" arg-n="2"/>
</screen>
```

- A value that is a whole number becomes a number; anything else is text. A value not yet sent shows as an empty string.
- A value written as JSON array or object text (`[...]`, `{...}`) can be used with paths and loops: `{server.top.0.name}`, `<for each="server.top" as="p">`.
  `{server.top}` itself shows the raw text. See [Value bindings](UIML-Reference#value-bindings).

  ```
  /serverui state Steve top [{"name":"Alex"},{"name":"Sam"}]
  ```
- Values are per player and per connection: at most 256 keys, keys up to 128 characters (documents see keys made of letters, digits, `_ . -`), values about 4 KB.

### Button actions

`onClick="server:<action>"` sends the action to the server. Every `arg-<name>` attribute becomes an argument: `true`/`false` become booleans,
integers and decimals become numbers, anything else is text.

The server converts the arguments with the action's registered **schema** and checks them. It drops the action (and counts a violation) if the action is not registered,
an argument is unknown, missing or out of range, the screen it came from is not open, or the action was registered for other screens only. Actions are registered in Java:

```java
ServerSync.registerAction("shop:buy",
    ActionSchema.none().with("item", Arg.string(32)).with("n", Arg.integer(1, 64)),
    Set.of("mymod:shop"),                 // optional: the screens allowed to send it
    (player, uiId, args) -> { ... });     // the ServerPlayer, the sending screen, the checked arguments
```

Argument types: `Arg.string(maxLen)`, `Arg.integer(min, max)`, `Arg.number(min, max)`, `Arg.bool()`, each with `.optional()`.
Java can also open and close screens and set values with `ServerSync.open(player, id, params)`, `ServerSync.close(player, id)` and `ServerSync.set(player, key, value)`.
The `params` of `open` show in that screen as `{params.key}` and in its scripts as `screen.params`. More in [Java API](Java-API).

## Images, video and audio

Don't put large files in the bundle. Use https addresses with a sha256 pin instead, and keep only small UI files in `server-ui/`:

```xml
<image src="https://cdn.example.com/banner.png#sha256=5776cd87...(64 hex digits)"/>
```

- With the client's default `[media] remote = "pinned"`, only pinned addresses load, and the downloaded file must match the hash. `"on"` also allows unpinned addresses, `"off"` disables remote media.
- https on port 443 only, host names only (no IP, `localhost` or `.local`), private and loopback addresses are refused, and there are size and time limits.
- Media files inside the bundle (png, mp4, ogg …) work **only inside a UI pack** (relative paths). Flat server screens cannot use them with `file:` — use https.

Details in [Images, Video and Audio](Images-Video-Audio).

## Security rules

- Everything a client sends is checked (size, format, counts). Each problem counts as a violation; after more than 10 violations (the count resets after 60 seconds without one)
  the server turns off server features for that client. The connection stays.
- Messages are limited to 100 per second (burst 200). Button actions are limited to 5 per second (burst 10); extra clicks are dropped silently and are not violations.
- Each bundle file is sent at most once per manifest: asking again for a file that was already sent or is waiting to be sent does nothing, and listing the same file twice in one request, or sending the join hello again, counts as a violation. When a client's server features are turned off, the files still waiting to be sent to it are dropped.
- Scripts in server screens run only if the player **allowed this server's scripts** ([Script consent](#script-consent)). They can use only READ modules ([Script Modules](Script-Modules#permissions)) and can never run Minecraft commands.
- Server screens cannot be opened in the in-game editor.
- Packs with shaders are sent only when the server has the `shader-glsl` addon, and only if every shader passes its check; the client checks them again and
  asks once per server before drawing shaders whose loops can't be proven to end ([Shaders → Server packs](Shaders#server-packs)).
- Client-to-server packets must fit in 32 KB (loader/vanilla limit), so bundle requests are split.

## Script consent

Scripts in server screens need the player's permission. Instead of asking players to edit config files, the client shows a prompt while joining
(after login, **before entering the world**, the same moment as the server resource pack prompt).

```toml
# The server's config/better-uiux/config.toml
[server]
scripts = "off"            # "off" (default) | "optional" | "required"
scriptsMessage = ""        # extra note shown in the prompt (optional, plain text, up to 256 characters)
requireMod = false         # true: clients without this mod cannot join
requireModMessage = ""     # text for their disconnect screen (optional)
```

| `scripts` | Prompt | If the player declines |
|---|---|---|
| `off` | Not shown | — (server-screen scripts stay off for everyone, even with `allowScripts = true`; singleplayer is not affected) |
| `optional` | Shown | The player joins; server-screen scripts are off for that player only |
| `required` | Shown, saying that allowing is required and declining leaves the server | **The player is disconnected** |

- The prompt shows the server address, what scripts can and cannot do, the server's `scriptsMessage`, whether it is required, a "Don't ask again for this server" checkbox (on by default) and Allow/Decline. Esc means Decline.
  The prompt is a Better UI/UX screen in the mod's own pack `better_uiux:consent`, so a user pack or a server pack cannot replace it.
- With no answer within 2 minutes, `required` disconnects and `optional` counts as declined and lets the player in.
- **Remembered choices** are stored per server address in `config/better-uiux/server-consent.toml`. With a remembered Allow, the player joins without a prompt.
  A Decline on a `required` server is never remembered (otherwise the player would be disconnected every time without seeing why).
  `/uiux consent` lists remembered servers; `/uiux consent reset [server]` forgets one, or all.
- **Client setting** `[server] allowScripts`: `"ask"` (default, ask per server), `true` (always allow without asking), `false` (always decline without asking).
  It can also be changed on the Server tab of the in-game settings screen ([Configuration](Configuration)). Joining a `required` server with `false` disconnects with the reason.
- **Consent is per connection.** `allowScripts = true` only answers the prompt without asking: scripts in server screens run only when that server asked for consent on this connection and you allowed it.
  The answer is reset when a new connection starts and when you disconnect, so it never carries over to another server or to the next connection, even when the previous connection was cut off before you entered the world.
  A server that sends you back to the configuration phase keeps it.
- Without the script runtime (better-uiux-script) the player cannot allow: they join `optional` servers without scripts and cannot join `required` servers.
- In singleplayer you are never asked (the files are yours). Players joining your LAN world are asked.
- **`requireMod`** is independent of `scripts`. With `true`, clients without the mod (or with an old version that has no consent support) cannot join;
  since no prompt can be shown to them, the disconnect screen shows `requireModMessage`. With `false` (default) they join as usual, without server UI.
- The server trusts the client's answer. It has no way to check whether a client actually runs scripts.

## Configuration

All keys live in the `[server]` section of `config/better-uiux/config.toml`. The generated default file has no `[server]` section: add it yourself.
The server reads its keys at start-up.

| Key | Side | Default | Meaning |
|---|---|---|---|
| `scripts` | Server | `"off"` | `"off"`, `"optional"` or `"required"` — see [Script consent](#script-consent) |
| `scriptsMessage` | Server | `""` | Extra note in the consent prompt (plain text, up to 256 characters) |
| `requireMod` | Server | `false` | Refuse clients without Better UI/UX |
| `requireModMessage` | Server | `""` | Disconnect text for those clients (empty: a built-in English message) |
| `sharePacks` | Server | `true` | Also send `uiuxpacks/` and mod packs |
| `policy` | Server | `"server-first"` | The server's preference when a local file has the same id: `"server-first"` or `"local-first"` |
| `allowScripts` | Client | `"ask"` | `"ask"`, `true` or `false` — run scripts in server screens |
| `allowOverride` | Client | `false` | Let a server-first server's files win over your local files |

The client's `[media] remote` (default `"pinned"`) controls https media, see [Images, Video and Audio](Images-Video-Audio). Other keys are in [Configuration](Configuration).

## Permission nodes

| Node | Used for | Default |
|---|---|---|
| `better_uiux:publish` | Publishing from the editor to the server | Permission level 4 |
| `better_uiux:serverui` | The `/serverui` command | Permission level 2 |

- **Fabric**: uses Fabric API's permission-api-v1, which permission mods such as LuckPerms implement. No extra library is needed. In LuckPerms, write the node as `better_uiux.publish`.
- **NeoForge**: registered as PermissionAPI nodes. If the permission handler gives no value, the default level applies.
- If a node has no value, the default level decides. If checking fails with an error, access is denied.
- The console and command blocks have no nodes and are judged by the default level.

## Publishing from the editor

Players with permission can upload screens from their client straight to the server.

- Use the editor toolbar's **Pub** button (saves, then publishes; see [In-Game Editor](In-Game-Editor)) or the client command `/uiux publish <id>`. It works only while connected to a server with server features on.
- **Flat screen** (`/uiux publish shop`): uploads `ui/<id>.uiml` and the local files it uses through `<include src>` and `<link href>`. Images and video are not uploaded; use https addresses.
- **UI pack** (`/uiux publish packs:<pack>`, or Pub while editing one of its screens): folder packs only (`uiuxpacks/<folder>`).
  **Every file** of the pack (manifest, uiml/uicss/uijs, images, video) goes to the server's `server-ui/<pack>/` and is sent to everyone as `server:<pack>`.
  Files of types the bundle cannot hold are skipped, and the chat lists them.
- **Limits**: 256 files, 16 MB in total, 8 MB per file (the same as the bundle). Content is sent in 16 KB chunks, 4 per tick (about 1.3 MB/s), so 16 MB takes about 13 seconds.
  Uploads over 1 MB show progress in chat.
  The publish is refused **before upload** if `server-ui/` would then exceed the bundle limits, or if the file list does not fit in one 32 KB packet (very many or very long paths).
  A publish that would leave a pack with an invalid `manifest.json` is refused before anything is saved.
  It is also refused if a path differs only in letter case from a file already on the server, or if it would write into `server-ui/<name>/` while the server is using `server-ui/<name>.zip` for that name (remove or rename the zip first).
- **Permission**: node `better_uiux:publish` (default permission level 4). With a permission mod (e.g. LuckPerms) you can allow or deny it per player; with no value, the default level decides.
  The server checks both when the upload starts and when it saves. A refusal counts as a violation.
- The server re-checks paths, hashes and sizes, saves into `server-ui/` atomically and updates the bundle, so every connected client downloads just the changed files.
  The server log records who published which files.

## Known limits

- Publishing only adds or overwrites files. Deleting server files is manual: a file removed from a pack stays on the server.
- Files edited by hand in `server-ui/` (and `[server]` settings) take effect after `/serverui reload` or a server restart. Publishing from the editor updates the bundle at once.
- Publishing a flat screen sends it and the local `ui/` files it includes or links. References to other packs (`packs:…`) are skipped: that pack has to be on the server too.
- Media files in the bundle work only inside UI packs; flat server screens must use https.
- A client that has a pack with the same id never downloads the server's `uiuxpacks/` or mod pack, so with a different version the screen may not look as the server intended.

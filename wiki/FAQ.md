**English** · [한국어](FAQ-ko)

# FAQ

Short answers, with a link to the page that explains each one. Something broken? See [Troubleshooting](Troubleshooting).

## Players

**Is it a client-side mod?**
Yes. Everything — screens, the HUD, replaced vanilla screens, the editor — runs on the client. A server only needs the mod if it wants to send screens to players
([Installation → Requirements](Installation#requirements)).

**Does it work on vanilla servers or servers without the mod?**
Yes. Local features (your packs, replaced screens, HUD) keep working on any server. Only the server features — screens the server sends, server values and button
actions — need the mod on both sides ([Server Sync](Server-Sync)).

**Do I need the mod to see a server's UI?**
Yes. Server screens are drawn by the client mod. Without it you can still join (unless the server sets `[server] requireMod = true`), you just don't see them.

**Can a server run code on my game or replace my screens?**
Only within limits you control. Scripts in server screens run only after you allow that server's scripts in the prompt shown when joining, and then only with
read-only modules and no commands ([Server Sync → Script consent](Server-Sync#script-consent)). Server files never replace your own files unless you set
`[server] allowOverride = true` ([Local or server files](Server-Sync#local-or-server-files)), server packs can never replace vanilla screens or add a HUD,
and https media must be pinned by default ([Loading from https](Images-Video-Audio#loading-from-https)).

**Where do I download it? Is it on Modrinth?**
For now, on [GitHub Releases](https://github.com/MaGyul/Better-UI-UX/releases) only: the mod jar, the optional script runtime and the VS Code extension
([Installation → Download](Installation#download)). Modrinth will come later.

**Which Minecraft versions and loaders are supported?**
Minecraft 26.3 on Fabric and NeoForge, Java 25 ([Home → Supported versions](Home#supported-versions)). Fabric is the most tested ([Known Limitations](Known-Limitations)).

**Which video and audio formats play without FFmpeg?**
mp4/m4v/mov (H.264 + AAC), m4a, mp3, wav, ogg/oga/opus (Vorbis, Opus) and flac. webm, mkv, avi and ADTS `.aac` need FFmpeg, which the mod downloads by itself on first
launch ([Formats](Images-Video-Audio#formats), [Decoders](Images-Video-Audio#decoders)).

**What does the mod download, and can I stop it?**
Only FFmpeg, from Maven Central, with a fixed version and SHA-256. `[media] ffmpeg = "off"` stops it; the pure-Java decoders are used instead
([Installation → FFmpeg](Installation#ffmpeg-for-video-and-audio)). https images and video in screens are separate, controlled by `[media] remote`.

**What is the license?**
Apache License 2.0. FFmpeg (LGPL) is not in the jar; it is downloaded unmodified at run time ([License notices](Images-Video-Audio#license-notices)).

## Pack authors

**Where do my packs go?**
In `<game folder>/uiuxpacks/<folder>/`, next to `mods/`, each with a `manifest.json` that has `"format": 1` ([UI Packs → Where packs live](UI-Packs#where-packs-live)).
The [Quick Start](Quick-Start) walks through a first pack.

**Why doesn't my script run?**
Usually one of three things ([Scripting → Turning it on](Scripting#turning-it-on)):

- `[scripting] enabled` is `false` (the default) — it is needed for screens you open yourself and for HUDs;
- the script runtime `better-uiux-script-graal-<version>.jar` is not in `mods/` — `<script>` is then ignored with a warning;
- on a screen a server opened, you did not allow that server's scripts — `enabled` doesn't matter there.

More in [Troubleshooting → Scripts don't run](Troubleshooting#scripts-dont-run).

**Can I replace the title screen (or pause menu, inventory …)?**
Yes. Turn on `[screens] enabled`, list your pack in `[screens] packs` and map screen ids to files with `replaces` in its `manifest.json`.
Copying the built-in `better_uiux:vanilla` pack is the easiest start ([Replacing Vanilla Screens](Replacing-Vanilla-Screens)).

**Will buttons that other mods add to those screens disappear?**
No. The original screen keeps running invisibly, and other mods' buttons are drawn where they were or wherever you put `<mod-widgets>`
([Buttons added by other mods](Replacing-Vanilla-Screens#buttons-added-by-other-mods)). They get mouse input only, not keyboard input.

**Can I replace another mod's screen?**
Yes, with its class name: `class:com.example.SomeScreen`. `/uiux screens` shows the id of the screen that is open ([Screen ids](Replacing-Vanilla-Screens#screen-ids)).

**I replaced a container screen, but it still looks vanilla. Why?**
Run `/uiux screens` with it open. Screens that handle input or slots themselves (enchanting table, stonecutter, loom, villager trading, crafter, anvil, most mod machines)
stay vanilla on purpose, and so do the creative inventory and the lectern. Horse and nautilus inventories need a `class:` id. The built-in inventory, chest and
furnace documents are meant to look like vanilla (`vanilla-slots`); copy them and change them
([Troubleshooting](Troubleshooting#a-replaced-vanilla-screen-stays-vanilla)).

**Do I have to restart the game after editing a file?**
No. Folder packs and `config/better-uiux/ui/` hot-reload on save while `[hotReload] enabled = true` (the default). Zip and jar packs do not
([UI Packs → Editing and hot reload](UI-Packs#editing-and-hot-reload)). New or removed packs need `/uiux packs reload`.

**Can I edit packs in VS Code?**
Yes. The [VS Code Extension](VS-Code-Extension) checks and completes `.uiml`, `.uicss`, `.uijs` and `manifest.json`, and connects to the running game to show its errors and console.

**Can I ship packs inside my own mod?**
Yes: put them in `src/main/resources/uiux/<folder>/` and open them as `<modid>:<folder>` ([UI Packs → Shipping a pack from a mod](UI-Packs#shipping-a-pack-from-a-mod), [Java API](Java-API)).

## Modpack makers and server admins

**Is it safe to leave the editor on in a modpack?**
Leave it off. `[editor] enabled` is `false` by default; while it is off, F8 only shows a hint and the editor code is never loaded ([In-Game Editor](In-Game-Editor#opening-the-editor)).
Also turn `[hotReload] enabled` off when you ship: in `auto` mode it also turns off the error overlay, the VS Code bridge and the type files.
To force both regardless of the player's config, add `-Dbetteruiux.editor.enabled=false -Dbetteruiux.hotReload.enabled=false` to the JVM arguments (lower-case keys work too)
([Configuration → Locking values for modpacks](Configuration#locking-values-for-modpacks)).

**Should I include the script runtime?**
Only if a pack you ship uses scripts. It is about 37 MB and cannot limit a script's memory use, so enable scripting only for packs you trust ([Installation → Download](Installation#download)).

**How do I send screens to players?**
Put `.uiml` files or pack folders in the server's `config/better-uiux/server-ui/` and open them with `/serverui open <player> <id>` ([Server Sync](Server-Sync)).

**Can I require players to have the mod, or to allow scripts?**
Yes, with `[server] requireMod` and `[server] scripts = "required"`. The default `config.toml` has no `[server]` section; add it by hand
([Server Sync → Configuration](Server-Sync#configuration)).

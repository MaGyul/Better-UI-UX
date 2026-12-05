**English** · [한국어](docs/CONTRIBUTING-ko.md)

# Contributing to Better UI/UX

Thanks for helping. This page covers how the repository is laid out, how to build and test, the code style, and how to report a problem.
For how the mod is used, see the [Wiki](https://github.com/MaGyul/Better-UI-UX/wiki).

## Repository layout

| Module | What it is | License |
|---|---|---|
| `api` | The public Java API other mods compile against (`UiApi`, `UiGfx`, `ShaderSpec`, …) | Apache-2.0 |
| `core` | The engine without Minecraft: UIML parser, UICSS, layout, animation, DOM, editor model, packs, sync bundles | Apache-2.0 |
| `backend-mc26` | Everything that talks to Minecraft 26.x: screens, rendering, input, media, commands, built-in packs | Apache-2.0 |
| `fabric`, `neoforge` | Loader entry points, mixins and the release jars. Fabric also holds the client GameTests (`fabric/src/gametest`) | Apache-2.0 |
| `shaded-jaad` | The JAAD AAC decoder fork, relocated into our package | Apache-2.0 |
| `script-graal` | Optional addon: the JavaScript runtime (GraalJS) | Apache-2.0 |
| `shader-glsl` | Optional addon: checks and rewrites pack GLSL shaders with glsl-transformer | **AGPL-3.0** |
| `vscode` | The VS Code extension | Apache-2.0 |
| `wiki` | The GitHub Wiki source: English `wiki/X.md`, Korean `wiki/ko/X-ko.md` | — |
| `docs` | Design plans (`*-plan.md`) and the review log (`code-issues.md`) | — |

`shader-glsl` is AGPL-3.0 because it bundles glsl-transformer. Code there must not be copied into the Apache-2.0 modules, and the main mod
must keep working without it (it reaches the addon only through `core`'s `ShaderChecker` lookup).

## Building

Requires **JDK 25**; Gradle fetches everything else. Node.js is needed only for the VS Code extension.

```
./gradlew build                          # all modules, with unit tests
./gradlew :fabric:runClient              # Fabric dev client
./gradlew :neoforge:runClient            # NeoForge dev client
./gradlew :script-graal:bundleJar        # the script addon jar (about 39 MB)
./gradlew :shader-glsl:bundleJar         # the shader addon jar
cd vscode && npm install && npm run package   # the .vsix
```

## Testing

Run what fits your change, in this order:

| What | Command | When |
|---|---|---|
| Core unit tests | `./gradlew :core:test` | Every change to `core` |
| Addon unit tests | `./gradlew :script-graal:test` / `./gradlew :shader-glsl:test` | Changes to that addon |
| One client GameTest | `./gradlew :fabric:runClientGameTest -PgameTests=Name` | While working on something you can see in game. `Name` is part of the class name in `fabric/src/gametest`; separate several with commas |
| All client GameTests | `./gradlew :fabric:runClientGameTest` | Once, when you are done (about 8 minutes) |
| Dedicated server smoke | `./gradlew :fabric:runServerSmoke :neoforge:runServerSmoke` | Changes to server sync, commands or anything loaded on a server |
| VS Code extension | `cd vscode && npm test` | Changes in `vscode` |
| Wiki images | `./gradlew :fabric:runClientGameTest -PgameTests=WikiShots` | After a visible UI change on a page with a preview image. Rewrites `wiki/images/*.png` (English UI, fixed seed world); left out of the full run |
| UIML schema | `./gradlew :core:generateUimlSchema` | After changing tags or attributes (`TagSpecs`); commit the regenerated XSD |

- A bug fix comes with a test that fails without the fix, where that is practical.
- GameTests open a real window and world. Don't touch the mouse or keyboard while they run.
- NeoForge has no GameTest suite here. For loader-specific code, also start `:neoforge:runClient` and try it by hand, and say in the pull request what you checked.

## Code style

- Java: 4-space indentation, lines up to about 160 characters, braces on the same line. Follow the style of the file you are in.
- Comments and Javadoc say **why**; the code already says what. Public API (`api`) needs Javadoc.
- Text a player can see goes in the language files, always in both `en_us.json` and `ko_kr.json`. Built-in packs have their own `lang/` folders.
- Minecraft 26.x is not obfuscated, so reflection can use names. When a reflective lookup fails, log one warning and turn that feature off; never crash the game.
  Before using a new Minecraft class or method, check its signature with `javap` against the game jar the build uses.
- Keep `core` free of Minecraft classes. Anything that needs the game goes in `backend-mc26`, behind an interface in `core` or `api`.
- Render-thread work stays on the render thread; file and network work goes to a worker and comes back with a task.
- Don't add a dependency without discussing it first in an issue, and keep its license compatible with the module it goes into.

## Documentation

- A change that users can see updates the wiki in the same commit, in **both** languages (`wiki/X.md` and `wiki/ko/X-ko.md`).
- Larger features start as a plan in `docs/*-plan.md`; change the plan first, then the code.

## Commits and pull requests

- Branch from `develop` (`feat/…`, `fix/…`, `docs/…`) and open the pull request against `develop`. `main` only receives releases.
- Commit subjects: `feat(scope): …`, `fix(scope): …`, `docs(scope): …`, `test(scope): …`, `chore(scope): …`, written in English in the imperative or as a short description.
- One topic per pull request. Describe what changed, how you tested it (commands and anything checked by hand), and which loaders you tried.

## Reporting a problem

Open an [issue](https://github.com/MaGyul/Better-UI-UX/issues) with:

- Minecraft, loader (Fabric or NeoForge) and Better UI/UX versions, and the addons you use.
- The steps to reproduce, ideally with the smallest pack that shows it.
- `logs/latest.log` from the game folder (lines starting with `[better-uiux]` matter most).
- If an error screen appeared, its text (the [Error Overlay](https://github.com/MaGyul/Better-UI-UX/wiki/Error-Overlay) shows file, line and code frame;
  `/uiux errors` lists recent ones).

The [Troubleshooting](https://github.com/MaGyul/Better-UI-UX/wiki/Troubleshooting) page may already have the answer.

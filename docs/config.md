# 설정 화면

설정은 `config/better-uiux/config.toml` 에 있다. 파일을 직접 고치지 않고 게임 안의 설정 화면에서도 바꿀 수 있다.

## 여는 법

| 로더 | 위치 |
|---|---|
| Fabric | [ModMenu](https://modrinth.com/mod/modmenu) 를 설치하면 **Mods → Better UI/UX → 설정 버튼**. ModMenu 는 선택이다(없어도 모드는 그대로 돌고, 파일로 설정한다) |
| NeoForge | 타이틀 화면의 **Mods → Better UI/UX → Config** (NeoForge 기본 모드 목록) |

화면은 이 모드의 UI 시스템으로 만든 모드 팩 `better_uiux:config`(리소스 `uiux/config/`)다. 모드 id 네임스페이스라 사용자의 `uiuxpacks/` 팩이나 서버가 보낸 팩으로 바꿀 수 없다.
화면을 불러오지 못하면 오류를 알리는 바닐라 화면이 뜬다(그때는 파일을 직접 고친다).

## 항목

| 탭 | 설정 |
|---|---|
| 일반 | `[hotReload] enabled`, `[editor] enabled`, `[errors] overlay` |
| 화면·HUD | `[screens] enabled`(바닐라 화면 대체, 기본 꺼짐 — 켜면 다른 모드의 버튼 같은 일부 요소가 안 보일 수 있다는 경고가 강조된다. 끄면 아래 두 칸은 흐려진다), `[screens] packs`, `[screens] foreignWidgets`, `[hud] ids`, 월드에 놓인 UI `[displays] enabled`, `server`(서버가 놓은 것), `maxVisible`, `maxTextureMB`, `maxFps`, `maxScripted`, `scale` |
| 스크립트 | `[scripting] enabled`, `commands`, `modules` |
| 미디어 | `[media] remote`, `ffmpeg` |
| 서버 | 접속할 때(클라이언트): `[server] allowScripts`, `allowOverride` · 이 컴퓨터가 서버일 때: `[server] scripts`, `scriptsMessage`, `requireMod`, `requireModMessage`, `sharePacks`, `policy` ([server-sync.md](server-sync.md)) |

각 항목에 마우스를 올리면 설명이 뜬다. **설정 폴더 열기** 버튼은 `config/better-uiux` 를 연다.

## 저장

- **저장**을 누르면 바뀐 값만 `config.toml` 에 쓴다. 주석과 다른 줄은 그대로 두고, 파일에 없던 키(섹션)는 더한다. 바꾸지 않은 기본값은 쓰지 않는다.
- **취소** / Esc 는 저장하지 않고 이전 화면으로 돌아간다.
- 대부분 바로 적용된다(설정은 쓸 때마다 파일에서 읽는다. HUD 는 저장할 때 다시 읽는다).
  `[media] ffmpeg` 은 게임을 다시 시작해야 하고, 서버 쪽 설정은 다음에 서버(싱글플레이/LAN 포함)를 열 때 적용된다.
- 실행 인자 `-Dbetteruiux.<섹션>.<키>=값` 으로 고정한 설정(모드팩 제작자용)은 화면에서 바꿀 수 없게 막히고, 저장할 때도 건드리지 않는다.
- 글자 칸의 값에서 `"` 와 `\`, 줄바꿈은 빠진다(설정 파일 형식이 escape 를 지원하지 않는다).

## 개발

- 코드: `backend-mc26/.../mc26/config/ConfigScreen.java`(값 채우기/저장, 액션 `better_uiux:config_save` · `config_cancel` · `config_folder`),
  Fabric `ModMenuIntegration`(entrypoint `modmenu`), NeoForge `BetterUiuxNeoForgeClient`(`IConfigScreenFactory`).
- 입력 요소의 id 는 설정 키의 점을 `-` 로 바꾼 것이다(`hotReload.enabled` → `#hotReload-enabled`). 항목을 더하려면 `index.uiml` 에 요소를 놓고 `ConfigScreen.FIELDS` 에 키·종류·기본값을 더한다.
- Fabric 개발 실행에서 ModMenu 를 함께 띄우려면 `./gradlew :fabric:runClient -PmodMenu`(기본은 띄우지 않는다: GameTest 의 타이틀 화면이 바뀌지 않게).
- GameTest: `ConfigScreenClientGameTest`(`./gradlew :fabric:runClientGameTest`).

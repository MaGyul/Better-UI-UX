[English](Configuration) · **한국어**

# 설정

![게임 내 설정 화면](images/Configuration-screen.png)

모든 설정은 `config/better-uiux/config.toml`에 있습니다. 이 파일은 게임을 처음 켤 때 주석과 기본값이 담긴 채로 만들어집니다.
아무 텍스트 편집기로 고쳐도 되고, 대부분의 설정은 게임의 설정 화면에서도 바꿀 수 있습니다.

```toml
# config/better-uiux/config.toml
[hotReload]
enabled = true

[scripting]
enabled = true
commands = "say, tellraw"
```

이 파일은 TOML의 일부만 씁니다. `[section]` 머리, 한 줄에 하나씩 `key = value`, `#` 주석입니다.

- 글자 값은 큰따옴표로 감쌉니다. 이스케이프가 없어서 값에 `"`를 넣을 수 없습니다. 따옴표 안의 ` #`은 글자의 일부이고, 닫는 따옴표 뒤의 ` #`은 주석의 시작입니다(`message = "See #rules" # note`는 `See #rules`로 읽힙니다). 닫는 따옴표 뒤에 다른 글자가 더 있으면 예전 방식대로 읽습니다. 즉 ` #` 앞까지 전부를 값으로 하고 바깥 따옴표를 뗍니다. 따옴표 바로 앞의 `\`는 그 따옴표를 글자 안에 남기므로, 폴더 경로는 `\`로 끝내지 말고 `/`로 쓰세요(`"D:/packs/"`).
- 켜기/끄기 값: `true`, `on`, `yes`, `1`은 켜짐, `false`, `off`, `no`, `0`은 꺼짐입니다(대소문자 무관, 공백 무시). 그 밖의 값은 기본값을 쓰고 경고를 남깁니다.
- `[media] remote`, `[screens] foreignWidgets`, `[server] policy` 같은 단어 값은 대소문자와 앞뒤 공백을 무시합니다(`" Off "`는 `off`). 모르는 단어는 기본값을 쓰고 경고를 남깁니다.
- 글자 값 안의 목록은 쉼표로 구분합니다(`"say, tellraw"`). `[editor] linkedPacks`만 `|`를 씁니다.
- 없는 키는 기본값을 씁니다. 처음 만들어진 파일에는 모든 키가 들어 있지 않으니, `[server]`, `[scripting.storage]`, 스크립트 제한 값은 필요할 때 직접 추가하세요.
- 대부분의 설정은 쓸 때마다 파일에서 읽으므로 게임이 도는 동안 파일을 고쳐도 됩니다(각 변경이 언제 적용되는지는 [저장](#저장하기) 참고).

## 설정 화면 열기

| 로더 | 위치 |
|---|---|
| Fabric | [Mod Menu](https://modrinth.com/mod/modmenu)가 있으면 **모드 → Better UI/UX → 설정 버튼**. Mod Menu는 선택 사항이며, 없으면 파일을 직접 고치세요 |
| NeoForge | NeoForge 모드 목록의 **모드 → Better UI/UX → 설정** |

화면에는 **일반**, **화면 및 HUD**, **스크립트**, **미디어**, **서버** 탭이 있습니다. 설정 위에 마우스를 올리면 설명이 나옵니다. **설정 폴더 열기**는 `config/better-uiux`를 엽니다.

모든 키가 화면에 있지는 않습니다. 아래 [옵션](#옵션)에 어느 키가 화면에 있는지 적어 두었습니다. 이 화면 자체가 모드에 든 UI 팩(`better_uiux:config`)이라 `uiuxpacks/`의 팩이나 서버가 보낸 팩으로 대체할 수 없습니다.
화면을 불러오지 못하면 평범한 바닐라 화면으로 그렇다고 알립니다(`설정 화면을 열지 못했습니다`). 그때는 파일을 직접 고치세요.

### 저장하기

- **저장**은 바꾼 값만 씁니다. 주석과 다른 줄은 그대로 두고, 없는 키와 섹션은 추가하며, 바꾸지 않은 기본값은 쓰지 않습니다.
- **취소**나 Esc는 저장하지 않고 돌아갑니다.
- 입력칸의 `"`, `\`, 줄바꿈은 저장할 때 지웁니다(파일 형식에 이스케이프가 없으므로).
- 바뀐 설정이 적용되는 때:
  - 대부분의 설정(핫 리로드, 편집기, 오류 화면, 스크립트, 화면 대체): 다음에 화면을 열 때.
  - `[displays]`, `[hud] ids`, `[editor] bridge`, `[editor] linkedPacks`, `[editor] types`: 설정 화면에서 저장하거나 `/uiux packs reload`를 실행할 때(브리지를 열거나 닫고 타입을 다시 씀). 파일만 고쳤다면 다음 재시작이나 다시 읽기 때.
  - `[media] ffmpeg`: 게임을 다시 시작한 뒤. `/uiux types`와 `/uiux bridge`는 언제든 됩니다. `/uiux bridge`로 연 브리지는 `bridge`가 `off`가 아니면 다시 읽어도 열린 채로 있습니다.
  - `[server]` 호스팅 설정: 서버가 다음에 시작할 때(싱글플레이와 LAN 포함).

### 모드팩에서 값 고정하기

JVM 인수 `-Dbetteruiux.<section>.<key>=<value>`는 파일보다 우선합니다. 모드팩 제작자는 이것으로 플레이어 설정과 상관없이 값을 고정할 수 있습니다.
섹션과 키는 파일에 적힌 대로 써도, 소문자로 써도 됩니다. `-Dbetteruiux.hotReload.enabled=false`와 `-Dbetteruiux.hotreload.enabled=false` 모두 됩니다. 둘 다 있으면 파일에 적힌 대로 쓴 쪽이 이기며, 설정 화면의 고정 안내에 그 인수가 나옵니다.

```
-Dbetteruiux.hotReload.enabled=false
-Dbetteruiux.editor.enabled=false
-Dbetteruiux.screens.foreignWidgets=vanilla
-Dbetteruiux.scripting.storage.maxBytes=1048576
```

고정된 설정은 설정 화면에서 회색으로 보이고(`실행 인수(…)로 고정되어 있어 여기서 바꿀 수 없습니다.`), 저장할 때 절대 쓰지 않습니다.

## 옵션

**화면** 열은 그 설정이 있는 설정 화면의 탭입니다. `—`는 파일에만 있다는 뜻입니다.

### [hotReload]

| 키 | 기본값 | 화면 | 하는 일 |
|---|---|---|---|
| `enabled` | `true` | 일반 | `.uiml`, `.uicss`, `.uijs` 파일을 지켜보다가 바뀌면 열린 화면에 바로 반영합니다([빠른 시작](Quick-Start-ko)). [오류 화면](Error-Overlay-ko)과 `auto` 모드의 [VS Code](VS-Code-Extension-ko) 브리지도 켭니다. 모드팩을 배포할 때는 끄세요 |

### [editor]

| 키 | 기본값 | 화면 | 하는 일 |
|---|---|---|---|
| `enabled` | `false` | 일반 | 게임 내 편집기(F8, `/uiux edit`)([게임 내 편집기](In-Game-Editor-ko)). 모드팩을 배포할 때는 끄세요 |
| `externalEditor` | `"auto"` | — | "외부 편집기에서 열기"와 오류 화면의 위치 클릭이 파일을 여는 방법: `auto`(VS Code, 다음 VSCodium, 그다음 시스템 기본값), `system`, `ingame`(내장 코드 편집기), 또는 `"code -g {file}:{line}"` 같은 명령([외부 편집기](In-Game-Editor-ko#외부-편집기)) |
| `types` | `"auto"` | — | 시작할 때 VS Code용 스크립트 타입 정의와 `jsconfig.json`을 `config/better-uiux/types/`에 씁니다: `auto`(핫 리로드나 편집기가 켜져 있을 때), `on`, `off`. `/uiux types`는 언제든 씁니다([VS Code 확장](VS-Code-Extension-ko)) |
| `bridge` | `"auto"` | — | VS Code 확장이 연결하는 로컬 브리지(`127.0.0.1`, 토큰 필요): `auto`(핫 리로드나 편집기가 켜져 있을 때), `on`, `off` |
| `bridgeEval` | `false` | — | VS Code가 열린 화면의 스크립트에서 코드를 실행하도록 허용("Evaluate in the game screen's script") |
| `linkedPacks` | `""` | — | VS Code가 연결하도록 허락한 게임 밖의 팩 폴더(`\|`로 구분). 게임이 써 넣으며, 항목을 지우면 연결이 풀립니다. 브리지가 켜져 있을 때만 씁니다 |

편집기는 패널 상태(`leftCollapsed`, `rightCollapsed`, `toolbarHidden`)도 여기에 저장합니다. 직접 정할 필요는 없습니다.

### [errors]

| 키 | 기본값 | 화면 | 하는 일 |
|---|---|---|---|
| `overlay` | `"auto"` | 일반 | [오류 화면](Error-Overlay-ko): `auto`(핫 리로드나 편집기가 켜져 있을 때), `on`, `off`(맨 위의 한 줄 띠만) |

### [screens]

| 키 | 기본값 | 화면 | 하는 일 |
|---|---|---|---|
| `enabled` | `false` | 화면 및 HUD | 바닐라 화면을 UI 팩의 화면으로 바꿉니다([바닐라 화면 대체](Replacing-Vanilla-Screens-ko)). 이 키가 없으면(예전 파일) `packs`가 비어 있지 않을 때 켜진 것으로 봅니다 |
| `packs` | `""` | 화면 및 HUD | 바닐라 화면을 대체할 팩(쉼표로 구분, 앞쪽이 우선). 각 팩 `manifest.json`의 `replaces`가 어느 화면을 대체할지 정합니다. 비어 있으면 내장 `better_uiux:vanilla`를 씁니다 |
| `foreignWidgets` | `"overlay"` | 화면 및 HUD | 대체 화면에 `<mod-widgets>`가 없을 때 다른 모드가 붙이는 버튼 처리: `overlay`(원래 자리에 그림), `vanilla`(그런 버튼이 있으면 바닐라 화면을 씀), `hide`. 팩의 manifest에서 따로 정할 수 있습니다 |
| `reducedMotion` | `false` | 화면 및 HUD | 동작 줄이기: UI 팩의 `@media (prefers-reduced-motion: reduce)` 규칙을 적용합니다(마인크래프트에는 이런 옵션이 없습니다). 열린 화면은 다음 스타일 계산부터 따릅니다 |

### [shaders]

| 키 | 기본값 | 화면 | 하는 일 |
|---|---|---|---|
| `enabled` | `true` | 화면 및 HUD | UI 팩의 GLSL 셰이더를 그립니다(`shader-glsl` 애드온 필요). 끄면 셰이더 레이어는 비고, `image-shader` 이미지는 그냥 그립니다([셰이더](Shaders-ko)) |
| `serverShaders` | `true` | 화면 및 HUD | 서버가 보낸 팩의 셰이더를 그립니다. 끄면 내 팩의 셰이더만 그립니다 |

### [hud]

| 키 | 기본값 | 화면 | 하는 일 |
|---|---|---|---|
| `ids` | `""` | 화면 및 HUD | 늘 [HUD](HUD-ko)로 그릴 문서 id(쉼표로 구분). 예: `"hud_demo"`. 불러온 팩 manifest의 `hud` 항목이 여기에 더해집니다 |

### [displays]

[표시물](Java-API-ko#월드에-놓는-표시물)은 모드, [스크립트](Script-Modules-ko#uiuxdisplay), [접속한 서버](Server-Sync-ko#월드에-놓는-표시물)가 월드에 놓는 UI 문서입니다.

| 키 | 기본값 | 화면 | 하는 일 |
|---|---|---|---|
| `enabled` | `true` | 화면 및 HUD | 표시물을 보여 줍니다. 끄면 그리지 않고 문서도 닫습니다 |
| `server` | `true` | 화면 및 HUD | 서버가 놓은 표시물을 보여 줍니다. 끄면 내 모드와 스크립트가 놓은 것만 보입니다 |
| `maxVisible` | `32` | 화면 및 HUD | 한 번에 보이는 수. 가까운 것부터 보여 줍니다. 1–256 |
| `maxTextureMB` | `128` | 화면 및 HUD | 표시물의 텍스처가 쓸 수 있는 그래픽 메모리(MB). 가까운 것부터 나눠 줍니다. 1–2048 |
| `maxFps` | `30` | 화면 및 HUD | 표시물 하나를 1초에 다시 그리는 횟수의 상한. 작게 보이는 표시물은 더 드물게 그리고, 한 프레임에는 8개까지만 다시 그립니다. 1–240 |
| `maxScripted` | `8` | 화면 및 HUD | 동시에 스크립트를 돌리는 표시물 문서의 수. 나머지는 자리가 날 때까지 스크립트 없이 보여 줍니다. 0–64 |
| `scale` | `2` | 화면 및 HUD | GUI 1픽셀을 그리는 텍스처 점의 수. 크면 가까이서 또렷하지만 메모리를 제곱으로 더 씁니다. 1–4 |

### [scripting]

| 키 | 기본값 | 화면 | 하는 일 |
|---|---|---|---|
| `enabled` | `false` | 스크립트 | UI 문서의 `<script>`를 실행합니다([스크립트](Scripting-ko)). 별도의 스크립트 모듈(better-uiux-script)이 필요합니다. 믿을 수 있는 UI에만 켜세요. 대체한 바닐라 화면의 스크립트는 이 설정과 상관없이 실행됩니다 |
| `commands` | `""` | 스크립트 | 스크립트가 실행할 수 있는 마인크래프트 명령어의 첫 단어(쉼표로 구분). 비어 있으면 모든 명령어를 거부합니다 |
| `modules` | `"*"` | 스크립트 | `require`할 수 있는 내장 모듈(쉼표로 구분). `*`는 전부, `uiux:*`는 네임스페이스 전체, 앞에 `-`를 붙이면 막습니다(`"*, -uiux:chat"`). 서버가 연 화면은 READ 모듈만 씁니다([스크립트 모듈](Script-Modules-ko#권한)) |
| `defaultHoldMillis` | `250` | — | 취소 가능한 이벤트의 기본 동작이 스크립트의 답을 기다리는 시간(ms). 0–5000 |
| `initWaitMillis` | `300` | — | 화면의 첫 프레임을 보여 주기 전에 스크립트의 `onInit`을 기다리는 시간(ms). 스크립트가 만드는 요소가 뒤늦게 튀어나오지 않게 합니다. 그동안은 이전 화면이 보입니다. 0–2000, 0이면 바로 보여 줌 |
| `maxWorkers` | `4` | — | 문서 하나가 동시에 돌릴 수 있는 워커 수. `0`이면 워커 금지. 0–64 |
| `maxCallMillis` | `1500` | — | `<mc-viewer>`가 있는 문서에서 스크립트 호출 한 번의 시간 제한(ms). 100–30000 |
| `maxStatements` | `5000000` | — | `<mc-viewer>`가 있는 문서에서 호출 한 번의 문장 수 제한. 10000–100000000 |
| `maxHostCalls` | `200000` | — | `<mc-viewer>`가 있는 문서에서 호출 한 번이 뷰어의 `mcv` API를 부를 수 있는 횟수. 100–5000000 |

범위를 벗어난 숫자는 가장 가까운 한계값으로 맞추고, 숫자가 아닌 값은 기본값으로 돌아갑니다.

### [scripting.storage]

스크립트 `storage`와 `globalStorage`의 제한([스크립트](Scripting-ko)).

| 키 | 기본값 | 화면 | 하는 일 |
|---|---|---|---|
| `maxBytes` | `5242880` | — | 팩 하나의 `storage` 파일 크기 제한(바이트). 4096–268435456 |
| `globalMaxBytes` | `5242880` | — | `globalStorage` 파일 크기 제한(바이트). 4096–268435456 |
| `maxEntries` | `10000` | — | 저장소 하나의 항목 수. 1–1000000 |
| `debounceMillis` | `1000` | — | 이 시간(ms) 동안 바뀐 것이 없으면 저장합니다. 100–60000 |
| `maxWaitMillis` | `5000` | — | 값이 계속 바뀌어도 첫 변경 뒤 늦어도 이 시간(ms) 안에는 저장합니다. `debounceMillis`–600000 |

### [media]

| 키 | 기본값 | 화면 | 하는 일 |
|---|---|---|---|
| `remote` | `"pinned"` | 미디어 | https 이미지와 영상: `pinned`(`#sha256=` 고정값이 있는 URL만), `on`(고정값 없는 URL도), `off`([이미지·영상·소리](Images-Video-Audio-ko)) |
| `ffmpeg` | `"auto"` | 미디어 | 여러 영상·소리 형식(webm, mkv, ogg, opus, flac 등)을 위한 FFmpeg. `auto`는 처음 실행할 때 Maven Central에서 `config/better-uiux/natives`로 내려받습니다(약 20–30 MB, 버전 고정과 sha256 확인). `off`는 순수 Java 디코더만 씁니다. 재시작이 필요합니다([설치](Installation-ko#영상과-소리를-위한-ffmpeg)) |
| `maxVideos` | `0` | — | 모든 화면과 HUD를 통틀어 동시에 디코딩하는 `<video>` 요소의 최대 수. `0`은 CPU 코어의 절반(3–8), 그 밖에는 1–16. 나머지는 멈춘 프레임을 보여 줍니다. 설정을 저장하거나 `/uiux packs reload`를 하면 적용됩니다([이미지·영상·소리](Images-Video-Audio-ko#재생)) |

### [server]

이 설정들이 어떻게 맞물리는지는 [서버 동기화](Server-Sync-ko)를 보세요.

서버에 접속할 때(클라이언트):

| 키 | 기본값 | 화면 | 하는 일 |
|---|---|---|---|
| `allowScripts` | `"ask"` | 서버 | 서버가 보낸 화면의 스크립트를 허용할지: `"ask"`(서버마다 물음), `true`(늘 허용), `false`(늘 거부). `/uiux consent`로 기억한 답을 보거나 초기화합니다 |
| `allowOverride` | `false` | 서버 | 서버가 server-first를 요청할 때, 같은 id의 로컬 파일 대신 서버의 UI 파일을 쓸지 |

이 컴퓨터가 서버일 때(싱글플레이, LAN, 전용 서버):

| 키 | 기본값 | 화면 | 하는 일 |
|---|---|---|---|
| `scripts` | `"off"` | 서버 | 접속하는 플레이어에게 스크립트 허용을 물을지: `"off"`, `"optional"`(거부해도 접속 가능), `"required"`(거부하면 연결 끊김) |
| `scriptsMessage` | `""` | 서버 | 허용 확인 창에 보일 안내(일반 텍스트, 최대 256자) |
| `requireMod` | `false` | 서버 | Better UI/UX가 없는 플레이어는 접속할 수 없게 합니다 |
| `requireModMessage` | `""` | 서버 | 그런 플레이어의 연결 끊김 화면에 보일 글 |
| `sharePacks` | `true` | 서버 | 접속하는 플레이어에게 `uiuxpacks/`와 모드 팩을 보냅니다. `server-ui/`의 팩은 항상 보냅니다 |
| `policy` | `"server-first"` | 서버 | 양쪽에 같은 id가 있을 때 서버가 클라이언트에 바라는 쪽: `"server-first"` 또는 `"local-first"`. 서버 쪽이 이기려면 클라이언트에 `allowOverride`도 필요합니다 |

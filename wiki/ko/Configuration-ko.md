[English](Configuration) · **한국어**

# 설정

![게임 안 설정 화면](images/Configuration-screen.png)

모든 설정은 `config/better-uiux/config.toml` 에 있다. 게임을 처음 켤 때 주석과 기본값이 든 파일이 만들어진다.
아무 텍스트 편집기로 고쳐도 되고, 대부분의 설정은 게임 안의 설정 화면에서도 바꿀 수 있다.

```toml
# config/better-uiux/config.toml
[hotReload]
enabled = true

[scripting]
enabled = true
commands = "say, tellraw"
```

파일은 TOML 의 작은 부분만 쓴다. `[섹션]` 머리, 한 줄에 `키 = 값` 하나, `#` 주석이다.

- 글자 값은 큰따옴표로 묶는다. escape 는 지원하지 않아서 값에 `"` 를 넣을 수 없다. 따옴표 안의 ` #` 은 글자이고, 닫는 따옴표 뒤의 ` #` 은 주석의 시작이다(`message = "See #rules" # 메모` 는 `See #rules`). 닫는 따옴표 뒤에 주석이 아닌 글이 있으면 예전처럼 ` #` 앞까지를 읽고 바깥 따옴표만 벗긴다. 따옴표 바로 앞의 `\` 는 그 따옴표를 글자로 남기므로 폴더 경로는 `\` 로 끝내지 말고 `/` 로 쓴다(`"D:/packs/"`).
- 켬/끔 값: `true`, `on`, `yes`, `1` 은 켬, `false`, `off`, `no`, `0` 은 끔이다(대소문자·앞뒤 공백 무관). 그 밖의 값은 기본값을 쓰고 로그에 경고를 남긴다.
- `[media] remote`, `[screens] foreignWidgets`, `[server] policy` 같은 낱말 값은 대소문자와 앞뒤 공백을 무시한다(`" Off "` 는 `off`). 모르는 낱말은 기본값을 쓰고 경고를 남긴다.
- 글자 값 안의 목록은 쉼표로 구분한다(`"say, tellraw"`). `[editor] linkedPacks` 만 `|` 로 구분한다.
- 없는 키는 기본값을 쓴다. 만들어진 파일에 모든 키가 들어 있지는 않다. `[server]`, `[scripting.storage]`, 스크립트 한도는 필요할 때 직접 더한다.
- 대부분의 설정은 쓸 때마다 파일에서 읽으므로 게임이 도는 동안 파일을 고쳐도 된다(언제 적용되는지는 [저장](#저장) 참고).

## 설정 화면 열기

| 로더 | 위치 |
|---|---|
| Fabric | [Mod Menu](https://modrinth.com/mod/modmenu) 를 설치하면 **Mods → Better UI/UX → 설정 버튼**. Mod Menu 는 선택이다. 없으면 파일을 고친다 |
| NeoForge | NeoForge 모드 목록의 **Mods → Better UI/UX → Config** |

화면에는 **일반**, **화면·HUD**, **스크립트**, **미디어**, **서버** 탭이 있다. 항목에 마우스를 올리면 설명이 뜬다. **설정 폴더 열기** 는 `config/better-uiux` 를 연다.

모든 키가 화면에 있지는 않다. 아래 [항목](#항목)에 어느 것이 화면에 있는지 적어 두었다. 화면 자체는 모드에 든 UI 팩(`better_uiux:config`)이라서 `uiuxpacks/` 의 팩이나 서버가 보낸 팩으로 바꿀 수 없다.
화면을 불러오지 못하면 바닐라 화면이 그렇다고 알린다(`설정 화면을 열 수 없습니다`). 그때는 파일을 직접 고친다.

### 저장

- **저장** 을 누르면 바뀐 값만 쓴다. 주석과 다른 줄은 그대로 두고, 파일에 없던 키와 섹션은 더한다. 바꾸지 않은 기본값은 쓰지 않는다.
- **취소** 나 Esc 는 저장하지 않고 돌아간다.
- 글자 칸의 `"`, `\`, 줄바꿈은 저장할 때 빠진다(파일 형식에 escape 가 없다).
- 적용되는 때:
  - 대부분(핫리로드, 에디터, 오류 화면, 스크립트, 화면 대체): 다음에 화면을 열 때.
  - `[hud] ids`, `[editor] bridge`, `[editor] linkedPacks`, `[editor] types`: 설정 화면에서 저장할 때나 `/uiux packs reload` 를 입력할 때(브리지가 열리거나 닫히고, 타입을 다시 쓴다). 파일만 고쳤다면 다시 시작하거나 다시 읽을 때 반영된다.
  - `[media] ffmpeg`: 게임을 다시 시작한 뒤. `/uiux types` 와 `/uiux bridge` 는 언제든 된다. `/uiux bridge` 로 연 브리지는 `bridge` 가 `off` 가 아니면 다시 읽어도 열린 채다.
  - 서버를 열 때 쓰는 `[server]` 설정: 다음에 서버를 열 때(싱글플레이와 LAN 포함).

### 모드팩용 값 고정

JVM 인자 `-Dbetteruiux.<섹션>.<키>=<값>` 은 파일보다 우선한다. 모드팩 제작자는 플레이어의 설정과 상관없이 값을 고정할 때 쓴다.
섹션과 키는 파일에 쓰는 대로 써도, 소문자로 써도 된다: `-Dbetteruiux.hotReload.enabled=false` 와 `-Dbetteruiux.hotreload.enabled=false` 둘 다 된다. 둘 다 있으면 파일과 같은 대소문자 쪽이 우선이고, 설정 화면의 잠금 안내는 실제로 쓴 인자 이름을 보여 준다.

```
-Dbetteruiux.hotReload.enabled=false
-Dbetteruiux.editor.enabled=false
-Dbetteruiux.screens.foreignWidgets=vanilla
-Dbetteruiux.scripting.storage.maxBytes=1048576
```

고정한 설정은 설정 화면에서 흐려지고(`실행 인자(…)로 고정되어 있어 여기서 바꿀 수 없습니다.`) 저장할 때도 쓰지 않는다.

## 항목

**화면** 칸은 그 설정이 있는 설정 화면의 탭이다. `—` 는 파일에서만 바꿀 수 있다는 뜻이다.

### [hotReload]

| 키 | 기본값 | 화면 | 뜻 |
|---|---|---|---|
| `enabled` | `true` | 일반 | `.uiml`, `.uicss`, `.uijs` 파일을 지켜보다가 열린 화면에 바로 반영한다([빠른 시작](Quick-Start-ko)). `auto` 일 때 [오류 화면](Error-Overlay-ko)과 [VS Code](VS-Code-Extension-ko) 브리지도 켠다. 모드팩을 배포할 때는 끈다 |

### [editor]

| 키 | 기본값 | 화면 | 뜻 |
|---|---|---|---|
| `enabled` | `false` | 일반 | 인게임 에디터(F8, `/uiux edit`)([인게임 에디터](In-Game-Editor-ko)). 모드팩을 배포할 때는 끈다 |
| `externalEditor` | `"auto"` | — | "외부 편집기로 열기"와 오류 화면의 위치를 눌렀을 때 파일을 여는 방법: `auto`(VS Code → VSCodium → OS 기본), `system`, `ingame`(게임 안의 코드 편집기), 또는 `"code -g {file}:{line}"` 같은 명령([외부 편집기](In-Game-Editor-ko#외부-편집기)) |
| `types` | `"auto"` | — | 시작할 때 VS Code 용 스크립트 타입 정의와 `jsconfig.json` 을 `config/better-uiux/types/` 에 쓴다: `auto`(핫리로드나 에디터가 켜져 있을 때), `on`, `off`. `/uiux types` 는 언제든 쓴다([VS Code 확장](VS-Code-Extension-ko)) |
| `bridge` | `"auto"` | — | VS Code 확장이 붙는 로컬 브리지(`127.0.0.1`, 토큰 필요): `auto`(핫리로드나 에디터가 켜져 있을 때), `on`, `off` |
| `bridgeEval` | `false` | — | VS Code 가 열린 화면의 스크립트에서 코드를 돌리게 한다("Evaluate in the game screen's script") |
| `linkedPacks` | `""` | — | VS Code 가 연결하도록 허락한 게임 밖 팩 폴더, `\|` 로 구분. 게임이 쓴다. 항목을 지우면 연결이 풀린다. 브리지가 켜져 있을 때만 쓰인다 |

에디터는 패널 상태(`leftCollapsed`, `rightCollapsed`, `toolbarHidden`)도 여기에 저장한다. 직접 정할 필요는 없다.

### [errors]

| 키 | 기본값 | 화면 | 뜻 |
|---|---|---|---|
| `overlay` | `"auto"` | 일반 | [오류 화면](Error-Overlay-ko): `auto`(핫리로드나 에디터가 켜져 있을 때), `on`, `off`(화면 위쪽 한 줄 띠만) |

### [screens]

| 키 | 기본값 | 화면 | 뜻 |
|---|---|---|---|
| `enabled` | `false` | 화면·HUD | 바닐라 화면을 UI 팩 화면으로 바꾼다([바닐라 화면 대체](Replacing-Vanilla-Screens-ko)). 키가 없으면(예전 파일) `packs` 가 비어 있지 않을 때 켜진 것으로 본다 |
| `packs` | `""` | 화면·HUD | 바닐라 화면을 대신할 팩, 쉼표로 구분, 앞의 팩이 우선. 어느 화면인지는 각 팩 `manifest.json` 의 `replaces` 가 정한다. 비우면 모드에 든 `better_uiux:vanilla` |
| `foreignWidgets` | `"overlay"` | 화면·HUD | 대체한 화면에 다른 모드가 붙인 버튼을 둘 `<mod-widgets>` 자리가 없을 때: `overlay`(원래 자리에 그린다), `vanilla`(그런 버튼이 있으면 바닐라 화면을 쓴다), `hide`. 팩의 manifest 가 자기 값을 정할 수 있다 |
| `reducedMotion` | `false` | 화면·HUD | 움직임 줄이기: UI 팩의 `@media (prefers-reduced-motion: reduce)` 규칙을 적용한다(마인크래프트에는 이 옵션이 없다). 열린 화면은 다음 스타일 계산부터 따른다 |

### [shaders]

| 키 | 기본값 | 탭 | 하는 일 |
|---|---|---|---|
| `enabled` | `true` | 화면·HUD | UI 팩의 GLSL 셰이더를 그린다(`shader-glsl` 애드온 필요). 끄면 셰이더 층은 비고 `image-shader` 이미지는 그대로 그린다([셰이더](Shaders-ko)) |
| `serverShaders` | `true` | 화면·HUD | 서버가 보낸 팩의 셰이더를 그린다. 끄면 내 팩의 셰이더만 |

### [hud]

| 키 | 기본값 | 화면 | 뜻 |
|---|---|---|---|
| `ids` | `""` | 화면·HUD | [HUD](HUD-ko) 에 항상 그릴 문서 id, 쉼표로 구분(예: `"hud_demo"`). 불러온 팩 manifest 의 `hud` 항목이 여기에 더해진다 |

### [scripting]

| 키 | 기본값 | 화면 | 뜻 |
|---|---|---|---|
| `enabled` | `false` | 스크립트 | UI 문서의 `<script>` 를 돌린다([스크립트](Scripting-ko)). 따로 받는 스크립트 모듈(better-uiux-script)이 필요하다. 믿을 수 있는 UI 에만 켠다. 대체한 바닐라 화면은 이 설정과 상관없이 스크립트를 돌린다 |
| `commands` | `""` | 스크립트 | 스크립트가 실행할 수 있는 마인크래프트 명령어의 첫 단어, 쉼표로 구분. 비우면 모든 명령을 거부한다 |
| `modules` | `"*"` | 스크립트 | 스크립트가 `require` 할 수 있는 내장 모듈, 쉼표로 구분: `*` 는 전부, `uiux:*` 는 그 이름공간 전부, 앞에 `-` 를 붙이면 막는다(`"*, -uiux:chat"`). 서버가 연 화면은 이 설정과 상관없이 읽기 전용 모듈만 쓴다([스크립트 모듈](Script-Modules-ko#권한)) |
| `defaultHoldMillis` | `250` | — | 취소할 수 있는 이벤트의 기본 동작이 스크립트의 답을 기다리는 시간(ms). 0~5000 |
| `initWaitMillis` | `300` | — | 화면을 처음 그리기 전에 스크립트의 `onInit` 을 기다리는 시간(ms). 스크립트가 만든 요소가 조금 늦게 튀어나오지 않게 한다. 기다리는 동안 이전 화면이 보인다. 0~2000, 0 이면 바로 그린다 |
| `maxWorkers` | `4` | — | 문서 하나가 동시에 띄울 수 있는 Worker 수. `0` 이면 Worker 금지. 0~64 |
| `maxCallMillis` | `1500` | — | [`<mc-viewer>`](MC-Viewer-ko) 가 있는 문서에서 스크립트 호출 한 번의 시간 한도(ms). 100~30000 |
| `maxStatements` | `5000000` | — | `<mc-viewer>` 가 있는 문서에서 호출 한 번의 문장 수 한도. 10000~100000000 |
| `maxHostCalls` | `200000` | — | `<mc-viewer>` 가 있는 문서에서 호출 한 번이 뷰어의 `mcv` API 를 부를 수 있는 횟수. 100~5000000 |

범위를 벗어난 숫자는 가까운 한계로 맞추고, 숫자가 아닌 값은 기본값을 쓴다.

### [scripting.storage]

스크립트 `storage` 와 `globalStorage` 의 한도([스크립트](Scripting-ko)).

| 키 | 기본값 | 화면 | 뜻 |
|---|---|---|---|
| `maxBytes` | `5242880` | — | 팩 하나의 `storage` 파일 크기 상한(바이트). 4096~268435456 |
| `globalMaxBytes` | `5242880` | — | `globalStorage` 파일 크기 상한(바이트). 4096~268435456 |
| `maxEntries` | `10000` | — | 저장소 하나의 항목 수 상한. 1~1000000 |
| `debounceMillis` | `1000` | — | 마지막 변경 뒤 이만큼(ms) 조용하면 저장한다. 100~60000 |
| `maxWaitMillis` | `5000` | — | 값이 계속 바뀌어도 첫 변경 뒤 늦어도 이만큼(ms) 지나면 저장한다. `debounceMillis`~600000 |

### [media]

| 키 | 기본값 | 화면 | 뜻 |
|---|---|---|---|
| `remote` | `"pinned"` | 미디어 | https 이미지·영상: `pinned`(`#sha256=` 핀이 있는 주소만), `on`(핀 없는 주소도), `off`([이미지·영상·소리](Images-Video-Audio-ko)) |
| `ffmpeg` | `"auto"` | 미디어 | 여러 영상·소리 형식(webm, mkv, ogg, opus, flac …)용 FFmpeg. `auto` 면 처음 실행 때 Maven Central 에서 받아(약 20~30MB) `config/better-uiux/natives` 에 둔다(고정 버전, sha256 확인). `off` 면 순수 Java 해독기만 쓴다. 다시 시작해야 적용된다([설치](Installation-ko#영상소리용-ffmpeg)) |
| `maxVideos` | `0` | — | 모든 화면·HUD 를 합쳐 동시에 해독하는 `<video>` 수. `0` 이면 CPU 코어 수의 절반(3~8), 그 밖에는 1~16. 나머지는 멈춘 그림을 보여 준다. 설정 저장·`/uiux packs reload` 때 적용([이미지·영상·소리](Images-Video-Audio-ko#재생)) |

### [server]

이 설정들이 어떻게 맞물리는지는 [서버 UI 동기화](Server-Sync-ko)를 본다.

서버에 접속할 때(클라이언트):

| 키 | 기본값 | 화면 | 뜻 |
|---|---|---|---|
| `allowScripts` | `"ask"` | 서버 | 서버가 보낸 화면의 스크립트: `"ask"`(서버마다 묻는다), `true`(항상 허용), `false`(항상 거절). `/uiux consent` 는 기억한 답을 보여 주거나 지운다 |
| `allowOverride` | `false` | 서버 | 서버가 server-first 를 요청할 때 서버의 UI 파일이 같은 id 의 로컬 파일을 이기게 한다 |

이 컴퓨터가 서버일 때(싱글플레이, LAN, 전용 서버):

| 키 | 기본값 | 화면 | 뜻 |
|---|---|---|---|
| `scripts` | `"off"` | 서버 | 접속한 플레이어에게 스크립트 동의를 받는다: `"off"`, `"optional"`(거절해도 접속한다), `"required"`(거절하면 접속을 끊는다) |
| `scriptsMessage` | `""` | 서버 | 동의 창에 보일 안내(일반 글자, 256자까지) |
| `requireMod` | `false` | 서버 | Better UI/UX 가 없는 플레이어는 접속할 수 없다 |
| `requireModMessage` | `""` | 서버 | 그 플레이어의 접속 끊김 화면에 보일 문구 |
| `sharePacks` | `true` | 서버 | `uiuxpacks/` 와 모드 팩을 접속한 플레이어에게 보낸다. `server-ui/` 의 팩은 언제나 보낸다 |
| `policy` | `"server-first"` | 서버 | 같은 id 의 파일이 양쪽에 있을 때 서버가 클라이언트에 요청하는 우선순위: `"server-first"` 나 `"local-first"`. 서버 파일이 이기려면 클라이언트의 `allowOverride` 도 켜져 있어야 한다 |

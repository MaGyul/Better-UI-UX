[English](Troubleshooting) · **한국어**

# 문제 해결

증상을 찾고 원인을 순서대로 확인하세요. 고장과 상관없는 질문은 [자주 묻는 질문](FAQ-ko)를, 아직 안 되는 기능은 [알려진 한계](Known-Limitations-ko)을 보세요.

## 먼저 볼 곳

| 도구 | 알려 주는 것 |
|---|---|
| 게임 로그(게임 폴더의 `logs/latest.log`) | Better UI/UX의 모든 줄은 `[better-uiux]`로 시작합니다: 건너뛴 팩, 매니페스트 경고, 실패한 화면 대체, 스크립트와 미디어 문제 |
| `/uiux packs` / `/uiux packs reload` | 불러온 팩. `reload`는 팩을 다시 찾고 문제마다 채팅에 `! …`로 보여 줍니다 |
| `/uiux errors` | 최근 UI 오류(HUD 문제, 열리지 않은 화면)를 [오류 화면](Error-Overlay-ko#hud-오류)에 보여 줍니다 |
| `/uiux screens` | 열린 화면의 id와 클래스, 대체되었는지와 무엇으로 대체되었는지, 마지막으로 열린 화면의 결과 |
| [오류 화면](Error-Overlay-ko) | 열린 화면에서 난 오류의 파일, 줄, 열, 코드 조각. 개발 모드에서만 |
| JVM 인수 `-Dbetteruiux.debug=true` | UI 화면과 편집기가 받는 마우스, 키, 글자 이벤트를 로그에 남깁니다. 입력이 이상하게 동작할 때 쓰세요 |

## 팩이 목록에 없음

`/uiux packs`에 팩이 안 보이거나, `/uiux open packs:<name>`이 팩을 찾지 못합니다.

| 원인 | 해결 |
|---|---|
| 게임이 돌고 있을 때 폴더나 zip을 넣음 | 팩은 시작할 때 찾습니다. `/uiux packs reload`를 실행하세요 |
| 위치가 틀림 | 팩은 `mods/` 옆의 `<game folder>/uiuxpacks/`에 둡니다. `config/better-uiux/`가 아닙니다([팩을 두는 곳](UI-Packs-ko#팩을-두는-곳)) |
| 폴더 맨 위에 `manifest.json`이 없음(로그: `no manifest.json; not loaded as a pack`) | 하나 만드세요. zip에서는 최상위 폴더 하나 안에 있어도 됩니다 |
| `format`이 없거나 `1`이 아님(로그: `Unsupported format`), 또는 올바른 JSON이 아님 | `"format": 1`이 꼭 있어야 합니다([manifest.json](UI-Packs-ko#manifestjson)) |
| 이름이 잘못됨(로그: `pack names may only contain letters, digits, _, - and .`) | 폴더나 zip 이름을 바꾸세요: 글자, 숫자, `_`, `-`, `.`만, 공백 없이 |
| 같은 이름의 폴더와 zip이 함께 있음 | 폴더가 올바른 팩이면 폴더를 쓰고 zip은 건너뜁니다. 폴더에 올바른 manifest.json이 없으면 zip을 씁니다(서버의 server-ui/에서는 이때 폴더의 파일이 빠집니다) |
| id가 `packs`나 `server`인 모드의 모드 팩(로그: `this id cannot be a pack namespace`) | 이 네임스페이스는 예약되어 있습니다. 다른 모드 id를 쓰세요 |

팩은 불러와지는데 매니페스트 키 일부가 무시된다면: 타입이 틀린 값은 기본값으로 대신하고, 로그와 `/uiux packs reload`에 경고를 남깁니다.

## 화면이 열리지 않음

| 증상 | 원인과 해결 |
|---|---|
| `/uiux open`이 오류 화면이나 채팅 메시지를 보여 줌 | id가 가리키는 것이 없습니다. 팩 화면은 `<ns>:<pack>[/<path>]`(`packs:shop/pages/buy`), 단독 화면은 `config/better-uiux/ui/` 안의 파일 이름에서 `.uiml`을 뺀 것이며 하위 폴더는 안 됩니다([화면 열기](UI-Packs-ko#화면-열기)). 개발 모드가 아니면 이유가 오류 화면 대신 채팅에 나옵니다([열리지 않는 화면](Error-Overlay-ko#열리지-않는-화면)) |
| 화면은 열리는데 오류 패널이 덮음 | XML 문법 오류입니다. 패널이 가리키는 줄을 고치고 저장하세요 |
| `/uiux open server:…`가 안 됨 | 서버가 보낸 팩은 서버만 열 수 있습니다(`/serverui open`)([서버 동기화](Server-Sync-ko#ui-팩)) |
| `/serverui open`이 플레이어에게 서버 UI 지원이 없다고 함 | 플레이어에게 모드가 없거나, 프로토콜 버전이 다르거나, 위반이 너무 많아 그 플레이어의 서버 기능이 꺼졌습니다([보안 규칙](Server-Sync-ko#보안-규칙)) |
| `/serverui display`로 놓은 표시물이 보이지 않음 | 표시물은 한쪽에서만 보입니다. 회전이 0이면 남쪽(+z)에서 보입니다. 반 블록보다 가깝거나, `view_range` 밖이거나, 가까운 순서로 `maxVisible`개 안에 들지 못하거나, [`[displays]`](Configuration-ko#displays)에서 꺼도 보이지 않습니다. `data` 태그를 쓸 수 없으면 서버 로그에 이유가 나옵니다([월드에 놓는 표시물](Server-Sync-ko#월드에-놓는-표시물)) |

## 대체한 바닐라 화면이 그대로임

화면을 연 채로 `/uiux screens`를 확인한 다음:

| 원인 | 해결 |
|---|---|
| `[screens] enabled`가 `false`(기본값) | 켜세요([켜기](Replacing-Vanilla-Screens-ko#켜기)) |
| 팩이 `[screens] packs`에 없거나, 앞의 팩이 같은 id를 대체함 | 목록에 넣으세요. 앞에 있는 팩이 이깁니다 |
| `replaces`의 id가 맞지 않음. 바닐라 화면을 확장한 모드 화면은 바닐라 id를 받지 않습니다 | `/uiux screens`가 보여 주는 id를 쓰세요. 예: `class:com.example.FancyTitleScreen`([화면 id](Replacing-Vanilla-Screens-ko#화면-id)) |
| 팩 화면을 불러오지 못함 | 여기서는 오류 화면이 뜨지 않습니다. 로그에 위치와 함께 `screen replace failed: <screen id> -> <UI id>`가 남으며, `/uiux packs reload` 전까지 한 번만 남습니다 |
| 화면에 `<script>`가 있는데 스크립트 런타임이 없음 | `better-uiux-script-graal-<version>.jar`를 설치하세요([설치](Installation-ko#내려받기)) |
| `foreignWidgets = "vanilla"`이고 다른 모드가 버튼을 추가함 | 화면에 `<mod-widgets>`를 넣거나 `overlay`를 쓰세요([다른 모드가 추가한 버튼](Replacing-Vanilla-Screens-ko#다른-모드에서-추가하는-버튼)) |
| 서버에서 온 팩 | 서버 팩은 화면을 절대 대체할 수 없습니다 |
| 크리에이티브 인벤토리, 또는 크리에이티브 모드의 플레이어 인벤토리 | 대체하지 않습니다(`/uiux screens`에 "kept (creative)") |
| `/uiux screens`가 "kept (screen has own input: …)"를 보여 줌 | 입력이나 슬롯을 스스로 처리하는 화면입니다(마법 부여대, 석재 절단기, 베틀, 주민 거래, 제작기, 모루, 대부분의 모드 기계). 바닐라로 남습니다([화면 id](Replacing-Vanilla-Screens-ko#화면-id)) |
| `/uiux screens`가 "kept (menu screen without slots)"를 보여 줌 | 독서대처럼 슬롯이 없는 메뉴 화면은 대체하지 않습니다 |
| 말이나 앵무조개 인벤토리 | id가 `container/` id가 아니라 `class:net.minecraft.client.gui.screens.inventory.HorseInventoryScreen`(또는 `NautilusInventoryScreen`)입니다 |
| 내장 인벤토리, 상자, 화로가 바닐라와 똑같아 보임 | 일부러 그렇게 만들었습니다. 이 문서들은 바닐라와 1:1입니다(`vanilla-slots`). 복사해서 고치세요([내장 바닐라 팩](Replacing-Vanilla-Screens-ko#내장-바닐라-팩)) |

## 컨테이너 슬롯이 움직이지 않음

대체한 컨테이너 화면에서 개발용 오류 배지나 로그의 경고를 확인하세요.

| 원인 | 해결 |
|---|---|
| 문서에 `<screen vanilla-slots="true">`가 있음 | 이때는 바닐라가 모든 슬롯을 제자리에 두고, `<item-slot>`/`<item-grid>`는 틀만 그립니다. 슬롯을 직접 배치하려면 `vanilla-slots`를 빼세요 |
| 그 슬롯이 이 메뉴에 없다거나 다른 요소가 이미 배치했다는 경고 | 메뉴의 번호를 쓰세요([슬롯 번호](Built-in-Tags-ko#슬롯-번호)). 슬롯 하나는 보이는 칸 하나에만 둘 수 있습니다 |
| 칸이 가려졌다는 경고 | 슬롯 위의 장식에 `pointer-events: none`을 주세요([인벤토리 슬롯](Built-in-Tags-ko#대체한-컨테이너-화면에서)) |
| 칸이 숨겨졌거나 스크롤로 화면 밖에 있음 | 그 슬롯은 일부러 화면 밖으로 옮깁니다 |
| 로그에 `cannot move container slots`가 있음 | 슬롯은 final 필드에 값을 써서 옮깁니다. 이를 금지하는 Java 런타임(예: `--illegal-final-field-mutation=deny`를 쓴 새 Java)에서는 막히고, 슬롯은 바닐라가 둔 자리에 남습니다. 그 옵션을 빼세요 |

## 고친 내용이 다시 불러와지지 않음

| 원인 | 해결 |
|---|---|
| `[hotReload] enabled = false` | 켜세요(기본값은 켜짐)([설정](Configuration-ko#hotreload)) |
| 팩이 zip이거나 모드 jar 안에 있음 | 폴더 팩(과 개발 환경에서 리소스가 폴더인 모드 팩)만 지켜봅니다. zip을 폴더로 푸세요([편집과 핫 리로드](UI-Packs-ko#편집과-핫-리로드)) |
| `manifest.json`을 고쳤거나 팩을 추가함 | `/uiux packs reload`를 실행하세요 |
| `config.toml`의 `[hud] ids`를 손으로 고침 | `/uiux packs reload`를 실행하거나 설정 화면에서 저장하세요([HUD](HUD-ko#hud-켜기)) |
| 저장했는데 HUD가 그대로임 | 새 버전을 파싱하지 못했습니다. 이전 버전이 남고, 로그에 그 HUD 이름이 나옵니다([HUD → 핫 리로드와 오류](HUD-ko#핫-리로드와-오류)) |
| 화면이 게임 내 편집기에 열려 있음 | 편집하는 동안에는 그 문서의 핫 리로드를 미룹니다([게임 내 편집기](In-Game-Editor-ko#새-화면과-저장)) |
| 서버 `server-ui/`의 파일 | 서버는 시작할 때만 읽습니다. 다시 시작하거나 편집기에서 게시하세요([서버 동기화 → 알려진 제한](Server-Sync-ko#알려진-한계)) |

## 오류 화면

| 증상 | 설명 |
|---|---|
| 패널이 화면을 덮고 입력을 모두 막음 | 오류(XML, 스크립트 예외, 레이아웃이나 그리기 예외)입니다. 고치고 저장하면 저절로 닫힙니다. 그동안 **Esc**나 **X**로 닫을 수 있고, F8은 그대로 됩니다([동작 방식](Error-Overlay-ko#동작-방식)) |
| 오른쪽 아래의 `n error(s) · n warning(s)` 배지 | 경고(CSS, include, 이미지, `console.warn`/`console.error`)입니다. 화면은 그대로 쓸 수 있고, 배지를 누르면 목록이 나옵니다 |
| 오른쪽 위의 `HUD: n error(s) — /uiux errors` | HUD 문서에 문제가 있습니다. `/uiux errors`를 실행하세요([HUD 오류](Error-Overlay-ko#hud-오류)) |
| 닫은 오류가 다시 안 나옴 | 닫은 오류는 핫 리로드나 새 오류가 있기 전까지 다시 보여 주지 않습니다 |
| 오류가 편집기 상태 표시줄로 감 | 게임 내 편집기가 켜져 있습니다 |
| 패널 없이 위쪽에 한 줄 띠만 나옴 | `[errors] overlay = "off"`이거나, `auto`인데 핫 리로드와 편집기가 둘 다 꺼져 있습니다([켜고 끄기](Error-Overlay-ko#켜고-끄기)) |
| 내 모드팩 플레이어에게 패널이 보임 | 배포할 때 `[hotReload] enabled`를 끄세요(`auto`면 패널도 함께 꺼집니다) |
| `file:line`을 누르면 엉뚱한 프로그램이 열림 | `[editor] externalEditor`를 정하거나 VS Code를 연결하세요([외부 편집기](In-Game-Editor-ko#외부-편집기)) |

## F8이 아무것도 안 함

- **채팅에 `편집기가 꺼져 있습니다`가 나옴**: `[editor] enabled = true`로 정하세요([편집기 열기](In-Game-Editor-ko#편집기-열기)). 다음에 화면이 열릴 때 적용됩니다.
- **채팅에 `이 화면은 편집기에서 편집할 수 없습니다`가 나옴**: 서버가 연 화면, 설정 화면, 스크립트 동의 창은 편집기가 켜져 있어도 고칠 수 없습니다.
- **채팅에 `컨테이너 화면(인벤토리, 상자, 화로)은 그 자리에서 편집할 수 없습니다`가 나옴**: 대체한 컨테이너 화면에서는 게임 내 편집기를 쓸 수 없습니다. 메시지가 알려 주는 `/uiux edit <id>` 명령을 실행해 그 문서를 편집기로 여세요.
- **아무 메시지도 없음**: F8은 Better UI/UX 화면에서만 됩니다. 월드, 대체하지 않은 바닐라 화면, HUD에서는 아무 일도 하지 않습니다. `/uiux edit <id>`로 화면을 편집기에서 바로 여세요.
- **JVM 인수가 꺼진 상태로 고정함**: `-Dbetteruiux.editor.enabled=false`가 파일 설정을 이깁니다.

## 스크립트가 돌지 않음

| 어디서 | 확인할 것 |
|---|---|
| 모든 화면 | `mods/`에 `better-uiux-script-graal-<version>.jar`가 있나요? 없으면 `<script>`가 경고(`스크립트 런타임(…)이 설치되어 있지 않습니다`)와 함께 무시됩니다 |
| 직접 여는 화면, HUD | `[scripting] enabled = true`(기본값은 꺼짐). `스크립트가 꺼져 있습니다` 경고도 같은 뜻입니다 |
| 대체한 바닐라 화면 | `enabled`와 상관없이 스크립트를 돌리지만, 런타임은 설치되어 있어야 합니다 |
| 서버가 연 화면 | 접속할 때 그 서버의 스크립트를 허용했어야 하며, `[scripting] enabled`는 상관없습니다. 경고가 이유를 알려 줍니다: `서버가 스크립트 실행을 요청하지 않아`(서버가 스크립트를 껐음), `이 서버에서 스크립트를 허용하지 않아`(`/uiux consent reset`을 실행하고 다시 접속하면 다시 묻습니다. `/uiux consent`는 기억한 답을 보여 줍니다), `서버 화면의 스크립트가 꺼져 있습니다`(`[server] allowScripts = false`. `"ask"`로 바꾸세요)([스크립트 동의](Server-Sync-ko#스크립트-동의)) |
| 화면을 열자마자 누른 버튼 | `스크립트가 아직 시작하는 중입니다…`: 게임을 시작하고 엔진이 준비되기까지 1~2초 걸립니다. 다시 눌러 보세요 |
| `script:fn`이 아무것도 안 함 | `fn`은 전역 함수여야 합니다. `require()`로 불러온 파일 안의 함수는 전역이 아닙니다([모듈과 워커](Scripting-ko#모듈과-워커)) |

서버 화면에서 나오는 경고 둘:

- **`스크립트 런타임(script-graal)이 설치되어 있지 않습니다`**: 서버 화면의 스크립트에도 스크립트 런타임 애드온이 필요합니다. 없으면 클라이언트가 묻지 않고 서버의 동의 요청을 거절하므로 `/uiux consent reset`으로는 안 됩니다. 런타임을 설치하고 다시 접속하세요.
- **`서버의 스크립트 동의 요청을 읽지 못해`**: 서버가 더 새 버전의 Better UI/UX를 쓰는 것 같습니다. 클라이언트가 요청을 거절했으므로 이번 접속 동안 이 서버의 화면 스크립트는 꺼집니다. 모드를 서버와 같은 버전으로 올리세요.

## 스크립트 오류

| 오류 | 원인 |
|---|---|
| `SecurityError`(`DOMException`) | [보호 규칙](Scripting-ko#제한-사항-및-보안)입니다: `src`(나 `<link href>`, `<import src>`)를 게임 텍스처나 스프라이트가 아닌 것으로 바꿈(`<video>`/`<audio>`의 `src`와 `poster`는 문서가 속한 팩의 경로와 `file:` 이름도 받지만 `https://`는 절대 안 되고, 서버가 연 화면에서는 `file:`도 안 됨), `onClick`/`onChange`/`onSubmit`에 `script:`가 아닌 것을 넣음, `<script>`, `<include>`, `<link>`, `<for>` 등을 만듦, `template`을 바꿈. 이런 값은 문서 자체에 쓰세요 |
| `require('uiux:…')`에서 난 `SecurityError` | 모듈이 `[scripting] modules`로 막혔거나, 서버가 연 화면에서 WRITE 모듈을 불렀습니다([권한](Script-Modules-ko#권한)) |
| `허용되지 않은 명령어: …` | 명령의 첫 단어가 `[scripting] commands`(기본값은 비어 있음)에 없습니다. 서버 화면의 스크립트는 명령을 절대 실행할 수 없습니다 |
| `QuotaExceededError`, 또는 스크립트가 다시 시작됨 | 호출당 한도(시간, 문장 수, 문서 변경 수 등)를 넘었습니다([제한과 보안](Scripting-ko#제한-사항-및-보안)) |
| `EvalError` | `eval`과 `new Function`은 쓸 수 없습니다 |
| `play()`에서 난 `NotSupportedError` | 미디어 파일을 열 수 없습니다. FFmpeg가 필요한 형식인 경우가 많습니다(아래 참고) |

## 영상이 검거나 소리가 없음

| 증상 | 원인과 해결 |
|---|---|
| `<video>`가 소리 없이 재생됨 | `<video>`는 기본적으로 음소거입니다. `muted="false"`를 쓰세요([재생](Images-Video-Audio-ko#재생)) |
| `<audio>`가 재생되지 않음 | `<audio>`에는 `autoplay`(나 `play()`를 부르는 스크립트)가 필요합니다 |
| 너무 작게 들림 | 크기는 `volume` × 요소의 `category`(기본값 `ui`)에 해당하는 게임 음량 슬라이더입니다 |
| webm/mkv/avi/`.aac`가 검거나 포스터만 나옴 | FFmpeg가 필요합니다. 처음 실행할 때는 아직 받는 중이며, 준비되면 파일이 열립니다([내려받기와 업데이트](Images-Video-Audio-ko#다운로드와-업데이트)) |
| FFmpeg가 끝내 안 옴 | 오프라인(최대 30분 간격으로 다시 시도), `[media] ffmpeg = "off"`, 지원하지 않는 플랫폼(Windows x86-64, Linux x86-64/arm64, macOS x86-64/arm64만) 중 하나입니다. 로그에 `- using the pure-Java decoders`로 끝나는 줄이 있습니다. FFmpeg 없이 재생하려면 mp4(H.264 + AAC)나 ogg로 바꾸세요([형식](Images-Video-Audio-ko#형식)) |
| `https://` 파일이 불러와지지 않음 | `#sha256=` 고정값이 없으면 기본값 `[media] remote = "pinned"`가 거부합니다. IP 주소, `localhost`, 443이 아닌 포트, 사설 주소는 언제나 거부합니다([https에서 불러오기](Images-Video-Audio-ko#https에서-불러오기)) |
| 많이 재생하면 일부가 검게 남음 | 한 번에 영상은 3개까지 디코딩하고 소리는 4개까지 재생합니다 |
| 이미지가 안 보임 | WebP와 APNG는 지원하지 않으며, 8MB나 4096px를 넘으면 그리지 않습니다(로그에 이유가 나옴)([이미지](Images-Video-Audio-ko#이미지)) |

## HUD가 보이지 않음

- `[hud] ids`를 손으로 고쳤다면 `/uiux packs reload`를 실행하세요.
- F1을 누르면 숨겨지고, 월드를 불러오지 않았으면 아무것도 그리지 않습니다.
- 서버가 보낸 팩은 HUD로 쓰지 않습니다.
- 파싱 오류가 나면 이전 버전이 남습니다. `/uiux errors`를 확인하세요([HUD](HUD-ko#핫-리로드와-오류)).

## VS Code 확장이 연결되지 않음

| 원인 | 해결 |
|---|---|
| 브리지가 꺼져 있음 | `[editor] bridge = "auto"`이면 핫 리로드나 편집기가 켜져 있을 때만 돌고, 이 설정은 시작할 때 읽습니다. `/uiux bridge`는 언제든 브리지를 시작하고 포트와 디스커버리 파일을 보여 줍니다([게임에 연결하기](VS-Code-Extension-ko#게임에-연결하기)) |
| 작업 영역의 팩을 게임이 쓰지 않음 | 확장은 작업 영역의 팩 중 하나를 쓰는 게임에만 알아서 연결합니다. 상태 표시줄을 눌러 게임을 고르거나, **Link this pack folder to the running game**을 실행하고 게임에서 승인하세요([게임 밖 폴더 연결하기](VS-Code-Extension-ko#게임-밖의-폴더-연결하기)) |
| 오류는 나오는데 코드 실행이 안 됨 | `[editor] bridgeEval = true`로 정하세요 |
| 자동 완성이 내 아이템이나 모드 모듈을 모름 | 확장은 팩이 게임 폴더 안에 있을 때만 게임의 타입을 쓰고(`config/better-uiux/types/`를 찾습니다), 아니면 함께 들어 있는 기본 타입을 씁니다. `/uiux types`로 타입 파일을 쓰세요([스크립트 타입의 출처](VS-Code-Extension-ko#스크립트-타입의-출처)) |
| 다른 `<script>`의 함수에 "cannot find name" | `require(...)`가 든 파일은 TypeScript에서 별도 모듈입니다([알려진 제한](VS-Code-Extension-ko#알려진-한계)) |

## 설정값이 무시됨

| 증상 | 원인과 해결 |
|---|---|
| `-Dbetteruiux.…` JVM 인수가 효과가 없음 | 섹션과 키를 확인하세요. 파일에 적힌 그대로나 소문자로 씁니다(`hotReload.enabled`와 `hotreload.enabled` 둘 다 됨)([모드팩용 값 고정](Configuration-ko#모드팩에서-값-고정하기)) |
| 설정 화면에서 항목이 회색으로 비활성화됨 | JVM 인수로 고정되어 있습니다 |
| 켜기/끄기 키가 기본값을 씀 | `true`, `on`, `yes`, `1`과 `false`, `off`, `no`, `0`만 알아듣습니다. 그 밖의 값은 기본값을 쓰고 경고를 남깁니다 |
| 글자 값이 중간에 잘림 | 닫는 따옴표 뒤에 주석이 아닌 글자가 있어서, 값을 ` #` 앞까지만 읽었습니다. 닫는 따옴표 뒤에는 주석만 두세요. 이스케이프도 없습니다 |
| `remote`나 `foreignWidgets`가 기본값을 씀 | 모르는 단어입니다(대소문자와 공백은 상관없음). 로그에 경고가 있습니다. [옵션](Configuration-ko#옵션)과 철자를 맞춰 보세요 |
| `[server]`나 `[scripting.storage]` 키가 효과가 없음 | 생성된 파일에는 이 섹션이 없습니다. 섹션 머리글이 있는지 확인하세요([설정](Configuration-ko#옵션)) |
| 바꾼 것이 아직 적용되지 않음 | 대부분의 설정은 다음에 화면이 열릴 때 적용됩니다. `[media] ffmpeg`, `[editor] types`, `[editor] bridge`는 다시 시작한 뒤, `[server]`는 서버가 다음에 시작할 때 적용됩니다([저장](Configuration-ko#저장하기)) |
| 설정 화면에 `설정 화면을 열지 못했습니다`가 나옴 | `config/better-uiux/config.toml`을 직접 고치세요 |

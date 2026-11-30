[English](Troubleshooting) · **한국어**

# 문제 해결

증상을 찾아 원인을 차례로 확인한다. 고장이 아닌 궁금증은 [자주 묻는 질문](FAQ-ko), 아직 안 되는 것은 [알려진 한계](Known-Limitations-ko)를 본다.

## 먼저 볼 곳

| 도구 | 알려 주는 것 |
|---|---|
| 게임 로그, 게임 폴더의 `logs/latest.log` | Better UI/UX 의 줄은 모두 `[better-uiux]` 로 시작한다. 건너뛴 팩, manifest 경고, 화면 대체 실패, 스크립트·미디어 문제 |
| `/uiux packs` / `/uiux packs reload` | 불러온 팩. `reload` 는 팩을 다시 찾고 문제마다 채팅에 `! …` 로 보여 준다 |
| `/uiux errors` | 최근 UI 오류(HUD 문제, 열지 못한 화면)를 [오류 화면](Error-Overlay-ko#hud-오류)으로 |
| `/uiux screens` | 열린 화면의 id 와 클래스, 대체됐는지와 무엇으로 됐는지, 마지막으로 열린 화면의 결과 |
| [오류 화면](Error-Overlay-ko) | 열린 화면 오류의 파일·줄·열과 코드 프레임. 개발 모드에서만 |
| JVM 인자 `-Dbetteruiux.debug=true` | UI 화면과 에디터가 받는 마우스·키·글자 입력을 로그에 남긴다. 입력이 이상할 때 쓴다 |

## 팩이 목록에 없다

`/uiux packs` 에 팩이 없거나 `/uiux open packs:<이름>` 이 팩을 찾지 못한다.

| 원인 | 해결 |
|---|---|
| 게임이 도는 중에 폴더나 zip 을 넣었다 | 팩은 시작할 때 찾는다. `/uiux packs reload` 를 한다 |
| 둔 곳이 틀렸다 | 팩은 `mods/` 옆의 `<게임 폴더>/uiuxpacks/` 에 둔다. `config/better-uiux/` 가 아니다([팩을 두는 곳](UI-Packs-ko#팩을-두는-곳)) |
| 폴더 최상위에 `manifest.json` 이 없다(로그: `manifest.json 이 없어 팩으로 불러오지 않습니다`) | 넣는다. zip 은 최상위 폴더 하나 안에 있어도 된다 |
| `format` 이 없거나 `1` 이 아니다(로그: `지원하지 않는 format`), 또는 JSON 이 깨졌다 | `"format": 1` 은 필수다([manifest.json](UI-Packs-ko#manifestjson)) |
| 이름이 틀렸다(로그: `팩 이름에는 영문/숫자/_/-/. 만 쓸 수 있습니다`) | 폴더나 zip 이름을 영문, 숫자, `_`, `-`, `.` 로만 바꾼다. 공백도 안 된다 |
| 이름이 같은 폴더와 zip 이 있다 | 폴더가 올바른 팩이면 폴더가 이기고 zip 은 건너뛴다. 폴더에 올바른 manifest.json 이 없으면 zip 을 쓴다(서버의 server-ui/ 에서는 그 폴더의 파일을 뺀다) |
| 모드 id 가 `packs` 나 `server` 인 모드의 팩(로그: `이 id 는 팩 네임스페이스로 쓸 수 없습니다`) | 예약된 네임스페이스다. 다른 모드 id 를 쓴다 |

팩은 불러왔는데 manifest 키 일부가 무시된다면, 형식이 틀린 값이 기본값으로 바뀐 것이다. 로그와 `/uiux packs reload` 에 경고가 남는다.

## 화면이 안 열린다

| 증상 | 원인과 해결 |
|---|---|
| `/uiux open` 이 오류 화면이나 채팅 메시지를 낸다 | id 가 가리키는 것이 없다. 팩 화면은 `<ns>:<팩>[/<경로>]`(`packs:shop/pages/buy`), 낱개 화면은 `config/better-uiux/ui/` 의 파일 이름에서 `.uiml` 을 뺀 것이고 하위 폴더는 안 된다([화면 열기](UI-Packs-ko#화면-열기)). 개발 모드가 아니면 까닭은 오류 화면 대신 채팅에 나온다([화면 열기 실패](Error-Overlay-ko#화면-열기-실패)) |
| 화면은 열리는데 오류 패널이 덮는다 | XML 문법 오류다. 패널이 가리키는 줄을 고치고 저장한다 |
| `/uiux open server:…` 가 안 된다 | 서버가 보낸 팩은 서버만 열 수 있다(`/serverui open`)([서버 UI 동기화](Server-Sync-ko#ui-팩)) |
| `/serverui open` 이 그 플레이어는 서버 UI 를 지원하지 않는다고 한다 | 플레이어에게 모드가 없거나, 프로토콜 버전이 다르거나, 위반이 쌓여 그 플레이어의 서버 기능이 꺼졌다([보안 규칙](Server-Sync-ko#보안-규칙)) |

## 바닐라 화면이 대체되지 않는다

화면을 연 채로 `/uiux screens` 를 보고 나서 확인한다.

| 원인 | 해결 |
|---|---|
| `[screens] enabled` 가 `false`(기본값)다 | 켠다([켜기](Replacing-Vanilla-Screens-ko#켜기)) |
| 팩이 `[screens] packs` 에 없거나, 앞의 팩이 같은 id 를 대체한다 | 적는다. 앞에 적은 팩이 이긴다 |
| `replaces` 의 id 가 맞지 않는다. 바닐라 화면을 상속한 모드 화면은 바닐라 id 를 받지 않는다 | `/uiux screens` 가 보여 주는 id 를 쓴다. 예: `class:com.example.FancyTitleScreen`([화면 id](Replacing-Vanilla-Screens-ko#화면-id)) |
| 팩 화면을 불러오지 못한다 | 이때는 오류 화면이 뜨지 않는다. 로그에 위치와 함께 `screen replace failed: <화면 id> -> <UI id>` 가 남는다. `/uiux packs reload` 전까지 한 번만 남긴다 |
| 화면에 `<script>` 가 있는데 스크립트 런타임이 없다 | `better-uiux-script-graal-<버전>.jar` 를 넣는다([설치](Installation-ko#받기)) |
| `foreignWidgets = "vanilla"` 이고 다른 모드가 버튼을 붙였다 | 화면에 `<mod-widgets>` 를 두거나 `overlay` 를 쓴다([다른 모드가 붙인 버튼](Replacing-Vanilla-Screens-ko#다른-모드가-붙인-버튼)) |
| 서버가 보낸 팩이다 | 서버 팩은 화면을 대체할 수 없다 |
| 크리에이티브 인벤토리이거나, 크리에이티브 모드의 플레이어 인벤토리다 | 대체하지 않는다(`/uiux screens` 가 "kept (creative)" 를 보인다) |
| `/uiux screens` 가 "kept (screen has own input: …)" 를 보인다 | 화면이 입력이나 슬롯을 스스로 처리한다(마법 부여대, 석재 절단기, 베틀, 주민 거래, 제작기, 모루, 대부분의 모드 기계). 바닐라로 남는다([화면 id](Replacing-Vanilla-Screens-ko#화면-id)) |
| `/uiux screens` 가 "kept (menu screen without slots)" 를 보인다 | 독서대처럼 슬롯이 없는 메뉴 화면은 대체하지 않는다 |
| 말이나 노틸러스 인벤토리다 | id 는 `container/` id 가 아니라 `class:net.minecraft.client.gui.screens.inventory.HorseInventoryScreen`(또는 `NautilusInventoryScreen`)이다 |
| 내장 인벤토리·상자·화로가 바닐라와 똑같아 보인다 | 일부러 그렇다. 그 문서는 바닐라와 1대1(`vanilla-slots`)이다. 복사해서 고친다([내장 바닐라 팩](Replacing-Vanilla-Screens-ko#내장-바닐라-팩)) |

## 컨테이너 슬롯이 옮겨지지 않는다

대체된 컨테이너 화면에서 개발 오류 배지나 로그의 경고를 본다.

| 원인 | 해결 |
|---|---|
| 문서에 `<screen vanilla-slots="true">` 가 있다 | 그때는 바닐라가 모든 슬롯을 제자리에 둔다. `<item-slot>`/`<item-grid>` 는 틀만 그린다. 슬롯을 직접 놓으려면 `vanilla-slots` 를 뺀다 |
| 슬롯이 이 메뉴에 없다거나, 다른 요소가 이미 놓았다는 경고가 있다 | 그 메뉴의 번호를 쓴다([칸 번호](Built-in-Tags-ko#칸-번호)). 슬롯 하나는 보이는 칸 하나에만 놓인다 |
| 칸이 가려졌다는 경고가 있다 | 슬롯 위 장식에 `pointer-events: none` 을 준다([인벤토리 칸](Built-in-Tags-ko#대체된-컨테이너-화면에서)) |
| 칸이 숨었거나 스크롤로 보이지 않는다 | 일부러 그 슬롯을 화면 밖으로 보낸 것이다 |
| 로그에 `cannot move container slots` 가 있다 | 슬롯은 final 필드를 써서 옮긴다. 그것을 막는 Java 실행 환경(예: 새 Java 의 `--illegal-final-field-mutation=deny`)에서는 막혀 슬롯이 바닐라 자리에 남는다. 그 옵션을 뺀다 |

## 고쳐도 다시 읽지 않는다

| 원인 | 해결 |
|---|---|
| `[hotReload] enabled = false` | 켠다(기본으로 켜져 있다)([설정](Configuration-ko#hotreload)) |
| zip 팩이거나 모드 jar 안의 팩이다 | 폴더 팩(과 리소스가 폴더인 개발 환경의 모드 팩)만 감시한다. zip 을 폴더로 푼다([편집과 핫리로드](UI-Packs-ko#편집과-핫리로드)) |
| `manifest.json` 을 고쳤거나 팩을 더했다 | `/uiux packs reload` 를 한다 |
| `config.toml` 의 `[hud] ids` 를 손으로 고쳤다 | `/uiux packs reload` 를 하거나 설정 화면에서 저장한다([HUD](HUD-ko#hud-켜기)) |
| 저장했는데 HUD 가 그대로다 | 새 버전을 읽지 못해 이전 것이 남았다. 로그가 그 HUD 를 알려 준다([HUD → 핫리로드와 오류](HUD-ko#핫리로드와-오류)) |
| 인게임 에디터로 열린 화면이다 | 편집하는 동안에는 그 문서의 핫리로드를 미룬다([인게임 에디터](In-Game-Editor-ko#새-화면과-저장)) |
| 서버의 `server-ui/` 파일이다 | 서버는 시작할 때만 읽는다. 다시 켜거나 에디터에서 발행한다([서버 UI 동기화 → 알려진 한계](Server-Sync-ko#알려진-한계)) |

## 오류 화면

| 증상 | 설명 |
|---|---|
| 패널이 화면을 덮고 모든 입력을 막는다 | 오류(XML, 스크립트 예외, 레이아웃·그리기 예외)다. 고치고 저장하면 저절로 닫힌다. 그동안은 **Esc** 나 **X** 로 닫고, F8 도 그대로 된다([동작](Error-Overlay-ko#동작)) |
| 오른쪽 아래의 `n error(s) · n warning(s)` 배지 | 경고(CSS, include, 이미지, `console.warn`/`console.error`)다. 화면은 그대로 쓸 수 있고, 배지를 누르면 목록이 나온다 |
| 오른쪽 위의 `HUD: n error(s) — /uiux errors` | HUD 문서에 문제가 있다. `/uiux errors` 를 한다([HUD 오류](Error-Overlay-ko#hud-오류)) |
| 닫은 오류가 다시 안 나온다 | 닫은 오류는 핫리로드나 새 오류 전까지 다시 보이지 않는다 |
| 오류가 에디터 상태 표시줄로 간다 | 인게임 에디터가 켜져 있다 |
| 패널 없이 위쪽에 한 줄만 나온다 | `[errors] overlay = "off"` 거나, `auto` 인데 핫리로드와 에디터가 모두 꺼져 있다([켜고 끄기](Error-Overlay-ko#켜고-끄기)) |
| 모드팩 플레이어에게 패널이 보인다 | 배포할 때 `[hotReload] enabled` 를 끈다(`auto` 면 패널도 꺼진다) |
| `file:line` 을 누르면 엉뚱한 프로그램이 열린다 | `[editor] externalEditor` 를 정하거나 VS Code 를 연결한다([외부 편집기](In-Game-Editor-ko#외부-편집기)) |

## F8 이 안 된다

- **채팅에 `에디터가 꺼져 있습니다` 가 나온다** — `[editor] enabled = true` 로 둔다([켜기](In-Game-Editor-ko#켜기)). 다음에 화면을 열 때 적용된다.
- **채팅에 `이 화면은 에디터로 편집할 수 없습니다` 가 나온다** — 서버가 연 화면, 설정 화면, 스크립트 동의 창은 에디터를 켜 두어도 고칠 수 없다.
- **채팅에 `컨테이너 화면(인벤토리·상자·화로)은 그 자리에서 편집할 수 없습니다` 가 나온다** — 대체된 컨테이너 화면에는 인게임 에디터가 없다. 메시지가 알려 주는 `/uiux edit <id>` 명령으로 그 문서를 에디터에서 연다.
- **아무 메시지도 없다** — F8 은 Better UI/UX 화면에서만 된다. 월드 안, 대체하지 않은 바닐라 화면, HUD 에서는 아무 일도 없다. `/uiux edit <id>` 로 화면을 에디터와 함께 바로 연다.
- **JVM 인자로 꺼 두었다** — `-Dbetteruiux.editor.enabled=false` 는 파일보다 우선한다.

## 스크립트가 안 돈다

| 어디서 | 확인할 것 |
|---|---|
| 모든 화면 | `mods/` 에 `better-uiux-script-graal-<버전>.jar` 가 있는가? 없으면 `<script>` 는 경고(`스크립트 런타임(…)이 설치되어 있지 않습니다`)만 내고 무시된다 |
| 직접 연 화면, HUD | `[scripting] enabled = true`(기본은 꺼짐). 경고 `스크립트가 꺼져 있습니다` 도 같은 뜻이다 |
| 대체된 바닐라 화면 | `enabled` 와 상관없이 스크립트를 돌리지만 런타임은 있어야 한다 |
| 서버가 연 화면 | 접속할 때 그 서버의 스크립트를 허용했어야 한다. `[scripting] enabled` 는 적용되지 않는다. 경고가 까닭을 알려 준다: `서버가 스크립트 사용을 묻지 않아`(서버가 스크립트를 껐다), `이 서버에서 스크립트를 허용하지 않아`(`/uiux consent reset` 을 실행하고 다시 접속하면 다시 묻는다. `/uiux consent` 는 기억된 답을 보여 준다), `서버 화면의 스크립트가 꺼져 있습니다`(`[server] allowScripts = false`. `"ask"` 로 둔다)([스크립트 동의](Server-Sync-ko#스크립트-동의)) |
| 화면을 열자마자 누른 버튼 | `스크립트를 준비하는 중입니다…` — 엔진이 게임 시작 때 데워지는 데 1~2초 걸린다. 다시 누른다 |
| `script:fn` 이 아무 일도 안 한다 | `fn` 은 전역 함수여야 한다. `require()` 로 읽은 파일의 함수는 전역이 아니다([모듈과 Worker](Scripting-ko#모듈과-worker)) |

서버 화면에서는 경고가 두 가지 더 있다.

- **`스크립트 런타임(script-graal)이 설치되어 있지 않습니다`** — 서버 화면 스크립트에도 스크립트 런타임 애드온이 있어야 한다. 런타임이 없으면 클라이언트가 묻지 않고 서버의 동의 요청을 거절하므로 `/uiux consent reset` 으로는 바뀌지 않는다. 런타임을 설치하고 다시 접속한다.
- **`서버의 스크립트 동의 요청을 읽을 수 없어`** — 서버가 더 새 버전의 Better UI/UX 를 쓰는 것일 수 있다. 클라이언트가 요청을 거절했으므로 이번 접속에서는 이 서버 화면의 스크립트가 꺼져 있다. 서버와 같은 버전으로 모드를 업데이트한다.

## 스크립트 오류

| 오류 | 원인 |
|---|---|
| `SecurityError`(`DOMException`) | [보호 규칙](Scripting-ko#한계와-보안)에 걸렸다. `src`(또는 `<link href>`, `<import src>`)에 게임 텍스처·스프라이트 말고 다른 것을 넣거나(`<video>`/`<audio>` 의 `src`·`poster` 는 문서가 든 팩의 경로와 `file:` 이름도 되지만 `https://` 는 안 되고, 서버가 연 화면에서는 `file:` 도 안 된다), `onClick`/`onChange`/`onSubmit` 에 `script:` 말고 다른 값을 넣거나, `<script>`, `<include>`, `<link>`, `<for>` … 를 만들거나, `template` 을 바꿨다. 이런 값은 문서에 직접 적는다 |
| `require('uiux:…')` 의 `SecurityError` | `[scripting] modules` 가 막은 모듈이거나, 서버가 연 화면에서 WRITE 모듈을 불렀다([권한](Script-Modules-ko#권한)) |
| `허용되지 않은 명령: …` | 명령의 첫 단어가 `[scripting] commands`(기본은 비어 있음)에 없다. 서버 화면의 스크립트는 명령을 아예 못 돌린다 |
| `QuotaExceededError`, 또는 스크립트가 처음부터 다시 돈다 | 한 번 호출의 한도(시간, 문장 수, 문서 변경 수 …)를 넘었다([한계와 보안](Scripting-ko#한계와-보안)) |
| `EvalError` | `eval` 과 `new Function` 은 쓸 수 없다 |
| `play()` 의 `NotSupportedError` | 미디어 파일을 열 수 없다. FFmpeg 가 있어야 하는 형식인 경우가 많다(아래) |

## 영상이 검거나 소리가 안 난다

| 증상 | 원인과 해결 |
|---|---|
| `<video>` 가 소리 없이 재생된다 | `<video>` 는 기본으로 음소거다. `muted="false"` 를 쓴다([재생](Images-Video-Audio-ko#재생)) |
| `<audio>` 가 재생되지 않는다 | `<audio>` 는 `autoplay` (또는 스크립트의 `play()`)가 있어야 한다 |
| 소리가 작다 | 크기는 `volume` × 요소의 `category`(기본 `ui`)에 해당하는 게임 음량 슬라이더다 |
| webm/mkv/avi/`.aac` 가 검거나 포스터만 보인다 | FFmpeg 가 있어야 하는 형식이다. 처음 실행할 때는 아직 받는 중이고, 준비되면 파일을 다시 연다([받기와 업데이트](Images-Video-Audio-ko#받기와-업데이트)) |
| FFmpeg 가 끝내 오지 않는다 | 오프라인(최대 30분마다 다시 시도), `[media] ffmpeg = "off"`, 또는 지원하지 않는 플랫폼(Windows x86-64, Linux x86-64/arm64, macOS x86-64/arm64 만)이다. 로그에 `- using the pure-Java decoders` 로 끝나는 줄이 있다. FFmpeg 없이 틀려면 mp4(H.264 + AAC)나 ogg 로 바꾼다([형식](Images-Video-Audio-ko#형식)) |
| `https://` 파일을 못 읽는다 | 기본값 `[media] remote = "pinned"` 에서는 `#sha256=` 핀이 없으면 거절한다. IP 주소, `localhost`, 443 이 아닌 포트, 사설 주소는 언제나 거절한다([https 로 받기](Images-Video-Audio-ko#https-로-받기)) |
| 여럿을 틀면 일부가 검다 | 동시에 영상 3개 해독, 소리 4개 재생까지다 |
| 이미지가 안 보인다 | WebP 와 APNG 는 지원하지 않는다. 8MB 나 4096px 를 넘으면 그리지 않는다(로그에 까닭이 남는다)([이미지](Images-Video-Audio-ko#이미지)) |

## HUD 가 안 보인다

- `[hud] ids` 를 손으로 고쳤다면 `/uiux packs reload` 를 한다.
- F1 이 숨기고 있거나, 월드가 없으면 그리지 않는다.
- 서버가 보낸 팩은 HUD 로 쓰지 않는다.
- 문법 오류면 이전 버전이 남는다. `/uiux errors` 를 본다([HUD](HUD-ko#핫리로드와-오류)).

## VS Code 확장이 연결되지 않는다

| 원인 | 해결 |
|---|---|
| 브리지가 꺼져 있다 | `[editor] bridge = "auto"` 면 핫리로드나 에디터가 켜져 있을 때만 돌고, 설정은 시작할 때 읽는다. `/uiux bridge` 는 언제든 브리지를 켜고 포트와 발견 파일을 보여 준다([게임과 연결](VS-Code-Extension-ko#게임과-연결)) |
| 작업 폴더의 팩을 게임이 쓰지 않는다 | 확장은 작업 폴더의 팩을 쓰는 게임에만 저절로 붙는다. 상태 표시줄을 눌러 게임을 고르거나, **Link this pack folder to the running game** 을 하고 게임에서 수락한다([게임 밖 폴더 연결](VS-Code-Extension-ko#게임-밖-폴더-연결)) |
| 오류는 보이는데 코드 돌리기가 안 된다 | `[editor] bridgeEval = true` 로 둔다 |
| 자동 완성이 내 아이템이나 모드 모듈을 모른다 | 팩이 게임 폴더 안에 있을 때만(`config/better-uiux/types/` 를 찾는다) 게임의 타입을 쓰고, 아니면 확장에 든 기본 타입을 쓴다. `/uiux types` 로 타입을 쓴다([스크립트 타입의 출처](VS-Code-Extension-ko#스크립트-타입의-출처)) |
| 다른 `<script>` 의 함수에 "cannot find name" | `require(...)` 가 든 파일은 TypeScript 에게 따로 된 모듈이다([알려진 한계](VS-Code-Extension-ko#알려진-한계)) |

## 설정 값이 무시된다

| 증상 | 원인과 해결 |
|---|---|
| `-Dbetteruiux.…` JVM 인자가 듣지 않는다 | 섹션과 키를 확인한다. 파일에 쓰는 대로 써도, 소문자로 써도 된다(`hotReload.enabled`, `hotreload.enabled` 둘 다 된다)([모드팩용 값 고정](Configuration-ko#모드팩용-값-고정)) |
| 설정 화면에서 항목이 회색이다 | JVM 인자로 고정되어 있다 |
| 켬/끔 키가 기본값으로 돌아간다 | `true`, `on`, `yes`, `1` 과 `false`, `off`, `no`, `0` 만 알아듣는다. 그 밖의 값은 기본값을 쓰고 로그에 경고를 남긴다 |
| 글자 값이 잘린다 | 닫는 따옴표 뒤에 주석이 아닌 글이 있어서 ` #` 앞까지만 읽었다. 닫는 따옴표 뒤에는 주석만 둔다. escape 도 없다 |
| `remote` 나 `foreignWidgets` 가 기본값으로 돌아간다 | 모르는 낱말이다(대소문자·공백은 상관없다). 로그에 경고가 있다. [항목](Configuration-ko#항목)에서 철자를 확인한다 |
| `[server]` 나 `[scripting.storage]` 키가 듣지 않는다 | 만들어진 파일에는 그 섹션이 없다. 섹션 머리를 적었는지 확인한다([설정](Configuration-ko#항목)) |
| 바꾼 것이 아직 적용되지 않았다 | 대부분은 다음에 화면을 열 때, `[media] ffmpeg`·`[editor] types`·`[editor] bridge` 는 다시 켠 뒤, `[server]` 는 다음 서버 시작 때 적용된다([저장](Configuration-ko#저장)) |
| 설정 화면이 `설정 화면을 열 수 없습니다` 라고 한다 | `config/better-uiux/config.toml` 을 직접 고친다 |

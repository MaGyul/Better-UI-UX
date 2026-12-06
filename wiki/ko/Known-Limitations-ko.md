[English](Known-Limitations) · **한국어**

# 알려진 한계

Better UI/UX 는 아직 초기 개발 단계(0.1.x)다. 아직 안 되거나 기대와 다르게 동작하는 것을 모으고, 자세한 설명이 있는 페이지로 잇는다.
되어야 하는데 안 되는 것은 [문제 해결](Troubleshooting-ko)을 본다.

## 플랫폼 상태

| 분야 | 상태 |
|---|---|
| 마인크래프트 | 26.3 만([지원 버전](Home-ko#지원-버전)) |
| Fabric | 주로 시험하는 플랫폼이다. 기능은 여기서 먼저 확인하고, 게임 안 자동 테스트도 여기서 돈다 |
| NeoForge | 같은 코드로 빌드·실행되지만 직접 확인한 범위가 좁다. Fabric 과 다르게 동작하는 것이 있으면 알려 주기 바란다 |
| 렌더러 | 마인크래프트 자체의 렌더링 계층으로만 그리므로 OpenGL 과 Vulkan 렌더러에서 똑같이 동작해야 한다. 다만 기능 자체보다 확인한 범위가 좁다 |
| IME 입력(한국어, 일본어, 중국어 …) | 글자 칸은 채팅창과 같은 입력 경로를 쓰지만, 일반 입력보다 확인한 범위가 좁다. `<number>` 칸은 글자 커서가 없어 조합 중인 글자 창을 보이지 않는다. 확정된 글자는 그 칸에 들어간다. |
| 로더 차이 | NeoForge 에는 화면별 tick 이벤트가 없어서 대체된 화면에서 다른 모드의 tick 훅이 전달되지 않고, 다른 모드 위젯의 모드 id 는 Fabric 에서만 알 수 있다([다른 모드가 붙인 버튼](Replacing-Vanilla-Screens-ko#다른-모드가-붙인-버튼)). Fabric 에서 다른 모드의 HUD 레이어는 그 모드가 등록한 뒤에만 숨길 수 있고, `uiux:hud` 의 `layers()` 에는 한 번 숨긴 뒤에야 나온다([바닐라 HUD 숨기기](HUD-ko#바닐라-hud-숨기기)) |
| 배포 | 지금은 GitHub Releases 에만 있고 Modrinth 는 나중이다. VS Code 확장도 아직 Marketplace 에 없다([설치](VS-Code-Extension-ko#설치)) |

## 기능별

### UIML 과 내장 태그

- `<list>` 뒤의 `<for-empty>` 는 동작하지 않고, 스크립트는 `<list>` 요소를 만들 수 없다([내장 태그 → 아직 안 되는 것](Built-in-Tags-ko#아직-안-되는-것)).
- 팩 화면, 서버 화면, 대체된 메뉴 화면의 `<item-slot>`·`<item-grid>` 는 플레이어 자신의 인벤토리만 보인다. 열린 상자는 보이지 않는다. `interactive="true"` 칸만 누를 수 있고(가운데 단추 집기는 없다) 크리에이티브에서는 누를 수 없다([인벤토리 칸 누르기](Built-in-Tags-ko#인벤토리-칸-누르기)).
  HUD 에서는 아이템만 보이고 툴팁이 없다. 아이템은 `opacity` 로 흐려지지만 `<player-model>` 은 `opacity` 를, 둘 다 `filter` 를 따르지 않고, 주울 때 핫바의 "통통" 애니메이션이 없다.
  다른 모드(레시피 뷰어, 정렬 모드)는 이 칸을 모른다([인벤토리 칸](Built-in-Tags-ko#인벤토리-칸)).
- `<player-model>` 은 조상의 이동과 같은 비율 확대만 따른다. 돌리거나 뒤집거나 기울이거나 한쪽만 키우거나, 상자가 화면보다 커지면 그리지 않는다([player-model](Built-in-Tags-ko#player-model)).
- `<item-grid>` 이벤트 처리기의 `offsetX`/`offsetY` 는 CSS 변환을 따르지 않는다. 그래서 변환 아래에서 그것으로 셈한 칸이 틀린다.
- `<hud>` 루트의 `use` 는 `blur` 층을 그리지 않는다([루트 속성](UIML-Reference-ko#루트-속성)).
- XML 도구(XSD, IDE)는 `class:이름`, `style:속성` 을 선언되지 않은 네임스페이스 접두어로 보고 거절한다. 게임은 받고, 작성 검사가 점 표기를 안내한다. `class.이름`·`style.속성` 을 쓴다([속성 바인딩](UIML-Reference-ko#속성-바인딩)).
- UIML 입력 칸에 글을 치는 동안에도 Ctrl+B 가 내레이터를 켜고 끈다. 내레이터 단축키 설정이 켜져 있을 때다(바닐라가 화면보다 먼저 그 키를 본다).
- `tooltip` 의 줄바꿈은 실제 줄바꿈 문자(`&#10;`, 또는 번역 문자열 안의 `\n`)여야 한다. XML 에 글자로 친 `\n` 은 그대로 보인다([공통 속성](UIML-Reference-ko#공통-속성)).

### UICSS

전체 목록은 [UICSS 레퍼런스 → 아직 없는 것](UICSS-Reference-ko#아직-없는-것)에 있다. 줄이면 다음과 같다.

- `blur()` 필터와 `backdrop-filter`(대신 `<screen use="blur">`), 3D 변환, 블렌드 모드, `clip-path: polygon()/path()` 가 없다.
- `@container`, `@layer`, `@scope`, `@font-face`, `@page` 가 없고, 가상 요소는 `::before`/`::after` 만 있다.
- 문서 흐름 레이아웃이 없다. `display: inline/inline-block/contents` 는 바뀌는 것이 없고(경고), flex 와 grid 만 배치한다([위치와 보이기](UICSS-Reference-ko#위치와-보이기)).
- `overflow: scroll|auto` 는 바뀌는 것이 없다(경고). `<scroll>` 을 쓴다. 논리 속성과 `inset` 단축 속성도 없다.
- 받기는 하지만 다른 값처럼 동작하는 것이 있다([글자](UICSS-Reference-ko#글자), [grid](UICSS-Reference-ko#grid)). `min-content`/`max-content` 트랙은 `auto`, `word-break: keep-all` 은 `normal` 처럼 동작하고,
  `text-shadow` 의 흐림은 그리지 않으며, `overflow-wrap` 은 그 자체로는 효과가 없다(긴 낱말은 늘 잘린다).
- 팩 셰이더([셰이더](Shaders-ko))는 AGPL `shader-glsl` 애드온이 있어야 하고, 배경과 이미지만 그리며(요소 뒤나 안쪽 후처리 없음), CSS `filter` 아래에서는 그리지 않고,
  모든 반복에 프레임레이트 기준 상한이 있어 무거운 셰이더는 느린 컴퓨터에서 덜 그려진다.

### 바닐라 화면 대체

- 크리에이티브 인벤토리는 대체하지 않고, 크리에이티브 모드에서는 `minecraft:inventory` 도 쓰이지 않는다([화면 id](Replacing-Vanilla-Screens-ko#화면-id)).
- 바닐라 화면을 상속한 모드 화면은 바닐라 id 를 받지 않는다. `class:` 로 이름을 적는다([화면 id](Replacing-Vanilla-Screens-ko#화면-id)).
- 다른 모드의 위젯은 마우스 입력만 받는다. 포커스를 받은 모드의 글자 칸에는 키보드 입력이 가지 않는다. 그리기만 하는 요소는 모으지 않고, 바닐라 번역 키로
  바닐라 `Button` 을 붙이는 모드는 바닐라 위젯으로 본다([다른 모드가 붙인 버튼](Replacing-Vanilla-Screens-ko#다른-모드가-붙인-버튼)).
- 대체 화면이 원래 화면 위에 그려지므로 다른 모드가 그리는 것 일부가 안 보일 수 있다([켜기](Replacing-Vanilla-Screens-ko#켜기)).
- 서버가 보낸 팩은 화면을 대체할 수 없다.
- NeoForge 에서 다른 모드가 열린 컨테이너 위에 팩 화면을 화면 레이어로 올리면, 부모가 없는 그 화면을 닫을 때(Esc) 아래 컨테이너도 닫힌다. Esc 처럼 서버에서 컨테이너를 닫기 때문이다. Better UI/UX 자신은 레이어를 올리지 않는다.
- 대체된 컨테이너 화면에서 바닐라 슬롯은 크기를 바꾸거나 돌릴 수 없다. CSS scale/rotate 아래에서는 변환된 칸 가운데에 놓는다(어림, 경고). 이동(translate)은 정확하다([item-slot / item-grid](Built-in-Tags-ko#대체된-컨테이너-화면에서)).
- 모든 컨테이너 화면을 꾸미는 모드의 쌍둥이 판정은 어림이다(같은 위젯 클래스, 같은 글, 가장 가까운 자리·크기). `foreignWidgets = "vanilla"` 에서는 그런 모드가 있으면 여전히 컨테이너 화면이 바닐라로 남는다([다른 모드가 붙인 버튼](Replacing-Vanilla-Screens-ko#다른-모드가-붙인-버튼)).
- 레시피 뷰어(JEI, REI, EMI)는 GUI 영역을 보고 창을 놓지만, 바닐라 화면 클래스 하나에 등록한 처리기(클릭 영역, 피할 영역)는 대체된 컨테이너 화면에 맞지 않을 수 있다([컨테이너 화면](Replacing-Vanilla-Screens-ko#컨테이너-화면)).
- 컨테이너 화면에서는 `vanilla-input` 이 `vanilla-slots="true"` 와 함께일 때만 된다(꾸미기 모드). 슬롯 위의 포인터 누름은 문서에 가지 않는다([컨테이너 화면](Replacing-Vanilla-Screens-ko#컨테이너-화면)).
- 말·노틸러스 인벤토리는 `container/` id 가 아니라 `class:` id 를 받는다. 슬롯 없는 메뉴 화면(독서대)은 대체하지 않는다([화면 id](Replacing-Vanilla-Screens-ko#화면-id)).

### HUD

- HUD 는 HUD 마우스 키(기본 왼쪽 Alt)를 누르는 동안만 마우스 입력을 받고, 키보드 입력은 받지 않는다. HUD 의 글자 칸에는 글을 쓸 수 없다([HUD 에서 마우스 쓰기](HUD-ko#hud-에서-마우스-쓰기)).
- `[hud] ids` 목록은 한 번만 읽는다. 파일을 손으로 고쳤으면 `/uiux packs reload` 를 한다([HUD 켜기](HUD-ko#hud-켜기)).
- 모드가 늦게 등록한 데이터 소스는 이미 열린 문서(HUD 포함)에 그 문서를 다시 읽기 전까지 보이지 않는다([데이터 소스](HUD-ko#데이터-소스)).

### 이미지·영상·소리

- 이미지는 png, jpg, bmp, gif 만 된다. WebP 와 APNG 는 안 된다. 8MB, 한 변 4096px, GIF 256프레임이 상한이다([이미지](Images-Video-Audio-ko#이미지)).
- FFmpeg 없이는 webm, mkv, avi, ADTS `.aac` 가 재생되지 않는다. FFmpeg 는 Windows x86-64, Linux x86-64/arm64, macOS x86-64/arm64 에만 있다([해독기](Images-Video-Audio-ko#해독기)).
- 영상은 긴 변 960px 까지로 해독하고, 동시에 해독하는 영상 수에 상한이 있으며(코어 수의 절반 3~8, 또는 `[media] maxVideos`. 나머지는 멈춘 그림), 소리는 4개까지 동시에 낸다([재생](Images-Video-Audio-ko#재생)).
- `width`/`height` 가 없는 `<video poster>` 는 영상 크기를 알기 전까지 0×0 이다. 크기를 준다.
- 스크립트는 `<video>`/`<audio>` 의 `src`, `poster` 에 문서가 든 팩의 경로, `file:` 이름(서버가 연 화면에서는 안 된다), 게임 텍스처·스프라이트만 넣을 수 있다. 네트워크 주소는 `SecurityError` 다. `buffered`, `textTracks`, `load()`, `new Audio()` 는 없다([스크립트 → 영상과 소리](Scripting-ko#영상과-소리)).
- `https://` 다운로드의 크기 상한은 태그가 아니라 파일 확장자를 따른다. `<audio src="https://….webm">` 은 영상 상한을 받는다.

### 스크립트

- JavaScript 런타임은 스크립트의 메모리 사용을 제한할 수 없다. 믿을 수 있는 팩에서만 스크립트를 켠다([한계와 보안](Scripting-ko#한계와-보안)).
- 스크립트는 `src` 에 네트워크 주소를 쓸 수 없고, 파일·팩 주소는 `<image>`·`<video>`·`<audio>` 에만 쓸 수 있으며(서버가 연 화면에서는 `file:` 이 안 된다), `<script>`, `<include>`, `<link>`, 지시자를 만들 수 없으며, `eval`/`new Function` 을 쓸 수 없다([한계와 보안](Scripting-ko#한계와-보안)).
- Worker 에는 `document`, 저장소, 내장 모듈이 없다([모듈과 Worker](Scripting-ko#모듈과-worker)).
- `document.data` 에는 변경 이벤트가 없다. 입력 요소의 `change` 이벤트를 듣는다([document.data](Scripting-ko#documentdata)).
- 멀티플레이의 `worldStorage` 는 입력한 서버 주소를 따른다. 같은 서버라도 다른 주소로 들어가거나 서버가 옮기면 빈 저장소로 시작한다.
  한 서버의 차원·월드는 저장소 하나를 같이 쓴다([저장소](Scripting-ko#저장소)).

### 인게임 에디터

- 코드 편집기에는 `.uijs`/`.uicss` 문법 검사, 자동 완성, 자동 저장이 없다([코드 편집기](In-Game-Editor-ko#코드-편집기)).
- `<include>` 나 `<use>` 로 펼쳐진 요소는 따로 고를 수 없다. 누르면 파일에 있는 가장 가까운 요소가 골라진다([알아둘 것](In-Game-Editor-ko#알아둘-것)).
- zip·jar 팩은 열리지만 저장은 거절된다. 그 안의 파일은 외부 편집기로 열 수 없다([외부 편집기](In-Game-Editor-ko#외부-편집기)).
- 대체된 컨테이너 화면에서 에디터를 연 동안에는 슬롯을 숨기므로 아이템 자리는 에디터를 나와서 확인한다. 서버가 연 화면, 설정 화면, 동의 창은 고칠 수 없다(F8 이 그렇게 알려 준다).

### mc-viewer

- 가상 월드는 저장되지 않고 서버와 동기화되지 않는다([mc-viewer](MC-Viewer-ko)).
- 구조물 파일의 엔티티는 무시되고, 회전·뒤집기는 지원하지 않는다([구조물 파일](MC-Viewer-ko#구조물-파일)). 바이옴은 섞이지 않는다([바이옴 색조](MC-Viewer-ko#바이옴-색조)).
- 바닐라 몹의 목표와 길찾기는 쓰지 않는다. 모든 엔티티가 같은 단순한 걷기·배회 동작을 한다([길찾기와 AI](MC-Viewer-ko#길찾기와-ai)).
- 소리에 위치감이 없다. 포인터 이벤트에는 터치, 펜, 여러 포인터, 포인터 캡처가 없다([포인터 이벤트](MC-Viewer-ko#포인터-이벤트)).
- 월드는 뷰어가 화면에 있을 때만 틱이 돈다([알아둘 점](MC-Viewer-ko#알아둘-점)).

### 서버 UI 동기화

- 발행은 파일을 더하거나 덮어쓰기만 한다. 팩에서 지운 파일은 서버에 그대로 남는다([알려진 한계](Server-Sync-ko#알려진-한계)).
- 서버는 `server-ui/` 와 `[server]` 설정을 시작할 때만 읽는다. 번들을 바로 고치는 것은 에디터에서 발행하는 것뿐이다.
- 다른 팩을 참조하는(`<include src>` 나 `<link href>` 에 `packs:…`) 낱개 화면을 발행하면 "bad file name" 으로 거절된다. 팩으로 발행한다.
- 번들 안의 미디어 파일은 UI 팩 안에서만 쓸 수 있다. 낱개 서버 화면은 https 를 써야 한다([이미지·영상·소리](Server-Sync-ko#이미지영상소리)).
- 같은 id 의 팩이 있는 클라이언트는 서버의 것을 받지 않으므로, 버전이 다르면 서버가 의도한 모습과 다를 수 있다.
- 서버는 클라이언트의 동의 답을 믿는다. 스크립트가 실제로 도는지 확인할 방법은 없다.

### 설정

- 만들어진 `config.toml` 에는 `[server]`, `[scripting.storage]`, 스크립트 한도(`maxCallMillis` …)가 없다. 직접 적는다([설정](Configuration-ko)).
- JVM 덮어쓰기는 키를 소문자로 써야 한다. `hotReload` 가 아니라 `-Dbetteruiux.hotreload.enabled`([모드팩용 값 고정](Configuration-ko#모드팩용-값-고정)).
- 켬/끔 값은 `true` 만 참이고, 따옴표 안의 ` #` 도 주석의 시작이며, 값에 `"` 를 넣을 수 없다.
- `config.toml` 의 `[media] remote` 와 `[screens] foreignWidgets` 는 대소문자를 가린다. `"Off"` 는 `pinned`, `"Hide"` 는 경고 없이 `overlay` 로 처리된다.
- 설정마다 적용 시점이 다르다. 대부분은 다음에 화면을 열 때, 일부는 다시 켠 뒤다([저장](Configuration-ko#저장)).
- `/uiux bridge` 는 `[editor] bridge = "off"` 여도 VS Code 브리지를 켠다.

### 번역과 언어

- 문서를 불러올 때 생긴 경고는 그때의 언어로 남는다. 언어를 바꾼 뒤에는 화면을 다시 연다([번역 → 알려진 한계](Translations-ko#알려진-한계)).
- `<mc-viewer>` 의 오류 메시지는 클라이언트 언어를 따른다. 스크립트에서 비교하지 않는다.
- 새로 만든 `config.toml` 의 설명 주석은 한국어다.

### VS Code 확장

- TypeScript 는 `require(...)` 가 든 `.uijs` 파일을 따로 된 모듈로 보므로, 다른 `<script>` 의 전역이 "cannot find name" 으로 나올 수 있다([알려진 한계](VS-Code-Extension-ko#알려진-한계)).
- 게임 폴더 밖에서는 확장에 든 기본 타입을 쓰므로 내 게임의 아이템, 블록, 모드 모듈을 모른다([스크립트 타입의 출처](VS-Code-Extension-ko#스크립트-타입의-출처)).

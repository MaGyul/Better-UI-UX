[English](Known-Limitations) · **한국어**

# 알려진 한계

Better UI/UX는 초기 개발 단계(0.1.x)입니다. 이 쪽에는 아직 안 되거나 예상과 다르게 동작하는 것을 모아 두었고, 자세한 내용이 있는 쪽을 링크해 두었습니다.
되어야 하는데 안 되는 것의 해결 방법은 [문제 해결](Troubleshooting-ko)을 보세요.

## 플랫폼 상태

| 영역 | 상태 |
|---|---|
| Minecraft | 26.3만([지원 버전](Home-ko#지원-버전)) |
| Fabric | 시험하는 플랫폼입니다. 게임 안 자동 테스트를 포함해 기능을 여기서 먼저 확인합니다 |
| NeoForge | 같은 코드를 빌드하고 실행하지만 직접 써 본 시험은 적습니다. Fabric과 다르게 동작하는 것이 있으면 알려 주세요 |
| 렌더러 | Minecraft 자체 렌더링 계층으로만 그리므로 OpenGL과 Vulkan 렌더러에서 똑같이 동작해야 합니다. 다만 기능 자체보다는 덜 확인했습니다 |
| IME 글자 입력(한국어, 일본어, 중국어 등) | 글자 입력란은 채팅창과 같은 입력 경로를 쓰지만, 일반 타이핑보다 덜 확인했습니다 |
| 로더 차이 | NeoForge에는 화면별 틱 이벤트가 없어서 대체한 화면에서 다른 모드의 틱 훅이 그쪽으로 전달되지 않고, 다른 모드 위젯의 모드 id는 Fabric에서만 알 수 있습니다([다른 모드가 추가한 버튼](Replacing-Vanilla-Screens-ko#다른-모드에서-추가하는-버튼)). Fabric에서는 다른 모드의 HUD 계층을 그 모드가 등록한 뒤에만 숨길 수 있고, `uiux:hud`의 `layers()`는 숨긴 뒤에야 그 계층을 보여 줍니다([바닐라 HUD 숨기기](HUD-ko#바닐라-hud-숨기기)) |
| 배포 | 지금은 GitHub Releases에만 있고 Modrinth는 나중입니다. VS Code 확장은 아직 Marketplace에 없습니다([설치](VS-Code-Extension-ko#설치)) |

## 기능별

### UIML과 내장 태그

- `<for-empty>`는 `<list>` 뒤에서 동작하지 않고, 스크립트는 `<list>` 요소를 만들 수 없습니다([내장 태그 → 아직 안 되는 것](Built-in-Tags-ko#아직-안-되는-것)).
- 팩 화면, 서버 화면, 대체한 메뉴 화면의 `<item-slot>`과 `<item-grid>`는 열린 상자가 아니라 플레이어 자신의 인벤토리만 보여 줍니다. `interactive="true"`인 칸만 클릭할 수 있고(가운데 버튼으로 집기는 없음), 크리에이티브 모드에서는 안 됩니다([인벤토리 슬롯 클릭](Built-in-Tags-ko#인벤토리-슬롯-클릭)).
  HUD에서는 아이템만 보여 주고 툴팁은 없습니다. 아이템은 `opacity`로 흐려지지만 `<player-model>`은 이를 무시하고, 둘 다 `filter`를 무시하며, 주울 때 핫바의 "튀어나오는" 애니메이션은 없습니다.
  다른 모드(레시피 뷰어, 정렬 모드)는 이 슬롯을 모릅니다([인벤토리 슬롯](Built-in-Tags-ko#인벤토리-슬롯)).
- `<player-model>`은 조상 요소의 이동과 균일한 확대·축소만 따릅니다. 회전, 뒤집기, 기울이기, 불균일한 확대·축소 중이거나 상자가 화면보다 커지면 그리지 않습니다([player-model](Built-in-Tags-ko#player-model)).
- `<item-grid>` 이벤트 핸들러의 `offsetX`/`offsetY`는 CSS 변환을 반영하지 않으므로, 변환이 걸려 있으면 이 값으로 계산한 칸이 틀립니다.
- `<hud>` 루트의 `use`는 `blur` 계층을 그리지 않습니다([루트 속성](UIML-Reference-ko#루트-속성)).
- XML 도구(XSD, IDE)는 `class:name`과 `style:prop` 속성을 선언되지 않은 네임스페이스 접두사로 보고 거부합니다. 게임은 받아들이고, 린트는 점 형태를 권합니다. `class.name` / `style.prop`를 쓰세요([속성 바인딩](UIML-Reference-ko#속성-바인딩)).
- UIML 글자 입력란에 입력하는 중에도 내레이터 단축키 옵션이 켜져 있으면 Ctrl+B가 내레이터를 켜고 끕니다(바닐라가 화면보다 먼저 그 키를 확인합니다).
- `tooltip`의 줄 바꿈에는 실제 줄 바꿈 문자(`&#10;`, 또는 번역 문자열 안의 `\n`)가 필요합니다. XML에 직접 쓴 `\n`은 글자 그대로 남습니다([공통 속성](UIML-Reference-ko#공통-속성)).

### UICSS

전체 목록은 [UICSS 레퍼런스 → 아직 안 되는 것](UICSS-Reference-ko#아직-안-되는-것)에 있습니다. 간단히:

- `blur()` 필터와 `backdrop-filter`가 없고(`<screen use="blur">`를 쓰세요), 3D 변환, 블렌드 모드, `clip-path: polygon()/path()`도 없습니다.
- `@container`, `@layer`, `@scope`, `@font-face`, `@page`가 없고, `::before`/`::after` 말고는 가상 요소가 없습니다.
- 문서 흐름 레이아웃이 없습니다: `display: inline/inline-block/contents`는 아무것도 바꾸지 않고(경고가 남음), 배치는 flex와 grid만 합니다([위치와 보이기](UICSS-Reference-ko#위치와-보이기)).
- `overflow: scroll|auto`는 아무것도 바꾸지 않습니다(경고가 남음). `<scroll>`을 쓰세요. 논리 속성과 `inset` 단축 속성도 없습니다.
- 일부 값은 받아들이지만 다른 값처럼 동작합니다([글자](UICSS-Reference-ko#글자), [그리드](UICSS-Reference-ko#그리드)): `min-content`/`max-content` 트랙은 `auto`처럼, `word-break: keep-all`은 `normal`처럼 동작하고,
  `text-shadow`의 흐림은 그리지 않으며, `overflow-wrap`은 그 자체로는 효과가 없습니다(긴 단어는 언제나 끊김).
- 팩 셰이더([셰이더](Shaders-ko))에는 AGPL `shader-glsl` 애드온이 필요하고, 배경과 이미지만 그리며(요소 뒤나 안의 내용을 후처리하지 못함),
  CSS `filter` 아래에서는 그리지 않습니다. 모든 반복문에 프레임 속도 기준 상한이 있어서 무거운 셰이더는 느린 컴퓨터에서 덜 그립니다.

### 바닐라 화면 대체

- 크리에이티브 인벤토리는 대체하지 않으며, 크리에이티브 모드에서는 `minecraft:inventory`를 쓰지 않습니다([화면 id](Replacing-Vanilla-Screens-ko#화면-id)).
- 바닐라 화면을 확장한 모드 화면은 바닐라 id를 받지 않습니다. `class:`로 지정하세요([화면 id](Replacing-Vanilla-Screens-ko#화면-id)).
- 다른 모드의 위젯(버튼)은 마우스 입력만 받습니다. 포커스된 모드 글자 입력란은 키보드 입력을 받지 못합니다. 그리기만 하는 요소는 모으지 않으며,
  바닐라 번역 키로 바닐라 `Button`을 추가하는 모드는 바닐라 위젯으로 여겨집니다([다른 모드가 추가한 버튼](Replacing-Vanilla-Screens-ko#다른-모드에서-추가하는-버튼)).
- 대체 화면이 원래 화면 위에 그려지므로 다른 모드가 그리는 것 중 일부는 보이지 않을 수 있습니다([켜기](Replacing-Vanilla-Screens-ko#켜기)).
- 서버가 보내는 팩은 화면을 절대 대체할 수 없습니다.
- NeoForge에서 다른 모드가 열린 컨테이너 위에 팩 화면을 화면 계층으로 올렸을 때, 부모가 없는 그 화면을 Esc로 닫으면 아래의 컨테이너도 함께 닫힙니다. 컨테이너가 Esc를 누른 것처럼 서버에서 닫히기 때문입니다. Better UI/UX 자신은 계층을 올리지 않습니다.
- 대체한 컨테이너 화면에서 바닐라 슬롯은 확대·축소하거나 회전할 수 없습니다. CSS scale/rotate가 걸리면 슬롯은 변환된 칸의 중심에 놓입니다(근삿값이며 경고가 남음). 이동(translate)은 정확합니다([item-slot / item-grid](Built-in-Tags-ko#대체한-컨테이너-화면에서)).
- 모든 컨테이너 화면을 꾸미는 모드의 짝 찾기는 추측입니다(같은 위젯 클래스, 같은 글자, 가장 가까운 위치와 크기). `foreignWidgets = "vanilla"`에서는 그런 모드가 있으면 컨테이너 화면이 여전히 바닐라로 남습니다([다른 모드가 추가한 버튼](Replacing-Vanilla-Screens-ko#다른-모드에서-추가하는-버튼)).
- 레시피 뷰어(JEI, REI, EMI)는 GUI 영역을 보고 패널을 배치하지만, 특정 바닐라 화면 클래스에 등록한 핸들러(클릭 영역, 피할 영역)는 대체한 컨테이너 화면에 적용되지 않을 수 있습니다([컨테이너 화면](Replacing-Vanilla-Screens-ko#컨테이너-화면)).
- 컨테이너 화면에서 `vanilla-input`은 `vanilla-slots="true"`(장식 모드)와 함께일 때만 동작하고, 슬롯 위의 포인터 누름은 문서에 절대 닿지 않습니다([컨테이너 화면](Replacing-Vanilla-Screens-ko#컨테이너-화면)).
- 말과 앵무조개 인벤토리는 `container/` id가 아니라 `class:` id를 쓰고, 슬롯이 없는 메뉴 화면(독서대)은 대체하지 않습니다([화면 id](Replacing-Vanilla-Screens-ko#화면-id)).

### HUD

- HUD는 플레이어가 HUD 마우스 키(기본값 왼쪽 Alt)를 누르고 있는 동안에만 마우스 입력을 받고, 키보드 입력은 받지 않습니다. HUD의 글자 입력란에는 입력할 수 없습니다([HUD에서 마우스 쓰기](HUD-ko#hud에서-마우스-사용하기)).
- `[hud] ids` 목록은 한 번만 읽습니다. 파일을 손으로 고친 뒤에는 `/uiux packs reload`를 실행하세요([HUD 켜기](HUD-ko#hud-켜기)).
- 모드가 늦게 등록한 데이터 소스는 이미 열려 있는 문서(HUD 포함)에 다시 불러오기 전까지 나오지 않습니다([데이터 소스](HUD-ko#데이터-소스)).

### 월드에 놓는 표시물

- 표시물은 보여 주기만 합니다. 클릭, 충돌, 소리가 없고 뒷면에는 아무것도 없습니다([월드에 놓는 표시물](Java-API-ko#월드에-놓는-표시물)).
- 표시물에 보이는 내용은 한 프레임 늦습니다. 위치는 늦지 않습니다.
- 표시물 안의 스크립트는 다른 표시물을 놓을 수 없고, 문서 하나가 놓을 수 있는 표시물은 64개까지입니다([uiux:display](Script-Modules-ko#uiuxdisplay)).
- 서버가 UI를 붙인 Display 엔티티에서는 버튼을 쓸 수 없습니다. `server:` 액션은 서버가 연 화면에서만 됩니다([월드에 놓는 표시물](Server-Sync-ko#월드에-놓는-표시물)).
- "개선된 투명도"를 끄면 표시물의 비치는 부분 너머로 색유리와 물이 보이지 않습니다. 바닐라 `text_display`도 같습니다.
- 다른 모드가 GUI에 더하는 3D 미리보기(picture-in-picture 렌더러)와 `blur` 배경은 표시물에 그려지지 않습니다.

### 이미지, 영상, 소리

- 이미지는 png, jpg, bmp, gif만 되고 WebP와 APNG는 안 됩니다. 8MB, 한 변 4096px, GIF 256프레임까지입니다([이미지](Images-Video-Audio-ko#이미지)).
- FFmpeg가 없으면 webm, mkv, avi, ADTS `.aac`는 재생되지 않습니다. FFmpeg는 Windows x86-64, Linux x86-64/arm64, macOS x86-64/arm64에서만 쓸 수 있습니다([디코더](Images-Video-Audio-ko#디코더)).
- 영상은 긴 변 기준 최대 960px로 디코딩합니다. 동시에 디코딩하는 영상 수에는 한도가 있고(CPU 코어의 절반, 3~8개, 또는 `[media] maxVideos`. 나머지는 정지 화면을 보여 줌) 소리는 한 번에 4개까지 재생합니다([재생](Images-Video-Audio-ko#재생)).
- `width`/`height`가 없는 `<video poster>`는 영상 크기를 알기 전까지 0×0입니다. 크기를 주세요.
- 스크립트는 `<video>`/`<audio>`의 `src`/`poster`를 문서가 속한 팩의 경로, `file:` 이름(서버가 연 화면에서는 안 됨), 게임 텍스처/스프라이트로만 바꿀 수 있고, 네트워크 주소는 `SecurityError`를 던집니다. `buffered`, `textTracks`, `load()`, `new Audio()`는 없습니다([스크립트 → 영상과 소리](Scripting-ko#비디오-및-오디오)).
- `https://` 다운로드의 크기 한도는 태그가 아니라 파일 확장자를 따릅니다: `<audio src="https://….webm">`에는 영상 한도가 적용됩니다.

### 스크립트

- JavaScript 런타임은 스크립트의 메모리 사용량을 제한할 수 없습니다. 믿을 수 있는 팩에만 스크립트를 켜세요([제한과 보안](Scripting-ko#제한-사항-및-보안)).
- 스크립트는 `src`에 네트워크 주소를 쓸 수 없고, 파일과 팩 주소는 `<image>`, `<video>`, `<audio>`에만 쓸 수 있습니다(서버가 연 화면에서는 `file:` 안 됨). `<script>`, `<include>`, `<link>`나 지시어를 만들 수 없고, `eval`/`new Function`도 쓸 수 없습니다([제한과 보안](Scripting-ko#제한-사항-및-보안)).
- 워커에는 `document`, 저장소, 내장 모듈이 없습니다([모듈과 워커](Scripting-ko#모듈과-워커)).
- `document.data`에는 변경 이벤트가 없습니다. 입력란의 `change` 이벤트를 받으세요([document.data](Scripting-ko#documentdata)).
- 멀티플레이에서 `worldStorage`는 입력한 서버 주소를 따릅니다. 같은 서버라도 다른 주소로 들어가면(또는 서버가 옮기면) 저장소가 비어 있는 상태로 시작합니다.
  한 서버의 차원과 월드는 저장소 하나를 같이 씁니다([저장소](Scripting-ko#저장소)).

### 게임 내 편집기

- 코드 편집기에는 `.uijs`/`.uicss` 문법 검사, 자동 완성, 자동 저장이 없습니다([코드 편집기](In-Game-Editor-ko#코드-편집기)).
- `<include>`나 `<use>`로 펼쳐진 요소는 따로 선택할 수 없고, 클릭하면 파일에 있는 가장 가까운 요소가 선택됩니다([알아 둘 점](In-Game-Editor-ko#알아-두면-좋은-점)).
- zip과 jar 팩은 열리지만 저장은 거부합니다. 그 안의 파일은 외부 편집기로 열 수 없습니다([외부 편집기](In-Game-Editor-ko#외부-편집기)).
- 대체한 컨테이너 화면에서 편집기를 여는 동안에는 슬롯이 숨겨지므로, 편집기를 나가기 전에는 아이템 배치를 확인할 수 없습니다. 서버가 연 화면, 설정 화면, 동의 창은 고칠 수 없습니다(F8을 누르면 그렇게 알려 줌).

### MC Viewer

- 가상 월드는 저장되지 않고 서버와 동기화되지 않습니다([MC Viewer](MC-Viewer-ko)).
- 구조물 파일: 구조물 안의 엔티티는 무시하고, 회전/대칭은 지원하지 않습니다([구조물 파일](MC-Viewer-ko#구조물-파일)). 생물 군계는 섞지 않습니다([생물 군계 색](MC-Viewer-ko#생물-군계-색)).
- 바닐라 몹의 목표와 길 찾기는 쓰지 않으며, 모든 엔티티가 같은 단순한 걷기·돌아다니기 동작을 합니다([경로와 AI](MC-Viewer-ko#경로와-ai)).
- 소리에 위치감이 없습니다. 포인터 이벤트에는 터치, 펜, 여러 포인터, 포인터 캡처가 없습니다([포인터 이벤트](MC-Viewer-ko#포인터-이벤트)).
- 월드는 그 뷰어가 화면에 있는 동안에만 틱이 돕니다([알아 둘 점](MC-Viewer-ko#알아-둘-점)).

### 서버 동기화

- 게시는 파일을 추가하거나 덮어쓰기만 합니다. 팩에서 지운 파일은 서버에 남습니다([알려진 제한](Server-Sync-ko#알려진-한계)).
- 서버는 `server-ui/`와 `[server]` 설정을 시작할 때만 읽습니다. 실행 중에 묶음을 갱신하는 것은 편집기에서 게시할 때뿐입니다.
- 다른 팩을 참조하는 단독 화면(`<include src>`나 `<link href>` 안의 `packs:…`)을 게시하면 "bad file name"으로 거부됩니다. 대신 팩으로 게시하세요.
- 묶음 안의 미디어 파일은 UI 팩 안에서만 동작합니다. 단독 서버 화면은 https를 써야 합니다([이미지, 영상, 소리](Server-Sync-ko#이미지-비디오-및-오디오)).
- 같은 id의 팩을 가진 클라이언트는 서버의 사본을 절대 내려받지 않으므로, 버전이 다르면 서버가 의도한 것과 다르게 보일 수 있습니다.
- 서버는 클라이언트의 동의 답을 믿습니다. 스크립트가 실제로 도는지는 확인할 수 없습니다.

### 설정

- 생성된 `config.toml`에는 `[server]`, `[scripting.storage]`, 스크립트 한도(`maxCallMillis` 등)가 없습니다. 손으로 추가하세요([설정](Configuration-ko)).
- JVM 덮어쓰기에는 소문자 키를 써야 합니다: `hotReload`가 아니라 `-Dbetteruiux.hotreload.enabled`([모드팩용 값 고정](Configuration-ko#모드팩에서-값-고정하기)).
- 켜기/끄기 값은 `true`만 받습니다. 따옴표 안의 ` #`는 주석을 시작하고, 값에는 `"`를 넣을 수 없습니다.
- `config.toml`에서 `[media] remote`와 `[screens] foreignWidgets`는 대소문자를 가립니다: `"Off"`는 `pinned`로, `"Hide"`는 `overlay`로 경고 없이 처리됩니다.
- 설정마다 적용되는 때가 다릅니다. 대부분은 다음에 화면이 열릴 때, 일부는 다시 시작한 뒤입니다([저장](Configuration-ko#저장하기)).
- `/uiux bridge`는 `[editor] bridge = "off"`여도 VS Code 브리지를 시작합니다.

### 번역과 언어

- 문서를 불러올 때 생긴 경고는 그때의 언어로 남습니다. 언어를 바꾼 뒤에는 화면을 다시 여세요([번역 → 알려진 제한](Translations-ko#알려진-한계)).
- `<mc-viewer>`의 오류 메시지는 클라이언트 언어에 따라 달라지므로 스크립트에서 비교하지 마세요.
- 새로 만든 `config.toml`의 주석은 한국어입니다.

### VS Code 확장

- TypeScript는 `require(...)`가 든 `.uijs` 파일을 별도 모듈로 보므로, 다른 `<script>`의 전역 이름에 "cannot find name"이 나올 수 있습니다([알려진 제한](VS-Code-Extension-ko#알려진-한계)).
- 게임 폴더 밖에서는 확장이 내 게임의 아이템, 블록, 모드 모듈 없이 함께 들어 있는 기본 타입을 씁니다([스크립트 타입의 출처](VS-Code-Extension-ko#스크립트-타입의-출처)).

# 바닐라 UI를 uiml로 재작성하기 위한 JS 모듈 API 계획

> 상태: **M0~M6 완료**(2026-11-15). 사용 안내는 [script-modules.md](script-modules.md). 관련 문서: [scripting.md](scripting.md), [script-dom-plan.md](script-dom-plan.md), [ui-packs.md](ui-packs.md).

## 진행 현황
단계 하나를 마칠 때마다 이 표와 위 상태 줄을 갱신한다. 구현하면서 계획과 다르게 정한 것은 아래 "변경 기록"에 남긴다.

| 단계 | 내용 | 상태 |
|---|---|---|
| M0 | 모듈 시스템, `require('uiux:x')` 해석 방식 시험(§0.3 안 A/B) | **완료** (2026-11-15) |
| M1 | screen/game/text/sound, 화면 가로채기, 모드 요소 대비(§1.1), 부모/일시정지, 스프라이트 → 타이틀·일시정지 | **완료** (2026-11-15) |
| M2 | options/keybinds/clipboard → 옵션 화면들 | **완료** (2026-11-15) |
| M3 | worlds/servers, 리치 텍스트 → 월드 선택·멀티플레이 | **완료** (2026-11-15) |
| M4 | 컨테이너 브리지, `<item-slot>`, item/inventory/player → 인벤토리·상자·화로 | **완료** (2026-11-15) |
| M5 | HUD 레이어 숨김과 HUD 스크립트, hud/chat/advancements → HUD·채팅·발전과제 | **완료** (2026-11-15) |
| M6 | 바닐라 화면 1대1 재현(예시 팩을 픽셀·동작 단위로 바닐라와 같게, 나란히 비교하는 게임테스트) | 완료: 타이틀·일시정지, 옵션류(옵션, 옵션 목록 6종, 조작, 키 설정), 월드 선택·멀티플레이, 컨테이너(인벤토리, 상자, 화로류), 채팅, 발전과제. HUD 는 근사 재현으로 둔다(아래) |

M1~M5 의 예시 화면(`better_uiux:vanilla`)은 API 와 구조를 검증하는 **근사 재현**이다. 바닐라와 똑같이 만드는 것은 M6 에서 마지막에 한다(2026-11-15 결정).

### 작업 규칙
- 단계는 순서대로 진행한다. 다음 단계는 앞 단계의 테스트(§5)가 통과한 뒤에 시작한다.
- 계획에 없는 모듈이나 API를 넣어야 하면, 먼저 이 문서의 §2 표에 추가한 다음 구현한다.
- 확정된 결정(아래)을 바꿔야 하면 구현 전에 사용자에게 확인한다.
- 단계를 마치면 `docs/script-modules.md`(사용자 가이드)에도 반영한다.

### 변경 기록
- **require 기준 폴더**(2026-11-15 결정): 브라우저 `type="module"` 의 경로 규칙만 따른다. `<script src>` 파일 안의 `require('./x')` 는 그 파일의 폴더 기준
  (예전에는 문서 폴더), 인라인 `<script>` 는 문서 폴더, 모듈 안은 모듈 파일 기준. 실행 방식(전역 범위, `script:fn`/`onInit` 이 전역 함수를 찾는 것)은 바꾸지 않는다.
  전역 `require` 하나를 모두가 쓰므로, 부른 곳은 호출 스택(`Error.prepareStackTrace` 의 CallSite 파일 이름)에서 처음 만나는 파일 스크립트로 찾는다
  (`ScriptRuntime.loadFile`, 브리지 `scriptDir`). 그래서 onInit·이벤트 처리 중에 부른 require 도 그 함수가 적힌 파일을 기준으로 한다.
- **M6 / 방식**(2026-11-15 결정): 요소를 원래(그림자) 화면의 바닐라 위젯에 묶는다(`vanilla="..."`, `screen/VanillaBinding`). 자리·크기·활성·툴팁·글자는 위젯을 따르고
  입력은 위젯이 바닐라 그대로 처리한다. 화면 묶음마다 커밋하고, 게임테스트가 묶인 요소의 사각형 = 바닐라 위젯 사각형을 확인하며 바닐라/대체 스크린샷을 나란히 남긴다.
  - 덤: `ShadowScreen` 의 바닐라 버튼 판정이 `Button.Plain` 을 놓치던 것(`getClass() ==`)을 `instanceof` 로 고쳤다. 배경 토큰 `vanilla`, `panorama` 를 더했다.
  - 버튼은 바닐라 버튼이라 동작도 바닐라와 같다(예: 처음 멀티플레이를 누르면 경고 화면부터).
  - 옵션류: 목록 줄은 원래 목록을 버리는 렌더 상태에 그려 자리를 잡고(`entry:n`, 목록 장식 자식, 슬라이더 손잡이, `data-*` 줄 상태), 줄 요소는
    `uiux:screen.vanilla()` 로 스크립트가 만든다. 근사 재현에 쓰던 options/option-list/controls/keybinds 스크립트는 범용 `vanilla-list.uijs` 하나로 바뀌었다.
  - 월드/서버: 줄이 직접 그리는 내용은 `vanilla-field`(줄의 필드·메서드 경로)로 읽고, 상태에 따른 표시(들어가기·오류·옮기기)는 CSS(`:has`, `:hover`)로 고른다.
    핑과 LAN 찾기는 원래 목록을 그리는 것(버리는 렌더)이 일으키므로 바닐라 그대로 돈다. 버튼이 바닐라라 월드가 없으면 싱글플레이는 바로 월드 만들기를 연다.
    아직 다르게 보이는 것: 서버가 호환되지 않을 때 인원 자리의 빨간 버전 글자, 월드·핑 아이콘 위 툴팁.
  - 컨테이너: `vanilla-slots` 모드(슬롯은 바닐라 자리, GUI 영역은 원래 화면을 따른다)와 `vanilla="screen"`, `vanilla-scale`, `vanilla-left/top`.
    레시피 책은 원래 화면의 RecipeBookComponent 에 그리기·입력·slotClicked·hasClickedOutside·틱·recipesUpdated/fillGhostRecipe 를 넘긴다
    (UiContainerScreen 이 RecipeUpdateListener 를 구현). 인벤토리 상태 효과 목록도 원래 화면의 것을 그린다.
    아직 게임테스트로 보지 않은 것: 화로가 타는 중의 불꽃·화살표 진행도 그림.
  - 채팅·발전과제·HUD(2026-11-15 결정, "실용적인 방법"): 바닐라 위젯으로 이루어지지 않은 부분은 다시 그리지 않고 원래 화면에 맡긴다
    (게임 버전이 오를 때마다 바닐라 UI 가 바뀌므로, 다시 구현한 그리기 규칙은 버전마다 깨진다).
    채팅은 `vanilla-input` + `vanilla-paint`(채팅 기록, 자동 완성) + `ChatComponent.isChatFocused` mixin(Fabric, NeoForge 는 mixin 설정을 새로 둠).
    발전과제는 창 틀·제목·탭을 문서가 그리고(탭은 `uiux:screen.vanillaValue` 로 스크립트가 만든다), 나무와 툴팁은 원래 화면이 그린다.
    HUD 는 1대1 재작성을 하지 않고 예시 팩의 HUD 는 근사 재현으로 둔다.
  - 발견: GraalJS 에서 `switch` 안에서 배열을 돌려주고 구조 분해하는 함수가 두 번째 호출에서 틀린 값을 냈다(같은 코드가 Node 에서는 맞다).
    예시 팩은 if 문과 `Number()` 로 피했다. 원인은 아직 모른다.
  - 덤(코어): absolute/fixed 상자 안의 `position: fixed` 후손이 배치되지 않던 버그를 고쳤다. `anchor` 가로 가운데의 반올림을 게임의 가운데 정렬
    (가운데 - 폭/2)과 같게 했다(홀수 폭 글자가 바닐라보다 1px 왼쪽에 놓이던 것).
  - NeoForge 의 타이틀 화면은 브랜딩 줄(`BrandingControl`)을 따로 그리므로 `versionText` 와 다를 수 있다(아직 NeoForge 실행 확인 전).
- **M0 / §0.3 require 해석**: 스파이크 결과 안 A, B 둘 다 쓸 수 없었다. GraalJS 기본 require 는 콜론이 든 이름을 파일 시스템에 묻기도 전에 거부하고(`core-modules-replacements` 도 콜론 이름은 안 됨), 중첩 모듈마다 별도의 네이티브 require 를 준다.
  그래서 메인 컨텍스트의 `require` 를 **직접 만든 CommonJS 로더**(`script-graal/.../dom/15-require.js`)로 바꿨다.
  - 파일 읽기와 컴파일은 Java 가 한다(`GraalDomBridge.module` → `PackFileSystem.source` → `context.eval`). 스크립트는 소스를 넘길 수 없다.
  - 경로 규칙(팩 안만, 허용 확장자, 1MB/256개 한도, 저장소 파일 금지)은 예전과 같고, Node 의 상대 경로·확장자 생략·`package.json main`·`index`·`node_modules` 탐색·순환 참조·`require.resolve` 를 따른다.
  - Worker 는 GraalJS 기본 require 그대로 두고, `이름공간:이름` 을 불러오면 오류를 낸다.
- **M0 / §0.1 세션 모양**: `attach(ctx)/detach()` 대신 `ScriptModule.open(ctx)` 가 문서별 `Session` 을 돌려주고 `Session.close()` 로 정리한다(모듈 객체는 상태 없이 공유).
  런타임 쪽 창구는 `ModuleHost`(require/call/release), 문서별 구현은 `ModuleSessions`. `ScriptHost.setModules(registry, policy, origin)` 로 연결한다.
- **M0 / §0.2 브리지**: `apiRelease` 는 모듈 이름도 받는다(다른 모듈의 핸들을 풀 수 없게). 로더용으로 `module(rel)`, `moduleCwd()` 를 더 넣었다.
  래퍼 소스는 script-graal 리소스가 아니라 `ScriptModule.wrapper()` 로 모듈과 함께 둔다(다른 모드도 래퍼를 줄 수 있다).
- **M0 덤**: `i18n.t(key, 인자)` 의 인자가 `TruffleString` 클래스 이름으로 들어가던 기존 버그를 고쳤다(`GraalDomBridge.translate`).
- **M0 / §0.4**: `uiux.d.ts` 는 모듈이 생기는 M1 이후로 미룬다.
- **M1 / 화면 대체 켜기**: 팩 manifest 의 `replaces` 는 사용자가 `config.toml` `[screens] packs` 에 적은 팩에만 적용된다(기본 없음). 서버 팩은 화면을 대체할 수 없다.
  대체 화면은 사용자가 직접 켠 것이라 `[scripting] enabled` 와 상관없이 스크립트를 켠다(명령 허용 목록은 그대로). 스크립트가 있는데 런타임이 없거나 팩 화면을 읽지 못하면 바닐라 화면을 쓴다.
- **M1 / 가로채기 지점**: Fabric 은 `Gui.setScreen` 의 HEAD 와 STORE(월드 밖에서 null 을 열 때 바닐라가 만드는 타이틀/사망/채팅 화면) 두 곳을 `@ModifyVariable` 로 잡는다.
- **M1 / 외래 위젯 판정**: 계획의 "바닐라 키 목록" 하나 대신 세 단계로 판정한다(가장 이른 init 후 훅의 목록, 마인크래프트 패키지 밖의 클래스, 아는 화면의 일반 Button 번역 키). 자세한 내용은 [screen-replace.md](screen-replace.md).
  외래 위젯은 마우스 입력만 넘긴다. NeoForge 는 화면 단위 tick 이벤트가 없어 tick 은 넘기지 않고, 위젯의 모드 id 는 Fabric 에서만 알 수 있다.
- **M1 / 모듈 위치**: 계획의 `backend-mc26/.../modules/` 대신 `mc26` 패키지에 둔다(`UiScreen`, `ShadowScreen` 의 패키지 전용 멤버를 써야 해서).
  모듈이 자기 화면을 찾도록 `ModuleContext.document()` 를 더했다.
- **M1 / `uiux:game`**: 계획의 `openVanilla` 외에 대체 팩을 따르는 `openScreen(id)` 를 더했다(타이틀 버튼이 옵션 화면을 열 때 옵션도 대체돼 있으면 그 화면이 열리게). `pause()` 는 `resume()` 으로 바꿨다(일시정지 화면은 `openScreen('minecraft:pause')`).
- **M1 / `uiux:text`**: `format()` 은 조각(span) 목록만 돌려준다. label 에 리치 텍스트를 그리는 것은 계획대로 M3 에서 한다.
- **M1 / 하위 화면에서 돌아오기**: `UiScreen.removed()` 가 스크립트를 끊으므로, 하위 화면(옵션 등)에서 돌아와 다시 열리면 `added()` 에서 스크립트와 그림자 화면을 다시 잇는다(스크립트는 처음부터 다시 시작).
- **M1 덤(core)**:
  - `onClick` 이 `<button>` 뿐 아니라 onClick 이 붙은 모든 요소에서 동작한다(자식 위에서 눌러도 가장 가까운 조상이 받는다). 예시 팩의 스프라이트 버튼(`stack` + `image` + `label`)에 필요했다.
  - image 의 `src` 를 CSS 에서 따옴표로 써도 된다(`src: "sprite:..."`). `sprite:` 이미지는 둥근 모서리/필터 없이 상자 전체에 그린다.
  - `-Dbetteruiux.lang` 로 언어를 고정해도 게임 번역 테이블을 잇는다(고정 언어는 `better_uiux.*` 키에만 적용). 바닐라 키 `{t:menu.singleplayer}` 가 게임테스트에서 풀리지 않던 문제.
- **M2 / Promise**: 언어·리소스 팩 적용, 키 입력 기다리기를 위해 `ModuleContext.async()` 를 더했다. 함수가 `{$async: id}` 표시를 돌려주면 스크립트 쪽 `host.call` 이 Promise 로 바꾸고, 나중에 `$async` 이벤트로 풀린다(M3 의 월드 목록·핑도 이것을 쓴다).
- **M2 / 옵션 찾기**: 옵션 키는 `Options` 의 `OptionInstance` 필드 이름, 범주는 바닐라 하위 화면의 비공개 정적 메서드(`VideoSettingsScreen.qualityOptions` 등)를 리플렉션으로 읽는다(26.x 는 이름이 고정). 온라인/스킨 화면은 범주 목록 대신 `modelParts` 등 개별 함수로 다룬다.
- **M2 / 화면 id**: 옵션 하위 화면 id(video_settings, sound_options, controls, keybinds, mouse_settings, chat_options, skin_customization, online_options, font_options)를 `VanillaScreens` 에 더했다.
- **M2 덤(core)**: `slider` 에 `show-value="false"`(글자에 값을 덧붙이지 않음)를 더했다. 바닐라 옵션 슬라이더처럼 "시야: 70" 을 글자로 직접 넣을 때 쓴다.
- **M2 / 게임테스트**: 스크립트가 DOM 을 바꾸는 동안에는 이전 배치로 그리므로, 배치 좌표를 읽기 전에 `scriptBusy` 와 `layoutPending` 이 풀릴 때까지 기다린다.
- **M3 / 리치 텍스트**: label 을 고치는 대신 백엔드 위젯 `<rich-text text|json>` 을 더했다(게임 글꼴로 Component 를 그대로 그린다: 색·서식·줄바꿈). label 의 리치 텍스트는 필요해지면 다시 본다.
- **M3 / 스크립트 src 규칙(보안)**: 스크립트가 아이콘을 넣으려면 `src` 를 바꿔야 해서, 막혀 있던 규칙을 "게임 텍스처 id 와 `sprite:` 만 허용"으로 바꿨다.
  기존 규칙은 `setAttribute('src')` 만 막고 `style.setProperty('src')`, 인라인 `style="src: ..."`, `innerHTML` 의 `<image src>` 로는 파일 주소를 넣을 수 있었다. 네 경로 모두 같은 검사(`ScriptDom.safeImageSource`)를 하도록 막았다.
- **M3 / 비동기 작업 스레드**: 월드 목록·지우기·백업은 짧게 사는 데몬 스레드, 서버 핑은 고정 4개짜리 풀(바닐라처럼 DNS 에서 막힐 수 있어서)에서 돈다. 핑 연결 처리와 LAN 확인은 `UiScreen.tick` 에서 한다.
- **M4 / 슬롯 옮기기**: 계획의 access widener/transformer 대신 리플렉션으로 `Slot.x/y`, `imageWidth/imageHeight`(final 필드)를 바꾼다(JDK 25 에서 동작, 로더별 설정이 필요 없다). 실패하면 경고하고 슬롯은 바닐라 자리에 남는다.
- **M4 / 화면 구조**: `UiContainerScreen`(AbstractContainerScreen 상속)은 문서를 `extractBackground` 에서 그리고, 아이템·슬롯 강조·툴팁은 바닐라가 그 위에 그린다. 바닐라 라벨(`extractLabels`)은 끈다.
  두 화면을 모듈이 같은 방식으로 찾도록 `UiHostScreen` 인터페이스를 두었다. 컨테이너의 그림자 화면은 메뉴를 같이 쓰므로 원래 화면의 `removed()`/`tick()` 을 부르지 않고 모드 이벤트만 일으킨다.
- **M4 / 컨테이너 id**: `minecraft:inventory`, `<이름공간>:container/<메뉴>`. 바닐라 컨테이너 화면을 상속한 모드 화면은 메뉴 id 를 받지 않는다(일반 화면과 같은 규칙). 크리에이티브는 계획대로 후순위로 뺐다.
- **M4 / ContainerData**: 일반 `ContainerData` 대신 화로류 진행도(`progress`)만 노출했다. 다른 메뉴의 값(양조기, 마법부여대 등)은 필요할 때 더한다.
- **M4 / 잠금**: 렌더 스레드에서 문서를 조회하는 곳(`placeSlots`)은 문서 잠금을 잡는다(스크립트 스레드가 DOM 을 바꾸는 중일 수 있다). 게임테스트 조회도 같은 이유로 잠금을 잡는다.
- **M5 / HUD 레이어**: 레이어 숨김은 주인(HUD 문서, 스크립트 세션)을 기억해 주인이 사라지면 다시 보인다(`HudLayers`). 스크립트 없이도 쓰도록 HUD 문서의 `<hud hide="...">` 를 더했다.
  Fabric 은 바닐라 요소를 시작할 때 감싸고 모드 요소는 처음 숨길 때 감싼다(레이어 목록을 얻는 API 가 없어 `layers()` 는 "그려진 적 있는" 레이어다). NeoForge 는 `RenderGuiLayerEvent.Pre` 를 취소한다.
- **M5 / HUD 스크립트**: HUD 문서도 `ScriptBridge.attach` 로 스크립트를 붙인다(`[scripting] enabled` 를 따른다). 모듈 이벤트를 위해 모듈 틱을 화면 틱이 아니라 클라이언트 틱(`BuiltinModules.tick`)에서 돌리도록 옮겼다.
- **M5 / 채팅**: 명령어는 `[scripting] commands` 허용 목록을 따른다(계획대로). 대체한 채팅 화면이 열린 글(`/` 키)을 읽도록 `draft()` 를 더했다. 받은 메시지는 `ChatComponent.allMessages` 를 틱마다 비교해 알린다.
- **M5 / 발전과제**: 좌표 대신 부모/깊이를 준다(바닐라 나무 배치 좌표는 화면이 계산한다). `stats()` 는 서버에 통계를 요청해야 해서 미뤘다.
- **정리(M5 뒤)**: `backend-mc26` 의 평평한 `mc26` 패키지(71개 파일)를 기능별 하위 패키지로 나눴다: `screen`, `script`, `script.module`, `hud`, `render`, `widget`,
  `viewer`, `sync`, `input`, `i18n`, `editor`, `devtest`(진입점 `UiApi`, `UiOpener` 등은 `mc26` 에 남음). 동작은 그대로이고, 패키지를 넘어 쓰는 멤버만 public 으로 올렸다.
  이 문서의 이전 기록에 나오는 파일 경로(`backend-mc26/.../UiScreen.java` 등)는 옮기기 전 위치다.

## Context
지금 스크립트가 쓸 수 있는 게임 API는 `mc.command()` 하나뿐이다. `mcv`는 가상 월드용이다. 전역은 부트스트랩 8개 파일(`GraalScriptRuntime.java:56` BOOT)에서 한꺼번에 설치된다.
그래서 타이틀, 옵션, 월드 선택, 멀티플레이, 일시정지, 인벤토리/컨테이너, 채팅, HUD, 발전과제 같은 바닐라 화면을 uiml로 다시 만들 수 없다.

목표는 다음과 같다.
1. **게임 API를 전역에 두지 않는다.** UI마다 `const player = require('uiux:player')`처럼 필요한 모듈만 불러 쓴다. 처음 `require`할 때 JS 코드를 평가하고, 호스트 쪽 리스너도 그때 붙인다.
2. 바닐라 화면을 대체하는 데 필요한 Java 기반도 함께 만든다. 화면 가로채기, 부모 화면 스택, 일시정지, 컨테이너 브리지, HUD 레이어 숨김, 스프라이트, 리치 텍스트가 여기에 들어간다.
3. 서버가 연 화면(server pack)은 **읽기 전용 모듈만** 쓸 수 있다. 부작용이 있는 모듈은 `require`하는 순간 `SecurityError`로 거부한다.

확정된 결정
- 모듈 이름은 `uiux:<name>` 형식이다.
- 범위는 JS API와 필요한 Java 기반 전체이다.
- 서버 팩은 READ 모듈만 쓸 수 있다.

---

## 0. 모듈 시스템 (기반)

### 0.1 Java: 모듈 레지스트리 (core, MC 비의존)
새 패키지 `core/.../script/api/`를 만든다.
- **`ScriptModule` 인터페이스**
  - `String name()`: 예) `"player"`
  - `Access access()`: `READ`(조회, UI 소리 같은 무해한 동작) 또는 `WRITE`(게임 상태 변경, 접속, 설정 저장, 명령/채팅 전송)
  - `Object call(String fn, List<Object> args, ModuleContext ctx)`
  - `void attach(ModuleContext ctx)` / `void detach()`: 처음 require될 때 호출하고 문서가 닫힐 때 정리한다. 이벤트 구독도 여기서 한다.
- **`ModuleContext`**
  - `emit(String event, Object payload)`: JS로 이벤트를 보낸다.
  - `onRender(Callable)`: 렌더 스레드에서 실행하고 기다린다. `ScriptDom.setRenderThread` / `RENDER_WAIT_MILLIS` 패턴을 재사용한다.
  - `handle(Object)` / `resolve(int)`: 핑, 컨테이너 같은 장수 객체를 정수 id로 다룬다.
  - `origin()`: 로컬 팩인지 서버 팩인지, 그리고 팩 id
- **`ScriptModules` 레지스트리**: `register(ScriptModule)`, `lookup(name)`. 레지스트리는 등록만 하고, 문서마다 attach된 인스턴스는 `ScriptHost`가 들고 있다.
- **권한 검사 `ModulePolicy`**
  - 서버 팩(`ClientSync.java:306` 경로) + `WRITE` 모듈이면 거부한다.
  - 로컬 팩용 `config.toml` `[scripting] modules`(기본 `"*"`)로 사용자가 모듈을 차단할 수 있다.
  - 거부 사유는 i18n 키로 남긴다.
- **`ScriptHost` 수정**: `requireModule(name)` → 정책 검사 → attach. `close()`에서 attach된 모듈을 모두 detach한다.
- 공개 등록 API는 `UiApi.registerScriptModule(ScriptModule)`이다(`backend-mc26/.../UiApi.java`). 다른 모드도 `uiux:`가 아닌 `modid:` 네임스페이스로 모듈을 추가할 수 있게 한다.

### 0.2 브리지 (script-graal)
- `GraalDomBridge`에 `@Export` 메서드 3개를 추가한다.
  - `apiRequire(name)`: 정책 결과와 함수 목록을 돌려준다.
  - `apiCall(module, fn, args)`
  - `apiHandleRelease(id)`
- 이 3개를 `00-prelude.js`의 `NAMES`에 추가한다.
- 인자와 반환값은 `Map`/`List`/원시값만 쓴다. 변환은 기존 `Json` / `ProxyObject` 경로를 재사용한다.
- `90-entry.js`에 엔트리 `apiEvent(module, event, payload)`를 추가한다. 호스트가 보낸 이벤트를 모듈의 `EventTarget`(10-events.js)으로 넘긴다.
- **JS 래퍼 소스**는 `script-graal/src/main/resources/.../graal/lib/<name>.js`에 둔다. 클래스 같은 사용감을 주는 얇은 층이다(예: `ItemStack`, `Slot`, 이벤트 `on/off`).
  - 래퍼가 없는 모듈(다른 모드가 등록한 Java 모듈)은 함수 목록으로 프록시를 자동 생성한다.

### 0.3 `require('uiux:x')` 해석 — 먼저 스파이크로 확정 (→ 결정: 직접 만든 로더, 변경 기록 참고)
`require`는 문서 스크립트에서도, 팩 안의 중첩 모듈에서도 같은 방식으로 동작해야 한다. GraalJS의 CommonJS 구현은 중첩 모듈에 자체 `require`를 주므로, 전역 래퍼만으로는 부족할 수 있다.

후보(테스트로 결정):
- **A**: `js.commonjs-core-modules-replacements`로 `uiux:*`를 가상 경로에 연결한다. 콜론이 들어간 이름이 이 옵션 형식(`name:path`)과 충돌하는지 확인해야 한다.
- **B**: `PackFileSystem`이 예약 가상 디렉터리(`<root>/.uiux-lib/`)를 제공하고, prelude가 전역 `require`와 `Module.prototype.require`를 감싼다. 감싼 `require`는 `uiux:`로 시작하면 직접 로드해 캐시하고, 아니면 원래 함수에 넘긴다.
- 어느 쪽이든 모듈 JS는 `apiRequire` 결과(허용 여부)를 먼저 확인하고, 거부되면 `DOMException('…','SecurityError')`을 던진다.
- 캐시는 컨텍스트별이다. `rebuild()`(`GraalScriptRuntime.java:265`) 때는 attach된 Java 모듈은 유지하고 JS 캐시만 다시 만든다.
- Worker(`50-worker.js`)에서는 `uiux:` 모듈을 쓸 수 없고, 쓰려 하면 명확한 오류를 낸다.

### 0.4 문서, 타입
- `docs/script-modules.md`: 모듈 목록, 권한 등급, 예제
- `docs/scripting.md` §Modules 갱신
- 선택: `docs/types/uiux.d.ts`를 제공해 에디터 자동완성을 돕는다.

---

## 1. Java 기반 (화면 대체용)

| 항목 | 내용 | 파일 |
|---|---|---|
| **화면 가로채기** | 바닐라 `Screen` 클래스를 화면 id(`minecraft:title`, `minecraft:pause`, `minecraft:options`, `minecraft:select_world`, `minecraft:multiplayer`, `minecraft:inventory`, `minecraft:container/<menuType>`, `minecraft:chat`, `minecraft:advancements`…)에 대응시키는 `VanillaScreens` 표를 둔다. Fabric은 `Minecraft.setScreen` mixin으로 처리한다. mixin json이 새로 필요하다. NeoForge는 `ScreenEvent.Opening#setNewScreen`으로 처리한다. 매핑은 팩 manifest `"replaces": {"minecraft:title": "index.uiml"}`와 config로 켜고 끈다. 로드에 실패하면 바닐라 화면으로 돌아간다. | 새 `ScreenReplacer.java`, `fabric/.../mixin/`, `NeoClientHooks.java`, `PackManifest.java` |
| **모드가 추가한 요소 대비** | §1.1 참고 | 새 `ShadowScreen.java`, `ForeignWidgets.java` |
| **부모 스택/일시정지** | `UiScreen`에 `parent`를 추가한다. `<screen pause="true">`면 `isPauseScreen` 값이 그 속성을 따른다(`UiScreen.java:429`). 기존 `setCloseOverride`(`:415`)를 일반화한다. | `UiScreen.java`, `UiOpener.java` |
| **바닐라 화면 열기** | 대체를 우회하고 원래 화면을 여는 `openVanilla(id)`. 아직 다시 만들지 않은 하위 화면(예: 월드 생성)은 이것으로 연다. | `ScreenReplacer` |
| **컨테이너 브리지** | `UiContainerScreen extends AbstractContainerScreen<M>`. 렌더는 uiml이 하고, 레이아웃이 끝나면 각 `Slot`의 x/y를 `<item-slot>` 위치로 옮긴다(final 필드라 Fabric은 access widener, NeoForge는 access transformer로 연다). `leftPos`/`topPos`/`imageWidth`/`imageHeight`도 슬롯 영역에 맞춘다. 입력은 `super.mouseClicked` 같은 바닐라 경로로 넘긴다. 그러면 클릭 규칙을 다시 짤 필요가 없고, 이 메서드에 붙는 모드(Mouse Tweaks, 정렬 버튼, JEI/REI/EMI 오버레이)도 그대로 동작한다. `ContainerData`(화로 진행도 등)도 노출한다. | 새 `UiContainerScreen.java`, `*.accesswidener`, `accesstransformer.cfg` |
| **아이템 슬롯 위젯** | `<item-slot slot="12">`(현재 메뉴의 슬롯 인덱스)를 추가한다. 실제 `ItemStack` 렌더, 데코레이션(내구도, 개수, 쿨다운), 글린트, 호버 하이라이트, 툴팁(`getTooltipLines`), 커서에 든 아이템 렌더를 지원한다. 기존 `<item>`에는 `stack` 속성(모듈이 준 핸들)을 추가한다. | `McGfx.java:246`, `UiPainter.java:441`, `BuiltinWidgets` |
| **GUI 스프라이트** | `image src="sprite:minecraft:widget/button"`. 아틀라스 스프라이트와 `GuiSpriteScaling`(nine-slice/tile)을 따른다. 바닐라 버튼과 슬롯 모양을 그대로 쓸 수 있다. | `McGfx.java:62` |
| **리치 텍스트** | `Component`(JSON/§코드)를 span 목록으로 바꿔 label에 그린다(색, 굵게, 기울임, 밑줄, 폰트). 채팅, 툴팁, 서버 MOTD에 필요하다. | 새 `McText.java`, `McGfx.drawStyledText` 확장 |
| **HUD 레이어 숨김 + HUD 스크립트** | Fabric은 `HudElementRegistry.replaceElement`, NeoForge는 `RenderGuiLayerEvent.Pre` 취소로 바닐라 hotbar/health/… 레이어를 숨긴다. HUD 문서도 READ 모듈은 쓸 수 있게 `ScriptBridge.attach`를 연결한다. 입력은 계속 받지 않는다. | `HudManager.java`, `UiScreen.java:114` |
| **UI 소리** | `McViewerSounds`와 별도로 `SimpleSoundInstance.forUI`로 재생한다. | 새 `McUiSounds.java` |

### 1.1 모드가 추가하는 요소 대비
다른 모드는 바닐라 화면에 버튼을 붙이고(Fabric `ScreenEvents.AFTER_INIT` / `Screens.getButtons`, NeoForge `ScreenEvent.Init.Post`), 화면 위에 그리고(`afterRender`), 화면을 통째로 바꾸고, 자체 화면, 메뉴, HUD 레이어를 추가한다. 화면을 대체해도 이런 요소가 사라지지 않게 한다.

1. **그림자 화면(shadow screen)으로 모드 위젯 수집**
   - 대체할 때 원래 `Screen` 인스턴스를 만들어 `init(mc, w, h)`까지 실행한다. 이때 모드의 init 훅이 모두 돈다. 화면에 표시하지는 않는다.
   - 실행이 끝나면 `children()`/`renderables`에서 바닐라 기준 목록(화면 id별 알려진 위젯 개수와 메시지 키)에 없는 것을 **외래 위젯**으로 분류한다.
   - 위젯 클래스 패키지를 보고 소유 모드를 추정한다(Fabric `FabricLoader.getModContainer` / NeoForge `ModList`).
   - 화면 크기가 바뀌면 그림자 화면도 다시 init한다.
   - 그림자 화면의 tick, render 이벤트(`afterRender`, `ScreenEvent.Render.Post`)도 우리 화면에서 이어서 호출한다. 그래야 모드 오버레이가 유지된다.
2. **uiml에 배치: `<mod-widgets>` 슬롯 요소**
   - 외래 위젯을 이 요소의 레이아웃 안에 흐름 배치한다(row/column/grid 속성을 그대로 쓴다).
   - 그리기와 입력은 원래 `AbstractWidget`에 위임한다. 좌표를 변환하고 `setX`/`setY`/`setWidth`로 위치와 크기를 맞춘다.
   - 필터 속성을 지원한다: `mod="modmenu"`, `exclude="..."`.
3. **JS에서 직접 다루기: `uiux:screen`**
   - `foreignWidgets()`: `{id, mod, kind(button/checkbox/slider/edit/other), text(spans), tooltip, active, bounds}`
   - `press(id)`: `onPress`를 실행한다.
   - `on('foreign', …)`: 외래 위젯 목록이 바뀔 때 알린다.
   - 팩이 모드 버튼을 자기 스타일로 다시 그릴 수 있다.
4. **배치 위치가 없을 때의 정책**
   - manifest/config `foreignWidgets` 값으로 정한다.
     - `"overlay"`(기본): 원래 좌표 근처, 화면 가장자리 서랍에 표시한다.
     - `"vanilla"`: 외래 위젯이 있으면 대체하지 않고 바닐라 화면을 쓴다.
     - `"hide"`
   - 위젯이 하나라도 숨겨지면 로그와 `/uiux screens`에 경고를 남긴다.
5. **다른 모드의 화면 대체와 충돌**
   - 대체는 **정확한 바닐라 클래스**일 때만 한다. 서브클래스나 이미 다른 모드가 바꾼 화면은 기본으로 건드리지 않는다.
   - NeoForge는 `ScreenEvent.Opening`을 LOW 우선순위로 듣고, `newScreen`이 바닐라 클래스가 아니면 건너뛴다.
   - Fabric mixin도 같은 검사를 한다.
   - 팩이 `"replaces": {"class:com.example.FancyTitle": ...}`처럼 명시하면 그 화면을 대체할 수 있다.
6. **모드가 만든 화면과 메뉴도 대체 대상**
   - 알 수 없는 화면은 `class:<FQCN>` id를 자동으로 받는다.
   - 모드 메뉴는 `MenuType` 레지스트리 id로 `container/<modid:menu>`가 된다.
   - 슬롯은 범용으로 노출하므로 모드 컨테이너도 uiml로 그릴 수 있다.
   - 팩이 레이아웃을 주지 않은 메뉴는 바닐라 화면을 그대로 쓴다.
7. **HUD**
   - `uiux:hud.layers()`는 등록된 모든 레이어 id를 돌려준다(바닐라와 모드 모두. Fabric `HudElementRegistry`, NeoForge `GuiLayer` id).
   - `hide`는 이름을 지정한 레이어만 숨긴다. 모르는 모드 레이어는 기본으로 숨기지 않는다.
8. **진단 도구: `/uiux screens`**
   - 현재 화면 id, 클래스, 대체 여부, 외래 위젯 목록(모드별), 충돌 사유를 보여 준다.
   - 팩 제작자가 id와 필터 값을 확인하는 용도이다.

---

## 2. 모듈 목록 (R=READ, W=WRITE)

공통 규칙
- 값을 조회하는 함수는 동기 함수이고, 렌더 스레드에서 갱신하는 스냅샷을 읽는다.
- 무거운 작업(월드 목록, 핑, 팩 적용)은 `Promise`를 돌려준다.
- 변화는 `module.on('change', …)` 이벤트로 받는다.

| 모듈 | 등급 | 주요 API | 대상 화면 |
|---|---|---|---|
| `uiux:screen` | R | `back()`, `close()`, `open(ref)`(팩 uiml), `parent`, `id`(현재 대체 중인 바닐라 id), `setTitle`, `on('resize')`, `foreignWidgets()`, `press(id)`, `on('foreign')`(§1.1). 서버 팩은 `press`를 쓸 수 없다. | 공통 |
| `uiux:game` | W | `version`, `inWorld`, `isSingleplayer`, `isDemo`, `quit()`, `disconnect()`, `openVanilla(id)`, `pause()`, `openLink(url)`(바닐라 확인창), `openFolder('screenshots'…)` | 타이틀, 일시정지 |
| `uiux:text` | R | `translate(key, ...args)`, `format(component)` → spans, `stripFormatting`, `width(text)` | 공통 |
| `uiux:sound` | R | `play('ui.button.click', {volume, pitch})`, `click()` | 공통 |
| `uiux:player` | R | `health`, `food`, `xp`, `armor`, `effects[]`, `gamemode`, `name`, `uuid`, `skin`, `pos`; `on('change')`. 기존 `DataSources.java:22` 공급자를 재사용한다. | HUD, 인벤토리 |
| `uiux:item` | R | `stack` 핸들 → `{id,count,name(spans),tooltip(spans[]),damage,maxDamage,enchanted,rarity,components}`, `fromId(id)` | 인벤토리, 툴팁 |
| `uiux:inventory` | W | `menu` (`type`, `title`, `slots[]`, `data[]`), `carried`, `click(slot, button, mode)`, `quickMove`, `drag`, `drop`, `close()`; `on('slot'|'carried'|'data')` | 인벤토리, 상자, 화로, 제작대… |
| `uiux:options` | W | `list(category)` → `OptionInstance` 기술자(`type`: bool, range, enum, `value`, 표시 문구), `get/set(key)`, `save()`, `languages` / `setLanguage`, `resourcePacks` list / enable / apply(`Promise`) | 옵션 하위 화면들 |
| `uiux:keybinds` | W | `list()`(카테고리, 키, 기본값, 충돌), `set(id, key)`, `reset(id)`, `resetAll()`, `capture()`(`Promise`로 다음 키 입력) | 조작 설정 |
| `uiux:worlds` | W | `list()`(`Promise`: 이름, 폴더, 모드, 마지막 플레이, 아이콘 텍스처 id, 잠김/버전 경고), `play(id)`, `delete`, `rename`, `backup`, `create()` → 우선 바닐라 생성 화면으로 위임 | 월드 선택 |
| `uiux:servers` | W | `list()`, `add/edit/remove/move`, `ping(i)` → handle(`motd` spans, 플레이어 수, 지연, 아이콘), `lan()` 탐색 이벤트, `join(address)` | 멀티플레이 |
| `uiux:chat` | W | `history`, `on('message', spans)`, `send(text)`(명령은 기존 `CommandPolicy`와 같은 규칙), `suggest(partial)`(`Promise`: 명령 자동완성) | 채팅 |
| `uiux:hud` | R | `hide(layer)` / `show`(로컬 팩만), `bossbars`, `sidebar`(scoreboard), `title` / `actionbar` 이벤트, `tabList`, `hotbar` | HUD |
| `uiux:advancements` | R | `tabs()`, `tree(tab)`(노드: 아이콘, 제목, 설명, 프레임, 진행도, 좌표), `on('change')`; `stats()` | 발전과제, 통계 |
| `uiux:clipboard` | W | `read()`, `write(text)` | 공통 |

- 함수 단위 거부는 예외적으로 두 곳만 둔다. `uiux:hud.hide`와 `uiux:screen.press`이다. 둘 다 로컬 팩에서만 동작하고, 서버 팩이 부르면 그 함수만 거부한다.
- 각 모듈의 Java 구현은 `backend-mc26/.../modules/<Name>Module.java`에 둔다. MC 비의존 기술자 변환은 core에 두어 테스트할 수 있게 한다.

---

## 3. 단계별 진행
각 단계는 바닐라 화면 하나 이상을 내장 예시 팩 `better_uiux:vanilla`(기본은 꺼 둔 opt-in 테마)로 다시 만들어 검증한다.

1. **M0 모듈 시스템**: §0 전체. 테스트용 가짜 모듈로 require, 지연 attach, 거부, detach, rebuild를 확인한다.
2. **M1 공통 + 화면 대체**: `screen`, `game`, `text`, `sound` 모듈, 화면 가로채기, 부모/일시정지, 스프라이트. 예시는 **타이틀, 일시정지 화면**이다.
   - §1.1의 그림자 화면, `<mod-widgets>`, 충돌 검사, `/uiux screens`도 M1에 포함한다.
3. **M2 설정**: `options`, `keybinds`, `clipboard`. 예시는 **옵션, 비디오, 소리, 조작 설정**이다.
4. **M3 월드/서버**: `worlds`, `servers`, 리치 텍스트(MOTD). 예시는 **월드 선택, 멀티플레이**이다.
5. **M4 컨테이너**: `UiContainerScreen`(Slot 위치 동기화 + 바닐라 입력 위임), `<item-slot>`, `item`, `inventory`, `player`. 예시는 **플레이어 인벤토리, 상자, 화로**이다. 크리에이티브 인벤토리는 후순위이다.
6. **M5 HUD/채팅/발전과제**: HUD 레이어 숨김과 HUD 스크립트, `hud`, `chat`, `advancements`. 예시는 **HUD, 채팅, 발전과제 화면**이다.

---

## 4. 재사용할 기존 코드
- `ScriptDom.setRenderThread` / `RENDER_WAIT_MILLIS`(`ScriptDom.java:51-69`): 렌더 스레드 호출 패턴
- `CommandPolicy`(`core/.../script/CommandPolicy.java`): `chat.send`의 명령 검사와 속도 제한
- `DataSources`(`backend-mc26/.../DataSources.java:22`): `player` 스냅샷
- `PackFileSystem`(`script-graal/.../PackFileSystem.java`): 가상 lib 경로(안 B)
- `ScriptConsentClient.scriptsAllowed` / `ClientSync.java:306`: 서버 팩인지 판정
- `UiScreen.setCloseOverride`: 부모 복귀를 일반화
- 10-events.js `EventTarget`: 모듈 이벤트
- `McGfx` PiP(`McGfx.java:37`): 인벤토리 플레이어 모델(엔티티 렌더)

---

## 5. 검증
- **core 단위 테스트**: `ScriptModules`/`ModulePolicy`(서버 팩 + W → 거부), 외래 위젯 분류(바닐라 기준 목록과 비교).
- **모드 요소 gametest**: 테스트용 모드(`fabric/src/gametest`)로 다음을 확인한다.
  - 테스트 모드가 `AFTER_INIT`로 타이틀 화면에 버튼을 붙인다. 대체한 화면의 `<mod-widgets>`에 그 버튼이 나타나고, 클릭하면 `onPress`가 실행되는지 본다.
  - `afterRender` 오버레이가 그려지는지 본다.
  - 테스트 모드가 TitleScreen 서브클래스로 화면을 바꾸면, 우리 대체가 물러나는지 본다.
  - 모드 메뉴 타입이 레이아웃 없이 바닐라로 열리는지 본다.
  - `foreignWidgets="vanilla"` 정책이 동작하는지 본다.
- **script-graal 테스트**(`Harness.java` 확장)
  - 가짜 모듈로 다음을 확인한다: `require('uiux:fake')`가 처음 호출에서만 attach되는지, 중첩 팩 모듈에서도 같은 인스턴스를 받는지, 이벤트가 전달되는지, rebuild 후에도 유지되는지, Worker에서 오류가 나는지, 정의되지 않은 모듈이면 오류가 나는지.
  - `ScriptEscapeAttemptsTest`에 모듈 경로로 탈출하는 시도를 추가한다.
- **Fabric gametest**(`fabric/src/gametest/...`)
  - 타이틀 화면 대체가 열리는지 확인한다.
  - `options.set` 후 값이 반영되는지 확인한다.
  - 인벤토리를 대체한 상태에서 슬롯 클릭으로 아이템이 이동하는지 확인한다. 옮긴 Slot 좌표를 기준으로 `getHoveredSlot`이 맞는 슬롯을 찾는지도 확인한다.
  - 서버 팩에서 `require('uiux:options')`가 거부되는지 확인한다.
- **NeoForge**: `NeoSmoke`로 `ScreenEvent.Opening` 대체 경로를 확인한다.
- **수동**: `./gradlew :fabric:runClient`에서 `better_uiux:vanilla` 팩을 켜고 단계별 예시 화면을 하나씩 바닐라와 나란히 비교한다.

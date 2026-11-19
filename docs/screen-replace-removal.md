# 화면 대체 기능 제거 계획

2026-11-19 결정: 팩이 바닐라 화면(타이틀·옵션·일시 정지·인벤토리·상자·화로 …)을 대체하는 기능을 없앤다. 꼭 필요하지 않은데 크고(셰도 화면·바닐라 바인딩·컨테이너 화면만 2,000줄이 넘는다) 보안상 가장 위험한 항목들이 여기 몰려 있다([code-issues.md](code-issues.md) 8.1-1: 대체 팩은 `[scripting] enabled` 와 상관없이 스크립트를 켜고, `screen.vanillaValue` 로 아무 private 필드나 읽는다).

남는 것: 팩 화면(`/uiux open`, 단축키, API, `uiux:screen.open`), HUD, 인게임 에디터, 설정 화면, 오류 화면, 서버 UI 동기화, 스크립트 전반, MC 뷰어, 미디어, 다른 바닐라 화면을 **여는** 기능(`game.openScreen('minecraft:options')`, 아래 1-1).

아래 목록은 코드를 영역별로 나눠 읽고(호출하는 곳까지 따라감), 빠진 참조를 따로 한 번 더 찾고, "지워도 되는가" 를 반박하는 검사를 거쳐 만들었다. 줄 번호는 2026-11-19 기준이다. 경로에서 `mc26/…` 는 `backend-mc26/src/main/java/dev/magyul/betteruiux/mc26/`, `core/…` 는 `core/src/main/java/dev/magyul/betteruiux/core/` 이다.

## 1. 먼저 정할 것

추천을 앞에 적었다. 정해지면 이 절을 "결정" 으로 바꾼다.

1. **다른 바닐라 화면 열기는 남긴다(추천).** `game.screens()`·`game.openScreen('minecraft:options')` 는 팩 화면에서 바닐라 옵션 등을 여는 데 쓰이고 대체와 상관없다. `VanillaScreens` 는 id→생성 표(`BY_ID`, `entry(String)`, `openable()`, `create()`)만 남긴다.
   - `game.openVanilla` 는 **지운다**. 별칭으로 남기면 동작이 바뀐다: 지금 `openVanilla('packs:x')` 는 팩 화면 분기를 건너뛰어 `unknown_screen` 을 던지지만 `openScreen` 은 팩 화면을 연다.
   - `minecraft:chat` 줄(생성기 null)을 지우면 `openScreen('minecraft:chat')` 이 팩 id 로 넘어가 비동기로 "팩 화면 없음" 오류 화면이 뜬다. 지우려면 `GameModule` 이 `minecraft:` 이름공간을 바닐라 전용으로 다루게 한다.
2. **`uiux:inventory` 는 남긴다(추천).** `UiContainerScreen` 에 의존하지 않는다: `player.containerMenu` 를 읽고 `BuiltinModules.tick` 이 전역으로 돌리며, 일반 팩 화면(api_demo `player.uijs`, `ApiDemoClientGameTest`)에서 쓴다. 대체 화면 없이는 플레이어 인벤토리 메뉴 정보와 슬롯 클릭 정도라는 점만 문서에 적는다.
3. **`<player-model>` 은 남기고 `<item-slot>`·`<item-grid>`·`<mod-widgets>` 는 지운다(추천).** `player-model` 은 어느 화면·HUD 에서나 그려지는 일반 위젯이다(지금은 `vanilla/inventory.uiml` 만 씀). `ContainerWidgets` 가 없어지므로 새 클래스로 옮긴다. `item-slot`/`item-grid` 는 빈 틀만 그리고, 아이템은 `UiContainerScreen.slotPositions` 가 슬롯을 그 자리로 옮겨서 보였을 뿐이다.
4. **HUD 예제 `better_uiux:vanilla/hud` 는 남는 내장 팩으로 옮긴다(추천).** 유일한 `<hud hide="…">` 예제(`vanilla/hud.uiml` + `vanilla.uicss:113-116` 의 `.hud-stat`)이고 위키 [HUD](../wiki/HUD.md) "Turning a HUD on" 이 이름을 적는다. 옮기면 id 가 바뀌므로, 예전 `[hud] ids = "better_uiux:vanilla/hud"` 가 남은 설정은 code-issues 8.5-4(처음 실패한 HUD 를 매 프레임 다시 읽음)에 바로 걸린다. 8.5-4 를 같이 고치거나 옛 id 를 새 위치로 잇는다.
5. **설정 화면 "Screens & HUD" 탭은 "HUD" 로 바꾼다(추천).** `hud.ids` 하나만 남는다. 키 `better_uiux.config.tab.screens` 를 `…tab.hud` 로 바꾸거나 `hud.ids` 를 General 탭으로 옮긴다.
6. **남은 사용자 데이터는 한 번 경고한다(추천).** `config.toml` 의 `[screens]`, `-Dbetteruiux.screens.*`, 팩 `manifest.json` 의 `replaces`/`foreignWidgets`, UIML 의 `vanilla*` 속성·`use="vanilla"`. 자바는 모르는 키를 조용히 무시하고(`UI-Packs` "알 수 없는 키는 무시"), VS Code 는 `manifest-unknown-key` 로 표시하게 된다. 로그에 "화면 대체 기능은 제거됨" 을 한 번 남기면 옛 팩 작성자가 덜 헤맨다.
7. **`/uiux screens` 명령은 지운다(추천).** 남기려면 `VanillaScreens.id(Screen)`·`containerId()` 를 같이 남기거나 클래스 이름만 보여야 한다.
8. 스크립트 함수: `game.splash()` 는 남긴다(셰도 분기만 빠지고 `splashManager` 로 동작, 타이틀 같은 팩 화면용). `chat.draft()` 는 지운다(대체된 채팅에서만 값이 있었다). `screen.info().replaces`·`screen.replaces` 는 지운다. `game.resume()` 은 남긴다(일반 기능, 단 8.5-2 남은 부분).
9. `UiHostScreen` 은 줄여서 남긴다(추천, 변경이 작다). 구현은 `UiScreen` 하나만 남으므로 나중에 합쳐도 된다.
10. 믹스인이 둘 다 대체용이라(아래 2절) 믹스인 설정 파일과 등록 줄도 지운다.

## 2. 통째로 지울 것

| 파일 | 내용 |
|---|---|
| `mc26/…/screen/ScreenReplacer.java` | 가로채기·만들기, `/uiux screens`, `openWithoutReplacing`/`BYPASS`, `[screens]` 읽기, 기본 팩 `better_uiux:vanilla`. 189-191행이 `[scripting] enabled` 를 무시한다 |
| `mc26/…/screen/ShadowScreen.java` | 원래 화면을 몰래 띄우는 셰도, 다른 모드 위젯 분류·누르기 |
| `mc26/…/screen/VanillaBinding.java` | `vanilla="…"`, `vanilla-message/-field/-paint/-render/-handle/-icon/-left/-top/-same/-scale` …(915줄). 리플렉션 `path()` 포함 |
| `mc26/…/screen/UiContainerScreen.java` | 컨테이너 대체 화면(슬롯 옮기기, `vanilla-slots`, 레시피 책 연결) |
| `mc26/…/screen/ScreenHooks.java`, `fabric/…/FabricScreenHooks.java` | 셰도 화면에 모드 이벤트를 쏘는 로더 다리 |
| `fabric/…/mixin/GuiScreenMixin.java` | `Gui.setScreen` 가로채기 |
| `fabric/…/mixin/ChatComponentMixin.java`, `neoforge/…/mixin/ChatComponentMixin.java` | 대체된 채팅 화면일 때만 `isChatFocused` 를 참으로 |
| `fabric/src/main/resources/better_uiux.mixins.json`, `neoforge/src/main/resources/better_uiux.neoforge.mixins.json` | 믹스인이 없어지면 빈 설정 |
| `mc26/…/widget/ModWidgetsWidget.java` | `<mod-widgets>` |
| `backend-mc26/src/main/resources/uiux/vanilla/` | 내장 대체 팩(타이틀·옵션·인벤토리·채팅 …). **`hud.uiml` 과 `.hud-stat` 규칙은 먼저 옮긴다**(1-4) |
| `fabric/src/gametest/…/ScreenReplaceClientGameTest.java` | 대체 GameTest(750줄). **남는 기능 검사 세 개를 먼저 옮긴다**(5절) |
| `docs/screen-replace.md` | 옛 사용자 문서 |
| `wiki/Replacing-Vanilla-Screens.md`, `wiki/ko/Replacing-Vanilla-Screens-ko.md` | 위키 페이지(6절) |

## 3. 고칠 것(남는 기능과 섞인 코드)

### 화면·로더
- `mc26/…/screen/UiScreen.java` — 클래스는 남는다(일반 팩 화면). 뺄 것: `shadow` 필드·`attachShadow`·`shadow()`·`replacedScreenId()`(136-149), `bind()` 의 셰도 다시 묶기(166-169), `repositionElements` 의 `shadow.init`(216), `tick` 의 `shadow.tick`(225), `added()`·`removed()` 의 셰도 블록(241-244, 252-255), `blurClashLogged` 와 `use=vanilla` 배경 분기(406, 411-425; 파노라마·`paintBackground` 경로 426-428 은 남김), 그리기의 바인딩·오버레이 호출(451-462), 입력 전달(`keyPressed` 519-520, `keyReleased` 537-538, `charTyped` 551-552, `mouseClicked` 568-573, `mouseReleased` 584-589, `mouseDragged` 599-600, `mouseScrolled` 608-609), `vanillaPressed`·`vanillaInput()`(`<screen vanilla-input>`, 525-532), `onClose`·`shouldCloseOnEsc` 의 셰도 분기(629, 636), `isPauseScreen` 의 셰도 대체값(644 → `return false`, 639 주석). `added()` javadoc(235)의 대체 문구.
- `mc26/…/screen/UiHostScreen.java` — `replacedScreenId()`(16), `shadow()`(18) 삭제, javadoc 7·22행 정리.
- `mc26/…/screen/VanillaScreens.java` — 1-1 대로 id→생성 표만 남기고 `Entry.vanillaKeys`, `BY_CLASS`, `id(Screen)`(87-93), `containerId()`(100-116), `entry(Screen)`(118) 삭제. `minecraft:chat` 줄(64)은 1-1 참고.
- `mc26/…/screen/package-info.java` — 설명을 `UiScreen`·`UiErrorScreen`·`DevErrors` 로.
- `fabric/…/BetterUiuxFabricClient.java` — `ScreenHooks.install`·`shadow_snapshot` 단계(52-57)와 `/uiux screens`(88-89) 삭제. `fabric.mod.json:14` `"mixins"` 줄 삭제.
- `neoforge/…/BetterUiuxNeoForgeClient.java` — `ScreenEvent.Opening`·`Init.Post` 리스너와 익명 `ScreenHooks.Impl`(51-66), `/uiux screens`(102-103) 삭제. `META-INF/neoforge.mods.toml:27-28` `[[mixins]]` 삭제.
- `mc26/UiApi.java` — `ScreenReplacer.init`(89), `<mod-widgets>` 등록(86), `ContainerWidgets.register` 정리(88), `reloadPacks()` 의 `ScreenReplacer.clearReported()`(144), import(8, 15, 16). 대체 전용 공개 Java API 는 없다.
- `mc26/config/ConfigScreen.java` — `[screens]` 필드 세 개(51-53), `better_uiux:config_screens` 동작(82), `fill` 의 `syncScreens`(131), `syncScreens()`(134-146), `value()` 의 `screens.enabled` 특례(149).

### 스크립트 모듈·타입
- `mc26/…/script/module/ScreenModule.java` — `foreignWidgets`·`press`·`vanilla`·`vanillaValue` 와 이벤트 `foreign`·`vanilla`(FUNCTIONS 26, 래퍼 55-67, 연결 83-89, `foreignList` 93-112, case 170-193), `press` 때문에 있던 `access(String)` 덮어쓰기(34; 지우면 모듈 전체가 READ), `info.replaces`(137, 래퍼 42·46), import(5), javadoc 19-22. 래퍼 주석(42)에 빠진 `open` 도 이때 넣는다(code-issues 7).
- `mc26/…/script/module/GameModule.java` — `openVanilla`(FUNCTIONS 28, 래퍼 51-52, 123·132행의 `vanilla` 깃발과 `openWithoutReplacing`), `splashText` 의 셰도 분기(77-89; `splashManager` 대체는 남김)와 그 javadoc(74), import(5). 래퍼 주석(43)의 빠진 `versionText` 도 이때(code-issues 7).
- `mc26/…/script/module/ChatModule.java` — `draft`(FUNCTIONS 30, 래퍼 52-53, case 133-146)와 import(5). 나머지(history/sent/send/suggest, `message`)는 남는다.
- `mc26/…/script/module/OptionsModule.java:61`, `options.d.ts:106` — "대체된 옵션 화면은 닫을 때 바닐라처럼 저장" 문구만 뺀다.
- 타입: `backend-mc26/src/main/resources/assets/better_uiux/types/modules/screen.d.ts`(`ScreenInfo.replaces`, `ForeignWidget`, `VanillaWidget`, `VanillaEntry`, `VanillaDescription`, `VanillaValue`, 함수·이벤트), `game.d.ts`(`openVanilla` 46-47, 20·34·37·40-43행 문구), `chat.d.ts`(`draft` 40-41). `vscode/types/` 는 gitignore 된 빌드 산출물이라 확장을 낼 때 `npm run types` 로 다시 만든다.

### 코어·위젯
- `mc26/…/widget/ContainerWidgets.java` — `item-slot`·`item-grid`(등록 23-24, 클래스 47-79) 삭제, `player-model`(81-97)은 새 클래스로(1-3). `widget/package-info.java`·`TagSpecs.java:18`·`UiApi.java:86-88` 주석.
- `core/…/doc/TagSpecs.java` — `mod-widgets`/`item-slot`/`item-grid` 정의(118-122) 삭제(`player-model` 123 은 남김), `alwaysAllowed()` 의 `vanilla` 접두어 허용(48-51) 삭제. `vanilla*` 속성은 모두 이 규칙으로만 통과하므로, 지우면 옛 팩에 "모르는 속성" 경고가 난다(1-6).
- `docs/schema/uiml.xsd` — 손으로 고치지 않고 `./gradlew :core:generateUimlSchema` 로 다시 만든다.
- `core/…/render/ScreenBackground.java` — `vanilla` 토큰(85-87), `vanillaAt` 필드·접근자(40-57), javadoc(15-16), `none_mixed` 검사(99). **주의**: 범위 `paint(…, from, to)` 오버로드(121-132)는 바로 지우면 안 된다. 모든 화면·HUD 가 쓰는 5인자 `paint()`(119)가 그것을 `(0, size)` 로 부른다. 반복문을 5인자 쪽으로 옮긴 뒤 지운다. `UiDocument.paintBackground(UiGfx, Runnable)`(1370)는 호출하는 곳이 없어지므로 삭제.
- `core/…/doc/source/PackManifest.java` — `replaces`·`foreignWidgets` 구성 요소(26), `SCREEN_ID`(28-29), `FOREIGN_POLICIES`(30-31), 파싱(57-61), `replaces()`(66-88), javadoc(19-20). `hud`·`styles`·`dependencies` 등은 남는다.
- `core/…/doc/source/UiPacks.java` — `Replacement` 와 `replacement()`(311-337, `*` 와일드카드·서버 팩 건너뛰기 포함).
- `core/…/doc/UiExpander.java:405` 주석과 `ComponentTest.java:55,63`, 위키 `UIML-Reference` "Slots" 예제 — 규칙은 그대로, 예로 든 `<item-slot slot="0">` 만 다른 태그로.

## 4. 리소스·설정·번역

- `core/…/doc/UiConfig.java` — `DEFAULT_TEXT` 의 `[screens]` 블록(57-65). code-issues 4(기본 파일에 없는 섹션)와 한 번에 고친다.
- `backend-mc26/src/main/resources/uiux/config/index.uiml` — "Screens & HUD" 탭의 22-31행(`screens-enabled`, `screens-warning`, `screens-packs`, `screens-foreignWidgets`) 삭제, `hud-ids`(32-33)는 남김(1-5). `config/assets/css/main.uicss:9-10` `.warn` 규칙 삭제.
- `backend-mc26/src/main/resources/uiux/api_demo/assets/js/screen.uijs` — 1행 문구, 13-15행(`screen.replaces`, `vanilla()`, `foreignWidgets()`) 삭제. `game.uijs` — 12행 주석, 13행 `openVanilla` 버튼 삭제. `player.uijs`(4, 36-54, `uiux:inventory`)는 남김.
- 번역(`core/src/main/resources/assets/better_uiux/lang/en_us.json`, `ko_kr.json` 같이): `better_uiux.screens.cmd.*` 5개, `better_uiux.config.screens.*` 11개, `better_uiux.vanilla.pack.*` 2개 삭제(파일마다 약 21개). `better_uiux.config.tab.screens` 는 1-5 에 따라. `script.module.inventory.*`·`script.module.game.unknown_screen` 은 1-1·1-2 대로 남기면 그대로.
- VS Code: `vscode/packdata.js`(`MANIFEST_KEYS` 의 `replaces`·`foreignWidgets` 8행, `FOREIGN` 9, `SCREEN_ID` 10, 검사 136-141·147-149, `manifestFiles` 165), `vscode/packfiles.js:6` 주석, `vscode/README.md:22`, `vscode/test/unit.js:133-152` 기대값.
- access widener·access transformer 는 없다.

## 5. 테스트

`ScreenReplaceClientGameTest` 를 지우기 전에 **남는 기능의 유일한 검사 세 개를 다른 테스트로 옮긴다**.
1. HUD 레이어 숨기기(`hudChatAdvancements` 510-519: `[hud] ids` + `HudLayers.hidden` 켜고 끄기). 옮긴 HUD 예제(1-4)로 새 `HudClientGameTest` 등에.
2. 자식 화면에 갔다 돌아오면 스크립트가 다시 붙는지(`childScreenReturnsAndScriptsReattach` 143-153). `UiScreen.removed()`/`added()` 를 덮는 유일한 GameTest다(`ApiDemoClientGameTest` 는 `screen.open(` 을 건너뜀). 남는 팩으로 다시 만든다. code-issues 8.5-5 를 고칠 때도 이 테스트가 필요하다.
3. `{t:키}` 가 게임 언어표로 넘어가는지(`titleIsReplaced` 89-90, `menu.singleplayer`)와 `game.info.versionText` 가 실제로 채워지는지(85). 위키 [Translations](../wiki/Translations.md) 가 적은 동작이다.

그 밖에:
- `fabric/src/gametest/resources/fabric.mod.json:17` 진입점 삭제.
- `ConfigScreenClientGameTest` — `fillsAndSaves` 의 screens 검사(60-61, 76), `legacyPacksMeanEnabled`(45, 79-95; `syncScreens` 사용) 삭제.
- `ApiDemoClientGameTest:29` `SKIP` 의 `game.openVanilla(` 삭제.
- `core/src/test/…/UiValidatorTest.java:64, 154`(`vanilla` 접두어), `core/src/test/…/render/ScreenBackgroundTest.java:38-50`(`panoramaAndVanillaAddNoLayers`).
- 그대로 두는 것: `UimlSchemaTest`(스키마를 다시 만들면 통과), `gt_modpack` 테스트 팩(`replaces` 없음), `EditorBlankTest`·`EditorFileMenuTest`·`SyncIntegrationTest`·`ScriptModulesTest`.

## 6. 문서

### 위키(영어·한국어 같이)
- 삭제: `Replacing-Vanilla-Screens`.
- 고칠 절: `_Sidebar`(Guides), `Home` "What it does"(대체, item slots), `Installation` "Config file"(`[screens] enabled` 예), `Quick-Start` "Commands"(`/uiux screens`)·"Next steps", `UI-Packs` "manifest.json"(`replaces`/`foreignWidgets`), `HUD` "Turning a HUD on"(예제 id, 1-4), `Scripting` "Turning it on"(대체 팩은 스크립트가 늘 켜짐), `Error-Overlay` "Screens that fail to open", `Java-API` "Documents", `Configuration`("Opening the config screen" 탭 이름, "Saving", "Locking values for modpacks" 의 `-Dbetteruiux.screens.foreignwidgets` 예 → 남는 키로, `[screens]` 절 삭제), `FAQ`(대체 관련 문답 셋 → "바닐라 화면을 바꿀 수 있나요? 없앤 기능" 하나로), `Known-Limitations`("Loader differences" 줄, "Replacing vanilla screens" 절, 컨테이너 F8), `Troubleshooting`("Where to look first" 의 `/uiux screens`, "A replaced vanilla screen stays vanilla" 절, F8 절의 컨테이너 문장), `Script-Modules`("Module list", "Shared types", `uiux:screen`, `uiux:game`, `uiux:inventory` 의 `<item-slot>` 문장, `uiux:chat` 의 `draft`), `UIML-Reference`("Files and root tags", "Root attributes" 의 `use="vanilla"`·`vanilla-input`, "Common attributes" 의 `vanilla*`, "Slots" 예), `Built-in-Tags`("Replaced and container screens" 절 삭제, `player-model` 은 일반 위젯 쪽으로), `VS-Code-Extension` "`manifest.json`".
- 그대로: `In-Game-Editor`, `Images-Video-Audio`, `MC-Viewer`, `Server-Sync`, `Translations`, `UICSS-Reference`.
- **게시 스크립트 주의**: 위키 저장소에 덮어쓰기만 하면 지운 페이지가 남는다. `scripts/publish-wiki.sh` 는 `wiki/` 에 없는 페이지를 지우는 거울 방식으로 만든다([wiki-plan.md](wiki-plan.md) W5).

### 저장소 문서
- `README.md:11` 기능 목록.
- 옛 사용자 문서(W5 에서 지울 예정): `docs/config.md:20`, `docs/error-overlay.md:69`, `docs/uiml-reference.md:21`, `docs/widgets.md:28-29, 80`, `docs/hud-and-images.md`, `docs/script-modules.md`. 지우기 전이면 손대지 않아도 된다.
- 계획 문서는 날짜를 단 "제거됨" 기록만 남긴다: `docs/script-modules-plan.md`(제목, 진행 현황 M1/M4/M6, 확정 결정, "1. Java 기반(화면 대체용)", 103-109, 298-299), `docs/error-overlay-plan.md`, `docs/uiml-plan.md:54,100,264`, `docs/editor-code-plan.md:251,258`, `docs/media-audio-plan.md`, `docs/wiki-plan.md:99,111`.
- [code-issues.md](code-issues.md) — 7절.

## 7. code-issues.md 에 미치는 영향

| 결과 | 항목 |
|---|---|
| 제거로 사라짐 | 2.4(크리에이티브), 5 의 컨테이너 화면 F8, 8.1-1(`vanillaValue` 리플렉션), 8.5-1·3·6·7·8·11, 4 의 `screens.foreignWidgets` 반쪽 |
| 일부만 남음 | 8.0 표 1·6행, 8.5-2(`screen.close()` 쪽은 사라지고 HUD 스크립트의 `game.resume()` 이 상자·화로를 `player.closeContainer()` 없이 닫는 경우만 남음), 8.5-9(셰도 문구만 빠짐), 8.2 "괜찮았던 것" 의 "서버 팩의 바닐라 화면 금지"(HUD 쪽만 남음), 8.7-8("옵션 화면을 대체한 경우" 괄호만 빠짐) |
| 그대로 | 나머지 모두. 특히 8.1-3(`poster`)은 대체와 상관없이 남는 보안 항목이다(모든 로컬 팩 화면·HUD·동의한 서버 화면에서 닿음). 8.1-5 는 `press` 가 빠져 `uiux:screen` 전체가 READ 가 되면서 `game.openScreen`(WRITE)과의 비대칭이 더 분명해진다 |
| 문구만 | 4 의 JVM 키 예(위키 `-Dbetteruiux.screens.foreignwidgets`), 5.5 의 `UiWidgets.register` 예(`item-slot` → `player-model`), 7 의 래퍼 주석(같은 편집에서 고침) |

덤으로 고쳐지는 것: `TypesWriter.java:38`, `BetterUiuxFabricClient.java:61`, `BetterUiuxNeoForgeClient.java:70`, `NeoSmoke.java:33`, `NeoMediaSmoke.java:39`, `GameBridge.java:51` 은 `mc.gui.screen() instanceof TitleScreen` 을 기다린다. 타이틀이 대체돼 있으면 월드에 들어갈 때까지 타입 정의를 안 쓰고, 개발용 자동 열기·스모크 테스트가 시작되지 않고, 브리지가 기다렸다. 대체가 없어지면 코드 변경 없이 풀린다.

## 8. 순서

1. 1절 결정.
2. 옮기기: HUD 예제(1-4), `player-model` 새 클래스(1-3), GameTest 세 개(5절). 이 단계에서 GameTest 가 통과하는지 본다.
3. 지우기: 2절 파일, 3·4절 편집, 테스트 정리. 한 커밋으로(호출하는 곳이 모두 같이 바뀌어야 빌드된다).
4. 다시 만들기: `./gradlew :core:generateUimlSchema`(XSD), 타입 스냅숏(`:core:baselineTypes` 가 있으면), `npm run types`(확장을 낼 때).
5. 검사: `./gradlew build`(단위 테스트), Fabric GameTest(전체 약 8분, 마지막에 한 번), NeoForge 실행 확인, `grep -ri "vanilla\|ScreenReplacer\|ShadowScreen\|replaces\|foreignWidgets"` 로 남은 것 확인.
6. 문서: 위키(6절)·code-issues(7절)·계획 문서 기록.

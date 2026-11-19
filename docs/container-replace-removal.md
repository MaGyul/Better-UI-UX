# 컨테이너 화면 대체 제거 계획

2026-11-19 결정:
- **메뉴 화면 대체는 남긴다.** 타이틀, 옵션과 그 하위 화면, 일시 정지, 월드·서버 선택, 채팅, 발전과제 등 슬롯이 없는 화면이다. 모드팩이 기본 화면을 바꾸는 데 쓴다.
- **컨테이너 화면 대체만 없앤다.** 인벤토리, 크리에이티브, 상자, 화로, 제작대, 모루, 모드 컨테이너처럼 슬롯이 있는 화면이다.

2026-11-20:
- 1-1 은 `MenuAccess`, 6-4 는 C 로 정했다.
- 컨테이너 태그(`<item-slot>`·`<item-grid>`·`<player-model>`)는 지우지 않는다. 화면 대체가 아닌 UI 에서도 쓸 수 있게, 플레이어 자신의 `Inventory` 를 그리는 일반 태그로 뜻을 바꾼다. 설계는 9절이고 세부는 9.14 에서 정한다.

같은 날 처음에는 대체 기능 전체를 없애기로 했다가 범위를 좁혔다. 버그 대부분이 컨테이너 쪽에 몰려 있었다: 크리에이티브, 남는 슬롯 위치, 서버에 알리지 않는 닫기, 입력칸, 핫리로드, F8. 한편 메뉴 대체가 남으므로 그 보안 문제는 따로 고쳐야 한다(6절).

이 목록은 다음 단계를 거쳐 만들었다.
1. 코드를 컨테이너 전용과 메뉴 대체·다른 기능이 쓰는 것으로 나눴다(호출하는 곳까지 따라감).
2. 그 구분을 반박하는 검사를 따로 돌렸다.
3. code-issues 를 새 범위로 다시 분류했다.

줄 번호는 2026-11-19 기준이다. 경로에서 `mc26/…` 는 `backend-mc26/src/main/java/dev/magyul/betteruiux/mc26/`, `core/…` 는 `core/src/main/java/dev/magyul/betteruiux/core/` 이다.

## 1. 먼저 정할 것

추천을 앞에 적었다. 정해지면 "결정" 으로 바꾼다.

1. **결정(2026-11-20): `MenuAccess` 로 막는다.** (다른 안은 `AbstractContainerScreen` 이었다.)
   - 서버 메뉴 위에서 도는 화면이 모두 `AbstractContainerScreen` 은 아니다. 바닐라 `LecternScreen` 은 `BookViewScreen` 을 상속하면서 `MenuAccess<LecternMenu>` 를 구현한다. 모드는 `MenuScreens.register` 로 `Screen & MenuAccess<M>` 이면 무엇이든 등록할 수 있다.
   - 이런 화면은 `VanillaScreens` 표에 없어 `class:` id 를 받으므로, 팩이 지금도 대체할 수 있다. 대체되면 살아 있는 메뉴 위의 일반 `UiScreen` 이 되고, `screen.close()` 가 `closeContainer()` 를 건너뛴다.
   - 26.3 클라이언트 jar 에서 `AbstractContainerScreen` 밖의 `MenuAccess` 구현은 `LecternScreen` 하나다.
2. **`vanilla-scale` 은 지운다(추천).**
   - 코드(`VanillaBinding.java:609-619`)는 일반적이지만 쓰는 곳은 `chest.uiml:7-8`, `furnace.uiml:9,13` 과 컨테이너 문서뿐이다.
   - 남기면 위키 `Replacing-Vanilla-Screens.md:279` 를 "Inside a bound element" 표로 옮긴다.
3. **결정(2026-11-20): `<item-slot>`·`<item-grid>`·`<player-model>` 을 남긴다(9절).**
   - 처음 안은 `<player-model>` 만 남기고 나머지 둘을 지우는 것이었다. 사용자가 화면 대체가 아닌 UI 에서도 쓰게 살리기를 원해 바꿨다.
   - 뜻은 "열린 메뉴의 슬롯 자리" 에서 "플레이어 `Inventory` 표시" 로 바뀐다. 컨테이너 제거 커밋에서는 javadoc 만 고치고, 실제 스택 그리기는 다음 커밋(9절 1단계)에서 한다.
   - api_demo player 페이지에 세 태그 예제를 넣는다. `ContainerWidgets` 는 `InventoryWidgets` 로 이름을 바꾼다(9.14-6, 추천).
4. **옛 컨테이너 팩에 알린다(추천).**
   - 이 경우들을 경고한다: `PackManifest` 의 `replaces` 에 컨테이너 키(`minecraft:inventory`, `*:container/*`, 컨테이너 클래스를 가리키는 `class:`)가 있을 때, `vanilla-slots`·`container-area`·`vanilla-scale` 을 쓸 때.
   - `/uiux screens` 결과에는 "container: not replaced" 를 보인다. VS Code 진단도 맞춘다.
   - 알리지 않으면 옛 팩이 조용히 바닐라로 남는다.
5. `SCREEN_ID`(`core/…/doc/source/PackManifest.java:28-29`, `vscode/packdata.js:10`)는 그대로 둔다(추천). `/` 를 쓰던 것은 `<ns>:container/<menu>` 뿐이었지만, 4번의 경고로 충분하다.
6. 옛 사용자 문서(`docs/screen-replace.md`, `widgets.md`, `uiml-reference.md`, `script-modules.md`)는 W5 에서 지울 예정이므로 고치지 않는다(추천).

## 2. 코드

### 막기(핵심)
- `mc26/…/screen/ScreenReplacer.java`
  - `intercept()` 에서 `BYPASS` 블록(127-130) 뒤, 설정 읽기·`build()`(131-143) 앞에 형식 검사를 넣는다. 예: `if (next instanceof MenuAccess<?>) { last = new Last(VanillaScreens.id(next), next.getClass().getName(), "container: not replaced"); return next; }`.
  - **id 가 아니라 형식으로 막아야 한다.** `UiPacks.replacement` 는 키를 정확히 맞추고(`UiPacks.java:333`) `SCREEN_ID` 는 `class:<이름>` 을 받는다. 그래서 id 로만 막으면 `class:…CreativeModeInventoryScreen` 이나 `class:…InventoryScreen` 으로 다시 닿는다.
  - 형식 검사가 `build()` 보다 먼저 돌아야 `ShadowScreen.init`(174-178)이 크리에이티브에서 `InventoryScreen.init()` 을 부르지 않는다(code-issues 2.4 의 두 번째 경로). NeoForge 의 `Opening` 이벤트 안에서 일어나던 `removed()` 누락도 같이 사라진다.
  - `build()` 의 `UiContainerScreen` 분기(192-198)를 지운다.
  - javadoc(26-35)에 "컨테이너 화면은 대체하지 않는다" 를 적는다.
  - 나머지는 메뉴 대체가 쓰므로 남긴다: `init`, `earlyPostInit`, `/uiux screens`, `openWithoutReplacing`/`BYPASS`, `[screens]` 읽기, 다른 모드 위젯 정책, `[scripting]` 덮어쓰기(189-191, 단 6-4 에서 고침).
- `mc26/…/screen/UiContainerScreen.java` — 파일 전체(559줄)를 지운다. 들어 있는 것: 슬롯 옮기기, `vanilla-slots`, `container-area`, 레시피 책·상태 효과 연결, `origin()`. 쓰는 도우미(`KeybindsModule.capture`, `ScreenModule.resized`, `DevErrors`, `MediaPlayers.release`, `McUiKeys`)는 `UiScreen` 도 써서 남는다.

### 정리
- `mc26/…/screen/ShadowScreen.java` — `container` 필드와 javadoc(74-78), 대입(84), `tick()`·`added()`·`removed()` 의 `if (!container)`(211, 216, 219)를 지운다. 나머지는 메뉴 대체가 쓴다.
- `mc26/…/screen/VanillaBinding.java`
  - `applyScreen` 의 컨테이너 분기(588-592)를 지운다. `UiContainerScreen.origin` 과 `imageWidth/imageHeight` 를 쓰는 곳이고, `UiContainerScreen` 에 대한 유일한 컴파일 의존이다.
  - javadoc 52-53, 64(화로·상자 예), 65(컨테이너 제목 예 → 발전과제 `leftPos`)를 고친다.
  - 1-2 에 따라 `vanilla-scale`(609-619)을 지운다.
  - `path()`·`describe()`·`vanilla-field/-left/-top/-same/-paint` 는 남는다(6-1 에서 막음).
- `mc26/…/screen/VanillaScreens.java`
  - `containerId()`(95-116)와 `id()` 안의 사용(91-92)을 지운다. `id()` 는 `e != null ? e.id() : "class:" + name` 이 된다.
  - javadoc 은 86행과 클래스 설명 15-16행("`class:…` 로 명시하면 대체할 수 있다" → 컨테이너는 빼고)을 고친다.
- `mc26/…/screen/UiHostScreen.java:7`, `mc26/…/screen/package-info.java` — javadoc 의 `UiContainerScreen` 을 뺀다.
- `mc26/…/widget/ContainerWidgets.java` — 이 커밋에서는 javadoc 의 `{@link UiContainerScreen}`(11)과 컨테이너 설명(10-17)만 고친다. 등록(23-25)과 위젯 세 개는 남긴다(1-3). 실제 스택 그리기와 이름 바꾸기는 9절 1단계(다음 커밋)에서 하고, `widget/package-info.java` 문구도 그때 고친다.
- `core/…/doc/TagSpecs.java` — `item-slot`·`item-grid`·`player-model` 정의(120-123)와 18행 주석은 그대로 둔다(9절 2단계에서 `interactive` 를 더한다). `mod-widgets`, `alwaysAllowed()` 의 `vanilla` 접두어 허용(50)도 메뉴 화면이 쓰므로 남긴다.
- `docs/schema/uiml.xsd` — 이 커밋에서는 TagSpecs 가 바뀌지 않으므로 다시 만들 필요가 없다(`vanilla-slots`·`container-area` 는 TagSpecs 에 없다). 9절 2단계에서 `./gradlew :core:generateUimlSchema` 로 다시 만든다(손으로 고치지 않음).
- `mc26/UiApi.java:15, 88` — 세 태그 등록은 그대로 둔다. 주석 "(컨테이너 화면)" 은 9절 1단계에서 "(플레이어 인벤토리)" 로 고친다.
- `mc26/…/script/module/InventoryModule.java:20-24, 62` 등 주석과 api_demo `player.uijs:36-48`.
  - "팩 화면을 연 동안의 메뉴는 플레이어 인벤토리" 는 보장되지 않는다. 바닐라 컨테이너 위에 팩 화면을 열면 `AbstractContainerScreen.removed()` 는 `menu.removed()` 만 부르고 `player.containerMenu` 는 그대로다.
  - 21-23행의 "슬롯 클릭은 바닐라가 처리한다(`<item-slot>`)" 문장도 고친다.
  - 모듈은 남긴다. `player.containerMenu` 를 읽고 `BuiltinModules.tick` 으로 전역에서 돈다. 반면 새 태그는 `player.getInventory()` 를 읽는다(9.2).
  - `player.uijs` 의 손으로 만든 `<item>` 핫바는 9절 1단계에서 `<item-grid from="0" count="9">` 로 바꾼다(9.10).
- 남기는 것(메뉴 대체가 씀): `UiScreen`, `ScreenHooks`/`FabricScreenHooks`, 믹스인 둘(`GuiScreenMixin` 은 Fabric 의 유일한 가로채기, `ChatComponentMixin` 은 대체된 채팅), `ModWidgetsWidget`, `ScreenModule`·`GameModule`·`ChatModule` 의 대체 함수, `ConfigScreen` 의 `[screens]`, `PackManifest`·`UiPacks` 의 `replaces`.

## 3. 리소스

- `backend-mc26/src/main/resources/uiux/vanilla/manifest.json` — 컨테이너 항목 10개(23-32: `minecraft:inventory`, `minecraft:container/generic_9x1`…`9x6`, `furnace`, `blast_furnace`, `smoker`)를 지운다. 메뉴 항목 15개는 남긴다.
- `vanilla/inventory.uiml`, `vanilla/chest.uiml`, `vanilla/furnace.uiml` 을 지운다. 그림은 바닐라 텍스처라 팩에 따로 든 파일은 없다.
- `vanilla/assets/css/vanilla.uicss` — 컨테이너 블록(96-111: `.gui > *`, `.mc-label`, `.chest-top/-bottom`, `.inv-bg`, `.inv-player`, `.lit*`, `.burn*` …)을 지운다. 쓰지 않는 규칙 `.mc-btn.quarter`, `.dim`, `.section`(91-94), `.mc-btn.half`(4), `.corner`(24)도 같이 정리한다.
- 메뉴 화면 파일, `hud.uiml`(HUD 예제, 팩이 남으므로 그대로), `assets/js/*.uijs` 는 그대로 둔다. 컨테이너 코드가 없다.
- 번역: 컨테이너 전용 키는 없다.
- VS Code(`packdata.js` 등): 바꿀 것 없음. 1-4 의 진단을 넣는다면 여기서.

## 4. 테스트

- `fabric/src/gametest/…/ScreenReplaceClientGameTest.java` — 다음을 지운다: `containers()`(386-467), `containerMatchesVanilla`(469-484), `vanillaContainerScreenshot`(486-499), 366행 호출, `guiTitle`(507), `replacedAny`(576-579), `slotCenter`(582-589), `doc()` 의 컨테이너 분기(643).
- **막기 검사를 새로 넣는다.** 형식 검사가 2.4 를 닫는다는 것은 코드만 읽고 낸 결론이다.
  - `gt_screens` 매니페스트의 `replaces` 에 `minecraft:inventory`, `class:net.minecraft.client.gui.screens.inventory.InventoryScreen`, 크리에이티브 클래스, `LecternScreen`(1-1 의 `MenuAccess`)을 넣는다.
  - `pauseIsReplaced` 가 만드는 월드에서 인벤토리를 연다.
  - 화면이 바닐라 클래스로 남는지, `ScreenReplacer.last()` 가 막기 결과를 보이는지 확인한다.
  - 기존 `subclassIsLeftAlone`(325-329)과 같은 방식으로 쓴다.
- 그대로 둔다: `ComponentTest.java:55,63` 과 위키 `UIML-Reference` "Slots" 의 `<item-slot slot="0">`(태그가 남고 `slot` 은 INT 그대로), `ConfigScreenClientGameTest`(`[screens]` 남음), 나머지.
- `ApiDemoClientGameTest` 는 이 커밋에서는 그대로다(`openVanilla` 남음). 9절 1단계에서 player 페이지에 세 태그가 들어가면 그 페이지의 경고 0 검사(:85-86)가 새 위젯을 덮는다.
- 새 `InventoryWidgetsClientGameTest`(9.11)는 9절 1단계·1b 커밋에서 더하고 `fabric/src/gametest/resources/fabric.mod.json` 에 등록한다.

## 5. 문서

위키는 영어·한국어를 같이 고친다. `Replacing-Vanilla-Screens` 페이지는 남는다.

| 페이지 | 고칠 곳 |
|---|---|
| `Replacing-Vanilla-Screens` | 5행 "(title, pause, options, inventory, …)" → 메뉴 화면만 쓰고 "슬롯이 있는 화면은 대체하지 않는다" 문장을 넣는다. 화면 표의 플레이어 인벤토리·상자·화로 줄(41-43)을 지운다. "Screen ids" 의 `minecraft:inventory`·`container/<menu>` 줄과 `class:` 줄의 컨테이너 설명, "크리에이티브는 대체하지 않는다" 를 "컨테이너 화면은 대체하지 않는다" 로 고친다. 컨테이너 절과 `vanilla-slots`·`container-area` 를 지우고, 1-2 에 따라 `vanilla-scale` 도 지운다. 지운 자리에 "대체한 메뉴 화면에서도 `<item-slot>` 으로 플레이어 인벤토리를 보일 수 있다(Built-in-Tags "Player inventory")" 한 줄을 넣는다. 안쪽 앵커와 `#replaced-and-container-screens` 링크(123, 243 / ko 122, 241)도 맞춘다 |
| `Built-in-Tags` | "Replaced and container screens" → "Replaced screens"(`mod-widgets` 만). 89행 "These only do something on a screen that replaces a vanilla screen" 를 없앤다. `item-slot`·`item-grid`·`player-model` 은 지우지 않고 새 절 "Player inventory" 로 옮겨 새 뜻으로 다시 쓴다(9.12) |
| `Script-Modules` | `uiux:inventory`(382행): "바닐라가 `<item-slot>` 클릭을 처리한다" 와 대체 링크를 빼고, 읽는 것은 `player.containerMenu` 라고 쓴다. "팩 화면에서는 플레이어 인벤토리" 라고 단정하지 않는다(2절). 플레이어 자신의 인벤토리는 `<item-slot>`/`<item-grid>` 로 보인다고 쓰고 Built-in-Tags 로 링크한다 |
| `HUD` | 50행: 칸은 표시만 한다. "Hiding the vanilla HUD" 에 핫바 예(9.12) |
| `Known-Limitations` | "Replacing vanilla screens" 의 "크리에이티브는 아직" → "컨테이너 화면은 대체할 수 없다". 인벤토리 태그의 한계(9.12) |
| `Troubleshooting` | "A replaced vanilla screen stays vanilla" 표의 크리에이티브 줄 → 컨테이너 화면 줄. F8 절의 컨테이너 문장 |
| `Home` | 위젯 목록의 "item slots" 는 남긴다. "Replace vanilla screens" 의 inventory 예만 고친다 |
| `FAQ` | 59-61행 질문의 "inventory" → "options", 답에 컨테이너 불가를 더한다. 67-68행(다른 모드 화면)에 컨테이너 예외 |
| `Scripting`, `In-Game-Editor` | 6-4 에 따른 수정과 함께 9.12 의 `el.click()`(2단계)·팔레트 문장 |

- 그대로 두는 페이지: `_Sidebar`, `Installation`, `Quick-Start`, `UI-Packs`, `UIML-Reference`("Slots" 예는 계속 맞다), `Error-Overlay`, `Java-API`, `Configuration`(6-4 만), `VS-Code-Extension` 등.
- 인벤토리 태그 쪽 위키 수정("Player inventory" 절 등)은 9절 1단계 코드와 같은 릴리스에 게시한다. 먼저 게시하면 지금 동작(빈 틀)과 어긋난다.
- 계획 문서(`docs/script-modules-plan.md` 의 M4(`<item-slot>`, 14·177-178·265행)·M6·`vanilla-slots`·레시피 책, `error-overlay-plan.md`, `media-audio-plan.md`, `uiml-plan.md`, `server-sync-plan.md`)에는 날짜를 단 기록만 더한다: "컨테이너 대체 제거. `<item-slot>`·`<item-grid>`·`<player-model>` 은 플레이어 인벤토리 표시 태그로 새 뜻으로 남김(container-replace-removal 9절)".

## 6. 메뉴 대체가 남으므로 따로 고칠 보안

code-issues 8.1-1 의 고칠 방향을 구체화한 것이다. 메뉴 대체를 계속 내보내려면 컨테이너 제거와 상관없이 먼저 고친다.

1. **`VanillaBinding.path()` 를 허용 목록으로**(544-585, `field()`/`method()` 276-300).
   - 26.3 jar 에서 확인한 경로: `Screen.minecraft → Minecraft.user → User.accessToken`. `AdvancementTab.minecraft` 등으로도 닿는다. `minecraft.stop` 은 실제로 `Minecraft.stop()` 을 실행한다.
   - **막는 곳은 `path()` 한 곳이어야 한다.** `screen.vanillaValue` 만 막으면 부족하다: 스크립트가 `<label vanilla-field="minecraft.user.accessToken">` 을 만들면 다음 프레임에 `applyFields` 가 값을 속성에 쓰고, 스크립트가 `getAttribute` 로 읽는다. `ScriptDom.checkAttr` 는 `vanilla-*` 를 검사하지 않는다.
   - 방식: 미리 찾아 둔 `Field`/`Method` 핸들 표(소유 클래스, 조각)만 따라간다. 정적 필드는 `AdvancementsScreen.tabPage`(NeoForge 에만 있음) 하나만 받는다. 메서드는 표의 순수 getter 만 부른다. 숫자 조각과 `size` 는 `Collection`/`Map` 에서 리플렉션 없이 처리한다.
   - 표(내장 메뉴 팩이 쓰는 전부. 두 로더 jar 에 모두 있음, `tabPage`·`getPage` 는 NeoForge 만):

     | 소유 | 허용 |
     |---|---|
     | `AdvancementsScreen` | `leftPos`, `topPos`, `tabs`, `selectedTab`, `tabPage` |
     | `AdvancementTab` | `type`, `index`, `icon`, `title`, `getPage` |
     | `WorldSelectionList$WorldListEntry` | `icon`, `worldNameText`, `idAndLastPlayedText`, `infoText`, `summary` |
     | `LevelSummary` | `isLocked`, `isCompatible`, `requiresManualConversion`, `shouldBackup`, `isDowngrade` |
     | `ServerSelectionList$OnlineServerEntry` | `icon`, `serverData`, `statusIcon` |
     | `ServerData` | `name`, `motd`, `status` |
     | `ChatScreen` | `commandSuggestions`(`vanilla-paint` 소유자로만) |

   - 일부러 뺄 것: `minecraft`, `font`, `lastScreen`, `children`, 역참조(`screen`/`list`), `iconFile`(Path), `ServerData.ip`, `ChatScreen.input`·`initial`·`historyBuffer`, 그 밖의 정적 필드 전부.
   - 확장 방식(정할 것): (a) 닫힌 표(추천, 검토하기 쉽다. 모드 화면 필드가 필요하면 표를 늘리거나 `UiApi.allowVanillaPath(Class, member)` 같은 API 를 둔다), (b) 형식 규칙(유연하지만 getter 부수 효과와 민감한 문자열을 거르지 못한다).
   - 고정 이름을 쓰는 내부 도우미(`tooltipText`, `sliderValue`, `iconOf`, `entryLabel`, `entryFlags`, `widgetFields`, `paintChat`)는 팩이 조종할 수 없으므로 그대로 둔다. 공개 `path()` 와 분리해 계속 `field()`/`method()` 를 쓰게 한다.
2. **`vanilla-paint` 도 표로 막는다**(`paintPart` 723-757). 지금은 같은 이름에 첫 인자가 `GuiGraphicsExtractor` 인 아무 메서드를 부른다.
   - 허용: `AdvancementsScreen.extractInside`(`advancements.uiml:8`), `extractTooltips`(:16), `ChatScreen.commandSuggestions → CommandSuggestions.extractRenderState`(`chat.uiml:8`), 특수값 `chat`(`chat.uiml:6`).
   - 표에 없는 것은 한 번 경고하고 무시한다.
3. **값을 속성에 쓸 때 형식을 제한한다**(`applyFields` 632-637). 잎 형식(String, Number, Boolean, Enum, Component, Identifier, FaviconTexture, AbstractWidget, ItemStack)만 쓰고, 나머지 객체에는 고정 표시만 쓴다. `toString` 이 새는 통로가 되지 않게 하려는 것이다. Boolean 은 `vanilla.uicss:67-74` 가 쓰므로 남긴다.
4. **대체 팩이 `[scripting] enabled` 와 상관없이 스크립트를 켜는 규칙**(`ScreenReplacer.java:187-191`). C 로 정했다(아래). 지금은 대체 팩 스크립트가 LOCAL 출처로 WRITE 모듈 전부(8.1-2 `worlds.delete` 포함)를 쓴다. 191행만 지우면 스크립트가 목록 줄을 만드는 화면이 빈 채로 열린다: `option-list`(옵션 하위 8개), `select-world`, `multiplayer`, `advancements`(탭), `title`(스플래시·버전).
   - **A**: 모드 jar 팩(`Kind.MOD`)은 신뢰하고, `uiuxpacks/`·편집기 연결 폴더 팩은 `[scripting] enabled` 가 필요하다. 꺼져 있으면 `<script>` 가 든 화면만 바닐라로 둔다(로그 한 번, `/uiux screens` 에 "kept (scripts disabled)").
     - 단점: 위키가 안내하는 모드팩 방식(`uiux/vanilla` 를 `uiuxpacks/myvanilla` 로 복사해 고치기)이 조용히 깨진다. 복사본은 `Kind.FOLDER` 이고 그 화면 다섯 개에 `<script>` 가 있다. 모드팩이 `enabled = true` 를 넣으면 다른 로컬 UI 스크립트도 모두 켜진다.
   - **B**: 팩별 허락. `[screens] scriptPacks = "packs:x"`(모드팩이 미리 채움)나 매니페스트 `"scripts": true` 에 처음 한 번 묻기를 더한다. 범위는 정확하지만 묻는 UI 가 필요하고, 타이틀 화면 전에 묻기가 어색하다.
   - **C — 결정(2026-11-20)**: `[screens] packs` 에 **이름으로 적은 팩**과 모드 jar 팩은 그 자체로 허락으로 보고, `*` 로 들어온 팩은 `[scripting] enabled` 가 필요하다. `*` 에는 `uiuxpacks/` 에 떨어진 아무 zip 이 들어가기 때문이다. 지금 동작과 모드팩 방식이 유지되고, 1번이 토큰 읽기를 막으므로 남는 위험은 "이름으로 켠 로컬 팩이 로컬 스크립트 권한을 가진다" 뿐이다. 문서에 분명히 적는다.
   - 구현: `UiPacks.Replacement` 에 `explicit`(이름으로 적었는가)과 `pack.kind()` 를 실어 `ScreenReplacer` 가 판단한다. 서버 팩 건너뛰기(`UiPacks.java:332`)는 그대로.
   - 고칠 문서: `UiConfig.java:61`(새 설치의 기본 `config.toml` 에 "대체 화면은 `[scripting] enabled` 와 상관없이 스크립트가 켜진다" 가 들어감), 위키 `Replacing-Vanilla-Screens:23`, `Scripting:46-48`, `Configuration:110`, `Troubleshooting:97`, `FAQ:61`(+ko).
5. 작은 것.
   - `ScriptBridge.prewarm`(44)은 `scripting.enabled` 일 때만 엔진을 데운다. `[screens] enabled = true`, `[scripting] enabled = false` 이면 내장 `title.uijs` 가 찬 엔진으로 시작해 1~2초 동안 스플래시·버전이 비고 옵션 줄이 늦게 나온다. 신뢰하는 대체 팩이 켜져 있을 때도 데운다.
   - 신뢰한 내장 팩에도 `[scripting] modules` 필터를 적용할지 정한다. `title.uijs` 는 `uiux:game`(WRITE)·`uiux:text`, 목록 스크립트는 `uiux:screen` 을 쓴다. 사용자가 modules 를 좁히면 화면이 비어 열린다. 내장 팩에는 이 모듈들을 늘 허용하거나, `require` 가 실패하면 대체를 포기한다.
   - (추정) 컴포넌트의 `<script>` 가 다른 팩에서 올 수 있다: 매니페스트 `dependencies` 로 `<import>` 한 팩이 로컬에 없으면 서버가 같은 id 로 배포한 SERVER 팩일 수 있고(`UiPacks.java:183-185`), 그 스크립트가 끌어올려져(`UiExpander.java:234-242`) LOCAL 로 돈다. 신뢰 검사가 `<script>` 노드의 출처 팩 종류를 보게 한다. 일반 로컬 팩 화면에도 해당한다.
6. `poster`(code-issues 8.1-3)는 대체와 상관없이 고친다. `ScriptDom.checkAttr`(426-437)와 `check()`(783-797)가 `TagSpecs` 의 `Type.SRC` 속성(`src`, `poster`, `link href`, `import src`) 전부를 검사하게 한다. 2.1 을 같이 고쳐 스크립트가 미디어 주소를 쓸 수 있게 넓히더라도 원격 http(s)는 계속 막는다. LOCAL 스크립트에는 `servers.add`+`ping`, `chat.send` 도 나가는 통로라 순서는 1 → 4 → 6 이다.
7. 새 GameTest(부정 검사). 대체 화면에서 다음을 확인한다.
   - `vanillaValue('minecraft.user.accessToken')` 이 null 이다.
   - 스크립트가 만든 `label[vanilla-field=minecraft.user.accessToken]` 이 비어 있다.
   - `vanillaValue('minecraft.stop')` 이 아무것도 부르지 않는다.
   - 정적 필드 경로가 null 이다.

   기존 `chatInput`(503, `input.getValue`)은 표에 넣지 않으므로 테스트가 직접 리플렉션으로 읽게 바꾼다.

## 7. code-issues.md 에 미치는 영향

| 결과 | 항목 |
|---|---|
| 컨테이너 제거로 사라짐 | 2.4·8.5-1(크리에이티브, **형식 검사가 `build()` 전에 돌 때만**), 5 의 컨테이너 화면 F8, 8.5-3, 8.5-6, 8.5-7 |
| 일부만 남음 | 8.5-2: 컨테이너 화면 쪽은 사라지지만 두 경로가 남는다. (1) 바닐라 상자가 열린 동안 HUD 스크립트의 `game.resume()`, (2) HUD 스크립트가 컨테이너 위에 `game.openScreen('packs:…')` 로 연 자식 화면의 `screen.close()`/`game.resume()`. 둘 다 `InventoryModule.java:223-224` 방식(`containerMenu != inventoryMenu` 면 `player.closeContainer()`)으로 고친다. 8.5-11: `game.openScreen`/`openVanilla` 가 컨테이너를 부모로 둔다 |
| 다시 살아남(꼬리표를 뗌) | 8.1-1(가장 먼저), 8.5-8(`openVanilla` 한 번만), 4 의 `screens.foreignWidgets` 반쪽, 8.5-9 의 그림자 화면 문구, 8.2 "괜찮았던 것" 의 "서버 팩은 화면을 대체할 수 없다", 8.7-8 의 "옵션 화면을 대체한 경우" |
| 새로 적음 | 타이틀 화면이 대체돼 있으면 `instanceof TitleScreen` 을 기다리는 시작 작업이 월드에 들어갈 때까지 돌지 않는다(code-issues 8.5-12) |
| 새로 적음(9절 조사, 2026-11-20) | 8.1-14 HUD 스크립트가 사용자 입력 없이 `uiux:inventory` 로 아이템을 버리거나 옮긴다. 8.5-13 팩 화면을 닫아도 플레이어 인벤토리 메뉴의 커서·2x2 제작 칸 아이템이 서버에 남는다(9.7 의 1b 로 고침) |
| 태그는 남음 | 5 의 `UiWidgets.register` 덮어쓰기 목록에 `item-slot`·`item-grid` 도 백엔드 태그로 남는다 |

## 8. 순서

1. 남은 결정: 1-2·1-4·1-5·1-6, 6-1(표 방식), 9.14. 1-1(`MenuAccess`)·1-3(태그 남김)·6-4(C)는 2026-11-20 에 정했다.
2. 보안: 6-1~3, 6-4, 6-6, 6-7 테스트. 메뉴 대체를 계속 내보내므로 릴리스 전에 한다.
3. 컨테이너 제거: 2·3절 편집과 4절 테스트(막기 검사 포함)를 한 커밋으로. 호출하는 곳이 같이 바뀌어야 빌드된다. `ContainerWidgets` 는 javadoc 만 고친다(9절 0단계).
   - 3b. 9절 1단계(실제 스택 그리기, `InventoryWidgets`) + GameTest 1-7.
   - 3c. 9절 1b(스스로 닫을 때 커서·제작 칸 돌려놓기) + GameTest 8-9. 3b·3c 는 컨테이너 제거와 같은 릴리스에 넣는다(9.14-2).
4. `./gradlew build`, Fabric GameTest(전체 약 8분, 마지막에 한 번), NeoForge 실행 확인(발전과제 `tabPage`, 인벤토리 태그 장식·툴팁 포함). `generateUimlSchema` 는 TagSpecs 가 바뀌는 9절 2단계 때만 필요하다.
5. 위키(5절, 9.12)·code-issues(7절)·계획 문서 기록. 위키의 "Player inventory" 절은 3b 와 같은 릴리스에 게시한다.
6. 9절 2단계(`interactive` 클릭)는 별도 PR 로, 6-4 의 `Replacement.explicit` 가 들어간 뒤에 한다.

## 9. `<item-slot>`·`<item-grid>`·`<player-model>` 을 일반 태그로 남기기

2026-11-20 사용자 질문: "컨테이너 관련 태그를 화면 대체가 아닌 UI 를 만들 때 쓸 수 있게 살릴 수 있나?" **살릴 수 있다.** 아래는 그 설계이고, 세부(9.14)는 사용자가 정한다.

이 절은 다음 단계를 거쳐 만들었다.
1. 네 갈래를 따로 조사했다: 바닐라 동작, 모드 구조, 보안, 문서 영향.
2. "최소·안전" 안과 "전체 기능" 안을 따로 설계했다.
3. 한 판정자가 앞의 안을 바탕으로 골라 뒤의 안의 좋은 점을 붙였다.
4. 바닐라 쪽 주장과 모드 코드 쪽 주장을 따로 반박 검사했다. 바닐라 주장 23개 중 1개, 코드 주장 27개 중 1개가 틀려 고쳤다. 설계 문제 26개는 반영했다.

줄 번호는 2026-11-20 기준이다. `mcsrc/…` 는 디컴파일한 26.3 소스(Mojang 이름, 저장소 밖)를 가리킨다. 이 소스에는 NeoForge 패치가 들어 있어서, Fabric 에서 쓸 시그니처는 Loom jar(`minecraft-merged-1b0498e74c-26.3.jar`)를 javap 로 따로 확인했다.

### 9.1 요약

- **세 태그를 남기고 뜻을 바꾼다.**
  - 지금 뜻: 열린 컨테이너 메뉴의 슬롯 자리. 아이템은 `UiContainerScreen` 이 옮긴 `Slot.x/y` 에 바닐라가 그리고, 위젯은 빈 18x18 틀만 그린다(`mc26/…/widget/ContainerWidgets.java:28-35, 48-80`).
  - 새 뜻: **로컬 플레이어 자신의 인벤토리(`Inventory`)를 그리는 위젯**.
  - 쓰는 곳: 팩 화면(`/uiux open`, 키 설정, `screen.open`), 서버가 연 화면, 메뉴 대체 화면, HUD.
- **단계로 나눈다.**
  - **1단계**(컨테이너 제거 바로 다음 커밋, 같은 릴리스): 표시만 한다.
    - 그리는 것: 실제 `ItemStack`(개수, 내구도 막대, 쿨다운, 마법 부여 빛), 바닐라 아이템 툴팁, 빈 갑옷·방패 칸 아이콘.
    - 패킷을 보내지 않는다. 스크립트 API 도, TagSpecs·XSD 도 바꾸지 않는다.
  - **1b**(작은 버그 수정, 지금도 있는 문제): 팩 화면을 스스로 닫을 때 커서와 2x2 제작 칸에 남은 아이템을 닫기 패킷(containerId 0)으로 돌려놓는다(code-issues 8.5-13).
  - **2단계**(별도 PR): `interactive="true"` 를 붙인 칸만 클릭을 받는다. 좌·우클릭은 PICKUP, Shift+클릭은 QUICK_MOVE 다.
  - **3단계**: 숫자키 교체, 더블클릭 모으기, 크리에이티브, 제작 칸, 고정 아이템. 항목마다 들어갈 조건을 둔다.
- **바닐라 컨테이너 화면의 입력 처리를 옮겨 오지 않는다.** 드래그 분배, Q 버리기, 바깥 클릭 버리기, 가운데 클릭 복제는 하지 않는다. 이유는 두 가지다.
  - `AbstractContainerScreen` 의 동작(약 250줄)을 옮기면 버전마다 바뀌는 바닐라 UI 를 다시 구현하게 된다. "바닐라에 맡긴다" 원칙에 어긋나고, 컨테이너 대체를 없애는 이유와 같은 유지 비용이 생긴다.
  - 아이템을 떨어뜨리는 입력은 보안 표면을 넓힌다.
- **쓰는 것은 바닐라 jar 의 공개 API 뿐이다(javap 로 확인).**
  - `GuiGraphicsExtractor.item(ItemStack,int,int,int)`, `itemDecorations(Font,ItemStack,int,int)`, `setTooltipForNextFrame(Font,ItemStack,int,int)`, `blitSprite`
  - `AbstractContainerMenu.findSlot(Container,int)`, `Slot.getNoItemIcon()`
  - `MultiPlayerGameMode.handleContainerInput`, `ServerboundContainerClosePacket(int)`
  - NeoForge 에만 있는 것은 쓰지 않는다: `renderSlotContents`, `IClientItemExtensions.getFont`, `renderEntityInInventoryFollowsAngle`, ItemStack 을 받는 8인자 툴팁 오버로드, `KeyMapping.isActiveAndMatches`.

### 9.2 태그 명세

**칸 번호는 플레이어 `Inventory` 번호다.** 메뉴 번호가 아니다.

| 번호 | 내용 | 비고 |
|---|---|---|
| 0-8 | 핫바(왼쪽부터) | `uiux:hud.hotbar()` 와 같은 번호(`HudModule.java:195-204`). 선택 칸은 `{player.slot - 1}`(`player.slot` 은 1-9, `DataSources.java:32`) |
| 9-35 | 주 인벤토리(위 줄부터) | 명령의 `container.9`… 와 같다 |
| 36, 37, 38, 39 | 발, 다리, 가슴, 머리 | `Inventory.EQUIPMENT_SLOT_MAPPING`(`mcsrc/…/Inventory.java:32-55`). 바닐라처럼 머리부터 놓으려면 `<item-slot>` 4개를 39·38·37·36 순서로 쓴다 |
| 40 | 왼손 | `Inventory.SLOT_OFFHAND` |

- **41(몸 갑옷)·42(안장)은 받지 않는다.** `InventoryMenu` 에 그 칸이 없어서 `findSlot` 이 비고, 클릭 대상도 빈 칸 아이콘도 없다. (명령으로는 채울 수 있으므로 "늘 비어 있다" 는 이유가 아니다.)
- **2x2 제작 칸과 결과 칸(메뉴 0-4)은 이 번호로 가리킬 수 없다.** 1·2단계가 "제작 칸에 남은 아이템" 문제에 들어가지 않게 일부러 뺐다(3단계).
- **메뉴 번호를 쓰지 않는 이유.** 팩 화면이 바닐라 상자 위에 열리면 `player.containerMenu` 는 상자로 남는다(2절 `InventoryModule` 항목). `Inventory` 는 어느 메뉴가 열려 있든 같다.
- **값은 숫자로만 받는다.**
  - `slot` 은 지금처럼 `Type.INT` 다(`TagSpecs.java:120-123`). XSD 의 `int` 는 정수와 바인딩을 함께 받고(`docs/schema/uiml.xsd:9`), 검사기는 `{` 가 든 값을 건너뛴다(`UiValidator.java:85`).
  - 이름(`armor.head` 등)을 받을지는 9.14-1.
- **뜻이 바뀌어도 깨지는 내장 콘텐츠는 없다.**
  - 옛 뜻이 통하던 곳은 컨테이너 대체뿐이었고 그것이 없어진다.
  - 내장 팩은 `vanilla/inventory.uiml` 만 이 태그를 쓰고, 그 파일은 지워진다.
  - `from="9" count="27"` 은 두 번호 체계에서 같은 칸이다.

| 태그 | 속성(1단계, TagSpecs 그대로) | 2단계에서 더할 것 |
|---|---|---|
| `item-slot` | `slot`(기본 0, 0..40 밖이면 빈 틀), `frame`(기본 true) | `interactive`(BOOL) |
| `item-grid` | `from`(0..40 으로 자름), `count`(기본 0, 0..41-from 으로 자름), `columns`(기본 9, 1..41 로 자름), `frame` | `interactive`(BOOL) |
| `player-model` | `scale`(기본 30, 1..200 으로 자름) | — |

- **값 자르기는 꼭 필요하다.**
  - 지금 `GridWidget` 은 `count` 번 돌고 크기를 int 곱으로 낸다(`ContainerWidgets.java:67-79`, 합도 넘칠 수 있다). 서버가 보낸 `<item-grid count="2000000000">` 하나로 렌더 스레드가 멈춘다.
  - `Inventory.getItem(-1)` 은 `items.get(-1)` 에서 예외를 던진다(`mcsrc/…/Inventory.java:433-440`).
  - 범위 밖 값은 잘라서 쓰고, 요소마다 한 번 `doc.warn` 한다.
- **바인딩을 받는다.**
  - 지금 위젯은 `el.attr()` 원문을 읽는다(`UiElement.java:41`). 새 위젯은 값에 `{` 가 있으면 공개 `UiDocument.resolveText()`(1108-1115)로 푼다. 그릴 때와 같은 풀이이고, 문서 잠금은 재진입 잠금이다(:63).
  - 식에는 빈칸을 넣어 `{player.slot - 1}` 로 쓴다. `{player.slot-1}` 은 경로로 읽힌다(`UiDocument.java:1254`).
  - `slot`·`from` 은 그릴 때마다 풀고, 크기를 정하는 `count`·`columns` 는 레이아웃 때 푼다.
- 컴포넌트 `<slot name>` 과는 숫자 이름일 때만 겹친다(`UiExpander.java:402-418`). 지금과 같다.
- **크기.**
  - `item-slot` 은 18x18 이다.
  - `item-grid` 는 `min(columns,count)*18` × `ceil(count/columns)*18` 이다. `count=0` 이면 0x0 이다(지금은 너비 18, 높이 0).
  - 칸 k 는 `(x + (k%cols)*18, y + (k/cols)*18)` 이고, 아이템은 칸+1 위치에 16x16 으로 그린다.
  - HUD 핫바처럼 20px 간격이 필요하면 `<row gap="2">` 안에 `<item-slot>` 9개를 쓴다.

### 9.3 그리기(1단계)

칸마다 다음 순서로 그린다.
1. `frame` 이 false 가 아니면 지금의 틀을 그린다(`ContainerWidgets.java:28-35`). `UiGfx.fillRect` 라 어느 그리기 대상에서나 된다.
2. `gfx.unwrapped() instanceof McGfx mc` 이고 `Minecraft.getInstance().player != null` 이면 아이템을 그린다. 지금 `PlayerModelWidget` 과 같은 조건이다(:91-97).
   - 스택은 그릴 때마다 `player.getInventory().getItem(i)` 로 읽는다. 그리기는 렌더 스레드에서 문서 잠금 안에 돈다. `LocalPlayer` 는 리스폰·차원 이동 때 새 객체가 되므로 붙잡아 두지 않는다.
   - 칸이 비었으면 `player.inventoryMenu.findSlot(player.getInventory(), i)` 로 찾은 칸이 `isActive()` 이고 `getNoItemIcon()` 이 null 이 아닐 때 `blitSprite(GUI_TEXTURED, icon, x, y, 16, 16)` 로 그린다. 바닐라 조건과 같다(`mcsrc/…/AbstractContainerScreen.java:229-235`). 아이콘은 `@Nullable` 이고 0-35 칸은 null 이다(`Slot.java:81`). 갑옷·방패 아이콘을 바닐라에서 받으므로 스프라이트 이름을 코드에 적지 않는다.
   - 칸에 아이템이 있으면 `mc.graphics().item(stack, x, y, i)` 와 `itemDecorations(font, stack, x, y)` 를 부른다. 개수(1이 아닐 때), 내구도 막대, 쿨다운이 그려지고 NeoForge 의 `ItemDecoratorHandler` 도 그 안에서 돈다(`mcsrc/…/GuiGraphicsExtractor.java:872-907`).
   - `McGfx.drawItem` 은 쓰지 않는다. id 로 새 스택을 만들어 컴포넌트를 잃고, 개수가 1이면 장식을 그리지 않는다(`McGfx.java:331-347`).
3. 플레이어가 없으면(타이틀, 월드 선택, 서버 선택) 틀만 그린다.
4. F8 편집기는 실제 `McGfx` 로 문서를 그린다(`core/…/edit/EditorController.java:2502-2506`, `DrawList` 는 영역 계산용 :2499). 그래서 편집기에서도 아이템이 보인다.
5. 한계.
   - 위젯 그리기에는 `opacity` 가 넘어가지 않는다(`UiPainter.java:286-287, 357-359`). `filter` 도 아이템과 모델에는 걸리지 않는다. `FilterGfx.unwrapped()` 가 안쪽 `McGfx` 를 돌려주므로(`FilterGfx.java:28`) 틀만 걸린다.
   - CSS 변환과 잘라내기는 따른다. `item()` 이 pose 와 scissor 를 잡는다(`mcsrc/…/GuiGraphicsExtractor.java:846-862`).
   - 바닐라 핫바의 줍기 "통통" 애니메이션(`getPopTime`, `Hud.java:1273-1289`)은 없다.

`<player-model>` 은 지금 구현을 쓰고 다음만 바꾼다.
- `scale` 을 1..200 으로 자른다.
- `frame.mouseX() < 0` 이면(HUD, 편집기, 오류 패널 아래) 상자 가운데 `(x0+x1)/2f` 를 마우스 위치로 넘긴다. 두 각이 0 이 되어 정면을 본다(`mcsrc/…/InventoryScreen.java:107-116`). 정수 가운데를 넘기면 홀수 크기 상자에서 0.5px 만큼 비뚤어진다.
- **변환을 전혀 따르지 않는다.** 그림 속 그림(PiP)이라 `GuiGraphicsExtractor.entity` 가 pose 를 잡지 않고 scissor 만 잡는다(`mcsrc/…/GuiGraphicsExtractor.java:976-991`). 조상의 CSS 변환은 물론, F8 편집기의 화면 이동(`EditorController.java:2504` `pushTransform(panX, panY, …)`)도 따르지 않아 편집기에서 화면을 옮기면 모델만 제자리에 남는다. 지금도 있는 문제다. 고칠 방향: 지금 변환이 이동·크기뿐이면 상자 모서리를 그 변환으로 옮겨 넘기고, 회전이 있으면 그리지 않는다.

### 9.4 문맥별 동작

| 문맥 | 표시 | 바닐라 툴팁 | 클릭(2단계) | `player-model` |
|---|---|---|---|---|
| 팩 화면(`UiOpener.open/openChild`, 키 설정, `screen.open`, `/uiux open`) | 실제 스택 | 예 | `interactive` 이고 9.6 조건을 만족하면 | 마우스를 본다 |
| 서버가 연 화면(`ClientSync`) | 예 | 예 | 예. 인벤토리의 권위자도 서버이고 `interactive` 를 쓴 것도 서버다 | 마우스 |
| 메뉴 대체 화면 | 예. 타이틀·월드·서버 선택은 플레이어가 없어 빈 틀 | 예 | 규칙 C 신뢰 비트가 켜진 대체만. 단 싱글플레이에서 일시정지 화면을 대체한 경우는 아니요(9.7) | 마우스. 플레이어가 없으면 그리지 않는다 |
| 열린 바닐라 컨테이너 위의 자식 화면(`containerMenu` = 상자) | 예. 같은 `Inventory` 를 읽는다 | 예 | 아니요(표시만) | 마우스 |
| HUD | 예 | 아니요 | 아니요. HUD 는 입력을 받지 않는다(`HudManager.java:165`) | 정면 |
| F8 편집기 | 예(화면 이동 위치에) | 아니요 | 아니요. 편집기가 입력을 받는다 | 정면, 화면 이동은 따르지 않음(9.3) |
| 관전자, 죽은 상태 | 예 | 예 | 아니요. 서버가 다시 맞추기만 한다 | — |
| 크리에이티브 | 예 | 예 | 2단계에서는 아니요(9.8) | — |
| 싱글플레이 일시정지(`mc.isPaused()`) | 예 | 예 | 2단계에서는 아니요(9.7) | — |

### 9.5 툴팁

`g.setTooltipForNextFrame(font, stack, mouseX, mouseY)` 를 쓴다. 바닐라 jar 에 있는 오버로드로, `getTooltipFromItem`, 툴팁 그림, `TOOLTIP_STYLE` 을 모두 만든다. 마지막 `true` 는 `extraSpaceAfterFirstLine` 이고 `replaceExisting` 은 false 다. 그래서 한 프레임에서 먼저 걸린 툴팁이 이긴다(`mcsrc/…/GuiGraphicsExtractor.java:1024-1030, 1063-1074, 1173`).

다음 조건을 모두 만족할 때만 부른다.
- **실제 마우스가 칸 위에 있다.** `frame.mouseX() >= 0` 이고 `frame.hovered()` 가 참이다. 앞 조건이 필요한 이유: 편집기는 선택한 요소에 호버를 강제하므로(`EditorController.java:2503` `forcePseudo`, `UiDocument.java:138-141`) 마우스 -1,-1 에서도 `hovered()` 가 참일 수 있다.
  - 격자는 마우스를 요소 좌표로 옮겨(`UiDocument.localPoint`, 9.10) 칸을 고른다. 변환이 걸려 있어도 맞다.
  - **툴팁 위치에는 화면의 원래 마우스 좌표를 넘긴다.** 툴팁은 화면 그리기가 끝난 뒤 그때의 pose 로, 화면 크기에 맞춰 그려진다(`GuiGraphicsExtractor.java:1252-1271`). 칸을 고를 때 쓴 `localPoint` 좌표를 넘기면 변환된 요소에서 툴팁이 엉뚱한 곳에 뜬다.
- **스택이 비어 있지 않다.** 2단계에서는 커서도 비어 있어야 한다. 예외는 스택의 툴팁 그림이 `showTooltipWithItemInHand` 일 때다(바닐라 조건, `mcsrc/…/AbstractContainerScreen.java:169-182`).
- **요소가 맨 위 `UiScreen` 의 문서에 있다.** `el.document() == UiApi.current()` 로 본다(`UiApi.java:258-260`). 이 조건으로 HUD 문서가 빠진다.
  - HUD 와 화면은 프레임마다 같은 `GuiGraphicsExtractor` 를 쓰고, HUD 가 먼저 그려진다(`mcsrc/…/Gui.java:155-180`). 툴팁은 `Screen` 만 그린다(`Screen.java:108-118`).
  - 그래서 HUD 가 툴팁을 걸면 화면이 열려 있을 때는 화면의 툴팁을 빼앗고, 열려 있지 않을 때는 버려진다.
- **팝업(드롭다운)이나 모달 바깥이 그 점을 막지 않는다.** 새 `UiDocument.pointerBlocked` 로 본다. 코어 툴팁도 팝업이 열려 있으면 그리지 않는다(`UiDocument.java:1466-1474`).
- **요소와 조상에 `tooltip` 속성이 없다.** 있으면 작성자가 쓴 글이 이기고, `tooltip=""` 는 바닐라 툴팁을 끈다. 코어 툴팁은 조상으로 올라가며 찾으므로(`UiDocument.java:1477-1481`), 이 조건이 없으면 툴팁 두 개가 겹쳐 뜬다.

오류 패널이 입력을 막는 동안에는 문서가 마우스 -1,-1 로 그려져 툴팁이 뜨지 않는다(`UiScreen.java:447-450`).

### 9.6 입력

**1단계: 위젯은 입력을 받지 않는다.**
- `mousePressed` 와 `keyPressed` 를 구현하지 않는다. 누름은 지금처럼 조상 위젯으로 간다.
- 스크립트는 다른 요소처럼 `pointerdown`/`click`/`contextmenu` 이벤트를 받는다. 이벤트에는 `offsetX`/`offsetY`/`shiftKey` 가 있다(`UiDocument.java:688-707`).
- 격자에서 누른 칸 번호는 `from + floor(offsetY/18)*columns + floor(offsetX/18)` 이다. 단 `offsetX/Y` 는 변환을 거꾸로 적용하지 않은 값이라(`UiDocument.java:692-693`) CSS 변환이 걸린 격자에서는 틀린다. 위키에 적고, 필요하면 3단계에서 이벤트에 칸 번호를 싣는다.

**2단계: `interactive="true"`.** 위젯의 `mousePressed(el, x, y, button)` 가 다음 순서로 처리한다.
1. **칸 번호를 구한다.** `mousePressed` 는 상자 위치를 받지 않는다. 그래서 위젯이 마지막 `paint()` 의 `x,y,w,h` 를 기억해 둔다(그리기와 입력 모두 렌더 스레드). 받은 좌표는 그 상자 좌표계로 이미 변환이 거꾸로 적용된 값이다(`UiDocument.java:1840-1841`). `item-slot` 틀은 `(w-18)/2` 만큼 가운데로 옮겨 그리므로 그만큼 뺀다. 칸 사이 틈이거나 범위 밖이면 false.
2. **지금 클릭을 받을 수 있는지 본다.** `interactiveNow(el)` 이 거짓이면 false(표시만). 모두 참이어야 한다.
   - `interactive` 속성이 참이고 요소가 `disabled` 가 아니다(`disabled` 는 문서가 `b.enabled()` 로 먼저 본다).
   - `mc.gui.screen() instanceof UiScreen s`, `s.document() == el.document()`, `s.allowsInventoryClicks()`(편집기가 닫혀 있고 `options.inventoryClicks()` 가 참).
   - `player`, `gameMode`, `getConnection()` 이 모두 있다.
   - `player.containerMenu == player.inventoryMenu`.
   - 관전자가 아니고, 살아 있고, `!player.hasInfiniteMaterials()`, `!mc.isPaused()`.
3. **버튼을 바꾼다.** 코어 버튼은 0=좌, 2=우다(`UiScreen.java:618`). 컨테이너 버튼 0/1 로 바꾼다. 가운데 버튼이면 false.
4. **입력 종류를 정한다.** Shift 면 `QUICK_MOVE`(버튼 0), 아니면 `PICKUP`.
   - **Shift 는 누른 순간의 값을 쓴다.** 칸 동작은 `pointerdown` 기본 동작이라 스크립트가 최대 5000ms 붙잡을 수 있고, 그 사이 키 이벤트가 수식키를 바꾼다(`UiDocument.java:1913, 1931`). `doMousePressed` 에서 실제 이벤트의 Shift(`UiScreen.java:574`, `pointerFields` 가 이미 `shiftKey` 를 찍어 둠)를 기본 동작에 함께 실어 넘긴다.
5. **메뉴 번호를 찾는다.** `menuSlot = player.inventoryMenu.findSlot(player.getInventory(), i)`. 공개 바닐라 매핑을 쓰므로 36-44 같은 표를 코드에 적지 않는다. 없으면 false.
6. **보낸다.** `mc.gameMode.handleContainerInput(InventoryMenu.CONTAINER_ID, menuSlot, btn, input, player)` 후 true.
   - 클라이언트는 `menu.clicked` 로 결과를 예측하고 패킷을 보낸다. 화면 종류는 보지 않는다(`mcsrc/…/MultiPlayerGameMode.java:495-533`).
   - 서버는 id, 관전·죽음, `stillValid`(InventoryMenu 는 늘 참), 칸 범위만 보고 적용한 뒤 바뀐 것을 그 자리에서 보낸다(`ServerGamePacketListenerImpl.java:2042-2078`). stateId 가 어긋나도 거절하지 않고 전체를 다시 보낸다.

**동작 범위**
- 누르는 순간 처리한다. 바닐라는 커서에 아이템이 있으면 뗄 때 놓지만, 단순 클릭의 결과는 같다.
- 보내지 않는 것: THROW, slot -999(바깥 버리기), QUICK_CRAFT, CLONE, SWAP, PICKUP_ALL.
- 보내는 메뉴 번호는 `findSlot` 결과(5-45)뿐이다. 그래서 잘못된 번호로 클라이언트 예측이 예외를 던지는 경로(SWAP 의 하한 검사 없음, `mcsrc/…/AbstractContainerMenu.java:474-476`)에 닿지 않는다.

**스크립트와의 관계**
- **스크립트는 칸을 누를 수 없다.** `el.click()` 은 `UiDocument.activate` → `widget.keyPressed(SPACE)` 로만 위젯에 닿는다(`UiDocument.java:2314-2325`). 칸 위젯은 `keyPressed` 를 구현하지 않으므로 이것으로 충분하다(`focusable` 도 구현하지 않는다). JS `dispatchEvent` 는 JS 리스너만 부른다(`script-graal/…/dom/10-events.js:221-227`).
- **스크립트는 클릭을 막을 수 있다.** 칸 동작이 `pointerdown` 의 기본 동작이므로 `preventDefault()` 하면 아이템이 옮겨지지 않는다. 상점 UI 처럼 클릭을 가로채 서버 동작으로 바꿀 때 쓴다.
- 그래서 2단계에는 새 스크립트 API 도 새 이벤트도 없다.

### 9.7 손에 든 아이템과 닫기

**바닐라에서 확인한 것**
- 커서 아이템과 2x2 제작 칸은 서버의 `InventoryMenu` 필드에 있다. 서버는 닫기 패킷을 받을 때만 돌려놓는다(`handleContainerClose` → `doCloseContainer` → `InventoryMenu.removed` → `AbstractContainerMenu.removed`, `mcsrc/…/AbstractContainerMenu.java:608-633`, `InventoryMenu.java:88-95`).
- 닫기 패킷 없이 화면만 닫히면 아이템은 양쪽 커서에 남는다. 플레이어 저장에는 `Inventory` 만 들어가므로(`Player.java:669`), 접속을 끊거나 리스폰하면 바닥에 떨어진다(`Player.java:1310-1316` → `AbstractContainerMenu.java:618-627`).
- 돌려놓을 때 `placeItemBackInInventory` 는 채운 칸마다 `ClientboundSetPlayerInventoryPacket` 을 바로 보낸다(`Inventory.java:306-327`). 커서 비우기와 제작 칸 비우기만 다음 `broadcastChanges`(`ServerPlayer.tick`, :606)를 기다린다. 그래서 적어도 한 틱 동안 클라이언트에서 아이템이 칸과 커서에 함께 보인다.
- 서버의 `handleContainerClose` 는 패킷의 id 를 보지 않고 지금 열린 메뉴를 닫는다(`ServerGamePacketListenerImpl.java:2036-2039`).

**1b: 팩 화면이 스스로 닫힐 때 돌려놓는다(모든 `UiScreen`).**
```java
static void returnCursor(Minecraft mc) {
    LocalPlayer p = mc.player;
    if (p == null || mc.getConnection() == null) return;
    if (p.containerMenu != p.inventoryMenu) return;   // 서버가 막 상자를 열었다(MenuScreens 가 setScreen 전에 containerMenu 를 바꾼다, MenuScreens.java:122-125)
    boolean grid = false;
    for (int k = InventoryMenu.CRAFT_SLOT_START; k < InventoryMenu.CRAFT_SLOT_END; k++) grid |= p.inventoryMenu.getSlot(k).hasItem();
    if (p.inventoryMenu.getCarried().isEmpty() && !grid) return;
    mc.getConnection().send(new ServerboundContainerClosePacket(InventoryMenu.CONTAINER_ID));
    p.inventoryMenu.removed(p);                       // AbstractContainerScreen.removed 와 같다(클라이언트에서는 결과 칸만 비운다)
}
```
- **언제 부르나.** `UiScreen` 이 스스로 닫힐 때만이다: 사용자의 Esc(`onClose`), 스크립트의 `screen.close()`·`game.resume()`·`inventory.close()`. 이 경로들이 `setScreen` 을 부르기 전에 `returnCursor` 를 부른다.
- **부르지 않는 때.**
  - 서버의 닫기 패킷: 서버가 이미 `doCloseContainer` 로 돌려놓았다. 이때 다시 보내면 위험하다. 플러그인은 흔히 같은 틱에 닫고 새 메뉴를 연다. 늦게 도착한 닫기(0)가 새 메뉴를 닫아 버리고(id 를 보지 않음), 클라이언트에는 클릭이 무시되는 유령 컨테이너가 남는다. 바닐라는 서버 닫기에 닫기로 답하지 않는다.
  - `LocalPlayer.closeContainer()`: 이미 닫기 패킷을 보냈다.
  - 다른 모드의 `setScreen`, 포털, 죽음, 자식 화면 열기, 핫리로드.
- **`removed()` 에 무조건 두지 않는 이유.** 위의 서버 닫기 경쟁 때문이다. `removed()` 는 서버 닫기 패킷(`ClientPacketListener.java:1536-1539` → `clientSideCloseContainer` → `setScreen(null)`)에서도 불린다.
  - 다른 안: `removed()` 에 두고, `LocalPlayer.clientSideCloseContainer` 안에서 불린 `removed()` 는 건너뛴다. 두 로더에 믹스인이 하나씩 필요하다. 포털·다른 모드 경로까지 덮지만 믹스인을 늘린다. 추천은 "스스로 닫을 때만"(9.14-9).
  - 남는 경우: 아이템을 든 채 다른 경로로 닫히면, 다음에 팩 화면을 스스로 닫거나 바닐라 인벤토리를 닫을 때 돌아온다. 그 전에 접속을 끊으면 떨어진다(지금과 같다).
- **`LocalPlayer.closeContainer()` 는 부르지 않는다.** 패킷을 보낸 뒤 `clientSideCloseContainer` 가 `setScreen(null)` 을 불러 부모 팩 화면까지 닫는다(`LocalPlayer.java:353-361`).
- **`containerMenu == inventoryMenu` 검사가 꼭 필요하다.** 바닐라 `InventoryScreen` 에도 같은 경쟁이 있다(Esc 의 닫기와 서버의 새 메뉴 열기가 엇갈림). 1b 는 그 기회를 조금 넓힌다: 사용자 Esc 뿐 아니라 커서나 제작 칸이 비지 않은 팩 화면을 스스로 닫을 때마다 보낸다.
- **지금 있는 문제도 함께 고친다(code-issues 8.5-13).**
  - `uiux:inventory.click(i, 0, 'pickup')` 뒤 `close()` 를 부르면 id 0 일 때 `setScreen(null)` 만 부른다(`InventoryModule.java:221-226`). 아이템이 서버 커서에 남는다.
  - 아이템을 든 채 `InventoryScreen` 위에 팩 화면을 열어도 그렇다. 바닐라 `InventoryScreen.removed` 는 클라이언트 쪽만 정리한다.

**2단계: 커서 아이템을 그린다.**
- **위치.** `UiScreen.extractRenderState` 에서 `shadow.afterExtract`(:461) 다음, `errorView.paint`(:464) 전에 `InventoryWidgets.paintCarried(graphics, realMouseX, realMouseY, doc)` 를 부른다. 오류 패널이 막는 동안(`blocked()`)은 그리지 않는다. `mouseX/Y` 는 그때 -1 이 되므로(:447-450) 원래 좌표(:434)를 쓴다.
- **그리는 조건.** 이번 프레임에 이 문서에서 `interactiveNow` 를 통과한 칸이 그려졌고 `inventoryMenu.getCarried()` 가 비어 있지 않을 때만.
- **그리는 법.** `nextStratum()` → `item(c, mx-8, my-8)` → `itemDecorations(font, c, mx-8, my-8)`. 바닐라 `extractCarriedItem` 과 같다(`AbstractContainerScreen.java:117-133`).
- 상호작용 칸이 없는 화면은 지금과 똑같이 보인다.
- 상호작용 칸의 강조: 바닐라 스프라이트 `container/slot_highlight_back`(아이템 전)·`_front`(아이템 후)를 **아이템 위치(칸+1)에서 -4**, 곧 칸-3 위치에 24x24 로 그린다(`AbstractContainerScreen.java:32-33, 157-167`, `slot.x` 는 16x16 아이템 원점).

**일시정지.**
- 싱글플레이 일시정지 중에도 패킷은 처리된다(`MinecraftServer.processPacketsAndTick:1025` 의 `processQueuedPackets` 가 일시정지와 상관없이 돈다). 클릭 처리기도 그 자리에서 바뀐 것을 보낸다.
- 그러나 `ServerPlayer.tick` 이 돌지 않아(`IntegratedServer.java:144-151`) 닫을 때 커서·제작 칸 비우기가 일시정지가 풀릴 때까지 오지 않는다. 그동안 클라이언트에서 아이템이 칸과 커서에 함께 보이고, 일시정지 중에 상호작용 화면을 다시 열면 틀린 커서를 그린다.
- 그래서 2단계에서는 `mc.isPaused()` 면 표시만 한다.
- **결과: 싱글플레이에서 일시정지 화면을 대체한 메뉴 화면(옵션, 일시정지 메뉴 등)에서는 칸이 늘 표시만 한다.** 바닐라 `Screen.isPauseScreen()` 의 기본값이 true 이고(`mcsrc/…/Screen.java:438-440`) 대체 화면은 그림자 화면을 따른다(`UiScreen.java:640-645`). 팩 화면은 `<screen pause="true">` 를 쓰지 않으면 멈추지 않는다. 바닐라 컨테이너 화면도 멈추지 않는다(`AbstractContainerScreen.java:568-570`).

### 9.8 크리에이티브·관전자

- **크리에이티브**(`hasInfiniteMaterials`)는 2단계에서 표시만 한다.
  - 서버는 게임 모드를 보지 않으므로 클릭을 받기는 한다.
  - 그러나 바닐라 크리에이티브는 클릭 패킷을 쓰지 않는다. 클라이언트에서 `inventoryMenu.clicked` 를 돌리고, 바뀐 칸마다 생성 칸 패킷을 보낸다(`CreativeModeInventoryScreen.java:246-256`, `CreativeInventoryListener.java:18-20`). 그 리스너는 크리에이티브 화면이 열린 동안만 붙고(:376-378, 405), 커서도 클라이언트에만 있다.
  - 두 방식이 섞였을 때의 동작은 GameTest 로 확인한 뒤 연다(3단계).
- **관전자**는 표시만 한다. 서버가 `sendAllDataToRemote` 로 되돌린다(`ServerGamePacketListenerImpl.java:2046-2047`).

### 9.9 보안 규칙

1. **1단계는 읽어서 그리기만 한다.** 자기 인벤토리를 읽을 뿐 패킷도 새 스크립트 표면도 없다. 위젯은 속성이나 DOM 에 아무것도 쓰지 않으므로 서버 화면 스크립트가 새로 볼 수 있는 값도 없다(핫바는 이미 READ 인 `uiux:hud.hotbar` 로 읽힌다). 서버는 원래 플레이어 인벤토리를 안다.
2. **칸 동작은 실제 마우스 누름에서만 일어난다.**
   - `widget.mousePressed` 를 부르는 곳은 `pointerdown` 기본 동작뿐이다(`UiDocument.java:1835-1850`). 그 입력은 실제 입력인 `UiScreen.java:575` 에서만 온다(그 밖에는 `-Dbetteruiux.serverselftest` 전용 `ServerSelfTest.java:90`).
   - HUD 문서는 입력을 받지 않는다.
   - 칸 위젯은 `keyPressed` 와 `focusable` 을 구현하지 않는다.
   - 스크립트는 `item-slot`/`item-grid` 요소를 만들 수 있다(`ScriptDom.java:27` 금지 목록에 없음). 그래서 클릭 허락은 마크업이 아니라 Java 쪽 문맥(`Options.inventoryClicks`)에서 온다.
3. **메뉴는 `player.inventoryMenu`(containerId 0)만 쓴다.** 그것도 `containerMenu == inventoryMenu` 일 때만이다.
4. **보내는 입력은 제한된다.** PICKUP(버튼 0/1), QUICK_MOVE(버튼 0), `findSlot` 결과 번호뿐이다. 버리거나 복제하는 입력은 없다. 커서에 든 아이템은 스스로 닫을 때 돌려놓는다(1b).
5. **대체 화면은 신뢰 비트가 있을 때만 클릭을 받는다.**
   - `UiScreen.Options` 에 `inventoryClicks` 를 더한다. `ScreenReplacer.build`(:189-191)는 규칙 C 와 같은 값(`explicit || kind == MOD || [scripting] enabled`, 6-4)을 넣는다. 다른 생성 지점은 true 를 넣는다. 생성 지점은 7곳이다: `UiOpener.java:45, 66, 137`, `ClientSync.java:316`, `ConfigScreen.java:103`, `ScriptConsentClient.java:163`, `ScreenReplacer.java:191`. 5·6인자 생성자가 true 를 넘기면 나머지는 고치지 않아도 된다.
   - 스크립트가 연 자식 화면(`UiOpener.openChild`)은 true 다. 물려받기는 필요 없다: 규칙 C 에서 신뢰받지 못한 대체 화면은 스크립트를 돌리지 못하므로 자식을 열 수 없다. 다른 호출자인 HUD 스크립트는 `[scripting] enabled` 가 필요하고, 그러면 모든 대체 화면이 이미 신뢰받는다.
   - 막는 상황: `*` 로 들어온 아무 zip 이 메뉴 화면을 대체하고, 버튼 위에 숨긴 갑옷 칸을 덮어 갑옷을 벗기는 일.
   - `options.scripting()` 을 같이 쓰지 않는 것은 두 뜻이 나중에 갈라질 수 있어서다.
6. **값에 상한이 있다(9.2).** 서버 화면 하나로 클라이언트를 멈추거나 예외를 던지게 할 수 없다.
7. **HUD 는 툴팁도 입력도 받지 않는다.**
8. **남는 위험.** 권한 상승은 아니며 위키에 적는다.
   - 스크립트가 `pointerdown` 기본 동작을 붙잡는 동안 `slot` 을 바꾸면 클릭이 다른 칸으로 간다. 붙잡는 시간은 기본 250ms, 설정으로 최대 5000ms 다(`ScriptBridge.java:228`). 결과는 자기 인벤토리 안의 재배치뿐이고, LOCAL 스크립트는 이미 `uiux:inventory` 를 쓸 수 있다.
   - 위에 그린 상자(`pointer-events:none`)로 칸을 가려 보이지 않는 칸을 누르게 만들 수 있다. 신뢰 문맥에서만 된다. `opacity:0` 으로는 아이템을 숨길 수 없다(9.3-5).
   - 서버나 플러그인이 보낸 `ClientboundContainerClosePacket` 은 어떤 화면이든 닫는다(`ClientPacketListener.java:1536-1539`, 지금도 그렇다).
   - 안티치트가 인벤토리 클릭을 따로 볼 수 있다. 하지만 바닐라 `InventoryScreen` 도 열 때 패킷을 보내지 않아(`Minecraft.java:1993-2000`, 서버가 인벤토리를 다루는 탈것에 탄 경우만 예외) 서버는 둘을 구별하지 못한다.
   - 다른 모드(JEI/REI/EMI, Mouse Tweaks 등)는 이 칸을 모른다.
9. **이 설계와 별개로 찾은 기존 문제(code-issues 8.1-14).**
   - 서버 팩이 아닌 모든 팩의 manifest `hud` 가 따로 켜지 않아도 켜진다(`UiPacks.java:302-309`, `HudManager.java:94`).
   - `[scripting] enabled` 면 그 HUD 스크립트가 LOCAL 로 `uiux:inventory.drop/click` 을 사용자 입력 없이 부를 수 있다(`InventoryModule.java:192-219`, `[scripting] modules` 를 좁히지 않았을 때).
   - 고칠 방향: WRITE 함수는 지금 화면의 문서(`ctx.document() == UiApi.current()`)이거나 최근 실제 입력이 있을 때만 받는다. 읽기 함수는 `HudModule` 처럼 READ 로 나눈다.

### 9.10 파일별 코드 변경

**0단계(8절 3번 컨테이너 제거 커밋 안).**
- 등록과 TagSpecs 는 그대로 둔다.
- `ContainerWidgets` javadoc 의 `{@link UiContainerScreen}`(:11)와 컨테이너 설명(10-17)을 고친다. 링크는 이미 풀리지 않는 링크라(그 패키지를 import 하지 않음, javadoc 작업도 없음) 빌드는 깨지지 않지만, 지워진 클래스를 가리키는 낡은 주석이 된다.

**1단계(바로 다음 커밋 "3b").**
- `mc26/…/widget/ContainerWidgets.java` 를 `git mv` 로 `InventoryWidgets.java` 로 바꾼다(9.14-6). 참조하는 곳은 `UiApi.java:15, 88` 뿐이다.
  - javadoc 을 새 뜻으로 쓴다.
  - 상수 `SLOTS = Inventory.SLOT_OFFHAND + 1`, `CELL = 18`.
  - 도우미: `index(...)`(바인딩 풀이, 자르기, 한 번 경고), `emptyIcon(Player, int)`(null·`isActive` 검사), `paintCell(...)`, `tooltipAllowed(...)`.
  - `SlotWidget`/`GridWidget` 이 9.3 대로 그린다.
  - `PlayerModelWidget` 은 `scale` 을 자르고, 마우스가 없으면 정면을 본다. 편집기 화면 이동 문제(9.3)는 같은 커밋에서 고치거나 한계로 적는다.
  - GameTest 용: 요소마다 이번 프레임에 실제로 그린 스택을 기록하는 정적 표(`paintedStack(UiElement)`)와 툴팁 요청 수 `tooltipRequests()`. 전역 `Inventory` 를 다시 읽는 도우미로는 "위젯이 무엇을 그렸는지" 를 증명하지 못한다.
- `mc26/…/widget/package-info.java`: "플레이어 인벤토리 표시" 로 고친다.
- `mc26/UiApi.java:15, 88`: `InventoryWidgets.register()`, 주석 "(컨테이너 화면)" → "(플레이어 인벤토리)".
- `core/…/doc/UiDocument.java`:
  - `public boolean pointerBlocked(int x, int y)`: 잠금 안에서, 팝업이 열려 있거나(`popupNode`, :104) 모달(`modalDialog()`, :1785)이 있고 점이 그 밖이면 true.
  - `public int[] localPoint(UiElement el, int x, int y)`: 비공개 `local()`(:1604-1622)을 그 요소의 상자로 감싼 것.
- `core/…/doc/TagSpecs.java`: 바꾸지 않는다. 18행 주석도 맞다.
- `mc26/…/script/module/InventoryModule.java:20-24, 62`: javadoc 만 고친다. "바닐라가 `<item-slot>` 클릭을 처리한다" 를 빼고, "UiContainerScreen 이 부른다" 를 `BuiltinModules.tick` 으로, `menu()` 는 `player.containerMenu` 라고 적는다.
- `uiux/api_demo/assets/js/player.uijs:36-48`:
  - 손으로 만든 `<item>` 핫바를 `demo.el('item-grid', {from:'0', count:'9'})`, `demo.el('item-slot', {slot:'40'})`, `demo.el('player-model', {})` 로 바꾼다. 지금 코드는 :40 주석의 전제("열린 메뉴는 플레이어 인벤토리")가 틀렸고(번호 36-44 자체는 `InventoryMenu` 로 맞다), :45-48 의 slot 이벤트가 개수를 고치지 않는다.
  - `inventory.menu()` 버튼은 그대로 둔다.
  - `lang/en_us.json:31`, `ko_kr.json:31` 의 `demo.inventory.note` 를 고친다.

**1b(작은 커밋 "3c").**
- `InventoryWidgets.returnCursor(Minecraft)`(9.7)를 두고, `UiScreen.onClose`(:626, Esc 와 `close` 동작), `ScreenModule.java:152-156`(`screen.close`), `GameModule.java:138-143`(`game.resume`), `InventoryModule.java:221-226`(`inventory.close`)가 `setScreen` 전에 부른다. 8.5-2 를 고칠 때 같은 자리를 만지므로 함께 한다.

**2단계(별도 PR, 6-4 다음).**
- `TagSpecs.java:120-122`: `item-slot`·`item-grid` 에 `AttrSpec.of("interactive", Type.BOOL)`. `./gradlew :core:generateUimlSchema` 로 XSD 를 다시 만든다.
- `UiDocument.java`: 기본 동작에 누른 순간의 Shift 를 실어 위젯에 넘긴다(9.6-4). 위젯 쪽 시그니처를 바꾸지 않으려면 `UiDocument.pressShift()`(지금 처리 중인 누름의 값)를 둔다.
- `InventoryWidgets.java`:
  - 두 위젯의 `mousePressed`, `interactiveNow`, 마지막 그리기 상자 기억, 강조 스프라이트, `paintCarried`.
  - 이번 프레임에 상호작용 칸이 그려진 문서를 표시해 둔다(렌더 스레드에서만).
  - `keyPressed` 와 `focusable` 은 구현하지 않는다.
- `UiScreen.java`:
  - `Options` 에 `inventoryClicks`. 5·6인자 생성자는 true 를 넘긴다.
  - `public boolean allowsInventoryClicks()`.
  - `paintCarried` 를 부른다(9.7).
- `ScreenReplacer.java:189-191`: `inventoryClicks` 에 규칙 C 비트를 넣는다.

**바꾸지 않는 것**
- VS Code 확장. 태그 목록이 없고 완성은 XSD 에서 온다.
- `UiExpander.java:405`, `ComponentTest.java:55,63`. `<item-slot slot="0">` 은 계속 맞는 마크업이다.
- `Java-API`. 공개 Java API 가 바뀌지 않는다.

### 9.11 테스트

새 클래스 `fabric/src/gametest/…/InventoryWidgetsClientGameTest.java` 를 만들고 `fabric/src/gametest/resources/fabric.mod.json` 에 등록한다.
- 실행 중에 `gt_inv` 팩을 만든다: `display.uiml`, `limits.uiml`, `interactive.uiml`, `paused.uiml`(`pause="true"`), `hud.uiml`.
- `clickGui`, Shift 붙인 `MouseButtonEvent` 보내기(`ScreenReplaceClientGameTest.java:441-447, 654-660`)는 4절에서 지워지는 메서드 안이거나 private 이므로 새 클래스에 따로 둔다.
- 서버 왕복을 확인하는 검사는 적어도 서버 한 틱과 왕복을 기다린 뒤 본다. 돌려놓은 칸은 바로 오지만 커서 비우기는 다음 틱에 오기 때문이다(9.7).
- 고치는 동안은 `-PgameTests=InventoryWidgets` 로 돌리고, 전체는 마지막에 한 번 돌린다.

**1단계**
1. **월드 없이(타이틀), 값 자르기.** `gt_inv/limits` 를 연다. `slot="-1"`, `slot="99"`, `<item-grid count="2000000000">`, `<player-model scale="99999">` 가 있다. 5프레임 뒤 확인: 화면이 열려 있다, RUNTIME 진단이 없다, 큰 격자 상자가 162x90(41칸, 9열)이다, 문서 경고가 정확히 그 4개다.
2. **월드 준비.** `gamemode survival @a`, `clear`, `give @a minecraft:diamond 3`, `item replace entity @a armor.head with minecraft:iron_helmet`, `item replace entity @a weapon.offhand with minecraft:shield`.
3. **스택 그리기.** `display` 를 연다. 확인: `paintedStack(#s0)` = 다이아몬드 3, `#s39` = 철 투구, `#s40` = 방패, 빈 가슴 칸이 `container/slot/chestplate` 아이콘을 그렸다, 문서 경고 0. 스크린샷 `inv-widgets-display`.
4. **툴팁.** 커서를 0번 칸에 놓으면 `tooltipRequests()` 가 는다. `tooltip=""` 칸 위이거나 드롭다운이 열린 동안에는 늘지 않는다. F8 편집기에서 그 칸을 선택해도 늘지 않는다.
5. **상자 위.** 서버에서 상자 메뉴를 열고 `UiOpener.openChild("gt_inv:display", 지금 화면)` 을 부른다. `paintedStack(#s0)` 이 여전히 다이아몬드다(`containerMenu` 가 아니라 `Inventory` 를 읽는다는 증거).
6. **HUD.** 핫바 `item-grid`, `player-model`, `slot="{player.slot - 1}"` 를 둔다. 화면이 없을 때 커서가 어디에 있든 `tooltipRequests()` 가 그대로이고, `HudManager.diagnosticItems()` 가 비어 있고, 선택 칸을 바꾸면 `paintedStack` 이 따라간다.
7. **api_demo.** `ApiDemoClientGameTest` 의 player 페이지 "경고 0" 검사(:85-86)가 세 태그가 들어간 페이지에서도 통과한다.

**1b**
8. 팩 화면에서 `handleContainerInput(0, 36, 0, PICKUP, player)` 로 아이템을 집은 뒤 Esc 로 닫는다. 한 틱 이상 기다린 뒤 확인: 클라이언트와 서버(`runOnServer`)의 커서가 모두 비었다, 다이아몬드 수가 그대로다, 플레이어 근처에 `ItemEntity` 가 없다.
9. 서버가 닫기 패킷을 보내 화면이 닫힐 때(`runOnServer` 로 `player.closeContainer()`) 클라이언트가 닫기 패킷을 다시 보내지 않는다.

**2단계**
10. **기본 클릭.** `interactive.uiml` 에는 `#a slot=0 interactive`, `#b slot=9 interactive`, `#c slot=10`(상호작용 아님)이 있다. `clickGui` 로 누른다: #a → 커서에 다이아몬드, #c → 변화 없음, #b → 9번 칸에 다이아몬드·커서 빔, 4개 묶음 우클릭 → 커서에 2개.
11. **Shift.** `MOD_SHIFT` 를 붙인 `MouseButtonEvent` 를 화면에 직접 보낸다. 핫바 묶음이 주 인벤토리로 옮겨진다.
12. **든 채로 Esc.** 한 틱 뒤 클라이언트와 서버의 커서가 비고 개수가 그대로다.
13. **부정 검사.** 아무것도 옮겨지지 않아야 한다: `doc.activate(#a)`, 스크립트의 `dispatchEvent(new PointerEvent('pointerdown'))`, `pointerdown` 에서 `preventDefault()`, 아래에 상자가 열려 있음, `gamemode creative`, `gamemode spectator`, 싱글플레이에서 `paused.uiml`, `disabled` 칸.
14. **대체 신뢰**(`ScreenReplaceClientGameTest` 에서). 멈추지 않는 화면(채팅)을 쓰거나 대체 문서에 `<screen pause="false">` 를 준다. 옵션 화면은 싱글플레이를 멈추므로 클릭 검사가 늘 실패한다. `*` 로 들어온 팩이고 `[scripting] enabled=false` 면 클릭해도 그대로다. 같은 팩을 이름으로 적으면 옮겨진다.

**코어와 NeoForge**
- 코어 JUnit: `UiDocument.pointerBlocked`(드롭다운·모달), `localPoint`(`translate`/`scale`).
- NeoForge 는 실행해서 확인만 한다: 장식, 툴팁, 닫을 때 반환.

### 9.12 문서·위키

영어와 한국어를 같이 고친다.
- **`Built-in-Tags` 87-96.**
  - "Replaced and container screens" 를 "Replaced screens" 로 바꾸고 `mod-widgets` 만 남긴다. "These only do something on a screen that replaces a vanilla screen"(89) 문장을 없앤다.
  - 새 절 "Player inventory" 를 만든다. 들어갈 것: 세 태그, 번호 표, 실시간 표시, 툴팁 규칙, `frame`, 값 자르기, HUD 는 표시만, (2단계) `interactive`.
  - 앵커 링크를 고친다: `Replacing-Vanilla-Screens.md:123, 243`, ko `:122, 241`.
- **`Replacing-Vanilla-Screens`.** 컨테이너 절은 계획대로 지운다. "대체한 메뉴 화면에서도 `<item-slot>` 으로 플레이어 인벤토리를 보일 수 있다" 한 줄을 넣는다.
- **`Script-Modules:382`.** 모듈은 `player.containerMenu` 를 읽는다고 쓴다. 플레이어 자신의 인벤토리는 `<item-slot>`/`<item-grid>` 로 보인다고 쓰고 링크를 단다.
- **`HUD.md:50`.** 칸은 표시만 한다고 쓴다. "Hiding the vanilla HUD" 에 핫바 예를 넣는다: `hide="minecraft:hotbar"`, `<item-grid from="0" count="9">`, `{player.slot - 1}`.
- **`Known-Limitations`.** 자기 인벤토리만 보인다, HUD 에서는 표시만, 1단계에는 클릭이 없다(2단계 범위는 9.6), 아이템은 `opacity`·`filter` 를 따르지 않는다, `player-model` 은 어떤 변환도 따르지 않는다, 핫바 줍기 애니메이션이 없다, 격자 이벤트의 `offsetX/Y` 는 변환을 따르지 않는다, 다른 모드는 이 칸을 모른다.
- **`Scripting.md:192`(ko :189).** `el.click()` 은 인벤토리 칸을 누르지 않는다(2단계).
- **`In-Game-Editor.md:41`.** "팔레트에 모든 내장 태그가 있다" 를 고치거나, 3단계에서 팔레트에 넣는다.
- **그대로 두는 것:** `UIML-Reference` "Slots"(248-249), `Home:12` 의 "item slots", `Java-API`.
- **게시 시기.** 1단계 코드가 들어가는 릴리스와 같이 게시한다. 먼저 게시하면 위키가 지금 동작(빈 틀)과 어긋난다(wiki-plan W5).

### 9.13 단계와 8절 순서

1. 8절 2번(보안 6-1~3, 6-4, 6-6, 6-7)은 그대로다.
2. 8절 3번(컨테이너 제거 커밋)에서 `ContainerWidgets` 는 javadoc 만 고친다(0단계).
3. 같은 릴리스에 두 커밋을 더한다: 3b = 1단계 + GameTest 1-7, 3c = 1b + GameTest 8-9.
4. 2단계는 따로 PR 로 한다: XSD 다시 만들기, GameTest 10-14. 6-4 의 `Replacement.explicit` 가 먼저 들어가 있어야 한다.
5. 3단계 항목과 들어갈 조건.
   - **숫자키·F 교체(SWAP).** `UiScreen.keyPressed` 의 실제 `KeyEvent` 로만, 대상은 `doc.hitTest` 로 찾은 상호작용 칸, 키 비교는 `KeyMapping.matches(KeyEvent)`(NeoForge 의 `isActiveAndMatches` 는 쓰지 않음), 커서가 비고 입력칸에 포커스가 없을 때, 버튼은 Inventory 번호 0-8 또는 40, GameTest 가 있을 때.
   - **더블클릭 모으기(PICKUP_ALL).**
   - **크리에이티브**(9.8 의 조건).
   - **2x2 제작 칸과 결과.** 1b 가 들어가 있고 서버 왕복 테스트가 있어야 한다.
   - **고정 스택 `item="id[components]"`.** `ItemParser` 를 쓰고 문자열마다 캐시하며, 레지스트리가 없으면 id 만 쓴다.
   - **기타:** `player-model look`, 번들 스크롤, 핫바 줍기 애니메이션(`item(owner, stack, …)` + `getPopTime`), 이벤트에 칸 번호 싣기, 편집기 팔레트, `uiux:inventory` 읽기 함수를 READ 로 나누기.
   - **하지 않음:** Q·THROW, 바깥 클릭 버리기, 드래그 분배. 아이템을 잃게 하거나 구현이 크고, 바닐라에 맡기는 원칙에 어긋난다.

### 9.14 정할 것

추천을 굵게 적었다.
1. **칸 번호 체계.** **(A) Inventory 숫자 0-40**: TagSpecs·XSD 가 그대로이고 `uiux:hud.hotbar`·명령 `container.N` 과 같은 번호다. (B) 바닐라 이름(`hotbar.0`, `armor.head`, `weapon.offhand`)을 ENUM 으로: 읽기 쉽지만 값이 80개쯤 되고 `slot` 형식이 바뀐다. (C) 숫자에 이름 별칭을 더한다. 추천: A 로 시작하고 요청이 있으면 C.
2. **이번 릴리스 범위.** **(A) 1단계·1b 를 컨테이너 제거와 같은 릴리스에, 2단계는 다음 릴리스에.** (B) 2단계까지 한 번에. (C) 표시 전용으로 끝낸다.
3. **2단계 클릭 범위.** **PICKUP·QUICK_MOVE 만.** 숫자키 교체는 3단계.
4. **대체 화면의 클릭.** **규칙 C 신뢰 비트와 같은 값.** 다른 안: 대체 화면에서는 늘 표시만.
5. **크리에이티브와 일시정지.** **2단계에서는 표시만**(9.7, 9.8). GameTest 로 확인한 뒤 연다. 싱글플레이의 일시정지 화면 대체에서는 클릭이 안 된다는 뜻이다.
6. **클래스 이름.** **`InventoryWidgets` 로 바꾼다.** 참조가 2곳뿐이다.
7. **api_demo.** **기존 player 페이지를 넓힌다**(테스트가 이미 그 페이지의 경고 0을 본다). 다른 안: 새 inventory 페이지.
8. **HUD 스크립트의 `uiux:inventory`(9.9-9).** **이 설계와 별개로 고친다.** WRITE 함수는 지금 화면의 문서에서만 받는다.
9. **1b 를 부르는 곳.** **팩 화면이 스스로 닫을 때만(믹스인 없음).** 다른 안: `removed()` 에 두고 `clientSideCloseContainer` 안의 호출만 믹스인으로 건너뛴다(포털·다른 모드 경로까지 덮음).

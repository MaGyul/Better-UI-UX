# 컨테이너 화면 대체 제거 계획

2026-11-19 결정:
- **메뉴 화면 대체는 남긴다.** 타이틀, 옵션과 그 하위 화면, 일시 정지, 월드·서버 선택, 채팅, 발전과제 등 슬롯이 없는 화면이다. 모드팩이 기본 화면을 바꾸는 데 쓴다.
- **컨테이너 화면 대체만 없앤다.** 인벤토리, 크리에이티브, 상자, 화로, 제작대, 모루, 모드 컨테이너처럼 슬롯이 있는 화면이다.

같은 날 처음에는 대체 기능 전체를 없애기로 했다가 범위를 좁혔다. 버그 대부분이 컨테이너 쪽에 몰려 있었다: 크리에이티브, 남는 슬롯 위치, 서버에 알리지 않는 닫기, 입력칸, 핫리로드, F8. 한편 메뉴 대체가 남으므로 그 보안 문제는 따로 고쳐야 한다(6절).

이 목록은 다음 단계를 거쳐 만들었다.
1. 코드를 컨테이너 전용과 메뉴 대체·다른 기능이 쓰는 것으로 나눴다(호출하는 곳까지 따라감).
2. 그 구분을 반박하는 검사를 따로 돌렸다.
3. code-issues 를 새 범위로 다시 분류했다.

줄 번호는 2026-11-19 기준이다. 경로에서 `mc26/…` 는 `backend-mc26/src/main/java/dev/magyul/betteruiux/mc26/`, `core/…` 는 `core/src/main/java/dev/magyul/betteruiux/core/` 이다.

## 1. 먼저 정할 것

추천을 앞에 적었다. 정해지면 "결정" 으로 바꾼다.

1. **막는 기준은 `MenuAccess`(추천)로 할지, `AbstractContainerScreen` 으로 할지.**
   - 서버 메뉴 위에서 도는 화면이 모두 `AbstractContainerScreen` 은 아니다. 바닐라 `LecternScreen` 은 `BookViewScreen` 을 상속하면서 `MenuAccess<LecternMenu>` 를 구현한다. 모드는 `MenuScreens.register` 로 `Screen & MenuAccess<M>` 이면 무엇이든 등록할 수 있다.
   - 이런 화면은 `VanillaScreens` 표에 없어 `class:` id 를 받으므로, 팩이 지금도 대체할 수 있다. 대체되면 살아 있는 메뉴 위의 일반 `UiScreen` 이 되고, `screen.close()` 가 `closeContainer()` 를 건너뛴다.
   - 26.3 클라이언트 jar 에서 `AbstractContainerScreen` 밖의 `MenuAccess` 구현은 `LecternScreen` 하나다.
2. **`vanilla-scale` 은 지운다(추천).**
   - 코드(`VanillaBinding.java:609-619`)는 일반적이지만 쓰는 곳은 `chest.uiml:7-8`, `furnace.uiml:9,13` 과 컨테이너 문서뿐이다.
   - 남기면 위키 `Replacing-Vanilla-Screens.md:279` 를 "Inside a bound element" 표로 옮긴다.
3. **`<player-model>` 은 남긴다(추천).**
   - 어느 화면·HUD 에서나 그려지는 일반 위젯이다.
   - `inventory.uiml` 이 없어지면 쓰는 곳도 테스트도 없으므로, api_demo 에 예제를 하나 넣는다.
   - `ContainerWidgets` 에서 다른 클래스로 옮길지는 선택이다.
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
- `mc26/…/widget/ContainerWidgets.java` — `item-slot`·`item-grid`(등록 23-24, `frame()`/`framed()` 28-37, 클래스 48-80, javadoc 11-14, 17)를 지운다. `player-model` 은 남긴다(1-3). `widget/package-info.java` 도 고친다.
- `core/…/doc/TagSpecs.java` — `item-slot`·`item-grid` 정의(120-122)와 18행 주석. `mod-widgets`, `player-model`, `alwaysAllowed()` 의 `vanilla` 접두어 허용(50)은 메뉴 화면이 쓰므로 남긴다.
- `docs/schema/uiml.xsd` — `./gradlew :core:generateUimlSchema` 로 다시 만든다(손으로 고치지 않음).
- `mc26/UiApi.java:88` — `player-model` 만 등록하고 "(컨테이너 화면)" 주석을 고친다.
- `mc26/…/script/module/InventoryModule.java:62` 등 주석과 api_demo `player.uijs:40`.
  - "팩 화면을 연 동안의 메뉴는 플레이어 인벤토리" 는 보장되지 않는다. 바닐라 컨테이너 위에 팩 화면을 열면 `AbstractContainerScreen.removed()` 는 `menu.removed()` 만 부르고 `player.containerMenu` 는 그대로다.
  - 모듈은 남긴다. `player.containerMenu` 를 읽고 `BuiltinModules.tick` 으로 전역에서 돈다.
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
  - `gt_screens` 매니페스트의 `replaces` 에 `minecraft:inventory`, `class:net.minecraft.client.gui.screens.inventory.InventoryScreen`, 크리에이티브 클래스(1-1 이 `MenuAccess` 면 lectern 도)를 넣는다.
  - `pauseIsReplaced` 가 만드는 월드에서 인벤토리를 연다.
  - 화면이 바닐라 클래스로 남는지, `ScreenReplacer.last()` 가 막기 결과를 보이는지 확인한다.
  - 기존 `subclassIsLeftAlone`(325-329)과 같은 방식으로 쓴다.
- `core/src/test/…/doc/ComponentTest.java:55,63` — 규칙 예로 쓴 `<item-slot slot="0">` 을 다른 태그로 바꾼다(코어만으로 통과하므로 선택). 위키 `UIML-Reference` "Slots" 예도 같이 바꾼다.
- 그대로 둔다: `ApiDemoClientGameTest`(`openVanilla` 남음), `ConfigScreenClientGameTest`(`[screens]` 남음), 나머지.

## 5. 문서

위키는 영어·한국어를 같이 고친다. `Replacing-Vanilla-Screens` 페이지는 남는다.

| 페이지 | 고칠 곳 |
|---|---|
| `Replacing-Vanilla-Screens` | 5행 "(title, pause, options, inventory, …)" → 메뉴 화면만 쓰고 "슬롯이 있는 화면은 대체하지 않는다" 문장을 넣는다. 화면 표의 플레이어 인벤토리·상자·화로 줄(41-43)을 지운다. "Screen ids" 의 `minecraft:inventory`·`container/<menu>` 줄과 `class:` 줄의 컨테이너 설명, "크리에이티브는 대체하지 않는다" 를 "컨테이너 화면은 대체하지 않는다" 로 고친다. 컨테이너 절과 `vanilla-slots`·`container-area` 를 지우고, 1-2 에 따라 `vanilla-scale` 도 지운다. 안쪽 앵커도 맞춘다 |
| `Built-in-Tags` | "Replaced and container screens" → "Replaced screens". `item-slot`·`item-grid` 줄을 지우고 `player-model` 은 표시 위젯 쪽으로 옮긴다 |
| `Script-Modules` | `uiux:inventory`(382행): `<item-slot>` 과 대체 링크를 빼고, 읽는 것은 `player.containerMenu` 라고 쓴다. "팩 화면에서는 플레이어 인벤토리" 라고 단정하지 않는다(2절) |
| `UIML-Reference` | "Slots" 의 `<item-slot slot="0">` 예 |
| `Known-Limitations` | "Replacing vanilla screens" 의 "크리에이티브는 아직" → "컨테이너 화면은 대체할 수 없다" |
| `Troubleshooting` | "A replaced vanilla screen stays vanilla" 표의 크리에이티브 줄 → 컨테이너 화면 줄. F8 절의 컨테이너 문장 |
| `Home` | 위젯 목록의 "item slots", "Replace vanilla screens" 의 inventory 예 |
| `FAQ` | 59-61행 질문의 "inventory" → "options", 답에 컨테이너 불가를 더한다. 67-68행(다른 모드 화면)에 컨테이너 예외 |

- 그대로 두는 페이지: `_Sidebar`, `Installation`, `Quick-Start`, `UI-Packs`, `HUD`, `Scripting`(단 6-4 에 따라 고침), `Error-Overlay`, `Java-API`, `Configuration`(6-4), `VS-Code-Extension` 등.
- 계획 문서(`docs/script-modules-plan.md` 의 M4·M6·`vanilla-slots`·레시피 책, `error-overlay-plan.md`, `media-audio-plan.md`, `uiml-plan.md`, `server-sync-plan.md`)에는 날짜를 단 "컨테이너 대체 제거" 기록만 더한다.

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
4. **대체 팩이 `[scripting] enabled` 와 상관없이 스크립트를 켜는 규칙**(`ScreenReplacer.java:187-191`). 지금은 대체 팩 스크립트가 LOCAL 출처로 WRITE 모듈 전부(8.1-2 `worlds.delete` 포함)를 쓴다. 191행만 지우면 스크립트가 목록 줄을 만드는 화면이 빈 채로 열린다: `option-list`(옵션 하위 8개), `select-world`, `multiplayer`, `advancements`(탭), `title`(스플래시·버전).
   - **A**: 모드 jar 팩(`Kind.MOD`)은 신뢰하고, `uiuxpacks/`·편집기 연결 폴더 팩은 `[scripting] enabled` 가 필요하다. 꺼져 있으면 `<script>` 가 든 화면만 바닐라로 둔다(로그 한 번, `/uiux screens` 에 "kept (scripts disabled)").
     - 단점: 위키가 안내하는 모드팩 방식(`uiux/vanilla` 를 `uiuxpacks/myvanilla` 로 복사해 고치기)이 조용히 깨진다. 복사본은 `Kind.FOLDER` 이고 그 화면 다섯 개에 `<script>` 가 있다. 모드팩이 `enabled = true` 를 넣으면 다른 로컬 UI 스크립트도 모두 켜진다.
   - **B**: 팩별 허락. `[screens] scriptPacks = "packs:x"`(모드팩이 미리 채움)나 매니페스트 `"scripts": true` 에 처음 한 번 묻기를 더한다. 범위는 정확하지만 묻는 UI 가 필요하고, 타이틀 화면 전에 묻기가 어색하다.
   - **C(추천)**: `[screens] packs` 에 **이름으로 적은 팩**과 모드 jar 팩은 그 자체로 허락으로 보고, `*` 로 들어온 팩은 `[scripting] enabled` 가 필요하다. `*` 에는 `uiuxpacks/` 에 떨어진 아무 zip 이 들어가기 때문이다. 지금 동작과 모드팩 방식이 유지되고, 1번이 토큰 읽기를 막으므로 남는 위험은 "이름으로 켠 로컬 팩이 로컬 스크립트 권한을 가진다" 뿐이다. 문서에 분명히 적는다.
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

## 8. 순서

1. 1절과 6-1(표 방식)·6-4(A/B/C) 결정.
2. 보안: 6-1~3, 6-4, 6-6, 6-7 테스트. 메뉴 대체를 계속 내보내므로 릴리스 전에 한다.
3. 컨테이너 제거: 2·3절 편집과 4절 테스트(막기 검사 포함)를 한 커밋으로. 호출하는 곳이 같이 바뀌어야 빌드된다.
4. `./gradlew :core:generateUimlSchema`, `./gradlew build`, Fabric GameTest(전체 약 8분, 마지막에 한 번), NeoForge 실행 확인(발전과제 `tabPage` 포함).
5. 위키(5절)·code-issues(7절)·계획 문서 기록.

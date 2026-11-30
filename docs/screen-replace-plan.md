# 화면 대체 수정 계획

메뉴 화면 대체와 컨테이너 화면 대체를 모두 남기고, 점검에서 나온 버그를 고치는 계획이다.
- 메뉴 화면: 타이틀, 옵션과 그 하위 화면, 일시정지, 월드·서버 선택, 채팅, 발전과제처럼 슬롯이 없는 화면.
- 컨테이너 화면: 인벤토리, 상자, 화로, 제작대, 모드 컨테이너처럼 슬롯이 있는 화면. `UiContainerScreen` 이 원래 메뉴를 그대로 쓰고, 슬롯 입력과 아이템 그리기는 바닐라에 맡긴다.

**결정의 흐름**
- 2026-11-19: 화면 대체 기능 전체를 없애기로 했다가, 컨테이너 화면 대체만 없애는 것으로 좁혔다. 버그 대부분이 컨테이너 쪽에 몰려 있었다(크리에이티브, 남는 슬롯 위치, 서버에 알리지 않는 닫기, 입력칸, 핫리로드, F8). 메뉴 대체가 남으므로 그 보안 문제는 따로 고치기로 했다.
- 2026-11-20 오전: 옛 계획의 1-1(`MenuAccess` 로 막기)과 6-4(스크립트 신뢰 규칙 C)를 정했다. `<item-slot>`·`<item-grid>`·`<player-model>` 은 화면 대체가 아닌 UI 에서도 쓰게 남기기로 했다.
- **2026-11-20: 컨테이너 화면 대체도 남긴다.** 바닐라 인벤토리나 상자의 겉모습을 바꿀 수 없으면 "더 나은 UI/UX" 의 목적에 맞지 않는다. 대체를 살리고 버그를 고친다. 제거 작업은 하지 않는다.
- 2026-11-20: 이 계획의 1절(1-1~1-10), 7-1 의 확장 방식, 8.14 를 모두 추천안으로 정했다.

**옛 계획에서 살아 있는 것**
- 메뉴 대체의 보안 수정(7절). 컨테이너 문서가 읽는 필드를 허용 목록에 더하고 `vanilla-scale` 을 남기도록 고쳤다.
- 스크립트 신뢰 규칙 C(7-4). 같은 코드를 거치므로 컨테이너 대체 스크립트에도 적용된다.
- 세 태그를 일반 UI 에서도 쓰는 설계(8절). 컨테이너 대체의 뜻(메뉴 슬롯 번호)과 함께 서도록 번호 체계를 다시 정했다.
- 옛 1-1 의 `MenuAccess` 막기는 컨테이너가 아닌 `MenuAccess` 화면만 막는 것으로 좁혔다(1-3).

**만든 방법**
1. 컨테이너 대체 코드를 갈래(수명·닫기, 입력, 배치·그리기, 대체 범위, 태그, 개발 도구)로 나눠 점검했다. 갈래마다 찾는 쪽과 반박하는 쪽을 따로 두었고, 98건이 나왔다.
2. 겹치는 것을 합쳐 항목으로 묶었다. 비평 단계에서 빠진 것을 더하고, 서로 부딪히는 고칠 방향을 하나로 맞췄다.
3. 줄 번호와 바닐라 API 는 코드, 디컴파일한 소스, Loom jar 의 javap 로 다시 확인했다.

**적는 법**
- 줄 번호는 2026-11-20 기준이다. "확인" 은 코드·mcsrc·javap 로 직접 확인한 것, "추정" 은 읽고 추정했지만 게임에서 재현하지 않은 것이다.
- `mcsrc/…` 는 디컴파일한 26.3 소스(NeoForge 패치 포함, 저장소 밖)다. Fabric 시그니처는 Loom jar 를 javap 로 따로 확인했고 "javap" 로 적었다.
- 경로에서 `mc26/…` 는 `backend-mc26/src/main/java/dev/magyul/betteruiux/mc26/`, `core/…` 는 `core/src/main/java/dev/magyul/betteruiux/core/` 이다. 경로 없이 쓴 파일은 아래에 있다.
  - `mc26/…/screen/`: `ScreenReplacer`, `ShadowScreen`, `UiContainerScreen`, `UiScreen`, `VanillaScreens`, `VanillaBinding`, `UiHostScreen`, `UiErrorScreen`, `DevErrors`, `ScreenHooks`
  - `mc26/…/`: `UiApi`, `UiOpener`, `render/McGfx`, `render/MediaPlayers`, `hud/HudManager`, `bridge/GameBridge`, `sync/ClientSync`, `widget/ContainerWidgets`, `editor/EditorBackend`, `script/ScriptBridge`
  - `mc26/…/script/module/`: `ScreenModule`, `GameModule`, `InventoryModule`, `KeybindsModule`, `BuiltinModules`
  - `core/…/doc/`: `UiDocument`, `UiElement`, `UiWidget`, `BuiltinWidgets`, `MoreWidgets`, `TagSpecs`, `UiValidator`, `UiDirectives`, `UiDocumentLoader`, `ErrorOverlay`, `UiFileWatcher`
  - `core/…/`: `render/ScreenBackground`, `render/UiPainter`, `render/InkBounds`, `layout/LayoutEngine`, `layout/LayoutBox`, `script/ScriptDom`, `diag/ErrorView`
- "호스트" 는 `UiContainerScreen` 자신, "원래 화면" 은 `shadow.original`, "그림자 화면" 은 그것을 감싼 `ShadowScreen` 이다.
- "옛 계획" 은 커밋 f065b73 의 `docs/container-replace-removal.md`(컨테이너 화면 대체 제거 계획)다. `git show f065b73:docs/container-replace-removal.md` 로 본다. "옛 계획 :N" 은 그 판의 줄 번호다. 옛 1-5절(제거 작업)과 7-8절(code-issues 영향, 순서)은 버렸고, 옛 6절은 7절로, 옛 9절은 8절로 옮겨 고쳤다.
- 2-6절과 10절의 각 항목 제목에 확인·추정, 심각도, 이어진 code-issues 번호를 적었다. "새로 찾음" 은 code-issues 에 없던 것이고, 새 번호는 11절에 있다.

## 1. 정한 것

2026-11-20 에 모두 추천안으로 정했다. 고른 안을 앞에 두고 "결정" 으로 표시했다. 고르지 않은 안과 그 이유는 나중에 다시 볼 때를 위해 남긴다. 7-1 의 확장 방식과 8.14(태그)도 같은 날 정했다.

1-1. **하위 클래스가 자기 입력을 가진 컨테이너 화면을 대체하나.**
- 물음: 마법 부여대, 석재 절단기, 베틀, 상인, 제작기, 모루, 대부분의 모드 기계 화면처럼 하위 클래스가 입력·슬롯·그리기 처리를 따로 가진 화면이다(2.3). 신호기, 대장장이 작업대, 양조기, 숫돌, 지도 제작대는 틱이나 배경만 따로 가지므로 어느 안이든 3.3(틱 위임)과 5.6(`use=vanilla`)이 덮는다.
- **A — 결정(2026-11-20)**: 기본은 바닐라로 둔다. 클래스 사슬이 입력·슬롯 메서드를 선언했는지로 막는다(1단계). 꾸미고 싶은 팩은 `vanilla-slots="true" vanilla-input="true"` 꾸미기 모드를 켠다(2단계, 나중, 선택). 이때 원래 화면이 입력과 앞쪽 그리기를 모두 하고 문서는 배경만 그린다.
- B: 늘 바닐라로 둔다. 막기만 하고 켜는 방법이 없다.
- C: 대체하고 빠진 것을 하나씩 옮긴다. `CrafterScreen` 에 리플렉션 `slotClicked`, `uiux:inventory.button(id)`, 모루용 연결 키 전달, 상인 단추용 임시 `extractContents`.
- 이유: A 는 "바닐라에 맡긴다" 원칙을 따른다. 다시 구현하는 것이 없어 버전마다 바뀌는 화면별 코드가 없다. 지금의 조용한 고장과 아이템이 엉킬 수 있는 문제를 막고, 내장 팩은 영향이 없다. C 는 화면마다, 버전마다 바닐라 동작을 베끼고, 위젯이 아닌 조작(마법 부여 줄, 석재 절단기·베틀 목록)은 그래도 반쯤만 된다. B 는 가장 작지만 이 화면들을 꾸밀 길이 없다.
- 1단계는 메서드 이름이 아니라 정확한 시그니처로 맞춰야 한다. 이름만 보면 말·노틸러스 화면이 바닐라로 남아 위키에 실을 화면 표와 어긋난다(2.3).

1-2. **크리에이티브 인벤토리를 대체할 수 있게 하나.**
- **A — 결정(2026-11-20)**: 하지 않는다. `CreativeModeInventoryScreen` 과, `hasInfiniteMaterials` 인 동안의 `InventoryScreen` 을 형식으로 막는다. `class:` 로 크리에이티브 클래스를 적어도 무시하고 경고한다(2.1).
- B: 1-1 A 의 꾸미기 모드에서만 `class:` 로 허락한다. 1-1 의 2단계가 먼저 있어야 한다.
- C: 완전히 지원한다.
- 이유: 크리에이티브 화면은 클라이언트 전용 `ItemPickerMenu` 위에서 돌고, 클릭을 클라이언트에서 처리해 생성 칸 패킷을 보낸다. 대체하려면 그 동작을 다시 구현하거나 서버 불일치와 리스너 누수를 안고 가야 한다. 튕김을 고치는 데도 어차피 형식 검사가 필요하다.

1-3. **슬롯 없는 `MenuAccess` 화면(독서대 등)을 대체하나. 옛 계획에서 이미 정한 1-1 을 바꾸는 것이다.**
- 2026-11-20 오전에 정한 옛 계획 1-1 은 "`MenuAccess` 로 막는다" 였다(옛 계획 :24). 컨테이너 대체가 남으므로 그대로 두면 모든 컨테이너 화면이 막힌다. 새 안이 아니라 정한 항목을 좁히는 것이다.
- **A — 결정(2026-11-20)**: `AbstractContainerScreen` 이 아닌 `MenuAccess` 화면만 막는다. 바닐라 `LecternScreen` 과 `MenuScreens` 로 등록한 모드의 `Screen & MenuAccess` 다(2.4).
- B: 허락한다. 3.1 이 들어가면 메뉴를 닫아 주고 Esc 는 이미 위임된다. 쪽 내용은 `vanilla-paint` 나 `vanilla-input` 이 있어야 보인다.
- 이유: 옛 계획 1-1 결정의 뜻과 맞다. `BookViewScreen` 은 내용을 위젯 밖에서 그리므로 `vanilla-paint`·`vanilla-input` 없이는 대체해도 보이는 것이 거의 없다. B 는 3.1 뒤에는 코드가 더 필요 없으므로 나중에 켤 수 있다.

1-4. **`<item-slot>`·`<item-grid>` 의 번호는 무엇을 뜻하나.** 8.14 의 1번과 같은 결정이다.
- 컨테이너 대체가 남으면서 옛 계획 9.2 의 "Inventory 번호 0-40" 과 지금 코드의 "메뉴 번호" 가 부딪친다. 옛 계획대로 넣으면 칸마다 스택이 두 번 그려지고(상자 0번에 핫바 0번도 그림, `InventoryMenu` 0번은 제작 결과), 큰 상자(메뉴 번호 89까지)가 41 로 잘리고, 핫바가 한쪽에서는 36-44, 다른 쪽에서는 0-8 이 된다. 세부는 8.2.
- **3 — 결정(2026-11-20)**: 어디서나 메뉴 번호, 컨테이너 화면 밖에서는 `player.inventoryMenu`. 여기에 `numbering="inventory"` 를 더하고 같은 메뉴에서 `AbstractContainerMenu.findSlot` 으로 푼다.
- 1: 문맥에 따라 뜻이 바뀐다. 컨테이너 화면에서는 메뉴 번호, 그 밖에서는 Inventory 0-40.
- 2: 어디서나 메뉴 번호만.
- 4: `inventory-slot`·`inventory-grid` 태그를 따로 둔다.
- 이유: 기존 컨테이너 팩과 내장 팩이 그대로 돈다. 해석기 하나가 배치와 그리기를 함께 맡는다. Inventory 번호를 어디서나 쓸 수 있고, 컨테이너 화면 안에서는 열린 메뉴의 실제 슬롯으로 풀려 바닐라가 그대로 그리고 누른다. 마크업에 드러나므로 lint·XSD·VS Code 가 검사할 수 있다. 1 은 모호하고 검사할 수 없다. 2 는 상자 크기가 달라지면 플레이어 인벤토리 컴포넌트를 함께 쓸 수 없다. 4 는 3 에 태그와 문서만 두 배다.
- 바뀌는 점: 1단계 스택 그리기는 컨테이너 화면 밖(HUD, 팩 화면)의 모습을 바꾼다. 옛 계획 9절의 의도대로다.

1-5. **유령 컨테이너 감시(3.2)를 어디까지 하나.**
- **A — 결정(2026-11-20)**: 우리 경로만 무장한다. 우리 화면의 `removed()` 와, 우리 API 가 컨테이너 위에 화면을 열 때다.
- B: 조건 없이 감시한다. 화면이 없는데 `containerMenu != inventoryMenu` 면 늘 닫는다. 다른 모드가 남긴 유령도 치운다.
- 이유: 바닐라에는 화면 없이 컨테이너가 남는 상태가 없으므로 B 도 바닐라와 맞는다. 하지만 잠깐 `setScreen(null)` 했다가 같은 메뉴를 다시 여는 다른 모드의 동작을 바꾸고, 그 영향을 확인하지 않았다. A 로 시작하고 넓힐 수 있게 둔다.

1-6. **`container-area` 가 없는 자유 배치 문서의 GUI 영역(5.0 `guiArea()`).**
- **A — 결정(2026-11-20)**: 슬롯을 놓은 요소 전부의 가장 가까운 공통 조상(뿌리 `<screen>` 제외)의 상자. 없으면 지금처럼 슬롯 사각형 + 8.
- B: 지금처럼 슬롯 사각형 + 8.
- 이유: 보통 공통 조상이 패널이라 패널의 제목줄·여백을 눌러도 든 아이템을 떨어뜨리지 않는다(4.1). 바뀌는 점: JEI/REI/EMI 가 보는 GUI 사각형(`leftPos`/`imageWidth` …)도 커진다. 화면 전체를 감싼 가운데 정렬 요소가 공통 조상이면 빈 곳을 눌러도 버리지 않는다. 해는 없다.

1-7. **가려진 칸을 어떻게 하나(5.4).**
- **A — 결정(2026-11-20)**: 칸 가운데의 맨 위 상자(`hit()`, `pointer-events:none` 은 건너뜀)가 그 칸이나 그 자손이 아니면 화면 밖으로 보내고 한 번 `doc.warn` 한다. 칸 위에 장식 그림을 얹는 팩은 `pointer-events:none` 을 써야 한다.
- B: 가림은 보지 않고 잘라내기·숨김·변환만 본다.
- 이유: 가려진 칸이 살아 있으면 보이지 않는 칸이 눌린다. 다만 A 는 기존 팩이 격자 위에 얹은 장식 아래의 칸을 없앨 수 있다.

1-8. **대체된 컨테이너 화면의 핫리로드(6.2).**
- **A — 결정(2026-11-20)**: 같은 호스트에서 문서만 바꾼다. 감시자는 `init()` 에서 시작하고, 그림자 화면 unbind/bind 와 슬롯 되돌리기를 하고, 메뉴는 건드리지 않는다.
- B: 같은 원래 화면으로 새 `UiContainerScreen` 을 만들어 `setScreen` 한다.
- C: 한계로만 적는다.
- 이유: A 는 `UiScreen.reload` 와 같은 모양이고 메뉴·서버를 건드리지 않는다. 인스턴스가 그대로라 JEI 상태와 부모가 유효하고, 위키의 약속이 맞게 된다. B 는 `removed`/`added` 와 `menu.removed` 를 돌리고 그림자 화면을 다시 만들며 문서·스크립트 상태를 잃는다. C 는 오류 패널이 닫히지 않는다.

1-9. **컨테이너 화면의 F8(6.4).**
- **B — 결정(2026-11-20)**: 지금은 안내만(1단계). 컨테이너 팩이 필요로 할 때 `EditorBackend.Host` 로 제자리 편집기(2단계). 편집 중에는 바닐라 슬롯·아이템을 숨기고 입력을 모두 편집기로 보낸다.
- A: 안내만(`/uiux edit <id>`).
- C: 컨테이너를 자식처럼 뒤에 두고 일반 `UiScreen` 편집기를 연다.
- 이유: 안내는 싸고 조용한 실패와 위키의 약속을 바로 고친다. 제자리 설계는 편집 중 아이템을 옮길 수 없게 하고 나갈 때 컨테이너를 제대로 닫는다. C 는 미리보기에 바닐라 슬롯이 없고 부모·닫기 왕복이 는다.

1-10. **바닐라 메뉴용 모드 직속 화면이 계속 바닐라 메뉴 id 를 받나(2.5).**
- **A — 결정(2026-11-20)**: 문서에 적힌 지금 동작을 둔다. 우리 `UiHostScreen` 만 빼고(2.2) 어긋난 클래스 javadoc 을 고친다.
- B: 바닐라가 아닌 클래스는 `minecraft` 가 아닌 메뉴 이름공간에서만 메뉴 id 를 받고, `InventoryMenu` 에는 받지 않는다.
- 이유: javadoc·위키에 적힌 동작이고 걸리는 모드가 알려지지 않았다. B 는 그런 화면을 일부러 꾸미는 팩을 조용히 멈출 수 있다. 실제 충돌이 나오면 다시 본다.

## 2. 어떤 화면을 대체하나

### 2.0 공통: `build()` 가 이유를 함께 돌려준다
- `build()` 안에서 `last` 를 정해도 `intercept` 의 `ScreenReplacer.java:144`(`out == next ? "kept (" + pack + ")" : "replaced by …"`)가 덮어쓴다. 그래서 2.1·2.3 의 이유가 `/uiux screens` 와 GameTest 에 보이지 않는다.
- 고칠 방향: `build()` 가 `record Built(Screen screen, String reason)` 를 돌려주고, 144행은 `reason` 이 있으면 그것을 쓴다.

### 2.1 크리에이티브에서 E 를 누르면 게임이 튕기고, `class:` 로 크리에이티브 화면이 대체된다 — 확인 (심각도 높음, code-issues 2.4·8.5-1)
- 문제(재현)
  1. 내장 팩과 `[screens]` 를 켠 크리에이티브 월드에서 E. 다음 틱에 두 로더 모두 튕긴다.
     - `mcsrc/…/Minecraft.java:1993-1999` 가 `InventoryScreen` 을 열고, `intercept` 에는 형식 검사가 없다.
     - `build` 의 `shadow.init`(178)이 `InventoryScreen.init` 의 크리에이티브 분기를 탄다. 그 안의 `setScreen(creative)` 는 `busy=true` 라 가로채기를 지나가고, `AbstractRecipeBookScreen.init` 을 건너뛰어 `RecipeBookComponent.book` 이 null 로 남는다.
     - `build` 는 그래도 `UiContainerScreen` 을 돌려준다. 다음 틱 `containerTick` 의 `rb.tick()` → `isVisibleAccordingToBookData` 가 NPE 를 던지고, `Gui.tick` 에는 막는 곳이 없다(javap `Gui.tick` 오프셋 157, `wrapScreenError` 없음).
     - 1대1(`vanilla-slots`) 문서만 튕기고 내장 문서는 모두 1대1 이다. 1대1 이 아닌 문서는 서바이벌 UI 를 보이고, 클라이언트 `containerMenu` 는 `ItemPickerMenu` 라 클라이언트와 서버가 어긋난다.
  2. `replaces` 에 `class:…CreativeModeInventoryScreen` 을 적으면 `ItemPickerMenu`(containerId 0) 위에 `UiContainerScreen` 이 생긴다.
     - 서버는 그 번호를 `inventoryMenu` 에 적용한다(0 결과, 1-4 제작, 5-8 갑옷, 9-44 주 인벤토리·핫바, 45 왼손).
     - 열 때마다 `CreativeInventoryListener` 하나가 샌다. `ShadowScreen` 이 `original.removed` 를 건너뛰기 때문이다. 샌 리스너마다 `ServerboundSetCreativeModeSlotPacket` 이 한 번씩 더 간다.
  3. NeoForge: `Gui.setScreen` 이 `Opening` 전에 `old` 를 잡는다(mcsrc `Gui.java:257`). 안쪽 `setScreen` 이 크리에이티브를 올리고, 바깥 호출이 271 에서 `removed()` 없이 덮어쓴다(리스너 누수, `containerMenu` 가 `ItemPickerMenu` 에 남음). 그리고 `old.removed()` 를 두 번 부른다(264-268). Fabric 은 안쪽 화면을 제대로 지운다(javap `Gui.setScreen` 49-77).
  - 점검 중 나온 "핫바 46-53 이 `ReportedException` 으로 튕긴다" 는 틀렸다. 클라이언트 메뉴는 슬롯 54개의 `ItemPickerMenu` 라 예외가 없고, 서버는 `isValidSlotIndex` 로 거절하고 debug 로그만 남긴다(`mcsrc/…/ServerGamePacketListenerImpl.java:2052-2058`).
- 근거
  - `ScreenReplacer.java:125-143, 178, 192-197`, `ShadowScreen.java:100, 211-221`, `UiContainerScreen.java:195-199, 320-321, 365-369`, `VanillaScreens.java:92, 102, 109`, `uiux/vanilla/manifest.json:23`, `inventory.uiml:1`.
  - `mcsrc/…/InventoryScreen.java:51-62`, `AbstractRecipeBookScreen.java:31-37`, `RecipeBookComponent.java:116-121, 215-217, 295-297`, `CreativeModeInventoryScreen.java:125, 376-378, 402-407, 953-954`, `MultiPlayerGameMode.java:495-508`, `ServerGamePacketListenerImpl.java:2045-2058`, `Gui.java:120-122, 257-271`(NeoForge).
  - 지금 GameTest 는 서바이벌에서만 돈다(`ScreenReplaceClientGameTest.java:364, 394`).
- 고칠 방향(1-2 A). 세 가지가 모두 3.3 보다 먼저 들어가야 한다. 3.3 뒤의 `original.tick()` 도 `AbstractRecipeBookScreen.containerTick` 으로 같은 NPE 에 닿는다.
  1. `ScreenReplacer.intercept` 에 형식 검사. `r == null` 반환(139-142) 뒤, `build`(143) 앞에 둔다. 그래야 팩이 그 화면을 노릴 때만 `/uiux screens` 가 "kept (creative)" 를 보인다.
     ```java
     Minecraft mc = Minecraft.getInstance();
     if (next instanceof CreativeModeInventoryScreen
             || (next instanceof InventoryScreen && mc.player != null && mc.player.hasInfiniteMaterials())) {
         last = new Last(id, next.getClass().getName(), "kept (creative)");
         return next;
     }
     ```
     - id 가 아니라 클래스로 보므로 두 경로가 모두 닫힌다. 바닐라 `InventoryScreen.init` 이 크리에이티브로 넘기는 호출은 바쁘지 않은 `intercept` 를 그대로 지나간다.
     - `Player.hasInfiniteMaterials` 는 두 로더에서 public 이다(javap).
     - 팩이 크리에이티브 클래스를 적었으면 한 번 경고한다.
  2. 방어 검사: `UiContainerScreen.recipeBook()` 은 `reflectGet(c, RecipeBookComponent.class, "minecraft") != null` 일 때만 책을 돌려준다. 이 protected 필드는 두 jar 에 있다. `init` 에서 일찍 빠지는 모드의 `AbstractRecipeBookScreen` 화면도 막는다.
  3. `build` 의 안쪽 `setScreen` 그물: `shadow.init`(178) 바로 앞에서 `Screen before = mc.gui.screen()` 을 잡는다. 뒤에 `mc.gui.screen() != before` 면 한 번 로그를 남기고 `new Built(mc.gui.screen(), "abandoned (screen changed during init)")` 를 돌려준다(2.0). 144행이 "replaced by …" 로 적지 않게 하려는 것이다.
     - `UiApi.fireOpened`(188)와 호스트 생성자보다 먼저라 스크립트가 시작하지 않는다.
     - Fabric 에서 이미 열린 화면을 돌려주면 `added()`·`init` 이 한 번 더 돌지만 해는 없다.
     - NeoForge `BetterUiuxNeoForgeClient.java:52-55`:
       ```java
       Screen cur = e.getCurrentScreen();
       Screen next = ScreenReplacer.intercept(e.getNewScreen());
       if (Minecraft.getInstance().gui.screen() != cur) { e.setCanceled(true); return; }
       if (next != e.getNewScreen()) e.setNewScreen(next);
       ```
     - `ScreenEvent.Opening` 은 `ICancellableEvent` 이고 `getCurrentScreen` 이 있다(neoforge-26.3.0.101 javap). 취소하면 `Gui.setScreen` 이 `old.removed()` 전에 돌아온다(mcsrc `Gui.java:257-260`).
- 테스트(Fabric, `pauseIsReplaced` 월드, `containers()` 전, 내장 팩 켬)
  - `runCommand("gamemode creative @a")` 뒤 `hasInfiniteMaterials` 를 기다린다.
  - 검사 자체: `Screen s = new InventoryScreen(mc.player)` 에 대해 `ScreenReplacer.intercept(s) == s` 이고 `last().result()` 가 `"kept (creative)"` 로 시작한다. `init` 을 돌리지 않으므로 안쪽 화면이 열리지 않는다.
  - `keyInventory` 를 누르고(변형: `setScreen(new InventoryScreen(player))`) 10틱 기다린다. 화면이 `CreativeModeInventoryScreen` 이고 `UiContainerScreen` 이 아니다.
    - E 뒤의 `last()` 는 보지 않는다. 바닐라의 안쪽 `setScreen(creative)` 가 "not replaced" 로 덮어쓴다. 필요하면 `Last` 를 최근 N 개 기록으로 바꾼다.
  - Esc 뒤 `containerMenu == inventoryMenu`.
  - `gt_screens` 의 `replaces` 에 `class:…CreativeModeInventoryScreen` 을 넣는다. 화면이 바닐라로 남고, 3번 열고 닫아도 `inventoryMenu` 의 `containerListeners`(리플렉션) 수가 그대로다.
  - 끝에 `gamemode survival` 로 돌리고 E: `replacedAny == minecraft:inventory`.
  - 지금은 첫 틱에 튕긴다.
- 위키: `Replacing-Vanilla-Screens.md:103, 110`(ko :102, 109): `minecraft:inventory` 는 크리에이티브 밖에서만 쓰이고, 크리에이티브 인벤토리는 `class:` 로도 대체하지 않는다. `Known-Limitations.md:46`, `Troubleshooting.md:56`(ko 같은 줄).

### 2.2 대체된 컨테이너 화면으로 돌아오면 다시 대체된다 — 확인 (심각도 높음, 새로 찾음, code-issues 8.5-11 과 이어짐)
- 문제(재현)
  - `intercept` 는 `next instanceof UiScreen` 만 건너뛴다(126). `UiContainerScreen` 은 상위 클래스가 `AbstractContainerScreen` 이라 `VanillaScreens.containerId` 가 직속 모드 화면으로 보고 메뉴 id 를 준다.
  - 그래서 `setScreen(같은 호스트)` 면 `build` 가 옛 호스트를 새 `ShadowScreen` 으로 감싸고(옛 호스트의 `resize` → `repositionElements`) 같은 메뉴 위에 두 번째 호스트를 만든다.
  - 잃는 것
    - `recipeBook()`·`paintEffects` 는 원래 화면이 `AbstractRecipeBookScreen`/`InventoryScreen` 이어야 하므로 레시피 책과 효과가 사라진다. `#recipe-book`(`type:ImageButton`)은 `VanillaBinding.java:485-489` 가 숨긴다.
    - `followShadow` 가 얼어붙은 `leftPos` 를 베낀다.
    - 옛 인스턴스의 `added()` 가 돌지 않아 스크립트가 죽고 문서를 다시 읽는다.
  - 왕복마다 겹이 는다. 정적 `ShadowScreen.initializing`/`earlySnapshot`(42-43, 96-107)에 다시 들어가 바깥 분류가 위젯을 잘못 판단한다. 다른 모드 위젯은 안쪽 그림자 화면에 남고 `/uiux screens` 가 틀린 화면을 보인다.
  - 계기
    - 자식 화면의 Esc 가 `setScreen(parent)`(`UiScreen.java:630`. `ScreenModule.java:160-169`, `UiOpener.java:96-98` 로 엶).
    - `UiErrorScreen.onClose`(84, 부모는 `DevErrors.java:72`).
    - `game.openScreen("minecraft:options")`(`GameModule.java:121-133`, 내장 팩이 옵션을 대체, `manifest.json:12`) 뒤의 `OptionsScreen.onClose`(96-98).
    - `game.openLink` 의 `ConfirmLinkScreen`(73-78).
    - 앞 인스턴스로 돌아가는 JEI/REI/EMI(추정).
- 근거: `ScreenReplacer.java:126, 143, 156-197`, `VanillaScreens.java:100-116`, `ShadowScreen.java:42-43, 96-107`, `UiContainerScreen.java:202-214, 366, 392`, `VanillaBinding.java:485-489`, `GuiScreenMixin.java:16-19`, `BetterUiuxNeoForgeClient.java:52-55`.
- 고칠 방향
  - `ScreenReplacer.java:126`: `if (next == null || next instanceof UiHostScreen || busy) return next;`
  - `VanillaScreens.containerId` 맨 앞: `if (screen instanceof UiHostScreen) return null;`
  - 둘 다 필요하다. 뒤의 것만 두면 팩이 `class:…UiContainerScreen` 을 노릴 수 있다.
  - 돌아오는 길은 바닐라 그대로다. `added()`(291-300)가 스크립트와 그림자 화면을 다시 붙이고, `Screen.init(w,h)` → `repositionElements` → `shadow.init`·`rebuildWidgets` → `init()` 이 배치를 다시 한다(279).
  - `docPressed` 도 지운다(4.7). `/uiux screens` 는 6.1 에서 고친다.
  - 순수 Java 라 두 로더가 같다.
- 테스트: `containers()` 에서 인벤토리가 대체된 뒤(395) `first = mc.gui.screen()`, `setScreen(new OptionsScreen(first, mc.options))`, Esc.
  - `mc.gui.screen() == first` 이고 `first.shadow().original instanceof InventoryScreen`.
  - `#recipe-book` 이 연결돼 있고, 누르면 원점이 옮겨진다(407-411 처럼). 스크립트가 남긴 표시가 그대로다.
  - 변형: `UiOpener.openChild("packs:gt_screens/title", first)` 뒤 `onClose`. `DevErrors`/`UiErrorScreen` 경로.
- 위키: `Replacing-Vanilla-Screens.md:236`(ko :234): "같은 대체 화면이 다시 열린다" 가 컨테이너 화면에도 맞다고 적는다.

### 2.3 하위 클래스가 자기 입력·슬롯 처리를 가진 컨테이너 화면이 대체되면 고장 난다 — 확인 (심각도 높음, 새로 찾음)
- 문제(재현)
  - 호스트는 `AbstractContainerScreen` 을 상속한다. 문서가 쓰지 않은 입력은 호스트 자신의 `super` 로 간다: `mouseClicked` 504, `mouseReleased` 516, `mouseDragged` 526, `mouseScrolled` 533, `keyPressed` 545, `slotClicked` 436-441. 원래 화면의 재정의는 돌지 않는다.
  - 입력은 연결된 위젯(496)과 외래 덮개 위젯(489)에만 넘어가고, `extractLabels` 는 비어 있다(341).
  - 안 되는 것
    - `EnchantmentScreen.mouseClicked` 의 줄(77-91, `handleInventoryButtonClick`).
    - `StonecutterScreen` 의 제작법 격자와 스크롤(137-198).
    - `LoomScreen`(189-256, `hasClickedOutside` 포함).
    - `MerchantScreen` 스크롤·드래그(250-300). `TradeOfferButton` 은 `extractContents` 에서만 보이게 되는데(217, 307) `VanillaBinding.java:864` 는 visible 을 요구한다.
    - `CrafterScreen` 의 `slotClicked`·`extractSlot`·`extractRenderState`(40-59, 77-93, 100-110).
    - `AnvilScreen.keyPressed`(71-79)와 글자(96-121).
  - 경고가 없고, 위키는 모든 메뉴 id 를 대체할 수 있다고 한다(:104). 스크립트로 메울 수도 없다. `uiux:inventory` 에 단추 호출이 없다.
  - 영향 없음(재정의를 선언하지 않음): `ContainerScreen`, 셜커, 호퍼, 발사기, 제작대, 화로들, 양조기, 지도 제작대, 숫돌, 신호기·대장장이 작업대(둘 다 틱 위임 필요, 3.3), 말·노틸러스, `InventoryScreen`(`mouseReleased` 만, 153-160). 내장 팩도 영향이 없다.
- 근거: `UiContainerScreen.java:48, 341, 436-441, 489, 496, 504-545`, `VanillaBinding.java:167-209, 849-851, 864`, `InventoryModule.java:27, 148-221`, `ScreenReplacer.java:174, 188, 192-198`, `mcsrc/…/EnchantmentScreen.java:77-91`, `StonecutterScreen.java:137-198`, `LoomScreen.java:189-256`, `MerchantScreen.java:217, 250-307`, `CrafterScreen.java:40-110`, `AnvilScreen.java:71-121`, `InventoryScreen.java:153-160`.
- 고칠 방향(1-1 A)
  - 1단계(지금): 바닐라로 두는 검사. `ScreenReplacer.build` 의 스크립트 실행기 검사(173) 뒤, `new ShadowScreen`(174) 앞에 둔다. 그래야 두는 화면에 `shadow.init`·`fireOpened` 가 돌지 않는다.
    - `original.getClass()` 부터 `AbstractContainerScreen`·`AbstractRecipeBookScreen` 직전까지(둘은 빼고) 올라가며, 클래스마다 `c.getDeclaredMethod(name, paramTypes)` 로 정확한 시그니처를 찾는다. `NoSuchMethodException` 은 잡는다.
      - `mouseClicked(MouseButtonEvent, boolean)`, `mouseReleased(MouseButtonEvent)`, `mouseDragged(MouseButtonEvent, double, double)`, `mouseScrolled(double, double, double, double)`
      - `keyPressed(KeyEvent)`, `charTyped(CharacterEvent)`
      - `slotClicked(Slot, int, int, ContainerInput)`, `extractSlot(GuiGraphicsExtractor, Slot, int, int)`, `hasClickedOutside(double, double, int, int)`
      - `extractTooltip(GuiGraphicsExtractor, int, int)`, `extractContents(GuiGraphicsExtractor, int, int, float)`
      - `InventoryScreen.mouseReleased` 는 건너뛴다.
    - 이름만 보면 안 된다. `AbstractMountInventoryScreen` 이 `extractSlot(GuiGraphicsExtractor, int, int)` 오버로드를 선언해(mcsrc :50, javap) 말·노틸러스가 바닐라로 남는다. `BeaconScreen` 의 `extractContents` 는 안쪽 클래스 `BeaconScreenButton` 것이라 신호기는 맞게 분류된다.
    - 찾으면 원래 화면을 돌려주고 이유 `"kept (screen has own input: <methods>)"` 를 2.0 의 `Built` 로 넘긴다. 경고 로그 한 번, 개발 진단 하나. 2단계 전에는 "not supported yet" 이라 쓰고 `vanilla-input` 을 권하지 않는다.
    - 26.x 는 난독화가 없어 메서드 이름이 안정적이다. `UiContainerScreen.java:367, 378` 도 이미 기댄다.
    - 이 검사로 대부분의 모드 기계 화면도 바닐라로 남는다. 위키에 적는다.
    - 내장 팩: `InventoryScreen`(무시하는 `mouseReleased` 만), `ContainerScreen`, `AbstractFurnaceScreen`, `FurnaceScreen` 은 검사 대상 메서드가 없어 계속 대체된다.
  - 2단계(나중, 선택. 켜야 쓰는 꾸미기 모드): `<screen vanilla-slots="true" vanilla-input="true">`.
    - `UiScreen.vanillaInput` 은 있지만(528-532) 컨테이너 화면은 지금 무시한다. `vanilla-slots` 없는 `vanilla-input` 은 경고하고 바닐라로 둔다.
    - 원래 화면이 입력과 앞쪽 그리기를 모두 한다. 입력 순서: `errorView`, `Keybinds`, 문서(`doc.hitTest` 가 뿌리가 아닌 상자이거나 문서에 글 포커스가 있을 때만), 그다음 `shadow.original.mouseClicked/Released/Dragged/Scrolled/keyPressed/charTyped`. 호스트의 `rb`·연결·덮개 전달은 건너뛴다.
    - 문서 단계에도 4.5 를 적용한다. 아니면 문서 포인터 리스너 하나가 바닐라 입력을 모두 막는다.
    - 그리기는 `shadow.original.extractRenderState`(public)로 한다. 슬롯, 글자, 툴팁, 든 아이템, 그림자 화면에 대한 NeoForge `Foreground` 가 그 안에서 나온다. `AbstractContainerScreen.extractContents`(mcsrc :98-115)는 위젯·글자·슬롯만 그리고 든 아이템·툴팁을 그리지 않으므로 쓰지 않는다. `Foreground` 게시도 `extractRenderState`(:91-96)에 있다. 문서는 배경만 그린다.
    - 이 모드에서는 호스트의 `extractCarriedItem` 재정의(5.5)가 돌지 않으므로 `doc.paintOverlays` 를 직접 부른다.
    - 그림자 화면의 protected `hoveredSlot` 을 리플렉션으로 호스트에 베낀다. Fabric 에는 public getter 가 없다.
    - `vanilla-render` 경계에서는 `shadow.binding.paint` 를, 덮개는 `paintOverlay` 를 건너뛴다. 그림자 화면의 renderable 이 이미 그린다.
    - 연결되지 않은 그림자 위젯은 살아 있는 클릭 대상이다. 숨기거나(`visible=false`) 문서에 적는다.
  - 쓰지 않는 안
    - 1대1 모드에서 늘 원래 화면으로 입력 보내기(점검 때 나온 안): 내장 화면 동작이 바뀌고, `AbstractContainerScreen.mouseClicked` 는 늘 true 라 UIML 이 클릭을 받지 못하고, 연결·외래 위젯에 두 번 가고, Fabric `keyPressed` 는 처리한 뒤에도 false 를 돌려준다.
    - 1-1 C 의 하나씩 옮기기: `CrafterScreen` 에 리플렉션 `slotClicked`, `menu.clickMenuButton` + `gameMode.handleInventoryButtonClick` 을 쓰는 WRITE `uiux:inventory.button(id)`, 상인용 임시 `extractContents`. 1-1 에서 고르지 않았다.
- 테스트
  - 1단계: `gt_screens` 가 `minecraft:container/enchantment`, `stonecutter`, `crafter_3x3` 를 1대1 문서에 잇는다. `runOnServer` 로 `openMenu(new SimpleMenuProvider((id, inv, p) -> new EnchantmentMenu(id, inv), title))`. 화면이 바닐라 `EnchantmentScreen` 이고, `replacedAny` 가 null 이고, `last()` 가 그 메서드를 적는다.
  - 내장 인벤토리·상자·화로는 계속 대체된다.
  - `class:…HorseInventoryScreen` 을 적은 문서로 길들이고 안장을 얹은 말을 타고 E: 대체된다(시그니처 검사가 오버로드를 걸러냄).
  - 2단계: `vanilla-input` 제작기에서 빈 0번 칸을 누르면 서버 `CrafterMenu.isSlotDisabled(0)`. 책·청금석·레벨을 둔 마법 부여대에서 0번 줄을 누르면 아이템이 마법 부여된다.
- 위키
  - `Replacing-Vanilla-Screens.md` 컨테이너 절(239-283, ko 237-281)에 바닐라 컨테이너 화면 표를 넣는다: 그대로 됨 / 모양은 `use="vanilla"` 필요 / 자기 입력이 있어 바닐라로 남음(2단계 꾸미기 모드 `vanilla-slots="true" vanilla-input="true"` 가 들어간 뒤에만 꾸밀 수 있음).
  - :227(ko :225): 2단계 전에는 컨테이너 화면에서 `vanilla-input` 이 효과가 없다.
  - `FAQ`(ko 같은 줄): "대체한 컨테이너가 바닐라로 보인다".

### 2.4 슬롯 없는 `MenuAccess` 화면이 일반 `UiScreen` 으로 대체된다 — 확인 (심각도 낮음, 새로 찾음, 옛 계획 1-1)
- 문제
  - `LecternScreen` 은 `BookViewScreen` 을 상속하고 `MenuAccess<LecternMenu>` 를 구현한다(mcsrc :15). `class:` id 를 받고(`VanillaScreens.java:87-93`, `containerId` 는 101 에서 null), `minecraft:container/lectern` 은 아무것도 맞지 않는다. `build` 는 살아 있는 `LecternMenu` 위에서 `UiScreen` 분기(199-201)를 탄다.
  - 쪽 글은 위젯이 아니라 `BookViewScreen` 그리기라 `vanilla-paint` 없이는 보이지 않고, 쪽 넘김 키는 `vanilla-input` 이 필요하다.
  - Esc 는 괜찮다(`UiScreen.java:629` → `LecternScreen.onClose` → `closeContainer`, 49-53). `removed()` 가 리스너를 뗀다. 스크립트 닫기가 깨지는 것은 3.1 이다.
- 근거: `mcsrc/…/LecternScreen.java:15, 46, 49-59`, `MenuScreens.java:63-71`, `VanillaScreens.java:87-93, 101`, `ScreenReplacer.java:199-201`, `ShadowScreen.java:84, 219`.
- 고칠 방향(1-3 A): `intercept` 의 2.1 검사 옆에 둔다.
  ```java
  if (next instanceof MenuAccess<?> && !(next instanceof AbstractContainerScreen<?>)) {
      last = new Last(id, cls, "kept (menu screen without slots)");
      return next;
  }
  ```
  - 옛 계획의 결정 1-1 을 컨테이너가 아닌 화면으로 좁힌 것이다.
  - 나중에 1-3 B(허락)로 바꾸려면 이 검사만 지우면 된다. 3.1 의 `toGame` 이 `p.hasContainerOpen()` 을 보고, Esc 위임은 이미 있다.
  - 1-3 B 로 바꾸면 `/uiux screens` 용으로 `ShadowScreen` 에 `menu` 표시를 더할 수 있다. 1-3 A 에서는 이런 화면을 감싸지 않으므로 필요 없다.
- 테스트: `gt_screens` 에 `class:net.minecraft.client.gui.screens.inventory.LecternScreen`. `runOnServer` 로 `openMenu(new SimpleMenuProvider((id, inv, p) -> new LecternMenu(id), title))`. 화면이 바닐라 `LecternScreen` 이고 `last()` 가 "kept" 다.
- 위키: `Replacing-Vanilla-Screens.md:104-105`(ko :103-104): 독서대처럼 슬롯 없는 메뉴 화면은 대체하지 않고 `container/lectern` 은 아무것도 맞지 않는다.

### 2.5 바닐라 메뉴용 모드 직속 화면이 팩의 상자·인벤토리 문서로 바뀐다 — 추정 (심각도 낮음, 새로 찾음)
- 문제: `VanillaScreens.java:104-112` 는 상위 클래스가 `AbstractContainerScreen`/`AbstractRecipeBookScreen` 인 클래스에 메뉴 id 를 준다. `generic_9x3` 에 쓰는 모드의 `X extends AbstractContainerScreen<ChestMenu>` 도, `InventoryMenu` 위의 직속 화면(`minecraft:inventory`)도 그렇다. `containerId` javadoc(95-99)과 위키 :109 에는 적혀 있지만 클래스 javadoc(15-16)은 "mod screens are left alone" 이라고 한다. 그런 모드가 있는지는 모른다. 호스트 자신의 경우는 2.2 다.
- 근거: `VanillaScreens.java:15-16, 95-112`, `Replacing-Vanilla-Screens.md:107-109`.
- 고칠 방향(1-10 A): 동작은 그대로 두고 2.2 의 `UiHostScreen` 빼기만 한다. `VanillaScreens.java:15-16` javadoc 을 고친다.
  - 쓰지 않는 안(1-10 B): 바닐라가 아닌 클래스는 `minecraft` 가 아닌 메뉴 이름공간에서만 메뉴 id 를 받고 `InventoryMenu` 에는 받지 않는다. 실제 충돌이 나와 이 안으로 바꾸면 `VanillaScreens.java:95-99` 와 위키 :109(ko :108)를 고치고, `subclassIsLeftAlone`(`ScreenReplaceClientGameTest.java:325-329`)처럼 `setScreen(new AbstractContainerScreen<InventoryMenu>(player.inventoryMenu, player.getInventory(), title){…})` 가 대체되지 않는지 시험한다.
- 테스트: 따로 없다. `UiHostScreen` 빼기는 2.2 의 시험이 본다.
- 위키: 없음. 위키 :109(ko :108)는 지금 동작 그대로 맞다.

## 3. 열기·닫기·서버 동기화

### 3.1 스크립트 `close`·`resume`·`inventory.close` 와 부모 없는 Esc 가 닫기 패킷 없이 게임으로 돌아간다 — 확인 (심각도 중간, code-issues 8.5-2·8.5-13)
- 문제(재현)
  - `ScreenModule.java:152-158`(`close`)와 `GameModule.java:138-144`(`resume`)는 `setScreen(null)` 만 부른다. 호스트의 `removed()` 는 `AbstractContainerScreen.removed`, 곧 클라이언트의 `menu.removed` 뿐이다. `ServerboundContainerClosePacket` 이 가지 않고(`mcsrc/…/LocalPlayer.java:353-361` 에 닿지 않음) 클라이언트 `containerMenu` 도 되돌리지 않는다(`Player.java:441-443`).
  - 결과
    - 다음 인벤토리의 클릭이 "mismatching container" 로 버려진다(`MultiPlayerGameMode.java:495-498`). Esc 나 E 전까지 이어진다.
    - 서버는 메뉴를 연 채로 둔다(뚜껑이 열려 있음). 나중에 `stillValid` 가 실패하면 그 닫기 패킷이 그 순간 열린 화면을 닫는다(`ClientPacketListener.java:1536-1539`).
    - `uiux:inventory` 가 유령 메뉴를 읽는다(`InventoryModule.java:74-77`).
  - 경로: 대체된 컨테이너 자신의 스크립트, 바닐라 컨테이너 위 HUD 스크립트의 `game.resume`, 컨테이너 위 자식 화면의 `close`/`resume`.
  - `inventoryMenu` 쪽(8.5-13): 서버는 닫기 패킷이 와야 커서와 2x2 칸 아이템을 돌려놓는다(`ServerGamePacketListenerImpl.java:2036-2039`, `ServerPlayer.doCloseContainer` 1563-1568, `InventoryMenu.removed` 88-95). 아니면 접속을 끊거나 죽을 때 떨어진다(`Player.java:1310-1316`).
    - 계기: 스크립트가 닫는 `inventoryMenu` 위 호스트, `inventory.close()`(`InventoryModule.java:224` 의 else 분기), 아이템을 든 채 연 자식을 게임으로 닫기, 부모 없는 `UiScreen` 의 Esc(`UiScreen.java:631`. Fabric 은 `setScreen(null)`, NeoForge 는 `popScreenLayer`).
  - 맞는 것: Esc, E, 문서의 close 동작(`UiContainerScreen.java:113`), `screen.back()`(`ScreenModule.java:147`). `AbstractContainerScreen.onClose`(637-643)가 패킷을 꼭 한 번 보낸다.
- 근거: `ScreenModule.java:147, 152-158`, `GameModule.java:138-144`, `InventoryModule.java:74-77, 221-226`, `UiScreen.java:626-631`, `mcsrc/…/LocalPlayer.java:353-361`, `MultiPlayerGameMode.java:495-498`, `ServerGamePacketListenerImpl.java:2036-2039`, `InventoryMenu.java:88-95`, `Player.java:1310-1316`, 8.7(1b).
- 고칠 방향: 새 `mc26/…/screen/ScreenClose`.
  - `returnCursor(mc)`: `containerMenu == inventoryMenu` 이고 커서나 `CRAFT_SLOT_START..END` 칸이 비지 않았을 때만 `ServerboundContainerClosePacket(InventoryMenu.CONTAINER_ID)` 를 보내고 `p.inventoryMenu.removed(p)` 를 부른다. 몸체는 8.7 의 1b 코드다.
  - `toGame(mc)`:
    ```java
    LocalPlayer p = mc.player;
    Screen cur = mc.gui.screen();
    if (p != null && mc.getConnection() != null) {
        if (cur instanceof AbstractContainerScreen<?> acs && acs.getMenu() == p.containerMenu
                && (cur instanceof UiContainerScreen || declaresNoOnClose(acs))) {
            acs.onClose();
            return;
        }
        if (cur instanceof AbstractContainerScreen<?> || p.hasContainerOpen()) {
            p.closeContainer();
            return;
        }
        returnCursor(mc);
    }
    mc.gui.setScreen(null);
    ```
    - `acs.onClose()` 는 Esc 와 꼭 같다: 패킷 하나와 번들 호버 되돌리기. `onStopHovering` 은 private 이라 직접 부를 수 없다.
    - `declaresNoOnClose` 는 `getMethod("onClose").getDeclaringClass() == AbstractContainerScreen.class` 다(try/catch). 모드가 재정의했으면 `p.closeContainer()` 로 간다. `screen.close()` 는 계속 "게임으로" 를 뜻한다.
    - `acs.onClose` 분기와 `returnCursor` 는 서로 배타적이라 패킷이 두 번 가지 않는다.
  - 부르는 곳: `ScreenModule.java:155`, `GameModule.java:140`(`mc.level != null` 검사는 둔다), `InventoryModule.java:223-224`.
  - `UiScreen.java:631`(부모 없는 분기만):
    ```java
    LocalPlayer p = minecraft.player;
    if (p != null && p.hasContainerOpen()) p.closeContainer();
    else { ScreenClose.returnCursor(minecraft); super.onClose(); }
    ```
    - 부모 분기(630)는 건드리지 않고 `returnCursor` 도 넣지 않는다.
    - 629(`shadow.original.onClose()`): `containerMenu == inventoryMenu` 이고 원래 화면의 `onClose` 가 게임으로 갈 때만 그 앞에서 `returnCursor` 를 부른다. 대체된 인벤토리 부모로 돌아갈 때 커서 아이템을 돌려놓지 않으려는 것이다.
  - 옛 계획 9.7 은 모든 `UiScreen` 의 스스로 닫기(628, 629 의 `onClose` 분기 포함, 옛 계획 :369, :459)에서 1b 를 불렀다. 여기서는 631, 스크립트 호출 셋, 게임으로 가는 629 만 덮고 부모로 돌아가는 630 은 덮지 않는다. 8.7 도 이에 맞췄다.
  - `removed()` 에는 두지 않는다. 서버 닫기 경쟁 때문이다(8.7).
  - 쓰지 않는 안
    - "`AbstractContainerScreen` 이거나 `containerMenu != inventoryMenu` 면 `closeContainer`"(점검 때 나온 안): 대체된 인벤토리의 8.5-13 이 남고 Esc 와 같지 않다.
    - 8.5-2 의 "onStopHovering 같은 단계": private 이라 쓸 수 없다.
  - 남는 위험: NeoForge 화면 층에서 631 은 올린 층 아래의 컨테이너를 닫는다. 우리는 층을 올리지 않는다. 문서에 적는다.
  - 쓰는 API 는 모두 Loom jar 와 NeoForge 에서 public 이다.
- 테스트(서바이벌. 크리에이티브 클릭은 `ItemPickerMenu` 로 간다)
  1. 대체된 상자(`runOnServer` 로 `openMenu(ChestMenu.threeRows)`)의 gt 문서 단추가 `require("uiux:screen").close()` 를 부른다. 클라이언트 `containerMenu == inventoryMenu` 를 기다리고 서버도 같다. 인벤토리를 열고 36번 칸을 누르면 아이템이 집힌다.
  2. 바닐라 상자 위에서 HUD 스크립트의 `game.resume()`.
  3. 대체된 인벤토리: `inventory.click(36, 0, "pickup")` 뒤 `screen.close()`. 서버 커서가 비고 아이템이 돌아왔다.
  4. 2x2 제작 칸 1번에 흙을 두고 스크립트로 닫는다. 흙이 돌아온다.
- 위키: `Script-Modules.md:142`(`close`), :173(`resume`), :393(`inventory.close`)(ko 같은 줄): 컨테이너(상자, 화로, 플레이어 인벤토리)가 열려 있으면 Esc 처럼 서버에서도 닫는다. 커서나 2x2 제작 칸의 아이템은 인벤토리로 돌아간다.

### 3.2 우리 API 가 컨테이너 위에 연 바닐라 화면이 닫기 패킷 없이 게임으로 돌아간다 — 확인 (심각도 중간, code-issues 8.5-11·8.5-2)
- 문제(재현)
  - `GameModule.openScreen`(121-135)은 부모로 `current()`, 곧 열린 컨테이너를 쓴다. 컨테이너 자신의 스크립트나 HUD 스크립트가 불러도 그렇다. `VanillaScreens.create("minecraft:pause")`(40-44)를 열고, 내장 팩이 일시정지를 대체한다(`manifest.json:11`).
  - "게임으로 돌아가기" 는 `setScreen(null)` 이다(`mcsrc/…/PauseScreen.java:105-106`). Esc 는 `UiScreen.java:629` → `PauseScreen.onClose` → `Screen.onClose`(Fabric `setScreen(null)`, NeoForge `popScreenLayer`)다.
  - 컨테이너의 `removed()` 는 이미 돌았고 `closeContainer` 는 아무도 부르지 않는다. 8.5-2 와 같은 유령이다. 3.1 의 호출 지점 수정은 바닐라 코드에 닿지 않는다.
  - 바닐라는 화면이 null 이면서 `containerMenu != inventoryMenu` 인 상태를 만들지 않는다. `clientSideCloseContainer`(358-361)와 `handleContainerClose`(1536-1539)는 메뉴부터 되돌리고, `MenuScreens`(122-125)와 `handleMountScreenOpen`(1406-1411)은 메뉴와 화면을 함께 정한다.
- 근거: `GameModule.java:72, 121-135`, `VanillaScreens.java:40-44`, `manifest.json:11`, `UiScreen.java:629`, `mcsrc/…/PauseScreen.java:105-106`, `LocalPlayer.java:353-361`, `ClientPacketListener.java:1406-1411, 1536-1539`, `MenuScreens.java:122-125`.
- 고칠 방향(1-5 A, 3.1 뒤): 로더와 무관한 새 `mc26/…/screen/ContainerGuard`. 무장한 메뉴를 약한 참조로 든다.
  - 무장
    1. 호스트의 `removed()` 에서 `if (p != null && menu != p.inventoryMenu && p.containerMenu == menu) ContainerGuard.arm(menu)`. 닫히지 않고 지워진 경우다.
       - `inventoryMenu` 는 무장하지 않는다. 대체된 인벤토리의 Esc·E 는 `onClose` 가 close(0) 을 보내고, `containerMenu` 가 이미 `inventoryMenu` 인 채 `removed()` 가 돈다. 무장하면 다음 검사에서 close(0) 이 한 번 더 간다. 3.1 의 `toGame`(`acs.onClose`)도 같다.
       - 서버 `handleContainerClose` 는 id 를 보지 않고 열린 것을 닫으므로(`mcsrc/…/ServerGamePacketListenerImpl.java:2035-2038`) 남는 닫기는 모두 실제로 무엇인가를 닫는다.
    2. `GameModule.openScreen`/`openVanilla`, `ScreenModule.open`, `UiOpener.openChild` 가 `p.hasContainerOpen()` 인 동안 화면을 열 때.
  - 해제: 호스트의 `added()` 와 `onClose`.
  - `tick()` 은 클라이언트 틱 시작에서 부른다. Fabric `ClientTickEvents.START_CLIENT_TICK`, NeoForge `ClientTickEvent.Pre` 다(`BetterUiuxFabricClient.java:67`, `BetterUiuxNeoForgeClient.java:78` 의 등록 옆). 틱 끝(`END_CLIENT_TICK`/`Post`)은 `handleKeybinds` 뒤라(`mcsrc/…/Minecraft.java:1869-1871` 과 :1948), 같은 틱에 상자 B 를 여는 사용 패킷 뒤로 close(A) 가 가서 서버가 B 를 닫는다.
    ```java
    if (armed == null) return;
    if (p == null || mc.getConnection() == null || p.containerMenu != armed.get() || !p.hasContainerOpen()) { armed = null; return; }
    if (mc.gui.screen() != null) return;
    mc.getConnection().send(new ServerboundContainerClosePacket(p.containerMenu.containerId));
    p.containerMenu = p.inventoryMenu;
    armed = null;
    ```
    - `!p.hasContainerOpen()` 해제는 무장 경로 2 에도 `inventoryMenu` 제외를 걸어 준다.
    - `p.closeContainer()` 는 쓰지 않는다. 그 안의 `clientSideCloseContainer` 가 `setScreen(null)` 을 다시 불러 저장된 채팅 화면을 되살릴 수 있고, 클라이언트 `menu.removed` 는 이미 돌았다.
    - 경쟁은 안전하다. 서버 닫기는 우리 검사 전에 `containerMenu` 를 되돌리고(해제), 서버 열기는 메뉴와 화면을 함께 정한다.
    - 선택: 두 번 잇달아 `screen == null` 일 때만 보낸다. 한 틱 안에 닫았다 다시 여는 모드를 건드리지 않는다.
  - 인벤토리의 커서·2x2 칸은 3.1 의 `returnCursor` 가 맡고 감시는 건드리지 않는다.
  - 8.5-11 고칠 방향 (c)(HUD 전용 검사)를 이것으로 바꾼다. 조건 없는 감시(1-5 B)는 다른 모드의 유령도 치우지만 고르지 않았다. 필요하면 나중에 넓힌다.
  - 쓰는 API 는 두 로더에서 public 이다.
- 테스트
  - 상자 gt 문서의 단추가 `require("uiux:game").openScreen("minecraft:pause")` 를 부른다. 서버에서 `ChestMenu.threeRows` 를 열고 단추를 누르고 대체된 일시정지를 기다린다. "게임으로 돌아가기" 대신 `runOnClient(mc -> mc.gui.setScreen(null))`. 서버·클라이언트 `containerMenu == inventoryMenu` 를 기다린다. 인벤토리를 열고 36번을 누르면 집힌다.
  - HUD 변형: 바닐라 상자가 열린 동안 HUD 스크립트가 `game.openScreen("minecraft:pause")` 뒤 `game.resume()`.
  - 이중 닫기: 대체된 인벤토리에서 Esc. 서버가 받은 `ServerboundContainerClosePacket` 이 하나다(테스트용 서버 쪽 계수기).
- 위키: `Script-Modules.md:171`(`openScreen`)(ko 같은 줄): 연 화면이 게임으로 닫힐 때 컨테이너가 열려 있었으면 서버에서도 닫는다.

### 3.3 컨테이너 그림자 화면이 원래 화면의 tick·added·removed·onClose 를 돌리지 않는다 — 확인 (심각도 중간, 새로 찾음)
- 문제
  - `ShadowScreen.tick/added/removed` 는 컨테이너면 원래 화면을 건너뛴다(74-78, 208-221). 호스트의 `containerTick` 은 레시피 책만 틱한다(`UiContainerScreen.java:317-323`).
  - 잃는 동작
    - `InventoryScreen.containerTick` 의 크리에이티브 전환(37-48).
    - `BeaconScreen.updateButtons`(111-119). 단추가 `active=false` 로 시작해(82, 96) 연결한 단추를 영영 누를 수 없다(`VanillaBinding.java:660-661, 864`).
    - `EnchantmentScreen` 의 `tickBook` 과 경험치 표시(70-74), `AnvilScreen` 경험치 표시(54-57).
    - `SmithingScreen` 아이콘 순환(79-85).
    - `ItemCombinerScreen.removed` 의 `removeSlotListener`(35-38).
    - 모드의 `containerTick`·`removed`(전용 패킷, 리스너 정리). 모드 화면에는 중간이다.
  - 호스트는 `AbstractContainerScreen.onClose` 를 물려받아 `onClose` 를 재정의한 원래 화면에 넘기지 않는다. 바닐라에는 없지만 모드에는 있을 수 있다.
  - javadoc 의 이유("`removed` 가 메뉴를 닫는다")는 클라이언트에서 틀렸다. `AbstractContainerScreen.removed` 는 `menu.removed` 만 부르고, `AbstractContainerMenu.removed` 는 `ServerPlayer` 에만 동작하고, 클라이언트 메뉴는 `ContainerLevelAccess.NULL` 을 쓴다.
- 근거: `ShadowScreen.java:74-78, 208-221`, `UiContainerScreen.java:303-323`, `VanillaBinding.java:660-661, 864`, `mcsrc/…/AbstractContainerScreen.java:560-565, 577-585, 637`, `AbstractContainerMenu.java:608-616`, `InventoryScreen.java:37-48`, `BeaconScreen.java:82, 96, 111-119`, `EnchantmentScreen.java:70-74`, `AnvilScreen.java:54-57`, `SmithingScreen.java:79-85`, `ItemCombinerScreen.java:35-38`, `AbstractRecipeBookScreen.java:130-134`.
- 고칠 방향(2.1 뒤)
  - `ShadowScreen.tick` 은 늘 `original.tick()` 을 부른다(`beforeTick`/`afterTick` 으로 감싼 채).
    - `AbstractContainerScreen.tick` 은 public final 이고 플레이어가 살아 있을 때만 `containerTick` 을 돌린다(mcsrc :577-585). `shadow.tick()` 은 호스트의 `containerTick`(`UiContainerScreen.java:322`)에서만 불리고 그것도 살아 있을 때만 돈다. 그래서 죽은 플레이어의 `closeContainer` 분기가 두 번 돌 일이 없다.
    - 리플렉션이 필요 없어 input/layout 쪽의 리플렉션 `containerTick` 호출 대신 고른다. `tick` 에 다른 부작용이 생기면 캐시한 리플렉션 `AbstractContainerScreen#containerTick` 으로 바꾼다.
  - `ShadowScreen.added/removed` 는 늘 `original.added()`/`original.removed()` 를 부른다. 호스트의 `removed` 는 `if (shadow == null || !shadow.container) super.removed();`. `menu.removed` 가 바닐라처럼 원래 화면을 거쳐 꼭 한 번 돈다. 모드 메뉴에 중요하다.
  - `rb.tick()`(`UiContainerScreen.java:320-321`)을 지운다. 이제 `AbstractRecipeBookScreen.containerTick`(130-134)이 책을 틱하므로 두면 두 번 돈다.
  - `onClose`:
    ```java
    @Override public void onClose() {
        Screen o = shadow == null ? null : shadow.original;
        if (o instanceof AbstractContainerScreen<?> && declaresOnClose(o.getClass())) o.onClose();
        else super.onClose();
    }
    ```
    - `declaresOnClose` 는 `AbstractContainerScreen` 까지 `getDeclaredMethod` 로 올라간다.
    - 바닐라 화면에는 호스트 자신의 `AbstractContainerScreen.onClose`(호스트의 번들 호버를 되돌림)가 남는다. 그림자 화면의 `hoveredSlot` 은 늘 null 이므로 늘 넘기는 안은 쓰지 않는다.
  - 점검 때 나온 프레임마다 임시 `extractContents` 는 넣지 않는다. 옮긴 배치에서는 그림자 화면이 옮긴 `Slot.x/y` 위에 호버하고, `onStopHovering` 이 `ServerboundSelectBundleItemPacket` 으로 번들 선택을 되돌린다. 필요했던 것은 상인뿐이고 2.3 이 상인을 바닐라로 둔다.
  - `InventoryScreen.containerTick` 이 이제 게임 모드가 바뀌면 `setScreen(creative)` 를 부른다. 2.1 의 검사가 통과시킨다.
- 테스트
  - 서바이벌에서 대체된 인벤토리를 열고 `runCommand("gamemode creative @a")`. 화면이 `CreativeModeInventoryScreen` 이 될 때까지 기다린다.
  - 피라미드를 다 쌓은 신호기 1대1 문서: 연결한 확인 단추가 active 가 된다.
  - 마법 부여대(2단계 꾸미기 모드에서만. 1단계에서는 2.3 이 바닐라로 두므로 이 검사는 2단계와 함께 넣는다): 10틱 동안 그림자 화면의 `time`(리플렉션)이 늘고, `mc.player.tickCount - mc.player.experienceDisplayStartTick <= 1` 이다. 한 클라이언트 틱 안에서 화면 틱과 플레이어 틱의 순서는 정해져 있지 않다.
  - 대장장이 작업대 대체를 닫으면 그림자 화면이 `menu.containerListeners` 에 없다.
  - `onClose`: 테스트 코드의 직속 `AbstractContainerScreen` 화면은 `class:` id 가 아니라 메뉴 id 를 받는다(`VanillaScreens.java:104-112`). 그 시험에만 쓰는 gt 팩에 `minecraft:container/generic_9x3` 을 적고 `ChestMenu.threeRows` 위에 `onClose` 를 계수기로 재정의한 화면을 연다. 또는 `getType()` 이 던지는 메뉴로 `class:` id 를 얻는다. Esc 에 계수기 1, 서버 `containerMenu == inventoryMenu`.
- 위키: `Replacing-Vanilla-Screens.md` 컨테이너 절(ko 같은 절): 원래 화면은 계속 틱하고(신호기 단추, 대장장이 아이콘. 마법 부여대는 2.3 이 바닐라로 둔다), 연결한 위젯이 그 상태를 따른다.

### 3.4 자식 화면이 그사이 닫힌 컨테이너 부모로 돌아갈 수 있다 — 추정 (심각도 낮음, code-issues 8.5-11)
- 문제
  - 자식을 열면 호스트의 `removed()` 가 클라이언트에서만 `menu.removed` 를 돌린다. `InventoryMenu` 는 결과 칸을 비운다(91). 레시피 뷰어를 쓸 때의 바닐라와 같으므로 그대로 둔다.
  - 다른 실패는 다른 항목이 덮는다: 다시 대체(2.2), 게임으로 닫기(3.1), 부모 빠짐(3.5), HUD 스크립트가 연 바닐라 화면(3.2).
  - 남는 것은 오래된 부모다. `ScreenModule` 은 `ctx.onRender` 안에서 부모를 잡지만 `UiOpener.open` 이 `mc.execute` 로 한 번 더 미룬다(`UiOpener.java:63`). 그사이 컨테이너가 닫히거나, 자식이 열린 동안 차원 이동으로 새 `LocalPlayer` 가 생기면, 자식의 Esc 가 죽은 컨테이너를 다시 보인다. 그 클릭은 `MultiPlayerGameMode.java:497` 이 무시한다.
- 근거: `UiOpener.java:63, 96-98`, `UiScreen.java:630`, `UiErrorScreen.java:84`, `mcsrc/…/InventoryMenu.java:89-95`, `CraftingMenu.java:98-102`.
- 고칠 방향(2.2, 3.1 뒤): `UiScreen.onClose` 부모 분기(630)와 `UiErrorScreen.onClose`(84):
  ```java
  if (parent instanceof MenuAccess<?> ma && (minecraft.player == null || ma.getMenu() != minecraft.player.containerMenu))
      ScreenClose.toGame(minecraft);
  else minecraft.gui.setScreen(parent);
  ```
  - 클라이언트의 결과 칸 비우기는 그대로 둔다.
- 테스트
  - 대체된 인벤토리의 2x2 칸 1번에 흙을 두고 자식을 연 뒤 Esc. 같은 인스턴스이고, 1번 칸이 그대로이고, 서버 `containerMenu == inventoryMenu`.
  - 오래된 부모: 상자 문서가 `screen.open` 을 부르고, 같은 틱에 미룬 작업이 돌기 전에 `runOnServer` 로 컨테이너를 닫는다. 자식의 Esc 뒤 `screen == null`, `containerMenu == inventoryMenu`.
- 위키: 없음.

### 3.5 `UiOpener` 의 파싱 오류·새 문서 분기가 부모를 빠뜨린다 — 확인 (심각도 낮음, 새로 찾음)
- 문제: `UiOpener.open` 은 성공 경로에서만 부모를 둔다(97). `NewDocs` 분기(106-108)와 `UiParseException` 분기(113-119)는 `setParent` 없이 `setScreen(new UiScreen(…))` 한다. 부모가 null 이면 Esc 가 `super.onClose`(`UiScreen.java:631`)로 가서 유령 컨테이너나 남은 아이템을 만들고, 메뉴 부모 대신 게임으로 돌아간다.
- 근거: `UiOpener.java:96-98, 106-108, 113-119`, `UiScreen.java:631`.
- 고칠 방향: 두 분기(`UiOpener.java:108`, 117-119)에서 97행처럼 `screen.setParent(parent)`.
- 테스트: 컨테이너 문서 스크립트가 파싱 오류가 있는 `screen.open("packs:gt_screens/broken")` 을 부른다. Esc 를 두 번 누른다. `[errors]` 덮개가 켜져 있으면 첫 Esc 는 패널만 닫는다(`UiScreen.java:511`). 같은 호스트 인스턴스가 다시 보인다.
- 위키: 없음.

### 3.6 작은 수명 문제: 생성자에서 시작하는 스크립트, 화면이 바뀐 뒤의 `repositionElements` — 추정 (심각도 낮음, 새로 찾음)
- **스크립트가 화면 생성자에서 시작해, 보이지 않은 대체 화면이 스크립트와 스레드를 남긴다.**
  - 문제: 호스트 생성자가 `bind()`(77) → `ScriptBridge.attach`(116)를 부른다. `UiScreen` 도 같다(112, 174). `fireOpened` 도 화면이 보이기 전에 돈다(`ScreenReplacer.java:188`). 나중 NeoForge `Opening` 리스너(우리 것은 LOW, `BetterUiuxNeoForgeClient.java:52`)나 나중 Fabric HEAD 주입이 우리 화면을 버리면 `added()`·`removed()` 가 돌지 않는다. 타이머가 계속 돌고, `InventoryModule` 세션이 틱하고, 미디어가 등록된 채 남고, 데몬 스레드가 샌다(`ScriptBridge.java:65-69`). 2.1 의 그물이 생성자 전에 돌면 저장소 안의 계기는 `fireOpened` 훅의 안쪽 `setScreen` 하나만 남는다.
  - 근거: `UiContainerScreen.java:77, 116`, `UiScreen.java:112, 174, 236-246`, `ScreenReplacer.java:188`, `ScriptBridge.java:65-69`.
  - 고칠 방향: `added()` 와 `init()` 중 먼저 오는 쪽에서 붙인다: `if (!attached || wasRemoved) bind()`. 호스트와 `UiScreen.added`(236-246) 둘 다.
    - `added()` 에만 두면 안 된다. NeoForge `Gui.pushScreenLayer` 는 `init()` 만 부르고 `added()` 를 부르지 않아, 다른 모드가 층으로 올린 `UiScreen` 의 스크립트가 시작하지 않는다.
    - 6.2 의 다시 불러오기에서도 `attached = true` 로 둔다.
    - 팩 화면, 메뉴 대체, 서버 UI 의 스크립트 시작 시점도 바뀌므로 컨테이너만의 변경이 아니다.
  - 테스트: `setScreen` 없이 `ScreenReplacer.intercept(new PauseScreen(true))` 를 부르고 40틱 기다린다. `ScriptBridge` 의 테스트용 계수기에 그 문서의 살아 있는 호스트가 없다.
- **`shadow.init` 이 다른 화면으로 넘긴 뒤에도 `repositionElements` 가 계속 돈다.**
  - 문제: 호스트의 `repositionElements`(284-288)에서 `shadow.init` → `original.resize` → `InventoryScreen.init` 이 게임 모드가 바뀐 뒤면 `setScreen(Creative)` 를 부른다. 이어서 `super.repositionElements` 가 방금 지워진 호스트를 다시 `init` 하고, `ScreenModule.resized` 가 닫힌 스크립트 호스트에 보낸다. `init` 에서 넘기는 모드 컨테이너도 같다. `UiScreen.repositionElements`(213-219)도 모양이 같다. 3.3 뒤에는 틱이 먼저 넘기지만, 그 사이의 창 크기 바꾸기로 여전히 일어난다.
  - 근거: `UiContainerScreen.java:284-288`, `UiScreen.java:213-219`, `mcsrc/…/InventoryScreen.java:51-59`, `Screen.java:358-366, 450-457`.
  - 고칠 방향: 호출 앞뒤를 비교한다. 호스트의 `repositionElements`(285)와 `UiScreen.repositionElements`(216):
    ```java
    Screen before = minecraft.gui.screen();
    if (shadow != null) shadow.init(width, height);
    if (minecraft.gui.screen() != before) return;
    ```
    - `minecraft.gui.screen() != this` 로 보면 안 된다. NeoForge `Gui.resizeScreenLayers` 는 뒤 층의 화면도 `resize()` 하고, `popScreenLayerInternal` 은 돌아간 화면을 다시 `init` 하지 않는다. 층 아래의 호스트와 메뉴 대체 `UiScreen` 이 창 크기를 바꿀 때마다 배치를 건너뛰고 낡은 채 돌아온다.
  - 테스트: 대체된 인벤토리를 연 채 `runOnClient` 하나에서 `mc.player.getAbilities().instabuild = true; mc.gui.screen().resize(w, h)`. 화면이 `CreativeModeInventoryScreen` 이고 오류 로그가 없다.
- 위키: 없음.

## 4. 입력

### 4.0 공통: 마우스 입력 순서
- 4.1, 4.3, 4.5, 4.6, 4.7(`docPressed`), 5.5, 2.3 2단계가 호스트의 `mouseClicked` 를 따로따로 고친다. 하나씩 넣으면 부딪친다. 예: 4.6 의 검사를 5.5 보다 앞에 두면, 열린 UIML 팝업·모달 아래의 모드 단추가 클릭을 가져간다. 팝업이 위에 그려지는데도 그렇다.
- `mouseClicked` 는 이 순서 하나로 쓴다.
  1. `errorView`
  2. `KeybindsModule.capture`
  3. `pointerBlocked`(5.0 의 스냅숏) → `doc.mousePressed`, `docPressed = true`, true
  4. `shadow.overlayPressed`(5.11 의 중복은 건너뜀) → blur
  5. `rb.mouseClicked` → `setFocused(rb)`, blur
  6. 좁은 창 막기
  7. `binding.mouseClicked` → blur, `syncTextInput`
  8. `getChildAt` 이 있음 → blur, `super`
  9. 슬롯 위가 아님
     - 뿌리가 아닌 상호작용 상자 → `doc.mousePressed`(썼으면 `docPressed`). 쓰지 않았으면 `super`.
     - 뿌리이거나 없음 → `super` 먼저, 그다음 이벤트만 위해 `doc.mousePressed`(`docSidePress`).
  10. 슬롯 위 → blur, `super`
- `mouseReleased`/`mouseDragged`: `docPressed` → 문서. `docSidePress` → `super` 다음 문서. 그다음 덮개·연결, `super`.
- `docPressed` 와 `docSidePress` 는 `added`, `removed`, `blocked()` 분기에서 지운다(4.7).
- 2.3 의 2단계에서는 4-10 단계를 원래 화면으로 바꾼다.
- `mouseScrolled`:
  1. `errorView`
  2. `pointerBlocked` → `doc.mouseScrolled`
  3. `shadow.binding.mouseScrolled`
  4. 슬롯 위 → `super`(번들만), 다음 문서
  5. 그 밖 → 문서, 다음 `super`
  - `getChildAt` 은 넣지 않는다. `AbstractContainerScreen.mouseScrolled` 는 자식에게 휠을 보내지 않는다(javap 에 super 호출 없음, mcsrc :143-155).
- 키 순서는 4.2 다.

### 4.1 바깥 클릭 판정: Fabric 에서 GUI 영역 밖 슬롯의 아이템이 버려지고, 패널 여백 클릭이 든 아이템을 떨어뜨린다 — 확인 (심각도 높음, 새로 찾음)
- 문제(재현)
  - 옮긴 배치의 GUI 영역은 `[container-area]` 요소들의 경계 상자(226-232)이거나 슬롯 경계 상자 + 8px(233-240)이다. 슬롯이 그 밖에 있을 수 있다. `hasClickedOutside` 재정의(424-428)에는 슬롯 검사가 없다.
  - Fabric `AbstractContainerScreen.mouseClicked`/`mouseReleased` 는 `clickedOutside` 가 참이면 슬롯 위여도 `slotId = -999` 로 둔다(javap 오프셋 120-161, 36-62). NeoForge 는 패치로 막는다(mcsrc :321, 404-406, "Neo: prevent dropping of items through slots outside of GUI boundaries").
    - 커서가 비면 그 슬롯의 THROW 가 된다. 좌클릭은 1개, 우클릭은 묶음 전체를 버린다(서버 `AbstractContainerMenu.java:516-524`).
    - 아이템을 들었으면 -999 PICKUP 으로 떨어뜨린다.
  - 둘째: 일반 문서 요소는 `doMousePressed` 가 false 를 돌려줘(`UiDocument.java:1852`) `super` 로 가고, 바깥으로 쳐서 든 아이템을 떨어뜨린다. 예: 첫 슬롯 줄 위 y=6 의 제목줄, `container-area` 없이 여백이 있는 패널.
  - 1대1 모드에서는 팩이 더 큰 틀을 그려도 영역이 바닐라 이미지다(`followShadow` 202-214). 원래 화면의 `hasClickedOutside` 는 묻지 않고 `AbstractRecipeBookScreen` 규칙을 손으로 베꼈다(425-427).
    - 1-1 A 에서는 `hasClickedOutside` 를 선언한 화면(베틀, 크리에이티브, 모드 옆 패널)이 모두 바닐라로 남는다. 그래서 원래 화면에 묻는 것은 사실상 손으로 베낀 `AbstractRecipeBookScreen` 규칙을 대신하는 일이다.
- 근거: `UiContainerScreen.java:202-214, 226-240, 265-271, 423-428, 504`, `UiDocument.java:1852`, javap(`mouseClicked` 120-161, 그중 133-161 에 slot 검사 없음, `mouseReleased` 36-62), `mcsrc/…/AbstractContainerScreen.java:321, 336-345, 383-385, 400-461`, `AbstractContainerMenu.java:516-524`, `AbstractRecipeBookScreen.java:119-122`.
- 고칠 방향: `hasClickedOutside(double mx, double my, int xo, int yo)` 를 이 순서로 다시 쓴다.
  1. `if (slotAt(mx, my)) return false;`. NeoForge 에 있는 그 검사다. `slotAt`(265-271)은 바닐라 `isHovering` 과 같은 -1..+17 창을 쓴다. 이 한 줄을 첫 커밋으로 따로 낸다. NeoForge 에서는 패치와 겹쳐 바뀌는 것이 없다.
  2. `if (insideGuiArea(mx, my)) return false;`. 5.0 의 `guiArea()` 를 쓴다. 1대1 모드의 영역도 넓힌다.
  3. `if (vanillaSlots()) return shadowHasClickedOutside(mx, my, xo, yo);`. 캐시한 리플렉션 `AbstractContainerScreen.class.getDeclaredMethod("hasClickedOutside", double.class, double.class, int.class, int.class)`(`setAccessible`)을 `shadow.original` 에 부른다. 가상 호출이라 `AbstractRecipeBookScreen` 규칙이 들어 있으므로 손으로 베낀 것(425-427)을 지운다. `xo/yo` 는 그림자 화면의 `leftPos/topPos` 와 같다.
  4. 그 밖은 `super`.
  - 재정의 하나가 누름과 뗌 경로를 함께 덮는다.
  - 2단계는 5.9 의 보임 검사에 기댄다. 처음에는 5.9 의 간단한 검사로 내고 5.4 가 들어가면 공유 검사로 바꾼다.
  - 쓰지 않는 안: "뿌리가 아닌 문서 상자 위면 안쪽". 화면 전체를 감싼 가운데 정렬 요소는 어디서나 뿌리가 아닌 상자라 바깥 버리기가 아예 없어진다.
- 테스트(Fabric, ContainerPlacement 팩, `slotOutsideAreaNotThrown`)
  - `generic_9x3` 옮긴 배치 문서: `<column container-area="true"><item-grid from="0" count="27" columns="9"/><item-grid from="27" count="27" columns="9"/></column><row style="position: fixed; left: 4px; top: 4px"><item-grid from="54" count="9" columns="9"/></row>`. 핫바 0번(메뉴 54번)에 흙 5개.
  - `slotCenter(54)` 좌클릭: 클라이언트·서버 커서가 흙 5개이고 `ItemEntity` 가 없다(`runOnServer` 로 플레이어 상자를 4 키운 `getEntitiesOfClass`). 우클릭: 커서 3, 칸 2. Shift 클릭: 흙이 상자로 간다. 아이템을 든 채 멀리 바깥을 누르면 떨어진다.
  - 패널: `<screen><column style="padding:20px; background:#333"><label text="T"/><item-grid from="0" count="63"/></column></screen>`. 묶음을 집고 열 안, 격자 15px 위를 누른다: 커서 그대로. 빈 화면을 누르면 버려진다.
  - 1대1: 바닐라보다 10px 큰 `<stack container-area="true">` 틀. 여백을 눌러도 아이템이 남는다.
- 위키: `Replacing-Vanilla-Screens.md:256-257`(ko :254-255): 슬롯은 늘 GUI 영역 안으로 친다. 모든 `container-area` 요소의 밖(없으면 슬롯을 담은 패널의 밖)을 누르면 든 아이템을 떨어뜨린다. `vanilla-slots` 모드에서는 원래 화면이 바깥을 정한다.

### 4.2 컨테이너 화면의 키 처리: 연결 입력칸, 레시피 책, 포커스 위젯, 포커스 없는 문서 — 확인 (심각도 중간, code-issues 8.5-6)
- 문제
  - (a) `keyPressed`(536-546), `charTyped`(548-555), `mouseScrolled`(529-534)가 `shadow.binding` 을 부르지 않는다.
    - 연결한 `EditBox`(`vanilla="kind:edit"`)는 `binding.mouseClicked` 로 포커스를 받지만(`VanillaBinding.java:872-875`) 키는 `AbstractContainerScreen.keyPressed` 로 간다. E 는 화면을 닫고(520-523), 1-9 는 호버 슬롯을 바꾸고(541-558), Q 는 호버 묶음을 버린다(530-532).
    - `EditBox.keyPressed` 는 글자 키에 false 를 돌려주고(273-338), `AnvilScreen` 은 `canConsumeInput` 으로 막는다(77). `AnvilScreen` 은 포커스를 스스로 옮긴다(`setCanLoseFocus(false)` :41, `setInitialFocus` 59-62, `slotChanged` 143-150).
    - `VanillaBinding.focused` 는 클릭만 따르고 다른 클릭에 지워진다(866-869). 크기 바꾸기나 돌아오기로 다시 만든 위젯(`AnvilScreen.resize` 64-69 가 새 `EditBox` 를 만듦)은 낡은 참조를 남긴다.
  - (b) `rb.keyPressed`(540-541)와 `rb.charTyped`(551-552)가 문서의 포커스 입력칸보다 먼저 돈다. T 가 레시피 검색에 포커스를 주고 뒤 글자를 가져가며(`RecipeBookComponent.java:464-467, 484-486`), Space·Enter 가 마지막 제작법을 다시 놓는다(468-470).
  - (c) 543-544 가 포커스 가능한 위젯에 포커스가 있으면 Esc 가 아닌 키를 모두 삼킨다: `Checkbox`:142, `Slider`:223, `Select`:795, `MediaControls`:933, `Toggle`:38, `NumberInput`:127, `ColorInput`:597, `Keybind`:784(`BuiltinWidgets`·`MoreWidgets`). `caretScreen()` 은 `charTyped` 로 숫자와 `e` 를 받는 `NumberInput` 을 놓친다(244-249).
  - (d) `doc.keyPressed` 는 포커스가 있을 때만 돌고(543) `keyReleased` 는 재정의하지 않았다. 그래서 `<shortcut>`(1967-1977), keydown/keyup(1909-1934), Tab(1990), Esc 로 팝오버 닫기(1983-1989)가 돌지 않는다. `popovertarget` 단추 클릭은 포커스를 주지 않아(1836-1849) Esc 가 컨테이너 전체를 닫는다.
  - (e) Fabric `AbstractContainerScreen.keyPressed` 는 처리한 뒤에도 false 를 돌려준다(javap 오프셋 142 `iconst_0`). NeoForge 는 `handled` 를 돌려준다. "super 다음 문서" 순서는 Fabric 에서 두 번 처리한다.
- 근거: `UiContainerScreen.java:529-558`, `VanillaBinding.java:99, 450, 507-513, 866-875, 898-914`, `UiDocument.java:1765-1773, 1836-1849, 1909-1994`, `mcsrc/…/AbstractContainerScreen.java:514-558`, `EditBox.java:273-347, 367-370, 534-545`, `AnvilScreen.java:41, 59-79, 143-150`, `RecipeBookComponent.java:452-486`, `InputWithModifiers.java:21-23`, javap `AbstractContainerScreen.keyPressed` 오프셋 142.
- 고칠 방향(4.3 과 함께 낸다)
  - 코어: `UiWidget.acceptsText()`(기본 false, `TextField`·`TextArea`·`NumberInput` 은 true)와 `UiDocument.textEntryFocused()`(잠금 안에서 읽음).
  - `VanillaBinding`
    - `doApply` 에서 `all = widgets(shadow.original)`(450) 바로 뒤, `focused`·`pressed` 가 `all` 에 없으면 지운다.
    - `EditBox textTarget()`: 후보는 `leaf(focused)` 가 `EditBox` 면 그것, 아니면 `leaf(shadow.original)` 이 연결된 `EditBox` 면 그것이다. `isFocused()` 이고 아직 `widgets(shadow.original)` 에 있을 때만 돌려준다.
    - `wantsKey/keyPressed/charTyped/consumesInput/preeditUpdated` 를 `InputWithModifiers.isEscape`, `EditBox.canConsumeInput`, `EditBox.preeditUpdated`(두 로더) 로 만든다.
  - 호스트 `keyPressed` 순서
    1. F8(6.4)
    2. `errorView`
    3. `KeybindsModule.capture`
    4. `rb != null && rb.capturesInput() && rb.keyPressed(e)`
    5. `doc.textEntryFocused()` 면 `doc.keyPressed` 뒤 `!e.isEscape()` 를 돌려준다.
    6. 연결 입력칸: `wantsKey && (keyPressed || consumesInput())` 면 true.
    7. 모달이 열려 있거나(5.5 의 `capturesPointer`) `doc.focusedElement() != null` 이면 `doc.keyPressed`, 썼으면 true. 5.5 가 들어가기 전에는 `focusedElement` 검사만 넣는다.
    8. `rb.keyPressed`(T, 좁은 창의 Esc, Space·Enter).
    9. 포커스 없음
       - Esc·Tab 은 `doc.keyPressed` 먼저. 팝오버·팝업을 닫거나 포커스를 옮겼을 때만 true.
       - 컨테이너 키(`o.keyInventory/keySwapOffhand/keyPickItem/keyDrop.matches(e)` 나 `keyHotbarSlots[i].matches(e)`)는 `super` 만. `KeyMapping.matches(KeyEvent)` 는 바닐라이고 `isActiveAndMatches` 는 NeoForge 전용이다.
       - 그 밖의 키: `if (super.keyPressed(e)) return true; return doc.keyPressed(…)`.
    - 점검 때 나온 다른 순서(연결보다 `rb` 먼저, `doc.keyPressed` 늘 먼저)는 쓰지 않는다. `rb` 가 문서 입력칸보다 먼저면 (b) 가 남고, 문서가 늘 먼저면 keydown 리스너나 `<shortcut key="1">` 이 두 번 돌거나 컨테이너 키를 막는다.
    - 543 을 `caretScreen()` 으로만 막는 안도 쓰지 않는다. 포커스된 슬라이더·체크박스·select 의 키보드 사용이 깨지고 `NumberInput` 을 놓친다.
  - `keyReleased`: `super` 먼저(`RecipeBookComponent.keyReleased` 가 `ignoreTextInput` 을 되돌림, 477-480), 다음 `doc.keyReleased`.
  - `charTyped`: 잡은 `rb`, 문서 글 포커스, `binding.charTyped`, `rb.charTyped`, `super` 순. `doc.charTyped` 는 `doc.focusedElement() != null` 일 때만.
  - `mouseScrolled`: `errorView` 검사 뒤 `shadow.binding.mouseScrolled`. `UiScreen.java:609` 와 같다(4.0).
  - (a) 는 크기를 바꾼 뒤의 `UiScreen` 연결 `EditBox` 도 고친다.
  - (추정) `MoreWidgets.NumberInput` 은 `doc.textInput` 을 부르지 않는다(`TextField` 는 `BuiltinWidgets.java:495` 에서 부름). SDL 글 입력이 꺼져 있을 수 있다. 테스트 때 본다.
- 테스트
  - 연결 입력칸: 모루는 1-1 A 로 바닐라에 남으므로, `EditBox` 가 있고 입력 재정의가 없는 gt 테스트 화면을 쓴다. 이 화면은 메뉴 id 를 받으므로 그 시험 전용 gt 팩에 메뉴 id 로 잇는다(3.3).
    - 입력칸을 누르고 q, 1, e 마다 `ctx.getInput().pressKey(KEY_Q); typeChar('q')`. `typeChars` 만으로는 `keyPressed` 가 돌지 않는다.
    - 입력칸이 `q1e` 로 끝나고, 핫바 그대로, `ItemEntity` 없음, 화면이 열려 있다.
    - `TestInput.resizeWindow` 뒤 `x`: 새 입력칸이 `x` 로 끝난다.
  - `<textfield id="f"/>` 변형: `ab` 가 들어가고 연결 입력칸은 그대로다.
  - 레시피 책을 연 1대1 인벤토리: `#f` 에 `t a` 가 들어가고 검색은 빈 채다.
  - `<number-input>`: 핫바 칸 위에서 `pressKey(KEY_1)` + `typeChar('1')`. 값이 1 이고 핫바 그대로. `1e2` 를 쳐도 화면이 열려 있다.
  - 포커스된 체크박스 + E: 컨테이너가 닫힌다.
  - 팝오버: 단추로 열고 Esc 는 팝오버만 닫는다. 두 번째 Esc 가 화면을 닫고 `containerMenu == inventoryMenu`.
  - Fabric: 문서 keydown 계수기('1'). 슬롯 위에서 `KEY_1`: 교체가 일어나고 계수기는 0.
- 위키: `Replacing-Vanilla-Screens.md:258`(ko :256): 입력칸(UIML 이나 연결한 바닐라)에 포커스가 있으면 키는 레시피 책 단축키보다 먼저 거기로 간다. 아니면 바닐라 컨테이너 키(E, Q, 1-9, F, 집기)가 돌고, 다른 키는 문서로 간다(단축키, keydown, Esc 로 팝오버 닫기).

### 4.3 슬롯·레시피 책·연결 위젯이 클릭을 받거나 화면을 떠나도 문서 포커스가 남는다 — 확인 (심각도 중간, 새로 찾음)
- 문제
  - 문서는 `doMousePressed` 안에서만 포커스를 바꾼다(`UiDocument.java:1832-1847`). `mouseClicked` 는 세 곳에서 문서를 부르지 않고 돌아간다: 레시피 책(491-493), 연결(496), 슬롯 위(497 검사 → 504 `super`). 바닐라는 바깥 클릭에 포커스를 푼다(`RecipeBookComponent.mouseClicked:383`, `Gui.setScreen` 의 `clearFocus`, `Gui.java:266`).
  - 문서는 owner `this` 로 SDL 글 입력을 켜고 끈다(119-126). `TextInputManager.startTextInput` 은 owner 를 바꾸고, `stopTextInput(owner)` 는 owner 가 맞을 때만 동작한다(49-66).
  - 실패
    1. `#f` 를 누르고, 레시피 검색을 누르고, 슬롯을 누른다. `#f` 가 캐럿을 가진 채 키를 삼키는데 글자는 오지 않는다.
    2. 같은 인스턴스를 떠났다 돌아온다(JEI 보기, 자식, `setScreen(parent)`). `Gui.setScreen` 이 글 입력을 끄고(267), 돌아오면 캐럿이 보이고 키가 삼켜진다.
    3. 8.5-6 을 고친 뒤 슬롯 클릭으로 `#f` 를 풀면, 연결한 바닐라 입력칸(`vanilla="kind:edit"`)이 아직 포커스를 가졌는데 SDL 글 입력이 꺼진다. 모루는 1-1 A 로 바닐라에 남으므로 해당하지 않는다.
- 근거: `UiContainerScreen.java:119-126, 291-315, 491-504, 543-544`, `UiDocument.java:1832-1847`, `BuiltinWidgets.java:491-496`, `mcsrc/…/TextInputManager.java:49-66`, `EditBox.java:541-542`, `Minecraft.java:2951-2952`, `Gui.java:266-267`.
- 고칠 방향(4.2 와 함께)
  - 코어: `public void UiDocument.blur() { input(() -> { focus(null); return false; }); }`. `input()` 을 거치므로 스크립트가 바쁘면 줄을 서고 잠금을 잡는다.
  - 호스트
    - (a) 문서가 아닌 것이 클릭을 처리할 때마다 `doc.blur()`: `rb.mouseClicked` 가 true(491-493), `binding.mouseClicked` 가 true(496), `return super.mouseClicked(…)`(504) 앞. 자리는 4.0 의 순서다. 그때는 바닐라 부품이 SDL 글 입력을 이미 가졌으므로 문서의 `stopTextInput(this)` 는 아무것도 하지 않는다.
    - (b) blur 뒤 `syncTextInput()`: `shadow.binding.textTarget()` 이 입력을 받을 수 있으면 `Minecraft.getInstance().onTextInputFocusChange(box, true)`. 두 로더에서 public 이다.
    - (c) `removed()`(303-315)에서 바닐라 `clearFocus` 처럼 `doc.blur()`.
  - (a) 를 `UiScreen` 의 연결 클릭(`UiScreen.java:573`)에도 넣는다.
- 테스트: 내장 1대1 상자 + `<textfield id="f" style="position: fixed; left: 2px; top: 2px; width: 60px"/>`.
  - `#f` 를 누르고 흙이 든 플레이어 칸을 두 번 누른다(집고 놓기). 그 칸 위에서 `pressKey(KEY_1)`: 교체가 일어났고 `doc.focusedElement() == null`.
  - `#f` 를 다시 누르고 `setScreen(new OptionsScreen(current, options))` 뒤 같은 인스턴스로 돌아온다. `doc.focusedElement() == null` 이고 private `TextInputManager.textInputEnabled`(리플렉션)가 false.
- 위키: `Replacing-Vanilla-Screens.md:258`(ko :256): 슬롯이나 바닐라 조작을 누르면 문서 입력칸의 포커스가 풀린다.

### 4.4 컨테이너 화면에서 IME 조합(preedit)이 보이지 않는다 — 확인 (심각도 중간, 새로 찾음)
- 문제: 호스트에는 `preeditUpdated` 재정의도 조합 그리기도 없다. `KeyboardHandler.submitPreeditEvent`(629-640)는 화면의 포커스 자식에만 가는데, 그것은 null 이거나 레시피 책을 누른 뒤면 레시피 책이다. 그래서 인벤토리·상자의 UIML 입력칸에서 한글·일본어 조합이 보이지 않는다. 연결한 `EditBox`(`EditBox.preeditUpdated` 367-370)도 받지 못한다. 확정된 글은 `charTyped` 로 온다. `UiScreen` 은 처리한다(480-500, 190 에서 되돌림).
- 근거: `UiContainerScreen.java`(`preedit` 없음), 119-127, `UiScreen.java:190, 480-500`, `mcsrc/…/KeyboardHandler.java:629-640`, `RecipeBookComponent.java:497-505`, `EditBox.java:367-370`.
- 고칠 방향(4.2 뒤): `private PreeditEvent preedit;` 를 두고 `preeditUpdated(PreeditEvent e)` 를 `keyPressed` 와 같은 순서로 재정의한다. "연결 먼저" 순서가 아니다.
  1. `rb != null && rb.capturesInput() && rb.preeditUpdated(e)`. `RecipeBookComponent` 는 책이 보이면 늘 true 를 돌려주므로 잡고 있을 때만 부른다.
  2. `doc.caretScreen() != null` 이면 `e` 를 저장하고(`e` 가 null 이거나 `fullText` 가 비면 null) true.
  3. `shadow.binding.preeditUpdated(e)`.
  4. `super.preeditUpdated(e)`. 모드 `EditBox` 자식이 계속 된다.
  - `extractRenderState` 끝에서 문서 캐럿에 `IMEPreeditOverlay` 로 그린다(`UiScreen.paintPreedit` 491-500 을 베낌). `bind()` 의 글 입력 끄기 분기(124-126)에서 지운다.
  - `PreeditEvent`·`IMEPreeditOverlay` 는 이미 두 로더의 공통 코드가 쓴다.
- 테스트: `<textfield id="f"/>` 상자 팩. `#f` 를 누르고 `KeyboardHandler.submitPreeditEvent(mc.gui.screen(), new PreeditEvent("ㅎ", 1, List.of("ㅎ"), 0))`. `preedit` 필드(리플렉션)가 있고 스크린샷을 본다. 연결 `EditBox` 변형: 그 `preeditOverlay` 가 null 이 아니다. 실제 SDL IME 는 손으로 확인한다.
- 위키: 없음.

### 4.5 문서 포인터 리스너나 바쁜 스크립트가 슬롯 밖 클릭을 모두 먹는다 — 확인 (심각도 낮음, 새로 찾음)
- 문제
  - `doMousePressed` 는 `… || sent` 를 돌려준다(`UiDocument.java:1852`). `fire()` 는 대상·조상·document·window 에 리스너가 하나라도 있으면 true 다. passive 도 포함한다(624-642, `ScriptDom.has` 932-938). 스크립트가 바쁘면 `input()` 이 모든 이벤트를 썼다고 한다(744-748).
  - 그러면 499-501 이 true 를 돌려주고 `super` 를 부르지 않는다. `document.addEventListener("pointerdown", …)` 하나로 GUI 밖을 눌러도 든 아이템을 던지지 않고, `children()` 의 모드 위젯이 클릭을 받지 못한다. 휠도 같다(1898, 532).
  - `charTyped` 도 포커스 없이 `doc.charTyped` 를 불러(553) 바쁜 스크립트가 모드 `EditBox` 의 글자를 삼킨다.
- 근거: `UiDocument.java:624-642, 744-748, 1852, 1898`, `ScriptDom.java:932-938`, `UiContainerScreen.java:499-514, 532, 553`.
- 고칠 방향(4.0 의 9단계)
  - 뿌리나 null 상자면 `super.mouseClicked` 먼저, 다음 이벤트만 위해 `doc.mousePressed`. 따로 `docSidePress` 를 세운다.
  - `mouseReleased` 는 `super` 먼저, `docSidePress` 면 `doc.mouseReleased`, `super` 의 결과를 돌려준다.
  - 이런 누름에는 `docPressed` 를 두지 않는다. 두면 510-514 가 빠른 제작 드래그나 바깥 버리기를 끝내는 뗌을 먹는다. 문서가 온전히 가진 누름에만 `docPressed` 를 둔다.
  - `charTyped` 는 `doc.focusedElement() != null` 일 때만 문서로 보낸다(4.2).
- 테스트: 스크립트가 `document.addEventListener("pointerdown", () => {})` 를 부르는 상자 팩. 다이아몬드를 집고 패널 밖 멀리 누른다: `ItemEntity` 가 생기고 커서가 빈다.
- 위키: `Scripting.md` 이벤트 절(ko 같은 절): 컨테이너 화면에서 document 수준 포인터 리스너는 바닐라 바깥 클릭을 막지 않는다.

### 4.6 호스트에 붙은 모드 위젯 위의 UIML 요소가 클릭을 가져간다 — 확인 (심각도 낮음, 새로 찾음)
- 문제: `mouseClicked` 는 `super`(504)보다 문서(497-503)에 먼저 묻고, 호스트의 자식은 `super`(`AbstractContainerScreen.mouseClicked:306` → `ContainerEventHandler.mouseClicked` 42-57)로만 닿는다. 모드는 호스트 자신에 위젯을 붙인다(Fabric `AFTER_INIT` 은 `Screen.init` TAIL, NeoForge `Init.Post`, `Screen.java:344`). 그 위젯은 `extractContents` 에서 문서 위에 그려진다. 바닐라에서는 자식이 늘 슬롯 처리보다 먼저다.
- 근거: `UiContainerScreen.java:497-504, 532`, `mcsrc/…/AbstractContainerScreen.java:101, 306`, `ContainerEventHandler.java:31-57`, `Screen.java:341-344`.
- 고칠 방향: `mouseClicked` 에 `if (getChildAt(event.x(), event.y()).isPresent()) return super.mouseClicked(event, doubleClick);` 를 4.0 의 8단계에 둔다. `pointerBlocked`, `rb`, 연결 뒤다. 팝업이 모드 위젯 위에 그려지기 때문이다(5.5).
  - `ContainerEventHandler.getChildAt` 은 두 로더의 바닐라 기본 메서드다(javap). `RecipeBookComponent.isMouseOver` 는 false 라(507-510) 레시피 책에는 영향이 없다.
  - `mouseScrolled` 는 바꾸지 않는다. `AbstractContainerScreen.mouseScrolled` 는 자식에게 휠을 보내지 않고 `ItemSlotMouseAction`(번들)만 돌린 뒤 false 를 돌려준다(javap 에 super 호출 없음, mcsrc :143-155). 모드 휠이 필요하면 `getChildAt(x, y).map(c -> c.mouseScrolled(x, y, sx, sy))` 를 직접 부른다.
- 테스트: Fabric `AFTER_INIT` 처리기가 모든 `UiContainerScreen` 에, 팩의 `<button onClick=…>` 자리에 `Button` 을 붙인다. 그 자리를 누르면 모드 단추 계수기가 늘고 UIML 동작은 돌지 않는다.
- 위키: 없음.

### 4.7 작은 입력 문제 — 확인·추정 (심각도 낮음, 새로 찾음)
- **누른 채 화면을 떠나면 `docPressed` 가 남는다(추정).**
  - 문제: `docPressed` 는 500 에서 서고 510-511 에서만 지워진다. `added()`(291-300)·`removed()`(303-315)가 지우지 않고, 509 가 `blocked()` 면 지우기 전에 돌아간다. `pointerdown` 처리기가 다른 화면을 열면(단추를 누른 채 `screen.open`) 돌아온 뒤 드래그가 문서로 가고(522) 첫 뗌이 삼켜진다(510-513). 바닐라의 `skipNextRelease`, `isQuickCrafting`, `quickCraftSlots` 가 낡은 채 남는다.
  - 근거: `UiContainerScreen.java:291-315, 499-522`, `mcsrc/…/AbstractContainerScreen.java:350-359, 436-464`.
  - 고칠 방향: `added()`, `removed()`, `mouseReleased` 의 `blocked()` 분기(509), 핫리로드 교체(6.2)에서 `docPressed = false`, `docSidePress = false`.
  - 테스트: 대체된 상자에서 가짜 이벤트로 문서 단추에 `doc.mousePressed`. `setScreen(new OptionsScreen(first, options))` 뒤 Esc 로 돌아온다(2.2 필요). 아이템을 든 채 `mouseClicked`·`mouseReleased` 로 칸 클릭을 끝까지 하면 놓인다.
- **SDL 글 입력이 켜진 동안 Space 로 체크박스·토글이 두 번 바뀐다(추정).**
  - 문제: `Checkbox.keyPressed` 가 Enter·Space 로 바꾸고(`BuiltinWidgets.java:172-176`), `Checkbox.charTyped` 가 `' '` 에 또 바꾼다(179-183). `Toggle` 도 같다(`MoreWidgets.java:67-79`). `UiDocument.charTyped` 는 keydown 이 취소됐을 때만 글자를 건너뛴다. 바닐라 `EditBox` 가 SDL 글 입력을 켜 둘 수 있다(포커스를 가진 채 남은 연결 `EditBox` 등. 모루는 1-1 A 로 바닐라에 남는다).
  - 근거: `BuiltinWidgets.java:172-183`, `MoreWidgets.java:67-79`, `UiContainerScreen.java:543, 553`, `mcsrc/…/AnvilScreen.java:41`, `EditBox.java:551-557`.
  - 고칠 방향: 코어에서 `Checkbox.charTyped`·`Toggle.charTyped` 의 `' '` 분기를 지운다. Space 는 두 백엔드 모두 `keyPressed` 로 온다. MC API 와 무관하다.
  - 테스트: 코어 JUnit. 포커스된 체크박스가 `keyPressed(SPACE)` 와 `charTyped(' ')` 를 받아 한 번만 바뀐다. GameTest: 바닐라 입력칸이 글 입력을 가진 동안 체크박스를 누르고 `pressKey(KEY_SPACE)` + `typeChar(' ')`: 체크됐다.
- **컨테이너 문서에 내레이터가 없다(확인).**
  - 문제: `UiScreen.bind` 는 `doc.setNarrator(…)`(`UiScreen.java:175-179`)로 포커스·호버한 UIML 요소를 읽게 한다. 호스트의 `bind`(112-128)는 두지 않는다. 대체된 인벤토리·상자·화로의 UIML 글·단추·`aria-label` 이 내레이터 사용자에게 들리지 않는다.
  - 근거: `UiScreen.java:175-179`, `UiContainerScreen.java:112-128`.
  - 고칠 방향: 같은 블록을 호스트 `bind` 에 넣는다: `doc.setNarrator(text -> { var n = Minecraft.getInstance().getNarrator(); if (n.isActive()) n.saySystemNow(text); });`. 두 로더가 같다. 6.2 의 다시 불러오기도 `bind()` 를 거치므로 다시 걸린다.
  - 테스트: 대체된 상자를 열고 문서의 내레이터 처리기(리플렉션이나 테스트 접근자)가 null 이 아니다. 내레이터를 켜고 Tab 으로 UIML 단추에 가서 이름이 들리는지 손으로 확인한다.
- **UIML 입력칸에 글을 치는 동안 Ctrl+B 가 내레이터를 바꾼다(추정).**
  - 문제: `KeyboardHandler` 는 `screen.getFocused()` 가 입력을 받는 `EditBox` 가 아닐 때만 Ctrl+B 로 내레이터를 바꾼다(`mcsrc/…/KeyboardHandler.java:476-488`, 내레이터 단축키 옵션이 켜져 있을 때). UIML 입력칸에 포커스가 있어도 화면의 `getFocused()` 는 null 이라 바뀐다. `UiScreen` 도 같다. 게임에서 확인하지 않았다.
  - 고칠 방향: 정하지 않았다. 검사가 화면 입력보다 앞이라 화면 쪽에서 막을 수 없다. 믹스인(그 조건에 `textEntryFocused` 를 더함)과 한계로 적기 중에서 고른다.
  - 테스트: 정한 뒤에 쓴다.
- 위키: 없음. Ctrl+B 를 한계로 두면 `Known-Limitations`(ko 같은 줄).

## 5. 슬롯 배치·그리기

### 5.0 공통: 여러 항목이 함께 쓰는 것
- 프레임 스냅숏
  - `isHovering(int, int, int, int, double, double)` 은 슬롯마다 불린다. `getHoveredSlot` 이 매 프레임(mcsrc `AbstractContainerScreen.java:106`), 마우스 처리기마다(:312, :389, :402) 부른다. 5.5, 6.3, 5.12, 5.10 이 모두 이 재정의에 검사를 더한다. 그대로 넣으면 프레임마다 잠금 걸린 DOM 탐색이 50-90번 는다.
  - 고칠 방향: 프레임마다 한 번, `extractBackground` 의 `doc.paint` 바로 뒤 잠금 안에서 `blocked()`, `oneToOne`(5.12), 덮개 상태(`capturesPointer` 와 열린 팝오버 사각형), 툴팁 검사(5.10)를 찍어 둔다. 마우스 처리기마다 바닐라 처리 전에 다시 찍는다. `isHovering`, `slotAt`, `extractTooltip`(5.10), `showsActiveEffects`(5.15)는 스냅숏만 읽는다. `isHovering` 안에는 잠금도 질의도 없다.
- `guiArea()` 하나
  - 지금 GUI 영역이 세 가지다. 바깥 클릭용 공통 조상 상자(4.1), `leftPos/imageWidth` 용 슬롯 상자 + 8(`doPlaceSlots` 226-240, 5.9 의 대체값), `container-area` 안내(5.16). 그러면 바깥 버리기 규칙과 JEI 배제 영역이 어긋난다.
  - 고칠 방향: 잠금 안 프레임마다 `doPlaceSlots` 에서 계산한다. 보이는 `container-area` 합(5.9) → 뿌리를 뺀 공통 조상 상자(1-6) → 슬롯 상자 + 8 순이다. `leftPos/topPos/imageWidth/imageHeight` 와 `hasClickedOutside` 의 `insideGuiArea` 가 함께 쓴다.
- 실제 값과 비교
  - 5.3 은 프레임마다 배치를 계산하고 바뀐 값만 쓴다. 비교 대상이 캐시면, `restoreSlots`(5.2), 핫리로드 교체(6.2), `vanilla-slots` 분기가 실제 `Slot.x/y`·`leftPos` 를 바꾼 뒤 다음 프레임이 "그대로" 로 보고 슬롯을 바닐라 자리에 둔다.
  - 고칠 방향: 쓰기 전에 실제 값(`slot.x`/`slot.y` public final 필드, 호스트의 `leftPos`/`imageWidth`)을 읽어 비교한다. `placedFor` 는 없앤다. 2.2, 5.2, 6.2 의 "배치 상태 되돌리기" 는 할 일이 없어진다.
- `extractBackground` 순서
  - 5.1 과 5.6 이 둘 다 머리를 고친다. `use=vanilla` 가 `super.extractBackground` 를 건너뛰면 5.1 의 "`super.extractBackground` 뒤" 덧 어둡게가 사라져 세계가 한 번만 어두워진다.
  - 순서
    1. 호스트 자신의 어둡게(`super.extractBackground`): `use=vanilla` 가 아닐 때만.
    2. 좁은 창의 덧 어둡게(`extractTransparentBackground`): 레시피 책이 보이고 좁으면 두 분기 모두.
    3. `doc.paintBackground`(`use=vanilla` 면 바닐라 실행 인자와 함께).
    4. `binding.apply`, `paintBelow`, `doc.paint`, 나머지.
- 칸 해석기 하나
  - 5.7 의 자르기, 5.8 의 바인딩, 5.15 의 17px 맞춤, 1-4 의 번호를 `ContainerWidgets.target(UiElement el, int k)` 하나가 맡는다. `SlotWidget`·`GridWidget` 과 호스트의 `slotPositions` 가 함께 쓴다. 세부는 8절.

### 5.1 좁은 창에서 레시피 책을 열면 문서를 두 번 그리고, 기본 `use`(blur)면 게임이 튕긴다 — 확인 (심각도 높음, 새로 찾음)
- 문제(재현)
  - 레시피 책 분기가 `extractRenderState` 안에서 `this.extractBackground` 를 다시 부른다(455-457). `Screen.extractRenderStateWithTooltipAndSubtitles` 가 이미 불렀다(mcsrc `Screen.java:108-113`). 그래서 `doc.paintBackground` 가 두 번 돈다.
  - 기본 `use` 는 blur 다(`ScreenBackground.java:69-72`). `McGfx.blurBackground`(350-355)의 `blurBeforeThisStratum` 이 두 번째에 `IllegalStateException`("Can only blur once per frame")을 던지고(`GuiRenderState.java:45-48`) `Gui` 가 충돌 보고서로 바꾼다(`Gui.java:178-187`).
  - 조건: `AbstractRecipeBookScreen`(인벤토리, 화로, 제작대) 위 `vanilla-slots` 이고 그림자 화면 폭이 379px 보다 좁다(예: 1024x768, GUI 배율 3). 내장 문서는 `use=none` 이라 괜찮다.
  - blur 가 없어도 `doc.paint`, 애니메이션, `binding.apply`, `placeSlots` 가 프레임마다 두 번 돈다.
- 근거: `UiContainerScreen.java:326-337, 455-457`, `ScreenBackground.java:69-72`, `McGfx.java:350-355`, `UiDocument.java:1346-1353`, `mcsrc/…/Screen.java:108-113, 391-404`, `GuiRenderState.java:45-48`, `AbstractRecipeBookScreen.java:33, 58-59`, `Gui.java:178-187`.
- 고칠 방향: 바닐라처럼 두 번째 어둡게를 문서 앞에 그린다(5.0 순서).
  - `extractBackground`: `var rb = recipeBook(); if (rb != null && rb.isVisible() && recipeNarrow()) extractTransparentBackground(graphics);` 다음 문서를 한 번 그린다.
  - 456-457 을 `if (rb.isVisible() && recipeNarrow()) this.hoveredSlot = null; else this.extractContents(graphics, mouseX, mouseY, a);` 로 바꾼다.
  - 결과는 바닐라와 같다. 세계는 두 번 어둡고, GUI 는 밝기 그대로이고, 책 아래 슬롯·아이템이 없다.
  - `extractRenderState` 안에서 `extractTransparentBackground` 를 부르는 안은 문서의 GUI 를 어둡게 한다.
  - `Screen.extractTransparentBackground` 는 public, `hoveredSlot` 은 protected 다(두 로더).
  - 보강: `McGfx.blurBackground` 의 `blurBeforeThisStratum` 을 `UiScreen.java:415-422` 처럼 `try/catch(IllegalStateException)` 으로 감싼다. 어떤 문서도 이 길로 게임을 튕기지 못한다.
- 테스트: `use=none` 이 없는 1대1 인벤토리 팩. 그림자 폭이 379px 보다 좁아지는 창 크기와 GUI 배율에서 레시피 책을 열고 몇 틱 기다린다. 튕기지 않고 `.gui` 가 그려진다. 바닐라와 스크린샷 비교: 책 밖, GUI 안의 화소가 바닐라보다 어둡지 않다.
- 위키(고치기 전): `Known-Limitations`(ko 같은 줄): `vanilla-slots` 컨테이너 문서는 `use="none"` 이 필요하다. `Replacing-Vanilla-Screens.md:262-276`(ko :260-274): 예제가 `use="none"` 을 쓰는 이유를 적는다.

### 5.2 옮긴 `Slot.x/y` 가 닫은 뒤에도 공유 `player.inventoryMenu` 에 남는다 — 확인 (심각도 중간, code-issues 8.5-3)
- 문제
  - `doPlaceSlots` 가 메뉴 슬롯마다 리플렉션으로 `Slot.x/y` 를 쓰고(252-257), 문서가 놓지 않은 슬롯은 `OFFSCREEN = -10000`(51)으로 보낸다. `removed()`(303-315)는 되돌리지 않는다.
  - 화면보다 오래 사는 `Slot` 은 `player.inventoryMenu` 것뿐이다. `ChestMenu` 등은 새로 만들고 크리에이티브는 `SlotWrapper` 복사본을 쓴다.
  - 옮긴 자리가 그 뒤의 모든 바닐라 `InventoryScreen` 에 나온다: `openWithoutReplacing`/`uiux:screen.openVanilla`, `build` 의 바닐라 유지(164, 167, 172, 182), 대체를 끄거나 팩이 바뀜(설정은 가로챌 때마다 다시 읽음, 136), 지금 자리를 믿는 다른 팩의 `vanilla-slots` 문서(217-219). 새 `LocalPlayer` 가 생길 때까지 간다.
  - 자유 배치 팩만 일으킨다. 내장 팩은 1대1 이라 슬롯을 옮기지 않는다.
- 근거: `UiContainerScreen.java:51, 217-219, 252-261, 303-315`, `ScreenReplacer.java:98-102, 136, 164-182, 192-194`, `mcsrc/…/Slot.java:14-15`, `InventoryScreen.java:31`.
- 고칠 방향
  - `private static final Map<Slot, int[]> HOME = new WeakHashMap<>()`(렌더 스레드 전용). `Slot` 은 동일성으로 비교하고, `LocalPlayer` 를 새로 만들면 항목이 빠진다.
  - `doPlaceSlots` 가 처음 쓰기 전에(255-256) `HOME.putIfAbsent(slot, new int[]{slot.x, slot.y})`.
  - `restoreSlots()`: `menu.slots` 중 항목이 있는 슬롯에 `slotX/slotY.setInt` 로 `HOME` 값을 쓰고 항목을 지운다. 부르는 곳
    - (a) `removed()` 의 `menu.removed` 뒤(`super.removed()`, 3.3 뒤면 `original.removed()`).
    - (b) `vanilla-slots` 분기 시작(217). 실행 중이나 핫리로드로 `vanilla-slots` 로 바뀌어도 깨끗하다.
    - (c) 258-261 의 catch. 반쯤 옮긴 메뉴를 남기지 않는다.
  - 화면별 `IdentityHashMap` 안은 쓰지 않는다. 앞 호스트가 옮기고 되돌리지 않은 자리를 원래 자리로 적는다. NeoForge 고아 호스트 경로, 반복 중 예외, 2.2 전의 겹친 호스트에서 그렇다.
  - 자식에서 돌아오면 `init()` 이 다시 놓는다. 리플렉션은 그대로 둔다(JEP 500 은 5.13).
- 테스트
  - `inventoryMenu` 슬롯마다 x/y 를 적어 둔다. `gt_cont` 인벤토리 문서 `<screen><column container-area="true"><item-grid from="36" count="9"/></column></screen>` 를 연다. 9번 x == -10000 이고 36번이 옮겨졌다.
  - Esc 뒤 `openWithoutReplacing(new InventoryScreen(player))` 나 설정 `packs` 를 `""` 로. 모든 x/y 가 적어 둔 값이다(9번 (8,84), 36번 (8,142)).
  - 깨진 XML 문서로도 반복한다(대체가 실패해 바닐라가 열림).
  - `/uiux openVanilla` 명령은 없다. 스크립트 API `uiux:screen.openVanilla` 나 `ScreenReplacer.openWithoutReplacing` 을 쓴다.
- 위키: 없음.

### 5.3 배치만 바뀌는 다시 배치 뒤 슬롯 자리가 낡는다(스크롤, `{binding}` 글, 스크립트 데이터, 언어, 늦은 그림 크기, 팝오버, 전이) — 확인 (심각도 중간, 새로 찾음)
- 문제
  - `doPlaceSlots` 는 `layout == placedFor` 면 일찍 돌아간다(221-223). 새 뿌리를 만드는 것은 `relayout()` 뿐이다(`UiDocument.java:1283-1299`). `replace()` 는 `placeDirty` 일 때 같은 뿌리에서 상자를 제자리에서 옮긴다(1302-1307, `LayoutEngine.placeAgain` 68-70).
  - 원인: 스크롤(`BuiltinWidgets.java:585-590`), 바인딩 글(855-860), bind/unbind(793-796, 835-841), 스크립트 데이터(930-951), 별칭(906-910), 언어(1218-1221), 그림·미디어 크기(`requestRelayout` 319, `UiApi.java:298-304`), 팝오버 위치(1304), 스크립트 스레드의 `forceLayout`(732-736). 첫 프레임도 낡을 수 있다. `init` 이 배치하고 첫 그리기가 바인딩을 푼다.
  - CSS 전이와 `element.animate()` 는 다시 배치 없이 `paintMatrix` 를 옮긴다(`UiPainter.java:293`).
  - 그래서 UIML 틀은 움직이고 바닐라 아이템과 클릭 상자는 그대로다.
  - 휠 검사 `!slotAt && doc.mouseScrolled`(532) 때문에 슬롯으로 꽉 찬 격자는 틈에서만 스크롤된다.
  - 자유 배치만 해당한다.
- 근거: `UiContainerScreen.java:184-192, 221-223, 334-336, 532`, `UiDocument.java:319, 732-736, 793-960, 1218-1221, 1283-1328`, `LayoutEngine.java:68-70`, `BuiltinWidgets.java:585-590`, `UiElement.java:204-210`, `mcsrc/…/AbstractContainerScreen.java:143-155`.
- 고칠 방향
  - `placedFor` 검사를 없앤다. `placeSlots()` 를 부를 때마다 `slotPositions()` 를 계산한다. 이미 184-192 에서 `doc.lock()` 안이고, 336 의 `doc.paint` 뒤 프레임마다 한 번과 `init` 에서 불린다.
  - `Slot.x/y`, `leftPos/topPos`, `imageWidth/imageHeight` 는 실제 값과 다를 때만 쓴다(5.0).
  - 비용이 보이면 DOM 구조가 바뀔 때까지 `queryAll` 결과를 캐시한다.
  - `placementVersion` 계수기는 쓰지 않는다. 전이와 `paintMatrix` 는 다시 배치도 버전 변화도 없이 상자를 옮기고, 5.4 는 프레임마다의 값이 필요하다.
  - 휠(532-533)은 4.0 순서를 따른다. 슬롯 위면 `if (super.mouseScrolled(x, y, sx, sy)) return true; return doc.mouseScrolled((int) x, (int) y, sy);`. `AbstractContainerScreen.mouseScrolled` 는 번들 `ItemSlotMouseAction` 이 썼을 때만 true 다(두 로더 같음). 그 밖은 지금처럼 문서 먼저.
- 테스트
  - 9x6 상자 `<scroll id="sc" style="height:54px"><item-grid id="g" from="0" count="54" columns="9"/></scroll>`. 0번 칸(번들 아님) 위 휠: 스크롤이 움직이고, 2프레임 뒤 `origin[1] + slot(9).y` 가 둘째 줄의 화면 y + 1 이다.
  - 0번에 번들을 두면 휠이 번들을 돌리고 스크롤하지 않는다.
  - 바인딩: 격자 앞 row 에 `<label text="{gt.w}"/>` 와 길이가 바뀌는 `doc.bind` 공급자. `origin[0] + slot(9).x == g.x() + 1`(도우미 `ScreenReplaceClientGameTest.java:582-589`).
- 위키: `Replacing-Vanilla-Screens.md` 컨테이너 절(ko 같은 절): 스크롤 안의 격자는 스크롤을 따른다.

### 5.4 변환·잘라내기·숨김·가림이 걸린 슬롯 요소도 바닐라 슬롯을 그대로 놓는다 — 확인 (심각도 중간, 새로 찾음)
- 문제: `slotPositions` 는 `width <= 0` 만 건너뛴다(171, 176).
  - CSS 변환은 그릴 때만 적용된다(`paintMatrix`, `UiPainter.java:289-300`). 틀과 `:hover` 는 움직이고 아이템과 클릭 상자는 그대로다.
  - 잘라내기(`overflow:hidden`, `<scroll>`)는 그리기 전용이다(361-385). 바닐라 `extractSlot` 은 scissor 없이 그려(mcsrc 199-247) 보이는 영역 밖 칸이 옆 UI 위에 그려지고 눌린다.
  - `visibility:hidden` 은 상자 크기를 둔다(`UiPainter` 의 `hidden()` 216, 342 에서 적용). `opacity:0` 이어도 아이템이 보인다.
  - 격자 위에 그린 패널은 아래의 살아 있는 슬롯을 숨기지 못한다.
  - `display:none` 과 `visible:false` 는 상자가 놓이지 않아 괜찮다.
- 근거: `UiContainerScreen.java:168-181`, `UiPainter.java:216, 289-300, 342, 361-385`, `LayoutBox.java:53-56, 69-73`, `InkBounds.java:63`, `UiDocument.java:1566-1588`, `mcsrc/…/AbstractContainerScreen.java:135-167, 199-247, 282-290`.
- 고칠 방향(5.3 뒤, 1-7 A)
  - 코어: `public int[] UiDocument.visibleCellOrigin(UiElement e, int x, int y)`(잠금 안).
    - `e.box()` 에서 부모로 올라간다. 상자가 `!visible()`(`LayoutBox.java:69-73`)이거나, `visibility` 가 hidden/collapse 이거나, `opacity` 가 0 이면 null.
    - `InkBounds.clips(style, tag)` 가 참인 조상의 잘라내기 사각형을 겹치고, 18x18 틀 전체가 그 안에 있어야 한다. `InkBounds.clips` 는 `core.render` 패키지 전용이라(`InkBounds.java:63`) public 으로 바꾸거나 감싼 public `UiDocument` 도우미를 둔다. 선택이 아니다.
    - scissor 는 쓰지 않는다. private 강조 스프라이트(157-167)와 호버·클릭 판정을 자르지 못한다.
    - 조상의 `paintMatrix` 를 합친다. 이동뿐이면 e/f 를 더한다. 크기·회전이면 변환된 가운데에 칸을 두고 한 번 `doc.warn` 한다. tags 쪽의 "이동이 아니면 null" 대신 이것을 고른다. 크기를 바꾼 패널도 슬롯을 쓸 수 있다.
    - 가림: 칸 가운데의 맨 위 상자가 e 나 그 자손이어야 한다. 기존 `hit()`(`UiDocument.java:1571-1593`)를 쓴다. `pointer-events:none` 과 `visibility` 를 이미 따른다. 팝업·모달 층은 5.5 가 맡으므로 여기서는 보지 않는다.
    - 가려서 뺀 칸이 있으면 한 번 `doc.warn` 해 작성자가 이유를 안다. 장식 덮개는 `pointer-events:none` 을 써야 한다고 문서에 적는다.
  - `slotPositions` 가 칸마다 이 도우미를 부르고 null 칸은 `OFFSCREEN` 으로 보낸다. 스크롤 중 칸이 나타났다 사라지는 것은 받아들인다.
  - 들어가면 5.9 와 4.1 의 영역 검사를 이 보임 검사로 바꾼다.
- 테스트
  - 54칸 격자를 `<scroll style="height:18px">` 로 감싼 9x6 상자: `menu.getSlot(9).y == -10000`. 0번 위 휠: 9번이 놓이고 0번이 화면 밖으로 간다.
  - 격자에 `style="translate: 20px 0"`: 슬롯 x 가 따라간다.
  - `item-slot` 에 `visibility:hidden`: 그 슬롯이 화면 밖이다.
  - 격자 일부를 덮는 absolute 패널: 덮인 칸이 화면 밖이고 경고가 하나다. 같은 패널에 `pointer-events:none`: 칸이 남는다.
- 위키: `Built-in-Tags.md:94-95`(ko 같은 줄): `item-slot`·`item-grid` 는 이동과 잘라내기를 따르고, 크기·회전은 어림한다(경고). 숨겼거나 잘렸거나 가려진 칸은 쓸 수 없다. 칸 위 장식에는 `pointer-events:none` 을 쓴다.

### 5.5 UIML 팝업·드롭다운·모달·팝오버·툴팁·토스트가 바닐라 아이템 아래에 그려지고 입력이 그것을 뚫는다 — 확인 (심각도 중간, 새로 찾음)
- 문제
  - 문서 전체가 `paintPopupAndTooltip`·`paintToasts`(`UiDocument.java:1445-1446, 1466-1491`)까지 `extractBackground` 에서 그려진다(334). `Screen` 은 `extractBackground` 와 `extractRenderState` 사이에 `nextStratum` 을 부르므로(`Screen.java:108-113`) 슬롯·아이템·든 아이템이 그 위에 그려진다.
  - 입력: `slotAt` 검사(497)가 `doc.mousePressed` 보다 먼저라, 슬롯 위에서는 팝업 먼저 규칙(1811-1820), 바깥 누름 닫기(1821-1824), 모달 막기(1827-1828)가 돌지 않는다.
    - 슬롯 위의 드롭다운 항목을 고르면 아이템을 집고 팝업은 열린 채다.
    - 모달이 슬롯을 막지 않는다. 포커스가 없으면 모달이 열린 채 E/Q/1-9 가 돈다.
    - `mouseScrolled` 도 같다(532).
- 근거: `UiContainerScreen.java:334, 431-434, 454-461, 497-504, 532`, `UiDocument.java:1445-1446, 1466-1491, 1811-1828`, `mcsrc/…/Screen.java:108-113`, `AbstractContainerScreen.java:98-133, 106, 312, 389, 402`.
- 고칠 방향
  - 코어
    - `UiDocument.setDeferredOverlays(boolean)`: 켜면 `paint` 가 `paintPopupAndTooltip`·`paintToasts` 를 건너뛴다.
    - `paintOverlays(UiGfx)`: 잠금 안에서, 저장한 마우스 위치로 둘을 그린다.
    - `capturesPointer()`: `popupNode != null || modalDialog() != null`.
    - `pointerBlocked(x, y)`: `capturesPointer()` 이거나 점이 열린 팝오버 상자 안.
    - 팝오버를 트리 안에서 그린다면(1396-1449 의 순서 확인) 덮개 단계에 넣는다.
  - 호스트
    - `bind()`(112)에서 `setDeferredOverlays(true)`.
    - `public void extractCarriedItem(GuiGraphicsExtractor g, int mx, int my)`(두 jar 에서 public, mcsrc :117)를 재정의한다: `shadow.paintOverlay(…)`(5.11 이 여기로 옮김), `g.nextStratum(); doc.paintOverlays(new McGfx(g, font)); super.extractCarriedItem(g, mx, my);`.
    - 두 분기 모두 `extractContents` 바로 뒤에 돈다. 454 의 `super` 를 거치거나 461 에서 직접 부른다. NeoForge 에서는 `Foreground` 게시(92-94) 뒤다. 그리는 순서는 문서, 아이템, 외래 위젯, 덮개, 든 아이템, 미룬 툴팁이 된다.
    - `super.extractRenderState` 전체 뒤에 그리는 안(input)은 바닐라가 마지막에 그리는 든 아이템을 덮는다. `extractRenderState` 를 고쳐 쓰는 안(layout)은 두 분기 모두에 `Foreground` 게시가 필요하다. 그래서 둘 다 쓰지 않는다.
  - 입력
    - `isHovering`(431-434)은 스냅숏(5.0)의 `pointerBlocked` 가 참이면 false. 바닐라의 호버·클릭·드래그·뗌·툴팁은 모두 `getHoveredSlot`·`isHovering` 을 거친다. `hoveredSlot = null` 대입은 남지 않는다(106, 312, 389, 402 에서 다시 계산). `slotAt` 도 이때 false.
    - `mouseClicked`·`mouseScrolled` 는 `pointerBlocked` 면 문서 먼저(4.0 의 3단계, `docPressed = true`). 열린 팝오버는 바깥 누름에 가볍게 닫히기만 하고, 그 클릭은 슬롯으로 이어진다.
    - 모달이 열려 있으면 키는 문서 먼저이고, Esc 를 빼고 컨테이너 키를 삼킨다(4.2 의 7단계).
- 테스트
  - 코어 JUnit: `capturesPointer`·`pointerBlocked`(팝업, 모달, 팝오버).
  - GameTest: 목록이 격자와 겹치는 `<select id="sel" options="a,b,c"/>`, 0번 칸에 다이아몬드. select 를 열고 0번 위 항목을 누르면 값이 바뀌고, 커서가 비고, 0번에 다이아몬드가 그대로다. 스크린샷에서 목록이 아이템 위다.
  - 격자 위 `<dialog open modal>`: 슬롯 클릭에 커서가 비고 강조가 없다.
- 위키: `Replacing-Vanilla-Screens.md:258`(ko :256): 팝업이나 모달이 열려 있지 않으면 슬롯 위 입력은 바닐라로 간다. 팝업은 아이템 위에 그려진다. 고치기 전에는 "문서 덮개가 아이템 아래에 그려진다" 를 적는다.

### 5.6 컨테이너 화면에서 `use="vanilla"` 와 `vanilla-paint-layer="below"` 가 무시된다 — 확인 (심각도 중간, 새로 찾음)
- 문제
  - `extractBackground` 는 인자 하나짜리 `doc.paintBackground`(329)를 불러 바닐라 층을 무시한다(`UiDocument.java:1370-1394`, 값은 `ScreenBackground.java:85-87` 에서 읽음).
  - `shadow.binding.paintBelow` 도 부르지 않는데 `above` 는 below 그리기를 뺀다(`VanillaBinding.java:476-481, 719-721`).
  - 그래서 `<screen use="vanilla">` 는 GUI 텍스처 자리에 아무것도 그리지 않고, `vanilla-paint-layer="below"` 부분은 조용히 빠진다.
  - `renderBg` 에만 있는 그림을 맡기는 가장 싼 길이 막혀 있다: 양조기 거품·연료·진행, 지도 제작대 지도, 대장장이 작업대 힌트·미리보기, 숫돌 오류 아이콘, 말 모델. 모루는 1-1 A 로 바닐라에 남으므로 모루 오류 아이콘은 2.3 2단계 꾸미기 모드에서만 해당한다.
- 근거: `UiContainerScreen.java:326-337`, `UiDocument.java:1345-1394`, `ScreenBackground.java:85-87`, `VanillaBinding.java:476-481, 503, 719-721, 792-805`, `UiScreen.java:411-424, 455`.
- 고칠 방향(5.0 순서)
  1. `binding.apply`(332)와 `doc.paint`(334) 사이에 `UiScreen.java:455` 처럼 늘 `shadow.binding.paintBelow(graphics, mx, my, a)`. 오류 패널이 막는 동안은 -1/-1.
  2. `use=vanilla`: `doc.background().vanilla() && shadow != null && vanillaSlots()` 면 호스트의 `super.extractBackground`(327)를 건너뛰고, `UiScreen.java:411-424` 처럼 `try/catch(IllegalStateException)` 안에서 `doc.paintBackground(gfx, () -> shadow.original.extractBackground(graphics, mouseX, mouseY, a))`. 원래 화면의 어둡게와 미룬 자막이 꼭 한 번 돈다. 점검 때 나온 다른 안은 두 번 어둡게 했다.
  - 자유 배치에서는 원래 화면이 자기 `leftPos` 에 그리므로 한 번 `doc.warn`("use=vanilla needs vanilla-slots on container screens").
  - 이때 `InventoryScreen` 의 플레이어 모델은 낡은 `xMouse/yMouse` 를 본다(81-86, 104). 문서에 적는다.
- 테스트
  - 상자 `<screen vanilla-slots="true" use="vanilla"/>`: GUI 모서리 화소가 `vanillaContainerScreenshot`(487-499)과 같다.
  - `use="vanilla"` 양조기 문서가 바닐라 스크린샷과 같고 경고가 없다.
  - `use="none"` 에 `<stack class="gui" vanilla="screen" vanilla-paint="extractBackground" vanilla-paint-layer="below"/>` 가 같은 화소를 낸다. 이 경우는 7-2 의 `vanilla-paint` 표 항목이 필요하다.
- 위키: `Replacing-Vanilla-Screens.md` 컨테이너 절(ko 같은 절): `vanilla-slots` 컨테이너 문서에서 `use="vanilla"` 가 원래 배경(진행·미리보기 포함)을 그린다. `vanilla-paint-layer="below"` 도 된다.

### 5.7 `item-grid` 의 `count`·`columns`·`from` 에 상한이 없다 — 확인 (심각도 중간, 새로 찾음)
- 문제
  - `GridWidget.count()` 는 `max(0, attr)` 뿐이다. `paint` 가 매 프레임 `count` 번, 칸마다 `fillRect` 5번 돈다(`ContainerWidgets.java:62-80`).
  - `intrinsicHeight` `((count+cols-1)/cols)*18` 이 넘치고(count=2e9, cols=9) `intrinsicWidth` `cols*18` 도 넘친다.
  - 호스트의 `slotPositions` 가 문서 잠금 안에서 `count` 번 `HashMap` 에 넣는다(175-179).
  - 위젯은 전역 등록이고(`UiApi.java:88`) `ScriptDom.BAD_TAGS`(27)에 없어 서버 UI 와 스크립트도 쓴다. "서버가 일으킬 수 없다" 는 틀렸다. 멈춤 자체는 돌려 보지 않았다.
- 근거: `ContainerWidgets.java:62-80`, `UiContainerScreen.java:175-192, 253-256`, `UiApi.java:88`, `ScriptDom.java:27`, 8.2.
- 고칠 방향(지금. 8절 1단계를 기다리지 않는다)
  - `from` 은 자르지 않는다. 음수 `from` 을 자르면 칸 위치가 모두 밀린다.
  - `count` 는 [0, 256](해석기가 생기면 그 메뉴 크기), `columns` 는 [1, 64] 로 자른다. `for (k = max(0, -from); k < min(count, size - from); k++)` 로 돈다. 범위 밖 칸은 건너뛰고 칸 위치는 그대로다.
  - 이 규칙은 5.0 의 해석기 하나에 두고 `GridWidget` 과 `slotPositions` 가 함께 쓴다. 다르면 틀과 놓인 슬롯이 어긋난다.
  - 고유 크기는 `long` 으로 계산해 `int` 로 포화한다.
  - 잘라낸 것이 있으면 요소마다 한 번 경고한다.
  - 옛 계획 9.2 의 0..41 은 쓰지 않는다. 큰 상자는 89번까지 쓴다. 8절의 해석기가 대상 메뉴 크기로 자른다: 호스트의 메뉴, `inventoryMenu`(46), `numbering="inventory"` 면 41, 플레이어가 없으면 256.
  - 순수 Java 다.
- 테스트
  - `limits.uiml`(8.11 의 1번)에 `<item-grid count="2000000000" columns="2000000000"/>`. 팩 화면으로, 서버 UI 문서로(`ClientSync` 여는 경로나 같은 XML 의 `UiScreen`), 상자 대체로 연다. 5프레임 뒤 그려지고, 요소 높이가 [0, ceil(자른 count/cols)*18] 안이고, 상자 슬롯을 쓸 수 있다.
  - `<item-grid from="-2" count="5"/>`: 칸 2-4 에 슬롯 0-2 가 놓인다.
- 위키: `Built-in-Tags.md:95`(ko 같은 줄): `count`·`from` 은 메뉴 크기로 제한된다.

### 5.8 `slot`·`from`·`count`·`columns` 의 `{binding}` 과 `<for>` 별칭이 무시된다 — 확인 (심각도 중간, 새로 찾음)
- 문제
  - 호스트의 `attrInt`(158-165)와 `ContainerWidgets.attrInt`(39-46)가 `UiElement.attr` 원문(`UiElement.java:41`)에 `Integer.parseInt` 를 부른다. `{n}` 은 예외라 `slot` 이 -1(놓지 않음), `count` 가 0 이 되고 모든 메뉴 슬롯이 `OFFSCREEN` 으로 간다.
  - `<for>` 는 반복 변수를 별칭(`{__uiuxNi}`, `UiDirectives.java:480-515`)으로 바꿔 같은 길에 걸린다.
  - XSD `int` 형식은 바인딩을 받고(`docs/schema/uiml.xsd:9`) 검사기는 `{` 가 든 값을 건너뛴다(`UiValidator.java:85`). 작성자는 경고를 받지 못한다.
  - 그래서 `chest.uiml` 하나로 9x1..9x6 격자 크기를 정할 수 없다.
- 근거: `UiContainerScreen.java:158-177`, `ContainerWidgets.java:39-46`, `UiElement.java:41`, `UiDirectives.java:480-515`, `UiDocument.java:857-858, 895-910, 1108-1115`, `docs/schema/uiml.xsd:9`, `UiValidator.java:85`.
- 고칠 방향(5.3 뒤)
  - 공유 `intAttr` 도우미 하나를 두 `attrInt` 와 해석기가 쓴다. 원문에 `{` 가 있으면 `parseInt` 전에 `doc.resolveText(v)`(`UiDocument.java:1108-1115`)로 푼다. 잠금은 재진입이고 `slotPositions` 는 이미 잡고 있다. 문서 전역인 `<for>` 별칭도 이것으로 풀린다.
  - 위젯은 크기(`count`, `columns`)를 레이아웃 때, `slot`/`from` 을 그릴 때 푼다. 바인딩이 바뀐 뒤 다시 놓는 것은 5.3 이 맡는다.
  - (추정) `LayoutEngine.placeAgain` 이 `UiWidget.intrinsicWidth/Height` 를 다시 묻는지 확인한다. 묻지 않으면 격자가 마지막에 푼 크기를 낸다. 그때는 풀린 `count`·`columns` 가 바뀌면 호스트가 새 public `doc.requestRestyle()` 을 부른다(`markDirty` 는 패키지 전용).
- 테스트
  - `doc.bind("gt.n", () -> 27)` 과 `<item-grid from="0" count="{gt.n}"/>`: 26번이 놓인다. 공급자를 9 로 바꾸면 2틱 안에 26번이 `OFFSCREEN` 이다.
  - 세 원소 목록의 `<for each="{gt.list}" index="i"><item-slot slot="{i}"/></for>`: 0-2번이 놓인다.
  - 8절 뒤: `ChestMenu.threeRows`·`sixRows` 에서 `{menu.containerSlots}`.
- 위키: `Built-in-Tags.md:94-95`(ko 같은 줄): 값에 `{바인딩}` 을 쓸 수 있다.

### 5.9 숨겼거나 놓이지 않은 `container-area` 요소가 GUI 원점을 (0,0) 으로 끈다 — 확인 (심각도 낮음, 새로 찾음)
- 문제
  - 영역 반복(226-232)이 놓였는지 보지 않고 모든 `[container-area=true]` 를 합친다. 상자가 없으면 0 으로 읽히고(`UiElement.java:202-210`), 숨긴 자식은 놓이지 않는다(`LayoutEngine.java:240-245, 1297-1312`).
  - `display:none`, `visible:false`, 비활성 탭, 닫힌 대화상자 안의 영역 하나가 `leftPos = topPos = 0` 으로 만들고 `imageWidth/imageHeight` 를 먼 끝까지 늘린다(248-251).
  - 그러면 왼쪽 위를 눌러도 든 아이템을 떨어뜨리지 않고, `leftPos/imageWidth` 를 읽는 모드(JEI/REI/EMI 배제 영역, 정렬 단추)가 틀린 사각형을 본다. 슬롯은 맞게 놓인다.
- 근거: `UiContainerScreen.java:171, 226-251`, `UiElement.java:202-210`, `LayoutEngine.java:240-245, 1297-1312`.
- 고칠 방향
  - 먼저(12절 2단계, 4.1 과 함께): `a.box() == null || a.width() <= 0 || a.height() <= 0` 이거나 `LayoutBox.visible()` 이 거짓인 영역을 건너뛴다.
  - 5.4 가 들어가면 같은 보임 검사(숨긴 조상, 비활성 탭, 닫힌 대화상자)로 바꾼다.
  - 모두 건너뛰면 5.0 `guiArea()` 의 다음 단계로 간다. 4.1 의 `insideGuiArea` 와 같은 도우미다.
- 테스트
  - `<screen><column id="a" container-area="true"><item-grid from="9" count="27"/></column><stack container-area="true" style="display:none"/></screen>`: `UiContainerScreen.origin(screen) == {#a.x(), #a.y()}`.
  - 바인딩으로 둘째 영역의 `visible` 을 바꿔도 같다.
- 위키: `Built-in-Tags`·`Replacing-Vanilla-Screens` 컨테이너 절(ko 같은 절): 숨긴 `container-area` 요소는 무시한다.

### 5.10 `<item-slot>`·`<item-grid>` 나 그 조상의 작성자 툴팁이 바닐라 아이템 툴팁과 함께 뜬다 — 확인 (심각도 낮음, 새로 찾음)
- 문제: 코어 툴팁은 `hoverNode` 와 조상을 따라가고(`UiDocument.java:1477-1481`) `extractBackground` 에서 그린다(334). 호스트는 `extractTooltip` 을 재정의하지 않아 바닐라 것(mcsrc 169-176)도 뜬다. 8.5 의 규칙(작성자 툴팁이 이기고 `tooltip=""` 는 바닐라를 끔)이 컨테이너 화면에 없다. 코어는 빈 값을 건너뛰므로(:1480) 지금 `tooltip=""` 는 아무것도 하지 않는다.
- 근거: `UiDocument.java:1477-1481`, `UiContainerScreen.java:334, 462`, `mcsrc/…/AbstractContainerScreen.java:169-176`.
- 고칠 방향(5.5 뒤)
  - protected `extractTooltip(GuiGraphicsExtractor, int, int)`(javap)를 재정의한다.
  - 5.0 스냅숏에 `doc.hitTest(mx, my)` 에서 `parent()` 로 올라가며 `tooltip` 속성을 가진 노드가 있는지 적어 둔다. `attr != null` 로 보므로 `tooltip=""` 도 친다.
  - 그런 노드가 있거나 `pointerBlocked(mx, my)` 면 돌아가고, 아니면 `super`. 462 에서 `this.extractTooltip` 을 부르는 레시피 책 분기도 덮는다.
  - 5.5 전까지 작성자 툴팁은 아이템 아래에 있다.
- 테스트: `<item-grid tooltip="Storage" …/>`, 0번(다이아몬드) 위에 500ms. 테스트 계수기 `vanillaTooltipCalls()`(super 분기에서 늘림)가 늘지 않는다. 속성이 없으면 는다. `tooltip=""` 도 바닐라 툴팁을 숨긴다.
- 위키: `Built-in-Tags`(ko 같은 절): 아이템 칸의 툴팁 우선순위.

### 5.11 모든 컨테이너 화면을 꾸미는 모드가 두 번 붙는다 — 추정 (심각도 낮음, 새로 찾음)
- 문제
  - 그림자 화면(`ShadowScreen.java:96-108`)과 호스트가 둘 다 `Screen.init(w, h)` 를 돌려 NeoForge `Init.Post` 와 Fabric `AFTER_INIT` 이 두 번 온다. 정렬 단추 모드는 위젯을 둘 다에 붙인다.
  - 그림자 쪽 위젯은 외래로 분류되어(110-128) `paintOverlay`(188-201)가 바닐라 자리에 그리고, 클릭을 먼저 받는다(`UiContainerScreen.java:489`). 자유 배치에서는 단추 둘이 보이고 1대1 에서는 겹친다.
  - `paintOverlay` 는 `extractCarriedItem` 뒤에 돌아(461, 465-467) 덮개 위젯이 든 아이템을 덮는다.
  - 그림자 화면용으로 만든 tick·afterExtract·remove 이벤트도 일반 컨테이너 리스너에 두 번 간다.
  - 코드 경로는 확인했고, 걸리는 모드는 모른다.
- 근거: `ShadowScreen.java:96-128, 188-206, 232-240`, `UiContainerScreen.java:461, 465-467, 489`, `mcsrc/…/Screen.java:336-346`.
- 고칠 방향(5.5 뒤)
  - `ShadowScreen.overlayTargets()`, `paintOverlay()`, `foreign()` 에서 늦게 거른다. `attachShadow` 에 호스트 `Screen` 을 넘기고, `host.children()` 에 같은 클래스·같은 모드(`ScreenHooks.modOf`)·같은 메시지(`keyOf` 나 글)의 위젯이 있으면 외래 위젯 f 를 건너뛴다.
    - 자식은 그리기·클릭 때 읽으므로 `Init.Post`·`AFTER_INIT` 에서 붙인 위젯도 센다.
    - 호스트 쪽을 남긴다. 모드가 추적하는 살아 있는 화면 객체에 붙어 있다.
    - 로그는 한 번. 맞추기는 어림이다.
    - `init()` 직후 기록하는 안은 너무 이르다. `AFTER_INIT`·`Init.Post` 는 `init()` 뒤에 돈다. `twinsPending` 안은 상태가 더 든다.
  - `paintOverlay` 를 든 아이템 앞, 5.5 의 `extractCarriedItem` 재정의로 옮긴다. 461 과 465-467 의 호출을 지우되 `afterExtract` 는 둔다.
  - 두 번 가는 이벤트는 문서에만 적는다. 막으면 원래 클래스만 노리는 모드가 깨진다.
- 테스트: 표시를 단 Fabric `AFTER_INIT` 처리기가 모든 `AbstractContainerScreen` 에 "GT Sort" 단추를 붙인다. 대체된 상자(자유 배치와 1대1)에서 호스트 자식과 중복이 아닌 덮개 대상 중 "GT Sort" 가 합쳐 하나이고, 한 번 누르면 계수기가 1 는다.
- 위키: `Replacing-Vanilla-Screens.md` 외래 위젯 절(:130-148, ko :129-147): 컨테이너 화면에서는 모드가 대체 화면에 바로 붙고, 원래 화면 쪽 중복은 버린다.

### 5.12 `vanillaSlots()`/`recipeBook()` 이 슬롯 호버 판정마다 잠금 없이 트리 전체를 질의한다 — 확인 (심각도 낮음, 새로 찾음)
- 문제
  - `isHovering`(431-434) → `recipeBook()` → `vanillaSlots()` → `doc.query("screen")` 이 트리 전체를 모은다(`UiDocument.java:1646-1661`). `doc.lock()` 없이 `getHoveredSlot` 에서 슬롯마다, 매 프레임과 마우스 이벤트마다 돈다. `extractSlots`, `slotClicked`, `containerTick`, 키·마우스 처리기도 같다.
  - `reflectGet` 은 부를 때마다 문자열 키를 만든다(348).
  - 스크립트 스레드는 잠금 안에서 DOM 을 바꾸므로(`ScriptDom.java:79-97`) `extractContents` 안의 `ConcurrentModificationException`(추정)이 `Gui` 충돌 보고서가 될 수 있다.
- 근거: `UiContainerScreen.java:195-199, 348, 365-369, 431-434`, `UiDocument.java:1646-1661`, `ScriptDom.java:79-97, 163-165`, `mcsrc/…/AbstractContainerScreen.java:282-290`, `Gui.java:181-186`.
- 고칠 방향: 잠금 안의 `doPlaceSlots` 에서 `doc.root().attr("vanilla-slots")` 로 `oneToOne` 을 캐시한다(5.0 스냅숏). `RecipeBookComponent` 와 `Field` 객체는 그림자 화면마다 한 번, 또는 static final 로 캐시한다. `isHovering` 은 할당도 DOM 탐색도 하지 않는다.
- 테스트: 스크립트가 5초 동안 매 틱 노드 200개를 더하고 지우는 1대1 인벤토리에서 마우스를 슬롯 위로 움직인다. 튕기지 않고 화면이 열려 있다.
- 위키: 없음.

### 5.13 슬롯 옮기기가 final 필드 리플렉션 쓰기에 기대고, 앞으로의 JDK 가 막는다(JEP 500) — 추정 (심각도 낮음, 새로 찾음)
- 문제: `Slot.x/y` 는 public final, `imageWidth/imageHeight` 는 protected final 이다(javap). `Field.setInt` 로 쓴다(`UiContainerScreen.java:142-156, 209-210, 250-256`). JDK 26+ 는 경고하고, 다음 릴리스에서 막을 예정이다. 막히면 `reflectFailed` 가 서고 자유 배치가 WARN 로그 한 줄만 남긴 채 조용히 바닐라 자리에 남는다. MC 26.3 은 Java 25 를 쓴다.
- 근거: `UiContainerScreen.java:142-156, 209-210, 250-261`, `mcsrc/…/Slot.java:14-15`.
- 고칠 방향
  - Fabric: `fabric.mod.json` 에 선언한 access widener 에 `mutable field net/minecraft/world/inventory/Slot x I`, `… Slot y I`, `mutable field net/minecraft/client/gui/screens/inventory/AbstractContainerScreen imageWidth I`, `… imageHeight I`.
    - 머리줄 `accessWidener v2 <namespace>` 의 이름공간은 26.x 비난독화 실행 환경에서 Loom 이 기대하는 것과 맞아야 한다. 틀리면 불러올 때 실패한다. 기존 AW 나 Loom 의 26.3 기대값에서 베끼고, `fabric.mod.json` 의 `accessWidener` 를 확인하고, Loom 빌드를 한 번 돌려 본다.
  - NeoForge: `accesstransformer.cfg` 에 `public-f net.minecraft.world.inventory.Slot x`, `… y`, `protected-f net.minecraft.client.gui.screens.inventory.AbstractContainerScreen imageWidth`, `… imageHeight`.
  - `reflect()` 는 둔다. final 이 아닌 필드의 `Field.setInt` 는 JEP 500 과 무관하고, `backend-mc26` 은 계속 바닐라로 컴파일된다. 로더별 setter(`ScreenHooks`)는 필요 없다.
  - `reflectFailed` 를 `LOG.warn` 만이 아니라 `doc.warn` 으로도 알린다(153, 260).
- 테스트: JDK 26+ 에서 `--illegal-final-field-mutation=deny` 로 GameTest 를 돌린다. 자유 배치의 9번 슬롯이 옮겨진다.
- 위키(고치기 전): `Troubleshooting.md`(ko 같은 표)에 "slots don't move" 줄. JDK 의 final 필드 제한을 가리킨다.

### 5.14 레시피 뷰어의 클래스별 처리기(배제 영역, 클릭 영역, 레시피 책 처리기)가 `UiContainerScreen` 에 맞지 않는다 — 추정 (심각도 낮음, 새로 찾음)
- 문제: 호스트는 `AbstractContainerScreen` 을 바로 상속한다(48). 레시피 책은 `leftPos` 왼쪽, 효과는 `leftPos + imageWidth + 2` 에 그려지지만 이 덧 영역을 알리는 것이 없다. 뷰어 덮개가 겹칠 수 있고, 화로 화살표 같은 클래스별 클릭 영역이 사라진다. 클래스 javadoc(38)은 JEI/REI/EMI 가 계속 된다고 한다. 뷰어 동작은 확인하지 않았다.
- 근거: `UiContainerScreen.java:38, 48, 202-214`, `mcsrc/…/AbstractRecipeBookScreen.java:35, 45`, `EffectsInInventory.java:45-46`.
- 고칠 방향
  - 지금: 위키(:256-257)와 javadoc(38)의 주장을 좁힌다.
  - 나중(선택): `public List<int[]> extraAreas()`. 레시피 책이 보이면 그 경계, `showsActiveEffects` 면 효과 영역, `container-area` 밖 문서 요소를 돌려준다. JEI `IGuiContainerHandler<UiContainerScreen>`, REI 배제 영역, EMI 배제 영역 진입점(두 로더의 선택 의존성)이 이것을 넘기거나, `shadow.original` 에 대한 뷰어 자신의 처리기로 넘긴다.
- 테스트: 두 로더에서 JEI 로 손 확인. GameTest: 레시피 책이 열린 동안 `extraAreas()` 가 비지 않고 `origin[0]` 왼쪽에 있다.
- 위키: `Replacing-Vanilla-Screens.md:256-257`(ko :254-255): "JEI, REI, EMI attach beside it" 을 좁힌다.

### 5.15 작은 그리기 문제 — 확인·추정 (심각도 낮음, 새로 찾음)
- **대체된 인벤토리가 상태 효과를 두 번 그린다(확인).**
  - 문제: 그림자 `InventoryScreen` 의 효과를 그리지만(`paintEffects` 391-402) `showsActiveEffects()`(기본 false, `Screen.java:621-623`)를 재정의하지 않는다. `Hud.extractEffects` 는 열린 화면이 true 일 때만 아이콘을 숨긴다(`Hud.java:544`).
  - 근거: `UiContainerScreen.java:391-402, 451`, `mcsrc/…/Screen.java:621-623`, `InventoryScreen.java:88-91`, `Hud.java:544`, `EffectsInInventory.java:39-46`.
  - 고칠 방향: `@Override public boolean showsActiveEffects() { return oneToOne && shadow != null && shadow.original instanceof InventoryScreen inv && inv.showsActiveEffects(); }`.
    - `Hud.extractEffects` 가 HUD 프레임마다 부르므로 `vanillaSlots()`(잠금 없는 질의, 5.12)가 아니라 캐시한 `oneToOne` 을 쓴다.
    - `InventoryScreen` 으로 한정해 `paintEffects` 가 실제로 그리는 것(392)과 맞춘다. 두 로더에서 public 이다.
  - 테스트: `runCommand("effect give @a minecraft:speed 60")` 뒤 대체된 인벤토리를 연다. `screen.showsActiveEffects()` 가 `openWithoutReplacing` 으로 연 바닐라 `InventoryScreen` 의 값과 같다(기본 테스트 창에서 true). 스크린샷에 HUD 효과 아이콘이 없다.
- **NeoForge: 레시피 책 화면(내장 인벤토리·화로)에 `ScreenEvent.Render.Foreground` 가 게시되지 않는다(확인, 모드 영향은 추정).**
  - 문제: `Screen` 은 모든 `AbstractContainerScreen` 에서 `Foreground` 게시를 건너뛰고(`Screen.java:114-116`), `AbstractContainerScreen` 은 :93, `AbstractRecipeBookScreen` 은 :66 에서 게시한다. 호스트의 `rb` 분기(455-464)는 그 그리기 순서를 다시 짜면서 게시하지 않는다. 이 이벤트로 슬롯 덮개를 그리는 NeoForge 모드가 이 화면에서 아무것도 못 그린다. Fabric 에는 이 이벤트가 없다.
  - 근거: `UiContainerScreen.java:455-464`, `ScreenHooks.java:13-28`, `BetterUiuxNeoForgeClient.java:58-66`, `mcsrc/…/Screen.java:114-116`, `AbstractContainerScreen.java:91-96`, `AbstractRecipeBookScreen.java:57-71`.
  - 고칠 방향: `ScreenHooks.Impl` 에 `default void foreground(Screen s, GuiGraphicsExtractor g, int mx, int my, float d) {}`(Fabric 은 아무것도 안 함). NeoForge 구현은 `NeoForge.EVENT_BUS.post(new ScreenEvent.Render.Foreground(s, g, mx, my, d))`(생성자는 mcsrc `AbstractContainerScreen.java:92` 가 씀). `rb.extractRenderState`(459) 바로 뒤에 `ScreenHooks.get().foreground(this, graphics, mouseX, mouseY, a)`. 다른 분기의 `super` 처럼 `this` 로 보낸다. 5.5 의 `extractCarriedItem` 재정의는 이것을 옮기지 않는다.
  - 테스트: NeoSmoke(NeoForge 실행, 아직 확인 안 됨). `getScreen() instanceof UiContainerScreen` 인 이벤트를 세는 `Foreground` 리스너. 레시피 책을 보인 내장 인벤토리에서 count > 0.
- **`item-slot` 상자가 정확히 17px 이면 아이템과 틀이 1px 어긋난다(확인).**
  - 문제: 틀은 `x + (w-18)/2`(`ContainerWidgets.java:58, 78`), 아이템은 `e.x() + (e.width()-16)/2`(`UiContainerScreen.java:173, 178`)에 둔다. 정수 나눗셈이 0 쪽으로 버려 w=17 이면 둘 다 x+0 이고 아이템이 틀의 어두운 테두리에 걸린다. "틀과 아이템이 맞는다" 는 틀렸다.
  - 근거: `ContainerWidgets.java:58, 78`, `UiContainerScreen.java:173, 178`.
  - 고칠 방향: 공유 도우미 하나. `frameX = x + Math.floorDiv(w - 18, 2)`, 아이템은 `frameX + 1`. `SlotWidget`/`GridWidget` 과 `slotPositions`(해석기가 생기면 그것을 거쳐)가 쓴다.
  - 테스트: `<item-slot slot="0" style="width:17px;height:17px"/>`: `origin(c)[0] + slot(0).x == el.x() + Math.floorDiv(17 - 18, 2) + 1`.
- **`<player-model>` 이 HUD 에서 왼쪽 위를 보고, `scale` 에 상한이 없고, 변환을 따르지 않는다(확인).**
  - 문제: `HudManager` 는 마우스 -1,-1 로 그리고(165) `PlayerModelWidget` 은 `frame.mouseX/Y` 를 그대로 넘긴다(`ContainerWidgets.java:95-96`). 각은 `atan((center - mouse)/40)`(mcsrc `InventoryScreen.java:107-116`)이라 왼쪽 위 모서리를 본다. `scale` 은 `max(1, …)` 뿐이다(94). `GuiGraphicsExtractor.entity` 는 그림 속 그림이라 pose 변환을 따르지 않는다(mcsrc 976-991). 컨테이너 화면은 실제 마우스를 넘기고 내장 상자가 바닐라와 같아 괜찮다.
  - 근거: `HudManager.java:165`, `ContainerWidgets.java:82-98`, `vanilla.uicss:105`, `mcsrc/…/InventoryScreen.java:104-116`, `GuiGraphicsExtractor.java:976-991`.
  - 고칠 방향: `PlayerModelWidget.paint` 에서 `int scale = Math.max(1, Math.min(200, attrInt(…)))`, `float mx = frame.mouseX() < 0 ? (x + x + w) / 2f : frame.mouseX()`(y 도 같게). `McGfx` pose 에 회전·크기가 있으면 그리지 않고, 이동뿐이면 상자에 더한다. `extractEntityInInventoryFollowsMouse` 는 float 마우스 인자를 받는다(javap). 8.3 과 같은 내용이다.
  - 테스트: `<player-model id="pm"/>` HUD 문서. 예외가 없고, 스크린샷 `hud-player-model` 에서 정면을 본다.
- **자유 배치 문서가 레시피 책 `ImageButton` 을 이으면 보이지 않는 책을 토글하고 서버에 "열림" 을 저장한다(추정).**
  - 문제: `recipeBook()` 과 그 그리기는 `vanilla-slots` 모드에서만 돈다(365-369). 내장 `<stack id="recipe-book" vanilla="type:ImageButton" vanilla-render="true"/>`(`inventory.uiml:11`, `furnace.uiml:19`)를 베낀 자유 배치 인벤토리·화로 문서도 그림자 화면의 단추를 잇는다. 누르면 `RecipeBookComponent.toggleVisibility` → `setVisible` 이 책 상태를 바꾸고 `ServerboundRecipeBookChangeSettingsPacket` 을 보낸다(`RecipeBookComponent.java:219-231, 575-580`). 그림자 화면의 `leftPos` 도 옮긴다(`AbstractRecipeBookScreen.java:43-48`). 그려지는 것이 없어 단추가 죽은 것처럼 보이고, 다음 바닐라 인벤토리가 책이 열린 채 열린다.
  - 근거: `UiContainerScreen.java:365-369`, `inventory.uiml:11`, `furnace.uiml:19`, `mcsrc/…/AbstractRecipeBookScreen.java:43-48`, `RecipeBookComponent.java:207-231, 575-580`.
  - 고칠 방향: `VanillaBinding` 에서, 호스트가 `vanilla-slots` 가 아닌 `UiContainerScreen` 이고 대상이 `AbstractRecipeBookScreen` 의 레시피 책 `ImageButton` 이면 요소를 숨기고 한 번 경고한다("the recipe book needs vanilla-slots"). 또는 컨테이너 절에 한계로만 적는다.
  - 테스트: 레시피 책 stack 이 있는 자유 배치 인벤토리 gt 문서. 요소가 숨겨지고 `doc.warnings()` 에 안내가 있다. 그 자리를 눌러도 설정이 바뀌지 않는다. 바닐라 인벤토리를 다시 열어도 클라이언트 `ClientRecipeBook` 의 열림 상태가 그대로다.
- 위키: `Known-Limitations`(ko 같은 줄): `player-model` 은 이동 밖의 CSS 변환을 따르지 않는다. `Replacing-Vanilla-Screens.md` 컨테이너 절(ko 같은 절): 레시피 책은 `vanilla-slots` 에서만 된다.

### 5.16 작은 검사·진단 문제 — 확인 (심각도 낮음, 새로 찾음)
- **`container-area` 가 선언된 속성이 아니라 문서의 예제가 lint 경고를 받는다.**
  - 문제: `TagSpecs.COMMON`(24-28)에도 `alwaysAllowed`(48-52)에도 없어 `UiValidator` 가 불러올 때마다 경고한다(75-83, `UiDocumentLoader.java:68`). VS Code 와 `/uiux lint` 에 보이고, 게임에서는 로그와 개발 배지에만 간다(`ErrorOverlay.java:20`). XSD 쪽 주장은 틀렸다. `uiml.xsd` 의 모든 요소가 `xs:anyAttribute processContents="skip"` 로 끝나(:208, :1026) 문서의 마크업이 통과한다.
  - 근거: `TagSpecs.java:24-28, 48-52`, `UiValidator.java:75-83`, `UiDocumentLoader.java:68`, `ErrorOverlay.java:20`, 위키 `Replacing-Vanilla-Screens.md:247`.
  - 고칠 방향: 어떤 요소든 영역이 될 수 있으므로 `TagSpecs.COMMON` 에 `AttrSpec.of("container-area", Type.BOOL)`. 8절의 `numbering` 과 같은 변경에서 `./gradlew :core:generateUimlSchema` 로 XSD 를 한 번만 다시 만든다. `vanilla-slots` 는 이미 `vanilla` 접두어로 지나간다(49).
  - 테스트: 코어 JUnit(`UiValidatorTest`). 위키 컨테이너 예제를 그대로 검사해 lint 진단이 없다.
- **효과가 없는 `item-slot`/`item-grid` 에 진단이 없다.**
  - 문제: `vanilla-slots` 분기는 위치를 읽기 전에 돌아가(217-220) 아이템이 없는 곳에 틀만 그린다. `menu.slots.size()` 이상의 번호는 표에 들어가 조용히 버려진다(172-173, 253-257). 중복은 `HashMap.put` 이라 `item-slot` 을 먼저, 격자를 나중에 처리하면 격자가 조용히 `item-slot` 의 슬롯을 가져간다(170-179). 놓지 않은 슬롯은 `OFFSCREEN` 에서도 살아 있어 Shift 클릭 빠른 이동이 거기로 아이템을 옮길 수 있다. 문서에 없다.
  - 근거: `UiContainerScreen.java:170-179, 217-220, 253-257`, `UiDocument.java:778`.
  - 고칠 방향(5.3 뒤): `doPlaceSlots` 에서 `doc.warn`(`UiDocument.java:778`)한다.
    - `item-slot`/`item-grid` 가 든 `vanilla-slots` 문서: "positions ignored with vanilla-slots". 그 모드에서 메뉴에 묶인 칸은 틀만 그린다(8.2 빠진 경우 4번). 메뉴에 없는 `numbering="inventory"` 칸은 위젯이 그린다(8.2 빠진 경우 1번).
    - `menu.slots.size()` 이상의 번호마다, 두 번 잡힌 번호마다. 첫 것을 남긴다(`put` 대신 `putIfAbsent`).
    - `container-area` 없는 옮긴 배치 문서에도 안내한다(1-6 의 기본).
    - 경고는 요소와 종류마다 한 번이다. DOM 구조가 바뀌거나 다시 불러올 때만 다시 한다. 위치 변화로는 경고하지 않는다. 스크롤·전이 중 매 프레임 되풀이되기 때문이다.
  - 테스트: `<item-slot slot="500"/>`, `<item-slot slot="0"/>` 두 개, 그리고 `item-slot` 이 든 `vanilla-slots` 문서. `container-area` 안내를 빼고 `doc.warnings()` 가 정확히 이 3개다.
- 위키: `Replacing-Vanilla-Screens.md` 컨테이너 절(ko 같은 절): 빠른 이동 주의와 `vanilla-slots` 주의.

## 6. 개발 도구

### 6.1 대체된 컨테이너 화면이 `UiApi.current()`, VS Code 브리지, `/uiux screens` 에 보이지 않는다 — 확인 (심각도 중간, 새로 찾음)
- 문제
  - `UiApi.current()`(`UiApi.java:258-260`)와 `GameBridge`(170, 183, 241, 264, 274, 283)는 `UiScreen` 만 받는다. `Java-API.md:84` 는 `current()` 가 "지금 열린 화면의 문서" 라고 한다.
  - 그래서 상자·화로 팩에 VS Code 진단이 없고, 다시 불러오기·DOM·강조·eval 이 아무것도 하지 않는다.
  - `ClientSync.onState` 는 새 `{server.*}` 키를 `current()` 에만 다시 묶어(115-117) 컨테이너 문서에는 묶이지 않는다.
  - `/uiux screens`(`ScreenReplacer.java:80-86`)는 대체된 컨테이너를 메뉴 id 가 붙은, 대체되지 않은 "current" 화면으로 보인다.
  - 호스트에는 브리지 강조가 없다(`UiScreen` 은 457 에서 그림).
- 근거: `UiApi.java:258-260`, `GameBridge.java:170-283, 392`, `ClientSync.java:106, 115-117, 240`, `ScreenReplacer.java:80-86`, `UiHostScreen.java:10-26`, `UiScreen.java:286-301, 457`.
- 고칠 방향(2.2 뒤)
  - `UiApi.current()`: `return Minecraft.getInstance().gui.screen() instanceof UiHostScreen h ? h.document() : null;`
  - `UiHostScreen` 기본 메서드: `loadError()` null, `reloadNow()` false(2026-11-21 F4b: 다시 읽었으면 true 를 돌려 브리지가 `{reloaded}` 로 답한다. 6.2 에서 호스트가 true 를 돌려준다), `evalScript(String)` false, `highlight(int) {}`, `editorOpen()` false.
  - 호스트가 `reloadNow`(6.2), `evalScript`(`scriptHost.eval`), `highlight` 를 구현한다. `highlight` 는 `UiScreen.paintHighlight`(286-301)를 베껴 `extractRenderState` 의 `nextStratum` 뒤에 그려 아이템 위에 보이게 한다.
  - `GameBridge` 검사를 `instanceof UiHostScreen` 으로 바꾼다.
  - `ScreenReplacer.command` 는 `cur instanceof UiHostScreen h && h.shadow() != null` 로 본다. 2.2 뒤 우리 화면의 `VanillaScreens.id` 는 `class:…` 라 "current" 줄에는 맞다.
  - `ClientSync.java:106, 240` 은 그대로 둔다(서버 `UiScreen` 일).
  - 뒤따르는 것
    - 계획한 8.1-14 WRITE 검사(`ctx.document() == UiApi.current()`)가 대체된 컨테이너 자신의 스크립트의 `inventory.click` 을 받게 된다. 이것이 없으면 정당한 호출이 막힌다.
    - 8.5 의 툴팁 검사는 `screen instanceof UiScreen s && s.document() == el.document()` 로 따로 본다.
- 테스트
  - 대체된 상자를 연다. `UiApi.current() == ((UiHostScreen) screen).document()`.
  - `ScreenReplacer.command()` 가 `better_uiux.screens.cmd.replaced` 줄을 보인다.
  - 테스트 훅으로 브리지 `handle("state")` 를 부르면 `screen` 이 상자 문서 id 다.
  - 상자가 열린 동안 서버 상태 키를 보내면 `{server.key}` 가 풀린다.
- 위키: `Java-API.md:84`(ko 같은 내용): 컨테이너 화면도 포함한다. `VS-Code-Extension.md`(ko 같은 내용): 컨테이너 화면을 지원한다.

### 6.2 대체된 컨테이너 화면이 핫리로드되지 않고 오류 패널이 저절로 닫히지 않는다 — 확인 (심각도 중간, code-issues 8.5-7)
- 문제
  - `private final UiDocument doc`(57). `UiFileWatcher` 가 없고 `containerTick`(318-323)이 감시하지 않는다. `ScreenReplacer` 가 옵션에 `hotReload` 를 넘기지만(190-191) 읽는 곳이 없다.
  - 오류는 붙어 남고(114), 다시 불러오기도 불러오기 오류 필드도 없다(470 의 `ErrorView.items(…, null)`).
  - 위키는 폴더 팩이 화면을 연 채 핫리로드되고(`Replacing-Vanilla-Screens.md:59`), 고친 것을 저장하면 패널이 닫힌다고(`Error-Overlay.md:13`) 한다. `GameBridge` 다시 불러오기는 `UiScreen` 만 다룬다(240-245).
- 근거: `UiContainerScreen.java:57, 114, 276-281, 318-323, 470`, `UiScreen.java:196-230, 262-265, 306-324`, `ScreenReplacer.java:169-173, 190-191`, `ShadowScreen.java:56-58`.
- 고칠 방향(1-8 A, 같은 호스트에서 문서 바꾸기)
  - `doc` 을 final 이 아니게 하고 `UiFileWatcher watcher`, `UiDiagnostic error` 를 둔다.
  - `init()`(276-281)에서 `options.hotReload() && watcher == null` 이면 `UiScreen.java:199-206` 처럼 감시자를 시작한다. 자식에서 돌아온 뒤에도 `init()` 이 다시 돌아 8.5-5 의 함정을 피한다.
  - `removed()` 가 감시자를 닫고, `containerTick` 이 `watcher.pollChanged(120)` 한다.
  - `reload()`
    1. `UiDocumentLoader.load(loc, metrics)`. `IOException`, `UiParseException`, `RuntimeException`(8.5-9)을 잡는다. 실패는 `error` 가 되어 패널을 연다.
    2. 새 문서에 `<script>` 가 있고 `!ScriptBridge.runtimeAvailable()` 이면 옛 문서를 둔다. `ScreenReplacer.java:169-173` 과 같다.
    3. 아니면 먼저 `next.layout(width, height)` 를 try 안에서 돌린다. 던지면 `error` 로 받고 옛 문서를 둔다(8.5-9 와 같은 규칙, code-fix-plan 2절). 레이아웃이 성공한 뒤에만 `MediaPlayers.release(old)`, `shadow.unbind(old)` 와 `shadow.bind(next)`(`<mod-widgets>` 와 `ScreenModule` 이 새 문서를 찾음), `scriptHost.close()`, `doc = next`, `bind()`(`attached = true`, 3.6), `UiApi.fireOpened(id, next)`, `docPressed = false`, `next` 가 `vanilla-slots` 면 `restoreSlots()`, `placeSlots()`, `errorView.reset()`. 배치 비교는 실제 값이라(5.0) 되돌릴 배치 상태가 없다.
       - 옛 순서(bind → fireOpened → layout)는 레이아웃이 실패하면 스크립트와 그림자 화면이 버려진 문서에 붙은 채 남는다. 지금 `UiScreen.reload()`(306-315)도 같아서 code-issues 8.5-9 로 함께 고친다.
  - 메뉴와 `Slot` 객체는 건드리지 않으므로 서버에 영향이 없다.
  - 6.4 2단계(제자리 편집기)가 들어간 뒤에는, F8 편집기가 열려 있으면 대신 `editor.externalChanged()`. 1단계에서는 컨테이너 화면에 편집기가 없다(1-9 B).
  - `reloadNow()` 는 6.1 이 쓴다.
- 테스트
  - `generic_9x3` 용 폴더 팩 `gt_chest`: `<screen vanilla-slots="true" use="none"><label id="v" text="v1"/></screen>`. `openMenu` 로 상자를 열고(426-427 처럼) 파일을 v2 로 바꾼 뒤 `#v == "v2"` 를 기다린다. 같은 호스트 인스턴스, 같은 메뉴, 같은 containerId 다.
  - 변형: 깨진 XML 을 쓰면 패널이 열리고, 고쳐 저장하면 닫힌다.
- 위키: 고치면 `Replacing-Vanilla-Screens.md:59`(ko :58)와 `Error-Overlay.md:13`(ko 같은 줄)이 맞게 된다. 그 전에는 `Known-Limitations.md:82` 근처(ko 같은 줄)에 "컨테이너 화면은 핫리로드되지 않는다".

### 6.3 컨테이너 화면의 개발 오류 패널: 아이템·효과 툴팁이 위에 그려지고, 호버가 남고, 파일:줄 링크가 동작하지 않는다 — 확인 (심각도 낮음, 새로 찾음)
- 문제
  - `blocked()` 인 동안에도 실제 마우스가 `doc.paint`(334), 바닐라 `extractContents`, `paintEffects`(451)로 간다. `hoveredSlot` 이 계속 바뀌고, 미룬 툴팁이 패널 뒤에 그려진다(`GuiGraphicsExtractor.java:1266-1270`, `Screen.java:117`). `UiScreen` 은 -1,-1 을 쓴다(447-450).
  - `errorView.setOnOpen` 은 `UiScreen`(104)에만 이어져 있고 `UiContainerScreen.java:64` 에서 만든 `ErrorView` 에는 없다.
- 근거: `UiContainerScreen.java:64, 332-335, 451, 454, 466-474`, `UiScreen.java:104, 447-450`, `ErrorView.java:108, 131`, `GameBridge.java:392`, `mcsrc/…/AbstractContainerScreen.java:131, 169-177`.
- 고칠 방향
  - `isHovering` 재정의(431-434)가 `blocked()`(5.0 스냅숏) 동안 false 를 돌려준다. `hoveredSlot` 이 null 이 되어 툴팁·강조가 없고, 든 아이템은 실제 마우스를 따른다.
    - `super` 에 -1 을 넘기는 안은 든 아이템을 (-9,-9) 로 옮긴다(mcsrc 131).
    - `hoveredSlot = null` 대입은 다음 프레임에 다시 계산되어 남지 않는다.
  - `blocked()` 동안 `doc.paint`·`shadow.binding.apply/paint`(332-335), `paintEffects`(451), `shadow.paintOverlay/afterExtract`(466-467)에 -1/-1 을 넘긴다. `errorView.paint`(473)에는 실제 좌표를 넘긴다.
  - 생성자에 `errorView.setOnOpen(pos -> GameBridge.reveal(loc, pos));`(`GameBridge.java:392`).
  - 선택: 개발용이 아닌 `ErrorOverlay` 띠에도 `nextStratum` 을 주어 아이템 툴팁이 덮지 않게 한다.
- 테스트: `errors.overlay=on`, 스크립트가 던지는 상자 문서. 아이템이 든 슬롯 위에 마우스를 두면 `hoveredSlot`(리플렉션)이 null 이고, 새 `errorPanelOpen()` 접근자가 true 이고, 문서의 `:hover` 가 바뀌지 않는다. 파일:줄을 누르면 `GameBridge.reveal`(테스트 훅)에 닿는다.
- 위키: 없음.

### 6.4 대체된 컨테이너 화면에서 F8 이 아무것도 하지 않고 안내도 없다 — 확인 (심각도 낮음, code-issues 5 의 F8 줄)
- 문제
  - `keyPressed`(536-546)에 `KEY_F8` 분기가 없어 `AbstractContainerScreen.keyPressed` 로 가고 무시된다.
  - `EditorBackend.create` 는 `UiScreen` 을 요구하고(64) 76, 127, 141, 301-303 에서 쓴다. 호스트 생성자는 `baseDir` 를 받고 버린다(69).
  - `Known-Limitations.md:82` 는 한계로 적었지만 `Error-Overlay.md:49` 와 `Troubleshooting.md:74` 는 패널 아래에서 F8 이 된다고 한다.
- 근거: `UiContainerScreen.java:69, 536-546`, `UiScreen.java:328-348, 506-511`, `EditorBackend.java:64, 76, 127, 141, 301-303`, `UiOpener.java:145`, `UiApi.java:209-212`.
- 고칠 방향(1-9 B)
  - 1단계(지금): `keyPressed` 맨 앞, `errorView` 와 `KeybindsModule.capture` 전(`UiScreen.java:506` 처럼).
    ```java
    if (event.key() == InputConstants.KEY_F8) {
        UiOpener.say(minecraft, options.editorEnabled()
                ? I18n.tr("better_uiux.host.editor.container", "/uiux edit " + id)
                : I18n.tr("better_uiux.host.editor.disabled", "config/better-uiux/config.toml", "[editor] enabled = true"));
        return true;
    }
    ```
    - `better_uiux.host.editor.disabled` 는 인자가 둘이다("The editor is turned off (%2$s in %1$s)", 코어 `lang/en_us.json:582`. 기존 호출 `UiScreen.java:334`, `UiOpener.java:134`).
    - 새 키 `better_uiux.host.editor.container` 를 `core/src/main/resources/assets/better_uiux/lang/en_us.json`·`ko_kr.json` 의 그 키 옆에 더한다.
    - `/uiux edit` 는 두 로더에 있다(`BetterUiuxFabricClient.java:110`, `BetterUiuxNeoForgeClient.java:124`, `UiApi.edit` 209-212).
  - 2단계(나중, 선택)
    - `EditorBackend.Host` 인터페이스(`onClose`, `exitEditor`, `switchEditor`, `screen`)를 두고 `EditorBackend.java:64, 76, 127, 141, 301-303` 에서 쓴다. `UiScreen` 과 호스트가 구현하고, 호스트는 `baseDir` 를 저장한다.
    - `editor != null` 인 동안
      - `extractBackground` 는 `super.extractBackground` 만 그린다(세계 어둡게 유지). 문서 그리기·`placeSlots` 는 없다.
      - `extractRenderState` 는 `editor.paintDocument`·`editor.paint` 를 그리고, `hoveredSlot = null` 로 두고 `super` 전에 돌아간다. 화면을 옮긴 캔버스 위에 바닐라 슬롯·아이템·툴팁·든 아이템이 그려지지 않는다.
      - 입력은 모두 편집기로 가고 `shouldCloseOnEsc` 는 false 다. `slotClicked` 도 E/Q 동작도 없다.
    - `leaveEditor`: `doc = editor.document()`, `bind()`, 배치, 슬롯 다시 놓기. `exitEditor`: `leaveEditor()` 뒤 `onClose()`(닫기 패킷). `switchEditor`: `leaveEditor()`, `player.closeContainer()`, `UiOpener.open(other, baseDir, true)`.
    - `removed()` 가 `editor.close()` 를 부른다. 자동 저장이 작업을 지킨다.
- 테스트
  - 1단계: 대체된 상자에서 `pressKey(KEY_F8)`. 채팅에 `/uiux edit` 가 있고 화면이 열려 있다. 편집기를 끈 설정에서는 꺼짐 안내의 두 자리가 채워진다.
  - 2단계: `editor.enabled=true` 에서 F8 → `editor() != null`. 다이아몬드가 든 슬롯 가운데에 `clickGui` → 커서가 빈다. F8 다시 → 같은 인스턴스, `containerMenu` 는 여전히 상자. Esc → 서버 `containerMenu == inventoryMenu`.
- 위키: `Known-Limitations.md:82` 와 `Troubleshooting.md:87-88`: 안내를 적는다. `Troubleshooting.md:74` 와 `Error-Overlay.md:49`: 컨테이너 화면에서는 패널 아래 F8 이 편집기를 열지 않는다. `In-Game-Editor.md:5`. 모두 ko 같이 고친다.

## 7. 보안: 메뉴·컨테이너 대체가 함께 고칠 것

code-issues 8.1-1 의 고칠 방향을 구체화한 것이다. 메뉴 대체와 컨테이너 대체는 `VanillaBinding.path()`, `ScreenReplacer.build`(187-191), 스크립트 신뢰 경로를 함께 쓴다. 화면 대체를 계속 내보내려면 다음 릴리스 전에 먼저 고친다.

옛 계획 6절을 옮겨 고쳤다. 옛 6절은 컨테이너 대체가 없어진다는 전제라 허용 목록에 메뉴 화면 소유만 담았고, 옛 1-2 는 `vanilla-scale` 을 지우자고 했다. 그대로 넣으면 내장 상자·화로·인벤토리가 깨진다. 그래서 7-1 에 컨테이너 소유를 더하고, 7-8 에서 `vanilla-scale` 을 남긴다.

7-1. **`VanillaBinding.path()` 를 허용 목록으로**(544-585, `field()`/`method()` 276-300).
- 26.3 jar 에서 확인한 경로: `Screen.minecraft → Minecraft.user → User.accessToken`. `AdvancementTab.minecraft` 등으로도 닿는다. `minecraft.stop` 은 실제로 `Minecraft.stop()` 을 실행한다.
- **막는 곳은 `path()` 한 곳이어야 한다.** `screen.vanillaValue` 만 막으면 부족하다. 스크립트가 `<label vanilla-field="minecraft.user.accessToken">` 을 만들면 다음 프레임에 `applyFields` 가 값을 속성에 쓰고, 스크립트가 `getAttribute` 로 읽는다. `ScriptDom.checkAttr` 는 `vanilla-*` 를 검사하지 않는다.
- 방식: 미리 찾아 둔 `Field`/`Method` 핸들 표(소유 클래스, 조각)만 따라간다. 정적 필드는 `AdvancementsScreen.tabPage`(NeoForge 에만 있음) 하나만 받는다. 메서드는 표의 순수 getter 만 부른다. 숫자 조각과 `size` 는 `Collection`/`Map` 에서 리플렉션 없이 처리한다.
- 표. 내장 팩이 쓰는 전부이고 두 로더 jar 에 모두 있다(`tabPage`·`getPage` 는 NeoForge 만).

  | 소유 | 허용 |
  |---|---|
  | `AdvancementsScreen` | `leftPos`, `topPos`, `tabs`, `selectedTab`, `tabPage` |
  | `AdvancementTab` | `type`, `index`, `icon`, `title`, `getPage` |
  | `WorldSelectionList$WorldListEntry` | `icon`, `worldNameText`, `idAndLastPlayedText`, `infoText`, `summary` |
  | `LevelSummary` | `isLocked`, `isCompatible`, `requiresManualConversion`, `shouldBackup`, `isDowngrade` |
  | `ServerSelectionList$OnlineServerEntry` | `icon`, `serverData`, `statusIcon` |
  | `ServerData` | `name`, `motd`, `status` |
  | `ChatScreen` | `commandSuggestions`(`vanilla-paint` 소유자로만) |
  | `AbstractContainerScreen` | `title`(`Screen` 필드), `playerInventoryTitle`, `titleLabelX`, `titleLabelY`, `inventoryLabelX`, `inventoryLabelY`, `menu`(아래 메뉴 소유로 가는 한 걸음으로만) |
  | `ContainerScreen` | `containerRows` |
  | `AbstractFurnaceScreen` | `texture`, `litProgressSprite`, `burnProgressSprite` |
  | `AbstractFurnaceMenu` | `isLit`, `getLitProgress`, `getBurnProgress`(순수 getter) |

- 컨테이너 네 행은 내장 문서가 읽는 것이다(`chest.uiml:7-10`, `furnace.uiml:7-17`, `inventory.uiml:9`). 소유와 이름은 두 jar 에서 javap 로 확인한다. 이 행이 없으면 상자·화로 배경이 CSS 기본값으로 떨어지고 화로 화살표가 꽉 찬 너비로 보인다.
- 일부러 뺄 것: `minecraft`, `font`, `lastScreen`, `children`, 역참조(`screen`/`list`), `iconFile`(Path), `ServerData.ip`, `ChatScreen.input`·`initial`·`historyBuffer`, 그 밖의 정적 필드 전부. `Slot`, `Container`, `Inventory`, `Player` 로 가는 경로도 받지 않는다.
- `VanillaBinding.applyScreen`(587-591)은 `leftPos/topPos/imageWidth/imageHeight` 를 공개 `path()` 가 아니라 캐시한 `Field` 로 읽게 바꾼다. `UiContainerScreen.reflect`(142-156)와 같은 방식이다. 지금 `imageWidth/imageHeight` 는 `path()` 로 읽고(589-591) `origin()` 은 이미 캐시한 `Field` 를 쓴다. 이렇게 하면 표에 `AbstractContainerScreen` 기하 행이 필요 없다.
- 확장 방식. 모드 컨테이너 팩이 있으므로 메뉴 대체만 있을 때보다 급하다.
  - **(a) 닫힌 표 — 결정(2026-11-20).** 검토하기 쉽다. 모드 화면 필드가 필요하면 표를 늘리거나 `UiApi.allowVanillaPath(Class, member)` 같은 API 를 둔다.
  - (b) 형식 규칙(쓰지 않음). 유연하지만 getter 부수 효과와 민감한 문자열을 거르지 못한다.
- 고정 이름을 쓰는 내부 도우미(`tooltipText`, `sliderValue`, `iconOf`, `entryLabel`, `entryFlags`, `widgetFields`, `paintChat`)는 팩이 조종할 수 없으므로 그대로 둔다. 공개 `path()` 와 분리해 계속 `field()`/`method()` 를 쓰게 한다.

7-2. **`vanilla-paint` 도 표로 막는다**(`paintPart` 723-757). 지금은 같은 이름에 첫 인자가 `GuiGraphicsExtractor` 인 아무 메서드를 부른다.
- 허용: `AdvancementsScreen.extractInside`(`advancements.uiml:8`), `extractTooltips`(:16), `ChatScreen.commandSuggestions → CommandSuggestions.extractRenderState`(`chat.uiml:8`), 특수값 `chat`(`chat.uiml:6`).
- 표에 없는 것은 한 번 경고하고 무시한다.
- 컨테이너 문서의 `use="vanilla"`(5.6)는 행이 필요 없다. 팩이 조종할 수 없는 고정 이름으로 `shadow.original.extractBackground` 를 부른다.
- 컨테이너 문서에서 `vanilla-paint-layer="below"` 를 지원하려면 바닐라 `AbstractContainerScreen` 하위 클래스의 `extractBackground` 만 표에 더한다(5.6 의 테스트가 쓴다). 더하지 않으면 `use="vanilla"` 를 안내한다.

7-3. **값을 속성에 쓸 때 형식을 제한한다**(`applyFields` 632-637).
- 잎 형식(String, Number, Boolean, Enum, Component, Identifier, FaviconTexture, AbstractWidget, ItemStack)만 쓰고, 나머지 객체에는 고정 표시만 쓴다. `toString` 이 새는 통로가 되지 않게 하려는 것이다. Boolean 은 `vanilla.uicss:67-74` 가 쓰므로 남긴다.
- 컨테이너 값도 모두 덮는다: `Component` 제목, `Identifier` 텍스처·스프라이트, `Boolean` `isLit`, `Number` 진행, `ItemStack`. 바꿀 것이 없다.

7-4. **대체 팩이 `[scripting] enabled` 와 상관없이 스크립트를 켜는 규칙**(`ScreenReplacer.java:187-191`). C 로 정했다(아래).
- 지금은 대체 팩 스크립트가 LOCAL 출처로 WRITE 모듈 전부(code-issues 8.1-2 `worlds.delete` 포함)를 쓴다. 191행만 지우면 스크립트가 목록 줄을 만드는 화면이 빈 채로 열린다: `option-list`(옵션 하위 8개), `select-world`, `multiplayer`, `advancements`(탭), `title`(스플래시·버전).
- **A**: 모드 jar 팩(`Kind.MOD`)은 신뢰하고, `uiuxpacks/`·편집기 연결 폴더 팩은 `[scripting] enabled` 가 필요하다. 꺼져 있으면 `<script>` 가 든 화면만 바닐라로 둔다(로그 한 번, `/uiux screens` 에 "kept (scripts disabled)").
  - 단점: 위키가 안내하는 모드팩 방식(`uiux/vanilla` 를 `uiuxpacks/myvanilla` 로 복사해 고치기)이 조용히 깨진다. 복사본은 `Kind.FOLDER` 이고 그 화면 다섯 개에 `<script>` 가 있다. 모드팩이 `enabled = true` 를 넣으면 다른 로컬 UI 스크립트도 모두 켜진다.
- **B**: 팩별 허락. `[screens] scriptPacks = "packs:x"`(모드팩이 미리 채움)나 매니페스트 `"scripts": true` 에 처음 한 번 묻기를 더한다. 범위는 정확하지만 묻는 UI 가 필요하고, 타이틀 화면 전에 묻기가 어색하다.
- **C — 결정(2026-11-20)**: `[screens] packs` 에 **이름으로 적은 팩**과 모드 jar 팩은 그 자체로 허락으로 보고, `*` 로 들어온 팩은 `[scripting] enabled` 가 필요하다. `*` 에는 `uiuxpacks/` 에 떨어진 아무 zip 이 들어가기 때문이다. 지금 동작과 모드팩 방식이 유지되고, 7-1 이 토큰 읽기를 막으므로 남는 위험은 "이름으로 켠 로컬 팩이 로컬 스크립트 권한을 가진다" 뿐이다. 문서에 분명히 적는다.
- 구현: `UiPacks.Replacement` 에 `explicit`(이름으로 적었는가)과 `pack.kind()` 를 실어 `ScreenReplacer` 가 판단한다. 서버 팩 건너뛰기(`UiPacks.java:332`)는 그대로.
- 컨테이너 대체도 같은 `ScreenReplacer.build` 줄을 거치므로 `UiContainerScreen` 스크립트에 그대로 적용된다. `Replacement.explicit` 와 `pack.kind` 는 두 화면 종류에 한 번만 구현한다.
  - 컨테이너 대체는 새 클릭 표면을 만들지 않는다. 서버가 연 메뉴 위의 바닐라 입력이다. 컨테이너 스크립트의 `uiux:inventory` WRITE 호출은 규칙 C 를 따른다.
  - code-issues 8.1-14 의 WRITE 검사(`ctx.document() == UiApi.current()`)는 `UiApi.current()` 가 `UiHostScreen` 을 알아본 뒤(6.1)에야 컨테이너 스크립트에서 맞게 돈다. 그 전에 넣으면 정당한 `inventory.click` 이 막힌다.
- 고칠 문서: `UiConfig.java:61`(새 설치의 기본 `config.toml` 에 "대체 화면은 `[scripting] enabled` 와 상관없이 스크립트가 켜진다" 가 들어감), 위키 `Replacing-Vanilla-Screens:23`, `Scripting:46-48`, `Configuration:110`, `Troubleshooting:97`, `FAQ:61`(+ko).

7-5. **작은 것.**
- `ScriptBridge.prewarm`(44)은 `scripting.enabled` 일 때만 엔진을 데운다. `[screens] enabled = true`, `[scripting] enabled = false` 이면 내장 `title.uijs` 가 찬 엔진으로 시작해 1~2초 동안 스플래시·버전이 비고 옵션 줄이 늦게 나온다. 신뢰하는 대체 팩이 켜져 있을 때도 데운다.
- 신뢰한 내장 팩에도 `[scripting] modules` 필터를 적용할지 정한다. `title.uijs` 는 `uiux:game`(WRITE)·`uiux:text`, 목록 스크립트는 `uiux:screen` 을 쓴다. 사용자가 modules 를 좁히면 화면이 비어 열린다. 내장 팩에는 이 모듈들을 늘 허용하거나, `require` 가 실패하면 대체를 포기한다.
- (추정) 컴포넌트의 `<script>` 가 다른 팩에서 올 수 있다. 매니페스트 `dependencies` 로 `<import>` 한 팩이 로컬에 없으면 서버가 같은 id 로 배포한 SERVER 팩일 수 있고(`UiPacks.java:183-185`), 그 스크립트가 끌어올려져(`UiExpander.java:234-242`) LOCAL 로 돈다. 신뢰 검사가 `<script>` 노드의 출처 팩 종류를 보게 한다. 일반 로컬 팩 화면에도 해당한다.

7-6. **`poster`(code-issues 8.1-3)는 대체와 상관없이 고친다.** `ScriptDom.checkAttr`(426-437)와 `check()`(783-797)가 `TagSpecs` 의 `Type.SRC` 속성(`src`, `poster`, `link href`, `import src`) 전부를 검사하게 한다. code-issues 2.1 을 같이 고쳐 스크립트가 미디어 주소를 쓸 수 있게 넓히더라도 원격 http(s)는 계속 막는다. LOCAL 스크립트에는 `servers.add`+`ping`, `chat.send` 도 나가는 통로라 순서는 7-1 → 7-4 → 7-6 이다.

7-7. **새 GameTest(부정 검사).** 메뉴 대체 화면과, 대체된 상자·화로에서 돌린다. 같은 `path()` 코드가 돈다.
- `vanillaValue('minecraft.user.accessToken')` 이 null 이다.
- 스크립트가 만든 `label[vanilla-field=minecraft.user.accessToken]` 이 비어 있다.
- `vanillaValue('minecraft.stop')` 이 아무것도 부르지 않는다.
- 정적 필드 경로가 null 이다.
- 허용한 컨테이너 필드는 계속 풀린다. `containers()`·`containerMatchesVanilla`(`ScreenReplaceClientGameTest.java:389-485`)가 통과하고, GT 상자의 `.chest-top` 높이가 `rows*18+17` 이고, 화로 화살표 너비가 `getBurnProgress` 를 따른다.
- 기존 `chatInput`(503, `input.getValue`)은 표에 넣지 않으므로 테스트가 직접 리플렉션으로 읽게 바꾼다.

7-8. **`vanilla-scale` 은 남긴다**(`VanillaBinding.java:609-619`). 옛 1-2 의 "지운다" 를 뒤집는다. `chest.uiml:7-8`, `furnace.uiml:9,13` 이 쓴다.
- 선형만 되어 상자·화로 식은 나타내지만 양조기는 나타내지 못한다. 그런 화면은 `use="vanilla"`(5.6)를 쓴다.
- 위키 `Replacing-Vanilla-Screens.md:278-280`(ko :276-278) 문장은 그대로 둔다. 옛 1-2 가 말한 "Inside a bound element" 표로 옮기는 것은 선택이다.

## 8. `<item-slot>`·`<item-grid>`·`<player-model>`

2026-11-20 사용자 질문: "컨테이너 관련 태그를 화면 대체가 아닌 UI 를 만들 때 쓸 수 있게 살릴 수 있나?" **살릴 수 있다.** 같은 날 컨테이너 대체도 남기기로 했으므로, 세 태그는 두 곳에서 쓴다. 하나는 지금처럼 컨테이너 대체 화면(`UiContainerScreen`)이고, 다른 하나는 팩 화면·서버 화면·메뉴 대체 화면·HUD 다. 세부(8.14)는 같은 날 추천안으로 정했다.

이 절은 다음 단계를 거쳐 만들었다.
1. 컨테이너 대체를 없앤다는 전제로 "플레이어 `Inventory` 표시 태그" 설계를 만들었다. 네 갈래(바닐라 동작, 모드 구조, 보안, 문서 영향)를 조사하고 반박 검사를 거쳤다.
2. 컨테이너 대체를 남기기로 한 뒤, 두 문맥의 뜻이 부딪히는 곳을 따로 조사해 안 네 개를 비교했다. 반박 검사가 3안(메뉴 번호 기본 + `numbering="inventory"`)을 골랐고 빠진 규칙 일곱 개를 더했다(8.2).

줄 번호는 2026-11-20 기준이다. `mcsrc/…` 는 디컴파일한 26.3 소스(Mojang 이름, 저장소 밖)를 가리킨다. 이 소스에는 NeoForge 패치가 들어 있어서, Fabric 에서 쓸 시그니처는 Loom jar(`minecraft-merged-1b0498e74c-26.3.jar`)를 javap 로 따로 확인했다.

### 8.1 요약

- **지금 동작.**
  - 컨테이너 대체 화면: `<item-slot slot=N>` 은 화면 메뉴의 N번 칸 자리다. `UiContainerScreen.slotPositions`(`mc26/…/screen/UiContainerScreen.java:168-181`)가 그 자리로 `Slot.x/y` 를 옮기고, 아이템·강조·툴팁·손에 든 아이템·클릭은 바닐라가 처리한다. 위젯은 빈 18x18 틀만 그린다(`mc26/…/widget/ContainerWidgets.java:28-35, 48-80`).
  - 그 밖: 같은 위젯이 돌아서 빈 틀만 보인다. 메뉴도 인벤토리도 읽지 않는다.
  - 내장 컨테이너 문서(`inventory.uiml`·`chest.uiml`·`furnace.uiml`)는 모두 `vanilla-slots="true"`(1대1)라 `<item-slot>`·`<item-grid>` 를 쓰지 않는다. `<player-model>` 은 `inventory.uiml:8` 만 쓴다.
- **번호(3안, 결정).**
  - 기본은 **메뉴 번호**다. 컨테이너 대체 화면에서는 그 화면의 메뉴, 그 밖에서는 늘 `player.inventoryMenu` 다(`player.containerMenu` 가 아니다).
  - `numbering="inventory"` 를 붙이면 플레이어 `Inventory` 번호(0-40)를 받는다. 같은 메뉴에서 `AbstractContainerMenu.findSlot(player.getInventory(), i)` 로 진짜 칸을 찾는다. 그래서 "플레이어 인벤토리" 컴포넌트 하나를 상자·화로·인벤토리 대체와 팩 화면·HUD 에서 같이 쓸 수 있다.
  - 지금 컨테이너 팩과 내장 팩은 하나도 바뀌지 않는다.
- **누가 그리나.**
  - 컨테이너 대체 화면에서 그 메뉴에 묶인 칸: 지금처럼 위젯은 틀만, 나머지는 바닐라.
  - 그 밖(그리고 컨테이너 화면에서 메뉴에 없는 `numbering="inventory"` 칸): 위젯이 실제 스택과 툴팁을 그린다(1단계).
- **단계.**
  - **0단계**(컨테이너 대체 수정과 함께): 컨테이너 쪽 태그 버그를 고친다. 값 자르기(5.7), 바인딩(5.8), 다시 놓기(5.3), `container-area` 명세와 진단(5.16).
  - **1단계**(같은 릴리스): 공용 해석기와 `numbering` 속성, 컨테이너 대체 밖의 표시(실제 `ItemStack`, 바닐라 툴팁, 빈 갑옷·방패 칸 아이콘). 패킷을 보내지 않는다.
  - **1b**(작은 버그 수정, 지금도 있는 문제): 팩 화면을 스스로 닫을 때 커서와 2x2 제작 칸에 남은 아이템을 돌려놓는다(code-issues 8.5-13, 3.1 의 `ScreenClose` 와 함께).
  - **2단계**(선택, 낮은 우선): 팩 화면에서 `interactive="true"` 칸만 클릭을 받는다. 좌·우클릭은 PICKUP, Shift+클릭은 QUICK_MOVE 다. 바닐라 입력을 다 갖춘 인벤토리 꾸미기는 이제 컨테이너 대체로 할 수 있으므로 꼭 필요하지 않다. **(F10e-6 에서 함, 2026-12-01.)**
  - **3단계**는 대부분 필요 없다. 숫자키, 더블클릭, 드래그, 제작 칸은 컨테이너 대체에서 바닐라가 처리한다. 크리에이티브 인벤토리는 대체하지 않으므로(1-2 A) 바닐라 화면이 그대로 처리한다. 남는 것은 고정 스택 `item=` 과 `player-model look` 정도다.
- **바닐라 컨테이너 화면의 입력 처리를 옮겨 오지 않는다.** 컨테이너 대체가 이미 바닐라에 맡기고 있으므로 팩 화면에서 다시 짤 이유가 더 줄었다. 드래그 분배, Q 버리기, 바깥 클릭 버리기, 가운데 클릭 복제는 팩 화면에서 하지 않는다.
- **쓰는 것은 바닐라 jar 의 공개 API 뿐이다(javap 로 확인).**
  - `GuiGraphicsExtractor.item(ItemStack,int,int,int)`, `itemDecorations(Font,ItemStack,int,int)`, `setTooltipForNextFrame(Font,ItemStack,int,int)`, `blitSprite`, `nextStratum`
  - `AbstractContainerMenu.findSlot(Container,int)`(Fabric 에서 `OptionalInt` 를 돌려준다), `Slot.getItem()`·`isActive()`·`getNoItemIcon()`
  - `MultiPlayerGameMode.handleContainerInput`, `ServerboundContainerClosePacket(int)`, `LocalPlayer.closeContainer()`
  - NeoForge 에만 있는 것은 쓰지 않는다: `renderSlotContents`, `IClientItemExtensions.getFont`, `renderEntityInInventoryFollowsAngle`, ItemStack 을 받는 8인자 툴팁 오버로드, `KeyMapping.isActiveAndMatches`, 공개 `getHoveredSlot()`(Fabric 에서는 protected 필드 `hoveredSlot` 를 쓴다).

### 8.2 태그 명세

**메뉴 번호(기본).** 화면의 메뉴 번호이고, 컨테이너 대체 밖에서는 `InventoryMenu`(containerId 0) 번호다. `uiux:inventory.slot(N)`·`click(N)` 과 같은 번호다(`mc26/…/script/module/InventoryModule.java:131-136, 206`).

| 메뉴 | 번호 |
|---|---|
| `InventoryMenu`(`mcsrc/…/InventoryMenu.java:15-29, 59-63`) | 0 제작 결과, 1-4 2x2 제작 칸, 5-8 갑옷(머리→발), 9-35 주 인벤토리, 36-44 핫바, 45 왼손 |
| `ChestMenu`, R 줄(`ChestMenu.java:56-58`) | 0..9R-1 상자, 9R..9R+26 주 인벤토리, 9R+27..9R+35 핫바 |
| 화로류(`AbstractFurnaceMenu.java:22-30`) | 0 재료, 1 연료, 2 결과, 3-29 주 인벤토리, 30-38 핫바. 갑옷·왼손 칸은 없다 |

**`numbering="inventory"`.** 플레이어 `Inventory` 번호다. `uiux:hud.hotbar()`(`HudModule.java:195-204`), 명령의 `container.N` 과 같은 번호다.

| 번호 | 내용 | 비고 |
|---|---|---|
| 0-8 | 핫바(왼쪽부터) | 선택 칸은 `{player.slot - 1}`(`player.slot` 은 1-9, `DataSources.java:32`) |
| 9-35 | 주 인벤토리(위 줄부터) | |
| 36, 37, 38, 39 | 발, 다리, 가슴, 머리 | `Inventory.EQUIPMENT_SLOT_MAPPING`(`mcsrc/…/Inventory.java:32-55`). 바닐라처럼 머리부터 놓으려면 39·38·37·36 순서로 쓴다 |
| 40 | 왼손 | `Inventory.SLOT_OFFHAND` |

- 41(몸 갑옷)·42(안장)는 받지 않는다. `InventoryMenu` 에 그 칸이 없어서 `findSlot` 이 비고, 클릭 대상도 빈 칸 아이콘도 없다.
- 2x2 제작 칸과 결과는 이 번호로 가리킬 수 없다. 메뉴 번호 0-4 로는 표시할 수 있고, 2단계 클릭은 0-4 를 거절한다.

**두 번호가 부딪히는 곳.** 같은 숫자가 다른 칸이다. 그래서 문맥에 따라 뜻을 바꾸는 안(1안)은 버렸다.
- 0-8: `Inventory` 핫바 / `InventoryMenu` 결과·제작·갑옷 / 상자 칸 / 화로 재료·연료·결과.
- 36-40: `Inventory` 갑옷·왼손 / `InventoryMenu` 핫바 0-4.
- `<item-grid from="9" count="27">` 이 "주 인벤토리" 인 것은 인벤토리 화면뿐이다. 3줄 상자에서는 상자 칸 9-26 을 포함하고, 화로에서는 6칸 밀린다.

**빠진 경우의 규칙.**
1. `numbering="inventory"` 칸이 메뉴에 없을 때(상자·화로 대체에서 갑옷·왼손):
   - 컨테이너 대체 화면에서는 `player.inventoryMenu` 의 그 칸을 위젯이 표시만 한다.
   - 그 밖에서는 메뉴가 늘 `inventoryMenu` 라 0-40 은 모두 찾는다. 41·42 는 틀만 그리고 한 번 경고한다.
2. 플레이어 칸이 `player.getInventory()` 가 아닌 모드 메뉴(NeoForge `SlotItemHandler` 위의 `InvWrapper` 등)에서는 `findSlot` 이 맞는 칸을 못 찾는다. 그러면 진짜 플레이어 칸이 놓이지 않아(화면 밖) 인벤토리를 쓸 수 없다.
   - `numbering="inventory"` 칸이 있는데 `findSlot` 이 하나도 맞지 않으면 경고한다.
   - 모드 컨테이너에는 메뉴 번호가 안전하다고 위키에 적는다.
3. `slot` 이 없거나 숫자가 아니면 어디서나 틀만 그리고 경고한다. 지금은 `UiContainerScreen` 이 -1 로 보고 놓지 않고(`UiContainerScreen.java:172`), TagSpecs 기본값은 0 이다.
4. 1대1 모드(`vanilla-slots="true"`)에서는 슬롯을 옮기지 않으므로 메뉴에 묶인 칸은 틀만 그리고 경고한다(5.16).
5. 컨테이너 대체 문서에만 `menu.*` 바인딩을 둔다: `{menu.size}`, `{menu.containerSlots}`(플레이어 인벤토리가 아닌 칸 수), `{menu.rows}`(`ChestMenu.getRowCount`). `UiDocument.bind`(:793)로 건다. 팩 화면에서는 값이 없어 `count` 가 0 이 된다. 이것으로 `chest.uiml` 하나가 1-6줄을 모두 덮는다.
6. 컨테이너 문맥은 `mc.gui.screen() instanceof UiContainerScreen c && c.document() == el.document()` 로 판단한다. `UiApi.current()` 는 지금 컨테이너 화면에서 null 이다(6.1 에서 고침). 이 판단이면 컨테이너 대체가 열린 동안 그려지는 HUD 문서는 `inventoryMenu` 를 읽는다.
7. `numbering` 은 `container-area` 와 같은 커밋에서 TagSpecs 에 넣고, XSD 는 한 번만 다시 만든다.

**값.**
- 규칙은 5.7 과 같고, 해석기 하나에 두어 위젯과 `UiContainerScreen.slotPositions` 가 함께 쓴다.
  - `slot` 이 대상 메뉴 범위(0..size-1, `numbering="inventory"` 면 0..40) 밖이면 틀만 그리고 경고한다.
  - `count` 는 대상 메뉴 크기로 자른다. 컨테이너 화면은 그 메뉴, 그 밖은 `inventoryMenu` 의 46, `numbering="inventory"` 면 41, 플레이어가 없으면 256 이다. `columns` 는 1..64 로 자른다.
  - `from` 은 자르지 않는다. 범위 밖 칸은 비워 두고 칸 위치는 지킨다(`<item-grid from="-2" count="5">` 는 앞 두 칸이 빈다). 음수 `from` 을 0 으로 자르면 칸 위치가 모두 밀린다.
  - 고유 크기는 `long` 으로 계산해 `int` 로 포화한다.
- 지금은 `count` 번 돌고 크기를 int 곱으로 내서(`ContainerWidgets.java:67-79`, `UiContainerScreen.java:177-178`), 서버 화면이나 오타 하나(`count="2000000000"`)로 렌더 스레드가 멈춘다. `Inventory.getItem(-1)` 은 예외를 던진다(`mcsrc/…/Inventory.java:433-440`).
- 범위 밖 값은 잘라서 쓰고 요소마다 한 번 `doc.warn` 한다.
- 바인딩을 받는다. 값에 `{` 가 있으면 `UiDocument.resolveText()`(1108-1115)로 푼다. `slot`·`from` 은 그릴 때와 놓을 때마다, 크기를 정하는 `count`·`columns` 는 레이아웃 때 푼다. 식에는 빈칸을 넣는다(`{player.slot - 1}`, `{player.slot-1}` 은 경로로 읽힌다, `UiDocument.java:1254`).
- 크기는 지금과 같다. `item-slot` 은 18x18, `item-grid` 는 `min(columns,count)*18` × `ceil(count/columns)*18` 이다.

| 태그 | 속성(1단계) | 2단계에서 더할 것 |
|---|---|---|
| `item-slot` | `slot`, `numbering`(`menu`·`inventory`, 기본 `menu`), `frame`(기본 true) | `interactive`(BOOL) |
| `item-grid` | `from`, `count`, `columns`(기본 9), `numbering`, `frame` | `interactive`(BOOL) |
| `player-model` | `scale`(기본 30, 1..200 으로 자름) | — |
| (컨테이너 화면의 아무 요소) | `container-area`(BOOL, 새로 TagSpecs 에 넣음) | — |

### 8.3 그리기

**공용 해석기.** `ContainerWidgets.target(UiElement, int k)` 가 칸 k 를 {메뉴, 메뉴 번호 또는 -1, 바닐라가 그리는가} 로 바꾼다. `UiContainerScreen.slotPositions` 도 자기 `attrInt`(158-165) 대신 이것을 써서, 놓는 쪽과 그리는 쪽이 다른 칸을 가리킬 수 없게 한다.

**컨테이너 대체 화면에서 그 메뉴에 묶인 칸.**
- 틀만 그린다. 스택까지 그리면 같은 픽셀에 두 번 그려진다. 쿨다운·내구도 막대와 마법 부여 빛이 겹치고, 드래그 분배 중 바닐라가 그리는 노란 예상 개수나 건너뛰기(`mcsrc/…/AbstractContainerScreen.java:208`)를 덮는다.
- `setTooltipForNextFrame` 을 부르지 않는다. 먼저 건 툴팁이 이기고(`GuiGraphicsExtractor.java:1173`), 문서는 `extractBackground` 에서 바닐라 `extractTooltip`(`AbstractContainerScreen.java:169-176`)보다 먼저 그려진다. 부르면 바닐라 툴팁과 그 규칙(손에 든 아이템), 다른 모드의 툴팁 훅을 가로챈다.

**그 밖(1단계).** 칸마다 다음 순서로 그린다.
1. `frame` 이 false 가 아니면 지금의 틀을 그린다(`ContainerWidgets.java:28-35`).
2. `gfx.unwrapped() instanceof McGfx mc` 이고 `Minecraft.getInstance().player != null` 이면 아이템을 그린다. 지금 `PlayerModelWidget` 과 같은 조건이다(:91-97).
   - 스택은 그릴 때마다 `player.inventoryMenu.getSlot(n).getItem()` 로 읽는다. `LocalPlayer` 는 리스폰·차원 이동 때 새 객체가 되므로 붙잡아 두지 않는다.
   - 칸이 비었으면 그 칸이 `isActive()` 이고 `getNoItemIcon()` 이 null 이 아닐 때 `blitSprite(GUI_TEXTURED, icon, x, y, 16, 16)` 로 그린다. 바닐라 조건과 같다(`AbstractContainerScreen.java:229-235`). 갑옷·방패 아이콘을 바닐라에서 받으므로 스프라이트 이름을 코드에 적지 않는다.
   - 칸에 아이템이 있으면 `mc.graphics().item(stack, x, y, n)` 와 `itemDecorations(font, stack, x, y)` 를 부른다. 개수, 내구도 막대, 쿨다운이 그려지고 NeoForge 의 `ItemDecoratorHandler` 도 그 안에서 돈다(`GuiGraphicsExtractor.java:872-907`).
   - `McGfx.drawItem` 은 쓰지 않는다. id 로 새 스택을 만들어 컴포넌트를 잃고, 개수가 1이면 장식을 그리지 않는다(`McGfx.java:331-347`).
3. 플레이어가 없으면(타이틀, 월드 선택, 서버 선택) 틀만 그린다.
4. F8 편집기는 `UiScreen` 에서 실제 `McGfx` 로 문서를 그리므로(`core/…/edit/EditorController.java:2502-2506`) 편집기에서도 아이템이 보인다. 컨테이너 화면에 편집기를 붙이면(6.4 2단계) 바닐라 아이템은 편집기 화면 이동을 따르지 않으므로, 편집 중에는 바닐라 슬롯·아이템을 숨긴다(1-9 B).
5. 한계.
   - 위젯 그리기에는 `opacity` 가 넘어가지 않는다(`UiPainter.java:286-287, 357-359`). `filter` 도 아이템과 모델에는 걸리지 않는다(`FilterGfx.java:28`).
   - CSS 변환과 잘라내기는 따른다. `item()` 이 pose 와 scissor 를 잡는다(`GuiGraphicsExtractor.java:846-862`). 컨테이너 대체 화면에서 바닐라가 그리는 칸은 5.4 를 고친 뒤 이동과 잘라내기를 따르고, 크기·회전은 어림한다(경고). 숨었거나 잘렸거나 가려진 칸은 화면 밖으로 보낸다(1-7 A).
   - 바닐라 핫바의 줍기 "통통" 애니메이션(`getPopTime`, `Hud.java:1273-1289`)은 없다.

`<player-model>` 은 지금 구현을 쓰고 다음만 바꾼다.
- `scale` 을 1..200 으로 자른다.
- `frame.mouseX() < 0` 이면(HUD, 편집기, 오류 패널 아래) 상자 가운데 `(x0+x1)/2f` 를 마우스 위치로 넘긴다. 두 각이 0 이 되어 정면을 본다(`mcsrc/…/InventoryScreen.java:107-116`). 지금 HUD 에서는 -1,-1 을 받아(`HudManager.java:165`) 왼쪽 위를 본다.
- **변환을 따르지 않는다.** 그림 속 그림(PiP)이라 `GuiGraphicsExtractor.entity` 가 pose 를 잡지 않고 scissor 만 잡는다(`GuiGraphicsExtractor.java:976-991`). 조상의 CSS 변환도, F8 편집기의 화면 이동(`EditorController.java:2504`)도 따르지 않는다. 지금도 있는 문제다. 고칠 방향: 지금 변환이 이동·크기뿐이면 상자 모서리를 그 변환으로 옮겨 넘기고, 회전이 있으면 그리지 않는다.

### 8.4 문맥별 동작

| 문맥 | 표시 | 툴팁 | 클릭 | `player-model` |
|---|---|---|---|---|
| 컨테이너 대체 화면(`UiContainerScreen`), 메뉴에 묶인 칸 | 바닐라 | 바닐라 | 바닐라(드래그·Q·숫자키 포함) | 마우스를 본다 |
| 컨테이너 대체 화면, 메뉴에 없는 `numbering="inventory"` 칸 | 위젯(`inventoryMenu`) | 위젯 | 아니요 | — |
| 팩 화면(`UiOpener.open/openChild`, 키 설정, `screen.open`, `/uiux open`) | 위젯 | 예 | 2단계: `interactive` 이고 8.6 조건을 만족하면 | 마우스 |
| 서버가 연 화면(`ClientSync`) | 위젯 | 예 | 2단계: 예 | 마우스 |
| 메뉴 대체 화면 | 위젯. 타이틀·월드·서버 선택은 플레이어가 없어 빈 틀 | 예 | 2단계: 규칙 C 신뢰 비트가 켜진 대체만. 싱글플레이 일시정지 화면 대체는 아니요(8.7) | 마우스. 플레이어가 없으면 그리지 않는다 |
| 열린 바닐라 컨테이너 위의 자식 화면(`containerMenu` = 상자) | 위젯. `containerMenu` 가 아니라 `inventoryMenu` 를 읽는다 | 예 | 아니요 | 마우스 |
| HUD | 위젯 | 아니요 | 아니요. HUD 는 입력을 받지 않는다(`HudManager.java:165`) | 정면 |
| F8 편집기(`UiScreen`) | 위젯(화면 이동 위치에) | 아니요 | 아니요 | 정면, 화면 이동은 따르지 않음 |
| 관전자, 죽은 상태 | 예 | 예 | 아니요 | — |
| 크리에이티브 | 예 | 예 | 2단계에서는 아니요(8.8) | — |
| 싱글플레이 일시정지(`mc.isPaused()`) | 예 | 예 | 2단계에서는 아니요(8.7) | — |

### 8.5 툴팁(컨테이너 대체 밖)

`g.setTooltipForNextFrame(font, stack, mouseX, mouseY)` 를 쓴다. 바닐라 jar 에 있는 오버로드로 `getTooltipFromItem`, 툴팁 그림, `TOOLTIP_STYLE` 을 모두 만든다. `replaceExisting` 이 false 라 한 프레임에서 먼저 걸린 툴팁이 이긴다(`GuiGraphicsExtractor.java:1024-1030, 1063-1074, 1173`).

다음 조건을 모두 만족할 때만 부른다.
- **칸이 바닐라가 그리는 칸이 아니다**(8.3).
- **실제 마우스가 칸 위에 있다.** `frame.mouseX() >= 0` 이고 `frame.hovered()` 가 참이다. 편집기는 선택한 요소에 호버를 강제하므로(`EditorController.java:2503` `forcePseudo`, `UiDocument.java:138-141`) 마우스 -1,-1 에서도 `hovered()` 가 참일 수 있다.
  - 격자는 마우스를 요소 좌표로 옮겨(`UiDocument.localPoint`, 8.10) 칸을 고른다.
  - 툴팁 위치에는 화면의 원래 마우스 좌표를 넘긴다. 툴팁은 화면 그리기가 끝난 뒤 그때의 pose 로 그려진다(`GuiGraphicsExtractor.java:1252-1271`).
- **스택이 비어 있지 않다.** 2단계에서는 커서도 비어 있어야 한다. 예외는 스택의 툴팁 그림이 `showTooltipWithItemInHand` 일 때다(`AbstractContainerScreen.java:169-182`).
- **요소가 맨 위 화면의 문서에 있다.** `mc.gui.screen() instanceof UiScreen s && s.document() == el.document()` 로 본다. 이 조건으로 HUD 문서가 빠진다. (처음 안은 `UiApi.current()` 였지만, 6.1 에서 그것이 `UiContainerScreen` 도 돌려주게 고치므로 화면 종류를 직접 본다.)
  - HUD 와 화면은 프레임마다 같은 `GuiGraphicsExtractor` 를 쓰고 HUD 가 먼저 그려진다(`Gui.java:155-180`). 툴팁은 `Screen` 만 그린다(`Screen.java:108-118`). 그래서 HUD 가 툴팁을 걸면 화면의 툴팁을 빼앗거나 버려진다.
- **팝업(드롭다운)이나 모달 바깥이 그 점을 막지 않는다.** 새 `UiDocument.pointerBlocked` 로 본다. 코어 툴팁도 팝업이 열려 있으면 그리지 않는다(`UiDocument.java:1466-1474`).
- **요소와 조상에 `tooltip` 속성이 없다.** 있으면 작성자가 쓴 글이 이기고, `tooltip=""` 는 바닐라 툴팁을 끈다. 컨테이너 대체 화면에서 같은 규칙은 `UiContainerScreen.extractTooltip` 을 덮어써서 지킨다(5.10).

오류 패널이 입력을 막는 동안에는 문서가 마우스 -1,-1 로 그려져 툴팁이 뜨지 않는다(`UiScreen.java:447-450`).

### 8.6 입력

**컨테이너 대체 화면.** 슬롯 위의 누름과 휠은 문서보다 먼저 바닐라로 간다(`UiContainerScreen.java:497, 532`). 그래서 칸 위의 `pointerdown`/`preventDefault` 는 오지 않고, `interactive` 는 무시한다. 위키에 적는다.

**1단계(그 밖): 위젯은 입력을 받지 않는다.**
- `mousePressed` 와 `keyPressed` 를 구현하지 않는다. 누름은 지금처럼 조상 위젯으로 간다.
- 스크립트는 다른 요소처럼 `pointerdown`/`click`/`contextmenu` 이벤트를 받는다(`UiDocument.java:688-707`).
- 격자에서 누른 칸 번호는 `from + floor(offsetY/18)*columns + floor(offsetX/18)` 이다. `offsetX/Y` 는 변환을 거꾸로 적용하지 않은 값이라(`UiDocument.java:692-693`) CSS 변환이 걸린 격자에서는 틀린다. 위키에 적는다.

**2단계(선택): `interactive="true"`.** 위젯의 `mousePressed(el, x, y, button)` 가 다음 순서로 처리한다.
1. **칸 번호를 구한다.** 위젯이 마지막 `paint()` 의 `x,y,w,h` 를 기억해 둔다(그리기와 입력 모두 렌더 스레드). 받은 좌표는 이미 변환이 거꾸로 적용된 값이다(`UiDocument.java:1840-1841`). `item-slot` 틀은 `(w-18)/2` 만큼 가운데로 옮겨 그리므로 그만큼 뺀다. 칸 사이 틈이거나 범위 밖이면 false.
2. **지금 클릭을 받을 수 있는지 본다.** `interactiveNow(el)` 이 거짓이면 false(표시만). 모두 참이어야 한다.
   - `interactive` 속성이 참이고 요소가 `disabled` 가 아니다.
   - `mc.gui.screen() instanceof UiScreen s`(컨테이너 대체 화면 아님), `s.document() == el.document()`, `s.allowsInventoryClicks()`(편집기가 닫혀 있고 `options.inventoryClicks()` 가 참).
   - `player`, `gameMode`, `getConnection()` 이 모두 있다.
   - `player.containerMenu == player.inventoryMenu`.
   - 관전자가 아니고, 살아 있고, `!player.hasInfiniteMaterials()`, `!mc.isPaused()`.
3. **버튼을 바꾼다.** 코어 버튼은 0=좌, 2=우다(`UiScreen.java:618`). 컨테이너 버튼 0/1 로 바꾼다. 가운데 버튼이면 false.
4. **입력 종류를 정한다.** Shift 면 `QUICK_MOVE`(버튼 0), 아니면 `PICKUP`. Shift 는 누른 순간의 값을 쓴다. 칸 동작은 `pointerdown` 기본 동작이라 스크립트가 최대 5000ms 붙잡을 수 있고, 그 사이 키 이벤트가 수식키를 바꾼다(`UiDocument.java:1913, 1931`).
5. **메뉴 번호.** 메뉴 번호 칸은 그 번호를 그대로 쓰고, `numbering="inventory"` 칸만 `findSlot` 으로 바꾼다. 0-4(제작 결과·칸)는 거절한다.
6. **보낸다.** `mc.gameMode.handleContainerInput(InventoryMenu.CONTAINER_ID, n, btn, input, player)` 후 true.
   - 클라이언트는 `menu.clicked` 로 결과를 예측하고 패킷을 보낸다(`MultiPlayerGameMode.java:495-533`).
   - 서버는 id, 관전·죽음, `stillValid`(InventoryMenu 는 늘 참), 칸 범위만 보고 적용한 뒤 바뀐 것을 그 자리에서 보낸다(`ServerGamePacketListenerImpl.java:2042-2078`). stateId 가 어긋나도 거절하지 않고 전체를 다시 보낸다.
- 보내지 않는 것: THROW, slot -999(바깥 버리기), QUICK_CRAFT, CLONE, SWAP, PICKUP_ALL.
  - 2026-12-01 갱신: QUICK_CRAFT(끌어서 나누기)와 PICKUP_ALL(더블 클릭 모으기)은 F10e-6 에서 넣었다(158d462). THROW(Q), SWAP(숫자키·왼손 키), slot -999(바깥 버리기)는
    code-fix-plan F10e-7 로 한다(바깥의 뜻은 D34). CLONE 은 크리에이티브 전용이라 넣지 않는다.
- **스크립트는 칸을 누를 수 없다.** `el.click()` 은 `UiDocument.activate` → `widget.keyPressed(SPACE)` 로만 위젯에 닿는다(`UiDocument.java:2314-2325`). 칸 위젯은 `keyPressed` 와 `focusable` 을 구현하지 않는다. JS `dispatchEvent` 는 JS 리스너만 부른다(`script-graal/…/dom/10-events.js:221-227`).
- **스크립트는 클릭을 막을 수 있다.** `pointerdown` 에서 `preventDefault()` 하면 아이템이 옮겨지지 않는다.

### 8.7 손에 든 아이템과 닫기

**바닐라에서 확인한 것**
- 커서 아이템과 2x2 제작 칸은 서버의 `InventoryMenu` 필드에 있다. 서버는 닫기 패킷을 받을 때만 돌려놓는다(`handleContainerClose` → `doCloseContainer` → `InventoryMenu.removed` → `AbstractContainerMenu.removed`, `mcsrc/…/AbstractContainerMenu.java:608-633`, `InventoryMenu.java:88-95`).
- 닫기 패킷 없이 화면만 닫히면 아이템은 양쪽 커서에 남는다. 플레이어 저장에는 `Inventory` 만 들어가므로(`Player.java:669`), 접속을 끊거나 리스폰하면 바닥에 떨어진다(`Player.java:1310-1316` → `AbstractContainerMenu.java:618-627`).
- 돌려놓을 때 `placeItemBackInInventory` 는 채운 칸마다 `ClientboundSetPlayerInventoryPacket` 을 바로 보낸다(`Inventory.java:306-327`). 커서 비우기와 제작 칸 비우기만 다음 `broadcastChanges`(`ServerPlayer.tick`, :606)를 기다린다.
- 서버의 `handleContainerClose` 는 패킷의 id 를 보지 않고 지금 열린 메뉴를 닫는다(`ServerGamePacketListenerImpl.java:2036-2039`).

**컨테이너 대체 화면은 다르다.** Esc·E 는 `AbstractContainerScreen.onClose` → `LocalPlayer.closeContainer` 로 닫기 패킷을 한 번 보낸다(`mcsrc/…/LocalPlayer.java:353-356`). 스크립트의 `screen.close()`·`game.resume()` 이 이 경로를 건너뛰는 것이 code-issues 8.5-2 이고, 3.1 의 `ScreenClose.toGame` 이 고친다(대체된 컨테이너는 Esc 와 같은 `onClose`). 1b 는 `UiScreen`(팩 화면) 쪽이다.

**1b: 팩 화면이 스스로 닫힐 때 돌려놓는다.** 새 `mc26/…/screen/ScreenClose` 에 둔다(3.1).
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
- **언제 부르나.** 화면이 스스로 게임으로 닫힐 때만이다(3.1).
  - 부모 없는 `UiScreen` 의 Esc(`UiScreen.java:631`).
  - 스크립트의 `screen.close()`·`game.resume()`·`inventory.close()`. 3.1 의 `toGame` 이 `setScreen` 전에 부른다.
  - 원래 화면의 `onClose`(629)는 그것이 게임으로 갈 때만 그 앞에서 부른다.
  - 부모로 돌아가는 Esc(630)에서는 부르지 않는다. 대체된 인벤토리 부모로 돌아가면 커서 아이템이 그대로 있어야 한다. 옛 계획 9.7 은 이 경우에도 불렀다.
- **부르지 않는 때.**
  - 서버의 닫기 패킷: 서버가 이미 `doCloseContainer` 로 돌려놓았다. 다시 보내면 위험하다. 플러그인은 흔히 같은 틱에 닫고 새 메뉴를 연다. 늦게 도착한 닫기(0)가 새 메뉴를 닫아 버린다(id 를 보지 않음).
  - `LocalPlayer.closeContainer()`: 이미 닫기 패킷을 보냈다.
  - 다른 모드의 `setScreen`, 포털, 죽음, 자식 화면 열기, 핫리로드.
- **`removed()` 에 무조건 두지 않는 이유.** `removed()` 는 서버 닫기 패킷(`ClientPacketListener.java:1536-1539` → `clientSideCloseContainer` → `setScreen(null)`)에서도 불린다. 쓰지 않는 안(8.14-9): `removed()` 에 두고 `LocalPlayer.clientSideCloseContainer` 안의 호출만 믹스인으로 건너뛴다(포털·다른 모드 경로까지 덮지만 두 로더에 믹스인이 하나씩 필요하다).
- **`containerMenu == inventoryMenu` 검사가 꼭 필요하다.** 바닐라 `InventoryScreen` 에도 같은 경쟁이 있다(Esc 의 닫기와 서버의 새 메뉴 열기가 엇갈림).

**2단계: 커서 아이템을 그린다(`UiScreen` 만).**
- `UiScreen.extractRenderState` 에서 `shadow.afterExtract`(:461) 다음, `errorView.paint`(:464) 전에 `ContainerWidgets.paintCarried(graphics, realMouseX, realMouseY, doc)` 를 부른다. 오류 패널이 막는 동안은 그리지 않는다.
- 이번 프레임에 이 문서에서 `interactiveNow` 를 통과한 칸이 그려졌고 `inventoryMenu.getCarried()` 가 비어 있지 않을 때만 그린다. `nextStratum()` → `item(c, mx-8, my-8)` → `itemDecorations(font, c, mx-8, my-8)`(`AbstractContainerScreen.java:117-133` 과 같다).
- 상호작용 칸의 강조: `container/slot_highlight_back`·`_front` 를 칸-3 위치에 24x24 로 그린다(`AbstractContainerScreen.java:32-33, 157-167`).

**일시정지.**
- 싱글플레이 일시정지 중에도 패킷은 처리된다(`MinecraftServer.processPacketsAndTick:1025` 의 `processQueuedPackets`). 그러나 `ServerPlayer.tick` 이 돌지 않아(`IntegratedServer.java:144-151`) 닫을 때 커서·제작 칸 비우기가 일시정지가 풀릴 때까지 오지 않는다.
- 그래서 2단계에서는 `mc.isPaused()` 면 표시만 한다. 싱글플레이에서 일시정지 화면을 대체한 메뉴 화면(옵션, 일시정지 메뉴 등)에서는 칸이 늘 표시만 한다(`Screen.isPauseScreen()` 기본값 true, `UiScreen.java:640-645`). 팩 화면은 `<screen pause="true">` 를 쓰지 않으면 멈추지 않는다.

### 8.8 크리에이티브·관전자

- **크리에이티브**(`hasInfiniteMaterials`)는 2단계에서 표시만 한다. 바닐라 크리에이티브는 클릭 패킷을 쓰지 않고 클라이언트에서 `inventoryMenu.clicked` 를 돌린 뒤 바뀐 칸마다 생성 칸 패킷을 보낸다(`CreativeModeInventoryScreen.java:246-256`, `CreativeInventoryListener.java:18-20`). 2단계에서는 열지 않는다(8.14-5). 나중에 열려면 두 방식이 섞였을 때의 동작을 먼저 GameTest 로 확인한다.
- 크리에이티브에서 컨테이너 대체가 크리에이티브 화면을 덮는 문제(code-issues 2.4)는 2.1 에서 형식 검사로 고친다.
- **관전자**는 표시만 한다. 서버가 `sendAllDataToRemote` 로 되돌린다(`ServerGamePacketListenerImpl.java:2046-2047`).

### 8.9 보안 규칙

1. **1단계는 읽어서 그리기만 한다.** 자기 인벤토리를 읽을 뿐 패킷도 새 스크립트 표면도 없다. 위젯은 속성이나 DOM 에 아무것도 쓰지 않는다. 서버는 원래 플레이어 인벤토리를 안다.
2. **칸 동작(2단계)은 실제 마우스 누름에서만 일어난다.**
   - `widget.mousePressed` 를 부르는 곳은 `pointerdown` 기본 동작뿐이다(`UiDocument.java:1835-1850`). 그 입력은 실제 입력인 `UiScreen.java:575` 에서만 온다.
   - HUD 문서는 입력을 받지 않는다. 칸 위젯은 `keyPressed` 와 `focusable` 을 구현하지 않는다.
   - 스크립트는 `item-slot`/`item-grid` 요소를 만들 수 있다(`ScriptDom.java:27` 금지 목록에 없음). 그래서 클릭 허락은 마크업이 아니라 Java 쪽 문맥(`Options.inventoryClicks`)에서 온다.
3. **팩 화면의 메뉴는 `player.inventoryMenu`(containerId 0)만 쓴다.** 그것도 `containerMenu == inventoryMenu` 일 때만이다.
4. **보내는 입력은 제한된다.** PICKUP(버튼 0/1), QUICK_MOVE(버튼 0)뿐이고, 메뉴 번호는 범위 검사를 거친 5-45 다. 버리거나 복제하는 입력은 없다.
5. **대체 화면은 신뢰 비트가 있을 때만 클릭을 받는다.**
   - `UiScreen.Options` 에 `inventoryClicks` 를 더한다. `ScreenReplacer.build`(:189-191)는 규칙 C 와 같은 값(`explicit || kind == MOD || [scripting] enabled`, 7-4)을 넣는다. 다른 생성 지점은 true 를 넣는다. 생성 지점은 7곳이다: `UiOpener.java:45, 66, 137`, `ClientSync.java:316`, `ConfigScreen.java:103`, `ScriptConsentClient.java:163`, `ScreenReplacer.java:191`. 5·6인자 생성자가 true 를 넘기면 나머지는 고치지 않아도 된다.
   - 막는 상황: `*` 로 들어온 아무 zip 이 메뉴 화면을 대체하고, 버튼 위에 숨긴 갑옷 칸을 덮어 갑옷을 벗기는 일.
6. **컨테이너 대체는 새 클릭 표면을 더하지 않는다.** 서버가 연 메뉴 위의 바닐라 입력 그대로이고, 신뢰는 `[screens]` 설정(규칙 C)에서 온다.
7. **값에 상한이 있다(8.2).** 위젯과 `UiContainerScreen.slotPositions` 가 같은 자르기를 쓴다. 서버 화면 하나로 클라이언트를 멈추거나 예외를 던지게 할 수 없다.
8. **HUD 는 툴팁도 입력도 받지 않는다.**
9. **남는 위험.** 권한 상승은 아니며 위키에 적는다.
   - 스크립트가 `pointerdown` 기본 동작을 붙잡는 동안 `slot` 을 바꾸면 클릭이 다른 칸으로 간다(붙잡는 시간 기본 250ms, 최대 5000ms, `ScriptBridge.java:228`). 결과는 자기 인벤토리 안의 재배치뿐이다.
   - 위에 그린 상자(`pointer-events:none`)로 칸을 가려 보이지 않는 칸을 누르게 만들 수 있다. 신뢰 문맥에서만 된다.
   - 안티치트가 인벤토리 클릭을 따로 볼 수 있다. 하지만 바닐라 `InventoryScreen` 도 열 때 패킷을 보내지 않아(`Minecraft.java:1993-2000`) 서버는 둘을 구별하지 못한다.
   - 다른 모드(JEI/REI/EMI, Mouse Tweaks 등)는 팩 화면의 칸을 모른다. 컨테이너 대체 화면에서는 바닐라 슬롯이라 안다.
10. **이 설계와 별개로 찾은 기존 문제(code-issues 8.1-14).** `[scripting] enabled` 면 HUD 스크립트가 LOCAL 로 `uiux:inventory.drop/click` 을 사용자 입력 없이 부를 수 있다(`InventoryModule.java:192-219`). 고칠 방향: WRITE 함수는 지금 화면의 문서이거나 최근 실제 입력이 있을 때만 받는다. 읽기 함수는 `HudModule` 처럼 READ 로 나눈다.

### 8.10 파일별 코드 변경

**0단계(컨테이너 대체 수정과 함께, 5.7·5.8·5.16).**
- `mc26/…/widget/ContainerWidgets.java`: 공용 해석기 `target(UiElement, int)`, 값 자르기·바인딩 풀이·한 번 경고 도우미 `index(...)`.
- `mc26/…/screen/UiContainerScreen.java:158-181`: `slotPositions` 가 해석기를 쓴다.
- `core/…/doc/TagSpecs.java`: `container-area`(BOOL)를 컨테이너 화면 요소 공통 속성으로, `numbering` 을 `item-slot`·`item-grid` 에(`AttrSpec.oneOf("numbering","menu","inventory")`, 120-122). `./gradlew :core:generateUimlSchema` 로 XSD 를 다시 만든다(손으로 고치지 않음). 1단계와 같은 커밋에서 한 번만 한다(12절 9단계).

**1단계(같은 릴리스).**
- `ContainerWidgets.java`: 이름은 그대로 둔다(8.14-6 결정). javadoc 을 두 문맥으로 쓴다.
  - 상수 `CELL = 18`. 도우미 `emptyIcon(Slot)`(null·`isActive` 검사), `paintCell(...)`, `tooltipAllowed(...)`.
  - `SlotWidget`/`GridWidget` 이 8.3 대로 그린다.
  - `PlayerModelWidget` 은 `scale` 을 자르고, 마우스가 없으면 정면을 본다.
  - GameTest 용: 요소마다 이번 프레임에 실제로 그린 스택을 기록하는 정적 표(`paintedStack(UiElement)`)와 툴팁 요청 수 `tooltipRequests()`.
- `mc26/…/widget/package-info.java`, `mc26/UiApi.java:15, 88` 의 주석.
- `core/…/doc/UiDocument.java`:
  - `public boolean pointerBlocked(int x, int y)`: 잠금 안에서, 팝업이 열려 있거나(`popupNode`, :104) 모달(`modalDialog()`, :1785)이 있고 점이 그 밖이면 true. 5.5 의 "팝업이 슬롯 클릭을 막는다" 도 이것을 쓴다.
  - `public int[] localPoint(UiElement el, int x, int y)`: 비공개 `local()`(:1604-1622)을 그 요소의 상자로 감싼 것.
- `UiContainerScreen.bind()`: `menu.size`·`menu.containerSlots`·`menu.rows` 바인딩(8.2-5).
- `mc26/…/script/module/InventoryModule.java:62`: javadoc 만 고친다("UiContainerScreen 이 부른다" → `BuiltinModules.tick`, `menu()` 는 `player.containerMenu`). 22행의 "`<item-slot>` 클릭은 바닐라가 처리한다" 는 컨테이너 대체에서 다시 맞으므로 둔다.
- `uiux/api_demo/assets/js/player.uijs:36-48`: 손으로 만든 `<item>` 핫바를 `demo.el('item-grid', {numbering:'inventory', from:'0', count:'9'})`, `demo.el('item-slot', {numbering:'inventory', slot:'40'})`, `demo.el('player-model', {})` 로 바꾼다. 지금 코드는 :40 주석의 전제("열린 메뉴는 플레이어 인벤토리")가 틀렸고 :45-48 의 slot 이벤트가 개수를 고치지 않는다. `lang/en_us.json:31`, `ko_kr.json:31` 의 `demo.inventory.note` 를 고친다.

**1b.** 새 `mc26/…/screen/ScreenClose.returnCursor(Minecraft)`(8.7, 3.1). 3.1 의 `toGame` 과 `UiScreen.java:631` 이 부른다.

**2단계(선택, 별도 PR, 7절의 `Replacement.explicit` 다음).**
- `TagSpecs.java:120-122`: `interactive`(BOOL). XSD 를 다시 만든다.
- `UiDocument.java`: 누른 순간의 Shift 를 위젯에 넘긴다(`UiDocument.pressShift()`).
- `ContainerWidgets.java`: `mousePressed`, `interactiveNow`, 마지막 그리기 상자 기억, 강조 스프라이트, `paintCarried`.
- `UiScreen.java`: `Options.inventoryClicks`, `allowsInventoryClicks()`, `paintCarried` 호출.
- `ScreenReplacer.java:189-191`: `inventoryClicks` 에 규칙 C 비트.

**바꾸지 않는 것**
- VS Code 확장. 태그 목록이 없고 완성은 XSD 에서 온다.
- `UiExpander.java:405`, `ComponentTest.java:55,63`. `<item-slot slot="0">` 은 계속 맞는 마크업이다.
- `Java-API`. 공개 Java API 가 바뀌지 않는다.

### 8.11 테스트

새 클래스 `fabric/src/gametest/…/InventoryWidgetsClientGameTest.java` 를 만들고 `fabric/src/gametest/resources/fabric.mod.json` 에 등록한다. 컨테이너 대체 쪽 태그 검사(사용자 배치 팩)는 9절에 있다.
- 실행 중에 `gt_inv` 팩을 만든다: `display.uiml`, `limits.uiml`, `interactive.uiml`, `paused.uiml`(`pause="true"`), `hud.uiml`.
- 서버 왕복을 확인하는 검사는 적어도 서버 한 틱과 왕복을 기다린 뒤 본다.
- 고치는 동안은 `-PgameTests=InventoryWidgets` 로 돌리고, 전체는 마지막에 한 번 돌린다.

**1단계**
1. **월드 없이(타이틀), 값 자르기.** `gt_inv/limits` 를 연다. `slot="-1"`, `slot="99"`, `<item-grid count="2000000000">`, `<player-model scale="99999">`, `numbering="inventory" slot="41"` 이 있다. 5프레임 뒤 확인: 화면이 열려 있다, RUNTIME 진단이 없다, 큰 격자가 `inventoryMenu` 크기로 잘려 상자가 162x108(46칸, 9열)이다, 문서 경고가 정확히 그 5개다.
2. **월드 준비.** `gamemode survival @a`, `clear`, `give @a minecraft:diamond 3`, `item replace entity @a armor.head with minecraft:iron_helmet`, `item replace entity @a weapon.offhand with minecraft:shield`.
3. **스택 그리기.** `display` 를 연다. 확인: 메뉴 번호 `#m36` 과 `numbering="inventory"` 의 `#i0` 이 모두 다이아몬드 3, `#i39`·`#m5` = 철 투구, `#i40`·`#m45` = 방패, 빈 가슴 칸이 `container/slot/chestplate` 아이콘을 그렸다, 문서 경고 0. 스크린샷 `inv-widgets-display`.
4. **툴팁.** 커서를 `#i0` 에 놓으면 `tooltipRequests()` 가 는다. `tooltip=""` 칸 위이거나 드롭다운이 열린 동안에는 늘지 않는다. F8 편집기에서 그 칸을 선택해도 늘지 않는다.
5. **상자 위.** 서버에서 상자 메뉴를 열고 `UiOpener.openChild("gt_inv:display", 지금 화면)` 을 부른다. `paintedStack(#i0)` 이 여전히 다이아몬드다(`containerMenu` 가 아니라 `inventoryMenu` 를 읽는다는 증거).
6. **HUD.** 핫바 `item-grid numbering="inventory"`, `player-model`, `slot="{player.slot - 1}"` 를 둔다. 화면이 없을 때 `tooltipRequests()` 가 그대로이고, `HudManager.diagnosticItems()` 가 비어 있고, 선택 칸을 바꾸면 `paintedStack` 이 따라간다.
7. **api_demo.** `ApiDemoClientGameTest` 의 player 페이지 "경고 0" 검사(:85-86)가 세 태그가 들어간 페이지에서도 통과한다.

**1b**
8. 팩 화면에서 `handleContainerInput(0, 36, 0, PICKUP, player)` 로 아이템을 집은 뒤 Esc 로 닫는다. 한 틱 이상 기다린 뒤 확인: 클라이언트와 서버(`runOnServer`)의 커서가 모두 비었다, 다이아몬드 수가 그대로다, 플레이어 근처에 `ItemEntity` 가 없다.
9. 서버가 닫기 패킷을 보내 화면이 닫힐 때(`runOnServer` 로 `player.closeContainer()`) 클라이언트가 닫기 패킷을 다시 보내지 않는다.

**2단계**
10. **기본 클릭.** `interactive.uiml` 에는 `#a slot=36 interactive`, `#b slot=9 interactive`, `#c slot=10`(상호작용 아님)이 있다. `clickGui` 로 누른다: #a → 커서에 다이아몬드, #c → 변화 없음, #b → 9번 칸에 다이아몬드·커서 빔, 4개 묶음 우클릭 → 커서에 2개.
11. **Shift.** `MOD_SHIFT` 를 붙인 `MouseButtonEvent` 를 화면에 직접 보낸다. 핫바 묶음이 주 인벤토리로 옮겨진다.
12. **든 채로 Esc.** 한 틱 뒤 클라이언트와 서버의 커서가 비고 개수가 그대로다.
13. **부정 검사.** 아무것도 옮겨지지 않아야 한다: `doc.activate(#a)`, 스크립트의 `dispatchEvent(new PointerEvent('pointerdown'))`, `pointerdown` 에서 `preventDefault()`, 아래에 상자가 열려 있음, `gamemode creative`, `gamemode spectator`, 싱글플레이에서 `paused.uiml`, `disabled` 칸, 메뉴 번호 0-4.
14. **대체 신뢰**(`ScreenReplaceClientGameTest` 에서). 멈추지 않는 화면(채팅)을 쓰거나 대체 문서에 `<screen pause="false">` 를 준다. `*` 로 들어온 팩이고 `[scripting] enabled=false` 면 클릭해도 그대로다. 같은 팩을 이름으로 적으면 옮겨진다.

**코어와 NeoForge**
- 코어 JUnit: `UiDocument.pointerBlocked`(드롭다운·모달), `localPoint`(`translate`/`scale`).
- NeoForge 는 실행해서 확인만 한다: 장식, 툴팁, 닫을 때 반환.

### 8.12 문서·위키

영어와 한국어를 같이 고친다.
- **`Built-in-Tags` 87-96(ko 86-96).**
  - "Replaced and container screens" 절은 남기고 `mod-widgets`·`container-area` 를 둔다. 89행(ko 88행)의 "These only do something on a screen that replaces a vanilla screen" 은 세 태그에는 틀리므로 그 문장을 `mod-widgets` 에만 걸리게 고친다.
  - 세 태그는 새 절 "Inventory slots" 로 옮긴다. 들어갈 것: 문맥표(8.4), 메뉴 번호 표, `numbering`, 실시간 표시, 툴팁 규칙, `frame`, 값 자르기, HUD 는 표시만, (2단계) `interactive`.
  - 앵커 링크를 고친다: `Replacing-Vanilla-Screens.md:123, 243`, ko `:122, 241`.
- **`Replacing-Vanilla-Screens`.** 컨테이너 절은 남긴다. 메뉴별 번호 표, `numbering="inventory"` 로 만드는 공용 플레이어 인벤토리 예, `menu.*` 바인딩, 모드 컨테이너에서는 메뉴 번호가 안전하다는 것, 슬롯 위 이벤트가 문서로 오지 않는다는 것을 더한다. 5.4 의 잘라내기·변환·보이기 한계와 핫리로드 문장(:59, 6.2)은 그 수정과 함께 고친다. 줄별 목록은 10.1 이다.
- **`Script-Modules:382`.** 거의 그대로다. 모듈은 `player.containerMenu` 를 읽고, 플레이어 자신의 인벤토리는 `<item-slot>`/`<item-grid>` 로 보인다고 쓰고 Built-in-Tags 로 링크한다.
- **`HUD.md:50`.** 칸은 표시만 한다고 쓴다. "Hiding the vanilla HUD" 에 핫바 예를 넣는다: `hide="minecraft:hotbar"`, `<item-grid numbering="inventory" from="0" count="9">`, `{player.slot - 1}`.
- **`Known-Limitations`.** 팩 화면에서는 자기 인벤토리만 보인다, HUD 에서는 표시만, 팩 화면 클릭은 2단계, 아이템은 `opacity`·`filter` 를 따르지 않는다, `player-model` 은 어떤 변환도 따르지 않는다, 핫바 줍기 애니메이션이 없다, 격자 이벤트의 `offsetX/Y` 는 변환을 따르지 않는다, 다른 모드는 팩 화면의 칸을 모른다.
- **`Scripting.md:192`(ko :189).** `el.click()` 은 인벤토리 칸을 누르지 않는다(2단계).
- **`In-Game-Editor.md:41`.** 팔레트는 3단계(8.13-4)라 이번 릴리스에서는 "팔레트에 모든 내장 태그가 있다" 를 고친다.
- **그대로 두는 것:** `UIML-Reference` "Slots"(248-249), `Home:12` 의 "item slots", `Java-API`.
- **게시 시기.** 1단계 코드가 들어가는 릴리스와 같이 게시한다. 먼저 게시하면 위키가 지금 동작(빈 틀)과 어긋난다(wiki-plan W5).

### 8.13 단계와 12절 순서

1. 7절 보안과 2-6절 컨테이너 수정이 먼저다. 0단계(태그 쪽 컨테이너 버그)는 5.7·5.8·5.16 과 같은 커밋이다.
2. 같은 릴리스에 1단계와 1b 를 더한다. 1b 는 3.1 의 `ScreenClose` 와 같은 커밋이다.
3. 2단계는 선택이다. 한다면 별도 PR 로, 7절의 `Replacement.explicit` 가 들어간 뒤에 한다. XSD 다시 만들기와 GameTest 10-14 가 함께 간다.
4. 3단계에서 남는 것: 고정 스택 `item="id[components]"`(`ItemParser`, 문자열마다 캐시, 레지스트리가 없으면 id 만), `player-model look`, 번들 스크롤, 핫바 줍기 애니메이션(`item(owner, stack, …)` + `getPopTime`), 이벤트에 칸 번호 싣기, 편집기 팔레트. `uiux:inventory` 읽기 함수를 READ 로 나누는 것은 이 설계와 별개로 8.1-14 와 함께 고친다(8.9-10, 8.14-8).
5. 하지 않음: 팩 화면에서 Q·THROW, 바깥 클릭 버리기, 드래그 분배. 아이템을 잃게 하거나 구현이 크고, 바닐라에 맡기는 원칙에 어긋난다. 이런 입력이 필요하면 컨테이너 대체를 쓴다.

### 8.14 정한 것

2026-11-20 에 모두 굵게 적은 안으로 정했다. 다른 안은 이유와 함께 남긴다.
1. **칸 번호 체계.** **(3안) 메뉴 번호 기본 + `numbering="inventory"`**: 지금 팩이 그대로이고, 바닐라 `findSlot` 을 써서 표를 코드에 적지 않으며, 마크업에 드러나 lint·XSD 가 본다. (1안) 문맥에 따라 뜻을 바꾼다: 같은 마크업이 다른 칸을 가리키고 lint 가 잡지 못한다. (2안) 메뉴 번호만: 가장 작지만 HUD 핫바가 36-44 가 되고 플레이어 인벤토리 컴포넌트를 상자·화로에서 같이 쓸 수 없다. (4안) `inventory-slot`·`inventory-grid` 를 따로 둔다: 3안을 태그 이름으로 쓴 것이고 문서·XSD 가 두 배가 된다.
2. **이번 릴리스 범위.** **0단계(컨테이너 쪽 태그 버그)·1단계·1b 를 컨테이너 대체 수정과 같은 릴리스에, 2단계는 선택.** 다른 안: 2단계까지 한 번에, 표시 전용으로 끝내기.
3. **2단계 클릭 범위.** **PICKUP·QUICK_MOVE 만.** 숫자키 교체 등은 컨테이너 대체에 맡긴다.
4. **대체 화면의 클릭.** **규칙 C 신뢰 비트와 같은 값.** 다른 안: 대체 화면에서는 늘 표시만.
5. **크리에이티브와 일시정지.** **2단계에서는 표시만**(8.7, 8.8).
6. **클래스 이름.** **`ContainerWidgets` 를 그대로 둔다.** 컨테이너 대체가 남아 지금 이름이 다시 맞다. 다른 안: `InventoryWidgets`(참조 2곳).
7. **api_demo.** **기존 player 페이지를 넓힌다**(테스트가 이미 그 페이지의 경고 0을 본다). 다른 안: 새 inventory 페이지.
8. **HUD 스크립트의 `uiux:inventory`(8.9-10).** **이 설계와 별개로 고친다.**
9. **1b 를 부르는 곳.** **팩 화면이 스스로 닫을 때만(믹스인 없음).** 다른 안: `removed()` 에 두고 `clientSideCloseContainer` 안의 호출만 믹스인으로 건너뛴다.

## 9. 테스트

### 9.1 바탕
- 지금 `ScreenReplaceClientGameTest.containers`(388-467)는 내장 인벤토리·상자·화로 문서만 돌리고, 셋 다 `vanilla-slots` 다. gametest 리소스 어디에도 `item-slot`·`item-grid`·`container-area` 를 쓰는 곳이 없어 8.5-3, 배치, 바깥 클릭, 덮개 규칙이 검사되지 않는다. :425 의 주석("script fits the grid")은 낡았다. `ComponentTest.java:55-63` 은 속성 읽기만 본다.
- 자유 배치 팩이 필요하다. 새 `ContainerPlacementClientGameTest`(또는 `ScreenReplaceClientGameTest` 의 메서드)가 실행 중에 `gt_cont` 팩을 쓴다. `vanilla-slots` 가 아닌 `inventory.uiml`·`chest.uiml` 이다.
  - 기본 검사: 배치(`Slot.x/y == 요소 + 1`), `container-area` 원점, 다이아몬드를 옮기는 클릭.
  - `fabric/src/gametest/resources/fabric.mod.json` 에 등록하고 :425 주석을 고친다.
  - 첫 튕김·아이템 손실 수정과 함께 시작하고, 항목마다 경우를 더한다.
- 테스트 화면 주의: 테스트 코드의 직속 `AbstractContainerScreen` 하위 화면은 `class:` id 가 아니라 메뉴 id 를 받는다(`VanillaScreens.java:104-112`). 그 시험에만 쓰는 gt 팩에 메뉴 id(예: `ChestMenu.threeRows` → `minecraft:container/generic_9x3`)로 잇거나, `getType()` 이 던지는 메뉴로 `class:` id 를 얻는다(3.3, 4.2).
- 서바이벌에서 돌린다. 크리에이티브 클릭은 `ItemPickerMenu` 로 간다. 서버 왕복은 적어도 서버 한 틱을 기다린 뒤 본다(8.7).
- 번호(1-4)의 컨테이너 쪽 검사도 `gt_cont` 에 둔다(8.11 은 컨테이너 대체 밖을 본다). 9x1·9x3·9x6 상자와 화로에서 `numbering="inventory"` 칸이 `findSlot` 으로 찾은 플레이어 칸에 놓이고, 메뉴에 없는 갑옷·왼손 칸은 위젯이 `inventoryMenu` 로 그리고, 메뉴에 묶인 칸의 `item()` 호출은 0회다. 타이틀 화면 핫바(플레이어가 없어 틀만)는 8.11 의 1번에 더한다.

### 9.2 어떤 화면을 대체하나(`ScreenReplaceClientGameTest`)
- 2.1: 직접 `intercept(new InventoryScreen(player))`, 크리에이티브 E, `class:` 크리에이티브와 리스너 수, 서바이벌로 돌아와 E.
- 2.2: 옵션 왕복 뒤 같은 인스턴스, 레시피 책, 스크립트 표시. `openChild`·`UiErrorScreen` 변형.
- 2.3: 마법 부여대·석재 절단기·제작기는 바닐라로 남고, 내장 셋과 `class:` 말은 대체된다. 2단계 뒤 제작기·마법 부여대.
- 2.4: 독서대는 바닐라로 남는다. 2.5: 따로 없다(2.2 가 `UiHostScreen` 빼기를 본다).
- 10.2: 말을 타고 E, 문서에 적은 id.

### 9.3 열기·닫기·서버 동기화
- 3.1: 스크립트 `close`, HUD `resume`, 인벤토리 커서, 2x2 칸.
- 3.2: 일시정지 뒤 `setScreen(null)`, HUD 변형, 이중 닫기 계수기.
- 3.3: 크리에이티브 전환, 신호기 단추, 마법 부여 `time`·경험치, 대장장이 리스너, `onClose` 계수기.
- 3.4, 3.5, 3.6(스크립트 계수기, `instabuild` + `resize`).

### 9.4 입력(ContainerPlacement)
- 4.1: `slotOutsideAreaNotThrown`, 패널 여백, 1대1 큰 틀.
- 4.2: 연결 입력칸 `q1e` 와 크기 바꾸기, `<textfield>`, 레시피 책 검색, `<number-input>`, 체크박스 + E, 팝오버 Esc, Fabric keydown 계수기.
- 4.3: 슬롯 클릭과 화면 왕복 뒤 포커스, `textInputEnabled`.
- 4.4: `submitPreeditEvent`. 4.5: document 리스너. 4.6: 모드 단추. 4.7: `docPressed`, Space(JUnit 과 GameTest), 내레이터 처리기.

### 9.5 배치·그리기
- 5.1 좁은 창 blur, 5.2 슬롯 되돌리기(깨진 XML 포함), 5.3 스크롤·번들·바인딩, 5.4 스크롤 잘라내기·이동·숨김·가림, 5.5 select·dialog, 5.6 `use=vanilla` 화소, 5.7 `limits.uiml` 과 음수 `from`, 5.8 바인딩·`<for>`, 5.9 숨긴 영역, 5.10 툴팁 계수기, 5.11 GT Sort, 5.12 DOM 부하, 5.13 JDK deny, 5.14 `extraAreas`, 5.15(효과, 17px, HUD 모델, 레시피 책 단추), 5.16 경고 3개.

### 9.6 개발 도구·보안
- 6.1 `current()`·브리지 `state`·`{server.key}`, 6.2 핫리로드와 깨진 XML, 6.3 오류 패널 호버·링크, 6.4 F8 안내(2단계 뒤 편집기).
- 7-7: 부정 검사를 대체된 상자·화로에서도 돌린다. `containers()`·`containerMatchesVanilla`(389-485)가 계속 통과해야 허용한 컨테이너 필드가 풀린다는 증거가 된다.

### 9.7 코어 JUnit
- `capturesPointer`·`pointerBlocked`(5.5).
- `Checkbox`·`Toggle` Space 한 번(4.7).
- `UiValidatorTest` 의 `container-area`(5.16).
- 칸 해석기: 음수 `from`, 큰 `count`·`columns`, `floorDiv` 맞춤(5.7, 5.15).
- `acceptsText`·`textEntryFocused`(4.2), `blur()`(4.3).

### 9.8 NeoForge 실행 확인과 손 확인
- NeoForge(NeoSmoke): 5.15 `Foreground`, 2.1 `Opening` 취소와 `getCurrentScreen`, 화면 층(3.1 의 631 남는 위험, 3.6 의 `resizeScreenLayers`·`pushScreenLayer`), 4.1 슬롯 검사가 패치와 겹쳐도 같은지, 5.13 access transformer.
- 손 확인: 실제 IME(4.4), 내레이터 소리(4.7), 두 로더의 JEI(5.14).

### 9.9 돌리는 법
- 고치는 동안은 `-PgameTests=ScreenReplace` 와 `-PgameTests=ContainerPlacement` 로 좁혀 돌린다.
- 전체 GameTest(약 8분)는 끝에 한 번만 돌린다. NeoForge 실행 확인도 끝에 한 번 한다.

## 10. 위키

### 10.1 페이지별
영어와 한국어를 같이 고친다. 항목마다 그 코드가 들어가는 릴리스에 그 줄을 게시한다. 고치기 전에 바로 적을 줄은 "(고치기 전)" 으로 표시했다.

| 페이지 | 고칠 곳 | 항목 |
|---|---|---|
| `Replacing-Vanilla-Screens` | :59(ko :58) 핫리로드 문장이 맞게 된다 | 6.2 |
| | :103-105(ko :102-104) id 표: `minecraft:inventory` 는 크리에이티브 밖에서만, 독서대처럼 슬롯 없는 메뉴 화면은 대체하지 않고 `container/lectern` 은 맞는 것이 없음, 말·노틸러스는 `class:…HorseInventoryScreen`·`class:…NautilusInventoryScreen`, id 이름공간은 32자까지(`PackManifest.SCREEN_ID`) | 2.1, 2.4, 10.2 |
| | :110(ko :109) 크리에이티브는 `class:` 로도 대체하지 않는다 | 2.1 |
| | :130-148(ko :129-147) 외래 위젯: 컨테이너 화면에서는 대체 화면에 바로 붙고 원래 화면 쪽 중복은 버린다 | 5.11 |
| | :227(ko :225) 2단계 전에는 컨테이너 화면에서 `vanilla-input` 이 효과가 없다 | 2.3, 10.2 |
| | :236(ko :234) "같은 대체 화면이 다시 열린다" 는 컨테이너 화면에도 맞다 | 2.2 |
| | 컨테이너 절 239-283(ko 237-281): 화면 표(그대로 됨 / `use="vanilla"` 필요 / 자기 입력으로 바닐라에 남음), 원래 화면이 계속 틱함, 스크롤 안 격자, `use="vanilla"`·`vanilla-paint-layer="below"`, 숨긴 `container-area` 무시, 빠른 이동·`vanilla-slots` 주의, 레시피 책은 `vanilla-slots` 에서만, 슬롯 위 포인터 이벤트(pointerdown/up/click 은 문서에 가지 않고 pointermove·호버는 감) | 2.3, 3.3, 5.3, 5.6, 5.9, 5.15, 5.16, 10.2 |
| | :256-257(ko :254-255) 바깥 클릭 규칙, "JEI, REI, EMI attach beside it" 을 좁힌다 | 4.1, 5.14 |
| | :258(ko :256) 키 순서, 포커스 풀림, 팝업·모달 아래 입력. 고치기 전: 문서 덮개가 아이템 아래에 그려진다 | 4.2, 4.3, 5.5 |
| | :262-276(ko :260-274) 고치기 전: 예제가 `use="none"` 을 쓰는 이유 | 5.1 |
| | :278-280(ko :276-278) `vanilla-scale` 문장은 그대로 둔다 | 7-8 |
| `Built-in-Tags` | 87-96(ko 같은 줄): 8절의 "Inventory slots" 절(문맥 표, `InventoryMenu`·상자·화로 번호 표, `numbering`), :89 문장 | 1-4, 10.3 |
| | :94-95(ko 같은 줄): `{바인딩}`, 이동·잘라내기·가림, 칸 위 장식은 `pointer-events:none`, `count`·`from` 은 메뉴 크기로 제한, 숨긴 `container-area` | 5.4, 5.7, 5.8, 5.9 |
| | 툴팁 우선순위(작성자 툴팁이 이기고 `tooltip=""` 는 바닐라를 끔) | 5.10 |
| `Script-Modules` | :142 `close`, :173 `resume`, :393 `inventory.close`(ko 같은 줄): 열린 컨테이너는 서버에서도 닫고 커서·2x2 칸은 돌아간다 | 3.1 |
| | :171 `openScreen`(ko 같은 줄): 연 화면이 게임으로 닫히면 컨테이너도 닫는다 | 3.2 |
| | :382(ko 같은 줄): 거의 그대로 | 10.3 |
| `Scripting` | 이벤트 절(ko 같은 절): document 포인터 리스너가 바닐라 바깥 클릭을 막지 않는다 | 4.5 |
| `Known-Limitations` | :46(ko 같은 줄) 크리에이티브 | 2.1 |
| | :82(ko 같은 줄) F8 안내. 고치기 전: 컨테이너 화면은 핫리로드되지 않는다 | 6.4, 6.2 |
| | 고치기 전: `vanilla-slots` 컨테이너 문서는 `use="none"` 이 필요하다 | 5.1 |
| | `player-model` 은 이동 밖의 변환을 따르지 않는다. Ctrl+B(한계로 정하면) | 5.15, 4.7 |
| `Troubleshooting` | :56(ko 같은 줄) 크리에이티브 줄 | 2.1 |
| | :74, :87-88(ko 같은 줄) F8 | 6.4 |
| | 고치기 전: "slots don't move" 줄(JDK final 필드 제한) | 5.13 |
| `Error-Overlay` | :13(ko 같은 줄) 고치면 맞게 된다. :49 F8 은 컨테이너 화면에서 편집기를 열지 않는다 | 6.2, 6.4 |
| `In-Game-Editor` | :5(ko 같은 내용) | 6.4 |
| `Java-API` | :84(ko 같은 내용) `current()` 는 컨테이너 화면도 포함한다 | 6.1 |
| `VS-Code-Extension` | 컨테이너 화면을 지원한다(ko 같은 내용) | 6.1 |
| `FAQ` | "대체한 컨테이너가 바닐라로 보인다" 질문(ko 같은 줄) | 2.3 |

### 10.2 위키에 없는 id: 말·노틸러스·독서대 — 확인 (심각도 낮음, 새로 찾음)
- 문제: `AbstractMountInventoryMenu` 는 null `MenuType` 을 넘겨(mcsrc :18) `getType()` 이 던진다(`AbstractContainerMenu.java:100-106`). `containerId` 가 잡고 null 을 돌려줘(`VanillaScreens.java:113-114`) 말·노틸러스 화면은 `class:…HorseInventoryScreen`·`class:…NautilusInventoryScreen` id 를 받는다. 위키 id 표(:103-105)는 모든 컨테이너가 `<ns>:container/<menu>` 를 쓰는 것처럼 보이고, `minecraft:container/lectern` 은 아무것도 맞지 않는다. 함께 바로잡을 것: 슬롯 위의 pointerdown/up/click 은 문서에 가지 않고 pointermove·호버는 간다. `vanilla-input` 은 컨테이너 화면에서 조용히 무시된다(:227).
- 근거: `mcsrc/…/AbstractMountInventoryMenu.java:18`, `AbstractContainerMenu.java:100-106`, `VanillaScreens.java:113-114`, `Replacing-Vanilla-Screens.md:103-105, 227, 256-258`.
- 고칠 방향: 10.1 의 id 표·컨테이너 절 줄. 고정된 마운트 id 는 선택이다.
- 테스트: 길들이고 안장을 얹은 말을 `runCommand` 로 소환해 타고 E. `ScreenReplacer.lastResult()` 접근자로 id 가 문서와 같은지 본다.

### 10.3 낡은 주석·데모 — 확인 (심각도 낮음, 새로 찾음)
- 문제
  - `player.uijs:39-44` 가 열린 메뉴의 핫바를 36-44 로 박아 두어 바닐라 상자 위에서 틀리고, 45-48 은 `item` 만 고쳐 개수가 낡는다.
  - `InventoryModule.java:62` 는 `UiContainerScreen` 이 `tickAll` 을 부른다고 하지만 부르는 곳은 `BuiltinModules.java:16` 이다.
  - `ContainerWidgets.java:10-17` 은 컨테이너 전용이라고 적었다.
  - `Built-in-Tags.md:89`(ko :89)는 태그가 대체 화면에서만 된다고 하고, :94-95 는 번호가 메뉴 번호라고 말하지 않는다.
  - `VanillaScreens.java:15-16`("mod screens are left alone")과 `UiContainerScreen.java:38`(JEI 가 된다)은 지나치게 말한다.
  - `ScreenReplaceClientGameTest.java:425` 주석이 낡았다.
  - 데모 안내는 api_demo `lang/en_us.json:31`, `ko_kr.json:31` 에 있다.
- 근거: `player.uijs:36-48`, `InventoryModule.java:21-23, 62`, `BuiltinModules.java:16`, `ContainerWidgets.java:10-17`, `Built-in-Tags.md:87-96`, `backend-mc26/src/main/resources/uiux/api_demo/lang/en_us.json:31`, `ko_kr.json:31`.
- 고칠 방향(8절 뒤)
  - `player.uijs:36-48` 을 `body.append(demo.el("item-grid", {numbering: "inventory", from: "0", count: "9"}))` 와 `item-slot` 40, `player-model` 로 바꾸고 손으로 만든 `<item>` 줄을 뺀다. 두 lang 파일의 `demo.inventory.note` 를 고친다.
  - `InventoryModule.java:62` javadoc 을 고치되 21-23 의 `<item-slot>` 문장은 둔다. 컨테이너 대체에서는 다시 맞다.
  - `ContainerWidgets.java:10-17`, `VanillaScreens.java:15-16`, `UiContainerScreen.java:38`, :425 주석을 고친다.
  - `Built-in-Tags` 87-96(ko 같이)은 8.12 대로 다시 쓴다. `Script-Modules.md:382` 는 거의 그대로다.
- 테스트: `ApiDemoClientGameTest` player 페이지의 경고 0(:85-86)이 그대로다. `give @a minecraft:diamond 3` 뒤 첫 핫바 칸에 그린 스택 수가 3 이다(`paintedStack` 훅).

## 11. code-issues.md 에 미치는 영향

옛 계획 7절 표를 대신한다. 2026-11-20 에 이대로 code-issues.md 를 고쳤다. 아래 줄 번호는 고치기 전 것이다. 새 항목은 code-issues 에 한 줄 요약과 이 계획의 절만 적었다.

| 결과 | code-issues | 바꿀 내용 |
|---|---|---|
| 고칠 방향이 바뀜 | 2.4, 8.5-1 | 2.1. 형식 검사(크리에이티브), `recipeBook()` 방어, `shadow.init` 그물. 튕김(높음)으로 올리고 8.0 맨 위에 둔다. `MenuAccess` 로 막는 방향을 지운다 |
| | 8.5-2 | 3.1(`ScreenClose.toGame`)과 3.2(`ContainerGuard`). "대체된 컨테이너 쪽은 사라진다" 를 지우고 모든 경로를 적는다. `InventoryModule.java:223-224` 방식 대신 `toGame`. `onStopHovering` 단계는 private 이라 뺀다 |
| | 8.5-3 | 5.2. 정적 `WeakHashMap` 에 처음 자리를 적고 `removed`·`vanilla-slots` 분기·catch 에서 되돌린다 |
| | 8.5-6 | 4.2·4.3. "UiScreen 처리를 옮겨 온다" 가 아니라 키 순서 전체와 포커스 풀기 |
| | 8.5-7 | 6.2. 같은 호스트에서 문서 바꾸기(1-8 A) |
| | 8.5-11 | 2.2(다시 대체), 3.4(오래된 부모), 3.2(바닐라 화면). 고칠 방향 (c) 와 "컨테이너에서는 open 을 거절" 안을 버린다. |
| | 8.5-13 | 3.1 의 `ScreenClose.returnCursor`. 부르는 곳이 옛 계획 9.7 보다 좁다(631 과 스크립트 호출 셋, 629 는 조건부). 8.7 도 맞췄다 |
| | 5(F8 줄) | 6.4. 1단계 안내, 2단계 제자리 편집기 |
| | 8.1-1 | 7-1·7-8. 컨테이너 소유 행을 더하고 `vanilla-scale` 을 남긴다 |
| | 8.1-14 | 6.1 이 들어가야 대체된 컨테이너 자신의 스크립트가 WRITE 검사를 지난다 |
| | 8.5-9 | 6.2 의 다시 불러오기도 `RuntimeException` 을 잡는다 |
| 그대로 | 8.5-5 | 6.2 는 감시자를 `init()` 에서 시작해 같은 함정을 피한다 |
| "제거로 해소" 가 잘못 붙음 | 머리말 :5, 2.4(:56), 5 의 F8 줄(:117), 8.0 6행(:161), 8.5-1(:277), 8.5-3(:280), 8.5-6(:286), 8.5-7(:288) | 〔컨테이너 대체 제거로 해소〕 를 지운다. 8.5-2(:278), 8.5-11(:296)의 "컨테이너 대체를 없애면" 문장도 고친다 |
| 링크가 깨짐 | :5, :56, :117, :156, :167, :193, :277, :280, :286, :288 | `container-replace-removal.md` → `screen-replace-plan.md`. 그 파일의 제목("컨테이너 화면 대체 제거 계획")도 바꾼다 |

새로 넣은 것(2026-11-20 에 이 번호로 code-issues 에 넣었다).

| 번호 | 이 계획 | 심각도 | 한 줄 |
|---|---|---|---|
| 8.1-15 | 5.7 | 중간 | `item-grid` `count`·`columns` 상한 없음, 서버 UI 로 렌더 스레드를 멈춤 |
| 8.1-16 | 3.6 | 낮음 | 스크립트가 화면 생성자에서 시작해 보이지 않은 대체 화면이 스크립트를 남김 |
| 8.3-13 | 5.8 | 중간 | 슬롯 속성의 `{binding}`·`<for>` 별칭 무시 |
| 8.3-14 | 5.16 | 낮음 | `container-area` lint 경고 |
| 8.5-14 | 2.2 | 높음 | 돌아오면 다시 대체(겹친 호스트) |
| 8.5-15 | 2.3 | 높음 | 자기 입력이 있는 컨테이너 화면이 대체되면 고장 |
| 8.5-16 | 2.4 | 낮음 | 슬롯 없는 `MenuAccess` 화면 대체 |
| 8.5-17 | 2.5 | 낮음 | 바닐라 메뉴용 모드 직속 화면의 메뉴 id |
| 8.5-18 | 3.3 | 중간 | 원래 화면의 tick·added·removed·onClose 를 돌리지 않음 |
| 8.5-19 | 3.5 | 낮음 | `UiOpener` 오류 분기가 부모를 빠뜨림 |
| 8.5-20 | 3.6 | 낮음 | 화면이 바뀐 뒤의 `repositionElements` |
| 8.5-21 | 4.1 | 높음 | Fabric 에서 GUI 영역 밖 슬롯의 아이템이 버려짐, 패널 여백 클릭이 아이템을 떨어뜨림 |
| 8.5-22 | 4.3 | 중간 | 문서 포커스가 풀리지 않음 |
| 8.5-23 | 4.4 | 중간 | 컨테이너 화면의 IME 조합 |
| 8.5-24 | 4.5 | 낮음 | 문서 리스너·바쁜 스크립트가 클릭을 먹음 |
| 8.5-25 | 4.6 | 낮음 | 호스트에 붙은 모드 위젯보다 UIML 이 먼저 |
| 8.5-26 | 4.7 | 낮음 | `docPressed` 가 남음 |
| 8.5-27 | 4.7 | 낮음 | Space 로 체크박스·토글이 두 번 바뀜 |
| 8.5-28 | 4.7 | 낮음 | 컨테이너 문서에 내레이터 없음 |
| 8.5-29 | 4.7 | 낮음 | UIML 입력 중 Ctrl+B 가 내레이터를 바꿈(추정) |
| 8.5-30 | 5.1 | 높음 | 좁은 창 + 레시피 책 + blur 로 튕김 |
| 8.5-31 | 5.3 | 중간 | 다시 배치 뒤 슬롯 자리가 낡음 |
| 8.5-32 | 5.4 | 중간 | 변환·잘라내기·숨김·가림이 슬롯을 숨기지 못함 |
| 8.5-33 | 5.5 | 중간 | 문서 덮개가 아이템 아래, 입력이 뚫음 |
| 8.5-34 | 5.6 | 중간 | `use="vanilla"`·`vanilla-paint-layer="below"` 무시 |
| 8.5-35 | 5.9 | 낮음 | 숨긴 `container-area` 가 원점을 (0,0) 으로 |
| 8.5-36 | 5.10 | 낮음 | 작성자 툴팁과 바닐라 툴팁이 겹침 |
| 8.5-37 | 5.11 | 낮음 | 모드 위젯이 두 번 붙음 |
| 8.5-38 | 5.12 | 낮음 | 호버 판정마다 잠금 없는 트리 질의 |
| 8.5-39 | 5.13 | 낮음 | final 필드 쓰기(JEP 500) |
| 8.5-40 | 5.14 | 낮음 | 레시피 뷰어 처리기 |
| 8.5-41 | 5.15 | 낮음 | 상태 효과를 두 번 그림 |
| 8.5-42 | 5.15 | 낮음 | NeoForge `Foreground` 게시 없음 |
| 8.5-43 | 5.15 | 낮음 | 17px 칸 1px 어긋남 |
| 8.5-44 | 5.15 | 낮음 | `player-model` HUD 방향·`scale`·변환 |
| 8.5-45 | 5.15 | 낮음 | 자유 배치의 레시피 책 단추 |
| 8.5-46 | 5.16 | 낮음 | 효과 없는 슬롯 태그에 진단 없음 |
| 8.6-16 | 6.1 | 중간 | `UiApi.current()`·브리지·`/uiux screens` 가 컨테이너 화면을 못 봄 |
| 8.6-17 | 6.3 | 낮음 | 컨테이너 화면의 개발 오류 패널 |
| 7 에 더함 | 10.3 | 낮음 | 낡은 주석·데모 |

- 10.2 는 위키 작업이라 code-issues 에 넣지 않는다.
- 8.0 표
  - 맨 위(0행)에 2.4(크리에이티브 E 튕김), 8.5-21(Fabric 아이템 손실), 8.5-30(좁은 창 튕김)을 둔다.
  - 1행(보안)에 7-1 의 컨테이너 행을 더한다.
  - 5행(서버 화면 하나로 멈춤)에 8.1-15 를 넣는다.
  - 6행에서 "(2.4·8.5-3 은 컨테이너 대체 제거로 해소)" 를 지우고 8.5-2 전체, 8.5-3, 8.5-6, 8.5-7, 8.5-14, 8.5-15 를 넣는다.

## 12. 순서

튕김과 아이템 손실을 먼저 고친다. 다음은 화면보다 오래 남는 상태(서버 메뉴, 공유 슬롯 자리)를 망가뜨리는 것이고, 그다음이 모양과 편의다. 항목마다 GameTest 를 같이 넣는다.

1. 문서(2026-11-20, 이 계획과 함께 끝냈다).
   - code-issues 의 "제거로 해소" 꼬리표, 링크, 고칠 방향, 새 번호(11절). 이 문서의 제목과 머리말.
   - 이유: 아무도 제거를 구현하지 않게 한다.
   - 정한 것(1절, 7-1 의 확장 방식, 8.14): 2026-11-20 에 모두 추천안으로 정했다. 추천이 없던 4.7 의 Ctrl+B 만 남았다(10단계).
2. 튕김·아이템 손실. 이 단계에서 ContainerPlacement 팩을 시작한다.
   - 4.1 의 `slotAt` 한 줄. Fabric 에서 아이템이 버려지고, 독립 커밋으로 바로 낼 수 있다.
   - 2.0 + 2.1. 크리에이티브 E 튕김. 3.3 보다 먼저여야 한다.
   - 5.1 + `McGfx` blur try/catch. 튕김.
   - 5.7. 서버가 일으킬 수 있는 멈춤.
   - 2.3 1단계 + 2.4. 조용히 깨진 마법 부여대·석재 절단기·베틀·상인·제작기·모루 대체를 멈춘다.
   - 4.1 의 나머지 + 5.9 의 간단한 검사 + 5.0 `guiArea()`. 패널 여백 클릭으로 아이템을 떨어뜨리는 것.
3. 돌아오기·닫기.
   - 2.2 + 4.7 의 `docPressed`.
   - 6.1(7단계에서 당김, 2026-11-20 code-fix-plan D28). code-issues 8.1-14 의 WRITE 검사가 `UiApi.current()` 를 쓰므로 보안 수정이 7단계까지 밀리지 않게 한다. `GameBridge` 쪽은 code-issues 8.5-12·8.6-12 와 같은 커밋이다.
   - 3.1, 그다음 3.2. 3.2 는 `inventoryMenu` 를 무장하지 않고 틱 시작에서 돈다.
   - 3.5, 3.4.
   - 5.2(8.5-3).
   - 3.3(신호기, 대장장이, 크리에이티브 전환, 리스너 정리). 2.1 뒤.
   - 3.6 의 `repositionElements`.
4. 자유 배치.
   - 5.0 의 실제 값 비교 + 5.3. 5.8, 5.4, 5.16 의 진단, 5.15 의 17px 의 바탕이다.
   - 5.4 가 들어가면 5.9·4.1 의 영역 검사를 공유 보임 검사로 바꾼다.
   - 5.16 의 `container-area` lint 는 9단계의 XSD 재생성 때 넣는다.
5. 입력·덮개.
   - 5.0 의 프레임 스냅숏 + 5.12. `isHovering` 에 검사를 더하는 항목들의 바탕이다.
   - 4.2·4.3 함께. 4.2 의 7단계는 5.5 전까지 `focusedElement` 검사만.
   - 4.4(한글 IME).
   - 5.5, 그다음 5.10, 5.11. 4.0 의 순서로 `mouseClicked` 를 한 번에 정리한다.
   - 4.5, 4.6, 4.7 의 Space·내레이터.
6. 그리기 위임.
   - 5.6(5.0 의 `extractBackground` 순서로 5.1 과 맞춤).
   - 5.15 의 효과(5.12 의 `oneToOne` 뒤), `Foreground`(NeoForge 실행 확인 필요), 레시피 책 단추.
7. 개발 도구.
   - (6.1 은 3단계로 옮겼다.)
   - 6.3, 6.2(1-8 A), 6.4 1단계.
8. 보안(7절)은 위 단계와 나란히 하고 다음 릴리스 전에 들어가야 한다. 내장 컨테이너 문서가 계속 돌도록 7-1 의 컨테이너 행과 7-8 을 같이 넣는다.
9. 태그(8절)는 컨테이너 수정과 같은 릴리스에 넣는다(8.14-2).
   - 8절의 0단계는 5.7·5.8·5.16 과 같은 커밋이다. 1단계를 더하고, 1b 는 3.1 의 `ScreenClose` 와 같은 커밋이다.
   - `numbering` 과 `container-area`(5.16)를 위한 TagSpecs·XSD 재생성은 한 번만 한다.
   - 5.15 의 `player-model`, 10.3 의 주석·데모와 2.5 의 javadoc, 10.1·10.2 의 위키.
10. 선택·나중.
    - 2.3 2단계 꾸미기 모드, 그다음 6.4 2단계.
    - 3.6 의 스크립트 붙이기 시점.
    - 5.13. 사용자가 JDK 26+ 로 옮기기 전에.
    - 5.14 레시피 뷰어 호환.
    - 4.7 의 Ctrl+B(고칠 방법을 정한 뒤).

내내 `-PgameTests=<이름>` 으로 좁혀 돌리고, 끝에 전체 GameTest 를 한 번 돌리고 NeoForge 실행 확인(`Foreground`, `Opening` 취소, 화면 층)을 한다.

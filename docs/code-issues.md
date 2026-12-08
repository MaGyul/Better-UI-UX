# 코드 문제 목록 (위키 작성 중 발견)

GitHub Wiki 를 쓰면서([wiki-plan.md](wiki-plan.md)) 문서를 코드와 대조하다 찾은 코드 쪽 문제를 모았다.
위키에는 **지금 동작 그대로**("효과 없음", "소문자로 쓸 것" 등) 적었으므로, 여기 항목을 고치면 해당 위키 페이지도 같이 고친다(항목마다 "위키" 줄).
위키 작성이 끝난 뒤 따로 수정한다. 화면 대체는 메뉴 화면과 컨테이너 화면(인벤토리·상자·화로 …) 모두 남기고 버그를 고친다(2026-11-20, [screen-replace-plan.md](screen-replace-plan.md)). 컨테이너 대체 쪽 항목의 고칠 방향과 순서는 그 계획을 따른다. 8절은 위키와 별개로 코드 전체를 다시 점검해 찾은 것이고, 8.0 에 고칠 순서를 적었다.

**고치는 순서와 결정은 [code-fix-plan.md](code-fix-plan.md) 에 있다(2026-11-20).** 그 계획의 2절(바로잡은 것)과 4절(D1~D29, 모두 추천안으로 정함)을 아래 항목에 반영했다. 번호 없는 줄에는 `4-jvm-keys` 같은 이름표를 붙였다.

표시: **확인** = 코드를 직접 읽어 확인함, **추정** = 코드를 읽고 추정했지만 게임에서 재현하지 않음.

## 0. 배포 (릴리스 전에 먼저)

### 0.1 배포 jar 에 `api` 모듈 클래스가 없다 — 확인 — 고침(F1, 2026-11-20: Fabric `include(project(":api"))`, NeoForge jar 에 api 출력 합침, `verifyReleaseJar` 가 `build` 에서 검사. 깨끗한 인스턴스 실행은 R1 관문에서)
- `fabric/build/libs/fabric-0.1.0-SNAPSHOT.jar`, 그 안의 `META-INF/jars/core-0.1.0-SNAPSHOT.jar`, `neoforge/build/libs/neoforge-0.1.0-SNAPSHOT.jar` 어디에도 `dev/magyul/betteruiux/api/`(`UiGfx`, `Cursor`, `DrawList` …)가 없다.
- `core/build.gradle.kts` 는 `api(project(":api"))` 로 의존하고 core 의 25개 파일이 쓰는데, Fabric 은 `include(project(":core"))` 만, NeoForge `tasks.jar` 는 core 출력만 합친다.
- 개발 실행·GameTest 는 클래스패스에 api 가 있어 드러나지 않는다. 빌드한 jar 를 개발 환경 밖에서 실행하면 `NoClassDefFoundError` 가 날 것으로 보인다(실행해 확인 필요).
- 고칠 방향: Fabric `include(project(":api"))`, NeoForge 는 api 출력도 합친다. 첫 GitHub Release 전에 배포 jar 를 깨끗한 인스턴스에서 실행해 본다.
- 위키: [Java API](../wiki/Java-API.md) "Depending on Better UI/UX"(의존할 jar 목록).

## 1. 보안

### 1.1 `<shortcut onPress>` 가 스크립트의 이벤트 속성 제한을 비켜 간다 — 확인(악용은 미시험) — 고침(F3, 2026-11-20).
- `core/.../script/ScriptDom.java:28` `EVENT_ATTRS = Set.of("onclick", "onchange", "onsubmit")`. 스크립트가 이 속성에는 `script:` 만 넣을 수 있다(433, 791행).
- `onPress`(`TagSpecs` 의 `shortcut`, `Type.ACTION`)는 목록에 없어서 스크립트가 `setAttribute('onPress', 'server:buy')` 나 `innerHTML` 로 `server:`/모드 동작을 넣을 수 있어 보인다.
- 고칠 방향: `EVENT_ATTRS` 를 하드코딩하지 말고 `TagSpecs` 에서 `Type.ACTION` 인 속성 전부(대소문자 무시)로 만든다. `onSubmit` 등 앞으로 늘어날 동작 속성도 함께 막힌다.
- 위키: [Scripting](../wiki/Scripting.md) "Limits and security".

### 1.2 서버가 `scripts = "off"` 여도 클라이언트 설정이 `allowScripts = true` 면 서버 화면 스크립트가 돈다 — 확인 — 고침(F3, 2026-11-20).
- `backend-mc26/.../script/ScriptConsentClient.java:96` `scriptsAllowed()` 는 클라이언트 설정(`ALWAYS`)·이번 접속 허용·싱글플레이만 본다. 서버의 모드(`off/ask/require`)는 보지 않는다.
- `backend-mc26/.../sync/ServerConsent.java:61` `scriptsAllowed(UUID)` 는 어디서도 부르지 않는다.
- 스크립트를 보내는 것이 그 서버 자신이라 위험은 작지만, 설정 이름("서버는 스크립트를 쓰지 않는다")과 동작이 어긋난다. 서버가 `off` 를 알리면(동의 요청 패킷이나 번들 정보) 클라이언트가 그 접속에서는 스크립트를 끄게 한다.
- 바로잡음(2026-11-20): 프로토콜을 바꾸지 않아도 된다. 서버가 `off` 면 동의 작업을 만들지 않는다(`ServerConsent.java:83-85`). 클라이언트가 "이번 접속에서 동의 요청을 받았는가" 를 기억하고, 받지 않았으면 `allowScripts = true` 여도 서버 화면 스크립트를 끈다(싱글플레이 제외). 8.2-2·8.2-7 과 한 커밋이다.
- 위키: [Server Sync](../wiki/Server-Sync.md) "Script consent" 의 "unless the player set allowScripts = true".

### 1.3 `/uiux bridge` 가 `[editor] bridge = "off"` 를 무시한다 — 확인(보고 기준) — 고침(F3, 2026-11-20).
- `UiApi.bridgeCommand` 는 브리지가 꺼져 있으면 켜고 `linkedPacks` 도 적용한다. 브리지의 폴더 연결(`link`)은 자체 검사 없이 "브리지는 개발 중에만 켜진다" 에 기대고 있다.
- 고칠 방향: `bridge = "off"` 면 명령도 거절하거나, `link` 에 개발 모드 검사를 직접 둔다.
- 정함(D15): `bridge = "off"` 면 명령을 거절한다(`link` 는 이미 게임 안 확인 창을 거친다). 기본 `bridge = auto` 는 `hotReload.enabled`(기본 true)만 켜져 있어도 켜지므로 "개발 중에만 켜진다" 는 전제가 넓다. `auto` 의 뜻은 그대로 두고 위키에 분명히 적는다.
- 위키: [VS Code Extension](../wiki/VS-Code-Extension.md) "Connecting to the game".

## 2. 동작 버그

### 2.1 스크립트에서 `<audio>`/`<video>` 의 `src` 를 바꾸면 `SecurityError` — 확인(보고 기준) — 고침(F5, 2026-11-21)
- `script-graal` 의 `30-dom.js` setter 가 `setAttribute` 를 부르고, `ScriptDom.checkAttr` 는 `src` 를 텍스처 id·스프라이트만 통과시킨다(`file:`, 팩 경로 거부). 원래 문서는 쓸 수 있는 속성이라고 했다.
- `poster` 는 반대로 아무 검사도 받지 않는다(2차 점검 8.1-3, 보안). 두 속성을 같은 규칙으로 맞춘다.
- 고칠 방향(바로잡음, D3): 미디어 요소의 `src`/`poster` 는 팩 상대 경로·`file:`·텍스처 id 만 받고 **http(s) 는 막는다**. 핀 해시 검사는 요청이 나간 뒤라 스크립트가 만든 https 주소가 자료를 밖으로 보내는 통로가 된다([계획](screen-replace-plan.md) 7-6). 서버 화면 스크립트는 팩 상대만 받는다(`file:` 도 막음). 상대 경로는 8.7-1 의 주소 변환이 먼저 들어가야 풀린다. 8.1-3 과 같은 함수로 고친다.
- 위키: [Scripting](../wiki/Scripting.md) "Video and audio"(지금은 "파일마다 요소 하나를 쓰라" 고 안내).

### 2.2 한동안 안 그려진 문서의 미디어가 추적에서 빠진다 — 추정 — 고침(F9, 2026-11-22).
- `MediaPlayers.tick()` 이 1.5초 넘게 안 그려진 문서의 Host 를 `DOCS` 에서 지우지만 `doc.mediaHost` 는 그 Host 를 계속 가리킨다. 다시 그려지면(HUD 에서 F1 끄기 등) `Host.frame()` → `scan()` 이 추적되지 않는 Host 에 플레이어를 다시 만든다.
- 결과: 처음부터 다시 재생, 나중의 `MediaPlayers.release(doc)` 가 못 찾아 소리가 안 멈춤, 스크립트 미디어 API(`playerOf()` null)가 멈춤.
- 고칠 방향: 지울 때 `doc.mediaHost = null` 로 끊거나, 다시 그릴 때 `DOCS` 에 다시 등록한다.
- 정함(D4): 고친 뒤에도 정리가 플레이어를 모두 버리므로 다시 그리면 처음부터 재생된다. 위키 "이어서 재생" 문장을 "처음부터 다시 재생" 으로 고친다.
- 위키: [Images, Video and Audio](../wiki/Images-Video-Audio.md) 의 "안 그려진 영상은 이어서 재생" 문장.

### 2.3 Fabric: 다른 모드의 HUD 레이어 숨기기가 한 번 실패하면 다시 시도하지 않는다 — 추정 — 고침(F9, 2026-11-22).
- `2.3-retry`: `FabricHudLayers.wrap` 이 `HudElementRegistry.replaceElement` 보다 먼저 `WRAPPED.add(id)` 를 한다. replace 가 던지면(아직 등록 전 등) id 가 감싼 것으로 남는다. — 고침(F9, 2026-11-22).
- `2.3-layers`: `HudLayers.SEEN` 은 감싼 레이어만 채워서, Fabric 에서 `uiux:hud` 의 `layers()` 는 바닐라와 이미 감싼 레이어만 보인다. — 고침(F9, 2026-11-22). 정함(D5): 믹스인 없이 알려진 한계로 위키에 적는다.
- 위키: [HUD](../wiki/HUD.md) "Hiding the vanilla HUD".

### 2.4 크리에이티브에서 E 를 누르면 게임이 튕기고, 크리에이티브 인벤토리가 대체된다 — 확인(2026-11-20 재점검, 높음) — 고침(F2a-a2, 2026-11-20)
- 내장 팩처럼 `minecraft:inventory` 를 대체하면, 크리에이티브에서 E 를 누른 다음 틱에 두 로더 모두 튕긴다. `ScreenReplacer.java:178` `shadow.init` 이 `InventoryScreen.init()` 의 크리에이티브 분기를 타서 `AbstractRecipeBookScreen.init` 을 건너뛰고(레시피 책이 초기화되지 않음), `build` 는 그래도 `UiContainerScreen` 을 돌려준다. 다음 틱 `containerTick` 의 레시피 책 틱이 NPE 를 던진다. 1대1 이 아닌 문서는 서바이벌 UI 를 보이고, 클라이언트 메뉴는 `ItemPickerMenu` 라 서버와 어긋난다. NeoForge 는 `Opening` 이벤트 전에 `old` 를 잡아 두어 크리에이티브 화면의 `removed()` 가 불리지 않는다(슬롯 리스너 누수).
- `containerId()` 가 `CreativeModeInventoryScreen` 에 null 을 돌려줘 id 가 `class:net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen` 이 되고, 이를 막는 곳이 없다. 문서는 크리에이티브는 대체하지 않는다고 한다. 대체하면 `ItemPickerMenu`(containerId 0) 위에 `UiContainerScreen` 이 생겨 서버가 그 번호를 `inventoryMenu` 에 적용하고, 열 때마다 `CreativeInventoryListener` 하나가 샌다.
- 고칠 방향: [계획](screen-replace-plan.md) 2.1. `ScreenReplacer.intercept` 가 `build()` 전에 **형식으로** 막는다(`CreativeModeInventoryScreen`, 그리고 `hasInfiniteMaterials` 인 동안의 `InventoryScreen`). id 로 막으면 `class:` id 로 다시 닿는다. 방어로 `recipeBook()` 이 초기화되지 않은 책을 돌려주지 않게 하고, `shadow.init` 중 화면이 바뀌면 대체를 포기한다(NeoForge 는 `Opening` 취소).
- 위키: [Replacing Vanilla Screens](../wiki/Replacing-Vanilla-Screens.md) "Screen ids".

### 2.5 나중에 등록된 데이터 소스가 이미 열린 문서에 안 붙는다 — 추정 — 고침(F3, 2026-11-20).
- `DataSources.bindTo` 가 문서를 열 때만 돈다. 모드가 늦게 등록한 소스는 열려 있는 문서(HUD 포함)가 다시 읽힐 때까지 안 보인다.
- 위키: [HUD](../wiki/HUD.md) "Data sources".

### 2.6 서버 발행·번들
- `2.6-publish-broken`: `Publisher.publish` 가 `dropBrokenPacks` 검사를 다시 하지 않아, 깨진 `manifest.json` 의 팩이 다음 재시작까지 저장·배포된다. — 고침(F9, 2026-11-22). — 확인(보고 기준)
- `2.6-zip-folder`: `server-ui/<이름>/` 과 `server-ui/<이름>.zip` 이 함께 있으면 둘 다 같은 `<이름>/…` 경로로 들어가 걷는 순서에 따라 이긴다(로컬은 폴더가 늘 이긴다). — 고침(F9, 2026-11-22). — 추정
- `2.6-collect-refs`: 낱개 화면 발행의 `collect()` 가 평범한 로컬 이름이 아닌 `<include src>`/`<link href>`(예: `packs:` 참조)를 건너뛰지 않고 "bad file name" 으로 거절한다. — 확인(보고 기준) — 고침(F10d, 2026-11-30). 평범한 로컬 이름이 아닌 참조는 건너뛴다.
- `2.6-reload`: 서버는 `server-ui/` 와 `[server]` 설정을 서버 시작 때 한 번만 읽는다(`ServerSync.loadBundle`, 다시 읽는 명령 없음). 손으로 고치면 재시작해야 한다. — 확인(보고 기준). 정함(D27): 다시 읽기 명령은 `/uiux publish` 와 같은 권한. — 고침(F10d, 2026-11-30). `/serverui reload`(발행 권한).
- 위키: [Server Sync](../wiki/Server-Sync.md).

## 3. 선언·검사는 되지만 효과가 없는 것

위키에는 "효과 없음" 으로 적었다. 구현하거나, 검사기·스키마에서 빼서 경고가 나게 한다.

정함(D18, 2026-11-20): **구현**: `screen title`, `hud use`, `readonly`, `required`, `break-spaces`, `border-style: double`, `background-repeat: space/round`, `overflow: clip`, `fit-content()`, `text-shadow`(색·오프셋, 흐림은 경고), `opacity %`. **경고만**: `display: inline/inline-block/contents`, `overflow: scroll/auto`("`<scroll>` 을 쓰라"), `word-break: keep-all`, `min-content`. **위키만**: `overflow-wrap`, `border-style: hidden`, `max-content`. `display: block` 은 지금 동작대로 둔다.

### 3.1 UIML
- `3.1-screen-title`: `<screen title>`: `TagSpecs` 에 선언만 있고 읽는 곳이 없다. — 확인 — 고침(F10c, 2026-11-30). 화면 제목(내레이터).
- `3.1-hud-use`: `<hud use>`: 선언돼 있지만 `HudManager` 는 배경을 그리지 않는다(`UiScreen` 만 그린다). — 고침(F10c, 2026-11-30). `blur` 는 빼고 그린다.
- `3.1-readonly`: `textfield readonly`: `:read-only` 선택자만 바뀌고 입력은 그대로 된다. — 고침(F8, 2026-11-22).
- `3.1-required`: `required`: textfield/textarea 에만 선언돼, 다른 입력(select, checkbox …)에서는 동작하지만 lint 가 "모르는 속성" 이라고 경고한다. — 고침(F8, 2026-11-22).
- `3.1-dialog-modal`: `<dialog modal="false">` 도 뒤를 어둡게 한다(`modal` 은 바깥 클릭을 막을지만 정한다). 정함(D16): HTML 비모달 dialog 처럼 어둡게 하지 않고, 그리기 예외(`InkBounds.dynamic`, `UiPainter` dialog 분기)도 modal 일 때만. — 고침(F10c, 2026-11-30).
- 위키: [UIML Reference](../wiki/UIML-Reference.md), [Built-in Tags](../wiki/Built-in-Tags.md).

### 3.2 UICSS (`Stylesheet.KNOWN_PROPS`·검사기는 통과)
- `3.2-display`: `display: block | inline | inline-block | contents` — 엔진은 `none/flex/inline-flex/grid/inline-grid` 만 읽는다. — 고침(F10c, 2026-11-30). inline·inline-block·contents 는 경고.
- `3.2-overflow`: `overflow: scroll | auto | clip` — `hidden` 만 자른다. — 고침(F10c, 2026-11-30). clip 은 자르고 scroll·auto 는 경고.
- `3.2-overflow-wrap`: `overflow-wrap` / `word-wrap` — 읽는 코드가 없다. 바로잡음: 엔진(`TextStyle.wrap` 240-246)이 긴 낱말을 늘 글자 단위로 잘라 이미 `break-word` 처럼 동작한다. "늘 break-word" 로 위키만 고친다. — 고침(F10c, 2026-11-30).
- `3.2-break-spaces`: `white-space: break-spaces`(pre 처럼 처리해 줄을 바꾸지 않는다). — 고침(F10c, 2026-11-30).
- `3.2-word-break`: `word-break: keep-all | break-word`(`break-all` 만 읽음). `break-word` 는 지금 동작과 같다. — 고침(F10c, 2026-11-30). keep-all 은 경고.
- `3.2-border-style`: `border-style: double`(실선). `hidden`(폭 0)은 CSS 와 같은 올바른 동작이라 결함이 아니다(바로잡음, 위키 문구만). — 고침(F10c, 2026-11-30). double 은 3px 이상에서 두 줄.
- `3.2-background-repeat`: `background-repeat: space | round` — `repeat` 처럼. — 고침(F10c, 2026-11-30).
- `3.2-grid-tracks`: grid 트랙 `min-content`, `max-content`, `fit-content()` — `auto` 처럼. — 고침(F10c, 2026-11-30). fit-content() 구현, min-content 는 경고.
- `3.2-text-shadow`: `text-shadow` — `none` 만 효과가 있고 나머지 값은 기본 그림자. — 고침(F10c, 2026-11-30). 오프셋·색, 흐림은 경고.
- `3.2-opacity-percent`: `opacity` 의 `%` 값은 검사를 통과하지만 `UiPainter.number` 가 `%` 를 못 읽어 1(불투명)로 그린다. — 고침(F7, 2026-11-22). — 확인(2차 점검). 원인은 검사기가 아니라 `UiPainter.number`(663-669)이고 8.4-5 와 같은 함수라 한 커밋으로 고친다.
- `3.2-reduced-motion`: `@media (prefers-reduced-motion)` — `MediaQuery.setReducedMotion` 을 부르는 백엔드가 없어 늘 false. 정함(D17): 마인크래프트에 해당 옵션이 없으므로 우리 설정 키 `reducedMotion`(기본 false)을 두고 `UiApi.java:84` 옆에서 연결한다. — 고침(F10c, 2026-11-30). `[screens] reducedMotion`.
- 위키: [UICSS Reference](../wiki/UICSS-Reference.md).

## 4. 설정 파일·JVM 인자

- `4-jvm-keys` (고침 F3, 2026-11-20) **JVM 덮어쓰기 키가 소문자여야 한다**: `UiConfig.java:168` `System.getProperty("betteruiux." + key.toLowerCase())`. `-Dbetteruiux.hotReload.enabled` 는 무시되고 `-Dbetteruiux.hotreload.enabled` 만 된다. 문서·Javadoc 은 `<섹션>.<키>` 라고 한다. 고칠 방향: 원래 키와 소문자 키를 모두 본다. — 확인. 더함(2026-11-20): 같은 조회가 `ConfigScreen.java:124, 126, 142, 170` 에도 복제돼 있어(잠금 표시) 같이 고친다. `toLowerCase()` 를 Locale 없이 부르므로 `Locale.ROOT` 를 쓴다.
- `4-quoted-hash` (고침 F3, 2026-11-20) **따옴표 안의 ` #` 도 주석으로 자른다**: `UiConfig.parse`. `scriptsMessage = "See #rules"` → `"See`. — 확인(보고 기준). 더함: 닫는 따옴표가 잘려 여는 따옴표가 값에 남고, 설정 화면에서 `#` 이 든 글을 저장하면 다시 읽을 때마다 값이 바뀐다.
- `4-bool` (고침 F3, 2026-11-20) **불린은 `true` 만 참**: `UiConfig.bool`. `enabled = on` 은 조용히 거짓이 된다(열거형 키는 `on` 도 받는다). — 확인(보고 기준). 정함(D12): `true/on/yes/1` 참, `false/off/no/0` 거짓, 그 밖은 기본값 + 경고.
- `4-trim` (고침 F3, 2026-11-20) **다듬지 않는 값**: `media.remote` 는 대소문자·공백을 다듬지 않아 `"Off"` 가 pinned 로 처리되고, `config.toml` 의 `screens.foreignWidgets` 도 그렇다(`"Hide"` → 경고 없이 overlay. manifest 쪽은 다듬는다). 더함: `server.policy`(`ServerSync.java:63` `"local-first".equals`)도 다듬지 않는다.
- `4-default-sections` (고침 F3, 2026-11-20) **기본 파일에 없는 섹션**: `UiConfig.DEFAULT_TEXT` 에 `[server]`, `[scripting.storage]`, 스크립트 한도(`maxCallMillis` 등)가 없다. `ConfigScreen` Javadoc 의 "기본값은 DEFAULT_TEXT 와 같다" 도 `[server]` 에는 틀리다. 정함(D13): 주석 처리한 예로 넣는다([계획](screen-replace-plan.md) 7-4 의 `UiConfig.java:61` 문장과 같은 커밋).
- `4-apply-timing` — 고침(F10b, 2026-11-30: 설정 저장·`/uiux packs reload` 에서 브리지·linkedPacks·types 를 다시 평가, GT `Editor` 의 `bridgeFollowsConfigChanges`). **적용 시점이 키마다 다르다**: 화면 설정은 화면을 열 때, `[hud] ids` 는 설정 화면 저장이나 `/uiux packs reload` 때, `[editor] bridge`·`types` 는 시작할 때 한 번, `linkedPacks` 는 브리지가 켜질 때. 설정 화면의 "대부분 바로 적용" 안내를 맞추거나, 다시 읽게 한다. 바로잡음: 그 안내는 설정 화면이 아니라 위키 `Configuration.md:24, 44` 에 있고, `editor.bridge` 는 설정 화면 FIELDS 에 없다. 정함(D14): 설정 저장과 `/uiux packs reload` 에서 브리지·types 를 다시 평가한다.
- 위키: [Configuration](../wiki/Configuration.md), [Troubleshooting](../wiki/Troubleshooting.md).

## 5. 안내·메시지

- `5-script-consent-msg`: 동의를 거절한 서버 화면에서도 `ScriptBridge.attach` 가 "[scripting] enabled = true 로 켜라" 고 안내한다(서버 화면은 그 설정이 아니라 동의로 정해진다). — 고침(F7, 2026-11-22).
- `5-serverui-feedback`: `/serverui close`·`/serverui state` 는 결과를 알려 주지 않고, 모드 없는 플레이어에게는 `ServerSync.set` 이 조용히 아무것도 안 한다. — 고침(F9, 2026-11-22). 정함(D19): 바이너리 호환이 깨지므로 첫 릴리스 전에 `ServerSync.set` 이 boolean 을 돌려주게 바꾼다.
- `5-ffmpeg-log` — 고침(F10b, 2026-11-30: 로그 58줄과 서버 번들 경고를 영어로. 서버 스모크의 로그 검사도 맞춤). FFmpeg 대체 로그(`MediaNatives`, "— 순수 Java 해독기를 씁니다")가 한국어로 고정돼 있다. 더함: 한국어로 고정된 로그가 mc26·core 에 약 50줄 있다. 정함(D20): 로그는 모두 영어로, 사용자에게 보이는 글은 lang 키.
- `5-vscode-l10n` — 고침(F10b, 2026-11-30: 글은 영어로 `vscode.l10n.t`, 한국어는 `l10n/bundle.l10n.ko.json`(55개)). VS Code 확장의 알림·진단·출력 채널("Better UI/UX: 게임 콘솔")·상태 표시줄 글이 한국어뿐이다(명령 제목은 영어). 기본 언어가 영어이므로 `package.nls` / `vscode.l10n` 으로 옮긴다.
- `5-unlink` — 고침(F10b, 2026-11-30: 게임이 팩 목록에 `linked` 를 싣고, 인자 없는 연결 풀기는 연결된 팩에서 고른다). 확장 `betterUiux.unlinkFolder` 를 인자 없이 부르면 `workspacePacks()[0]`(작업 폴더의 가장 깊은 팩)을 끊는데, 연결된 팩이 아닐 수 있다. 더함: 게임이 보내는 팩 목록(`GameBridge.packs()`)에 연결 표시가 없어 게임 쪽도 고쳐야 한다.
- `5-link-timeout` — 고침(F10b, 2026-11-30: 우리 확인 창일 때만 그 전 화면으로 돌아간다, GT `Editor` 의 `linkTimeoutReturnsToThePreviousScreen`). 폴더 연결 확인 창이 2분 지나면 이전 화면 대신 `setScreen(null)` 로 닫는다. 더함: 그때 우리 것이 아닌 `ConfirmScreen` 도 닫는다.
- `5-f8-not-editable`: 서버 화면·설정 화면·동의 창은 `editorEnabled=false` 로 만들어져, 에디터를 켜 두었어도 F8 이 "에디터가 꺼져 있다" 고 안내한다. — 고침(F7, 2026-11-22). "이 화면은 편집할 수 없다" 로 바꾼다.
- `5-f8-container`: 대체된 컨테이너 화면(`UiContainerScreen`: 인벤토리·상자·화로)에는 에디터가 없어 F8 이 아무 반응이 없다. — 고침(F7, 2026-11-22). 지금은 안내를 띄우고(1단계), 컨테이너 팩이 필요로 할 때 제자리 편집기를 붙인다(2단계, 선택). → [계획](screen-replace-plan.md) 6.4(1-9 B).

## 5.5 Java API 의 틈

- `5.5-open-params`: `ServerSync.open(player, id, params)` 의 `params` 를 보내지만 `ClientSync.onOpenUi` 가 무시한다(위키는 `Map.of()` 를 넘기라고 안내). 정함(D26): `{params.키}` 바인딩과 스크립트 `screen.params`. 미뤄 둔 열기(`PENDING_OPENS`)도 params 를 들고 간다(8.2-4 뒤). — 고침(F10d, 2026-11-30).
- `5.5-player-lookup` (고침 F3, 2026-11-20): 서버 동작 처리기는 플레이어 UUID 문자열만 받고 공개된 조회 방법이 없어 모드가 `MinecraftServer` 를 따로 들고 있어야 한다. 정함(D8): 8.2-3 과 함께 처리기를 `(ServerPlayer, uiId, args)` 로 한 번에 바꾼다.
- `5.5-client-action-origin` (고침 F3, 2026-11-20): 등록한 클라이언트 동작(`UiActions`)이 서버가 연 화면에서도 불리고, 처리기가 그것을 구별할 공개 방법이 없다. 서버 화면에서 모든 모드 동작에 닿을 수 있다(보안 고려, 위키에 경고). 정함(D6): 서버 화면에서는 기본으로 부르지 않고 `register(id, handler, allowFromServer)` 로 허락한다. 내장 `close` 는 허용. `Context.serverUi()` 를 둔다.
- `5.5-close-hook`: 모드용 "문서 닫힘" 훅이 없다(`setOnClose` 는 내부용). [계획](screen-replace-plan.md) 3.6 뒤에 넣는다. — 고침(F10d, 2026-11-30). `UiApi.onDocumentClosed`.
- `5.5-widget-overwrite` (고침 F3, 2026-11-20): `UiWidgets.register` 를 `TagSpec` 없이 부르면 자기 `BUILTIN` 집합만 거절하는데, 거기에 `checkbox`·`slider`·`textfield`·`select` 등이 없고, 백엔드가 등록한 태그(`mc-viewer`, `rich-text`, `item-slot`·`item-grid`·`player-model` …)도 `put` 으로 덮어쓴다.
- `5.5-builtin-overwrite` (고침 F3, 2026-11-20): `UiActions.register` 가 내장 `close` 를, `registerDataSource` 가 `player.health` 같은 내장 소스를 조용히 덮어쓴다.
- 정함(D7, 위 둘): 내장·이미 있는 id 를 다시 등록하면 `IllegalArgumentException` 으로 거절한다. 모드끼리 같은 id 도 거절. 백엔드 태그는 내부 `registerBuiltin` 으로 등록한다.
- `5.5-script-module-reserve` (고침 F3, 2026-11-20): `ScriptModules.global().register(...)` 를 직접 부르면 `uiux:` 예약을 비켜 간다(`UiApi.registerScriptModule` 만 검사).
- `5.5-i18n-fallback`: `McI18n.component(msg)` 는 모드 자신의 키에 영어 대체가 없다(`I18n.englishPattern` 이 내장 `better_uiux` 문구만 안다). — 고침(F10d, 2026-11-30). 키의 모드 언어 파일(지금 언어 → en_us)을 본다.
- 위키: [Java API](../wiki/Java-API.md).

## 6. 작은 것·확인 필요

- `6-https-size`: https 주소의 크기 상한이 태그가 아니라 확장자를 따른다(`<audio src="https://….webm">` 는 영상 상한 64MB). 정함(D21): 태그를 따른다. 고침(F11f, 2026-12-06: `<video>`·`<audio>` 재생기와 배경 영상이 태그의 상한으로 받는다. 크기 알아보기만 확장자를 따른다).
- `6-quickmove` (고침 F4, 2026-11-21): `uiux:inventory` 의 `quickMove` 는 `FUNCTIONS` 에 있지만 Java 쪽 분기가 없고 JS 래퍼가 `click(index, 0, 'quick_move')` 로 바꿔 동작한다. 정리 대상. 정함(D22): `FUNCTIONS`(`host.call` 허용 목록)에서 뺀다. `.d.ts`·위키에는 영향이 없다.
- `6-editor-scripts`: "에디터 안에서는 스크립트가 돌지 않는다" 는 문서 문장: `UiScreen.bind` 는 에디터와 상관없이 스크립트를 붙인다. 에디터 캔버스가 문서 사본을 쓰는지 확인. 확인함(2026-11-20): 캔버스는 사본이라 스크립트가 없지만 원래 화면의 스크립트는 에디터가 열린 동안에도 돈다. 정함(D23): 위키를 "편집 캔버스에서는 돌지 않고, 원래 화면 스크립트는 계속 돈다" 로 고친다. 고침(F11f, 2026-12-06: 위키 Scripting·MC-Viewer EN+KO).
- `6-tooltip-newline`: 툴팁의 `\n` 은 실제 줄바꿈 문자(`&#10;`, 번역 문자열의 `\n`)만 줄을 바꾼다. XML 에 친 글자 `\n` 도 받을지 결정. 정함(D24): 받지 않는다(`&#10;` 만). 위키에 적는다.
- `6-xsd-class-prefix`: XSD/IDE 에서는 `class:이름` 이 정의되지 않은 XML 네임스페이스 접두어로 오류가 난다(게임은 받음). 위키는 `class.이름` 을 권한다. — 고침(F8, 2026-11-22). 스키마에 맞출지 결정. 정함(D25): `class.이름` 을 표준으로 굳힌다. XSD 는 그대로 두고 lint 가 `class:` 에 안내한다.

## 7. 낡은 코드 주석

동작에는 문제없지만 고칠 때 같이 정리한다.

- `7-media-players-javadoc`: `MediaPlayers` Javadoc: 끄는 값이 `"false"`, `"0"` 뿐이라고 하지만 `BuiltinWidgets.MediaAttrs.flag` 는 `off`, `no` 도 받는다. 고침(F11f, 2026-12-06: `MediaPlayers` 주석).
- `7-remote-media-javadoc`: `RemoteMedia` Javadoc: 허용 응답 형식에 `application/ogg` 가 빠졌다. 고침(F11f, 2026-12-06: `RemoteMedia` 주석).
- `7-wrapper-comments`: 스크립트 래퍼 주석: `game.info`(`versionText`), `screen.info`(`open`), `options.languages`(`label`) 필드가 빠졌다(코드와 `.d.ts` 는 맞다). 고침(F11f, 2026-12-06: 세 래퍼 주석).
- `7-container-comments`: 컨테이너 대체·태그 쪽 주석과 데모: `player.uijs:36-48`(열린 메뉴의 핫바를 36-44 로 박아 둠), `InventoryModule.java:62`, `ContainerWidgets.java:10-17`, `VanillaScreens.java:15-16`, `UiContainerScreen.java:38`, `ScreenReplaceClientGameTest.java:425`. — 고침(F8, 2026-11-22). [계획](screen-replace-plan.md) 10.3.

## 8. 2차 전체 점검 (2026-11-19)

위키와 관계없이 영역별로 코드를 다시 읽어 찾은 것. 1~7 과 겹치는 것은 뺐다. 경로에서 `core/…` 는 `core/src/main/java/dev/magyul/betteruiux/core/`, `mc26/…` 는 `backend-mc26/src/main/java/dev/magyul/betteruiux/mc26/` 이다.
줄 번호는 점검 시점 기준이라 조금 어긋날 수 있다.

### 8.0 먼저 고칠 것

아래 표는 2차 점검 때의 우선순위다. 실제 작업 순서(단계 F0~F10)는 [code-fix-plan.md](code-fix-plan.md) 5절을 따른다.

| 순서 | 항목 | 왜 |
|---|---|---|
| 0 | 2.4 크리에이티브에서 E 를 누르면 튕김, 8.5-21 Fabric 에서 GUI 밖 슬롯의 아이템이 버려짐, 8.5-30 좁은 창 + 레시피 책 + blur 로 튕김 | 게임이 튕기거나 아이템을 잃는다. 2.4 는 내장 팩만 켜도 난다([계획](screen-replace-plan.md) 12절 2단계) |
| 1 | 8.1-1 `vanillaValue`·`vanilla-*` 의 `path()` 리플렉션, 8.1-3 `poster` 미검사, 대체 팩 스크립트 신뢰 규칙 | 합치면 화면 대체 팩 스크립트가 계정 토큰을 읽어 밖으로 보낼 수 있다. 화면 대체가 남으므로 릴리스 전에 고친다. 내장 컨테이너 문서가 읽는 필드도 허용 목록에 넣는다([계획](screen-replace-plan.md) 7절) |
| 2 | 8.1-2 `uiux:worlds` 가 아무 경로나 지움 | 스크립트 하나가 월드 폴더 밖(게임 폴더 등)을 지울 수 있다 |
| 3 | 8.2-1 번들 요청 반복으로 서버 메모리 고갈 | 모드를 깐 아무 클라이언트가 서버를 OOM 으로 내릴 수 있다 |
| 4 | 8.1-4~6, 8.1-14, 8.2-2, 8.2-3 | 스크립트·서버 권한 경계 |
| 5 | 8.4-1 `var()` 자기 참조, 8.3-11 컴포넌트 자기 재귀, 8.4-9 grid 줄 번호, 8.4-10 카운터, 8.1-7 DOM 깊이, 8.1-15 `item-grid` 칸 수 | 서버가 보낸 화면 하나로 클라이언트가 멈추거나 튕긴다 |
| 6 | 8.5-2 스크립트·자식 화면이 컨테이너를 닫기 패킷 없이 닫음, 8.5-3 옮긴 슬롯 위치가 남음, 8.5-6 컨테이너 화면의 연결 입력칸, 8.5-7 컨테이너 화면 핫리로드, 8.5-14 돌아오면 다시 대체됨, 8.5-15 자기 입력이 있는 컨테이너 화면이 고장 남, 8.7-1 팩의 상대 경로 미디어, 8.7-2 끝난 소리가 칸을 차지, 8.5-12 타이틀 대체 때 시작 작업이 멈춤, 8.5-13 팩 화면을 닫을 때 커서·제작 칸 아이템을 돌려놓지 않음 | 일반 플레이에서 바로 보인다. 컨테이너 쪽 순서는 [계획](screen-replace-plan.md) 12절 |
| 7 | 8.3-2 팩 안 중첩 `<import>`, 8.4-2 `var()` 대소문자 | 흔한 작성 방식이 조용히 깨진다 |
| 8 | 8.6-1, 8.6-4 에디터가 바깥 편집을 덮어씀 | 작성자 데이터 손실 |

### 8.1 스크립트 보안·모듈

1. **`screen.vanillaValue` 가 아무 private 필드를 읽고 인자 없는 메서드를 부른다** — 고침(F3, 2026-11-20). — 확인. 화면 대체가 남으므로 가장 먼저 고친다. UIML 쪽(`vanilla-field/-left/-top/-same/-paint`)도 같은 `path()` 를 쓰고 스크립트가 그 속성을 만들 수 있어, `path()` 한 곳에서 막아야 한다. 허용 목록 표와 나머지 설계는 [screen-replace-plan.md](screen-replace-plan.md) 7절(내장 컨테이너 문서가 읽는 필드 포함). `mc26/…/script/module/ScreenModule.java:175-181` → `mc26/…/screen/VanillaBinding.java:544-585` `path()` 가 점 경로를 따라 모든 객체의 private·정적 필드를 `setAccessible(true)` 로 읽고 인자 없는 메서드를 `invoke` 한다(`field()`/`method()` 276-300). 대체 화면에서 `vanillaValue('minecraft.user.accessToken')` 이 계정 토큰 문자열을 돌려준다(26.x 는 난독화가 없어 이름 그대로). 끝이 부수 효과 메서드(`stop`, `save` …)면 실행도 된다. 모듈은 READ 이고, 화면 대체 팩은 `[scripting] enabled` 와 상관없이 스크립트를 켠다(`ScreenReplacer.java:189`). 문서는 "값을 읽기만" 한다고 한다.
   고칠 방향(7-1 의 (a) 닫힌 표): 미리 찾아 둔 소유 클래스·조각 표(필드와 순수 getter. 메뉴 화면과 내장 컨테이너 문서가 읽는 것)만 따라가고, 표 밖의 필드 읽기·메서드 호출은 하지 않는다. 모드 화면 필드가 필요하면 표를 늘리거나 `UiApi.allowVanillaPath(Class, member)` 같은 API 를 둔다. `vanilla-scale` 은 남긴다(7-8).
2. **`uiux:worlds` 의 `delete`/`rename`/`backup` 이 아무 경로나 받는다** — 고침(F3, 2026-11-20). — 확인. `mc26/…/script/module/WorldsModule.java:98-111, 176-208` 는 `id` 를 목록의 월드와 대조하지 않고 `levelExists(id)` → `createAccess(id)` 를 부른다. 바닐라는 둘 다 `baseDir.resolve(id)` 만 하고 검사하지 않으므로(검사는 `validateAndCreateAccess`), `delete("..")` 이나 절대 경로가 그 폴더 트리를 지운다. `rename` 은 거기에 level.dat 를 쓰고 `backup` 은 압축한다.
   고칠 방향: `findLevelCandidates()` 에 있는 id 만, 구분자·`..` 없는 이름만 받고 `validateAndCreateAccess` 를 쓴다.
3. **스크립트가 `poster` 를 마음대로 바꿔 네트워크 요청을 보낼 수 있다** — 고침(F3, 2026-11-20). — 확인. `core/…/script/ScriptDom.java:426-437` `checkAttr` 는 `src`·`style` 만 검사하고, `innerHTML` 용 `check()`(783-797)도 같다. `video.poster = 'https://…/?d=<자료>#sha256=<아무거나>'` 가 모든 검사를 지나 `UiPainter.java:571` → `ExternalImages` → `RemoteMedia.fetch` 로 요청이 나간다. 기본 `[media] remote = pinned` 여도 요청은 나가고 해시 검사만 나중에 실패한다. `file:`·팩 주소도 받는다. 2.1 의 "`poster` 도 `SecurityError`" 는 틀렸다(고쳐 둠).
   고칠 방향: `TagSpecs` 에서 `Type.SRC` 인 속성 전부에 `safeImageSource` 를 적용한다(1.1 의 `Type.ACTION` 과 같은 방식).
4. **`chat.send` 의 명령 속도 제한이 적용되지 않고, 일반 채팅은 제한이 없다** — 고침(F3, 2026-11-20). — 확인. `mc26/…/script/module/ChatModule.java:148-166` 가 호출마다 `CommandPolicy.allowing(...)` 을 새로 만들어 문서의 "호출당 8개 / 초당 20개" 창이 늘 비어 있다. 일반 채팅은 제한도 제어 문자·`§` 검사도 없어 반복문 하나로 서버에 도배하고 킥당할 수 있다.
   고칠 방향: 문서별(또는 전역) `CommandPolicy`·속도 창을 하나 두고 명령과 채팅 모두에 쓰며, 채팅에 쓸 수 없는 글자를 거절한다.
   더함(2026-11-20): `chat.send` 는 문서의 명령 허용 목록(`UiScreen.Options.scriptCommands`)이 아니라 전역 `scripting.commands` 를 다시 읽는다. 문서의 정책을 `ModuleContext` 로 넘겨 같이 맞춘다.
5. **서버 화면이 READ 인 `screen.open` 으로 로컬 팩 화면을 열 수 있다** — 고침(F3, 2026-11-20). — 확인. `ScreenModule.java:160-169` → `UiOpener.openChild` 는 `:` 가 든 참조(`packs:x/y`)면 아무 로컬 팩 화면이나 열고, 그 화면은 LOCAL 출처라 WRITE 모듈과 로컬 명령 허용 목록을 쓴다. `game.openScreen` 은 같은 일을 하는데 WRITE 다.
   고칠 방향: 팩 id 를 여는 `open` 은 WRITE 로 하거나, 연 쪽 팩 안의 참조만 받는다.
   더함(2026-11-20): 서버 화면에서는 `screen.open` 의 상대 참조도 서버 팩으로 풀려 `UiOpener` 가 `server_only` 로 거절한다. 서버 화면의 자식 화면 열기는 지금 사실상 동작하지 않는다(따로 고칠 동작 버그).
6. **인라인 style 의 `url()` 이 "src 는 텍스처 id 만" 규칙을 비켜 간다** — 고침(F3, 2026-11-20). — 확인. `ScriptDom.java:416-423` `safeInlineStyle` 은 `src:` 만, `setStyle`(568-586)은 `src` 속성만 본다. `style="background-image:url(uipack://other/x.png)"`, `url(file:…)` 이 통과한다(`Backgrounds.java:30-42`). 원격 http(s) 는 막힌다. `Scripting.md` "보호 규칙 … 인라인 스타일" 과 다르다.
   고칠 방향: 스크립트가 쓴 스타일의 `url()`/`minecraft()`/`sprite()` 값을 모두 `safeImageSource` 로 검사한다.
   정함(D1): 스크립트가 쓴 상대 `url("a.png")` 도 막는다(텍스처 id·스프라이트만). 속성 이름과 상관없이, 사용자 정의 `--변수` 값도 검사한다(`var()` 로 다른 곳에 쓰임).
7. **DOM 깊이에 상한이 없다(렌더 스레드 StackOverflowError)** — 고침(F2b, 2026-11-20). — 추정(재현 안 함). `ScriptDom.java:671-686` `insertBefore` 는 하위 트리 크기만 제한한다. 타이머로 노드를 앞 노드 안에 계속 넣어(틱마다 2만 변경) 수만 단계 사슬을 만들면 `LayoutEngine.java:167` 의 재귀 `resolveStyles` 가 넘치고, `BlockableEventLoop.isNonRecoverable` 이 SOE 를 다시 던져 게임이 튕길 것으로 보인다. 서버 화면 스크립트도 할 수 있다.
   고칠 방향: 넣기·파싱에서 트리 깊이 상한, 또는 레이아웃을 반복문으로.
   더함(2026-11-20): `UiParser` 는 반복문이지만 깊이 상한이 없어, 서버가 보낸 깊은 문서가 스크립트 없이 같은 재귀 SOE 를 낼 수 있다. 상한을 파서에도 둔다.
8. **문맥을 다시 만들 때 모든 소스가 시간 제한 없이 돈다** — 고침(F2b, 2026-11-20). — 확인(경로)·추정(멈춤). `script-graal/…/GraalScriptRuntime.java:425-427` `rebuild()` 가 감시 타이머를 걸기 전에 돈다(309-323). 문장 수 한도 초기화 뒤 문장으로 세지 않는 일(파국적 정규식, 큰 내장 정렬)이 스크립트 스레드를 끝없이 막고 문서는 "바쁨" 으로 남는다.
   고칠 방향: `rebuild()` 전에 감시 타이머를 건다.
9. **시간 한도를 넘으면 스크립트 상태를 초기화한다는 문서와 다르다** — 고침(F2b, 2026-11-20). — 확인. `GraalScriptRuntime.java:439` `isCancelled() && !isInterrupted()` 라 감시 타이머의 `interrupt` 는 다시 만들기를 부르지 않아 반쯤 끝난 상태가 남는다. 문장 수 한도만 초기화한다. 위키 `Scripting.md` "Limits and security".
   고칠 방향(정함 D2): interrupt 뒤에도 다시 만든다(위키와 맞춘다). 8.1-8 과 같은 `runInLoader` 수정이다.
   **D2 를 바꿈(2026-11-20, F2b 리뷰)**: interrupt 뒤에 다시 만들면 `onInit` 에서 단 리스너가 사라지고, `onInit` 을 다시 돌리면 이미 만든 DOM 위에 UI 를 한 번 더 만든다. 둘 다 지금보다 나빠서 시간 한도는 상태를 그대로 두고(예전 동작) 위키를 고쳤다. 문장 수 한도는 예전처럼 소스만 다시 실행하되 소스마다 시간 한도를 준다.
10. **스크립트가 TimeoutError 를 받은 뒤에도 모듈 작업이 실행되고, 끝나지 않는 Promise 가 있다** — 고침(F9, 2026-11-22). — 확인. `core/…/script/api/ModuleSessions.java:183-195` `f.cancel` 이 대기 중인 작업을 멈추지 않아 채팅 보내기·월드 작업 등이 시간 초과를 알린 뒤에도 일어난다. `OptionsModule.java:397-431` `setResourcePacks` 는 모르는 팩 `IllegalArgumentException` 을 `ctx.async()` 뒤 `onRender` 안에서 던져 돌려준 Promise 가 끝나지 않는다.
    고칠 방향: 작업이 실행 전에 취소 표시를 보고, 실패하면 Async 를 reject 한다.
    바로잡음(2026-11-20): `setResourcePacks` 의 "Promise 가 끝나지 않는다" 는 대체로 틀렸다. `onRender` 의 예외는 `ExecutionException` 으로 다시 던져져 스크립트가 동기 예외를 받는다. 끝나지 않는 것은 렌더 대기 시간 초과 때뿐이다. 앞부분(시간 초과 뒤에도 작업 실행)은 맞다.
11. **닫힌 뒤의 문서 변경이 그 변경을 한 스레드에서 RejectedExecutionException 을 던진다** — 고침(F9, 2026-11-22). — 추정. `ScriptHost.java:87-97` `record()` 에 `broken` 검사가 없고, `ScriptHost.close`·`ScriptBridge.Attached.close`(76-82)가 변경 리스너를 지우지 않은 채 실행기를 닫는다. 스크립트가 닫힌 뒤 위젯·서버 동기화가 문서를 바꾸면 `scriptThread.execute` 가 던진다.
    고칠 방향: `record()` 에서 `broken` 을 보고 `close()` 에서 리스너를 지운다.
12. **`uiux:hud` 숨기기·보이기가 스크립트 스레드에서 Fabric HUD 등록부를 건드리고, 숨긴 레이어 키가 끝없이 는다** — 고침(F9, 2026-11-22). — 추정. `HudModule.java:131-138`(`onRender` 없음) → `HudLayers.java:32-35` → `FabricHudLayers.wrap`. 새 레이어 id 마다 `HIDDEN` 키가 늘고 `release` 가 지우지 않는다.
    고칠 방향: `ctx.onRender` 로 옮기고, 본 적 있거나 알려진 레이어만 받고, 빈 키를 지운다.
13. **문서가 먼저 닫히면 ChatModule 세션이 새어 남는다** — 고침(F3, 2026-11-20). — 추정. `ChatModule.java:102-110` `SESSIONS.add` 가 나중에 렌더 스레드에서 돌아, 그 전에 `close()` 가 지나갔으면 세션이 영원히 남고 틱마다 메시지 설명을 만든다.
    고칠 방향: 동기로 추가하거나, 문맥이 닫혔으면 추가하지 않는다.
14. **HUD 스크립트가 사용자 입력 없이 `uiux:inventory` 로 아이템을 버리거나 옮길 수 있다** — 고침(F4, 2026-11-21). — 확인(2026-11-20, [인벤토리 태그 설계](screen-replace-plan.md) 8.9-10 조사 중). 서버 팩이 아닌 모든 팩의 manifest `hud` 가 따로 켜지 않아도 켜지고(`UiPacks.java:302-309`, `HudManager.java:94`), `[scripting] enabled` 면 그 스크립트가 LOCAL 출처(`HudManager.java:132` → `ScriptBridge.java:226-227`)로 WRITE 인 `uiux:inventory.drop/click`(`InventoryModule.java:192-219`)을 열린 화면도 사용자 입력도 없이 부른다. `[scripting] modules` 를 좁히지 않으면 모두 허용이다(`ModulePolicy.java:28-29`).
    고칠 방향: WRITE 함수는 지금 화면의 문서(`ctx.document() == UiApi.current()`)이거나 최근 실제 입력이 있을 때만 받는다. 읽기 함수(`menu`/`slot`/`carried`/`progress`)는 `HudModule` 처럼 READ 로 나눈다. 대체된 컨테이너의 스크립트가 막히지 않게 [계획](screen-replace-plan.md) 6.1(`UiApi.current()` 가 `UiHostScreen` 을 봄)을 먼저 넣는다.
15. **`<item-grid>` 의 `count`·`columns` 에 상한이 없어 서버 화면 하나로 렌더 스레드가 멈춘다** — 고침(F2a-a4, 2026-11-20) — 확인(2026-11-20, 멈춤 자체는 돌려 보지 않음). 심각도 중간(서버가 일으킴), 8.0 5행. 위젯이 전역 등록이고 `ScriptDom.BAD_TAGS` 에 없어 서버 UI 와 스크립트도 쓴다. `ContainerWidgets.java:62-80`, `UiContainerScreen.java:175-192`.
    고칠 방향: [계획](screen-replace-plan.md) 5.7.
16. **화면 대체 스크립트가 화면 생성자에서 시작해, 만들고 쓰지 않은 대체 화면의 스크립트가 남는다** — 추정(2026-11-20).
    고칠 방향: [계획](screen-replace-plan.md) 3.6.

### 8.2 서버 동기화·네트워크

1. **같은 번들 요청을 반복하면 서버 메모리가 바닥난다** — 고침(F3, 2026-11-20). — 확인. `core/…/sync/ServerSyncCore.java:236-250` `need()` 는 경로가 `allowedNeed` 에 있는지만 본다. 중복·이미 보낸 경로·`pending` 크기 상한이 없고, 요청마다 `Bundle.chunks()` 가 파일을 복사해 쌓는다(16MB 번들이면 요청 하나에 16MB). 한 틱에 8조각만 비우므로 힙이 찬다. `ClientHello` 반복도 매번 매니페스트 전체를 다시 보낸다(위반으로 세지 않음). `disabled` 가 돼도 `pending` 을 비우지 않는다.
   고칠 방향: 이번 매니페스트에 이미 보냈거나 대기 중인 경로는 거절, 세션당 `pending` 바이트 상한, hello 반복은 위반, disabled 때 비우기.
2. **이번 접속에서 받은 스크립트 동의가 다음 서버로 이어질 수 있다** — 고침(F3, 2026-11-20). — 확인(코드 경로). `mc26/…/script/ScriptConsentClient.java` 의 `sessionAllowed` 는 `onRequest` 와 play 단계 끊김(`ClientSync.onDisconnect`)에서만 지운다. configuration 단계에서 끊기면(다른 설정 작업 실패, 시간 초과, 킥) 남고, 다음에 `scripts = "off"`(요청을 안 보냄) 서버에 들어가면 그 서버 화면 스크립트가 동의 없이 돈다. NeoForge `LoggingOut` 도 configuration 끊김을 놓치는지는 추정.
   고칠 방향(바로잡음 2026-11-20): configuration 시작과 끊김에서 지운다. `ClientSync.onJoin` 에서 지우면 안 된다. 동의 요청은 configuration 단계(onJoin 전)에 오므로 방금 받은 허용이 사라진다. 1.2·8.2-7 과 같은 커밋이다.
3. **서버 동작이 그 동작을 보낸 화면에 묶이지 않는다** — 고침(F3, 2026-11-20). — 확인. `ServerSyncCore.java:260-286` `action()` 은 "어떤 UI 든 열려 있음" 과 "등록된 동작" 만 본다. `shop` 을 연 클라이언트가 `uiId="shop"` 을 붙여 다른 모드의 동작까지 부를 수 있고, 처리기는 `uiId` 를 받지 못해 스스로 막을 수 없다. 수정 클라이언트는 `UiClosed` 를 안 보내 화면을 영원히 "열림" 으로 둘 수도 있다(위키의 "닫힌 화면의 동작은 무시" 가 성립하지 않음). 5.5 의 "플레이어 조회 방법 없음" 과 별개.
   고칠 방향(정함 D8): 처리기를 `(ServerPlayer, uiId, args)` 로 바꾸고(5.5 플레이어 조회와 함께), `registerAction` 에 허용 UI id(선택)를 받는다.
4. **파일이 없는 낱개 서버 화면이 대기열에 남고, 서버의 닫기도 지우지 못한다** — 고침(F9, 2026-11-22). — 확인. `mc26/…/sync/ClientSync.java` 의 낱개 id 경로는 내려받는 중이 아니어도 파일이 없으면 `pendOpen` 하고(팩 경로는 `closedUi`), `onCloseUi` 는 `PENDING_OPENS` 에서 빼지 않는다. 서버는 화면을 연 것으로 두고 동작을 계속 받으며, 나중에 `onBundleReady`(발행 후 재동기화 등) 때 이미 닫힌 화면이 튀어나온다.
   고칠 방향: `receivingBundle()` 일 때만 대기, 아니면 `closedUi`. `CloseUi` 때 대기열에서도 뺀다.
5. **번들이 비거나 거절되면 클라이언트가 지난 캐시 화면을 연다** — 고침(F3, 2026-11-20). — 확인. 빈 번들이면 서버가 매니페스트를 보내지 않아(`ServerSyncCore` hello) 클라이언트 캐시가 정리되지 않고, 낱개 id 는 `cacheFiles/<id>.uiml` 의 옛 화면을 연다.
   고칠 방향: 매니페스트를 늘 보내거나, 빈 번들 해시면 캐시를 비운다.
6. **`server-ui/` 의 파일 하나가 너무 크면 번들 전체가 꺼진다** — 고침(F9, 2026-11-22). — 확인. `core/…/sync/ServerBundleBuilder.java` 는 크기·개수를 보지 않고 `readAllBytes` 하고, 한도는 `validate` 가 예외로만 검사한다. `ServerSync.loadBundle` 이 이를 잡아 빈 번들을 보낸다. 8MB 넘는 파일 하나, 256개 초과, (Linux 에서) 대소문자만 다른 두 경로 하나로 서버 UI 전체가 사라진다. 2GB 파일도 먼저 통째로 읽는다.
   고칠 방향: 읽기 전에 크기·형식을 보고, 문제 파일·팩만 경고와 함께 뺀다.
   더함(2026-11-20): 2GB 넘는 파일은 `readAllBytes` 가 `OutOfMemoryError` 를 던지고 `catch(IOException|RuntimeException)` 이 잡지 않아 서버 시작(`loadBundle`)이 실패할 수 있다. `readZip` 은 `checkPath` 에 걸린 파일을 경고 없이 버린다(`ServerBundleBuilder.java:100`).
7. **요청하지 않은 동의 응답이 서버 예외·로그 폭주를 부르고 `ANSWERS` 가 쌓인다** — 고침(F3, 2026-11-20). — 추정. `fabric/…/BetterUiuxFabric.java`, `neoforge/…/BetterUiuxNeoForge.java` 가 동의 작업이 없을 때(모드 `off`, 이미 끝남)도 응답을 받아 `completeTask`/`finishCurrentTask` 를 부른다. `ServerConsent.ANSWERS` 는 play 끊김에서만 지운다.
   고칠 방향: 그 플레이어의 동의 작업이 대기 중일 때만 받고, configuration 끊김에서도 지운다.
8. **Windows 장치 이름이 번들 경로 검사를 통과한다** — 고침(F9, 2026-11-22). — 추정. `core/…/sync/Bundle.java` `checkPath` 가 `CON`, `NUL`, `COM1`, `nul.png` 등을 받는다. Windows 클라이언트에서 저장이 실패해 `bundle.hash` 를 못 쓰고 접속할 때마다 번들 전체를 다시 받는다(캐시 폴더를 벗어나지는 않음).
   고칠 방향: `checkPathMsg` 에서 예약 장치 이름(확장자 포함)을 거절한다.

괜찮았던 것: `..`·`:`·`\`·선행 `/` 경로 탈출과 `DiskCache.store` 의 `startsWith` 재검사, 코덱 길이·개수 상한, 조각 재조립 상한, 파일별 SHA-256, 두 로더 모두 메인 스레드에서 패킷 처리, 서버 팩의 바닐라 화면 대체·HUD 금지, zip 을 디스크에 풀지 않음.

### 8.3 UIML 문서 처리

1. **`<include>` 의 슬롯 내용으로 준 `<include>` 가 펼쳐지지 않는다** — 고침(F2b, 2026-11-20). — 확인. `core/…/doc/UiExpander.java:87-120` 은 include 목록을 한 번에 만든 뒤 차례로 펼친다. `<include src="card"><include src="btn"/></include>` 에서 바깥이 먼저 `fillSlots` 로 안쪽을 복사하고, 원래 안쪽은 버려진 노드 안에서 펼쳐진다. 복사본은 날것의 `<include>` 로 남아 내용이 사라진다. 템플릿·컴포넌트는 여러 번 돌아 괜찮다.
   고칠 방향: `fillSlots` 전에 슬롯 내용의 include 를 먼저 펼치거나 `expandTemplates` 처럼 반복한다.
2. **팩 안에서 컴포넌트·include 파일의 중첩 `<import>` 가 늘 "없음" 이다** — 고침(F5, 2026-11-21). — 확인. `core/…/doc/source/PackAssets.java:74-90` `absolutize` 가 include/link/script 를 뺀 모든 태그의 `src` 를 `rewriteAttr` → `assetUrl` 로 바꿔 `<import src="button.uiml">` 이 `uipack://…` 이 되고, `UiRef.parse` 가 이를 거절한다. 옛 `ui/` 폴더에서는 되고 모든 UI 팩에서 깨진다.
   고칠 방향: `absolutize` 에서 `import` 도 `link`/`script` 처럼 `absoluteRef` 로 처리한다.
3. **include 한 파일의 인라인 `<script>` 안 JS 템플릿 리터럴이 깨진다** — 고침(F2b, 2026-11-20). — 확인. `UiExpander` `substitute()` 가 `<script>` 본문까지 `${…}` 를 바꿔 `` `HP ${hp}` `` → `` `HP ` `` 가 되고 "매개변수 없음" 경고가 난다.
   고칠 방향(바로잡음 2026-11-20): `substitute` 에서 `script` 글만 건너뛴다. `style` 까지 건너뛰면 include 의 `<style>` 에서 `${색}` 매개변수를 쓰는 경우가 깨진다.
4. **`<for>` 안에서 인자가 있는 필터가 안 된다** — 고침(F5, 2026-11-21). — 확인. `core/…/doc/UiDirectives.java:548` 은 본문에 `:` 가 없을 때(또는 `?` 가 있을 때)만 반복 변수 이름을 바꾼다. `{q.price | fixed:2}`, `{q.name | default:'-'}` 는 `q.price` 를 못 찾아 글이 그대로 보인다. `{q.price | round}` 는 된다.
   고칠 방향: `t:` 로 시작하지 않는 본문은 모두 `BindExpr.tryParse` 를 시도한다.
5. **`checked=""`·`checked="checked"`·`checked="1"` 이 안 체크된 것으로 그려지지만 체크로 센다** — 고침(F8, 2026-11-22). — 확인. `BuiltinWidgets.java:87` `flag` 는 `"true"` 만 받는데 `Selector`(`:checked`), `UiForms`, `UiNarration`, `UiValidator` 는 다르게 본다. 폼은 true 를 보내고 내레이터는 "체크됨" 이라 하며, 첫 클릭이 "해제" 로 null 을 만든다. XSD 의 bool 형식은 `checked="checked"` 를 받지 않아 lint 와도 다르다.
   고칠 방향(정함 D9): `checked` 참·거짓 판단을 한 곳으로 모은다. HTML 식으로 속성이 있고 `"false"` 가 아니면 참. 위젯·선택자·폼·내레이터·lint·XSD 가 그 함수를 쓴다.
6. **lint 는 속성 이름 대소문자를 무시하는데 실행은 구분한다** — 고침(F8, 2026-11-22). — 확인. `UiValidator.java:62, 74` 는 소문자로 비교(점검 때 적은 295 는 없는 줄), 실행은 `maxlength`, `onChange`/`onchange` 등 정해진 철자만 읽는다. `maxLength="5"`, `OnClick`, `readOnly` 는 경고 없이 무시된다(스타일 계열 속성은 소문자로 바꿔 동작).
   고칠 방향(정함 D10): 파싱은 그대로 두고 lint 가 철자 차이를 경고한다.
7. **`<shortcut enabled="{바인딩}">` 을 평가하지 않는다** — 고침(F7, 2026-11-22). — 확인. `Shortcuts.java:64` 가 날것의 값을 읽어 `enabled="{dirty}"` 가 늘 켜짐이다(위젯 `enabled` 는 바인딩을 푼다).
   고칠 방향(정함 D11): `doc.interpolate` 를 거치고 같은 거짓 규칙을 쓴다. 풀리지 않은 바인딩은 꺼짐으로 본다.
8. **include·컴포넌트의 `<style>` 안 `@import` 가 본 문서 기준으로 풀린다** — 고침(F5, 2026-11-21). — 확인. `PackAssets` 가 `url()`·`src:` 는 미리 풀지만 `@import` 는 두고(`PackAssets.java:95`), `UiDocumentLoader.java:125` 가 본 문서 위치로 찾는다. `sub/card.uiml` 의 `@import "card.uicss"` 가 엉뚱한 파일을 읽거나 없다고 한다.
   고칠 방향: `absolutize` 에서 `@import` 주소도 절대로 바꾸거나 `n.sourceFile()` 기준으로 찾는다.
9. **핫리로드가 의존 팩·다른 팩 include 를 감시하지 않는다** — 고침(F10c, 2026-11-30). — 확인. `mc26/…/screen/UiScreen.java:198-202` 는 `loc.source().watchRoot()` 하나만 본다. `packs:common/card.uiml` 이나 `dependencies` 팩을 고쳐도 열린 화면이 안 바뀐다(위키는 "저장하면 열린 화면이 바뀐다").
   고칠 방향: 로더가 읽은 소스 루트를 모아 각각 감시한다.
10. **`escapeExpressionAttrs` 가 CDATA 스크립트 안 글까지 바꾼다** — 고침(F5, 2026-11-21). — 확인(빈도는 추정). `core/…/xml/UiParser.java:44-64` 정규식이 문서 전체에 돈다. `<script><![CDATA[ const key = "<b>"; ]]>` 가 `"&lt;b>"` 가 되고(정규식이 공백 뒤 `test|each|key=` 를 찾으므로 변수 이름이 그럴 때만. 점검 때의 `let k` 예는 걸리지 않는다)(CDATA 는 되돌리지 않음) 홀로 있는 `&` 도 `&amp;` 가 된다.
    고칠 방향: CDATA·`<script>`·`<style>` 구간을 건너뛰거나 시작 태그 안에서만 찾는다.
11. **자기 자신을 쓰는 컴포넌트가 지수적으로 커진다** — 고침(F2b, 2026-11-20). — 추정(실행 안 함). `UiExpander.java:178-183` 은 MAX_DEPTH=8 단계 제한만 있고 노드 수 상한이 없다. 본문에서 자기 태그를 N 번 쓰면 N^8 노드(N=10 이면 10^8)로 불러올 때 메모리가 바닥난다. `MAX_NODES` 는 `<for>`/`<if>` 만 지킨다. 서버가 보낸 화면도 같다.
    고칠 방향(바로잡음 2026-11-20): `UiExpander` 전체 노드 예산을 둔다. 컴포넌트만이 아니라 `<use template>` 의 자기 재귀와, 서로 다른 include 파일 8단계에 걸친 팬아웃도 같은 N^8 로 커지므로 자기 태그 거절로는 부족하다.
12. **노드 예산에 걸린 `<for>` 가 나중에도 채워지지 않는다** — 고침(F5, 2026-11-21). — 확인. `UiDirectives.java:351-353, 405` 가 예산이 떨어져 중간에 멈춰도 `keys = next` 로 키 전체를 저장해, 다음 갱신에서 `next.equals(keys)` 로 건너뛴다.
    고칠 방향: 실제로 만든 블록의 키만 저장한다. 더함(2026-11-20): `<if>` 에도 같은 문제가 있고(`UiDirectives.java:240`, 예산 실패 전에 `active` 저장), `<for>` 가 중간에 멈추면 그 뒤의 기존 블록도 버려진다.
13. **`<item-slot>`·`<item-grid>` 의 `slot`·`from`·`count`·`columns` 에서 `{binding}` 과 `<for>` 별칭이 무시된다** — 고침(F7, 2026-11-22). — 확인(2026-11-20).
    고칠 방향: [계획](screen-replace-plan.md) 5.8.
14. **`container-area` 가 선언된 속성이 아니라 위키 예제가 lint 경고를 받는다** — 고침(F8, 2026-11-22). — 확인(2026-11-20).
    고칠 방향: [계획](screen-replace-plan.md) 5.16. `TagSpecs.COMMON` 에 BOOL 로 넣고 XSD 를 다시 만든다.

### 8.4 스타일·레이아웃·그리기

1. **자기 참조 `var()` 가 지수적으로 커져 메모리가 바닥난다** — 고침(F2b, 2026-11-20). — 확인. `core/…/style/StyleResolver.java:395-411` `substituteVars` 에 순환 검사가 없다. `--a: var(--a) var(--a)` 는 다섯 번째 단계에서 OOM, `--d: calc(var(--d) + 1)`(흔한 "물려받은 값 +1" 시도)는 단계마다 두 배이고 자식이 다시 펼쳐 깊이마다 256배. 2~3단계 아래에서 멈추거나 튕긴다. 서버가 보낸 화면도 같다.
   고칠 방향: 푸는 중인 이름을 추적해 순환이면 무효(CSS 규칙대로), 결과 길이 상한.
2. **사용자 정의 속성 이름은 소문자로 저장하는데 `var()` 는 그대로 찾는다** — 고침(F2b, 2026-11-20). — 확인. `Stylesheet.java:491` 이 속성 이름을 모두 소문자로, `StyleResolver.java:446` `custom.get(name)` 은 원래 철자로 찾는다. `--mainColor: red; color: var(--mainColor)` 가 조용히 무시된다. lint 도 `var()` 값을 보지 않는다.
   고칠 방향: `--` 로 시작하는 이름은 소문자로 바꾸지 않는다(CSS 사용자 정의 속성은 대소문자 구분).
3. **`:hover`/`:active`/`:focus` 규칙이 더 구체적인 규칙·`!important`·인라인 값을 이긴다** — 고침(F5, 2026-11-21). — 확인. `layout/LayoutBox.java:188-190`, `LayoutEngine.java:146-157` `overlayLayoutDyn` 이 동적 규칙을 비교 없이 최종 스타일 위에 덮는다. `#play{background:green}` + `button:hover{background:gray}` 가 회색이 되고 `style="…"` 도 덮인다. 위키의 우선순위 설명과 다르다.
   고칠 방향: 동적 선언도 (important, 구체성, 순서) 로 섞고 인라인은 그 뒤에 적용한다.
4. **둥근 모양 파이프라인 캐시가 게임 내내 64개에서 멈춘다** — 고침(F5, 2026-11-21). — 확인. `mc26/…/render/RoundPipelines.java:21,64` 반지름·흐림·그라디언트 각도 조합마다 새로 컴파일하고 지우지 않는다. `border-radius`·`box-shadow` 흐림·각도를 애니메이션하면 금세 차고, 그 뒤로는 모든 화면의 둥근 모양·그림자·그라디언트가 재시작 전까지 근사치로 그려진다. 새 항목마다 프레임 중간 셰이더 컴파일.
   고칠 방향: LRU 로 지우거나 키를 양자화하고, 바뀌는 값은 define 대신 uniform 으로 넘긴다.
5. **단순 변형의 그리기 단위가 클릭 판정과 다르다** — 고침(F7, 2026-11-22). — 확인. `render/UiPainter.java:290-297` `number()` 는 px/deg 만 떼어, `scale:150%`, `rotate:0.25turn`/`1rad`, `translate-x:50%`/`1em` 을 변형 없음으로 그린다. 클릭·컬링은 `layout/Affine` 의 실제 행렬을 써서 보이는 곳과 눌리는 곳이 다르다.
   고칠 방향: 늘 `pushMatrix(matrix)` 로 그리거나 Affine 을 분해해 쓴다.
6. **레이아웃·그리기 단계가 애니메이션 엔진에 다른 스타일을 줘 애니메이션이 처음부터 다시 돈다** — 고침(F5, 2026-11-21). — 확인(빈도는 재배치 빈도에 따름). `doc/UiDocument.java:160` 은 `effective()`(`:hover` 포함), `:243` 은 `b.style`. `.b:hover{animation:…}` 이면 재배치(바인딩 변경 등)마다 `anim/AnimationEngine.java:170-172, 220-230` 이 실행을 지우거나 서명을 바꿔 키프레임이 0부터, 전환 상태도 사라진다.
   고칠 방향: 같은 대상 스타일을 쓰거나 단계별 상태를 따로 두고 레이아웃 단계에서는 지우지 않는다.
7. **그리기 중 예외가 나면 잘라내기·변형 스택이 어긋난 채 남는다** — 고침(F7, 2026-11-22). — 확인(보이는 효과는 추정). `UiPainter.java:297-328, 379-387` 에 try/finally 가 없고 `UiDocument.java:1405` 가 잡는다. 그 프레임의 나머지(바닐라 UI, 토스트)가 밀리거나 잘린다.
   고칠 방향: push/pop 마다 try/finally, 또는 깊이를 기록해 catch 에서 되감는다.
8. **그라디언트 텍스처를 프레임 중간에 만들고 지운다** — 고침(F5, 2026-11-21). — 추정. `mc26/…/render/GradientTextures.java:28-36`, `McGfx.java:226` 키에 불투명도를 곱한 색이 들어가 페이드·색 전환 동안 프레임마다 새 256×1 텍스처를 만들고, 한 프레임에 64개를 넘으면 지연 그리기 목록이 아직 쓰는 텍스처를 `release()` 한다.
   고칠 방향: 불투명도는 정점 색으로 넘기고, 해제는 프레임 끝으로 미룬다. 더함(2026-11-20): `FilterGfx.java:67` 도 색 행렬을 색 띠에 구워 `filter` 애니메이션 때 같은 문제가 생긴다.
9. **grid 줄 번호·span 에 상한이 없다** — 고침(F2b, 2026-11-20). — 확인. `layout/LayoutEngine.java:720-740, 802` `grid-row: 1000000` 이나 `span 100000000` 이 줄마다 배열·트랙을 만들어 OOM 이나 긴 멈춤.
   고칠 방향: 줄·span 을 (예: 1000 으로) 자른다.
10. **큰 카운터 값이 레이아웃을 깬다** — 고침(F2b, 2026-11-20). — 확인. `style/Counters.java:81` `counter-reset: n 99999999999` 가 정규식을 통과한 뒤 `Integer.parseInt` 에서 던지고, 잡히지 않아 문서 전체가 레이아웃 오류가 된다.
    고칠 방향: long 으로 읽어 자르거나 예외를 잡는다.
11. **지워진 노드의 애니메이션 상태가 남는다** — 고침(F5, 2026-11-21). — 추정. `anim/AnimationEngine.java:72-73` `transitions`·`runs`(UiNode 키 IdentityHashMap)는 스타일에서 `transition`/`animation` 이 빠질 때만 지운다. `<for>` 재전개나 `innerHTML` 로 지운 노드와 그 하위 트리가 문서 수명 내내 남는다.
    고칠 방향: 전체 레이아웃에서 못 본 키를 지운다.
12. **문자열 안의 중괄호·주석 기호가 시트를 깬다** — 고침(F5, 2026-11-21). — 확인. `style/Stylesheet.java:502` `stripComments`, `:518` `matchingBrace` 가 따옴표를 건너뛰지 않는다. `content:"}"` 가 규칙을 일찍 닫고, `content:"/*"` 는 다음 `*/` 까지 지운다.
    고칠 방향: 두 함수 모두 따옴표 문자열(이스케이프 포함)을 건너뛴다.
13. **`%` 와 뷰포트·글꼴 단위를 섞은 `calc()` 가 `auto` 가 된다** — 고침(F10c, 2026-11-30)(em 은 그 요소의 font-size). — 확인. `layout/Size.java:115-124`, `CssMath.java:258`. `width: calc(100% - 2vw)`(`ch`, `ex`, `vmin`, `q` 도) 가 조용히 auto. 위키는 이 단위들을 적었다.
    고칠 방향: `Size.Calc` 에 뷰포트를 넘기고 CssMath 의 단위 표를 같이 쓴다. 더함(2026-11-20): `Size.Calc` 의 `em`/`rem` 은 8px 고정(`Size.java:120`)이라 `font-size` 와도 맞지 않는다. 환경을 넘기면 같이 고쳐진다.
14. **일부 미디어 범위 형식이 조용히 늘 거짓이다** — 고침(F10c, 2026-11-30). — 확인. `style/MediaQuery.java` `parseFeature` 가 연산자 왼쪽을 이름으로 본다. `(400px <= width)`, `(400px <= width <= 800px)` 는 이름이 `400px` 이 돼 경고 없이 거짓. `(width >= X)` 만 된다.
    고칠 방향: 값이 앞에 오는 형식과 양쪽 범위를 지원하거나 경고한다.

### 8.5 화면·HUD·입력

1. 크리에이티브 인벤토리 → 2.4 에 합쳤다.
2. **스크립트 `close()`/`resume()` 로 대체된 컨테이너를 닫으면 서버에 알리지 않는다** — 고침(F4, 2026-11-21). — 확인(서버 쪽 효과는 추정). 대체된 컨테이너 자신의 스크립트 말고도 두 경로가 있다. (1) HUD 문서의 스크립트는 바닐라 상자·화로가 열린 동안에도 붙어 있어 `game.resume()`(`GameModule.java:138-143`, `setScreen(null)`)이 닫기 패킷 없이 닫는다. (2) HUD 스크립트가 컨테이너 위에 `game.openScreen('packs:…')` 로 연 자식 화면(부모 = 컨테이너, `UiOpener.java:96-98`)의 `screen.close()`/`game.resume()`. 컨테이너의 `removed()` 는 이미 돌았고 `closeContainer()` 는 아무도 부르지 않아 클라이언트·서버 메뉴가 모두 상자로 남는다. 이때 `uiux:inventory` 도 상자 메뉴를 본다. `mc26/…/script/module/ScreenModule.java:152-156`, `GameModule.java:138` 이 `setScreen(null)` 만 불러 `removed()`(`menu.removed`)만 돈다. `AbstractContainerScreen.onClose()` → `player.closeContainer()` 를 건너뛰어 닫기 패킷이 안 가고, 서버의 `containerMenu` 는 상자 그대로다(뚜껑 열림). 그 뒤 인벤토리 클릭이 containerId 불일치로 무시될 수 있다. 플레이어 인벤토리 메뉴 쪽(커서·제작 칸)은 8.5-13 이고, 그 반환은 `containerMenu == inventoryMenu` 일 때만 돈다.
   고칠 방향: [계획](screen-replace-plan.md) 3.1 의 `ScreenClose.toGame` 을 세 호출 지점(`ScreenModule.java:155`, `GameModule.java:140`, `InventoryModule.java:223-224`)에 쓴다. 대체된 컨테이너는 Esc 와 같은 `onClose()`, 그 밖에 컨테이너가 열려 있으면 `player.closeContainer()`, 아니면 커서를 돌려놓고 `setScreen(null)` 이다. 우리 API 가 컨테이너 위에 연 바닐라 화면(일시정지 등)이 게임으로 닫히면 3.2 의 `ContainerGuard` 가 다음 틱 시작에 닫는다.
3. **옮긴 슬롯 위치가 공유 `player.inventoryMenu` 에 남는다** — 고침(F4, 2026-11-21). — 확인. `mc26/…/screen/UiContainerScreen.java:255` 가 `Slot.x/y` 를 바꾸고(자리 없는 슬롯은 -10000) `removed()` 에서 되돌리지 않는다. 나중에 바닐라 `InventoryScreen` 이 열리면(openVanilla, 불러오기 실패로 바닐라 유지, 대체 끄기, 팩 다시 읽기) 슬롯이 화면 밖이거나 엉뚱한 곳에 있다.
   고칠 방향: [계획](screen-replace-plan.md) 5.2. 처음 옮길 때 원래 값을 정적 `WeakHashMap` 에 적고 `removed()`·`vanilla-slots` 분기·예외 처리에서 되돌린다.
4. **처음 불러오기에 실패한 HUD 를 매 프레임 다시 불러온다** — 고침(F9, 2026-11-22). — 확인. `mc26/…/hud/HudManager.java:155` `DOCS.isEmpty()` 가 늘 참이라 `[hud] ids` 오타·파싱 오류·서버 팩 id 면 초당 약 60번 파일을 읽고 파싱하고 WARN 을 남기고 DiagnosticsHub 를 비웠다 다시 채운다.
   고칠 방향: "시도함" 표시를 두고 감시자가 알릴 때나 초기화 때만 다시 시도한다.
5. **다른 화면에 갔다 돌아온 `UiScreen` 은 핫리로드가 멈춘다** — 확인. 고침(F2b-b7, 2026-11-20). `UiScreen.java:262-264` `removed()` 가 감시자를 닫는데 감시자는 `init()`(처음 한 번만 불림)에서만 만든다. `uiux:screen.open` 자식이나 `UiErrorScreen` 에서 돌아오면 `watcher == null` 로 남는다.
   고칠 방향: `added()` 에서 다시 연 경우 감시자를 다시 시작한다. 바로잡음(2026-11-20): 원인은 `UiScreen.repositionElements`(215-219)가 `init()` 을 부르지 않게 재정의된 것이다. `UiContainerScreen` 은 `super.repositionElements` 를 불러 `init()` 이 다시 돌므로 [계획](screen-replace-plan.md) 6.2 의 "`init()` 에서 시작" 은 컨테이너 쪽에서만 맞다.
6. **컨테이너 화면의 바닐라 연결 입력칸에 글이 안 들어가고 E 가 화면을 닫는다** — 고침(F7, 2026-11-22). — 확인. `UiContainerScreen.java:537-555` 는 `mouseClicked` 만 `shadow.binding` 으로 보내고 `keyPressed`/`charTyped`/`mouseScrolled` 는 안 보낸다. `vanilla="kind:edit"` 로 이은 입력칸 등(모루는 1-1 A 로 바닐라에 남으므로 해당하지 않는다).
   고칠 방향: [계획](screen-replace-plan.md) 4.2·4.3. `UiScreen` 처리를 옮기는 것만으로는 부족하다. 키 순서 전체(연결 입력칸, 레시피 책 검색, 포커스 위젯, 포커스 없는 문서)와 포커스 풀기를 함께 정한다.
7. **대체된 컨테이너 화면은 핫리로드가 안 된다(위키는 된다고 함)** — 고침(F7, 2026-11-22). — 확인. `UiContainerScreen.java:57` `final UiDocument doc`, 감시자 없음. `Replacing-Vanilla-Screens.md` 의 "폴더 팩은 핫리로드되므로 열어 둔 채 고칠 수 있다" 와 다르다.
   고칠 방향: [계획](screen-replace-plan.md) 6.2. 같은 호스트에서 문서만 바꾼다(감시자는 `init()` 에서 시작, 그림자 화면 다시 붙이기, 슬롯 되돌리고 다시 놓기, 메뉴는 건드리지 않음).
8. **`openVanilla` 가 처음 한 번만 건너뛴다** — 고침(F4, 2026-11-21). — 확인. `ScreenReplacer.java:127` `BYPASS.remove(next)`. `openVanilla('minecraft:options')` → 비디오 설정 → 완료가 같은 Options 인스턴스로 `setScreen(lastScreen)` 하면 이번엔 가로채져 대체 UI 가 열린다.
   고칠 방향: 건너뛸 인스턴스를 약한 집합에 버려질 때까지 두고 가로챌 때 지우지 않는다.
9. **핫리로드 중 RuntimeException 이 게임을 튕긴다** — 추정(던지는 입력은 못 찾음). 고침(F2b-b7, 2026-11-20: 잡아서 오류로, 레이아웃 뒤 bind. 던지는 입력은 여전히 못 찾아 GameTest 는 8.5-5 만 본다). `UiScreen.java:306-324` `reload()` 는 IOException·UiParseException 만 잡고 `tick()` 에서 불린다. HudManager·ScreenReplacer 는 같은 경로에서 RuntimeException 도 잡는다. `bind(next)` 가 `layout` 전에 돌아, 던지면 스크립트·그림자 화면이 보이지 않을 문서에 붙은 채 남는다.
   고칠 방향: RuntimeException 도 `error` 로 받고, 레이아웃이 성공한 뒤에 bind 한다. 컨테이너 화면의 다시 불러오기([계획](screen-replace-plan.md) 6.2)도 같은 순서다(그 절을 2026-11-20 에 고쳤다).
10. **FFmpeg 내려받기가 멈추면 이번 실행에서는 다시 시도하지 않는다** — 고침(F9, 2026-11-22). — 추정. `core/…/media/NativeFfmpeg.java:422` `HttpRequest.timeout(30s)` 는 응답 헤더까지만 덮어, `ofInputStream` 본문 읽기가 멈추면 영원히 막힌다. `running` 이 참·상태가 DOWNLOADING 으로 남아 위키의 1→30분 재시도가 없다.
    고칠 방향: 본문 복사에 읽기 기한이나 감시를 두거나, 전체 시간 제한과 함께 `BodyHandlers.ofFile` 을 쓴다.
11. **컨테이너 화면에서 자식 화면을 열면 부모가 이미 정리된 채 남는다** — 고침(F4, 2026-11-21). — 추정. 대체된 컨테이너의 `screen.open` 말고도 HUD 스크립트의 `game.openScreen`/`openVanilla`(`GameModule.java:125-133`)는 바닐라 컨테이너가 열린 동안 그것을 부모로 둔다. 8.5-2 와 같이 고친다(낮음). `ScreenModule.java:162-166` → `UiOpener.openChild` 가 `UiContainerScreen` 을 부모로 두면, 자식을 열 때 `removed()`(`menu.removed`, 제작 칸 비우기 등)가 돌고, 자식을 닫으면 메뉴가 정리된 컨테이너를 다시 보인다.
    고칠 방향: [계획](screen-replace-plan.md) 2.2(돌아올 때 다시 대체하지 않음), 3.4(그사이 닫힌 컨테이너 부모로 돌아가지 않음), 3.2(우리 API 가 컨테이너 위에 연 화면이 게임으로 닫히면 컨테이너도 닫음). `open` 을 거절하는 안은 쓰지 않는다.

12. **타이틀 화면이 대체돼 있으면 `TitleScreen` 을 기다리는 시작 작업이 월드에 들어갈 때까지 돌지 않는다** — 고침(F4, 2026-11-21). — 확인. `TypesWriter.java:39`(타입 정의 쓰기), `GameBridge.java:51, 168`(브리지 'loaded' 상태), `BetterUiuxFabricClient.java:61`·`BetterUiuxNeoForgeClient.java:70`(개발용 자동 열기), `NeoSmoke.java:33`·`NeoMediaSmoke.java:39` 가 모두 `mc.gui.screen() instanceof TitleScreen` 을 본다(여섯 곳). 기본 팩이 `minecraft:title` 을 대체하면(`manifest.json:10`) 지금 화면은 `UiScreen` 이라 모두 기다리기만 한다. 브리지가 월드에 들어갈 때까지 열리지 않으므로 심각도 높음(2026-11-20).
    고칠 방향: "첫 화면이 떴다" 를 대체한 원래 id(`UiHostScreen.replacedScreenId() == "minecraft:title"`, 이미 있음)로도 판단하는 도우미를 하나 두고 모두 그것을 쓴다. `ScreenReplacer.last` 는 다음 `intercept` 가 덮어쓰므로 쓰지 않는다.
13. **팩 화면을 닫으면 플레이어 인벤토리 메뉴의 커서·2x2 제작 칸 아이템이 서버에 남는다** — 고침(F4, 2026-11-21). — 확인(코드 경로, 2026-11-20). `UiScreen.removed()`(249-266)는 메뉴를 건드리지 않고, `uiux:inventory.close()` 는 id 0 이면 `setScreen(null)` 만 부른다(`InventoryModule.java:221-226`). 서버는 닫기 패킷을 받을 때만 돌려놓으므로(`AbstractContainerMenu.removed`), `inventory.click(i, 0, 'pickup')` 뒤에 닫거나 아이템을 든 채 `InventoryScreen` 위에 팩 화면을 열면 아이템이 양쪽 커서에 남고, 접속을 끊거나 리스폰하면 바닥에 떨어진다.
    고칠 방향: [계획](screen-replace-plan.md) 8.7 의 1b(`ScreenClose.returnCursor`, 3.1). 화면이 스스로 게임으로 닫힐 때(부모 없는 Esc, `screen.close()`, `game.resume()`, `inventory.close()`. 부모로 돌아가는 Esc 에서는 하지 않는다) `containerMenu == inventoryMenu` 이고 커서·제작 칸이 비지 않았으면 `ServerboundContainerClosePacket(0)` + `inventoryMenu.removed(player)`. `LocalPlayer.closeContainer()` 는 부모 화면까지 닫으므로 쓰지 않고, 서버 닫기 패킷으로 닫힐 때는 보내지 않는다(늦게 간 닫기가 서버가 새로 연 메뉴를 닫는다).

아래 14-46 은 2026-11-20 컨테이너 대체 점검에서 새로 찾은 것이다. 재현·근거·테스트는 [계획](screen-replace-plan.md) 의 그 절에 있다.
14. **대체된 컨테이너 화면으로 돌아오면 다시 대체된다(겹친 호스트, 레시피 책·효과·스크립트 상태를 잃음)** — 고침(F4, 2026-11-21). — 확인. [계획](screen-replace-plan.md) 2.2.
15. **하위 클래스가 자기 입력·슬롯 처리를 가진 컨테이너 화면(마법 부여대, 석재 절단기, 베틀, 상인, 제작기, 모루)이 대체되면 조용히 고장 난다** — 확인. 고침(F2a-a5, 2026-11-20. 바닐라로 둠). [계획](screen-replace-plan.md) 2.3.
16. **슬롯 없는 `MenuAccess` 화면(독서대)이 살아 있는 메뉴 위의 일반 `UiScreen` 으로 대체된다** — 확인. 고침(F2a-a5, 2026-11-20. 바닐라로 둠). [계획](screen-replace-plan.md) 2.4.
17. **바닐라 메뉴용 모드 직속 화면이 팩의 상자·인벤토리 문서로 바뀐다** — 고침(F8, 2026-11-22). — 추정. [계획](screen-replace-plan.md) 2.5. 문서에 적힌 지금 동작이라 그대로 두고, 우리 `UiHostScreen` 빼기(2.2, 8.5-14)와 `VanillaScreens.java:15-16` javadoc 만 고친다(1-10 A).
18. **컨테이너 그림자 화면이 원래 화면의 `tick`·`added`·`removed`·`onClose` 를 돌리지 않는다(신호기, 대장장이 작업대, 크리에이티브 전환)** — 고침(F4, 2026-11-21). — 확인. [계획](screen-replace-plan.md) 3.3.
19. **`UiOpener` 의 파싱 오류·새 문서 분기가 부모를 빠뜨린다** — 고침(F4, 2026-11-21). — 확인. [계획](screen-replace-plan.md) 3.5.
20. **화면이 바뀐 뒤에도 `repositionElements` 가 돈다** — 고침(F4, 2026-11-21). — 추정. [계획](screen-replace-plan.md) 3.6.
21. **Fabric 에서 GUI 영역 밖 슬롯을 누르면 그 아이템이 버려지고, 패널 여백 클릭이 든 아이템을 떨어뜨린다** — 확인. 고침(F2a-a1·a6, 2026-11-20). [계획](screen-replace-plan.md) 4.1.
22. **슬롯·레시피 책·연결 위젯이 클릭을 받거나 화면을 떠나도 문서 포커스가 남는다** — 고침(F7, 2026-11-22). — 확인. [계획](screen-replace-plan.md) 4.3.
23. **컨테이너 화면에서 IME 조합(preedit)이 보이지 않는다** — 고침(F7, 2026-11-22). — 확인. [계획](screen-replace-plan.md) 4.4.
24. **문서 포인터 리스너나 바쁜 스크립트가 슬롯 밖 클릭을 모두 먹는다** — 고침(F7, 2026-11-22). — 확인. [계획](screen-replace-plan.md) 4.5.
25. **호스트에 붙은 모드 위젯 위의 UIML 요소가 클릭을 가져간다** — 고침(F7, 2026-11-22). — 확인. [계획](screen-replace-plan.md) 4.6.
26. **누른 채 화면을 떠나면 `docPressed` 가 남는다** — 고침(F4, 2026-11-21). — 추정. [계획](screen-replace-plan.md) 4.7.
27. **SDL 글 입력이 켜진 동안 Space 로 체크박스·토글이 두 번 바뀐다** — 고침(F7, 2026-11-22). — 추정. [계획](screen-replace-plan.md) 4.7.
28. **컨테이너 문서에 내레이터가 없다** — 고침(F7, 2026-11-22). — 확인. [계획](screen-replace-plan.md) 4.7.
29. **UIML 입력칸에 글을 치는 동안 Ctrl+B 가 내레이터를 바꾼다(`UiScreen` 도 같음)** — 추정. [계획](screen-replace-plan.md) 4.7.
30. **좁은 창에서 레시피 책을 열면 문서를 두 번 그리고, `use` 기본값(blur)이면 게임이 튕긴다(내장 문서는 `use="none"` 이라 괜찮음)** — 확인. 고침(F2a-a3, 2026-11-20). [계획](screen-replace-plan.md) 5.1.
31. **배치만 바뀌는 다시 배치(스크롤, `{binding}` 글, 언어, 늦은 그림 크기, 팝오버, 전이) 뒤 슬롯 자리가 낡는다** — 고침(F7, 2026-11-22). — 확인. [계획](screen-replace-plan.md) 5.3.
32. **변환·잘라내기·숨김·가림이 걸린 슬롯 요소도 바닐라 슬롯을 그대로 놓는다** — 고침(F7, 2026-11-22). — 확인. [계획](screen-replace-plan.md) 5.4.
33. **UIML 팝업·드롭다운·모달·팝오버·툴팁·토스트가 바닐라 아이템 아래에 그려지고 입력이 그것을 뚫는다** — 고침(F7, 2026-11-22). — 확인. [계획](screen-replace-plan.md) 5.5.
34. **컨테이너 화면에서 `use="vanilla"` 와 `vanilla-paint-layer="below"` 가 무시된다** — 고침(F7, 2026-11-22). — 확인. [계획](screen-replace-plan.md) 5.6.
35. **숨겼거나 놓이지 않은 `container-area` 요소가 GUI 원점을 (0,0) 으로 끈다** — 확인. 고침(F2a-a6, 간단한 검사. 5.4 가 들어가면 공유 보임 검사로 바꾼다). [계획](screen-replace-plan.md) 5.9.
36. **`<item-slot>`·`<item-grid>` 나 그 조상의 작성자 툴팁이 바닐라 아이템 툴팁과 함께 뜬다** — 고침(F7, 2026-11-22). — 확인. [계획](screen-replace-plan.md) 5.10.
37. **모든 컨테이너 화면을 꾸미는 모드 위젯이 두 번 붙는다** — 고침(F7, 2026-11-22). — 추정. [계획](screen-replace-plan.md) 5.11.
38. **슬롯 호버 판정마다 `vanillaSlots()`/`recipeBook()` 이 잠금 없이 트리 전체를 질의한다** — 고침(F7, 2026-11-22). — 확인. [계획](screen-replace-plan.md) 5.12.
39. **슬롯 옮기기가 final 필드 리플렉션 쓰기에 기대고, 앞으로의 JDK 가 막는다(JEP 500)** — 추정. [계획](screen-replace-plan.md) 5.13.
40. **레시피 뷰어(JEI/REI/EMI)의 클래스별 처리기가 `UiContainerScreen` 에 맞지 않는다** — 추정. [계획](screen-replace-plan.md) 5.14.
41. **대체된 인벤토리가 상태 효과를 두 번 그린다(HUD 효과 아이콘이 남음)** — 고침(F7, 2026-11-22). — 확인. [계획](screen-replace-plan.md) 5.15.
42. **NeoForge: 레시피 책 화면(내장 인벤토리·화로)에 `ScreenEvent.Render.Foreground` 가 게시되지 않는다** — 고침(F7, 2026-11-22). — 확인(모드 영향은 추정). [계획](screen-replace-plan.md) 5.15.
43. **`item-slot` 상자가 정확히 17px 이면 아이템과 틀이 1px 어긋난다** — 고침(F7, 2026-11-22). — 확인. [계획](screen-replace-plan.md) 5.15.
44. **`<player-model>` 이 HUD 에서 왼쪽 위를 보고, `scale` 에 상한이 없고, 변환을 따르지 않는다** — 고침(F8, 2026-11-22). — 확인. [계획](screen-replace-plan.md) 5.15.
45. **자유 배치 문서가 레시피 책 단추를 이으면 보이지 않는 책을 토글하고 "열림" 을 저장한다** — 고침(F7, 2026-11-22). — 추정. [계획](screen-replace-plan.md) 5.15.
46. **효과가 없는 `item-slot`/`item-grid`(1대1 문서, 메뉴 밖·중복 번호)에 진단이 없다** — 고침(F7, 2026-11-22). — 확인. [계획](screen-replace-plan.md) 5.16.

괜찮았던 것: McViewerPip 버퍼 닫기, McvWorld 스레드, FfmpegDecoder 열기·닫기, SHA·크기 검사, `.part` 임시 파일.

### 8.6 에디터·브리지·VS Code 확장

1. **문서(연결 파일 아님)를 코드 편집기로 연 동안 바깥에서 바뀌면 갱신되지 않고, 저장하면 조용히 덮어쓴다** — 고침(F6, 2026-11-22). — 확인. `core/…/edit/EditorController.java:1842-1849` `externalChanged()` 는 `code.ref() != null` 일 때만 코드 창을 갱신한다. 비주얼 세션은 디스크 글을 받아 `diskBase = disk` 가 되고, 코드 창의 Ctrl+S 가 낡은 글을 `saveDocFromCode` → `save()` 로 보내면 디스크와 `diskBase` 가 같아 검사를 통과한다. VS Code 에서 고친 것이 경고 없이 사라진다.
   고칠 방향: 문서도 `code.externalChanged(disk)` 를 부르거나, 코드 창을 연 때의 디스크 글과 비교한다.
2. **실패한 편집을 다시 실행(redo)하면 깨진 XML 이 돌아오고 저장된다** — 고침(F6, 2026-11-22). — 확인. `EditorController.java:771-774` `applyEdit` 가 `reload()` 실패 시 `session.undo()` 로 깨진 글을 redo 스택에 넣는다. Ctrl+Y 가 그 글을 세션 글로 만들고, `reload()` 실패는 무시된 채 상태는 "다시 실행" 이다. 저장하면 잘못된 문서가 쓰인다.
   고칠 방향: 되돌린 뒤 `session.clearRedo()`, `redo()`/`undo()` 에서 `reload()` 결과를 본다. 더함(2026-11-20): `saveDocFromCode`(1962-1965)에도 같은 패턴이 있다.
3. **브리지 방송이 게임을 멈출 수 있다** — 고침(F3, 2026-11-20). — 확인. `core/…/bridge/BridgeServer.java` `broadcast()`(81-85)와 `Client.send`(215-221)가 클라이언트 틱(렌더) 스레드와 스크립트 스레드(`console`)에서 소켓마다 동기로 쓴다(시간 제한 없음). VS Code 가 읽기를 멈추면(확장 호스트가 중단점에 걸림 등) 스크립트가 로그를 많이 남길 때 송신 버퍼가 차서 렌더 스레드가 막힌다.
   고칠 방향: 클라이언트별 상한 있는 송신 큐와 쓰기 스레드, 넘치면 연결을 끊는다.
4. **바깥 스타일시트 편집의 되돌리기/다시 실행이 그 뒤의 바깥 편집을 덮어쓴다** — 고침(F6, 2026-11-22). — 확인. `EditorController.java:1767-1771, 1793-1796`(`writeExt` 204-206). 게임에서 연결된 `.uicss` 속성을 바꾸고 VS Code 에서 같은 파일을 고친 뒤 게임에서 Ctrl+Z 하면 옛 `before` 로 파일 전체를 다시 쓴다.
   고칠 방향: 쓰기 전에 디스크 글을 `e.after()`(undo) / `e.before()`(redo) 와 비교해 다르면 거절하거나 묻는다.
5. **화면마다 임시 저장 파일 이름이 겹친다** — 고침(F6, 2026-11-22). — 확인. `mc26/…/editor/EditorBackend.java:56-58` 이 `[A-Za-z0-9_.-]` 밖의 글자를 모두 `_` 로 바꿔 `packs:p/a b` 와 `packs:p/a_b`, `packs:p/sub/x` 와 `packs:p/sub_x` 가 한 파일을 쓴다. 두 번째 화면을 열면 첫 화면 글을 복구하라고 묻고, 받으면 문서가 바뀐다.
   고칠 방향: id 해시나 되돌릴 수 있는 이스케이프(`_xx` 16진)를 쓴다.
6. **대기 중인 `link` 요청이 그 연결의 다른 요청을 모두 막는다** — 고침(F3, 2026-11-20). — 확인. `BridgeServer.java:135-151` 은 요청을 하나씩 처리하고 `GameBridge.java:318` 은 최대 120초 기다리는데, 확장은 기본 15초(`vscode/bridgeClient.js:177`)에 시간 초과한다. 확인 창이 떠 있는 동안 `dom`, `state`, `highlight`, `open` 이 실패하고 트리 보기가 빈다.
   고칠 방향: `link` 를 비동기로 처리해 답이 오면 응답하거나, 요청마다 스레드를 쓴다.
7. **확장: 소켓 오류가 듣는 쪽 없는 `'error'` 이벤트로 나가 예외가 된다** — 고침(F9, 2026-11-22). — 확인. `vscode/bridgeClient.js:158-162`, `vscode/live.js:84-116`(`c.on('error')` 없음). Windows 에서 게임을 강제로 끄면 ECONNRESET, 낡은 포트면 ECONNREFUSED 로 확장 호스트에 잡히지 않는 예외가 난다.
   고칠 방향: `connect()` 에서 `'error'` 를 듣거나 `listenerCount('error') > 0` 일 때만 낸다.
8. **큰 `lang` 응답이 확장의 줄 길이 상한을 넘어 재연결을 반복한다** — 고침(F9, 2026-11-22). — 추정. `bridgeClient.js:126` `MAX_LINE` 4,000,000, `GameBridge.java:224-233` 은 지금 언어 표와 en_us 표 전체를 한 줄로 보낸다. 큰 모드팩·영어 아닌 언어면 넘을 수 있고, 끊고 2초 뒤 다시 붙어 또 `lang` 을 묻는다.
   고칠 방향: 응답 상한을 올리거나 없애고, `lang` 을 나눠 보내거나 파일 경로로 넘긴다. 더함(2026-11-20): 확장은 줄 하나가 아니라 쌓인 버퍼 전체 길이를 `MAX_LINE` 과 비교한다. 이것도 고친다.
9. **인증 전 연결 수에 상한이 없고 끝없이 붙잡아 둘 수 있다** — 고침(F3, 2026-11-20). — 확인. `BridgeServer.java:110-116, 123, 165-171` `MAX_CLIENTS` 는 인증된 것만 세고, 인증 전 소켓마다 스레드를 만든다. `SO_TIMEOUT` 은 읽기마다라 5초 안에 한 바이트씩 보내면 1M 글자까지 버틴다. 로컬 프로세스가 스레드를 고갈시킬 수 있다.
   고칠 방향: 대기 소켓도 세고, hello 전체 기한과 hello 줄 상한(몇 KB)을 둔다.
10. **저장소 경로에 공백이 있으면 Windows 에서 `npm run types` 가 실패한다** — 고침(F10b, 2026-11-30: 저장소 루트에서 cmd.exe 에 `.\gradlew.bat` 로). — 확인. `vscode/scripts/types.js:20-21` `spawnSync(gradle, …, { shell: true })` 가 `gradlew.bat` 경로를 따옴표 없이 cmd.exe 에 넘긴다.
    고칠 방향: 경로를 따옴표로 감싸거나 `cmd.exe /c` + `windowsVerbatimArguments`. cwd 가 저장소 루트이므로 상대 이름으로 불러도 된다.
11. **토큰이 든 발견 파일이 POSIX 에서 잠깐 누구나 읽을 수 있다** — 고침(F3, 2026-11-20). — 확인(낮음). `core/…/bridge/BridgeDiscovery.java:48-49` 임시 파일을 umask 기본(흔히 644)으로 쓰고 나서 600 으로 바꾼다. Windows 는 홈 폴더 ACL 을 따른다.
    고칠 방향: `PosixFilePermissions` 속성을 주어 만든 뒤 쓴다. 바로잡음(2026-11-20): 임시 파일을 쓰기 전에 폴더를 700 으로 바꾸므로, 남이 읽을 수 있는 것은 폴더 권한 설정이 실패했을 때뿐이다.
12. **게임 상태를 렌더 스레드 밖에서 읽는다** — 고침(F4, 2026-11-21). — 확인(실제 영향은 추정). hello 응답의 `GameBridge.state()`(`mc.gui.screen()`, `uiId()`)와 `types`(`TypesWriter.generate` 가 `UiPacks.all()`·ResourceManager 순회)가 연결 스레드에서 돌아 `applyLinked`·리소스 다시 읽기와 경쟁한다.
    고칠 방향: 둘 다 `onMain` 으로 감싼다.
13. **코드 편집기가 파일을 연 때의 줄바꿈 방식을 계속 쓴다** — 고침(F6, 2026-11-22). — 확인. `core/…/edit/CodeText.java:38, 50, 320-321` `crlf` 가 final 이라, LF 로 연 파일이 바깥에서 CRLF 로 바뀌어 다시 읽혀도 저장하면 모두 LF 가 된다(반대도). 섞인 파일은 저장 때 모두 CRLF 가 된다.
    고칠 방향: `reloadFrom` 에서 다시 판단하고, 손대지 않은 줄은 원래 줄바꿈을 유지한다.
14. **팩 쓰기가 읽기의 심볼릭 링크 검사를 건너뛴다** — 고침(F3, 2026-11-20). — 확인(낮음). `core/…/doc/source/PackSource.java:168-172` `write()` 는 경로를 바로 풀고, 읽기(`target()` 64-77)는 실제 위치가 팩 밖이면 거절한다. 팩 안 하위 폴더가 다른 곳을 가리키는 링크·정션이면 에디터의 `writeFile` 이 그곳에 쓴다.
    고칠 방향: `write()` 에서도 부모 폴더에 실제 경로 검사를 한다.
15. **문서 편집이 200번을 넘으면 되돌리기 기록이 어긋난다** — 고침(F6, 2026-11-22). — 확인. `EditSession.java:12, 129` 는 200단계만 두고 `EditorController.java:161` `hist` 는 상한이 없다. 바깥 스타일시트 편집 뒤 문서 편집을 200번 넘게 하면 `hist.peek()` 이 `false` 인 채 세션 단계가 떨어져, 스타일시트 편집을 되돌릴 수 없고 `canUndoAny()` 가 거짓이다.
    고칠 방향: 세션과 함께 `hist` 를 자르거나 `EditSession` 에 버릴 때 알림을 둔다.
16. **대체된 컨테이너 화면이 `UiApi.current()`, VS Code 브리지, `/uiux screens` 에 보이지 않는다** — 고침(F4, 2026-11-21). — 확인(2026-11-20). [계획](screen-replace-plan.md) 6.1.
17. **컨테이너 화면의 개발 오류 패널: 아이템·효과 툴팁이 위에 그려지고, 호버가 남고, 파일:줄 링크가 동작하지 않는다** — 고침(F7, 2026-11-22). — 확인(2026-11-20). [계획](screen-replace-plan.md) 6.3.

괜찮았던 것: 브리지는 루프백에만 묶이고 루프백 아닌 연결을 거절하며, 24바이트 무작위 토큰을 상수 시간으로 비교하고, 브라우저의 HTTP/WebSocket 요청은 첫 줄에서 끊는다(DNS 리바인딩·CSRF 해당 없음). 팩·폴더 쓰기는 경로 조각을 검사하고, 외부 편집기 실행은 cmd.exe 를 거치지 않는다.

### 8.7 미디어 재생·텍스처

경로에서 `render/…` 는 `mc26/…/render/` 이다.

1. **팩 본 문서의 `<audio>`/`<video>` 상대 `src` 가 동작하지 않는다** — 고침(F5, 2026-11-21). — 확인. `PackAssets.java:13, 64-71` 은 본 문서 속성을 계산된 스타일에서만 바꾸고 트리는 그대로 둔다. `render/MediaPlayers.java:151,157,196` `scan()` 은 날것의 `n.attr("src")`("assets/bgm.ogg")를 읽어 `MediaSources.resolve` 가 지원하지 않는 주소로 거절한다. 팩 화면의 `<audio>` 는 재생되지 않는다. `<video>` 는 그리기(`UiPainter.java:571,641`)가 바뀐 `uipack://…` 를 넘겨 `ensure()` 가 다른 `src` 로 보고 플레이어를 다시 만들고, 다음 scan 이 되돌려 250ms 마다 다시 만든다. 상대 `poster` 는 아예 바뀌지 않아(`rewriteAttr` 는 `src`·`style`·`url(` 만) 없는 텍스처로 그려진다. 데모·GameTest 는 `file:` 만 쓴다.
   고칠 방향(바로잡음 2026-11-20): 그리는 쪽과 `MediaPlayers.scan` 이 함께 쓰는 문서 자산 주소 변환 함수를 `UiDocument` 에 둔다. `rewriteAttr` 에 `poster` 를 더하는 것으로는 부족하다. `UiPainter.java:571` 이 계산된 스타일이 아니라 `node.attr("poster")` 를 바로 읽기 때문이다. include 조각은 `PackAssets.absolutize` 가 이미 트리를 바꿔 괜찮고, 본 문서만 해당한다.
2. **끝난 소리가 전역 소리 칸 4개 중 하나를 계속 차지한다** — 고침(F5, 2026-11-21). — 확인. `render/MediaPlayer.java:229-238, 365, 372, 382` `SOUNDS` 는 `stopSound()` 에서만 준다. 반복 없는 소리가 저절로 끝나도 센 채로 남아, 한 번 재생하고 끝나는 `<audio>` 4개가 끝까지 돌면(HUD 문서는 닫히지 않음) 모든 문서의 다른 요소가 365행에서 돌아가 소리가 나지 않는다.
   고칠 방향(바로잡음 2026-11-20): 엔진이 그 소리를 더 이상 활성으로 보지 않을 때 칸을 푼다. 끝나자마자 `stopSound()` 하면 엔진이 미리 채운 마지막 버퍼(최대 4초)가 잘린다.
3. **뒤로 탐색하면 건너뛴 길이만큼 그림이 멈춘다** — 고침(F9, 2026-11-22). — 확인. `MediaPlayer.java:301, 348, 265` 해독 스레드는 큐가 차서 대개 `frames.offer(t, 50ms)` 에서 기다리는데, `requestVideoSeek` 의 `frames.clear()` 가 그 offer 를 깨워 탐색 전 프레임이 비운 뒤에 들어간다. `texture()` 는 맨 앞 프레임 시간이 재생 위치 이하일 때만 꺼내므로, Home·← 뒤 그 옛 프레임이 큐를 막아 시계가 옛 위치에 닿을 때까지 그림이 멈추고 소리는 새 위치에서 난다. 일시 정지 중에도 같다.
   고칠 방향: `Timed` 에 탐색 세대를 붙여 `texture()` 에서 낡은 것을 버린다.
4. **`ExternalVideos` 가 다시 연 영상에도 처음 `Info` 를 쓴다** — 고침(F5, 2026-11-21). — 확인. `render/ExternalVideos.java:183, 107, 115` 2.5초 쉬었다 다시 열 때 지금 고른 해독기로 열지만 `e.info` 는 그대로다. 두 해독기의 출력 크기가 달라(1280×720 이 순수 Java 는 640×360, FFmpeg 는 960×540) 그 사이 FFmpeg 내려받기가 끝나면 큰 프레임이 640×360 텍스처에 쓰여 그림이 비틀린다. 프레임이 더 작으면(파일 교체) `upload()` 가 프레임마다 ArrayIndexOutOfBounds 를 던져 문서 그리기가 중단된다.
   고칠 방향: `Timed` 에 프레임 크기를 실어 바뀌면 텍스처를 다시 만든다.
5. **재생·탐색·음소거 해제마다 소리가 늦게 시작해 영상보다 뒤처진다** — 고침(F10a, 2026-11-30: 해독기를 연 순간의 시계 위치로 탐색하고, 탐색에 걸린 만큼 해독해 버린다). — 확인(지연 크기는 추정). `MediaPlayer.java:367`, `render/MediaSoundInstance.java:99-104, 133-139` 시작 위치를 소리 객체를 만들 때 정하고, 해독기 열기·탐색·처음 4초 버퍼링은 나중에 다른 스레드에서 하는 동안 시계와 영상은 계속 간다. FFmpeg 는 약 0.1초, 처음부터 해독해 탐색하는 순수 Java 는 몇 초 늦을 수 있다.
   고칠 방향: `open()` 에서 그 순간의 시계 위치로 탐색한다.
6. **소리 다시 시작이 해독기를 끝없이 열고, 취소된 열기도 계속 돈다** — 고침(F10a, 2026-11-30: 열기 실행기 스레드 두 개, 줄 선 열기는 취소됐으면 열지 않고, 연 뒤·멈출 때 실행기에서 닫는다. GT `Media` 탐색 40번 뒤 열린 해독기 1개). — 확인(누수는 추정). `MediaSoundInstance.java:36-40, 133-138`, `core/…/media/JavaDecoders.java:45, 133` 탐색·음소거 전환·재개마다 상한 없는 캐시 스레드 풀에서 새 스트림을 열고, `cancelled` 는 `open()` 첫머리에서만 본다. ←/→ 를 누르고 있으면 수십 개가 동시에 열리고, 순수 Java 는 각각 파일 전체(최대 128MB)를 읽어 처음부터 해독해 메모리가 치솟는다. 스트림이 붙기 전에 엔진이 멈춘 채널을 놓으면 `close()` 가 안 불려 FFmpeg grabber·파일 핸들이 샐 수 있다.
   고칠 방향: 상한 있는 열기 실행기를 쓰고, 연 뒤 `cancelled` 를 다시 봐서 그때 스트림을 닫는다.
7. **영상 해독이 실패하면 프레임마다 새 스레드를 띄운다** — 고침(F9, 2026-11-22). — 확인(계기는 추정). `MediaPlayer.java:247, 262, 305-316, 351` `videoLoop` 가 실패해도 상태는 READY 이고 실패를 기록하지 않아, `frame()`·`texture()` 가 프레임마다(초당 약 60번) 새 스레드로 해독기를 열고(순수 Java 는 파일 전체 읽기) WARN 을 남긴다. 계기: 중간의 JCodec 예외(재시작이 같은 곳으로 탐색), 파일 교체·삭제(`MediaSources.trim` 이 쓰는 중인 캐시 파일을 지우는 경우 포함).
   고칠 방향: 간격을 늘려 다시 시도하고, 연달아 N 번 실패하면 FAILED 로 둔다.
8. **게임 일시 정지 때 HUD 미디어가 어긋나고 볼륨 변경이 무시된다** — 고침(F10a, 2026-11-30: 게임이 그 범주를 멈춘 동안 시계를 세우고(재생 상태는 그대로), 볼륨은 `refreshCategoryVolume` 으로 채널에 바로 넣는다. 손 확인은 R 관문에서). — 확인. 바닐라 `Minecraft.runTick` 의 `pauseAllExcept(MUSIC, UI)` 는 다른 범주(`category="ambient"` 등)의 소리를 멈추지만 `MediaClock` 은 벽시계 시간이라 시계와 영상은 계속 간다. 재개하면 소리는 멈춘 곳부터 이어져 영원히 뒤처지고 `ended` 가 일찍 온다. 일시 정지 중(바닐라 일시 정지·옵션 화면을 대체한 경우 포함)에는 `MediaSoundInstance.java:83-86` `tick()` 이 불리지 않아 스크롤·`volume` 변경이 적용되지 않는다(0 으로 내려도 들린다).
   고칠 방향: 엔진이 그 범주를 멈추면 시계도 멈추거나, 재개 때 소리를 다시 시작한다.
9. **실패한 불러오기를 다시 시도하지 않는다** — 고침(F5, 2026-11-21). — 확인. `render/ExternalVideos.java:99, 122` 실패 항목은 5초 동안 안 그려져야 다시 시도하는데 `texture()` 가 매 프레임 `lastUse` 를 갱신하고, "FFmpeg 준비됨"(`MediaNatives.java:32`)은 `MediaSources` 의 실패만 지운다. 첫 실행 내려받기 중 실패한 배경 `url(x.webm)` 은 화면에 있는 동안 계속 빈다. `render/ExternalImages.java:138-143, 224-232` 의 https 항목은 stamp 가 0 이라 늘 현재 값과 같아, 실패한 https 이미지(시간 초과, 고정 안 됨, `remote = "off"`)는 다시 받지 않는다. 위키와 달리 `[media] remote` 변경이 바로 적용되지 않는다.
   고칠 방향: 실패 항목을 타이머로, 그리고 FFmpeg 가 준비될 때 다시 시도한다.
10. **한 화면이 상한보다 많이 쓰면 이미지·영상 캐시가 쫓아내기를 반복한다** — 고침(F5, 2026-11-21). — 확인. `ExternalImages.java:187-198`, `ExternalVideos.java:132-146` 이 같은 프레임에 그리는 항목도 쫓아낸다. 한 화면에 이미지 32개 초과나 3200만 픽셀·프레임 초과(최대 크기 GIF 3개)면 쫓아내기·해독이 끝없이 돌아 깜빡이거나 안 보인다. `ExternalVideos` 는(영상 6개 초과) 쫓겨난 항목의 스레드를 `activeCount()` 가 세지 않아 `MAX_ACTIVE` 보다 많은 해독기가 돈다.
    고칠 방향: 이번 프레임에 쓴 항목은 쫓아내지 않고, 해독 스레드는 전역으로 센다.

### 8.9 수정 중 찾은 것 (2026-11-20, F2b 리뷰)

F2b 를 고치며 리뷰가 찾은 것 가운데 이번에 고치지 않은 것. 대부분 일부러 만든 문서가 필요한 느려짐이다.

1. **중첩 grid 의 레이아웃이 깊이마다 몇 배로 느려진다** — 확인(리뷰 측정). `LayoutEngine` 의 `prefW`/`prefH` 가 캐시되지 않아 grid 안의 grid 는 단계마다 `gridPlan` 을 약 4배 더 부르고, 배치 작업 예산(`MAX_GRID_WORK`)은 `gridPlan` 호출마다 새로 잡힌다. 글자 하나만 든 `<grid>` 사슬도 깊이에 따라 지수로 느려진다. 서버 화면 하나로 레이아웃이 멈출 수 있다.
   고칠 방향: 레이아웃 한 번 동안 상자별 선호 크기를 캐시하고, 배치 예산을 레이아웃 한 번에 하나로 둔다.
2. **형제가 아주 많은 파일의 파싱이 제곱 시간이다** — 확인(리뷰 측정). `UiNode.insertBefore`/`append` 가 `indexOf` 와 요소 번호 다시 세기로 호출마다 O(자식 수)라, `<label/>` 10만 개(약 1.7MB)를 파싱하는 데 약 53초 걸렸다. include 없이 서버 화면 하나로 클라이언트가 멈춘다.
   고칠 방향: 끝에 붙이는 경로를 O(1) 로, 요소 번호는 필요할 때 한 번에 센다.
3. **문장 수 한도를 다시 실행 중에만 넘는 소스는 호출마다 다시 실행된다** — 확인(리뷰 측정). `GraalScriptRuntime` 은 그 경우 다음 호출에서 또 다시 만든다. 앞 소스의 최상위 부수 효과(요소 추가 등)가 그때마다 반복돼 화면을 닫을 때까지 DOM 이 는다.
   고칠 방향: 다시 만들기를 한 번(또는 N 번)으로 제한하고 넘으면 문서의 스크립트를 멈춘 것으로 표시한다.
4. **타이머로만 움직이는 문서는 타이머 호출이 한도를 넘으면 다시 깨어나지 않는다** — 확인(코드 경로, 예전부터). `ScriptHost` 가 `timers` 호출이 한도로 실패하면 `scheduleWake(-1)` 로 깨우기를 멈춘다. 다른 이벤트가 없으면 남은 타이머가 영원히 돌지 않는다.
   고칠 방향: 실패한 뒤에도 남은 타이머의 다음 시각으로 깨운다.
5. **`var()` 의 문제를 lint 가 알리지 않는다** — 확인. 순환, 정의 없는 변수, 32단계 넘는 사슬, 8겹 넘는 대체값, 레이아웃 한 번의 치환 예산(약 4M 글자)을 넘어 무효가 된 값에 진단이 없다. 이름의 대소문자만 다른 `var(--x)` 도 알려 줄 만하다.
6. **작은 것**: slot 으로 준 include 의 `slot="이름"` 이 받는 쪽에 그 이름의 slot 이 없으면 펼친 요소에 남아 검사기가 그 요소를 탓한다. include 한 파일에서 깊이 상한을 넘으면 오류에 코드 틀이 없다(파일·줄은 있다).
7. **`ScriptHostThreadingTest.renderThreadPaintsWhileTheScriptWritesWithoutErrors` 가 이 컴퓨터에서 늘 25초 시간 초과로 실패한다** — 확인. 세션 시작 커밋(30ba303)에서도 같다(코드 변경과 무관). 에이전트 작업 폴더에서는 통과한 적이 있어 실행 환경·순서에 따라 다르다. 시험이 렌더 스레드 흉내(그리기·스크롤)와 스크립트 스레드를 20초 동안 겨루게 해서 느린 기계에서 끝나지 않는 것으로 보인다.
   고칠 방향: 횟수를 줄이거나 끝나는 조건을 시간 대신 작업 수로 둔다.

### 8.10 F3 리뷰에서 남은 것 (2026-11-20)

F3(보안)를 고치며 리뷰가 찾았지만 이번에 고치지 않은 것.

1. **화면 대체: 내장 팩에도 `[scripting] modules` 필터가 걸린다** — 고침(F11f, 2026-12-06: 모드 jar 의 better_uiux: 내장 문서는 모든 모듈 허용, `ScriptBridge`). — 확인(코드 경로). 사용자가 modules 를 좁히면 `title.uijs`(uiux:game, uiux:text)나 목록 스크립트(uiux:screen)의 require 가 실패해 화면이 빈 채 열린다. [계획](screen-replace-plan.md) 7-5 의 둘째 줄. 고칠 방향: 모드 jar 팩에는 그 모듈들을 늘 허용하거나, require 가 실패하면 대체를 포기한다.
2. **컴포넌트의 `<script>` 가 다른 팩(서버가 보낸 같은 id 의 팩)에서 올 수 있다** — 고침(F11f, 2026-12-06: `PackSource.resolve` 가 로컬 팩에서 서버 팩으로 건너가지 않는다). — 추정. [계획](screen-replace-plan.md) 7-5 의 셋째 줄. 신뢰 검사가 `<script>` 노드의 출처 팩 종류를 보게 한다.
3. **문서 자신의 style 바인딩에 데이터로 `url()` 을 넣을 수 있다** — 고침(F11f, 2026-12-06: 스크립트 데이터가 있는 문서는 바인딩 값도 `safeStyleValue` 를 지나야 한다, 아니면 경고하고 쓰지 않는다). — 확인. 스크립트가 `dataSet` 으로 쓴 값이 작성자의 `style:background-image="{bg}"` 로 들어가면 `url(file:…)` 이 그대로 쓰인다(`;` 로 선언을 더하는 것은 막았다). 작성자가 묶은 속성이라 남겼다. 막으려면 스크립트가 있는 문서의 바인딩 값에도 이미지 주소 검사를 한다.
4. **서버 쪽 `ServerSync` 의 정적 `server` 필드를 비우지 않는다** — 고침(F11f, 2026-12-06: 서버가 멈추면 `ServerSync.onServerStopped` 가 서버와 세션을 놓는다, 두 로더). — 확인(리뷰). 싱글플레이 월드를 나가도 멈춘 내장 서버가 다음 월드까지 잡혀 있다(메모리). 서버가 멈출 때 비운다.
5. **서버의 `openUis` 는 다른 화면을 열어도 앞 화면 id 를 지우지 않는다** — 고침(F11f, 2026-12-06: 다른 화면은 클라이언트가 `removed()` 에서 닫힘을 알린다. 남은 버그는 같은 id 로 다시 열 때 옛 화면의 닫힘이 새 화면을 지우던 것: 그 닫힘을 센다). — 확인(예전부터). 동작을 `uiIds` 로 묶어도 앞 화면이 "열림" 으로 남아 있으면 받는다.
6. **번들 요청이 resync 뒤 새 매니페스트로 처리되는 경쟁** — 고침(F11f, 2026-12-06: 서버는 바뀌기 전 목록의 경로 요청을 위반으로 세지 않고, 클라이언트는 지금 목록에서 요청하지 않은 파일의 조각을 버린다. 프로토콜은 그대로, 테스트 2개). — 확인(리뷰, 예전부터). 옛 매니페스트로 보낸 need 가 resync 뒤에 오면 새 내용으로 보내고, 클라이언트 캐시에 이미 새 파일이 있으면 해시가 어긋난다. 테스트도 없다.
7. **브리지: 느린 요청(link) 스레드가 연결이 끊겨도 최대 120초 남고, 같은 연결의 link 두 개가 확인 창을 겹쳐 띄운다** — 고침(F11f, 2026-12-06: 연결이 끊기면 브리지가 그 연결의 오래 걸리는 요청을 인터럽트해 확인 창을 닫고, 확인 창은 한 번에 하나(`GameBridge.LINK_LOCK`). POSIX 권한 테스트가 Windows 에서 건너뛰는 것은 그대로). — 확인(리뷰). 끊길 때 대기를 취소하고, 확인 창이 떠 있으면 다음 link 는 기다리게 한다. POSIX 권한 테스트는 Windows 에서 건너뛰어 "600 으로 만든다" 를 고정하지 못한다.
8. **`UiActions.unregister(String)` 이 `unregister(String, handler)` 로 바뀌었다** — 일부 고침(F11f, 2026-12-06: GT `UiPacks` 가 서버 화면을 열 때와 다시 읽을 때 문서의 `isServerUi()` 를 본다. `unregister` 시그니처는 그대로). — 확인. 첫 릴리스 전이라 그대로 두었다(옛 시그니처로 컴파일된 모드는 NoSuchMethodError). 백엔드가 서버 화면 문서에 `markServerUi()` 를 붙이는 세 경로(ClientSync 열기, `UiScreen.bind`, 핫리로드)는 테스트가 없다.
9. **작은 것**: 정함(F11f, 2026-12-06: `"say \" #hi\""` 의 읽기와 겹쳐 가릴 수 없다. 위키 Configuration 에 경로는 `/` 로 쓰라고 적었다). — 닫는 따옴표 바로 앞이 `\` 인 설정 값(`"D:\packs\"`) 뒤 주석에 따옴표가 홀수 개면 값이 그 따옴표까지 이어진다.
10. **미디어 캐시 파일을 Windows 에서 "다른 프로세스가 사용 중" 으로 못 여는 때가 있다** — 고침(F11f, 2026-12-06: 캐시 폴더의 확인·쓰기·옮기기를 한 번에 하나씩 해, 같은 내용을 함께 푼 두 재생기가 막 연 파일 위로 옮기지 않는다, `MediaSources.cache`). — 확인(한 번 재현). 2026-11-20 전체 GameTest 에서 `MediaClientGameTest` 의 데모 재생기 넷 중 하나가 `cache/media/<해시>.mp4` 를 열지 못해 FAILED 였고, 혼자 다시 돌리면 통과했다. 같은 캐시 파일을 내려받기·다른 재생기가 잡고 있는 동안 여는 경쟁으로 보인다(F3 변경과 무관한 미디어 코드).
   고칠 방향: 캐시 파일을 공유 읽기로 열고, 쓰기는 임시 파일에 한 뒤 옮기며, 열기가 공유 위반이면 잠깐 뒤 다시 시도한다.

### 8.11 F4 리뷰에서 남은 것 (2026-11-21)

F4(컨테이너 돌아오기·닫기)를 고치며 리뷰가 찾았지만 이번에 고치지 않은 것.

1. **누른 채 화면을 떠나면 문서 자신의 누름 상태가 남는다** — 고침(F11f, 2026-12-06: `UiDocument.cancelPress()` 가 누름 상태를 지우고 `pointercancel` 을 보낸다. 두 호스트의 `removed()` 가 부른다). — 확인(리뷰). 호스트의 `docPressed` 는 이제 지우지만 `UiDocument` 의 `pressNode`·`pressButton`·`pressWidget`·`buttonsDown`·`popupDrag` 는 `doMouseReleased` 에서만 지워진다. 돌아온 뒤 그 누름의 `pointerup` 이 오지 않는다. 고칠 방향: 코어에 누름 취소(`pointercancel`) 진입점을 두고 호스트의 `added()`/`removed()` 가 부른다.
2. **`UiScreen.closeLikeOriginal` 은 원래 화면의 `onClose` 뒤 `mc.gui.screen() == null` 일 때만 커서를 돌려놓는다** — 고침(F11f, 2026-12-06: 미루지 않은 `setScreen(null)` 을 `ScreenClose.wentToGame` 로 적어 그 안에서 다른 화면이 열려도 돌려놓는다). — 확인(리뷰). 그 `setScreen(null)` 안에서 다른 모드의 닫기 리스너가 새 화면을 열면 커서·2x2 칸 아이템이 서버에 남는다. 계획 3.1 은 앞에서 부르라고 했지만 원래 화면이 어디로 갈지 미리 알 수 없어 뒤로 옮겼다.
3. **NeoForge 화면 층**: 다른 모드가 팩 화면을 층으로 올린 채 부모 없이 Esc 로 닫으면 아래 컨테이너도 서버에서 닫힌다(계획 3.1 의 남는 위험, 위키 Known-Limitations 에 적음). NeoForge 에서 `ContainerGuard` 의 `ClientTickEvent.Pre`, 화면 층 아래의 `repositionElements` 는 실행해 보지 않았다(R1).
4. **`UiOpener` 의 새 문서(NewDocs) 분기는 GameTest 가 없다** — 고침(F11f, 2026-12-06: GT `ScreenClose.unsavedNewDocumentOpensAsChild`). — 파싱 오류 분기만 시험한다.
5. **슬롯 자리 되돌리기의 틈** — 고침(F11f, 2026-12-06: (a) `HOME` 을 동일성으로 찾는 약한 지도(`SlotHomes`)로. (b) 배치가 매 프레임 실제 `Slot.x/y` 와 비교하므로(5.0) 새 호스트가 다음 프레임에 다시 놓는다). — 확인(리뷰). (a) `HOME` 은 `WeakHashMap` 이라 `equals` 를 값으로 재정의한 모드 `Slot` 은 다른 메뉴의 슬롯과 자리를 나눌 수 있다. (b) 더 새 호스트가 같은 메뉴에 놓은 뒤 옛 호스트(NeoForge 고아 호스트 등)가 닫히면 새 배치를 다음 배치 변경까지 되돌린다. 계획 5.0·5.3(실제 값 비교)이 닫는다.
6. **모드 원래 화면의 `onClose` 로 넘기면 호스트의 번들 호버 되돌리기(`onStopHovering`)가 돌지 않는다**, 그리고 `onClose` 를 찾다 `LinkageError` 가 나면 그 클래스가 재정의하지 않은 것으로 본다 — 고침(F11f, 2026-12-06: 넘기기 전에 호스트가 번들 호버를 되돌린다(`stopHovering`), `onClose` 를 찾다 `LinkageError` 가 나면 재정의한 것으로 보고 넘긴다). — 확인(리뷰, 낮음).
7. **`ShadowScreen.init` 은 화면이 바뀐 뒤에도 원래 화면의 위젯을 분류한다** — 고침(F11f, 2026-12-06: init 이 다른 화면을 열었으면 분류하지 않는다). — 추정(리뷰). 호스트는 멈추지만 그사이 `AFTER_INIT` 으로 붙은 모드 위젯이 `onForeignChanged` 를 부를 수 있다.
8. **브리지의 `reload` 는 대체된 컨테이너 화면을 다시 읽지 않는다** — 확인. `UiHostScreen.reloadNow()` 는 이제 `boolean` 이고 컨테이너 호스트는 false 를 돌려 "열린 UI 화면이 없다" 로 답한다. 계획 6.2 가 true 를 돌려주게 한다.
9. **사용자 입력 판정은 처음 누른 키를 세지 않는다** — 정함(F4 마지막 리뷰 뒤). 화면이 열리기 전부터 누르던 키의 자동 반복이 `keyPressed` 로 오므로(바닐라 `KeyboardHandler` 는 REPEAT 도 화면에 넘긴다), 문서가 뗌을 본 키만 센다. 마우스 떼기는 그 문서에서 누른 버튼만, 글자는 따로 세지 않는다. 그래서 스크립트가 입력 없이 연 화면에서 키보드만으로 인벤토리를 바꾸려면 키를 한 번 떼고 다시 눌러야 한다. `uiux:clipboard` 쓰기 등 다른 WRITE 모듈은 아직 이 판정을 쓰지 않는다. 더함(2026-11-21, D30): HUD 문서 자체는 키보드를 받지 않고, HUD 마우스 키(기본 왼쪽 Alt)를 누른 채 누름을 실제로 받은 문서만 사용자 입력이 된다.
10. **작은 것**: 정함(F11f, 2026-12-06: `GameModule` 은 타이틀 인스턴스가 필요해 따로 둔다. `resized` 테스트는 고치기 전에도 지나 넣지 않는다). — `GameModule` 에 `VanillaScreens.isTitle` 과 같은 타이틀 검사가 따로 있다(타이틀 인스턴스를 꺼내야 해서). 3.6 의 `resized` 를 닫힌 스크립트에 보내지 않는지는 테스트가 없다(고치기 전에도 실패하지 않아 넣지 않음).
11. **HUD 마우스 키(D30)의 남은 것** — 정함·확인(리뷰). (a) NeoForge 는 스모크 클라이언트로 믹스인이 붙는 것만 보았고 Alt+클릭·휠·다시 잡기는 실행해 보지 않았다(R1). (b) 켜는 순간 바닐라 `releaseMouse()` 가 커서를 창 가운데로 옮기고, 켜는 그 입력의 누름은 버린다. (c) 가로 휠은 게임으로 보내지 않지만 문서에도 주지 않는다(`mouseScrolled` 가 세로만 받음). (d) 스크립트가 바쁜 HUD 문서가 누름·휠을 받을지는 지금 레이아웃으로 어림한다(`predictsPress`/`predictsScroll`): 위젯이 있지만 그 누름을 쓰지 않는 자리, 줄 선 앞 입력이 바꿀 상태는 실제와 다를 수 있다.

### 8.12 F5 리뷰에서 남은 것 (2026-11-21)

F5(UIML 문서 처리·스타일·애니메이션·셰이더·미디어)를 고치며 리뷰와 구현이 찾았지만 이번에 고치지 않은 것, 그리고 손으로 확인할 것.

1. **끝난 `animate()` 의 끝 값은 인라인 스타일에 확정한다** — 정함(F5e 마지막 리뷰 뒤, dbe83be). 끝 값을 상태 규칙 아래 별도 층에 두던 5f816b3·dd86b3e 는 되돌렸다. 리뷰마다 그 층에서 새 문제(인라인 별칭·longhand, `background-image` 지워짐, 인라인 `!important` 빠짐, style 통째 지우기)가 나왔고, 웹도 끝 값을 확정하면(Web Animations `commitStyles`, fill-forwards) `:hover` 규칙을 이긴다. 그래서 값이 바뀐 애니메이션의 끝 값은 `:hover`/`:active` 를 이긴다. 요소의 지금 값에서 끝나는 애니메이션(흔한 등장 애니메이션 `scale` 1.25 → 1)은 아무것도 적지 않아 상태 규칙이 그대로 듣는다. 다만 이 건너뛰기는 그리기 속성만이다. 레이아웃 속성은 늘 적어서 `p.animate().from("height",0).to("height",40)` 뒤에는 `#p:hover{height:60}` 이 듣지 않는다(`UiDocument.commitAnimated`). 고칠 방향(필요하면): 레이아웃 상태 규칙이 걸리지 않은 상자(`layoutDynMask == 0`)면 레이아웃 속성도 비교해 같을 때 적지 않는다.
2. **`setStyle` 이 다른 인라인 선언의 `!important` 를 지운다** — 고침(F11f, 2026-12-06: 인라인을 다시 쓸 때 `!important` 를 남긴다, `UiElement.setStyleRaw`·에디터 `EditorOps`). — 확인(구현). `UiElement.setStyleRaw` 가 인라인 맵을 `Declaration.value()` 로 다시 만들어, 다른 속성을 쓰면 `style="color: red !important"` 가 `color: red` 가 된다. 끝난 `animate()` 가 인라인에 확정할 때도 같다. 예전부터다. 고칠 방향: `d.important()` 면 ` !important` 를 붙여 다시 쓴다.
3. **에디터 스타일 스캐너(`StyleText`)가 엔티티로 쓴 따옴표를 문자열로 보지 않는다** — 고침(F11f, 2026-12-06: CDATA 가 아닌 `<style>` 에서는 `&quot;`·`&apos;` 도 따옴표이고 선택자는 엔티티를 풀어 읽는다, `StyleText`). — 확인(리뷰). 날것의 따옴표·CDATA·`.uicss` 는 4df9289 로 엔진과 같아졌다. 하지만 `StyleText` 는 인라인 `<style>` 의 날것의 XML 글을 읽고 엔진은 엔티티를 푼 글을 읽어, `<style>.a::before { content: &quot;}&quot;; color: red } .b { color: blue }</style>` 에서 규칙 범위가 어긋난다(8.4-12 와 같은 증상). 고칠 방향: CDATA 가 아닌 `<style>` 안에서는 `&quot;`·`&apos;` 도 따옴표로 본다.
4. **시트 파서가 선택자의 `{` 와 `@import` 끝의 `;` 를 따옴표 없이 찾는다** — 고침(F11f, 2026-12-06: `@import` 의 `;`, 선택자·`@keyframes` 의 `{` 는 따옴표 밖에서 찾는다, `Stylesheet.indexOfUnquoted`). — 확인(구현, 드묾). `Stylesheet` 가 `indexOf('{')`/`indexOf(';')` 를 써서 `[title="{"]` 선택자나 `;` 가 든 `@import` 주소가 잘못 나뉜다. 8.4-12 범위 밖이라 두었다.
5. **팩 조각 주소 해석의 남은 한계** — 정함(구현·리뷰). (a) 조각이 직접 쓴 절대 주소만 조각 팩의 권한으로도 풀린다(e030769). `${…}` 매개변수로 채운 값은 본 문서 기준뿐이라, 의존 조각(lib)이 더 깊은 조각(base)에 넘긴 `packs:X/…` 는 본 팩이 X 를 선언하지 않으면 거절된다(6d5eb9e 전보다 엄격, 일부러). (b) 조각이 쓴 주소는 글자 그대로 비교해서, 스크립트가 나중에 바꾼 주소는 조각 팩으로 풀리지 않는다(막는 쪽). (c) 직접 쓴 주소 목록이 속성별이 아니라 노드별이라, 같은 요소의 다른 속성에 조각이 쓴 글자를 서버 팩이 매개변수로 넘기면 조각 팩으로 풀린다. 그 요소에 조각이 쓴 글자만 고를 수 있어 실제 누수는 아니다. 고칠 방향: 목록을 `href`/`src` 별로 둔다.
6. **노드 예산 계산의 틈** — 일부 고침(F11f, 2026-12-06: 지시문 태그는 한 노드로 세고 `<for-empty>` 도 예산을 본다. 예산에 걸린 블록이 `update()` 때만 다시 채워지는 것은 그대로 둔다). — 확인(구현). 중첩 지시문의 틀을 빼기 전에 세어 예산을 조금 많이 센다. `<for-empty>` 블록은 예산을 아예 보지 않는다. 예산에 걸린 `<for>`/`<if>` 는 `update()` 가 다시 돌 때(데이터 버전이 바뀌거나 가상 `<list>` 스크롤)만 다시 채워진다.
7. **미디어 요소: 백엔드 scan 은 `src` 속성을, 그리기는 계산된 스타일의 `src` 를 읽는다** — 고침(F11f, 2026-12-06: 백엔드 scan 도 계산된 스타일의 `src` 를 먼저 읽는다, `MediaPlayers`). — 확인(구현). 시트 규칙이 `src` 속성이 있는 `<video>` 에 `src:` 를 주면 둘이 다시 달라진다. 또 서버 화면 스크립트도 텍스처 id·스프라이트는 `src`/`poster` 에 쓸 수 있다(정함(F5g): 전부터 되던 것이고 플레이어 파일·네트워크에 닿지 않는다. D3 의 "팩 상대만" 보다 넓다).
8. **`ExternalImages` 의 남은 것** — 고침(F11f, 2026-12-06: (a) 바뀐 파일의 옛 텍스처는 프레임 끝에 닫는다 (b) 다시 해독하는 동안 기억해 둔 크기를 돌려준다). — 확인(구현·리뷰). (a) 파일이 바뀌면(수정 시각) 옛 텍스처를 프레임 중간에 지워, 같은 프레임에 앞서 줄 선 그리기가 닫힌 텍스처를 쓸 수 있다(드묾). 고칠 방향: 영상처럼 프레임 끝에 닫는다. (b) 쫓겨난 이미지가 다시 보여 해독하는 동안(LOADING) `size()` 가 기억해 둔 크기(KNOWN)가 있어도 null 을 돌려, 스크롤할 때 그 아래 내용이 잠깐 올라갔다 내려온다. 예전부터다. 고칠 방향: LOADING 이면 KNOWN 크기를 돌려준다(한 줄).
9. **`MediaSources.info` 프로브는 실패하면 5초마다 다시 시도한다** — 고침(F11f, 2026-12-06: https 는 30초부터 두 배씩, 최대 10분. 파일·팩은 5초 그대로, `MediaSources.retryMs`). — 확인(구현). 크기를 스스로 정하는 `<video>` 나 원격 미디어의 크기 확인이라, 원격 `src` 는 5초가 지난 뒤 재배치마다 다시 내려받는다. F5 전부터다. 고칠 방향: `ExternalVideos` 의 원격 항목처럼 30초부터 두 배씩 늘린다.
10. **셰이더 변형 컴파일은 아직 렌더 스레드에서 한다** — 확인(구현, 알려진 한계). 애니메이션 동안 새 반지름·흐림·각도·필터 값마다 컴파일 한 번이 든다(프레임당 둥근 모양 16, 필터 8, 마지막 쫓아내기 뒤 60프레임 동안만). 그리기 API 로는 그리기마다 uniform 을 넘길 수 없어 define 으로 남겼다. 없애려면 정점 속성을 더 가진 GUI 그리기 상태가 필요하다.
11. **NeoForge 파이프라인 modifier 복사본의 남은 틈** — 정함(F11f, 2026-12-06: 모두 NeoForge 규약을 어기는 modifier 에서만 생기고 손 확인도 어렵다. 그대로 둔다). — 추정(구현·리뷰). (a) 우리 이름공간 밖이면서 입력 이름 아래도 아닌 이름으로 만든 복사본은 기존 파이프라인과 구별할 수 없어 닫지 않는다(새는 쪽, NeoForge 규약 위반인 modifier 만). (b) modifier 가 돌려준 우리 쪽 기존 파이프라인이 다른 곳에서 안 쓰이면 닫힐 수 있다(다시 컴파일만 든다). (c) NeoForge modifier 가 아닌 것이 다른 이름공간으로 만든 우리 파이프라인 복사본은 누수 감시에 안 잡힌다. (d) 같은 modifier 를 스택에 두 번 넣고 그것이 입력 이름이 아닌 우리 이름공간 복사본을 만들면 그 복사본이 닫히지 않는다.
12. **일시 정지 중 끝난 소리의 칸은 스트림 끝 6초 뒤에 준다** — 정함(구현). 일시 정지 동안 엔진이 UI·음악 말고는 멈춘 채널을 치우지 않아(`tickMusicWhenPaused`) 끝난 뒤 정해진 시간(`FINISHED_TAIL_MS`)이 지나면 칸을 준다. 멈춘 다른 범주의 소리가 나중에 이어지면 잠깐 소프트 상한 4개를 넘을 수 있다.
13. **손으로 확인할 것(R1 관문)** — (a) FFmpeg 준비 전환: 게임을 끈 채 `config/better-uiux/natives` 를 지우고 켜서, FFmpeg 를 내려받는 동안 `background-image: url(file:x.webm)` 이나 `<image src="file:x.webm">` 을 띄운다. 순수 Java 해독기로 실패했다가 로그에 "FFmpeg … 준비됨" 이 뜨면 화면을 다시 열지 않아도 바로 재생돼야 한다(GameTest 실행 폴더에는 FFmpeg 가 이미 있어 시험하지 못함). (b) 서버 스크립트를 허용한 실제 서버가 보낸 팩 화면: 스크립트의 미디어 `src` 쓰기(`file:` 거절 포함). GameTest 는 서버 UI 를 로컬에서 흉내만 낸다(ClientSync 경로 없음). (c) NeoForge 실행: `RenderFrameEvent.Post` 가 매 프레임 불려 `RenderFrames.endFrame` 이 도는지(캐시가 한도에 머무는지), `border-radius` 애니메이션 뒤 둥근 모양·그라디언트가 맞게 그려지는지, 파이프라인 재활용과 modifier transform 캐시 경로(복사본 찾기, 못 읽으면 처음부터 재활용 끄기), 소리 칸. 모두 컴파일만 했다. (d) Vulkan 렌더러: 쫓겨난 파이프라인은 `VulkanRenderPipeline.close` 로 지움 대기열에 들어간다(바이트코드로 확인). `border-radius` 애니메이션을 눈으로 본다.
14. **상태 규칙 애니메이션의 남은 틈** — 확인·정함(구현). `transition`/`animation` longhand 를 shorthand 에 합친 값의 순위는 shorthand 선언만 따라서, longhand 만 쓴 더 구체적인 규칙이 상태 규칙에 진다(드묾). `transition*` 만 쓴 상태 규칙은 레이아웃 상태 규칙으로 보지 않는다(정함: `:hover { transition: all … }` 이 호버마다 전체 레이아웃이 되므로).
15. **작은 것**: 고침(F11f, 2026-12-06: uiml-plan 의 옛 이름, 재시도 간격을 `RemoteMedia.retryDelayMs` 로 빼 JUnit, PipelineTransformsTest 주석(같은 객체 추적은 copyWithCustomName 이 본다). 나머지는 기록으로 둔다). — `docs/uiml-plan.md:79` 가 아직 옛 이름 `UiParser.escapeExpressionAttrs` 를 쓴다(지금은 `escapeLenientXml`). CDATA 가 아닌 `<style>` 의 홀로 있는 `<` 는 전에는 우연히 이스케이프돼 읽혔지만 이제 보통의 파싱 오류다. `MediaClientGameTest.remoteRetryTimers` 는 첫 30초 재시도만 보고 두 배 늘리기·10분 상한은 보지 않는다(작은 정적 함수로 빼 JUnit 으로). `PipelineTransformsTest.chainedCopiesAreFollowedByIdentityAndDropped` 는 이름으로도 맞아 identity 추적을 실제로 시험하지 않는다. `UiDocumentLoaderTest.serverPackParametersCannotBorrowALocalFragmentPacksPermissions` 는 `@import` 경우만 옛 코드에서 실패한다. Media GameTest 를 고침을 되돌린 채 실패하는지는 시작 멈춤 때문에 보지 못했다. 이번에 손댄 render 파일의 남은 한국어 로그는 F10 에서. 8.10-10(미디어 캐시 파일 공유 위반)은 a47fadc 가 같은 파일을 동시에 풀 때 옮기기 실패만 고쳤다. F5j 실행에서 본 캐시 파일 열기 실패가 그것인지는 확인하지 않았다.

### 8.13 F6 리뷰에서 남은 것 (2026-11-22)

F6(에디터 데이터 손실: 8.6-1·2·4·5·13·15)을 고치며 리뷰와 구현이 찾았지만 이번에 고치지 않은 것.

1. **비주얼 에디터의 저장 확인(`overwriteArmed`)은 확인 뒤의 두 번째 바깥 변경을 모른다** — 고침(F11f, 2026-12-06: 물을 때의 디스크 글을 `overwriteArmedDisk` 에 두고, 그 뒤 또 바뀌면 다시 묻는다). — 확인(F6a 고치기). 비주얼 세션에 저장하지 않은 변경이 있는 동안 바깥 변경이 와서 저장이 한 번 거절되면(덮어쓰기 대기), 다음 Ctrl+S 전에 또 바깥 변경이 와도 묻지 않고 덮어쓴다. 코드 창은 확인할 때의 디스크 글을 기억해(`codeArmedDisk`) 다시 묻게 고쳤다. 고칠 방향: 같은 방식으로 `save()` 의 대기에 디스크 글을 묶는다.
2. **바깥 스타일시트 되돌리기 기록(`extUndo`, `hist` 의 바깥 항목)에는 상한이 없다** — 고침(F11f, 2026-12-06: 바깥 스타일시트 기록도 200단계, 버린 단계는 순서 기록에서도 뺀다). — 확인(F6b 구현). 문서 기록은 세션의 200단계와 맞췄지만(8.6-15), `.uicss` 속성 편집은 단계마다 파일 전체의 앞뒤 글을 둔다. 긴 세션에서 메모리가 는다.
3. **200단계가 찬 상태에서 실패한 편집·만들 수 없는 다시 실행은 가장 오래된 되돌리기 한 단계를 잃는다** — 고침(F11f, 2026-12-06: 새 글로 문서를 먼저 만들어 보고 만들어질 때만 세션에 쌓는다(`EditSession.edit(patch, accept)`). 실패한 편집은 다시 실행 목록도 건드리지 않는다. 다시 실행은 세션 단계를 버리지 않는다). — 확인(F6b 리뷰). `EditSession.push` 가 맨 아래 단계를 버린 뒤 되돌리므로 돌아오지 않는다. `hist` 와 세션은 맞게 남아 어긋나지는 않는다. Ctrl+Y 를 누르고 있으면(키 반복) 만들 수 없는 다시 실행마다 한 단계씩 준다. 고칠 방향: 글을 만들 수 있는지 먼저 보고 세션을 바꾼다.
4. **예전 이름의 임시 저장 파일은 읽지도 지우지도 않는다** — 정함(F6c). 새 이름은 늘 `~` 로 시작해(`EditorHost.autosaveName`) 대소문자를 가리지 않는 파일 시스템에서 다른 id 의 예전 파일을 읽지 않는다. 그래서 업데이트 전에 남은 `config/better-uiux/autosave/*.uiml`(`~` 없음)은 복구하라고 묻지 않고 그대로 남는다. 지우면 업데이트 전의 저장하지 않은 글을 버리므로 두었다.
5. **섞인 줄바꿈 파일의 줄 맞추기 한도** — 정함(F6a 고치기). `CodeText.matchBase` 는 바뀐 가운데 덩어리가 100만 칸(약 1000×1000줄)을 넘으면 LCS 를 건너뛰고 같은 글·자리로만 맞춘다. 저장할 때만 돈다(`isDirty` 는 LF 글로 비교, 1170bb3).
6. **작은 것**: 고침(F11f, 2026-12-06: Editor GT 가 `gt_autoname` 팩을 지운다). — Editor GameTest 가 GameTest 실행 폴더에 `uiuxpacks/gt_autoname` 팩을 남긴다(브리지 팩 목록에 보이지만 지금 테스트에는 상관없다). 게임 안 코드 편집기의 바깥 변경 처리는 JUnit(컨트롤러 수준)으로만 시험한다. NeoForge 는 컴파일만 했다(R1).

### 8.14 F7 리뷰에서 남은 것 (2026-11-22)

F7(컨테이너 배치·입력·그리기·개발 도구, 12묶음 a~e)을 고치며 리뷰와 구현이 찾았지만 이번에 고치지 않은 것.

1. **NeoForge 실행 확인(R1)** — 확인(모든 묶음). NeoForge 는 컴파일만 했다. 따로 볼 것: 효과 아이콘의 `Foreground` 이벤트, `containerKey` 가 NeoForge 의 `isActiveAndMatches` 대신 `matches` 를 쓰는 것, `Init.Post` 의 쌍둥이 짝짓기, 컨테이너 핫리로드, `McGfx` 의 `pushMatrix`.
2. **손으로 볼 것** — 확인. 실제 SDL IME(한글 조합창 자리·지우기)와 내레이터 말하기는 GameTest 가 흉내만 낸다.
3. **문서 리스너가 휠을 다 먹는다** — 정함·고침(F11f, 2026-12-06: 누름과 같은 기준. `UiDocument.wheelTargetAt` — 뿌리 아래의 휠 위젯·`wheel` 리스너 위면 문서 먼저, 아니면 바닐라 먼저 그다음 문서. 위키 Scripting). — 정할 것(계획 4.5 휠). 슬롯 밖에서는 문서가 휠을 먼저 받아, `wheel` 리스너가 있는 뿌리는 바닐라(레시피 책 쪽 넘기기 등)에 휠을 주지 않는다. 누름처럼 `pressTargetAt` 같은 기준이 필요한지 정한다.
4. **HUD `mousePressedLayered` 가 누름을 너무 받는다** — 고침(F11f, 2026-12-06: HUD 는 `pressTargetAt` 이 참인 문서에서만 멈춘다. 뿌리·빈 곳의 누름은 아래 문서로도 간다. 위키 HUD). — 확인. 컨테이너의 `pressTargetAt` 기준을 HUD 에도 쓸 수 있다.
5. **보간기는 `%` 불투명도와 섞인 각도 단위를 전환하지 않는다** — 고침(F11f, 2026-12-06: 한 값의 `%` 끼리, 섞인 각도 단위(`deg`·`turn`·`rad`·`grad`)는 `deg` 로 바꿔 보간한다, `Interpolator`). — 확인(F7a). `opacity: 50%` → `100%`, `deg` ↔ `turn` 은 끝값으로 뛴다.
6. **push/pop 에 try/finally 가 없는 곳** — 고침(F11f, 2026-12-06: 에디터·코드 편집기·도움말·아이템 고르기·XML 보기 덮개의 push/pop 을 try/finally 로). — 확인(F7a). `<textarea>` 위젯 밖에도 에디터 덮개 그리기에 남았다.
7. **`container-area` lint 오탐과 XSD·TagSpecs** — 고침(F8, 2026-11-22). — F8a 로. 번호 매기기와 `count` 자르기는 F8b.
8. **`use="vanilla"` 의 `<player-model>` 은 마우스를 따르지 않는다** — 고침(F8, 2026-11-22). — 확인(F7e).
9. **쌍둥이 짝짓기는 어림이다** — 정함(F7c4). 같은 종류·GUI 원점에서 가장 가까운 자리로 하나씩 짝짓는다. 같은 자리에 같은 종류를 둘 붙이는 모드는 틀릴 수 있다.
10. **덮개·툴팁 순서의 남은 틈** — 고침(F12e, 2026-12-08: 이번 프레임에 `<mod-widgets>` 가 맡을 위젯을 그리기 순서가 아니라 배치(`UiDocument.shown`)로 고른다(`ShadowScreen.expectPlacements`). 덮개 층에 처음 놓거나 뺄 때의 한 프레임이 없고, `<scroll>` 밖으로 다 밀린 자리의 위젯은 원래 자리로 돌아가지 않고 숨는다. GT `placedTwinFollowsDocument` (3)). 일부 고침(F11f, 2026-12-06: popover 막기 사각형이 조상의 변환을 따른다(`screenBounds`), 모달 밖·열린 드롭다운이면 레시피 책·효과·모드 위젯에 마우스를 넘기지 않아 그 툴팁이 덮개 위에 뜨지 않는다(꾸미기 모드 빼고). 남음: `<mod-widgets>` 한 프레임, `<scroll>` 밖으로 밀린 `<mod-widgets>`). — 확인(F7c4). popover 의 포인터 막기 사각형은 조상의 변환을 보지 않는다. 레시피 책 단추·효과·모드 위젯의 툴팁은 아직 모달 위에 그려진다. `<mod-widgets>` 를 대화상자·popover 에서 처음 놓거나 뺄 때 한 프레임은 원래 자리에도 보이거나 사라진다(덮개 층이 호스트 그리기 뒤에 놓는다). `<scroll>` 밖으로 다 밀린 `<mod-widgets>` 는 잘려 놓기가 풀리고 위젯이 모드의 원래 자리로 돌아간다(쌍둥이·외래 같음, 그리기가 아니라 배치 때 놓아야 고쳐진다).
11. **진단과 검사의 비용·수명** — 정함(F11f, 2026-12-06: 6초 진단은 그대로. `vanilla-slots` 검사는 배치의 일부이고 경고는 한 번만 낸다. 둥근 모서리·`clip-path` 는 슬롯 잘림 검사의 한계로 둔다). — 확인(F7b). 실행 중 진단은 6초 뒤 사라진다. `vanilla-slots` 경고 검사가 매 프레임 돈다. 둥근 모서리·`clip-path` 잘라내기는 슬롯 잘림 검사에 들어가지 않는다.
12. **`textEntryFocused` 는 읽기 전용·비활성 칸도 친다** — 고침(F11f, 2026-12-06: 비활성 칸과 읽기 전용 `<number>` 는 글을 받지 않는다. `overlayPressed` 뒤 `blurDoc()`). — 확인(F7c2). 그런 칸에 포커스가 있으면 키가 컨테이너로 가지 않는다. 컨테이너의 `overlayPressed` 는 `blurDoc()` 이 아닌 `doc.blur()` 를 불러, 맨 위 외래 위젯이 입력 칸이고 keep-focus 연결 칸이 있으면 글 입력이 연결 칸으로 간다.
13. **`<shortcut>` 의 `{…}` 중괄호 어림** — 정함(F11f, 2026-12-06: 키 이름에 중괄호가 없어 그대로 둔다). — 확인(F7b, 8.3-7). 풀리지 않은 식은 꺼짐으로 본다(D11). 글자 그대로의 중괄호가 든 키 이름은 없지만 판단은 문자열 모양에 기댄다.
14. **스크립트·F8 안내의 남은 것** — 고침(F11f, 2026-12-06: 믿지 않는 팩의 핫리로드는 옛 문서를 두고 `untrusted_pack` 오류, GameBridge 주석, 동의 창을 열지 못하면 `server_prompt_failed`, 편집기를 켤 수 없는 화면에서는 F8 에 묶은 게임 키가 이긴다). — 확인(F7d). 스크립트를 믿지 않는 팩을 핫리로드하면 스크립트가 돌 수 없는 문서로 바꾼다. `GameBridge` 에 낡은 주석이 있다. 핫리로드 뒤의 안내는 아직 `[scripting]` 을 가리킨다(`ScriptBridge` 의 예비 문구). 열기에 실패한 동의 안내는 `server_declined` 로 나온다. 바닐라 키를 F8 에 묶었으면 F8(편집기 안내)이 그 키를 덮는다.
15. **불안정한 GameTest** — 고침(F12e, 2026-12-08: `activeEffectsShownOnce` 는 화염 저항 입자가 1인칭 화면 위쪽에 가끔 떠 HUD 아이콘 자리 화소를 흔들었다(차이 59). 입자 없이(아이콘은 켜고) 준다. `selectOverSlots` 는 다이아몬드를 집고 같은 칸을 다시 누르기까지 약 5틱(≈250ms)이라 바닐라 더블 클릭(PICKUP_ALL)과 경계가 겹쳤다. 10틱 띄운다). 일부 고침(F11f, 2026-12-06: `InventoryWidgets` Shift+클릭 전에 클라이언트 메뉴 동기화를 기다린다. 나머지 셋은 그대로). — 확인. `stalePlacement` 는 원인을 찾아 고침(F8 확인 중, 44fc5a5): 앞 시험이 클라이언트 화면만 닫히길 기다려, 서버가 상자를 닫기 전에 준 번들이 상자 메뉴 id 로 가서 버려지고 `transferState` 뒤 다시 보내지지 않았다. `keysSetup` 도 서버가 닫길 기다린다. 나머지는 그대로다. `stalePlacement`("번들을 받아야 한다"), `selectOverSlots`, `activeEffectsShownOnce`(화소 59개 차이) 가 가끔 한 번 실패하고 다시 돌리면 지난다. 닫기 패킷 경쟁으로 보인다: 기다림을 넣는다. F11f(2026-12-06): `InventoryWidgets` 의 Shift+클릭 빠른 이동이 묶어 돌릴 때 한 번 실패(혼자·다시 돌리면 통과).
16. **컨테이너 감시·글 입력의 작은 틈** — 정함(F12e, 2026-12-08: 조합창 고침. `UiScreen` 도 조합을 연결 칸(`vanilla-input` 이면 원래 화면)에 보내고, `<number>` 가 캐럿을 알려 조합창이 값 글자 끝에 뜬다(읽기 전용이면 글 입력도 켜지 않는다). 자식 화면 동안의 감시는 그대로). 일부 고침(F11f, 2026-12-06: 숨은 레시피 책의 검색 칸은 글 입력을 쥐지 않는다. 남음: 자식 화면 동안의 감시(돌아온 뒤의 변경만 본다), 연결 칸·`<number>` 의 조합창). — 확인(F7c·d). 자식 화면이 열린 동안 컨테이너 감시가 닫힌다. 숨은 레시피 검색 칸이 리로드 뒤에도 SDL 글 입력을 쥔다. `UiScreen` 의 `preeditUpdated` 는 연결 `EditBox`·`<number>` 로 가지 않는다. `<number>` 에는 IME 조합창이 없다.
17. **그리기의 작은 틈** — 정함(F11f, 2026-12-06: 작아서 그대로 둔다. 어두워짐 두 번은 작성자가 고를 일). — 확인(F7e). `use="none"` 과 아래 층 `extractBackground` 를 같이 쓰면 세계가 두 번 어두워진다. 자유 배치의 `use="vanilla"` 는 `vanilla-paint` 길에서 경고하지 않는다. `::before`/`::after` 가 주인 상자 밖으로 나가면(음수 inset) 그 바깥은 덮개로 치지 않는다(`hit()` 과 같다).
18. **받아들이지 않은 리뷰** — 정함. "`<mod-widgets>` 에 놓인 쌍둥이에 휠이 가지 않는다"(F7 두 번째 마지막 리뷰): 바닐라 `AbstractContainerScreen.mouseScrolled` 는 자식에게 휠을 주지 않으므로(슬롯 마우스 동작만) 회귀가 아니다.

### 8.15 F8 리뷰에서 남은 것 (2026-11-22)

F8(태그와 XSD: a1 `checked`·`readonly`, a2 TagSpecs·XSD, b1 `numbering`·표시, b2 `<player-model>`·주석·데모, c 위키)을 고치며 리뷰와 구현이 찾았지만 이번에 고치지 않은 것.

1. **NeoForge 실행 확인(R1)** — 확인. 컴파일만 했다. 볼 것: 읽기 전용 칸의 키 길(`textEntryFocused`·`acceptsText`)과 글 입력 다시 맞추기, `ItemDecoratorHandler` 가 든 `itemDecorations`, `setTooltipForNextFrame(Font, ItemStack, …)` 툴팁, NeoForge 메뉴의 `findSlot`(플레이어 칸이 `SlotItemHandler`·`InvWrapper` 인 모드 메뉴에서 `inventory_numbering_unmatched` 경고가 뜨는지), `<player-model>` 변환 따르기와 `PlayerModelBox.fits`, 1대1 `use="vanilla"` 인벤토리 모델의 `xMouse`/`yMouse` 반사, `UiDocument.containerAreas()` 를 쓰는 `visibleAreas`, 컨테이너 대체의 첫 열기·핫리로드(메뉴를 먼저 bind).
2. **선택자는 한 방향 바인딩 참거짓을 꺼짐으로 읽는다** — 정함(F8a1 고치기). `checked="{x}"`, `readonly="{x}"` 는 위젯·폼·내레이터에서는 값을 따르지만 `:checked`·`:read-only` 는 따르지 않는다. `refreshBindings` 가 스타일을 다시 풀지 않기 때문이다. 스타일이 따르게 하려면 `{=x}` 를 쓴다(위키에 적음). 한 방향 바인딩 `checked` 상자를 누르면 속성이 글자 그대로 덮여 바인딩이 사라진다(전부터). 편집기 속성 패널도 풀리지 않은 바인딩을 꺼짐으로 보인다.
3. **다른 참거짓 속성의 읽기가 lint·XSD 와 다르다** — 고침(F11f, 2026-12-06: 참거짓 속성은 `UiNode.boolAttr` 하나로 읽는다(빈 값·`true`·`1`·속성 이름), 위젯·`pause`·`fill`·`scoped`·`vanilla-*`·`shadow`). — 확인(F8a2). `enabled`·`visible` 은 F8a2 두 번째 고치기(1996823)에서 맞췄다. 남은 것: `Selector.enabledAttr` 는 `"true"`·`"1"` 만 받아 `enabled="yes"` 가 켜진 채 `:disabled` 에 맞는다. lint·XSD 는 모든 BOOL 에 `""` 를 받지만 `alpha`·`fill`·`pause`·`scoped`·`autoplay`·`loop`·`muted` 등의 읽기는 정확한 `"true"` 만 켜짐으로 본다. lint 는 모든 BOOL 에 속성 이름 값(`loop="loop"`)을 받지만 XSD 는 `checked`·`readonly` 에만 받는다. rich-text `shadow` 는 `UiPainter`(`StyleMap.bool`)와 `RichTextWidget`(`"false"` 가 아니면 참)이 다르게 읽는다. `UiPopovers.isOpenAttr` 는 `""`·`true`·`open` 만 받는데 `UiBindings.written` 은 `open` 을 HTML 식으로 쓴다. 모든 BOOL 읽기를 `UiValidator.problem` 과 맞춰 보는 점검이 필요하다.
4. **`:required`·`:optional`·`:valid` 의 범위** — 고침(F11f, 2026-12-06: `Selector.isInput` 이 `UiForms.INPUTS` 와 같다). — 확인(F8a2). `Selector.isInput` 이 `UiForms.INPUTS` 보다 좁아 `number`·`toggle`·`textarea`·`color-input`·`keybind` 는 `required` 가 동작해도 이 선택자에 맞지 않는다. 내장 팩 스타일이 바뀔까 봐 두었다.
5. **ENUM 값의 대소문자** — 고침(F11f, 2026-12-06: XSD 열거가 대소문자·앞뒤 공백을 가리지 않고 CSS 전역 키워드와 `var(...)` 도 받는다). — 확인(전부터). lint 는 값을 소문자로 바꿔 보고 CSS 전역 키워드(`inherit`, `var(...)`)도 받지만 XSD 열거는 대소문자를 가린다. `numbering="Inventory"` 는 lint 를 지나고 XSD 에 걸린다.
6. **`readonly` 의 남은 틈** — 고침(F11f, 2026-12-06: JS `el.readOnly`, 읽기 전용 칸에는 `beforeinput` 을 보내지 않는다, `<number readonly>`. Ctrl+X 는 그대로). — 확인(F8a1). JS DOM 에 `el.readOnly` 가 없고, 읽기 전용 칸에도 `beforeinput` 이 온다(편집은 위젯이 거절). `<number>` 는 `readonly` 를 모른다. Ctrl+X 는 HTML 처럼 아무것도 하지 않는다(바닐라는 복사한다).
7. **슬롯 태그의 작은 동작 변화** — 정함(F8b1). 컨테이너 화면에서 글자 그대로의 `<item-slot slot="-1">` 은 이제 `slot_not_in_menu` 를 경고한다(전에는 "칸 없음"). 칸 번호가 없거나 숫자가 아니면 어디서나 `slot_missing` 을 경고한다. 플레이어가 없을 때 `count` 상한은 계획의 256 이 아니라 46(바닐라 `InventoryMenu` 크기)이다. `PAINTED`/`TOOLTIPS` 훅은 모든 슬롯 위젯에서 매 프레임 적는다(약한 키). 위젯이 그리는 칸은 아이템을 든 동안 툴팁을 늘 숨긴다(바닐라는 `showTooltipWithItemInHand` 인 번들은 보인다). 칸 클릭(계획 8 2단계)은 하지 않았다(선택).
8. **스타일로 새는 백엔드 태그 속성** — 고침(F11f, 2026-12-06: `item-slot`·`item-grid`·`player-model` 이 선언한 속성은 스타일로 옮기지 않는다, `StyleResolver.backendAttr`). — 확인(F8b2). 모든 XML 속성이 스타일로 복사된다. `<player-model>` 의 `scale` 은 막았지만(CSS `scale` 30배가 되어 PiP 가 튕겼다) `item-grid` 의 `columns`/`count`, `item-slot` 의 `frame` 도 스타일 항목이 된다. 지금은 해가 없다. `StyleResolver` 가 선언된 백엔드 태그 속성을 건너뛸지 정한다.
9. **`<player-model>` 의 남은 것** — 정함(F8b2). 같은 비율의 양수 확대는 따르고(계획 8.3), 회전·뒤집기·기울이기·한쪽 확대는 그리지 않고 경고한다(계획 5.15 와 다르다). 상한은 GUI 화면 크기라 F8 편집기에서 크게 확대하면 경고와 함께 숨는다. `<scroll>` 밖으로 밀린 `item-grid`·`player-model` 도 그린다(잘라내기로 보이지는 않는다). HUD 에서 마우스 키를 누른 동안 커서를 보는 것과 오류 패널 아래 모델 시선은 GameTest 가 없다.
10. **위키 게시 시점** — 정함(F8c). 슬롯 태그 위키(Built-in-Tags "Inventory slots" 등)는 F8b 코드와 같은 릴리스에 게시한다(계획 8.12, wiki-plan W5). 슬롯 반사 실패는 아직 로그로만 알린다(계획 5.13, F10 의 access widener 때 Troubleshooting 줄을 고친다). Ctrl+B 한계(D29)와 레시피 뷰어 문장(5.14)은 F10 에서 믹스인·`extraAreas()` 를 넣으면 다시 본다.

### 8.16 F9 리뷰에서 남은 것 (2026-11-22)

F9(나머지 중간: a·b 스크립트 호스트, c·g HUD, d·e·f·l 서버 동기화, h·j·k 미디어, i VS Code 확장)를 고치며 리뷰와 구현이 찾았지만 이번에 고치지 않은 것.

1. **전용 서버 손 확인(R1)** — 확인. 시험 틀이 없어 컴파일·JUnit 만 했다. 2026-11-22 더함: 아래 (가)의 없는 낱개 화면, (나)의 모드 있는 클라이언트 답, (다)의 zip 이 차지한 이름·대소문자 중복 거절과 팩이 아닌 zip 옆 폴더 허용, 시작 때 폴더·zip 규칙은 GT `DedicatedServer`(같은 JVM 의 진짜 전용 서버에 네트워크로 접속)가 확인한다. 두 로더의 전용 서버 시작·번들 만들기·`/serverui` 등록은 `runServerSmoke` 가 확인한다. 남은 손 확인: 받는 동안의 open→close 와 9개 열기(시점 맞추기가 어렵다), 바닐라 클라이언트의 답과 영어 대체 글, NeoForge 전용 서버에 클라이언트가 붙는 경우, 깨진 manifest 발행(클라이언트가 깨진 팩을 먼저 빼서 GT 로는 닿지 않는다; JUnit 만). 볼 것: (가) F9d. 번들이 최신일 때 `/serverui open <p> nosuch` 는 "서버 화면 없음" 채팅을 띄우고 서버의 `openUis` 에서 빠진다. 그 뒤 발행으로 재동기화해도 튀어나오지 않는다. 큰 번들을 받는 동안 open 뒤 close 하면 다 받아도 열리지 않는다. 받는 동안 다른 id 9개를 열면 8개만 열리고 9번째는 바로 닫힌다. (나) F9l. 모드 있는·없는 클라이언트에 `/serverui state <p> k v`·`/serverui close <p> <id>` 를 보내 결과 메시지를 본다. 바닐라 운영자에게는 영어 대체 글이 보인다. (다) F9e 발행. manifest 가 깨진 팩, 기존 파일과 대소문자만 다른 경로, `server-ui/shop.zip` 이 이기는 `shop/` 폴더로의 발행은 거절된다. `icons/` 그림 폴더 옆의 그냥 `icons.zip`(팩 아님)이나 올바른 팩 폴더 옆의 옛 zip 이면 발행을 받는다(b8f9243).
2. **`ServerSync.set` 의 false 가 넓다** — 고침(F11f, 2026-12-06: `awaitingHello()` 로 구분해 "남겼다" 답, 실패 답은 `sendFailure`). — 확인(F9l). 인사(hello)를 마치기 전의 세션은 값을 저장하고 인사 뒤 스냅숏으로 보내지만 `set` 은 false 를 돌려주어, `/serverui state` 가 모드 있는 플레이어에게도 "server UI 를 지원하지 않는다" 고 답한다. 실패 답(`no_client`, `not_open`)은 `sendFailure` 가 아니라 `sendSuccess` 로 가서 빨갛지 않고 `sendCommandFeedback` 이 끄면 숨는다.
3. **폴더·zip 판정의 드문 경우** — 정함(F9e). `folderWins` 는 디스크의 폴더 manifest 와 번들의 manifest 를 바이트로 비교한다. 관리자가 zip 과 똑같은 manifest(`{"format": 1}`)를 폴더에 직접 넣으면 폴더가 이기는 것으로 본다(재시작하면 실제로 폴더가 이기므로 해는 작다). 폴더 manifest 가 올발랐는데 시작 때 상한으로 빠진 경우도 틀리게 볼 수 있다. 공유 팩(`uiuxpacks`·모드)은 문서대로 상한을 넘으면 팩째 빠진다(`server-ui/` 는 파일마다).
4. **렌더 작업 기한의 남은 틈** — 정함(F9a). 기한(250 ms)에 이미 돌고 있는 작업은 30 ms 를 더 기다린다. 그 뒤에도 돌면 스크립트는 `TimeoutError` 를 받고 작업은 끝까지 돈다. 감시 시간(300 ms)은 스크립트 호출 전체를 세므로, 앞서 20 ms 넘게 쓴 스크립트는 잡을 수 있는 `TimeoutError` 대신 감시에 끊긴다. 렌더 스레드가 작업을 맡은 뒤 `started` 를 적기 전에 30 ms 넘게 멈추면(GC 등) Promise 가 `TimeoutError` 로 거부되고 작업은 돈다. `ModuleSessionsTest` 의 두 시간 시험은 여유가 약 20 ms 라 Windows 타이머(15.6 ms)·바쁜 기계에서 가끔 실패할 수 있다.
5. **HUD 레이어의 남은 것** — 일부 고침(F11f, 2026-12-06: GT `UiPacks` 의 늘 참인 `count()` 검사를 뺐다. 나머지는 NeoForge 손 확인·기록). — 확인(F9c·F9g). NeoForge 의 `VanillaGuiLayers` 를 리플렉션으로 못 읽으면 `minecraft:` 로 시작하는 모든 id 를 받는다(경고를 남기고, `HIDDEN` 키는 스크립트 정리 때 지운다). NeoForge 바닐라 레이어 이름(`VanillaGuiLayers`)이 위키의 Fabric 이름(`minecraft:health_bar`)과 다를 수 있다. 새 `VanillaGuiLayers` 훅으로 그리기 전에 숨기기와 `<hud hide>` 의 NeoForge 모드 레이어는 R1 에서 본다. F9g 뒤로 설정을 읽을 때 옛 폴더 `config/better-uiux/ui` 가 없어 감시자가 없는 `[hud]` id 는 파일이 생겨도 `/uiux packs reload`·설정 저장 뒤에야 불러온다. GT `ApiDemo` 가 등록한 `better-uiux-test:gt_late` 레이어는 지울 수 없어 같은 실행 내내 남는다. GT `UiPacks` 의 `still.count() == 1` 검사는 늘 참이고 시각 비교만 회귀를 잡는다.
6. **영상 실패 셈의 남은 것** — 정함(F9j). 실패 셈은 실제로 1초 넘게 재생해야 0 으로 돌아간다. 멈춘 영상(`autoplay="false"`, 끝에 선 영상)은 셈이 줄지 않아, 서로 무관한 일시적 실패 세 번이면 FAILED 가 된다. 파일 바뀜은 `크기:수정 시각` 으로 보므로 크기와 시각이 같은 교체는 못 알아챈다. 몇 프레임 뒤 늘 실패하는 반복 영상은 FAILED 가 되지 않고 2초 간격으로 다시 열며 WARN 을 남긴다. 멈춘 FFmpeg 내려받기를 끊을 때 `Thread.interrupted()` 가 이미 와 있던 진짜 interrupt(종료)도 지운다. HUD `<audio autoplay>` 를 F1 로 2초 넘게 숨겼다 다시 보이는 것(처음부터 재생, 그 뒤 HUD 변경이 소리를 멈춤)은 GT 가 `tick(now+2000)` 으로 흉내만 낸다(R1 손 확인).
7. **브리지 줄 상한의 남은 것** — 일부 고침(F11f, 2026-12-06: 답이 아닌 넘친 줄은 확장이 출력 창에 알린다(`oversize`), `BridgeServer` javadoc, 가짜 서버의 `error` 리스너. 답 판정(줄 끝 `"id":N}`)과 큰 답 하나·32M 건너뛰기는 그대로, `lang` 줄이기는 하지 않는다(선택)). — 확인(F9i). 너무 긴 줄 가운데 응답이 아닌 것(상태·진단 이벤트)은 로그 없이 버린다. 응답인지는 줄 끝 64자의 `"id":N}` 로만 본다. 게임은 큐가 비었을 때 `MAX_QUEUED`(8M)보다 긴 응답 하나를 보내고, 확장은 32M 자보다 긴 줄을 끊지 않고 건너뛴다. `BridgeServer` 클래스 javadoc 의 `MAX_QUEUED` 문장이 낡았다. 통합 시험의 가짜 서버 소켓에 `'error'` 리스너가 없다. `lang` 응답에서 지금 언어와 같은 `en_us` 값을 빼면 응답이 반으로 준다(선택).
8. **8.9-7 은 더 재현되지 않는다** — 확인(F9b). `renderThreadPaintsWhileTheScriptWritesWithoutErrors` 는 F9 의 `:core:test` 전체 실행 세 번에서 약 2.5초에 통과했다.

### 8.17 F11a 대조 결과 (2026-12-05)

8.10~8.16 의 "고침" 표시가 없는 항목과 F10 작은 항목을 2026-12-05 의 develop(beta.5)과 대조했다. 코드는 바꾸지 않았다. 고칠 것은 [f11-plan.md](f11-plan.md) F11f 묶음으로 옮겼다.
뜻: **남음**(아직 그대로, F11f), **해결**(뒤 단계에서 풀림), **정함**(일부러 그렇게 둠, 할 일 없음), **손**(손 확인만 남음), **버림**(하지 않음, 이유).

| 항목 | 결과 | 근거 / F11f 묶음 |
|---|---|---|
| 8.10-1 내장 팩에도 modules 필터 | 해결 | F11f f1 |
| 8.10-2 컴포넌트 `<script>` 출처 팩 | 해결 | F11f f1 |
| 8.10-3 style 바인딩의 데이터 `url()` | 해결 | F11f f1 |
| 8.10-4 `ServerSync.server` 를 비우지 않음 | 해결 | F11f f2 |
| 8.10-5 `openUis` 가 앞 화면 id 를 남김 | 해결 | F11f f2 |
| 8.10-6 resync 뒤 번들 요청 경쟁 | 해결 | F11f f2 |
| 8.10-7 브리지 link 스레드·확인 창 겹침 | 해결 | F11f f5 |
| 8.10-8 `UiActions.unregister` 시그니처 | 버림 | 이미 공개(beta.1~5). `markServerUi` 테스트는 F11f f7(UiPacks GT: 열기·다시 읽기) |
| 8.10-9 설정 값의 `\"` 뒤 주석 따옴표 | 정함 | F11f f7 |
| 8.10-10 미디어 캐시 공유 위반 | 해결 | F11f f6 |
| 8.11-1 화면을 떠난 누름 상태 | 해결 | F11f f3 |
| 8.11-2 `closeLikeOriginal` 커서 되돌리기 시점 | 해결 | F11f f3 |
| 8.11-3 NeoForge 화면 층 Esc | 손 | 위키 한계에 적음. NeoForge 층 실행 확인만 |
| 8.11-4 NewDocs 분기 GameTest 없음 | 해결 | F11f f7 |
| 8.11-5 슬롯 자리 되돌리기 틈 | 해결 | F11f f3 |
| 8.11-6 모드 `onClose` 의 번들 호버 | 해결 | F11f f3 |
| 8.11-7 `ShadowScreen.init` 바뀐 뒤 분류 | 해결 | F11f f3 |
| 8.11-8 브리지 reload 가 컨테이너를 안 읽음 | 해결 | `UiContainerScreen.reloadNow()` 가 다시 읽고 true |
| 8.11-9 첫 키 판정 | 정함 | |
| 8.11-10 타이틀 검사 중복·`resized` 테스트 | 정함 | F11f f7 |
| 8.11-11 HUD 마우스 키 | 해결 | (a) NeoForge Alt+클릭·휠 손 확인(2026-12-06, Prism). (b)~(d) 정함 |
| 8.12-1 끝난 `animate()` 확정 | 정함 | |
| 8.12-2 `setStyle` 이 `!important` 를 지움 | 해결 | F11f f4 |
| 8.12-3 `StyleText` 의 엔티티 따옴표 | 해결 | F11f f5 |
| 8.12-4 시트 파서의 `{`·`;` | 해결 | F11f f4 |
| 8.12-5 조각 주소 한계 | 정함 | |
| 8.12-6 노드 예산 계산 | 일부 | F11f f4: 다시 채우기 시점은 그대로 |
| 8.12-7 미디어 `src` 속성·스타일 | 해결 | F11f f4 |
| 8.12-8 `ExternalImages` 남은 것 | 해결 | F11f f6 |
| 8.12-9 `MediaSources.info` 5초 재시도 | 해결 | F11f f6 |
| 8.12-10 셰이더 변형 컴파일 | 남음 | F10f 의 값 버퍼(`PackShaders`) 방식으로 둥근 모양·필터 값을 uniform 으로 옮길 수 있다. 선택(큰 것): F11f 에서 하지 않고 나중으로 미룸 |
| 8.12-11 NeoForge modifier 복사본 | 정함 | F11f f6 |
| 8.12-12 일시 정지 중 소리 칸 | 정함 | |
| 8.12-13 손 확인(R1) | 해결 | 손 확인(2026-12-06, Prism NeoForge): (a) FFmpeg 받는 동안 비었다가 다시 열지 않고 재생(소리 포함) (b) 개발 서버 `scripts = "optional"`, 허용 뒤 서버 팩에서 `<video>.src` 팩 경로는 바뀌고 `file:` 은 SecurityError (`<image>` 의 팩 경로는 문서대로 막힘) (c) border-radius 애니메이션·그라디언트·소리 칸 (d) Vulkan: 처음 2~3초 파이프라인 만들기 렉 뒤 정상 |
| 8.12-14 상태 규칙 애니메이션 | 정함 | |
| 8.12-15 작은 것 | 해결 | F11f f7 |
| 8.13-1 `overwriteArmed` 두 번째 변경 | 해결 | F11f f5 |
| 8.13-2 `extUndo` 상한 없음 | 해결 | F11f f5 |
| 8.13-3 200단계에서 실패한 편집 | 해결 | F11f f5 |
| 8.13-4 예전 임시 저장 이름 | 정함 | |
| 8.13-5 줄 맞추기 한도 | 정함 | |
| 8.13-6 작은 것(남는 `gt_autoname`) | 해결 | F11f f7 |
| 8.14-1 NeoForge 실행 확인 | 해결 | R1 NeoForge 클라이언트 확인(2026-11-28) |
| 8.14-2 IME·내레이터 손 확인 | 해결 | R1(2026-11-28) |
| 8.14-3 문서 리스너가 휠을 먹음 | 해결 | F11f f3 |
| 8.14-4 HUD 누름 기준 | 해결 | F11f f3 |
| 8.14-5 `%` 불투명도·각도 단위 보간 | 해결 | F11f f4 |
| 8.14-6 push/pop try/finally | 해결 | F11f f4 |
| 8.14-9 쌍둥이 짝짓기 | 정함 | |
| 8.14-10 덮개·툴팁 순서 | 해결 | F11f f3, F12e |
| 8.14-11 진단 비용·수명 | 정함 | F11f f4 |
| 8.14-12 `textEntryFocused` 읽기 전용 칸 | 해결 | F11f f3 |
| 8.14-13 `<shortcut>` 중괄호 | 정함 | F11f f7 |
| 8.14-14 스크립트·F8 안내 | 해결 | F11f f1 |
| 8.14-15 불안정한 GameTest | 해결 | F11f f7, F12e |
| 8.14-16 컨테이너 감시·글 입력 | 정함 | F11f f3, F12e(조합창) |
| 8.14-17 그리기 작은 틈 | 정함 | F11f f4 |
| 8.14-18 받아들이지 않은 리뷰 | 정함 | |
| 8.15-1 NeoForge 실행 확인 | 해결 | R1(2026-11-28)·F10e 손 확인 |
| 8.15-2 한 방향 바인딩 참거짓 선택자 | 정함 | 위키에 적음 |
| 8.15-3 참거짓 속성 읽기 | 해결 | F11f f4 |
| 8.15-4 `:required` 범위 | 해결 | F11f f4 |
| 8.15-5 ENUM 대소문자 | 해결 | F11f f4 |
| 8.15-6 `readonly` 틈 | 해결 | F11f f4 |
| 8.15-7 슬롯 태그 동작 변화 | 정함 | |
| 8.15-8 스타일로 새는 백엔드 속성 | 해결 | F11f f4 |
| 8.15-9 `<player-model>` | 정함 | |
| 8.15-10 위키 게시 시점 | 해결 | 위키 게시됨, F10e 의 access widener·`extraAreas()` |
| 8.16-1 전용 서버 손 확인 | 해결 | GT `DedicatedServer`, 두 로더 스모크 |
| 8.16-2 `ServerSync.set` 의 false·실패 답 | 해결 | F11f f2 |
| 8.16-3 폴더·zip 판정 | 정함 | |
| 8.16-4 렌더 작업 기한 | 정함 | |
| 8.16-5 HUD 레이어(NeoForge 이름) | 해결 | F11f f7. NeoForge 에서 바닐라 HUD 숨김·글자 HUD 손 확인(2026-12-06) |
| 8.16-6 영상 실패 셈 | 정함 | |
| 8.16-7 브리지 줄 상한 | 일부 | F11f f5 |
| 8.16-8 8.9-7 재현 안 됨 | 버림 | 더 재현되지 않음 |
| D21 `6-https-size` | 해결 | F11f f6: `MediaSources.resolve(src, kind)` |
| D23 `6-editor-scripts` | 해결 | F11f f7: 위키 Scripting·MC-Viewer |
| `7-remote-media-javadoc`·`7-media-players-javadoc`·`7-wrapper-comments` | 해결 | F11f f7 |
| D24·D29·8.6-10 | 해결 | 위키·F10b |

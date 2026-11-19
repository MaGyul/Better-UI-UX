# 코드 문제 목록 (위키 작성 중 발견)

GitHub Wiki 를 쓰면서([wiki-plan.md](wiki-plan.md)) 문서를 코드와 대조하다 찾은 코드 쪽 문제를 모았다.
위키에는 **지금 동작 그대로**("효과 없음", "소문자로 쓸 것" 등) 적었으므로, 여기 항목을 고치면 해당 위키 페이지도 같이 고친다(항목마다 "위키" 줄).
위키 작성이 끝난 뒤 따로 수정한다.

표시: **확인** = 코드를 직접 읽어 확인함, **추정** = 코드를 읽고 추정했지만 게임에서 재현하지 않음.

## 0. 배포 (릴리스 전에 먼저)

### 0.1 배포 jar 에 `api` 모듈 클래스가 없다 — 확인
- `fabric/build/libs/fabric-0.1.0-SNAPSHOT.jar`, 그 안의 `META-INF/jars/core-0.1.0-SNAPSHOT.jar`, `neoforge/build/libs/neoforge-0.1.0-SNAPSHOT.jar` 어디에도 `dev/magyul/betteruiux/api/`(`UiGfx`, `Cursor`, `DrawList` …)가 없다.
- `core/build.gradle.kts` 는 `api(project(":api"))` 로 의존하고 core 의 25개 파일이 쓰는데, Fabric 은 `include(project(":core"))` 만, NeoForge `tasks.jar` 는 core 출력만 합친다.
- 개발 실행·GameTest 는 클래스패스에 api 가 있어 드러나지 않는다. 빌드한 jar 를 개발 환경 밖에서 실행하면 `NoClassDefFoundError` 가 날 것으로 보인다(실행해 확인 필요).
- 고칠 방향: Fabric `include(project(":api"))`, NeoForge 는 api 출력도 합친다. 첫 GitHub Release 전에 배포 jar 를 깨끗한 인스턴스에서 실행해 본다.
- 위키: [Java API](../wiki/Java-API.md) "Depending on Better UI/UX"(의존할 jar 목록).

## 1. 보안

### 1.1 `<shortcut onPress>` 가 스크립트의 이벤트 속성 제한을 비켜 간다 — 확인(악용은 미시험)
- `core/.../script/ScriptDom.java:28` `EVENT_ATTRS = Set.of("onclick", "onchange", "onsubmit")`. 스크립트가 이 속성에는 `script:` 만 넣을 수 있다(433, 791행).
- `onPress`(`TagSpecs` 의 `shortcut`, `Type.ACTION`)는 목록에 없어서 스크립트가 `setAttribute('onPress', 'server:buy')` 나 `innerHTML` 로 `server:`/모드 동작을 넣을 수 있어 보인다.
- 고칠 방향: `EVENT_ATTRS` 를 하드코딩하지 말고 `TagSpecs` 에서 `Type.ACTION` 인 속성 전부(대소문자 무시)로 만든다. `onSubmit` 등 앞으로 늘어날 동작 속성도 함께 막힌다.
- 위키: [Scripting](../wiki/Scripting.md) "Limits and security".

### 1.2 서버가 `scripts = "off"` 여도 클라이언트 설정이 `allowScripts = true` 면 서버 화면 스크립트가 돈다 — 확인
- `backend-mc26/.../script/ScriptConsentClient.java:96` `scriptsAllowed()` 는 클라이언트 설정(`ALWAYS`)·이번 접속 허용·싱글플레이만 본다. 서버의 모드(`off/ask/require`)는 보지 않는다.
- `backend-mc26/.../sync/ServerConsent.java:61` `scriptsAllowed(UUID)` 는 어디서도 부르지 않는다.
- 스크립트를 보내는 것이 그 서버 자신이라 위험은 작지만, 설정 이름("서버는 스크립트를 쓰지 않는다")과 동작이 어긋난다. 서버가 `off` 를 알리면(동의 요청 패킷이나 번들 정보) 클라이언트가 그 접속에서는 스크립트를 끄게 한다.
- 위키: [Server Sync](../wiki/Server-Sync.md) "Script consent" 의 "unless the player set allowScripts = true".

### 1.3 `/uiux bridge` 가 `[editor] bridge = "off"` 를 무시한다 — 확인(보고 기준)
- `UiApi.bridgeCommand` 는 브리지가 꺼져 있으면 켜고 `linkedPacks` 도 적용한다. 브리지의 폴더 연결(`link`)은 자체 검사 없이 "브리지는 개발 중에만 켜진다" 에 기대고 있다.
- 고칠 방향: `bridge = "off"` 면 명령도 거절하거나, `link` 에 개발 모드 검사를 직접 둔다.
- 위키: [VS Code Extension](../wiki/VS-Code-Extension.md) "Connecting to the game".

## 2. 동작 버그

### 2.1 스크립트에서 `<audio>`/`<video>` 의 `src`·`poster` 를 바꾸면 `SecurityError` — 확인(보고 기준)
- `script-graal` 의 `30-dom.js` setter 가 `setAttribute` 를 부르고, `ScriptDom.checkAttr` 는 `src` 를 텍스처 id·스프라이트만 통과시킨다(`file:`, 팩 경로 거부). 원래 문서는 쓸 수 있는 속성이라고 했다.
- 고칠 방향: 미디어 요소의 `src`/`poster` 는 이미지·영상 주소 규칙(팩 상대 경로, `file:`, 핀 걸린 https)으로 검사한다.
- 위키: [Scripting](../wiki/Scripting.md) "Video and audio"(지금은 "파일마다 요소 하나를 쓰라" 고 안내).

### 2.2 한동안 안 그려진 문서의 미디어가 추적에서 빠진다 — 추정
- `MediaPlayers.tick()` 이 1.5초 넘게 안 그려진 문서의 Host 를 `DOCS` 에서 지우지만 `doc.mediaHost` 는 그 Host 를 계속 가리킨다. 다시 그려지면(HUD 에서 F1 끄기 등) `Host.frame()` → `scan()` 이 추적되지 않는 Host 에 플레이어를 다시 만든다.
- 결과: 처음부터 다시 재생, 나중의 `MediaPlayers.release(doc)` 가 못 찾아 소리가 안 멈춤, 스크립트 미디어 API(`playerOf()` null)가 멈춤.
- 고칠 방향: 지울 때 `doc.mediaHost = null` 로 끊거나, 다시 그릴 때 `DOCS` 에 다시 등록한다.
- 위키: [Images, Video and Audio](../wiki/Images-Video-Audio.md) 의 "안 그려진 영상은 이어서 재생" 문장.

### 2.3 Fabric: 다른 모드의 HUD 레이어 숨기기가 한 번 실패하면 다시 시도하지 않는다 — 추정
- `FabricHudLayers.wrap` 이 `HudElementRegistry.replaceElement` 보다 먼저 `WRAPPED.add(id)` 를 한다. replace 가 던지면(아직 등록 전 등) id 가 감싼 것으로 남는다.
- 또 `HudLayers.SEEN` 은 감싼 레이어만 채워서, Fabric 에서 `uiux:hud` 의 `layers()` 는 바닐라와 이미 감싼 레이어만 보인다.
- 위키: [HUD](../wiki/HUD.md) "Hiding the vanilla HUD".

### 2.4 크리에이티브 인벤토리가 `class:` id 로는 대체된다 — 추정
- `containerId()` 가 `CreativeModeInventoryScreen` 에 null 을 돌려줘 id 가 `class:net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen` 이 되고, 이를 막는 곳이 없다. 문서는 크리에이티브는 대체하지 않는다고 한다.
- 고칠 방향: `ScreenReplacer.intercept` 에서 명시적으로 뺀다.
- 위키: [Replacing Vanilla Screens](../wiki/Replacing-Vanilla-Screens.md) "Screen ids".

### 2.5 나중에 등록된 데이터 소스가 이미 열린 문서에 안 붙는다 — 추정
- `DataSources.bindTo` 가 문서를 열 때만 돈다. 모드가 늦게 등록한 소스는 열려 있는 문서(HUD 포함)가 다시 읽힐 때까지 안 보인다.
- 위키: [HUD](../wiki/HUD.md) "Data sources".

### 2.6 서버 발행·번들
- `Publisher.publish` 가 `dropBrokenPacks` 검사를 다시 하지 않아, 깨진 `manifest.json` 의 팩이 다음 재시작까지 저장·배포된다. — 확인(보고 기준)
- `server-ui/<이름>/` 과 `server-ui/<이름>.zip` 이 함께 있으면 둘 다 같은 `<이름>/…` 경로로 들어가 걷는 순서에 따라 이긴다(로컬은 폴더가 늘 이긴다). — 추정
- 낱개 화면 발행의 `collect()` 가 평범한 로컬 이름이 아닌 `<include src>`/`<link href>`(예: `packs:` 참조)를 건너뛰지 않고 "bad file name" 으로 거절한다. — 확인(보고 기준)
- 서버는 `server-ui/` 와 `[server]` 설정을 서버 시작 때 한 번만 읽는다(`ServerSync.loadBundle`, 다시 읽는 명령 없음). 손으로 고치면 재시작해야 한다. — 확인(보고 기준)
- 위키: [Server Sync](../wiki/Server-Sync.md).

## 3. 선언·검사는 되지만 효과가 없는 것

위키에는 "효과 없음" 으로 적었다. 구현하거나, 검사기·스키마에서 빼서 경고가 나게 한다.

### 3.1 UIML
- `<screen title>`: `TagSpecs` 에 선언만 있고 읽는 곳이 없다. — 확인
- `<hud use>`: 선언돼 있지만 `HudManager` 는 배경을 그리지 않는다(`UiScreen` 만 그린다).
- `textfield readonly`: `:read-only` 선택자만 바뀌고 입력은 그대로 된다.
- `required`: textfield/textarea 에만 선언돼, 다른 입력(select, checkbox …)에서는 동작하지만 lint 가 "모르는 속성" 이라고 경고한다.
- `<dialog modal="false">` 도 뒤를 어둡게 한다(`modal` 은 바깥 클릭을 막을지만 정한다). 의도인지 확인.
- 위키: [UIML Reference](../wiki/UIML-Reference.md), [Built-in Tags](../wiki/Built-in-Tags.md).

### 3.2 UICSS (`Stylesheet.KNOWN_PROPS`·검사기는 통과)
- `display: block | inline | inline-block | contents` — 엔진은 `none/flex/inline-flex/grid/inline-grid` 만 읽는다.
- `overflow: scroll | auto | clip` — `hidden` 만 자른다.
- `overflow-wrap` / `word-wrap` — 읽는 코드가 없다.
- `white-space: break-spaces`(pre 처럼 처리), `word-break: keep-all | break-word`(`break-all` 만 읽음).
- `border-style: double`(실선), `hidden`(폭 0).
- `background-repeat: space | round` — `repeat` 처럼.
- grid 트랙 `min-content`, `max-content`, `fit-content()` — `auto` 처럼.
- `text-shadow` — `none` 만 효과가 있고 나머지 값은 기본 그림자.
- `opacity` 의 `%` 값은 검사를 통과하지만 그리기에서 처리하는지 확인되지 않았다.
- `@media (prefers-reduced-motion)` — `MediaQuery.setReducedMotion` 을 부르는 백엔드가 없어 늘 false.
- 위키: [UICSS Reference](../wiki/UICSS-Reference.md).

## 4. 설정 파일·JVM 인자

- **JVM 덮어쓰기 키가 소문자여야 한다**: `UiConfig.java:168` `System.getProperty("betteruiux." + key.toLowerCase())`. `-Dbetteruiux.hotReload.enabled` 는 무시되고 `-Dbetteruiux.hotreload.enabled` 만 된다. 문서·Javadoc 은 `<섹션>.<키>` 라고 한다. 고칠 방향: 원래 키와 소문자 키를 모두 본다. — 확인
- **따옴표 안의 ` #` 도 주석으로 자른다**: `UiConfig.parse`. `scriptsMessage = "See #rules"` → `"See`. — 확인(보고 기준)
- **불린은 `true` 만 참**: `UiConfig.bool`. `enabled = on` 은 조용히 거짓이 된다(열거형 키는 `on` 도 받는다). — 확인(보고 기준)
- **다듬지 않는 값**: `media.remote` 는 대소문자·공백을 다듬지 않아 `"Off"` 가 pinned 로 처리되고, `config.toml` 의 `screens.foreignWidgets` 도 그렇다(`"Hide"` → 경고 없이 overlay. manifest 쪽은 다듬는다).
- **기본 파일에 없는 섹션**: `UiConfig.DEFAULT_TEXT` 에 `[server]`, `[scripting.storage]`, 스크립트 한도(`maxCallMillis` 등)가 없다. `ConfigScreen` Javadoc 의 "기본값은 DEFAULT_TEXT 와 같다" 도 `[server]` 에는 틀리다.
- **적용 시점이 키마다 다르다**: 화면 설정은 화면을 열 때, `[hud] ids` 는 설정 화면 저장이나 `/uiux packs reload` 때, `[editor] bridge`·`types` 는 시작할 때 한 번, `linkedPacks` 는 브리지가 켜질 때. 설정 화면의 "대부분 바로 적용" 안내를 맞추거나, 다시 읽게 한다.
- 위키: [Configuration](../wiki/Configuration.md), [Troubleshooting](../wiki/Troubleshooting.md).

## 5. 안내·메시지

- 동의를 거절한 서버 화면에서도 `ScriptBridge.attach` 가 "[scripting] enabled = true 로 켜라" 고 안내한다(서버 화면은 그 설정이 아니라 동의로 정해진다).
- `/serverui close`·`/serverui state` 는 결과를 알려 주지 않고, 모드 없는 플레이어에게는 `ServerSync.set` 이 조용히 아무것도 안 한다.
- FFmpeg 대체 로그(`MediaNatives`, "— 순수 Java 해독기를 씁니다")가 한국어로 고정돼 있다.
- VS Code 확장의 알림·진단·출력 채널("Better UI/UX: 게임 콘솔")·상태 표시줄 글이 한국어뿐이다(명령 제목은 영어). 기본 언어가 영어이므로 `package.nls` / `vscode.l10n` 으로 옮긴다.
- 확장 `betterUiux.unlinkFolder` 를 인자 없이 부르면 `workspacePacks()[0]`(작업 폴더의 가장 깊은 팩)을 끊는데, 연결된 팩이 아닐 수 있다.
- 폴더 연결 확인 창이 2분 지나면 이전 화면 대신 `setScreen(null)` 로 닫는다.
- 서버 화면·설정 화면·동의 창은 `editorEnabled=false` 로 만들어져, 에디터를 켜 두었어도 F8 이 "에디터가 꺼져 있다" 고 안내한다. "이 화면은 편집할 수 없다" 로 바꾼다.
- 대체된 컨테이너 화면(`UiContainerScreen`: 인벤토리·상자·화로)에는 에디터가 없어 F8 이 아무 반응이 없다. 안내라도 띄우거나 에디터를 붙인다.

## 5.5 Java API 의 틈

- `ServerSync.open(player, id, params)` 의 `params` 를 보내지만 `ClientSync.onOpenUi` 가 무시한다(위키는 `Map.of()` 를 넘기라고 안내).
- 서버 동작 처리기는 플레이어 UUID 문자열만 받고 공개된 조회 방법이 없어 모드가 `MinecraftServer` 를 따로 들고 있어야 한다.
- 등록한 클라이언트 동작(`UiActions`)이 서버가 연 화면에서도 불리고, 처리기가 그것을 구별할 공개 방법이 없다. 서버 화면에서 모든 모드 동작에 닿을 수 있다(보안 고려, 위키에 경고).
- 모드용 "문서 닫힘" 훅이 없다(`setOnClose` 는 내부용).
- `UiWidgets.register` 를 `TagSpec` 없이 부르면 자기 `BUILTIN` 집합만 거절하는데, 거기에 `checkbox`·`slider`·`textfield`·`select` 등이 없고, 백엔드가 등록한 태그(`mc-viewer`, `rich-text`, `item-slot` …)도 `put` 으로 덮어쓴다.
- `UiActions.register` 가 내장 `close` 를, `registerDataSource` 가 `player.health` 같은 내장 소스를 조용히 덮어쓴다.
- `ScriptModules.global().register(...)` 를 직접 부르면 `uiux:` 예약을 비켜 간다(`UiApi.registerScriptModule` 만 검사).
- `McI18n.component(msg)` 는 모드 자신의 키에 영어 대체가 없다(`I18n.englishPattern` 이 내장 `better_uiux` 문구만 안다).
- 위키: [Java API](../wiki/Java-API.md).

## 6. 작은 것·확인 필요

- https 주소의 크기 상한이 태그가 아니라 확장자를 따른다(`<audio src="https://….webm">` 는 영상 상한 64MB).
- `uiux:inventory` 의 `quickMove` 는 `FUNCTIONS` 에 있지만 Java 쪽 분기가 없고 JS 래퍼가 `click(index, 0, 'quick_move')` 로 바꿔 동작한다. 정리 대상.
- "에디터 안에서는 스크립트가 돌지 않는다" 는 문서 문장: `UiScreen.bind` 는 에디터와 상관없이 스크립트를 붙인다. 에디터 캔버스가 문서 사본을 쓰는지 확인.
- 툴팁의 `\n` 은 실제 줄바꿈 문자(`&#10;`, 번역 문자열의 `\n`)만 줄을 바꾼다. XML 에 친 글자 `\n` 도 받을지 결정.
- XSD/IDE 에서는 `class:이름` 이 정의되지 않은 XML 네임스페이스 접두어로 오류가 난다(게임은 받음). 위키는 `class.이름` 을 권한다. 스키마에 맞출지 결정.

## 7. 낡은 코드 주석

동작에는 문제없지만 고칠 때 같이 정리한다.

- `MediaPlayers` Javadoc: 끄는 값이 `"false"`, `"0"` 뿐이라고 하지만 `BuiltinWidgets.MediaAttrs.flag` 는 `off`, `no` 도 받는다.
- `RemoteMedia` Javadoc: 허용 응답 형식에 `application/ogg` 가 빠졌다.
- 스크립트 래퍼 주석: `game.info`(`versionText`), `screen.info`(`open`), `options.languages`(`label`) 필드가 빠졌다(코드와 `.d.ts` 는 맞다).

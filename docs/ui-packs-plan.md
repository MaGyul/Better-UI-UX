# UI 팩 — manifest.json 기반 팩 로딩 계획

> 이 문서가 기준 계획이다. 구현 중 설계가 바뀌면 코드보다 먼저 이 문서를 고친다. 진행 상황은 아래 체크리스트에 기록한다.
> 원본 요구사항: `docs/필요 작업.txt`

## 진행 체크리스트
- [x] 0. 계획 문서화 (이 문서)
- [x] 1. 소스 추상화 (`UiSource`, `LegacyDirSource`, `PackSource`)
- [x] 2. 참조 해석 (`UiRef`, `UiLocation`, 상대 경로 규칙)
- [x] 3. 팩 레지스트리 (`UiPacks`, `UiPack`, `PackManifest`)
- [x] 4. 로더 경로 교체 (UiDocumentLoader / UiExpander / ScriptBridge / 이미지 `uipack://`)
- [x] core 단위 테스트 (`UiPacksTest`, `PackRefTest`, 레거시 테스트 통과)
- [x] 5. 화면 / 에디터 / 핫리로드 (UiOpener, UiScreen, UiFileWatcher 재귀, EditorBackend, HudManager)
- [x] 6. 플랫폼 진입점 (Fabric / NeoForge 팩 경로·모드 팩 수집, 명령 greedyString, `/uiux packs`)
- [x] 7. 문서 (`docs/ui-packs.md`, uicss-reference / scripting / hud-and-images 갱신)
- [x] 인게임 검증: `UiPacksClientGameTest` (`./gradlew :fabric:runClientGameTest`)
- [x] NeoForge 컴파일 / NeoSmoke 확인 (팩이 없는 상태로 시작·종료까지 확인. NeoForge에서 실제 모드 팩·zip 팩을 여는 것은 게임에서 확인하지 않았다)

2차 — 서버 동기화 (설계는 맨 아래 "2차: 서버 동기화" 절)
- [x] S1. id 규칙 (`UiIds` 에 `/` 허용, `/serverui` 인자, `server` 네임스페이스 예약)
- [x] S2. 로컬 팩 화면을 서버가 열기 (`ClientSync.openServerUi` 가 팩 id 를 받는다)
- [x] S3. 서버가 팩을 배포 (`server-ui/<팩>/` → `server:<팩>`, 서버의 `uiuxpacks/` 와 모드 팩은 클라이언트에 없는 것만)
- [x] S4. 정책 (local-first / server-first 를 팩 단위로)
- [x] S5. 팩 발행 (`/uiux publish <팩 id>`, 에디터 Pub 버튼)
- [x] S6. 스크립트 동의 창 (서버가 스크립트 사용을 알리고, 접속 전에 허용/거절을 묻는다. 서버가 필수로 정하면 허용해야 접속. 모드 없는 클라이언트를 막을지는 서버 설정)
- [x] S7. 테스트 (core 동기화 테스트, GameTest 싱글플레이, `ServerSelfTest`)
- [x] S8. 문서 (`server-sync.md`, `ui-packs.md`, `scripting.md`)

2차 검증 결과 (2026-11-15, Minecraft 26.3 / Fabric)
- core: `PackSyncTest` 8개 포함 전체 통과. 16MB 에 가까운 발행을 게임과 같은 속도(틱당 4조각)로 흉내 내도 서버 수신 제한에 걸리지 않는다.
- 싱글플레이 GameTest(`UiPacksClientGameTest`): 서버 팩 받기·열기, 로컬 팩을 서버가 열기, 동의 창(필수/선택) 통과.
- 전용 서버(`PackSelfTest`, 실제 TCP): 팩 받기(없는 팩만), 서버가 팩 화면 열기, 번들 이미지, 12MB·157개 팩 발행 왕복(올리기+내려받기 17초, 내용 일치),
  번들 상한을 넘는 발행의 사전 거절, 동의 창 허용/거절, 필수 서버의 거절 → 접속 끊김, 선택 기억, `requireMod` 로 모드 없는 클라이언트 끊기 — 모두 통과.
- 확인하지 않은 것: NeoForge 에서의 팩 동기화·동의 창(컴파일과 스모크 실행만), `requireMod = false` 일 때 모드 없는 클라이언트가 접속되는지(이번에 다시 돌리지 않았다),
  동의 제한 시간(2분), LAN 손님, 여러 클라이언트가 동시에 받는 경우.

구현 순서: 1 → 2 → 3 → 4 → core 테스트 → 5 → 6 → 7 → 인게임 검증. 단계를 끝낼 때마다 위 항목을 `[x]`로 바꾼다.

## 구현하면서 바뀐 설계
계획 본문(아래)과 다르게 구현한 부분. 본문은 처음 계획 그대로 두고 여기에 차이를 적는다.

- **`UiSource` 의 모양**: `read/list` 대신 `readText`, `resolve(fromPath, ref)`, `readScript`, `idOf`, `screenIds`, `file`, `globalStyles`, `assetUrl`, `absoluteRef` 로 구성했다.
  참조 해석을 소스가 맡아서 로더(`UiDocumentLoader`, `UiExpander`)는 기존 폴더와 팩을 구분하지 않는다. `LegacyDirSource` 는 `UiSources` 에 위임한다(규칙 변경 없음).
- **이미지 주소 바꾸기**: 문서 트리의 속성을 전부 다시 쓰지 않는다. 에디터가 속성 원문을 보여 주고 고치기 때문이다.
  - 스타일시트(.uicss, `<style>`)는 파싱 전에 텍스트에서 `url()` / `src:` 를 그 시트 위치 기준으로 `uipack://` 로 바꾼다(`PackAssets.rewriteCss`).
  - 메인 문서의 요소 속성(`src`, `style`, `url(` 이 든 값)은 트리를 건드리지 않고 `StyleResolver` 가 스타일을 계산할 때 바꾼다(`UiDocument.setInlineAssets`).
  - include 로 들어온 조각만 끼워 넣기 전에 속성을 직접 바꾼다(`PackAssets.absolutize`). `<link href>` / `<script src>` 는 `ns:pack/path` 절대 참조로 바꾼다.
  - `Backgrounds.java` 는 고치지 않았다. `uipack://` 주소는 콜론이 있어 그대로 통과하고, `ExternalImages` / `ExternalVideos` 의 `handles` 가 받는다.
- **id 해석**: `ns:pack/path` 에서 `.uiml` 을 생략했을 때 `path.uiml` 이 없고 `path/index.uiml` 이 있으면 그 파일을 연다(요구사항의 `folder_test/` 예시).
  열린 문서의 id 는 정규화한다(`packs:x` → `packs:x/index`).
- **zip**: `manifest.json` 이 최상위에 없고 최상위 폴더가 하나뿐이면 그 폴더를 루트로 본다(폴더째 압축한 zip).
  다시 스캔할 때 바뀌지 않은 zip(수정 시각·크기 동일)은 닫지 않고 그대로 쓴다.
- **NeoForge 모드 팩**: 26.3 의 FML 에는 `IModFile.findResource` 가 없다. `getContents().visitContent("uiux", …)` 로 `uiux/` 가 있는 모드만 고른 뒤
  `getContentRoots()` 의 폴더는 그대로, jar 는 zip 파일 시스템으로 열어서 쓴다(`UiApi.modRoots`).
- **명령 자동 완성**: 후보 목록(`UiApi.screenIds`)은 2초 동안 캐시한다(글자를 칠 때마다 팩 폴더를 훑지 않게).
- **HUD**: 감시자는 HUD 문서가 있는 폴더/팩마다 하나씩 둔다. `/uiux packs reload` 는 HUD 목록도 다시 읽는다.

### 2차(서버 동기화)에서 바뀐 것
- **서버 번들 만들기는 core 로**: `core/.../sync/ServerBundleBuilder` 가 `server-ui/`(zip 풀기, 틀린 팩 빼기)와 `_packs/`(상한을 넘는 팩 통째로 빼기)를 모으고, 발행 사전 확인(`checkPublish`)도 한다. 단위 테스트가 되게 하려는 것이다.
- **"없는 팩만 받기"**: `ClientSyncCore.BundleCache.wanted(path)` 로 요청 목록에서 뺀다. 건너뛴 팩 구성이 바뀌면(로컬 팩을 지웠거나 새로 넣음) 다시 받아야 하므로,
  클라이언트 캐시가 `offered.txt` / `skipped.txt` 를 같이 저장하고 구성이 달라졌으면 번들 해시를 비워서 보낸다(서버가 목록을 다시 보낸다).
- **캐시가 최신일 때의 통지**: 서버는 해시가 같으면 목록을 보내지 않아 `onBundleReady` 가 불리지 않는다. 서버 팩 등록을 위해 `Listener.onBundleCurrent()` 를 더했다.
- **서버 팩은 직접 열 수 없다**: `/uiux open server:…` 은 거절한다(`UiOpener`). 서버 화면으로 열려야 스크립트 동의와 서버 동작이 맞게 적용된다. 자동 완성, 빈 에디터 목록, HUD 에서도 뺀다.
- **동의 창의 서버 주소**: 설정 단계에서는 `Minecraft.getCurrentServer()` 가 비어 있다(플레이 단계의 연결에서 읽기 때문). 설정 단계 패킷 리스너의 `serverData` 필드를 직접 읽고,
  못 읽으면 접속한 주소를 키로 쓴다(NeoForge 는 `ctx.connection().getRemoteAddress()` 를 넘긴다). 처음 구현에서는 선택이 기억되지 않았고, 전용 서버 시험에서 발견해 고쳤다.
- **동의 제한 시간**: 설정 작업의 `tick()` 으로 센다(로더별 타이머를 두지 않는다). `ServerConsent.Task` 하나를 두 로더가 같이 쓴다.
- **답의 값**: 허용/거절 둘이 아니라 거절 사유(설정에서 끔, 런타임 없음)를 구분한다. 필수 서버가 접속을 끊을 때 사유에 맞는 문구를 보여 준다.
- **`[scripting] enabled`**: 서버 화면의 스크립트에는 더 이상 보지 않는다(코드는 원래도 `server.allowScripts` 만 봤다).
- **전용 서버 시험**: 기존 `ServerSelfTest` 를 넓히지 않고 `PackSelfTest`(`-Dbetteruiux.selftest.packs=allow|deny|nomod`)를 따로 두었다.
  개발용 실행 폴더(`fabric/run`)의 기존 시험 준비물이 옛 형식(`server-ui/*.xml`, 빈 `ops.json`)이라 그대로는 돌지 않기 때문이다. 시험을 돌리는 스크립트가 준비물을 만들고 끝나면 되돌린다.
  개발용 속성 `-Dbetteruiux.packsdir=<경로>` 로 클라이언트의 팩 폴더를 바꿔 "서버에만 있는 팩" 을 만든다(개발 실행은 서버와 클라이언트가 같은 폴더를 쓴다).
- **NeoForge**: 컴파일만 확인했다. 팩 동기화와 동의 창을 NeoForge 게임에서 돌려 보지는 않았다.
- **동의 창의 위치**: 처음에는 기본 제공 화면(`assets/better_uiux/ui/server_consent.uiml`)이었는데, 이 모드의 모드 팩 `better_uiux:consent`(리소스 `uiux/consent/`: `manifest.json`, `index.uiml`, `assets/css/main.uicss`)로 옮겼다.
  아래 S6 본문의 `server_consent.uiml` 은 이 팩의 `index.uiml` 을 가리킨다. 서버는 이 모드 자신의 팩(`better_uiux:…`)을 배포하지 않는다.

## 배경
지금은 `.uiml/.uicss/.uijs`를 `config/better-uiux/ui/` 평면 폴더에서만 읽는다(`UiSources.validName`은 `/`와 `:`를 거부하고, 없으면 classpath `assets/better_uiux/ui/`로 폴백한다). `docs/필요 작업.txt`의 요구사항은 다음과 같다.
- 기존 `config/better-uiux/ui` 방식은 **그대로 유지**한다.
- 웹처럼 폴더 구조를 가진 **UI 팩**을 추가한다(`manifest.json`, `index.uiml`, `assets/css`, `assets/js`, 하위 폴더 등).
- 로드 방식은 세 가지다.
  - 모드: jar 안의 `uiux/<folder>`(소스상 `resources/uiux/<folder>`), id는 `modid:<folder>`
  - zip / 폴더: `<게임폴더>/uiuxpacks/<file|folder>`, id는 `packs:<file|folder>`
- 어느 방식이든 `manifest.json`을 먼저 읽고 구조를 판단한다.
- `<ns>:<pack>/path/file.uiml`처럼 팩 안의 특정 파일도 열 수 있다.

확정된 선택:
- **이미지 참조**: 팩 안에서는 상대 경로만 팩 파일로 해석한다. `ns:...`는 지금처럼 MC 텍스처다.
- **에디터 / 핫리로드**: 디렉터리로 존재하는 팩(폴더 팩, 개발환경 모드 팩)은 편집과 감시를 지원한다. zip 팩과 jar 안의 모드 팩은 읽기 전용이다.
- **manifest**: 확장 스키마(`format, name, version, description, entry, styles, hud, dependencies`)를 쓴다.

## 설계

### 1. 소스 추상화 (core, MC 무관)
신규 파일: `core/src/main/java/dev/magyul/betteruiux/core/doc/source/`

- **`UiSource` 인터페이스**
  - 메서드: `Optional<byte[]> read(String path)`, `Optional<String> readText(path)`, `List<String> list(String ext)`, `boolean writable()`, `Optional<Path> watchRoot()`, `String key()`(캐시/NewDocs 키), `void write(path, text)`
- **`LegacyDirSource(Path userDir)`**
  - 기존 동작을 그대로 옮긴다. 평면 이름과 `validName`을 쓰고, classpath 폴백을 유지한다.
  - 기존 `UiSources` 메서드는 이 클래스로 위임만 하게 남겨 호출부 호환을 지킨다.
- **`PackSource(UiPack pack)`**
  - `java.nio.file.Path` 루트 하나로 세 방식을 모두 처리한다.
    - 폴더 팩: 그 디렉터리
    - zip 팩: `FileSystems.newFileSystem(zip)`의 루트
    - 모드 팩: 플랫폼이 넘겨준 `Path`(Fabric `ModContainer.findPath`, NeoForge `IModFile.findResource`는 jar 안에서도 `Path`를 준다)
  - 경로는 정규화하고 `..`가 루트를 벗어나면 거부한다. 허용 문자는 `[A-Za-z0-9_./-]`이고 길이는 제한한다.
  - `writable()` / `watchRoot()`는 루트의 FileSystem이 기본 FS일 때만 true / 값이 있다.

### 2. 참조 해석: `UiRef` / `UiLocation`
- **`UiRef.parse(String id)`**
  - `:`이 없으면 레거시 id(기존 그대로)다.
  - `ns:pack`이면 manifest의 `entry`(기본값 `index.uiml`)를 연다.
  - `ns:pack/a/b.uiml`(`.uiml` 생략 가능)이면 그 파일을 연다.
  - `ns`가 `packs`이면 uiuxpacks 팩이고, 그 밖에는 모드 id다. `packs`는 예약어이므로 그 id를 쓰는 모드는 경고 후 무시한다.
- **`UiLocation(UiSource source, String path)`**
  - 문서·시트·include·스크립트를 읽을 때 **그 파일이 있는 위치**를 함께 넘긴다.
  - 해석 규칙:
    - `href="x.uicss"`: 현재 파일의 폴더 기준 상대 경로
    - `/assets/css/x.uicss`: 팩 루트 기준
    - `ns:pack/path`: 다른 팩(자기 자신 또는 `dependencies`에 선언된 팩만 허용, 그 외는 경고)
  - 레거시 소스에서는 기존처럼 평면 이름으로 해석한다.

### 3. 팩 레지스트리
신규 파일: `core/.../doc/source/UiPacks.java`, `UiPack.java`, `PackManifest.java`

- **`PackManifest.parse`**: 기존 `core/.../script/Json.java`의 `Json.parse`를 재사용한다.
  - 각 필드 검증: `format == 1`이어야 하고, 나머지는 경고와 함께 기본값을 쓴다.
  - 알 수 없는 키는 무시한다.
- **`UiPacks.rescan(Path packsDir, List<ModPackRoot> modRoots)`**
  - `packsDir`: `<gameDir>/uiuxpacks`. 폴더가 없으면 생성한다.
  - 하위 폴더나 `.zip` 중 `manifest.json`이 있는 것만 등록한다. id는 확장자를 뺀 파일/폴더 이름이다.
  - 모드: `modRoots`는 `(modid, Path uiuxDir)` 목록이다. 그 하위 폴더 중 `manifest.json`이 있는 것을 등록한다.
  - 다시 스캔할 때는 이전 zip FileSystem을 닫는다.
  - `manifest.json`이 없거나 형식이 잘못된 팩은 건너뛰고 로그를 남긴다.
- **manifest 필드 처리**
  - `styles`: 이 팩의 모든 문서 시트 앞에 붙는다(우선순위 가장 낮음).
  - `hud`: HudManager의 HUD id 목록에 `ns:pack/<path>`로 더한다.
  - `dependencies`: 없는 팩이 있으면 경고만 하고, 팩 사이 참조 허용 목록으로 쓴다.

### 4. 로더 경로 교체 (`Path userDir` → `UiLocation`)
- **`UiDocumentLoader`**
  - `load(UiLocation, TextMetrics)`와 `loadText(UiLocation, xml, text)`를 추가한다. 기존 `Path` 오버로드는 `LegacyDirSource`로 감싸 위임한다.
  - `addSheet`와 `collect`는 시트마다 자신의 위치를 들고 다녀서, `@import`가 해당 시트 기준으로 해석되게 한다.
  - manifest `styles`를 맨 앞에 넣는다.
- **`UiExpander`**: `<include src>`를 include한 파일 기준으로 해석한다. 중첩 include도 각자 자기 기준이며, 순환 검출 키는 정규화된 전체 경로다.
- **`ScriptBridge.read`** (`backend-mc26/.../ScriptBridge.java:223`): `ScriptHost.loadScripts(Function)`에 `UiLocation` 기반 reader를 넘긴다. GraalScriptRuntime의 샌드박스(IO 없음)는 그대로 둔다.
- **이미지 / 비디오** (팩 문서만 해당)
  - 로드 시점에 상대 `url(...)`와 `<image/video src>`를 내부 스킴 `uipack://<ns>/<pack>/<path>`로 다시 쓴다.
  - 해당 위치: `Backgrounds.java:28-40` 경로와 UiExpander 이후 노드 속성 처리
  - `ExternalImages` / `ExternalVideos`의 `readBytes`가 `ns:` 텍스처 검사보다 **먼저** `uipack://`를 처리해 `UiPacks`에서 바이트를 읽는다(LRU 캐시 키도 동일).
  - `ns:` 형식은 기존처럼 MC 텍스처로 남는다.

### 5. 화면 / 에디터 / 핫리로드 (backend-mc26)
- **`UiOpener.open`**: `UiSources.validId` 검사 대신 `UiRef.parse`를 쓴다. 팩 id면 `UiPacks`에서 `UiLocation`을 얻어 `UiScreen`에 넘긴다. 레거시 경로는 변경하지 않는다.
- **`UiScreen`**: 보관하던 `userDir` 대신 `UiLocation`(또는 `UiSource` + 경로)을 보관한다.
  - `switchEditor` / `reload`도 같은 값을 쓴다.
  - `userDir.getParent()`로 baseDir를 얻던 부분(`UiScreen.java:213`)은 baseDir를 따로 넘기게 바꾼다.
- **`UiFileWatcher`**
  - 재귀 감시 옵션을 추가한다. 하위 디렉터리를 등록하고, 새로 생긴 디렉터리도 등록한다.
  - 소스의 `watchRoot()`가 있을 때만 시작한다.
  - 레거시 폴더는 지금처럼 평면 감시를 유지한다.
- **`EditorBackend` / `EditorHost`**
  - 화면 목록에 소스의 `list(".uiml")`를 쓴다(팩은 재귀).
  - 저장은 `writable()`일 때만 허용한다. 읽기 전용이면 "읽기 전용 팩입니다"라고 안내하고 저장을 비활성화한다.
  - `NewDocs` 키는 `source.key()|path`로 한다.
  - 이미지 피커와 autosave는 기존 `config/better-uiux/` 위치를 그대로 쓴다.
- **`HudManager`**: `config.toml`의 `[hud] ids`에도 팩 id를 허용하고, manifest `hud` 항목을 합친다.

### 6. 플랫폼 진입점
- **Fabric** (`fabric/.../BetterUiuxFabricClient.java`)
  - 경로: `FabricLoader.getGameDir().resolve("uiuxpacks")`
  - 모드 팩: `getAllMods()`의 각 컨테이너에 `findPath("uiux")`를 호출하고, 디렉터리이면 `ModPackRoot(id, path)`로 등록한다.
- **NeoForge** (`neoforge/.../BetterUiuxNeoForgeClient.java`)
  - 경로: `FMLPaths.GAMEDIR`
  - 모드 팩: `ModList.get().getModFiles()`마다 `getFile().findResource("uiux")`를 호출하고, 모드 id는 `getMods()`에서 가져온다.
- **`UiApi.init`**: 시그니처를 `UiApi.init(baseDir, packsDir, modRoots)`로 확장하고, 내부에서 `UiPacks.rescan`을 호출한다.
- **명령**
  - `/uiux open|edit <id>`의 인자를 `StringArgumentType.word()`에서 `greedyString()`으로 바꾼다. word()는 `:`와 `/`를 받지 못한다.
  - 레지스트리 기반 자동완성을 단다. 팩 id와 각 팩의 `.uiml` 경로를 제안한다.
  - `/uiux packs`(목록), `/uiux packs reload`(다시 스캔)를 추가한다.
- **1차 범위 밖**: 서버 동기화(`ClientSync`, `/serverui`, `Bundle.checkPath`)는 1차에서 바꾸지 않았다. 2차 작업으로 맨 아래 "2차: 서버 동기화" 절에 계획을 적었다.

### 7. 문서
- 신규 `docs/ui-packs.md`: 구조 예시, manifest 스키마, id 규칙, 상대 경로 규칙, 읽기 전용 조건, 이미지 규칙
- 갱신: `uicss-reference.md`(경로 절), `scripting.md`(`<script src>` 해석), `hud-and-images.md`(팩 이미지, 팩 HUD)

## 주요 수정 파일
- **core**
  - `doc/UiSources.java`, `doc/UiDocumentLoader.java`, `doc/UiExpander.java`, `doc/UiFileWatcher.java`
  - `render/Backgrounds.java`
  - 신규 `doc/source/*`
- **backend-mc26**
  - `UiOpener.java`, `UiScreen.java`, `HudManager.java`, `ScriptBridge.java`
  - `EditorBackend.java`, `NewDocs.java`
  - `ExternalImages.java`, `ExternalVideos.java`, `UiApi.java`
- **플랫폼**: fabric/neoforge의 Client 진입점(명령 인자 변경 포함)

## 검증
- **core 단위 테스트** (신규 `core/src/test/.../doc/source/UiPacksTest.java`, `PackRefTest.java`, JUnit 5 + `@TempDir`)
  - 폴더 팩: 요구사항 예시 구조(`assets/css/main.uicss`, `assets/js/main.uijs`, `folder_test/index.uiml`, `file_test.uiml`, `index.uiml`)를 만들고 다음을 확인한다.
    - `packs:test`는 `index.uiml`을 연다.
    - `packs:test/folder_test`와 `packs:test/folder_test/index.uiml`이 같은 파일로 해석된다.
    - `packs:test/file_test.uiml`이 열린다.
  - zip 팩: 같은 구조를 테스트 안에서 zip으로 묶어 같은 결과가 나오는지, `writable()==false`인지 확인한다.
  - 모드 팩: `ModPackRoot("mymod", dir)`로 `mymod:test`가 열리는지 확인한다.
  - 상대 경로: `folder_test/index.uiml` 안의 `../assets/css/main.uicss`, `/assets/...`, 중첩 `@import`, include
  - 경로 탈출: `../../x`, 절대 경로, 선언하지 않은 팩 사이 참조는 경고가 나오는지 확인한다.
  - manifest 오류: `manifest.json` 없음, `format` 불일치, `styles`/`dependencies` 처리
  - 레거시: 기존 `UiDocumentLoaderTest`, `UiExpanderTest`, `AtRulesTest`가 변경 없이 통과해야 한다.
- 실행: `./gradlew :core:test :script-graal:test`, 그리고 `./gradlew build`(fabric/neoforge 컴파일)
- **인게임: Fabric Client GameTest**
  - 신규 `fabric/src/gametest/java/dev/magyul/betteruiux/fabric/test/UiPacksClientGameTest.java`를 만든다. `EditorClientGameTest` 패턴을 따른다: `FabricClientGameTest`, `ctx.worldBuilder().create()`, `runOnClient`, `takeScreenshot`, `check`.
  - `fabric/src/gametest/resources/fabric.mod.json`의 `fabric-client-gametest` 엔트리에 이 클래스를 추가한다.
  - 테스트 데이터 준비
    - 테스트 모드(`better-uiux-test`)의 리소스에 `fabric/src/gametest/resources/uiux/gt_modpack/`(manifest + `index.uiml`)를 넣는다. 실제 모드 jar/리소스 경로에서 `better-uiux-test:gt_modpack`이 열리는지 검증하는 용도다. 모드 id에 `-`가 들어가므로 ns 정규식은 `[a-z0-9_.\-]`를 허용해야 한다.
    - `runTest` 시작 시 `FabricLoader.getGameDir().resolve("uiuxpacks")`에 폴더 팩 `gt_folder`(요구사항 예시 구조)와 zip 팩 `gt_zip.zip`을 코드로 쓰고 `UiPacks.rescan`을 호출한다.
  - 시나리오
    1. `UiOpener.open("packs:gt_folder")`: 화면이 `UiScreen`이고, `assets/css/main.uicss`의 스타일과 `assets/js/main.uijs`의 결과(스크립트가 켜진 경우)가 반영됐는지 DrawList / 요소 상태로 확인하고, 스크린샷을 남긴다.
    2. `packs:gt_folder/folder_test`와 `packs:gt_folder/file_test.uiml`이 열리는지, `folder_test` 안의 상대 경로 `../assets/...`가 해석되는지 확인한다.
    3. `packs:gt_zip`과 `better-uiux-test:gt_modpack`이 열리는지 확인한다.
    4. 상대 경로 이미지 `url(assets/img/a.png)`가 `uipack://`로 로드되는지(그리기 명령에 텍스처가 있는지) 확인한다.
    5. 핫리로드: 폴더 팩의 `main.uicss`를 수정한 뒤 몇 틱 기다리면 반영되는지 확인한다.
    6. 에디터: 폴더 팩을 열어 저장하면 파일이 바뀌는지, zip 팩을 열면 저장이 막히고 상태 메시지에 "읽기 전용"이 나오는지 확인한다.
    7. 명령: 클라이언트 명령으로 `/uiux open packs:gt_folder/file_test.uiml`(greedyString 인자)과 `/uiux packs`를 실행해 확인한다.
  - 실행: `./gradlew :fabric:runClientGameTest`. 스크린샷은 `fabric/build/run/clientGameTest/screenshots`에 저장된다.
- NeoForge는 컴파일과 `NeoSmoke` 수준만 확인한다. 같은 GameTest 인프라가 없기 때문이다.

## 2차: 서버 동기화

### 배경
1차에서 팩 화면은 클라이언트 로컬 전용으로 두었다. 지금 서버 동기화는 평면 구조만 다룬다.
- 서버 번들(`config/better-uiux/server-ui/`)은 하위 폴더를 실어 보낼 수는 있지만(`Bundle.checkPath`), 클라이언트가 `LegacyDirSource` 로 읽어서 화면·스타일·include 는 최상위 파일만 쓸 수 있다.
- `/serverui open <플레이어> <id>` 의 id 는 `word()` 인자이고, 클라이언트는 `UiSources.validId` 로 검사해서 `:` 와 `/` 가 든 팩 id 는 거절된다(`ClientSync.openServerUi`).
- `/uiux publish <id>` 는 `ui/<id>.uiml` 과 그 문서가 쓰는 평면 파일만 올린다(`ClientSync.publishUi`).
- 번들 안의 이미지/영상은 `file:` 로 쓸 수 없다(`server-sync.md` 의 "알려진 한계").

목표는 세 가지다.
1. 서버가 **클라이언트에 이미 있는 팩**의 화면을 열 수 있다(서버 값·서버 동작 포함).
2. 서버가 **팩을 통째로 배포**하고 그 화면을 열 수 있다. 팩 안의 상대 경로(스타일·include·이미지)가 그대로 동작한다.
3. 에디터에서 **폴더 팩을 서버로 발행**할 수 있다.

4. 서버 화면의 스크립트를 **설정 파일을 고치지 않고** 켤 수 있다. 접속할 때 확인 창으로 허용/거절을 묻고, 서버는 허용을 접속 조건으로 걸 수 있다.

기존 평면 서버 화면(`server-ui/<id>.uiml`, `/serverui open <플레이어> shop`)은 그대로 동작해야 한다.

### S1. id 규칙
- **`UiIds.valid`** (`core/.../sync/UiIds.java`): 허용 문자에 `/` 를 더한다. 그래야 `packs:shop/pages/buy` 같은 id 가 프로토콜을 통과한다.
  - `..` 가 든 id 는 거절한다. 팩 경로는 받는 쪽이 `PackSource.normalize` 로 다시 검사한다.
  - 프로토콜 버전(`SyncLimits.PROTOCOL`)은 올리지 않는다. 메시지 형식은 그대로이고, 예전 클라이언트는 `/` 가 든 id 를 "잘못된 화면 id" 로 거절할 뿐이다.
- **`server` 네임스페이스 예약**: 서버가 배포한 팩은 `server:<팩>` 이다. `packs` 와 같이 모드 id 로는 쓸 수 없게 `UiPacks.rescan` 에서 막는다.
- **`/serverui open|close`** (`ServerCommands.java`): id 인자를 `word()` 에서 `greedyString()` 으로 바꾼다. id 가 마지막 인자라 문제없다.
- 서버 쪽 id 검사(`ServerSyncCore.open`)는 `UiIds.valid` 만 쓰므로 따로 고칠 것이 없는지 확인한다. 평면 id 는 `server-ui/<id>.uiml` 이 번들에 있는지, 팩 id 는 S2/S3 의 규칙으로 본다.

### S2. 로컬 팩 화면을 서버가 열기
서버가 `/serverui open Dev packs:shop/pages/buy` 또는 `mymod:shop` 을 보낸다. 모드가 양쪽에 깔려 있고 그 모드가 팩을 갖고 있는 경우가 대표적이다.

- **`ClientSync.openServerUi`**: id 가 팩 참조(`UiRef.parse(id) != null`)이고 네임스페이스가 `server` 가 아니면 `UiPacks.locate(id)` 로 위치를 얻는다.
  - 팩이나 파일이 없으면 "서버가 연 화면을 찾을 수 없습니다" 를 보여 주고 `c.closedUi(id)` 로 서버에 닫힘을 알린다(서버가 그 화면의 동작을 기다리지 않게).
  - 화면은 `UiScreen(title, id, loc, baseDir, …)` 생성자로 만들고 옵션은 지금 서버 화면과 같다(`serverUi = true`, 에디터 꺼짐, 스크립트는 `server.allowScripts`).
- **문서 id**: 서버가 보낸 id 를 그대로 쓴다(정규화하지 않는다). 서버는 자기가 보낸 id 로 동작과 닫힘 통지를 추적하기 때문이다.
  `UiOpener` 는 정규화한 id 를 쓰므로, 팩 위치를 찾는 부분만 공유하고 id 는 따로 넘긴다.
- **보안**: 서버는 클라이언트에 이미 있는 화면을 띄울 뿐이고 파일을 보내지 않는다. 스크립트는 로컬 팩이라도 서버가 연 화면에서는 그 서버에 대한 스크립트 동의(S6)를 따른다.

### S3. 서버가 팩을 배포
- **서버 번들** (`ServerSync.loadBundle`): `server-ui/<폴더>/manifest.json` 이 있으면 그 폴더가 팩이다. 지금처럼 `server-ui/**` 를 통째로 번들에 싣되 두 가지를 바꾼다.
  - `Bundle.checkPath`: 파일 이름이 정확히 `manifest.json` 인 경우를 허용한다(다른 `.json` 은 계속 거절).
  - 서버 시작 때 각 팩의 manifest 를 `PackManifest.parse` 로 검사하고, 틀린 팩은 로그에 남기고 번들에서 뺀다.
- **zip 은 서버에서 풀어서 싣는다**: `server-ui/<이름>.zip` 은 서버가 읽을 때 `<이름>/…` 경로의 파일들로 펼쳐 번들에 넣는다. 클라이언트는 폴더 팩만 받는다(바뀐 파일만 받는 기존 방식이 그대로 통한다).
- **클라이언트 캐시**: 파일은 지금처럼 `server-cache/<서버>/files/<팩>/…` 에 저장된다(`ClientSync.DiskCache` 는 하위 폴더를 이미 다룬다).
- **레지스트리 등록** (`UiPacks`): 서버 팩 루트를 따로 받는 API 를 둔다.
  - `UiPacks.setServerRoot(Path filesDir)`: 그 폴더의 하위 폴더 중 `manifest.json` 이 있는 것을 `server:<폴더>` 로 등록한다. `null` 이면 서버 팩을 모두 지운다.
  - 번들을 다 받았을 때와(`ClientSyncCore` 의 완료 콜백) 접속을 끊을 때(`ClientSync.onDisconnect`) 부른다.
  - 서버 팩은 `UiPack.Kind.SERVER` 로 두고 **항상 읽기 전용**이다(캐시 폴더는 쓸 수 있는 폴더지만 편집 대상이 아니다). 감시는 켠다(번들이 갱신되면 열린 화면이 다시 읽힌다).
  - manifest 의 `hud` 는 서버 팩에서는 **무시한다**. 서버가 접속만으로 HUD 를 띄우게 하지 않는다.
  - `dependencies` 는 `server:` 팩만 허용한다. 서버가 클라이언트의 로컬 팩 파일을 끌어다 쓰게 하지 않는다.
- **서버의 `uiuxpacks/` 와 모드 팩: 클라이언트에 없는 것만 받는다**
  - 서버도 클라이언트와 같은 방법으로 팩을 찾는다(서버 게임 폴더의 `uiuxpacks/` 폴더·zip, 서버 모드의 `uiux/<폴더>`). 이 팩들은 **원래 id 그대로**(`packs:<이름>`, `<modid>:<폴더>`) 배포한다.
    그래야 `/serverui open Dev mymod:shop` 이 그 팩을 가진 클라이언트(S2)와 받은 클라이언트에서 똑같이 동작한다.
  - 번들 안에서는 예약한 최상위 폴더 아래에 둔다: `_packs/<ns>/<팩>/…`. 경로에 `:` 를 쓸 수 없기 때문이다(`Bundle.checkPath`). `server-ui/` 에 `_packs` 라는 폴더가 있으면 무시하고 경고한다.
  - **"없는 것만" 은 클라이언트가 고른다.** 서버의 번들 목록(`BundleManifest`)은 모두에게 같고, 클라이언트는 원래도 필요한 파일만 요청한다(`BundleNeed`).
    클라이언트는 `_packs/<ns>/<팩>/` 아래 파일 중 **자기에게 그 id 의 팩이 이미 있는 것**(`UiPacks.get`)을 요청 목록에서 뺀다. 프로토콜은 바뀌지 않는다.
    - 캐시가 최신인지 보는 비교(`Bundle.missing`, 번들 해시)는 이렇게 뺀 파일을 "받지 않아도 되는 것" 으로 다뤄야 한다. 안 그러면 접속할 때마다 다시 받으려 한다.
  - 받은 팩은 `server-cache/<서버>/files/_packs/<ns>/<팩>/` 에 저장되고, 레지스트리에 원래 id 로 등록된다(`Kind.SERVER`, 읽기 전용). 접속을 끊으면 등록을 지운다.
    - 로컬 팩이 있는 id 는 등록하지 않는다(로컬이 그대로 쓰인다). 접속 중에 `/uiux packs reload` 로 로컬 팩이 생기거나 없어지면 다음 번들 확인 때 반영한다.
  - **비교 기준은 팩 id 다.** 클라이언트에 같은 id 의 팩이 있으면 내용이나 버전이 달라도 받지 않고 로컬 것을 쓴다. 서버와 버전이 다르면 화면이 다르게 보일 수 있다(문서에 적는다).
    서버 운영자가 내용을 강제하고 싶으면 그 팩을 `server-ui/<팩>/` 에 두어 `server:<팩>` 으로 배포하면 된다(이쪽은 항상 받는다).
  - 서버 설정 `[server] sharePacks = true`(기본) / `false` 로 끌 수 있다. 꺼도 `server-ui/` 의 팩은 배포된다.
  - 번들 상한(파일 256개, 합계 16MB, 파일당 8MB)은 `server-ui/` 와 이 팩들을 합쳐서 센다. 넘는 팩은 통째로 빼고 서버 로그에 어느 팩을 뺐는지 남긴다(반쯤 실린 팩은 만들지 않는다).
  - zip 팩은 `server-ui/` 의 zip 과 같이 서버가 풀어서 싣는다. manifest 의 `hud` 무시와 스크립트 동의(S6)는 이 팩들에도 똑같이 적용한다.
    `dependencies` 는 같은 서버가 배포한 팩이면 허용한다(로컬 팩으로 대체된 경우 포함).
- **열기**: `/serverui open Dev server:shop` → `ClientSync.openServerUi` 가 `UiPacks.locate` 로 연다. 번들을 받는 중이면 지금의 `PENDING_OPENS` 대기를 그대로 쓴다(팩이 아직 등록되지 않은 경우도 대기).
- **이미지/영상**: 팩 안의 상대 경로는 `uipack://server/<팩>/…` 로 풀리므로 번들에 실린 이미지가 그대로 보인다. `server-sync.md` 의 "번들 안의 이미지는 `file:` 로 쓸 수 없다" 한계가 팩에 한해 풀린다.
  - 상한은 번들 규칙 그대로다(파일 8MB, 번들 16MB, 256개). 큰 영상은 계속 https 를 쓴다.
- **스크립트**: 서버 팩의 스크립트는 플레이어가 그 서버의 스크립트를 허용했을 때만 돈다(S6). 평면 서버 화면도 같은 규칙으로 바뀐다.

### S4. 정책 (local-first / server-first)
지금은 서버 화면과 같은 id 의 로컬 파일이 있으면 로컬이 이긴다(서버가 server-first 를 요청하고 클라이언트가 `server.allowOverride = true` 일 때만 서버가 이긴다).
팩에는 **팩 단위**로 같은 규칙을 쓴다.

- `server:<팩>/<경로>` 를 열 때 로컬에 `packs:<같은 이름>` 이 있고 그 안에 같은 경로의 화면이 있으면, 로컬이 이기는 조건에서 로컬 팩의 화면을 연다.
- 서버의 `uiuxpacks/` · 모드 팩(S3)은 정책과 무관하게 **로컬에 같은 id 가 있으면 항상 로컬**이다(애초에 받지 않는다). 정책은 `server:<팩>` 과 평면 서버 화면에만 적용된다.
- 화면 파일 하나만 바꿔치기하는 것이 아니라 그 화면이 속한 팩이 통째로 기준이 된다(상대 경로가 로컬 팩 안에서 풀린다).
- 평면 서버 화면의 정책은 그대로 둔다.

### S5. 팩 발행
- **`/uiux publish <팩 id>`** 와 에디터 **Pub** 버튼(`EditorBackend.canPublish` 는 지금 팩 화면에서 꺼져 있다).
  - `packs:<팩>` 폴더 팩만 발행할 수 있다(zip/모드 팩은 원본이 따로 있으므로 제외).
  - 올리는 파일: 그 팩의 **모든 파일**(`manifest.json`, `uiml` / `uicss` / `uijs`, 이미지/영상). 참조를 따라가며 고르지 않고 팩 전체를 올린다(상대 경로가 깨지지 않게).
    서버 팩은 번들에 실린 이미지를 쓸 수 있게 되므로(S3) 이미지도 같이 올린다. 번들에 넣을 수 없는 형식의 파일은 건너뛰고 무엇을 뺐는지 알려 준다.
- **발행 상한을 번들 상한까지 푼다** (`SyncLimits.MAX_PUBLISH_FILES` / `MAX_PUBLISH_BYTES`)
  - 지금: 파일 64개, 합계 2MB. 바꾼 뒤: 파일 256개, 합계 16MB, 파일당 8MB(서버가 배포하는 번들의 상한과 같다). 평면 화면 발행에도 같은 상한을 쓴다.
  - **통신에는 문제가 없다.** 파일 내용은 지금도 16KB 조각으로 나눠 틱마다 4개씩 보낸다(`ClientSyncCore.tick`). 초당 약 1.3MB, 조각 80개라서 서버의 수신 제한(초당 100개, `ServerSyncCore` 의 `RateLimiter`)과 패킷 한도(32KB) 안에 있다.
    상한을 올려도 조각 크기와 속도는 그대로이고 **걸리는 시간만 늘어난다**(16MB 를 꽉 채우면 약 13초).
  - 고쳐야 하는 곳은 세 군데다.
    1. **파일 목록 패킷**: 발행을 시작할 때 파일 목록(`PublishBegin`)을 패킷 하나로 보내는데, 클라이언트→서버 패킷은 32KB 까지다. 파일 수를 64개로 묶어 둔 이유가 이것이다.
       256개면 보통의 경로 길이(수십 글자)로는 들어가지만 경로가 아주 길면 넘을 수 있다. 보내기 전에 인코딩한 크기를 재서, 넘으면 "파일 목록이 너무 깁니다(경로를 줄이거나 파일을 줄여 주세요)" 로 거절한다. 프로토콜은 바꾸지 않는다.
    2. **서버 번들 상한 미리 확인**: 받은 뒤의 `server-ui/` 전체가 번들 상한(256개, 16MB)을 넘으면 저장해도 배포할 수 없다. 서버가 발행 시작 단계(`publishBegin`)에서 목록만 보고 계산해 미리 거절한다(다 올린 뒤에 실패하지 않게).
    3. **진행 표시**: 발행이 몇 초 걸릴 수 있으므로 에디터 상태 줄과 채팅에 진행률(보낸 조각 / 전체)을 보여 준다. 중간에 접속이 끊기면 지금처럼 아무것도 저장되지 않는다(서버는 다 받은 뒤에만 저장한다).
  - 서버 메모리: 발행 중인 플레이어마다 최대 16MB 를 메모리에 모은다. 발행은 권한(`better_uiux:publish`, 기본 레벨 4)이 있는 사람만 시작할 수 있고 한 사람이 동시에 하나만 할 수 있으므로 받아들일 만하다.
- **서버** (`ServerSync.Publisher`): 받은 경로를 `server-ui/<팩>/…` 에 저장한다. 경로 검사는 `Bundle.checkPath`(S3 에서 `manifest.json` 허용)를 그대로 쓴다.
  - 발행은 지금처럼 파일 추가/덮어쓰기만 한다. 팩에서 지운 파일은 서버에 남는다(문서에 적는다).
- `/uiux publish` 의 id 인자를 `greedyString()` 으로 바꾸고 자동 완성(`UiApi.screenIds`)을 단다.

### S6. 스크립트 동의 창
지금은 서버 화면의 스크립트를 쓰려면 플레이어가 `config.toml` 에 `[server] allowScripts = true` 를 직접 적어야 한다. 서버 팩을 받는 일반 플레이어에게는 어렵다.
서버 리소스 팩 확인 창처럼, 접속할 때 창으로 묻는다.

**서버 설정** (`config/better-uiux/config.toml`)
```toml
[server]
scripts = "off"            # "off"(기본) | "optional" | "required"
scriptsMessage = ""        # 확인 창에 같이 보여 줄 서버의 안내 문구(선택, 일반 글자만, 최대 256자)
```
- `off`: 서버는 스크립트를 쓰지 않는다고 알린다. 창이 뜨지 않고, 서버 화면의 스크립트는 돌지 않는다.
- `optional`: 창을 띄운다. 거절해도 접속되고, 그 플레이어에게는 서버 화면의 스크립트만 돌지 않는다.
- `required`: 창을 띄운다. **허용해야만 접속된다.** 거절하면 서버가 접속을 끊는다.

**흐름: 접속(월드 진입) 전에 묻는다**
- 로그인 뒤 월드에 들어가기 전의 **설정(configuration) 단계**에서 주고받는다. 서버 리소스 팩 확인과 같은 시점이라 "접속하기 전에 묻는다" 가 그대로 된다.
  - S2C `ScriptConsentRequest(mode, message)`: `mode` 는 `optional` / `required`.
  - C2S `ScriptConsentReply(accepted)`.
  - 서버는 답이 올 때까지 그 플레이어를 설정 단계에 붙잡아 둔다. 제한 시간(예: 120초) 안에 답이 없으면 `required` 는 접속을 끊고, `optional` 은 거절로 보고 들여보낸다.
  - 기존 플레이 단계 채널(`better_uiux:sync`)과 프로토콜 버전은 그대로 둔다. 동의는 별도 채널(`better_uiux:consent`)이다.
- 로더별 구현: Fabric 은 설정 단계 네트워킹(`ServerConfigurationNetworking` / `ClientConfigurationNetworking`)과 설정 작업, NeoForge 는 설정 작업 등록 이벤트를 쓴다.
  26.3 에서 두 로더의 설정 단계 API 가 쓸 수 있는 상태인지 **구현 첫 단계에서 확인한다.**
  - 안 되면 대안: 플레이 단계에서 접속 직후(월드에 들어온 직후) 창을 띄우고, `required` 를 거절하면 서버가 내보낸다. 이 경우 "접속 전" 이 아니라 "접속 직후" 가 되므로 문서와 창 문구를 그에 맞춘다.
- 서버는 플레이어별로 "스크립트 허용 여부" 를 기억하고(접속 중에만), 플레이 단계의 `ClientSync` 는 그 접속에서 받은 답을 `UiScreen.Options.scripting` 에 쓴다.
- **서버는 클라이언트의 답을 믿는다.** 클라이언트가 실제로 스크립트를 돌리는지 서버가 확인할 방법은 없다(문서에 적는다).

**확인 창: 지금의 UI 시스템으로 만든다**
- 기본 제공 화면 `assets/better_uiux/ui/server_consent.uiml`(+ `.uicss`)을 `UiScreen` 으로 띄운다. 값은 바인딩으로, 버튼은 Java 동작으로 연결한다(`BackendBuiltins` 에 `better_uiux:consent_allow` / `better_uiux:consent_deny` 등록).
  - 이 화면은 **기본 제공본만** 읽는다(사용자 폴더나 서버 번들의 같은 이름 파일로 바꿀 수 없게). 이 화면 자체는 스크립트를 쓰지 않는다.
- 창에 보여 줄 것
  - 서버 주소(와 서버 목록에 저장된 이름).
  - 안내: "이 서버는 스크립트를 사용해 UI 를 작동시킵니다."
  - 스크립트가 할 수 있는 것과 없는 것: 샌드박스 안에서 돌고 파일·네트워크·게임 내부에 접근할 수 없으며 명령도 실행할 수 없다. 다만 메모리 사용량 상한이 없다(`scripting.md` 의 안내문과 같은 내용).
  - 서버가 적은 `scriptsMessage`(있을 때). 서버가 보낸 글자는 마크업이 아니라 일반 글자로만 보여 준다.
  - **`required` 일 때**: "이 서버는 스크립트 허용이 필수입니다. 거절하면 접속할 수 없습니다." 를 눈에 띄게 보여 주고, 거절 버튼의 글자를 "거절하고 나가기" 로 바꾼다.
  - `optional` 일 때: "거절해도 접속되며, 스크립트를 쓰는 화면 일부가 동작하지 않을 수 있습니다."
  - 체크박스 "이 서버에서는 다시 묻지 않기"(기본 켜짐).
  - 버튼: 허용 / 거절. Esc 는 거절과 같다.
- 스크립트 런타임(script-graal)이 설치되어 있지 않으면 허용할 수 없다. 창 대신 안내를 보여 준다: `optional` 은 "스크립트 런타임이 없어 스크립트 없이 접속합니다" 로 들어가고, `required` 는 "이 서버는 스크립트가 필수인데 스크립트 런타임이 설치되어 있지 않습니다" 를 보여 주고 접속을 끊는다.

**선택 기억**
- 서버별로 `config/better-uiux/server-consent.toml` 에 저장한다(키는 번들 캐시와 같은 서버 주소 키, 싱글플레이는 묻지 않고 허용).
- **허용**만 기억한다. `optional` 의 거절은 "다시 묻지 않기" 를 켰을 때 기억한다. `required` 의 거절은 기억하지 않는다(기억하면 창도 없이 계속 튕긴다).
- 기억한 허용이 있으면 창 없이 바로 답한다. 서버의 `mode` 가 `optional` 에서 `required` 로 바뀌어도 이미 허용했으면 다시 묻지 않는다.
- 되돌리기: `/uiux consent`(기억한 서버 목록), `/uiux consent reset [서버]`(지우기). 지우면 다음 접속 때 다시 묻는다.

**기존 설정과의 관계** (`[server] allowScripts`, 클라이언트)
- 값을 세 가지로 넓힌다: `"ask"`(새 기본값) / `true` / `false`.
  - `ask`: 위의 창으로 서버마다 묻는다.
  - `true`: 묻지 않고 모든 서버에 허용한다(지금 `true` 를 적어 둔 사용자는 그대로).
  - `false`: 묻지 않고 모든 서버에 거절한다. `required` 서버에는 "설정에서 서버 스크립트를 꺼 두어 접속할 수 없습니다" 안내 뒤 접속이 끊긴다.
- 지금 기본값은 `false`(조용히 꺼짐)다. 기본값이 `ask` 로 바뀌므로, 스크립트를 쓰는 서버에 접속하면 전에는 없던 창이 뜬다. 문서에 적는다.
- 클라이언트의 `[scripting] enabled` 는 로컬 화면용 설정이라 서버 화면에는 더 이상 요구하지 않는다(서버 화면은 동의만으로 결정). 마인크래프트 명령은 지금처럼 어떤 경우에도 실행할 수 없다.

**이 모드가 없는 클라이언트: 서버가 정한다**
```toml
[server]
requireMod = false         # true 면 이 모드가 없는(또는 동의 채널이 없는 옛 버전의) 클라이언트는 접속할 수 없다
requireModMessage = ""     # 내보낼 때 보여 줄 문구(선택). 비우면 기본 문구
```
- `requireMod = false`(기본): 지금처럼 접속은 되고 서버 UI 기능만 없다. `scripts = "required"` 여도 들여보낸다(물을 방법이 없고, 스크립트는 그 클라이언트에서 돌 일이 없다).
- `requireMod = true`: 설정 단계에서 클라이언트가 동의 채널을 받을 수 있는지 보고, 없으면 접속을 끊는다.
  - 모드가 없는 클라이언트는 우리 창을 띄울 수 없으므로, 안내는 **접속 끊김 화면의 문구**로 한다: 기본 "이 서버는 Better UI/UX 모드가 필요합니다", `requireModMessage` 가 있으면 그것.
  - `scripts` 와는 독립된 설정이다. `scripts = "off"` 인 서버도 `requireMod = true` 로 모드만 요구할 수 있다(이때 창은 뜨지 않는다).
- 두 설정을 같이 쓰면: 모드가 없으면 끊고, 있으면 창으로 묻고, `required` 를 거절하면 끊는다.

### S7. 테스트
- **core** (`SyncProtocolTest`, `SyncIntegrationTest`, `UiPacksTest`)
  - `UiIds`: `/` 가 든 id 통과, `..` 거절.
  - `Bundle.checkPath`: `shop/manifest.json` 통과, `shop/other.json` 거절.
  - 번들에 팩을 실어 클라이언트 캐시로 받은 뒤 `UiPacks.setServerRoot` → `server:shop` 이 열리고 상대 경로·이미지 주소가 풀리는지.
  - 서버 팩은 `writable() == false`, manifest `hud` 무시, `packs:` 의존 거절.
  - `_packs/<ns>/<팩>/` 배포: 클라이언트에 그 id 의 팩이 없으면 받아서 원래 id 로 열리고, 있으면 요청하지 않으며 로컬 팩이 쓰인다. 받지 않은 파일 때문에 다음 접속에서 번들을 다시 받지 않는다.
  - 번들 상한을 넘는 팩은 통째로 빠진다. `sharePacks = false` 면 `_packs/` 가 비어 있다.
  - 발행 상한: 2MB 를 넘는 팩(이미지 포함)이 조각으로 끝까지 올라가 저장되는지, 서버 수신 제한에 걸리지 않는지. 파일 목록이 32KB 를 넘으면 보내기 전에 거절되는지.
    발행 뒤 `server-ui/` 가 번들 상한을 넘게 되면 시작 단계에서 거절되는지.
- **Fabric Client GameTest** (`UiPacksClientGameTest` 에 시나리오 추가): 싱글플레이의 내장 서버도 동기화가 켜지는지 먼저 확인한다(`ClientSync` 는 서버 키로 `singleplayer` 를 쓴다). 켜진다면
  - `server-ui/gt_srvpack/` 를 미리 써 두고 `/serverui open @s server:gt_srvpack` → 화면, 스타일, 번들 이미지 확인.
  - `/serverui open @s packs:gt_folder` → 로컬 팩 화면이 서버 화면으로 열리는지(`isServerUi()`).
  - 로컬에 `packs:gt_srvpack` 을 두고 local-first 로 로컬 팩이 이기는지.
  - 내장 서버는 번들을 서버 시작 때 읽으므로, 테스트 파일은 월드를 만들기 전에 써야 한다.
- **`ServerSelfTest`** (전용 서버 + 클라이언트): 팩 열기, 팩 발행(권한 포함), 발행 뒤 다른 클라이언트의 캐시 갱신. GameTest 로 안 되는 항목은 여기서 확인한다.
- **스크립트 동의** (S6)
  - core: 동의 메시지 코덱, 서버 쪽 상태(답 대기, 제한 시간, `required` 거절 시 끊기), 선택 저장/불러오기/지우기, `allowScripts` 세 값의 판정표.
  - 확인 창: 기본 제공 `server_consent.uiml` 을 `optional` / `required` 값으로 열어 문구와 버튼 글자가 바뀌는지(GameTest 스크린샷 포함), 허용/거절 동작이 답으로 이어지는지.
  - `requireMod`: `true` 일 때 동의 채널이 없는 클라이언트(`-Dbetteruiux.noclientsync=true` 로 흉내, 순정 클라이언트)는 문구와 함께 끊기고, `false` 면 접속된다.
  - 전용 서버(`ServerSelfTest`): `required` 에서 허용 → 접속되고 서버 화면의 스크립트가 돈다 / 거절 → 접속이 끊긴다 / `optional` 거절 → 접속되고 스크립트만 꺼진다 / 기억한 허용이면 창 없이 접속 / 이 모드가 없는 클라이언트는 접속된다.
  - 싱글플레이는 묻지 않으므로 창 시나리오는 GameTest 에서 화면만 따로 열어 확인하고, 접속 흐름은 전용 서버로 확인한다.
- NeoForge 는 컴파일과 `ServerSelfTest` 로 확인한다.

### S8. 문서
- `server-sync.md`: 팩 배포(`server-ui/<팩>/`, zip), `server:<팩>` 과 로컬 팩 열기, 팩 단위 정책, 팩 발행, "알려진 한계" 갱신(번들 이미지).
  스크립트 동의 창(서버 설정 `scripts`, 클라이언트 `allowScripts` 세 값, 선택 기억과 되돌리기, 보안 규칙 절의 "서버 화면에서는 `script:` 가 기본 꺼짐" 문장 갱신).
- `ui-packs.md`: "팩 화면은 클라이언트 로컬 전용" 문장을 바꾸고 `server` 네임스페이스를 표에 더한다.
- `scripting.md`: "한계와 보안" 절에 서버 스크립트 동의를 연결한다.

### 주요 수정 파일
- **core**: `sync/UiIds.java`, `sync/Bundle.java`, `doc/source/UiPacks.java`, `doc/source/UiPack.java`
- **backend-mc26**: `ClientSync.java`, `ServerSync.java`, `ServerCommands.java`, `EditorBackend.java`, `UiOpener.java`(팩 위치 찾기 공유)
  - 동의: 신규 `ScriptConsent.java`(선택 저장, 창 열기, 답 보내기), `BackendBuiltins.java`(창 버튼 동작), 신규 리소스 `assets/better_uiux/ui/server_consent.uiml` / `.uicss`
- **core**: 동의 메시지와 서버 쪽 상태(`sync/` 아래 신규 클래스)
- **플랫폼**: fabric/neoforge 클라이언트 진입점의 `/uiux publish` 인자와 `/uiux consent` 명령, 양쪽 진입점(서버·클라이언트)의 설정 단계 채널 등록
- **테스트**: `SyncProtocolTest`, `SyncIntegrationTest`, `UiPacksTest`, `UiPacksClientGameTest`, `ServerSelfTest`

### 정해진 것
- **이 모드가 없는 클라이언트**: 서버가 `requireMod` 로 고른다(S6).
- **서버의 `uiuxpacks/` 와 모드 팩**: 배포하되 클라이언트에 없는 팩만 받는다(S3).
- **팩 발행 상한**: 번들 상한(256개, 16MB, 파일당 8MB)까지 푼다. 조각 전송이라 통신에는 문제가 없고, 파일 목록 패킷 크기 확인·서버 번들 상한 미리 확인·진행 표시를 같이 넣는다(S5).

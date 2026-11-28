# I18n 작업 계획 (better-uiux)

## Context

사용자에게 보이는 문구가 전부 Java 문자열 리터럴과 `.uiml` 속성에 한국어로 하드코딩돼 있다. 저장소에는 lang 파일, `Component.translatable`, 로캘 처리 코드가 전혀 없다(`docs/editor-roadmap.md:48`에 "문구 현지화"가 미완 항목으로 적혀 있음).

분석으로 확인한 규모(대략):

| 영역 | 개수 | 표시 경로 |
|---|---|---|
| core 에디터(`core/.../edit/`) | ~260 | 에디터 툴바/패널/상태줄/도움말 (Java로 직접 그림) |
| core 진단(doc/style/anim/render/net/script/xml) | ~240 | 화면 상단 오류 바(`ErrorOverlay`), 에디터 상태줄 |
| core mcv | ~130 | 스크립트의 `err.message`, 오류 바 |
| core sync | ~120 (플레이어 노출은 10~15) | 채팅, 접속 끊김 화면 |
| backend-mc26 Java | ~95 | 채팅, 오류 바, 에디터 제목, 명령 피드백 |
| script-graal | 6 | 오류 바 |
| 번들 `.uiml`/`.uijs` | ~95 (동의 창 6 + manifest 2, 나머지 데모) | 문서 텍스트, `/uiux packs` |

확정된 결정:
- **범위**: 위 전부를 한 번에 키로 전환. 로그 전용 문자열(`LOG.*`, 셀프테스트, `NeoSmoke`)은 대상 아님.
- **언어**: `ko_kr` + `en_us`, 폴백 `en_us`. 영어 번역문은 한국어 원문을 보고 새로 작성.
- **문서 문법**: 팩 제작자도 쓰는 공개 기능(`{t:키}`, 팩별 `lang/`, 서버 번들 동기화, 스크립트 `ui.t()`).
- **서버 문구**: 키+인자로 전송하고 클라이언트가 번역. 프로토콜 버전을 올린다.

기준 시점: 커밋 `d07ec6a`(UI 팩, 서버 팩 동기화, 스크립트 동의 창) 이후. 이 커밋으로 바뀐 점을 반영했다.
- 문서는 이제 **UI 팩**(`manifest.json`이 있는 폴더/zip/모드 리소스 `uiux/<폴더>/`, `docs/ui-packs.md`)에서도 온다. 기존 평면 폴더(`config/better-uiux/ui`)도 유지된다.
- 동의 창은 모드 팩 `better_uiux:consent`(`backend-mc26/src/main/resources/uiux/consent/`: `index.uiml`, `manifest.json`, `assets/css/main.uicss`)로 옮겨졌다. 예전 `assets/better_uiux/ui/server_consent.uiml`은 없다.
- 데모 화면은 여전히 `backend-mc26/src/main/resources/assets/better_uiux/ui/`에 있다.

제약: `core`/`api`/`script-graal`은 마인크래프트 클래스를 쓰지 않으므로 MC의 `Language`를 직접 부를 수 없다. `TextMetrics`/`UiGfx`처럼 추상화로 주입해야 한다.

## 설계

### 1. core 번역 계층 (신규 패키지 `core/.../i18n/`)

- `I18n` — 정적 진입점. `I18n.tr(key, args...)`, `I18n.msg(key, args...)`(→ `Msg`), `setTranslator`, `setLocale`, `generation()`(언어가 바뀔 때마다 증가).
  - 정적 홀더로 두는 이유: 호출 지점 ~760곳 중 상당수가 `PropValues`, `Selector`, `Bundle.checkPath` 같은 정적 유틸이라 인스턴스 주입이 비현실적이다.
- `Translator` — `String get(String key)`(없으면 null). 백엔드가 구현을 넣는다.
- `LangTable` — 클래스패스의 `assets/better_uiux/lang/<locale>.json`을 읽는 내장 테이블. JSON 파싱은 기존 `core/.../script/Json.java` 재사용.
- `Msg(String key, List<String> args)` — 네트워크로 보내거나 나중에 번역할 메시지.
- 조회 순서: 주입된 `Translator` → 내장 테이블(현재 로캘) → 내장 `en_us` → 키 그대로.
- 서식: MC와 같은 `%s` / `%1$s` (lang 파일을 MC와 공유하므로).
- 로캘 기본값: 시스템 프로퍼티 `betteruiux.lang`, 없으면 `en_us`. 클라이언트는 백엔드가 게임 언어로 설정.

### 2. lang 파일 위치와 빌드

- 단일 원본: `core/src/main/resources/assets/better_uiux/lang/{en_us,ko_kr}.json`. core 단위 테스트가 바로 읽을 수 있다.
- MC 리소스 시스템에도 보여야 한다(`Component.translatable`, 리소스팩 덮어쓰기).
  - Fabric: core를 중첩 jar로 넣어(`fabric/build.gradle.kts:19-20`) 리소스팩에 안 잡힌다. backend-mc26 리소스를 붙이는 줄(`:33`) 옆에 core의 lang 폴더를 리소스 srcDir로 추가한다.
  - NeoForge: 배포 jar는 core 출력을 통째로 합치므로(`neoforge/build.gradle.kts:46`) lang 파일이 이미 들어간다. 개발 실행(`runClient`)에서도 리소스팩에 잡히는지 구현 중 확인하고, 안 잡히면 Fabric과 같은 srcDir을 추가하되 jar 중복(`duplicatesStrategy`)을 처리한다.
- 키 규칙: `better_uiux.<영역>.<이름>` (예: `better_uiux.editor.toolbar.save`, `better_uiux.style.unknown_property`, `better_uiux.mcv.out_of_world`).
- **`ko_kr` 값은 현재 문자열과 글자 하나까지 같게** 옮긴다. 이렇게 하면 골든 스냅샷과 기존 테스트 단정이 그대로 통과한다.

### 3. 백엔드 연결 (`backend-mc26`)

- 신규 `McI18n`: `Language.getInstance()`에 키가 있으면 그 값을, 없으면 null을 돌려주는 `Translator`를 등록. 리소스 리로드(언어 변경 포함) 시 `I18n` 세대를 올린다.
- `UiDocument`는 `I18n.generation()`이 바뀌면 `placeDirty`로 표시해 다시 배치한다.
- 클라이언트 채팅/오류 바/에디터 제목: `UiOpener.say`, `UiScreen.error`, `doc.warn(...)`, `EditorBackend.title()` 호출부를 `I18n.tr(...)`로 교체.
- 서버 → 클라이언트 바닐라 컴포넌트(`ServerCommands.reply`, `ServerConsent`의 disconnect): `Component.translatableWithFallback(key, 영어 폴백, args)`. 폴백 문장은 core 내장 `en_us` 테이블에서 만든다. 모드 없는 클라이언트는 영어 문장을 본다.
- 관리자가 config에 적은 `requireModMessage`/`scriptsMessage`는 그대로 둔다.

### 4. 동기화 프로토콜

- `SyncMessage.PublishResult(stage, ok, message)` → `(stage, ok, key, args)`. `SyncCodec.java:108,227` 인코딩 변경, `SyncLimits.PROTOCOL` 1 → 2.
- `SyncException`에 `Msg`를 싣는다(`getMessage()`는 로컬 로캘 번역 — 로그용). `ServerSync.java:150/157/165`, `ServerSyncCore.java:191/208/225/229`가 키로 보낸다.
- `ClientSyncCore.Listener.onPublishResult`가 `Msg`를 받고 `ClientSync.java:100`에서 번역한다.
- `ScriptConsent.refusal()`(`ScriptConsent.java:88-93`)은 키를 반환하고, `ServerConsent.java:97-101`이 번역 컴포넌트로 보낸다.

### 5. 문서 포맷 공개 기능

- **`{t:키}`**: `UiDocument.interpolate`(`UiDocument.java:396`)에서 처리. 문서 텍스트·툴팁·위젯 속성·스크립트 `setText`가 모두 이 함수를 지나므로 한 곳만 고치면 된다.
  - 번역을 먼저 하고 그 결과에 기존 `{이름}` 바인딩 치환을 적용한다. 번역문 안에 `{player.food}`를 그대로 쓸 수 있어 인자 문법이 따로 필요 없다.
  - `:397`의 `bindingValues.isEmpty()` 조기 반환을 고친다(바인딩 없는 문서도 번역돼야 함).
  - 현재 이름 정규식이 `:`를 허용하지 않아 기존 문서와 충돌하지 않는다.
- **팩별 lang**: 팩 루트의 `lang/<locale>.json`(`manifest.json` 옆). 폴더·zip·모드·서버 팩 모두 `core/.../doc/source/`의 `UiSource`/`PackSource`로 읽으므로 거기서 불러와 `UiPack`에 붙이고, 문서 범위 테이블로 건다. 평면 폴더는 `LegacyDirSource`가 `config/better-uiux/ui/lang/`을 읽는다.
  - 조회 순서: 그 문서의 팩 테이블(현재 로캘 → `en_us`) → 전역(모드 lang). `dependencies`에 적은 팩의 lang은 보지 않는다(include 한 조각은 include 한 쪽 문서의 테이블을 쓴다).
  - 폴더 팩은 `UiFileWatcher`가 하위 폴더까지 감시하므로 lang 파일을 고치면 다시 읽게 한다.
  - `manifest.json`의 `name`/`description`에도 `{t:키}`를 허용해 `/uiux packs`(`UiApi.java:93-95`)에서 번역해 보여 준다. `PackManifest`에 새 키는 추가하지 않는다(`format`은 1 유지).
- **서버 번들**: 지금 json은 `manifest.json`만 실린다(`Bundle.java:26-29,60`). `lang/` 폴더 바로 아래의 `<locale>.json`도 허용한다(`lang/ko_kr.json`, `<팩>/lang/ko_kr.json`, `_packs/<ns>/<팩>/lang/ko_kr.json`). `ServerBundleBuilder`와 발행(`/uiux publish packs:<팩>`) 경로에 반영하고, 로캘 이름은 `[a-z0-9_]+`만 받는다. `docs/server-sync.md`, `docs/ui-packs.md`를 갱신한다.
- **스크립트**: `GraalScriptRuntime` 프렐류드의 `ui`에 `ui.t(key, ...args)` 추가(mcv의 `H()`와 같은 동기 호스트 호출), `ScriptHost`에 처리 추가.
- **`<select>`**: 지금은 표시 문구가 곧 값이다(`BuiltinWidgets.java:723`). 번역하면 `onChange` 값이 바뀌므로 선택적 `values="..."` 속성을 추가해 값과 문구를 분리한다. 없으면 기존 동작.

### 6. 문자열 전환 규칙 (모든 영역 공통)

- 문장 단위 키 + 순서 있는 인자. 조각 이어 붙이기 금지.
  - 중첩 삼항/접미사 사슬(`UiOpener.java:80`, `EditorBackend.java:84`, `UiApi.java:95`, `ScriptConsentClient.java:233-246`)은 경우별 키로 나눈다.
  - 명사 조각을 끼우는 곳(`McvMannequin.java:159`의 `"자세"`, `"팔 자세"`)은 조각마다 문장 키를 만든다.
- 중복 문구는 키 하나로 합친다(에디터 꺼짐: `UiOpener.java:107` / `UiScreen.java:201`, `"XML 오류 (줄 …)"` 4곳).
- JDK/Graal이 만든 예외 문구(StAX 파서, `ScriptBridge.java:171`)는 번역하지 않고 인자로 끼운다.
- 마크업·설정 경로(`<mc-viewer id=…>`, `config.toml 의 [editor] enabled = true`)는 인자로 빼서 번역 대상에서 제외한다.

### 7. 에디터에서 문구와 로직 분리

현재 메뉴 문구가 분기 조건으로 쓰인다. 번역 전에 id와 표시 문구를 나눈다.

- 뷰 메뉴: `item.startsWith("크기:")`, `.contains("없음")`, `.startsWith("XML")` (`EditorController.java:2555-2563`)
- 감싸기: `item.startsWith("풀기")` (`:2548-2549`)
- 파일 메뉴: `OPEN_PREFIX`/`NEW_PREFIX`/`NEW_KINDS.indexOf` (`:2973-2997`)
- `TIPS` 맵이 영어 툴바 문구를 키로 사용 (`:2496-2517`), `ToolItem.label`

메뉴 항목을 `(id, label)` 레코드로 바꾸고 분기는 id로 한다. `PropertyModel`의 속성 표시 이름(~80), `StyleText`, `HelpOverlay`(도움말 11줄), `ItemPickerOverlay`도 키로 옮긴다. 툴바의 영어 문구(`Save`, `Undo` …)도 키로 옮기되 두 언어 값은 지금과 같게 둔다.

## 작업 순서

각 단계 끝에서 `./gradlew :core:test`가 통과해야 한다.

1. **기반**: `i18n` 패키지, 빈 lang 파일 2개, 빌드 연결, `core/build.gradle.kts` 테스트 태스크에 `betteruiux.lang=ko_kr` 지정. 검증 테스트 추가: 두 파일의 키 집합 일치, 인자 개수 일치.
2. **backend-mc26 + 프로토콜**: `McI18n`, 채팅/오류 바/명령/접속 끊김, `PublishResult` 변경, `PROTOCOL = 2`. `SyncProtocolTest`, `SyncIntegrationTest`, `PackSyncTest` 갱신.
3. **에디터**: id/문구 분리 후 `edit/` 전체 전환.
4. **문서 기능**: `{t:키}`, 팩 lang, 번들 허용, `ui.t()`, `values=`. 동의 창 팩(`uiux/consent/index.uiml`의 문구 6개, `manifest.json`의 `name`/`description`)과 `ScriptConsentClient`(화면 제목 `:155`, `setText`로 채우는 문구, `/uiux consent` 출력 `:228-250`)를 함께 전환. 동의 창 문구는 모드 전역 lang 키를 쓴다(팩 lang을 따로 두지 않음). 데모 `.uiml`/`.uijs`와 `EditorBackend.createScreen` 템플릿(`EditorBackend.java:151-160`), `EditorOps.java:90-111` 기본 스니펫을 키로 전환(새 파일에 쓸 때는 그 시점 언어로 풀어서 기록).
5. **진단 메시지**: `doc/`(새 `doc/source/`의 `UiPacks`, `PackManifest`, `PackSource` 포함), `xml/`, `style/`, `anim/`, `render/`, `net/`, `script/`, `sync/`(`ServerBundleBuilder` 포함), 마지막에 `mcv/`, `script-graal`. 패키지 단위로 나눠 진행.
6. **문서화**: `docs/`에 i18n 안내(키 규칙, `{t:키}`, 팩 `lang/`, `ui.t()`), `ui-packs.md`(팩 구조에 `lang/` 추가), `server-sync.md`, `scripting.md`, `widgets.md`(`values=`), `editor-roadmap.md:48` 항목 갱신.

## 주의할 점

- **미커밋 mcv 작업이 진행 중이다.** 팩/동기화 쪽 변경은 `d07ec6a`로 커밋됐고, 지금 작업 트리에는 mc-viewer 변경(`core/.../mcv/*` 7개, 새 `McvStructureFiles.java`, `GraalScriptRuntime.java`, `ScriptBridge.java`, `McViewerEntities.java`, 테스트)이 남아 있다. 새 한국어 문구도 20여 개 늘었다. 5단계의 mcv·script-graal 전환은 이 작업이 커밋된 뒤에 하고, 그때 문자열 목록을 다시 뽑는다. 1~4단계는 `ScriptBridge.java`만 겹친다.
- **mcv 오류 문구는 사실상 스크립트 API다.** 스크립트가 `err.message`를 표시하거나 비교한다(`mc-viewer.uijs:51`). 전환 후에는 클라이언트 언어에 따라 달라진다.
- **테스트의 한국어 단정**: 테스트 소스에 한국어 리터럴이 ~2000곳 있다(다수는 단정 설명). 테스트 로캘을 `ko_kr`로 고정하고 `ko_kr` 값을 원문과 같게 유지하면 대부분 손대지 않아도 된다.
- **폭 변화**: 에디터는 문구 폭으로 배치한다(`ToolbarLayout`, `HelpOverlay`). 영어에서 넘치는 곳이 없는지 실제 화면으로 확인한다.
- **프로토콜 2**는 구버전 클라이언트/서버와 서버 UI 기능이 호환되지 않는다(기존 버전 불일치 처리 경로를 탄다).
- 서버 프로세스의 로그·콘솔 문구는 서버 로캘(기본 `en_us`)을 따른다.

## 검증

- `./gradlew :core:test` — 기존 테스트와 골든 스냅샷이 수정 없이 통과(`ko_kr` 고정). 신규: 키/인자 일치 테스트, `{t:키}` 치환, 팩 lang 조회 순서(`UiPacksTest`), `PublishResult` 코덱 왕복, `Bundle.checkPath`의 `lang/*.json` 허용과 lang이 실린 팩 동기화(`PackSyncTest`).
- `-Dbetteruiux.lang=en_us`로 에디터 골든을 한 번 생성해 영어 화면에 한국어가 남지 않았는지 확인.
- 남은 하드코딩 검사: main 소스에서 `[가-힣]` 리터럴을 grep해 로그·주석 외에는 없는지 확인.
- `./gradlew :fabric:runClientGameTest` (Editor, UiPacks, McViewer). 테스트 팩 `fabric/src/gametest/resources/uiux/gt_modpack/`에 `lang/`을 넣어 모드 팩 번역을 확인하는 케이스를 추가.
- 수동: `:fabric:runClient`에서 게임 언어를 한국어 ↔ English로 바꿔 에디터(F8), `/uiux packs`, `/uiux consent`, 데모 화면, 오류 바를 확인. 열린 화면이 언어 변경 즉시 바뀌는지 확인.
- 서버: `:neoforge:runServer` + 클라이언트 접속으로 발행 결과, `/serverui` 피드백, 스크립트 거절 시 접속 끊김 문구가 클라이언트 언어로 나오는지 확인. 서버 번들에 `lang/ko_kr.json`을 넣은 팩이 동기화되어 번역되는지 확인.

## 진행 상황 (2026-11-15)

1~6단계를 모두 구현했다. 사용법은 [i18n.md](i18n.md).

- 키 785개(`en_us.json`, `ko_kr.json`). `ko_kr` 값은 원래 문구와 같아서 기존 테스트와 골든 스냅샷은 고치지 않았다.
- 계획과 달라진 점
  - lang 파일은 Fabric 뿐 아니라 NeoForge 에도 리소스 srcDir 로 추가했다(개발 실행에서 리소스팩에 잡히게. jar 는 `EXCLUDE` 로 중복 없음).
  - 언어 변경 감지는 리로드 리스너 대신 클라이언트 틱에서 고른 언어와 언어 테이블이 바뀌었는지 본다(`McI18nClient.poll`).
  - 번역하지 않고 남긴 것: 로그 전용 문구(`ServerBundleBuilder` 경고, `ActionSchema` 사유, 프로토콜 위반, 백엔드의 이미지/영상 읽기 오류), 모드 개발자용 API 예외, `config.toml` 기본 주석.
- 확인한 것: `:core:test`, `:script-graal:test`, `:fabric:build`, `:neoforge:build`. `-Plang=en_us` 로 core 테스트를 돌리면 964개 중 78개가 실패하는데 모두 한국어 문구를 찾는 단정이다(제품 코드의 예외는 없음).
- 아직 확인하지 못한 것: 게임 안에서 언어를 바꿔 보는 수동 확인(영어에서 에디터의 좁은 칸에 문구가 넘치는지 포함), 전용 서버 + 클라이언트로 발행 결과/접속 끊김 문구 확인.

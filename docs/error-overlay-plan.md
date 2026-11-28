# Vite 스타일 UI 오류 화면 계획

> 상태: 1~7단계 구현 완료(2026-11-16). 사용자 문서는 [error-overlay.md](error-overlay.md). 인게임 확인은 아래 "검증" 참고.

## Context
현재 오류 표시는 `ErrorOverlay`(core/.../doc/ErrorOverlay.java)의 **한 줄짜리 띠**뿐이다.
- 메시지는 `String` 하나(`Message(boolean, String)`), 파일/줄/스택 없음, 6줄 넘으면 잘림, 개행은 공백으로 뭉개짐.
- 스크립트 오류는 주황 "경고"로 6초 뒤 사라지고, prelude 의 `console.error('Uncaught ' + err.stack)` 가 줄 단위로 쪼개져 스택 프레임마다 띠가 하나씩 생긴다. `GraalScriptRuntime.describe()` 는 `getSourceLocation()`/guest 스택을 읽지 않는다.
- CSS 경고에는 줄 번호가 없고, layout/paint 예외는 잡히지 않아 MC 렌더 루프로 올라간다.
- HUD·화면 교체(ScreenReplacer)·`/uiux open` 실패·이미지/미디어 로드 실패는 로그나 채팅에만 남는다.

목표: **개발 모드에서** UI 관련 오류가 나면 Vite 오류 화면처럼 화면 전체를 어둡게 덮고
「종류 · 메시지 · 파일:줄:열 · 코드 프레임 · 스택」을 보여주는 **완전 차단형** 패널을 띄운다.
파일을 고쳐 핫리로드가 성공하면 자동으로 사라진다.

### 확정된 결정 (사용자 답변)
- 표시 조건: **개발 모드에서만** — 새 설정 `[errors] overlay = "auto" | "on" | "off"`, auto = `hotReload.enabled || editor.enabled`. off/비개발 모드에서는 지금의 띠(ErrorOverlay)를 그대로 유지.
- 동작: **완전 차단** — 오류 패널이 떠 있으면 마우스/키 입력은 패널만 받는다. Esc/X 로 닫으면(dismiss) 해당 오류들은 숨김, 새 오류가 오면 다시 뜬다. 패널이 없을 때 Esc 는 평소처럼 화면을 닫는다.
- 범위: 화면(UiScreen/UiContainerScreen), HUD, 화면 열기 실패(`/uiux open`, 서버 UI). (layout/style 값 파싱의 조용한 폴백 수집은 이번 범위 밖)
- **vanilla 화면 교체(ScreenReplacer) 실패는 오류 화면을 띄우지 않는다** — 실패해도 원래 vanilla 화면이 그대로 보이므로, 콘솔(로그)에만 자세히 남긴다.
- 경고(severity=WARNING)는 차단하지 않는다: 우하단 배지 `⚠ N` → 클릭하면 같은 패널을 목록 모드로 연다.

## 진행 상황
| 단계 | 내용 | 상태 |
|---|---|---|
| 1 | 진단 모델 + CodeFrame + UiDocument 어댑터 | **완료** (2026-11-16) |
| 2 | XML/CSS 위치 정보 | **완료** (2026-11-16) |
| 3 | 스크립트 위치/스택 + prelude reportError | **완료** (2026-11-16) |
| 4 | ErrorPanel 렌더러 + UiScreen/UiContainerScreen 통합 + 설정 | **완료** (2026-11-16) |
| 5 | layout/paint 예외 포착, 리소스 실패 | **완료** (2026-11-16) |
| 6 | HUD 배지, UiErrorScreen, `/uiux errors`, 화면 열기 실패, 화면 교체 실패 로그 정리 | **완료** (2026-11-16) |
| 7 | i18n, 문서 | **완료** (2026-11-16) — 데모 UI 는 만들지 않음(일부러 깨진 파일을 기본 제공하지 않는다) |

구현 메모(계획에서 바뀐 점):
- 코드: `core/.../diag/{SourcePos,CodeFrame,UiDiagnostic,Diagnostics,DiagnosticsHub,JsStack,ErrorPanel,ErrorView}.java`,
  `backend-mc26/.../screen/{DevErrors,UiErrorScreen}.java`.
- 닫은(dismiss) 기록은 `Diagnostics` 가 아니라 화면마다의 `ErrorView` 가 갖는다. 핫리로드를 할 때마다 지운다.
- `console.warn/error` 는 **경고**(배지)다. Graal 은 둘 다 같은 stderr 로 내보내 구분할 수 없다. 오류 패널은 잡히지 않은 예외만 연다.
- 잡히지 않은 오류는 prelude 의 `R.report` 가 `B.reportError(text)` 로 한 번에 보낸다. 받을 문서가 없으면(Worker) 예전처럼 `console.error` 로 남긴다.
- 문서 안 `<script>` 의 Graal 소스 이름은 `inline-script.js`, `inline-script-2.js`... 로 바꿨다. 예전 이름 `(인라인)` 에는 괄호가 있어 스택의 `file:line:col` 을 읽을 수 없었다.
  메시지에는 여전히 `(인라인)` 이 보인다.
- 줄 번호를 지키려고 CSS 주석 안의 줄바꿈을 남긴다. `UiNode` 에 `sourceLine`/`sourceFile` 을 더했다.
- 개발 모드 판정은 화면의 `Options` 가 아니라 설정 파일에서 한다(`DevErrors.enabled()`). 서버 UI 는 `Options.hotReload` 를 늘 true 로 강제하기 때문이다.
- 오류 패널이 열려 있어도 F8(에디터)은 통과시킨다.
- 레이아웃 값 파싱의 조용한 폴백은 범위 밖이라 그대로다.

## 설계

### 1. 진단 모델 — `core/.../core/diag/` (신규 패키지)
- `UiDiagnostic` record: `Severity(ERROR, WARNING)`, `Kind(XML, CSS, SCRIPT, RUNTIME, RESOURCE, SCREEN)`, `message`, `@Nullable SourcePos pos`(file, line, column), `List<String> stack`, `List<String> frame`(생성 시 캡처한 주변 소스 5~7줄), `firstSeen/lastSeen`, `count`.
  - 동일성 키 = kind+message+pos → 중복은 count 증가(지금의 `runtimeWarnings` 중복 접기 동작 계승).
- `Diagnostics` (문서별 수집기, thread-safe): `report(UiDiagnostic)`, `snapshot()`, `clearLoad()`, `dismiss(keys)`, `hasUndismissedErrors()`.
- `CodeFrame.capture(String source, int line, int col)` — 앞뒤 줄 + 줄번호 + `^` 마커 문자열 생성(순수 함수, 테스트 용이).
- `DiagnosticsHub` (정적, 클라이언트 전역 링 버퍼 ~50개): 문서가 없는 오류(HUD, `/uiux open`, 서버 UI 열기)를 받는 곳.

`UiDocument` 연결 (core/.../doc/UiDocument.java):
- 기존 `warn(String)`/`addRuntimeWarning` 는 `diagnostics().report(WARNING, RUNTIME, msg)` 어댑터로 유지(호출부 수십 곳 그대로 둠).
- `warnings()` 는 하위 호환용으로 유지(비개발 모드 띠, 로그, 테스트에서 사용) — 내부적으로 snapshot 의 message 로 만든다. 개발 모드에선 런타임 오류의 6초 TTL을 적용하지 않음(경고만 TTL).
- 신규 `report(UiDiagnostic)` 공개 메서드.
- `layout()`(≈831), `paint()/doPaint()`(≈953-970) 을 try/catch(RuntimeException) 로 감싸 `RUNTIME` ERROR + Java 스택(상위 ~12프레임) 보고. 같은 예외가 매 프레임 반복돼도 count 만 증가. paint 실패 프레임에는 문서 그리기를 건너뛰고 오버레이만 그림.

### 2. 소스 위치 확보
- **XML**: `UiParseException` 에 `column`, `file` 추가(xml/UiParseException.java, UiParser.java:68-70). `UiDocumentLoader` 가 파일 경로를 채우고 CodeFrame 캡처. `UiExpander` include 오류(62-220)도 메시지+줄 유지해 진단으로 보고.
- **CSS**: `Stylesheet.parse` 에서 offset→line 변환표를 만들고 `sheet.warnings`(165-370) 를 `List<UiDiagnostic>`(CSS, WARNING, pos) 로 바꾼다. 파일명은 `UiDocumentLoader`(65-110)가 `<link>`/`@import`/인라인 `<style>`(XML 줄 오프셋 더함) 별로 지정.
- **스크립트** (script-graal/.../GraalScriptRuntime.java) — 구현에서 `console.*` 은 경고로 바꿨다(위 메모):
  - `describe()`(446) 에서 `e.getSourceLocation()` → file/line/column, `e.getPolyglotStackTrace()` 의 guest 프레임 → stack. `ScriptRuntime.ScriptException`(core/.../script/ScriptRuntime.java:80) 에 `pos`, `stack` 필드 추가.
  - `ScriptHost.invoke()/loadScripts()`(381, 384, 249-267) 에서 `doc.warn` 대신 `doc.report(ERROR, SCRIPT, ...)`. 소스 텍스트는 ScriptHost 가 이미 읽어 두므로 CodeFrame 캡처 가능.
  - prelude `00-prelude.js:93-106` 의 `R.report` 가 `console.error` 여러 줄 대신 호스트 함수(예: `__uiux.reportError(name, message, stack)`) 한 번 호출 → Java 쪽에서 JS 스택 문자열 파싱(`at fn (file:line:col)`)해 첫 프레임을 pos 로. 로그(console.error)는 그대로 한 번 남김.
  - `console.error` 는 ERROR, `console.warn` 은 WARNING 진단(스택 없음).
- **리소스**: `ExternalImages`(mc26/render/ExternalImages.java:157), `McGfx` 스프라이트/아이템(38-289), `MediaPlayer.fail`(117), `ExternalVideos`(203) 의 실패를 `RESOURCE` WARNING 으로. 비동기 로드라 문서를 모르므로 `UiDocument.paint` 동안 ThreadLocal `Diagnostics.current()` 를 세우고, 비동기 실패는 URL 키로 기록 → 해당 리소스를 그리는 다음 프레임에 현재 문서로 보고(중복 1회).

### 3. 오류 화면 렌더러 — `core/.../core/diag/ErrorPanel.java` (신규, UiGfx 만 사용)
- 화면 전체 반투명 검정(0xC8000000) + 가운데 패널(최대 폭 화면의 90%, 짙은 배경, 상단 빨강 라인).
- 헤더: `[SCRIPT] 오류` + `1 / 3` + `◀ ▶` + `X`. 본문(스크롤):
  1. 메시지 — 줄바꿈 래핑(자르지 않음), 빨강.
  2. `파일:줄:열` — 회색 링크풍.
  3. 코드 프레임 — 고정 너비 느낌의 줄번호 열, 오류 줄 강조 배경, `^` 마커.
  4. 스택 — 최대 8줄, 넘으면 `… +N` (클릭 펼침).
  5. 같은 오류 반복 시 `×count`.
- 푸터: `Esc 닫기 · ←/→ 이전/다음 · 파일을 고치면 자동으로 닫힘`.
- 입력 API: `mouseClicked/scrolled/keyPressed(...) → boolean consumed`, 상태(`index`, `scroll`, `expanded`)는 `ErrorPanelState` 에. 경고 배지 `paintBadge()`.
- 기존 `ErrorOverlay` 는 비개발 모드 띠로 남기되, 입력을 `List<UiDiagnostic>` 로 받도록 맞춘다.

### 4. 호스트 통합 (backend-mc26)
- 설정: `UiConfig.DEFAULT_TEXT`(core/.../doc/UiConfig.java:16-54) 에 `[errors] overlay = "auto"` 추가. `UiScreen.Options`(UiScreen.java:57)에 `errorOverlay` 추가, `UiOpener.options()`(43-46) 및 인라인 생성부(65-67, 130-132), `ClientSync.java:316` 에서 계산.
- **UiScreen**: `error` 문자열 필드 → 로드 실패 `UiDiagnostic`. `reload()`(239-256) 성공 시 문서 진단의 load 부분이 새 문서로 바뀌므로 자동으로 사라지고 dismiss 상태도 초기화. `extractRenderState`(388-391) 에서 개발 모드면 `ErrorPanel`, 아니면 기존 띠. `mouseClicked/keyPressed/charTyped/mouseScrolled` 앞단에서 패널이 열려 있으면 패널로 보내고 소비(완전 차단). 에디터 모드는 기존 상태바 유지(이번 범위 밖).
- **UiContainerScreen**(461-463): 같은 경로. 로드 실패용 `error` 필드 추가.
- **HUD**(mc26/hud/HudManager.java:71, 129): HUD 는 입력을 받지 못하므로 오류 시 HUD 우상단에 빨간 배지 `HUD 'id': 오류 N — /uiux errors` 표시, 진단은 `DiagnosticsHub` 로.
- **화면 열기 실패**: `UiOpener`(91-141), `ClientSync`(323) 실패를 `DiagnosticsHub` 에 보고하고, 개발 모드면 신규 `UiErrorScreen`(MC `Screen`, `ErrorPanel` 사용)을 띄운다. 닫으면 이전 화면으로 돌아감.
- **화면 교체 실패**(`ScreenReplacer` 112-136): 오류 화면·배지·`DiagnosticsHub` 보고 없이 **콘솔 로그만**. 대신 로그 내용을 진단 모델 기준으로 보강한다 — `[better-uiux] screen replace failed: <screenId> → <ui id>` + 종류·메시지·`파일:줄:열`(+ 스크립트/런타임이면 스택), WARN 레벨. 같은 (screenId, message) 는 팩 리로드 전까지 한 번만 기록(매번 화면 열 때마다 반복되지 않게).
- 명령 `/uiux errors`: `DiagnosticsHub` 전체를 `UiErrorScreen` 으로 열기(HUD 오류 확인용).

### 5. i18n / 문서
- `en_us.json`, `ko_kr.json` 에 패널 라벨(kind 이름, 푸터 힌트, 배지, `/uiux errors`) 추가.
- 구현 시작 시 `docs/error-overlay-plan.md` 로 이 계획을 옮기고(기존 plan 형식: `> 상태`, `## 배경`, `## 확정된 결정`, `## 진행 체크리스트`), 사용자 문서 `docs/error-overlay.md` 작성. `docs/scripting.md` 의 오류 항목에서 링크.

## 진행 단계
1. 진단 모델 + CodeFrame + UiDocument 어댑터 (동작 변화 없음, 테스트 통과 확인)
2. XML/CSS 위치 정보
3. 스크립트 위치/스택 + prelude reportError
4. ErrorPanel 렌더러 + UiScreen/UiContainerScreen 통합 + 설정
5. layout/paint 예외 포착, 리소스 실패
6. HUD 배지, UiErrorScreen, `/uiux errors`, 화면 열기 실패, 화면 교체 실패 로그 정리
7. i18n, 문서, 데모 UI(깨진 XML/CSS/JS 예제)

## 검증
- 단위 테스트(core): `CodeFrame`, `Diagnostics` 중복/dismiss, `Stylesheet` 경고 줄 번호, `UiParser` 열 번호, `ErrorPanel` 을 가짜 UiGfx/TextMetrics 로 그려 래핑·스크롤 확인(기존 `UiDocumentLoaderTest:71` 갱신). script-graal: 구문 오류/런타임 throw/Promise reject 의 file:line 과 스택 확인.
- `gradlew :core:test :script-graal:test` 및 전체 빌드.
- 실제 클라이언트(run 스킬): 개발 run config(`fabric/run/config/better-uiux/config.toml`)에서
  1) XML 태그 깨기 → 패널, 코드 프레임 확인 → 고치고 저장 → 자동으로 닫힘
  2) CSS 알 수 없는 속성 → 경고 배지, 클릭 시 패널, 줄 번호
  3) 스크립트 `throw` / 핸들러 안 오류 / 존재하지 않는 함수 → 차단 패널, 입력 막힘, Esc 해제
  4) HUD 문서 깨기 → 배지 + `/uiux errors`
  5) 화면 교체 팩 깨기 → 오류 화면 없이 vanilla 화면 그대로, 로그에 파일:줄과 메시지가 한 번만 남는지
  6) `[errors] overlay = "off"` → 기존 띠로 돌아가는지

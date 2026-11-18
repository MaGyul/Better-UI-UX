# 스크립트·스타일 코드 편집 계획 (외부 편집기 + 인게임 편집기 + VS Code 확장)

> 상태: **V0, A 완료**(2026-11-18), 다음은 C1. 관련 문서: [editor.md](editor.md), [editor-roadmap.md](editor-roadmap.md), [scripting.md](scripting.md),
> [script-modules.md](script-modules.md), [error-overlay-plan.md](error-overlay-plan.md), [uicss-reference.md](uicss-reference.md).

지금 에디터는 속성 패널에서 CSS 규칙(문서 안 `<style>`, `<link>` 외부 파일, `@keyframes`)만 값 단위로 고칠 수 있고,
`.uijs` 스크립트와 `.uicss` 파일 전체를 편집할 방법이 없다. GLFW 창 안에 Monaco 를 넣는 것(CEF)이나 Swing/JavaFX 창을 띄우는 것은
headless AWT, macOS 메인 스레드 충돌, 네이티브 배포 때문에 하지 않는다(2026-11-18 결정). 대신:

- **A. 외부 편집기 연동**: 에디터에서 파일을 VS Code 등으로 열고, 저장하면 기존 핫리로드로 반영한다.
- **B. 인게임 경량 편집기**: 짧은 수정을 위해 게임 안에서 파일 전체를 글자로 고친다.
- **C. VS Code 확장 + 타입 정의**: JS 분석은 TypeScript 언어 서비스(tsserver)를 그대로 쓰고, 게임은 "지금 무엇이 있는지"를 `.d.ts` 로 알려 준다.
  확장은 UIML↔JS 연결과 게임 실시간 연결을 맡는다.

## 진행 현황
단계 하나를 마칠 때마다 이 표와 위 상태 줄을 갱신한다. 계획과 다르게 정한 것은 "변경 기록"에 남긴다.

| 단계 | 내용 | 상태 |
|---|---|---|
| V0 | 검증: `.uijs` 를 tsserver 가 JS 로 분석하는지(구성 프로젝트 포함·`checkJs`·전역 `.d.ts`) | **완료** (2026-11-18) — 확장의 TS 플러그인이 필요(아래 V0 결과) |
| A | 외부 편집기로 열기(버튼·단축키·명령), 편집기 설정, 외부 저장 → 핫리로드 확인 | **완료** (2026-11-18) — 사용법은 [editor.md](editor.md#외부-편집기로-열기-스크립트스타일-파일-전체-편집) |
| C1 | 게임이 `.d.ts` + `jsconfig.json` 생성(DOM·전역·모듈·레지스트리 스냅샷) | 대기 |
| C1b | 최소 VS Code 확장: `.uijs` 언어 등록 + TS 서버 플러그인(V0 결과의 세 가지 처리) | 대기 |
| B | 인게임 코드 편집기 오버레이(줄 번호·하이라이트·찾기·저장·오류 줄) | 대기 |
| C2 | VS Code 확장(정적): 문서별 id 타입, `script:fn` 연결·검사, UIML/UICSS 자동 완성 | 대기 |
| C3 | 실시간 브리지(개발 모드): 런타임 오류·콘솔·DOM 보기·즉시 반영 | 대기 |

순서 이유: V0 결과가 C1 의 파일 배치(확장자, jsconfig 모양)를 정한다. A + C1 + C1b 까지 하면 외부 편집기에서 자동 완성·오류가 나오므로 체감이 가장 크다(V0 결과: `.uijs` 는 확장 없이는 분석되지 않는다).
B 는 독립적이라 C1 다음에 한다. C2/C3 은 확장 배포가 따로 필요해서 뒤로 둔다.

### 작업 규칙
- 단계는 순서대로 진행하고, 앞 단계 테스트가 통과한 뒤 다음 단계를 시작한다.
- 확정된 결정을 바꿔야 하면 구현 전에 사용자에게 확인한다.
- 사용자 안내는 `docs/editor.md`(A, B), `docs/scripting.md`(C) 에 반영한다.
- GameTest 는 `-PgameTests=이름` 으로 바뀐 부분만 돌리고, 전체는 마지막에 한 번.

### 변경 기록
- **C1b 추가**(2026-11-18, V0 결과): 확장 없이 `jsconfig.json` 만으로는 `.uijs` 가 분석되지 않아, 원래 C2 에 있던 확장 중 "언어 등록 + TS 플러그인" 만 떼어 C1 바로 뒤로 당겼다.
  `jsconfig.json` 에는 `strict` 를 명시한다(TS 5.9 와 6.0 의 기본값이 달라 같은 코드에 다른 오류가 나왔다).
- **A / 안전 장치 추가**(2026-11-18): Windows 에서 `code.cmd` 를 `ProcessBuilder` 로 그냥 실행하면 cmd.exe 가 따옴표 없는 `&` 를 명령 구분으로 해석한다
  (시험: 경로 `C:/a&b/x.uijs` 에서 `b` 를 명령으로 실행하려 했다. 자바는 공백이 있을 때만 따옴표로 묶는다). 팩 폴더 이름은 바깥(내려받은 팩)에서 오므로
  - VS Code/VSCodium 의 `code.cmd` 는 안의 줄(`"%~dp0..\Code.exe" "%~dp0..\<버전>\resources\app\out\cli.js" %*`)을 읽어 `ELECTRON_RUN_AS_NODE=1` 로 실행 파일을 직접 부른다
    (실제 VS Code 1.146 으로 `--version` 확인),
  - 그 밖의 `.cmd/.bat` 에는 `& | < > ^ % ! "` 가 든 인자를 넘기지 않고 오류를 알린다,
  - OS 기본 연결로 실행 파일을 "열면" 실행되므로 UI 글 파일 확장자만 연다.
- **A / 단추 글자**(2026-11-18): `↗` 는 마인크래프트 글꼴에서 거의 보이지 않아(GUI 배율 1 스크린샷) `»` 를 쓴다.
- **A / 에디터 중 핫리로드**: 원래 에디터가 열려 있으면 파일 감시를 무시했다. 이제 `EditorController.externalChanged()` 로 넘긴다
  (문서가 바뀌었고 변경이 없으면 받아들임·되돌리기 한 단계, 변경이 있으면 알리기만, 연결 파일만 바뀌었으면 다시 그리기. 에디터가 직접 쓴 파일은 내용 지문으로 걸러 알림을 덮지 않는다).
- **A / 미룬 것**: 오류 오버레이의 파일:줄 누르면 열기는 C3(실시간 브리지)과 같이 한다(오버레이 쪽 클릭 처리 정리가 필요).

---

## V0. `.uijs` 검증

**질문**: VS Code 의 JS 언어 기능(tsserver)이 `.uijs` 파일에서 (1) 구성 프로젝트(`jsconfig.json`)에 들어가는가, (2) `checkJs` 오류가 나오는가,
(3) 우리가 만든 전역 `.d.ts`(예: `mc`, `storage`)를 보는가, (4) `require('./x')` 가 다른 `.uijs` 를 찾는가.

**방법**: scratchpad 에 typescript 를 설치하고 tsserver 를 프로토콜로 직접 몰아서(VS Code 가 하는 것과 같은 요청: `updateOpen` +
`scriptKindName: "JS"`) 경우별로 `projectInfo` 와 `semanticDiagnosticsSync` 를 본다.

| 경우 | 설정 |
|---|---|
| 1 | 아무 설정 없이 `.uijs` 를 JS 로 열기(VS Code `files.associations` 만 한 상태) |
| 2 | `jsconfig.json` 에 `include: ["**/*.uijs"]` |
| 3 | tsserver `configure` 의 `extraFileExtensions`(`.uijs`, JS) — VS Code 확장/플러그인이 넣을 수 있는 방식 |
| 4 | 파일 첫 줄 `// @ts-check` + `/// <reference path>` (설정 없이 동작하는 최후 수단) |
| 5 | (비교) 같은 내용을 `.js` 로 |

결과와 결정은 아래 "V0 결과"에 적는다.

## A. 외부 편집기 연동

- 에디터 File 메뉴에 **"외부 편집기로 열기"**: 지금 문서(`.uiml`), 연결된 `<script src>`/`<link href>` 파일을 하위 메뉴로. 속성 패널의
  "스타일시트: 파일" 구역 머리와 스크립트 이벤트 칸(`script:fn`)에도 여는 버튼. 단축키 `Ctrl+E`.
- 여는 방법(AWT `Desktop` 은 쓰지 않는다): config `[editor] externalEditor`
  - `"auto"`(기본): PATH 의 `code` → `codium` → OS 기본 연결(Windows `cmd /c start ""`, macOS `open`, Linux `xdg-open`)
  - 명령 템플릿: `"code -g {file}:{line}"` 처럼 `{file}` `{line}` `{dir}` 을 치환. `ProcessBuilder` 로 실행, 인자는 공백 분리 후 치환(셸을 거치지 않는다).
  - VS Code 계열이면 폴더(`config/better-uiux/ui` 또는 팩 루트)를 함께 열어 `jsconfig.json` 이 잡히게 한다(`code {dir} -g {file}:{line}`).
- **기본 제공 파일**(jar 리소스)은 직접 열 수 없으므로 외부 스타일시트 편집과 같은 규칙으로 사용자 폴더에 복사본을 만든 뒤 연다(알림으로 안내).
- 외부 저장 → `UiFileWatcher` 핫리로드. 에디터가 열려 있으면 지금처럼 에디터 쪽 변경과 충돌을 감지한다(저장 시 파일 변경 감지). 에디터에 변경이 없으면
  외부 변경을 바로 다시 불러온다(선택 요소는 id/경로로 유지).
- 오류 오버레이의 오류 줄(파일:줄)을 누르면 같은 방법으로 연다.

테스트: 명령 템플릿 치환·인자 분리 단위 테스트, 기본 제공 파일 복사 경로 테스트. GameTest 는 외부 프로세스 대신 가짜 런처를 주입해 불린 인자를 확인.

## C1. 타입 정의 생성 (`.d.ts` + `jsconfig.json`)

게임(클라이언트) 시작 시와 `/uiux types` 명령으로 `config/better-uiux/types/` 에 쓴다. 모드 버전·형식 버전이 같고 내용이 같으면 다시 쓰지 않는다.

| 파일 | 내용 | 출처 |
|---|---|---|
| `uiux-dom.d.ts` | `document`, `Element` 와 위젯별 하위 타입(`value`, `checked` 등), 이벤트, 타이머, `console`, Worker | 손으로 쓴 리소스(DOM 프렐류드와 같이 관리) |
| `uiux-globals.d.ts` | `mc`, `storage`, `globalStorage`, `onInit` 등 전역 | 손으로 쓴 리소스 |
| `uiux-modules.d.ts` | `require('uiux:player')` 등 모듈별 `declare module` | 내장 모듈은 손으로 쓴 타입, 다른 모드 모듈은 `functions()` 로 `(...args: any[]) => any` 자동 생성 |
| `uiux-registry.d.ts` | 아이템/블록 id, 언어 키, 허용 명령어 첫 단어, 서버 state 키(마지막 접속 기준)를 리터럴 유니온으로 | 게임 레지스트리·설정 스냅샷 |
| `jsconfig.json`(UI 폴더·팩 루트) | `checkJs`, `lib: ["es2024"]`(브라우저 `dom` lib 는 빼고 우리 DOM 을 쓴다), `types` 폴더 포함 | 생성. 사용자가 고친 파일은 덮어쓰지 않는다(머리 주석 표시로 판별) |

- `ScriptModule` 에 `default String typings() { return null; }` 를 더한다(모듈 본문 `.d.ts` 조각). 다른 모드도 타입을 줄 수 있다.
- 형식 버전 `// @uiux-types 1` 을 머리에 쓴다. C2 확장이 이 값을 보고 호환을 판단한다.
- `.uijs` 확장자 처리는 V0 결과를 따른다.

테스트: 생성 결과를 tsc(`--noEmit`)로 검사하는 Gradle 작업(노드가 있으면), 예제 스크립트(`api_demo/assets/js/*.uijs`)가 오류 0 인지 확인.
`typings()` 가 없는 모듈의 자동 타입 단위 테스트.

## B. 인게임 코드 편집기

- `XmlViewOverlay`(읽기 전용)를 키워 **CodeEditorOverlay** 로: 파일 하나를 전체 화면 가까이 띄운다. File 메뉴 "코드 편집" 과 A 의 여는 자리에서
  "게임 안에서 열기" 로 연다.
- 글자 편집은 `TextEditModel`(여러 줄) 재사용. 줄 번호, 현재 줄 강조, 탭=공백 둘(파일 들여쓰기 감지), 자동 들여쓰기, 괄호 짝 표시, 선택·복사·붙여넣기, Ctrl+Z/Y,
  Ctrl+F/H(찾기/바꾸기), Ctrl+G(줄 이동), Ctrl+S 저장, Esc 닫기(저장 확인). IME 는 에디터와 같은 연결을 쓴다.
- 하이라이트: XML/CSS/JS 세 가지 간단한 토크나이저(줄 단위 상태 + 문자열/주석 여러 줄 이어짐). 보이는 줄만 칠한다.
- 저장하면 그 파일만 다시 불러오고, 오류(파싱·스크립트)는 오류 오버레이 대신 편집기 아래 줄에 파일:줄 로 보이고 그 줄에 표시한다.
- 큰 파일: 보이는 줄만 그리기, 토큰 결과는 줄 단위 캐시(편집한 줄부터 다시).
- 외부 편집기와 같은 파일을 동시에 고치면 저장 시 변경 감지(A 와 같은 규칙).

테스트: 토크나이저 단위 테스트(골든), 편집 명령(들여쓰기·찾기/바꾸기) 단위 테스트, GameTest(열기→입력→저장→핫리로드 반영, 한글 입력).

## C2. VS Code 확장 (정적)

저장소에 `vscode/` 폴더(TypeScript, Gradle 과 따로 `npm` 빌드). 배포는 VS Code Marketplace + Open VSX.

- `.uiml`/`.uicss`/`.uijs` 언어 등록(`.uijs` 는 V0 결과에 따라 JS 로 분석되게).
- UIML: Red Hat XML 확장이 있으면 `docs/schema/uiml.xsd` 를 연결하고, 없으면 자체 자동 완성(태그·속성은 C1 이 생성하는 스키마 JSON 사용).
- **문서별 타입**: 스크립트를 쓰는 `.uiml` 을 읽어 `getElementById('buy')` 같은 호출의 id 를 리터럴로 좁혀 위젯 타입을 준다(없는 id 는 경고).
  방법은 TS 플러그인(`typescriptServerPlugins`)으로 가상 `.d.ts` 를 넣는 것이 1안, 확장이 `types/doc-<id>.d.ts` 를 쓰는 것이 2안.
- `onClick="script:buy"` ↔ 함수: 정의로 이동, 없는 함수 경고, 이름 바꾸기 연동, 자동 완성.
- `.uicss`: 속성·값 자동 완성과 검사(C1 이 CSS 속성 목록 JSON 도 생성), 색 미리보기, `var(--x)` 정의로 이동.
- 형식 버전이 안 맞으면 "게임 쪽 Better UI/UX 를 업데이트하세요/확장을 업데이트하세요" 안내.

## C3. 실시간 브리지 (개발 모드)

- 게임: 개발 모드(오류 오버레이와 같은 조건)에서만 `127.0.0.1:<포트>` WebSocket 을 연다. 포트와 임의 토큰은 `config/better-uiux/.bridge.json` 에 쓴다(확장이 읽는다).
  외부 주소는 받지 않고, 토큰이 틀리면 끊는다.
- 게임 → 확장: 런타임 오류(파일·줄·스택) → VS Code 문제 패널, `console.*` → 출력 창, 열린 문서 목록, 레지스트리 스냅샷 갱신(C1 파일 다시 쓰기 신호).
- 확장 → 게임: 문서 열기/다시 불러오기, 열린 문서의 DOM 트리 보기(트리 뷰), 요소 강조(게임 화면에 외곽선), 콘솔 eval(그 문서의 스크립트 샌드박스 안에서만,
  설정 `[editor] bridgeEval` 기본 꺼짐).
- 프로토콜은 JSON 메시지 `{t:"...", ...}`, 형식 버전을 첫 메시지에서 교환.

테스트: 브리지 서버 단위 테스트(토큰, 외부 주소 거부, 메시지 왕복), 확장은 `@vscode/test-electron` 로 연결 테스트(가짜 서버).

---

## V0 결과

2026-11-18, VS Code 1.146 에 든 TypeScript 6.0.3 의 tsserver 와 TypeScript 5.9.3 으로 확인했다. 시험 파일: `mc.nope()`(없는 메서드),
`undefinedVar`(없는 변수), `require('./util.uijs').missing()`, `require('./lib/demo.js').nothing()`, 전역 `.d.ts` 의 `mc`.

| 경우 | 프로젝트 | 전역 `.d.ts` | 없는 변수/메서드 오류 | `require('./x.uijs')` |
|---|---|---|---|---|
| 1 설정 없음(`files.associations` 만) | 추론 | ✗ | ✗(`checkJs` 꺼짐) | ✗ |
| 1b 설정 없음 + 사용자 설정 implicit `checkJs` | 추론 | ✗ | ○ | ✗ 모듈 못 찾음 |
| 2 `jsconfig.json` `include: **/*.uijs` | **추론**(include 무시) | ✗ | ✗ | ✗ |
| 3 2 + tsserver `extraFileExtensions` | 구성 | ○ | ○ | ✗ 모듈 못 찾음 |
| 4 `// @ts-check` + `/// <reference>` 머리 | 추론 | ○ | ○ | ✗, 브라우저 `lib.dom` 이 섞여 우리 DOM 타입과 겹친다 |
| 6 2 + **TS 서버 플러그인**(아래) | 구성 | ○ | ○ | ○(내보낸 함수 타입까지) |
| 5 (비교) 같은 내용을 `.js` 로 | 구성 | ○ | ○ | ○ |

결론:
- **확장 없이는 안 된다.** tsserver 는 모르는 확장자를 `jsconfig.json` 의 `include` 에서 빼 버리고, VS Code 는 `extraFileExtensions` 를 스스로 보내지 않는다.
  `// @ts-check` 머리(경우 4)는 확장 없이 되는 유일한 방법이지만 파일마다 줄을 넣어야 하고 `.uijs` require 와 DOM 타입이 깨져서 쓰지 않는다.
- **TS 서버 플러그인 하나로 `.js` 와 같아진다**(경우 6 = 경우 5, TS 5.9/6.0 둘 다). 플러그인이 하는 일은 세 가지:
  1. `projectService.setHostConfiguration({ extraFileExtensions: [{ extension: ".uijs", scriptKind: JS }] })` — **`create` 안에서 바로 부르면 열린 파일이 추론 프로젝트에
     남는다.** `setTimeout(…, 0)` 으로 미뤄 부르면 프로젝트를 다시 만들면서 `jsconfig.json` 프로젝트로 옮겨 간다.
  2. `languageServiceHost.getScriptKind` 를 감싸 `.uijs` 는 JS 로 — 열리지 않은 `.uijs`(require 대상)가 JS 로 읽히지 않아 "is not a module" 이 나왔다.
  3. `languageServiceHost.resolveModuleNameLiterals` 를 감싸 상대 경로 `./x.uijs` 가 실제 파일이면 `resolvedFileName` 을 그 파일, `extension: .js` 로 돌려준다.
- 모듈은 지금도 `.js` 로 쓸 수 있고(게임은 `.js .cjs .uijs .json` 을 require 한다) 예제도 `require('./lib/demo.js')` 를 쓴다. 저장소 안에 `.uijs` 를 require 하는 곳은 없다.
- 남은 확인: 실제 VS Code 창에서(`files.associations` 대신 확장의 언어 등록 + `typescriptServerPlugins`) 같은 결과인지 C1b 에서 `@vscode/test-electron` 으로 본다.
  VS Code 는 문서 언어가 `javascript` 이면 `updateOpen` 에 `scriptKindName: "JS"` 를 넣는다(1.146 `typescript-language-features` 코드에서 확인) — 시험 드라이버가 같은 요청을 보냈다.

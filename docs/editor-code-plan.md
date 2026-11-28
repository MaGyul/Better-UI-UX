# 스크립트·스타일 코드 편집 계획 (외부 편집기 + 인게임 편집기 + VS Code 확장)

> 상태: **전 단계 완료**(V0, A, C1, C1b, B, C2, C3 — 2026-11-18). 관련 문서: [editor.md](editor.md), [editor-roadmap.md](editor-roadmap.md), [scripting.md](scripting.md),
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
| C1 | 게임이 `.d.ts` + `jsconfig.json` 생성(DOM·전역·모듈·레지스트리 스냅샷) | **완료** (2026-11-18) — 사용법은 [scripting.md](scripting.md#vs-code-에서-쓰기-자동-완성오류-표시) |
| C1b | 최소 VS Code 확장: `.uijs` 언어 등록 + TS 서버 플러그인(V0 결과의 세 가지 처리) | **완료** (2026-11-18) — [vscode/README.md](../vscode/README.md) |
| B | 인게임 코드 편집기 오버레이(줄 번호·하이라이트·찾기·저장·오류 줄) | **완료** (2026-11-18) — 사용법은 [editor.md](editor.md#게임-안의-코드-편집기) |
| C2 | VS Code 확장(정적): 문서별 id 타입, `script:fn` 연결·검사, UIML/UICSS 자동 완성, **팩 폴더 바로 열기(D1)** | **완료** (2026-11-18) — C2a~C2e, [vscode/README.md](../vscode/README.md) |
| C3 | 실시간 브리지(개발 모드): 런타임 오류·콘솔·DOM 보기·즉시 반영, **게임 자동 찾기·연결과 게임 밖 폴더 연결(D2)** | **완료** (2026-11-18) — C3a~C3c |

순서 이유: V0 결과가 C1 의 파일 배치(확장자, jsconfig 모양)를 정한다. A + C1 + C1b 까지 하면 외부 편집기에서 자동 완성·오류가 나오므로 체감이 가장 크다(V0 결과: `.uijs` 는 확장 없이는 분석되지 않는다).
B 는 독립적이라 C1 다음에 한다. C2/C3 은 확장 배포가 따로 필요해서 뒤로 둔다.

### 작업 규칙
- 단계는 순서대로 진행하고, 앞 단계 테스트가 통과한 뒤 다음 단계를 시작한다.
- 확정된 결정을 바꿔야 하면 구현 전에 사용자에게 확인한다.
- 사용자 안내는 `docs/editor.md`(A, B), `docs/scripting.md`(C) 에 반영한다.
- GameTest 는 `-PgameTests=이름` 으로 바뀐 부분만 돌리고, 전체는 마지막에 한 번.

### 변경 기록
- **D 추가**(2026-11-18, 사용자 요청): VS Code 에서 팩 폴더를 바로 열기(manifest.json 감지)와 실행 중인 게임 자동 연결. 가능하다고 판단해 C2(D1)·C3(D2)에 넣었다.
  이에 따라 C3 의 브리지 정보 파일 위치를 게임 설정 폴더 → 사용자 홈의 찾기 폴더로 바꿨다.
- **D3 추가**(2026-11-18, 사용자 제안): 번역 키는 타입(.d.ts)에 넣지 않고 확장이 직접 다룬다. 연결된 게임 → 게임이 써 둔 스냅샷(`uiux-lang.json`, C1 에 포함) → 팩 언어 파일 순.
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
- **C1 / 만든 것**(2026-11-18): 생성기는 core(`core/types/TypesGenerator`, 마인크래프트 없이 돈다) + 게임 쪽 `mc26/script/TypesWriter`(로딩 뒤 한 번, `/uiux types`,
  `[editor] types = auto|on|off`). 게임 없는 기준 타입은 `./gradlew :core:baselineTypes` → `core/build/uiux-types`(D1 에서 확장에 넣는다).
  - 손으로 쓴 타입: DOM·전역 `core/src/main/resources/dev/magyul/betteruiux/core/types/uiux-{dom,globals}.d.ts`,
    내장 모듈 15개 `backend-mc26/src/main/resources/assets/better_uiux/types/modules/<이름>.d.ts`(모듈 본문만, 생성기가 `declare module` 로 감싼다).
  - 모듈 타입 찾기: `ScriptModule.typings()` 기본은 `/assets/<이름공간>/types/modules/<이름>.d.ts` 리소스. **`uiux:` 이름공간은 `better_uiux` 폴더**(처음에 이름공간을
    그대로 써서 게임 안에서는 15개 모두 any 로 떨어졌다 — 기준 타입은 폴더를 직접 읽어 문제가 안 보였다. GameTest 로 잡았다).
  - 타입이 없는 모듈은 함수 이름으로 any 타입. 예약어 이름(`delete`)은 `function _delete; export { _delete as delete }`.
  - `jsconfig.json`: `lib: ["es2024", "esnext.disposable"]`(런타임에 using/DisposableStack 이 있다), `strict: false`, `types: []`(상위 폴더의 @types/node 차단), `module: commonjs`(TS 6.0 에서도 경고 없음 확인).
  - 번역 스냅샷 `uiux-lang.json`(D3): 게임이 언어를 불러오는 방식대로 모든 이름공간의 `lang/<언어>.json` 리소스 스택을 en_us → 지금 언어 순으로 겹친다
    (`ClientLanguage` 의 표는 private 이라 공개 API `ResourceManager.getResourceStack` + `Language.loadFromJson` 으로 다시 만든다). `Uiux.LangKey` 는 string.
  - 결정: `onInit`/`onTick` 같은 훅은 전역으로 선언하지 않는다(사용자 `function onInit` 과 "중복 식별자"가 되고, 두 스크립트가 각자 정의하면 "중복 구현"). 문서용 인터페이스 `UiuxScriptHooks` 만.
    위젯별 하위 타입은 없다: 런타임이 `value`/`checked`/미디어 멤버를 모든 요소에 두므로 `Element` 에 둔다(C2 의 문서별 타입에서 좁힌다).
  - 확인: 저장소의 실제 스크립트 17개(.uijs → .js)를 게임이 만든 타입(실제 레지스트리 유니온 포함)과 기준 타입으로 TS 5.9·6.0 검사 → 오류 0(데모의 일부러 틀린 호출 하나는 `@ts-expect-error`).
    strict 로도 타입 파일 자체의 오류는 0. 일부러 틀린 호출 19개(없는 메서드·인자 수·읽기 전용·잘못된 키 이름 등)는 모두 잡힌다.
  - 알아 둔 런타임 특이점: 엔티티 클릭/호버 이벤트의 `e.type` 은 이벤트 이름이 아니라 엔티티 종류(`minecraft:cow`)다(문서와 다름 — 타입은 string 으로 두고 주석).
- **C1b / 만든 것**(2026-11-18): 저장소 `vscode/`(코드 없는 기여 전용 확장 + `ts-plugin/`, 빌드 단계 없는 JS). `.uijs` 는 새 언어가 아니라
  **기존 `javascript` 언어에 확장자를 더해** VS Code 의 TS 기능이 그대로 붙게 했다. `.uiml` 은 XML 로.
  - V0 시제품에서 바꾼 것: 다른 플러그인이 등록한 `extraFileExtensions` 를 지우지 않고 합친다(사용자 환경에 Svelte 확장이 있다),
    확장자 없는 `require('./x')` 도 `.uijs`(→ `index.uijs`)로 해석(게임의 `.js → .cjs → .uijs` 순서), `.uijs` 에서만 "ES 모듈로 바꾸기" 제안(80001)을 숨긴다.
  - 시험: `npm test` 가 설치된 VS Code 1.146 을 빈 사용자/확장 폴더로 띄워 9가지 확인(언어, 일부러 틀린 4줄의 오류, 다른 줄 오류 없음, 80001 없음,
    `mc.` 자동 완성, `util.add` 정의로 이동 → util.uijs). **대조 실험**: 플러그인 기여를 뺀 채로 돌리면 분석 6가지가 모두 실패한다(플러그인이 하는 일임을 확인).
  - 남은 것(C2): `script:buy` 로만 불리는 함수의 "선언했지만 읽지 않음" 표시, 문서별 id 타입, 배포(`.vsix`/마켓).
- **B / 만든 것**(2026-11-18): `CodeText`(글·커서·되돌리기 묶음·들여쓰기·찾기/바꾸기, CRLF 보존), `CodeHighlighter`/`CodeLang`(줄 단위 손 스캐너, 줄 사이 상태,
  저장소의 실제 UI 파일 전부로 시험), `CodeEditorOverlay`(화면 전체, 보이는 줄만 그림). `XmlViewOverlay` 를 키우지 않고 새로 만들었다(읽기 전용 보기는 그대로 둔다).
  - 계획에서 바꾼 것: 글자 편집은 `TextEditModel` 대신 새 `CodeText`(여러 줄 커서 이동·되돌리기 묶음·들여쓰기가 필요). 찾기 칸은 `FieldText` 재사용.
    문서를 저장하면 비주얼 에디터 세션에 한 번의 편집으로 넣고 기존 `save()`(밖의 변경 확인 포함)를 그대로 탄다. 깨진 XML 은 저장하지 않는다(비주얼 에디터가 그 글을 다룰 수 없다).
  - 열기: File 메뉴 "게임 안에서 편집", `[editor] externalEditor = "ingame"` 이면 Ctrl+E·»·바깥 편집기 메뉴도. 새 키 `F H PAGE_UP PAGE_DOWN`.
  - IME: 열려 있는 동안 `isEditingField()`/`caretScreen()` 이 코드 편집기 커서를 알린다. 조합 창 자리는 커서가 움직일 때만 다시 알린다(매 프레임 부르지 않게).
  - 시험: 단위 41개(CodeText 15, 하이라이터 17, 컨트롤러 흐름 9) + GameTest(File 메뉴로 열기 → 실제 키 입력(한글 포함) → Ctrl+S → 파일 확인, XML/JS 강조 스크린샷).
  - 미룬 것: `.uijs`/`.uicss` 저장 전 문법 검사(JS 는 GraalJS 가 core 에 없다), 자동 완성(C2 의 타입 정보를 쓸 수 있으면), 코드 편집 글의 자동 저장, 실제 한글 IME 조합 위치는 눈으로 확인 필요.
- **C2a / 만든 것**(2026-11-18): `vscode/extension.js`(팩 찾기 → 타입 고르기 → `configurePlugin`, 파일 감시, 상태 표시줄)와 플러그인의 팩 처리.
  기준 타입은 `npm run types` 가 `vscode/types/` 로 복사(생성물이라 커밋하지 않는다).
  - 알게 된 것(tsserver 로그로 확인): VS Code 는 플러그인이 올라오기 **전에** `configurePlugin` 을 보낼 수 있고, 그러면 `onConfigurationChanged` 가 아니라 create() 의 `info.config` 로 들어온다.
    **추론 프로젝트는 `getExternalFiles` 를 프로그램 루트로 쓰지 않는다**(구성 프로젝트만) → 추론 프로젝트는 호스트의 `getScriptFileNames` 에 타입을 붙인다.
    VS Code 의 jsconfig 없는 기본값은 `strictNullChecks`/`strictFunctionTypes` 를 따로 켜므로 `strict: false` 만으로는 꺼지지 않는다 → 따로 끈다.
  - 시험: 여러 루트 작업 영역(A 게임 jsconfig / B manifest 만 / C 게임 설치 안의 팩 + 게임 타입에만 있는 모듈)으로 30가지 확인 모두 통과.
- **C2b / 만든 것**(2026-11-18): `vscode/uiml.js`(정규식 분석, node 단위 시험 6개), `vscode/links.js`(정의로 이동·자동 완성·진단), 플러그인은 `script:` 로 불리는 이름과 훅의 6133 을 숨긴다.
  - 결정: 문서별 id **타입**(`getElementById('buy')` → 위젯 타입)은 하지 않았다. 런타임 `Element` 가 이미 모든 위젯 멤버를 가져서(C1) 얻는 것이 적고, 대신 없는 id 를 경고한다.
  - 알려진 한계: 게임은 한 화면의 `<script src>` 들을 같은 전역 범위에서 돌리지만 TS 는 `require` 가 있는 파일을 모듈로 본다 → 그런 파일에서 다른 스크립트의 전역 함수는 "찾을 수 없음".
  - 시험: 세 작업 영역 폴더마다 확인을 더해 54가지 모두 통과.
- **C2c / 만든 것**(2026-11-18): `vscode/uicss.js`(선언 스캐너·자동 완성 자리·색·변수, 단위 시험 4개), `vscode/styles.js`, 언어 `uicss`(문법은 `source.css` 를 include).
  - 결정: `.uicss` 를 `css` 언어에 붙이지 않았다 — VS Code CSS 검사기가 게임 전용 속성(anchor, gap 등)을 모른다고 표시한다. 저장소의 실제 .uicss 5개, 선언 382개가
    모두 `uiux-css.json` 속성 목록에 있어 "모르는 속성" 경고가 실제 파일에서 헛경고를 내지 않음을 확인했다.
  - 값 검사(속성별 값 형식)는 하지 않는다(게임의 값 해석이 넓다: 숫자만 쓰면 px 등). 인라인 `<style>` 안은 아직 대상이 아니다.
  - 시험: 78가지 모두 통과.
- **C2d / 만든 것**(2026-11-18): `vscode/packdata.js`(위치를 아는 작은 JSON 읽기, manifest 검사, 번역 키 찾기, 단위 시험 3개), `vscode/packfiles.js`.
  - 결정: manifest 검사는 JSON 스키마(`jsonValidation`)로 하지 않았다 — 파일 이름만으로 연결하면 다른 프로젝트의 `manifest.json`(브라우저 확장 등)까지 검사한다.
    팩으로 알아본 폴더의 format 1 manifest 에만 진단을 붙인다.
  - 번역 키 출처는 D3 대로 ② 게임 스냅샷(팩이 게임 설치 안) → ③ 팩 언어 파일. ①(연결된 게임)은 C3 에서. 없는 키 경고는 ② 가 있을 때만.
  - 시험: 101가지 모두 통과(C 폴더에 게임 번역 스냅샷을 두어 없는 키 경고/바닐라 키 통과를 확인, B 는 경고 없음).
- **C2e / 만든 것**(2026-11-18): `npm run package`(`@vscode/vsce` 4.1.0 고정 — 4.1.1 은 나온 지 6일이라 피했다) + .vsix 내용 확인, `npm run test:vsix`(만든 .vsix 를 VS Code CLI 로 빈 확장 폴더에
  설치해 같은 101가지 시험 — 통과). 게시는 하지 않았다(게시자 계정·토큰이 필요한 바깥 일).
  - 알게 된 것: npm 의 `file:` 의존성(ts-plugin)은 vsce 가 `node_modules/uiux-ts-plugin` 으로 제대로 넣는다. vsce 는 LICENSE 를 `LICENSE.txt` 로 넣는다.
    시험에서 `code.cmd` 를 셸로 부르면 공백 든 경로가 깨져(A 의 cmd.exe 문제와 같은 뿌리) Code.exe + cli.js 를 직접 부른다.
  - `npm audit`: 런타임 의존성은 0건, 개발 도구(vsce 의 minimatch/picomatch)에만 알림 — .vsix 에 들어가지 않는다.
  - 결정: 문서별 id **타입**은 C2b 에서 경고로 대신했다(위 C2b 기록).
- **C3a / 만든 것**(2026-11-18): core `bridge/BridgeServer`·`BridgeDiscovery`(단위 시험 5개: 토큰, HTTP 거절, 요청/답, 알림은 인증된 연결만, 줄 길이 제한, 찾기 파일·남은 파일 정리),
  게임 쪽 `mc26/bridge/GameBridge`(`[editor] bridge = auto|on|off`, `/uiux bridge`), 스크립트 console → 브리지, `vscode/bridgeClient.js` + `vscode/test/bridgeProbe.js`.
  - 상태·진단은 1초마다 보고 바뀐 것만 알린다(새 이벤트 버스를 만들지 않았다). 진단의 파일은 열린 화면의 소스로 절대 경로를 만든다.
  - **끝에서 끝 시험**(GameTest `editorBridge`): 실제 게임 브리지에 Node 탐침이 붙어 hello → state(월드, 열린 화면) → lang(10,213개, 바닐라 키) → open → reload → 모르는 요청 오류.
    클라이언트 GameTest 는 시험 스레드와 게임이 함께 걷기 때문에 탐침이 도는 동안 틱을 넘겨야 게임 스레드의 답이 나간다.
    이 시험이 실제 버그를 잡았다: `open` 의 화면 id 를 `id` 로 받았는데 `id` 는 요청 번호라 덮어써졌다 → 화면 id 는 `screen`.
  - GameTest 는 `BETTERUIUX_BRIDGE_DIR` 로 찾기 파일을 빌드 폴더에 쓴다(사용자 홈을 건드리지 않게). 게임이 끝나면 파일이 지워지는 것도 확인.
- **C3b / 만든 것**(2026-11-18): `vscode/live.js`(2초마다 찾기 → 팩이 맞는 게임에 자동 연결, 상태 표시줄, 문제 패널 `Minecraft`, 출력 창, 번역 출처 ①,
  게임에서 열기·다시 읽기, 사람이 고른/끊은 게임 기억), `bridgeClient.screenIdFor`(게임의 `idOf` 와 같은 화면 id), packfiles 는 연결된 게임의 표를 스냅샷보다 먼저 쓴다.
  - 시험: 확장 시험 마지막에 시험 자체가 가짜 게임(같은 프로토콜의 TCP 서버)을 띄우고 찾기 파일을 쓴다 → 자동 연결, 상태, 게임 오류(줄), console, 실시간 번역 표로
    스냅샷 없는 팩 B 에서도 없는 키 경고, 열기/다시 읽기 요청, 게임이 끝나면 끊기고 오류 지우기 — 110가지 모두 통과(개발 폴더와 설치한 .vsix 둘 다).
    실제 게임 쪽은 C3a 의 GameTest 탐침이 같은 클라이언트 코드로 확인한다.
- **C3c / 만든 것**(2026-11-18): `UiPacks.setLinked`(게임 밖 폴더 → `packs:<폴더>`, uiuxpacks 보다 먼저), 브리지 요청 `link`(게임 화면의 확인 창 — 사람이 허락해야, 2분 안 답 없으면 거절, config `[editor] linkedPacks` 에 기억, 브리지가 켜질 때만 적용)·`unlink`·`dom`·`highlight`·`eval`(`[editor] bridgeEval`, 기본 꺼짐),
  `ScriptHost.evalForBridge`(같은 샌드박스·스크립트 스레드, 식이면 결과를 `console.log('⇐ …')`, 아니면 프로그램으로, 실행 중 오류는 다시 돌리지 않는다),
  오류 화면의 위치 줄 누르기 → `reveal`(연결된 VS Code) 또는 바깥 편집기(**A 에서 미룬 것 완료**). VS Code: 연결 제안·link/unlink 명령, 요소 트리 뷰(고르면 강조 + .uiml 줄), eval 명령, reveal 처리.
  - 끝에서 끝(GameTest): 실제 게임 브리지에 탐침이 붙어 dom(gt_code 3개 요소, 파일) → highlight → eval `1+2` → 실제 스크립트 런타임의 console `⇐ 3` → open → reload → link → 게임의
    확인 창(스크린샷)을 시험이 "예" → `packs:gt-linked-pack` 등록·config 기억 → 그 팩의 화면이 열린다.
  - 이 시험이 잡은 버그: 처리기 답의 `id`(link 의 팩 id)가 답의 요청 번호를 덮어 클라이언트가 답을 영영 못 찾았다(C3a 의 `screen` 과 같은 뿌리).
    → 서버가 처리기 답을 합친 **뒤에** `id`/`ok` 를 쓰고(단위 시험 추가), link 답은 `pack`.
  - VS Code 시험 116가지(가짜 게임으로 reveal·요소 트리·강조·link·eval 포함) 모두 통과.
- **A / 미룬 것**: 오류 오버레이의 파일:줄 누르면 열기는 C3(실시간 브리지)과 같이 한다(오버레이 쪽 클릭 처리 정리가 필요). → C3c 에서 완료.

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

C2 는 커서 다섯 덩어리로 나눠 하나씩 커밋한다(2026-11-18):

| 단계 | 내용 |
|---|---|
| C2a | 확장 본체(extension.js) + 팩 폴더 감지(D1) + 타입 넣기: 게임이 만든 타입(게임 설치 안의 팩) → 확장에 든 기준 타입 순. `jsconfig.json` 없이도 TS 플러그인이 타입 파일과 컴파일 설정(checkJs·lib)을 넣는다  **완료** |
| C2b | UIML ↔ 스크립트: `script:fn` 정의로 이동·없는 함수 경고·자동 완성, `script:` 로 쓰이는 함수의 "읽지 않음" 표시 없애기, `getElementById('id')` 의 없는 id 경고  **완료** |
| C2c | `.uicss`: 속성·값 자동 완성과 검사(`uiux-css.json`), 색 미리보기, `var(--x)` 정의로 이동  **완료** |
| C2d | `manifest.json` 스키마·파일 검사(D1), 번역 키(D3)  **완료** |
| C2e | `.vsix` 만들기와 배포 준비  **완료** |

저장소에 `vscode/` 폴더(TypeScript, Gradle 과 따로 `npm` 빌드). 배포는 VS Code Marketplace + Open VSX.

- `.uiml`/`.uicss`/`.uijs` 언어 등록(`.uijs` 는 V0 결과에 따라 JS 로 분석되게).
- UIML: Red Hat XML 확장이 있으면 `docs/schema/uiml.xsd` 를 연결하고, 없으면 자체 자동 완성(태그·속성은 C1 이 생성하는 스키마 JSON 사용).
- **문서별 타입**: 스크립트를 쓰는 `.uiml` 을 읽어 `getElementById('buy')` 같은 호출의 id 를 리터럴로 좁혀 위젯 타입을 준다(없는 id 는 경고).
  방법은 TS 플러그인(`typescriptServerPlugins`)으로 가상 `.d.ts` 를 넣는 것이 1안, 확장이 `types/doc-<id>.d.ts` 를 쓰는 것이 2안.
- `onClick="script:buy"` ↔ 함수: 정의로 이동, 없는 함수 경고, 이름 바꾸기 연동, 자동 완성.
- `.uicss`: 속성·값 자동 완성과 검사(C1 이 CSS 속성 목록 JSON 도 생성), 색 미리보기, `var(--x)` 정의로 이동.
- 형식 버전이 안 맞으면 "게임 쪽 Better UI/UX 를 업데이트하세요/확장을 업데이트하세요" 안내.

## C3. 실시간 브리지 (개발 모드)

C3 도 나눠 커밋한다(2026-11-18):

| 단계 | 내용 |
|---|---|
| C3a | 게임 쪽: core `BridgeServer`(127.0.0.1, 임의 포트·토큰, 첫 줄 hello+토큰, 줄 크기·연결 수 제한) + 찾기 파일(D2) + 상태·진단·콘솔·번역 표·열기/다시 불러오기  **완료** |
| C3b | VS Code 쪽: `bridgeClient.js`(순수 Node, 확장과 시험 탐침이 같이 쓴다) → 자동 연결, 문제 패널·출력 창, 상태 표시줄, 번역 출처 ①, "게임에서 열기"  **완료** |
| C3c | 게임 밖 폴더 연결(D2 link, 게임 화면에서 허락), DOM 트리·요소 강조, eval(기본 꺼짐)  **완료** |

**전송 방식 변경**(2026-11-18): WebSocket 대신 **TCP 위 JSON 한 줄씩**. JDK 에 WebSocket 서버가 없고 양쪽 모두 로컬 프로그램(게임, VS Code 확장의 Node)이다.
브라우저의 웹 페이지는 localhost 의 HTTP/WebSocket 에는 닿을 수 있지만 생 TCP 를 말하지 못하고, HTTP 요청 줄은 hello JSON 이 아니라 바로 끊긴다(DNS rebinding·CSRF 걱정이 줄어든다).
끝에서 끝 확인: GameTest 가 실제 게임의 브리지에 `vscode/` 의 같은 Node 클라이언트(탐침)를 붙인다(node 가 없으면 건너뛴다).

- 게임: 개발 모드(오류 오버레이와 같은 조건)에서만 `127.0.0.1:<포트>` WebSocket 을 연다. 포트와 임의 토큰은 **찾기 파일**(아래 D2 — 사용자 홈의 정해진 폴더)에 쓴다.
  외부 주소는 받지 않고, 토큰이 틀리면 끊는다.
- 게임 → 확장: 런타임 오류(파일·줄·스택) → VS Code 문제 패널, `console.*` → 출력 창, 열린 문서 목록, 레지스트리 스냅샷 갱신(C1 파일 다시 쓰기 신호).
- 확장 → 게임: 문서 열기/다시 불러오기, 열린 문서의 DOM 트리 보기(트리 뷰), 요소 강조(게임 화면에 외곽선), 콘솔 eval(그 문서의 스크립트 샌드박스 안에서만,
  설정 `[editor] bridgeEval` 기본 꺼짐).
- 프로토콜은 JSON 메시지 `{t:"...", ...}`, 형식 버전을 첫 메시지에서 교환.

테스트: 브리지 서버 단위 테스트(토큰, 외부 주소 거부, 메시지 왕복), 확장은 `@vscode/test-electron` 로 연결 테스트(가짜 서버).

## D. VS Code 에서 팩 폴더를 바로 열기 + 실행 중인 게임에 자동 연결 (2026-11-18 추가)

요청: 게임의 "외부 편집기로 열기" 를 거치지 않고 VS Code 에서 팩 폴더를 바로 열어도 `manifest.json` 을 읽어 팩으로 다루고,
마인크래프트가 켜져 있고 반영할 수 있는 때면 알아서 연결되게.

**판단: 둘 다 가능하다.** 확장(C1b/C2)과 브리지(C3)를 조금 넓히면 된다. 막히는 기술적 제약은 없고, 정할 것은 보안(아무 폴더나 게임에 붙지 않게)과 타입을 어디서 가져오느냐다.

### D1. 팩 폴더 감지 (C2 에 포함)
- 확장 활성화: `workspaceContains:**/*.uiml`, `workspaceContains:**/manifest.json`. 활성화 뒤 실제로 확인한다:
  `manifest.json` 이 JSON 객체이고 `format: 1` 이면 **팩 루트**(이름·entry·styles·hud·dependencies·replaces 를 읽는다). `manifest.json` 없이 `.uiml` 만 있으면 기존 폴더(`config/better-uiux/ui`) 방식.
  한 작업 영역에 팩이 여럿이어도 된다(폴더마다 따로).
- 타입: 팩 폴더에는 게임이 쓴 `types/` 가 없을 수 있다(게임 설치 밖의 저장소 등). 그래서
  1. 확장에 **기준 타입**을 넣어 배포한다(C1 생성기를 빌드 때 돌려 확장 안에 복사: 내장 DOM·전역·내장 모듈).
  2. 게임에 연결되면 게임이 만든 타입(모드 모듈·레지스트리 스냅샷 포함)을 받아 확장 저장소(globalStorage)에 게임별로 두고 그것을 쓴다.
  3. TS 플러그인이 이 `.d.ts` 들을 프로젝트에 직접 넣는다(`getExternalFiles`). **사용자 폴더에 `jsconfig.json`/타입 파일을 쓰지 않아도** 된다(쓰고 싶으면 명령으로 만든다).
- `manifest.json` 검사·자동 완성: JSON 스키마(형식 1)를 확장에 넣고, 팩으로 감지된 폴더의 `manifest.json` 에만 연결한다(다른 프로젝트의 manifest.json 은 건드리지 않는다).
  `entry`·`styles`·`hud`·`replaces` 값의 파일이 없으면 경고, 정의로 이동.
- `dependencies`(`packs:common`)의 다른 팩: 같은 작업 영역에 있으면 그 폴더, 없으면 연결된 게임이 알려 준 경로로 찾는다(못 찾으면 그 팩 참조만 경고 없이 any).

### D2. 실행 중인 게임 찾기와 자동 연결 (C3 에 포함)
- **찾기 파일**: 게임은 브리지를 열 때 `~/.better-uiux/bridges/<pid>.json` 에 쓰고(사용자만 읽을 수 있게: POSIX 600, Windows 는 사용자 홈 ACL), 끝날 때 지운다.
  내용: 형식 버전, pid, 포트, 토큰, MC·모드 버전, 로더, 게임 폴더, **불러온 팩 목록**(id, 종류, 실제 폴더 경로), 상태.
  게임 폴더 안의 설정이 아니라 사용자 홈의 정해진 곳이라서, 게임 설치 밖에서 연 VS Code 도 찾을 수 있다.
- 확장은 이 폴더를 감시한다(새 파일 = 새 게임, pid 가 살아 있는지 확인, 남은 파일은 무시하고 지운다). **자동 연결 조건**: 열린 팩 폴더의 실제 경로가 그 게임의 팩 경로와 같거나 그 아래.
  게임이 여럿이면 맞는 게임에, 맞는 게임이 없으면 연결하지 않고 상태 표시줄에 "게임 n개 실행 중 — 연결하려면 누르기"만 보인다.
- **반영할 수 있는 때**: 게임이 상태를 보낸다(`loading` / `title` / `world` / `paused` / `editor` 와 핫리로드 켜짐 여부, 열린 화면 id).
  - 게임 폴더 안의 팩(`uiuxpacks/<폴더>`, `config/better-uiux/ui`)은 원래 게임의 파일 감시가 반영한다. 브리지는 오류·콘솔·상태 표시만 더한다.
  - 게임 로딩/월드 들어가는 중에는 확장이 보내는 요청(다시 불러오기·화면 열기)을 게임이 미뤘다가 끝나면 처리하고 `deferred`/`applied` 로 답한다.
  - 상태 표시줄: `Minecraft ● 연결됨 (월드, 핫리로드)` / `○ 대기 중` / `연결 끊김`. 저장했는데 그 파일을 쓰는 화면이 안 열려 있으면 "게임에서 열기" 버튼.
- **게임 밖 폴더 연결(link)**: VS Code 에서 연 팩이 게임 폴더 밖(예: git 저장소)이면 확장이 "이 폴더를 게임에 연결" 을 제안한다.
  게임은 **게임 화면에서 한 번 확인**(경로 표시, 허락/거부)한 뒤에만 그 폴더를 `packs:<폴더 이름>` 개발 팩으로 이번 실행 동안 등록하고 감시한다.
  허락한 경로는 config `[editor] linkedPacks` 에 남겨 다음 실행에도 자동 연결(지우면 해제). 개발 모드가 아니면 연결을 거절한다.
  같은 id 의 팩이 이미 있으면 연결한 폴더가 이번 실행 동안 우선한다(게임 화면에 표시).
- 보안 정리: localhost 만, 토큰(찾기 파일은 사용자만 읽음), 개발 모드에서만, 게임 밖 폴더는 게임 화면에서 사람이 허락해야 함, eval 은 기본 꺼짐(C3).

### D3. 번역 키 (2026-11-18 추가, C1·C2·C3 에 나눠 넣음)
`Uiux.LangKey` 는 `.d.ts` 에서 `string` 으로 둔다(키 수천 개를 타입에 넣으면 무겁고, 값(번역문)을 보여 줄 수 없다). 번역 키 기능은 확장이 직접 한다.
- **출처 우선순위**: ① 연결된 게임이 보내는 지금 언어의 키→값 전체(바닐라·모드·리소스팩. 게임이 언어를 불러오는 방식대로 리소스의
  `assets/*/lang/<언어>.json` 을 읽어 만든다 — 공개 API 는 구현 때 확인) → ② 게임이 C1 때 같이 써 둔 스냅샷 `types/uiux-lang.json`(게임이 꺼져 있어도 같은 설치 안의 팩) →
  ③ 팩 폴더의 `lang/<언어>.json` 만.
- **경고 기준이 출처마다 다르다**: ①② 가 있으면 없는 키를 경고한다. ③ 만 있으면 바닐라 키를 몰라 경고하지 않고(오탐), 팩 언어 파일끼리의 누락(ko_kr 에는 있고 en_us 에는 없는 키)만 알린다.
- **쓰는 곳**: `.uijs` 의 `text.translate('…')`·`text.has('…')` 인자, `.uiml` 의 `{t:키}`, `manifest.json` 의 `name`/`description`.
  자동 완성(값 함께 표시), 마우스를 올리면 지금 언어 값 + `en_us` 값, 정의로 이동(팩 언어 파일의 그 줄).
- 확장은 연결된 게임별로 표를 캐시하고, 게임이 언어나 리소스팩을 바꾸면(리소스 다시 불러오기) 새 표를 받는다.

테스트: 찾기 파일 쓰기/지우기/남은 파일 정리 단위 테스트, 경로 일치 판단(대소문자·심볼릭 링크·Windows 드라이브 문자) 단위 테스트,
link 허락 대화상자 GameTest, 확장 쪽은 가짜 찾기 파일 + 가짜 서버로 자동 연결 시험.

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

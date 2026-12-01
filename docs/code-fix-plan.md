# 코드 문제 수정 계획

[code-issues.md](code-issues.md) 의 모든 항목과 [screen-replace-plan.md](screen-replace-plan.md)(컨테이너·메뉴 화면 대체 수정)를 한 줄의 작업 순서로 합친 계획이다.
- 화면 대체 항목의 설계·테스트는 그 계획에 있고, 여기서는 **언제 넣는지**만 정한다. "계획 X.Y" 는 screen-replace-plan 의 절, "계획 12-N" 은 그 12절의 N단계다.
- code-issues 의 번호 없는 줄(4절, 5절, 6절 …)은 아래 "적는 법" 의 이름표로 부른다.

**만든 방법(2026-11-20)**
1. 두 문서를 읽고, code-issues 를 영역 일곱 갈래로 나눠 에이전트가 항목마다 지금 코드를 열어 확인했다. 확인한 것은 결함이 남아 있는지, 고칠 파일, 크기, 테스트, 선후 관계다. 154건을 확인했다.
2. 2026-11-19 점검 뒤로 코드 커밋이 없어 이미 고쳐진 항목은 없다. 줄 번호도 거의 맞다. 일부 설명과 고칠 방향은 틀렸다(2절).
3. 두 목록이 같이 고치는 파일과 꼭 지킬 순서를 따로 점검했다(3절).

**적는 법**
- 크기: S 는 30줄 안팎, M 은 150줄 안팎, L 은 그보다 크다.
- 테스트: "JUnit `X`" 는 core(또는 script-graal)의 단위 테스트, "GT `X`" 는 `-PgameTests=X` 로 돌리는 Fabric 클라이언트 GameTest, "손" 은 손으로 확인하는 것이다.
- 번호 없는 줄의 이름표. 4절: `4-jvm-keys`, `4-quoted-hash`, `4-bool`, `4-trim`, `4-default-sections`, `4-apply-timing`. 5절: `5-script-consent-msg`, `5-serverui-feedback`, `5-ffmpeg-log`, `5-vscode-l10n`, `5-unlink`, `5-link-timeout`, `5-f8-not-editable`, `5-f8-container`. 5.5절: `5.5-open-params`, `5.5-player-lookup`, `5.5-client-action-origin`, `5.5-close-hook`, `5.5-widget-overwrite`, `5.5-builtin-overwrite`, `5.5-script-module-reserve`, `5.5-i18n-fallback`. 6절: `6-https-size`, `6-quickmove`, `6-editor-scripts`, `6-tooltip-newline`, `6-xsd-class-prefix`. 7절: `7-media-players-javadoc`, `7-remote-media-javadoc`, `7-wrapper-comments`, `7-container-comments`. 2.3·2.6·3.1·3.2 의 줄도 `2.3-retry`, `2.6-reload`, `3.1-readonly`, `3.2-opacity-percent` 처럼 부른다. F0 에서 이 이름표를 code-issues 에 붙인다.

## 1. 원칙

1. **묶음 하나가 커밋 하나다.** 같은 함수를 고치는 항목은 한 커밋에 넣는다(3절). 커밋마다 테스트를 같이 넣는다.
2. **위키를 같은 커밋에서 고친다.** code-issues 의 "위키" 줄과 계획 10절이 가리키는 페이지를 영어판(`wiki/*.md`)과 한국어판(`wiki/ko/*-ko.md`) 모두 고친다. 위키는 지금 동작 그대로("효과 없음" 등) 적혀 있다.
3. **고친 항목은 code-issues 에 표시한다.** 항목 제목 뒤에 `— 고침(<커밋>)` 을 붙이고, 이 문서 9절 진행 기록에 적는다.
4. **TagSpecs 를 바꾸는 커밋은 그 안에서 XSD 를 다시 만든다.** `UimlSchemaTest` 가 생성 결과와 `docs/schema/uiml.xsd` 가 같은지 검사한다. 그래서 TagSpecs 변경은 F8 한 커밋에 모은다(`./gradlew :core:generateUimlSchema`).
5. **GameTest 는 좁혀 돌린다.** 묶음마다 `-PgameTests=<이름>` 만 돌린다. 전체 GameTest(약 8분)와 NeoForge 실행 확인은 R1 관문(7절)에서 한 번 한다.
6. **바닐라에 맡긴다.** 화면 대체 쪽은 계획의 원칙대로 바닐라 동작을 다시 구현하지 않는다.
7. **API·설정 문법·문서 뜻을 바꾸는 것은 첫 릴리스 전에 넣는다.** 나중에 바꾸면 호환이 깨진다(`4-*`, `5.5-*-overwrite`, 8.2-3 처리기 시그니처, 8.4-2, 8.3-5).

## 2. 점검에서 바로잡은 것

F0 에서 code-issues 에 반영한다.

**고칠 방향이 틀렸거나 계획과 부딪힌다**
- 2.1: "핀 걸린 https 허용" 은 계획 7-6(스크립트가 쓰는 주소는 원격 http(s) 를 계속 막는다)과 부딪힌다. 핀 해시 검사는 요청이 나간 뒤라 스크립트가 만든 https 주소가 자료를 밖으로 보내는 통로가 된다. 팩 상대 경로·`file:`·텍스처 id 만 받는다. 상대 경로는 8.7-1 이 먼저 들어가야 풀린다.
- 8.2-2: "`ClientSync.onJoin` 에서 지운다" 는 틀리다. 동의 요청은 configuration 단계(onJoin 전)에 오므로 onJoin 에서 지우면 방금 받은 허용이 사라진다. configuration 시작과 끊김에서 지운다.
- 1.2: 프로토콜을 바꾸지 않아도 된다. 서버가 `off` 면 동의 작업을 만들지 않는다(`ServerConsent.java:83-85`). 클라이언트가 "이번 접속에서 동의 요청을 받았는가" 를 기억하고, 받지 않았으면 `allowScripts = true` 여도 서버 화면 스크립트를 끈다(싱글플레이 제외). 8.2-2 와 같은 접속별 상태다.
- 8.3-3: `style` 까지 건너뛰면 include 의 `<style>` 에서 `${색}` 매개변수를 쓰는 경우가 깨진다. `script` 만 건너뛴다.
- 8.3-11: 컴포넌트만의 문제가 아니다. `<use template>` 의 자기 재귀와, 서로 다른 include 파일 8단계에 걸친 팬아웃도 N^8 로 커진다. 자기 태그 거절이 아니라 `UiExpander` 전체 노드 예산으로 막는다.
- 8.7-1: `rewriteAttr` 에 `poster` 를 더하는 것으로는 부족하다. `UiPainter.java:571` 이 계산된 스타일이 아니라 `node.attr("poster")` 를 바로 읽는다. 그리는 쪽과 `MediaPlayers.scan` 이 함께 쓰는 문서 자산 주소 변환 함수를 `UiDocument` 에 둔다.
- 8.7-2: "끝나면 `stopSound()`" 로 고치면 엔진이 미리 채운 마지막 버퍼(최대 4초)가 잘린다. 엔진이 그 소리를 더 이상 활성으로 보지 않을 때 칸을 푼다.
- 계획 6.2 의 다시 불러오기 순서(`bind` → `fireOpened` → `layout`)는 8.5-9 의 결함을 되풀이한다. 레이아웃이 성공한 뒤 bind 한다. 지금 `UiScreen.reload()`(306-315)도 같이 고친다.

**설명이 틀렸거나 부족하다**
- 8.1-10: `setResourcePacks` 의 "Promise 가 끝나지 않는다" 는 대체로 틀렸다. `onRender` 의 예외는 `ExecutionException` 으로 다시 던져져 스크립트가 동기 예외를 받는다. 끝나지 않는 것은 렌더 대기 시간 초과 때뿐이다. 앞부분(시간 초과 뒤에도 작업 실행)은 맞다.
- 8.3-6: `UiValidator.java:295` 는 없는 줄이다(파일이 181줄). 소문자 비교는 62·74행이다.
- 8.3-10: 예시 `let k = "<b>"` 는 걸리지 않는다. 정규식이 공백 뒤 `test|each|key=` 를 찾으므로 `const key = "<b>"` 처럼 변수 이름이 그럴 때만 깨진다.
- 8.3-12: `<if>` 에도 같은 문제가 있다(`UiDirectives.java:240`, 예산 실패 전에 `active` 저장). `<for>` 가 중간에 멈추면 그 뒤의 기존 블록도 버려진다.
- 8.5-5: 원인은 `UiScreen.repositionElements`(215-219)가 `init()` 을 부르지 않게 재정의된 것이다. `UiContainerScreen` 은 `super.repositionElements` 를 불러 `init()` 이 다시 돈다. 그래서 계획 6.2 의 "감시자를 `init()` 에서 시작" 은 컨테이너 쪽에서만 맞고, `UiScreen` 은 `added()` 에서 다시 시작해야 한다.
- 8.5-12: 기다리는 곳은 넷이 아니라 여섯이다(`GameBridge` 안에서만 51·168). 기본 팩이 타이틀을 대체하면 브리지가 월드에 들어갈 때까지 열리지 않으므로 높음으로 올린다. `UiHostScreen.replacedScreenId()` 가 이미 있어 S 다.
- 8.6-3: `BridgeServer.java:215-221` 은 `Client.send` 다. `broadcast` 는 81-85.
- 8.6-8: 확장은 줄 하나가 아니라 쌓인 버퍼 전체 길이를 `MAX_LINE` 과 비교한다. 이것도 고친다.
- 8.6-10: `vscode/scripts/types.js` 는 34줄이고 해당 줄은 20-21 이다. cwd 가 저장소 루트이므로 상대 이름으로 부르면 고쳐진다.
- 8.6-11: 덜 심각하다. 임시 파일을 쓰기 전에 폴더를 700 으로 바꾸므로, 남이 읽을 수 있는 것은 폴더 권한 설정이 실패했을 때뿐이다.
- 3.2 `border-style: hidden`(폭 0)은 CSS 와 같은 올바른 동작이다. 항목에서 빼고 위키 문구만 고친다.
- 3.2 `overflow-wrap`/`word-wrap`: 엔진이 긴 낱말을 늘 글자 단위로 잘라 이미 `break-word` 처럼 동작한다. "효과 없음" 보다 "늘 break-word" 가 맞다.
- 3.2 `opacity` `%`: 원인은 검사기가 아니라 `UiPainter.number`(663-669)다. 같은 함수가 8.4-5 의 원인이다.
- `4-apply-timing`: "대부분 바로 적용" 안내는 설정 화면이 아니라 위키 `Configuration.md:24, 44` 에 있다. `editor.bridge` 는 설정 화면 FIELDS 에 없다.
- 8.1-15 의 심각도가 code-issues(8.0 5행)와 계획 11절(중간)에서 다르다. 서버 화면 하나로 렌더 스레드를 멈추므로 8.0 5행에 두고 "중간(서버가 일으킴)" 으로 맞춘다.
- 경로: `7-container-comments` 의 `ContainerWidgets.java` 는 `mc26/…/widget/`, `player.uijs` 는 `api_demo/assets/js/player.uijs`. `better_uiux.server.cmd.*` 키는 backend 가 아니라 core lang 에 있다. 한국어 위키는 `wiki/ko/Scripting-ko.md` 처럼 `-ko` 가 붙는다.

**새로 찾았다(code-issues 에 더한다)**
- 8.1-7 에 더함: `UiParser` 에도 깊이 상한이 없다. 서버가 보낸 깊은 문서가 스크립트 없이 같은 재귀 SOE 를 낼 수 있다. 상한을 파서에도 둔다.
- 8.1-4 에 더함: `chat.send` 는 문서의 명령 허용 목록(`UiScreen.Options.scriptCommands`)이 아니라 전역 `scripting.commands` 를 다시 읽는다.
- 8.1-5 에 더함: 서버 화면에서는 `screen.open` 의 상대 참조도 서버 팩으로 풀려 `UiOpener` 가 `server_only` 로 거절한다. 서버 화면의 자식 화면 열기는 지금 사실상 동작하지 않는다.
- 8.2-6 에 더함: 2GB 넘는 파일은 `readAllBytes` 가 `OutOfMemoryError` 를 던지고 `catch(IOException|RuntimeException)` 이 잡지 않아 서버 시작(`loadBundle`)이 실패할 수 있다. `readZip` 은 `checkPath` 에 걸린 파일을 경고 없이 버린다(`ServerBundleBuilder.java:100`).
- 8.6-2 에 더함: `saveDocFromCode`(1962-1965)에도 같은 패턴(실패 뒤 `session.undo` 만 하고 `clearRedo` 없음)이 있다.
- 8.4-8 에 더함: `FilterGfx.java:67` 도 색 행렬을 색 띠에 구워 `filter` 애니메이션 때 같은 문제가 생긴다.
- 8.4-13 에 더함: `Size.Calc` 의 `em`/`rem` 은 8px 고정(`Size.java:120`)이라 `font-size` 와 맞지 않는다.
- `4-jvm-keys` 에 더함: 소문자 조회가 `ConfigScreen.java:124, 126, 142, 170` 에도 복제돼 있고, `toLowerCase()` 를 Locale 없이 부른다.
- `4-quoted-hash` 에 더함: 닫는 따옴표가 잘려 여는 따옴표가 값에 남는다. 설정 화면에서 `#` 이 든 글을 저장하면 다시 읽을 때마다 값이 바뀐다.
- `4-trim` 에 더함: `server.policy`(`ServerSync.java:63`)도 다듬지 않는다.
- `1.3` 에 더함: 기본 `[editor] bridge = auto` 는 `hotReload.enabled`(기본 true)만 켜져 있어도 켜진다. "브리지는 개발 중에만 켜진다" 는 전제가 문서보다 넓다.
- `5-unlink` 에 더함: 게임이 보내는 팩 목록(`GameBridge.packs()`)에 연결 표시가 없어 확장이 연결된 팩을 알 수 없다. 게임 쪽도 고쳐야 한다.
- `5-link-timeout` 에 더함: 시간이 지나면 우리 것이 아닌 `ConfirmScreen` 도 닫는다.
- `5-ffmpeg-log` 에 더함: 한국어로 고정된 로그가 mc26·core 에 약 50줄 있다.
- `6-editor-scripts`: 편집 캔버스는 사본이라 스크립트가 없다(위키 문장이 캔버스에는 맞다). 원래 화면의 스크립트는 에디터가 열린 동안에도 돈다.
- 2.2: 고친 뒤에도 정리가 플레이어를 모두 버리므로 다시 그리면 처음부터 재생된다. 위키 "이어서 재생" 문장도 고친다.

## 3. 두 목록이 함께 고치는 곳

| 파일·함수 | 걸리는 항목 | 정한 순서 |
|---|---|---|
| `ScriptDom.checkAttr`/`check()`/`safeInlineStyle`/`setStyle` | 1.1, 8.1-3(= 계획 7-6), 8.1-6, 2.1 | 1.1·8.1-3·8.1-6 을 한 커밋으로 계획 7-1·7-4 뒤에(F3d). 2.1 은 8.7-1 뒤(F5g). 8.1-7(`insertBefore`)은 따로 |
| `ScreenReplacer.intercept`/`build` | 계획 2.0·2.1·2.2·3.6·7-4, 8.5-8, `4-trim`(175행) | 2.0+2.1(F2a) → 2.2 와 8.5-8(F4a) → 7-4(F3c). `4-trim` 은 7-4 전(F3a) |
| `UiScreen` `added`/`bind`/`reload` | 8.5-5, 8.5-9, 계획 3.6·6.2, `5.5-close-hook` | 8.5-5+8.5-9(F2b) 가 먼저, 6.2 가 그 모양을 따른다. 3.6 붙이는 시점은 계획 12-10 |
| `UiScreen.onClose` 626-631 | 계획 3.1·3.4, 8.5-13 | 8.5-13 은 3.1 의 `ScreenClose` 커밋이다(F4c) |
| `UiScreen.Options` | 1.2(`ClientSync:316`), 계획 7-4, 계획 8 의 `inventoryClicks` | 모양은 7-4 때 한 번 정한다 |
| `InventoryModule` | 계획 3.1, 8.5-13, 8.1-14, `6-quickmove`, `7-container-comments`(62행) | 3.1 → 6.1 → 8.1-14 + 읽기 함수 READ 나누기 + `6-quickmove` 한 커밋(F4e). `FUNCTIONS`·래퍼·`.d.ts` 를 한 번만 바꾼다 |
| `UiApi.current()` | 계획 6.1(= 8.6-16), 8.1-14 | **계획 6.1 을 12-7 에서 2.2 바로 뒤로 당긴다**(F4b). 보안 항목 8.1-14 를 늦추지 않으려는 것이다 |
| `GameBridge.state()`·`tick()` | 계획 6.1, 8.5-12, 8.6-12 | 한 커밋(F4b) |
| `ScreenModule.open`·`UiOpener.openChild` | 8.1-5, 계획 3.2·3.4·3.5 | 8.1-5(F3f) 가 먼저 |
| `VanillaBinding` | 계획 7-1·7-2·7-3·7-8(= 8.1-1), 4.2(= 8.5-6) | 7절이 먼저. 7-7 GameTest 가 뒤 단계의 안전망이다 |
| `UiDocument` keydown 1909-1994 | 계획 4.2, 8.3-7(1969-1970) | 8.3-7 을 4.2 와 같은 커밋에(F7b) |
| `UiPainter.paint`/`number()` | 8.4-5, 8.4-7, `3.2-opacity-percent`, 계획 5.4 | 세 항목 한 커밋을 계획 5.4 전에(F7a) |
| `ClientSync`·`ScriptConsentClient` | 1.2, 8.2-2, 8.2-4, `5.5-open-params`, 계획 6.1 | 1.2+8.2-2+8.2-7 한 커밋(F3h). 8.2-4 → `5.5-open-params` |
| `UiConfig.DEFAULT_TEXT` | 계획 7-4(61행), `4-default-sections` | 같은 커밋(F3c). `4-quoted-hash` 뒤 |
| `UiConfig.bool`/값 다듬기 | `4-bool`, `4-trim` | 규칙 C 가 읽는 값의 뜻을 바꾸므로 7-4 전(F3a) |
| TagSpecs·`UimlSchema` → XSD | 계획 5.16(`container-area`)·8(`numbering`), `3.1-required`, `3.1-readonly`(textarea 로 넓힐 때), 8.3-5, `6-xsd-class-prefix` | 한 커밋(F8a). 1.1·8.1-3·`5.5-widget-overwrite` 는 TagSpecs 를 읽기만 해서 다시 만들 필요가 없다 |
| `UiValidator` | 8.3-5, 8.3-6, 계획 5.16 | F8a |
| core `lang/*.json` | `5-f8-not-editable`, `5-script-consent-msg`, 계획 6.4 | 같은 `host.*` 키 자리라 한 커밋(F7d) |
| `api_demo/assets/js/player.uijs` | 계획 8 1단계, 10.3, `7-container-comments` | 한 번만(F8b) |

**code-issues 안의 선후**: 8.6-6·8.6-9 ← 8.6-3, 8.6-15 ← 8.6-2, 8.2-5 ← 8.2-1, `2.6-reload` ← `2.6-publish-broken`·8.2-6, `5.5-open-params` ← 8.2-4, 8.4-6 ← 8.4-3, 8.7-5 ← 8.7-6, 8.7-8 ← 8.7-2·8.7-5, `2.3-layers` ← `2.3-retry`, 8.1-12 ← 2.3, `5-vscode-l10n` ← `5-unlink`, `5.5-close-hook` ← 계획 3.6.

## 4. 정할 것

**2026-11-20 에 모두 굵게 적은 추천안으로 정했다.** F0 에서 code-issues 의 고칠 방향에 적었다.

| # | 항목 | 물음 | 정한 것 | 단계 |
|---|---|---|---|---|
| D1 | 8.1-6 | 스크립트가 쓴 스타일의 상대 `url("a.png")` 를 받나 | **막는다.** 문서 규칙대로 텍스처 id·스프라이트만. 사용자 정의 `--변수` 값도 검사한다(`var()` 로 다른 곳에 쓰임) | F3d |
| D2 | 8.1-9 | 시간 한도(interrupt) 뒤 상태 | ~~코드를 고친다~~ → **바꿈(2026-11-20, F2b 리뷰): 위키를 고친다.** 다시 만들면 `onInit` 의 리스너가 사라지고, `onInit` 을 다시 돌리면 UI 가 두 번 만들어진다. 시간 한도는 상태를 그대로 둔다 | F2b |
| D3 | 2.1 | 스크립트가 미디어 `src`/`poster` 에 쓸 수 있는 주소 | **팩 상대·`file:`·텍스처 id. http(s) 는 막는다. 서버 화면 스크립트는 팩 상대만**(`file:` 도 막음) | F5g |
| D4 | 2.2 | 다시 그릴 때 이어서 재생하나 | **위키를 "처음부터 다시 재생" 으로 고친다** | F9 |
| D5 | `2.3-layers` | Fabric 의 다른 모드 HUD 레이어 목록 | **알려진 한계로 적는다**(믹스인 없음) | F9 |
| D6 | `5.5-client-action-origin` | 서버 화면에서 모드의 클라이언트 동작을 부르나 | **기본은 막는다.** `register(id, handler, allowFromServer)` 로 허락, 내장 `close` 는 허용. `Context.serverUi()` 를 둔다 | F3j |
| D7 | `5.5-widget-overwrite`, `5.5-builtin-overwrite` | 내장·이미 있는 id 를 다시 등록하면 | **거절한다(`IllegalArgumentException`).** 모드끼리 같은 id 도 거절. 백엔드 태그는 내부 `registerBuiltin` | F3j |
| D8 | 8.2-3, `5.5-player-lookup` | 서버 동작 처리기 모양 | **`(ServerPlayer, uiId, args)` 로 한 번에 바꾼다.** `registerAction` 에 허용 UI id(선택)를 받는다 | F3h |
| D9 | 8.3-5 | `checked` 참거짓 | **HTML 식.** 속성이 있고 `"false"` 가 아니면 참. 위젯·선택자·폼·내레이터·lint·XSD 를 한 함수로 | F8a |
| D10 | 8.3-6 | 속성 이름 대소문자 | **lint 가 철자 차이를 경고한다**(파싱은 그대로) | F8a |
| D11 | 8.3-7 | 풀리지 않은 `enabled="{x}"` | **꺼짐으로 본다** | F7b |
| D12 | `4-bool` | `true` 밖의 불린 값 | **`true/on/yes/1` 참, `false/off/no/0` 거짓, 그 밖은 기본값 + 경고** | F3a |
| D13 | `4-default-sections` | 기본 `config.toml` 에 `[server]`·`[scripting.storage]`·한도 | **주석 처리한 예로 넣는다** | F3c |
| D14 | `4-apply-timing` | 저장 때 브리지·types 를 다시 평가하나 | **한다.** 설정 저장과 `/uiux packs reload` 에서 다시 평가 | F10 |
| D15 | 1.3 | `bridge = "off"` 일 때 `/uiux bridge` | **명령을 거절한다.** `auto` 의 뜻("hotReload 가 켜져 있으면 켜짐")은 그대로 두고 위키에 분명히 적는다 | F3i |
| D16 | `3.1-dialog-modal` | `modal="false"` 의 어둡게 하기 | **어둡게 하지 않는다**(HTML 비모달 dialog 와 같음). 그리기 예외도 modal 일 때만 | F10 |
| D17 | `3.2-reduced-motion` | 마인크래프트에 없는 설정 | **우리 설정 키 `reducedMotion`(기본 false)을 둔다.** 섹션은 `[screens]`(2026-11-30 정함) | F10 |
| D18 | 3.1·3.2 나머지 | 구현하나, 검사기에서 빼나 | **싼 것은 구현**: `screen title`, `hud use`, `readonly`, `required`, `break-spaces`, `border-style: double`, `background-repeat: space/round`, `overflow: clip`, `fit-content()`, `text-shadow`(색·오프셋), `opacity %`. **경고만**: `display: inline/inline-block/contents`, `overflow: scroll/auto`("`<scroll>` 을 쓰라"), `word-break: keep-all`, `min-content`. **위키만**: `overflow-wrap`, `border-style: hidden`, `max-content` | F8a·F10 |
| D19 | `5-serverui-feedback` | `ServerSync.set` 이 결과를 돌려주나 | **릴리스 전에 boolean 으로 바꾼다**(바이너리 호환이 깨지므로 지금) | F9 |
| D20 | `5-ffmpeg-log` | 한국어 로그 범위 | **로그는 모두 영어로**(약 50줄). 사용자에게 보이는 글은 lang 키 | F10 |
| D21 | `6-https-size` | https 크기 상한 기준 | **태그를 따른다**(`<audio>` 는 소리 상한) | F10 |
| D22 | `6-quickmove` | `quickMove` | **`FUNCTIONS` 에서 뺀다**(래퍼 전용 이름) | F4e |
| D23 | `6-editor-scripts` | 에디터가 열린 동안 원래 화면 스크립트 | **위키를 고친다**("편집 캔버스에서는 돌지 않고, 원래 화면 스크립트는 계속 돈다") | F10 |
| D24 | `6-tooltip-newline` | XML 에 친 글자 `\n` | **받지 않는다.** `&#10;` 만. 위키에 적는다 | F10 |
| D25 | `6-xsd-class-prefix` | `class:이름` | **`class.이름` 을 표준으로 굳힌다.** XSD 는 그대로, lint 가 `class:` 에 안내 | F8a |
| D26 | `5.5-open-params` | `params` 를 문서에 어떻게 주나 | **`{params.키}` 바인딩과 스크립트 `screen.params`** | F10 |
| D27 | `2.6-reload` | 다시 읽기 명령 권한 | **`/uiux publish` 와 같은 권한** | F10 |
| D28 | 계획 12 | 6.1 을 앞당기나 | **2.2 바로 뒤로 당긴다**(3절) | F4b |
| D29 | 계획 4.7 Ctrl+B | 입력 중 Ctrl+B 가 내레이터를 바꿈 | **알려진 한계로 적는다**(믹스인보다 싸고 심각도 낮음) | F10 |
| D30 | F4 리뷰 뒤(사용자, 2026-11-21) | HUD 가 입력을 받나 | **기본은 마우스·키보드 모두 받지 않는다. 키 바인드(조작 설정에서 바꿀 수 있음, 기본 왼쪽 Alt)를 누르고 있는 동안만 마우스(이동·누르기·끌기·휠)를 받는다. 키보드는 언제나 받지 않는다.** 누름을 실제로 받은 HUD 문서만 사용자 입력으로 친다 | F4 더함 |
| D31 | F10g-2 | 영상 `muted`/`autoplay`/`loop` 기본값 | **(a) 패널이 기본값(켜짐)을 보여 준다**(동작 그대로). (b) 기본을 HTML 처럼 끔은 하지 않는다 | F10g |
| D32 | F10g-3 | 스크립트·Java 가 채우는 칸의 속성 | **`items="{바인딩}"`**(`from="script:이름"` 은 쓰지 않는다) | F10g |
| D34 | F10e-7 | `interactive` 칸에서 "바깥"(든 아이템을 버리는 곳)이 어디인가 | **정함(2026-12-01, 사용자: 추천과 대안을 함께)**: 문서에 보이는 `container-area="true"` 요소가 있으면 그 사각형들 밖의 누름(대체된 컨테이너 화면과 같은 규칙), 없으면 문서의 어떤 상호작용 요소도 받지 않은 누름(뿌리나 배경만 맞은 누름, 바닐라의 GUI 밖과 비슷). 어느 쪽이든 `pointerdown` 을 취소하면 버리지 않는다. 계획에만 반영, 구현은 F10e-7 때 | F10e-7 |
| D33 | F10h | `.uiml` 을 VS Code 에서 어떤 언어로 | **자기 언어 `uiml`, 우리 확장이 게임과 같은 규칙으로 검사**(정함 2026-11-30, 사용자). `xml` 그대로 두고 LemMinX 필터만 안내하는 안은 하지 않는다 | F10h |

## 5. 단계

차례대로 한다. F2b·F3·F5·F6 은 컨테이너 쪽과 파일이 거의 겹치지 않아, 막히면 순서를 바꿔도 된다(3절의 표만 지킨다).

### F0. 문서 정리
- 2절을 code-issues 에 반영하고, 번호 없는 줄에 이름표를 붙인다.
- 계획 6.2 의 순서(레이아웃 성공 뒤 bind)와 12절의 6.1 위치를 고친다.
- 4절에서 정한 것을 code-issues 의 고칠 방향에 적는다.
- 커밋: `docs: plan the code-issues fixes`.

### F1. 배포 jar
| 묶음 | 항목 | 크기 | 테스트 |
|---|---|---|---|
| a | 0.1 Fabric `include(project(":api"))`, NeoForge jar 에 api 출력 합치기 | S | 새 Gradle 검사 작업: 두 jar(와 Fabric 안의 core jar)에 `dev/magyul/betteruiux/api/UiGfx.class` 가 있는지. `build` 에 묶는다 |
- 깨끗한 인스턴스 실행 확인은 R1 관문에서 한다.

### F2. 튕김·멈춤
게임이 튕기거나, 서버가 보낸 화면 하나로 클라이언트가 멈추는 것.

**F2a. 컨테이너(계획 12-2)** — 계획의 순서와 테스트를 그대로 따른다. 이 단계에서 `ContainerPlacement` 팩(GT)을 시작한다.
| 묶음 | 계획 | code-issues |
|---|---|---|
| a1 | 4.1 의 `slotAt` 한 줄(독립 커밋) | 8.5-21 일부 |
| a2 | 2.0 + 2.1 | 2.4(= 8.5-1) |
| a3 | 5.1 + `McGfx` blur try/catch | 8.5-30 |
| a4 | 5.7 | 8.1-15 |
| a5 | 2.3 1단계 + 2.4 | 8.5-15, 8.5-16 |
| a6 | 4.1 나머지 + 5.9 간단한 검사 + 5.0 `guiArea()` | 8.5-21, 8.5-35 |

**F2b. core(서버 화면 하나로 튕김·멈춤)**
| 묶음 | 항목 | 크기 | 테스트 |
|---|---|---|---|
| b1 | 8.4-1 `var()` 순환 검사·길이 상한 + 8.4-2 `--` 이름 대소문자 보존 | S+S | JUnit `StyleCascadeTest` |
| b2 | 8.4-9 grid 줄·span 상한 | S | JUnit `LayoutGridTest` |
| b3 | 8.4-10 카운터 long·예외 처리 | S | JUnit `PseudoElementTest` |
| b4 | 8.3-11 `UiExpander` 전체 노드 예산 + 8.3-1 슬롯 안 include + 8.3-3 `script` 건너뛰기 | M | JUnit `UiExpanderTest`, `ComponentTest` |
| b5 | 8.1-7 DOM 깊이 상한(`insertBefore`·`innerHTML`) + `UiParser` 깊이 상한 | M | JUnit 새 `ScriptDomSecurityTest`, `UiParserTest` |
| b6 | 8.1-8 `rebuild()` 전에 감시 타이머 + 8.1-9(D2) | S | JUnit `GraalScriptRuntimeTest`(script-graal) |
| b7 | 8.5-9 `reload()` 가 RuntimeException 을 받고 레이아웃 뒤 bind + 8.5-5 `added()` 에서 감시자 다시 시작 | S | GT `ErrorOverlay`, GT `UiPacks`(hotReload 확장) |

### F3. 보안
계획 7절과 code-issues 의 보안 항목. 모두 첫 릴리스 전에 들어가야 한다.
| 묶음 | 항목 | 크기 | 테스트 |
|---|---|---|---|
| a | `4-jvm-keys`(`ConfigScreen` 세 곳, `Locale.ROOT`) + `4-quoted-hash` + `4-bool`(D12) + `4-trim`(`media.remote`, `screens.foreignWidgets`, `server.policy`) | S×4 | JUnit 새 `UiConfigTest` |
| b | 계획 7-1 + 7-2 + 7-3 + 7-8(= 8.1-1) | L | GT `ScreenReplace`(계획 7-7 부정 검사, `containerMatchesVanilla`) |
| c | 계획 7-4(규칙 C) + 7-5 + `4-default-sections`(D13, 같은 `DEFAULT_TEXT`) | M | GT `ScreenReplace`, JUnit `UiConfigTest` |
| d | 계획 7-6(= 8.1-3 `Type.SRC`) + 1.1(`Type.ACTION`) + 8.1-6(D1) | S×3 | JUnit `ScriptDomSecurityTest` |
| e | 8.1-2 `uiux:worlds` 는 목록의 id 만, `validateAndCreateAccess` | S | GT `ApiDemo`(worlds) |
| f | 8.1-5 팩 id 를 여는 `screen.open` 은 WRITE | S | GT `UiPacks`(서버 UI 경로) |
| g | 8.1-4 문서별 `CommandPolicy`·채팅 속도 창·글자 검사 + 8.1-13 `ChatModule` 세션 | M | JUnit 새 `CommandPolicyTest`, GT `ApiDemo` |
| h1 | 8.2-1 중복 need 거절·`pending` 상한·hello 반복 위반 + 8.2-5 매니페스트를 늘 보냄 | S+S | JUnit `SyncIntegrationTest` |
| h2 | 1.2(접속별 "동의 요청을 받았나") + 8.2-2(configuration 시작·끊김에서 지움) + 8.2-7(대기 중일 때만 응답 받음) | S×3 | JUnit 새 `ScriptConsentTest`, 손(두 로더 전용 서버) |
| h3 | 8.2-3 + `5.5-player-lookup`(D8) | M | JUnit `SyncIntegrationTest`, 손(데모 동작) |
| i1 | 1.3(D15) | S | GT `Editor` |
| i2 | 8.6-3 클라이언트별 송신 큐 + 8.6-6 요청 병렬(`link` 비동기) + 8.6-9 인증 전 상한·hello 기한 | M | JUnit `BridgeServerTest` |
| i3 | 8.6-11 POSIX 권한으로 만든 뒤 쓰기, 8.6-14 `PackSource.write` 실제 경로 검사 | S+S | JUnit `BridgeFeaturesTest`, 새 `PackSourceTest` |
| j1 | `5.5-script-module-reserve` 검사를 `ScriptModules.global` 안으로 | S | JUnit(script api) |
| j2 | `5.5-widget-overwrite`(D7) | S | JUnit `UiApiTest` |
| j3 | 2.5 늦게 등록한 데이터 소스를 열린 문서에 붙임 + `5.5-builtin-overwrite`(D7) + `5.5-client-action-origin`(D6) | M | JUnit `UiApiTest`, GT `ApiDemo` |
- 8.1-14 는 계획 3.1·6.1 이 먼저라 F4e 에 있다.
- 순서: a → b → c → d 는 계획 7-1 → 7-4 → 7-6 을 따른다. 나머지는 서로 독립이다.

### F4. 컨테이너: 돌아오기·닫기(계획 12-3)
| 묶음 | 계획 | code-issues |
|---|---|---|
| a | 2.2 + 4.7 `docPressed`, 같은 `intercept` 손질에 8.5-8(`openVanilla` 건너뛰기를 약한 집합에) | 8.5-14, 8.5-26, 8.5-8 |
| b | **6.1(앞당김, D28)** + `GameBridge` 묶음 | 8.6-16, 8.5-12, 8.6-12 |
| c | 3.1 `ScreenClose`(1b 포함) | 8.5-2, 8.5-13 |
| d | 3.2, 3.5, 3.4 | 8.5-11, 8.5-19 |
| e | `InventoryModule` 묶음: WRITE 는 지금 화면 문서이거나 최근 실제 입력, 읽기 함수는 READ 로 나눔, `quickMove` 정리(D22) | 8.1-14, `6-quickmove` |
| f | 5.2 | 8.5-3 |
| g | 3.3(2.1 뒤) | 8.5-18 |
| h | 3.6 의 `repositionElements` | 8.5-20 |
- 테스트는 계획 9.2·9.3. 8.5-8 은 GT `ScreenReplace`(`openVanilla` → 하위 화면 → 완료), 8.5-12 는 기본 팩으로 타이틀이 대체된 상태에서 브리지가 열리는지, 8.1-14 는 대체 상자의 `inventory.click` 은 통과하고 HUD 스크립트의 `drop` 은 거절되는지 본다.

### F5. 흔한 작성 방식이 조용히 깨지는 것(UIML·CSS·미디어, 높음)
| 묶음 | 항목 | 크기 | 테스트 |
|---|---|---|---|
| a | 8.3-2 `absolutize` 에서 `import` 를 `absoluteRef` 로 + 8.3-8 `<style>` 의 `@import` | S+M | JUnit `ComponentTest`, `UiDocumentLoaderTest` |
| b | 8.3-4 `<for>` 안 인자 있는 필터 | S | JUnit `UiDirectivesTest` |
| c | 8.3-12 실제로 만든 블록의 키만 저장(`<for>`·`<if>`) | S | JUnit `UiDirectivesTest` |
| d | 8.3-10 CDATA·`<script>`·`<style>` 건너뛰기 | S | JUnit `UiParserTest` |
| e | 8.4-3 동적 상태 규칙을 (important, 구체성, 순서)로 섞기 → 8.4-6 레이아웃·그리기 단계가 같은 스타일 → 8.4-11 못 본 애니메이션 키 지우기 | M+M+S | JUnit `DynamicStateRulesTest`, `MultiAnimationTest`, `AnimationBasicsTest` |
| f | 8.4-12 `stripComments`·`matchingBrace` 가 따옴표 건너뛰기 | S | JUnit `StylesheetTest` |
| g | 8.7-1 문서 자산 주소 변환(`UiDocument`) → 2.1(D3, `ScriptDom` 미디어 규칙) | M+S | JUnit `UiPacksTest`, `ScriptDomMediaTest`, GT `Media` |
| h | 8.4-4 `RoundPipelines` LRU·키 양자화 + 8.4-8 그라디언트 텍스처 정점 알파·프레임 끝 해제(+`FilterGfx`) | M+M | GT `Css3Visual` |
| i | 8.7-2 엔진이 활성으로 보지 않을 때 소리 칸 풀기 | S | GT `Media`(짧은 `<audio>` 5개) |
| j | 8.7-4 프레임 크기를 실어 텍스처 다시 만들기 + 8.7-9 실패 항목 타이머·FFmpeg 준비 때 재시도 + 8.7-10 이번 프레임 항목은 쫓아내지 않음·해독 스레드 전역 계수 | S+M+M | GT `Media`, 손(FFmpeg 준비 전환) |

### F6. 에디터 데이터 손실
| 묶음 | 항목 | 크기 | 테스트 |
|---|---|---|---|
| a | 8.6-1 문서 코드 창도 `externalChanged` + 8.6-13 `reloadFrom` 에서 줄바꿈 다시 판단 | S+S | JUnit `EditorCodeTest`, `CodeTextTest` |
| b | 8.6-2 실패 뒤 `clearRedo`(+`saveDocFromCode`) → 8.6-4 바깥 시트 되돌리기 전 디스크 비교 → 8.6-15 `hist` 를 세션과 함께 자르기 | S×3 | JUnit `EditorControllerTest`, `EditorExternalStyleTest` |
| c | 8.6-5 임시 저장 이름에 id 해시 | S | GT `Editor` |

### F7. 컨테이너: 배치·입력·그리기·개발 도구(계획 12-4 ~ 12-7)
| 묶음 | 계획 | code-issues |
|---|---|---|
| a | (계획 5.4 전) `UiPainter` 묶음: 늘 `pushMatrix`, `number()` 의 `%`, push/pop try/finally | 8.4-5, 8.4-7, `3.2-opacity-percent` |
| b | 12-4: 5.0 실제 값 비교 + 5.3, 5.8, 5.4, 5.16 진단 | 8.5-31, 8.3-13, 8.5-32, 8.5-46 |
| c | 12-5: 5.0 프레임 스냅숏 + 5.12, 4.2 + 4.3(+ 8.3-7, D11), 4.4, 5.5 → 5.10 → 5.11, 4.5, 4.6, 4.7 Space·내레이터 | 8.5-38, 8.5-6, 8.5-22, 8.3-7, 8.5-23, 8.5-33, 8.5-36, 8.5-37, 8.5-24, 8.5-25, 8.5-27, 8.5-28 |
| d | 12-7(6.1 뺌): 6.3, 6.2(레이아웃 뒤 bind), 6.4 1단계 + `5-f8-not-editable` + `5-script-consent-msg`(같은 lang 자리) | 8.6-17, 8.5-7, `5-f8-container` |
| e | 12-6: 5.6, 5.15(효과, `Foreground`, 17px, 레시피 책 단추) | 8.5-34, 8.5-41, 8.5-42, 8.5-43, 8.5-45 |
- 테스트는 계획 9.4·9.5·9.6, 8.3-7 은 JUnit `ShortcutTest`, `5-f8-not-editable` 은 GT `ConfigScreen`.

### F8. 태그와 XSD(계획 12-9)
| 묶음 | 내용 | code-issues |
|---|---|---|
| a | **TagSpecs·XSD 한 커밋**: 계획 5.16 `container-area`, 계획 8 `numbering`, `3.1-required`, `3.1-readonly`(textarea 로 넓히면), 8.3-5(D9), 8.3-6 lint(D10), `6-xsd-class-prefix` 안내(D25). `UiValidator` 를 같이 고치고 `:core:generateUimlSchema` | 8.3-14, `3.1-required`, `3.1-readonly`, 8.3-5, 8.3-6, `6-xsd-class-prefix` |
| b | 계획 8 의 1단계(1b 는 F4c 에 이미 있음), 5.15 `player-model`, 10.3 주석·데모, 2.5 javadoc | 8.5-44, 8.5-17, `7-container-comments` |
| c | 계획 10.1·10.2 위키 | — |
- 테스트: JUnit `UimlSchemaTest`, `UiValidatorTest`, `BuiltinWidgetsTest`, `FormTest`, `NarrationTest`, 계획 8.11, GT `ApiDemo`(경고 0).

### F9. 나머지 중간(가능하면 릴리스 전)
| 묶음 | 항목 | 크기 | 테스트 |
|---|---|---|---|
| a | 8.1-10 작업이 실행 전에 취소 표시를 봄 | S | JUnit `ModuleSessionsTest` |
| b | 8.1-11 `record()` 에서 `broken`, `close()` 에서 리스너 지움 | S | JUnit `ScriptHostThreadingTest` |
| c | `2.3-retry`(`WRAPPED.add` 를 replace 뒤로) → 8.1-12 `onRender`·알려진 레이어만·빈 키 지우기, `2.3-layers`(D5, 위키) | S+M | GT `ApiDemo`(hud) |
| d | 8.2-4 `receivingBundle()` 일 때만 대기, `CloseUi` 때 대기열에서 뺌 | S | 손(전용 서버) |
| e | 8.2-6 읽기 전 크기·형식 검사, 문제 파일만 빼기 + `2.6-publish-broken` + `2.6-zip-folder` | M+S+S | JUnit 새 `ServerBundleBuilderTest` |
| f | 8.2-8 Windows 장치 이름 거절 | S | JUnit `SyncProtocolTest` |
| g | 8.5-4 HUD "시도함" 표시 | S | GT `UiPacks` |
| h | 8.5-10 FFmpeg 본문 읽기 기한 | S | JUnit `NativeFfmpegTest` |
| i | 8.6-7 `'error'` 듣기 + 8.6-8 줄 길이 비교·상한 | S+S | vscode `npm test` |
| j | 8.7-3 탐색 세대 + 8.7-7 실패 간격·FAILED | S+S | GT `Media` |
| k | 2.2 지울 때 `doc.mediaHost = null`(D4 위키) | S | GT `Media` |
| l | `5-serverui-feedback`(D19) | S | 손(전용 서버) |

### F10. 첫 릴리스 뒤
- 효과 없는 것(D16·D17·D18): `3.1-screen-title`, `3.1-hud-use`, `3.1-dialog-modal`, `3.2-display`, `3.2-overflow`, `3.2-overflow-wrap`, `3.2-break-spaces`, `3.2-word-break`, `3.2-border-style`, `3.2-background-repeat`, `3.2-grid-tracks`(8.4-9 와 같은 grid 코드), `3.2-text-shadow`, `3.2-reduced-motion`(8.4-14 와 같은 `MediaQuery`).
- CSS 나머지: 8.4-13(`Size.Calc` 에 뷰포트·글꼴), 8.4-14.
- UIML: 8.3-9 로더가 읽은 소스 루트를 모두 감시.
- 미디어 소리 묶음: 8.7-6 → 8.7-5 → 8.7-8(손 확인).
- Java API 더하기: `5.5-open-params`(D26, 8.2-4 뒤), `5.5-close-hook`(계획 3.6 뒤), `5.5-i18n-fallback`.
- 서버: `2.6-collect-refs`, `2.6-reload`(D27, F9e 뒤).
- 설정·메시지: `4-apply-timing`(D14), `5-ffmpeg-log`(D20), `5-unlink` + `5-link-timeout`(게임 쪽 연결 표시 포함).
- 작은 것: `6-https-size`(D21) + `7-remote-media-javadoc`, `6-editor-scripts`(D23), `6-tooltip-newline`(D24), `7-media-players-javadoc` + `7-wrapper-comments`, 8.6-10.
- 계획 12-10: 2.3 2단계 꾸미기 모드 → 6.4 2단계, 3.6 스크립트 붙이는 시점(= 8.1-16), 5.13(JDK 26+ 전에, = 8.5-39), 5.14(= 8.5-40), 4.7 Ctrl+B(D29, = 8.5-29). 계획 8 의 2단계(선택).
- `5-vscode-l10n` 은 게임 릴리스와 따로, vsix 를 마켓에 올리기 전에 끝낸다(`5-unlink` 뒤).

**F10 순서(2026-11-30)**: 위 목록을 묶어 이 순서로 한다. 작은 문서·주석 항목(`6-https-size`·`7-remote-media-javadoc`, `7-media-players-javadoc`·`7-wrapper-comments`,
`6-editor-scripts`, `6-tooltip-newline`, 8.6-10, D29 를 알려진 한계로 적기)은 가까운 단계에 끼운다. 시작 전: 컨테이너 페이드(close-anim-plan 2단계)를 NeoForge 확인 뒤 develop 에.

| 단계 | 묶음 | 항목 | 크기 | 테스트 |
|---|---|---|---|---|
| F10a | 미디어 소리 | 8.7-6 → 8.7-5 → 8.7-8 | M~L | GT `Media`, 손(Prism) |
| F10b | 설정·메시지·확장 | `4-apply-timing`(D14), `5-ffmpeg-log`(D20), `5-link-timeout`, `5-unlink` → `5-vscode-l10n` | M | 단위, vscode `npm test` |
| F10v | 영상 해독(2026-11-30 추가, 사용자 보고) | 그려지는 크기로 해독, 상한을 넘으면 빈칸 대신 첫 프레임·poster 와 우선순위, 상한을 코어 수로·`[media] maxVideos`(아래) | M | GT `Media`, 손(Prism) |
| F10c | CSS·UIML | D16·D17·D18 의 효과 없는 것, 8.4-13, 8.4-14, 8.3-9, **새로: `@property`**, **반투명 아이템**(아래) | M+L | core 단위, XSD·lint·위키, GT 스크린샷 |
| F10d | Java API·서버 | `5.5-open-params`(D26), `5.5-close-hook`, `5.5-i18n-fallback`, `2.6-collect-refs`, `2.6-reload`(D27) | M | GT `DedicatedServer`, 서버 스모크 |
| F10g | 사용자 요청(2026-11-30, beta.4 뒤) | 미디어 컨트롤(볼륨 게이지, 영상 전체 화면), 영상 `muted` 기본값 표시, 스크립트·Java 가 채우는 `<item-grid>`, `{container.name}`, 에디터 Shift 비율 유지 크기 조절(아래) | M+L | core 단위, GT `Media`·`InventoryWidgets`·`Editor`·`ContainerPlacement` |
| F10h | XML 도구 호환(2026-11-30, 사용자 요청) | 게임이 받는 느슨한 UIML(CDATA 없는 인라인 script·style, `test`·`each`·`key` 의 `<`·`&`)을 VS Code·XSD·IDE 가 오류로 표시하지 않게(아래) | M | vscode `npm test`, core 단위 |
| F10e | 구조·미래 대비 | 8.1-16(계획 3.6), 8.5-39(계획 5.13, JDK 26+ 전에), 8.5-40(5.14), 계획 8 의 2단계·2.3/6.4 꾸미기 모드(하기로 정함) | L | 항목마다 |
| F10f | 새 기능: 팩 GLSL 셰이더 | 배경·이미지 셰이더 `shader(경로, 값…)`, 텍스트 에디터(게임 안 코드 에디터·VS Code) 지원, GUI 에디터는 지원하지 않음. 선행: F10c 의 `@property`. [shader-plan.md](shader-plan.md) | L | GT 스크린샷, 단위 |

- **영상 해독(F10v, 2026-11-30 추가, F10c 앞, beta.4 에 함께)**: 요소 영상은 모든 화면·HUD 를 합쳐 동시에 3개만 해독하고, 넘는 영상은 빈칸(소리는 남)이었다.
  가상 스레드·코루틴은 도움이 안 된다(해독은 CPU 일이고 FFmpeg 는 네이티브 호출이라 캐리어 스레드에 묶인다). 대신:
  1. **그려지는 크기로 해독**: 최대 960px 대신 그린 크기(GUI px × 배율)에 맞는 단계(160·240·320·480·640·960)로 연다. 커지면 바로, 작아지면 2초 뒤 다시 연다(마지막 그림은 그대로).
  2. **상한을 넘으면**: 그 영상은 해독하지 않되 빈칸 대신 첫 프레임(작은 크기로 한 장, 따로 스레드 하나)이나 이미 올린 마지막 그림을 보여 준다. 자리는 재생 중 → 그린 넓이 순으로 준다(멈춘 영상은 자리를 내준다).
  3. **상한**: 기본은 코어 수의 절반(3~8), 설정 `[media] maxVideos`(0 = 자동, 1~16). 설정 저장·`/uiux packs reload` 에서 다시 읽는다.
  - 테스트: GT `Media`(작게 그린 영상의 해독 크기, 상한 2 에서 영상 6개가 모두 그림을 가짐·해독은 2개, 큰 영상이 자리를 얻음). 위키 영상·소리(상한·해독 크기)·설정 표.
- **`@property`(F10c, 2026-11-30 추가, F10f 의 선행)**: 등록한 `--변수` 를 타입대로 전환·`@keyframes` 로 움직인다.
  - 등록: `@property --이름 { syntax; inherits; initial-value }`. 타입 `<number> <integer> <length> <percentage> <length-percentage> <color> <angle> <time>` 과 `*`. 타입이 맞지 않는 값은 무효(기본값).
  - 지금은 스타일 계산 끝에 `var()` 를 모두 풀어(`StyleResolver.substituteVars`) 애니메이션 엔진이 변수를 움직여도 그 변수를 쓰는 속성이 따라가지 않는다.
    그래서 등록한 변수를 쓰는 속성은 `var()` 가 남은 원래 글을 남겨 두고, 그 변수가 움직이는 동안만 프레임마다 다시 풀어 넣는다. 상속은 그리는 순서(부모 → 자식)로 움직이는 값을 넘긴다.
    배치 속성에 쓰이면 지금 레이아웃 애니메이션처럼 매 프레임 다시 배치한다. 움직이는 등록 변수가 없으면 지금과 같은 길(비용 없음).
  - 등록하지 않은 변수는 지금처럼(중간에서 값이 바뀜, 브라우저와 같다). 스크립트 `CSS.registerProperty()`(선택).
  - 테스트: core 단위(타입별 보간, 상속, 무효 값, 배치 변수, 등록 변수가 없을 때 그대로). 문서: 위키 UICSS 참조(변수·애니메이션 절, "지원하지 않음" 목록에서 `@property` 빼기).
- **반투명 아이템(F10c, 2026-11-30 추가)**: 지금 아이템은 반투명하게 그리지 못해 `opacity` 50% 아래에서 숨긴다(문서 아이템·컨테이너 슬롯, close-anim-plan 2단계).
  - 26.3 GUI 는 아이템을 먼저 아이템 아틀라스 텍스처에 그리고 그 조각을 붙인다(`GuiRenderer.submitBlitFromItemAtlas`, 파이프라인 `GUI_TEXTURED_PREMULTIPLIED_ALPHA`). 붙일 때 색이 `0xFFFFFFFF` 로 고정이라 불투명할 뿐이다.
  - 그래서 아이템을 그릴 때 그 자리의 불투명도를 기록하고(`GuiItemRenderState` 마다), 아틀라스에서 붙일 때 그 값을 미리 곱한 색으로 넘긴다(믹스인, Fabric·NeoForge).
    컨테이너 슬롯은 바닐라 `extractSlot` 직전에 그 칸의 불투명도를 넣는다. 개수 글자·내구도 막대도 같은 불투명도로.
  - 확인할 것: 큰 아이템의 다른 길(`OversizedItemRenderer`, PIP)에도 같은 처리, 인챈트 광택, 두 로더. `<player-model>` 은 엔티티 렌더러라 이 방법으로 안 된다(지금처럼).
  - 되면 "50% 아래에서 숨김" 은 믹스인이 실패했을 때의 대체로만 남기고, 위키(UICSS 참조 opacity, 내장 태그 컨테이너 칸·한계, 알려진 한계, 닫힘 애니메이션)를 고친다.
  - 순서: 시제품(아틀라스 붙이기에 반투명 색) → 문서 아이템 → 컨테이너 슬롯 → 큰 아이템. 테스트: GT 스크린샷(opacity 0.5 의 아이템 픽셀이 바탕과 섞임), 컨테이너 페이드.
- **사용자 요청(F10g, 2026-11-30)**: beta.4 를 쓰면서 보인 것. 확인한 내용과 방향:
  1. **미디어 컨트롤 바: 볼륨 게이지와 전체 화면.** 지금 스피커 버튼은 음소거만 바꾼다(`BuiltinWidgets` 컨트롤 바, `el.setAttr("muted", …)`).
     - 스피커에 마우스를 올리거나 누르면 볼륨 게이지(가로 막대, 끌어서 `volume` 0~1)를 펼친다. 음소거는 게이지 옆 스피커 아이콘을 누르거나 게이지를 0 으로.
       키보드: 게이지에 포커스가 있으면 ←/→ 로 0.1씩. `volumechange` 이벤트와 내레이터(볼륨 %)도.
     - `<video controls>` 에 전체 화면 버튼. 누르면 그 영상을 화면 전체(문서 위 층, 검은 바탕, 비율 유지)로 그리고 컨트롤 바를 아래에 둔다.
       Esc·버튼·더블클릭으로 돌아온다(Esc 는 화면을 닫지 않고 전체 화면만 끝낸다). 재생기는 그대로 써서 끊기지 않는다. 그리는 크기가 커지므로 F10v 의 해독 크기(960 까지)가 따라간다.
       스크립트 `el.requestFullscreen()`/`document.exitFullscreen()` 과 `fullscreenchange` 이벤트(선택), CSS `:fullscreen`(선택).
  2. **영상 `muted` 표시가 실제와 다르다.** 확인: 설계상 `<video>` 는 속성이 없으면 자동·반복 재생 + 음소거다(`MediaPlayers.applyAttributes`, 위키 "plays automatically, looped and muted").
     그런데 에디터 요소 패널의 `muted`·`autoplay`·`loop` 체크는 속성이 없으면 꺼진 것으로 보여, 꺼져 있는데 음소거로 재생되는 것처럼 보인다(`<audio>` 는 기본이 꺼짐이라 맞다).
     고칠 방향(정함 D31 = a, 2026-11-30): (a) 패널이 태그의 기본값(영상이면 켜짐)을 보여 주고, 체크를 바꾸면 명시 값(`muted="false"`)을 쓴다 — 동작은 그대로,
     (b) `<video>` 기본을 HTML 처럼(음소거·자동·반복 모두 꺼짐) 바꾼다 — 기존 팩의 배경 영상이 멈추고 소리가 난다.
  3. **스크립트·Java 가 채우는 `<item-grid>`/`<item-slot>`.** 지금 칸은 메뉴 슬롯(대체 컨테이너)이나 플레이어 인벤토리만 보인다.
     - 새 속성 `items`: `<item-grid items="{shop.items}" count="27" columns="9"/>`. 값은 배열 `[{id, count, components?(선택: name, enchanted, damage)}, null, …]`
       (null·빈 칸 허용). `{바인딩}` 이 가리키는 값은 스크립트 `document.data.shop = {items: [...]}`, Java `doc.set("shop.items", List<ItemStack|Map>)`·데이터 소스.
       사용자가 제안한 `from="script:container"` 대신 별도 속성으로 한다: `from` 은 시작 번호라 숫자 규칙·`numbering` 과 섞이지 않게(정함 D32 = `items`, 2026-11-30).
     - 그리기: 실제 `ItemStack` 을 만들어 바닐라처럼(개수·내구도·인챈트 광택·툴팁). 반투명·opacity 는 F10c 를 따른다.
     - 입력: 게임 인벤토리와 연결하지 않는다(서버가 모르는 아이템). 칸 클릭·우클릭·Shift·끌어 놓기는 `slotclick` 이벤트({index, button, shift, item})로 문서·스크립트·Java(`doc.on`)에 알린다.
       옮기기·쌓기 같은 규칙은 스크립트가 배열을 바꿔서 한다. 서버 화면에서는 서버 동작(`server:`)으로 보낸다.
     - 테스트: core 단위(배열 해석, null 칸, 잘못된 id 경고), GT(픽셀이 아니라 칸 상태·툴팁·이벤트).
  4. **`{container.name}`.** 이름표로 이름을 붙인 상자·호퍼 등은 바닐라 화면 제목이 그 이름이다(서버가 보낸 `getTitle()`). 대체 문서에는 `{menu.size}` 등만 있고 제목 값이 없다.
     - `bindMenu` 에서 `{container.name}`(화면 제목 글자, 이름이 없으면 기본 이름 "Chest" 의 번역)과 `{container.customName}`(이름표 이름일 때만, 아니면 빈 값)을 준다. `{menu.title}` 도 같은 값(별칭).
       제목은 메뉴가 열릴 때 정해지므로 다시 묶을 필요가 없다. 1대1 문서도 같다. 기본 번들 상자 화면이 이 값을 쓰게 바꾼다. 위키 컨테이너 화면 절.
  5. **에디터: Shift 를 누른 채 크기 조절하면 처음 비율 유지.** 확인: 지금 Shift+누름은 끌기보다 먼저 "선택에 넣고 빼기"로 처리된다(`EditorController` press).
     - 선택된 요소의 손잡이 위에서 누르면 Shift 가 있어도 손잡이 끌기를 먼저 한다(손잡이 밖의 Shift+클릭은 그대로 여러 개 선택).
     - 끄는 동안 Shift 가 눌려 있으면 끌기 시작 때의 너비:높이 비율을 지킨다: 모서리 손잡이는 더 많이 움직인 축을 따르고, 변 손잡이는 다른 축을 가운데 기준으로 맞춘다(`Geometry.resize`).
       끄는 중에 Shift 를 누르고 떼면 바로 바뀐다. 상태 표시줄에 "비율 유지". 최소 크기·격자 맞춤과 함께.
  - 순서(정함, 2026-11-30, 사용자): 4 → 2 → 5 → 1 → 3, F10e·F10f 보다 먼저.
- **XML 도구 호환(F10h, 2026-11-30 추가, 사용자 요청)**: 게임은 인라인 `<script>`·`<style>` 을 CDATA 로 감싼 것처럼 읽고(f07d910),
  `test`·`each`·`key` 의 `<`·단독 `&` 도 받는다. 그런데 `.uiml` 을 XML 로 다루는 도구는 이것을 "잘 짜이지 않은 XML" 오류로 표시한다.
  - 확인한 것: VS Code 자체에는 XML 검사가 없다. 오류는 Red Hat XML 확장(LemMinX)이 낸다. 우리 확장은 `.uiml` 을 언어 `xml` 로 등록해서(`vscode/package.json`)
    그 확장이 검사를 맡는다. XSD 는 잘 짜임 다음 단계라 XSD 로는 고칠 수 없다(날것의 `<` 는 스키마를 보기 전에 거절된다). IntelliJ 등 다른 IDE 도 같다.
  1. **VS Code: `.uiml` 을 자기 언어 `uiml` 로.** XML 문법 색칠에 인라인 `<script>` 본문은 JavaScript, `<style>` 본문은 UICSS 로 넣은 TextMate 문법(날것의 `<`·`&` 를
     오류로 칠하지 않는다). 그러면 XML 확장이 기본으로 검사하지 않는다. 잘 짜임 검사는 우리 확장이 게임과 같은 규칙으로 한다: core 의 `UiParser.escapeLenientXml` 과 같은 전처리를
     JS 로 옮기고(같은 입력·출력 표로 core 단위 시험과 vscode 시험을 함께 맞춘다) 그 뒤 XML 파싱 오류를 진단으로. 게임에 연결돼 있으면 게임의 lint(지금처럼)가 더 자세하다.
  2. **XSD 기능 지키기**: 언어를 바꾸면 XML 확장의 XSD 자동완성·검사가 꺼진다. 우리 확장은 이미 태그·속성 완성과 검사를 주므로 기본은 `uiml` 로 하고, XSD 기능을 원하는
     사용자를 위해 설정 `betterUiux.uimlAsXml`(기본 false)을 둔다. 켜면 예전처럼 언어 `xml` 로 두고, 아래 3 의 빠른 수정으로 도구가 받는 꼴로 바꿀 수 있게 한다.
     (LemMinX 의 `xml.validation.filters` 로 `.uiml` 의 잘 짜임 검사만 끌 수 있는지 먼저 확인한다: 되면 그 설정을 안내하는 것이 더 싸다.)
  3. **빠른 수정·명령 "XML 도구가 받는 꼴로"**: 인라인 script·style 을 `<![CDATA[ … ]]>` 로 감싸고, 식 속성의 `<`·`&` 를 `&lt;`·`&amp;` 로. 파일 하나·폴더 전체.
     게임 안 에디터에도 같은 명령(선택). 게임 쪽 읽기는 이미 두 꼴을 같게 읽으므로 바꿔도 동작은 같다.
  4. **XSD·위키**: XSD 머리말 주석과 위키(UIML 참조 XSD 절, VS Code 확장)에 "XML 도구는 엄격한 XML 만 받는다 → 3 의 명령 또는 설정" 을 적는다.
  - 테스트: 같은 전처리 표(core 단위 + vscode `npm test`), vscode 진단(날것의 `<` 는 오류가 아니고 진짜 깨진 태그는 오류), 빠른 수정 결과를 게임 파서가 같게 읽는지.
  - 순서: F10e 앞(작고 사용자가 매일 보는 것). 정함 D33(2026-11-30, 사용자): 1(`uiml` 언어). 2 의 설정 `betterUiux.uimlAsXml` 은 XSD 기능을 원하는 사람을 위한 선택으로 남긴다.
- **구조·미래 대비(F10e, 2026-12-01 계획을 다시 적음)**: screen-replace-plan 의 고칠 방향을 그대로 따르고, 작은 것부터 커밋을 나눈다. 지금 상태: 6.4 의 1단계(F8 안내)는 되어 있다.
  1. **5.13 final 필드 쓰기(8.5-39)**: Fabric access widener(`mutable field` Slot x·y, AbstractContainerScreen imageWidth·imageHeight), NeoForge `accesstransformer.cfg`
     (`public-f`·`protected-f`). `reflect()` 는 둔다. `reflectFailed` 는 `doc.warn` 으로도. 테스트: 지금 GameTest(자유 배치)가 그대로 지난다, 두 로더 빌드.
     JDK 26+ 의 `--illegal-final-field-mutation=deny` 실행은 JDK 가 있을 때만(지금은 25).
  2. **3.6 스크립트 붙이는 때(8.1-16)**: 생성자가 아니라 `added()`·`init()` 중 먼저 오는 쪽에서 `bind()`(UiScreen·UiContainerScreen). 버려진 화면은 스크립트·미디어를
     남기지 않는다. 6.2 다시 읽기에서도 붙은 것으로 친다. `repositionElements` 의 앞뒤 비교는 이미 되어 있다. 테스트: `ScreenReplacer.intercept(new PauseScreen(true))` 만 부르고
     40틱 뒤 그 문서의 스크립트 호스트가 없다, 팩 화면·서버 화면·대체 화면의 스크립트가 예전처럼 돈다(기존 GT).
  3. **5.14 레시피 뷰어(8.5-40)**: 위키·javadoc 의 "JEI/REI/EMI 가 그대로 된다"를 좁히고, `UiContainerScreen.extraAreas()`(레시피 책·효과·`container-area` 밖 요소의 사각형)를 공개한다.
     뷰어별 연결(선택 의존성)은 하지 않는다: 뷰어가 이 목록을 쓰게 할 공개 API 만 둔다. 테스트: GT 레시피 책을 연 동안 `extraAreas()` 가 비지 않는다.
  4. **6.4 2단계: 대체된 컨테이너 화면의 F8 편집기**: `EditorBackend.Host`(onClose, exitEditor, switchEditor, screen)를 두고 UiScreen·UiContainerScreen 이 구현한다.
     편집 중에는 바닐라 슬롯·아이템·툴팁을 그리지 않고, 입력은 편집기로, Esc 는 편집기를 끝낸다. 나가면 문서를 다시 잇고 슬롯을 다시 놓는다. 테스트: 계획 6.4 의 2단계.
  5. **2.3 2단계: 꾸미기 모드 `vanilla-slots="true" vanilla-input="true"`**: 자기 입력이 있는 컨테이너 화면(마법 부여대·석재 절단기·베틀·상인·제작기·모루)도 대체하되 입력과 앞쪽
     그리기는 원래 화면이 하고 문서는 배경과 꾸밈만 한다(계획 2.3 의 2단계 그대로). 테스트: 계획 2.3 의 2단계(제작기 칸 끄기, 마법 부여).
  6. **계획 8 의 2단계: 팩 화면의 `interactive="true"` 칸**: 플레이어 인벤토리 칸을 팩 화면·서버 화면에서 누를 수 있게(좌·우 PICKUP, Shift QUICK_MOVE, inventoryMenu 로 보낸다).
     크리에이티브·싱글플레이 일시정지 화면 대체·2x2 제작 칸은 거절(계획 8.6-8.8). 테스트: 팩 화면에서 다이아몬드 칸을 눌러 커서에 들고 다른 칸에 놓는다.
     (2026-12-01 사용자 확인 뒤 더함: 바닐라식 끌어서 나누기 QUICK_CRAFT·더블 클릭 PICKUP_ALL, 158d462. NeoForge 손 확인됨.)
  7. **(2026-12-01 추가, 사용자 요청, 2026-12-01 함) `interactive` 칸의 남은 바닐라 입력**: `AbstractContainerScreen` 의 순서를 그대로 옮긴다. 모두 6 과 같은 조건(`interactiveNow`)에서만.
     - **Q 버리기**: 마우스 아래 칸에 아이템이 있고 `keyDrop` 이면 THROW(버튼 0 = 하나, Ctrl 이면 1 = 스택 전부). `UiScreen.keyPressed` 에서 문서 입력 칸에 글 포커스가 없을 때만
       (글을 치는 중의 Q 는 글자다). 바닐라처럼 든 아이템이 있으면 하지 않는다.
     - **숫자키·왼손 키 바꾸기**: 든 아이템이 없고 마우스 아래 칸이 있으면 `keyHotbarSlots[i]` → SWAP(버튼 i), `keySwapOffhand` → SWAP(버튼 40).
       마우스 단추에 묶인 같은 키(`checkHotbarMouseClicked`)도. 팩 화면의 다른 키 처리(문서 `<shortcut>`, keydown 리스너)보다 뒤, 스크립트가 keydown 을 취소하면 하지 않는다.
     - **바깥에 버리기**: 아이템을 들고 "바깥"을 누르면 slot -999 PICKUP(왼쪽 = 스택, 오른쪽 = 하나). 바깥(D34, 정함): `container-area="true"` 가 있으면 그 사각형 밖,
       없으면 상호작용 요소가 받지 않은 누름.
     - **하지 않는 것**: 가운데 단추 CLONE 은 크리에이티브 전용이고 크리에이티브는 칸을 막으므로(계획 8.8) 넣지 않는다.
     - 테스트: GT `InventoryWidgets` 에 Q(하나·Ctrl 스택), 숫자키 1 SWAP, F SWAP, 바깥 누르기(서버 인벤토리·떨어진 아이템 엔티티로 확인), 글 입력 칸 포커스 중 Q 는 글자. 위키 영·한.
  - 릴리스: F10e 와 F10f 뒤 beta.5(정함). 각 항목은 끝날 때마다 develop 에 넣을 수 있게 커밋을 나눈다.
- 릴리스(정함, 2026-11-30, 사용자: 두 단계씩): F10a+b 뒤 1.0.0-beta.3, F10c+d 뒤 beta.4, F10e+f 뒤 beta.5. F10e·F10f 는 각자 계획 문서를 먼저 고친다.
- 정함(2026-11-30, 사용자): D17 `reducedMotion` 은 `[screens]` 섹션. shader-plan S1(`effect()` 하나, 표현력이 기준)·S2(허용한 서버만)·S3(`shader(경로, 값…)` 인자 → `uniform` 선언 순서. `@property` 를 F10c 에 더해 선행으로).
- F10e 의 선택 항목(계획 8 의 2단계, 2.3/6.4 꾸미기 모드)도 한다(2026-11-30, 사용자). 열린 결정 없음.

## 6. 크기 어림

| 단계 | 묶음 수 | 대략 |
|---|---|---|
| F0 | 1 | 문서 |
| F1 | 1 | S |
| F2 | 6 + 7 | 컨테이너 M~L, core 대부분 S |
| F3 | 16 | 계획 7절 L 하나, 나머지 S~M |
| F4 | 8 | M |
| F5 | 10 | S~M |
| F6 | 3 | S |
| F7 | 5 | 가장 크다(계획 12-4~12-7) |
| F8 | 3 | M |
| F9 | 12 | S |
| F10 | — | 릴리스 뒤 |

## 7. R1 관문(첫 GitHub 릴리스 전)

F0~F8 이 모두 들어가고, F9 는 들어간 만큼 code-issues 에 적는다. 그 뒤 다음을 한 번에 한다.
1. 전체 GameTest(약 8분).
2. 전용 서버 스모크 `./gradlew :fabric:runServerSmoke :neoforge:runServerSmoke`(두 로더의 전용 서버 시작, `server-ui/` 번들 만들기, `/serverui` 등록, 로그 검사. 2026-11-22 추가). 클라이언트가 붙는 서버 확인은 전체 GameTest 의 `DedicatedServer` 가 한다. NeoForge 실행 확인(NeoSmoke): 계획 9.8(`Foreground`, `Opening` 취소, 화면 층, 4.1 슬롯 검사, 5.13 access transformer)과 F3h 의 configuration 끊김.
3. 빌드한 jar 를 개발 환경 밖 깨끗한 인스턴스(Fabric, NeoForge)에서 실행(0.1).
4. 손 확인: 실제 IME(계획 4.4), 내레이터 소리(4.7), 두 로더의 JEI(5.14), 미디어 일시 정지(8.7-8 은 F10 이므로 지금 동작을 위키에 적은 대로인지).
5. 위키를 `.wiki.git` 에 밀어 넣는 것은 사용자가 확인한 뒤.

## 8. 빠진 것이 없는지

code-issues 의 항목은 모두 5절 어딘가에 한 번 나온다. 계획 몫(2.4, 8.1-15, 8.1-16, 8.3-13, 8.3-14, 8.5-1~3, 8.5-6, 8.5-7, 8.5-11, 8.5-13~46, 8.6-16, 8.6-17, `5-f8-container`, `7-container-comments`)은 계획 절과 함께 F2a·F4·F7·F8·F10 에 넣었다.
- 2026-11-20 확인: 점검한 154건의 번호·이름표와 8.5-14~46 을 5절에서 찾아 빠진 것이 0건이었다.
- code-issues 에 항목을 더하면 5절의 한 단계에도 넣고, 이 확인을 다시 한다.

## 9. 진행 기록

| 날짜 | 단계·묶음 | 커밋 | 메모 |
|---|---|---|---|
| 2026-11-20 | 계획 | — | 이 문서 |
| 2026-11-20 | 4절 | — | D1~D29 모두 추천안으로 정함 |
| 2026-11-20 | F0 | 0441ec5 | code-issues 바로잡기·이름표·결정, 계획 6.2 순서, 계획 12절 6.1 이동 |
| 2026-11-20 | F1a | 122c0e9 | 0.1. 옛 jar 두 개에 api 클래스 0개, 새 jar 에 Fabric `META-INF/jars/api-*.jar`, NeoForge 26개. 없는 클래스를 넣어 검사가 실패하는 것도 확인 |
| 2026-11-20 | F2a-a1 | 2394bc2 | 계획 4.1 1단계. 새 GT `ContainerPlacement`: 고치기 전 좌클릭이 흙을 5→4 로 버림, 고친 뒤 통과. GT `ScreenReplace` 통과. 처음 `ScreenReplace` 실행은 병렬 Gradle 부하 속에서 Fabric GameTest 시작 단계에서 멈춰(우리 코드 밖) 다시 돌림 |
| 2026-11-20 | F2b | 4419c0b..1def819 (17커밋) | b1~b6 을 작업 폴더별 에이전트가 고치고 리뷰 세 번(같은 함수의 새 문제가 계속 나와 세 번째에서 멈춤). b4·b5 는 `UiExpander` 를 같이 고쳐 하나로 합침. 마지막 리뷰가 찾은 slot 버그는 직접 고침(1def819). 남은 것은 code-issues 8.9. D2 를 바꿈(4절). `:core:test` 의 실패 1개(`ScriptHostThreadingTest`)는 30ba303 에서도 같아 8.9-7 로 적음 |
| 2026-11-20 | F2a-a2 | bf78724 | 계획 2.0+2.1. GT `ScreenReplace` 에 크리에이티브 시나리오(직접 `intercept`, E 세 번과 리스너 수, `class:` 크리에이티브, 서바이벌 복귀) 통과. NeoForge `Opening` 취소는 R1 관문에서 실행 확인 |
| 2026-11-20 | F2a-a3 | c0a33f0 | 계획 5.1 + `McGfx` blur try/catch. GT `ScreenReplace` 새 시나리오(1024x768, 배율 3, 책 열림, 기본 blur): 고치기 전 "Can only blur once per frame" 으로 튕김, 고친 뒤 통과. 좁은 창의 첫 Esc 는 책을 닫는다(바닐라) |
| 2026-11-20 | F2a-a4 | 8359f1b | 계획 5.7. `ContainerWidgets.GridCells` 하나를 위젯과 `slotPositions` 가 함께 씀. GT `ContainerPlacement` 의 `gridLimits` 통과(고치기 전 판은 렌더 스레드가 멈추므로 돌리지 않음) |
| 2026-11-20 | F2a-a5 | fd0f4a9 | 계획 2.3 1단계 + 2.4. GT `ScreenReplace`: 바닐라 화면 21개 분류(말 화면 오버로드 포함), 마법 부여대·독서대가 바닐라로 남음 |
| 2026-11-20 | F2a-a6 | d3373b1 | 계획 4.1 나머지 + 5.9 간단한 검사 + 5.0 `guiArea()`. GT `ContainerPlacement` 의 `guiArea`(패널 여백, 숨긴 영역, 1대1 띠): 고치기 전 원점이 열이 아님. GT `ScreenReplace` 통과 |
| 2026-11-20 | F2b-b7 | bb302ed | 8.5-5 + 8.5-9. GT `UiPacks` 의 핫리로드에 자식 화면 왕복 추가: 고치기 전 시간 초과. `ErrorOverlay` 통과. **F2 끝** |
| 2026-11-20 | F3 | 9d96113..86b5b9a | a·d·g·h1·h2·i·j1/j2 는 에이전트(작업 폴더, 리뷰 → 고치기 한 번 → 마지막 리뷰), b·c·e·f·i1 은 직접, h3·j3 은 에이전트. 마지막 리뷰의 남은 버그 중 d(제어 문자 우회, style 바인딩의 `;`), g(채팅·명령 한도가 바닐라 킥 아래로), h2(설정 단계로 되돌릴 때 동의가 지워짐), j(모듈 이름 한 번 읽기)는 직접 고침. 남은 것은 code-issues 8.10. 8.1-14 는 계획대로 F4. GameTest 를 병렬 빌드와 같이 돌리다 Fabric GameTest 시작이 또 멈춤(우리 코드 밖, 메모리에 적음) |
| 2026-11-20 | F3 확인 | — | `:core:test`·`:script-graal:test` 통과. 전체 GameTest(8분): `MediaClientGameTest` 하나만 캐시 파일 공유 위반으로 실패, 혼자 다시 돌려 통과(code-issues 8.10-10). 나머지 모두 통과 |
| 2026-11-21 | F4 | 514781c..59e8e89, 마지막 고침 66b66db..a0cb13b | a~h 를 에이전트가 본 작업 폴더에서 차례로 만들고(묶음마다 리뷰 → 고치기 한 번 → 마지막 리뷰). 마지막 리뷰의 남은 것 중 e(HUD 가 연 화면에서 다른 곳에서 누른 버튼의 떼기·누르던 키의 자동 반복이 사용자 입력으로 셈, 연 화면이 다시 연 화면의 테스트), c(부모 있는 `resume` 테스트가 `ContainerGuard` 때문에 고치기 없이도 통과), f(`restoreSlots` 가 쓰기 전에 원래 자리를 지움)는 직접 고침. 계획 2.3 의 마법 부여대 시험은 2단계와 함께. 남은 것은 code-issues 8.11 |
| 2026-11-21 | F4 확인 | — | `:core:test`·`:script-graal:test` 통과, 전체 GameTest(9분 19초) 모두 통과 |
| 2026-11-21 | F4 더함(D30) | 6f662bd..4399500 | 사용자 결정 D30: HUD 마우스 키(`HudInput`, Fabric `MouseHandlerMixin`, NeoForge `RegisterKeyMappingsEvent`·`InputEvent.MouseButton.Pre`·`onScroll` 믹스인). 리뷰 8건 중 고친 것: Alt+Tab 뒤 다시 잡기, 키를 떼면 드롭다운·popover·포커스 정리, 지나간 누름이 아래 문서에 활성화를 주지 않음(`mousePressedLayered`), NeoForge 휠을 `onScroll` 처음에서. 마지막 리뷰의 남은 것(바쁜 위 HUD 가 누름을 삼킴, 줄 선 누름의 버튼 표시가 늦게 붙음)은 직접 고침(4399500). GT `HudInput` 통과. NeoForge 는 스모크만(R1) |
| 2026-11-21 | F5 | 6d5eb9e..dbe83be | a~j 열 묶음을 에이전트가 차례로 만들고(묶음마다 리뷰 → 고치기 한 번 → 마지막 리뷰), 마지막 리뷰의 남은 것은 고치기 두 번을 더 돌림: a(조각 주소를 조각 팩에서도 풀기, 그다음 서버 팩이 매개변수로 로컬 조각 팩 권한을 빌리는 구멍을 막아 조각이 직접 쓴 주소만), c(가상 `<list>` 스크롤 뒤 예산 재시도 테스트), e(상태 규칙이 레이아웃 애니메이션을 멈추거나 바꿀 때 재배치), h(누수 감시가 우리 파이프라인만 세기, NeoForge modifier 복사본은 새 복사본만 닫기), i(소리 칸 테스트 경쟁). 끝난 `animate()` 끝 값을 상태 규칙 아래 층에 두던 5f816b3·dd86b3e 는 리뷰마다 새 문제가 나와 직접 되돌림(dbe83be): 끝 값은 다시 인라인에 확정(웹 `commitStyles` 와 같음)하고 값이 바뀌었으면 `:hover` 를 이김, 지금 값에서 끝나면 적지 않음. 남은 것은 code-issues 8.12 |
| 2026-11-22 | F6 | 87d5bba..bd88275, 마지막 고침 1170bb3 | a(8.6-1·13), b(8.6-2·4·15), c(8.6-5) 세 묶음을 에이전트가 본 작업 폴더에서 차례로 만들고(묶음마다 리뷰 → 고치기 한 번 → 마지막 리뷰). 리뷰로 고친 것: 섞인 줄바꿈에서 옮긴 줄도 제 줄 끝(LCS 줄 맞추기), 코드 창이 물은 뒤 또 바뀌면 다시 묻기, 실패한 문서 편집이 스타일시트 다시 실행을 지우지 않기, 새 임시 저장 이름은 늘 `~` 로 시작(대소문자를 가리지 않는 파일 시스템에서 다른 id 의 예전 파일을 읽던 것). 마지막 리뷰의 남은 것(깨진 XML 을 불러온 코드 창이 되돌린 파일을 안 따름, `isDirty` 가 매 프레임 줄 맞추기, 깨진 XML 되돌리기의 낡은 다시 실행 표시)은 직접 고침(1170bb3). PC 포맷 뒤 Gradle 캐시는 `E:\dev\.gradle`. 남은 것은 code-issues 8.13 |
| 2026-11-22 | F7 | c5132c5..f97156b, 마지막 고침 1136a73, 문서 befffe5 | a, b1~b3, c1~c5, d1·d2, e 12묶음을 에이전트가 본 작업 폴더에서 차례로 만들고 묶음마다 리뷰 → 고치기 → 마지막 리뷰. 마지막 리뷰에 남은 다섯 묶음(b2·c2·c3·c4·c5)은 고치기를 한 번 더 돌렸다: `<mod-widgets>` 가 놓은 호스트 쌍둥이를 문서가 그리고 받기(대화상자·popover 덮개 위, 조상의 잘라내기·변환·불투명도), `vanilla-input` 에서 원래 화면이 누름을 받으면 문서 포커스 풀기, `::before`/`::after` 로만 칠하는 덮개, 조합창·누름 대상 테스트. 그 마지막 리뷰의 남은 것(놓인 쌍둥이 입력 칸에 호스트 포커스, 지난 프레임에만 놓인 외래 위젯 누름, `UiScreen` 외래 위젯 누름의 blur, 공백뿐인 content)은 직접 고침(1136a73, GT `placedTwinEditTakesText`). 쌍둥이 휠 지적은 바닐라가 원래 자식에 휠을 주지 않아 받지 않았다. 남은 것은 code-issues 8.14 |
| 2026-11-22 | F8 | a1bd18d..1996823, 문서 1a61c62, 리뷰 작은 것 3c5ba30·35907f9 | a1(8.3-5 D9 `checked` HTML 식 한 함수 `UiNode.flagValue`, `3.1-readonly` 편집 막기), a2(TagSpecs·XSD 한 커밋: `container-area`, `numbering`, `required`, `readonly`, D10 대소문자 lint, D25 `class:` 안내), b1(계획 8 1단계: 공용 칸 해석기 `SlotCells`·`ContainerWidgets.cells`, `numbering="inventory"`, 대체 밖의 실제 스택·툴팁·빈 칸 아이콘, GT `InventoryWidgets`), b2(8.5-44 `<player-model>` 정면·scale 상한·이동과 같은 비율 확대 따르기, `use="vanilla"` 마우스, 10.3 데모·주석, 8.5-17 javadoc), c(계획 10.1·10.2·8.12 위키) 다섯 묶음을 차례로 만들고 묶음마다 리뷰 → 고치기 → 마지막 리뷰, a1·a2 는 고치기를 한 번 더. 리뷰로 고친 것: 한 방향 바인딩 참거짓, 핫리로드 때 메뉴를 먼저 bind, 화면보다 큰 모델 그리지 않기, `enabled`·`visible` 읽기를 lint·XSD 와 맞춤. 마지막 리뷰의 작은 것(테스트가 남긴 아이템, `<item-slot>` 툴팁 범위, 든 아이템 툴팁, 빈 상자 경고, 오류 패널 아래 시선, `class.` 형식, 위키 세 곳)은 작은 워크플로로 고침. 남은 것은 code-issues 8.15 |
| 2026-11-22 | F9 | c51001e..88601b4, 마지막 고침 b8f9243, 문서 e3dd001 | a~l 열두 묶음을 영역 다섯 무리(스크립트 호스트 a·b, HUD c·g, 서버 동기화 d·e·f·l, 미디어 h·j·k, VS Code i)로 에이전트가 본 작업 폴더에서 차례로 만들고 무리마다 리뷰 → 고치기 → 마지막 리뷰, 서버 동기화는 고치기를 한 번 더. 리뷰로 고친 것: 렌더 작업 기한이 감시 시간(300 ms) 안에 들게 30 ms 만 더 기다리기, 닫을 때 리스너 지움 시험, NeoForge 바닐라 레이어 id 를 못 읽으면 경고, 대기 열기 목록이 차면 서버에 닫힘 알림, `server-ui/` 의 팩은 통째로 두고 폴더·zip 은 로컬과 같은 규칙(폴더가 올바른 팩일 때만 이김, zip 이 팩이 아니면 폴더를 되돌림), 발행에서 대소문자 중복·zip 이 차지한 이름 거절, 영상 실패 셈은 실제 재생이 있어야 0 으로, 게임 브리지가 큐 상한보다 긴 응답 하나를 보냄. 마지막 리뷰의 남은 것(zip 이 팩이 아닌데 폴더로의 발행을 거절)은 직접 고침(b8f9243). d·l 은 전용 서버 손 확인(R1). 남은 것은 code-issues 8.16 |
| 2026-11-22 | R1 일부 | f3dcaa5·5f80311 | 전체 GameTest(12분 23초) 통과, `:core:test`·`:script-graal:test` 통과. 전용 서버 자동 확인 둘을 더함: `runServerSmoke`(두 로더, 서버만)와 GT `DedicatedServer`(클라이언트가 네트워크로 접속, F9d·F9e·F9l). 깨끗한 인스턴스(0.1): `build` 로 만든 배포 jar 를 개발 환경 밖의 Fabric 서버(공식 server launcher, loader 0.20.1, Fabric API 0.165.2)와 NeoForge 서버(공식 설치기 26.3.0.101)에 넣어 실행 → 두 로더 모두 jar 안의 jar 가 풀리고, 번들 만들기·`/serverui` 등록·정상 종료, 예외 없음. 클라이언트는 Prism 인스턴스 두 개(`BetterUIUX-Clean-Fabric`, `BetterUIUX-Clean-NeoForge`)를 만들어 두었고 사용자가 실행해 확인한다 |
| 2026-11-28 | R1 깨끗한 인스턴스(Fabric 클라이언트) | 14aaf5b·5678f80·08e4356 | Prism 인스턴스(배포 jar + `script-graal` 묶음 jar)에서 사용자가 확인: 시작·설정 화면·싱글플레이·api_demo·HUD(`[hud] ids = "better_uiux:vanilla/hud"`)·왼쪽 Alt 마우스 동작. 찾아 고친 것: 런타임이 없을 때 스택 트레이스 경고(한 줄로), 하위 화면에서 돌아오면 스크립트 문서의 `onInit` 이 다시 돌아 요소가 겹침(스크립트 문서는 새로 읽음, GT `ApiDemo` 8→16 재현). 옵션 화면 버튼이 약 250ms 늦게 보임: 해석 모드 GraalJS 의 load+onInit(첫 스크립트 화면 337ms, 나머지 300ms 아래). JIT 는 모드가 켤 수 없다(보통 JDK 는 `Interpreted`; JDK 25 + Graal 컴파일러 25.5 jar 는 VM 설정 불일치로 실패, JDK 27 은 EnableJVMCI 없음; GraalVM JDK 는 미확인). 남은 것: NeoForge 클라이언트 인스턴스, 모드 아이콘 없음(ModMenu 경고), HUD 기본값이 비어 있음 |
| 2026-11-28 | R1 깨끗한 인스턴스 고침과 다시 확인 | 1b3e9db..faed33f, 아이콘 74373f1 | 깨끗한 인스턴스에서 찾은 것을 고침: 첫 프레임 전에 onInit 기다리기(`[scripting] initWaitMillis`, 깜빡임), 예열에서 DOM 길 돌리기(새 화면 207→16ms), `screen.vanilla()` 가 구성 기준을 정함(월드 목록 경쟁), 첫 onInit 1.5초 한도, 묶음 jar 에 GraalJS 만(NeoForge 패키지 충돌), 대체한 채팅의 자동 완성 그리기(그리기 소유 경로 거절), 목록 화면 줄의 hover(`.list-scroll` 이 마우스를 가로챔). 사용자 확인(Fabric): hover·채팅 자동 완성. 정함: HUD 기본값은 비워 둔다(사용자, 바닐라에 더할 HUD 없음). 모드 아이콘(32x32 픽셀, `art/icon`)을 두 로더와 묶음 jar 에. 전체 확인: `:core:test`·`:script-graal:test` 통과, 전체 GameTest(12분 29초) 통과, `runServerSmoke` 두 로더 통과. 남은 것: NeoForge 클라이언트 인스턴스 다시 확인 |
| 2026-11-28 | R1 NeoForge 클라이언트와 손 확인 일부 | (문서만) | 최신 jar(아이콘·hover·채팅·묶음 jar 고침 포함)로 NeoForge Prism 인스턴스를 사용자가 확인, 로그에 오류·경고 없음(예열 3336ms, 서버 동기화 인사 정상). 손 확인: 실제 IME 위치(4.4)·내레이터 소리(4.7) 정상(사용자). 남은 것: 두 로더의 JEI(5.14), 미디어 일시 정지, 위키 push |
| 2026-11-28 | R1 손 확인 나머지와 고침 | 125f948·e402973·64970c2 | 사용자 확인: JEI 정상(NeoForge), 미디어는 ESC 로 화면을 닫으면 멈춤(위키대로). 찾아 고친 것: NeoForge 대체 채팅이 Enter 뒤에 닫히지 않음(NeoForge 패치가 "지금 화면이 나일 때만" 닫음, 대체 화면이 대신 닫음), 대체 화면에서 Tab 반응 없음(문서가 안 쓴 Tab·화살표·Enter·Space 를 원래 화면으로, `vanilla-focused`/`vanilla-editing` 으로 포커스 모양), 문서의 Tab 포커스를 스크롤이 따라가지 않음(`<scroll>`/`<list>` 가 밀어 보이게), NeoForge 모드 목록 줄 아이콘 없음(`iconFile`). GT `ScreenReplace` 에 Tab 확인(포커스·목록 스크롤·강조 하나), 단위 `tabScrollsTheFocusedButtonIntoView`. 전체 GameTest 통과, 새 jar 를 두 Prism 인스턴스에. 남은 것: NeoForge 에서 채팅 Enter·Tab·목록 아이콘 다시 확인, 위키 push |
| 2026-11-28 | R1 NeoForge 다시 확인 | (문서만) | 사용자 확인(NeoForge): 모드 목록 줄 아이콘, 대체 채팅 Enter 뒤 닫힘, 대체 옵션 화면 Tab 이동·목록 스크롤·Enter 누르기 정상. R1 의 손 확인과 깨끗한 인스턴스 확인이 모두 끝남. 남은 것: 위키 `.wiki.git` push(사용자 확인 뒤) |
| 2026-11-29 | 1.0.0-beta 릴리스 준비 | (이 커밋) | 버전 1.0.0-beta. 깨끗한 인스턴스 뒤 더한 것: api_demo 미디어(싱크 영상·Aurea Carmina), 반복 토글 고침, 배속(음높이 유지 WSOLA). 전체 GameTest·단위·서버 스모크 통과. 릴리스 파일 이름 better-uiux-<로더>-<버전>.jar 로 위키 맞춤. develop→main 병합 뒤 태그 v1.0.0-beta, 사전 릴리스, 위키 push |
| 2026-11-30 | 1.0.0-beta.2 릴리스 | (이 커밋) | 닫힘 애니메이션·slide_menu 팩·vanilla-place="element"·head: 이미지·애니메이션 시간 고침. 전체 GameTest: 첫 실행에서 ContainerPlacement 의 diamondInChest0(서버 메뉴 동기화 대기) 한 번 실패, 단독 실행과 전체 재실행은 통과(타이밍 흔들림으로 봄). 단위·서버 스모크 통과 |
| 2026-11-30 | F10a 미디어 소리 | (이 커밋) | 8.7-6 열기 실행기 두 스레드·취소된 스트림은 열지 않거나 실행기에서 닫음, 8.7-5 해독기를 연 순간의 시계 위치로 탐색하고 탐색에 걸린 만큼 버림, 8.7-8 게임이 그 범주를 멈춘 동안 시계를 세우고(재생 상태 유지) 볼륨을 채널에 바로 넣음. 테스트: 단위 `suspendedClockHoldsItsPositionButStaysPlaying`, GT `Media` 의 `seekStormKeepsDecodersBounded`(탐색 40번 뒤 해독기 1개)·`gamePauseHoldsTheCategory`·`loopToggleOnLongTrack`(3초짜리는 엔진이 미리 채우며 끝까지 읽어 반복을 켤 때 한 번 다시 만든다). 전체 GameTest 통과. 위키 영상·소리(일시 정지 규칙) |
| 2026-11-30 | F10b 설정·메시지·확장 | (이 커밋) | `4-apply-timing`(설정 저장·`/uiux packs reload` 에서 브리지·linkedPacks·types 다시 평가, `/uiux bridge` 로 연 브리지는 off 일 때만 닫힘), `5-ffmpeg-log`(로그 58줄·서버 번들 경고 영어, 서버 스모크 검사 맞춤), `5-link-timeout`(우리 확인 창일 때만 전 화면으로), `5-unlink`(팩 목록에 linked, 연결 풀기는 연결된 팩에서 고름), `5-vscode-l10n`(`vscode.l10n`, 한국어 묶음 55개), 8.6-10(`npm run types` 를 cmd.exe 에 `.\gradlew.bat`). 함께: F10a 의 반복 끄기는 끈 스트림을 시계 끝에서 늘 멈춘다(짧은 소리는 끄기 전에 다음 회차를 미리 채움), 위키의 낡은 `playbackRate` 없음 문구. 테스트: GT `Editor` `bridgeFollowsConfigChanges`·`linkTimeoutReturnsToThePreviousScreen`, 전체 GameTest·서버 스모크·VS Code 시험 통과(script-graal 단위 시험 두 개가 부하 중 300ms 한도로 한 번 실패, 혼자 다시 돌리면 통과) |
| 2026-11-30 | 1.0.0-beta.3 릴리스 | (이 커밋) | F10a(미디어 소리)·F10b(설정·메시지·확장)·순수 Java 해독기 파일 바이트 공유(영상을 많이 복제하면 OOM, 사용자 보고). 전체 GameTest(F10b 끝), Media GT·core 단위·서버 스모크(OOM 고침 뒤) 통과. 스크립트 애드온은 그대로 1.0.0-beta |
| 2026-11-30 | F10v 영상 해독 | df2b3d8 | 그린 크기로 해독(160~960 단계, 커지면 바로·작아지면 2초 뒤 다시 열기), 해독 자리는 재생 중 → 넓은 순으로 상한까지, 나머지와 자리를 기다리는 영상은 첫 프레임 한 장(따로 스레드 하나), 상한은 코어 절반(3~8)·`[media] maxVideos`(설정 저장·packs reload 에서 다시 읽음). 고침 중 찾은 것: `frame()` 이 자리 허락 없이 해독 스레드를 열던 길. 테스트: GT `Media` 의 `decodesAtTheDrawnSize`(40px 영상 160, 큰 영상 960, 배율 4)·`slotsGoToPlayingLargeVideos`(상한 2, 영상 6개 모두 그림, 큰 영상이 자리). 전체 GameTest 통과. 위키 영상·소리·설정·알려진 한계 |
| 2026-11-30 | F10c CSS·UIML | dcdb8d0, 2b7f43a, a71d9ee, 513059b, d4dc336(PR #12) | ① 미디어 범위 형식(값이 앞, 양쪽 범위), % 와 다른 단위를 섞은 calc, em 은 그 요소의 font-size, `[screens] reducedMotion`(D17), 핫리로드가 문서가 읽은 다른 팩 폴더도 감시(8.3-9). ② `<screen title>`(화면 제목·내레이터), `<hud use>`(blur 빼고), 비모달 dialog 는 어둡게 하지 않음(D16), overflow: clip, break-spaces, border-style: double(3px 이상 두 줄), background-repeat: space/round, fit-content(), text-shadow 오프셋·색, 경고만(display inline 등, overflow scroll/auto, keep-all, min-content, text-shadow 흐림). ③ `@property`(타입별 계산·무효 값은 초기값·inherits false, 전환·키프레임으로 움직이고 그 변수를 쓰는 속성을 프레임마다 다시 풂, 레이아웃 속성은 다시 배치, 움직이는 상속 값을 자식이 따름). ④ 반투명 아이템: 믹스인 3개(두 로더)가 GuiItemRenderState 에 불투명도를 적고 아틀라스 조각을 미리 곱한 색으로 붙임, 개수·막대·쿨다운도. 문서 아이템·위젯 칸·바닐라 슬롯이 패널과 함께 흐려지고 0 일 때만 숨김. 큰 아이템(OversizedItemRenderer)은 불투명. 테스트: core `F10cCssTest`·`F10cPaintTest`·`PropertyRuleTest`, GT `Css3Visual`(0.5·0.25 아이템 픽셀이 바탕과 섞임)·`ScreenCloseAnim`(페이드 인 중 슬롯 제자리·흐림). 위키 UICSS·설정·내장 태그·UIML·UI 팩·알려진 한계(영·한) |
| 2026-11-30 | F10d Java API·서버 | 431ab25 | `ServerSync.open` 의 params 를 `{params.키}`(넘기지 않은 키는 빈 값)·스크립트 `screen.params`(D26), 받는 중 미룬 열기도 params 를 든다. `UiApi.onDocumentClosed`(화면이 닫히거나 바뀜, 핫리로드의 옛 문서, HUD 다시 읽기·끄기). 모드 키의 언어 대체: 키의 모드 `assets/<모드id>/lang`(지금 언어 → en_us), 첫 마디·둘째 마디. 낱개 화면 발행이 `packs:` 같은 다른 참조를 건너뜀(2.6-collect-refs). `/serverui reload`(발행 권한, D27): server-ui·공유 팩·[server] 설정을 다시 읽고 접속 중인 클라이언트에 새 목록. 테스트: core `ModLangFallbackTest`, GT `DedicatedServer`(params·닫힘 훅·reload·다른 팩 참조 발행), 두 로더 서버 스모크. 위키 Java API·서버 동기화·UIML·스크립트 모듈(영·한), VS Code 기준 타입 |
| 2026-11-30 | 1.0.0-beta.4 릴리스 | dd4425d(main a2beab4) | F10v(영상 해독)·F10c(CSS·UIML, @property, 반투명 아이템)·F10d(Java API·서버). 전체 GameTest(F10d 끝), 전용 서버 GT, 두 로더 서버 스모크, core 단위 통과. NeoForge 반투명 아이템·컨테이너 페이드 손 확인(사용자). 스크립트 애드온은 그대로 1.0.0-beta |
| 2026-11-30 | F10g 사용자 요청 | e394523, 92922d3, 6142a66, d298c65, 26f816d | ④ `{container.name}`·`{container.customName}`·`{menu.title}`. ② 요소 패널의 미디어 켬/끔을 체크 칸으로, 태그 기본값(영상은 켜짐)을 보임(D31=a). ⑤ 에디터 Shift 비율 유지 크기 조절(손잡이 위 Shift 는 선택 추가보다 크기 조절). ① 컨트롤 바: 스피커 옆 볼륨 게이지(올리면 펼침, 끌기·휠·↑↓), 영상 전체 화면(문서 맨 위, 비율 유지, 그 크기로 해독, Esc 는 전체 화면만, `fullscreenchange`). ③ `items="{바인딩}"` 칸(D32): 목록 원소 null·id·맵·ItemStack, 바닐라처럼 그림, `slotclick`/`SLOT_CLICK`, 게임 인벤토리는 그대로. 테스트: core `EditorWidgetsTest`·`GeometryAspectTest`·`MediaControlsTest`, GT `ContainerPlacement`·`ScreenCloseAnim`·`Media`(전체 화면 해독 크기·Esc)·`InventoryWidgets`(데이터 칸). 위키(영·한) |
| 2026-12-01 | F10h XML 도구 호환 | (이 커밋) | VS Code 가 `.uiml` 을 언어 `uiml` 로 연다(XML 색칠 + 인라인 script 는 JS, style 은 UICSS). 잘 짜임 검사는 `uimlXml.check`(게임과 같은 규칙: 인라인 script·style 본문, test·each·key 의 `<`·`&` 를 받는다), `uimlXml.strictify` 와 코드 작업·명령 "XML 도구가 받는 꼴로"(파일·작업 영역, 엔티티·주석이 있는 본문은 글자만 엔티티로). 설정 `betterUiux.uimlAsXml`. 게임 쪽: 인라인 본문의 `]]>` 도 받는다. 같은 사례 표 `core/src/test/resources/uiml-xml-cases.json` 을 core `UiParserXmlCasesTest` 와 vscode 단위 시험이 함께 쓴다. 테스트: core 전체, vscode `npm test`(단위 21, 확장 F10h 4개 포함 전체 통과). XSD 머리말·위키(VS Code 확장, UIML 참조, 영·한) |
| 2026-12-01 | F10e 구조·미래 대비 | 5a95e25, 9c491cf, b6da539, 89294fc, d1d0cb4, 450780c | 1 final 필드 쓰기: Fabric access widener·NeoForge access transformer(Slot x·y, imageWidth·imageHeight). 2 스크립트는 화면이 붙을 때(added·init) 붙인다. 3 `UiContainerScreen.extraAreas()`(레시피 뷰어 제외 영역). 4 대체된 컨테이너 화면의 F8 제자리 편집기(`EditorBackend.Host`, 나가면 같은 상자로). 5 꾸미기 모드 `vanilla-slots="true" vanilla-input="true"`(자기 입력이 있는 화면도 대체, 입력·앞쪽 그리기는 원래 화면). 6 팩 화면의 `interactive="true"` 칸(좌·우 PICKUP, Shift QUICK_MOVE, 규칙 C·크리에이티브·일시정지·제작 칸 거절, 든 아이템·강조). 테스트: 전체 GameTest, core 단위, 두 로더 서버 스모크. 위키(영·한) |
| 2026-12-01 | F10e-7 남은 바닐라 입력 | (이 커밋) | `interactive` 칸 위 Q(하나)·Ctrl+Q(스택) THROW, 빈손일 때 단축바 키·왼손 키 SWAP(마우스 단추에 묶은 키도), 든 채 바깥 누르기 slot -999 PICKUP(D34: 보이는 `container-area` 합 밖, 없으면 뿌리 말고 맞는 요소가 없는 빈 곳. 실제로는 "받는 요소 없음" 대신 "맞는 요소 없음"으로 좁혀 칸 사이·패널 위에서 버리지 않는다). 키는 문서가 쓰지 않고 keydown 이 취소되지 않았을 때, 바깥 버리기는 pointerdown 이 취소되지 않았을 때만(`UiDocument.keyDefaultRan`·`pressDefaultRan`·`emptyAt`). 테스트: GT `InventoryWidgets`(Q, Ctrl+Q 는 26.3 의 SDL 수정키로 직접, 숫자키 3, F, 칸 사이는 버리지 않음, 빈 곳 오른쪽·왼쪽). `container-area` 쪽 바깥 판정은 GT 없음. 위키 영·한 |
| 2026-12-01 | F10f 팩 GLSL 셰이더 | (브랜치 feat/f10f-shader-proto) | docs/shader-plan.md 0~5단계. CSS `background-image: shader("파일.fsh", 인자…)`·`image-shader`(uniform 선언 순서의 인자, 둥근 모서리, 보간, `@property`), 모드 `ShaderSource` 로 컴파일·값 블록·`executeDraw` 믹스인·GPU 타임스탬프로 조절하는 반복 상한, AGPL 애드온 `shader-glsl`(glsl-transformer 2.0.2: 반복 분류·상한 넣기·uniform 목록, 예제 팩 `better_uiux_shader:shader_demo`, 묶음 jar·LICENSE·NOTICE), `[shaders] enabled`·`serverShaders`, 서버 번들 거르기(`ShaderBundleFilter`), 증명 못 한 반복의 서버 셰이더는 처음 그릴 때 서버마다 동의(`ShaderConsent`, 프로토콜 그대로), 게임 안 코드 편집기·VS Code GLSL. 테스트: core·애드온·vscode 단위, GT `ShaderProto`·`DedicatedServer`, NeoForge 손 확인(예제 9 개). 위키 Shaders 영·한 |

### F11. beta.5 뒤(2026-12-02)
- 계획: [f11-plan.md](f11-plan.md). 사용자 요청 다섯 가지(위키 미리보기 이미지, slide_menu 설정 버튼, `slotclick` 의 든 아이템·누른 칸 조작, 인게임 텍스트 편집 마우스, CONTRIBUTING)와
  남은 것 정리(code-issues 8.10~8.16 대조, F10 작은 항목 확인, F10f 에서 미룬 것). 정할 것 D35~D40.

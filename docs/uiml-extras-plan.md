# UIML 확장 2차 계획 (uiml-plan.md 의 "범위 밖" 항목)

> 상태: **X1~X12 모두 완료**(2026-11-18). 전체 GameTest 16개 통과(Fabric). [uiml-plan.md](uiml-plan.md) 1~7단계가 끝난 뒤의 후속. 단계마다 커밋하고,
> GameTest 는 바뀐 부분만(`-PgameTests=...`) 돌리고 전체는 마지막에 한 번 돌린다.

## Context

1차 계획에서 범위 밖으로 미룬 것: 새 위젯 묶음, 선언형 단축키, 내레이터, 컴포넌트의 범위 스타일·스크립트, 서버 → 데이터.
코드 상태:
- 내장 위젯은 `BuiltinWidgets`(1,100줄 넘음)의 `Base` 를 상속한다. 팝업(드롭다운)은 `UiWidget.popupOpen/paintPopup/popupPressed` 로 이미 있다(`select`).
- `scroll` 은 레이아웃 엔진이 세로로만 다룬다(`LayoutEngine` 의 `case "scroll"`, `Scroll.scrollY`).
- `<for>` 는 `UiDirectives` 가 항목마다 노드를 만든다(가상 스크롤 없음, 상한 1,000).
- 서버 값은 `ClientSync.bindState` 가 `{server.키}` 를 **글자**로만 묶는다(배열·객체 없음).
- 내레이터 연결 코드는 없다.

## 결정(추천안으로 진행, 바꾸려면 알려 주기)

| # | 질문 | 정한 것 |
|---|---|---|
| E-a | 새 위젯 코드 위치 | 같은 패키지의 새 파일 `MoreWidgets.java`(`BuiltinWidgets.Base` 를 쓴다). `BuiltinWidgets.TAGS/create` 에서 연결 |
| E-b | 토스트 | 선언 태그가 아니라 스크립트 API `document.toast(글자, {type, duration})` + Java `UiDocument.toast` |
| E-c | 범위 스타일 | `<component>` 의 `<style scoped>` 는 선택자 끝에 `:is(.uiux-c-태그, .uiux-c-태그 *)` 를 붙이고, 인스턴스 뿌리에 그 클래스를 단다 |
| E-d | 서버 값 | 서버가 보낸 값이 JSON 배열·객체 글자면 원시 값으로 풀어 `<for each="server.items">` 에 쓸 수 있게 한다(보이는 글자는 예전과 같은 JSON) |

## 단계

| 단계 | 내용 | 규모 | 상태 |
|---|---|---|---|
| X1 | `<shortcut key="ctrl+s" onPress="...">` 선언형 단축키 | S | **완료** |
| X2 | 새 위젯 1: `toggle`(스위치), `number`(± 칸), `icon`(정사각 스프라이트/텍스처/아이템) | M | **완료** |
| X3 | 컴포넌트 `<style scoped>`, 컴포넌트 안 `<script>` | M | **완료** |
| X4 | `<form>`: `name` 값 모으기, `required` 검사(`:invalid`), Enter/`type="submit"`/`type="reset"` | M | **완료** |
| X5 | 가로 `scroll`(`direction="horizontal"`) | M | **완료** |
| X6 | `popover`(요소 옆에 뜨는 상자), `context-menu`(오른쪽 클릭), 토스트 | L | **완료** |
| X7 | `textarea`(여러 줄 입력) | L | **완료** |
| X8 | `color-input`(색 칸 + 팝업 고르개), `keybind`(키 하나 입력) | M | **완료** |
| X9 | 가상 스크롤 `list`(보이는 줄만 만든다) | L | **완료** |
| X10 | 내레이터: 포커스·호버한 요소의 `aria-label`/글자를 마인크래프트 내레이터로 읽는다 | M | **완료** |
| X11 | 서버 값 → 배열·객체(E-d) | S | **완료** |
| X12 | 문서·스키마·에디터 팔레트·데모, 전체 GameTest | M | **완료** |

각 단계 공통: `TagSpecs` 에 태그 설명(작성 검사·스키마), `PropertyModel` 의 속성 행, `widgets.md`/`uiml-reference.md`, 단위 테스트,
인게임으로 확인할 것이 있으면 GameTest(`UimlExtrasClientGameTest`).

## 설계 메모

- **X1 shortcut**: 메타 태그(레이아웃 없음). 문서의 키 처리에서 포커스된 위젯이 키를 쓰지 않았을 때 맞는 `<shortcut>` 의 액션을 부른다.
  `key` 는 `ctrl+s`, `shift+f1`, `escape` 처럼 수정키 + `UiKey` 이름. 글자 입력 중(textfield 포커스)에는 수정키가 있는 것만.
- **X2**: `toggle` 은 checkbox 와 같은 값 모델(`checked`), 모양만 스위치. `number` 는 `value min max step`, ±버튼·휠·↑↓·직접 입력.
  `icon` 은 `src`(image 와 같은 주소 규칙: `sprite:`, 텍스처, `file:`) 또는 `item`, `size`(기본 16), 글자색으로 물들이기(`tint`).
- **X3**(구현): `:is()` 하나로 감싸는 대신 선택자를 두 갈래(`.범위 S`, `첫부분.범위 나머지`)로 바꿨다(`ScopedCss`). XML 에서는 값이 있어야 해서 `scoped="true"`. 범위 클래스는 파일당 하나.
- **X3**(계획): scoped 는 E-c. 컴포넌트의 `<script>` 는 `<style>` 처럼 파일당 한 번 문서로 옮긴다(주소는 컴포넌트 파일 기준).
- **X4**(구현): 처음 값은 위젯을 처음 만들 때 기록한다(`UiDocument.formInitial`). 스크립트 이벤트는 `detail` 이 있으면 `CustomEvent`. 스크립트에서 보내려면 submit 단추의 `click()`.
- **X4 form**(계획): `<form onSubmit="...">` 안의 입력(`name` 이 있는 textfield/number/checkbox/radio/select/slider/toggle/textarea)을 모아
  이벤트의 `detail`(스크립트)과 `UiActions.Context` 의 값으로 준다. `required` 가 비면 제출하지 않고 `:invalid` 를 단다. `form.reset()` 은 처음 값으로.
- **X5**(구현): Shift 없이 휠이 그대로 가로로 움직인다(가로 스크롤만 있는 상자라서). `Scroll.scrollY()` 는 축 방향 위치로 뜻을 넓혔다(에디터의 스크롤 기억이 그대로 동작).
- **X5**(계획): `scroll` 에 `direction="horizontal"`(또는 `both` 는 나중). 레이아웃은 가로 흐름 + x 오프셋, 막대는 아래쪽.
- **X6**(구현): 그리기에 맨 위 층을 넣지 않고 popover 를 **문서 맨 끝으로 옮긴다**(Vue Teleport 처럼, `UiPopovers.portal`). 자리는 레이아웃 뒤 인라인 `left/top` 으로 두고 바뀌면 한 번 더 배치한다.
  스크립트 API 는 HTML 이름(`showPopover` 등)과 `toggle` 이벤트. 호스트 이벤트의 모르는 필드는 JS 이벤트에 읽기 전용 속성으로 붙는다.
- **X6**(계획): `popover` 는 `for="#id"`(붙을 요소) `open`(참/거짓, 양방향 가능) `placement="bottom|top|left|right"`. 열리면 맨 위에 그리고 바깥을 누르면 닫는다.
  `context-menu="#메뉴id"` 속성을 단 요소를 오른쪽 클릭하면 그 popover 를 마우스 자리에 연다. 토스트는 E-b.
- **X7 textarea**: 여러 줄 `TextEditModel` 확장(줄바꿈, ↑↓, Home/End 는 줄 단위), 세로 스크롤, `rows`, Enter 는 줄바꿈 / Ctrl+Enter 는 onSubmit.
- **X8**(구현): 팝업 안을 끌 수 있게 `UiWidget.popupStaysOpen/popupDragged` 를 더했다(기본값은 예전처럼 누르면 닫힘). 위젯이 키 이름을 알 수 있게 `UiDocument.currentKey()`.
- **X8**(계획): `color-input` 은 `value="#RRGGBB[AA]"` + 팝업(색상·채도/명도 판·투명도). `keybind` 는 누르면 다음 키를 기다려 `value="ctrl+k"` 로 둔다(Esc 취소).
- **X9**(구현): `ForDirective` 에 보이는 범위(가상 모드)를 더했다. `list` 는 표시가 아니라 상자 그대로이고(Scroll 위젯), 위/아래 `spacer` 사이에 블록을 놓는다.
  데이터가 그대로여도 매 갱신마다 범위만 다시 본다(`UiDirectives.windowed`). key 가 없으면 키가 절대 번호(`#n`)라 스크롤해도 겹치는 줄을 다시 쓴다.
- **X9 list**(계획): `<list each="items" as="it" item-height="16">` — `scroll` + `<for>` 를 합친 것. 보이는 범위 ± 여유만 블록을 만들고 위아래는 빈 자리로 채운다.
  `UiDirectives` 의 블록·별칭을 그대로 쓴다(상한 1,000 이 없다).
- **X10**(구현): `UiNarration`(글 만들기) + `UiDocument.setNarrator`. 백엔드는 `UiScreen` 에서 `mc.getNarrator().saySystemNow`(켜져 있을 때만). 호버는 같은 대상이면 다시 읽지 않는다. HUD 는 연결하지 않았다.
- **X10**(계획): 백엔드가 포커스 변경(Tab)과 버튼 호버에서 요소의 `aria-label` → `tooltip` → 글자 순으로 읽을 글을 정해 내레이터에 넘긴다(내레이터가 켜져 있을 때만).
- **X11**(구현): `UiDocument.bindJson`(보이는 글자는 그대로, `bindingRaw` 만 풀린 값). `ClientSync.bindState` 가 이것을 쓴다.
- **X11**(계획): `ClientSync.bindState` 의 공급자가 JSON 배열·객체 글자를 풀어 돌려준다. `UiDocument` 는 이런 값의 글자를 JSON 으로 보인다(예전과 같은 모양).

## 인게임 확인 (2026-11-18, Fabric GameTest)
- `UimlExtrasClientGameTest`(`-PgameTests=UimlExtras`): 데모 "추가 위젯" 페이지(`uiux/api_demo/extras.uiml`)를 GraalJS 를 켜고 진짜 입력으로 조작한다
  (toggle, number +, keybind, 색 팝업 누르기, form required → :invalid → 보내기 토스트, textarea 줄바꿈, popover 열기·고르기, 오른쪽 클릭 메뉴·Esc, Ctrl+S, 가로 스크롤 휠, 가상 목록 휠).
- 이 테스트가 **popover 자식이 겹쳐 놓이는 문제**(기본 stack 배치)를 찾아, popover 를 column 처럼 세로로 쌓게 고쳤다.
- 전체 GameTest 16개 통과. NeoForge 실기와 내레이터 소리는 확인하지 않았다(내레이터는 글 만들기·호출 시점만 단위 테스트).

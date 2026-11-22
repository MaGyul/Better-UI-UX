# 내장 태그 (입력 / 레이아웃)

> 문법 전체(바인딩·식·필터·지시자·컴포넌트·스키마)를 한 곳에서 보려면 [uiml-reference.md](uiml-reference.md).

`/uiux open widgets` 로 모든 태그가 들어 있는 데모를 볼 수 있다(`assets/better_uiux/ui/widgets.uiml`).
입력 위젯의 값은 XML 속성에 그대로 저장되므로 Java 에서 `doc.query("#volume").attr("value")` 로 읽고,
`setAttr` 로 바꿀 수 있다. 사용자가 값을 바꾸면 `onChange` 액션(`UiActions` 에 등록한 id)과
`UiEvent.Type.CHANGE` 이벤트가 발생한다.

## 입력

| 태그 | 속성 | 설명 |
|---|---|---|
| `checkbox` | `text` `checked` `enabled` `onChange` | 체크박스. 클릭 / Enter / Space |
| `radio` | `text` `checked` `group` `enabled` `onChange` | 같은 `group` 안에서 하나만 켜진다 |
| `slider` | `min` `max` `step` `value` `text` `show-value` `enabled` `onChange` | 끌어서 조절. 포커스 시 ←/→(Shift ×10), Home/End, 휠. 글자는 `text: 값` 이고, `show-value="false"` 면 `text` 만 보인다(값이 든 문구를 직접 넣을 때) |
| `textfield` | `value` `placeholder` `maxlength` `enabled` `onChange` `onSubmit` | 한 줄 입력. 채팅창과 같은 선택/복사/붙여넣기, IME 조합 지원. `onSubmit` 은 Enter |
| `select` | `options`(쉼표로 구분) `values` `value` `placeholder` `enabled` `onChange` | 드롭다운. ↑/↓ 로 바로 변경. `values` 를 주면 `options` 는 보여 줄 문구이고 값은 `values` 의 것이다(문구를 `{t:키}` 로 번역해도 값이 그대로, [i18n.md](i18n.md)) |
| `progress` | `value` `min` `max` `text` | 진행 막대. `value="{health}"` 처럼 바인딩 가능 |
| `toggle` | `text` `checked` `enabled` `onChange` | 켜고 끄는 스위치. 값은 checkbox 와 같다(`checked`, `:checked`, 양방향 `checked="{=x}"`). 클릭 / Enter / Space, ←(끄기) →(켜기). 켜진 색은 `check-color`/`accent-color` |
| `textarea` | `value` `placeholder` `rows`(기본 4) `maxlength`(기본 2048) `required` `enabled` `onChange` `onSubmit` | 여러 줄 입력. 긴 줄은 단어 단위로 접고 세로로 스크롤(휠). Enter 는 줄바꿈, **Ctrl+Enter 는 onSubmit**. ↑/↓ 는 보이는 줄 단위, Home/End 는 줄의 처음/끝(Ctrl 이면 글 전체). 선택·복사·붙여넣기(줄바꿈 유지)·IME 는 textfield 와 같다 |
| `color-input` | `value`(`#RRGGBB`, 투명도가 있으면 `#RRGGBBAA`) `alpha` `enabled` `onChange` | 색 칸 + 글자. 누르거나 Enter/Space 로 팝업을 열고 채도·명도 판, 색상 막대, (`alpha="true"`) 투명도 막대를 누르거나 끌어서 고른다. 바깥 클릭·Esc·Enter 로 닫는다 |
| `keybind` | `value` `placeholder` `enabled` `onChange` | 키 하나 입력. 누르거나 Enter/Space 로 기다리기 시작 → 다음 키(수정키 포함)를 `ctrl+k`, `shift+f1` 처럼 값으로 둔다(`<shortcut key>` 와 같은 형식). 기다리는 중 Esc 취소, Backspace/Delete 지우기 |
| `number` | `value` `min` `max` `step` `enabled` `onChange` `onSubmit` | 수 입력. 오른쪽 위/아래 단추(+/−), 휠, ↑/↓(Shift ×10), Home/End(최소·최대). 숫자를 쳐서 고치고 Enter·포커스를 잃을 때 범위·간격에 맞춰 확정(Esc 는 취소). 간격에 맞지 않는 값에서 한 칸 움직이면 그 방향의 다음 맞는 값으로 간다 |

`onClick` 은 `button` 이 아닌 요소(`stack`, `panel` 등)에도 붙일 수 있다. 자식 위에서 눌러도 onClick 이 붙은 가장 가까운 조상이 받는다
(예: `<stack onClick="script:go"><image src="sprite:minecraft:widget/button"/><label text="Go"/></stack>`). `enabled="false"` 면 받지 않는다.
`<mod-widgets>` 는 대체한 바닐라 화면에 다른 모드가 붙인 위젯을 놓는 자리다([screen-replace.md](screen-replace.md)).
`<item-slot slot="N"/>`, `<item-grid from="N" count="N" columns="9"/>`, `<player-model/>` 는 컨테이너 화면용이다([screen-replace.md](screen-replace.md)).
`<rich-text text="§a초록 §l굵게" />` / `<rich-text json='{"text":"Hi","color":"gold"}' />` 는 게임 서식 글자(색, 굵게, 기울임, 밑줄, 취소선, 난독화, 글꼴)를
그대로 그린다(서버 MOTD, 채팅). 서식이 없는 부분의 색은 CSS `color`, 상자 너비에서 줄을 바꾸고 `max-lines` 로 줄 수를 제한한다. `shadow="false"` 면 그림자가 없다.

공통: Tab / Shift+Tab 으로 포커스 이동(버튼도 Tab 으로 고르고 Enter/Space 로 누름), Esc 로 포커스 해제. 색은 스타일로 바꾼다
(`fill-color`(slider), `bar-color`(progress), `check-color`(checkbox/radio), `border-color`, `background-color`, `color`).

## 레이아웃 / 표시

| 태그 | 속성 | 설명 |
|---|---|---|
| `scroll` | (column 처럼 `gap` `justify` `align`), `direction` | 세로 스크롤 컨테이너. 휠, 막대 드래그. 내용이 넘쳐도 커지지 않는다. `direction="horizontal"` 이면 자식을 가로로 놓고 가로로 스크롤한다(막대는 아래, 휠도 가로, 높이는 가장 높은 자식 + 막대) |
| `grid` | `columns` `gap` | 칸 배열. 열 너비/행 높이는 그 칸의 가장 큰 자식에 맞춘다 |
| `tabs` + `tab` | `tab` 의 `title` | 머리글을 눌러 탭 전환. `tab` 은 기본으로 영역을 가득 채운다 |
| `separator` | | 구분선. column 안에서는 가로선, row 안에서는 세로선 |
| `item` | `item`(예: `minecraft:diamond`) `count` `size`/`width`/`height` | 아이템 아이콘. 상자 크기에 맞춰 커지고 가운데에 놓인다(기본 16). 2개 이상이면 개수 표시 |
| `icon` | `src` 또는 `item`, `size`(기본 16), `uv` `tex` | 정사각 아이콘. `src` 는 `image` 와 같은 주소(`sprite:minecraft:icon/…`, 텍스처, `file:`, 팩 상대 경로), `item` 을 주면 아이템. `tint` 로 물들인다 |
| `dialog` | `modal`(기본 true) | 화면 중앙의 대화상자. 뒤를 어둡게 하고 바깥 클릭을 막는다 |
| `mc-viewer` | `id`(스크립트가 `world.attach('#id')` 로 월드를 붙이는 이름) `light`(`3d` 기본/`flat`/`entity`) `width`/`height` | 스크립트가 만든 **가상 마인크래프트 월드**를 등각 시점으로 보여 준다. 드래그로 회전, 휠로 확대. 자세한 내용과 스크립트 API 는 [scripting.md](scripting.md#mc-viewer-가상-마인크래프트-월드) |

## 모든 요소

- `tooltip="설명"` — 마우스를 잠시 올리면 툴팁이 뜬다(`\n` 으로 줄바꿈).
- `enabled="false"`, `visible="false"`.

## 가상 스크롤 목록: `<list>`

```xml
<list each="players" as="p" index="i" key="p.uuid" item-height="12" width="200" height="120">
  <row class="player"><label text="{i}. {p.name}"/></row>
</list>
```

- `scroll` 과 `<for>` 를 합친 것: **보이는 줄(± 3줄)만** 만들고, 위아래는 빈 자리(`spacer`)로 채워 스크롤 길이를 맞춘다. 항목 수 상한(1,000)이 없다.
- `item-height` 가 꼭 있어야 한다(모든 항목이 같은 높이). 항목의 뿌리 요소에 `height` 가 없으면 그 높이로 둔다. 항목 사이 간격은 항목 안 여백으로 준다(`gap` 을 쓰면 길이가 어긋난다).
- `each as index key` 와 바인딩은 `<for>` 와 같다. 스크롤하면 겹치는 줄은 같은 노드를 그대로 쓰고 가장자리만 새로 만든다(`key` 가 없으면 자리 번호로).
- 스크롤 막대·휠·`scrollbar-*` 스타일은 `scroll` 과 같다. 스크립트로 `<list>` 를 만들 수는 없다.

## 조각과 컴포넌트

불러올 때 한 번 펼쳐지는 재사용 방법이다(값에 따라 바뀌는 것은 아래 `<for>`/`<if>`).

| 방법 | 쓰는 법 | 설명 |
|---|---|---|
| `include` | `<include src="card" title="Hi"/>` | 다른 파일(`card.uiml`)을 그 자리에 넣는다. 나머지 속성은 매개변수 |
| `template` + `use` | `<template id="item" text="기본">…</template>` `<use template="item" text="A"/>` | 같은 문서 안에서 반복하는 조각. template 의 속성(id 빼고)은 매개변수 기본값 |
| `import` + 사용자 태그 | `<import src="card.uiml" as="ui-card"/>` `<ui-card title="상점"/>` | 루트가 `<component>` 인 파일을 태그로 쓴다 |

- 매개변수: 조각 안의 `${이름}`, `${이름:기본값}` 이 치환된다.
- `<slot/>`: 쓰는 쪽 요소의 자식(내용)이 들어갈 자리. 비어 있으면 slot 안의 내용이 기본값이다.
  **이름 있는 slot**: 틀에 `<slot name="footer"/>`, 쓰는 쪽 자식에 `slot="footer"`. 이름 없는 slot 은 나머지 자식을 받는다.
  그런 이름의 slot 이 없으면 `slot` 은 보통 속성으로 남는다(`<item-slot slot="0">`).
- **component 파일**:
  ```xml
  <component title="제목 없음" required="body">        <!-- 속성 = 매개변수 기본값, required = 꼭 줘야 하는 것 -->
    <style>.card { padding: 4; }</style>               <!-- 문서에 한 번만 들어간다 -->
    <column class="card">
      <label class="title" text="${title}"/><label text="${body}"/>
      <row class="foot"><slot name="footer"/></row>
    </column>
  </component>
  ```
  - 태그 이름(`as`)에는 `-` 가 있어야 하고 내장·모드 태그와 겹치면 안 된다.
  - 쓰는 쪽의 `class`(덧붙임), `id`, `style`(덧붙임)은 component 의 뿌리 요소가 하나일 때 그 요소에 붙는다.
  - 선언하지 않은 매개변수를 주면 작성 검사가 알려 준다(오타 방지). 필수 매개변수가 빠져도 경고한다.
  - **범위 스타일** `<style scoped="true">`: 그 컴포넌트의 인스턴스 안에만 걸린다(인스턴스 뿌리에 `uiux-c-태그` 클래스가 붙고, 선택자가 그 안으로 좁혀진다).
    `@media`/`@supports` 안도 바뀌고 `@keyframes` 는 그대로다. 안쪽에서 쓰는 다른 컴포넌트의 내용에도 걸릴 수 있다(자손이므로).
  - component 안의 `<script>` 는 `<style>` 처럼 파일마다 한 번 문서로 옮겨진다(문서의 다른 스크립트와 같은 전역에서 돈다).
  - component 안에서 다른 `<import>` 를 쓸 수 있다(그 파일 기준). 서로 부르는 순환은 막는다.
  - `src` 는 쓰는 파일 기준이다. `config/better-uiux/ui` 폴더는 하위 폴더 없이 파일 이름만 쓰고, UI 팩은 폴더 경로를 쓸 수 있다([ui-packs.md](ui-packs.md)).

## 반복과 조건: `<for>` / `<if>`

바인딩 값(`document.data`, 데이터 소스)에 따라 요소를 반복하거나 고른다. 값이 바뀌면 다음 그리기에서 다시 펼친다.

```xml
<column>
  <for each="{quests}" as="q" index="i" key="{q.id}">
    <row class="quest"><label text="{i}. {q.name}"/><progress value="{q.progress}" max="100"/></row>
  </for>
  <for-empty><label text="퀘스트 없음"/></for-empty>

  <if test="player.health < 6"><label class="warn" text="위험!"/></if>
  <else-if test="player.health < 12"><label text="조심"/></else-if>
  <else><label text="괜찮음"/></else>
</column>
```

| 태그 | 속성 | 설명 |
|---|---|---|
| `for` | `each`(목록 식) `as`(기본 `item`) `index` `key` | 목록의 항목마다 내용을 한 번씩 놓는다. 목록이 아니면 비어 있다(경고) |
| `for-empty` | | 바로 앞 `for` 의 목록이 비었을 때만 내용을 놓는다 |
| `if` / `else-if` | `test`(식) | 처음으로 참인 가지 하나만 놓는다 |
| `else` | | 앞 가지가 모두 거짓일 때 |

- **식**: 경로(`player.health`, `q.items.0.name`, `{q.name}` 처럼 중괄호도 됨), 수, 문자열 `'..'`, `true false null`, `+ - * / %`, `== != < <= > >=`, `&& || !`, `a ? b : c`, 괄호.
  `test`/`each`/`key` 안에서는 `<` 와 `&&` 를 그대로 써도 된다(XML 엔티티로 바꿔 읽는다). 이름에 `-` 가 든 값은 식에서 쓸 수 없다(빼기로 읽힌다).
  빈 목록·빈 객체·`0`·`""`·`null` 은 거짓이다.
- **자리**: `<for>`/`<if>` 는 빈 표시로 남고, 펼친 요소는 그 바로 뒤의 형제가 된다. 레이아웃과 선택자(`:first-child`, `row > label`)에서 표시는 없는 것으로 본다.
- **다시 펼치기**: 항목 안의 값만 바뀌면 글자만 바뀐다. 개수나 `key` 가 바뀔 때만 노드를 더하고 지운다.
  `key` 가 같은 항목은 같은 노드를 그대로 쓴다(순서가 바뀌어도 포커스·입력 중인 글자·스크립트가 쥔 참조가 남는다). `key` 가 없으면 자리 번호로 맞춘다.
- 안쪽 `<for>` 는 바깥 변수를 쓸 수 있다(`<for each="g.items" as="x">`). 같은 변수 이름을 쓰면 안쪽 것이 이긴다.
- 상한: `<for>` 하나에 항목 1,000개, 문서 전체에서 펼친 노드 10,000개. 넘으면 자르고 경고한다.
- 스크립트: 펼친 요소는 일반 DOM 요소다(`querySelectorAll('.quest')`). `document.data` 를 바꾸면 **다음 그리기에서** 펼쳐진다.
  펼친 요소의 속성에는 반복 변수가 내부 이름(`{__uiux3.name}`)으로 바뀌어 있다. 스크립트로 `<for>`/`<if>` 를 만들 수는 없다(`SecurityError`).

## 바인딩 식 · 필터 · 속성 바인딩

글자의 `{...}` 안에는 이름 말고 식도 쓸 수 있다(`<for>`/`<if>` 의 식과 같은 문법).

```xml
<label text="HP {player.health / player.maxHealth * 100 | round}%  코인 {coins | number}  {world.time | clock}"/>
<label class="hp" class.low="player.health < 6" class.crit="player.health <= 2" text="{player.health}"/>
<panel class="xp-bar" style.width="{player.xpProgress}%"/>
<textfield value="{=draft}"/>  <checkbox checked="{=opt.sound}"/>  <slider value="{=opt.volume}" min="0" max="1" step="0.05"/>
```

- **식**: 식의 경로 중 하나라도 알려진 값이면 계산하고, 아니면 원문을 그대로 둔다(`json='{"text":"Hi"}'`, 중괄호가 든 보통 문구, `{1 + 2}` 는 바뀌지 않는다).
- **필터** `값 | 이름[:인자]`: `round[:자리]` `floor` `ceil` `abs` `fixed:자리` `number[:자리]`(천 단위 쉼표) `percent[:자리]`(×100 + `%`)
  `upper` `lower` `trim` `length` `default:값` `join[:구분자]` `json` `clock`(게임 시각 틱 → `HH:MM`). 여러 개를 이어 쓸 수 있다(`{x | abs | round}`).
  모드는 `UiApi.registerFilter(이름, (값, 인자) -> ...)` 로 더한다. 모르는 필터는 값을 그대로 두고 작성 검사가 알려 준다.
- **`class.이름="식"`**: 식이 참이면 그 클래스를 붙이고 거짓이면 뗀다. 다른 클래스(원래 `class`, 스크립트의 `classList`)는 건드리지 않는다.
- **`style.속성="글자"`**: 바인딩을 푼 글자를 인라인 스타일로 둔다(비면 지운다). 인라인이라 시트 규칙보다 앞선다.
- `class:이름` / `style:속성` 처럼 콜론으로 써도 같지만 점 표기가 표준이다(결정 D25): XML 에디터(스키마 검사)는 `class:` 를 선언되지 않은 접두어로 보고 거절하며, 검사기도 점 표기를 권한다.
- **양방향 `{=경로}`**: 속성 값 전체가 `{=경로}` 이면 그 속성은 데이터 값을 따르고, 위젯(입력·체크박스·슬라이더)이나 스크립트가 속성을 바꾸면 그 값이 `document.data` 에 쓰인다.
  `checked` 는 참/거짓, `slider` 의 `value` 는 수, 나머지는 글자로 쓴다. `<for>` 안의 `{=q.name}` 은 목록의 그 항목 안에 쓴다.
  기본 제공·모드 값(`player.*` 등)과 계산한 목록의 항목에는 쓸 수 없다(경고). 불러온 뒤 그 속성은 `bind:value="draft"` 로 보이고 실제 `value` 에 지금 값이 들어 있다.
- 값이 바뀌면 다음 그리기에서 반영된다. `class.`/`style.` 는 데이터가 바뀔 때만 다시 계산한다.

## 떠 있는 상자: `<popover>`, 오른쪽 클릭 메뉴, 토스트

```xml
<button id="more" text="⋯" onClick="script:toggleMenu"/>
<popover id="menu" for="#more" placement="bottom" open="{=menuOpen}">
  <button text="복사" onClick="script:copy"/><button text="삭제" onClick="script:remove"/>
</popover>

<panel context-menu="#ctx"> … </panel>                 <!-- 오른쪽 클릭하면 #ctx 를 마우스 자리에 연다 -->
<popover id="ctx"><button text="새로 고침"/></popover>
```

- `popover` 는 `open` 이 `true` 일 때만 보이고, 자식은 `column` 처럼 세로로 쌓인다(메뉴). 여는 법: `open="true"`/양방향 `open="{=x}"`, 스크립트 `el.showPopover()`/`hidePopover()`/`togglePopover()`,
  Java `doc.openPopover(el, x, y)`. 열고 닫힐 때 스크립트에 `toggle`(`event.newState` = `open`/`closed`).
- 자리: `for` 요소의 `placement`(`bottom` 기본, `top` `left` `right`) 쪽. 화면 밖이면 반대쪽으로 뒤집고 화면 안으로 민다. `for` 가 없으면 화면 가운데.
- **바깥을 누르거나 Esc** 를 누르면 닫힌다(`open="false"`, 양방향이면 데이터도 false). 붙은 요소를 누르는 것은 바깥으로 치지 않는다(그 요소의 onClick 이 여닫는다).
- 문서를 만들 때 **문서 맨 끝으로 옮겨진다**: 맨 위에 그려지고 `scroll` 등의 잘라내기에 잘리지 않지만, 선택자에서 부모가 바뀐다(`.toolbar .menu` 대신 `#menu .item` 처럼 쓴다).
  `<for>` 안에서 만든 popover 는 옮기지 않는다.
- `context-menu="#id"`: 그 요소(또는 자손)를 오른쪽 클릭하면 그 popover 를 마우스 자리에 연다.
- **토스트**: 스크립트 `document.toast('저장했습니다', {type: 'success', duration: 2000})`, Java `doc.toast(글자, 종류, ms)`.
  화면 오른쪽 위에 쌓이고(최대 5개) 시간이 지나면 사라진다. 종류 `info`(기본) `success` `warn` `error`. 누를 수 없다.

## 폼: `<form>`

```xml
<form onSubmit="script:save" gap="4">
  <textfield name="name" required="true" placeholder="이름"/>
  <number name="age" value="20" min="0" max="120"/>
  <toggle name="news" text="소식 받기"/>
  <row><button type="submit" text="저장"/><button type="reset" text="되돌리기"/></row>
</form>
```

- `form` 은 `column` 처럼 세로로 쌓인다. 안의 입력 중 `name` 이 있는 것(`textfield number select slider checkbox toggle radio`)의 값을 모은다:
  글자는 글자, `number`/`slider` 는 수, `checkbox`/`toggle` 은 참/거짓(`value` 가 있으면 켜졌을 때 그 글자), `radio` 는 같은 `name` 중 켜진 것의 `value`.
- **보내기**: `<button type="submit">`, 또는 폼 안 칸에서 Enter(칸 자체에 `onSubmit` 이 없을 때). `required="true"` 인 칸이 비면 보내지 않고
  그 칸에 `aria-invalid="true"`(선택자 `:invalid`)를 달고 포커스를 준다. 고치면 바로 풀린다. 다 맞으면 스크립트에 `submit`(`event.detail` = 값, `preventDefault()` 로 막을 수 있다),
  그 뒤 폼의 `onSubmit` 액션. Java 는 `doc.formValues(form)`, `doc.submitForm(form)`.
- **되돌리기**: `<button type="reset">` 은 입력을 처음 값(화면을 열었을 때)으로 되돌린다. 양방향(`{=경로}`) 칸이면 데이터도 되돌아간다.

## 단축키: `<shortcut>`

```xml
<shortcut key="ctrl+s" onPress="script:save"/>
<shortcut key="F1" onPress="script:help"/>
<shortcut key="escape" onPress="close"/>
```

- `key`: 수정키(`ctrl shift alt meta`)와 키 하나를 `+` 로 잇는다. 키는 글자·숫자(`s`, `1`), `F1`~`F12`, `Enter`, `ArrowUp` 같은 이름(대소문자 무관),
  줄임말 `esc space up down left right del`. `onPress` 는 `onClick` 과 같은 액션(`script:함수`, 등록된 id, `server:`).
- 포커스된 위젯이 키를 먼저 쓴다. **무언가에 포커스가 있으면**(글자 입력 중일 수 있다) Ctrl/Alt/Meta 가 붙은 단축키만 동작한다.
- 화면에 상자가 없다(어디에 두어도 된다). `enabled="false"` 면 쉰다. 문서 순서로 처음 맞는 것 하나만 부른다.

## 내레이터(화면 낭독)

게임 설정에서 내레이터를 켜면, **포커스가 옮겨질 때**(Tab, 클릭)와 **누를 수 있는 요소에 마우스가 올라갈 때**(버튼, onClick 이 있는 요소, 입력 위젯) 그 요소를 읽는다.

- 읽는 글: 이름 + 역할 + 상태. 이름은 `aria-label` → `text`/자식 글자 → `placeholder` → `tooltip` 순으로 처음 있는 것(게임 서식 `§` 는 뺀다).
  역할은 버튼·체크 상자·슬라이더·입력 칸 등, 상태는 켜짐/꺼짐이나 지금 값(예: `Sound, 체크 상자, 켜짐`, `Volume, 슬라이더, 30`).
- 그림만 있는 단추에는 `aria-label="설정 열기"` 를 단다. `aria-hidden="true"` 인 요소와 그 자손은 읽지 않는다.
- Java: `doc.narration(el)` 로 읽을 글을 볼 수 있고, `doc.setNarrator(글 -> …)` 로 받는 곳을 바꿀 수 있다(백엔드가 게임 내레이터를 연결한다).

## 작성 검사

문서를 불러올 때 모르는 태그·속성과 명백히 잘못된 값을 경고로 알려 준다. 동작은 바뀌지 않는다(그 속성은 지금처럼 무시된다).

- `<lable>` → `알 수 없는 태그 <lable> (혹시 <label>?)`, `<label colour="red">` → `알 수 없는 속성 'colour' (혹시 'color'?)`
- 값: 참/거짓(`checked="yes"`), 숫자(`<slider value="abc">`), 정수(`columns="three"`), 정해진 값(`light="flatt"`, `justify="middle"`, `anchor="centre"`), CSS 속성 값(`opacity="red"`)
- 받는 속성: 그 태그의 속성 + 공통 속성(`id class style tooltip enabled visible onClick`) + **모든 CSS 속성 이름**(`gap="4"`, `background="#000"`)
- 검사하지 않는 것: `data-*`, `aria-*`, `vanilla*` 속성, `{바인딩}`·`${매개변수}` 가 든 값, `use`/`include`/`template` 의 매개변수, 설명 없이 등록한 모드 위젯의 속성
- 보이는 곳: **개발 모드**(핫리로드나 에디터를 켬)에서는 오류 화면의 경고 배지에 위치·코드 프레임과 함께 나온다([error-overlay.md](error-overlay.md)).
  개발 모드가 아니면 화면 위 띠에 나오지 않고 로그에만 남는다.
- 모드 위젯의 속성 설명: `UiApi.registerWidget(tag, factory, TagSpec.of(tag, TagSpec.Kind.LEAF, TagSpec.AttrSpec.of("zoom", TagSpec.Type.NUMBER)))`.

## Java API

```java
UiDocument doc = ...;
doc.on("#volume", UiEvent.Type.CHANGE, ev -> System.out.println(ev.target().attr("value")));
doc.query("#name").setAttr("value", "Steve");   // 글자 입력 칸 값 바꾸기
doc.focus(doc.query("#name"));                  // 포커스 주기
doc.setClipboardHandler(get, set);              // 백엔드가 연결(게임 클립보드)
doc.setVariable("accent", "#55FF55FF");         // CSS 변수(var(--accent)) 바꾸기
```

## 아직 없는 것

계획: [uiml-extras-plan.md](uiml-extras-plan.md). (블록/엔티티 3D 표시는 `mc-viewer` 로 할 수 있다.)

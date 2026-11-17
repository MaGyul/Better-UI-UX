# .uiml 레퍼런스

화면 파일(`.uiml`, UI Markup Language)의 문법을 한 곳에 모았다. 스타일은 [uicss-reference.md](uicss-reference.md),
스크립트는 [scripting.md](scripting.md), 위젯별 자세한 동작은 [widgets.md](widgets.md).

## 파일

- XML 문법이다. 루트는 `<screen>`(화면) 또는 `<hud>`(HUD). 조각 파일은 `<fragment>`, 컴포넌트 파일은 `<component>`.
- 같은 파일 안의 `<style>`(CSS), `<link href="x.uicss"/>`, `<script>`/`<script src="x.uijs"/>`.
- 위치: `config/better-uiux/ui/<id>.uiml`(하위 폴더 없음) 또는 UI 팩(`uiuxpacks/`, 모드의 `uiux/`; 폴더와 상대 경로 사용) — [ui-packs.md](ui-packs.md).
- IDE: [schema/uiml.xsd](schema/uiml.xsd) 를 연결하면 자동 완성·값 검사를 받는다(아래 "스키마").

## 태그

| 종류 | 태그 |
|---|---|
| 루트 | `screen` `hud` |
| 배치 | `panel` `row` `column` `stack` `grid` `scroll` `tabs`/`tab` `dialog` `popover` `form` `spacer` `separator` |
| 표시 | `label` `button` `image` `icon` `item` `progress` `rich-text` `video` `audio` `mc-viewer` |
| 입력 | `checkbox` `radio` `toggle` `slider` `number` `textfield` `textarea` `select` `color-input` `keybind` |
| 컨테이너 화면 | `item-slot` `item-grid` `player-model` `mod-widgets` |
| 조립(불러올 때) | `include` `template`/`use` `slot` `fragment` `import`/`component` |
| 지시자(값을 따라) | `for` `for-empty` `if` `else-if` `else`, 가상 스크롤 `list` |
| 문서 | `style` `link` `script` `shortcut`(단축키) |

태그별 속성은 [widgets.md](widgets.md), 스키마 파일, 또는 에디터의 속성 패널에서 볼 수 있다. 모드는 `UiApi.registerWidget` 로 태그를 더한다.

## 속성

- **공통**: `id` `class` `style`(인라인 CSS) `tooltip` `enabled` `visible` `onClick`, 폼용 `name` `type`(`submit`/`reset`).
- **CSS 속성 이름은 모두 XML 속성으로도 쓸 수 있다**: `<row gap="4" background="#000">`. 우선순위는 태그 기본값 < XML 속성 < 시트 규칙 < `style=""`.
- **이벤트**: `onClick` `onChange` `onSubmit` = 등록된 액션 id, `script:함수`, `server:액션`.
- **검사하지 않는 속성**: `data-*`(스크립트의 `dataset`), `aria-*`, `vanilla*`(바닐라 화면 연결).

## 값 바인딩

| 표기 | 뜻 | 예 |
|---|---|---|
| `{이름}` | 데이터 값 | `text="HP {player.health}"` |
| `{경로}` | 배열·객체 안 | `{quests.0.name}` `{quests.length}` |
| `{식}` | 계산 | `{hp / maxHp * 100}` `{hp < 6 ? '위험' : ''}` |
| `{식 \| 필터}` | 서식 | `{coins \| number}` `{ratio \| percent:1}` |
| `{t:키}` | 번역 | `{t:shop.title}` — [i18n.md](i18n.md) |
| `${이름}` | 조각 매개변수(불러올 때) | `<use template="card" title="Hi"/>` |
| `{=경로}` | 양방향(속성 값 전체) | `<textfield value="{=draft}"/>` |
| `class:이름="식"` / `class.이름` | 클래스 켜고 끄기 | `class:low="hp < 6"` |
| `style:속성="글자"` / `style.속성` | 인라인 스타일 | `style:width="{xp}%"` |

- 데이터는 기본 제공 값(`player.*`, `world.*`, `fps` — [hud-and-images.md](hud-and-images.md)), 모드의 `UiApi.registerDataSource`, 서버의 `{server.키}`,
  스크립트의 `document.data`([scripting.md](scripting.md#문서-데이터-documentdata))에서 온다. 이름이 같으면 기본 제공·모드 값이 이긴다.
- 모르는 이름은 `{이름}` 글자 그대로 둔다. 식은 경로 중 하나라도 알려진 값일 때만 계산한다(그 밖은 원문 유지).
- 값은 그릴 때마다 읽는다. 바뀌면 다음 그리기에 반영된다.

### 식

경로(`a.b`, `a.0`, `{a.b}`), 수, 문자열(`'..'` `".."`), `true false null`, `+ - * / %`, `== != === !== < <= > >=`, `&& || !`, `a ? b : c`, 괄호, 필터 `| 이름:인자`
(괄호 안에서도: `(xs | count) > 0`).
빈 목록·빈 객체·`0`·`""`·`null` 은 거짓. 0 으로 나누면 빈 값. 이름에 `-` 가 든 값은 식에서 쓸 수 없다(빼기).
`test`/`each`/`key` 안에서는 `<`, `&&` 를 그대로 써도 된다. 다른 속성에서는 XML 규칙대로 `&lt;`, `&amp;&amp;` 로 쓴다.

### 필터

| 필터 | 결과 |
|---|---|
| `round[:자리]` `floor` `ceil` `abs` | 수 |
| `fixed:자리` | 소수 자리 고정 글자(`3.142`) |
| `number[:자리]` | 천 단위 쉼표(`1,234,567`) |
| `percent[:자리]` | ×100 + `%`(`45.7%`) |
| `upper` `lower` `trim` | 글자 |
| `length` | 글자·목록·객체의 길이 |
| `count[:필드]` | 목록 항목 수(필드를 주면 그 필드가 참인 것만) |
| `default:값` | 값이 없거나 빈 글자면 대신 |
| `join[:구분자]` | 목록을 글자로(기본 `, `) |
| `json` | JSON 글자 |
| `clock` | 게임 시각 틱 → `HH:MM` |

모드는 `UiApi.registerFilter(이름, (값, 인자) -> 결과)`.

## 조립(불러올 때 한 번)

[widgets.md › 조각과 컴포넌트](widgets.md#조각과-컴포넌트): `include`, `template`+`use`, `slot`(이름 있는 slot 포함), `import`+`component`(사용자 태그, `-` 가 든 이름).

## 지시자(값을 따라 다시 펼침)

[widgets.md › 반복과 조건](widgets.md#반복과-조건-for--if):

```xml
<for each="quests" as="q" index="i" key="q.id"> … {q.name} … </for>
<for-empty> … </for-empty>
<if test="player.health < 6"> … </if><else-if test="…"> … </else-if><else> … </else>
```

- 펼친 요소는 지시자 표시 바로 뒤의 형제다(선택자·레이아웃에서 표시는 없는 것으로 본다).
- `key` 가 같은 항목은 노드를 그대로 쓴다. 상한: `<for>` 하나에 1,000항목, 문서 전체 10,000노드.
- 스크립트는 펼친 요소를 보통 DOM 으로 본다. `data-*` 는 바인딩을 푼 값으로 읽힌다(`<button data-id="{q.id}">` → `this.dataset.id`).

## 작성 검사와 스키마

- 게임은 불러올 때 모르는 태그·속성·필터, 잘못된 값(참/거짓·수·정해진 값·CSS 값), 빠진·모르는 component 매개변수를 알려 준다.
  개발 모드(핫리로드·에디터)에서는 오류 화면의 경고 배지, 아니면 로그 — [widgets.md › 작성 검사](widgets.md#작성-검사).
- 스키마: 루트에 `xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:noNamespaceSchemaLocation="…/uiml.xsd"`.
  IDE 는 `class:`/`style:` 를 선언되지 않은 접두어로 보므로 점 표기(`class.low`, `style.width`)를 쓴다. 스키마는 `./gradlew :core:generateUimlSchema` 로 다시 만든다.

## 에디터

- `<for>` 가 만든 줄을 고르면 **틀**을 고친다(속성 패널은 틀의 원문 값을 보여 주고, 구조 트리에는 틀 하나만 나온다).
- 지시자의 `each`/`test` 와 `<import>` 는 화면에 상자가 없어 끌어 고를 수 없다. XML 보기(View 메뉴)나 파일에서 고친다.

## 데모

`/uiux open better_uiux:api_demo` → "데이터 바인딩": `document.data` 로 목록·필터·양방향·컴포넌트를 쓰는 페이지
(`uiux/api_demo/data.uiml`, `assets/components/quest-row.uiml`, `assets/js/data.uijs`).

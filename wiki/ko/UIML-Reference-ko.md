[English](UIML-Reference) · **한국어**

# UIML 레퍼런스

UIML(`.uiml`)은 화면과 HUD 를 짜는 마크업 언어다. 이 문서는 언어 자체를 다룬다: 파일, 속성, 이벤트, 바인딩, 식, 재사용, 지시자.
태그마다 하는 일과 받는 속성은 [내장 태그](Built-in-Tags-ko), 스타일은 [UICSS 레퍼런스](UICSS-Reference-ko), 스크립트는 [스크립트](Scripting-ko)에 있다.

## 파일과 루트 태그

`.uiml` 파일은 XML 이다. 루트 태그가 파일의 종류를 정한다.

| 루트 | 파일 종류 | 쓰는 곳 |
|---|---|---|
| `<screen>` | 여는 화면(`/uiux open`, 대체한 바닐라 화면) | — |
| `<hud>` | 게임 위에 그리는 HUD 층([HUD](HUD-ko)) | — |
| `<fragment>` | `<include>` 로 끼워 넣는 조각 | [include](#include) |
| `<component>` | `<import>` 한 뒤 태그로 쓰는 사용자 태그 | [컴포넌트](#컴포넌트) |

파일은 [UI 팩](UI-Packs-ko) 안(폴더와 상대 경로를 쓸 수 있다)에 두거나, 예전 방식대로 `config/better-uiux/ui/<id>.uiml`(하위 폴더 없음)에 둔다.

요소는 최대 128층까지 겹칠 수 있다(루트가 1층). 이 상한은 파일마다, 그리고 `<include>`·`<use>`·컴포넌트를 펼치는 동안에도 적용되므로, 파일 하나하나는 상한 안이어도 합친 결과가 거절될 수 있다. 더 깊은 문서는 처음으로 넘친 요소의 위치에서 XML 오류로 거절된다.

문서 안에서 다른 파일을 불러오는 태그는 셋이다.

```xml
<style> .title { color: #FFFF55; } </style>   <!-- 인라인 UICSS -->
<link rel="stylesheet" href="style.uicss"/>   <!-- rel 은 빼도 된다. "style" 도 된다 -->
<script src="main.uijs"/>                      <!-- 또는 <script> 본문에 코드를 쓴다 -->
```

경로는 팩 규칙을 따른다([UI 팩 → 팩 안 경로](UI-Packs-ko#팩-안-경로)). 스크립트는 스크립트를 켰을 때만 돈다([스크립트](Scripting-ko)).

### 루트 속성

| 속성 | 태그 | 뜻 |
|---|---|---|
| `use` | `<screen>`, `<hud>` | 배경 층. 쉼표나 공백으로 나눈 값을 적은 순서대로 그린다(아래). 화면의 기본은 `blur`. `<hud>` 는 적은 것만 그리고 `blur` 는 그리지 않는다 |
| `title` | `<screen>` | 화면이 열릴 때 내레이터가 읽는 화면 제목(`{t:키}`·바인딩을 쓸 수 있다). 없으면 대체한 화면은 원래 제목 |
| `pause` | `<screen>` | `true` 면 화면이 열린 동안 싱글플레이 게임을 멈춘다. 없으면 대체한 바닐라 화면은 원래 화면을 따르고, 그 밖에는 멈추지 않는다 |
| `hide` | `<hud>` | 이 HUD 가 켜진 동안 숨길 바닐라 HUD 층. 예: `hide="minecraft:hotbar, minecraft:health_bar"`([HUD](HUD-ko)) |

`use` 값:

| 값 | 그리는 것 |
|---|---|
| `blur` | 지금까지 그린 것(월드, 앞의 층)을 흐리게 한다 |
| `dim` | 바닐라 게임 메뉴와 같은 그라데이션으로 어둡게 한다 |
| `block:<id>` | 블록 텍스처를 타일로 깐다. `block:minecraft:dirt`, `minecraft` 네임스페이스면 `block:dirt`. 타일 크기와 색조는 `block-size`(기본 32), `block-tint`(기본 `#808080FF`) 속성으로 정한다. 블록 텍스처 id 만 된다(`file:`, `uipack:`, URL 은 안 된다) |
| `panorama` | 층 없음. 월드가 없으면 타이틀 화면의 파노라마를 흐림 없이 |
| `vanilla` | 바닐라 화면을 대체할 때 원래 화면의 배경을 그 자리에 그린다. 원래 화면의 흐림은 빠지므로 `use="blur, vanilla"` 처럼 쓴다 |
| `none` | 아무것도 그리지 않는다(혼자만 쓴다) |

예: `use="block:minecraft:dirt, blur"` 는 흙을 깔고 그 위를 흐리게 한다.

## 공통 속성

그려지는 모든 요소가 받는 속성이다.

| 속성 | 뜻 |
|---|---|
| `id` | 고유한 이름. `#id` 선택자, 스크립트, `for="#id"` 같은 참조에 쓴다 |
| `class` | 공백으로 나눈 클래스. `.class` 선택자에 쓴다 |
| `style` | 인라인 UICSS: `style="color: red; padding: 4"` |
| `tooltip` | 마우스를 잠시 올리면 뜨는 설명. 줄바꿈은 `&#10;` 로 쓰거나, `\n` 이 든 번역 문구(`{t:키}`)를 쓴다 |
| `enabled` | `false` 면 끈다. 클릭·포커스를 받지 않고 `:disabled` 에 맞는다 |
| `visible` | `false` 면 숨기고 레이아웃에서도 뺀다 |
| `onClick` | 누르면 실행할 액션([이벤트와 액션](#이벤트와-액션)) |
| `context-menu` | 오른쪽 클릭하면 마우스 자리에 열 `<popover>` 의 `#id`([내장 태그](Built-in-Tags-ko)) |
| `name` | `<form>` 안에서 칸의 이름 |
| `type` | `button`, `submit`, `reset` — `<form>` 안에서 단추가 하는 일 |
| `container-area` | 켜면(`container-area`, `container-area=""`, `"true"`, HTML 처럼 읽는다) 대체된 컨테이너 화면의 GUI 영역에 든다([컨테이너 화면](Replacing-Vanilla-Screens-ko#컨테이너-화면)). 다른 곳에서는 하는 일이 없다 |

**모든 CSS 속성은 XML 속성으로도 쓸 수 있다.** `<row gap="4" background="#000">` 은 스타일시트에서 그 속성을 준 것과 같다.
약한 것부터: 태그 기본 모양 < XML 속성 < 스타일시트 규칙 < `style=""`.

아래 속성은 검사하지 않으며 어느 태그에나 쓸 수 있다.

- `data-*` — 내 데이터. 스크립트에서 `el.dataset` 으로 읽는다.
- `aria-*` — `aria-label`, `aria-hidden` 같은 접근성 정보([내장 태그 → 내레이터](Built-in-Tags-ko#내레이터)).
- `vanilla*` — 대체한 바닐라 화면과 잇는 속성([바닐라 화면 대체](Replacing-Vanilla-Screens-ko)).

## 이벤트와 액션

| 속성 | 일어나는 때 |
|---|---|
| `onClick` | 요소를 누를 때, 포커스된 단추에서 Enter/Space 를 누를 때. `<button>` 이 아니어도 된다: 자식을 누르면 `onClick` 이 있는 가장 가까운 조상이 받는다. 꺼진 요소는 받지 않는다 |
| `onChange` | 사용자가 입력 위젯의 값을 바꿀 때 |
| `onSubmit` | `<textfield>`/`<number>` 에서 Enter, `<textarea>` 에서 Ctrl+Enter, `<form>` 을 보낼 때 |
| `onPress` | `<shortcut>` 의 키를 누를 때 |

값은 액션이다.

| 형식 | 실행하는 것 |
|---|---|
| `close` | 내장 액션: 화면을 닫는다 |
| `better_uiux:open_config` | 이 화면 위에 Better UI/UX 설정 화면을 연다. 설정을 닫으면 여기로 돌아온다. 서버가 연 화면에서는 쓸 수 없다 |
| `script:이름` | 문서 스크립트의 함수 `이름`([스크립트](Scripting-ko)) |
| `server:이름` | 서버 API 로 등록한 서버 액션([서버 UI 동기화](Server-Sync-ko)) |
| `mymod:buy` | 모드가 등록한 액션([Java API](Java-API-ko)) |

모르는 액션이나 스크립트가 꺼진 상태의 `script:` 는 경고만 남기고 아무것도 하지 않는다. (`hello`, `report` 도 등록되어 있는데, 기본 제공 데모 화면용이다.)

입력 위젯의 값은 요소의 속성(`value`, `checked`)에 들어 있으므로 스크립트와 Java 는 다른 속성처럼 읽는다.

## 값 바인딩

중괄호 안의 글은 값으로 바뀌고 계속 최신으로 유지된다. 값은 화면을 그릴 때마다 읽는다.

| 표기 | 뜻 | 예 |
|---|---|---|
| `{이름}` | 데이터 값 | `text="HP {player.health}"` |
| `{경로}` | 목록·객체 안 | `{quests.0.name}` `{quests.length}` |
| `{식}` | 계산한 값 | `{hp / maxHp * 100}` `{hp < 6 ? '위험' : ''}` |
| `{식 \| 필터}` | 서식 | `{coins \| number}` `{ratio \| percent:1}` |
| `{t:키}` | 번역 문구([번역](Translations-ko)) | `{t:shop.title}` |
| `${이름}` | 조각 매개변수. 불러올 때 한 번 바뀐다 | [매개변수](#매개변수) |
| `{=경로}` | 양방향 바인딩(속성 값 전체) | `<textfield value="{=draft}"/>` |
| `class:이름="식"` / `class.이름` | 클래스 켜고 끄기 | `class.low="hp &lt; 6"` |
| `style:속성="글"` / `style.속성` | 인라인 스타일 속성 하나 | `style.width="{xp}%"` |

값이 오는 곳:

- 기본 제공 값: `player.*`, `world.*`, `fps` 등([HUD](HUD-ko)).
- 모드: Java API 로 등록한 데이터 소스([Java API](Java-API-ko)).
- 서버: `{server.키}`([서버 UI 동기화](Server-Sync-ko)). 서버가 연 화면에서는 서버가 넘긴 값 `{params.키}`.
- 스크립트: `document.data`([스크립트](Scripting-ko)).

기본 제공·모드 값과 `document.data` 의 키 이름이 같으면 기본 제공·모드 값이 이긴다.
모르는 이름은 적은 그대로 둔다(`{이름}` 이 화면에 그대로 보인다). 그래서 중괄호가 든 보통 글도 안전하다.

### 식

`{...}` 안과 지시자의 `test`, `each`, `key` 에 쓴다.

| 종류 | 문법 |
|---|---|
| 경로 | `a.b`, `a.0`(목록 번호), `{a.b}`(중괄호도 된다) |
| 값 | 수, `'글'` 또는 `"글"`, `true` `false` `null` |
| 산술 | `+ - * / %` |
| 비교 | `== != === !== < <= > >=` |
| 논리 | `&& \|\| !`, `a ? b : c`, 괄호 |
| 필터 | `값 \| 이름:인자`. 괄호 안에서도 된다: `(xs \| count) > 0` |

- 빈 목록, 빈 객체, `0`, `""`, `null` 은 거짓이다.
- 0 으로 나누면 빈 값이다.
- 식은 경로 중 하나라도 알려진 값일 때만 계산한다. 아니면 글을 그대로 둔다(`{1 + 2}`, `json='{"text":"Hi"}'` 는 바뀌지 않는다).
- 이름에 `-` 가 든 값은 식에 쓸 수 없다(빼기로 읽힌다).
- XML 은 속성 값에 `<` 와 단독 `&` 를 허용하지 않는다. `test`, `each`, `key` 에서는 그대로 써도 알아서 바꿔 읽는다.
  인라인 `<script>`·`<style>` 은 `<![CDATA[ … ]]>` 로 감싼 것처럼 읽는다: `a < b && c`, `syntax: '<length>'` 를 그대로 쓴다(HTML 과 같다).
  이미 `&lt;` 로 쓴 글은 그대로 `<` 로 읽히고, 안의 XML 주석 `<!-- -->` 은 주석으로 남는다. 그 밖의 주석·CDATA 는 쓴 그대로 둔다.
  다른 곳에서는 `&lt;`, `&amp;&amp;` 로 쓴다. XML 을 검사하는 도구([스키마](#xsd-스키마), IDE)는 그래도 바꾼 꼴을 원하므로 `&lt;` 가 안전하다.

### 필터

`{값 | 필터}` 또는 `{값 | 필터:인자}`. 이어 쓸 수 있다: `{x | abs | round}`.

| 필터 | 결과 |
|---|---|
| `round[:자리]` | 반올림한 수(`{3.14159 \| round:2}` → `3.14`) |
| `floor` `ceil` `abs` | 수 |
| `fixed:자리` | 소수 자리를 고정한 글(`3.142`) |
| `number[:자리]` | 천 단위 쉼표(`1,234,567`) |
| `percent[:자리]` | ×100 + `%`(`:1` 이면 `0.457` → `45.7%`) |
| `upper` `lower` `trim` | 글 |
| `length` | 글·목록·객체의 길이 |
| `count[:필드]` | 목록 항목 수. 필드를 주면 그 필드가 참인 항목만 센다(`{quests \| count:'done'}`) |
| `default:값` | 값이 없거나 빈 글이면 대신 쓴다 |
| `join[:구분자]` | 목록을 글로(기본 `, `) |
| `json` | JSON 글 |
| `clock` | 게임 시각(틱) → `HH:MM` |

모르는 필터는 값을 그대로 두고 [작성 검사](#작성-검사)가 알려 준다. 모드는 필터를 더할 수 있다([Java API](Java-API-ko)).

### 속성 바인딩

```xml
<screen>
  <column gap="2">
    <label text="HP {player.health / player.maxHealth * 100 | round}%  코인 {coins | number}  {world.time | clock}"/>
    <label class="hp" class.low="player.health &lt; 6" class.crit="player.health &lt;= 2" text="{player.health}"/>
    <panel class="xp-bar" height="2" style.width="{player.xpProgress}%"/>
    <textfield value="{=draft}"/>
    <checkbox text="소리" checked="{=opt.sound}"/>
    <slider value="{=opt.volume}" min="0" max="1" step="0.05"/>
  </column>
</screen>
```

- **`class:이름="식"`** 은 식이 참인 동안 그 클래스를 붙이고 거짓이면 뗀다. 다른 클래스(`class` 에 적은 것, 스크립트의 `classList`)는 건드리지 않는다.
- **`style:속성="글"`** 은 바인딩을 푼 글을 그 인라인 스타일 속성에 둔다. 비면 지운다. 인라인이라 스타일시트 규칙보다 앞선다.
  바인딩을 푼 값에 `;`, `{`, `}` 가 있으면 무시한다.
- `class.이름`, `style.속성`(점 표기)도 같다. XML 도구는 `class:` 를 선언되지 않은 네임스페이스 접두어로 보므로 점 표기가 낫다. [작성 검사](#작성-검사)도 `class:`/`style:` 마다 점 표기를 권한다.
- `class:`, `style:` 는 데이터가 바뀔 때만 다시 계산한다.
- **양방향 `{=경로}`**: 속성 값 전체가 `{=경로}` 이면 그 속성은 데이터 값을 따르고, 위젯(입력 칸, 체크박스, 슬라이더 등)이나 스크립트가 속성을 바꾸면
  새 값을 `document.data` 에 다시 쓴다. `checked` 와 popover 의 `open` 은 참/거짓, `<slider>`·`<number>`·`<progress>` 의 `value` 는 수, 나머지는 글로 쓴다.
  `<for>` 안의 `{=q.name}` 은 목록의 그 항목에 쓴다.
- 기본 제공·모드 값(`player.*` 등)과 계산한 목록의 항목에는 쓸 수 없다. 쓰려고 하면 경고가 남는다.
- 불러온 뒤 양방향 속성은 스크립트에 `bind:value="draft"` 로 보이고, `value` 에 지금 값이 들어 있다.

## 조립

아래 방법들은 **문서를 불러올 때 한 번** 펼쳐진다. 데이터를 따라 바뀌어야 하면 [지시자](#지시자-for-와-if)를 쓴다.

| 방법 | 쓰는 법 | |
|---|---|---|
| `<include>` | `<include src="card" title="Hi"/>` | 다른 파일을 그 자리에 넣는다 |
| `<template>` + `<use>` | `<template id="item">…</template>` `<use template="item"/>` | 한 문서 안에서 조각을 되풀이한다 |
| `<import>` + 사용자 태그 | `<import src="card.uiml" as="ui-card"/>` `<ui-card title="상점"/>` | `<component>` 파일을 태그로 쓴다 |

### include

```xml
<include src="card" title="Hi"/>
```

- `src` 는 `card` 또는 `card.uiml` 이고, `<include>` 가 적힌 파일 기준이다(중첩 include 는 불러온 파일 기준).
- 불러온 파일의 루트가 `<fragment>` 나 `<screen>` 이면 그 자식들을 넣고, 아니면 루트 요소 자체를 넣는다.
- 나머지 속성은 모두 [매개변수](#매개변수)다. `<include>` 는 문서의 루트가 될 수 없다. 서로 부르는 순환은 경고와 함께 막는다.
- `<include>`·`<use>`·컴포넌트 태그의 내용으로 다른 `<include>` 를 줄 수 있다. 안쪽 include 는 그것이 적힌 파일 기준으로 먼저 펼쳐진 뒤 slot 에 들어가고, `slot="이름"` 을 붙이면 펼친 것 전부가 `<slot name="이름"/>` 으로 간다.
- 한 문서 안에서 파일은 몇 번을 include 해도 한 번만 읽는다. XML 오류가 있는 파일은 경고도 한 번이다.
- **상한**: include·template·component 가 펼치면서 새로 만드는 노드는 문서 하나에 합쳐서 10,000개까지이고, include·use·사용자 태그는 하나마다 적어도 1로 센다(자기 자신을 쓰는 component 가 끝없이 커지지 않는다). 넘으면 남은 include·use·사용자 태그는 지우고 경고를 한 번 남긴다.

### template 과 use

```xml
<template id="item" text="기본">
  <button class="item" text="${text}"/>
</template>
<use template="item" text="A"/>
<use template="item"/>
```

template 의 속성(`id` 빼고)이 매개변수 기본값이다. template 은 정의한 자리에 그려지지 않는다.

### 매개변수

조각·template·component 의 속성 값과 글에 든 `${이름}`, `${이름:기본값}` 은 `<include>`·`<use>`·사용자 태그에 준 같은 이름의 속성으로 바뀐다.
값도 기본값도 없는 매개변수는 빈 글이 되고 경고가 남는다.
`<script>` 안의 글은 바꾸지 않으므로 `` `HP ${hp}` `` 같은 JS 템플릿 리터럴이 그대로 동작한다(`<style>` 안의 글은 바뀐다).
한 문서의 치환이 만드는 글자는 모두 합쳐 8,388,608자까지다. 단계마다 매개변수를 몇 배로 늘리는 사슬은 거기서 멈추고 경고가 한 번 나온다.

### slot

`<slot/>` 은 `<include>`·`<use>`·사용자 태그의 자식이 들어갈 자리다. 아무것도 주지 않으면 slot 안의 내용이 기본값이 된다.

```xml
<!-- template / component 안 -->
<column>
  <slot/>
  <row class="foot"><slot name="footer"><label text="(꼬리 없음)"/></slot></row>
</column>

<!-- 쓰는 쪽 -->
<ui-card>
  <label text="본문"/>
  <button slot="footer" text="확인"/>
</ui-card>
```

`slot="footer"` 가 붙은 자식은 `<slot name="footer"/>` 로 가고, 이름 없는 slot 은 나머지를 받는다. 그런 이름의 slot 이 없으면 `slot` 은 보통 속성으로 남는다
(그래서 `<item-slot slot="0">` 이 그대로 동작한다).

### 컴포넌트

컴포넌트 파일은 루트가 `<component>` 다.

```xml
<component title="제목 없음" required="body">
  <style scoped="true">.card { padding: 4; } .title { color: #FFFF55; }</style>
  <column class="card">
    <label class="title" text="${title}"/>
    <label text="${body}"/>
    <row class="foot"><slot name="footer"/></row>
  </column>
</component>
```

```xml
<screen>
  <import src="components/card.uiml" as="ui-card"/>
  <ui-card title="상점" body="어서 오세요!" class="wide">
    <button slot="footer" text="닫기" onClick="close"/>
  </ui-card>
</screen>
```

- `<component>` 의 속성은 매개변수 기본값이고, `required="a,b"` 는 꼭 줘야 하는 매개변수다.
- 태그 이름(`as`)에는 `-` 가 있어야 하고 내장·모드 태그와 겹치면 안 된다.
- 선언하지 않은 매개변수를 주거나 필수 매개변수를 빼면 [작성 검사](#작성-검사)가 알려 준다. 오타를 잡는 데 좋다.
- 컴포넌트의 뿌리 요소가 하나면, 사용자 태그에 준 `class` 와 `style` 은 그 요소에 덧붙고 `id` 는 그 요소의 것이 된다.
- 컴포넌트 안의 `<style>`, `<script>` 는 컴포넌트 파일마다 한 번 문서로 옮겨진다. 스크립트는 문서의 다른 스크립트와 같은 전역에서 돈다.
- **범위 스타일** `<style scoped="true">` 는 그 컴포넌트의 인스턴스 안에만 걸린다. 인스턴스 뿌리에 `uiux-c-<태그>` 클래스가 붙고 선택자가 그 안으로 좁혀진다.
  `@media`/`@supports` 안의 규칙도 좁혀지고 `@keyframes` 는 그대로다. 자손에 걸리므로 안에서 쓴 다른 컴포넌트의 내용에도 걸릴 수 있다.
- 컴포넌트 안에서 다른 컴포넌트를 `<import>` 할 수 있다(그 파일 기준). 서로 부르는 순환은 막는다.

## 지시자: <for> 와 <if>

지시자는 바인딩 값(`document.data`, 데이터 소스)에 따라 요소를 되풀이하거나 고른다. 값이 바뀌면 다음 그리기에서 다시 펼친다.

```xml
<screen>
  <column>
    <for each="quests" as="q" index="i" key="q.id">
      <row class="quest"><label text="{i}. {q.name}"/><progress value="{q.progress}" max="100"/></row>
    </for>
    <for-empty><label text="퀘스트 없음"/></for-empty>

    <if test="player.health &lt; 6"><label class="warn" text="위험!"/></if>
    <else-if test="player.health &lt; 12"><label text="조심"/></else-if>
    <else><label text="괜찮음"/></else>
  </column>
</screen>
```

| 태그 | 속성 | 뜻 |
|---|---|---|
| `<for>` | `each`(목록 식), `as`(기본 `item`), `index`, `key` | 목록의 항목마다 내용을 한 번씩 놓는다. 목록이 아니면 아무것도 놓지 않고 경고한다 |
| `<for-empty>` | | `<for>` 바로 뒤에 둔다. 그 목록이 비었을 때만 보인다 |
| `<if>` / `<else-if>` | `test`(식) | 처음으로 참인 가지 하나만 보인다 |
| `<else>` | | 앞 가지가 모두 거짓일 때 보인다 |

- `<for-empty>`, `<else-if>`, `<else>` 는 자기 `<for>`/`<if>` 바로 뒤에 와야 한다. 아니면 경고와 함께 무시된다.
- **자리**: 지시자 태그는 보이지 않는 표시로 남고, 펼친 요소는 그 바로 뒤의 형제가 된다. 레이아웃과 선택자(`:first-child`, `row > label`)는 표시를 없는 것으로 본다.
- **다시 펼치기**: 항목 안의 값만 바뀌면 글만 바뀐다. 개수나 `key` 가 바뀔 때만 노드를 더하거나 지운다.
  `key` 가 같은 항목은 순서가 바뀌어도 노드를 그대로 쓴다. 포커스, 입력 중인 글, 스크립트가 쥔 참조가 남는다. `key` 가 없으면 자리 번호로 맞춘다.
  `key` 가 겹치면 자리 번호로 돌아가고 경고한다.
- 안쪽 `<for>` 는 바깥 변수를 쓸 수 있다(`<for each="g.items" as="x">`). 변수 이름이 같으면 안쪽 것이 이긴다.
- 반복 변수는 인자가 있는 필터(`{q.price | fixed:2}`, `{q.name | default:'-'}`)와 `? :` 를 포함해 어느 식에서나 쓸 수 있다.
  번역 `{t:키}` 는 식이 아니므로 그대로 둔다.
- **상한**: `<for>` 하나에 1,000항목, 문서 하나에 펼친 노드 10,000개. 들어가지 않는 항목·분기는 경고를 한 번 남기고 빼 두며
  (이미 만든 블록은 그대로 둔다), 자리가 나면(문서의 다른 `<for>`/`<if>` 가 줄거나 가상 `<list>` 를 스크롤하면) 같은 갱신에서 저절로 채운다.
  긴 목록에는 가상 스크롤 `<list>` 를 쓴다([내장 태그 → list](Built-in-Tags-ko#list)).
- **스크립트**는 펼친 요소를 보통 DOM 요소로 본다(`querySelectorAll('.quest')`). `document.data` 를 바꾸면 다음 그리기에서 반영된다.
  `data-*` 는 바인딩을 푼 값으로 읽힌다(`<button data-id="{q.id}">` → `this.dataset.id`). 펼친 요소의 다른 속성에는 반복 변수가
  내부 이름(`{__uiux3.name}`)으로 보인다. 스크립트로 `<for>`, `<if>`, `<list>` 를 만들 수는 없다(`SecurityError`).

## 작성 검사

문서를 불러올 때 실수로 보이는 것을 경고로 알려 준다. 동작은 바뀌지 않는다. 잘못된 속성은 원래대로 무시된다.

- 모르는 태그와 속성, 비슷한 이름 제안: `Unknown tag <lable> (did you mean <label>?)`, `Unknown attribute 'colour' on <label> (did you mean 'color'?)`.
- 잘못된 값: 참/거짓(`frame="yes"`), 수(`<slider value="abc">`), 정수(`columns="three"`), 정해진 값(`light="flatt"`, `justify="middle"`),
  `anchor` 낱말, `<shortcut key>` 형식, 속성으로 준 CSS 값(`opacity="red"`).
  `checked`, `readonly`, `required`, `container-area` 는 HTML 처럼 읽으므로 `checked="no"` 에는 켜짐으로 읽는다는 안내가 붙는다([내장 태그](Built-in-Tags-ko#입력)).
  속성 이름을 값으로 쓰는 꼴(`checked="checked"`)은 이것들만 받고, `frame="frame"` 은 잘못된 참/거짓이다. 대소문자와 앞뒤 공백(`True`)은 작성 검사와 XSD 모두 가리지 않는다.
- 대소문자가 다른 속성 이름: 이름은 대소문자 없이 찾지만 위젯은 한 가지 철자만 읽는다. 그래서 `maxLength`, `readOnly` 는 무시될 수 있다.
  문서에 적힌 철자로 쓰거나, 내장 태그와 공통 속성은 모두 소문자로 써도 된다(`onClick`, `onclick` 은 둘 다 된다). 모드 위젯의 속성은 선언한 철자 그대로 써야 한다.
- `class:이름`, `style:속성`: XML 도구가 받는 점 표기(`class.이름`)를 쓰라는 안내.
- 모르는 필터, 선언하지 않았거나 빠진 컴포넌트 매개변수, include·template·import 의 문제.
- 받는 속성: 그 태그의 속성, [공통 속성](#공통-속성), 모든 CSS 속성 이름.
- 검사하지 않는 것: `data-*`, `aria-*`, `vanilla*`, `bind:*`, 스키마 속성(`xmlns…`, `xsi:…`), `{바인딩}`·`${매개변수}` 가 든 값,
  `<use>`/`<include>`/`<template>` 의 매개변수, 설명 없이 등록한 모드 위젯의 속성.

보이는 곳: **개발 모드**(핫리로드나 에디터를 켬)에서는 [오류 화면](Error-Overlay-ko)의 경고 배지에 파일·줄·코드와 함께 나온다. 그 밖에는 로그에만 남는다.

## XSD 스키마

[`uiml.xsd`](https://github.com/MaGyul/Better-UI-UX/blob/main/docs/schema/uiml.xsd) 에 모든 내장 태그와 속성이 들어 있다. 작성 검사와 같은 태그 목록에서
만들어지므로 둘은 서로 맞는다. 파일에 연결하면 XML 을 아는 편집기에서 자동 완성과 값 검사를 받는다.

```xml
<screen xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
        xsi:noNamespaceSchemaLocation="https://raw.githubusercontent.com/MaGyul/Better-UI-UX/main/docs/schema/uiml.xsd">
  <label text="안녕"/>
</screen>
```

- 점 표기 `class.low`, `style.width` 를 쓴다. XML 도구는 `class:` 를 선언되지 않은 접두어라며 거부한다(게임은 둘 다 받는다).
- XML 도구는 엄격한 XML 만 받는다: 식에서는 `test`/`each`/`key` 에서도 `&lt;`, `&amp;&amp;` 로 쓰고, 인라인 script·style 은 CDATA 로 감싼다.
  [VS Code 확장](VS-Code-Extension-ko#uiml-문서)의 **XML 도구가 받는 꼴로 바꾸기**가 해 준다. 게임은 두 꼴을 같게 읽는다.
- [VS Code 확장](VS-Code-Extension-ko)은 스키마를 연결하지 않아도 자동 완성과 검사를 해 준다.

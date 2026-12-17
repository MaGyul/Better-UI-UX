[English](UIML-Reference) · **한국어**

# UIML 레퍼런스

UIML(`.uiml`)은 화면과 HUD를 위한 마크업 언어입니다. 이 쪽에서는 언어 자체, 즉 파일, 속성, 이벤트, 바인딩, 식, 재사용, 지시자를 다룹니다. 태그마다 무엇을 하고 어떤 속성을 받는지는 [내장 태그](Built-in-Tags-ko)에, 스타일은 [UICSS 레퍼런스](UICSS-Reference-ko)에, 스크립트는 [스크립트](Scripting-ko)에 있습니다.

## 파일 및 루트 태그

`.uiml` 파일은 XML입니다. 루트 태그가 파일의 종류를 정합니다.

| 루트 | 파일 종류 | 쓰는 곳 |
|---|---|---|
| `<screen>` | 열 수 있는 화면(`/uiux open`, 대체한 바닐라 화면) | — |
| `<hud>` | 게임 위에 그리는 HUD 레이어([HUD](HUD-ko)) | — |
| `<fragment>` | `<include>`로 붙여 넣는 마크업 조각 | [include](#include) |
| `<component>` | `<import>`한 뒤 쓰는 사용자 정의 태그 | [컴포넌트](#컴포넌트) |

파일은 [UI 팩](UI-Packs-ko) 안에 둡니다(폴더와 상대 경로를 쓸 수 있음). 예전 방식으로는 `config/better-uiux/ui/<id>.uiml`에 둡니다(하위 폴더 없음).

요소는 128단계까지 중첩할 수 있습니다(루트가 1단계). 이 제한은 파일마다 적용되고, `<include>`, `<use>`, 컴포넌트를 펼친 뒤에도 다시 적용되므로 파일 하나하나는 괜찮아도 합친 결과가 거부될 수 있습니다. 더 깊은 문서는 처음으로 넘친 요소에서 XML 오류로 거부됩니다.

문서 안에서 다른 파일을 불러오는 태그는 세 가지입니다.

```xml
<style> .title { color: #FFFF55; } </style>   <!-- inline UICSS -->
<link rel="stylesheet" href="style.uicss"/>   <!-- rel may be left out; "style" also works -->
<script src="main.uijs"/>                      <!-- or code in the body of <script> -->
```

경로는 팩의 규칙을 따릅니다([UI 팩 → 팩 안의 경로](UI-Packs-ko#팩-안의-경로)). 스크립트는 스크립트가 켜져 있을 때만 실행됩니다([스크립트](Scripting-ko)).

### 루트 속성

| 속성 | 대상 | 의미 |
|---|---|---|
| `use` | `<screen>`, `<hud>` | 배경 레이어. 적은 순서대로 그리며 쉼표나 공백으로 구분합니다(아래 참고). 화면의 기본값은 `blur`이고, `<hud>`는 적은 것만 그리며 `blur`가 없습니다 |
| `title` | `<screen>` | 화면이 열릴 때 내레이터가 읽는 화면 제목(`{t:key}`와 바인딩 사용 가능). 없으면 대체한 화면은 원래 제목을 유지합니다 |
| `pause` | `<screen>` | `true`면 화면이 열려 있는 동안 싱글플레이 게임을 멈춥니다. 생략하면 대체한 바닐라 화면은 원래대로 하고, 그 밖의 화면은 게임을 멈추지 않습니다 |
| `hide` | `<hud>` | 이 HUD가 보이는 동안 숨길 바닐라 HUD 레이어. 예: `hide="minecraft:hotbar, minecraft:health_bar"`([HUD](HUD-ko)) |

`use` 값:

| 값 | 그리는 것 |
|---|---|
| `blur` | 지금까지 그린 것(월드, 앞의 레이어)을 흐리게 합니다 |
| `dim` | 바닐라 게임 메뉴와 같은 그라디언트로 어둡게 합니다 |
| `block:<id>` | 블록 텍스처를 타일로 깝니다: `block:minecraft:dirt`, 네임스페이스가 `minecraft`면 `block:dirt`. 타일 크기와 색은 `block-size`(기본값 32)와 `block-tint`(기본값 `#808080FF`) 속성에서 옵니다. 블록 텍스처 id만 됩니다(`file:`, `uipack:`, URL은 안 됨) |
| `panorama` | 타이틀 화면의 파노라마. 월드가 없을 때만, 블러 없이 |
| `vanilla` | 바닐라 화면을 대체할 때, 원래 화면이 그리던 배경을 그 자리에서. 블러는 들어 있지 않으므로 `use="blur, vanilla"`처럼 쓰세요 |
| `none` | 아무것도 그리지 않음(단독으로 쓰세요) |

예: `use="block:minecraft:dirt, blur"`는 흙을 깔고 그 위를 흐리게 합니다.

## 공통 속성

화면에 그려지는 요소는 모두 다음 속성을 받습니다.

| 속성 | 의미 |
|---|---|
| `id` | 고유한 이름. `#id` 선택자, 스크립트, `for="#id"` 같은 참조에 씁니다 |
| `class` | 공백으로 구분한 클래스. `.class` 선택자에 씁니다 |
| `style` | 인라인 UICSS: `style="color: red; padding: 4"` |
| `tooltip` | 마우스를 올렸을 때 보이는 글. 줄을 바꾸려면 `&#10;`을 쓰거나 `\n`이 든 번역 문자열(`{t:key}`)을 쓰세요 |
| `enabled` | `false`면 요소를 비활성화합니다. 클릭도 포커스도 안 되며 `:disabled`에 걸립니다 |
| `visible` | `false`면 요소를 숨기고 레이아웃에서 뺍니다 |
| `onClick` | 요소를 클릭했을 때 실행할 액션([이벤트와 액션](#이벤트-및-액션)) |
| `context-menu` | 오른쪽 클릭으로 열 `<popover>`의 `#id`([내장 태그](Built-in-Tags-ko)) |
| `name` | `<form>` 안에서 쓰는 칸 이름 |
| `type` | `<form>` 안에서 버튼이 하는 일: `button`, `submit`, `reset` |
| `container-area` | 켜면(`container-area`, `container-area=""`, `"true"`, HTML처럼 읽음) 대체한 컨테이너 화면의 GUI 영역에 들어갑니다([컨테이너 화면](Replacing-Vanilla-Screens-ko#컨테이너-화면)). 다른 곳에서는 아무 일도 하지 않습니다 |

**CSS 속성도 모두 XML 속성으로 쓸 수 있습니다.** `<row gap="4" background="#000">`은 스타일시트에서 그 속성을 준 것과 같습니다.
약한 것부터 강한 것 순서: 태그 기본 스타일 < XML 속성 < 스타일시트 규칙 < `style=""`.

다음 속성은 검사하지 않으며 어느 태그에나 붙일 수 있습니다.

- `data-*`: 사용자 데이터. 스크립트는 `el.dataset`으로 읽습니다.
- `aria-*`: `aria-label`, `aria-hidden` 같은 접근성 힌트([내장 태그 → 내레이터](Built-in-Tags-ko#내레이터)).
- `vanilla*`: 대체한 바닐라 화면과 연결합니다([바닐라 화면 대체](Replacing-Vanilla-Screens-ko)).

## 이벤트 및 액션

| 속성 | 일어나는 때 |
|---|---|
| `onClick` | 요소를 클릭하거나 포커스된 요소에서 Enter/Space를 눌렀을 때. `<button>`만이 아니라 모든 요소에서 됩니다. 자식을 클릭하면 가장 가까운 조상의 `onClick`이 실행됩니다. 비활성화된 요소는 받지 않습니다 |
| `onChange` | 사용자가 입력 요소의 값을 바꿨을 때 |
| `onSubmit` | `<textfield>`/`<number>`에서 Enter, `<textarea>`에서 Ctrl+Enter를 누르거나 `<form>`을 제출했을 때 |
| `onPress` | `<shortcut>`의 키를 눌렀을 때 |

값은 액션입니다.

| 형식 | 실행하는 것 |
|---|---|
| `close` | 내장 액션: 화면을 닫습니다 |
| `better_uiux:open_config` | 이 화면 위에 Better UI/UX 설정 화면을 열고, 닫으면 여기로 돌아옵니다. 서버가 연 화면에서는 안 됩니다 |
| `script:name` | 문서 스크립트의 함수 `name`([스크립트](Scripting-ko)) |
| `server:name` | 서버 API로 등록한 서버 액션([서버 동기화](Server-Sync-ko)) |
| `mymod:buy` | 모드가 등록한 액션([Java API](Java-API-ko)) |

모르는 액션이나 스크립트가 꺼져 있을 때의 `script:`는 경고만 남기고 아무것도 하지 않습니다(`hello`와 `report`는 내장 데모 화면용으로 등록되어 있습니다).

입력값은 요소의 속성(`value`, `checked`)에 들어가므로, 스크립트와 Java는 다른 속성처럼 읽으면 됩니다.

## 값 바인딩

중괄호 `{}` 안의 글자는 값으로 바뀌고 계속 최신으로 유지됩니다. 화면을 그릴 때마다 읽습니다.

| 문법 | 의미 | 예 |
|---|---|---|
| `{name}` | 데이터 값 | `text="HP {player.health}"` |
| `{path}` | 리스트와 객체 안 | `{quests.0.name}` `{quests.length}` |
| `{expression}` | 계산한 값 | `{hp / maxHp * 100}` `{hp < 6 ? 'Low' : ''}` |
| `{expression \| filter}` | 서식 | `{coins \| number}` `{ratio \| percent:1}` |
| `{t:key}` | 번역한 문자열([번역](Translations-ko)) | `{t:shop.title}` |
| `${name}` | 불러올 때 한 번 바뀌는 조각 매개변수 | [매개변수](#parameters) |
| `{=path}` | 양방향 바인딩(속성 값 전체) | `<textfield value="{=draft}"/>` |
| `class:name="expr"` / `class.name` | 클래스 켜고 끄기 | `class.low="hp &lt; 6"` |
| `style:prop="text"` / `style.prop` | 인라인 스타일 속성 하나 정하기 | `style.width="{xp}%"` |

값의 출처:

- 내장 값: `player.*`, `world.*`, `fps` 등([HUD](HUD-ko)).
- 모드: Java API로 등록한 데이터 소스([Java API](Java-API-ko)).
- 서버: `{server.key}`([서버 동기화](Server-Sync-ko)), 그리고 서버가 연 화면에 넘겨준 `{params.key}`.
- 스크립트: `document.data`([스크립트](Scripting-ko)).

내장 값이나 모드 값과 `document.data`의 키가 이름이 같으면 내장 값이나 모드 값이 이깁니다.
모르는 이름은 그대로 둡니다(`{name}`이 화면에 그대로 보임). 그래서 중괄호가 든 일반 글자도 안전합니다.

### 표현식

`{...}` 안과 지시자의 `test`, `each`, `key`에서 씁니다.

| 종류 | 문법 |
|---|---|
| 경로 | `a.b`, `a.0`(리스트 인덱스), `{a.b}`(중괄호 허용) |
| 리터럴 | 숫자, `'text'`나 `"text"`, `true` `false` `null` |
| 산술 | `+ - * / %` |
| 비교 | `== != === !== < <= > >=` |
| 논리 | `&& \|\| !`, `a ? b : c`, 괄호 |
| 필터 | `value \| name:arg`, 괄호 안에서도: `(xs \| count) > 0` |

- 빈 리스트, 빈 객체, `0`, `""`, `null`은 거짓입니다.
- 0으로 나누면 빈 값이 됩니다.
- 식은 경로 중 하나라도 아는 값일 때만 계산합니다. 아니면 글자를 그대로 둡니다(`{1 + 2}`와 `json='{"text":"Hi"}'`는 바뀌지 않음).
- `-`가 든 이름은 식에서 쓸 수 없습니다(빼기로 읽힘).
- XML은 속성 값에 `<`나 홀로 쓴 `&`를 허용하지 않습니다. `test`, `each`, `key`에서는 그대로 써도 알아서 이스케이프합니다.
  인라인 `<script>`와 `<style>`은 `<![CDATA[ … ]]>`로 감싼 것처럼 읽으므로 `a < b && c`나 `syntax: '<length>'`를 그대로 쓰면 됩니다
  (HTML처럼). 이미 `&lt;`로 쓴 글자도 `<`로 읽고, 안에 든 XML 주석 `<!-- -->`은 주석으로 남습니다. 다른 곳의 주석과 CDATA는 쓴 그대로 둡니다.
  그 밖의 곳에서는 `&lt;`와 `&amp;&amp;`를 쓰세요. XML을 검사하는 도구([스키마](#xsd-스키마), IDE)는 여전히 이스케이프한 형태를 원하므로 `&lt;`가 안전합니다.

### 필터

`{value | filter}`나 `{value | filter:arg}`로 씁니다. 이어서 쓸 수 있습니다: `{x | abs | round}`.

| 필터 | 결과 |
|---|---|
| `round[:digits]` | 반올림한 숫자(`{3.14159 \| round:2}` → `3.14`) |
| `floor` `ceil` `abs` | 숫자 |
| `fixed:digits` | 소수 자릿수를 고정한 글자(`3.142`) |
| `number[:digits]` | 천 단위 구분 기호(`1,234,567`) |
| `percent[:digits]` | ×100에 `%`(`0.457`에 `:1`이면 `45.7%`) |
| `upper` `lower` `trim` | 글자 |
| `length` | 글자, 리스트, 객체의 길이 |
| `count[:field]` | 리스트 항목 수. 필드를 주면 그 필드가 참인 항목만 셉니다(`{quests \| count:'done'}`) |
| `default:value` | 값이 없거나 빈 글자일 때 쓸 값 |
| `join[:separator]` | 리스트를 글자로(기본 구분자 `, `) |
| `json` | JSON 글자 |
| `clock` | 게임 시간(틱) → `HH:MM` |

모르는 필터는 값을 바꾸지 않고, [린트](#lint)가 알려 줍니다. 모드가 필터를 추가할 수 있습니다([Java API](Java-API-ko)).

### 속성 바인딩

```xml
<screen>
  <column gap="2">
    <label text="HP {player.health / player.maxHealth * 100 | round}%  Coins {coins | number}  {world.time | clock}"/>
    <label class="hp" class.low="player.health &lt; 6" class.crit="player.health &lt;= 2" text="{player.health}"/>
    <panel class="xp-bar" height="2" style.width="{player.xpProgress}%"/>
    <textfield value="{=draft}"/>
    <checkbox text="Sound" checked="{=opt.sound}"/>
    <slider value="{=opt.volume}" min="0" max="1" step="0.05"/>
  </column>
</screen>
```

- **`class:name="expr"`**는 식이 참인 동안 그 클래스를 붙이고 거짓이면 뗍니다. 다른 클래스(`class`나 스크립트의 `classList`에서 온 것)는 건드리지 않습니다.
- **`style:prop="text"`**는 (바인딩을 푼) 글자를 그 인라인 스타일 속성에 넣고, 비면 지웁니다. 인라인이므로 스타일시트 규칙보다 강합니다.
  `;`, `{`, `}`가 든 바인딩 값은 무시합니다.
- `class.name`과 `style.prop`(점)은 같은 것입니다. 점 형태를 쓰세요. XML 도구는 `class:`를 선언되지 않은 네임스페이스 접두사로 보며, [린트](#lint)도 `class:`/`style:`을 볼 때마다 점 형태를 권합니다.
- `class:`와 `style:`은 데이터가 바뀔 때만 다시 계산합니다.
- **양방향 `{=path}`**: 속성 값 전체가 `{=path}`이면 그 속성은 데이터 값을 따르고, 위젯(입력칸, 체크박스, 슬라이더 등)이나 스크립트가
  속성을 바꾸면 새 값을 `document.data`에 다시 씁니다. `checked`와 팝오버의 `open`은 true/false로, `<slider>`, `<number>`, `<progress>`의 `value`는 숫자로,
  나머지는 글자로 씁니다. `<for>` 안에서 `{=q.name}`은 그 리스트 항목에 씁니다.
- 내장 값과 모드 값(`player.*` 등), 계산된 리스트의 항목에는 쓸 수 없으며, 쓰려고 하면 경고를 남깁니다.
- 불러온 뒤 스크립트에서 양방향 속성은 `bind:value="draft"`로 보이고, `value`에는 현재 값이 들어 있습니다.

## 조립

아래 방법은 **문서를 불러올 때 한 번만** 펼칩니다. 데이터를 따라 바뀌는 내용에는 [지시자](#지시어-for와-if)를 쓰세요.

| 방법 | 쓰는 법 | 하는 일 |
|---|---|---|
| `<include>` | `<include src="card" title="Hi"/>` | 다른 파일을 여기에 붙여 넣습니다 |
| `<template>` + `<use>` | `<template id="item">…</template>` `<use template="item"/>` | 문서 안에서 조각을 되풀이합니다 |
| `<import>` + 사용자 태그 | `<import src="card.uiml" as="ui-card"/>` `<ui-card title="Shop"/>` | `<component>` 파일을 태그로 씁니다 |

### include

```xml
<include src="card" title="Hi"/>
```

- `src`는 `<include>`를 쓴 파일 기준으로 `card`나 `card.uiml`을 가리킵니다(중첩된 include는 포함된 파일 기준으로 찾음).
- 포함한 파일의 루트가 `<fragment>`나 `<screen>`이면 그 자식들을, 아니면 루트 요소 자체를 넣습니다.
- 다른 속성은 모두 [매개변수](#parameters)입니다. `<include>`는 문서의 최상위 루트가 될 수 없습니다. 서로 물고 도는 include는 경고와 함께 끊습니다.
- `<include>`를 다른 `<include>`, `<use>`, 사용자 태그의 내용으로 줄 수 있습니다. 먼저 (쓴 파일 기준으로) 펼친 뒤 슬롯에 넣습니다. `slot="name"`이면 펼친 결과가 모두 `<slot name="name"/>`으로 갑니다.
- 한 문서 안에서 같은 파일은 몇 번 포함하든 한 번만 읽습니다. XML 오류가 있는 파일도 한 번만 보고합니다.
- **제한**: include, template, component 펼치기를 합쳐 문서마다 새 노드를 10,000개까지 만들 수 있고, include, use, 사용자 태그는 하나당 최소 1개로 셉니다(그래서 자기를 쓰는 컴포넌트가 끝없이 돌지 않습니다). 넘으면 남은 include, use, 사용자 태그를 경고 하나와 함께 지웁니다.

### template와 use

```xml
<template id="item" text="Default">
  <button class="item" text="${text}"/>
</template>
<use template="item" text="A"/>
<use template="item"/>
```

템플릿의 속성(id 제외)은 매개변수 기본값입니다. 템플릿은 정의한 자리에 그려지지 않습니다.

### Parameters

조각, 템플릿, 컴포넌트의 속성 값과 글자 안에서 `${name}`과 `${name:default}`는 `<include>`, `<use>`, 사용자 태그의 같은 이름 속성으로 바뀝니다. 값도 기본값도 없는 매개변수는 경고와 함께 빈 글자가 됩니다.
`<script>` 안의 글자는 바꾸지 않으므로 `` `HP ${hp}` `` 같은 JS 템플릿 리터럴은 그대로 동작합니다(`<style>` 안의 글자는 바꿉니다).
한 문서의 치환 결과는 모두 합쳐 8,388,608자까지입니다. 단계마다 매개변수가 불어나는 연쇄는 여기서 경고 하나와 함께 멈춥니다.

### Slots

`<slot/>`은 `<include>`, `<use>`, 사용자 태그의 자식이 들어갈 자리를 표시합니다. 아무것도 주지 않으면 슬롯 자체의 내용이 기본값이 됩니다.

```xml
<!-- in the template / component -->
<column>
  <slot/>
  <row class="foot"><slot name="footer"><label text="(no footer)"/></slot></row>
</column>

<!-- where it is used -->
<ui-card>
  <label text="Body"/>
  <button slot="footer" text="OK"/>
</ui-card>
```

`slot="footer"`인 자식은 `<slot name="footer"/>`로 가고, 이름 없는 슬롯은 나머지를 모두 받습니다. 그 이름의 슬롯이 없으면 `slot`은 일반 속성으로 남습니다(그래서 `<item-slot slot="0">`도 그대로 됩니다).

### 컴포넌트

컴포넌트 파일의 루트는 `<component>`입니다.

```xml
<component title="Untitled" required="body">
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
  <ui-card title="Shop" body="Welcome!" class="wide">
    <button slot="footer" text="Close" onClick="close"/>
  </ui-card>
</screen>
```

- `<component>`의 속성은 매개변수 기본값입니다. `required="a,b"`는 꼭 줘야 하는 매개변수를 나열합니다.
- 태그 이름(`as`)에는 `-`가 들어가야 하고, 내장 태그나 모드 태그와 겹치면 안 됩니다.
- 컴포넌트가 선언하지 않은 매개변수를 넘기거나 필수 매개변수를 빠뜨리면 [린트](#lint)가 알려 주므로 오타를 잡을 수 있습니다.
- 사용자 태그에 준 `class`와 `style`은 컴포넌트의 루트 요소에 더해지고, 컴포넌트의 루트가 하나면 `id`도 그 요소에 붙습니다.
- 컴포넌트 안의 `<style>`과 `<script>`는 컴포넌트 파일마다 한 번만 문서로 옮겨집니다. 스크립트는 문서의 다른 스크립트와 같은 전역 스코프에서 돕니다.
- **범위 스타일** `<style scoped="true">`는 그 컴포넌트 인스턴스 안에만 적용됩니다. 인스턴스 루트에 `uiux-c-<tag>` 클래스가 붙고 선택자가 그 안으로 좁혀집니다.
  `@media`/`@supports` 안의 규칙도 범위가 좁혀지지만 `@keyframes`는 그렇지 않습니다. 자손을 대상으로 하므로, 범위 규칙이라도 안에서 쓴 다른 컴포넌트의 내용까지 닿을 수 있습니다.
- 컴포넌트는 다른 컴포넌트를 `<import>`할 수 있습니다(자기 파일 기준 경로). 서로 물고 도는 import는 끊습니다.

## 지시어: <for>와 <if>

지시자는 바인딩한 값(`document.data`, 데이터 소스)에 따라 요소를 되풀이하거나 고릅니다. 값이 바뀌면 다음 프레임에 다시 펼칩니다.

```xml
<screen>
  <column>
    <for each="quests" as="q" index="i" key="q.id">
      <row class="quest"><label text="{i}. {q.name}"/><progress value="{q.progress}" max="100"/></row>
    </for>
    <for-empty><label text="No quests"/></for-empty>

    <if test="player.health &lt; 6"><label class="warn" text="Danger!"/></if>
    <else-if test="player.health &lt; 12"><label text="Careful"/></else-if>
    <else><label text="Fine"/></else>
  </column>
</screen>
```

| 태그 | 속성 | 의미 |
|---|---|---|
| `<for>` | `each`(리스트 식), `as`(기본값 `item`), `index`, `key` | 리스트 항목마다 내용을 한 번씩 놓습니다. 값이 리스트가 아니면 경고와 함께 아무것도 보이지 않습니다 |
| `<for-empty>` | | `<for>` 바로 뒤에 두며, 리스트가 비었을 때만 보입니다 |
| `<if>` / `<else-if>` | `test`(식) | 테스트가 참인 첫 분기 하나만 보입니다 |
| `<else>` | | 앞의 분기가 모두 거짓일 때 보입니다 |

- `<for-empty>`, `<else-if>`, `<else>`는 짝이 되는 `<for>`/`<if>` 바로 뒤에 있어야 합니다. 아니면 경고와 함께 무시합니다.
- **위치**: 지시자 태그는 보이지 않는 표식으로 남고, 펼친 요소는 그 바로 뒤의 형제가 됩니다. 레이아웃과 선택자(`:first-child`, `row > label`)는 표식을 보지 않습니다.
- **갱신**: 항목 안의 값만 바뀌면 글자만 갱신합니다. 노드는 개수나 키가 바뀔 때만 더하거나 뺍니다. `key`가 같은 항목은 순서가 바뀌어도 노드를 유지하므로 포커스, 입력 중인 글자, 스크립트가 쥔 참조가 살아남습니다. `key`가 없으면 위치로 짝짓고, 중복된 키는 경고와 함께 위치로 짝짓습니다.
- 중첩된 `<for>`는 바깥 변수를 쓸 수 있습니다(`<for each="g.items" as="x">`). 이름이 같으면 안쪽 변수가 이깁니다.
- 반복 변수는 필터(`{q.price | fixed:2}`, `{q.name | default:'-'}`)나 `? :`를 포함한 모든 식에서 됩니다. 번역 토큰 `{t:key}`는 식이 아니므로 그대로 둡니다.
- **제한**: `<for>`마다 항목 1,000개, 문서마다 펼친 노드 10,000개. 넘는 항목이나 분기는 경고 하나와 함께 빼고(이미 만든 블록은 그대로 둠), 자리가 나면(문서의 다른 `<for>`/`<if>`가 줄거나 가상 `<list>`가 스크롤되면) 같은 갱신에서 채웁니다. 긴 목록에는 가상 스크롤을 하는 `<list>`([내장 태그 → list](Built-in-Tags-ko#list))를 쓰세요.
- **스크립트**: 펼친 요소는 보통 DOM 요소로 보입니다(`querySelectorAll('.quest')`). `document.data`를 바꾸면 다음 프레임에 보입니다. `data-*` 속성은 바인딩을 푼 값으로 읽힙니다(`<button data-id="{q.id}">` → `this.dataset.id`). 펼친 요소의 다른 속성에는 반복 변수가 내부 이름(`{__uiux3.name}`)으로 보입니다. 스크립트는 `<for>`, `<if>`, `<list>`를 만들 수 없습니다(`SecurityError`).

## Lint

문서를 불러올 때 게임은 실수로 보이는 것을 경고로 알려 줍니다. 동작은 바뀌지 않으며, 잘못된 속성은 전처럼 무시합니다.

- 모르는 태그와 속성, 제안과 함께: `Unknown tag <lable> (did you mean <label>?)`, `Unknown attribute 'colour' on <label> (did you mean 'color'?)`.
- 잘못된 값: 불리언(`frame="yes"`), 숫자(`<slider value="abc">`), 정수(`columns="three"`), 정해진 선택지(`light="flatt"`,
  `justify="middle"`), `anchor` 단어, `<shortcut key>` 형식, 속성으로 준 CSS 값(`opacity="red"`).
  `checked`, `readonly`, `required`, `container-area`는 HTML처럼 읽으므로 `checked="no"`에는 켜짐으로 읽힌다는 안내가 붙습니다([내장 태그](Built-in-Tags-ko#입력)).
  자기 이름을 값으로 받는 것은 이것들뿐입니다(`checked="checked"`). `frame="frame"`은 잘못된 불리언입니다. 대소문자와 앞뒤 공백은 상관없으며(`True`), 린트와 XSD 모두 같습니다.
- 대소문자가 틀린 속성 이름: 이름은 대소문자를 가리지 않고 맞추지만 위젯은 정해진 철자로 읽으므로 `maxLength`나 `readOnly`는 무시될 수 있습니다.
  문서에 적힌 철자대로 쓰거나, 내장 태그와 공통 속성은 모두 소문자로 쓰세요(`onClick`과 `onclick` 모두 됨).
  모드 위젯의 속성은 선언된 철자 그대로 써야 합니다.
- `class:name`과 `style:prop`: XML 도구가 받아들이는 점 형태(`class.name`)를 권합니다.
- 모르는 필터, 선언되지 않았거나 빠진 컴포넌트 매개변수, include, template, import의 문제.
- 모든 태그에서 받는 것: 그 태그의 속성, [공통 속성](#공통-속성), 모든 CSS 속성 이름.
- 검사하지 않는 것: `data-*`, `aria-*`, `vanilla*`, `bind:*`, 스키마 속성(`xmlns…`, `xsi:…`), `{binding}`이나 `${parameter}`가 든 값, `<use>`/`<include>`/`<template>`의 매개변수, 설명 없이 등록된 모드 위젯의 속성.

보는 곳: **개발 모드**(핫 리로드나 편집기가 켜짐)에서는 [오류 화면](Error-Overlay-ko)의 경고 배지에 파일, 줄, 코드 발췌와 함께 나옵니다.
그 밖에는 로그에만 남습니다.

## XSD 스키마

[`uiml.xsd`](https://github.com/MaGyul/Better-UI-UX/blob/main/docs/schema/uiml.xsd)는 모든 내장 태그와 속성을 기술합니다. 린트와 같은 태그 목록에서 만들어지므로 둘은 일치합니다. XML을 아는 편집기에서 자동 완성과 값 검사를 받으려면 파일을 이렇게 연결하세요.

```xml
<screen xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
        xsi:noNamespaceSchemaLocation="https://raw.githubusercontent.com/MaGyul/Better-UI-UX/main/docs/schema/uiml.xsd">
  <label text="Hello"/>
</screen>
```

- `class.low`, `style.width` 같은 점 형태를 쓰세요. XML 도구는 `class:`를 선언되지 않은 접두사로 거부합니다(게임은 둘 다 받습니다).
- XML 도구는 엄격한 XML만 받습니다. 식에서는 `test`/`each`/`key` 안에서도 `&lt;`와 `&amp;&amp;`를 쓰고, 인라인 스크립트와 스타일은 CDATA로 감싸세요. [VS Code 확장](VS-Code-Extension-ko#uiml-문서)의 **.uiml을 XML 도구에서도 유효하게 만들기**가 이 작업을 해 주며, 게임은 두 형식을 똑같이 읽습니다.
- [VS Code 확장](VS-Code-Extension-ko)을 쓰면 스키마를 설정하지 않아도 자동 완성과 검사를 받습니다.

[English](Built-in-Tags) · **한국어**

# 내장 태그

![내장 API 데모의 위젯들](images/Built-in-Tags-widgets.png)

Better UI/UX 에 들어 있는 모든 태그와 각 태그의 속성·동작이다. 그려지는 태그는 모두
[공통 속성](UIML-Reference-ko#공통-속성)(`id class style tooltip enabled visible onClick context-menu name type container-area`)과 모든 CSS 속성을 속성으로 받는다.
이벤트·바인딩·재사용·지시자 같은 언어 자체는 [UIML 레퍼런스](UIML-Reference-ko)에 있다.

`/uiux open widgets` 를 치면 이 태그들 대부분이 든 데모 화면이 열린다.

## 입력

입력 위젯의 값은 속성(`value`, `checked`)에 들어 있으므로 선택자·스크립트·Java 가 다른 속성처럼 본다.
사용자가 값을 바꾸면 `onChange` 가 실행된다. 모두 `enabled="false"` 를 받는다.

| 태그 | 속성 | 동작 |
|---|---|---|
| `checkbox` | `text` `checked` `required` `onChange` | 클릭, Enter, Space 로 `checked` 를 바꾼다 |
| `toggle` | `text` `checked` `required` `onChange` | 켜고 끄는 스위치. 값은 체크박스와 같다. 클릭, Enter, Space, ←(끄기) →(켜기) |
| `radio` | `text` `checked` `group` `required` `onChange` | 같은 `group` 안에서 하나만 켜진다 |
| `slider` | `min`(0) `max`(100) `step`(1) `value` `text` `show-value` `required` `onChange` | 끌어서 조절. 포커스가 있으면 ←/→(Shift ×10), Home/End, 휠. `text: 값` 을 보여 주고, `show-value="false"` 면 `text` 만 보인다(글에 값을 직접 넣을 때) |
| `number` | `value` `min` `max` `step`(1) `readonly` `required` `onChange` `onSubmit` | 수 입력. +/− 단추, 휠, ↑/↓(Shift ×10), Home/End(최소·최대). 친 숫자는 Enter 나 포커스를 잃을 때 범위와 간격에 맞춰 확정하고 Esc 는 취소한다. 간격에 맞지 않는 값에서 한 칸 움직이면 그 방향의 다음 맞는 값으로 간다 |
| `textfield` | `value` `placeholder` `maxlength`(256) `readonly` `required` `onChange` `onSubmit` | 한 줄 입력. 선택·복사·붙여넣기·IME 는 채팅창과 같다. Enter 는 `onSubmit` |
| `textarea` | `value` `placeholder` `rows`(4) `maxlength`(2048) `readonly` `required` `onChange` `onSubmit` | 여러 줄 입력. 긴 줄은 낱말 단위로 접고 상자는 세로로 스크롤한다(휠). Enter 는 줄바꿈, **Ctrl+Enter 는 `onSubmit`**. ↑/↓ 는 보이는 줄 단위, Home/End 는 줄의 처음·끝(Ctrl 을 누르면 글 전체) |
| `select` | `options` `values` `value` `placeholder` `required` `onChange` | 드롭다운. `options` 는 쉼표로 나눈 목록이다. `values` 를 주면 `options` 는 보여 줄 문구이고 `value` 에는 `values` 의 같은 자리 값이 들어간다. 그래서 문구를 `{t:키}` 로 번역해도 값은 그대로다. ↑/↓ 로 바로 바꾼다 |
| `color-input` | `value` `alpha` `required` `onChange` | 색 칸과 글. `#RRGGBB`(투명도가 있으면 `#RRGGBBAA`). 클릭, Enter, Space 로 고르개를 연다: 채도·명도 판, 색상 막대, `alpha="true"` 면 투명도 막대. 바깥 클릭, Esc, Enter 로 닫는다 |
| `keybind` | `value` `placeholder` `required` `onChange` | 키 하나를 받는다. 클릭, Enter, Space 로 기다리기 시작하면 다음 키(수정키 포함)가 값이 된다(`ctrl+k`, `shift+f1` — `<shortcut key>` 와 같은 형식). 기다리는 중 Esc 는 취소, Backspace/Delete 는 지우기 |

괄호 안 수는 기본값이다.

`checked`, `readonly`, `required`(그리고 `container-area`)는 HTML 처럼 읽는다. 속성이 있고 `"false"`(대소문자 무관)가 아니면 켜진 것이다. `checked`, `checked=""`, `checked="true"`, `checked="checked"` 는 모두 켜짐이다.
끄려면 속성을 빼거나 `"false"` 를 쓴다. 그 밖의 값(`checked="no"`)도 켜짐으로 읽고, [작성 검사](UIML-Reference-ko#작성-검사)가 그렇게 알린다.
한쪽 바인딩(`checked="{opt.on}"`, `readonly="{locked}"`, `required="{need}"`)은 먼저 값을 풀어 읽으므로 위젯, 폼 값, 내레이터, `el.checked` 가 데이터를 따른다.
아직 값이 없는 바인딩은 꺼짐이다. 선택자(`:checked`, `:read-only`, `:required`)는 실제 속성만 보므로 한쪽 바인딩은 꺼짐으로 본다.
스타일도 데이터를 따라야 하면 실제 속성을 쓰는 양방향 바인딩(`checked="{=opt.on}"`)을 쓴다.

`<textfield>`·`<textarea>` 의 `readonly` 는 캐럿, 선택, 복사(Ctrl+A, Ctrl+C), 보내기(`onSubmit`: Enter, textarea 는 Ctrl+Enter)를 그대로 둔다.
글 입력, 붙여넣기, 잘라내기, 지우기, 줄바꿈, IME 입력은 값을 바꾸지 않는다. 글자 키는 고칠 수 없는 바닐라 입력 칸처럼 게임으로 간다(컨테이너 화면에서 E 는 그대로 화면을 닫는다).
`:read-only` 에 맞고, `required` 검사에서 빠진다. 스크립트는 `value` 를 바꿀 수 있다.
`:read-write` 는 켜져 있고 `readonly` 가 없는 `<textfield>`·`<textarea>` 에만 맞는다. 그 밖은 모두 `:read-only` 다. `<textfield enabled="false">` 와 모든 `<number>` 도 그렇다.
선택자는 한쪽 바인딩 `readonly="{locked}"` 를 꺼짐으로 본다(위 참고). 그래서 그 칸은 `:read-write` 에 맞는다. 스타일도 따라야 하면 `readonly="{=locked}"` 로 쓴다.
포커스가 있는 칸에 `readonly` 를 붙이거나 떼면 다음 프레임부터 적용된다. 다시 누르지 않아도 글자 입력과 IME 가 켜지거나 꺼진다.

`<number>` 의 `readonly` 는 값을 그대로 둔다. 글 입력, +/− 단추, 휠, 방향키가 값을 바꾸지 않는다.
읽기 전용 칸에는 `beforeinput` 이벤트가 오지 않는다. 스크립트는 `el.readOnly` 로 읽고 쓴다.

**키보드**: Tab / Shift+Tab 으로 포커스를 옮긴다(단추도 된다. Enter 나 Space 로 누른다). Esc 는 포커스를 푼다. Tab 으로 옮긴 요소가 다 보이게 감싸는 `<scroll>`/`<list>` 가 스크롤한다.

**색**은 스타일 속성으로 바꾼다: `fill-color`(slider), `bar-color`(progress), `check-color`(checkbox, radio, toggle — toggle 은 `accent-color` 도 된다),
`border-color`, `background-color`, `color`. [UICSS 레퍼런스](UICSS-Reference-ko) 참고.

## 레이아웃과 표시

### 컨테이너

| 태그 | 속성 | 동작 |
|---|---|---|
| `panel`, `stack` | | 자식을 `anchor` 와 `x`/`y` 로 따로따로 놓는다. 겹쳐도 된다 |
| `row` | | 자식을 왼쪽에서 오른쪽으로 놓는다(flex). `gap`, `justify`, `align` 등 flex 속성이 걸린다 |
| `column` | | 자식을 위에서 아래로 놓는다(flex) |
| `grid` | `columns`(2) | 칸 배열. 열 너비와 행 높이는 그 칸의 가장 큰 자식에 맞춘다. `grid-template-columns` 등도 된다 |
| `scroll` | `direction`(`vertical`, `horizontal`) | 스크롤 컨테이너. 휠과 막대 끌기. 내용이 넘쳐도 커지지 않는다. 세로는 `column` 처럼 쌓는다. `horizontal` 은 자식을 가로로 놓고 옆으로 스크롤한다(막대는 아래, 휠도 가로, 높이는 가장 높은 자식 + 막대). 막대 모양은 `scrollbar-*` 속성 |
| `tabs` + `tab` | `tab` 의 `title` | 머리글을 눌러 탭을 바꾼다. `tab` 은 기본으로 탭 영역을 가득 채운다. `title` 이 없으면 머리글에 탭의 `id`, 그것도 없으면 "Tab N" 이 보인다 |
| `dialog` | `modal`(true) | 화면 가운데의 상자. 모달이면 뒤의 화면을 어둡게 하고(`backdrop` 색) 상자 바깥 클릭을 막는다. `modal="false"` 면 HTML 비모달 대화상자처럼 둘 다 하지 않는다 |
| `spacer` | | 빈 자리. `width="fill"`/`height="fill"` 로 형제를 밀어낸다 |
| `separator` | | 구분선. column 안에서는 가로선, row 안에서는 세로선 |

루트 태그 `<screen>`, `<hud>` 와 그 속성은 [UIML 레퍼런스 → 루트 속성](UIML-Reference-ko#루트-속성)에 있다.

### 표시

| 태그 | 속성 | 동작 |
|---|---|---|
| `label` | `text` | 글 |
| `button` | `text` | 누르는 단추. 클릭하거나 포커스가 있을 때 Enter/Space 로 `onClick` 을 실행한다 |
| `image` | `src` `uv` `tex` | 그림. `src` 는 팩 경로, 게임 텍스처(`minecraft:textures/...`), GUI 스프라이트 `sprite:`, `config/better-uiux/images` 의 `file:`([이미지·영상·소리](Images-Video-Audio-ko)). `uv="u v w h"` 는 크기가 `tex="w h"` 인 텍스처의 그 영역만 그린다. `tint` 로 물들인다 |
| `icon` | `src` 또는 `item`, `size`(16), `uv` `tex` | 정사각 아이콘. `src` 는 `image` 와 같고, `item` 을 주면 아이템 아이콘이다. `tint` 로 물들인다 |
| `item` | `item` `count` `size`(16) | 아이템 아이콘(`item="minecraft:diamond"`). 상자 크기에 맞춰 커지고 가운데에 놓인다. `count` 가 2 이상이면 인벤토리처럼 개수를 그린다 |
| `progress` | `value` `min`(0) `max`(100) `text` | 진행 막대. `value="{player.health}"` 처럼 바인딩한다 |
| `rich-text` | `text` 또는 `json`, `max-lines` `shadow` | 서버 MOTD·채팅처럼 게임 서식이 든 글: 색, 굵게, 기울임, 밑줄, 취소선, 난독화, 글꼴. `text="§a초록 §l굵게"` 또는 `json='{"text":"Hi","color":"gold"}'`. 서식이 없는 부분은 CSS `color`, 상자 너비에서 줄을 바꾸고 `max-lines` 로 줄 수를 제한한다. `shadow="false"` 면 그림자가 없다 |

`onClick` 은 어느 요소에나 붙는다. 단추를 직접 만들려면 컨테이너에 붙인다. 자식을 눌러도 `onClick` 이 있는 가장 가까운 조상이 받는다.

```xml
<screen>
  <stack onClick="script:go" width="60" height="20">
    <image src="sprite:minecraft:widget/button" width="fill" height="fill"/>
    <label text="Go" anchor="center"/>
  </stack>
</screen>
```

### 미디어와 3D

| 태그 | 속성 | 동작 |
|---|---|---|
| `video` | `src` `autoplay` `loop` `muted` `controls` `volume` `poster` `category` `playbackrate` `preservespitch` | 영상 파일을 재생한다. 속성이 없으면 자동·반복·무음으로 재생한다 |
| `audio` | `video` 와 같음 | 소리를 재생한다. `controls` 가 없으면 보이지 않고 자리도 차지하지 않는다 |
| `mc-viewer` | `light`(`3d`, `flat`, `entity`) | 스크립트가 만든 가상 마인크래프트 월드를 등각 시점으로 보여 준다. 끌어서 회전, 휠로 확대. 스크립트가 `world.attach('#id')` 로 월드를 붙인다 |

형식, 해독기, 미디어 속성 하나하나의 뜻은 [이미지·영상·소리](Images-Video-Audio-ko), 월드 만들기는 [mc-viewer](MC-Viewer-ko)에 있다.

### 대체 화면과 컨테이너 화면

`mod-widgets` 는 바닐라 화면을 대체한 화면에서만 쓸모가 있다([바닐라 화면 대체](Replacing-Vanilla-Screens-ko)).
칸 태그 `item-slot`·`item-grid`·`player-model` 은 모든 화면과 HUD 에서 쓴다. 아래 [인벤토리 칸](#인벤토리-칸)을 본다.

| 태그 | 속성 | 동작 |
|---|---|---|
| `mod-widgets` | `direction`(`column`, `row`) `fill` `mod` `exclude` | 대체한 화면에 다른 모드가 붙인 단추를 놓는 자리. `row` 는 넘치면 다음 줄로 간다. `fill="true"` 면 column 에서 위젯 너비를 자리 너비에 맞춘다. `mod`/`exclude` 는 모드 id 나 번역 키(쉼표로 구분)로 고르거나 뺀다. `gap` 기본 4 |

`container-area`(`container-area=""` 또는 `"true"`, 어느 요소에나)는 대체된 컨테이너 화면의 GUI 영역을 정한다([컨테이너 화면](Replacing-Vanilla-Screens-ko#컨테이너-화면)).

### 문서 태그

아무것도 그리지 않는 태그다. 자세한 것은 [UIML 레퍼런스](UIML-Reference-ko)에 있다.

| 태그 | 속성 | 참고 |
|---|---|---|
| `style` | `scoped` `type` | [파일과 루트 태그](UIML-Reference-ko#파일과-루트-태그), [컴포넌트](UIML-Reference-ko#컴포넌트) |
| `link` | `rel` `href` | [파일과 루트 태그](UIML-Reference-ko#파일과-루트-태그) |
| `script` | `src` `type` | [스크립트](Scripting-ko) |
| `include`, `fragment` | `src` + 매개변수 | [include](UIML-Reference-ko#include) |
| `template`, `use` | `id`; `template` + 매개변수 | [template 과 use](UIML-Reference-ko#template-과-use) |
| `slot` | `name` | [slot](UIML-Reference-ko#slot) |
| `import`, `component` | `src` `as`; 매개변수, `required` | [컴포넌트](UIML-Reference-ko#컴포넌트) |
| `for`, `for-empty` | `each` `as` `index` `key` | [지시자](UIML-Reference-ko#지시자-for-와-if) |
| `if`, `else-if`, `else` | `test` | [지시자](UIML-Reference-ko#지시자-for-와-if) |
| `shortcut` | `key` `onPress` `enabled` | 아래 [&lt;shortcut&gt;](#shortcut) |

## 인벤토리 칸

| 태그 | 속성 | 동작 |
|---|---|---|
| `item-slot` | `slot` `numbering`(`menu`, `inventory`) `frame` `items` `interactive` | 번호로 고른 칸 하나를 18×18 로 보인다. `frame="false"` 면 바닐라 슬롯 틀을 그리지 않는다(배경 그림에 틀이 있을 때). `interactive="true"` 면 누를 수 있다([아래](#인벤토리-칸-누르기)) |
| `item-grid` | `from` `count` `columns`(9) `numbering` `frame` `items` `interactive` | `from` 부터 이어진 번호의 칸 `count` 개를 18×18 격자로 보인다. 한 줄에 `columns` 칸. `items` 는 목록으로 채운다([아래](#스크립트java-가-채우는-칸)) |
| `player-model` | `scale`(30) | 바닐라 인벤토리처럼 그린 플레이어 모델 |

```xml
<hud hide="minecraft:hotbar">
  <item-grid anchor="bottom" y="-2" numbering="inventory" from="0" count="9"/>
</hud>
```

### 쓰는 곳

모든 화면과 HUD 에서 쓴다. 하는 일은 문서가 있는 곳에 따라 다르다.

| 곳 | 아이템과 툴팁 | 클릭 | `player-model` |
|---|---|---|---|
| 대체된 컨테이너 화면([컨테이너 화면](Replacing-Vanilla-Screens-ko#컨테이너-화면)), 그 메뉴의 칸 | 바닐라 슬롯이 칸으로 옮겨 온다. 아이템, 강조, 툴팁, 든 아이템은 바닐라가 그리고 태그는 틀만 그린다 | 바닐라(끌기, Q, 숫자키 …) | 마우스를 본다 |
| 대체된 컨테이너 화면, 그 메뉴에 없는 `numbering="inventory"` 칸(상자의 갑옷·왼손) | 태그가 플레이어 자신의 아이템과 툴팁을 그린다 | 안 된다 | — |
| 팩 화면, 서버가 연 화면, 대체된 메뉴 화면(일시정지, 옵션 …), 바닐라 상자 위에 연 화면 | 태그가 플레이어 자신의 인벤토리(열린 상자가 아니다)와 바닐라 아이템 툴팁을 그린다 | `interactive="true"` 칸만. 열린 상자 위에서는 안 된다([아래](#인벤토리-칸-누르기)) | 마우스를 본다 |
| HUD | 태그가 아이템을 그린다. 툴팁은 없다 | 안 된다 | 정면을 본다. HUD 마우스 키를 누르고 있는 동안은 커서를 본다 |
| 인게임 에디터 | 태그가 아이템을 그린다. 툴팁은 없다 | 안 된다 | 정면을 본다 |
| 월드 밖(타이틀, 월드 목록) | 빈 틀 | 안 된다 | 그리지 않는다 |

태그가 직접 그리는 아이템은 진짜 스택이다. 개수, 내구도 막대, 쿨다운이 바닐라 인벤토리처럼 보인다. 빈 갑옷·왼손 칸에는 바닐라의 빈 칸 아이콘이 보인다.
아이템은 프레임마다 읽으므로 스크립트 없이도 줍기와 옮기기를 따른다.

대체된 컨테이너 화면 밖에서 이 태그는 보이기만 한다. 누르면 그 둘레의 요소가 받고, 스크립트는 평소처럼 포인터 이벤트를 받는다.
`el.click()` 은 칸을 누르지 않는다. 스크립트로 아이템을 옮기려면 [`uiux:inventory`](Script-Modules-ko#uiuxinventory)를 쓴다.

### 칸 번호

기본(`numbering="menu"`)은 **메뉴 칸 번호**다. 대체된 컨테이너 화면에서는 그 화면의 메뉴다. 그 밖에서는 늘 플레이어 자신의 인벤토리 메뉴다.
화면 아래에 상자가 열려 있어도 그렇다. `uiux:inventory` 는 늘 열린 메뉴에 번호를 붙인다.
그래서 두 번호가 같은 것은 대체된 컨테이너 화면이거나 다른 컨테이너가 열려 있지 않을 때뿐이다.

| 메뉴 | 칸 |
|---|---|
| 플레이어 인벤토리(`InventoryMenu`) | 0 제작 결과, 1-4 2×2 제작 칸, 5-8 갑옷(머리에서 발), 9-35 주 인벤토리, 36-44 핫바, 45 왼손 |
| 상자, 통 … (R 줄) | 0 부터 9R-1 까지 상자, 그다음 주 인벤토리 27칸, 그다음 핫바 9칸. 3줄 상자: 0-26 상자, 27-53 주 인벤토리, 54-62 핫바 |
| 화로, 용광로, 훈연기 | 0 재료, 1 연료, 2 결과, 3-29 주 인벤토리, 30-38 핫바. 갑옷·왼손 칸은 없다 |

`numbering="inventory"` 면 번호는 **플레이어 인벤토리**의 칸이다. 어느 메뉴에서나 같다.

| 번호 | 칸 |
|---|---|
| 0-8 | 핫바, 왼쪽부터. 고른 칸은 `{player.slot - 1}` |
| 9-35 | 주 인벤토리, 윗줄부터 |
| 36, 37, 38, 39 | 발, 다리, 가슴, 머리. 바닐라 순서(머리부터)로 놓으려면 39, 38, 37, 36 으로 쓴다 |
| 40 | 왼손 |

태그는 그 인벤토리 칸을 가진 메뉴 칸을 찾는다. 그래서 "플레이어 인벤토리" 묶음 하나를 인벤토리 화면, 상자, 화로, 팩 화면, HUD 에서 같이 쓴다.

```xml
<column gap="4">
  <item-grid numbering="inventory" from="9" count="27"/>
  <item-grid numbering="inventory" from="0" count="9"/>
</column>
```

- 같은 번호라도 두 체계에서 다른 칸이다. `<item-grid from="9" count="27">` 가 주 인벤토리인 것은 인벤토리 화면뿐이다.
  3줄 상자에서는 상자 안에서 시작하고, 화로에서는 여섯 칸 밀린다.
- 2×2 제작 칸과 결과에는 인벤토리 번호가 없다. 메뉴 번호 0-4 를 쓴다.
- 플레이어 칸이 플레이어 인벤토리를 바로 쓰지 않는 모드 컨테이너(예: NeoForge 아이템 핸들러)에서는 `numbering="inventory"` 가 경고를 하나 낸다.
  그 칸은 아이템을 보이기만 하고, 그 메뉴 자신의 플레이어 칸은 놓이지 않는다. 그런 컨테이너에는 메뉴 번호를 쓴다.

### 값과 바인딩

- `slot`·`from`·`count`·`columns`·`numbering` 에는 `{바인딩}`·식·`<for>` 변수를 쓸 수 있다(예: `count="{rows * 9}"`,
  `<for each="{list}" index="i"><item-slot slot="{i}"/></for>`). 식에는 빈칸을 넣는다(`{player.slot - 1}`, `{start + 9}`).
- 대체된 컨테이너 화면의 문서에는 `{menu.size}`(모든 칸), `{menu.containerSlots}`(플레이어 인벤토리가 아닌 칸), `{menu.rows}`(상자 줄 수, 다른 메뉴는 0)도 있다.
  그래서 문서 하나가 1-6줄 상자에 모두 맞는다: `<item-grid count="{menu.containerSlots}"/>`. 다른 문서에는 이 값이 없어 그런 `count` 는 0 이 된다.
- `count` 는 번호 체계의 칸 수로 자른다. 대체된 컨테이너 화면은 그 메뉴의 칸 수, 그 밖은 46, `numbering="inventory"` 는 41 이다. `columns` 는 1-64 로 자른다.
  `count` 가 그 칸 수를 넘거나 `columns` 가 64 를 넘으면 경고를 하나 낸다. 음수 `count`(0 으로 자른다)와 1 보다 작은 `columns`(1 로 자른다)는 경고 없이 자른다.
- `from` 은 자르지 않는다. 번호가 체계 밖인 칸은 비어 있고 자리는 지킨다. `from="-2"` 면 슬롯 0 이 세 번째 칸에 놓인다(경고 없음.
  끝을 넘는 번호만 경고한다). `slot` 이 없거나 숫자가 아니거나 체계 밖인 `<item-slot>` 은 빈 틀을 그리고 경고를 하나 낸다.
- `<player-model>` 의 `scale` 은 1-200 으로 자르고 경고한다. 이 태그에서는 모델 크기다. CSS `scale` 변환이 아니다.

### 대체된 컨테이너 화면에서

바닐라 슬롯은 프레임마다 문서가 칸을 그린 자리를 따른다. 칸은 조상의 이동을 따르고, 크기·회전은 변환된 칸 가운데로 어림한다(경고 한 번).
다음 칸은 쓸 수 없어 그 슬롯이 화면 밖으로 간다: 숨은 칸(자신이나 조상의 `display: none`, `visible="false"`, 비활성 탭·닫힌 대화상자, `visibility: hidden`, 자신이나 조상의 `opacity: 0`. 반투명한 칸은 슬롯을 그대로 쓰고 아이템을 반투명하게 그린다.
애니메이션·전환·`:hover`/`:focus` 규칙이 정한 값도 따른다), `<scroll>`·`<list>`·`overflow: hidden` 조상에 잘린 칸(반쯤 보이는 칸도 잘린 것으로 본다),
칸 가운데에서 그 위에 그려진 상자가 마우스를 받고 무언가(배경, 버튼, 글, 그림, 위젯)를 칠하는 칸. 가려진 칸은 요소마다 경고를 하나 남긴다.
배경 없는 배치용 상자(버튼만 놓는 겹친 줄 등)는 아래 칸을 가리지 않는다. 칸 위 장식에는 `pointer-events: none` 을 쓴다.

- 보이는 두 칸이 같은 슬롯을 가리키면 먼저 것(`<item-slot>` 이 `<item-grid>` 보다 먼저, 그다음 문서 순서)이 갖는다. 다른 칸은 비고 경고가 난다.
- `<screen vanilla-slots="true">` 에서는 바닐라가 모든 슬롯을 제자리에 둔다. 메뉴의 칸은 틀만 그리고 경고한다. 메뉴에 없는 `numbering="inventory"` 칸은
  여전히 플레이어의 아이템을 보인다.
- 숨긴 `container-area` 요소는 GUI 영역에 들지 않는다([컨테이너 화면](Replacing-Vanilla-Screens-ko#컨테이너-화면)).

### 툴팁

칸 요소나 그 조상에 `tooltip` 속성이 있으면 그 툴팁을 보이고 바닐라 아이템 툴팁은 띄우지 않는다. `tooltip=""` 은 바닐라 툴팁만 끈다.
속성이 없으면 바닐라 아이템 툴팁이 그대로 뜬다. 열린 드롭다운, 모달 대화상자, popover 아래에서는 바닐라 툴팁이 뜨지 않는다.
대체된 컨테이너 화면 밖에서는 실제 마우스가 칸 위에 있고 문서가 맨 위 화면일 때만 아이템 툴팁을 보인다(그래서 HUD 에서는 뜨지 않는다).

### player-model

모델은 마우스를 본다. 마우스가 없는 곳(인게임 에디터, 오류 패널 아래, HUD 마우스 키를 누르지 않은 HUD)에서는 정면을 본다. 조상의 이동과 같은 비율 확대(`translate`, `scale`)는 따른다.
조상이 돌거나 기울거나 뒤집히거나 한쪽만 커지면 그리지 않고 경고를 하나 낸다. 플레이어가 없으면(타이틀 화면) 그리지 않는다.
이동·확대한 상자가 화면보다 크면(큰 CSS `scale`·`width`·`height`) 그것도 그리지 않고 경고를 하나 낸다. 바닐라가 그만한 그림을 만들기 때문이다.

### 인벤토리 칸 누르기

대체된 컨테이너 화면 밖에서 `interactive="true"` 칸은 바닐라 인벤토리처럼 누를 수 있다: 왼쪽 클릭은 스택을 집거나 내려놓고,
오른쪽 클릭은 절반이나 하나, Shift+클릭은 단축바와 인벤토리 사이로 스택을 옮긴다. 아이템을 든 채 칸 위를 끌면 고르게(왼쪽 단추) 또는 한 칸에 하나씩(오른쪽 단추) 나누고,
칸을 더블 클릭하면 같은 아이템을 모은다(Shift 와 함께면 모두 옮긴다). 든 아이템은 마우스에 그려지고 마우스 아래 칸은 강조된다. 끌기는 여러 `interactive` 요소에 걸쳐서도 된다.
칸 위에서 버리기 키(Q)는 하나를, Ctrl+Q 는 스택 전부를 버린다. 빈손이면 단축바 키(1-9)와 왼손 키(F)가 그 칸을 단축바 칸이나 왼손과 바꾼다(마우스 단추에 묶은 키도).
아이템을 들고 바깥을 누르면 버린다(왼쪽 = 스택, 오른쪽 = 하나). 바깥은 보이는 `container-area="true"` 요소들 밖이고, 그런 요소가 없으면 아무 요소도 맞지 않는 빈 곳이다(칸 사이나 패널 위는 바깥이 아니다).

```xml
<item-grid numbering="inventory" from="0" count="9" interactive="true"/>
<item-grid numbering="inventory" from="9" count="27" interactive="true"/>
```

- 맨 위 화면이 이 팩 화면이고, 인게임 에디터가 닫혀 있고, 열린 메뉴가 플레이어 인벤토리이고(열린 상자 위가 아니다), 플레이어가 살아 있고,
  관전자·크리에이티브가 아니고, 싱글플레이가 일시정지되지 않았을 때만 누름이 간다. 아니면 칸은 아이템을 보이기만 한다.
- 대체된 메뉴 화면(일시정지, 옵션 …)은 팩을 `[screens] packs` 에 이름으로 적었거나 모드 jar 팩일 때만 누름을 받는다. `"*"` 로만 켠 팩은 받지 않는다([켜기](Replacing-Vanilla-Screens-ko#켜기)).
  대체된 컨테이너 화면에서는 이 속성이 효과가 없다(경고 하나): 슬롯의 누름은 이미 바닐라가 받는다.
- `items` 로 채운 칸에서도 효과가 없다(경고 하나): 그 누름은 `slotclick` 이벤트다([아래](#스크립트java-가-채우는-칸)).
- 제작 결과와 2×2 제작 칸(메뉴 번호 0-4)은 누를 수 없다. 가운데 단추(크리에이티브 집기)는 지원하지 않는다.
- 키는 문서가 쓰지 않았을 때만 칸에 간다: 포커스가 있는 입력 칸, `<shortcut>`, `preventDefault()` 를 부른 `keydown` 처리기가 먼저 가져간다.
- 스크립트는 `pointerdown` 에서 `preventDefault()` 로 누름을 막을 수 있다. 스크립트가 칸을 직접 누를 수는 없다.
- 화면이 스스로 닫히면(부모 화면 없는 Esc, `screen.close()`) 든 아이템은 인벤토리로 돌아간다.

### 스크립트·Java 가 채우는 칸

`items="{바인딩}"` 이면 인벤토리 대신 문서의 목록을 칸에 보인다. 게임 인벤토리는 건드리지 않는다:
누름을 알려 주기만 하고, 옮기기·쌓기·사기 같은 규칙은 스크립트나 모드가 목록을 바꿔서 한다.

```xml
<item-grid items="{shop.items}" count="9" columns="9"/>   <!-- from = 목록의 시작 번호(0), count = 칸 수(기본: 목록 끝까지) -->
<item-slot items="{shop.items}" slot="2"/>                <!-- slot = 목록 번호(0) -->
```

```js
document.data.shop = { items: [
  { id: 'minecraft:diamond_sword', name: 'Excalibur', enchanted: true },
  null,                                      // 빈 칸
  'minecraft:apple',                         // id 만: 1개
  { id: 'minecraft:emerald', count: 12, damage: 0 },
] };
document.querySelector('item-grid').addEventListener('slotclick', e => console.log(e.index, e.button, e.shift, e.item));
```

- 원소: `null`(빈 칸), 아이템 id, 또는 `{id, count, name, enchanted, damage}`. Java 에서는 `ItemStack` 도 된다: `doc.set("shop.items", List.of(...))`
  나 바인딩·데이터 소스. 모르는 id 는 빈 칸이고 경고를 한 번 낸다. 1024개까지.
- 인벤토리 칸처럼 그린다: 개수, 내구도 막대, 인챈트 광택, 마우스를 올리면 바닐라 툴팁, `opacity` 로 흐려짐.
- 칸을 누르면 스크립트에 `slotclick`(목록의 `index`, DOM 처럼 0 왼쪽·1 가운데·2 오른쪽인 `button`, `shift`, 준 그대로의 `item`, 버블링), Java 에 `UiEvent.Type.SLOT_CLICK`
  (`ev.slot()`, `ev.button()`, `ev.shift()`, `ev.item()`)이 간다. 칸 사이를 누르면 뒤의 요소가 받는다.
- 게임 인벤토리는 바뀌지 않는다. 처리기 안에서 목록을 직접 바꾼다:
  - `e.setItem(값)` 은 `items` 바인딩이 가리키는 목록에서 누른 칸을 바꾼다(`document.data` 를 다시 넣지 않아도 되고, 목록 끝보다 뒤면 빈 칸으로 늘어난다).
  - 문서에는 이 칸들 사이에서 아이템을 옮기는 **가상 커서**가 있다: `e.carried` / `e.setCarried(값)`, 어디서나 `document.slotCursor`.
    아이템이 든 동안 마우스를 따라 그려지고 칸 툴팁은 감춰진다. 화면이 닫히면 비워지며, 아이템을 되돌리는 것은 스크립트 몫이다.
  - Java: `ev.carried()`, `ev.setCarried(v)`, `ev.setItem(v)`, `doc.slotCursor()` / `doc.setSlotCursor(v)`. `setItem` 은 스크립트 데이터 경로에 쓰고, Java 바인딩이 준 바꿀 수 있는 `List` 는 제자리에서 고친다.
- **`pickup="true"`** 면 스크립트 없이 바닐라처럼 집고 놓는다: 왼쪽 클릭은 집기·놓기·같은 아이템 합치기(묶음 최대까지)·바꾸기, 오른쪽 클릭은 절반 집기·하나 놓기.
  Shift+클릭은 이벤트만 보낸다. `slotclick` 뒤에 돌고 `e.preventDefault()` 로 막는다. 같은 문서의 데이터 칸끼리만 오간다.
  - 아이템을 든 채 같은 격자의 칸들을 **끌고** 떼면 왼쪽은 고르게 나누고 오른쪽은 하나씩 둔다(바닐라처럼). 끄는 동안 칸에 결과가, 커서에 남을 개수가 보인다.
    스크립트에 `slotdrag`(끈 순서대로의 `indices`, `button`, `carried`, `setCarried()`), Java 에 `UiEvent.Type.SLOT_DRAG`(`ev.slots()`). `e.preventDefault()` 로 나누기를 막는다.
  - **더블 클릭**: 묶음을 눌러 집고 250ms 안에 다시 누르면 문서의 `pickup="true"` 칸 전부에서 같은 아이템을 묶음 최대까지 모은다(덜 찬 칸 먼저).
    두 번째 누름은 `detail` 2 인 `slotclick`(Java `ev.detail()`).

```html
<item-grid items="{bag}" count="9" pickup="true"/>
```
- 대체된 컨테이너 화면에서도 이 요소는 메뉴 슬롯에 쓰이지 않는다.
- 목록 길이가 바뀌면 `count` 를 적는다: 격자 크기는 배치할 때 잰다.

### 한계

- 대체된 컨테이너 화면 밖에서는 `interactive="true"` 칸만 누름을 받고, 가운데 단추 말고는 바닐라 인벤토리와 같다([인벤토리 칸 누르기](#인벤토리-칸-누르기)). 인벤토리 입력이 모두 필요하면 컨테이너 화면을 대체한다.
- 아이템은 `opacity` 로 흐려진다(개수·내구도 막대도). 모델은 `opacity` 를 따르지 않고, 둘 다 `filter` 를 따르지 않는다.
- 아이템을 주울 때 핫바의 "통통" 애니메이션이 없다.
- `<item-grid>` 의 클릭 처리기에서 칸은 `from + floor(offsetY / 18) * columns + floor(offsetX / 18)` 이다. `offsetX`/`offsetY` 는 CSS 변환을 따르지 않는다.
- 다른 모드(레시피 뷰어, 정렬 모드)는 팩 화면의 칸을 모른다.

## <list>

가상 스크롤 목록이다. `scroll` 과 `<for>` 를 합친 것으로, 보이는 줄(위아래 3줄 여유 포함)만 만들고 위아래는 빈 자리로 채워 스크롤 길이를 맞춘다.
1,000항목 상한이 없다.

```xml
<screen>
  <list each="players" as="p" index="i" key="p.uuid" item-height="12" width="200" height="120">
    <row class="player"><label text="{i}. {p.name}"/></row>
  </list>
</screen>
```

| 속성 | 뜻 |
|---|---|
| `item-height` | **꼭 필요하다.** 모든 줄의 높이(px, 모든 줄이 같은 높이). 없거나 잘못되면 16 으로 두고 경고한다 |
| `each` `as` `index` `key` | [`<for>`](UIML-Reference-ko#지시자-for-와-if) 와 같다 |

- 줄의 뿌리 요소에 `height` 가 없으면 `item-height` 가 그 높이가 된다. 줄 사이 간격은 줄 안 여백(padding)으로 준다. `gap` 을 쓰면 스크롤 길이가 어긋난다.
- 스크롤하면 계속 보이는 줄은 노드를 그대로 쓰고 가장자리 줄만 새로 만들거나 지운다(`key` 로, 없으면 자리 번호로 맞춘다).
- 스크롤 막대, 휠, `scrollbar-*` 스타일은 `scroll` 과 같다.

## <popover>, 오른쪽 클릭 메뉴, 토스트

### popover

```xml
<screen>
  <button id="more" text="..." onClick="script:toggleMenu"/>
  <popover id="menu" for="#more" placement="bottom" open="{=menuOpen}">
    <button text="복사" onClick="script:copy"/>
    <button text="삭제" onClick="script:remove"/>
  </popover>
</screen>
```

| 속성 | 뜻 |
|---|---|
| `open` | `true` 일 때만 보인다(빈 값이나 `open` 도 연 것으로 본다). 양방향 `open="{=x}"` 도 된다 |
| `for` | 붙을 요소의 선택자(예: `#more`). 없으면 화면 가운데에 뜬다 |
| `placement` | 그 요소의 어느 쪽: `bottom`(기본), `top`, `left`, `right` |

- 자식은 `column` 처럼 세로로 쌓인다(메뉴). 기본 상자 모양(어두운 배경, 테두리, 여백)이 있다.
- 화면 밖으로 나가면 반대쪽으로 뒤집고, 그래도 넘치면 화면 안으로 민다.
- **바깥을 누르거나 Esc** 를 누르면 닫힌다(`open="false"`, 양방향이면 데이터도). 붙은 요소를 누르는 것은 바깥으로 치지 않는다. 그 요소의 `onClick` 이 여닫는다.
- 스크립트에서 열기: `el.showPopover()`, `hidePopover()`, `togglePopover()`. 열고 닫힐 때 `toggle` 이벤트가 온다(`event.newState` 는 `open` 또는 `closed`).
- **문서를 만들 때 popover 는 문서 맨 끝으로 옮겨진다.** 그래서 맨 위에 그려지고 `scroll` 에 잘리지 않지만, 선택자에서 부모가 바뀐다.
  `.toolbar .menu .item` 대신 `#menu .item` 처럼 쓴다. `<for>` 안에서 만든 popover 는 옮기지 않는다.

### 오른쪽 클릭 메뉴

어느 요소에든 `context-menu="#id"` 를 달면 그 요소(또는 자식)를 오른쪽 클릭할 때 그 popover 가 마우스 자리에 열린다.

```xml
<screen>
  <panel context-menu="#ctx" width="100" height="60"/>
  <popover id="ctx"><button text="새로 고침" onClick="script:refresh"/></popover>
</screen>
```

### 토스트

스크립트에서 띄우는 짧은 알림: `document.toast('저장했습니다', {type: 'success', duration: 2000})`.

- 화면 오른쪽 위에 쌓이고(최대 5개, 넘치면 오래된 것부터 빠진다) 시간이 지나면 흐려지며 사라진다. 누를 수 없다.
- `type`: `info`(기본), `success`, `warn`(또는 `warning`), `error` — 강조 색이 바뀐다.
- `duration` 은 밀리초. 기본 3초, 최대 30초.

## <form>

```xml
<screen>
  <form onSubmit="script:save" gap="4">
    <textfield name="name" required="true" placeholder="이름"/>
    <number name="age" value="20" min="0" max="120"/>
    <toggle name="news" text="소식 받기"/>
    <row gap="4"><button type="submit" text="저장"/><button type="reset" text="되돌리기"/></row>
  </form>
</screen>
```

`form` 은 자식을 `column` 처럼 쌓고, 안에 든 입력 중 `name` 이 있는 것의 값을 모은다
(`textfield textarea number slider select checkbox toggle radio color-input keybind`. 안쪽에 든 다른 폼의 입력은 빼고).

| 입력 | 값 |
|---|---|
| `textfield` `textarea` `select` `color-input` `keybind` | 글 |
| `number` `slider` | 수(수가 아니면 빈 값) |
| `checkbox` `toggle` | 참/거짓. `value` 가 있으면 켜졌을 때 그 글, 꺼지면 빠진다 |
| `radio` | 같은 `name` 중 켜진 라디오의 `value`(없으면 `text`) |

**보내기**: `<button type="submit">`, 또는 폼 안 칸에서 Enter(그 칸에 자기 `onSubmit` 이 없을 때).

1. `required`(`required=""`, `"true"`, `"required"`)이고 켜져 있는 입력이 비어 있으면(체크박스는 꺼짐, 라디오는 그 이름 중 켜진 것이 없음) 보내지 않는다. 그 입력에
   `aria-invalid="true"`(선택자 `:invalid`)를 달고 첫 번째에 포커스를 준다. 고치는 즉시 표시가 풀린다.
   `required` 는 위에 적은 모든 입력에서 동작하고, 작성 검사와 XSD 도 모두에서 받는다. `readonly` 인 글 칸은 HTML 처럼 검사에서 빠진다.
   `:required`, `:optional` 도 같은 규칙을 따른다.
2. 다 맞으면 스크립트에 `submit` 이벤트가 간다. `event.detail` 이 값이고, `event.preventDefault()` 로 막을 수 있다.
3. 그 뒤 폼의 `onSubmit` 액션이 실행된다.

**되돌리기**: `<button type="reset">` 은 모든 입력을 화면을 열었을 때의 값으로 되돌리고 `:invalid` 표시를 지운다. 양방향(`{=경로}`) 입력이면 데이터도 되돌아간다. 스크립트에는 `reset` 이벤트가 간다.

`type` 이 없는(또는 `type="button"`) 단추는 둘 다 하지 않고 `onClick` 만 실행한다. submit·reset 단추도 `onClick` 을 먼저 실행한다.

## <shortcut>

```xml
<screen>
  <shortcut key="ctrl+s" onPress="script:save"/>
  <shortcut key="F1" onPress="script:help"/>
  <shortcut key="escape" onPress="close"/>
</screen>
```

| 속성 | 뜻 |
|---|---|
| `key` | 수정키와 키 하나를 `+` 로 잇는다 |
| `onPress` | `onClick` 과 같은 액션(`script:이름`, `close`, `server:이름`, 모드 액션) |
| `enabled` | `false` 면 쉰다. 바인딩을 쓸 수 있다(`enabled="{dirty}"`). 아직 값이 없는 바인딩은 꺼짐으로 본다 |

- 수정키: `ctrl`(`control`), `shift`, `alt`(`option`), `meta`(`cmd`, `command`, `super`).
- 키(대소문자 무관): 글자·숫자(`s`, `1`), `F1`~`F12`, `Enter`, `Tab`, `ArrowUp`, `Delete` 같은 키 이름, `KeyS`, `Digit1` 같은 키 코드.
  줄임말 `esc space up down left right del return plus`(`ctrl++` 도 Ctrl 과 더하기다).
- 글자 키는 `shift` 를 적지 않으면 Shift 와 상관없이 맞는다. 그 밖의 키는 Shift 까지 똑같아야 한다.
- 포커스된 위젯이 키를 먼저 쓴다. **무언가에 포커스가 있으면**(글을 치는 중일 수 있다) Ctrl, Alt, Meta 가 붙은 단축키만 동작한다.
- 화면에 자리를 차지하지 않으니 어디에 두어도 된다. 여러 개가 맞으면 문서 순서로 처음 것 하나만 실행한다.

## 내레이터

게임 설정에서 내레이터를 켜면, **포커스가 옮겨질 때**(Tab, 클릭)와 **누를 수 있는 것에 마우스가 올라갈 때**(단추, `onClick` 이 있는 요소, 입력 위젯) 그 요소를 읽는다.

- 읽는 글: 이름, 역할, 상태. 예: `소리, 체크 상자, 켜짐`, `음량, 슬라이더, 30`.
- 이름은 `aria-label`, `text` 나 자식 label·button 의 글, `placeholder`, `tooltip` 중 처음 있는 것이다. 게임 서식 코드(`§`)는 뺀다.
- 역할: 버튼, 체크 상자(toggle 포함), 라디오 버튼, 슬라이더(number 포함), 입력 칸(textarea 포함), 목록(select). 상태: 켜짐/꺼짐, 또는 지금 값.
- 그림만 있는 단추에는 이름을 단다: `aria-label="설정 열기"`. `aria-hidden="true"` 인 요소와 그 안의 것은 읽지 않는다.

## Java API

모드는 입력 값을 읽고 바꾸고, 변경 이벤트를 듣고, popover 를 열고, 토스트를 띄우고, 폼을 읽고 보내고, 내레이터로 가는 글을 바꿀 수 있다.
속성 설명과 함께 자기 태그를 등록하면 작성 검사와 스키마도 그 태그를 안다. [Java API](Java-API-ko) 참고.

## 아직 안 되는 것

- `<list>` 뒤의 `<for-empty>` 는 동작하지 않는다.
- 스크립트로 `<list>` 를 만들 수는 없다.

[English](Built-in-Tags) · **한국어**

# 내장 태그

![내장 API 데모의 위젯들](images/Built-in-Tags-widgets.png)

Better UI/UX에 들어 있는 모든 태그와 각 태그의 속성, 동작입니다. 그려지는 태그는 모두
[공통 속성](UIML-Reference-ko#공통-속성)(`id class style tooltip enabled visible onClick context-menu name type container-area`)과 모든 CSS 속성을 XML 속성으로 받습니다.
이벤트, 바인딩, 재사용, 지시자 같은 언어 자체의 내용은 [UIML 레퍼런스](UIML-Reference-ko)에 있습니다.

`/uiux open widgets`를 실행하면 이 태그들 대부분이 들어 있는 데모 화면이 열립니다.

## 입력

입력 요소의 값은 속성(`value`, `checked`)에 들어 있으므로 선택자, 스크립트, Java 모두 다른 속성처럼 봅니다.
사용자가 값을 바꾸면 `onChange`가 실행됩니다. 모든 입력 요소가 `enabled="false"`를 받습니다.

| 태그 | 속성 | 동작 |
|---|---|---|
| `checkbox` | `text` `checked` `required` `onChange` | 클릭, Enter, Space로 `checked`를 켜고 끕니다 |
| `toggle` | `text` `checked` `required` `onChange` | 체크박스와 같은 값을 갖는 켜기/끄기 스위치. 클릭, Enter, Space. ←는 끄고 →는 켭니다 |
| `radio` | `text` `checked` `group` `required` `onChange` | 같은 `group`의 라디오 중 하나만 켜집니다 |
| `slider` | `min`(0) `max`(100) `step`(1) `value` `text` `show-value` `required` `onChange` | 끌거나, 포커스된 상태에서 ←/→(Shift는 ×10), Home/End, 마우스 휠. `text: value`로 표시하며, `show-value="false"`면 `text`만 보입니다(글에 이미 값을 넣었을 때) |
| `number` | `value` `min` `max` `step`(1) `readonly` `required` `onChange` `onSubmit` | +/− 버튼, 휠, ↑/↓(Shift는 ×10), Home/End(최솟값/최댓값)가 있는 숫자 칸. 입력한 숫자는 Enter를 누르거나 포커스가 떠날 때 범위와 단계에 맞춥니다. Esc는 취소합니다. 단계에서 벗어난 값에서 한 단계 움직이면 그 방향의 다음 유효한 값으로 갑니다 |
| `textfield` | `value` `placeholder` `maxlength`(256) `readonly` `required` `onChange` `onSubmit` | 한 줄 입력칸. 선택, 복사/붙여넣기, IME가 채팅창과 같이 동작합니다. Enter는 `onSubmit`을 실행합니다 |
| `textarea` | `value` `placeholder` `rows`(4) `maxlength`(2048) `readonly` `required` `onChange` `onSubmit` | 여러 줄 입력칸. 긴 줄은 단어 단위로 접히고 상자가 스크롤됩니다(휠). Enter는 줄을 추가하고 **Ctrl+Enter는 `onSubmit`을 실행합니다**. ↑/↓는 보이는 줄 단위로, Home/End는 줄의 처음/끝으로 갑니다(Ctrl과 함께면 전체 글의 처음/끝) |
| `select` | `options` `values` `value` `placeholder` `required` `onChange` | 드롭다운. `options`는 쉼표로 구분한 목록입니다. `values`가 있으면 `options`는 보이는 이름이 되고 `value`에는 `values`에서 짝이 되는 항목이 들어갑니다. 그래서 이름은 `{t:key}`로 번역하면서 값은 그대로 둘 수 있습니다. ↑/↓는 값을 바로 바꿉니다 |
| `color-input` | `value` `alpha` `required` `onChange` | 색 견본과 글자 `#RRGGBB`(투명도가 있으면 `#RRGGBBAA`). 클릭, Enter, Space로 색 선택기를 엽니다: 채도/밝기 사각형, 색조 막대, `alpha="true"`면 알파 막대. 바깥 클릭, Esc, Enter로 닫습니다 |
| `keybind` | `value` `placeholder` `required` `onChange` | 키 하나를 받습니다. 클릭, Enter, Space로 듣기 시작하고, 다음에 누른 키가 조합키와 함께 값이 됩니다(`ctrl+k`, `shift+f1`, `<shortcut key>`와 같은 형식). 듣는 중에 Esc는 취소, Backspace/Delete는 지우기입니다 |

괄호 안의 숫자는 기본값입니다.

`checked`, `readonly`, `required`(그리고 `container-area`)는 HTML처럼 읽습니다. 속성이 있고 `"false"`(대소문자 무관)가 아니면 켜짐입니다. `checked`, `checked=""`, `checked="true"`, `checked="checked"`는 모두 켜짐이고,
끄려면 속성을 빼거나 `"false"`라고 쓰세요. 그 밖의 값(`checked="no"`)도 켜짐으로 치며, [린트](UIML-Reference-ko#lint)가 그렇게 알려 줍니다.
단방향 바인딩(`checked="{opt.on}"`, `readonly="{locked}"`, `required="{need}"`)은 먼저 풀리므로 위젯, 폼 값, 내레이터, `el.checked`가 데이터를 따릅니다.
아직 값이 없는 바인딩은 꺼짐으로 칩니다. 선택자(`:checked`, `:read-only`, `:required`)는 실제 속성만 보므로 단방향으로 바인딩한 플래그는 꺼짐으로 봅니다.
스타일도 데이터를 따르게 하려면 실제 속성을 써 주는 양방향 바인딩(`checked="{=opt.on}"`)을 쓰세요.

`<textfield>`와 `<textarea>`의 `readonly`는 커서, 선택, 복사(Ctrl+A, Ctrl+C), 제출(`onSubmit`: Enter, textarea에서는 Ctrl+Enter)은 그대로 두지만,
입력, 붙여넣기, 잘라내기, 지우기, 줄 추가, IME 입력으로는 값이 바뀌지 않습니다. 글자 키는 편집할 수 없는 바닐라 입력칸처럼 게임으로 넘어갑니다
(E를 누르면 여전히 컨테이너 화면이 닫힘). `:read-only`에 걸리고, `required` 검사에서는 빠집니다. 스크립트는 여전히 `value`를 정할 수 있습니다.
`:read-write`는 `readonly`가 없는 활성화된 `<textfield>`나 `<textarea>`에만 걸립니다. 나머지는 `<textfield enabled="false">`와 모든 `<number>`를 포함해 `:read-only`에 걸립니다.
선택자는 단방향으로 바인딩한 `readonly="{locked}"`를 꺼짐으로 읽으므로(위 참고) 그 칸은 `:read-write`에 걸립니다. 스타일도 따르게 하려면 `readonly="{=locked}"`라고 쓰세요.
포커스된 칸에 `readonly`를 붙이거나 떼면 다음 프레임부터 적용됩니다. 다시 포커스하지 않아도 입력과 IME가 켜지거나 꺼집니다.

`<number>`의 `readonly`는 값을 그대로 둡니다. 입력, +/− 버튼, 휠, 화살표 키로 바뀌지 않습니다.
읽기 전용 칸은 `beforeinput` 이벤트를 받지 않습니다. 스크립트는 `el.readOnly`로 플래그를 읽고 정합니다.

**키보드**: Tab / Shift+Tab은 포커스를 옮기고(버튼도 포함되며 Enter나 Space로 누름), Esc는 포커스를 풉니다. `<scroll>`/`<list>`는 Tab으로 옮겨 간 요소가 다 보이도록 스크롤합니다.

내장 위젯의 **색**은 스타일 속성으로 정합니다: `fill-color`(슬라이더), `bar-color`(진행 막대), `check-color`(체크박스, 라디오, 토글. 토글은 `accent-color`도 됨),
`border-color`, `background-color`, `color`. [UICSS 레퍼런스](UICSS-Reference-ko)를 참고하세요.

## 레이아웃과 표시

### 컨테이너

| 태그 | 속성 | 동작 |
|---|---|---|
| `panel`, `stack` | | 자식을 `anchor`와 `x`/`y`로 따로따로 배치하며, 겹칠 수 있습니다 |
| `row` | | 자식을 왼쪽에서 오른쪽으로 늘어놓습니다(flex). `gap`, `justify`, `align`과 다른 flex 속성이 적용됩니다 |
| `column` | | 자식을 위에서 아래로 늘어놓습니다(flex) |
| `grid` | `columns`(2) | 격자 칸. 열 너비와 행 높이는 그 안의 가장 큰 자식을 따릅니다. `grid-template-columns` 같은 속성도 됩니다 |
| `scroll` | `direction`(`vertical`, `horizontal`) | 스크롤 컨테이너: 휠과 끌 수 있는 막대가 있고, 내용에 따라 커지지 않습니다. 세로는 자식을 `column`처럼 쌓습니다. `horizontal`은 자식을 나란히 두고 옆으로 스크롤합니다(막대는 아래, 휠은 옆으로 스크롤, 높이는 가장 높은 자식 + 막대). 막대 모양: `scrollbar-*` 속성 |
| `tabs` + `tab` | `tab`의 `title` | 머리글을 클릭해 탭을 바꿉니다. `tab`은 기본으로 탭 영역을 채웁니다. `title`이 없으면 머리글에 탭의 `id`나 "Tab N"이 보입니다 |
| `dialog` | `modal`(true) | 화면 가운데의 상자. 모달 대화 상자는 뒤의 화면을 어둡게 하고(`backdrop` 색) 바깥 클릭을 막습니다. `modal="false"`는 둘 다 하지 않아 HTML의 모달이 아닌 대화 상자와 같습니다 |
| `spacer` | | 빈 공간. `width="fill"`/`height="fill"`이면 형제들을 밀어냅니다 |
| `separator` | | 구분선: column 안에서는 가로, row 안에서는 세로 |

루트 태그 `<screen>`과 `<hud>`, 그 속성은 [UIML 레퍼런스 → 루트 속성](UIML-Reference-ko#루트-속성)에 있습니다.

### 표시

| 태그 | 속성 | 동작 |
|---|---|---|
| `label` | `text` | 글자 |
| `button` | `text` | 누름 버튼. 클릭하거나 포커스된 상태에서 Enter/Space를 누르면 `onClick`을 실행합니다 |
| `image` | `src` `uv` `tex` | 그림. `src`는 팩 경로, 게임 텍스처(`minecraft:textures/...`), GUI 스프라이트용 `sprite:`, `config/better-uiux/images`용 `file:`입니다([이미지·영상·소리](Images-Video-Audio-ko)). `uv="u v w h"`는 크기가 `tex="w h"`인 텍스처의 그 영역만 그립니다. `tint`로 색을 입힙니다 |
| `icon` | `src`나 `item`, `size`(16), `uv` `tex` | 정사각형 아이콘: `image`와 같은 `src`, 또는 아이템 아이콘용 `item`. `tint`로 색을 입힙니다 |
| `item` | `item` `count` `size`(16) | 아이템 아이콘(`item="minecraft:diamond"`). 상자에 맞춰 크기를 바꾸고 가운데에 둡니다. `count`가 2 이상이면 인벤토리처럼 개수를 그립니다 |
| `progress` | `value` `min`(0) `max`(100) `text` | 진행 막대. `value="{player.health}"`처럼 바인딩합니다 |
| `rich-text` | `text`나 `json`, `max-lines` `shadow` | 서버 MOTD나 채팅처럼 게임 서식이 든 글: 색, 굵게, 기울임, 밑줄, 취소선, 난독화, 글꼴. `text="§aGreen §lbold"`나 `json='{"text":"Hi","color":"gold"}'`. 서식이 없는 부분은 CSS `color`를 쓰고, 줄은 상자 너비에서 접히며, `max-lines`로 줄 수를 제한하고, `shadow="false"`면 그림자를 끕니다 |

`onClick`은 어느 요소에서나 됩니다. 버튼을 직접 만들려면 컨테이너에 붙이세요. 자식을 클릭하면 `onClick`이 있는 가장 가까운 조상으로 갑니다.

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
| `video` | `src` `autoplay` `loop` `muted` `controls` `volume` `poster` `category` `playbackrate` `preservespitch` | 영상 파일을 재생합니다. 속성을 주지 않으면 반복, 음소거로 자동 재생합니다 |
| `audio` | `video`와 같음 | 소리를 재생합니다. `controls`가 없으면 보이지 않고 자리도 차지하지 않습니다 |
| `mc-viewer` | `light`(`3d`, `flat`, `entity`) | 스크립트로 만든 가상 Minecraft 월드를 아이소메트릭 시점으로 보여 줍니다. 끌어서 돌리고 휠로 확대합니다. 스크립트는 `world.attach('#id')`로 월드를 붙입니다 |

형식, 디코더, 미디어 속성 각각의 자세한 뜻: [이미지·영상·소리](Images-Video-Audio-ko). 월드 만들기: [MC Viewer](MC-Viewer-ko).

### 대체 화면과 컨테이너 화면

`mod-widgets`는 바닐라 화면을 대체하는 화면에서만 무언가를 합니다([바닐라 화면 대체](Replacing-Vanilla-Screens-ko)).
슬롯 태그 `item-slot`, `item-grid`, `player-model`은 모든 화면과 HUD에서 됩니다. 아래 [인벤토리 슬롯](#인벤토리-슬롯)을 참고하세요.

| 태그 | 속성 | 동작 |
|---|---|---|
| `mod-widgets` | `direction`(`column`, `row`) `fill` `mod` `exclude` | 다른 모드가 대체된 화면에 넣은 버튼이 들어갈 자리. `row`는 꽉 차면 다음 줄로 넘어가고, `fill="true"`는 column에서 위젯을 너비만큼 늘리며, `mod`/`exclude`는 모드 id나 번역 키로 위젯을 고르거나 뺍니다(쉼표로 구분). `gap` 기본값은 4입니다 |

`container-area`(`container-area=""`나 `"true"`, 아무 요소)는 대체한 컨테이너 화면의 GUI 영역을 표시합니다([컨테이너 화면](Replacing-Vanilla-Screens-ko#컨테이너-화면)).

### 문서 태그

아무것도 그리지 않는 태그들이며, [UIML 레퍼런스](UIML-Reference-ko)에서 다룹니다.

| 태그 | 속성 | 참고 |
|---|---|---|
| `style` | `scoped` `type` | [파일 및 루트 태그](UIML-Reference-ko#파일-및-루트-태그), [컴포넌트](UIML-Reference-ko#컴포넌트) |
| `link` | `rel` `href` | [파일 및 루트 태그](UIML-Reference-ko#파일-및-루트-태그) |
| `script` | `src` `type` | [스크립트](Scripting-ko) |
| `include`, `fragment` | `src` + 매개변수 | [include](UIML-Reference-ko#include) |
| `template`, `use` | `id`; `template` + 매개변수 | [template와 use](UIML-Reference-ko#template와-use) |
| `slot` | `name` | [슬롯](UIML-Reference-ko#slots) |
| `import`, `component` | `src` `as`; 매개변수, `required` | [컴포넌트](UIML-Reference-ko#컴포넌트) |
| `for`, `for-empty` | `each` `as` `index` `key` | [지시자](UIML-Reference-ko#지시어-for와-if) |
| `if`, `else-if`, `else` | `test` | [지시자](UIML-Reference-ko#지시어-for와-if) |
| `shortcut` | `key` `onPress` `enabled` | 아래 [&lt;shortcut&gt;](#shortcut) |

## 인벤토리 슬롯

| 태그 | 속성 | 동작 |
|---|---|---|
| `item-slot` | `slot` `numbering`(`menu`, `inventory`) `frame` `items` `interactive` | 번호를 지정한 슬롯 하나를 18×18 칸에 둡니다. `frame="false"`는 바닐라 슬롯 테두리를 숨깁니다(배경 그림을 직접 쓸 때). `interactive="true"`면 클릭을 받습니다([아래](#인벤토리-슬롯-클릭)) |
| `item-grid` | `from` `count` `columns`(9) `numbering` `frame` `items` `interactive` | `from`부터 이어지는 슬롯 `count`개를 18×18 칸에, 한 줄에 `columns`칸씩 둡니다. `items`로 목록에서 채울 수 있습니다([아래](#스크립트나-java로-채우는-슬롯)) |
| `player-model` | `scale`(30) | 바닐라 인벤토리처럼 그린 플레이어 모델 |

```xml
<hud hide="minecraft:hotbar">
  <item-grid anchor="bottom" y="-2" numbering="inventory" from="0" count="9"/>
</hud>
```

### 동작하는 곳

태그는 모든 화면과 HUD에서 됩니다. 무엇을 하는지는 문서가 어디에 있느냐에 따라 다릅니다.

| 곳 | 아이템과 툴팁 | 클릭 | `player-model` |
|---|---|---|---|
| 대체한 컨테이너 화면([컨테이너 화면](Replacing-Vanilla-Screens-ko#컨테이너-화면)), 그 메뉴의 칸 | 바닐라 슬롯이 그 칸으로 옮겨 옵니다. 아이템, 강조, 툴팁, 들고 있는 아이템은 바닐라가 그리고, 태그는 테두리만 그립니다 | 바닐라(끌기, Q, 숫자 키 등) | 마우스를 봄 |
| 대체한 컨테이너 화면에서 메뉴에 없는 `numbering="inventory"` 칸(상자 화면의 갑옷과 다른 손) | 태그가 플레이어 자신의 아이템과 툴팁을 그립니다 | 안 됨 | — |
| 팩 화면, 서버가 연 화면, 대체한 메뉴 화면(일시 정지, 설정 등), 바닐라 상자 위에 연 화면 | 태그가 플레이어 자신의 인벤토리(열린 상자는 절대 아님)와 바닐라 아이템 툴팁을 그립니다 | `interactive="true"` 칸만, 열린 상자 위에서는 절대 안 됨([아래](#인벤토리-슬롯-클릭)) | 마우스를 봄 |
| HUD | 태그가 아이템을 그리고, 툴팁은 없습니다 | 안 됨 | 정면을 봄. HUD 마우스 키를 누르고 있는 동안은 커서를 봄 |
| 게임 내 편집기 | 태그가 아이템을 그리고, 툴팁은 없습니다 | 안 됨 | 정면을 봄 |
| 월드 없음(타이틀 화면, 월드 목록) | 빈 테두리 | 안 됨 | 그리지 않음 |

태그가 아이템을 직접 그릴 때는 바닐라 인벤토리처럼 실제 아이템 묶음을 그립니다: 개수, 내구도 막대, 재사용 대기시간. 빈 갑옷 칸이나 다른 손 칸에는
바닐라의 빈 칸 아이콘이 보입니다. 아이템은 매 프레임 읽으므로 스크립트 없이도 줍거나 옮기는 것을 따라갑니다.

대체한 컨테이너 화면 밖에서 태그는 아이템을 보여 주기만 합니다. 클릭은 그 둘레의 요소로 가고, 스크립트는 보통의 포인터 이벤트를 받습니다.
`el.click()`은 슬롯을 누르지 않습니다. 스크립트로 아이템을 옮기려면 [`uiux:inventory`](Script-Modules-ko#uiuxinventory)를 쓰세요.

### 슬롯 번호

기본값(`numbering="menu"`)에서 번호는 **메뉴 슬롯**입니다. 대체한 컨테이너 화면에서는 그 화면의 메뉴이고, 그 밖의 곳에서는 화면 아래에 상자가 열려 있더라도
항상 플레이어 자신의 인벤토리 메뉴입니다. `uiux:inventory`는 언제나 열린 메뉴 기준으로 번호를 매기므로, 두 번호는 대체한 컨테이너 화면에서나
다른 컨테이너가 열려 있지 않을 때만 같습니다.

| 메뉴 | 슬롯 |
|---|---|
| 플레이어 인벤토리(`InventoryMenu`) | 0 제작 결과, 1–4 2×2 제작 칸, 5–8 갑옷(머리부터 발), 9–35 주 인벤토리, 36–44 핫바, 45 다른 손 |
| 상자, 통 등 R줄짜리 | 0부터 9R−1까지 상자, 그다음 주 인벤토리 27칸, 그다음 핫바 9칸. 3줄 상자: 0–26 상자, 27–53 주 인벤토리, 54–62 핫바 |
| 화로, 용광로, 훈연기 | 0 재료, 1 연료, 2 결과, 3–29 주 인벤토리, 30–38 핫바. 갑옷 칸과 다른 손 칸은 없음 |

`numbering="inventory"`에서 번호는 **플레이어 인벤토리**의 슬롯이며, 어느 메뉴에서나 같습니다.

| 번호 | 슬롯 |
|---|---|
| 0–8 | 핫바, 왼쪽부터. 선택된 칸은 `{player.slot - 1}` |
| 9–35 | 주 인벤토리, 윗줄부터 |
| 36, 37, 38, 39 | 발, 다리, 가슴, 머리. 바닐라 순서(머리부터)로 하려면 39, 38, 37, 36이라고 쓰세요 |
| 40 | 다른 손 |

태그는 그 인벤토리 슬롯을 담은 메뉴 슬롯을 찾아내므로, "플레이어 인벤토리" 블록 하나가 인벤토리 화면, 상자, 화로, 팩 화면, HUD에서 모두 동작합니다.

```xml
<column gap="4">
  <item-grid numbering="inventory" from="9" count="27"/>
  <item-grid numbering="inventory" from="0" count="9"/>
</column>
```

- 같은 번호라도 두 방식에서 가리키는 슬롯이 다릅니다. `<item-grid from="9" count="27">`이 주 인벤토리인 것은 인벤토리 화면에서뿐입니다.
  3줄 상자에서는 상자 안에서 시작하고, 화로에서는 6칸 어긋납니다.
- 2×2 제작 칸과 그 결과에는 인벤토리 번호가 없습니다. 메뉴 번호 0–4를 쓰세요.
- 플레이어 슬롯이 플레이어 인벤토리를 직접 쓰지 않는 모드 컨테이너(예: NeoForge 아이템 핸들러)에서는 `numbering="inventory"`에 경고가 하나 나오고,
  칸에는 아이템만 보이며 그 메뉴의 플레이어 슬롯은 배치되지 않습니다. 이런 컨테이너에는 메뉴 번호를 쓰세요.

### 값과 바인딩

- `slot`, `from`, `count`, `columns`, `numbering`은 `{bindings}`, 식, `<for>` 변수를 받습니다(예: `count="{rows * 9}"`,
  `<for each="{list}" index="i"><item-slot slot="{i}"/></for>`). 식에는 공백을 넣으세요(`{player.slot - 1}`, `{start + 9}`).
- 대체한 컨테이너 화면의 문서에는 `{menu.size}`(모든 슬롯), `{menu.containerSlots}`(플레이어 인벤토리가 아닌 슬롯),
  `{menu.rows}`(상자 줄 수, 다른 메뉴는 0)도 있습니다. 그래서 문서 하나로 1–6줄 상자를 모두 맞출 수 있습니다: `<item-grid count="{menu.containerSlots}"/>`.
  다른 문서에는 이 값들이 없으므로 그런 `count`는 0이 됩니다.
- `count`는 번호 체계의 크기에 맞춰 잘립니다: 대체한 컨테이너 화면에서는 메뉴의 슬롯 수, 그 밖에서는 46, `numbering="inventory"`면 41. `columns`는 1–64로 잘립니다.
  그 크기를 넘는 `count`나 64를 넘는 `columns`에는 경고가 하나 나옵니다. 음수 `count`(0으로)와 1보다 작은 `columns`(1로)는 경고 없이 잘립니다.
- `from`은 잘리지 않습니다. 번호가 범위 밖인 칸은 비어 있되 자리를 지킵니다: `from="-2"`면 슬롯 0이 세 번째 칸에 옵니다(경고 없음.
  끝을 넘는 번호에만 경고). `slot`이 없거나 숫자가 아니거나 범위 밖인 `<item-slot>`은 빈 테두리를 그리고 경고를 하나 냅니다.
- `<player-model>`의 `scale`은 1–200으로 잘리며 경고가 나옵니다. 이 태그에서는 CSS `scale` 변환이 아니라 모델 크기입니다.

### 대체한 컨테이너 화면에서

바닐라 슬롯은 매 프레임 문서가 그 칸을 그린 곳을 따라갑니다. 슬롯 칸은 조상의 이동을 따르고, 크기 변경과 회전은
변환된 칸의 중심으로 근사합니다(경고 하나). 다음 경우에는 칸을 쓸 수 없고 슬롯이 화면 밖으로 나갑니다: 숨겨졌을 때(`display: none`, `visible="false"`,
비활성 탭이나 닫힌 대화 상자, `visibility: hidden`, 그 칸이나 조상의 `opacity: 0`. 애니메이션, 트랜지션, `:hover`/`:focus` 규칙으로 정해진 값도 포함. 반투명한 칸은 슬롯을 유지하고 아이템도 반투명하게 그림),
`<scroll>`, `<list>`, `overflow: hidden` 조상에 잘렸을 때(반만 보이는 칸도 잘린 것으로 침), 칸 중심 위에 그려진 상자가
포인터를 받고 거기에 무언가(배경, 버튼, 글자, 그림, 위젯)를 칠할 때. 가려진 칸은 요소마다 경고를 하나 남깁니다.
배경이 없는 레이아웃 상자(버튼 위치만 잡는 겹침 row 등)는 아래의 칸을 가리지 않습니다. 슬롯 위에 장식을 올리려면 `pointer-events: none`을 주세요.

- 보이는 칸 두 개가 같은 슬롯을 가리키면 먼저 오는 칸이 가집니다(`<item-slot>`이 `<item-grid>`보다 먼저, 그다음은 문서 순서). 다른 칸은 비고 경고가 나옵니다.
- `<screen vanilla-slots="true">`면 바닐라가 모든 슬롯을 제자리에 둡니다. 메뉴의 칸은 테두리만 그리고 경고가 나옵니다. 메뉴에 없는 `numbering="inventory"` 칸은
  그래도 플레이어의 아이템을 보여 줍니다.
- 숨겨진 `container-area` 요소는 GUI 영역에 넣지 않습니다([컨테이너 화면](Replacing-Vanilla-Screens-ko#컨테이너-화면)).

### 툴팁

슬롯 요소나 그 조상 중 하나에 `tooltip` 속성이 있으면 그 툴팁이 보이고 바닐라 아이템 툴팁은 보이지 않습니다.
`tooltip=""`는 바닐라 툴팁을 숨기기만 합니다. 속성이 없으면 바닐라 아이템 툴팁이 평소처럼 보입니다. 열린 드롭다운, 모달 대화 상자, 팝오버 아래에서는 바닐라 툴팁이 보이지 않습니다.
대체한 컨테이너 화면 밖에서는 실제 마우스가 칸 위에 있고 문서가 맨 위 화면일 때만 아이템 툴팁을 보여 줍니다(그래서 HUD에서는 절대 안 보임).

### player-model

모델은 마우스를 봅니다. 마우스가 없는 곳(게임 내 편집기, 오류 패널 아래, HUD 마우스 키를 떼고 있는 HUD)에서는 정면을 봅니다. 조상의 이동과
균일한 크기 변경(`translate`, `scale`)을 따릅니다. 조상이 회전, 기울이기, 뒤집기, 불균일한 크기 변경 중이면 그리지 않고 경고를 하나 냅니다. 플레이어가 없으면(타이틀 화면) 아무것도 그리지 않습니다.
이동과 크기 변경을 거친 상자가 화면보다 큰 모델(큰 CSS `scale`, `width`, `height`)도 그리지 않고 경고를 하나 냅니다.
바닐라가 그만한 크기의 그림을 만들게 되기 때문입니다.

### 인벤토리 슬롯 클릭

대체한 컨테이너 화면 밖에서 `interactive="true"` 칸은 바닐라 인벤토리처럼 클릭을 받습니다. 왼쪽 클릭은 아이템 묶음을 집거나 내려놓고,
오른쪽 클릭은 절반이나 하나를, Shift+클릭은 핫바와 주 인벤토리 사이로 옮깁니다. 아이템을 든 채 칸 위를 끌면 고르게 나누거나
(왼쪽 버튼) 칸마다 하나씩(오른쪽 버튼) 놓습니다. 칸을 더블클릭하면 같은 아이템을 모읍니다(Shift와 함께면 모두 옮김). 들고 있는 아이템은 마우스 위치에 그리고,
마우스 아래의 칸을 강조합니다. 끌기는 여러 `interactive` 요소에 걸쳐서도 됩니다.
칸 위에서 버리기 키(Q)는 하나를, Ctrl+Q는 묶음 전체를 던집니다. 손이 비어 있으면 핫바 키(1–9)와 다른 손 키(F)로 그 칸을
그 핫바 칸이나 다른 손과 맞바꿉니다. 이 키들이 마우스 버튼에 지정돼 있어도 됩니다. 아이템을 든 채 바깥을 클릭하면 던집니다(왼쪽: 묶음, 오른쪽: 하나).
바깥이란 보이는 `container-area="true"` 요소의 바깥이고, 문서에 그런 요소가 없으면 아무 요소에도 닿지 않은 클릭입니다(칸 사이나 패널 위는 바깥이 아님).

```xml
<item-grid numbering="inventory" from="0" count="9" interactive="true"/>
<item-grid numbering="inventory" from="9" count="27" interactive="true"/>
```

- 클릭은 맨 위 화면이 이 팩 화면이고, 게임 내 편집기가 닫혀 있고, 열린 메뉴가 플레이어 인벤토리이고
  (열린 상자 위가 아님), 플레이어가 살아 있고 관전자도 크리에이티브 모드도 아니며, 싱글플레이 게임이 일시 정지되지 않았을 때만 통합니다. 아니면 칸은 아이템을 보여 주기만 합니다.
- 대체한 메뉴 화면(일시 정지, 설정 등)에서는 팩 이름이 `[screens] packs`에 적혀 있거나 모드 jar에서 온 팩일 때만 클릭을 받고, `"*"`로만 켜진 경우에는 받지 않습니다([켜기](Replacing-Vanilla-Screens-ko#켜기)).
  대체한 컨테이너 화면에서는 이 속성이 아무 효과가 없습니다(경고 하나). 바닐라가 이미 자기 슬롯의 클릭을 처리하기 때문입니다.
- `items`로 채운 슬롯에서도 효과가 없습니다(경고 하나). 그 클릭은 `slotclick` 이벤트이기 때문입니다([아래](#스크립트나-java로-채우는-슬롯)).
- 제작 결과와 2×2 제작 칸(메뉴 번호 0–4)은 클릭할 수 없습니다. 가운데 버튼(크리에이티브 집기)은 지원하지 않습니다.
- 키는 문서가 쓰지 않았을 때만 칸으로 갑니다. 포커스된 입력칸, `<shortcut>`, `preventDefault()`를 부르는 `keydown` 핸들러가 있으면 키를 가져갑니다.
- 스크립트는 `pointerdown`에서 `preventDefault()`로 클릭을 막을 수 있습니다. 스크립트가 직접 칸을 클릭할 수는 없습니다.
- 화면이 스스로 닫히면(부모 화면이 없을 때 Esc, `screen.close()`) 들고 있던 아이템은 인벤토리로 돌아갑니다.

### 스크립트나 Java로 채우는 슬롯

`items="{binding}"`이면 슬롯은 인벤토리 대신 문서의 목록을 보여 줍니다. 게임 인벤토리는 건드리지 않습니다.
클릭을 알려 주기만 하고, 목록을 바꾸는 것(옮기기, 쌓기, 사기 등)은 스크립트나 모드가 합니다.

```xml
<item-grid items="{shop.items}" count="9" columns="9"/>   <!-- from = first list index (0), count = cells (default: to the end of the list) -->
<item-slot items="{shop.items}" slot="2"/>                <!-- slot = list index (0) -->
```

```js
document.data.shop = { items: [
  { id: 'minecraft:diamond_sword', name: 'Excalibur', enchanted: true },
  null,                                      // an empty slot
  'minecraft:apple',                         // an id alone: one item
  { id: 'minecraft:emerald', count: 12, damage: 0 },
] };
document.querySelector('item-grid').addEventListener('slotclick', e => console.log(e.index, e.button, e.shift, e.item));
```

- 항목: `null`(빈 칸), 아이템 id, `{id, count, name, enchanted, damage}`. Java에서는 `ItemStack`도 됩니다: `doc.set("shop.items", List.of(...))`
  또는 바인딩/데이터 소스. 모르는 id는 경고 하나와 함께 칸을 비웁니다. 항목은 1024개까지입니다.
- 슬롯은 인벤토리 슬롯처럼 그립니다: 개수, 내구도 막대, 마법 부여 광택, 마우스를 올리면 바닐라 툴팁. `opacity`로 흐려집니다.
- 슬롯을 클릭하면 스크립트에 `slotclick`(`index`는 목록 위치, `button`은 DOM처럼 0 왼쪽 / 1 가운데 / 2 오른쪽, `shift`, 준 그대로의 `item`. 버블링됨)을, Java에 `UiEvent.Type.SLOT_CLICK`을
  보냅니다(`ev.slot()`, `ev.button()`, `ev.shift()`, `ev.item()`). 슬롯 사이를 클릭하면 뒤에 있는 요소로 갑니다.
- 게임 인벤토리는 절대 바뀌지 않습니다. 핸들러 안에서 목록을 직접 바꾸세요.
  - `e.setItem(value)`는 `items` 바인딩이 가리키는 목록에서 클릭한 항목을 바꿉니다(`document.data`를 다시 넣을 필요 없음. 끝을 넘으면 빈 칸으로 목록을 늘림).
  - 문서에는 이 슬롯들 사이에서 아이템을 옮기는 **가상 커서**가 있습니다: `e.carried` / `e.setCarried(value)`, 어디서나 `document.slotCursor`.
    아이템을 쥐고 있는 동안 그 아이템은 들고 있는 아이템처럼 마우스를 따라다니고 슬롯 툴팁은 숨겨집니다. 화면이 닫히면 비워지며, 아이템을 돌려주는 것은 스크립트의 몫입니다.
  - Java: `ev.carried()`, `ev.setCarried(v)`, `ev.setItem(v)`, `doc.slotCursor()` / `doc.setSlotCursor(v)`. `setItem`은 스크립트 데이터 경로에 쓰거나, Java 바인딩의 수정 가능한 `List`를 그 자리에서 바꿉니다.
- **`pickup="true"`**는 스크립트 없이도 바닐라 같은 집기와 놓기를 줍니다. 왼쪽 클릭은 집기, 놓기, 같은 아이템을 최대 묶음 크기까지 합치기, 맞바꾸기를 하고,
  오른쪽 클릭은 절반을 집거나 하나를 놓습니다. Shift+클릭은 이벤트만 보냅니다. `slotclick` 뒤에 실행되며, `e.preventDefault()`로 취소합니다.
  아이템은 같은 문서의 데이터 슬롯 사이에서만 옮겨집니다.
  - 아이템을 쥔 채 같은 그리드의 슬롯 위를 **끌었다가** 놓으면: 왼쪽은 묶음을 고르게 나누고, 오른쪽은 하나씩 놓습니다(바닐라처럼).
    끄는 동안 슬롯에 결과가, 커서에 남는 양이 보입니다. 스크립트는 `slotdrag`(`indices`는 끈 순서, `button`,
    `carried`, `setCarried()`)를, Java는 `UiEvent.Type.SLOT_DRAG`(`ev.slots()`)를 받습니다. `e.preventDefault()`로 나누기를 취소합니다.
  - **더블클릭**: 묶음을 클릭해 집은 뒤 250ms 안에 다시 클릭하면 문서의 모든 `pickup="true"` 슬롯에서
    같은 아이템을 묶음 크기까지 모읍니다(덜 찬 묶음부터). 두 번째 클릭은 `detail`이 2인 `slotclick`입니다(Java는 `ev.detail()`).

```html
<item-grid items="{bag}" count="9" pickup="true"/>
```
- 대체한 컨테이너 화면에서 이 요소들은 메뉴의 슬롯에 쓰이지 않습니다.
- 목록 길이가 바뀌면 `count`를 정하세요. 그리드 크기는 레이아웃 때 잽니다.

### 제한

- 대체한 컨테이너 화면 밖에서는 `interactive="true"` 칸만 클릭을 받으며, 가운데 버튼 말고는 바닐라 인벤토리와 같습니다([인벤토리 슬롯 클릭](#인벤토리-슬롯-클릭)). 인벤토리 입력을 전부 받으려면 컨테이너 화면을 대체하세요.
- 아이템은 `opacity`로 흐려집니다(개수와 내구도 막대도). 모델은 `opacity`를 무시하고, 둘 다 `filter`를 무시합니다.
- 아이템을 주웠을 때 핫바의 "튀어나오는" 애니메이션이 없습니다.
- `<item-grid>` 클릭 핸들러에서 칸은 `from + floor(offsetY / 18) * columns + floor(offsetX / 18)`입니다. `offsetX`/`offsetY`는 CSS 변환을 반영하지 않습니다.
- 다른 모드(레시피 뷰어, 정렬 모드 등)는 팩 화면의 슬롯을 모릅니다.

## <list>

가상 스크롤 목록입니다. `scroll`과 `<for>`를 하나로 합친 것으로, 보이는 행(위아래로 3행씩 더)만 만들고 위아래의 빈 공간으로 스크롤 길이를 맞춥니다. 항목 1,000개 제한이 없습니다.

```xml
<screen>
  <list each="players" as="p" index="i" key="p.uuid" item-height="12" width="200" height="120">
    <row class="player"><label text="{i}. {p.name}"/></row>
  </list>
</screen>
```

| 속성 | 의미 |
|---|---|
| `item-height` | **필수.** 행 하나의 높이(픽셀, 모든 행이 같은 높이). 없거나 잘못되면 16, 경고와 함께 |
| `each` `as` `index` `key` | [`<for>`](UIML-Reference-ko#지시어-for와-if)와 같음 |

- 행의 루트 요소는 직접 `height`를 정하지 않으면 `item-height`를 높이로 받습니다. 행 사이 간격은 행 안에(padding) 두세요. `gap`은 스크롤 길이를 망가뜨립니다.
- 스크롤할 때 계속 보이는 행은 노드를 유지하고, 가장자리의 행만 만들거나 지웁니다(`key`로, 없으면 위치로 짝지음).
- 스크롤 막대, 휠, `scrollbar-*` 스타일은 `scroll`과 같습니다.

## <popover>, 컨텍스트 메뉴, 토스트

### popover

```xml
<screen>
  <button id="more" text="..." onClick="script:toggleMenu"/>
  <popover id="menu" for="#more" placement="bottom" open="{=menuOpen}">
    <button text="Copy" onClick="script:copy"/>
    <button text="Delete" onClick="script:remove"/>
  </popover>
</screen>
```

| 속성 | 의미 |
|---|---|
| `open` | `true`일 때만 보입니다(빈 값이나 `open`만 써도 됨). 양방향 `open="{=x}"`도 됩니다 |
| `for` | 붙일 요소의 선택자. 예: `#more`. 없으면 팝오버는 화면 가운데에 옵니다 |
| `placement` | 그 요소의 어느 쪽: `bottom`(기본값), `top`, `left`, `right` |

- 자식은 `column`처럼 세로로 쌓입니다(메뉴). 기본 상자 모양(어두운 배경, 테두리, 패딩)이 있습니다.
- 화면을 벗어날 것 같으면 반대쪽으로 뒤집은 뒤 화면 안으로 밀어 넣습니다.
- **바깥을 클릭하거나 Esc를 누르면 닫힙니다**(`open="false"`, 양방향이면 데이터도). 팝오버가 붙은 요소를 클릭하는 것은 "바깥"이 아니며, 그 요소의 `onClick`이 열고 닫습니다.
- 스크립트에서 열기: `el.showPopover()`, `hidePopover()`, `togglePopover()`. 열고 닫을 때 `toggle` 이벤트가 납니다(`event.newState`는 `open`이나 `closed`).
- **문서를 만들 때 팝오버는 문서 맨 끝으로 옮겨집니다.** 모든 것 위에 그려지고 `scroll`에 잘리지 않지만,
  선택자 입장에서는 부모가 바뀝니다. `.toolbar .menu .item`이 아니라 `#menu .item`이라고 쓰세요. `<for>` 안에서 만들어진 팝오버는 옮기지 않습니다.

### 컨텍스트 메뉴

어떤 요소에든 `context-menu="#id"`를 붙이면 그 요소(나 자식)를 오른쪽 클릭했을 때 마우스 위치에 그 팝오버가 열립니다.

```xml
<screen>
  <panel context-menu="#ctx" width="100" height="60"/>
  <popover id="ctx"><button text="Refresh" onClick="script:refresh"/></popover>
</screen>
```

### 토스트

스크립트에서 띄우는 짧은 알림입니다: `document.toast('Saved', {type: 'success', duration: 2000})`.

- 화면 오른쪽 위에 쌓이고(최대 5개, 가장 오래된 것부터 사라짐) 서서히 사라집니다. 클릭할 수 없습니다.
- `type`: `info`(기본값), `success`, `warn`(또는 `warning`), `error`. 강조 색을 정합니다.
- `duration`은 밀리초: 기본 3초, 최대 30초.

## <form>

```xml
<screen>
  <form onSubmit="script:save" gap="4">
    <textfield name="name" required="true" placeholder="Name"/>
    <number name="age" value="20" min="0" max="120"/>
    <toggle name="news" text="Send me news"/>
    <row gap="4"><button type="submit" text="Save"/><button type="reset" text="Reset"/></row>
  </form>
</screen>
```

`form`은 자식을 `column`처럼 쌓고, 안에 있는 입력 요소 중 `name`이 있는 것의 값을 모읍니다
(`textfield textarea number slider select checkbox toggle radio color-input keybind`. 안에 중첩된 form의 입력 요소는 빠짐).

| 입력 요소 | 값 |
|---|---|
| `textfield` `textarea` `select` `color-input` `keybind` | 글자 |
| `number` `slider` | 숫자(숫자가 아니면 빈 값) |
| `checkbox` `toggle` | true/false. `value`가 있으면 켜졌을 때 그 글자, 꺼졌을 때는 빠짐 |
| `radio` | 그 `name`으로 켜진 라디오의 `value`(없으면 `text`) |

**제출**: `<button type="submit">`, 또는 form 안의 칸에서 Enter(그 칸에 자체 `onSubmit`이 없을 때).

1. `required`(`required=""`, `"true"`, `"required"`)가 있고 비어 있으며(체크박스는 꺼짐, 라디오는 그 이름으로 켜진 것이 없음) 활성화된 입력 요소가 있으면 제출을 멈춥니다. 그 요소들은
   `aria-invalid="true"`(선택자 `:invalid`)를 받고, 첫 번째 요소에 포커스가 갑니다. 입력을 고치면 표시가 바로 사라집니다.
   `required`는 위에 나온 모든 입력 요소에서 되고, 린트와 XSD도 모두 받아들입니다. HTML처럼 `readonly` 입력칸은 건너뜁니다.
   `:required`와 `:optional`도 같은 규칙을 따릅니다.
2. 그렇지 않으면 `event.detail`에 값을 담은 `submit` 이벤트가 스크립트로 갑니다. `event.preventDefault()`로 멈출 수 있습니다.
3. 그다음 form의 `onSubmit` 액션이 실행됩니다.

**초기화**: `<button type="reset">`은 모든 입력 요소를 화면이 열렸을 때의 값으로 되돌리고 `:invalid` 표시를 지웁니다. 양방향 입력 요소(`{=path}`)는 데이터도 되돌립니다. 스크립트는 `reset` 이벤트를 받습니다.

`type`이 없는(또는 `type="button"`인) 버튼은 둘 다 하지 않고 `onClick`만 실행합니다. 제출 버튼과 초기화 버튼은 `onClick`을 먼저 실행합니다.

## <shortcut>

```xml
<screen>
  <shortcut key="ctrl+s" onPress="script:save"/>
  <shortcut key="F1" onPress="script:help"/>
  <shortcut key="escape" onPress="close"/>
</screen>
```

| 속성 | 의미 |
|---|---|
| `key` | 조합키와 키 하나를 `+`로 이은 것 |
| `onPress` | 액션. `onClick`과 같습니다(`script:name`, `close`, `server:name`, 모드 액션) |
| `enabled` | `false`면 끕니다. 바인딩도 됩니다(`enabled="{dirty}"`). 아직 값이 없는 바인딩은 꺼짐으로 칩니다 |

- 조합키: `ctrl`(`control`), `shift`, `alt`(`option`), `meta`(`cmd`, `command`, `super`).
- 키(대소문자 무관): 글자와 숫자(`s`, `1`), `F1`–`F12`, `Enter`, `Tab`, `ArrowUp`, `Delete` 같은 키 이름, `KeyS`, `Digit1` 같은 키 코드.
  짧은 이름: `esc space up down left right del return plus`(`ctrl++`도 Ctrl과 plus).
- 글자 키는 `shift`를 쓰지 않았으면 Shift 여부와 상관없이 맞고, 다른 키는 Shift까지 정확히 맞아야 합니다.
- 포커스된 위젯이 키를 먼저 받습니다. **무언가에 포커스가 있는 동안에는**(사용자가 입력 중일 수 있으므로) Ctrl, Alt, Meta가 들어간 단축키만 됩니다.
- 단축키는 자리를 차지하지 않으며 어디에나 둘 수 있습니다. 여러 개가 맞으면 문서 순서로 첫 번째가 실행됩니다.

## 내레이터

게임의 내레이터를 켜 두면 요소는 **포커스를 받을 때**(Tab, 클릭)와 **누를 수 있는 것 위로 마우스가 올라갈 때**
(버튼, `onClick`이 있는 요소, 입력 요소) 소리 내어 읽힙니다.

- 읽는 내용: 이름, 역할, 상태. 예: `Sound, checkbox, on`, `Volume, slider, 30`.
- 이름은 다음 중 처음 있는 것입니다: `aria-label`, `text`나 자식 label/button의 글자, `placeholder`, `tooltip`. 서식 코드(`§`)는 뺍니다.
- 역할: button, checkbox(toggle도), radio button, slider(number도), text field(textarea도), list(select). 상태: on/off나 현재 값.
- 그림만 있는 버튼에는 이름을 주세요: `aria-label="Open settings"`. `aria-hidden="true"`인 요소와 그 안의 모든 것은 읽지 않습니다.

## Java API

모드는 입력값을 읽고 정하고, 변경 이벤트를 듣고, 팝오버를 열고, 토스트를 띄우고, 폼을 읽고 제출하고, 내레이터 출력을 바꿀 수 있습니다. 또
속성 설명과 함께 자기 태그를 등록해 린트와 스키마가 알게 할 수도 있습니다. [Java API](Java-API-ko)를 참고하세요.

## 아직 안 되는 것

- `<list>` 뒤의 `<for-empty>`는 동작하지 않습니다.
- 스크립트는 `<list>` 요소를 만들 수 없습니다.

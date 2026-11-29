# 바닐라 화면 대체

UI 팩이 마인크래프트의 기존 화면(타이틀, 일시정지 ...)을 uiml 화면으로 바꿔 끼운다. 다른 모드가 그 화면에 붙인 버튼과 오버레이는 사라지지 않는다.
구현 계획과 진행 상황은 [script-modules-plan.md](script-modules-plan.md), 스크립트 모듈은 [script-modules.md](script-modules.md).

## 켜기

기본은 꺼져 있다(아무 화면도 바꾸지 않는다). 사용자가 `config.toml` 이나 게임 안의 설정 화면(화면·HUD 탭, [config.md](config.md))에서 켠다.
Better UI/UX 가 바닐라 화면을 덮어씌우는 것이라 다른 모드가 붙인 버튼 같은 일부 요소가 보이지 않을 수 있다(설정 화면에 경고가 같이 보인다).

```toml
[screens]
enabled = true                    # 화면 대체 켜기(기본 false)
packs = "better_uiux:vanilla"     # 쉼표로 여러 개, 앞의 팩이 우선. 비워 두면 better_uiux:vanilla. 서버 팩은 화면을 바꿀 수 없다
foreignWidgets = "overlay"        # 다른 모드의 버튼을 둘 자리가 없을 때: overlay | vanilla | hide
```

- `enabled` 가 없는 예전 설정 파일은 `packs` 를 적어 두었으면 켠 것으로 본다.

- 대체 화면은 `[scripting] enabled` 와 상관없이 스크립트가 켜진다(사용자가 팩을 직접 켰으므로). 명령 허용 목록(`[scripting] commands`)은 그대로다.
- 스크립트가 있는 대체 화면인데 스크립트 런타임(script-graal)이 없으면 바닐라 화면을 그대로 쓴다.
- 팩 화면을 읽지 못하면(파일 없음, XML 오류) 바닐라 화면을 그대로 쓴다. 오류 화면은 띄우지 않고 콘솔에 위치·코드 프레임과 함께 한 번 남긴다([error-overlay.md](error-overlay.md)).
- 내장 팩 `better_uiux:slide_menu` 는 일시정지 대신 왼쪽에서 미끄러져 나오는 사이드 메뉴다(닫힘 애니메이션 예시). `packs = "better_uiux:slide_menu"` 로 켠다.
- 예시 팩 `better_uiux:vanilla` 는 타이틀, 일시정지, 옵션(비디오, 소리, 채팅, 마우스, 접근성, 글꼴, 조작, 키 설정), 월드 선택, 멀티플레이, 인벤토리, 상자, 화로, 채팅, 발전과제 화면을 다시 만든 것이다(모드에 들어 있다). HUD 예시는 `[hud] ids = "better_uiux:vanilla/hud"` 로 켠다.
  API 를 검증하는 근사 재현이고, 바닐라와 똑같이 맞추는 일은 마지막 단계(M6)에서 한다.

## 팩에서 정하기 (`manifest.json`)

```json
{
  "format": 1,
  "replaces": {
    "minecraft:title": "title.uiml",
    "minecraft:pause": "pause.uiml"
  },
  "foreignWidgets": "overlay"
}
```

- 키는 화면 id, 값은 팩 안의 `.uiml` 경로다.
- `foreignWidgets` 를 쓰면 설정 값보다 우선한다.

### 화면 id

| id | 화면 |
|---|---|
| `minecraft:title` | 타이틀 |
| `minecraft:pause` | 일시정지(게임 메뉴) |
| `minecraft:options` | 옵션 |
| `minecraft:select_world` | 월드 선택 |
| `minecraft:multiplayer` | 멀티플레이 |
| `minecraft:realms` | Realms |
| `minecraft:language` | 언어 |
| `minecraft:accessibility` | 접근성 |
| `minecraft:credits` | 제작진 |
| `minecraft:advancements` | 발전과제 |
| `minecraft:stats` | 통계 |
| `minecraft:chat` | 채팅 |
| `minecraft:video_settings` | 비디오 설정 |
| `minecraft:sound_options` | 소리 |
| `minecraft:controls` | 조작 |
| `minecraft:keybinds` | 키 설정 |
| `minecraft:mouse_settings` | 마우스 설정 |
| `minecraft:chat_options` | 채팅 설정 |
| `minecraft:skin_customization` | 스킨 사용자 지정 |
| `minecraft:online_options` | 온라인 |
| `minecraft:font_options` | 글꼴 |
| `minecraft:inventory` | 플레이어 인벤토리 |
| `<이름공간>:container/<메뉴>` | 컨테이너: `minecraft:container/generic_9x3`(상자), `minecraft:container/furnace`, 모드 메뉴는 `mymod:container/backpack` |
| `class:<클래스 이름>` | 그 밖의 화면(다른 모드의 화면 포함) |

- id 는 **정확한 클래스**로 정한다. 다른 모드가 바닐라 화면을 상속해 바꾼 화면은 바닐라 id 를 받지 않아서 기본으로는 건드리지 않는다.
  그 화면도 바꾸려면 `class:com.example.FancyTitleScreen` 처럼 적는다.
- 지금 화면의 id 는 `/uiux screens` 로 볼 수 있다.

## 다른 모드가 붙인 버튼

대체할 때 원래 화면을 보이지 않게 만들어 `init` 까지 돌린다(그림자 화면). 그동안 다른 모드의 init 훅이 모두 돌아서, 그 모드들이 붙인 위젯을 모을 수 있다.
이렇게 모은 것을 **외래 위젯**이라고 부른다. 판정은 다음 순서로 한다.

1. 로더의 가장 이른 init 후 훅(Fabric `AFTER_INIT` 의 이른 단계, NeoForge `Init.Post` HIGHEST)에서 찍은 목록에 없다 → 외래
2. 위젯 클래스가 마인크래프트 패키지 밖이다(mixin 으로 붙인 모드 위젯) → 외래
3. 아는 화면에서 일반 `Button` 인데 번역 키가 그 화면의 바닐라 키가 아니다 → 외래

외래 위젯은 `<mod-widgets>` 자리에 놓인다.

```xml
<mod-widgets direction="column" gap="4" fill="true" mod="modmenu" exclude="otherkey"/>
```

| 속성 | 뜻 |
|---|---|
| `direction` | `column`(기본, 위에서 아래로) 또는 `row`(넘치면 다음 줄) |
| `gap` | 위젯 사이 간격(px, 기본 4) |
| `fill` | `true` 면 column 에서 위젯 너비를 자리 너비에 맞춘다 |
| `mod` / `exclude` | 모드 id 나 번역 키(쉼표로 구분)로 고르거나 뺀다 |

- 위젯은 원래 모양 그대로 그려지고, 마우스 입력도 원래 위젯이 받는다.
- 화면에 `<mod-widgets>` 가 없으면 `foreignWidgets` 정책을 따른다.
  - `overlay`(기본): 원래 화면이 정한 좌표에 그대로 그리고 입력도 받는다.
  - `vanilla`: 외래 위젯이 하나라도 있으면 대체하지 않고 바닐라 화면을 연다.
  - `hide`: 그리지 않는다(로그에 경고).
- 다른 모드가 원래 화면 위에 그리는 것(Fabric `ScreenEvents.afterExtract`, NeoForge `ScreenEvent.Render.Post`)과 tick, 닫기 이벤트도 원래 화면으로 계속 일으킨다.
- 스크립트에서는 `require('uiux:screen').foreignWidgets()` 로 목록을 읽고 `press(id)` 로 누를 수 있다(로컬 팩만). 그러면 모드 버튼을 자기 스타일로 다시 그릴 수 있다.

### 알려진 한계

- 외래 위젯은 마우스 입력만 받는다(포커스가 있는 입력 칸의 키보드 입력은 아직 넘기지 않는다).
- 위젯이 아닌 그리기 전용 요소(`addRenderableOnly`)는 모으지 않는다.
- mixin 으로 바닐라 `Button` 클래스를 그대로 붙이고 번역 키도 바닐라 키를 쓰면 바닐라 위젯으로 판정된다.
- NeoForge 는 화면 단위 tick 이벤트가 없어 tick 은 넘기지 않는다. 위젯의 모드 id 는 Fabric 에서만 알 수 있다.

## 바닐라 위젯에 묶기 (`vanilla="..."`)

바닐라와 똑같은 화면을 만들 때는 요소를 원래 화면의 위젯에 묶는다. 묶인 요소는 그 위젯의 자리·크기(`position: fixed` 로), 보임, 활성 상태(`:disabled`),
툴팁을 그대로 따르고, 누르기·끌기·스크롤·글자 입력은 **그 위젯이 바닐라 그대로 처리한다**. 그래서 창 크기, GUI 배율, 데모 모드, 싱글/멀티에 따라 바뀌는
버튼, 다른 모드가 옮긴 버튼까지 바닐라와 같고, 팩은 모양만 정하면 된다. 예시 팩의 타이틀·일시정지 화면이 이 방식이다.

```xml
<stack class="mc-btn" vanilla="menu.singleplayer"><image /><label vanilla-message="" /></stack>
<stack class="mc-btn" vanilla="options.language"><image /><image vanilla-icon="" /></stack>
<stack class="mc-btn" vanilla="menu.returnToMenu|menu.disconnect"><image /><label vanilla-message="" /></stack>
<stack vanilla="type:EditBox" vanilla-render="true" />
```

| 고르기 | 뜻 |
|---|---|
| `menu.options`, `key:menu.options` | 위젯 글자의 번역 키. 같은 키가 여럿이면 `key:menu.options#2` |
| `text:...` | 보이는 글자 그대로 |
| `index:3` | 화면의 위젯 순서(목록 안의 위젯 포함, 0부터) |
| `type:EditBox` | 위젯 클래스의 간단한 이름(`#n` 가능) |
| `kind:list` | 위젯 종류: list, slider, edit, checkbox, cycle, icon, button, text, other(`#n` 가능) |
| `entry:4` | 목록의 줄(모든 목록의 줄을 화면 순서로). 줄의 안쪽 사각형을 따르고, `vanilla-message` 는 줄의 이름(키 설정의 동작 이름 등) |
| `a\|b` | 앞에서부터 처음 찾은 것 |

- 안의 `vanilla-message` 요소는 위젯 글자를, `<image vanilla-icon>` 은 아이콘 버튼의 스프라이트(활성/비활성/호버)와 크기를 따른다.
- `<rich-text vanilla-message>` 면 글자를 서식째(색, 굵게, 밑줄) 따른다. 키 설정의 "> 키 <", 옵션 목록의 머리글에 쓴다.
- 슬라이더에 묶인 요소 안의 `vanilla-handle` 은 값에 맞춰 `left` 가 바뀐다(손잡이 폭 8). 요소에는 `vanilla-value` 가 붙는다.
- 목록(스크롤 영역)에 묶인 요소 안의 `vanilla-list-background`(스크롤과 함께 움직이는 배경 타일), `vanilla-separator="top|bottom"`,
  `vanilla-scroll-track`, `vanilla-scroller` 는 바닐라 목록과 같은 자리·크기가 된다. 목록 요소에는 `vanilla-in-world`, `vanilla-scroll`, `vanilla-scroll-max` 가 붙는다.
- 목록 줄과 그 안의 위젯 요소에는 줄의 boolean 필드가 `data-<이름>` 으로 붙는다(키 설정의 `data-has-collision`).
  줄 요소에는 `vanilla-selected`(고른 줄), `vanilla-focused`(목록에 포커스)도 붙는다.
- `vanilla-field="serverData.motd"`: 묶인 줄·위젯의 필드(또는 인자 없는 메서드)를 점으로 따라간 값을 보여 준다. 글자는 `text`(rich-text 면 서식째),
  Identifier 는 `src`(`vanilla-sprite` 가 있으면 GUI 스프라이트), 월드·서버 아이콘은 그 텍스처, 줄이 그리는 글자 위젯(StringWidget)은 그 자리와 글자,
  그 밖의 값(참/거짓, 상태)은 `vanilla-value` 속성이 된다. 예시 팩의 월드 줄(`summary.isLocked` 등 상태로 들어가기 표시를 고른다)과 서버 줄이 이것으로 만든다.
- 줄에 `vanilla-render="true"` 를 주면 그 줄을 바닐라가 그린다(LAN 찾는 중 표시, 다른 모드가 넣은 줄).
- 원래 화면의 위젯·줄 구성이 바뀌면(월드 목록을 다 읽음, 서버 추가·삭제) `uiux:screen` 이 `vanilla` 이벤트를 보낸다. 스크립트는 줄을 다시 만든다.
- 원래 화면이 처음 포커스를 준 입력 칸(월드 검색)은 대체 화면에서도 포커스를 받는다.
- 목록의 줄은 바닐라가 목록을 그릴 때만 자리를 잡으므로, 그리기 전에 원래 목록을 버리는 렌더 상태에 그려 자리를 잡는다. 보이지 않는 줄의 위젯은 화면 밖으로 간다.
  줄 요소들은 목록에 묶인 `overflow: hidden` 요소 안에 두면 목록 사각형으로 잘린다. 목록 안의 위젯에 대한 입력은 목록이 받아 나눠 준다(바닐라와 같은 경로).
- 목록의 줄은 화면·모드마다 다르므로 스크립트가 `uiux:screen.vanilla()` 로 만든다. 예시 팩의 `assets/js/vanilla-list.uijs` 가 옵션 목록, 조작, 키 설정에 쓰는 범용 스크립트다.
- 키 설정 화면이 다음 키를 기다리는 동안에는 키와 마우스를 원래 화면이 받는다.
- `vanilla-place="element"` 면 반대로 **위젯을 요소 자리로** 옮긴다: 요소는 문서가 배치한 자리에 있고, 누르기·툴팁·활성 상태는 그대로 바닐라 위젯이 맡는다.
  자유 배치(사이드 메뉴의 타일 격자)에서 동작을 원래 화면에 맡길 때 쓴다. `translate` 이동은 반영하지 않는다(배치된 자리 기준). 내장 팩 `better_uiux:slide_menu` 가 이 방식이다.
- `vanilla-render="true"` 면 요소를 그리지 않고 바닐라 위젯 자체를 그 자리에 그린다(입력 칸·체크박스처럼 따라 그리기 어려운 것).
- 위젯을 찾지 못하면 요소를 숨긴다. 묶인 위젯은 외래 위젯 목록과 overlay 에서 빠진다.
- 1대1 화면에는 보통 `<mod-widgets>` 를 두지 않는다. 그러면 다른 모드가 붙인 버튼은 overlay 정책으로 원래 자리에 그대로 나온다.
- 배경도 바닐라와 같게 하려면 `<screen use="...">` 에 `vanilla`(원래 화면이 그리던 배경을 그 순서 자리에), `panorama`(월드 밖에서 파노라마만, 블러 없이)를 쓴다.
  원래 화면이 "맨 위 화면일 때만" 거는 블러(일시정지 화면)는 빠지므로 `use="blur, vanilla"` 처럼 앞에 적는다. 블러는 한 프레임에 한 번만 걸 수 있어,
  원래 화면이 스스로 블러를 거는 화면(옵션 등)에 `blur, vanilla` 를 쓰면 원래 배경은 건너뛰고 로그에 경고를 남긴다.

### 원래 화면에 맡기기: `vanilla-input`, `vanilla-paint`

바닐라 위젯으로 이루어지지 않은 화면(채팅, 발전과제)은 바닐라가 직접 그리고 받는 부분을 원래 화면에 맡긴다. 게임 버전이 바뀌어도 그 부분은 바닐라를 따라간다.

```xml
<screen use="none" vanilla-input="true">                                  <!-- 입력은 원래 화면이 먼저 받는다 -->
  <stack vanilla="screen" vanilla-paint="chat" />                          <!-- 입력 줄 바탕과 채팅 기록 -->
  <stack vanilla="kind:edit" vanilla-render="true" />                      <!-- 입력 칸 -->
  <stack vanilla="screen" vanilla-paint="commandSuggestions.extractRenderState" />
</screen>
```

- `<screen vanilla-input="true">`: 키, 글자, 마우스(누르기·떼기·끌기·스크롤)를 원래 화면이 먼저 받는다. 원래 화면이 쓰지 않은 입력만 문서로 간다.
- `vanilla="screen"` 요소의 `vanilla-paint="메서드"`: 원래 화면의 그 메서드(첫 인자가 그리기 객체, 나머지 인자는 마우스 x·y와 프레임 시간)로 그 부분만 그린다.
  `경로.메서드`(`commandSuggestions.extractRenderState`)도 된다. `vanilla-paint-layer="below"` 면 문서 아래, 아니면 문서 순서대로 문서 위에 그린다.
  `vanilla-paint="chat"` 은 채팅 화면의 입력 줄 바탕과 채팅 기록이다.
- 채팅 화면을 대체해도 채팅 기록은 "채팅 중" 모양(모든 줄, 스크롤)이 된다(`ChatComponent.isChatFocused` mixin, Fabric·NeoForge).
- `vanilla-same="selectedTab"`: `vanilla-field` 값이 그 경로의 값과 같은 객체면 `vanilla-selected="true"`(고른 발전과제 탭). 경로는 목록·맵의 n 번째(`tabs.0`)와 정적 필드도 따라간다.
- 스크립트는 `uiux:screen.vanillaValue('tabs.0.type')` 로 원래 화면의 값(글자, 숫자, 열거형 이름, 아이템 id, 목록)을 읽는다. 예시 팩의 발전과제 탭이 이것으로 만든다.

## 화면 동작

- 닫기(Esc, `uiux:screen.back()`)는 원래 화면이 닫히던 대로 한다. 옵션이면 부모 화면으로, 일시정지면 게임으로 돌아간다.
- 게임으로 닫힐 때 스타일에 `screen[closing]` 규칙(또는 루트 `close-delay`)이 있으면 퇴장 애니메이션이 끝난 뒤 닫힌다(일반 화면만, [uicss-reference.md](uicss-reference.md) "닫힘 애니메이션").
- `<screen pause="true|false">` 로 싱글플레이에서 게임을 멈출지 정한다. 없으면 원래 화면을 따른다.
- 하위 화면(옵션 등)을 열었다가 돌아오면 같은 대체 화면이 다시 열리고 스크립트가 처음부터 다시 시작된다.

## 컨테이너 화면

인벤토리, 상자, 화로처럼 메뉴가 있는 화면은 같은 메뉴를 쓰는 컨테이너 화면으로 바뀐다. 슬롯 클릭, 드래그로 나누기, 더블클릭 모으기, 숫자키, 버리기,
아이템·툴팁·손에 든 아이템 그리기는 **바닐라가 그대로 한다**. 문서는 슬롯이 놓일 자리만 정한다.

```xml
<column class="panel" container-area="true">
  <item-slot slot="0" />                                    <!-- 메뉴의 슬롯 번호 하나 -->
  <item-grid from="9" count="27" columns="9" />             <!-- 연속한 슬롯들(칸 18x18) -->
  <player-model scale="30" />                               <!-- 마우스를 따라 보는 플레이어 모델 -->
</column>
```

- `<item-slot>`/`<item-grid>` 는 바닐라 모양의 슬롯 틀을 그린다(`frame="false"` 면 안 그림). 문서에 자리가 없는 슬롯은 화면 밖으로 보낸다.
- `container-area="true"` 인 요소들이 GUI 영역이다(없으면 슬롯 자리를 감싼 사각형). 이 영역 밖을 누르면 바닐라처럼 손에 든 아이템을 버리고,
  다른 모드(JEI/REI/EMI 등)는 이 영역을 기준으로 옆에 붙는다.
- 슬롯 위의 입력은 바닐라가, 그 밖은 문서가 먼저 받는다. 입력 칸에 포커스가 없으면 E/Q/숫자키/Esc 는 바닐라 컨테이너 동작이다.
- 크리에이티브 인벤토리는 아직 대체하지 않는다.

### 바닐라와 똑같이(1대1): `<screen vanilla-slots="true">`

슬롯을 옮기지 않고 바닐라 자리에 두며, GUI 영역(`leftPos/topPos/imageWidth/imageHeight`)은 원래 화면을 매 프레임 따른다. 문서는 그림만 정한다.

```xml
<screen vanilla-slots="true" use="none">
  <stack class="gui" vanilla="screen">                          <!-- 원래 화면의 GUI 영역 -->
    <image class="bg" vanilla-field="texture" />                 <!-- 화로 종류마다 다른 배경 -->
    <stack class="burn" vanilla-field="menu.getBurnProgress" vanilla-scale="width 24"><image .../></stack>
    <label vanilla-field="title" vanilla-left="titleLabelX" vanilla-top="titleLabelY" />
  </stack>
  <stack vanilla="type:ImageButton" vanilla-render="true" />     <!-- 레시피 책 버튼 -->
</screen>
```

- `vanilla="screen"` 은 원래 화면 자신이다(컨테이너면 GUI 영역). 안의 `vanilla-field` 는 화면의 값(제목, `menu.isLit`, `containerRows` ...)을 읽는다.
- `vanilla-scale="속성 배수 [더할 값]"` 은 숫자 값을 `ceil(값×배수)+더할 값` px 로 바꿔 그 속성에 둔다(진행도 막대, 상자 칸 수만큼의 높이).
  `overflow: hidden` 상자 안에 스프라이트를 두면 일부만 보이게 그릴 수 있다(화로 불꽃, 화살표).
- `vanilla-left`/`vanilla-top` 은 숫자 필드(`titleLabelX` 등)를 자리로 쓴다.
- 원래 화면에 레시피 책이 있으면(인벤토리, 화로, 제작대) 그리기·입력·고스트 레시피·서버의 레시피 갱신을 원래 화면의 레시피 책이 처리하고,
  인벤토리의 상태 효과 목록도 원래 화면이 그린다. 예시 팩의 inventory/chest/furnace 가 이 방식이다.

## 바닐라 GUI 스프라이트

`<image src="sprite:minecraft:widget/button"/>` 는 게임의 GUI 아틀라스 스프라이트를 그린다. 스프라이트의 늘이기 방식(nine-slice, tile)을 따른다.
CSS 로도 바꿀 수 있어서 상태마다 다른 스프라이트를 쓸 수 있다.

```css
.mc-btn > image { width: fill; height: fill; src: "sprite:minecraft:widget/button"; }
.mc-btn:hover > image { src: "sprite:minecraft:widget/button_highlighted"; }
```

스프라이트는 둥근 모서리와 색 필터를 적용하지 않고 상자 전체에 한 번에 그린다(`tint` 는 적용된다).

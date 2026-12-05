[English](Replacing-Vanilla-Screens) · **한국어**

# 바닐라 화면 대체

![내장 vanilla 팩이 대신한 타이틀 화면](images/Replacing-Vanilla-Screens-title.png)

UI 팩이 마인크래프트의 기존 화면(타이틀, 일시정지, 옵션, 인벤토리 ...)을 `.uiml` 화면으로 바꿔 끼운다.
원래 화면이 대체 화면 뒤에서 보이지 않게 계속 돌기 때문에, 다른 모드가 그 화면에 붙인 버튼과 오버레이는 사라지지 않는다.

## 켜기

화면 대체는 **기본으로 꺼져 있다**. 사용자가 `config.toml` 이나 게임 안 설정 화면의 화면·HUD 탭([설정](Configuration-ko))에서 켜기 전에는 아무 화면도 바꾸지 않는다.

```toml
[screens]
enabled = true                    # 화면 대체 켜기(기본 false)
packs = "better_uiux:vanilla"     # 쉼표로 여러 개, 앞의 팩이 우선. 비워 두면 better_uiux:vanilla
foreignWidgets = "overlay"        # 다른 모드의 버튼을 둘 자리가 화면에 없을 때: overlay | vanilla | hide
```

- `enabled` 가 없는 예전 설정 파일은 `packs` 를 적어 두었으면 켠 것으로 본다.
- `packs = "*"` 는 읽힌 팩 전부를 쓴다. 서버가 보낸 팩([서버 동기화](Server-Sync-ko))은 화면을 바꿀 수 없다.
- 대체 화면이 바닐라 화면을 덮어 그리므로 다른 모드가 붙인 것 중 일부가 보이지 않을 수 있다. 설정 화면에도 이 경고가 나온다.
- 대체 화면의 스크립트는 **`[scripting] enabled` 와 상관없이** 돈다(사용자가 팩을 직접 골랐으므로). 명령 허용 목록(`[scripting] commands`)은 그대로 적용된다.
- 다음 경우에는 대체하지 않고 바닐라 화면을 그대로 쓴다.
  - 팩 화면을 읽지 못했다(파일 없음, XML 오류). 오류 화면은 띄우지 않고 위치·코드 프레임과 함께 로그에 한 번 남긴다([오류 오버레이](Error-Overlay-ko)).
  - 화면에 `<script>` 가 있는데 스크립트 런타임(script-graal)이 없다.
  - `foreignWidgets` 가 `vanilla` 인데 다른 모드가 위젯을 붙였다(아래 참고).

### 슬라이드 메뉴 팩

`better_uiux:slide_menu` 는 일시정지 메뉴를 왼쪽에서 미끄러져 나오고 닫힐 때 다시 들어가는 사이드 패널로 바꾼다
([UICSS 레퍼런스](UICSS-Reference-ko)의 "닫힘 애니메이션"). 타일은 `vanilla-place="element"` 로 바닐라 일시정지 버튼에 묶인다.
왼쪽 레일의 나가기 버튼 위 단추는 Better UI/UX 설정을 연다(`onClick="better_uiux:open_config"`).
`packs = "better_uiux:slide_menu"` 로 켠다(다른 다시 만든 화면도 쓰려면 `better_uiux:vanilla` 앞에 둔다).

### 내장 바닐라 팩

모드에는 다음 화면을 다시 만든 팩 `better_uiux:vanilla` 가 들어 있다. `packs` 를 비워 두면 이 팩을 쓴다.

| 화면 | 화면 id | 파일 |
|---|---|---|
| 타이틀 | `minecraft:title` | `title.uiml` |
| 일시정지(게임 메뉴) | `minecraft:pause` | `pause.uiml` |
| 옵션 | `minecraft:options` | `options.uiml` |
| 옵션 목록: 비디오, 소리, 채팅, 마우스, 접근성, 글꼴, 조작, 키 설정 | `minecraft:video_settings`, `minecraft:sound_options`, `minecraft:chat_options`, `minecraft:mouse_settings`, `minecraft:accessibility`, `minecraft:font_options`, `minecraft:controls`, `minecraft:keybinds` | `option-list.uiml`(모두 한 파일) |
| 월드 선택 | `minecraft:select_world` | `select-world.uiml` |
| 멀티플레이 | `minecraft:multiplayer` | `multiplayer.uiml` |
| 플레이어 인벤토리 | `minecraft:inventory` | `inventory.uiml` |
| 상자, 통, 엔더 상자 ...(1~6줄) | `minecraft:container/generic_9x1` … `generic_9x6` | `chest.uiml` |
| 화로, 용광로, 훈연기 | `minecraft:container/furnace`, `blast_furnace`, `smoker` | `furnace.uiml` |
| 채팅 | `minecraft:chat` | `chat.uiml` |
| 발전과제 | `minecraft:advancements` | `advancements.uiml` |

HUD 예시 `hud.uiml` 도 들어 있으며, 따로 `[hud] ids = "better_uiux:vanilla/hud"` 로 켠다([HUD](HUD-ko)).
공통 스타일은 `assets/css/vanilla.uicss` 에, 옵션 목록의 줄을 만드는 범용 스크립트는 `assets/js/vanilla-list.uijs` 에 있다.

대부분 바닐라와 1대1 인 화면이다. 요소가 원래 화면의 위젯에 묶여 있어서([바닐라 위젯에 묶기](#바닐라-위젯에-묶기)) 팩은 모양만 정한다.
그래서 이 팩에서 시작하기 좋다.

1. 모드 jar 안의 `uiux/vanilla/` 폴더(또는 [소스 트리](https://github.com/MaGyul/Better-UI-UX/tree/main/backend-mc26/src/main/resources/uiux/vanilla))를
   `<게임 폴더>/uiuxpacks/myvanilla/` 로 복사한다.
2. 바꾸지 않을 화면은 파일과 `manifest.json` 의 `replaces` 에서 지운다.
3. 내 팩을 앞에, 내장 팩을 뒤에 적는다. 지운 화면은 내장 팩의 것이 쓰인다:
   `packs = "packs:myvanilla, better_uiux:vanilla"`.

폴더 팩은 핫리로드되므로 화면을 연 채로 복사본을 고칠 수 있다([UI 팩](UI-Packs-ko#편집과-핫리로드)). 컨테이너 화면(인벤토리, 상자, 화로)도 그렇다. 열린 컨테이너는 닫히지 않고, 새 파일이 깨졌으면 고칠 때까지 옛 화면이 남는다.

## manifest.json 에서 정하기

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

- 키는 화면 id, 값은 팩 안의 `.uiml` 경로다(`.uiml` 은 빼도 된다). 여러 id 가 같은 파일을 가리켜도 된다.
- manifest 의 `foreignWidgets` 는 설정 값보다 우선한다. 모르는 값은 경고와 함께 무시한다.
- `[screens] packs` 에 적힌 팩의 `replaces` 만 적용되고, 같은 화면 id 를 여러 팩이 바꾸면 앞에 적힌 팩이 이긴다.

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
| `minecraft:credits` | 제작진 및 저작자 표시 |
| `minecraft:advancements` | 발전과제 |
| `minecraft:stats` | 통계 |
| `minecraft:chat` | 채팅 |
| `minecraft:video_settings` | 비디오 설정 |
| `minecraft:sound_options` | 음악 및 소리 |
| `minecraft:controls` | 조작 |
| `minecraft:keybinds` | 키 설정 |
| `minecraft:mouse_settings` | 마우스 설정 |
| `minecraft:chat_options` | 채팅 설정 |
| `minecraft:skin_customization` | 스킨 사용자 지정 |
| `minecraft:online_options` | 온라인 |
| `minecraft:font_options` | 글꼴 |
| `minecraft:inventory` | 플레이어 인벤토리(서바이벌) |
| `<이름공간>:container/<메뉴>` | 메뉴 종류로 정하는 컨테이너 화면: `minecraft:container/generic_9x3`(상자), `minecraft:container/furnace`, 모드 메뉴는 `mymod:container/backpack` |
| `class:net.minecraft.client.gui.screens.inventory.HorseInventoryScreen` | 말 인벤토리(말, 당나귀, 노새, 라마 …). 그 메뉴에는 메뉴 종류가 없어서 `class:` id 를 받는다 |
| `class:net.minecraft.client.gui.screens.inventory.NautilusInventoryScreen` | 노틸러스 인벤토리(같은 까닭) |
| `class:<클래스 이름>` | 그 밖의 화면(다른 모드의 화면 포함) |

- id 는 `<이름공간>:<경로>`(이름공간은 `a-z 0-9 _ . -` 로 32자까지, 경로는 `a-z 0-9 _ . / -` 로 96자까지)이거나 `class:<클래스 이름>` 이다.
  `replaces` 의 다른 키는 경고와 함께 무시한다.
- id 는 **정확한 클래스**로 정한다. 바닐라 화면을 상속한 모드 화면은 바닐라 id 를 받지 않아서 기본으로는 건드리지 않는다.
  그 화면도 바꾸려면 `class:com.example.FancyTitleScreen` 처럼 적는다.
- 컨테이너도 같다. 모드의 컨테이너 화면은 `AbstractContainerScreen` 이나 `AbstractRecipeBookScreen` 을 바로 상속했을 때만 메뉴 id 를 받는다.
- 크리에이티브 인벤토리는 `class:` id 로 적어도 대체하지 않는다(클라이언트 전용 메뉴 위에서 돈다). 크리에이티브 모드에서는 `minecraft:inventory` 도 쓰이지 않아 E 는 바닐라 크리에이티브 인벤토리를 연다.
- 입력이나 슬롯을 스스로 처리하는 컨테이너 화면은 문서가 **꾸미기 모드**가 아니면 바닐라로 남는다: 마법 부여대, 석재 절단기, 베틀, 주민 거래, 제작기, 모루, 그리고 대부분의 모드 기계 화면. `/uiux screens` 는 "kept (screen has own input: …)" 를 보인다.
  꾸미기 모드 `<screen vanilla-slots="true" vanilla-input="true">` 는 이 화면도 대체한다: 입력과 슬롯·글자·단추·툴팁·든 아이템은 원래 화면이 하고,
  문서는 배경과 꾸밈을 그린다(마법 부여 줄 같은 원래 화면의 배경을 남기려면 `use="vanilla"`). 문서의 상호작용 요소 누르기와 문서 입력 칸의 글자는 문서가 받는다.
  `vanilla-slots` 없이 `vanilla-input` 만 쓰면 경고와 함께 바닐라로 남는다. 상자, 셜커 상자, 호퍼, 발사기, 제작대, 화로, 양조기, 지도 제작대, 숫돌, 신호기, 대장장이 작업대, 말 인벤토리, 플레이어 인벤토리는 대체할 수 있다.
- 독서대처럼 슬롯이 없는 메뉴 화면은 대체하지 않는다(`minecraft:container/lectern` 은 아무것도 맞지 않는다).
- `/uiux screens` 는 지금 화면의 id 와 클래스, 대체 여부와 대체한 화면, 그 화면의 외래 위젯, 마지막으로 열린 화면의 결과를 보여 준다.
  모드 화면의 id 를 알아내는 가장 빠른 방법이다.

## 다른 모드가 붙인 버튼

화면을 대체할 때 원래 화면을 보이지 않게 만들어 평소처럼 `init` 까지 돌린다(**그림자 화면**). 그동안 다른 모드의 init 훅도 모두 돌아서
그 모드들이 붙인 위젯을 모을 수 있다. 이것을 **외래 위젯**이라고 부른다. 다음 중 하나면 외래 위젯이다.

1. 로더의 가장 이른 init 후 훅(Fabric `AFTER_INIT` 의 이른 단계, NeoForge `Init.Post` HIGHEST) 때는 없던 위젯이다.
2. 위젯 클래스가 마인크래프트 패키지 밖에 있다(mixin 으로 붙인 모드 위젯).
3. 아는 화면에서 일반 `Button` 인데 번역 키가 그 화면의 바닐라 키가 아니다.

외래 위젯은 문서의 `<mod-widgets>` 자리에 놓인다([속성](Built-in-Tags-ko#대체-화면과-컨테이너-화면)).

```xml
<screen>
  <column gap="4">
    <label text="내 타이틀 화면" />
    <mod-widgets direction="column" gap="4" fill="true" exclude="modmenu" />
  </column>
</screen>
```

- 위젯은 원래 모양 그대로 그려지고, 마우스 입력도 원래 위젯이 받는다.
- 요소가 이미 `vanilla="..."` 로 묶은 외래 위젯(Mod Menu 버튼에 묶은 타일 등)은 `<mod-widgets>` 에서 빠진다. 그래서 그 요소가 클릭을 받는다.
- `<mod-widgets>` 가 없으면 `foreignWidgets` 정책을 따른다.
  - `overlay`(기본): 원래 화면이 정한 자리에 그리고, 그 자리에서 입력도 받는다.
  - `vanilla`: 외래 위젯이 하나라도 있으면 대체하지 않고 바닐라 화면을 연다.
  - `hide`: 그리지 않는다(로그에 경고).
- 다른 모드가 원래 화면 위에 그리는 것(Fabric `ScreenEvents.afterExtract`, NeoForge `ScreenEvent.Render.Post`)과 tick, 닫기 이벤트도 원래 화면에서 계속 일어난다.
- 대체된 컨테이너 화면에서 모든 컨테이너 화면을 꾸미는 모드(정렬 단추 등)는 원래 화면과 대체 화면 둘 다에 위젯을 붙인다.
  Better UI/UX 는 그런 위젯을 대체 화면의 사본과 하나씩 짝짓고(같은 클래스, 같은 글, 가장 가까운 자리·크기) 대체 화면 쪽을 남긴다.
  그 사본은 같은 id 로 외래 위젯 목록에 남는다. 그래서 `<mod-widgets>` 로 놓을 수 있고, `foreignWidgets()` 에 나오고, `press(id)` 로 누를 수 있다. 원래 화면 쪽 중복만 그리지 않는다.
  `<mod-widgets>` 요소가 그 사본을 놓으면 다른 외래 위젯처럼 문서가 그 자리에 그리고 누름도 넘긴다. 조상의 잘라내기(`overflow: hidden`, `<scroll>`)·변환·불투명도가 걸리고, 모달 `<dialog>` 나 열린 `<popover>` 안이면 그 덮개 위에 그려지고 눌린다. 이렇게 놓인 입력 칸을 누르면 원래 자리에서처럼 그 칸에 포커스가 간다.
  모드가 원래 화면에만 붙인 위젯은 보통 외래 위젯으로 남는다. `<mod-widgets>` 요소가 그 단추를 더 놓지 않으면(숨기거나 지움) 단추는 모드가 정한 자리로 돌아간다.
  원래 화면의 tick·그리기·닫기 이벤트는 그대로 일어나므로 그런 모드의 훅은 두 화면 모두에서 돈다.
- 스크립트에서는 `require('uiux:screen').foreignWidgets()` 로 목록을 읽고 `press(id)` 로 누를 수 있다(로컬 팩만). 모드 버튼을 자기 스타일로 다시 그릴 수 있다
  ([uiux:screen](Script-Modules-ko#uiuxscreen)).

한계:

- 외래 위젯은 마우스 입력만 받는다. 포커스가 있는 입력 칸의 키보드 입력은 아직 넘기지 않는다.
- 그리기 전용 요소(`addRenderableOnly`)는 모으지 않는다.
- mixin 으로 바닐라 `Button` 을 그대로 붙이고 바닐라 번역 키를 쓰는 모드의 버튼은 바닐라 위젯으로 판정된다.
- NeoForge 에는 화면 단위 tick 이벤트가 없어서, 대체된 화면에서 다른 모드의 tick 훅이 돌지 않는다. 원래 화면 자신의 tick 은 두 로더 모두 돈다. 위젯의 모드 id 는 Fabric 에서만 알 수 있다.

## 바닐라 위젯에 묶기

바닐라와 똑같은 화면을 만들 때는 `vanilla="..."` 로 요소를 원래 화면의 위젯에 묶는다. 묶인 요소는 그 위젯의 자리·크기(`position: fixed` 로), 보임,
활성 상태(`:disabled`), 툴팁을 따르고, 누르기·끌기·스크롤·글자 입력은 **그 위젯이 바닐라 그대로 처리한다**. 그래서 창 크기, GUI 배율, 데모 모드,
싱글/멀티에 따라 바뀌는 버튼, 다른 모드가 옮긴 버튼까지 바닐라와 같고, 팩은 모양만 정한다. 내장 타이틀·일시정지 화면이 이 방식이다.

```xml
<screen use="panorama">
  <stack class="mc-btn" vanilla="menu.singleplayer|menu.playdemo"><image /><label vanilla-message="" /></stack>
  <stack class="mc-btn" vanilla="options.language"><image /><image vanilla-icon="" /></stack>
  <stack class="mc-btn" vanilla="menu.quit"><image /><label vanilla-message="" /></stack>
  <stack vanilla="type:EditBox" vanilla-render="true" />
</screen>
```

| 고르기 | 고르는 것 |
|---|---|
| `menu.options`, `key:menu.options` | 글자의 번역 키가 이것인 위젯. 같은 키가 여럿이면 `key:menu.options#2` |
| `text:...` | 이 글자를 그대로 보여 주는 위젯 |
| `index:3` | 화면의 위젯 순서에서 이 자리의 위젯(목록 안의 위젯 포함, 0부터) |
| `type:EditBox` | 위젯 클래스의 간단한 이름(`#n` 가능) |
| `kind:list` | 위젯 종류: `list`, `slider`, `edit`, `checkbox`, `cycle`, `icon`, `button`, `text`, `other`(`#n` 가능) |
| `entry:4` | 목록의 줄(모든 목록의 줄을 화면 순서로). 줄의 안쪽 사각형을 따르고, `vanilla-message` 는 줄의 이름(키 설정의 동작 이름 등) |
| `a\|b` | 앞에서부터 처음 찾은 것 |

위젯을 찾지 못하면 요소를 숨긴다. 묶인 위젯은 외래 위젯 목록과 overlay 에서 빠진다.
1대1 화면에는 보통 `<mod-widgets>` 를 두지 않는다. 그러면 다른 모드의 버튼이 `overlay` 정책으로 원래 자리에 나온다.

### 묶인 요소 안에서

| 속성 | 하는 일 |
|---|---|
| `vanilla-message` | 위젯의 글자를 보여 준다. `<rich-text>` 면 서식(색, 굵게, 밑줄)째 따른다. 키 설정의 "> 키 <", 옵션 목록의 머리글에 쓴다 |
| `vanilla-icon` | `<image>` 에: 아이콘 버튼의 스프라이트(활성, 비활성, 호버)와 크기를 따른다 |
| `vanilla-handle` | 슬라이더에 묶인 요소 안에서: 값에 맞춰 `left` 가 바뀐다(손잡이 폭 8). 슬라이더 요소에는 `vanilla-value` 가 붙는다 |
| `vanilla-list-background`, `vanilla-separator="top\|bottom"`, `vanilla-scroll-track`, `vanilla-scroller` | 목록에 묶인 요소 안에서: 바닐라 목록의 배경 타일(목록과 함께 스크롤), 구분선, 스크롤 막대와 같은 자리·크기가 된다. 목록 요소에는 `vanilla-in-world`, `vanilla-scroll`, `vanilla-scroll-max` 가 붙는다 |
| `vanilla-place="element"` | 반대로 바닐라 위젯을 문서가 배치한 요소 자리로 옮긴다. 누르기·툴팁·활성 상태는 그대로 바닐라가 맡으므로 자유 배치(사이드 메뉴의 타일 격자)에서도 동작은 원래 화면에 맡긴다. `translate` 이동은 따르지 않는다(배치된 자리 기준) |
| `vanilla-render="true"` | 요소는 그리지 않고 바닐라 위젯(또는 목록 줄) 자체를 그 자리에 그린다. 입력 칸, 체크박스, 다른 모드가 넣은 줄에 쓴다 |
| `vanilla-field="serverData.motd"` | 묶인 줄·위젯의 값을 필드나 인자 없는 메서드를 점으로 따라가 보여 준다(아래) |
| `vanilla-same="selectedTab"` | `vanilla-field` 와 함께: 값이 이 경로의 값과 같은 객체면 `vanilla-selected="true"` |

`vanilla-field` 는 값을 알맞은 곳에 넣는다. 글자는 `text`(`<rich-text>` 면 서식째), Identifier 는 `src`(`vanilla-sprite` 가 있으면 GUI 스프라이트),
월드·서버 아이콘은 그 텍스처, 줄이 그리는 글자 위젯(StringWidget)은 그 자리와 글자, 그 밖의 값(참/거짓, 상태)은 `vanilla-value` 속성이 된다. 글자, 숫자, 참/거짓, id, 아이템 스택이 아닌 값은 `object` 로 보인다.
경로는 아래 [읽을 수 있는 멤버](#읽을-수-있는-멤버)만 따라간다. 내장 팩의 월드 줄과 서버 줄이 이것으로 만들어진다.

목록 줄과 그 안의 위젯 요소에는 줄의 boolean 필드가 `data-<이름>` 속성으로 붙는다(키 설정의 `data-has-collision`). 줄 요소에는 `vanilla-selected`(고른 줄),
`vanilla-focused`(목록에 포커스)도 붙어서 CSS 속성 선택자로 꾸밀 수 있다.

#### 읽을 수 있는 멤버

`vanilla-field`, `vanilla-left`, `vanilla-top`, `vanilla-same`, `uiux:screen.vanillaValue` 는 아래 멤버만 따라간다. 그 밖의 경로는 아무것도 주지 않는다.

| 객체 | 멤버 |
|---|---|
| 발전과제 화면 | `leftPos` `topPos` `tabs` `selectedTab` `tabPage` |
| 발전과제 탭 | `type` `index` `icon` `title` `getPage` |
| 월드 목록 줄 | `icon` `worldNameText` `idAndLastPlayedText` `infoText` `summary` |
| 월드 요약(`summary`) | `isLocked` `isCompatible` `requiresManualConversion` `shouldBackup` `isDowngrade` |
| 서버 목록 줄 | `icon` `serverData` `statusIcon` |
| 서버 정보(`serverData`) | `name` `motd` `status` |
| 컨테이너 화면 | `title` `playerInventoryTitle` `titleLabelX` `titleLabelY` `inventoryLabelX` `inventoryLabelY`, `menu`(그 멤버로 가는 걸음으로만) |
| 상자 화면 | `containerRows` |
| 화로 화면 | `texture` `litProgressSprite` `burnProgressSprite` |
| 화로 메뉴(`menu`) | `isLit` `getLitProgress` `getBurnProgress` |
| 목록·맵 | 숫자 index(`tabs.0`)와 `size` |

모드는 `UiApi.allowVanillaPath(Class, 멤버)` 로 자기 화면의 멤버를 열 수 있다([Java API](Java-API-ko#대체-화면)).

### 목록과 스크립트

- 목록의 줄은 화면·모드마다 달라서 스크립트가 만든다. `require('uiux:screen').vanilla()` 가 화면의 위젯과 줄을 돌려주고, 그것으로
  `vanilla="entry:n"` / `vanilla="index:n"` 요소를 만든다. 내장 `assets/js/vanilla-list.uijs` 가 옵션 목록, 조작, 키 설정에 이렇게 한다.
- 원래 화면의 위젯·줄 구성이 바뀌면(월드 목록을 다 읽음, 서버 추가·삭제) `uiux:screen` 이 `vanilla` 이벤트를 보낸다. 그때 줄을 다시 만든다.
- `uiux:screen.vanillaValue('tabs.0.type')` 은 원래 화면의 값(글자, 숫자, 열거형 이름, 아이템 id, 목록)을 같은 [읽을 수 있는 멤버](#읽을-수-있는-멤버)로 읽는다. 내장 발전과제 탭이 이것을 쓴다.
- 줄 요소들을 목록에 묶인 `overflow: hidden` 요소 안에 두면 목록 사각형으로 잘린다. 목록 안 위젯에 대한 입력은 바닐라처럼 목록을 거쳐 간다.
  스크롤로 보이지 않게 된 줄의 위젯은 화면 밖으로 옮겨진다.
- 원래 화면이 처음 포커스를 준 입력 칸(월드 검색)은 대체 화면에서도 포커스를 받는다. 키 설정이 다음 키를 기다리는 동안에는 키와 마우스를 원래 화면이 받는다.
- 포커스가 있는 UIML 입력 칸(`<textfield>`, `<textarea>`, `<number>`)이 연결한 바닐라 입력 칸(`vanilla="kind:edit"`)보다 먼저 키와 글자를 받는다.
  다른 곳을 누르면 바닐라에서 다른 위젯을 누를 때처럼 연결 입력 칸의 포커스가 풀린다. 바닐라에서도 포커스를 잃지 않는 칸(채팅 입력, 모루 같은 이름 칸)은 예외다.
  UIML 칸이 포커스를 놓으면(Esc, 다른 곳 클릭, 슬롯이나 바닐라 조작 클릭) 글 입력이 그런 칸으로 돌아간다.

### 배경

`<screen use="...">` 로 바닐라 배경을 그대로 쓸 수 있다. `vanilla` 는 원래 화면이 그리던 배경을 그 순서 자리에, `panorama` 는 타이틀 파노라마만
(월드 밖에서, 블러 없이) 그린다. 원래 화면이 "맨 위 화면일 때만" 거는 블러(일시정지)는 빠지므로 `use="blur, vanilla"` 처럼 앞에 적는다.
블러는 한 프레임에 한 번만 걸 수 있어서, 스스로 블러를 거는 화면(옵션 등)에 `blur, vanilla` 를 쓰면 원래 배경을 건너뛰고 로그에 경고를 남긴다.

### 원래 화면에 맡기기: vanilla-input, vanilla-paint

바닐라 위젯으로 이루어지지 않은 화면(채팅, 발전과제)은 바닐라가 직접 그리고 받는 부분을 원래 화면에 맡긴다. 게임 버전이 바뀌어도 그 부분은
바닐라를 따라간다. 내장 채팅 화면이 이렇다.

```xml
<screen use="none" vanilla-input="true">
  <stack vanilla="screen" vanilla-paint="chat" />
  <stack vanilla="kind:edit" vanilla-render="true" />
  <stack vanilla="screen" vanilla-paint="commandSuggestions.extractRenderState" />
</screen>
```

- `<screen vanilla-input="true">`: 키, 글자, 마우스(누르기·떼기·끌기·스크롤)를 원래 화면이 먼저 받는다. 원래 화면이 쓰지 않은 입력만 문서로 간다. 다만 포커스를 가진 문서 입력 칸(`<textfield>`, `<number>`, `<textarea>`)은 바닐라 입력 칸처럼 키와 글자를 먼저 받는다: 포커스를 잃지 않는 채팅 입력 줄이 그 칸에 친 글자를 가져가지 않는다. 원래 화면이 누름을 받으면(채팅 입력 줄, 채팅의 링크) 문서 입력 칸의 포커스가 풀려 그 뒤의 키(Enter, ↑ 기록)는 다시 원래 화면이 받는다.
  컨테이너 화면(인벤토리, 상자 …)에서는 `vanilla-input` 이 `vanilla-slots="true"` 와 함께일 때만 된다(꾸미기 모드). 아니면 [컨테이너 화면](#컨테이너-화면)의 입력 순서를 따른다.
- `vanilla-input` 이 없으면 문서가 쓰지 않은 Tab, 화살표, Enter, Space 는 바닐라처럼 원래 화면이 받는다: Tab 은 원래 화면의 위젯 사이로 포커스를 옮기고(목록이면 포커스 줄로 스크롤), Enter/Space 는 포커스 위젯을 누른다. 묶인 위젯은 포커스가 있는 동안 `vanilla-focused="true"` 가 붙고(슬라이더는 Enter 로 값을 바꾸는 동안 `vanilla-editing="true"` 도), 팩이 포커스 모양을 그릴 수 있다. `better_uiux:vanilla` 는 바닐라처럼 그린다. Esc 는 그대로 대체 화면을 닫는다.
- `vanilla="screen"` 은 원래 화면 자신에 묶는다. 거기에 `vanilla-paint="메서드"` 를 주면 원래 화면의 그 메서드(첫 인자가 그리기 객체, 나머지는 마우스 x·y 와
  프레임 시간)로 그 부분만 그린다. `경로.메서드` 도 된다. `vanilla-paint-layer="below"` 면 문서 아래에, 아니면 문서 순서대로 그린다.
- `vanilla-paint="chat"` 은 채팅 화면의 입력 줄 바탕과 채팅 기록이다. 채팅을 대체해도 채팅 기록은 "채팅 중" 모양(모든 줄, 스크롤)으로 나온다.
- `vanilla-paint` 는 `extractInside`, `extractTooltips`(발전과제), `commandSuggestions.extractRenderState`, `chat`, 바닐라 컨테이너 화면의 `extractBackground`([바닐라와 똑같이](#바닐라와-똑같이1대1-vanilla-slots)) 만 부른다. 그 밖의 이름은 경고를 남기고 무시한다.

## 화면 동작

- 닫기(Esc, `uiux:screen.back()`)는 원래 화면이 닫히던 대로 한다. 옵션이면 부모 화면으로, 일시정지면 게임으로 돌아간다.
- `<screen pause="true|false">` 로 싱글플레이에서 게임을 멈출지 정한다. 없으면 원래 화면을 따른다.
- 하위 화면(옵션, 팩 화면 등)을 열었다가 돌아오면 같은 대체 화면이 다시 열린다. 인벤토리·상자 같은 컨테이너 화면도 같다(레시피 책·슬롯이 그대로다). 스크립트가 있는 문서는 파일에서 새로 읽고 스크립트가 처음부터 다시 시작된다. 그래서 스크립트가 만든 요소가 겹치지 않는다(입력한 글·스크롤도 처음으로 돌아간다). 스크립트가 없는 문서는 상태가 그대로다.
- `uiux:screen.openVanilla(id)` 는 대체하지 않고 바닐라 화면을 연다([uiux:screen](Script-Modules-ko#uiuxscreen)). 그 화면의 하위 화면에서 돌아와도 바닐라로 남는다(예: 옵션 -> 비디오 설정 -> 완료).

## 컨테이너 화면

<img src="images/Replacing-Vanilla-Screens-inventory.png" alt="vanilla 팩이 대신한 인벤토리" width="49%"> <img src="images/Replacing-Vanilla-Screens-chest.png" alt="vanilla 팩이 대신한 상자" width="49%">

인벤토리, 상자, 화로, 모드 컨테이너처럼 메뉴가 있는 화면은 같은 메뉴를 쓰는 컨테이너 화면으로 바뀐다. 슬롯 클릭, 드래그로 나누기, 더블클릭 모으기,
숫자키, 버리기, 아이템·툴팁·손에 든 아이템 그리기는 **바닐라가 그대로 한다**. 문서는 `<item-slot>`, `<item-grid>`, `<player-model>` 로
슬롯이 놓일 자리만 정한다([내장 태그 → 인벤토리 칸](Built-in-Tags-ko#인벤토리-칸)).

```xml
<screen>
  <column class="panel" container-area="true">
    <item-slot slot="0" />
    <item-grid from="9" count="27" columns="9" />
    <player-model scale="30" />
  </column>
</screen>
```

- `<item-slot>` 과 `<item-grid>` 는 바닐라 모양의 슬롯 틀을 그린다(`frame="false"` 면 안 그린다). 문서에 자리가 없는 슬롯은 화면 밖으로 보낸다.
- 메뉴 슬롯 하나는 칸 하나에만 간다. 보이는 두 칸이 같은 슬롯을 가리키면 먼저 것(`<item-slot>` 이 `<item-grid>` 보다 먼저, 그다음 문서 순서)이 갖고 다른 칸은 비어 있다.
  메뉴에 없는 번호의 칸(상자의 `slot="500"` 등)도 비어 있다. 둘 다 요소마다 한 번 문서 경고를 낸다.
- 보이는 칸이 없는 슬롯은 화면 밖으로 옮길 뿐 메뉴에는 그대로 있다. Shift 클릭 빠른 이동(바닐라 `quickMoveStack`)이 그 슬롯으로 아이템을 옮길 수 있다.
  그러니 빠른 이동이 닿는 슬롯은 모두 놓거나, 보이지 않는 슬롯에 아이템이 들어갈 수 있음을 받아들인다.
- 슬롯은 매 프레임 자기 요소를 따른다. 그래서 `<scroll>` 안의 격자는 스크롤을 따라 움직이고, `{binding}` 글·언어·늦게 정해진 그림 크기·팝오버가 배치를 옮겨도 슬롯이 제자리를 지킨다.
  조상을 이동(translate)하면 전이·`animate()` 중에도 슬롯이 따라가고, 크기·회전 아래에서는 변환된 칸 가운데에 놓는다(경고 하나).
  보이는 영역 밖으로 (반쯤이라도) 나간 줄, 숨은 칸, 다른 요소에 가려진 칸은 화면 밖으로 보내 다른 UI 위에서 보이거나 눌리지 않는다.
  슬롯 위에 그리는 요소에는 `pointer-events: none` 을 써야 한다. 아니면 가려진 슬롯을 쓸 수 없다(요소마다 경고 하나)([자세히](Built-in-Tags-ko#대체된-컨테이너-화면에서)).
- `container-area` 가 켜진(`container-area`, `=""`, `="true"`, HTML 처럼 읽어 `"false"` 만 꺼짐) 보이는 요소들이 GUI 영역이다(숨긴 것은 무시한다: 숨긴 조상, 비활성 탭, 닫힌 대화상자, `visibility: hidden`, `opacity: 0`).
  없으면 슬롯을 모두 담은 가장 가까운 요소(보통 패널), 그것도 없으면 슬롯들을 감싼 사각형이다.
  슬롯 위는 늘 안쪽이다. 이 영역 밖을 누르면 바닐라처럼 손에 든 아이템을 버린다.
  이 영역은 화면의 `leftPos`/`topPos`/`imageWidth`/`imageHeight` 이기도 하다. 레시피 뷰어(JEI, REI, EMI 등)는 이것을 보고 GUI 옆에 창을 놓는다.
  뷰어가 원래 화면 클래스에 등록한 처리기(배제 영역, 화로 화살표 같은 클릭 영역, 레시피 책 처리기)는 대체 화면에 붙지 않는다.
  모드는 `UiContainerScreen.extraAreas()`(열린 레시피 책, 효과 열, GUI 영역 밖의 문서 요소)를 뷰어의 배제 영역으로 넘길 수 있다.
  뷰어가 바닐라 화면 클래스 하나에 등록한 것(화로 화살표 같은 클릭 영역, 피할 영역)은 대체 화면에 맞지 않을 수 있다.
  `vanilla-slots` 문서에서는 원래 화면이 바깥을 정하고, `container-area` 요소가 그 영역에 더해진다.
  `container-area` 가 하나도 없는 문서는 이 기본값을 알리는 안내를 받는다(로그와 개발 오류 배지에만).
- 슬롯 위의 마우스 입력은 바닐라가 받는다. 슬롯 위의 `pointerdown`·`pointerup`·`click` 은 문서에 가지 않으므로 스크립트가 슬롯 클릭을 막을 수 없다.
  호버, `:hover`, `pointermove`, `pointerenter`, `pointerleave` 는 간다. 그 밖에서는 누름을 받는 것 위에서만 문서가 먼저다: 단추·`onClick`, 입력 위젯(`<scroll>` 은 스크롤 막대만, `<tabs>` 는 탭 머리글만),
  자기 포인터·클릭 리스너가 있는 요소, `context-menu`(오른쪽 단추, 뿌리의 것도).
  빈 곳, 화면을 덮는 `<scroll>` 몸통, 표시만 하는 위젯 위에서는 바닐라가 먼저 받고(GUI 영역 밖이면 손에 든 아이템을 버린다) 문서도 pointerdown 을 받는다.
  document·window 수준 리스너만으로는 바닐라의 클릭을 가져가지 않는다([스크립트](Scripting-ko#이벤트)).
- 슬롯 위의 마우스 휠은 바닐라가 먼저 받고(번들이 아이템을 고른다), 쓰지 않으면 문서로 간다. 그래서 슬롯으로 꽉 찬 스크롤도 칸 위에서 스크롤된다.
- 드롭다운(`<select>`, 색 고르개 ...)이나 모달 `<dialog>` 가 열려 있으면 마우스 입력은 모두 문서가 먼저 받고, 열린 `<popover>` 안의 입력도 그렇다.
  그 아래의 슬롯은 호버·클릭·툴팁이 없다. 열린 popover 밖의 슬롯을 누르면 popover 가 닫히고 누름은 슬롯으로 간다.
- 슬롯·레시피 책·연결한 바닐라 위젯을 누르거나 화면을 떠나면(하위 화면, 옵션, JEI) 문서 입력 칸의 포커스가 풀린다. 포커스를 지닌 연결 바닐라 칸이 있으면 그 칸이 다시 글 입력을 받는다.
- 키는 글을 치는 칸이 먼저 받는다. 문서의 `<textfield>`·`<textarea>`·`<number>` 나 연결한 바닐라 입력 칸(`vanilla="kind:edit"`)에 포커스가 있으면
  E, Q, 숫자키까지 모든 키가 레시피 책 단축키(T 등)와 컨테이너 키보다 먼저 그 칸으로 간다. 아니면 포커스된 문서 위젯(체크박스, 슬라이더, select)이 먼저 받고 쓰지 않은 키는 넘긴다.
  입력 칸에 포커스가 없으면 바닐라 컨테이너 키(E, Q, 1-9, F, 집기)는 바닐라가 받는다. 그 밖의 키는 포커스가 없어도 문서로 간다(`<shortcut>`, keydown, Tab).
  Esc 는 열린 팝오버·드롭다운부터 닫고, 그다음 Esc 가 화면을 닫는다.
- 모달 대화상자나 드롭다운이 열려 있으면 키는 문서가 먼저 받고 Esc 밖의 키는 막힌다. 컨테이너 키와 레시피 책 단축키는 아무 일도 하지 않고,
  키, 입력한 글자, IME 조합은 그 아래의 레시피 책이나 다른 모드 위젯에 가지 않는다. Esc 는 (드롭다운을 닫은 뒤) 그대로 화면을 닫는다.
- 드롭다운 목록, 툴팁, 토스트, popover, 모달 대화상자는 슬롯·아이템 위(커서에 든 아이템 아래)에 그려진다. 문서 어디에 있든 그렇다(`<for>`/`<if>` 안, 스크립트가 만든 것,
  다른 요소 안의 대화상자). 조상의 불투명도·변환·잘라내기는 그대로 받는다.
- 원래 화면은 대체 화면 뒤에서 두 로더 모두 계속 틱하고, 열리고 닫힌다. 그래서 신호기의 힘·확인 단추, 대장장이 작업대의 아이콘 순환, 게임 모드가 바뀔 때의 크리에이티브 인벤토리 전환, 모드 화면의 컨테이너 틱과 정리가 모두 돈다. `vanilla="..."` 로 연결한 요소는 그 상태를 따른다(신호기 값 칸에 아이템을 넣으면 확인 단추가 켜진다). 모드 화면이 `onClose` 를 재정의했으면 Esc 가 그것을 부른다. `screen.close()`·`game.resume()`·`inventory.close()` 는 대체되지 않은 그 화면에서처럼 늘 게임으로 돌아간다.

### 칸 번호

`slot` 과 `from` 은 그 화면 메뉴의 번호다. 그래서 같은 번호라도 인벤토리, 상자, 화로에서 다른 칸이다.
메뉴마다의 표는 [내장 태그 → 칸 번호](Built-in-Tags-ko#칸-번호)에 있다. 문서 하나를 여러 메뉴에 맞추는 도우미가 둘 있다.

- `numbering="inventory"` 는 어느 메뉴에서나 플레이어 자신의 인벤토리를 같은 번호로 센다(0-8 핫바, 9-35 주 인벤토리, 36-39 갑옷, 40 왼손).
  칸은 메뉴의 맞는 슬롯에 놓인다. 상자의 갑옷·왼손 칸에는 메뉴 슬롯이 없다. 그 칸은 플레이어의 아이템을 보이기만 하고 눌리지 않는다.
- 문서에 `{menu.size}`, `{menu.containerSlots}`(플레이어 인벤토리가 아닌 칸), `{menu.rows}`(상자 줄 수)가 들어온다.
- `{container.name}` 은 화면 제목이다: 이름표로 붙인 이름(이름을 "전리품"으로 바꾼 상자), 없으면 플레이어 언어의 기본 이름("상자").
  `{container.customName}` 은 이름표 이름일 때만 그 이름(아니면 빈 값)이고, `{menu.title}` 은 `{container.name}` 과 같다. 예: `<label text="{container.name}"/>`.

이 상자 문서는 1-6줄 상자에 모두 맞는다.

```xml
<screen use="none">
  <column class="panel" container-area="true" gap="4">
    <item-grid from="0" count="{menu.containerSlots}" columns="9" />
    <item-grid numbering="inventory" from="9" count="27" />
    <item-grid numbering="inventory" from="0" count="9" />
  </column>
</screen>
```

모드 컨테이너에는 메뉴 번호를 쓴다. 플레이어 칸이 플레이어 인벤토리를 바로 쓰지 않는 모드(예: NeoForge 아이템 핸들러)는 `numbering="inventory"` 로 맞출 수 없다.
경고가 하나 나고, 그 메뉴의 플레이어 칸은 놓이지 않는다.

### 바닐라와 똑같이(1대1): vanilla-slots

`<screen vanilla-slots="true">` 는 슬롯을 바닐라 자리에 그대로 두고, GUI 영역(`leftPos`/`topPos`/`imageWidth`/`imageHeight`)은 매 프레임 원래 화면을 따른다.
문서는 그림만 정한다.

여기서는 `<item-slot>`/`<item-grid>` 의 자리를 쓰지 않는다. 바닐라가 모든 슬롯을 제자리에 두므로 이 태그는 빈 틀만 그리고, 요소마다 문서 경고를 낸다.
(메뉴에 없는 `numbering="inventory"` 칸, 예를 들어 상자의 갑옷 칸은 여전히 플레이어의 아이템을 보인다.)
슬롯 모양은 `vanilla="screen"` 과 화면 자신의 배경으로 낸다.

내장 컨테이너 문서는 `use="none"` 을 쓴다. 컨테이너 화면은 바닐라처럼 문서를 그리기 전에 세계를 어둡게 하고, 바닐라 컨테이너 화면은 흐리게 하지 않는다.
기본값 `blur` 를 쓰면 세계가 흐려지기도 한다.

내장 화로 화면을 줄인 것이다.

```xml
<screen vanilla-slots="true" use="none">
  <stack class="gui" vanilla="screen">
    <image class="bg" vanilla-field="texture" />
    <stack class="burn-clip" vanilla-field="menu.getBurnProgress" vanilla-scale="width 24">
      <image class="burn-sprite" vanilla-field="burnProgressSprite" vanilla-sprite="" />
    </stack>
    <label vanilla-field="title" vanilla-left="titleLabelX" vanilla-top="titleLabelY" />
  </stack>
  <stack vanilla="type:ImageButton" vanilla-render="true" />
</screen>
```

- 여기서 `vanilla="screen"` 은 GUI 영역이다. 안의 `vanilla-field` 는 화면의 값(제목, `menu.isLit`, `containerRows`, 배경 `texture` ...)을 읽는다.
- `vanilla-scale="속성 배수 [더할 값]"` 은 숫자 값을 `ceil(값 × 배수) + 더할 값` px 로 바꿔 그 속성에 둔다(진행도 막대, 상자 줄 수만큼의 높이).
  `overflow: hidden` 상자 안에 스프라이트를 두면 일부만 보이게 그릴 수 있다(화로 불꽃, 화살표).
- `vanilla-left` / `vanilla-top` 은 숫자 필드(`titleLabelX` 등)를 자리로 쓴다.
- 원래 화면에 레시피 책이 있으면(인벤토리, 화로, 제작대) 그리기·입력·고스트 레시피·서버의 레시피 갱신을 원래 화면의 레시피 책이 처리하고,
  인벤토리의 상태 효과 목록도 원래 화면이 그린다(바닐라처럼 HUD 의 효과 아이콘은 숨는다). 내장 인벤토리·상자·화로 화면이 이 방식이다.
  레시피 책은 `vanilla-slots` 에서만 동작한다. 슬롯을 옮기는 문서에서 레시피 책 단추(`vanilla="type:ImageButton"`)에 이은 요소는 경고와 함께 숨겨진다.
- `<screen vanilla-slots="true" use="vanilla">` 는 `vanilla` 층 자리에 원래 화면의 배경 전체를 그린다: GUI 텍스처와 바닐라가 거기서만 그리는 것
  (양조기 거품·연료, 대장장이 작업대 미리보기, 지도 제작대 지도, 숫돌 오류 아이콘). 세계는 바닐라처럼 한 번 어두워진다.
  `vanilla-slots` 가 없으면 원래 화면이 배경을 제 자리에 그리므로 그 층을 건너뛰고 경고한다. 인벤토리에서 이렇게 그린 플레이어 모델은 마우스를 따르지 않는다.
- `vanilla="screen"` 요소의 `vanilla-paint="extractBackground" vanilla-paint-layer="below"` 도 원래 배경을 문서 아래에 그리지만 세계를 한 번 더 어둡게 한다. 보통은 `use="vanilla"` 가 낫다.

## 바닐라 GUI 스프라이트

`sprite:<id>` 는 게임 GUI 아틀라스의 스프라이트를 그 스프라이트의 늘이기 방식(nine-slice, tile)대로 그린다.

```xml
<screen>
  <stack class="mc-btn"><image src="sprite:minecraft:widget/button" /><label text="플레이" /></stack>
</screen>
```

CSS 에서도 쓸 수 있어서 상태마다 다른 스프라이트를 쓸 수 있다.

```css
.mc-btn > image { width: fill; height: fill; src: "sprite:minecraft:widget/button"; }
.mc-btn:hover > image { src: "sprite:minecraft:widget/button_highlighted"; }
```

스프라이트는 둥근 모서리와 색 필터 없이 상자 전체에 한 번에 그린다(`tint` 는 적용된다).

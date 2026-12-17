[English](Replacing-Vanilla-Screens) · **한국어**

# 바닐라 화면 대체

![내장 바닐라 팩으로 대체한 타이틀 화면](images/Replacing-Vanilla-Screens-title.png)

UI 팩으로 Minecraft 자체 화면(타이틀, 일시 정지, 옵션, 인벤토리 등)을 `.uiml` 화면으로 바꿀 수 있습니다.
다른 모드가 그 화면에 붙이는 버튼과 오버레이는 사라지지 않습니다. 원래 화면은 대체 화면 뒤에서 보이지 않는 채로 계속 동작합니다.

## 켜기

화면 대체는 **기본값이 꺼짐**입니다. 플레이어가 `config.toml`이나 게임 안 설정 화면의 화면 및 HUD 탭([설정](Configuration-ko))에서 직접 켜지 않으면 어떤 화면도 바뀌지 않습니다.

```toml
[screens]
enabled = true                    # turn screen replacement on (default false)
packs = "better_uiux:vanilla"     # comma-separated, earlier packs win; empty means better_uiux:vanilla
foreignWidgets = "overlay"        # where other mods' buttons go when the screen has no place for them: overlay | vanilla | hide
```

- `enabled`가 없는 예전 설정 파일은 `packs`에 값이 있으면 켜진 것으로 봅니다.
- `packs = "*"`는 불러온 팩을 모두 씁니다. 서버가 보낸 팩([서버 동기화](Server-Sync-ko))은 어떤 경우에도 화면을 대체하지 않습니다.
- 대체 화면은 바닐라 화면 위에 그려지므로 다른 모드가 붙인 일부 요소가 보이지 않을 수 있습니다. 설정 화면에도 이 경고가 나옵니다.
- 대체 화면의 스크립트는 **`[scripting] enabled`와 상관없이** 실행됩니다. 플레이어가 직접 고른 팩이기 때문입니다. 명령어 허용 목록(`[scripting] commands`)은 그대로 적용됩니다.
- 대체할 수 없을 때는 바닐라 화면을 그대로 씁니다.
  - 팩 화면을 불러오지 못했을 때(파일 없음, XML 오류) — 위치와 코드 조각을 담은 오류를 로그에 한 번 남기고, 오류 화면은 띄우지 않습니다([오류 화면](Error-Overlay-ko))
  - 화면에 `<script>`가 있는데 스크립트 런타임(script-graal)이 설치되지 않았을 때
  - `foreignWidgets`가 `vanilla`이고 다른 모드가 위젯을 붙였을 때(아래 참고)

### 슬라이드 메뉴 팩

`better_uiux:slide_menu`는 일시 정지 메뉴를 왼쪽에서 밀려 나왔다가 닫을 때 다시 밀려 들어가는 사이드 패널로 바꿉니다([UICSS 레퍼런스](UICSS-Reference-ko)의 "종료 애니메이션" 참고). 패널의 타일은 `vanilla-place="element"`로 바닐라 일시 정지 버튼과 연결됩니다.
왼쪽 레일에서 종료 버튼 바로 위의 버튼을 누르면 Better UI/UX 설정이 열립니다(`onClick="better_uiux:open_config"`).
`packs = "better_uiux:slide_menu"`로 켜세요(다른 화면도 계속 바꾸려면 `better_uiux:vanilla`보다 앞에 적으세요).

### 내장 바닐라 팩

모드에는 여러 화면을 다시 만든 `better_uiux:vanilla` 팩이 들어 있습니다. `packs`를 비워 두면 이 팩을 씁니다.

| 화면 | 화면 id | 파일 |
|---|---|---|
| 타이틀 | `minecraft:title` | `title.uiml` |
| 일시 정지 (게임 메뉴) | `minecraft:pause` | `pause.uiml` |
| 옵션 | `minecraft:options` | `options.uiml` |
| 옵션 목록: 비디오, 소리, 채팅, 마우스, 접근성, 글꼴, 조작, 키 설정 | `minecraft:video_settings`, `minecraft:sound_options`, `minecraft:chat_options`, `minecraft:mouse_settings`, `minecraft:accessibility`, `minecraft:font_options`, `minecraft:controls`, `minecraft:keybinds` | `option-list.uiml` (옵션 목록 전부를 파일 하나로) |
| 월드 선택 | `minecraft:select_world` | `select-world.uiml` |
| 멀티플레이 | `minecraft:multiplayer` | `multiplayer.uiml` |
| 플레이어 인벤토리 | `minecraft:inventory` | `inventory.uiml` |
| 상자, 통, 엔더 상자 등 (1–6줄) | `minecraft:container/generic_9x1` … `generic_9x6` | `chest.uiml` |
| 화로, 용광로, 훈연기 | `minecraft:container/furnace`, `blast_furnace`, `smoker` | `furnace.uiml` |
| 채팅 | `minecraft:chat` | `chat.uiml` |
| 발전 과제 | `minecraft:advancements` | `advancements.uiml` |

`[hud] ids = "better_uiux:vanilla/hud"`로 따로 켜는 HUD 예제 `hud.uiml`도 들어 있습니다([HUD](HUD-ko)).
공통 스타일은 `assets/css/vanilla.uicss`에 있고, `assets/js/vanilla-list.uijs`는 옵션 목록의 행을 만드는 범용 스크립트입니다.

이 화면들은 대부분 바닐라와 1:1입니다. 요소가 원래 화면의 위젯에 연결되어 있어서([바닐라 위젯에 연결하기](#바닐라-위젯에-바인딩하기) 참고) 팩은 모양만 정합니다. 그래서 시작점으로 쓰기 좋습니다.

1. 모드 jar나 [소스 트리](https://github.com/MaGyul/Better-UI-UX/tree/main/backend-mc26/src/main/resources/uiux/vanilla)에서 `uiux/vanilla/` 폴더를
   `<game folder>/uiuxpacks/myvanilla/`로 복사하세요.
2. 바꾸고 싶지 않은 화면은 파일과 `manifest.json`의 `replaces` 항목에서 지우세요.
3. 팩 목록에 내 팩을 먼저, 내장 팩을 뒤에 적어서 지운 화면은 내장 버전을 계속 쓰게 하세요.
   `packs = "packs:myvanilla, better_uiux:vanilla"`

폴더 팩은 핫 리로드되므로 화면을 열어 둔 채 복사본을 고칠 수 있습니다([UI 팩](UI-Packs-ko#편집과-핫-리로드) 참고). 컨테이너 화면(인벤토리, 상자, 화로 등)도 마찬가지입니다. 열린 컨테이너는 닫히지 않고, 새 파일에 오류가 있으면 고칠 때까지 이전 화면이 유지됩니다.

## manifest.json에서 화면 선택하기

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

- 키는 화면 id, 값은 팩 안의 `.uiml` 경로입니다(`.uiml`은 생략 가능). 여러 id가 같은 파일을 가리켜도 됩니다.
- `foreignWidgets`는 설정값보다 우선합니다. 모르는 값은 경고를 남기고 무시합니다.
- `[screens] packs`에 적힌 팩의 `replaces`만 적용되며, 같은 화면 id를 여러 팩이 대체하면 먼저 적힌 팩이 이깁니다.

### 화면 ID

| id | 화면 |
|---|---|
| `minecraft:title` | 타이틀 |
| `minecraft:pause` | 일시 정지 (게임 메뉴) |
| `minecraft:options` | 옵션 |
| `minecraft:select_world` | 월드 선택 |
| `minecraft:multiplayer` | 멀티플레이어 |
| `minecraft:realms` | 리얼름 |
| `minecraft:language` | 언어 |
| `minecraft:accessibility` | 접근성 |
| `minecraft:credits` | 제작진 및 저작자 표시 |
| `minecraft:advancements` | 발전 과제 |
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
| `minecraft:inventory` | 플레이어 인벤토리 (서바이벌) |
| `<namespace>:container/<menu>` | 메뉴 종류별 컨테이너 화면: `minecraft:container/generic_9x3`(상자), `minecraft:container/furnace`, `mymod:container/backpack` 같은 모드 메뉴 |
| `class:net.minecraft.client.gui.screens.inventory.HorseInventoryScreen` | 말 인벤토리(말, 당나귀, 라마 등). 이 메뉴에는 메뉴 종류가 없어서 `class:` id를 씁니다 |
| `class:net.minecraft.client.gui.screens.inventory.NautilusInventoryScreen` | 앵무조개 인벤토리(같은 이유) |
| `class:<class name>` | 그 밖의 모든 화면, 다른 모드의 화면 포함 |

- id는 `<namespace>:<path>`(네임스페이스는 `a-z 0-9 _ . -`로 최대 32자, 경로는 `a-z 0-9 _ . / -`로 최대 96자) 또는 `class:<class name>`입니다.
  `replaces`의 그 밖의 키는 경고를 남기고 무시합니다.
- id는 **정확히 그 클래스**에만 맞습니다. 바닐라 화면을 상속한 모드 화면은 바닐라 id를 갖지 않으므로 기본적으로 그대로 둡니다.
  그것도 바꾸려면 `class:com.example.FancyTitleScreen`처럼 이름을 적으세요.
- 컨테이너도 같습니다. 모드 컨테이너 화면은 `AbstractContainerScreen`이나 `AbstractRecipeBookScreen`을 직접 상속할 때만 메뉴 id를 갖습니다.
- 크리에이티브 인벤토리는 `class:` id로도 절대 대체되지 않습니다(클라이언트 전용 메뉴에서 동작하기 때문입니다). 크리에이티브 모드에서는 `minecraft:inventory`도 쓰이지 않고, E를 누르면 바닐라 크리에이티브 인벤토리가 열립니다.
- 입력이나 슬롯을 스스로 처리하는 컨테이너 화면은 문서가 **장식 모드**가 아니면 바닐라로 둡니다. 마법 부여대, 석재 절단기, 베틀, 주민 거래, 제작기, 모루, 그리고 대부분의 모드 기계 화면이 여기에 해당합니다. `/uiux screens`에는 "kept (screen has own input: …)"로 나옵니다.
  장식 모드(`<screen vanilla-slots="true" vanilla-input="true">`)에서는 이런 화면도 대체합니다. 원래 화면이 입력을 그대로 처리하면서 슬롯, 글자, 버튼, 툴팁, 들고 있는 아이템을 그리고,
  문서는 배경과 장식을 그립니다(마법 부여 목록 같은 원래 화면의 배경을 남기려면 `use="vanilla"`를 더하세요). 문서 자신의 상호작용 요소 클릭과 텍스트 입력칸 타이핑은 여전히 문서가 받습니다.
  `vanilla-slots` 없이 `vanilla-input`만 쓰면 경고를 남기고 바닐라 화면을 유지합니다. 상자, 셜커 상자, 호퍼, 발사기, 제작대, 화로, 양조기, 지도 제작대, 숫돌, 신호기, 대장장이 작업대, 말 인벤토리, 플레이어 인벤토리는 대체할 수 있습니다.
- 독서대처럼 슬롯이 없는 메뉴 화면은 대체하지 않습니다(`minecraft:container/lectern`은 아무것에도 맞지 않습니다).
- `/uiux screens`는 현재 화면의 id와 클래스, 대체 여부와 무엇으로 대체했는지, 그 위의 외부 위젯, 마지막으로 열린 화면의 결과를 출력합니다.
  모드 화면의 id를 알아내는 가장 빠른 방법입니다.

## 다른 모드에서 추가하는 버튼

화면을 대체할 때 원래 화면은 보이지 않게 만들어지고 평소처럼 `init`이 실행됩니다(*그림자 화면*). 다른 모드의 init 훅도 모두 실행되므로, 그 모드들이 붙인 위젯을 모을 수 있습니다. 이것이 **외부 위젯**입니다. 다음 중 하나에 해당하면 외부 위젯으로 봅니다.

1. 로더의 가장 이른 post-init 훅(Fabric `AFTER_INIT`의 초기 단계, NeoForge `Init.Post`의 HIGHEST) 시점에는 아직 없었다
2. 클래스가 Minecraft 패키지 밖에 있다(mixin으로 붙인 모드 위젯)
3. 알려진 화면에서, 번역 키가 그 화면의 바닐라 키가 아닌 일반 `Button`이다

외부 위젯은 문서의 `<mod-widgets>` 요소가 있는 자리에 놓입니다([속성](Built-in-Tags-ko#대체-화면과-컨테이너-화면)).

```xml
<screen>
  <column gap="4">
    <label text="My title screen" />
    <mod-widgets direction="column" gap="4" fill="true" exclude="modmenu" />
  </column>
</screen>
```

- 위젯은 원래 모양을 유지하고, 마우스 입력은 원래 위젯으로 갑니다.
- 어떤 요소가 이미 `vanilla="..."`로 연결한 외부 위젯(예: Mod Menu 버튼에 연결한 타일)은 `<mod-widgets>`에서 빠지므로 클릭은 그 요소가 받습니다.
- `<mod-widgets>`가 없으면 `foreignWidgets` 정책에 따릅니다.
  - `overlay`(기본값): 원래 화면이 준 자리에 그리고, 거기서 입력을 받습니다
  - `vanilla`: 외부 위젯이 하나라도 있으면 화면을 대체하지 않고 바닐라 화면을 엽니다
  - `hide`: 그리지 않습니다(경고를 남깁니다)
- 다른 모드가 원래 화면 위에 그리는 것(Fabric `ScreenEvents.afterExtract`, NeoForge `ScreenEvent.Render.Post`), 틱, 닫기 이벤트는 여전히 원래 화면에서 일어납니다.
- 대체한 컨테이너 화면에서는, 모든 컨테이너 화면을 꾸미는 모드(예: 정렬 버튼)가 원래 화면과 대체 화면 양쪽에 위젯을 붙입니다.
  Better UI/UX는 이런 위젯을 대체 화면 쪽 복사본과 하나씩 짝짓고(같은 클래스, 같은 글자, 가장 가까운 위치와 크기), 대체 화면 쪽 복사본을 남깁니다.
  그 복사본은 같은 id로 외부 위젯 목록에 남으므로 `<mod-widgets>`로 배치할 수 있고, `foreignWidgets()`에도 나오며, `press(id)`로 누를 수 있습니다. 원래 화면 쪽 중복본만 그리지 않습니다.
  `<mod-widgets>`가 그 복사본을 배치하면 다른 외부 위젯처럼 문서가 그 자리에 그리고 클릭을 넘겨줍니다. 조상의 잘라 내기(`overflow: hidden`, `<scroll>`), 변환, 불투명도가 적용되고, 모달 `<dialog>`나 열린 `<popover>` 안에서는 덮개 위에 그려져 클릭할 수 있습니다. 이렇게 배치한 텍스트 상자는 원래 자리에서처럼 클릭하면 포커스를 받습니다.
  모드가 원래 화면에만 붙인 위젯은 일반 외부 위젯으로 남습니다. `<mod-widgets>`가 그런 버튼을 더 이상 배치하지 않으면(숨김이나 삭제) 버튼은 모드가 준 자리로 돌아갑니다.
  원래 화면의 틱, 그리기, 닫기 이벤트는 그대로 일어나므로 이런 모드의 훅은 두 화면 모두에서 실행됩니다.
- 스크립트에서 `require('uiux:screen').foreignWidgets()`로 목록을 얻고 `press(id)`로 누를 수 있으므로(로컬 팩만), 모드 버튼을 내 스타일로 다시 그릴 수 있습니다([uiux:screen](Script-Modules-ko#uiuxscreen)).

제한 사항:

- 외부 위젯은 마우스 입력만 받으며, 포커스된 텍스트 필드의 키보드 입력은 아직 전달되지 않습니다.
- 그리기 전용 요소(`addRenderableOnly`)는 수집되지 않습니다.
- mixin으로 바닐라 `Button`을 붙이면서 바닐라 번역 키를 쓰는 모드의 버튼은 바닐라 위젯으로 오인됩니다.
- NeoForge에는 화면별 틱 이벤트가 없어서, 다른 모드가 대체된 화면에 건 틱 훅은 거기서 실행되지 않습니다. 원래 화면 자체의 틱은 두 로더 모두에서 계속 돕니다. 위젯이 어느 모드 것인지는 Fabric에서만 알 수 있습니다.

## 바닐라 위젯에 바인딩하기

화면을 1:1로 다시 만들려면 `vanilla="..."`로 요소를 원래 화면의 위젯에 연결하세요. 연결된 요소는 위젯의 위치와 크기(`position: fixed`처럼), 보이기 여부, 사용 가능 상태(`:disabled`), 툴팁을 따르고, 클릭·드래그·스크롤·타이핑은 **바닐라 위젯이 직접 처리합니다**.
그래서 창 크기, GUI 배율, 데모 모드, 싱글플레이/멀티플레이 버튼, 다른 모드가 옮긴 버튼까지 모두 바닐라대로 동작하고, 팩은 모양만 정합니다.
내장 타이틀 화면과 일시 정지 화면이 이렇게 만들어져 있습니다.

```xml
<screen use="panorama">
  <stack class="mc-btn" vanilla="menu.singleplayer|menu.playdemo"><image /><label vanilla-message="" /></stack>
  <stack class="mc-btn" vanilla="options.language"><image /><image vanilla-icon="" /></stack>
  <stack class="mc-btn" vanilla="menu.quit"><image /><label vanilla-message="" /></stack>
  <stack vanilla="type:EditBox" vanilla-render="true" />
</screen>
```

| 선택자 | 고르는 대상 |
|---|---|
| `menu.options`, `key:menu.options` | 글자가 이 번역 키인 위젯. 여러 개면 `key:menu.options#2` |
| `text:...` | 정확히 이 글자를 표시하는 위젯 |
| `index:3` | 화면의 위젯 순서에서 이 위치의 위젯(목록 안 포함, 0부터) |
| `type:EditBox` | 위젯 클래스의 단순 이름(`#n` 가능) |
| `kind:list` | 위젯 종류: `list`, `slider`, `edit`, `checkbox`, `cycle`, `icon`, `button`, `text`, `other`(`#n` 가능) |
| `entry:4` | 목록의 행(모든 목록의 행을 화면 순서대로). 행 안쪽 사각형을 따릅니다. `vanilla-message`는 행의 이름입니다(예: 키 설정의 동작 이름) |
| `a\|b` | 먼저 찾은 쪽 |

위젯을 찾지 못하면 요소를 숨깁니다. 연결된 위젯은 외부 위젯 목록과 오버레이에서 빠집니다.
1:1 화면에는 보통 `<mod-widgets>`가 없으므로, 다른 모드의 버튼은 `overlay` 정책에 따라 원래 자리에 나타납니다.

### 연결된 요소 안에서

| 속성 | 효과 |
|---|---|
| `vanilla-message` | 요소가 위젯의 글자를 표시합니다. `<rich-text>`에서는 서식(색, 굵게, 밑줄 등)까지 표시합니다. 예: 키 설정의 "> key <", 옵션 목록 머리글 |
| `vanilla-icon` | `<image>`에서: 아이콘 버튼의 스프라이트(사용 가능, 사용 불가, 호버)와 크기를 표시합니다 |
| `vanilla-handle` | 슬라이더에 연결된 요소 안에서: 이 요소의 `left`가 값에 따라 움직입니다(핸들 너비 8). 슬라이더 요소에는 `vanilla-value`가 붙습니다 |
| `vanilla-list-background`, `vanilla-separator="top\|bottom"`, `vanilla-scroll-track`, `vanilla-scroller` | 목록에 연결된 요소 안에서: 바닐라 목록의 배경 타일(목록과 함께 스크롤), 구분선, 스크롤바와 똑같은 자리에 놓입니다. 목록 요소에는 `vanilla-in-world`, `vanilla-scroll`, `vanilla-scroll-max`가 붙습니다 |
| `vanilla-place="element"` | 방향이 반대입니다. 문서가 요소를 놓은 자리로 바닐라 위젯이 옮겨 갑니다. 클릭, 툴팁, 사용 가능 상태는 여전히 바닐라 것이라, 자유로운 레이아웃(사이드 메뉴의 타일 그리드 등)을 쓰면서도 원래 화면의 동작을 유지합니다. `translate`로 옮긴 것은 따라가지 않습니다(배치된 자리를 씁니다) |
| `vanilla-render="true"` | 요소는 아무것도 그리지 않고, 그 자리에 바닐라 위젯(또는 목록 행)이 직접 그려집니다. 텍스트 입력칸, 체크박스, 다른 모드가 붙인 행 등에 씁니다 |
| `vanilla-field="serverData.motd"` | 연결된 행이나 위젯의 값을 점으로 이은 필드 경로나 인수 없는 메서드로 읽어 표시합니다(아래 참고) |
| `vanilla-same="selectedTab"` | `vanilla-field`와 함께: 값이 이 경로의 값과 같은 객체이면 `vanilla-selected="true"`를 붙입니다 |

`vanilla-field`는 값을 알맞은 곳에 넣습니다. 텍스트는 `text`로(`<rich-text>`에서는 서식 포함), Identifier는 `src`로(`vanilla-sprite`가 있으면 GUI 스프라이트), 월드·서버 아이콘은 그 텍스처로, 행이 그리는 텍스트 위젯(StringWidget)은 위치와 글자로, 그 밖의 것(불리언, 상태 등)은 `vanilla-value`로 들어갑니다. 텍스트, 숫자, 불리언, id, 아이템 스택이 아닌 값은 `object`로 표시됩니다. 경로는 아래의 [읽을 수 있는 멤버](#읽기-가능한-멤버)만 따라갑니다.
내장 월드 행과 서버 행이 이렇게 만들어져 있습니다.

행과 그 안의 위젯에는 행의 불리언 필드가 `data-<name>` 속성으로도 붙습니다(키 설정의 `data-has-collision`). 행 요소에는 `vanilla-selected`(선택된 행)와 `vanilla-focused`(목록에 포커스가 있을 때)가 붙으므로 CSS 속성 선택자로 꾸밀 수 있습니다.

#### 읽기 가능한 멤버

`vanilla-field`, `vanilla-left`, `vanilla-top`, `vanilla-same`, `uiux:screen.vanillaValue`는 아래 멤버만 따라갑니다. 다른 경로는 아무 값도 주지 않습니다.

| 객체 | 멤버 |
|---|---|
| 발전 과제 화면 | `leftPos` `topPos` `tabs` `selectedTab` `tabPage` |
| 발전 과제 탭 | `type` `index` `icon` `title` `getPage` |
| 월드 목록 행 | `icon` `worldNameText` `idAndLastPlayedText` `infoText` `summary` |
| 월드 요약 (`summary`) | `isLocked` `isCompatible` `requiresManualConversion` `shouldBackup` `isDowngrade` |
| 서버 목록 행 | `icon` `serverData` `statusIcon` |
| 서버 데이터 (`serverData`) | `name` `motd` `status` |
| 컨테이너 화면 | `title` `playerInventoryTitle` `titleLabelX` `titleLabelY` `inventoryLabelX` `inventoryLabelY`, 그리고 `menu`(그 멤버로 더 들어갈 때만) |
| 상자 화면 | `containerRows` |
| 화로 화면 | `texture` `litProgressSprite` `burnProgressSprite` |
| 화로 메뉴 (`menu`) | `isLit` `getLitProgress` `getBurnProgress` |
| 리스트와 맵 | 숫자 인덱스(`tabs.0`)와 `size` |

모드는 `UiApi.allowVanillaPath(Class, member)`로 자기 화면의 멤버를 열어 줄 수 있습니다([Java API](Java-API-ko#대체-화면)).

### 목록과 스크립트

- 목록 행은 화면과 모드마다 달라서 스크립트로 만듭니다. `require('uiux:screen').vanilla()`가 화면의 위젯과 행을 돌려주므로, 그걸로 `vanilla="entry:n"` / `vanilla="index:n"` 요소를 만들면 됩니다. 내장 `assets/js/vanilla-list.uijs`가 옵션 목록, 조작, 키 설정에서 이렇게 합니다.
- 원래 화면의 위젯이나 행이 바뀌면(월드 목록 로딩 완료, 서버 추가·삭제 등) `uiux:screen`이 `vanilla` 이벤트를 보냅니다. 그때 행을 다시 만드세요.
- `uiux:screen.vanillaValue('tabs.0.type')`은 [읽을 수 있는 멤버](#읽기-가능한-멤버)를 따라 원래 화면의 값(텍스트, 숫자, enum 이름, 아이템 id, 리스트)을 읽습니다. 내장 발전 과제 탭이 이걸 씁니다.
- 행 요소는 `overflow: hidden`을 준 연결된 요소 안에 넣어 목록 사각형 밖을 잘라 내세요. 목록 안 위젯의 입력은 바닐라처럼 목록을 거칩니다. 화면 밖으로 스크롤된 행의 위젯은 화면 밖으로 옮겨집니다.
- 원래 화면이 포커스를 준 텍스트 입력칸(월드 검색)은 대체 화면에서도 포커스를 유지합니다. 키 설정이 키 입력을 기다리는 동안에는 원래 화면이 키와 마우스를 받습니다.
- 포커스를 가진 UIML 입력칸(`<textfield>`, `<textarea>`, `<number>`)은 연결된 바닐라 입력칸(`vanilla="kind:edit"`)보다 먼저 키와 입력 글자를 받습니다. 그 입력칸을 클릭하면, 바닐라에서 다른 위젯을 누를 때처럼 연결된 바닐라 입력칸의 포커스가 풀립니다. 단, 채팅 입력줄이나 화로식 이름 입력칸처럼 바닐라에서 포커스를 절대 잃지 않는 입력칸은 예외입니다. UIML 입력칸이 포커스를 놓으면(Esc, 다른 곳 클릭, 슬롯이나 바닐라 컨트롤 클릭) 타이핑은 다시 그 입력칸으로 갑니다.

### 배경

`<screen use="...">`로 바닐라 배경을 재현할 수 있습니다. `vanilla`는 원래 화면이 그리던 배경을 그 순서의 자리에서 그리고, `panorama`는 타이틀 파노라마만 그립니다(월드 밖, 블러 없음). 원래 화면이 "맨 위 화면일 때"만 거는 블러(일시 정지)는 사라지므로, 블러를 먼저 적으세요: `use="blur, vanilla"`. 블러는 한 프레임에 한 번만 걸 수 있어서, 스스로 블러를 거는 화면(옵션 등)에서는 `blur, vanilla`가 원래 배경을 건너뛰고 경고를 남깁니다.

### 일부를 원래 화면에 맡기기: vanilla-input, vanilla-paint

바닐라 위젯으로 이루어지지 않은 화면(채팅, 발전 과제)은 바닐라가 직접 그리고 처리하는 부분을 원래 화면에 맡깁니다. 그래서 그 부분은 게임 버전이 바뀌어도 계속 바닐라대로 동작합니다. 내장 채팅 화면이 그 예입니다.

```xml
<screen use="none" vanilla-input="true">
  <stack vanilla="screen" vanilla-paint="chat" />
  <stack vanilla="kind:edit" vanilla-render="true" />
  <stack vanilla="screen" vanilla-paint="commandSuggestions.extractRenderState" />
</screen>
```

- `<screen vanilla-input="true">`: 키, 입력 글자, 마우스(누름, 뗌, 드래그, 스크롤)가 먼저 원래 화면으로 가고, 원래 화면이 쓰지 않은 것만 문서에 옵니다. 예외는 포커스를 가진 문서 입력칸(`<textfield>`, `<number>`, `<textarea>`)입니다. 이 입력칸은 포커스가 있는 동안 바닐라 입력 상자처럼 키와 입력 글자를 먼저 받으므로, 포커스를 절대 잃지 않는 채팅 입력줄이 입력을 가로채지 못합니다. 원래 화면에서 무언가를 누르면(채팅 입력줄, 채팅 링크) 문서 입력칸의 포커스가 풀리고, 그다음 키(Enter, 기록을 부르는 Up)는 다시 원래 화면으로 갑니다.
  컨테이너 화면(인벤토리, 상자 등)에서는 `vanilla-input`이 `vanilla-slots="true"`와 함께여야 동작합니다(장식 모드, [화면 id](#화면-id) 참고). 그렇지 않으면 [컨테이너 화면](#컨테이너-화면)의 입력 순서를 따릅니다.
- `vanilla-input`이 없어도, 문서가 쓰지 않은 Tab, 화살표 키, Enter, Space는 바닐라처럼 원래 화면으로 갑니다. Tab은 원래 화면의 위젯 사이로 포커스를 옮기고(목록은 포커스된 행으로 스크롤), Enter/Space는 포커스된 위젯을 누릅니다. 연결된 요소에는 포커스가 있을 때 `vanilla-focused="true"`가 붙고(Enter로 값을 바꾸는 중인 슬라이더에는 `vanilla-editing="true"`도), 팩은 이걸로 포커스 모양을 그릴 수 있습니다. `better_uiux:vanilla`는 바닐라와 똑같이 그립니다. Esc는 여전히 대체 화면을 닫습니다.
- `vanilla="screen"`은 원래 화면 자체에 연결합니다. 여기에 `vanilla-paint="method"`를 주면 그 부분만 원래 화면의 메서드(첫 인수는 그리기 컨텍스트, 그다음 마우스 x, y와 프레임 시간)로 그립니다. `path.method`도 됩니다. `vanilla-paint-layer="below"`면 문서 아래에, 아니면 문서 순서대로 그립니다.
- `vanilla-paint="chat"`은 채팅 화면의 입력줄 배경과 채팅 기록을 그립니다. 채팅을 대체해도 기록은 "채팅을 연 상태" 그대로 보입니다(모든 줄, 스크롤 포함).
- 바닐라 컨테이너 화면에서 `vanilla-paint`가 부르는 것은 `extractInside`와 `extractTooltips`(발전 과제), `commandSuggestions.extractRenderState`, `chat`, `extractBackground`뿐입니다([바닐라와 1:1](#바닐라와-11-vanilla-slots) 참고). 다른 이름은 경고를 남기고 무시합니다.

## 화면 동작 방식

- 닫기(Esc, `uiux:screen.back()`)는 원래 화면의 닫기 동작을 따릅니다. 옵션은 부모 화면으로, 일시 정지는 게임으로 돌아갑니다.
- `<screen pause="true|false">`는 싱글플레이에서 게임을 멈출지 정합니다. 없으면 원래 화면이 정합니다.
- 하위 화면(옵션, 팩 화면 등)을 열었다 돌아오면 같은 대체 화면이 다시 열립니다. 인벤토리나 상자 같은 컨테이너 화면도 같은 레시피 책과 슬롯을 그대로 씁니다. 스크립트가 있는 문서는 파일에서 다시 읽고 스크립트를 처음부터 다시 실행하므로, 스크립트가 만든 내용이 두 번 생기지 않습니다. 스크립트가 없는 문서는 이전 상태(입력한 글자, 스크롤 위치)를 그대로 유지합니다.
- `uiux:screen.openVanilla(id)`는 바닐라 화면을 대체하지 않고 엽니다([uiux:screen](Script-Modules-ko#uiuxscreen)). 그 화면의 하위 화면에서 돌아올 때도 바닐라로 남습니다(예: 옵션 → 비디오 설정 → 완료).

## 컨테이너 화면

<img src="images/Replacing-Vanilla-Screens-inventory.png" alt="바닐라 팩으로 대체한 인벤토리" width="49%"> <img src="images/Replacing-Vanilla-Screens-chest.png" alt="바닐라 팩으로 대체한 상자" width="49%">

인벤토리, 상자, 화로, 모드 컨테이너처럼 메뉴가 있는 화면은 같은 메뉴를 쓰는 컨테이너 화면으로 대체됩니다. 슬롯 클릭, 드래그로 나누기, 더블클릭으로 모으기, 숫자 키, 버리기, 툴팁, 들고 있는 아이템 그리기 등은 모두 **바닐라 그대로** 처리됩니다. 문서는 `<item-slot>`, `<item-grid>`, `<player-model>`로 슬롯의 위치만 정합니다([내장 태그 → 인벤토리 슬롯](Built-in-Tags-ko#인벤토리-슬롯)).

```xml
<screen>
  <column class="panel" container-area="true">
    <item-slot slot="0" />
    <item-grid from="9" count="27" columns="9" />
    <player-model scale="30" />
  </column>
</screen>
```

- `<item-slot>`과 `<item-grid>`는 바닐라식 슬롯 틀을 그립니다(틀을 없애려면 `frame="false"`). 문서 안에 자리가 없는 슬롯은 화면 밖으로 옮겨집니다.
- 메뉴 슬롯 하나는 칸 하나에만 들어갑니다. 보이는 칸 두 개가 같은 슬롯을 가리키면 먼저 찾은 칸(`<item-slot>`이 `<item-grid>`보다 먼저, 그다음은 문서 순서)이 슬롯을 갖고 나머지 칸은 비워 둡니다.
  메뉴에 없는 번호의 칸(예: 상자에서 `slot="500"`)도 비워 둡니다. 두 경우 모두 요소마다 문서 경고가 하나 납니다.
- 보이는 칸이 없는 슬롯은 화면 밖으로 옮겨질 뿐 여전히 메뉴에 속합니다. Shift+클릭 빠른 이동(바닐라 `quickMoveStack`)은 이런 슬롯에도 아이템을 옮기므로, 메뉴가 빠른 이동으로 보낼 수 있는 슬롯은 모두 배치하거나, 문서에 보이지 않는 슬롯에 아이템이 들어갈 수 있다는 점을 감수하세요.
- 슬롯은 매 프레임 자기 요소를 따라갑니다. 그래서 `<scroll>` 안의 그리드는 스크롤과 함께 움직이고, `{binding}` 텍스트, 언어 변경, 늦게 정해지는 이미지 크기, 팝오버가 레이아웃을 밀어도 슬롯이 제자리를 지킵니다. 조상을 이동(translate)하면 트랜지션이나 `animate()` 중에도 슬롯이 따라갑니다. 크기를 바꾸거나 회전하면 슬롯은 변환된 칸의 가운데에 놓이고 경고가 하나 납니다. 뷰포트 밖으로 스크롤된 행(일부만 벗어나도), 숨긴 칸, 다른 요소에 가려진 칸의 슬롯은 화면 밖으로 옮겨지므로 다른 UI 위로 비쳐 보이거나 클릭되지 않습니다. 슬롯 위에 그리는 요소에는 `pointer-events: none`을 주세요. 그렇지 않으면 그 슬롯을 쓸 수 없게 됩니다(요소마다 경고 하나)([자세히](Built-in-Tags-ko#대체한-컨테이너-화면에서)).
- `container-area`가 켜진 보이는 요소들(`container-area`, `=""`, `="true"`는 켜짐으로 읽고, HTML처럼 `"false"`만 꺼짐)이 GUI 영역을 이룹니다. 숨긴 요소(숨긴 조상, 비활성 탭, 닫힌 대화 상자, `visibility: hidden`, `opacity: 0`)는 무시합니다.
  하나도 없으면 모든 슬롯을 감싸는 가장 가까운 요소(보통 패널)나 슬롯을 둘러싼 사각형이 GUI 영역이 됩니다. 슬롯은 항상 안쪽으로 봅니다. 이 영역 밖을 클릭하면 바닐라처럼 들고 있는 아이템을 떨어뜨립니다.
  이 영역은 화면의 `leftPos`/`topPos`/`imageWidth`/`imageHeight`가 되기도 하며, 레시피 뷰어(JEI, REI, EMI)는 이 값을 기준으로 GUI 옆에 패널을 놓습니다.
  뷰어가 원래 화면 클래스에 등록한 핸들러(제외 영역, 화로 화살표 같은 클릭 영역, 레시피 책 핸들러)는 대체 화면에 붙지 않습니다. 모드는 `UiContainerScreen.extraAreas()`(열린 레시피 책, 효과 열, GUI 영역 밖의 문서 요소)를 제외 영역으로 뷰어에 넘길 수 있습니다.
  뷰어가 특정 바닐라 화면 클래스에 등록한 것(화로 화살표 같은 클릭 영역, 피해야 할 추가 영역)은 대체 화면에 적용되지 않을 수 있습니다.
  `vanilla-slots`를 쓰면 무엇이 바깥인지는 원래 화면이 정하고, `container-area` 요소가 거기에 더해집니다.
  `container-area`가 하나도 없는 문서는 이 대체 동작에 대한 안내를 로그와 개발용 오류 배지에서만 받습니다.
- 슬롯 위의 마우스 클릭은 바닐라로 갑니다. 슬롯 위의 `pointerdown`, `pointerup`, `click`은 문서에 오지 않으므로 스크립트로 그 클릭을 취소할 수 없습니다. 호버(`:hover`), `pointermove`, `pointerenter`, `pointerleave`는 그대로 동작합니다. 그 밖의 곳에서는 누름을 받는 요소 위에서만 문서가 먼저 받습니다. 버튼이나 `onClick`이 있는 요소, 입력 위젯(`<scroll>`은 스크롤바만, `<tabs>`는 탭 머리만), 자체 포인터·클릭 리스너가 있는 요소, `context-menu`(오른쪽 버튼, 루트에서도)가 여기에 해당합니다.
  빈 곳, 화면을 채우는 `<scroll>` 본문, 표시 전용 위젯에서는 바닐라가 먼저 받고(GUI 영역 밖이면 들고 있는 아이템을 떨어뜨림), 문서에도 `pointerdown`이 갑니다.
  document나 window 수준의 리스너만으로는 바닐라에게서 클릭을 가져오지 못합니다([스크립트](Scripting-ko#이벤트)).
- 슬롯 위의 마우스 휠은 바닐라가 먼저 받고(꾸러미에서 아이템 꺼내기), 나머지는 문서로 갑니다. 그래서 슬롯이 가득한 스크롤 영역도 슬롯과 함께 스크롤됩니다.
- 드롭다운(`<select>`, 색 선택기 등)이나 모달 `<dialog>`가 열려 있는 동안에는 모든 마우스 입력이 먼저 문서로 가고, 열린 `<popover>` 안의 입력도 마찬가지입니다. 그 아래의 슬롯은 호버, 클릭, 툴팁이 모두 막힙니다. 열린 팝오버 바깥의 슬롯을 누르면 팝오버가 닫히고 그 클릭은 슬롯에도 갑니다.
- 슬롯, 레시피 책, 연결된 바닐라 위젯을 클릭하거나 화면을 벗어나면(하위 화면, 옵션, JEI) 문서 입력칸의 포커스가 풀립니다.
  포커스를 유지하는 연결된 바닐라 입력칸이 다시 타이핑을 받습니다.
- 키는 먼저 입력 중인 칸으로 갑니다. 문서의 `<textfield>`, `<textarea>`, `<number>`, 또는 연결된 바닐라 입력칸(`vanilla="kind:edit"`)입니다.
  입력 중인 칸은 레시피 책 단축키(T 등)나 컨테이너 키보다 먼저 E, Q, 숫자 키까지 모든 키를 받습니다. 그렇지 않으면 포커스된 문서 위젯(체크박스, 슬라이더, 선택 목록)이 먼저 받고, 쓰지 않은 키는 다음으로 넘어갑니다. 입력칸에 포커스가 없으면 바닐라 컨테이너 키(E, Q, 1-9, F, 블록 고르기)는 바닐라로 갑니다. 다른 키는 아무것도 포커스가 없어도 문서로 가므로 `<shortcut>`, `keydown` 리스너, Tab이 동작합니다. Esc는 먼저 열린 팝오버나 드롭다운을 닫고, 한 번 더 누르면 화면을 닫습니다.
- 모달 대화 상자나 드롭다운이 열려 있으면 키가 먼저 문서로 가고, Esc 말고는 모두 막힙니다. 컨테이너 키와 레시피 책 단축키는 아무 일도 하지 않고, 키·입력 글자·IME 조합은 그 아래의 레시피 책이나 다른 모드의 위젯에 닿지 않습니다. Esc는 (드롭다운을 닫은 뒤) 여전히 화면을 닫습니다.
- 드롭다운 목록, 툴팁, 토스트, 팝오버, 모달 대화 상자는 슬롯과 아이템보다 위에, 커서에 든 아이템보다는 아래에 그려집니다. 문서 어디에 있든, `<for>`/`<if>` 본문 안이든, 스크립트가 만든 것이든, 다른 요소 안에 중첩된 대화 상자든 마찬가지입니다. 조상의 불투명도, 변환, 잘라 내기는 그대로 적용됩니다.
- 원래 화면은 두 로더 모두에서 대체 화면 뒤에서 계속 틱을 돌고 열리고 닫힙니다. 신호기 효과와 확인 버튼, 대장장이 작업대의 바뀌는 아이콘, 게임 모드가 바뀔 때 크리에이티브 인벤토리로 전환, 모드 화면 자체의 컨테이너 틱과 정리 작업이 모두 동작합니다. `vanilla="..."`로 연결한 요소는 그 상태를 따릅니다(신호기의 확인 버튼은 슬롯에 대가 아이템을 넣으면 활성화됩니다). 모드 화면이 `onClose`를 재정의했다면 Esc가 그것을 실행합니다. `screen.close()`, `game.resume()`, `inventory.close()`는 화면을 대체하지 않았을 때처럼 항상 게임으로 돌아갑니다.

### 슬롯 번호

`slot`과 `from`은 그 화면 메뉴의 번호라서, 같은 번호라도 인벤토리, 상자, 화로에서 서로 다른 슬롯을 뜻합니다.
메뉴별 표는 [내장 태그 → 슬롯 번호](Built-in-Tags-ko#슬롯-번호)에 있습니다. 여러 메뉴에 두루 쓰는 문서를 만들 때 도움이 되는 기능이 두 가지 있습니다.

- `numbering="inventory"`는 플레이어 인벤토리를 어느 메뉴에서나 같은 번호로 매깁니다(핫바 0–8, 기본 9–35, 갑옷 36–39, 다른 손 40).
  칸은 메뉴의 해당 슬롯에 놓입니다. 상자 화면의 갑옷 칸과 다른 손 칸은 메뉴 슬롯이 없어서, 클릭 없이 플레이어의 아이템만 보여 줍니다.
- 문서에서 `{menu.size}`, `{menu.containerSlots}`(플레이어 인벤토리가 아닌 슬롯 수), `{menu.rows}`(상자 줄 수)를 쓸 수 있습니다.
- `{container.name}`은 화면 제목입니다. 이름표로 붙인 이름(예: "전리품"이라고 이름 붙인 상자)이 있으면 그것을, 없으면 플레이어 언어의 기본 이름("상자")을 씁니다.
  `{container.customName}`은 붙인 이름만(없으면 빈 값), `{menu.title}`은 `{container.name}`과 같습니다. 예: `<label text="{container.name}"/>`.

이 상자 문서 하나로 1줄부터 6줄까지 모든 상자에 쓸 수 있습니다.

```xml
<screen use="none">
  <column class="panel" container-area="true" gap="4">
    <item-grid from="0" count="{menu.containerSlots}" columns="9" />
    <item-grid numbering="inventory" from="9" count="27" />
    <item-grid numbering="inventory" from="0" count="9" />
  </column>
</screen>
```

모드 컨테이너에는 메뉴 번호를 쓰세요. 플레이어 슬롯이 플레이어 인벤토리를 직접 쓰지 않는 모드(예: NeoForge 아이템 핸들러 사용)는 `numbering="inventory"`로 맞출 수 없습니다. 그러면 경고가 하나 나고 그 메뉴의 플레이어 슬롯은 배치되지 않습니다.

### 바닐라와 1:1: vanilla-slots

`<screen vanilla-slots="true">`는 바닐라가 아이템을 두는 원래 슬롯 위치를 그대로 쓰고, GUI 영역(`leftPos`/`topPos`/`imageWidth`/`imageHeight`)도 매 프레임 원래 화면을 따릅니다. 문서는 그리기만 합니다.

여기서는 `<item-slot>`/`<item-grid>`의 위치를 쓰지 않습니다. 바닐라가 모든 슬롯을 제자리에 두므로, 이 태그는 빈 틀만 그리고 각각 문서 경고를 냅니다.
(`numbering="inventory"` 칸은 상자 화면의 갑옷처럼 메뉴에 없는 경우에도 플레이어의 아이템을 계속 보여 줍니다.)
슬롯 모양은 `vanilla="screen"`과 화면 자체 배경으로 그리세요.

내장 컨테이너 문서는 `use="none"`을 씁니다. 컨테이너 화면은 바닐라처럼 문서를 그리기 전에 이미 월드를 어둡게 하고, 바닐라 컨테이너 화면에는 블러가 없습니다. 기본값 `blur`를 쓰면 월드까지 흐려집니다.

내장 화로 화면을 줄인 예입니다.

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

- 여기서 `vanilla="screen"`은 GUI 영역이고, 그 안의 `vanilla-field`는 화면의 값(제목, `menu.isLit`, `containerRows`, 배경 `texture` 등)을 읽습니다.
- `vanilla-scale="property factor [add]"`는 숫자를 그 속성(진행 막대, 상자 줄당 높이 등)에 `ceil(value × factor) + add` px로 넣습니다.
  `overflow: hidden` 상자 안에 스프라이트를 넣으면 일부만 보이게 할 수 있습니다(화로 불꽃, 화살표).
- `vanilla-left` / `vanilla-top`은 숫자 필드(`titleLabelX` 등)를 위치로 씁니다.
- 원래 화면에 레시피 책이 있으면(인벤토리, 화로, 제작대) 그 레시피 책이 그리기, 입력, 반투명 레시피 미리 보기, 서버의 레시피 갱신을 처리하고, 인벤토리의 상태 효과 목록도 원래 화면이 그립니다(HUD 효과 아이콘은 바닐라처럼 숨겨집니다). 내장 인벤토리, 상자, 화로 화면이 이렇게 동작합니다.
  레시피 책은 `vanilla-slots`에서만 동작합니다. 슬롯을 옮기는 문서에서는 레시피 책 버튼에 연결한 요소(`vanilla="type:ImageButton"`)를 숨기고 경고를 남깁니다.
- `<screen vanilla-slots="true" use="vanilla">`는 원래 화면의 배경 전체를 `vanilla` 레이어로 그립니다. GUI 텍스처는 물론 바닐라가 그 자리에만 그리는 것(양조기 거품과 연료, 대장장이 작업대 미리 보기, 지도 제작대 지도, 숫돌 오류 아이콘)도 포함됩니다. 월드는 바닐라처럼 한 번만 어두워집니다.
  `vanilla-slots`가 없으면 원래 화면이 배경을 자기 자리에 그리므로 경고를 남기고 이 레이어를 건너뜁니다. 인벤토리에서 이렇게 그린 플레이어 모델은 마우스를 따라보지 않습니다.
- `vanilla="screen"` 요소에 `vanilla-paint="extractBackground" vanilla-paint-layer="below"`를 주면 문서 아래에 원래 배경을 그리지만 월드가 한 번 더 어두워집니다. 대신 `use="vanilla"`를 쓰세요.

## 바닐라 GUI 스프라이트

`sprite:<id>`는 게임 GUI 아틀라스의 스프라이트를 스프라이트 자체의 늘이기 방식(9-slice, 타일)으로 그립니다.

```xml
<screen>
  <stack class="mc-btn"><image src="sprite:minecraft:widget/button" /><label text="Play" /></stack>
</screen>
```

CSS에서도 쓸 수 있어서 상태마다 다른 스프라이트를 줄 수 있습니다.

```css
.mc-btn > image { width: fill; height: fill; src: "sprite:minecraft:widget/button"; }
.mc-btn:hover > image { src: "sprite:minecraft:widget/button_highlighted"; }
```

스프라이트는 상자 전체에 한 번에 그려지며, 둥근 모서리나 색 필터는 적용되지 않습니다(`tint`는 적용됩니다).

[English](HUD) · **한국어**

# HUD

![체력·배고픔 막대와 좌표를 보이는 HUD 문서](images/HUD-demo.png)

HUD 문서는 게임하는 동안 게임 화면에 늘 그려지는 `.uiml` 파일이다. 체력, 좌표, 시계 등 [내장 태그](Built-in-Tags-ko)와 실시간 값으로 만든 것이면 무엇이든 된다.
평소에는 보여 주기만 한다. **HUD 마우스 사용** 키(바꾸지 않았으면 왼쪽 Alt)를 누르고 있는 동안만 마우스 입력을 받고([HUD 에서 마우스 쓰기](#hud-에서-마우스-쓰기)),
키보드 입력은 받지 않는다.

```xml
<hud>
  <style>
    .box { background: #101018A0; padding: 4; }
  </style>
  <column class="box" anchor="top-left" margin="6" gap="3" width="132">
    <progress width="fill" height="9" value="{player.health}" max="{player.maxHealth}" bar-color="#E04040FF"/>
    <progress width="fill" height="7" value="{player.food}" max="20" bar-color="#D0A040FF"/>
    <label text="{player.x}, {player.y}, {player.z}"/>
  </column>
</hud>
```

## HUD 문서

### HUD 켜기

보여 줄 문서를 `config/better-uiux/config.toml` 에 적는다.

```toml
[hud]
ids = "hud_demo, packs:myhud/hud/main"   # 쉼표로 구분. 비워 두면(기본) HUD 없음
```

| id 꼴 | 파일 |
|---|---|
| `my_hud` | `config/better-uiux/ui/my_hud.uiml`, 없으면 같은 이름의 기본 제공 문서(`hud_demo` 가 데모다) |
| `packs:myhud/hud/main` | [UI 팩](UI-Packs-ko)의 화면(`.uiml` 은 생략할 수 있다) |
| `better_uiux:vanilla/hud` | 모드에 든 팩의 화면. 이것은 체력·배고픔·방어 막대를 글자로 바꿔 보여 준다 |

팩은 `manifest.json` 의 `hud` 키로 자기 HUD 문서를 더할 수도 있다(`"hud": ["hud/main.uiml"]`, 경로는 팩 최상위부터 —
[UI 팩 → manifest.json](UI-Packs-ko#manifestjson)). 이 목록은 `[hud] ids` 와 합쳐지고, 같은 문서를 두 번 적어도 한 번만 보인다.

- 목록 순서대로(`[hud] ids` 먼저, 그다음 팩 manifest) 그리므로 뒤에 있는 것이 위에 겹친다.
- 서버가 보낸 팩은 HUD 로 쓰지 않는다.
- 목록은 한 번만 읽는다. `config.toml` 을 직접 고쳤으면 `/uiux packs reload` 를 하거나 게임을 다시 켠다. 게임 안 설정 화면에서 저장하면 저절로 다시 읽는다.

### 작성

- 루트는 `<hud>` 를 쓴다. `<screen>` 도 되지만 `hide` 는 `<hud>` 에서만 받는다([아래](#바닐라-hud-숨기기)).
- 문서는 게임 창 전체(GUI 배율을 적용한 픽셀)를 덮는다. 배치는 `anchor`, `margin`, `x`/`y`, row/column 으로 한다
  ([UICSS 레퍼런스](UICSS-Reference-ko#위치와-보이기)). 스타일시트, `<include>`, 컴포넌트, 번역은 다른 화면과 똑같이 쓴다.
- 버튼, 슬라이더, 체크박스, hover 스타일은 플레이어가 HUD 마우스 키를 누르고 있을 때만 동작한다([아래](#hud-에서-마우스-쓰기)).
  HUD 는 키보드 입력을 받지 않으므로 글 입력란에는 글을 쓸 수 없다. 영상과 소리는 재생된다([이미지·영상·소리](Images-Video-Audio-ko)).
- `<item-slot>`·`<item-grid>` 는 플레이어 자신의 인벤토리(개수, 내구도, 쿨다운)를 보이기만 한다. 누를 수 없고 아이템 툴팁도 없다.
  `<player-model>` 은 정면을 보고, HUD 마우스 키를 누르고 있는 동안은 커서를 본다([인벤토리 칸](Built-in-Tags-ko#인벤토리-칸)).
- F1 로 HUD 를 숨겼거나 월드에 들어가 있지 않으면 그리지 않는다.

### HUD 에서 마우스 쓰기

**HUD 마우스 사용(누르고 있기)** 키(기본 **왼쪽 Alt**. 설정 → 조작 → 키 설정의 *Better UI/UX* 분류에서 바꾼다)를 누르고 있으면 HUD 문서를 가리키고 누를 수 있다.

- 키를 누르는 동안 커서가 보이고, 떼면 마우스를 다시 잡는다. 게임 창이 비활성이 되어(Alt+Tab) 꺼졌으면 창으로 돌아왔을 때 마우스를 다시 잡는다.
- 움직임, hover 스타일, 클릭, 끌기(슬라이더, 스크롤 막대), 마우스 휠이 HUD 로 간다. 휠은 한 칸보다 작은 값(터치패드, 낮은 휠 감도)까지 모든 값을 받는다.
- 목록에서 뒤에 있는 문서가 위에 있고 누르기와 휠을 먼저 받는다. 한 문서에서 아무것에도 닿지 않으면 그 아래 문서로 넘어간다. 문서의 뿌리나 빈 곳을 누른 것도, 뿌리에 포인터 리스너가 있어도(그 리스너는 받는다) 아래 문서로 넘어간다: 뿌리 아래에서 누름을 받는 요소([대체된 컨테이너 화면](Scripting-ko#이벤트)과 같은 기준)만 멈춘다. 그래서 화면을 덮는 HUD 가 아래 HUD 의 단추를 가리지 않는다. 문서의 스크립트가 바쁠 때는
  지금 레이아웃으로 그 누르기나 휠을 받을지 가늠하므로, 빈 곳은 여전히 아래 HUD 로 넘어간다.
- 키를 누르는 동안 클릭과 휠은 빈 곳에서도 게임에 가지 않는다. 공격, 아이템 사용, 블록 고르기, 핫바 바꾸기가 일어나지 않는다.
  키보드는 그대로 게임을 조작하고, HUD 문서는 키 입력을 받지 않는다. 키를 마우스 버튼에 지정했으면 그 버튼은 그대로 게임으로 간다.
- 월드에서 화면이 열려 있지 않고, 게임 창이 활성이고, F1 로 HUD 를 숨기지 않았을 때만 된다. 화면이 열리면(HUD 스크립트가 연 화면 등)
  HUD 는 마우스를 놓고 그 화면은 그대로 열려 있다.
- 키를 떼면 누르고 있던 마우스 버튼은 클릭 없이 취소되고, HUD 문서의 열린 드롭다운·popover·오른쪽 클릭 메뉴가 닫히고 포커스가 풀린다.
  이때는 `toggle`·`blur`·`focusout` 이벤트만 오고 `click`·`change` 는 없다.
- 누르기는 그 누름을 받은 HUD 문서에서만 플레이어 입력으로 친다. 받는다는 것은 버튼, 위젯, 열린 드롭다운이나 대화상자, 오른쪽 클릭 메뉴이거나,
  누른 요소(또는 그것을 감싼 요소)에 `pointerdown`·`pointerup`·`click`·`dblclick`·`contextmenu` 스크립트 리스너가 있는 경우다. 그 직후에는 그 문서의 스크립트가
  `uiux:inventory` 의 `click`·`quickMove`·`drop`·`close` 를 쓸 수 있다([스크립트 모듈](Script-Modules-ko#uiuxinventory)). 받지 않고 지나가기만 한 누르기,
  키를 눌러 켜는 것, hover, 휠은 치지 않는다.

### 핫리로드와 오류

파일을 저장하면 HUD 를 바로 다시 불러온다. `config/better-uiux/ui` 와 폴더 팩에서 된다. 새 내용을 읽지 못하면
**이전 모양이 그대로 남고** 로그에 그 HUD 이름과 함께 경고가 남는다.

HUD 는 키보드 입력을 받지 않고 평소에는 누를 수도 없어 화면을 막는 오류 패널을 띄울 수 없다. 대신 개발 모드(`[errors] overlay`)에서는 오른쪽 위에
`HUD: 오류 1 — /uiux errors` 같은 작은 배지가 뜨고, `/uiux errors` 가 열린 화면의 문제와 함께 HUD 의 문제를 보여 준다([오류 화면](Error-Overlay-ko)).

## 데이터 소스

데이터 소스는 HUD 뿐 아니라 어느 문서든 연결할 수 있는 읽기 전용 값이다: `text="HP {player.health}/{player.maxHealth}"`,
`<progress value="{player.food}" max="20"/>`. 문서를 그릴 때마다 읽으므로 스크립트 없이도 늘 최신 값이다.
월드 밖(타이틀 화면 등)에서는 빈 값이다.

| 이름 | 값 |
|---|---|
| `fps` | 초당 프레임 수 |
| `player.health`, `player.maxHealth` | 체력. 정수면 정수, 아니면 소수 한 자리(`14.5`) |
| `player.food`, `player.saturation` | 허기(0~20), 포화도 |
| `player.air`, `player.maxAir` | 산소 |
| `player.armor` | 방어력 |
| `player.xpLevel`, `player.xpProgress` | 경험치 레벨, 다음 레벨까지 진행률(0~100) |
| `player.slot` | 선택한 핫바 칸(1~9) |
| `player.x`, `player.y`, `player.z` | 블록 좌표(내림) |
| `player.yaw`, `player.pitch` | 보는 방향(도, 반올림) |
| `player.name`, `player.gamemode` | 플레이어 이름, 게임 모드(`survival`, `creative`, `adventure`, `spectator`) |
| `world.time`, `world.day`, `world.dimension` | 하루 안의 시각(0~23999), 날짜, 차원 id(`minecraft:overworld`) |

다른 값처럼 [식과 필터](UIML-Reference-ko#값-바인딩) 안에서 쓴다: `{player.health / player.maxHealth | percent}`,
`class.low="player.health &lt; 6"`.

값은 이 밖에도 이런 곳에서 온다.

- **모드**가 자기 값을 더한다: `UiApi.registerDataSource("mymod.coins", () -> coins)`. 이름에는 영문, 숫자, `_`, `.`, `-` 만 쓸 수 있다.
  값이 `List` 나 `Map` 이면 경로로 읽는다: `{mymod.quests.0.name}`, `{mymod.quests.length}`. [Java API](Java-API-ko) 참고.
  내장 이름은 쓸 수 없고 다른 모드가 등록한 이름은 거절된다. HUD 가 이미 떠 있을 때 등록한 소스도 다시 읽지 않고 바로 보인다.
- **스크립트**는 `document.data` 로 값을 준다([스크립트](Scripting-ko)). 이름이 같으면 내장·모드 값이 이긴다.
- **서버**는 `{server.키}` 값을 보낸다([서버 UI 동기화](Server-Sync-ko)).

데이터 소스에는 쓸 수 없다. 게임 상태를 바꾸는 일은 등록된 액션이나 스크립트가 한다.

## 바닐라 HUD 숨기기

`<hud>` 루트에 `hide` 를 쓰면 그 HUD 가 켜져 있는 동안 바닐라(또는 모드) HUD 레이어를 숨긴다. HUD 를 끄거나 속성을 지우면 다시 보인다.

```xml
<hud hide="minecraft:health_bar, minecraft:food_bar, minecraft:armor_bar">
  <row anchor="bottom" y="-26" gap="12">
    <label text="HP {player.health} / {player.maxHealth}"/>
    <label text="AR {player.armor}"/>
    <label text="FD {player.food}"/>
  </row>
</hud>
```

내 핫바 만들기: 바닐라 핫바를 숨기고, 플레이어의 핫바 칸(인벤토리 번호 0-8)과 그 옆에 고른 아이템을 보인다.

```xml
<hud hide="minecraft:hotbar">
  <row anchor="bottom" y="-2" gap="6">
    <item-grid numbering="inventory" from="0" count="9"/>
    <item-slot numbering="inventory" slot="{player.slot - 1}"/>
  </row>
</hud>
```

`player.slot` 은 1-9 라서 고른 인벤토리 칸은 `{player.slot - 1}` 이다. 식에는 빈칸을 넣는다. `{player.slot-1}` 은 데이터 경로로 읽힌다.

- 레이어 id 는 쉼표나 공백으로 나눈다. 로더의 HUD 레이어 이름이다: `minecraft:hotbar`, `minecraft:health_bar`, `minecraft:food_bar`,
  `minecraft:armor_bar`, `minecraft:experience_level`, `minecraft:crosshair`, `minecraft:chat`, `minecraft:boss_bar`, `minecraft:scoreboard` 등.
  `uiux:hud` 모듈의 `layers()` 가 지금까지 그려진 레이어를 알려 준다. Fabric 에서는 바닐라 레이어와 숨기려고 이미 감싼 레이어뿐이라, 다른 모드의 레이어는 한 번 보인 뒤(한 번 숨긴 뒤)에야 나온다.
- 맞는 레이어가 없는 id 는 그냥 무시한다. Fabric 에서 다른 모드의 레이어는 그 모드가 레이어를 등록한 뒤에만 숨길 수 있다. `<hud hide>` 는 HUD 를 불러올 때 해 보고, 스크립트의 `hide()` 는 부를 때마다 다시 해 본다.
- 스크립트는 `require('uiux:hud')` 의 `hide()`/`show()` 로 그때그때 레이어를 숨기고 보이며(`hide()` 는 그려진 적도 없고 로더도 모르는 레이어면 `false`), 보스 바·사이드바·탭 목록·타이틀·액션 바도 읽는다 —
  [스크립트 모듈 → uiux:hud](Script-Modules-ko#uiuxhud).

## HUD 스크립트

HUD 문서도 `[scripting] enabled = true` 이면 다른 화면처럼 `<script>` 를 쓸 수 있다([스크립트](Scripting-ko)). HUD 는 HUD 마우스 키를
누르는 동안만 마우스 입력을 받으므로, 스크립트는 주로 타이머나 모듈 이벤트(예: `require('uiux:player')` 의 이벤트, `uiux:hud` 의 `title`·`actionbar`)에 반응해
문서나 `document.data` 를 고친다. 키를 누르는 동안에는 포인터 이벤트(`click`, `pointerdown`, `pointerenter`, `wheel` …)와 `onClick` 액션이 화면에서처럼
일어나지만 `keydown` 은 일어나지 않는다. 모듈 규칙은 내 화면과 같다([스크립트 모듈](Script-Modules-ko)).

HUD 를 다시 불러오거나 끄면 그 스크립트는 멈추고, 스크립트가 숨긴 레이어는 다시 보인다.

[English](HUD) · **한국어**

# HUD

![체력·배고픔 막대와 좌표를 보여 주는 HUD 문서](images/HUD-demo.png)

HUD 문서는 플레이하는 내내 게임 화면에 그려지는 `.uiml` 파일입니다. 체력, 좌표, 시계 등 [내장 태그](Built-in-Tags-ko)와 실시간 값으로 만들 수 있는 것이면 무엇이든 됩니다.
기본적으로는 보여 주기만 합니다. **HUD에서 마우스 사용** 키(바꾸지 않았다면 왼쪽 Alt)를 누르고 있는 동안에는 마우스 입력을 받습니다.
[HUD에서 마우스 쓰기](#hud에서-마우스-사용하기)를 보세요. 키보드 입력은 절대 받지 않습니다.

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

보여 줄 문서를 `config/better-uiux/config.toml`에 나열합니다.

```toml
[hud]
ids = "hud_demo, packs:myhud/hud/main"   # comma-separated; empty (the default) = no HUD
```

| id 형식 | 파일 |
|---|---|
| `my_hud` | `config/better-uiux/ui/my_hud.uiml`, 또는 같은 이름의 내장 문서(`hud_demo`가 데모입니다) |
| `packs:myhud/hud/main` | [UI 팩](UI-Packs-ko) 안의 화면(`.uiml`은 생략 가능) |
| `better_uiux:vanilla/hud` | 모드에 들어 있는 팩의 화면. 이 문서는 체력, 배고픔, 갑옷 막대를 글자로 바꿉니다 |

팩도 `manifest.json`의 `hud` 키로 자기 HUD 문서를 추가할 수 있습니다(`"hud": ["hud/main.uiml"]`, 팩 루트 기준 경로.
[UI 팩 → manifest.json](UI-Packs-ko#manifestjson) 참고). 이것은 `[hud] ids`와 합쳐지며, 같은 문서를 두 번 적어도 한 번만 표시됩니다.

- 문서는 목록 순서대로 그립니다(`[hud] ids` 먼저, 그다음 팩 manifest). 나중 것이 위에 옵니다.
- 서버가 보낸 팩은 HUD로 쓰지 않습니다.
- 목록은 한 번만 읽습니다. `config.toml`을 직접 고쳤다면 `/uiux packs reload`를 실행하세요(또는 재시작). 게임 안 설정 화면에서 저장하면 알아서 다시 읽습니다.

### 작성하기

- 루트로 `<hud>`를 쓰세요. `<screen>` 루트도 되지만 `hide`는 `<hud>`에서만 받습니다([아래](#바닐라-hud-숨기기)).
- 문서는 게임 창 전체(GUI 배율 픽셀)를 덮습니다. `anchor`, `margin`, `x`/`y`와 행/열로 배치하고
  ([UICSS 레퍼런스](UICSS-Reference-ko#위치와-보이기)), 스타일시트, `<include>`, 컴포넌트, 번역은 다른 화면과 똑같이 동작합니다.
- 버튼, 슬라이더, 체크박스, 호버 스타일은 플레이어가 HUD 마우스 키를 누르고 있을 때만 동작합니다([아래](#hud에서-마우스-사용하기)). HUD는 키보드 입력을 받지 않으므로
  입력칸에 글자를 칠 수는 없습니다. 영상과 소리는 그대로 재생됩니다([이미지·영상·소리](Images-Video-Audio-ko)).
- `<item-slot>`과 `<item-grid>`는 플레이어 자신의 인벤토리(개수, 내구도, 재사용 대기시간)를 보여 주기만 합니다. 클릭도 아이템 툴팁도 없습니다.
  `<player-model>`은 정면을 보다가, HUD 마우스 키를 누르는 동안에는 커서를 바라봅니다([인벤토리 슬롯](Built-in-Tags-ko#인벤토리-슬롯)).
- F1로 HUD를 숨겼거나 월드가 로드되지 않았을 때는 아무것도 그리지 않습니다.

### HUD에서 마우스 사용하기

**HUD에서 마우스 사용 (누르고 있기)**(기본값 **왼쪽 Alt**. 옵션 → 조작 → 키 설정의 *Better UI/UX* 분류에서 바꿀 수 있음)를 누르고 있으면 HUD 문서를 가리키고 클릭할 수 있습니다.

- 키를 누르는 동안 커서가 나타나고, 떼면 마우스가 다시 게임에 잡힙니다. 게임 창이 포커스를 잃어(Alt+Tab) 모드가 끝났다면,
  창으로 돌아올 때 마우스가 다시 잡힙니다.
- 이동, 호버 스타일, 클릭, 드래그(슬라이더, 스크롤바), 마우스 휠은 HUD로 갑니다. 휠은 한 칸보다 작은 단위(터치패드, 낮은 휠 감도)의 스크롤도
  모두 받습니다.
- 목록에서 뒤에 있는 문서가 위에 있으므로 누름이나 휠을 먼저 받습니다. 문서에서 아무것도 받지 않은 입력은 아래 문서로 넘어갑니다. 문서의 루트나 빈 곳을 누른 것도 마찬가지이며, 루트에 포인터 리스너가 있어도 그렇습니다(그 리스너도 이벤트는 받습니다). 루트 아래에서 누름을 받는 요소만([대체된 컨테이너 화면](Scripting-ko#이벤트)과 같은 규칙) 입력을 멈추므로, 화면 전체를 덮는 HUD가 그 아래 HUD의 버튼을 가리지 않습니다. 문서의
  스크립트가 바쁜 동안에는 현재 레이아웃으로 누름이나 휠을 받을지 정하므로, 빈 곳은 여전히 아래 HUD로 넘어갑니다.
- 키를 누르는 동안 클릭과 휠은 빈 곳 위에서도 게임에 가지 않습니다. 공격, 아이템 사용, 블록 고르기, 핫바 슬롯 바꾸기가 모두 막힙니다.
  키보드는 그대로 게임을 조작하며, HUD 문서는 키 입력을 받지 않습니다. 이 키를 마우스 버튼에 지정했다면 그 버튼은 여전히 게임으로 갑니다.
- 화면이 열려 있지 않은 월드에서, 게임 창에 포커스가 있고 F1로 HUD를 숨기지 않았을 때만 동작합니다. 화면이 열리면(예: HUD 스크립트가 연 화면)
  HUD는 마우스를 놓고 화면은 열린 채로 둡니다.
- 키를 떼면 아직 누르고 있던 마우스 버튼은 클릭 없이 취소되고, HUD 문서의 열린 드롭다운, 팝오버, 컨텍스트 메뉴는 닫히며
  포커스가 풀립니다. 이때 일어나는 이벤트는 `toggle`, `blur`, `focusout`뿐이고 `click`이나 `change`는 없습니다.
- 누름은 그것을 받은 HUD 문서에서만 플레이어 입력으로 칩니다. 버튼, 위젯, 열린 드롭다운이나 대화 상자, 컨텍스트 메뉴, 또는 스크립트가
  `pointerdown`, `pointerup`, `click`, `dblclick`, `contextmenu`를 (그 요소나 감싸는 요소에서) 듣고 있는 요소가 받은 경우입니다. 그 직후에는 문서 스크립트가
  `uiux:inventory`의 `click`/`quickMove`/`drop`/`close`를 쓸 수 있습니다([스크립트 모듈](Script-Modules-ko#uiuxinventory)). 문서를 그냥 통과한 누름, 모드를 켜는 동작,
  호버, 휠은 치지 않습니다.

### 핫 리로드와 오류

파일을 저장하면 HUD를 바로 다시 읽습니다. `config/better-uiux/ui`와 폴더 팩 모두 그렇습니다. 새 버전을 해석하지 못하면
**이전 버전이 화면에 남고**, 로그에 그 HUD를 가리키는 경고가 남습니다.

HUD는 키보드 입력을 받지 않고 보통은 클릭도 되지 않으므로, 진행을 막는 오류 패널을 띄울 수 없습니다. 대신 개발 모드(`[errors] overlay`)에서는
오른쪽 위에 작은 배지(`HUD: 1 error(s) — /uiux errors`)가 나타나고, `/uiux errors`가 열린 화면의 문제와 함께 HUD의 문제를 나열합니다([오류 화면](Error-Overlay-ko)).

## 데이터 소스

데이터 소스는 어느 문서에서나 바인딩할 수 있는 읽기 전용 값입니다. HUD에서만 쓰는 것이 아닙니다: `text="HP {player.health}/{player.maxHealth}"`,
`<progress value="{player.food}" max="20"/>`. 문서를 그릴 때마다 읽으므로 스크립트 없이도 늘 최신 값입니다.
월드 밖(타이틀 화면 등)에서는 비어 있습니다.

| 이름 | 값 |
|---|---|
| `fps` | 초당 프레임 수 |
| `player.health`, `player.maxHealth` | 체력. 정수이면 정수로, 아니면 소수 한 자리(`14.5`)로 |
| `player.food`, `player.saturation` | 배고픔(0–20)과 포화도 |
| `player.air`, `player.maxAir` | 남은 공기 |
| `player.armor` | 방어 점수 |
| `player.xpLevel`, `player.xpProgress` | 경험치 레벨과 다음 레벨까지의 진행도(0–100) |
| `player.slot` | 선택한 핫바 슬롯(1–9) |
| `player.x`, `player.y`, `player.z` | 블록 좌표(내림) |
| `player.yaw`, `player.pitch` | 바라보는 방향의 각도(반올림) |
| `player.name`, `player.gamemode` | 플레이어 이름, 게임 모드(`survival`, `creative`, `adventure`, `spectator`) |
| `world.time`, `world.day`, `world.dimension` | 하루 중 시간(0–23999), 날짜 수, 차원 id(`minecraft:overworld`) |

[식과 필터](UIML-Reference-ko#값-바인딩) 안에서 다른 값처럼 쓸 수 있습니다: `{player.health / player.maxHealth | percent}`,
`class.low="player.health &lt; 6"`.

다른 값의 출처:

- **모드**는 자기 데이터 소스를 추가합니다: `UiApi.registerDataSource("mymod.coins", () -> coins)`. 이름에는 문자, 숫자, `_`, `.`, `-`를 쓸 수 있습니다.
  `List`나 `Map` 값은 경로로 읽습니다: `{mymod.quests.0.name}`, `{mymod.quests.length}`. [Java API](Java-API-ko)를 보세요.
  내장 이름은 쓸 수 없고, 다른 모드가 이미 등록한 이름은 거부됩니다. HUD가 이미 표시된 뒤에 등록한 소스도 다시 읽지 않고 바로 나타납니다.
- **스크립트**는 `document.data`로 값을 줍니다([스크립트](Scripting-ko)). 이름이 같으면 내장 소스나 모드 소스가 이깁니다.
- **서버**는 `{server.key}` 값을 보냅니다([서버 동기화](Server-Sync-ko)).

데이터 소스에는 쓸 수 없습니다. 게임 상태를 바꾸려면 등록된 액션이나 스크립트를 쓰세요.

## 바닐라 HUD 숨기기

`<hud>` 루트의 `hide`는 이 HUD가 켜져 있는 동안 바닐라(또는 모드) HUD 레이어를 숨깁니다. HUD를 끄거나 속성을 지우면 다시 나타납니다.

```xml
<hud hide="minecraft:health_bar, minecraft:food_bar, minecraft:armor_bar">
  <row anchor="bottom" y="-26" gap="12">
    <label text="HP {player.health} / {player.maxHealth}"/>
    <label text="AR {player.armor}"/>
    <label text="FD {player.food}"/>
  </row>
</hud>
```

나만의 핫바: 바닐라 핫바를 숨기고 플레이어의 핫바 슬롯(인벤토리 번호 0–8)과 그 옆에 선택한 아이템을 보여 줍니다.

```xml
<hud hide="minecraft:hotbar">
  <row anchor="bottom" y="-2" gap="6">
    <item-grid numbering="inventory" from="0" count="9"/>
    <item-slot numbering="inventory" slot="{player.slot - 1}"/>
  </row>
</hud>
```

`player.slot`은 1–9이므로 선택한 인벤토리 슬롯은 `{player.slot - 1}`입니다. 공백을 꼭 넣으세요. `{player.slot-1}`은 데이터 경로로 읽힙니다.

- 레이어 id는 쉼표나 공백으로 구분합니다. 로더의 HUD 레이어 이름입니다: `minecraft:hotbar`, `minecraft:health_bar`, `minecraft:food_bar`,
  `minecraft:armor_bar`, `minecraft:experience_level`, `minecraft:crosshair`, `minecraft:chat`, `minecraft:boss_bar`, `minecraft:scoreboard` 등.
  `uiux:hud` 모듈의 `layers()`가 지금까지 그려진 레이어를 나열합니다. Fabric에서는 바닐라 레이어와 숨기기 위해 이미 감싼 레이어가 나오며, 다른 모드의 레이어는 한 번 본 뒤에야(최소 한 번 숨긴 뒤에야) 나타납니다.
- 어느 레이어와도 맞지 않는 id는 그냥 무시합니다. Fabric에서 다른 모드의 레이어는 그 모드가 등록한 뒤에야 숨길 수 있습니다. `<hud hide>`는 HUD를 읽을 때 시도하고, 스크립트의 `hide()`는 부를 때마다 다시 시도합니다.
- 스크립트는 `require('uiux:hud')`의 `hide()`/`show()`로 레이어를 그때그때 숨기고 보일 수 있습니다(한 번도 그려지지 않았고 로더도 모르는 레이어면 `hide()`가 `false`를 돌려줍니다). 보스 바, 사이드바, 탭 목록,
  타이틀, 액션 바를 읽을 수도 있습니다. [스크립트 모듈 → uiux:hud](Script-Modules-ko#uiuxhud)를 보세요.

## HUD 스크립트

`[scripting] enabled = true`이면 HUD 문서도 다른 화면처럼 `<script>`를 가질 수 있습니다([스크립트](Scripting-ko)). HUD는 플레이어가 HUD 마우스 키를 누를 때만
마우스 입력을 받으므로, 스크립트는 주로 타이머와 모듈 이벤트(예: `require('uiux:player')` 이벤트, `uiux:hud`의 `title`과 `actionbar`)에 반응해
문서나 `document.data`를 바꿉니다. 키를 누르는 동안에는 포인터 이벤트(`click`, `pointerdown`, `pointerenter`,
`wheel` 등)와 `onClick` 액션이 화면에서처럼 일어나지만, `keydown`은 일어나지 않습니다. 모듈 규칙은 직접 만든 화면과 같습니다([스크립트 모듈](Script-Modules-ko)).

HUD를 다시 읽거나 끄면 스크립트가 멈추고, 스크립트가 숨긴 레이어는 다시 나타납니다.

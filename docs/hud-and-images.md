# HUD, 데이터 소스, 외부 이미지

## HUD

게임 화면(인게임)에 항상 그려지는 XML 문서. 입력은 받지 않는 읽기 전용이다. 데모: `hud_demo.uiml`.

```toml
# config/better-uiux/config.toml
[hud]
ids = "hud_demo,my_hud"      # config/better-uiux/ui/<id>.uiml (없으면 기본 제공). 비워 두면 HUD 없음
```

- UI 팩의 화면도 HUD 로 쓸 수 있다: `ids` 에 팩 화면 id(`packs:myhud/hud/main`)를 적거나, 팩의 `manifest.json` 에 `"hud": ["hud/main.uiml"]` 을 둔다([ui-packs.md](ui-packs.md)).
- 루트는 `<hud>` 를 권장한다(`<screen>` 도 된다). 요소 배치는 `anchor`/`margin`/row/column 으로 한다.
- 파일을 저장하면 바로 다시 불러온다(핫리로드). 틀린 XML 이면 이전 모양을 유지하고 로그에 경고를 남긴다.
  개발 모드에서는 오른쪽 위에 오류 배지가 뜨고 `/uiux errors` 로 자세히 본다([error-overlay.md](error-overlay.md)).
- F1(HUD 숨기기)이면 그려지지 않는다.
- Fabric 은 `HudElementRegistry`, NeoForge 는 GUI 레이어(`RegisterGuiLayersEvent`)로 연결한다.

## 데이터 소스(읽기 전용 바인딩)

어떤 문서에서든 `text="HP {player.health}/{player.maxHealth}"`, `<progress value="{player.food}" max="20"/>` 처럼 쓴다.
값은 문서가 그려질 때마다 읽고, 플레이어/월드가 없으면(타이틀 화면 등) 빈 값이다.

| 이름 | 값 |
|---|---|
| `fps` | 프레임 수 |
| `player.health` `player.maxHealth` | 체력(정수면 정수, 아니면 소수 한 자리) |
| `player.food` `player.saturation` | 허기, 포화도 |
| `player.air` `player.maxAir` | 산소 |
| `player.armor` | 방어력 |
| `player.xpLevel` `player.xpProgress` | 경험치 레벨, 다음 레벨까지 진행률(0~100) |
| `player.slot` | 선택한 핫바 칸(1~9) |
| `player.x` `player.y` `player.z` | 내림한 좌표 |
| `player.yaw` `player.pitch` | 보는 방향(각도) |
| `player.name` `player.gamemode` | 이름, 게임 모드 |
| `world.time` `world.day` `world.dimension` | 하루 안의 시각(0~23999), 날짜, 차원 id |

모드는 자기 값을 추가한다: `UiApi.registerDataSource("mymod.coins", () -> coins)` (이름은 `[A-Za-z0-9_.-]`).
쓰기는 지원하지 않는다 — 값을 바꾸는 일은 등록된 액션이나 스크립트만 한다.
값이 배열·객체(`List`/`Map`)면 경로로 읽는다: `{mymod.quests.0.name}`, `{mymod.quests.length}`. 스크립트도 `document.data` 로 값을 줄 수 있다([scripting.md](scripting.md#문서-데이터-documentdata)).

## 외부 이미지

```xml
<image src="file:demo.png"/>                       <!-- 크기를 안 정하면 이미지 원래 크기 -->
<image src="file:spin.gif" width="24" height="24"/> <!-- GIF 는 저절로 움직인다 -->
```

- 파일 위치: `config/better-uiux/images/<이름>` (없으면 기본 제공 `assets/better_uiux/images/<이름>`). 폴더 밖 경로(`..`)는 거부한다.
- UI 팩의 화면에서는 팩 안의 이미지를 상대 경로로 쓴다(`<image src="assets/img/logo.png"/>`, `url(../img/bg.png)`): [ui-packs.md](ui-packs.md). 영상도 같다.
- 형식: png, jpg, bmp, gif(애니메이션 포함). WebP/APNG 는 아직 지원하지 않는다.
- 불러오는 동안은 그 자리가 비어 있다가, 준비되면 문서가 원래 크기로 다시 배치된다.
- 상한: 파일 8MB, 한 변 4096px, GIF 프레임 256개, (가로×세로×프레임) 16M 픽셀. 넘으면 로그에 사유를 남기고 그리지 않는다.
- 캐시: 최대 32개, 전체 32M 픽셀-프레임. 넘으면 오래 안 쓴 것부터 텍스처를 닫는다. 파일을 고치면(수정 시각) 다시 불러온다.
- 백그라운드에서 해독하고, 텍스처는 공식 `DynamicTexture` 경로로만 올리며, GIF 는 프레임이 바뀔 때만 한 번 올린다.

데모: `/uiux open images`.

## 플레이어 얼굴 (`head:`)

`<icon src="head:self" size="18"/>`, `<image src="head:Steve" width="16" height="16"/>` 처럼 이미지 주소에 `head:self`(자기), `head:<이름>`(다른 플레이어)를 쓰면
그 플레이어의 얼굴(모자 층 포함, `head:self:nohat` 이면 빼고)을 그린다. 채팅의 머리 글자(/fetchprofile)와 같은 객체 글자로 그려서 `opacity`·`tint` 의 알파가 먹는다
(아이템 `player_head` 는 반투명으로 그릴 수 없다). 스킨은 게임이 비동기로 받아 오고 그 전에는 기본 스킨이다. 이름은 마인크래프트 이름 글자(영문·숫자·`_`, 16자)만 받는다.

## 영상과 소리 (`<video>`, `<audio>`)

```xml
<video src="file:demo.mp4"/>                                  <!-- 크기를 안 정하면 영상 원래 크기. 자동·반복 재생, 음소거 -->
<video src="file:intro.webm" width="160" height="90" muted="false" loop="false" controls="" poster="file:intro.png"/>
<audio src="file:bgm.ogg" autoplay="" loop="" volume="0.5"/>  <!-- controls 가 없으면 보이지 않고 자리도 차지하지 않는다 -->
<audio src="file:click.mp3" controls=""/>                     <!-- 컨트롤 바(160 × 막대 높이) -->
```

**형식**

| 종류 | 확장자 | FFmpeg 없이(순수 Java) |
|---|---|---|
| 영상 | `mp4` `m4v` `mov` | H.264 + AAC 소리 |
| 영상 | `webm` `mkv` `avi` | 안 됨(FFmpeg 필요) |
| 소리 | `ogg` `oga` `opus` | Vorbis(JOrbis), Opus(Concentus) |
| 소리 | `mp3` `m4a` `wav` `flac` | 됨 |
| 소리 | `aac`(ADTS) | 안 됨(FFmpeg 필요) |

여러 형식(VP8/VP9/AV1/HEVC, webm/mkv/avi 등)은 **FFmpeg** 로 푼다. 모드 jar 에는 넣지 않고 처음 필요할 때 이 OS 용 네이티브를 받는다:
[media-ffmpeg.md](media-ffmpeg.md). 받는 동안이나 오프라인이면 위 표의 순수 Java 해독기로 재생하고, FFmpeg 만 되는 파일은 poster(있으면)만 보인다.

**속성**(HTML 과 같은 이름)

| 속성 | `<video>` 기본 | `<audio>` 기본 | 뜻 |
|---|---|---|---|
| `src` | | | 파일(`file:이름`, 팩 상대 경로, `https://...`) |
| `autoplay` | 켬 | 끔 | 열리면 바로 재생 |
| `loop` | 켬 | 끔 | 끝나면 처음부터 |
| `muted` | 켬 | 끔 | 음소거 |
| `volume` | 1 | 1 | 0~1 |
| `controls` | 끔 | 끔 | 컨트롤 바 |
| `poster` | | | 재생 전에 보일 그림(`<video>`) |
| `category` | `ui` | `ui` | MC 소리 분류: `master` `music` `record` `weather` `block` `hostile` `neutral` `player` `ambient` `voice` `ui` |

- 켜고 끄는 속성은 `autoplay=""` 처럼 값이 없거나 `true` 면 켬, `false` `0` `off` `no` 면 끔. 예전 `<video>`(속성 없음)는 그대로 자동·반복·무음으로 재생된다.
- 소리 크기 = `volume` × MC 의 그 분류 볼륨 슬라이더. 기본 분류 `ui` 는 게임 일시정지(ESC) 중에도 계속 난다(바닐라가 음악·UI 는 멈추지 않는다).
- **같은 파일이라도 요소마다 따로** 재생한다(위치·재생 여부가 서로 다르다). CSS `background-image: url(x.webm)` 처럼 요소가 아닌 곳의 영상은 src 끼리 공유하고 소리 없이 반복한다.
- 화면을 닫거나, 문서를 바꾸거나(핫리로드), HUD 를 바꾸면 그 문서의 재생은 바로 멈추고 정리된다. `<audio>` 는 보이지 않아도 재생된다. 1초 넘게 그려지지 않은 영상은 해독을 쉬었다가 다시 그려지면 지금 위치에서 잇는다.

**컨트롤 바(`controls`)**: ▶/❚❚, `0:12 / 1:30`(좁으면 시간 생략), 진행 바(끌면 미리보기, 놓으면 이동), 음소거 버튼(휠로 볼륨 0.1 단위).
`<video>` 는 영상 아래쪽에 겹쳐 그리고, 재생 중이면 마우스를 올렸을 때·포커스·끄는 중에만 보인다. 영상(막대 밖)을 누르면 재생/멈춤.
키(포커스): Space/Enter/`k` 재생·멈춤, ←/→ 5초, Home/End, `m` 음소거.

**스크립트**: `el.play()` `el.pause()` `el.currentTime` `el.duration` `el.paused` 와 `play` `ended` `timeupdate` 같은 이벤트가 있다: [scripting.md](scripting.md#영상과-소리-htmlmediaelement).

- 파일 위치는 이미지와 같다: `config/better-uiux/images/<이름>`(없으면 기본 제공). 폴더 밖 경로는 거부한다. https 는 원격 규칙(sha256 핀, `[media] remote`)을 따른다: [server-sync.md](server-sync.md).
- 영상은 가장 긴 변 960px 이하로 줄여 해독하고, 소리는 MC 스트리밍 소리로 낸다(소리와 영상은 같은 시계에 맞추며, 늦은 프레임은 건너뛴다).
- 상한: 영상 해독 동시 3개, 소리 동시 4개, 파일 128MB(https 는 영상 64MB, 소리 32MB). 팩 자산·원격 파일은 `config/better-uiux/cache/media`(최대 512MB)에 풀어 둔다.
- 알려진 차이: 크기를 정하지 않은 `<video poster>` 는 영상 정보가 오기 전까지 0 크기다(HTML 은 poster 크기). `width`/`height` 를 정하는 것을 권장한다.

데모: `/uiux open video`.

## 바닐라 HUD 숨기기와 HUD 스크립트

HUD 문서의 루트에 `hide` 를 쓰면 그 HUD 가 켜져 있는 동안 바닐라(또는 모드) HUD 레이어를 숨긴다. HUD 를 끄면 다시 보인다.

```xml
<hud hide="minecraft:health_bar, minecraft:food_bar, minecraft:armor_bar">
  <label text="HP {player.health}" anchor="bottom" y="-26" />
</hud>
```

- 레이어 id 는 로더의 HUD 레이어 이름이다(목록은 [script-modules.md](script-modules.md) 의 `uiux:hud`). 모르는 모드 레이어는 숨기지 않는다.
- HUD 문서도 `<script>` 를 쓸 수 있다(`[scripting] enabled = true` 일 때). 입력은 받지 않고, `require('uiux:player')` 같은 모듈의 이벤트로 값을 고친다.
- 예시: `[hud] ids = "better_uiux:vanilla/hud"` (체력/배고픔/방어 막대를 글자로).


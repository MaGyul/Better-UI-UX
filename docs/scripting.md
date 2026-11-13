# 스크립트 (JavaScript)

UI 문서에 JavaScript 를 붙여 버튼/입력 위젯의 반응을 만들 수 있다. 스크립트는 **데이터(JSON)만** 호스트와 주고받고,
할 수 있는 일은 **XML 요소 수정 · CSS 변수 · 허용된 마인크래프트 명령어**로 한정된다. `/uiux open scripting` 으로 데모를 볼 수 있다.

## 켜기

기본은 **꺼져 있다**(신뢰할 수 있는 UI 에서만 켜세요).

```toml
# config/better-uiux/config.toml
[scripting]
enabled = true
commands = "say"        # 스크립트가 실행할 수 있는 명령어의 첫 단어(쉼표로 구분). 비우면 모든 명령 거부
# 아래는 <mc-viewer> 가 있는 문서에만 적용된다(생략하면 기본값). 범위를 벗어난 값은 가까운 한계로 맞춰진다.
maxCallMillis = 1500    # 호출 한 번의 최대 시간(ms). 100~30000
maxStatements = 5000000 # 호출 한 번의 최대 문장 수. 10000~100000000
maxHostCalls = 200000   # 호출 한 번에서 mcv 를 부를 수 있는 횟수. 100~5000000
```

JavaScript 런타임(GraalJS)은 **선택 모듈 `script-graal`** 이다(약 37MB). 개발 실행(`runClient`)에는 자동으로 들어가고, 배포 jar 에는 들어 있지 않다.
런타임이 없으면 `<script>` 는 무시되고 경고만 나온다.

**배포/설치**: `./gradlew :script-graal:bundleJar` 가 `script-graal/build/libs/script-graal-<버전>-bundle.jar` 를 만든다
(GraalJS 의존성 + 우리 런타임 + Fabric/NeoForge 모드 정보가 든 모드 jar 하나, 모드 id `better_uiux_script`).
Better UI/UX 와 같이 `mods` 폴더에 넣으면 된다. 스크립트가 필요 없는 모드팩은 이 jar 를 빼면 된다.

## 문서에 연결

```xml
<screen>
  <script src="shop.uijs"/>                 <!-- config/better-uiux/ui/shop.uijs (없으면 기본 제공 리소스) -->
  <slider id="volume" onChange="script:volume"/>
  <button text="Buy" onClick="script:buy"/>
</screen>
```

`onClick`/`onChange`/`onSubmit` 값이 `script:함수이름` 이면 그 함수가 불린다. `<script>` 본문에 코드를 직접 쓸 수도 있다.
에디터의 이벤트 칸은 문서가 불러오는 스크립트의 함수를 `script:이름` 으로 자동 완성한다.

## 함수와 `ui` 객체

```js
function onInit(state) { }                 // 문서가 열린 직후 한 번(선택)
function buy(event, state) {               // event: 누른 요소, state: id 가 있는 모든 요소의 현재 값
  ui.setText('#status', state.name.value + ' 구매');   // event.id, event.tag, event.text, event.value, event.checked
  ui.setVar('accent', '#55FF55FF');
  ui.command('say hi');
}
```

`state` 는 `{ 요소id: {id, tag, text, value, checked} }` 모양의 순수 데이터다.

| 호출 | 설명 |
|---|---|
| `ui.setAttr(selector, name, value)` / `ui.removeAttr(selector, name)` | 속성 설정/삭제 (`src`, `template` 은 불가. `onClick` 류는 `script:` 값만) |
| `ui.setText(selector, text)` | 글자 바꾸기 |
| `ui.addClass` / `removeClass` / `toggleClass(selector, name[, on])` | 클래스 |
| `ui.setStyle(selector, name, value)` | 인라인 스타일 (`null` 이면 삭제) |
| `ui.setVar(name, value)` | CSS 변수 (`var(--name)` 를 쓰는 모든 요소에 반영) |
| `ui.append(selector, xml)` / `ui.remove(selector)` | 요소 추가/삭제 (`<script>`, `<include>`, `<use>` 는 추가 불가) |
| `ui.command(line)` | 마인크래프트 명령어(허용 목록에 있을 때만, 플레이어 본인 권한) |
| `ui.log(...)` / `console.log(...)` | 게임 로그에 남기기 |

`selector` 는 문서 선택자(`#id`, `.class`, `tag`, `a > b`)다. 맞는 요소가 여럿이면 모두에 적용된다(최대 200개).

## mc-viewer (가상 마인크래프트 월드)

`<mc-viewer/>` 는 스크립트가 만든 **가상 월드**를 실제 마인크래프트처럼(블록 모델, 텍스처, 라이팅, 엔티티 모델) 보여 준다. Create 의 Ponder 같은 화면을 만들 수 있다.
`/uiux open mc-viewer` 로 데모를 볼 수 있다.

```xml
<screen>
  <script src="scene.uijs"/>
  <mc-viewer id="view" width="240" height="180"/>
</screen>
```

**뷰어 연결**: 스크립트가 월드를 요소 id 로 뷰어에 붙인다.

```xml
<mc-viewer id="front" width="150" height="130"/>
<mc-viewer id="top"   width="150" height="130"/>
```
```js
var world = mcv.createWorld(9, 6, 9);
world.attach('#front');                       // '#' 는 있어도 없어도 된다. mcv.createWorld(9, 6, 9, '#front') 로 한 번에도 가능
world.attach('top');
world.getCamera('#top').setPitch(80);         // 뷰어를 지정하면 그 뷰어의 카메라 — 같은 월드를 다른 각도로 동시에 볼 수 있다
world.detach('#top');                         // 연결 해제(그 뷰어는 빈 상자가 된다)
```
- **뷰어마다 카메라와 화면 위치(뷰포트)가 따로**다. 드래그/휠도 눌린 뷰어의 카메라만 바꾼다. 월드 하나를 여러 뷰어가, 뷰어 하나는 한 번에 월드 하나를 보여 준다(`attach` 를 다시 부르면 옮겨 붙는다).
- 선택자를 생략하면(`getCamera()`, `project(x,y,z)`, `raycast(sx,sy)`) **월드에 가장 먼저 연결한 뷰어**를 가리킨다.
  뷰어가 붙기 전에 `getCamera()` 로 설정한 값은 월드의 기본 카메라에 담겼다가 뷰어가 이 월드를 처음 보여 줄 때 이어받는다(그래서 `createWorld` 직후의 설정이 그대로 먹는다).
- 문서에 `attach` 가 **하나도 없으면** 가장 먼저 만든 월드를 모든 뷰어가 보여 준다(월드 하나짜리 간단한 문서는 연결 없이 동작).
  `attach` 를 한 번이라도 썼는데 연결 안 된 뷰어가 있으면 그 뷰어는 빈 상자로 보이고 문서 경고가 뜬다(id 를 잘못 썼을 때 알 수 있다).
- id 는 영문/숫자/`_ . : -` 64자 이하, 문서당 뷰어는 최대 32개, 월드는 최대 8개다. id 가 없는 뷰어는 스크립트가 가리킬 수 없다.

월드는 **Java 가 소유**하고 스크립트는 `mcv` 로 조작만 한다(`getBlock` 같은 읽기도 즉시 정확한 값). 월드는 저장되지 않고 서버로 동기화되지 않는다.

```js
function onInit() {
  var world = mcv.createWorld(9, 6, 9, '#view');           // 크기 만큼의 빈(void) 월드(각 축 최대 512, 블록 최대 1,000,000개). '#view' = id 가 view 인 <mc-viewer> 에 연결
  world.fill(0, 0, 0, 8, 0, 8, 'white_concrete');          // 두 모서리(포함)를 채운다
  world.setBlock(3, 1, 3, 'oak_stairs[facing=east,half=bottom]');   // 블록 상태는 문자열, 블록 엔티티 NBT 는 5번째 인자(SNBT 문자열)
  world.setBlocks([[1, 1, 1, 'stone'], [2, 1, 1, 'dirt']]);         // 여러 개를 한 번에: [x, y, z, 블록, nbt?]
  var r = world.loadStructure('demo_house', 0, 0, 0);      // 구조물 파일(.nbt)을 (x,y,z) 에 놓는다 → {size:[x,y,z], blocks, droppedNbt}
  var b = world.getBlock(3, 1, 3);                         // {id, block, nbt}. 비어 있으면 id 가 minecraft:air

  var cow = world.spawnEntity(4.5, 1, 4.5, 'cow');         // 엔티티 소환
  var calf = world.spawnEntity(2.5, 1, 4.5, 'cow', '{Age:-24000}');   // 소환하면서 NBT(SNBT 글자)를 적용한다
  cow.setRotation(135, 0);                                 // 엔티티에서 바로: setPosition(x,y,z), setRotation(yaw,pitch), remove()
  cow.customName = 'Bessie';                               // 필드도 바로: customName, customNameVisible, invisible
  cow.x = 5;                                               // x y z yaw pitch 는 읽고 쓸 수 있다(type, id 는 읽기 전용)
  cow.mergeNbt('{Age:-24000}');                            // 엔티티 NBT 병합(/data merge 와 같다): 새끼 소로. 아래 "엔티티 NBT" 참고
  var nbt = cow.getNbt();                                  // 마지막으로 본 엔티티 NBT(SNBT 글자). 아직 그려지기 전이면 null

  var cam = world.getCamera();                             // 이 월드를 보여 주는 (대표) 뷰어의 카메라
  cam.setYaw(225); cam.setPitch(30);                       // 기본은 등각(225°, 30°)
  cam.setZoom(1.2);                                        // 확대(클수록 가깝다)
  world.setBiome('desert');                                // 잔디·잎 같은 블록의 색조에 쓰이는 바이옴(아래 "바이옴 색조")
  world.setViewArea(0, 0, 0, 8, 5, 8);                     // 이 영역(블록 좌표, 포함) 안의 블록·엔티티만 그리고 맞힌다
  world.setTickRate(20);                                   // 초당 틱(0~100, 기본 20, 0 이면 정지)
}
```

**구조물 파일(`loadStructure`)**: 마인크래프트의 스트럭처 블록이 저장하는 `.nbt` 파일을 그대로 쓴다(압축된 것·안 된 것 모두).
`world.loadStructure('이름', x, y, z)` 는 `config/better-uiux/structures/이름.nbt` 를 먼저, 없으면 기본 제공 리소스(`demo_house`)를 읽어 그 위치(구조물의 가장 작은 모서리)에 놓는다. 하위 폴더는 `'castle/tower'` 처럼 쓴다.
- 구조물이 월드 밖으로 나가면 **아무것도 놓지 않고** 오류가 난다(`try/catch` 로 잡을 수 있다). 이미 있는 블록은 덮어쓰고, 구조물의 빈 칸은 건드리지 않는다.
- 공기·구조물 빈칸(`structure_void`)·구조물 블록·직소 블록은 놓지 않는다. 구조물 안의 **엔티티는 무시**한다. 회전/반전은 지원하지 않는다.
- 블록 엔티티 NBT(상자 내용 등)는 글자(SNBT)로 보관하되 4096자를 넘으면 버리고 `droppedNbt` 에 센다. 파일은 압축 상태 2MB, 푼 뒤 16MB, 각 축 512칸까지.
- 파일 이름은 영문/숫자/`_ . / -` 만 가능하고 `..` 와 절대경로는 거부된다.

**틱과 이벤트**: 월드는 위젯이 화면에 그려지는 동안만 흐른다(안 보이면 멈춘다). 아래 전역 함수를 정의해 두면 불린다.

| 함수 | 언제 |
|---|---|
| `onTick(tick, worldId)` | 월드 틱마다. 스크립트가 바쁘면 그 틱은 건너뛴다 |
| `onBlockHover(e)` | 마우스 아래 블록이 바뀔 때. 블록이 없으면 `e.block == null` |
| `onBlockClick(e)` | 드래그 없이(4px 이내) 눌렀다 뗐을 때 |
| `onEntityHover(e)` | 마우스 아래 엔티티가 바뀔 때. 엔티티가 없으면 `e.entity == null` |
| `onEntityClick(e)` | 드래그 없이 엔티티를 눌렀다 뗐을 때 |

블록 이벤트 `e = {world, viewer, kind:'block', x, y, z, face, block, id, button}`, 엔티티 이벤트 `e = {world, viewer, kind:'entity', entity(번호), type, x, y, z, face, button}`(`viewer` 는 이벤트가 난 뷰어의 id, id 없는 뷰어면 `null`)(`x y z` 는 맞은 지점이 있는 칸). 엔티티가 블록보다 가까우면 엔티티 이벤트가 오고 그 자리의 블록 이벤트는 "블록 없음"이다. `face` 는 `up down north south east west`, `button` 은 0=좌 1=가운데 2=우(호버는 -1). 빈 곳을 눌러도 `onBlockClick` 은 불리며 `e.block == null` 이다.

**엔티티 NBT**: `world.spawnEntity(x, y, z, type, nbt)` 의 `nbt` 와 `entity.mergeNbt('{...}')` 는 요청한 NBT 를 진짜 엔티티에 **병합**한다(`/data merge entity` 와 같다: 현재 NBT 에 덮어쓰고 다시 불러온다). 새끼로(`Age`), 이름(`CustomName`), 색(`Color`, `variant`) 같은 **엔티티 종류별 NBT** 를 바꿀 수 있다.
- 소환할 때 준 NBT 는 첫 프레임에 적용된다(올바르지 않으면 엔티티를 만들지 않고 오류를 던진다). 적용은 렌더 스레드에서 이뤄지고, 엔티티를 만들 수 없으면(알 수 없는 종류 등) 적용되지 않는다. NBT 가 올바르지 않으면 로그에 경고하고 건너뛴다.
- `entity.getNbt()` 는 **마지막으로 본 값**을 돌려준다(처음 그려진 직후와 병합할 때마다 갱신). 그려지기 전에는 `null`. 클라이언트 쪽 값이라 서버와 다를 수 있다(예: 새끼 소의 `Age` 는 `-24000` 이 아니라 `-1` 로 나온다).
- 위치와 회전은 `setPosition`/`setRotation` 이 매 프레임 이긴다(NBT 의 `Pos`/`Rotation` 은 덮어써진다). 요청은 한 번에 16개까지 밀릴 수 있고 글자는 4096자 이하의 `{...}` 여야 한다.
- 이름(`customName`)이 있고 보이게 설정된(`customNameVisible`, 이름을 주면 기본 true) 엔티티는 머리 위에 이름표가 뜬다. 이름표는 항상 화면을 향한다.

**화면 좌표 변환**(말풍선·하이라이트를 uiml 요소로 얹을 때): `world.project(x, y, z[, '#뷰어'])` → `{x, y, depth}`(uiml 요소의 `x`/`y` 와 같은 GUI 좌표, 뷰어를 생략하면 대표 뷰어 기준),
`world.raycast(screenX, screenY[, '#뷰어'])` → 가장 가까운 블록 `{kind:'block', x, y, z, face, block, id}` 또는 엔티티 `{kind:'entity', entity, type, x, y, z, face}`, 없으면 `null`. 그 뷰어가 한 번도 그려지지 않았거나 뷰어가 없다면 둘 다 `null` 이다.

**조명**: `<mc-viewer light="3d|flat|entity"/>`. 한 번의 렌더에는 조명 하나만 쓸 수 있어 블록과 엔티티가 같은 조명을 나눠 쓴다.
`3d`(기본)는 블록 면마다 밝기 차이가 뚜렷해 입체감이 좋고, `flat` 은 전체가 더 밝고 평평해서(엔티티가 약 10% 밝아진다) 엔티티가 많은 장면에 맞고, `entity` 는 바닐라가 인벤토리에서 엔티티를 그릴 때의 조명이다.
(소가 어두워 보이는 것은 대부분 소의 기본 텍스처가 검정/갈색이기 때문이다.)

**바이옴 색조**: 잔디, 잎, 고사리, 덩굴 같은 **틴트가 있는 블록**의 색은 바이옴에서 나온다. 기본(바이옴을 정하지 않음)은 바닐라의 기본 초록이고, 바이옴을 정하면 그 바이옴의 색이 된다.

```js
world.setBiome('desert');                          // 월드 전체(네임스페이스는 생략 가능: minecraft:desert). null 이면 해제(기본 색)
world.fillBiome(0, 0, 0, 3, 1, 3, 'swamp');        // 영역(양 끝 포함)만. 겹치면 나중에 정한 것이 이기고, 영역은 최대 64개
world.getBiome(1, 1, 1);                           // 그 칸의 바이옴 id 또는 null
```
- 색은 바닐라 틴트 소스를 그대로 써서 바이옴별 잔디 색, 늪·어두운 숲의 색 변형, 모드가 추가한 틴트도 따라간다. 알 수 없는 바이옴 id 는 로그에 경고하고 기본 색으로 그린다.
- 바이옴 사이를 **섞지(블렌딩) 않아** 영역 경계에서 색이 또렷하게 바뀐다. 물은 바이옴의 물 색조로 칠해진다(바이옴을 안 정하면 평원의 기본 물색).
- 바이옴 목록(데미지 종류 같은 데이터팩 레지스트리)은 가상 레벨이 준비되면(약 0.2초) 적용된다. 그전 프레임은 기본 색이다.

**카메라(정사영 / 원근)**: 기본은 Ponder 같은 **정사영**(등각)이다. `cam.setProjection('perspective')` 로 **원근 투영**으로 바꿀 수 있다(`'ortho'` 로 되돌림).

```js
var cam = world.getCamera();
cam.setProjection('perspective');
cam.setFov(60);                // 세로 시야각(도, 10~130, 기본 70) — 원근에서만 쓰인다
cam.setYaw(200); cam.setPitch(35);
cam.setZoom(1.5);              // 원근에서는 눈이 중심에 1.5배 가까워진다
cam.setPosition(2.5, 4, -6);   // 눈 위치를 직접 정한다(1인칭): 이때 yaw/pitch 는 "보는 방향"이다
```
- **궤도 모드**(기본, `setPosition` 을 안 부름): 눈이 월드(또는 `setViewArea` 영역)의 중심을 둘러싼 구가 화면에 꼭 들어오는 거리에 놓이고 yaw/pitch 만큼 그 둘레를 돈다. 드래그는 궤도를 돌리고 휠은 거리를 줄인다.
- **1인칭 모드**(`setPosition` 을 부름): 눈이 그 좌표에 고정되고 yaw/pitch 로 방향을 돌린다(yaw 0, pitch 0 = +z 를 봄). 정사영에서는 `setPosition` 이 무시된다.
- `project(x, y, z)` 는 원근에서도 같은 GUI 좌표를 돌려주고(깊이는 눈에서 앞쪽으로의 거리), **카메라 뒤의 점은 `null`** 이다. `raycast`, 호버/클릭, 엔티티 맞히기도 원근 광선(눈에서 화면 점을 지나는 선)으로 동작한다.
- 이름표는 두 투영 모두에서 화면을 향한다.

**반투명 블록**(색유리, 얼음, 슬라임 블록 ...)은 앞뒤로 겹쳐도 가까운 쪽 색이 우세하게 알아서 섞인다(정사영·원근 모두). 스크립트가 신경 쓸 것은 없다.

**알아둘 점**
- 엔티티와 **블록 엔티티**(상자·엔더상자·셜커 상자·침대·표지판·배너·머리 등 전용 렌더러가 그리는 블록)는 **월드에 접속하지 않은 타이틀 화면에서도** 그려진다. 접속 중이면 진짜 클라이언트 레벨로, 아니면 **가상 레벨**(블록도 엔티티도 없는 빈 세계)로 만든다.
  가상 레벨의 레지스트리(소 변종, 데미지 종류 ...)는 바닐라 데이터팩에서 **처음 필요할 때 백그라운드로 한 번** 불러온다(약 0.2~2초, 그동안 그 프레임의 엔티티만 건너뛰고 블록은 바로 보인다).
  엔티티는 어느 쪽 레벨에도 추가되지 않아 게임에 영향이 없고, 진짜 게임의 레지스트리/태그는 읽기만 한다. 접속/종료로 레벨이 바뀌면 엔티티는 새 레벨로 다시 만들어진다.
- 블록 엔티티에 `setBlock` 의 5번째 인자(SNBT)로 데이터를 줄 수 있다(예: 표지판 글자 `'{front_text:{messages:["Hello","","",""]}}'`). 읽지 못하면 로그에 경고하고 데이터 없이 그린다.
- **블록 엔티티 동작**: 월드 틱이 흐르는 동안 바닐라의 클라이언트 틱이 그대로 돈다(상자 뚜껑, 셜커 상자 열림, 종 흔들림, 마법 부여대의 책 ...).
  스크립트가 신호를 줄 수 있다:
  - `world.setOpen(x, y, z, true|false)` — 상자·함정 상자·엔더상자의 뚜껑, 셜커 상자를 열고 닫는다(인자를 생략하면 열기).
  - `world.ringBell(x, y, z[, dir])` — 종을 울린다(`dir` 은 `down up north south west east`, 기본 `north`. 종이 흔들리는 방향).
  - `world.blockEvent(x, y, z, id, param)` — 바닐라의 블록 이벤트를 그대로 보내는 낮은 수준 API(`setOpen` = `id 1`, `param 1/0`, `ringBell` = `id 1`, `param 방향 번호`).
  블록이 없는 곳에는 보낼 수 없고(오류), 블록이 다른 블록으로 바뀌면 이전 이벤트는 사라진다. 블록 엔티티가 다시 만들어져도 최근 이벤트를 순서대로 다시 받는다(블록마다 최근 32개).
- **격리**: 블록 엔티티와 엔티티는 항상 **가상 레벨**(블록도 엔티티도 없는 빈 세계)에서 만들고 돌린다. 바닐라 틱/이벤트가 이웃 갱신·충돌 검사·소리를 불러도 그 빈 레벨에서 끝나서 진짜 월드에는 아무 영향이 없다.
  틱이나 이벤트가 예외를 던지는 블록 엔티티는 경고를 남기고 그 블록의 동작만 멈춘다(그리기는 계속).
- **소리**: 종, 상자, 엔더상자, 셜커 상자의 신호(`ringBell`, `setOpen`)는 바닐라와 같은 소리를 **한 번만** 낸다(종 `block.bell.use`, 상자류 열기/닫기). 소리는 위치 없이(듣는 사람 기준, 거리 감쇠 없음) 블록 소리 볼륨으로 나온다.
  틱 중에 블록 엔티티가 내는 소리(비콘 등)도 같은 방식으로 나온다. `world.setMuted(true)` 로 그 월드의 소리를 끈다(`false` 로 다시 켬, 기본은 켜짐). 뷰어가 안 보이는 동안 쌓인 옛 신호(2초 넘은 것)의 소리는 내지 않는다.
- **월드를 읽는 블록 엔티티**: 가상 레벨이 뷰어 월드의 블록과 지면 높이를 그대로 답한다. 그래서 **비콘**은 아래에 철/금/다이아몬드/에메랄드 블록 피라미드가 있으면 빔을 쏘고(피라미드 없이는 안 쏜다, 위에 불투명 블록이 있으면 막힌다),
  **스포너**는 안의 몹을 돌려 보여 준다(`setBlock(x,y,z,'spawner','{SpawnData:{entity:{id:"minecraft:zombie"}}}')`). 엔드 게이트웨이 빔, 엔드 포탈, 책 있는 책장, 양조대, 모닥불, 주크박스, 장식 항아리, 머리, 배너, 시련 스포너, 금고도 그려진다(스크린샷으로 확인).
  전도체는 물과 프리즈머린 틀을 읽는데 물 3x3x3 안에 두고 프리즈머린 틀을 16개 이상 두면 활성 상태로 틱이 돈다(화면에서는 몇 픽셀 크기라 눈에 띄는 차이는 작다).
- 레드스톤·블록 틱 같은 시뮬레이션은 없다(유체 흐름은 `setFluidFlow`, 엔티티는 `ai`/`pathTo` 로 켤 수 있다). 그 밖의 움직임은 `onTick` 에서 스크립트가 직접 지시한다.
- **성능**: 그릴 목록은 블록·보기 영역·바이옴이 바뀔 때만 다시 만들고, 이웃에 가려진 면은 그리지 않는다(속이 찬 덩어리는 겉면만). 매 틱 블록을 바꾸는 큰 월드는 그때마다 목록을 다시 만든다.
- `raycast` 는 블록 칸 전체를 맞는 것으로 본다(계단도 한 칸). 엔티티는 **실제로 그려진 엔티티의 충돌 상자**로 맞힌다(아직 그려지지 않은 엔티티는 맞지 않는다).
- 에디터 안에서는 스크립트가 실행되지 않으므로 `mc-viewer` 는 빈 상자로 보인다.
- 스크립트는 **전용 스레드**에서 돌고 문서 변경은 다음 프레임에 반영된다(한 프레임 늦게 바뀔 수 있다).
- 오류(범위 밖 좌표, 알 수 없는 블록 형식 등)는 JS 예외로 던져지니 `try/catch` 로 잡을 수 있다.

## 한계와 보안

> **안내문(모드 설명/README 에 그대로 쓰세요)**: 스크립트는 샌드박스 안에서 실행되어 파일·네트워크·게임 내부에 접근할 수 없지만,
> JavaScript 런타임(GraalVM Community)이 **메모리 사용량 상한을 지원하지 않습니다.** 악의적으로 만든 스크립트가 메모리를 많이 쓸 수 있으므로,
> 스크립트는 **신뢰할 수 있는 UI 팩에서만** 켜세요(기본값은 꺼짐).

시작 속도: 런타임은 처음 켜는 데 1~2초 걸려서 **백그라운드에서 준비**한다. 화면은 바로 뜨고, 준비되는 동안 누른 스크립트 버튼은 "준비 중" 경고만 낸다.


- **샌드박스**: 자바 클래스/객체, 파일, 네트워크, 프로세스, 스레드, 환경 변수에 접근할 수 없다.
- **상한**: 호출 한 번에 문장 500,000개 / 300ms(`<mc-viewer>` 문서는 위 설정값), 문자열 길이 1,000,000, 요청 64개, 명령 8개(초당 20개), 한 줄 256자.
  초과하면 그 호출만 거부/중단되고 경고가 잠깐 표시된다(스크립트 상태는 초기화될 수 있다).
- **메모리**: GraalVM Community 는 힙 상한을 지원하지 않는다. 악의적인 스크립트가 메모리를 많이 쓸 수 있으므로 **신뢰할 수 없는 UI 에는 켜지 마세요.**
- 명령은 **기본 거부**다. 서버/모드팩이 허용 목록을 명시해야 한다.
- 에디터 안에서는 스크립트가 실행되지 않는다(문서 구조만 편집).

## 엔티티 이동 모션

엔티티는 월드 틱 시계(`setTickRate`)에 맞춰 움직이고, 틱 사이는 보간돼 부드럽다. 걷는 애니메이션(다리·팔)도 이동 속도에 맞춰 자동으로 돈다.

```js
cow.moveTo(8, 1, 3, 40);        // 40틱에 걸쳐 일정한 속도로 이동(0 이하면 순간이동)
cow.walkTo(8, 1, 3, 2);         // 초당 2블록 속도로 걷기(틱 속도 기준으로 틱 수를 계산)
cow.setVelocity(0.1, 0, 0);     // 틱당 이동량. stop() 전까지 계속 간다(최대 틱당 8블록)
cow.stop();                     // 이동 계획·속도를 지운다
cow.lookAt(x, y, z);            // 머리(와 pitch)만 그쪽으로. setRotation 을 부르면 머리가 다시 몸을 따른다
cow.moving                      // 이동 중이면 true (onTick 에서 도착 여부를 확인할 때)
cow.faceMovement = false;       // 기본은 이동 방향으로 몸을 돌린다(틱당 최대 40°). 끄면 몸 방향 유지
cow.pose = 'sleeping';          // 포즈 필드(standing/crouching/sleeping/swimming 등)
```

- 새 `moveTo`/`walkTo`/`setVelocity` 는 이전 이동을 대체한다. `setPosition` 은 순간이동이고 진행 중인 `moveTo` 는 새 위치에서 목표로 이어 간다.
- 위젯이 안 보이는 동안은 시계가 멈춘다. 스스로 길을 찾거나 돌아다니게 하려면 아래 "길찾기와 AI" 를 쓴다.

### 물리(중력·충돌)

`entity.physics = true` 로 켠다(기본은 꺼짐: 켜지 않으면 공중에 그대로 떠 있다).

```js
var cow = w.spawnEntity(2.5, 6, 1.5, 'cow');
cow.physics = true;             // 바닥(블록)까지 떨어져 선다
cow.walkTo(8, 1, 3, 2);         // 가로로만 이동한다(목표의 높이는 무시). 벽에 막히고 0.6 이하 단차(반블록·계단)는 올라간다
cow.jump();                     // 땅에 서 있을 때만
cow.onGround                    // 땅에 서 있으면 true
```

- 충돌 모양은 바닐라 블록의 것을 쓴다(계단·반블록·울타리 높이 등). 물·용암·꽃처럼 모양이 없는 블록은 통과한다.
- **물·용암 안**에서는 천천히 가라앉고(물: 속도 ×0.8, 약한 중력 / 용암: ×0.5), 0.4 블록 넘게 잠기면 바닐라 동물처럼 **떠오른다**.
  `entity.swim = false` 로 끄면 바닥까지 가라앉는다. `entity.inFluid` 로 유체 안인지 읽는다. 유체 안에서는 `jump()` 도 된다.
- 엔티티의 충돌 상자 크기는 바닐라 값이다(소 0.9×1.4 등, 화면에 처음 그려지기 전에는 0.6×1.8로 어림).
- `setVelocity` 는 가로 성분만 쓰고 세로는 중력이 정한다. 월드 바닥(y=-64) 아래로는 떨어지지 않는다. 밀기·넉백·엔티티끼리 충돌은 없다.

### 길찾기와 AI

```js
var cow = w.spawnEntity(1.5, 1, 2.5, 'cow');
if (cow.pathTo(9.5, 2, 2.5, 4)) { ... }   // (x,y,z) 칸까지 길을 찾아 초당 4블록으로 걸어간다(속도 생략 시 1.4). 길이 없으면 false
cow.navigating                  // 길을 따라가는 중이면 true
cow.stop();                     // 가던 길을 버린다

var pig = w.spawnEntity(5.5, 1, 5.5, 'pig');
pig.ai = true;                  // 어슬렁거리기: 가끔 주변의 설 수 있는 칸으로 걸어가고, 서 있는 동안 고개를 돌린다
pig.aiRange = 8;                // 집(ai 를 켠 자리)에서 이 거리 밖으로는 안 나간다(기본 16, 최대 32)
pig.aiSpeed = 1.4;              // 걷는 속도(블록/초, 기본 1.4)
pig.aiSeed = 7;                 // 주면 늘 같은 행동을 한다(ai 를 켜기 전에 준다). 안 주면 매번 다르다
```

- `pathTo` 와 `ai` 는 **물리를 자동으로 켠다**(걷고, 떨어지고, 막힌다). 길은 블록 격자 위에서 찾는다: 한 칸 높이는 뛰어오르고(반블록·계단은 그냥 오른다),
  세 칸까지 내려가고, 물·용암과 낭떠러지, `setViewArea` 밖은 피한다. 가로 32블록 안에서만 찾는다.
- 길을 따라가다 40틱 동안 나아가지 못하면(몸이 너무 큰 틈, 그사이 바뀐 지형) 그 길을 버린다. `ai` 인 엔티티는 나중에 다른 곳을 다시 고른다.
- 바닐라의 Goal/길찾기는 **쓰지 않는다**: 바닐라 몹 AI 는 서버 월드(`ServerLevel`)가 있어야만 돌아서 클라이언트의 가상 월드에서는 실행할 수 없다.
  그래서 공격·번식·먹이 따라가기 같은 종류별 행동은 없고, 모든 엔티티가 같은 "걷기 + 어슬렁거리기" 를 한다. 그 이상은 `onTick` 에서 `pathTo` 로 지시한다.
- 한 틱에 새로 찾는 길은 월드당 8개까지다(엔티티가 많으면 나머지는 다음 틱에 고른다).

## 유체(물·용암)

`setBlock(x,y,z,'water')`, `'lava'` 와 `waterlogged=true` 블록, 부분 수위(`water[level=3]`)는 바닐라 유체 렌더러로 그려진다.
물은 반투명, 용암은 불투명이며 가상 월드에는 조명 엔진이 없어 항상 최대 밝기로 그린다.

**흐름**은 기본으로 꺼져 있다(놓은 그대로 멈춰 있다). `world.setFluidFlow(true)` 로 켜면 바닐라 규칙대로 흐른다(`false` 로 그 상태에서 멈춤):

```js
w.setBlock(5, 3, 5, 'water');   // 원천
w.setFluidFlow(true);           // 아래로 떨어지고, 바닥에서 7칸까지 퍼진다(용암은 3칸)
```

- 물은 5틱, 용암은 30틱마다 한 칸씩 진행한다(월드 틱 속도 기준). 한 칸 갈 때마다 물은 1, 용암은 2 단계씩 얕아진다(`water[level=1..7]`, 떨어지는 물은 `level=8`).
- 가까운 낮은 곳(구멍) 쪽으로 흐르고, 원천을 없애면 흐르던 물이 빠진다. 물 원천 둘 사이의 칸은 원천이 된다(무한 물).
- 용암이 물과 닿으면 원천은 흑요석, 흐르는 용암은 조약돌, 물 위로 떨어진 용암은 돌이 된다.
- 유체는 공기와 **충돌 상자가 없는 블록**(꽃·횃불 등)을 밀어내고 들어간다. 월드 밖으로는 나가지 않는다(가장자리는 벽).
- 한계: 물에 잠긴(`waterlogged`) 블록에서는 물이 흘러나오지 않는다. 표지판처럼 바닐라에서는 물을 막는 "충돌 없는 블록"도 쓸려 나간다. 한 틱에 4096칸까지만 진행한다.

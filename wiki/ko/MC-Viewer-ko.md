[English](MC-Viewer) · **한국어**

# mc-viewer

![mc-viewer 안의 작은 장면](images/MC-Viewer-scene.png)

`<mc-viewer>` 는 스크립트가 만든 **가상 월드**를 실제 마인크래프트처럼(블록 모델, 텍스처, 라이팅, 엔티티 모델) 보여 준다.
Create 의 Ponder 같은 설명 화면, 전시, 작은 장면이나 미니 게임을 만들 수 있다. `/uiux open mc-viewer` 로 데모를 볼 수 있다.

스크립트가 켜져 있어야 한다([스크립트](Scripting-ko)). 월드는 화면의 것이다. 저장되지 않고, 서버로 동기화되지 않으며, 진짜 게임 월드에 영향을 주지 않는다.

## 가상 월드

```xml
<screen>
  <script src="scene.uijs"/>
  <mc-viewer id="view" width="240" height="180"/>
</screen>
```

```js
function onInit() {
  var world = mcv.createWorld(9, 6, 9, '#view');     // 이 크기의 빈 월드를 만들어 <mc-viewer id="view"> 에 연결
  world.fill(0, 0, 0, 8, 0, 8, 'white_concrete');    // 두 모서리 포함
  world.setBlock(3, 1, 3, 'oak_stairs[facing=east,half=bottom]');
  world.setBlocks([[1, 1, 1, 'stone'], [2, 1, 1, 'dirt']]);   // [x, y, z, 블록, nbt?] …
  var b = world.getBlock(3, 1, 3);                   // {id, block, nbt}. 빈 칸은 id 가 minecraft:air

  var cam = world.getCamera();
  cam.setYaw(225); cam.setPitch(30);                 // 기본 등각 각도
  cam.setZoom(1.2);                                  // 클수록 가깝다
  world.setTickRate(20);                             // 초당 틱(0~100, 기본 20, 0 이면 정지)
}
```

월드는 Java 쪽에 있고 `mcv` 는 명령만 보낸다. `getBlock` 같은 읽기도 바로 정확한 값이 나온다.
오류(월드 밖 좌표, 알 수 없는 블록 …)는 JS 예외로 던져지니 `try/catch` 로 잡는다.

| 월드 메서드 | 하는 일 |
|---|---|
| `mcv.createWorld(x, y, z[, 뷰어])` | 빈 월드를 만든다. 각 축 512까지, 블록 1,000,000개까지, 문서당 월드 8개까지 |
| `setBlock(x, y, z, 블록[, nbt])` | 블록 상태는 글자(`'stone'`, `'oak_stairs[facing=east]'`, 네임스페이스 생략 가능). `nbt` 는 블록 엔티티 데이터(SNBT). 예: 표지판 글자 `'{front_text:{messages:["Hello","","",""]}}'` |
| `fill(x1, y1, z1, x2, y2, z2, 블록[, nbt])` | 상자 영역을 채운다(모서리 포함). 바꾼 칸 수를 돌려준다 |
| `setBlocks(목록)` | 여러 블록을 한 번에 |
| `getBlock(x, y, z)` | `{id, block, nbt}` |
| `loadStructure(이름, x, y, z)` | 구조물 파일을 놓는다([아래](#구조물-파일)) |
| `size()` / `id` | `[x, y, z]` / 월드 번호 |
| `setViewArea(x1, y1, z1, x2, y2, z2)` / `clearViewArea()` | 이 영역 안의 블록·엔티티만 그리고 맞힌다 |
| `setTickRate(n)` | 초당 틱. 월드는 뷰어가 화면에 그려지는 동안만 흐른다 |
| `setBiome(id)` / `fillBiome(x1, y1, z1, x2, y2, z2, id)` / `getBiome(x, y, z)` | 바이옴 색조([아래](#바이옴-색조)) |
| `setMuted(bool)` | 이 월드의 소리를 끈다 |

### 뷰어

스크립트가 요소 id 로 월드를 뷰어에 붙인다.

```xml
<screen>
  <script src="scene.uijs"/>
  <row gap="4">
    <mc-viewer id="front" width="150" height="130"/>
    <mc-viewer id="top" width="150" height="130"/>
  </row>
</screen>
```

```js
var world = mcv.createWorld(9, 6, 9);
world.attach('#front');                     // '#' 는 있어도 없어도 된다
world.attach('top');
world.getCamera('#top').setPitch(80);       // 뷰어마다 카메라가 따로: 같은 월드를 두 각도로
world.detach('#top');                       // 그 뷰어는 빈 상자가 된다
```

- **뷰어마다 카메라와 화면 영역이 따로**다. 드래그와 휠은 마우스 아래 뷰어의 카메라만 바꾼다.
  월드 하나를 여러 뷰어가 보여 줄 수 있고, 뷰어 하나는 한 번에 월드 하나를 보여 준다(`attach` 를 다시 부르면 옮겨 붙는다).
- 뷰어를 주지 않으면 `getCamera()`, `project()`, `raycast()`, `pick()`, `ray()` 는 **월드에 가장 먼저 연결한 뷰어**를 쓴다.
  뷰어를 붙이기 전에 정한 카메라 값은 담아 두었다가 첫 뷰어가 이어받는다.
- 문서에서 `attach` 를 한 번도 부르지 않으면 모든 뷰어가 가장 먼저 만든 월드를 보여 준다(월드 하나짜리 화면은 연결이 필요 없다).
  `attach` 를 쓴 문서에서 연결되지 않은 뷰어는 빈 상자로 보이고 문서 경고가 뜬다(id 를 잘못 썼을 때 알 수 있다).
- id 는 영문/숫자/`_ . : -` 로 64자까지다. 문서당 뷰어는 32개까지이고, id 없는 뷰어는 스크립트가 가리킬 수 없다.
- 요소의 `light="3d|flat|entity"` 로 기본 조명을 고른다([조명](#조명)).
- [인게임 에디터](In-Game-Editor-ko)의 편집 캔버스에서는 스크립트가 돌지 않아 뷰어가 빈 상자로 보인다.

### 구조물 파일

`world.loadStructure('이름', x, y, z)` 는 스트럭처 블록이 저장하는 `.nbt` 파일(압축된 것·안 된 것 모두)을 가장 작은 모서리가 `(x, y, z)` 에 오도록 놓고
`{size: [x, y, z], blocks, droppedNbt}` 를 돌려준다.

- **UI 팩 안의 화면**이면 팩을 먼저 찾고, 이름은 팩의 다른 참조와 같은 규칙으로 푼다([UI 팩](UI-Packs-ko#팩-안-경로)):
  `'hut'`(화면 파일 옆), `'../structures/house'`, `'/structures/house'`(팩 루트), `'packs:common/structures/tower'`(자기 팩이거나 `dependencies` 에 적은 팩).
  `.nbt` 는 생략할 수 있다.
- 팩에 없는 단순한 이름(`/`, `..`, `:` 없음)은 `config/better-uiux/structures/<이름>.nbt`, 그다음 기본 제공 구조물(`demo_house`)에서 찾는다.
  하위 폴더는 `'castle/tower'` 처럼 쓴다. 이름은 영문/숫자/`_ . / -` 만 되고 `..` 와 절대 경로는 거부되며, 팩 밖으로 나가는 경로는 "찾을 수 없음" 오류가 된다.
- 구조물이 월드 밖으로 나가면 **아무것도 놓지 않고** 오류를 던진다. 있던 블록은 덮어쓰고, 구조물의 빈 칸은 건드리지 않는다.
- 공기, `structure_void`, 구조물 블록, 직소 블록은 놓지 않는다. 구조물 안의 **엔티티는 무시**하고, 회전·반전은 지원하지 않는다.
- 블록 엔티티 데이터는 SNBT 로 4,096자까지 보관하고, 더 길면 버리고 `droppedNbt` 에 센다. 파일은 압축 상태 2MB, 푼 뒤 16MB, 각 축 512칸까지다.
- 서버가 보내는 팩에는 `.nbt` 가 실리지 않는다.

### 바이옴 색조

틴트가 있는 블록(잔디, 잎, 고사리, 덩굴)과 물의 색은 바이옴에서 나온다. 바이옴을 정하지 않으면 바닐라의 기본 초록(물은 평원 색)이다.

```js
world.setBiome('desert');                      // 월드 전체(네임스페이스 생략 가능). null 이면 기본으로
world.fillBiome(0, 0, 0, 3, 1, 3, 'swamp');    // 영역만. 나중에 정한 것이 이기고, 64개까지
world.getBiome(1, 1, 1);                       // 바이옴 id 또는 null
```

- 색은 바닐라의 틴트 소스를 그대로 써서 바이옴별 잔디 색, 늪·어두운 숲의 변형, 모드가 더한 틴트도 따라간다. 알 수 없는 바이옴 id 는 로그에 경고하고 기본 색으로 그린다.
- 바이옴 사이를 **섞지 않아** 영역 경계에서 색이 또렷하게 바뀐다.
- 바이옴은 가상 레벨이 준비되면(약 0.2초) 적용된다. 그전 프레임은 기본 색이다.

## 카메라

기본은 Ponder 같은 **정사영**(등각)이다. `cam.setProjection('perspective')` 로 원근 투영으로 바꾼다(`'ortho'` 로 되돌린다).

```js
var cam = world.getCamera();          // 또는 getCamera('#뷰어')
cam.setProjection('perspective');
cam.setFov(60);                       // 세로 시야각(10~130, 기본 70), 원근에서만
cam.setYaw(200); cam.setPitch(35);
cam.setZoom(1.5);                     // 원근에서는 눈이 1.5배 가까워진다
cam.setPosition(2.5, 4, -6);          // 눈 위치를 고정(1인칭): yaw/pitch 는 보는 방향이 된다
cam.get();                            // {yaw, pitch, x, y, z, zoom, fov, projection, controls, wheelZoom}
```

- **궤도 모드**(기본, `setPosition` 을 안 부름): 눈이 월드(또는 보기 영역)를 둘러싼 구가 화면에 꼭 들어오는 거리에 놓이고 yaw/pitch 만큼 그 둘레를 돈다.
  드래그는 궤도를 돌리고 휠은 확대한다. pitch 는 ±90°, zoom 은 0.05~64 로 맞춰진다.
- **1인칭 모드**(`setPosition` 을 부른 뒤): 눈이 그 점에 고정되고 yaw/pitch 로 방향을 돌린다(yaw 0, pitch 0 = +z 를 봄). 정사영에서는 `setPosition` 이 무시된다.
- `project()` 는 원근에서도 같은 GUI 좌표를 돌려주고(`depth` 는 눈 앞쪽으로의 거리), **카메라 뒤의 점은 `null`** 이다. `raycast`, 호버·클릭, 엔티티 맞히기도 원근 광선으로 동작한다.
- **조작**: `cam.setControls('orbit')`(기본: 언제나 회전), `'background'`(빈 곳에서 시작한 드래그만 회전), `'none'`.
  `cam.setWheelZoom(false)` 로 휠 확대를 끄면 스크립트만 `wheel` 이벤트를 받는다. (스크립트는 다른 스레드에서 돌아 카메라 동작을 `preventDefault` 할 수 없다.)
- 반투명 블록(색유리, 얼음, 슬라임 블록)은 어느 각도에서도 알맞게 섞이고, 이름표는 언제나 화면을 향한다.

## 이벤트와 맞히기

월드, 엔티티, `mcv` 가 이벤트 대상이다.

```js
target.addEventListener(name, fn)     // 줄여서 target.on(name, fn)
target.removeEventListener(name, fn)  // 줄여서 target.off(name, fn)
target.once(name, fn)                 // 한 번만
target.removeAllEventListeners(name)  // 그 이름의 리스너 전부(이름을 빼면 그 대상의 리스너 전부)
```

```js
var w = mcv.createWorld(9, 3, 9, '#view');
var cow = w.spawnEntity(2.5, 1, 2.5, 'cow');

w.on('tick', function (e) { /* e.tick, e.world */ });
w.on('blockclick', function (e) { if (e.block) w.setBlock(e.x, e.y + 1, e.z, 'oak_planks'); });
cow.on('click', function (e) { cow.jump(); });             // 이 소를 눌렀을 때만
```

| 이벤트 | 언제 |
|---|---|
| `tick` | 월드 틱마다(`e.tick`, `e.world`). 스크립트가 바쁘면 그 틱은 건너뛴다 |
| `blockhover` | 마우스 아래 블록이 바뀔 때(없으면 `e.block == null`) |
| `blockclick` | 드래그 없이(4px 이내) 눌렀다 뗐을 때. 빈 곳을 눌러도 `e.block == null` 로 온다 |
| `entityhover` / `entityclick` | 엔티티에 대해 같은 것(없으면 `e.entity == null`) |
| `pointerdown` `pointermove` `pointerup` `pointerenter` `pointerleave` `wheel` | 포인터 이벤트([아래](#포인터-이벤트)) |

- **전달 순서**: 엔티티를 맞힌 이벤트는 **엔티티 → 월드 → `mcv`** 순서로 간다. `e.stopPropagation()` 은 거기서 멈추고, `e.stopImmediatePropagation()` 은
  같은 대상의 남은 리스너도 건너뛴다. `e.target` 은 맞은 엔티티(없으면 월드), `e.currentTarget` 과 `this` 는 리스너를 건 대상이다.
- 엔티티의 이벤트 이름은 DOM 요소처럼 짧다: `click`, `pointerdown/move/up`, `wheel`(그 엔티티 위에서), `pointerenter`/`pointerleave`(마우스가 그 엔티티에 들어오고 나갈 때).
  `remove()` 하면 그 엔티티의 리스너도 지워진다.
- 이름은 대소문자를 가리지 않고, 같은 함수는 한 번만 걸리며, 대상·이름마다 256개까지 걸 수 있다. 리스너 하나가 예외를 던져도 나머지는 불리고, 예외는 뒤에 보고된다.
- 블록 이벤트는 `{type, world, viewer, kind: 'block', x, y, z, face, block, id, button}`, 엔티티 이벤트는 `{type, world, viewer, kind: 'entity', entity, type, x, y, z, face, button}` 이다
  (`entity` 는 엔티티 번호, `viewer` 는 뷰어 id 또는 `null`). `face` 는 `up down north south east west`, `button` 은 0 왼쪽, 1 가운데, 2 오른쪽, 호버는 -1 이다.
  엔티티가 블록보다 가까우면 엔티티 이벤트가 오고, 그 자리의 블록 이벤트는 "블록 없음"이 된다.
- **예전 방식**: 전역 함수 `onTick(tick, worldId)`, `onBlockHover(e)`, `onBlockClick(e)`, `onEntityHover(e)`, `onEntityClick(e)`, `onPointerDown/Move/Up/Enter/Leave(e)`, `onWheel(e)` 도
  정의해 두면 계속 불린다(리스너보다 먼저). 새 스크립트는 리스너를 쓴다.

### 포인터 이벤트

브라우저의 PointerEvent 와 같은 이름·필드다. 드래그, 누르고 있기, 휠을 직접 다룰 때 쓴다.

| 이벤트 | 언제 |
|---|---|
| `pointerdown` | 뷰어 위에서 버튼을 눌렀을 때 |
| `pointermove` | 포인터가 움직였을 때(프레임당 한 번). **누른 채로는 뷰어 밖에서도 계속 온다**(포인터 캡처) |
| `pointerup` | 버튼을 뗐을 때(뷰어 밖에서 떼도 온다) |
| `pointerenter`, `pointerleave` | 포인터가 뷰어에 들어오고 나갈 때(엔티티에 걸면 그 엔티티) |
| `wheel` | 휠을 굴렸을 때. 아래로 굴리면 `e.deltaY` 가 양수(한 칸 100), `deltaMode` 는 0 |

```js
e.button                  // 바뀐 버튼: 0 왼쪽, 1 가운데, 2 오른쪽 (move/enter/leave/wheel 은 -1)
e.buttons                 // 눌린 버튼: 왼쪽 1, 오른쪽 2, 가운데 4
e.clientX, e.clientY      // GUI 좌표(요소의 x/y, world.project 와 같은 좌표계)
e.offsetX, e.offsetY      // 뷰어의 왼쪽 위 기준
e.movementX, e.movementY  // 직전 이동 이벤트 이후 움직인 양
e.shiftKey, e.ctrlKey, e.altKey
e.pointerId (1), e.pointerType ('mouse'), e.isPrimary (true)
e.world, e.viewer
e.hit                     // 그 점에 보이는 블록/엔티티(world.raycast 와 같다) + hit.point = [x, y, z]. 없으면 null
```

- 이동·휠 이벤트는 **합쳐진다**. 스크립트가 앞의 것을 아직 처리하지 못했으면 가장 최근 것 하나만 받는다(`movementX/Y`, `deltaY` 는 합산).
- 4px 넘게 움직인 뒤 떼면 `blockclick`/`entityclick` 은 오지 않는다(드래그로 본다). `pointerup` 은 언제나 온다.
- 없는 것: 터치·펜, 여러 포인터, `setPointerCapture`, `preventDefault`, 캡처 단계.

### 화면 좌표와 월드 좌표

| 메서드 | 돌려주는 것 |
|---|---|
| `world.project(x, y, z[, 뷰어])` | GUI 좌표 `{x, y, depth}` — 말풍선·하이라이트 같은 UIML 요소를 월드 위에 얹을 때 |
| `world.raycast(sx, sy[, 뷰어])` | 가장 가까운 블록 `{kind: 'block', x, y, z, face, block, id}` 또는 엔티티 `{kind: 'entity', entity, type, x, y, z, face}`, 없으면 `null` |
| `world.pick(sx, sy, planeY[, 뷰어])` | 그 화면 점을 지나는 광선이 수평면 `y = planeY` 와 만나는 점 `{x, y, z}` 또는 `null` |
| `world.ray(sx, sy[, 뷰어])` | 광선 자체 `{x, y, z, dx, dy, dz}`(원점과 길이 1 의 방향) |

뷰어가 한 번도 그려지지 않았으면 모두 `null` 이다. `raycast` 는 블록 칸 전체를 맞는 것으로 보고(계단도 한 칸), 엔티티는 실제로 그려진 엔티티의 충돌 상자로 맞힌다.

```js
var cam = w.getCamera();
cam.setControls('background');                // 소 위에서 시작한 드래그는 카메라를 돌리지 않는다
var held = null;
cow.on('pointerdown', function () { held = cow; });
w.on('pointermove', function (e) {
  if (!held || !(e.buttons & 1)) return;
  var p = w.pick(e.clientX, e.clientY, 1);    // 바닥 윗면(y = 1) 위의 점
  if (p) held.setPosition(p.x, 1, p.z);
});
w.on('pointerup', function () { held = null; });
```

## 블록 엔티티

상자, 엔더 상자, 셜커 상자, 침대, 표지판, 배너, 머리처럼 전용 렌더러가 그리는 블록도 그려진다. 월드에 접속하지 않은 **타이틀 화면에서도** 된다.
월드 틱이 흐르는 동안 바닐라의 클라이언트 블록 엔티티 틱이 돈다(상자 뚜껑, 셜커 상자, 종, 마법 부여대의 책 …). 스크립트가 신호를 줄 수 있다:

| 메서드 | 하는 일 |
|---|---|
| `world.setOpen(x, y, z[, open])` | 상자·함정 상자·엔더 상자의 뚜껑, 셜커 상자를 열고 닫는다(기본 열기) |
| `world.ringBell(x, y, z[, dir])` | 종을 울린다. `dir` 은 맞은 쪽(`down up north south west east`, 기본 `north`) |
| `world.blockEvent(x, y, z, id, param)` | 바닐라 블록 이벤트를 그대로 보낸다(`setOpen` = id 1, param 1/0, `ringBell` = id 1, param 방향) |

- 블록이 없는 곳에는 보낼 수 없고(오류), 블록이 바뀌면 이전 신호는 사라진다. 블록 엔티티가 다시 만들어지면 최근 신호를 다시 받는다(블록마다 32개).
- **소리**: 종과 상자류는 신호마다 바닐라 소리를 **한 번** 낸다. 틱 중에 소리를 내는 블록 엔티티(비콘 …)도 소리가 난다.
  소리는 위치가 없고(거리 감쇠 없음) 블록 소리 볼륨을 따른다. `world.setMuted(true)` 로 끈다. 뷰어가 안 보이는 동안 쌓인 2초 넘은 신호는 소리를 내지 않는다.
- **월드를 읽는 블록 엔티티**: 가상 레벨이 뷰어 월드의 블록을 그대로 답한다. 그래서 **비콘**은 철/금/다이아몬드/에메랄드 블록 피라미드 위에서 빔을 쏘고(위에 불투명 블록이 있으면 막힌다),
  **스포너**는 안의 몹을 돌려 보여 준다(`setBlock(x, y, z, 'spawner', '{SpawnData:{entity:{id:"minecraft:zombie"}}}')`).
  엔드 게이트웨이 빔, 엔드 포털, 책 있는 책장, 양조대, 모닥불, 주크박스, 장식 항아리, 시련 스포너, 금고도 그려지고,
  전달체는 물 3×3×3 안에 프리즈머린 틀이 16개 이상이면 활성화된다.
- **격리**: 블록 엔티티와 엔티티는 언제나 따로 된 빈 가상 레벨에서 돈다. 바닐라 코드가 부르는 이웃 갱신·충돌 검사·소리는 거기서 끝나서
  진짜 월드에는 영향이 없다. 틱이 예외를 던지는 블록 엔티티는 경고를 남기고 동작만 멈춘다(그리기는 계속).

## 엔티티와 움직임

```js
var cow = world.spawnEntity(4.5, 1, 4.5, 'cow');
var calf = world.spawnEntity(2.5, 1, 4.5, 'cow', '{Age:-24000}');   // NBT(SNBT)와 함께
cow.setRotation(135, 0);                 // setPosition(x, y, z), remove() 도 있다
cow.customName = 'Bessie';               // 필드: customName, customNameVisible, invisible
cow.x = 5;                               // x y z yaw pitch 는 읽고 쓴다. id, type 은 읽기 전용
cow.mergeNbt('{Age:-24000}');            // /data merge entity 와 같다
var nbt = cow.getNbt();                  // 마지막으로 본 NBT(SNBT). 그려지기 전에는 null
```

- 월드당 엔티티는 1,024개까지다. 그 밖의 속성 이름은 엔티티에 담기는 스크립트용 필드다(32개까지, 글자 256자까지).
- 이름이 있고 보이게 설정된(`customNameVisible`, 이름을 주면 기본 true) 엔티티는 언제나 화면을 향하는 이름표가 뜬다.
- **NBT**: 소환 NBT 와 `mergeNbt` 는 진짜 엔티티에 병합된다(현재 NBT 에 덮어쓰고 다시 불러온다). 새끼(`Age`), 이름(`CustomName`), 색(`Color`, `variant`) 같은
  종류별 데이터를 바꿀 수 있다. 소환 NBT 는 바로 검사되고(잘못된 SNBT 는 오류) 첫 프레임에 적용된다. 나중의 병합이 잘못되면 로그에 경고하고 건너뛴다.
  `Pos`/`Rotation` 보다 `setPosition`/`setRotation` 이 이긴다. 병합은 16개까지 밀릴 수 있고, 하나는 4,096자 이하의 `{...}` 다.
- `getNbt()` 는 **마지막으로 본 값**이다(처음 그려진 뒤와 병합할 때마다 갱신). 클라이언트 쪽 값이라 서버와 다를 수 있다(새끼 소의 `Age` 는 `-24000` 이 아니라 `-1`).
- 엔티티도 월드에 접속하지 않은 채 그려진다. 가상 레벨에 필요한 레지스트리(소 변종, 데미지 종류 …)는 처음 필요할 때 바닐라 데이터팩에서 백그라운드로 불러온다(0.2~2초).
  그동안은 그 프레임의 엔티티만 건너뛰고 블록은 바로 보인다. 월드에 들어가거나 나오면 엔티티는 다시 만들어진다.

### 이동

엔티티는 월드 틱 시계(`setTickRate`)에 맞춰 움직이고 틱 사이는 보간된다. 걷는 애니메이션은 속도에 맞춰 돈다.

```js
cow.moveTo(8, 1, 3, 40);        // 40틱에 걸쳐 일정한 속도로(0 이하면 순간이동)
cow.walkTo(8, 1, 3, 2);         // 초당 2블록으로(기본 2)
cow.setVelocity(0.1, 0, 0);     // 틱당 블록. stop() 전까지(최대 8)
cow.stop();                     // 이동·길·따라가기 … 를 지운다
cow.lookAt(x, y, z);            // 머리만 돌린다. setRotation 을 부르면 머리가 다시 몸을 따른다
cow.moving                      // 움직이는 중이면 true
cow.faceMovement = false;       // 기본은 이동 방향으로 몸을 돌린다(틱당 40°)
cow.pose = 'sleeping';          // standing, crouching, sleeping, swimming …
```

새 `moveTo`/`walkTo`/`setVelocity` 는 이전 이동을 대신한다. `setPosition` 은 순간이동이고, 진행 중인 `moveTo` 는 새 위치에서 이어 간다.

### 물리

`entity.physics = true` 로 켠다(기본은 꺼짐. 켜지 않으면 놓은 자리에 떠 있다).

```js
var cow = w.spawnEntity(2.5, 6, 1.5, 'cow');
cow.physics = true;             // 바닥까지 떨어진다
cow.walkTo(8, 1, 3, 2);         // 가로로만. 벽에 막히고 0.6 이하 단차(반블록·계단)는 오른다
cow.jump();                     // 땅에 있을 때만(유체 안에서도 된다)
cow.onGround                    // 땅에 서 있으면 true
```

- 충돌 모양은 바닐라 블록의 것(계단, 반블록, 울타리 …)이고, 충돌이 없는 블록(물, 용암, 꽃)은 통과한다. 엔티티 크기도 바닐라 값이다(소 0.9×1.4, 처음 그려지기 전에는 0.6×1.8).
- **물·용암 안**에서는 천천히 가라앉고(물: 속도 ×0.8, 약한 중력 / 용암: ×0.5), 0.4블록 넘게 잠기면 바닐라 동물처럼 **떠오른다**.
  `entity.swim = false` 면 가라앉고, `entity.inFluid` 로 유체 안인지 읽는다. 흐르는 유체에 떠밀리고, 유체 안에서는 걷는 속도가 줄어서(물 절반, 용암 1/4)
  `moveTo`/`walkTo` 가 정한 시간 안에 닿지 못할 수 있다.
- 물리를 켜면 `setVelocity` 는 가로 성분만 쓴다. y = -64 아래로는 떨어지지 않는다.
- **서로 밀기**: 물리 엔티티끼리 겹치면 바닐라처럼 서로 밀려난다. `entity.pushable = false` 면 밀리지 않는다(흐르는 물에도). 물리 엔티티가 256개를 넘으면 건너뛴다.

### 길찾기와 AI

```js
if (cow.pathTo(9.5, 2, 2.5, 4)) { … }  // 길을 찾아 초당 4블록으로(기본 1.4). 길이 없으면 false
cow.navigating                          // 길을 따라가는 중이면 true

var pig = w.spawnEntity(5.5, 1, 5.5, 'pig');
pig.ai = true;                          // 어슬렁거리기: 가끔 설 수 있는 칸으로 걸어가고, 서 있을 때 두리번거린다
pig.aiRange = 8;                        // ai 를 켠 자리에서 이 거리 안에만(기본 16, 최대 32)
pig.aiSpeed = 1.4;                      // 초당 블록
pig.aiSeed = 7;                         // 늘 같은 행동(ai 를 켜기 전에 준다)

wolf.follow(cow);                       // 초당 2블록으로 따라가고 2블록 안이면 선다
wolf.follow(cow, 6, 3);                 // 초당 6블록, 3블록 거리 유지
cat.avoid(creeper);                     // 6블록 안에 오면 초당 4블록으로 달아난다
cat.avoid(creeper, 8, 5);               // 8블록 안에 오면 초당 5블록으로
wolf.follow(null);                      // 그만둔다(stop() 도 같다)
```

- `pathTo` 와 `ai` 는 **물리를 켠다**. 길은 블록 격자 위에서 가로 32블록 안에서 찾는다. 한 칸 높이는 뛰어오르고(반블록·계단은 그냥 오른다), 세 칸까지 내려가며,
  물·용암·낭떠러지와 `setViewArea` 밖은 피한다. 40틱 동안 나아가지 못하면 그 길을 버리고, `ai` 엔티티는 다른 곳을 다시 고른다. 한 틱에 새로 찾는 길은 월드당 8개까지다.
- **사다리·덩굴·비계**는 오르내린다(`entity.onLadder`). **헤엄**은 땅으로 가는 길이 없을 때만 물을 건너는 데 쓰고, 용암은 건너지 않는다.
- **문**: 나무 문과 울타리 문은 앞에서 열고 지나간 뒤 닫는다(철문은 못 연다). 문틈보다 넓은 몸(소 0.9)은 바닐라처럼 걸리고,
  폭이 한 칸을 넘는 엔티티(라바저 1.95)는 양옆 칸도 빈 길만 잡는다.
- `ai` 엔티티는 가끔 가까운(6블록 안) 엔티티를 바라보고, **양**은 풀을 뜯는다(잔디 블록 → 흙, 짧은 풀은 없어진다. `sheep.aiEat = false` 로 끈다).
- `follow`/`avoid` 는 10틱마다 상대의 지금 위치로 길을 다시 찾고, 상대가 지워지면 그만둔다. `ai` 보다 먼저다.
- 바닐라의 몹 Goal 과 길찾기는 **쓰지 않는다**(서버 월드가 있어야 돈다). 모든 엔티티가 같은 "걷기 + 어슬렁거리기"와 여기 적은 동작만 하고, 그 밖은 `tick` 리스너에서 지시한다.

### 전투

| API | 하는 일 |
|---|---|
| `e.hurt([from[, damage]])` | 10틱 동안 빨갛게 번쩍인다. `from` 을 주면 물리 엔티티는 그 반대쪽으로 밀린다. 피해는 기본 1 |
| `e.health = 10` | 체력을 준다. 0 이 되면 **쓰러져서 1초 뒤 사라진다**(`e.dead`). 체력을 주지 않은 엔티티는 죽지 않는다 |
| `e.attackDamage = 2` | 이 엔티티가 주는 피해 |
| `e.attack(other[, speed[, reach]])` | 쫓아가서(기본 초당 4블록) 닿는 거리(기본 1.6) 안이면 1초에 한 번 때린다. `stop()` 으로 그만둔다 |
| `e.swing([hand])` | 팔을 한 번 휘두른다(`'off'` 는 반대 손). 팔 있는 몹과 철 골렘에서 보이고, `attack` 이 자동으로 한다 |
| `e.tempt(mannequin, item[, speed[, distance]])` | 마네킹이 주 손에 그 아이템을 들고 있는 동안 따라간다(`mannequin.setEquipment('mainhand', 'wheat')`) |
| `e.breed(other)` | 같은 종류가 4블록 안에 있으면 둘 사이에 새끼(`{Age:-24000}`)를 소환해 돌려준다. 먹이를 주는 과정은 없다 |

때릴 때 라바저·호글린은 들이받고, 북극곰은 일어서고, 워든·크리킹은 공격 동작을 재생한다. 쫓는 동안 좀비·스켈레톤·일리저·좀비 피글린은 팔을 들고,
가스트·벡스는 공격 얼굴/자세가 된다.

**투사체**: `w.shoot(종류, x, y, z, dx, dz[, 속도[, 쏜 엔티티]])`(위아래 성분까지 주려면 `dx, dz` 대신 `[dx, dy, dz]`). `w.shootArrow(...)` 는 화살의 줄임이다. 기본 속도 0.9.
포물선으로 나는 것은 가로 성분이 있어야 한다.

| 종류 | 동작 |
|---|---|
| `arrow`, `spectral_arrow`, `trident` | 포물선으로 날아가 블록에 박힌다. 엔티티에 맞으면 때리고(화살 2, 삼지창 8) 사라진다 |
| `snowball`, `egg` | 부딪히면 사라진다(맞은 엔티티는 번쩍이기만 한다) |
| `small_fireball` / `fireball` | 곧게 난다(중력 없음). 작은 것은 피해 5 에 떨어진 자리에 불, 큰 것은 작게 터진다 |
| `ender_pearl` | 떨어진 곳으로 쏜 엔티티(마지막 인자)를 옮긴다 |
| `splash_potion`, `lingering_potion`, `experience_bottle` | 부딪히면 깨진다(효과·경험치 없음) |
| `wind_charge` | 곧게 날아가 둘레 2.5블록의 물리 엔티티를 바깥·위로 밀어낸다(피해 없음) |
| `firework_rocket` | 곧게 날아가 25틱 뒤나 블록에 닿으면 사라진다(입자 없음) |

**떨어진 아이템**: `w.dropItem(x, y, z, 'diamond', 3)` 은 아이템 엔티티를 떨어뜨린다(보통 엔티티처럼 다룬다). 0.75블록 안의 같은 아이템은 1초마다 합쳐진다(64개까지).

### 마네킹

`w.spawnEntity(x, y, z, 'mannequin')` 은 플레이어 모양 엔티티를 만들고 전용 함수가 붙는다(다른 엔티티에는 없어서 부르면 `TypeError`).
보통 엔티티의 기능(`walkTo`, `pathTo`, `physics`, `on('click')` …)도 그대로 쓴다.

```js
var m = w.spawnEntity(4.5, 1, 4.5, 'mannequin');
m.setSkin('Notch');                       // 플레이어 스킨(게임이 내려받는다. 오프라인이거나 없는 이름이면 기본 스킨)
m.setPose('crouching');                   // standing | crouching | swimming | fall_flying | sleeping
m.setMainHand('left');                    // left | right
m.setHiddenLayers(['cape', 'hat']);       // cape jacket left_sleeve right_sleeve left_pants_leg right_pants_leg hat
m.setDescription('상인');                 // 이름 아래의 글(null 이면 숨긴다)
m.setEquipment('head', 'diamond_helmet'); // head chest legs feet mainhand offhand (null 이면 벗긴다)
m.setEquipment('chest', 'leather_chestplate', {enchanted: true, color: 0xFF3366});

m.setArmPose('right', 'bow_and_arrow');   // empty item block bow_and_arrow throw_trident crossbow_charge crossbow_hold spyglass toot_horn brush
m.setUsingItem(20);                       // 아이템을 20틱째 쓰는 중(활 당기기, 석궁 장전)
m.setSitting(true);                       // 탈것에 탄 것처럼 앉기
m.setCrouching(true);                     // 모델만 웅크린다(충돌 상자·눈높이는 그대로)
m.setWalkCycle(1.2, 1);                   // 걷기 위상과 세기(0~1)를 고정. 인자 없이 부르면 자동
m.setHeadRotation(40, -20);               // 몸 기준 머리 방향, 각각 ±90°
m.setSwimAmount(1);                       // 0~1
m.swing(); m.swing('off');                // 한 번 휘두르기(6틱)
m.setSwing(0.5);                          // 휘두르기를 진행도(0~1)로 고정
m.getMannequin();                         // 지금 정해 둔 값

m.setLimb('rightArm', 0, 0, 90);          // 부위, pitch, yaw, roll(도): head body rightArm leftArm rightLeg leftLeg
m.setLimb('leftArm', -90);                // 생략한 각도는 0
m.setLimb('rightArm');                    // 각도 없이: 바닐라 애니메이션으로 되돌린다
m.clearLimbs();
```

- 애니메이션 설정에 `null` 을 주면 바닐라가 정한 값으로 돌아간다.
- 두 단계가 있다. 애니메이션 상태(`setWalkCycle`, `setArmPose`, `swing` …)는 바닐라다운 자연스러운 자세를 만들고, `setLimb` 은 그 뒤에 부위 각도를 **덮어써서**
  아무 자세나 만든다(걷기·휘두르기의 영향을 받지 않는다). 틱마다 바꾸면 직접 만든 애니메이션이 된다(`m.setLimb('rightArm', Math.sin(tick * 0.3) * 60)`).
  각도는 어깨·엉덩이 관절 기준이고(플레이어 모델에는 팔꿈치·무릎이 없다), 든 아이템과 갑옷도 따라간다.
- `setSkin`, `setPose`, `setMainHand`, `setHiddenLayers`, `setDescription` 은 바닐라 마네킹 NBT 로 적용되고(`getNbt()` 에 보인다), 나머지는 그릴 때 적용된다.
- 장비는 아이템 id 와 `{enchanted, color}` 만 정한다(갑옷 장식, 실제 인챈트 목록은 없다). 모르는 아이템은 로그에 경고하고 비운다.

### 광산 수레

`minecart`(와 `minecart` 로 끝나는 모든 종류)는 서 있는 레일을 따라 달린다. 레드스톤 없이도 달리고, 동력·감지 레일만 `setRedstone` 이 필요하다.

```js
w.fill(1, 1, 1, 5, 1, 1, 'rail');                    // 모양을 안 주면 이웃 레일에 맞춰 이어진다(직선·굽음·오르막)
w.setBlock(6, 1, 1, 'rail[shape=south_west]');       // 모양을 직접 줘도 된다
var cart = w.spawnEntity(1.5, 1, 1.5, 'minecart');
cart.setVelocity(0.3, 0, 0);                         // 레일을 따라 민다(틱당 블록, 최대 0.4)
cart.railSpeed                                       // 지금 속도
var rider = w.spawnEntity(3.5, 1, 3.5, 'mannequin');
rider.ride(cart);                                    // 탈것을 따라다니고 플레이어 모양은 앉는다. rider.riding
rider.dismount();
```

- `shape` 없는 레일은 이웃에 맞춰지고 이웃이 바뀌면 다시 맞춰진다(동력·감지 레일은 굽지 않는다). 직접 준 모양은 그대로 둔다:
  `north_south` `east_west` `ascending_north|south|east|west` `north_east` `north_west` `south_east` `south_west`.
- 수레는 레일에 맞춰 놓이고 오르막에서 기운다. 평지에서는 조금씩 느려지고, 내리막에서 빨라지며, 오르막에서 힘이 다하면 되돌아온다. 반대로 `setVelocity` 하면 돌아선다.
- 레일 끝에서 느린 수레(틱당 0.1 미만)는 서고, 빠른 수레는 튀어나가 미끄러지다 선다(탈선. 높은 선로였다면 떨어진다). `setPosition` 으로 레일에 다시 놓으면 다시 탄다.
- 수레끼리 부딪히면 속도를 맞바꾼다. 달리는 수레는 물리 엔티티를 밀치고, 그 밖의 엔티티는 지나간다.
- 켜진 동력 레일(`powered=true`)은 틱마다 0.04 씩 빠르게 하고(서 있는 수레도 출발시킨다), 꺼진 동력 레일은 세운다.
- `furnace_minecart`: `cart.fuel = 200`(틱)을 주면 틱당 0.2 로 스스로 달린다. `chest_minecart`(27칸), `hopper_minecart`(5칸): `cart.addItem('coal', 10)`, `cart.getItems()`.
  레일 아래 호퍼가 꺼내 가고 수레를 바라보는 호퍼가 실으며, 호퍼 수레는 둘레 1블록의 아이템을 줍고 바로 위 보관함에서 꺼낸다.
  `tnt_minecart` 는 켜진 활성화 레일 위에서 터진다. `spawner_minecart`: `cart.spawns = 'zombie'` 면 `cart.spawnDelay` 틱(기본 200, 최소 10)마다 둘레 2블록 안에 하나씩 소환하고,
  가까이(가로 6, 세로 4블록)에 같은 종류가 4마리 있으면 쉰다. 소환 자리는 `setSimulationSeed` 로 고정한다.
- 없는 것: 커맨드 블록 수레의 동작, 활성화 레일이 탄 엔티티를 내리는 것.

## 레드스톤

`world.setRedstone(true)` 로 켠다(기본은 꺼짐. 블록은 놓은 그대로). 켜면 이미 놓인 회로부터 계산하고, 월드 틱에 맞춰 바닐라와 같은 지연으로 동작한다.
결과는 블록 상태(`lit`, `powered`, `power`, `open`, `extended`)라서 켜진 램프, 밝아진 가루, 열린 문이 그대로 그려진다.

```js
w.setBlock(1, 1, 2, 'lever[face=floor,facing=north]');
w.fill(2, 1, 2, 5, 1, 2, 'redstone_wire');
w.setBlock(6, 1, 2, 'redstone_lamp');
w.setRedstone(true);

w.interact(1, 1, 2);            // 손으로 누른 것처럼: 레버 토글 → 가루와 램프가 켜진다. 한 일이 있으면 true
w.getPower(6, 1, 2);            // 그 칸이 받는 신호(0~15)
w.on('blockclick', function (e) { if (e.block) w.interact(e.x, e.y, e.z); });   // 뷰어에서 클릭으로 레버·버튼·문 조작
```

| 부품 | 동작 |
|---|---|
| `redstone_block`, `lever`, `*_button`, `*_pressure_plate` | 전원. 버튼은 돌 20틱 / 나무 30틱 뒤 풀리고, 압력판은 엔티티가 서 있는 동안 켜진다 |
| `redstone_torch`, `redstone_wall_torch` | 받친 블록이 켜지면 2틱 뒤 꺼진다(NOT). 위 블록을 강하게 켠다 |
| `redstone_wire` | 한 칸에 1씩 약해지며 15칸 간다. 한 칸 위·아래로 오르내리고, 연결과 `power` 는 자동으로 맞춰진다 |
| `repeater[facing,delay]` | `facing` 쪽에서 받아 앞으로 15 를 낸다. 지연 `delay × 2` 틱 |
| `comparator[facing,mode]` | 뒤의 신호, 또는 **뒤 보관함이 찬 정도**(비면 0, 아니면 1 + 찬 비율 × 14)를 2틱 뒤 앞으로 낸다. 옆 신호가 더 세면 꺼지고(`compare`), `subtract` 면 뒤 − 옆 |
| `observer[facing]` | 보는 칸의 블록(상태 포함)이 바뀌면 2틱 뒤 뒤쪽으로 2틱짜리 신호를 낸다 |
| `hopper[facing]` | 8틱마다 아이템 하나를 위 보관함에서 꺼내 바라보는 보관함(기본 아래)에 넣는다. 신호를 받으면 멈추고, 바로 위에 떨어진 아이템을 줍는다 |
| `dropper`, `dispenser` | 신호가 **들어오는 순간** 4틱 뒤 아이템 하나를 앞 보관함으로 옮긴다(없으면 아이템으로 뱉는다). **디스펜서**는 쓸 수 있는 아이템을 쓴다: 양동이 붓기·퍼 담기, 부싯돌·화염구로 불 붙이기(TNT 점화), TNT 놓고 점화, 화살·눈덩이·달걀·물약·경험치 병·돌풍구·폭죽·화염구 쏘기(위·아래를 보면 곧게 나는 것만) |
| `rail`, `powered_rail`, `detector_rail` | 광산 수레([위](#광산-수레)). 동력 레일은 신호를 받으면 `powered=true`, 감지 레일은 수레가 있는 동안 신호를 낸다 |
| `tnt` | 신호를 받으면 80틱 뒤 터진다. 반지름 약 3.4블록 안의 블록이 없어지고(유체, 흑요석, 기반암 … 은 남는다), 범위 안의 TNT 가 이어 터지며, 가까운 물리 엔티티가 튕겨 나간다 |
| `redstone_lamp` | 신호를 받으면 켜지고, 끊기면 4틱 뒤 꺼진다 |
| `*_door`, `*_trapdoor`, `*_fence_gate` | 신호를 받으면 열린다(문은 두 칸 함께). 철문·철 다락문은 `interact` 로 안 열린다 |
| `piston`, `sticky_piston` | 2틱 뒤 뻗어 앞의 블록을 12개까지 민다(`piston_head` 가 생긴다). 끈끈이는 접을 때 끌어온다. **슬라임·꿀 블록**은 붙은 블록을 함께 끈다(서로는 안 붙고, 바닥 블록도 붙는다). 바로 위 칸이 신호를 받아도 켜진다(준연결). 밀리는 줄 위의 엔티티도 옮겨지고, 움직인 블록은 2틱에 걸쳐 미끄러지듯 그려진다 |

- 강한/약한 신호는 바닐라와 같다. 레버·버튼(붙은 블록), 횃불(위 블록), 리피터(앞 블록), 압력판(아래 블록), 가루(가리키는 블록·아래 블록)가 단단한 블록을 켜고,
  켜진 블록이 옆 부품을 켠다. 가루가 켠 블록은 다른 가루를 켜지 않는다. 신호를 전하는 블록인지는 바닐라 값을 쓴다(유리·잎·반블록은 안 전한다).
- `interact(x, y, z)`: 레버 토글, 버튼 누르기, 나무 문·다락문·울타리 문 여닫기, 리피터 지연 바꾸기(1→2→3→4), 비교기 모드 바꾸기. 레드스톤을 켜지 않아도 된다(버튼이 풀리는 것만 켜져 있어야 한다).
- 끝없이 도는 시계 회로도 된다(횃불 과열 없음). 한 틱에 2만 번까지 계산하고 남으면 다음 틱에 이어 한다.
- `w.explode(x, y, z, power)` 로 폭발을 일으킨다(세기 1~8, 기본 4 = TNT). 레드스톤을 켜지 않아도 된다.
- 없는 것: 노트 블록 소리, 일광 센서, 과녁, 무게 압력판의 엔티티 수에 따른 세기(언제나 15).

**보관함** — 상자·함정 상자·통·셜커 상자(27칸), 디스펜서·드로퍼(9칸), 호퍼·양조대(5칸), 화로류(3칸) — 에 아이템을 넣어 비교기·호퍼·드로퍼가 쓰게 한다.
화면에는 보이지 않고, 레드스톤 없이도 넣고 읽을 수 있다(옮기는 것만 레드스톤이 필요하다).

```js
w.setBlock(2, 3, 1, 'chest');
w.addItem(2, 3, 1, 'wheat', 10);                    // 실제로 들어간 개수를 돌려준다
w.setItems(2, 3, 1, [{id: 'apple', count: 5}, ['stone', 64], 'stick']);
w.getItems(2, 3, 1);                                // [{id: 'minecraft:apple', count: 5}, …]
```

한 칸에 64개까지다(아이템별 최대 개수는 보지 않는다). 블록을 바꾸면 내용물은 사라지고, 블록 엔티티 NBT(`Items`)와는 별개다.

## 블록 틱

`world.setBlockTicks(true)` 로 켠다(기본은 꺼짐).

```js
w.setBlockTicks(true);
w.setBlock(3, 8, 3, 'sand');            // 2틱에 한 칸씩 떨어진다
w.setRandomTickSpeed(100);              // 무작위 틱 속도(기본 3 = 바닐라, 0 = 성장 멈춤, 최대 4096)
w.setSimulationSeed(7);                 // 늘 같은 순서로 자란다
```

- **떨어지는 블록**: 모래, 붉은 모래, 자갈, 콘크리트 가루, 모루, 용의 알은 공기·유체·충돌 없는 블록을 지나 떨어지고, 콘크리트 가루는 물에 닿으면 굳는다.
  칸 단위로 움직이지만 매끄럽게 떨어지는 것처럼 그려진다.
- **무작위 틱**(틱마다 4,096칸당 `randomTickSpeed` 칸): 밀·당근·감자·비트가 자라고(`age`), 사탕수수·선인장이 3칸까지 자라며, 잔디가 흙으로 번지고 위가 막힌 잔디는 흙이 된다.
  속도 3 에서는 한 단계에 분 단위가 걸리니 연출에는 속도를 올린다. 밝기와 경작지 수분은 보지 않는다.
- **묘목**은 나무(줄기 4~6칸 + 잎)가 된다. 가문비는 키 큰 원뿔, 자작나무는 조금 더 크고, 나머지는 참나무 모양이다. 자랄 자리가 없으면 기다린다.
- **불**은 30~40틱마다 옆의 타는 블록(판자, 통나무, 잎, 양털, 책장, 나무 계단·반블록·울타리 …)을 태우며 번지고, 탈 것이 없으면 꺼지고, 물에 닿으면 바로 꺼지며,
  네더랙 위에서는 계속 탄다. 무작위 틱 속도와 상관없이 탄다.
- **잎**은 잎을 따라 6칸 안에 통나무가 없으면 썩는다. 장식용은 `oak_leaves[persistent=true]` 로 놓는다.
- 없는 것: 얼음·눈 녹기, 구리 산화, 덩굴·켈프 성장, 경작지 마름, 2×2 나무와 아카시아·벚나무 모양, 용암이 불을 붙이는 것.

## 조명

`<mc-viewer light="3d|flat|entity">` 가 기본 조명이고, 이것은 **화면에 고정**이라 카메라를 돌려도 같은 면이 밝다.
블록과 엔티티가 같이 쓴다. `3d`(기본)는 면마다 밝기 차이가 뚜렷하고, `flat` 은 더 밝고 평평해서(엔티티가 약 10% 밝아진다) 엔티티가 많은 장면에 맞고,
`entity` 는 바닐라가 인벤토리에서 엔티티를 그리는 조명이다. (소가 어두워 보이는 것은 대개 검정·갈색 텍스처 때문이다.)

**태양**: 스크립트가 정한 태양은 **월드에 고정**이라 카메라를 돌리면 그늘진 면이 보인다.

```js
w.setSun(1, 2, 0.5);            // 빛이 오는 방향(월드 좌표, 길이는 상관없다). (0, 1, 0) = 바로 위
w.setSunAngle(-90, 30);         // 방위각·고도(도). 방위각은 yaw 와 같은 규칙(0 = +z, 90 = −x, −90 = +x), 고도 90 = 바로 위
w.setFillLight(-1, 0.5, -1);    // 보조광. 없으면 태양을 등진 면은 모두 같은 어두운 밝기다
w.setFillLight(null);
w.getSun();                     // [x, y, z](길이 1) 또는 null
w.clearSun();                   // light 속성의 기본 조명으로
w.on('tick', function (e) { w.setSunAngle(-90, (e.tick % 240) * 0.75); });   // 해가 떠서 지는 연출
```

- 밝기는 바닐라 셰이더 식 그대로다: `0.4 + 0.6 × (cos(태양, 면) + cos(보조광, 면))`, 최대 1. 블록, 엔티티, 블록 엔티티, 유체가 모두 이 빛을 받는다.
- **그림자**: `w.setShadows(true)`(기본 꺼짐)면 태양이 가려진 면이 어두워진다. 면의 네 귀퉁이를 따로 판정해 섞으므로 가장자리가 **부드럽다**(반 블록쯤).
  불투명한 꽉 찬 블록만 그림자를 만든다. 엔티티는 발밑에 바닐라의 **둥근 그림자**가 생기고, 그늘에 서 있으면 어둡게 그려진다.
  태양이 움직이거나 블록이 바뀌면 다시 계산한다(연달아 바뀌면 여섯 프레임에 한 번). 아주 큰 월드에서 매 틱 태양을 움직이면 그만큼 비용이 든다.
- 월드의 태양은 그 월드를 보여 주는 모든 뷰어에 적용된다. **뷰어마다** 다르게 하려면 카메라에 건다: `w.getCamera('#a').setSun(1, 1, 0)`, `.setFillLight(x, y, z)`, `.clearSun()`.
  태양을 바꿔도 월드의 그릴 목록은 다시 만들지 않아서 매 틱 바꿔도 가볍다.

## 유체

`'water'`, `'lava'`, `waterlogged=true` 블록, 부분 수위(`water[level=3]`)는 바닐라 유체 렌더러로 그려진다. 물은 반투명, 용암은 불투명이다.
조명 엔진이 없어서 언제나 최대 밝기로 그린다(면의 밝기는 태양 식을 따른다).

**흐름**은 기본으로 꺼져 있다(놓은 그대로). `world.setFluidFlow(true)` 면 바닐라 규칙대로 흐른다(`false` 면 그 상태에서 멈춘다).

```js
w.setBlock(5, 3, 5, 'water');   // 원천
w.setFluidFlow(true);           // 떨어진 뒤 바닥에서 7칸까지 퍼진다(용암은 3칸)
```

- 물은 5틱, 용암은 30틱마다 한 칸 나아간다. 한 칸마다 물은 1, 용암은 2단계 얕아진다(`water[level=1..7]`, 떨어지는 물은 `level=8`).
- 가까운 낮은 곳 쪽으로 흐르고, 원천을 없애면 빠지며, 물 원천 둘 사이의 칸은 원천이 된다.
- 용암이 물과 닿으면 원천은 흑요석, 흐르는 용암은 조약돌, 물 위로 떨어진 용암은 돌이 된다.
- 유체는 공기와 충돌 없는 블록(꽃, 횃불)을 밀어내고 들어간다. 바닐라에서 물을 막는 블록(표지판, 문, 사다리, 사탕수수, 배너)은 막고, 그 밖의 충돌 없는 블록은 바닐라에서 물을 막더라도 쓸려 나간다.
- **물에 잠긴 블록**은 원천으로 친다. 블록은 그대로 있고 물이 흘러나오지만, 모양이 통째로 막은 면으로는 새지 않는다(아래 반블록은 옆으로만 샌다).
- 월드 가장자리는 벽이다. 한 틱에 4,096칸까지만 진행한다.

## 알아둘 점

- 월드는 뷰어가 화면에 있는 동안만 흐른다. 뷰어가 안 보이면 모두 멈춘다.
- 시뮬레이션은 모두 **기본으로 꺼져 있고** 월드마다 켠다: 레드스톤 `setRedstone`, 블록 틱 `setBlockTicks`, 유체 `setFluidFlow`, 엔티티 `physics` / `ai` / `pathTo`.
- 그릴 목록은 블록·보기 영역·바이옴이 바뀔 때만(바뀐 칸과 이웃만) 다시 만들고, 가려진 면은 그리지 않으며, 모델은 렌더 타입마다 묶어 그린다. 원근 카메라는 시야 밖 칸을 건너뛴다.
- `<mc-viewer>` 가 있는 문서의 스크립트는 더 넉넉한 한도 `maxCallMillis`, `maxStatements`, `maxHostCalls` 를 쓴다([스크립트](Scripting-ko#켜기)).

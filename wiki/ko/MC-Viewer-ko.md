[English](MC-Viewer) · **한국어**

# MC Viewer

![mc-viewer 안의 작은 장면](images/MC-Viewer-scene.png)

`<mc-viewer>`는 스크립트가 만든 **가상 월드**를 실제 Minecraft처럼 블록 모델, 텍스처, 조명, 엔티티 모델로 그려 보여 줍니다.
Ponder 같은 설명, 전시, 작은 장면, 작은 게임에 쓸 수 있습니다. `/uiux open mc-viewer`를 실행하면 데모가 열립니다.

스크립트가 필요합니다([스크립트](Scripting-ko)). 월드는 그 화면의 것입니다. 저장되지 않고, 서버와 동기화되지 않으며, 실제 게임 월드에는 절대 손대지 않습니다.

## 가상 월드

```xml
<screen>
  <script src="scene.uijs"/>
  <mc-viewer id="view" width="240" height="180"/>
</screen>
```

```js
function onInit() {
  var world = mcv.createWorld(9, 6, 9, '#view');     // an empty world of this size, attached to <mc-viewer id="view">
  world.fill(0, 0, 0, 8, 0, 8, 'white_concrete');    // both corners included
  world.setBlock(3, 1, 3, 'oak_stairs[facing=east,half=bottom]');
  world.setBlocks([[1, 1, 1, 'stone'], [2, 1, 1, 'dirt']]);   // [x, y, z, block, nbt?] …
  var b = world.getBlock(3, 1, 3);                   // {id, block, nbt}; an empty cell has id minecraft:air

  var cam = world.getCamera();
  cam.setYaw(225); cam.setPitch(30);                 // the default isometric angle
  cam.setZoom(1.2);                                  // bigger = closer
  world.setTickRate(20);                             // ticks per second (0–100, default 20; 0 = paused)
}
```

월드는 Java 쪽에 있고 `mcv`는 명령만 보냅니다. `getBlock` 같은 읽기는 곧바로 정확한 값을 돌려줍니다.
오류(월드 밖 좌표, 모르는 블록 등)는 JS 예외로 던지므로 `try/catch`로 잡을 수 있습니다.

| 월드 메서드 | 하는 일 |
|---|---|
| `mcv.createWorld(x, y, z[, viewer])` | 새 빈 월드를 만듭니다. 축마다 512까지, 블록 1,000,000개까지, 문서마다 월드 8개까지 |
| `setBlock(x, y, z, block[, nbt])` | 블록 상태를 글자로 정합니다(`'stone'`, `'oak_stairs[facing=east]'`, 네임스페이스는 생략 가능). `nbt`는 블록 엔티티 데이터(SNBT). 예: 표지판 글 `'{front_text:{messages:["Hello","","",""]}}'` |
| `fill(x1, y1, z1, x2, y2, z2, block[, nbt])` | 상자 영역을 채웁니다(양 끝 포함). 채운 칸 수를 돌려줍니다 |
| `setBlocks(list)` | 여러 블록을 한 번에 |
| `getBlock(x, y, z)` | `{id, block, nbt}` |
| `loadStructure(name, x, y, z)` | 구조물 파일을 놓습니다([아래](#구조물-파일)) |
| `size()` / `id` | `[x, y, z]` / 월드 번호 |
| `setViewArea(x1, y1, z1, x2, y2, z2)` / `clearViewArea()` | 이 상자 안의 블록과 엔티티만 그리고 판정합니다 |
| `setTickRate(n)` | 초당 틱 수. 월드는 뷰어가 화면에 그려지는 동안만 틱합니다 |
| `setBiome(id)` / `fillBiome(x1, y1, z1, x2, y2, z2, id)` / `getBiome(x, y, z)` | 생물 군계 색([아래](#생물-군계-색)) |
| `setMuted(bool)` | 이 월드의 소리를 끕니다 |

### 뷰어

스크립트는 요소 id로 월드를 뷰어에 붙입니다.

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
world.attach('#front');                     // '#' is optional
world.attach('top');
world.getCamera('#top').setPitch(80);       // each viewer has its own camera: the same world from two angles
world.detach('#top');                       // that viewer becomes an empty box
```

- **뷰어마다 카메라와 뷰포트가 따로 있습니다.** 끌기와 휠은 마우스 아래 뷰어의 카메라만 바꿉니다.
  월드 하나를 여러 뷰어에 보여 줄 수 있고, 뷰어 하나는 한 번에 월드 하나만 보여 줍니다(다시 `attach`하면 옮겨 감).
- 뷰어 인수가 없으면 `getCamera()`, `project()`, `raycast()`, `pick()`, `ray()`는 **그 월드에 처음 붙은 뷰어**를 씁니다.
  뷰어를 붙이기 전에 한 카메라 설정은 남아 있다가 첫 뷰어가 이어받습니다.
- 문서가 `attach`를 한 번도 부르지 않으면 모든 뷰어가 처음 만든 월드를 보여 줍니다(월드가 하나뿐인 화면은 붙일 필요가 없음).
  한 번이라도 `attach`를 쓰면, 붙지 않은 뷰어는 빈 상자를 보여 주고 문서가 경고를 냅니다(id 오타를 찾을 때 유용).
- id에는 글자, 숫자, `_ . : -`를 쓸 수 있습니다(64자까지). 문서마다 뷰어는 32개까지이고, id가 없는 뷰어는 가리킬 수 없습니다.
- 요소의 `light="3d|flat|entity"`로 기본 조명을 고릅니다([조명](#조명)).
- [게임 내 편집기](In-Game-Editor-ko)의 캔버스에서는 스크립트가 돌지 않으므로, 거기서 뷰어는 빈 상자로 보입니다.

### 구조물 파일

`world.loadStructure('name', x, y, z)`는 구조물 블록의 `.nbt` 파일(압축 여부 무관)을 가장 낮은 모서리가 `(x, y, z)`에 오도록 놓고 `{size: [x, y, z], blocks, droppedNbt}`를 돌려줍니다.

- **UI 팩의 화면에서는** 다른 팩 참조와 같은 규칙으로 먼저 팩 안을 찾습니다([UI 팩](UI-Packs-ko#팩-안의-경로)):
  `'hut'`(화면 파일 옆), `'../structures/house'`, `'/structures/house'`(팩 루트), `'packs:common/structures/tower'`(내 팩이나 `dependencies`에 있는 팩).
  `.nbt`는 생략해도 됩니다.
- 팩에서 찾지 못한 일반 이름(`/`, `..`, `:`가 없음)은 `config/better-uiux/structures/<name>.nbt`에서, 그다음 내장 구조물(`demo_house`)에서 읽습니다.
  하위 폴더: `'castle/tower'`. 이름에는 글자, 숫자, `_ . / -`를 씁니다. `..`와 절대 경로는 거부하며, 팩 밖으로 나가는 경로는 "not found"로 보고합니다.
- 월드 밖으로 삐져나갈 구조물은 **아무것도** 놓지 않고 예외를 던집니다. 있던 블록은 덮어쓰고, 구조물의 빈 칸은 월드를 건드리지 않습니다.
- 공기, `structure_void`, 구조물 블록, 직소 블록은 건너뜁니다. **구조물 안의 엔티티는 무시하며**, 회전/반전은 지원하지 않습니다.
- 블록 엔티티 데이터는 SNBT로 4,096자까지 남깁니다. 더 긴 데이터는 버리고 `droppedNbt`에 셉니다. 파일: 압축 2MB, 비압축 16MB, 축마다 512까지.
- 서버가 보낸 팩에는 `.nbt` 파일이 들어 있지 않습니다.

### 생물 군계 색

색이 입혀지는 블록(잔디, 나뭇잎, 고사리, 덩굴)과 물은 생물 군계에서 색을 가져옵니다. 생물 군계가 없으면 바닐라 기본 초록색(과 평원의 물)을 씁니다.

```js
world.setBiome('desert');                      // whole world (namespace optional); null = back to default
world.fillBiome(0, 0, 0, 3, 1, 3, 'swamp');    // a box; later boxes win, at most 64
world.getBiome(1, 1, 1);                       // biome id or null
```

- 색은 바닐라의 색 소스에서 오므로, 생물 군계별 잔디, 늪과 어두운 숲의 변형, 모드가 추가한 색이 모두 됩니다. 모르는 생물 군계 id는 경고를 남기고 기본값을 씁니다.
- 생물 군계는 **섞이지 않습니다**. 색은 상자 경계에서 딱 바뀝니다.
- 생물 군계는 가상 레벨이 준비된 뒤(약 0.2초) 적용됩니다. 그 전 프레임은 기본 색을 씁니다.

## 카메라

기본은 Ponder 같은 **직교**(아이소메트릭) 시점입니다. `cam.setProjection('perspective')`로 원근 시점으로, `'ortho'`로 다시 직교 시점으로 바꿉니다.

```js
var cam = world.getCamera();          // or getCamera('#viewer')
cam.setProjection('perspective');
cam.setFov(60);                       // vertical field of view (10–130, default 70), perspective only
cam.setYaw(200); cam.setPitch(35);
cam.setZoom(1.5);                     // in perspective the eye moves 1.5× closer
cam.setPosition(2.5, 4, -6);          // fixed eye position (first person): yaw/pitch become the look direction
cam.get();                            // {yaw, pitch, x, y, z, zoom, fov, projection, controls, wheelZoom}
```

- **궤도 모드**(기본값, `setPosition` 없음): 눈은 월드(또는 뷰 영역)를 감싸는 구가 화면에 들어오는 거리에 있고, yaw/pitch로 그 둘레를 돕니다.
  끌면 궤도를 돌고 휠은 확대합니다. pitch는 ±90°, 확대는 0.05–64로 제한됩니다.
- **1인칭 모드**(`setPosition` 뒤): 눈은 그 지점에 머물고 yaw/pitch로 방향을 돌립니다(yaw 0, pitch 0 = +z 쪽을 봄). 직교 모드에서는 `setPosition`을 무시합니다.
- `project()`는 원근 시점에서도 같은 GUI 좌표를 돌려주며(`depth` = 눈 앞쪽 거리), 카메라 뒤의 점에는 `null`을 돌려줍니다.
  `raycast`, 마우스 올림/클릭, 엔티티 판정은 원근 광선을 씁니다.
- **조작**: `cam.setControls('orbit')`(기본값: 끌면 항상 회전), `'background'`(빈 곳에서 시작한 끌기만 회전), `'none'`.
  `cam.setWheelZoom(false)`로 휠 확대를 끄면 스크립트만 `wheel` 이벤트를 받습니다. (스크립트는 다른 스레드에서 돌기 때문에 카메라 동작을 `preventDefault`할 수 없습니다.)
- 반투명 블록(색 유리, 얼음, 슬라임)은 어느 각도에서나 제대로 섞이고, 이름표는 언제나 화면을 봅니다.

## 이벤트와 판정

월드, 엔티티, `mcv` 자체가 모두 이벤트 대상입니다.

```js
target.addEventListener(name, fn)     // or target.on(name, fn)
target.removeEventListener(name, fn)  // or target.off(name, fn)
target.once(name, fn)                 // runs once
target.removeAllEventListeners(name)  // all listeners of that name (no name = all of the target)
```

```js
var w = mcv.createWorld(9, 3, 9, '#view');
var cow = w.spawnEntity(2.5, 1, 2.5, 'cow');

w.on('tick', function (e) { /* e.tick, e.world */ });
w.on('blockclick', function (e) { if (e.block) w.setBlock(e.x, e.y + 1, e.z, 'oak_planks'); });
cow.on('click', function (e) { cow.jump(); });             // only when this cow is clicked
```

| 이벤트 | 나는 때 |
|---|---|
| `tick` | 월드가 틱할 때마다(`e.tick`, `e.world`). 스크립트가 아직 바쁘면 건너뜁니다 |
| `blockhover` | 마우스 아래 블록이 바뀔 때(`e.block == null`이면 없음) |
| `blockclick` | 끌지 않고 눌렀다 뗄 때(4px 이내). 빈 곳을 클릭해도 `e.block == null`로 옵니다 |
| `entityhover` / `entityclick` | 엔티티에 대해 같은 것(`e.entity == null`이면 없음) |
| `pointerdown` `pointermove` `pointerup` `pointerenter` `pointerleave` `wheel` | 포인터 이벤트([아래](#포인터-이벤트)) |

- **전파**: 엔티티에서 난 이벤트는 **엔티티 → 월드 → `mcv`** 순서로 갑니다. `e.stopPropagation()`은 거기서 멈추고, `e.stopImmediatePropagation()`은 같은 대상의 나머지 리스너도 건너뜁니다. `e.target`은 맞은 엔티티(또는 월드)이고, `e.currentTarget`과 `this`는 리스너가 붙은 대상입니다.
- 엔티티에서는 DOM 요소처럼 이름이 짧습니다: `click`, `pointerdown/move/up`, `wheel`(그 엔티티 위에서), `pointerenter`/`pointerleave`(마우스가 들어오고 나갈 때). `remove()`하면 엔티티의 리스너도 지웁니다.
- 이름은 대소문자를 가리지 않습니다. 같은 함수는 한 번만 추가되며, 대상과 이름마다 리스너는 256개까지입니다. 한 리스너의 예외는 다른 리스너를 멈추지 않고, 나중에 보고됩니다.
- 블록 이벤트: `{type, world, viewer, kind: 'block', x, y, z, face, block, id, button}`. 엔티티 이벤트: `{type, world, viewer, kind: 'entity', entity, type, x, y, z, face, button}`
  (`entity`는 엔티티 번호, `viewer`는 뷰어 id나 `null`). `face`는 `up down north south east west`, `button`은 0 왼쪽, 1 가운데, 2 오른쪽, 마우스 올림이면 -1입니다.
  엔티티가 블록보다 가까우면 엔티티 이벤트가 오고, 그 자리의 블록 이벤트는 "블록 없음"을 알립니다.
- **옛 방식**: 전역 함수 `onTick(tick, worldId)`, `onBlockHover(e)`, `onBlockClick(e)`, `onEntityHover(e)`, `onEntityClick(e)`, `onPointerDown/Move/Up/Enter/Leave(e)`, `onWheel(e)`도 여전히 (리스너보다 먼저) 불립니다. 새 스크립트는 리스너를 쓰세요.

### 포인터 이벤트

브라우저 PointerEvent와 같은 이름과 필드로 끌기, 누르고 있기, 휠을 다룹니다.

| 이벤트 | 나는 때 |
|---|---|
| `pointerdown` | 뷰어 위에서 버튼을 누름 |
| `pointermove` | 포인터가 움직임(프레임마다 한 번). **버튼을 누르고 있으면 뷰어 밖에서도 계속 옵니다**(포인터 캡처) |
| `pointerup` | 버튼을 뗌(이때도 뷰어 밖일 수 있음) |
| `pointerenter`, `pointerleave` | 포인터가 뷰어에 들어오거나 나감(엔티티에서는 그 엔티티) |
| `wheel` | 휠을 돌림. `e.deltaY`는 양수면 아래로(눈금당 100), `deltaMode`는 0 |

```js
e.button                  // changed button: 0 left, 1 middle, 2 right (move/enter/leave/wheel: -1)
e.buttons                 // held buttons: left 1, right 2, middle 4
e.clientX, e.clientY      // GUI coordinates (same as element x/y and world.project)
e.offsetX, e.offsetY      // from the viewer's top-left corner
e.movementX, e.movementY  // movement since the previous move event
e.shiftKey, e.ctrlKey, e.altKey
e.pointerId (1), e.pointerType ('mouse'), e.isPrimary (true)
e.world, e.viewer
e.hit                     // the block/entity at that point (as world.raycast) plus hit.point = [x, y, z], or null
```

- 이동과 휠 이벤트는 **합쳐집니다**. 스크립트가 앞 이벤트를 아직 처리하지 않았으면 가장 최근 것만 갑니다(`movementX/Y`와 `deltaY`는 더해짐).
- 4px 넘게 움직인 뒤 떼면 `blockclick`/`entityclick`은 오지 않습니다(끌기였으므로). `pointerup`은 언제나 옵니다.
- 지원하지 않는 것: 터치와 펜, 여러 포인터, `setPointerCapture`, `preventDefault`, 캡처 단계.

### 화면 ↔ 월드 좌표

| 메서드 | 반환 |
|---|---|
| `world.project(x, y, z[, viewer])` | GUI 좌표의 `{x, y, depth}`. UIML 요소를 월드 위에 놓을 때 씁니다(말풍선, 강조 표시) |
| `world.raycast(sx, sy[, viewer])` | 가장 가까운 블록 `{kind: 'block', x, y, z, face, block, id}`나 엔티티 `{kind: 'entity', entity, type, x, y, z, face}`, 또는 `null` |
| `world.pick(sx, sy, planeY[, viewer])` | 그 화면 지점을 지나는 광선이 평면 `y = planeY`와 만나는 곳: `{x, y, z}`나 `null` |
| `world.ray(sx, sy[, viewer])` | 광선 자체 `{x, y, z, dx, dy, dz}`(시작점과 단위 방향) |

뷰어가 한 번도 그려지지 않았으면 모두 `null`입니다. `raycast`는 블록을 칸 전체로 봅니다(계단도). 엔티티는 그려진 경계 상자로 판정합니다.

```js
var cam = w.getCamera();
cam.setControls('background');                // drags that start on the cow don't rotate the camera
var held = null;
cow.on('pointerdown', function () { held = cow; });
w.on('pointermove', function (e) {
  if (!held || !(e.buttons & 1)) return;
  var p = w.pick(e.clientX, e.clientY, 1);    // a point on the floor's top face (y = 1)
  if (p) held.setPosition(p.x, 1, p.z);
});
w.on('pointerup', function () { held = null; });
```

## 블록 엔티티

상자, 엔더 상자, 셜커 상자, 침대, 표지판, 현수막, 머리 등 자체 렌더러가 있는 블록도 월드를 불러오지 않은 상태에서, **타이틀 화면에서조차** 그려집니다.
월드가 틱하는 동안 바닐라의 클라이언트 쪽 블록 엔티티 틱이 돕니다(상자 뚜껑, 셜커 상자, 종, 마법 부여대의 책 등). 스크립트는 신호를 보낼 수 있습니다.

| 메서드 | 하는 일 |
|---|---|
| `world.setOpen(x, y, z[, open])` | 상자, 덫 상자, 엔더 상자의 뚜껑이나 셜커 상자를 열고 닫습니다(기본: 열기) |
| `world.ringBell(x, y, z[, dir])` | 종을 울립니다. `dir`은 맞은 면(`down up north south west east`, 기본값 `north`) |
| `world.blockEvent(x, y, z, id, param)` | 바닐라 블록 이벤트를 그대로 보냅니다(`setOpen` = id 1, param 1/0, `ringBell` = id 1, param은 방향) |

- 신호에는 그 자리에 블록이 있어야 하며(없으면 오류), 블록이 바뀌면 버립니다. 다시 만들어진 블록 엔티티는 최근 이벤트(블록마다 32개)를 다시 재생합니다.
- **소리**: 종과 상자류 블록은 신호마다 바닐라 소리를 **한 번** 냅니다. 틱하면서 소리를 내는 블록 엔티티(신호기 등)도 소리를 냅니다.
  소리에는 위치가 없고(거리 감쇠 없음) 블록 음량을 씁니다. `world.setMuted(true)`로 월드를 조용히 할 수 있습니다. 뷰어가 숨겨진 동안 쌓인 오래된 신호(2초 넘음)는 소리를 내지 않습니다.
- **월드를 읽는 블록 엔티티**: 가상 레벨은 뷰어 월드의 블록으로 답하므로, **신호기**는 철/금/다이아몬드/에메랄드 피라미드 위에서 빛줄기를 쏘고
  (위에 불투명한 블록이 있으면 막힘), **스포너**는 도는 몹을 보여 줍니다(`setBlock(x, y, z, 'spawner', '{SpawnData:{entity:{id:"minecraft:zombie"}}}')`).
  엔드 관문 빛줄기, 엔드 차원문, 조각된 책장, 양조기, 모닥불, 주크박스, 장식된 항아리, 시련 스포너, 금고도 그려집니다.
  프리즈머린 틀 블록이 16개 이상 있는 3×3×3 물속의 전달체는 활성화됩니다.
- **격리**: 블록 엔티티와 엔티티는 언제나 따로 떨어진 빈 가상 레벨에 있습니다. 바닐라 코드가 일으키는 이웃 갱신, 충돌 검사, 소리는 거기서 끝나므로
  실제 월드는 절대 영향을 받지 않습니다. 틱에서 예외를 던지는 블록 엔티티는 (경고와 함께) 멈추지만 그려지기는 합니다.

## 엔티티와 움직임

```js
var cow = world.spawnEntity(4.5, 1, 4.5, 'cow');
var calf = world.spawnEntity(2.5, 1, 4.5, 'cow', '{Age:-24000}');   // with NBT (SNBT)
cow.setRotation(135, 0);                 // also setPosition(x, y, z), remove()
cow.customName = 'Bessie';               // fields: customName, customNameVisible, invisible
cow.x = 5;                               // x y z yaw pitch read/write; id and type are read-only
cow.mergeNbt('{Age:-24000}');            // like /data merge entity
var nbt = cow.getNbt();                  // last seen NBT (SNBT), null before first drawn
```

- 월드마다 엔티티는 1,024개까지입니다. 그 밖의 속성 이름은 엔티티에 저장되는 자유로운 스크립트 필드입니다(32개까지, 글자는 256자까지).
- 이름이 보이는 엔티티(`customNameVisible`, 이름을 정하면 기본값 true)는 언제나 화면을 보는 이름표를 보여 줍니다.
- **NBT**: 생성 NBT와 `mergeNbt`는 실제 엔티티에 병합됩니다(현재 NBT 위에 쓰고 다시 불러옴): 새끼(`Age`), 이름(`CustomName`), 색(`Color`, `variant`), 그 밖의
  종류별 데이터. 생성 NBT는 바로 검사하고(잘못된 SNBT면 예외) 첫 프레임에 적용합니다. 나중의 잘못된 병합은 경고를 남기고 건너뜁니다.
  `setPosition`/`setRotation`이 `Pos`/`Rotation`보다 우선합니다. 병합은 16개까지 줄 세울 수 있고, 각 `{...}`는 4,096자까지입니다.
- `getNbt()`는 **마지막으로 본 값**을 돌려줍니다(첫 그리기 뒤와 병합할 때마다). 클라이언트 쪽 데이터라 서버와 다를 수 있습니다(송아지의 `Age`가 `-24000`이 아니라 `-1`로 읽힘).
- 엔티티도 월드를 불러오지 않은 상태에서 그려집니다. 가상 레벨에 필요한 레지스트리(소 변종, 피해 유형 등)는 처음에 한 번 바닐라 데이터 팩에서 뒤에서 불러옵니다(0.2–2초).
  그 전까지 엔티티는 그 프레임에서 빠지고, 블록은 바로 보입니다. 월드에 들어가거나 나갈 때마다 엔티티를 다시 만듭니다.

### 움직임

엔티티는 월드 틱 시계(`setTickRate`)에 맞춰 움직이며 틱 사이는 보간합니다. 걷는 애니메이션은 속도를 따릅니다.

```js
cow.moveTo(8, 1, 3, 40);        // over 40 ticks at constant speed (0 or less = teleport)
cow.walkTo(8, 1, 3, 2);         // at 2 blocks per second (default 2)
cow.setVelocity(0.1, 0, 0);     // blocks per tick, until stop() (at most 8)
cow.stop();                     // clears movement, path, follow …
cow.lookAt(x, y, z);            // turns only the head; setRotation makes the head follow the body again
cow.moving                      // true while moving
cow.faceMovement = false;       // by default the body turns toward the movement (40° per tick)
cow.pose = 'sleeping';          // standing, crouching, sleeping, swimming …
```

새 `moveTo`/`walkTo`/`setVelocity`는 앞의 것을 대신합니다. `setPosition`은 순간 이동하며, 진행 중인 `moveTo`는 거기서부터 이어 갑니다.

### 물리

`entity.physics = true`(기본은 꺼짐. 꺼져 있으면 엔티티는 놓인 곳에 떠 있음).

```js
var cow = w.spawnEntity(2.5, 6, 1.5, 'cow');
cow.physics = true;             // falls to the ground
cow.walkTo(8, 1, 3, 2);         // horizontal only; blocked by walls, steps up 0.6 (slabs, stairs)
cow.jump();                     // only on the ground (or in a fluid)
cow.onGround                    // true when standing
```

- 충돌 모양은 바닐라를 따르고(계단, 반 블록, 울타리 등), 충돌이 없는 블록(물, 용암, 꽃)은 지나갑니다. 엔티티 크기도 바닐라와 같습니다(소 0.9×1.4, 처음 그려지기 전에는 0.6×1.8).
- **물과 용암 속에서** 엔티티는 천천히 가라앉고(물: 속도 ×0.8, 약한 중력, 용암: ×0.5), 0.4블록보다 깊으면 바닐라 동물처럼 **떠오릅니다**.
  `entity.swim = false`면 가라앉고, `entity.inFluid`로 유체 안에 있는지 알 수 있습니다. 흐르는 유체는 엔티티를 밀고, 안에서는 걷기가 느려지므로(물은 절반, 용암은 4분의 1)
  `moveTo`/`walkTo`가 제때 도착하지 못할 수 있습니다.
- 물리가 켜져 있으면 `setVelocity`는 수평 성분만 씁니다. 무엇도 y = -64 아래로는 떨어지지 않습니다.
- **밀기**: 겹친 물리 엔티티는 바닐라처럼 서로 밀어냅니다. `entity.pushable = false`면 빠집니다(흐르는 물에도 밀리지 않음). 물리 엔티티가 256개를 넘으면 건너뜁니다.

### 경로와 AI

```js
if (cow.pathTo(9.5, 2, 2.5, 4)) { … }  // find a path and walk at 4 blocks/s (default 1.4); false if there is none
cow.navigating                          // true while following a path

var pig = w.spawnEntity(5.5, 1, 5.5, 'pig');
pig.ai = true;                          // wander: walks to random standable cells, looks around while standing
pig.aiRange = 8;                        // stays within this distance of where ai was turned on (default 16, max 32)
pig.aiSpeed = 1.4;                      // blocks per second
pig.aiSeed = 7;                         // same behaviour every time (set before ai)

wolf.follow(cow);                       // follow at 2 blocks/s, stop within 2 blocks
wolf.follow(cow, 6, 3);                 // 6 blocks/s, keep 3 blocks
cat.avoid(creeper);                     // flee at 4 blocks/s when it comes within 6 blocks
cat.avoid(creeper, 8, 5);               // within 8 blocks, at 5 blocks/s
wolf.follow(null);                      // stop (stop() too)
```

- `pathTo`와 `ai`는 **물리를 켭니다**. 경로는 수평 32블록 안의 블록 격자에서 찾습니다. 한 블록 턱은 점프하고(반 블록과 계단은 그냥 걸음), 세 블록까지 내려가는 것은 허용하며,
  물, 용암, 낭떠러지, `setViewArea` 밖은 피합니다. 40틱 동안 진전이 없는 경로는 버리고, 그러면 `ai` 엔티티는 새 목표를 고릅니다. 새 경로는 월드마다 틱당 8개까지입니다.
- **사다리, 덩굴, 비계**는 오릅니다(`entity.onLadder`). 물을 건너는 **수영**은 땅길이 없을 때만 쓰고, 용암은 절대 건너지 않습니다.
- **문**: 나무 문과 울타리 문은 엔티티 앞에서 열고 뒤에서 닫습니다(철문은 안 됨). 틈보다 몸이 넓으면(소는 0.9) 바닐라처럼 낍니다.
  한 블록보다 넓은 엔티티(파괴수 1.95)는 양옆 칸이 빈 경로로만 갑니다.
- `ai` 엔티티는 가끔 근처(6블록 안) 엔티티를 쳐다봅니다. **양**은 풀을 뜯습니다(잔디 블록 → 흙, 짧은 잔디는 사라짐. `sheep.aiEat = false`로 끔).
- `follow`/`avoid`는 10틱마다 상대 엔티티의 현재 위치로 다가가거나 멀어지도록 경로를 다시 잡고, 상대가 지워지면 멈춥니다. `ai`보다 우선합니다.
- 바닐라의 몹 목표와 길 찾기는 **쓰지 않습니다**(서버 월드가 필요함). 모든 엔티티는 같은 걷기·배회 동작에 여기 적은 것만 공유하며, 그 밖의 것은 `tick` 리스너에서 직접 하세요.

### 전투

| API | 하는 일 |
|---|---|
| `e.hurt([from[, damage]])` | 10틱 동안 빨갛게 깜빡입니다. `from`이 있으면 물리 엔티티를 그 반대쪽으로 밀쳐 냅니다. 피해 기본값은 1 |
| `e.health = 10` | 엔티티에 체력을 줍니다. 0이 되면 **쓰러졌다가 1초 뒤 사라집니다**(`e.dead`). 체력이 없는 엔티티는 죽지 않습니다 |
| `e.attackDamage = 2` | 이 엔티티가 주는 피해 |
| `e.attack(other[, speed[, reach]])` | 쫓아가서(기본 초당 4블록) 사거리(기본 1.6) 안에서 초당 한 번 때립니다. `stop()`으로 끝냅니다 |
| `e.swing([hand])` | 팔을 휘두릅니다(`'off'`는 다른 손). 팔이 있는 몹과 철 골렘에서 보입니다. `attack`이 알아서 합니다 |
| `e.tempt(mannequin, item[, speed[, distance]])` | 마네킹이 주로 쓰는 손에 그 아이템을 들고 있는 동안 따라갑니다(`mannequin.setEquipment('mainhand', 'wheat')`) |
| `e.breed(other)` | 4블록 안의 같은 종류: 둘 사이에 새끼(`{Age:-24000}`)를 만들고 돌려줍니다. 먹이 주는 단계는 없습니다 |

공격하는 동안 파괴수와 호글린은 들이받고, 북극곰은 일어서며, 워든과 삐걱이는 공격 애니메이션을 합니다. 좀비, 스켈레톤, 일리저, 좀비 피글린은
쫓는 동안 팔을 들고, 가스트와 벡스는 공격하는 얼굴/자세를 보여 줍니다.

**발사체**: `w.shoot(type, x, y, z, dx, dz[, speed[, shooter]])`(`dx, dz` 대신 방향 배열 `[dx, dy, dz]`도 됨). `w.shootArrow(...)`는 줄임입니다. 기본 속도 0.9.
포물선을 그리는 발사체에는 수평 성분이 있어야 합니다.

| 종류 | 동작 |
|---|---|
| `arrow`, `spectral_arrow`, `trident` | 포물선을 그리고 블록에 꽂힙니다. 엔티티를 맞히면(화살 2, 삼지창 8) 사라집니다 |
| `snowball`, `egg` | 부딪히면 사라집니다(맞은 엔티티는 깜빡이기만 함) |
| `small_fireball` / `fireball` | 곧게 날아갑니다(중력 없음). small: 피해 5에 떨어진 곳에 불을 붙임. large: 작은 폭발 |
| `ender_pearl` | 쏜 엔티티(마지막 인수)를 떨어진 곳으로 순간 이동시킵니다 |
| `splash_potion`, `lingering_potion`, `experience_bottle` | 부딪히면 깨집니다(효과 없음, 경험치 없음) |
| `wind_charge` | 곧게 날아갑니다. 2.5블록 안의 물리 엔티티를 바깥과 위로 밀어 냅니다(피해 없음) |
| `firework_rocket` | 곧게 날아가 25틱 뒤나 블록에 닿으면 사라집니다(입자 없음) |

**떨어진 아이템**: `w.dropItem(x, y, z, 'diamond', 3)`은 아이템 엔티티를 떨어뜨립니다(다른 엔티티와 같이 다룸). 0.75블록 안의 같은 아이템은 1초마다 합쳐집니다(64개까지).

### 마네킹

`w.spawnEntity(x, y, z, 'mannequin')`은 기능이 더 있는 플레이어 모양 엔티티를 만듭니다(다른 엔티티에는 이 기능이 없으며, 부르면 `TypeError`).
엔티티 함수(`walkTo`, `pathTo`, `physics`, `on('click')` 등)도 모두 됩니다.

```js
var m = w.spawnEntity(4.5, 1, 4.5, 'mannequin');
m.setSkin('Notch');                       // a player's skin (downloaded; default skin when offline or unknown)
m.setPose('crouching');                   // standing | crouching | swimming | fall_flying | sleeping
m.setMainHand('left');                    // left | right
m.setHiddenLayers(['cape', 'hat']);       // cape jacket left_sleeve right_sleeve left_pants_leg right_pants_leg hat
m.setDescription('Merchant');             // text under the name (null hides it)
m.setEquipment('head', 'diamond_helmet'); // head chest legs feet mainhand offhand (null removes)
m.setEquipment('chest', 'leather_chestplate', {enchanted: true, color: 0xFF3366});

m.setArmPose('right', 'bow_and_arrow');   // empty item block bow_and_arrow throw_trident crossbow_charge crossbow_hold spyglass toot_horn brush
m.setUsingItem(20);                       // using an item for 20 ticks (bow draw, crossbow charge)
m.setSitting(true);                       // seated as if riding
m.setCrouching(true);                     // model only (hitbox and eye height unchanged)
m.setWalkCycle(1.2, 1);                   // fixed walk phase and strength (0–1); no arguments = automatic
m.setHeadRotation(40, -20);               // head relative to body, ±90° each
m.setSwimAmount(1);                       // 0–1
m.swing(); m.swing('off');                // one swing (6 ticks)
m.setSwing(0.5);                          // hold the swing at a progress (0–1)
m.getMannequin();                         // current settings

m.setLimb('rightArm', 0, 0, 90);          // part, pitch, yaw, roll (degrees): head body rightArm leftArm rightLeg leftLeg
m.setLimb('leftArm', -90);                // omitted angles are 0
m.setLimb('rightArm');                    // no angles: back to vanilla animation
m.clearLimbs();
```

- 애니메이션 설정 함수에 `null`을 주면 바닐라 값으로 돌아갑니다.
- 두 겹: 애니메이션 상태 설정 함수(`setWalkCycle`, `setArmPose`, `swing` 등)는 자연스러운 바닐라 자세를 만들고, `setLimb`은 그 뒤에 어떤 자세에서든 부위의 각도를 **덮어씁니다**
  (걷기나 휘두르기의 영향을 받지 않음). 직접 애니메이션을 만들려면 매 틱 바꾸세요(`m.setLimb('rightArm', Math.sin(tick * 0.3) * 60)`).
  각도는 어깨/엉덩이 관절 기준입니다(플레이어 모델에는 팔꿈치와 무릎이 없음). 든 아이템과 갑옷도 따라갑니다.
- `setSkin`, `setPose`, `setMainHand`, `setHiddenLayers`, `setDescription`은 바닐라 마네킹 NBT로 적용되며(`getNbt()`에서 보임), 나머지는 그릴 때 적용됩니다.
- 장비는 아이템 id와 `{enchanted, color}`를 받습니다(장식이나 실제 마법 부여 목록은 없음). 모르는 아이템은 경고를 남기고 비워 둡니다.

### 광산 수레

`minecart`(와 이름이 `minecart`로 끝나는 모든 종류)는 놓인 레일을 따라 달립니다. 레드스톤 없이도 되며, 전동 레일과 감지 레일만 `setRedstone`이 필요합니다.

```js
w.fill(1, 1, 1, 5, 1, 1, 'rail');                    // without a shape, rails connect to their neighbours (straight, curves, slopes)
w.setBlock(6, 1, 1, 'rail[shape=south_west]');       // or give the shape
var cart = w.spawnEntity(1.5, 1, 1.5, 'minecart');
cart.setVelocity(0.3, 0, 0);                         // push along the rail (blocks/tick, max 0.4)
cart.railSpeed                                       // current speed
var rider = w.spawnEntity(3.5, 1, 3.5, 'mannequin');
rider.ride(cart);                                    // follows the vehicle; player shapes sit. rider.riding
rider.dismount();
```

- `shape`가 없는 레일은 이웃을 따르고, 이웃이 바뀌면 모양을 바꿉니다(전동 레일과 감지 레일은 휘지 않음). 모양을 정해 준 레일은 그대로 둡니다:
  `north_south` `east_west` `ascending_north|south|east|west` `north_east` `north_west` `south_east` `south_west`.
- 수레는 레일에 맞춰 방향을 잡고 기울며, 평평한 길에서는 조금씩 느려지고 내리막에서는 빨라지며, 오르막에서 힘이 다하면 뒤로 굴러 내려옵니다. 반대 방향 `setVelocity`로 되돌릴 수 있습니다.
- 선로 끝에서 느린 수레(틱당 0.1 미만)는 멈추고, 빠른 수레는 튀어 나가 미끄러집니다(탈선, 높은 선로에서는 떨어짐). `setPosition`으로 레일 위에 다시 놓으면 다시 달립니다.
- 부딪힌 수레끼리는 속도를 맞바꿉니다. 달리는 수레는 물리 엔티티를 밀고, 다른 엔티티는 지나갑니다.
- 전동 레일(`powered=true`)은 틱마다 0.04씩 더하고(멈춘 수레도 출발시킴), 전원이 없는 전동 레일은 수레를 멈춥니다.
- `furnace_minecart`: `cart.fuel = 200`(틱)이면 틱당 0.2로 달립니다. `chest_minecart`(27칸), `hopper_minecart`(5칸): `cart.addItem('coal', 10)`, `cart.getItems()`.
  레일 아래의 호퍼는 수레에서 꺼내 가고, 수레를 향한 호퍼는 수레를 채우며, 호퍼 수레는 1블록 안의 아이템을 줍고 바로 위 컨테이너에서 끌어옵니다.
  `tnt_minecart`는 전원이 들어온 활성화 레일 위에서 터집니다. `spawner_minecart`: `cart.spawns = 'zombie'`면 `cart.spawnDelay`틱마다(기본값 200, 최소 10) 2블록 안에 하나씩 만들고,
  그 종류가 근처(수평 6, 수직 4)에 4마리 있으면 쉽니다. `setSimulationSeed`로 생성 위치를 고정합니다.
- 없는 것: 명령 블록 광산 수레, 활성화 레일로 탑승자 내리기.

## 레드스톤

`world.setRedstone(true)`로 켭니다(기본은 꺼짐. 블록은 놓인 그대로). 이미 있는 회로를 먼저 계산하고, 그 뒤 바닐라 지연대로 월드 틱에 맞춰 돕니다.
결과는 블록 상태(`lit`, `powered`, `power`, `open`, `extended`)이므로 켜진 램프, 빛나는 가루, 열린 문이 그대로 그려집니다.

```js
w.setBlock(1, 1, 2, 'lever[face=floor,facing=north]');
w.fill(2, 1, 2, 5, 1, 2, 'redstone_wire');
w.setBlock(6, 1, 2, 'redstone_lamp');
w.setRedstone(true);

w.interact(1, 1, 2);            // like a hand click: lever toggled → dust and lamp light up. true if something happened
w.getPower(6, 1, 2);            // signal received there (0–15)
w.on('blockclick', function (e) { if (e.block) w.interact(e.x, e.y, e.z); });   // click levers, buttons, doors in the viewer
```

| 부품 | 동작 |
|---|---|
| `redstone_block`, `lever`, `*_button`, `*_pressure_plate` | 전원. 버튼은 20틱(돌) / 30틱(나무) 뒤 풀리고, 압력판은 엔티티가 올라서 있는 동안 켜집니다 |
| `redstone_torch`, `redstone_wall_torch` | 붙은 블록에 전원이 들어오면 2틱 뒤 꺼집니다(NOT). 위 블록에 강한 전원을 줍니다 |
| `redstone_wire` | 블록마다 1씩 줄어 15블록까지 가며, 한 블록씩 오르내립니다. 연결과 `power`는 알아서 갱신됩니다 |
| `repeater[facing,delay]` | `facing` 쪽에서 입력을 받아 `delay × 2`틱 뒤 앞으로 15를 냅니다 |
| `comparator[facing,mode]` | 뒤쪽 신호나 **뒤쪽 컨테이너가 찬 정도**(비면 0, 아니면 1 + 채움 × 14)를 2틱 뒤 앞으로 넘깁니다. 옆 신호가 더 세면 꺼지고(`compare`), `subtract`는 뒤 − 옆을 냅니다 |
| `observer[facing]` | 보는 블록(상태 포함)이 바뀌면 2틱 뒤 뒤쪽으로 2틱짜리 펄스를 보냅니다 |
| `hopper[facing]` | 8틱마다 위 컨테이너에서 향한 쪽 컨테이너(기본: 아래)로 아이템 하나를 옮깁니다. 전원이 들어오면 멈추고, 바로 위에 떨어진 아이템을 줍습니다 |
| `dropper`, `dispenser` | 신호가 **켜지는 순간** 4틱 뒤 앞 컨테이너로 아이템 하나를 옮기거나 아이템으로 떨어뜨립니다. **발사기**는 쓸 수 있는 아이템을 씁니다: 양동이를 붓거나 뜨고, 부싯돌과 부시나 화염구로 불을 붙이고(TNT 점화), TNT를 놓아 점화하며, 화살, 눈덩이, 달걀, 물약, 경험치 병, 돌풍구, 폭죽, 화염구를 쏩니다(위/아래를 향하면 곧게 나는 것만) |
| `rail`, `powered_rail`, `detector_rail` | 광산 수레([위](#광산-수레)). 전동 레일은 `powered=true`가 되고, 감지 레일은 수레가 올라와 있는 동안 신호를 냅니다 |
| `tnt` | 전원이 들어오고 80틱 뒤 터집니다: 약 3.4블록 안의 블록을 없애고(유체, 흑요석, 기반암 등은 제외), 범위 안의 TNT로 이어지며, 근처의 물리 엔티티를 날려 보냅니다 |
| `redstone_lamp` | 전원이 들어오면 켜지고, 끊기면 4틱 뒤 꺼집니다 |
| `*_door`, `*_trapdoor`, `*_fence_gate` | 전원이 들어오면 열립니다(문은 위아래 모두). 철문과 철 다락문은 `interact`로 열리지 않습니다 |
| `piston`, `sticky_piston` | 2틱 뒤 펴지며 블록을 12개까지 밉니다(`piston_head`가 나타남). 끈끈이 피스톤은 다시 당겨 옵니다. **슬라임과 꿀**은 붙은 블록을 끌고 갑니다(서로는 안 붙고, 바닥 블록도 붙음). 준연결성: 위 칸에서도 전원을 받습니다. 밀리는 줄 위의 엔티티도 함께 움직입니다. 옮겨진 블록은 2틱에 걸쳐 매끄럽게 미끄러집니다 |

- 강한/약한 전원은 바닐라와 같습니다. 레버와 버튼(붙은 블록), 횃불(위 블록), 중계기(앞 블록), 압력판(아래 블록), 가루(가리키는 쪽과 아래)는
  단단한 블록에 전원을 주고, 그 블록이 이웃 부품에 전원을 줍니다. 가루로 전원을 받은 블록은 다른 가루에 전원을 주지 않습니다. 어떤 블록이 전도하는지도 바닐라와 같습니다(유리, 나뭇잎, 반 블록은 전도 안 함).
- `interact(x, y, z)`: 레버를 켜고 끄고, 버튼을 누르고, 나무 문/다락문/울타리 문을 열고, 중계기 지연(1→2→3→4)과 비교기 모드를 바꿉니다. 레드스톤을 켜지 않아도 됩니다(버튼은 켜져 있을 때만 풀림).
- 무한 클럭도 됩니다(횃불이 타 버리지 않음). 틱마다 갱신 20,000개까지, 나머지는 다음 틱에 이어 합니다.
- `w.explode(x, y, z, power)`는 폭발을 일으킵니다(power는 1–8, 기본값은 TNT처럼 4). 레드스톤이 켜져 있든 아니든 됩니다.
- 없는 것: 소리 블록 소리, 햇빛 감지기, 과녁, 엔티티 수에 따른 무게 압력판(항상 15).

**컨테이너**: 상자, 덫 상자, 통, 셜커 상자(27칸), 발사기와 공급기(9칸), 호퍼와 양조기(5칸), 화로(3칸)는 비교기, 호퍼, 공급기를 위해
아이템을 담습니다. 그려지지는 않으며, 레드스톤 없이도 됩니다(아이템을 옮기는 것만 레드스톤이 필요).

```js
w.setBlock(2, 3, 1, 'chest');
w.addItem(2, 3, 1, 'wheat', 10);                    // returns how many fit
w.setItems(2, 3, 1, [{id: 'apple', count: 5}, ['stone', 64], 'stick']);
w.getItems(2, 3, 1);                                // [{id: 'minecraft:apple', count: 5}, …]
```

칸마다 64개까지입니다(아이템별 최대 묶음 크기는 무시). 블록을 바꾸면 내용물이 비워지며, 내용물은 블록 엔티티 NBT(`Items`)와 별개입니다.

## 블록 틱

`world.setBlockTicks(true)`로 켭니다(기본은 꺼짐).

```js
w.setBlockTicks(true);
w.setBlock(3, 8, 3, 'sand');            // falls one block every 2 ticks
w.setRandomTickSpeed(100);              // random tick speed (default 3 = vanilla, 0 = no growth, max 4096)
w.setSimulationSeed(7);                 // same growth order every time
```

- **떨어지는 블록**: 모래, 붉은 모래, 자갈, 콘크리트 가루, 모루, 드래곤 알은 공기, 유체, 충돌이 없는 블록을 지나 떨어집니다. 콘크리트 가루는 물에서 굳습니다. 칸 단위로 움직이지만 매끄럽게 떨어지는 것처럼 그립니다.
- **무작위 틱**(`randomTickSpeed`: 틱마다 4,096칸당 칸 수): 밀, 당근, 감자, 비트가 자라고(`age`), 사탕수수와 선인장은 3블록까지 자라며, 잔디는 흙으로 퍼지고
  덮인 잔디는 흙이 됩니다. 속도 3에서는 한 단계에 몇 분이 걸리므로 장면을 만들 때는 높이세요. 빛과 경작지 수분은 무시합니다.
- **묘목**은 나무(통나무 4–6개 줄기 + 나뭇잎)로 자랍니다. 가문비나무는 크고 원뿔 모양, 자작나무는 조금 더 크고, 나머지는 참나무 모양입니다. 자리가 없으면 기다립니다.
- **불**은 30–40틱마다 번지며 타는 이웃(판자, 통나무, 나뭇잎, 양털, 책장, 나무 계단/반 블록/울타리 등)을 태우고, 연료가 없으면 꺼지며, 물에서 꺼지고,
  네더랙 위에서는 영원히 탑니다. 무작위 틱 속도와 상관없이 탑니다.
- **나뭇잎**은 나뭇잎 6칸 안에 통나무가 없으면 썩습니다. 장식용으로는 `oak_leaves[persistent=true]`를 놓으세요.
- 없는 것: 얼음/눈 녹기, 구리 산화, 덩굴/켈프 자라기, 경작지 마르기, 2×2 나무와 아카시아/벚나무 모양, 용암으로 불나기.

## 조명

`<mc-viewer light="3d|flat|entity">`로 기본값을 정하며, 이 조명은 **화면에 고정**됩니다(카메라를 돌려도 같은 면이 밝음).
블록과 엔티티가 함께 씁니다. `3d`(기본값)는 면마다 음영이 강하고, `flat`은 더 밝고 평평합니다(엔티티가 10%쯤 더 밝아 엔티티가 많은 장면에 좋음).
`entity`는 바닐라가 인벤토리의 엔티티에 쓰는 조명입니다. (소가 어두워 보이는 것은 대부분 검고 갈색인 텍스처 때문입니다.)

**태양**: 스크립트로 정한 태양은 **월드에 고정**됩니다. 카메라를 돌리면 그늘진 면이 보입니다.

```js
w.setSun(1, 2, 0.5);            // direction the light comes from (world coordinates, any length); (0, 1, 0) = straight down
w.setSunAngle(-90, 30);         // azimuth and elevation in degrees (azimuth like yaw: 0 = +z, 90 = −x, −90 = +x; elevation 90 = overhead)
w.setFillLight(-1, 0.5, -1);    // a second light; without it every face away from the sun has the same dark level
w.setFillLight(null);
w.getSun();                     // [x, y, z] (unit length) or null
w.clearSun();                   // back to the light attribute
w.on('tick', function (e) { w.setSunAngle(-90, (e.tick % 240) * 0.75); });   // sunrise to sunset
```

- 밝기는 바닐라 셰이더를 따릅니다: `0.4 + 0.6 × (cos(sun, face) + cos(fill, face))`, 최대 1. 블록, 엔티티, 블록 엔티티, 유체 모두에 적용됩니다.
- **그림자**: `w.setShadows(true)`(기본은 꺼짐)는 해가 닿지 않는 면을 어둡게 합니다. 면의 모서리마다 검사해 섞으므로 경계가 **부드럽습니다**(반 블록 정도).
  그림자는 불투명한 온전한 블록만 드리웁니다. 엔티티 아래에는 바닐라식 둥근 **그림자**가 생기고, 그늘에 서 있으면 더 어둡게 그립니다.
  그림자는 해가 움직이거나 블록이 바뀌면 다시 계산합니다(빠르게 바뀔 때는 최대 6프레임마다). 아주 큰 월드에서 해를 매 틱 움직이면 시간이 듭니다.
- 월드의 태양은 모든 뷰어에 적용됩니다. **뷰어마다** 다른 태양을 쓰려면 카메라에 정하세요: `w.getCamera('#a').setSun(1, 1, 0)`, `.setFillLight(x, y, z)`, `.clearSun()`.
  태양을 바꿔도 월드 지오메트리를 다시 만들지 않으므로 매 틱 해도 가볍습니다.

## 유체

`'water'`, `'lava'`, `waterlogged=true` 블록, 일부만 찬 단계(`water[level=3]`)는 바닐라 유체 렌더러로 그립니다. 물은 반투명, 용암은 불투명합니다.
빛 엔진이 없으므로 언제나 최대 밝기입니다(면은 그래도 태양 공식으로 음영이 짐).

**흐름**은 기본으로 꺼져 있습니다(유체는 놓인 그대로). `world.setFluidFlow(true)`면 바닐라 규칙대로 흐릅니다(`false`면 다시 멈춤).

```js
w.setBlock(5, 3, 5, 'water');   // a source
w.setFluidFlow(true);           // falls, then spreads 7 blocks on the floor (lava 3)
```

- 물은 5틱마다, 용암은 30틱마다 나아가며, 한 걸음마다 물은 1단계, 용암은 2단계씩 낮아집니다(`water[level=1..7]`, 떨어지는 물은 `level=8`).
- 유체는 가장 가까운 낙하 지점을 향합니다. 수원을 없애면 흐름이 빠지고, 물 수원 두 개 사이의 칸은 수원이 됩니다.
- 용암이 물을 만나면: 수원 → 흑요석, 흐르는 용암 → 조약돌, 물 위로 떨어지는 용암 → 돌.
- 유체는 공기와 충돌이 없는 블록(꽃, 횃불)을 쓸어 갑니다. 단, 바닐라에서 물을 머금는 블록(표지판, 문, 사다리, 사탕수수, 현수막)은 남습니다. 바닐라에서 물을 막는 그 밖의 충돌 없는 블록은 여기서는 쓸려 갑니다.
- **물에 잠긴 블록**은 수원처럼 동작합니다. 블록은 남고 물이 흘러나오지만, 모양이 완전히 막는 면으로는 흐르지 않습니다(아래 반 블록은 옆으로만 샘).
- 월드 경계는 벽입니다. 틱마다 유체 갱신은 4,096개까지입니다.

## 알아 둘 점

- 월드는 그 뷰어가 화면에 있는 동안만 틱합니다. 뷰어가 숨겨지면 모든 것이 멈춥니다.
- 모든 시뮬레이션은 **기본으로 꺼져 있고** 월드마다 켭니다: 레드스톤 `setRedstone`, 블록 틱 `setBlockTicks`, 유체 `setFluidFlow`, 엔티티 `physics` / `ai` / `pathTo`.
- 지오메트리는 블록, 뷰 영역, 생물 군계가 바뀔 때만(바뀐 칸과 이웃만) 다시 만듭니다. 가려진 면은 건너뛰고, 모델은 렌더 타입별로 묶어 그립니다.
  원근 카메라는 시야 밖의 칸을 건너뜁니다.
- `<mc-viewer>`가 있는 문서의 스크립트는 더 큰 제한값 `maxCallMillis`, `maxStatements`, `maxHostCalls`를 받습니다([스크립트](Scripting-ko#켜기)).

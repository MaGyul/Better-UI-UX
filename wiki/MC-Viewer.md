**English** · [한국어](MC-Viewer-ko)

# MC Viewer

![A small scene in an mc-viewer](images/MC-Viewer-scene.png)

`<mc-viewer>` shows a **virtual world** that a script builds, drawn like real Minecraft: block models, textures, lighting, entity models.
Use it for Ponder-style explanations, showcases, mini scenes or small games. `/uiux open mc-viewer` opens a demo.

It needs scripting ([Scripting](Scripting)). The world belongs to the screen: it is not saved, not synced to a server, and it never touches the real game world.

## Virtual worlds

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

The world lives on the Java side; `mcv` only sends it commands, and reads such as `getBlock` are exact at once.
Errors (coordinates outside the world, an unknown block …) are thrown as JS exceptions you can `try/catch`.

| World method | What it does |
|---|---|
| `mcv.createWorld(x, y, z[, viewer])` | A new empty world. Each axis up to 512, at most 1,000,000 blocks, 8 worlds per document |
| `setBlock(x, y, z, block[, nbt])` | Block state as text (`'stone'`, `'oak_stairs[facing=east]'`, namespace optional). `nbt` is block entity data as SNBT, e.g. sign text `'{front_text:{messages:["Hello","","",""]}}'` |
| `fill(x1, y1, z1, x2, y2, z2, block[, nbt])` | Fills a box (corners included); returns the number of cells |
| `setBlocks(list)` | Many blocks in one call |
| `getBlock(x, y, z)` | `{id, block, nbt}` |
| `loadStructure(name, x, y, z)` | Places a structure file ([below](#structure-files)) |
| `size()` / `id` | `[x, y, z]` / the world number |
| `setViewArea(x1, y1, z1, x2, y2, z2)` / `clearViewArea()` | Draw and hit-test only blocks and entities inside this box |
| `setTickRate(n)` | Ticks per second. The world only ticks while its viewer is drawn on screen |
| `setBiome(id)` / `fillBiome(x1, y1, z1, x2, y2, z2, id)` / `getBiome(x, y, z)` | Biome tint ([below](#biome-tint)) |
| `setMuted(bool)` | Mute this world's sounds |

### Viewers

A script attaches a world to viewers by element id:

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

- **Each viewer has its own camera and viewport**; dragging and the wheel change only the camera of the viewer under the mouse.
  A world can be shown by several viewers; a viewer shows one world at a time (`attach` again moves it).
- Without a viewer argument, `getCamera()`, `project()`, `raycast()`, `pick()` and `ray()` use **the first viewer attached** to the world.
  Camera settings made before any viewer is attached are kept and taken over by the first viewer.
- If the document never calls `attach`, every viewer shows the first world created (a one-world screen needs no attaching).
  Once `attach` is used, a viewer left unattached shows an empty box and the document warns (useful for typos in ids).
- Ids may use letters, digits and `_ . : -` (up to 64 characters). Up to 32 viewers per document; a viewer without an id can't be addressed.
- `light="3d|flat|entity"` on the element picks the default lighting ([Lighting](#lighting)).
- Scripts don't run on the [In-Game Editor](In-Game-Editor) canvas, so a viewer shows an empty box there.

### Structure files

`world.loadStructure('name', x, y, z)` places a structure block's `.nbt` file (compressed or not) with its lowest corner at `(x, y, z)` and returns
`{size: [x, y, z], blocks, droppedNbt}`.

- **On a screen in a UI pack**, the pack is searched first, with the same rules as other pack references ([UI Packs](UI-Packs#paths-inside-a-pack)):
  `'hut'` (next to the screen file), `'../structures/house'`, `'/structures/house'` (pack root), `'packs:common/structures/tower'` (your own pack or one in `dependencies`).
  `.nbt` may be left out.
- A plain name (no `/`, `..` or `:`) not found in the pack is read from `config/better-uiux/structures/<name>.nbt`, then from the built-in structures (`demo_house`).
  Subfolders: `'castle/tower'`. Names use letters, digits and `_ . / -`; `..` and absolute paths are refused, and paths leaving the pack report "not found".
- A structure that would stick out of the world places **nothing** and throws. Existing blocks are overwritten; empty cells of the structure leave the world alone.
- Air, `structure_void`, structure blocks and jigsaw blocks are skipped. **Entities in the structure are ignored**, and rotation/mirroring is not supported.
- Block entity data is kept as SNBT up to 4,096 characters; longer data is dropped and counted in `droppedNbt`. Files: 2 MB compressed, 16 MB uncompressed, 512 per axis.
- Packs sent by a server don't carry `.nbt` files.

### Biome tint

Tinted blocks (grass, leaves, ferns, vines) and water take their colour from the biome. Without a biome they use vanilla's default green (and plains water).

```js
world.setBiome('desert');                      // whole world (namespace optional); null = back to default
world.fillBiome(0, 0, 0, 3, 1, 3, 'swamp');    // a box; later boxes win, at most 64
world.getBiome(1, 1, 1);                       // biome id or null
```

- Colours come from vanilla's tint sources, so per-biome grass, swamp and dark-forest variants and modded tints all work. An unknown biome id logs a warning and uses the default.
- Biomes are **not blended**: colours change sharply at box edges.
- Biomes apply once the virtual level is ready (about 0.2 s); frames before that use the default colour.

## Camera

The default is a Ponder-like **orthographic** (isometric) view. `cam.setProjection('perspective')` switches to perspective (`'ortho'` switches back).

```js
var cam = world.getCamera();          // or getCamera('#viewer')
cam.setProjection('perspective');
cam.setFov(60);                       // vertical field of view (10–130, default 70), perspective only
cam.setYaw(200); cam.setPitch(35);
cam.setZoom(1.5);                     // in perspective the eye moves 1.5× closer
cam.setPosition(2.5, 4, -6);          // fixed eye position (first person): yaw/pitch become the look direction
cam.get();                            // {yaw, pitch, x, y, z, zoom, fov, projection, controls, wheelZoom}
```

- **Orbit mode** (default, no `setPosition`): the eye sits at a distance where a sphere around the world (or the view area) fits on screen, and circles it by yaw/pitch.
  Dragging orbits, the wheel zooms. Pitch is clamped to ±90°, zoom to 0.05–64.
- **First-person mode** (after `setPosition`): the eye stays at that point and yaw/pitch turn it (yaw 0, pitch 0 = looking toward +z). `setPosition` is ignored in orthographic mode.
- `project()` returns the same GUI coordinates in perspective (`depth` = distance in front of the eye) and `null` for points behind the camera.
  `raycast`, hover/click and entity hits use the perspective ray.
- **Controls**: `cam.setControls('orbit')` (default: dragging always rotates), `'background'` (only drags that start on empty space rotate), `'none'`;
  `cam.setWheelZoom(false)` turns wheel zoom off so scripts get `wheel` events alone. (Scripts run on another thread, so they can't `preventDefault` the camera.)
- Translucent blocks (stained glass, ice, slime) blend correctly from any angle; name tags always face the screen.

## Events and picking

Worlds, entities and `mcv` itself are event targets:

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

| Event | When |
|---|---|
| `tick` | Every world tick (`e.tick`, `e.world`). Skipped if the script is still busy |
| `blockhover` | The block under the mouse changes (`e.block == null` when there is none) |
| `blockclick` | Pressed and released without dragging (within 4 px). Clicking empty space still sends it with `e.block == null` |
| `entityhover` / `entityclick` | The same for entities (`e.entity == null` when there is none) |
| `pointerdown` `pointermove` `pointerup` `pointerenter` `pointerleave` `wheel` | Pointer events ([below](#pointer-events)) |

- **Propagation**: an event that hit an entity goes **entity → world → `mcv`**. `e.stopPropagation()` stops it there; `e.stopImmediatePropagation()` also skips the
  remaining listeners on the same target. `e.target` is the entity hit (or the world); `e.currentTarget` and `this` are the target the listener is on.
- On an entity the names are short, like DOM elements: `click`, `pointerdown/move/up`, `wheel` (over that entity), `pointerenter`/`pointerleave` (the mouse enters or leaves it).
  `remove()` drops the entity's listeners.
- Names are case-insensitive; the same function is added only once; up to 256 listeners per target and name. An exception in one listener doesn't stop the others; it is reported afterwards.
- Block events: `{type, world, viewer, kind: 'block', x, y, z, face, block, id, button}`. Entity events: `{type, world, viewer, kind: 'entity', entity, type, x, y, z, face, button}`
  (`entity` is the entity number; `viewer` is the viewer's id or `null`). `face` is `up down north south east west`; `button` is 0 left, 1 middle, 2 right, -1 for hover.
  When an entity is closer than a block, the entity event comes and the block event at that spot reports "no block".
- **Older style**: global functions `onTick(tick, worldId)`, `onBlockHover(e)`, `onBlockClick(e)`, `onEntityHover(e)`, `onEntityClick(e)`, `onPointerDown/Move/Up/Enter/Leave(e)`, `onWheel(e)`
  are still called (before the listeners). New scripts should use listeners.

### Pointer events

Same names and fields as the browser's PointerEvent, for dragging, holding and the wheel:

| Event | When |
|---|---|
| `pointerdown` | A button is pressed over the viewer |
| `pointermove` | The pointer moved (once per frame). **While a button is held it keeps coming outside the viewer** (pointer capture) |
| `pointerup` | The button is released (also outside the viewer) |
| `pointerenter`, `pointerleave` | The pointer enters or leaves the viewer (on an entity: that entity) |
| `wheel` | The wheel turned; `e.deltaY` is positive scrolling down (100 per notch), `deltaMode` 0 |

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

- Move and wheel events are **coalesced**: if the script hasn't handled the previous one, only the latest is delivered (with `movementX/Y` and `deltaY` summed).
- Releasing after moving more than 4 px sends no `blockclick`/`entityclick` (it was a drag); `pointerup` always comes.
- Not available: touch and pen, multiple pointers, `setPointerCapture`, `preventDefault`, a capture phase.

### From screen to world and back

| Method | Returns |
|---|---|
| `world.project(x, y, z[, viewer])` | `{x, y, depth}` in GUI coordinates — place UIML elements (speech bubbles, highlights) over the world |
| `world.raycast(sx, sy[, viewer])` | The nearest block `{kind: 'block', x, y, z, face, block, id}` or entity `{kind: 'entity', entity, type, x, y, z, face}`, or `null` |
| `world.pick(sx, sy, planeY[, viewer])` | Where the ray through that screen point meets the plane `y = planeY`: `{x, y, z}` or `null` |
| `world.ray(sx, sy[, viewer])` | The ray itself `{x, y, z, dx, dy, dz}` (origin and unit direction) |

All of them return `null` while the viewer has never been drawn. `raycast` treats a block as its whole cell (stairs too); entities are hit by the bounding box of the entity as drawn.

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

## Block entities

Chests, ender chests, shulker boxes, beds, signs, banners, heads and other blocks with their own renderer are drawn — **even on the title screen**, without a world loaded.
While the world ticks, vanilla's client-side block entity ticks run (chest lids, shulker boxes, bells, the enchanting table book …). Scripts can send signals:

| Method | What it does |
|---|---|
| `world.setOpen(x, y, z[, open])` | Opens/closes a chest, trapped chest, ender chest lid or shulker box (default: open) |
| `world.ringBell(x, y, z[, dir])` | Rings a bell; `dir` is the side hit (`down up north south west east`, default `north`) |
| `world.blockEvent(x, y, z, id, param)` | Sends a raw vanilla block event (`setOpen` = id 1, param 1/0; `ringBell` = id 1, param direction) |

- Signals need a block there (otherwise an error) and are dropped when the block changes. A re-created block entity replays its recent events (32 per block).
- **Sounds**: bells and chest-like blocks play vanilla's sound **once** per signal; block entities that make sound while ticking (beacons …) play too.
  Sounds are not positional (no distance falloff) and use the Blocks volume. `world.setMuted(true)` silences the world. Old signals (over 2 s) collected while the viewer was hidden make no sound.
- **Block entities that read the world**: the virtual level answers with the viewer world's blocks, so a **beacon** shoots its beam over an iron/gold/diamond/emerald pyramid
  (an opaque block above blocks it), and a **spawner** shows its spinning mob (`setBlock(x, y, z, 'spawner', '{SpawnData:{entity:{id:"minecraft:zombie"}}}')`).
  End gateway beams, end portals, chiseled bookshelves, brewing stands, campfires, jukeboxes, decorated pots, trial spawners and vaults are drawn too;
  a conduit in a 3×3×3 of water with 16+ prismarine frame blocks becomes active.
- **Isolation**: block entities and entities always live in a separate, empty virtual level. Neighbour updates, collision checks and sounds that vanilla code triggers end there,
  so the real world is never affected. A block entity whose tick throws is stopped (with a warning) but still drawn.

## Entities and motion

```js
var cow = world.spawnEntity(4.5, 1, 4.5, 'cow');
var calf = world.spawnEntity(2.5, 1, 4.5, 'cow', '{Age:-24000}');   // with NBT (SNBT)
cow.setRotation(135, 0);                 // also setPosition(x, y, z), remove()
cow.customName = 'Bessie';               // fields: customName, customNameVisible, invisible
cow.x = 5;                               // x y z yaw pitch read/write; id and type are read-only
cow.mergeNbt('{Age:-24000}');            // like /data merge entity
var nbt = cow.getNbt();                  // last seen NBT (SNBT), null before first drawn
```

- Up to 1,024 entities per world. Other property names are free script fields stored on the entity (up to 32, text up to 256 characters).
- An entity with a name that is visible (`customNameVisible`, true by default once a name is set) shows a name tag that always faces the screen.
- **NBT**: spawn NBT and `mergeNbt` are merged into the real entity (written over its current NBT and reloaded): baby (`Age`), name (`CustomName`), colour (`Color`, `variant`) and
  other per-type data. Spawn NBT is checked at once (invalid SNBT throws) and applied on the first frame; a later invalid merge logs a warning and is skipped.
  `setPosition`/`setRotation` win over `Pos`/`Rotation`. Up to 16 merges can be queued, each `{...}` up to 4,096 characters.
- `getNbt()` returns the **last value seen** (after the first draw and after each merge). It is client-side data and can differ from a server (a calf's `Age` reads `-1`, not `-24000`).
- Entities are drawn without a world loaded too. Registries the virtual level needs (cow variants, damage types …) load from vanilla's data pack in the background the first time (0.2–2 s);
  until then entities are skipped for that frame while blocks show at once. Joining or leaving a world re-creates the entities.

### Moving

Entities move on the world tick clock (`setTickRate`), interpolated between ticks; walking animations follow the speed.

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

A new `moveTo`/`walkTo`/`setVelocity` replaces the previous one. `setPosition` teleports, and a running `moveTo` continues from there.

### Physics

`entity.physics = true` (off by default — otherwise entities float where you put them).

```js
var cow = w.spawnEntity(2.5, 6, 1.5, 'cow');
cow.physics = true;             // falls to the ground
cow.walkTo(8, 1, 3, 2);         // horizontal only; blocked by walls, steps up 0.6 (slabs, stairs)
cow.jump();                     // only on the ground (or in a fluid)
cow.onGround                    // true when standing
```

- Collision shapes are vanilla's (stairs, slabs, fences …); blocks without collision (water, lava, flowers) are passed through. Entity sizes are vanilla's (cow 0.9×1.4; 0.6×1.8 before first drawn).
- **In water and lava** entities sink slowly (water: speed ×0.8, low gravity; lava: ×0.5) and **float up** like vanilla animals when more than 0.4 blocks deep.
  `entity.swim = false` lets them sink; `entity.inFluid` tells whether they are in a fluid. Flowing fluids push them; walking is slower inside (water half, lava a quarter),
  so `moveTo`/`walkTo` may not arrive in time.
- `setVelocity` uses only the horizontal part with physics on. Nothing falls below y = -64.
- **Pushing**: physics entities that overlap push each other apart like vanilla; `entity.pushable = false` opts out (also of flowing water). Skipped above 256 physics entities.

### Paths and AI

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

- `pathTo` and `ai` **turn physics on**. Paths are searched on the block grid within 32 blocks horizontally: one-block steps are jumped (slabs and stairs just walked), drops of up to three blocks are allowed,
  water, lava, cliffs and anything outside `setViewArea` are avoided. A path that makes no progress for 40 ticks is dropped; an `ai` entity then picks a new goal. At most 8 new paths per world per tick.
- **Ladders, vines and scaffolding** are climbed (`entity.onLadder`). **Swimming** across water is used only when there is no land path; lava is never crossed.
- **Doors**: wooden doors and fence gates are opened in front of the entity and closed behind it (iron doors aren't). Bodies wider than the gap (a cow at 0.9) get stuck as in vanilla;
  entities wider than one block (ravager 1.95) only take paths with free cells on both sides.
- `ai` entities look at nearby entities (within 6 blocks) now and then; **sheep** eat grass (grass block → dirt, short grass disappears; `sheep.aiEat = false` turns that off).
- `follow`/`avoid` re-path every 10 ticks toward or away from the other entity's current position and stop when it is removed. They take precedence over `ai`.
- Vanilla's mob goals and pathfinding are **not used** (they need a server world). Every entity shares the same walk-and-wander behaviour plus what is listed here; anything else is up to your `tick` listener.

### Combat

| API | What it does |
|---|---|
| `e.hurt([from[, damage]])` | Flashes red for 10 ticks; with `from`, knocks a physics entity away from it. Damage defaults to 1 |
| `e.health = 10` | Gives the entity health; at 0 it **falls over and disappears after a second** (`e.dead`). Entities without health never die |
| `e.attackDamage = 2` | Damage this entity deals |
| `e.attack(other[, speed[, reach]])` | Chases (default 4 blocks/s) and hits once per second within reach (default 1.6). `stop()` ends it |
| `e.swing([hand])` | Swings the arm (`'off'` for the other hand). Visible on mobs with arms and iron golems; done automatically by `attack` |
| `e.tempt(mannequin, item[, speed[, distance]])` | Follows while the mannequin holds that item in its main hand (`mannequin.setEquipment('mainhand', 'wheat')`) |
| `e.breed(other)` | Same type within 4 blocks: spawns a baby (`{Age:-24000}`) between them and returns it. There is no feeding step |

While attacking, ravagers and hoglins ram, polar bears rear up, wardens and creakings play their attack animations; zombies, skeletons, illagers and zombified piglins raise their arms
while chasing, and ghasts and vexes show their attack face/pose.

**Projectiles**: `w.shoot(type, x, y, z, dx, dz[, speed[, shooter]])` (or a direction array `[dx, dy, dz]` in place of `dx, dz`); `w.shootArrow(...)` is a shortcut. Default speed 0.9.
Arcing projectiles need a horizontal component.

| Type | Behaviour |
|---|---|
| `arrow`, `spectral_arrow`, `trident` | Arc, stick in blocks; hit entities (arrow 2, trident 8) and disappear |
| `snowball`, `egg` | Disappear on impact (the entity hit only flashes) |
| `small_fireball` / `fireball` | Fly straight (no gravity); small: 5 damage and sets fire where it lands; large: small explosion |
| `ender_pearl` | Teleports the shooter (last argument) to where it lands |
| `splash_potion`, `lingering_potion`, `experience_bottle` | Break on impact (no effects, no XP) |
| `wind_charge` | Flies straight; pushes physics entities within 2.5 blocks out and up (no damage) |
| `firework_rocket` | Flies straight and disappears after 25 ticks or on a block (no particles) |

**Dropped items**: `w.dropItem(x, y, z, 'diamond', 3)` drops an item entity (handled like any entity). Matching items within 0.75 blocks merge every second (up to 64).

### Mannequins

`w.spawnEntity(x, y, z, 'mannequin')` creates a player-shaped entity with extra functions (other entities don't have them — calling one throws `TypeError`).
All entity functions (`walkTo`, `pathTo`, `physics`, `on('click')` …) still work.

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

- Passing `null` to the animation setters returns them to vanilla's value.
- Two layers: the animation-state setters (`setWalkCycle`, `setArmPose`, `swing` …) produce natural vanilla poses; `setLimb` **overrides** a part's angles afterwards
  for any pose, unaffected by walking or swinging. Change it every tick for your own animation (`m.setLimb('rightArm', Math.sin(tick * 0.3) * 60)`).
  Angles are at the shoulder/hip joint (the player model has no elbows or knees); held items and armour follow.
- `setSkin`, `setPose`, `setMainHand`, `setHiddenLayers` and `setDescription` are applied as vanilla mannequin NBT (visible in `getNbt()`); the rest is applied when drawing.
- Equipment takes an item id with `{enchanted, color}` (no trims or real enchantment lists). Unknown items log a warning and stay empty.

### Minecarts

`minecart` (and every type ending in `minecart`) rides rails it stands on — without redstone; only powered and detector rails need `setRedstone`.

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

- Rails without `shape` follow their neighbours and re-shape when they change (powered and detector rails don't curve); given shapes are kept:
  `north_south` `east_west` `ascending_north|south|east|west` `north_east` `north_west` `south_east` `south_west`.
- Carts align with and tilt on the rail, slow slightly on flat track, speed up downhill and roll back when a climb runs out. A reverse `setVelocity` turns them around.
- At the end of the track slow carts (under 0.1/tick) stop; fast ones fly off and slide (derail, falling from raised track). Put back on a rail with `setPosition`, they ride again.
- Colliding carts swap speeds. Moving carts push physics entities; other entities are passed through.
- Powered rails (`powered=true`) add 0.04 per tick (and start standing carts); unpowered ones stop carts.
- `furnace_minecart`: `cart.fuel = 200` (ticks) drives it at 0.2/tick. `chest_minecart` (27 slots), `hopper_minecart` (5): `cart.addItem('coal', 10)`, `cart.getItems()`;
  hoppers under the rail take from them, hoppers facing them fill them, hopper carts pick up items within 1 block and pull from a container right above.
  `tnt_minecart` explodes on a powered activator rail. `spawner_minecart`: `cart.spawns = 'zombie'` spawns one every `cart.spawnDelay` ticks (default 200, min 10) within 2 blocks,
  resting while 4 of that type are near (6 horizontal, 4 vertical); `setSimulationSeed` fixes the spots.
- Not available: command block minecarts, activator rails dismounting riders.

## Redstone

`world.setRedstone(true)` turns it on (off by default — blocks stay as placed). Existing circuits are evaluated first, then they run on the world tick with vanilla delays.
Results are block states (`lit`, `powered`, `power`, `open`, `extended`), so lit lamps, glowing dust and open doors are drawn as such.

```js
w.setBlock(1, 1, 2, 'lever[face=floor,facing=north]');
w.fill(2, 1, 2, 5, 1, 2, 'redstone_wire');
w.setBlock(6, 1, 2, 'redstone_lamp');
w.setRedstone(true);

w.interact(1, 1, 2);            // like a hand click: lever toggled → dust and lamp light up. true if something happened
w.getPower(6, 1, 2);            // signal received there (0–15)
w.on('blockclick', function (e) { if (e.block) w.interact(e.x, e.y, e.z); });   // click levers, buttons, doors in the viewer
```

| Component | Behaviour |
|---|---|
| `redstone_block`, `lever`, `*_button`, `*_pressure_plate` | Power sources. Buttons release after 20 (stone) / 30 (wood) ticks; plates are on while an entity stands on them |
| `redstone_torch`, `redstone_wall_torch` | Turns off 2 ticks after its support is powered (NOT); strongly powers the block above |
| `redstone_wire` | Loses 1 per block over 15 blocks, climbs up/down one block; connections and `power` update automatically |
| `repeater[facing,delay]` | Takes input from the `facing` side, outputs 15 forward after `delay × 2` ticks |
| `comparator[facing,mode]` | Passes the rear signal, or **how full the rear container is** (0 if empty, else 1 + fill × 14), forward after 2 ticks. A stronger side signal turns it off (`compare`); `subtract` outputs rear − side |
| `observer[facing]` | When the watched block (state included) changes, sends a 2-tick pulse backwards after 2 ticks |
| `hopper[facing]` | Every 8 ticks moves one item from the container above into the one it faces (default down); stops while powered; picks up dropped items right above |
| `dropper`, `dispenser` | On a **rising** signal, after 4 ticks moves one item into the container in front (or drops it as an item). A **dispenser** uses usable items: pours/scoops buckets, lights fire with flint and steel or fire charges (ignites TNT), places and lights TNT, and shoots arrows, snowballs, eggs, potions, XP bottles, wind charges, fireworks and fire charges (facing up/down: only straight-flying ones) |
| `rail`, `powered_rail`, `detector_rail` | Minecarts ([above](#minecarts)). Powered rails become `powered=true`; detector rails output while a cart is on them |
| `tnt` | Explodes 80 ticks after being powered: removes blocks within ~3.4 blocks (not fluids, obsidian, bedrock …), chains to TNT in range, flings nearby physics entities |
| `redstone_lamp` | On when powered, off 4 ticks after |
| `*_door`, `*_trapdoor`, `*_fence_gate` | Open when powered (doors as both halves). Iron doors and trapdoors don't open with `interact` |
| `piston`, `sticky_piston` | Extends after 2 ticks pushing up to 12 blocks (`piston_head` appears); sticky pistons pull back. **Slime and honey** drag attached blocks (not each other; floor blocks stick too). Quasi-connectivity: powered from the cell above as well. Entities on a pushed line move along. Moved blocks slide smoothly over 2 ticks |

- Strong/weak power is vanilla's: levers and buttons (attached block), torches (block above), repeaters (block in front), plates (block below) and dust (pointed and below)
  power solid blocks, which power neighbouring components; blocks powered by dust don't power other dust. Which blocks conduct is vanilla's (glass, leaves, slabs don't).
- `interact(x, y, z)`: toggles levers, presses buttons, opens wooden doors/trapdoors/gates, cycles repeater delay (1→2→3→4) and comparator mode. Works without redstone on (buttons only release with it on).
- Endless clocks work (no torch burnout). Up to 20,000 updates per tick; the rest continue next tick.
- `w.explode(x, y, z, power)` makes an explosion (power 1–8, default 4 like TNT), redstone on or not.
- Not available: note block sounds, daylight sensors, targets, weighted plates by entity count (always 15).

**Containers** — chests, trapped chests, barrels, shulker boxes (27 slots), dispensers and droppers (9), hoppers and brewing stands (5), furnaces (3) — hold items for
comparators, hoppers and droppers. They aren't drawn and work without redstone (only moving items needs it).

```js
w.setBlock(2, 3, 1, 'chest');
w.addItem(2, 3, 1, 'wheat', 10);                    // returns how many fit
w.setItems(2, 3, 1, [{id: 'apple', count: 5}, ['stone', 64], 'stick']);
w.getItems(2, 3, 1);                                // [{id: 'minecraft:apple', count: 5}, …]
```

Up to 64 per slot (per-item stack sizes are ignored). Replacing the block clears the contents; they are separate from block entity NBT (`Items`).

## Block ticks

`world.setBlockTicks(true)` turns them on (off by default).

```js
w.setBlockTicks(true);
w.setBlock(3, 8, 3, 'sand');            // falls one block every 2 ticks
w.setRandomTickSpeed(100);              // random tick speed (default 3 = vanilla, 0 = no growth, max 4096)
w.setSimulationSeed(7);                 // same growth order every time
```

- **Falling blocks**: sand, red sand, gravel, concrete powder, anvils, dragon eggs fall through air, fluids and blocks without collision; concrete powder hardens in water.
  They move cell by cell but are drawn falling smoothly.
- **Random ticks** (`randomTickSpeed` cells per 4,096 per tick): wheat, carrots, potatoes and beetroots grow (`age`), sugar cane and cactus grow to 3 blocks, grass spreads to dirt and
  covered grass turns to dirt. At speed 3 a stage takes minutes, so raise it for scenes. Light and farmland moisture are ignored.
- **Saplings** grow into trees (4–6 log trunk + leaves): spruce tall and conical, birch a bit taller, the rest oak-shaped. They wait if there is no room.
- **Fire** spreads every 30–40 ticks, burning flammable neighbours (planks, logs, leaves, wool, bookshelves, wooden stairs/slabs/fences …), dies out without fuel, goes out in water,
  burns forever on netherrack. It burns regardless of random tick speed.
- **Leaves** without a log within 6 leaves decay; place `oak_leaves[persistent=true]` for decoration.
- Not available: ice/snow melting, copper oxidation, vine/kelp growth, farmland drying, 2×2 trees and acacia/cherry shapes, lava starting fires.

## Lighting

`<mc-viewer light="3d|flat|entity">` sets the default, which is **fixed to the screen** (the same faces stay lit when the camera turns).
Blocks and entities share it: `3d` (default) has strong per-face shading, `flat` is brighter and flatter (entities about 10 % brighter, good for entity-heavy scenes),
`entity` is the light vanilla uses for entities in the inventory. (A dark-looking cow is mostly its black-and-brown texture.)

**Sun**: a script-set sun is **fixed to the world** — turning the camera shows the shaded side.

```js
w.setSun(1, 2, 0.5);            // direction the light comes from (world coordinates, any length); (0, 1, 0) = straight down
w.setSunAngle(-90, 30);         // azimuth and elevation in degrees (azimuth like yaw: 0 = +z, 90 = −x, −90 = +x; elevation 90 = overhead)
w.setFillLight(-1, 0.5, -1);    // a second light; without it every face away from the sun has the same dark level
w.setFillLight(null);
w.getSun();                     // [x, y, z] (unit length) or null
w.clearSun();                   // back to the light attribute
w.on('tick', function (e) { w.setSunAngle(-90, (e.tick % 240) * 0.75); });   // sunrise to sunset
```

- Brightness follows vanilla's shader: `0.4 + 0.6 × (cos(sun, face) + cos(fill, face))`, at most 1. Blocks, entities, block entities and fluids all receive it.
- **Shadows**: `w.setShadows(true)` (off by default) darkens faces the sun can't reach. Each face corner is tested and blended, so edges are **soft** (about half a block).
  Only opaque full blocks cast shadows. Entities get vanilla's round **shadow** under them and are drawn darker when standing in shade.
  Shadows are recomputed when the sun moves or blocks change (at most every six frames during rapid changes) — moving the sun every tick in a huge world costs time.
- A world's sun applies to every viewer. For a **per-viewer** sun, set it on the camera: `w.getCamera('#a').setSun(1, 1, 0)`, `.setFillLight(x, y, z)`, `.clearSun()`.
  Changing the sun doesn't rebuild the world's geometry, so it is cheap every tick.

## Fluids

`'water'`, `'lava'`, `waterlogged=true` blocks and partial levels (`water[level=3]`) are drawn by vanilla's fluid renderer: water translucent, lava opaque.
There is no light engine, so they are always at full brightness (faces still shade by the sun formula).

**Flow** is off by default (fluids stay as placed). `world.setFluidFlow(true)` makes them flow by vanilla rules (`false` freezes them again):

```js
w.setBlock(5, 3, 5, 'water');   // a source
w.setFluidFlow(true);           // falls, then spreads 7 blocks on the floor (lava 3)
```

- Water advances every 5 ticks, lava every 30; each step lowers water by 1 and lava by 2 levels (`water[level=1..7]`, falling water `level=8`).
- Fluids head for the nearest drop; removing the source drains the flow; a cell between two water sources becomes a source.
- Lava meeting water: source → obsidian, flowing → cobblestone, lava falling onto water → stone.
- Fluids wash away air and blocks without collision (flowers, torches), except blocks that hold water in vanilla (signs, doors, ladders, sugar cane, banners). Other collision-less blocks that block water in vanilla are still washed away.
- **Waterlogged blocks** act as sources: the block stays and water flows out, but not through a face the shape fully closes (a bottom slab leaks sideways only).
- The world edge is a wall. Up to 4,096 fluid updates per tick.

## Good to know

- The world only ticks while its viewer is on screen; a hidden viewer pauses everything.
- All simulations are **off by default** and turned on per world: redstone `setRedstone`, block ticks `setBlockTicks`, fluids `setFluidFlow`, entities `physics` / `ai` / `pathTo`.
- Geometry is rebuilt only when blocks, the view area or biomes change (only the changed cells and neighbours), hidden faces are skipped, and models are batched per render type;
  perspective cameras skip cells outside the view.
- Scripts in documents with `<mc-viewer>` get the larger limits `maxCallMillis`, `maxStatements` and `maxHostCalls` ([Scripting](Scripting#turning-it-on)).

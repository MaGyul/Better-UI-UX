# 스크립트 내장 모듈 (`require('uiux:...')`)

게임 API 는 전역에 깔리지 않는다. 화면(`.uijs`)마다 필요한 모듈만 `require` 로 불러 쓴다.
모듈은 처음 불러올 때 그 문서 전용으로 연결되고, 문서가 닫히면 함께 정리된다(구독, 리스너, 핸들).
구현 계획과 진행 상황은 [script-modules-plan.md](script-modules-plan.md), 스크립트 전반은 [scripting.md](scripting.md).

```js
const player = require('uiux:player');      // 이름공간:이름 → 내장 모듈
const util = require('./lib/util.js');      // 그 밖은 지금처럼 팩 안의 파일

player.on('change', (p) => { /* ... */ });
```

> 현재 상태: `uiux:screen`, `uiux:game`, `uiux:text`, `uiux:sound`(M1), `uiux:options`, `uiux:keybinds`, `uiux:clipboard`(M2), `uiux:worlds`, `uiux:servers`(M3), `uiux:player`, `uiux:item`, `uiux:inventory`(M4), `uiux:hud`, `uiux:chat`, `uiux:advancements`(M5), `uiux:display`(F13c) 가 있다. 나머지 모듈은 단계별로 추가된다(아래 목록과 계획 문서의 진행 현황 참고).
> 다른 모드는 `UiApi.registerScriptModule` 로 자기 모듈을 추가할 수 있다. 바닐라 화면 대체는 [screen-replace.md](screen-replace.md).

## 데모

`/uiux open better_uiux:api_demo` 로 모든 모듈을 직접 불러 보는 데모 팩을 연다(`config.toml` 의 `[scripting] enabled = true` 가 필요하다).
페이지마다 필요한 모듈만 `require` 하고, 버튼에 적힌 코드를 누르면 결과가 나온다. 실시간 값(`player` 의 `change`, `servers` 의 `ping`,
`chat` 의 `message`, `screen` 의 `resize`)은 이벤트로 바뀐다. 소스는 `backend-mc26/src/main/resources/uiux/api_demo/` 에 있다
(`assets/js/<페이지>.uijs` 가 그 페이지의 예제, `assets/js/lib/demo.js` 가 공통 도우미, 문구는 팩의 `lang/`).
게임테스트 `ApiDemoClientGameTest` 가 모든 페이지를 열고, 화면을 바꾸지 않는 버튼을 눌러 결과를 확인한다.

> `require('./...')` 의 기준은 브라우저 모듈과 같다: `<script src>` 파일 안에서는 그 파일의 폴더, 인라인 `<script>` 는 문서 폴더, 모듈 안에서는 그 모듈 파일의 폴더.
> 그래서 `assets/js/page.uijs` 는 같은 폴더의 도우미를 `require('./lib/demo.js')` 로 부른다([scripting.md](scripting.md#모듈require과-worker)).

## 이름과 불러오기

- 이름은 `이름공간:이름`이다. 이름공간은 소문자·숫자·`_ . -`(최대 32자)이고, 이름은 그에 더해 `/`(최대 64자)를 쓸 수 있다.
- 같은 문서 안에서는 어디서 불러도 같은 객체다(문서 스크립트, 팩 안의 다른 모듈 모두).
- 없는 모듈은 `NotFoundError`, 막힌 모듈은 `SecurityError`(둘 다 `DOMException`)를 던진다.
- 함수 호출이 잘못된 인자를 받으면 `TypeError`, 모듈 안 오류는 `OperationError`(자세한 내용은 로그에만 남는다).
- 스크립트가 한도 초과로 다시 시작돼도 모듈 연결(구독, 핸들)은 유지된다. 다시 `require` 하면 같은 연결을 쓴다.
- Worker 안에서는 내장 모듈을 쓸 수 없다(불러오면 오류).

## 나중에 끝나는 호출 (Promise)

언어 바꾸기, 리소스 팩 적용, 키 입력 기다리기처럼 시간이 걸리는 함수는 `Promise` 를 돌려준다. `await` 로 기다리면 된다.

```js
await options.setLanguage('ko_kr');      // 리소스를 다시 읽을 때까지
const key = await keybinds.capture();     // 다음 키 입력
```

실패하면 Promise 가 `DOMException`(또는 TypeError)으로 거부된다. 모드가 만드는 모듈은 `ctx.async()` 의 `marker()` 를 돌려주고 나중에 `resolve`/`reject` 한다.

## 이벤트

모듈 객체는 `on(type, fn)` / `off` / `once` / `addEventListener` / `removeEventListener` / `removeAllListeners` 를 가진다.
이벤트 이름은 대소문자를 구분하지 않는다. 리스너의 `this` 는 모듈 객체이고, 인자는 이벤트 내용(보통 객체)이다.
리스너가 던진 오류는 콘솔에 보이고 다른 리스너는 계속 불린다.

## 권한

| 등급 | 뜻 | 서버가 연 화면 |
|---|---|---|
| READ | 조회와 무해한 동작(UI 소리, 화면 안 이동) | 쓸 수 있다 |
| WRITE | 게임 상태를 바꾸거나 밖으로 나가는 동작(설정 저장, 접속, 채팅/명령 보내기) | `require` 하는 순간 `SecurityError` |

- READ 모듈 안에 WRITE 함수가 있을 수 있다(예: `uiux:hud.hide`). 서버가 연 화면에서 그 함수만 `SecurityError` 다.
- 사용자는 `config.toml` 의 `[scripting] modules` 로 고를 수 있다:

```toml
[scripting]
modules = "*"                 # 전부(기본)
# modules = "uiux:*, -uiux:chat"   # uiux 이름공간 전부, 단 chat 은 막기
# modules = ""                # 전부 막기
```

## 모듈 목록

| 모듈 | 등급 | 단계 | 상태 |
|---|---|---|---|
| `uiux:screen` | READ (`press` 는 WRITE) | M1 | 있음 |
| `uiux:game` | WRITE | M1 | 있음 |
| `uiux:text` | READ | M1 | 있음 |
| `uiux:sound` | READ | M1 | 있음 |
| `uiux:options` | WRITE | M2 | 있음 |
| `uiux:keybinds` | WRITE | M2 | 있음 |
| `uiux:clipboard` | WRITE | M2 | 있음 |
| `uiux:worlds` | WRITE | M3 | 있음 |
| `uiux:servers` | WRITE | M3 | 있음 |
| `uiux:player` | READ | M4 | 있음 |
| `uiux:item` | READ | M4 | 있음 |
| `uiux:inventory` | WRITE | M4 | 있음 |
| `uiux:hud` | READ (`hide`/`show` 는 WRITE) | M5 | 있음 |
| `uiux:chat` | WRITE | M5 | 있음 |
| `uiux:advancements` | READ | M5 | 있음 |
| `uiux:display` | READ (`show` 와 표시물의 `move`/`set`/`close` 는 WRITE) | F13c | 있음 |

## `uiux:screen` (READ)

스크립트가 있는 화면 자신.

| 멤버 | 뜻 |
|---|---|
| `info` | `{id, replaces, title, width, height, pause, open}`. `replaces` 는 대신하고 있는 원래 화면 id(대체 화면이 아니면 null) |
| `id`, `replaces`, `width`, `height` | `info` 의 같은 이름 값 |
| `back()` | 원래 화면이 닫히던 대로 닫는다(부모 화면으로, 게임으로) |
| `close()` | 화면을 닫는다(월드 밖이면 타이틀 화면이 다시 열린다) |
| `open(ref)` | 다른 화면을 연다: 팩 화면 id(`packs:x/y`) 또는 이 문서 기준 상대 경로(`./other.uiml`). 닫으면 이 화면으로 돌아온다 |
| `on('vanilla', f)` | 원래 화면의 위젯·목록 줄 구성이 바뀔 때(월드 목록을 다 읽음, 서버 추가·삭제). `vanilla()` 로 다시 읽어 줄을 만든다 |
| `vanillaValue(path)` | 원래 화면의 값 하나(`'tabs.size'`, `'tabs.0.type'`, `'selectedTab.title'`): 글자, 숫자, 참/거짓, 열거형 이름, 아이템 id, 목록(두 단계까지). 그 밖은 `null` |
| `vanilla()` | 대체한 원래 화면의 위젯과 목록 줄: `{widgets: [{index, type, kind, key, text, active, visible, x, y, width, height, list, entry, value}], entries: [{index, type, list, label, x, y, width, height}]}`. 목록의 줄을 `vanilla="index:n"` / `vanilla="entry:n"` 요소로 만들 때 쓴다(`kind`: list, slider, edit, checkbox, cycle, icon, button, text, other). 대체 화면이 아니면 `null` |
| `foreignWidgets()` | 다른 모드가 원래 화면에 붙인 위젯 `[{id, mod, kind, text, key, active, x, y, width, height}]`. `kind` 는 button, checkbox, slider, edit, other |
| `press(id)` | 외래 위젯 하나를 누른다. 눌렀으면 true. **WRITE**: 서버가 연 화면에서는 SecurityError |
| 이벤트 `resize` | `{width, height}` |
| 이벤트 `foreign` | 외래 위젯 목록이 바뀌었을 때(창 크기 변경 등) 새 목록 |

## `uiux:game` (WRITE)

| 멤버 | 뜻 |
|---|---|
| `info` | `{version, launchedVersion, inWorld, singleplayer, multiplayerServer, demo, multiplayerAllowed, paused, versionText}`. `versionText` 는 타이틀 화면 왼쪽 아래 글자(`Minecraft 26.3 (Modded)` 처럼 바닐라와 같다) |
| `splash()` | 타이틀 화면의 스플래시 문구. 대체한 원래 타이틀 화면이 고른 것과 같다. 옵션에서 껐으면 `null` |
| `screens()` | 열 수 있는 바닐라 화면 id 목록 |
| `openScreen(id)` | 화면을 연다. 바닐라 id(`minecraft:options` ...)면 대체 팩이 있을 때 그 화면이, 팩 화면 id(`packs:x`)면 그 화면이 열린다. 닫으면 지금 화면으로 돌아온다 |
| `openVanilla(id)` | 대체하지 않은 원래 바닐라 화면을 연다(아직 다시 만들지 않은 하위 화면) |
| `resume()` | 화면을 닫고 게임으로 돌아간다(월드 안에서) |
| `disconnect()` | 월드나 서버에서 나간다 |
| `quit()` | 게임을 끈다 |
| `openLink(url)` | 바닐라 확인 창을 거쳐 http/https 링크를 연다 |
| `openFolder(name)` | 게임 폴더를 연다: `screenshots`, `resourcepacks`, `saves`, `uiuxpacks`, `shaderpacks`, `logs` |

## `uiux:text` (READ)

| 멤버 | 뜻 |
|---|---|
| `translate(key, ...args)` | 게임 번역(`%s` 인자 포함). 모르는 키면 키 그대로 |
| `has(key)` | 번역 키가 있는가 |
| `format(text)` | `§` 서식 문자열이나 JSON 텍스트 컴포넌트(객체 또는 JSON 문자열) → 조각 목록 `[{text, color, bold, italic, underlined, strikethrough, obfuscated, font}]`. `color` 는 `#RRGGBB` 또는 null |
| `strip(text)` | 서식 코드를 지운 글자 |
| `width(text)` | 게임 글꼴로 그린 너비(px) |

## `uiux:sound` (READ)

| 멤버 | 뜻 |
|---|---|
| `play(id, {volume, pitch})` | UI 소리를 낸다. `volume` 0~1, `pitch` 0.5~2. 리소스 팩의 소리도 이름으로 낼 수 있다 |
| `click()` | 바닐라 버튼 클릭 소리 |

문서마다 1초에 20번까지 낼 수 있다(넘으면 QuotaExceededError).

## `uiux:options` (WRITE)

게임 설정. 바닐라 옵션 화면이 쓰는 값을 그대로 읽고 바꾸며, 바꾸면 게임에 바로 적용된다.
옵션 키는 `Options` 의 필드 이름(`renderDistance`, `fov`, `entityShadows` ...)이고, 소리 크기는 `sound:<종류>`(`sound:master`, `sound:music` ...)다.

| 멤버 | 뜻 |
|---|---|
| `categories()` | `[{id, title}]`: `video`, `sound`, `chat`, `mouse`, `accessibility`, `font` |
| `list(category)` | 범주의 항목(바닐라 화면과 같은 순서). `video` 는 항목에 `group`(quality, display, preference)이 붙는다 |
| `get(key)` | 항목 하나 |
| `set(key, value)` | 값을 바꾼다. boolean 은 true/false, enum 은 번호, range 는 정수, slider 는 실제 값. 바뀐 항목을 돌려준다 |
| `cycle(key, dir)` | boolean/enum 을 다음 값으로(`dir = -1` 이면 앞으로) |
| `setSlider(key, pos)` | range/slider 를 0~1 위치로 |
| `save()` | `options.txt` 에 저장(대체한 옵션 화면은 닫힐 때 바닐라처럼 저장된다) |
| `languages()` / `setLanguage(code)` | 언어 목록 `[{code, name, region, label, selected}]` / 언어를 바꾸고 리소스를 다시 읽는다(Promise) |
| `resourcePacks()` / `setResourcePacks(ids)` | `{available: [{id, title, description, compatible, required, fixed}], selected: [...]}` / 켤 팩을 아래→위 순서로 정하고 다시 읽는다(Promise, 필수 팩은 항상 켜진다) |
| `modelParts()` / `setModelPart(id, on)` | 스킨 부위 `[{id, label, enabled}]` |
| 이벤트 `change` | 이 모듈로 바꾼 항목 |

항목: `{key, caption, label, type, value, values?, valueLabel?, min?, max?, slider?, tooltip, group?}`.

- `type` 은 다음 중 하나다.
  - `boolean`
  - `enum`: `value` 는 `values` 의 번호, `values` 는 `[{index, label}]`
  - `range`: 정수, `min`, `max`
  - `slider`: `slider` 는 0~1 위치, `value` 는 실제 값
- `label` 은 바닐라 버튼에 보이는 글자다(예: "Entity Shadows: ON").

## `uiux:keybinds` (WRITE)

| 멤버 | 뜻 |
|---|---|
| `list()` | `[{id, label, category, categoryLabel, key, keyLabel, defaultKey, isDefault, unbound, conflict}]`(바닐라 조작 화면 순서) |
| `set(id, key)` | 키를 바꾼다: `set('key.jump', 'key.keyboard.space')`. 키 이름은 options.txt 와 같고 `key.keyboard.unknown` 은 할당 해제 |
| `reset(id)` / `resetAll()` | 기본 키로 |
| `capture()` | 이 화면에서 다음에 누르는 키나 마우스 버튼의 이름(Promise). Esc 는 `key.keyboard.unknown`. 다시 부르면 앞의 것은 AbortError |
| `cancelCapture()` | 기다리기 취소 |
| 이벤트 `change` | 바뀐 항목(`resetAll` 은 `{all: true}`) |

## `uiux:clipboard` (WRITE)

| 멤버 | 뜻 |
|---|---|
| `read()` | 클립보드의 글자(최대 32,768자) |
| `write(text)` | 클립보드에 글자를 넣는다(최대 32,768자) |

## `uiux:worlds` (WRITE)

싱글플레이 월드. 지우기는 확인 창을 띄우지 않으므로 화면이 먼저 물어봐야 한다.

| 멤버 | 뜻 |
|---|---|
| `list()` | 월드 목록(Promise, 최근에 한 것 먼저). 항목은 아래 표 |
| `play(id)` | 월드에 들어간다 |
| `create()` | 바닐라 월드 생성 화면을 연다(닫으면 지금 화면으로) |
| `edit(id)` | 바닐라 월드 편집 화면을 연다 |
| `rename(id, name)` | 표시 이름을 바꾼다(Promise) |
| `backup(id)` | 백업을 만든다(Promise: 백업 크기 바이트) |
| `delete(id)` | 월드를 지운다(Promise). 되돌릴 수 없다 |

`list()` 항목의 필드:

| 필드 | 뜻 |
|---|---|
| `id` | 월드 폴더 이름 |
| `name` | 표시 이름 |
| `lastPlayed` | 마지막으로 플레이한 시각(ms) |
| `gameMode` / `gameModeLabel` | 게임 모드 id / 표시 문구 |
| `hardcore`, `commands` | 하드코어인지, 명령어를 쓸 수 있는지 |
| `version` | 월드 버전 |
| `info` | 바닐라 목록에 보이는 설명 줄 |
| `locked`, `compatible`, `experimental`, `needsConversion` | 상태 |
| `canEdit`, `canDelete` | 편집·삭제 가능 여부 |
| `icon` | `<image src>` 에 쓸 텍스처 id(없으면 null) |

## `uiux:servers` (WRITE)

멀티플레이 서버 목록(servers.dat).

| 멤버 | 뜻 |
|---|---|
| `list()` | 서버 목록. 항목은 아래 표 |
| `add(name, ip)` / `edit(index, name, ip)` / `remove(index)` / `move(from, to)` | 목록 고치기(바로 저장) |
| `ping(index)` / `pingAll()` | 핑. 결과는 `ping` 이벤트(항목 하나) |
| `lan(on)` | LAN 월드 찾기 켜기/끄기. 찾으면 `lan` 이벤트(`[{motd, address}]`). 네트워크가 막혀 있으면 오류가 날 수 있다 |
| `join(index)` | 목록의 서버에 접속 |
| `connect(address)` | 주소로 바로 접속(직접 연결, LAN 월드) |

`list()` 항목의 필드:

| 필드 | 뜻 |
|---|---|
| `index`, `name`, `ip` | 목록 번호, 이름, 주소 |
| `state` | `initial`, `pinging`, `unreachable`, `incompatible`, `successful` |
| `motd` / `motdJson` | 조각(span) 목록 / JSON 텍스트 컴포넌트 문자열(`<rich-text json>` 에 그대로 넣는다) |
| `status` | 상태 문구 |
| `ping` | 지연(ms) |
| `online`, `max` | 접속 인원 / 최대 인원 |
| `version`, `compatible` | 서버 버전, 프로토콜이 맞는지 |
| `icon` | 서버 아이콘 텍스처 id(없으면 null) |

## `uiux:player` (READ)

| 멤버 | 뜻 |
|---|---|
| `info` | 지금 상태(월드 밖이면 null). 필드는 아래 표 |
| 이벤트 `change` | 값이 바뀌면(틱마다 확인, 화면이 열려 있는 동안) `info` 와 같은 모양 |

| 필드 | 뜻 |
|---|---|
| `name`, `uuid` | 이름, UUID |
| `health`, `maxHealth` | 체력 |
| `food`, `saturation` | 배고픔, 포화 |
| `armor` | 방어력 |
| `air`, `maxAir` | 산소 |
| `level`, `xp` | 경험치 레벨, 다음 레벨까지 진행도(0~1) |
| `gameMode` | 게임 모드 |
| `selectedSlot` | 고른 핫바 칸 |
| `x`, `y`, `z`, `yaw`, `pitch`, `dimension` | 위치와 방향, 차원 |
| `effects` | `[{id, name, amplifier, duration, ambient}]` |

## `uiux:item` (READ)

| 멤버 | 뜻 |
|---|---|
| `describe(id, count)` | 아이템 id 의 기본 아이템 정보 |
| `exists(id)` | 아이템 id 가 있는가 |

아이템 정보: `{id, count, name, nameSpans, tooltip, damage, maxDamage, enchanted, rarity, maxStack}`.
`tooltip` 은 줄마다 조각(span) 목록이다(바닐라 툴팁과 같은 줄). `uiux:inventory` 가 주는 아이템도 같은 모양이다.

## `uiux:inventory` (WRITE)

지금 열린 컨테이너(메뉴). 슬롯 클릭은 보통 바닐라가 처리하므로(`<item-slot>`, [screen-replace.md](screen-replace.md)) 스크립트는 표시와 단축 동작에 쓴다.

| 멤버 | 뜻 |
|---|---|
| `menu()` | `{type, title, containerId, size, slots: [{index, container, containerSlot, active, item}]}`. `container` 는 `player`/`menu`. 메뉴가 없으면 null |
| `slot(index)` / `carried()` | 슬롯 하나의 아이템 / 커서에 든 아이템(없으면 null) |
| `progress()` | 화로류 `{lit, burn, fuel}`(0~1). 다른 메뉴는 null |
| `click(index, button, mode)` | 슬롯을 누른다. `mode`: `pickup`, `quick_move`, `swap`(button = 핫바 번호), `clone`, `throw`, `pickup_all` |
| `quickMove(index)` / `drop(index, all)` | Shift+클릭 / 버리기 |
| `close()` | 컨테이너를 닫는다 |
| 이벤트 `slot` / `carried` / `progress` | 바뀐 슬롯 `{index, item}` / 커서 아이템 `{item}` / 진행도 |

## `uiux:hud` (READ, `hide`/`show` 는 WRITE)

| 멤버 | 뜻 |
|---|---|
| `layers()` / `hidden()` | 그려진 적 있는 HUD 레이어 id / 지금 숨겨진 레이어 |
| `hide(layer)` / `show(layer)` | 바닐라(또는 모드) HUD 레이어를 숨기거나 다시 보인다. 이 화면(세션)이 닫히면 저절로 다시 보인다. 로컬 팩만 |
| `bossbars()` | `[{name, nameSpans, progress, color, overlay}]` |
| `sidebar()` | 스코어보드 사이드바 `{title, titleSpans, entries: [{name, nameSpans, score}]}`(없으면 null) |
| `tabList()` | `[{name, displayName, latency, gameMode}]` |
| `hotbar()` | `{selected, slots: [아이템 또는 null] x9}` |
| `title()` / `actionbar()` | 지금 제목 `{title, subtitle}` / 액션바 메시지(조각 목록, 없으면 null) |
| 이벤트 `title` / `actionbar` | 바뀌면 |

레이어 id 예: `minecraft:hotbar`, `minecraft:health_bar`, `minecraft:food_bar`, `minecraft:armor_bar`, `minecraft:experience_level`,
`minecraft:crosshair`, `minecraft:chat`, `minecraft:boss_bar`, `minecraft:scoreboard`(Fabric `VanillaHudElements`, NeoForge `VanillaGuiLayers`).
HUD 문서는 스크립트 없이 `<hud hide="minecraft:health_bar, minecraft:food_bar">` 로도 숨길 수 있다([hud-and-images.md](hud-and-images.md)).

## `uiux:chat` (WRITE)

| 멤버 | 뜻 |
|---|---|
| `history(limit)` | 받은 메시지(최근 것이 앞) `[{text, spans, json}]`. `json` 은 `<rich-text json>` 에 그대로 넣는다 |
| `sent()` | 내가 보낸 글 기록 |
| `send(text)` | 채팅을 보낸다(256자까지). `/` 로 시작하면 명령어이고, `[scripting] commands` 허용 목록을 따른다 |
| `suggest(text, cursor)` | 명령어 자동 완성(Promise) `[{text, start, end, tooltip}]` |
| `draft()` | 대체한 채팅 화면이 처음 가지고 열렸을 글(`/` 키로 열면 `/`) |
| 이벤트 `message` | 새로 받은 메시지 `{text, spans, json}` |

## `uiux:advancements` (READ)

| 멤버 | 뜻 |
|---|---|
| `tabs()` | 탭(뿌리 발전과제) `[{id, title, icon, done, ...}]` |
| `tree(tab)` | 탭 안의 발전과제(부모 다음에 자식) `[{id, parent, depth, title, description, icon, frame, done, percent, progressText}]` |

서버가 보내 준 것만 보인다(숨김 발전과제는 이룰 때까지 빠진다). `icon` 은 `uiux:item` 과 같은 아이템 정보이고, `frame` 은 `task`/`challenge`/`goal`.

## `uiux:display` (READ, `show`·`move`·`set`·`close` 는 WRITE)

월드에 UI 를 놓는다(UI Display). 설계는 [ui-display-plan.md](ui-display-plan.md) 의 F13c.

```js
const display = require('uiux:display');
const sign = display.show('./sign.uiml', {x: 10.5, y: 65, z: -3.5, data: {price: 120}});
sign.set('price', 130);
```

| 멤버 | 뜻 |
|---|---|
| `show(화면, 옵션)` | 놓고 표시물을 돌려준다. 화면은 id(`mypack:sign`) 또는 이 문서 기준의 경로(`./sign.uiml`). 로컬 팩만 |
| `self` | 이 문서를 보이는 표시물 `{screen, width, height, x, y, z, dimension, distance, visible, entity}`. 표시물 안의 문서가 아니면 null |

옵션: `x`·`y`·`z`(모두) 또는 `entity`(UUID 나 플레이어 이름)와 `offset {x, y, z}`, `yaw`·`pitch`(안 적으면 놓을 때의 플레이어를 마주 본다), `dimension`,
`width`·`height`(1~1024, 기본 160×90), `billboard`(`fixed`/`vertical`/`horizontal`/`center`), `viewRange`(기본 64), `fullBright`,
`params`(문서의 `{params.이름}`), `data`(그 문서의 `document.data`, 문서에서는 `{이름}`).

| 표시물 | 뜻 |
|---|---|
| `move({x, y, z, yaw, pitch, dimension})` | 옮긴다. 적지 않은 것은 그대로다. 엔티티를 따라가고 있었으면 멈춘다 |
| `set(이름, 값)` / `set({이름: 값})` | 그 문서의 `document.data` 를 바꾼다. `show` 에 `data` 를 준 것만(아니면 `InvalidStateError`) |
| `close()` / `closed` / `screen` | 치운다 / 닫혔는가 / 놓을 때 준 화면 |

- 놓은 문서가 닫히면 함께 닫힌다. 월드를 나가도 닫힌다. 화면을 닫은 뒤에도 두려면 HUD 문서에서 놓는다(아래 예).
- 놓은 문서의 팩을 고치면 핫리로드가 그 문서를 다시 읽으므로 표시물도 닫히고, 스크립트가 처음부터 다시 돈다.
- 문서마다 64개까지(`QuotaExceededError`). 월드 밖이나 표시물 안의 스크립트에서 `show` 는 `InvalidStateError` 다.
- `self` 는 타이머 안에서 읽는다. 게임이 250ms 넘게 멈추면 다른 모듈처럼 `TimeoutError` 가 나는데, 맨 위에서 나면 스크립트가 거기서 끝난다.
- `show` 는 기다리지 않는다. 따라갈 엔티티가 없으면 문서에 경고가 남고 `closed` 가 true 가 된다. 화면을 못 읽으면 표시물에 오류가 보인다.
- `data` 를 주지 않은 표시물은 화면·크기·`params` 가 같으면 문서 하나를 나눠 쓴다. 많이 놓을 때는 이쪽이 가볍다.
- 스크립트가 한도 초과로 다시 만들어지면 앞서 놓은 것은 치워진다. 맨 위의 코드는 다시 돌지만 `onInit` 은 다시 돌지 않는다.

HUD 문서는 월드를 오가도 남고 표시물은 월드를 나가면 닫힌다. 계속 떠 있어야 하면 맨 위에서 타이머로 확인한다:

```js
let sign = null;
setInterval(() => {
  if (player.info && (!sign || sign.closed)) sign = display.show('./sign.uiml', {x: 10.5, y: 65, z: -3.5, yaw: 180});
}, 1000);
```

## 모드가 모듈 추가하기 (Java)

```java
UiApi.registerScriptModule(new ScriptModule() {
    @Override public String name() { return "mymod:shop"; }          // uiux: 는 쓸 수 없다
    @Override public Access access() { return Access.READ; }
    @Override public Access access(String fn) { return fn.equals("buy") ? Access.WRITE : Access.READ; }
    @Override public List<String> functions() { return List.of("prices", "buy"); }
    @Override public Session open(ModuleContext ctx) {
        // 문서가 처음 require 할 때 한 번. ctx.emit(...) 로 이벤트, ctx.onRender(...) 로 게임 스레드 작업
        return (fn, args) -> switch (fn) {
            case "prices" -> ctx.onRender(() -> Map.of("apple", 3));
            case "buy" -> { ctx.onRenderLater(() -> buy((String) args.get(0))); yield null; }
            default -> null;
        };
    }
});
```

- 함수는 스크립트 스레드에서 불린다. 게임 객체를 만지려면 `ctx.onRender(job)`(결과를 기다림, 최대 250ms) 또는 `ctx.onRenderLater(job)` 을 쓴다.
- 값은 null, Boolean, Number, String 과 그것들로 만든 Map/List 만 오간다. 오래 사는 객체는 `ctx.handle(obj)` 의 정수 id 로 넘긴다.
- `wrapper()` 로 JS 래퍼 소스를 주면(CommonJS 본문, `exports, require, module, host` 를 받음) 그 모양으로 보인다.
  `host.call(fn, ...args)`, `host.release(id)`, `host.on/off/once`, `host.events`(exports 에 붙일 이벤트 메서드 묶음)를 쓸 수 있다.
  래퍼가 없으면 `functions()` 마다 같은 이름의 함수와 이벤트 메서드를 가진 고정된 객체가 만들어진다.
- `Session.close()` 는 문서가 닫힐 때 불린다. 구독과 리스너는 여기서 푼다.

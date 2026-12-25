[English](Script-Modules) · **한국어**

# 스크립트 모듈

게임 API는 전역 스코프에 들어 있지 않습니다. 스크립트는 `require('uiux:...')`로 필요한 모듈만 불러옵니다.
이 쪽에는 내장 모듈을 모두 적었습니다. 스크립트 전반(켜기, DOM, 타이머, 저장소, 팩 파일용 `require`, 워커)은 [스크립트](Scripting-ko)에 있습니다.

```js
const player = require('uiux:player');      // namespace:name → a built-in module
const util = require('./lib/util.js');      // anything else is a file in the pack

player.on('change', (p) => console.log(p.health));
```

내장 팩 `better_uiux:api_demo`는 버튼마다 모듈을 하나씩 불러 봅니다: `/uiux open better_uiux:api_demo`(`[scripting] enabled = true`가 필요).
VS Code 확장에는 모든 모듈의 TypeScript 선언이 들어 있어, 편집기에서 시그니처와 반환 타입을 볼 수 있습니다([VS Code 확장](VS-Code-Extension-ko)).

## 모듈 불러오기

- 모듈 이름은 `namespace:name`입니다. 네임스페이스에는 영문 소문자, 숫자, `_ . -`를 쓰고(32자까지), 이름에는 `/`도 쓸 수 있습니다(64자까지).
- 모듈은 처음 불러올 때 문서에 묶이고, 문서가 닫힐 때 정리됩니다(구독, 리스너, 핸들).
  한 문서 안에서 같은 이름을 `require`하면 언제나 같은 객체가 돌아옵니다. 문서의 스크립트에서든 팩의 다른 모듈에서든 같습니다.
- 모듈 객체는 동결되어 있습니다. 값은 일반 데이터(객체, 배열, 문자열, 숫자, 불리언, `null`)이며, 호출하거나 속성을 읽을 때마다 새로 가져옵니다.
- 스크립트가 제한을 넘어 다시 시작되어도 모듈 연결은 남아 있고, 다시 `require`하면 그것을 그대로 씁니다.
- 내장 모듈은 Worker 안에서 쓸 수 없습니다(불러오면 예외 발생).

| 오류(`DOMException` 이름) | 나는 때 |
|---|---|
| `NotFoundError` | 그 이름의 모듈이 없음 |
| `SecurityError` | `[scripting] modules`가 막은 모듈이거나, 서버가 연 화면에서 WRITE 모듈/함수를 씀 |
| `TypeError` | 함수에 잘못된 인수를 줌(모르는 id, 범위 밖 숫자, 너무 긴 글) |
| `InvalidStateError` | 지금은 의미 없는 호출(연결 안 됨, 열린 메뉴 없음, 화면이 이미 닫힘) |
| `TimeoutError` | 게임 스레드가 250ms 안에 답하지 않음. 호출은 아무것도 하지 않았습니다(나중에 실행되지도 않음) |
| `OperationError` | 모듈 안에서 무언가 실패함. 자세한 내용은 로그에만 남습니다 |

## Promise와 이벤트

시간이 걸리는 함수(언어 바꾸기, 리소스 팩 적용, 키 입력 기다리기, 월드 목록 읽기 등)는 `Promise`를 돌려줍니다.
실패하면 `DOMException`(또는 `TypeError`)으로 거부되며, 작업 중에 드러난 잘못된 인수(모르는 팩이나 언어)와 `TimeoutError`도 여기에 해당합니다. 이런 경우 이 함수들은 동기적으로 예외를 던지지 않습니다.

```js
const options = require('uiux:options');
const keybinds = require('uiux:keybinds');

await options.setLanguage('ko_kr');      // resolves once resources have reloaded
const key = await keybinds.capture();    // the next key the player presses
```

모든 모듈 객체에는 같은 이벤트 메서드가 있습니다. 이벤트를 보내지 않는 모듈도 마찬가지입니다.

| 메서드 | 의미 |
|---|---|
| `on(type, fn)` / `addEventListener(type, fn)` | 리스너 추가 |
| `once(type, fn)` | 한 번만 실행되는 리스너 추가 |
| `off(type, fn)` / `removeEventListener(type, fn)` | 리스너 제거(`once` 리스너도 원래 함수로 제거됨) |
| `removeAllListeners(type?)` / `removeAllEventListeners(type?)` | 한 이벤트, 또는 모든 이벤트의 리스너를 모두 제거 |

이벤트 이름은 대소문자를 가리지 않습니다. 리스너 안에서 `this`는 모듈 객체이고, 인수는 이벤트 페이로드입니다.
리스너가 던진 오류는 콘솔에 나오고, 다른 리스너는 그대로 실행됩니다.

## 권한

모듈마다, 그리고 모듈 안의 함수마다 레벨이 있습니다.

| 레벨 | 의미 | 서버가 연 화면에서 |
|---|---|---|
| READ | 상태를 읽고 해가 없는 일을 함(UI 소리, 화면 사이 이동 등) | 허용 |
| WRITE | 게임 상태를 바꾸거나 바깥에 닿음(설정 저장, 접속, 채팅이나 명령 보내기 등) | `require`가 `SecurityError`를 던짐 |

- READ 모듈에도 WRITE 함수가 있을 수 있습니다(`uiux:screen` `press`, `uiux:hud` `hide`/`show`, `uiux:inventory` `click`/`quickMove`/`drop`/`close`, `uiux:display` `show`). 서버가 연 화면에서는 그 함수들만 `SecurityError`를 던집니다.
- 플레이어는 `config.toml`의 `[scripting] modules`로 스크립트가 불러올 수 있는 모듈을 고릅니다. 이 설정은 위 규칙에 더해 적용됩니다.

```toml
[scripting]
modules = "*"                        # all modules (default)
# modules = "uiux:*, -uiux:chat"     # the whole uiux namespace except chat
# modules = ""                       # block every module
```

항목은 쉼표나 공백으로 구분합니다. `*`는 모두, `ns:*`는 네임스페이스 전체에 맞고, 앞에 `-`를 붙이면 그 이름을 막습니다. 허용하는 항목이 없으면 아무것도 허용되지 않습니다.

- `uiux:chat` `send('/...')`로 보내는 명령은 `[scripting] commands`도 통과해야 합니다. 명령의 첫 단어로 허용할 것을 쉼표로 나열합니다(`commands = "gamemode, time"`). 비어 있으면(기본값) 모든 명령을 거부합니다.

`[scripting]` 섹션의 나머지는 [설정](Configuration-ko)을 참고하세요.

## 모듈 목록

| 모듈 | 레벨 | 다루는 것 |
|---|---|---|
| [`uiux:screen`](#uiuxscreen) | READ(`press`는 WRITE) | 스크립트가 도는 화면, 대체한 바닐라 화면 읽기 |
| [`uiux:game`](#uiuxgame) | WRITE | 게임 정보, 화면 열기, 링크와 폴더, 나가기와 종료 |
| [`uiux:text`](#uiuxtext) | READ | 번역, 서식 있는 글, 글자 너비 |
| [`uiux:sound`](#uiuxsound) | READ | UI 소리 |
| [`uiux:options`](#uiuxoptions) | WRITE | 게임 설정, 언어, 리소스 팩, 스킨 부위 |
| [`uiux:keybinds`](#uiuxkeybinds) | WRITE | 키 설정 |
| [`uiux:clipboard`](#uiuxclipboard) | WRITE | 시스템 클립보드 |
| [`uiux:worlds`](#uiuxworlds) | WRITE | 싱글플레이 월드 |
| [`uiux:servers`](#uiuxservers) | WRITE | 멀티플레이 서버 목록과 LAN 월드 |
| [`uiux:player`](#uiuxplayer) | READ | 내 플레이어의 상태 |
| [`uiux:item`](#uiuxitem) | READ | 아이템 정보 |
| [`uiux:inventory`](#uiuxinventory) | READ(`click`/`quickMove`/`drop`/`close`는 WRITE) | 열린 컨테이너 메뉴 |
| [`uiux:hud`](#uiuxhud) | READ(`hide`/`show`는 WRITE) | HUD 레이어, 보스 바, 사이드바, 탭 목록, 타이틀 |
| [`uiux:chat`](#uiuxchat) | WRITE | 채팅 기록, 보내기, 명령 제안 |
| [`uiux:advancements`](#uiuxadvancements) | READ | 발전 과제 탭과 트리 |
| [`uiux:display`](#uiuxdisplay) | READ(`show`와 표시물 바꾸기는 WRITE) | 월드에 놓는 화면 |

다른 모드도 자기 모듈을 추가할 수 있습니다. [모드가 추가하는 모듈](#모드가-추가하는-모듈)을 참고하세요.

## 공통 타입

여러 모듈이 같은 모양을 돌려줍니다.

**Span**: 서식이 있는 글 한 조각. `uiux:text` `format()`, 아이템 이름과 툴팁, 채팅, 서버 MOTD에서 나옵니다.

| 필드 | 타입 | 의미 |
|---|---|---|
| `text` | string | 글자 |
| `color` | string \| null | 색(`#RRGGBB`), 색이 없으면 `null` |
| `bold`, `italic`, `underlined`, `strikethrough`, `obfuscated` | boolean | 스타일 |
| `font` | string \| null | 글꼴 id(`minecraft:uniform`), 기본 글꼴이면 `null` |

**ItemInfo**: 아이템 하나. `uiux:item`, `uiux:inventory`, `uiux:hud`, `uiux:advancements`에서 나옵니다(빈 칸은 `null`).

| 필드 | 타입 | 의미 |
|---|---|---|
| `id` | string | 아이템 id(`minecraft:diamond_sword`) |
| `count` | number | 묶음 개수 |
| `name` / `nameSpans` | string / Span[] | 표시 이름(일반 글자 / 서식 있는 글) |
| `tooltip` | Span[][] | 툴팁 줄. 줄마다 Span 목록 하나(바닐라와 같은 줄) |
| `damage`, `maxDamage` | number | 받은 피해와 최대 내구도(내구도가 없는 아이템은 `0`) |
| `enchanted` | boolean | 마법 부여 광택이 있는지 |
| `rarity` | string | 희귀도(`common`, `uncommon`, `rare`, `epic`) |
| `maxStack` | number | 최대 묶음 크기 |

## uiux:screen

READ. 스크립트가 속한 화면입니다.

| 멤버 | 반환 | 레벨 | 비고 |
|---|---|---|---|
| `info`(속성) | `{id, replaces, title, width, height, pause, open, params}` | READ | `id`는 화면 id(`packs:x/y`, 열려 있지 않으면 `null`), `replaces`는 대체 중인 바닐라 화면 id(대체가 아니면 `null`), `width`/`height`는 GUI px, `pause`는 게임을 멈추는지, `open`은 이 문서가 화면에 떠 있는지 |
| `id`, `replaces`, `width`, `height`(속성) | `info`와 같음 | READ | `info` 필드의 줄임 |
| `params`(속성) | object | READ | 서버가 이 화면을 열 때 넘긴 값(`ServerSync.open(player, id, params)`). 그 밖에는 `{}` |
| `back()` | — | READ | 원래 화면이 닫히는 방식대로 닫습니다(부모 화면이나 게임으로). 화면이 이미 닫혔으면 `InvalidStateError` |
| `close()` | — | READ | 화면을 닫습니다(게임으로. 월드 밖이면 타이틀 화면이 다시 열림). 열린 컨테이너(상자, 화로, 플레이어 인벤토리)도 Esc처럼 서버에서 닫고, 커서나 2×2 제작 칸의 아이템은 인벤토리로 돌아갑니다 |
| `open(ref: string)` | — | READ | 다른 화면을 엽니다: 팩 화면 id(`packs:x/y`)나 이 문서 기준 경로(`./other.uiml`). 닫으면 여기로 돌아옵니다. 서버가 연 화면에서는 팩 id가 `SecurityError`를 던지고, 상대 경로는 여전히 됩니다 |
| `foreignWidgets()` | `ForeignWidget[]` | READ | 다른 모드가 원래 화면에 넣은 위젯: `{id, mod, kind, text, key, active, x, y, width, height}`. `kind`는 `button`, `checkbox`, `slider`, `edit`, `other` |
| `press(id: number)` | boolean | **WRITE** | 다른 모드의 위젯 하나를 누릅니다(`foreignWidgets()`의 `id`). 눌렸으면 `true` |
| `vanilla()` | `{widgets, entries}` \| null | READ | 대체한 화면의 위젯과 목록 행. `vanilla="index:n"` / `vanilla="entry:n"` 요소를 만들 때 씁니다. 대체 화면이 아니면 `null` |
| `vanillaValue(path: string)` | any | READ | 필드/메서드 이름을 점으로 이은 경로(`'tabs.size'`, `'tabs.0.type'`, `'selectedTab.title'`)로 원래 화면의 값 하나를 읽습니다. [읽을 수 있는 멤버](Replacing-Vanilla-Screens-ko#읽기-가능한-멤버)만 따라갈 수 있고, 다른 경로는 `null`입니다. 문자열, 숫자, 불리언, enum 이름, 아이템 id, 목록(두 단계)만 되고 나머지는 `null`입니다 |

`vanilla()` 위젯: `{index, type, kind, key, text, active, visible, x, y, width, height, list, entry, value?}`. `type`은 Java 클래스 이름,
`kind`는 `list`, `slider`, `edit`, `checkbox`, `cycle`, `icon`, `button`, `text`, `other` 중 하나, `key`는 글자의 번역 키(없으면 `''`),
`list`/`entry`는 위젯이 든 목록 위젯과 행의 인덱스(없으면 `-1`), `value`는 슬라이더의 0–1 위치입니다.
행: `{index, type, list, label, x, y, width, height}`(`label`은 읽을 수 없으면 `null`).

| 이벤트 | 페이로드 |
|---|---|
| `resize` | `{width, height}` |
| `foreign` | 새 `foreignWidgets()` 목록(창 크기를 바꾼 뒤 등) |
| `vanilla` | `{}`. 원래 화면의 위젯이나 행이 바뀜(월드 목록 로딩 끝, 서버 추가). `vanilla()`를 다시 부르세요 |

이것들이 대체 화면에서 어떻게 쓰이는지는 [바닐라 화면 대체](Replacing-Vanilla-Screens-ko)를 참고하세요.

## uiux:game

WRITE.

| 멤버 | 반환 | 레벨 | 비고 |
|---|---|---|---|
| `info`(속성) | `GameInfo` | WRITE | `{version, launchedVersion, inWorld, singleplayer, multiplayerServer, demo, multiplayerAllowed, paused, versionText}`. `versionText`는 바닐라처럼 타이틀 화면 왼쪽 아래의 글자입니다(`Minecraft 26.x (Modded)`) |
| `splash()` | string \| null | WRITE | 타이틀 화면 스플래시. 대체한 타이틀 화면이 쓰는 것과 같습니다. 스플래시가 꺼져 있으면 `null` |
| `screens()` | string[] | WRITE | `openScreen`/`openVanilla`가 받는 바닐라 화면 id |
| `openScreen(id: string)` | — | WRITE | 바닐라 id(`minecraft:options` 등)는 팩이 대체 화면을 주면 그것을 열고, 팩 화면 id(`packs:x`)는 그 화면을 엽니다. 닫으면 여기로 돌아옵니다. 컨테이너(상자, 화로, 플레이어 인벤토리)가 열려 있었고 연 화면이 게임으로 닫히면 서버에서도 컨테이너를 닫습니다. 모르는 바닐라 id: `TypeError` |
| `openVanilla(id: string)` | — | WRITE | 대체 화면이 아닌 원래 바닐라 화면을 엽니다(아직 다시 만들지 않은 하위 화면용) |
| `resume()` | — | WRITE | 화면을 닫고 게임으로 돌아갑니다(월드 안에서만). 열린 컨테이너(상자, 화로, 플레이어 인벤토리)도 Esc처럼 서버에서 닫고, 커서나 2×2 제작 칸의 아이템은 인벤토리로 돌아갑니다 |
| `disconnect()` | — | WRITE | 월드나 서버에서 나갑니다 |
| `quit()` | — | WRITE | 게임을 끕니다 |
| `openLink(url: string)` | — | WRITE | 바닐라 확인 창을 거쳐 `http`/`https` 링크를 엽니다. 다른 스킴: `TypeError` |
| `openFolder(name: string)` | — | WRITE | 게임 폴더를 파일 관리자에서 엽니다(없으면 만듦): `screenshots`, `resourcepacks`, `saves`, `uiuxpacks`, `shaderpacks`, `logs`. 그 밖: `TypeError` |

바닐라 id에는 `minecraft:title`, `pause`, `options`, `select_world`, `multiplayer`, `realms`, `language`, `accessibility`, `credits`, `advancements`,
`stats`, `video_settings`, `sound_options`, `controls`, `keybinds`, `mouse_settings`, `chat_options`, `skin_customization`, `online_options`, `font_options`
(모두 `minecraft:`)가 있습니다. 정확한 목록은 `screens()`가 줍니다. 이벤트는 없습니다.

## uiux:text

READ.

| 함수 | 반환 | 레벨 | 비고 |
|---|---|---|---|
| `translate(key: string, ...args)` | string | READ | 게임 번역. args가 `%s`를 채웁니다(16개까지, 문자열로 바꿈). 모르는 키는 키 그대로 돌려줍니다 |
| `has(key: string)` | boolean | READ | 그 번역 키가 있는지 |
| `format(text: string \| object \| array)` | Span[] | READ | `§` 서식 문자열이나 JSON 텍스트 컴포넌트(객체, 배열, `{`/`[`로 시작하는 JSON 문자열)를 Span으로. 32,768자, Span 2,048개까지 |
| `strip(text: string)` | string | READ | `§` 코드를 뺀 글자 |
| `width(text: string)` | number | READ | 게임 글꼴로 그렸을 때의 너비(GUI px) |

이벤트는 없습니다.

## uiux:sound

READ.

| 함수 | 반환 | 레벨 | 비고 |
|---|---|---|---|
| `play(id: string, opts?: {volume?, pitch?})` | — | READ | UI 소리(위치 없음)를 재생합니다. `volume`은 0–1, `pitch`는 0.5–2(둘 다 기본값 1). 리소스 팩 소리도 이름으로 됩니다 |
| `click()` | — | READ | 바닐라 버튼 클릭 소리 |

문서마다 소리는 초당 20개(`play`와 `click`을 합쳐)까지이고, 넘으면 `QuotaExceededError`가 납니다. 이벤트는 없습니다.
음악이나 긴 소리에는 `<audio>` 요소를 쓰세요([이미지·영상·소리](Images-Video-Audio-ko)).

## uiux:options

WRITE. 바닐라 설정 화면이 쓰는 값이며, 바꾸면 게임에 바로 적용됩니다.
설정 키는 `Options` 필드 이름(`renderDistance`, `fov`, `entityShadows` 등)이고, 소리 크기는 `sound:<category>`
(`sound:master`, `music`, `record`, `weather`, `block`, `hostile`, `neutral`, `player`, `ambient`, `voice`, `ui`)입니다.

| 함수 | 반환 | 레벨 | 비고 |
|---|---|---|---|
| `categories()` | `{id, title}[]` | WRITE | `video`, `sound`, `chat`, `mouse`, `accessibility`, `font` |
| `list(category: string)` | OptionItem[] | WRITE | 그 분류의 설정을 바닐라 순서대로. 모르는 분류: `TypeError` |
| `get(key: string)` | OptionItem | WRITE | 설정 하나. 모르는 키: `TypeError` |
| `set(key: string, value: boolean \| number)` | OptionItem | WRITE | `boolean`은 true/false, `enum`은 인덱스, `range`는 정수, `slider`는 실제 값을 받습니다. `change` 발생 |
| `cycle(key: string, dir?: number)` | OptionItem | WRITE | boolean/enum의 다음 값. 음수 `dir`이면 이전 값. `change` 발생 |
| `setSlider(key: string, pos: number)` | OptionItem | WRITE | range/slider를 0–1 위치로 정합니다. `change` 발생 |
| `save()` | — | WRITE | `options.txt`에 씁니다(대체한 설정 화면은 바닐라처럼 닫을 때도 저장) |
| `languages()` | Language[] | WRITE | `{code, name, region, label, selected}` |
| `setLanguage(code: string)` | `Promise<true>` | WRITE | 언어를 바꾸고 리소스를 다시 불러옵니다 |
| `resourcePacks()` | `{available, selected}` | WRITE | `available`: `{id, title, description, compatible, required, fixed}[]`, `selected`: id 목록(아래부터 위로) |
| `setResourcePacks(ids: string[])` | `Promise<boolean>` | WRITE | 이 팩들을 켜고(아래부터 위로) 다시 불러옵니다. 필수 팩은 남습니다. 바뀐 것이 없으면 `false`로 끝납니다 |
| `modelParts()` | `{id, label, enabled}[]` | WRITE | 스킨 부위: `cape`, `jacket`, `left_sleeve`, `right_sleeve`, `left_pants_leg`, `right_pants_leg`, `hat` |
| `setModelPart(id: string, on: boolean)` | — | WRITE | 스킨 부위를 켜거나 끕니다 |

**OptionItem**: `{key, caption, label, type, value, values?, valueLabel?, min?, max?, slider?, tooltip, group?}`

| `type` | `value` | 추가 필드 |
|---|---|---|
| `boolean` | true/false | `values`, `valueLabel` |
| `enum` | `values`(`[{index, label}]`) 안의 인덱스 | `values`, `valueLabel` |
| `range` | 정수 | `min`, `max`, `slider`(0–1) |
| `slider` | 실제 값 | `slider`(0–1 위치) |
| `other` | 글자 | — |

`caption`은 설정 이름, `label`은 바닐라 버튼의 글자(`Entity Shadows: ON`), `tooltip`은 설명이나 `null`입니다.
`video`에서는 항목에 `group`이 붙습니다: `quality`, `display`, `preference`.

| 이벤트 | 페이로드 |
|---|---|
| `change` | 이 모듈로 바뀐 OptionItem(`set`/`cycle`/`setSlider`) |

## uiux:keybinds

WRITE. 키 이름은 `options.txt`에 쓰이는 이름(`key.keyboard.w`, `key.keyboard.space`, `key.mouse.left`)이며, `key.keyboard.unknown`은 지정 안 됨을 뜻합니다.

| 함수 | 반환 | 레벨 | 비고 |
|---|---|---|---|
| `list()` | Keybind[] | WRITE | 모든 키 설정을 바닐라 조작 설정 순서대로: `{id, label, category, categoryLabel, key, keyLabel, defaultKey, isDefault, unbound, conflict}` |
| `set(id: string, key: string)` | Keybind | WRITE | 키를 다시 지정하고 저장합니다: `set('key.jump', 'key.keyboard.space')`. 모르는 동작이나 키: `TypeError`. `change` 발생 |
| `reset(id: string)` | Keybind | WRITE | 기본 키로 되돌립니다. `change` 발생 |
| `resetAll()` | — | WRITE | 모든 키를 기본값으로. `{all: true}`로 `change` 발생 |
| `capture()` | `Promise<string>` | WRITE | 이 화면에서 다음에 누른 키나 마우스 버튼의 이름. Esc는 `key.keyboard.unknown`. 아무것도 다시 지정하지 않습니다. 새 `capture()`나 `cancelCapture()`가 오면 기다리던 것은 `AbortError`로 거부됩니다 |
| `cancelCapture()` | — | WRITE | 기다리던 `capture()`를 `AbortError`로 끝냅니다 |

| 이벤트 | 페이로드 |
|---|---|
| `change` | 이 모듈로 바뀐 Keybind, `resetAll()` 뒤에는 `{all: true}` |

## uiux:clipboard

WRITE.

| 함수 | 반환 | 레벨 | 비고 |
|---|---|---|---|
| `read()` | string | WRITE | 클립보드 글자. 32,768자에서 자릅니다 |
| `write(text: string)` | — | WRITE | 글자를 클립보드에 넣습니다. 32,768자를 넘으면 `TypeError` |

이벤트는 없습니다.

## uiux:worlds

WRITE. 싱글플레이 월드입니다. `delete`는 아무것도 묻지 않으므로 화면에서 먼저 확인을 받아야 합니다.
`play`, `edit`, `rename`, `backup`, `delete`는 `list()`에서 받은 월드 `id`만 받습니다. 그 밖의 값(경로, `..`)은 모르는 월드로 보고 예외를 던집니다.

| 함수 | 반환 | 레벨 | 비고 |
|---|---|---|---|
| `list()` | `Promise<WorldInfo[]>` | WRITE | 최근에 플레이한 순서 |
| `play(id: string)` | — | WRITE | 월드를 불러옵니다. 모르는 id: `TypeError` |
| `create()` | — | WRITE | 바닐라 "새로운 세계 만들기" 화면을 엽니다(닫으면 여기로 돌아옴) |
| `edit(id: string)` | — | WRITE | 바닐라 "세계 편집" 화면을 엽니다 |
| `rename(id: string, name: string)` | `Promise<true>` | WRITE | 표시 이름을 바꿉니다(1–128자) |
| `backup(id: string)` | `Promise<number>` | WRITE | 백업을 만들고, 크기를 바이트로 돌려줍니다 |
| `delete(id: string)` | `Promise<true>` | WRITE | 월드를 지웁니다. 되돌릴 수 없습니다 |

**WorldInfo**

| 필드 | 의미 |
|---|---|
| `id` | 월드 폴더 이름(다른 함수에 넘길 값) |
| `name` | 표시 이름 |
| `lastPlayed` | 마지막 플레이 시각(ms, Unix 시간) |
| `gameMode` / `gameModeLabel` | `survival`, `creative`, `adventure`, `spectator` / 표시 글자 |
| `hardcore`, `commands` | 하드코어인지, 치트 허용인지 |
| `version` | 월드의 게임 버전 이름 |
| `info` | 바닐라 목록의 두 번째 줄 |
| `locked`, `compatible`, `experimental`, `needsConversion` | 상태 플래그 |
| `canEdit`, `canDelete` | 편집/삭제할 수 있는지 |
| `icon` | `<image src>`용 텍스처 id, 또는 `null` |

이벤트는 없습니다.

## uiux:servers

WRITE. 멀티플레이 서버 목록(`servers.dat`)입니다. 고치면 바로 저장됩니다.

| 함수 | 반환 | 레벨 | 비고 |
|---|---|---|---|
| `list()` | ServerEntry[] | WRITE | 서버 목록 |
| `add(name: string, ip: string)` | ServerEntry | WRITE | 서버를 추가합니다(이름 1–128자) |
| `edit(index: number, name: string, ip: string)` | ServerEntry | WRITE | 이름과 주소를 바꿉니다. 모르는 인덱스: `TypeError` |
| `remove(index: number)` | — | WRITE | 서버를 지웁니다 |
| `move(from: number, to: number)` | — | WRITE | 항목을 `from`에서 `to`로 옮깁니다 |
| `ping(index: number)` | — | WRITE | 서버 하나에 핑을 보냅니다. 결과는 `ping` 이벤트로 옵니다 |
| `pingAll()` | — | WRITE | 모든 서버에 핑을 보냅니다. 서버마다 `ping` 이벤트가 하나씩 옵니다 |
| `lan(on?: boolean)` | — | WRITE | LAN 월드 찾기를 시작하거나 멈춥니다(기본: 시작). 결과는 `lan` 이벤트로 옵니다. 네트워크가 막혀 있으면 실패할 수 있습니다 |
| `join(index: number)` | — | WRITE | 목록의 서버에 접속합니다 |
| `connect(address: string)` | — | WRITE | 주소로 바로 접속합니다(목록에 없는 서버, LAN 월드). 잘못된 주소: `TypeError` |

**ServerEntry**

| 필드 | 의미 |
|---|---|
| `index`, `name`, `ip` | 목록에서의 위치(목록이 바뀌면 바뀜), 이름, 주소 |
| `state` | `initial`, `pinging`, `unreachable`, `incompatible`, `successful` |
| `motd` / `motdJson` | Span으로 된 MOTD(핑 전에는 비어 있음) / `<rich-text json>`용 원본 JSON 텍스트 컴포넌트(또는 `null`) |
| `status` | 플레이어 수 글자(`3/20`, 또는 `''`) |
| `ping` | 지연 시간(ms), 모르면 `-1` |
| `online`, `max` | 접속 중 / 최대 플레이어 수, 모르면 `null` |
| `version`, `compatible` | 서버 버전 이름, 프로토콜이 맞는지 |
| `icon` | 서버 아이콘 텍스처 id, 또는 `null` |

| 이벤트 | 페이로드 |
|---|---|
| `ping` | 갱신된 ServerEntry |
| `lan` | 지금까지 찾은 LAN 월드 전체 목록: `[{motd, address}]`(`address`는 `connect()`에 넘김) |

## uiux:player

READ.

| 멤버 | 반환 | 레벨 | 비고 |
|---|---|---|---|
| `info`(속성) | PlayerInfo \| null | READ | 현재 상태. 월드 밖에서는 `null` |

**PlayerInfo**

| 필드 | 의미 |
|---|---|
| `name`, `uuid` | 이름, UUID |
| `health`, `maxHealth` | 체력 |
| `food`, `saturation` | 허기(0–20), 포화도 |
| `armor` | 방어 점수 |
| `air`, `maxAir` | 남은 공기(틱) |
| `level`, `xp` | 경험치 레벨, 다음 레벨까지의 진행도(0–1) |
| `gameMode` | `survival`, `creative`, `adventure`, `spectator`, 또는 `null` |
| `selectedSlot` | 선택한 핫바 칸 0–8 |
| `x`, `y`, `z`, `yaw`, `pitch`, `dimension` | 위치(소수점 2자리), 방향(도, 반올림), 차원 id |
| `effects` | `[{id, name, amplifier, duration, ambient}]`. `amplifier` 0은 I 레벨, `duration`은 틱 |

| 이벤트 | 페이로드 |
|---|---|
| `change` | 무언가 바뀔 때마다 PlayerInfo(화면이 열려 있는 동안 매 틱 확인) |

## uiux:item

READ.

| 함수 | 반환 | 레벨 | 비고 |
|---|---|---|---|
| `describe(id: string, count?: number)` | ItemInfo | READ | 그 id의 기본 아이템(`count`는 1–99, 기본값 1). 모르는 id: `TypeError` |
| `exists(id: string)` | boolean | READ | 그 아이템 id가 있는지 |

이벤트는 없습니다. ItemInfo는 [공통 타입](#공통-타입)을 참고하세요.

## uiux:inventory

READ이며, `click`/`quickMove`/`drop`/`close`는 WRITE입니다. 지금 열려 있는 컨테이너 메뉴(`player.containerMenu`: 상자가 열려 있으면 그 상자, 아니면 플레이어 인벤토리)를 다루며, 슬롯 번호는 그 메뉴의 번호입니다. 슬롯 클릭은 보통 바닐라가 처리하므로(`<item-slot>`, [바닐라 화면 대체](Replacing-Vanilla-Screens-ko) 참고) 스크립트는 주로 표시와 단축키에 이 모듈을 씁니다. 서버 팩 화면과 HUD도 `menu`/`slot`/`carried`/`progress`는 읽을 수 있습니다. 스크립트 없이 아무 화면이나 HUD에 플레이어 자신의 인벤토리를 보여 주려면 `<item-slot>`/`<item-grid>`를 쓰세요([내장 태그 → 인벤토리 슬롯](Built-in-Tags-ko#인벤토리-슬롯)).

**인벤토리를 바꿀 수 있는 곳.** `click`, `quickMove`, `drop`, `close`는 다음에서만 됩니다.
- 지금 열려 있는 화면의 문서(팩 화면, 또는 대체한 바닐라/컨테이너 화면)
- 플레이어가 지난 5초 안에 실제로 사용한 문서

여기서 입력이란 그 문서 위에서 마우스를 누른 것, 그 문서에서 누른 버튼을 뗀 것, 그 문서가 이미 떼는 것까지 본 키를 누른 것입니다. 화면이 열리기 전부터 누르고 있던 키(자동 반복)는 치지 않습니다. 다른 곳에서 누른 버튼을 뗀 것도 치지 않습니다. 입력한 글자는 따로 세지 않습니다(키 누름이 이미 셈). 마우스 이동, 끌기, 스크롤, 스크립트가 만든 클릭(`el.click()`)은 치지 않습니다.

플레이어 입력 없이 스크립트가 연 화면(예: HUD가 `uiux:game` `openScreen`을 부른 경우)은 열린 화면으로 치지 않습니다. 그 스크립트가 클릭, 버리기, 닫기를 하려면 실제 플레이어 입력이 있어야 합니다. 그 화면이 이어서 여는 화면도 같은 규칙을 따릅니다. HUD 문서는 플레이어가 HUD 마우스 키를 누른 채 그 위에서 누름을 받는 무언가(버튼, 위젯, 열린 드롭다운이나 대화 상자, 컨텍스트 메뉴, 스크립트 누름 리스너가 있는 요소)를 눌렀을 때만 사용한 것으로 칩니다. 그 HUD를 지나 아래 HUD로 넘어가기만 한 누름은 치지 않습니다([HUD](HUD-ko#hud에서-마우스-사용하기)). 그때까지 그 스크립트는 읽기만 할 수 있습니다. 거부된 호출은 `NotAllowedError`를 던집니다.

| 함수 | 반환 | 레벨 | 비고 |
|---|---|---|---|
| `menu()` | MenuInfo \| null | READ | `{type, title, containerId, size, slots}`. `type`은 메뉴 타입 id(`minecraft:generic_9x3`, 또는 `null`). 슬롯마다 `{index, container, containerSlot, active, item}`이고 `container`는 `player`나 `menu`. 열린 메뉴가 없으면 `null` |
| `slot(index: number)` | ItemInfo \| null | READ | 한 슬롯의 아이템. 열린 메뉴 없음: `InvalidStateError`, 잘못된 인덱스: `TypeError` |
| `carried()` | ItemInfo \| null | READ | 커서에 든 아이템 |
| `progress()` | `{lit, burn, fuel}` \| null | READ | 화로류의 진행도(0–1). 다른 메뉴에서는 `null` |
| `click(index: number, button?: number, mode?: string)` | — | WRITE | 슬롯을 클릭합니다. `button`은 0(왼쪽) / 1(오른쪽), `swap`이면 핫바 번호(기본값 0). `mode`: `pickup`(기본값), `quick_move`, `swap`, `clone`, `throw`, `pickup_all`. 열린 화면이나 방금 사용한 문서(위 참고)가 아니면 `NotAllowedError` |
| `quickMove(index: number)` | — | WRITE | Shift+클릭(`click(index, 0, 'quick_move')`). 열린 화면이나 방금 사용한 문서(위 참고)가 아니면 `NotAllowedError` |
| `drop(index: number, all?: boolean)` | — | WRITE | 하나를, `all`이면 묶음 전체를 버립니다. 열린 화면이나 방금 사용한 문서(위 참고)가 아니면 `NotAllowedError` |
| `close()` | — | WRITE | 컨테이너를 닫습니다(플레이어 인벤토리면 화면을 닫음). Esc처럼 서버에서도 닫고, 커서나 2×2 제작 칸의 아이템은 인벤토리로 돌아갑니다. 열린 화면이나 방금 사용한 문서(위 참고)가 아니면 `NotAllowedError` |

| 이벤트 | 페이로드 |
|---|---|
| `slot` | `{index, item}`. 슬롯의 아이템이 바뀜 |
| `carried` | `{item}`. 커서의 아이템이 바뀜 |
| `progress` | `{lit, burn, fuel}` |

매 틱 확인합니다.

## uiux:hud

READ이며, `hide`/`show`는 WRITE입니다.

| 함수 | 반환 | 레벨 | 비고 |
|---|---|---|---|
| `layers()` | string[] | READ | 지금까지 그려진 HUD 레이어 id(`minecraft:hotbar` 등). Fabric에서는 다른 모드의 레이어가 한 번 보인 뒤에야(`hide` 뒤에) 나타납니다 |
| `hidden()` | string[] | READ | 지금 숨긴 레이어 |
| `hide(layer: string)` | boolean | **WRITE** | 바닐라나 모드의 HUD 레이어를 숨깁니다. 이 화면이 닫히면 자동으로 되돌립니다. 한 번도 그려지지 않았거나 로더가 모르는 레이어(설치되지 않은 모드 등)면 `false`를 돌려주고 아무것도 숨기지 않습니다. 잘못된 id: `TypeError` |
| `show(layer: string)` | — | **WRITE** | `hide`로 숨긴 레이어를 다시 보입니다 |
| `bossbars()` | BossBar[] | READ | `{name, nameSpans, progress, color, overlay}`. `progress`는 0–1, `color`는 `pink`/`blue`/`red`/`green`/`yellow`/`purple`/`white`, `overlay`는 `progress`/`notched_6`/`notched_10`/`notched_12`/`notched_20` |
| `sidebar()` | Sidebar \| null | READ | `{title, titleSpans, entries: [{name, nameSpans, score}]}`. 15줄까지, 점수가 높은 순서. 없거나 월드 밖이면 `null` |
| `tabList()` | TabListEntry[] | READ | `{name, displayName, latency, gameMode}`. 서버 밖에서는 비어 있음 |
| `hotbar()` | `{selected, slots}` \| null | READ | `selected`는 0–8, `slots`는 ItemInfo나 `null`. 월드 밖이면 `null` |
| `title()` | `{title, subtitle}` \| null | READ | 화면에 떠 있는 타이틀(`subtitle`은 `null`일 수 있음) |
| `actionbar()` | Span[] \| null | READ | 액션 바 메시지 |

| 이벤트 | 페이로드 |
|---|---|
| `title` | `{title, subtitle}`, 사라지면 `null` |
| `actionbar` | Span[], 사라지면 `null` |

매 틱 확인합니다. 레이어 id에는 `minecraft:hotbar`, `health_bar`, `food_bar`, `armor_bar`, `experience_level`, `crosshair`, `chat`, `boss_bar`, `scoreboard`가 있습니다.
HUD 문서는 스크립트 없이도 레이어를 숨길 수 있습니다: `<hud hide="minecraft:health_bar, minecraft:food_bar">`([HUD](HUD-ko)).

## uiux:chat

WRITE.

| 함수 | 반환 | 레벨 | 비고 |
|---|---|---|---|
| `history(limit?: number)` | ChatMessage[] | WRITE | 받은 메시지, 최신이 먼저. `limit`은 1–500(기본값 100) |
| `sent()` | string[] | WRITE | 플레이어가 보낸 메시지 기록(↑/↓ 기록) |
| `send(text: string)` | — | WRITE | 채팅을 보냅니다(256자까지, 빈 글은 무시). `/`로 시작하면 명령이며, 문서의 명령 허용 목록(`[scripting] commands`)과 `mc.command`와 같은 제한(호출마다 8개, 게임 안에서는 한 번에 8개 뒤 2초마다 하나)을 통과해야 합니다. 아니면 `NotAllowedError` / `QuotaExceededError`. 일반 채팅은 한 번에 5개 뒤 2초마다 하나이며, 넘으면 `NotAllowedError`. 두 횟수는 모든 화면과 HUD가 함께 쓰며, 플레이어가 바닐라 도배 추방(관리자가 아니면 한 번에 10개)을 당하지 않게 합니다. 제어 문자와 `§`는 `NotAllowedError`로 거부합니다. 연결 안 됨: `InvalidStateError` |
| `suggest(text: string, cursor?: number)` | `Promise<Suggestion[]>` | WRITE | 명령 자동 완성: `{text, start, end, tooltip}`(`start`부터 `end`까지를 바꿈). `cursor`의 기본값은 끝입니다. 글이 `/`로 시작하고 접속해 있을 때만 결과가 있습니다(100개까지) |
| `draft()` | string | WRITE | 채팅 화면이 열릴 때의 처음 글자(`/` 키로 열었으면 `'/'`, 아니면 `''`) |

**ChatMessage**: `{text, spans, json}`. 일반 글자, Span, `<rich-text json>`용 원본 JSON 텍스트 컴포넌트(또는 `null`).

| 이벤트 | 페이로드 |
|---|---|
| `message` | 새 ChatMessage(여러 개면 오래된 것부터, 틱마다 50개까지) |

## uiux:advancements

READ. 서버가 보낸 것만 보이며, 숨겨진 발전 과제는 달성하기 전까지 나오지 않습니다.

| 함수 | 반환 | 레벨 | 비고 |
|---|---|---|---|
| `tabs()` | Advancement[] | READ | 탭(최상위 발전 과제). 서버 밖에서는 비어 있음 |
| `tree(tab: string)` | Advancement[] | READ | 한 탭의 발전 과제. 위에서 아래로, 부모가 자식보다 먼저(2,000개까지). 모르는 탭: `TypeError` |

**Advancement**: `{id, parent, depth, title, description, icon, frame, done, percent, progressText}`. `parent`는 루트면 `null`, `depth`는 루트에서 0,
`icon`은 ItemInfo, `frame`은 `task`/`goal`/`challenge`, `percent`는 0–1, `progressText`는 `"3/10"` 같은 글자나 `null`입니다. 이벤트는 없습니다.

## uiux:display

READ이며, `show`와 표시물의 `move`/`set`/`close`는 WRITE입니다. 화면을 월드에 놓습니다. 글자 대신 UIML을 보여 주는 바닐라 `text_display`라고 보면 됩니다. 표시물은 보여 주기만 합니다. 클릭, 충돌, 소리가 없습니다([월드에 놓는 표시물](Java-API-ko#월드에-놓는-표시물)).

```js
const display = require('uiux:display');
const sign = display.show('./sign.uiml', {x: 10.5, y: 65, z: -3.5, data: {price: 120}});
sign.set('price', 130);          // sign.uiml shows it with {price}
```

| 멤버 | 반환 | 레벨 | 비고 |
|---|---|---|---|
| `show(screen: string, options)` | Display | **WRITE** | `screen`은 화면 id(`mypack:sign`)나 이 문서 기준의 경로(`./sign.uiml`)입니다. 문서마다 64개까지이고, 넘으면 `QuotaExceededError`. 월드 밖이거나 표시물 안의 스크립트에서 부름: `InvalidStateError`. 잘못된 옵션: `TypeError` |
| `self` | object \| null | READ | 표시물 안의 스크립트용: `{screen, width, height, x, y, z, dimension, distance, visible, entity}`. 이 문서가 표시물 안에 있지 않으면 `null`. 여러 표시물이 문서를 함께 쓰면 가장 가까운 표시물 |

`show`의 **옵션**. `x`, `y`, `z`를 주거나 `entity`를 주세요. 둘 다 줄 수는 없습니다.

| 옵션 | 기본값 | 비고 |
|---|---|---|
| `x`, `y`, `z` | — | 아래쪽 변의 가운데가 놓일 자리 |
| `entity` | — | 따라다닐 엔티티: UUID나 플레이어 이름. 엔티티가 이 클라이언트에서 사라지면 표시물이 닫힙니다 |
| `offset` | `{x: 0, y: 0, z: 0}` | 엔티티의 발에서 떨어진 거리(블록) |
| `yaw`, `pitch` | 플레이어 쪽 | 도 단위. 앞면만 그립니다. `yaw`가 없으면 놓는 순간 플레이어가 서 있는 쪽을 봅니다 |
| `dimension` | 지금 차원 | 차원 id. 그 차원에서만 보입니다 |
| `width`, `height` | `160`, `90` | 문서 크기, 1–1024. 40픽셀이 한 블록입니다 |
| `billboard` | `fixed` | `fixed`, `vertical`, `horizontal`, `center`. 바닐라와 같습니다 |
| `viewRange` | `64` | 보이는 거리(블록) |
| `fullBright` | `false` | 주변 밝기를 무시할지 |
| `params` | `{}` | 여는 값: 문자열, 숫자, 불리언. `{params.name}`으로 읽습니다 |
| `data` | — | 이 표시물에서만 쓰는 값. 표시물 문서의 `document.data`가 됩니다: `{name}` |

**Display**

| 멤버 | 비고 |
|---|---|
| `move({x, y, z, yaw, pitch, dimension})` | 옮깁니다. 뺀 값은 그대로 둡니다. 엔티티를 따라다니던 표시물은 그 자리에 멈춥니다 |
| `set(name, value)`, `set({name: value})` | 표시물 문서의 `document.data`를 바꿉니다. `show`에 `data`를 줬을 때만 되고(`{}`도 됨), 아니면 `InvalidStateError` |
| `close()` | 없앱니다 |
| `closed` | `close()` 뒤, 월드를 나간 뒤, 따라다닐 엔티티가 없거나 사라졌을 때 `true` |
| `screen` | `show`에 넘긴 값 |

표시물이 닫힌 뒤에는 `move`, `set`, `close`가 아무것도 하지 않습니다.

표시물 안에서 `self`는 최상위가 아니라 타이머 안에서 읽으세요. 게임에 묻는 다른 호출처럼 게임이 250ms 넘게 멈추면 `TimeoutError`를 던지는데, 최상위에서 던지면 스크립트가 멈춥니다.

```js
setInterval(() => {
  const me = display.self;
  if (me) document.getElementById('distance').setAttribute('text', me.distance.toFixed(1));
}, 500);
```

- 표시물은 자기를 놓은 문서와 함께 닫힙니다. 화면을 닫은 뒤에도 남기려면 [HUD](HUD-ko) 문서에서 놓으세요.
- `show`는 기다리지 않습니다. 엔티티를 찾지 못하면 문서에 경고가 남고 `closed`가 `true`가 됩니다. 화면을 읽을 수 없으면 표시물에 오류가 나옵니다.
- `data`가 없는 표시물은 화면, 크기, `params`가 같으면 문서 하나를 함께 쓰므로 여러 개를 놓아도 비용이 적습니다. 모두 같은 내용을 보여 준다면 이렇게 하는 편이 좋습니다.
- 동시에 스크립트를 돌리는 표시물 문서는 8개까지입니다([`[displays]`](Configuration-ko#displays)).
- 팩의 파일을 고치면 표시물을 놓은 문서를 다시 불러오므로, 표시물이 닫히고 그 문서의 스크립트가 처음부터 다시 시작됩니다.
- 스크립트가 문장 수 제한에 걸려 다시 만들어지면 그 스크립트가 놓은 표시물은 없어집니다. 최상위 코드는 다시 실행되지만 `onInit`은 다시 실행되지 않습니다.

HUD 문서는 월드를 옮겨도 남지만, HUD 문서가 놓은 표시물은 닫힙니다. 늘 같은 자리에 두려면 최상위 타이머로 확인하세요.

```js
const display = require('uiux:display');
const player = require('uiux:player');
let sign = null;
setInterval(() => {
  if (player.info && (!sign || sign.closed)) sign = display.show('./sign.uiml', {x: 10.5, y: 65, z: -3.5, yaw: 180});
}, 1000);
```

## 모드가 추가하는 모듈

다른 모드는 Java에서 `UiApi.registerScriptModule(...)`로 자기 모듈을 등록할 수 있고, 스크립트는 그것을 내장 모듈처럼 `require('mymod:shop')`으로 불러옵니다.

- `uiux:` 네임스페이스는 내장 모듈 전용입니다.
- 모듈은 자기 레벨(`READ`/`WRITE`)을 선언하고, 함수 하나하나에 WRITE를 표시할 수도 있습니다. 위의 권한 규칙과 `[scripting] modules`가 내장 모듈과 똑같이 적용됩니다.
- Java와 JavaScript 사이를 오가는 데이터는 일반 데이터(null, boolean, number, string, 그리고 이것들의 맵/리스트)뿐이고, 느린 호출은 `Promise`를 돌려줍니다.
- 모듈은 내보내는 모양을 정하는 JavaScript 래퍼를 줄 수 있습니다. 래퍼가 없으면 선언한 함수마다 같은 이름의 메서드가 되고, 이벤트 메서드가 함께 붙습니다.

자세한 내용과 전체 예시는 [Java API](Java-API-ko)에 있습니다.

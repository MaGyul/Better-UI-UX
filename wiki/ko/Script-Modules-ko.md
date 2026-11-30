[English](Script-Modules) · **한국어**

# 스크립트 모듈

게임 API 는 전역에 깔려 있지 않다. 스크립트는 필요한 모듈만 `require('uiux:...')` 로 불러 쓴다.
이 페이지는 내장 모듈 전체를 정리한 것이다. 스크립트 전반(켜는 법, DOM, 타이머, 저장소, 팩 파일 `require`, Worker)은 [스크립트](Scripting-ko)에 있다.

```js
const player = require('uiux:player');      // 이름공간:이름 → 내장 모듈
const util = require('./lib/util.js');      // 그 밖은 팩 안의 파일

player.on('change', (p) => console.log(p.health));
```

내장 팩 `better_uiux:api_demo` 에서 버튼으로 모든 모듈을 불러 볼 수 있다. `/uiux open better_uiux:api_demo` 로 연다(`[scripting] enabled = true` 가 필요하다).
VS Code 확장에는 모든 모듈의 TypeScript 선언이 들어 있어 편집기에서 시그니처와 반환 타입을 볼 수 있다([VS Code 확장](VS-Code-Extension-ko)).

## 불러오기

- 모듈 이름은 `이름공간:이름`이다. 이름공간은 소문자·숫자·`_ . -`(최대 32자)이고, 이름은 그에 더해 `/` 도 쓸 수 있다(최대 64자).
- 모듈은 문서가 처음 `require` 할 때 그 문서에 연결되고, 문서가 닫히면 함께 정리된다(구독, 리스너, 핸들).
  한 문서 안에서는 어디서 불러도 같은 객체다. 문서의 스크립트든 팩 안의 다른 모듈이든 마찬가지다.
- 모듈 객체는 고정(freeze)되어 있다. 값은 평범한 데이터(객체, 배열, 글자, 숫자, 참/거짓, `null`)이고, 함수를 부르거나 속성을 읽을 때마다 새로 가져온다.
- 스크립트가 한도를 넘어 다시 시작돼도 모듈 연결은 유지된다. 다시 `require` 하면 같은 연결을 쓴다.
- Worker 안에서는 내장 모듈을 쓸 수 없다(불러오면 오류).

| 오류(`DOMException` 이름) | 언제 |
|---|---|
| `NotFoundError` | 그런 이름의 모듈이 없다 |
| `SecurityError` | `[scripting] modules` 로 막힌 모듈이거나, 서버가 연 화면에서 WRITE 모듈·함수를 썼다 |
| `TypeError` | 함수에 잘못된 인자를 넘겼다(없는 id, 범위를 벗어난 숫자, 너무 긴 글자) |
| `InvalidStateError` | 지금은 할 수 없는 호출이다(접속해 있지 않음, 열린 메뉴 없음, 이미 닫힌 화면) |
| `TimeoutError` | 게임 스레드가 250 ms 안에 답하지 않았다. 호출은 아무 일도 하지 않았다(나중에 실행되지도 않는다) |
| `OperationError` | 모듈 안에서 실패했다. 자세한 내용은 로그에만 남는다 |

## Promise 와 이벤트

언어 바꾸기, 리소스 팩 적용, 키 입력 기다리기, 월드 목록 읽기처럼 시간이 걸리는 함수는 `Promise` 를 돌려준다.
실패하면 `DOMException`(또는 `TypeError`)으로 거부된다. 작업 중에 알게 된 잘못된 인자(없는 팩·언어)와 `TimeoutError` 도 동기 예외가 아니라 거부로 온다.

```js
const options = require('uiux:options');
const keybinds = require('uiux:keybinds');

await options.setLanguage('ko_kr');      // 리소스를 다 다시 읽으면 풀린다
const key = await keybinds.capture();    // 플레이어가 다음에 누르는 키
```

모든 모듈 객체에는 같은 이벤트 메서드가 있다. 이벤트를 보내지 않는 모듈도 마찬가지다.

| 메서드 | 뜻 |
|---|---|
| `on(type, fn)` / `addEventListener(type, fn)` | 리스너를 단다 |
| `once(type, fn)` | 한 번만 받는 리스너를 단다 |
| `off(type, fn)` / `removeEventListener(type, fn)` | 리스너를 뗀다(`once` 로 단 것도 원래 함수로 뗄 수 있다) |
| `removeAllListeners(type?)` / `removeAllEventListeners(type?)` | 이벤트 하나(없으면 모든 이벤트)의 리스너를 모두 뗀다 |

이벤트 이름은 대소문자를 가리지 않는다. 리스너 안에서 `this` 는 모듈 객체이고, 인자는 이벤트 내용이다.
리스너가 던진 오류는 콘솔에 보이고, 다른 리스너는 계속 불린다.

## 권한

모듈마다, 그리고 모듈 안의 함수마다 등급이 있다.

| 등급 | 뜻 | 서버가 연 화면에서 |
|---|---|---|
| READ | 상태 읽기와 무해한 동작(UI 소리, 화면 사이 이동) | 쓸 수 있다 |
| WRITE | 게임 상태를 바꾸거나 밖으로 나가는 동작(설정 저장, 접속, 채팅·명령 보내기) | `require` 하는 순간 `SecurityError` |

- READ 모듈 안에 WRITE 함수가 있을 수 있다(`uiux:screen` 의 `press`, `uiux:hud` 의 `hide`/`show`, `uiux:inventory` 의 `click`/`quickMove`/`drop`/`close`). 서버가 연 화면에서는 그 함수만 `SecurityError` 를 던진다.
- 스크립트가 불러올 수 있는 모듈은 플레이어가 `config.toml` 의 `[scripting] modules` 로 고른다. 이 설정은 위 규칙과 별개로 함께 적용된다.

```toml
[scripting]
modules = "*"                        # 전부(기본)
# modules = "uiux:*, -uiux:chat"     # uiux 이름공간 전부, 단 chat 은 막는다
# modules = ""                       # 전부 막는다
```

항목은 쉼표나 공백으로 나눈다. `*` 는 전부, `ns:*` 는 그 이름공간 전부이고, 앞에 `-` 를 붙이면 막는다. 허용하는 항목이 하나도 맞지 않으면 막힌다.

- `uiux:chat` 의 `send('/...')` 로 보내는 명령어는 `[scripting] commands` 도 통과해야 한다. 허용할 명령어의 첫 단어를 쉼표로 나눠 적는다(`commands = "gamemode, time"`). 비워 두면(기본) 명령은 모두 거부된다.

`[scripting]` 의 나머지 설정은 [설정](Configuration-ko)에 있다.

## 모듈 목록

| 모듈 | 등급 | 다루는 것 |
|---|---|---|
| [`uiux:screen`](#uiuxscreen) | READ (`press` 는 WRITE) | 스크립트가 있는 화면, 대체한 바닐라 화면 읽기 |
| [`uiux:game`](#uiuxgame) | WRITE | 게임 정보, 화면 열기, 링크·폴더 열기, 나가기·끄기 |
| [`uiux:text`](#uiuxtext) | READ | 번역, 서식 글자, 글자 너비 |
| [`uiux:sound`](#uiuxsound) | READ | UI 소리 |
| [`uiux:options`](#uiuxoptions) | WRITE | 게임 설정, 언어, 리소스 팩, 스킨 부위 |
| [`uiux:keybinds`](#uiuxkeybinds) | WRITE | 조작 키 |
| [`uiux:clipboard`](#uiuxclipboard) | WRITE | 시스템 클립보드 |
| [`uiux:worlds`](#uiuxworlds) | WRITE | 싱글플레이 월드 |
| [`uiux:servers`](#uiuxservers) | WRITE | 멀티플레이 서버 목록, LAN 월드 |
| [`uiux:player`](#uiuxplayer) | READ | 내 플레이어의 상태 |
| [`uiux:item`](#uiuxitem) | READ | 아이템 정보 |
| [`uiux:inventory`](#uiuxinventory) | READ (`click`/`quickMove`/`drop`/`close` 는 WRITE) | 열린 컨테이너 메뉴 |
| [`uiux:hud`](#uiuxhud) | READ (`hide`/`show` 는 WRITE) | HUD 레이어, 보스바, 사이드바, 탭 목록, 제목 |
| [`uiux:chat`](#uiuxchat) | WRITE | 채팅 기록, 보내기, 명령어 자동 완성 |
| [`uiux:advancements`](#uiuxadvancements) | READ | 발전과제 탭과 트리 |

다른 모드도 자기 모듈을 추가할 수 있다. [모드가 추가하는 모듈](#모드가-추가하는-모듈)을 보라.

## 공통 타입

여러 모듈이 같은 모양을 돌려준다.

**Span**: 서식이 붙은 글자 조각 하나. `uiux:text` 의 `format()`, 아이템 이름과 툴팁, 채팅, 서버 MOTD 가 이 모양의 목록을 준다.

| 필드 | 타입 | 뜻 |
|---|---|---|
| `text` | string | 글자 |
| `color` | string \| null | `#RRGGBB`, 색이 없으면 `null` |
| `bold`, `italic`, `underlined`, `strikethrough`, `obfuscated` | boolean | 스타일 |
| `font` | string \| null | 글꼴 id(`minecraft:uniform`), 기본 글꼴이면 `null` |

**ItemInfo**: 아이템 하나. `uiux:item`, `uiux:inventory`, `uiux:hud`, `uiux:advancements` 가 준다(빈 칸은 `null`).

| 필드 | 타입 | 뜻 |
|---|---|---|
| `id` | string | 아이템 id(`minecraft:diamond_sword`) |
| `count` | number | 개수 |
| `name` / `nameSpans` | string / Span[] | 보이는 이름(서식 없는 글자 / 조각 목록) |
| `tooltip` | Span[][] | 툴팁 줄. 줄마다 조각 목록이다(바닐라 툴팁과 같은 줄) |
| `damage`, `maxDamage` | number | 닳은 정도와 최대 내구도(내구도가 없으면 `0`) |
| `enchanted` | boolean | 마법 부여 반짝임이 있는가 |
| `rarity` | string | `common`, `uncommon`, `rare`, `epic` |
| `maxStack` | number | 한 칸에 쌓을 수 있는 최대 개수 |

## uiux:screen

READ. 스크립트가 속한 화면 자신이다.

| 멤버 | 반환 | 등급 | 설명 |
|---|---|---|---|
| `info`(속성) | `{id, replaces, title, width, height, pause, open, params}` | READ | `id` 는 화면 id(`packs:x/y`, 열려 있지 않으면 `null`), `replaces` 는 대신하고 있는 바닐라 화면 id(대체 화면이 아니면 `null`), `width`/`height` 는 GUI 좌표 px, `pause` 는 게임을 멈추는 화면인지, `open` 은 이 문서가 지금 화면에 열려 있는지 |
| `id`, `replaces`, `width`, `height`(속성) | `info` 와 같다 | READ | `info` 필드의 줄임 |
| `params`(속성) | 객체 | READ | 서버가 이 화면을 열며 넘긴 값(`ServerSync.open(player, id, params)`). 없으면 `{}` |
| `back()` | — | READ | 원래 화면이 닫히던 대로 닫는다(부모 화면으로, 또는 게임으로). 이미 닫혀 있으면 `InvalidStateError` |
| `close()` | — | READ | 화면을 닫는다(게임으로. 월드 밖이면 타이틀 화면이 다시 열린다). 컨테이너(상자, 화로, 플레이어 인벤토리)가 열려 있으면 Esc 처럼 서버에서도 닫는다. 커서나 2x2 제작 칸의 아이템은 인벤토리로 돌아간다 |
| `open(ref: string)` | — | READ | 다른 화면을 연다. 팩 화면 id(`packs:x/y`) 또는 이 문서 기준 상대 경로(`./other.uiml`). 닫으면 이 화면으로 돌아온다. 서버가 연 화면에서는 팩 id 가 `SecurityError` 다. 상대 경로는 그대로 된다 |
| `foreignWidgets()` | `ForeignWidget[]` | READ | 다른 모드가 원래 화면에 붙인 위젯 `{id, mod, kind, text, key, active, x, y, width, height}`. `kind` 는 `button`, `checkbox`, `slider`, `edit`, `other` |
| `press(id: number)` | boolean | **WRITE** | 외래 위젯 하나를 누른다(`id` 는 `foreignWidgets()` 의 것). 눌렀으면 `true` |
| `vanilla()` | `{widgets, entries}` \| null | READ | 대체한 원래 화면의 위젯과 목록 줄. `vanilla="index:n"` / `vanilla="entry:n"` 요소를 만들 때 쓴다. 대체 화면이 아니면 `null` |
| `vanillaValue(path: string)` | any | READ | 원래 화면의 값 하나. 경로는 필드·메서드 이름을 점으로 잇는다(`'tabs.size'`, `'tabs.0.type'`, `'selectedTab.title'`). [읽을 수 있는 멤버](Replacing-Vanilla-Screens-ko#읽을-수-있는-멤버)만 따라가고, 그 밖의 경로는 `null`. 글자, 숫자, 참/거짓, 열거형 이름, 아이템 id, 목록(두 단계까지)을 주고 그 밖은 `null` |

`vanilla()` 의 위젯: `{index, type, kind, key, text, active, visible, x, y, width, height, list, entry, value?}`. `type` 은 자바 클래스 이름,
`kind` 는 `list`, `slider`, `edit`, `checkbox`, `cycle`, `icon`, `button`, `text`, `other` 중 하나, `key` 는 위젯 글자의 번역 키(없으면 `''`),
`list`/`entry` 는 이 위젯이 든 목록 위젯과 줄의 index(없으면 `-1`), `value` 는 슬라이더의 0~1 위치다.
줄: `{index, type, list, label, x, y, width, height}`(`label` 을 읽지 못하면 `null`).

| 이벤트 | 내용 |
|---|---|
| `resize` | `{width, height}` |
| `foreign` | 새 `foreignWidgets()` 목록(창 크기 변경 등) |
| `vanilla` | `{}`. 원래 화면의 위젯·목록 줄 구성이 바뀌었다(월드 목록을 다 읽음, 서버 추가). `vanilla()` 로 다시 읽는다 |

대체 화면에서 이것들을 어떻게 쓰는지는 [바닐라 화면 대체](Replacing-Vanilla-Screens-ko)를 보라.

## uiux:game

WRITE.

| 멤버 | 반환 | 등급 | 설명 |
|---|---|---|---|
| `info`(속성) | `GameInfo` | WRITE | `{version, launchedVersion, inWorld, singleplayer, multiplayerServer, demo, multiplayerAllowed, paused, versionText}`. `versionText` 는 타이틀 화면 왼쪽 아래 글자로, 바닐라와 같다(`Minecraft 26.x (Modded)`) |
| `splash()` | string \| null | WRITE | 타이틀 화면의 스플래시 문구. 대체한 원래 타이틀 화면이 고른 것과 같다. 옵션에서 껐으면 `null` |
| `screens()` | string[] | WRITE | `openScreen`/`openVanilla` 로 열 수 있는 바닐라 화면 id |
| `openScreen(id: string)` | — | WRITE | 바닐라 id(`minecraft:options` ...)면 대체 팩이 있을 때 그 화면이, 팩 화면 id(`packs:x`)면 그 화면이 열린다. 닫으면 지금 화면으로 돌아온다. 연 화면이 게임으로 닫힐 때 컨테이너(상자, 화로, 플레이어 인벤토리)가 열려 있었으면 서버에서도 닫는다. 모르는 바닐라 id 는 `TypeError` |
| `openVanilla(id: string)` | — | WRITE | 대체하지 않은 원래 바닐라 화면을 연다(아직 다시 만들지 않은 하위 화면용) |
| `resume()` | — | WRITE | 화면을 닫고 게임으로 돌아간다(월드 안에서만). 컨테이너(상자, 화로, 플레이어 인벤토리)가 열려 있으면 Esc 처럼 서버에서도 닫는다. 커서나 2x2 제작 칸의 아이템은 인벤토리로 돌아간다 |
| `disconnect()` | — | WRITE | 월드나 서버에서 나간다 |
| `quit()` | — | WRITE | 게임을 끈다 |
| `openLink(url: string)` | — | WRITE | 바닐라 확인 창을 거쳐 `http`/`https` 링크를 연다. 다른 형식은 `TypeError` |
| `openFolder(name: string)` | — | WRITE | 게임 폴더를 파일 탐색기로 연다(없으면 만든다): `screenshots`, `resourcepacks`, `saves`, `uiuxpacks`, `shaderpacks`, `logs`. 그 밖은 `TypeError` |

바닐라 id 는 `minecraft:title`, `pause`, `options`, `select_world`, `multiplayer`, `realms`, `language`, `accessibility`, `credits`, `advancements`,
`stats`, `video_settings`, `sound_options`, `controls`, `keybinds`, `mouse_settings`, `chat_options`, `skin_customization`, `online_options`, `font_options`
(모두 `minecraft:`) 등이다. 정확한 목록은 `screens()` 로 본다. 이벤트는 없다.

## uiux:text

READ.

| 함수 | 반환 | 등급 | 설명 |
|---|---|---|---|
| `translate(key: string, ...args)` | string | READ | 게임 번역. 인자는 글자로 바뀌어 `%s` 자리에 들어간다(16개까지). 모르는 키면 키를 그대로 돌려준다 |
| `has(key: string)` | boolean | READ | 번역 키가 있는가 |
| `format(text: string \| object \| array)` | Span[] | READ | `§` 서식 문자열이나 JSON 텍스트 컴포넌트(객체, 배열, 또는 `{`/`[` 로 시작하는 JSON 문자열)를 조각 목록으로 바꾼다. 글자는 32,768자, 조각은 2,048개까지 |
| `strip(text: string)` | string | READ | `§` 서식 코드를 지운 글자 |
| `width(text: string)` | number | READ | 게임 글꼴로 그렸을 때의 너비(GUI 좌표 px) |

이벤트는 없다.

## uiux:sound

READ.

| 함수 | 반환 | 등급 | 설명 |
|---|---|---|---|
| `play(id: string, opts?: {volume?, pitch?})` | — | READ | UI 소리를 낸다(위치 없이). `volume` 0~1, `pitch` 0.5~2(둘 다 기본 1). 리소스 팩의 소리도 이름으로 낼 수 있다 |
| `click()` | — | READ | 바닐라 버튼 클릭 소리 |

문서마다 1초에 20번까지 낼 수 있다(`play` 와 `click` 을 합쳐서). 넘으면 `QuotaExceededError`. 이벤트는 없다.
음악이나 긴 소리는 `<audio>` 요소를 쓴다([이미지·영상·소리](Images-Video-Audio-ko)).

## uiux:options

WRITE. 바닐라 옵션 화면이 쓰는 값을 그대로 읽고 바꾸며, 바꾸면 게임에 바로 적용된다.
옵션 키는 `Options` 의 필드 이름(`renderDistance`, `fov`, `entityShadows` ...)이고, 소리 크기는 `sound:<종류>`다
(`sound:master`, `music`, `record`, `weather`, `block`, `hostile`, `neutral`, `player`, `ambient`, `voice`, `ui`).

| 함수 | 반환 | 등급 | 설명 |
|---|---|---|---|
| `categories()` | `{id, title}[]` | WRITE | `video`, `sound`, `chat`, `mouse`, `accessibility`, `font` |
| `list(category: string)` | OptionItem[] | WRITE | 범주의 항목(바닐라 화면과 같은 순서). 모르는 범주는 `TypeError` |
| `get(key: string)` | OptionItem | WRITE | 항목 하나. 모르는 키는 `TypeError` |
| `set(key: string, value: boolean \| number)` | OptionItem | WRITE | `boolean` 은 true/false, `enum` 은 번호, `range` 는 정수, `slider` 는 실제 값. `change` 를 보낸다 |
| `cycle(key: string, dir?: number)` | OptionItem | WRITE | boolean/enum 을 다음 값으로. `dir` 이 음수면 앞 값으로. `change` 를 보낸다 |
| `setSlider(key: string, pos: number)` | OptionItem | WRITE | range/slider 를 0~1 위치로 정한다. `change` 를 보낸다 |
| `save()` | — | WRITE | `options.txt` 에 저장한다(대체한 옵션 화면은 닫힐 때 바닐라처럼 저장된다) |
| `languages()` | Language[] | WRITE | `{code, name, region, label, selected}` |
| `setLanguage(code: string)` | `Promise<true>` | WRITE | 언어를 바꾸고 리소스를 다시 읽는다 |
| `resourcePacks()` | `{available, selected}` | WRITE | `available` 은 `{id, title, description, compatible, required, fixed}[]`, `selected` 는 켜진 팩 id(아래 → 위) |
| `setResourcePacks(ids: string[])` | `Promise<boolean>` | WRITE | 켤 팩을 아래 → 위 순서로 정하고 다시 읽는다. 필수 팩은 늘 켜진다. 바뀐 것이 없으면 `false` 로 풀린다 |
| `modelParts()` | `{id, label, enabled}[]` | WRITE | 스킨 부위: `cape`, `jacket`, `left_sleeve`, `right_sleeve`, `left_pants_leg`, `right_pants_leg`, `hat` |
| `setModelPart(id: string, on: boolean)` | — | WRITE | 스킨 부위를 켜고 끈다 |

**OptionItem**: `{key, caption, label, type, value, values?, valueLabel?, min?, max?, slider?, tooltip, group?}`

| `type` | `value` | 추가 필드 |
|---|---|---|
| `boolean` | true/false | `values`, `valueLabel` |
| `enum` | `values`(`[{index, label}]`)의 번호 | `values`, `valueLabel` |
| `range` | 정수 | `min`, `max`, `slider`(0~1) |
| `slider` | 실제 값 | `slider`(0~1 위치) |
| `other` | 글자 | — |

`caption` 은 옵션 이름, `label` 은 바닐라 버튼에 보이는 글자(`Entity Shadows: ON`), `tooltip` 은 설명(없으면 `null`)이다.
`video` 범주의 항목에는 `group`(`quality`, `display`, `preference`)이 붙는다.

| 이벤트 | 내용 |
|---|---|
| `change` | 이 모듈로(`set`/`cycle`/`setSlider`) 바꾼 OptionItem |

## uiux:keybinds

WRITE. 키 이름은 `options.txt` 와 같다(`key.keyboard.w`, `key.keyboard.space`, `key.mouse.left`). `key.keyboard.unknown` 은 할당 안 함이다.

| 함수 | 반환 | 등급 | 설명 |
|---|---|---|---|
| `list()` | Keybind[] | WRITE | 모든 조작 키(바닐라 조작 화면 순서): `{id, label, category, categoryLabel, key, keyLabel, defaultKey, isDefault, unbound, conflict}` |
| `set(id: string, key: string)` | Keybind | WRITE | 키를 바꾸고 저장한다: `set('key.jump', 'key.keyboard.space')`. 모르는 동작이나 키 이름은 `TypeError`. `change` 를 보낸다 |
| `reset(id: string)` | Keybind | WRITE | 기본 키로 되돌린다. `change` 를 보낸다 |
| `resetAll()` | — | WRITE | 모든 키를 기본값으로. `change` 는 `{all: true}` |
| `capture()` | `Promise<string>` | WRITE | 이 화면에서 다음에 누르는 키나 마우스 버튼의 이름. Esc 는 `key.keyboard.unknown`. 키를 바꾸지는 않는다. 다른 `capture()` 나 `cancelCapture()` 를 부르면 앞의 것은 `AbortError` 로 거부된다 |
| `cancelCapture()` | — | WRITE | 기다리는 `capture()` 를 `AbortError` 로 끝낸다 |

| 이벤트 | 내용 |
|---|---|
| `change` | 이 모듈로 바꾼 Keybind, `resetAll()` 뒤에는 `{all: true}` |

## uiux:clipboard

WRITE.

| 함수 | 반환 | 등급 | 설명 |
|---|---|---|---|
| `read()` | string | WRITE | 클립보드의 글자(32,768자에서 자른다) |
| `write(text: string)` | — | WRITE | 클립보드에 글자를 넣는다. 32,768자를 넘으면 `TypeError` |

이벤트는 없다.

## uiux:worlds

WRITE. 싱글플레이 월드. `delete` 는 아무것도 묻지 않으므로 화면이 먼저 확인해야 한다.
`play`, `edit`, `rename`, `backup`, `delete` 는 `list()` 가 준 월드 `id` 만 받는다. 그 밖의 값(경로, `..`)은 없는 월드로 보고 오류를 던진다.

| 함수 | 반환 | 등급 | 설명 |
|---|---|---|---|
| `list()` | `Promise<WorldInfo[]>` | WRITE | 최근에 한 것 먼저 |
| `play(id: string)` | — | WRITE | 월드에 들어간다. 없는 id 는 `TypeError` |
| `create()` | — | WRITE | 바닐라 월드 생성 화면을 연다(닫으면 지금 화면으로) |
| `edit(id: string)` | — | WRITE | 바닐라 월드 편집 화면을 연다 |
| `rename(id: string, name: string)` | `Promise<true>` | WRITE | 표시 이름을 바꾼다(1~128자) |
| `backup(id: string)` | `Promise<number>` | WRITE | 백업을 만들고 그 크기(바이트)로 풀린다 |
| `delete(id: string)` | `Promise<true>` | WRITE | 월드를 지운다. 되돌릴 수 없다 |

**WorldInfo**

| 필드 | 뜻 |
|---|---|
| `id` | 월드 폴더 이름(다른 함수에 넘긴다) |
| `name` | 표시 이름 |
| `lastPlayed` | 마지막으로 한 시각(ms, Unix 시각) |
| `gameMode` / `gameModeLabel` | `survival`, `creative`, `adventure`, `spectator` / 표시 문구 |
| `hardcore`, `commands` | 하드코어인지, 치트(명령어)를 허용하는지 |
| `version` | 월드의 게임 버전 이름 |
| `info` | 바닐라 목록의 둘째 줄 글자 |
| `locked`, `compatible`, `experimental`, `needsConversion` | 상태 |
| `canEdit`, `canDelete` | 편집·삭제할 수 있는지 |
| `icon` | `<image src>` 에 쓸 텍스처 id(없으면 `null`) |

이벤트는 없다.

## uiux:servers

WRITE. 멀티플레이 서버 목록(`servers.dat`). 고치면 바로 저장된다.

| 함수 | 반환 | 등급 | 설명 |
|---|---|---|---|
| `list()` | ServerEntry[] | WRITE | 서버 목록 |
| `add(name: string, ip: string)` | ServerEntry | WRITE | 목록 끝에 서버를 더한다(이름 1~128자) |
| `edit(index: number, name: string, ip: string)` | ServerEntry | WRITE | 이름과 주소를 고친다. 없는 번호는 `TypeError` |
| `remove(index: number)` | — | WRITE | 서버를 지운다 |
| `move(from: number, to: number)` | — | WRITE | `from` 번째를 `to` 번째 자리로 옮긴다 |
| `ping(index: number)` | — | WRITE | 서버 하나를 핑한다. 결과는 `ping` 이벤트로 온다 |
| `pingAll()` | — | WRITE | 모든 서버를 핑한다. 서버마다 `ping` 이벤트가 온다 |
| `lan(on?: boolean)` | — | WRITE | LAN 월드 찾기를 켜거나(기본) 끈다. 찾으면 `lan` 이벤트. 네트워크가 막혀 있으면 실패할 수 있다 |
| `join(index: number)` | — | WRITE | 목록의 서버에 접속한다 |
| `connect(address: string)` | — | WRITE | 주소로 바로 접속한다(목록에 없는 서버, LAN 월드). 잘못된 주소는 `TypeError` |

**ServerEntry**

| 필드 | 뜻 |
|---|---|
| `index`, `name`, `ip` | 목록 번호(목록이 바뀌면 달라진다), 이름, 주소 |
| `state` | `initial`, `pinging`, `unreachable`, `incompatible`, `successful` |
| `motd` / `motdJson` | MOTD 조각 목록(핑 전에는 빈 목록) / `<rich-text json>` 에 그대로 넣을 원문 JSON 텍스트 컴포넌트(없으면 `null`) |
| `status` | 인원 글자(`3/20`, 없으면 `''`) |
| `ping` | 지연(ms), 모르면 `-1` |
| `online`, `max` | 접속 인원 / 최대 인원, 모르면 `null` |
| `version`, `compatible` | 서버 버전 이름, 프로토콜이 맞는지 |
| `icon` | 서버 아이콘 텍스처 id(없으면 `null`) |

| 이벤트 | 내용 |
|---|---|
| `ping` | 갱신된 ServerEntry |
| `lan` | 지금까지 찾은 LAN 월드 전체 `[{motd, address}]`(`address` 는 `connect()` 에 넘긴다) |

## uiux:player

READ.

| 멤버 | 반환 | 등급 | 설명 |
|---|---|---|---|
| `info`(속성) | PlayerInfo \| null | READ | 지금 상태. 월드 밖이면 `null` |

**PlayerInfo**

| 필드 | 뜻 |
|---|---|
| `name`, `uuid` | 이름, UUID |
| `health`, `maxHealth` | 체력 |
| `food`, `saturation` | 배고픔(0~20), 포화 |
| `armor` | 방어력 |
| `air`, `maxAir` | 남은 숨(틱) |
| `level`, `xp` | 경험치 레벨, 다음 레벨까지 진행도(0~1) |
| `gameMode` | `survival`, `creative`, `adventure`, `spectator` 또는 `null` |
| `selectedSlot` | 고른 핫바 칸 0~8 |
| `x`, `y`, `z`, `yaw`, `pitch`, `dimension` | 위치(소수 둘째 자리까지), 방향(도, 반올림), 차원 id |
| `effects` | `[{id, name, amplifier, duration, ambient}]`. `amplifier` 0 이 I 단계, `duration` 은 틱 |

| 이벤트 | 내용 |
|---|---|
| `change` | 값이 바뀔 때마다 PlayerInfo(화면이 열려 있는 동안 틱마다 확인) |

## uiux:item

READ.

| 함수 | 반환 | 등급 | 설명 |
|---|---|---|---|
| `describe(id: string, count?: number)` | ItemInfo | READ | 아이템 id 의 기본 아이템 정보(`count` 1~99, 기본 1). 없는 id 는 `TypeError` |
| `exists(id: string)` | boolean | READ | 아이템 id 가 있는가 |

이벤트는 없다. ItemInfo 는 [공통 타입](#공통-타입)에 있다.

## uiux:inventory

READ, 단 `click`/`quickMove`/`drop`/`close` 는 WRITE. 지금 열린 컨테이너 메뉴(`player.containerMenu`: 상자가 열려 있으면 상자, 아니면 플레이어 인벤토리)이고, 칸 번호는 그 메뉴의 번호다. 슬롯 클릭은 보통 바닐라가 처리하므로(`<item-slot>`, [바닐라 화면 대체](Replacing-Vanilla-Screens-ko)) 스크립트는 주로 표시와 단축 동작에 쓴다. 서버 팩 화면과 HUD 도 `menu`/`slot`/`carried`/`progress` 를 읽을 수 있다. 스크립트 없이 어느 화면이나 HUD 에 플레이어 자신의 인벤토리를 보이려면 `<item-slot>`/`<item-grid>` 를 쓴다([내장 태그 → 인벤토리 칸](Built-in-Tags-ko#인벤토리-칸)).

**인벤토리를 바꿀 수 있는 곳.** `click`, `quickMove`, `drop`, `close` 는 다음일 때만 된다.
- 지금 열린 화면의 문서(팩 화면, 대체된 바닐라·컨테이너 화면)
- 플레이어가 5초 안에 실제로 조작한 문서

조작은 그 문서에서의 마우스 누르기, 그 문서에서 누른 버튼의 떼기, 그 문서가 이미 떼어진 것을 본 키의 누르기다. 화면이 열리기 전부터 누르고 있던 키(그 자동 반복)는 치지 않는다. 다른 곳에서 누른 버튼의 떼기도 치지 않는다. 글자 입력은 따로 치지 않는다(키 누르기가 이미 친다). 마우스 이동·끌기·스크롤과 스크립트가 만든 클릭(`el.click()`)은 입력으로 치지 않는다.

스크립트가 플레이어 입력 없이 연 화면(HUD 가 `uiux:game` 의 `openScreen` 을 부른 경우 등)은 지금 화면으로 치지 않는다. 그 화면의 스크립트는 플레이어가 먼저 실제로 조작해야 누르기·버리기·닫기를 할 수 있다. 그 화면이 다시 연 화면도 같다. HUD 문서는 플레이어가 HUD 마우스 키를 누른 채 그 문서에서 누름을 받는 것(버튼, 위젯, 열린 드롭다운이나 대화상자, 오른쪽 클릭 메뉴, 누르기 스크립트 리스너가 있는 요소)을 눌렀을 때만 조작한 것으로 친다. 그 문서를 지나 아래 HUD 로 간 누르기는 치지 않는다([HUD](HUD-ko#hud-에서-마우스-쓰기)). 그 전에는 HUD 스크립트는 읽기만 된다. 거절되면 `NotAllowedError` 를 던진다.

| 함수 | 반환 | 등급 | 설명 |
|---|---|---|---|
| `menu()` | MenuInfo \| null | READ | `{type, title, containerId, size, slots}`. `type` 은 메뉴 종류 id(`minecraft:generic_9x3`, 모르면 `null`). 슬롯은 `{index, container, containerSlot, active, item}` 이고 `container` 는 `player` 또는 `menu`. 메뉴가 없으면 `null` |
| `slot(index: number)` | ItemInfo \| null | READ | 슬롯 하나의 아이템. 메뉴가 없으면 `InvalidStateError`, 없는 번호는 `TypeError` |
| `carried()` | ItemInfo \| null | READ | 커서에 든 아이템 |
| `progress()` | `{lit, burn, fuel}` \| null | READ | 화로류의 진행도(0~1). 다른 메뉴는 `null` |
| `click(index: number, button?: number, mode?: string)` | — | WRITE | 슬롯을 누른다. `button` 은 0 왼쪽 / 1 오른쪽, `swap` 이면 핫바 번호(기본 0). `mode`: `pickup`(기본), `quick_move`, `swap`, `clone`, `throw`, `pickup_all`. 지금 열린 화면이나 방금 조작한 문서만(위 참고), 아니면 `NotAllowedError` |
| `quickMove(index: number)` | — | WRITE | Shift+클릭(`click(index, 0, 'quick_move')` 와 같다). 지금 열린 화면이나 방금 조작한 문서만(위 참고), 아니면 `NotAllowedError` |
| `drop(index: number, all?: boolean)` | — | WRITE | 하나를 버린다. `all` 이면 한 묶음. 지금 열린 화면이나 방금 조작한 문서만(위 참고), 아니면 `NotAllowedError` |
| `close()` | — | WRITE | 컨테이너를 닫는다(플레이어 인벤토리면 화면을 닫는다). Esc 처럼 서버에서도 닫는다. 커서나 2x2 제작 칸의 아이템은 인벤토리로 돌아간다. 지금 열린 화면이나 방금 조작한 문서만(위 참고), 아니면 `NotAllowedError` |

| 이벤트 | 내용 |
|---|---|
| `slot` | `{index, item}`: 슬롯의 아이템이 바뀌었다 |
| `carried` | `{item}`: 커서 아이템이 바뀌었다 |
| `progress` | `{lit, burn, fuel}` |

틱마다 확인한다.

## uiux:hud

READ, 단 `hide`/`show` 는 WRITE.

| 함수 | 반환 | 등급 | 설명 |
|---|---|---|---|
| `layers()` | string[] | READ | 지금까지 그려진 HUD 레이어 id(`minecraft:hotbar` ...). Fabric 에서 다른 모드의 레이어는 한 번 보인 뒤(`hide` 뒤)에야 나온다 |
| `hidden()` | string[] | READ | 지금 숨겨진 레이어 |
| `hide(layer: string)` | boolean | **WRITE** | 바닐라나 모드의 HUD 레이어를 숨긴다. 이 화면이 닫히면 저절로 다시 보인다. 그려진 적도 없고 로더도 모르는 레이어(설치되지 않은 모드 등)면 숨기지 않고 `false`. 잘못된 id 는 `TypeError` |
| `show(layer: string)` | — | **WRITE** | `hide` 로 숨긴 레이어를 다시 보인다 |
| `bossbars()` | BossBar[] | READ | `{name, nameSpans, progress, color, overlay}`. `progress` 0~1, `color` 는 `pink`/`blue`/`red`/`green`/`yellow`/`purple`/`white`, `overlay` 는 `progress`/`notched_6`/`notched_10`/`notched_12`/`notched_20` |
| `sidebar()` | Sidebar \| null | READ | `{title, titleSpans, entries: [{name, nameSpans, score}]}`. 점수가 높은 것부터 15줄까지. 없거나 월드 밖이면 `null` |
| `tabList()` | TabListEntry[] | READ | `{name, displayName, latency, gameMode}`. 서버 밖이면 빈 목록 |
| `hotbar()` | `{selected, slots}` \| null | READ | `selected` 0~8, `slots` 는 9칸의 ItemInfo 또는 `null`. 월드 밖이면 `null` |
| `title()` | `{title, subtitle}` \| null | READ | 지금 보이는 제목(조각 목록, `subtitle` 은 `null` 일 수 있다) |
| `actionbar()` | Span[] \| null | READ | 지금 보이는 액션바 메시지 |

| 이벤트 | 내용 |
|---|---|
| `title` | `{title, subtitle}`, 사라지면 `null` |
| `actionbar` | Span[], 사라지면 `null` |

틱마다 확인한다. 레이어 id 로는 `minecraft:hotbar`, `health_bar`, `food_bar`, `armor_bar`, `experience_level`, `crosshair`, `chat`, `boss_bar`, `scoreboard` 등이 있다.
HUD 문서에서는 스크립트 없이 `<hud hide="minecraft:health_bar, minecraft:food_bar">` 로도 숨길 수 있다([HUD](HUD-ko)).

## uiux:chat

WRITE.

| 함수 | 반환 | 등급 | 설명 |
|---|---|---|---|
| `history(limit?: number)` | ChatMessage[] | WRITE | 받은 메시지(최근 것이 앞). `limit` 1~500(기본 100) |
| `sent()` | string[] | WRITE | 내가 보낸 글(위/아래 화살표 기록) |
| `send(text: string)` | — | WRITE | 채팅을 보낸다(256자까지, 빈 글은 무시). `/` 로 시작하면 명령어이고 문서의 명령 허용 목록(`[scripting] commands`)과 `mc.command` 와 같은 한도(호출 한 번에 8개, 게임 안에서는 한 번에 8개 뒤 2초마다 1개)를 통과해야 한다. 아니면 `NotAllowedError` / `QuotaExceededError`. 일반 채팅은 한 번에 5개, 그 뒤 2초마다 1개까지이고, 넘으면 `NotAllowedError`. 두 한도 모두 모든 화면과 HUD 가 같이 세고, 바닐라의 도배 추방(op 가 아니면 한 번에 10개)에 닿지 않게 한다. 제어 문자와 `§` 는 `NotAllowedError`. 접속해 있지 않으면 `InvalidStateError` |
| `suggest(text: string, cursor?: number)` | `Promise<Suggestion[]>` | WRITE | 명령어 자동 완성 `{text, start, end, tooltip}`(`start` 부터 `end` 앞까지 바꾼다). `cursor` 는 기본 글 끝. `/` 로 시작하지 않거나 접속해 있지 않으면 빈 목록(100개까지) |
| `draft()` | string | WRITE | 대체한 채팅 화면이 처음 가지고 열렸을 글(`/` 키로 열면 `'/'`). 없으면 `''` |

**ChatMessage**: `{text, spans, json}`. 서식 없는 글자, 조각 목록, `<rich-text json>` 에 그대로 넣을 원문 JSON 텍스트 컴포넌트(없으면 `null`).

| 이벤트 | 내용 |
|---|---|
| `message` | 새로 받은 ChatMessage(여럿이면 오래된 것부터, 틱마다 50개까지) |

## uiux:advancements

READ. 서버가 보내 준 것만 보인다. 숨김 발전과제는 이룰 때까지 빠진다.

| 함수 | 반환 | 등급 | 설명 |
|---|---|---|---|
| `tabs()` | Advancement[] | READ | 탭(뿌리 발전과제). 서버 밖이면 빈 목록 |
| `tree(tab: string)` | Advancement[] | READ | 탭 하나의 발전과제. 위에서 아래로, 부모 다음에 자식(2,000개까지). 모르는 탭은 `TypeError` |

**Advancement**: `{id, parent, depth, title, description, icon, frame, done, percent, progressText}`. `parent` 는 뿌리면 `null`, `depth` 는 뿌리가 0,
`icon` 은 ItemInfo, `frame` 은 `task`/`goal`/`challenge`, `percent` 는 0~1, `progressText` 는 `"3/10"` 같은 글자 또는 `null` 이다. 이벤트는 없다.

## 모드가 추가하는 모듈

다른 모드는 Java 에서 `UiApi.registerScriptModule(...)` 로 자기 모듈을 등록할 수 있다. 스크립트는 내장 모듈처럼 `require('mymod:shop')` 로 부른다.

- `uiux:` 이름공간은 내장 모듈 전용이다.
- 모듈은 자기 등급(`READ`/`WRITE`)을 정하고, 함수 하나만 WRITE 로 둘 수도 있다. 위의 권한 규칙과 `[scripting] modules` 가 내장 모듈과 똑같이 적용된다.
- Java 와 JavaScript 사이에는 평범한 데이터(null, 참/거짓, 숫자, 글자, 그것들로 만든 맵·목록)만 오간다. 오래 걸리는 호출은 `Promise` 를 돌려준다.
- 모듈은 JavaScript 래퍼를 줘서 내보내는 모양을 정할 수 있다. 래퍼가 없으면 선언한 함수마다 같은 이름의 메서드와 이벤트 메서드가 생긴다.

자세한 내용과 전체 예제는 [Java API](Java-API-ko)에 있다.

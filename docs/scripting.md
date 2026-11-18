# 스크립트 (JavaScript)

UI 문서에 JavaScript 를 붙여 화면을 **브라우저와 같은 DOM API**(`document`, `Element`, `addEventListener` ...)로 읽고 바꿀 수 있다.
스크립트는 샌드박스 안에서 돌고, 할 수 있는 일은 **문서 읽기/쓰기 · 이벤트 · 타이머 · 저장소 · 허용된 마인크래프트 명령어**로 한정된다.
`/uiux open scripting` 으로 데모를 볼 수 있다. 설계는 [script-dom-plan.md](script-dom-plan.md).

## 켜기

기본은 **꺼져 있다**(신뢰할 수 있는 UI 에서만 켜세요).

```toml
# config/better-uiux/config.toml
[scripting]
enabled = true
commands = "say"          # 스크립트가 실행할 수 있는 명령어의 첫 단어(쉼표로 구분). 비우면 모든 명령 거부
defaultHoldMillis = 250   # 취소 가능한 이벤트의 기본 동작을 스크립트 답을 위해 보류하는 최대 시간(ms). 0~5000
maxWorkers = 4            # 문서 하나가 동시에 띄울 수 있는 Worker 수. 0 이면 Worker 금지. 0~64
# 아래는 <mc-viewer> 가 있는 문서에만 적용된다(생략하면 기본값). 범위를 벗어난 값은 가까운 한계로 맞춰진다.
maxCallMillis = 1500      # 호출 한 번의 최대 시간(ms). 100~30000
maxStatements = 5000000   # 호출 한 번의 최대 문장 수. 10000~100000000
maxHostCalls = 200000     # 호출 한 번에서 mcv 를 부를 수 있는 횟수. 100~5000000

[scripting.storage]
maxBytes       = 5242880  # storage(팩마다) .uidat 전체 크기 상한(바이트). 4096 ~ 268435456
globalMaxBytes = 5242880  # globalStorage .uidat 전체 크기 상한(바이트). 범위는 위와 같다
maxEntries     = 10000    # 저장소 하나의 항목 수 상한. 1 ~ 1000000
debounceMillis = 1000     # 마지막 변경 뒤 이만큼 조용하면 저장. 100 ~ 60000
maxWaitMillis  = 5000     # 계속 바뀌어도 첫 변경 뒤 이만큼 지나면 저장. debounceMillis ~ 600000
```

JavaScript 런타임(GraalJS 25.5)은 **선택 모듈 `script-graal`** 이다. 개발 실행(`runClient`)에는 자동으로 들어가고, 배포 jar 에는 들어 있지 않다.
런타임이 없으면 `<script>` 는 무시되고 경고만 나온다.

**배포/설치**: `./gradlew :script-graal:bundleJar` 가 `script-graal/build/libs/script-graal-<버전>-bundle.jar` 를 만든다
(GraalJS 의존성 + 우리 런타임 + Fabric/NeoForge 모드 정보가 든 모드 jar 하나, 모드 id `better_uiux_script`).
Better UI/UX 와 같이 `mods` 폴더에 넣으면 된다. 스크립트가 필요 없는 모드팩은 이 jar 를 빼면 된다.

## 문서에 연결

```xml
<screen>
  <script src="shop.uijs"/>                 <!-- config/better-uiux/ui/shop.uijs (없으면 기본 제공 리소스) -->
  <slider id="volume" onChange="script:volume"/>
  <button id="buy" text="Buy" onClick="script:buy"/>
</screen>
```

`onClick`/`onChange`/`onSubmit` 값이 `script:함수이름` 이면 그 함수가 `fn.call(요소, event)` 로 불린다(`this` 가 그 요소).
`<script>` 본문에 코드를 직접 쓸 수도 있다. 에디터의 이벤트 칸은 스크립트의 함수를 `script:이름` 으로 자동 완성한다.

```js
function onInit() {                         // 문서가 열린 직후 한 번(선택). window 의 'load' 이벤트도 온다
  document.getElementById('buy').addEventListener('click', async (e) => {
    if (!(await canBuy())) await e.cancel(); // 기본 동작(onClick 액션)을 막는다
  });
}
function buy(event) {                        // onClick="script:buy"
  document.querySelector('#status').textContent = document.getElementById('name').value + ' 구매';
  document.documentElement.style.setProperty('--accent', '#55FF55FF');
  mc.command('say hi');
}
```

## VS Code 에서 쓰기 (자동 완성·오류 표시)

게임이 스크립트 API 의 타입 정의를 만들어 둔다. VS Code(TypeScript 언어 기능)가 이것을 보고 `document`, `mc`, `require('uiux:player')` 등의
자동 완성과 **없는 함수·변수·속성 오류**를 보여 준다.

- 만드는 때: 게임 로딩이 끝난 뒤 한 번(`[editor] types = "auto"` 면 핫리로드나 에디터가 켜져 있을 때만), 그리고 `/uiux types` 로 언제든.
  내용이 같으면 다시 쓰지 않는다.
- `config/better-uiux/types/`: `uiux-dom.d.ts`(DOM), `uiux-globals.d.ts`(전역), `uiux-modules.d.ts`(내장·모드 모듈),
  `uiux-registry.d.ts`(이 게임의 아이템·블록·소리·엔티티 id → `Uiux.ItemId` 등), `uiux-css.json`(스타일 속성 목록),
  `uiux-lang.json`(지금 언어와 en_us 의 번역 키·값 — 편집기 확장이 게임이 꺼져 있을 때 쓴다).
  다른 모드의 모듈도 들어간다. 그 모드가 타입(`/assets/<모드id>/types/modules/<이름>.d.ts` 리소스 또는 `ScriptModule.typings()`)을 주지 않으면 함수 이름만 알고 인자·결과는 `any`.
- `jsconfig.json`: `config/better-uiux/ui/` 와 쓸 수 있는 폴더 팩(`uiuxpacks/<폴더>/`)에 둔다. 첫 줄의 `@uiux-generated` 표시가 있는 파일만 게임이 고친다.
  직접 설정하고 싶으면 그 줄을 지우면 된다(다시 덮어쓰지 않는다). `strict` 는 꺼 두었고, `using`/`DisposableStack` 도 검사된다.
- `onInit` 같은 훅 함수는 전역으로 선언하지 않았다(스크립트가 직접 `function onInit()` 을 만든다).
- **`.uijs` 파일**: VS Code 는 모르는 확장자를 프로젝트에 넣지 않아서, 확장 없이는 **`.js` 모듈 파일**(`require('./lib/x.js')`)만 검사된다.
  저장소의 Better UI/UX VS Code 확장([vscode/README.md](../vscode/README.md), 아직 마켓 배포 전)을 설치하면 `.uijs` 도 같은 검사·자동 완성·정의로 이동을 받는다.

## DOM API

스크립트는 **실제 문서를 직접(동기로)** 읽고 쓴다: 쓴 값은 바로 다시 읽히고, 같은 노드는 언제나 같은 객체(`===`)다.
문서는 Java 쪽에 있고, 스크립트는 허용된 메서드만 부를 수 있다(JSON 을 거치지 않는다).

**document**: `documentElement`(= `body`), `getElementById`, `querySelector` / `querySelectorAll`(정적 NodeList),
`getElementsByClassName` / `getElementsByTagName`(볼 때마다 다시 질의하는 live 목록), `createElement`, `createTextNode`, `createDocumentFragment`, `activeElement`, `addEventListener`.

**Element**

| 분류 | API |
|---|---|
| 탐색 | `parentElement` `parentNode` `children`(요소만) `childNodes`(텍스트 노드 포함, live) `firstChild` `lastChild` `nextSibling` `previousSibling` `firstElementChild` `lastElementChild` `nextElementSibling` `previousElementSibling` `childElementCount` `contains()` `isConnected` `compareDocumentPosition()` |
| 변경 | `appendChild` `insertBefore` `removeChild` `replaceChild` `append` `prepend` `before` `after` `replaceWith` `replaceChildren` `remove` `cloneNode(deep)` `normalize()` — `append('글자')` 처럼 문자열을 넘기면 텍스트 노드가 된다 |
| UIML | `innerHTML` / `outerHTML`(읽기·쓰기) `insertAdjacentHTML(위치, 조각)` `insertAdjacentElement` — 같은 기능의 별칭 `innerUIML` / `outerUIML` / `insertAdjacentUIML` |
| 속성 | `getAttribute` `setAttribute` `removeAttribute` `hasAttribute` `toggleAttribute` `getAttributeNames` `id` `className` `classList` `dataset` |
| 글자 | `textContent` / `innerText`: 읽으면 `text` 속성이 있으면 그 값, 없으면 자식 노드의 글자를 이은 것. 쓰면 자식이 텍스트 노드 하나가 되고 `text` 속성은 지워진다 |
| 스타일 | `style.color = ...`, `style.setProperty('--x', v)`, `style.removeProperty`, `style.cssText`, `getComputedStyle(el)` |
| 질의 | `querySelector` `querySelectorAll` `matches` `closest` |
| 레이아웃 | `getBoundingClientRect()` `offsetLeft/Top/Width/Height` `clientWidth/Height` — 필요하면 그 자리에서 다시 레이아웃한다(강제 레이아웃) |
| 폼 | `value` `checked` `disabled` `hidden` `focus()` `blur()` `click()` |
| 이벤트 | `addEventListener(type, fn, {capture, once, passive, signal})` `removeEventListener` `dispatchEvent` `onclick = fn` 같은 속성 |

**텍스트 노드(`Text`)**: 요소 안의 글자(`<label>안녕</label>`, `<column>앞<label/>뒤</column>`)는 텍스트 노드다.
`data` / `nodeValue` / `length`, `appendData` `insertData` `deleteData` `replaceData` `substringData`, `splitText(위치)`, `wholeText`,
`before` `after` `replaceWith` `remove`, `nextElementSibling` 을 쓸 수 있고 `new Text('글자')` 로도 만든다.

```js
const label = document.getElementById('hp');      // <label id="hp">HP 20</label>
label.firstChild.data = 'HP ' + hp;               // 글자만 바꾼다(요소와 속성은 그대로)
label.append(' ⚠');                               // 텍스트 노드가 하나 더 붙는다
label.normalize();                                // 이웃한 텍스트 노드를 하나로
```

- 위젯이 보여 주는 글자는 `text` 속성이 있으면 그 값, 없으면 **자기 자식 텍스트 노드들을 이은 것**(앞뒤 공백은 잘라 낸다)이다.
  글자 사이의 요소는 따로 그려진다(인라인 배치는 없다). 글자를 바꾸면 다음 레이아웃(또는 강제 레이아웃)에 크기가 다시 계산된다.
- 원본 XML 에서 **공백뿐인 글자(들여쓰기, 줄바꿈)는 텍스트 노드가 되지 않는다**(브라우저와 다른 점). 그래서 `childNodes` 에 빈 줄 노드가 끼지 않는다.
- `innerHTML` 은 글자와 요소가 섞인 조각을 그대로 읽고 쓴다(`'a &amp; b<label/>c'`). MutationObserver 는 `characterData` / `characterDataOldValue` 로 글자 변경을 받는다.

CSS 변수는 루트의 인라인 스타일이다: `document.documentElement.style.setProperty('--accent', '#55FF55FF')`.
선택자는 스타일시트와 같은 문법이다(조합자, 속성, `:nth-child`, `:has`, `:is` ...). `window.innerWidth/innerHeight` 는 화면 크기(GUI 픽셀).

`innerHTML`(= `innerUIML`)이 받는 글자는 HTML 이 아니라 **UIML(XML) 조각**이다: 태그는 `<br/>` 처럼 닫아야 하고, `&` 는 `&amp;` 로 쓰며,
`&nbsp;` 같은 HTML 엔티티는 없다(숫자 엔티티 `&#160;` 는 된다). 잘못된 조각은 `SyntaxError` 다.

오류는 **`DOMException`** 으로 던져진다(`e.name`: `SyntaxError` 잘못된 선택자, `NotFoundError`, `HierarchyRequestError`, `SecurityError` 막힌 속성/요소,
`QuotaExceededError` 한도 ...). `try/catch` 로 잡을 수 있다.

## 이벤트

캡처 → 대상 → 버블 순서로 전달되고(`stopPropagation`, `stopImmediatePropagation`, `composedPath()`, `isTrusted`), 경로 끝에 `document` 와 `window` 가 있다.

| 종류 | 이벤트 | 주요 필드 |
|---|---|---|
| 포인터 | `pointerdown/up/move/over/out/enter/leave`(= `mouse*`), `click`, `dblclick`, `contextmenu` | `clientX/Y` `offsetX/Y` `button` `buttons` `shiftKey` `ctrlKey` `altKey` `metaKey` |
| 휠 | `wheel` | `deltaY`(아래로 굴리면 양수) |
| 키보드 | `keydown`, `keyup`(포커스 요소, 없으면 루트) | `key`("Enter", "a", "ArrowLeft") `code`("KeyA") 수정키 |
| 글자 | `beforeinput`(넣기 전, 취소 가능) | `data` `inputType`("insertText") |
| 값 | `input`, `change`(위젯 값이 바뀌었을 때), `submit`(글자 칸에서 Enter) | |
| 포커스 | `focus`, `blur`(버블 안 함), `focusin`, `focusout` | |
| 창 | `load`, `DOMContentLoaded`, `storage` | |
| 영상·소리 | `play`, `pause`, `ended`, `timeupdate`, `seeked`, `canplay` ...(버블 안 함, [아래](#영상과-소리-htmlmediaelement)) | |

**기본 동작 취소: `await event.cancel()`** — 렌더 스레드는 스크립트를 기다리지 않는다. 대신 **passive 가 아닌 리스너가 있는 취소 가능한 이벤트**의
기본 동작을 보류해 두고, 리스너(돌려준 Promise 까지)가 끝나면 실행하고, `cancel()` 하면 버린다. `defaultHoldMillis`(기본 250ms)가 지나면 그냥 실행한다.

```js
btn.addEventListener('click', async (e) => {
  const ok = await askServer();             // 기다리는 동안 기본 동작은 보류된다(기한 안에서)
  if (!ok) {
    const canceled = await e.cancel();      // true = 막았다, false = 이미 실행됨/취소할 수 없는 이벤트/passive 리스너
  }
});
```

| 이벤트 | 막을 수 있는 기본 동작 |
|---|---|
| `click` | 버튼의 `onClick` 액션, 체크박스/라디오 토글, 위젯의 뗌 |
| `pointerdown` | 위젯 누름(슬라이더 끌기 시작 등)과 포커스 이동 |
| `keydown` | 위젯의 키 처리(Enter/Space 로 누르기, 글자 칸 편집, Tab 이동). Esc 는 막을 수 없다 |
| `beforeinput` | 글자 넣기 |
| `wheel` | 스크롤 |
| `submit` | `onSubmit` 액션 |

보류된 기본 동작은 들어온 순서대로 처리된다(연속 키 입력의 순서가 뒤바뀌지 않는다). `preventDefault()` 는 `cancel()` 과 같다(결과를 기다리지 않을 뿐).
`el.click()` 은 합성 click(`isTrusted = false`)을 보내고, 취소되지 않았으면 기본 동작을 한다. `new CustomEvent(...)` + `dispatchEvent` 도 된다.

## 영상과 소리 (HTMLMediaElement)

`<video>` 와 `<audio>` 요소([hud-and-images.md](hud-and-images.md#영상과-소리-video-audio))는 브라우저의 HTMLMediaElement 처럼 다룬다.

```js
const bgm = document.getElementById('bgm');          // <audio id="bgm" src="file:bgm.ogg" loop=""/>
bgm.addEventListener('canplay', () => bgm.play());   // 파일이 열리면 재생
bgm.volume = 0.4;
document.getElementById('skip').onclick = () => { bgm.currentTime = 30; };
bgm.addEventListener('timeupdate', () => { bar.style.width = (bgm.currentTime / bgm.duration * 100) + '%'; });
bgm.play().catch((e) => console.warn(e.name, e.message));        // NotSupportedError: 열 수 없는 파일(형식, FFmpeg 필요 ...)
```

| 분류 | API |
|---|---|
| 메서드 | `play()`(Promise: 열 수 없으면 `NotSupportedError` 로 거부) `pause()` `canPlayType(형식)`(`'maybe'` 또는 `''`) |
| 상태(읽기) | `paused` `ended` `duration`(초, 모르면 `NaN`) `readyState`(0 = 아직, 4 = 재생 가능) `error`(`{code: 4, message}` 또는 `null`) |
| 시간 | `currentTime`(초, 쓰면 그 위치로 이동. `NaN`/무한대는 `TypeError`) |
| 속성 반영 | `muted` `volume`(0~1, 벗어나면 `IndexSizeError`) `loop` `autoplay` `controls` `src` `poster` — 쓰면 요소 속성이 바뀌어 컨트롤 바와 같은 값을 본다 |

- **이벤트**(버블링하지 않는다): `loadedmetadata` → `canplay`(열림), `play`, `pause`, `ended`, `seeked`(이어서 `timeupdate`), `timeupdate`(재생 중 0.25초마다),
  `volumechange`, `error`. `onplay = fn` 같은 핸들러 속성도 된다(`onpause onended ontimeupdate onloadedmetadata oncanplay onseeked onvolumechange`).
- 파일이 스크립트보다 먼저 열려도 이벤트를 놓치지 않는다: 스크립트가 준비되는 동안 난 이벤트는 모아 두었다가 init(맨 위 코드 실행) 뒤에 순서대로 보낸다(브라우저와 같다).
- 재생 조작은 렌더 스레드에서 처리되지만 결과는 바로 보인다: `el.play(); el.paused === false`, `el.currentTime = 5; el.currentTime === 5`.
- `<video>` 는 속성이 없으면 `muted` `loop` `autoplay` 가 `true`(예전 동작), `<audio>` 는 `false` 다.
- 브라우저와 다른 점: `playbackRate`, `buffered`, `played`, `seekable`, `textTracks`, `load()`, `new Audio()` 는 없다(요소를 `createElement('audio')` 로 만든다). 자동 재생 제한은 없다.

## 타이머와 비동기

Node 의 timers 와 같은 모양이다: `setTimeout(fn, ms, ...args)`, `setInterval`, `setImmediate`, `clearTimeout/Interval/Immediate`.
돌려주는 `Timeout` 객체는 `ref()` `unref()` `hasRef()` `refresh()` `close()` 와 `[Symbol.toPrimitive]`(숫자 id 로 `clearTimeout` 가능), `[Symbol.dispose]` 를 가진다.
`requestAnimationFrame(fn)` / `cancelAnimationFrame` 은 화면이 그려질 때마다, `await nextFrame()` 은 다음 프레임까지 기다린다.
Promise / `async`·`await` / `queueMicrotask` 는 그대로 쓴다. 시각은 문서 시계를 쓴다(최소 간격 1ms, 동시에 타이머 1024개까지).

## 저장소: `storage`(= `localStorage`) 와 `globalStorage`

```js
storage.visits = (storage.visits ?? 0) + 1;   // 숫자는 숫자 그대로 저장된다(브라우저처럼 문자열로 바꾸지 않는다)
storage.setItem('best', 12345678901234567890n);
globalStorage.theme = 'dark';                 // 모든 UI 가 같이 쓴다
window.addEventListener('storage', (e) => console.log(e.key, e.oldValue, e.newValue));   // 다른 화면이 바꿨을 때
```

- 값은 **JS 원시값**만: 문자열, 숫자(`NaN`, `±Infinity`, `-0` 포함), 불리언, `null`, `undefined`, `bigint`. 꺼낼 때 같은 타입으로 돌아온다. 객체·함수는 `TypeError`.
- 메서드: `getItem` `setItem` `removeItem` `clear` `key(i)` `length` `has(key)` `keys()`, 그리고 `bytesUsed` `bytesLimit` `persistent`. 속성 접근(`storage.x = 1`, `delete storage.x`, `'x' in storage`)도 된다.
- 게임을 꺼도 남는다. 저장 위치는 UI 가 온 곳으로 정해진다(스크립트는 고를 수 없다):

| UI | `storage` | `globalStorage` |
|---|---|---|
| 폴더 UI 팩 | `<팩 폴더>/storage.uidat` | `config/better-uiux/storage.uidat` |
| `config/better-uiux/ui` | `config/better-uiux/ui/storage.uidat` | 같음 |
| zip / 모드 jar 팩 | `config/better-uiux/storage/<팩 id>.uidat` | 같음 |
| 서버가 보낸 팩 | `config/better-uiux/storage/server/<서버>/<팩 id>.uidat` | `.../storage/server/<서버>/global.uidat`(서버마다 따로) |

- 데이터는 메모리에 있고, 디스크에는 **디바운스 + 최대 대기**로 묶어 쓴다(위 config). 화면을 닫을 때, 서버를 떠날 때, 게임이 꺼질 때는 바로 쓴다.
- `.uidat` 는 체크섬(CRC32C)이 있는 바이너리 형식이다(사람이 읽을 수 없다). 임시 파일 → 디스크에 내림 → 교체 순서로 쓰고, 직전 파일을 `.bak` 으로 남긴다.
  깨진 파일은 `.bak` 으로 복구하고, 둘 다 깨졌으면 `.broken-<시각>` 으로 옮기고 빈 저장소로 시작한다(경고 표시).
- 크기 한도는 실제 파일 바이트로 센다. 넘으면 `QuotaExceededError`(맵은 바뀌지 않는다). 한도를 낮춰도 기존 파일은 그대로 불러온다(늘리는 쓰기만 막힌다).
- `storage.uidat` 는 팩 파일이 아니다: 핫 리로드, 팩 업로드, 서버 배포, `require()` 에서 빠진다. 워커에는 저장소가 없다.

## 문서 데이터: `document.data`

바인딩 문법 전체는 [uiml-reference.md](uiml-reference.md#값-바인딩).

문서의 `{이름}` 바인딩에 스크립트가 값을 준다. DOM 을 직접 고치지 않아도 글자·진행 막대 값이 바뀐다.

```xml
<label text="코인 {coins} · 첫 퀘스트 {quests.0.name} ({quests.length}개)"/>
<progress value="{quests.0.progress}" max="100"/>
```
```js
document.data.coins = 120;
document.data.quests = [{ id: 1, name: '나무 캐기', progress: 40 }];
document.data.set('shop.open', true);      // 점이 든 이름
document.data.get('coins');                // 120
delete document.data.coins;                // {coins} 는 다시 글자 그대로
```

- 값은 JSON 으로 보낸다(함수·`undefined` 는 못 보냄, 한 값의 JSON 은 256KB까지). 이름은 `영문 숫자 _ . -`, 128자까지.
- 경로: `{a.b}`(객체 필드), `{a.0}`(배열 번호), `{a.length}`(배열·글자 길이). 앞 이름은 있는데 경로가 없으면 빈 글자, 아예 모르는 이름은 `{이름}` 그대로 둔다.
- 글자: 정수인 수는 소수점 없이(`120`), 배열·객체는 JSON, `null` 은 빈 글자.
- 읽으면 **얼린 복사본**이 나온다. 제자리에서 고치는 것(`document.data.quests.push(...)`)은 `TypeError` 가 난다. 새 값을 다시 대입한다(`document.data.quests = [...old, item]`).
- 기본 제공·모드 값(`player.health`, `server.*`, `UiApi.registerDataSource`)과 이름이 같으면 바꾸지 않는다(`set` 이 `false`, 경고 한 번). 스크립트가 HUD 값을 속이지 못하게 하려는 것이다.
- 문서마다 따로이고, 문서를 닫거나 다시 불러오면 사라진다. 계속 남길 값은 `storage` 에 둔다.
- 양방향 바인딩(`<textfield value="{=draft}"/>`)으로 사용자가 바꾼 값도 `document.data.draft` 로 읽힌다. 값이 바뀐 것을 알고 싶으면
  그 요소의 `change` 이벤트(`onChange`)를 듣는다(`document.data` 자체의 변경 이벤트는 없다).
- 읽을 때마다 문서에서 지금 값을 가져온다(같은 값이면 같은 객체). 아주 큰 값을 자주 읽으면 비용이 든다.

## 모듈(`require`)과 Worker

```js
const math = require('./lib/math.js');       // 팩 안의 파일만(.js .cjs .uijs .json), 기준은 이 스크립트 파일의 폴더
const greet = require('greet');               // 팩 안의 node_modules/greet
const w = new Worker('worker.js');            // 또는 new Worker('onmessage = ...', {type: 'string'})
w.onmessage = (e) => console.log(e.data);
w.postMessage(21);
```

- `require` 는 팩 전용 읽기 전용 파일 시스템으로만 읽는다: 팩 밖 경로(`..`, 절대 경로), Node 코어 모듈(`fs` ...), 1MB 넘는 파일, 256개 넘는 모듈은 거부된다.
- 상대 경로의 기준은 브라우저 모듈(`<script type="module">` 의 `import`)과 같다: `<script src="assets/js/page.uijs">` 안에서는 **그 파일의 폴더**
  (`assets/js/`), 문서 안에 직접 쓴 인라인 `<script>` 는 문서 폴더, 불러온 모듈 안에서는 그 모듈 파일의 폴더다. 함수 안에서 나중에 부른 `require`
  (onInit, 이벤트 처리)도 그 함수가 적힌 파일을 기준으로 한다. 실행 방식은 그대로다(맨 위의 함수·변수는 전역이라 `script:fn` 과 `onInit` 이 찾는다).
- 상대 경로, 확장자 생략(`.js .cjs .uijs .json`), 폴더의 `package.json` `main` / `index.js`, 위쪽 폴더의 `node_modules`, 순환 참조, `require.resolve` 는 Node 와 같다.
- `require('uiux:player')` 처럼 `이름공간:이름` 은 **내장 모듈**이다: 게임 API 를 전역에 두지 않고 화면마다 필요한 것만 불러 쓴다. 목록과 권한은 [script-modules.md](script-modules.md).
- Worker 는 문서마다 동시에 4개까지다(`[scripting] maxWorkers` 로 0~64, 0 이면 금지). 워커 안에는 `document`·저장소가 없고 `postMessage` / `onmessage` 만 쓴다. 문서를 닫으면 함께 끝난다.

## 기본 제공 기능

GraalJS 가 기본으로 주는 것은 그대로 쓴다(직접 만들지 않았다): `console.*`(log/info/debug/warn/error/assert/time/group ...; warn/error 는 화면 경고로도 보인다),
Promise, `Proxy`, `Reflect`, `WeakRef`, `Intl`, `Iterator` 헬퍼, `performance.now()`, `TextEncoder/TextDecoder`, `crypto.getRandomValues/randomUUID`,
`DisposableStack`/`using`, 정규식 `v` 플래그, 클래스 필드, `global`. 처리되지 않은 Promise 거부와 이벤트 핸들러·타이머의 잡히지 않은 오류는
오류 화면에 파일·줄·코드 프레임·JS 스택과 함께 보인다([error-overlay.md](error-overlay.md)).
그 밖에 `structuredClone`, `queueMicrotask`, `MutationObserver`, `AbortController`, `i18n.t(키, 인자...)`(번역, [i18n.md](i18n.md)), `mc.command(줄)` 이 있다.

`eval` / `new Function` 은 막혀 있다(`EvalError`).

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
- **UI 팩 안의 화면**이라면 그 팩의 파일을 먼저 찾는다. 이름은 팩의 다른 참조(`<link href>`, `<script src>`, 이미지)와 같은 규칙으로 푼다([ui-packs.md](ui-packs.md)):
  `'hut'`(그 화면 파일이 있는 폴더의 `hut.nbt`), `'../structures/house'`, `'/structures/house'`(팩 루트 기준), `'packs:common/structures/tower'`(다른 팩: 자기 팩이거나 `dependencies` 에 적은 팩만).
  팩에 없고 이름이 `/`·`..`·`:` 없는 단순한 이름이면 위의 설정 폴더와 기본 제공 리소스에서 찾는다. 팩 밖으로 나가는 경로는 "찾을 수 없습니다" 오류가 된다.
  서버가 보내 주는 팩에는 `.nbt` 가 실리지 않는다(동기화하는 파일 형식이 아니다).
- 구조물이 월드 밖으로 나가면 **아무것도 놓지 않고** 오류가 난다(`try/catch` 로 잡을 수 있다). 이미 있는 블록은 덮어쓰고, 구조물의 빈 칸은 건드리지 않는다.
- 공기·구조물 빈칸(`structure_void`)·구조물 블록·직소 블록은 놓지 않는다. 구조물 안의 **엔티티는 무시**한다. 회전/반전은 지원하지 않는다.
- 블록 엔티티 NBT(상자 내용 등)는 글자(SNBT)로 보관하되 4096자를 넘으면 버리고 `droppedNbt` 에 센다. 파일은 압축 상태 2MB, 푼 뒤 16MB, 각 축 512칸까지.
- 파일 이름은 영문/숫자/`_ . / -` 만 가능하고 `..` 와 절대경로는 거부된다.

**틱과 이벤트**: 월드는 위젯이 화면에 그려지는 동안만 흐른다(안 보이면 멈춘다). 이벤트는 브라우저처럼 **리스너**로 받는다.

```js
target.addEventListener(name, fn)     // 줄여서 target.on(name, fn)
target.removeEventListener(name, fn)  // 줄여서 target.off(name, fn)
target.removeAllEventListener(name)   // 그 이름의 리스너를 모두 지운다(이름을 생략하면 그 대상의 리스너 전부)
target.once(name, fn)                 // 한 번만 불리고 지워진다
```

`target` 은 셋 중 하나다: **`world`**(그 월드의 이벤트), **엔티티**(그 엔티티를 맞힌 이벤트), **`mcv`**(모든 월드의 이벤트).

```js
var w = mcv.createWorld(9, 3, 9, '#view');
var cow = w.spawnEntity(2.5, 1, 2.5, 'cow');

w.on('tick', function (e) { /* e.tick, e.world */ });
w.on('blockclick', function (e) { if (e.block) w.setBlock(e.x, e.y + 1, e.z, 'oak_planks'); });
cow.on('click', function (e) { cow.jump(); });                 // 이 소를 눌렀을 때만

function onMove(e) { (document.querySelector('#pos').textContent = e.clientX + ', ' + e.clientY); }
w.on('pointermove', onMove);
w.off('pointermove', onMove);                                   // 같은 함수를 넘겨 지운다
```

| 이벤트 이름 | 언제 |
|---|---|
| `tick` | 월드 틱마다(`e.tick`, `e.world`). 스크립트가 바쁘면 그 틱은 건너뛴다 |
| `blockhover` | 마우스 아래 블록이 바뀔 때. 블록이 없으면 `e.block == null` |
| `blockclick` | 드래그 없이(4px 이내) 눌렀다 뗐을 때 |
| `entityhover` | 마우스 아래 엔티티가 바뀔 때. 엔티티가 없으면 `e.entity == null` |
| `entityclick` | 드래그 없이 엔티티를 눌렀다 뗐을 때 |
| `pointerdown` `pointermove` `pointerup` `pointerenter` `pointerleave` `wheel` | 포인터 이벤트(아래) |

- **전달 순서(버블링)**: 엔티티를 맞힌 이벤트는 **그 엔티티 → 월드 → `mcv`** 순서로 전달된다. 리스너에서 `e.stopPropagation()` 을 부르면 바깥으로 가지 않고,
  `e.stopImmediatePropagation()` 은 같은 대상의 남은 리스너도 건너뛴다. `e.target` 은 맞은 엔티티(없으면 월드), `e.currentTarget` 과 `this` 는 리스너를 건 대상이다.
- **엔티티의 이벤트 이름**은 DOM 요소처럼 짧다: `click`(= `entityclick`), `pointerdown`/`pointermove`/`pointerup`/`wheel`(그 엔티티 위에서), `pointerenter`/`pointerleave`(마우스가 그 엔티티에 들어오고 나갈 때).
  엔티티를 `remove()` 하면 그 엔티티의 리스너도 지워진다.
- 이름은 대소문자를 가리지 않는다. 같은 함수를 같은 이름에 두 번 걸어도 한 번만 불린다. 한 대상·이름에 256개까지 걸 수 있다.
- 리스너 하나가 예외를 던져도 나머지 리스너는 불리고, 그 예외는 전달이 끝난 뒤 스크립트 오류로 보고된다.
- 모든 이벤트 객체에 `e.type`(이벤트 이름)이 있다.
- **예전 방식**: 전역 함수 `onTick(tick, worldId)`, `onBlockHover(e)`, `onBlockClick(e)`, `onEntityHover(e)`, `onEntityClick(e)`, `onPointerDown/Move/Up/Enter/Leave(e)`, `onWheel(e)` 도 정의해 두면 계속 불린다(리스너보다 먼저). 새 스크립트는 리스너를 쓴다.

블록 이벤트 `e = {type, world, viewer, kind:'block', x, y, z, face, block, id, button}`, 엔티티 이벤트 `e = {type, world, viewer, kind:'entity', entity(번호), type, x, y, z, face, button}`(`viewer` 는 이벤트가 난 뷰어의 id, id 없는 뷰어면 `null`)(`x y z` 는 맞은 지점이 있는 칸). 엔티티가 블록보다 가까우면 엔티티 이벤트가 오고 그 자리의 블록 이벤트는 "블록 없음"이다. `face` 는 `up down north south east west`, `button` 은 0=좌 1=가운데 2=우(호버는 -1, 브라우저와 같은 번호). 빈 곳을 눌러도 `blockclick` 은 오며 `e.block == null` 이다.

**포인터 이벤트**(브라우저의 [PointerEvent](https://developer.mozilla.org/docs/Web/API/PointerEvent) 와 같은 이름·필드): 드래그, 누르고 있기, 휠을 직접 다룰 때 쓴다.

| 이벤트 이름 | 언제 |
|---|---|
| `pointerdown` | 뷰어 위에서 버튼을 눌렀을 때 |
| `pointermove` | 포인터가 움직였을 때(프레임당 한 번). **누른 채로는 뷰어 밖으로 나가도 계속 온다**(포인터 캡처) |
| `pointerup` | 버튼을 뗐을 때(뷰어 밖에서 떼도 온다) |
| `pointerenter`, `pointerleave` | 포인터가 뷰어에 들어오고 나갈 때(엔티티에 걸면 그 엔티티에 들어오고 나갈 때) |
| `wheel` | 휠을 굴렸을 때. 아래로 굴리면 `e.deltaY` 가 양수(한 칸 = 100), `deltaMode` 는 0 |

```js
// 이벤트 e
e.type            // 'pointerdown' | 'pointermove' | 'pointerup' | 'pointerenter' | 'pointerleave' | 'wheel'
e.button          // 바뀐 버튼: 0 = 왼쪽, 1 = 가운데, 2 = 오른쪽 (move/enter/leave/wheel 은 -1)
e.buttons         // 지금 눌려 있는 버튼 비트: 왼쪽 1, 오른쪽 2, 가운데 4
e.clientX, e.clientY      // GUI 좌표(uiml 요소의 x/y, world.project 결과와 같은 좌표계)
e.offsetX, e.offsetY      // 뷰어의 왼쪽 위 기준
e.movementX, e.movementY  // 직전 이동 이벤트 이후 움직인 양
e.shiftKey, e.ctrlKey, e.altKey
e.pointerId (1), e.pointerType ('mouse'), e.isPrimary (true)
e.world, e.viewer         // 월드 번호, 뷰어 id
e.hit             // 그 점에 보이는 블록/엔티티(world.raycast 결과와 같다) + hit.point = [x, y, z] 맞은 지점. 없으면 null
```

드래그에는 화면의 점을 월드의 점으로 바꾸는 함수가 필요하다:

```js
w.pick(sx, sy, planeY)    // 화면의 (sx, sy)를 지나는 광선이 수평면 y = planeY 와 만나는 점 {x, y, z} (만나지 않으면 null)
w.ray(sx, sy)             // 그 광선 {x, y, z, dx, dy, dz}(원점과 길이 1 의 방향): 다른 평면이나 물체와의 교차를 직접 계산할 때
```

**카메라 조작과 함께 쓰기**: 기본은 드래그하면 카메라가 돌고 휠로 확대된다. 스크립트가 드래그를 쓰려면 카메라에 알려 준다(브라우저의 `preventDefault` 대신:
스크립트가 다른 스레드에서 돌아 이벤트 안에서 기본 동작을 막을 수 없다).

```js
var cam = w.getCamera();
cam.setControls('background');  // 'orbit'(기본: 언제나 회전) | 'background'(빈 곳에서 시작한 드래그만 회전) | 'none'(회전 안 함)
cam.setWheelZoom(false);        // 휠 확대를 끄고 wheel 이벤트만 받는다

var held = null;
cow.on('pointerdown', function (e) { held = cow; });            // 소 위에서 눌렀다(엔티티에 직접 건다)
w.on('pointermove', function (e) {
  if (!held || !(e.buttons & 1)) return;
  var p = w.pick(e.clientX, e.clientY, 1);          // 바닥 윗면(y = 1) 위의 점
  if (p) held.setPosition(p.x, 1, p.z);             // 포인터를 따라 끈다
});
w.on('pointerup', function (e) { held = null; });
```

- 이동·휠 이벤트는 **합쳐진다**: 스크립트가 앞의 것을 아직 처리하지 못했으면 쌓지 않고 가장 최근 것 하나만 받는다(`movementX/Y`, `deltaY` 는 합산된다). 느린 핸들러 때문에 이벤트가 밀리지 않는다.
- 4px 넘게 움직인 뒤 떼면 `blockclick`/`entityclick` 은 오지 않는다(드래그로 본다). `pointerup` 은 항상 온다.
- `blockhover`/`blockclick`, `entityhover`/`entityclick` 도 그대로 온다(포인터 이벤트와 함께 써도 된다).
- 터치·펜, 여러 포인터, `setPointerCapture`, `preventDefault`, 캡처 단계는 없다.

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
- 시뮬레이션은 모두 **기본으로 꺼져 있고** 월드마다 켠다: 레드스톤 `setRedstone`, 블록 틱 `setBlockTicks`, 유체 흐름 `setFluidFlow`, 엔티티 `ai`/`pathTo`. 그 밖의 움직임은 `tick` 리스너에서 스크립트가 직접 지시한다.
- **성능**: 그릴 목록은 블록·보기 영역·바이옴이 바뀔 때만 고치고(블록 몇 칸만 바뀌면 그 칸과 이웃만), 이웃에 가려진 면은 그리지 않는다(속이 찬 덩어리는 겉면만).
  블록 모델은 렌더 타입마다 한 번에 묶어 그리고, 원근 카메라에서는 시야 밖의 칸을 건너뛴다.
- `raycast` 는 블록 칸 전체를 맞는 것으로 본다(계단도 한 칸). 엔티티는 **실제로 그려진 엔티티의 충돌 상자**로 맞힌다(아직 그려지지 않은 엔티티는 맞지 않는다).
- 에디터 안에서는 스크립트가 실행되지 않으므로 `mc-viewer` 는 빈 상자로 보인다.
- UI 팩의 화면에서는 `src` 가 그 문서 기준의 상대 경로다(`assets/js/shop.uijs`, `../assets/js/shop.uijs`, `/assets/js/shop.uijs`): [ui-packs.md](ui-packs.md).
- 스크립트는 **전용 스레드**에서 돈다. 문서 변경은 바로 다시 읽히고, 화면에는 그 작업이 끝난 다음 프레임에 그려진다.
- 오류(범위 밖 좌표, 알 수 없는 블록 형식 등)는 JS 예외로 던져지니 `try/catch` 로 잡을 수 있다.

## 한계와 보안

> **안내문(모드 설명/README 에 그대로 쓰세요)**: 스크립트는 샌드박스 안에서 실행되어 파일·네트워크·게임 내부에 접근할 수 없지만,
> JavaScript 런타임(GraalVM Community)이 **메모리 사용량 상한을 지원하지 않습니다.** 악의적으로 만든 스크립트가 메모리를 많이 쓸 수 있으므로,
> 스크립트는 **신뢰할 수 있는 UI 팩에서만** 켜세요(기본값은 꺼짐).

서버가 연 화면의 스크립트는 `[scripting] enabled` 가 아니라 **서버별 동의**로 정해진다. 스크립트를 쓰는 서버에 접속하면 월드에 들어가기 전에 확인 창이 뜨고,
허용한 서버의 화면에서만 스크립트가 돈다(서버가 필수로 정했으면 허용해야 접속된다). 자세한 것은 [server-sync.md](server-sync.md)의 "스크립트 동의".

시작 속도: 런타임은 처음 켜는 데 1~2초 걸려서 **백그라운드에서 준비**한다. 화면은 바로 뜨고, 준비되는 동안 누른 스크립트 버튼은 "준비 중" 경고만 낸다.


- **샌드박스**: 자바 클래스 조회, 디스크(팩 전용 `require` 읽기 외), 네트워크, 프로세스, 환경 변수에 접근할 수 없다. 스크립트가 부를 수 있는 Java 메서드는
  문서 API 다리(`@HostAccess.Export`)뿐이고, `getClass` 같은 리플렉션은 보이지 않는다. `eval`/`new Function` 도 막혀 있다.
- **보호 규칙**: `template` 속성은 바꿀 수 없다. `src` 는 게임 텍스처 id(`minecraft:textures/...`)와 GUI 스프라이트(`sprite:...`)만 넣을 수 있다
  (속성, `style`, 인라인 style, XML 조각 모두 같은 규칙. 파일·네트워크·팩 주소는 문서에만 쓸 수 있다). `onClick` 같은 이벤트 속성에는 `script:` 값만 넣을 수 있다. `innerHTML` 등으로 `<script>` `<include>`
  `<use>` `<template>` `<link>` 를 넣을 수 없고, 루트는 지우거나 옮길 수 없다(`DOMException`).
- **상한**: 호출 한 번에 문장 500,000개 / 300ms(`<mc-viewer>` 문서는 위 설정값), 문자열 길이 1,000,000, 문서 변경 20,000번, 명령 8개(초당 20개, 한 줄 256자),
  XML 조각 256KB(노드 5,000개), 콘솔 500줄. 초과하면 그 호출이 중단되거나 `QuotaExceededError` 가 나고 경고가 잠깐 표시된다(시간/문장 초과면 스크립트 상태는 초기화된다).
- **실행 완료 보장**: 스크립트는 전용 스레드에서 돌지만, 작업 하나(이벤트, 타이머)가 도는 동안에는 입력이 큐에 쌓이고 다시 레이아웃하지 않는다.
  그래서 스크립트가 실행되는 중에 사용자 입력이나 위젯이 값을 바꾸지 않는다(브라우저와 같다). 그리기는 이전 레이아웃으로 계속된다.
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
cow.moving                      // 이동 중이면 true (tick 리스너에서 도착 여부를 확인할 때)
cow.faceMovement = false;       // 기본은 이동 방향으로 몸을 돌린다(틱당 최대 40°). 끄면 몸 방향 유지
cow.pose = 'sleeping';          // 포즈 필드(standing/crouching/sleeping/swimming 등)
```

- 새 `moveTo`/`walkTo`/`setVelocity` 는 이전 이동을 대체한다. `setPosition` 은 순간이동이고 진행 중인 `moveTo` 는 새 위치에서 목표로 이어 간다.
- 위젯이 안 보이는 동안은 시계가 멈춘다. 스스로 길을 찾거나 돌아다니게 하려면 아래 "길찾기와 AI" 를 쓴다.

### 마네킹(플레이어 모양 엔티티)

`w.spawnEntity(x, y, z, 'mannequin')` 으로 만든 엔티티에는 **마네킹 전용 함수**가 붙는다(다른 종류의 엔티티에는 이 함수들이 없다: 부르면 `TypeError`).
보통 엔티티의 기능(`setPosition`, `walkTo`, `pathTo`, `physics`, `on('click', …)` 등)도 그대로 쓴다.

```js
var m = w.spawnEntity(4.5, 1, 4.5, 'mannequin');

// 엔티티 설정
m.setSkin('Notch');                       // 플레이어 이름의 스킨(게임이 내려받는다. 오프라인이거나 없는 이름이면 기본 스킨)
m.setPose('crouching');                   // standing | crouching | swimming | fall_flying | sleeping
m.setMainHand('left');                    // left | right
m.setHiddenLayers(['cape', 'hat']);       // 숨길 옷 겹: cape jacket left_sleeve right_sleeve left_pants_leg right_pants_leg hat
m.setDescription('상인');                 // 이름 아래의 설명 글(null 이면 숨긴다)
m.setEquipment('head', 'diamond_helmet'); // 칸: head chest legs feet mainhand offhand (null 이면 벗긴다)
m.setEquipment('chest', 'leather_chestplate', {enchanted: true, color: 0xFF3366});   // 인챈트 반짝임, 염색(가죽 갑옷 등)

// 모델의 세부 동작(null 을 주면 바닐라가 정한 값으로 돌아간다)
m.setArmPose('right', 'bow_and_arrow');   // 팔 자세: empty item block bow_and_arrow throw_trident crossbow_charge crossbow_hold spyglass toot_horn brush
m.setUsingItem(20);                       // 아이템을 20틱째 쓰는 중(활 당기기, 석궁 장전 진행도)
m.setSitting(true);                       // 탈것에 탄 것처럼 앉은 자세
m.setCrouching(true);                     // 모델만 웅크린다(setPose 와 달리 충돌 상자·눈높이는 그대로)
m.setWalkCycle(1.2, 1);                   // 걷기 주기를 고정: 위상(값이 커질수록 다리·팔이 앞뒤로 흔들린다), 세기(0~1). 인자 없이 부르면 이동에 따라 자동
m.setHeadRotation(40, -20);               // 몸을 기준으로 한 머리 방향(도): 좌우 ±90, 위아래 ±90
m.setSwimAmount(1);                       // 헤엄 자세로 넘어간 정도(0~1)
m.swing();                                // 팔을 한 번 휘두른다(6틱). m.swing('off') 는 반대 손
m.setSwing(0.5);                          // 휘두르기를 진행도(0~1)로 고정
m.getMannequin();                         // 지금 정해 둔 값들

// 관절 각도를 직접(도): 부위, 앞뒤(pitch), 좌우 돌림(yaw), 옆으로 벌림(roll)
m.setLimb('rightArm', 0, 0, 90);          // 오른팔을 옆으로 들기. 부위: head body rightArm leftArm rightLeg leftLeg
m.setLimb('leftArm', -90);                // 왼팔을 앞으로 뻗기(생략한 각도는 0)
m.setLimb('head', -35);                   // 고개 들기
m.setLimb('rightArm');                    // 각도 없이 부르면 그 부위를 푼다(바닐라 애니메이션으로)
m.clearLimbs();                           // 전부 풀기
```

- **두 가지 방식**: 바닐라 플레이어 모델은 "애니메이션 상태"(걷기 주기, 팔 자세의 종류, 휘두르기 진행도, 앉음/웅크림 …)에서 관절 각도를 계산한다.
  `setWalkCycle`, `setArmPose`, `swing` 등은 그 상태를 정하고(바닐라다운 자연스러운 자세), `setLimb` 은 계산된 뒤에 그 부위의 각도를 **덮어쓴다**(임의의 자세).
  `setLimb` 으로 정한 부위는 걷기·휘두르기의 영향을 받지 않는다. 틱마다 값을 바꾸면 직접 만든 애니메이션이 된다(`m.setLimb('rightArm', Math.sin(tick * 0.3) * 60)`).
- 손에 든 아이템과 갑옷도 덮어쓴 팔다리를 따라간다. 각도는 부위의 어깨·엉덩이 관절 기준이고 팔꿈치·무릎은 없다(플레이어 모델에 그 관절이 없다).
- `setSkin`, `setPose`, `setMainHand`, `setHiddenLayers`, `setDescription` 은 바닐라 마네킹의 NBT 로 적용된다(`getNbt()` 에 보인다). 나머지는 그릴 때마다 모델에 적용된다.
- 장비는 아이템 id 와 옵션 `{enchanted, color}` 를 정한다(그 밖의 구성 요소: 갑옷 장식, 실제 인챈트 목록 등은 없다). 모르는 아이템은 로그에 경고하고 비운다.
- 설명 글과 이름표는 `customName` 과 같은 조건으로 보인다.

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
- `ai` 를 켠 엔티티는 서 있는 동안 가까운(6블록 안) 엔티티를 가끔 바라보고, **양**은 가끔 발밑의 풀을 뜯는다(잔디 블록 → 흙, 키 작은 풀은 없어진다. `sheep.aiEat = false` 로 끈다).
- **피격**: `cow.hurt()` 는 10틱 동안 빨갛게 번쩍이게 하고, `cow.hurt(wolf)` 처럼 때린 쪽을 주면 그 반대로 밀려난다(물리를 켠 엔티티만 밀린다).
- **체력과 죽음**: `cow.health = 10` 처럼 체력을 주면 맞을 때마다 줄고(`hurt(from, damage)`, 기본 1), 0 이하가 되면 **쓰러져서 1초 뒤 사라진다**(`cow.dead`).
  체력을 주지 않은 엔티티는 아무리 맞아도 죽지 않는다. 공격하는 쪽의 세기는 `wolf.attackDamage = 2`.
- **투사체**: `w.shoot(종류, x, y, z, dx, dz[, 속도[, 쏜 엔티티]])` 는 그 방향으로 투사체를 쏜다(`w.shootArrow(...)` 는 화살의 줄임).
  위아래 성분까지 주려면 방향을 배열로 쓴다: `w.shoot('firework_rocket', x, y, z, [0, 1, 0], 0.5)`, `w.shoot('snowball', x, y, z, [1, 0.5, 0])`(높이 던지기).
  포물선으로 나는 것은 수직으로만은 쏠 수 없다(가로 성분이 있어야 한다).
  - `arrow`, `spectral_arrow`, `trident` — 포물선으로 날아가 땅·벽에 박히고, 엔티티에 맞으면 때리고(화살 2, 삼지창 8) 사라진다.
  - `snowball`, `egg` — 부딪히면 사라진다(맞은 엔티티는 번쩍이기만 한다).
  - `small_fireball` — 곧게 날아가(중력 없음) 맞은 엔티티를 5 만큼 때리고, 부딪힌 자리에 불을 붙인다. `fireball` — 부딪힌 곳에서 작게 터진다.
  - `ender_pearl` — 떨어진 곳으로 쏜 엔티티를 옮긴다(마지막 인자로 쏜 엔티티를 준다).
  - `splash_potion`, `lingering_potion`, `experience_bottle` — 부딪히면 깨져 사라진다(물약 효과·경험치는 없다).
  - `wind_charge` — 곧게 날아가 부딪힌 곳 둘레 2.5블록의 엔티티(물리를 켠 것)를 바깥·위로 밀어낸다(피해 없음).
  - `firework_rocket` — 곧게 날아가 25틱 뒤(또는 블록에 닿으면) 사라진다. 터지는 입자는 없다.
  - 디스펜서는 화살·분광 화살·눈덩이·달걀·물약·경험치 병·돌풍구·폭죽을 쏘고, 화염구 아이템(`fire_charge`)은 작은 화염구로 쏜다.
    위·아래를 보는 디스펜서는 곧게 나는 것(화염구·돌풍구·폭죽)만 쏘고 던지는 것은 그대로 둔다.
- **휘두르기**: `zombie.swing()`(반대 손은 `swing('off')`) 은 팔을 한 번 휘두른다. 팔이 있는 몹(좀비·스켈레톤·피글린·마네킹 등)과 철 골렘(두 팔을 들어 내리침)에서 보이고,
  `attack` 으로 때릴 때 자동으로 한다.
  - **몹별 공격 동작**: 때리는 순간 라바저·호글린(들이받기), 북극곰(일어서기), 워든·크리킹(긴 공격 동작)이 바닐라의 동작을 재생하고,
    `attack` 으로 누군가를 쫓는 동안 좀비·스켈레톤·일리저·좀비 피글린은 팔을 들고, 가스트·벡스는 공격 얼굴/자세가 된다.
- **공격**: `wolf.attack(cow[, 속도[, 닿는 거리]])` — 쫓아가서 닿으면 1초에 한 번 때린다(위의 `hurt`). 마네킹이 때리면 팔을 휘두른다. `stop()` 으로 그만둔다.
- **먹이 따라가기**: `cow.tempt(mannequin, 'wheat'[, 속도[, 거리]])` — 마네킹이 주 손에 그 아이템을 들고 있는 동안만 따라간다(`mannequin.setEquipment('mainhand', 'wheat')`).
- **번식**: `var baby = cow.breed(otherCow)` — 같은 종류이고 4블록 안에 있으면 둘 사이에 새끼(`{Age:-24000}`)를 소환하고 그 엔티티를 돌려준다. 먹이를 주는 과정은 없다(스크립트가 원하는 때에 부른다).
- 바닐라의 Goal/길찾기는 **쓰지 않는다**: 바닐라 몹 AI 는 서버 월드(`ServerLevel`)가 있어야만 돌아서 클라이언트의 가상 월드에서는 실행할 수 없다.
  그래서 공격·먹이 따라가기 같은 종류별 행동은 위에 적은 것 말고는 없고, 모든 엔티티가 같은 "걷기 + 어슬렁거리기" 를 한다. 그 이상은 `tick` 리스너에서 `pathTo` 로 지시한다.
- 한 틱에 새로 찾는 길은 월드당 8개까지다(엔티티가 많으면 나머지는 다음 틱에 고른다).
- **사다리·덩굴·비계**는 위아래로 오르내리는 길이 된다(꼭대기에서는 옆 바닥으로 뛰어 올라선다). `entity.onLadder` 로 매달려 있는지 읽는다.
- **헤엄**: 땅으로 가는 길이 없을 때만 물 위(수면)를 헤엄쳐 건너는 길을 찾는다. 용암은 건너지 않는다.
- **문**: 나무 문과 울타리 문은 지나갈 수 있는 길로 본다. 앞에 닫힌 문이 있으면 열고, 지나간 뒤 닫는다(철문은 못 연다). 문틈(약 0.8블록)보다 넓은 몸(소 0.9 등)은 바닐라처럼 문에 걸린다.
- **몸 폭**: 폭이 한 칸을 넘는 엔티티(라바저 1.95 등)는 양옆 칸도 비어 있는 곳으로만 길을 잡는다(한 칸짜리 문은 못 지난다).

**따라가기 / 피하기**

```js
wolf.follow(cow);               // 소를 따라다닌다(기본 초당 2블록, 2블록 안에 들어오면 서서 바라본다)
wolf.follow(cow, 6, 3);         // 초당 6블록, 3블록 거리 유지
cat.avoid(creeper);             // 크리퍼가 6블록 안에 오면 반대쪽으로 달아난다(기본 초당 4블록)
cat.avoid(creeper, 8, 5);       // 8블록 안에 오면, 초당 5블록으로
wolf.follow(null);              // 그만둔다(stop() 도 같다)
```

- 반 초(10틱)마다 상대의 지금 위치로 길을 다시 찾는다. 상대가 지워지면 그만둔다. `ai` 와 함께 켜면 따라가기/피하기가 먼저다.

**서로 밀기**: 물리를 켠 엔티티끼리 겹치면 바닐라처럼 서로 살짝 밀려 벌어진다. `entity.pushable = false` 면 밀리지 않는다(흐르는 물에도 안 밀린다).
물리 엔티티가 256개를 넘으면 밀기 계산은 건너뛴다.

## 레드스톤

`world.setRedstone(true)` 로 켠다(기본은 꺼짐: 블록은 놓은 상태 그대로). 켜면 이미 놓인 회로부터 계산하고, 월드 틱에 맞춰 바닐라와 같은 지연으로 동작한다.
결과는 블록 상태(`lit`, `powered`, `power`, `open`, `extended`)로 나타나므로 화면에는 켜진 램프, 밝아진 가루, 열린 문이 그대로 그려진다.

```js
w.setBlock(1, 1, 2, 'lever[face=floor,facing=north]');
w.fill(2, 1, 2, 5, 1, 2, 'redstone_wire');
w.setBlock(6, 1, 2, 'redstone_lamp');
w.setRedstone(true);

w.interact(1, 1, 2);            // 손으로 누른 것처럼: 레버 토글 → 가루가 켜지고 램프가 켜진다. 한 일이 있으면 true
w.getPower(6, 1, 2);            // 그 칸이 받는 신호(0~15)

w.on('blockclick', function (e) { if (e.block) w.interact(e.x, e.y, e.z); });   // 뷰어에서 클릭으로 레버·버튼·문 조작
```

| 부품 | 동작 |
|---|---|
| `redstone_block`, `lever`, `*_button`, `*_pressure_plate` | 전원. 버튼은 돌 20틱 / 나무 30틱 뒤 풀리고, 압력판은 엔티티가 그 칸에 서 있는 동안 켜진다 |
| `redstone_torch`, `redstone_wall_torch` | 받친 블록이 켜지면 2틱 뒤 꺼진다(NOT). 위 블록을 강하게 켠다 |
| `redstone_wire` | 한 칸에 1씩 약해지며 15칸. 한 칸 위/아래로 오르내리고, 연결 모양(`north/south/east/west`)과 `power` 가 자동으로 맞춰진다 |
| `repeater[facing,delay]` | `facing` 쪽(뒤)에서 받아 반대쪽(앞)으로 15 를 낸다. 지연 `delay × 2` 틱 |
| `comparator[facing,mode]` | 뒤의 신호, 또는 **뒤 보관함이 찬 정도**(비어 있으면 0, 아니면 1 + 찬 비율 × 14)를 **세기 그대로** 앞으로 낸다(2틱 지연). 옆의 신호(가루·레드스톤 블록·리피터·비교기)가 더 세면 꺼지고(`mode=compare`), `mode=subtract` 면 뒤 − 옆을 낸다 |
| `observer[facing]` | `facing` 쪽 칸의 블록(상태 포함)이 바뀌면 2틱 뒤 반대쪽으로 2틱짜리 신호를 낸다 |
| `hopper[facing]` | 8틱마다 아이템 하나씩: 위 보관함에서 꺼내고 `facing` 쪽(기본 아래) 보관함에 넣는다. 신호를 받으면 멈춘다 |
| `dropper`, `dispenser` | 신호가 **들어오는 순간** 4틱 뒤 아이템 하나를 앞의 보관함으로 옮긴다(앞에 보관함이 없으면 그 아이템은 없어진다). **디스펜서**는 쓸 수 있는 아이템이면 쓴다: 물·용암 양동이를 앞에 붓고(빈 양동이는 앞의 원천을 퍼 담는다), 부싯돌·화염구로 불을 붙이고(앞이 TNT 면 점화), TNT 를 앞에 놓고 불을 붙인다 |
| `rail`, `powered_rail`, `detector_rail` | 광산 수레가 달린다(아래 "레일과 광산 수레"). 동력 레일은 신호를 받으면 `powered=true` 가 되고, 감지 레일은 수레가 올라와 있는 동안 신호를 낸다 |
| `tnt` | 신호를 받으면 80틱 뒤 터진다: 반지름 약 3.4블록 안의 블록이 없어지고(유체와 흑요석·기반암 등은 남는다), 범위 안의 TNT 는 이어서 터지고, 가까운 물리 엔티티는 튕겨 나간다 |
| `redstone_lamp` | 신호를 받으면 켜지고, 끊기면 4틱 뒤 꺼진다 |
| `*_door`, `*_trapdoor`, `*_fence_gate` | 신호를 받으면 열린다(문은 위아래 두 칸 함께). 철문·철 다락문은 `interact` 로는 안 열린다 |
| `piston`, `sticky_piston` | 2틱 뒤 뻗어 앞의 블록을 12개까지 민다(`piston_head` 가 생긴다). 끈끈이는 접을 때 앞 블록을 끌어온다. **슬라임·꿀 블록**은 옆에 붙은 블록을 함께 끌고 간다(슬라임과 꿀은 서로 붙지 않는다, 바닥에 놓으면 바닥 블록도 붙는다). 바로 위 칸이 신호를 받아도 켜진다(준연결). 밀리는 줄에 서 있던 엔티티(위로 밀 때는 맨 위 블록에 선 엔티티)도 한 칸 옮겨진다 |

- **강한/약한 신호**는 바닐라와 같다: 레버·버튼(붙은 블록), 횃불(위 블록), 리피터(앞 블록), 압력판(아래 블록), 가루(가리키는 블록·아래 블록)가 단단한 블록을 켜고,
  켜진 블록이 옆의 부품을 켠다. 가루가 켠 블록은 다른 가루를 켜지 않는다.
- `interact(x, y, z)`: 레버 토글, 버튼 누르기, 나무 문·다락문·울타리 문 여닫기, 리피터 지연 바꾸기(1→2→3→4→1), 비교기 모드 바꾸기. 레드스톤을 켜지 않아도 블록 상태는 바뀐다(버튼이 풀리는 것은 레드스톤이 켜져 있을 때만).
- 횃불 시계처럼 끝없이 도는 회로도 된다(횃불 과열 없음). 한 틱에 부품 2만 개까지 계산하고 남으면 다음 틱에 이어 한다.
- 피스톤이 미는 블록과 피스톤 머리는 2틱에 걸쳐 **미끄러지듯** 그려진다(블록 데이터는 바로 옮겨지고 그리기만 이어진다).
- `w.explode(x, y, z, power)` 로 스크립트가 직접 폭발을 일으킬 수 있다(세기 1~8, TNT 는 4. 레드스톤을 켜지 않아도 된다).
- **떨어진 아이템**: `w.dropItem(x, y, z, 'diamond', 3)` 은 아이템 엔티티를 만들어 바닥으로 떨어뜨린다(돌려받은 엔티티는 보통 엔티티처럼 다룬다). 드로퍼·디스펜서가
  앞에 보관함이 없을 때 뱉는 아이템도 이렇게 나오고, **호퍼**는 바로 위에 떨어져 있는 아이템을 줍는다.
- 가까이(0.75블록) 떨어진 같은 아이템은 1초마다 한 묶음으로 합쳐진다(64개까지).
- **없는 것**: 노트 블록 소리, 일광 센서, 타깃,
  무게 압력판의 엔티티 수에 따른 세기(항상 15).

**보관함**(아이템): 상자·함정 상자·통·셜커 상자(27칸), 디스펜서·드로퍼(9칸), 호퍼·양조대(5칸), 화로류(3칸)에 아이템을 넣을 수 있다. 화면에는 보이지 않고,
비교기가 읽고 호퍼·드로퍼가 옮기는 대상이다. 레드스톤을 켜지 않아도 넣고 읽을 수 있다(옮기는 동작은 레드스톤이 켜져 있을 때).

```js
w.setBlock(2, 3, 1, 'chest');
w.addItem(2, 3, 1, 'wheat', 10);                    // 넣고, 실제로 들어간 개수를 돌려준다(가득 차면 덜 들어간다)
w.setItems(2, 3, 1, [{id: 'apple', count: 5}, ['stone', 64], 'stick']);   // 통째로 바꾸기({id, count} / [id, count] / 'id')
w.getItems(2, 3, 1);                                // [{id: 'minecraft:apple', count: 5}, ...]
```

- 한 칸에 64개까지(아이템 종류별 최대 개수는 보지 않는다). 블록을 다른 블록으로 바꾸면 내용물은 사라진다. 블록 엔티티 NBT(`Items`)와는 별개다.
- 흙·돌처럼 "신호를 전달하는 단단한 블록"인지는 바닐라 값을 쓴다(유리·잎·반블록은 전달하지 않는다).

### 레일과 광산 수레

`minecart`(와 `chest_minecart` 처럼 `minecart` 로 끝나는 엔티티)는 레일 칸 위에 있으면 레일을 따라 달린다. 레드스톤을 켜지 않아도 달리고,
동력 레일·감지 레일의 신호 연동만 레드스톤(`setRedstone`)이 필요하다.

```js
w.fill(1, 1, 1, 5, 1, 1, 'rail');                       // 모양(shape)을 안 주면 이웃 레일에 맞춰 이어진다(직선·굽음·오르막)
w.setBlock(6, 1, 1, 'rail[shape=south_west]');          // 직접 줄 수도 있다: 굽은 레일(서쪽에서 와서 남쪽으로)
w.setBlock(6, 1, 2, 'rail[shape=ascending_south]');     // 남쪽으로 오르막
var cart = w.spawnEntity(1.5, 1, 1.5, 'minecart');
cart.setVelocity(0.3, 0, 0);                            // 밀기: 레일이 뻗은 두 방향 중 가까운 쪽으로 달린다(블록/틱, 최대 0.4)
cart.railSpeed                                          // 지금 속도

var rider = w.spawnEntity(3.5, 1, 3.5, 'mannequin');
rider.ride(cart);                                       // 수레(또는 다른 엔티티)에 탄다: 탈것을 따라다니고 플레이어 모양은 앉은 자세가 된다
rider.dismount();                                       // 내린다. rider.riding 으로 탔는지 읽는다
```

- **레일의 모양**: `shape` 을 생략한 레일은 이웃 레일(같은 높이, 한 칸 위·아래)에 맞춰 자동으로 정해지고 이웃이 바뀌면 다시 맞춰진다
  (맞은편이면 곧게, 직각이면 굽게, 위의 레일로 이어지면 오르막. 동력·감지 레일은 굽지 않는다). 직접 준 모양은 건드리지 않는다:
  `north_south` `east_west` `ascending_north|south|east|west` `north_east` `north_west` `south_east` `south_west`.
- 수레는 달리는 레일과 나란히 놓이고 오르막에서는 경사만큼 기운다. 달리는 중에 반대쪽으로 `setVelocity` 하면 되돌아간다.
- 평지에서는 아주 조금씩 느려지고, 내리막은 빨라지고 오르막은 느려진다(힘이 다하면 되돌아 내려온다).
- **레일 끝**: 느린 수레(틱당 0.1 미만)는 마지막 칸에서 서고, 빠른 수레는 레일 밖으로 튀어나가 조금 미끄러지다 선다(**탈선**: 높은 선로였다면 바닥으로 떨어진다).
  다시 레일 칸 위에 놓이면(`setPosition`) 레일을 탄다.
- **수레끼리 부딪히면** 속도를 맞바꾼다: 달려온 수레는 서고 서 있던 수레가 달려 나간다.
- **종류별 수레**:
  - `furnace_minecart` — `cart.fuel = 200` 처럼 연료(틱)를 주면 그동안 스스로 달린다(틱당 0.2).
  - `chest_minecart`(27칸), `hopper_minecart`(5칸) — 짐칸이 있다: `cart.addItem('coal', 10)`, `cart.getItems()`. 레일 아래의 호퍼가 수레에서 꺼내 가고, 수레를 바라보는 호퍼가 수레에 싣는다.
    호퍼 수레는 둘레 1블록의 떨어진 아이템을 줍고 바로 위 보관함에서 꺼내 싣는다.
  - `tnt_minecart` — 켜진 활성화 레일(`activator_rail[powered=true]`) 위에서 터진다.
  - `spawner_minecart` — `cart.spawns = 'zombie'` 로 종류를 주면 `cart.spawnDelay`(틱, 기본 200, 최소 10)마다 둘레 2블록 안의 빈 바닥에 하나씩 소환한다.
    가까이(가로 6, 세로 4블록)에 같은 종류가 4마리 있으면 쉰다. 소환 자리는 `setSimulationSeed` 로 고정할 수 있다.
- **달리는 수레**는 닿은 엔티티(물리를 켠 것: `physics`, `ai`, 길 찾는 중)를 가는 쪽으로 밀친다. 물리를 켜지 않은 엔티티는 그대로 지나간다.
- 켜진 동력 레일(`powered_rail[powered=true]`)은 틱마다 0.04 씩 빠르게 하고(서 있는 수레도 출발시킨다), 꺼진 동력 레일은 세운다.
- **없는 것**: 커맨드 블록 수레의 동작(가상 월드에서는 의미가 없다), 탄 엔티티를 활성화 레일이 내리게 하는 것.

## 블록 틱(떨어지는 블록, 성장)

`world.setBlockTicks(true)` 로 켠다(기본은 꺼짐).

```js
w.setBlockTicks(true);
w.setBlock(3, 8, 3, 'sand');            // 2틱에 한 칸씩 떨어져 쌓인다
w.setRandomTickSpeed(100);              // 무작위 틱 속도(기본 3 = 바닐라와 같다, 0 = 성장 멈춤, 최대 4096)
w.setSimulationSeed(7);                 // 주면 늘 같은 순서로 자란다
```

- **떨어지는 블록**: 모래, 붉은 모래, 자갈, 콘크리트 가루, 모루, 용의 알. 아래가 공기·유체·충돌 없는 블록이면 내려간다(월드 바닥 아래로는 안 간다). 콘크리트 가루는 물에 닿으면 콘크리트가 된다.
  엔티티가 되지 않고 블록 데이터는 칸 단위로 움직이지만, 그릴 때는 칸 사이를 이어서 **매끄럽게 떨어지는 것처럼** 보인다.
- **무작위 틱**(4096칸마다 틱당 `randomTickSpeed` 칸을 무작위로 고른다): 밀·당근·감자·비트가 자라고(`age`), 사탕수수·선인장이 3칸까지 자라고, 잔디가 옆의 흙으로 번지고 위가 막힌 잔디는 흙이 된다.
  바닐라 속도(3)에서는 한 단계 자라는 데 분 단위가 걸리므로, 연출용으로는 속도를 올린다. 밝기와 경작지 수분은 보지 않는다.
- **묘목**(`*_sapling`)은 무작위 틱으로 나무(줄기 4~6칸 + 잎)가 된다. 가문비는 키 큰 원뿔, 자작나무는 조금 더 크고, 나머지는 참나무 모양이다. 위로 자랄 자리가 없으면 그대로 있다.
- **불**(`fire`)은 30~40틱마다 옆의 타는 블록(판자·통나무·잎·양털·책장·나무 계단/반블록/울타리 등)을 태워 없애고 주변의 빈 칸으로 번진다.
  탈 것이 없으면 얼마 뒤 꺼지고, 물에 닿으면 바로 꺼진다. 네더랙 위에서는 꺼지지 않는다. 무작위 틱 속도와 상관없이 탄다.
- **잎**(`*_leaves`)은 잎을 따라 6칸 안에 통나무가 없으면 썩어 없어진다(바닐라와 같다). 장식으로 놓은 잎을 남기려면 `oak_leaves[persistent=true]` 로 놓는다.
- **없는 것**: 얼음·눈 녹기, 구리 산화, 덩굴·켈프 성장, 경작지 마름, 큰 나무(2×2 묘목)·아카시아·벚나무 고유 모양, 용암이 불을 붙이는 것.

## 조명: 태양 방향

기본 조명(`light="3d|flat|entity"`)은 **화면에 고정**이라 카메라를 돌려도 늘 같은 쪽 면이 밝다. 스크립트로 태양을 정하면 빛이 **월드에 고정**된다
(카메라를 돌려도 같은 면이 밝고, 반대편으로 돌아가면 그늘진 면이 보인다).

```js
w.setSun(1, 2, 0.5);            // 빛이 오는 방향(월드 좌표, 길이는 상관없다). (0, 1, 0) = 바로 위
w.setSunAngle(-90, 30);         // 방위각·고도(도)로: 방위각은 yaw 와 같은 규칙(0 = +z, 90 = −x, −90 = +x), 고도 90 = 바로 위
w.setFillLight(-1, 0.5, -1);    // 보조광(두 번째 빛). 없으면 태양을 등진 면은 모두 같은 어두운 밝기다
w.setFillLight(null);           // 보조광 없애기
w.getSun();                     // [x, y, z](길이 1) 또는 null
w.clearSun();                   // 태양·보조광을 없애고 light 속성의 기본 조명으로

w.on('tick', function (e) { w.setSunAngle(-90, (e.tick % 240) * 0.75); });   // 해가 떠서 지는 연출
```

- 밝기는 바닐라 셰이더 식 그대로다: `0.4 + 0.6 × (cos(태양과 면 사이 각) + cos(보조광과 면 사이 각))`, 최대 1. 태양을 향한 면이 가장 밝고 등진 면은 0.4.
- 블록, 엔티티, 블록 엔티티가 같은 빛을 받는다. 유체(물·용암)도 면마다 같은 식으로 밝기가 정해진다(윗면과 옆면이 다르게 보인다).
- **그림자**: `w.setShadows(true)` 로 켜면(기본 꺼짐) 태양이 다른 블록에 가려진 면이 어두워진다(등진 면과 같은 밝기). 면의 네 귀퉁이에서 따로 판정해 정점마다 섞으므로
  그림자 가장자리가 면 안에서 **부드럽게** 넘어간다(해상도는 반 블록쯤). 불투명한 꽉 찬 블록만 가린다(유리·잎·반블록은 그림자를 만들지 않는다).
  엔티티는 발밑에 바닐라와 같은 **둥근 그림자**가 생기고(가장 가까운 아래 블록 위, 높이 뜰수록 옅다), 블록 그림자 안에 서 있으면 엔티티 전체가 어둡게 그려진다(몸 가운데 한 점으로 판정). 태양이 움직이거나 블록이 바뀌면 다시 계산한다
  (연달아 바뀔 때는 여섯 프레임에 한 번). 보이는 블록이 아주 많은 월드에서 매 틱 태양을 움직이면 그만큼 계산이 든다.
- 월드의 태양은 그 월드를 보여 주는 모든 뷰어에 적용된다. **뷰어마다 다르게** 하려면 카메라에 건다: `w.getCamera('#a').setSun(1, 1, 0)`, `.setFillLight(x, y, z)`, `.clearSun()`
  (뷰어의 태양이 있으면 월드의 태양 대신 그것을 쓴다). 태양을 바꿔도 그릴 목록은 다시 만들지 않는다(매 틱 바꿔도 가볍다).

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
- **물에 잠긴 블록**(`oak_slab[waterlogged=true]` 등)은 물 원천으로 친다: 그 블록은 그대로 있고 물이 흘러나온다. 블록의 모양이 통째로 막은 면으로는 새지 않는다
  (아래 반블록은 옆으로만 새고 아래로는 안 샌다).
- **엔티티**: 물리를 켠 엔티티는 흐르는 유체에 떠밀려 내려가고(바닐라와 같은 세기), 유체 안에서는 걷는 속도가 줄어든다(물 절반, 용암 1/4).
  그래서 유체 안에서는 `moveTo`/`walkTo` 가 정한 시간 안에 목표에 닿지 못할 수 있다.
- 표지판, 문, 사다리, 사탕수수, 배너처럼 바닐라에서 유체를 막는 블록은 충돌 상자가 없어도 쓸려 나가지 않고 물을 막는다.
- 한계: 그 밖에 바닐라에서는 물을 막는 "충돌 없는 블록"도 쓸려 나간다. 한 틱에 4096칸까지만 진행한다.

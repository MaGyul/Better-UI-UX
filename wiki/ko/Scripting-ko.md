[English](Scripting) · **한국어**

# 스크립트

화면에 JavaScript를 넣어 **브라우저식 DOM API**(`document`, `Element`, `addEventListener` 등)로 문서를 읽고 바꿀 수 있습니다.
스크립트는 샌드박스에서 돕니다. 문서 읽고 쓰기, 이벤트 처리, 타이머와 저장소 사용, 허용한 마인크래프트 명령어 실행만 할 수 있고 그 밖의 것은 할 수 없습니다.
게임 데이터와 동작(플레이어, 채팅, 옵션, 월드 목록 등)은 `require('uiux:...')`로 불러오는 내장 모듈에서 얻으며, 목록은 [스크립트 모듈](Script-Modules-ko)에 있습니다.
스크립트용 3D 가상 세계는 [MC Viewer](MC-Viewer-ko)에 있습니다.

`/uiux open scripting`을 실행하면 데모 화면이 열립니다.

## 켜기

스크립트는 기본적으로 **꺼져** 있습니다. 믿을 수 있는 UI에만 켜세요.

```toml
# config/better-uiux/config.toml
[scripting]
enabled = true
commands = "say"          # first words of the commands scripts may run (comma-separated). Empty = every command refused (default)
modules = "*"             # built-in modules scripts may require; see Script Modules
defaultHoldMillis = 250   # how long a cancellable event's default action waits for listeners (ms, 0–5000)
maxWorkers = 4            # Workers one document may run at once (0 = no Workers, up to 64)
# Only for documents that contain <mc-viewer> (out-of-range values are clamped):
maxCallMillis = 1500      # time limit of one call (ms, 100–30000)
maxStatements = 5000000   # statement limit of one call (10000–100000000)
maxHostCalls = 200000     # mcv calls allowed in one call (100–5000000)

[scripting.storage]
maxBytes       = 5242880  # size limit of each pack's storage file (bytes, 4096–268435456)
globalMaxBytes = 5242880  # size limit of the globalStorage file (same range)
maxEntries     = 10000    # entries per storage (1–1000000)
debounceMillis = 1000     # save once nothing changed for this long (100–60000)
maxWaitMillis  = 5000     # but save at the latest this long after the first change (debounceMillis–600000)
```

기본 파일에는 `enabled`, `commands`, `modules`만 들어 있습니다. 나머지는 필요할 때 추가하세요.

**런타임은 별도 jar입니다.** JavaScript 엔진(GraalJS)은 모드 옆 `mods/` 폴더에 넣는 `better-uiux-script-graal-<version>.jar`(모드 id `better_uiux_script`)로 배포됩니다
([설치](Installation-ko#내려받기)). 없으면 `<script>`는 경고와 함께 무시되고, 스크립트가 필요한 [바닐라 화면 대체](Replacing-Vanilla-Screens-ko)는 바닐라로 남습니다.

스크립트가 실행되는 화면:

| 화면 | 스크립트가 실행되는 조건 |
|---|---|
| 직접 여는 화면(`/uiux open`, 모드)과 [HUD](HUD-ko) 문서 | `[scripting] enabled = true` |
| `[screens] packs`의 대체 화면 | 항상(그 팩을 직접 골랐으므로). `commands`는 그대로 적용됩니다 |
| 서버가 연 화면 | 접속할 때 나오는 확인 창에서 **그 서버의** 스크립트를 허용했을 때([서버 동기화](Server-Sync-ko)). `enabled`와는 상관없습니다. READ 모듈만 쓸 수 있습니다([스크립트 모듈](Script-Modules-ko#권한)) |

엔진은 시작하는 데 1–2초가 걸려서 게임을 켤 때 백그라운드에서 준비합니다. 화면은 바로 열리지만, 준비되기 전에 스크립트 버튼을 누르면 "준비 중" 경고만 나옵니다.

## 스크립트 붙이기

```xml
<screen>
  <script src="shop.uijs"/>
  <slider id="volume" onChange="script:volume"/>
  <textfield id="name"/>
  <label id="status"/>
  <button id="buy" text="Buy" onClick="script:buy"/>
</screen>
```

- `<script src>`는 파일을 불러옵니다. 코드를 `<script>` 안에 바로 써도 됩니다. 팩에서는 `src`가 팩 경로 규칙(`assets/js/shop.uijs`, `../js/x.uijs`, `/assets/js/x.uijs`, [UI 팩](UI-Packs-ko#팩-안의-경로))을 따릅니다. `config/better-uiux/ui/`의 단독 화면은 그 폴더(와 내장 리소스)에서 `src`를 읽습니다.
- 문서의 모든 `<script>`는 **하나의 전역 스코프에서 순서대로** 실행됩니다. 한 스크립트의 최상위 함수와 변수를 다른 스크립트에서 볼 수 있습니다.
- 값이 `script:name`인 이벤트 속성(`onClick`, `onChange`, `onSubmit`, `onPress`, [UIML 레퍼런스](UIML-Reference-ko#이벤트-및-액션))은 전역 함수 `name`을 `fn.call(element, event)`로 부릅니다. `this`는 그 요소이고 `event.type`은 `'action'`입니다. 편집기의 이벤트 칸에서 스크립트 함수가 자동 완성됩니다.
- `function onInit()`(선택)은 최상위 코드가 실행된 뒤 한 번 실행됩니다. 그다음 `window`에 `DOMContentLoaded`와 `load`가 일어납니다.
- 핫 리로드나 문서 교체가 일어나면 스크립트는 처음부터 다시 시작합니다. [게임 내 편집기](In-Game-Editor-ko)의 캔버스에서는 스크립트가 돌지 않습니다(구조의 복사본을 편집하므로). 편집기를 연 화면의 스크립트는 편집기가 열려 있는 동안에도 계속 돕니다.

```js
function onInit() {                                // once, after the top-level code
  document.getElementById('buy').addEventListener('click', async (e) => {
    if (!(await canBuy())) await e.cancel();       // stop the default action (the onClick action)
  });
}

function buy(event) {                              // onClick="script:buy"
  document.querySelector('#status').textContent = document.getElementById('name').value + ' bought';
  document.documentElement.style.setProperty('--accent', '#55FF55FF');
  mc.command('say hi');                            // needs "say" in [scripting] commands
}
```

## VS Code에서 편집하기

게임은 스크립트 API 전체(DOM, 전역, 내장·모드 모듈, 게임의 아이템/블록/소리/엔티티 id, 스타일 속성, 번역 키)의 TypeScript 선언을 `config/better-uiux/types/`에, `jsconfig.json`을 `config/better-uiux/ui/`와 폴더 팩에 써 둡니다.
그러면 VS Code가 `document`, `mc`, `require('uiux:player')` 등을 자동 완성하고, 모르는 함수나 속성을 표시해 줍니다.
선언은 게임이 로드된 뒤(`[editor] types = "auto"`, 핫 리로드나 편집기를 쓸 때만) 쓰이며, `/uiux types`로 언제든 쓸 수 있습니다.

기본 VS Code는 `.js` 파일만 검사합니다. `.uijs` 파일도 똑같이 검사하고 게임과 실시간으로 연결하려면 [VS Code 확장](VS-Code-Extension-ko)을 설치하세요.
`onInit` 같은 훅 함수는 전역으로 선언되어 있지 않습니다. 스크립트가 직접 정의합니다.

## DOM API

스크립트는 **살아 있는 문서를 동기적으로** 읽고 씁니다. 쓰면 바로 반영되고, 같은 노드는 언제나 같은 객체(`===`)입니다.
문서는 Java 쪽에 있으므로 여기 나열된 메서드만 부를 수 있습니다.

**`document`**: `documentElement`(= `body`, 루트 요소), `getElementById`, `querySelector` / `querySelectorAll`(정적 목록),
`getElementsByClassName` / `getElementsByTagName`(실시간), `createElement`, `createTextNode`, `createDocumentFragment`, `activeElement`, `children`,
`hasFocus()`, `normalize()`, `data`([아래](#documentdata)), `toast(text, options)`([토스트](Built-in-Tags-ko#토스트)), 그리고 이벤트 리스너.

**Element**

| 분류 | API |
|---|---|
| 트리 | `parentElement` `parentNode` `children`(요소, 실시간) `childNodes`(텍스트 노드 포함, 실시간) `firstChild` `lastChild` `nextSibling` `previousSibling` `firstElementChild` `lastElementChild` `nextElementSibling` `previousElementSibling` `childElementCount` `hasChildNodes()` `contains()` `isConnected` `getRootNode()` `compareDocumentPosition()` `isSameNode()` `isEqualNode()` |
| 변경 | `appendChild` `insertBefore` `removeChild` `replaceChild` `append` `prepend` `before` `after` `replaceWith` `replaceChildren` `remove` `cloneNode(deep)` `normalize()`. 문자열 인수(`append('text')`)는 텍스트 노드가 됩니다 |
| UIML | `innerHTML` / `outerHTML`(읽기·쓰기) `insertAdjacentHTML(where, xml)` `insertAdjacentElement`. 별칭: `innerUIML` `outerUIML` `insertAdjacentUIML` |
| 속성 | `getAttribute` `setAttribute` `removeAttribute` `hasAttribute` `hasAttributes` `toggleAttribute` `getAttributeNames` `attributes`(복사본) `id` `className` `classList` `dataset` `title` |
| 텍스트 | `textContent` / `innerText`: `text` 속성이 있으면 그것을, 없으면 자식들의 텍스트를 이어서 읽습니다. 쓰면 자식이 텍스트 노드 하나로 바뀌고 `text`는 지워집니다 |
| 스타일 | `style.color = …`, `style.setProperty('--x', v)`, `style.removeProperty`, `style.cssText`, `getComputedStyle(el)`(읽기 전용) |
| 검색 | `querySelector` `querySelectorAll` `matches` `closest` `getElementsByClassName` `getElementsByTagName` |
| 레이아웃 | `getBoundingClientRect()` `getClientRects()` `offsetLeft/Top/Width/Height` `offsetParent` `clientWidth/Height`. 필요하면 그 자리에서 화면을 배치합니다. `scrollIntoView()`는 아직 아무것도 하지 않습니다 |
| 입력 | `value` `checked` `disabled` `hidden` `focus()` `blur()` `click()` |
| 팝오버 | `showPopover()` `hidePopover()` `togglePopover()`([popover](Built-in-Tags-ko#popover)) |
| 이벤트 | `addEventListener(type, fn, {capture, once, passive, signal})` `removeEventListener` `dispatchEvent`, `onclick = fn` 같은 핸들러 속성 |

- 선택자는 스타일시트 문법을 씁니다(결합자, 속성, `:nth-child`, `:has`, `:is` 등. [UICSS 레퍼런스](UICSS-Reference-ko)). 잘못된 선택자는 `SyntaxError`를 던집니다.
- CSS 변수는 루트의 인라인 스타일로 줍니다: `document.documentElement.style.setProperty('--accent', '#55FF55FF')`.
- `window.innerWidth` / `innerHeight`는 GUI 픽셀 단위의 화면 크기이고, `devicePixelRatio`는 항상 1입니다.

**텍스트 노드.** 요소 안의 글자(`<label>Hello</label>`, `<column>before<label/>after</column>`)는 `Text` 노드이며 `data` / `nodeValue` / `length`, `appendData` `insertData` `deleteData` `replaceData` `substringData`, `splitText(offset)`, `wholeText`, `before` `after` `replaceWith` `remove`가 있습니다. `new Text('…')`로도 만들 수 있습니다.

```js
const label = document.getElementById('hp');   // <label id="hp">HP 20</label>
label.firstChild.data = 'HP ' + hp;            // change only the text
label.append(' ⚠');                            // adds another text node
label.normalize();                             // merges neighbouring text nodes
```

- 위젯은 `text` 속성이 있으면 그것을, 없으면 **자기 직속 텍스트 노드**를 이어 붙인 글자(앞뒤 공백 제거)를 보여 줍니다. 요소 사이의 글자는 따로 배치됩니다(인라인 흐름은 없습니다).
- 브라우저와 달리 소스의 **공백뿐인 텍스트(들여쓰기, 줄바꿈)**는 텍스트 노드가 되지 않으므로 `childNodes`에 빈 노드가 없습니다.

**`innerHTML`은 HTML이 아니라 UIML(XML)입니다.** 모든 태그를 닫고(`<br/>`), `&`는 `&amp;`로 쓰세요. `&nbsp;` 같은 HTML 엔티티는 없고 숫자 형식(`&#160;`)만 됩니다.
잘못된 조각은 `SyntaxError`를 던집니다.

**오류**는 `DOMException`으로 던져지며 `e.name`은 `SyntaxError`, `NotFoundError`, `HierarchyRequestError`, `InvalidCharacterError`, `SecurityError`(막힌 속성이나 요소), `QuotaExceededError`(제한) 등입니다. `try/catch`로 처리하세요.

`MutationObserver`(`childList`, `attributes`, `characterData`, `subtree`, `attributeOldValue`, `characterDataOldValue`, `attributeFilter`)는 스크립트, 위젯, 서버 동기화가 만든 모든 변경을 각 작업이 끝날 때 받습니다.

## 이벤트

이벤트는 캡처 → 대상 → 버블 순서로 전파됩니다(`stopPropagation`, `stopImmediatePropagation`, `composedPath()`, `eventPhase`, `isTrusted`). 경로는 `document`와 `window`에서 끝납니다.
`new Event(...)`나 `new CustomEvent(...)`를 `dispatchEvent`로 보내도 똑같이 동작합니다. 대상 하나에 이벤트 종류마다 리스너를 최대 1024개 달 수 있습니다.

| 종류 | 이벤트 | 주요 필드 |
|---|---|---|
| 포인터 | `pointerdown/up/move/over/out/enter/leave`(`mouse*`로도), `click`, `dblclick`, `contextmenu`, `pointercancel`(화면을 떠날 때 버튼이 아직 눌려 있었음. `click`은 없음) | `clientX/Y` `offsetX/Y` `button` `buttons` `shiftKey` `ctrlKey` `altKey` `metaKey` |
| 휠 | `wheel` | `deltaY`(아래로 스크롤하면 양수) |
| 키보드 | `keydown`, `keyup`(포커스된 요소 또는 루트) | `key`(`"Enter"`, `"a"`, `"ArrowLeft"`) `code`(`"KeyA"`), 수정 키 |
| 텍스트 | `beforeinput`(글자를 넣기 전, 취소 가능) | `data` `inputType`(`"insertText"`) |
| 값 | `input`, `change`(위젯 값이 바뀜), `submit`(입력칸에서 Enter, 또는 `<form>`. `event.detail`에 폼 값), `reset` | |
| 슬롯 | `slotclick`(`items`로 채운 슬롯을 클릭: `index`, `button`, `shift`, `detail`, `item`, `carried`, `setItem()`, `setCarried()`), `slotdrag`(아이템을 들고 `pickup="true"` 슬롯 위로 끌기: `indices`, `button`, `carried`, `setCarried()`) | [내장 태그](Built-in-Tags-ko#스크립트나-java로-채우는-슬롯) |
| 포커스 | `focus`, `blur`(버블 안 됨), `focusin`, `focusout` | |
| 팝오버 | `toggle` | `newState`(`open` / `closed`) |
| 창 | `load`, `DOMContentLoaded`, `storage` | |
| 미디어 | `play`, `pause`, `ended`, `timeupdate` …([아래](#비디오-및-오디오)) | |

> **대체한 컨테이너 화면.** 대체한 인벤토리/상자/화로 화면에서는 `document`, `window`, 루트 요소의 포인터 리스너가 바닐라 처리를 막지 못합니다. 빈 곳(또는 스스로 누름을 받지 않는 요소)을 클릭하면 바닐라가 먼저 받으므로, GUI 밖을 클릭하면 여전히 들고 있는 아이템이 떨어지고 화면의 모드 버튼도 그대로 동작합니다. 리스너는 그 뒤에 같은 `pointerdown`/`pointerup`/`click` 이벤트를 받습니다. 스스로 누름을 받는 요소(위젯, `<button>`/`onClick`, `context-menu`, 또는 자기나 루트 아래 조상에 포인터 리스너가 있는 요소)만 클릭을 바닐라에게서 가져옵니다. 마우스 휠도 같습니다. 스크롤 영역, 휠을 받는 위젯, (루트 아래에서) 자기 `wheel` 리스너가 있는 요소 위에서는 문서가 먼저 받고, 다른 곳에서는 바닐라가 먼저 받으며(레시피 책 페이지 넘기기), 루트·`document`·`window`의 `wheel` 리스너는 바닐라가 쓰지 않았을 때만 받습니다. 다른 모드가 화면에 붙인 위젯은 그 아래의 UIML보다 먼저 클릭을 받습니다([컨테이너 화면](Replacing-Vanilla-Screens-ko#컨테이너-화면)).

### 기본 동작 취소: `await event.cancel()`

렌더 스레드는 스크립트를 기다리지 않습니다. 대신 **passive가 아닌 리스너가 있는 취소 가능한 이벤트**는 리스너(와 리스너가 돌려준 Promise)가 끝날 때까지 기본 동작을 미뤄 둡니다. 그 뒤에 실행하되, 리스너가 `cancel()`을 불렀다면 실행하지 않습니다. `defaultHoldMillis`(기본값 250 ms)가 지나면 어쨌든 실행합니다.

```js
btn.addEventListener('click', async (e) => {
  const ok = await askServer();             // the default action waits (within the time limit)
  if (!ok) {
    const canceled = await e.cancel();      // true = stopped; false = already ran, not cancellable, or a passive listener
  }
});
```

| 이벤트 | 막을 수 있는 기본 동작 |
|---|---|
| `click` | 버튼의 `onClick` 액션, 체크박스/라디오 전환, 위젯의 놓기 처리 |
| `pointerdown` | 위젯 누르기(예: 슬라이더 끌기 시작)와 포커스 이동 |
| `keydown` | 위젯의 키 처리(Enter/Space 누르기, 글자 편집, Tab). Esc는 막을 수 없습니다 |
| `beforeinput` | 글자 넣기 |
| `wheel` | 스크롤 |
| `submit` | `onSubmit` 액션 |

- 미뤄 둔 동작은 일어난 순서대로 실행되므로 빠르게 친 글자의 순서가 뒤바뀌지 않습니다.
- `preventDefault()`는 결과를 기다리지 않는 `cancel()`과 같습니다. 핸들러 속성(`el.onclick = …`)이 `false`를 돌려줘도 취소됩니다.
- `el.click()`은 합성 클릭(`isTrusted = false`)을 보내고, 아무도 취소하지 않았으면 기본 동작을 실행합니다. 인벤토리 슬롯(`<item-slot>`, `<item-grid>`)은 누르지 않습니다. 그럴 때는 [`uiux:inventory`](Script-Modules-ko#uiuxinventory)의 `click`을 쓰세요.

## 비디오 및 오디오

`<video>`와 `<audio>`는 브라우저의 HTMLMediaElement처럼 동작합니다([이미지·영상·소리](Images-Video-Audio-ko)).

```js
const bgm = document.getElementById('bgm');          // <audio id="bgm" src="file:bgm.ogg" loop=""/>
bgm.addEventListener('canplay', () => bgm.play());
bgm.volume = 0.4;
document.getElementById('skip').onclick = () => { bgm.currentTime = 30; };
bgm.addEventListener('timeupdate', () => { bar.style.width = (bgm.currentTime / bgm.duration * 100) + '%'; });
bgm.play().catch((e) => console.warn(e.name, e.message));   // NotSupportedError: the file can't be opened (format, FFmpeg needed …)
```

| 분류 | API |
|---|---|
| 메서드 | `play()`(Promise. 파일을 열 수 없으면 `NotSupportedError`로 거부) `pause()` `canPlayType(type)`(`'maybe'` 또는 `''`) |
| 상태(읽기 전용) | `paused` `ended` `duration`(초, 모르면 `NaN`) `readyState`(0 = 아직, 4 = 재생 가능) `error`(`{code: 4, message}` 또는 `null`) |
| 시간 | `currentTime`(초. 쓰면 그 위치로 이동. `NaN`/무한대는 `TypeError`) |
| 속성에 연결됨 | `muted` `volume`(0–1, 벗어나면 `IndexSizeError`) `playbackRate`(기본값 1, 0.25–4로 제한. 0 이하면 `NotSupportedError`) `preservesPitch`(기본값 `true`) `loop` `autoplay` `controls` `src` `poster`. 요소의 속성을 읽고 쓰므로 조작 막대와 늘 일치합니다 |

- **이벤트**(버블 안 됨): `loadedmetadata` → `canplay`(열림), `play`, `pause`, `ended`, `seeked`(그 뒤 `timeupdate`), `timeupdate`(재생 중 0.25초마다),
  `volumechange`, `ratechange`, `error`, `fullscreenchange`(영상). 핸들러 속성도 됩니다: `onplay onpause onended ontimeupdate onloadedmetadata oncanplay onseeked onvolumechange onratechange`.
- 스크립트가 준비되기 전에 파일이 열려도 이벤트는 사라지지 않습니다. 쌓아 두었다가 최상위 코드가 실행된 뒤 순서대로 보냅니다.
- 재생은 렌더 스레드에서 돌지만 상태는 즉시 보입니다: `el.play(); el.paused === false`, `el.currentTime = 5; el.currentTime === 5`.
- 속성이 없을 때 `<video>`는 `muted`, `loop`, `autoplay`가 기본으로 켜지고, `<audio>`는 모두 꺼져 있습니다.
- `src`/`poster`를 쓸 때는 [보호 규칙](#제한-사항-및-보안)을 따릅니다. 게임 텍스처 id와 스프라이트 말고도, 스크립트는 문서가 든 UI 팩 안의 경로(문서 기준 상대 경로 `el.src = 'next.ogg'`, 팩 루트 기준 `/media/a.ogg`)나 `file:<name>`(`config/better-uiux/images/`)을 줄 수 있습니다.
  네트워크 주소(`https://`, `//host`), 다른 팩의 주소, 바인딩은 `SecurityError`를 던집니다. 서버가 연 화면의 스크립트는 팩 경로만 쓸 수 있습니다(`file:`도 `SecurityError`). `src`를 바꾸면 그 요소의 플레이어를 새로 시작합니다.
- 없는 것: `buffered`, `played`, `seekable`, `textTracks`, `load()`, `new Audio()`(`document.createElement('audio')`를 쓰세요). 자동 재생 제한은 없습니다.

## 타이머와 비동기

Node의 타이머처럼 동작합니다: `setTimeout(fn, ms, ...args)`, `setInterval`, `setImmediate`, `clearTimeout` / `clearInterval` / `clearImmediate`.
돌려받는 `Timeout` 객체에는 `ref()`, `unref()`, `hasRef()`, `refresh()`, `close()`가 있고, 숫자 id로 바꿀 수 있으며(`clearTimeout(+t)`), `using`(`Symbol.dispose`)을 지원합니다.

- `requestAnimationFrame(fn)` / `cancelAnimationFrame`: 화면을 그릴 때마다 실행합니다. `await nextFrame()`은 다음 프레임을 기다립니다.
- Promise, `async`/`await`, `queueMicrotask`는 평소대로 동작합니다.
- 타이머는 문서 시계를 쓰며, 최소 간격은 1 ms, 타이머는 최대 1024개(애니메이션 프레임도 1024개)입니다.

## 저장소

```js
storage.visits = (storage.visits ?? 0) + 1;    // numbers stay numbers (no string conversion as in browsers)
storage.setItem('best', 12345678901234567890n);
globalStorage.theme = 'dark';                  // shared by every UI
if (worldStorage) worldStorage.home = 'base';  // this pack, this world only (null outside a world)
window.addEventListener('storage', (e) => console.log(e.key, e.oldValue, e.newValue));   // another screen changed it
```

`storage`(`localStorage`도 같음)는 UI 팩의 것이고, `globalStorage`는 모든 UI가 함께 씁니다. 둘 다 재시작해도 남습니다.
`worldStorage`는 UI 팩 **그리고 월드**의 것입니다. 월드(싱글플레이 저장 파일, 멀티플레이 서버)마다 따로 있습니다.

- 월드 밖(타이틀 화면, 접속 전 메뉴)에서 `worldStorage`는 `null`입니다. 월드에 들어가거나 나오면 열린 문서에 `key === null`, `e.storageArea === worldStorage`인
  `storage` 이벤트를 보내므로, 계속 열려 있는 HUD도 값을 다시 읽을 수 있습니다. 이전 월드에서 받아 둔 `worldStorage` 객체는 그 월드를 떠나면 `InvalidStateError`를 던집니다.

- 값은 **JS 원시값**만 됩니다: 문자열, 숫자(`NaN`, `±Infinity`, `-0` 포함), 불리언, `null`, `undefined`, `bigint`. 넣은 타입 그대로 돌아옵니다. 객체와 함수는 `TypeError`를 던지니, 객체는 `JSON.stringify`로 넣으세요.
- 메서드: `getItem` `setItem` `removeItem` `clear` `key(i)` `length` `has(key)` `keys()`, 그리고 `bytesUsed` `bytesLimit` `persistent`. 속성처럼 써도 됩니다(`storage.x = 1`, `delete storage.x`, `'x' in storage`). 없는 키의 `getItem`은 `null`을 돌려주므로, 저장된 `null`과 구별하려면 `has()`를 쓰세요.
- 어느 파일을 쓸지는 스크립트가 고를 수 없고, UI의 출처에 따라 정해집니다.

| UI | `storage` | `globalStorage` |
|---|---|---|
| 폴더 팩 | `<pack folder>/storage.uidat` | `config/better-uiux/storage.uidat` |
| `config/better-uiux/ui` | `config/better-uiux/ui/storage.uidat` | 위와 같음 |
| 내장 화면 | `config/better-uiux/storage/builtin.uidat` | 위와 같음 |
| zip 또는 모드 팩 | `config/better-uiux/storage/<pack id>.uidat` | 위와 같음 |
| 서버가 보낸 팩 | `config/better-uiux/storage/server/<server>/<pack id>.uidat` | `…/storage/server/<server>/global.uidat`(서버마다) |

| 월드 | `worldStorage` |
|---|---|
| 싱글플레이(LAN으로 연 경우도) | `<save folder>/better-uiux/<pack id>.uidat`. 월드와 함께 복사·백업됩니다 |
| 멀티플레이 | `config/better-uiux/storage/world/<server>/<pack id>.uidat` |
| 서버가 보낸 팩 | `<save folder>/better-uiux/server/<pack id>.uidat` 또는 `…/storage/server/<server>/world/<pack id>.uidat` |

그래서 남이 보낸 UI는 내 로컬 UI 데이터를 읽을 수 없습니다. `<pack id>`의 `:`는 `_`로 바뀝니다(`packs:shop` → `packs_shop.uidat`).
`worldStorage`의 제한은 `storage`와 같습니다. Java는 `doc.worldData()`로 같은 파일을 읽고 씁니다([Java API](Java-API-ko#월드-저장소)).

- 데이터는 메모리에 두었다가 **디바운스와 최대 대기 시간**(`[scripting.storage]`)에 맞춰 씁니다. 화면을 닫거나, 월드나 서버를 떠나거나, 게임을 끄면 바로 씁니다.
- `.uidat`은 CRC32C 체크섬이 붙은 바이너리 형식입니다. 임시 파일에 쓰고 플러시한 뒤 바꿔 끼우며, 이전 파일은 `.bak`으로 남깁니다.
  깨진 파일은 `.bak`에서 복구합니다. 둘 다 깨졌으면 `.broken-<time>`으로 옮기고 빈 저장소로 시작하며 경고를 띄웁니다.
- 크기 제한은 실제 파일 바이트로 잽니다. 넘으면 `QuotaExceededError`를 던지고 데이터는 바꾸지 않습니다. 제한을 낮춰도 기존 파일은 읽히며, 크기를 늘리는 쓰기만 거부됩니다.
- `storage.uidat`은 팩 파일이 아닙니다. 핫 리로드, 팩 업로드, 서버 게시, `require()`에서 무시됩니다. 워커에는 저장소가 없습니다.

## document.data

스크립트가 문서의 `{name}` 바인딩에 값을 넣어 주므로, DOM을 건드리지 않고도 글자나 진행 막대가 바뀝니다.
바인딩 문법 전체는 [UIML 레퍼런스](UIML-Reference-ko#값-바인딩)에 있습니다.

```xml
<screen>
  <script src="quests.uijs"/>
  <label text="Coins {coins} · first quest {quests.0.name} ({quests.length})"/>
  <progress value="{quests.0.progress}" max="100"/>
</screen>
```

```js
document.data.coins = 120;
document.data.quests = [{ id: 1, name: 'Chop wood', progress: 40 }];
document.data.set('shop.open', true);      // a name containing dots
document.data.get('coins');                // 120
document.data.has('coins');                // true
document.data.keys();                      // ['coins', 'quests', 'shop.open']
delete document.data.coins;                // {coins} shows as written again
```

- 값은 JSON으로 전달됩니다(함수와 `undefined`는 안 되고, 값 하나에 JSON 256 KB까지). 이름은 `letters digits _ . -`로 128자까지입니다.
- 읽으면 **얼린 복사본**이 옵니다. 그 자리에서 바꾸면(`document.data.quests.push(...)`) `TypeError`가 납니다. 새 값을 대입하세요(`document.data.quests = [...old, item]`).
  읽을 때마다 현재 값을 가져오므로, 아주 큰 값을 자주 읽으면 비용이 듭니다.
- 내장 값이나 모드 값(`player.health`, `server.*`, `UiApi.registerDataSource`)이 이미 쓰는 이름은 덮어쓰지 않습니다. `set`은 경고와 함께 `false`를 돌려주므로, 스크립트가 HUD 값을 속일 수 없습니다.
- 값은 문서의 것이라 문서를 닫거나 다시 읽으면 사라집니다. 남겨야 하는 값은 `storage`에 두세요.
- 양방향 바인딩(`<textfield value="{=draft}"/>`)을 쓰면 사용자가 고친 내용이 `document.data.draft`에 들어옵니다. `document.data`에는 변경 이벤트가 없으므로 입력 요소의 `change`를 들으세요.

## 모듈과 워커

```js
const math = require('./lib/math.js');   // a file in the pack (.js .cjs .uijs .json)
const greet = require('greet');          // node_modules/greet inside the pack
const player = require('uiux:player');   // namespace:name = a built-in module

const w = new Worker('worker.js');       // or new Worker('onmessage = …', {type: 'string'}), or new Worker(() => { … })
w.onmessage = (e) => console.log(e.data);
w.postMessage(21);
```

**팩 파일.** `require`는 팩으로 한정된 읽기 전용 파일 시스템에서만 읽습니다. 팩 밖으로 나가는 경로(`..`, 절대 경로), Node 코어 모듈(`fs` 등), 1 MB가 넘는 파일, 256개를 넘는 모듈은 거부됩니다.

- 상대 경로는 브라우저 모듈처럼 **그 코드가 든 파일의 폴더** 기준으로 풉니다. `<script src="assets/js/page.uijs">`라면 `assets/js/`, 인라인 `<script>`라면 문서의 폴더, require한 모듈이라면 그 모듈의 폴더입니다. 함수(`onInit`, 이벤트 핸들러) 안에서 나중에 부르는 `require`도 그 함수를 쓴 파일 기준입니다. 스크립트 파일 자체는 여전히 클래식 스크립트로 실행되므로 최상위 함수는 전역이 되며, `script:fn`과 `onInit`도 그렇게 찾습니다.
- Node처럼 동작하는 것: 확장자 생략(`.js .cjs .uijs .json`), 폴더의 `package.json` `main` / `index.js`, 상위 폴더의 `node_modules`, 순환 require, `require.resolve`.

**내장 모듈**(`require('uiux:player')`, `uiux:chat`, `uiux:options` 등)은 전역 대신 모듈로 화면별 게임 상태와 동작을 내주며, 읽기/쓰기 권한과 `[scripting] modules` 필터를 따릅니다. 모두 [스크립트 모듈](Script-Modules-ko)에 정리되어 있습니다.

**워커**는 다른 스레드에서 코드를 돌립니다. 문서 하나가 동시에 `[scripting] maxWorkers`개(기본값 4)까지 돌릴 수 있고, 넘으면 `QuotaExceededError`가 납니다.
워커에는 `document`, 저장소, 내장 모듈이 없고 `postMessage`, `onmessage` / `addEventListener('message')`, `self`만 있습니다. `terminate()`로 멈추며, 문서를 닫으면 모든 워커가 끝납니다.

## 내장 기능

GraalJS가 제공하는 것은 그대로 쓸 수 있습니다: `console.*`(`log` `info` `debug` `warn` `error` `trace` `dir` `assert` `count` `group` `time` …. `warn`/`error`는 화면 경고로도 나옵니다)와 `print`,
Promise, `Proxy`, `Reflect`, `WeakRef`, `Intl`, 반복자 도우미, `performance.now()`, `TextEncoder` / `TextDecoder`, `crypto.getRandomValues` / `randomUUID`,
`DisposableStack` / `using`, 정규식 `v` 플래그, 클래스 필드, `global`.

Better UI/UX가 더하는 것:

| 전역 | 설명 |
|---|---|
| `i18n.t(key, ...args)` | 현재 언어로 번역한 문자열. `%s` 자리표시자에 인수가 들어가고, 모르는 키는 키를 그대로 돌려줍니다([번역](Translations-ko)) |
| `mc.command(line)` | 플레이어로서 명령어를 실행합니다(앞의 `/` 없이). 첫 단어가 `[scripting] commands`에 있어야 합니다 |
| `structuredClone(v)` | JSON 같은 값, `Date`, `RegExp`, `Map`, `Set`, 타입 배열의 깊은 복사(함수와 심볼은 `DataCloneError`) |
| `queueMicrotask`, `MutationObserver`, `AbortController` / `AbortSignal`(`abort()`, `timeout()`) | 브라우저와 같음 |
| `document.toast(text, {type, duration})` | 오른쪽 위에 잠깐 뜨는 알림([토스트](Built-in-Tags-ko#토스트)) |

처리되지 않은 Promise 거부와 핸들러·타이머의 오류는 파일, 줄, 코드 프레임, JS 스택과 함께 [오류 화면](Error-Overlay-ko)에 나옵니다.

## 제한 사항 및 보안

> **팩과 모드팩 제작자에게:** 스크립트는 파일, 네트워크, 게임 내부에 손댈 수 없는 샌드박스에서 돌지만, JavaScript 런타임(GraalVM Community)은 메모리 사용량을 **제한하지 못합니다**. 악의적인 스크립트가 메모리를 많이 쓸 수 있으니 스크립트는 **믿을 수 있는 UI 팩에만** 켜세요(기본값은 꺼짐).

- **샌드박스**: Java 클래스 조회, 디스크 접근(팩 한정 `require` 제외), 네트워크, 프로세스, 환경 변수가 모두 막혀 있습니다. 스크립트가 닿을 수 있는 Java 메서드는
  문서 API 브리지뿐이며, `getClass` 같은 리플렉션은 보이지 않습니다. `eval`과 `new Function`은 `EvalError`를 던집니다.
- **보호 규칙**(속성, `style`, 인라인 스타일, UIML 조각 모두에 적용):
  - `template` 속성은 바꿀 수 없습니다.
  - 주소 속성(`src`, `poster`, `<link href>`, `<import src>`)은 게임 텍스처 id(`minecraft:textures/...`)와 GUI 스프라이트(`sprite:...`)만 받습니다. 파일, 네트워크, 팩 주소는 문서 자체에만 쓸 수 있습니다. 예외로 `<video>`/`<audio>`의 `src`와 `poster`, `<image>`의 `src`는 문서가 든 팩 안의 경로와 `file:<name>`도 받습니다(서버가 연 화면에서는 `file:` 불가). 네트워크 주소는 여전히 거부됩니다([비디오 및 오디오](#비디오-및-오디오)).
  - 이벤트·액션 속성(`onClick`, `onChange`, `onSubmit`, `onPress` 등)은 `script:` 값만 받습니다.
  - 스크립트가 쓰는 스타일 안의 이미지(`url()`, `minecraft()`, `sprite()`)는 `--변수`를 포함한 모든 속성에서 게임 텍스처 id와 스프라이트만 받습니다. 상대 경로 `url("a.png")`는 거부됩니다.
  - 데이터 바인딩: 스크립트는 일반 속성(`value`, `checked`, `text` 등, `data-*`, `aria-*`)에만 `bind:name`이나 `{=path}`를 걸 수 있습니다. 주소·이벤트 속성, `style`, CSS 속성에는 안 됩니다. 스크립트가 설정하는 `style:prop` / `style.prop`은 고정 값이어야 합니다(`{path}` 불가). `class:name` 바인딩은 됩니다. 데이터로 스타일을 바꾸려면 스크립트가 직접 `element.style`에 쓰세요.
  - `<script>`, `<include>`, `<use>`, `<template>`, `<link>`, 지시자(`<for>`, `<if>`, `<list>` 등)는 만들거나 넣을 수 없습니다. 루트 요소는 지우거나 옮길 수 없습니다.
  - 규칙을 어기면 `DOMException`(`SecurityError`)이 납니다.
- **명령어**는 플레이어나 모드팩이 첫 단어를 허용 목록에 넣지 않으면 거부됩니다. 호출 한 번에 최대 8개, 게임 안에서는 한꺼번에 8개까지 그 뒤로는 2초에 하나씩입니다(열린 모든 화면과 HUD가 함께 씀). 한 줄 256자, 제어 문자와 `§`는 안 됩니다(서버가 플레이어 연결을 끊습니다).
- `uiux:chat`의 `send`로 보내는 **채팅**은 한꺼번에 5개, 그 뒤로는 2초에 하나씩입니다(열린 모든 화면과 HUD가 함께 씀). 제어 문자와 `§`는 거부됩니다.
  두 제한 모두 바닐라의 스팸 추방(관리자가 아니면 한꺼번에 10개)에 걸리지 않게 하기 위한 것입니다.
- **호출당 제한**(이벤트, 타이머, `onInit` 한 번):

| 제한 | 값 |
|---|---|
| 문장 수 / 시간 | 호출당 500,000 / 300 ms. 스크립트 로드와 첫 `onInit`은 인터프리터가 처음 코드를 돌 때 느리므로 1.5초(`<mc-viewer>`가 있는 문서: `maxStatements` / `maxCallMillis`) |
| 문자열 길이 | 1,000,000 |
| 문서 변경 | 20,000 |
| 속성 하나나 텍스트 노드 하나의 글자 수 | 16,384자 |
| UIML 조각 | 256 KB, 노드 5,000개 |
| 트리 깊이 | 요소 128단계(더 깊이 넣으면 `QuotaExceededError`) |
| 콘솔 | 500줄 |

  넘으면 그 호출을 멈추거나 `QuotaExceededError`를 던지고, 짧은 경고를 띄웁니다. **시간** 제한에 걸리면 스크립트 상태는 호출이 멈춘 그대로 남습니다
  (하다 만 변경이 남을 수 있습니다). **문장 수** 제한에 걸리면 스크립트 파일을 처음부터 다시 실행하므로 스크립트 상태가 모두 초기화됩니다.
  `onInit`은 다시 실행하지 않으므로 거기서 단 리스너와 타이머는 복구되지 않습니다. 다시 실행하다 실패한 스크립트 파일은 보고되고, 나머지는 그대로 로드됩니다.
- **끝까지 실행**: 스크립트는 자기 스레드에서 돌지만, 작업 하나가 도는 동안에는 입력을 쌓아 두고 화면을 다시 배치하지 않습니다.
  그래서 실행 중인 스크립트 아래에서 사용자 입력이나 위젯 값이 바뀌는 일이 없습니다(브라우저와 같음). 그리기는 이전 레이아웃으로 계속되고, 변경은 작업이 끝난 다음 프레임에 나타납니다.

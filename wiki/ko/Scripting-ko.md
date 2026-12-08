[English](Scripting) · **한국어**

# 스크립트

화면에 JavaScript 를 붙여 **브라우저와 같은 DOM API**(`document`, `Element`, `addEventListener` …)로 문서를 읽고 바꿀 수 있다.
스크립트는 샌드박스 안에서 돌고, 할 수 있는 일은 문서 읽기·쓰기, 이벤트, 타이머, 저장소, 허용한 마인크래프트 명령어뿐이다.
게임 데이터와 동작(플레이어, 채팅, 옵션, 월드 목록 …)은 `require('uiux:...')` 로 불러 쓰는 내장 모듈이 맡는다. 목록은 [스크립트 모듈](Script-Modules-ko)에 있다.
스크립트로 만드는 3D 가상 월드는 [mc-viewer](MC-Viewer-ko)를 본다.

`/uiux open scripting` 으로 데모 화면을 볼 수 있다.

## 켜기

스크립트는 **기본으로 꺼져 있다**. 믿을 수 있는 UI 에서만 켠다.

```toml
# config/better-uiux/config.toml
[scripting]
enabled = true
commands = "say"          # 스크립트가 실행할 수 있는 명령어의 첫 단어(쉼표로 구분). 비우면 모든 명령 거부(기본)
modules = "*"             # 스크립트가 불러 쓸 수 있는 내장 모듈. 스크립트 모듈 페이지 참고
defaultHoldMillis = 250   # 취소 가능한 이벤트의 기본 동작이 리스너를 기다리는 최대 시간(ms, 0~5000)
maxWorkers = 4            # 문서 하나가 동시에 띄울 수 있는 Worker 수(0 이면 금지, 최대 64)
# <mc-viewer> 가 있는 문서에만 쓰인다(범위를 벗어나면 가까운 한계로 맞춘다):
maxCallMillis = 1500      # 호출 한 번의 시간 한도(ms, 100~30000)
maxStatements = 5000000   # 호출 한 번의 문장 수 한도(10000~100000000)
maxHostCalls = 200000     # 호출 한 번에 mcv 를 부를 수 있는 횟수(100~5000000)

[scripting.storage]
maxBytes       = 5242880  # 팩마다의 저장소 파일 크기 한도(바이트, 4096~268435456)
globalMaxBytes = 5242880  # globalStorage 파일 크기 한도(범위는 위와 같다)
maxEntries     = 10000    # 저장소 하나의 항목 수(1~1000000)
debounceMillis = 1000     # 마지막 변경 뒤 이만큼 조용하면 저장(100~60000)
maxWaitMillis  = 5000     # 계속 바뀌어도 첫 변경 뒤 이만큼 지나면 저장(debounceMillis~600000)
```

기본 파일에는 `enabled`, `commands`, `modules` 만 들어 있다. 나머지는 필요할 때 적는다.

**런타임은 따로 된 jar 다.** JavaScript 엔진(GraalJS)은 `better-uiux-script-graal-<버전>.jar`(모드 id `better_uiux_script`)로 배포되고, 모드와 같이 `mods/` 에 넣는다
([설치](Installation-ko#받기)). 없으면 `<script>` 는 경고만 내고 무시되며, 스크립트가 필요한 [바닐라 대체 화면](Replacing-Vanilla-Screens-ko)은 바닐라 화면 그대로 둔다.

스크립트가 도는 화면:

| 화면 | 스크립트가 도는 조건 |
|---|---|
| 직접 연 화면(`/uiux open`, 모드)과 [HUD](HUD-ko) 문서 | `[scripting] enabled = true` |
| `[screens] packs` 의 대체 화면 | 언제나(직접 고른 팩이므로). `commands` 는 그대로 적용된다 |
| 서버가 연 화면 | 접속할 때 뜨는 확인 창에서 **그 서버의** 스크립트를 허용했을 때([서버 UI 동기화](Server-Sync-ko)). `enabled` 와는 상관없다. READ 모듈만 쓸 수 있다([스크립트 모듈](Script-Modules-ko#권한)) |

엔진은 켜는 데 1~2초 걸려서 게임이 시작될 때 백그라운드에서 미리 데워 둔다. 화면은 바로 뜨고, 스크립트가 준비되기 전에 누른 스크립트 버튼은 "준비 중" 경고만 낸다.

## 문서에 연결

```xml
<screen>
  <script src="shop.uijs"/>
  <slider id="volume" onChange="script:volume"/>
  <textfield id="name"/>
  <label id="status"/>
  <button id="buy" text="Buy" onClick="script:buy"/>
</screen>
```

- `<script src>` 는 파일을 불러온다. `<script>` 안에 코드를 바로 써도 된다. 팩 안에서는 `src` 가 팩 경로 규칙을 따른다
  (`assets/js/shop.uijs`, `../js/x.uijs`, `/assets/js/x.uijs` — [UI 팩](UI-Packs-ko#팩-안-경로)). `config/better-uiux/ui/` 의 낱개 화면은 그 폴더에서(없으면 기본 제공 리소스에서) 읽는다.
- 문서의 `<script>` 는 모두 **차례대로 하나의 전역 범위에서** 돈다. 한 스크립트의 맨 위 함수·변수는 다른 스크립트에서도 보인다.
- 이벤트 속성 값이 `script:이름` 이면(`onClick`, `onChange`, `onSubmit`, `onPress` — [UIML 레퍼런스](UIML-Reference-ko#이벤트와-액션)) 전역 함수 `이름` 을
  `fn.call(요소, event)` 로 부른다. `this` 는 그 요소, `event.type` 은 `'action'` 이다. 에디터의 이벤트 칸은 스크립트 함수를 자동 완성한다.
- `function onInit()` 을 두면(선택) 맨 위 코드를 실행한 뒤 한 번 불린다. 이어서 `window` 에 `DOMContentLoaded` 와 `load` 이벤트가 온다.
- 핫리로드나 문서가 바뀌면 스크립트는 처음부터 다시 시작한다. [인게임 에디터](In-Game-Editor-ko)의 편집 캔버스에서는 스크립트가 돌지 않는다(문서 구조의 사본을 편집한다). 에디터를 연 원래 화면의 스크립트는 에디터가 열린 동안에도 계속 돈다.

```js
function onInit() {                                // 맨 위 코드 실행 뒤 한 번
  document.getElementById('buy').addEventListener('click', async (e) => {
    if (!(await canBuy())) await e.cancel();       // 기본 동작(onClick 액션)을 막는다
  });
}

function buy(event) {                              // onClick="script:buy"
  document.querySelector('#status').textContent = document.getElementById('name').value + ' 구매';
  document.documentElement.style.setProperty('--accent', '#55FF55FF');
  mc.command('say hi');                            // [scripting] commands 에 "say" 가 있어야 한다
}
```

## VS Code 에서 편집

게임은 스크립트 API 전체의 TypeScript 타입 정의를 `config/better-uiux/types/` 에 쓴다(DOM, 전역, 내장·모드 모듈, 이 게임의 아이템·블록·소리·엔티티 id,
스타일 속성, 번역 키). `config/better-uiux/ui/` 와 폴더 팩에는 `jsconfig.json` 을 둔다. 그러면 VS Code 가 `document`, `mc`, `require('uiux:player')` … 를
자동 완성하고 없는 함수·속성을 오류로 표시한다. 게임 로딩이 끝난 뒤(`[editor] types = "auto"` 면 핫리로드나 에디터가 켜져 있을 때만), 그리고 `/uiux types` 로 언제든 만든다.

VS Code 만으로는 `.js` 파일만 검사된다. `.uijs` 도 똑같이 검사받고 게임과 바로 연결하려면 [VS Code 확장](VS-Code-Extension-ko)을 설치한다.
`onInit` 같은 훅 함수는 전역으로 선언되어 있지 않다. 스크립트가 직접 정의한다.

## DOM API

스크립트는 **실제 문서를 동기로** 읽고 쓴다. 쓴 값은 바로 다시 읽히고, 같은 노드는 언제나 같은 객체(`===`)다.
문서는 Java 쪽에 있고, 스크립트는 여기 적은 메서드만 부를 수 있다.

**`document`**: `documentElement`(= `body`, 루트 요소), `getElementById`, `querySelector` / `querySelectorAll`(정적 목록),
`getElementsByClassName` / `getElementsByTagName`(live), `createElement`, `createTextNode`, `createDocumentFragment`, `activeElement`, `children`,
`hasFocus()`, `normalize()`, `data`([아래](#documentdata)), `toast(글자, 옵션)`([토스트](Built-in-Tags-ko#토스트)), 이벤트 리스너.

**Element**

| 분류 | API |
|---|---|
| 탐색 | `parentElement` `parentNode` `children`(요소만, live) `childNodes`(텍스트 노드 포함, live) `firstChild` `lastChild` `nextSibling` `previousSibling` `firstElementChild` `lastElementChild` `nextElementSibling` `previousElementSibling` `childElementCount` `hasChildNodes()` `contains()` `isConnected` `getRootNode()` `compareDocumentPosition()` `isSameNode()` `isEqualNode()` |
| 변경 | `appendChild` `insertBefore` `removeChild` `replaceChild` `append` `prepend` `before` `after` `replaceWith` `replaceChildren` `remove` `cloneNode(deep)` `normalize()` — 문자열을 넘기면(`append('글자')`) 텍스트 노드가 된다 |
| UIML | `innerHTML` / `outerHTML`(읽기·쓰기) `insertAdjacentHTML(위치, 조각)` `insertAdjacentElement` — 별칭 `innerUIML` `outerUIML` `insertAdjacentUIML` |
| 속성 | `getAttribute` `setAttribute` `removeAttribute` `hasAttribute` `hasAttributes` `toggleAttribute` `getAttributeNames` `attributes`(사본) `id` `className` `classList` `dataset` `title` |
| 글자 | `textContent` / `innerText`: 읽으면 `text` 속성이 있으면 그 값, 없으면 자식 글자를 이은 것. 쓰면 자식이 텍스트 노드 하나가 되고 `text` 속성은 지워진다 |
| 스타일 | `style.color = …`, `style.setProperty('--x', v)`, `style.removeProperty`, `style.cssText`, `getComputedStyle(el)`(읽기 전용) |
| 질의 | `querySelector` `querySelectorAll` `matches` `closest` `getElementsByClassName` `getElementsByTagName` |
| 레이아웃 | `getBoundingClientRect()` `getClientRects()` `offsetLeft/Top/Width/Height` `offsetParent` `clientWidth/Height` — 필요하면 그 자리에서 다시 레이아웃한다. `scrollIntoView()` 는 아직 아무것도 하지 않는다 |
| 입력 | `value` `checked` `disabled` `hidden` `focus()` `blur()` `click()` |
| popover | `showPopover()` `hidePopover()` `togglePopover()`([popover](Built-in-Tags-ko#popover)) |
| 이벤트 | `addEventListener(type, fn, {capture, once, passive, signal})` `removeEventListener` `dispatchEvent`, `onclick = fn` 같은 핸들러 속성 |

- 선택자는 스타일시트와 같은 문법이다(조합자, 속성, `:nth-child`, `:has`, `:is` …; [UICSS 레퍼런스](UICSS-Reference-ko)). 잘못된 선택자는 `SyntaxError` 다.
- CSS 변수는 루트의 인라인 스타일이다: `document.documentElement.style.setProperty('--accent', '#55FF55FF')`.
- `window.innerWidth` / `innerHeight` 는 화면 크기(GUI 픽셀), `devicePixelRatio` 는 언제나 1 이다.

**텍스트 노드.** 요소 안의 글자(`<label>안녕</label>`, `<column>앞<label/>뒤</column>`)는 `Text` 노드다.
`data` / `nodeValue` / `length`, `appendData` `insertData` `deleteData` `replaceData` `substringData`, `splitText(위치)`, `wholeText`,
`before` `after` `replaceWith` `remove` 를 쓸 수 있고 `new Text('…')` 로도 만든다.

```js
const label = document.getElementById('hp');   // <label id="hp">HP 20</label>
label.firstChild.data = 'HP ' + hp;            // 글자만 바꾼다
label.append(' ⚠');                            // 텍스트 노드가 하나 더 붙는다
label.normalize();                             // 이웃한 텍스트 노드를 하나로
```

- 위젯이 보여 주는 글자는 `text` 속성이 있으면 그 값, 없으면 **자기 자식 텍스트 노드들을 이은 것**(앞뒤 공백은 잘라 낸다)이다. 글자 사이의 요소는 따로 배치된다(인라인 배치는 없다).
- 브라우저와 달리 **원본의 공백뿐인 글자(들여쓰기, 줄바꿈)는 텍스트 노드가 되지 않는다**. 그래서 `childNodes` 에 빈 노드가 끼지 않는다.

**`innerHTML` 이 받는 것은 HTML 이 아니라 UIML(XML)이다**: 태그는 모두 닫고(`<br/>`), `&` 는 `&amp;` 로 쓴다. `&nbsp;` 같은 HTML 엔티티는 없다(숫자 엔티티 `&#160;` 는 된다).
잘못된 조각은 `SyntaxError` 다.

**오류**는 `DOMException` 으로 던져진다. `e.name` 은 `SyntaxError`, `NotFoundError`, `HierarchyRequestError`, `InvalidCharacterError`,
`SecurityError`(막힌 속성·요소), `QuotaExceededError`(한도) … 이고 `try/catch` 로 잡는다.

`MutationObserver`(`childList`, `attributes`, `characterData`, `subtree`, `attributeOldValue`, `characterDataOldValue`, `attributeFilter`)는 스크립트·위젯·서버 동기화가
바꾼 것을 모두 작업이 끝날 때마다 받는다.

## 이벤트

이벤트는 캡처 → 대상 → 버블 순서로 전달되고(`stopPropagation`, `stopImmediatePropagation`, `composedPath()`, `eventPhase`, `isTrusted`), 경로 끝에 `document` 와 `window` 가 있다.
`new Event(...)` / `new CustomEvent(...)` 와 `dispatchEvent` 도 된다. 한 대상에 이벤트 종류마다 리스너를 1024개까지 걸 수 있다.

| 종류 | 이벤트 | 주요 필드 |
|---|---|---|
| 포인터 | `pointerdown/up/move/over/out/enter/leave`(`mouse*` 로도 온다), `click`, `dblclick`, `contextmenu`, `pointercancel`(누른 채 화면을 떠났다. 뒤에 `click` 은 없다) | `clientX/Y` `offsetX/Y` `button` `buttons` `shiftKey` `ctrlKey` `altKey` `metaKey` |
| 휠 | `wheel` | `deltaY`(아래로 굴리면 양수) |
| 키보드 | `keydown`, `keyup`(포커스 요소, 없으면 루트) | `key`(`"Enter"`, `"a"`, `"ArrowLeft"`) `code`(`"KeyA"`), 수정키 |
| 글자 | `beforeinput`(넣기 전, 취소 가능) | `data` `inputType`(`"insertText"`) |
| 값 | `input`, `change`(위젯 값이 바뀜), `submit`(글자 칸의 Enter 또는 `<form>` — `event.detail` 에 폼 값), `reset` | |
| 칸 | `slotclick`(`items` 로 채운 칸을 누름: `index`, `button`, `shift`, `detail`, `item`, `carried`, `setItem()`, `setCarried()`), `slotdrag`(`pickup="true"` 칸을 든 채 끎: `indices`, `button`, `carried`, `setCarried()`) | [내장 태그](Built-in-Tags-ko#스크립트java-가-채우는-칸) |
| 포커스 | `focus`, `blur`(버블 안 함), `focusin`, `focusout` | |
| popover | `toggle` | `newState`(`open` / `closed`) |
| 창 | `load`, `DOMContentLoaded`, `storage` | |
| 영상·소리 | `play`, `pause`, `ended`, `timeupdate` …([아래](#영상과-소리)) | |

> **대체된 컨테이너 화면.** 대체된 인벤토리·상자·화로 화면에서는 `document`·`window`·뿌리 요소의 포인터 리스너가 바닐라 처리를 막지 않는다. 빈 곳(또는 누름을 스스로 받지 않는 요소)을 누르면 바닐라가 먼저 받는다. 그래서 GUI 밖을 누르면 든 아이템이 그대로 떨어지고, 화면에 붙은 모드 단추도 눌린다. 리스너는 그 누름의 `pointerdown`/`pointerup`/`click` 을 그대로 받는다. 누름을 스스로 받는 요소(위젯, `<button>`/`onClick`, `context-menu`, 자신이나 뿌리 아래 조상에 포인터 리스너가 있는 요소)만 바닐라보다 먼저 클릭을 가진다. 휠도 같다: 스크롤 영역, 휠을 받는 위젯, 자신의 `wheel` 리스너가 있는 요소(뿌리 아래) 위에서는 문서가 먼저 받고, 그 밖에서는 바닐라(레시피 책 쪽 넘기기)가 먼저 받으며 뿌리·`document`·`window` 의 `wheel` 리스너는 바닐라가 쓰지 않았을 때만 받는다. 다른 모드가 화면에 붙인 위젯은 그 아래의 UIML 보다 먼저 클릭을 받는다([컨테이너 화면](Replacing-Vanilla-Screens-ko#컨테이너-화면)).

### 기본 동작 취소: `await event.cancel()`

렌더 스레드는 스크립트를 기다리지 않는다. 대신 **passive 가 아닌 리스너가 있는 취소 가능한 이벤트**는 기본 동작을 보류해 두었다가
리스너(돌려준 Promise 까지)가 끝나면 실행한다. 리스너가 `cancel()` 을 불렀으면 버린다. `defaultHoldMillis`(기본 250ms)가 지나면 그냥 실행한다.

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
| `click` | 버튼의 `onClick` 액션, 체크박스·라디오 토글, 위젯의 뗌 |
| `pointerdown` | 위젯 누름(슬라이더 끌기 시작 등)과 포커스 이동 |
| `keydown` | 위젯의 키 처리(Enter/Space 누르기, 글자 편집, Tab). Esc 는 막을 수 없다 |
| `beforeinput` | 글자 넣기 |
| `wheel` | 스크롤 |
| `submit` | `onSubmit` 액션 |

- 보류된 동작은 들어온 순서대로 처리된다. 빠르게 친 키의 순서가 뒤바뀌지 않는다.
- `preventDefault()` 는 `cancel()` 과 같고 결과를 기다리지 않을 뿐이다. 핸들러 속성(`el.onclick = …`)이 `false` 를 돌려줘도 취소된다.
- `el.click()` 은 합성 click(`isTrusted = false`)을 보내고, 취소되지 않았으면 기본 동작을 한다. 인벤토리 칸(`<item-slot>`, `<item-grid>`)은 누르지 않는다.
  그때는 [`uiux:inventory`](Script-Modules-ko#uiuxinventory) 의 `click` 을 쓴다.

## 영상과 소리

`<video>` 와 `<audio>` 요소([이미지·영상·소리](Images-Video-Audio-ko))는 브라우저의 HTMLMediaElement 처럼 다룬다.

```js
const bgm = document.getElementById('bgm');          // <audio id="bgm" src="file:bgm.ogg" loop=""/>
bgm.addEventListener('canplay', () => bgm.play());
bgm.volume = 0.4;
document.getElementById('skip').onclick = () => { bgm.currentTime = 30; };
bgm.addEventListener('timeupdate', () => { bar.style.width = (bgm.currentTime / bgm.duration * 100) + '%'; });
bgm.play().catch((e) => console.warn(e.name, e.message));   // NotSupportedError: 열 수 없는 파일(형식, FFmpeg 필요 …)
```

| 분류 | API |
|---|---|
| 메서드 | `play()`(Promise. 열 수 없으면 `NotSupportedError` 로 거부) `pause()` `canPlayType(형식)`(`'maybe'` 또는 `''`) |
| 상태(읽기) | `paused` `ended` `duration`(초, 모르면 `NaN`) `readyState`(0 = 아직, 4 = 재생 가능) `error`(`{code: 4, message}` 또는 `null`) |
| 시간 | `currentTime`(초, 쓰면 그 위치로 이동. `NaN`·무한대는 `TypeError`) |
| 속성 반영 | `muted` `volume`(0~1, 벗어나면 `IndexSizeError`) `playbackRate`(기본 1, 0.25~4 로 자름. 0 이하는 `NotSupportedError`) `preservesPitch`(기본 `true`) `loop` `autoplay` `controls` `src` `poster` — 요소 속성을 읽고 써서 컨트롤 바와 같은 값을 본다 |

- **이벤트**(버블하지 않는다): `loadedmetadata` → `canplay`(열림), `play`, `pause`, `ended`, `seeked`(이어서 `timeupdate`), `timeupdate`(재생 중 0.25초마다),
  `volumechange`, `ratechange`, `error`, `fullscreenchange`(영상). 핸들러 속성도 된다: `onplay onpause onended ontimeupdate onloadedmetadata oncanplay onseeked onvolumechange onratechange`.
- 파일이 스크립트보다 먼저 열려도 이벤트를 놓치지 않는다. 모아 두었다가 맨 위 코드가 실행된 뒤 순서대로 보낸다.
- 재생은 렌더 스레드가 처리하지만 상태는 바로 보인다: `el.play(); el.paused === false`, `el.currentTime = 5; el.currentTime === 5`.
- 속성이 없으면 `<video>` 는 `muted`, `loop`, `autoplay` 가 켜져 있고 `<audio>` 는 모두 꺼져 있다.
- `src`/`poster` 쓰기는 [보호 규칙](#한계와-보안)을 따른다. 게임 텍스처 id 와 스프라이트 말고도 문서가 든 UI 팩의 경로(문서 기준 상대 경로 `el.src = 'next.ogg'`,
  팩 루트 기준 `/media/a.ogg`)와 `file:<이름>`(`config/better-uiux/images/`)을 넣을 수 있다. 네트워크 주소(`https://`, `//host`), 다른 팩 주소, 바인딩은
  `SecurityError` 다. 서버가 연 화면의 스크립트는 팩 경로만 된다(`file:` 도 `SecurityError`). `src` 를 바꾸면 그 요소의 재생기를 새로 만든다.
- 없는 것: `buffered`, `played`, `seekable`, `textTracks`, `load()`, `new Audio()`(`document.createElement('audio')` 를 쓴다). 자동 재생 제한은 없다.

## 타이머와 비동기

Node 의 timers 와 같은 모양이다: `setTimeout(fn, ms, ...args)`, `setInterval`, `setImmediate`, `clearTimeout` / `clearInterval` / `clearImmediate`.
돌려받는 `Timeout` 에는 `ref()` `unref()` `hasRef()` `refresh()` `close()` 가 있고, 숫자 id 로 바뀌며(`clearTimeout(+t)`), `using`(`Symbol.dispose`)도 된다.

- `requestAnimationFrame(fn)` / `cancelAnimationFrame` 은 화면이 그려질 때마다 불린다. `await nextFrame()` 은 다음 프레임까지 기다린다.
- Promise, `async`/`await`, `queueMicrotask` 는 그대로 쓴다.
- 타이머는 문서 시계를 쓴다. 최소 간격 1ms, 동시에 1024개까지(애니메이션 프레임도 1024개)다.

## 저장소

```js
storage.visits = (storage.visits ?? 0) + 1;    // 숫자는 숫자 그대로 저장된다(브라우저처럼 문자열로 바꾸지 않는다)
storage.setItem('best', 12345678901234567890n);
globalStorage.theme = 'dark';                  // 모든 UI 가 같이 쓴다
if (worldStorage) worldStorage.home = 'base';  // 이 팩, 이 월드만(월드 밖에서는 null)
window.addEventListener('storage', (e) => console.log(e.key, e.oldValue, e.newValue));   // 다른 화면이 바꿨을 때
```

`storage`(= `localStorage`)는 그 UI 팩의 것이고, `globalStorage` 는 모든 UI 가 같이 쓴다. 둘 다 게임을 꺼도 남는다.
`worldStorage` 는 그 UI 팩**과 월드**의 것이다: 월드(싱글 세이브, 멀티는 서버)마다 따로다.

- 월드 밖(타이틀 화면, 들어가기 전 메뉴)에서 `worldStorage` 는 `null` 이다. 월드에 들어가거나 나가면 열린 문서에 `storage` 이벤트가
  `key === null`, `e.storageArea === worldStorage` 로 온다. 계속 열려 있는 HUD 가 값을 다시 읽을 수 있다. 앞 월드에서 잡아 둔 `worldStorage`
  객체는 그 월드를 나간 뒤 쓰면 `InvalidStateError` 다.

- 값은 **JS 원시값**만: 문자열, 숫자(`NaN`, `±Infinity`, `-0` 포함), 불리언, `null`, `undefined`, `bigint`. 꺼낼 때 같은 타입으로 돌아온다. 객체·함수는 `TypeError` 다(객체는 `JSON.stringify` 로).
- 메서드: `getItem` `setItem` `removeItem` `clear` `key(i)` `length` `has(key)` `keys()`, 그리고 `bytesUsed` `bytesLimit` `persistent`. 속성 접근(`storage.x = 1`, `delete storage.x`, `'x' in storage`)도 된다. 없는 키의 `getItem` 은 `null` 이라, 저장된 `null` 과 구별하려면 `has()` 를 쓴다.
- 파일은 스크립트가 고를 수 없고, UI 가 온 곳으로 정해진다:

| UI | `storage` | `globalStorage` |
|---|---|---|
| 폴더 팩 | `<팩 폴더>/storage.uidat` | `config/better-uiux/storage.uidat` |
| `config/better-uiux/ui` | `config/better-uiux/ui/storage.uidat` | 같음 |
| 기본 제공 화면 | `config/better-uiux/storage/builtin.uidat` | 같음 |
| zip·모드 팩 | `config/better-uiux/storage/<팩 id>.uidat` | 같음 |
| 서버가 보낸 팩 | `config/better-uiux/storage/server/<서버>/<팩 id>.uidat` | `…/storage/server/<서버>/global.uidat`(서버마다 따로) |

| 월드 | `worldStorage` |
|---|---|
| 싱글플레이(LAN 으로 열어도) | `<세이브 폴더>/better-uiux/<팩 id>.uidat`: 월드를 복사·백업하면 함께 간다 |
| 멀티플레이 | `config/better-uiux/storage/world/<서버>/<팩 id>.uidat` |
| 서버가 보낸 팩 | `<세이브 폴더>/better-uiux/server/<팩 id>.uidat` 또는 `…/storage/server/<서버>/world/<팩 id>.uidat` |

그래서 남이 보낸 UI 는 로컬 UI 의 데이터를 읽을 수 없다. `<팩 id>` 의 `:` 는 `_` 가 된다(`packs:shop` → `packs_shop.uidat`).
`worldStorage` 의 한도는 `storage` 와 같다. Java 는 `doc.worldData()` 로 같은 파일을 읽고 쓴다([Java API](Java-API-ko#월드-저장소)).

- 데이터는 메모리에 있고, 디스크에는 **디바운스 + 최대 대기**로 묶어 쓴다(`[scripting.storage]`). 화면을 닫을 때, 월드나 서버를 떠날 때, 게임을 끌 때는 바로 쓴다.
- `.uidat` 는 CRC32C 체크섬이 있는 바이너리 형식이다. 임시 파일에 쓰고 디스크에 내린 뒤 바꿔 넣으며, 직전 파일을 `.bak` 으로 남긴다.
  깨진 파일은 `.bak` 으로 복구하고, 둘 다 깨졌으면 `.broken-<시각>` 으로 옮긴 뒤 빈 저장소로 시작한다(경고 표시).
- 크기 한도는 실제 파일 바이트로 센다. 넘으면 `QuotaExceededError` 이고 데이터는 바뀌지 않는다. 한도를 낮춰도 기존 파일은 불러온다(늘리는 쓰기만 막힌다).
- `storage.uidat` 는 팩 파일이 아니다. 핫리로드, 팩 업로드, 서버 배포, `require()` 에서 빠진다. 워커에는 저장소가 없다.

## document.data

스크립트가 문서의 `{이름}` 바인딩에 값을 준다. DOM 을 건드리지 않아도 글자와 진행 막대가 바뀐다.
바인딩 문법 전체는 [UIML 레퍼런스](UIML-Reference-ko#값-바인딩)에 있다.

```xml
<screen>
  <script src="quests.uijs"/>
  <label text="코인 {coins} · 첫 퀘스트 {quests.0.name} ({quests.length}개)"/>
  <progress value="{quests.0.progress}" max="100"/>
</screen>
```

```js
document.data.coins = 120;
document.data.quests = [{ id: 1, name: '나무 캐기', progress: 40 }];
document.data.set('shop.open', true);      // 점이 든 이름
document.data.get('coins');                // 120
document.data.has('coins');                // true
document.data.keys();                      // ['coins', 'quests', 'shop.open']
delete document.data.coins;                // {coins} 는 다시 글자 그대로 보인다
```

- 값은 JSON 으로 보낸다(함수·`undefined` 는 안 되고, 한 값의 JSON 은 256KB까지). 이름은 `영문 숫자 _ . -` 로 128자까지다.
- 읽으면 **얼린 복사본**이 나온다. 제자리에서 고치면(`document.data.quests.push(...)`) `TypeError` 다. 새 값을 대입한다(`document.data.quests = [...old, item]`).
  읽을 때마다 지금 값을 가져오므로, 아주 큰 값을 자주 읽으면 비용이 든다.
- 기본 제공·모드 값(`player.health`, `server.*`, `UiApi.registerDataSource`)과 이름이 같으면 바꾸지 않는다(`set` 이 `false`, 경고 한 번). 스크립트가 HUD 값을 속이지 못하게 하려는 것이다.
- 값은 문서마다 따로이고, 문서를 닫거나 다시 불러오면 사라진다. 계속 남길 값은 `storage` 에 둔다.
- 양방향 바인딩(`<textfield value="{=draft}"/>`)으로 사용자가 바꾼 값은 `document.data.draft` 로 읽힌다. `document.data` 자체의 변경 이벤트는 없으니 입력 요소의 `change` 이벤트를 듣는다.

## 모듈과 Worker

```js
const math = require('./lib/math.js');   // 팩 안의 파일(.js .cjs .uijs .json)
const greet = require('greet');          // 팩 안의 node_modules/greet
const player = require('uiux:player');   // 이름공간:이름 = 내장 모듈

const w = new Worker('worker.js');       // 또는 new Worker('onmessage = …', {type: 'string'}), new Worker(() => { … })
w.onmessage = (e) => console.log(e.data);
w.postMessage(21);
```

**팩 파일.** `require` 는 팩 안으로 한정된 읽기 전용 파일 시스템으로만 읽는다. 팩 밖 경로(`..`, 절대 경로), Node 코어 모듈(`fs` …),
1MB 넘는 파일, 256개 넘는 모듈은 거부된다.

- 상대 경로는 브라우저 모듈처럼 푼다: `<script src="assets/js/page.uijs">` 안에서는 **그 파일의 폴더**(`assets/js/`), 인라인 `<script>` 는 문서 폴더,
  불러온 모듈 안에서는 그 모듈의 폴더가 기준이다. 나중에 함수 안에서 부른 `require`(`onInit`, 이벤트 처리)도 그 함수가 적힌 파일을 기준으로 한다.
  스크립트 파일 자체는 여전히 일반 스크립트로 돈다. 맨 위 함수는 전역이라 `script:fn` 과 `onInit` 이 찾을 수 있다.
- Node 와 같은 것: 확장자 생략(`.js .cjs .uijs .json`), 폴더의 `package.json` `main` / `index.js`, 위쪽 폴더의 `node_modules`, 순환 참조, `require.resolve`.

**내장 모듈**(`require('uiux:player')`, `uiux:chat`, `uiux:options` …)은 게임 상태와 동작을 전역 대신 화면마다 불러 쓰게 하고, READ/WRITE 권한과
`[scripting] modules` 필터가 붙는다. 모두 [스크립트 모듈](Script-Modules-ko)에 정리되어 있다.

**Worker** 는 다른 스레드에서 코드를 돌린다. 문서 하나가 동시에 `[scripting] maxWorkers`(기본 4)개까지 띄울 수 있고, 넘으면 `QuotaExceededError` 다.
워커 안에는 `document`, 저장소, 내장 모듈이 없고 `postMessage`, `onmessage` / `addEventListener('message')`, `self` 만 있다. `terminate()` 로 멈추고, 문서를 닫으면 모두 끝난다.

## 기본 제공 기능

GraalJS 가 주는 것은 그대로 쓴다: `console.*`(`log` `info` `debug` `warn` `error` `trace` `dir` `assert` `count` `group` `time` …; `warn`/`error` 는 화면 경고로도 보인다)와 `print`,
Promise, `Proxy`, `Reflect`, `WeakRef`, `Intl`, Iterator 헬퍼, `performance.now()`, `TextEncoder` / `TextDecoder`, `crypto.getRandomValues` / `randomUUID`,
`DisposableStack` / `using`, 정규식 `v` 플래그, 클래스 필드, `global`.

Better UI/UX 가 더한 것:

| 전역 | 하는 일 |
|---|---|
| `i18n.t(키, ...인자)` | 지금 언어의 번역 문구. `%s` 자리에 인자가 들어가고, 모르는 키면 키를 그대로 돌려준다([번역](Translations-ko)) |
| `mc.command(줄)` | 플레이어 권한으로 명령을 실행한다(앞의 `/` 없이). 첫 단어가 `[scripting] commands` 에 있어야 한다 |
| `structuredClone(v)` | JSON 같은 값과 `Date`, `RegExp`, `Map`, `Set`, 형식 배열을 깊게 복사한다(함수·symbol 은 `DataCloneError`) |
| `queueMicrotask`, `MutationObserver`, `AbortController` / `AbortSignal`(`abort()`, `timeout()`) | 브라우저와 같다 |
| `document.toast(글자, {type, duration})` | 화면 오른쪽 위에 잠깐 뜨는 알림([토스트](Built-in-Tags-ko#토스트)) |

처리되지 않은 Promise 거부와 핸들러·타이머의 잡히지 않은 오류는 [오류 화면](Error-Overlay-ko)에 파일·줄·코드 프레임·JS 스택과 함께 보인다.

## 한계와 보안

> **팩·모드팩 제작자에게:** 스크립트는 샌드박스 안에서 돌아 파일·네트워크·게임 내부에 접근할 수 없지만,
> JavaScript 런타임(GraalVM Community)은 **메모리 사용량을 제한하지 못한다**. 악의적인 스크립트가 메모리를 많이 쓸 수 있으므로
> 스크립트는 **믿을 수 있는 UI 팩에서만** 켠다(기본은 꺼짐).

- **샌드박스**: 자바 클래스 조회, 디스크(팩 전용 `require` 읽기 말고), 네트워크, 프로세스, 환경 변수에 접근할 수 없다. 스크립트가 닿는 Java 메서드는
  문서 API 다리뿐이고, `getClass` 같은 리플렉션은 보이지 않는다. `eval` 과 `new Function` 은 `EvalError` 다.
- **보호 규칙**(속성, `style`, 인라인 스타일, UIML 조각 모두 같다):
  - `template` 속성은 바꿀 수 없다.
  - 주소 속성(`src`, `poster`, `<link href>`, `<import src>`)에는 게임 텍스처 id(`minecraft:textures/...`)와 GUI 스프라이트(`sprite:...`)만 넣을 수 있다. 파일·네트워크·팩 주소는 문서에만 쓸 수 있다. 다만 `<video>`/`<audio>` 의 `src`·`poster` 와 `<image>` 의 `src` 에는 문서가 든 팩의 경로와 `file:<이름>` 도 된다(서버가 연 화면에서는 `file:` 이 안 된다). 네트워크 주소는 계속 막힌다([영상과 소리](#영상과-소리)).
  - 이벤트·동작 속성(`onClick`, `onChange`, `onSubmit`, `onPress` ...)에는 `script:` 값만 넣을 수 있다.
  - 스크립트가 쓴 스타일의 이미지(`url()`, `minecraft()`, `sprite()`)는 속성 이름과 상관없이(`--변수` 포함) 게임 텍스처 id 와 스프라이트만 된다. 상대 `url("a.png")` 는 막힌다.
  - 데이터 바인딩: 스크립트는 보통 속성(`value`, `checked`, `text` ..., `data-*`, `aria-*`)만 `bind:이름` 이나 `{=경로}` 로 묶을 수 있다. 주소·이벤트 속성, `style`, CSS 속성으로 들어가는 속성은 묶을 수 없다. 스크립트가 쓰는 `style:속성` / `style.속성` 은 고정 값이어야 한다(`{경로}` 는 안 된다). `class:이름` 바인딩은 된다. 데이터로 스타일을 바꾸려면 스크립트가 `element.style` 에 직접 쓴다.
  - `<script>`, `<include>`, `<use>`, `<template>`, `<link>` 와 지시자(`<for>`, `<if>`, `<list>` …)는 만들거나 넣을 수 없고, 루트는 지우거나 옮길 수 없다.
  - 규칙을 어기면 `DOMException`(`SecurityError`)이다.
- **명령**은 플레이어나 모드팩이 첫 단어를 허용 목록에 넣어야 실행된다. 호출 한 번에 8개, 게임 안에서는 한 번에 8개 뒤 2초마다 1개까지다(열린 화면과 HUD 가 모두 같이 센다). 한 줄 256자까지이고 제어 문자와 `§` 는 거부한다(서버가 플레이어를 내보낸다).
- **채팅**(`uiux:chat` 의 `send`)은 한 번에 5개, 그 뒤 2초마다 1개까지이고 열린 화면과 HUD 가 모두 같이 센다. 제어 문자와 `§` 는 거부한다.
  두 한도 모두 바닐라의 도배 추방(op 가 아니면 한 번에 10개)에 닿지 않게 한다.
- **호출 한 번의 한도**(이벤트 하나, 타이머 하나, `onInit`):

| 한도 | 값 |
|---|---|
| 문장 수 / 시간 | 500,000 / 호출마다 300ms. 스크립트를 불러오고 처음 `onInit` 을 부를 때는 1.5초(처음 지나는 코드는 해석기가 더 느리다)(`<mc-viewer>` 가 있는 문서는 `maxStatements` / `maxCallMillis`) |
| 문자열 길이 | 1,000,000 |
| 문서 변경 | 20,000번 |
| 속성 값·텍스트 노드 하나의 글자 | 16,384자 |
| UIML 조각 | 256KB, 노드 5,000개 |
| 트리 깊이 | 요소 128층(더 깊게 넣으면 `QuotaExceededError`) |
| 콘솔 | 500줄 |

  넘으면 그 호출이 중단되거나 `QuotaExceededError` 가 나고, 경고가 잠깐 보인다. **시간** 한도를 넘기면 스크립트 상태는 호출이 남긴 그대로다
  (하다 만 변경이 남을 수 있다). **문장 수** 한도를 넘기면 스크립트 파일을 처음부터 다시 실행해 스크립트 상태가 모두 초기화된다.
  `onInit` 은 다시 실행하지 않으므로 거기서 단 리스너와 타이머는 되살아나지 않는다. 다시 실행하다 오류가 난 파일은 알리고 나머지는 그대로 불러온다.
- **실행 완료 보장**: 스크립트는 전용 스레드에서 돌지만, 작업 하나가 도는 동안에는 입력이 큐에 쌓이고 다시 레이아웃하지 않는다.
  그래서 스크립트가 실행되는 중에 사용자 입력이나 위젯이 값을 바꾸지 않는다(브라우저와 같다). 그리기는 이전 레이아웃으로 이어지고, 바뀐 것은 작업이 끝난 다음 프레임에 보인다.

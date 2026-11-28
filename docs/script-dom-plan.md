# UI 스크립트 DOM API 재설계: JSON 대신 직접 호출하는 브라우저식 live DOM

> 상태: **D1~D7 모두 구현됨**(2026-11-15). 사용법은 [scripting.md](scripting.md), 기존 스크립트 계획은 [scripting-plan.md](scripting-plan.md).
>
> 구현하면서 정한 것: 글자 입력은 `keydown` 이 아니라 `beforeinput`(data, inputType) 으로 온다(게임은 키와 글자를 따로 보내므로 keydown 이 두 번 오지 않게). Esc 의 keydown 은 막을 수 없다.
> mcv 는 `McvHost` 의 요청 처리를 그대로 두고, 요청/응답을 JSON 글자 대신 Map/List(Proxy)로 다리를 직접 지나게 했다(`McvHost.invoke(String)` 은 테스트/도구용으로만 남았다).
> Worker 의 메시지는 SharedArrayBuffer 카운터로 막히지 않게 가져온다(GraalJS 의 `getMessage()` 는 메시지가 올 때까지 막힌다).

## Context

지금 `.uijs` 가 UI 를 다루는 방법은 선택자로 대상을 고르는 **JSON 요청 큐**뿐이다.
`ui.setText('#sel', v)` 같은 호출이 큐에 쌓이고, 호출이 끝나면 JSON 배열이 렌더 스레드로 가서 `core/.../script/ScriptHost.apply/execute` 가 적용한다.
흐름은 `GraalScriptRuntime.java` BOOTSTRAP :42-59 → JSON → `ScriptHost` 다.
이 구조의 문제는 다음과 같다.

- 요소 핸들, `document`, 읽기 API 가 없다.
  - 읽을 수 있는 건 호출 시점의 `state` 스냅샷뿐이다(id 있는 요소 256개, `ScriptHost.snapshot()` :237).
  - 그래서 방금 쓴 값을 다시 읽을 수 없다.
- 이벤트 기능이 빈약하다.
  - UI 요소에 `addEventListener` 가 없다(`onClick="script:fn"` 만 있음).
  - 캡처 단계, 기본 동작 취소, 키·휠·포커스·input 이벤트가 없다.
  - 이벤트에 좌표·버튼 정보가 없다.
- 타이머와 비동기 수단이 없다.
- 트리 조작·질의 API 가 없다: `insertBefore`, `cloneNode`, 형제 탐색, `dataset`, `getBoundingClientRect`, `getComputedStyle`.
- JSON 프로토콜 때문에 기능을 하나 추가할 때마다 고칠 곳이 많다: 요청 형식, 직렬화, 검증, 적용, 응답.

목표는 실제 브라우저처럼 **동기적으로 읽고 쓰는 live DOM**, 표준에 가까운 이벤트 모델, 타이머를 제공하는 것이다.

정해진 조건:
- 배포 전이므로 기존 `ui.*` API 와 `fn(event, state)` 와의 호환은 유지하지 않는다.
- **별도 스크립트 스레드는 유지한다.**
- Java 와는 **JSON 없이 직접 호출**로 통신한다. 보안은 그대로 지킨다.
- 기본 동작 취소는 `preventDefault()` 대신 **`await event.cancel()`** 형태의 비동기 방식으로 한다.
- mc-viewer(`McvHost`)의 JSON 통신은 **별도 단계**에서 같은 방식으로 바꾼다.
- 텍스트 노드는 나중 단계로 미룬다.

## 1. 통신 방식: `@HostAccess.Export` 브리지 + 문서 락

### 1.1 직접 호출과 샌드박스

컨텍스트의 `HostAccess.NONE` 을 다음 정책으로 바꾼다.

```java
HostAccess.newBuilder().allowAccessAnnotatedBy(HostAccess.Export.class).build()
```

- JS 는 **`@Export` 가 붙은 메서드만** 부를 수 있다.
  - `getClass`, 필드, 리플렉션, 다른 public 메서드는 보이지 않는다.
  - `allowHostClassLookup(false)` 와 IO·스레드·프로세스·네이티브 차단은 그대로 둔다.
- 경계를 넘는 값은 원시값(`int`/`double`/`boolean`/`String`)과 Java 가 직접 구현한 `ProxyArray`/`ProxyObject`/`ProxyExecutable` 뿐이다.
  - 그래서 `allowListAccess` 나 `allowMapAccess` 를 켤 필요가 없다.
- 브리지 객체는 지금의 `__host` 처럼 부트스트랩 클로저 안에 숨기고 전역에서는 지운다.

모듈 경계 때문에 두 층으로 나눈다. core 는 Graal 에 의존하지 않는다.

| 층 | 위치 | 역할 |
|---|---|---|
| `ScriptDom` (신규) | `core/.../script/` | 실제 기능을 담는다: 락, 검증, `UiDocument`/`UiElement` 호출. 순수 Java 라서 JUnit 으로 바로 테스트할 수 있다. 지금 `ScriptHost.execute` 의 보안 규칙을 이리로 옮긴다. |
| `GraalDomBridge` (신규) | `script-graal/` | `@HostAccess.Export` 를 붙인 얇은 위임 메서드만 둔다. |

노드는 **정수 uid** 로 주고받는다.
- `UiNode` 에 `uid` 필드를 추가한다. 문서가 `uid → node` 맵을 관리하고, 노드가 빠지면 맵에서도 지운다.
- JS 쪽은 `Map<uid, Element>` 로 래퍼를 캐시해 같은 노드면 같은 객체(`===`)가 나오게 한다.

### 1.2 스레드 안전성: 호출 단위 락 + 스크립트 작업 중 플래그

`UiDocument` 에 재진입 가능한 **문서 락**(`ReentrantLock`)을 둔다.

- **렌더 스레드**는 다음 진입점에서 락을 잡는다(재진입이므로 중첩돼도 된다).
  - 그리기: `paint`, `paintBackground`
  - 입력: `mouse*`, `keyPressed`, `charTyped`
  - 레이아웃과 틱: `layout`, 틱
  - 요소 변경: `UiElement` 의 변경 메서드
  - 서버 동기화 적용
- **스크립트 스레드**는 `ScriptDom` 의 각 메서드 안에서만 락을 잡는다(메서드 하나 = 짧은 임계 구역).
  - 스크립트 스레드는 렌더 스레드를 기다리는 일이 없으므로 교착이 생기지 않는다.
- **실행 완료 보장**(브라우저와 같음): 스크립트 작업(이벤트·타이머·init 하나)이 실행되는 동안은 `scriptBusy` 를 켠다.
  - 렌더 스레드는 그동안 **입력 처리와 relayout 을 미루고 큐에 쌓는다**. 그리기는 이전 레이아웃으로 계속한다.
  - 작업이 끝나면 다음 프레임에 큐를 처리한다.
  - 따라서 스크립트가 실행되는 동안 사용자 입력이나 위젯이 값을 바꾸지 않는다.
- **강제 레이아웃**: `getBoundingClientRect` 나 `offsetWidth` 를 읽을 때 문서가 dirty 이면 스크립트 스레드가 락을 잡은 채로 `relayout()` 을 실행한다(브라우저와 같은 의미).
  - `relayout()` 은 새 상자 트리를 만들지만, `replace()` 와 `boxes` 색인은 그 자리에서 고친다.
  - 락이 있으므로 그리기와 동시에 실행되지는 않는다.
- 선택자는 **`core/.../style/Selector.java` 를 그대로 재사용**한다(JS 로 포팅하지 않는다). `:hover`/`:focus` 같은 동적 상태도 실제 문서 상태로 맞춘다.

### 1.3 호스트 → 스크립트 호출

- `ScriptRuntime` 인터페이스를 `call(json) → json` 에서 바꾼다.
  - 새 형태: `invoke(String entry, Object... args)`. 값은 원시값과 Proxy 만 넘긴다.
  - 진입점 예: `__dispatchEvent(eventId, type, pathUids, fields)`, `__runTimer(id)`, `__frame(now)`, `__init()`.
- 스크립트 스레드는 `ScheduledExecutorService` 로 바꿔 타이머 실행에도 쓴다.
- 워치독, 문장 수 한도, 컨텍스트 재생성(`rebuild`)은 지금 그대로 쓴다.
  - Java 메서드는 `finally` 에서 락을 풀므로 중간에 끊겨도 락이 남지 않는다.

## 2. GraalJS 기본 제공 API 는 직접 만들지 않는다

**GraalJS 를 `25.0.5` 에서 `25.5.5.0.3`(Maven Central 의 최신 release)으로 올린다.**
`script-graal/build.gradle.kts:11` 의 `graalVersion` 을 바꾼다. 개발용 JDK 는 이미 `jdk-25.0.5.0.3` 이다(`gradle.properties:9`).

어떻게 확인했나:
- 동작 확인: 25.0.5 를 지금과 같은 샌드박스 설정으로 실행해 보았다.
- 25.5.5.0.3 의 옵션과 내장 기능: jar 안의 `JSContextOptionsOptionDescriptors` 와 `builtins/*Builtins` 클래스를 **실행하지 않고 정적으로** 비교했다. 다운로드한 jar 를 실행하는 것은 막혀 있었다.

25.5.5.0.3 에서 달라진 점:
- **새로 생긴 옵션**: `js.crypto`, `js.explicit-resource-management`(`DisposableStack`/`AsyncDisposableStack`, `using`), `js.error-stack-accessor`, `js.import-text`, `js.import-bytes`, `js.commonjs-require-user-conditions`
- **없어진 옵션**: `js.import-assertions`(쓰지 않음)
- **여전히 없는 것**: 타이머, `queueMicrotask`, `structuredClone`
- **Worker**: API 모양이 같다(`getMessage`/`postMessage`/`terminate`/`terminateAndWait`).

사용자가 링크한 `graal-nodejs/.../timers.md` 는 Node 런타임(graal-nodejs) 문서다. 우리가 쓰는 폴리글랏 컨텍스트에는 Node 전역이 없다.

| API | 임베디드 기본 상태 | 처리 |
|---|---|---|
| `console`: log, info, debug, dir, error, warn, assert, clear, count, countReset, group, groupCollapsed, groupEnd, time, timeEnd, timeLog | 기본 제공. out/err 스트림으로 출력한다. | 우리 쪽 덮어쓰기(BOOTSTRAP :327)를 **제거**한다. `Context.Builder.out()/err()` 에 줄 단위 스트림을 연결해 로그와 문서 경고로 보낸다. warn/error 는 err 로 간다. 줄 길이와 줄 수에 상한을 둔다. |
| Promise, async/await, 마이크로태스크 | 기본 제공. 호출이 끝나면 큐를 자동으로 비운다(확인함). | 만들지 않는다. |
| `Proxy`, `Reflect`, `WeakRef`, `FinalizationRegistry`, `Iterator` 헬퍼, `Intl` | 기본 제공 | 그대로 쓴다. `style`/`dataset` 은 기본 `Proxy` 로 만든다. |
| `print`, `printErr` | 기본 제공 | `console` 과 같은 out/err 경로로 간다. |
| `performance`, `TextEncoder/TextDecoder`, `global`, `Worker`, `require`, V8 호환(`Error.captureStackTrace` 등), 정규식 `v` 플래그, 클래스 필드 | 옵션으로 켠다 | 아래 2.1 의 옵션으로 켠다. |
| `load`, `Graal`, `Java`/`Packages`/`java`, `Polyglot.evalFile` | 기본 제공. IO 를 허용하면 위험해진다 | 2.1 에서 끈다. |
| `crypto.getRandomValues`, `crypto.randomUUID` | 25.5.5.0.3 의 `js.crypto` 로 켜진다(`CryptoBuiltins`) | 만들지 않는다. 옵션만 켠다. |
| `DisposableStack`, `AsyncDisposableStack`, `using` | `js.explicit-resource-management` 로 켜진다 | 옵션만 켠다. 타이머 객체의 `[Symbol.dispose]` 와 함께 쓰인다. |
| 타이머, `queueMicrotask`, `structuredClone`, `requestAnimationFrame`, DOM/Event | **없음** | 아래 3장에서 만든다. |

### 2.1 컨텍스트 옵션(`GraalScriptRuntime.create()`)

아래 옵션이 모두 25.5.5.0.3 에 있는지 확인했다(정적 비교).
옵션이 하는 일(예: eval 차단, Worker 에 스레드 권한이 필요함, require 가 폴더 밖으로 나감)은 25.0.5 에서 실행해 확인한 것이다. 그래서 업그레이드 뒤 `BuiltinsTest`/`RequireTest`/`WorkerTest` 로 다시 확인한다.
대부분 실험적 옵션이므로 지금처럼 `allowExperimentalOptions(true)` 가 필요하다. 이 옵션은 스크립트가 바꿀 수 없다.

| 옵션 | 값 | 비고 |
|---|---|---|
| `js.regexp-unicode-sets` | `true` | 불리언 옵션이다(실험적). 기본 ES 버전(16 = ES2025)에서도 `v` 플래그는 이미 동작한다. |
| `js.v8-compat` | `true` | |
| `js.java-package-globals` | `false` | `Packages`/`java`/`javax` 전역을 없앤다. |
| `js.global-property` | `true` | `global` 전역 |
| `js.crypto` | `true` | 25.5.5.0.3 에 새로 생긴 옵션이다. `crypto` 전역을 켠다. |
| 추가(제안) `js.explicit-resource-management` | `true` | `DisposableStack`, `using` |
| `js.performance` | `true` | |
| `js.commonjs-require` | `true` | **2.2 의 전용 FileSystem 이 있어야만 켠다.** |
| `js.commonjs-require-cwd` | 문서 위치의 가상 경로 | 예: `/pack/<문서 폴더>`(2.2) |
| `js.class-fields` | `true` | |
| `js.text-encoding` | `true` | |
| `js.allow-eval` | `false` | `eval` 과 `new Function` 모두 `EvalError` 로 막힌다(확인함). 호스트가 하는 `context.eval` 은 계속 된다(확인함). 그래서 부트스트랩 JS 에서도 `eval`/`Function` 을 쓰지 않는다. |
| `js.worker` | `true` | **`allowCreateThread(true)` 가 필요하다**(없으면 "Creating threads is not allowed" 오류, 확인함). 2.3 참고. |
| 추가 | `js.load=false`, `js.graal-builtin=false`, `js.polyglot-evalfile=false` | IO 를 허용하게 되므로 반드시 끈다. |
| 추가(제안) | `js.unhandled-rejections=handler` | `Graal.setUnhandledPromiseRejectionHandler` 로 처리되지 않은 Promise 거부를 문서 경고로 보낸다. `Graal` 전역을 꺼야 하므로, 부트스트랩이 먼저 핸들러를 잡아 둔 뒤 `delete globalThis.Graal` 한다. |

### 2.2 `require`: 팩 전용 읽기 전용 FileSystem

프로브 결과, 기본 `FileSystem.newReadOnlyFileSystem(newDefaultFileSystem())` 으로 켜면 `require('../파일')` 이 **팩 폴더 밖의 파일을 읽었다.**
그래서 기본 파일시스템은 쓰지 않는다. 대신 `org.graalvm.polyglot.io.FileSystem` 을 직접 구현한 `PackFileSystem`(script-graal)을 만든다.

- 가상 루트는 `/pack` 하나다. 이 루트를 문서의 `UiSource.readText(path)`(`core/.../doc/source/UiSource.java`)에 연결한다.
  - 기존 폴더(`LegacyDirSource`), jar 리소스, 서버에서 받은 팩이 모두 같은 경로로 처리된다.
  - 소스가 이미 하는 폴더 밖 차단 검사도 그대로 적용된다.
- 막는 것:
  - 쓰기, 디렉터리 생성, 삭제, 링크
  - 절대 경로(실제 디스크 경로), `/pack` 밖으로 정규화되는 경로
- 크기와 이름 제한:
  - 읽을 수 있는 확장자는 `.js`, `.cjs`, `.uijs`, `.json` 뿐이다.
  - 파일 하나 1MB, 모듈 수 256개까지.
- `node_modules` 탐색도 `/pack` 안에서만 한다. `fs` 같은 Node 코어 모듈은 지금처럼 "Cannot load module" 로 실패한다(확인함). `js.commonjs-core-modules-replacements` 는 쓰지 않는다.
- `IOAccess.newBuilder().fileSystem(packFs).build()` 로 IO 를 이 파일시스템에만 연다.
  - 함께 막는 것: 소켓(`allowHostSocketAccess(false)`), 환경변수, 프로세스, 네이티브.
- 컨텍스트를 다시 만들면 모듈 캐시도 초기화된다. `<script src>` 를 불러오는 경로도 같은 `UiSource` 를 쓰므로 두 방식의 동작이 같다.
- 에디터의 `functionActions` 정규식 수집(`ScriptBridge.java:230`)은 영향을 받지 않는다.

### 2.3 Worker

- `Worker` 를 쓰려면 `allowCreateThread(true)` 가 필요하다. 그 대신 스레드를 무한정 만들지 못하게, 부트스트랩이 `Worker` 생성자를 감싼다.
  - 문서마다 동시에 4개까지(`[scripting] maxWorkers`, 0~64, 0 이면 금지).
  - 문서가 닫히거나 컨텍스트를 다시 만들 때 `terminateAndWait()` 로 모두 끝낸다.
- 메시지는 자동으로 전달되지 않는다. 메인 쪽이 `getMessage()` 로 가져와야 한다(확인함: `onmessage` 가 호출되지 않음).
  - 그래서 스크립트 스레드가 매 작업 뒤와 짧은 주기(타이머 루프)마다 각 워커의 `getMessage()` 를 읽는다.
  - 가져온 메시지는 표준 형태의 `worker.onmessage`/`addEventListener('message')` 로 전달한다.
- 워커 안에는 DOM 이 없다(브라우저와 같다).
  - 브리지는 부트스트랩 클로저에만 있으므로 워커 쪽 전역에서는 보이지 않는다.
  - 워커에서는 `postMessage`/`onmessage` 와 위 기본 API 만 쓸 수 있다. 이것은 테스트로 확인한다.
- 실행 한도:
  - 문장 수 한도는 컨텍스트 전체(워커 포함)에 적용된다.
  - 워치독은 메인 호출에만 걸린다. 그래서 워커가 무한 루프에 빠지면 결국 문장 수 한도에 걸려 컨텍스트가 다시 만들어진다.
  - 워커에 대한 `resetLimits()` 정책도 정한다: 메인 호출마다 초기화한다(지금 :567 과 같다).

## 3. 만들 JS API

부트스트랩 JS 는 BOOTSTRAP 문자열 대신 리소스 파일로 나눈다: `script-graal/src/main/resources/.../dom/*.js`.
이 JS 는 브리지 위에 얹는 **얇은 표준 모양 껍데기**다. `Element` 같은 실제 JS 클래스로 만들어 `instanceof` 와 프로토타입 확장이 되게 한다.

**전역**
- `document`
- `window`: `globalThis` 와 같은 객체다. `innerWidth`/`innerHeight` 를 가진다.
- `Event`, `CustomEvent`, `EventTarget`, `DOMException`, `MutationObserver`
- `queueMicrotask`: 기본 Promise 를 쓴 한 줄 구현이다.
- `structuredClone`: JSON 으로 표현할 수 있는 값까지만 지원한다.
- `requestAnimationFrame`/`cancelAnimationFrame`
- `i18n.t(key, ...args)` 와 `mc.command(line)`
- `mcv`: 형태는 그대로 둔다(6단계에서 직접 호출로 바꾼다).
- CSS 변수: `document.documentElement.style.setProperty('--accent', v)` 로 바꾼다.

**타이머**는 Node timers 문서를 따른다.
- 함수: `setTimeout`, `setInterval`, `setImmediate`, `clearTimeout`, `clearInterval`, `clearImmediate`.
- 인자: `(callback, delay, ...args)`.
- 반환값: `Timeout`/`Immediate` 객체. `ref`, `unref`, `hasRef`, `refresh`, `close`, `[Symbol.toPrimitive]`, `[Symbol.dispose]` 를 가진다.
  - `toPrimitive` 덕분에 숫자 id 로 `clearTimeout` 을 불러도 된다.
- 실행 순서: 만기된 timeout/interval → immediate → rAF.
- 상한: 타이머는 동시에 1024개까지, 최소 간격은 1ms로 클램프한다. rAF 는 렌더 프레임마다 렌더 스레드가 스크립트 스레드에 신호를 보낼 때 실행한다.
- 편의 함수 `nextFrame()` 은 rAF 를 Promise 로 감싼 것이다.

**document**
- `documentElement`, `getElementById`, `activeElement`
- `querySelector`, `querySelectorAll`(정적 NodeList)
- `getElementsByClassName`, `getElementsByTagName`(접근할 때 다시 질의하는 live 컬렉션)
- `createElement`, `createDocumentFragment`
- `addEventListener`

**Element**
- 트리 탐색: `parentElement`, `parentNode`, `children`, `firstElementChild`, `lastElementChild`, `nextElementSibling`, `previousElementSibling`, `childElementCount`, `contains`, `isConnected`
- 트리 변경:
  - `appendChild`, `insertBefore`, `removeChild`, `replaceChild`
  - `append`, `prepend`, `before`, `after`, `replaceWith`, `remove`
  - `cloneNode(deep)`, `insertAdjacentHTML`
  - `innerHTML`/`outerHTML` 읽기·쓰기(XML 조각으로 받는다)
- 분리된 노드: `createElement` 로 만든 노드는 Java 쪽에서 문서에 붙지 않은 `UiNode` 로 존재한다.
- 속성:
  - `getAttribute`, `setAttribute`, `removeAttribute`, `hasAttribute`, `toggleAttribute`, `getAttributeNames`
  - `id`, `className`
  - `classList`: add, remove, toggle(force), contains, replace, length, 반복
  - `dataset`
- 텍스트: `textContent`/`innerText` 는 지금의 `text` 속성에 대응한다(텍스트 노드는 7단계).
- 스타일: `style`(Proxy, `setProperty`/`removeProperty`/`getPropertyValue`/`cssText`), `getComputedStyle(el)`
- 질의: `querySelector`, `querySelectorAll`, `matches`, `closest`
- 레이아웃(필요하면 강제 레이아웃): `getBoundingClientRect`, `offsetLeft`/`offsetTop`/`offsetWidth`/`offsetHeight`, `clientWidth`/`clientHeight`
- 폼: `value`, `checked`, `disabled`, `focus()`, `blur()`, `click()`
- 이벤트: `addEventListener(type, fn, {capture, once, passive, signal})`, `removeEventListener`, `dispatchEvent`, `onclick` 같은 속성 핸들러

**보안 규칙**(지금 `ScriptHost.execute`/`checkXml` 의 규칙을 `ScriptDom` 으로 옮긴다)
- `src`/`template` 속성은 쓸 수 없다.
- 이벤트 속성에는 `script:` 값만 쓸 수 있다.
- `innerHTML` 등으로 넣는 XML 에 `script`/`include`/`use`/`template`/`link` 태그를 넣을 수 없다.
- 루트는 지울 수 없다.
- 문자열 길이, 노드 수, 호출당 변경 수에 상한을 둔다.
- 명령은 `CommandPolicy` 를 따른다.

달라지는 점: 지금은 거부된 요청이 경고만 남기고 조용히 무시된다. 이제는 **JS 예외(`DOMException`)를 던져** 스크립트가 알 수 있게 한다.

## 4. 이벤트 모델과 `await event.cancel()`

**전파**
- 렌더 스레드가 이벤트 경로(uid 배열)를 만들어 스크립트 스레드로 보낸다.
- JS 가 capture → target → bubble 순서로 전달한다.
- `stopPropagation`, `stopImmediatePropagation`, `composedPath()`, `isTrusted` 를 지원한다.

**보낼 이벤트 거르기**
- `addEventListener`/`removeEventListener` 가 브리지를 통해 `(type → uid 집합, passive 여부)` 를 `ScriptDom` 에 등록한다.
- 렌더 스레드는 **경로 위에 리스너가 있을 때만** 이벤트를 보낸다.
- 포인터 이동과 휠은 지금의 `callLatest` 처럼 밀린 것을 합친다.

**이벤트 종류와 필드 확장**(`UiEvent.Type`, `UiDocument` 입력 경로, `UiScreen`)
- 종류:
  - `click`, `dblclick`, `contextmenu`
  - `pointerdown/up/move/enter/leave/over/out`(`mouse*` 별칭)
  - `wheel`, `keydown`, `keyup`
  - `focus`, `blur`, `focusin`, `focusout`
  - `input`, `change`, `submit`
- 필드: `clientX/Y`, `offsetX/Y`, `button`, `buttons`, `deltaX/Y`, `key`, `code`, `shiftKey`/`ctrlKey`/`altKey`/`metaKey`

**기본 동작 미루기: `await event.cancel()`**
- 렌더 스레드는 스크립트 응답을 **기다리지 않는다.**
- 다음 경우에 기본 동작을 바로 실행하지 않고 `PendingDefault(eventId, 동작, 마감 시각)` 로 보류한다.
  - 경로에 **passive 가 아닌 리스너**가 있고,
  - 이벤트가 취소 가능한 종류일 때다: click → onClick 액션, 체크박스·라디오 토글, 슬라이더·텍스트 입력, submit, 휠 스크롤.
- `event.cancel()` 은 `Promise<boolean>` 을 돌려준다.
  - 브리지에서 PENDING → CANCELED 상태 전환(CAS)을 즉시 시도하므로 결과가 바로 정해진다.
  - `true`: 막았다.
  - `false`: 이미 실행됐거나, 취소할 수 없는 이벤트거나, passive 리스너에서 불렀다(이때는 경고 1회).
- 보류가 풀리는 조건:
  1. 디스패치가 끝났고, 리스너가 돌려준 Promise(`async` 리스너)가 모두 settle 됐는데 취소가 없으면 → 기본 동작을 실행한다.
  2. `cancel()` 이 성공했으면 → 버린다.
  3. 마감(`scripting.defaultHoldMillis`, 기본 250ms)이 지나면 → 실행한다. 그 뒤에 `cancel()` 하면 `false` 다.
- 순서 보장: 보류된 기본 동작은 문서별 **FIFO** 로 처리한다. 그래서 연속 키 입력이나 클릭의 순서가 뒤바뀌지 않는다.
- 사용 예:
  ```js
  btn.addEventListener('click', async e => {
    if (!(await canBuy())) await e.cancel();
  });
  ```
- 구현할 곳:
  - `UiDocument.fireAction` 과 `BuiltinWidgets` 의 토글·입력·submit 지점이 기본 동작을 `Runnable` 로 감싸 `ScriptHost.deferDefault(...)` 로 보낸다.
  - 리스너가 없으면 지금처럼 바로 실행한다.
- 인라인 핸들러 `onClick="script:fn"` 은 남긴다.
  - `fn(event)` 로만 부르며 `event` 는 진짜 Event 객체다.
  - `this`/`currentTarget` 은 그 요소다.
  - `state` 인자는 없앤다.

## 5. MutationObserver

`ScriptDom` 이 문서 변경을 기록하는 장치를 둔다. 기록 대상:
- 스크립트가 바꾼 것
- 위젯 값(`value`/`checked`)
- 서버 동기화
- Java API 로 바꾼 것

기록은 요소 단위(attributes/childList)로 모으고, 스크립트 작업이 끝날 때 마이크로태스크로 observer 콜백에 넘긴다.

## 5.1 영구 저장소: `storage`(= `localStorage`)와 `globalStorage`

**JS API**
- `storage` 와 `localStorage` 는 같은 객체다(UI 팩마다 따로). `globalStorage` 는 모든 UI 가 공유한다.
- 메서드는 Web Storage 와 같다: `getItem`, `setItem`, `removeItem`, `clear`, `key(i)`, `length`.
- 추가 메서드: `has(key)`, `keys()`.
- 속성 접근도 된다(기본 `Proxy`): `storage.score = 10`, `delete storage.score`, `'score' in storage`, `Object.keys(storage)`.

**값은 JS 원시값을 그대로 저장한다.** 브라우저처럼 문자열로 바꾸지 않는다.
- 저장할 수 있는 값: `string`, `number`(`NaN`, `±Infinity`, `-0` 포함), `boolean`, `null`, `undefined`, `bigint`.
  - 꺼낼 때 같은 타입과 같은 값으로 돌아온다.
  - 없는 키는 `null` 이다(Web Storage 와 같다). 실제로 `null` 이 저장된 경우와 구별하려면 `has()` 를 쓴다.
- 객체, 함수, symbol 을 넣으면 `TypeError` 가 난다.
- 브리지에는 `(타입 태그, 값)` 으로 넘긴다.
  - 숫자는 `double` 그대로 넘긴다. `-0` 과 `NaN` 도 그대로 보존된다.
  - bigint 는 10진수 문자열로 넘긴다.
  - 호스트의 숫자 변환에 기대지 않는다.

**저장 위치**: 스크립트는 경로를 정할 수 없다. 호스트가 문서의 `UiSource`/`UiPack` 을 보고 정한다.

| UI 종류 | `storage` | `globalStorage` |
|---|---|---|
| 폴더 팩(쓰기 가능, `UiPack.writable()`) | `/pack/storage.uidat`(팩 루트, manifest.json 옆) | `config/better-uiux/storage.uidat` |
| 기존 폴더(`LegacyDirSource`, `config/better-uiux/ui`) | 그 폴더의 `storage.uidat` | `config/better-uiux/storage.uidat` |
| zip 팩, 모드 jar 팩(읽기 전용) | `config/better-uiux/storage/<팩 id>.uidat` | `config/better-uiux/storage.uidat` |
| 서버가 배포한 팩(`Kind.SERVER`, `server:<팩>`) | `config/better-uiux/storage/server/<서버 키>/<팩>.uidat` | `config/better-uiux/storage/server/<서버 키>/global.uidat` |

- 서버 팩은 **서버마다 따로** 저장한다. 그래서 다른 사람이 보낸 UI 는 로컬 UI 의 데이터를 읽을 수 없다.
- `<서버 키>` 는 접속한 서버 주소(`host_port`)를 파일 이름에 쓸 수 있게 바꾼 것이다. 싱글플레이는 `local` 이다.
- 팩 id 와 서버 키는 파일 이름 규칙(`UiSources.validName` 수준)으로 정리한다. 경로 이동 문자(`..` 등)는 남기지 않는다.

**`.uidat` 형식: 체크섬이 있는 바이너리**(JSON 이 아니고, 사람이 읽을 수 없다). `UidatFormat`(core)이 `ByteBuffer`/`DataOutputStream` 으로 직접 읽고 쓴다. 정수는 big-endian, 길이는 LEB128 varint 다.

헤더(20바이트):

| 필드 | 크기 | 내용 |
|---|---|---|
| magic | 4 | `55 49 44 54` (`UIDT`) |
| version | 1 | `1` |
| flags | 1 | `0`(예약) |
| reserved | 2 | `0` |
| entryCount | 4 | 항목 수 |
| payloadLength | 4 | 헤더 뒤 본문의 바이트 수 |
| crc32c | 4 | 본문의 CRC32C(`java.util.zip.CRC32C`) |

본문: 항목을 차례로 쓴다. 각 항목은 `키` + `타입 태그(1바이트)` + `값` 이다.
- **키**: `varint 길이 + 문자열 인코딩`. 인코딩은 값의 문자열과 같다.
- **문자열 인코딩**:
  - JS 문자열에는 짝이 없는 서로게이트가 있을 수 있다. 이것은 UTF-8 로 쓰면 깨진다.
  - 그래서 짝이 없는 서로게이트가 없으면 `UTF-8`(태그 5), 있으면 `UTF-16 코드 유닛 그대로`(태그 6, 유닛마다 2바이트)로 쓴다.
  - 어느 쪽이든 손실이 없다.
- **값**:

| 태그 | 타입 | 값 바이트 |
|---|---|---|
| 0 | `undefined` | 없음 |
| 1 | `null` | 없음 |
| 2 | `false` | 없음 |
| 3 | `true` | 없음 |
| 4 | `number` | IEEE-754 비트 8바이트(`Double.doubleToRawLongBits`). `-0`, `NaN`, `±Infinity` 가 그대로 보존된다. |
| 5 | `string` | `varint 바이트 수 + UTF-8` |
| 6 | `string` | `varint 유닛 수 + UTF-16` |
| 7 | `bigint` | `varint 바이트 수 + BigInteger.toByteArray()`(2의 보수) |

**읽기 안전성**
- 다음 중 하나라도 틀리면 파일을 거부한다. 그래서 깨진 파일이나 조작된 파일 때문에 메모리 폭주나 예외가 생기지 않는다.
  - magic, version, `payloadLength` = 실제 파일 크기 − 20
  - CRC32C 일치
  - 모든 길이·개수가 고정 안전 상한(키 256자, 항목 1,000,000개, 파일 256MB) 안. 설정값의 한도는 쓸 때만 검사한다.
  - 알 수 있는 태그, 본문 끝 정확히 일치
  - 같은 키가 두 번 나오지 않음
- 디코딩 오류를 숨기지 않는다. 잘못된 UTF-8 은 거부한다(`CodingErrorAction.REPORT`).

**쓰기 안전성**(새 `AtomicFiles.writeBytes`)
1. 같은 폴더의 임시 파일에 쓰고 `FileChannel.force(true)` 로 디스크에 내린다.
2. 기존 파일을 `storage.uidat.bak` 으로 교체한다. 이것이 마지막으로 정상이던 파일이다.
3. 임시 파일을 `ATOMIC_MOVE` 로 본 파일로 옮긴다. 지원되지 않으면 `REPLACE_EXISTING` 으로 옮긴다(지금 `AtomicFiles.write` 와 같은 방식).

**읽을 때 복구**
- 본 파일 검증이 실패하면 `.bak` 을 읽는다.
- `.bak` 도 실패하면 둘 다 `storage.uidat.broken-<시각>` 으로 옮겨 두고 빈 저장소로 시작한다. 이때 문서에 경고를 남긴다.

성능: 항목마다 고정된 작은 헤더만 붙는다. 그래서 수천 개 항목도 수 ms 안에 직렬화된다. 저장은 저장 전용 스레드에서 하므로 게임과 스크립트를 막지 않는다.

**동작**
- 데이터는 Java `ScriptStorage`(core, 신규)가 메모리에 들고 있고, 스크립트 스레드에서 동기적으로 읽고 쓴다. 같은 파일은 프로세스 안에서 **인스턴스 하나**를 공유한다(`StorageRegistry`). 그래서 같은 팩의 문서가 여러 개 열려 있어도 데이터가 하나다.
- **메모리가 기준이다.** 읽기와 쓰기는 모두 메모리 맵에만 한다. 그래서 `setItem` 은 디스크 IO 없이 바로 끝난다.
  디스크에는 **디바운스 + 최대 대기(스로틀)** 로 저장 전용 스레드가 주기적으로 쓴다.
  - 디바운스: 마지막 변경 뒤 **1초** 동안 더 바뀌지 않으면 저장한다. 연속된 변경이 한 번의 쓰기로 묶인다.
  - 최대 대기: 저장하지 않은 첫 변경 뒤 **5초**가 지나면 계속 바뀌는 중이어도 저장한다.
    - 디바운스만 쓰면, 매 프레임 `setItem` 하는 스크립트에서는 저장이 영원히 일어나지 않는다. 그래서 상한을 둔다.
    - 그 결과 게임이 비정상 종료돼도 잃는 데이터는 최대 약 5초 분량이다.
  - 두 시간은 `[scripting.storage]` 의 `debounceMillis`, `maxWaitMillis` 로 바꿀 수 있다(아래).
  - 저장하는 순서:
    1. 락 안에서 맵의 **스냅샷만 복사**한다(얕은 복사, 값이 원시값이라 안전하다).
    2. 직렬화와 파일 쓰기는 락 밖에서 한다. 그래서 저장 중에도 스크립트가 막히지 않는다.
  - **세대 번호**로 변경 누락을 막는다. 저장을 시작할 때의 세대를 기억해 두었다가, 끝났을 때 세대가 그새 올라갔으면 다시 저장을 예약한다.
  - 실제로 바뀐 값이 없으면 쓰지 않는다(같은 값을 다시 `setItem` 하면 dirty 가 되지 않는다).
- 쓰기는 바이너리 `.uidat` 형식으로 `AtomicFiles.writeBytes` 를 쓴다(아래).
- 바로 쓰는(flush) 때:
  - 문서를 닫을 때
  - 서버에서 나갈 때(서버 저장소)
  - 게임이 꺼질 때(클라이언트 종료 이벤트와 셧다운 훅)
- 다른 문서가 같은 저장소를 바꾸면, 열려 있는 나머지 문서의 `window` 에 `storage` 이벤트(`key`, `oldValue`, `newValue`, `storageArea`)를 보낸다. 브라우저와 같은 동작이다.
- 워커에서는 쓸 수 없다(브라우저와 같다).
- 한도를 넘으면 `DOMException('QuotaExceededError')` 를 던진다. 한도는 `config.toml` 에서 바꿀 수 있다.
  - 기존처럼 `ScriptBridge.configNumber(key, 기본값, 최소, 최대)` 로 읽는다. 범위를 벗어나면 가까운 한계로 맞춘다.
  - 클라이언트 설정이므로 서버는 바꿀 수 없다. 서버 팩 저장소에도 같은 값이 적용된다.

  ```toml
  [scripting.storage]
  maxBytes       = 5242880   # storage(팩마다) .uidat 전체 크기 상한, 바이트. 기본 5MB, 범위 4096 ~ 268435456(256MB)
  globalMaxBytes = 5242880   # globalStorage .uidat 전체 크기 상한, 바이트. 범위는 위와 같다
  maxEntries     = 10000     # 저장소 하나의 항목 수 상한. 범위 1 ~ 1000000
  debounceMillis = 1000      # 디바운스. 범위 100 ~ 60000
  maxWaitMillis  = 5000      # 최대 대기(스로틀). 범위 debounceMillis ~ 600000
  ```

  - 키 길이 상한(256자)은 고정이다(형식 보호용).
- **크기는 실제 `.uidat` 파일 바이트로 센다.**
  - `ScriptStorage` 가 항목마다 인코딩 크기(키 + 태그 + 값 바이트)를 계산해 합계를 유지한다(헤더 20바이트 포함). 그래서 검사 결과가 실제 파일 크기와 정확히 같다.
  - `setItem` 은 바꾼 뒤의 크기가 상한을 넘으면 맵을 바꾸지 않고 예외를 던진다.
  - 남은 공간을 알려 준다: `storage.bytesUsed`, `storage.bytesLimit`(읽기 전용).
- **상한을 낮췄을 때도 데이터를 잃지 않는다.**
  - 파일을 읽을 때는 설정값이 아니라 **고정 안전 상한 256MB** 로만 검증한다.
  - 그래서 config 를 줄여도 기존 파일은 그대로 불러온다.
  - 그 상태에서 크기를 늘리는 쓰기(새 키, 더 긴 값)는 거부한다. 지우기와 줄이기는 허용한다. 처음 한 번 문서에 경고를 남긴다.

**팩 시스템에서 `storage.uidat` 를 빼야 하는 곳**
1. 핫 리로드 감시(`PackSource.watchRoot`/`LegacyDirSource` 감시): 이 파일이 바뀌어도 다시 불러오지 않는다.
2. 팩 업로드(`ClientSync.collectPack` :186 의 `files(n -> true)`)와 서버 번들(`core/.../sync/ServerBundleBuilder`): 업로드·배포하지 않는다. 그렇지 않으면 내 데이터가 서버로 올라간다.
3. `PackFileSystem`/`require`(2.2): 확장자 허용 목록에 없지만 이름으로도 막는다.
4. 에디터의 파일 목록(`UiSource.files`).

## 6. 단계 (각 단계 끝에 테스트와 예제를 갱신한다)

1. **D1 브리지 기반**
   - `UiNode.uid` 와 uid 맵
   - `UiDocument` 문서 락, `scriptBusy` 때 입력·relayout 큐
   - `ScriptDom` 과 `GraalDomBridge`, HostAccess 정책
   - `ScriptRuntime.invoke`, 스크립트 스레드를 Scheduled 로 교체
   - GraalJS 를 25.5.5.0.3 으로 올리고 `bundleJar` 를 확인한다
   - JS 리소스 로더, `console` 출력 스트림, 2.1 컨텍스트 옵션, 2.2 `PackFileSystem` + `require`, 2.3 Worker 감싸기와 메시지 펌프
   - JSON `ui.*` 경로 제거
2. **D2 DOM 코어**: Node/Element/Document 껍데기, 트리 조작, 속성/classList/dataset/style, textContent, innerHTML/outerHTML(파싱은 `UiXml` 재사용), 질의(`Selector` 재사용), 강제 레이아웃 읽기, 예외
3. **D3 이벤트**: Event/CustomEvent/EventTarget, 캡처·버블, 리스너 등록 동기화, 이벤트 종류와 필드 확장, focus API, 기본 동작 보류와 `cancel()`
4. **D4 타이머·관찰자·저장소**
   - Node 형태 타이머, rAF, `nextFrame`, `queueMicrotask`, `structuredClone`, `MutationObserver`
   - `storage`/`localStorage`/`globalStorage`(5.1): `ScriptStorage`, `StorageRegistry`, `.uidat` 형식, 경로 결정, flush 훅, `storage` 이벤트, 팩 시스템에서 빼기
5. **D5 예제·문서**: `scripting.uijs`/`.uiml` 을 새 API 로 다시 쓰고, 취소 데모를 추가하고, `docs/scripting.md` 를 전면 개정한다
6. **D6 mcv 직접 호출**: `McvHost` 의 JSON 명령을 `@Export` World/Entity/Camera 브리지로 바꾸고, JSON 경로를 완전히 없앤다. `McvHost` 는 이미 `viewerLock`/`ConcurrentHashMap` 으로 스레드 안전하다.
7. **D7 텍스트 노드**: `#text` 자식, `childNodes`, 혼합 innerHTML, 레이아웃·에디터 반영
   - 구현: `UiNode` 가 `childNodes()`(텍스트 포함)와 `children()`(요소만)를 함께 관리한다. 레이아웃·선택자·위젯·에디터는 지금처럼 요소만 보고,
     요소의 글자 `UiNode.text()` 는 자식 텍스트 노드를 이은 것이라 그리는 결과가 그대로다. 파서는 공백뿐인 글자를 버린다.
   - 문서 변경은 `UiDocument.insertNode/removeNode/setTextData` 로 하고 `MutationListener.characterData` 로 알린다. include/template/slot 확장도 텍스트 노드의 자리를 지킨다.
   - JS: `CharacterData`/`Text`, 공통 트리 기능(`TreeNode` 를 Element·CharacterData 에 섞는다), live `childNodes`, `createTextNode`, `normalize`, `splitText`.
   - `textContent` 쓰기는 자식을 텍스트 노드 하나로 바꾸고 `text` 속성을 지운다(위젯은 속성을 본문보다 먼저 보여 주기 때문). 읽기는 `text` 속성이 있으면 그 값.
   - 에디터는 원본 XML 텍스트를 직접 고치므로 바뀐 것이 없다(텍스트 노드는 `sourceIndex` 가 -1 이라 구조 트리에 나오지 않는다).

## 수정할 주요 파일

- `script-graal/build.gradle.kts`: `graalVersion = "25.5.5.0.3"`
- `script-graal/.../GraalScriptRuntime.java`
  - 바꿀 것: BOOTSTRAP, HostAccess, 옵션, IOAccess, `allowCreateThread(true)`, out/err, `invoke`
  - 새 파일: `GraalDomBridge.java`(신규), `PackFileSystem.java`(신규), `src/main/resources/.../dom/*.js`(신규)
  - `ScriptRuntime` 생성자/팩토리가 문서의 `UiSource`와 경로를 받도록 바꾼다(`ScriptBridge.attach` 에서 `loc` 를 넘긴다)
- `core/.../script/ScriptRuntime.java`(인터페이스 변경), `ScriptHost.java`(JSON 적용 경로 제거, 디스패치·타이머·보류 기본 동작), `ScriptDom.java`(신규), `Json.java`(남은 쓰임 확인 후 정리)
- `core/.../xml/UiNode.java`(uid)
- 저장소 관련
  - 새 파일: `core/.../script/ScriptStorage.java`, `StorageRegistry.java`, `UidatFormat.java`(바이너리 + CRC32C)
  - 바꿀 파일: `core/.../doc/AtomicFiles.java`(`writeBytes` 추가: fsync 와 `.bak` 교체)
  - 바꿀 파일:
    - `core/.../doc/source/PackSource.java`, `LegacyDirSource.java`, `UiPack.java`: 저장 경로를 알려 주고, 감시와 파일 목록에서 뺀다
    - `core/.../sync/ServerBundleBuilder.java`, `backend-mc26/.../ClientSync.java`: 업로드와 번들에서 빼고, 서버를 떠날 때 flush 하고, 서버 키를 넘긴다
    - 백엔드: 클라이언트 종료 시 flush. `ScriptBridge` 가 `[scripting.storage]` 설정을 읽어 `StorageRegistry` 에 넘긴다
    - `docs/scripting.md` 의 config 예시에 `[scripting.storage]` 를 추가한다
- `core/.../doc/UiDocument.java`(락, 입력 큐, 이벤트 경로, fireAction 보류), `UiElement.java`(변경 메서드 락), `UiEvent.java`(종류, 필드, 캡처)
- `core/.../doc/BuiltinWidgets.java`(기본 동작 보류 지점)
- `backend-mc26/.../UiScreen.java`(키·휠·포커스·수정키 전달, rAF 프레임 신호), `ScriptBridge.java`(Scheduled 스크립트 스레드, 설정값), `ServerSync.java`(적용할 때 락)
- 예제 `backend-mc26/src/main/resources/assets/better_uiux/ui/scripting.uijs`, `mc-viewer.uijs`. 문서 `docs/scripting.md`, `docs/scripting-plan.md`.

재사용할 것: `Selector.java`, `UiElement` 의 query/closest/classes/setStyle, `UiNode.copy()`, `ScriptHost.checkXml` 규칙, `callLatest` 합치기, 워치독과 `rebuild`, mcv emitter 의 once/중복 방지 로직(EventTarget 구현으로 옮긴다).

## 검증

- `./gradlew :core:test :script-graal:test` 를 돌린다(기본 `ko_kr`, 필요하면 `-Plang=en_us`).
- `ScriptDomTest`(core, Graal 없이): 금지 속성·태그, 루트 삭제, 한도, uid 수명, 락 아래 강제 레이아웃, 변경 기록.
- `DomApiTest`(script-graal, 실제 GraalJS):
  - 쓰기 직후 읽기
  - 트리 조작, classList/dataset/style, innerHTML 금지 태그 → `DOMException`
  - 같은 노드면 같은 래퍼(`===`)
- `DomEventTest`:
  - 캡처·버블 순서, stop*, once/signal
  - `await e.cancel()` 이 onClick 액션과 체크박스 토글을 막는지
  - async 리스너 settle 까지 보류되는지
  - 마감 뒤에는 `false` 이고 기본 동작이 실행되는지
  - passive 리스너
  - FIFO 순서
- `ThreadingTest`:
  - 스크립트 작업 중에는 입력이 큐에 쌓이는지
  - 렌더 스레드의 paint 와 스크립트 DOM 호출이 동시에 실행돼도 예외나 교착이 없는지(스트레스 테스트)
- `TimerTest`: 가짜 시계로 timeout/interval/immediate/rAF 순서, clear, `refresh()`, 인자 전달, 숫자 id 로 clear.
- `BuiltinsTest`:
  - `console.*` 가 로그 싱크로 가는지
  - `performance`, `TextEncoder`, `global`, 정규식 `v` 플래그, 클래스 필드가 동작하는지
  - `eval` 과 `new Function` 이 `EvalError` 를 내는지
  - `load`/`Java`/`Packages`/`Graal`/`Polyglot.evalFile` 이 없는지
  - 기본 제공 `crypto.getRandomValues`/`randomUUID`(`js.crypto`), `DisposableStack` 이 동작하는지
- `RequireTest`:
  - 상대 경로와 `module.exports` 가 동작하는지
  - JSON 모듈, `node_modules` 안의 모듈을 불러올 수 있는지
  - 다음 시도가 모두 거부되는지: `require('../밖')`, 절대 경로, Windows 드라이브 경로, `fs`, 허용되지 않은 확장자, 크기 초과
  - 팩 소스와 기존 폴더 소스에서 똑같이 동작하는지
- `StorageTest`(core):
  - 원시값마다 같은 타입으로 돌아오는지(`-0`, `NaN`, `bigint`, `undefined`, `null`, 짝 없는 서로게이트가 든 문자열)
  - 바이너리 `.uidat` 를 썼다가 다시 읽어도 값이 그대로인지
  - 퍼징: 무작위 바이트, 잘린 파일, 비트 하나 뒤집기, 거짓 길이, 거짓 개수, 알 수 없는 태그, 중복 키 → 예외나 메모리 폭주 없이 거부되는지
  - 본 파일이 깨지면 `.bak` 으로 복구하고, 둘 다 깨지면 `broken-*` 으로 옮기고 빈 저장소로 시작하는지
  - 쓰는 중에 실패해도(임시 파일만 남은 상태) 기존 파일이 그대로인지
  - `maxBytes`/`globalMaxBytes`/`maxEntries` 설정이 적용되는지, 범위를 벗어난 값이 맞춰지는지
  - 계산한 크기 합계가 실제로 쓴 `.uidat` 파일 크기와 정확히 같은지
  - 한도를 넘는 `setItem` 은 맵을 바꾸지 않는지
  - 한도를 낮춘 뒤에도 기존 파일을 불러오고, 늘리는 쓰기만 거부하는지
  - 가짜 시계로 디바운스(1초 동안 쉬면 저장)와 최대 대기(계속 바뀌어도 5초면 저장)
  - 저장 중에 바뀐 값이 세대 번호로 다시 저장되는지
  - 바뀐 값이 없으면 쓰지 않는지
  - 닫기·종료 때 flush 되는지
  - 같은 파일이면 인스턴스 하나를 쓰는지
  - 종류마다 저장 경로가 맞는지: 폴더 팩, 기존 폴더, zip/jar, 서버 팩, 서버별 global
  - 서버 키에 경로 이동 문자가 들어가지 않는지
- `StorageApiTest`(script-graal):
  - `storage.x = 1n` 처럼 속성으로 쓰고 읽기, `has`/`keys`/`clear`
  - 객체를 넣으면 `TypeError` 가 나는지
  - 문서 두 개 사이에 `storage` 이벤트가 오는지
  - 워커에 `storage` 가 없는지
- 팩 회귀: `storage.uidat` 를 바꿔도 핫 리로드가 일어나지 않고, `collectPack`/서버 번들에 들어가지 않는지(`UiPacksTest` 확장).
- `WorkerTest`:
  - `postMessage` 를 왕복할 수 있는지
  - 다섯 번째 워커가 거부되는지
  - 문서를 닫을 때 워커 스레드가 끝나는지
  - 워커 안에 `document`·브리지가 없는지
  - 워커가 무한 루프에 빠지면 결국 한도에 걸려 다시 만들어지는지
- `ScriptEscapeAttemptsTest` 확장:
  - 브리지 객체로 `getClass()`, 리플렉션, 내보내지 않은 메서드를 시도해 실패하는지
  - 브리지를 전역에서 찾을 수 없는지
- 기존 `McvScriptTest` 가 계속 통과해야 한다.
- 게임 안에서: dev 클라이언트로 `scripting.uiml` 과 `mc-viewer.uiml` 을 확인한다.
  - `scripting.uiml`: 목록 추가·삭제, 키 입력, 타이머 애니메이션, 취소 데모
  - 저장소 데모: 카운터 값을 `storage` 에 저장하고, 게임을 다시 켠 뒤에도 남아 있는지, 팩 폴더에 `storage.uidat` 가 생겼는지 확인한다.

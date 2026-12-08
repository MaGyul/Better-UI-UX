// ---- window ----

/** 전역 객체(`window === globalThis`). */
declare var window: typeof globalThis;
declare var self: typeof globalThis;
/** GraalJS 의 `global`(= `globalThis`). */
declare var global: typeof globalThis;

/** 화면 너비(GUI 픽셀, 읽기 전용). */
declare var innerWidth: number;
/** 화면 높이(GUI 픽셀, 읽기 전용). */
declare var innerHeight: number;
/** 언제나 1. */
declare var devicePixelRatio: number;

/** window 의 리스너: `load`, `DOMContentLoaded`, `storage`(다른 화면이 저장소를 바꿨을 때), 그리고 버블된 요소 이벤트. */
declare function addEventListener<K extends keyof WindowEventMap>(type: K, listener: (this: typeof globalThis, ev: WindowEventMap[K]) => any, options?: AddEventListenerOptions | boolean): void;
declare function addEventListener(type: string, callback: EventListenerOrEventListenerObject | null, options?: AddEventListenerOptions | boolean): void;
declare function removeEventListener<K extends keyof WindowEventMap>(type: K, listener: (this: typeof globalThis, ev: WindowEventMap[K]) => any, options?: EventListenerOptions | boolean): void;
declare function removeEventListener(type: string, callback: EventListenerOrEventListenerObject | null, options?: EventListenerOptions | boolean): void;
declare function dispatchEvent(event: Event): boolean;

declare var onclick: ((this: typeof globalThis, ev: MouseEvent) => any) | null;
declare var ondblclick: ((this: typeof globalThis, ev: MouseEvent) => any) | null;
declare var oncontextmenu: ((this: typeof globalThis, ev: MouseEvent) => any) | null;
declare var onmousedown: ((this: typeof globalThis, ev: MouseEvent) => any) | null;
declare var onmouseup: ((this: typeof globalThis, ev: MouseEvent) => any) | null;
declare var onmousemove: ((this: typeof globalThis, ev: MouseEvent) => any) | null;
declare var onmouseover: ((this: typeof globalThis, ev: MouseEvent) => any) | null;
declare var onmouseout: ((this: typeof globalThis, ev: MouseEvent) => any) | null;
declare var onmouseenter: ((this: typeof globalThis, ev: MouseEvent) => any) | null;
declare var onmouseleave: ((this: typeof globalThis, ev: MouseEvent) => any) | null;
declare var onpointerdown: ((this: typeof globalThis, ev: PointerEvent) => any) | null;
declare var onpointerup: ((this: typeof globalThis, ev: PointerEvent) => any) | null;
declare var onpointercancel: ((this: typeof globalThis, ev: PointerEvent) => any) | null;
declare var onpointermove: ((this: typeof globalThis, ev: PointerEvent) => any) | null;
declare var onpointerover: ((this: typeof globalThis, ev: PointerEvent) => any) | null;
declare var onpointerout: ((this: typeof globalThis, ev: PointerEvent) => any) | null;
declare var onpointerenter: ((this: typeof globalThis, ev: PointerEvent) => any) | null;
declare var onpointerleave: ((this: typeof globalThis, ev: PointerEvent) => any) | null;
declare var onwheel: ((this: typeof globalThis, ev: WheelEvent) => any) | null;
declare var onkeydown: ((this: typeof globalThis, ev: KeyboardEvent) => any) | null;
declare var onkeyup: ((this: typeof globalThis, ev: KeyboardEvent) => any) | null;
declare var onbeforeinput: ((this: typeof globalThis, ev: InputEvent) => any) | null;
declare var onfocus: ((this: typeof globalThis, ev: FocusEvent) => any) | null;
declare var onblur: ((this: typeof globalThis, ev: FocusEvent) => any) | null;
declare var onfocusin: ((this: typeof globalThis, ev: FocusEvent) => any) | null;
declare var onfocusout: ((this: typeof globalThis, ev: FocusEvent) => any) | null;
declare var oninput: ((this: typeof globalThis, ev: InputEvent) => any) | null;
declare var onchange: ((this: typeof globalThis, ev: Event) => any) | null;
declare var onsubmit: ((this: typeof globalThis, ev: SubmitEvent) => any) | null;
declare var onload: ((this: typeof globalThis, ev: Event) => any) | null;
declare var onstorage: ((this: typeof globalThis, ev: StorageEvent) => any) | null;
/** 메인 문서에서는 window 의 `message` 핸들러. Worker 안에서는 메인이 보낸 메시지를 받는다(`e.data`). */
declare var onmessage: ((this: typeof globalThis, ev: MessageEvent) => any) | null;
declare var onerror: ((this: typeof globalThis, ev: Event) => any) | null;
declare var onplay: ((this: typeof globalThis, ev: Event) => any) | null;
declare var onpause: ((this: typeof globalThis, ev: Event) => any) | null;
declare var onended: ((this: typeof globalThis, ev: Event) => any) | null;
declare var ontimeupdate: ((this: typeof globalThis, ev: Event) => any) | null;
declare var onloadedmetadata: ((this: typeof globalThis, ev: Event) => any) | null;
declare var oncanplay: ((this: typeof globalThis, ev: Event) => any) | null;
declare var onseeked: ((this: typeof globalThis, ev: Event) => any) | null;
declare var onvolumechange: ((this: typeof globalThis, ev: Event) => any) | null;
declare var onratechange: ((this: typeof globalThis, ev: Event) => any) | null;

// ---- 스크립트가 정의하면 불리는 전역 함수 ----
// 전역으로 선언하지 않는다: 여러 문서 스크립트가 각자 `function onInit()` 을 두면 선언과 겹쳐 "Duplicate function implementation" 이 된다.
// 모양은 아래 인터페이스로만 알려 준다(JSDoc `@type {UiuxScriptHooks['onInit']}` 로 쓸 수 있다).

/** 스크립트의 맨 위에 정의해 두면 런타임이 이름으로 찾아 부르는 함수들. */
interface UiuxScriptHooks {
  /** 문서가 열린 직후(맨 위 코드를 실행한 뒤) 한 번. 이어서 window 의 `DOMContentLoaded`, `load` 이벤트가 온다. */
  onInit(): void;
  /** (예전 방식) mc-viewer 월드 틱마다. 새 스크립트는 `world.on('tick', fn)` 을 쓴다. */
  onTick(tick: number, world: number): void;
  /** (예전 방식) `world.on('blockhover', fn)` 과 같다. */
  onBlockHover(e: McvBlockEvent): void;
  /** (예전 방식) `world.on('blockclick', fn)` 과 같다. */
  onBlockClick(e: McvBlockEvent): void;
  /** (예전 방식) `world.on('entityhover', fn)` 과 같다. */
  onEntityHover(e: McvEntityEvent): void;
  /** (예전 방식) `world.on('entityclick', fn)` 과 같다. */
  onEntityClick(e: McvEntityEvent): void;
  /** (예전 방식) mc-viewer 포인터 이벤트(`world.on('pointerdown', fn)` 과 같다). */
  onPointerDown(e: McvPointerEvent): void;
  onPointerMove(e: McvPointerEvent): void;
  onPointerUp(e: McvPointerEvent): void;
  onPointerEnter(e: McvPointerEvent): void;
  onPointerLeave(e: McvPointerEvent): void;
  onWheel(e: McvWheelEvent): void;
  /** `onClick="script:fn"` 같은 액션: `fn.call(요소, event)` 로 불린다(`this` 가 그 요소, `event.type` = `'action'`). */
  [action: string]: ((this: Element, event: CustomEvent<{ type: 'action' }>) => any) | ((...args: any[]) => any);
}

// ---- 콘솔 ----

/** GraalJS 의 콘솔. warn/error 는 화면 경고로도 보인다(호출 한 번에 500줄까지). */
interface Console {
  log(...data: any[]): void;
  info(...data: any[]): void;
  debug(...data: any[]): void;
  warn(...data: any[]): void;
  error(...data: any[]): void;
  trace(...data: any[]): void;
  dir(item?: any, options?: any): void;
  assert(condition?: boolean, ...data: any[]): void;
  clear(): void;
  count(label?: string): void;
  countReset(label?: string): void;
  group(...data: any[]): void;
  groupCollapsed(...data: any[]): void;
  groupEnd(): void;
  time(label?: string): void;
  timeLog(label?: string, ...data: any[]): void;
  timeEnd(label?: string): void;
}

declare var console: Console;

/** GraalJS 의 `print`(= `console.log`). */
declare function print(...data: any[]): void;

// ---- 타이머 (Node timers 와 같은 모양) ----

/** `setTimeout` / `setInterval` 이 돌려주는 핸들. 숫자로 바꾸면 id 다(`clearTimeout(+t)` 도 된다). */
interface Timeout {
  ref(): this;
  /** 지금은 효과가 없다(문서가 닫히면 모든 타이머가 끝난다). */
  unref(): this;
  hasRef(): boolean;
  /** 같은 지연으로 처음부터 다시 센다. */
  refresh(): this;
  close(): this;
  [Symbol.toPrimitive](): number;
}

interface Immediate {
  ref(): this;
  unref(): this;
  hasRef(): boolean;
}

/** 지연(ms)은 1 미만이면 1. 동시에 1024개까지(넘으면 `QuotaExceededError`). 시각은 문서 시계를 쓴다. */
declare function setTimeout<TArgs extends any[]>(callback: (...args: TArgs) => void, delay?: number, ...args: TArgs): Timeout;
declare function setInterval<TArgs extends any[]>(callback: (...args: TArgs) => void, delay?: number, ...args: TArgs): Timeout;
/** 지금 작업과 그 마이크로태스크가 끝난 뒤에 부른다. */
declare function setImmediate<TArgs extends any[]>(callback: (...args: TArgs) => void, ...args: TArgs): Immediate;
declare function clearTimeout(timeout: Timeout | number | string | null | undefined): void;
declare function clearInterval(timeout: Timeout | number | string | null | undefined): void;
declare function clearImmediate(immediate: Immediate | null | undefined): void;
/** 화면이 그려질 때마다. 콜백은 그 프레임 시각을 받는다. */
declare function requestAnimationFrame(callback: (time: number) => void): number;
declare function cancelAnimationFrame(handle: number): void;
/** `await nextFrame()`: 다음 프레임(그린 뒤)까지 기다린다. 값은 그 프레임 시각. */
declare function nextFrame(): Promise<number>;
declare function queueMicrotask(callback: () => void): void;
/** JSON 으로 표현할 수 있는 값과 Date, RegExp, Map, Set, 형식 배열을 깊게 복사한다. 함수·symbol 은 `DataCloneError`. */
declare function structuredClone<T>(value: T): T;

// ---- GraalJS 기본 제공 ----

interface Performance {
  /** 높은 해상도 시각(ms). */
  now(): number;
}
declare var performance: Performance;

interface Crypto {
  getRandomValues<T extends Int8Array | Uint8Array | Uint8ClampedArray | Int16Array | Uint16Array | Int32Array | Uint32Array | BigInt64Array | BigUint64Array>(array: T): T;
  randomUUID(): `${string}-${string}-${string}-${string}-${string}`;
}
declare var crypto: Crypto;

interface TextDecodeOptions {
  stream?: boolean;
}

interface TextDecoderOptions {
  fatal?: boolean;
  ignoreBOM?: boolean;
}

interface TextEncoderEncodeIntoResult {
  read: number;
  written: number;
}

declare class TextEncoder {
  constructor();
  /** 언제나 `'utf-8'`. */
  readonly encoding: string;
  encode(input?: string): Uint8Array;
  encodeInto(source: string, destination: Uint8Array): TextEncoderEncodeIntoResult;
}

declare class TextDecoder {
  constructor(label?: string, options?: TextDecoderOptions);
  readonly encoding: string;
  readonly fatal: boolean;
  readonly ignoreBOM: boolean;
  decode(input?: ArrayBuffer | ArrayBufferView | SharedArrayBuffer, options?: TextDecodeOptions): string;
}

// ---- 번역 / 명령 ----

interface I18n {
  /** 지금 언어의 문구. 문구의 `%s` 자리에 인자가 들어간다. 모르는 키면 키 그대로. */
  t(key: Uiux.LangKey, ...args: any[]): string;
}
declare var i18n: I18n;

interface Mc {
  /** 플레이어 권한으로 명령을 실행한다(앞의 `/` 없이). config 의 `[scripting] commands` 허용 목록에 첫 단어가 있어야 한다. 한 줄 256자. */
  command(line: string): void;
}
declare var mc: Mc;

// ---- 저장소 ----

/** 저장소에 담을 수 있는 값(JS 원시값만, 꺼낼 때 같은 타입으로 돌아온다). 객체·함수는 TypeError. */
type StorageValue = string | number | boolean | bigint | null | undefined;

/** 영구 저장소. 속성으로도 쓴다: `storage.visits = (storage.visits ?? 0) + 1`, `delete storage.x`, `'x' in storage`. */
declare abstract class Storage {
  /** 값(없으면 null). 실제로 null 이 저장된 것과 구별하려면 `has()` 를 쓴다. */
  getItem(key: string): StorageValue;
  /** 크기 한도를 넘으면 `QuotaExceededError`. */
  setItem(key: string, value: StorageValue): void;
  removeItem(key: string): void;
  clear(): void;
  key(index: number): string | null;
  readonly length: number;
  has(key: string): boolean;
  keys(): string[];
  /** 지금 크기(실제 .uidat 파일 바이트). */
  readonly bytesUsed: number;
  /** 크기 한도(config 의 `[scripting.storage]`). */
  readonly bytesLimit: number;
  /** 디스크에 저장되는지(false 면 이 UI 를 닫으면 사라진다). */
  readonly persistent: boolean;
  [key: string]: any;
}

/** 이 UI(팩)의 저장소. 게임을 꺼도 남는다. Worker 안에는 없다. */
declare var storage: Storage;
/** `storage` 와 같다. */
declare var localStorage: Storage;
/** 모든 UI 가 같이 쓰는 저장소(서버가 보낸 팩은 서버마다 따로). */
declare var globalStorage: Storage;
/**
 * 이 UI(팩)의 월드별 저장소. 싱글은 세이브 폴더 안, 멀티는 서버마다. 월드 밖(타이틀 화면 등)에서는 null.
 * 월드에 들어가거나 나가면 window 에 `storage` 이벤트(`key === null`)가 온다.
 */
declare var worldStorage: Storage | null;

// ---- Worker ----

interface WorkerOptions {
  /** `'string'` 이면 첫 인자를 파일 경로가 아닌 코드로 본다(`.js` `.cjs` `.uijs` 로 끝나지 않는 글자는 원래 코드로 본다). */
  type?: 'string' | 'classic' | (string & {});
}

interface WorkerEventMap {
  message: MessageEvent;
}

/**
 * 다른 스레드에서 도는 스크립트. 문서마다 동시에 `[scripting] maxWorkers`(기본 4)개까지(넘으면 `QuotaExceededError`).
 * 워커 안에는 `document`·저장소·내장 모듈이 없고 `postMessage` / `onmessage` / `self` 만 쓴다. 문서를 닫으면 함께 끝난다.
 */
declare class Worker extends EventTarget {
  /** @param script 팩 안의 파일 경로(`'worker.js'`), 코드 글자, 또는 함수(그 본문을 워커에서 실행) */
  constructor(script: string | (() => void), options?: WorkerOptions);
  onmessage: ((this: Worker, ev: MessageEvent) => any) | null;
  postMessage(message: any): void;
  terminate(): void;
  addEventListener<K extends keyof WorkerEventMap>(type: K, listener: (this: Worker, ev: WorkerEventMap[K]) => any, options?: AddEventListenerOptions | boolean): void;
  addEventListener(type: string, callback: EventListenerOrEventListenerObject | null, options?: AddEventListenerOptions | boolean): void;
  removeEventListener<K extends keyof WorkerEventMap>(type: K, listener: (this: Worker, ev: WorkerEventMap[K]) => any, options?: EventListenerOptions | boolean): void;
  removeEventListener(type: string, callback: EventListenerOrEventListenerObject | null, options?: EventListenerOptions | boolean): void;
}

/** **Worker 안에서만** 있다: 메인 문서로 메시지를 보낸다(메인 문서 스크립트에서 부르면 ReferenceError). */
declare function postMessage(message: any): void;

// ---- mc-viewer (mcv) ----

/** mcv 이벤트 리스너를 거는 대상(mcv, 월드, 엔티티). 이름은 대소문자를 가리지 않고, 같은 함수는 한 번만 걸린다. */
interface McvEventTarget<M> {
  addEventListener<K extends keyof M>(type: K, listener: (this: this, e: M[K]) => any): void;
  addEventListener(type: string, listener: (this: this, e: any) => any): void;
  /** `addEventListener` 의 줄임. */
  on<K extends keyof M>(type: K, listener: (this: this, e: M[K]) => any): void;
  on(type: string, listener: (this: this, e: any) => any): void;
  removeEventListener(type: string, listener: (...args: any[]) => any): void;
  /** `removeEventListener` 의 줄임. */
  off(type: string, listener: (...args: any[]) => any): void;
  /** 한 번만 불리고 지워진다. */
  once<K extends keyof M>(type: K, listener: (this: this, e: M[K]) => any): void;
  once(type: string, listener: (this: this, e: any) => any): void;
  /** 그 이름의 리스너를 모두 지운다(이름을 생략하면 이 대상의 리스너 전부). */
  removeAllEventListener(type?: string): void;
  removeAllEventListeners(type?: string): void;
}

/** 블록 면. */
type McvFace = 'up' | 'down' | 'north' | 'south' | 'east' | 'west';

/** 모든 mcv 이벤트가 갖는 것. 전달 순서는 맞은 엔티티 → 월드 → mcv. */
interface McvEventBase {
  /** 이벤트 이름. */
  type: string;
  /** 월드 번호. */
  world: number;
  /** 맞은 엔티티(없으면 월드). */
  target: McvWorld | McvEntity | null;
  /** 리스너를 건 대상(`this` 와 같다). */
  currentTarget: McvWorld | McvEntity | McvApi | null;
  /** 바깥 대상(월드, mcv)으로 전달하지 않는다. */
  stopPropagation(): void;
  /** 같은 대상의 남은 리스너도 건너뛴다. */
  stopImmediatePropagation(): void;
}

interface McvTickEvent extends McvEventBase {
  type: 'tick';
  tick: number;
}

interface McvHitEventBase extends McvEventBase {
  /** 이벤트가 난 뷰어의 id(id 없는 뷰어면 null). */
  viewer: string | null;
  /** 0 왼쪽, 1 가운데, 2 오른쪽, 호버는 -1. */
  button: number;
}

/** 블록을 맞힌 `blockhover` / `blockclick`. */
interface McvBlockHitEvent extends McvHitEventBase {
  kind: 'block';
  x: number;
  y: number;
  z: number;
  face: McvFace;
  /** 블록 상태 글자(`'oak_stairs[facing=east,...]'`). */
  block: string;
  /** 블록 id(`'minecraft:oak_stairs'`). */
  id: string;
}

/** 블록이 없는 곳의 `blockhover` / `blockclick`. */
interface McvBlockMissEvent extends McvHitEventBase {
  kind?: undefined;
  x?: undefined;
  y?: undefined;
  z?: undefined;
  face?: undefined;
  id?: undefined;
  block: null;
}

/** `blockhover` / `blockclick`. 블록이 없으면 `block` 이 null(`if (!e.block) return;` 뒤에는 x, y, z, face, id 가 있다). */
type McvBlockEvent = McvBlockHitEvent | McvBlockMissEvent;

/** 엔티티를 맞힌 `entityhover` / `entityclick`. */
interface McvEntityHitEvent extends McvHitEventBase {
  kind: 'entity';
  /** 엔티티 번호. */
  entity: number;
  /** 주의: 이벤트 이름이 아니라 엔티티 종류(`'minecraft:cow'`)다. */
  type: string;
  x: number;
  y: number;
  z: number;
  face: McvFace;
}

/** 엔티티가 없는 곳의 `entityhover`(마우스가 엔티티에서 벗어났을 때). */
interface McvEntityMissEvent extends McvHitEventBase {
  kind?: undefined;
  x?: undefined;
  y?: undefined;
  z?: undefined;
  face?: undefined;
  entity: null;
}

/** `entityhover` / `entityclick`(엔티티에는 `click`, `pointerenter`, `pointerleave` 로 온다). 엔티티가 없으면 `entity` 가 null. */
type McvEntityEvent = McvEntityHitEvent | McvEntityMissEvent;

/** 블록 또는 엔티티를 맞힌 결과(`world.raycast`, 포인터 이벤트의 `hit`). */
type McvHit =
  | { kind: 'block'; x: number; y: number; z: number; face: McvFace; block: string; id: string; point?: [number, number, number] }
  | { kind: 'entity'; entity: number; type: string; x: number; y: number; z: number; face: McvFace; point?: [number, number, number] };

/** 뷰어의 포인터 이벤트(브라우저 PointerEvent 와 같은 이름의 필드, 보통 객체). */
interface McvPointerEvent extends McvEventBase {
  type: 'pointerdown' | 'pointermove' | 'pointerup' | 'pointerenter' | 'pointerleave' | 'wheel';
  viewer: string | null;
  /** 바뀐 버튼: 0 왼쪽, 1 가운데, 2 오른쪽(move/enter/leave/wheel 은 -1). */
  button: number;
  /** 눌린 버튼 비트: 왼쪽 1, 오른쪽 2, 가운데 4. */
  buttons: number;
  /** GUI 좌표(`world.project` 결과와 같은 좌표계). */
  clientX: number;
  clientY: number;
  /** 뷰어의 왼쪽 위 기준. */
  offsetX: number;
  offsetY: number;
  movementX: number;
  movementY: number;
  shiftKey: boolean;
  ctrlKey: boolean;
  altKey: boolean;
  pointerId: number;
  pointerType: 'mouse';
  isPrimary: boolean;
  /** 그 점에 보이는 블록/엔티티 + `point`(맞은 지점). 없으면 null. */
  hit: McvHit | null;
}

interface McvWheelEvent extends McvPointerEvent {
  type: 'wheel';
  deltaX: number;
  /** 아래로 굴리면 양수(한 칸 = 100). */
  deltaY: number;
  deltaZ: number;
  deltaMode: number;
}

/** 월드와 mcv 가 받는 이벤트. */
interface McvWorldEventMap {
  tick: McvTickEvent;
  blockhover: McvBlockEvent;
  blockclick: McvBlockEvent;
  entityhover: McvEntityEvent;
  entityclick: McvEntityEvent;
  pointerdown: McvPointerEvent;
  pointermove: McvPointerEvent;
  pointerup: McvPointerEvent;
  pointerenter: McvPointerEvent;
  pointerleave: McvPointerEvent;
  wheel: McvWheelEvent;
}

/** 엔티티가 받는 이벤트(DOM 요소처럼 짧은 이름). */
interface McvEntityEventMap {
  click: McvEntityEvent;
  pointerenter: McvEntityEvent;
  pointerleave: McvEntityEvent;
  pointerdown: McvPointerEvent;
  pointermove: McvPointerEvent;
  pointerup: McvPointerEvent;
  wheel: McvWheelEvent;
}

interface McvItemStack {
  id: string;
  count: number;
}

/** 아이템 묶음 입력: `{id, count}`, `[id, count]`, 또는 id(개수 1). */
type McvItemInput = { id: Uiux.ItemId; count?: number } | [Uiux.ItemId, number?] | Uiux.ItemId;

interface McvCameraState {
  yaw: number;
  pitch: number;
  x: number;
  y: number;
  z: number;
  zoom: number;
  fov: number;
  projection: 'ortho' | 'perspective';
  controls: 'orbit' | 'background' | 'none';
  wheelZoom: boolean;
}

/** 뷰어(또는 월드 기본)의 카메라. */
interface McvCamera {
  setYaw(yaw: number): void;
  setPitch(pitch: number): void;
  /** 눈 위치를 정한다(1인칭, 원근에서만). */
  setPosition(x: number, y: number, z: number): void;
  /** 확대(클수록 가깝다). */
  setZoom(zoom: number): void;
  /** 세로 시야각(도, 10~130, 원근에서만). */
  setFov(fov: number): void;
  setProjection(projection: 'ortho' | 'orthographic' | 'perspective'): void;
  /** 드래그 회전: `'orbit'`(기본) `'background'`(빈 곳에서 시작한 드래그만) `'none'`. */
  setControls(mode: 'orbit' | 'background' | 'none'): void;
  setWheelZoom(on: boolean): void;
  /** 이 뷰어만의 태양 방향. */
  setSun(x: number, y: number, z: number): void;
  setFillLight(x: number, y: number, z: number): void;
  clearSun(): void;
  get(): McvCameraState;
}

/** 엔티티. 메서드에 없는 이름은 필드로 읽고 쓴다(숫자·불리언·짧은 글자, null 이면 지운다). `x y z yaw pitch` 는 쓰면 이동/회전한다. */
interface McvEntity extends McvEventTarget<McvEntityEventMap> {
  /** 엔티티 번호(읽기 전용). */
  readonly id: number;
  /** 엔티티 종류(읽기 전용). */
  readonly type: string;
  x: number;
  y: number;
  z: number;
  yaw: number;
  pitch: number;
  /** 이동 중이면 true. */
  readonly moving: boolean;
  readonly onGround: boolean;
  readonly inFluid: boolean;
  readonly riding: boolean;
  readonly dead: boolean;
  readonly railSpeed: number;
  readonly onLadder: boolean;
  /** 길을 따라가는 중이면 true. */
  readonly navigating: boolean;
  customName?: string | null;
  customNameVisible?: boolean | null;
  invisible?: boolean | null;
  /** 중력·충돌(기본 꺼짐). */
  physics?: boolean | null;
  /** 어슬렁거리기. */
  ai?: boolean | null;
  aiRange?: number | null;
  aiSpeed?: number | null;
  aiSeed?: number | null;
  aiEat?: boolean | null;
  health?: number | null;
  attackDamage?: number | null;
  swim?: boolean | null;
  pushable?: boolean | null;
  faceMovement?: boolean | null;
  /** `standing` `crouching` `sleeping` `swimming` 등. */
  pose?: string | null;
  /** furnace_minecart 의 연료(틱). */
  fuel?: number | null;
  /** spawner_minecart 가 소환할 종류. */
  spawns?: string | null;
  spawnDelay?: number | null;

  /** 순간이동. */
  setPosition(x: number, y: number, z: number): void;
  setRotation(yaw: number, pitch: number): void;
  /** ticks 틱에 걸쳐 일정한 속도로 이동(0 이하면 순간이동). */
  moveTo(x: number, y: number, z: number, ticks?: number): void;
  /** 초당 blocksPerSecond 블록으로 걷기(기본 2). */
  walkTo(x: number, y: number, z: number, blocksPerSecond?: number): void;
  /** 틱당 이동량. `stop()` 전까지 계속 간다. */
  setVelocity(x: number, y: number, z: number): void;
  /** 길을 찾아 걸어간다(기본 초당 1.4블록). @returns 길이 없으면 false */
  pathTo(x: number, y: number, z: number, blocksPerSecond?: number): boolean;
  /** 따라다닌다(null 이면 그만둔다). */
  follow(other: McvEntity | number | null, blocksPerSecond?: number, distance?: number): void;
  /** distance 블록 안에 오면 달아난다. */
  avoid(other: McvEntity | number | null, distance?: number, blocksPerSecond?: number): void;
  /** 빨갛게 번쩍이고(from 이 있으면 밀려난다) 체력을 damage(기본 1) 줄인다. */
  hurt(from?: McvEntity | number | null, damage?: number): void;
  /** 팔을 휘두른다(`'off'` 는 반대 손). */
  swing(hand?: 'main' | 'off'): void;
  /** 짐칸이 있는 수레에 넣는다. @returns 들어간 개수 */
  addItem(item: Uiux.ItemId, count?: number): number;
  getItems(): McvItemStack[];
  /** 탄다(null 이면 내린다). */
  ride(vehicle: McvEntity | number | null): void;
  dismount(): void;
  attack(other: McvEntity | number, blocksPerSecond?: number, reach?: number): void;
  /** other 가 주 손에 item 을 든 동안 따라간다. */
  tempt(other: McvEntity | number, item: Uiux.ItemId, blocksPerSecond?: number, distance?: number): void;
  /** 같은 종류의 상대와 새끼를 낳는다. @returns 새끼 엔티티 */
  breed(other: McvEntity | number): McvEntity;
  /** 이동 계획·속도·따라가기를 지운다. */
  stop(): void;
  jump(): void;
  /** 머리(와 pitch)만 그쪽으로. */
  lookAt(x: number, y: number, z: number): void;
  /** 엔티티와 그 리스너를 지운다. */
  remove(): void;
  /** 엔티티 NBT 병합(`/data merge entity` 와 같다). SNBT 글자, 4096자 이하. */
  mergeNbt(snbt: string): void;
  /** 마지막으로 본 엔티티 NBT(SNBT). 아직 그려지기 전이면 null. */
  getNbt(): string | null;
  toString(): string;
  toJSON(): { id: number };
  [field: string]: any;
}

type McvMannequinSlot = 'head' | 'chest' | 'legs' | 'feet' | 'mainhand' | 'offhand';
type McvLimb = 'head' | 'body' | 'rightArm' | 'leftArm' | 'rightLeg' | 'leftLeg';

/** `spawnEntity(..., 'mannequin')` 으로 만든 플레이어 모양 엔티티(전용 함수가 더 붙는다). */
interface McvMannequin extends McvEntity {
  /** 플레이어 이름의 스킨. */
  setSkin(name: string): any;
  setPose(pose: 'standing' | 'crouching' | 'swimming' | 'fall_flying' | 'sleeping'): any;
  setMainHand(hand: 'left' | 'right'): any;
  setHiddenLayers(layers: ('cape' | 'jacket' | 'left_sleeve' | 'right_sleeve' | 'left_pants_leg' | 'right_pants_leg' | 'hat')[]): any;
  setDescription(text: string | null): any;
  setEquipment(slot: McvMannequinSlot, item: Uiux.ItemId | null, options?: { enchanted?: boolean; color?: number }): any;
  setArmPose(arm: 'left' | 'right', pose: string | null): any;
  setSitting(on: boolean | null): any;
  setCrouching(on: boolean | null): any;
  setSwimAmount(amount: number | null): any;
  setUsingItem(ticks: number | null): any;
  /** 인자 없이 부르면 이동에 따라 자동. */
  setWalkCycle(phase?: number, amount?: number): any;
  setHeadRotation(yaw: number | null, pitch?: number): any;
  swing(hand?: 'main' | 'off'): any;
  /** 휘두르기를 진행도(0~1)로 고정. */
  setSwing(progress: number | null): any;
  /** 관절 각도(도). 각도 없이 부르면 그 부위를 푼다. */
  setLimb(part: McvLimb, pitch?: number, yaw?: number, roll?: number): any;
  clearLimbs(): any;
  /** 지금 정해 둔 값들. */
  getMannequin(): any;
}

/** `loadStructure` 의 결과. */
interface McvStructureResult {
  size: [number, number, number];
  blocks: number;
  /** 4096자를 넘어 버린 블록 엔티티 NBT 수. */
  droppedNbt: number;
}

/** 블록 상태 글자: `'stone'`, `'oak_stairs[facing=east,half=bottom]'`(네임스페이스 생략 가능). */
type McvBlockState = Uiux.BlockId | (string & {});

/** 가상 월드(Java 가 소유, 저장·동기화되지 않는다). 범위 밖 좌표 같은 오류는 JS 예외로 던져진다. */
interface McvWorld extends McvEventTarget<McvWorldEventMap> {
  /** 월드 번호. */
  readonly id: number;
  /** [x, y, z] 크기. */
  size(): [number, number, number];
  /** nbt: 블록 엔티티 NBT(SNBT 글자). */
  setBlock(x: number, y: number, z: number, block: McvBlockState, nbt?: string | null): void;
  /** 비어 있으면 id 가 `minecraft:air`. */
  getBlock(x: number, y: number, z: number): { id: string; block: string; nbt: string | null };
  /** 두 모서리(포함)를 채운다. @returns 바꾼 칸 수 */
  fill(x1: number, y1: number, z1: number, x2: number, y2: number, z2: number, block: McvBlockState, nbt?: string | null): number;
  /** `[[x, y, z, 블록, nbt?], ...]` 을 한 번에. @returns 개수 */
  setBlocks(list: [number, number, number, McvBlockState, (string | null)?][]): number;
  /** 구조물 파일(.nbt)을 (x, y, z) 에 놓는다. */
  loadStructure(name: string, x?: number, y?: number, z?: number): McvStructureResult;
  /** 바닐라 블록 이벤트를 그대로 보낸다(낮은 수준). */
  blockEvent(x: number, y: number, z: number, id: number, param?: number): void;
  /** 상자·셜커 상자를 열고 닫는다(기본 열기). */
  setOpen(x: number, y: number, z: number, open?: boolean): void;
  /** 종을 울린다(dir: 맞은 쪽, 기본 north). */
  ringBell(x: number, y: number, z: number, dir?: McvFace): void;
  /** 빛이 오는 방향(월드 좌표). */
  setSun(x: number, y: number, z: number): void;
  /** 방위각·고도(도)로 태양을 정한다. */
  setSunAngle(azimuth: number, elevation: number): void;
  /** 보조광(null 이면 없앤다). */
  setFillLight(x: number | null, y?: number, z?: number): void;
  clearSun(): void;
  /** [x, y, z](길이 1) 또는 null. */
  getSun(): [number, number, number] | null;
  /** 투사체를 쏜다. 방향은 (dx, dz) 또는 [dx, dy, dz]. */
  shoot(type: Uiux.EntityTypeId, x: number, y: number, z: number, dx: number, dz: number, speed?: number, shooter?: McvEntity | number | null): McvEntity;
  shoot(type: Uiux.EntityTypeId, x: number, y: number, z: number, direction: [number, number, number], speed?: number, shooter?: McvEntity | number | null): McvEntity;
  shootArrow(x: number, y: number, z: number, dx: number, dz: number, speed?: number): McvEntity;
  /** 아이템 엔티티를 떨어뜨린다. */
  dropItem(x: number, y: number, z: number, item: Uiux.ItemId, count?: number): McvEntity;
  /** 폭발(세기 1~8, 기본 4). */
  explode(x: number, y: number, z: number, power?: number): void;
  setShadows(on?: boolean): void;
  /** 보관함 내용을 통째로 바꾼다. */
  setItems(x: number, y: number, z: number, items: McvItemInput[]): void;
  getItems(x: number, y: number, z: number): McvItemStack[];
  /** @returns 실제로 들어간 개수 */
  addItem(x: number, y: number, z: number, item: Uiux.ItemId, count?: number): number;
  setRedstone(on?: boolean): void;
  setBlockTicks(on?: boolean): void;
  /** 무작위 틱 속도(기본 3, 최대 4096). */
  setRandomTickSpeed(speed: number): void;
  setSimulationSeed(seed: number): void;
  /** 그 칸이 받는 신호(0~15). */
  getPower(x: number, y: number, z: number): number;
  /** 손으로 누른 것처럼(레버, 버튼, 문 ...). @returns 한 일이 있으면 true */
  interact(x: number, y: number, z: number): boolean;
  setFluidFlow(on?: boolean): void;
  setMuted(muted?: boolean): void;
  /** 월드 전체 바이옴(null 이면 해제). */
  setBiome(biome: string | null): void;
  fillBiome(x1: number, y1: number, z1: number, x2: number, y2: number, z2: number, biome: string): void;
  getBiome(x: number, y: number, z: number): string | null;
  /** 엔티티 소환. nbt: SNBT 글자. */
  spawnEntity(x: number, y: number, z: number, type: 'mannequin' | 'minecraft:mannequin', nbt?: string | null): McvMannequin;
  spawnEntity(x: number, y: number, z: number, type: Uiux.EntityTypeId, nbt?: string | null): McvEntity;
  /** `<mc-viewer>` 에 연결한다(`'#id'` 또는 `'id'`). */
  attach(viewer: string): void;
  detach(viewer: string): void;
  /** 뷰어의 카메라(생략하면 처음 연결한 뷰어). */
  getCamera(viewer?: string | null): McvCamera;
  /** 월드 좌표 → GUI 좌표. 카메라 뒤이거나 뷰어가 없으면 null. */
  project(x: number, y: number, z: number, viewer?: string | null): { x: number; y: number; depth: number } | null;
  /** 화면 점에 보이는 블록/엔티티(없으면 null). */
  raycast(screenX: number, screenY: number, viewer?: string | null): McvHit | null;
  /** 화면 점을 지나는 광선이 수평면 y = planeY 와 만나는 점. */
  pick(screenX: number, screenY: number, planeY?: number, viewer?: string | null): { x: number; y: number; z: number } | null;
  /** 화면 점을 지나는 광선(원점과 길이 1 의 방향). */
  ray(screenX: number, screenY: number, viewer?: string | null): { x: number; y: number; z: number; dx: number; dy: number; dz: number } | null;
  /** 이 영역(포함) 안의 블록·엔티티만 그리고 맞힌다. */
  setViewArea(x1: number, y1: number, z1: number, x2: number, y2: number, z2: number): void;
  clearViewArea(): void;
  /** 초당 틱(0~100, 기본 20, 0 이면 정지). */
  setTickRate(rate: number): void;
}

/** mc-viewer API. 리스너를 걸면 모든 월드의 이벤트를 받는다. */
interface McvApi extends McvEventTarget<McvWorldEventMap> {
  /** 빈 월드를 만든다(각 축 최대 512, 문서당 8개). viewer 를 주면 바로 연결한다. */
  createWorld(x: number, y: number, z: number, viewer?: string | null): McvWorld;
}

/** `<mc-viewer>` 의 가상 월드를 만들고 조작한다. */
declare var mcv: McvApi;

// ---- 오류 ----

/** DOM 오류. `name` 은 `SyntaxError`, `NotFoundError`, `HierarchyRequestError`, `SecurityError`, `QuotaExceededError` 같은 이름이다. */
declare class DOMException extends Error {
  constructor(message?: string, name?: string);
  name: string;
  /** 옛 숫자 코드(이름에서 계산, 모르는 이름이면 0). */
  readonly code: number;
}

// ---- 이벤트 ----

interface EventInit {
  bubbles?: boolean;
  cancelable?: boolean;
  composed?: boolean;
}

interface CustomEventInit<T = any> extends EventInit {
  detail?: T;
}

interface UIEventInit extends EventInit {
  detail?: number;
  view?: any;
}

interface EventModifierInit extends UIEventInit {
  shiftKey?: boolean;
  ctrlKey?: boolean;
  altKey?: boolean;
  metaKey?: boolean;
}

interface MouseEventInit extends EventModifierInit {
  screenX?: number;
  screenY?: number;
  clientX?: number;
  clientY?: number;
  offsetX?: number;
  offsetY?: number;
  pageX?: number;
  pageY?: number;
  movementX?: number;
  movementY?: number;
  button?: number;
  buttons?: number;
  relatedTarget?: EventTarget | null;
}

interface PointerEventInit extends MouseEventInit {
  pointerId?: number;
  width?: number;
  height?: number;
  pressure?: number;
  pointerType?: string;
  isPrimary?: boolean;
}

interface WheelEventInit extends MouseEventInit {
  deltaX?: number;
  deltaY?: number;
  deltaZ?: number;
  deltaMode?: number;
}

interface KeyboardEventInit extends EventModifierInit {
  key?: string;
  code?: string;
  location?: number;
  repeat?: boolean;
  isComposing?: boolean;
}

interface FocusEventInit extends UIEventInit {
  relatedTarget?: EventTarget | null;
}

interface InputEventInit extends UIEventInit {
  data?: string | null;
  inputType?: string;
  isComposing?: boolean;
}

interface StorageEventInit extends EventInit {
  key?: string | null;
  oldValue?: StorageValue | null;
  newValue?: StorageValue | null;
  url?: string;
  storageArea?: Storage | null;
}

interface MessageEventInit<T = any> extends EventInit {
  data?: T;
  origin?: string;
  lastEventId?: string;
  source?: any;
  ports?: any[];
}

interface ErrorEventInit extends EventInit {
  message?: string;
  filename?: string;
  lineno?: number;
  colno?: number;
  error?: any;
}

declare class Event {
  constructor(type: string, eventInitDict?: EventInit);
  readonly type: string;
  readonly bubbles: boolean;
  readonly cancelable: boolean;
  readonly composed: boolean;
  /** 문서 시계 기준 만든 시각(ms). */
  readonly timeStamp: number;
  readonly target: EventTarget | null;
  readonly currentTarget: EventTarget | null;
  readonly srcElement: EventTarget | null;
  /** 0 NONE, 1 CAPTURING_PHASE, 2 AT_TARGET, 3 BUBBLING_PHASE */
  readonly eventPhase: number;
  /** 렌더 스레드(사용자 입력)에서 온 이벤트면 true, 스크립트가 만든 이벤트면 false. */
  readonly isTrusted: boolean;
  readonly defaultPrevented: boolean;
  readonly returnValue: boolean;
  cancelBubble: boolean;
  stopPropagation(): void;
  stopImmediatePropagation(): void;
  /** 전달 중일 때만 경로([대상, 부모들..., document, window]). 아니면 빈 배열. */
  composedPath(): EventTarget[];
  /**
   * 기본 동작을 막는다(`await e.cancel()`). 렌더 스레드는 스크립트를 기다리지 않고, passive 가 아닌 리스너가 있는 취소 가능한 이벤트의
   * 기본 동작을 리스너(돌려준 Promise 포함)가 끝나거나 기한(`defaultHoldMillis`)이 될 때까지 보류한다.
   * @returns 막았으면 true. 이미 실행됐거나, 취소할 수 없는 이벤트이거나, passive 리스너 안이면 false.
   */
  cancel(): Promise<boolean>;
  /** `cancel()` 과 같지만 결과를 기다리지 않는다(브라우저 코드 호환). */
  preventDefault(): void;
  /** 옛 API: 아무 일도 하지 않는다(생성자를 쓴다). */
  initEvent(type: string, bubbles?: boolean, cancelable?: boolean): void;
  static readonly NONE: 0;
  static readonly CAPTURING_PHASE: 1;
  static readonly AT_TARGET: 2;
  static readonly BUBBLING_PHASE: 3;
}

declare class CustomEvent<T = any> extends Event {
  constructor(type: string, eventInitDict?: CustomEventInit<T>);
  /** `onClick="script:fn"` 으로 불린 함수가 받는 이벤트(`type` = `'action'`)에서는 `{type: 'action'}`. `<form>` 의 submit 에서는 입력 값들. */
  readonly detail: T;
}

declare class UIEvent extends Event {
  constructor(type: string, eventInitDict?: UIEventInit);
  /** 사용자 입력 이벤트의 대상은 문서 요소다. */
  readonly target: Element | null;
  readonly currentTarget: any;
  readonly detail: number;
  readonly view: any;
}

declare class MouseEvent extends UIEvent {
  constructor(type: string, eventInitDict?: MouseEventInit);
  readonly screenX: number;
  readonly screenY: number;
  /** GUI 좌표(요소의 x/y 와 같은 좌표계). */
  readonly clientX: number;
  readonly clientY: number;
  /** 대상 요소의 왼쪽 위 기준 좌표. */
  readonly offsetX: number;
  readonly offsetY: number;
  readonly pageX: number;
  readonly pageY: number;
  readonly movementX: number;
  readonly movementY: number;
  /** `clientX` 와 같다. */
  readonly x: number;
  /** `clientY` 와 같다. */
  readonly y: number;
  /** 바뀐 버튼: 0 왼쪽, 1 가운데, 2 오른쪽. */
  readonly button: number;
  /** 눌려 있는 버튼 비트: 왼쪽 1, 오른쪽 2, 가운데 4. */
  readonly buttons: number;
  readonly shiftKey: boolean;
  readonly ctrlKey: boolean;
  readonly altKey: boolean;
  readonly metaKey: boolean;
  readonly relatedTarget: EventTarget | null;
  getModifierState(key: 'Shift' | 'Control' | 'Alt' | 'Meta' | (string & {})): boolean;
}

declare class PointerEvent extends MouseEvent {
  constructor(type: string, eventInitDict?: PointerEventInit);
  readonly pointerId: number;
  readonly width: number;
  readonly height: number;
  readonly pressure: number;
  /** 언제나 `'mouse'`. */
  readonly pointerType: string;
  readonly isPrimary: boolean;
}

declare class WheelEvent extends MouseEvent {
  constructor(type: string, eventInitDict?: WheelEventInit);
  readonly deltaX: number;
  /** 아래로 굴리면 양수. */
  readonly deltaY: number;
  readonly deltaZ: number;
  readonly deltaMode: number;
  static readonly DOM_DELTA_PIXEL: 0;
  static readonly DOM_DELTA_LINE: 1;
  static readonly DOM_DELTA_PAGE: 2;
}

declare class KeyboardEvent extends UIEvent {
  constructor(type: string, eventInitDict?: KeyboardEventInit);
  /** `"Enter"`, `"a"`, `"ArrowLeft"` 같은 키 값. */
  readonly key: string;
  /** `"KeyA"` 같은 물리 키 이름. */
  readonly code: string;
  readonly location: number;
  readonly repeat: boolean;
  readonly isComposing: boolean;
  readonly shiftKey: boolean;
  readonly ctrlKey: boolean;
  readonly altKey: boolean;
  readonly metaKey: boolean;
  getModifierState(key: 'Shift' | 'Control' | 'Alt' | 'Meta' | (string & {})): boolean;
}

declare class FocusEvent extends UIEvent {
  constructor(type: string, eventInitDict?: FocusEventInit);
  readonly relatedTarget: EventTarget | null;
}

declare class InputEvent extends UIEvent {
  constructor(type: string, eventInitDict?: InputEventInit);
  /** 넣을 글자(`beforeinput`). */
  readonly data: string | null;
  /** `"insertText"` 등. */
  readonly inputType: string;
  readonly isComposing: boolean;
}

declare class StorageEvent extends Event {
  constructor(type: string, eventInitDict?: StorageEventInit);
  /** 바뀐 키(`clear()` 면 null). */
  readonly key: string | null;
  readonly oldValue: StorageValue | null;
  readonly newValue: StorageValue | null;
  readonly url: string;
  /** `storage`, `globalStorage` 또는 `worldStorage`(월드를 나간 뒤면 null). */
  readonly storageArea: Storage | null;
}

declare class MessageEvent<T = any> extends Event {
  constructor(type: string, eventInitDict?: MessageEventInit<T>);
  readonly data: T;
  readonly origin: string;
  readonly lastEventId: string;
  readonly source: any;
  readonly ports: readonly any[];
}

declare class ErrorEvent extends Event {
  constructor(type: string, eventInitDict?: ErrorEventInit);
  readonly message: string;
  readonly filename: string;
  readonly lineno: number;
  readonly colno: number;
  readonly error: any;
}

/** `<popover>` 가 열리고 닫힐 때의 `toggle` 이벤트(전역 클래스는 없다). */
/** 데이터 칸의 값: 빈 칸 null, 아이템 id, 또는 `{id, count, name, enchanted, damage}`. */
type SlotItem = string | { id: string; count?: number; name?: string; enchanted?: boolean; damage?: number } | null;

/** `items` 로 채운 `<item-grid>`/`<item-slot>` 의 칸을 눌렀다. 취소하면 `pickup="true"` 의 집기·놓기를 막는다. */
interface SlotClickEvent extends Event {
  /** 목록의 번호. */
  readonly index: number;
  /** 0 왼쪽, 1 가운데, 2 오른쪽. */
  readonly button: number;
  readonly shift: boolean;
  /** 누른 횟수. `pickup="true"` 칸을 든 채 250ms 안에 두 번 누르면 2(기본 동작은 같은 아이템 모으기). */
  readonly detail: number;
  /** 누른 칸의 값(`setItem` 뒤에는 새 값). */
  readonly item: SlotItem;
  /** 문서의 가상 커서에 든 아이템(`document.slotCursor`). 게임 인벤토리와 상관없다. */
  readonly carried: SlotItem;
  /** 가상 커서의 아이템을 바꾼다(null 이면 비운다). */
  setCarried(item: SlotItem): void;
  /** `items` 바인딩이 가리키는 목록의 이 칸을 바꾼다. 썼으면 true. */
  setItem(item: SlotItem): boolean;
}

/** `slotdrag`: `pickup="true"` 칸에서 아이템을 든 채 여러 칸을 끌고 뗐다. `preventDefault()` 하면 나누지 않는다. */
interface SlotDragEvent extends Event {
  /** 끈 칸들(목록의 번호, 끈 순서). */
  readonly indices: number[];
  /** 0 왼쪽(고르게 나누기), 2 오른쪽(하나씩). */
  readonly button: number;
  /** 문서의 가상 커서에 든 아이템(`document.slotCursor`). */
  readonly carried: SlotItem;
  /** 가상 커서의 아이템을 바꾼다(null 이면 비운다). */
  setCarried(item: SlotItem): void;
}

interface ToggleEvent extends Event {
  readonly newState: 'open' | 'closed';
}

/** `submit` 이벤트: `<form>` 이면 `detail` 에 입력 값들이 있다(글자 칸의 Enter 로 난 submit 에는 없다). */
interface SubmitEvent extends Event {
  readonly detail?: Record<string, any>;
}

interface EventListener {
  (evt: Event): any;
}

interface EventListenerObject {
  handleEvent(object: Event): any;
}

type EventListenerOrEventListenerObject = EventListener | EventListenerObject;

interface EventListenerOptions {
  capture?: boolean;
}

interface AddEventListenerOptions extends EventListenerOptions {
  /** 한 번 불리고 지워진다. */
  once?: boolean;
  /** true 면 이 리스너에서는 `cancel()` 이 무시되고, 기본 동작을 보류하지 않는다. */
  passive?: boolean;
  /** abort 되면 리스너를 지운다. */
  signal?: AbortSignal;
}

declare class EventTarget {
  constructor();
  /** 같은 리스너(같은 capture)는 한 번만 등록된다. 한 대상·종류에 1024개까지. 리스너가 Promise 를 돌려주면 기본 동작은 그것이 끝날 때까지 보류된다. */
  addEventListener(type: string, callback: EventListenerOrEventListenerObject | null, options?: AddEventListenerOptions | boolean): void;
  removeEventListener(type: string, callback: EventListenerOrEventListenerObject | null, options?: EventListenerOptions | boolean): void;
  /** 스크립트가 만든 이벤트를 보낸다(`isTrusted = false`). @returns 취소되지 않았으면 true */
  dispatchEvent(event: Event): boolean;
}

declare class AbortSignal extends EventTarget {
  readonly aborted: boolean;
  readonly reason: any;
  onabort: ((this: AbortSignal, ev: Event) => any) | null;
  throwIfAborted(): void;
  addEventListener<K extends keyof AbortSignalEventMap>(type: K, listener: (this: AbortSignal, ev: AbortSignalEventMap[K]) => any, options?: AddEventListenerOptions | boolean): void;
  addEventListener(type: string, callback: EventListenerOrEventListenerObject | null, options?: AddEventListenerOptions | boolean): void;
  static abort(reason?: any): AbortSignal;
  static timeout(milliseconds: number): AbortSignal;
}

interface AbortSignalEventMap {
  abort: Event;
}

declare class AbortController {
  constructor();
  readonly signal: AbortSignal;
  abort(reason?: any): void;
}

/** 요소에 오는 이벤트(이 이름으로 `addEventListener` 를 쓰면 이벤트 타입이 정해진다). */
interface ElementEventMap {
  click: MouseEvent;
  dblclick: MouseEvent;
  contextmenu: MouseEvent;
  mousedown: MouseEvent;
  mouseup: MouseEvent;
  mousemove: MouseEvent;
  mouseover: MouseEvent;
  mouseout: MouseEvent;
  mouseenter: MouseEvent;
  mouseleave: MouseEvent;
  pointerdown: PointerEvent;
  pointerup: PointerEvent;
  /** 누른 채 화면을 떠나 뗌이 오지 않는다(누른 요소에, click 없음). */
  pointercancel: PointerEvent;
  pointermove: PointerEvent;
  pointerover: PointerEvent;
  pointerout: PointerEvent;
  pointerenter: PointerEvent;
  pointerleave: PointerEvent;
  wheel: WheelEvent;
  keydown: KeyboardEvent;
  keyup: KeyboardEvent;
  beforeinput: InputEvent;
  input: InputEvent;
  change: Event;
  focus: FocusEvent;
  blur: FocusEvent;
  focusin: FocusEvent;
  focusout: FocusEvent;
  submit: SubmitEvent;
  reset: Event;
  toggle: ToggleEvent;
  load: Event;
  error: Event;
  play: Event;
  pause: Event;
  ended: Event;
  timeupdate: Event;
  loadedmetadata: Event;
  canplay: Event;
  seeked: Event;
  volumechange: Event;
  ratechange: Event;
  slotclick: SlotClickEvent;
  slotdrag: SlotDragEvent;
}

interface DocumentEventMap extends ElementEventMap {
  DOMContentLoaded: Event;
}

interface WindowEventMap extends DocumentEventMap {
  /** 다른 화면(또는 Java)이 `storage` / `globalStorage` / `worldStorage` 를 바꿨을 때, 월드에 들어가거나 나갈 때(`key === null`). */
  storage: StorageEvent;
  message: MessageEvent;
}

/** `el.onclick = fn` 같은 속성 핸들러(요소, document, window). `false` 를 돌려주면 취소한다. */
interface UiuxEventHandlers<T> {
  onclick: ((this: T, ev: MouseEvent) => any) | null;
  ondblclick: ((this: T, ev: MouseEvent) => any) | null;
  oncontextmenu: ((this: T, ev: MouseEvent) => any) | null;
  onmousedown: ((this: T, ev: MouseEvent) => any) | null;
  onmouseup: ((this: T, ev: MouseEvent) => any) | null;
  onmousemove: ((this: T, ev: MouseEvent) => any) | null;
  onmouseover: ((this: T, ev: MouseEvent) => any) | null;
  onmouseout: ((this: T, ev: MouseEvent) => any) | null;
  onmouseenter: ((this: T, ev: MouseEvent) => any) | null;
  onmouseleave: ((this: T, ev: MouseEvent) => any) | null;
  onpointerdown: ((this: T, ev: PointerEvent) => any) | null;
  onpointerup: ((this: T, ev: PointerEvent) => any) | null;
  onpointercancel: ((this: T, ev: PointerEvent) => any) | null;
  onpointermove: ((this: T, ev: PointerEvent) => any) | null;
  onpointerover: ((this: T, ev: PointerEvent) => any) | null;
  onpointerout: ((this: T, ev: PointerEvent) => any) | null;
  onpointerenter: ((this: T, ev: PointerEvent) => any) | null;
  onpointerleave: ((this: T, ev: PointerEvent) => any) | null;
  onwheel: ((this: T, ev: WheelEvent) => any) | null;
  onkeydown: ((this: T, ev: KeyboardEvent) => any) | null;
  onkeyup: ((this: T, ev: KeyboardEvent) => any) | null;
  onbeforeinput: ((this: T, ev: InputEvent) => any) | null;
  onfocus: ((this: T, ev: FocusEvent) => any) | null;
  onblur: ((this: T, ev: FocusEvent) => any) | null;
  onfocusin: ((this: T, ev: FocusEvent) => any) | null;
  onfocusout: ((this: T, ev: FocusEvent) => any) | null;
  oninput: ((this: T, ev: InputEvent) => any) | null;
  onchange: ((this: T, ev: Event) => any) | null;
  onsubmit: ((this: T, ev: SubmitEvent) => any) | null;
  onload: ((this: T, ev: Event) => any) | null;
  onstorage: ((this: T, ev: StorageEvent) => any) | null;
  onmessage: ((this: T, ev: MessageEvent) => any) | null;
  onerror: ((this: T, ev: Event) => any) | null;
  onplay: ((this: T, ev: Event) => any) | null;
  onpause: ((this: T, ev: Event) => any) | null;
  onended: ((this: T, ev: Event) => any) | null;
  ontimeupdate: ((this: T, ev: Event) => any) | null;
  onloadedmetadata: ((this: T, ev: Event) => any) | null;
  oncanplay: ((this: T, ev: Event) => any) | null;
  onseeked: ((this: T, ev: Event) => any) | null;
  onvolumechange: ((this: T, ev: Event) => any) | null;
  onratechange: ((this: T, ev: Event) => any) | null;
}

// ---- 컬렉션 ----

/** 정적 목록(`querySelectorAll`) 또는 볼 때마다 다시 질의하는 목록(`childNodes`). */
declare abstract class NodeList<T extends Node = Node> {
  readonly length: number;
  item(index: number): T | null;
  forEach(callbackfn: (value: T, key: number, parent: NodeList<T>) => void, thisArg?: any): void;
  entries(): IterableIterator<[number, T]>;
  keys(): IterableIterator<number>;
  values(): IterableIterator<T>;
  [Symbol.iterator](): IterableIterator<T>;
  readonly [index: number]: T;
}

/** 볼 때마다 다시 질의하는 요소 목록(`children`, `getElementsByClassName`, `getElementsByTagName`). `forEach` 는 없다(`[...list]` 를 쓴다). */
declare abstract class HTMLCollection<T extends Element = Element> {
  readonly length: number;
  item(index: number): T | null;
  /** id 또는 name 속성으로 찾는다. */
  namedItem(name: string): T | null;
  [Symbol.iterator](): IterableIterator<T>;
  readonly [index: number]: T;
}

/** `class` 속성의 토큰 목록(`el.classList`). */
declare abstract class DOMTokenList {
  readonly length: number;
  /** `class` 속성 그대로. */
  value: string;
  item(index: number): string | null;
  contains(token: string): boolean;
  add(...tokens: string[]): void;
  remove(...tokens: string[]): void;
  /** @returns 토글한 뒤 들어 있으면 true */
  toggle(token: string, force?: boolean): boolean;
  replace(token: string, newToken: string): boolean;
  supports(token: string): boolean;
  forEach(callbackfn: (value: string, key: number, parent: DOMTokenList) => void, thisArg?: any): void;
  entries(): IterableIterator<[number, string]>;
  keys(): IterableIterator<number>;
  values(): IterableIterator<string>;
  toString(): string;
  [Symbol.iterator](): IterableIterator<string>;
}

declare class DOMRect {
  constructor(x?: number, y?: number, width?: number, height?: number);
  x: number;
  y: number;
  width: number;
  height: number;
  readonly left: number;
  readonly top: number;
  readonly right: number;
  readonly bottom: number;
  toJSON(): { x: number; y: number; width: number; height: number; top: number; left: number; right: number; bottom: number };
}

// ---- 스타일 ----

/** 자주 쓰는 스타일 속성(camelCase). 모르는 이름도 읽고 쓸 수 있다(`style['--x']`, `style.setProperty('--x', v)`). */
interface UiuxCssProperties {
  display: string;
  visible: string;
  position: string;
  left: string;
  top: string;
  right: string;
  bottom: string;
  width: string;
  height: string;
  minWidth: string;
  minHeight: string;
  maxWidth: string;
  maxHeight: string;
  margin: string;
  padding: string;
  gap: string;
  flex: string;
  flexDirection: string;
  alignItems: string;
  justifyContent: string;
  color: string;
  background: string;
  backgroundColor: string;
  border: string;
  borderColor: string;
  borderRadius: string;
  opacity: string;
  overflow: string;
  zIndex: string;
  font: string;
  fontSize: string;
  textAlign: string;
  whiteSpace: string;
  transform: string;
  transformOrigin: string;
  transition: string;
  animation: string;
}

/** 요소의 인라인 스타일(`style` 속성). 이름은 camelCase 와 kebab-case 모두 된다. 쓰면 바로 반영된다. */
interface CSSStyleDeclaration extends UiuxCssProperties {
  /** `style` 속성 전체. */
  cssText: string;
  readonly length: number;
  /** `setProperty('--accent', '#55FF55FF')`. 값이 null 이나 빈 글자면 지운다. */
  setProperty(property: string, value: string | number | null | undefined, priority?: 'important' | ''): void;
  /** @returns 지운 값(없으면 빈 글자) */
  removeProperty(property: string): string;
  getPropertyValue(property: string): string;
  getPropertyPriority(property: string): 'important' | '';
  item(index: number): string;
  [index: number]: string;
  [property: string]: any;
}

/** `getComputedStyle(el)` 의 결과(읽기 전용). 모르는 속성은 빈 글자다. */
interface ComputedStyle extends Readonly<UiuxCssProperties> {
  getPropertyValue(property: string): string;
  readonly [property: string]: any;
}

/** `el.dataset`: `data-*` 속성(`data-item-id` ↔ `dataset.itemId`). 값은 글자, 없으면 undefined. */
interface DOMStringMap {
  [name: string]: string | undefined;
}

// ---- 노드 ----

/** 요소, 텍스트 노드, document, DocumentFragment 가 함께 갖는 것. */
declare abstract class Node extends EventTarget {
  /** 1 요소, 3 텍스트, 9 document, 11 DocumentFragment. */
  readonly nodeType: number;
  readonly nodeName: string;
  get nodeValue(): string | null;
  set nodeValue(value: string | null);
  /** 요소: `text` 속성이 있으면 그 값, 없으면 자식 노드의 글자를 이은 것. 쓰면 자식이 텍스트 노드 하나가 된다. document 는 null. */
  get textContent(): string | null;
  set textContent(value: string | number | boolean | null | undefined);
  readonly parentNode: Node | null;
  readonly parentElement: Element | null;
  /** 텍스트 노드까지 든 자식 목록(요소는 live). */
  readonly childNodes: NodeList<ChildNodeType>;
  readonly firstChild: ChildNodeType | null;
  readonly lastChild: ChildNodeType | null;
  readonly isConnected: boolean;
  readonly ownerDocument: Document | null;
  hasChildNodes(): boolean;
  contains(other: Node | null): boolean;
  static readonly ELEMENT_NODE: 1;
  static readonly TEXT_NODE: 3;
  static readonly DOCUMENT_NODE: 9;
  static readonly DOCUMENT_FRAGMENT_NODE: 11;
  static readonly DOCUMENT_POSITION_DISCONNECTED: 1;
  static readonly DOCUMENT_POSITION_PRECEDING: 2;
  static readonly DOCUMENT_POSITION_FOLLOWING: 4;
  static readonly DOCUMENT_POSITION_CONTAINS: 8;
  static readonly DOCUMENT_POSITION_CONTAINED_BY: 16;
}

/** 문서 안에 놓일 수 있는 노드. */
type ChildNodeType = Element | Text;

/** 요소와 텍스트 노드가 함께 갖는 것(앞뒤에 넣기, 바꾸기, 빼기, 형제 탐색). */
interface ChildNode {
  readonly nextSibling: ChildNodeType | null;
  readonly previousSibling: ChildNodeType | null;
  readonly nextElementSibling: Element | null;
  readonly previousElementSibling: Element | null;
  /** 붙어 있으면 document, 아니면 가장 위의 노드. */
  getRootNode(): Node;
  compareDocumentPosition(other: Node): number;
  isSameNode(other: Node | null): boolean;
  isEqualNode(other: Node | null): boolean;
  /** 글자는 새 텍스트 노드가 된다. 부모가 없으면 아무 일도 하지 않는다. */
  before(...nodes: (Node | string)[]): void;
  after(...nodes: (Node | string)[]): void;
  replaceWith(...nodes: (Node | string)[]): void;
  remove(): void;
  /** 이웃한 텍스트 노드를 하나로 합치고 빈 텍스트 노드를 지운다(자손까지). */
  normalize(): void;
}

/** 자식 요소를 갖는 노드(요소, DocumentFragment, document)의 질의. 선택자는 스타일시트와 같은 문법이다. 잘못된 선택자는 `SyntaxError`. */
interface ParentNode {
  readonly childElementCount: number;
  readonly firstElementChild: Element | null;
  readonly lastElementChild: Element | null;
  querySelector(selectors: string): Element | null;
  /** 정적 목록. */
  querySelectorAll(selectors: string): NodeList<Element>;
}

interface Element extends ChildNode, ParentNode, UiuxEventHandlers<Element> {}

/** 문서의 요소(위젯). `document.createElement(태그)` 로 만든다(`new Element()` 는 안 된다). */
declare abstract class Element extends Node {
  readonly nodeType: 1;
  /** 태그 이름(UIML 그대로, 예: `label`, `button`). */
  readonly tagName: string;
  readonly localName: string;
  get nodeValue(): null;
  set nodeValue(value: any);
  get textContent(): string;
  set textContent(value: string | number | boolean | null | undefined);
  readonly parentNode: Element | Document | null;
  readonly ownerDocument: Document;
  id: string;
  className: string;
  get classList(): DOMTokenList;
  set classList(value: string);
  readonly dataset: DOMStringMap;
  get style(): CSSStyleDeclaration;
  set style(cssText: string);
  /** 요소만 든 live 목록. */
  readonly children: HTMLCollection;
  cloneNode(deep?: boolean): this;

  // 속성
  getAttribute(qualifiedName: string): string | null;
  setAttribute(qualifiedName: string, value: string | number | boolean): void;
  removeAttribute(qualifiedName: string): void;
  hasAttribute(qualifiedName: string): boolean;
  hasAttributes(): boolean;
  /** @returns 토글한 뒤 있으면 true */
  toggleAttribute(qualifiedName: string, force?: boolean): boolean;
  getAttributeNames(): string[];
  /** 속성 사본 목록(바꿔도 요소에 반영되지 않는다). */
  readonly attributes: readonly { readonly name: string; readonly value: string; readonly localName: string }[];

  // 글자 / UIML 조각
  /** `textContent` 와 같다. */
  get innerText(): string;
  set innerText(value: string | number | boolean | null | undefined);
  /** 자식들의 UIML(XML) 조각. HTML 이 아니다: 태그는 닫아야 하고(`<br/>`), `&` 는 `&amp;`. 잘못된 조각은 `SyntaxError`. */
  innerHTML: string;
  outerHTML: string;
  /** @param where `beforebegin` `afterbegin` `beforeend` `afterend` */
  insertAdjacentHTML(where: InsertPosition, xml: string): void;
  /** `innerHTML` 과 같다(받는 글자가 UIML 임을 드러내는 이름). */
  innerUIML: string;
  /** `outerHTML` 과 같다. */
  outerUIML: string;
  /** `insertAdjacentHTML` 과 같다. */
  insertAdjacentUIML(where: InsertPosition, xml: string): void;
  insertAdjacentElement(where: InsertPosition, element: Element): Element | null;

  // 트리 변경
  appendChild<T extends Node>(node: T): T;
  insertBefore<T extends Node>(node: T, child: Node | null): T;
  removeChild<T extends Node>(child: T): T;
  replaceChild<T extends Node>(node: Node, child: T): T;
  /** 글자는 새 텍스트 노드가 된다(`el.append('글자')`). */
  append(...nodes: (Node | string)[]): void;
  prepend(...nodes: (Node | string)[]): void;
  replaceChildren(...nodes: (Node | string)[]): void;

  // 질의
  matches(selectors: string): boolean;
  webkitMatchesSelector(selectors: string): boolean;
  closest(selectors: string): Element | null;
  getElementsByClassName(classNames: string): HTMLCollection;
  getElementsByTagName(qualifiedName: string): HTMLCollection;

  // 레이아웃(필요하면 그 자리에서 다시 레이아웃한다)
  getBoundingClientRect(): DOMRect;
  getClientRects(): DOMRect[];
  readonly offsetLeft: number;
  readonly offsetTop: number;
  readonly offsetWidth: number;
  readonly offsetHeight: number;
  readonly clientWidth: number;
  readonly clientHeight: number;
  readonly offsetParent: Element | null;
  /** 아직 아무 일도 하지 않는다. */
  scrollIntoView(arg?: boolean | object): void;

  // 폼 / 위젯
  /** 위젯 값(`value` 속성). 쓰면 글자로 바뀐다. */
  get value(): string;
  set value(value: string | number | boolean | null | undefined);
  /** 체크박스·라디오(`checked` 속성). */
  checked: boolean;
  /** `enabled="false"` 또는 `disabled` 속성. */
  disabled: boolean;
  /** `readonly` 속성(HTML 식: "false" 가 아니면 참). 글자 칸·`<number>`·`<textarea>` 가 편집을 거절한다. */
  readOnly: boolean;
  /** 인라인 스타일 `visible: false`. */
  hidden: boolean;
  title: string;
  focus(): void;
  blur(): void;
  /** 합성 click(`isTrusted = false`)을 보내고, 취소되지 않았으면 기본 동작(버튼 onClick, 체크박스 토글)을 한다. */
  click(): void;
  /** `<popover>` 를 연다. */
  showPopover(): void;
  hidePopover(): void;
  togglePopover(): void;

  // <audio> / <video> (HTMLMediaElement). 다른 요소에서는 play() 가 NotSupportedError 로 거부되고 상태는 기본값이다.
  /** 재생한다. 열 수 없으면(형식 미지원, FFmpeg 필요 ...) `NotSupportedError` 로 거부된다. */
  play(): Promise<void>;
  pause(): void;
  canPlayType(type: string): '' | 'maybe';
  readonly paused: boolean;
  readonly ended: boolean;
  /** 0 = 아직, 4 = 재생 가능. */
  readonly readyState: number;
  /** 초. 모르면 NaN. */
  readonly duration: number;
  /** 초. 쓰면 그 위치로 이동한다(NaN·무한대는 TypeError). */
  currentTime: number;
  readonly error: MediaError | null;
  /** 속성이 없으면 `<video>` 는 true, `<audio>` 는 false. */
  muted: boolean;
  /** 0~1. 벗어나면 `IndexSizeError`. */
  volume: number;
  /** 배속(기본 1). 0.25~4 로 자른다. 0 이하는 `NotSupportedError`. 바뀌면 `ratechange`. */
  playbackRate: number;
  /** 배속에서 음높이를 그대로 둔다(기본 true). false 면 테이프처럼 음높이도 바뀌고, 0.5~2 밖에서는 소리를 내지 않는다. */
  preservesPitch: boolean;
  loop: boolean;
  autoplay: boolean;
  controls: boolean;
  src: string;
  poster: string;

  addEventListener<K extends keyof ElementEventMap>(type: K, listener: (this: Element, ev: ElementEventMap[K]) => any, options?: AddEventListenerOptions | boolean): void;
  addEventListener(type: string, callback: EventListenerOrEventListenerObject | null, options?: AddEventListenerOptions | boolean): void;
  removeEventListener<K extends keyof ElementEventMap>(type: K, listener: (this: Element, ev: ElementEventMap[K]) => any, options?: EventListenerOptions | boolean): void;
  removeEventListener(type: string, callback: EventListenerOrEventListenerObject | null, options?: EventListenerOptions | boolean): void;
}

type InsertPosition = 'beforebegin' | 'afterbegin' | 'beforeend' | 'afterend';

/** 미디어 오류(`code` 는 언제나 4 = MEDIA_ERR_SRC_NOT_SUPPORTED). */
interface MediaError {
  readonly code: number;
  readonly message: string;
}

/** `Element` 의 다른 이름(전역 `HTMLElement === Element`). */
type HTMLElement = Element;
declare var HTMLElement: typeof Element;
/** 브라우저 코드 호환용 별칭(JSDoc `@type`). 실제로는 모두 `Element` 다. */
type HTMLInputElement = Element;
type HTMLMediaElement = Element;
type HTMLAudioElement = Element;
type HTMLVideoElement = Element;

interface CharacterData extends ChildNode {}

/** 글자를 가진 노드(지금은 `Text` 뿐). */
declare abstract class CharacterData extends Node {
  /** 글자. 바꾸면 그 글자를 보여 주는 요소가 다시 레이아웃된다. */
  get data(): string;
  set data(value: string | number | boolean | null | undefined);
  get nodeValue(): string;
  set nodeValue(value: string | null);
  get textContent(): string;
  set textContent(value: string | number | boolean | null | undefined);
  readonly length: number;
  readonly parentNode: Element | null;
  readonly ownerDocument: Document;
  /** 언제나 빈 목록. */
  readonly childNodes: NodeList<never>;
  readonly firstChild: null;
  readonly lastChild: null;
  cloneNode(deep?: boolean): this;
  substringData(offset: number, count: number): string;
  appendData(data: string): void;
  insertData(offset: number, data: string): void;
  deleteData(offset: number, count: number): void;
  replaceData(offset: number, count: number, data: string): void;
}

/** 텍스트 노드(`<label>안녕</label>` 의 글자). 원본 XML 의 공백뿐인 글자는 텍스트 노드가 되지 않는다. */
declare class Text extends CharacterData {
  /** `document.createTextNode(data)` 와 같다(문서에 붙지 않은 텍스트 노드). */
  constructor(data?: string);
  readonly nodeType: 3;
  readonly nodeName: '#text';
  /** offset 에서 둘로 나눈다: 뒤쪽이 새 텍스트 노드가 되어 바로 뒤에 들어가고, 그것을 돌려준다. */
  splitText(offset: number): Text;
  /** 이웃한 텍스트 노드들까지 이은 글자. */
  readonly wholeText: string;
}

interface DocumentFragment extends ParentNode {}

/** 문서 밖에서 노드를 모아 두는 곳. 문서에 넣으면 자식들이 옮겨지고 비워진다. */
declare class DocumentFragment extends Node {
  constructor();
  readonly nodeType: 11;
  readonly nodeName: '#document-fragment';
  get nodeValue(): null;
  set nodeValue(value: any);
  get textContent(): string;
  set textContent(value: string | number | boolean | null | undefined);
  readonly parentNode: null;
  readonly parentElement: null;
  readonly isConnected: false;
  readonly ownerDocument: Document;
  /** 요소만 든 배열(사본). */
  readonly children: Element[];
  appendChild<T extends Node>(node: T): T;
  insertBefore<T extends Node>(node: T, child: Node | null): T;
  removeChild<T extends Node>(child: T): T;
  append(...nodes: (Node | string)[]): void;
  prepend(...nodes: (Node | string)[]): void;
  replaceChildren(...nodes: (Node | string)[]): void;
  cloneNode(deep?: boolean): DocumentFragment;
  getElementById(elementId: string): Element | null;
}

/** `document.data`: 문서의 `{이름}` 바인딩에 값을 준다. 값은 JSON 으로 보내고, 읽으면 얼린 복사본이 나온다(고치지 말고 다시 대입한다). */
interface DocumentData {
  /** @returns false 면 같은 이름의 기본 제공·모드 값이 있어 거부됐다 */
  set(name: string, value: any): boolean;
  get(name: string): any;
  has(name: string): boolean;
  delete(name: string): boolean;
  keys(): string[];
  /** `document.data.coins = 120`, `delete document.data.coins`. 이름은 `영문 숫자 _ . -` 128자까지. */
  [name: string]: any;
}

interface ToastOptions {
  /** 기본 `info`. */
  type?: 'info' | 'success' | 'warn' | 'warning' | 'error' | (string & {});
  /** ms(기본 3000, 최대 30000). */
  duration?: number;
}

interface Document extends ParentNode, UiuxEventHandlers<Document> {}

/** 문서(`document`). 루트 요소는 `documentElement`(= `body`)이고, 전파 경로의 끝에 document 와 window 가 있다. */
declare abstract class Document extends Node {
  readonly nodeType: 9;
  readonly nodeName: '#document';
  get nodeValue(): null;
  set nodeValue(value: any);
  /** 언제나 null(쓰면 효과 없음). */
  get textContent(): null;
  set textContent(value: any);
  readonly parentNode: null;
  readonly parentElement: null;
  readonly ownerDocument: null;
  readonly isConnected: true;
  /** 루트 요소(`<screen>` 등). */
  readonly documentElement: Element;
  /** `documentElement` 와 같다. */
  readonly body: Element;
  readonly head: null;
  readonly readyState: 'complete';
  /** 포커스된 요소(없으면 루트). */
  readonly activeElement: Element;
  readonly children: HTMLCollection;
  readonly defaultView: typeof globalThis;
  /** `{이름}` 바인딩 값. */
  readonly data: DocumentData;
  /** 데이터 칸끼리 집고 놓는 가상 커서에 든 아이템(없으면 null). 화면이 닫히면 비워진다. */
  slotCursor: SlotItem;
  getElementById(elementId: string): Element | null;
  getElementsByClassName(classNames: string): HTMLCollection;
  getElementsByTagName(qualifiedName: string): HTMLCollection;
  /** 문서에 붙지 않은 새 요소. 막힌 태그(`script` `include` 등)는 `SecurityError`. */
  createElement(tagName: string): Element;
  createDocumentFragment(): DocumentFragment;
  createTextNode(data: string): Text;
  /** 옛 API: 빈 `Event` 를 돌려준다(생성자를 쓴다). */
  createEvent(eventInterface?: string): Event;
  normalize(): void;
  hasFocus(): boolean;
  /** 화면 오른쪽 위에 잠깐 뜨는 알림. `document.toast('저장했습니다', {type: 'success', duration: 2000})` */
  toast(text: string, options?: ToastOptions): void;
  addEventListener<K extends keyof DocumentEventMap>(type: K, listener: (this: Document, ev: DocumentEventMap[K]) => any, options?: AddEventListenerOptions | boolean): void;
  addEventListener(type: string, callback: EventListenerOrEventListenerObject | null, options?: AddEventListenerOptions | boolean): void;
  removeEventListener<K extends keyof DocumentEventMap>(type: K, listener: (this: Document, ev: DocumentEventMap[K]) => any, options?: EventListenerOptions | boolean): void;
  removeEventListener(type: string, callback: EventListenerOrEventListenerObject | null, options?: EventListenerOptions | boolean): void;
}

/** 이 스크립트의 문서. */
declare var document: Document;

/** 요소의 계산된 스타일(읽기 전용, 읽을 때마다 문서에서 가져온다). */
declare function getComputedStyle(element: Element): ComputedStyle;

// ---- MutationObserver ----

interface MutationObserverInit {
  childList?: boolean;
  attributes?: boolean;
  characterData?: boolean;
  subtree?: boolean;
  attributeOldValue?: boolean;
  characterDataOldValue?: boolean;
  attributeFilter?: string[];
}

declare class MutationRecord {
  readonly type: 'attributes' | 'characterData' | 'childList';
  readonly target: Node;
  readonly attributeName: string | null;
  readonly attributeNamespace: null;
  readonly oldValue: string | null;
  readonly addedNodes: Node[];
  readonly removedNodes: Node[];
  readonly previousSibling: null;
  readonly nextSibling: null;
}

/** 문서 변경 기록(스크립트가 바꾼 것, 위젯 값, 서버 동기화 모두)을 작업이 끝날 때 받는다. */
declare class MutationObserver {
  constructor(callback: (mutations: MutationRecord[], observer: MutationObserver) => void);
  /** options 에 childList, attributes, characterData 중 하나는 있어야 한다(없으면 TypeError). */
  observe(target: Node, options: MutationObserverInit): void;
  disconnect(): void;
  takeRecords(): MutationRecord[];
}

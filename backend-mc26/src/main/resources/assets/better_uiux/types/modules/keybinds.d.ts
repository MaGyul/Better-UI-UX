/**
 * 키 이름(options.txt 와 같다): `key.keyboard.w`, `key.keyboard.space`, `key.mouse.left` ...
 * `key.keyboard.unknown` 은 "할당 안 함".
 */
export type KeyName = `key.keyboard.${string}` | `key.mouse.${string}`;

/** 조작 키 하나. */
export interface Keybind {
    /** 동작 id(`key.jump`, `key.inventory` ...). */
    id: string;
    /** 동작의 보이는 이름. */
    label: string;
    /** 범주 id. */
    category: string;
    categoryLabel: string;
    /** 지금 키. */
    key: KeyName;
    /** 지금 키의 보이는 이름. */
    keyLabel: string;
    defaultKey: KeyName;
    isDefault: boolean;
    unbound: boolean;
    /** 다른 동작과 같은 키인가. */
    conflict: boolean;
}

/** 모든 조작 키(바닐라 조작 화면 순서: 범주, 이름). WRITE: 로컬 팩만(모듈 전체). */
export function list(): Keybind[];

/**
 * 키를 바꾸고 저장한다. 바뀐 항목을 돌려주고 `change` 이벤트도 보낸다. 모르는 동작이나 키 이름은 TypeError. WRITE: 로컬 팩만.
 * @example set('key.jump', 'key.keyboard.space')
 */
export function set(id: string, key: KeyName): Keybind;

/** 키를 기본값으로 되돌린다. 바뀐 항목을 돌려준다. WRITE: 로컬 팩만. */
export function reset(id: string): Keybind;

/** 모든 키를 기본값으로 되돌린다(`change` 이벤트는 `{all: true}`). WRITE: 로컬 팩만. */
export function resetAll(): void;

/**
 * 이 화면에서 다음에 누르는 키(또는 마우스 버튼)의 이름. Esc 는 `key.keyboard.unknown`(할당 해제).
 * 다른 `capture()` 나 `cancelCapture()` 를 부르면 앞의 것은 AbortError 로 거절된다. 키를 바꾸지는 않는다. WRITE: 로컬 팩만.
 */
export function capture(): Promise<KeyName>;

/** 기다리는 `capture()` 를 AbortError 로 끝낸다. WRITE: 로컬 팩만. */
export function cancelCapture(): void;

/** 이벤트 이름 → 내용. 이름은 대소문자를 가리지 않는다. */
export interface EventMap {
    /** 이 모듈로 바꾼 항목(`resetAll` 은 `{all: true}`). */
    change: Keybind | { all: true };
}

/** 이벤트 리스너를 단다. 리스너의 this 는 이 모듈. */
export function on<K extends keyof EventMap>(type: K, listener: (this: typeof import("uiux:keybinds"), e: EventMap[K]) => void): void;
export function on(type: string, listener: (this: typeof import("uiux:keybinds"), e: any) => void): void;
export function addEventListener<K extends keyof EventMap>(type: K, listener: (this: typeof import("uiux:keybinds"), e: EventMap[K]) => void): void;
export function addEventListener(type: string, listener: (this: typeof import("uiux:keybinds"), e: any) => void): void;
/** 한 번만 받는 리스너를 단다. */
export function once<K extends keyof EventMap>(type: K, listener: (this: typeof import("uiux:keybinds"), e: EventMap[K]) => void): void;
export function once(type: string, listener: (this: typeof import("uiux:keybinds"), e: any) => void): void;
/** 리스너를 뗀다(`once` 로 단 것도 원래 함수로 뗄 수 있다). */
export function off(type: string, listener: (e: any) => void): void;
export function removeEventListener(type: string, listener: (e: any) => void): void;
/** 이 이벤트(없으면 모든 이벤트)의 리스너를 모두 뗀다. */
export function removeAllListeners(type?: string): void;
export function removeAllEventListeners(type?: string): void;

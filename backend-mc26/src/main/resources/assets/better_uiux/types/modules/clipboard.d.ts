/** 시스템 클립보드의 글자(32768자까지 자른다). WRITE: 로컬 팩만. */
export function read(): string;

/** 클립보드에 글자를 넣는다(32768자까지, 넘으면 TypeError). WRITE: 로컬 팩만. */
export function write(text: string): void;

/** 이 모듈은 이벤트를 보내지 않는다(이벤트 메서드는 모든 모듈에 있다). */
export function on(type: string, listener: (this: typeof import("uiux:clipboard"), e: any) => void): void;
export function addEventListener(type: string, listener: (this: typeof import("uiux:clipboard"), e: any) => void): void;
export function once(type: string, listener: (this: typeof import("uiux:clipboard"), e: any) => void): void;
export function off(type: string, listener: (e: any) => void): void;
export function removeEventListener(type: string, listener: (e: any) => void): void;
/** 이 이벤트(없으면 모든 이벤트)의 리스너를 모두 뗀다. */
export function removeAllListeners(type?: string): void;
export function removeAllEventListeners(type?: string): void;

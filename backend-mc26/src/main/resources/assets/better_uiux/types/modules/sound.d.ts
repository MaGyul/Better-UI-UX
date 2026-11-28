/** `play()` 의 선택 값. */
export interface PlayOptions {
    /** 소리 크기 0~1(기본 1). */
    volume?: number;
    /** 높낮이 0.5~2(기본 1). */
    pitch?: number;
}

/**
 * UI 소리를 낸다(위치 없이 듣는 사람에게 바로). 리소스 팩의 소리도 이름으로 낼 수 있다.
 * 문서마다 1초에 20번까지(넘으면 QuotaExceededError).
 * @example play('minecraft:ui.button.click', {volume: 1, pitch: 1})
 */
export function play(id: Uiux.SoundId, opts?: PlayOptions): void;

/** 바닐라 버튼 클릭 소리. `play` 와 같은 횟수 제한을 받는다. */
export function click(): void;

/** 이 모듈은 이벤트를 보내지 않는다(이벤트 메서드는 모든 모듈에 있다). */
export function on(type: string, listener: (this: typeof import("uiux:sound"), e: any) => void): void;
export function addEventListener(type: string, listener: (this: typeof import("uiux:sound"), e: any) => void): void;
export function once(type: string, listener: (this: typeof import("uiux:sound"), e: any) => void): void;
export function off(type: string, listener: (e: any) => void): void;
export function removeEventListener(type: string, listener: (e: any) => void): void;
/** 이 이벤트(없으면 모든 이벤트)의 리스너를 모두 뗀다. */
export function removeAllListeners(type?: string): void;
export function removeAllEventListeners(type?: string): void;

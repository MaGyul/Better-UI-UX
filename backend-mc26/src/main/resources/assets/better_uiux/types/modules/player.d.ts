/** 걸린 상태 효과 하나. */
export interface Effect {
    /** 효과 id(`minecraft:speed`). */
    id: string;
    /** 보이는 이름. */
    name: string;
    /** 세기(0 = I 단계). */
    amplifier: number;
    /** 남은 시간(틱, 20틱 = 1초). */
    duration: number;
    /** 신호기 등에서 온 효과인가. */
    ambient: boolean;
}

/** 플레이어 상태. */
export interface PlayerInfo {
    name: string;
    uuid: string;
    health: number;
    maxHealth: number;
    /** 배고픔 0~20. */
    food: number;
    saturation: number;
    armor: number;
    /** 남은 숨(틱). */
    air: number;
    maxAir: number;
    /** 경험치 레벨. */
    level: number;
    /** 다음 레벨까지의 진행도 0~1. */
    xp: number;
    /** 게임 모드, 모르면 null. */
    gameMode: "survival" | "creative" | "adventure" | "spectator" | null;
    /** 고른 핫바 칸 0~8. */
    selectedSlot: number;
    /** 위치(소수 둘째 자리까지). */
    x: number;
    y: number;
    z: number;
    /** 바라보는 방향(도, 반올림). */
    yaw: number;
    pitch: number;
    /** 차원 id(`minecraft:overworld`). */
    dimension: string;
    effects: Effect[];
}

/** 지금 상태(읽을 때마다 새로 가져온다). 월드 밖이면 null. */
export const info: PlayerInfo | null;

/** 이벤트 이름 → 내용. 이름은 대소문자를 가리지 않는다. */
export interface EventMap {
    /** 상태가 바뀌었을 때(틱마다 확인). `info` 와 같은 모양. */
    change: PlayerInfo;
}

/** 이벤트 리스너를 단다. 리스너의 this 는 이 모듈. */
export function on<K extends keyof EventMap>(type: K, listener: (this: typeof import("uiux:player"), e: EventMap[K]) => void): void;
export function on(type: string, listener: (this: typeof import("uiux:player"), e: any) => void): void;
export function addEventListener<K extends keyof EventMap>(type: K, listener: (this: typeof import("uiux:player"), e: EventMap[K]) => void): void;
export function addEventListener(type: string, listener: (this: typeof import("uiux:player"), e: any) => void): void;
/** 한 번만 받는 리스너를 단다. */
export function once<K extends keyof EventMap>(type: K, listener: (this: typeof import("uiux:player"), e: EventMap[K]) => void): void;
export function once(type: string, listener: (this: typeof import("uiux:player"), e: any) => void): void;
/** 리스너를 뗀다(`once` 로 단 것도 원래 함수로 뗄 수 있다). */
export function off(type: string, listener: (e: any) => void): void;
export function removeEventListener(type: string, listener: (e: any) => void): void;
/** 이 이벤트(없으면 모든 이벤트)의 리스너를 모두 뗀다. */
export function removeAllListeners(type?: string): void;
export function removeAllEventListeners(type?: string): void;

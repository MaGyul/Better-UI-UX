type Span = import("uiux:text").Span;

/** 보스바 하나. */
export interface BossBar {
    name: string;
    nameSpans: Span[];
    /** 채워진 정도 0~1. */
    progress: number;
    color: "pink" | "blue" | "red" | "green" | "yellow" | "purple" | "white";
    /** 눈금 모양. */
    overlay: "progress" | "notched_6" | "notched_10" | "notched_12" | "notched_20";
}

/** 사이드바(스코어보드)의 줄 하나. */
export interface SidebarEntry {
    name: string;
    nameSpans: Span[];
    score: number;
}

/** 사이드바(스코어보드). 줄은 점수가 높은 것부터 15개까지. */
export interface Sidebar {
    title: string;
    titleSpans: Span[];
    entries: SidebarEntry[];
}

/** 탭 목록의 플레이어 하나. */
export interface TabListEntry {
    name: string;
    /** 탭 목록에 보이는 이름(따로 없으면 name). */
    displayName: string;
    /** 지연(ms). */
    latency: number;
    gameMode: "survival" | "creative" | "adventure" | "spectator" | null;
}

/** 핫바. */
export interface Hotbar {
    /** 고른 칸 0~8. */
    selected: number;
    /** 9칸의 아이템(빈 칸은 null). */
    slots: (import("uiux:item").ItemInfo | null)[];
}

/** 지금 보이는 제목. */
export interface TitleInfo {
    title: Span[];
    /** 부제목(없으면 null). */
    subtitle: Span[] | null;
}

/** 그려진 적 있는 HUD 레이어 id(`minecraft:hotbar` ...). */
export function layers(): string[];

/** 지금 숨겨진 레이어 id. */
export function hidden(): string[];

/**
 * HUD 레이어(바닐라 또는 모드)를 숨긴다. 이 화면이 닫히면 저절로 다시 보인다. 잘못된 id 는 TypeError. WRITE: 로컬 팩만.
 * @returns 숨겼으면 true. 그려진 적도 없고 로더도 모르는 레이어(없는 모드의 레이어 등)는 숨기지 않고 false.
 */
export function hide(layer: string): boolean;

/** `hide` 로 숨긴 레이어를 다시 보인다. WRITE: 로컬 팩만. */
export function show(layer: string): void;

/** 보스바 목록. */
export function bossbars(): BossBar[];

/** 사이드바. 없거나 월드 밖이면 null. */
export function sidebar(): Sidebar | null;

/** 탭 목록(서버 밖이면 빈 목록). */
export function tabList(): TabListEntry[];

/** 핫바. 월드 밖이면 null. */
export function hotbar(): Hotbar | null;

/** 지금 보이는 제목. 없으면 null. */
export function title(): TitleInfo | null;

/** 지금 보이는 액션바 메시지(조각 목록). 없으면 null. */
export function actionbar(): Span[] | null;

/** 이벤트 이름 → 내용. 이름은 대소문자를 가리지 않는다. 틱마다 확인한다. */
export interface EventMap {
    /** 제목이 바뀌었을 때(사라지면 null). */
    title: TitleInfo | null;
    /** 액션바가 바뀌었을 때(사라지면 null). */
    actionbar: Span[] | null;
}

/** 이벤트 리스너를 단다. 리스너의 this 는 이 모듈. */
export function on<K extends keyof EventMap>(type: K, listener: (this: typeof import("uiux:hud"), e: EventMap[K]) => void): void;
export function on(type: string, listener: (this: typeof import("uiux:hud"), e: any) => void): void;
export function addEventListener<K extends keyof EventMap>(type: K, listener: (this: typeof import("uiux:hud"), e: EventMap[K]) => void): void;
export function addEventListener(type: string, listener: (this: typeof import("uiux:hud"), e: any) => void): void;
/** 한 번만 받는 리스너를 단다. */
export function once<K extends keyof EventMap>(type: K, listener: (this: typeof import("uiux:hud"), e: EventMap[K]) => void): void;
export function once(type: string, listener: (this: typeof import("uiux:hud"), e: any) => void): void;
/** 리스너를 뗀다(`once` 로 단 것도 원래 함수로 뗄 수 있다). */
export function off(type: string, listener: (e: any) => void): void;
export function removeEventListener(type: string, listener: (e: any) => void): void;
/** 이 이벤트(없으면 모든 이벤트)의 리스너를 모두 뗀다. */
export function removeAllListeners(type?: string): void;
export function removeAllEventListeners(type?: string): void;

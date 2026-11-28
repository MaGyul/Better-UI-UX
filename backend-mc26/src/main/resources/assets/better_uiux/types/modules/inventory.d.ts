type ItemInfo = import("uiux:item").ItemInfo;

/** 메뉴의 슬롯 하나. */
export interface SlotInfo {
    /** 메뉴 안 슬롯 번호(다른 함수에 넘긴다). */
    index: number;
    /** 플레이어 인벤토리 칸인가, 컨테이너(상자 등) 칸인가. */
    container: "player" | "menu";
    /** 그 컨테이너 안의 칸 번호. */
    containerSlot: number;
    active: boolean;
    /** 빈 칸이면 null. */
    item: ItemInfo | null;
}

/** 지금 열린 메뉴. */
export interface MenuInfo {
    /** 메뉴 종류 id(`minecraft:inventory`, `minecraft:generic_9x3` ...). 모르면 null. */
    type: string | null;
    /** 화면 제목. */
    title: string;
    containerId: number;
    /** 슬롯 개수. */
    size: number;
    slots: SlotInfo[];
}

/** 화로류의 진행도. */
export interface FurnaceProgress {
    lit: boolean;
    /** 굽기 진행도 0~1. */
    burn: number;
    /** 남은 연료 0~1. */
    fuel: number;
}

/** 슬롯 클릭 방식. */
export type ClickMode = "pickup" | "quick_move" | "swap" | "clone" | "throw" | "pickup_all";

/** 지금 열린 메뉴(인벤토리, 상자 ...). 없으면 null. READ: 서버 팩 화면과 HUD 도 읽을 수 있다. */
export function menu(): MenuInfo | null;

/** 슬롯 하나의 아이템(빈 칸이면 null). 메뉴가 없으면 InvalidStateError, 없는 번호는 TypeError. READ. */
export function slot(index: number): ItemInfo | null;

/** 커서에 든 아이템(없으면 null). READ. */
export function carried(): ItemInfo | null;

/** 화로류의 진행도. 다른 메뉴는 null. READ. */
export function progress(): FurnaceProgress | null;

/**
 * 슬롯을 누른다.
 * @param button 0(왼쪽)/1(오른쪽), swap 이면 핫바 번호 0~8(기본 0)
 * @param mode 클릭 방식(기본 pickup)
 * WRITE: 로컬 팩만, 그리고 지금 열린 화면의 문서이거나 플레이어가 방금(5초 안) 조작한 문서만. 아니면(HUD 스크립트 등) NotAllowedError.
 * 사용자 동작 없이 스크립트가 연 화면(HUD 의 `game.openScreen` 등)은 지금 화면이어도 플레이어가 방금 조작했을 때만 된다.
 */
export function click(index: number, button?: number, mode?: ClickMode): void;

/** Shift+클릭처럼 옮긴다(`click(index, 0, "quick_move")`). WRITE: `click` 과 같은 규칙. */
export function quickMove(index: number): void;

/** 슬롯의 아이템을 버린다(all 이면 한 묶음, 아니면 하나). WRITE: `click` 과 같은 규칙. */
export function drop(index: number, all?: boolean): void;

/** 컨테이너를 닫는다(플레이어 인벤토리면 화면을 닫는다). Esc 처럼 서버에서도 닫고, 커서·2x2 제작 칸의 아이템은 인벤토리로 돌아간다. WRITE: `click` 과 같은 규칙. */
export function close(): void;

/** 이벤트 이름 → 내용. 이름은 대소문자를 가리지 않는다. 틱마다 확인한다. */
export interface EventMap {
    /** 슬롯의 아이템이 바뀌었을 때. */
    slot: { index: number; item: ItemInfo | null };
    /** 커서에 든 아이템이 바뀌었을 때. */
    carried: { item: ItemInfo | null };
    /** 화로류의 진행도가 바뀌었을 때. */
    progress: FurnaceProgress;
}

/** 이벤트 리스너를 단다. 리스너의 this 는 이 모듈. */
export function on<K extends keyof EventMap>(type: K, listener: (this: typeof import("uiux:inventory"), e: EventMap[K]) => void): void;
export function on(type: string, listener: (this: typeof import("uiux:inventory"), e: any) => void): void;
export function addEventListener<K extends keyof EventMap>(type: K, listener: (this: typeof import("uiux:inventory"), e: EventMap[K]) => void): void;
export function addEventListener(type: string, listener: (this: typeof import("uiux:inventory"), e: any) => void): void;
/** 한 번만 받는 리스너를 단다. */
export function once<K extends keyof EventMap>(type: K, listener: (this: typeof import("uiux:inventory"), e: EventMap[K]) => void): void;
export function once(type: string, listener: (this: typeof import("uiux:inventory"), e: any) => void): void;
/** 리스너를 뗀다(`once` 로 단 것도 원래 함수로 뗄 수 있다). */
export function off(type: string, listener: (e: any) => void): void;
export function removeEventListener(type: string, listener: (e: any) => void): void;
/** 이 이벤트(없으면 모든 이벤트)의 리스너를 모두 뗀다. */
export function removeAllListeners(type?: string): void;
export function removeAllEventListeners(type?: string): void;

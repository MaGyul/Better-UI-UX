/**
 * 아이템 하나의 정보. `uiux:inventory`, `uiux:hud`, `uiux:advancements` 가 주는 아이템도 이 모양이다(빈 칸은 null).
 */
export interface ItemInfo {
    /** 아이템 id(`minecraft:diamond_sword`). */
    id: Uiux.ItemId;
    count: number;
    /** 보이는 이름(서식 없는 글자). */
    name: string;
    nameSpans: import("uiux:text").Span[];
    /** 툴팁 줄들. 줄마다 조각 목록. */
    tooltip: import("uiux:text").Span[][];
    /** 닳은 정도(내구도가 없으면 0). */
    damage: number;
    /** 최대 내구도(내구도가 없으면 0). */
    maxDamage: number;
    /** 마법 부여 반짝임이 있는가. */
    enchanted: boolean;
    rarity: "common" | "uncommon" | "rare" | "epic";
    /** 한 칸에 쌓을 수 있는 최대 개수. */
    maxStack: number;
}

/**
 * 아이템 id 의 기본 아이템 정보. 없는 id 면 TypeError.
 * @param count 개수(1~99, 기본 1)
 * @example describe('minecraft:diamond_sword')
 */
export function describe(id: Uiux.ItemId, count?: number): ItemInfo;

/** 아이템 id 가 있는가. */
export function exists(id: Uiux.ItemId): boolean;

/** 이 모듈은 이벤트를 보내지 않는다(이벤트 메서드는 모든 모듈에 있다). */
export function on(type: string, listener: (this: typeof import("uiux:item"), e: any) => void): void;
export function addEventListener(type: string, listener: (this: typeof import("uiux:item"), e: any) => void): void;
export function once(type: string, listener: (this: typeof import("uiux:item"), e: any) => void): void;
export function off(type: string, listener: (e: any) => void): void;
export function removeEventListener(type: string, listener: (e: any) => void): void;
/** 이 이벤트(없으면 모든 이벤트)의 리스너를 모두 뗀다. */
export function removeAllListeners(type?: string): void;
export function removeAllEventListeners(type?: string): void;

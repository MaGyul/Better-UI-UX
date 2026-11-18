/** 발전과제 하나. */
export interface Advancement {
    /** 발전과제 id(`minecraft:story/root`). 탭의 id 는 `tree()` 에 넘긴다. */
    id: string;
    /** 부모 발전과제 id(뿌리면 null). */
    parent: string | null;
    /** 탭 뿌리에서의 깊이(뿌리 = 0). */
    depth: number;
    title: string;
    description: string;
    /** 아이콘 아이템(`uiux:item` 과 같은 모양). */
    icon: import("uiux:item").ItemInfo | null;
    /** 테두리 모양. */
    frame: "task" | "goal" | "challenge";
    done: boolean;
    /** 진행도 0~1. */
    percent: number;
    /** 진행 글자("3/10" 등). 없으면 null. */
    progressText: string | null;
}

/** 탭(뿌리 발전과제) 목록. 서버가 보내 준 것만 보인다(서버 밖이면 빈 목록). */
export function tabs(): Advancement[];

/**
 * 탭 하나의 발전과제(위에서 아래, 부모 다음에 자식, 2000개까지). 모르는 탭은 TypeError.
 * 숨김 발전과제는 이룰 때까지 빠진다.
 */
export function tree(tab: string): Advancement[];

/** 이 모듈은 이벤트를 보내지 않는다(이벤트 메서드는 모든 모듈에 있다). */
export function on(type: string, listener: (this: typeof import("uiux:advancements"), e: any) => void): void;
export function addEventListener(type: string, listener: (this: typeof import("uiux:advancements"), e: any) => void): void;
export function once(type: string, listener: (this: typeof import("uiux:advancements"), e: any) => void): void;
export function off(type: string, listener: (e: any) => void): void;
export function removeEventListener(type: string, listener: (e: any) => void): void;
/** 이 이벤트(없으면 모든 이벤트)의 리스너를 모두 뗀다. */
export function removeAllListeners(type?: string): void;
export function removeAllEventListeners(type?: string): void;

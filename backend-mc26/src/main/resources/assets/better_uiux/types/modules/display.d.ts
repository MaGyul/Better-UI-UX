/** 자리와 방향. 각도는 도 단위이고, yaw 는 플레이어와 같다(0 이면 남쪽을 본다). */
export interface Place {
    x?: number;
    y?: number;
    z?: number;
    yaw?: number;
    pitch?: number;
    /** 차원 id(`minecraft:the_nether` ...). 그 차원에 있을 때만 보인다. */
    dimension?: string;
}

/** `show()` 의 선택 값. `x`, `y`, `z` 를 모두 적거나 `entity` 를 적는다(둘 다는 안 된다). */
export interface ShowOptions extends Place {
    /** 따라갈 엔티티: UUID 또는 플레이어 이름. 이 클라이언트가 아는 엔티티만. */
    entity?: string;
    /** 엔티티의 발에서 떨어진 만큼(블록). */
    offset?: {x?: number; y?: number; z?: number};
    /** 문서의 너비 1~1024(기본 160). 월드에서는 40 이 한 블록이다. */
    width?: number;
    /** 문서의 높이 1~1024(기본 90). */
    height?: number;
    /** 카메라 쪽으로 도는 축(기본 `fixed`: 돌지 않는다). */
    billboard?: "fixed" | "vertical" | "horizontal" | "center";
    /** 보이는 거리(블록, 기본 64). */
    viewRange?: number;
    /** 어두운 곳에서도 밝게(기본 false). */
    fullBright?: boolean;
    /** 여는 값. 문서에서 `{params.이름}` 으로 읽는다. */
    params?: Record<string, string | number | boolean | null>;
    /** 이 표시물만의 값. 그 문서의 `document.data` 가 되고 `{이름}` 으로 읽는다. 주면 문서를 다른 표시물과 나눠 쓰지 않는다. */
    data?: Record<string, any>;
}

/** 월드에 놓은 표시물 하나. 닫힌 뒤에 부른 메서드는 아무 일도 하지 않는다. */
export interface Display {
    /** 놓을 때 준 화면 id 나 경로. */
    readonly screen: string;
    /** 닫혔는가: `close()` 했거나, 월드를 나갔거나, 따라갈 엔티티가 없거나 없어졌다. */
    readonly closed: boolean;
    /** 옮긴다. 적지 않은 것은 그대로다. 엔티티를 따라가고 있었으면 그 자리에 멈춘다. */
    move(place: Place): void;
    /**
     * 표시물 문서의 `document.data` 를 바꾼다. `show()` 에 `data` 를 준 표시물만(아니면 InvalidStateError).
     * @example sign.set('price', 130); sign.set({price: 130, stock: 2});
     */
    set(name: string, value: any): void;
    set(values: Record<string, any>): void;
    /** 치운다. */
    close(): void;
}

/** 이 문서를 보이는 표시물. */
export interface SelfInfo {
    screen: string;
    width: number;
    height: number;
    x: number;
    y: number;
    z: number;
    dimension: string;
    /** 보는 사람의 눈까지의 거리(블록). */
    distance: number;
    /** 조금 전까지 화면에 보였는가. */
    visible: boolean;
    /** 따라가는 엔티티. 정해진 자리에 있거나 서버가 놓은 표시물이면 null. */
    entity: {uuid: string; name: string; type: string} | null;
}

/**
 * 월드에 UI 를 놓는다. 이 문서가 닫히면 함께 닫힌다. 문서마다 64개까지(넘으면 QuotaExceededError).
 * 월드 밖이나 표시물 안의 스크립트에서는 InvalidStateError. WRITE: 로컬 팩만.
 * @param screen 화면 id(`mypack:sign`) 또는 이 문서 기준의 경로(`./sign.uiml`)
 * @example const sign = show('./sign.uiml', {x: 10.5, y: 65, z: -3.5, data: {price: 120}});
 */
export function show(screen: string, options: ShowOptions): Display;

/** 이 문서를 보이는 표시물(여럿이면 가장 가까운 것). 표시물 안의 문서가 아니면 null. 읽을 때마다 새로 묻는다. */
export const self: SelfInfo | null;

/** 이 모듈은 이벤트를 보내지 않는다(이벤트 메서드는 모든 모듈에 있다). */
export function on(type: string, listener: (this: typeof import("uiux:display"), e: any) => void): void;
export function addEventListener(type: string, listener: (this: typeof import("uiux:display"), e: any) => void): void;
export function once(type: string, listener: (this: typeof import("uiux:display"), e: any) => void): void;
export function off(type: string, listener: (e: any) => void): void;
export function removeEventListener(type: string, listener: (e: any) => void): void;
/** 이 이벤트(없으면 모든 이벤트)의 리스너를 모두 뗀다. */
export function removeAllListeners(type?: string): void;
export function removeAllEventListeners(type?: string): void;

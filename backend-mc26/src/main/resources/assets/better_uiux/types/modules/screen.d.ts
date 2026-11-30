/** 이 화면의 정보. */
export interface ScreenInfo {
    /** 이 화면의 id(`packs:x/y`). 화면이 열려 있지 않으면 null. */
    id: string | null;
    /** 대신하고 있는 원래 화면의 id(`minecraft:title` ...). 대체 화면이 아니면 null. */
    replaces: string | null;
    title: string;
    /** 화면 크기(GUI 좌표 px). */
    width: number;
    height: number;
    /** 게임을 멈추는 화면인가. */
    pause: boolean;
    /** 이 문서가 지금 화면에 열려 있는가. */
    open: boolean;
    /** 이 화면을 연 서버가 넘긴 값(`ServerSync.open(player, id, params)`). 없으면 빈 객체. */
    params: Record<string, string | number | boolean | null>;
}

/** 다른 모드가 원래 화면에 붙인 위젯(외래 위젯). */
export interface ForeignWidget {
    /** `press()` 에 넘길 번호. */
    id: number;
    /** 위젯을 붙인 모드 id. */
    mod: string;
    kind: "checkbox" | "slider" | "edit" | "button" | "other";
    text: string;
    /** 위젯 글자의 번역 키(번역 글자가 아니면 ''). */
    key: string;
    active: boolean;
    x: number;
    y: number;
    width: number;
    height: number;
}

/** 원래 화면의 위젯 하나(`vanilla="index:n"` 의 n 이 index). */
export interface VanillaWidget {
    index: number;
    /** 자바 클래스 이름. */
    type: string;
    kind: "list" | "slider" | "edit" | "checkbox" | "cycle" | "icon" | "button" | "text" | "other";
    /** 위젯 글자의 번역 키(번역 글자가 아니면 ''). */
    key: string;
    text: string;
    active: boolean;
    visible: boolean;
    x: number;
    y: number;
    width: number;
    height: number;
    /** 이 위젯이 든 목록 위젯의 index(목록 밖이면 -1). */
    list: number;
    /** 이 위젯이 든 목록 줄의 index(줄 밖이면 -1). */
    entry: number;
    /** 슬라이더의 위치 0~1(슬라이더만). */
    value?: number;
}

/** 원래 화면 목록의 줄 하나(`vanilla="entry:n"` 의 n 이 index). */
export interface VanillaEntry {
    index: number;
    /** 자바 클래스 이름. */
    type: string;
    /** 줄이 든 목록 위젯의 index(-1 = 모름). */
    list: number;
    /** 줄의 이름(읽지 못하면 null). */
    label: string | null;
    x: number;
    y: number;
    width: number;
    height: number;
}

/** `vanilla()` 의 결과. */
export interface VanillaDescription {
    widgets: VanillaWidget[];
    entries: VanillaEntry[];
}

/** `vanillaValue()` 가 주는 값: 글자, 숫자, 참/거짓, 열거형 이름, 아이템 id, 목록(두 단계까지). 그 밖은 null. */
export type VanillaValue = string | number | boolean | null | VanillaValue[];

/** 이 화면의 정보(읽을 때마다 새로 가져온다). */
export const info: ScreenInfo;
/** 이 화면의 id(`info.id`). */
export const id: string | null;
/** 대신하고 있는 원래 화면의 id(`minecraft:title` ...). 대체 화면이 아니면 null. */
export const replaces: string | null;
/** 화면 너비(GUI 좌표 px). */
export const width: number;
/** 화면 높이(GUI 좌표 px). */
export const height: number;
/** 이 화면을 연 서버가 넘긴 값(`info.params`). 문서에서는 `{params.키}`. */
export const params: Record<string, string | number | boolean | null>;

/** 원래 화면이 닫히던 대로 닫는다(부모 화면으로, 게임으로). 화면이 닫혀 있으면 InvalidStateError. */
export function back(): void;

/** 화면을 닫는다(게임으로, 월드 밖이면 타이틀 화면으로). 컨테이너가 열려 있으면 Esc 처럼 서버에서도 닫고, 커서·2x2 제작 칸의 아이템은 인벤토리로 돌아간다. */
export function close(): void;

/**
 * 다른 화면을 연다: 팩 화면 id(`packs:x/y`) 또는 이 문서 기준 상대 경로(`'./other.uiml'`). 닫으면 이 화면으로 돌아온다.
 */
export function open(ref: string): void;

/** 다른 모드가 원래 화면에 붙인 위젯 목록. */
export function foreignWidgets(): ForeignWidget[];

/** 대체한 원래 화면의 위젯과 목록 줄. 대체 화면이 아니면 null. */
export function vanilla(): VanillaDescription | null;

/**
 * 원래 화면의 값 하나. 경로는 필드/메서드 이름을 점으로 잇는다. 값의 모양은 경로마다 달라 `any` 로 둔다({@link VanillaValue} 중 하나).
 * @example vanillaValue('tabs.size'); vanillaValue('tabs.0.type'); vanillaValue('selectedTab.title')
 */
export function vanillaValue(path: string): any;

/** 외래 위젯 하나를 누른다(id 는 `foreignWidgets()` 의 id). 눌렀으면 true. WRITE: 로컬 팩만. */
export function press(id: number): boolean;

/** 이벤트 이름 → 내용. 이름은 대소문자를 가리지 않는다. */
export interface EventMap {
    /** 화면 크기가 바뀌었을 때. */
    resize: { width: number; height: number };
    /** 외래 위젯 목록이 바뀌었을 때(창 크기 변경 등). 새 목록. */
    foreign: ForeignWidget[];
    /** 원래 화면의 위젯·목록 줄 구성이 바뀌었을 때(목록을 다 읽음, 서버 추가 등). `vanilla()` 로 다시 읽는다. 내용은 빈 객체. */
    vanilla: {};
}

/** 이벤트 리스너를 단다. 리스너의 this 는 이 모듈. */
export function on<K extends keyof EventMap>(type: K, listener: (this: typeof import("uiux:screen"), e: EventMap[K]) => void): void;
export function on(type: string, listener: (this: typeof import("uiux:screen"), e: any) => void): void;
export function addEventListener<K extends keyof EventMap>(type: K, listener: (this: typeof import("uiux:screen"), e: EventMap[K]) => void): void;
export function addEventListener(type: string, listener: (this: typeof import("uiux:screen"), e: any) => void): void;
/** 한 번만 받는 리스너를 단다. */
export function once<K extends keyof EventMap>(type: K, listener: (this: typeof import("uiux:screen"), e: EventMap[K]) => void): void;
export function once(type: string, listener: (this: typeof import("uiux:screen"), e: any) => void): void;
/** 리스너를 뗀다(`once` 로 단 것도 원래 함수로 뗄 수 있다). */
export function off(type: string, listener: (e: any) => void): void;
export function removeEventListener(type: string, listener: (e: any) => void): void;
/** 이 이벤트(없으면 모든 이벤트)의 리스너를 모두 뗀다. */
export function removeAllListeners(type?: string): void;
export function removeAllEventListeners(type?: string): void;

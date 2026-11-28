/** 옵션 범주(바닐라 하위 화면의 목록). */
export type Category = "video" | "sound" | "chat" | "mouse" | "accessibility" | "font";

/**
 * 옵션 키: `Options` 의 필드 이름(`renderDistance`, `fov`, `entityShadows` ...) 또는 소리 크기 `sound:<소리 종류>`(`sound:master` ...).
 */
export type OptionKey =
    | "sound:master" | "sound:music" | "sound:record" | "sound:weather" | "sound:block" | "sound:hostile"
    | "sound:neutral" | "sound:player" | "sound:ambient" | "sound:voice" | "sound:ui"
    | (string & {});

/** enum 항목의 고를 수 있는 값 하나. */
export interface OptionValue {
    index: number;
    label: string;
}

/**
 * 옵션 항목 하나. type 에 따라 value 의 뜻이 다르다:
 * boolean(true/false), enum(values 의 번호), range(정수, min~max), slider(실제 값, slider 는 0~1 위치), other(글자).
 */
export interface OptionItem {
    key: string;
    /** 옵션 이름. */
    caption: string;
    /** 버튼에 보이는 글자(enum/boolean 은 "이름: 값"). */
    label: string;
    /** 값만의 글자(enum/boolean 만). */
    valueLabel?: string;
    type: "boolean" | "enum" | "range" | "slider" | "other";
    value: boolean | number | string;
    /** 고를 수 있는 값(enum/boolean 만). */
    values?: OptionValue[];
    /** range 의 범위. */
    min?: number;
    max?: number;
    /** 슬라이더 위치 0~1(range/slider 만). */
    slider?: number;
    /** 설명(없으면 null). */
    tooltip: string | null;
    /** video 범주의 묶음. */
    group?: "quality" | "display" | "preference";
}

/** 게임 언어 하나. */
export interface Language {
    /** 언어 코드(`en_us`, `ko_kr`). */
    code: string;
    name: string;
    region: string;
    /** 보이는 이름("이름 (지역)"). */
    label: string;
    selected: boolean;
}

/** 리소스 팩 하나. */
export interface ResourcePack {
    id: string;
    title: string;
    description: string;
    compatible: boolean;
    /** 끌 수 없는 팩. */
    required: boolean;
    /** 순서를 옮길 수 없는 팩. */
    fixed: boolean;
}

/** `resourcePacks()` 의 결과. */
export interface ResourcePacks {
    available: ResourcePack[];
    /** 켜진 팩 id(아래 → 위 순서). */
    selected: string[];
}

/** 스킨 부위 id. */
export type ModelPartId = "cape" | "jacket" | "left_sleeve" | "right_sleeve" | "left_pants_leg" | "right_pants_leg" | "hat";

/** 스킨 부위 하나. */
export interface ModelPart {
    id: ModelPartId;
    label: string;
    enabled: boolean;
}

/** 범주 목록: [{id, title}]. WRITE: 로컬 팩만(모듈 전체). */
export function categories(): { id: Category; title: string }[];

/** 범주의 항목들(바닐라 화면과 같은 순서). 모르는 범주는 TypeError. WRITE: 로컬 팩만. */
export function list(category: Category): OptionItem[];

/** 옵션 하나. 모르는 키는 TypeError. WRITE: 로컬 팩만. */
export function get(key: OptionKey): OptionItem;

/**
 * 값을 바꾼다(게임에 바로 적용된다): boolean 은 true/false, enum 은 번호, range 는 정수, slider 는 실제 값.
 * 바뀐 항목을 돌려주고 `change` 이벤트도 보낸다. WRITE: 로컬 팩만.
 */
export function set(key: OptionKey, value: boolean | number): OptionItem;

/** boolean/enum 을 다음 값으로(dir 이 음수면 앞 값으로). 바뀐 항목을 돌려준다. WRITE: 로컬 팩만. */
export function cycle(key: OptionKey, dir?: number): OptionItem;

/** range/slider 를 0~1 위치로 정한다. 바뀐 항목을 돌려준다. WRITE: 로컬 팩만. */
export function setSlider(key: OptionKey, pos: number): OptionItem;

/** options.txt 에 저장한다(대체한 옵션 화면은 닫힐 때 바닐라처럼 저장된다). WRITE: 로컬 팩만. */
export function save(): void;

/** 언어 목록. WRITE: 로컬 팩만. */
export function languages(): Language[];

/** 언어를 바꾸고 리소스를 다시 읽는다. 다 읽으면 true 로 풀린다. WRITE: 로컬 팩만. */
export function setLanguage(code: string): Promise<true>;

/** 리소스 팩 목록과 켜진 팩. WRITE: 로컬 팩만. */
export function resourcePacks(): ResourcePacks;

/**
 * 켤 리소스 팩(아래 → 위 순서)을 정하고 다시 읽는다. 필수 팩은 늘 켜진다.
 * 다 읽으면 true, 바뀐 것이 없으면 false 로 풀린다. WRITE: 로컬 팩만.
 */
export function setResourcePacks(ids: Iterable<string> | ArrayLike<string>): Promise<boolean>;

/** 스킨 부위 목록. WRITE: 로컬 팩만. */
export function modelParts(): ModelPart[];

/** 스킨 부위를 켜고 끈다. WRITE: 로컬 팩만. */
export function setModelPart(id: ModelPartId, on: boolean): void;

/** 이벤트 이름 → 내용. 이름은 대소문자를 가리지 않는다. */
export interface EventMap {
    /** 이 모듈로(`set`/`cycle`/`setSlider`) 바꾼 항목. */
    change: OptionItem;
}

/** 이벤트 리스너를 단다. 리스너의 this 는 이 모듈. */
export function on<K extends keyof EventMap>(type: K, listener: (this: typeof import("uiux:options"), e: EventMap[K]) => void): void;
export function on(type: string, listener: (this: typeof import("uiux:options"), e: any) => void): void;
export function addEventListener<K extends keyof EventMap>(type: K, listener: (this: typeof import("uiux:options"), e: EventMap[K]) => void): void;
export function addEventListener(type: string, listener: (this: typeof import("uiux:options"), e: any) => void): void;
/** 한 번만 받는 리스너를 단다. */
export function once<K extends keyof EventMap>(type: K, listener: (this: typeof import("uiux:options"), e: EventMap[K]) => void): void;
export function once(type: string, listener: (this: typeof import("uiux:options"), e: any) => void): void;
/** 리스너를 뗀다(`once` 로 단 것도 원래 함수로 뗄 수 있다). */
export function off(type: string, listener: (e: any) => void): void;
export function removeEventListener(type: string, listener: (e: any) => void): void;
/** 이 이벤트(없으면 모든 이벤트)의 리스너를 모두 뗀다. */
export function removeAllListeners(type?: string): void;
export function removeAllEventListeners(type?: string): void;

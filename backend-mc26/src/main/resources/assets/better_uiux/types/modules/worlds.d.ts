/** 싱글플레이 월드 하나. */
export interface WorldInfo {
    /** 월드 폴더 이름(다른 함수에 넘기는 id). */
    id: string;
    /** 표시 이름. */
    name: string;
    /** 마지막으로 한 시각(ms, Unix 시각). */
    lastPlayed: number;
    gameMode: "survival" | "creative" | "adventure" | "spectator";
    gameModeLabel: string;
    hardcore: boolean;
    /** 치트(명령어) 허용. */
    commands: boolean;
    /** 월드를 만든 버전 이름. */
    version: string;
    /** 바닐라 목록의 둘째 줄 글자. */
    info: string;
    locked: boolean;
    compatible: boolean;
    experimental: boolean;
    needsConversion: boolean;
    canEdit: boolean;
    canDelete: boolean;
    /** `<image src>` 에 쓸 아이콘 텍스처 id(없으면 null). */
    icon: string | null;
}

/** 월드 목록(최근에 한 것 먼저). WRITE: 로컬 팩만(모듈 전체). */
export function list(): Promise<WorldInfo[]>;

/** 월드에 들어간다. 없는 id 는 TypeError. WRITE: 로컬 팩만. */
export function play(id: string): void;

/** 바닐라 월드 생성 화면을 연다(닫으면 지금 화면으로). WRITE: 로컬 팩만. */
export function create(): void;

/** 바닐라 월드 편집 화면을 연다. WRITE: 로컬 팩만. */
export function edit(id: string): void;

/** 표시 이름을 바꾼다(1~128자). WRITE: 로컬 팩만. */
export function rename(id: string, name: string): Promise<true>;

/** 백업을 만든다. 백업 파일 크기(바이트)로 풀린다. WRITE: 로컬 팩만. */
export function backup(id: string): Promise<number>;

/** 월드를 지운다. 되돌릴 수 없고 확인 창도 없다(화면이 먼저 물어봐야 한다). WRITE: 로컬 팩만. */
function _delete(id: string): Promise<true>;
export { _delete as delete };

/** 이 모듈은 이벤트를 보내지 않는다(이벤트 메서드는 모든 모듈에 있다). */
export function on(type: string, listener: (this: typeof import("uiux:worlds"), e: any) => void): void;
export function addEventListener(type: string, listener: (this: typeof import("uiux:worlds"), e: any) => void): void;
export function once(type: string, listener: (this: typeof import("uiux:worlds"), e: any) => void): void;
export function off(type: string, listener: (e: any) => void): void;
export function removeEventListener(type: string, listener: (e: any) => void): void;
/** 이 이벤트(없으면 모든 이벤트)의 리스너를 모두 뗀다. */
export function removeAllListeners(type?: string): void;
export function removeAllEventListeners(type?: string): void;

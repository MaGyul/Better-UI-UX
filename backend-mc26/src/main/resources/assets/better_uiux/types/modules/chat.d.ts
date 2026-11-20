/** 채팅 메시지 하나. */
export interface ChatMessage {
    /** 서식 없는 글자. */
    text: string;
    spans: import("uiux:text").Span[];
    /** 원문 JSON 텍스트 컴포넌트(`<rich-text json>` 에 그대로 넣을 수 있다). 바꾸지 못하면 null. */
    json: string | null;
}

/** 명령어 자동 완성 하나. */
export interface Suggestion {
    /** 넣을 글자. */
    text: string;
    /** 바꿀 범위(글 안의 위치, start 이상 end 미만). */
    start: number;
    end: number;
    tooltip: string | null;
}

/** 받은 메시지(최근 것이 앞). limit 1~500(기본 100). WRITE: 로컬 팩만(모듈 전체). */
export function history(limit?: number): ChatMessage[];

/** 내가 보낸 글(위/아래 화살표 기록). WRITE: 로컬 팩만. */
export function sent(): string[];

/**
 * 채팅을 보낸다(256자까지, 빈 글은 무시). `/` 로 시작하면 명령어로, `[scripting] commands` 허용 목록에 없으면 NotAllowedError
 * (`mc.command` 와 같은 한도: 한 번에 8개, 그 뒤 2초에 하나). 일반 채팅은 한 번에 5개, 그 뒤 2초에 하나까지(넘으면 NotAllowedError).
 * 바닐라 서버의 도배 킥(op 가 아니면 한 번에 10개)에 닿지 않게 하는 한도이고, 모든 화면·HUD 가 같이 센다.
 * 제어 문자와 `§` 는 NotAllowedError. 서버에 접속해 있지 않으면 InvalidStateError. WRITE: 로컬 팩만.
 */
export function send(text: string): void;

/**
 * 명령어 자동 완성. `/` 로 시작하지 않거나 접속해 있지 않으면 빈 목록(100개까지).
 * @param cursor 글 안의 커서 위치(기본 글 끝)
 * @example await suggest('/gamem')
 * WRITE: 로컬 팩만.
 */
export function suggest(text: string, cursor?: number): Promise<Suggestion[]>;

/** 대체한 채팅 화면이 처음 가지고 열렸을 글(`/` 키로 열면 `'/'`). 없으면 ''. WRITE: 로컬 팩만. */
export function draft(): string;

/** 이벤트 이름 → 내용. 이름은 대소문자를 가리지 않는다. */
export interface EventMap {
    /** 새로 받은 메시지(여럿이면 오래된 것부터 하나씩, 틱마다 50개까지). */
    message: ChatMessage;
}

/** 이벤트 리스너를 단다. 리스너의 this 는 이 모듈. */
export function on<K extends keyof EventMap>(type: K, listener: (this: typeof import("uiux:chat"), e: EventMap[K]) => void): void;
export function on(type: string, listener: (this: typeof import("uiux:chat"), e: any) => void): void;
export function addEventListener<K extends keyof EventMap>(type: K, listener: (this: typeof import("uiux:chat"), e: EventMap[K]) => void): void;
export function addEventListener(type: string, listener: (this: typeof import("uiux:chat"), e: any) => void): void;
/** 한 번만 받는 리스너를 단다. */
export function once<K extends keyof EventMap>(type: K, listener: (this: typeof import("uiux:chat"), e: EventMap[K]) => void): void;
export function once(type: string, listener: (this: typeof import("uiux:chat"), e: any) => void): void;
/** 리스너를 뗀다(`once` 로 단 것도 원래 함수로 뗄 수 있다). */
export function off(type: string, listener: (e: any) => void): void;
export function removeEventListener(type: string, listener: (e: any) => void): void;
/** 이 이벤트(없으면 모든 이벤트)의 리스너를 모두 뗀다. */
export function removeAllListeners(type?: string): void;
export function removeAllEventListeners(type?: string): void;

/** 핑 상태. */
export type ServerState = "initial" | "pinging" | "unreachable" | "incompatible" | "successful";

/** 서버 목록(servers.dat)의 서버 하나. */
export interface ServerEntry {
    /** 목록 번호(다른 함수에 넘긴다). 목록이 바뀌면 달라진다. */
    index: number;
    name: string;
    /** 주소. */
    ip: string;
    state: ServerState;
    /** MOTD 조각 목록(핑 전이면 빈 목록). */
    motd: import("uiux:text").Span[];
    /** MOTD 원문 JSON(`<rich-text json>` 에 그대로 넣을 수 있다). 없으면 null. */
    motdJson: string | null;
    /** 인원 글자("3/20" 등, 없으면 ''). */
    status: string;
    /** 지연(ms), 모르면 -1. */
    ping: number;
    /** 접속 인원, 모르면 null. */
    online: number | null;
    max: number | null;
    /** 서버 버전 이름(모르면 ''). */
    version: string;
    /** 이 게임과 같은 프로토콜인가. */
    compatible: boolean;
    /** `<image src>` 에 쓸 아이콘 텍스처 id(없으면 null). */
    icon: string | null;
}

/** 찾은 LAN 월드 하나. */
export interface LanServer {
    motd: string;
    /** `connect()` 에 넘길 주소. */
    address: string;
}

/** 서버 목록. WRITE: 로컬 팩만(모듈 전체). */
export function list(): ServerEntry[];

/** 서버를 목록 끝에 더하고 저장한다(이름 1~128자). 더한 항목을 돌려준다. WRITE: 로컬 팩만. */
export function add(name: string, ip: string): ServerEntry;

/** 서버의 이름과 주소를 고친다. 고친 항목을 돌려준다. 없는 번호는 TypeError. WRITE: 로컬 팩만. */
export function edit(index: number, name: string, ip: string): ServerEntry;

/** 서버를 목록에서 지운다. WRITE: 로컬 팩만. */
export function remove(index: number): void;

/** 순서를 옮긴다(from 번째를 to 번째 자리로). WRITE: 로컬 팩만. */
export function move(from: number, to: number): void;

/** 서버 하나를 핑한다. 결과는 `ping` 이벤트로 온다. WRITE: 로컬 팩만. */
export function ping(index: number): void;

/** 모든 서버를 핑한다. 결과는 서버마다 `ping` 이벤트. WRITE: 로컬 팩만. */
export function pingAll(): void;

/** LAN 월드 찾기를 켜고 끈다(기본 켬). 찾으면 `lan` 이벤트. WRITE: 로컬 팩만. */
export function lan(on?: boolean): void;

/** 목록의 서버(번호)에 접속한다. WRITE: 로컬 팩만. */
export function join(index: number): void;

/** 주소로 바로 접속한다(목록에 없는 서버, LAN 월드). 잘못된 주소는 TypeError. WRITE: 로컬 팩만. */
export function connect(address: string): void;

/** 이벤트 이름 → 내용. 이름은 대소문자를 가리지 않는다. */
export interface EventMap {
    /** 핑 결과(항목 하나). */
    ping: ServerEntry;
    /** LAN 목록이 바뀌었을 때(지금 찾은 전체 목록). */
    lan: LanServer[];
}

/** 이벤트 리스너를 단다. 리스너의 this 는 이 모듈. */
export function on<K extends keyof EventMap>(type: K, listener: (this: typeof import("uiux:servers"), e: EventMap[K]) => void): void;
export function on(type: string, listener: (this: typeof import("uiux:servers"), e: any) => void): void;
export function addEventListener<K extends keyof EventMap>(type: K, listener: (this: typeof import("uiux:servers"), e: EventMap[K]) => void): void;
export function addEventListener(type: string, listener: (this: typeof import("uiux:servers"), e: any) => void): void;
/** 한 번만 받는 리스너를 단다. */
export function once<K extends keyof EventMap>(type: K, listener: (this: typeof import("uiux:servers"), e: EventMap[K]) => void): void;
export function once(type: string, listener: (this: typeof import("uiux:servers"), e: any) => void): void;
/** 리스너를 뗀다(`once` 로 단 것도 원래 함수로 뗄 수 있다). */
export function off(type: string, listener: (e: any) => void): void;
export function removeEventListener(type: string, listener: (e: any) => void): void;
/** 이 이벤트(없으면 모든 이벤트)의 리스너를 모두 뗀다. */
export function removeAllListeners(type?: string): void;
export function removeAllEventListeners(type?: string): void;

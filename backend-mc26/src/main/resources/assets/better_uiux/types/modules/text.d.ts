/**
 * 서식이 붙은 글자 조각 하나. `format()`, 아이템 이름/툴팁, 채팅, 서버 MOTD 등이 이 모양의 목록을 준다.
 */
export interface Span {
    text: string;
    /** `#RRGGBB`, 색이 없으면 null. */
    color: string | null;
    bold: boolean;
    italic: boolean;
    underlined: boolean;
    strikethrough: boolean;
    obfuscated: boolean;
    /** 글꼴 id(`minecraft:uniform` 등), 기본 글꼴이면 null. */
    font: string | null;
}

/** JSON 텍스트 컴포넌트(`{text: 'Hi', color: 'gold'}`, `{translate: 'key', with: [...]}`, 배열 등). */
export type TextComponent = string | { [key: string]: any } | any[];

/**
 * 게임 번역. 모르는 키면 키를 그대로 돌려준다. 인자는 글자로 바뀌어 `%s` 자리에 들어간다(16개까지).
 * @example translate('selectWorld.version', 'x')
 */
export function translate(key: Uiux.LangKey, ...args: unknown[]): string;

/** 번역 키가 있는가. */
export function has(key: Uiux.LangKey): boolean;

/**
 * § 서식 문자열이나 JSON 텍스트 컴포넌트(객체 또는 `{`/`[` 로 시작하는 JSON 문자열)를 조각 목록으로 바꾼다.
 * 글자는 32768자까지, 조각은 2048개까지.
 */
export function format(text: TextComponent): Span[];

/** § 서식 코드를 지운 글자. */
export function strip(text: string): string;

/** 게임 글꼴로 그렸을 때의 너비(GUI 좌표 px). */
export function width(text: string): number;

/** 이 모듈은 이벤트를 보내지 않는다(이벤트 메서드는 모든 모듈에 있다). */
export function on(type: string, listener: (this: typeof import("uiux:text"), e: any) => void): void;
export function addEventListener(type: string, listener: (this: typeof import("uiux:text"), e: any) => void): void;
export function once(type: string, listener: (this: typeof import("uiux:text"), e: any) => void): void;
export function off(type: string, listener: (e: any) => void): void;
export function removeEventListener(type: string, listener: (e: any) => void): void;
/** 이 이벤트(없으면 모든 이벤트)의 리스너를 모두 뗀다. */
export function removeAllListeners(type?: string): void;
export function removeAllEventListeners(type?: string): void;

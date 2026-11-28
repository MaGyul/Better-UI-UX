/** 게임 정보. */
export interface GameInfo {
    /** 게임 버전 이름. */
    version: string;
    /** 런처가 띄운 버전 이름. */
    launchedVersion: string;
    /** 월드(서버) 안인가. */
    inWorld: boolean;
    /** 싱글플레이(통합 서버)인가. */
    singleplayer: boolean;
    /** 외부 서버에 접속해 있는가. */
    multiplayerServer: boolean;
    demo: boolean;
    multiplayerAllowed: boolean;
    paused: boolean;
    /** 타이틀 화면 왼쪽 아래 글자(`Minecraft 26.x Demo/Modded`, 바닐라와 같다). */
    versionText: string;
}

/** `openScreen`/`openVanilla` 로 열 수 있는 바닐라 화면 id. 정확한 목록은 `screens()`. */
export type VanillaScreenId =
    | "minecraft:title" | "minecraft:pause" | "minecraft:options" | "minecraft:select_world" | "minecraft:multiplayer"
    | "minecraft:realms" | "minecraft:language" | "minecraft:accessibility" | "minecraft:credits" | "minecraft:advancements"
    | "minecraft:stats" | "minecraft:video_settings" | "minecraft:sound_options" | "minecraft:controls" | "minecraft:keybinds"
    | "minecraft:mouse_settings" | "minecraft:chat_options" | "minecraft:skin_customization" | "minecraft:online_options"
    | "minecraft:font_options";

/** `openFolder` 로 열 수 있는 게임 폴더. */
export type GameFolder = "screenshots" | "resourcepacks" | "saves" | "uiuxpacks" | "shaderpacks" | "logs";

/** 게임 정보(읽을 때마다 새로 가져온다). WRITE: 로컬 팩만(모듈 전체). */
export const info: GameInfo;

/** 타이틀 화면의 스플래시 문구(원래 타이틀 화면이 고른 것과 같다). 옵션에서 껐으면 null. WRITE: 로컬 팩만. */
export function splash(): string | null;

/** `openScreen`/`openVanilla` 로 열 수 있는 바닐라 화면 id 목록. WRITE: 로컬 팩만. */
export function screens(): string[];

/**
 * 화면을 연다: 바닐라 id(`minecraft:options` ...)면 대체 팩이 있으면 그 화면이, 팩 화면 id(`packs:x`)면 그 화면이 열린다.
 * 닫으면 지금 화면으로 돌아온다. 연 화면이 게임으로 닫힐 때 컨테이너가 열려 있었으면 서버에서도 닫는다. 모르는 바닐라 id 는 TypeError. WRITE: 로컬 팩만.
 */
export function openScreen(id: VanillaScreenId | (string & {})): void;

/** 대체하지 않은 원래 바닐라 화면을 연다(아직 다시 만들지 않은 하위 화면). WRITE: 로컬 팩만. */
export function openVanilla(id: VanillaScreenId | (string & {})): void;

/** 화면을 닫고 게임으로 돌아간다(월드 안에서만). 컨테이너가 열려 있으면 Esc 처럼 서버에서도 닫고, 커서·2x2 제작 칸의 아이템은 인벤토리로 돌아간다. WRITE: 로컬 팩만. */
export function resume(): void;

/** 월드/서버에서 나간다. WRITE: 로컬 팩만. */
export function disconnect(): void;

/** 게임을 끈다. WRITE: 로컬 팩만. */
export function quit(): void;

/** 바닐라 확인 창을 거쳐 웹 링크를 연다(http/https 만, 아니면 TypeError). WRITE: 로컬 팩만. */
export function openLink(url: string): void;

/** 게임 폴더를 파일 탐색기로 연다(없으면 만든다). 정해진 폴더 밖은 TypeError. WRITE: 로컬 팩만. */
export function openFolder(name: GameFolder): void;

/** 이 모듈은 이벤트를 보내지 않는다(이벤트 메서드는 모든 모듈에 있다). */
export function on(type: string, listener: (this: typeof import("uiux:game"), e: any) => void): void;
export function addEventListener(type: string, listener: (this: typeof import("uiux:game"), e: any) => void): void;
export function once(type: string, listener: (this: typeof import("uiux:game"), e: any) => void): void;
export function off(type: string, listener: (e: any) => void): void;
export function removeEventListener(type: string, listener: (e: any) => void): void;
/** 이 이벤트(없으면 모든 이벤트)의 리스너를 모두 뗀다. */
export function removeAllListeners(type?: string): void;
export function removeAllEventListeners(type?: string): void;

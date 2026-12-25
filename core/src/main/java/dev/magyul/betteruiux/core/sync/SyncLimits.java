package dev.magyul.betteruiux.core.sync;

/** 서버 동기화 프로토콜의 상한. 넘는 입력은 모두 거부한다(서버든 클라이언트든 상대를 믿지 않는다). */
public final class SyncLimits {
    private SyncLimits() {}

    /** 프로토콜 버전. 다르면 서버 기능을 끈다(연결은 유지). */
    public static final int PROTOCOL = 3;

    /** 메시지 하나의 최대 바이트. 청크(16KB)와 매니페스트가 들어갈 만큼. */
    public static final int MAX_MESSAGE = 128 * 1024;
    public static final int CHUNK = 16 * 1024;

    public static final long MAX_BUNDLE_BYTES = 16L * 1024 * 1024;
    public static final int MAX_FILE_BYTES = 8 * 1024 * 1024;
    public static final int MAX_FILES = 256;

    public static final int MAX_STATE_KEYS = 256;
    public static final int MAX_VALUE = 4096;
    public static final int MAX_ID = 128;
    public static final int MAX_PATH = 256;
    public static final int MAX_PARAMS = 32;
    public static final int MAX_ARGS = 16;
    /** 번역할 문구(Msg)의 상한: 키 길이, 인자 수, 인자 하나의 길이(UTF-8 바이트). */
    public static final int MAX_MSG_KEY = 128, MAX_MSG_ARGS = 8, MAX_MSG_ARG = 512;
    public static final int MAX_NEED = MAX_FILES;

    /** 서버 표시물(F13d): 문서의 폭·높이(GUI px), 여는 값의 글자 합계(바이트), 한 플레이어에게 보이는 수, 초당 보내는 수. */
    public static final int MIN_DISPLAY_SIZE = 16, MAX_DISPLAY_SIZE = 1024, MAX_DISPLAY_PARAMS = 8 * 1024, MAX_DISPLAYS = 512, DISPLAYS_PER_SECOND = 200;

    /**
     * 발행(클라이언트→서버)의 상한: 서버가 배포하는 번들의 상한과 같다(UI 팩을 이미지까지 통째로 올릴 수 있게).
     * 내용은 {@link #CHUNK} 조각으로 틱마다 {@link #PUBLISH_CHUNKS_PER_TICK}개씩 보내므로 크기가 커져도 걸리는 시간만 늘어난다.
     */
    public static final int MAX_PUBLISH_FILES = MAX_FILES;
    public static final long MAX_PUBLISH_BYTES = MAX_BUNDLE_BYTES;
    /** 틱당 보내는 발행 조각 수: 초당 80개로, 서버의 수신 제한(초당 100개)보다 적다. */
    public static final int PUBLISH_CHUNKS_PER_TICK = 4;
    /** 클라이언트→서버 패킷의 상한(로더/바닐라 32KB). 발행의 파일 목록은 패킷 하나에 들어가야 한다. */
    public static final int MAX_C2S = 32_000;
}

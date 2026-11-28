package dev.magyul.betteruiux.core.sync;

import dev.magyul.betteruiux.core.i18n.Msg;

/** 프로토콜 위반이나 상한 초과. 받은 쪽은 그 메시지를 버리거나 연결의 서버 기능을 끈다. */
public final class SyncException extends Exception {
    private final Msg msg;

    /** 번역하지 않는 문구(프로토콜 위반처럼 로그에만 남는 것). */
    public SyncException(String message) {
        super(message);
        this.msg = Msg.literal(message);
    }

    /** 상대(다른 언어를 쓰는 클라이언트)에게 보일 수 있는 문구: 키와 인자로 들고 있다가 보여 주는 쪽에서 번역한다. */
    public SyncException(Msg msg) {
        super(msg.key());
        this.msg = msg;
    }

    /** 번역 전의 문구. 네트워크로 보낼 때 쓴다. */
    public Msg msg() { return msg; }

    /** 지금 언어로 번역한 문구. */
    @Override public String getMessage() { return msg.text(); }
}

package dev.magyul.betteruiux.mc26.i18n;

import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.i18n.Msg;
import net.minecraft.network.chat.Component;

/**
 * 번역할 문구({@link Msg})를 게임의 글자 컴포넌트로. 서버와 클라이언트 양쪽에서 쓴다(클라이언트 클래스를 건드리지 않는다).
 * 서버가 보내는 문구는 받는 클라이언트의 언어로 보여야 하므로 번역 컴포넌트로 보내고,
 * 번역 표가 없는 상대(모드가 없는 클라이언트, 서버 콘솔)를 위해 영어 문구를 예비로 싣는다.
 */
public final class McI18n {
    private McI18n() {}

    public static Component component(Msg msg) {
        if (msg == null || msg.isEmpty()) return Component.empty();
        if (msg.key().equals(I18n.LITERAL)) return Component.literal(msg.args().isEmpty() ? "" : msg.args().get(0));
        return Component.translatableWithFallback(msg.key(), I18n.englishPattern(msg.key()), msg.args().toArray());
    }
}

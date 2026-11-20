package dev.magyul.betteruiux.core.sync;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.sync.ScriptConsent.ClientSession;
import dev.magyul.betteruiux.core.sync.ScriptConsent.ServerAnswers;
import dev.magyul.betteruiux.core.sync.ScriptConsent.Setting;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** 접속별 스크립트 동의 상태(code-issues 1.2, 8.2-2, 8.2-7). */
class ScriptConsentTest {
    private static final UUID PLAYER = UUID.fromString("00000000-0000-0000-0000-000000000001");

    // ---- 클라이언트 ----

    @Test
    void alwaysAllowDoesNotRunScriptsWhenTheServerNeverAsked() {
        // 1.2: 서버가 scripts = "off" 면 동의 요청이 오지 않는다. 설정이 "항상 허용" 이어도 서버 화면 스크립트는 꺼져 있어야 한다.
        ClientSession s = new ClientSession();
        s.reset();
        assertFalse(s.scriptsAllowed(Setting.ALWAYS, false));
        assertFalse(s.scriptsAllowed(Setting.ASK, false));
    }

    @Test
    void singleplayerRunsScriptsUnlessTheSettingIsNever() {
        ClientSession s = new ClientSession();
        assertTrue(s.scriptsAllowed(Setting.ASK, true));
        assertTrue(s.scriptsAllowed(Setting.ALWAYS, true));
        assertFalse(s.scriptsAllowed(Setting.NEVER, true));
    }

    @Test
    void requestedConnectionFollowsTheSettingAndTheAnswer() {
        ClientSession s = new ClientSession();
        s.requested();
        assertTrue(s.scriptsAllowed(Setting.ALWAYS, false), "요청을 받았으면 \"항상 허용\" 이 허용이다");
        assertFalse(s.scriptsAllowed(Setting.ASK, false), "답하기 전에는 허용이 아니다");
        s.answered(true);
        assertTrue(s.scriptsAllowed(Setting.ASK, false));
        assertFalse(s.scriptsAllowed(Setting.NEVER, false), "\"항상 거절\" 은 허용한 답보다 앞선다");
        s.answered(false);
        assertFalse(s.scriptsAllowed(Setting.ASK, false));
    }

    @Test
    void consentFromAnAbortedConfigurationDoesNotCarryToTheNextServer() {
        // 8.2-2: A 서버에서 허용한 뒤 configuration 단계에서 끊기고, 요청을 보내지 않는(off) B 서버에 들어간다.
        ClientSession s = new ClientSession();
        s.reset();                     // A: configuration 시작
        s.requested();
        s.answered(true);
        s.reset();                     // A: configuration 단계에서 끊김
        s.reset();                     // B: configuration 시작(요청 없음)
        assertFalse(s.scriptsAllowed(Setting.ASK, false));
        assertFalse(s.scriptsAllowed(Setting.ALWAYS, false));
    }

    @Test
    void configurationStartClearsEvenWhenTheDisconnectWasMissed() {
        ClientSession s = new ClientSession();
        s.requested();
        s.answered(true);
        s.reset();                     // 끊김을 놓쳐도 다음 configuration 시작에서 지운다
        assertFalse(s.scriptsAllowed(Setting.ASK, false));
    }

    @Test
    void answerAfterResetIsIgnored() {
        // 끊긴 뒤에 늦게 온 답(확인 창, 또는 지난 접속의 요청 처리)이 다음 접속을 허용하지 않는다.
        ClientSession s = new ClientSession();
        s.requested();
        s.reset();
        s.answered(true);
        assertFalse(s.scriptsAllowed(Setting.ASK, false));
    }

    @Test
    void newRequestForgetsThePreviousAnswer() {
        ClientSession s = new ClientSession();
        s.requested();
        s.answered(true);
        s.requested();                 // 같은 접속에서 다시 묻는다(서버가 설정 단계로 되돌림)
        assertFalse(s.scriptsAllowed(Setting.ASK, false));
    }

    // ---- 서버 ----

    @Test
    void replyWithoutAPendingTaskIsDropped() {
        // 8.2-7: 모드 off(작업 없음)에서 온 답은 받지 않는다(끝낼 작업이 없다).
        ServerAnswers a = new ServerAnswers();
        a.begin(PLAYER);
        assertFalse(a.answer(PLAYER, ScriptConsent.ACCEPTED));
        assertNull(a.answerOf(PLAYER));
    }

    @Test
    void onlyTheFirstReplyToAPendingTaskIsAccepted() {
        ServerAnswers a = new ServerAnswers();
        a.begin(PLAYER);
        a.await(PLAYER);
        assertTrue(a.pending(PLAYER));
        assertTrue(a.answer(PLAYER, ScriptConsent.ACCEPTED));
        assertFalse(a.pending(PLAYER));
        assertFalse(a.answer(PLAYER, ScriptConsent.DECLINED), "이미 끝난 작업의 두 번째 답은 버린다");
        assertEquals(ScriptConsent.ACCEPTED, a.answerOf(PLAYER));
    }

    @Test
    void replyAfterTimeoutIsDropped() {
        ServerAnswers a = new ServerAnswers();
        a.await(PLAYER);
        assertTrue(a.answer(PLAYER, ScriptConsent.DECLINED));    // 선택 서버의 시간 초과: 거절로 보고 끝낸다
        assertFalse(a.answer(PLAYER, ScriptConsent.ACCEPTED));
        assertEquals(ScriptConsent.DECLINED, a.answerOf(PLAYER));
    }

    @Test
    void configurationDisconnectForgetsTheTaskAndTheAnswer() {
        ServerAnswers a = new ServerAnswers();
        a.await(PLAYER);
        a.forget(PLAYER);              // configuration 단계에서 끊김
        assertFalse(a.pending(PLAYER));
        assertFalse(a.answer(PLAYER, ScriptConsent.ACCEPTED));
        assertNull(a.answerOf(PLAYER));

        a.await(PLAYER);
        a.answer(PLAYER, ScriptConsent.ACCEPTED);
        a.forget(PLAYER);
        assertNull(a.answerOf(PLAYER));
    }

    @Test
    void newConfigurationForgetsTheLastAnswer() {
        ServerAnswers a = new ServerAnswers();
        a.await(PLAYER);
        a.answer(PLAYER, ScriptConsent.ACCEPTED);
        a.begin(PLAYER);
        assertNull(a.answerOf(PLAYER));
        assertFalse(a.answer(PLAYER, ScriptConsent.ACCEPTED), "새 작업을 시작하기 전의 답은 버린다");
    }
}

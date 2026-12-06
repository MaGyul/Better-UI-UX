package dev.magyul.betteruiux.core.sync;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.magyul.betteruiux.core.sync.ScriptConsent.ClientSession;
import dev.magyul.betteruiux.core.sync.ScriptConsent.ServerAnswers;
import dev.magyul.betteruiux.core.sync.ScriptConsent.Setting;
import java.util.List;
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
    void scriptsOffReasonNamesConsentNotTheScriptingSetting() {
        // 5-script-consent-msg: 서버 화면은 [scripting] enabled 가 아니라 동의로 정해진다. 까닭마다 맞는 안내를 준다.
        ClientSession s = new ClientSession();
        assertEquals("better_uiux.script.host.server_not_asked", s.scriptsOffReason(Setting.ASK, false, true).key(), "요청을 받지 않은 접속");
        assertEquals("better_uiux.script.host.server_setting_off", s.scriptsOffReason(Setting.NEVER, true, true).key(), "\"항상 거절\" 은 싱글플레이에서도");
        assertEquals(List.of("config/better-uiux/config.toml", "[server] allowScripts = \"ask\""), s.scriptsOffReason(Setting.NEVER, false, true).args());
        s.requested();
        s.answered(false);
        var declined = s.scriptsOffReason(Setting.ASK, false, true);
        assertEquals("better_uiux.script.host.server_declined", declined.key(), "거절한 접속");
        assertEquals(List.of("/uiux consent reset"), declined.args());
        assertFalse(declined.text().contains("[scripting]"), "스크립트 설정을 켜라고 하지 않는다: " + declined.text());
        s.answered(true);
        assertNull(s.scriptsOffReason(Setting.ASK, false, true), "허용이면 까닭이 없다");
        assertNull(s.scriptsOffReason(Setting.ASK, true, true));
    }

    @Test
    void scriptsOffReasonWithoutTheRuntimeSaysToInstallIt() {
        // 런타임이 없으면 묻지 않고 거절한다(decide: DECLINE_NO_RUNTIME → answered(false)). 요청은 받았지만 "허용하지 않았다, 동의를 지우라" 는
        // 틀린 안내다: 물은 적이 없고 지워도 소용없다.
        ClientSession s = new ClientSession();
        s.requested();
        s.answered(ScriptConsent.decide(Setting.ASK, ScriptConsent.Mode.OPTIONAL, null, false) == ScriptConsent.Decision.ALLOW);
        var reason = s.scriptsOffReason(Setting.ASK, false, false);
        assertEquals("better_uiux.script.host.no_runtime", reason.key());
        assertEquals(List.of("script-graal"), reason.args());
        s.reset();
        assertEquals("better_uiux.script.host.no_runtime", s.scriptsOffReason(Setting.ASK, false, false).key(), "서버가 묻지 않았어도 런타임이 먼저다");
        assertNull(s.scriptsOffReason(Setting.ASK, true, false), "싱글플레이는 허용이다(런타임이 없다는 경고는 스크립트를 붙일 때 따로 낸다)");
    }

    @Test
    void scriptsOffReasonAfterAnUnreadableRequestIsNotNotAsked() {
        // 서버는 물었지만 요청을 읽지 못해 거절했다: "서버가 묻지 않았다" 가 아니다.
        ClientSession s = new ClientSession();
        s.reset();
        s.unreadableRequest();
        assertEquals("better_uiux.script.host.server_request_unreadable", s.scriptsOffReason(Setting.ASK, false, true).key());
        assertEquals("better_uiux.script.host.server_request_unreadable", s.scriptsOffReason(Setting.ALWAYS, false, true).key());
        s.requested();                 // 같은 접속에서 다시 읽을 수 있는 요청이 오면 그 답을 따른다
        s.answered(false);
        assertEquals("better_uiux.script.host.server_declined", s.scriptsOffReason(Setting.ASK, false, true).key());
        s.unreadableRequest();
        s.reset();                     // 다음 접속은 처음부터
        assertEquals("better_uiux.script.host.server_not_asked", s.scriptsOffReason(Setting.ASK, false, true).key());
    }

    @Test
    void scriptsOffReasonWhenThePromptCouldNotOpenIsNotDeclined() {
        // code-issues 8.14-14: 확인 창을 열지 못해 거절로 답한 접속은 "거절했다(/uiux consent reset)" 가 아니다
        ClientSession s = new ClientSession();
        s.reset();
        s.promptFailed();              // 요청 전이면 무시한다
        assertEquals("better_uiux.script.host.server_not_asked", s.scriptsOffReason(Setting.ASK, false, true).key());
        s.requested();
        s.promptFailed();
        assertEquals("better_uiux.script.host.server_prompt_failed", s.scriptsOffReason(Setting.ASK, false, true).key());
        s.requested();                 // 다음 요청은 새로
        s.answered(false);
        assertEquals("better_uiux.script.host.server_declined", s.scriptsOffReason(Setting.ASK, false, true).key());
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

    @Test
    void unreadableRequestDoesNotCountAsARequest() {
        // 읽지 못한 요청(새 프로토콜의 모드 값, 남는 바이트)에는 거절로 답한다. "항상 허용" 이어도 그 서버 화면의 스크립트를 돌리지 않는다.
        ClientSession s = new ClientSession();
        s.reset();
        s.unreadableRequest();
        assertFalse(s.scriptsAllowed(Setting.ALWAYS, false));

        s.requested();                 // 같은 접속에서 앞서 허용했어도, 뒤에 읽지 못한 요청에 거절했으면 끈다
        s.answered(true);
        s.unreadableRequest();
        assertFalse(s.scriptsAllowed(Setting.ASK, false));
        assertFalse(s.scriptsAllowed(Setting.ALWAYS, false));
    }

    // ---- 서버 ----

    /** 서버의 접속 키({@code GameProfile} 은 record 라 같은 계정의 두 로그인이 {@code equals} 다). */
    private record Profile(UUID id) {}

    private static Profile login() { return new Profile(PLAYER); }

    @Test
    void replyWithoutAPendingTaskIsDropped() {
        // 8.2-7: 모드 off(작업 없음)에서 온 답은 받지 않는다(끝낼 작업이 없다).
        ServerAnswers a = new ServerAnswers();
        Profile c = login();
        a.begin(c);
        assertFalse(a.answer(c, ScriptConsent.ACCEPTED));
        assertNull(a.answerOf(c));
    }

    @Test
    void onlyTheFirstReplyToAPendingTaskIsAccepted() {
        ServerAnswers a = new ServerAnswers();
        Profile c = login();
        a.begin(c);
        a.await(c);
        assertTrue(a.pending(c));
        assertTrue(a.answer(c, ScriptConsent.ACCEPTED));
        assertFalse(a.pending(c));
        assertFalse(a.answer(c, ScriptConsent.DECLINED), "이미 끝난 작업의 두 번째 답은 버린다");
        assertEquals(ScriptConsent.ACCEPTED, a.answerOf(c));
    }

    @Test
    void replyAfterTimeoutIsDropped() {
        ServerAnswers a = new ServerAnswers();
        Profile c = login();
        a.await(c);
        assertTrue(a.answer(c, ScriptConsent.DECLINED));    // 선택 서버의 시간 초과: 거절로 보고 끝낸다
        assertFalse(a.answer(c, ScriptConsent.ACCEPTED));
        assertEquals(ScriptConsent.DECLINED, a.answerOf(c));
    }

    @Test
    void configurationDisconnectForgetsTheTaskAndTheAnswer() {
        ServerAnswers a = new ServerAnswers();
        Profile c = login();
        a.await(c);
        a.forget(c);                   // configuration 단계에서 끊김
        assertFalse(a.pending(c));
        assertFalse(a.answer(c, ScriptConsent.ACCEPTED));
        assertNull(a.answerOf(c));

        a.await(c);
        a.answer(c, ScriptConsent.ACCEPTED);
        a.forget(c);                   // play 단계에서 끊김
        assertNull(a.answerOf(c));
        assertEquals(0, a.size(), "끊긴 접속은 남지 않는다");
    }

    @Test
    void newConfigurationForgetsTheLastAnswer() {
        ServerAnswers a = new ServerAnswers();
        Profile c = login();
        a.await(c);
        a.answer(c, ScriptConsent.ACCEPTED);
        a.begin(c);
        assertNull(a.answerOf(c));
        assertFalse(a.answer(c, ScriptConsent.ACCEPTED), "새 작업을 시작하기 전의 답은 버린다");
    }

    // ---- 서버: 동의 작업(ServerConsent.Task 가 감싼다) ----

    private static final long TIMEOUT = 100;

    private static byte[] reply(int value) { return ScriptConsent.encodeReply(value); }

    @Test
    void taskAcceptsTheAnswerOnlyAfterTheRequestWasSent() {
        ServerAnswers a = new ServerAnswers();
        Profile c = login();
        a.begin(c);
        ServerAnswers.Task t = a.task(c, TIMEOUT);
        assertNull(a.receive(c, ScriptConsent.Mode.REQUIRED, reply(ScriptConsent.ACCEPTED)), "요청을 보내기 전의 답은 버린다");
        t.started(0);
        ServerAnswers.Received r = a.receive(c, ScriptConsent.Mode.REQUIRED, reply(ScriptConsent.ACCEPTED));
        assertEquals(new ServerAnswers.Received(ScriptConsent.ACCEPTED, null), r, "요청을 보낸 뒤의 답은 받고 들여보낸다");
        assertNull(a.receive(c, ScriptConsent.Mode.REQUIRED, reply(ScriptConsent.ACCEPTED)), "두 번째 답은 버린다");
        assertEquals(ScriptConsent.ACCEPTED, a.answerOf(c));
    }

    @Test
    void requiredServerDisconnectsOnARefusalAndReadsGarbageAsARefusal() {
        ServerAnswers a = new ServerAnswers();
        Profile c = login();
        a.task(c, TIMEOUT).started(0);
        ServerAnswers.Received r = a.receive(c, ScriptConsent.Mode.REQUIRED, new byte[] {9, 9});
        assertEquals(ScriptConsent.DECLINED, r.reply());
        assertEquals(ScriptConsent.refusal(ScriptConsent.Mode.REQUIRED, ScriptConsent.DECLINED), r.refusal());
        assertEquals(ScriptConsent.DECLINED, a.answerOf(c));
    }

    @Test
    void optionalServerLetsThePlayerInAsDeclinedAfterTheTimeout() {
        ServerAnswers a = new ServerAnswers();
        Profile c = login();
        ServerAnswers.Task t = a.task(c, TIMEOUT);
        assertEquals(ServerAnswers.Tick.WAIT, t.tick(1_000, ScriptConsent.Mode.OPTIONAL), "요청을 보내기 전에는 시간을 세지 않는다");
        t.started(1_000);
        assertEquals(ServerAnswers.Tick.WAIT, t.tick(1_099, ScriptConsent.Mode.OPTIONAL));
        assertEquals(ServerAnswers.Tick.ENTER, t.tick(1_100, ScriptConsent.Mode.OPTIONAL));
        assertEquals(ScriptConsent.DECLINED, a.answerOf(c));
        assertNull(a.receive(c, ScriptConsent.Mode.OPTIONAL, reply(ScriptConsent.ACCEPTED)), "시간이 지난 뒤의 답은 버린다");
        assertEquals(ServerAnswers.Tick.WAIT, t.tick(5_000, ScriptConsent.Mode.OPTIONAL), "한 번만 끝낸다");
    }

    @Test
    void requiredServerDisconnectsAfterTheTimeout() {
        ServerAnswers a = new ServerAnswers();
        Profile c = login();
        ServerAnswers.Task t = a.task(c, TIMEOUT);
        t.started(0);
        assertEquals(ServerAnswers.Tick.DISCONNECT, t.tick(TIMEOUT, ScriptConsent.Mode.REQUIRED));
        assertNull(a.receive(c, ScriptConsent.Mode.REQUIRED, reply(ScriptConsent.ACCEPTED)), "끊는 중에 온 답은 받지 않는다");
        assertNull(a.answerOf(c));
    }

    @Test
    void secondLoginWhileTheFirstAnswersTheDialogKeepsBothTasks() {
        // 리뷰에서 찾은 경우를 작업 단위로: 1번 접속이 요청을 보낸 뒤 같은 계정의 2번 접속이 설정 단계를 시작하고 끊긴다.
        ServerAnswers a = new ServerAnswers();
        Profile first = login(), second = login();
        a.begin(first);
        a.task(first, TIMEOUT).started(0);
        a.begin(second);
        a.task(second, TIMEOUT).started(10);
        a.forget(second);
        assertEquals(new ServerAnswers.Received(ScriptConsent.ACCEPTED, null), a.receive(first, ScriptConsent.Mode.REQUIRED, reply(ScriptConsent.ACCEPTED)));
    }

    @Test
    void secondLoginOfTheSameAccountDoesNotDropTheFirstConnectionsAnswer() {
        // 바닐라는 configuration 단계의 중복 로그인을 끊지 않는다. 1번 접속이 동의 창을 띄운 동안 같은 계정으로 2번 접속이 들어와도
        // 1번 접속의 답은 받아야 한다(받지 못하면 1번 접속은 제한 시간까지 기다리다 끊긴다).
        ServerAnswers a = new ServerAnswers();
        Profile first = login(), second = login();
        a.begin(first);
        a.await(first);
        a.begin(second);
        assertTrue(a.pending(first), "다른 접속의 시작이 대기를 지우지 않는다");
        assertTrue(a.answer(first, ScriptConsent.ACCEPTED));
        assertFalse(a.pending(second));
        assertNull(a.answerOf(second), "다른 접속의 답을 물려받지 않는다");
    }

    @Test
    void disconnectOfAnotherLoginKeepsThisConnectionsTask() {
        ServerAnswers a = new ServerAnswers();
        Profile first = login(), second = login();
        a.await(first);
        a.await(second);
        a.forget(second);              // 2번 접속이 configuration 단계에서 끊김
        assertTrue(a.pending(first));
        assertTrue(a.answer(first, ScriptConsent.ACCEPTED));
        assertEquals(ScriptConsent.ACCEPTED, a.answerOf(first));
        a.forget(second);
        assertEquals(ScriptConsent.ACCEPTED, a.answerOf(first), "끊긴 다른 접속을 다시 잊어도 이 접속의 답은 남는다");
    }
}

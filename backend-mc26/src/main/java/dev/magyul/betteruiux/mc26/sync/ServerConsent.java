package dev.magyul.betteruiux.mc26.sync;


import dev.magyul.betteruiux.mc26.i18n.McI18n;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.doc.UiConfig;
import dev.magyul.betteruiux.core.sync.ScriptConsent;
import com.mojang.authlib.GameProfile;
import java.nio.file.Path;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ConfigurationTask;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 서버 쪽 스크립트 동의(전용 서버/클라이언트 공통). 플레이어가 월드에 들어오기 전(설정 단계)에 "이 서버는 스크립트로 UI 를 작동시킨다" 고 알리고
 * 답을 기다린다. 설정({@code config/better-uiux/config.toml}):
 * <pre>
 * [server]
 * scripts = "off"            # "off"(기본) | "optional" | "required"(허용해야만 접속)
 * scriptsMessage = ""        # 확인 창에 같이 보여 줄 안내(선택)
 * requireMod = false         # true 면 이 모드가 없는 클라이언트는 접속할 수 없다
 * requireModMessage = ""     # 그때 접속 끊김 화면에 보여 줄 문구(선택)
 * </pre>
 * 로더(Fabric/NeoForge)는 설정 단계가 시작될 때 {@link #configure} 를 부르고, 답 패킷이 오면 {@link #onReply} 를 부르고,
 * 설정 단계에서 끊기면 {@link #forget} 을 부른다(play 단계의 끊김은 {@code ServerSync.onDisconnect} 가 부른다).
 */
public final class ServerConsent {
    private static final Logger LOG = LoggerFactory.getLogger("better_uiux");
    public static final ConfigurationTask.Type TASK = new ConfigurationTask.Type("better_uiux:script_consent");
    /** 답을 기다리는 시간. 넘으면 필수 서버는 접속을 끊고, 선택 서버는 거절로 보고 들여보낸다. */
    private static final long TIMEOUT_NANOS = 120_000_000_000L;

    private static volatile ScriptConsent.Mode mode = ScriptConsent.Mode.OFF;
    private static volatile String message = "", requireModMessage = "";
    private static volatile boolean requireMod;
    /** 접속별 동의 작업(대기 중인가)과 답(code-issues 8.2-7). 키는 그 접속의 {@code GameProfile} 객체다(UUID 가 아니다: {@link ScriptConsent.ServerAnswers}). */
    private static final ScriptConsent.ServerAnswers ANSWERS = new ScriptConsent.ServerAnswers();

    private ServerConsent() {}

    /** 서버가 시작할 때 설정을 읽는다. */
    public static void load(Path base) {
        UiConfig cfg = UiConfig.load(base.resolve("config.toml"));
        mode = ScriptConsent.Mode.parse(cfg.get("server.scripts"));
        message = cfg.get("server.scriptsMessage") == null ? "" : cfg.get("server.scriptsMessage");
        requireMod = cfg.bool("server.requireMod", false);
        requireModMessage = cfg.get("server.requireModMessage") == null ? "" : cfg.get("server.requireModMessage");
        if (mode != ScriptConsent.Mode.OFF || requireMod) LOG.info("[better-uiux] server scripts: {}, mod required: {}", mode, requireMod);
    }

    public static ScriptConsent.Mode mode() { return mode; }

    /** 이 플레이어가 이번 접속에서 서버 스크립트를 허용했는가(답을 믿는다: 클라이언트가 실제로 돌리는지는 확인할 수 없다). */
    public static boolean scriptsAllowed(ServerPlayer player) { return Integer.valueOf(ScriptConsent.ACCEPTED).equals(ANSWERS.answerOf(player.getGameProfile())); }

    /**
     * 접속이 끝났다(설정·play 단계 모두): 그 접속의 동의 작업과 답을 잊는다. 같은 계정의 다른 접속(동시에 설정 단계에 있는 것)은 건드리지 않는다.
     *
     * @param connection 끊긴 접속의 {@code GameProfile}(설정 단계 {@code listener.getOwner()}, play 단계 {@code player.getGameProfile()}: 같은 객체다)
     */
    public static void forget(GameProfile connection) { ANSWERS.forget(connection); }

    /**
     * 설정 단계가 시작됐다. 접속을 끊어야 하면(모드 필수인데 없음) 여기서 끊는다.
     *
     * @param hasChannel 클라이언트가 동의 채널을 받을 수 있는가(이 모드가 있고 동의를 아는 버전인가)
     * @return 설정 작업으로 추가할 것(물을 필요가 없으면 null)
     */
    public static Task configure(ServerCommonPacketListenerImpl listener, MinecraftServer server, boolean hasChannel) {
        UUID id = listener.getOwner().id();
        ANSWERS.begin(listener.getOwner());
        // 싱글플레이의 본인: 자기 파일이므로 묻지 않는다(LAN 으로 들어온 다른 사람에게는 묻는다)
        if (!server.isDedicatedServer() && server.getSingleplayerProfile() != null && id.equals(server.getSingleplayerProfile().id())) return null;
        if (!hasChannel) {
            if (requireMod) {
                LOG.info("[better-uiux] disconnecting {}: the client has no Better UI/UX (requireMod)", listener.getOwner().name());
                // 이 문구를 보는 클라이언트에는 모드(번역 표)가 없다: 영어 예비 문구가 보인다
                listener.disconnect(requireModMessage.isBlank()
                        ? McI18n.component(I18n.msg("better_uiux.consent.require_mod")) : Component.literal(requireModMessage));
            }
            return null;
        }
        return mode == ScriptConsent.Mode.OFF ? null : new Task(listener);
    }

    /**
     * 클라이언트의 답. 필수 서버에서 허용하지 않았으면 접속을 끊는다.
     * 그 플레이어의 동의 작업이 답을 기다리는 중이 아니면(모드 {@code off}, 이미 답함, 시간 초과) 버린다: 끝낼 작업이 없다.
     *
     * @return 설정 작업을 끝내도 되면 true(접속을 끊었거나 기다리던 답이 아니면 false)
     */
    public static boolean onReply(ServerCommonPacketListenerImpl listener, byte[] data) {
        ScriptConsent.ServerAnswers.Received received = ANSWERS.receive(listener.getOwner(), mode, data);
        if (received == null) {
            LOG.debug("[better-uiux] dropping the script consent reply from {}: not the reply we were waiting for", listener.getOwner().name());
            return false;
        }
        int reply = received.reply();
        dev.magyul.betteruiux.core.i18n.Msg refusal = received.refusal();
        LOG.info("[better-uiux] script consent from {}: {}{}", listener.getOwner().name(), reply == ScriptConsent.ACCEPTED ? "allowed" : "refused (" + reply + ")",
                refusal == null ? "" : " -> disconnecting");
        if (refusal == null) return true;
        listener.disconnect(McI18n.component(refusal));
        return false;
    }

    /** 동의 요청을 보내고 답을 기다리는 설정 작업. */
    public static final class Task implements ConfigurationTask {
        private final ServerCommonPacketListenerImpl listener;
        /** 대기·제한 시간(core: {@code ScriptConsentTest} 가 확인한다). */
        private final ScriptConsent.ServerAnswers.Task wait;

        private Task(ServerCommonPacketListenerImpl listener) {
            this.listener = listener;
            this.wait = ANSWERS.task(listener.getOwner(), TIMEOUT_NANOS);
        }

        /** 보낼 요청 패킷의 내용. */
        public ConsentPayload request() { return new ConsentPayload(ScriptConsent.encodeRequest(new ScriptConsent.Request(mode, message))); }

        /** 요청을 보냈다(로더가 자기 방식으로 보낸 경우). 이때부터 제한 시간을 센다. */
        public void started() { wait.started(System.nanoTime()); }

        @Override
        public void start(Consumer<Packet<?>> sender) {
            started();
            sender.accept(new ClientboundCustomPayloadPacket(request()));
        }

        /** @return 이 작업을 끝내도 되면 true(선택 서버에서 시간이 지났다: 거절로 보고 들여보낸다) */
        @Override
        public boolean tick() {
            return switch (wait.tick(System.nanoTime(), mode)) {
                case WAIT -> false;
                case ENTER -> true;                                            // 거절로 기록했다: 이 뒤에 오는 답은 버린다
                case DISCONNECT -> {
                    listener.disconnect(McI18n.component(I18n.msg("better_uiux.consent.timeout")));
                    yield false;
                }
            };
        }

        @Override
        public Type type() { return TASK; }
    }
}

package dev.magyul.betteruiux.mc26.script;


import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.devtest.PackSelfTest;
import dev.magyul.betteruiux.mc26.render.McTextMetrics;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import dev.magyul.betteruiux.mc26.sync.ClientSync;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.doc.UiActions;
import dev.magyul.betteruiux.core.doc.UiConfig;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiDocumentLoader;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.core.doc.source.UiLocation;
import dev.magyul.betteruiux.core.sync.ScriptConsent;
import dev.magyul.betteruiux.core.sync.SyncException;
import dev.magyul.betteruiux.core.xml.UiParseException;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 클라이언트 쪽 스크립트 동의. 서버가 (월드에 들어가기 전, 설정 단계에서) "이 서버는 스크립트로 UI 를 작동시킨다" 고 알리면
 * 설정과 기억해 둔 선택을 보고 바로 답하거나, 확인 창(모드 팩 {@code better_uiux:consent}: 이 모드의 UI 시스템으로 만든 화면, 리소스 {@code uiux/consent})을 띄워 묻는다.
 *
 * <p>설정({@code config.toml} 의 {@code [server] allowScripts}): {@code "ask"}(기본, 서버마다 묻는다) / {@code true}(항상 허용) / {@code false}(항상 거절).
 * 선택은 서버별로 {@code server-consent.toml} 에 기억한다(필수 서버의 거절은 기억하지 않는다).
 */
public final class ScriptConsentClient {
    private static final Logger LOG = LoggerFactory.getLogger("better_uiux");
    /** 확인 창 화면의 id(문서 훅/테스트에서 구분할 때 쓴다). */
    public static final String SCREEN_ID = "better_uiux:consent/index";
    /** 확인 창이 들어 있는 UI 팩: 이 모드의 리소스 {@code uiux/consent}(모드 팩 {@code <modid>:<폴더>}). */
    public static final String PACK_ID = "better_uiux:consent";

    private static volatile Path baseDir;
    /** 이번 접속에서 동의 요청을 받았는가, 서버 스크립트를 허용했는가(code-issues 1.2·8.2-2). */
    private static final ScriptConsent.ClientSession SESSION = new ScriptConsent.ClientSession();
    private static Pending pending;

    private record Pending(ScriptConsent.Request request, Consumer<byte[]> reply, Screen previous, String serverKey, UiDocument doc) {}

    private ScriptConsentClient() {}

    public static void init(Path configBaseDir) {
        baseDir = configBaseDir;
        ShaderConsent.init(configBaseDir);
    }

    /** 확인 창의 내장 액션(UiApi.init 이 {@link UiActions#registerBuiltins} 로 한꺼번에 붙인다). */
    public static void addActions(java.util.Map<String, java.util.function.Consumer<UiActions.Context>> out) {
        out.put("better_uiux:consent_allow", ctx -> answer(true));
        out.put("better_uiux:consent_deny", ctx -> answer(false));
        out.put("better_uiux:shader_consent_allow", ctx -> ShaderConsent.answer(true));   // 서버 셰이더 동의(F10f S4)
        out.put("better_uiux:shader_consent_deny", ctx -> ShaderConsent.answer(false));
    }

    private static ScriptConsent.Store store() { return new ScriptConsent.Store(baseDir.resolve("server-consent.toml")); }

    private static ScriptConsent.Setting setting() {
        return ScriptConsent.Setting.parse(UiConfig.load(baseDir.resolve("config.toml")).get("server.allowScripts"));
    }

    /**
     * 접속 중인 서버. 설정 단계에서는 아직 {@code Minecraft.getCurrentServer()} 가 비어 있어서(플레이 단계의 연결에서 읽는다),
     * 설정 단계의 패킷 리스너가 들고 있는 서버 정보를 읽는다(공개 접근자가 없어 필드를 직접 읽는다. 26.x 는 이름이 그대로다).
     */
    private static net.minecraft.client.multiplayer.ServerData serverOf(Object listener) {
        net.minecraft.client.multiplayer.ServerData now = Minecraft.getInstance().getCurrentServer();
        if (now != null || listener == null) return now;
        for (Class<?> c = listener.getClass(); c != null; c = c.getSuperclass()) {
            try {
                java.lang.reflect.Field f = c.getDeclaredField("serverData");
                f.setAccessible(true);
                return f.get(listener) instanceof net.minecraft.client.multiplayer.ServerData d ? d : null;
            } catch (NoSuchFieldException e) {
                // 상위 클래스에서 찾는다
            } catch (ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }
        return null;
    }

    /** 서버의 키(번들 캐시와 같은 규칙: 서버 목록에 적은 주소). 알 수 없으면 {@code fallback}(접속한 주소), 그것도 없으면 null(선택을 기억하지 않는다). */
    private static String serverKey(net.minecraft.client.multiplayer.ServerData server, String fallback) {
        String address = server != null && server.ip != null && !server.ip.isBlank() ? server.ip : fallback;
        return address == null || address.isBlank() ? null : ClientSync.sanitize(address);
    }

    /**
     * 서버가 연 화면에서 스크립트를 돌려도 되는가. 이번 접속에서 서버가 동의를 물었고(서버가 {@code scripts = "off"} 면 묻지 않는다),
     * 설정이 "항상 허용" 이거나 허용으로 답한 경우. 싱글플레이(내 파일)는 묻지 않으므로 설정이 "항상 거절" 이 아니면 허용이다.
     */
    public static boolean scriptsAllowed() {
        return SESSION.scriptsAllowed(setting(), Minecraft.getInstance().isLocalServer());
    }

    /** 서버 화면의 스크립트가 꺼진 까닭(런타임 없음, 설정 "항상 거절", 요청을 읽지 못함, 서버가 묻지 않음, 허용하지 않음). 허용이면 null. */
    public static dev.magyul.betteruiux.core.i18n.Msg scriptsOffReason() {
        return SESSION.scriptsOffReason(setting(), Minecraft.getInstance().isLocalServer(), ScriptBridge.runtimeAvailable());
    }

    /**
     * 새 접속이 시작됐다(로그인 단계): 지난 접속의 요청과 허용을 잊는다. 로더가 동의 요청보다 먼저 부른다.
     * 접속 중에 서버가 설정 단계로 되돌리는 경우(play → configuration → play)에는 지우지 않는다: 서버는 그때 다시 묻지 않으므로 지우면
     * 그 접속 내내 서버 화면 스크립트가 꺼진다. play 단계에 들어갈 때({@code ClientSync.onJoin})도 지우지 않는다: 요청은 그 전에 온다.
     */
    public static void onConnectionStart() {
        SESSION.reset();
        pending = null;
    }

    /** 접속이 끝났다(configuration·play 단계 모두): 이번 접속의 허용을 잊고, 떠 있던 확인 창이 있으면 정리한다. */
    public static void onDisconnect() {
        SESSION.reset();
        pending = null;
        ShaderConsent.reset();
    }

    /**
     * 서버의 동의 요청(설정 단계). 어느 스레드에서 불려도 된다.
     *
     * @param reply 답을 서버로 보내는 방법(로더가 준다)
     */
    public static void onRequest(byte[] data, Consumer<byte[]> reply) { onRequest(data, null, null, reply); }

    /**
     * @param listener 설정 단계의 패킷 리스너(접속 중인 서버를 알아내는 데 쓴다. 없으면 null)
     * @param address  접속한 주소(서버 정보를 알 수 없을 때 선택을 기억하는 키로 쓴다. 없으면 null)
     */
    public static void onRequest(byte[] data, Object listener, String address, Consumer<byte[]> reply) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            ScriptConsent.Request request;
            try {
                request = ScriptConsent.decodeRequest(data);
            } catch (SyncException e) {
                SESSION.unreadableRequest();
                LOG.warn("[better-uiux] cannot read the server's script consent request; refusing: {}", e.getMessage());
                reply.accept(ScriptConsent.encodeReply(ScriptConsent.DECLINED));
                return;
            }
            SESSION.requested();
            net.minecraft.client.multiplayer.ServerData server = serverOf(listener);
            String key = serverKey(server, address);
            Boolean remembered = key == null ? null : store().get(key);
            ScriptConsent.Decision decision = ScriptConsent.decide(setting(), request.mode(), remembered, ScriptBridge.runtimeAvailable());
            LOG.info("[better-uiux] server script consent request ({}): {}", request.mode(), decision);
            if (decision != ScriptConsent.Decision.ASK) {
                SESSION.answered(decision == ScriptConsent.Decision.ALLOW);
                reply.accept(ScriptConsent.encodeReply(ScriptConsent.replyOf(decision)));
                return;
            }
            if (!open(mc, request, reply, key, server, address)) {
                SESSION.promptFailed();                                     // 안내는 "거절했다" 가 아니라 창을 열지 못했다고(code-issues 8.14-14)
                reply.accept(ScriptConsent.encodeReply(ScriptConsent.DECLINED));
            }
        });
    }

    private static boolean open(Minecraft mc, ScriptConsent.Request request, Consumer<byte[]> reply, String key,
                                net.minecraft.client.multiplayer.ServerData server, String address) {
        McTextMetrics metrics = new McTextMetrics(mc.font);
        UiDocument doc;
        UiLocation loc;
        try {
            // 이 모드의 모드 팩에서 읽는다. 모드 id 네임스페이스라 사용자 폴더(packs:)나 서버가 보낸 팩(server:)으로 바꿀 수 없고,
            // 서버가 같은 id 의 팩을 배포해도 이미 가진 팩이라 받지 않는다.
            loc = dev.magyul.betteruiux.core.doc.source.UiPacks.locate(PACK_ID);
            if (loc == null) throw new IOException("UI 팩 " + PACK_ID + " 이(가) 없습니다");
            doc = UiDocumentLoader.load(loc, metrics);
        } catch (IOException | UiParseException e) {
            LOG.warn("[better-uiux] cannot open the script consent prompt; refusing: {}", e.toString());
            return false;
        }
        fill(doc, request, server == null ? null : server.name, server == null ? address : server.ip);
        UiApi.fireOpened(SCREEN_ID, doc);
        UiScreen screen = new UiScreen(Component.literal(I18n.tr("better_uiux.consent.screen_title")), SCREEN_ID, loc, baseDir, metrics, doc, null,
                UiScreen.Options.fixed());
        screen.setCloseOverride(() -> answer(false));                      // Esc: 거절과 같다
        pending = new Pending(request, reply, mc.gui.screen(), key, doc);
        mc.gui.setScreen(screen);
        Boolean auto = PackSelfTest.autoConsent();                         // 개발용 자동 시험: 창이 뜬 것을 남기고 스스로 누른다
        if (auto != null) {
            LOG.info("[packtest] consent prompt shown: mode={} notice='{}' deny button='{}'", request.mode(), doc.query("#mode").text(), doc.query("#deny").text());
            Thread t = new Thread(() -> {
                try { Thread.sleep(2000); } catch (InterruptedException e) { return; }
                mc.execute(() -> answer(auto));
            }, "better-uiux-packtest-consent");
            t.setDaemon(true);
            t.start();
        }
        return true;
    }

    /** 확인 창의 글자를 채운다. 필수 서버면 허용해야만 접속된다는 것을 따로 알린다. */
    static void fill(UiDocument doc, ScriptConsent.Request request, String serverName, String serverAddress) {
        boolean required = request.mode() == ScriptConsent.Mode.REQUIRED;
        String server = serverAddress == null ? "" : serverName == null || serverName.isBlank() || serverName.equals(serverAddress)
                ? serverAddress : serverName + " (" + serverAddress + ")";
        set(doc, "#server", server);
        set(doc, "#message", request.message().isEmpty() ? "" : I18n.tr("better_uiux.consent.server_note", request.message()));
        set(doc, "#mode", I18n.tr(required ? "better_uiux.consent.mode.required" : "better_uiux.consent.mode.optional"));
        set(doc, "#deny", I18n.tr(required ? "better_uiux.consent.deny_and_leave" : "better_uiux.consent.deny"));
        UiElement mode = doc.query("#mode");
        if (mode != null) mode.toggleClass("required", required);
        UiElement message = doc.query("#message");
        if (message != null) message.setVisible(!request.message().isEmpty());
        UiElement serverLabel = doc.query("#server");
        if (serverLabel != null) serverLabel.setVisible(!server.isEmpty());
    }

    private static void set(UiDocument doc, String selector, String text) {
        UiElement el = doc.query(selector);
        if (el != null) el.setText(text);
    }

    /** 확인 창의 허용/거절(또는 Esc). 이전 화면(접속 중 화면)으로 돌아가고 서버에 답한다. */
    private static void answer(boolean allow) {
        Pending p = pending;
        if (p == null) return;
        pending = null;
        Minecraft mc = Minecraft.getInstance();
        boolean required = p.request().mode() == ScriptConsent.Mode.REQUIRED;
        UiElement remember = p.doc().query("#remember");
        boolean keep = remember != null && dev.magyul.betteruiux.core.xml.UiNode.flagValue(remember.attr("checked"));   // 위젯과 같은 HTML 식(결정 D9)
        // 필수 서버의 거절은 기억하지 않는다(기억하면 창도 없이 계속 접속이 끊긴다)
        boolean remembered = false;
        if (keep && p.serverKey() != null && (allow || !required)) {
            try {
                store().put(p.serverKey(), allow);
                remembered = true;
            } catch (IOException e) {
                LOG.warn("[better-uiux] could not save the script consent: {}", e.toString());
            }
        }
        SESSION.answered(allow);
        if (mc.gui.screen() instanceof UiScreen s && s.uiId().equals(SCREEN_ID)) mc.gui.setScreen(p.previous());
        p.reply().accept(ScriptConsent.encodeReply(allow ? ScriptConsent.ACCEPTED : ScriptConsent.DECLINED));
        LOG.info("[better-uiux] server script consent: {}{}", allow ? "allowed" : "refused", remembered ? " (remembered: " + p.serverKey() + ")" : "");
    }

    // ---- /uiux consent ----

    /** {@code /uiux consent}: 기억한 서버 목록. {@code /uiux consent reset [서버]}: 지운다(다음 접속 때 다시 묻는다). */
    public static int command(boolean reset, String server) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            var chat = mc.gui.hud.getChat();
            Consumer<String> say = line -> chat.addClientSystemMessage(Component.literal(line));
            try {
                if (reset) {
                    if (server == null || server.isBlank()) {
                        store().clear();
                        ShaderConsent.clear(null);
                        say.accept("[better-uiux] " + I18n.tr("better_uiux.consent.cmd.cleared_all"));
                    } else {
                        boolean removed = store().remove(ClientSync.sanitize(server.trim()));
                        removed |= ShaderConsent.clear(ClientSync.sanitize(server.trim()));
                        say.accept("[better-uiux] " + I18n.tr(removed ? "better_uiux.consent.cmd.cleared" : "better_uiux.consent.cmd.none", server.trim()));
                    }
                    return;
                }
                Map<String, Boolean> all = store().all();
                say.accept("[better-uiux] " + I18n.tr("better_uiux.consent.cmd.summary", I18n.tr(switch (setting()) {
                    case ASK -> "better_uiux.consent.setting.ask";
                    case ALWAYS -> "better_uiux.consent.setting.always";
                    case NEVER -> "better_uiux.consent.setting.never";
                }), all.size()));
                all.forEach((k, v) -> say.accept("  " + k + " : " + I18n.tr(v ? "better_uiux.consent.allowed" : "better_uiux.consent.denied")));
            } catch (IOException e) {
                say.accept("[better-uiux] " + I18n.tr("better_uiux.consent.cmd.cannot_write", e.getMessage()));
            }
        });
        return 1;
    }

    /** 기억해 둔 서버 키들({@code /uiux consent reset} 자동 완성). */
    public static List<String> rememberedServers() { return baseDir == null ? List.of() : List.copyOf(store().all().keySet()); }
}

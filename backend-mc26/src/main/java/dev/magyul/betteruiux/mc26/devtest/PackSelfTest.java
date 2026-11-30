package dev.magyul.betteruiux.mc26.devtest;


import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import dev.magyul.betteruiux.mc26.script.ScriptConsentClient;
import dev.magyul.betteruiux.mc26.sync.ClientSync;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.source.UiPack;
import dev.magyul.betteruiux.core.doc.source.UiPacks;
import dev.magyul.betteruiux.core.layout.LayoutBox;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 개발용 자동 시험(-Dbetteruiux.selftest.packs=&lt;방식&gt;): 전용 서버에 접속한 클라이언트가 UI 팩의 서버 동기화를 실제 네트워크로 스스로 확인하고
 * 로그({@code [packtest]})에 남긴 뒤 게임을 끝낸다. 싱글플레이는 패킷을 메모리로 넘기므로 패킷 크기 제한/수신 제한을 확인할 수 없어서 따로 둔다.
 *
 * <p>방식: {@code allow}(동의 창에서 허용 → 팩 받기·열기·큰 팩 발행까지 확인하고 서버를 끈다), {@code deny}(동의 창에서 거절),
 * {@code nomod}({@code -Dbetteruiux.noclientsync=true} 와 함께: 이 모드가 없는 클라이언트 흉내).
 * 접속이 끊기면(필수 서버의 거절, 모드 필수) 그 사실을 남기고 끝낸다. 서버에는 이름이 Dev 인 관리자 계정과
 * {@code server-ui/st_pack}, {@code uiuxpacks/st_shared}, {@code uiuxpacks/st_both} 팩이 있어야 한다(시험을 돌리는 쪽이 준비한다).
 */
public final class PackSelfTest {
    private static final Logger LOG = LoggerFactory.getLogger("better_uiux");
    private static final String MODE = System.getProperty("betteruiux.selftest.packs", "");
    private static final List<String> RESULTS = new ArrayList<>();
    private static volatile boolean joined;

    private PackSelfTest() {}

    public static boolean enabled() { return !MODE.isEmpty(); }

    /** 동의 창이 뜨면 스스로 누를 답(없으면 null: 사람이 누른다). */
    public static Boolean autoConsent() { return MODE.equals("allow") ? Boolean.TRUE : MODE.equals("deny") ? Boolean.FALSE : null; }

    /** 게임이 시작될 때: 접속이 끊기는 경우(월드에 들어가지 못함)를 지켜본다. */
    public static void watch() {
        Thread t = new Thread(() -> {
            long end = System.currentTimeMillis() + 240_000;
            while (!joined && System.currentTimeMillis() < end) {
                sleep(500);
                if (Minecraft.getInstance() == null) continue;                // 게임이 아직 뜨는 중
                Boolean disconnected = main(() -> Minecraft.getInstance().gui.screen() instanceof DisconnectedScreen);
                if (Boolean.TRUE.equals(disconnected)) {
                    LOG.info("[packtest] DISCONNECTED before joining the world (see the disconnect log above for the reason)");
                    finish();
                    return;
                }
            }
            if (!joined) {
                LOG.info("[packtest] FAIL neither joined nor disconnected in time");
                finish();
            }
        }, "better-uiux-packtest-watch");
        t.setDaemon(true);
        t.start();
    }

    /** 서버에 접속했을 때(동기화 인사를 보낸 뒤). */
    public static void start() {
        joined = true;
        Thread t = new Thread(PackSelfTest::run, "better-uiux-packtest");
        t.setDaemon(true);
        t.start();
    }

    private static void finish() {
        long fails = RESULTS.stream().filter(r -> r.startsWith("FAIL")).count();
        LOG.info("[packtest] done: {} checks, {} failed", RESULTS.size(), fails);
        sleep(500);
        Minecraft.getInstance().execute(() -> Minecraft.getInstance().stop());
    }

    private static <T> T main(Supplier<T> s) {
        CompletableFuture<T> f = new CompletableFuture<>();
        Minecraft.getInstance().execute(() -> {
            try { f.complete(s.get()); } catch (Throwable e) { f.completeExceptionally(e); }
        });
        try { return f.get(20, TimeUnit.SECONDS); } catch (Exception e) { throw new RuntimeException(e); }
    }

    private static void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    private static boolean waitFor(Supplier<Boolean> cond, long timeoutMs) {
        long end = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < end) {
            if (Boolean.TRUE.equals(main(cond))) return true;
            sleep(150);
        }
        return false;
    }

    private static void check(String name, boolean ok) {
        RESULTS.add((ok ? "PASS " : "FAIL ") + name);
        LOG.info("[packtest] {} {}", ok ? "PASS" : "FAIL", name);
    }

    private static UiDocument serverDoc() {
        return Minecraft.getInstance().gui.screen() instanceof UiScreen s && s.isServerUi() ? s.document() : null;
    }

    private static String text(String selector) {
        return main(() -> {
            UiDocument d = serverDoc();
            var el = d == null ? null : d.query(selector);
            return el == null ? null : el.text();
        });
    }

    private static void command(String line) {
        main(() -> { Minecraft.getInstance().getConnection().sendCommand(line); return null; });
    }

    /** 서버가 화면을 열게 하고 열릴 때까지 기다린다. */
    private static boolean open(String id) {
        command("serverui open Dev " + id);
        boolean ok = waitFor(() -> Minecraft.getInstance().gui.screen() instanceof UiScreen s && s.isServerUi() && s.uiId().equals(id), 15_000);
        sleep(400);
        return ok;
    }

    private static void close(String id) {
        command("serverui close Dev " + id);
        waitFor(() -> serverDoc() == null, 10_000);
    }

    private static void run() {
        try {
            Minecraft mc = Minecraft.getInstance();
            check("접속 후 서버 기능 켜짐", waitFor(() -> mc.player != null && ClientSync.active(), 90_000));
            boolean allowed = main(ScriptConsentClient::scriptsAllowed);
            check("스크립트 동의 결과가 방식(" + MODE + ")과 같다: " + allowed, allowed == MODE.equals("allow"));

            // ---- 서버가 배포한 팩을 받는다 ----
            check("server-ui 의 팩을 받아 server:st_pack 으로 등록", waitFor(() -> UiPacks.get("server:st_pack") != null, 60_000));
            check("내게 없는 서버 팩(uiuxpacks/st_shared)을 받아 원래 id 로 등록(읽기 전용)", main(() -> {
                UiPack p = UiPacks.get("packs:st_shared");
                return p != null && p.kind() == UiPack.Kind.SERVER && !p.writable();
            }));
            Path cache = ClientSync.cacheFiles();
            check("내게 있는 팩(packs:st_both)은 받지 않고 로컬 것을 쓴다", main(() -> {
                UiPack p = UiPacks.get("packs:st_both");
                return p != null && p.kind() == UiPack.Kind.FOLDER && !Files.exists(cache.resolve("_packs/packs/st_both"));
            }));

            // ---- 서버가 팩 화면을 연다 ----
            check("서버가 server:st_pack 을 열었다", open("server:st_pack"));
            check("팩 안의 상대 경로 스타일", "#FF5555FF".equals(main(() -> {
                LayoutBox b = serverDoc() == null ? null : serverDoc().findById("title");
                return b == null ? null : b.style.get("color");
            })));
            check("번들에 실려 온 이미지가 원래 크기(6x4)로 놓인다", waitFor(() -> {
                LayoutBox b = serverDoc() == null ? null : serverDoc().findById("img");
                return b != null && b.w == 6 && b.h == 4;
            }, 10_000));
            if (MODE.equals("allow")) {
                check("동의했으므로 서버 팩의 스크립트가 돈다", waitFor(() -> "script ok".equals(serverDoc() == null ? null : serverDoc().query("#status").text()), 20_000));
            } else {
                sleep(3000);
                check("거절했으므로 서버 팩의 스크립트는 돌지 않는다", "waiting".equals(text("#status")));
            }
            close("server:st_pack");

            check("받은 팩의 하위 화면(packs:st_shared/pages/a)", open("packs:st_shared/pages/a") && "shared a".equals(text("#title")));
            close("packs:st_shared/pages/a");
            check("이미 가진 팩은 로컬 화면이 열린다(packs:st_both)", open("packs:st_both") && "client copy".equals(text("#title")));
            close("packs:st_both");
            command("serverui open Dev packs:st_nope");
            sleep(1500);
            check("없는 팩을 열라고 하면 열리지 않고 서버 기능은 유지", main(() -> serverDoc() == null && ClientSync.active()));

            if (Boolean.getBoolean("betteruiux.selftest.publish")) largePublish();
        } catch (Throwable e) {
            check("자동 시험 중 예외: " + e, false);
            LOG.warn("[packtest] exception", e);
        }
        if (Boolean.getBoolean("betteruiux.selftest.stop")) {
            command("stop");                                              // 서버를 정상 종료시킨다(관리자 계정)
            sleep(1500);
        }
        finish();
    }

    /** 12MB 남짓한 폴더 팩(이미지 포함, 파일 150개 이상)을 발행해서 서버에 그대로 저장되고 캐시로 다시 내려오는지 본다. */
    private static void largePublish() throws IOException {
        Path packs = Path.of(System.getProperty("betteruiux.packsdir"));
        Path big = packs.resolve("st_big");
        Random rnd = new Random(11);
        Map<String, byte[]> files = new LinkedHashMap<>();
        files.put("manifest.json", "{\"format\": 1, \"name\": \"Big\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        files.put("index.uiml", "<screen><label id=\"title\" text=\"big\"/></screen>".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        for (int size : new int[] {8 * 1024 * 1024, 3 * 1024 * 1024 + 123, 1024 * 1024, 16 * 1024, 16 * 1024 + 1}) {
            byte[] b = new byte[size];
            rnd.nextBytes(b);
            files.put("assets/img/blob" + size + ".png", b);
        }
        for (int i = 0; i < 150; i++) {
            files.put("pages/section" + (i % 6) + "/page" + i + ".uiml", ("<screen><label text=\"page " + i + "\"/></screen>").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        long total = 0;
        for (var e : files.entrySet()) {
            Path f = big.resolve(e.getKey());
            Files.createDirectories(f.getParent());
            Files.write(f, e.getValue());
            total += e.getValue().length;
        }
        main(() -> { UiApi.reloadPacks(); return null; });
        long t0 = System.currentTimeMillis();
        check("큰 팩 발행 시작(" + files.size() + "개, " + total / 1024 + "KB)", main(() -> ClientSync.publishUi("packs:st_big")));

        // 서버는 저장한 뒤 모든 클라이언트에 새 목록을 보낸다: 발행한 나도 캐시로 다시 받는다(올리기 + 내려받기 왕복)
        Path cache = ClientSync.cacheFiles().resolve("st_big");
        boolean arrived = waitFor(() -> {
            for (var e : files.entrySet()) {
                Path f = cache.resolve(e.getKey());
                try {
                    if (!Files.isRegularFile(f) || Files.size(f) != e.getValue().length) return false;
                } catch (IOException ex) {
                    return false;
                }
            }
            return true;
        }, 180_000);
        long ms = System.currentTimeMillis() - t0;
        check("발행한 팩이 서버를 거쳐 캐시로 돌아왔다(" + ms / 1000 + "초)", arrived);
        boolean same = arrived;
        for (var e : files.entrySet()) {
            if (!same) break;
            same = Arrays.equals(e.getValue(), Files.readAllBytes(cache.resolve(e.getKey())));
        }
        check("왕복한 파일의 내용이 원본과 같다", same);
        Path onServer = ClientSync.baseDir().resolve("server-ui/st_big");   // 개발 실행에서는 서버와 클라이언트가 같은 설정 폴더를 쓴다
        boolean stored = true;
        for (var e : files.entrySet()) {
            Path f = onServer.resolve(e.getKey());
            stored &= Files.isRegularFile(f) && Arrays.equals(e.getValue(), Files.readAllBytes(f));
        }
        check("서버의 server-ui/st_big 에 그대로 저장됐다", stored);
        check("큰 발행 뒤에도 서버 기능 유지(수신 제한/위반 없음)", main(ClientSync::active));
        check("서버가 발행된 팩을 server:st_big 으로 열 수 있다(로컬 팩 우선)", open("server:st_big") && "big".equals(text("#title")));
        close("server:st_big");

        // 받으면 서버 번들 상한(16MB)을 넘는 발행은 올리기 전에 거절된다
        Path more = packs.resolve("st_more");
        Files.createDirectories(more);
        Files.writeString(more.resolve("manifest.json"), "{\"format\": 1}");
        Files.writeString(more.resolve("index.uiml"), "<screen/>");
        byte[] six = new byte[6 * 1024 * 1024];
        rnd.nextBytes(six);
        Files.write(more.resolve("blob.png"), six);
        main(() -> { UiApi.reloadPacks(); return null; });
        main(() -> ClientSync.publishUi("packs:st_more"));
        sleep(4000);
        check("번들 상한을 넘는 발행은 거절되고 저장되지 않는다", !Files.exists(ClientSync.baseDir().resolve("server-ui/st_more")) && main(ClientSync::active));
        check("거절 뒤 발행 상태가 풀린다", main(() -> ClientSync.core() != null && !ClientSync.core().publishing()));
    }
}

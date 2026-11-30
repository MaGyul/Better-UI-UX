package dev.magyul.betteruiux.mc26.script;

import dev.magyul.betteruiux.core.doc.UiConfig;
import dev.magyul.betteruiux.core.doc.source.UiPack;
import dev.magyul.betteruiux.core.doc.source.UiPacks;
import dev.magyul.betteruiux.core.script.api.ScriptModule;
import dev.magyul.betteruiux.core.script.api.ScriptModules;
import dev.magyul.betteruiux.core.style.Stylesheet;
import dev.magyul.betteruiux.core.types.TypesGenerator;
import dev.magyul.betteruiux.mc26.UiApi;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 스크립트 타입 정의를 {@code config/better-uiux/types/} 에, {@code jsconfig.json} 을 사용자 UI 폴더와 쓸 수 있는 폴더 팩에 쓴다
 * ({@link TypesGenerator}). 게임 로딩이 끝난 뒤 한 번(다른 모드의 모듈·아이템이 모두 등록된 뒤), 그리고 {@code /uiux types} 로.
 *
 * <p>{@code [editor] types = "auto" | "on" | "off"}: auto 는 오류 화면처럼 UI 를 만드는 중(핫리로드나 에디터가 켜짐)일 때만 쓴다.
 */
public final class TypesWriter {
    private static final Logger LOG = LoggerFactory.getLogger("better_uiux");

    private TypesWriter() { }

    private static volatile boolean done;

    /**
     * 설정을 다시 평가한다(설정 저장, {@code /uiux packs reload}, code-issues {@code 4-apply-timing}, 결정 D14): 다음 틱에 {@code [editor] types} 를
     * 다시 보고 켜져 있으면 다시 쓴다(바뀐 파일만 쓴다). 전에는 시작할 때 한 번만 봤다.
     */
    public static void reevaluate() { done = false; }

    /** 클라이언트 틱마다(로더가 부른다): 로딩 화면이 끝나면 한 번 만든다(게임 상태는 여기서 읽고, 파일은 백그라운드 스레드에서 쓴다). */
    public static void tick() {
        if (done) return;
        Minecraft mc = Minecraft.getInstance();
        boolean loaded = dev.magyul.betteruiux.mc26.screen.VanillaScreens.isTitle(mc.gui.screen()) || mc.level != null;   // 자동 열기와 같은 기준
        if (!loaded || UiApi.baseDirOrNull() == null) return;
        done = true;
        if (!enabled(UiConfig.load(UiApi.baseDirOrNull().resolve("config.toml")))) return;
        Snapshot snap;
        try {
            snap = snapshot();
        } catch (RuntimeException e) {
            LOG.warn("[better-uiux] script types not written: {}", e.toString());
            return;
        }
        Thread t = new Thread(() -> {
            try {
                Result r = write(snap);
                LOG.info("[better-uiux] script types: {} file(s) updated in {}", r.changed(), r.dir());
            } catch (IOException | RuntimeException e) {
                LOG.warn("[better-uiux] script types not written: {}", e.toString());
            }
        }, "better-uiux-types");
        t.setDaemon(true);
        t.start();
    }

    static boolean enabled(UiConfig config) {
        String mode = config.get("editor.types");
        mode = mode == null ? "auto" : mode.trim().toLowerCase(java.util.Locale.ROOT);
        return switch (mode) {
            case "on", "true" -> true;
            case "off", "false" -> false;
            default -> config.bool("hotReload.enabled", true) || config.bool("editor.enabled", false);
        };
    }

    /** 만든 결과: 타입 폴더, 바뀐 타입 파일 수, 새로 쓰거나 바꾼 jsconfig.json 위치들. */
    public record Result(Path dir, int changed, List<Path> jsconfigs) { }

    /**
     * 타입을 쓰는 데 필요한 게임 상태: 모듈·레지스트리, 언어 표(못 읽었으면 {@code locale} 이 null), jsconfig 를 쓸 폴더.
     * {@link #snapshot()} 이 렌더 스레드에서 만들고 {@link #write(Snapshot)} 이 어느 스레드에서나 쓴다.
     */
    public record Snapshot(Path base, TypesGenerator.Input input, String locale, Map<String, String> current, Map<String, String> english, List<Path> roots) { }

    /**
     * 지금 등록된 모듈·레지스트리, 언어 표, 팩 목록을 읽는다. <b>렌더 스레드에서</b>: {@code UiPacks.all()}·ResourceManager 는 팩·리소스를 다시 읽는
     * 렌더 스레드 작업과 경쟁한다(code-issues 8.6-12). 파일은 쓰지 않는다.
     *
     * @throws IllegalStateException 아직 초기화되지 않았을 때
     */
    public static Snapshot snapshot() {
        Path base = UiApi.baseDirOrNull();
        if (base == null) throw new IllegalStateException("better-uiux is not initialized");
        TypesGenerator.Input input = input();
        String locale = null;
        Map<String, String> current = Map.of(), english = Map.of();
        try {
            locale = Minecraft.getInstance().getLanguageManager().getSelected();
            english = lang(List.of("en_us"));
            current = "en_us".equals(locale) ? english : lang(List.of("en_us", locale));
        } catch (RuntimeException e) {
            locale = null;
            LOG.warn("[better-uiux] translation snapshot not written: {}", e.toString());
        }
        List<Path> roots = new ArrayList<>();
        roots.add(base.resolve("ui"));
        for (UiPack p : UiPacks.all()) {
            if (p.kind() == UiPack.Kind.FOLDER && p.writable() && p.root() != null) roots.add(p.root());
        }
        return new Snapshot(base, input, locale, current, english, List.copyOf(roots));
    }

    /** 읽어 둔 상태로 타입 파일과 jsconfig.json 을 쓴다. 어느 스레드에서나(게임 상태를 읽지 않는다). */
    public static Result write(Snapshot snap) throws IOException {
        Path typesDir = snap.base().resolve("types");
        int changed = TypesGenerator.write(typesDir, snap.input());
        if (snap.locale() != null) {
            try {
                if (TypesGenerator.writeLang(typesDir, snap.locale(), snap.current(), snap.english())) changed++;
            } catch (RuntimeException e) {
                LOG.warn("[better-uiux] translation snapshot not written: {}", e.toString());
            }
        }
        List<Path> configs = new ArrayList<>();
        for (Path root : snap.roots()) {
            try {
                if (TypesGenerator.writeJsconfig(root, typesDir)) configs.add(root.resolve(TypesGenerator.JSCONFIG));
            } catch (IOException e) {
                LOG.warn("[better-uiux] jsconfig.json not written in {}: {}", root, e.toString());
            }
        }
        return new Result(typesDir, changed, configs);
    }

    static TypesGenerator.Input input() {
        List<TypesGenerator.ModuleTypes> modules = new ArrayList<>();
        for (String name : ScriptModules.global().names()) {
            ScriptModule m = ScriptModules.global().lookup(name);
            if (m == null) continue;
            String body;
            try {
                body = m.typings();
            } catch (RuntimeException e) {
                body = null;                                      // 다른 모드의 잘못된 타입 제공: 함수 이름으로 대신한다
            }
            modules.add(new TypesGenerator.ModuleTypes(name, body, m.functions()));
        }
        var registry = new TypesGenerator.Registry(
                ids(BuiltInRegistries.ITEM.keySet()), ids(BuiltInRegistries.BLOCK.keySet()),
                ids(BuiltInRegistries.SOUND_EVENT.keySet()), ids(BuiltInRegistries.ENTITY_TYPE.keySet()),
                List.of());                                       // 번역 키는 아직 string(언어 표를 나열하는 공개 API 가 없다)
        Map<String, List<String>> values = new LinkedHashMap<>();
        for (String p : Stylesheet.KNOWN_PROPS) values.put(p, Stylesheet.valueSuggestions(p));
        return new TypesGenerator.Input(modules, registry, Stylesheet.KNOWN_PROPS, values);
    }

    /**
     * 게임이 언어를 불러오는 방식({@code ClientLanguage.loadFrom})대로: 모든 이름공간의 {@code lang/<언어>.json} 을 리소스팩 순서대로 겹친다.
     * 뒤의 언어가 앞의 것을 덮는다({@code en_us} 다음 지금 언어). 번역 표를 나열하는 공개 API 가 없어서 리소스에서 직접 읽는다.
     */
    public static Map<String, String> lang(List<String> codes) {
        var rm = Minecraft.getInstance().getResourceManager();
        Map<String, String> out = new java.util.HashMap<>();
        for (String code : codes) {
            for (String ns : rm.getNamespaces()) {
                var id = net.minecraft.resources.Identifier.tryBuild(ns, "lang/" + code + ".json");
                if (id == null) continue;
                for (var res : rm.getResourceStack(id)) {
                    try (java.io.InputStream in = res.open()) {
                        net.minecraft.locale.Language.loadFromJson(in, out::put);
                    } catch (IOException | RuntimeException e) {
                        LOG.debug("[better-uiux] skipped {} from {}: {}", id, res.sourcePackId(), e.toString());
                    }
                }
            }
        }
        return out;
    }

    private static List<String> ids(java.util.Set<? extends Object> keys) {
        List<String> out = new ArrayList<>(keys.size());
        for (Object k : keys) out.add(k.toString());
        return out;
    }
}

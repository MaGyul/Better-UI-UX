package dev.magyul.betteruiux.mc26.render;

import dev.magyul.betteruiux.api.ShaderSpec;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.source.UiPacks;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.shader.ShaderChecker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.render.TextureSetup;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * CSS {@code shader("경로", 값…)} 를 그린다(F10f, docs/shader-plan.md). 파일 읽기(팩 {@code uipack://} 또는 사용자 폴더 {@code shaders/}),
 * 애드온 {@link ShaderChecker} 로 검사·다시 쓰기(S4·S5: 애드온이 없으면 그리지 않는다), 제작자 {@code uniform} → 값 버퍼 칸·텍스처 칸 잇기,
 * 그리고 {@link PackShaders} 로 그리기.
 */
public final class ShaderDraws {
    private ShaderDraws() {}

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("better-uiux");

    /** 셰이더 파일 크기 상한(docs/shader-plan.md "안전"). */
    static final int MAX_BYTES = 64 * 1024;

    private static Path baseDir;

    /** {@code <gameDir>/config/better-uiux}: 팩이 아닌 사용자 문서의 셰이더는 그 아래 {@code shaders/} 에서 읽는다. */
    public static void init(Path configBaseDir) {
        baseDir = configBaseDir;
        reloadConfig();
    }

    private static volatile boolean enabled = true, serverShaders = true;

    /** 설정 {@code [shaders] enabled}·{@code serverShaders}(기본 둘 다 true)를 다시 읽는다. */
    public static void reloadConfig() {
        Path base = baseDir;
        if (base == null) return;
        var c = dev.magyul.betteruiux.core.doc.UiConfig.load(base.resolve("config.toml"));
        enabled = c.bool("shaders.enabled", true);
        serverShaders = c.bool("shaders.serverShaders", true);
    }

    /** 서버가 보낸 팩의 파일인가({@code uipack://<ns>/<팩>/…} 의 팩 종류). */
    static boolean fromServer(String src) {
        if (!UiPacks.isAsset(src)) return false;
        String rest = src.substring(UiPacks.SCHEME.length());
        int a = rest.indexOf('/'), b = a < 0 ? -1 : rest.indexOf('/', a + 1);
        if (b < 0) return false;
        var pack = UiPacks.get(rest.substring(0, a) + ":" + rest.substring(a + 1, b));
        return pack != null && pack.kind() == dev.magyul.betteruiux.core.doc.source.UiPack.Kind.SERVER;
    }

    // ---- 애드온 ----

    private static ShaderChecker checker;
    private static boolean checkerTried;

    /** 애드온의 검사기(없으면 null). */
    static ShaderChecker checker() {
        if (!checkerTried) {
            checkerTried = true;
            try {
                checker = (ShaderChecker) Class.forName(ShaderChecker.IMPLEMENTATION).getDeclaredConstructor().newInstance();
                LOG.info("[better-uiux] pack shaders enabled (shader-glsl addon found)");
            } catch (ReflectiveOperationException | LinkageError | ClassCastException e) {
                LOG.info("[better-uiux] pack shaders are off: the shader-glsl addon is not installed");
            }
        }
        return checker;
    }

    /** GameTest 용: 애드온이 있는가. */
    public static boolean addonPresent() { return checker() != null; }

    // ---- 파일 ----

    /** 읽은 셰이더: 원문, 그 시각의 표시(바뀌면 다시 읽는다), 검사 결과. */
    private record Loaded(String text, long stamp, long checkedAt, ShaderChecker.Result result) {}

    private static final Map<String, Loaded> FILES = new HashMap<>();
    /** 자리 → {호버 0/1, 마지막으로 바뀐 시각}. */
    private static final Map<String, long[]> HOVER = new HashMap<>();

    private static long stampOf(String src) {
        if (UiPacks.isAsset(src)) return UiPacks.assetStamp(src);
        Path f = userFile(src);
        try {
            return f == null || !Files.isRegularFile(f) ? -1 : Files.getLastModifiedTime(f).toMillis() ^ Files.size(f);
        } catch (java.io.IOException e) {
            return -1;
        }
    }

    /** 사용자 폴더의 셰이더 파일({@code config/better-uiux/shaders/<이름>}). 폴더 밖을 가리키면 null. */
    private static Path userFile(String src) {
        if (baseDir == null || src.indexOf(':') >= 0) return null;
        Path root = baseDir.resolve("shaders").normalize();
        Path f = root.resolve(src).normalize();
        return f.startsWith(root) ? f : null;
    }

    private static String read(String src) throws java.io.IOException {
        byte[] bytes;
        if (UiPacks.isAsset(src)) {
            bytes = UiPacks.readAsset(src, MAX_BYTES + 1L);
        } else {
            Path f = userFile(src);
            if (f == null || !Files.isRegularFile(f)) return null;
            if (Files.size(f) > MAX_BYTES) throw new java.io.IOException(I18n.tr("better_uiux.shader.too_big", MAX_BYTES / 1024));
            bytes = Files.readAllBytes(f);
        }
        if (bytes == null) return null;
        if (bytes.length > MAX_BYTES) throw new java.io.IOException(I18n.tr("better_uiux.shader.too_big", MAX_BYTES / 1024));
        return new String(bytes, StandardCharsets.UTF_8);
    }

    /** 원문을 읽고 검사한다. 파일 표시는 0.5초마다 본다(핫리로드). 읽지 못하면 null(이유는 알렸다). */
    private static Loaded load(String src, ShaderChecker c) {
        long now = System.currentTimeMillis();
        Loaded l = FILES.get(src);
        if (l != null && now - l.checkedAt < 500) return l;
        long stamp = stampOf(src);
        if (l != null && l.stamp == stamp) {
            l = new Loaded(l.text, stamp, now, l.result);
            FILES.put(src, l);
            return l;
        }
        try {
            String text = read(src);
            if (text == null) {
                report(I18n.tr("better_uiux.shader.missing", src));
                FILES.remove(src);
                return null;
            }
            l = new Loaded(text, stamp, now, c.check(text));
            FILES.put(src, l);
            return l;
        } catch (java.io.IOException e) {
            report(I18n.tr("better_uiux.shader.read_failed", src, e.getMessage()));
            return null;
        }
    }

    // ---- 그리기 ----

    /** 숫자 uniform 의 타입 → 값 버퍼 칸에서 꺼내는 식. 모르는 타입이면 null. */
    static String accessor(String type, int k) {
        String v = "uiuxArg(" + k + ")";
        return switch (type) {
            case "float" -> v + ".x";
            case "vec2" -> v + ".xy";
            case "vec3" -> v + ".xyz";
            case "vec4" -> v;
            case "int" -> "int(" + v + ".x)";
            case "ivec2" -> "ivec2(" + v + ".xy)";
            case "ivec3" -> "ivec3(" + v + ".xyz)";
            case "ivec4" -> "ivec4(" + v + ")";
            case "bool" -> "(" + v + ".x != 0.0)";
            default -> null;
        };
    }

    private static final Pattern NUMBER = Pattern.compile("-?(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][-+]?\\d+)?");

    /** 초기값 식의 숫자들(예 {@code 1.5f}, {@code vec4(1.0f, 0.0f, 0.0f, 1.0f)}). 하나뿐이면 모든 성분에. */
    static float[] defaults(String init) {
        float[] out = new float[4];
        if (init == null) return out;
        int open = init.indexOf('(');                                       // vec4(…) 의 타입 이름 속 숫자(4)는 값이 아니다
        Matcher m = NUMBER.matcher(open >= 0 ? init.substring(open + 1) : init);
        List<Float> nums = new ArrayList<>();
        while (m.find() && nums.size() < 4) {
            try {
                nums.add(Float.parseFloat(m.group()));
            } catch (NumberFormatException ignored) {
            }
        }
        if (init.trim().toLowerCase(Locale.ROOT).startsWith("true")) nums = List.of(1f);
        for (int i = 0; i < 4; i++) out[i] = nums.isEmpty() ? 0 : nums.size() == 1 && init.contains("(") ? nums.get(0) : i < nums.size() ? nums.get(i) : 0;
        return out;
    }

    /** 원본에서 숫자 uniform 의 {@code uniform} 낱말만 뗀다(줄은 그대로): 오류를 제작자 줄로 받는 검사용. sampler 는 그대로 둔다. */
    static String checkSource(String text) { return UNIFORM_WORD.matcher(text).replaceAll(""); }

    private static final Pattern UNIFORM_WORD = Pattern.compile("\\buniform\\s+(?!(?:lowp|mediump|highp)?\\s*sampler)");

    private static void report(String message) { UiDocument.reportResource(message); }

    private static final java.util.regex.Pattern LINE = java.util.regex.Pattern.compile("\\bline ([0-9]+)");

    /**
     * 셰이더 오류를 알린다. 셰이더가 디스크의 파일(사용자 폴더, 폴더 팩·연결한 팩)이면 그 파일과 오류 문구의 첫 줄 번호({@code line N})를 붙여,
     * 편집기 브리지가 VS Code 에서 그 파일의 진단으로 보이게 한다(F11g, shader-plan 의 미룬 것). 줄을 모르면 1번 줄.
     */
    private static void reportShader(String src, String message, String detail) {
        java.util.Optional<Path> file = UiPacks.isAsset(src) ? UiPacks.assetFile(src) : java.util.Optional.ofNullable(userFile(src));
        if (file.isEmpty()) {
            report(message);
            return;
        }
        java.util.regex.Matcher m = LINE.matcher(detail);
        int line = m.find() ? Integer.parseInt(m.group(1)) : 1;
        UiDocument.reportResource(dev.magyul.betteruiux.core.diag.UiDiagnostic.warning(dev.magyul.betteruiux.core.diag.UiDiagnostic.Kind.RESOURCE, message)
                .at(new dev.magyul.betteruiux.core.diag.SourcePos(file.get().toAbsolutePath().normalize().toString(), Math.max(1, line), 0)));
    }

    /**
     * 셰이더 층 하나를 그린다. 그리지 못하면(애드온 없음, 파일 없음, 오류, 인자 타입) 이유를 알리고 false.
     *
     * @param radii tl, tr, br, bl
     */
    public static boolean draw(GuiGraphicsExtractor g, ShaderSpec spec, int x, int y, int w, int h, int[] radii, float opacity) {
        return draw(g, spec, null, x, y, w, h, radii, opacity);
    }

    /**
     * @param image {@code image-shader} 면 그 이미지의 텍스처 주소(텍스처 0번 칸 = {@code uImage}, {@code url()} 인자는 1·2번 칸), 배경이면 null(0~2번 칸)
     */
    public static boolean draw(GuiGraphicsExtractor g, ShaderSpec spec, String image, int x, int y, int w, int h, int[] radii, float opacity) {
        if (w <= 0 || h <= 0 || !enabled) return false;                 // [shaders] enabled = false: 알리지 않고 비운다(사용자가 끈 것)
        if (!serverShaders && fromServer(spec.src())) return false;
        ShaderChecker c = checker();
        if (c == null) {
            report(I18n.tr("better_uiux.shader.no_addon"));
            return false;
        }
        Loaded l = load(spec.src(), c);
        if (l == null) return false;
        ShaderChecker.Result r = l.result;
        if (!r.ok()) {
            String detail = String.join("; ", r.errors());
            reportShader(spec.src(), I18n.tr("better_uiux.shader.error", name(spec.src()), detail), detail);
            return false;
        }
        // 서버가 보낸 셰이더에 끝남을 증명하지 못한 반복이 있으면 그 서버를 허용해야 그린다(S4, 한 번 묻는다)
        if (r.unproven() > 0 && fromServer(spec.src()) && !dev.magyul.betteruiux.mc26.script.ShaderConsent.allowed(!(g instanceof SurfaceGraphics))) {
            report(I18n.tr("better_uiux.shader.consent_needed", name(spec.src())));
            return false;
        }
        // uniform ↔ 인자(선언 순서, S3)
        StringBuilder defs = new StringBuilder();
        float[] args = new float[PackShaders.ARGS * 4];
        String[] images = new String[3];
        int k = 0, img = image == null ? 0 : 1;
        if (image != null) images[0] = image;
        List<ShaderSpec.Arg> given = spec.args();
        for (int i = 0; i < r.uniforms().size(); i++) {
            ShaderChecker.Uniform u = r.uniforms().get(i);
            ShaderSpec.Arg a = i < given.size() ? given.get(i) : null;
            if (u.type().startsWith("sampler")) {
                if (!u.type().equals("sampler2D") || img >= 3) {
                    report(I18n.tr("better_uiux.shader.uniform_unsupported", u.name(), u.type()));
                    return false;
                }
                if (a != null && !(a instanceof ShaderSpec.Image)) {
                    report(I18n.tr("better_uiux.shader.arg_type", i + 1, u.name(), u.type()));
                    return false;
                }
                images[img] = a instanceof ShaderSpec.Image im ? im.src() : null;
                defs.append("#define ").append(u.name()).append(" Sampler").append(img).append('\n');
                img++;
                continue;
            }
            String acc = accessor(u.type(), k);
            if (acc == null || k >= PackShaders.ARGS) {
                report(I18n.tr("better_uiux.shader.uniform_unsupported", u.name(), u.type()));
                return false;
            }
            float[] v;
            if (a == null) v = defaults(u.init());
            else if (a instanceof ShaderSpec.Num n) {
                v = new float[4];
                float[] src = n.values();
                for (int j = 0; j < 4; j++) v[j] = j < src.length ? src[j] : src.length == 1 && !u.type().equals("float") ? src[0] : 0;
            } else if (a instanceof ShaderSpec.Color col) {
                int argb = col.argb();
                v = new float[] {(argb >> 16 & 0xFF) / 255f, (argb >> 8 & 0xFF) / 255f, (argb & 0xFF) / 255f, (argb >>> 24) / 255f};
            } else {
                report(I18n.tr("better_uiux.shader.arg_type", i + 1, u.name(), u.type()));
                return false;
            }
            System.arraycopy(v, 0, args, k * 4, 4);
            defs.append("#define ").append(u.name()).append(" (").append(acc).append(")\n");
            k++;
        }
        if (given.size() > r.uniforms().size()) report(I18n.tr("better_uiux.shader.extra_args", given.size(), r.uniforms().size()));
        String userCode = defs + r.code();
        String key = Integer.toHexString((spec.src() + "\n" + userCode).hashCode()) + "_" + Integer.toHexString(l.text.hashCode());
        var p = PackShaders.pipeline(key, userCode, checkSource(l.text));
        if (p == null) {
            String err = PackShaders.error(key);
            String detail = err == null ? "?" : err.replace(key + ":", "line ");
            reportShader(spec.src(), I18n.tr("better_uiux.shader.error", name(spec.src()), detail), detail);
            return false;
        }
        TextureSetup ts = textures(images, w, h);
        Minecraft mc = Minecraft.getInstance();
        float mx = -1, my = -1;
        boolean surface = SurfaceRenderer.active();                        // 월드에 놓인 문서(F13)는 마우스가 없다
        if (!surface && mc.gui.screen() != null) {
            mx = (float) mc.mouseHandler.getScaledXPos(mc.getWindow());
            my = (float) mc.mouseHandler.getScaledYPos(mc.getWindow());
        }
        boolean hover = mx >= x && my >= y && mx < x + w && my < y + h;
        String hk = spec.src() + "@" + x + "," + y + "," + w + "," + h;          // 같은 자리의 같은 셰이더 = 같은 요소로 본다(호버가 바뀐 시각)
        long now = System.currentTimeMillis();
        long[] hs = surface ? new long[] {0, 0} : HOVER.computeIfAbsent(hk, q -> new long[] {hover ? 1 : 0, now});   // 화면의 같은 자리 요소와 섞지 않는다
        if ((hs[0] == 1) != hover) {
            hs[0] = hover ? 1 : 0;
            hs[1] = now;
        }
        if (HOVER.size() > 512) HOVER.clear();
        boolean pressed = hover && mc.mouseHandler.isLeftPressed();
        return PackShaders.draw(g, p, x, y, w, h, opacity, mx, my, PackShaders.iterMax(), radii, args, ts, image != null, (now - hs[1]) / 1000f, pressed);
    }

    /** 이미지 인자 → 텍스처 칸 3 개. 아직 읽는 중이거나 없으면 흰 1x1. */
    private static TextureSetup textures(String[] images, int w, int h) {
        var tm = Minecraft.getInstance().getTextureManager();
        var white = tm.getTexture(RoundPipelines.WHITE);
        var views = new com.mojang.renderpearl.api.textures.GpuTextureView[3];
        var samplers = new com.mojang.renderpearl.api.textures.GpuSampler[3];
        for (int i = 0; i < 3; i++) {
            var t = white;
            if (images[i] != null) {
                if (McGfx.isExternal(images[i])) {
                    ExternalImages.Frame f = McGfx.externalFrame(images[i], w, h);
                    if (f != null) t = tm.getTexture(f.id());
                } else {                                                    // 게임 텍스처(minecraft:textures/...)
                    var id = net.minecraft.resources.Identifier.tryParse(images[i]);
                    if (id != null) t = tm.getTexture(id);
                }
            }
            views[i] = t.getTextureView();
            samplers[i] = t.getSampler();
        }
        return new TextureSetup(views[0], views[1], views[2], samplers[0], samplers[1], samplers[2]);
    }

    private static String name(String src) {
        int slash = src.lastIndexOf('/');
        return slash >= 0 ? src.substring(slash + 1) : src;
    }
}

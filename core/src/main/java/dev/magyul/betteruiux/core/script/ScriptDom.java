package dev.magyul.betteruiux.core.script;

import dev.magyul.betteruiux.core.doc.TagSpec;
import dev.magyul.betteruiux.core.doc.TagSpecs;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiElement;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.layout.LayoutBox;
import dev.magyul.betteruiux.core.style.Selector;
import dev.magyul.betteruiux.core.style.Stylesheet;
import dev.magyul.betteruiux.core.xml.UiNode;
import dev.magyul.betteruiux.core.xml.UiParseException;
import dev.magyul.betteruiux.core.xml.UiParser;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * 스크립트가 쓰는 문서 API(브라우저 DOM 의 Java 쪽). 노드는 {@link UiNode#uid() uid} 정수로 주고받는다(0 = 없음).
 * 스크립트 스레드에서 불리며, 모든 메서드는 문서 락을 잡고 실행된다. 보안 규칙(금지 속성/태그, 루트 보호, 한도)은 여기서 검사하고,
 * 어기면 {@link DomError} 를 던진다(스크립트에는 {@code DOMException} 으로 보인다).
 */
public final class ScriptDom {
    public static final int MAX_STRING = 16_384, MAX_XML = 262_144, MAX_HANDLES = 65_536, MAX_SUBTREE = 5_000, MAX_MUTATIONS = 20_000;
    static final Set<String> BAD_TAGS = Set.of("script", "include", "use", "template", "link", "for", "for-empty", "if", "else-if", "else", "list");   // 지시자는 불러올 때만 연결된다
    /** {@link TagSpecs} 에서 {@link TagSpec.Type#ACTION} 인 속성 이름(소문자, 내장 태그와 공통 속성). 스크립트는 {@code script:} 값만 넣을 수 있다. */
    static final Set<String> ACTION_ATTRS = attrNames(TagSpec.Type.ACTION);
    /** {@link TagSpecs} 에서 {@link TagSpec.Type#SRC} 인 속성 이름(소문자: src, poster, href ...). 스크립트는 {@link #safeImageSource} 값만 넣을 수 있다. */
    static final Set<String> SRC_ATTRS = attrNames(TagSpec.Type.SRC);
    private static final Pattern ATTR_NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_.:-]{0,63}");
    private static final Pattern TAG_NAME = Pattern.compile("[A-Za-z][A-Za-z0-9_-]{0,63}");
    private static final Pattern STYLE_NAME = Pattern.compile("(--)?[A-Za-z-][A-Za-z0-9_-]{0,63}");

    /** 스크립트에 보이는 오류. {@link #domName()} 은 DOMException 이름(SyntaxError, NotFoundError ...). */
    public static final class DomError extends RuntimeException {
        private final String domName;

        public DomError(String domName, String message) {
            super(message);
            this.domName = domName;
        }

        public String domName() { return domName; }
    }

    private final UiDocument doc;
    private final CommandPolicy policy;
    private final Consumer<String> commandSink;
    private final Map<Integer, UiNode> handles = new HashMap<>();
    private int mutations, commands;
    private volatile boolean wantFrame;
    /** 레이아웃/포커스처럼 게임 자원(폰트, 텍스처, IME)을 건드리는 일을 실행할 렌더 스레드. 기본은 부른 스레드에서 바로. */
    private volatile java.util.concurrent.Executor renderThread = Runnable::run;
    private volatile boolean renderDirect = true;
    /** 렌더 스레드의 답을 기다리는 최대 시간(ms). 넘으면 이전 결과를 쓴다. */
    static final long RENDER_WAIT_MILLIS = 100;

    /**
     * @param commandSink 허용된 명령 한 줄을 실행하는 곳(렌더 스레드로 넘기는 일은 호출하는 쪽이 한다). null 이면 명령은 거부된다.
     */
    public ScriptDom(UiDocument doc, CommandPolicy policy, Consumer<String> commandSink) {
        this.doc = doc;
        this.policy = policy == null ? CommandPolicy.denyAll() : policy;
        this.commandSink = commandSink;
    }

    public UiDocument document() { return doc; }

    /** 렌더 스레드 실행기를 정한다(스크립트를 전용 스레드에서 돌릴 때). null 이면 부른 스레드에서 바로. */
    public void setRenderThread(java.util.concurrent.Executor ex) {
        this.renderThread = ex == null ? Runnable::run : ex;
        this.renderDirect = ex == null;
    }

    /**
     * 렌더 스레드에서 문서 락을 잡고 실행한다. 스크립트 스레드는 락을 놓은 채로 잠깐(최대 {@link #RENDER_WAIT_MILLIS}) 기다린다.
     * 렌더 스레드가 그 사이에 처리하지 못하면 기다리지 않고 넘어간다(이전 레이아웃을 쓴다).
     */
    private void onRender(Runnable r) {
        if (renderDirect || doc.lock().isHeldByCurrentThread()) {
            lock();
            try {
                r.run();
            } finally {
                unlock();
            }
            return;
        }
        java.util.concurrent.CompletableFuture<Void> f = new java.util.concurrent.CompletableFuture<>();
        renderThread.execute(() -> {
            lock();
            try {
                r.run();
                f.complete(null);
            } catch (RuntimeException e) {
                f.completeExceptionally(e);
            } finally {
                unlock();
            }
        });
        try {
            f.get(RENDER_WAIT_MILLIS, java.util.concurrent.TimeUnit.MILLISECONDS);
        } catch (java.util.concurrent.TimeoutException e) {
            // 렌더 스레드가 바쁘다: 이전 결과를 쓴다
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (java.util.concurrent.ExecutionException e) {
            if (e.getCause() instanceof RuntimeException re) throw re;
        }
    }

    /** 레이아웃이 낡았으면 렌더 스레드에서 다시 레이아웃한다(강제 레이아웃). 락을 잡지 않은 채로 부를 것. */
    private void ensureLayout() {
        if (doc.layoutPending()) onRender(doc::forceLayout);
    }

    /** 스크립트가 다음 프레임 콜백(requestAnimationFrame)을 기다리는지. */
    public void requestFrame(boolean on) { wantFrame = on; }

    public boolean wantsFrame() { return wantFrame; }

    /** 문서 시계(ms). 스크립트 타이머의 기준. */
    public double now() { return doc.clock().nowMillis(); }

    /** 새 스크립트 작업을 시작한다(작업당 변경 수 예산을 되돌린다). */
    public void beginTask() {
        mutations = 0;
        commands = 0;
    }

    // ---- 핸들 ----

    /** 노드를 스크립트가 쓸 수 있게 등록하고 uid 를 돌려준다(null → 0). */
    public int handle(UiNode n) {
        if (n == null) return 0;
        if (!handles.containsKey(n.uid())) {
            if (handles.size() >= MAX_HANDLES) purgeHandles();
            if (handles.size() >= MAX_HANDLES) throw err("QuotaExceededError", I18n.tr("better_uiux.script.dom.too_many_nodes", MAX_HANDLES));
            handles.put(n.uid(), n);
        }
        return n.uid();
    }

    /** 문서에 붙어 있지 않은 노드의 핸들을 버린다(스크립트 쪽 래퍼가 다시 부르면 NotFoundError). */
    private void purgeHandles() {
        handles.values().removeIf(n -> !doc.root().isAncestorOf(n) && n.parent() == null);
    }

    /** 노드 uid → 노드. 이 스크립트가 받은 적 없는 번호면 오류. */
    public UiNode node(int uid) {
        UiNode n = handles.get(uid);
        if (n == null) throw err("NotFoundError", I18n.tr("better_uiux.script.dom.unknown_node", uid));
        return n;
    }

    private int[] handles(List<UiNode> nodes) {
        int[] r = new int[nodes.size()];
        for (int i = 0; i < r.length; i++) r[i] = handle(nodes.get(i));
        return r;
    }

    private static DomError err(String name, String message) { return new DomError(name, message); }

    private void lock() { doc.lock().lock(); }

    private void unlock() { doc.lock().unlock(); }

    private void mutation() {
        if (++mutations > MAX_MUTATIONS) throw err("QuotaExceededError", I18n.tr("better_uiux.script.dom.too_many_mutations", MAX_MUTATIONS));
    }

    private static String checkString(String s, int max) {
        if (s != null && s.length() > max) throw err("QuotaExceededError", I18n.tr("better_uiux.script.value_too_long"));
        return s;
    }

    private boolean connected(UiNode n) { return doc.root().isAncestorOf(n); }

    /** 요소만 받는 연산: 텍스트 노드면 오류. */
    private UiNode elementNode(int uid) {
        UiNode n = node(uid);
        if (n.isText()) throw err("InvalidNodeTypeError", I18n.tr("better_uiux.script.dom.not_element"));
        return n;
    }

    // ---- 문서 ----

    public int root() {
        lock();
        try {
            return handle(doc.root());
        } finally {
            unlock();
        }
    }

    public int byId(String id) {
        lock();
        try {
            if (id == null) return 0;
            return handle(findId(doc.root(), id));
        } finally {
            unlock();
        }
    }

    private static UiNode findId(UiNode n, String id) {
        if (id.equals(n.attr("id"))) return n;
        for (UiNode c : n.children()) {
            UiNode f = findId(c, id);
            if (f != null) return f;
        }
        return null;
    }

    private Selector selector(String text) {
        if (text == null || text.length() > 1024) throw err("SyntaxError", I18n.tr("better_uiux.script.bad_selector", String.valueOf(text)));
        try {
            return Selector.parse(text);
        } catch (RuntimeException e) {
            throw err("SyntaxError", I18n.tr("better_uiux.script.bad_selector", text));
        }
    }

    /** scope 의 자손(scope 가 0 이면 문서 전체, 루트 포함) 중 선택자에 맞는 노드들(문서 순서). */
    public int[] queryAll(int scope, String sel) {
        lock();
        try {
            Selector s = selector(sel);
            List<UiNode> out = new ArrayList<>();
            if (scope == 0) collect(doc.root(), s, true, out, Integer.MAX_VALUE);
            else collect(elementNode(scope), s, false, out, Integer.MAX_VALUE);
            return handles(out);
        } finally {
            unlock();
        }
    }

    public int query(int scope, String sel) {
        lock();
        try {
            Selector s = selector(sel);
            List<UiNode> out = new ArrayList<>(1);
            if (scope == 0) collect(doc.root(), s, true, out, 1);
            else collect(elementNode(scope), s, false, out, 1);
            return out.isEmpty() ? 0 : handle(out.get(0));
        } finally {
            unlock();
        }
    }

    private static void collect(UiNode n, Selector s, boolean include, List<UiNode> out, int limit) {
        if (out.size() >= limit) return;
        if (include && s.matches(n)) out.add(n);
        for (UiNode c : n.children()) {
            if (out.size() >= limit) return;
            collect(c, s, true, out, limit);
        }
    }

    public boolean matches(int uid, String sel) {
        lock();
        try {
            return selector(sel).matches(elementNode(uid));
        } finally {
            unlock();
        }
    }

    public int closest(int uid, String sel) {
        lock();
        try {
            Selector s = selector(sel);
            UiNode start = node(uid);
            for (UiNode n = start.isText() ? start.parent() : start; n != null; n = n.parent()) if (s.matches(n)) return handle(n);
            return 0;
        } finally {
            unlock();
        }
    }

    // ---- 트리 ----

    public String tag(int uid) {
        lock();
        try {
            return node(uid).tag();
        } finally {
            unlock();
        }
    }

    public int parent(int uid) {
        lock();
        try {
            return handle(node(uid).parent());
        } finally {
            unlock();
        }
    }

    /** 노드 종류: 1 요소, 3 텍스트. */
    public int nodeType(int uid) {
        lock();
        try {
            return node(uid).isText() ? 3 : 1;
        } finally {
            unlock();
        }
    }

    /** 요소 자식. */
    public int[] children(int uid) {
        lock();
        try {
            return handles(new ArrayList<>(node(uid).children()));
        } finally {
            unlock();
        }
    }

    /** 텍스트 노드까지 모든 자식. */
    public int[] childNodes(int uid) {
        lock();
        try {
            return handles(new ArrayList<>(node(uid).childNodes()));
        } finally {
            unlock();
        }
    }

    /** 형제 요소 중 offset(-1 이전, +1 다음) 방향으로 가장 가까운 것(텍스트 노드에서 불러도 된다). 없으면 0. */
    public int sibling(int uid, int offset) {
        lock();
        try {
            UiNode n = node(uid), p = n.parent();
            if (p == null) return 0;
            List<UiNode> all = p.childNodes();
            int step = offset < 0 ? -1 : 1;
            for (int i = all.indexOf(n) + step; i >= 0 && i < all.size(); i += step) if (!all.get(i).isText()) return handle(all.get(i));
            return 0;
        } finally {
            unlock();
        }
    }

    /** 형제 노드(텍스트 포함) 중 offset 만큼 떨어진 것. 없으면 0. */
    public int siblingNode(int uid, int offset) {
        lock();
        try {
            return handle(node(uid).siblingNode(offset));
        } finally {
            unlock();
        }
    }

    public boolean isConnected(int uid) {
        lock();
        try {
            return connected(node(uid));
        } finally {
            unlock();
        }
    }

    /** a 가 b 자신이거나 조상인지. */
    public boolean contains(int a, int b) {
        lock();
        try {
            return node(a).isAncestorOf(node(b));
        } finally {
            unlock();
        }
    }

    // ---- 속성 ----

    public String attr(int uid, String name) {
        lock();
        try {
            UiNode n = node(uid);
            if (name == null || n.isText()) return null;
            String v = n.attr(name);
            // data-* 는 바인딩을 푼 값으로 읽는다: <for> 안의 data-id="{q.id}" 가 항목의 값이 된다(내부 별칭이 보이지 않게)
            if (v != null && v.indexOf('{') >= 0 && name.startsWith("data-")) v = doc.resolveText(v);
            return v;
        } finally {
            unlock();
        }
    }

    /**
     * HTML 식 불리언 속성({@code el.checked}): 위젯·폼·내레이터처럼 바인딩을 푼 값을 {@link UiNode#flagValue(String, java.util.function.UnaryOperator)} 로 읽는다
     * (결정 D9). 그래서 {@code checked="{opt.on}"}(opt.on=false)는 위젯이 그리는 것과 같이 거짓이다.
     */
    public boolean flag(int uid, String name) {
        lock();
        try {
            UiNode n = node(uid);
            return name != null && !n.isText() && UiNode.flagValue(n.attr(name), doc::resolveText);
        } finally {
            unlock();
        }
    }

    public String[] attrNames(int uid) {
        lock();
        try {
            UiNode n = node(uid);
            return n.isText() ? new String[0] : n.attributes().keySet().toArray(new String[0]);
        } finally {
            unlock();
        }
    }

    /** 스크립트가 넣을 수 있는 이미지 주소: 게임 리소스 id({@code minecraft:textures/...})와 GUI 스프라이트({@code sprite:minecraft:widget/button}). */
    private static final Pattern SAFE_IMAGE = Pattern.compile("(sprite:)?[a-z0-9_.-]{1,64}:[a-z0-9_./-]{1,256}");
    /** 리소스 id 처럼 보이지만 파일·네트워크·팩 주소인 이름공간. */
    private static final Set<String> UNSAFE_NAMESPACES = Set.of("file", "http", "https", "uipack", "data", "ftp", "jar");

    /** 스크립트가 src 로 넣어도 되는 값인가(지우기 = null 은 된다). */
    static boolean safeImageSource(String value) {
        if (value == null) return true;
        String v = unquote(value);
        if (!SAFE_IMAGE.matcher(v).matches() || v.contains("//") || v.contains("..")) return false;
        String rest = v.startsWith("sprite:") ? v.substring(7) : v;
        return !UNSAFE_NAMESPACES.contains(rest.substring(0, rest.indexOf(':')));
    }

    /** 팩 상대 경로로 받는 글자: 콜론(다른 팩·원격·{@code file:}), 바인딩·매개변수({@code { } $}), 역슬래시, 제어 문자는 안 된다. */
    private static final Pattern PACK_RELATIVE = Pattern.compile("[^:{}$\\\\\\p{Cntrl}]{1,512}");
    /** {@code file:} 뒤의 이름(백엔드 MediaSources·ExternalImages 의 safe 와 같은 규칙: 폴더 밖으로 나가지 않는다). */
    private static final Pattern FILE_NAME = Pattern.compile("[A-Za-z0-9_./ -]{1,160}");

    /**
     * 스크립트가 {@code <audio>}/{@code <video>} 의 {@code src}·{@code poster}, {@code <image>} 의 {@code src}(F12c, D45) 로 넣어도 되는 값인가(code-issues 2.1, D3).
     * 텍스처 id·스프라이트({@link #safeImageSource}), 문서 기준 팩 상대 경로({@code clip.mp4}, {@code /media/a.ogg}), {@code file:이름}.
     * http(s) 같은 원격 주소와 다른 팩 주소는 막는다(핀 해시 검사는 요청이 나간 뒤라, 스크립트가 만든 주소가 자료를 밖으로 내보내는 통로가 된다).
     * 서버가 연 화면은 {@code file:} 도 막는다(플레이어 컴퓨터의 파일). 팩 상대 경로는 {@link UiDocument#assetUrl} 이 그 팩 안으로만 푼다.
     */
    static boolean safeMediaSource(String value, boolean serverUi) {
        if (value == null || safeImageSource(value)) return true;
        String v = unquote(value);
        if (v.isEmpty()) return true;                                     // 빈 값 = 주소 없음(재생기·poster 를 걷는다)
        if (v.startsWith("file:")) {
            String name = v.substring(5).trim();
            return !serverUi && FILE_NAME.matcher(name).matches() && !name.contains("..") && !name.startsWith("/");
        }
        return PACK_RELATIVE.matcher(v).matches() && !v.startsWith("//");
    }

    private static boolean isMediaAddress(String tag, String lower) {
        String t = tag.toLowerCase(Locale.ROOT);
        if (lower.equals("src") && t.equals("image")) return true;           // F12c(D45): <image src> 도 팩 안 경로·file:(스타일 url() 은 그대로 텍스처만)
        return (lower.equals("src") || lower.equals("poster")) && isMediaTag(t);
    }

    /**
     * 인라인 style 값 안의 src 선언이 모두 안전한가. 엔진과 같은 {@link Stylesheet#parseDeclarations} 로 나눠 본다
     * (정규식으로 찾으면 앞에 U+0001 같은 제어 문자를 붙인 {@code src:} 처럼 엔진은 다듬어 읽는 이름을 놓친다).
     */
    static boolean safeInlineStyle(String style) {
        for (Stylesheet.Declaration d : Stylesheet.parseDeclarations(style)) if (d.prop().equals("src") && !safeImageSource(d.value())) return false;
        return true;
    }

    private static String unquote(String value) {
        String v = value.trim();
        if (v.length() >= 2 && (v.charAt(0) == '"' || v.charAt(0) == '\'') && v.charAt(v.length() - 1) == v.charAt(0)) v = v.substring(1, v.length() - 1);
        return v;
    }

    /** 스타일 값 안의 이미지 함수({@code url( minecraft( sprite(}, 대소문자·괄호 앞 공백 무시). */
    private static final Pattern STYLE_IMAGE_FN = Pattern.compile("(?i)(url|minecraft|sprite)\\s*\\(");
    private static final Pattern VAR_CALL = Pattern.compile("(?i)var\\(");

    /**
     * 스크립트가 쓴 스타일 값 안의 이미지 함수가 모두 {@link #safeImageSource} 를 지나는가(속성 이름과 상관없이, {@code --변수} 포함).
     * {@code minecraft("block/dirt")}·{@code sprite("widget/button")} 은 그리기 때와 같은 텍스처 id 로 바꿔 본다. 상대 {@code url("a.png")} 는 막는다.
     * {@code var()} 는 글자 그대로 치환되므로 앞뒤에 붙인 글자와 이어져 함수 이름이 되지 않게 홀로 선 토큰이어야 한다
     * ({@code ur} 인 변수 + {@code var(--a)l(file:x)} 같은 우회).
     */
    public static boolean safeStyleValue(String value) {
        if (value == null) return true;
        java.util.regex.Matcher m = STYLE_IMAGE_FN.matcher(value);
        while (m.find()) {
            int close = value.indexOf(')', m.end());
            String inner = unquote(close < 0 ? value.substring(m.end()) : value.substring(m.end(), close));
            String fn = m.group(1).toLowerCase(Locale.ROOT);
            String id = fn.equals("url") ? inner
                    : (fn.equals("sprite") ? "sprite:" : "") + (inner.indexOf(':') >= 0 ? inner : "minecraft:" + inner);
            if (!safeImageSource(id)) return false;
        }
        m = VAR_CALL.matcher(value);
        while (m.find()) {
            if (m.start() > 0 && identChar(value.charAt(m.start() - 1))) return false;
            int depth = 1, i = m.end();
            for (; i < value.length() && depth > 0; i++) {
                if (value.charAt(i) == '(') depth++;
                else if (value.charAt(i) == ')') depth--;
            }
            while (i < value.length() && identChar(value.charAt(i))) i++;
            while (i < value.length() && Character.isWhitespace(value.charAt(i))) i++;
            if (i < value.length() && value.charAt(i) == '(') return false;
        }
        return true;
    }

    private static boolean identChar(char c) { return Character.isLetterOrDigit(c) || c == '_' || c == '-'; }

    private static Set<String> attrNames(TagSpec.Type type) {
        Set<String> out = new java.util.HashSet<>();
        for (TagSpec.AttrSpec a : TagSpecs.COMMON.values()) if (a.type() == type) out.add(a.name().toLowerCase(Locale.ROOT));
        for (TagSpec s : TagSpecs.builtins()) for (TagSpec.AttrSpec a : s.attrs().values()) if (a.type() == type) out.add(a.name().toLowerCase(Locale.ROOT));
        return Set.copyOf(out);
    }

    /** 이 태그에서 이 속성(소문자)의 값 종류. 내장 태그 어디서든 ACTION/SRC 인 이름은 태그와 상관없이 그 종류로 본다. 모르는 속성이면 null. */
    private static TagSpec.Type attrType(String tag, String lower) {
        if (ACTION_ATTRS.contains(lower)) return TagSpec.Type.ACTION;
        if (SRC_ATTRS.contains(lower)) return TagSpec.Type.SRC;
        TagSpec.AttrSpec a = TagSpecs.COMMON.get(lower);
        if (a == null) {
            TagSpec spec = TagSpecs.get(tag);
            a = spec == null ? null : spec.attr(lower);
        }
        return a == null ? null : a.type();
    }

    /** 양방향 바인딩 값({@code {=경로}}). 문서에 들어가면 {@code bind:이름} 이 된다(UiBindings 보다 넓게 잡는다). */
    private static final Pattern TWO_WAY_VALUE = Pattern.compile("^\\s*\\{\\s*=");

    /**
     * 스크립트가 {@code bind:이름} 이나 {@code {=경로}} 로 {@code document.data} 에 묶어도 되는 속성인가.
     * 값이 나중에 데이터에서 검사 없이 들어오므로 알려진 보통 속성(value, checked, text ...)과 {@code data- aria-} 만 된다.
     * 동작·주소 속성, style, CSS 로 들어가는 모르는 속성은 안 된다.
     */
    private static boolean bindableAttr(String tag, String lower) {
        if (lower.startsWith("data-") || lower.startsWith("aria-")) return true;
        if (lower.equals("style")) return false;
        TagSpec.Type t = attrType(tag, lower);
        return t != null && t != TagSpec.Type.ACTION && t != TagSpec.Type.SRC;
    }

    /**
     * 스크립트가 쓰는 {@code style:속성} / {@code style.속성} 바인딩. {@code {경로}} 는 그릴 때 데이터에서 검사 없이 채워지므로 막고,
     * 고정 값은 {@link #setStyle} 과 같은 규칙으로 본다.
     */
    private static String styleBindViolation(String name, String prop, String value) {
        if (!STYLE_NAME.matcher(prop).matches() || value.indexOf('{') >= 0 || value.indexOf('}') >= 0 || value.indexOf(';') >= 0) {
            return I18n.tr("better_uiux.script.bind_attr", name);
        }
        if (prop.equalsIgnoreCase("src") && !safeImageSource(value)) return I18n.tr("better_uiux.script.attr_protected", name);
        return safeStyleValue(value) ? null : I18n.tr("better_uiux.script.style_image", name);
    }

    /**
     * 스크립트가 쓰려는 속성 값의 보안 검사(통과하면 null, 아니면 이유). innerHTML 의 {@link #check} 와 같은 규칙이다.
     *
     * @param serverUi 서버가 연 화면의 문서인가(미디어 주소에 {@code file:} 을 막는다)
     */
    private static String attrViolation(String tag, String name, String value, boolean serverUi) {
        if (value == null) return null;
        String lower = name.toLowerCase(Locale.ROOT);
        // 속성 바인딩(UiBindings.scan 과 같은 순서): 문서에 들어가면 값이 document.data 에서 와서 아래 검사를 거치지 않는다
        if ((lower.startsWith("style:") || lower.startsWith("style.")) && name.length() > 6) return styleBindViolation(name, name.substring(6), value);
        if (lower.startsWith("bind:") && name.length() > 5) return bindableAttr(tag, lower.substring(5)) ? null : I18n.tr("better_uiux.script.bind_attr", name);
        boolean classBind = (lower.startsWith("class:") || lower.startsWith("class.")) && name.length() > 6;
        TagSpec.Type type = attrType(tag, lower);
        // 동작 속성(onClick, onPress ...)은 script: 만(server:·모드 동작은 문서에만 쓸 수 있다)
        if (type == TagSpec.Type.ACTION) return value.startsWith("script:") ? null : I18n.tr("better_uiux.script.event_attr_value");
        // 미디어 요소의 src·poster 와 <image src> 는 팩 상대·file:·텍스처 id(원격은 막는다, 서버 화면은 file: 도), 그 밖의 주소 속성(src, href ...)은
        // 게임 텍스처와 스프라이트만(파일·네트워크·팩 주소는 문서에만 쓸 수 있다)
        if (type == TagSpec.Type.SRC && isMediaAddress(tag, lower)) {
            return safeMediaSource(value, serverUi) ? null : I18n.tr("better_uiux.script.attr_protected", name);
        }
        if (type == TagSpec.Type.SRC) return safeImageSource(value) ? null : I18n.tr("better_uiux.script.attr_protected", name);
        // 바인딩 해석(UiBindings)과 같이 trim() 한 값을 본다(U+0000-U+001F 도 지운다)
        if (!classBind && TWO_WAY_VALUE.matcher(value.trim()).find() && !bindableAttr(tag, lower)) return I18n.tr("better_uiux.script.bind_attr", name);
        if (lower.equals("style")) {
            if (!safeInlineStyle(value)) return I18n.tr("better_uiux.script.attr_protected", "style src");
            return safeStyleValue(value) ? null : I18n.tr("better_uiux.script.style_image", name);
        }
        // 알려진 속성이 아니면 CSS 속성으로 스타일에 들어간다(background-image="url(...)" 등)
        if (type == null && !TagSpecs.alwaysAllowed(lower) && !safeStyleValue(value)) return I18n.tr("better_uiux.script.style_image", name);
        return null;
    }

    private void checkAttr(String tag, String name, String value) {
        if (name == null || !ATTR_NAME.matcher(name).matches()) throw err("InvalidCharacterError", I18n.tr("better_uiux.script.bad_attr_name"));
        if (name.equalsIgnoreCase("template")) throw err("SecurityError", I18n.tr("better_uiux.script.attr_protected", name));
        String why = attrViolation(tag, name, value, doc.isServerUi());
        if (why != null) throw err("SecurityError", why);
        checkString(value, MAX_STRING);
    }

    /** 속성을 쓴다(value 가 null 이면 지운다). 대소문자만 다른 같은 이름의 속성이 있으면 그 이름을 그대로 쓴다. */
    public void setAttr(int uid, String name, String value) {
        lock();
        try {
            UiNode n = elementNode(uid);
            checkAttr(n.tag(), name, value);
            String key = existingKey(n, name);
            String old = n.attr(key);
            if (value == null ? old == null : value.equals(old)) return;
            mutation();
            doc.elementOf(n).setAttr(key, value);
        } finally {
            unlock();
        }
    }

    private static String existingKey(UiNode n, String name) {
        if (n.attributes().containsKey(name)) return name;
        for (String k : n.attributes().keySet()) if (k.equalsIgnoreCase(name)) return k;
        return name;
    }

    /**
     * textContent: 텍스트 노드면 그 글자. 요소면 {@code text} 속성이 있으면 그 값, 없으면 자식 노드의 글자를 차례로 이은 것
     * (자식 요소도 같은 규칙으로). 위젯이 보여 주는 글자와 같은 값을 돌려주기 위해서다.
     */
    public String text(int uid) {
        lock();
        try {
            StringBuilder sb = new StringBuilder();
            textContent(node(uid), sb);
            return sb.toString();
        } finally {
            unlock();
        }
    }

    private static void textContent(UiNode n, StringBuilder sb) {
        if (n.isText()) {
            sb.append(n.text());
            return;
        }
        String attr = n.attr("text");
        if (attr != null) {
            sb.append(attr);
            return;
        }
        for (UiNode c : n.childNodes()) {
            if (sb.length() > MAX_XML) return;
            textContent(c, sb);
        }
    }

    /**
     * textContent 쓰기: 텍스트 노드면 글자를 바꾼다. 요소면 자식 노드를 모두 지우고 텍스트 노드 하나(빈 글자면 없음)로 바꾼다.
     * 이때 {@code text} 속성은 지운다(속성이 본문보다 앞서 보이기 때문이다).
     */
    public void setText(int uid, String text) {
        lock();
        try {
            checkString(text, MAX_STRING);
            UiNode n = node(uid);
            String value = text == null ? "" : text;
            if (n.isText()) {
                if (value.equals(n.text())) return;
                mutation();
                doc.setTextData(n, value);
                return;
            }
            List<UiNode> all = n.childNodes();
            boolean hasAttr = n.attr("text") != null;
            if (!hasAttr && all.size() == 1 && all.get(0).isText() && !value.isEmpty()) {   // 글자 하나뿐이면 그 노드를 고친다(가장 흔한 경우)
                if (!value.equals(all.get(0).text())) {
                    mutation();
                    doc.setTextData(all.get(0), value);
                }
                return;
            }
            if (value.isEmpty() && all.isEmpty() && !hasAttr) return;
            mutation();
            for (UiNode c : new ArrayList<>(all)) doc.removeNode(c);
            if (hasAttr) doc.elementOf(n).setAttr("text", null);
            if (!value.isEmpty()) doc.insertNode(n, UiNode.textNode(value), null);
        } finally {
            unlock();
        }
    }

    /** 새 텍스트 노드(문서에 붙지 않음). */
    public int createText(String data) {
        lock();
        try {
            checkString(data, MAX_STRING);
            return handle(UiNode.textNode(data));
        } finally {
            unlock();
        }
    }

    /** 텍스트 노드의 글자. */
    public String data(int uid) {
        lock();
        try {
            UiNode n = node(uid);
            if (!n.isText()) throw err("InvalidNodeTypeError", I18n.tr("better_uiux.script.dom.not_text"));
            return n.text();
        } finally {
            unlock();
        }
    }

    public void setData(int uid, String data) {
        lock();
        try {
            checkString(data, MAX_STRING);
            UiNode n = node(uid);
            if (!n.isText()) throw err("InvalidNodeTypeError", I18n.tr("better_uiux.script.dom.not_text"));
            String v = data == null ? "" : data;
            if (v.equals(n.text())) return;
            mutation();
            doc.setTextData(n, v);
        } finally {
            unlock();
        }
    }

    // ---- 스타일 ----

    /** 인라인 스타일 하나를 바꾼다(value 가 null 이면 지운다). 루트의 {@code --이름} 은 문서 CSS 변수다. */
    public void setStyle(int uid, String prop, String value) {
        lock();
        try {
            if (prop == null || !STYLE_NAME.matcher(prop).matches()) throw err("SyntaxError", I18n.tr("better_uiux.script.bad_style_name"));
            checkString(value, MAX_STRING);
            if (value != null && (value.indexOf(';') >= 0 || value.indexOf('{') >= 0 || value.indexOf('}') >= 0)) {
                throw err("SyntaxError", I18n.tr("better_uiux.script.dom.bad_style_value"));
            }
            if (prop.equalsIgnoreCase("src") && !safeImageSource(value)) {          // 속성과 같은 규칙(스타일로 돌아가지 못하게)
                throw err("SecurityError", I18n.tr("better_uiux.script.attr_protected", prop));
            }
            if (!safeStyleValue(value)) throw err("SecurityError", I18n.tr("better_uiux.script.style_image", prop));   // 이미지 함수는 속성 이름과 상관없이(--변수 포함)
            UiNode n = elementNode(uid);
            String old = n.attr("style");
            mutation();
            doc.elementOf(n).setStyle(prop, value);
        } finally {
            unlock();
        }
    }

    /** 해석된(computed) 스타일 값. 필요하면 먼저 레이아웃한다. 문서에 없거나 레이아웃 전이면 null. */
    public String computed(int uid, String prop) {
        nodeLocked(uid);
        ensureLayout();
        lock();
        try {
            UiNode n = elementNode(uid);
            UiElement el = doc.elementOf(n);
            return prop == null ? null : el.style(dev.magyul.betteruiux.core.style.Stylesheet.propName(prop));
        } finally {
            unlock();
        }
    }

    /** 레이아웃 사각형 {x, y, w, h}(GUI 픽셀). 필요하면 먼저 레이아웃한다. 화면에 없으면 모두 0. */
    public double[] rect(int uid) {
        nodeLocked(uid);
        ensureLayout();
        lock();
        try {
            UiNode n = elementNode(uid);
            LayoutBox b = doc.elementOf(n).box();
            return b == null ? new double[4] : new double[] {b.x, b.y, b.w, b.h};
        } finally {
            unlock();
        }
    }

    /** {화면 너비, 화면 높이}. */
    public double[] viewport() {
        lock();
        try {
            LayoutBox l = doc.layout();
            return l == null ? new double[2] : new double[] {l.w, l.h};
        } finally {
            unlock();
        }
    }

    // ---- 만들기 / 옮기기 ----

    /** 문서에 붙지 않은 새 요소. */
    public int create(String tag) {
        lock();
        try {
            if (tag == null || !TAG_NAME.matcher(tag).matches()) throw err("InvalidCharacterError", I18n.tr("better_uiux.script.dom.bad_tag", String.valueOf(tag)));
            if (BAD_TAGS.contains(tag.toLowerCase(Locale.ROOT))) throw err("SecurityError", I18n.tr("better_uiux.script.bad_element", tag));
            return handle(new UiNode(tag));
        } finally {
            unlock();
        }
    }

    public int cloneNode(int uid, boolean deep) {
        lock();
        try {
            UiNode n = node(uid);
            UiNode c;
            if (n.isText()) {
                c = UiNode.textNode(n.text());
            } else if (deep) {
                if (size(n, MAX_SUBTREE + 1) > MAX_SUBTREE) throw err("QuotaExceededError", I18n.tr("better_uiux.script.dom.too_many_nodes", MAX_SUBTREE));
                c = n.copy();
            } else {                                                    // 얕은 복사: 속성만(텍스트 노드도 자식이라 복사하지 않는다)
                c = new UiNode(n.tag());
                c.attributes().putAll(n.attributes());
            }
            return handle(c);
        } finally {
            unlock();
        }
    }

    private static int size(UiNode n, int stop) {
        int count = 1;
        for (UiNode c : n.childNodes()) {
            if (count >= stop) return count;
            count += size(c, stop - count);
        }
        return count;
    }

    /** child 를 parent 의 ref 앞에 넣는다(ref 가 0 이면 맨 뒤). 이미 다른 곳에 있으면 옮긴다. */
    public void insertBefore(int parentUid, int childUid, int refUid) {
        lock();
        try {
            UiNode parent = node(parentUid), child = node(childUid), ref = refUid == 0 ? null : node(refUid);
            if (parent.isText()) throw err("HierarchyRequestError", I18n.tr("better_uiux.xml.text_children"));
            if (child == doc.root()) throw err("HierarchyRequestError", I18n.tr("better_uiux.script.dom.move_root"));
            if (child.isAncestorOf(parent)) throw err("HierarchyRequestError", I18n.tr("better_uiux.xml.cycle"));
            if (ref != null && ref.parent() != parent) throw err("NotFoundError", I18n.tr("better_uiux.script.dom.not_child"));
            if (ref == child) return;
            if (size(child, MAX_SUBTREE + 1) > MAX_SUBTREE) throw err("QuotaExceededError", I18n.tr("better_uiux.script.dom.too_many_nodes", MAX_SUBTREE));
            checkDepth(parent, child);
            mutation();
            doc.insertNode(parent, child, ref);
        } finally {
            unlock();
        }
    }

    /** 부모에서 떼어낸다(루트는 안 된다). */
    public void remove(int uid) {
        lock();
        try {
            UiNode n = node(uid);
            if (n == doc.root()) throw err("HierarchyRequestError", I18n.tr("better_uiux.script.remove_root"));
            UiNode p = n.parent();
            if (p == null) return;
            mutation();
            doc.removeNode(n);
        } finally {
            unlock();
        }
    }

    // ---- XML(innerHTML) ----

    public String outerXml(int uid) {
        lock();
        try {
            StringBuilder sb = new StringBuilder();
            UiNode n = node(uid);
            if (n.isText()) return escape(n.text(), false);
            write(n, sb);
            return sb.toString();
        } finally {
            unlock();
        }
    }

    public String innerXml(int uid) {
        lock();
        try {
            UiNode n = node(uid);
            if (n.isText()) return "";
            StringBuilder sb = new StringBuilder();
            for (UiNode c : n.childNodes()) write(c, sb);
            return sb.toString();
        } finally {
            unlock();
        }
    }

    private static void write(UiNode n, StringBuilder sb) {
        if (n.isText()) {
            sb.append(escape(n.text(), false));
            return;
        }
        sb.append('<').append(n.tag());
        for (Map.Entry<String, String> a : n.attributes().entrySet()) {
            sb.append(' ').append(a.getKey()).append("=\"").append(escape(a.getValue(), true)).append('"');
        }
        if (n.childNodes().isEmpty()) {
            sb.append("/>");
            return;
        }
        sb.append('>');
        for (UiNode c : n.childNodes()) write(c, sb);
        sb.append("</").append(n.tag()).append('>');
    }

    static String escape(String s, boolean attr) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append(attr ? "&quot;" : "\"");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    /** XML 조각(요소와 글자가 섞여도 된다)을 파싱해 검사하고, 맨 위 노드들(텍스트 노드 포함)을 떼어 돌려준다. */
    private List<UiNode> parseFragment(String xml, UiNode parent) {
        checkString(xml, MAX_XML);
        if (xml == null) xml = "";
        UiNode wrap;
        try {
            wrap = UiParser.parse("<fragment>" + xml + "</fragment>");
        } catch (UiParseException e) {
            if (e.tooDeep()) throw err("QuotaExceededError", e.getMessage());
            throw err("SyntaxError", I18n.tr("better_uiux.script.xml_error", e.getMessage()) + " " + I18n.tr("better_uiux.script.dom.uiml_hint"));
        }
        String why = check(wrap, true, doc.isServerUi());
        if (why != null) throw err("SecurityError", why);
        if (size(wrap, MAX_SUBTREE + 2) > MAX_SUBTREE + 1) throw err("QuotaExceededError", I18n.tr("better_uiux.script.dom.too_many_nodes", MAX_SUBTREE));
        for (UiNode k : wrap.children()) checkDepth(parent, k);           // 감싼 <fragment> 대신 parent 아래에 들어간다
        List<UiNode> kids = new ArrayList<>(wrap.childNodes());
        for (UiNode k : kids) k.detach();
        return kids;
    }

    /** 위험한 요소/이벤트 속성이 없는지(없으면 null, 있으면 이유). @param serverUi 서버가 연 화면의 문서인가({@link #attrViolation}) */
    static String check(UiNode root, boolean skipRoot, boolean serverUi) {
        List<UiNode> stack = new ArrayList<>(List.of(root));
        while (!stack.isEmpty()) {
            UiNode n = stack.remove(stack.size() - 1);
            if (!(skipRoot && n == root)) {
                if (BAD_TAGS.contains(n.tag().toLowerCase(Locale.ROOT))) return I18n.tr("better_uiux.script.bad_element", n.tag());
                for (Map.Entry<String, String> a : n.attributes().entrySet()) {
                    String why = attrViolation(n.tag(), a.getKey(), a.getValue(), serverUi);
                    if (why != null) return why;
                }
            }
            stack.addAll(n.children());
        }
        return null;
    }

    /**
     * child 를 parent 아래에 넣어도 트리가 {@link UiNode#MAX_DEPTH} 층을 넘지 않는지. 떨어져 있는 트리에도 같이 적용해, 떼어 둔 채로 깊게 쌓은 뒤
     * 붙이는 길도 막는다(스타일·레이아웃·그리기 재귀가 렌더 스레드에서 넘치면 게임이 튕긴다).
     */
    private static void checkDepth(UiNode parent, UiNode child) {
        if (parent.depth() + child.height() > UiNode.MAX_DEPTH) throw err("QuotaExceededError", I18n.tr("better_uiux.xml.too_deep", UiNode.MAX_DEPTH));
    }

    /** 자식 노드를 모두 XML 조각(글자는 텍스트 노드가 된다)으로 바꾼다. */
    public void setInnerXml(int uid, String xml) {
        lock();
        try {
            UiNode n = elementNode(uid);
            List<UiNode> kids = parseFragment(xml, n);
            mutation();
            for (UiNode c : new ArrayList<>(n.childNodes())) doc.removeNode(c);
            for (UiNode k : kids) doc.insertNode(n, k, null);
            doc.invalidate();
        } finally {
            unlock();
        }
    }

    /** 요소를 XML 조각으로 바꾼다(루트는 안 된다). */
    public void setOuterXml(int uid, String xml) {
        lock();
        try {
            UiNode n = node(uid), p = n.parent();
            if (n == doc.root()) throw err("NoModificationAllowedError", I18n.tr("better_uiux.script.remove_root"));
            if (p == null) throw err("NoModificationAllowedError", I18n.tr("better_uiux.script.dom.detached"));
            List<UiNode> kids = parseFragment(xml, p);
            mutation();
            for (UiNode k : kids) doc.insertNode(p, k, n);
            doc.removeNode(n);
        } finally {
            unlock();
        }
    }

    /** insertAdjacentHTML: where = beforebegin / afterbegin / beforeend / afterend. 만든 노드들(텍스트 포함)을 돌려준다. */
    public int[] insertAdjacent(int uid, String where, String xml) {
        lock();
        try {
            UiNode n = elementNode(uid);
            String w = where == null ? "" : where.toLowerCase(Locale.ROOT);
            UiNode parent;
            UiNode ref;
            switch (w) {
                case "beforebegin" -> { parent = n.parent(); ref = n; }
                case "afterend" -> { parent = n.parent(); ref = n.siblingNode(1); }
                case "afterbegin" -> { parent = n; ref = n.childNodes().isEmpty() ? null : n.childNodes().get(0); }
                case "beforeend" -> { parent = n; ref = null; }
                default -> throw err("SyntaxError", I18n.tr("better_uiux.script.dom.bad_position", String.valueOf(where)));
            }
            if (parent == null) throw err("NoModificationAllowedError", I18n.tr("better_uiux.script.dom.detached"));
            List<UiNode> kids = parseFragment(xml, parent);
            mutation();
            for (UiNode k : kids) doc.insertNode(parent, k, ref);
            return handles(kids);
        } finally {
            unlock();
        }
    }

    // ---- 포커스 ----

    public int focused() {
        lock();
        try {
            UiElement f = doc.focusedElement();
            return f == null ? 0 : handle(f.node());
        } finally {
            unlock();
        }
    }

    /** 포커스 이동은 위젯과 IME(게임)를 건드리므로 렌더 스레드에서 한다. */
    public void focus(int uid) {
        UiNode n = nodeLocked(uid);
        onRender(() -> {
            if (connected(n)) doc.focus(doc.elementOf(n));
        });
    }

    public void blur(int uid) {
        onRender(() -> {
            UiElement f = doc.focusedElement();
            if (f != null && f.node().uid() == uid) doc.focus(null);
        });
    }

    /** 락을 잡고 핸들 → 노드(없으면 오류). */
    private UiNode nodeLocked(int uid) {
        lock();
        try {
            return node(uid);
        } finally {
            unlock();
        }
    }

    // ---- 이벤트 리스너 / 보류된 기본 동작 ----

    /** document 와 window 에 붙은 리스너의 uid(문서 노드가 아니다). */
    public static final int DOCUMENT = -1, WINDOW = -2;
    private static final Map<String, String> ALIAS = Map.ofEntries(
            Map.entry("pointerdown", "mousedown"), Map.entry("pointerup", "mouseup"), Map.entry("pointermove", "mousemove"),
            Map.entry("pointerover", "mouseover"), Map.entry("pointerout", "mouseout"),
            Map.entry("pointerenter", "mouseenter"), Map.entry("pointerleave", "mouseleave"));
    private static final int PENDING = 0, SETTLED = 1, CANCELED = 2, RUN = 3;

    /** uid → 종류 → {전체 리스너 수, passive 가 아닌 리스너 수}. 스크립트 스레드가 쓰고 렌더 스레드가 읽는다. */
    private final Map<Integer, Map<String, int[]>> listeners = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<Integer, java.util.concurrent.atomic.AtomicInteger> pending = new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.concurrent.atomic.AtomicInteger nextEvent = new java.util.concurrent.atomic.AtomicInteger();
    private volatile Runnable onSettle = () -> { };
    private volatile Consumer<UiElement> onActivate = el -> { };

    /** 보류된 기본 동작이 풀렸을 때(렌더 스레드에서 처리하게 한다), el.click() 의 기본 동작을 실행할 곳. */
    public void setEventHooks(Runnable settle, Consumer<UiElement> activate) {
        this.onSettle = settle == null ? () -> { } : settle;
        this.onActivate = activate == null ? el -> { } : activate;
    }

    /** 리스너 수를 바꾼다(delta = +1 등록, -1 해제). */
    public void listen(int uid, String type, boolean passive, int delta) {
        if (type == null || type.length() > 64 || delta == 0) return;
        if (uid != DOCUMENT && uid != WINDOW) nodeLocked(uid);           // 아는 노드인지 확인
        String t = type.toLowerCase(Locale.ROOT);
        synchronized (listeners) {
            Map<String, int[]> m = listeners.computeIfAbsent(uid, k -> new java.util.concurrent.ConcurrentHashMap<>());
            int[] c = m.computeIfAbsent(t, k -> new int[2]);
            int[] next = {Math.max(0, c[0] + delta), Math.max(0, c[1] + (passive ? 0 : delta))};
            if (next[0] == 0) m.remove(t);
            else m.put(t, next);
            if (m.isEmpty()) listeners.remove(uid);
        }
    }

    private boolean has(UiNode target, String type, boolean activeOnly) {
        if (listeners.isEmpty()) return false;
        String alias = ALIAS.get(type);
        if (check(DOCUMENT, type, alias, activeOnly) || check(WINDOW, type, alias, activeOnly)) return true;
        for (UiNode n = target; n != null; n = n.parent()) if (check(n.uid(), type, alias, activeOnly)) return true;
        return false;
    }

    private boolean check(int uid, String type, String alias, boolean activeOnly) {
        Map<String, int[]> m = listeners.get(uid);
        if (m == null) return false;
        int[] c = m.get(type);
        if (c != null && (activeOnly ? c[1] > 0 : c[0] > 0)) return true;
        int[] a = alias == null ? null : m.get(alias);
        return a != null && (activeOnly ? a[1] > 0 : a[0] > 0);
    }

    /** 경로(또는 document/window)에 리스너가 있는지. 렌더 스레드에서 불린다. */
    public boolean wants(String type, UiNode target) { return has(target, type, false); }

    /** target 에서 뿌리 바로 아래까지의 요소에 리스너가 있는지(뿌리·document·window 빼고, {@code UiDocument.pressTargetAt}). 렌더 스레드에서 불린다. */
    public boolean wantsOnElement(String type, UiNode target) {
        if (listeners.isEmpty()) return false;
        String alias = ALIAS.get(type);
        for (UiNode n = target; n != null && n.parent() != null; n = n.parent()) if (check(n.uid(), type, alias, false)) return true;
        return false;
    }

    /** 경로에 passive 가 아닌 리스너가 있는지. */
    public boolean holds(String type, UiNode target) { return has(target, type, true); }

    /** 보류할 기본 동작 번호를 만든다. */
    public int reserve() {
        int id = nextEvent.incrementAndGet();
        pending.put(id, new java.util.concurrent.atomic.AtomicInteger(PENDING));
        return id;
    }

    /** {@code await event.cancel()}: 아직 실행되지 않은 기본 동작을 막는다. @return 막았으면 true */
    public boolean cancelDefault(int eventId) {
        java.util.concurrent.atomic.AtomicInteger st = pending.get(eventId);
        if (st == null) return false;
        return st.compareAndSet(PENDING, CANCELED) || st.compareAndSet(SETTLED, CANCELED) || st.get() == CANCELED;
    }

    /** 스크립트가 이 이벤트의 처리를 끝냈다(리스너가 돌려준 Promise 까지): 취소가 없으면 기본 동작을 실행하게 한다. */
    public void settleDefault(int eventId) {
        java.util.concurrent.atomic.AtomicInteger st = pending.get(eventId);
        if (st != null) st.compareAndSet(PENDING, SETTLED);
        onSettle.run();
    }

    /** 0 = 기다림, 1 = 실행, 2 = 버림. 렌더 스레드에서 불린다. */
    public int resolve(int eventId, boolean expired) {
        java.util.concurrent.atomic.AtomicInteger st = pending.get(eventId);
        if (st == null) return 1;
        if (st.compareAndSet(SETTLED, RUN) || expired && st.compareAndSet(PENDING, RUN)) {
            pending.remove(eventId);
            return 1;
        }
        if (st.get() == CANCELED) {
            pending.remove(eventId);
            return 2;
        }
        return 0;
    }

    /** target 에서 루트까지의 uid(핸들로 등록한다). */
    public int[] path(UiNode target) {
        lock();
        try {
            List<UiNode> p = new ArrayList<>();
            for (UiNode n = target; n != null; n = n.parent()) p.add(n);
            return handles(p);
        } finally {
            unlock();
        }
    }

    /** {@code el.click()} 의 기본 동작(버튼 onClick, 체크박스 토글 ...). 렌더 스레드에서 실행된다. */
    public void click(int uid) {
        UiNode n;
        lock();
        try {
            n = elementNode(uid);
        } finally {
            unlock();
        }
        onActivate.accept(doc.elementOf(n));
    }

    // ---- popover / 토스트 ----

    /** {@code el.showPopover()/hidePopover()/togglePopover()}: 렌더 스레드에서 연다/닫는다. @param action show|hide|toggle */
    public void popover(int uid, String action) {
        UiNode n;
        lock();
        try {
            n = elementNode(uid);
            if (!n.tag().equals("popover")) throw err("NotSupportedError", I18n.tr("better_uiux.script.dom.not_popover"));
        } finally {
            unlock();
        }
        UiElement el = doc.elementOf(n);
        renderThread.execute(() -> {
            boolean open = "true".equals(el.attr("open")) || "".equals(el.attr("open"));
            boolean want = switch (String.valueOf(action)) {
                case "show" -> true;
                case "hide" -> false;
                default -> !open;
            };
            if (want) doc.openPopover(el, null, null);
            else doc.closePopover(el);
        });
    }

    /** {@code document.toast(글자, {type, duration})}. */
    public void toast(String text, String type, double durationMs) {
        String t = checkString(text == null ? "" : text, MAX_STRING);
        renderThread.execute(() -> doc.toast(t, type, (int) Math.max(0, Math.min(30_000, durationMs))));
    }

    // ---- <audio> / <video> ----

    /** 미디어 상태 배열의 칸(스크립트 다리와 같이 쓴다). */
    public static final int M_IS_MEDIA = 0, M_READY = 1, M_FAILED = 2, M_PLAYING = 3, M_STARTED = 4, M_ENDED = 5, M_POS_MS = 6,
            M_DUR_MS = 7, M_MUTED = 8, M_VOLUME = 9, M_READY_STATE = 10, M_LEN = 11;

    private final java.util.concurrent.atomic.AtomicLong mediaSeq = new java.util.concurrent.atomic.AtomicLong();
    /** uid → {요청 번호, 멈춤(-1 모름/0/1), 이동 ms(-1 없음)}: 렌더 스레드가 아직 처리하지 않은 조작. */
    private final Map<Integer, long[]> mediaPending = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<Integer, Long> mediaApplied = new java.util.concurrent.ConcurrentHashMap<>();

    private static boolean isMediaTag(String tag) { return "audio".equals(tag) || "video".equals(tag); }

    /**
     * {@code <audio>}/{@code <video>} 의 재생 상태({@code M_*} 칸). 미디어 요소가 아니면 {@code [0]}.
     * 렌더 스레드가 아직 처리하지 않은 {@link #mediaControl} 은 결과를 미리 덧씌운다({@code el.play()} 바로 뒤의 {@code el.paused === false}).
     */
    public double[] media(int uid) {
        UiNode n;
        lock();
        try {
            n = elementNode(uid);
        } finally {
            unlock();
        }
        if (!isMediaTag(n.tag())) return new double[] {0};
        UiDocument.MediaHost h = doc.mediaHost();
        UiDocument.MediaState st = h == null ? null : h.state(n);
        double[] r = new double[M_LEN];
        r[M_IS_MEDIA] = 1;
        boolean video = "video".equals(n.tag());
        if (st == null) {
            r[M_MUTED] = dev.magyul.betteruiux.core.doc.BuiltinWidgets.MediaAttrs.flag(n.attr("muted"), video) ? 1 : 0;
            r[M_VOLUME] = dev.magyul.betteruiux.core.doc.BuiltinWidgets.MediaAttrs.volume(n.attr("volume"));
            r[M_DUR_MS] = -1;
        } else {
            r[M_READY] = st.ready() ? 1 : 0;
            r[M_FAILED] = st.failed() ? 1 : 0;
            r[M_PLAYING] = st.playing() ? 1 : 0;
            r[M_STARTED] = st.started() ? 1 : 0;
            r[M_ENDED] = st.ended() ? 1 : 0;
            r[M_POS_MS] = st.positionMs();
            r[M_DUR_MS] = st.ready() && st.durationMs() > 0 ? st.durationMs() : -1;
            r[M_MUTED] = st.muted() ? 1 : 0;
            r[M_VOLUME] = st.volume();
        }
        long[] p = mediaPending.get(uid);
        if (p != null && p[0] > mediaApplied.getOrDefault(uid, 0L)) {
            if (p[1] >= 0) {
                r[M_PLAYING] = p[1] == 0 ? 1 : 0;
                if (p[1] == 0) {
                    r[M_STARTED] = 1;
                    r[M_ENDED] = 0;
                }
            }
            if (p[2] >= 0) {
                r[M_POS_MS] = p[2];
                r[M_ENDED] = 0;
            }
        }
        r[M_READY_STATE] = r[M_READY] == 1 ? 4 : 0;                      // HAVE_ENOUGH_DATA(파일을 통째로 갖고 있다) / HAVE_NOTHING
        return r;
    }

    /** 재생 실패 사유(없으면 null). */
    public String mediaError(int uid) {
        UiNode n;
        lock();
        try {
            n = elementNode(uid);
        } finally {
            unlock();
        }
        UiDocument.MediaHost h = doc.mediaHost();
        UiDocument.MediaState st = h == null || !isMediaTag(n.tag()) ? null : h.state(n);
        return st == null || !st.failed() ? null : st.error() == null ? "" : st.error();
    }

    /**
     * 재생 조작({@code "play"}, {@code "pause"}, {@code "seek"} + ms). 렌더 스레드에서 실행된다(소리 엔진은 렌더 스레드에서만 쓴다).
     * 음소거/볼륨/반복은 속성으로 바꾼다(스크립트의 {@code el.muted = true} 가 속성을 쓴다).
     */
    public void mediaControl(int uid, String action, double value) {
        UiNode n;
        lock();
        try {
            n = elementNode(uid);
        } finally {
            unlock();
        }
        if (!isMediaTag(n.tag())) throw err("NotSupportedError", I18n.tr("better_uiux.script.dom.not_media"));
        long[] p;
        switch (action == null ? "" : action) {
            case "play" -> p = new long[] {0, 0, -1};
            case "pause" -> p = new long[] {0, 1, -1};
            case "seek" -> {
                if (!Double.isFinite(value)) throw new IllegalArgumentException(I18n.tr("better_uiux.script.dom.bad_time"));
                p = new long[] {0, -1, Math.max(0, Math.round(value))};
            }
            default -> throw err("NotSupportedError", I18n.tr("better_uiux.script.dom.not_media"));
        }
        long seq = mediaSeq.incrementAndGet();
        p[0] = seq;
        mediaPending.merge(uid, p, (old, add) -> new long[] {add[0], add[1] >= 0 ? add[1] : old[1], add[2] >= 0 ? add[2] : old[2]});
        String a = action;
        double v = Math.max(0, value);
        renderThread.execute(() -> {
            UiDocument.MediaHost h = doc.mediaHost();
            if (h != null) h.control(n, a, v);
            mediaApplied.merge(uid, seq, Math::max);
            mediaPending.computeIfPresent(uid, (k, cur) -> cur[0] <= seq ? null : cur);
        });
    }

    // ---- 그 밖 ----

    public String translate(String key, String[] args) {
        Object[] a = args == null ? new Object[0] : java.util.Arrays.stream(args).limit(16).toArray();
        return doc.translate(key == null ? "" : key, a);
    }

    /** 마인크래프트 명령 한 줄(앞의 / 없이). {@link CommandPolicy} 를 통과해야 한다. */
    public void command(String line) {
        admitCommand(line);
        if (commandSink == null) throw err("NotAllowedError", I18n.tr("better_uiux.script.command_sink_missing"));
        commandSink.accept(CommandPolicy.normalize(line));
    }

    /**
     * 명령 한 줄을 이 문서의 정책(허용 목록, 초당 한도)과 이 작업의 개수 한도에 센다. 실행은 하지 않는다.
     * 스크립트의 {@link #command} 와 명령을 보내는 모듈({@code uiux:chat})이 같이 쓴다. 스크립트 스레드에서.
     */
    public void admitCommand(String line) {
        if (commands >= policy.maxPerCall() && policy.maxPerCall() > 0) throw err("QuotaExceededError", I18n.tr("better_uiux.script.too_many_commands"));
        String why = policy.check(line);
        if (why != null) throw err("NotAllowedError", why);
        commands++;
    }

    /** 일반 채팅 한 줄을 이 문서의 정책(글자, 채팅 한도)에 센다. 보내지는 않는다. */
    public void admitChat(String text) {
        String why = policy.checkChat(text);
        if (why != null) throw err("NotAllowedError", why);
    }

    /** 문서에 경고를 남긴다(스크립트 콘솔의 warn/error). */
    private volatile Consumer<String> errorSink;

    /** 스크립트의 잡히지 않은 오류("Uncaught Error: ...
    at ...")를 받을 곳. ScriptHost 가 연결한다. */
    public void setErrorSink(Consumer<String> sink) { this.errorSink = sink; }

    /** 잡히지 않은 스크립트 오류. 받을 곳이 없으면 false(스크립트가 콘솔로 대신 남긴다). */
    public boolean reportError(String text) {
        Consumer<String> s = errorSink;
        if (s == null) return false;
        String t = text == null ? "" : text;
        s.accept(t.length() > MAX_STRING ? t.substring(0, MAX_STRING) : t);
        return true;
    }

    // ---- document.data ----

    /** {@code document.data} 값 하나의 JSON 글자 상한. */
    public static final int MAX_DATA_JSON = 262_144;

    /**
     * {@code document.data.이름 = 값}: 값을 JSON 으로 받아 문서의 스크립트 데이터로 둔다({@code {이름}}, {@code {이름.0.필드}} 로 읽힌다).
     *
     * @return 정했으면 true, 같은 이름의 Java 바인딩(HUD 값 등)에 가려져 거부했으면 false(경고는 문서에 한 번 남는다)
     */
    public boolean dataSet(String name, String json) {
        checkDataName(name);
        if (json == null) throw err("TypeError", I18n.tr("better_uiux.script.data.not_json", name));
        if (json.length() > MAX_DATA_JSON) throw err("QuotaExceededError", I18n.tr("better_uiux.script.data.too_large", name, MAX_DATA_JSON));
        Object value;
        try {
            value = Json.parse(json);
        } catch (IllegalArgumentException e) {
            throw err("DataCloneError", I18n.tr("better_uiux.script.data.not_json", name));
        }
        return doc.setScriptData(name, value);
    }

    // ---- 데이터 칸의 가상 커서와 칸 값(F11e): document.slotCursor, slotclick 의 e.setCarried / e.setItem ----

    /** {@code document.slotCursor} 읽기: JSON(비었으면 null). */
    public String slotCursorGet() {
        Object v = doc.slotCursor();
        if (v == null) return null;
        try {
            return Json.write(v);
        } catch (RuntimeException e) {
            return Json.write(String.valueOf(v));
        }
    }

    /** {@code document.slotCursor = 값}: JSON(null 이면 비운다). */
    public void slotCursorSet(String json) { doc.setSlotCursor(json == null ? null : parseItem(json)); }

    /** {@code e.setItem(값)}: {@code items} 칸 {@code uid} 의 목록에서 {@code index} 번을 바꾼다. 썼으면 true. */
    public boolean slotSetItem(int uid, int index, String json) { return doc.setSlotItem(node(uid), index, json == null ? null : parseItem(json)); }

    private static Object parseItem(String json) {
        if (json.length() > MAX_DATA_JSON) throw err("QuotaExceededError", I18n.tr("better_uiux.script.data.too_large", "slot", MAX_DATA_JSON));
        try {
            return Json.parse(json);
        } catch (IllegalArgumentException e) {
            throw err("DataCloneError", I18n.tr("better_uiux.script.data.not_json", "slot"));
        }
    }

    /** {@code document.data.이름} 읽기: JSON(없으면 null). */
    public String dataGet(String name) {
        checkDataName(name);
        return doc.scriptDataJson(name);
    }

    /** {@code Object.keys(document.data)}. */
    public String[] dataKeys() { return doc.scriptDataNames().toArray(new String[0]); }

    /** {@code delete document.data.이름}. */
    public void dataRemove(String name) {
        checkDataName(name);
        doc.removeScriptData(name);
    }

    private static void checkDataName(String name) {
        if (name == null || !UiDocument.DATA_NAME.matcher(name).matches()) {
            throw err("SyntaxError", I18n.tr("better_uiux.script.data.bad_name", String.valueOf(name)));
        }
    }

    public void warn(String message) { doc.warn(checkString(message == null ? "" : message.length() > MAX_STRING ? message.substring(0, MAX_STRING) : message, MAX_STRING)); }
}

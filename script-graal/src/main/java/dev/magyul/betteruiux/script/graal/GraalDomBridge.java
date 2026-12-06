package dev.magyul.betteruiux.script.graal;

import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.script.ScriptDom;
import dev.magyul.betteruiux.core.script.ScriptStorage;
import java.math.BigInteger;
import org.graalvm.polyglot.HostAccess;
import org.graalvm.polyglot.proxy.ProxyArray;

/**
 * 스크립트의 문서·저장소 API 가 부르는 다리. {@link HostAccess.Export} 가 붙은 메서드만 스크립트에서 보인다(그 밖의 메서드, 필드,
 * getClass 는 보이지 않는다). 값은 원시값/문자열과 {@link ProxyArray} 로만 돌려준다.
 * 부트스트랩이 이 객체를 클로저에 숨기고 전역에서 지우므로 사용자 스크립트는 직접 부를 수 없다.
 */
public final class GraalDomBridge {
    private volatile ScriptDom dom;
    private volatile ScriptStorage local, global;
    /** 월드 저장소(F12a). null 이면 월드 밖. */
    private volatile ScriptStorage world;
    private final ScriptStorage memoryLocal = new ScriptStorage(null, ScriptStorage.Limits.DEFAULT, System::currentTimeMillis);
    private final ScriptStorage memoryGlobal = new ScriptStorage(null, ScriptStorage.Limits.DEFAULT, System::currentTimeMillis);
    /** 이 런타임이 바꾼 저장소 변경의 출처 표시(자기 변경으로는 storage 이벤트를 받지 않는다). */
    final Object origin = new Object();

    void setDom(ScriptDom d) { this.dom = d; }

    void setStorage(ScriptStorage l, ScriptStorage g) {
        this.local = l;
        this.global = g;
    }

    void setWorldStorage(ScriptStorage w) { this.world = w; }

    ScriptStorage storage(int area) {
        if (area == 2) {
            ScriptStorage w = world;
            if (w == null) throw new ScriptDom.DomError("InvalidStateError", I18n.tr("better_uiux.script.storage.no_world"));
            return w;
        }
        ScriptStorage s = area == 1 ? global : local;
        return s != null ? s : area == 1 ? memoryGlobal : memoryLocal;
    }

    private ScriptDom d() {
        ScriptDom x = dom;
        if (x == null) throw new ScriptDom.DomError("InvalidStateError", I18n.tr("better_uiux.script.dom.unavailable"));
        return x;
    }

    static ProxyArray ints(int[] a) {
        Object[] o = new Object[a.length];
        for (int i = 0; i < a.length; i++) o[i] = a[i];
        return ProxyArray.fromArray(o);
    }

    static ProxyArray doubles(double[] a) {
        Object[] o = new Object[a.length];
        for (int i = 0; i < a.length; i++) o[i] = a[i];
        return ProxyArray.fromArray(o);
    }

    static ProxyArray strings(String[] a) { return ProxyArray.fromArray((Object[]) a.clone()); }

    // ---- 문서 ----

    @HostAccess.Export public boolean hasDocument() { return dom != null; }

    /** 잡히지 않은 스크립트 오류를 오류 화면으로 보낸다. 받을 문서가 없으면(Worker 등) false: 스크립트가 콘솔로 남긴다. */
    @HostAccess.Export public boolean reportError(String text) {
        ScriptDom x = dom;
        return x != null && x.reportError(text);
    }

    @HostAccess.Export public int root() { return d().root(); }

    @HostAccess.Export public int byId(String id) { return d().byId(id); }

    @HostAccess.Export public int query(int scope, String sel) { return d().query(scope, sel); }

    @HostAccess.Export public ProxyArray queryAll(int scope, String sel) { return ints(d().queryAll(scope, sel)); }

    @HostAccess.Export public boolean matches(int uid, String sel) { return d().matches(uid, sel); }

    @HostAccess.Export public int closest(int uid, String sel) { return d().closest(uid, sel); }

    @HostAccess.Export public String tag(int uid) { return d().tag(uid); }

    @HostAccess.Export public int parent(int uid) { return d().parent(uid); }

    @HostAccess.Export public ProxyArray children(int uid) { return ints(d().children(uid)); }

    @HostAccess.Export public int sibling(int uid, int offset) { return d().sibling(uid, offset); }

    @HostAccess.Export public int siblingNode(int uid, int offset) { return d().siblingNode(uid, offset); }

    @HostAccess.Export public ProxyArray childNodes(int uid) { return ints(d().childNodes(uid)); }

    @HostAccess.Export public int nodeType(int uid) { return d().nodeType(uid); }

    @HostAccess.Export public int createText(String data) { return d().createText(data); }

    @HostAccess.Export public String data(int uid) { return d().data(uid); }

    @HostAccess.Export public void setData(int uid, String data) { d().setData(uid, data); }

    @HostAccess.Export public boolean isConnected(int uid) { return d().isConnected(uid); }

    @HostAccess.Export public boolean contains(int a, int b) { return d().contains(a, b); }

    @HostAccess.Export public String attr(int uid, String name) { return d().attr(uid, name); }

    @HostAccess.Export public boolean flag(int uid, String name) { return d().flag(uid, name); }

    @HostAccess.Export public ProxyArray attrNames(int uid) { return strings(d().attrNames(uid)); }

    @HostAccess.Export public void setAttr(int uid, String name, String value) { d().setAttr(uid, name, value); }

    @HostAccess.Export public String text(int uid) { return d().text(uid); }

    @HostAccess.Export public void setText(int uid, String text) { d().setText(uid, text); }

    @HostAccess.Export public void setStyle(int uid, String prop, String value) { d().setStyle(uid, prop, value); }

    @HostAccess.Export public String computed(int uid, String prop) { return d().computed(uid, prop); }

    // document.data
    @HostAccess.Export public boolean dataSet(String name, String json) { return d().dataSet(name, json); }

    @HostAccess.Export public void dataRemove(String name) { d().dataRemove(name); }

    @HostAccess.Export public String dataGet(String name) { return d().dataGet(name); }

    // 데이터 칸의 가상 커서(F11e)
    @HostAccess.Export public String slotCursorGet() { return d().slotCursorGet(); }

    @HostAccess.Export public void slotCursorSet(String json) { d().slotCursorSet(json); }

    @HostAccess.Export public boolean slotSetItem(int uid, int index, String json) { return d().slotSetItem(uid, index, json); }

    @HostAccess.Export public ProxyArray dataKeys() { return strings(d().dataKeys()); }

    @HostAccess.Export public ProxyArray rect(int uid) { return doubles(d().rect(uid)); }

    // <audio> / <video>
    @HostAccess.Export public ProxyArray media(int uid) { return doubles(d().media(uid)); }

    @HostAccess.Export public String mediaError(int uid) { return d().mediaError(uid); }

    @HostAccess.Export public void mediaControl(int uid, String action, double value) { d().mediaControl(uid, action, value); }

    @HostAccess.Export public ProxyArray viewport() { return doubles(d().viewport()); }

    @HostAccess.Export public int create(String tag) { return d().create(tag); }

    @HostAccess.Export public int cloneNode(int uid, boolean deep) { return d().cloneNode(uid, deep); }

    @HostAccess.Export public void insertBefore(int parent, int child, int ref) { d().insertBefore(parent, child, ref); }

    @HostAccess.Export public void remove(int uid) { d().remove(uid); }

    @HostAccess.Export public String outerXml(int uid) { return d().outerXml(uid); }

    @HostAccess.Export public String innerXml(int uid) { return d().innerXml(uid); }

    @HostAccess.Export public void setInnerXml(int uid, String xml) { d().setInnerXml(uid, xml); }

    @HostAccess.Export public void setOuterXml(int uid, String xml) { d().setOuterXml(uid, xml); }

    @HostAccess.Export public ProxyArray insertAdjacent(int uid, String where, String xml) { return ints(d().insertAdjacent(uid, where, xml)); }

    @HostAccess.Export public int focused() { return d().focused(); }

    @HostAccess.Export public void focus(int uid) { d().focus(uid); }

    @HostAccess.Export public void blur(int uid) { d().blur(uid); }

    @HostAccess.Export public void command(String line) { d().command(line); }

    @HostAccess.Export public void warn(String message) { if (dom != null) dom.warn(message); }

    @HostAccess.Export public String translate(String key, org.graalvm.polyglot.Value args) {
        String[] a = new String[args != null && args.hasArrayElements() ? (int) Math.min(16, args.getArraySize()) : 0];
        for (int i = 0; i < a.length; i++) {
            org.graalvm.polyglot.Value e = args.getArrayElement(i);
            a[i] = e.isString() ? e.asString() : e.toString();             // 문자열 Value 의 toString 은 내부 클래스 이름이 나올 수 있다
        }
        return dom == null ? I18n.tr(key == null ? "" : key, (Object[]) a) : dom.translate(key, a);
    }

    // ---- 변경 관찰(MutationObserver) ----

    private volatile java.util.function.Supplier<java.util.List<Object[]>> mutations = java.util.List::of;
    private volatile java.util.function.Consumer<Boolean> mutationSwitch = on -> { };

    void setMutationSource(java.util.function.Supplier<java.util.List<Object[]>> source, java.util.function.Consumer<Boolean> onOff) {
        this.mutations = source == null ? java.util.List::of : source;
        this.mutationSwitch = onOff == null ? on -> { } : onOff;
    }

    /** 쌓인 변경 기록: [[종류, 대상 uid, 속성 이름|null, 이전 값|null, [추가된 uid], [지운 uid]], ...]. */
    @HostAccess.Export public ProxyArray takeMutations() {
        java.util.List<Object[]> list = mutations.get();
        Object[] out = new Object[list.size()];
        for (int i = 0; i < out.length; i++) {
            Object[] r = list.get(i);
            out[i] = ProxyArray.fromArray(r[0], r[1], r[2], r[3], ints((int[]) r[4]), ints((int[]) r[5]));
        }
        return ProxyArray.fromArray(out);
    }

    /** 관찰자가 하나라도 있으면 기록을 켠다. */
    @HostAccess.Export public void observeMutations(boolean on) { mutationSwitch.accept(on); }

    // ---- 이벤트 / 시간 ----

    /** 기본 4, 0~{@value #WORKERS_CAP}. */
    static final int WORKERS_CAP = 64;
    private volatile int maxWorkers = 4;

    void setMaxWorkers(int max) { this.maxWorkers = Math.max(0, Math.min(WORKERS_CAP, max)); }

    @HostAccess.Export public int maxWorkers() { return maxWorkers; }

    @HostAccess.Export public double now() { return dom == null ? System.currentTimeMillis() : dom.now(); }

    @HostAccess.Export public void requestFrame(boolean on) { if (dom != null) dom.requestFrame(on); }

    @HostAccess.Export public void listen(int uid, String type, boolean passive, int delta) { if (dom != null) dom.listen(uid, type, passive, delta); }

    @HostAccess.Export public boolean cancel(int eventId) { return dom != null && dom.cancelDefault(eventId); }

    @HostAccess.Export public void settle(int eventId) { if (dom != null) dom.settleDefault(eventId); }

    @HostAccess.Export public void click(int uid) { d().click(uid); }

    @HostAccess.Export public void popover(int uid, String action) { d().popover(uid, action); }

    @HostAccess.Export public void toast(String text, String type, double durationMs) { d().toast(text, type, durationMs); }

    // ---- mc-viewer ----

    private volatile java.util.function.Function<java.util.Map<String, Object>, Object> mcv;

    void setMcv(java.util.function.Function<java.util.Map<String, Object>, Object> call) { this.mcv = call; }

    /** mcv 요청 하나: JS 객체를 Java Map 으로 바꿔 넘기고, 결과를 스크립트 값으로 돌려준다. */
    @HostAccess.Export public Object mcv(org.graalvm.polyglot.Value req) {
        java.util.function.Function<java.util.Map<String, Object>, Object> c = mcv;
        if (c == null) throw new ScriptDom.DomError("McvError", I18n.tr("better_uiux.script.mcv_unavailable"));
        Object r = fromGuest(req, new int[] {0}, 0);
        if (!(r instanceof java.util.Map<?, ?>)) throw new ScriptDom.DomError("McvError", I18n.tr("better_uiux.mcv.request_not_object"));
        try {
            @SuppressWarnings("unchecked")
            java.util.Map<String, Object> m = (java.util.Map<String, Object>) r;
            return GraalScriptRuntime.toGuest(c.apply(m), 0);
        } catch (IllegalArgumentException e) {
            throw new ScriptDom.DomError("McvError", String.valueOf(e.getMessage()));
        } catch (RuntimeException e) {
            throw new ScriptDom.DomError("McvError", I18n.tr("better_uiux.script.mcv_internal_error"));
        }
    }

    // ---- 모듈(require) ----

    /** 런타임이 주는 컴파일러: 팩 파일과 모듈 래퍼를 지금 컨텍스트의 함수로 만든다(소스는 Java 쪽에서만 온다). */
    interface ModuleCompiler {
        /** 팩 상대 경로 → ["js", 함수(exports, require, module, __filename, __dirname)] / ["json", 문자열] / null(없음). */
        Object[] module(String rel);

        /** 모듈 래퍼 소스 → 함수(exports, require, module, host). 이름마다 한 번만 컴파일한다. */
        org.graalvm.polyglot.Value wrapper(String name, String source);

        /** 문서 폴더(팩 루트 기준, "" = 루트). 인라인 문서 스크립트의 require 가 이 폴더를 기준으로 찾는다. */
        String cwd();

        /** 파일 문서 스크립트(소스 이름)의 폴더. 그 스크립트의 require 기준. 파일 스크립트가 아니면 null. */
        String scriptDir(String fileName);
    }

    @HostAccess.Export public String scriptDir(String fileName) {
        ModuleCompiler c = compiler;
        return c == null ? null : c.scriptDir(fileName);
    }

    @HostAccess.Export public String moduleCwd() {
        ModuleCompiler c = compiler;
        return c == null ? "" : c.cwd();
    }

    private volatile ModuleCompiler compiler;
    private volatile dev.magyul.betteruiux.core.script.api.ModuleHost modules;

    void setCompiler(ModuleCompiler c) { this.compiler = c; }

    void setModuleHost(dev.magyul.betteruiux.core.script.api.ModuleHost host) { this.modules = host; }

    /** 팩 파일 하나(직접 만든 require 로더가 부른다). */
    @HostAccess.Export public ProxyArray module(String rel) {
        ModuleCompiler c = compiler;
        if (c == null || rel == null) return null;
        Object[] r = c.module(rel);
        return r == null ? null : ProxyArray.fromArray(r);
    }

    private dev.magyul.betteruiux.core.script.api.ModuleHost host() {
        var h = modules;
        if (h == null) throw new ScriptDom.DomError("NotFoundError", I18n.tr("better_uiux.script.module.not_found", ""));
        return h;
    }

    /** 내장 모듈을 불러온다: [함수 이름 배열, 래퍼 함수 또는 null]. */
    @HostAccess.Export public ProxyArray apiRequire(String name) {
        var d = host().require(name);
        org.graalvm.polyglot.Value fn = null;
        if (d.wrapper() != null) {
            ModuleCompiler c = compiler;
            if (c == null) throw new ScriptDom.DomError("NotFoundError", I18n.tr("better_uiux.script.module.not_found", name));
            fn = c.wrapper(d.name(), d.wrapper());
        }
        return ProxyArray.fromArray(strings(d.functions().toArray(new String[0])), fn);
    }

    /** 불러온 모듈의 함수를 부른다. args 는 스크립트 배열. */
    @HostAccess.Export public Object apiCall(String name, String fn, org.graalvm.polyglot.Value args) {
        Object a = args == null ? null : fromGuest(args, new int[] {0}, 0, "TypeError");
        java.util.List<Object> list;
        if (a == null) list = java.util.List.of();
        else if (a instanceof java.util.List<?> l) list = java.util.Collections.unmodifiableList(new java.util.ArrayList<>(l));
        else list = java.util.List.of(a);
        return GraalScriptRuntime.toGuest(host().call(name, fn, list), 0);
    }

    @HostAccess.Export public void apiRelease(String name, int id) {
        var h = modules;
        if (h != null) h.release(name, id);
    }

    /** 스크립트 값 → Java(Map/List/String/Double/Long/Boolean/null). 요소 수 100,000, 깊이 32 까지. */
    static Object fromGuest(org.graalvm.polyglot.Value v, int[] budget, int depth) { return fromGuest(v, budget, depth, "McvError"); }

    static Object fromGuest(org.graalvm.polyglot.Value v, int[] budget, int depth, String errName) {
        if (++budget[0] > 100_000 || depth > 32) throw new ScriptDom.DomError(errName, I18n.tr("better_uiux.mcv.request_too_large"));
        if (v == null || v.isNull()) return null;
        if (v.isBoolean()) return v.asBoolean();
        if (v.isNumber()) return v.fitsInLong() ? (Object) v.asLong() : (Object) v.asDouble();
        if (v.isString()) return v.asString();
        if (v.hasArrayElements()) {
            long n = v.getArraySize();
            java.util.List<Object> out = new java.util.ArrayList<>((int) Math.min(n, 1024));
            for (long i = 0; i < n; i++) out.add(fromGuest(v.getArrayElement(i), budget, depth + 1, errName));
            return out;
        }
        if (v.hasMembers()) {
            java.util.Map<String, Object> out = new java.util.LinkedHashMap<>();
            for (String k : v.getMemberKeys()) {
                org.graalvm.polyglot.Value m = v.getMember(k);
                if (m != null && m.canExecute()) continue;                // 함수는 넘기지 않는다
                out.put(k, fromGuest(m, budget, depth + 1, errName));
            }
            return out;
        }
        return v.toString();
    }

    // ---- 저장소 ----
    // 값 태그: u=undefined, n=null, b=boolean, d=number, s=string, i=bigint(10진 문자열)

    private static String tagOf(Object v) {
        if (v == null) return null;
        if (v == ScriptStorage.UNDEFINED) return "u";
        if (v == ScriptStorage.NULL) return "n";
        if (v instanceof Boolean) return "b";
        if (v instanceof Double) return "d";
        if (v instanceof BigInteger) return "i";
        return "s";
    }

    /** [태그, 값](없으면 null). */
    static ProxyArray encode(Object v) {
        String tag = tagOf(v);
        if (tag == null) return null;
        Object value = switch (tag) {
            case "b", "d", "s" -> v;
            case "i" -> v.toString();
            default -> null;
        };
        return ProxyArray.fromArray(tag, value);
    }

    static Object decode(String tag, double num, String str, boolean bool) {
        if (tag == null) throw new ScriptDom.DomError("TypeError", I18n.tr("better_uiux.script.storage.not_primitive"));
        return switch (tag) {
            case "u" -> ScriptStorage.UNDEFINED;
            case "n" -> ScriptStorage.NULL;
            case "b" -> bool;
            case "d" -> num;
            case "s" -> {
                if (str == null) throw new ScriptDom.DomError("TypeError", I18n.tr("better_uiux.script.storage.not_primitive"));
                yield str;
            }
            case "i" -> {
                try {
                    yield new BigInteger(str);
                } catch (RuntimeException e) {
                    throw new ScriptDom.DomError("TypeError", I18n.tr("better_uiux.script.storage.not_primitive"));
                }
            }
            default -> throw new ScriptDom.DomError("TypeError", I18n.tr("better_uiux.script.storage.not_primitive"));
        };
    }

    @HostAccess.Export public ProxyArray storageGet(int area, String key) { return encode(storage(area).get(key)); }

    @HostAccess.Export public boolean storageHas(int area, String key) { return storage(area).has(key); }

    @HostAccess.Export public void storageSet(int area, String key, String tag, double num, String str, boolean bool) {
        storage(area).set(key, decode(tag, num, str, bool), origin);
    }

    @HostAccess.Export public void storageRemove(int area, String key) { storage(area).remove(key, origin); }

    @HostAccess.Export public void storageClear(int area) { storage(area).clear(origin); }

    @HostAccess.Export public int storageSize(int area) { return storage(area).size(); }

    @HostAccess.Export public String storageKey(int area, int i) { return storage(area).key(i); }

    @HostAccess.Export public ProxyArray storageKeys(int area) { return strings(storage(area).keys().toArray(new String[0])); }

    @HostAccess.Export public double storageBytes(int area) { return storage(area).bytesUsed(); }

    @HostAccess.Export public double storageLimit(int area) { return storage(area).limits().maxBytes(); }

    @HostAccess.Export public boolean storagePersistent(int area) { return (area == 2 ? world : area == 1 ? global : local) != null; }

    /** 월드 안인가({@code worldStorage} 가 null 이 아닌가, F12a). */
    @HostAccess.Export public boolean worldPresent() { return world != null; }
}

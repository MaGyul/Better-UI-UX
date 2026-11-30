package dev.magyul.betteruiux.mc26.editor;


import dev.magyul.betteruiux.mc26.NewDocs;
import dev.magyul.betteruiux.mc26.UiApi;
import dev.magyul.betteruiux.mc26.screen.UiScreen;
import dev.magyul.betteruiux.mc26.script.ScriptBridge;
import dev.magyul.betteruiux.mc26.sync.ClientSync;
import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.api.TextMetrics;
import dev.magyul.betteruiux.core.doc.AtomicFiles;
import dev.magyul.betteruiux.core.doc.UiDocument;
import dev.magyul.betteruiux.core.doc.UiDocumentLoader;
import dev.magyul.betteruiux.core.doc.source.PackSource;
import dev.magyul.betteruiux.core.doc.source.UiLocation;
import dev.magyul.betteruiux.core.edit.EditorController;
import dev.magyul.betteruiux.core.edit.EditorHost;
import dev.magyul.betteruiux.core.edit.ExternalEditor;
import dev.magyul.betteruiux.core.xml.UiParseException;
import java.io.IOException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;

/**
 * 에디터와 게임 사이의 연결. 이 클래스는 에디터를 처음 켤 때 로드되므로, 설정에서 에디터가 꺼져 있으면
 * 에디터 코드는 메모리에 올라오지 않는다.
 *
 * <p>편집 대상 텍스트는 사용자 폴더의 파일이 있으면 그것, 없으면 기본 제공(클래스패스) 파일이다. 저장은 항상 사용자 폴더에 하므로
 * 기본 제공 화면을 처음 저장하면 그 복사본이 "내 버전"이 되어 기본 제공본을 덮어쓴다(원본은 건드리지 않는다).
 */
public final class EditorBackend {
    private EditorBackend() {}

    /** 이미지/영상/소리 파일 후보: config/better-uiux/images 안의 그림과 {@link dev.magyul.betteruiux.core.media.MediaFormats} 의 확장자를 "file:이름" 으로. */
    private static final String MEDIA = ".*[.](png|jpe?g|bmp|gif|" + String.join("|", new java.util.TreeSet<>(dev.magyul.betteruiux.core.media.MediaFormats.VIDEO))
            + "|" + String.join("|", new java.util.TreeSet<>(dev.magyul.betteruiux.core.media.MediaFormats.AUDIO)) + ")";

    /** UI 팩의 화면이면 그 팩 안의 이미지/영상도 후보에 넣는다(팩 루트 기준 "/경로"). */
    private static java.util.List<String> imageFiles(Path baseDir, UiLocation loc) {
        java.util.List<String> out = new java.util.ArrayList<>();
        if (loc.source() instanceof PackSource pack) for (String f : pack.files(n -> n.matches(MEDIA))) out.add("/" + f);
        Path dir = baseDir.resolve("images");
        if (java.nio.file.Files.isDirectory(dir)) {
            try (var s = java.nio.file.Files.list(dir)) {
                s.filter(java.nio.file.Files::isRegularFile).map(p -> p.getFileName().toString())
                        .filter(n -> n.toLowerCase().matches(MEDIA)).sorted().forEach(n -> out.add("file:" + n));
            } catch (IOException e) {
                // 목록을 못 읽으면 후보가 줄 뿐이다
            }
        }
        return out;
    }

    /** 임시 저장 파일: 이름은 {@link EditorHost#autosaveName} 이 id 마다 다르게 만든다(팩 화면 id 의 {@code :}·{@code /} 도 되돌릴 수 있게 바꾼다). */
    private static Path autosaveFile(Path baseDir, String id) {
        return baseDir.resolve("autosave").resolve(EditorHost.autosaveName(id));
    }

    /**
     * @param loc     편집할 화면의 위치(빈 에디터면 기존 폴더)
     * @param baseDir 설정 폴더({@code config/better-uiux})
     */
    /**
     * 편집기를 띄운 화면(F10e-4, screen-replace-plan 6.4 2단계): 팩 화면({@link UiScreen})과 대체된 컨테이너 화면이 구현한다.
     */
    public interface Host {
        /** 문서의 닫기 동작({@code close} 액션). */
        void onClose();

        /** 편집기의 나가기(Exit, Esc): 편집기를 끝내고 화면을 닫는다. */
        void exitEditor();

        /** File 메뉴의 다른 화면 열기(저장하지 않은 변경이 없을 때만 불린다). */
        void switchEditor(String otherId);

        /** 글자 입력(IME)을 받을 화면. */
        net.minecraft.client.gui.screens.Screen screen();
    }

    public static EditorController create(String id, UiLocation loc, Path baseDir, TextMetrics metrics, Host screen, int width, int height)
            throws IOException, UiParseException {
        boolean blank = id.isEmpty();   // 빈 에디터(/uiux editor): 열린 화면 없이 파일을 고르는 목록만 보인다
        boolean pack = loc.source() instanceof PackSource;
        String text = blank ? "<screen/>" : loc.readText().or(() -> java.util.Optional.ofNullable(NewDocs.get(loc)))
                .orElseThrow(() -> new NoSuchFileException(loc.path()));
        EditorHost host = new EditorHost() {
            @Override public boolean isBlank() { return blank; }

            @Override public UiDocument load(String xml) throws UiParseException {
                try {
                    UiDocument d = UiDocumentLoader.loadText(loc, xml, metrics);
                    d.setOnClose(screen::onClose);
                    if (!blank) UiApi.fireOpened(id, d);   // 모드의 바인딩/이벤트 설정도 편집 화면에 똑같이 적용한다
                    return d;
                } catch (IOException e) {
                    throw new UiParseException(I18n.tr("better_uiux.ui.read_failed", e.getMessage()), -1);
                }
            }

            @Override public void save(String xml) throws IOException {
                if (blank) throw new IOException(I18n.tr("better_uiux.host.editor.nothing_to_save"));
                loc.source().write(loc.path(), xml);              // 읽기 전용 팩(zip/jar)이면 여기서 거절된다
                NewDocs.remove(loc);                              // 새 화면은 처음 저장할 때 비로소 파일이 된다
            }

            @Override public String title() {
                if (blank) return I18n.tr("better_uiux.host.editor.title.blank");
                boolean unsavedNew = NewDocs.has(loc) && !loc.onDisk();
                boolean readOnly = !loc.source().writable();
                return I18n.tr(unsavedNew ? (readOnly ? "better_uiux.host.editor.title.unsaved_readonly" : "better_uiux.host.editor.title.unsaved")
                        : readOnly ? "better_uiux.host.editor.title.readonly" : "better_uiux.host.editor.title.file", id);
            }

            /** 팩 화면은 폴더 팩(uiuxpacks/<폴더>)만 발행할 수 있다: 팩 전체가 서버의 server-ui/<팩>/ 으로 올라간다. */
            @Override public boolean canPublish() {
                return !blank && ClientSync.active() && (!pack || ((PackSource) loc.source()).pack().kind() == dev.magyul.betteruiux.core.doc.source.UiPack.Kind.FOLDER
                        && ((PackSource) loc.source()).pack().ns().equals(dev.magyul.betteruiux.core.doc.source.UiRef.PACKS_NS));
            }

            @Override public void publish() { ClientSync.publishUi(id); }

            /** 패널/툴바 접힘 상태는 config.toml 의 [editor] 에 저장해 다음에도 유지한다. */
            @Override public java.util.Map<String, String> loadPrefs() {
                var cfg = dev.magyul.betteruiux.core.doc.UiConfig.load(baseDir.resolve("config.toml"));
                java.util.Map<String, String> m = new java.util.HashMap<>();
                for (String k : new String[] {"leftCollapsed", "rightCollapsed", "toolbarHidden"}) {
                    String v = cfg.get("editor." + k);
                    if (v != null) m.put(k, v);
                }
                return m;
            }

            @Override public void savePrefs(java.util.Map<String, String> prefs) {
                java.util.Map<String, String> changes = new java.util.LinkedHashMap<>();
                prefs.forEach((k, v) -> changes.put("editor." + k, v));
                try {
                    dev.magyul.betteruiux.core.doc.UiConfig.update(baseDir.resolve("config.toml"), changes);
                } catch (IOException ignored) {
                    // 저장하지 못해도 이번 실행에는 영향이 없다
                }
            }

            @Override public void requestExit() { screen.exitEditor(); }

            /** 같은 곳(사용자 폴더 또는 같은 팩)의 .uiml 화면들(지금 것 제외). 빈 에디터에서는 UI 팩의 화면도 고를 수 있다. */
            @Override public java.util.List<String> screens() {
                java.util.List<String> out = new java.util.ArrayList<>(loc.source().screenIds());
                out.remove(id);
                if (blank) {
                    for (var p : dev.magyul.betteruiux.core.doc.source.UiPacks.all()) {
                        if (p.kind() != dev.magyul.betteruiux.core.doc.source.UiPack.Kind.SERVER) out.addAll(p.source().screenIds());
                    }
                }
                return out;
            }

            @Override public void switchTo(String other) { screen.switchEditor(other); }

            /**
             * &lt;link&gt; 스타일시트(이름은 문서에 적힌 href 그대로, 문서 위치 기준으로 찾는다). 기존 폴더: 사용자 폴더 파일이 있으면 그것,
             * 없으면 기본 제공 파일이고 쓰기는 항상 사용자 폴더에(기본 제공본은 건드리지 않는다). UI 팩: 그 팩 안의 파일.
             */
            @Override public String readFile(String name) {
                try {
                    UiLocation target = loc.resolve(name);
                    return target == null ? null : target.readText().orElse(null);
                } catch (IOException e) {
                    return null;
                }
            }

            @Override public void writeFile(String name, String text) throws IOException {
                UiLocation target = loc.resolve(name);
                if (target == null) throw new IOException(I18n.tr("better_uiux.host.editor.bad_file_name", name));
                target.source().write(target.path(), text);
            }

            /**
             * 바깥 편집기로 열기. 기본 제공 파일(디스크에 없음)은 쓰기와 같은 규칙으로 사용자 폴더에 복사본을 만든 뒤 연다.
             * VS Code 계열이면 소스의 감시 폴더(사용자 UI 폴더 또는 팩 루트)를 작업 폴더로 함께 열어 jsconfig.json 이 잡히게 한다.
             */
            @Override public boolean openExternal(String ref, int line) throws IOException {
                if (blank) throw new IOException(I18n.tr("better_uiux.host.editor.nothing_to_save"));
                UiLocation target = ref == null ? loc : loc.resolve(ref);
                String name = ref == null ? loc.path() : ref;
                if (target == null) throw new IOException(I18n.tr("better_uiux.host.editor.bad_file_name", name));
                boolean copied = false;
                if (!target.onDisk()) {
                    String text = target.readText().or(() -> java.util.Optional.ofNullable(ref == null ? NewDocs.get(loc) : null))
                            .orElseThrow(() -> new IOException(I18n.tr("better_uiux.host.editor.external_missing", name)));
                    if (!target.source().writable() || target.source().file(target.path()).isEmpty()) {
                        throw new IOException(I18n.tr("better_uiux.host.editor.external_readonly", name));
                    }
                    target.source().write(target.path(), text);
                    if (ref == null) NewDocs.remove(loc);          // 새 화면을 열면 그 내용으로 파일이 생긴다
                    copied = true;
                }
                Path file = target.source().file(target.path())
                        .orElseThrow(() -> new IOException(I18n.tr("better_uiux.host.editor.external_readonly", name)));
                Path dir = target.source().watchRoot().orElse(file.getParent());
                var cfg = dev.magyul.betteruiux.core.doc.UiConfig.load(baseDir.resolve("config.toml"));
                ExternalEditor.open(cfg.get("editor.externalEditor"), file.toAbsolutePath(), line, dir == null ? null : dir.toAbsolutePath());
                return copied;
            }

            @Override public boolean preferInGameCode() {
                String v = dev.magyul.betteruiux.core.doc.UiConfig.load(baseDir.resolve("config.toml")).get("editor.externalEditor");
                return v != null && v.trim().equalsIgnoreCase("ingame");
            }

            @Override public String createScreen(int kind) throws IOException {
                String body = kind == 1 ? """
                        <screen use="blur,dim">
                          <panel anchor="center" width="200" height="100" padding="8" background="#181A24E0">
                            <column gap="6" width="fill" height="fill">
                              <label text="%s" />
                              <button text="%s" onClick="close" />
                            </column>
                          </panel>
                        </screen>
                        """.formatted(xmlAttr(I18n.tr("better_uiux.host.editor.template.title")), xmlAttr(I18n.tr("better_uiux.host.editor.template.close"))) : """
                        <screen>
                        </screen>
                        """;
                if (!loc.source().writable()) throw new IOException(I18n.tr("better_uiux.host.editor.readonly_pack"));
                for (int n = 1; n < 1000; n++) {
                    UiLocation fresh = new UiLocation(loc.source(), "new_" + n + ".uiml");   // 같은 폴더/팩의 루트에 만든다
                    if (fresh.onDisk()) continue;
                    String nid = fresh.id();
                    NewDocs.put(fresh, body);                     // 파일은 만들지 않는다: 저장하기 전에 닫으면 아무것도 남지 않는다
                    java.nio.file.Files.deleteIfExists(EditorBackend.autosaveFile(baseDir, nid));   // 지난번 새 화면의 임시 저장본이 복구 대화상자로 뜨지 않게
                    return nid;
                }
                throw new IOException(I18n.tr("better_uiux.host.editor.no_free_name"));
            }

            /** 채팅창과 같은 시스템 클립보드(Ctrl+C/X/V). */
            @Override public java.util.List<String> suggestions(String key) {
                return switch (key) {
                    case "onClick", "onChange", "onSubmit" -> {
                        java.util.List<String> all = new java.util.ArrayList<>(dev.magyul.betteruiux.core.doc.UiActions.registeredIds());
                        String text = diskText();
                        try {
                            if (text == null) text = loc.readText().orElse("");
                        } catch (IOException ignored) {
                            text = "";
                        }
                        all.addAll(ScriptBridge.functionActions(text, loc));   // script:함수 도 후보에 넣는다
                        yield all;
                    }
                    case "src" -> imageFiles(baseDir, loc);
                    case "item" -> net.minecraft.core.registries.BuiltInRegistries.ITEM.keySet().stream()
                            .map(Object::toString).sorted().toList();
                    default -> java.util.List.of();
                };
            }

            /** 저장 파일이 에디터 밖에서 바뀌었는지 확인하는 데 쓴다(없으면 null). */
            @Override public String diskText() {
                try {
                    Path f = loc.source().file(loc.path()).orElse(null);
                    return f != null && java.nio.file.Files.exists(f) ? java.nio.file.Files.readString(f) : null;
                } catch (IOException e) {
                    return null;
                }
            }

            /** 저장 전 편집 내용은 config/better-uiux/autosave/ 에 id 별 이름으로 임시로 남긴다(저장하거나 정상 종료하면 지운다). */
            private Path autosaveFile() { return EditorBackend.autosaveFile(baseDir, id); }

            @Override public void autosave(String text) {
                if (blank) return;
                try {
                    AtomicFiles.write(autosaveFile(), text);
                } catch (IOException ignored) {
                    // 임시 저장은 실패해도 편집에는 영향이 없다
                }
            }

            @Override public String readAutosave() {
                if (blank) return null;
                try {
                    Path f = autosaveFile();
                    return java.nio.file.Files.exists(f) ? java.nio.file.Files.readString(f) : null;
                } catch (IOException e) {
                    return null;
                }
            }

            @Override public void clearAutosave() {
                if (blank) return;
                try {
                    java.nio.file.Files.deleteIfExists(autosaveFile());
                } catch (IOException ignored) {
                    // 남아 있어도 다음에 복구 여부를 한 번 더 물을 뿐이다
                }
            }

            @Override public String clipboard() { return Minecraft.getInstance().keyboardHandler.getClipboard(); }

            @Override public void setClipboard(String text) { Minecraft.getInstance().keyboardHandler.setClipboard(text); }

            /** 게임 화면에서는 선택한 요소로 화면이 부드럽게 미끄러진다. */
            @Override public boolean panAnimation() { return true; }

            /**
             * 26.x 는 SDL 로 입력을 받는다. SDL 은 "텍스트 입력 시작" 을 호출해야 글자(와 IME 조합)를 보내 주므로,
             * 기본 텍스트 위젯이 포커스를 받을 때 하는 것과 똑같이 TextInputManager 를 켜고 끈다.
             */
            @Override public void textInput(boolean active, int x, int y, int w, int h) {
                var manager = Minecraft.getInstance().textInputManager();
                if (Boolean.getBoolean("betteruiux.debug")) {
                    org.slf4j.LoggerFactory.getLogger("better_uiux").info("[better-uiux] text input {} ({},{} {}x{})", active ? "ON" : "OFF", x, y, w, h);
                }
                if (active) {
                    manager.setTextInputArea(x, y, x + w, y + h);
                    manager.startTextInput(screen.screen());
                } else {
                    manager.stopTextInput(screen.screen());
                }
            }
        };
        return new EditorController(host, metrics, text, width, height);
    }

    /** 번역한 문구를 XML 속성 값에 넣을 수 있게 바꾼다. */
    private static String xmlAttr(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace("\"", "&quot;");
    }
}

package dev.magyul.betteruiux.mc26;

import dev.magyul.betteruiux.core.diag.UiDiagnostic;
import dev.magyul.betteruiux.core.doc.UiFileWatcher;
import dev.magyul.betteruiux.core.doc.UiSources;
import dev.magyul.betteruiux.core.doc.source.PackSource;
import dev.magyul.betteruiux.core.doc.source.UiLocation;
import dev.magyul.betteruiux.core.doc.source.UiPack;
import dev.magyul.betteruiux.core.doc.source.UiPacks;
import dev.magyul.betteruiux.core.doc.source.UiRef;
import dev.magyul.betteruiux.core.xml.UiParseException;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 화면(Screen) 없이 떠 있는 문서(HUD, UI Display)의 파일 쪽 공통: 어디 있는가, 못 읽은 까닭, 바뀌었는가. */
public final class DocumentFiles {
    private DocumentFiles() {}

    private static final Logger LOG = LoggerFactory.getLogger("better_uiux");

    /**
     * 문서의 자리. 서버가 보낸 팩은 서버만 열 수 있으므로 없는 것으로 본다.
     *
     * @throws IOException 잘못된 id 이거나 그런 팩 화면이 없을 때
     */
    public static UiLocation locate(Path baseDir, String id) throws IOException {
        if (UiRef.parse(id) == null) {
            if (!UiSources.validId(id)) throw new IOException("잘못된 UI id");
            return UiLocation.legacy(baseDir.resolve("ui"), id + ".uiml");
        }
        UiLocation loc = UiPacks.locate(id);
        if (loc == null || loc.source() instanceof PackSource ps && ps.pack().kind() == UiPack.Kind.SERVER) throw new IOException("UI 팩 화면을 찾을 수 없습니다");
        return loc;
    }

    /** 문서를 읽거나 여는 중에 난 예외를 오류 화면({@code /uiux errors})에 보일 진단으로. */
    public static UiDiagnostic diagnostic(Exception e) {
        if (e instanceof UiParseException pe) return pe.diagnostic();
        if (e instanceof RuntimeException re) return UiDiagnostic.error(UiDiagnostic.Kind.RUNTIME, re.toString()).withStack(UiDiagnostic.javaStack(re, 16));
        return UiDiagnostic.error(UiDiagnostic.Kind.SCREEN, e.toString());
    }

    /** 여러 폴더·팩의 감시(같은 곳은 한 번만). */
    public static final class Watch {
        private final String what;
        private final List<UiFileWatcher> watchers = new ArrayList<>();
        private final Set<Path> watched = new HashSet<>();

        /** @param what 로그에 쓸 이름({@code hud} 등) */
        public Watch(String what) { this.what = what; }

        /** 아직 보지 않는 폴더만 감시한다. 문서가 include 한 다른 팩(의존 팩)의 폴더도 여기로 온다(8.3-9). */
        public void add(Map<Path, Boolean> roots) {
            for (Map.Entry<Path, Boolean> r : roots.entrySet()) {
                if (!watched.add(r.getKey())) continue;
                try {
                    watchers.add(UiFileWatcher.start(r.getKey(), r.getValue()));
                } catch (IOException e) {
                    LOG.warn("[better-uiux] {} hot reload disabled ({}): {}", what, r.getKey(), e.toString());
                }
            }
        }

        /** 지난번에 물은 뒤 파일이 바뀌고 잠잠해졌는가. */
        public boolean changed() {
            boolean changed = false;
            for (UiFileWatcher w : watchers) changed |= w.pollChanged(300);
            return changed;
        }

        public void close() {
            for (UiFileWatcher w : watchers) w.close();
            watchers.clear();
            watched.clear();
        }
    }
}

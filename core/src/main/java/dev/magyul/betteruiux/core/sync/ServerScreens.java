package dev.magyul.betteruiux.core.sync;

import dev.magyul.betteruiux.core.doc.source.UiRef;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** 서버 번들에 든 화면들의 id(명령 자동 완성, 오타 알림). */
public final class ServerScreens {
    private ServerScreens() {}

    private static final String EXT = ".uiml", INDEX = "/index";

    /**
     * 번들의 파일 경로로 화면 id 를 만든다: 낱개 화면은 {@code shop}, {@code server-ui/} 의 팩은 {@code server:shop/pages/buy},
     * {@code uiuxpacks/}·모드 팩은 원래 id. 팩의 처음 화면은 {@code server:shop} 처럼 경로 없이도 넣는다. {@code _} 로 시작하는 파일(조각)은 뺀다.
     */
    public static Set<String> ids(Map<String, byte[]> files) {
        Set<String> out = new TreeSet<>();
        for (String path : files.keySet()) {
            if (!path.endsWith(EXT) || path.substring(path.lastIndexOf('/') + 1).startsWith("_")) continue;
            String shared = Bundle.sharedPackId(path), rest = path.substring(0, path.length() - EXT.length());
            String pack;
            if (shared != null) {
                pack = shared;
                rest = path.split("/", 4)[3];
                rest = rest.substring(0, rest.length() - EXT.length());
            } else {
                int slash = rest.indexOf('/');
                if (slash < 0) {
                    out.add(rest);
                    continue;
                }
                if (!files.containsKey(rest.substring(0, slash) + "/" + Bundle.PACK_MANIFEST)) continue;      // 팩이 아닌 폴더의 파일은 열 수 없다
                pack = UiRef.SERVER_NS + ":" + rest.substring(0, slash);
                rest = rest.substring(slash + 1);
            }
            out.add(pack + "/" + rest);
            if (rest.equals("index") || path.equals(entry(files, path, rest))) out.add(pack);
            if (rest.endsWith(INDEX)) out.add(pack + "/" + rest.substring(0, rest.length() - INDEX.length()));
        }
        return out;
    }

    /** 이 파일이 든 팩의 manifest 가 정한 처음 화면의 번들 경로(못 읽으면 null). */
    private static String entry(Map<String, byte[]> files, String path, String rest) {
        String root = path.substring(0, path.length() - EXT.length() - rest.length());
        byte[] manifest = files.get(root + Bundle.PACK_MANIFEST);
        if (manifest == null) return null;
        try {
            return root + dev.magyul.betteruiux.core.doc.source.PackManifest.parse(new String(manifest, java.nio.charset.StandardCharsets.UTF_8)).entry();
        } catch (Exception e) {
            return null;
        }
    }
}

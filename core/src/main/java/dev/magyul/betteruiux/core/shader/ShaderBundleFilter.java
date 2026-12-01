package dev.magyul.betteruiux.core.shader;

import dev.magyul.betteruiux.core.sync.Bundle;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 서버가 보낼 번들에서 셰이더를 거른다(docs/shader-plan.md S4·S5). 셰이더 파일({@code .fsh}·{@code .glsl})이 든 팩은
 * <ul>
 *   <li>애드온이 없으면 통째로 보내지 않는다(S5: 서버에 shader-glsl 이 있어야 셰이더 팩을 배포한다).</li>
 *   <li>셰이더 하나라도 읽지 못하거나(문법) 확실한 무한 반복이 있으면 통째로 보내지 않는다(작성자에게 파일과 이유를 알린다).</li>
 *   <li>증명 못 한 반복이 있는 셰이더는 그대로 보내고 목록으로 돌려준다(클라이언트 확인 창, S4).</li>
 * </ul>
 * 팩 단위는 {@code _packs/<ns>/<팩>/…} 이면 그 팩, 그 밖({@code server-ui/})은 첫 폴더(최상위 파일은 하나의 묶음).
 */
public final class ShaderBundleFilter {
    private ShaderBundleFilter() {}

    /**
     * @param files 고칠 수 있는 번들(경로 → 내용). 뺀 팩의 파일은 지운다
     * @param checker 애드온 검사기(없으면 null)
     * @param warnings 서버 로그·{@code /serverui reload} 결과에 남길 문구
     * @return 증명 못 한 반복이 있는 셰이더 경로
     */
    public static Set<String> filter(Map<String, byte[]> files, ShaderChecker checker, List<String> warnings) {
        Map<String, List<String>> shadersByGroup = new LinkedHashMap<>();
        for (String path : files.keySet()) if (ShaderChecker.isShaderFile(path)) shadersByGroup.computeIfAbsent(group(path), g -> new ArrayList<>()).add(path);
        Set<String> unproven = new LinkedHashSet<>();
        List<String> drop = new ArrayList<>();
        for (var e : shadersByGroup.entrySet()) {
            String g = e.getKey();
            if (checker == null) {
                warnings.add(label(g) + " uses shaders but the shader-glsl addon is not installed on the server: not sent");
                drop.add(g);
                continue;
            }
            for (String path : e.getValue()) {
                ShaderChecker.Result r = checker.check(new String(files.get(path), StandardCharsets.UTF_8));
                if (!r.ok()) {
                    warnings.add(label(g) + ": " + path + ": " + String.join("; ", r.errors()) + " - pack not sent");
                    drop.add(g);
                    break;
                }
                if (r.unproven() > 0) unproven.add(path);
            }
        }
        if (!drop.isEmpty()) {
            files.keySet().removeIf(p -> drop.contains(group(p)));
            unproven.removeIf(p -> drop.contains(group(p)));
        }
        return unproven;
    }

    static String group(String path) {
        String[] s = path.split("/");
        if (s.length >= 4 && s[0].equals(Bundle.SHARED_PACKS)) return s[0] + "/" + s[1] + "/" + s[2];
        return s.length >= 2 ? s[0] : "";
    }

    private static String label(String group) {
        if (group.isEmpty()) return "server-ui";
        String[] s = group.split("/");
        return s.length == 3 ? "pack " + s[1] + ":" + s[2] : "server-ui/" + group;
    }
}

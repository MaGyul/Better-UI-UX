package dev.magyul.betteruiux.core.display;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 문서와 텍스처를 함께 쓰는 기준(F13): 이 값이 모두 같은 표시물은 표면 하나를 나눠 쓴다.
 *
 * @param params 여는 값
 * @param server 서버가 놓은 것인가. 권한이 다르므로 같은 화면이라도 클라이언트의 모드가 놓은 것과 나눠 쓰지 않는다
 * @param owner 자기만의 바인딩이 있어 나눠 쓰지 않는 표시물이면 그 표시물, 아니면 null
 */
public record SurfaceKey(String screen, int width, int height, Map<String, Object> params, boolean server, Object owner) {
    public SurfaceKey {
        params = params == null || params.isEmpty() ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(params));
    }
}

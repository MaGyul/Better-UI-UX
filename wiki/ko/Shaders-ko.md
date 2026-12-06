# 셰이더

![shader_demo 팩](images/Shaders-demo.png)

UI 팩은 요소 배경과 이미지를 자기 GLSL 프래그먼트 셰이더로 그릴 수 있다: 흐르는 그라디언트, 노이즈, 마우스를 따라가는 빛,
빛나는 테두리, 이미지 물결과 디졸브. 함수 하나 `effect()` 만 쓰고 나머지는 모드가 붙인다.

셰이더에는 선택 **`shader-glsl` 애드온**이 필요하다([설치](Installation-ko)). 없으면 셰이더 층은 비고 `image-shader` 이미지는 그대로 그려지며 경고가 뜬다.

## 셰이더 쓰기

```css
.hero  { background-image: shader("fx/plasma.fsh", 1.5, #4F8EF7, url("noise.png")); }
.photo { image-shader: shader("fx/wave.fsh", 0.03); }
```

- `background-image: shader(...)` 는 `url()`·그라디언트와 같은 배경 층이다(층, `background-clip`, `border-radius` 가 그대로 적용되고 모서리는 잘린다).
- `image-shader: shader(...)` 는 `<image>`·`<video>` 를 셰이더에 거쳐 그린다. 셰이더는 그 이미지를 `uImage` 로 읽는다.
- 경로는 이미지처럼 그 파일 기준이고, 파일은 `.fsh` 또는 `.glsl`(64KB 까지)이다. `config/better-uiux/ui/` 의 내 문서에서는 `config/better-uiux/shaders/` 기준이다.
- 경로 뒤는 **인자**다. 셰이더의 `uniform` 선언에 **선언한 순서대로** 들어간다:

| 인자 | 맞는 uniform |
|---|---|
| 숫자(`1.5`, `90deg` → 라디안, `250ms` → 초, `50%` → 0.5, `calc(...)`) | `float`, `int`, `bool` |
| 공백으로 나눈 숫자 2~4 개(`0.2 0.4`) | `vec2`~`vec4`, `ivec2`~`ivec4` |
| 색(`#FF8000`, `rgb(...)`) | `vec4`(0~1 RGBA) |
| `url("image.png")` | `sampler2D` |

- 빠진 인자는 GLSL 기본값(`uniform float speed = 1.0;`), 없으면 0. 숫자·색 인자는 16 개, 이미지는 3 장(`image-shader` 는 첫 텍스처가 그 이미지라 2 장)까지.
- 인자 안에 `var()` 를 쓸 수 있다. 맞지 않는 인자(`sampler2D` 에 색 등)는 그리지 않고 몇 번째 인자인지 알린다.
- 파일을 저장하면 0.5초 안에 다시 읽는다.

## 셰이더 작성

```glsl
// fx/plasma.fsh
uniform float speed = 1.0;   // 1번째 인자
uniform vec4  tint;          // 2번째 인자: 색
uniform sampler2D noise;     // 3번째 인자: url(...)

vec4 effect(vec2 uv, vec4 color) {          // uv: 요소 안 0~1, color: image-shader 면 이미지 색, 아니면 흰색
    float n = texture(noise, uv + uTime * 0.05 * speed).r;
    return mix(color, tint, n) * color.a;
}
```

`effect()` 와 그 위(내 함수, 상수, `#define`)만 쓴다. `main()`, `#version`, 출력은 쓰지 않는다.

### 넣는 값

| 이름 | 타입 | 뜻 |
|---|---|---|
| `uTime` | `float` | 문서 애니메이션 시계의 초 |
| `uSize` | `vec2` | 요소 크기(GUI 픽셀) |
| `uPixel` | `vec2` | 요소 안 이 픽셀의 자리(GUI 픽셀, `uv * uSize`) |
| `uMouse` | `vec2` | 요소 안 마우스 자리(GUI 픽셀), 밖이면 `-1` |
| `uHover` | `float` | 마우스가 요소 위에 있으면 1 |
| `uHoverTime` | `float` | 호버 상태가 마지막으로 바뀐 뒤 지난 초(물결, 페이드) |
| `uPressed` | `float` | 요소 위에서 왼쪽 단추를 누르고 있으면 1 |
| `uOpacity` | `float` | 요소의 불투명도(결과에 이미 곱한다) |
| `uRadii` | `vec4` | 모서리 반지름: 왼쪽 위, 오른쪽 위, 오른쪽 아래, 왼쪽 아래 |
| `uImage` | `sampler2D` | `image-shader` 의 이미지 |
| `uIterMax` | `int` | 지금 반복 상한(아래) |

### 도우미

`noise2(p)` 부드러운 노이즈 0~1, `fbm(p)` 프랙털 노이즈, `hash12(p)` 난수 0~1, `sdCircle(p, r)`, `sdRoundBox(p, halfSize, r)` 부호 있는 거리,
`hsv2rgb(c)`, `rgb2hsv(c)`, `rot2(angle)` 회전 행렬, `easeInOut(t)`.

### 움직임

- 경로와 인자 개수가 같은 두 `shader()` 값은 `transition`·`@keyframes` 에서 인자마다 보간한다(숫자와 색, 이미지는 중간에서 바뀐다):
  `#tile { background-image: shader("fx/flow.fsh", 0.05); transition: background-image 0.8s; } #tile:hover { background-image: shader("fx/flow.fsh", 1.5); }`
- `@property` 로 등록한 변수는 전환할 수 있고 `var()` 로 넣는다:
  `@property --progress { syntax: "<number>"; inherits: true; initial-value: 0; }`
  `#img { image-shader: shader("fx/dissolve.fsh", var(--progress)); transition: --progress 1.2s; } #img:hover { --progress: 1; }`

### 예제

애드온에 예제 9 개가 든 팩 **`better_uiux_shader:shader_demo`** 가 있다(흐르는 그라디언트, 노이즈 물결, 마우스 빛, 빛나는 테두리, 호버 물결,
`shader()` 전환, 이미지 물결, 디졸브, 마스크 텍스처): `/uiux open better_uiux_shader:shader_demo/index`. `fx/*.fsh` 를 출발점으로 베껴 쓰면 된다.

## 안전

끝없이 도는 셰이더는 그래픽 드라이버를 멈출 수 있고 OpenGL 에는 시간 제한이 없다. 그래서 애드온은 셰이더를 쓰기 전에 문법 트리로 읽는다:

- **모든 반복에 상한이 걸린다.** `for`·`while`·`do` 반복은 픽셀마다 합쳐 `uIterMax` 번 돌면 멈춘다. 상한은 프레임레이트를 따른다: 모드가 셰이더의 GPU 시간을 재서
  프레임의 약 20% 안에 들게 한다(256 에서 시작, 16384 까지). 그래서 아주 무거운 셰이더는 느린 컴퓨터에서 덜 그려질 수 있다. 가장 작은 상한에서도 느리면 그 층은 빈다.
- **절대 끝나지 않는 반복은 거절한다**: 조건이 없거나 `true` 이고 `break`·`return`·`discard` 로 벗어나지 않는 반복. 그 층은 비고 오류 화면이 이유를 알린다.
- **컴파일 오류**는 그 층만 비우고 내 파일의 줄 번호와 함께 보인다. 게임은 계속된다.

### 서버 팩

- 셰이더가 든 팩은 **서버**에 애드온이 있을 때만 보낸다. 깨진 셰이더나 끝나지 않는 반복이 든 팩은 보내지 않고, 서버 로그와 `/serverui reload` 가 파일과 이유를 알린다.
- 클라이언트는 쓰기 전에 모든 셰이더를 다시 검사한다.
- 반복이 모두 끝남이 증명된 셰이더(상수 범위이고 몸체가 반복 변수를 바꾸지 않는 `for`)는 묻지 않고 그린다. 끝남을 증명할 수 없는(상한으로만 멈추는) 반복이 든 서버 셰이더는
  처음 그리려 할 때 **서버마다 한 번 묻는다**. 기본은 거절이고 선택은 `config/better-uiux/server-shader-consent.toml` 에 기억한다(`/uiux consent reset` 으로 지운다).

## 설정

```toml
[shaders]
enabled = true          # 끄면 셰이더 층은 비고 image-shader 이미지는 그대로 그린다
serverShaders = true    # 끄면 내 팩의 셰이더만 그린다
```

설정 화면의 Screens 탭에도 있다([설정](Configuration-ko)).

## 편집기

- 인게임 코드 편집기는 `.fsh`/`.glsl` 을 색칠하고, 문서가 쓰는 셰이더를 파일 메뉴에 보인다([인게임 에디터](In-Game-Editor-ko)).
- VS Code 확장은 색칠하고, 넣는 값과 도우미를 완성·설명하고, `shader("…", …)` 안에서 그 셰이더의 uniform 을 인자 힌트로 보인다([VS Code 확장](VS-Code-Extension-ko)).

## 라이선스

`shader-glsl` 애드온은 셰이더를 읽는 glsl-transformer(AGPL-3.0)를 묶어서 **AGPL-3.0** 이다. 모드 자체는 Apache-2.0 그대로이고, 내가 만든 팩과 셰이더는 내 것이다.

## 한계

- 셰이더는 배경과 이미지만 그린다. 요소 뒤나 자식 내용을 읽는 것(굴절, 후처리)은 아직 없다.
- 셰이더마다 한 번 그린다. `#include` 와 함수 꼴 매크로는 검사되는 꼴로는 쓸 수 없다.
- 요소에 CSS `filter` 가 있으면 셰이더 층은 그리지 않는다.
- 디스크에 있는 셰이더 파일(`config/better-uiux/shaders/` 폴더, 폴더 팩, 연결한 팩)의 컴파일 오류는 확장이 연결되어 있으면 VS Code 에서도 그 파일의 그 줄에 보인다. zip·jar 팩 안의 셰이더는 게임의 오류 화면에만 보인다.

# 셰이더

![shader_demo 팩](images/Shaders-demo.png)

UI 팩은 직접 작성한 GLSL 프래그먼트 셰이더로 요소의 배경과 이미지를 그릴 수 있습니다. 흐르는 그라디언트, 노이즈, 마우스를 따라가는 빛, 빛나는 테두리, 이미지 물결, 디졸브 같은 효과입니다. `effect()` 함수 하나만 작성하면 나머지 코드는 모드가 붙여 줍니다.

셰이더를 쓰려면 선택 애드온인 **`shader-glsl`**([설치](Installation-ko))이 필요합니다. 애드온이 없으면 셰이더 레이어는 비어 있고, `image-shader` 이미지는 경고와 함께 그냥 그려집니다.

## 셰이더 쓰기

```css
.hero  { background-image: shader("fx/plasma.fsh", 1.5, #4F8EF7, url("noise.png")); }
.photo { image-shader: shader("fx/wave.fsh", 0.03); }
```

- `background-image: shader(...)`는 `url()`이나 그라디언트와 같은 배경 레이어입니다(레이어, `background-clip`, `border-radius`가 모두 적용되고 모서리가 잘립니다).
- `image-shader: shader(...)`는 `<image>`나 `<video>`를 셰이더에 통과시킵니다. 셰이더는 이미지를 `uImage`로 읽습니다.
- 경로는 이미지처럼 파일 기준 상대 경로이고, 확장자는 `.fsh`나 `.glsl`입니다(최대 64 KB). 직접 만든 `config/better-uiux/ui/` 문서에서는 경로가
  `config/better-uiux/shaders/` 기준입니다.
- 경로 다음에 오는 **인수**는 셰이더의 `uniform` 선언에 **선언한 순서대로** 들어갑니다.

| 인수 | 맞는 uniform |
|---|---|
| 숫자(`1.5`, `90deg` → 라디안, `250ms` → 초, `50%` → 0.5, `calc(...)`) | `float`, `int`, `bool` |
| 공백으로 구분한 숫자 2–4개(`0.2 0.4`) | `vec2`–`vec4`, `ivec2`–`ivec4` |
| 색(`#FF8000`, `rgb(...)`) | `vec4`(0–1 RGBA) |
| `url("image.png")` | `sampler2D` |

- 빠진 인수는 GLSL 기본값(`uniform float speed = 1.0;`)이나 0이 됩니다. 숫자·색 인수는 최대 16개, 이미지는 3개(`image-shader`는 첫 텍스처가 이미지라 2개)까지입니다.
- 인수 안에서 `var()`를 쓸 수 있습니다. 맞지 않는 인수(예: `sampler2D`에 색)를 주면 아무것도 그리지 않고 어느 인수가 문제인지 알려 줍니다.
- 파일을 저장하면 0.5초 안에 다시 읽습니다.

## 셰이더 작성하기

```glsl
// fx/plasma.fsh
uniform float speed = 1.0;   // 1st argument
uniform vec4  tint;          // 2nd argument: a colour
uniform sampler2D noise;     // 3rd argument: url(...)

vec4 effect(vec2 uv, vec4 color) {          // uv: 0-1 inside the element; color: the image colour for image-shader, otherwise white
    float n = texture(noise, uv + uTime * 0.05 * speed).r;
    return mix(color, tint, n) * color.a;
}
```

`effect()`와 그 위의 모든 것(직접 만든 함수, 상수, `#define`)을 작성합니다. `main()`, `#version`, 출력 변수는 쓰지 마세요.

### 입력값

| 이름 | 타입 | 의미 |
|---|---|---|
| `uTime` | `float` | 문서의 애니메이션 시계 기준 초 |
| `uSize` | `vec2` | 요소 크기(GUI 픽셀) |
| `uPixel` | `vec2` | 요소 안의 픽셀 위치(GUI 픽셀, `uv * uSize`) |
| `uMouse` | `vec2` | 요소 안의 마우스 위치(GUI 픽셀), 밖이면 `-1` |
| `uHover` | `float` | 마우스가 요소 위에 있으면 1 |
| `uHoverTime` | `float` | 호버 상태가 마지막으로 바뀐 뒤 지난 초(물결, 페이드 등) |
| `uPressed` | `float` | 요소 위에서 왼쪽 버튼을 누르고 있으면 1 |
| `uOpacity` | `float` | 요소의 불투명도(결과에 이미 적용됨) |
| `uRadii` | `vec4` | 모서리 반지름: 왼쪽 위, 오른쪽 위, 오른쪽 아래, 왼쪽 아래 |
| `uImage` | `sampler2D` | `image-shader`의 이미지 |
| `uIterMax` | `int` | 현재 반복 상한(아래 참고) |

### 도우미 함수

`noise2(p)` 부드러운 노이즈 0–1, `fbm(p)` 프랙탈 노이즈, `hash12(p)` 무작위 값 0–1, `sdCircle(p, r)`, `sdRoundBox(p, halfSize, r)` 부호 있는 거리,
`hsv2rgb(c)`, `rgb2hsv(c)`, `rot2(angle)` 회전 행렬, `easeInOut(t)` 이징.

### 애니메이션

- 경로와 인수 개수가 같은 두 `shader()` 값은 `transition`과 `@keyframes`에서 인수별로 보간됩니다(숫자와 색. 이미지는 중간에 바뀝니다).
  `#tile { background-image: shader("fx/flow.fsh", 0.05); transition: background-image 0.8s; } #tile:hover { background-image: shader("fx/flow.fsh", 1.5); }`
- `@property`로 등록한 변수는 트랜지션을 걸고 `var()`로 넘길 수 있습니다.
  `@property --progress { syntax: "<number>"; inherits: true; initial-value: 0; }`
  `#img { image-shader: shader("fx/dissolve.fsh", var(--progress)); transition: --progress 1.2s; } #img:hover { --progress: 1; }`

### 예제

애드온에는 예제 아홉 개(흐르는 그라디언트, 노이즈 물결, 마우스 빛, 빛나는 테두리, 호버 물결, `shader()` 트랜지션, 이미지 물결, 디졸브, 마스크 텍스처)가 든 **`better_uiux_shader:shader_demo`** 팩이 들어 있습니다. `/uiux open better_uiux_shader:shader_demo/index`로 열어 보세요.
`fx/*.fsh` 파일을 복사해 출발점으로 쓰면 됩니다.

## 안전장치

끝나지 않는 반복문을 가진 셰이더는 그래픽 드라이버를 멈출 수 있고, OpenGL에는 시간 제한이 없습니다. 그래서 애드온은 셰이더를 쓰기 전에 모두 구문 트리로 읽어 검사합니다.

- **모든 반복문에 상한을 둡니다.** `for`, `while`, `do`는 합쳐서 `uIterMax`번까지만 돕니다. 상한은 프레임 속도에 맞춰 정해집니다.
  모드가 GPU에서 셰이더에 걸리는 시간을 재서 한 프레임의 20% 안쪽으로 유지합니다(최대 16384, 처음에는 256). 그래서 아주 무거운 셰이더는 느린 컴퓨터에서 덜 그려질 수 있습니다. 가장 작은 상한으로도 너무 느리면 그 레이어는 비웁니다.
- **절대 끝나지 않는 반복문은 거부합니다.** 조건이 없거나 그냥 `true`인데 `break`, `return`, `discard`가 하나도 없어 빠져나올 수 없는 반복문입니다.
  그 레이어는 비우고 오류 화면에 이유를 보여 줍니다.
- **컴파일 오류**가 나면 그 레이어만 비우고 파일의 줄 번호와 함께 보여 줍니다. 게임은 계속 돌아갑니다.

### 서버 팩

- 서버는 **서버**에 애드온이 있을 때만 셰이더가 든 팩을 보냅니다. 깨진 셰이더나 절대 끝나지 않는 반복문이 있는 팩은 보내지 않으며, 서버 로그와 `/serverui reload`가 어느 파일이 왜 문제인지 알려 줍니다.
- 클라이언트도 쓰기 전에 모든 셰이더를 다시 검사합니다.
- 모든 반복문이 끝난다고 증명되는 셰이더(본문에서 카운터를 건드리지 않는, 경계가 상수인 `for` 등)는 묻지 않고 그립니다. 서버 셰이더에 끝난다고 증명되지 않는 반복문(상한에서만 멈추는 것)이 있으면, 처음 그릴 때 **서버마다 한 번** 물어봅니다.
  기본값은 거부이며, 선택은 `config/better-uiux/server-shader-consent.toml`에 저장됩니다(`/uiux consent reset`으로 초기화).

## 설정

```toml
[shaders]
enabled = true          # off: shader layers stay empty, image-shader images are drawn plain
serverShaders = true    # off: only shaders of your own packs are drawn
```

둘 다 설정 화면의 화면 및 HUD 탭에도 있습니다([설정](Configuration-ko)).

## 편집기

- 게임 내 코드 편집기는 `.fsh`/`.glsl` 파일에 색을 입히고, 파일 메뉴에 그 문서가 쓰는 셰이더를 나열합니다([게임 내 편집기](In-Game-Editor-ko)).
- VS Code 확장은 셰이더를 강조하고, 자동 완성을 제공하고, 입력값과 도우미 함수를 설명하며, `shader("…", …)` 안에서 셰이더의 uniform을 인수 힌트로 보여 줍니다([VS Code 확장](VS-Code-Extension-ko)).

## 라이선스

`shader-glsl` 애드온은 셰이더를 분석하는 glsl-transformer(AGPL-3.0)를 포함하므로 **AGPL-3.0**입니다. 모드 자체는 그대로 Apache-2.0이고,
직접 만든 팩과 셰이더는 만든 사람의 것입니다.

## 한계

- 셰이더는 배경과 이미지만 그립니다. 요소나 자식 뒤에 있는 것을 읽는 효과(굴절, 후처리)는 안 됩니다.
- 셰이더마다 패스는 하나입니다. `#include`와 함수형 매크로는 검사할 수 있는 방식으로는 지원되지 않습니다.
- 요소에 CSS `filter`가 있으면 셰이더 레이어는 그리지 않습니다.
- 디스크에 있는 셰이더 파일(직접 만든 `config/better-uiux/shaders/`, 팩 폴더, 연결된 팩)의 컴파일 오류는 확장이 연결되어 있는 동안 VS Code에서도 해당 줄에 표시됩니다. zip이나 jar 팩 안의 셰이더는 게임의 오류 화면에만 나옵니다.

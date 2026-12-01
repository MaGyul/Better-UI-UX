# 팩 GLSL 셰이더 계획

> 이 문서가 기준 계획이다. 구현 중 설계가 바뀌면 코드보다 먼저 이 문서를 고친다. 단계 이름은 [code-fix-plan.md](code-fix-plan.md) F10 의 `F10f`.
> 선행: F10c 의 `@property` 지원(아래 "애니메이션") — 끝남(F10c, develop).
> 2026-12-01 갱신: 0단계의 렌더 API 조사 결과를 "0단계 조사 결과" 에 적고, 그에 맞춰 이미지 인자 상한과 구현 방법을 고쳤다. 예제 관문(시제품)은 아직이다.

## 배경
팩 제작자가 직접 쓴 GLSL 로 요소를 그리고 싶다(물결·노이즈 배경, 빛나는 테두리, 이미지 왜곡 등). 지금 셰이더는 모드 안의 `filter.fsh`·`round.fsh` 뿐이고,
팩은 CSS `filter` 처럼 정해진 효과만 쓸 수 있다.

## 범위
- **된다**: 팩의 프래그먼트 셰이더 파일로 (1) 요소 배경을 그리기, (2) `<image>` 같은 텍스처를 거쳐 그리기.
- **된다(텍스트 편집)**: 게임 안 코드 에디터와 VS Code 확장에서 셰이더 파일을 열고 고치고, 저장하면 핫리로드, 컴파일 오류를 줄 번호와 함께 보여 준다.
- **하지 않는다**: 게임 안 GUI 에디터(F8 의 속성 칸·팔레트)에서 셰이더를 고르거나 매개변수를 다루는 UI. 속성 칸에는 일반 CSS 값처럼 글자로만 보인다.
- **나중(선택)**: 요소와 그 자손을 통째로 화면 밖 버퍼에 그린 뒤 셰이더를 거는 후처리. 버퍼·잘라내기·그리기 순서 설계가 커서 1차에서 뺀다.

## 사용법(목표)
```css
.hero  { background-image: shader("fx/plasma.fsh", var(--speed, 1.5), #4F8EF7, url("noise.png")); }
.photo { image-shader: shader("fx/wave.fsh", 0.3); }
```
```glsl
// fx/plasma.fsh — 모드가 앞뒤를 붙인다. 제작자는 uniform 선언과 effect() 를 쓴다
uniform float speed = 1.0;   // shader() 의 1번째 인자(없으면 이 기본값)
uniform vec4  tint;          // 2번째 인자: 색
uniform sampler2D noise;     // 3번째 인자: url(…) 이미지

vec4 effect(vec2 uv, vec4 color) {          // uv 0~1(요소 안), color = 텍스처 색(image-shader) 또는 배경색
    float n = texture(noise, uv + uTime * 0.05 * speed).r;
    return mix(color, tint, n) * color.a;
}
```
- 주소는 이미지처럼 팩 상대 경로. 확장자 `.fsh`, `.glsl`.
- **인자(결정 S3)**: `shader(경로, 값…)` 의 두 번째부터를 제작자 코드의 `uniform` 선언 순서대로 넣는다. 숫자 → `float`, 숫자 2~4개(공백으로) → `vec2`~`vec4`,
  색 → `vec4`, `url(…)` → `sampler2D`(팩 이미지). 값이 모자라면 GLSL 의 기본값(`uniform float speed = 1.0;`), 기본값도 없으면 0. 개수·타입이 맞지 않으면 그 요소는
  셰이더 없이 그리고 "3번째 값은 색이어야 함" 같은 경고를 낸다. `var()`·`calc()` 를 인자에 쓸 수 있다. 상한: 숫자류 16개, 이미지는 `background-image` 3장·`image-shader` 2장
  (GUI 그리기의 텍스처 칸이 3개이고 `image-shader` 는 한 칸을 `uImage` 에 쓴다, 0단계 조사 (c)).
- 인자는 그 호출에만 묶인다: 같은 셰이더를 요소마다·배경과 이미지에 다른 값으로 쓸 수 있고, 상속되는 변수 이름이 섞이지 않는다.
- 요소의 `opacity`·`border-radius` 잘라내기·변환은 지금 그리기처럼 적용된다.

### `effect()` 하나로 할 수 있어야 하는 것(결정 S1, 가장 중요한 기준)
제작자는 `effect()` 와 그 위의 자기 함수·상수·`#define` 만 쓴다(유니폼·출력·`main()` 은 모드가 정한다). 그래도 UI 효과 대부분을 만들 수 있게 넣는 값과 도우미를 넉넉히 준다.
- **넣는 값**: `uv`(요소 안 0~1), `uPixel`(요소 안 px), `uSize`(요소 크기 px), `uScale`(GUI 배율), `uTime`(문서 애니메이션 시계, 초. 닫힘·열림과 같은 시계),
  `uMouse`(요소 안 마우스 px, 밖이면 -1)·`uHover`·`uPressed`(0/1), `uOpacity`, `uRadius`(모서리 반지름 px), `color`(배경색 또는 이미지 색),
  그리고 제작자가 선언한 `uniform`(위 "인자").
- **텍스처**: `image-shader` 는 그 이미지를 `uImage` 로 아무 위치나 읽을 수 있다(왜곡·흐림·물결). `url(…)` 인자로 팩 이미지를 더 넘긴다(노이즈·마스크·그라디언트 맵).
- **도우미 라이브러리**(모드가 앞에 붙임): 노이즈(`noise2`, `fbm`), 거리장(`sdRoundBox`, `sdCircle`), `smoothstep` 계열 마스크, HSV↔RGB, 회전 행렬, 이징(`easeInOut`).
- **못 하는 것(1차)**: 요소 뒤 화면(배경 블러 위에 굴절 등)과 자손 내용 읽기 — "나중(선택)" 의 후처리. 여러 패스.
- **확인 방법(관문)**: 0단계에서 예제 묶음을 `effect()` 만으로 만들어 본다 — 흐르는 그라디언트, 노이즈 물결 배경, 마우스를 따라가는 빛, 빛나는 둥근 테두리,
  호버 때 물결 퍼짐, 이미지 왜곡·디졸브 전환(`@property --progress` 를 CSS 전환으로, 또 `shader()` 값끼리 전환으로), 마스크 텍스처로 모양 자르기. 하나라도 안 되면 넣는 값·도우미를 더하는 쪽으로 이 문서를 먼저 고친다.
  이 예제들은 내장 팩 `better_uiux:shader_demo` 로 남겨 위키 예시와 테스트에 쓴다.

### 애니메이션
- **`shader()` 값끼리 보간**: `transition: background-image …`·`@keyframes` 에서 경로와 인자 개수가 같은 두 `shader()` 는 인자를 하나씩 보간한다
  (숫자·색. 이미지 인자는 중간에서 바뀐다). 지금 `transform` 함수 목록 보간과 같은 방식. 경로나 개수가 다르면 중간에서 바뀐다.
- **`@property` 로 등록한 변수**(F10c, 이 단계의 선행): `@property --progress { syntax: "<number>"; inherits: true; initial-value: 0; }` 를 쓰면
  `--progress` 자체를 전환·`@keyframes` 로 움직일 수 있고, 그 변수를 쓰는 `shader(…, var(--progress))` 인자가 프레임마다 따라간다.
- 등록하지 않은 `--변수` 는 브라우저처럼 중간에서 값이 바뀐다(위키에 적는다).

## 안전
- GPU 셰이더는 끝없는 반복으로 드라이버를 멈출 수 있고 OpenGL 에는 실행 시간 제한이 없다(Windows 는 약 2초 뒤 드라이버를 다시 시작해 게임이 꺼진다).
  시험 실행으로는 막을 수 없다: 돌려 보는 것이 곧 멈춤이고, 끝나는지는 실행으로 판정할 수 없으며(정지 문제), 전용 서버에는 보통 GPU 가 없다. 그래서 **결정 S4**(2026-12-01, 사용자):
  - **AST 검사·변환(애드온 `shader-glsl`, S5)**: 모든 팩 셰이더를 `glsl-transformer` 로 AST 로 읽는다. 서버와 클라이언트가 같은 애드온으로 같은 결과를 낸다.
    애드온이 없으면 셰이더를 쓰지 않는다(클라이언트는 그리지 않음, 서버는 셰이더를 쓴 팩을 배포하지 않음).
  - **모든 반복에 동적 상한**: AST 를 다시 쓸 때 모든 `for`·`while`·`do` 몸체 앞에 `if (++_uiuxIter > uIterMax) break;` 를 넣는다. `_uiuxIter` 는 픽셀(호출)마다
    하나라 중첩돼도 곱해지지 않는다. GLSL 에는 재귀·`goto` 가 없으므로 모든 셰이더가 끝난다. `while`·`do`·`break` 는 막지 않는다.
  - **`uIterMax` 는 프레임마다 조절**(값 버퍼의 한 칸, 다시 컴파일 없음): `executeDraw` 믹스인이 팩 셰이더 그리기 앞뒤에 GPU 타임스탬프(`RenderPass.writeTimestamp`)를 찍어
    셰이더 비용만 잰다(몇 프레임 늦게 온다). 예산은 목표 프레임 시간(설정한 최대 FPS, 없으면 60)의 20%. 예산 안이면 조금씩 올리고(+10%), 넘으면 바로 절반.
    시작값 256(측정이 오기 전에도 안전), 고정 최대 16384(측정이 늦는 동안의 안전판), 최저에서도 넘으면 그 셰이더를 끄고 원래 배경색·이미지로 그리며 경고 한 번.
    값은 시제품에서 재서 고친다. 반복이 상한에 닿으면 개발 모드 오류 표시에 정보로 알린다(무거운 셰이더는 기기·부하에 따라 덜 그려질 수 있다, 위키에 적는다).
  - **반복 분류**: 끝남이 증명되는 반복(상수 횟수 `for`, `i < N` 과 `i++` 꼴의 `while` 등, 몸체에서 반복 변수를 바꾸지 않음), 증명 못 한 반복(상한으로만 멈춤),
    확실한 무한 반복(`while (true)` 에 `break`·`return` 이 없음 등).
  - **서버 팩**: 서버가 팩을 읽을 때와 `/serverui reload` 때 같은 검사를 한다. 확실한 무한 반복·문법 오류·상한 초과(소스·인자·텍스처)가 있는 셰이더는 보내지 않고
    파일·줄·이유를 서버 로그와 명령 결과로 알린다(작성자가 접속 전에 고친다). 클라이언트는 받은 셰이더를 컴파일 전에 다시 검사한다(서버의 "통과" 를 믿지 않는다):
    - 증명된 반복만 있으면 묻지 않고 쓴다.
    - 증명 못 한 반복이 있으면 접속 전 확인 창(스크립트 동의 `ScriptConsent`·`better_uiux:consent` 와 같은 길)에 "최대 N번에서 자동으로 멈추는 반복이 있다" 줄로 묻는다.
      기본은 거절, 서버 주소마다 `server-consent.toml` 에 기억, `/uiux consent` 로 보고 지운다. 서버 설정 `[server] shaders = off | optional | required`(스크립트와 같은 뜻).
    - 확실한 무한 반복이나 검사 실패는 묻지 않고 그리지 않는다(경고 한 번).
  - **로컬 팩**: 묻지 않는다. 상한은 똑같이 걸어 실수로 만든 무한 반복에서도 게임을 지킨다. 확실한 무한 반복은 오류 오버레이에 줄 번호와 함께 보인다.
  - 설정 `[shaders] serverShaders`(기본 true): 서버 셰이더만 끈다(드라이버 컴파일러 버그 같은 남은 위험용).
- 설정 `[shaders] enabled`(기본 true)로 셰이더 전체를 끌 수 있다(로컬 팩 포함).
- 컴파일·링크 실패, 지원하지 않는 장치: 그 요소는 셰이더 없이 그리고 오류 오버레이·로그에 파일과 줄(앞에 붙인 줄 수를 뺀 제작자 기준)을 남긴다. 게임은 계속된다.
- 소스 크기 상한(64KB), 인자 상한(숫자류 16개, 이미지 3장·`image-shader` 2장), 파이프라인 수 상한(기존 `PipelineLru`), 한 프레임에 셰이더로 그리는 요소 수 상한(값 버퍼 크기, 아래 (b)). 넘는 요소는 셰이더 없이 그리고 경고 한 번.

## 구현
0. **조사와 예제 관문(먼저)**: 26.3 렌더 API 에서 (a) 리소스 팩 밖의 셰이더 소스로 `RenderPipeline` 을 만드는 길(셰이더 관리자에 소스 넣기 또는 UI 팩을 가상 리소스로 보이기),
   (b) 프레임마다 바뀌는 값을 넘길 유니폼 블록/바인드 그룹을 새로 만들 수 있는지(제작자 `uniform` 선언을 모드의 블록 한 개로 옮겨 적는 방법 포함),
   (c) 텍스처를 네 장(`uImage` + 인자 3장)까지 묶을 수 있는지. 안 되면 값 전달 방식을 이 문서에서 다시 정한다.
   그다음 위 예제 묶음을 시제품으로 만들어 `effect()` 만으로 되는지 본다.
   **0단계 조사 결과(2026-12-01, 26.3 jar 를 javap 로)**
   - (a) **소스 넣기: 된다.** `GpuDevice.compilePipeline(RenderPipeline, ShaderSource, Executor)` 가 공개다. 팩 셰이더용 파이프라인은 모드의 `ShaderSource`
     (`getShader(id, type)` 가 앞뒤를 붙인 소스를, `getInclude` 는 게임 것을 그대로)로 직접 컴파일하고, 결과를 게임의 `PipelineCache` 에 넣어 GUI 그리기가 찾게 한다.
     리소스 팩·`ShaderManager` 다시 읽기에 손대지 않는다. 다시 읽기(F3+T)가 `PipelineCache` 를 비우면 다음에 쓸 때 다시 컴파일한다. 이름공간은 모드 전용(`better_uiux_pack:<해시>`).
   - (b) **프레임마다 바뀌는 값: 정의(define)로는 안 되고, 값 버퍼 + 요소 번호로 한다.** 지금 둥근 모양은 값을 셰이더 정의로 넣지만(`RoundPipelines`), `uTime`·마우스·인자는
     프레임마다 바뀐다. GUI 는 같은 파이프라인·텍스처의 요소를 한 번의 그리기로 묶으므로(`GuiRenderer.executeDraw`), 그리기마다 uniform 을 줄 수도 없다. 그래서
     - 모드 uniform 블록 하나(`BindGroupLayout.builder()` 로 새 레이아웃 `UiuxShader`): 요소 기록의 배열(크기·마우스·시간·불투명도·반지름·색·인자 16개).
       프레임마다 그 프레임의 셰이더 요소를 모아 한 번 올린다. 블록 크기는 16KB(GL 이 보장하는 최소)에 맞춰 한 프레임 요소 수 상한을 둔다(기록 384B 면 40개 안팎).
     - 정점에 요소 번호: 모드 정점 형식(위치·UV0·색 + `UV3`, `VertexConsumer.setUv3`)으로 요소 사각형을 그리는 모드 `GuiElementRenderState`. 변환·잘라내기는 지금 그리기처럼
       pose(`Matrix3x2f`)와 scissor 로 따른다.
     - GUI 렌더러가 그 블록을 묶게 하는 믹스인 하나(`GuiRenderer.executeDraw`, 두 로더): 그리는 파이프라인이 팩 셰이더면 `RenderPass.setUniform("UiuxShader", 이번 프레임 조각)`.
     - 제작자의 `uniform float speed = 1.0;` 은 모드가 지우고 `#define speed (uiuxArg(0).x)` 처럼 블록 안 값으로 바꿔 적는다(기본값은 Java 가 채운다). `sampler2D` 인자는 `Sampler0`~`2` 로.
   - (c) **텍스처: 칸이 3개다.** `TextureSetup` 은 텍스처 3장(`texure0`~`2`)이다. `image-shader` 는 `uImage` + `url()` 2장, `background-image` 는 `url()` 3장. 위 상한을 고쳤다.
   - 다른 길로 본 것: 그림 속 그림(`PictureInPictureRenderer`)은 요소마다 화면 밖 텍스처에 자유롭게 그릴 수 있지만 축에 맞춘 사각형으로만 붙여 회전·기울임 변환을 따르지 못하고
     요소마다 텍스처가 든다. 정점 속성만으로는 칸이 모자란다(색 4바이트, UV 2쌍, 법선, 선 두께). 둘 다 쓰지 않는다.
   **0단계 시제품 결과(2026-12-01, 브랜치 `feat/f10f-shader-proto`)**
   - 렌더(`mc26/render/PackShaders`, GT `ShaderProto`): 모드 `ShaderSource` 로 컴파일해 `PipelineCache` 에 넣기, 값 블록 `UiuxShader`(std140, `MappableRingBuffer`,
     `GuiRenderer.draw` 앞에서 올리고 `executeDraw` 의 `drawIndexed` 바로 앞에서 묶음), 요소 번호는 바닐라 `BlitRenderState` 의 정점 색 빨강·불투명도는 알파
     (사용자 정의 정점 형식·렌더 상태가 필요 없다. 그래서 위 (b) 의 `UV3` 안은 쓰지 않는다)가 된다: 움직이는 플라스마, 같은 파이프라인의 둘째 요소가 제 크기·불투명도로 그려짐.
   - 오류: 장치는 컴파일 오류를 로그에만 남기고 "파이프라인 없음" 만 준다. 26.3 의 CPU GLSL 컴파일러 `GlslCompiler`(shaderc, 공개 생성자)로 먼저 컴파일해
     오류 문구를 받고, 붙인 앞부분 줄 수를 빼 제작자 줄로 옮긴다. 같은 소스는 다시 컴파일하지 않는다.
   - 반복 상한: 손으로 넣은 `while (true)` 가 상한 256 에서 끝나 게임이 멈추지 않음.
   - GPU 시간: `GpuDevice.createTimestampQueryPool` + `RenderPass.writeTimestamp`(그리기마다 앞뒤), 4 프레임 고리로 읽는다. Fabric GT 에서 요소 셋에 약 23µs, 4 프레임 늦게 온다.
   - 애드온(`shader-glsl` 모듈, `LoopGuard`, 단위 시험): `glsl-transformer` 2.0.2 의 `SingleASTTransformer` 로 `For`·`While`·`DoWhile` 반복 몸체 앞에 상한 줄을 넣는다
     (중괄호 없는 몸체는 블록으로 감싼다, 주석 안의 반복은 반복이 아니다). pom 이 ANTLR 도구(icu4j 13MB)를 끌어오므로 빼고 런타임만 쓴다: 묶음 약 1MB.
   - **예제 관문 통과(2026-12-01)**: 내장 팩 `better_uiux:shader_demo`(흐르는 그라디언트, 노이즈 물결, 마우스를 따라가는 빛, 빛나는 둥근 테두리, 호버 물결,
     `shader()` 값끼리 전환, 이미지 물결 왜곡, `@property --progress` 디졸브, 마스크 텍스처)가 모두 `effect()` 만으로 경고 없이 그려진다(GT `ShaderProto`, 호버 스크린샷).
     관문에서 더한 넣는 값: `uHoverTime`(호버가 바뀐 뒤 지난 초), `uPressed`. 찾은 빠진 점: `transition: --이름` 을 문법 검사가 막고 있었다(F10c 의 빠짐, 고침).
   - 1·2단계 구현(같은 브랜치): core `ShaderValues`(값 읽기)·`Backgrounds`·`UiPainter`(`image-shader`)·`PackAssets`(경로)·`Interpolator`(보간), api `ShaderSpec`·`drawShader`·`drawImageShader`,
     core `ShaderChecker` 인터페이스, 애드온 `GlslShaderChecker`(상한 넣기, uniform 지우고 목록), backend `ShaderDraws`(파일·핫리로드·인자 잇기·텍스처) ·`PackShaders`(값 블록·상한 조절).
     glsl-transformer 2.0.2 는 `#line` 을 내지 않아, 제작자 줄의 오류는 원본(숫자 uniform 의 `uniform` 낱말만 뗀 것)을 먼저 컴파일해 받는다.
   - 2단계 나머지(2026-12-01): 예제 팩을 애드온으로 옮김(설치하면 `better_uiux_shader:shader_demo`), 애드온 모드 메타(Fabric·NeoForge, id `better_uiux_shader`, 양쪽,
     AGPL-3.0-only)·`LICENSE` 안내문·`bundleJar`(약 1MB). `[shaders] enabled`·`serverShaders`(설정 화면 Screens 탭). 반복 분류(`LoopKinds`: 증명됨·증명 못 함·확실한 무한,
     무한은 오류). 번들이 `.fsh`·`.glsl` 을 받고, 서버는 `ShaderBundleFilter` 로 애드온 없음·오류·무한 반복이 있는 팩을 빼고 증명 못 한 셰이더를 기억한다.
     **바뀐 점(확인 창 시점)**: 확인 창은 "접속 전" 이 아니라 "증명 못 한 반복이 든 서버 셰이더를 처음 그리려 할 때" 한 번 뜬다(`ShaderConsent`, 동의 팩 `shaders.uiml`,
     `server-shader-consent.toml`). 접속 전 요청(`ScriptConsent.Request`)은 뒤에 남는 바이트를 거절해서 넓히면 이전 판 클라이언트가 접속하지 못하고, 셰이더는
     클라이언트에서만 돌아 서버가 답을 알 필요가 없기 때문이다(프로토콜 그대로).
   - 아직: NeoForge 실행 확인(Prism, 애드온 포함), 애드온 `LICENSE` 전문(받기 전 사용자 확인), glsl-transformer 가 품은 `org.apache.commons.collections4`
     클래스가 다른 모드와 겹치는지(NeoForge 같은 패키지 금지), 서버 셰이더 동의 GameTest(전용 서버), 3단계 텍스트 에디터, 5단계 위키.
   - 남은 0단계: 위 방식으로 시제품(파이프라인 하나, 값 버퍼, 믹스인)을 만들어 예제 묶음이 `effect()` 만으로 되는지 본다. 같은 시제품에서 S4 의 반복 상한 넣기와
     GPU 타임스탬프 측정(결과가 몇 프레임 늦게 오는지, 26.3 의 `GpuQueryPool` 이 두 로더에서 되는지)을 확인한다. 파서는 애드온의 `glsl-transformer` 2.0.2(S5): 애드온 jar 크기(ANTLR 런타임 포함),
   두 로더에서 애드온을 찾는 방법을 본다.
1. **core**: CSS 값 `shader(경로, 값…)`(`background-image`, 새 속성 `image-shader`), 인자 해석(`var()`·`calc()`·색·`url()`), `shader()` 값끼리의 보간,
   lint(인자 개수·타입은 셰이더를 읽은 뒤 backend 가 경고)·XSD·`.d.ts`·위키 속성 목록.
1b. **애드온 `shader-glsl`(S5, AGPL-3.0)**: 새 Gradle 모듈(`script-graal` 처럼 자기 버전·`LICENSE`·묶음 jar, 두 로더의 모드 메타). `glsl-transformer` 로 AST 파싱,
   반복 분류(증명됨·증명 못 함·확실한 무한), 상한 넣기·uniform 바꿔 적기, 상한 검사(소스·인자·텍스처·함수 수), 줄 번호 표, 다시 쓴 GLSL 내보내기.
   core 에는 Apache-2.0 인 좁은 인터페이스만 둔다(`ShaderChecker`: 소스 → 판정·다시 쓴 소스·uniform 목록·진단). 본체는 `ScriptBridge` 처럼 클래스 이름으로 있는지 보고 부른다
   (`Class.forName`, 없으면 셰이더 끔). 서버(팩 읽기·`/serverui reload`)와 클라이언트(컴파일 전)가 같은 인터페이스를 부른다.
2. **backend**: 소스 읽기(팩 상대·핫리로드 감시), 제작자 `uniform` 선언 읽기(이름·타입·기본값·순서), 앞뒤 붙이기(도우미 라이브러리 포함),
   파이프라인 만들기(모드 `ShaderSource` 로 컴파일)·캐시(`PipelineLru`), 값 버퍼·요소 번호·`executeDraw` 믹스인(두 로더), 인자 → 값 버퍼·텍스처, 개수·타입 경고, 실패 시 대체,
   오류 줄 번호 옮기기, `uIterMax` 조절기(GPU 타임스탬프, 예산, 끄기), 서버 셰이더 동의(`ScriptConsent` 확장, `[server] shaders`, 증명 못 한 반복이 있을 때만 확인 창 줄, 기억), 서버 쪽 검사·거르기.
3. **텍스트 에디터**: 게임 안 코드 에디터 `CodeLang` 에 GLSL(색칠, 저장 시 핫리로드·오류 줄 표시). VS Code 확장: `.fsh/.glsl` 언어 연결, `uTime`·도우미 함수 등 넣는 값의 완성·설명,
   `.uicss` 의 `shader("…", …)` 에서 그 셰이더의 `uniform` 순서·타입을 인자 힌트로, 게임이 보내는 컴파일 오류를 진단으로.
4. **테스트**: core 단위(값 해석, 인자, `shader()` 보간, lint, 검사기: 반복 분류·상한 넣기·uniform 바꿔 적기·줄 번호, 속이려는 소스 모음 — 주석·매크로 안의 반복,
   반복 변수를 함수 `inout` 으로 바꾸기 등), GameTest(`shader_demo` 예제 스크린샷 비교, 컴파일 오류 → 대체 그림 + 오류, 파일 고치면 핫리로드,
   `while (true)` 셰이더가 게임을 멈추지 않고 상한에서 끝남, 무거운 셰이더 → `uIterMax` 가 내려가거나 꺼짐, 서버 셰이더: 확실한 무한 반복은 서버가 보내지 않음,
   증명 못 한 반복 → 확인 창 거절이면 그리지 않음·허용이면 그림, 증명된 반복만 → 묻지 않고 그림, 애드온 없음 → 클라이언트는 그리지 않고 경고·서버는 셰이더 팩을 배포하지 않음,
   `GT DedicatedServer`), NeoForge 손 확인. 애드온 단위 시험은 애드온 모듈에(`script-graal` 처럼).
5. **문서**: 위키 새 쪽 "Shaders"(영어·한국어: 애드온 설치, 라이선스가 AGPL-3.0 인 이유), Installation 쪽에 애드온, UICSS 참조, 알려진 한계(애드온 없으면 셰이더 없음,
   반복 상한과 기기에 따라 덜 그려질 수 있음, 서버 셰이더 확인 창, 후처리 없음). 릴리스 자산에 `shader-glsl` jar 추가.

## 정할 것
| 번호 | 질문 | 권장 |
|---|---|---|
| S1 | 제작자가 `main()` 전체를 쓰나, `effect()` 하나만 쓰나 | **정함(2026-11-30, 사용자): `effect()` 하나.** 단 그것만으로 다양한 UI 효과가 되는지가 가장 중요한 기준이다: 위 "할 수 있어야 하는 것" 과 0단계 예제 관문 |
| S2 | 서버 팩 셰이더 | ~~정함: 사용자가 그 서버를 허용하면 쓴다~~ → **S4 로 바뀜**(확인 창은 증명 못 한 반복이 있을 때만) |
| S4 | 셰이더 안전(S2 를 바꿈) | **정함(2026-12-01, 사용자)**: AST 검사·변환, 모든 반복에 프레임마다 조절하는 상한(`uIterMax`, GPU 타임스탬프로), 확실한 무한 반복은 거절, 서버는 걸러 보내지 않고 클라이언트는 다시 검사, 확인 창은 증명 못 한 반복이 있는 서버 셰이더에만, 로컬 팩은 묻지 않음. |
| S5 | GLSL 파서와 라이선스 | **정함(2026-12-01, 사용자)**: 파서는 `glsl-transformer`(ANTLR 기반, Iris 가 씀). 그 라이선스가 AGPL-3.0 이라(이 모드는 Apache-2.0) **셰이더 기능을 별도 애드온 `shader-glsl`(AGPL-3.0)** 에 둔다(`script-graal` 과 같은 방식: 본체 jar 에 넣지 않는 선택 모듈). 직접 작성한 파서는 두지 않는다(검토 뒤 사용자가 뺌). **애드온이 없으면 셰이더는 어디서도 쓰지 않는다**: 클라이언트는 `shader()` 를 그리지 않고(원래 배경색·이미지) 경고 한 번("셰이더를 쓰려면 shader-glsl 애드온"), 서버는 셰이더를 쓴 팩을 배포하지 않는다(그 팩을 보내지 않고 서버 로그·`/serverui reload` 결과에 이유). 서버와 클라이언트가 같은 파서를 쓰므로 판정이 갈리지 않는다(애드온 판이 다르면 클라이언트 판정이 이긴다: 클라이언트가 다시 검사). 판은 **안정판 `2.0.2`**(2025-01, ANTLR 런타임 4.13.1, jar 약 700KB. 사용자 정함 2026-12-01). `3.0.0-pre3` 은 사전 공개라 쓰지 않는다 |
| S3 | 매개변수 전달 | **정함(2026-11-30, 사용자, `--shader-*` 에서 바꿈): `shader(경로, 값…)` 인자 → 제작자 `uniform` 선언 순서.** `var()` 를 인자에 쓸 수 있고, 움직임은 `shader()` 값 보간과 `@property`(F10c) 로 |

## 진행
- [x] 0 조사·예제 관문(2026-12-01)  - [x] 1 core(값·보간·image-shader·XSD. 셰이더 인자 개수·타입 lint 는 그리기 때 경고로 대신)  - [x] 2 backend(그리기·상한 조절·설정·서버 거르기·동의, NeoForge 손 확인 2026-12-01)
- [x] 3 텍스트 에디터(게임 안 코드 편집기 GLSL·파일 목록, VS Code `glsl` 언어·완성·설명·`shader()` 인자 힌트. 게임 컴파일 오류를 VS Code 진단으로 보내기는 남음)
- [x] 4 테스트(core·애드온 단위, GT `ShaderProto`·`DedicatedServer`)  - [x] 5 문서(위키 Shaders 영·한, 관련 쪽)
- 남은 것(나중): 게임 컴파일 오류 → VS Code 진단, glsl-transformer 가 품은 `org.apache.commons.collections4` 클래스를 다른 패키지로 옮기기(다른 모드와 겹칠 때 대비), `.d.ts` 에 셰이더 없음(CSS 값이라 해당 없음)

# 렌더링 컬링(안 보이는 부분 그리기 제외) 계획

## Context

CSS3 확장(둥근 모서리·그림자·그라디언트·둥근 클립 등) 이후 화면이 무거워졌다. 지금 `UiPainter.paintBox` 는 **보이든 말든 모든 상자**에 대해 매 프레임 스타일 계산 → 값 파싱 → 그리기 명령 발행을 한다. 목표는 "정면에서 봤을 때 안 보이는 것"(화면/클립 밖, 불투명한 것에 완전히 가려진 것)을 그리기에서 빼는 것.

### 코드 조사로 확인한 사실

- `core/.../render/UiPainter.java:64` `paintBox`: 가시성 검사는 `b.visible()` 뿐. 화면 밖·`scroll`/`overflow:hidden` 클립 밖 상자도 `state.style(b)`(상태 규칙 매칭 + `AnimationEngine.apply`), `BoxPainter.radii/parseShadows(2번)/parseGradient`, `TextStyle.of`+줄바꿈을 전부 수행한다.
- **둥근 클립이 가장 비싸다**: `overflow:hidden` + `border-radius` 는 클립 띠(최대 12개, `BoxPainter.MAX_CLIP_STRIPS`)마다 **자식 서브트리 전체를 다시 그린다**(`UiPainter.java:160-165`). 띠와 겹치지 않는 자식도 매번 전부 그린다 → 최대 12배.
- `scroll` 은 자식을 절대 좌표(스크롤 오프셋 반영)로 배치하고(`LayoutEngine.java:503-509`) 클립만 건다 → 긴 목록은 안 보이는 행까지 전부 그린다.
- 마인크래프트 쪽(`GuiGraphicsExtractor` / `GuiRenderState`, `neoforge/build/moddev/artifacts/minecraft-patched-26.3.0.101-sources.jar` 로 확인):
  - 가위(scissor) 스택의 바닥이 화면 사각형이고, 요소의 `bounds` = 가위 ∩ 요소. 겹치지 않으면 `null` → `findAppropriateNode` 가 **요소를 버린다**. 즉 화면/클립 밖 요소는 GPU 까지 가지 않는다. 그러나 버리기 전까지의 비용(우리 쪽 스타일·파싱, MC 쪽 상태 객체·행렬 할당)은 그대로 든다.
  - 요소를 넣을 때마다 `navigateToAboveHighestElementWithIntersectingBounds` 가 기존 요소들과 교차 검사를 한다(요소 수에 대해 제곱에 가까운 비용). `docs/css3-plan.md` 의 "명령 수가 곧 비용(8,400개에서 9fps)" 의 원인.
  - **가려진 요소(occlusion)는 MC 가 걸러 주지 않는다** → 불투명 상자 뒤의 것도 전부 제출·그려진다.
- 그리기 패스에 부수 효과가 있다(컬링 시 깨지면 안 되는 것):
  - 명령형 애니메이션의 종료 확정·`onFinish` 가 `AnimationEngine.applyImperatives`(그리기 패스의 `state.style(b)` 경유)에서만 일어난다(`AnimationEngine.java:243-256`).
  - `McViewerWidget` 은 `paint` 안에서 월드 틱을 진행한다(`McViewerWidget.java:126-133`, 주석상 "안 보이는 월드는 멈춘다"가 의도된 동작).
- 에디터는 `g.pushTransform(panX, panY, …)` 뒤에 `doc.paint` 를 부른다(`EditorController.java:2309-2312`) → 문서가 실제 화면 영역을 모른다.

### 외부 라이브러리 판단: 쓰지 않는다

- 대상이 "트리 구조 + 축 정렬 사각형" 수백~수천 개이고, 부모 서브트리 경계로 가지치기하면 노드당 사각형 교차 검사 1번이다. R-tree 류(JTS `STRtree`, RTree2D 등)는 재배치 때마다 색인을 다시 만들어야 하고 이 규모에서는 이득이 없다.
- `core` 는 마인크래프트 비의존 + 의존성 최소(현재 jcodec 하나) 원칙이고, 라이브러리를 넣으면 Fabric/NeoForge 양쪽 jar 에 포함·재배치해야 한다.
- 회전/확대 변환의 역변환은 2D 아핀 20줄 이내. GPU 오클루전 쿼리/Hi-Z 는 `GuiGraphicsExtractor` 경로(2D, 공식 API 만 사용 원칙)에서 쓸 수 없다.
- 다시 검토할 조건: 한 화면 상자가 수만 개가 되거나, 트리와 무관한 임의 영역 질의가 필요해질 때.

### 한계(미리 밝혀 둠)

컬링은 **안 보이는 것이 있을 때만** 효과가 있다. 전부 화면에 보이고 서로 가리지 않는 장식 격자(기존 `gt_adv_perf` 240칸)는 컬링으로 빨라지지 않는다 → 그 경우는 3단계(프레임마다 반복되는 파싱 캐시)가 담당한다. 그래서 0단계에서 먼저 잰다.

---

## 0단계 — 측정 기준 만들기 (S)

- `UiPainter` 에 `PaintStats`(방문 상자 수 / 클립·화면 컬링 수 / 가림 컬링 수) 추가, `UiDocument.lastPaintStats()` 로 노출. 명령 수는 기존처럼 `DrawList.commands().size()`.
- `fabric/src/gametest/.../Css3AdvancedClientGameTest.renderCost` 에 화면 4개 추가하고 `[PERF]` 로그(fps, 명령 수, `paint ms/frame`)를 **구현 전에 한 번 기록**:
  1. `gt_cull_scroll`: 장식(둥근 모서리+그림자+그라디언트) 행 500개 scroll, 보이는 행 ~10개
  2. `gt_cull_roundclip`: `overflow:hidden; border-radius:16` 컨테이너 안에 자식 100개
  3. `gt_cull_occluded`: 240칸 장식 격자 위에 화면 전체를 덮는 불투명 패널
  4. 기존 `gt_adv_perf`(전부 보임) — 컬링 효과 없음이 정상인 대조군

## 1단계 — 화면/클립 컬링 (M) — 핵심

수정: `core/.../render/UiPainter.java`, `core/.../layout/LayoutBox.java`, `core/.../doc/UiDocument.java`, `core/.../anim/AnimationEngine.java`, `core/.../edit/EditorController.java`, 새 파일 `core/.../render/InkBounds.java`.

1. **잉크 경계(ink bounds)** — 상자가 실제로 칠할 수 있는 최대 사각형. `InkBounds.compute(root)` 를 `UiDocument.relayout()` 끝(`index(layout)` 옆)에서 한 번, 아래에서 위로:
   - 자기 영역 = 상자 사각형 ∪ 바깥 그림자(`ox/oy/blur/spread`, 기존 `BoxPainter.parseShadows` 재사용) ∪ 아웃라인(`outline-offset + outline-width`) ∪ 버튼 포커스 고리 1px ∪ 줄바꿈 없는 글자의 넘침 폭(`TextStyle.width`).
   - 서브트리 영역 = 자기 영역 ∪ 자식 서브트리 영역. 단, 자신이 클립(`overflow:hidden` 또는 `scroll`)이면 자식 몫은 자기 상자로 자른다.
   - `LayoutBox` 에 `inkX0,inkY0,inkX1,inkY1`(서브트리)와 `boolean inkUnbounded` 추가. 다음이면 `inkUnbounded = true`(조상으로 전파) → 이 가지는 값싼 서브트리 검사를 건너뛴다:
     - `dialog`(배경 어둡게가 루트 전체를 칠함)
     - 기본 스타일·상태 규칙(`dynRules`)·`animation`/`transition` 에 `translate-x/y scale rotate box-shadow outline-*` 가 있음(그릴 때 값이 달라질 수 있음)
     - 커스텀 위젯(`UiWidgets` 등록분; 상자 밖에 그릴 수 있음). 내장 위젯은 상자 안에만 그리므로 제외.
2. **컬 사각형 스택** — `UiPainter.paint(root, g, state, cullX, cullY, cullW, cullH)` 오버로드. 재귀 인자로 현재 컬 사각형을 넘긴다.
   - `paintBox` 진입 직후(스타일 계산 **전**): `!inkUnbounded` 이고 서브트리 영역이 컬 사각형과 안 겹치면 즉시 return.
   - 스타일 계산 후: `opacity == 0` 이면 return. 변환이 있으면 컬 사각형을 **역변환한 뒤 외접 사각형**으로 바꿔 자식에게 넘긴다(이동만이면 단순 평행 이동). 자기 장식은 "실제 그리기 스타일로 구한 자기 영역"이 컬과 겹칠 때만 그린다.
   - 클립: `pushClip` 할 때 컬 = 컬 ∩ 클립 사각형. **둥근 클립 띠 루프는 띠마다 컬 = 컬 ∩ 띠** → 띠와 안 겹치는 자식이 빠져 12배 재그리기가 사라진다. 교집합이 비면 그 띠는 `pushClip` 자체를 생략.
3. **부수 효과 보존**
   - `AnimationEngine.finishDue(now)` 추가: 끝난 명령형 애니메이션의 확정·`onFinish` 를 노드 방문과 무관하게 처리. `UiDocument.paint` 에서 `painter.paint` 전에 호출. 명령형 애니메이션이 걸린 노드의 조상 사슬은 그동안 `inkUnbounded` 로 취급(`anim` 에 `animatingNodes()` 노출).
   - 위젯: `UiWidget` 에 `default void culled(Frame f) {}` 추가, 컬링된 상자의 위젯에 호출. `McViewerWidget` 은 구현하지 않음(기존 "안 보이는 월드는 멈춘다" 유지).
4. **호출부**
   - `UiDocument.paint(gfx, mx, my)` → 컬 = `(0,0,viewW,viewH)`. `setCullingEnabled(boolean)` 추가(문제 시 끄는 스위치, `UiConfig` 의 디버그 옵션으로 연결).
   - `EditorController.paintDocument`: 컬 = `(-panX, -panY, viewW, viewH)` 를 넘기는 `doc.paint` 오버로드 사용.
   - `HudManager`(`backend-mc26/.../HudManager.java:94`)는 변경 없음.
5. 히트 테스트(`UiDocument.hit`)는 건드리지 않는다(그리기 전용 최적화).

## 2단계 — 가림(occlusion) 컬링 (M)

수정: `UiPainter.java`, 새 파일 `core/.../render/Occluders.java`.

1. **가리개 수집(프레임당 1회, 그리기 전 패스)**: 그리기 순서(`paintOrder()` 전위 순회)로 번호를 매기며(`seq`, 서브트리 끝 `endSeq`) 다음을 모두 만족하는 상자를 가리개로 등록:
   - 보이고, 누적 `opacity == 1`, 자신·조상에 변환 없음
   - 배경이 완전 불투명: 단색 알파 255, 또는 모든 정지점이 불투명한 그라디언트(`BoxPainter.parseGradient` 재사용). 이미지/영상/위젯은 제외.
   - 가리개 사각형 = 상자 ∩ 조상 클립들. 둥근 모서리면 각 변을 최대 반지름만큼 줄인 안쪽 사각형.
   - 넓이가 뷰포트의 5% 이상인 것만, 큰 순서로 최대 16개(검사 비용 상한). 후보 판정용 스타일은 넓이 조건을 통과한 상자에만 계산하고 본 패스와 공유(프레임 캐시).
2. **검사**(1단계의 컬 검사 바로 뒤):
   - 서브트리 생략: `!inkUnbounded` 이고 `seq(가리개) > endSeq(상자)` 인 가리개 하나가 (서브트리 영역 ∩ 컬)을 완전히 포함 → return.
   - 자기 장식만 생략: `seq(가리개) > seq(상자)` 인 가리개(자손 포함)가 자기 영역을 포함 → 배경·그림자·테두리는 건너뛰고 자식은 계속 그린다(예: 루트 배경이 화면 전체를 덮는 불투명 자식 페이지에 가려진 경우).
3. 가리개가 0개면 패스 비용은 트리 순회 1회뿐. `PaintStats` 에 가림 컬링 수 기록.
4. `blurBackground`/화면 배경(`ScreenBackground`)은 문서 내용보다 먼저 그려지는 별도 경로라 대상 아님.

## 3단계 — 프레임마다 반복되는 계산 줄이기 (M, 0단계 수치를 보고 진행)

전부 보이는 화면에도 효과가 있는 부분. 컬링과 독립.

- `StyleMap` 에 파싱 결과 캐시 슬롯(반지름 토큰, `Shadow` 목록, `Gradient`, 테두리 두께/색, `TextStyle`)을 두고 `put/putAll` 때 무효화. `LayoutBox.effective()` 가 캐시된 인스턴스를 돌려주고 `AnimationEngine.apply` 는 움직이지 않으면 원본을 그대로 돌려주므로 정적 UI 에서는 거의 항상 적중한다. `UiPainter.java:94,105` 의 `parseShadows` 2회 호출도 1회로.
- `LayoutBox.paintOrder()`: `z-index` 가 있을 때 매번 정렬·할당 → 상자에 결과 캐시.
- 글자 줄바꿈 결과(`ts.lines`)를 (글자, 폭, 스타일) 키로 상자에 캐시.

---

## 재사용하는 기존 코드

- `BoxPainter.parseShadows / parseGradient / radii / Radii.fit·shrink / clipStrips` (`core/.../render/BoxPainter.java`)
- `TextStyle.of / width / availableWidth` (`core/.../layout/TextStyle.java`)
- `LayoutBox.paintOrder / visible / dynRules / isLayoutKey` (`core/.../layout/LayoutBox.java`)
- `DrawList` 기록(테스트에서 "컬링 켬/끔" 결과 비교), 골든(`core/src/test/resources/golden/*`)
- `Css3AdvancedClientGameTest.renderCost` 의 `[PERF]` 측정 틀

## 검증

1. **core 단위 테스트** `core/src/test/.../render/CullingTest.java`(신규):
   - 동등성: 여러 문서(scroll, 둥근 클립, 변환, 그림자가 화면에 걸친 상자, z-index 겹침, dialog)를 `DrawList` 에 기록한 뒤, 컬링 켬/끔 각각의 명령을 뷰포트·클립으로 잘라 비교 → **보이는 결과가 같아야 한다**.
   - 감소: scroll 500행에서 방문 상자 수·명령 수가 보이는 행 수에 비례, 둥근 클립에서 자식 그리기 횟수가 띠 수와 무관.
   - 경계: 그림자/아웃라인만 화면에 걸친 상자가 그려짐, 회전·확대된 상자가 잘못 빠지지 않음, `:hover` 로 그림자가 생기는 상자, 반투명·둥근 가리개 뒤는 생략되지 않음, 가리개 아래 상자의 명령형 애니메이션 `onFinish` 가 호출됨.
   - 기존 골든 6종은 **변경 없이 통과**해야 한다(골든 화면은 전부 뷰포트 안).
   - 실행: `./gradlew :core:test` (JDK 경로 문제 시 `docs/css3-plan.md` 의 `-Dorg.gradle.java.home=…` 방식)
2. **실기**: `./gradlew :fabric:runClientGameTest` — 0단계 화면 4개의 `[PERF]` 를 전/후 비교(1·2·3번은 명령 수와 `paint ms` 감소, 4번은 3단계 전까지 변화 없음), 기존 픽셀 검사(`Css3VisualClientGameTest`) 통과, `-PgfxBackend=vulkan|opengl` 둘 다. `./gradlew :neoforge:runSmokeClient` 의 `[SMOKE] PASS`.
3. 에디터: 화면을 팬 한 상태에서 문서가 잘리지 않는지(`EditorClientGameTest` + 팬 후 스크린샷 1장).
4. 문서: `docs/render-backend-notes.md` 에 MC 쪽 컬링 동작(가위 밖은 버림, 가림은 안 버림)과 이번 구조를, `docs/css3-plan.md` 성능 절에 전/후 수치를 추가.

## 순서와 위험

- 순서: 0 → 1 → (수치 확인) → 2 → 3. 단계마다 커밋.
- 가장 큰 위험은 "보여야 할 것이 빠지는" 잘못된 컬링 → 모든 불확실한 경우는 `inkUnbounded`(컬링 안 함)로 보수적으로 처리하고, 동등성 테스트와 끄는 스위치로 막는다.
- 재배치마다 `LayoutBox` 트리가 새로 만들어지므로(`LayoutEngine.build`) 잉크 경계 계산도 매번 다시 한다(트리 1회 순회 + 그림자 파싱). 바인딩이 매 프레임 바뀌는 HUD 에서 이 비용이 눈에 띄면 3단계의 `StyleMap` 캐시로 흡수한다.

---

## 구현 결과 (2026-11-13)

1~3단계를 구현했다. 계획과 달라진 점:

- **위젯 훅**: `UiWidget.culled(Frame)` 대신 `UiWidget.paintOutset()` 을 넣었다. 음수(기본)면 "어디든 그릴 수 있음"이라 컬링하지 않고, 내장 위젯은 4px. `McViewerWidget` 은 기본값이라 종전처럼 항상 그려진다.
- **가리개는 단색 배경만**: 그라디언트 배경은 가리개로 쓰지 않는다(근사 렌더링이 모든 픽셀을 덮는다는 보장을 테스트로 묶지 못했다).
- **3단계는 일부만**: `box-shadow`/그라디언트 해석 결과를 값 글자 기준으로 기억(`BoxPainter`, 512개 상한)하는 것만 했다. `StyleMap` 캐시 슬롯, `paintOrder()` 캐시, 글자 줄바꿈 캐시는 하지 않았다.
- **끄는 스위치**: `UiDocument.setCullingEnabled(false)` 또는 `-Dbetteruiux.noCull=true` (`config.toml` 옵션으로는 연결하지 않았다).
- **동작이 달라지는 점**: 화면 밖에 있는 동안은 그 요소의 `@keyframes` 시작 시각·전환 상태가 갱신되지 않는다 → 처음 화면에 들어올 때 애니메이션이 시작된다. 스크립트/Java 로 시작한 애니메이션의 종료 콜백은 화면 밖이어도 제때 불린다.

### core 측정 (`DrawList` 로 그리기 명령을 만드는 시간, ms/프레임, 480x270)

| 화면 | 컬링 끔 | 컬링 켬 |
|---|---|---|
| 장식 격자 240칸(전부 보임) | 1.16 | 0.72 |
| scroll 안 장식 행 500개(보이는 것 ~10개) | 2.32 | 0.07 |
| 둥근 클립(`border-radius: 20`) 안 자식 100개 | 5.63 | 0.79 |
| 장식 격자 240칸 + 화면을 덮는 불투명 패널 | 1.12 | 0.01 |

(파싱 기억을 넣기 전에는 "끔" 값이 각각 2.52 / 5.02 / 11.12 / 2.25 였다. 전부 보이는 격자의 켬/끔 차이는 컬링 효과가 아니라 측정 순서에 따른 예열 차이다.)

검증: `core` 테스트 전체 통과(`CullingTest` 21개: 켬/끔의 보이는 명령·픽셀 동등성), 골든 6종 변경 없음.

### 실기 측정 (Fabric GameTest, OpenGL, NVIDIA, 2026-11-13)

| 화면 | 명령 수 (끔 → 켬) | fps (끔 / 켬) |
|---|---|---|
| `gt_cull_scroll` (장식 행 500개) | 18,505 → 486 | 119 / 120 |
| `gt_cull_roundclip` (둥근 클립 안 자식 100개) | 15,654 → 327 | 120 / 120 |
| `gt_cull_occluded` (격자 240칸 + 불투명 덮개) | 8,643 → 3 | 120 / 119 |

이 PC 에서는 fps 가 상한(120)에 붙어 있어 fps 차이는 보이지 않는다(가위 밖 요소는 마인크래프트가 어차피 GPU 로 보내지 않고, 셰이더 파이프라인 이후로는 명령 8천 개도 120fps 다). 줄어든 것은 우리 쪽 명령 생성 시간과 마인크래프트에 넘기는 요소 수다. `runClientGameTest` 전체 통과(기존 픽셀 검사 포함). **Vulkan(`-PgfxBackend=vulkan`)과 NeoForge 스모크는 이번에 돌리지 않았다.**

## 추가 점검 (2026-11-13, 스택 샘플링)

컬링과 별개로 프레임 비용을 샘플링해 보니 **값 해석 쪽에 숨은 비용**이 훨씬 컸다. 고친 것:

- `TextStyle`: `font-weight: normal` 을 숫자로 읽으려다 **글자마다 매 프레임 예외를 던지고 있었다**(프레임 시간의 55~80%). 숫자로 시작할 때만 파싱.
- `CssMath.resolve`: 모든 속성 값마다 정규식을 새로 컴파일해 맞춰 봤다(재배치 시간의 35%). 미리 컴파일 + 값싼 사전 검사.
- `Selector`: 상태 규칙을 맞출 때마다 class 목록을 정규식으로 쪼갰다 → 할당 없는 단어 검사.
- `Interpolator.format`: 애니메이션 값마다 `String.format` + 정규식 2번 → 직접 조립.
- `LayoutBox.paintOrder`: `z-index` 가 있으면 매 호출 정렬 → 상자에 결과 보관.

core 측정(ms/프레임, 장식 칸 200개 + 글자, 480x270):

| 화면 | 전 | 후 |
|---|---|---|
| 정적인 장식 격자 | 0.68 | 0.14 |
| hover/transition 규칙이 있는 격자 | 0.69 | 0.20 |
| 칸마다 `@keyframes` 애니메이션 | 0.80 | 0.24 |
| 바인딩이 매 프레임 바뀜(매 프레임 재배치) | 5.81 | 0.94 |
| `z-index` 가 있는 격자 | 0.58 | 0.09 |

### 남은 후보 (하지 않음, 효과 큰 순)

1. **재배치가 트리 전체를 새로 만든다**: 바인딩 글자 하나만 바뀌어도 모든 상자의 스타일을 다시 해석한다(남은 재배치 시간의 약 2/3 가 `StyleResolver`). 글자만 바뀐 경우 스타일 해석을 재사용하면 HUD 처럼 값이 매 프레임 바뀌는 화면이 가장 크게 준다. 구조 변경이라 규모 M~L.
2. **상태 규칙 매칭**: `:hover` 규칙이 있는 상자는 매 프레임 선택자를 다시 맞춘다(그 화면 시간의 약 1/3). 호버/눌림/포커스 노드가 바뀌지 않은 프레임에는 결과를 재사용할 수 있다. 규모 S~M.
3. **키프레임 평가**: 움직이는 상자마다 값 글자를 만들고 다시 파싱한다(글자 ↔ 숫자 왕복). 숫자 상태로 들고 있으면 줄지만 `StyleMap` 이 글자 기반이라 규모 M.
4. **글자 줄바꿈 결과 보관**: 줄바꿈하는 긴 글이 많은 화면에서만 의미가 있다. 규모 S.
5. **마인크래프트 쪽 묶음(batch)**: 반지름·번짐 조합마다 파이프라인이 달라 묶음이 끊긴다. 이 PC 에서는 8천 명령도 120fps 라 급하지 않고, 느린 GPU 에서 수치를 본 뒤 결정.

## 재배치 때 스타일 해석 재사용 (2026-11-13, 남은 후보 1번)

"내용의 크기"만 달라진 경우(바인딩 글자, 스크롤 위치, 늦게 알게 된 이미지 크기)에는 상자 트리와 해석된 스타일을 그대로 두고 **배치만 다시** 한다(`LayoutEngine.placeAgain`, `UiDocument.markPlaceDirty`). 속성·스타일·구조·화면 크기 변경, 탭 전환, 레이아웃 애니메이션, 레이아웃에 영향을 주는 상태 규칙은 종전대로 전체를 다시 만든다.

- 근거: 스타일 해석은 바인딩 값을 읽지 않는다(바인딩은 글자와 위젯 속성 값에만 쓰인다). 배치 단계는 스타일을 읽기만 하고 사각형만 고쳐 쓴다.
- 측정(core, 매 프레임 바인딩이 바뀌는 화면): 장식 칸 200개 0.78 → 0.37 ms/프레임, 기본 HUD 데모 0.071 → 0.058 ms/프레임.
- 검증: `PlaceOnlyRelayoutTest` — 배치만 다시 한 결과의 그리기 명령이 전체 재배치와 같음(flex-wrap, grid, 줄바꿈 글자, absolute, scroll, progress, HUD 데모), 상자 트리가 유지됨, 스타일 변경 시에는 다시 만듦.
- 부수 효과: 바인딩이 바뀌어도 `LayoutBox` 객체가 유지된다(예전에는 매번 새 객체).

## fps 상한을 풀고 잰 실기 수치 (2026-11-13, NVIDIA, 창 1920x1080, 월드 안)

`Css3AdvancedClientGameTest.renderCost` 가 fps 상한(기본 120)과 수직 동기를 풀고 잰다. 한 번씩만 돌린 값이라 ±5% 정도는 오차로 본다.

| 화면 | OpenGL 끔 → 켬 | Vulkan 끔 → 켬 |
|---|---|---|
| `gt_cull_scroll` (장식 행 500개) | 553 → 1256 fps | 667 → 1606 fps |
| `gt_cull_roundclip` (둥근 클립 안 자식 100개) | 530 → 1351 fps | 644 → 1579 fps |
| `gt_cull_occluded` (격자 240칸 + 불투명 덮개) | 537 → 1488 fps | 863 → 1559 fps |

전부 보이는 격자 240칸(컬링 대상 없음): 기준 1051 / 1398, 단색 1030 / 1414, 둥근 모서리 1017 / 1409, 그라디언트 1016 / 1377, 테두리 848 / 1277, 그림자 751 / 1279, 모든 장식 649 / 823 (OpenGL / Vulkan fps).

## 계획에서 남았던 항목 처리 (2026-11-13)

| 항목 | 상태 | 내용 |
|---|---|---|
| 상태 규칙 매칭 재사용 (남은 후보 2) | 구현 | 호버/눌림/포커스 대상이 지난 프레임과 같으면 상자가 매칭 결과를 다시 쓴다(`Selector.DynState.stateVersion`, `LayoutBox.effective`). |
| 글자 줄 나누기 보관 (남은 후보 4) | 구현 | 스타일·글자·상자 폭이 같으면 `TextStyle` 과 줄 목록을 상자에 보관(`LayoutBox.paintCache`). |
| 프레임마다 반복되는 값 해석 (3단계의 나머지) | 구현 | 색(`Colors.parse`)과 `border-radius` 토큰을 값 글자 기준으로 기억. `StyleMap` 캐시 슬롯은 이것으로 대신한다(값이 고쳐 쓰이는 맵이라 슬롯은 위험). |
| 키프레임 평가 (남은 후보 3) | 일부 | 색 값 조립(`Colors.toCssFull`)의 `String.format` 제거, 숫자가 아닌 값(`box-shadow` 등)을 숫자로 읽으려다 예외를 던지던 것 제거. 글자 ↔ 숫자 왕복 자체는 남아 있다. |
| 그라디언트 가리개 | 구현 | 모든 정지점이 불투명한 linear/각도/radial/conic 그라디언트 배경도 가리개가 된다(근사 경로까지 픽셀 동등성 테스트). 반복 그라디언트는 제외. |
| `config.toml` 의 컬링 스위치 | 안 함 | `-Dbetteruiux.noCull=true` 와 `UiDocument.setCullingEnabled` 로 충분하다고 보고 설정 파일에는 넣지 않았다. |
| 마인크래프트 쪽 묶음 (남은 후보 5) | 안 함 | 상자 하나의 그림자·채움·테두리가 서로 다른 파이프라인이라 겹치는 층이 생긴다. 줄이려면 셰이더 하나로 합쳐야 하는 별도 작업이고, GPU 쪽 수치를 먼저 봐야 한다. |

core 측정(ms/프레임, 장식 칸 200개 + 글자, 마우스가 가끔 움직임):

| 화면 | 전 | 후 |
|---|---|---|
| 정적인 격자 | 0.083 | 0.067 |
| hover/transition 규칙이 있는 격자 | 0.164 | 0.106 |
| 불투명도 키프레임 | 0.228 | 0.213 |
| 칸마다 줄바꿈 글자 | 0.174 | 0.070 |
| 색 + 그림자 키프레임 | 2.119 | 0.331 |

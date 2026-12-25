# UI Display 계획: 월드에 그리는 UI (F13, 2026-12-25)

> 이 문서가 기준 계획이다. 구현 중 설계가 바뀌면 코드보다 먼저 이 문서를 고친다. [f12-plan.md](f12-plan.md) 다음 단계.
> 정할 것 D47~D56 은 모두 추천대로 정함(2026-12-25, 사용자).
> 조사는 소스 읽기와 `javap` 로 했고, 렌더링은 F13a 시제품으로 확인했다([결과](#f13a-결과-2026-12-25)). F13b([결과](#f13b-결과-2026-12-25)), F13c([결과](#f13c-결과-2026-12-25)), F13d([결과](#f13d-결과-2026-12-25))까지 만들었고, F13e 는 아직 설계다. 확인하지 못한 것은 [확인할 것](#확인할-것)에 모았다.

## 목표

`item_display`·`block_display`·`text_display` 처럼 월드에 놓이지만 블록·엔티티와 부딪히지 않는 표시물. 아이템·블록·글자 대신 **uiml 문서**를 그린다.

- 충돌·피격·밀림·중력이 없고, 기본으로는 마우스 입력도 받지 않는다.
- 스타일·애니메이션·바인딩·스크립트가 화면에서처럼 동작한다. 서버 값(`{server.키}`)은 플레이어마다 다르게 보일 수 있다(`text_display` 로는 안 되는 것).
- 위치·회전·크기·빌보드·밝기·보이는 거리·부드러운 이동은 바닐라 Display 와 같은 뜻으로 쓴다.
- Vulkan·OpenGL, Fabric·NeoForge 모두에서 같다. raw GL 은 쓰지 않는다.
- **모드가 없는 클라이언트도 지금처럼 서버에 접속할 수 있어야 한다**([server-sync.md](server-sync.md) 의 약속).

하지 않는 것: 화면을 3D 로 휘기, 블록에 붙는 새 블록·블록 엔티티, 월드 안 글자 입력, 뒤 풍경을 흐리는 `backdrop-filter`.

## 결론

1. **그리기**: 문서를 화면 밖 텍스처에 그리고, 월드에는 그 텍스처를 붙인 사각형 한 장만 낸다.
2. **서버 표시물**: 새 엔티티를 만들지 않고 바닐라 Display 엔티티(빈 `item_display`)를 **운반체**로 쓴다. 엔티티의 `data` 태그에 화면 id 를 적는다.
3. **클라이언트 표시물**: Java API 와 스크립트 모듈로 엔티티 없이도 띄운다. 2 와 같은 렌더러를 쓴다.
4. 가장 불확실한 1 을 시제품(F13a)으로 먼저 확인하고, 통과해야 나머지로 간다.

## 단계

| 단계 | 묶음 | 크기 | 테스트 |
|---|---|---|---|
| F13a | 표면 렌더러 시제품: 문서 → 텍스처 → 월드 사각형 | L | GT 스크린샷(Vulkan·OpenGL, 투명도 개선 켬·끔) |
| F13b | 클라이언트 표시물: 관리자, 예산, Java API, 설정 | L | core 단위(예산·정렬), GT |
| F13c | 스크립트 모듈 `uiux:display` | S~M | core 단위(옵션), GT |
| F13d | 서버 표시물: 운반체, 동기화, `/serverui display` | L | core 단위(코덱·한도), 전용 서버 GT, 스모크 |
| F13e | 조준점으로 누르기(선택, D55) | M~L | core 단위(좌표), GT, 서버 검사 |

순서(추천): F13a → F13b → F13d → F13c → F13e. F13d 가 "바닐라 Display 처럼"에 해당하는 본체이고, F13c 는 F13b 위의 얇은 층이라 뒤로 미뤄도 된다.
위키는 단계마다 함께 쓴다. 영어를 먼저 쓰고, 한국어는 로컬 LLM 경로(`docs/translation-source/`)로 옮긴다.

## 조사 결과

### 바닐라 Display (`net.minecraft.world.entity.Display`)

| 성질 | 구현 |
|---|---|
| 상호작용 없음 | `noPhysics = true`, `hurtServer` 가 false, 피스톤 반응 `IGNORE_ENTITY`, `isIgnoringBlockTriggers()` 가 true |
| 모양 값 | `transformation`(이동·왼쪽 회전·크기·오른쪽 회전), `billboard`(fixed·vertical·horizontal·center), `brightness`, `view_range`, `width`·`height`(0 이면 컬링 안 함), 그림자, 외곽선 색 |
| 부드러운 이동 | `interpolation_duration`, `start_interpolation`, `teleport_duration` |
| 그리기 | `DisplayRenderer.submit`: 빌보드 방향 → `transformation` → `submitInner`. `text_display` 는 1블록 = 40px(배율 0.025) |

- `renderState()` 와 `calculateInterpolationProgress()` 가 public 이라 **믹스인 없이** 모양과 보간 값을 읽을 수 있다. 방향 계산(`calculateOrientation`)은 private 이지만 네 갈래짜리 짧은 식이라 옮겨 쓴다.
- 빈 `item_display` 는 `submitInner` 가 아무것도 내지 않는다. 모드가 없는 클라이언트에는 보이지 않는다.
- 모든 엔티티는 저장되는 `data` 태그(`CustomData`)를 가진다. `/summon` 과 `/data merge` 로 쓸 수 있지만 **클라이언트로 동기화되지 않는다**. 화면 정보는 우리가 보내야 한다.

### 게임의 GUI·월드 그리기

- `McGfx` 는 `GuiGraphicsExtractor` → `GuiRenderState` → `GuiRenderer` 로 그린다. `GuiRenderState` 와 `GuiRenderer` 를 따로 하나 더 만들 수 있다.
- `GuiRenderer.draw()` 의 출력 대상은 `gameRenderer.mainRenderTarget()`, 투영·가위(scissor)·아이템 크기는 `windowRenderState` 의 `width`·`height`·`guiScale` 이다. 이 넷을 표면 것으로 바꿔야 한다.
- 아이템 아틀라스는 GUI 배율에 묶여 있어 **배율이 바뀔 때마다 통째로 다시 만든다**(`getGuiScaleInvalidatingItemAtlasIfChanged`). 표면마다 배율이 다르면 매번 다시 만들게 된다.
- `GuiGraphicsExtractor` 의 가위 바탕은 생성자에서 읽는 `guiWidth()`·`guiHeight()`(창 크기)다. 창보다 큰 표면은 잘린다. 클래스가 final 이 아니라 하위 클래스로 고칠 수 있다.
- GUI 파이프라인으로 투명한 대상에 그린 결과는 알파가 **미리 곱해진** 색이다. 바닐라 PiP(`PictureInPictureRenderer`)도 미리 곱한 알파로 붙인다.
- 월드에는 `SubmitNodeCollector.submitCustomGeometry(poseStack, renderType, …)` 로 낸다. 반투명 사용자 도형은 **거리로 정렬되지 않는다**. `order(n)` 은 작은 수부터 그려지므로 이것으로 순서를 준다.
- "투명도 개선"(OIT)을 켜면 `OitPipelineSet` 이 없는 RenderType 은 `IllegalStateException` 을 던진다. **OIT 파이프라인을 꼭 함께 등록해야 한다.**
- 훅: Fabric `LevelExtractionEvents.END_EXTRACTION`·`LevelRenderEvents.COLLECT_SUBMITS`, NeoForge `ExtractLevelRenderStateEvent`·`SubmitCustomGeometryEvent`.

### 우리 코드

- `UiDocument.layout(w, h)`·`paint(gfx, mx, my)` 는 화면(Screen)과 무관하다. `HudManager` 가 이미 화면 없이 문서를 읽고, 그리고, 다시 읽고, 닫는다. 표시물의 본보기다.
- 그대로 쓰면 안 되는 곳:

| 곳 | 문제 | 처리 |
|---|---|---|
| `McGfx.blurBackground()` | 바닐라 흐림은 항상 주 화면에 걸린다 | 표면에서는 아무것도 하지 않는다 |
| `PackShaders` | 값 버퍼가 한 프레임에 한 번 올리는 전제다. 표면마다 고리(버퍼 3개)를 돌리면 아직 제출하지 않은 프레임의 펜스를 기다릴 수 있다 | F13a 에서는 표면의 팩 셰이더를 끄고, F13b 에서 표면용 값을 한 번에 모아 올린다 |
| `ShaderDraws` 의 마우스 | 화면이 열려 있으면 창의 마우스를 읽는다 | 표면에서는 항상 -1 |
| `MediaPlayer.noteDraw` | 해독 크기를 창 GUI 배율로 정한다 | 표면 배율을 넘긴다 |
| `RoundPipelines`·`FilterPipelines` | 새 조합은 프레임당 16개·8개까지다 | 한도에 걸린 프레임의 표면은 다음 프레임에 다시 그린다 |
| `ScriptBridge.Attached` | 스크립트 문서마다 스레드가 하나다 | 표면 공유와 개수 한도 |

## 설계안 비교

### 그리기: 화면 밖 텍스처와 월드 직접 그리기

| | 화면 밖 텍스처(추천) | 월드에 직접 |
|---|---|---|
| 그림 | 화면과 같다(둥근 모서리·필터·아이템·엔티티 미리보기까지) | GUI 전용 파이프라인을 월드용으로 모두 다시 만들어야 한다 |
| 자르기(스크롤·`overflow`) | 그대로 | 가위가 없다. 도형을 직접 잘라야 한다 |
| 겹침 순서 | 텍스처 안에서 끝난다 | 요소마다 깊이 싸움(z-fighting)이 난다 |
| 선명도 | 텍스처 해상도만큼. 아주 가까이서는 흐리다 | 항상 선명하다 |
| 비용 | 비디오 메모리와 다시 그리는 시간. 월드 쪽은 사각형 한 장 | 매 프레임 모든 요소 |
| 다시 그리는 횟수 | 줄일 수 있다 | 줄일 수 없다 |

### 서버 표시물: 새 엔티티와 운반체

| | E1 새 엔티티 `better_uiux:ui_display` | E2 바닐라 Display 를 운반체로(추천) |
|---|---|---|
| 소환 | `/summon better_uiux:ui_display … {ui:"server:shop"}` | `/serverui display spawn …`, 또는 `/summon item_display … {data:{better_uiux:{ui:"server:shop"}}}` |
| 모드 없는 클라이언트 | **Fabric: 레지스트리 동기화에서 접속이 끊긴다. NeoForge: 접속은 되지만, 근처에 있으면 모르는 엔티티 번호를 해석하지 못한다**(`byIdOrThrow`) | 접속되고, 아무것도 보이지 않는다 |
| 모양·보간·저장·추적·탑승·`/tp` | `Display` 를 상속해 얻는다 | 바닐라 것 그대로 |
| 동기화 | 엔티티 데이터에 화면 id 를 넣으면 저절로 | `better_uiux:sync` 로 따로 보낸다 |
| 모드를 뺀 뒤의 월드 | 엔티티가 사라진다 | 빈 `item_display` 로 남는다 |
| 데이터 팩·플러그인 | 새 엔티티를 알아야 한다 | 아는 엔티티와 명령을 그대로 쓴다 |

E1 이 명령은 더 깔끔하지만, 모드 없는 클라이언트가 접속하지 못하면 지금의 약속이 깨진다. E2 의 부담(동기화를 직접 함)은 이미 있는 채널로 풀린다.

## 구조

```
UiSurface   문서 하나 + 텍스처 하나.  키 = (화면 id, 폭, 높이, 여는 값). 배율은 모두 같다(D50)
   ▲ 여러 표시물이 공유
UiPlacement 어디에 어떻게: 고정 좌표 | 엔티티 따라가기 | 운반체(Display)
   ▲
DisplayManager  불러오기·다시 읽기·닫기, 보이는 것 고르기, 예산, 순서
```

- **공유**: 같은 화면을 스무 곳에 놓아도 문서·스크립트·텍스처는 하나이고 사각형만 스무 장이다. 입력을 받지 않으므로 상태가 갈릴 일이 없다.
  F13e 에서 누를 수 있는 표시물은 공유하지 않는다.
- **크기**: 문서는 GUI px 로 배치하고 `text_display` 처럼 40px = 1블록(160×90 이면 4×2.25블록). 더 키우거나 줄이는 것은 `transformation` 이 한다.
- **기준점**: 사각형의 아래 가운데(`text_display` 와 같게).

### 한 프레임

1. 추출 훅: 표시물마다 위치·방향·밝기를 구하고, 다른 차원·먼 거리·시야 밖을 뺀다. 남은 것을 먼 순서로 줄 세운다.
2. 제출 훅: 텍스처가 준비된 표시물마다 `order(n)` 으로 사각형을 낸다. 위치는 매 프레임 새 값이라 이동이 끊기지 않는다.
3. 게임이 월드와 GUI 를 그린다.
4. 주 GUI 를 그린 직후(`GameRenderer.render` 의 `guiRenderer.endFrame()` 바로 뒤): 이번에 보인 표면 가운데 차례가 된 것을 텍스처에 다시 그린다. 결과는 다음 프레임에 보인다.

내용은 한 프레임 늦지만 위치는 늦지 않는다. 주 GUI 가 다 끝난 뒤라 상태가 섞이지 않는다. 처음에는 `render` 의 맨 끝(`RenderFrames.endFrame()` 자리)으로 잡았지만,
거기서는 게임이 이미 `renderBuffers` 를 정리하고 GUI 용 라이트맵(`useUiLightmap`)을 끈 뒤라 아이템 그림이 달라질 수 있다. 그래서 두 로더 모두 `GameRenderer` 믹스인으로 이 자리에 건다.

## F13a 표면 렌더러 시제품

이 단계가 통과해야 다음으로 간다. 표시물 하나를 코드로 고정해 띄운다(공개 API 없음).

**만들 것**
- `SurfaceGraphics extends GuiGraphicsExtractor`: `guiWidth()`·`guiHeight()` 가 표면 크기를 돌려준다. 상위 생성자가 이 메서드를 부르므로, 크기 필드는 `super(...)` **앞에서** 채운다(Java 25 에서 가능).
- `SurfaceRenderer`: 표면 전용 `GuiRenderState` + `GuiRenderer` 하나. 모든 표면이 차례로 쓴다. 아틀라스를 다시 만들지 않게 **배율은 모든 표면이 같다**(D50).
  - 그리는 동안 `windowRenderState` 의 `width`·`height`·`guiScale` 을 표면 값으로 바꾸고 `finally` 에서 되돌린다.
  - `GuiRendererMixin`(두 로더)에 `mainRenderTarget()` 을 표면 대상으로 바꾸는 주입 하나. 표면을 그리는 중이 아니면 원래 값.
  - 표면을 모두 그린 뒤 이 `GuiRenderer` 의 `endFrame()` 을 부른다.
  - PiP(엔티티·3D 미리보기) 렌더러는 **새로 만들어 생성자에 직접 넘긴다**(바닐라 엔티티 것 + 우리 `McViewerPip`). Fabric API 는 등록된 PiP 를
    주 `GuiRenderer` 하나에만 넣어 주므로(`GameRendererMixin` → `fabric_onReady`) 두 번째 인스턴스에는 저절로 생기지 않는다.
    목록의 형도 로더마다 다르다(Fabric `List<PictureInPictureRenderer<?>>`, NeoForge `List<PictureInPictureRendererRegistration<?>>`). 그래서 만드는 함수는 로더가 넘긴다.
- `SurfaceTexture extends AbstractTexture`: 색 RGBA8 + 깊이 대상을 감싸 `TextureManager` 에 등록한다. 가장자리 고정, 축소는 선형.
- `McGfx` 에 표면 표시: 흐림 끔, 팩 셰이더 끔, 마우스 -1.
- 월드 파이프라인과 셰이더(`ui_display`): 위치·UV·밝기·색, 안개. 일반용과 **OIT 세트**를 함께 등록한다. OIT 함수가 곱하지 않은 색을 받으므로 셰이더 앞에서 색을 알파로 나눈다.
  깊이는 쓰고, 알파가 아주 낮은 점은 버린다. 바닐라 글자의 기준(0.1)은 옅은 그림자를 자르므로 더 낮은 값을 스크린샷으로 정한다.

**통과 기준**
- 글자·둥근 모서리·그림자·그라데이션·아이템·스크롤 자르기가 같은 문서를 화면에 띄운 것과 같다(색 차이는 밝기를 최대로 둔 상태에서 비교).
- Vulkan·OpenGL × 투명도 개선 켬·끔, 네 조합에서 오류가 없고 같은 그림이다.
- 표시물을 띄운 채 화면(Screen)·HUD·아이템 아이콘이 전과 같다. 특히 창 크기와 GUI 배율을 바꾼 뒤.
- 표면 10개를 매 프레임 다시 그릴 때 늘어난 프레임 시간을 재서 이 문서에 적는다. D51 의 숫자는 이 값으로 고친다.

**테스트**: GT `UiDisplay`(고정 카메라 스크린샷의 색 검사, 창보다 큰 표면, 자르기, 겹친 두 장의 순서, 물 앞뒤).

**실패하면**: 되지 않은 조합만 끄고 갈 수 있는지 먼저 본다. 표면 대상 바꾸기 자체가 안 되면, 바닐라 PiP 처럼 우리 그리기 패스를 직접 여는 방법을 이 문서에 새로 적고 다시 정한다.

### F13a 결과 (2026-12-25)

테스트: `UiDisplayClientGameTest`(Fabric), `NeoSmoke` 의 마지막 단계 `NeoDisplaySmoke`(NeoForge, 월드에서 네 칸의 색).

| 통과 기준 | 결과 |
|---|---|
| 같은 문서를 화면에 띄운 것과 같다 | 다른 점 0개(1920×1080 점, Vulkan·OpenGL). 창의 GUI 크기가 표면보다 작아도 같다. 플레이어 모델은 마우스와 시간에 따라 움직여 비교에서 뺐다 |
| 네 조합(백엔드 × 투명도 개선) | 자리·크기·불투명 색·반투명 50%·겹친 두 장의 앞뒤·뒷면 안 보임·앞의 색유리가 모두 기대와 같다 |
| 화면·HUD 가 전과 같다 | 표시물 두 개를 띄운 채 연 화면(배율 2·3, OpenGL 은 작은 창도)과 바닐라 HUD(단축바 아이템·체력·배고픔) 모두 다른 점 0개 |
| 시간 | 아래 표 |

320×180px 표면(배율 2)을 **매 프레임** 다시 그린 시간의 가운데 값. RTX 5060 Ti, 스레드 16개인 개발 PC 에서 쟀으므로 약한 PC 에서는 몇 배가 될 수 있다.
다시 재기: `UIUX_GT_COST=1 ./gradlew :fabric:runClientGameTest -PgameTests=UiDisplay -PgfxBackend=vulkan`.

| 백엔드 | 표면 | CPU | GPU |
|---|---|---|---|
| Vulkan | 1 | 0.48ms | 0.04ms |
| Vulkan | 10 | 1.02ms | 0.35ms |
| OpenGL | 1 | 0.56ms | 0.05ms |
| OpenGL | 10 | 2.35ms | 1.72ms |

- 표면이 하나라도 있으면 CPU 약 0.4ms 가 들고, 한 장마다 Vulkan 약 0.06ms, OpenGL 약 0.2ms 가 더 든다. 그래서 **한 프레임에 다시 그리는 표면은 8장까지**로 둔다(D51).
- 투명도 개선을 끄면 표시물의 반투명한 곳 뒤로 색유리·물이 비치지 않는다(하늘과 불투명한 것은 비친다). 게임이 글자와 사용자 도형을 반투명 지형보다 먼저 그리기 때문이고, `text_display` 와 같은 한계다.
- `PackShaders.beforeDraw()` 도 표면에서는 건너뛴다. 두 번째 `GuiRenderer` 가 이것을 부르면 시간 값의 고리가 한 프레임에 여러 칸 넘어간다.
- Vulkan 에서는 GameTest 가 **창 크기를 바꾸면** 게임이 `VK_ERROR_DEVICE_LOST` 로 끝난다. UI Display 와 무관하다: 이 작업이 없는 커밋(`0837b946`)에서 창 크기만 바꿔도 같다.
  그래서 창 크기를 바꾸는 검사는 OpenGL 에서만 하고, Vulkan 에서는 GUI 배율만 바꾼다. 사용자가 손으로 창을 바꿀 때도 그런지는 확인하지 않았다.
- 기존 테스트: 단위 테스트, GameTest 31개(WikiShots 제외, OpenGL), 관련 GameTest 10개(Vulkan), 두 로더의 서버 스모크, NeoForge 클라이언트 스모크(OpenGL)가 통과했다.
  NeoForge 의 Vulkan 은 돌리지 않았다.

## F13b 클라이언트 표시물

**쓰는 쪽(Java)**

```java
UiDisplay d = UiApi.displays().show(UiDisplaySpec.of("mymod:shop/sign")
        .size(160, 90)
        .at(level.dimension(), pos, yaw, pitch)     // 또는 .follow(entity, offset)
        .billboard(Display.BillboardConstraints.VERTICAL)
        .viewRange(48)
        .bind("price", () -> price));               // 이 표시물만의 값
d.move(pos2, yaw, pitch);
d.close();
```

- 초안의 `d.document().bind(...)` 대신 **`spec.bind(...)`** 를 쓴다. 같은 화면의 표시물은 문서를 공유하므로 문서에 직접 건 바인딩은 다른 표시물까지 바꾸고, 핫리로드로 문서가 바뀌면 사라진다.
  `bind` 가 하나라도 있는 표시물은 문서를 공유하지 않고, 다시 읽은 문서에도 바인딩을 다시 건다. 모든 표시물이 같은 값이면 지금처럼 `UiApi.onDocumentOpened`·데이터 소스를 쓴다.
- `params(Map)`(여는 값)은 공유 키에 들어간다: 값이 같은 것끼리만 공유한다. 문서에서는 `{params.키}`, 스크립트에서는 `uiux:screen` 의 `params` 로 읽는다.
- 월드 밖이나 렌더 스레드 밖에서 `show` 를 부르면 `IllegalStateException`. 화면을 읽지 못한 것은 예외가 아니라 오류 판이다.
- 따라가기: `follow(entity, offset)` 의 `offset` 은 월드 축 기준이고, 방향은 엔티티를 따라 돌지 않는다(`facing(yaw, pitch)` 와 빌보드로 정한다).

- 월드를 나가면 모두 닫힌다. 고정 좌표 표시물은 자기 차원에서만 보인다. 따라가던 엔티티가 없어지면 닫힌다.
- 서버가 보낸 팩은 이 API 로 열 수 없다(HUD 와 같은 규칙).

**만들 것**
- `DisplayManager`·`UiPlacement`·`UiSurface`. 읽기·다시 읽기(`UiFileWatcher`)·닫기는 `HudManager` 와 같은 차례(`fireOpened` → `layout` → `ScriptBridge.attach`, `fireClosed` → 미디어 해제 → `Attached.close()`). 겹치는 부분은 공통으로 뽑는다.
- 예산(core `DisplayBudget` 의 순수 함수로 두어 단위 시험한다)
  - 갱신 주기: 화면 높이에서 차지하는 비율로 정한다. 25% 이상이면 `maxFps`, 10% 이상이면 절반, 4% 이상이면 1/4, 그보다 작으면 1/8(적어도 초당 2번).
  - 한 프레임에 8장까지. 아직 그린 적이 없는 것을 가까운 순으로 먼저, 그다음 자기 주기에 비해 오래 밀린 것부터. 밀릴수록 앞으로 오므로 굶지 않는다.
  - 보이는 것이 `maxVisible` 을 넘으면 가까운 것만 남긴다. 차원·거리·시야(frustum) 밖과 뒷면은 처음부터 뺀다.
  - 텍스처: 가까운 표면부터 `maxTextureMB` 까지만 준다. 10초 동안 안 보인 표면의 텍스처는 놓고, 모자라면 안 보이는 것을 더 일찍 놓는다. 문서는 표시물이 닫힐 때까지 둔다.
  - 스크립트 문서가 `maxScripted` 를 넘으면 스크립트 없이 보이고, 자리가 나면 가까운 것부터 붙인다. 10초 넘게 안 보인 스크립트 문서는 보이는 것이 자리를 기다리면
    닫고 자리를 내준다(다시 보일 때 처음부터 다시 읽는다). 그래야 멀리 둔 표시물이 자리를 영영 차지하지 않는다.
- 팩 셰이더: 표면 전용 값 버퍼를 하나 더 두고 표면마다 그리기 직전에 `CommandEncoder.writeToBuffer` 로 쓴다. 이 쓰기는 그리기 명령과 같은 줄에 차례로 들어가므로(바닐라 전역 유니폼과 같은 방식)
  한꺼번에 모아 올리지 않아도 서로 덮어쓰지 않고, 주 GUI 의 버퍼는 건드리지 않는다. GPU 시간은 주 GUI 와 같은 칸에 더해 반복 상한 조절에 함께 쓴다. 표면에서는 마우스 값이 언제나 없음이다.
- 설정 `[displays]`: `enabled`, `maxVisible`, `maxTextureMB`, `maxFps`, `maxScripted`(D51), `scale`(D50, 1~4). 설정 화면에도 넣는다. 저장하거나 `/uiux packs reload` 하면 표시물이 문서를 다시 읽는다.
- 오류: 읽지 못한 화면은 같은 크기의 오류 판으로 보이고, 로그에는 같은 오류를 한 번만 남긴다. 다시 읽다 실패하면 HUD 처럼 이전 문서를 그대로 둔다.
  그리는 중의 예외는 `UiDocument.paint` 가 스스로 잡아 문서의 오류로 남기므로 다른 표면과 표면 렌더러에 번지지 않는다. 둘 다 `/uiux errors` 에 보인다.
- 영상·소리: 영상은 보이고 소리는 끈다(D54).

**테스트**
- core: 갱신 차례(가까운 것 먼저, 굶지 않음), 한도, 순서, 공유 키.
- GT: 엔티티 따라가기, 차원 이동·월드 나가기 뒤 남은 문서·텍스처·스레드 0, 다시 읽기, 같은 화면 여러 개일 때 문서 하나.

### F13b 결과 (2026-12-25)

코드: core `core/display/`(예산·공유 키), 백엔드 `mc26/display/`(`UiDisplays`·`UiDisplaySpec`·`UiDisplay` 가 공개 API, `DisplayManager`·`UiSurface` 는 안쪽), HUD 와 함께 쓰는 `mc26/DocumentFiles`.
F13a 의 `UiPlacement` 는 `UiDisplay` 로 바뀌어 없어졌다.

| 확인한 것 | 테스트 |
|---|---|
| 갱신 차례·한도·정렬·공유 키, 설정 숫자의 범위 | `DisplayBudgetTest`, `UiConfigTest` |
| 문서 공유, 표시물마다의 바인딩과 다시 읽기, 오류 판과 복구, 그리다 실패하는 문서가 번지지 않음 | `UiDisplayApiClientGameTest` |
| 엔티티 따라가기, 빌보드, 시야 밖, 10초 뒤 텍스처 놓기, 표시물 32개·텍스처 1MB 한도 | 〃 |
| 스크립트 8개 한도, 오래 안 보인 문서가 자리를 내주고 다시 보이면 되살아남 | 〃 |
| 소리 끔, 팩 셰이더, 설정으로 끄고 켜기, 다른 차원, 월드를 나간 뒤 남은 문서·텍스처·스레드 0 | 〃 |
| 설정 화면의 여섯 칸 | `ConfigScreenClientGameTest` |

320×180px 표면(배율 2)을 매 프레임 다시 그린 시간의 가운데 값(F13a 와 같은 PC). 한 프레임 상한인 8장에서 잰다. 실제로는 표면마다 초당 30번까지라 매 프레임 들지 않는다.

| 백엔드 | 표면 | CPU | GPU |
|---|---|---|---|
| Vulkan | 1 | 0.43ms | 0.05ms |
| Vulkan | 8 | 0.81ms | 0.41ms |
| OpenGL | 1 | 0.52ms | 0.05ms |
| OpenGL | 8 | 2.00ms | 1.37ms |

- 돌린 것: 단위 테스트, GameTest 31개(WikiShots 제외, OpenGL. `DedicatedServerClientGameTest` 는 임시 사본에 EULA 동의가 없어 건너뛰었는데 처음에 통과로 잘못 적었다. F13d 에서 돌려 통과했다), 관련 GameTest 6개(Vulkan), 두 로더의 서버 스모크, NeoForge 클라이언트 스모크(OpenGL). 마지막 실행은 모두 통과했다. NeoForge 의 Vulkan 은 돌리지 않았다.
- **가끔 실패한 시험이 둘 있고 원인을 모른다.** 둘 다 클라이언트를 세 개 동시에 돌릴 때 한 번씩 났고, 다시 돌리면 통과했다.
  - `UiDisplayClientGameTest`(Vulkan): 첫 표시물이 10초 동안 그려지지 않았다. 10번 중 1번. 오류 기록은 없었다. 다시 나면 카메라·문서·표면의 상태가 메시지에 남게 해 두었다.
  - `ContainerPlacementClientGameTest`(OpenGL): 서버가 상자에 넣은 다이아몬드가 클라이언트에 안 보였다. 4번 중 1번. 표시물을 쓰지 않는 시험이다.

## F13c 스크립트 모듈 `uiux:display`

**쓰는 쪽**

```js
const display = require('uiux:display');
const sign = display.show('./sign.uiml', {            // 팩 화면 id 또는 이 문서 기준 상대 경로
  x: 10.5, y: 65, z: -3.5, yaw: 180,                  // 또는 entity: player.info.uuid, offset: {y: 2.3}
  width: 160, height: 90, billboard: 'vertical', viewRange: 48, fullBright: false,
  params: {shop: 3},                                  // {params.shop}
  data: {price: 120}                                  // {price}, 그 문서의 document.data.price
});
sign.set('price', 130);                               // 또는 set({price: 130, stock: 2})
sign.move({x: 11.5, yaw: 90});                        // 안 적은 것은 그대로
sign.close();                                         // sign.closed, sign.screen
display.self;                                         // 이 문서가 표시물 안에 있을 때만(아니면 null)
```

- `show(화면, 옵션)`. 초안의 `show(spec)` 대신 `uiux:sound.play(id, 옵션)` 과 같은 모양으로 한다.
- 등급은 모듈이 READ, `show`·`move`·`set`·`close` 가 WRITE 다(`uiux:hud` 와 같은 방식). 초안은 모듈 전체를 WRITE 로 했는데, 그러면 서버 표시물 안의 스크립트가 `self` 도 읽지 못한다. 서버가 연 화면과 서버 표시물에서는 `show` 가 `SecurityError` 다.
- 이름 `uiux:world` 는 이미 있는 `uiux:worlds` 와 헷갈려 피한다.
- **자리**: `x`·`y`·`z` 를 모두 적거나 `entity`(UUID 또는 플레이어 이름) 하나를 적는다. 둘 다 있거나 둘 다 없으면 `TypeError`. 엔티티를 못 찾으면 닫힌 표시물이 되고 문서에 경고를 남긴다. `yaw` 를 안 적으면 놓을 때의 플레이어를 마주 본다(명령과 같다). 뒷면이 보이지 않으므로, 0 으로 두면 처음 쓰는 사람에게 아무것도 안 보일 수 있다.
- **`data`**: 그 표시물 문서의 `document.data` 로 들어간다. 모드가 준 바인딩(`player.health` 등)을 덮지 못하는 규칙이 그대로 적용된다. `data` 를 준 표시물은 문서를 나눠 쓰지 않는다. `data` 없이 놓은 것에 `set` 을 하면 함께 쓰는 다른 표시물까지 바뀌므로 `InvalidStateError` 로 알린다.
- **`self`**: `{screen, width, height, x, y, z, dimension, distance, visible, entity}`. 초안은 거리와 엔티티 이름을 여는 값으로 주려 했지만, 여는 값이 다르면 문서를 나눠 쓰지 못하고 거리는 계속 바뀐다. 그래서 물을 때 답한다. 한 문서를 여러 표시물이 쓰면 가장 가까운 것이다. `entity` 는 따라가는 엔티티의 `{uuid, name, type}` 이고, 서버 표시물이면 null 이다(운반체라 뜻이 없다).
- 닫힌 뒤의 `move`·`set`·`close` 는 아무 일도 하지 않는다. 따라가던 엔티티가 사라지는 때를 스크립트가 미리 알 수 없기 때문이다. 확인은 `closed` 로 한다.

**수명과 한도**
- 띄운 문서가 닫히면(화면을 닫음, HUD 를 다시 읽음, 핫리로드) 그 문서가 띄운 표시물도 닫힌다. 월드를 나가도 닫힌다. HUD 문서는 월드를 오가도 남으므로, 다시 들어온 뒤에는 `closed` 를 보고 다시 놓는다.
- 스크립트가 문장 수 한도를 넘어 다시 만들어지면 모듈 연결은 남지만 스크립트의 변수(표시물)는 사라지고, 맨 위의 코드만 또 돈다(`onInit` 은 다시 돌지 않는다). 그대로 두면 맨 위에서 놓은 것은 두 벌이 되고 `onInit` 에서 놓은 것은 아무도 못 치운다. 그래서 새 컨텍스트가 모듈을 처음 불러올 때 앞의 것을 치운다. 계속 떠 있어야 하는 것은 맨 위에서 건 `setInterval` 로 확인해 놓게 안내한다(월드를 오가는 HUD 와 같은 방법).
- 문서 하나가 64개까지(`QuotaExceededError`). 표시물 안의 문서에서는 `show` 를 쓸 수 없다(`InvalidStateError`): 표시물이 자기 화면을 다시 띄우면 끝없이 늘고, 문서를 나눠 쓰는 경우에는 서로를 붙잡아 닫히지 않는다.
- `show`·`move`·`set`·`close` 는 잘못된 값만 그 자리에서 알리고, 게임을 만지는 일은 렌더 스레드에 차례로 넘긴 뒤 기다리지 않는다. 부를 때마다 기다리면 한 프레임에 하나꼴이라, 60fps 에서 스무 개쯤 놓으면 스크립트 시간 한도(300ms)에 걸린다. 기다리는 것은 `self` 뿐이다.
- 문서는 놓는 자리에서 읽지 않고 서버 표시물처럼 한 틱에 하나씩 읽는다. 스크립트가 한꺼번에 많이 놓아도 게임이 멈추지 않는다.

**만들 것**
- core `display/DisplayOptions`: 옵션 객체를 읽고 검사한다(게임 없이 단위 테스트).
- 백엔드 `script/module/DisplayModule`, `display/ScriptDisplays`(문서 하나가 띄운 것들), 타입 선언 `display.d.ts`, 데모 팩의 display 페이지.
- 스크립트 런타임 애드온은 바뀌지 않는다: 내장 모듈은 본 모드에 있고 애드온은 `require` 를 이어 줄 뿐이다. 그래서 초안과 달리 버전(`script_version`)을 올리지 않는다.

**테스트**
- core: 옵션의 기본값, 잘못된 값, 자리와 엔티티의 조합.
- GT: 화면·HUD 문서에서 놓기, 상대 경로, `data`·`params`, `move`·`set`·`close`·`closed`, 엔티티 따라가기, 문서를 닫으면 함께 닫힘, 다시 시작한 스크립트, 64개 한도, 표시물 안에서 거부, `self`, 서버 표시물에서 `show` 거부, 핫리로드 뒤 `data` 유지.
- 데모 페이지의 모든 버튼(`ApiDemoClientGameTest`).

### F13c 결과 (2026-12-25)

코드: core `display/DisplayOptions`, 백엔드 `script/module/DisplayModule`·`display/ScriptDisplays`, `DisplayManager.self`, `ScriptBridge.locationOf`(상대 경로), 타입 `types/modules/display.d.ts`, 데모 팩의 `display.uiml`·`sign.uiml`. `script-graal` 은 바꾸지 않았다. 안내는 [script-modules.md](script-modules.md) 와 위키의 `uiux:display` 절에 있다.

| 확인한 것 | 테스트 |
|---|---|
| 기본값, 자리와 엔티티의 조합, 잘못된 값, 스크립트의 정수 | `DisplayOptionsTest` |
| 상대 경로(팩, 낱개 화면), `params`·`data`, `set`·`move`·`close`·`closed`, 방향을 안 적었을 때 | `DisplayModuleClientGameTest` |
| 문서나 설정을 다시 읽어도 `data` 가 이어짐, 놓은 화면의 팩을 고치면 닫힘 | 〃 |
| 플레이어(이름·UUID)와 갑옷 거치대 따라가기, 없는 엔티티, 엔티티가 없어짐 | 〃 |
| 화면을 닫으면 함께 닫힘(놓자마자 닫아도), 64개를 한 번에 놓기, 65번째 거절 | 〃 |
| 표시물 안의 `self`, 그 안에서 `show` 거절 | 〃 |
| 문장 수 한도로 다시 만들어진 스크립트가 두 벌을 놓지 않음 | 〃 |
| HUD 문서가 월드를 나갔다 들어온 뒤 다시 놓음 | 〃 |
| 서버 표시물의 스크립트: `self` 는 읽고 `show` 는 `SecurityError` | `ServerDisplayClientGameTest`(싱글플레이) |
| 데모 페이지의 버튼, 놓인 화면이 월드에 그려짐 | `ApiDemoClientGameTest` |

만들면서 알게 된 것:
- 스크립트가 다시 만들어질 때 맨 위의 코드만 또 돌고 `onInit` 은 돌지 않는다. 처음에 반대로 적었다가 고쳤다.
- 핫리로드는 팩 폴더 전체를 본다. 놓이는 화면이 같은 팩에 있으면 그것을 고칠 때 놓은 화면도 다시 읽히고, 표시물은 닫혔다가 스크립트가 다시 놓는다.

돌린 것(모두 이 PC, NVIDIA):
- 단위 테스트, GameTest 34개(WikiShots 제외, OpenGL), 표시물·데모·설정 화면·전용 서버 GameTest 7개(Vulkan), 두 로더의 서버 스모크, NeoForge 클라이언트 스모크(OpenGL, 스크립트로 놓는 단계를 더함). 마지막 실행은 모두 통과했다. 타입 선언은 VS Code 에 든 TypeScript 로 맞는 예와 틀린 예를 검사했다.
- **`UiDisplayApiClientGameTest` 가 Vulkan 에서 4번 중 1번 실패했다**(클라이언트 셋을 동시에 돌릴 때). 표시물 안의 스크립트가 맨 위에서 `uiux:screen` 을 읽다가 게임 스레드를 250ms 기다리고 `TimeoutError` 로 끝났다. 같은 때 내장 서버도 2.4초 멈췄으므로 게임 전체가 잠깐 멈춘 것으로 보인다. 모든 모듈에 있는 상한이고 이번에 바뀐 곳이 아니지만, 그렇게 끝난 스크립트는 저절로 다시 시작하지 않는다. `self` 도 같은 상한을 받으므로 안내와 데모에서는 타이머 안에서 읽는다.

확인하지 않은 것: 여러 플레이어가 있는 서버에서 다른 플레이어를 이름으로 따라가기, `dimension` 으로 다른 차원에 놓기(다른 차원에서 안 보이고 돌아오면 보이는 것은 F13b 에서 확인했다), NeoForge 의 Vulkan, 다른 그래픽 카드. 한국어 위키도 옮겼다(로컬 LLM 초벌을 다듬음, 2026-12-25).

## F13d 서버 표시물

**쓰는 쪽**

```
/serverui display spawn <화면id> [<폭> <높이> [<위치> [<회전>]]]
/serverui display set <엔티티들> <화면id> [<폭> <높이>]
/serverui display clear <엔티티들>
/summon item_display ~ ~2 ~ {billboard:"vertical",data:{better_uiux:{ui:"server:shop",width:160,height:90,params:{who:"Alex"}}}}
```

- `Display` 이면 종류를 가리지 않는다. `block_display` 에 붙이면 블록과 UI 가 함께 보인다. 명령은 빈 `item_display` 를 만든다.
- 명령의 `<화면id>` 는 바닐라의 id 인자를 쓴다. 초안의 글자 인자로는 `:` 와 `/` 를 따옴표 없이 받지 못하고, 인자 종류를 새로 등록하면 모드 없는 클라이언트가 접속하지 못한다.
  이름공간을 안 적은 `shop` 은 낱개 화면이다(바닐라가 붙이는 `minecraft:` 를 뗀다). id 인자는 소문자만 받으므로, 대문자가 든 id 는 `/summon` 이나 `/data merge` 로 쓴다.
- 크기를 안 적으면 160×90. 위치를 안 적으면 명령을 친 자리, 회전을 안 적으면 명령을 친 엔티티를 마주 본다(콘솔이면 0).
- `set` 은 여는 값(`params`)을 그대로 두고, 크기를 안 적으면 지금 크기를 둔다. `clear` 는 UI 만 떼고 엔티티는 남긴다(다 없애려면 `/kill`). 명령의 답에 그렇게 적는다.
- 모드 코드: `ServerSync.setDisplay(entity, DisplayContent.of("server:shop").size(160, 90).params(...))`·`clearDisplay(entity)`·`display(entity)`. 결국 `data` 태그를 쓰므로 저장된다.
- 값은 지금의 `ServerSync.set`(플레이어마다)과 `{server.키}` 를 그대로 쓴다. 표시물마다 다른 값은 `params` 로 준다. `params` 를 바꾸면 문서를 새로 읽으므로, 자주 바뀌는 값에는 `{server.키}` 를 쓴다.
- `params` 의 값은 글자, 숫자, `true`/`false`(NBT 의 `1b`·`0b`)만. 목록과 묶음은 오류로 알린다.

**만들 것**
- 메시지 `DisplaySet(엔티티 번호, 화면 id, 폭, 높이, params)`·`DisplayClear(엔티티 번호)`(서버 → 클라이언트). 모르는 메시지 종류는 `SyncCodec` 이 거부하므로 프로토콜을 3 으로 올린다(D52).
- 서버는 추적 이벤트(Fabric `EntityTrackingEvents`, NeoForge `PlayerEvent.StartTracking`·`StopTracking`)로 "누가 어떤 Display 를 보고 있는가"를 적어 둔다. 보낼 때는 셋이다.
  1. 플레이어가 추적하기 시작할 때.
  2. `setDisplay` 와 명령이 바꿨을 때 바로.
  3. 1초에 한 번: `/data merge` 는 알림이 없으므로, 누군가 보고 있는 Display 의 태그를 견준다(`CustomData` 는 바뀌면 객체가 새로 생기므로 참조만 비교한다). 이때 한도 때문에 못 보낸 것도 다시 보낸다.
- 세션(`ServerSyncCore.ServerSession`)이 그 플레이어에게 보일 표시물을 들고 있다. 인사 전에 정해진 것은 인사가 끝날 때 한꺼번에 보낸다(`{server.키}` 와 같은 방식). 내용이 같으면 다시 보내지 않는다.
- 순서: 두 로더 모두 추적 이벤트가 엔티티 패킷을 보낸 **뒤**에 온다(`ServerEntity.addPairing` 의 끝). 그래도 엔티티를 못 찾은 정보는 5초까지 들고 있는다.
- 클라이언트: 엔티티가 없어지거나 접속이 끊기면 버린다. 자리·방향·모양·밝기·보이는 거리는 매 프레임 엔티티에서 읽는다(`renderState()`, `calculateInterpolationProgress()`, `shouldRenderAtSqrDistance()`). 엔티티의 `width`·`height` 는 쓰지 않는다: 우리가 사각형의 네 모서리로 직접 컬링한다.
- 문서는 **보일 때** 한 틱에 하나씩 읽는다. 한꺼번에 많은 표시물을 만나도 게임이 멈추지 않는다. 번들을 받는 중이면 다 받은 뒤 읽고, `/serverui reload` 로 번들이 바뀌면 다시 읽는다.
- 내용이 바뀌면 새 문서가 그려질 때까지 옛 그림을 둔다(깜빡이지 않게).
- 화면을 찾지 못하거나 읽지 못하면 F13b 와 같은 오류 판을 보인다.
- `UiApi.displays().all()`·`closeAll()` 에는 서버 표시물이 들어가지 않는다. 서버가 정하는 것이라 클라이언트의 모드가 닫지 못한다.

**보안**
- 표시물 문서는 서버 UI 로 다룬다(`markServerUi`, 읽기 전용, 접속 중에만). 같은 화면이라도 클라이언트의 모드가 놓은 것과 문서를 나누지 않는다(`SurfaceKey` 에 넣는다). 스크립트는 서버 스크립트를 허용했을 때만 돈다.
- 서버가 접속만으로 HUD 를 띄우지 못한다는 규칙은 그대로다. 표시물은 월드 안에만 그려지고 HUD 위로 올라오지 않는다. 플레이어에 붙은 운반체로 시야를 가리는 것은 F13b 의 한도와 최소 거리로 막는다: 카메라에서 **사각형까지** 0.5블록 안이면 그리지 않는다.
- 끝남을 증명하지 못한 서버 셰이더의 동의 창은 표시물 때문에는 띄우지 않는다. 걷다가 갑자기 창이 열리면 안 되기 때문이다. 이미 허용한 서버의 것만 그리고, 묻는 것은 지금처럼 서버가 화면을 열 때 한다.
- `SyncLimits`: 폭·높이 16~1024, 메시지 하나 8KB, 한 플레이어에게 512개, 초당 200개(처음에 512개까지 한꺼번에). 서버가 이 한도를 지켜 보내고, 못 보낸 것은 다음 번에 다시 보낸다.
  클라이언트는 512개를 넘는 것과 초당 한도(서버의 두 배)를 넘는 것을 버린다. 형식이 틀린 메시지는 지금처럼 서버 기능을 끈다.
- 클라이언트는 `[displays] server = false` 로 서버 표시물만 끌 수 있다. 설정 화면에도 넣는다.
- 명령 권한은 `better_uiux:serverui` 를 쓴다.

**테스트**
- core: 코덱 왕복, 잘못된 크기·긴 id 거부, 한도와 다시 보내기, 인사 전에 정한 것, 프로토콜이 다를 때 꺼짐, 사각형까지의 거리.
- GT 전용 서버: `/summon` 으로 만든 표시물이 보임, 자리·`transformation`·빌보드, 멀어졌다 돌아옴, `/data merge` 뒤 바뀜, `{server.키}`·`{params.키}`, `/serverui reload`, 명령 셋, 서버 기능이 꺼진 연결에는 보내지 않음.
- GT 싱글플레이: 월드를 다시 열어도 남아 있음.
- `runServerSmoke` 두 로더(명령으로 놓기), NeoForge 클라이언트 스모크(추적 이벤트가 이어져 월드에 보임).

### F13d 결과 (2026-12-25)

코드: core `core/sync/`(`DisplayContent` 가 공개 형식, `DisplaySet`·`DisplayClear`, 세션의 표시물 목록, `ServerScreens`), `core/display/DisplayGeometry`, 백엔드 `mc26/sync/`(`ServerSync.setDisplay`·`clearDisplay`·`display` 가 공개 API, `DisplayCarriers` 는 안쪽), `mc26/display/CarriedDisplays`(클라이언트). 프로토콜은 3 이다.

| 확인한 것 | 테스트 |
|---|---|
| 메시지 왕복, 위조·잘못된 값 거부, 512개·초당 200개 한도와 다시 보내기, 인사 전에 정한 것, 서버 기능이 없는 연결에는 보내지 않음 | `DisplaySyncTest` |
| 화면 id 목록, 사각형까지의 거리 | `ServerScreensTest`, `DisplayGeometryTest` |
| `/summon`·`/data merge`·명령 셋·`setDisplay`, 잘못된 태그, `{params.키}`·`{server.키}` | `ServerDisplayClientGameTest`(전용 서버) |
| `transformation`, 회전, 빌보드, `view_range`, 0.5블록 안에서 숨김, 멀어졌다 돌아옴, 다른 차원에 다녀옴 | 〃 |
| `/serverui reload`, `[displays] server` 끄고 켜기, 허용 전에는 스크립트와 증명 못 한 셰이더가 돌지 않고 동의 창도 뜨지 않음, 접속을 끊은 뒤 남은 문서·텍스처 0 | 〃 |
| 월드를 다시 열어도 남아 있음 | 〃(싱글플레이) |
| 두 로더의 전용 서버에서 명령, NeoForge 의 추적 이벤트로 월드에 보임 | `runServerSmoke`, `NeoDisplaySmoke` |

만들면서 알게 된 것:
- 값이 모두 기본인 `item_display` 는 바닐라가 클라이언트에 보낼 것이 없어 `renderState()` 가 계속 null 이다. 처음 2틱이 지나도 null 이면 기본 모양으로 그린다.
- 접속 종료 이벤트는 네트워크 스레드에서 오기도 한다. 텍스처는 렌더 스레드에서만 닫으므로, 그때는 다음 틱이 치운다. 서버 쪽 추적 목록도 같은 까닭으로 1초마다의 검사에서 치운다.
- 청크를 다시 읽으면 엔티티 번호가 바뀐다. 번호로 기억하는 것은 추적이 이어지는 동안만 쓴다.

돌린 것(모두 이 PC, NVIDIA):
- 단위 테스트, GameTest 33개(WikiShots 제외, OpenGL), 표시물·설정 화면·전용 서버 GameTest 5개(Vulkan), 두 로더의 서버 스모크, NeoForge 클라이언트 스모크(OpenGL). 마지막 실행은 모두 통과했다.
- **가끔 실패한 시험이 하나 더 있고 원인을 모른다.** `ScriptDomClientGameTest`(OpenGL)에서 체크박스가 세 번 눌러도 켜지지 않았다. 클라이언트 셋을 동시에 돌릴 때 7번 중 1번이고, 같은 순서로 다시 돌리면 통과했다. 표시물을 쓰지 않는 시험이다. 다시 나면 화면·마우스·스크립트의 상태가 메시지에 남는다.
- NeoForge 클라이언트 스모크가 한 번 실패했다. 다른 클라이언트가 떠서 포커스를 잃자 일시정지 화면이 표시물을 가린 것이다. 스모크 동안 포커스 일시정지를 끄게 고쳤다. 이 작업은 실패해도 Gradle 종료 코드가 0 이라 `[SMOKE] PASS` 를 봐야 한다.

확인하지 않은 것: 모드 없는 클라이언트로 실제 접속, 여러 명이 함께 볼 때, 게임 안에서 표시물 수백 개를 한꺼번에 만났을 때의 시간, NeoForge 의 Vulkan, 다른 그래픽 카드.

## F13e 조준점으로 누르기(선택)

바닐라 Display 는 입력을 받지 않으므로 기본은 꺼짐이고, 표시물마다 `interactive` 로 켠다.

- 카메라 광선과 사각형의 교점을 문서 좌표로 바꾼다(core 의 순수 함수). 블록이나 엔티티가 더 가까이 있으면 무시한다. 닿는 거리는 플레이어의 엔티티 상호작용 거리.
- 닿아 있는 동안 호버를 넘기고, 왼쪽·오른쪽 단추를 문서로 보내며 게임의 공격·사용은 막는다. 글자 입력과 끌기는 하지 않는다.
- 서버 동작: 지금은 열린 화면의 동작만 받는다(`openUis`). 표시물용 메시지에 엔티티 번호를 넣고, 서버가 그 플레이어의 추적 여부·거리·그 엔티티의 화면 id 를 다시 확인한다.

## 위험

| 위험 | 크기 | 대비 |
|---|---|---|
| 두 번째 `GuiRenderer` 가 주 GUI 상태를 더럽힌다 | 큼 | F13a 통과 기준에 넣고, 바꾼 값은 `finally` 로 되돌린다 |
| 다른 모드가 등록한 PiP 는 표면에 나오지 않는다 | 작음 | 바닐라와 우리 것만 넘긴다. Known-Limitations 에 적는다 |
| 멀리서 글자가 지글거린다(밉맵 없음) | 중간 | 선형 축소로 시작하고, 부족하면 멀 때 배율 1 로 한 번 더 줄인 텍스처를 쓴다 |
| 비디오 메모리: 320×180px·배율 2 가 약 1.8MB, 1024×1024px·배율 2 가 32MB(색 + 깊이) | 중간 | `maxTextureMB`, 안 보이면 놓기, 공유 |
| 셰이더 모드(Iris 등)가 사용자 파이프라인을 다르게 다룬다 | 중간 | 손 시험 뒤 Known-Limitations 에 적는다 |
| 물 같은 반투명 지형과의 앞뒤(투명도 개선을 끈 경우) | 작음 | `text_display` 와 같은 한계로 둔다 |
| 마인크래프트 갱신 때 깨지기 쉬운 내부 클래스를 더 쓴다 | 중간 | 닿는 곳을 `SurfaceRenderer` 와 믹스인 하나로 모은다 |

## 확인할 것

줄을 그은 것은 F13a·F13b 에서 끝났다. 나머지는 소스로 짐작한 것이다.

- ~~두 번째 `GuiRenderer` 를 같은 프레임에 여러 번 `render()` 해도 되는지.~~ 된다(표면 10개, Vulkan·OpenGL).
- ~~`StagedVertexBuffer` 가 `endFrame` 마다 남는 버퍼를 닫아서 생기는 재할당 비용.~~ 따로 재지 않았다. [F13a 결과](#f13a-결과-2026-12-25)의 시간에 들어 있다.
- ~~`MappableRingBuffer` 를 한 프레임에 세 번 넘게 돌리면 멈추는지.~~ 확인할 필요가 없어졌다. 표면은 고리를 쓰지 않고 자기 버퍼에 `writeToBuffer` 로 쓴다(F13b).
- 모드 없는 NeoForge 쪽 클라이언트가 모르는 엔티티 번호를 받았을 때의 실제 동작. D47 을 E1 로 정할 때만 필요하다.

## 정할 것

| 번호 | 질문 | 추천 |
|---|---|---|
| D47 | 서버 표시물을 무엇으로 두나 | **정함(추천대로)**: **바닐라 Display 를 운반체로(E2)**. 새 엔티티(E1)는 모드 없는 클라이언트의 접속을 막는다 |
| D48 | 그리는 방법 | **정함(추천대로)**: **화면 밖 텍스처**. 화면과 같은 그림이 나오고 월드 쪽 비용이 작다 |
| D49 | 이름 | **정함(추천대로)**: **UI Display**(Java `UiDisplay`, 모듈 `uiux:display`, 명령 `/serverui display`, 태그 `data.better_uiux`) |
| D50 | 텍스처 배율(1 GUI px 의 텍스처 점 수) | **정함(추천대로)**: **모두 2, 설정으로 1~4**. 표시물마다 다르게 두면 아이템 아틀라스를 매번 다시 만든다 |
| D51 | 기본 한도 | **정함(추천대로)**: **보이는 것 32, 텍스처 128MB, 갱신 초당 30번(먼 것은 더 적게), 스크립트 문서 8**. F13a 에서 재고 **한 프레임에 다시 그리는 표면 8장**을 더했다 |
| D52 | 프로토콜 | **정함(추천대로)**: **3 으로 올린다**(지금 규칙 그대로: 다르면 서버 기능이 꺼진다). 클라이언트와 서버를 함께 올려야 한다는 것을 변경 기록에 적는다 |
| D53 | 뒷면 | **정함(추천대로)**: **보이지 않게**(`text_display` 와 같게). 필요하면 나중에 `back="mirror"` |
| D54 | 표시물의 소리 | **정함(추천대로)**: **끔**. 거리에 따라 작아지는 소리는 따로 다룬다 |
| D55 | 누르기(F13e)를 이번에 넣나 | **정함(추천대로)**: **뒤로**. F13d 까지 내고 반응을 본 뒤 정한다 |
| D56 | 릴리스 | **정함(추천대로)**: **F13a~F13d 를 묶어 다음 베타**. F13b 까지만으로도 낼 수 있다 |

## 진행

- [x] F13a  - [x] F13b  - [x] F13c  - [x] F13d  - [ ] F13e

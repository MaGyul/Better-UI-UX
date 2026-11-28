# `<mc-viewer>` — 가상 마인크래프트 월드 뷰어 계획

> 이 문서가 기준 계획이다. 구현 중 설계가 바뀌면 코드보다 먼저 이 문서를 고친다. 진행 상황은 맨 아래 체크리스트에 기록한다.

## 배경
uiml에서 스크립트(.uijs)로 가상 마인크래프트 월드(블록·엔티티·틱)를 만들고 Create의 Ponder처럼 보여주는 요소를 추가한다.
확정된 결정:

- 렌더링: **가상 Level + 바닐라 렌더러** (블록 엔티티·엔티티 모델·모드 렌더러까지 실제로 동작)
- 범위: **틱 시뮬레이션까지 전부** (위험이 커서 내부는 단계로 나눠 진행)
- 월드는 **Java가 단독 소유**하고 JS는 핸들로 원격 조작만 한다 (JS에 그림자 상태 없음)
- 스크립트는 **전용 스레드**에서 실행, 렌더 스레드 전용 작업은 렌더 스레드로 넘긴다
- 스크립트 실행 한도는 **상향**한다 (워치독 상한은 유지)

시작 시점의 코드베이스: 3D/블록/엔티티/오프스크린 렌더 없음(`docs/widgets.md`의 "아직 없는 것"), 스크립트는 JSON 연산 큐(`ui.*`), 스크립트 틱 훅 없음.

## 스크립트 API (목표 형태)
```js
let world = mcv.createWorld(x, y, z);              // 비어 있는(void) 월드. 저장하지 않는다
world.setBlock(x, y, z, "minecraft:oak_stairs[facing=east]", nbt); // 블록 상태는 문자열, 블록 엔티티 NBT는 별도 인자
let block = world.getBlock(x, y, z);
let entity = world.spawnEntity(x, y, z, "minecraft:cow");
entity.setPosition(~) / entity.customName = ~      // 엔티티에서 바로(메서드·필드 모두), 화이트리스트만. 소환 때 NBT: spawnEntity(x,y,z,type,nbt)
let camera = world.getCamera();
camera.setYaw(~); camera.setPitch(~); camera.setPosition(~);   // (원안의 setPotition 은 setPosition)
world.attach('#view');                             // id 가 view 인 <mc-viewer> 에 연결(뷰어마다 카메라가 따로: getCamera('#view'))
world.setViewArea(~);                              // 영역 안의 블록·엔티티만 렌더
world.setTickRate(~);
```
추가: `fill`, `setBlocks`, `loadStructure`(일괄 API), `camera.setProjection`(ortho/perspective), `world.raycast`, `onBlockClick/onBlockHover`, `camera.project(x,y,z)`(Ponder식 말풍선 오버레이), 마우스 궤도·줌.

## 설계 원칙
- `UiDocument`는 final이라 `MCViewerDocument` 타입은 만들지 않는다. **`<mc-viewer>` = `UiWidget`** + 순수 Java **월드 모델**.
- 월드는 저장·서버 동기화(`sync/`) 대상에서 제외(일시적 상태).
- 모듈 경계 유지: `core`(MC 의존 없음)에 월드 모델·스크립트 명령·테스트, `backend-mc26`에 렌더/Level.

## 스레드 모델
- **스크립트 전용 스레드**(단일 스레드 실행기)에서 GraalJS 실행. Graal `Context`는 이 스레드에 고정. 기존 백그라운드 워밍업(`ScriptBridge`)을 이어받는다. 이벤트·`onTick` 호출은 이 큐로 들어가 순서 보장.
- **`McvWorld`(순수 Java, core)**: 스크립트 스레드가 쓰고(틱 중의 유체·엔티티는 렌더 스레드가 진행) `getBlock` 등 읽기는 즉시 반환. 변경은 **리비전 번호**(`blockRevision`)로 알린다(처음 설계의 저널은 아무도 비우지 않아 제거함, 아래 "성능" 참고).
- **렌더(클라이언트) 스레드**: 리비전이 바뀌면 그릴 목록을 다시 만들고, 엔티티·블록 엔티티는 매 프레임 데이터 모델과 맞춘다(바닐라 객체는 이 스레드 전용). 렌더 스레드는 스크립트 스레드를 **절대 대기하지 않는다**. 스크립트 스레드가 렌더 결과가 꼭 필요하면(드문 엔티티 메서드 반환값) 타임아웃 대기, 그 외는 fire-and-forget.
- **UI 연산**(`ui.setAttr` 등)은 렌더 스레드에서 적용: 스크립트 결과를 큐로 넘겨 다음 프레임에 적용. `ScriptBridge`/`ScriptHost.call`을 비동기화하고 호출 순서 테스트를 추가.
- **워치독**: 한도 초과 시 Graal `Context.close(cancelIfExecuting)`로 스크립트만 중단(게임은 멈추지 않음) + 콘솔 경고.
- **`onTick`**: 월드 tickRate에 맞춰 스크립트 큐에 게시, 스크립트가 못 따라가면 밀린 틱은 병합/드롭.

## 스크립트 경계 변경
- `ScriptRuntime`에 **동기 호스트 콜백 1개**(`host(json) -> json`)를 추가한다. 문자열만 오가고 Java 클래스는 노출하지 않으며, 기존 `ui.*` 연산 큐는 그대로 둔다. 샌드박스(클래스 접근 금지)는 유지.
- Graal에서는 `ProxyExecutable` 하나를 전역으로 바인딩한다(`HostAccess.NONE` 유지).
- BOOTSTRAP의 `mcv` 전역: `createWorld`는 월드 핸들 ID를 돌려주고, `world`/`entity`/`camera`는 ID를 들고 호스트 콜백을 호출하는 JS Proxy.
- 호스트 쪽 `McvHost`(core): 핸들 테이블, 명령 디스패치, 호출당 비용 카운트, 월드 크기/블록 수/엔티티 수 상한.
- `ScriptEscapeAttemptsTest`에 탈출 시도 케이스를 추가해 검증한다.

## 실행 한도
- 현재 호출당 300ms / 50만 구문(`GraalScriptRuntime.java` 상수, `ScriptHost.MAX_OPS` 등)을 mc-viewer 사용 시 완화한다.
- 기본값 예: 1500ms / 500만 구문. `config.toml [scripting]`에 `maxCallMillis`, `maxStatements`, `maxHostCalls`로 노출.
- 전용 스레드라 프레임 멈춤은 없지만 하드 상한(워치독)은 유지한다. 큰 월드는 `fill`/`setBlocks`/`loadStructure`(Java 측 일괄 처리)로 유도한다.
- 월드 크기·엔티티 수·호스트 호출 수 상한은 별도로 유지한다.

## 구현 단계
1. **월드 모델 + 스크립트 API (core)**: `core/.../mcv/`의 `McvBlock`, `McvWorld`, `McvEntity`, `McvCamera`, `McvHost`. 블록은 `"id[state=..]"` 문자열 + 선택적 `nbt`. 단위 테스트.
2. **스크립트 경계**: `ScriptRuntime` 호스트 콜백, `GraalScriptRuntime`의 `mcv` 전역, 한도 상향·설정, 전용 스레드·워치독, `onTick` 메시지, `ScriptHost` 비동기화.
3. **위젯 골격 (backend-mc26)**: `McViewerWidget implements UiWidget`, `UiApi.init`에서 `UiWidgets.register("mc-viewer", …)`. 오프스크린 렌더 타깃 → `DynamicTexture` → `drawTexture` (`ExternalVideos`의 선례).
4. **가상 Level + 블록 렌더 (스파이크 먼저)**: 클라이언트 전용 가상 `Level`, viewArea 안의 블록만 렌더, 조명, 등각/원근 카메라, 마우스 궤도·줌. 26.3 내부 API 의존이 크므로 작은 프로토타입으로 실현성부터 확인.
5. **엔티티**: 가상 Level에 엔티티 생성, `EntityRenderDispatcher`로 렌더, 필드/메서드는 화이트리스트 API로만 노출.
6. **틱 시뮬레이션**: `setTickRate`에 따라 Level 틱(블록 엔티티·엔티티·애니메이션). 위젯이 안 보이면 정지, 위젯당 틱 예산 상한.
7. **상호작용**: `raycast`, `onBlockClick/onBlockHover`, `camera.project`.
8. **에디터·문서·데모**: `EditorController.PALETTE_TAGS`·`EditorOps`·`PropertyModel` 등록, `docs/widgets.md`·`docs/scripting.md` 갱신, 데모 `mc-viewer.uiml/.uijs`(사진 같은 플랫폼 장면).

## 위험
- 26.3 내부 렌더/Level API 의존 → 4단계 스파이크에서 먼저 검증.
- 동기 호스트 콜백은 "JSON 전용" 경계를 한 지점 넓히므로 탈출 테스트 필수.
- 엔티티 메서드는 화이트리스트만, 월드 크기·엔티티 수·연산 수 상한 필수.

## 검증
- `./gradlew :core:test`, `:script-graal:test`: 월드 모델·명령 검증·골든(위젯은 DrawList 기록).
- 4~6단계: `fabric/src/gametest`의 클라이언트 GameTest로 렌더 결과/크래시 확인.
- 인게임 `/uiux open mc-viewer`로 데모 육안 확인.

## 진행 상황
- [x] 1단계: `McvBlock`, `McvCamera`, `McvEntity`, `McvWorld`, `McvHost` + `McvHostTest` (통과)
  - 빌드 메모: 이 PC에서 `gradle.properties`의 JDK 경로가 깨져 있으면 `-Dorg.gradle.java.home="C:/Program Files/Java/jdk-25.0.5.0.3"` 로 실행
- [x] 2단계: 스크립트 경계 (`McvScriptTest`, `ScriptHostThreadingTest` 통과, `:fabric:compileJava` 확인)
  - `ScriptRuntime.setHostCallback`, Graal `mcv` 전역(`__host`는 전역에서 삭제, JSON 원본 함수를 잡아 위조 방지), `beginCall` 예산 리셋
  - `GraalScriptRuntime(long statements, long millis)` 생성자, `ScriptBridge`가 `<mc-viewer>` 문서에만 5,000,000 문장 / 1,500ms 적용
  - `ScriptHost.setThreading(script, main)`: 스크립트는 전용 스레드, 문서 변경은 `mc.execute`로 렌더 스레드. `tick(n)`은 바쁘면 드롭, `onTick(tick)` 메시지
  - 남은 것(후속): `config.toml [scripting]`의 `maxCallMillis/maxStatements/maxHostCalls` 노출, `UiScreen.tick()`에서 `Attached.tick` 호출(6단계 틱 시뮬레이션과 함께), 스크립트 문서 전체가 비동기 적용(한 프레임 지연)이 되어 기존 데모 인게임 확인 필요
- [x] 3단계: 위젯 골격 + 렌더 경로 (`McViewerClientGameTest`: 실제 클라이언트에서 스크린샷 픽셀로 확인, 등각 시점 육안 확인)
  - **렌더 방식 확정: 바닐라 GUI Picture-in-Picture**(`PictureInPictureRenderer`, 엔티티/책/배너를 GUI에 그리는 것과 같은 경로). 오프스크린 텍스처·깊이·라이팅은 마인크래프트가 맡고 `renderToTexture`에서 `SubmitNodeCollector`로 블록 모델(`submitBlockModel`)을 제출한다. 직접 RenderTarget을 만들 필요가 없다.
  - 로더별 등록: Fabric `PictureInPictureRendererRegistry.register`, NeoForge `RegisterPictureInPictureRenderersEvent`(각 진입점에 한 줄)
  - `McViewerWidget`(입력: 드래그 회전·휠 줌), `McViewerRenderState`, `McViewerPip`, `McViewerRegistry`(문서 → `McvHost`), `McGfx.addPictureInPicture`(비공개 필드 `guiRenderState`를 이름으로 읽음: 공개 메서드가 없음)
  - ~~한계/계획 변경: PiP 투영은 정사영 고정이라 원근은 이 경로에서 불가.~~ (원근은 아래 "원근 투영" 항목에서 해결됨) 등각(ortho)만 지원(Ponder 방식). 원근이 필요하면 별도 렌더 타깃 경로가 필요하다(후속, 우선순위 낮음).
  - 알려진 미구현: 바이옴 틴트(잔디 색), 반투명 정렬, 숨은 면 컬링(사방이 솔리드로 막힌 블록만 건너뜀), 블록 엔티티/엔티티 렌더(5단계)
  - 데모: `/uiux open mc-viewer`(config.toml `[scripting] enabled = true` 필요), 게임 테스트 `McViewerClientGameTest`
- [x] 4단계: 블록 렌더(스파이크 결과: **가상 Level 없이 PiP + 블록 모델 제출로 충분**). 숨은 블록 건너뛰기, 잔디/잎 기본 틴트, 반투명 시트 선택까지.
  - 미구현: 블록 엔티티(상자 등은 아직 안 그려짐), 바이옴별 틴트, 반투명 블록 간 정렬, 면 단위 컬링
- [x] 5단계: 엔티티 (`McViewerEntities`, 게임 테스트로 소/돼지 렌더 확인)
  - 데이터 모델과 매 프레임 동기화(저널 불필요). 엔티티는 실제 월드에 추가하지 않고 만들기만 한다.
  - (이 제약은 아래 "가상 레벨" 항목에서 해결됨) ~~엔티티를 만들려면 `ClientLevel`이 필요해서 타이틀 화면에서는 안 그려진다.~~ 가상 `Level` 구현은 데이터팩 레지스트리(소 변종 등) 때문에 비용이 커서 보류.
  - 허용 필드: `customName`, `customNameVisible`, `invisible`; 메서드: `setPosition`, `setRotation`, `remove`
  - 알려진 문제: 엔티티 조명이 블록용 라이팅을 공유해 다소 어둡다(PiP 한 번에 라이팅 하나만 설정 가능)
- [x] 6단계: 틱 시뮬레이션 (`McvWorldTickTest`, 게임 테스트로 위젯→스크립트 `onTick`→문서 갱신 전체 경로 확인: 80틱 대기 후 레이블 78)
  - `McvWorld.advance(nowNanos, maxTicks)`: 위젯이 그려질 때 렌더 스레드가 시계를 돌린다. 위젯이 안 보이면 멈추고, 1초 넘게 안 불렸으면 따라잡지 않고, 한 프레임 최대 5틱. `setTickRate(0)`은 정지(0~100 tps, 기본 20).
  - 한 월드를 위젯 여러 개가 그려도 시간 기준이라 중복 진행되지 않는다.
  - 스크립트: `onTick(tick, worldId)`. 스크립트가 바쁘면 그 틱은 버려진다(쌓이지 않음).
  - 엔티티: `tickCount`와 틱 사이 보간(`partialTick`)으로 `ageInTicks` 애니메이션이 부드럽게 흐른다.
  - **범위 제한: 바닐라 `tick()`(물리/AI/블록 틱)은 돌리지 않는다.** 가상 월드는 데이터 모델이라 시뮬레이션은 core 가 직접 구현한 것만 있다(유체 흐름, 물리·AI, 레드스톤, 블록 틱 — 아래 각 항목, 모두 옵트인). 그 밖의 움직임은 스크립트가 `onTick`에서 직접 지시한다.
  - 버그 수정: `McvBlock` 상태 맵이 `Map.copyOf`로 순서를 잃어 문자열이 비결정적이던 문제
- [x] 7단계: 상호작용 (`McvViewTest` + 게임 테스트: 스크립트가 `project`로 알려 준 좌표를 실제로 클릭 → 맞는 블록, 호버 해제까지)
  - 변환 수식은 core `McvView`(렌더러와 같은 식)에 있고, 위젯이 그릴 때마다 월드에 마지막 뷰포트(사각형·배율)를 기록한다. 아직 그려진 적이 없으면 `project`/`raycast`는 null.
  - 스크립트: `world.project(x,y,z)` → `{x, y, depth}`(GUI 좌표, uiml 요소의 x/y와 같은 좌표계), `world.raycast(screenX, screenY)` → `{x,y,z,face,block,id}` 또는 null
  - 이벤트(전역 함수가 있을 때만): `onBlockHover(e)`(마우스 아래 블록이 바뀔 때, 없으면 `e.block == null`), `onBlockClick(e)`(드래그 없이 눌렀다 뗐을 때). `e = {world, x, y, z, face, block, id, button}`
  - 맞히기는 블록 칸 전체를 기준으로 한다(계단·판자도 한 칸). 엔티티는 아직 맞히지 않는다(후속).
  - 클릭과 드래그 구분: 4px 이상 움직이면 드래그(카메라 회전)로 보고 클릭 이벤트는 보내지 않는다.
- [x] 8단계: 에디터·문서·데모
  - 에디터: 팔레트("기타" 탭, 라벨 "월드뷰"), 기본 스니펫, 속성 패널(`world` 번호), 태그 색. 에디터 안에서는 스크립트가 실행되지 않아 빈 상자로 보인다.
  - 설정: `config.toml [scripting] maxCallMillis / maxStatements / maxHostCalls`(범위 밖 값은 한계로 보정) — 2단계에서 미룬 항목 완료
  - 문서: `docs/widgets.md`(태그 표), `docs/scripting.md`(mc-viewer 섹션: API·이벤트·제약)
  - 데모 `mc-viewer.uiml/.uijs`: 체커 바닥, 둘레를 도는 돼지(`onTick`), 호버 표시, 좌클릭 블록 놓기/우클릭 부수기. 게임 테스트가 경고 없이 열리고 그려지는지 확인

## 후속 완료: `loadStructure`
- core `McvNbt`(NBT 읽기 + SNBT 쓰기, 크기/깊이/요소 상한), `McvStructure`(size/palette(s)/blocks 파싱, 월드 밖이면 아무것도 놓지 않고 거부), `McvHost` 명령 `loadStructure`(이름 검증, 파일 조회는 `StructureLoader` 로 분리해 core 는 IO 없음)
- 백엔드: `ScriptBridge.readStructure` — `config/better-uiux/structures/<이름>.nbt` 먼저, 없으면 `assets/better_uiux/structures/`
- 테스트: `McvStructureTest`(gzip/비압축, 오프셋, 월드 밖 거부, 깨진 파일/폭탄, 호스트 이름 검증, SNBT), `McvScriptTest`(JS API·오류), 게임 테스트(기본 데모가 `demo_house.nbt` 를 불러와 그려짐)
- 제약: 회전/반전 없음, 구조물 엔티티 무시

## 후속 완료: 블록 엔티티 렌더
- `McViewerBlockEntities`: `EntityBlock.newBlockEntity` 로 만들어 두고(블록 상태+NBT 가 바뀌면 재생성, 지워진 블록은 정리) `BlockEntityRenderDispatcher.tryExtractRenderState`/`submit` 으로 그린다. 거리 컬링은 `prepare(블록 중심)` 으로 무력화. 블록 NBT(SNBT)는 `loadWithComponents` 로 불러 준다.
- (월드 접속 제약은 "가상 레벨"에서 해결됨) 게임 테스트: 상자/엔더상자/셜커/침대/표지판 장면이 바닥만 있는 장면과 확연히 달라짐을 확인, 스크린샷 육안 확인

## 후속 완료: 엔티티 맞히기 + 엔티티 NBT
- 맞히기: `McvEntity.setBounds` 를 백엔드가 진짜 엔티티 크기로 채우면(= 실제로 그려진 엔티티) core `McvView.raycast` 가 충돌 상자(슬랩 교차)로 맞히고 블록과 거리(`t`)를 비교해 가까운 쪽을 고른다. `Hit` 에 `entity`·`t` 추가, 결과에 `kind`(block/entity). 위젯은 `onEntityHover/onEntityClick` 을 보낸다.
- NBT: `entity.mergeNbt(snbt)`(검증 후 큐, 최대 16개) → 렌더 스레드 `McViewerEntities.applyNbt` 가 현재 NBT 저장 → 병합 → `load` → 다시 저장해 스냅샷, `entity.getNbt()` 가 스냅샷을 읽는다. 매 프레임 동기화는 스크립트가 값을 준 필드(customName/invisible 등)만 적용해 NBT 로 바꾼 값을 덮어쓰지 않는다.
- 테스트: `McvViewTest`(엔티티 크기를 알기 전엔 안 맞음, 가까운 쪽 선택, 보기 영역), `McvHostTest`(NBT 검증/한도), 게임 테스트(소 호버·클릭 이벤트, 병합한 NBT 가 `getNbt` 에 보이고 새끼 소로 화면이 바뀜 — 스크린샷 확인)
- 알려진 제약: `Invisible` 은 이 버전에서 공통 NBT 키가 아니다(종류별 키만 유효), 이름표는 뷰어에서 안정적으로 안 보인다

## 후속 변경: 엔티티 API 단순화 + 소환 시 NBT
- 스크립트의 엔티티는 `entity.methods.X()` / `entity.fields.X` 가 아니라 **`entity.X`** 로 바로 쓴다(JS `Proxy`: 메서드 이름이면 함수, 아니면 필드 읽기/쓰기, `x y z`/`yaw pitch` 대입은 `setPosition`/`setRotation` 으로 변환). `methods`/`fields` 는 제거했다.
- `world.spawnEntity(x, y, z, type, nbt)` — `nbt`(SNBT 글자)는 소환과 함께 첫 병합 요청으로 걸린다. 올바르지 않으면 엔티티를 만들지 않고 거부한다.

## 후속 완료: 이름표 + 조명 선택
- 이름표: 바닐라는 `EntityRenderDispatcher.camera`(실제 플레이어 카메라)와의 거리로 표시 여부를 정해서 가상 좌표의 엔티티는 숨겨졌다. 렌더 상태의 `nameTag`/`nameTagAttachment` 를 직접 채우고, 카메라 방향은 `Ry(-yaw)·Rx(pitch)·Ry(π)` 로 줘야 글자가 똑바로 선다(뷰어 변환 = Z 180° 뒤집기 + 카메라 회전, 바깥에 z 를 뒤집는 배율이 있음 → 곱이 X 180° 가 되어야 함).
- 조명: 측정(밝기, 돼지/소/바닥/빨간 블록): ITEMS_3D 141/70/159/36, ENTITY_IN_UI 126/76/162/25, ITEMS_FLAT 154/87/163/45. 소가 어두운 건 대부분 소 텍스처 자체. 한 렌더에 조명 하나만 가능하므로 기본(3d)은 유지하고 `light="3d|flat|entity"` 속성으로 고르게 했다(에디터 속성 패널에도 있음).
- 테스트: 게임 테스트가 이름 유무 장면의 픽셀 차이(작은 글자 상자만큼), `light="flat"` 장면의 픽셀 차이를 확인.

## 후속 변경: 뷰어 id 연결 + 뷰어별 카메라(완전안)
- 월드와 뷰어의 연결을 숫자 번호(`world="1"` 속성) 대신 **요소 id**로 한다: `world.attach('#id')`, `mcv.createWorld(x,y,z,'#id')`, `world.detach('#id')`. 속성 `world` 는 제거했다.
- **카메라·뷰포트·보이는 월드는 뷰어(`McvViewer`)가 가진다**(월드의 `camera()` 는 뷰어가 붙기 전 설정을 담는 기본값, 뷰어가 월드를 처음 보여 줄 때 이어받음). `McvView.project/raycast` 는 `(world, viewer, …)` 를 받는다.
- 호스트(`McvHost`): 뷰어 맵·연결 맵(만든/연결한 순서), `resolveWorld(id)`(연결 > 연결이 하나도 없으면 첫 월드 > 없음), `primaryViewer(world)`, 선택자를 생략하면 대표 뷰어. 스크립트의 `getCamera/project/raycast` 는 선택자 인자를 받는다.
- 위젯: id 로 뷰어를 찾고(id 없으면 위젯마다 따로), 이벤트에 `viewer` id 를 싣고, 연결 안 된 뷰어는 문서 경고(attach 가 있는 문서에서만, 같은 경고는 한 번).
- 테스트: `McvViewTest`(뷰어 두 개의 투영/맞히기 독립, 카메라 이어받기), `McvHostTest`(연결 규칙, 카메라 명령 대상, project 조건), 게임 테스트(한 월드를 뷰어 a·b 가 다른 카메라로 그림: 픽셀 차이 7012, 각 뷰어 좌표 클릭 → 이벤트에 그 id, 연결 안 된 뷰어 경고)

## 후속 완료: 블록 엔티티 동작
- core: `McvWorld.blockEvent/blockEventsAt`(블록마다 최근 32개, 순번 `seq`, 블록이 바뀌면 기록 삭제), 명령 `blockEvent`, JS `world.blockEvent(x,y,z,id,param)`, `world.setOpen(x,y,z,open)`
- 백엔드: `McViewerBlockEntities` 가 (1) 안 보낸 이벤트를 순서대로 `triggerEvent`, (2) 월드 틱이 흐른 만큼(프레임당 최대 5) 클라이언트 틱(`ChestBlockEntity.lidAnimateTick` 등), (3) 추출할 때 `partialTick` 로 보간한다. 렌더러 인스턴스가 여럿이어도 같은 상태가 되도록 이벤트는 "상태 기록"으로 두고 블록 엔티티가 재생한다.
- **허용 목록**(상자/함정 상자/엔더상자/마법 부여대)만: 일반 틱/이벤트는 가상 좌표에서 진짜 `ClientLevel` 의 이웃 갱신·충돌 검사를 부를 수 있어 위험하다(셜커 상자의 `updateAnimation` 등).
- 테스트: `McvHostTest`(기록·순서·상한·삭제), `McvScriptTest`(API), 게임 테스트(상자·엔더상자 뚜껑이 열려 화면이 달라짐: 픽셀 차이 1669, 스크린샷 확인)

## 후속 완료: 타이틀 화면 엔티티(가상 레벨)
- `McViewerFakeLevel extends Level`: 모든 칸이 공기인 청크(`EmptyLevelChunk`), 빈 엔티티 조회, 소리/폭발/블록 갱신 무시, 레시피·시계·환경 속성은 호출되면 예외(엔티티 생성/렌더 경로에서는 안 불림). `ClientLevel` 생성자 대신 추상 `Level` 을 직접 구현해 연결(`ClientPacketListener`)이 필요 없다.
- `McViewerFakeWorld`: 접속 중이면 `mc.level`, 아니면 가상 레벨. 레지스트리는 바닐라 `WorldLoader` 가 하는 것과 같은 순서(태그 읽기 → `RegistryDataLoader.load(WORLD_REGISTRIES)`)로 **바닐라 데이터팩에서 백그라운드 1회** 로드(~0.2s). 태그 `apply()` 는 진짜 정적 레지스트리를 건드리므로 일부러 안 부른다. 가상 `Level` 은 만든 스레드를 자기 스레드로 기억하므로 로드 스레드가 아니라 렌더 스레드에서 만든다.
- 엔티티/블록 엔티티 캐시는 레벨이 바뀌면(진짜 ↔ 가상) 비운다.
- 게임 테스트: 월드를 닫아 타이틀 화면으로 간 뒤 돼지(분홍 픽셀 0 → 279)·소(데이터팩 변종)·상자가 그려짐, 스크린샷 확인. 로그 `virtual level registries loaded in 181 ms`
- 알려진 한계: 가상 레벨에는 `RecipeAccess`/`ClockManager`/`EnvironmentAttributeSystem` 가 없어 이를 요구하는 엔티티/블록 엔티티는 만들지 못하고 경고 후 건너뛴다(바닐라 몹 대부분은 문제없음). 진짜 월드에서는 영향 없음.

## 후속 완료: 셜커 상자·종 (블록 엔티티 동작 일반화)
- 가상 레벨(격리)이 생겨서 "허용 목록" 제한을 없앴다. 이제 **모든 블록 엔티티**에 대해 `EntityBlock.getTicker`(클라이언트 틱)와 `triggerEvent` 를 **가상 레벨에서만** 그대로 돌린다(진짜 레벨로 물러난 폴백에서는 안 돌림). 틱/이벤트가 예외를 던지면 그 블록 엔티티만 경고 후 동작 중지.
- 엔티티·블록 엔티티는 접속 중에도 항상 가상 레벨에서 만든다(준비 전 ~0.2s 동안은 건너뜀). 가상 레벨의 게임 시간은 월드 틱에 맞춘다(`McViewerFakeLevel.setTime`).
- 스크립트: `world.setOpen`(상자류·셜커 상자), `world.ringBell(x,y,z,dir)`(종), `world.blockEvent`
- 테스트: 게임 테스트(셜커 상자 열림 diff 1228, 종 흔들림 diff 44 + 스크린샷 확인, 기존 렌더 결과는 숫자까지 동일), `McvScriptTest`(ringBell 방향/오류)
- (소리 한계는 아래 "블록 엔티티 소리 + 월드 의존 블록 엔티티"에서 해결됨)

## 후속 완료: 원근 투영
- 기본 클래스의 투영은 정사영(pixel) 고정이지만, **`renderToTexture` 안에서 `RenderSystem.setProjectionMatrix` 를 다시 부르면** 이후 렌더 패스(`renderAllFeatures`)가 그 투영을 쓴다. 기본 클래스가 준 PoseStack(정사영용 픽셀 변환)은 버리고 새 PoseStack 에 `lookAt` 뷰를 넣는다.
- core `McvView`: `eye`(1인칭이면 지정 위치, 궤도면 중심을 감싸는 구가 들어오는 거리 `radius / sin(atan(tan(fov/2)·min(1, 가로세로비))) / zoom`), 기저 `basis`(오른쪽=−X″, 위=Y″, 앞=Z″: 정사영과 같은 회전), `project`/`ray` 의 원근 분기. 카메라 뒤는 `null`.
- **조명 뒤집힘**: 바닐라 조명 방향(`ITEMS_3D` 등)은 GUI 의 y-아래 뷰 공간 기준이라 y-위 `lookAt` 을 그대로 쓰면 윗면이 어둡고 옆면이 밝았다. 정사영 경로처럼 PoseStack 에 Z 180° 를 넣고 투영 행렬에 같은 회전을 곱해(`ProjectionMatrixBuffer.getBuffer(Matrix4f)`) 화면은 그대로 두고 조명만 바로잡았다. 이름표 방향은 `lookAt` 회전의 역(Z 보정은 투영이 상쇄).
- 테스트: `McvViewTest`(원근 궤도 중심, 가까울수록 크게, 왕복 투영/레이캐스트, 1인칭 위치, 줌=거리, 엔티티 맞히기), 게임 테스트(큐브: `project` 좌표 = 화면 빨간 픽셀 무게중심 (480,270)=(480,270); **중심에서 벗어난 돼지**: (437,259) vs (436,254) → 좌우/상하 반전 없음; project 좌표 클릭 → 그 블록, 스크린샷 확인)
- 알려진 한계: 원근에서 큰 월드는 먼 블록이 작게 보이는 것 외에 별도 LOD/컬링이 없다(시야각 밖 컬링 없음)

## 후속 완료: 바이옴 틴트
- core `McvWorld`: 월드 기본 바이옴 + 영역(`BiomeBox`, 최대 64개, 나중 것이 이김, 불변 목록을 통째로 교체), `setBiome/fillBiome/biomeAt/hasBiomes`, 호스트 명령 `setBiome/fillBiome/getBiome`, JS `world.setBiome/fillBiome/getBiome`. 바이옴을 하나도 정하지 않으면 렌더러는 이전과 똑같이 기본 색(계산 없음).
- 백엔드: `McViewerTintGetter`(최소 `BlockAndTintGetter`: 위치의 바이옴으로 `ColorResolver` 호출, 나머지는 빈 값)를 프레임마다 만들고, 틴트 블록은 바닐라 `BlockTintSource.colorInWorld(state, getter, pos)` 로 위치별 틴트를 계산한다(늪/어두운 숲의 잔디 색 변형, 모드 틴트 포함). 바이옴 홀더는 가상 레벨의 레지스트리에서 조회·캐시(레지스트리가 바뀌면 재생성). 알 수 없는 id 는 한 번 경고.
- 테스트: `McvHostTest`(전체/영역/겹침/해제/검증/상한), 게임 테스트(같은 잔디 바닥: 기본 vs 사막 vs 사막|정글 영역 — 색 차이 측정 + 스크린샷 확인)
- 알려진 한계: 이웃 바이옴 블렌딩 없음(경계가 또렷)

## 조사 완료: 반투명 블록 정렬 (코드 변경 없음, 회귀 테스트만 추가)
- 가설: 블록을 해시맵 순서로 제출하므로 반투명 블록(색유리 등)이 거리와 무관한 순서로 섞일 것이다.
- 실험: 빨간 유리(앞)와 파란 유리(뒤)를 겹쳐 놓고 양쪽 방향에서 비교(뒤에는 불투명 흰 벽: 처음엔 배경이 하늘이라 유리 중앙이 거의 투명해 측정이 틀렸다). **"먼 것부터" 정렬, 정렬 없음, "가까운 것부터"(일부러 거꾸로) 세 가지가 모두 완전히 같은 픽셀 결과**(r−b: 빨강이 앞 +4.0, 파랑이 앞 −15.0; 정사영·원근 동일)였다.
- 결론: **제출 순서와 무관하게 바닐라 렌더러가 반투명 지오메트리를 거리순으로 처리**한다. 그래서 만들었던 정렬 코드는 되돌렸다(효과 없는 코드는 두지 않는다).
- 남긴 것: 게임 테스트 `glass r-b`(빨강이 앞인 뷰가 파랑이 앞인 뷰보다 6 이상 더 붉어야 함, 정사영·원근) — 나중에 렌더 경로가 바뀌어 순서가 깨지면 잡아낸다.
- 확인하지 않은 것: 한 블록 안의 앞면/뒷면 순서, 3겹 이상의 복잡한 겹침(렌더러가 같은 방식으로 처리할 것으로 보이지만 따로 검증하지 않았다).

## 후속 완료: 블록 엔티티 소리 + 월드 의존 블록 엔티티
- **소리**: 바닐라에서 종/상자 소리는 서버가 따로 재생해서 클라이언트의 블록 이벤트(애니메이션)만으로는 안 난다. 그래서 `McViewerBlockEntities.eventSound` 가 이벤트(id 1)에 맞는 소리(상자/엔더상자/셜커 상자 열기·닫기 vol 0.5·pitch 0.9~1.0, 종 vol 2.0)를 낸다. 가상 레벨의 `playSeededSound`/`playLocalSound` 도 `McViewerSounds` 로 이어 틱 중 소리(비콘 등)가 난다.
- `McViewerSounds`: 위치 없는(relative, 감쇠 없음) `SoundSource.BLOCKS` 소리. `recent()`/`clearRecent()` 는 소리를 직접 못 듣는 테스트용 기록.
- **한 번만**: `McvWorld.BlockEvent` 를 record → 클래스로 바꿔 `claimSound()`(AtomicBoolean + 2초 넘은 것은 거부)를 둠. 렌더러 인스턴스가 여럿이어도, 블록 엔티티가 다시 만들어져 이벤트를 다시 받아도 소리는 한 번. 월드별 `world.setMuted(bool)`.
- **월드 의존**: `McViewerFakeLevel.bind(world)` — `getBlockState/getFluidState/getHeight`(기둥의 가장 높은 블록 + 1)를 뷰어 월드로 답하고 `hasNearbyAlivePlayer` 는 true(스포너 몹 표시/회전). 비콘은 이를 읽어 `levels`(피라미드)와 빔 구간을 정한다. 틱마다 게임 시간을 하나씩 올려(`setTime`) "80틱마다" 하는 동작(비콘 피라미드 재계산)이 건너뛰어지지 않게 함.
- **버그 수정(원인 규명)**: 비콘 빔이 안 나오던 진짜 원인은 `tryExtractRenderState` 의 마지막 인자가 "오프스크린 패스"라 렌더러의 `shouldRenderOffScreen()` 과 같을 때만 상태를 돌려주기 때문이었다(비콘처럼 오프스크린 렌더러는 `true` 로 따로 불러야 함). 일반 → 오프스크린 순으로 두 번 시도하도록 수정. (처음엔 월드 블록 미연결 탓으로 의심해 `bind` 를 먼저 넣었는데, 둘 다 필요했다: 비콘은 피라미드를 읽어야 `levels > 0`.)
- 점검한 블록 엔티티(경고/예외 없이 그려짐, 스크린샷 확인): 비콘, 스포너, 엔드 포탈, 엔드 게이트웨이(+빔), 전도체, 책장(책), 양조대, 모닥불, 주크박스, 장식 항아리, 해골/크리퍼 머리, 배너, 시련 스포너, 금고, 마법 부여대.
- 테스트(게임 테스트): 소리 4종이 각각 정확히 1번, 음소거 시 0번 / 비콘 피라미드 있음 vs 없음(차이 3035픽셀) / 스포너 몹 있음 vs 없음(확대한 장면, 차이 65픽셀) / `McvHostTest`(claimSound 한 번, setMuted)
- 알려진 한계: 점검 목록 밖의 블록 엔티티(모드 것 포함)는 개별 확인 안 함(예외를 던지면 그 블록만 경고 후 동작 중지)

## 유체(물·용암) 렌더링 (완료)
- `FluidRenderer.tesselate` 를 `submitCustomGeometry` 안에서 호출. 콜백 정점은 변환되지 않아 `McViewerFullBrightConsumer` 가 포즈(위치·법선)를 적용하고 조명을 최대로 고정한다(가상 월드엔 조명 엔진이 없어 안 그러면 새까맣다).
- 틴트 getter 가 뷰어 월드로 `getBlockState/getFluidState` 에 답하고, 바이옴이 없으면 평원의 물색을 쓴다. `RenderShape.INVISIBLE` 블록(물 등)은 모델 부위를 건너뛴다(누락 모델 큐브 방지).
- 물은 반투명 레이어, 용암은 불투명 레이어. 흐름 시뮬레이션은 없다.
- 테스트: 물 웅덩이 파란 픽셀 0 → 3080, 용암 주황 픽셀 0 → ~900 (게임 테스트).
- 알려진 한계: 전도체는 물·틀을 읽어 활성 상태로 틱이 돌지만 화면에서 몇 픽셀 크기라 자동 단언은 못 했다(스크린샷 conduit-active/inactive 로 육안 확인용).

## 엔티티 이동 모션 (완료, 엔티티 동작 1단계)
- 코어: `McvEntity.tick()` 이 월드 시계(`McvWorld.advance`)의 틱마다 이동 계획(`moveTo`/`walkTo`)과 속도(`setVelocity`)를 진행한다. 진행 방향으로 몸을 돌리고(틱당 최대 40°, `faceMovement=false` 로 끔), 직전 틱 값을 남겨 렌더가 `entityPartial()`(시계가 멈추면 1)로 위치·회전·머리를 보간한다.
- 머리: `lookAt` 은 머리 yaw/pitch 만 바꾼다(`setRotation` 하면 머리가 다시 몸을 따른다).
- 백엔드: `McViewerEntities` 가 보간한 값을 진짜 엔티티에 넣고, 지난 틱 이동 속도로 `walkAnimation.update` 를 월드 틱마다 돌려 걷는 애니메이션이 나온다.
- 2단계(물리)와 3단계(길찾기·AI)는 아래. 팔 휘두르기(`swing`)는 바닐라가 엔티티 틱에서 진행시키는 상태라 이번에 넣지 않았다.
- 테스트: `McvEntityMotionTest`(8개), `McvScriptTest`, 게임 테스트(걸어간 소 vs 선 소, 차이 516픽셀).

## 엔티티 물리 (완료, 엔티티 동작 2단계)
- 옵트인 `entity.physics = true`. `McvPhysics`(core)가 바닐라 `Entity.move` 와 같은 순서(세로 → 가로)로 축마다 충돌 상자를 잘라 내고, 땅에서 가로로 막히면 0.6 까지 계단을 오른다. 중력은 바닐라 식 `(vy - 0.08) * 0.98`.
- 충돌 모양은 `McvCollisionShapes`(core 인터페이스)로 주입한다: 백엔드 `McViewerCollision` 이 `BlockState.getCollisionShape`(빈 블록 getter, 상태별 캐시)를 넣고, 없으면(코어 단독) 공기가 아닌 블록은 꽉 찬 큐브.
- `moveTo/walkTo` 는 물리 중에는 가로(x,z)만 쓰고 높이는 중력·충돌이 정한다. `jump()`, `onGround` 추가. 월드 아래 y=-64 에 바닥을 둔다.
- 한계: 엔티티끼리 충돌, 넉백, 블록 안에 소환됐을 때 밀어내기 없음(부력·헤엄은 아래 "유체 흐름 + 부력"에서 추가).
- 테스트: `McvEntityMotionTest` 물리 5개(낙하·벽·슬랩 오르기 vs 1칸 벽·점프·물리 끔), 스크립트 테스트, 게임 테스트(착지한 소 vs 공중의 소, 차이 614픽셀).

## 엔티티 길찾기·AI (완료, 엔티티 동작 3단계)
- **조사 결과: 바닐라 AI 는 쓸 수 없다.** `Mob.serverAiStep()` 이 `customServerAiStep((ServerLevel) level())` 로 강제 형변환하고, `LivingEntity.aiStep` 은 `!level.isClientSide()` 일 때만 AI 를 돌리며, Goal 다수가 `ServerLevel` 을 인자로 받는다. `ServerLevel` 은 `MinecraftServer`(청크 맵·스레드·저장소)가 있어야 만들 수 있어 가상 레벨로 흉내 낼 수 없다. → **core 에 자체 구현**(`McvAi`)으로 범위를 정했다.
- `McvAi.find`: 블록 격자 A*. 설 수 있는 칸(아래가 꽉 찬 블록 또는 반블록 위, 머리 위 비어 있음), 한 칸 뛰어오르기(1.2), 세 칸 내려가기, 대각선은 평지에서 모서리를 끼지 않을 때만. 물·용암·보기 영역 밖 회피. 탐색 3000칸·가로 32블록 상한.
- 따라가기: 다음 칸 중심으로 가로 이동(높이는 `McvPhysics`), 다음 칸이 높으면 점프, 40틱 못 나아가면 길을 버림.
- `entity.ai = true`: 평균 120틱에 한 번 집(켠 자리) 주변 `aiRange`(기본 16) 안의 칸으로 걸어가고, 서 있을 때 가끔 고개를 돌린다(바닐라 `RandomStrollGoal`/`RandomLookAroundGoal` 과 같은 주기). `aiSeed` 로 재현 가능. 월드당 한 틱 8회까지만 길찾기.
- 스크립트: `entity.pathTo(x,y,z[,속도])`(boolean), `entity.navigating`, `entity.ai/aiRange/aiSpeed/aiSeed`. `pathTo`/`ai` 는 물리를 자동으로 켠다.
- 한계: 종류별 행동(공격·번식·따라가기) 없음, 몸 폭을 길찾기에 반영하지 않음(큰 몹은 좁은 틈에서 막히면 길을 버린다), 문·사다리·헤엄 경로 없음.
- 테스트: `McvAiTest`(벽 돌아가기, 막히면 null, 오르기/내리기, 물 회피, 물리로 실제 도착 + 단 오르기, stop, 공중 섬에서 3000틱 동안 안 떨어지고 범위 안, 씨앗 재현성, 끄면 멈춤), `McvScriptTest`, 게임 테스트(진짜 충돌 모양으로 벽을 돌아 단 위 도착).

## 유체 흐름 + 부력 (완료)
- `McvFluids`(core): 바닐라 `FlowingFluid` 규칙(26.3 소스와 대조) — 수위 재계산(`getNewLiquid`), 아래 우선·원천은 옆으로도, 가까운 구멍 쪽(`getSlopeDistance`, 물 4/용암 2), 감소량 물 1/용암 2, 물 5틱/용암 30틱, 무한 물, 용암+물 → 흑요석/조약돌/돌. 예약 맵(칸 → 처리할 틱)으로 바뀐 곳 주변만 진행하고 다 퍼지면 멎는다(한 틱 4096칸, 예약 20만 상한).
- 옵트인 `world.setFluidFlow(true)`(기본은 이전처럼 정지: 기존 장면이 바뀌지 않게). 밀어낼 수 있는 칸 = 공기 + 충돌 상자 없는 블록(NBT 없는 것).
- 부력: `McvPhysics` 가 발밑의 유체 깊이를 재고, 유체 안에서는 `vy = vy × 0.8 − 0.005`(용암 `× 0.5 − 0.02`), 0.4 넘게 잠기면 `+0.04`(바닐라 `FloatGoal`). `entity.swim = false` 로 끔, `entity.inFluid`.
- 한계: waterlogged 블록은 원천으로 치지 않음, 흐르는 물이 엔티티를 밀지 않음, 가로 이동 속도는 물속에서도 그대로.
- 테스트: `McvFluidsTest`(7칸 확산·수위, 원천 제거 시 배수, 낙하, 구멍 쪽 우선, 무한 물, 용암 속도/거리/굳기, 꽃 쓸림, 부력/가라앉기/느린 낙하), 게임 테스트(흐름 on/off 파란 픽셀, 수위 값).

## 성능: 메시 캐시 + 면 단위 컬링 (완료)
- **문제**: 매 프레임 (1) `Map.copyOf` 로 월드 전체 복사, (2) 블록마다 상태 문자열 생성·캐시 조회, (3) 솔리드 블록마다 이웃 6칸 확인, (4) 가려진 면까지 전부 제출. 그리고 변경 저널은 렌더러가 비우지 않아 `setBlock` 마다 객체가 쌓였다(월드당 최대 100만 개).
- **해결**: `McvWorld.blockRevision`(블록·보기 영역·바이옴이 바뀔 때 증가) + `forEachBlock`(복사 없이 훑기). `McViewerPip` 가 월드별 그릴 목록(`Mesh`)을 리비전이 바뀔 때만 다시 만든다. 저널(`Change`/`drain`)은 제거.
- **면 컬링**: 바닐라 `Block.shouldRenderFace` 로 이웃에 가려진 면을 정하고, 그 방향의 사각형을 내놓지 않는 `CulledPart`(보이는 면 조합 64가지를 블록 상태별로 캐시)를 제출한다. 모든 면이 가려지면 블록째 건너뛴다(이전의 "사방이 솔리드" 검사를 대체, 유리끼리 맞닿은 면도 컬링). 보기 영역 밖 이웃은 가리지 않는 것으로 본다.
- 그 밖: 바이옴 색조를 항목에 캐시, 블록 엔티티 비교를 문자열 대신 객체로, 충돌 모양 캐시를 스레드 안전하게(`pathTo` 가 스크립트 스레드에서 읽는다).
- (이때 남았던 "블록마다 제출 1회", "증분 갱신 없음"은 아래 "후속 과제 2차"에서 해결)

## NeoForge 실행 확인 (완료)
- `NeoSmoke`(`./gradlew :neoforge:runSmokeClient`)에 mc-viewer 단계를 추가: CSS 확인 뒤 타이틀 화면에서 `smoke_mcv` 화면(블록 + 상자 + 돼지 + 소 `pathTo` + 유체 흐름)을 열고 스크린샷 픽셀과 레이블을 확인한다. 개발용 `config.toml` 을 건드리지 않도록 `config/better-uiux-smoke/` 를 따로 쓴다.
- 결과: `[SMOKE] PASS ... | mc-viewer red=5226 path true / idle 9,2,2 / minecraft:water[level=3]`, 가상 레벨 레지스트리 413 ms. PiP 등록(`RegisterPictureInPictureRenderersEvent`), 가상 레벨, 스크립트 런타임 모두 NeoForge 에서 동작.
- Fabric 게임 테스트: 기존 수치(상자 1669, 셜커 1228, 종 44, 비콘 3035, 뷰어 a/b 7012, 유리 4.0/−15.0) 그대로 + 유체 흐름(파란 픽셀 181 → 10042, 세 칸 옆 `level=3`), `pathTo`(벽을 돌아 `9,2,2` 도착, 차이 676픽셀), 16384칸 덩어리(빨강 702, 프레임 상한 120 유지).

## 조명: 태양 방향 (완료)
- 바닐라 조명은 뷰 공간의 방향 두 개를 담은 UBO(`Lighting`, 프리셋 5개)이고 셰이더가 `0.4 + 0.6 × Σ max(0, n·L)` 로 쓴다. 프리셋은 화면에 고정이라 카메라를 돌려도 빛이 따라 돈다.
- `McViewerPip.applySun`: 월드 방향을 지금 PoseStack 의 법선 행렬로 뷰 공간에 옮겨 **우리 UBO**(`GpuDevice.createBuffer` + `Std140Builder`, 바닐라 `Lighting` 과 같은 배치)에 쓰고 `RenderSystem.setShaderLights` 로 건다 → 빛이 월드에 고정. 정사영·원근 모두 같은 코드(원근의 Z 180° 보정도 법선 행렬에 들어 있다).
- core `McvWorld.setSun/setSunAngle/setFillLight/clearSun`(월드 단위, 리비전을 올리지 않음), 호스트 명령, JS `world.setSun(x,y,z)`, `setSunAngle(방위각, 고도)`, `setFillLight`, `getSun`, `clearSun`.
- 테스트: `McvFollowUpTest`(정규화, 각도 규칙, 검증, 호스트), `McvScriptTest`, 게임 테스트(위 110 vs 아래 85, **+x 에서 오는 빛을 +x 쪽에서 보면 210, 반대쪽에서 보면 85** → 월드 고정 확인, 스크린샷 육안 확인), NeoForge 스모크 장면에도 태양을 넣어 통과.
- 한계: 그림자 없음(면 밝기만), 유체는 항상 최대 밝기, 태양은 월드당 하나(뷰어별 아님).

## 후속 과제 2차 (완료)
- **증분 메시**: `McvWorld` 에 고정 크기(4096) 변경 기록을 두고 `changesSince(rev)` 로 바뀐 칸을 준다(넘쳤거나 보기 영역·바이옴이 바뀌었으면 null → 전체 재구성). 렌더러는 바뀐 칸 + 여섯 이웃만 다시 만든다. 고정 크기라 아무도 읽지 않아도 쌓이지 않는다(예전 저널의 문제 없음).
- **일괄 제출**: 블록마다 `submitBlockModel` 하던 것을 렌더 타입(컷아웃/반투명)마다 `submitCustomGeometry` 한 번으로 묶고, 그 안에서 바닐라 `BlockModelFeatureRenderer` 와 같은 방식(`putBakedQuad` + 색조)으로 사각형을 넣는다. 반투명 시트는 업로드 때 사각형을 정렬하므로 순서 문제 없음(유리 회귀 테스트 수치 4.0/−15.0 그대로).
- **시야 밖 컬링**: 원근에서 칸을 감싸는 구가 시야 평면 밖이면 건너뛴다(정사영은 월드 전체가 화면에 맞춰지므로 불필요). LOD 는 하지 않았다.
- **AI**: 몸 폭 길찾기(폭 > 1 이면 양옆 칸 여유 필요), `entity.follow(other[,속도[,거리]])`/`entity.avoid(other[,거리[,속도]])`(10틱마다 재탐색), 물리 엔티티끼리 밀기(바닐라 `Entity.push` 세기, `pushable=false`, 256개 초과 시 생략).
- **유체**: waterlogged 블록을 물 원천으로, 흐름 방향(`McvFluids.flow`: 이웃과의 수위 차)으로 엔티티를 밀기(0.014/틱), 유체 안 걷는 속도 물 ×0.5 / 용암 ×0.25.
- 테스트: `McvFollowUpTest`(변경 기록, waterlogged, 흐름에 밀림·감속, 넓은 몸, 따라가기/피하기/상대 삭제, 서로 밀기), 게임 테스트(늑대가 소 곁에 도착, 그려진 뒤 놓은 블록 red=576, 기존 수치 그대로), NeoForge 스모크 통과.

## 레드스톤 + 블록 틱 (완료)
- 바닐라의 레드스톤/블록 틱은 `ServerLevel` 의 예약 틱·이웃 갱신 위에서 돈다(AI 와 같은 이유로 가상 레벨에서 못 돌린다) → core 에 규칙을 직접 구현. 결과가 전부 **블록 상태**라 렌더러는 손댈 것이 없다(증분 메시가 바뀐 칸만 고친다).
- `McvRedstone`(옵트인 `world.setRedstone`): 신호 계산은 세 함수 — `emit`(이웃에게 주는 신호), `strong`(단단한 블록을 켜는 신호), `received`(칸이 받는 신호 = 이웃의 emit + 켜진 전달 블록). 가루는 묶음 단위로 다시 계산(외부 전원 → 한 칸에 1씩 감소하는 버킷 전파, 모양도 함께). 지연은 예약 맵(횃불 2틱, 리피터 delay×2, 램프 끄기 4틱, 버튼 20/30틱, 피스톤 2틱 — 26.3 소스의 값).
  변경 전파: 바뀐 칸에서 거리 2 안의 부품만 다시 계산(신호는 전달 블록 하나를 건넌다). 한 틱 2만 번 상한이라 횃불 시계도 멈추지 않는다.
- 부품: 레드스톤 블록·횃불·레버·버튼·압력판(엔티티 발 위치)·가루·리피터·램프·문/다락문/울타리 문·피스톤/끈끈이 피스톤(12개, 흑요석 등 못 미는 블록). `world.interact(x,y,z)`(손으로 누르기), `world.getPower(x,y,z)`.
- 전달 블록 판정: `McvCollisionShapes.conductor`(백엔드는 바닐라 `isRedstoneConductor`, 코어 단독은 이름으로 어림).
- `McvBlockTicks`(옵트인 `world.setBlockTicks`): 떨어지는 블록(2틱에 한 칸, 콘크리트 가루 굳기), 무작위 틱(`setRandomTickSpeed`, 기본 3: 작물·사탕수수·선인장 성장, 잔디 번짐/죽음), `setSimulationSeed`.
- 한계: 비교기·관측기·호퍼·디스펜서·TNT·레일·QC·슬라임 블록 없음, 피스톤은 순간 이동(애니메이션·엔티티 밀기 없음), 떨어지는 블록은 칸 단위, 성장은 밝기·수분 무시.
- 테스트: `McvRedstoneTest` 12개(가루 감쇠·모양·오르내림, 강한/약한 신호, 횃불 반전·시계, 리피터 지연·방향, 버튼 펄스·문, 압력판, 피스톤 12개 제한·끈끈이·흑요석, 호스트), `McvBlockTicksTest` 4개(낙하·쌓임, 콘크리트, 성장·씨앗 재현, 잔디), `McvScriptTest`,
  게임 테스트(레버를 누른 장면: `redstone_lamp[lit=true]`, 받는 신호 12, 피스톤이 민 블록, 떨어진 모래 / 안 누른 장면과 1149픽셀 차이, 스크린샷 확인).

## 포인터 이벤트 (완료)
- 브라우저 PointerEvent 와 같은 이름·필드로 `onPointerDown/Move/Up/Enter/Leave(e)`, `onWheel(e)` 를 보낸다(`type button buttons clientX/Y offsetX/Y movementX/Y shiftKey ctrlKey altKey pointerId pointerType isPrimary` + `world viewer hit`). 버튼 번호는 `UiScreen` 이 이미 DOM 관례(0 왼쪽, 1 가운데, 2 오른쪽)로 바꿔 준다.
- 누른 동안의 이동은 위젯의 `mouseDragged`(문서가 누른 위젯에 계속 준다 = 포인터 캡처)로 위치만 기록하고, 이벤트는 `paint` 에서 프레임당 한 번 보낸다.
- **합치기**: `ScriptHost.callLatest(fn, event, sumKeys…)` — 같은 함수의 호출이 아직 실행 전이면 쌓지 않고 이벤트를 바꿔치기하며 `movementX/Y`, `deltaY` 는 더한다(틱이 "바쁘면 버림"인 것과 달리 마지막 위치는 반드시 간다).
- **기본 동작 막기**: 스크립트가 다른 스레드라 `preventDefault` 를 동기적으로 쓸 수 없다 → 카메라에 선언적으로 둔다: `camera.setControls('orbit'|'background'|'none')`(`background` = 누르기 시작한 곳에 블록·엔티티가 없을 때만 회전), `camera.setWheelZoom(bool)`.
- 화면 → 월드: `world.pick(sx, sy, planeY)`(수평면과의 교점, core `McvView.planePoint`), `world.ray(sx, sy)`, 이벤트의 `hit.point`.
- 테스트: `McvSimulationFollowUpTest`(planePoint 왕복 정사영/원근, 카메라 조작 명령), `ScriptHostThreadingTest`(바쁜 동안 6번 → 2번, 이동량 합 5, 다른 이벤트는 순서대로), `McvScriptTest`, 게임 테스트(실제 마우스로 소를 잡아 (6.5, 6.5)로 끌어다 놓음, 카메라 안 돎 / 빈 곳 드래그는 돎 / 휠은 onWheel 만 / enter·leave).

## 후속 과제 3차 (완료)
- 레드스톤: **비교기**(compare/subtract, 세기 유지 — 세기는 블록 상태에 없어서 `McvRedstone.comparatorOut` 에 둔다, 옆 입력은 가루·레드스톤 블록·리피터·비교기), **관측기**(바라보는 칸의 변화 → 2틱 뒤 2틱 신호), **피스톤이 엔티티를 옮김**(밀리는 줄 + 위로 밀 때 맨 위).
- 블록 틱: **묘목 → 나무**(stage 0→1→나무, 참나무 모양), **잎 썩기**(잎을 따라 6칸 안에 통나무가 없고 `persistent` 가 아니면).
- 유체: 표지판·문·사다리·사탕수수·배너는 충돌 상자가 없어도 유체를 막는다.
- 테스트: `McvSimulationFollowUpTest`(관측기 펄스·무시, 비교기 세기 유지/비교/빼기/모드 전환, 피스톤과 엔티티, 묘목·잎, 표지판).

## 이벤트 리스너 (완료)
- 전역 함수(`onTick`, `onBlockClick` ...) 대신 브라우저의 EventTarget 처럼: `target.addEventListener/on(name, fn)`, `removeEventListener/off(name, fn)`, `removeAllEventListener(name?)`, `once(name, fn)`. 대상은 `mcv`(전체), 월드, 엔티티.
- 구현은 스크립트 런타임의 JS 부트스트랩 안(자바 쪽 프로토콜은 그대로): 범위(`mcv`, `w:<id>`, `e:<월드>:<엔티티>`)별 리스너 표. 위젯이 보내는 `call`/`tick` 메시지를 이벤트 이름으로 바꿔 **엔티티 → 월드 → mcv** 순서로 전달하고 `stopPropagation`/`stopImmediatePropagation`, `target`/`currentTarget`/`this` 를 채운다. 엔티티에는 짧은 이름(`click`, `pointerenter/leave` 는 `entityhover` 의 변화에서 만든다).
- 전역 함수는 호환을 위해 계속 불린다(리스너보다 먼저). 기본 데모는 리스너로 바꿨다.
- 테스트: `McvScriptTest`(월드/mcv 전달과 순서, 다른 월드 제외, 중복 등록, 대소문자, once, off, removeAll(이름/전체), 엔티티 버블링·stopPropagation·enter/leave·remove 시 정리, 예외가 나도 나머지 실행 + 전역 함수 호환), 게임 테스트(실제 마우스: `cow.on('pointerdown')` → `w.on('pointermove')` → `mcv.on('pointerup')` 로 소 끌기).

## 후속 과제 4차 (완료)
- 피스톤: 바닐라식 **구조 계산**(`McvRedstone.structure`) — 슬라임·꿀 블록이 붙은 블록을 끌고(서로는 안 붙음), 못 미는 블록에 막히거나 12개를 넘으면 실패, 끈끈이 피스톤은 구조째 끌어온다. **준연결(QC)**: 바로 위 칸이 받는 신호로도 켜진다.
- 블록 틱: **불**(바닐라 `FireBlock` 의 옮겨붙는/타는 정도 표, 나이, 물·연료 없음으로 꺼짐), **나무 모양**(가문비 원뿔, 자작나무 키).
- 조명: **뷰어별 태양**(`camera.setSun/setFillLight/clearSun`, 렌더 상태에 실어 보냄), **유체 밝기**(유체는 조명 셰이더를 안 타서 윗면이 받는 밝기를 정점 색에 곱한다).
- 테스트: `McvSimulationFollowUpTest`(슬라임 구조 밀기/당기기·꿀·흑요석, QC, 불이 나무를 태우고 연료 없으면/물에 닿으면 꺼짐, 가문비 모양, 뷰어별 태양 명령).

## 후속 과제 5차 (완료)
- **보관함 모델**(`McvContainers`): 칸 → (아이템 id, 개수) 묶음 목록(불변 목록을 통째로 교체). `world.setItems/getItems/addItem`. 비교기는 뒤 보관함(또는 전달 블록 하나 건너)의 찬 정도를 읽는다(바닐라 식 `1 + 비율 × 14`), 내용물이 바뀌면 주변 부품을 다시 계산(`McvRedstone.touch`).
- **호퍼**(8틱에 하나, 위에서 꺼내고 바라보는 쪽에 넣음, 신호로 잠김), **드로퍼·디스펜서**(신호의 오르는 순간 4틱 뒤 하나, `triggered` 상태).
- **블록 이동 애니메이션**: `McvWorld.animateMove`(옮겨진 칸 → 원래 자리 쪽 어긋남, 시작 틱, 길이) / `motionOffset(key, partial)`. 떨어지는 블록은 2틱짜리 이동이 이어져 등속으로, 피스톤이 민 블록과 머리는 2틱에 걸쳐 미끄러지듯 그려진다. 데이터 모델은 그대로 칸 단위(시뮬레이션·맞히기는 바뀌지 않음).
- **그림자**(`world.setShadows`): 그릴 목록의 항목마다 태양을 향한 면 중심에서 태양 쪽으로 광선을 쏴(0.5 간격, 64블록) 불투명 블록에 막히면 그 면의 색에 `등진 밝기 / 받는 밝기` 를 곱한다. 태양이 1.8° 넘게 움직이거나 블록이 바뀌면 다시 계산(여섯 프레임에 한 번으로 제한).
- **AI 문**: 나무 문·울타리 문을 지나갈 수 있는 칸으로 보고, 다음 칸의 닫힌 문을 `interact` 로 열고 1.6블록 멀어지면 닫는다.
- 테스트: `McvContainersTest`(쌓기·칸 수·검증, 비교기 0/1/8/15, 호퍼 속도·잠금·옆 방향, 드로퍼 펄스, 호스트 명령, 이동 애니메이션 어긋남·정리, 문 열고 닫고 지나가기·철문 불가), `McvScriptTest`, 게임 테스트(그림자 on/off 758픽셀 차이 + 스크린샷 확인, 호퍼가 밀 4개를 통으로 옮기고 비교기 세기 1), NeoForge 스모크.

## 마네킹 전용 API (완료)
- `minecraft:mannequin`(플레이어 모양 엔티티)으로 소환한 엔티티에만 전용 함수가 붙는다: JS 는 소환할 때 종류를 기억해(`entityTypes`) 프록시에 함수를 더하고, 호스트(`McvMannequin`)도 종류를 확인해 다른 엔티티면 거부한다.
- 엔티티 설정(스킨·자세·주 손·숨길 겹·설명)은 NBT 병합으로, 장비는 `setItemSlot` 으로, **모델의 세부 동작**은 추출한 `AvatarRenderState` 를 덮어써서 적용한다(`rightArmPose/leftArmPose`, `isPassenger`, `isCrouching`, `walkAnimationPos/Speed`, `yRot/xRot`, `swimAmount`, `isUsingItem/ticksUsingItem`, `currentSwing/swingAnimation`, `skin`).
- **관절 각도를 직접 주는 것은 하지 않았다**: 바닐라 `HumanoidModel.setupAnim` 은 렌더 상태에서 각도를 계산하고(그리는 시점에 다시 계산), 갑옷·손에 든 아이템 레이어도 같은 상태로 자기 모델을 맞춘다. 각도를 덮어쓰려면 모델 클래스에 끼어들어야 해서(mixin) 상태를 정하는 방식으로 했다.
- **가상 레벨에서의 마네킹**: 바닐라는 `ClientLevel` 일 때만 렌더러가 있는 `ClientMannequin` 으로 만든다. 우리 가상 레벨은 `ClientLevel` 이 아니어서 렌더러가 null → 게임 테스트에서 크래시로 드러났고, 백엔드가 `ClientMannequin` 을 직접 만들도록 고쳤다. 엔티티 틱을 돌리지 않으므로 스킨은 `PlayerSkinRenderCache.lookup` 을 직접 불러 렌더 상태에 넣는다.
- 이 김에 `extractEntity` 가 예외를 던지면 경고 후 그 엔티티만 건너뛰게 했다(전에는 게임이 크래시).
- 테스트: `McvMannequinTest`(NBT 병합 글자, 상태 검증·범위, 마네킹이 아니면 거부), `McvScriptTest`(함수가 마네킹에만 있음), 게임 테스트(전용 함수 유무, `pose:"crouching"` 이 NBT 에 보임, 장비 상태, 기본 장면과 4956픽셀 차이, 스크린샷 확인: 웅크림·투구·활 겨누기·걷기 주기·고개).

## 후속 과제 6차 (완료)
- AI: **사다리·덩굴·비계**(사다리 칸은 바닥 없이 설 수 있는 칸, 위아래 이동, 물리는 매달려 있는 동안 중력 없이 0.12/틱, 꼭대기에서 점프), **헤엄 경로**(땅 경로가 없을 때만 수면 칸을 지나는 두 번째 탐색, 물에서 낮은 둑 오르기), **행동**(가까운 엔티티 바라보기, 양의 풀 뜯기, `entity.breed(other)`).
  - 사다리를 넣으며 드러난 버그: 경로의 "마지막 칸 도착" 판정이 마지막 칸인지 보지 않아서, 높이가 안 맞아 다음 칸으로 못 넘어간 상태에서 경로가 끝나 버렸다. 수정.
- 레드스톤: **TNT**(신호 → 80틱 → 폭발, 연쇄, 엔티티 튕김), `world.explode`, **디스펜서의 아이템 사용**(양동이, 부싯돌·화염구, TNT).
- 유체: **물에 잠긴 블록의 새는 방향**(충돌 상자가 통째로 덮은 면으로는 안 샘), **유체의 면별 조명**(유체 렌더러가 모든 면의 법선을 위로 주므로 사각형의 정점 위치로 방향을 구해 색에 곱한다).
  - 넣으며 드러난 버그: 옆으로 퍼질 때 "갈 수 있는 방향이 하나도 없는" 경우에도 모든 방향으로 퍼졌다(막힌 방향 표시와 "구멍 없음" 값이 같았다). 수정.
- 그림자: **부드러운 가장자리**(면의 네 귀퉁이에서 따로 판정해 정점 색으로 섞음), **엔티티의 둥근 그림자**(바닐라 그림자 텍스처).
- 테스트: `McvAiExtrasTest`(사다리 오르내리기, 헤엄은 땅 길이 없을 때만, 양, 번식), `McvExplosivesTest`(TNT 지연·연쇄·흑요석, 스크립트 폭발, 디스펜서, 새는 방향), 게임 테스트(그림자 on/off 1171픽셀 차이, 스크린샷 확인).

## 후속 과제 7차 (완료)
- **마네킹 관절 각도**(`setLimb/clearLimbs`): mixin 없이 됐다. 바닐라 `LivingEntityRenderer.submit` 은 `this.model` 을 제출하고 `setupAnim(state)` 을 제출 시점과 그리는 시점에 모두 부르므로,
  `PlayerModel` 의 하위 클래스(`McViewerPosablePlayerModel`: super 계산 뒤 등록된 부위만 덮어씀)를 렌더러의 `model` 필드에 리플렉션으로 넣으면 된다.
  - 게임 테스트에서 드러난 함정: 바닐라는 **그릴 때** 엔티티가 아니라 렌더 상태로 렌더러를 찾고(`getRenderer(AvatarRenderState)`), 그것은 마네킹 렌더러가 아니라 **플레이어 렌더러**다.
    마네킹 렌더러의 모델을 바꿨을 때는 아무 변화가 없었다(오류도 없음) → 확대한 스크린샷으로 발견, 상태로 찾은 렌더러를 바꾸도록 수정. 등록된 각도가 없는 상태(진짜 플레이어)는 바닐라와 같게 그려진다.
  - 한계: 갑옷 레이어는 자기 모델을 따로 계산해서 따라오지 않는다.
- **장비 옵션**: `setEquipment(slot, id, {enchanted, color})` → `ENCHANTMENT_GLINT_OVERRIDE`, `DYED_COLOR`.
- **피격·공격·먹이**: `entity.hurt([from])`(렌더 상태의 `hasRedOverlay` + 밀림), `entity.attack(target)`(따라가기 + 1초마다 hurt), `entity.tempt(mannequin, item)`(마네킹의 주 손 아이템 조건).
- **엔티티가 그늘을 받음**: 몸 가운데에서 태양 쪽으로 가려져 있으면 조명 값을 낮춘다.
- **아이템 엔티티**: `world.dropItem`(`minecraft:item` + `{Item:{…}}`, 물리), 드로퍼가 뱉은 아이템, 호퍼의 줍기.
- **레일·광산 수레**(`McvMinecart`): 칸 중심 → 다음 칸 중심을 따라가는 방식(레일 모양과 가던 방향으로 다음 칸 결정), 평지 마찰·오르내림·동력 레일·감지 레일. 레일 자동 모양은 없다.
- 테스트: `McvRailsAndCombatTest`(직선·곡선·오르막, 동력/감지 레일, 레일 밖, 피격·연속 공격, 먹이 조건, 아이템 낙하·호퍼 줍기, 드로퍼 뱉기, 관절·장비 옵션), `McvScriptTest`,
  게임 테스트(관절 각도 유무 280픽셀 차이 + 스크린샷 확인, 염색 갑옷 픽셀, 수레가 레일 끝에 섬, 아이템이 바닥에, 맞은 소가 빨갛게), NeoForge 스모크.

## 후속 과제 8차 (완료)
- **수레 방향 버그**(사용자 보고: 수레가 90도 돌아가 옆으로 달림): 수레 모델은 길이 방향이 x 축이고 바닐라는 수레의 yaw 를 `atan2(dz, dx)`(동 0, 남 90)로 둔다.
  보통 엔티티의 yaw(남 0, 동 −90)를 그대로 넣어서 레일에 가로로 놓였다. 수레 전용 값으로 고치고, 오르막에서는 경사만큼 기울게(pitch) 했다.
  단위 테스트에 yaw 단언을 추가하고 스크린샷으로 확인(레일과 나란함, 탄 마네킹 포함). 달리는 중 반대로 밀어도 방향이 안 바뀌던 것도 함께 수정.
- **레일 자동 모양**: `shape` 을 생략한 레일은 `McvMinecart.autoShape`(이웃 레일: 같은 높이·위·아래)로 정하고, 자동 레일 칸을 기억해 이웃이 바뀌면 다시 맞춘다. 직접 준 모양은 그대로.
- **타기**: `entity.ride(vehicle)` / `dismount()`. 탄 엔티티는 탈것의 위치를 따라가고 플레이어 모양은 `isPassenger`(앉은 자세).
- **체력·죽음**: `health` 필드가 있으면 `hurt(from, damage)` 로 줄고, 0 이하면 `deathTime` 으로 쓰러지는 모습 → 20틱 뒤 삭제. `attackDamage`.
- **화살**: `world.shootArrow`(물리 + 포물선, 박힘, 맞히면 피해), 화살 든 디스펜서. **아이템 합치기**(20틱마다, 0.75블록 안의 같은 아이템).
- **갑옷이 관절 각도를 따라감**: 갑옷 레이어(`HumanoidArmorLayer`)의 `modelSet` 도 `McViewerPosablePlayerModel` 로 바꿔 끼운다(리플렉션).
- **성능 측정**(LOD·정점 버퍼 재사용을 할지 정하려고): 프레임 상한과 수직 동기를 풀고 잰 값 — 속이 찬 16384칸 422 fps, 96×96 언덕 지형(기둥 9216개) 정사영 412 fps / 원근 424 fps.
  장면이 달라도 값이 같다 = 이 크기에서는 뷰어가 병목이 아니다(프레임당 약 2.4 ms 는 게임의 고정 비용). 그래서 LOD 와 정점 버퍼 재사용은 넣지 않았다.
  - 다음 실행에서는 기기 전체가 느렸고(무관한 CSS 성능 수치도 절반 이하) 394 / 260 / 284 fps 가 나왔다: 부하가 걸리면 지형 장면의 비용이 드러나지만 여전히 상한(120)의 두 배가 넘는다.
- 테스트: `McvFollowUp8Test`(수레 yaw·pitch·되돌아가기, 자동 모양 7가지 경우 + 그 위를 달림, 타기·내리기·탈것 삭제, 체력·죽음·공격으로 쓰러뜨림, 아이템 합치기, 화살 박힘·피해·디스펜서),
  `McvScriptTest`, 게임 테스트(수레 yaw 0, 자동 레일 모양, 탄 마네킹이 끝까지 감, 스크린샷 확인), NeoForge 스모크.

## 후속 과제 9차 (완료)
- **수레끼리 충돌**(`McvMinecart.collide`): 레일 위의 수레 둘이 0.98블록 안에서 다가가는 중이면 둘을 잇는 방향의 속도를 맞바꾼다(같은 무게의 탄성 충돌).
- **탈선**: 이어지는 레일이 없을 때 속도가 0.1 이상이면 그 속도로 레일 밖으로 나가 ×0.6 씩 줄며 미끄러진다. 탈선한 동안은 물리(중력)를 받는다.
  - 처음에는 탈선한 틱의 끝에서 "레일 위" 표시를 되돌려 버려 수레가 공중에 떠 있었다 → 단위 테스트로 발견·수정. 미끄러지는 동안 몸 방향 돌리기(보통 엔티티 규칙)가 수레의 yaw 를 틀던 것도 막았다.
- **종류별 수레**: 화로(`fuel`), 상자·호퍼(짐칸 `addItem/getItems`, 아래 호퍼가 꺼냄, 바라보는 호퍼가 실음, 호퍼 수레의 줍기·위 보관함에서 꺼내기), TNT(켜진 활성화 레일에서 폭발).
- **투사체**: `world.shoot(type, …)` — 박히는 것(화살·분광 화살·삼지창), 사라지는 것(눈덩이·달걀·엔더 진주: 쏜 엔티티 순간이동), 곧게 나는 불덩이(작은 화염구: 불, 화염구: 폭발). 디스펜서도 쏜다.
- **휘두르기 일반화**: `entity.swing()` 과 공격 시 자동 휘두르기. 렌더 상태가 `ArmedEntityRenderState` 인 몹은 `currentSwing/swingAnimation`, 철 골렘은 `attackTicksRemaining`.
  바닐라의 다른 종류별 공격 동작은 엔티티 틱과 서버 이벤트에 묶여 있어 뷰어에서 재생하지 않는다(그 밖의 몹은 바닐라에도 공격 동작이 없는 경우가 대부분).
- 테스트: `McvFollowUp9Test`(충돌로 속도 넘겨주기, 느리면 서고 빠르면 탈선, 화로·상자·호퍼·TNT 수레, 눈덩이·작은 화염구·화염구·엔더 진주, 디스펜서 발사, 휘두르기 6틱·공격 시 자동),
  `McvScriptTest`, 게임 테스트(기존 장면 그대로 통과: 수레 yaw 0 유지, 탄 마네킹 도착), NeoForge 스모크.

## 후속 과제 10차 (완료)
- **UI 팩과 구조물**: `world.loadStructure` 가 문서의 위치(`UiLocation`)를 기준으로 팩 안의 `.nbt` 를 먼저 찾는다(`McvStructureFiles.fromPack`).
  이름은 팩의 다른 참조와 같은 규칙(상대 경로, `/` 팩 루트, `ns:pack/경로` 는 자기 팩·`dependencies` 만)이고, 팩 밖으로 나가는 경로는 팩 소스가 거부한다.
  `McvHost` 의 이름 검사는 글자만 보도록 풀었고(`:` 와 앞의 `/`, `..` 허용), 설정 폴더·기본 제공 리소스는 단순한 이름일 때만 본다(`plainName`).
- **몹별 공격 동작**: 때리는 틱(`swingStartTick`)과 공격하러 쫓는 중(`aggressive`)을 렌더 상태에 옮긴다 — 라바저·철 골렘 `attackTicksRemaining`, 호글린 `attackAnimationRemainingTicks`,
  북극곰 `standScale`, 가스트·벡스 `isCharging`, 워든·크리킹 `attackAnimationState`, 좀비·스켈레톤·일리저·좀비 피글린 `isAggressive`.
- **나머지 투사체**: 물약·잔류형 물약·경험치 병(깨져 사라짐), 돌풍구(둘레를 밀어냄), 폭죽(25틱 뒤 사라짐). `shoot` 에 위아래 성분(`[dx, dy, dz]`)을 줄 수 있고 디스펜서도 쏜다.
  - 단위 테스트로 발견: 맞았는지를 틱의 끝점에서만 봐서 빠른 투사체(틱당 0.9블록)가 좁은 몸(0.6블록)을 건너뛰었다 → 지나온 선분을 0.2블록 간격으로 나눠 본다.
- **수레**: 스포너 수레(`spawns`, `spawnDelay`, 가까이에 4마리면 쉼), 달리는 수레가 물리를 켠 엔티티를 밀친다.
- 테스트: `McvStructureFilesTest`(상대·루트·다른 팩, 팩 밖·선언 안 한 팩 거부, 크기 상한, 호스트 이름 검사), `McvFollowUp10Test`(공격 상태, 물약·돌풍구·폭죽, 위로 던지기,
  위를 보는 디스펜서, 스포너 수레, 수레가 밀치기), `McvScriptTest`(`shoot` 의 배열 방향).

## 하지 않기로 한 것
- **터치 입력**: 요청에서 제외.
- **원근 LOD, 일괄 제출의 정점 버퍼 재사용**: 위의 측정(2만 블록 규모에서 병목 아님) 때문에 하지 않았다. 훨씬 큰 월드(수십만 블록)에서 실제로 느려지면 그 장면으로 다시 잰 뒤에 한다.

## 완료 후 남은 과제 (후속, 우선순위 순)
- 서버가 배포하는 팩의 구조물: 동기화 번들이 `.nbt` 를 받지 않아(`Bundle.ALLOWED_EXTENSIONS`) 서버 팩의 화면은 구조물 파일을 쓸 수 없다. 허용하려면 크기 상한·검증과 함께 동기화 쪽에서 정해야 한다
- 엔티티: 죽을 때의 종류별 동작, 물약 효과 구름·폭죽 입자 같은 입자 효과
- 수레: 탄 엔티티를 활성화 레일이 내리게 하는 것
- (제외) 터치 입력, 마네킹의 팔꿈치·무릎(바닐라 플레이어 모델에 없는 관절), 커맨드 블록 수레(가상 월드에서는 의미가 없다)

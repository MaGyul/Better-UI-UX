# F12 계획 (2026-12-07)

> 이 문서가 기준 계획이다. 구현 중 설계가 바뀌면 코드보다 먼저 이 문서를 고친다. [f11-plan.md](f11-plan.md) 다음 단계.
> 정할 것 D41~D46 은 모두 추천대로 정함(2026-12-07, 사용자).
> 범위: 1.0.0-beta.6 손 확인 뒤 사용자가 beta.6 뒤로 미룬 세 가지와, F11 에서 본 작은 것·남은 것.

## 묶음

| 단계 | 묶음 | 크기 | 테스트 |
|---|---|---|---|
| F12a | 월드별 저장소(`worldStorage`, Java `doc.worldData()`) | L | core 단위, script-graal 단위, GT 월드 두 개 오가기 |
| F12b | `pickup="true"` 의 끌어서 나누기·더블 클릭 모으기 | M | core 단위, GT `InventoryWidgets` |
| F12c | 스크립트가 `<image>` 의 `src` 에 팩 안 경로 쓰기 | S | core 단위(`ScriptDom` 검사), script-graal 단위 |
| F12d | 작은 것(자동 너비 `<row>` 의 `fill`, VS Code 확장 버전, Vulkan 첫 그리기 렉 재기) | S~M | 항목마다 |
| F12e | code-issues 에 남은 것(선택) | M~L | 항목마다 |

순서(추천): F12c → F12b → F12a → F12d → F12e. 작은 것부터 끝내고, 가장 큰 F12a 는 칸 작업과 섞이지 않게 따로.
릴리스(추천): F12a~F12d 뒤 1.0.0-beta.7. F12e 는 들어간 만큼만.
스크립트 런타임 애드온(`script-graal`)은 F12a·F12b·F12c 가 모두 손대므로 beta.7 에서 버전을 올린다(1.0.0-beta.4).

## F12a 월드별 저장소

사용자 제안(2026-12-06 NeoForge 손 시험 3번): 월드마다 따로인 스크립트·Java 저장소. 지금은 팩별 `storage` 와 전체 공유 `globalStorage` 뿐이고,
서버가 보낸 팩만 서버마다 나뉜다(`StorageLocations`).

**쓰는 쪽**
- 스크립트: `worldStorage`. `storage` 와 같은 메서드(`getItem` `setItem` `removeItem` `clear` `key(i)` `length` `has` `keys()`, 속성 접근,
  `bytesUsed` `bytesLimit` `persistent`). 팩마다 따로(같은 월드라도 다른 팩의 값은 못 읽는다).
- Java: `UiDocument.worldData()`(같은 저장소의 Java 쪽, 문서가 온 팩 기준). 모드가 자기 값을 둘 때는 `UiApi.worldData(modId)`(D42, 정함).
- 월드 밖(타이틀 화면 등)에서는 `worldStorage === null`, `doc.worldData()` 는 빈 `Optional`.
- 월드에 들어가거나 나가면 열린 문서에 `storage` 이벤트(`e.storageArea === worldStorage`, `key === null`: 통째로 바뀜)를 보낸다. HUD 문서처럼
  월드를 넘어 살아 있는 문서가 바뀐 값을 다시 읽게 한다.

**저장 자리**(D41, 정함)
- 싱글플레이: 세이브 폴더 안 `<world>/better-uiux/<팩 id>.uidat`. 월드를 복사·백업·공유하면 함께 간다.
- 멀티플레이: `config/better-uiux/storage/world/<서버 키>/<팩 id>.uidat`(`StorageLocations.serverKey`). 한 서버 안의 여러 차원·월드는 나누지 않는다.
- 서버가 보낸 팩: 지금의 서버별 자리 아래에 `world/` 를 두어 로컬 팩과 섞이지 않게 한다.
- 한도는 `[scripting.storage] maxBytes`·`maxEntries` 를 그대로 쓴다. 쓰기 디바운스·즉시 쓰기 시점(화면 닫기, 서버 나가기, 게임 끄기)도 같다.
  월드를 나갈 때는 그 월드의 파일을 즉시 쓴다.

**만들 것**
- `StorageLocations.world(src, worldKey)`, `StorageRegistry` 에 월드 저장소 열기·닫기(월드 바뀔 때 앞 월드 것을 쓰고 닫는다).
- 백엔드: 월드 키 정하기(싱글 = 세이브 폴더 경로, 멀티 = 서버 주소), 들어가기·나가기 훅(Fabric·NeoForge 둘 다).
- `ScriptBridge`·`script-graal` 프렐류드에 `worldStorage` 전역.
- 위키 Scripting(저장소 표에 열 하나), Java-API, Known-Limitations(멀티에서 서버 주소가 바뀌면 다른 저장소). EN·KO.

**테스트**
- core: 자리 계산(싱글·멀티·서버 팩), 월드 바뀔 때 쓰고 닫기, 월드 밖 null.
- script-graal: `worldStorage` 메서드, `storage` 이벤트.
- GT: 월드 A 에 값을 쓰고 나가서 월드 B 에서는 없고, A 로 돌아오면 있는지. 열린 HUD 문서가 `storage` 이벤트를 받는지.


**한 일(2026-12-07)**: core `StorageLocations.WorldKey`·`world()`·`worldMod()`, `StorageRegistry.world()`·`close()`, `WorldData`(Java 쪽),
`UiDocument.worldData()`, `ScriptRuntime.setWorldStorage`, `ScriptHost.setWorldStorage(…, announce)`. 런타임 `worldStorage`(월드 밖 null, 나간 뒤 잡아 둔
객체는 InvalidStateError), `storage` 이벤트의 `storageArea`. 백엔드 `WorldStorage`: 클라이언트 틱마다 월드 키를 보고(싱글 = `getWorldPath(ROOT)`, 멀티 =
`serverKey()`), 바뀌면 앞 월드 파일을 저장·닫고 열린 스크립트 문서에 새 저장소를 넘긴다. 문서의 Java 쪽은 `ScriptBridge.attach` 에서 출처를 묶는다
(스크립트가 없는 문서도). `UiApi.worldData(modId)` 는 같은 자리의 `mods/<모드 id>.uidat`. 서버 팩은 싱글에서 `<세이브>/better-uiux/server/`.
시험: `StorageTest`(자리, 닫고 다시 읽기, WorldData), `RuntimeFeaturesTest`(월드 밖 null, 들어감·나감 이벤트, Java 변경 이벤트, 낡은 객체),
GT `WorldStorage`(A 에 쓰고 나가면 세이브 폴더에, B 에는 없음, 살아 있는 HUD 가 이벤트 두 번 이상, 모드 저장소). 위키 Scripting·Java-API·Known-Limitations.
## F12b `pickup="true"` 의 끌어서 나누기·더블 클릭 모으기

NeoForge 손 시험 6번: 데이터 칸의 `pickup="true"` 는 집기·놓기·합치기·바꾸기만 한다. 진짜 인벤토리 칸(`interactive="true"`)에는 끌어서 나누기와
더블 클릭 모으기가 있다(`ContainerWidgets` 729 줄 근처의 누르기·끌기·떼기 처리).

**동작**(바닐라와 같게)
- 아이템을 든 채 왼쪽 단추로 여러 칸을 끌고 떼면 고르게 나눈다(나머지는 커서에 남는다). 오른쪽 단추면 칸마다 하나씩.
  빈 칸과 같은 아이템 칸만 받고, 묶음 최대를 넘지 않는다. 끈 칸이 하나면 그 칸에 보통 클릭.
- 같은 칸을 250ms 안에 두 번 누르면 같은 아이템을 커서로 모은다(묶음 최대까지). 모으는 범위: 같은 문서의 `pickup="true"` 칸 전부(D43, 정함).
- 끄는 동안 지날 칸에 미리보기(바닐라처럼 칸 위 반투명과 나눌 개수).
- 게임 인벤토리는 건드리지 않는다(지금처럼 문서의 가상 커서와 목록만).

**이벤트**(D44, 정함)
- 끌기를 떼기 직전에 `slotdrag`(`indices`, `button`, `carried`, 취소할 수 있다)를 보내고, `preventDefault()` 면 나누지 않는다.
- 더블 클릭은 두 번째 누름의 `slotclick` 에 `detail: 2` 를 붙이고, 취소하지 않으면 모은다.
- Java: `UiEvent.Type.SLOT_DRAG`, `ev.slots()`.

**테스트**: core 단위(나누기 셈, 최대 묶음, 다른 아이템 칸 건너뛰기, 모으기 순서), GT `InventoryWidgets` 에 끌기·더블 클릭.
위키 Built-in-Tags 의 `pickup` 절(EN·KO).

**한 일(2026-12-07)**: core `SlotMath`(나누기·모으기 셈), `UiDocument.fireSlotDrag`·`fireSlotClick(..., detail, def)`, `UiEvent` 의
`SLOT_DRAG`·`detail()`·`slots()`, 런타임 `slotdrag`(`indices` 는 진짜 배열, `carried`/`setCarried`), d.ts. 백엔드 `ContainerWidgets.DataInput`:
빈 커서로 누르면 바로 집고, 든 채 누르면 뗄 때 정한다(바닐라 QUICK_CRAFT·PICKUP_ALL 과 같은 순서). 끌기는 누른 요소 안의 칸만 모은다
(격자 둘을 건너 나누지 않는다). 미리보기는 칸에 나눈 뒤 개수, 커서에 남을 개수(0 이면 노란 0). 다른 아이템 칸은 받지 않는다.
시험: `SlotMathTest`, `SlotCursorTest`, `SlotClickScriptTest`, GT `InventoryWidgets`(왼쪽·오른쪽 끌기, 더블 클릭).

## F12c 스크립트가 `<image>` 의 `src` 에 팩 안 경로 쓰기

9b 손 시험: 서버 팩 화면에서 `img.src = 'spin.gif'` 가 SecurityError 였다. 문서대로다: 스크립트는 `<video>`/`<audio>` 의 `src`·`poster` 에만
팩 안 경로와 `file:` 을 쓸 수 있고, 그 밖의 주소 속성은 게임 텍스처 id·스프라이트만 받는다(`ScriptDom.attrViolation`, `safeMediaSource`).
팩 안 경로는 `UiDocument.assetUrl` 이 그 팩 안으로만 푸므로 `<image>` 에 허용해도 바깥으로 새지 않는다.

- `<image>` 의 `src` 를 미디어 요소와 같은 규칙으로: 텍스처 id·스프라이트, 문서 팩 안 경로, `file:<이름>`(서버가 연 화면은 `file:` 도 막는다).
  원격(`https:`, `//`)·다른 팩 주소·바인딩은 그대로 막는다.
- 범위(D45, 정함): `<image src>` 만. 스타일의 `url(…)`(`background-image` 등)과 `<link href>`·`<import src>` 는 지금처럼 텍스처·스프라이트만.
- 위키 Scripting 의 보호 규칙(EN·KO), `innerHTML` 검사(`check`)도 같은 규칙인지 확인.
- 테스트: `ScriptDom` 단위(허용·거절 표), script-graal 으로 서버 화면 흉내(`serverUi = true`)에서 `file:` 거절.
- — 됨(2026-12-07): `ScriptDom.isMediaAddress` 가 `<image src>` 도 미디어 규칙으로 본다(`setAttr`·`innerHTML`·`el.src` 모두 `attrViolation` 하나를 지난다). 상대 경로는 그리기 때 `StyleResolver` 의 `inlineAssets` 가 문서 팩으로 푼다. 단위 `ScriptDomMediaTest.scriptsMaySetLocalImageAddresses`(로컬·서버 화면·스타일 `url()` 거절), `ScriptDomSecurityTest` 의 옛 기대(`<image src="p.png">` 거절)를 고침. 위키 Scripting EN·KO.

## F12d 작은 것

- **자동 너비 `<row>` 안의 `width="fill"`**(F11h 위키 이미지 찍다가 봄): 너비가 auto 인 행 안의 `fill` 자식끼리 행이 간격만큼으로 줄어 0 폭으로 겹친다.
  CSS flex 처럼 auto 행에서는 `fill` 자식을 내용 너비로 재야 한다. `LayoutEngine` 의 측정 단계를 고치고 core 단위로 고정.
- **VS Code 확장 버전**(D46, 정함): 내용이 바뀌어도 늘 `0.1.0` 이라 수동 설치에서 업데이트로 보이지 않는다. 확장이 바뀐 릴리스마다 올린다(beta.6 의 변경을 담아 0.2.0).
- **Vulkan 첫 그리기 렉**(9d): Vulkan 으로 바꾼 뒤 처음 UI 를 열 때 2~3초 멈춘다(그 뒤로는 정상). 둥근 모양·그라디언트 파이프라인을 처음 만드는 비용으로 보인다.
  먼저 잰다(파이프라인 만들기 시간 로그). 크면 리소스 다시 읽기 때 자주 쓰는 조합을 미리 만든다. 작거나 드라이버 쪽이면 Known-Limitations 에 적고 끝.
- **코드 편집기 작은 창**: 손 시험에서 긴 줄은 Shift+휠로 해결. 머리줄(제목·저장·닫기)과 바닥줄이 아주 좁은 창에서 겹치는지 GT 로 한 번 본다.

**한 일(2026-12-07)**
- fill: 크기가 auto 인 행·열은 fill 자식을 내용 크기로 잰다(`intrinsicOuterW`, 세로는 auto 높이 열의 `height="fill"`). 나눌 때는 내용 크기를 바닥으로
  삼고 남는 것을 무게대로(CSS 의 min-width: auto), 모자라면 내용에 비례해 줄인다(`fillWithFloors`). 크기가 정해진 행은 지금처럼 무게대로만.
  시험 `LayoutEngineTest` 두 개.
- VS Code 확장 0.2.0(package.json·lock).
- Vulkan: 먼저 재기로. 새 둥근 모양·필터 조합을 만든 프레임이 250ms 를 넘으면 `slow frame: … ms while building N new shader variant(s) (백엔드)`
  를 남긴다(처음 8번). 다음 손 시험에서 Vulkan 로그로 정한다(크면 미리 만들기·비동기, 작으면 Known-Limitations).
  - 손 시험(2026-12-08, NeoForge·Vulkan·RTX 5060 Ti): 렉을 느끼지 못했고 로그에는 `slow frame: 254 ms … 1 new shader variant(s) (Vulkan)` 한 번뿐.
    작다고 보고 고치지 않는다(로그는 남겨 둔다). 다시 크게 보이면 그때 미리 만들기.
- 손 시험 중 발견: NeoForge 에서 VS Code 의 "Minecraft 연결" 이 `ECONNREFUSED 127.0.0.1:<포트>` 를 되풀이. NeoForge 는 게임을
  `-Djava.net.preferIPv6Addresses=system` 으로 띄워 `InetAddress.getLoopbackAddress()` 가 `::1` 이 되고, 브리지가 IPv6 에만 열렸다
  (확장은 127.0.0.1 로 붙는다). `BridgeServer` 를 IPv4 127.0.0.1 로 못박고, core 테스트 JVM 도 같은 옵션으로 돌린다.
- 코드 편집기: 좁은 창에서 제목을 단추 앞까지 줄이고(바뀜 표시 `●` 는 남김), 바닥줄 위치 글을 창 안으로 줄이며, 알림은 자리가 있을 때만.
  시험 `EditorCodeTest.narrowWindowKeepsTheTitleOffTheButtonsAndTheStatusInside`.

## F12e code-issues 에 남은 것(선택)

| 항목 | 남은 것 | 추천 |
|---|---|---|
| 8.11-3 NeoForge 화면 층 Esc | 다른 모드가 팩 화면을 층으로 올린 채 Esc 로 닫는 경우. 층을 여는 모드가 있어야 손 확인 가능 | 그런 모드를 찾으면 확인, 아니면 그대로(위키 한계에 있음) |
| 8.12-6 노드 예산 | 예산에 걸린 `<for>`/`<if>` 는 `update()` 때만 다시 채워진다 | 그대로(정함) |
| 8.12-10 셰이더 변형 컴파일 | 둥근 모양·필터 값을 F10f 의 값 버퍼(`PackShaders`)로 옮겨 변형 컴파일을 없앤다 | F12d 의 Vulkan 측정 결과가 크면 함께 |
| 8.14-10 덮개·툴팁 순서 | `<mod-widgets>` 를 대화상자에 처음 놓을 때 한 프레임, `<scroll>` 밖으로 밀린 `<mod-widgets>` | 작게 고침 |
| 8.14-15 불안정한 GameTest | `stalePlacement`, `selectOverSlots`, `activeEffectsShownOnce` 가 가끔 한 번 실패 | 원인 찾기(대기 조건) |
| 8.14-16 컨테이너 감시·글 입력 | 자식 화면 동안의 감시, 연결 칸·`<number>` 의 IME 조합창 | IME 조합창만 |
| 8.16-7 브리지 줄 상한 | 응답 판정(줄 끝 `"id":N}`), 큰 응답 하나, `lang` 줄이기 | 그대로(정함) |

**한 일(2026-12-08)**
- 8.14-16 조합창: `UiScreen` 의 `preeditUpdated` 가 컨테이너 화면과 같은 순서(편집기, 문서 입력 칸, `vanilla-input` 원래 화면, 연결 칸, 바닐라)로 보낸다.
  `<number>` 도 캐럿을 알린다(값 글자 끝, 읽기 전용이면 글 입력을 켜지 않는다). 시험 `BuiltinWidgetsTest.numberReportsACaretForTheImeWindow`,
  GT `imePreedit`(`<number>`), `hudChatAdvancements`(대체한 채팅의 조합창).
- 8.14-15: `activeEffectsShownOnce` 는 효과 입자가 원인(입자 없이 준다), `selectOverSlots` 는 바닐라 더블 클릭 경계(두 누름 사이 10틱).
- 8.14-10: `<mod-widgets>` 가 맡을 위젯을 배치로 고른다(`ShadowScreen.expectPlacements`). 덮개 층의 첫·끝 프레임, 스크롤 밖으로 밀린 자리. GT `placedTwinFollowsDocument` (3).
- 나머지(8.11-3, 8.12-6, 8.12-10, 8.16-7)는 표의 추천대로 그대로.

## 정할 것

| 번호 | 질문 | 추천 |
|---|---|---|
| D41 | 월드 저장소 자리 | **정함(2026-12-07, 사용자, 추천대로): 싱글은 세이브 폴더 안, 멀티는 `config/…/storage/world/<서버 키>/`**(월드와 함께 복사되게. 멀티는 클라이언트에 둘 수밖에 없다) |
| D42 | 모드(Java)가 팩 없이 쓰는 월드 저장소 | **정함(추천대로): `UiApi.worldData(modId)` 를 둔다**(모드 id 마다 파일 하나, 같은 자리 규칙) |
| D43 | 더블 클릭 모으기의 범위 | **정함(추천대로): 같은 문서의 `pickup="true"` 칸 전부**(바닐라도 메뉴 전체에서 모은다) |
| D44 | 끌어서 나누기를 스크립트가 막는 방법 | **정함(추천대로): 새 이벤트 `slotdrag`(취소 가능)**, 더블 클릭은 `slotclick` 의 `detail: 2` |
| D45 | 스크립트 팩 경로를 허용할 범위 | **정함(추천대로): `<image src>` 만**. 스타일 `url()` 은 값이 상속·변수로 퍼져 검사가 복잡하므로 뒤로 |
| D46 | VS Code 확장 버전 | **정함(추천대로): 확장이 바뀐 릴리스마다 올린다**(다음은 0.2.0) |

## 진행
- [x] F12a(2026-12-07)  - [x] F12b(2026-12-07)  - [x] F12c(2026-12-07)  - [x] F12d(2026-12-07, Vulkan 은 손 시험 로그 대기)  - [x] F12e(2026-12-08)

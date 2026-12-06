# F11 계획 (2026-12-02)

> 이 문서가 기준 계획이다. 구현 중 설계가 바뀌면 코드보다 먼저 이 문서를 고친다. [code-fix-plan.md](code-fix-plan.md) 의 F10 다음 단계.
> 범위: beta.5 뒤 사용자 요청 다섯 가지 + 남은 것 정리(code-issues 8.10~8.16 대조, F10 작은 항목 확인, F10f 에서 미룬 것).

## 묶음

| 단계 | 묶음 | 크기 | 테스트 |
|---|---|---|---|
| F11a | 남은 것 대조(코드는 바꾸지 않음) | M | — |
| F11b | CONTRIBUTING.md | S | — |
| F11c | slide_menu 설정 버튼 | S | GT `SlideMenu` |
| F11d | 인게임 텍스트 편집 마우스 | M | GT `Editor`, 단위 |
| F11e | `<item-grid items>` 의 `slotclick` 에서 든 아이템·누른 칸 조작 | M | core 단위, GT `InventoryWidgets` |
| F11f | F11a 에서 남은 버그 고치기 | M~L | 항목마다 |
| F11g | F10f 에서 미룬 것(셰이더 오류 → VS Code, 애드온 패키지 옮기기) | M | vscode `npm test`, 묶음 jar 검사 |
| F11h | 위키 미리보기 이미지(일반 월드) | M | GT `WikiShots`(이미지만 만든다) |

순서(추천): F11a → F11b → F11c → F11d → F11e → F11f → F11g → F11h. 위키 이미지는 UI 가 바뀐 뒤에 찍어야 다시 찍지 않으므로 마지막.
릴리스(추천): F11 전부 뒤 1.0.0-beta.6.

## F11a 남은 것 대조

코드는 바꾸지 않고, 지금 코드와 대조해 `docs/code-issues.md` 에 표시만 한다(`— 고침(<커밋>)`, `— 이미 해결(<단계>)`, `— 남음`, `— 버림(이유)`). 결과로 F11f 의 목록을 만든다.
- **8.10~8.16**(F3~F9 마지막 리뷰에서 남긴 것): "고침" 표시가 없는 항목 약 70 개. 일부는 F10(특히 F10e·F10d)에서 함께 풀렸을 수 있다.
- **F10 작은 항목**(진행 기록에 흔적이 없는 것):
  - D21 `6-https-size`: https 크기 상한이 확장자가 아니라 태그를 따르는가(`<audio src="https://….webm">`).
  - D23 `6-editor-scripts`: 위키 문장("편집 캔버스에서는 스크립트가 돌지 않고, 원래 화면 스크립트는 계속 돈다")이 들어갔는가. 지금 In-Game-Editor 쪽에는 없다.
  - `7-remote-media-javadoc`, `7-media-players-javadoc`, `7-wrapper-comments`: 주석·javadoc.
  - 확인됨(남길 것 없음): D24(`&#10;`, 위키 UIML·한계), D29(Ctrl+B, 위키 에디터·한계), 8.6-10(F10b).

## F11b CONTRIBUTING.md

저장소 맨 위 `CONTRIBUTING.md`(영어) + `docs/CONTRIBUTING-ko.md`(한국어, D40). 내용:
- 모듈 구조(`api`, `core`, `backend-mc26`, `fabric`, `neoforge`, `script-graal`, `shader-glsl`, `shaded-jaad`, `vscode`, `wiki`)와 각 모듈의 라이선스(본체 Apache-2.0, `shader-glsl` AGPL-3.0).
- 빌드: JDK 25, `./gradlew build`, 애드온 `bundleJar`, vsix `npm run package`.
- 테스트: core 단위 `:core:test`, 애드온 `:script-graal:test`·`:shader-glsl:test`, GameTest 한 개 `-PgameTests=Name`(고치는 동안), 전체 GameTest(끝날 때 한 번), 서버 스모크
  `:fabric:runServerSmoke :neoforge:runServerSmoke`, VS Code `cd vscode && npm test`. TagSpecs 를 바꾸면 `:core:generateUimlSchema` 로 XSD 를 다시 만든다.
- 코드 스타일: 들여쓰기 4칸, 한 줄 160자 안팎, 주석·javadoc 은 이유를 쓴다(무엇은 코드가 말한다). 사용자에게 보이는 글은 언어 파일(`en_us`·`ko_kr` 둘 다)에.
  26.x 는 난독화가 없어 리플렉션은 이름으로 하되 실패하면 한 번 경고하고 기능을 끈다. 새 Minecraft API 를 쓰기 전에 javap 로 시그니처 확인.
- 문서: 기능을 바꾸면 위키 영어·한국어(`wiki/X.md`, `wiki/ko/X-ko.md`)를 같은 커밋에. 설계가 큰 것은 `docs/*-plan.md` 를 먼저 고친다.
- 커밋·PR: 기능 브랜치 → `develop` PR → 릴리스 때 `develop` → `main`. 커밋 제목은 `feat(범위): …`·`fix(범위): …`·`docs(…)`·`test(…)`·`chore(…)` 꼴.
- 이슈 신고 방법(로그 위치, 오류 화면 복사).

## F11c slide_menu 설정 버튼

slide_menu 팩(`better_uiux:slide_menu`)의 왼쪽 레일 하단, 나가기 버튼(`rail-btn exit`) 바로 위에 **Better UI/UX 설정** 버튼.
- 누르면 설정 화면(`ConfigScreen`)을 연다. 부모는 지금 일시정지 화면(닫으면 돌아온다). 새 내장 액션 `better_uiux:open_config` 를 둔다(다른 팩도 쓸 수 있게, 위키 액션 목록).
- 아이콘: 레일의 다른 아이콘과 같은 모양(12px). 지금 아이콘들의 출처(`assets/img`, 라이선스 표기)와 같은 세트의 설정(톱니) 아이콘을 쓴다 — 출처를 확인하고, 받아야 하면 받기 전에 사용자 확인.
- 툴팁·내레이터 이름은 언어 파일(`slide_menu.settings`).
- 테스트: GT `SlideMenu` 에 버튼이 나가기 위에 있고 누르면 설정 화면, Esc 로 일시정지로 돌아옴.
- 결과(2026-12-05): 아이콘은 받지 않고 모드 아이콘의 창·커서 모양을 레일 아이콘(Remix 꼴, 흰 단색 64px)처럼 그려 만들었다(`art/icon/make_settings_icon.py` → `uiux-settings.png`, 우리 것이라 출처 표기 없음). GT `SlideMenu` 통과.

## F11d 인게임 텍스트 편집 마우스

사용자 보고: "인게임 텍스트 에디터가 vim 처럼 키보드 조작으로만 된다". 대상은 **인게임 코드 편집기**(`CodeEditorOverlay`, D35). 코드상으로는 클릭(캐럿), 끌기(선택),
더블 클릭(낱말), 휠을 받고 위키에도 그렇게 적혀 있으므로, 먼저 실제 마우스 입력(GameTest 의 실제 커서·단추)으로 재현해 어디서 끊기는지 찾는다
(호스트 화면이 마우스를 코드 편집기에 넘기는지, 좌표·GUI 배율, 스크롤 뒤 줄 계산 등).
- 할 일: 클릭으로 캐럿, 끌기 선택(화면 밖으로 끌면 스크롤), 더블 클릭 낱말·세 번 클릭 줄, Shift+클릭 선택 넓히기, 휠·스크롤 막대 끌기,
  오른쪽 클릭 메뉴(잘라내기·복사·붙여넣기·모두 선택). 키보드 동작은 그대로.
- 테스트: GT `Editor` 에 실제 마우스 입력으로 캐럿·선택 확인(GUI 배율 2·3), 단위로 좌표 → 줄·열 변환.
- 결과(2026-12-05): 원인은 `CodeEditorOverlay.mousePressed` 가 영역을 뒤에서부터 보다가 화면 전체를 덮는 첫 영역(action 없음, 처음 만들 때부터)에서 멈춰 본문 클릭이 닿지 않은 것.
  누를 것(action 있는 영역)만 먼저 받게 고치고, 세 번 클릭·Shift+클릭·옆으로 끌기·스크롤 막대·오른쪽 클릭 메뉴를 더했다. GT `Editor`(배율 1·2·3 실제 마우스), 단위 `EditorCodeTest.mouseDrivesTheCodeEditor`.

## F11e `slotclick` 에서 든 아이템·누른 칸 조작

지금 `items="{binding}"` 칸을 누르면 `slotclick`(`index`, `button`, `shift`, `item`)만 오고, 목록을 바꾸려면 `document.data` 를 통째로 다시 넣어야 한다.
요청: 이벤트 안에서 **마우스에 든(집은) 아이템**과 **누른 칸의 아이템**을 바로 조작.
- **D36(추천 a)**: 마우스에 든 아이템이 무엇인가.
  - (a) **문서마다 가상 커서**(데이터 아이템): 게임 인벤토리와 상관없는 "든 아이템" 을 문서가 가진다. 마우스에 바닐라처럼 그리고(개수·장식), 데이터 칸끼리 집고 놓기를
    스크립트·Java 가 한 줄로 쓴다. 서버 권한·복제 문제가 없다(게임 인벤토리를 건드리지 않음).
  - (b) 플레이어의 실제 커서 아이템(`inventoryMenu.getCarried()`): 데이터 칸이 게임 아이템과 섞여 복제·소실 위험이 크고 서버 확인이 필요하다. 추천하지 않음.
- API(a 기준):
  - 스크립트: `e.carried`(지금 든 것, 없으면 null), `e.setCarried(item|null)`, `e.setItem(item|null)`(누른 칸의 목록 원소를 바꾼다 — `items` 바인딩이 가리키는 목록을 고쳐
    다시 그린다), `document.slotCursor`(이벤트 밖에서도 읽고 쓰기). 아이템 값은 지금과 같은 꼴(id 글자, `{id, count, name, enchanted, damage}`, null).
  - Java: `UiEvent` 의 `carried()`, `setCarried(Object)`, `setItem(Object)`, `UiDocument.slotCursor()`/`setSlotCursor(Object)`.
  - **D37(추천: 넣는다)**: 스크립트 없이 바닐라처럼 집고 놓는 기본 동작 `<item-grid items="{…}" pickup="true">`(좌클릭 집기·놓기·바꾸기, 우클릭 하나·절반, Shift 는 이벤트만).
    기본 동작은 `slotclick` 뒤에 돌고 `preventDefault()` 로 막는다. 같은 문서의 데이터 칸끼리만 오간다.
- 커서 그리기: 문서에 커서 아이템이 있으면 마우스에 그리고, 칸 툴팁은 감춘다(바닐라와 같다). 화면이 닫히면 커서는 비운다(되돌리기는 스크립트 몫, 위키에 적는다).
- 테스트: core 단위(커서·setItem 이 목록 경로를 고침, 바인딩 다시 그리기), GT `InventoryWidgets`(스크립트로 집고 놓기, `pickup="true"` 로 바꾸기, 게임 인벤토리는 그대로).
- 결과(2026-12-06): 계획대로. `slotclick` 은 이제 취소할 수 있다(`pickup` 기본 동작). Java 처리기는 `UiEvent.preventDefault()`. 단위 `SlotCursorTest`(core), `SlotClickScriptTest`(script-graal),
  GT `InventoryWidgets.pickupCells`(실제 마우스, 커서 그리기 스크린샷), VS Code 타입 `SlotClickEvent`·`document.slotCursor`.

## F11f 남은 버그 고치기

F11a(2026-12-05, [code-issues 8.17](code-issues.md))가 "남음" 으로 남긴 것을 영역별로 묶어 고친다(묶음마다 리뷰 → 고치기 → 마지막 리뷰).

| 묶음 | 항목 |
|---|---|
| f1 스크립트·보안 | 8.10-1 내장 팩 modules 필터, 8.10-2 컴포넌트 script 출처, 8.10-3 style 바인딩 `url()`, 8.14-14 안내 문구 |
| f2 서버 동기화 | 8.10-4 `server` 필드, 8.10-5 `openUis`, 8.10-6 resync 경쟁, 8.16-2 `set` 답 |
| f3 입력·화면 | 8.11-1 누름 취소(`pointercancel`), 8.11-2, 8.11-5, 8.11-6, 8.11-7, 8.14-3 휠 기준(정할 것), 8.14-4, 8.14-10, 8.14-12, 8.14-16 |
| f4 스타일·그리기 | 8.12-2 `!important`, 8.12-4, 8.12-6, 8.12-7, 8.14-5, 8.14-6, 8.14-11, 8.14-17, 8.15-3, 8.15-4, 8.15-5, 8.15-6, 8.15-8. 선택: 8.12-10(둥근 모양·필터 값을 F10f 의 값 버퍼로) |
| f5 에디터·브리지 | 8.10-7, 8.12-3, 8.13-1, 8.13-2, 8.13-3, 8.16-7 |
| f6 미디어 | 8.10-10, 8.12-8, 8.12-9, 8.12-11, D21 |
| f7 작은 것·테스트·문서 | 8.10-8(테스트), 8.10-9, 8.11-4, 8.11-10, 8.12-15, 8.13-6, 8.14-13, 8.14-15 불안정 GT, 8.16-5, D23, javadoc 세 항목 |
| 손 확인 | 8.11-3 NeoForge 화면 층, 8.11-11(a) NeoForge HUD 키, 8.12-13 FFmpeg 준비 전환·서버 스크립트 |

묶음 순서(추천): f1 → f2 → f3 → f4 → f5 → f6 → f7. 손 확인은 beta.6 전에 Prism 에서 한 번에.
- 손 확인 — 됨(2026-12-06, Prism NeoForge + `neoforge/run` 개발 서버): 셰이더 애드온, 셰이더 오류 위치, 서버 정지(월드 두 개 오가기), slide_menu 설정 버튼,
  코드 편집기 마우스, `pickup`·`slotclick`, HUD Alt+클릭·휠, FFmpeg 준비 전환, 서버 스크립트 미디어 src, OpenGL·Vulkan 그리기. 8.11-3(화면 층)은 층을 여는 다른 모드가 있어야 해 못 봄.
  손 확인에서 고친 것: 오류 창 경로를 가운데 줄이기(파일 이름·줄 번호 남김), 코드 편집기 Shift+휠·가로 휠 가로 스크롤(처음엔 Shift 를 누른 채면 반복해
  들어오는 Shift 키가 커서 보이기로 화면을 되돌렸다: 처리 안 한 키는 이제 화면을 옮기지 않는다. Shift 중에는 세로 값만 본다), 편집기 배경 불투명, 위키에 `slotclick` 의 `button` 번호(DOM: 2 = 오른쪽).
- beta.6 뒤로(사용자, 2026-12-06): 월드별 저장소(`worldStorage`·Java `doc.worldData()`: 싱글은 세이브 폴더 `<world>/better-uiux/<pack>.uidat`,
  멀티는 `storage/world/<server>/`, 월드 밖에서는 null, 들어가고 나갈 때 `storage` 이벤트)와 `pickup="true"` 의 끌어서 나누기·더블클릭 모으기를 함께 한다.
  스크립트가 `<image>` 의 `src` 에도 문서 팩 안 경로를 쓸 수 있게 한다(지금은 텍스처 id·스프라이트만. `<video>`/`<audio>` 와 같은 규칙: 원격·다른 팩은 막고,
  서버 화면은 `file:` 도 막는다. 9b 에서 문서대로 막힌 것을 보고 정함).

## F11g F10f 에서 미룬 것

1. **셰이더 컴파일 오류 → VS Code 진단**: 게임이 셰이더 오류(파일·줄·문구)를 브리지(`live.js` 연결)로 보내고, 확장이 그 파일의 진단으로 보인다(파일을 고치면 지운다).
   브리지 메시지 하나 더함(이전 판 확장은 모르는 메시지를 무시하는지 확인).
   — 됨(2026-12-06): 새 메시지 없이 기존 `diagnostics` 를 쓴다. 셰이더 오류 진단에 셰이더 파일의 절대 경로·제작자 줄(`SourcePos`)을 달고(`ShaderDraws.reportShader`, `UiPacks.assetFile`),
     `GameBridge.item` 이 이미 절대 경로인 파일을 `absolute` 로 보낸다. 확장은 바꾸지 않음(절대 경로면 어느 파일이든 보인다). zip·jar 팩 안의 셰이더는 파일이 없어 오류 화면에만. 심각도는 경고 유지(오류면 개발 모드 오류 화면이 막는다). GT ShaderProto 가 위치 검사.
2. **애드온 패키지 옮기기**: `shader-glsl` 묶음 jar 안의 glsl-transformer·ANTLR·commons-collections4 클래스를 우리 패키지 아래로 옮긴다(다른 모드가 같은 패키지를
   가질 때 NeoForge 의 "같은 패키지 두 모듈" 오류, Fabric 의 다른 판 충돌 방지). **D39(추천: Gradle Shadow 플러그인의 relocate)** — 빌드 플러그인을 새로 받는다.
   대안: 직접 ASM 으로 옮기기(플러그인 없음, 코드가 늘어남). 옮긴 뒤 묶음 jar 의 클래스가 `dev/magyul/betteruiux/shader/` 아래에만 있는지 빌드에서 검사(script-graal 처럼).
   — 됨(2026-12-06): `bundleJar` 가 Shadow(shaded-jaad 와 같은 9.6.1, 새로 받지 않음)의 `shadowJar` 로 세 라이브러리를 `dev.magyul.betteruiux.shader.lib.*` 로 옮기고,
     그 밖의 클래스가 있으면 빌드가 멈춘다. `bundleTest`(check 에 걸림)가 옮긴 jar 로 단위 시험을 다시 돌린다(원래 jar 가 섞이면 멈춤).
     묶음을 mods 로 넣은 GT ShaderProto(`-PscriptFromMods`, build/gametest-mods) 통과. NOTICE 에 commons-collections4·옮김 안내.

## F11h 위키 미리보기 이미지

위키 쪽마다 맨 위에 그 기능을 보여 주는 그림. 평지가 아니라 **일반 월드**에서 찍는다(보는 사람에게 실제 게임처럼).
- **D38(추천: GameTest 로 자동)**: 고정 시드·좌표·시각·날씨의 일반 월드를 만들어 기능별 화면을 찍는 GT `WikiShots`(평소 GameTest 에서는 건너뛰고 `-PgameTests=WikiShots`
  로만). UI 가 바뀌면 다시 돌려 같은 구도로 다시 찍는다. 대안: 손으로 찍기(구도는 좋지만 다시 찍기 어렵다).
- 찍을 것(안): Home(slide_menu 일시정지 + 월드), Replacing Vanilla Screens(대체한 타이틀·옵션·인벤토리·상자 꾸미기 모드), HUD, Images-Video-Audio(영상·컨트롤),
  Shaders(shader_demo), In-Game Editor(F8 편집 중), Error Overlay, Built-in Tags(api_demo 의 위젯들), MC Viewer, Server Sync(서버 화면), Configuration(설정 화면).
- 이미지: `wiki/images/<쪽>-<이름>.png`, 1280x720 으로 줄이고 PNG 최적화(한 장 300KB 안팎 목표). 영어·한국어 쪽이 같은 그림을 쓴다(글자가 든 그림은 영어 UI 로).
- 시드·좌표: 숲·물가·마을이 보이는 곳을 한 번 고른다(D38 에서 함께 정해도 된다).
- — 됨(2026-12-06): GT `WikiShots`(이름으로 고를 때만 돈다: 전체 실행의 진입점 목록에서 빠짐, 영어 UI 자동). 시드 1234567, 첫 마을(608, -240) 남쪽 40 블록·12 블록 위에서
  북쪽(yaw 180, pitch 20), 시각 1000·맑음, 서바이벌 비행, GUI 배율 3. 12 장: Home(slide_menu), Replacing-Vanilla-Screens(타이틀·인벤토리·상자), HUD, Images-Video-Audio,
  Shaders, In-Game-Editor, Error-Overlay, Built-in-Tags, MC-Viewer, Configuration. 1280x720 으로 줄인 뒤 256 색(median cut + 반 세기 디더링) PNG, 장당 약 170~490KB(합 3.4MB).
  Server-Sync 는 뺐다(전용 서버·EULA 가 필요). 위키 EN·KO 쪽 맨 위(컨테이너는 그 절)에 넣음. 찍다가 본 것: 너비가 auto 인 `<row>` 안의 `width="fill"` 끼리는
  행이 간격만큼으로 줄어 0 폭으로 겹친다(행에 `width="fill"` 을 주면 나눈다) — 기존 동작, 따로 볼 것.

## 정할 것

| 번호 | 질문 | 추천 |
|---|---|---|
| D35 | "키보드로만 되는" 인게임 텍스트 편집기는 어느 것인가 | **정함(2026-12-02, 사용자): 인게임 코드 편집기**(`CodeEditorOverlay`). 코드상 마우스를 받는데 실제로 안 되므로 먼저 실제 입력으로 재현해 원인을 찾는다 |
| D36 | `slotclick` 의 "마우스에 든 아이템" | **정함(사용자, 추천대로): (a) 문서마다 가상 커서**(게임 인벤토리와 따로) |
| D37 | 스크립트 없는 기본 집기·놓기 `pickup="true"` | **정함(추천대로): 넣는다**(`preventDefault()` 로 막을 수 있게) |
| D38 | 위키 이미지 찍는 방법 | **정함(추천대로): GameTest 로 자동**(고정 시드 일반 월드), 시드·좌표는 처음 한 번 고르기 |
| D39 | 애드온 패키지 옮기기 | **정함(추천대로): Gradle Shadow 플러그인 relocate**(새 빌드 플러그인 받기) |
| D40 | CONTRIBUTING 언어 | **정함(추천대로): 영어 `CONTRIBUTING.md` + 한국어 `docs/CONTRIBUTING-ko.md`** |

## 진행
- [x] F11a(2026-12-05, code-issues 8.17)  - [x] F11b  - [x] F11c  - [x] F11d  - [x] F11e  - [x] F11f(2026-12-06, f1~f7)  - [x] F11g(2026-12-06)  - [x] F11h(2026-12-06)

다음 단계: [f12-plan.md](f12-plan.md)(beta.6 뒤, 2026-12-07).

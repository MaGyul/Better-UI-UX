# UIML 언어 확장 계획 (검증 · 바인딩 · 반복/조건 · 컴포넌트 · 스키마)

> 상태: **1~7단계 모두 완료**(2026-11-17). 사용자 문서는 [uiml-reference.md](uiml-reference.md). 인게임 확인은 아래 "인게임 확인".

## Context

UIML 은 레이아웃·스타일(.uicss)·스크립트(.uijs)는 많이 갖췄지만 **마크업 언어 자체**는 초기 상태에 가깝다.

- **검증이 없다**: CSS 는 `unknown_property` + "혹시 'color'?" 경고가 있지만, UIML 은 모르는 태그·속성을 조용히 받아들인다.
  모르는 태그는 `LayoutEngine` 의 `default -> stack(...)` 으로 배치되고, `<lable>` 이나 `colour=` 같은 오타는 아무 표시 없이 무시된다
  (`better_uiux.xml.*` 경고 키는 `cycle`, `empty_document`, `text_children` 셋뿐).
- **바인딩은 이름 치환뿐이다**: `UiDocument.interpolate` 는 `{이름}`(`[A-Za-z0-9_.\-]+`)을 `bindingValues`(**문자열**)로 바꾼다.
  식·서식·조건이 없고, 값이 배열이나 객체여도 `String.valueOf` 로 뭉개진다.
- **반복/조건이 없다**: 목록 UI 는 스크립트가 `createElement` 로 줄을 만든다(`vanilla/assets/js/vanilla-list.uijs`, `advancements.uijs` 의 `make()` 도우미).
  [widgets.md](widgets.md) 의 "아직 없는 것"에도 `list`(데이터 바인딩 반복)가 있다.
- **스크립트가 바인딩 값을 줄 수 없다**: 값을 넣는 방법은 Java 의 `UiDocument.bind` / `UiApi.registerDataSource` 뿐이다.
  UI 팩(스크립트만 가진 쪽)은 `{이름}` 을 쓸 수 없고, 직접 DOM 을 고쳐야 한다.
- **컴포넌트가 약하다**: `UiExpander` 의 `<slot/>` 은 이름이 없어(`fillSlots` 가 모든 slot 에 같은 내용을 넣음) 머리글·본문·바닥글 같은 틀을 만들 수 없다.
  재사용은 `<use template="card">`, `<include src="card">` 처럼 이름을 문자열로 넘겨야 한다.
- **IDE 지원이 없다**: [uicss-reference.md](uicss-reference.md) 는 ".uiml 을 XML 로 연결하라"고만 안내한다. 자동 완성이나 검증은 없다.

목표: 위 빈틈을 **기존 문서와 호환되게**(지금 동작하는 .uiml 의 모양과 동작은 바뀌지 않게) 단계별로 메운다.

## 결정 (2026-11-17, 추천안으로 확정)

| # | 질문 | 추천안 | 대안 |
|---|---|---|---|
| D1 | 검증 경고를 언제 보일까 | 개발 모드(오류 화면 auto 조건)에서는 경고 배지, 아니면 로그만 | 항상 배지 / 로그만 |
| D2 | 텍스트 안 식 문법 | `{식}` 그대로(`{player.health / 2}`). 식으로 해석되지 않으면 **지금처럼 원문 유지** | `{= 식}` 처럼 표시를 붙인 것만 식 |
| D3 | 반복/조건 태그 이름 | `<for each="{목록}" as="q" key="{q.id}">`, `<if test="...">` / `<else-if>` / `<else>` | `<list>`, 속성식(`for="..."`, `if="..."`; Vue 의 v-if 처럼) |
| D4 | 양방향 바인딩 표기 | `value="{=config.volume}"`(쓰기 가능한 스크립트 데이터만) | 이번 범위에서 빼기 |
| D5 | 사용자 정의 태그 | `<import src="card.uiml" as="ui-card"/>` 다음에 `<ui-card title="Hi">` (이름에 `-` 필수, 내장 태그와 충돌 방지) | 하지 않고 `<use>` 유지 |

아래 설계는 이 결정을 기준으로 쓴다.

## 진행 상황

| 단계 | 내용 | 규모 | 상태 |
|---|---|---|---|
| 1 | 태그 메타데이터(`TagSpec`) + 모르는 태그/속성 경고 + 값 검사 | M | **완료** (2026-11-17) |
| 2 | 바인딩 원시 값 + 경로 접근 + 스크립트 데이터 API(`document.data`) | M | **완료** (2026-11-17) |
| 3 | `<if>`/`<else-if>`/`<else>`, `<for>` (런타임 구조 지시자) | L | **완료** (2026-11-17) |
| 4 | 바인딩 식 + 필터(`|`) + 클래스/스타일 바인딩 + 양방향 | M | **완료** (2026-11-17) |
| 5 | 이름 있는 slot + 사용자 정의 태그(`<import>`) | M | **완료** (2026-11-17) |
| 6 | XSD 스키마 생성 + IDE 연결 안내 | S | **완료** (2026-11-17) |
| 7 | 에디터 연동, 문서, 데모, 골든 테스트 정리 | M | **완료** (2026-11-17) |

1단계 구현 메모(계획에서 바뀐 점):
- 코드: `core/.../doc/{TagSpec,TagSpecs,UiValidator}.java`. `UiDocumentLoader.loadText` 에서 조립 다음에 돈다(`UiDocument.parse` 는 검사하지 않음).
- **CSS 속성은 모든 화면 태그의 XML 속성이다**(`StyleResolver` 가 속성을 스타일에 넣는다). 그래서 태그별 속성 목록에는 CSS 가 아닌 속성만 적고,
  `Stylesheet.KNOWN_PROPS` 에 있는 이름은 어느 태그에서든 받는다. `<label min="3">` 은 `min` 이 KNOWN_PROPS 에 있어 경고하지 않는다(계획의 예와 다름).
  CSS 속성의 값은 `Stylesheet.valueProblem`(= `PropValues.check`)으로, `anchor justify align align-self` 는 `TagSpecs.LAYOUT_VALUES`/`anchorOk` 로 검사한다.
- D1: `UiDiagnostic` 에 `lint` 를 더했다. `ErrorOverlay.messages`(비개발 모드 띠)가 lint 를 빼고, 개발 모드 오류 화면 배지와 `warnings()`(로그)에는 남는다.
- 백엔드 위젯(`rich-text mc-viewer mod-widgets item-slot item-grid player-model`)은 문서에 내장 태그로 안내되어 있어 `TagSpecs` 에 내장으로 둔다.
  모드는 `UiApi.registerWidget(tag, factory, TagSpec)` 로 설명을 더한다. 설명 없이 등록한 태그는 속성을 검사하지 않는다.
- 비슷한 이름 제안은 `Stylesheet.closest` 로 CSS 와 같이 쓴다(거리가 같으면 사전 순, 속성은 그 태그만의 속성을 먼저 본다).
- 검증: `UiValidatorTest` 12개. 기본 제공 .uiml 전부(`backend-mc26/src/main/resources` 아래 30여 개)가 경고 0개다. 고칠 오타는 없었다.

2단계 구현 메모:
- `UiDocument`: `bindingRaw`(Java 값 그대로), `scriptData`, `pathCache`. 공개 API `setScriptData/removeScriptData/data(path)`, `DATA_NAME`.
  변화 판정은 계획의 "얕은 equals" 대신 **지금처럼 `String.valueOf` 글자 비교**를 쓴다. Java 쪽이 같은 목록을 제자리에서 고쳐도 바뀐 것으로 잡힌다.
  3단계의 `structureDirty` 는 아직 없다(글자만 바뀌므로 `placeDirty`).
- Java 바인딩 값 자체의 글자는 예전처럼 `String.valueOf`(`20.0`)이다. 스크립트 데이터와 경로로 읽은 값만 `dataText`(정수는 `120`, 배열·객체는 JSON, null 은 빈 글자)를 쓴다.
- 경로: Map 키, List 번호, `length`. 리플렉션(getter/record)은 쓰지 않는다. 앞 이름은 있는데 경로가 없으면 빈 글자, 모르는 이름은 원문을 유지한다.
- Java 우선: 이름이 같거나 Java 이름이 앞부분(`coins.x`)이면 거부하고 이름마다 경고 한 번. 기본 제공 값은 `player.health` 처럼 점 든 이름 그대로 묶여 있다.
  그래서 `document.data.player = {...}` 는 받지만 `{player.health}` 는 계속 Java 값이다.
- JS: `30-dom.js` 의 `document.data` Proxy(+`set/get/has/delete/keys`). 대입할 때마다 바로 보낸다(프레임 묶음은 하지 않았다, 문서 잠금 아래 한 번 쓰기라 싸다).
  읽으면 얼린 복사본이 나오고, 제자리 수정은 `TypeError` 다. 브리지 `dataSet/dataRemove` → `ScriptDom.dataSet`(JSON 256KB, `Json.parse` 깊이 24).
- 검증: `BindingDataTest` 7개(core), `DocumentDataTest` 5개(script-graal).

3단계 구현 메모(계획에서 바뀐 점):
- 코드: `core/.../doc/{UiDirectives,BindExpr}.java`. **식 평가기(`BindExpr`)를 4단계에서 당겨 왔다**(`test` 에 필요). 4단계는 글자 안 식·필터·class 바인딩만 남는다.
- **범위 변수 대신 블록 별칭**: 펼칠 때 `{q.name}` 을 한 번 `{__uiux3.name}` 으로 바꿔 쓰고, 문서의 별칭표가 `__uiux3 → quests.4` 를 푼다
  (`UiDocument.aliases`, `resolve` 의 맨 앞). 그래서 `interpolate(String)` 의 시그니처나 화가·레이아웃 엔진을 고치지 않았다.
  순서가 바뀌면 별칭만 고친다. 경로가 아닌 식의 목록(`each="flag ? xs : ys"`)은 항목 값을 별칭에 그대로 넣고, 값이 바뀔 때마다 갱신한다.
- 표시(marker)는 트리에 남긴다(`LayoutEngine.isMeta`, `Selector.isMeta` 에 지시자 태그 추가). 계획의 "display: contents" 는 쓰지 않았다.
- 다시 펼치는 시점: `refreshBindings` 끝에서 `directives.update(dataVersion)`. `dataVersion` 은 Java 바인딩 글자·스크립트 데이터가 바뀔 때 는다.
  구조 변경은 `insertNode/removeNode` 로 하므로 `markDirty` 와 MutationObserver 알림이 그대로 된다.
- `test/each/key` 의 `<`, `&&` 는 `UiParser.escapeExpressionAttrs` 가 엔티티로 바꿔 읽는다(`<style>` 의 `&` 와 같은 방식).
- 지시자는 문서를 만들 때만 연결된다 → 스크립트가 `<for>` 등을 만들면 `SecurityError`(`ScriptDom.BAD_TAGS`).
- 경고(고아 `else`, 식 오류, 목록 아님, 상한, 겹친 key)는 `directiveWarning`(XML, 위치 포함). 문서를 만드는 동안 난 것은 첫 갱신 때 보낸다(파일 이름을 그때 안다).
- 에디터: 펼친 복사본은 틀의 `sourceIndex` 를 물려받는다. 선택·편집 연동은 7단계.
- 검증: `BindExprTest` 5개, `UiDirectivesTest` 12개(core), `DocumentDataTest` 에 스크립트 연동 1개.

4단계 구현 메모(계획에서 바뀐 점):
- 코드: `core/.../doc/{BindFilters,UiBindings}.java`, `BindExpr` 에 필터(`pipe`), `UiDocument.exprText/evaluate/writePath`.
- 글자 안 식: 경로가 아닌 `{...}` 는 `BindExpr` 로 읽어, **경로 중 하나라도 알려진 값일 때만** 계산한다(그 밖은 원문 유지). 결과는 `pathCache` 에 둔다.
- `class:`/`style:`/`bind:` 를 쓰려고 **파서를 네임스페이스 비인식으로** 바꿨다(`IS_NAMESPACE_AWARE=false`, 속성 이름은 `접두어:이름`).
  `xsi:noNamespaceSchemaLocation` 같은 이름도 접두어째 저장된다(작성 검사가 `xmlns*`, `xsi:*`, `bind:*` 를 받는다).
- 양방향은 계획의 "`{=경로}` 를 그대로 두기" 대신, 불러올 때 `bind:속성="경로"` 로 옮기고 **실제 속성에 값을 쓴다**
  (위젯·`:checked` 선택자·스크립트가 보통 속성처럼 본다). 쓰기는 `UiElement.setAttr` → `UiDocument.attributeWritten` → `UiBindings.written` → `writePath`
  (별칭을 풀고, 스크립트 데이터 안의 자리는 복사해서 바꾼다).
- 계획의 `document.data.addEventListener('change')` 는 만들지 않았다. 요소의 `change` 이벤트로 충분하다. 대신 `document.data` 읽기가 **문서에서 지금 값**을 가져오게 바꿨다(`dataGet/dataKeys`).
- 작성 검사: 모르는 필터, `style:모르는속성`. 비슷한 이름 제안의 편집 거리에 이웃 글자 맞바꿈을 넣었다(`widht → width`).
- 모드 API: `UiApi.registerFilter`.
- 검증: `AttrBindingTest` 7개(core), `DocumentDataTest` 에 양방향 1개.

5단계 구현 메모:
- 코드: `UiExpander.expandImports/importAll/expandComponent`, `fillSlots` 를 이름별로 나누게 고쳤다. 순서: include → import → template/use.
- `slot="이름"` 은 **그 이름의 `<slot name>` 이 있을 때만** slot 지정으로 본다. `<item-slot slot="0">` 이 내용으로 들어와도 깨지지 않는다.
- component 파일은 `load()`(include 와 같은 경로: 원문 위치 지움, 팩 상대 주소 풀기)로 읽고, 그 안의 include/import 는 그 파일 기준으로 먼저 푼다.
  `<style>`/`<link>` 는 파일마다 한 번 문서 앞쪽에 넣는다(문서의 시트보다 낮은 우선순위).
- 선언하지 않은 매개변수는 **작성 검사 경고(lint)**, 필수 매개변수 누락은 보통 경고.
- 기존 `config/better-uiux/ui` 폴더는 하위 폴더를 받지 않는다(`UiSources.validName`). component 를 폴더로 정리하려면 UI 팩을 쓴다.
- 검증: `ComponentTest` 5개.

6단계 구현 메모:
- 코드: `UimlSchema`(생성기, `main` 도 있다), Gradle `:core:generateUimlSchema` → `docs/schema/uiml.xsd`.
- 구조: 자식은 `xs:any lax`, 화면 태그는 CSS 속성 묶음(`attributeGroup css`) + `xs:anyAttribute skip`. 참/거짓·수·정수·열거형은 그 값 **또는 바인딩 패턴** `.*\{.*\}.*` 의 union.
  META 태그(script, link, slot, for, if …)는 선언한 속성만 받는다.
- **IDE 와 `class:` 접두어**: 네임스페이스를 아는 검사기(JDK, IDE)는 `class:low` 를 "선언되지 않은 접두어"로 거부한다.
  그래서 **`class.low` / `style.width` 점 표기를 같은 뜻으로 더했다**(게임은 둘 다 받는다). 문서에서 IDE 사용자에게 점 표기를 권한다.
- 검증: `UimlSchemaTest` 3개. 커밋된 파일 = 생성 결과(`-Pgolden.update=true` 로 다시 만듦), 스키마 컴파일, **기본 제공 .uiml 전부가 스키마를 통과**, 타입이 틀린 값은 거부.

7단계 구현 메모:
- 에디터: `UiNode.generated()` 표시(펼친 복사본). `LayoutQueries.displayChildren` 은 같은 틀의 둘째 줄부터 빼고(구조 트리에 하나),
  `PropertyModel` 은 펼친 요소의 속성 값을 틀의 원문(`XmlSource`)에서 보여 주며 "반복" 안내 행을 넣는다. 고치면 `sourceIndex` 로 틀의 원문이 고쳐진다.
  속성 행의 값 종류(참/거짓·수·열거형)는 표에 없으면 `TagSpecs` 를 따른다(예: `mc-viewer light`).
- 데모 중 드러나 더한 것: **`count[:필드]` 필터**, **괄호 안의 필터**(`(xs | count:'done') == xs.length`),
  **스크립트가 읽는 `data-*` 는 바인딩을 푼 값**(`ScriptDom.attr`; `<for>` 안 버튼이 자기 항목을 안다), `UiDocument.resolveText`.
- 데모: `uiux/api_demo/data.uiml` + `assets/components/quest-row.uiml`(import 컴포넌트, 이름 있는 slot, 양방향 체크박스, class.done) + `assets/js/data.uijs`.
  기본 제공 화면 작성 검사 테스트는 팩 화면을 게임처럼 팩 위치로 불러 상대 `<import>` 까지 확인한다. 스키마 검사를 통과하도록 기본 제공 파일은 점 표기(`class.done`)를 쓴다.
- 문서: `uiml-reference.md`(한 곳 요약), `widgets.md`/`scripting.md`/`uicss-reference.md` 에서 링크.
- 검증: `DataDemoTest` 3개(실제 데모 페이지를 데이터만으로 움직임), `EditorDirectivesTest` 3개.

### 인게임 확인 (2026-11-17, Fabric GameTest)
- `UimlBindingClientGameTest`(`-PgameTests=UimlBinding`): 데모 페이지를 GraalJS 를 켜고 진짜 마우스·키보드로 조작해 확인했다
  (onInit 의 document.data → 줄, 체크박스·입력 칸 양방향, Enter 제출, key 로 순서 뒤집기, data-id 삭제, <if>, 슬라이더 style/class, 에디터의 "반복" 행).
- 이 테스트로 **포커스가 있는 textfield 가 바깥에서 바꾼 value 를 무시하던 문제**(제출 뒤 칸 비우기)를 찾아 고쳤다(`BuiltinWidgets.TextField.sync`).
- 전체 GameTest 15개 통과. NeoForge 실기는 아직 확인하지 않았다.

새 위젯(`icon`, `textarea`, `number`, `toggle`, `keybind`, 가상 스크롤 `list`, 가로 `scroll`, `popover`/`toast`, `form`)은 이 계획 밖이다.
1단계의 `TagSpec` 이 생긴 뒤 위젯 하나마다 따로 진행한다(맨 아래 "이후" 참고).

## 설계

### 1. 태그 메타데이터 + 검증 (`core/.../doc/TagSpec.java`, `UiValidator.java` 신규)

**TagSpec** — 태그 하나의 설명. 검증(1단계), 스키마 생성(6단계), 에디터 자동 완성이 같이 쓴다.
```java
record TagSpec(String tag, Kind kind /* CONTAINER, LEAF, META(style/link/script/template...) */,
               Map<String, AttrSpec> attrs, boolean allowsText, String docKey) {}
record AttrSpec(String name, AttrType type /* STRING, NUMBER, LENGTH, BOOL, ENUM, COLOR, ACTION, SRC */,
                List<String> enumValues, boolean bindable) {}
```
- `TagSpecs`(정적 레지스트리): 내장 태그 전부를 등록한다. 출처는 `UiWidgets.BUILTIN` + `BuiltinWidgets` 가 읽는 속성(`attr("...")` 25종 내외) +
  레이아웃 속성(`x y width height anchor justify align gap fill`...) + 공통 속성(`id class style tooltip enabled visible onClick` 등).
  흩어진 문자열을 한 곳에 모으는 일이라 **처음에 전체 목록을 테스트로 고정**한다(BuiltinWidgets 가 읽는 속성이 spec 에 없으면 실패).
- 모드 위젯: `UiWidgets.register(tag, factory)` 는 그대로 두고, `register(tag, factory, TagSpec)` 오버로드를 더한다.
  spec 없이 등록한 태그는 **속성 검사를 건너뛴다**(경고 폭탄 방지).
- 항상 허용: `data-*`, `aria-*`, `vanilla*`(바닐라 연결), `xmlns*`/`xsi:*`(6단계 스키마 연결), 스크립트가 `setAttribute` 로 붙인 속성(검증은 불러올 때만).

**UiValidator** — `UiExpander.expandDiagnostics` 다음, 레이아웃 전에 트리를 한 번 돈다.
- 모르는 태그: `better_uiux.xml.unknown_tag` — "알 수 없는 태그 'lable' (혹시 'label'?)". 제안은 CSS 의 비슷한 이름 찾기(편집 거리)를 재사용한다.
- 모르는 속성: `better_uiux.xml.unknown_attr` — 태그별로 판단한다(`<label min="3">` 은 경고).
- 값 검사: ENUM, BOOL, NUMBER 만 검사한다(`anchor="centre"`, `enabled="no"`). `{...}` 바인딩이 든 값은 건너뛴다.
- 위치: `UiNode.sourceLine/sourceFile` 이 이미 있으므로 `UiDiagnostic.Kind.XML` WARNING + `SourcePos` 로 보고한다. 오류 화면의 코드 프레임이 그대로 보인다.
- 같은 (파일, 줄, 메시지)는 한 번만 보고한다(`Diagnostics` 의 중복 접기를 쓴다).
- `include` 로 들어온 노드는 원래 파일 위치로 보고한다(`sourceFile` 이 이미 그렇게 붙어 있다).

검증: `UiValidatorTest`(오타 제안, 모드 태그 spec 유무, data-* 허용, 바인딩 값 건너뜀).
기본 제공 .uiml 전부(`assets/better_uiux/ui`, `uiux/*`)를 불러 **경고 0개**인지 확인하는 테스트도 둔다. 이 과정에서 기존 파일의 오타가 드러나면 같이 고친다.

### 2. 바인딩 원시 값 + 스크립트 데이터 API

- `UiDocument`: `bindingValues`(String) 옆에 `bindingRaw`(Object)를 둔다. `refreshBindings` 는 원시 값을 보관하고,
  변화 판정은 **문자열 비교(스칼라)** 와 **얕은 equals(List/Map)** 로 나눈다. 목록이 바뀌면 `structureDirty` 를 켠다(3단계에서 사용).
- 경로 접근: `{quest.name}`, `{quests.0.name}`, `{quests.length}`. 맨 앞 이름은 바인딩 이름 중 **가장 긴 일치**로 찾고(`player.health` 같은 점 든 이름과 호환),
  나머지는 Map 키 / List 인덱스 / record·getter 로 따라간다(Java 리플렉션 없이 Map·List·`UiData` 인터페이스만 허용하는 쪽을 추천).
- 스크립트: `document.data` (스크립트 스레드 → JSON IPC → 문서 스레드).
  ```js
  document.data.quests = [{ id: 1, name: '나무 캐기', progress: 40 }];
  document.data.coins = 120;            // {coins} 가 바로 바뀐다
  document.data.set('shop.open', true); // 점 든 이름
  ```
  - 대입할 때마다 JSON 으로 직렬화해 보낸다(프레임마다 한 번으로 묶음). 크기 제한(예: 256KB)과 깊이 제한을 둔다.
  - Java 데이터 소스(`player.*`, 모드 값)와 이름이 겹치면 **Java 쪽이 우선**이다(덮어쓰려 하면 경고). 스크립트가 HUD 값을 속이지 못하게 한다.
  - 문서마다 따로이고, 문서를 닫으면 사라진다(영구 저장은 기존 `storage`).

검증: 경로 접근 단위 테스트, IPC 묶음 처리 테스트(`ScriptDom` 테스트 방식), 기존 `{t:키}`·바인딩 데모의 골든 출력이 그대로인지.

### 3. `<if>` / `<for>` — 런타임 구조 지시자 (`core/.../doc/UiDirectives.java` 신규)

`UiExpander`(불러올 때 한 번)와 달리 **데이터가 바뀔 때마다 다시 펼친다**.

```xml
<if test="{player.health} &lt; 6"><label class="warn" text="위험!"/></if>
<else><label text="괜찮음"/></else>

<for each="{quests}" as="q" index="i" key="{q.id}">
  <row class="quest"><label text="{i}. {q.name}"/><progress value="{q.progress}" max="100"/></row>
</for>
<for-empty><label text="퀘스트 없음"/></for-empty>   <!-- 목록이 비었을 때(선택) -->
```

- 구조: 원래 `<for>`/`<if>` 노드는 **틀(template)** 로 보관하고 화면 트리에서는 뺀다. 그 자리에 펼친 결과를 넣는다.
  레이아웃상 `<for>` 는 상자를 만들지 않는다(자식이 부모의 flow 에 바로 들어감, CSS `display: contents` 와 같음).
- 범위 변수: `as`/`index` 이름은 그 안에서만 보인다. 펼칠 때 자식 속성의 `{q.name}` 을 **그 자리에서 값으로 고정하지 않고**,
  노드에 범위(scope)를 붙여 `interpolate` 가 범위 → 문서 바인딩 순으로 찾게 한다. 그래야 항목 하나의 값만 바뀌어도 다시 펼치지 않고 글자만 바뀐다.
- `key`: 다시 펼칠 때 같은 key 의 노드를 **그대로 재사용**한다(포커스, textfield 입력, 진행 중인 transition, 스크립트가 쥔 참조 유지).
  key 가 없으면 인덱스로 맞춘다(문서에 안내).
- 다시 펼치는 시점: `refreshBindings` 에서 `each`/`test` 결과가 바뀐 지시자만 다시 펼친다 → 스타일 재해석 + 레이아웃.
  스칼라 글자만 바뀌면 지금처럼 `placeDirty` 로 끝난다.
- 상한: 한 `<for>` 최대 1,000개, 문서 전체에서 펼친 노드 최대 10,000개. 넘으면 자르고 경고한다.
- 스크립트 DOM: 펼친 노드는 일반 DOM 노드로 보인다(`querySelectorAll('.quest')`). 다시 펼칠 때 key 가 사라진 노드는 지워지며 `MutationObserver` 로 알린다.
  `<for>`/`<if>` 틀 자체는 DOM 에 `template` 처럼 보이게 할지는 구현하면서 정한다(기본: 보이지 않음).
- `UiExpander` 와의 관계: `${param}` 은 불러올 때, `{name}` 은 그릴 때 정해진다. `<template>` 안의 `<for>` 는 그대로 동작한다(확장이 먼저).
- `<else>`/`<else-if>`/`<for-empty>` 는 바로 앞 형제가 `<if>`/`<else-if>`/`<for>` 일 때만 유효하다. 아니면 경고한다(1단계 검증기에 규칙 추가).

검증: 펼치기·다시 펼치기·key 재사용 단위 테스트, 포커스 유지 테스트, 상한 테스트,
`HudDemoTest` 처럼 실제 문서를 불러 드로우 리스트 골든 비교(목록 0개 / 3개 / 바뀐 뒤).

### 4. 식 · 필터 · 클래스/스타일 바인딩 · 양방향 (`core/.../doc/BindExpr.java` 신규)

- **식 평가기**(Java, 작은 재귀 하강 파서). JS 를 쓰지 않는다. 스크립트가 꺼져 있어도 되고, 매 프레임 비용이 작다.
  - 지원: 숫자/문자열/`true` `false` `null`, 경로, `+ - * / %`, 비교 `== != < <= > >=`, `&& || !`, 삼항 `? :`, 괄호.
  - 미지원: 함수 호출, 대입, 객체/배열 만들기(필터로 대신한다).
  - 파싱 결과는 문자열별로 캐시한다(LRU).
- **호환 규칙**(D2): `{...}` 안이 식으로 파싱되지 않거나(`json='{"text":"Hi"}'`) 모르는 이름만 있으면 **지금처럼 원문을 그대로 둔다**.
  `test=`/`each=` 처럼 식이 필요한 지시자 속성에서만 실패를 경고한다.
- **필터**: `{player.health | round}`, `{coins | number}`, `{world.time | clock}`, `{name | upper}`, `{ratio | percent}`, `{x | default:'-'}`.
  내장 필터 10개 정도. 모드는 `UiApi.registerFilter(name, fn)` 으로 더한다.
- **클래스/스타일 바인딩**: `class:low="{player.health < 6}"`, `style:width="{xp}%"`.
  값이 바뀌면 클래스 집합만 다시 계산한다. 기존 동적 상태 규칙(`:hover`)처럼 그리기 속성만 바뀌면 다시 배치하지 않는다.
- **양방향**(D4): `<slider value="{=config.volume}"/>`, `<textfield value="{=draft}"/>`. 대상은 `document.data` 값만 된다
  (Java 데이터 소스는 읽기 전용이라 경고). 입력하면 데이터를 바꾸고, 스크립트에 `document.data.addEventListener('change', ...)` 로 알린다.

검증: `BindExprTest`(우선순위, 문자열 이스케이프, 0으로 나누기 → 빈 값, 원문 유지 규칙), 필터 테스트, 클래스 바인딩 + 상태 규칙 골든.

### 5. 컴포넌트: 이름 있는 slot + 사용자 정의 태그 (`UiExpander` 확장)

- **이름 있는 slot**: 틀에 `<slot name="header"/>`, 쓰는 쪽에서는 자식에 `slot="header"`. 이름 없는 `<slot/>` 은 나머지 자식을 받는다(지금 동작과 같음).
  `fillSlots` 를 "이름별 내용 묶기 → 이름 있는 slot → 기본 slot" 순서로 바꾼다.
- **사용자 정의 태그**(D5):
  ```xml
  <import src="components/card.uiml" as="ui-card"/>   <!-- 루트가 <component> 인 파일 -->
  <ui-card title="상점"><label slot="footer" text="..."/></ui-card>
  ```
  - 불러온 파일의 루트는 `<component>` 이고, 속성은 매개변수 기본값이다(`<template>` 과 같은 규칙). `required="title,icon"` 으로 필수 매개변수를 선언한다.
  - 펼치기는 `<use>` 와 같은 경로를 쓴다(새 메커니즘을 만들지 않는다). `as` 이름은 `-` 를 포함해야 하고 내장/모드 태그와 겹치면 오류로 처리한다.
  - `<component>` 안의 `<style>` 은 펼친 위치와 상관없이 문서에 한 번만 넣는다(파일별 중복 제거). `scoped` 는 이번 범위 밖이다.
  - 1단계 검증기는 `import` 로 등록한 태그를 알고 있는 태그로 본다. 그 태그의 속성은 component 의 매개변수와 `class`/`id`/`style` 이다.

검증: `UiExpanderTest` 에 이름 있는 slot, 기본 slot 남은 자식, import 순환, 필수 매개변수 누락 경고를 더한다.

### 6. XSD 스키마 (`./gradlew :core:generateUimlSchema`)

- `TagSpecs` 에서 `docs/schema/uiml.xsd` 를 만든다. ENUM 은 `xs:enumeration` 으로, 그 밖의 값은 문자열로 둔다(바인딩 `{...}` 때문에 엄격하게 막지 않는다).
  `processContents="lax"` 로 모드 태그와 사용자 정의 태그를 허용한다.
- 쓰는 법: `<screen xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:noNamespaceSchemaLocation="https://.../uiml.xsd">`.
  이 속성은 1단계에서 이미 허용 목록에 있다. IntelliJ / VS Code(Red Hat XML 확장)에서 자동 완성과 검증이 된다.
- 스키마가 `TagSpecs` 와 다르면 실패하는 테스트를 둔다(생성 결과 = 커밋된 파일).
- 이후: VS Code 확장(문법 강조, 스니펫, uicss/uijs 연결). 이 계획에는 넣지 않는다.

### 7. 에디터 · 문서 · 데모

- 에디터(`EditorController`/`XmlPatcher`): `<for>` 로 펼친 노드는 같은 `sourceIndex` 를 가진 복사본이다.
  - 화면에서 펼친 줄을 누르면 **틀 노드**를 고른다.
  - 펼친 첫 번째 줄에만 편집 핸들을 보여 준다.
  - `findBySource` 는 첫 번째 일치를 돌려주므로 복사본을 구분하는 표시(`generated`)를 노드에 더한다.
  - 속성 패널의 자동 완성은 `TagSpecs` 에서 가져온다. 지금은 따로 들고 있는 속성 목록을 옮긴다.
- 문서: 새 [uiml-reference.md](uiml-reference.md)(태그·속성·바인딩·지시자·컴포넌트를 한 곳에), [widgets.md](widgets.md)/[hud-and-images.md](hud-and-images.md)/[scripting.md](scripting.md) 에서 링크한다.
- 데모: `uiux/api_demo/` 에 `data.uiml`(document.data + for/if + 필터 + class 바인딩)을 더하고 `index.uiml` 에 링크를 건다.
- 바닐라 목록(`vanilla-list.uijs`)은 바닐라 위젯 연결(`VanillaBinding`)에 묶여 있어 **이번에는 바꾸지 않는다**. `advancements.uijs` 의 일부를 `<for>` 로 옮길 수 있는지는 3단계 뒤에 본다.

## 범위 밖 / 이후

- 새 위젯: `icon`, `textarea`, `number`, `toggle`, `keybind`, `color-input`, 가상 스크롤 `list`, 가로 `scroll`, `popover`/`context-menu`/`toast`, `form`.
  각각 `TagSpec` 을 같이 등록한다.
- 내레이터(화면 낭독) 연결: `aria-label`/`narration` 속성 → 마인크래프트 내레이터.
- 선언형 단축키 `<shortcut key="ctrl+s" onPress="...">`.
- 서버가 연 UI 의 데이터(`server:` 액션의 반대 방향, 서버 → `document.data`). [server-sync.md](server-sync.md) 와 따로 설계한다.
- `<style scoped>`, 컴포넌트별 스크립트.

## 위험

- **경고 폭탄**: 기존 사용자 팩이 비표준 속성을 메모처럼 쓰고 있을 수 있다 → 경고만 내고 동작은 바꾸지 않는다. 같은 경고는 한 번만 보이고, 개발 모드에서만 배지에 나온다(D1).
- **`{` 를 쓰는 기존 글자**: `rich-text json=`, 중괄호가 든 문구 → "파싱 실패나 모르는 이름이면 원문 유지" 규칙과 테스트로 막는다.
- **성능**: 바인딩마다 식을 평가한다 → 파싱 캐시를 두고, 값이 바뀐 지시자만 다시 펼치고, 상한을 둔다. 큰 `<for>` 는 이후 가상 스크롤 `list` 로 넘긴다.
- **에디터 혼동**: 펼친 복사본을 직접 고치면 저장할 때 사라진다 → 복사본은 틀 노드로 연결하고, 복사본을 고치려 하면 안내한다.

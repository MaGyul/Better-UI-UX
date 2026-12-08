[English](Java-API) · **한국어**

# Java API

자기 Fabric·NeoForge 모드에서 Better UI/UX 를 쓰려는 모드 개발자를 위한 문서다. 화면을 넣고, 열고, 버튼 누름에 답하고,
문서에 값을 대 주고, 태그와 스크립트 모듈을 더하고, 서버에서 화면을 다루는 방법을 다룬다.

API 는 로더 전용 타입이 없는 평범한 static Java 다. 주요 진입점은 다음과 같다.

| 클래스 | 쪽 | 용도 |
|---|---|---|
| `dev.magyul.betteruiux.mc26.UiApi` | 클라이언트 | 화면 열기, 액션·위젯·필터·데이터 소스·스크립트 모듈·문서 훅 등록 |
| `dev.magyul.betteruiux.core.doc.UiDocument`, `UiElement`, `UiEvent` | 클라이언트 | 불러온 문서: 바인딩, 찾기, 속성, 이벤트, 토스트, 폼 |
| `dev.magyul.betteruiux.core.script.api.ScriptModule`, `ModuleContext` | 클라이언트 | 스크립트가 `require('mymod:이름')` 으로 불러 쓰는 모듈 |
| `dev.magyul.betteruiux.mc26.sync.ServerSync`, `core.sync.ActionSchema` | 서버 | 플레이어에게 화면 열기, 플레이어별 값 설정, 버튼 동작 받기 |
| `dev.magyul.betteruiux.core.i18n.I18n` | 양쪽 | 문구 번역 |

모드는 0.1 버전이고 API 는 아직 굳지 않았다. 릴리스 사이에 이름이 바뀔 수 있다.
여기 없는 메서드(`UiApi.init`, `*Command` 메서드, `ServerSync.onJoin`/`tick`, `UiApi.fireOpened` 등)는 Better UI/UX 의 로더 연결 코드가 부르는 것이므로
모드에서 부르지 않는다.

## Better UI/UX 에 의존하기

아직 **Maven 배포물이 없다.** 로컬 jar 로 컴파일한다.

1. 저장소를 빌드하거나(`./gradlew build`) 릴리스에서 로더 jar 를 받는다.
2. 프로젝트의 `libs/` 에 복사한다.
   - 로더 jar(`fabric/build/libs/fabric-<버전>.jar` 또는 `neoforge/build/libs/neoforge-<버전>.jar`): `UiApi` 와 `ServerSync` 가 들어 있다.
   - `core/build/libs/core-<버전>.jar` 와 `api/build/libs/api-<버전>.jar`: 문서 모델과 그리기 인터페이스다.
     NeoForge jar 에는 `core` 와 `api` 클래스가 이미 들어 있다. Fabric jar 는 `core` 와 `api` 를 jar 안의 jar 로 담고 있어서 컴파일러가 보지 못한다.
3. compileOnly 의존성으로 걸고, 함께 실행하려면 개발 실행 폴더의 `mods/` 에 Better UI/UX 모드 jar 를 넣는다.

```kotlin
// build.gradle.kts
dependencies {
    compileOnly(files(
        "libs/better-uiux-fabric-1.0.0-beta.4.jar",   // 또는 NeoForge jar
        "libs/better-uiux-core-1.0.0-beta.4.jar",
        "libs/better-uiux-api-1.0.0-beta.4.jar",
    ))
}
```

모드 메타데이터에 의존성을 적는다. 모드 id 는 `better_uiux` 다.

```json
// fabric.mod.json
"depends": { "better_uiux": "*" }
```

```toml
# META-INF/neoforge.mods.toml
[[dependencies.mymod]]
modId = "better_uiux"
type = "required"      # 또는 "optional"
versionRange = "*"
ordering = "NONE"
side = "BOTH"
```

- **선택 연동**: Fabric 은 `"suggests"`, NeoForge 는 `type = "optional"` 로 적고, `FabricLoader.getInstance().isModLoaded("better_uiux")`
  또는 `ModList.get().isLoaded("better_uiux")` 로 확인한다. Better UI/UX 클래스를 쓰는 코드는 모두 별도 클래스에 두고 확인한 뒤에만 그 클래스를 불러온다.
- **클라이언트와 서버**: `UiApi` 는 클라이언트 클래스를 건드린다. 클라이언트 코드(Fabric `client` 진입점, NeoForge `Dist.CLIENT`)에서만 부른다.
  `ServerSync` 는 전용 서버와 통합 서버에서 써도 된다.
- 스크립트에는 별도의 스크립트 런타임 jar 가 필요하다([설치](Installation-ko)). 이 문서에서 스크립트 모듈을 뺀 나머지는 런타임 없이도 된다.

## 팩 넣기와 화면 열기

모드 리소스의 `src/main/resources/uiux/<폴더>/` 에 UI 팩(`manifest.json` 포함)을 두면 `<modid>:<폴더>` 로 불러온다.
구조, manifest, 경로는 [UI 팩](UI-Packs-ko#모드에서-팩-넣기)에 있다. 이 모드가 깔린 서버는 그 팩이 없는 클라이언트에게 팩을 보내 준다([서버 UI 동기화](Server-Sync-ko)).

```java
UiApi.open("mymod:shop");                    // manifest 의 entry(기본 index.uiml)
UiApi.open("mymod:shop/pages/buy");          // 팩 안의 화면(.uiml 은 빼도 된다)
UiApi.edit("mymod:shop");                    // 인게임 에디터와 함께 연다([editor] enabled 일 때)
UiApi.editor();                              // 화면 없이 에디터만
```

| 메서드 | 하는 일 |
|---|---|
| `open(String id)` | 화면을 연다. 팩 화면 `<ns>:<팩>[/<경로>]` 이나 `config/better-uiux/ui/<id>.uiml`. 아무 스레드에서나 불러도 되고 실제 작업은 클라이언트 스레드에서 한다. Better UI/UX 가 초기화되기 전이면 `IllegalStateException` |
| `edit(String id)`, `editor()` | 같은 것에 [인게임 에디터](In-Game-Editor-ko)를 켠다 |
| `current()` | 지금 열린 화면의 문서. 없으면 `null`. 일반 UI 화면뿐 아니라 대체된 컨테이너 화면(인벤토리, 상자, 화로 ...)의 문서도 포함한다 |
| `packs()` | 불러온 팩들(`UiPack`: `id()`, `kind()`, `manifest()`, `writable()`) |
| `reloadPacks()` | `/uiux packs reload` 처럼 팩을 다시 찾는다. 경고 목록을 돌려준다 |

없는 화면이어도 예외는 나지 않는다. 플레이어에게 오류 화면이나 채팅 메시지가 보인다. 서버가 보낸 팩(`server:…`)은 그 서버만 열 수 있다.

## 액션

액션은 문서가 `onClick`, `onChange`, `onSubmit` 에 적는 이름이다([UIML 레퍼런스](UIML-Reference-ko#이벤트와-액션)).

```java
UiApi.registerAction("mymod:buy", ctx -> {
    UiElement button = ctx.source();               // 액션을 일으킨 요소
    String item = button.attr("arg-item");         // 그 요소의 아무 속성
    ctx.document().toast("Bought " + item, "success", 2000);
});
```

```xml
<screen title="상점">
  <button text="칼 사기" onClick="mymod:buy" arg-item="sword"/>
  <button text="닫기" onClick="close"/>
</screen>
```

- `UiActions.Context` 는 레코드다: `document()`, `source()`, `action()`, 그리고 `serverUi()`(서버가 연 화면이면 true). 처리기는 클라이언트 스레드에서 돈다.
- 모드 id 를 앞에 붙인다(`mymod:buy`). 내장 id(`close`, `hello`, `report`, `better_uiux:…`)와 `script:…`·`server:…` 는 쓸 수 없고(스크립트, [서버 동작](#서버-api)),
  다른 모드가 이미 등록한 id 도 쓸 수 없다. 처리기를 바꾸지 않고 `IllegalArgumentException` 을 던진다. `UiActions.unregister(id, handler)` 는 등록한 그 처리기를 넘겨야 지운다.
- 서버가 연 화면에서는 허락하지 않은 모드 액션을 부르지 **않는다**: `UiApi.registerAction("mymod:buy", handler, true)` 로 허락한다. 막힌 액션은 문서에 경고를 남긴다.
  내장 `close` 는 늘 된다. 서버는 자기 화면에 아무 `onClick` 이나 쓸 수 있으니 서버가 불러도 되는 액션만 허락하고, 필요하면 `ctx.serverUi()` 로 구별한다.

## 문서 다루기

`onDocumentOpened` 는 문서가 만들어질 때마다 불린다. 화면 열기, 핫리로드, HUD, 대체한 바닐라 화면, 서버가 연 화면, 에디터가 모두 해당한다.
다시 읽으면 새 `UiDocument` 가 만들어지므로 값과 리스너는 여기서 붙인다.

```java
UiApi.onDocumentOpened((id, doc) -> {
    if (!id.equals("mymod:shop/index")) return;
    doc.bind("coins", () -> Wallet.coins());                  // 문서의 {coins}
    doc.set("shopName", "Village Shop");                      // 상수
    doc.on("#amount", UiEvent.Type.CHANGE, ev -> System.out.println(ev.target().attr("value")));
    doc.query("#title").addClass("open");
});

UiApi.onDocumentClosed((id, doc) -> {                         // 문서가 화면에서 내려갔다
    if (id.equals("mymod:shop/index")) ShopTimers.stop(doc);
});
```

`onDocumentClosed` 는 문서가 화면에서 내려갈 때 불린다: 화면이 닫히거나 다른 화면으로 바뀔 때, 핫리로드가 새 문서로 바꿀 때(옛 문서),
HUD 문서를 다시 읽거나 끌 때. `onDocumentOpened` 에서 붙인 것을 풀 때 쓴다. 하위 화면(옵션 등)을 열었다가 돌아오면 같은 문서가 다시 보이고,
이때 `onDocumentOpened` 는 다시 불리지 않는다.

id 는 정규화되어 온다. `mymod:shop` 은 `mymod:shop/index` 로 온다. 서버가 연 화면은 서버가 보낸 id 그대로다.
리스너는 클라이언트 스레드에서 첫 레이아웃 전에 불린다. 리스너에서 난 예외는 로그에 남고 다른 리스너는 그대로 불린다.

| `UiDocument` | 하는 일 |
|---|---|
| `bind(이름, Supplier<?>)` | `{이름}` 의 값. 문서를 그릴 때마다 읽는다. `List`·`Map` 값은 경로로 읽고 `<for>` 로 돌 수 있다([UIML 레퍼런스](UIML-Reference-ko#값-바인딩)) |
| `set(이름, 값)`, `unbind(이름)` | 상수 값, 값 지우기 |
| `bindJson(이름, Supplier<?>)` | `bind` 와 같고, JSON 배열·객체 모양 글자는 풀어서 경로와 `<for>` 에 쓸 수 있게 한다 |
| `query(선택자)`, `queryAll(선택자)` | CSS 선택자로 요소 찾기(없으면 `null` / 빈 목록) |
| `on(선택자, 종류, 처리기)` | 위임 리스너. 나중에 더해진 요소에도 맞는다. 떼는 `Runnable` 을 돌려준다 |
| `setVariable(이름, 값)` | 문서 전체의 CSS 변수(`var(--accent)`)를 바꾼다 |
| `resolveText(글자)`, `evaluate(식)` | `{t:키}`, `{이름}`, 식을 문서의 지금 값으로 푼다 |
| `toast(글자, 종류, ms)` | 오른쪽 위에 잠깐 뜨는 알림. 종류는 `info`, `success`, `warn`, `error` |
| `openPopover(el, x, y)`, `closePopover(el)` | `<popover>` 를 `for` 요소 옆에, 또는 `x, y` 를 주면 그 자리에 연다 |
| `formValues(form)`, `submitForm(form)`, `resetForm(form)` | `<form>` 값 읽기, 검사 후 보내기, 되돌리기([내장 태그](Built-in-Tags-ko#form)) |
| `focus(el)`, `focusedElement()`, `activate(el)` | 포커스 옮기기, 누른 것처럼 실행하기 |
| `narration(el)`, `setNarrator(consumer)` | 내레이터가 요소에 대해 읽을 글, 낭독을 받는 곳 |
| `close()` | 화면 닫기 |

`UiEvent.Type` 은 `CLICK`, `PRESS`, `RELEASE`, `HOVER_ENTER`, `HOVER_LEAVE`, `CHANGE`, `SLOT_CLICK`(`items` 로 채운 칸을 누름,
[내장 태그](Built-in-Tags-ko#스크립트java-가-채우는-칸)) 다. `UiEvent` 에는 `target()`, `currentTarget()`, `x()`, `y()`,
`button()`, `slot()`·`shift()`(`SLOT_CLICK`), `stopPropagation()` 이 있다.

`UiElement` 는 요소 하나를 읽고 바꾼다: `attr`/`setAttr`, `text`/`setText`, `addClass`/`removeClass`/`toggleClass`, `setStyle(속성, 값)`,
`setVisible`, `setEnabled`, `parent`, `children`, `query`, `closest`, `appendChild(xml)`, `remove`, `on(종류, 처리기)`, 그리고 배치된 상자
`x()`, `y()`, `width()`, `height()`. 입력 값은 속성(`value`, `checked`)에 있으므로 `doc.query("#volume").attr("value")` 로 슬라이더 값을 읽는다.
`animate()` 는 Java 에서 애니메이션을 시작한다([UICSS 레퍼런스](UICSS-Reference-ko#애니메이션)).

```java
ctx.source().animate().from("scale", 1.25).to("scale", 1).duration(350).easing("spring").play();
```

애니메이션이 끝나면 끝 값을 요소의 인라인 `style=""` 에 적어 그 값이 유지된다. 이미 그 값인 그리기 속성(인라인 값이 없고 계산된 값이 끝 값과 같은 것,
위의 `scale` 을 1 로 되돌리는 경우)은 적지 않으므로 그 속성의 `:hover`/`:active` 규칙이 계속 듣는다. 인라인 값은 보통 상태 규칙을 이긴다
([캐스케이드](UICSS-Reference-ko#캐스케이드) 참고). 값을 바꾼 애니메이션 뒤에 상태 규칙이 다시 듣게 하려면 끝날 때 지운다:
`.onFinish(() -> el.setStyle("height", null))`.

## 데이터 소스와 필터

데이터 소스는 내장 `{player.health}` 처럼 모든 문서가 쓸 수 있는 읽기 전용 값이다([HUD](HUD-ko#데이터-소스)).

```java
UiApi.registerDataSource("mymod.mana", () -> Mana.of(Minecraft.getInstance().player));
UiApi.registerDataSource("mymod.quests", () -> List.of(Map.of("name", "Find iron", "done", false)));
```

```xml
<hud>
  <label text="마나 {mymod.mana}"/>
  <for each="mymod.quests" as="q">
    <label text="{q.name}"/>
  </for>
</hud>
```

- 이름에는 영문, 숫자, `_`, `.`, `-` 를 쓴다. 모드 id 를 앞에 붙인다. 내장 이름(`fps`, 내장 `player.*`·`world.*`, `server.*`)과 이미 등록된 이름은 `IllegalArgumentException` 으로 거절한다.
- 공급자는 클라이언트 스레드에서 **문서를 그릴 때마다** 불린다. 가볍게 만든다. 월드 밖에서는 플레이어 없이 불릴 수 있고, 예외가 나면 빈 값으로 보인다.
- 나중에 등록한 소스도 이미 열린 문서(HUD 포함)에 붙는다(다음 프레임). 그 문서에 같은 이름의 바인딩(`onDocumentOpened` 훅이 붙인 것)이 이미 있으면 그 바인딩은 그대로 둔다.
- 같은 이름이면 스크립트의 `document.data` 값보다 소스가 이긴다.

필터는 바인딩에 쓰는 `|` 함수를 더한다([UIML 레퍼런스](UIML-Reference-ko#필터)). 내장 필터 이름은 쓸 수 없다.
`args` 는 `:` 뒤의 값들이고, 예외가 나면 결과는 빈 값이다.

```java
UiApi.registerFilter("bars", (value, args) -> "|".repeat((int) Math.round(((Number) value).doubleValue())));
// {mymod.mana | bars}
```

## 월드 저장소

월드(싱글 세이브, 멀티는 서버)마다 따로인 저장소다. 팩의 문서는 그 스크립트의 `worldStorage` 와 같은 파일을 읽고 쓴다([스크립트](Scripting-ko#저장소)).
모드는 팩 없이 자기 파일을 둘 수 있다.

```java
doc.worldData().ifPresent(w -> w.set("visits", w.getNumber("visits", 0) + 1));     // 팩의 파일(worldStorage 와 같다)
UiApi.worldData("mymod").ifPresent(w -> w.set("lastBiome", biomeName));             // 모드 자신의 파일
```

- 월드 밖에서는 둘 다 빈 값이다. 다른 월드에 들어간 뒤에는 다시 얻는다. 예전 `WorldData` 는 나간 월드를 가리킨다.
- 값은 원시값: `String`, `Number`(double 로 저장), `Boolean`, `BigInteger`. `set(키, null)` 은 지운다. 그 밖의 값이나 `[scripting.storage]` 한도를 넘으면
  `IllegalArgumentException`.
- 읽기는 `get`, `getString`·`getNumber`·`getBoolean`(없을 때 값), `has`, `keys`, `size`. Java 가 바꾸면 같은 파일을 쓰는 스크립트에 `storage` 이벤트가 간다.
- 모드 파일은 싱글에서 `<세이브 폴더>/better-uiux/mods/<모드 id>.uidat`, 멀티에서 `config/better-uiux/storage/world/<서버>/mods/<모드 id>.uidat`.
- 보통 클라이언트 스레드에서 부르지만, 메서드 자체는 어느 스레드에서나 안전하다.

## 커스텀 위젯

`registerWidget` 로 자기 태그를 더한다. 내장 태그(게임 백엔드가 그리는 `rich-text`, `item-slot`, `item-grid`, `player-model`, `mc-viewer`, `mod-widgets` 포함)와 다른 모드가 이미 등록한 태그는 등록할 수 없고 `IllegalArgumentException` 이 난다. 태그 이름에 자기 모드 id 를 넣는다(예: `mymod-mana-bar`). 자기 태그를 지우려면 등록할 때 넘긴 그 팩토리 객체로 `UiWidgets.unregister(tag, factory)` 를 부른다.
팩토리는 요소마다 한 번 불리고, 만든 객체는 요소와 함께 남는다.

```java
public final class ManaBar implements UiWidget {
    private final UiElement el;

    public ManaBar(UiElement el) { this.el = el; }

    @Override public int intrinsicWidth() { return 80; }
    @Override public int intrinsicHeight() { return 6; }

    @Override
    public void paint(UiGfx gfx, int x, int y, int w, int h, Frame frame) {
        String v = el.document().resolveText(el.attr("value"));     // value="{mymod.mana}" → "0.4"
        double fill = Math.max(0, Math.min(1, Double.parseDouble(v == null || v.isEmpty() ? "0" : v)));
        gfx.fillRect(x, y, w, h, 0xFF202040);
        gfx.fillRect(x, y, (int) Math.round(w * fill), h, 0xFF4080FF);
    }
}

UiApi.registerWidget("mana-bar", ManaBar::new,
        TagSpec.of("mana-bar", TagSpec.Kind.LEAF, TagSpec.AttrSpec.of("value", TagSpec.Type.NUMBER)));
```

```xml
<screen title="능력치">
  <mana-bar value="{mymod.mana}" style="width: 120"/>
</screen>
```

- 태그 이름은 영문 소문자로 시작하고 소문자, 숫자, `-` 만 쓴다. 내장 태그 이름은 거부된다(`IllegalArgumentException`).
- `UiWidget` 에서 꼭 구현할 것은 `paint` 뿐이다. 선택: `intrinsicWidth`/`intrinsicHeight`(`width`/`height` 가 auto 일 때의 크기), `paintOver`, `container()`
  (자식 요소를 배치한다), 입력(`mousePressed`, `mouseDragged`, `mouseReleased`, `mouseScrolled`, `keyPressed`, `charTyped`),
  `takesPress(el, x, y, 단추)`(그 점·단추의 누름을 `mousePressed` 가 받을지 상태를 바꾸지 않고 답한다. 대체된 컨테이너 화면은 슬롯 밖 누름을 이 값이 true 인 요소 위에서만
  문서에 먼저 주고, 아니면 바닐라(손에 든 아이템 버리기)가 먼저 받는다. 기본값은 true 다. 누름을 받지 않는 표시용 부분은 false), `focusable`, `focusChanged`,
  `cursor`, 드롭다운용 팝업(`popupOpen`, `paintPopup`, `popupPressed`, …).
- `UiGfx`(`dev.magyul.betteruiux.api`)로 그린다: `fillRect`, `fillGradient`, `drawTexture`, `drawText`, `drawItem`, `pushClip`/`popClip`,
  `pushTransform`/`popTransform`. 색은 `0xAARRGGBB` 다.
- `TagSpec` 은 태그가 받는 속성을 설명해서 [작성 검사](UIML-Reference-ko#작성-검사)가 모르는 속성과 틀린 값을 알려 주게 한다
  (`Type`: `STRING`, `NUMBER`, `INT`, `BOOL`, `AttrSpec.oneOf(이름, 값...)` 로 만드는 `ENUM`, `ACTION`, `SRC`). 없으면 그 태그의 속성은 검사하지 않는다.
  공통 속성과 CSS 속성 이름은 언제나 받는다. `Kind` 는 `LEAF`, `CONTAINER`, `META` 다.
- 그 태그를 쓰는 문서가 열리기 전에 등록한다. 먼저 열린 문서는 다시 읽을 때까지 그 태그를 모르는 태그로 본다.

## 대체 화면

화면을 대체하는 팩은 `vanilla-field` 와 `uiux:screen.vanillaValue` 로 원래 화면의 값을 읽는다. 다만 허용 목록에 있는 멤버만 따라간다
([바닐라 화면 대체 → 읽을 수 있는 멤버](Replacing-Vanilla-Screens-ko#읽을-수-있는-멤버)). 자기 모드 화면의 값을 팩이 읽게 하려면 멤버를 하나씩 연다.

```java
UiApi.allowVanillaPath(ManaScreen.class, "mana");         // 필드
UiApi.allowVanillaPath(ManaScreen.class, "getMaxMana");   // 인자 없는 메서드
```

- 값을 돌려주기만 하고 상태를 바꾸지 않는 멤버만 연다. 정적 멤버는 받지 않는다.

## 스크립트 모듈 추가

스크립트 모듈은 스크립트가 `require('mymod:shop')` 으로 불러오는 것이다. 문서가 처음 require 할 때 그 문서 전용으로 만들어지고, 문서와 함께 닫힌다.

```java
UiApi.registerScriptModule(new ScriptModule() {
    @Override public String name() { return "mymod:shop"; }
    @Override public Access access() { return Access.READ; }
    @Override public Access access(String fn) { return fn.equals("buy") ? Access.WRITE : Access.READ; }
    @Override public List<String> functions() { return List.of("prices", "buy", "load"); }

    @Override
    public Session open(ModuleContext ctx) {
        Runnable unsubscribe = Shop.onChange(() -> ctx.emit("change", Map.of("coins", Shop.coins())));
        return new Session() {
            @Override
            public Object call(String fn, List<Object> args) {
                return switch (fn) {
                    case "prices" -> ctx.onRender(() -> Map.of("apple", 3, "sword", 40));     // 클라이언트 스레드에서 실행하고 기다린다
                    case "buy" -> {
                        String item = ModuleArgs.str(args, 0, "item");                       // 글자가 아니면 TypeError
                        ctx.onRenderLater(() -> Shop.buy(item));
                        yield null;
                    }
                    case "load" -> {
                        ModuleContext.Async job = ctx.async();                               // 스크립트에는 Promise
                        Shop.loadAsync().thenAccept(job::resolve);
                        yield job.marker();
                    }
                    default -> null;
                };
            }

            @Override public void close() { unsubscribe.run(); }
        };
    }
});
```

```js
const shop = require('mymod:shop');
const prices = shop.prices();          // {apple: 3, sword: 40}
await shop.load();
shop.on('change', (e) => console.log(e.coins));
```

- **이름**: `이름공간:이름`. 영문 소문자, 숫자, `_ . -` 를 쓴다(이름공간은 32자까지, 이름은 `/` 도 쓸 수 있고 64자까지).
  이름공간은 자기 모드 id 로 한다. `uiux:` 는 예약되어 있다. 전역 레지스트리에 등록한 모듈은 바꾸거나 지울 수 없다(`IllegalStateException`). 모듈은 시작할 때 한 번 등록한다.
  틀리거나 이미 있는 이름이면 `IllegalArgumentException`.
- **등급**: `access()` 는 모듈의 등급, `access(fn)` 은 함수 하나의 등급이다. 서버가 연 화면에서는 READ 모듈만 불러올 수 있고, WRITE 함수는
  `SecurityError` 를 던진다([스크립트 모듈](Script-Modules-ko#권한)). 플레이어가 `[scripting] modules` 로 모듈을 막을 수도 있다.
- **값**: JavaScript 로는 `null`, `Boolean`, `Number`, `String`, 그것들로 만든 `Map`/`List` 만 넘어간다. 오래 사는 객체는
  `ctx.handle(obj)` / `ctx.resolve(id)` / `ctx.release(id)` 의 정수 id 로 주고받는다. 문서가 닫히면 모두 풀린다.
- **스레드**: `open` 과 `call` 은 스크립트 스레드에서 불린다. 게임 객체는 `ctx.onRender(job)`(결과를 기다린다. 250ms 를 넘으면
  스크립트에 `TimeoutError`. 그때까지 시작하지 않은 일은 실행되지 않는다) 나 `ctx.onRenderLater(job)` 으로만 만진다. `ctx.emit(이벤트, 내용)` 은 아무 스레드에서나 불러도 된다. `close()` 는 다른 스레드에서 올 수 있다.
- **오류**: 잘못된 인자는 `IllegalArgumentException`(스크립트에는 `TypeError`), 이름 붙은 `DOMException` 은 `ScriptDom.DomError(이름, 문구)`
  (`InvalidStateError`, `NotFoundError`, …)로 던진다. `ModuleArgs` 에 도우미가 있다: `str`, `optStr`, `num`, `integer`, `opts`, `optNum`.
- **Promise**: 호출은 값을 바로 돌려준다. 나중에 끝내려면 `ctx.async().marker()` 를 돌려주고, 아무 스레드에서 `resolve(값)` 이나 `reject(이름, 문구)` 를 부른다.
- **내보내는 모양**: `wrapper()` 가 없으면 모듈 객체에 `functions()` 의 이름마다 메서드 하나와 이벤트 메서드가 생긴다. `wrapper()` 는
  `exports, require, module, host` 를 받는 CommonJS 식 소스를 돌려줄 수 있고, `host.call(fn, ...args)`, `host.release(id)`, `host.on/off/once`, `host.events` 로 exports 를 만든다.
- **ModuleContext** 에는 `document()`(require 한 `UiDocument`)와 `origin()`(`serverPack()`, `packId()`)도 있다.
- **편집기 타입**: jar 의 `assets/<이름공간>/types/modules/<이름>.d.ts`(이름의 `/` 는 `_`)에 TypeScript 선언 본문을 두거나 `typings()` 를 재정의한다.
  그러면 [VS Code 확장](VS-Code-Extension-ko)과 `/uiux types` 가 함수를 보여 준다. 없으면 `any` 로 만들어진다.

## 서버 API

서버에서는 모두 `ServerSync`(패키지 `dev.magyul.betteruiux.mc26.sync`)를 거친다. 클라이언트에 Better UI/UX 가 있고 서버 기능이 켜진 플레이어에게만 닿는다.
플레이어와 관리자 입장의 동기화는 [서버 UI 동기화](Server-Sync-ko)에 있다.

```java
// 모드가 시작할 때 한 번(공통 또는 서버 쪽):
ServerSync.registerAction("shop:buy",
        ActionSchema.none()
                .with("item", ActionSchema.Arg.string(32))
                .with("n", ActionSchema.Arg.integer(1, 64).optional()),
        Set.of("mymod:shop"),                       // 이 화면에서 온 것만 받는다
        (player, uiId, args) -> {
            long n = args.containsKey("n") ? (Long) args.get("n") : 1;
            Shop.sell(player, (String) args.get("item"), (int) n);
        });

// 플레이어 한 명에게, 서버 스레드에서:
try {
    if (!ServerSync.open(player, "mymod:shop", Map.of())) {
        player.sendSystemMessage(Component.literal("Your client has no Better UI/UX."));
    }
    ServerSync.set(player, "coins", 120);
    ServerSync.set(player, "top", "[{\"name\":\"Alex\"},{\"name\":\"Sam\"}]");
} catch (SyncException e) {
    LOGGER.warn("server UI: {}", e.getMessage());
}
ServerSync.close(player, "mymod:shop");
```

```xml
<screen title="상점">
  <label text="코인: {server.coins}"/>
  <button text="사기" onClick="server:shop:buy" arg-item="sword" arg-n="2"/>
</screen>
```

| 메서드 | 하는 일 |
|---|---|
| `ServerSync.open(player, id, params)` | 화면을 연다. 서버의 `server-ui/` 파일, 서버가 보낸 팩, 클라이언트가 가진 팩. 플레이어에게 서버 기능이 없으면 `false`. `params`(글자·숫자·참거짓)는 문서에서 `{params.키}`(넘기지 않은 키는 빈 값), 스크립트에서 `screen.params` 로 보인다 |
| `ServerSync.close(player, id)` | 그 화면이 열려 있으면 닫는다 |
| `ServerSync.set(player, key, value)` | 플레이어별 값. 문서에서 `{server.key}` 로 읽는다. `String`, `Boolean`, `Number` 다. 목록과 객체는 JSON 글자로 보낸다. 키는 256개까지, 값은 4KB 정도까지. 보냈으면 `true`, 플레이어에게 서버 기능이 없으면(모드가 없거나 서버 기능이 꺼짐) `false` 를 돌려준다 |
| `ServerSync.session(player).clear(key)` | 값을 지운다(플레이어가 접속하기 전에는 `session` 이 `null`) |
| `ServerSync.registerAction(id, schema, handler)` | 이 서버가 그 플레이어에게 연 화면이면 어디서든 `onClick="server:<id>"` 를 받는다 |
| `ServerSync.registerAction(id, schema, uiIds, handler)` | 같지만 적은 화면 id 에서 온 것만 받는다. 다른 열린 화면에서 보낸 동작은 거절한다 |
| `ServerSync.player(uuid)` | 서버 기능이 켜진 채 접속 중인 플레이어를 지금의 `ServerPlayer` 로 돌려준다(없으면 `null`). UUID 글자도 받는다 |

- id 에는 영문, 숫자, `_ . : - /` 를 128자까지 쓴다. id 가 틀리거나, 값의 형식이 맞지 않거나 너무 길거나, 키가 너무 많으면 `open`/`set` 이 `SyncException` 을 던진다.
- 값은 플레이어의 접속에 딸려 있어서 플레이어가 나가면 사라진다. `open` 앞이든 뒤든 설정해도 된다. 아직 설정하지 않은 키는 빈 글자로 보인다.
- **동작** 처리기는 서버 스레드에서 돈다. 처리기는 동작을 보낸 `ServerPlayer`(리스폰한 뒤에도 늘 지금 객체), 그 동작을 보낸 화면 id, 스키마를 이미 통과한 인자를 받는다:
  `Arg.string(최대길이)` → `String`, `Arg.integer(min, max)` → `Long`, `Arg.number(min, max)` → `Double`(정수면 `Long`), `Arg.bool()` → `Boolean`. `.optional()` 은 생략할 수 있게 한다.
  등록되지 않은 동작, 모르는 인자나 빠진 인자, 범위 밖 값, 열려 있지 않은 화면에서 온 동작, (`uiIds` 를 준 경우) 허락하지 않은 화면에서 온 동작은 버리고 위반으로 센다.
  처리기에서 난 예외도 위반으로 센다. 연타는 조용히 버린다.
- 등록할 때 화면 id 를 주는 것이 좋다. 주지 않으면 서버가 그 플레이어에게 연 화면(다른 모드의 것도)이면 어디서든 그 동작을 보낼 수 있다.
- `ServerPlayer` 객체를 들고 있지 않는다. 리스폰하거나 엔드에서 나오면 마인크래프트가 새 객체로 바꾼다. UUID 를 들고 있다가 필요할 때 `ServerSync.player(uuid)` 로 찾는다.
- 인자는 스키마 이상으로 믿지 않는다. 그 플레이어가 동작이 요구하는 일을 해도 되는지 직접 확인한다.
- 동작 id 와 화면 id 는 모두 올바른 id(위 규칙)여야 하며, 아니면 `registerAction` 이 `IllegalArgumentException` 을 던진다. 같은 id 를 다시 등록하면 처리기와 화면 id 가 바뀐다.
- `ServerSync.core().registerAction(id, schema[, uiIds], handler)` 는 로더와 무관한 코어 형태다. 처리기는 `(playerId, uiId, args)` 를 받으며 `playerId` 는 플레이어 UUID 글자다.

## 번역

```java
String title = I18n.tr("mymod.shop.title");                 // 지금 언어로. %s 자리는 인자로 채운다
String line = doc.translate("shop.bought", item, count);    // 문서 팩의 언어 파일 먼저, 그다음 게임
Msg later = I18n.msg("mymod.shop.sold", item);              // 키 + 인자. 보여 주는 쪽에서 번역한다
```

- 클라이언트에서 `I18n.tr` 은 게임의 언어 표를 보므로 모드의 `assets/<modid>/lang/<언어>.json` 이 그대로 쓰인다. 모르는 키면 키를 돌려준다.
- 게임의 언어 표가 없는 곳(전용 서버, 플레이어에게 보내는 `Msg` 의 영어 대체 문구)에서는 그 모드의 `assets/<modid>/lang/<언어>.json`, 그다음 `en_us.json` 에서 찾는다.
  모드 id 는 키의 첫 마디(`mymod.shop.title`), 없으면 둘째 마디(`item.mymod.gem`)다.
- `UiDocument.translate` 는 `{t:키}` 와 같은 순서로 찾는다: 문서의 팩(`lang/<언어>.json`, 그다음 `en_us`), 그다음 게임([번역](Translations-ko)).
- Java 에서 `setText` 로 넣은 글자는 그때의 언어로 남는다. 언어가 바뀌면 따라 바뀌는 문서의 `{t:키}` 를 쓰는 편이 낫다.
- 서버에서는 자기 키를 `Component.translatable(...)` 로 보낸다. `ServerSync.set` 으로 보낸 값은 번역하지 않고 그대로 보인다.

## 스레드

| 코드 | 스레드 |
|---|---|
| 액션 처리기, `onDocumentOpened`, `onDocumentClosed`, `UiEvent` 처리기, 데이터 소스와 바인딩 공급자, 위젯 메서드 | 클라이언트(렌더) 스레드 |
| `UiApi.open`, `edit`, `editor` | 아무 스레드(클라이언트 스레드로 넘긴다) |
| 그 밖에 모드 코드가 부르는 `UiDocument`/`UiElement` | 클라이언트 스레드. 다른 곳에서는 `Minecraft.getInstance().execute(...)` 로 넘긴다 |
| `ScriptModule.open`, `Session.call` | 문서의 스크립트 스레드. 게임 객체는 `ctx.onRender` / `ctx.onRenderLater` 로 |
| 서버 동작 처리기, `ServerSync.open/close/set` | 서버 스레드 |

## 알려진 한계

- Maven 배포물이 없고 API 안정성도 아직 약속하지 않는다([Better UI/UX 에 의존하기](#better-uiux-에-의존하기)).

더 많은 내용은 [알려진 한계](Known-Limitations-ko), [FAQ](FAQ-ko), [문제 해결](Troubleshooting-ko)에 있다.

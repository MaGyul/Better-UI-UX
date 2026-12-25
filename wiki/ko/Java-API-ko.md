[English](Java-API) · **한국어**

# Java API

이 쪽은 자기 Fabric이나 NeoForge 모드에서 Better UI/UX를 쓰려는 모드 개발자를 위한 것입니다. 화면을 함께 배포하고 열기, 버튼 클릭에 응답하기, 문서에 값 넣기, 태그와 스크립트 모듈 추가하기, 서버에서 화면 다루기를 다룹니다.

API는 로더 전용 타입이 없는 평범한 정적 Java입니다. 주요 진입점:

| 클래스 | 쪽 | 용도 |
|---|---|---|
| `dev.magyul.betteruiux.mc26.UiApi` | 클라이언트 | 화면 열기, 액션, 위젯, 필터, 데이터 소스, 스크립트 모듈 등록, 문서 훅 |
| `dev.magyul.betteruiux.core.doc.UiDocument`, `UiElement`, `UiEvent` | 클라이언트 | 불러온 문서: 바인딩, 쿼리, 속성, 이벤트, 토스트, 폼 |
| `dev.magyul.betteruiux.core.script.api.ScriptModule`, `ModuleContext` | 클라이언트 | 스크립트가 `require('mymod:name')`으로 불러오는 모듈 |
| `dev.magyul.betteruiux.mc26.sync.ServerSync`, `core.sync.ActionSchema` | 서버 | 플레이어에게 화면 열기, 플레이어별 값 정하기, 버튼 액션 받기 |
| `dev.magyul.betteruiux.core.i18n.I18n` | 양쪽 | 문자열 번역 |

모드는 0.1 버전이고 API는 아직 확정되지 않았습니다. 릴리스 사이에 이름이 바뀔 수 있습니다.
여기 없는 메서드(예: `UiApi.init`, `*Command` 메서드, `ServerSync.onJoin`/`tick`, `UiApi.fireOpened`)는
Better UI/UX 자신의 로더 연결 코드가 부르는 것이니 모드에서 부르지 마세요.

## Better UI/UX에 의존하기

아직 **Maven 아티팩트가 없습니다**. 로컬 jar를 놓고 컴파일하세요.

1. 저장소를 빌드하거나(`./gradlew build`) 릴리스에서 로더 jar를 받습니다.
2. 프로젝트의 `libs/`에 복사합니다.
   - 로더 jar(`fabric/build/libs/fabric-<version>.jar`나 `neoforge/build/libs/neoforge-<version>.jar`): `UiApi`와 `ServerSync`가 들어 있습니다.
   - `core/build/libs/core-<version>.jar`와 `api/build/libs/api-<version>.jar`: 문서 모델과 그리기 인터페이스입니다.
     NeoForge jar에는 `core`와 `api` 클래스가 이미 들어 있습니다. Fabric jar는 `core`와 `api`를 중첩 jar로 담고 있는데, 컴파일러는 이것을 보지 못합니다.
3. compile-only 의존성으로 추가하고, Better UI/UX 모드 jar를 개발 실행의 `mods/` 폴더에 넣어 함께 실행합니다.

```kotlin
// build.gradle.kts
dependencies {
    compileOnly(files(
        "libs/better-uiux-fabric-1.0.0-beta.4.jar",   // or the NeoForge jar
        "libs/better-uiux-core-1.0.0-beta.4.jar",
        "libs/better-uiux-api-1.0.0-beta.4.jar",
    ))
}
```

모드 메타데이터에 의존성을 적습니다. 모드 id는 `better_uiux`입니다.

```json
// fabric.mod.json
"depends": { "better_uiux": "*" }
```

```toml
# META-INF/neoforge.mods.toml
[[dependencies.mymod]]
modId = "better_uiux"
type = "required"      # or "optional"
versionRange = "*"
ordering = "NONE"
side = "BOTH"
```

- **선택적 연동**: Fabric에서는 `"suggests"`, NeoForge에서는 `type = "optional"`을 쓰고, `FabricLoader.getInstance().isModLoaded("better_uiux")`나
  `ModList.get().isLoaded("better_uiux")`로 확인한 뒤, Better UI/UX 클래스를 참조하는 코드는 모두 그 확인 뒤에만 불러오는 별도 클래스에 두세요.
- **클라이언트와 서버**: `UiApi`는 클라이언트 클래스를 건드립니다. 클라이언트 코드(Fabric `client` 진입점, NeoForge `Dist.CLIENT`)에서만 부르세요.
  `ServerSync`는 전용 서버와 통합 서버 모두에서 안전합니다.
- 스크립트에는 별도의 스크립트 런타임 jar가 필요합니다([설치](Installation-ko)). 이 쪽의 내용은 스크립트 모듈을 빼면 모두 그것 없이 됩니다.

## 팩 배포와 화면 열기

UI 팩(`manifest.json` 포함)을 모드 리소스의 `src/main/resources/uiux/<folder>/`에 넣으면 `<modid>:<folder>`로 불러와집니다. 구조, 매니페스트, 경로는 [UI 팩](UI-Packs-ko#모드에-팩-넣어-배포하기)을 참고하세요. 서버에 그 모드가 있으면, 클라이언트에 팩이 없어도 서버가 팩을 보내 줄 수 있습니다([서버 동기화](Server-Sync-ko)).

```java
UiApi.open("mymod:shop");                    // the manifest's entry (index.uiml by default)
UiApi.open("mymod:shop/pages/buy");          // a screen in the pack (.uiml may be left out)
UiApi.edit("mymod:shop");                    // open it with the in-game editor (if [editor] enabled)
UiApi.editor();                              // the editor with no screen open
```

| 메서드 | 하는 일 |
|---|---|
| `open(String id)` | 화면을 엽니다: 팩 화면 `<ns>:<pack>[/<path>]`나 단독 파일 `config/better-uiux/ui/<id>.uiml`. 어느 스레드에서 불러도 되며, 작업은 클라이언트 스레드에서 돕니다. Better UI/UX가 초기화되기 전이면 `IllegalStateException` |
| `edit(String id)`, `editor()` | 같은 것을 [게임 내 편집기](In-Game-Editor-ko)로 |
| `current()` | 지금 열린 화면의 문서, 또는 `null`. 일반 UI 화면만이 아니라 대체한 컨테이너 화면(인벤토리, 상자, 화로 등)도 포함합니다 |
| `packs()` | 불러온 팩(`UiPack`: `id()`, `kind()`, `manifest()`, `writable()`) |
| `reloadPacks()` | `/uiux packs reload`처럼 팩을 다시 찾습니다. 경고를 돌려줍니다 |

없는 화면을 열어도 예외는 나지 않습니다. 플레이어에게 오류 화면이나 채팅 메시지가 보입니다. 서버가 보낸 팩(`server:…`)은 그 서버만 열 수 있습니다.

## 액션

액션은 문서가 `onClick`, `onChange`, `onSubmit`에 쓰는 이름입니다([UIML 레퍼런스](UIML-Reference-ko#이벤트-및-액션)).

```java
UiApi.registerAction("mymod:buy", ctx -> {
    UiElement button = ctx.source();               // the element that fired it
    String item = button.attr("arg-item");         // any attribute of that element
    ctx.document().toast("Bought " + item, "success", 2000);
});
```

```xml
<screen title="Shop">
  <button text="Buy a sword" onClick="mymod:buy" arg-item="sword"/>
  <button text="Close" onClick="close"/>
</screen>
```

- `UiActions.Context`는 레코드입니다: `document()`, `source()`, `action()`, 그리고 서버가 연 화면인지 알려 주는 `serverUi()`. 핸들러는 클라이언트 스레드에서 돕니다.
- 모드 id를 접두사로 쓰세요(`mymod:buy`). 내장 id(`close`, `hello`, `report`, `better_uiux:…`), `script:…`, `server:…`는 예약되어 있고(스크립트와 [서버 액션](#서버-api) 참고), 다른 모드가 이미 등록한 id도 마찬가지입니다. 이때 `registerAction`은 핸들러를 바꾸지 않고 `IllegalArgumentException`을 던집니다.
  `UiActions.unregister(id, handler)`는 등록할 때의 핸들러를 넘겼을 때만 액션을 지웁니다.
- 서버가 연 화면에서는 허용하지 않는 한 내 액션이 **불리지 않습니다**: `UiApi.registerAction("mymod:buy", handler, true)`. 막힌 액션은 문서에 경고를 남깁니다.
  내장 `close`는 언제나 됩니다. 서버는 자기 화면에 어떤 `onClick`이든 넣을 수 있으므로, 서버가 불러도 괜찮은 액션만 허용하고 중요할 때는 `ctx.serverUi()`를 확인하세요.

## 문서

`onDocumentOpened`는 문서가 만들어질 때마다 실행됩니다: 화면 열기, 핫 리로드, HUD 표시, 대체한 바닐라 화면, 서버가 연 화면, 편집기.
값과 리스너는 여기서 붙이세요. 다시 불러오면 새 `UiDocument`가 만들어지기 때문입니다.

```java
UiApi.onDocumentOpened((id, doc) -> {
    if (!id.equals("mymod:shop/index")) return;
    doc.bind("coins", () -> Wallet.coins());                  // {coins} in the document
    doc.set("shopName", "Village Shop");                      // a constant
    doc.on("#amount", UiEvent.Type.CHANGE, ev -> System.out.println(ev.target().attr("value")));
    doc.query("#title").addClass("open");
});

UiApi.onDocumentClosed((id, doc) -> {                         // the document left the screen
    if (id.equals("mymod:shop/index")) ShopTimers.stop(doc);
});
```

`onDocumentClosed`는 문서가 화면을 떠날 때 실행됩니다: 화면이 닫히거나 다른 화면으로 바뀔 때, 핫 리로드로 새 문서로 바뀔 때(옛 문서에 대해),
HUD 문서를 다시 불러오거나 끌 때. `onDocumentOpened`에서 해 둔 것을 되돌리는 데 쓰세요. 자식 화면(설정 등)을 열었다 돌아오면
같은 문서가 다시 보이며, 이때 `onDocumentOpened`는 다시 불리지 않습니다.

id는 정규화됩니다: `mymod:shop`은 `mymod:shop/index`로 들어옵니다. 서버가 연 화면은 서버가 보낸 id를 그대로 씁니다.
리스너는 첫 레이아웃 전에 클라이언트 스레드에서 돌며, 거기서 난 예외는 로그에 남고 다른 리스너는 그대로 실행됩니다.

| `UiDocument` | 하는 일 |
|---|---|
| `bind(name, Supplier<?>)` | `{name}`의 값. 문서를 그릴 때마다 읽습니다. `List`와 `Map` 값은 경로로 읽고 `<for>`로 돌 수 있습니다([UIML 레퍼런스](UIML-Reference-ko#값-바인딩)) |
| `set(name, value)`, `unbind(name)` | 고정값 / 값을 지움 |
| `bindJson(name, Supplier<?>)` | `bind`와 같되, JSON 배열이나 객체처럼 보이는 글자를 파싱해 경로와 `<for>`가 동작하게 합니다 |
| `query(selector)`, `queryAll(selector)` | CSS 선택자로 요소 찾기(없으면 `null` / 빈 목록) |
| `on(selector, type, handler)` | 위임 리스너. 나중에 추가된 요소에도 걸립니다. 지우는 `Runnable`을 돌려줍니다 |
| `setVariable(name, value)` | 문서 전체에 CSS 변수(`var(--accent)`)를 정합니다 |
| `resolveText(text)`, `evaluate(expr)` | 문서의 현재 값으로 `{t:key}`, `{name}`, 식을 풉니다 |
| `toast(text, type, ms)` | 오른쪽 위의 짧은 알림. `type`은 `info`, `success`, `warn`, `error` |
| `openPopover(el, x, y)`, `closePopover(el)` | `<popover>`를 그 `for` 요소 옆이나 `x, y`에 엽니다 |
| `formValues(form)`, `submitForm(form)`, `resetForm(form)` | `<form>`을 읽고, 검사해 제출하고, 초기화합니다([내장 태그](Built-in-Tags-ko#form)) |
| `focus(el)`, `focusedElement()`, `activate(el)` | 포커스를 옮기거나 요소를 클릭한 것처럼 누릅니다 |
| `narration(el)`, `setNarrator(consumer)` | 내레이터가 요소에 대해 읽을 내용, 내레이션을 보낼 곳 |
| `close()` | 화면을 닫습니다 |

`UiEvent.Type`은 `CLICK`, `PRESS`, `RELEASE`, `HOVER_ENTER`, `HOVER_LEAVE`, `CHANGE`, `SLOT_CLICK`(`items`로 채운 슬롯을 클릭함,
[내장 태그](Built-in-Tags-ko#스크립트나-java로-채우는-슬롯)) 중 하나입니다. `UiEvent`에는 `target()`, `currentTarget()`, `x()`, `y()`,
`button()`, `slot()`, `shift()`(`SLOT_CLICK`), `stopPropagation()`이 있습니다.

`UiElement`로 요소 하나를 읽고 바꿉니다: `attr`/`setAttr`, `text`/`setText`, `addClass`/`removeClass`/`toggleClass`, `setStyle(prop, value)`, `setVisible`, `setEnabled`, `parent`, `children`, `query`, `closest`, `appendChild(xml)`, `remove`, `on(type, handler)`, 그리고 배치된 상자의 `x()`, `y()`, `width()`, `height()`. 입력값은 속성(`value`, `checked`)에 들어 있으므로 슬라이더 값은 `doc.query("#volume").attr("value")`로 읽습니다.
`animate()`는 Java에서 애니메이션을 시작합니다([UICSS 레퍼런스](UICSS-Reference-ko#애니메이션)).

```java
ctx.source().animate().from("scale", 1.25).to("scale", 1).duration(350).easing("spring").play();
```

애니메이션이 끝나면 끝 값이 요소의 인라인 `style=""`에 기록되어 남습니다. 이미 그 값인 속성(인라인 값이 없고 계산된 값이 끝 값과 같은 것, 예: 위에서 1로 돌아오는 `scale`)은 기록하지 않으므로 `:hover`/`:active` 규칙이 계속 동작합니다. 인라인 값은 보통의 상태 규칙을 이깁니다([캐스케이드](UICSS-Reference-ko#캐스케이드)). 애니메이션으로 값을 바꾼 뒤 상태 규칙에 다시 맡기려면 끝날 때 값을 지우세요: `.onFinish(() -> el.setStyle("height", null))`.

## 데이터 소스와 필터

데이터 소스는 모든 문서가 쓸 수 있는 읽기 전용 값입니다. 내장 `{player.health}`와 같은 종류입니다([HUD](HUD-ko#데이터-소스)).

```java
UiApi.registerDataSource("mymod.mana", () -> Mana.of(Minecraft.getInstance().player));
UiApi.registerDataSource("mymod.quests", () -> List.of(Map.of("name", "Find iron", "done", false)));
```

```xml
<hud>
  <label text="Mana {mymod.mana}"/>
  <for each="mymod.quests" as="q">
    <label text="{q.name}"/>
  </for>
</hud>
```

- 이름에는 글자, 숫자, `_`, `.`, `-`를 씁니다. 앞에 모드 id를 붙이세요. 내장 이름(`fps`, `player.*`, `world.*` 내장 값, `server.*`)과 이미 등록된 이름은 `IllegalArgumentException`으로 거부합니다.
- 공급자는 **문서를 그릴 때마다** 클라이언트 스레드에서 불리므로 가볍게 만드세요. 월드 밖에서는 플레이어 없이 불릴 수 있고, 예외가 나면 빈 값으로 보입니다.
- 나중에 등록한 소스도 이미 열려 있는 문서(HUD 포함)에 다음 프레임부터 닿습니다. 그 문서에 같은 이름의 자체 바인딩이
  (`onDocumentOpened` 훅에서) 이미 있으면 그 바인딩이 남습니다.
- 소스는 스크립트의 같은 이름 `document.data` 값을 이깁니다.

필터는 바인딩에 쓰는 `|` 함수를 추가합니다([UIML 레퍼런스](UIML-Reference-ko#필터)). 내장 필터 이름은 다시 쓸 수 없습니다.
`args`는 `:` 뒤의 값이고, 예외가 나면 결과는 빈 값입니다.

```java
UiApi.registerFilter("bars", (value, args) -> "|".repeat((int) Math.round(((Number) value).doubleValue())));
// {mymod.mana | bars}
```

## 월드 저장소

월드(싱글플레이 저장 파일이나 멀티플레이 서버)마다 저장소가 따로 있습니다. 팩의 문서는 그 스크립트의 `worldStorage`와 같은 파일을 읽고 쓰며
([스크립트](Scripting-ko#저장소)), 모드는 팩 없이 자기 파일을 둘 수 있습니다.

```java
doc.worldData().ifPresent(w -> w.set("visits", w.getNumber("visits", 0) + 1));     // the pack's file, shared with worldStorage
UiApi.worldData("mymod").ifPresent(w -> w.set("lastBiome", biomeName));             // the mod's own file
```

- 둘 다 월드 밖에서는 비어 있습니다. 다른 월드에 들어간 뒤에는 다시 가져오세요. 옛 `WorldData`는 떠난 월드를 계속 가리킵니다.
- 값은 기본 타입입니다: `String`, `Number`(double로 저장), `Boolean`, `BigInteger`. `set(key, null)`은 키를 지웁니다. 다른 값이나
  `[scripting.storage]` 제한을 넘는 것은 `IllegalArgumentException`을 던집니다.
- 읽기는 `get`, `getString`, `getNumber`, `getBoolean`(대체값 포함), `has`, `keys`, `size`. Java에서 바꾸면 같은 파일을 쓰는 스크립트에 `storage`가 갑니다.
- 모드 파일은 싱글플레이에서는 `<save folder>/better-uiux/mods/<mod id>.uidat`, 멀티플레이에서는 `config/better-uiux/storage/world/<server>/mods/<mod id>.uidat`입니다.
- 보통은 클라이언트 스레드에서 부르며, 메서드 자체는 스레드 안전합니다.

## 사용자 위젯

`registerWidget`은 내 태그를 추가합니다. 내장 태그(`rich-text`, `item-slot`, `item-grid`, `player-model`, `mc-viewer`, `mod-widgets`처럼 게임 백엔드가 그리는 것 포함)와 다른 모드가 이미 등록한 태그는 등록할 수 없으며 `IllegalArgumentException`을 던집니다. `mymod-mana-bar`처럼 모드 id가 들어간 태그를 쓰세요. 태그를 지우려면 등록할 때와 같은 팩토리 객체로 `UiWidgets.unregister(tag, factory)`를 부르세요.
팩토리는 요소마다 한 번 돌고, 인스턴스는 그 요소에 남습니다.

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
<screen title="Stats">
  <mana-bar value="{mymod.mana}" style="width: 120"/>
</screen>
```

- 태그는 영문 소문자, 숫자, `-`로 쓰고 글자로 시작합니다. 내장 태그 이름은 거부합니다(`IllegalArgumentException`).
- `UiWidget`에 꼭 필요한 것은 `paint`뿐입니다. 선택: `intrinsicWidth`/`intrinsicHeight`(`width`/`height`가 auto일 때의 크기), `paintOver`, `container()`
  (자식 요소 배치), 입력(`mousePressed`, `mouseDragged`, `mouseReleased`, `mouseScrolled`, `keyPressed`, `charTyped`),
  `takesPress(el, x, y, button)`(그 지점과 버튼에서 `mousePressed`가 누름을 받을지. 상태를 바꾸면 안 됩니다. 대체한 컨테이너 화면에서 슬롯 밖 클릭은
  그 자리의 요소가 받을 때만 문서로 먼저 가고, 아니면 바닐라가 먼저 받습니다(예: 들고 있는 아이템 버리기).
  기본값은 `true`이며, 클릭을 무시하는 위젯 본체처럼 보여 주기만 하는 부분에는 `false`를 돌려주세요), `focusable`, `focusChanged`,
  `cursor`, 드롭다운용 팝업(`popupOpen`, `paintPopup`, `popupPressed` 등).
- `UiGfx`(`dev.magyul.betteruiux.api` 안)로 그립니다: `fillRect`, `fillGradient`, `drawTexture`, `drawText`, `drawItem`, `pushClip`/`popClip`,
  `pushTransform`/`popTransform`. 색은 `0xAARRGGBB`입니다.
- `TagSpec`은 태그의 속성을 기술해 [린트](UIML-Reference-ko#lint)가 모르는 속성과 잘못된 값을 잡게 합니다
  (`Type`: `STRING`, `NUMBER`, `INT`, `BOOL`, `AttrSpec.oneOf(name, values...)`로 만드는 `ENUM`, `ACTION`, `SRC`). 없으면 그 태그의 속성은 검사하지 않습니다.
  공통 속성과 CSS 속성 이름은 언제나 받아들입니다. `Kind`는 `LEAF`, `CONTAINER`, `META`입니다.
- 위젯은 그것을 쓰는 문서가 열리기 전에 등록하세요. 먼저 열린 문서는 다시 불러올 때까지 그 태그를 모르는 태그로 봅니다.

## 월드에 놓는 표시물

UI 표시물은 월드에 놓는 UIML 문서입니다. 바닐라 `text_display`와 비슷하지만 글자 대신 화면을 보여 줍니다. 충돌이 없고 클릭할 수 없으며, 이 클라이언트에만 있습니다.
서버에서 모든 플레이어에게 보이도록 놓으려면 [서버가 놓는 표시물](#서버가-놓는-표시물)을 보세요. 스크립트에서는 [`uiux:display`](Script-Modules-ko#uiuxdisplay)로 놓습니다.

```java
UiDisplay sign = UiApi.displays().show(UiDisplaySpec.of("mymod:shop/sign")
        .size(160, 90)                                          // GUI pixels; 40 px = 1 block
        .at(level.dimension(), pos, yaw, pitch)                 // or .follow(entity, new Vec3(0, 2.3, 0))
        .billboard(Display.BillboardConstraints.VERTICAL)
        .viewRange(48)
        .bind("price", () -> price));                           // {price}, for this display only

sign.move(newPos, yaw, pitch);
sign.close();
```

| `UiDisplaySpec` | 하는 일 |
|---|---|
| `of(id)` | 보여 줄 화면. id는 `UiApi.open`과 같습니다. 서버가 보낸 팩은 쓸 수 없습니다 |
| `size(width, height)` | 문서를 배치하는 크기(GUI 픽셀). 기본값 160×90, 최대 1024×1024 |
| `at(dimension, pos, yaw, pitch)` | 고정된 자리. `pos`는 아래쪽 가운데입니다. yaw가 0이면 남쪽(+z)에서 읽는 방향입니다 |
| `follow(entity, offset)`, `facing(yaw, pitch)` | 엔티티의 위치에서 `offset`(월드 축 기준)만큼 떨어진 곳을 따라다닙니다. 엔티티가 돌아도 함께 돌지 않으니, 방향은 `facing`이나 `billboard`로 정하세요 |
| `billboard(constraints)` | 바닐라의 같은 옵션처럼 카메라 쪽으로 돕니다(기본값 `FIXED`) |
| `viewRange(blocks)` | 이보다 멀면 그리지 않습니다(기본값 64) |
| `fullBright(true)` | 놓인 자리의 밝기를 무시합니다 |
| `params(map)` | 문서에 넘기는 값. 문서에서는 `{params.key}`, 스크립트에서는 `uiux:screen`의 `params`로 읽습니다 |
| `bind(name, supplier)` | 이 표시물에서만 쓰는 `{name}` 값. 파일을 다시 불러와도 남아 있습니다 |

- 화면, 크기, params가 같은 표시물은 문서 하나(와 그 스크립트)를 함께 씁니다. 그래서 같은 간판을 100개 놓아도 하나일 때보다 비용이 조금만 늘어납니다. `bind`를 쓴 표시물은 자기 문서를 따로 가집니다.
- 표시물은 `close()`를 부르거나, 플레이어가 월드를 나가거나, 따라다니던 엔티티가 클라이언트에서 사라지면 닫힙니다. 다른 차원에 있는 동안에는 열려 있지만 보이지 않습니다.
- 불러올 수 없는 화면은 예외를 던지지 않고 같은 크기의 오류 패널을 보여 줍니다. 파일을 고치면 바로 바뀝니다.
- `show`는 월드 밖이거나 클라이언트 스레드가 아니면 `IllegalStateException`을, 놓을 자리를 정하지 않은 spec이면 `IllegalArgumentException`을 던집니다.
- `onDocumentOpened`와 `onDocumentClosed`는 이 문서들에도 실행됩니다. 표시물의 뒷면은 그리지 않고, 영상은 소리 없이 재생합니다.
- 한 번에 보이는 수와 다시 그리는 횟수는 설정의 [`[displays]`](Configuration-ko#displays)가 제한합니다. 드물게 다시 그려도 애니메이션의 속도는 그대로입니다.

## 대체 화면

화면을 대체하는 팩은 `vanilla-field`와 `uiux:screen.vanillaValue`로 화면의 값을 읽지만, 허용 목록에 있는 멤버만 읽을 수 있습니다
([바닐라 화면 대체 → 읽을 수 있는 멤버](Replacing-Vanilla-Screens-ko#읽기-가능한-멤버)). 팩이 내 화면을 읽게 하려면 멤버를 하나씩 열어 주세요.

```java
UiApi.allowVanillaPath(ManaScreen.class, "mana");         // a field
UiApi.allowVanillaPath(ManaScreen.class, "getMaxMana");   // a method with no arguments
```

- 값을 돌려주기만 하고 아무것도 바꾸지 않는 멤버만 여세요. static 멤버는 받지 않습니다.

## 스크립트 모듈 추가

스크립트 모듈은 스크립트가 `require('mymod:shop')`으로 불러오는 것입니다. 문서가 처음 불러올 때 만들어지고 문서와 함께 닫힙니다.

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
                    case "prices" -> ctx.onRender(() -> Map.of("apple", 3, "sword", 40));     // waits for the client thread
                    case "buy" -> {
                        String item = ModuleArgs.str(args, 0, "item");                       // TypeError if not a string
                        ctx.onRenderLater(() -> Shop.buy(item));
                        yield null;
                    }
                    case "load" -> {
                        ModuleContext.Async job = ctx.async();                               // a Promise in the script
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

- **이름**: `namespace:name`. 영문 소문자, 숫자, `_ . -`(네임스페이스는 32자까지, 이름에는 `/`도 쓸 수 있고 64자까지).
  네임스페이스로는 모드 id를 쓰세요. `uiux:`는 예약되어 있습니다. 전역 레지스트리의 모듈은 등록한 뒤 바꾸거나 지울 수 없으므로(`IllegalStateException`) 시작할 때 모듈마다 한 번 등록하세요.
  잘못되었거나 겹치는 이름은 `IllegalArgumentException`을 던집니다.
- **레벨**: `access()`는 모듈의 레벨, `access(fn)`은 함수 하나의 레벨입니다. 서버가 연 화면에서는 READ 모듈만 불러와지고 WRITE 함수는
  `SecurityError`를 던집니다([스크립트 모듈](Script-Modules-ko#권한)). 플레이어는 `[scripting] modules`로 내 모듈을 막을 수도 있습니다.
- **값**: JavaScript로 넘어가는 것은 `null`, `Boolean`, `Number`, `String`과 이것들의 `Map`/`List`뿐입니다. 오래 쓰는 객체는
  `ctx.handle(obj)` / `ctx.resolve(id)` / `ctx.release(id)`로 정수 id로 넘기세요. 문서가 닫히면 해제됩니다.
- **스레드**: `open`과 `call`은 스크립트 스레드에서 돕니다. 게임 객체는 `ctx.onRender(job)`(결과를 기다림. 최대 250ms이며,
  넘으면 스크립트는 `TimeoutError`를 받고 그때까지 시작하지 않은 작업은 실행되지 않음)이나 `ctx.onRenderLater(job)`로만 만지세요. `ctx.emit(event, payload)`는 어느 스레드에서 불러도 됩니다. `close()`는 다른 스레드에서 올 수 있습니다.
- **오류**: 잘못된 인수에는 `IllegalArgumentException`을(스크립트에는 `TypeError`로 보임), 이름 있는 `DOMException`(`InvalidStateError`, `NotFoundError` 등)에는
  `ScriptDom.DomError(name, message)`를 던지세요. `ModuleArgs`에 도우미가 있습니다: `str`, `optStr`, `num`, `integer`, `opts`, `optNum`.
- **Promise**: 호출은 값을 바로 돌려줍니다. 나중에 끝내려면 `ctx.async().marker()`를 돌려주고, 어느 스레드에서든 `resolve(value)`나 `reject(name, message)`를 부르세요.
- **내보내기**: `wrapper()`가 없으면 모듈 객체에는 `functions()`의 이름마다 메서드 하나와 이벤트 메서드가 있습니다. `wrapper()`는 CommonJS 형식의
  소스를 돌려줄 수 있으며, 그 소스는 `exports, require, module, host`를 받아 `host.call(fn, ...args)`, `host.release(id)`, `host.on/off/once`, `host.events`로 내보낼 것을 만듭니다.
- **ModuleContext**에는 `document()`(불러온 `UiDocument`)와 `origin()`(`serverPack()`, `packId()`)도 있습니다.
- **편집기용 타입**: jar의 `assets/<namespace>/types/modules/<name>.d.ts`에 TypeScript 선언 본문을 넣거나(이름의 `/`는 `_`가 됨)
  `typings()`를 오버라이드하세요. 그러면 [VS Code 확장](VS-Code-Extension-ko)과 `/uiux types`가 내 함수를 보여 줍니다. 없으면 모두 `any` 타입입니다.

## 서버 API

서버에서는 모든 것을 `ServerSync`(패키지 `dev.magyul.betteruiux.mc26.sync`)로 합니다. 클라이언트에 Better UI/UX가 있고 서버 기능이 켜진 플레이어에게만 닿습니다. 플레이어와 관리자 입장에서 동기화가 어떻게 동작하는지는 [서버 동기화](Server-Sync-ko)에 있습니다.

```java
// Once, at mod start-up (common or server side):
ServerSync.registerAction("shop:buy",
        ActionSchema.none()
                .with("item", ActionSchema.Arg.string(32))
                .with("n", ActionSchema.Arg.integer(1, 64).optional()),
        Set.of("mymod:shop"),                       // only accepted from this screen
        (player, uiId, args) -> {
            long n = args.containsKey("n") ? (Long) args.get("n") : 1;
            Shop.sell(player, (String) args.get("item"), (int) n);
        });

// For one player, on the server thread:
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
<screen title="Shop">
  <label text="Coins: {server.coins}"/>
  <button text="Buy" onClick="server:shop:buy" arg-item="sword" arg-n="2"/>
</screen>
```

| 메서드 | 하는 일 |
|---|---|
| `ServerSync.open(player, id, params)` | 화면을 엽니다: 서버 `server-ui/`의 파일, 서버가 보낸 팩, 클라이언트에 있는 팩. 플레이어에게 서버 기능이 없으면 `false`. `params`(문자열, 숫자, 불리언)는 문서에서 `{params.key}`(넘기지 않은 키는 빈 값), 스크립트에서 `screen.params`로 보입니다 |
| `ServerSync.close(player, id)` | 그 화면이 열려 있으면 닫습니다 |
| `ServerSync.set(player, key, value)` | 플레이어별 값. `{server.key}`로 읽습니다. `String`, `Boolean`, `Number`. 목록과 객체는 JSON 글자로 주세요. 키는 256개까지, 값은 약 4KB까지. 값을 보냈으면 `true`, 플레이어에게 서버 기능이 없으면(모드 없음, 서버 기능 꺼짐) `false` |
| `ServerSync.session(player).clear(key)` | 값을 지웁니다(플레이어가 들어오기 전에는 `session`이 `null`) |
| `ServerSync.registerAction(id, schema, handler)` | 이 서버가 그 플레이어에게 연 모든 화면에서 오는 `onClick="server:<id>"`를 받습니다 |
| `ServerSync.registerAction(id, schema, uiIds, handler)` | 같되, 나열한 화면 id에서 온 것만 받습니다. 다른 열린 화면에서 보낸 액션은 거부합니다 |
| `ServerSync.setDisplay(display, content)`, `clearDisplay(display)`, `display(display)` | Display 엔티티에 화면을 붙이거나, 떼거나, 붙은 내용을 읽습니다(아래 참고) |
| `ServerSync.player(uuid)` | 서버 기능이 있는 접속 플레이어를 현재 `ServerPlayer`로(또는 `null`). UUID를 문자열로 줘도 됩니다 |

- id에는 글자, 숫자, `_ . : - /`를 쓰고 128자까지입니다. `open`/`set`은 잘못된 id, 지원하지 않는 타입이나 너무 긴 값,
  너무 많은 키에 `SyncException`을 던집니다.
- 값은 플레이어 연결에 속하며 플레이어가 나가면 사라집니다. `open` 전에 정해도 되고 뒤에 정해도 됩니다. 아직 정하지 않은 키는 빈 문자열로 보입니다.
- **액션**은 서버 스레드에서 돕니다. 핸들러는 액션을 보낸 `ServerPlayer`(언제나 현재 객체이며, 리스폰 뒤에도 그렇습니다), 액션이 온 화면의 id,
  스키마를 이미 통과한 인수를 받습니다: `Arg.string(maxLen)` → `String`,
  `Arg.integer(min, max)` → `Long`, `Arg.number(min, max)` → `Double`(정수면 `Long`), `Arg.bool()` → `Boolean`. `.optional()`은 선택 인수로 만듭니다.
  모르는 액션, 모르거나 빠진 인수, 범위 밖의 값, 열려 있지 않은 화면에서 온 액션, (`uiIds`를 준 경우) 허용하지 않은 화면에서 온 액션은
  버리고 위반으로 셉니다. 핸들러 안의 예외도 셉니다. 빠른 반복은 조용히 버립니다.
- 등록할 때 화면 id를 넘기세요. 안 그러면 서버가 그 플레이어에게 연 어떤 화면(다른 모드의 화면도)이든 내 액션을 보낼 수 있습니다.
- `ServerPlayer` 객체를 쥐고 있지 마세요. Minecraft는 리스폰할 때와 엔드를 떠날 때 이 객체를 바꿉니다. UUID를 두고 필요할 때 `ServerSync.player(uuid)`로 찾으세요.
- 스키마 밖의 인수는 믿지 마세요. 플레이어가 그 액션이 요청하는 일을 해도 되는지 확인하세요.
- 액션 id와 모든 화면 id는 올바른 id여야 하며(위 참고), 아니면 `registerAction`이 `IllegalArgumentException`을 던집니다. 같은 id를 다시 등록하면 핸들러와 화면 id를 바꿉니다.
- `ServerSync.core().registerAction(id, schema[, uiIds], handler)`는 로더가 필요 없는 core 형태입니다. 핸들러는 플레이어 UUID를 문자열로 받는 `(playerId, uiId, args)`입니다.

### 서버가 놓는 표시물

`ServerSync.setDisplay`는 바닐라 Display 엔티티에 화면을 붙입니다. 가까이 있는 플레이어 가운데 모드가 있는 모두에게 보입니다.

```java
var sign = new Display.ItemDisplay(EntityTypes.ITEM_DISPLAY, level);
sign.setPos(x, y, z);
ServerSync.setDisplay(sign, DisplayContent.of("server:shop")     // core.sync.DisplayContent
        .size(160, 90)                                           // GUI pixels, 16 to 1024; 40 px = 1 block
        .params(Map.of("who", "Alex")));                         // {params.who}
level.addFreshEntity(sign);

ServerSync.clearDisplay(sign);                                   // removes the UI, not the entity
```

- 내용은 엔티티의 `data` 태그에 쓰므로 월드와 함께 저장됩니다. `ServerSync.display(entity)`로 다시 읽습니다(없거나 쓸 수 없는 내용이면 `null`).
- `DisplayContent`는 잘못된 id나 크기, 8KB를 넘는 params, 문자열·숫자·불리언이 아닌 param에 `IllegalArgumentException`을 던집니다.
- 자주 바뀌는 값에는 `ServerSync.set`과 `{server.key}`를 쓰세요. params를 바꾸면 문서를 다시 불러옵니다.
- 태그 형식, 명령어, 제한은 [서버 동기화](Server-Sync-ko#월드에-놓는-표시물)에 있습니다. 클라이언트의 `UiApi.displays()` 목록에는 이 표시물이 나오지 않습니다.

## 번역

```java
String title = I18n.tr("mymod.shop.title");                 // current language, %s filled from the arguments
String line = doc.translate("shop.bought", item, count);    // the document's pack lang files first, then the game's
Msg later = I18n.msg("mymod.shop.sold", item);              // key + arguments, translated where it is shown
```

- 클라이언트에서 `I18n.tr`은 게임의 언어 표를 보므로 모드의 `assets/<modid>/lang/<language>.json`이 그대로 동작합니다. 모르는 키는 키를 돌려줍니다.
- 게임 언어 표가 없는 곳(전용 서버, 플레이어에게 보낸 `Msg`의 영어 대체값)에서는 키를 모드 자신의
  `assets/<modid>/lang/<language>.json`에서, 그다음 `en_us.json`에서 찾습니다. 모드 id는 키의 첫 마디(`mymod.shop.title`)나 둘째 마디(`item.mymod.gem`)입니다.
- `UiDocument.translate`는 `{t:key}`와 같은 순서를 씁니다: 문서의 팩(`lang/<language>.json`, 그다음 `en_us`), 그다음 게임([번역](Translations-ko)).
- Java에서 `setText`로 문서에 넣은 글자는 그때의 언어로 남습니다. 언어 변경을 따라가는 `{t:key}`를 문서에 쓰는 편이 좋습니다.
- 서버에서는 자기 키를 `Component.translatable(...)`로 보내세요. `ServerSync.set`으로 정한 값은 번역하지 않고 그대로 보여 줍니다.

## 스레드

| 코드 | 스레드 |
|---|---|
| 액션 핸들러, `onDocumentOpened`, `onDocumentClosed`, `UiEvent` 핸들러, 데이터 소스와 바인딩 공급자, 위젯 메서드 | 클라이언트(렌더) 스레드 |
| `UiApi.open`, `edit`, `editor` | 아무 스레드(클라이언트 스레드로 넘김) |
| `UiApi.displays()`, `UiDisplay` | 클라이언트 스레드 |
| 내 코드에서 부르는 그 밖의 `UiDocument`/`UiElement` 호출 | 클라이언트 스레드. 다른 곳에서는 `Minecraft.getInstance().execute(...)`를 쓰세요 |
| `ScriptModule.open`, `Session.call` | 문서의 스크립트 스레드. 게임 객체에는 `ctx.onRender` / `ctx.onRenderLater`를 쓰세요 |
| 서버 액션 핸들러, `ServerSync.open/close/set`, `setDisplay/clearDisplay` | 서버 스레드 |

## 알려진 제한

- 아직 Maven 아티팩트와 API 안정성 약속이 없습니다([Better UI/UX에 의존하기](#better-uiux에-의존하기) 참고).

더 많은 내용은 [알려진 한계](Known-Limitations-ko), [자주 묻는 질문](FAQ-ko), [문제 해결](Troubleshooting-ko)에 있습니다.

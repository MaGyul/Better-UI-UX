[English](UICSS-Reference) · **한국어**

# UICSS 레퍼런스

`.uicss`는 Better UI/UX의 스타일시트 언어입니다. CSS3 중 게임 UI에 맞는 부분에 Minecraft용 기능을 조금 더한 것입니다.
이 쪽에는 엔진이 이해하는 것을 모두 적었습니다. 스타일은 [게임 내 편집기](In-Game-Editor-ko#스타일-규칙과-키프레임)에서 실시간으로 고칠 수도 있습니다.

## 문법

### 스타일을 넣는 곳

```xml
<screen use="dim">
  <link rel="style" href="main.uicss" />
  <style>
    .title { color: #FFFF55; }
  </style>
  <label class="title" text="Hello" font-size="12" style="letter-spacing: 1" />
</screen>
```

- `<link rel="style" href="x.uicss"/>`(`rel="stylesheet"`도 됨)는 파일을 불러옵니다. 팩 안에서 경로는 문서 기준입니다([UI 팩](UI-Packs-ko)).
  팩 `manifest.json`의 `styles`는 모든 화면에 적용되며, 문서 자신의 시트보다 약합니다.
- `<style>`은 시트를 문서 안에 담습니다. 여기서는 `&`(중첩)와 `<`(`syntax: '<length>'`)를 그대로 쓸 수 있습니다. 블록은 `<![CDATA[ ]]>`로 감싼 것처럼 읽히며, 직접 감싸도 됩니다.
- 모든 속성은 XML 속성(`font-size="12"`)이나 `style=""` 안에 써도 됩니다.

### 캐스케이드

약한 것부터 강한 것 순서: 상속된 값 < 태그 기본값 < XML 속성 < 스타일시트 규칙(명시도, 그다음 순서) < 인라인 `style=""`.
시트의 `!important`는 보통의 인라인 값을 이깁니다. 인라인 `!important`는 모든 것을 이깁니다.
상호작용 상태 규칙(`:hover`, `:active`, `:focus` 등)도 같은 순서를 따릅니다. `#play { background: green }`은 `button:hover { background: gray }` 아래에서도 초록색을 유지하고, 인라인 `style=""`는 보통의 상태 규칙 선언을 이깁니다. 상태 규칙이 이기게 하려면 `!important`를 붙이세요(인라인 `!important`가 여전히 가장 강함).

상속되는 속성: `color shadow text-align cursor font-style font-family font-size line-height letter-spacing font-weight white-space
text-transform visibility pointer-events accent-color text-indent word-break overflow-wrap`, 그리고 모든 `--variables`.

### 규칙과 at 규칙

| 기능 | 지원 |
|---|---|
| 규칙 | `selector, selector { prop: value; }`, 주석 `/* */`, `!important`. 따옴표 안의 문자열에는 `{`, `}`, `;`, `/*`가 들어갈 수 있습니다(`content: "}"`). 문자열 안의 따옴표는 백슬래시로 이스케이프합니다(`"a\"b"`). 닫히지 않은 문자열은 그 줄 끝에서 끝납니다 |
| 변수 | `--name: value`, `var(--name, fallback)`. CSS처럼 상속됩니다. 이름은 대소문자를 구분합니다(`--mainColor`와 `--maincolor`는 다름). 자기 자신을 참조하거나 순환에 속한 변수(대체값 안의 참조도 셈), 대체값 없이 정의되지 않은 변수를 참조하는 변수, 펼친 결과가 16K자를 넘는 변수, 일반 값에서 참조 32단계보다 먼 변수는 무효이며, 이때 `var()`는 대체값을 씁니다. 대체값은 8단계까지 중첩할 수 있습니다 |
| `@import` | `@import "file.uicss" [media query];`나 `@import url(file.uicss);`. 가져온 시트가 먼저 적용됩니다(더 약함) |
| `@media` | 아래 참고 |
| `@supports` | `(prop: value)`(이 쪽의 모든 속성에서 참), `selector(...)`, `not` / `and` / `or` |
| `@keyframes` | [애니메이션](#애니메이션) 참고 |
| `@property` | 애니메이션할 수 있는 타입 있는 변수를 등록합니다. [등록된 변수](#등록된-변수-property) 참고 |
| `@charset`, `@namespace` | 받아들이고 무시합니다 |
| 그 밖의 at 규칙 | 경고와 함께 건너뜁니다 |

`@media` 기능: `width`, `height`, `aspect-ratio`, `orientation`(`min-`/`max-`나 범위 문법: `(width >= 300px)`, `(300px <= width)`, `(300px <= width < 800px)`), `hover` / `any-hover`(항상 `hover`),
`pointer` / `any-pointer`(항상 `fine`), `prefers-color-scheme`(항상 `dark`), `prefers-reduced-motion`(플레이어가 [`[screens] reducedMotion`](Configuration-ko#screens)을 켜면 `reduce`. Minecraft에는 이런 설정이 없음),
그리고 게임 전용 `gui-scale`(`(min-gui-scale: 3)`, `(gui-scale >= 2)`). `and`, `not`, `only`, 쉼표로 묶을 수 있습니다. 미디어 타입은 `all`과 `screen`입니다.
뷰포트는 GUI 픽셀 단위의 화면 크기이므로 GUI 배율에 따라 바뀝니다.

### 값

| 종류 | 받는 값 |
|---|---|
| 숫자 | 단위 없는 숫자는 GUI 픽셀입니다: `padding: 4` = `padding: 4px` |
| 길이 단위 | `px em rem ch ex pt pc in cm mm q vw vh vmin vmax svw svh lvw lvh dvw dvh vi vb %`. `1rem = 8px`(Minecraft 글꼴 높이). `1em`은 요소의 `font-size`(바꾸지 않았으면 8px)이고, `ch`는 0.75em, `ex`는 0.625em입니다. 뷰포트 변형 단위는 모두 `vw`/`vh`와 같습니다 |
| 수식 | `calc() min() max() clamp()`. 크기 속성(`width height min-/max-* flex-basis top right bottom left`)은 백분율을 섞어 쓸 수 있습니다(`calc(100% - 20px)`, `calc(100% - 2vw)`, `calc(50% + 1em)`, 일차식만). 그 밖의 곳에서는 식에 `%`가 들어가면 안 됩니다 |
| 키워드 | `inherit initial unset revert`, `currentColor` |
| 각도, 시간 | `deg turn rad grad`; `s ms` |
| 색 | `#RGB #RGBA #RRGGBB #RRGGBBAA`(알파는 **마지막**), `rgb() rgba() hsl() hsla() hwb() lab() lch() oklab() oklch()`, CSS 색 이름 148개, `transparent`, Minecraft 팔레트(`mc-black mc-dark-blue mc-dark-green mc-dark-aqua mc-dark-red mc-dark-purple mc-gold mc-gray mc-dark-gray mc-blue mc-green mc-aqua mc-red mc-light-purple mc-yellow mc-white`) |
| 색 함수 | `color-mix(in srgb, a [p%], b [p%])`(어떤 색 공간을 적든 항상 sRGB로 섞음), `light-dark(light, dark)`(항상 dark 쪽) |

## 선택자

| 종류 | 지원 |
|---|---|
| 기본 | `type`, `*`, `#id`, `.class` |
| 속성 | `[a]` `[a=v]` `[a~=v]` `[a\|=v]` `[a^=v]` `[a$=v]` `[a*=v]`, 대소문자를 무시하려면 ` i`를 붙임 |
| 결합자 | 자손(공백), `>`, `+`, `~` |
| 구조 | `:root :empty :first-child :last-child :only-child :first-of-type :last-of-type :only-of-type`, `odd`, `even`, `an+b`를 받는 `:nth-child() :nth-last-child() :nth-of-type() :nth-last-of-type()`, 그리고 `:nth-child(an+b of selector)` |
| 논리 | `:not() :is() :where()`(`:matches()` = `:is()`), 상대 선택자를 받는 `:has()`: `:has(.x)`, `:has(> .x)`, `:has(+ .x)`, `:has(~ .x)`, `:has(a, b)` |
| 요소 상태 | `:disabled :enabled :checked :placeholder-shown :read-only :read-write :required :optional :valid :invalid`(`:invalid`는 `<form>` 검사가 붙임). `:read-write`는 `readonly`가 없는 활성화된 `<textfield>`나 `<textarea>`에 걸리고(`readonly=""`와 `readonly="readonly"`는 읽기 전용으로 침), 나머지는 모두 `:read-only`입니다. `:checked`와 `:required`는 HTML 규칙(있고 `"false"`가 아님)을 씁니다. 선택자는 실제 속성을 읽으므로 단방향으로 바인딩한 플래그(`checked="{x}"`)는 꺼짐으로 칩니다([내장 태그 → 입력](Built-in-Tags-ko#입력)) |
| 상호작용 | `:hover :active :focus :focus-visible :focus-within` |
| 가상 요소 | `::before`, `::after`(옛 형식 `:before`/`:after`도 받음) |

**상호작용 상태**는 선택자의 어느 단계에서나 됩니다(`.card:hover .title`, `#a:hover + #b`, `:not(:hover)`). 그릴 때 검사합니다.
상태 규칙은 레이아웃 속성(`width`, `margin`, `padding`, `gap`, `font-size`, `display` 등)을 바꾸거나, 그 속성들을 움직이는 키프레임의 `animation`을 시작할 수도 있습니다. 이때는 상태가 바뀌면 화면을 다시 배치합니다.
칠하기 속성만 바뀌면 다시 배치하지 않습니다. `:focus-visible`은 Tab으로 옮긴 포커스와 입력칸에 걸립니다.

**`::before` / `::after`**에는 `content`가 있어야 합니다.

```css
.item::before { content: "> "; color: mc-gray; }
.link::after  { content: " (" attr(title) ")"; }
```

- `content`는 문자열(`\201C` 같은 이스케이프 가능), `attr(name)`, `counter()`, `counters()`를 받습니다([카운터](#카운터와-생성-콘텐츠)). `none`과 `normal`은 아무것도 만들지 않습니다.
- `label`/`button`에서는 글자를 그 요소의 글자 앞/뒤에 붙입니다. 컨테이너에서는 가상 label이 첫 번째/마지막 자식이 됩니다.
  그림이나 위젯 같은 다른 요소에는 생기지 않습니다. 가상 요소는 클릭, 선택, 편집할 수 없고, 그 규칙은 원래 요소에는 적용되지 않습니다.

## 박스 모델과 레이아웃

### 크기와 간격

| 속성 | 값 | 비고 |
|---|---|---|
| `width` `height` | 길이, `%`, `auto`, `fill` | `fill`은 남은 공간을 차지합니다 |
| `min-width` `max-width` `min-height` `max-height` | 길이, `%` | |
| `box-sizing` | `border-box`(기본값), `content-box` | |
| `aspect-ratio` | `16/9`, `1.5`, `auto 4/3` | |
| `margin`, `margin-top/-right/-bottom/-left` | 값 1–4개, `auto` | `auto`는 `row`/`column`/flex 안에서 주축과 교차축으로 가운데 정렬합니다 |
| `padding`, `padding-top/-right/-bottom/-left` | 값 1–4개 | |

테두리는 레이아웃 공간을 차지합니다(패딩에 더해짐).

### Flex

`<row>`/`<column>`은 flex 컨테이너이고, `display: flex`나 `inline-flex`인 컨테이너도 그렇습니다.

| 속성 | 값 | 비고 |
|---|---|---|
| `flex-direction` | `row row-reverse column column-reverse` | |
| `flex-wrap` | `nowrap wrap wrap-reverse` | |
| `gap` `row-gap` `column-gap` | 길이 | `grid-gap`은 `gap`의 별칭 |
| `justify-content`(= `justify`) | `start center end space-between space-around space-evenly` | `flex-start`/`flex-end`도 받음 |
| `align-items`(= `align`), `align-self` | `start center end stretch` | `baseline`/`normal`은 `start`로 동작 |
| `align-content` | `start end center stretch space-between space-around space-evenly normal` | 접힌 줄들을 나눠 배치 |
| `flex-grow`(= `grow`) | 숫자 | |
| `flex-shrink` | 숫자 | **기본값 0**: 줄어들게 한 요소만 줄어듭니다 |
| `flex-basis` | 길이, `%`, `auto` | |
| `flex` | `1`, `0 0 auto`, `1 1 0`, `none`, `auto` | 단축 속성 |
| `order` | 정수 | |

### 그리드

`<grid>`는 그리드이고, `display: grid`(또는 `inline-grid`)인 일반 컨테이너도 그렇습니다.

| 속성 | 값 |
|---|---|
| `grid-template-columns` `grid-template-rows` | 길이, `%`, `fr`, `auto`, `repeat(N, …)`, `repeat(auto-fill \| auto-fit, minmax(100px, 1fr))`, `minmax()`, 줄 이름 `[name]`. 트랙은 1000개까지. `repeat()`/`minmax()`가 8단계보다 깊게 중첩되면 목록 전체가 무효입니다 |
| `grid-template-areas` | `"head head" "side main"` |
| `grid-auto-flow` | `row column dense`, `row dense`, `column dense` |
| `grid-auto-rows` `grid-auto-columns` | 트랙 크기 |
| `grid-column` `grid-row` | `2`, `span 2`, `1 / span 2`, `1 / 3`, 음수 줄 번호(`1 / -1`). 브라우저처럼 그리드는 최대 1000행 1000열입니다. 줄 번호와 span은 1000(−1000)으로 잘리고, 들어갈 자리가 없는 요소는 마지막 칸에 겹칩니다 |
| `grid-column-start/-end` `grid-row-start/-end` | 줄 번호, 이름, `span N` |
| `grid-area` | 영역 이름, 또는 `row / column / row-end / column-end` |
| `justify-items` `align-items`, `place-items` | 칸 안 정렬 |
| `justify-self` `align-self`, `place-self` | 요소별 정렬 |
| `justify-content` `align-content`, `place-content` | 트랙 정렬 |
| `gap` `row-gap` `column-gap` | 길이 |
| `columns`(XML 속성) | 템플릿이 없는 `<grid>`의 열 수 |

칸 정렬의 기본값은 `display: grid`에서는 `stretch`지만 `<grid>` 태그에서는 `start`로 남아 있습니다. `fit-content(L)` 트랙은 내용 크기만큼, 최대 `L`(px나 %)까지 차지합니다. `min-content`와 `max-content` 트랙은 `auto`처럼 동작합니다(`min-content`는 경고).

### 위치와 보이기

| 속성 | 값 | 비고 |
|---|---|---|
| `position` | `static relative absolute fixed sticky` | `relative`는 제자리에서 옮깁니다. `absolute`는 가장 가까운 위치 지정 조상(없으면 부모) 기준, `fixed`는 화면 기준입니다. `sticky`는 `<scroll>`의 직접 자식에서만 되며, 지나가는 형제들 위에 그려집니다 |
| `top` `right` `bottom` `left` | 길이, `%` | |
| `z-index` | 정수 | 그리는 순서와 클릭 순서 |
| `anchor`, `x`, `y` | `top-left top top-right left center right bottom-left bottom bottom-right`; 오프셋 | stack/panel 컨테이너 안에서의 배치 |
| `display` | `none`, `flex`, `inline-flex`, `grid`, `inline-grid` | `block`은 기본 레이아웃을 유지합니다. `inline`, `inline-block`, `contents`는 아무것도 바꾸지 않고 경고를 냅니다 |
| `visible`(XML 속성) | `true` / `false` | `false`면 요소와 그 자리를 없앱니다 |
| `visibility` | `visible hidden collapse` | 자리는 유지하되 아무것도 그리지 않고 입력도 받지 않습니다. 상속됩니다 |
| `pointer-events` | `auto none` | `none`이면 클릭이 통과합니다(버튼 위의 장식 등). 상속되며, 자식이 다시 `auto`로 정할 수 있습니다 |
| `overflow` | `visible`, `hidden`, `clip` | `hidden`과 `clip`은 자식을 잘라 냅니다(`border-radius`와 함께면 둥글게). `scroll`과 `auto`는 아무것도 바꾸지 않고 경고를 냅니다. 대신 `<scroll>` 태그를 쓰세요 |

## 칠하기

### 배경과 그림

| 속성 | 값 |
|---|---|
| `background-color` | 색 |
| `background-image` | `url(file.png)`, `url(namespace:path)`, `minecraft("path")`, `sprite("path")`, 그라디언트, `shader("file.fsh", args…)`([셰이더](Shaders-ko)). 쉼표로 구분한 레이어(맨 위 레이어부터) |
| `background-size` | `auto cover contain`, `<w> [<h>]` |
| `background-position` | 키워드, 길이, `%`, `right 10px bottom 5px` |
| `background-repeat` | `repeat repeat-x repeat-y no-repeat space round`, 또는 축마다 하나(`repeat no-repeat`). `space`는 온전한 타일을 고른 간격으로 펼치고, `round`는 타일을 늘려 정수 개가 맞게 합니다 |
| `background-origin` `background-clip` | `border-box padding-box content-box` |
| `background` | 전체 단축 속성: `#102030 url(a.png) center / cover no-repeat, linear-gradient(…)` |
| `object-fit` | `fill contain cover none scale-down`(`<image>`/`<video>`용) |
| `object-position` | `background-position`과 같음 |
| `image-shader` | `shader("file.fsh", args…)`: `<image>`/`<video>`를 팩 셰이더로 그립니다([셰이더](Shaders-ko)). 셰이더를 쓸 수 없으면 그냥 그림을 보여 줍니다 |

그림 소스:

- `url()` 경로는 팩 안의 파일 기준입니다. 원격 주소(`http`)는 받지 않습니다.
- `minecraft("block/dirt")`는 `minecraft:textures/block/dirt.png`의 줄임입니다. 다른 네임스페이스도 됩니다: `minecraft("create:block/x")`. 경로가 이미 `textures/`로 시작하거나 `.png`로 끝나면 덧붙이지 않습니다. 움직이는 텍스처(`minecraft("block/water_still")`)는 아틀라스의 현재 프레임을 써서 게임 속도로 움직입니다.
- `sprite("widget/button")`(= `url(sprite:minecraft:widget/button)`)는 GUI 아틀라스 스프라이트입니다(`textures/gui/sprites/` 아래). 스프라이트 자체의 나인 슬라이스/타일 배율을 따릅니다.

```css
.panel { background: minecraft("block/dirt") repeat; background-size: 32px; }
```

**그라디언트**: `linear-gradient()`(`to top|bottom|left|right|top right …`, `Ndeg`), `radial-gradient([circle|ellipse] [closest-side|farthest-side|closest-corner|farthest-corner] [at position], …)`,
`conic-gradient([from angle] [at position], …)`, `repeating-linear-gradient()`, `repeating-radial-gradient()`. 정지점은 여러 개, `%` 위치와 함께 쓸 수 있습니다.
모드의 셰이더가 있으면 정확하게, 안티에일리어싱해서 그립니다. 셰이더가 없는 백엔드에서는 근사합니다: 각도는 가장 가까운 축으로 맞추고, 원형은 중심 띠 최대 6개로, 원뿔형은 단색으로, 반복 그라디언트는 한 주기만 그립니다.

### 테두리, 모서리, 그림자

| 속성 | 값 | 비고 |
|---|---|---|
| `border`, `border-top/-right/-bottom/-left` | `1px solid red`, 또는 너비만 | |
| `border-width`, `border-*-width` | 값 1–4개; `thin medium thick` = 1 2 3 | |
| `border-color`, `border-*-color` | 색 1–4개 | |
| `border-style` | `solid dashed dotted double hidden none` | `double`은 테두리가 3px 이상일 때 두 줄을 그립니다(더 얇으면 solid). `dashed`/`dotted`는 각진 모서리에서만 됩니다(둥글면 solid). `hidden`은 `none`과 같습니다 |
| `border-radius`, `border-top-left-radius` … | 값 1–4개, px나 `%` | `/`가 있으면 첫 번째 값만 씁니다 |
| `border-image`, `border-image-source/-slice/-width/-outset/-repeat` | `url(a.png) <slice> [fill] [/ <width> [/ <outset>]] [stretch \| repeat \| round \| space]` | 나인 슬라이스 테두리. `sprite()`와 `minecraft()`도 됩니다 |
| `box-shadow` | `[inset] ox oy [blur [spread]] color`, 쉼표로 구분한 목록 | 상자 뒤에 그립니다(반투명한 배경 너머로 비침) |
| `outline`, `outline-width/-color/-style/-offset` | `border`와 같음 | 레이아웃에 영향 없음. 색 기본값은 `color` |
| `clip-path` | `inset(t r b l [round r])`, `circle(r at x y)`, `ellipse(rx ry at x y)` | 직사각형 클립으로 근사합니다(계단 모양 가장자리). 마우스 판정에는 쓰지 않습니다 |

둥근 모서리, 너비가 고른 solid 테두리, 흐린 그림자, `inset` 그림자, 둥근 그림/영상은 모서리마다 반지름이 달라도 모드의 셰이더가 한 번에 매끄럽게 그립니다.
점선 테두리, 변마다 너비가 다른 테두리, 그림의 일부 영역(`uv`)은 직사각형 기반 근사로 대신 그립니다.
모서리 반지름, 테두리 너비, 그림자 흐림/오프셋, 그라디언트 모양(각도, 위치, 반복)의 조합마다 별도의 셰이더 변형이 있으며,
처음 그릴 때 컴파일합니다. 가장 최근에 쓴 64개를 남겨 두고, 그보다 많으면 지난 프레임에 그리지 않은 변형을 프레임 끝에 해제합니다.
새로 연 화면은 필요한 변형을 모두 바로 컴파일합니다. 변형이 바뀌는 동안(`border-radius`, 그림자 흐림, 그라디언트를 애니메이션할 때)은
프레임마다 새 변형을 16개까지만 컴파일하고, 더 필요한 프레임은 그 프레임에서만 나머지를 근사로 그립니다.
불투명도와 페이드는 새 변형이나 그라디언트 텍스처를 만들지 않습니다.
`overflow: hidden`과 `border-radius`를 함께 쓰면 모서리 띠마다 자식을 다시 그려 둥근 모양으로 자릅니다. 무거운 자식이 많으면 비용이 더 듭니다.

### 글자

`label`과 `button`에 적용되며, 위젯도 일부를 따릅니다(아래 참고).

| 속성 | 값 | 비고 |
|---|---|---|
| `color` | 색 | |
| `font-size` | 길이, `em`, `rem`, `%`, `xx-small … xx-large`, `smaller`, `larger` | 부모 기준. 고르게 확대/축소하며 2–64px |
| `font-weight` | `normal bold bolder lighter`, 숫자 | `bold`, `bolder`, 600 이상은 굵게 |
| `font-style` | `normal italic oblique` | |
| `font-family` | `default`, `uniform`, `alt`, `illageralt`, `namespace:path` | 목록에서 처음 아는 이름을 씁니다. `serif` 등은 건너뜁니다 |
| `font` | `[italic] [bold\|N] <size>[/<line-height>] <family>` | 단축 속성 |
| `line-height` | 단위 없는 배수나 길이 | |
| `letter-spacing` | 길이 | |
| `text-align` | `left center right start end justify` | `justify`는 마지막 줄은 건너뜁니다 |
| `vertical-align` | `top middle bottom`(`center` = `middle`, `baseline` = `top`) | 버튼의 기본값은 `middle`, 그 밖은 `top` |
| `white-space` | `pre`(기본값), `nowrap`, `normal`, `pre-wrap`, `pre-line`, `break-spaces` | `normal`/`pre-wrap`/`pre-line`/`break-spaces`는 상자 너비에서 줄을 바꿉니다 |
| `word-break` | `normal`, `break-all`, `break-word` | `break-all`은 아무 데서나 줄을 바꾸고, 상자보다 넓은 단어는 언제나 끊습니다. `keep-all`은 경고를 내고 `normal`처럼 동작합니다 |
| `text-indent` | 길이 | 첫 줄에 적용 |
| `text-transform` | `none uppercase lowercase capitalize` | |
| `text-overflow` | `clip`, `ellipsis` | |
| `text-decoration`, `text-decoration-line` | `underline line-through overline` [style] [색] | |
| `text-decoration-style` | `solid double dashed dotted wavy` | |
| `text-decoration-color` | 색 | |
| `text-shadow` | `none`, `<x> <y> [blur] [colour]`, 쉼표로 구분한 목록 | `none`은 Minecraft 글자 그림자를 없앱니다. 오프셋과 색(기본값은 글자 색)을 주면 그 그림자를 그리며, 흐림은 그리지 않습니다(경고) |
| `shadow` | `true` / `false` | XML 속성과 같은 스위치 |

줄이 바뀌는 글은 stack, flex row/column, 그리드 칸, `scroll`, 높이가 자동인 컨테이너에서 줄 수만큼 상자를 키웁니다.
`overflow-wrap`(과 옛 `word-wrap`)은 받지만 따로 하는 일은 없습니다. `break-word`처럼 상자보다 넓은 단어는 언제나 끊습니다.

위젯(`checkbox radio slider progress tabs`)은 글자에 `font-size font-weight letter-spacing text-transform color`를 씁니다. 그리는 모습만 바뀌고 기본 크기는 바뀌지 않습니다.
`textfield`와 `select`는 `font-size font-weight letter-spacing color`를 따릅니다(`select`는 `text-transform`도).

### 변환, 불투명도, 필터

| 속성 | 값 | 비고 |
|---|---|---|
| `opacity` | `0`–`1` 또는 `0%`–`100%` | 하위 트리 전체, 위젯(진행 막대 등), 그 안의 아이템에 적용됩니다(`<player-model>`은 불투명하게 남음) |
| `transform` | `translate() translateX() translateY() scale() scaleX() scaleY() rotate() rotateZ() skew() skewX() skewY() matrix()` | 왼쪽부터 합성합니다 |
| `transform-origin` | 키워드, px, `%` | 기본값은 가운데 |
| `translate` | `x [y]` | |
| `scale` | `sx [sy]`(숫자나 `%`, 예: `150%`) | |
| `rotate` | 각도(`45deg`, `0.25turn`, `1rad`, `100grad`) | |
| `translate-x` `translate-y` | 길이(`px`, `em`, 상자 자신의 너비/높이 기준 `%`) | 옛 형식이지만 여전히 됩니다 |
| `filter` | `brightness() contrast() grayscale() sepia() saturate() hue-rotate() invert() opacity() drop-shadow()` | 요소와 자손에 적용 |

개별 변환 속성은 CSS 순서로 합쳐집니다: `translate` → `rotate` → `scale` → `transform`.
변환된 상자의 클릭과 마우스 올림은 바뀐 위치에서 판정하며, 안의 위젯(슬라이더 등)은 변환된 좌표를 받습니다.
상자는 클릭에 쓰는 변환과 똑같이 그리므로, 옛 속성에서도 `%`, `em`, `turn`, `rad`, `grad`가 `transform`에서와 똑같이 동작합니다.

필터는 단색 채우기, 그라디언트, 글자의 색을 바꾸고, 그림은 셰이더로 픽셀마다 바꿉니다(셰이더가 없으면 밝기만 색조로 흉내 냄).
`drop-shadow()`는 배경이 있는 요소에 상자 모양 그림자를 그립니다. 글자나 그림의 모양을 따르지는 않습니다.

### 위젯과 요소 속성

| 속성 | 쓰는 곳 |
|---|---|
| `accent-color` | 체크박스, 슬라이더, 진행 막대의 기본 강조 색(상속). 정해 두면 `check-color`, `fill-color`, `bar-color`가 이깁니다 |
| `check-color` `fill-color` `bar-color` | 체크 표시, 슬라이더 채움, 진행 막대 |
| `hover-background` `pressed-background` `disabled-background` | 버튼의 상태별 기본 색(직접 정한 `background`가 이김) |
| `scrollbar-width` | `<scroll>` 막대: `auto thin none`이나 px |
| `scrollbar-color` | `<scroll>` 막대: `<thumb> [<track>]` |
| `tint` | 그림에 곱하는 색 |
| `backdrop` | `<dialog>` 뒤의 화면을 어둡게 하는 색 |
| `cursor` | `default auto pointer text crosshair ew-resize col-resize ns-resize row-resize move grab grabbing all-scroll not-allowed no-drop`. 상속됩니다 |
| `use`, `block-size`, `block-tint` | `<screen>`의 화면 배경(`blur`, `dim`, 블록 텍스처 id만 받는 `block:<id>`; 블록 타일의 크기와 색) |

`text src uv tex item count size value min max step placeholder options group title tooltip modal enabled checked onclick onchange onsubmit` 같은 요소 속성도
속성과 스타일이 한 맵을 공유하기 때문에 속성 이름으로 받기는 하지만, 마크업에 쓰는 것입니다. [내장 태그](Built-in-Tags-ko)와 [UIML 레퍼런스](UIML-Reference-ko)를 참고하세요.

### 카운터와 생성 콘텐츠

```css
.list   { counter-reset: item; }
.item   { counter-increment: item; }
.item::before { content: counter(item, upper-roman) ". "; }
```

`counter-reset`, `counter-increment`, `counter-set`. `content` 안에서 `counter(name[, style])`와 `counters(name, "separator")`로 읽습니다. 카운터 값은 32비트 정수입니다. 너무 커지면 한계값에 멈추며, 이때 `counter-increment`는 한 바퀴 돌지 않고 거기서 멈춥니다. 스타일: `decimal decimal-leading-zero lower-alpha upper-alpha lower-latin upper-latin lower-roman upper-roman disc circle square none`.

## 애니메이션

```css
button { transition: background 0.15s ease, width 0.2s ease-out; }
button:hover { background: #7777AA; width: 120; }

@keyframes pulse { from { opacity: 1; } 50% { opacity: 0.4; } to { opacity: 1; } }
.badge { animation: pulse 1s ease-in-out infinite; }
```

| 속성 | 값 |
|---|---|
| `transition` | `prop duration [easing] [delay]`, 쉼표로 구분한 목록, `all`, `none` |
| `transition-property/-duration/-timing-function/-delay` | 개별 속성 |
| `animation` | `name duration [easing] [delay] [count \| infinite] [direction] [fill-mode]`, 쉼표로 구분한 목록(같은 속성에서는 뒤의 것이 이김) |
| `animation-name/-duration/-timing-function/-delay/-iteration-count/-direction/-fill-mode` | 개별 속성. direction은 `normal reverse alternate alternate-reverse`, fill은 `none forwards backwards both` |
| `animation-play-state` | `running paused` |

개별 속성은 단축 속성의 해당 부분만 덮어씁니다(`:hover { transition-duration: 100ms }`). 나중에 쓴 단축 속성은 앞의 개별 속성을 지웁니다.
이징: `linear ease ease-in ease-out ease-in-out cubic-bezier() steps(n[, jump-*]) step-start step-end spring`.
스크립트와 Java로도 애니메이션할 수 있습니다(`element.animate().to(...)`, [스크립트](Scripting-ko)와 [Java API](Java-API-ko) 참고).
그런 애니메이션이 끝나면 끝 값이 요소의 인라인 `style=""`에 기록되어 남습니다(Web Animations의 `commitStyles()`와 비슷).
다른 인라인 값처럼 보통의 `:hover`/`:active`/`:focus` 규칙을 이기게 됩니다. `height: 40`으로 애니메이션한 뒤에는 `#p:hover { height: 60 }`이 더는 적용되지 않습니다.
인라인 값이 없고 요소의 현재 값으로 끝나는 칠하기 속성(`scale: 1.25`에서 `1`로 돌아오는 등장 효과 등)은 기록하지 않으므로, 그 속성의 상태 규칙은
계속 동작합니다. 레이아웃 속성은 항상 기록합니다. 속성을 다시 상태 규칙에 맡기려면 애니메이션이 끝날 때 인라인 값을 지우세요
(`.onFinish(() -> el.setStyle("height", null))`).

**움직일 수 있는 것:**

- 등록된 변수(`@property`, 아래)와 그 변수를 쓰는 속성.
- 칠하기 속성(다시 배치하지 않음): `opacity translate-x translate-y translate scale rotate transform transform-origin filter background color border-color border border-radius box-shadow outline-color outline-width outline-offset tint`.
- 레이아웃 속성: `width height min-/max-width min-/max-height margin padding gap row-gap column-gap x y font-size letter-spacing line-height`.
  움직이는 동안 화면을 매 프레임 배치하므로 이웃 요소도 함께 밀립니다.
  애니메이션이 끝나면 이 배치도 멈춥니다. `forwards`일 때도 마찬가지입니다.

값이 여럿인 margin(`4 8`), `%`, `box-shadow` 목록은 항목별로 보간합니다. `transform` 목록은 함수 이름과 개수가 맞으면 함수별로 보간합니다(`none`은 효과 없는 같은 목록으로 침).
보간할 수 없는 쌍(`auto`/`fill` ↔ 숫자)은 중간에서 바뀝니다. 단위 없는 `0`은 다른 값의 단위를 따릅니다(`translate: 0 -8px` → `0 0`은 매끄럽게 움직임).

트랜지션은 요소가 처음 받는 스타일에서는 시작하지 않으므로 `transition`은 `:hover`에만 두지 말고 기본 규칙(`button { transition: … }`)에 두세요.
상태 규칙에서 정한 `transition`이나 `animation`(`.b:hover { animation: pulse 1s infinite; }`)은 화면을 다시 배치해도(바인딩이나 클래스 변경)
진행 상태를 유지하고, 상태 자체가 바뀔 때만 처음부터 다시 시작합니다.

**타이밍.** 화면의 애니메이션은 처음 칠해지는 프레임에서 시작하므로, 화면을 여는 작업 때문에 앞부분이 날아가지 않습니다.
게임 안에서 애니메이션 시계는 프레임마다 최대 34ms씩 갑니다. 느린 프레임(예: 싱글플레이가 일시 정지될 때의 멈칫함)에서는 일부를 건너뛰지 않고 애니메이션이 느려집니다.

### 등록된 변수 (`@property`)

`@property`로 등록한 변수는 타입이 있으므로 `transition`과 `@keyframes`로 움직일 수 있고, 그 변수를 쓰는 속성은 모두 프레임마다 따라갑니다(다른 변수나 `calc()`를 거쳐도). 레이아웃 속성이 쓰면 움직이는 동안 화면을 다시 배치합니다.

```css
@property --w { syntax: '<length>'; inherits: false; initial-value: 40px; }
.bar { --w: 40px; width: calc(var(--w) + 4px); transition: --w 200ms ease; }
.bar:hover { --w: 120px; }

@property --glow { syntax: '<color>'; inherits: true; initial-value: #000000; }
@keyframes pulse { 50% { --glow: #55FFFF; } }
.card { animation: pulse 2s infinite; border-color: var(--glow); }
```

- `syntax`: `<number>`, `<integer>`, `<length>`, `<percentage>`, `<length-percentage>`, `<color>`, `<angle>`, `<time>`, 키워드, `|`로 나열한 선택지, `*`(아무 값). `inherits`와, `syntax`가 `*`가 아니면 `initial-value`도 필수입니다. 하나라도 빠진 규칙은 경고와 함께 건너뜁니다.
- 타입이 틀린 값은 `initial-value`가 됩니다. `inherits: false`면 자식이 물려받지 않습니다. 상속되는 변수가 부모에서 움직이면 그것을 쓰는 자식도 함께 움직입니다.
- 등록하지 않은 변수는 전처럼, 브라우저에서처럼 한 번에 바뀝니다.

### 닫힐 때 애니메이션

화면은 들어올 때뿐 아니라 나갈 때도 애니메이션할 수 있습니다. 팩 화면이 게임으로 돌아가기 직전에 모드는 루트 `<screen>`에 `closing` 속성을 붙이고, 시작된 애니메이션이 끝날 때까지 화면을 유지합니다.

```css
@keyframes slide-in  { from { translate: -40 0; opacity: 0 } to { translate: 0 0; opacity: 1 } }
@keyframes slide-out { from { translate: 0 0; opacity: 1 } to { translate: -40 0; opacity: 0 } }
.panel { animation: slide-in 220ms ease-out; }
screen[closing] .panel { animation: slide-out 180ms ease-in forwards; }
```

- 화면의 스타일 중 선택자에 `[closing`이 들어 있거나 루트에 `close-delay="250ms"`(고정 대기)가 있을 때만 켜집니다. `close-delay="none"`(또는 `0`)이면 끕니다.
- 화면은 실행 중인 유한한 트랜지션, `@keyframes`, 스크립트 애니메이션을 기다립니다. `infinite`와 `paused`인 것은 기다리지 않습니다. 기다리는 시간은 최대 2초입니다(`close-delay`는 5초).
- 패널이 열린 모습으로 되튀지 않도록 `forwards`를 쓰세요. 화면이 닫히기 바로 전 프레임에는 문서를 그리지 않습니다.
- 닫히는 동안 입력은 막힙니다. Esc를 한 번 더 누르면 바로 닫힙니다.
- 게임으로 돌아가며 닫히는 화면에 적용됩니다: Esc, `close` 액션, `screen.close()/back()`, `game.resume()`, 연결된 바닐라 "게임으로 돌아가기" 버튼.
  다른 화면(부모, 자식, 서버나 다른 모드가 여는 화면)으로 가거나 월드를 떠날 때는 바로 닫힙니다.
- 컨테이너 화면(인벤토리, 상자 등)을 대체한 화면도 애니메이션하며 나갑니다. 컨테이너는 서버에서 바로 닫히고(들고 있던 아이템이 돌아가고 상자가 닫힘),
  화면에는 문서만 남습니다. 닫히는 동안 슬롯, 아이템, 들고 있는 아이템, 툴팁은 더 그리지 않습니다.
  어떤 코드가 컨테이너를 먼저 닫지 않고 닫는 컨테이너 화면은 여전히 바로 닫힙니다.
- 슬롯의 아이템은 칸과 함께 흐려집니다. 칸이 완전히 투명한 슬롯은 숨겨집니다(클릭도 안 됨).
  1:1 화면(`vanilla-slots`)에서는 `container-area` 요소(또는 루트)의 불투명도로 정합니다.

## 중첩

규칙 안에 규칙을 넣을 수 있습니다(CSS Nesting).

```css
.card {
  padding: 4;
  &:hover { background: #333344; }      /* .card:hover */
  .title { color: #FFFFFF; }            /* .card .title */
  > .icon { width: 16; }                /* .card > .icon */
  & + & { margin-top: 4; }              /* .card + .card */
  @media (max-width: 300px) { padding: 1; }
}
```

- `&`는 부모 선택자입니다. `&`가 없으면 안쪽 규칙은 자손이 되고, `>`, `+`, `~`로 시작하면 그 관계가 됩니다.
  부모가 여럿(`a, b`)이거나 `&`가 맨 앞에 있지 않으면 부모는 `:is(parent)`가 됩니다.
- 규칙 안의 `@media`와 `@supports`는 부모 선택자에 적용됩니다. 그 밖의 중첩된 at 규칙은 경고와 함께 건너뜁니다. 중첩은 8단계까지 됩니다.
- `<style>` 안에서는 `&`를 이스케이프하지 않고 써도 됩니다.

## 진단

파서는 너그럽습니다. 깨진 규칙은 건너뛰고 알려 주며, 시트의 나머지는 그대로 동작합니다. 경고에는 파일과 줄이 붙고, 로그, [오류 화면](Error-Overlay-ko)(개발 모드), [VS Code 확장](VS-Code-Extension-ko)에 나옵니다.

- **모르는 속성**: `Unknown property 'colour' (did you mean 'color'?)`. 값은 그래도 저장됩니다. `--variables`와 `-vendor-` 접두사가 붙은 속성은 보고하지 않습니다.
- **아는 속성의 잘못된 값**(`width: abc`, `opacity: red`, `display: flexx`, `filter: blur(2px)`): 경고를 내지만 값은 그래도 저장됩니다. 길이, 숫자, 색, 키워드 목록, 주요 단축 속성(`margin padding border border-radius box-shadow background font-weight flex grid-template-* transition animation content cursor font-family text-decoration filter`)을 검사하며, `var()`, `calc()`, `min()`, `max()`, `clamp()`, `attr()`, 바인딩을 쓰는 값은 검사하지 않습니다.
- **지원하지 않는 선택자나 가상 클래스**, **지원하지 않는 at 규칙**, **잘못된 `@import`**, **너무 깊은 중첩**: 그 규칙을 경고와 함께 건너뜁니다.
- `.uiml` 파일에 XML 속성으로 쓴 스타일 속성에도 같은 검사를 합니다.

## 아직 안 되는 것

- `filter`의 `blur()`와 `backdrop-filter`(게임은 프레임마다 전체 화면 블러를 하나만 줍니다. `<screen use="blur">`를 쓰세요). 쓰면 경고가 나옵니다.
- 3D 변환(`rotateX`, `rotateY`, `perspective` 등).
- `mix-blend-mode`, `background-blend-mode`.
- `clip-path: polygon()`과 `path()`.
- `@container`, `@layer`, `@scope`, `@font-face`(리소스 팩의 글꼴을 `font-family: namespace:path`로 쓰세요), `@page`.
- `::before`/`::after` 밖의 가상 요소(`::first-line`, `::first-letter`, `::placeholder` 등). `:target`, `:lang()`, `:any-link` 같은 가상 클래스.
- 문서 흐름 레이아웃: `display: block/inline/inline-block` 흐름, `float`, 표, 다단 레이아웃, `writing-mode`.
- 논리 속성(`margin-inline`, `inline-size` 등. 여기서 `block-size`는 화면 배경 타일 크기입니다)과 `inset` 단축 속성.
- 일반 컨테이너의 `overflow: scroll|auto`(`<scroll>`을 쓰세요), `scroll-snap`.
- `text-shadow` 흐림, `word-break: keep-all`, `min-content`/`max-content` 그리드 트랙.

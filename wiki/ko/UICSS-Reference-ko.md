[English](UICSS-Reference) · **한국어**

# UICSS 레퍼런스

`.uicss` 는 Better UI/UX 의 스타일시트 언어다. CSS3 중 게임 UI 에 의미 있는 부분에 마인크래프트 전용 기능을 조금 더했다.
이 문서는 엔진이 알아듣는 것을 모두 적는다. 스타일은 [인게임 에디터](In-Game-Editor-ko#스타일-규칙과-키프레임)에서 바로 고칠 수도 있다.

## 문법

### 스타일을 적는 곳

```xml
<screen use="dim">
  <link rel="style" href="main.uicss" />
  <style>
    .title { color: #FFFF55; }
  </style>
  <label class="title" text="Hello" font-size="12" style="letter-spacing: 1" />
</screen>
```

- `<link rel="style" href="x.uicss"/>`(`rel="stylesheet"` 도 된다)는 파일을 읽는다. 팩 안에서는 문서 기준 상대 경로다([UI 팩](UI-Packs-ko)).
  `manifest.json` 의 `styles` 는 팩의 모든 화면에 적용되고, 문서 자신의 시트보다 우선순위가 낮다.
- `<style>` 은 문서 안에 시트를 둔다. 중첩용 `&` 와 `<`(`syntax: '<length>'`)를 그대로 써도 된다: `<![CDATA[ ]]>` 로 감싼 것처럼 읽는다(직접 감싸도 된다).
- 모든 속성은 XML 속성(`font-size="12"`)이나 `style=""` 로도 쓸 수 있다.

### 캐스케이드

약한 것부터: 상속값 < 태그 기본값 < XML 속성 < 시트 규칙(특이도, 다음은 순서) < 인라인 `style=""`.
시트의 `!important` 는 인라인 일반 값을 이기고, 인라인 `!important` 가 최종 승자다.
상호작용 상태 규칙(`:hover`, `:active`, `:focus` …)도 같은 순서를 따른다. `#play { background: green }` 은 `button:hover { background: gray }` 아래에서도 초록이고,
인라인 `style=""` 은 상태 규칙의 보통 선언을 이긴다. 상태 규칙이 이기게 하려면 `!important` 를 붙인다(인라인 `!important` 는 그래도 이긴다).

상속되는 속성: `color shadow text-align cursor font-style font-family font-size line-height letter-spacing font-weight white-space
text-transform visibility pointer-events accent-color text-indent word-break overflow-wrap` 과 모든 `--변수`.

### 규칙과 at-rule

| 기능 | 지원 |
|---|---|
| 규칙 | `선택자, 선택자 { 속성: 값; }`, 주석 `/* */`, `!important`. 따옴표 문자열 안에는 `{`, `}`, `;`, `/*` 를 써도 된다(예: `content: "}"`). 문자열 안의 따옴표는 역슬래시로 이스케이프한다(`"a\"b"`). 닫지 않은 문자열은 그 줄 끝에서 끝난다. |
| 변수 | `--name: 값`, `var(--name, 대체값)` — CSS 처럼 상속된다. 이름은 대소문자를 구분한다(`--mainColor` 와 `--maincolor` 는 다르다). 자기 자신을 부르거나 순환에 든 변수(대체값 안의 참조도 센다), 정의 없는 변수를 대체값 없이 부르는 변수, 풀린 값이 16K 글자를 넘는 변수, 일반 값까지 참조가 32단계를 넘는 변수는 무효라 `var()` 가 대체값을 쓴다. 대체값은 8겹까지 겹칠 수 있다. |
| `@import` | `@import "파일.uicss" [미디어 쿼리];` 또는 `@import url(파일.uicss);` — 가져온 시트가 먼저(낮은 우선순위) 적용된다 |
| `@media` | 아래 참고 |
| `@supports` | `(속성: 값)`(이 문서의 속성이면 참), `selector(...)`, `not` / `and` / `or` |
| `@keyframes` | [애니메이션](#애니메이션) 참고 |
| `@property` | 움직일 수 있는 타입 있는 변수를 등록한다. [등록 변수](#등록-변수property) 참고 |
| `@charset`, `@namespace` | 받고 무시한다 |
| 그 밖의 at-rule | 경고를 남기고 건너뛴다 |

`@media` 조건: `width`, `height`, `aspect-ratio`, `orientation`(`min-`/`max-` 또는 범위 문법 `(width >= 300px)`, `(300px <= width)`, `(300px <= width < 800px)`), `hover` / `any-hover`(항상 `hover`),
`pointer` / `any-pointer`(항상 `fine`), `prefers-color-scheme`(항상 `dark`), `prefers-reduced-motion`(플레이어가 [`[screens] reducedMotion`](Configuration-ko#screens) 을 켜면 `reduce`. 마인크래프트에는 이 옵션이 없다),
게임 전용 `gui-scale`(`(min-gui-scale: 3)`, `(gui-scale >= 2)`). `and`, `not`, `only`, 쉼표로 묶고, 미디어 종류는 `all` 과 `screen`.
뷰포트는 GUI 픽셀 단위의 화면 크기라 GUI 배율에 따라 바뀐다.

### 값

| 종류 | 받는 값 |
|---|---|
| 숫자 | 단위 없는 수는 GUI 픽셀이다: `padding: 4` = `padding: 4px` |
| 길이 단위 | `px em rem ch ex pt pc in cm mm q vw vh vmin vmax svw svh lvw lvh dvw dvh vi vb %`. `1rem = 8px`(마인크래프트 글꼴 높이), `1em` 은 그 요소의 `font-size`(바꾸지 않으면 8px), `ch` = 0.75em, `ex` = 0.625em, 뷰포트 변형은 모두 `vw`/`vh` 와 같다 |
| 계산 | `calc() min() max() clamp()`. 크기 속성(`width height min-/max-* flex-basis top right bottom left`)은 퍼센트가 섞인 식(`calc(100% - 20px)`, `calc(100% - 2vw)`, `calc(50% + 1em)`, 일차식만)도 받고, 그 밖에서는 식에 `%` 가 없어야 한다 |
| 키워드 | `inherit initial unset revert`, `currentColor` |
| 각도, 시간 | `deg turn rad grad`; `s ms` |
| 색 | `#RGB #RGBA #RRGGBB #RRGGBBAA`(알파가 **뒤**), `rgb() rgba() hsl() hsla() hwb() lab() lch() oklab() oklch()`, CSS 색 이름 148개, `transparent`, 마인크래프트 팔레트 `mc-black mc-dark-blue mc-dark-green mc-dark-aqua mc-dark-red mc-dark-purple mc-gold mc-gray mc-dark-gray mc-blue mc-green mc-aqua mc-red mc-light-purple mc-yellow mc-white` |
| 색 함수 | `color-mix(in srgb, a [p%], b [p%])`(색 공간 이름과 관계없이 sRGB 로 섞는다), `light-dark(밝은 색, 어두운 색)`(항상 어두운 쪽) |

## 선택자

| 종류 | 지원 |
|---|---|
| 기본 | `type`, `*`, `#id`, `.class` |
| 속성 | `[a]` `[a=v]` `[a~=v]` `[a\|=v]` `[a^=v]` `[a$=v]` `[a*=v]`, 끝에 ` i` 를 붙이면 대소문자 무시 |
| 결합자 | 후손(공백), `>`, `+`, `~` |
| 구조 | `:root :empty :first-child :last-child :only-child :first-of-type :last-of-type :only-of-type`, `:nth-child() :nth-last-child() :nth-of-type() :nth-last-of-type()`(`odd`, `even`, `an+b`), `:nth-child(an+b of 선택자)` |
| 논리 | `:not() :is() :where()`(`:matches()` = `:is()`), 상대 선택자를 받는 `:has()`: `:has(.x)`, `:has(> .x)`, `:has(+ .x)`, `:has(~ .x)`, `:has(a, b)` |
| 요소 상태 | `:disabled :enabled :checked :placeholder-shown :read-only :read-write :required :optional :valid :invalid`(`:invalid` 는 `<form>` 검사가 단다). `:read-write` 는 켜져 있고 `readonly` 가 없는 `<textfield>`·`<textarea>` 에 맞는다(`readonly=""`, `readonly="readonly"` 도 읽기 전용). 나머지는 모두 `:read-only` 다. `:checked`, `:required` 는 HTML 규칙(있고 `"false"` 가 아니면 참)을 따른다. 선택자는 실제 속성을 보므로 한쪽 바인딩(`checked="{x}"`)은 꺼짐이다([내장 태그 → 입력](Built-in-Tags-ko#입력)) |
| 상호작용 | `:hover :active :focus :focus-visible :focus-within` |
| 가상 요소 | `::before`, `::after`(옛 `:before`/`:after` 도 허용) |

**상호작용 상태**는 선택자의 어느 단계에서든(`.card:hover .title`, `#a:hover + #b`, `:not(:hover)`) 쓸 수 있고 그릴 때 판정한다.
상태 규칙에 레이아웃 속성(`width`, `margin`, `padding`, `gap`, `font-size`, `display` …)을 쓰거나 그것을 움직이는 키프레임의 `animation` 을 써도 되며, 상태가 바뀌면 화면을 다시 배치한다.
그리기 속성만 바뀌면 다시 배치하지 않는다. `:focus-visible` 은 Tab 으로 옮긴 포커스와 글자 입력 칸에 맞는다.

**`::before` / `::after`** 에는 `content` 가 있어야 한다.

```css
.item::before { content: "> "; color: mc-gray; }
.link::after  { content: " (" attr(title) ")"; }
```

- `content` 는 문자열(`\201C` 같은 이스케이프 포함), `attr(이름)`, `counter()`, `counters()`([카운터](#카운터와-생성-내용) 참고)를 받는다. `none` 과 `normal` 은 아무것도 만들지 않는다.
- `label`/`button` 에서는 자기 글자 앞뒤에 붙는다. 컨테이너에서는 가상 label 이 첫/마지막 자식으로 생긴다.
  이미지·위젯 같은 리프에는 없다. 가상 요소는 클릭·선택·편집 대상이 아니고, 가상 요소 규칙은 주인 요소에 적용되지 않는다.

## 박스 모델과 레이아웃

### 크기와 여백

| 속성 | 값 | 참고 |
|---|---|---|
| `width` `height` | 길이, `%`, `auto`, `fill` | `fill` 은 남은 공간을 차지한다 |
| `min-width` `max-width` `min-height` `max-height` | 길이, `%` | |
| `box-sizing` | `border-box`(기본), `content-box` | |
| `aspect-ratio` | `16/9`, `1.5`, `auto 4/3` | |
| `margin`, `margin-top/-right/-bottom/-left` | 1~4값, `auto` | `row`/`column`/flex 안에서 `auto` 는 주축·교차축 가운데 맞춤 |
| `padding`, `padding-top/-right/-bottom/-left` | 1~4값 | |

테두리는 레이아웃 공간을 차지한다(`padding` 에 더해진다).

### flex

`<row>`/`<column>` 은 flex 컨테이너이고, `display: flex`(또는 `inline-flex`)인 컨테이너도 그렇다.

| 속성 | 값 | 참고 |
|---|---|---|
| `flex-direction` | `row row-reverse column column-reverse` | |
| `flex-wrap` | `nowrap wrap wrap-reverse` | |
| `gap` `row-gap` `column-gap` | 길이 | `grid-gap` 은 `gap` 의 별칭 |
| `justify-content`(= `justify`) | `start center end space-between space-around space-evenly` | `flex-start`/`flex-end` 도 받는다 |
| `align-items`(= `align`), `align-self` | `start center end stretch` | `baseline`/`normal` 은 `start` 로 동작 |
| `align-content` | `start end center stretch space-between space-around space-evenly normal` | wrap 한 줄들을 나눈다 |
| `flex-grow`(= `grow`) | 수 | |
| `flex-shrink` | 수 | **기본 0**: 지정한 항목만 줄어든다 |
| `flex-basis` | 길이, `%`, `auto` | |
| `flex` | `1`, `0 0 auto`, `1 1 0`, `none`, `auto` | 숏핸드 |
| `order` | 정수 | |

### grid

`<grid>` 는 격자이고, `display: grid`(또는 `inline-grid`)인 일반 컨테이너도 격자가 된다.

| 속성 | 값 |
|---|---|
| `grid-template-columns` `grid-template-rows` | 길이, `%`, `fr`, `auto`, `repeat(N, …)`, `repeat(auto-fill \| auto-fit, minmax(100px, 1fr))`, `minmax()`, 줄 이름 `[이름]`. 트랙은 1000개까지. `repeat()`·`minmax()` 를 8겹보다 깊게 겹치면 목록 전체가 무효다 |
| `grid-template-areas` | `"head head" "side main"` |
| `grid-auto-flow` | `row column dense`, `row dense`, `column dense` |
| `grid-auto-rows` `grid-auto-columns` | 트랙 크기 |
| `grid-column` `grid-row` | `2`, `span 2`, `1 / span 2`, `1 / 3`, 음수 줄 번호(`1 / -1`). 브라우저처럼 격자는 1000행 x 1000열까지다. 줄 번호와 span 은 1000(-1000)으로 잘리고, 안에 놓을 수 없는 항목은 마지막 자리에 겹쳐 놓인다 |
| `grid-column-start/-end` `grid-row-start/-end` | 줄 번호, 줄 이름, `span N` |
| `grid-area` | 영역 이름, 또는 `행 / 열 / 행 끝 / 열 끝` |
| `justify-items` `align-items`, `place-items` | 칸 안 정렬 |
| `justify-self` `align-self`, `place-self` | 항목별 |
| `justify-content` `align-content`, `place-content` | 트랙 정렬 |
| `gap` `row-gap` `column-gap` | 길이 |
| `columns`(속성) | 템플릿이 없는 `<grid>` 의 열 수 |

칸 안 정렬의 기본은 `display: grid` 에서는 `stretch` 이고, `<grid>` 태그에서는 예전대로 `start` 다. `fit-content(L)` 트랙은 내용 크기를 갖되 많아야 `L`(px 또는 %)이다.
`min-content`, `max-content` 트랙은 `auto` 로 동작한다(`min-content` 는 경고).

### 위치와 보이기

| 속성 | 값 | 참고 |
|---|---|---|
| `position` | `static relative absolute fixed sticky` | `relative` 는 원래 자리에서 옮긴다. `absolute` 는 가장 가까운 `position` 지정 조상(없으면 부모) 기준, `fixed` 는 화면 기준. `sticky` 는 `<scroll>` 의 직접 자식에서만 되고, 지나가는 형제 위에 그려진다 |
| `top` `right` `bottom` `left` | 길이, `%` | |
| `z-index` | 정수 | 그리기·클릭 순서 |
| `anchor`, `x`, `y` | `top-left top top-right left center right bottom-left bottom bottom-right`; 오프셋 | stack/panel 컨테이너 안의 배치 |
| `display` | `none`, `flex`, `inline-flex`, `grid`, `inline-grid` | `block` 은 기본 배치 그대로다. `inline`, `inline-block`, `contents` 는 바뀌는 것이 없고 경고가 난다 |
| `visible`(속성) | `true` / `false` | `false` 면 요소와 자리가 모두 없어진다 |
| `visibility` | `visible hidden collapse` | 자리는 차지하지만 그리지 않고 입력도 받지 않는다. 상속된다 |
| `pointer-events` | `auto none` | `none` 이면 클릭이 지나간다(버튼 위의 장식). 상속되고 자식이 `auto` 로 되돌릴 수 있다 |
| `overflow` | `visible`, `hidden`, `clip` | `hidden` 과 `clip` 은 자식을 자른다(`border-radius` 와 함께면 둥글게). `scroll`, `auto` 는 바뀌는 것이 없고 경고가 난다 — `<scroll>` 태그를 쓴다 |

## 그리기

### 배경과 이미지

| 속성 | 값 |
|---|---|
| `background-color` | 색 |
| `background-image` | `url(파일.png)`, `url(네임스페이스:경로)`, `minecraft("경로")`, `sprite("경로")`, 그라디언트, `shader("파일.fsh", 인자…)`([셰이더](Shaders-ko)). 쉼표로 여러 층(첫 번째가 맨 위) |
| `background-size` | `auto cover contain`, `<w> [<h>]` |
| `background-position` | 키워드, 길이, `%`, `right 10px bottom 5px` |
| `background-repeat` | `repeat repeat-x repeat-y no-repeat space round`, 또는 축마다 하나씩(`repeat no-repeat`). `space` 는 잘리지 않는 타일만 깔고 사이를 고르게 벌린다. `round` 는 정수 개가 꼭 맞게 타일을 늘이거나 줄인다 |
| `background-origin` `background-clip` | `border-box padding-box content-box` |
| `background` | 숏핸드 전체: `#102030 url(a.png) center / cover no-repeat, linear-gradient(…)` |
| `object-fit` | `fill contain cover none scale-down`(`<image>`/`<video>`) |
| `object-position` | `background-position` 과 같다 |
| `image-shader` | `shader("파일.fsh", 인자…)`: `<image>`·`<video>` 를 팩 셰이더에 거쳐 그린다([셰이더](Shaders-ko)). 셰이더를 쓸 수 없으면 이미지 그대로 |

이미지 출처:

- `url()` 경로는 팩 안에서 그 파일 기준 상대 경로다. 원격 주소(`http`)는 쓸 수 없다.
- `minecraft("block/dirt")` 는 `minecraft:textures/block/dirt.png` 의 짧은 꼴이다. 다른 네임스페이스는 `minecraft("create:block/x")`. 경로가 이미 `textures/` 로 시작하거나 `.png` 로 끝나면 덧붙이지 않는다.
  애니메이션 텍스처(`minecraft("block/water_still")`)는 아틀라스의 현재 프레임으로 그려 게임과 같은 속도로 움직인다.
- `sprite("widget/button")`(= `url(sprite:minecraft:widget/button)`)는 GUI 아틀라스 스프라이트(`textures/gui/sprites/` 아래)다. 타일마다 스프라이트의 nine-slice/tile 늘이기 방식을 따른다.

```css
.panel { background: minecraft("block/dirt") repeat; background-size: 32px; }
```

**그라디언트**: `linear-gradient()`(`to top|bottom|left|right|top right …`, `Ndeg`), `radial-gradient([circle|ellipse] [closest-side|farthest-side|closest-corner|farthest-corner] [at 위치], …)`,
`conic-gradient([from 각도] [at 위치], …)`, `repeating-linear-gradient()`, `repeating-radial-gradient()`. 정지점 여러 개와 `%` 위치를 받는다.
모드의 셰이더가 있으면 정확하고 매끄럽게 그린다. 셰이더가 없는 백엔드에서는 근사한다: 각도는 가장 가까운 축으로,
방사형은 가운데 기준 띠 최대 6개로, 원뿔은 단색으로, 반복 그라디언트는 한 주기만.

### 테두리·모서리·그림자

| 속성 | 값 | 참고 |
|---|---|---|
| `border`, `border-top/-right/-bottom/-left` | `1px solid red`, 또는 두께만 | |
| `border-width`, `border-*-width` | 1~4값, `thin medium thick` = 1 2 3 | |
| `border-color`, `border-*-color` | 색 1~4개 | |
| `border-style` | `solid dashed dotted double hidden none` | `double` 은 테두리가 3px 이상이면 두 줄(더 얇으면 실선). `dashed`/`dotted` 는 둥글지 않은 모서리에서만(둥글면 실선). `hidden` 은 `none` 과 같다 |
| `border-radius`, `border-top-left-radius` … | 1~4값, px 또는 `%` | `/` 가 있으면 앞 값만 쓴다 |
| `border-image`, `border-image-source/-slice/-width/-outset/-repeat` | `url(a.png) <자르는 선> [fill] [/ <두께> [/ <바깥으로>]] [stretch \| repeat \| round \| space]` | 9조각 틀. `sprite()`, `minecraft()` 도 된다 |
| `box-shadow` | `[inset] ox oy [blur [spread]] 색`, 쉼표 목록 | 상자 뒤에 그려진다(반투명 배경이면 비쳐 보인다) |
| `outline`, `outline-width/-color/-style/-offset` | `border` 와 같다 | 레이아웃에 영향 없음, 색 기본값은 `color` |
| `clip-path` | `inset(위 오른쪽 아래 왼쪽 [round 반지름])`, `circle(r at x y)`, `ellipse(rx ry at x y)` | 사각형 클립 여러 개로 근사(가장자리가 계단진다). 마우스 판정에는 쓰지 않는다 |

둥근 모서리, 네 변 두께가 같은 실선 테두리, 번지는 그림자, `inset` 그림자, 둥근 이미지/영상은 모드의 셰이더가 한 번에 매끄럽게 그린다.
모서리마다 반지름이 달라도 된다. 점선 테두리, 변마다 두께가 다른 테두리, 이미지 일부 영역(`uv`)은 사각형 근사로 그린다.
모서리 반지름, 테두리 두께, 그림자 흐림·오프셋, 그라디언트 모양(각도, 위치, 반복)의 서로 다른 조합은 각각 셰이더 변형이고, 처음 그릴 때 컴파일된다.
가장 최근에 쓴 64개를 두고, 넘으면 지난 프레임에 그리지 않은 변형을 프레임 끝에 정리한다. 새로 연 화면은 필요한 변형을 바로 모두 컴파일한다.
변형을 바꿔 쓰는 동안(`border-radius`, 그림자 흐림, 그라디언트를 움직일 때)에는 한 프레임에 새 변형을 16개까지만 컴파일하고,
그보다 많이 필요한 프레임은 나머지를 그 프레임에만 근사로 그린다. 불투명도와 페이드는 새 변형이나 그라디언트 텍스처를 만들지 않는다.
`overflow: hidden` 과 `border-radius` 를 같이 쓰면 자식을 모서리 띠마다 다시 그려 둥글게 자르므로, 무거운 자식이 많으면 비용이 든다.

### 글자

`label` 과 `button` 에 적용된다. 위젯은 일부만 따른다(아래 참고).

| 속성 | 값 | 참고 |
|---|---|---|
| `color` | 색 | |
| `font-size` | 길이, `em`, `rem`, `%`, `xx-small … xx-large`, `smaller`, `larger` | 부모 기준, 균등 배율, 2~64px |
| `font-weight` | `normal bold bolder lighter`, 수 | `bold`, `bolder`, 600 이상은 굵게 그린다 |
| `font-style` | `normal italic oblique` | |
| `font-family` | `default`, `uniform`, `alt`, `illageralt`, `네임스페이스:경로` | 목록에서 처음 알아보는 이름. `serif` 같은 이름은 건너뛴다 |
| `font` | `[italic] [bold\|N] <크기>[/<줄 높이>] <글꼴>` | 숏핸드 |
| `line-height` | 무단위 배수 또는 길이 | |
| `letter-spacing` | 길이 | |
| `text-align` | `left center right start end justify` | `justify` 는 마지막 줄을 빼고 |
| `vertical-align` | `top middle bottom`(`center` = `middle`, `baseline` = `top`) | 기본은 버튼 `middle`, 그 밖 `top` |
| `white-space` | `pre`(기본), `nowrap`, `normal`, `pre-wrap`, `pre-line`, `break-spaces` | `normal`/`pre-wrap`/`pre-line`/`break-spaces` 는 상자 폭에서 줄을 바꾼다 |
| `word-break` | `normal`, `break-all`, `break-word` | `break-all` 은 아무 데서나 자른다. 상자보다 긴 한 단어는 언제나 잘린다. `keep-all` 은 경고가 나고 `normal` 로 동작한다 |
| `text-indent` | 길이 | 첫 줄 |
| `text-transform` | `none uppercase lowercase capitalize` | |
| `text-overflow` | `clip`, `ellipsis` | |
| `text-decoration`, `text-decoration-line` | `underline line-through overline` [모양] [색] | |
| `text-decoration-style` | `solid double dashed dotted wavy` | |
| `text-decoration-color` | 색 | |
| `text-shadow` | `none`, `<x> <y> [흐림] [색]`, 쉼표 목록 | `none` 은 마인크래프트 글자 그림자를 없앤다. 오프셋과 색(없으면 글자 색)을 적으면 그 그림자로 그린다. 흐림은 그리지 않는다(경고) |
| `shadow` | `true` / `false` | 속성으로 쓰는 같은 스위치 |

줄바꿈한 글자는 stack, flex 행/열, grid 칸, `scroll`, 높이 auto 컨테이너에서 줄 수만큼 상자를 늘린다.
`overflow-wrap`(과 옛 이름 `word-wrap`)은 받지만 따로 하는 일이 없다: 상자보다 긴 낱말은 `break-word` 처럼 늘 잘린다.

위젯(`checkbox radio slider progress tabs`)의 글자는 `font-size font-weight letter-spacing text-transform color` 를 따른다. 그리기에만 반영되고 기본 크기는 그대로다.
`textfield` 와 `select` 는 `font-size font-weight letter-spacing color` 를 따른다(`select` 는 `text-transform` 도).

### 변환·불투명도·필터

| 속성 | 값 | 참고 |
|---|---|---|
| `opacity` | `0`~`1` 또는 `0%`~`100%` | 서브트리 전체(진행 바 같은 위젯과 아이템 포함, `<player-model>` 은 불투명) |
| `transform` | `translate() translateX() translateY() scale() scaleX() scaleY() rotate() rotateZ() skew() skewX() skewY() matrix()` | 왼쪽부터 합성 |
| `transform-origin` | 키워드, px, `%` | 기본은 가운데 |
| `translate` | `x [y]` | |
| `scale` | `sx [sy]`(숫자 또는 `%`, 예: `150%`) | |
| `rotate` | 각도(`45deg`, `0.25turn`, `1rad`, `100grad`) | |
| `translate-x` `translate-y` | 길이(`px`, `em`, 상자 자신의 너비·높이에 대한 `%`) | 예전 방식, 그대로 된다 |
| `filter` | `brightness() contrast() grayscale() sepia() saturate() hue-rotate() invert() opacity() drop-shadow()` | 요소와 자손 전체에 적용 |

개별 변환은 CSS 순서로 합쳐진다: `translate` → `rotate` → `scale` → `transform`.
변환된 상자의 클릭·호버는 보이는 자리로 판정하고, 그 안의 위젯(슬라이더 등)도 변환된 좌표를 받는다.
상자는 클릭 판정과 똑같은 변환으로 그려지므로 예전 속성에서도 `%`, `em`, `turn`, `rad`, `grad` 가 `transform` 에서와 같이 동작한다.

필터는 단색·그라디언트·글자의 색을 바꿔 그리고, 이미지는 셰이더로 픽셀마다 바꾼다(셰이더가 없으면 밝기만 틴트로 흉내 낸다).
`drop-shadow()` 는 배경이 있는 요소에 상자 모양 그림자를 그린다. 글자나 이미지의 모양은 따라가지 않는다.

### 위젯·요소 속성

| 속성 | 쓰는 곳 |
|---|---|
| `accent-color` | 체크박스·슬라이더·진행 막대의 기본 강조색(상속). `check-color`, `fill-color`, `bar-color` 가 있으면 그것이 우선 |
| `check-color` `fill-color` `bar-color` | 체크 표시, 슬라이더 채움, 진행 막대 |
| `hover-background` `pressed-background` `disabled-background` | 상태별 버튼 기본색(직접 준 `background` 가 우선) |
| `scrollbar-width` | `<scroll>` 막대: `auto thin none` 또는 px |
| `scrollbar-color` | `<scroll>` 막대: `<손잡이> [<바탕>]` |
| `tint` | 이미지에 곱하는 색 |
| `backdrop` | `<dialog>` 뒤 화면을 어둡게 하는 색 |
| `cursor` | `default auto pointer text crosshair ew-resize col-resize ns-resize row-resize move grab grabbing all-scroll not-allowed no-drop`, 상속 |
| `use`, `block-size`, `block-tint` | `<screen>` 의 화면 배경(`blur`, `dim`, 블록 텍스처 id 만 받는 `block:<id>`; 블록 타일의 크기와 색) |

`text src uv tex item count size value min max step placeholder options group title tooltip modal enabled checked onclick onchange onsubmit` 같은 요소 속성도
속성과 스타일이 한 표를 쓰기 때문에 속성 이름으로 받지만, 마크업에 쓰는 것이 맞다 — [기본 태그](Built-in-Tags-ko)와 [UIML 레퍼런스](UIML-Reference-ko) 참고.

### 카운터와 생성 내용

```css
.list   { counter-reset: item; }
.item   { counter-increment: item; }
.item::before { content: counter(item, upper-roman) ". "; }
```

`counter-reset`, `counter-increment`, `counter-set`. `content` 안에서 `counter(이름[, 모양])` 과 `counters(이름, "구분자")`. 카운터 값은 32비트 정수다. 더 큰 값은 끝 값으로 잘리고, `counter-increment` 도 끝 값에서 멈추며 반대쪽으로 넘어가지 않는다.
모양: `decimal decimal-leading-zero lower-alpha upper-alpha lower-latin upper-latin lower-roman upper-roman disc circle square none`.

## 애니메이션

```css
button { transition: background 0.15s ease, width 0.2s ease-out; }
button:hover { background: #7777AA; width: 120; }

@keyframes pulse { from { opacity: 1; } 50% { opacity: 0.4; } to { opacity: 1; } }
.badge { animation: pulse 1s ease-in-out infinite; }
```

| 속성 | 값 |
|---|---|
| `transition` | `속성 지속시간 [이징] [지연]`, 쉼표 목록, `all`, `none` |
| `transition-property/-duration/-timing-function/-delay` | 롱핸드 |
| `animation` | `이름 지속시간 [이징] [지연] [횟수 \| infinite] [방향] [채우기]`, 쉼표 목록(같은 속성은 뒤의 것이 덮어쓴다) |
| `animation-name/-duration/-timing-function/-delay/-iteration-count/-direction/-fill-mode` | 롱핸드. 방향 `normal reverse alternate alternate-reverse`, 채우기 `none forwards backwards both` |
| `animation-play-state` | `running paused` |

롱핸드는 숏핸드의 해당 부분만 덮어쓰고(`:hover { transition-duration: 100ms }`), 뒤에 쓴 숏핸드는 앞의 롱핸드를 지운다.
이징: `linear ease ease-in ease-out ease-in-out cubic-bezier() steps(n[, jump-*]) step-start step-end spring`.
스크립트와 Java 로도 움직일 수 있다(`element.animate().to(...)`, [스크립팅](Scripting-ko)과 [Java API](Java-API-ko) 참고).
이런 애니메이션이 끝나면 끝 값을 요소의 인라인 `style=""` 에 적어(Web Animations 의 `commitStyles()` 처럼) 그 값이 유지된다.
다른 인라인 값처럼 보통 `:hover`/`:active`/`:focus` 규칙을 이기므로, `height: 40` 으로 가는 애니메이션 뒤에는 `#p:hover { height: 60 }` 이 더는 듣지 않는다.
인라인 값이 없고 요소의 지금 값에서 끝나는 그리기 속성(`scale: 1.25` 에서 `1` 로 돌아오는 입장 효과)은 적지 않으므로 그 속성의 상태 규칙이 계속 듣는다.
레이아웃 속성은 언제나 적는다. 상태 규칙에 속성을 돌려주려면 애니메이션이 끝날 때 인라인 값을 지운다(`.onFinish(() -> el.setStyle("height", null))`).

**움직일 수 있는 속성:**

- 등록 변수(`@property`, 아래)와 그 변수를 쓰는 속성.
- 그리기 속성(다시 배치하지 않음): `opacity translate-x translate-y translate scale rotate transform transform-origin filter background color border-color border border-radius box-shadow outline-color outline-width outline-offset tint`.
- 레이아웃 속성: `width height min-/max-width min-/max-height margin padding gap row-gap column-gap x y font-size letter-spacing line-height`.
  움직이는 동안 매 프레임 다시 배치하므로 옆 요소도 함께 밀린다.
  애니메이션이 끝나면(`forwards` 여도) 더는 매 프레임 다시 배치하지 않는다.

여러 값의 margin(`4 8`), `%`, `box-shadow` 목록은 항목별로 보간한다. `transform` 목록은 함수 이름과 개수가 같으면 함수별로 보간한다(`none` 은 같은 모양의 "변환 없음"으로 본다).
보간할 수 없는 쌍(`auto`/`fill` ↔ 숫자)은 중간에서 값이 바뀐다. 단위 없는 `0` 은 상대 값의 단위를 따른다(`translate: 0 -8px` → `0 0` 이 부드럽게 움직인다).

전환은 요소가 처음 받은 스타일에서는 시작하지 않는다. 그러니 `transition` 은 `:hover` 에만 두지 말고 기본 규칙(`button { transition: … }`)에 둔다.
상태 규칙에 둔 `transition`·`animation`(`.b:hover { animation: pulse 1s infinite; }`)은 화면을 다시 배치해도(바인딩·클래스 변경) 진행이 이어진다.
상태 자체가 바뀔 때만 처음부터 다시 시작한다.

**시간.** 화면의 애니메이션은 그 화면을 처음 그린 프레임에 시작한다. 그래서 화면을 여는 작업이 첫 단계를 잡아먹지 않는다.
게임 안에서 애니메이션 시계는 한 프레임에 최대 34ms 만 간다: 느린 프레임(싱글플레이가 멈출 때의 끊김 등)이 오면 일부를 건너뛰지 않고 애니메이션이 그만큼 느려진다.

### 등록 변수(`@property`)

`@property` 로 등록한 변수는 타입이 있어 전환·`@keyframes` 로 움직이고, 그 변수를 쓰는 속성이 프레임마다 따라간다
(다른 변수나 `calc()` 를 거쳐도). 레이아웃 속성에 쓰이면 움직이는 동안 화면을 다시 배치한다.

```css
@property --w { syntax: '<length>'; inherits: false; initial-value: 40px; }
.bar { --w: 40px; width: calc(var(--w) + 4px); transition: --w 200ms ease; }
.bar:hover { --w: 120px; }

@property --glow { syntax: '<color>'; inherits: true; initial-value: #000000; }
@keyframes pulse { 50% { --glow: #55FFFF; } }
.card { animation: pulse 2s infinite; border-color: var(--glow); }
```

- `syntax`: `<number>`, `<integer>`, `<length>`, `<percentage>`, `<length-percentage>`, `<color>`, `<angle>`, `<time>`, 낱말, `|` 로 고르기, 또는 `*`(아무 값). `inherits` 와(`syntax` 가 `*` 가 아니면) `initial-value` 가 있어야 한다. 빠지면 그 규칙은 경고와 함께 무시된다.
- 타입이 맞지 않는 값은 `initial-value` 를 쓴다. `inherits: false` 면 자식이 물려받지 않는다. 부모가 물려주는 변수가 움직이면 그 변수를 쓰는 자식도 함께 움직인다.
- 등록하지 않은 변수는 예전처럼 한 번에 바뀐다(브라우저와 같다).

### 닫힘 애니메이션

화면은 열릴 때뿐 아니라 닫힐 때도 움직일 수 있다. 팩 화면이 게임으로 닫히려 하면 루트 `<screen>` 에 `closing` 속성이 붙고,
그때 시작한 애니메이션이 끝날 때까지 화면이 남아 있다.

```css
@keyframes slide-in  { from { translate: -40 0; opacity: 0 } to { translate: 0 0; opacity: 1 } }
@keyframes slide-out { from { translate: 0 0; opacity: 1 } to { translate: -40 0; opacity: 0 } }
.panel { animation: slide-in 220ms ease-out; }
screen[closing] .panel { animation: slide-out 180ms ease-in forwards; }
```

- 화면의 스타일 어느 선택자에 `[closing` 이 있거나, 루트에 `close-delay="250ms"`(정해진 시간만큼 기다림)가 있을 때만 켜진다. `close-delay="none"`(또는 `0`)이면 끈다.
- 도는 중인 유한한 전환·`@keyframes`·스크립트 애니메이션을 기다린다. `infinite` 와 `paused` 는 기다리지 않는다. 최대 2초(`close-delay` 는 5초).
- 열린 모양으로 튀어 돌아가지 않게 `forwards` 를 쓴다. 닫히기 직전 한 프레임은 문서를 그리지 않는다.
- 닫히는 동안 입력은 막힌다. Esc 를 한 번 더 누르면 바로 닫힌다.
- 화면이 게임으로 닫힐 때 해당한다: Esc, `close` 동작, `screen.close()/back()`, `game.resume()`, 바닐라 "게임으로 돌아가기" 에 묶인 버튼.
  다른 화면으로 가기(부모·자식 화면, 서버·다른 모드가 연 화면)와 월드에서 나가기는 바로 닫힌다.
- 대체한 컨테이너 화면(인벤토리, 상자 …)도 닫힘 애니메이션을 쓴다. 컨테이너는 서버에서 바로 닫히고(든 아이템을 돌려놓고 상자가 닫힌다) 문서만 화면에 남는다:
  닫히는 동안 슬롯·아이템·든 아이템·툴팁은 그리지 않는다. 컨테이너를 먼저 닫지 않고 화면만 닫는 코드는 예전처럼 바로 닫힌다.
- 슬롯의 아이템은 칸과 함께 흐려진다. 칸이 완전히 투명하면 그 슬롯은 숨긴다(누를 수도 없다).
  1대1 화면(`vanilla-slots`)은 `container-area` 요소(없으면 루트)의 불투명도로 정한다.

## 중첩

규칙 안에 규칙을 쓸 수 있다(CSS Nesting).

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

- `&` 는 부모 선택자다. `&` 가 없으면 부모의 후손으로 보고, `>`, `+`, `~` 로 시작하면 그 관계가 된다.
  부모가 여럿(`a, b`)이거나 `&` 가 맨 앞이 아니면 부모를 `:is(부모)` 로 푼다.
- 규칙 안의 `@media` 와 `@supports` 는 부모 선택자에 적용된다. 그 밖의 중첩 at-rule 은 경고를 남기고 건너뛴다. 중첩은 8단계까지다.
- `<style>` 안에서는 `&` 를 이스케이프하지 않고 써도 된다.

## 경고와 진단

파서는 관대하다. 깨진 규칙은 건너뛰고 알려 주며, 시트의 나머지는 그대로 동작한다. 경고에는 파일과 줄이 붙고,
로그, [오류 오버레이](Error-Overlay-ko)(개발 모드), [VS Code 확장](VS-Code-Extension-ko)에 나타난다.

- **알 수 없는 속성**: `알 수 없는 속성 'colour' (혹시 'color'?)`. 값은 그대로 저장된다. `--변수` 와 `-벤더-` 접두 속성은 알리지 않는다.
- 알려진 속성의 **잘못된 값**(`width: abc`, `opacity: red`, `display: flexx`, `filter: blur(2px)`): 경고만 하고 값은 그대로 저장한다.
  길이, 수, 색, 정해진 키워드, 주요 숏핸드(`margin padding border border-radius box-shadow background font-weight flex grid-template-* transition animation content cursor font-family text-decoration filter`)를 검사하고,
  `var()`, `calc()`, `min()`, `max()`, `clamp()`, `attr()`, 바인딩이 든 값은 검사하지 않는다.
- **지원하지 않는 선택자나 가상 클래스**, **지원하지 않는 at-rule**, **잘못된 `@import`**, **너무 깊은 중첩**: 그 규칙을 경고와 함께 건너뛴다.
- `.uiml` 에서 XML 속성으로 쓴 스타일 속성도 같은 검사를 받는다.

## 아직 없는 것

- `filter` 의 `blur()` 와 `backdrop-filter`(게임이 프레임당 한 번의 전체 화면 블러만 준다. `<screen use="blur">` 를 쓴다). 쓰면 경고가 나온다.
- 3D 변환(`rotateX`, `rotateY`, `perspective` …).
- `mix-blend-mode`, `background-blend-mode`.
- `clip-path: polygon()` 과 `path()`.
- `@container`, `@layer`, `@scope`, `@font-face`(리소스팩 글꼴을 `font-family: 네임스페이스:경로` 로 쓴다), `@page`.
- `::before`/`::after` 밖의 가상 요소(`::first-line`, `::first-letter`, `::placeholder` …), 가상 클래스 `:target`, `:lang()`, `:any-link`.
- 문서 흐름 레이아웃: `display: block/inline/inline-block` 흐름, `float`, 표, 다단, `writing-mode`.
- 논리 속성(`margin-inline`, `inline-size` …. 여기서 `block-size` 는 화면 배경 타일 크기다)과 `inset` 숏핸드.
- 일반 컨테이너의 `overflow: scroll|auto`(`<scroll>` 을 쓴다), `scroll-snap`.
- `text-shadow` 흐림, `word-break: keep-all`, grid 의 `min-content`/`max-content` 트랙.

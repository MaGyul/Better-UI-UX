# .uicss 스타일 레퍼런스

CSS3 의 게임 UI 에 의미 있는 부분집합. 구현 계획과 진행 상황은 [css3-plan.md](css3-plan.md).
좌표 단위는 GUI 픽셀이며 `1em = 1rem = 8px`(마인크래프트 글꼴 높이).

## 파일 형식

| 확장자 | 내용 | 위치 |
|---|---|---|
| `.uiml` | 화면 레이아웃(UI Markup Language, [uiml-reference.md](uiml-reference.md)): XML 문법 + HTML 같은 `<style>`/`<link>`/`<script>` | `config/better-uiux/ui/<id>.uiml` (기본 제공은 모드 안의 `assets/better_uiux/ui/`) |
| `.uicss` | 스타일시트(이 문서) | `<link rel="style" href="x.uicss"/>` 또는 `@import` |
| `.uijs` | 스크립트(JavaScript) | `<script src="x.uijs"/>`, [scripting.md](scripting.md) |

파일을 폴더 구조로 묶어 `manifest.json` 과 함께 두는 **UI 팩**(`uiuxpacks/` 의 폴더·zip, 모드 리소스의 `uiux/`)도 있다.
팩 안에서는 `href`/`src`/`url()` 이 그 파일 기준의 상대 경로다: [ui-packs.md](ui-packs.md).

`.uiml` 은 내용이 XML 이라 IDE 에서 XML 로 연결해 두면 문법 강조를 받을 수 있다(예: IntelliJ 의 Settings › Editor › File Types › XML 에 `*.uiml` 추가).
**스키마**: 루트에 `xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:noNamespaceSchemaLocation="https://raw.githubusercontent.com/MaGyul/Better-UI-UX/main/docs/schema/uiml.xsd"`
(또는 받아 둔 파일의 상대 경로)를 적으면 태그·속성 자동 완성과 값 검사(참/거짓, 수, 정해진 값)를 받는다(IntelliJ, VS Code 의 Red Hat XML 확장).
스키마는 [schema/uiml.xsd](schema/uiml.xsd) 이고 `./gradlew :core:generateUimlSchema` 로 태그 목록에서 다시 만든다. 게임은 이 속성을 무시한다.
IDE 는 `class:low` 를 "선언되지 않은 접두어"로 표시하므로, IDE 에서 쓸 때는 같은 뜻의 `class.low` / `style.width` 를 쓴다.
서버 동기화 번들은 `uiml uicss uijs` 와 이미지/영상만 허용한다. 예전 `.xml`/`.js` 이름은 더 이상 읽지 않는다.

## 문법

| 기능 | 지원 |
|---|---|
| 규칙 | `선택자, 선택자 { 속성: 값; }`, 주석 `/* */`, `!important` |
| 변수 | `--name: 값`, `var(--name, 대체값)` (상속됨) |
| at-rule | `@keyframes`, `@media`, `@supports`, `@import` (`@charset`/`@namespace` 는 무시) |
| 값 | 단위 `px em rem pt pc in cm mm q vw vh vmin vmax %`, `calc() min() max() clamp()`(퍼센트가 없는 식), `inherit initial unset`, `currentColor` |
| 색 | `#RGB #RGBA #RRGGBB #RRGGBBAA`(알파가 **뒤**), `rgb() rgba() hsl() hsla() hwb()`, CSS 색 이름 148개, `transparent`, 마인크래프트 팔레트 `mc-red mc-gold …` |

`@media`: `width height aspect-ratio orientation`(+`min-`/`max-`, 범위 문법 `(width >= 300px)`), `and`/`not`/쉼표. 뷰포트는 GUI 픽셀 크기.
`@supports`: `(속성: 값)`, `selector(...)`, `not`/`and`/`or`.
`@import "파일.uicss" [미디어쿼리];` — 가져온 시트가 먼저(낮은 우선순위) 적용된다.

## 선택자

`type`, `*`, `#id`, `.class`, `[attr]` `[a=v]` `[a~=v]` `[a|=v]` `[a^=v]` `[a$=v]` `[a*=v]`(끝에 ` i` 로 대소문자 무시),
결합자 ` ` `>` `+` `~`,
`:hover` `:active`(대상 요소 최상위에서만), `:first-child :last-child :only-child :first-of-type :last-of-type :only-of-type :root :empty :disabled :enabled :checked`,
`:nth-child() :nth-last-child() :nth-of-type() :nth-last-of-type()`(`odd even an+b`), `:not() :is() :where()`.
동적 상태: `:hover :active :focus :focus-within` — 선택자의 **어느 단계에서든**(`.card:hover .title`, `#a:hover + #b`, `:not(:hover)`) 쓸 수 있고 그릴 때 판정한다. 그리기에만 영향을 주며 레이아웃은 바꾸지 않는다.
가상 요소: `::before` / `::after`(옛 `:before` 도 허용) + `content: "문자열" attr(이름)`(`\201C` 이스케이프, `none`/`normal` 은 만들지 않음). label/button 에서는 글자 앞뒤에 붙고, 컨테이너에서는 첫/마지막 자식 가상 label 이 생긴다(클릭·선택·편집 대상 아님, 이미지·위젯 같은 리프에는 없음). 가상 요소 규칙은 주인 요소에 적용되지 않는다.
미지원: `:has()`, 그 밖의 가상 요소(`::first-line` 등).

우선순위: 상속 < 태그 기본값 < XML 속성 < 시트 규칙(특이도·순서) < inline `style=""`. 시트의 `!important` 는 inline 일반 값을 이기고, inline `!important` 가 최종 승자.

## 박스 모델·레이아웃

- 크기: `width height min-width max-width min-height max-height`(px, %, `auto`, `fill`), `box-sizing: border-box(기본)|content-box`, `aspect-ratio`.
- 여백: `margin`/`padding`(1~4값, `-top/-right/-bottom/-left` 롱핸드), `margin: auto`(row/column 안에서 주축·교차축).
- 테두리는 레이아웃 공간을 차지한다(`padding` 에 더해짐).
- **flex**(`row`, `column`, 또는 `display: flex` + `flex-direction`): `gap row-gap column-gap`, `justify`(=`justify-content`) `start|center|end|space-between|space-around|space-evenly`, `align`(=`align-items`)/`align-self` `start|center|end|stretch`, `flex-wrap: wrap|wrap-reverse`, `grow`(=`flex-grow`), `flex-shrink`(**기본 0**, 명시한 항목만 줄어듦), `flex-basis`, `flex` 숏핸드, `order`.
- **grid**: `grid-template-columns/rows`(`px % fr auto repeat() minmax()`), 기존 `columns="N"`, `gap`, 항목의 `grid-column`/`grid-row`(`span N`, `시작 / span N`, `시작 / 끝`), `justify-self`, `align-self`.
- 위치: `position: relative`(원래 자리 기준 이동), `absolute|fixed`(바로 위 부모 상자 기준 `top right bottom left`), `z-index`(그리기·클릭 순서).
- 기존 방식도 유지: stack/panel 의 `anchor` + `x`/`y`, `fill` 크기.

## 그리기

- `background`(색 또는 그라디언트), `background-image: linear-gradient(...)`.
  그라디언트는 방향 `to top|bottom|left|right` / `Ndeg` 을 **가장 가까운 축**(세로·가로)으로 근사하고, 다중 정지점과 `%` 위치를 지원한다. `radial-gradient([circle|ellipse] [closest-side|farthest-side|closest-corner|farthest-corner] [at 위치], …)`, `conic-gradient([from 각도] [at 위치], …)`, `repeating-linear/radial-gradient`, 임의 각도 `linear-gradient(30deg | to top right, …)` 는 셰이더가 있을 때 정확히 그려지고, 없는 백엔드에서는 가장 가까운 축/가운데 타원 띠/단색으로 근사된다(반복은 1주기만).
- `border`(두께 또는 `1px solid red`), `border-width`(1~4값), `border-color`(1~4값), `border-top|right|bottom|left`, `border-style: solid|dashed|dotted|none`
  (dashed/dotted 는 둥글지 않은 테두리에서만, 둥글면 solid).
- `border-radius`(1~4값, px/%, 타원 `/` 는 앞 값만), `border-top-left-radius` 등 모서리별.
  행 단위 사각형으로 근사하며 안티앨리어싱은 없다. `overflow: hidden` 의 클립은 사각형이다.
- `box-shadow: ox oy [blur [spread]] color [, ...]` — 바깥 그림자만(`inset` 은 무시). 번짐은 겹친 반투명 층(최대 10)으로 근사. 그림자는 상자 뒤에 그려지므로 반투명 배경에서는 비쳐 보인다.
- `outline` / `outline-width|color|style|offset` — 레이아웃에 영향 없음.
- **글자**(label/button): `font-size`(px/em/rem/%/키워드, 부모 기준, 균등 배율), `line-height`(무단위 배수 또는 길이), `letter-spacing`,
  `font-weight: bold|600+`(1px 겹쳐 그리기), `white-space: pre(기본)|nowrap|normal|pre-wrap|pre-line`(normal/pre-wrap/pre-line 은 박스 폭에서 줄바꿈),
  `text-transform`, `text-align: left|center|right|start|end`, `vertical-align: top|middle|bottom`, `text-overflow: ellipsis`,
  `text-decoration: underline|line-through|overline`, `text-shadow: none`. `font-style: italic`/`font-family` 는 게임 글꼴이 하나라 미지원.
  줄바꿈 높이는 stack·flow(가로/세로)에서 반영되며, grid 칸·컨테이너 auto 높이 계산에는 한 줄 기준으로 들어간다.
- `opacity`(서브트리 전체), `translate-x translate-y scale rotate`(중심 기준), `color shadow text-align cursor`.

## 애니메이션

`transition`, `animation` + `@keyframes`, Java API(`element.animate().to(...)`).

- **그리기 속성**(레이아웃 불변): `opacity translate-x translate-y scale rotate background color border-color tint border border-radius box-shadow outline-color outline-width outline-offset`
- **레이아웃 속성**: `width height min/max-width/height margin padding gap row-gap column-gap x y font-size letter-spacing line-height`.
  움직이는 동안 매 프레임 다시 배치하므로 옆 요소도 함께 밀린다(움직임이 끝나면 멈춘다). `margin: 4 8` 같은 여러 값과 `%`, 색이 섞인 `box-shadow` 도 항목별로 보간한다.
  `auto`/`fill` ↔ 숫자처럼 보간할 수 없는 쌍은 중간에서 값이 바뀐다.
- 전환은 "처음 본 스타일"에서는 시작하지 않는다 → `transition` 선언은 기본 규칙(`button { transition: ... }`)에 둔다.

### 닫힘 애니메이션
- 팩 화면이 게임으로 닫히려 하면 루트에 `closing` 속성이 붙고, 그때 도는 유한한 전환·`@keyframes`·명령형 애니메이션이 끝날 때까지 화면이 남는다:
  `screen[closing] .panel { animation: slide-out 180ms ease-in forwards; }`. 끝 모양을 유지하려면 `forwards`.
- 켜지는 조건: 선택자에 `[closing` 이 있거나 루트 `close-delay="250ms"`(고정 대기). `close-delay="none"`/`0` 이면 끈다. 상한 2초(`close-delay` 5초).
  `infinite`·`paused` 는 기다리지 않는다. 닫히는 동안 입력은 막히고 Esc 를 다시 누르면 바로 닫힌다.
- 화면이 게임으로 갈 때. 다른 화면으로 가기·월드 밖은 바로 닫힌다. 컨테이너 화면은 서버에 닫기가 간 뒤 문서만 남아 애니메이션하고(슬롯·아이템은 그리지 않음), 칸의 불투명도가 50% 아래인 슬롯은 숨긴다. 자세한 것은 [close-anim-plan.md](close-anim-plan.md).

## 경고와 진단

- 시트의 **알 수 없는 속성**은 경고로 남는다(`스타일: 알 수 없는 속성 'colour' (혹시 'color'?)`). 값은 그대로 저장되므로 동작은 막지 않는다.
  `--변수` 와 `-벤더` 접두 속성은 경고하지 않는다.
- 위젯(`checkbox radio slider progress tabs`)의 글자는 `font-size font-weight letter-spacing text-transform color` 를 따른다.
  그리기에만 반영되고 위젯의 기본 크기는 그대로다. `textfield`/`select` 의 입력 글자는 캐럿 계산 때문에 적용하지 않는다.
- 애니메이션 이징: `linear ease ease-in ease-out ease-in-out cubic-bezier() steps(n[, jump-*]) step-start step-end spring`.
- 크기 속성은 `calc(100% - 20px)` 처럼 퍼센트가 섞인 식도 받는다(`width height min/max-* flex-basis top/right/bottom/left`; 일차식만, `%` 끼리 곱셈 불가).

## 에디터 연동

속성 패널의 값 칸에 마우스를 올리면 "출처: …" 툴팁이 뜬다 — 인라인인지, 어느 시트 규칙인지(숏핸드 포함), XML 속성인지, 태그 기본값인지, 상속인지, 상태 규칙이 덮어쓰는지.
View 메뉴의 상태 미리보기로 `:hover :active :focus` 를 선택한 요소에 강제로 보여 줄 수 있다. 자세한 내용은 [editor.md](editor.md).

## 최근 추가

- 레이아웃: `flex-direction: row-reverse | column-reverse`, `align-content`(wrap 한 줄들의 교차축 분배), `position: absolute` 는 가장 가까운 `position` 지정 조상 기준(없으면 부모), `fixed` 는 화면 기준.
- 이미지 `border-radius` 와 `border`: 이미지는 테두리 안쪽에만 그려지고 모서리가 둥글게 잘린다.
- `box-shadow: inset ...` (안쪽 그림자; 오프셋은 변마다 두께로 반영).
- `animation: a 1s, b 2s` (여러 개; 뒤의 것이 같은 속성을 덮어씀), `animation-play-state: paused | running`.
- `:has(.x)`, `:has(> .x)`, `:has(+ .x)`, `:has(~ .x)`, `:has(a, b)`.

- **상태 규칙의 레이아웃 속성**: `:hover/:active/:focus` 규칙에 `width`, `margin`, `padding`, `gap`, `font-size`, `display` 등을 써도 된다(상태가 바뀌면 다시 배치). 그리기 속성만 바뀌면 다시 배치하지 않는다.
- 줄바꿈 글자: 너비가 정해진 컨테이너·grid 칸·scroll 안에서 줄 수만큼 높이가 늘어난다.
- `textfield`/`select` 의 글자가 `font-size/font-weight/letter-spacing/color`(select 는 `text-transform` 도)를 따른다.

- **값 검사**: 알려진 속성의 값이 명백히 잘못되면(`width: abc`, `opacity: red`, `display: flexx` …) 경고가 나온다(값은 그대로 저장). `var()`/`calc()` 등은 검사하지 않는다.
- 에디터: 규칙의 `+ 추가`/`+ 새 규칙` 칸에서 속성 이름을 입력하면 알려진 속성 후보가 뜨고 Tab 으로 `속성: ` 까지 채워진다. `:` 뒤에서는 그 속성의 값 후보(열거형은 가능한 값 전부)가 뜬다.
- 에디터: 각 규칙의 `+ 중첩` 행에 `&:hover`, `.title`, `> .icon` 같은 선택자(또는 `선택자 { 선언; }` 전체)를 쓰면 그 규칙 안에 중첩 규칙이 만들어지고, 이어서 새 규칙의 `+ 추가` 로 선언을 채운다.
- 에디터: `@media` 안의 규칙은 패널 머리글에 그 조건이 지금 화면 크기에서 `[적용 중]` 인지 `[꺼짐]` 인지 표시한다.

- `radial-gradient([모양,] 색, ...)`: 가운데 기준 타원(farthest-corner)을 최대 6개 띠로 근사한다. 모양/크기/위치 인자는 읽고 무시한다. 띠마다 행 단위로 그려 명령 수가 많아 큰 상자에 여럿 쓰는 것은 피한다.

- **둥근 클립**: `overflow: hidden` 과 `border-radius` 를 같이 쓰면 자식이 둥근 모양으로 잘린다. 모서리 행 묶음(최대 12개)마다 자식을 다시 그리므로 자식이 많고 무거우면 비용이 든다.
- **글꼴**: `font-style: italic`, `font-family: uniform | alt | illageralt | 네임스페이스:경로`(목록의 첫 알려진 값; serif 같은 이름은 건너뜀). 글꼴별 폭으로 배치된다. 둘 다 상속된다.

- **부드러운 가장자리**: 둥근 모서리의 채움·테두리(실선, 네 변 두께 같음)·번지는 `box-shadow`·그라디언트(`linear/radial/conic`)는 셰이더로 안티앨리어싱되어 한 번에 그려진다(반지름이 서로 달라도 된다). `inset` 그림자와 둥근 이미지/영상(텍스처 전체)도 셰이더로 그려진다. 점선 테두리, 네 변 두께가 다른 테두리, 이미지의 일부 영역(`uv`)은 사각형 근사로 그려진다.

## CSS 중첩

규칙 안에 규칙을 쓸 수 있다(CSS Nesting).

```css
.card {
  padding: 4;
  &:hover { background: #333344; }      /* .card:hover */
  .title { color: #FFFFFF; }            /* .card .title */
  > .icon { width: 16; }                /* .card > .icon */
  & + & { margin-top: 4; }              /* .card + .card */
  @media (max-width: 300) { padding: 1; }
}
```

- `&` 는 부모 선택자다. `&` 가 없으면 부모의 후손으로 본다(`> + ~` 로 시작하면 그 관계). 부모가 여럿(`a, b`)이거나 `&` 가 맨 앞이 아닌 곳에 있으면 `:is(부모)` 로 푼다.
- 규칙 안의 `@media`/`@supports` 는 부모 선택자에 대한 조건 규칙이 된다. 그 밖의 `@` 규칙은 지원하지 않는다(경고).
- XML `<style>` 안에서 `&` 를 그냥 써도 된다(자동으로 `&amp;` 처리). `<![CDATA[ ]]>` 로 감싼 경우는 그대로다.
- 에디터의 속성 패널은 중첩 규칙을 합친 선택자(`.card:hover`)로 보여 주고, 그 자리(중첩 블록 안)에서 고치고 선언을 더한다.

## 2차 추가 (8A~8F)

### 입력·보이기
- `pointer-events: none | auto` — 마우스 대상에서 뺀다(겹친 장식 요소가 클릭을 막지 않게). 상속되고 자식이 `auto` 로 되돌릴 수 있다.
- `visibility: hidden | collapse | visible` — 자리는 차지하지만 그리지 않고 입력도 받지 않는다(`visible="false"` 는 자리도 없다). 상속된다.
- `accent-color` — 체크박스/슬라이더/진행 막대의 기본 강조색(`check-color`/`fill-color`/`bar-color` 가 있으면 그것이 우선). 상속된다.
- `scrollbar-width: auto | thin | none | <px>`, `scrollbar-color: <손잡이> [<바탕>]` — `scroll` 의 막대.

### 전환·애니메이션·글자
- 롱핸드: `transition-property/-duration/-timing-function/-delay`, `animation-name/-duration/-timing-function/-delay/-iteration-count/-direction/-fill-mode`. 숏핸드의 해당 부분만 덮어쓴다(`:hover { transition-duration: 100ms }`). 뒤에 쓴 숏핸드는 앞의 롱핸드를 지운다.
- `font: [italic] [bold|N] <크기>[/<줄 높이>] <글꼴>` 숏핸드.
- `text-indent`(첫 줄), `word-break: break-all`, `text-decoration-color`, `text-decoration-style: solid | double | dashed | dotted | wavy`(`text-decoration: underline dashed red` 도 가능), `text-align: justify`(줄바꿈하는 글의 마지막 줄 제외).

### 값
- 단위: `ch`(6px), `ex`(5px), `svw svh lvw lvh dvw dvh vi vb`(모두 `vw`/`vh` 와 같다), `in cm mm pc q`.
- 색: `lab() lch() oklab() oklch()`, `color-mix(in srgb, 색 [비율], 색 [비율])`(색 공간 이름과 무관하게 sRGB 로 섞는다), `light-dark(밝은 색, 어두운 색)`(항상 어두운 쪽).
- `@media`: `(hover: hover)`, `(pointer: fine)`, `(prefers-color-scheme: dark)`, `(prefers-reduced-motion)`(백엔드가 알려 주지 않으면 항상 아니다), 게임 전용 `(min-gui-scale: N)` / `(gui-scale >= N)`.
- 선택자: `:focus-visible`(Tab 으로 옮긴 포커스와 글자 입력 칸), `:placeholder-shown`, `:read-only`/`:read-write`, `:required`/`:optional`, `:nth-child(an+b of 선택자)`.

### 변환
- `transform: translate() translateX/Y() scale() scaleX/Y() rotate() skew() skewX/Y() matrix()` — 왼쪽부터 합성. `transform-origin`(키워드/px/%; 기본 가운데). 개별 속성 `translate: x y`, `scale: sx [sy]`, `rotate: 45deg`(단위 `deg turn rad grad`)도 함께 쓸 수 있고 순서는 CSS 와 같다(translate → rotate → scale → transform). 예전 `translate-x/-y` 도 그대로 된다.
- **마우스는 보이는 대로 판정한다**: 변환된 상자의 클릭/호버는 변환을 거꾸로 적용한 자리로 판정하고, 그 안의 위젯(슬라이더 등)도 자기 좌표로 받는다.
- `transition`/`@keyframes` 로 `transform` 을 움직일 수 있다(함수 목록의 이름·개수가 같을 때 함수별로 보간, `none` 은 같은 모양의 "변환 없음"으로 본다).
- 3D 함수(`rotateX`, `perspective` …)는 지원하지 않는다.

### 배경·이미지
- `background-image: url(파일.png) | url(네임스페이스:경로) | minecraft("경로") | 그라디언트`, 쉼표로 여러 층(첫 번째가 맨 위). 원격 주소(http)는 쓸 수 없다.
- `minecraft("block/dirt")` 는 게임 텍스처의 짧은 꼴: `minecraft:textures/block/dirt.png` 로 읽는다. `minecraft("create:block/x")` 처럼 네임스페이스를 줄 수 있고, 이미 `textures/` 로 시작하거나 `.png` 로 끝나면 다시 붙이지 않는다. `border-image` 에도 쓸 수 있다.
  예: `background: minecraft("block/dirt") repeat; background-size: 32px` (반복·위치·크기는 표준 CSS 처럼 `background` 숏핸드나 각 롱핸드로 준다).
  애니메이션 텍스처(`minecraft("block/water_still")`, `minecraft("block/fire_0")` 등)는 블록·아이템 아틀라스의 현재 프레임으로 그려 게임과 같은 속도로 움직이고, 크기도 한 프레임 크기로 본다.
- `sprite("widget/button")`(= `url(sprite:minecraft:widget/button)`)은 GUI 아틀라스 스프라이트(`textures/gui/sprites/` 아래). 타일 한 장마다 스프라이트의 늘이기 방식(nine-slice/tile)을 따르고, 원래 크기는 스프라이트 크기다. `border-image: sprite("...") 4 fill` 처럼 조각으로 자를 수도 있다.
- `background-size: auto | cover | contain | <w> [<h>]`, `background-position`(키워드/px/%/`right 10px bottom 5px`), `background-repeat: repeat | repeat-x | repeat-y | no-repeat`, `background-origin`/`background-clip: border-box | padding-box | content-box`.
- `background` 숏핸드 전체: `background: #102030 url(a.png) center / cover no-repeat, linear-gradient(...)`.
- `object-fit: fill | contain | cover | none | scale-down`, `object-position` — `<image>`/`<video>`.
- `border-image: url(a.png) <자르는 선> [fill] [/ <두께> [/ <바깥으로>]] [stretch | repeat | round]` 과 롱핸드 — 9조각 테두리(패널·버튼 틀).
- 둥근 모서리와 함께 쓰면 모서리 행 묶음마다 클립을 걸어 다시 그린다(한 장이 상자를 꼭 채우면 셰이더로 한 번에).

### grid
- `grid-template-areas` + `grid-area: 이름`(또는 `행 / 열 / 행 끝 / 열 끝`), `grid-row-start/-end`, `grid-column-start/-end`, 줄 이름 `[이름]`, 음수 줄 번호(`1 / -1`).
- `grid-auto-flow: row | column | dense`, `grid-auto-rows`, `grid-auto-columns`.
- `repeat(auto-fill | auto-fit, minmax(100px, 1fr))` — 컨테이너 폭에 따라 칸 수가 정해진다.
- 칸 안 정렬 `justify-items`/`align-items`, `place-items`, `place-self`; 트랙 정렬 `justify-content`/`align-content`, `place-content`.
- `display: grid` 인 일반 요소도 격자가 된다. 이때 칸 안 정렬의 기본은 CSS 처럼 `stretch`(`<grid>` 태그는 예전대로 `start`).

### 필터
- `filter: brightness() contrast() grayscale() sepia() saturate() hue-rotate() invert() opacity() drop-shadow()` — 그 요소와 자손 전체에 적용. 단색·그라디언트·글자는 색을 바꿔 그리고, 이미지는 셰이더로 픽셀마다 바꾼다(셰이더를 못 쓰면 밝기만 틴트로 흉내 낸다). 전환/애니메이션 가능.
- `drop-shadow()` 는 배경이 있는 상자에서 상자 모양 그림자로 그린다(글자·이미지의 모양을 따라가지 않는다).
- `blur()` 와 `backdrop-filter` 는 지원하지 않는다(게임이 프레임당 한 번의 전체 화면 블러만 제공한다). 쓰면 검사에서 알려 준다.

### 그 밖
- `position: sticky` + `top`/`bottom` — `scroll` 의 직접 자식만. 지나가는 형제 위에 그려진다.
- `clip-path: inset(위 오른쪽 아래 왼쪽 [round 반지름]) | circle(r at x y) | ellipse(rx ry at x y)` — 사각형 클립 여러 개로 근사(원·타원은 최대 12띠, 가장자리 계단). `polygon()` 없음. 마우스 판정에는 반영되지 않는다.
- 카운터: `counter-reset`, `counter-increment`, `counter-set`, `content: counter(이름[, 모양]) counters(이름, "구분자")`. 모양: `decimal decimal-leading-zero lower-alpha upper-alpha lower-roman upper-roman`.

## 아직 없는 것

`blur()`/`backdrop-filter`, 3D 변환, `mix-blend-mode`, `@container`, `@layer`/`@property`/`@scope`, `::first-line`/`::first-letter`, `clip-path: polygon()`, `:target`/`:lang`,
모든 속성에 대한 값 타입 검증(길이/숫자/색/열거형과 주요 숏핸드만 검사한다).

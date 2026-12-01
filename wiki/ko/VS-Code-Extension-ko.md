[English](VS-Code-Extension) · **한국어**

# VS Code 확장

[Visual Studio Code](https://code.visualstudio.com/) 용 Better UI/UX 확장은 UI 팩을 알아본다. `.uiml`, `.uicss`, `.uijs`, `manifest.json`, 번역 키를 검사하고 자동 완성하며,
게임이 도는 동안에는 게임에 붙어 게임의 오류, 스크립트 콘솔, 지금 화면을 보여 준다.

편집 기능은 혼자서도 돈다. 게임 연결은 선택이고, 게임이 개발 모드일 때만 있다.

## 설치

아직 Marketplace 에는 올라가 있지 않다. [GitHub Releases](https://github.com/MaGyul/Better-UI-UX/releases) 에서 `better-uiux-<버전>.vsix` 를 받은 뒤 VS Code 에서:

1. 확장 보기를 열고 위쪽의 `...` 에서 **Install from VSIX…** 를 고른다(명령 팔레트의 **Extensions: Install from VSIX…** 도 같다).
2. 받은 `.vsix` 를 고른다.

터미널에서는 `code --install-extension better-uiux-<버전>.vsix`. VS Code 1.90 이상이 필요하다.

확장의 메시지는 VS Code 표시 언어를 따른다: 기본은 영어, VS Code 를 한국어로 두면 한국어.

## 팩 열기

팩 폴더를 — 또는 팩이 든 폴더, 예를 들어 게임 폴더를 — VS Code 로 열면 된다. 따로 설정할 것은 없고, 확장은 사용자 폴더에 아무것도 쓰지 않는다.

- `"format": 1` 인 `manifest.json` 이 있는 폴더는 UI 팩이다([UI 팩](UI-Packs-ko)). 다른 프로젝트의 `manifest.json` 은 `format` 이 달라 건드리지 않는다.
- manifest 없이 `.uiml` 파일이 있는 폴더(`config/better-uiux/ui` 등)는 예전의 낱개 파일 방식으로 본다.
- 상태 표시줄에 `UI/UX n` 이 보인다. 누르면(또는 **Better UI/UX: Show UI packs**) 찾은 팩과 각 팩의 타입 출처가 나온다. **Better UI/UX: Find UI packs again** 은 다시 찾는다. manifest 나 `.uiml` 이 생기거나 없어지면 저절로도 다시 찾는다.
- 로그는 출력 창 **Better UI/UX** 에 있다.

### 스크립트 타입의 출처

- 팩이 게임 설치 안에 있으면(위로 올라가며 `config/better-uiux/types/` 를 찾는다) **게임이 만든 타입**을 쓴다. 그 게임의 아이템·블록 id, 번역 키, 설치한 다른 모드가 더한 스크립트 모듈까지 들어 있다.
- 아니면 확장에 든 **기준 타입**을 쓴다. 게임 전용 타입이 필요하면 팩을 게임 폴더 안에 두고 게임을 한 번 켠다.
- 게임은 개발 모드일 때 시작하면서(`[editor] types`, [설정](Configuration-ko) 참고), 그리고 `/uiux types` 를 입력할 때마다 이 타입을 쓴다. UI 폴더와 팩 루트에 `jsconfig.json` 도 쓰는데, 이 파일이 있으면 VS Code 는 그것을 그대로 쓴다.
- 게임의 타입 형식이 확장이 아는 것보다 새로우면 확장을 업데이트하라는 경고가 뜨고, 그동안은 기준 타입을 쓴다.

## 자동 완성과 검사

### `.uijs` 스크립트

스크립트는 게임의 타입과 함께 JavaScript 로 연다([스크립트](Scripting-ko), [스크립트 모듈](Script-Modules-ko)).

- 자동 완성, 없는 함수·변수 오류, 정의로 이동.
- `require('./x.uijs')` 와 확장자 없는 `require('./x')` 를 게임과 같은 순서로 찾는다.
- "ES 모듈로 바꾸기" 제안은 숨긴다. 게임 스크립트는 `require` 만 된다.
- 문서에서만 불리는 함수(`script:buy`)와 `onInit` 같은 훅은 "읽지 않음"으로 흐리게 표시하지 않는다.
- `getElementById('x')` / `querySelector('#x')` 의 id 가 그 스크립트를 불러오는 화면 어디에도 없으면 경고한다(스크립트가 그 요소를 직접 만들면 경고하지 않는다).

검사는 팩 폴더와 `.uijs` 에만 붙는다. 같은 VS Code 의 다른 JavaScript·TypeScript 프로젝트에는 영향이 없다.

### `.uiml` 문서

`.uiml` 은 **UIML** 로 연다([UIML 레퍼런스](UIML-Reference-ko)): XML 색칠에, 인라인 `<script>` 안은 JavaScript, 인라인 `<style>` 안은 UICSS 로 칠한다.
확장이 게임과 같은 규칙으로 검사하므로 인라인 스크립트의 `if (a < b && c)`, 인라인 스타일의 `syntax: '<length>'`, `test="hp < 6"` 은 괜찮고,
진짜 실수(닫히지 않은 태그, 보통 속성의 `&`)는 오류다. 여기에 더해:

- `onClick="script:buy"`: 함수 정의로 이동, `script:` 다음 함수 이름 자동 완성, 없는 함수 경고.
- `<script src="…">`: 그 파일로 이동, 파일이 없으면 경고.
- 속성 값의 색 미리보기와 색 고르기.
- **XML 도구가 받는 꼴로 바꾸기**(전구 또는 명령): 인라인 script·style 을 `<![CDATA[ … ]]>` 로 감싸고 `test`·`each`·`key` 의 `<`·`&` 를
  `&lt;`·`&amp;` 로 쓴다. 그러면 XML 도구와 [XSD 스키마](UIML-Reference-ko#xsd-스키마)가 받는다. 게임은 두 꼴을 같게 읽는다.
- 설정 `betterUiux.uimlAsXml`: `.uiml` 을 XML 로 연다(XML 확장의 XSD 자동 완성을 쓰려면). 그때는 XML 확장이 엄격하게 검사하므로 위 명령을 먼저 쓴다.

### `.uicss` 스타일시트

`.uicss` 는 자기 언어 `uicss` 로 연다. 색칠은 VS Code 의 CSS 문법을 쓰지만 CSS 검사기는 붙이지 않아서, 게임 전용 속성을 모른다고 표시하지 않는다([UICSS 레퍼런스](UICSS-Reference-ko)).

- 속성·값 자동 완성, 마우스를 올리면 쓸 수 있는 값 목록.
- 모르는 속성 경고와 가까운 이름 제안(`--변수` 는 검사하지 않는다).
- 색 미리보기와 색 고르기. 색은 `#RRGGBBAA` 로 **알파가 뒤**다. 게임과 같다.
- `var(--x)` 에서 변수 정의로 이동: 같은 파일을 먼저, 그다음 같은 팩의 다른 `.uicss` 를 찾는다.

### `.fsh` / `.glsl` 셰이더

팩 셰이더는 `glsl` 로 열린다: 색칠, 모드가 넣는 값과 도우미(`uTime`, `uPixel`, `uRadii`, `noise2` …)의 완성과 설명, `effect()` 조각.
`.uicss`(그리고 `.uiml` 의 style 속성)의 `shader("파일.fsh", …)` 안에서는 그 셰이더의 `uniform` 을 순서대로, 받는 값과 함께 인자 힌트로 보인다([셰이더](Shaders-ko)).
컴파일 오류는 아직 VS Code 가 아니라 게임의 오류 화면에 보인다.

### `manifest.json`

팩으로 알아본 폴더의 것만 본다. 모르는 키, 없는 `entry` / `styles` / `hud` / `replaces` 파일, 형식이 틀린 화면 id·팩 참조·`foreignWidgets` 값을 경고한다.
파일 값에서는 정의로 이동할 수 있다.

### 번역 키

`{t:키}`, 스크립트의 `i18n.t('키'` 와 `.translate('키'` 의 키([번역](Translations-ko)):

- 번역문과 함께 자동 완성, 마우스를 올리면 팩과 게임의 번역, 정의로 이동(팩의 `lang/*.json`).
- **없는 키는 확장이 게임의 키를 알 때만 경고한다**: 팩이 게임 설치 안에 있을 때(게임이 바닐라·모드 키 전체의 스냅샷을 타입 옆에 쓴다), 또는 게임에 연결되어 있을 때다. 팩 언어 파일만으로는 바닐라 키를 몰라 헛경고가 된다.
- 팩의 한 언어 파일에는 있고 다른 언어 파일에는 없는 키(`ko_kr.json` 에는 있고 `en_us.json` 에는 없는 것)는 그 언어 파일에 알린다.

### 알려진 한계

게임은 한 화면의 `<script src>` 파일들을 같은 전역 범위에서 돌리지만, TypeScript 는 `require(...)` 가 있는 파일을 따로 된 모듈로 본다.
그래서 그런 파일에서 다른 `<script>` 파일의 전역 함수를 부르면 "찾을 수 없다"가 나올 수 있다. 공유할 함수를 모듈로 빼서 `require` 하면 정확하다.

## 게임과 연결

게임이 개발 모드면 로컬 브리지를 연다(`[editor] bridge`, 기본 `auto` — 핫리로드나 인게임 에디터가 켜져 있으면 켜진다). `127.0.0.1` 에서만 듣고 토큰이 있어야 하며,
`~/.better-uiux/bridges/<pid>.json` 찾기 파일로 자기를 알린다. UI 팩(내장 `better_uiux:vanilla` 등)이 타이틀 화면을 대체해도 타이틀 화면이 뜨면 브리지가 열린다.

확장은 2초마다 실행 중인 게임을 찾고, 작업 영역의 팩을 쓰는 게임에 **알아서 붙는다**.

- 상태 표시줄에 `Minecraft: <위치> · <화면>` 이 보인다(타이틀·메뉴·월드·일시정지와 열린 UI 화면). 누르면 끊고, 맞는 게임이 없을 때는 실행 중인 게임 중 하나를 골라 붙는다.
  **Better UI/UX: Connect to / disconnect from the running game** 도 같다.
- 게임의 스크립트·스타일 오류와 경고가 **문제** 패널에 출처 `Minecraft` 로, 해당 파일과 줄에 뜬다. 연결이 끊기면 지워진다.
- 스크립트 `console` 출력은 출력 창 **Better UI/UX: 게임 콘솔**(VS Code 가 영어면 Game Console) 에 나온다.
- 번역 키는 게임의 지금 번역 표를 쓴다. 그래서 게임 폴더 밖의 팩에서도 없는 키를 경고한다.
- 파일을 저장하면 평소처럼 게임의 핫리로드가 읽는다. 게임에서 핫리로드가 꺼져 있으면 상태 표시줄 툴팁에 그렇게 나온다.
- 대체된 컨테이너 화면(인벤토리, 상자, 화로 ...)도 지원한다. 상태 표시줄에 그 문서가 보이고, 진단·화면 트리·요소 강조·코드 실행(`[editor] bridgeEval = true` 일 때)이 동작한다. 강조는 슬롯 아이템 위에 그린다. 확장의 다시 불러오기도 컨테이너 화면을 제자리에서 다시 읽는다. 컨테이너는 열린 채이고 아이템도 그대로다.

게임은 편집기를 기다리지 않는다: 확장이 읽기를 멈춰(확장 호스트가 중단점에 걸리는 등) 게임의 알림이 쌓이면 게임이 그 연결을 끊고, 확장은 다음 확인 때 다시 붙는다.
브리지 메시지 하나는 3,200만 글자까지다. 그보다 큰 답(아주 큰 모드팩의 번역 표 등)은 그 답만 건너뛰고 연결은 그대로 둔다. 이때 출력 창 **Better UI/UX: 게임 콘솔**(VS Code 가 영어면 Game Console) 에 번역 표를 받지 못했다고 나오고, 없는 키 검사는 팩의 lang 파일만 쓴다. 소켓 오류(게임을 강제로 끔, 낡은 포트)도 같은 출력 창에 적히고, 확장은 다음 확인 때 다시 붙는다.
토큰을 보내기 전 연결은 몇 개만 받고, 5초 안에 토큰을 보내야 한다.

게임에서 `/uiux bridge` 를 입력하면 브리지의 포트, 연결된 편집기 수, 찾기 파일이 나온다. 브리지가 꺼져 있으면 이 명령이 켠다.

### 명령

| 명령 | 하는 일 |
|---|---|
| **Open this screen in the game** | 지금 `.uiml` 을 게임에서 연다. 편집기 제목 줄의 ▶ 버튼과 탐색기의 `.uiml` 오른쪽 클릭 메뉴에도 있다 |
| **Reload the open screen in the game** | 게임에 열린 UI 화면을 다시 읽는다. 대체된 컨테이너 화면도 다시 읽는다 |
| **Link this pack folder to the running game** | 아래 참고 |
| **Unlink this pack folder from the game** | 연결한 폴더를 다시 푼다 |
| **Evaluate in the game screen's script** | 열린 화면의 스크립트에서 코드를 돌린다(아래 참고) |
| **Make this .uiml valid for XML tools** / **Make all .uiml files valid for XML tools** | 인라인 script·style 은 CDATA, 식의 `<`·`&` 는 `&lt;`·`&amp;`. 작업 영역 전체는 열린 편집기에서 바꾸고 저장하지 않는다 |

### 게임 밖 폴더 연결

게임은 도는데 열린 팩 폴더를 모르면 — 예를 들어 다른 곳에 있는 git 저장소 — 확장이 한 번 연결을 제안한다.
**Link this pack folder to the running game** 은 게임에 묻고, **게임 화면에** 확인 창이 뜬다. 거기서 허락해야만 연결된다(2분 안에 답이 없으면 거절로 본다).
확인 창이 떠 있는 동안에도 확장의 다른 요청(화면 트리, 열기, 다시 읽기, 강조)은 그대로 동작한다.

허락한 폴더는 개발 팩 `packs:<폴더 이름>` 이 되고, `uiuxpacks/` 에 있는 같은 id 의 팩보다 먼저 쓰인다. 게임 설정의 `[editor] linkedPacks` 에 남아서
다음에 시작할 때도 브리지가 켜져 있으면 다시 연결된다. 풀려면 그 설정에서 지우거나 **Unlink this pack folder from the game** 을 쓴다.

### 게임 화면의 요소 트리

연결된 동안 탐색기에 **Game screen (Better UI/UX)** 보기가 생긴다. 게임에 열린 화면의 요소 트리와 각 요소의 위치·크기가 보인다.
요소를 고르면 게임 화면에 2초 동안 외곽선을 그리고 `.uiml` 의 그 줄로 간다. 보기의 새로 고침 버튼은 트리를 다시 받는다.

### 게임의 오류 화면에서 이동

게임 [오류 화면](Error-Overlay-ko)의 위치(`파일:줄`)를 누르면 연결된 VS Code 에서 그 파일과 줄이 열린다.
연결이 없으면 게임은 대신 `[editor] externalEditor` 를 쓴다([인게임 에디터](In-Game-Editor-ko#외부-편집기)).

### 코드 돌리기

**Evaluate in the game screen's script** 는 코드를 입력받아 게임에 열린 화면의 스크립트 샌드박스에서 돌린다. 결과는 게임 콘솔 출력 창에 `⇐ …` 로 나온다.
기본은 꺼져 있다. 게임 설정에 `[editor] bridgeEval = true` 를 넣어야 쓸 수 있다.

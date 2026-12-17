[English](VS-Code-Extension) · **한국어**

# VS Code 확장

Better UI/UX 확장은 [Visual Studio Code](https://code.visualstudio.com/)가 UI 팩을 알아보게 해 줍니다. `.uiml`, `.uicss`, `.uijs`, `manifest.json`, 번역 키를 검사하고 자동 완성하며, 게임이 실행 중이면 게임에 연결해 게임의 오류, 스크립트 콘솔, 실시간 화면을 보여 줍니다.

편집 기능은 확장만으로 동작합니다. 게임 연결은 선택 사항이며, 게임이 개발 모드일 때만 쓸 수 있습니다.

## 설치

아직 마켓플레이스에는 없습니다. [GitHub Releases](https://github.com/MaGyul/Better-UI-UX/releases)에서 `better-uiux-<version>.vsix`를 내려받은 뒤 VS Code에서 다음과 같이 설치하세요.

1. 확장 보기를 열고 위쪽의 `...`을 눌러 **VSIX에서 설치...**를 고릅니다(또는 명령 팔레트에서 **Extensions: Install from VSIX...** 실행).
2. 내려받은 `.vsix` 파일을 고릅니다.

터미널에서는 `code --install-extension better-uiux-<version>.vsix`를 실행합니다. VS Code 1.90 이상이 필요합니다.

확장의 메시지는 VS Code의 표시 언어를 따릅니다. 기본은 영어이고, VS Code가 한국어로 설정되어 있으면 한국어로 나옵니다.

## 팩 열기

VS Code에서 팩 폴더나 팩을 품은 아무 폴더(게임 폴더 등)를 여세요. 따로 설정할 것도, 폴더에 무언가를 써 둘 것도 없습니다.

- `"format": 1`인 `manifest.json`이 있는 폴더가 UI 팩입니다([UI 팩](UI-Packs-ko)). 다른 프로젝트의 `manifest.json`은 `format`이 다르므로 건드리지 않습니다.
- manifest 없이 `.uiml` 파일만 있는 폴더(예: `config/better-uiux/ui`)는 예전 방식의 단독 파일 구조로 다룹니다.
- 상태 표시줄에 `UI/UX n`이 나옵니다. 클릭하거나 **Better UI/UX: Show UI packs**를 실행하면 찾은 팩과 각 팩의 타입 출처를 볼 수 있습니다. **Better UI/UX: Find UI packs again**은 다시 찾습니다. manifest나 `.uiml` 파일이 생기거나 없어질 때도 알아서 다시 찾습니다.
- 로그는 출력 채널 **Better UI/UX**에 있습니다.

### 스크립트 타입의 출처

- 팩이 게임 설치 폴더 안에 있으면(확장이 위쪽 폴더로 올라가며 `config/better-uiux/types/`를 찾습니다) **게임이 만든 타입**을 씁니다. 그 게임의 아이템·블록 id, 번역 키, 설치된 다른 모드가 추가한 스크립트 모듈까지 들어 있습니다.
- 아니면 확장에 들어 있는 **기본 타입**을 씁니다. 게임에 맞는 타입을 쓰려면 팩을 게임 폴더 안에 두고 게임을 한 번 실행하세요.
- 게임은 개발 모드로 시작할 때(`[editor] types`, [설정](Configuration-ko))와 `/uiux types`를 실행할 때마다 타입을 씁니다. UI 폴더와 팩 루트에는 `jsconfig.json`도 써 두며, 이 파일이 있으면 VS Code가 그대로 씁니다.
- 게임의 타입 형식이 확장이 아는 것보다 새로우면 확장을 업데이트하라는 경고가 나오고, 그동안은 기본 타입을 씁니다.

## 자동 완성과 검사

### `.uijs` 스크립트

스크립트는 게임의 타입([스크립트](Scripting-ko), [스크립트 모듈](Script-Modules-ko))을 바탕으로 JavaScript로 열립니다.

- 자동 완성, 모르는 함수와 변수 오류 표시, 정의로 이동이 됩니다.
- `require('./x.uijs')`와 확장자를 뺀 `require('./x')`는 게임과 같은 순서로 찾습니다.
- "ES 모듈로 변환" 제안은 숨깁니다. 게임 스크립트는 `require`만 지원합니다.
- 문서에서만 부르는 함수(`script:buy`)나 `onInit` 같은 훅은 안 쓰는 것으로 흐리게 표시하지 않습니다.
- `getElementById('x')` / `querySelector('#x')`는 그 스크립트를 불러오는 화면에 그 id가 없으면 경고합니다(스크립트가 그 요소를 직접 만드는 경우는 제외).

검사는 팩 폴더와 `.uijs` 파일에만 적용되며, VS Code의 다른 JavaScript·TypeScript 프로젝트에는 영향이 없습니다.

### `.uiml` 문서

`.uiml` 파일은 **UIML**([UIML 레퍼런스](UIML-Reference-ko))로 열리며, XML 색 입히기에 인라인 `<script>` 안은 JavaScript로, 인라인 `<style>` 안은 UICSS로 칠합니다.
확장은 게임의 규칙으로 파일을 검사하므로 인라인 스크립트의 `if (a < b && c)`, 인라인 스타일의 `syntax: '<length>'`, `test="hp < 6"`은 문제없이 받아들이고, 닫히지 않은 태그나 일반 속성의 `&` 같은 진짜 오류만 표시합니다. 그 밖에:

- `onClick="script:buy"`: 함수 정의로 이동하고, `script:` 뒤에서 함수 이름을 자동 완성하며, 없는 함수는 경고합니다.
- `<script src="…">`: 그 파일로 이동하고, 파일이 없으면 경고합니다.
- 속성의 색을 미리 보여 주고 색 선택기를 띄웁니다.
- **.uiml을 XML 도구에서도 유효하게 만들기**(전구 또는 명령): 인라인 스크립트와 스타일을 `<![CDATA[ … ]]>`로 감싸고 `test`/`each`/`key`의 `<`와 `&`를 `&lt;`/`&amp;`로 바꿔, XML 도구와 [XSD 스키마](UIML-Reference-ko#xsd-스키마)가 파일을 받아들이게 합니다. 게임은 두 형식을 똑같이 읽습니다.
- `betterUiux.uimlAsXml` 설정: `.uiml`을 대신 XML로 엽니다(XML 확장의 XSD 자동 완성을 쓰고 싶을 때). XML 확장은 엄격하게 검사하므로 먼저 위 명령을 실행해 두세요.

### `.uicss` 스타일시트

`.uicss` 파일은 고유 언어 `uicss`로 열립니다. 색 입히기는 VS Code의 CSS 문법을 빌려 쓰지만 일반 CSS 검사기는 붙이지 않으므로, 게임 전용 속성을 모른다고 표시하지 않습니다([UICSS 레퍼런스](UICSS-Reference-ko)).

- 속성과 값을 자동 완성하고, 마우스를 올리면 허용되는 값을 보여 줍니다.
- 모르는 속성은 "혹시 이것인가요?" 제안과 함께 경고합니다(`--변수`는 검사하지 않음).
- 색 미리 보기와 색 선택기가 있습니다. 색은 게임과 같이 `#RRGGBBAA`, 즉 **알파가 맨 뒤**입니다.
- `var(--x)`는 변수 정의로 이동합니다. 같은 파일을 먼저 찾고, 그다음 팩의 다른 `.uicss` 파일을 찾습니다.
- `shader("file.fsh", …)` 안에서는(`.uiml`의 스타일 속성에서도) 셰이더의 `uniform`이 순서대로 인수 힌트로 나오며, 각 자리에 어떤 값이 들어가는지도 보여 줍니다([셰이더](Shaders-ko)).

### `.fsh` / `.glsl` 셰이더

팩의 셰이더는 `glsl`로 열립니다. 모드의 입력값과 도우미 함수(`uTime`, `uPixel`, `uRadii`, `noise2` 등)의 색 입히기, 자동 완성, 마우스 올림 설명과 `effect()` 코드 조각이 있습니다.
컴파일 오류는 아직 VS Code가 아니라 게임의 오류 화면에 나옵니다.

### `manifest.json`

팩으로 인식한 폴더에서만 경고합니다: 모르는 키, 없는 `entry` / `styles` / `hud` / `replaces` 파일, 형식이 틀린 화면 id, 팩 참조, `foreignWidgets` 값.
파일 값에서 정의로 이동할 수 있습니다.

### 번역 키

`{t:key}`의 키와 스크립트의 `i18n.t('key'`, `.translate('key'`([번역](Translations-ko))에서:

- 번역된 글자와 함께 자동 완성하고, 마우스를 올리면 팩과 게임의 번역을 보여 주며, 팩의 `lang/*.json`으로 정의 이동이 됩니다.
- **모르는 키는 확장이 게임의 키를 알 때만 표시합니다.** 팩이 게임 설치 폴더 안에 있거나(게임이 바닐라와 모드의 키 전체를 타입 옆에 스냅숏으로 써 둡니다) 게임에 연결되어 있을 때입니다. 팩의 언어 파일만으로는 바닐라 키를 잘못 경고하게 되기 때문입니다.
- 팩의 언어 파일 중 한쪽에만 있는 키(예: `ko_kr.json`에는 있고 `en_us.json`에는 없음)는 키가 빠진 언어 파일에 표시합니다.

### 알려진 한계

게임은 한 화면의 `<script src>` 파일을 모두 같은 전역 스코프에서 실행하지만, TypeScript는 `require(...)`가 있는 파일을 별도 모듈로 봅니다.
그런 파일에서 다른 `<script>` 파일의 전역 함수를 부르면 "cannot find name" 오류가 날 수 있습니다. 정확하게 검사하려면 함께 쓰는 함수를 모듈로 옮기고 `require`하세요.

## 게임에 연결하기

게임은 개발 모드에서 로컬 브리지(`[editor] bridge`)를 엽니다(기본값 `auto`: 핫 리로드나 게임 내 편집기가 켜져 있으면 열림). 브리지는 `127.0.0.1`에서만 듣고, 토큰을 요구하며, `~/.better-uiux/bridges/<pid>.json` 발견 파일로 자신을 알립니다. UI 팩(예: 내장 `better_uiux:vanilla`)이 타이틀 화면을 대체해도 화면이 뜨는 즉시 브리지가 열립니다.

확장은 2초마다 실행 중인 게임을 찾고, 작업 영역의 팩을 쓰는 게임에 **알아서 연결합니다**.

- 상태 표시줄에 `Minecraft: <where> · <screen>`(타이틀, 메뉴, 월드, 일시 정지와 열린 UI 화면)이 나옵니다. 클릭하면 연결을 끊거나, 맞는 게임이 없을 때 실행 중인 게임 중 하나를 고릅니다.
  **Better UI/UX: Connect to / disconnect from the running game**도 같습니다.
- 게임의 스크립트·스타일 오류와 경고가 출처 `Minecraft`로 **문제** 패널의 해당 파일과 줄에 나옵니다. 게임과 연결이 끊기면 지웁니다.
- 스크립트의 `console` 출력은 **Better UI/UX: Game Console** 출력 채널로 갑니다.
- 번역 키 검사에 게임의 현재 번역 표를 쓰므로, 게임 폴더 밖의 팩에서도 모르는 키를 표시합니다.
- 파일을 저장하면 평소처럼 게임의 핫 리로드가 반영합니다. 게임에서 핫 리로드가 꺼져 있으면 상태 표시줄 툴팁이 알려 줍니다.
- 대체한 컨테이너 화면(인벤토리, 상자, 화로 등)도 지원합니다. 상태 표시줄에 그 문서가 나오고, 진단, 화면 트리, 요소 강조, 코드 실행(`[editor] bridgeEval = true`일 때)이 모두 됩니다. 강조는 슬롯 아이템 위에 그립니다. 확장에서 다시 읽으면 컨테이너 화면도 그 자리에서 다시 읽으며, 컨테이너는 열린 채로 아이템도 그대로 있습니다.

게임은 편집기를 기다리지 않습니다. 예를 들어 확장 호스트가 중단점에 멈춰 읽기를 멈추고 게임 메시지가 쌓이면, 게임은 그 연결을 끊고 확장은 다음 확인 때 다시 연결합니다.
브리지 메시지 하나는 최대 3,200만 자입니다. 이보다 큰 메시지(예: 아주 큰 모드팩의 번역 표)가 오면 확장은 그 응답만 건너뛰고 연결을 유지합니다. 이때 출력 채널 **Better UI/UX: Game Console**에 번역 표를 받지 못했다고 남기고, 모르는 키 검사는 팩의 lang 파일만으로 합니다. 소켓 오류(게임 종료, 오래된 포트 등)는 같은 출력 채널에 남고, 확장은 다음 확인 때 다시 연결합니다.
아직 토큰을 보내지 않은 연결은 동시에 몇 개만 받으며, 각 연결은 5초 안에 토큰을 보내야 합니다.

게임에서 `/uiux bridge`를 실행하면 브리지의 포트, 연결된 편집기 수, 발견 파일을 보여 줍니다. 브리지가 꺼져 있으면 이 명령이 켭니다.

### 명령

| 명령 | 하는 일 |
|---|---|
| **Open this screen in the game** | 지금 `.uiml`을 게임에서 엽니다. 편집기 제목 줄의 ▶ 버튼과 탐색기 오른쪽 클릭 메뉴에도 있습니다 |
| **Reload the open screen in the game** | 게임에 열린 UI 화면을 다시 읽습니다. 대체한 컨테이너 화면도 됩니다 |
| **Link this pack folder to the running game** | 아래 참고 |
| **Unlink this pack folder from the game** | 연결한 폴더를 다시 뺍니다 |
| **Evaluate in the game screen's script** | 열린 화면의 스크립트에서 코드를 실행합니다(아래 참고) |
| **Make this .uiml valid for XML tools** / **Make all .uiml files valid for XML tools** | 인라인 스크립트와 스타일에 CDATA를, 식에 `&lt;`/`&amp;`를 씁니다. 작업 영역 전체를 바꾸며, 열린 편집기에서는 저장하지 않은 상태로 둡니다 |

### 게임 밖의 폴더 연결하기

게임은 실행 중인데 연 팩 폴더를 게임이 모르면(예: 다른 곳에 있는 git 저장소) 확장이 연결할지 한 번 묻습니다.
**Link this pack folder to the running game**을 실행하면 게임이 **게임 안에** 확인 화면을 띄워 묻습니다. 수락해야만 연결되며(2분 안에 답하지 않으면 거부), 그동안에도 확장의 다른 요청(화면 트리, 열기, 다시 읽기, 강조)은 계속 동작합니다.

수락한 폴더는 개발용 팩 `packs:<folder name>`이 되어 `uiuxpacks/`의 같은 id 팩보다 우선합니다. 게임의 `[editor] linkedPacks`에 저장되어 다음에 브리지와 함께 시작할 때 다시 연결됩니다. 그 설정에서 빼거나 **Unlink this pack folder from the game**을 실행하면 연결이 풀립니다.

### 게임 화면 트리

연결되어 있으면 탐색기에 **Game screen (Better UI/UX)** 보기가 생깁니다. 게임에 열린 화면의 요소 트리를 위치, 크기와 함께 보여 줍니다.
요소를 고르면 게임에서 2초 동안 테두리를 그리고 `.uiml`의 해당 줄로 이동합니다. 보기의 새로 고침 버튼은 트리를 다시 불러옵니다.

### 게임 오류 화면에서 바로 가기

게임 [오류 화면](Error-Overlay-ko)의 위치(`file:line`)를 클릭하면 연결된 VS Code에서 그 파일과 줄이 열립니다.
연결되어 있지 않으면 게임은 `[editor] externalEditor`를 씁니다([게임 내 편집기](In-Game-Editor-ko#외부-편집기)).

### 코드 실행하기

**Evaluate in the game screen's script**는 코드를 입력받아 게임에 열린 화면의 스크립트 샌드박스에서 실행하고, 결과를 Game Console 채널에 `⇐ …`로 출력합니다.
기본적으로 꺼져 있으며, 게임 설정에서 `[editor] bridgeEval = true`일 때만 동작합니다.

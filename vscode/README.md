# Better UI/UX — VS Code 확장

Better UI/UX(마인크래프트 모드)의 UI 팩을 VS Code 에서 고칠 때 쓰는 확장([docs/editor-code-plan.md](../docs/editor-code-plan.md) C1b, C2).

## 하는 일

- **팩 폴더를 그냥 열면 된다**: `manifest.json`(`"format": 1`)이 있는 폴더는 UI 팩, manifest 없이 `.uiml` 이 있는 폴더(`config/better-uiux/ui`)는 기존 방식으로 알아본다.
  다른 프로젝트의 `manifest.json` 은 `format` 이 달라 건드리지 않는다. 상태 표시줄의 `UI/UX n` 을 누르면 찾은 팩과 쓰는 타입이 보인다.
- **`.uijs` 를 JavaScript 로**: 자동 완성, 없는 함수/변수 오류, 정의로 이동. `require('./x.uijs')` 와 확장자 없는 `require('./x')` 도 게임과 같은 순서로 찾는다.
- **타입은 어디서**: 팩이 게임 설치 안에 있으면(위로 올라가며 `config/better-uiux/types/` 를 찾는다) **게임이 만든 타입**(그 게임의 모드 모듈·아이템 id 포함),
  아니면 확장에 든 **기준 타입**. `jsconfig.json` 이 없어도 TS 플러그인이 타입과 검사 설정(checkJs, es2024, 브라우저 DOM·`@types` 빼기, strict 끔)을 넣는다.
  게임이 만든 `jsconfig.json` 이 있으면 그것을 쓰고 타입을 또 넣지 않는다. 사용자 폴더에는 아무것도 쓰지 않는다.
- `.uijs` 에서는 "ES 모듈로 바꾸기" 제안을 숨긴다(게임 스크립트는 `require` 만 된다).
- 플러그인은 VS Code 의 모든 JS/TS 프로젝트에 붙지만 팩 폴더와 `.uijs` 에만 영향을 준다. 다른 플러그인이 등록한 확장자(예: `.svelte`)는 그대로 둔다.
- `.uiml` 은 XML 로 연다.
- **UIML ↔ 스크립트**: `.uiml` 의 `onClick="script:buy"` 에서 정의로 이동, `script:` 다음 함수 이름 자동 완성, 없는 함수·없는 `<script src>` 파일 경고,
  `<script src>` 에서 그 파일로 이동. `.uijs` 에서는 `script:` 로만 불리는 함수(와 `onInit` 같은 훅)에 "읽지 않음" 표시를 하지 않고,
  `getElementById('x')`/`querySelector('#x')` 의 id 가 그 스크립트를 불러오는 화면 어디에도 없으면 경고한다(스크립트가 그 id 를 직접 만들면 경고하지 않는다).
- **`.uicss`**: 자기 언어(`uicss`)로 연다 — 색칠은 VS Code 의 CSS 문법을 쓰지만 CSS 검사기는 붙이지 않는다(게임 전용 속성을 모른다고 표시하지 않게).
  속성·값 자동 완성과 마우스를 올리면 값 후보(게임이 만든 `uiux-css.json`), 모르는 속성 경고(가까운 이름 제안, `--변수` 는 빼고),
  색 미리보기·고르기(`#RRGGBBAA` 처럼 **알파가 뒤** — 게임과 같다. `.uiml` 속성 값의 색도), `var(--x)` 정의로 이동(같은 파일 → 같은 팩의 다른 .uicss).
- **manifest.json**(팩으로 알아본 폴더의 것만): 모르는 키, 없는 entry/styles/hud/replaces 파일, 화면 id·팩 참조·foreignWidgets 형식을 경고하고 파일 값에서 정의로 이동.
- **번역 키**(`{t:키}`, 스크립트의 `i18n.t('키'`·`.translate('키'`): 자동 완성(번역문과 함께), 마우스를 올리면 팩·게임의 번역, 정의로 이동(팩 `lang/*.json`).
  팩이 게임 설치 안이면 게임이 만든 번역 스냅샷(`uiux-lang.json`, 바닐라·모드 키 포함)도 쓰고, **그때만** 없는 키를 경고한다(팩 언어 파일만으로는 바닐라 키를 몰라 헛경고가 된다).
  팩 언어 파일끼리 빠진 키(ko_kr 에는 있고 en_us 에는 없는 것)는 언어 파일에 알린다.
- **실행 중인 게임과 자동 연결**: 게임이 개발 중일 때(`[editor] bridge = "auto"` — 핫리로드나 에디터가 켜져 있으면) `~/.better-uiux/bridges/<pid>.json` 을 쓰면,
  작업 영역의 팩을 쓰는 게임에 알아서 붙는다(127.0.0.1, 토큰). 상태 표시줄 `Minecraft: 월드 · 화면` — 누르면 끊기/다른 게임 고르기.
  게임의 스크립트·스타일 오류는 문제 패널(출처 `Minecraft`), 스크립트 `console` 은 출력 창 `Better UI/UX: 게임 콘솔`.
  연결된 동안 번역 키는 게임의 지금 번역 표를 쓴다(게임 설치 밖의 팩에서도 없는 키 경고). 명령: `Open this screen in the game`(.uiml 편집기 제목 줄의 ▶), `Reload the open screen in the game`.
- **게임 밖 폴더 연결**: 게임은 도는데 이 팩 폴더(예: git 저장소)를 모르면 한 번 묻는다 → `Link this pack folder to the running game` → 게임 화면에 확인 창이 뜨고
  **사람이 허락해야** `packs:<폴더 이름>` 개발 팩이 된다(같은 id 의 uiuxpacks 팩보다 먼저). 허락한 경로는 게임 config 의 `[editor] linkedPacks` 에 남는다.
- **게임 화면의 요소 트리**: 연결된 동안 탐색기에 `Game screen (Better UI/UX)` — 요소를 고르면 게임 화면에 2초 동안 외곽선을 그리고 .uiml 의 그 줄로 간다.
- **게임의 오류 화면에서 위치(파일:줄)를 누르면** 연결된 VS Code 에서 그 파일·줄이 열린다(연결이 없으면 게임의 `[editor] externalEditor` 로).
- **Evaluate in the game screen's script**: 열린 화면의 스크립트 샌드박스에서 코드를 돌려 결과(`⇐ …`)를 게임 콘솔 출력 창에 낸다.
  게임 config 의 `[editor] bridgeEval = true` 일 때만(기본 꺼짐).
- 알려진 한계: 게임은 한 화면의 `<script src>` 파일들을 같은 전역 범위에서 돌리지만, TypeScript 는 `require(...)` 가 있는 파일을 따로 된 모듈로 본다.
  그래서 그런 파일에서는 다른 `<script>` 파일의 전역 함수를 부르면 "찾을 수 없다" 가 나올 수 있다(공유할 함수는 모듈로 빼서 `require` 하면 정확하다).

명령: `Better UI/UX: Show UI packs`, `Better UI/UX: Find UI packs again`. 로그는 출력 창의 `Better UI/UX`.

## 개발

```sh
cd vscode
npm install          # ts-plugin 을 node_modules 에 연결
npm run types        # 저장소 루트에서 ./gradlew :core:baselineTypes 를 돌려 기준 타입을 types/ 에 복사(SKIP_GRADLE=1 이면 복사만)
# VS Code 에서 이 폴더를 열고 F5(확장 개발 호스트) 또는 "Developer: Install Extension from Location..." 으로 vscode/ 를 고른다
```

## 시험

```sh
cd vscode && npm test     # 기준 타입을 만들고 실제 VS Code 를 띄워(빈 사용자/확장 폴더, 다른 확장 꺼짐) 세 경우를 확인한다
```

- A: 게임이 만든 jsconfig.json + 타입 폴더 / B: manifest.json 만 있는 팩 폴더 / C: 게임 설치 안의 팩(게임 타입에만 있는 모드 모듈까지)
- 경우마다 일부러 틀린 줄의 오류, 다른 줄 오류 없음(중복 선언 없음), 자동 완성, `.uijs` 정의로 이동.
- `VSCODE_PATH=<실행 파일>` 로 다른 VS Code, `UIUX_TSLOG=1` 이면 tsserver 로그를 시험 폴더의 `user/logs` 에 남긴다.

## 패키지와 배포

```sh
cd vscode
npm run package      # 기준 타입 → LICENSE 복사 → better-uiux-<버전>.vsix, 그리고 .vsix 안에 TS 플러그인·타입이 들었는지 확인
npm run test:vsix    # 만든 .vsix 를 빈 확장 폴더에 설치해(개발 폴더 대신) 같은 통합 시험을 돌린다
```

- 설치: VS Code 의 확장 보기 `...` → `Install from VSIX...`, 또는 `code --install-extension better-uiux-<버전>.vsix`.
- 게시(사람이 한다 — 게시자 계정과 토큰이 필요): VS Code Marketplace 는 `npx vsce publish --packagePath better-uiux-<버전>.vsix`(게시자 `magyul` 을 먼저 만든다),
  Open VSX 는 `npx ovsx publish better-uiux-<버전>.vsix -p <토큰>`. 버전은 `package.json` 의 `version` 을 올린다.
- `.vsix` 에는 시험·도구·`@vscode/*` 개발 의존성이 들어가지 않는다(`.vscodeignore`). 런타임 의존성은 `ts-plugin` 하나뿐이다.

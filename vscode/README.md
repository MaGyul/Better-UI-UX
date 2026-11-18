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

마켓플레이스/Open VSX 배포와 `.vsix` 만들기는 C2e 에서 정한다.

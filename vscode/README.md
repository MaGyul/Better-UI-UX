# Better UI/UX — VS Code 확장

Better UI/UX(마인크래프트 모드)의 UI 팩을 VS Code 에서 고칠 때 쓰는 확장. 지금 단계(C1b, [docs/editor-code-plan.md](../docs/editor-code-plan.md))에서 하는 일:

- `.uijs` 스크립트를 JavaScript 로 열고, 게임이 만든 타입 정의(`config/better-uiux/types/*.d.ts`)와 `jsconfig.json` 으로 **자동 완성·없는 함수/변수 오류·정의로 이동**이 되게 한다.
  - TypeScript 서버 플러그인(`ts-plugin/`)이 `.uijs` 를 프로젝트에 넣고(원래 tsserver 는 모르는 확장자를 jsconfig 의 include 에서 뺀다),
    `require('./x.uijs')` 와 확장자 없는 `require('./x')`(게임과 같은 순서) 를 실제 파일로 해석한다.
  - `.uijs` 에서는 "ES 모듈로 바꾸기" 제안을 숨긴다(게임 스크립트는 `require` 만 된다).
  - 플러그인은 VS Code 의 모든 JS/TS 프로젝트에 붙지만 `.uijs` 파일에만 영향을 준다. 다른 플러그인이 등록한 확장자(예: `.svelte`)는 그대로 둔다.
- `.uiml` 을 XML 로 연다(태그 자동 완성·검사는 C2).

게임 쪽 준비: 게임을 한 번 켜면(`[editor] types = "auto"` 이고 핫리로드나 에디터가 켜져 있을 때) 또는 `/uiux types` 로 타입 정의와 `jsconfig.json` 이 생긴다.
VS Code 에서는 `config/better-uiux/ui` 폴더나 `uiuxpacks/<팩>` 폴더를 연다.

## 개발

```sh
cd vscode
npm install                       # ts-plugin 을 node_modules 에 연결
# VS Code 에서 이 폴더를 열고 F5(확장 개발 호스트) 또는 명령 "Developer: Install Extension from Location..." 으로 vscode/ 를 고른다
```

## 시험

실제 VS Code 를 띄워(빈 사용자/확장 폴더, 다른 확장 꺼짐) `.uijs` 시험 폴더의 진단·자동 완성·정의로 이동을 확인한다.

```sh
./gradlew :core:baselineTypes     # 저장소 루트에서: 게임 없이 만든 기준 타입(core/build/uiux-types)
cd vscode && npm test             # 설치된 VS Code 를 쓴다(없으면 내려받는다). 다른 실행 파일: VSCODE_PATH=<경로> npm test
```

마켓플레이스/Open VSX 배포와 `.vsix` 만들기는 C2 에서 정한다.

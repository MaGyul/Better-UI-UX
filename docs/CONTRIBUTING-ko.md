[English](../CONTRIBUTING.md) · **한국어**

# Better UI/UX 기여 안내

도와주셔서 고맙습니다. 이 문서는 저장소 구조, 빌드와 테스트, 코드 스타일, 문제 신고 방법을 다룹니다.
모드 사용법은 [위키](https://github.com/MaGyul/Better-UI-UX/wiki/Home-ko)를 보세요.

## 저장소 구조

| 모듈 | 내용 | 라이선스 |
|---|---|---|
| `api` | 다른 모드가 컴파일하는 공개 Java API(`UiApi`, `UiGfx`, `ShaderSpec` …) | Apache-2.0 |
| `core` | 마인크래프트 없는 엔진: UIML 파서, UICSS, 레이아웃, 애니메이션, DOM, 에디터 모델, 팩, 동기화 번들 | Apache-2.0 |
| `backend-mc26` | 마인크래프트 26.x 와 맞닿는 모든 것: 화면, 그리기, 입력, 미디어, 명령, 내장 팩 | Apache-2.0 |
| `fabric`, `neoforge` | 로더 진입점, 믹스인, 릴리스 jar. 클라이언트 GameTest 는 Fabric 에 있다(`fabric/src/gametest`) | Apache-2.0 |
| `shaded-jaad` | JAAD AAC 해독기 포크를 우리 패키지로 옮긴 것 | Apache-2.0 |
| `script-graal` | 선택 애드온: JavaScript 런타임(GraalJS) | Apache-2.0 |
| `shader-glsl` | 선택 애드온: glsl-transformer 로 팩 GLSL 셰이더를 검사·변환 | **AGPL-3.0** |
| `vscode` | VS Code 확장 | Apache-2.0 |
| `wiki` | GitHub 위키 원본: 영어 `wiki/X.md`, 한국어 `wiki/ko/X-ko.md` | — |
| `docs` | 설계 계획(`*-plan.md`)과 리뷰 기록(`code-issues.md`) | — |

`shader-glsl` 은 glsl-transformer 를 묶어서 AGPL-3.0 입니다. 그 코드를 Apache-2.0 모듈로 옮겨 오면 안 되고, 본체는 애드온 없이도 동작해야 합니다
(애드온은 `core` 의 `ShaderChecker` 찾기로만 닿습니다).

## 빌드

**JDK 25** 가 필요합니다. 나머지는 Gradle 이 받습니다. Node.js 는 VS Code 확장에만 필요합니다.

```
./gradlew build                          # 모든 모듈과 단위 테스트
./gradlew :fabric:runClient              # Fabric 개발 클라이언트
./gradlew :neoforge:runClient            # NeoForge 개발 클라이언트
./gradlew :script-graal:bundleJar        # 스크립트 애드온 jar(약 39MB)
./gradlew :shader-glsl:bundleJar         # 셰이더 애드온 jar
cd vscode && npm install && npm run package   # .vsix
```

## 테스트

바꾼 것에 맞는 것을 이 순서로 돌립니다.

| 대상 | 명령 | 언제 |
|---|---|---|
| core 단위 테스트 | `./gradlew :core:test` | `core` 를 바꿀 때마다 |
| 애드온 단위 테스트 | `./gradlew :script-graal:test` / `./gradlew :shader-glsl:test` | 그 애드온을 바꿀 때 |
| 클라이언트 GameTest 하나 | `./gradlew :fabric:runClientGameTest -PgameTests=Name` | 게임에서 보이는 것을 고치는 동안. `Name` 은 `fabric/src/gametest` 의 클래스 이름 일부, 여럿은 쉼표로 |
| 클라이언트 GameTest 전체 | `./gradlew :fabric:runClientGameTest` | 끝날 때 한 번(약 8분) |
| 전용 서버 스모크 | `./gradlew :fabric:runServerSmoke :neoforge:runServerSmoke` | 서버 동기화, 명령, 서버에서 읽히는 것을 바꿀 때 |
| VS Code 확장 | `cd vscode && npm test` | `vscode` 를 바꿀 때 |
| 위키 이미지 | `./gradlew :fabric:runClientGameTest -PgameTests=WikiShots` | 미리보기 그림이 있는 쪽의 보이는 UI 를 바꾼 뒤. `wiki/images/*.png` 를 다시 만든다(영어 UI, 고정 시드 월드). 전체 실행에서는 빠진다 |
| UIML 스키마 | `./gradlew :core:generateUimlSchema` | 태그·속성(`TagSpecs`)을 바꾼 뒤. 다시 만든 XSD 도 커밋 |

- 버그를 고치면, 할 수 있는 한 고치기 전에는 실패하는 테스트를 함께 넣습니다.
- GameTest 는 실제 창과 월드를 엽니다. 도는 동안 마우스·키보드를 건드리지 마세요.
- 여기에는 NeoForge GameTest 가 없습니다. 로더별 코드는 `:neoforge:runClient` 로도 직접 해 보고, 무엇을 확인했는지 PR 에 적어 주세요.

## 코드 스타일

- Java: 들여쓰기 4칸, 한 줄 160자 안팎, 여는 중괄호는 같은 줄. 고치는 파일의 꼴을 따릅니다.
- 주석과 Javadoc 은 **왜**를 씁니다. 무엇은 코드가 말합니다. 공개 API(`api`)에는 Javadoc 이 필요합니다.
- 플레이어에게 보이는 글은 언어 파일에, 언제나 `en_us.json` 과 `ko_kr.json` 둘 다. 내장 팩은 자기 `lang/` 폴더가 있습니다.
- 마인크래프트 26.x 는 난독화가 없어 리플렉션은 이름으로 해도 됩니다. 리플렉션 찾기가 실패하면 경고를 한 번 남기고 그 기능을 끕니다. 게임을 멈추게 하지 않습니다.
  새 마인크래프트 클래스·메서드를 쓰기 전에 빌드가 쓰는 게임 jar 에서 `javap` 로 시그니처를 확인합니다.
- `core` 에는 마인크래프트 클래스를 들이지 않습니다. 게임이 필요한 것은 `backend-mc26` 에 두고 `core`·`api` 의 인터페이스 뒤에 숨깁니다.
- 렌더 스레드 일은 렌더 스레드에서, 파일·네트워크 일은 작업 스레드에서 하고 결과는 작업으로 돌려보냅니다.
- 의존성은 먼저 이슈에서 이야기한 뒤 넣고, 라이선스가 들어갈 모듈과 맞아야 합니다.

## 문서

- 사용자에게 보이는 변경은 같은 커밋에서 위키를 **두 언어 모두**(`wiki/X.md`, `wiki/ko/X-ko.md`) 고칩니다.
- 큰 기능은 `docs/*-plan.md` 의 계획으로 시작합니다. 계획을 먼저 고치고 코드를 고칩니다.

## 커밋과 풀 리퀘스트

- `develop` 에서 브랜치를 따고(`feat/…`, `fix/…`, `docs/…`) `develop` 으로 PR 을 엽니다. `main` 은 릴리스만 받습니다.
- 커밋 제목: `feat(범위): …`, `fix(범위): …`, `docs(범위): …`, `test(범위): …`, `chore(범위): …`. 영어로, 명령형이나 짧은 설명으로 씁니다.
- PR 하나에 주제 하나. 무엇을 바꿨는지, 어떻게 테스트했는지(명령과 직접 확인한 것), 어느 로더에서 해 봤는지 적어 주세요.

## 문제 신고

[이슈](https://github.com/MaGyul/Better-UI-UX/issues)에 다음을 적어 주세요.

- 마인크래프트, 로더(Fabric·NeoForge), Better UI/UX 버전과 쓰는 애드온.
- 재현 순서. 문제가 보이는 가장 작은 팩이 있으면 좋습니다.
- 게임 폴더의 `logs/latest.log`(`[better-uiux]` 로 시작하는 줄이 중요합니다).
- 오류 화면이 떴다면 그 내용([오류 화면](https://github.com/MaGyul/Better-UI-UX/wiki/Error-Overlay-ko)이 파일·줄·코드 조각을 보이고, `/uiux errors` 가 최근 것을 보입니다).

[문제 해결](https://github.com/MaGyul/Better-UI-UX/wiki/Troubleshooting-ko) 문서에 답이 있을 수도 있습니다.

# GitHub Wiki 작성 계획

`docs/` 에 흩어진 사용자 문서를 GitHub Wiki(`MaGyul/Better-UI-UX.wiki`)로 옮겨, 처음 온 사람이 **설치 → 첫 화면 → 팩 배포**까지 따라갈 수 있게 한다.
`docs/` 는 개발 기록(`*-plan.md`, 노트)과 함께 남기고, 위키는 읽는 사람 기준으로 다시 묶는다.

## 현재 상태 (2026-11-18)

- 위키 저장소: 사용자가 첫 페이지를 만들어 생겼다(공개 저장소, 브랜치 `master`). 게시 때 그 `Home` 은 `wiki/Home.md` 로 덮어쓴다.
- 저장소 루트에 `README.md` 가 없다. `.github/` 도 없다(CI 없음).
- 사용자 문서 후보(약 3,000줄): `ui-packs`, `uiml-reference`, `widgets`, `uicss-reference`, `scripting`, `script-modules`, `hud-and-images`,
  `screen-replace`, `server-sync`, `editor`, `error-overlay`, `i18n`, `config`, `media-ffmpeg`, `vscode/README.md`, `schema/uiml.xsd`.
- 위키에 넣지 않을 것: `*-plan.md`, `editor-roadmap.md`, `render-backend-notes.md`, `진행해야될 노트.txt`, `필요 작업.txt` (내부 기록).
- 문서는 모두 한국어. NeoForge 는 런타임 검증이 덜 됐다(페이지에 표시 필요).

## 원칙

1. **원본은 저장소 안 `wiki/` 폴더**. 위키 웹 편집기로 직접 고치지 않는다. 코드와 같은 커밋에서 문서를 고칠 수 있고, 리뷰·되돌리기가 된다.
   `wiki/` → `Better-UI-UX.wiki.git` 으로 밀어 넣는 스크립트(나중에 GitHub Action)를 둔다.
2. **`docs/` 를 복사하지 않고 다시 쓴다**. 지금 문서는 기능별 "변경 기록 + 레퍼런스" 가 섞여 있다("최근 추가", "2차 추가 (8A~8F)", 검증 기록 등).
   위키는 "할 일 중심 안내(가이드)" 와 "찾아보는 표(레퍼런스)" 를 나눈다. 단계·계획 번호(M4.5, C1b …)는 빼다.
3. 내용이 겹치면 한 곳에만 적고 링크한다(예: 바인딩 문법은 UIML 레퍼런스에만, `widgets.md` 의 중복 부분은 링크로).
4. 예제는 **실제로 동작을 확인한 것만** 넣는다(데모 팩, GameTest 가 쓰는 문서에서 가져온다).
5. **영어가 기본, 한국어도 같이**. 모든 페이지가 영어판과 한국어판 두 벌이고, 맨 위에 서로 가는 언어 링크가 있다(아래 "언어와 파일 이름").
6. 위키에 옮겨 쓴 사용자 문서는 `docs/` 에서 **지운다**(W5). 계획·노트 문서는 남긴다.
7. 배포물은 우선 **GitHub Releases** 에서 받게 한다(Modrinth 는 나중에, 생기면 Installation 에 추가).

## 페이지 구조

### 언어와 파일 이름

GitHub 위키는 폴더가 있어도 페이지 이름이 평면(파일 이름 = 제목 = URL)이라 이름이 겹치면 안 된다.

- 영어(기본): `wiki/Page-Name.md` → `/wiki/Page-Name`
- 한국어: `wiki/ko/Page-Name-ko.md` → `/wiki/Page-Name-ko` (보이는 제목은 페이지 첫 줄 `# 한국어 제목`)
- 맨 위 한 줄: 영어판 `**English** · [한국어](Page-Name-ko)`, 한국어판 `[English](Page-Name) · **한국어**`.
- 사이드바: `wiki/_Sidebar.md`(영어), `wiki/ko/_Sidebar.md`(한국어). GitHub 이 폴더별 사이드바를 쓰는지는 W5 첫 게시 때 확인하고,
  안 되면 한 사이드바에 `English` / `한국어` 두 절로 합친다.
- 실제 원문 작성은 한국어 `docs/` 를 바탕으로 **영어판을 먼저** 쓰고 한국어판을 맞춘다. 두 판의 절 구성은 같게 둔다(앵커만 언어별).
- 게임 안 문구·키 이름은 그 언어의 실제 번역(`assets/better_uiux/lang/en_us.json`, `ko_kr.json`)과 맞춘다.

### 페이지 목록

| 묶음 | 페이지 (파일) | 내용 | 원본 |
|---|---|---|---|
| 시작 | `Home` | 무엇을 하는 모드인지, 스크린샷/GIF, 지원 버전(MC 26.3, Fabric/NeoForge, Java 25), 길 안내 | 새로 |
| | `Installation` | GitHub Releases 에서 jar 받기, 필요 모드(Fabric API, ModMenu 선택), 설정 파일 위치, FFmpeg 자동 받기 | `config`, `media-ffmpeg` |
| | `Quick-Start` | 10분 따라하기: 팩 폴더 만들기 → `manifest.json` → `.uiml` 하나 → 열기 → F8 에디터 → 핫리로드 | 새로 (`ui-packs`, `editor` 요약) |
| 가이드 | `UI-Packs` | 팩 구조, id, 두는 곳, 화면 열기, 팩 안 경로, 모드에서 팩 넣기 | `ui-packs` |
| | `Replacing-Vanilla-Screens` | 타이틀/일시정지 대체, `vanilla="..."`, 다른 모드 버튼, 컨테이너 화면 | `screen-replace` |
| | `HUD` | HUD, 데이터 소스, 바닐라 HUD 숨기기 | `hud-and-images` |
| | `Images-Video-Audio` | 외부 이미지, `<video>`/`<audio>`, 해독기 | `hud-and-images`, `media-ffmpeg` |
| | `Scripting` | 켜기, `<script>` 연결, DOM·이벤트·타이머, 저장소, `document.data`, 권한, 한계와 보안 | `scripting` (앞부분) |
| | `Translations` | 언어 파일, `{t:키}`, `i18n.t` | `i18n` |
| | `Server-Sync` | 서버가 화면·팩 배포, 값/버튼, 보안 규칙, 스크립트 동의, 권한 노드 | `server-sync` |
| 도구 | `In-Game-Editor` | F8 에디터, 패널, 속성 편집, 새 화면/저장, 코드 편집기, 외부 편집기 | `editor` |
| | `VS-Code-Extension` | 설치(Releases 의 .vsix), 팩 폴더 열기, 자동 완성·검사, 게임 연결(브리지) | `vscode/README.md` |
| | `Error-Overlay` | 오류 화면, 위치 정보, 개발 모드 | `error-overlay` |
| | `Configuration` | 설정 항목 표 | `config` |
| 레퍼런스 | `UIML-Reference` | 태그·속성·바인딩·식·필터·조립·지시자·검사·XSD | `uiml-reference`, `widgets` 일부 |
| | `Built-in-Tags` | 입력/레이아웃 태그별 속성 표, `<list>`, `<form>`, `<popover>`, `<shortcut>`, 내레이터 | `widgets` |
| | `UICSS-Reference` | 선택자, 속성 표(지원/미지원), 애니메이션, 중첩, 진단 | `uicss-reference` |
| | `Script-Modules` | `uiux:*` 모듈마다 함수 표와 권한 | `script-modules` |
| | `MC-Viewer` | 가상 월드(엔티티, 레드스톤, 유체, 조명) | `scripting` (뒷부분) |
| 모드 개발자 | `Java-API` | 모드에서 팩 넣기, 모듈 추가, 위젯/데이터 소스 등록, 서버 API | 각 문서의 "Java" 절 모음 |
| 기타 | `FAQ` / `Troubleshooting` | 자주 막히는 곳(스크립트가 안 돎 → 켜기, 팩이 안 보임 → manifest format) | 새로 |
| | `Known-Limitations` | 각 문서의 "알려진 한계 / 아직 없는 것" 모음, NeoForge 검증 상태 | 각 문서 |
| | `_Sidebar`, `_Footer` | 목차, "문서 원본은 저장소 `wiki/`, 고칠 곳 링크" | 새로 |

`scripting.md`(853줄)는 일반 스크립팅과 mc-viewer 를 나눈다. `widgets.md` 와 `uiml-reference.md` 는 "문법" 과 "태그 사전" 으로 다시 가른다.

## 단계

### W0. 준비
- [x] (사용자) Wiki 켜기, 첫 페이지 만들기 — 저장소 공개, 위키 브랜치 `master`.
- [x] `wiki/` 폴더와 페이지 뼈대(영어 23쪽 + `ko/` 23쪽, 제목·언어 링크·절 제목·`<!-- TODO -->`), 두 언어의 `_Sidebar.md`, `_Footer.md`.
- [ ] 링크 규칙: 위키 안 링크는 `[보일 글](Page-Name#절)`(한국어판은 `Page-Name-ko`), 코드 파일은 `https://github.com/MaGyul/Better-UI-UX/blob/main/...` 절대 링크.
  이미지는 `wiki/images/` 에 두고 두 언어판이 같이 쓴다(이미지 안 글자는 가능하면 없게).
- [x] GitHub Releases 확인: 아직 릴리스 없음 → Installation 은 Releases 페이지 링크만 두고, 첫 릴리스(jar + .vsix) 올리기는 사용자 일로 적는다.

### W1. 시작 페이지 (먼저 공개할 최소 묶음)
- [x] `Home`, `Installation`, `Quick-Start`, `UI-Packs`, `In-Game-Editor` — 영어·한국어 모두.
- [x] 저장소 루트 `README.md`(짧은 소개 + 위키 링크, 영어·한국어).
- [x] Quick-Start 예제 `.uiml` 을 `docs/schema/uiml.xsd` 로 검사(통과). 내장 동작 `close`, `[editor]`/`[scripting]`/`[screens]` 기본값은 코드(`UiActions`, `ConfigScreen.FIELDS`)와 대조.
- [ ] Quick-Start 를 실제 게임에서 따라 해 보고 스크린샷 찍기 → W5 게시 전에 몰아서(GameTest 스크린샷 또는 `runClient`).
- 옮기면서 찾은 원본 문서의 낡은 곳(위키에는 고친 내용으로 씀):
  `ui-packs.md` 의 `ui.t('키')` → 실제는 `i18n.t`; `editor.md` 의 "아직 없는 것"(해상도 미리보기, raw XML 보기, 스타일시트 규칙 편집)은 이미 있음;
  `editor.md` 에 없던 자동 저장·복구, View → 크기, 스타일 규칙·키프레임 편집, Pub 버튼은 `editor-roadmap.md`·`server-sync.md` 에서 가져옴.

### W2. 레퍼런스
- [x] `UIML-Reference`, `Built-in-Tags`, `UICSS-Reference`, `Script-Modules` — 영어·한국어.
- [x] 코드와 대조: 태그는 `TagSpecs`(전부 실림, 없는 태그 없음), CSS 는 `Stylesheet.KNOWN_PROPS` 202개(= `uiux-css.json`), 모듈은 `BuiltinModules`·각 `FUNCTIONS`·`access()`(15개 모듈, 권한 일치).
- [x] 예제 XML 24개 XSD 통과, 위키 링크·앵커 검사 통과.
- 원본 문서의 틀린 곳(위키에는 바로잡음): `class:low="hp < 6"` 은 XML 이 깨짐(`&lt;` 필요), 툴팁 `
` 은 실제 줄바꿈 문자(`&#10;`)만 됨,
  `uicss-reference.md` 의 `:has()`·`font-style: italic`·`font-family` "안 됨"은 낡음, 폼이 모으는 입력에 textarea/color-input/keybind 빠짐 등.
- 코드 쪽에서 찾은 문제는 [code-issues.md](code-issues.md) 로 옮김.

### W3. 나머지 가이드와 도구
- [x] `Scripting`, `MC-Viewer`, `HUD`, `Images-Video-Audio`, `Replacing-Vanilla-Screens`, `Translations`, `Server-Sync` — 영어·한국어.
- [x] `VS-Code-Extension`, `Error-Overlay`, `Configuration`(설정 키 전체: `UiConfig` 와 모든 읽는 곳에서 모음).
- [x] 예제 XML 52개 XSD 통과(위키 전체), 링크·앵커 통과, 영어/한국어 절 수 일치.
- 원본 문서의 틀린 곳(위키에는 바로잡음): `scripting.md` 의 `commands = "say"` 는 기본값이 아님(기본 `""` = 모두 거부),
  JVM 덮어쓰기는 키를 **소문자로**(`-Dbetteruiux.hotreload.enabled`, `UiConfig.get` 이 소문자로 찾음), 기본 `config.toml` 에 `[server]`·`[scripting.storage]`·스크립트 한도가 없어 손으로 넣어야 함,
  번역 찾는 순서(팩 현재 언어 → 팩 en_us → 게임 언어표 → 모드 파일 → 키)와 `packs = "*"` 는 문서에 없었음, "대부분 바로 적용"은 과장.
- 코드 쪽에서 찾은 문제는 [code-issues.md](code-issues.md) 로 옮김(위키 작성이 끝난 뒤 따로 수정).

### W4. 모드 개발자·기타
- [x] `Java-API`(의존 방법 — Maven 배포물 없음, `compileOnly(files(...))` —, 동작·문서·데이터 소스·위젯·스크립트 모듈·서버 API·번역·스레드).
- [x] `FAQ`, `Troubleshooting`, `Known-Limitations` — 다른 페이지와 [code-issues.md](code-issues.md) 의 사용자에게 보이는 항목을 지금 동작으로 정리(보안 구멍 1.1 은 싣지 않음).
- [x] 위키 전체: 예제 XML 58개 XSD 통과, 링크·앵커 통과, 영어/한국어 절 수 일치, `TODO` 없음(약 10,100줄).
- 찾은 것: **배포 jar 에 `api` 클래스가 없다**(code-issues 0.1, 릴리스 전에 고쳐야 함), Java API 의 틈(code-issues 5.5), 서버 화면·컨테이너 화면의 F8 안내(code-issues 5).

### W5. 검증, 게시, `docs/` 정리
- [ ] 링크 검사: 위키 안 링크·앵커(한국어 절 제목의 GitHub 앵커 규칙)·저장소 링크가 모두 열리는지 확인하는 스크립트.
- [ ] 예제 코드 블록의 `.uiml` 을 XSD/lint 로 검사.
- [ ] `wiki/` → 위키 저장소로 미는 스크립트(`scripts/publish-wiki.sh`: wiki 저장소 clone → `wiki/` 와 똑같이 맞추기(없는 페이지는 지움) → 커밋 → push). 덮어쓰기만 하면 `wiki/` 에서 지운 페이지가 위키에 남는다. 미는 것은 사용자 확인 후.
- [ ] 화면 대체 수정([screen-replace-plan.md](screen-replace-plan.md)): 컨테이너·메뉴 화면 대체가 모두 남으므로 `Replacing-Vanilla-Screens` 의 컨테이너 절도 남긴다. 위키는 지금 동작 그대로 쓰는 원칙이라, 그 문서 10절의 수정(핫리로드 문장, 크리에이티브 등)은 각 코드 수정과 함께 고친다. `Built-in-Tags` 의 `item-slot`·`item-grid`·`player-model` 은 새 절 "Inventory slots" 로 다시 쓰고(그 문서 8.12), 8절 1단계 코드가 들어가는 릴리스와 같이 게시한다(먼저 게시하면 지금 동작인 빈 틀과 어긋난다).
- [ ] 폴더별 사이드바 동작 확인(위 "언어와 파일 이름").
- [ ] (선택) `main` 에 `wiki/**` 변경이 들어오면 자동으로 미는 GitHub Action.
- [ ] `docs/` 정리: 위키로 옮긴 사용자 문서(`ui-packs.md`, `uiml-reference.md`, `widgets.md`, `uicss-reference.md`, `scripting.md`, `script-modules.md`,
  `hud-and-images.md`, `screen-replace.md`, `server-sync.md`, `editor.md`, `error-overlay.md`, `i18n.md`, `config.md`, `media-ffmpeg.md`) 삭제.
  지우기 전에 이 파일들을 가리키는 곳(코드 주석, 오류 화면·에디터의 도움말 링크, `vscode/README.md`, `*-plan.md`, 테스트)을 grep 으로 찾아
  위키 URL 로 바꾼다. `schema/uiml.xsd` 는 코드가 쓰므로 남긴다.

## 정해진 것 (2026-11-18)

1. 언어: 영어 기본 + 한국어 지원.
2. 위키로 옮긴 사용자 문서는 `docs/` 에서 지운다.
3. 스크린샷·GIF 는 페이지마다 알맞게 고른다.
4. 받는 곳은 GitHub Releases(Modrinth 는 나중에).
5. (2026-11-20) 화면 대체는 메뉴·컨테이너 모두 남기고 버그를 고친다([screen-replace-plan.md](screen-replace-plan.md)). 2026-11-19 에 정한 "컨테이너 화면 대체 제거" 는 뒤집었다. 그 문서의 정할 것(1절, 7-1 의 확장 방식, 8.14)은 같은 날 모두 추천안으로 정했다.
6. (2026-11-20) `<item-slot>`·`<item-grid>`·`<player-model>` 은 컨테이너 대체 화면과 일반 UI 에서 같이 쓰는 태그로 둔다(같은 문서 8절). 칸 번호는 메뉴 번호가 기본이고 `numbering="inventory"` 로 플레이어 인벤토리 번호를 쓴다(8.14).

## 진행 기록

- 2026-11-18: 계획 작성. 언어·docs 정리·배포처 결정 반영. W0 끝(뼈대 생성, 위키 저장소 확인). W1 끝(스크린샷만 W5 로 미룸). W2 끝. 2026-11-19: W3 끝. W4 끝, 코드 문제는 code-issues.md 로 분리. 코드 전체 2차 점검(code-issues 8절). 화면 대체 전체 제거를 정했다가 컨테이너 화면 대체만 없애기로 좁힘(범위와 메뉴 대체 보안 설계는 container-replace-removal.md). 2026-11-20: 막는 기준 `MenuAccess`, 대체 팩 스크립트 신뢰 규칙 C 결정(`MenuAccess` 막기는 같은 날 screen-replace-plan.md 1-3 으로 컨테이너가 아닌 화면만으로 좁힘). 컨테이너 태그를 일반 태그로 남기는 설계(그 문서 9절, 지금 screen-replace-plan.md 8절) — 고칠 위키 페이지가 늘어남(Built-in-Tags·HUD·Script-Modules·Known-Limitations·Scripting·In-Game-Editor). 같은 날 컨테이너 대체 제거를 뒤집어 남기고 버그를 고치기로 함: 계획 문서를 screen-replace-plan.md 로 바꾸고 컨테이너 대체 코드를 다시 점검(그 문서 2-6절). 그 문서의 정할 것을 모두 추천안으로 정함.

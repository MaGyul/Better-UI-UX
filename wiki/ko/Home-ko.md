[English](Home) · **한국어**

# Better UI/UX

![내장 slide_menu 팩이 대신한 일시정지 화면](images/Home-slide-menu.png)

Better UI/UX 는 마인크래프트 화면을 웹 페이지처럼 만드는 모드다. 배치는 마크업(`.uiml`), 모양은 CSS(`.uicss`), 동작은 JavaScript(`.uijs`)로 적는다.
화면은 **UI 팩**이라는 폴더로 묶고, 파일을 저장하면 바로 다시 읽히며, 게임 안에서 직접 고칠 수 있다.

## 무엇을 하는 모드인가

- **선언형 화면.** 가로/세로 묶음, 패널, 격자, 탭, 스크롤, 대화상자와 내장 위젯 30여 개(버튼, 글자 칸, 슬라이더, 아이템 칸, 영상, 3D 월드 보기 …)를
  XML 마크업으로 쓴다. [UIML 레퍼런스](UIML-Reference-ko), [내장 태그](Built-in-Tags-ko).
- **진짜 CSS.** 선택자, 변수, `:hover`, 전환, 키프레임 애니메이션, flex·grid 배치, 중첩. [UICSS 레퍼런스](UICSS-Reference-ko).
- **스크립트.** 브라우저와 같은 DOM(`document`, `addEventListener`, `setTimeout`, `localStorage`)과 `require('uiux:…')` 로 불러 쓰는 게임 모듈. 기본은 꺼짐. [스크립트](Scripting-ko).
- **핫리로드와 실시간 에디터.** 파일을 저장하면 열린 화면이 바로 바뀐다. **F8** 로 게임 안에서 요소를 끌고, 크기를 바꾸고, 모양을 고친다.
  고친 내용은 주석과 서식을 지킨 채 파일에 저장된다. [인게임 에디터](In-Game-Editor-ko).
- **바닐라 화면 대체.** 타이틀, 일시정지, 인벤토리 등을 내 화면으로 바꾼다. 다른 모드가 붙인 버튼은 사라지지 않는다. [바닐라 화면 대체](Replacing-Vanilla-Screens-ko).
- **HUD, 이미지, 영상, 소리.** [HUD](HUD-ko), [이미지·영상·소리](Images-Video-Audio-ko).
- **서버가 내려보내는 UI.** 서버가 화면과 팩을 플레이어에게 보내고 버튼 동작을 받는다. [서버 UI 동기화](Server-Sync-ko).
- **도구.** 세 파일 형식 모두에 자동 완성·검사를 주는 VS Code 확장, 오류 줄을 짚어 주는 오류 화면. [VS Code 확장](VS-Code-Extension-ko), [오류 화면](Error-Overlay-ko).

## 지원 버전

| | |
|---|---|
| Minecraft | 26.3 |
| Fabric | Loader 0.20.1 이상, Fabric API |
| NeoForge | 26.3.0.101 이상 |
| Java | 25 |

아직 초기 개발 단계(0.1.x)다. 주로 시험하는 곳은 Fabric 이고, NeoForge 는 같은 코드로 빌드·실행되지만 직접 확인한 범위가 좁다. [알려진 한계](Known-Limitations-ko).

## 어디서 시작할까

| 하고 싶은 일 | 읽을 곳 |
|---|---|
| 모드 설치 | [설치](Installation-ko) |
| 10분 안에 첫 화면 만들기 | [빠른 시작](Quick-Start-ko) |
| 팩, id, 파일 경로 이해 | [UI 팩](UI-Packs-ko) |
| 마우스로 화면 고치기 | [인게임 에디터](In-Game-Editor-ko) |
| 태그·속성·CSS 속성 찾아보기 | [UIML 레퍼런스](UIML-Reference-ko), [내장 태그](Built-in-Tags-ko), [UICSS 레퍼런스](UICSS-Reference-ko) |
| 내 모드에 화면 넣기 | [Java API](Java-API-ko) |
| 안 되는 것 고치기 | [문제 해결](Troubleshooting-ko), [자주 묻는 질문](FAQ-ko) |

Better UI/UX 는 [Apache License 2.0](https://github.com/MaGyul/Better-UI-UX/blob/main/LICENSE) 을 따른다.

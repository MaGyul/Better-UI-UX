[English](Home) · **한국어**

# Better UI/UX

![일시 정지 화면을 대체한 내장 슬라이드 메뉴 팩](images/Home-slide-menu.png)

Better UI/UX는 웹 페이지를 만들듯이 게임 화면을 만드는 Minecraft 모드입니다. 레이아웃은 마크업(`.uiml`), 모양은 CSS(`.uicss`), 동작은 JavaScript(`.uijs`)로 씁니다. 화면은 **UI 팩**이라는 폴더에 담기고, 파일을 저장하는 즉시 다시 불러오며, 게임 안에서 바로 편집할 수 있습니다.

## 할 수 있는 것

- **선언형 화면.** 행, 열, 패널, 그리드, 탭, 스크롤 영역, 대화 상자와 30개쯤 되는 내장 위젯(버튼, 텍스트 입력, 슬라이더, 아이템 슬롯, 영상, 3D 월드 뷰어 등)으로 화면을 XML 마크업으로 씁니다. [UIML 레퍼런스](UIML-Reference-ko)와 [내장 태그](Built-in-Tags-ko)를 보세요.
- **진짜 CSS.** 선택자, 변수, `:hover`, 트랜지션, 키프레임 애니메이션, flex·grid 레이아웃, 중첩을 쓸 수 있습니다. [UICSS 레퍼런스](UICSS-Reference-ko)를 보세요.
- **스크립트.** 브라우저와 같은 DOM(`document`, `addEventListener`, `setTimeout`, `localStorage`)과 `require('uiux:…')`로 불러오는 게임 모듈을 씁니다. 기본값은 꺼짐입니다. [스크립트](Scripting-ko)를 보세요.
- **핫 리로드와 실시간 편집기.** 파일을 저장하면 열린 화면이 바로 바뀝니다. **F8**을 누르면 게임 안에서 요소를 끌어 옮기고, 크기를 바꾸고, 스타일을 고칠 수 있으며, 바뀐 내용은 주석과 서식을 그대로 둔 채 파일에 다시 쓰입니다. [게임 내 편집기](In-Game-Editor-ko)를 보세요.
- **바닐라 화면 대체.** 타이틀 화면, 일시 정지 메뉴, 인벤토리 등을 직접 만든 UI로 바꿀 수 있고, 다른 모드가 붙인 버튼도 잃지 않습니다. [바닐라 화면 대체](Replacing-Vanilla-Screens-ko)를 보세요.
- **HUD, 이미지, 영상, 소리.** [HUD](HUD-ko)와 [이미지·영상·소리](Images-Video-Audio-ko)를 보세요.
- **서버가 주는 UI.** 서버가 플레이어에게 화면이나 팩 전체를 보내고 버튼 클릭에 반응할 수 있습니다. [서버 동기화](Server-Sync-ko)를 보세요.
- **개발 도구.** 세 가지 파일 모두에 자동 완성과 검사를 제공하는 VS Code 확장, 문제가 난 줄을 정확히 짚어 주는 오류 화면이 있습니다. [VS Code 확장](VS-Code-Extension-ko)과 [오류 화면](Error-Overlay-ko)을 보세요.

## 지원 버전

|||
|---|---|
| Minecraft | 26.3 |
| Fabric | Loader 0.20.1 이상, Fabric API |
| NeoForge | 26.3.0.101 이상 |
| Java | 25 |

이 모드는 아직 초기 개발 단계(0.1.x)입니다. 주로 Fabric에서 테스트했고, NeoForge도 같은 코드로 빌드되어 동작하지만 실제로 써 본 경험은 적습니다. [알려진 한계](Known-Limitations-ko)를 보세요.

## 어디서부터 볼까

| 하고 싶은 일 | 볼 문서 |
|---|---|
| 모드 설치 | [설치](Installation-ko) |
| 10분 만에 첫 화면 만들기 | [빠른 시작](Quick-Start-ko) |
| 팩, id, 파일 경로 이해하기 | [UI 팩](UI-Packs-ko) |
| 마우스로 화면 편집하기 | [게임 내 편집기](In-Game-Editor-ko) |
| 태그, 속성, CSS 속성 찾아보기 | [UIML 레퍼런스](UIML-Reference-ko), [내장 태그](Built-in-Tags-ko), [UICSS 레퍼런스](UICSS-Reference-ko) |
| 내 모드에 화면 넣어 배포하기 | [Java API](Java-API-ko) |
| 문제가 생겼을 때 | [문제 해결](Troubleshooting-ko), [자주 묻는 질문](FAQ-ko) |

Better UI/UX는 [Apache License 2.0](https://github.com/MaGyul/Better-UI-UX/blob/main/LICENSE)으로 배포됩니다.

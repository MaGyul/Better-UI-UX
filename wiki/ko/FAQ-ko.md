[English](FAQ) · **한국어**

# 자주 묻는 질문

짧게 답하고, 자세한 설명이 있는 페이지로 잇는다. 무언가 안 된다면 [문제 해결](Troubleshooting-ko)을 본다.

## 플레이어

**클라이언트 모드인가?**
그렇다. 화면, HUD, 바닐라 화면 대체, 에디터 모두 클라이언트에서 돈다. 서버는 플레이어에게 화면을 보내려 할 때만 모드가 필요하다
([설치 → 필요한 것](Installation-ko#필요한-것)).

**바닐라 서버나 모드가 없는 서버에서도 되나?**
된다. 내 팩, 바닐라 화면 대체, HUD 같은 로컬 기능은 어느 서버에서나 그대로 된다. 서버가 보내는 화면, 서버 값, 버튼 동작 같은 서버 기능만
양쪽 모두에 모드가 있어야 한다([서버 UI 동기화](Server-Sync-ko)).

**서버의 UI 를 보려면 모드가 있어야 하나?**
그렇다. 서버 화면은 클라이언트의 모드가 그린다. 모드가 없어도 접속은 되지만(서버가 `[server] requireMod = true` 가 아니라면) 그 화면은 보이지 않는다.

**서버가 내 게임에서 코드를 돌리거나 내 화면을 바꿀 수 있나?**
내가 정한 범위 안에서만 된다. 서버 화면의 스크립트는 접속할 때 뜨는 확인 창에서 그 서버의 스크립트를 허용해야만 돌고, 그때도 읽기 전용 모듈만 쓰고
명령은 못 돌린다([서버 UI 동기화 → 스크립트 동의](Server-Sync-ko#스크립트-동의)). `[server] allowOverride = true` 로 두지 않는 한 서버 파일이 내 파일을 이기지 못하고
([로컬 파일과 서버 파일](Server-Sync-ko#로컬-파일과-서버-파일)), 서버 팩은 바닐라 화면을 대체하거나 HUD 를 더할 수 없다.
https 미디어는 기본으로 핀이 걸린 주소만 받는다([https 로 받기](Images-Video-Audio-ko#https-로-받기)).

**어디서 받나? Modrinth 에 있나?**
지금은 [GitHub Releases](https://github.com/MaGyul/Better-UI-UX/releases) 에만 있다. 모드 jar, 선택인 스크립트 런타임, VS Code 확장이 들어 있다
([설치 → 받기](Installation-ko#받기)). Modrinth 는 나중에 올린다.

**어떤 마인크래프트 버전과 로더를 지원하나?**
Fabric 과 NeoForge 의 마인크래프트 26.3, Java 25 다([홈 → 지원 버전](Home-ko#지원-버전)). 가장 많이 시험한 쪽은 Fabric 이다([알려진 한계](Known-Limitations-ko)).

**FFmpeg 없이 재생되는 영상·소리 형식은?**
mp4/m4v/mov(H.264 + AAC), m4a, mp3, wav, ogg/oga/opus(Vorbis, Opus), flac 이다. webm, mkv, avi, ADTS `.aac` 는 FFmpeg 가 있어야 하고, 모드가 처음 실행할 때
알아서 받는다([형식](Images-Video-Audio-ko#형식), [해독기](Images-Video-Audio-ko#해독기)).

**모드가 무엇을 내려받나? 막을 수 있나?**
Maven Central 에서 버전과 SHA-256 이 고정된 FFmpeg 만 받는다. `[media] ffmpeg = "off"` 로 막으면 순수 Java 해독기를 쓴다
([설치 → FFmpeg](Installation-ko#영상소리용-ffmpeg)). 화면에 쓴 https 이미지·영상은 이와 별개로 `[media] remote` 가 정한다.

**라이선스는?**
Apache License 2.0 이다. FFmpeg(LGPL)는 jar 에 들어 있지 않고 실행할 때 고치지 않은 원본을 받는다([라이선스 고지](Images-Video-Audio-ko#라이선스-고지)).

## 팩 제작자

**팩은 어디에 두나?**
`mods/` 옆의 `<게임 폴더>/uiuxpacks/<폴더>/` 에 두고, 폴더마다 `"format": 1` 인 `manifest.json` 을 넣는다([UI 팩 → 팩을 두는 곳](UI-Packs-ko#팩을-두는-곳)).
첫 팩은 [빠른 시작](Quick-Start-ko)을 따라 만들면 된다.

**스크립트가 왜 안 도나?**
보통 셋 중 하나다([스크립트 → 켜기](Scripting-ko#켜기)).

- `[scripting] enabled` 가 `false`(기본값)다. 직접 연 화면과 HUD 에는 이 설정이 필요하다.
- 스크립트 런타임 `better-uiux-script-graal-<버전>.jar` 가 `mods/` 에 없다. 그러면 `<script>` 는 경고만 내고 무시된다.
- 서버가 연 화면에서 그 서버의 스크립트를 허용하지 않았다. 거기서는 `enabled` 와 상관없다.

자세한 것은 [문제 해결 → 스크립트가 안 돈다](Troubleshooting-ko#스크립트가-안-돈다).

**타이틀 화면(일시정지 메뉴, 인벤토리 …)을 바꿀 수 있나?**
된다. `[screens] enabled` 를 켜고, `[screens] packs` 에 팩을 적고, 그 팩 `manifest.json` 의 `replaces` 에 화면 id 와 파일을 짝짓는다.
내장 팩 `better_uiux:vanilla` 를 복사해 시작하는 것이 가장 쉽다([바닐라 화면 대체](Replacing-Vanilla-Screens-ko)).

**다른 모드가 그 화면에 붙인 버튼은 사라지나?**
아니다. 원래 화면이 보이지 않게 계속 돌고, 다른 모드의 버튼은 원래 자리나 `<mod-widgets>` 를 둔 곳에 그려진다
([다른 모드가 붙인 버튼](Replacing-Vanilla-Screens-ko#다른-모드가-붙인-버튼)). 마우스 입력만 받고 키보드 입력은 받지 않는다.

**다른 모드의 화면도 바꿀 수 있나?**
된다. 클래스 이름으로 `class:com.example.SomeScreen` 처럼 적는다. `/uiux screens` 가 지금 열린 화면의 id 를 알려 준다([화면 id](Replacing-Vanilla-Screens-ko#화면-id)).

**컨테이너 화면을 대체했는데 바닐라로 보인다. 왜 그런가?**
그 화면을 연 채로 `/uiux screens` 를 본다. 입력이나 슬롯을 스스로 처리하는 화면(마법 부여대, 석재 절단기, 베틀, 주민 거래, 제작기, 모루, 대부분의 모드 기계)은
일부러 바닐라로 둔다. 크리에이티브 인벤토리와 독서대도 그렇다. 말·노틸러스 인벤토리는 `class:` id 가 필요하다. 내장 인벤토리·상자·화로 문서는
바닐라처럼 보이게 만든 것이다(`vanilla-slots`). 복사해서 고친다([문제 해결](Troubleshooting-ko#바닐라-화면이-대체되지-않는다)).

**파일을 고치면 게임을 다시 켜야 하나?**
아니다. `[hotReload] enabled = true`(기본값)면 폴더 팩과 `config/better-uiux/ui/` 는 저장하는 대로 다시 읽는다. zip·jar 팩은 그렇지 않다
([UI 팩 → 편집과 핫리로드](UI-Packs-ko#편집과-핫리로드)). 팩을 새로 넣거나 뺐으면 `/uiux packs reload` 를 한다.

**VS Code 로 팩을 고칠 수 있나?**
된다. [VS Code 확장](VS-Code-Extension-ko)이 `.uiml`, `.uicss`, `.uijs`, `manifest.json` 을 검사·자동 완성하고, 실행 중인 게임에 붙어 오류와 콘솔을 보여 준다.

**내 모드에 팩을 넣어 배포할 수 있나?**
된다. `src/main/resources/uiux/<폴더>/` 에 넣고 `<modid>:<폴더>` 로 연다([UI 팩 → 모드에서 팩 넣기](UI-Packs-ko#모드에서-팩-넣기), [Java API](Java-API-ko)).

## 모드팩 제작자와 서버 관리자

**모드팩에서 에디터를 켜 둬도 되나?**
꺼 두는 것이 맞다. `[editor] enabled` 는 기본으로 `false` 이고, 꺼져 있으면 F8 은 안내만 보이며 에디터 코드는 아예 읽지 않는다([인게임 에디터](In-Game-Editor-ko#켜기)).
배포할 때는 `[hotReload] enabled` 도 끈다. `auto` 모드에서는 이것과 함께 오류 화면, VS Code 브리지, 타입 파일도 꺼진다.
플레이어 설정과 상관없이 고정하려면 JVM 인자에 `-Dbetteruiux.editor.enabled=false -Dbetteruiux.hotReload.enabled=false` 를 더한다(키를 소문자로 써도 된다)
([설정 → 모드팩용 값 고정](Configuration-ko#모드팩용-값-고정)).

**스크립트 런타임을 넣어야 하나?**
넣는 팩이 스크립트를 쓸 때만 넣는다. 약 37MB 이고 스크립트의 메모리 사용을 제한할 수 없으므로, 믿을 수 있는 팩에서만 스크립트를 켠다([설치 → 받기](Installation-ko#받기)).

**플레이어에게 화면을 보내려면?**
서버의 `config/better-uiux/server-ui/` 에 `.uiml` 파일이나 팩 폴더를 두고 `/serverui open <플레이어> <id>` 로 연다([서버 UI 동기화](Server-Sync-ko)).

**플레이어에게 모드 설치나 스크립트 허용을 강제할 수 있나?**
된다. `[server] requireMod` 와 `[server] scripts = "required"` 를 쓴다. 기본 `config.toml` 에는 `[server]` 섹션이 없으니 직접 적는다
([서버 UI 동기화 → 설정](Server-Sync-ko#설정)).

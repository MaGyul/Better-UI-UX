[English](FAQ) · **한국어**

# 자주 묻는 질문

짧은 답과 자세히 설명하는 쪽의 링크입니다. 무언가 안 되나요? [문제 해결](Troubleshooting-ko)을 보세요.

## 플레이어

**클라이언트 전용 모드인가요?**
네. 화면, HUD, 대체한 바닐라 화면, 편집기 모두 클라이언트에서 돕니다. 서버는 플레이어에게 화면을 보내고 싶을 때만 모드가 필요합니다
([설치 → 요구 사항](Installation-ko#요구-사항)).

**바닐라 서버나 모드가 없는 서버에서도 되나요?**
네. 로컬 기능(내 팩, 대체한 화면, HUD)은 어느 서버에서나 그대로 됩니다. 서버 기능, 즉 서버가 보내는 화면, 서버 값, 버튼
액션만 양쪽에 모드가 있어야 합니다([서버 동기화](Server-Sync-ko)).

**서버의 UI를 보려면 모드가 있어야 하나요?**
네. 서버 화면은 클라이언트 모드가 그립니다. 모드가 없어도 접속은 할 수 있지만(서버가 `[server] requireMod = true`로 정하지 않았다면) 화면이 보이지 않을 뿐입니다.

**서버가 내 게임에서 코드를 돌리거나 내 화면을 바꿀 수 있나요?**
내가 정한 한도 안에서만 됩니다. 서버 화면의 스크립트는 접속할 때 뜨는 확인 창에서 그 서버의 스크립트를 허용한 뒤에만 돌고, 그때도
읽기 전용 모듈만 쓰며 명령은 쓸 수 없습니다([서버 동기화 → 스크립트 동의](Server-Sync-ko#스크립트-동의)). `[server] allowOverride = true`로 정하지 않는 한
서버 파일은 내 파일을 절대 대신하지 않고([로컬 파일 또는 서버 파일](Server-Sync-ko#로컬-파일과-서버-파일)), 서버 팩은 바닐라 화면을 대체하거나 HUD를 추가할 수 없으며,
https 미디어는 기본적으로 고정(pin)해야 합니다([https에서 불러오기](Images-Video-Audio-ko#https에서-불러오기)).

**어디서 받나요? Modrinth에 있나요?**
지금은 [GitHub Releases](https://github.com/MaGyul/Better-UI-UX/releases)에만 있습니다: 모드 jar, 선택 사항인 스크립트 런타임, VS Code 확장
([설치 → 내려받기](Installation-ko#내려받기)). Modrinth는 나중에 올라갑니다.

**어떤 Minecraft 버전과 로더를 지원하나요?**
Fabric과 NeoForge의 Minecraft 26.3, Java 25입니다([홈 → 지원 버전](Home-ko#지원-버전)). Fabric이 가장 많이 시험되었습니다([알려진 한계](Known-Limitations-ko)).

**FFmpeg 없이 재생되는 영상과 소리 형식은?**
mp4/m4v/mov(H.264 + AAC), m4a, mp3, wav, ogg/oga/opus(Vorbis, Opus), flac입니다. webm, mkv, avi, ADTS `.aac`에는 FFmpeg가 필요하며, 모드가 처음 실행할 때
알아서 내려받습니다([형식](Images-Video-Audio-ko#형식), [디코더](Images-Video-Audio-ko#디코더)).

**모드가 무엇을 내려받나요? 막을 수 있나요?**
FFmpeg 하나뿐이며, Maven Central에서 정해진 버전과 SHA-256으로 받습니다. `[media] ffmpeg = "off"`로 막을 수 있고, 그러면 순수 Java 디코더를 씁니다
([설치 → FFmpeg](Installation-ko#영상과-소리를-위한-ffmpeg)). 화면 안의 https 이미지와 영상은 별개이며 `[media] remote`로 정합니다.

**라이선스는?**
Apache License 2.0입니다. FFmpeg(LGPL)는 jar에 들어 있지 않고, 실행할 때 수정 없이 내려받습니다([라이선스 고지](Images-Video-Audio-ko#라이선스-고지)).

## 팩 제작자

**팩은 어디에 두나요?**
`mods/` 옆의 `<game folder>/uiuxpacks/<folder>/`에 두고, 팩마다 `"format": 1`이 든 `manifest.json`이 있어야 합니다([UI 팩 → 팩을 두는 곳](UI-Packs-ko#팩을-두는-곳)).
[빠른 시작](Quick-Start-ko)에서 첫 팩을 함께 만들어 봅니다.

**스크립트가 왜 안 돌죠?**
보통 셋 중 하나입니다([스크립트 → 켜기](Scripting-ko#켜기)).

- `[scripting] enabled`가 `false`(기본값)입니다. 직접 여는 화면과 HUD에는 이 설정이 필요합니다.
- 스크립트 런타임 `better-uiux-script-graal-<version>.jar`가 `mods/`에 없습니다. 이때 `<script>`는 경고와 함께 무시됩니다.
- 서버가 연 화면인데 그 서버의 스크립트를 허용하지 않았습니다. 여기서는 `enabled`와 상관없습니다.

자세한 내용은 [문제 해결 → 스크립트가 안 돌 때](Troubleshooting-ko#스크립트가-돌지-않음)에 있습니다.

**타이틀 화면(이나 일시 정지 메뉴, 인벤토리 등)을 바꿀 수 있나요?**
네. `[screens] enabled`를 켜고, `[screens] packs`에 팩을 적고, 팩 `manifest.json`의 `replaces`로 화면 id와 파일을 짝지으세요.
내장 `better_uiux:vanilla` 팩을 복사하는 것이 가장 쉬운 출발점입니다([바닐라 화면 대체](Replacing-Vanilla-Screens-ko)).

**다른 모드가 그 화면에 넣은 버튼은 사라지나요?**
아니요. 원래 화면은 보이지 않게 계속 돌고, 다른 모드의 버튼은 원래 자리나 `<mod-widgets>`를 둔 곳에 그려집니다
([다른 모드가 추가한 버튼](Replacing-Vanilla-Screens-ko#다른-모드에서-추가하는-버튼)). 이 버튼들은 마우스 입력만 받고 키보드 입력은 받지 않습니다.

**다른 모드의 화면도 바꿀 수 있나요?**
네, 클래스 이름으로: `class:com.example.SomeScreen`. `/uiux screens`로 지금 열린 화면의 id를 볼 수 있습니다([화면 id](Replacing-Vanilla-Screens-ko#화면-id)).

**컨테이너 화면을 대체했는데 여전히 바닐라처럼 보여요. 왜죠?**
그 화면을 연 채로 `/uiux screens`를 실행해 보세요. 입력이나 슬롯을 스스로 처리하는 화면(마법 부여대, 석재 절단기, 베틀, 주민 거래, 제작기, 모루, 대부분의 모드 기계)은
일부러 바닐라로 둡니다. 크리에이티브 인벤토리와 독서대도 그렇습니다. 말과 앵무조개 인벤토리에는 `class:` id가 필요합니다. 내장 인벤토리, 상자,
화로 문서는 바닐라처럼 보이도록 만든 것이니(`vanilla-slots`) 복사해서 고치세요
([문제 해결](Troubleshooting-ko#대체한-바닐라-화면이-그대로임)).

**파일을 고친 뒤 게임을 다시 시작해야 하나요?**
아니요. `[hotReload] enabled = true`(기본값)인 동안 폴더 팩과 `config/better-uiux/ui/`는 저장할 때 핫 리로드됩니다. zip과 jar 팩은 안 됩니다
([UI 팩 → 편집과 핫 리로드](UI-Packs-ko#편집과-핫-리로드)). 새로 넣거나 뺀 팩은 `/uiux packs reload`가 필요합니다.

**VS Code에서 팩을 고칠 수 있나요?**
네. [VS Code 확장](VS-Code-Extension-ko)이 `.uiml`, `.uicss`, `.uijs`, `manifest.json`을 검사하고 자동 완성하며, 실행 중인 게임에 연결해 오류와 콘솔을 보여 줍니다.

**내 모드 안에 팩을 넣어 배포할 수 있나요?**
네. `src/main/resources/uiux/<folder>/`에 넣고 `<modid>:<folder>`로 여세요([UI 팩 → 모드에서 팩 배포하기](UI-Packs-ko#모드에-팩-넣어-배포하기), [Java API](Java-API-ko)).

## 모드팩 제작자와 서버 관리자

**모드팩에서 편집기를 켜 둬도 안전한가요?**
꺼 두세요. `[editor] enabled`의 기본값은 `false`이고, 꺼져 있는 동안 F8은 안내만 보여 주며 편집기 코드는 아예 불러오지 않습니다([게임 내 편집기](In-Game-Editor-ko#편집기-열기)).
배포할 때는 `[hotReload] enabled`도 끄세요. `auto` 모드에서는 이것을 끄면 오류 화면, VS Code 연결, 타입 파일도 함께 꺼집니다.
플레이어 설정과 상관없이 둘 다 강제하려면 JVM 인수에 `-Dbetteruiux.editor.enabled=false -Dbetteruiux.hotReload.enabled=false`를 넣으세요(소문자 키도 됨)
([설정 → 모드팩용 값 고정](Configuration-ko#모드팩에서-값-고정하기)).

**스크립트 런타임을 넣어야 하나요?**
배포하는 팩이 스크립트를 쓸 때만입니다. 약 37MB이고 스크립트의 메모리 사용량을 제한할 수 없으므로, 믿을 수 있는 팩에만 스크립트를 켜세요([설치 → 내려받기](Installation-ko#내려받기)).

**플레이어에게 화면을 보내려면?**
`.uiml` 파일이나 팩 폴더를 서버의 `config/better-uiux/server-ui/`에 넣고 `/serverui open <player> <id>`로 여세요([서버 동기화](Server-Sync-ko)).

**플레이어에게 모드 설치나 스크립트 허용을 요구할 수 있나요?**
네, `[server] requireMod`와 `[server] scripts = "required"`로 합니다. 기본 `config.toml`에는 `[server]` 섹션이 없으니 직접 추가하세요
([서버 동기화 → 설정](Server-Sync-ko#설정)).

[English](Images-Video-Audio) · **한국어**

# 이미지·영상·소리

![조작 막대가 있는 영상과 이미지](images/Images-Video-Audio-player.png)

문서에서 `<image>`로 직접 준비한 이미지를 보여 주고, `<video>`로 영상을, `<audio>`로 소리를 재생할 수 있습니다. 파일은 설정 폴더, [UI 팩](UI-Packs-ko), `https://` 주소에서 가져옵니다. 이 쪽에서는 형식, 제한, 동작을 설명합니다. 태그의 속성은 [내장 태그](Built-in-Tags-ko#미디어와-3d)에 있습니다.

## 이미지

```xml
<image src="file:demo.png"/>                        <!-- no size given: the image's own size -->
<image src="file:spin.gif" width="24" height="24"/>  <!-- GIFs animate by themselves -->
<image src="assets/img/logo.png"/>                  <!-- a file in the same UI pack -->
<image src="https://cdn.example.com/banner.png#sha256=5776cd87…"/>
```

`src`로 가리킬 수 있는 것:

| `src` | 파일 |
|---|---|
| `file:<name>` | `config/better-uiux/images/<name>`, 또는 같은 이름의 내장 이미지 |
| 상대 경로나 `/`로 시작하는 경로 | 문서가 든 팩 안의 파일([UI 팩 → 팩 안의 경로](UI-Packs-ko#팩-안의-경로)) |
| `https://…` | 내려받은 파일([아래](#https에서-불러오기)) |
| `namespace:path`, `sprite:…` | 외부 이미지가 아니라 게임 텍스처나 GUI 스프라이트([내장 태그](Built-in-Tags-ko#표시)) |

UICSS의 `url(...)`(`background-image` 등)에서도 같은 주소를 쓸 수 있습니다.

- `file:` 이름에는 문자, 숫자, `_`, `-`, `.`, 공백, `/`(하위 폴더)를 쓸 수 있고 최대 160자입니다. 폴더 밖으로 나가는 경로(`..`)는 거부됩니다.
- 형식: **png, jpg, bmp, gif**(움직이는 GIF 포함). WebP와 APNG는 지원하지 않습니다.
- 제한: 파일당 8 MB, 한 변 4096 px, GIF 프레임 256개, 전체 1,600만 픽셀(너비 × 높이 × 프레임 수). 제한을 넘는 이미지는 그리지 않고 로그에 이유를 남깁니다.
- 이미지는 백그라운드에서 디코딩합니다. 불러오는 동안 그 자리는 비어 있고, 다 되면 문서가 이미지 크기에 맞춰 다시 배치됩니다.
- 최대 32개(3,200만 픽셀·프레임)의 이미지를 메모리에 둡니다. 프레임이 끝날 때 가장 오래 안 쓴 것부터 닫지만 그 프레임에 그린 것은 닫지 않으므로,
  이보다 많이 보여 주는 화면도 열려 있는 동안은 모두 유지됩니다. 파일을 고치면(수정 시각이 바뀌면) 몇 초 안에 다시 읽습니다.

데모: `/uiux open images`.

### 플레이어 얼굴 (`head:`)

이미지 주소에 `head:self`(나)나 `head:<name>`(다른 플레이어)를 쓰세요. 예: `<icon src="head:self" size="18"/>`.
그 플레이어의 얼굴을 모자 레이어와 함께 그립니다(`head:self:nohat`은 모자를 뺍니다). 채팅의 머리(/fetchprofile)와 같은 방식으로 그리므로
`opacity`와 `tint`의 알파가 적용됩니다. 아이템 `player_head`로는 반투명하게 그릴 수 없습니다. 스킨은 게임이 백그라운드에서 가져오며,
그때까지는 기본 스킨이 보입니다. 이름은 마인크래프트 이름 규칙(문자, 숫자, `_`, 16자 이하)을 따라야 합니다.

## `<video>`와 `<audio>`

```xml
<video src="file:demo.mp4"/>                       <!-- own size; plays automatically, looped and muted -->
<video src="file:intro.webm" width="160" height="90" muted="false" loop="false" controls="" poster="file:intro.png"/>
<audio src="file:bgm.ogg" autoplay="" loop="" volume="0.5"/>   <!-- no controls: invisible, takes no space -->
<audio src="file:click.mp3" controls=""/>          <!-- a 160-wide control bar -->
```

`src`와 `poster`는 이미지와 똑같습니다. `file:<name>`(역시 `config/better-uiux/images/`), 팩 안에서 문서 기준 상대 경로, `https://`를 쓸 수 있습니다.
속성(`autoplay`, `loop`, `muted`, `volume`, `controls`, `poster`, `category`, `playbackrate`, `preservespitch`)은 [내장 태그](Built-in-Tags-ko#미디어와-3d)에 있습니다.

### 형식

| 종류 | 확장자 | FFmpeg 없이(순수 Java) |
|---|---|---|
| 영상 | `mp4` `m4v` `mov` | H.264 영상 + AAC 소리 |
| 영상 | `webm` `mkv` `avi` | 불가. FFmpeg 필요 |
| 소리 | `ogg` `oga` `opus` | Vorbis와 Opus |
| 소리 | `mp3` `m4a` `wav` `flac` | 가능 |
| 소리 | `aac` (ADTS) | 불가. FFmpeg 필요 |

FFmpeg이 있으면 거의 모든 것이 재생됩니다. H.264, HEVC, VP8, VP9, AV1, MPEG-4, Theora 영상과 AAC, MP3, Opus, Vorbis, FLAC, PCM 소리입니다.
FFmpeg을 어떻게 받는지, 없으면 어떻게 되는지는 [디코더](#디코더)를 보세요. 파일 종류는 확장자로 판단합니다.

### 재생

- 속성이 없는 `<video>`는 자동으로, 반복해서, 소리 없이 재생됩니다. `<audio>`는 HTML을 따르므로 `autoplay`를 적기 전에는 아무것도 하지 않습니다.
- 켜고 끄는 속성은 값이 없거나 `true`면 켜짐(`autoplay=""`), `false`, `0`, `off`, `no`면 꺼짐입니다.
- 소리 크기는 `volume`(0–1) × 마인크래프트의 `category` 음량 슬라이더입니다(기본값 `ui`. 그 밖에 `master`, `music`, `record`, `weather`, `block`,
  `hostile`, `neutral`, `player`, `ambient`, `voice`). 바닐라 음악과 UI 소리처럼 `ui`와 `music` 분류는 게임이 일시 정지되어도 계속 재생됩니다. 다른 분류는 게임이 소리를 멈추고, 요소의 영상과 시간도 함께 멈춥니다(재생 중으로 치므로 `pause` 이벤트는 없습니다). 멈춘 곳에서 이어서 재생됩니다. 음량과 음소거 변경은 일시 정지 중에도 바로 적용됩니다.
- **재생 속도**는 `playbackrate`입니다(기본값 `1`, 0.25–4로 제한). 영상은 그 속도를 따르고, 소리는 음높이를 유지합니다(동영상 사이트의 속도 설정처럼
  소리를 시간 늘이기로 처리합니다). `preservespitch="false"`면 테이프처럼 속도에 따라 음높이가 바뀌고, 0.5–2(마인크래프트 사운드 엔진의 범위)를 벗어나면
  영상은 계속 나오지만 소리는 나지 않습니다. 속도를 바꾸면 소리를 현재 위치에서 다시 시작하므로 잠깐 끊길 수 있습니다.
- **요소마다 따로 재생됩니다.** 같은 파일이라도 위치와 재생 상태를 각자 가집니다. `background-image: url(intro.webm)`처럼 다른 곳에 쓴 영상은
  `src`마다 하나를 함께 쓰며, 소리 없이 반복됩니다. 열 수 없으면(파일 없음, FFmpeg이 필요한 형식) 그려지는 동안 5초마다,
  그리고 FFmpeg이 준비되면 즉시 다시 시도합니다(https 영상은 간격을 늘려 가며 시도합니다. [https에서 불러오기](#https에서-불러오기) 참고).
  영상 디코딩이 계속 실패하면(예: 파일이 깨진 것으로 바뀜) 2초 뒤, 다시 4초 뒤에 재시도하고, 세 번 실패하면 파일이 바뀔 때까지 실패로 표시합니다.
- 화면을 닫거나, 문서를 바꾸거나(핫 리로드 포함), HUD를 바꾸면 그 문서의 재생이 바로 멈춥니다.
  `<audio>`는 보이지 않아도 재생됩니다. 1초 동안 그려지지 않은 영상은 디코딩을 멈췄다가 다시 그려질 때 그 위치부터 이어 갑니다. 문서 전체가 1.5초 동안 그려지지 않으면(예: F1로 숨긴 HUD) 재생을 정리하고, 다시 그려질 때 영상과 소리를 처음부터 시작합니다.
- 영상은 그려지는 크기로 디코딩하고(긴 변 기준 160, 240, 320, 480, 640, 최대 960 px 단계. 원본은 4096 px까지) 소리와 맞추며, 늦은 프레임은 건너뜁니다. 더 크게 그려지면 바로 큰 크기로 다시 열고, 작아지면 2초 뒤에 다시 엽니다.
  소리는 마인크래프트의 스트리밍 사운드 시스템으로 나갑니다.
- 제한: 동시에 소리 4개, 파일당 128 MB(https는 `<video>` 64 MB, `<audio>` 32 MB. 확장자가 아니라 태그 기준), 그리고 모든 화면과 HUD를 통틀어 동시에 디코딩하는 `<video>` 요소 수는 CPU 코어의 절반(3–8개) 또는 `[media] maxVideos`([설정](Configuration-ko))입니다. 재생 중인 영상이 먼저 자리를 얻고, 그다음은 가장 크게 그려진 영상입니다. 나머지는 빈 채로 두지 않고 첫 프레임(또는 마지막으로 보여 준 프레임)을 보여 주며, 소리는 계속 재생됩니다.
  끝까지 재생된 소리는 마인크래프트가 버퍼에 남은 마지막 부분을 다 재생한 뒤(늦어도 6초쯤, 일시 정지 중에도) 자리를 내놓고,
  자리를 기다리던 요소는 스스로 소리를 시작합니다.
  팩 파일과 내려받은 파일은 `config/better-uiux/cache/media/`에 풀어 둡니다(최대 512 MB, 오래된 것부터 지움).
- `width`/`height`가 없는 `<video poster>`는 영상 크기를 알기 전까지 0×0입니다(HTML은 포스터 크기를 씁니다). 크기를 지정해 주세요.

### 조작 막대

`controls`를 주면 ▶/❚❚ 버튼, 스피커 버튼, 시간(`0:12 / 1:30`, 좁으면 생략), 탐색 막대(끄는 동안 미리 보기, 놓으면 이동)가 생기고, `<video>`에는 전체 화면 버튼도 생깁니다.

- 스피커 버튼은 음소거를 켜고 끕니다. 마우스를 올리면 옆에 음량 슬라이더가 나타나고, 끌어서 `volume`을 정할 수 있습니다(0보다 크게 하면 음소거 해제). 스피커나 슬라이더 위에서 스크롤하면 음량이 0.1씩 바뀝니다.
- 전체 화면은 그 영상을 화면 가득(검은 배경, 비율 유지) 보여 주고 아래에 막대를 둡니다. 이때는 그 크기로 디코딩합니다. Esc, 버튼, `f`로 나갑니다. 이때 Esc는 화면을 닫지 않습니다. 요소에는 `fullscreenchange` 이벤트가 일어납니다.
- `<video>`에서 막대는 영상 아래쪽 위에 겹쳐 그립니다. 재생 중에는 마우스를 올렸거나, 포커스가 있거나, 끌고 있을 때만 보입니다. 영상을 클릭하면 재생/일시 정지합니다.
- 요소에 포커스가 있을 때의 키: Space/Enter/`k` 재생·일시 정지, ←/→ 5초 이동, ↑/↓ 음량, Home/End, `m` 음소거, `f` 전체 화면(영상).

### 스크립트

미디어 요소는 HTML `HTMLMediaElement`를 따릅니다. `el.play()`, `el.pause()`, `el.currentTime`, `el.duration`, `el.paused`와 이벤트
`loadedmetadata`, `canplay`, `play`, `pause`, `seeked`, `timeupdate`, `volumechange`, `ratechange`, `ended`, `error`, 그리고 `el.playbackRate`와 `el.preservesPitch`가 있습니다. [스크립트](Scripting-ko)를 보세요.

데모: `/uiux open video`.

## https에서 불러오기

큰 파일은 팩이나 서버 번들에 넣기보다 웹 주소에서 받는 편이 낫습니다.

```xml
<image src="https://cdn.example.com/banner.png#sha256=5776cd87…(64 hex digits)"/>
<video src="https://cdn.example.com/intro.mp4#sha256=…"/>
<audio src="https://cdn.example.com/theme.ogg#sha256=…" autoplay="" loop=""/>
```

`#sha256=` **고정값(pin)**은 어떤 파일이어야 하는지 정확히 못 박습니다. 다른 파일이 오면 버립니다. 무엇을 허용할지는 `config.toml`에서 정합니다.

```toml
[media]
remote = "pinned"   # pinned (default): only pinned addresses | on: unpinned too | off: no downloads
```

기본값은 고정값 없는 주소를 거부하므로, 서버가 보낸 화면이라도 게임이 아무 사이트에나 접속하거나 나중에 내용이 바뀌는 일이 없습니다.
설정은 바로 적용됩니다.

- `https`, 443 포트, 호스트 이름만 허용합니다. IP 주소, `localhost`, `.local`, `.lan`, `.internal`, `user@` 부분은 안 됩니다. 주소는 최대 512자입니다.
- 이름이 사설, 루프백, 링크 로컬 주소로 풀리면 다운로드를 거부합니다. 리디렉션은 모드가 직접 따라가며(최대 3번) 단계마다 같은 검사를 합니다.
- 응답의 형식은 이미지면 이미지 타입, 미디어면 `video/*`, `audio/*`, `application/ogg`여야 합니다(실제 형식은 디코더가 확인합니다).
  크기 제한: 이미지 8 MB, 영상 64 MB, 소리 32 MB. 제한 시간 15초.
- 다운로드는 백그라운드에서 하고 `config/better-uiux/remote-cache/`에 저장합니다(합계 256 MB, 오래된 것부터 지움). 고정값이 있는 파일은 읽을 때마다 다시 확인하고, 고정값 없는 파일(`remote = "on"`)은 24시간 뒤에 다시 받습니다.
- 실패한 다운로드를 바로 반복하지는 않습니다. 화면에 남아 있는 동안 실패한 https 이미지는 30초 뒤에(또는 `[media] remote`가 바뀌면 즉시) 다시 받습니다.
  이미지나 배경으로 쓴 https 영상(`<image src="….mp4">`, `background-image: url(….webm)`)이 실패하면 30초 뒤, 그다음 1, 2, 4…분 간격으로 최대 10분마다 다시 시도합니다. `<video>` 요소는 해당하지 않습니다.

https 미디어를 쓰는 화면을 서버에서 보낸다면 [서버 동기화](Server-Sync-ko)를 보세요.

## 디코더

`<video>`와 `<audio>`는 두 종류의 디코더를 씁니다.

1. **FFmpeg**(bytedeco 빌드): 거의 모든 형식을 재생합니다. 운영체제마다 다르고 20–30 MB쯤 되는 네이티브 라이브러리라서 **모드 jar에 들어 있지 않고**, 처음 실행할 때 내려받습니다.
2. **순수 Java 디코더**: 모드 jar 안에 있으며, FFmpeg이 없을 때(아직 받는 중, 오프라인, 꺼 둠, 지원하지 않는 OS) 씁니다. mp4/m4v/mov(H.264 + AAC), m4a, mp3, wav, ogg/oga/opus(Vorbis, Opus), flac을 재생합니다. webm, mkv, avi, ADTS aac는 FFmpeg이 필요합니다.

### 다운로드와 업데이트

```toml
[media]
ffmpeg = "auto"   # auto (default): download in the background at game start | off: never download, pure Java only
```

이 설정은 재시작해야 적용됩니다.

- **출처**: Maven Central(`https://repo1.maven.org`)만 씁니다. 버전, 주소, 크기, SHA-256 해시는 모드 안에 고정되어 있어
  외부 목록으로 바꿀 수 없습니다. 해시나 크기가 틀린 파일은 버리고, 리디렉션은 따르지 않습니다.
- **위치**: `config/better-uiux/natives/ffmpeg-<version>-<platform>/`와 `installed.properties`. 네이티브 라이브러리만 풀고 실행 파일은 없습니다.
  `~/.javacpp`나 시스템 폴더에는 아무것도 쓰지 않습니다.
- **플랫폼**: `windows-x86_64`, `linux-x86_64`, `linux-arm64`, `macosx-x86_64`, `macosx-arm64`. 그 밖의 플랫폼은 순수 Java 디코더를 씁니다.
- **업데이트**: 모드 업데이트가 새 FFmpeg 버전을 지정하면 다음 실행 때 내려받고 예전 `ffmpeg-*` 폴더를 지웁니다
  (Windows에서는 사용 중인 DLL을 그다음 실행 때 지웁니다).
- **받는 중이거나 실패했을 때**: 순수 Java 디코더로 재생합니다. FFmpeg으로만 재생할 수 있는 파일은 `poster`(있으면)를 보여 주다가
  FFmpeg이 준비되면 다시 엽니다.
- **오프라인이거나 멈췄을 때**: 1분 뒤, 그다음 2분… 최대 30분 간격으로 재시도합니다. 30초 동안 데이터가 오지 않으면 실패로 봅니다. 전에 받아 둔 버전은 오프라인에서도 계속 동작합니다.
- **이 시스템에서 로드되지 않을 때**: 그 세션에서는 다시 시도하지 않으며, 로그에 `- using the pure-Java decoders`로 끝나는 줄이 남습니다.
- **지우기**: 게임을 끈 상태에서 `config/better-uiux/natives/`를 지우면 다음 실행 때 다시 받습니다(`ffmpeg = "off"`가 아니라면).

### 보안

- FFmpeg은 로컬 파일만 엽니다(`protocol_whitelist=file`: 네트워크나 다른 프로토콜 불가). https 파일은 모드가 먼저 내려받아 검사(고정값, 크기, 형식)한 뒤 캐시에 쓰고 엽니다.
- 허용하는 컨테이너는 `mov, mp4, m4a, matroska, webm, avi, ogg, mp3, wav, flac, aac`뿐입니다. 예를 들어 이름만 `.mp4`로 바꾼 이미지는 거부됩니다. 영상마다 디코딩 스레드는 2개이고, 크기와 길이에 제한이 있습니다.
- JDK가 `System.load`에 대해 "restricted method" 경고를 낼 수 있습니다. 경고일 뿐입니다. 앞으로의 JDK에서는 실행 인수 `--enable-native-access=ALL-UNNAMED`가 필요할 수 있습니다.

### 라이선스 고지

Better UI/UX는 Apache License 2.0으로 배포됩니다. 영상과 소리 디코딩에는 다음 라이브러리를 씁니다.

| 라이브러리 | 버전 | 라이선스 | 배포 방식 |
|---|---|---|---|
| FFmpeg (bytedeco `ffmpeg` natives, LGPL build — not `-gpl`) | 8.1.2-1.5.14 | LGPL 2.1 or later | 모드 jar에 없음. 실행 중에 Maven Central에서 수정 없이 내려받음 |
| bytedeco JavaCPP / JavaCV / FFmpeg Java bindings | 1.5.14 | Apache 2.0, or GPLv2 with Classpath Exception | 모드 jar에 포함 |
| JCodec | 0.2.5 | BSD 2-Clause (FreeBSD) | 모드 jar에 포함 |
| JOrbis / JOgg (`org.jcraft:jorbis`) | 0.0.17 | LGPL 2 or later | 모드 jar에 포함 |
| jFLAC (`org.jflac:jflac-codec`) | 1.5.2 | LGPL 2.1 | 모드 jar에 포함 |
| Concentus (`io.github.jaredmdobson:concentus`) | 1.0.2 | BSD 3-Clause | 모드 jar에 포함 |
| JAAD fork (`com.tianscar.javasound:jaad`) | 0.9.4 | Apache 2.0 | 모드 jar에 포함, `dev.magyul.betteruiux.shaded.jaad`(`shaded-jaad`)로 패키지 이동 |

LGPL 라이브러리(FFmpeg, JOrbis, jFLAC)에 대하여:

- FFmpeg 네이티브는 수정하지 않은 bytedeco 릴리스이며, 별도 파일로 내려받아 동적으로 로드합니다. 다른 빌드를 쓰려면 `config/better-uiux/natives/ffmpeg-<version>-<platform>/`의 같은 이름 라이브러리를 바꾸고, `installed.properties`의 `files`(이름=바이트 크기)를 새 파일에 맞게 고치세요. 맞지 않으면 원래 파일을 다시 내려받습니다. 소스: <https://ffmpeg.org>, 빌드 스크립트: <https://github.com/bytedeco/javacpp-presets/tree/master/ffmpeg>.
- JOrbis와 jFLAC는 수정하지 않은 원본 클래스입니다. Fabric 빌드는 원본 jar를 그대로(`META-INF/jars`) 중첩하므로 바꿔 끼울 수 있습니다. NeoForge 빌드는 클래스를 모드 jar에 합칩니다. 다른 버전을 쓰려면 모드 jar 안의 `com/jcraft/`와 `org/jflac/`를 바꾸거나, 이 저장소의 `neoforge/build.gradle.kts`에서 의존성 버전을 바꿔 다시 빌드하세요(빌드 소스는 모두 공개되어 있습니다).
- 라이선스 전문은 각 프로젝트에 있습니다: JOrbis <http://www.jcraft.com/jorbis/>, jFLAC <https://github.com/nguillaumin/jflac>, Concentus <https://github.com/jaredmdobson/concentus>(원본 <https://github.com/lostromb/concentus>), JCodec <https://github.com/jcodec/jcodec>, JAAD fork <https://github.com/Tianscar/jaadec>, bytedeco <https://github.com/bytedeco>.

### 데모 미디어

`better_uiux:api_demo` 팩에는 영상·소리 쪽에서 쓰는 미디어 파일이 들어 있습니다.

- **"Aurea Carmina"**, Kevin MacLeod 작(<https://incompetech.com>), Creative Commons Attribution 4.0 라이선스. 수정하지 않은 파일이 `Aurea-Carmina.mp3`입니다.
- **`av-sync-test.mp4`**와 **`av-sync-test.webm`**: 이 모드를 위해 FFmpeg으로 만든 영상·소리 동기화 시험 파일입니다(저장소의 `art/media/make_sync_test.py` 참고). 움직이는 사각형이 가운데 선을 지날 때마다 화면이 번쩍이고 동시에 삐 소리가 납니다. 모드와 같은 라이선스를 따릅니다.

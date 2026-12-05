[English](Images-Video-Audio) · **한국어**

# 이미지·영상·소리

![컨트롤이 있는 영상과 이미지](images/Images-Video-Audio-player.png)

문서는 `<image>` 로 내 그림을 보여 주고, `<video>` 로 영상을, `<audio>` 로 소리를 재생한다. 파일은 설정 폴더, [UI 팩](UI-Packs-ko),
`https://` 주소에서 가져온다. 이 문서는 형식·상한·동작을 다룬다. 태그의 속성 목록은 [내장 태그](Built-in-Tags-ko#미디어와-3d)에 있다.

## 이미지

```xml
<image src="file:demo.png"/>                        <!-- 크기를 안 정하면 이미지 원래 크기 -->
<image src="file:spin.gif" width="24" height="24"/>  <!-- GIF 는 저절로 움직인다 -->
<image src="assets/img/logo.png"/>                  <!-- 같은 UI 팩 안의 파일 -->
<image src="https://cdn.example.com/banner.png#sha256=5776cd87…"/>
```

`src` 가 가리킬 수 있는 곳:

| `src` | 파일 |
|---|---|
| `file:<이름>` | `config/better-uiux/images/<이름>`, 없으면 같은 이름의 기본 제공 이미지 |
| 상대 경로나 `/` 경로 | 문서가 든 팩의 파일([UI 팩 → 팩 안의 경로](UI-Packs-ko#팩-안-경로)) |
| `https://…` | 내려받는다([아래](#https-로-받기)) |
| `namespace:path`, `sprite:…` | 외부 이미지가 아니라 게임 텍스처나 GUI 스프라이트([내장 태그](Built-in-Tags-ko#표시)) |

UICSS 의 `url(...)`(`background-image` 등)에도 같은 주소를 쓴다.

- `file:` 이름에는 영문, 숫자, `_`, `-`, `.`, 공백, `/`(하위 폴더)만 쓸 수 있고 160자까지다. 폴더 밖으로 나가는 경로(`..`)는 거부한다.
- 형식: **png, jpg, bmp, gif**(움직이는 GIF 포함). WebP 와 APNG 는 지원하지 않는다.
- 상한: 파일 8MB, 한 변 4096px, GIF 프레임 256개, 전체 1600만 픽셀(가로×세로×프레임). 상한을 넘은 이미지는 그리지 않고 로그에 까닭을 남긴다.
- 해독은 백그라운드에서 한다. 불러오는 동안은 그 자리가 비어 있다가, 준비되면 문서가 이미지 크기에 맞게 다시 배치된다.
- 이미지는 32개(3200만 픽셀-프레임)까지 올려 두고, 넘으면 프레임 끝에 오래 안 쓴 것부터 닫는다. 그 프레임에 그린 것은 닫지 않으므로 더 많이 그리는 화면은 열려 있는 동안 모두 둔다.
  파일을 고치면(수정 시각이 바뀌면) 2초쯤 안에 다시 불러온다.

데모: `/uiux open images`.

### 플레이어 얼굴 (`head:`)

이미지 주소에 `head:self`(자기) 또는 `head:<이름>`(다른 플레이어)을 쓴다. 예: `<icon src="head:self" size="18"/>`.
그 플레이어의 얼굴을 모자 층과 함께 그린다(`head:self:nohat` 이면 뺀다). 채팅의 머리(/fetchprofile)와 같은 방식으로 그려서
`opacity` 와 `tint` 의 알파가 먹는다. 아이템 `player_head` 는 반투명으로 그릴 수 없다. 스킨은 게임이 뒤에서 받아 오고, 그 전에는 기본 스킨이 보인다.
이름은 마인크래프트 이름(영문·숫자·`_`, 16자까지)만 받는다.

## <video> 와 <audio>

```xml
<video src="file:demo.mp4"/>                       <!-- 원래 크기. 자동·반복 재생, 음소거 -->
<video src="file:intro.webm" width="160" height="90" muted="false" loop="false" controls="" poster="file:intro.png"/>
<audio src="file:bgm.ogg" autoplay="" loop="" volume="0.5"/>   <!-- controls 가 없으면 보이지 않고 자리도 차지하지 않는다 -->
<audio src="file:click.mp3" controls=""/>          <!-- 가로 160 의 컨트롤 바 -->
```

`src` 와 `poster` 는 이미지와 같다: `file:<이름>`(이것도 `config/better-uiux/images/`), 문서 기준 팩 경로, `https://`.
속성(`autoplay`, `loop`, `muted`, `volume`, `controls`, `poster`, `category`, `playbackrate`, `preservespitch`) 목록은 [내장 태그](Built-in-Tags-ko#미디어와-3d)에 있다.

### 형식

| 종류 | 확장자 | FFmpeg 없이(순수 Java) |
|---|---|---|
| 영상 | `mp4` `m4v` `mov` | H.264 영상 + AAC 소리 |
| 영상 | `webm` `mkv` `avi` | 안 됨 — FFmpeg 필요 |
| 소리 | `ogg` `oga` `opus` | Vorbis, Opus |
| 소리 | `mp3` `m4a` `wav` `flac` | 됨 |
| 소리 | `aac`(ADTS) | 안 됨 — FFmpeg 필요 |

FFmpeg 가 있으면 거의 모든 것이 재생된다: 영상 H.264, HEVC, VP8, VP9, AV1, MPEG-4, Theora, 소리 AAC, MP3, Opus, Vorbis, FLAC, PCM.
FFmpeg 를 어떻게 받고 없으면 어떻게 되는지는 [해독기](#해독기)를 본다. 파일 종류는 확장자로 정한다.

### 재생

- 속성이 없는 `<video>` 는 자동·반복 재생하고 음소거한다. `<audio>` 는 HTML 처럼 `autoplay` 를 써야 재생된다.
- 켜고 끄는 속성은 값 없이 쓰거나(`autoplay=""`) `true` 면 켬, `false`, `0`, `off`, `no` 면 끔이다.
- 소리 크기는 `volume`(0~1) × 그 `category` 의 MC 볼륨 슬라이더다(기본 `ui`. 그 밖에 `master`, `music`, `record`, `weather`, `block`,
  `hostile`, `neutral`, `player`, `ambient`, `voice`). 바닐라 음악·UI 소리처럼 `ui`·`music` 분류는 게임을 일시정지해도 계속 난다. 다른 분류는 게임이 소리를 멈추고, 그 요소의 영상과 시간도 함께 멈춘다(재생 중으로 남아 `pause` 이벤트는 없다). 다시 움직이면 멈춘 곳부터 잇는다. 볼륨·음소거 변경은 게임이 멈춘 동안에도 바로 적용된다.
- **배속**은 `playbackrate`(기본 `1`, 0.25~4 로 자른다)다. 영상은 그 빠르기를 따르고, 소리는 음높이를 그대로 둔 채 빨라지거나 느려진다(영상 사이트의 배속처럼
  소리를 늘이거나 줄인다). `preservespitch="false"` 면 테이프처럼 음높이도 함께 바뀌고, 0.5~2 밖에서는(마인크래프트 소리 엔진의 범위) 영상만 재생하고
  소리는 내지 않는다. 배속을 바꾸면 소리를 지금 위치에서 다시 시작하므로 잠깐 끊길 수 있다.
- 같은 파일이라도 **요소마다 따로** 재생한다. 위치와 재생 여부가 요소마다 다르다. `background-image: url(intro.webm)` 처럼 요소가 아닌 곳의
  영상은 `src` 끼리 공유하고 소리 없이 반복한다. 열지 못하면(파일 없음, FFmpeg 가 필요한 형식) 그리는 동안 5초마다, 그리고 FFmpeg 가 준비되면
  바로 다시 연다(https 영상은 간격을 늘려 간다. [https 로 받기](#https-로-받기) 참고).
  영상 해독이 계속 실패하면(파일이 망가진 것으로 바뀜 등) 2초, 4초 뒤 다시 열고, 세 번 실패하면 파일이 바뀔 때까지 실패로 보인다.
- 화면을 닫거나, 문서를 바꾸거나(핫리로드 포함), HUD 를 바꾸면 그 문서의 재생은 바로 멈춘다. `<audio>` 는 보이지 않아도 재생된다.
  1초 넘게 그려지지 않은 영상은 해독을 쉬었다가, 다시 그려지면 지금 위치에서 잇는다. 문서 전체가 1.5초 넘게 그려지지 않으면(F1 로 숨긴 HUD 등) 그 문서의 재생을 정리하고, 다시 그려지면 영상과 소리를 처음부터 다시 재생한다.
- 영상은 그려지는 크기로 해독하고(긴 변 160·240·320·480·640, 최대 960px 단계. 원본은 4096px 까지) 소리에 맞춰 보여 주며, 늦은 프레임은 건너뛴다. 더 크게 그리면 바로, 작게 그리면 2초 뒤 그 크기로 다시 연다. 소리는 MC 의 스트리밍 소리로 낸다.
- 상한: 동시에 나는 소리 4개, 파일 128MB(https 는 `<video>` 64MB, `<audio>` 32MB. 확장자가 아니라 태그를 따른다), 그리고 모든 화면·HUD 를 합쳐 동시에 해독하는 `<video>` 수: CPU 코어 수의 절반(3~8) 또는 `[media] maxVideos`([설정](Configuration-ko)). 재생 중인 영상, 그다음 크게 그린 영상이 먼저 자리를 받고, 나머지는 빈칸 대신 첫 프레임(또는 마지막으로 보인 그림)을 보여 준다. 소리는 계속 난다.
  끝까지 재생한 소리는 마인크래프트가 미리 채워 둔 마지막 부분까지 들려준 뒤(늦어도 약 6초 뒤, 게임이 멈춘 동안에도) 자리를 돌려주고,
  자리를 기다리던 요소는 스스로 소리를 낸다.
  팩 파일과 내려받은 파일은 `config/better-uiux/cache/media/` 에 풀어 둔다(512MB 까지, 오래된 것부터 지운다).
- `width`/`height` 가 없는 `<video poster>` 는 영상 크기를 알 때까지 0×0 이다(HTML 은 poster 크기). 크기를 정해 두자.

### 컨트롤 바

`controls` 를 쓰면 ▶/❚❚, 스피커 버튼, 시간 `0:12 / 1:30`(좁으면 생략), 진행 바(끌면 미리보기, 놓으면 이동), `<video>` 는 전체 화면 버튼이 생긴다.

- 스피커는 음소거를 켜고 끈다. 마우스를 올리면 옆에 볼륨 게이지가 펼쳐지고, 끌어서 `volume` 을 바꾼다(0 보다 크게 올리면 음소거가 풀린다). 스피커·게이지 위에서 휠을 굴리면 0.1 단위.
- 전체 화면은 그 영상을 화면 전체(검은 바탕, 비율 유지)에 그리고 막대를 아래에 둔다. 그 크기로 해독한다. Esc·버튼·`f` 로 돌아오고, 이때 Esc 는 화면을 닫지 않는다. 요소에 `fullscreenchange` 이벤트가 간다.
- `<video>` 는 영상 아래쪽에 겹쳐 그린다. 재생 중에는 마우스를 올렸을 때, 포커스, 끄는 중에만 보인다. 영상을 누르면 재생/멈춤.
- 포커스가 있을 때 키: Space/Enter/`k` 재생·멈춤, ←/→ 5초, ↑/↓ 볼륨, Home/End, `m` 음소거, `f` 전체 화면(영상).

### 스크립트

미디어 요소는 HTML 의 `HTMLMediaElement` 를 따른다: `el.play()`, `el.pause()`, `el.currentTime`, `el.duration`, `el.paused` 와 이벤트
`loadedmetadata`, `canplay`, `play`, `pause`, `seeked`, `timeupdate`, `volumechange`, `ratechange`, `ended`, `error`, 그리고 `el.playbackRate`, `el.preservesPitch`. [스크립트](Scripting-ko) 참고.

데모: `/uiux open video`.

## https 로 받기

큰 파일은 팩이나 서버 번들에 싣기보다 웹 주소로 주는 편이 낫다.

```xml
<image src="https://cdn.example.com/banner.png#sha256=5776cd87…(16진수 64자리)"/>
<video src="https://cdn.example.com/intro.mp4#sha256=…"/>
<audio src="https://cdn.example.com/theme.ogg#sha256=…" autoplay="" loop=""/>
```

`#sha256=` **핀**은 어떤 파일이어야 하는지 정확히 정한다. 다른 내용이 오면 버린다. 무엇을 허용할지는 `config.toml` 에서 정한다.

```toml
[media]
remote = "pinned"   # pinned(기본): 핀이 있는 주소만 | on: 핀 없는 주소도 | off: 받지 않음
```

기본값이 핀 없는 주소를 거부하는 까닭은, 화면이(서버가 보낸 화면도) 내 게임으로 아무 사이트에나 접속하게 하거나 나중에 내용을 바꿔치기하지 못하게 하려는 것이다.
설정은 바로 적용된다.

- `https` 만, 443 포트만, 호스트 이름만 된다: IP 주소, `localhost`, `.local`, `.lan`, `.internal`, `user@` 부분은 안 된다. 주소는 512자까지다.
- 이름이 풀린 주소 가운데 하나라도 사설·루프백·링크로컬이면 거부한다. 리다이렉트는 모드가 직접 따라가며(최대 3번) 매번 같은 검사를 한다.
- 응답 형식은 이미지면 이미지 형식, 영상·소리면 `video/*`, `audio/*`, `application/ogg` 중 하나여야 한다(실제 형식은 해독기가 확인한다).
  크기 상한은 이미지 8MB, 영상 64MB, 소리 32MB. 시간 제한 15초.
- 받기는 백그라운드에서 하고 `config/better-uiux/remote-cache/` 에 둔다(전체 256MB, 오래된 것부터 지운다). 핀이 있는 파일은 읽을 때마다
  해시를 다시 확인하고, 핀이 없는 파일(`remote = "on"`)은 24시간 뒤 다시 받는다.
- 받기에 실패한 것은 곧바로 다시 받지 않는다. 화면에 있는 동안 실패한 https 이미지는 30초 뒤에(또는 `[media] remote` 가 바뀌면 바로) 다시 받는다.
  이미지·배경으로 쓴 실패한 https 영상(`<image src="….mp4">`, `background-image: url(….webm)`)은 30초 뒤, 그다음 1분, 2분, 4분 … 최대 10분 간격으로
  다시 시도한다. `<video>` 요소는 해당하지 않는다.

https 미디어를 쓰는 화면을 서버가 보낼 때는 [서버 UI 동기화](Server-Sync-ko)를 본다.

## 해독기

`<video>` 와 `<audio>` 는 두 가지 해독기를 쓴다.

1. **FFmpeg**(bytedeco 빌드): 거의 모든 형식을 푼다. 네이티브 라이브러리라 OS 마다 다르고 약 20~30MB 라서 **모드 jar 에 넣지 않고**
   처음 실행할 때 내려받는다.
2. **순수 Java 해독기**(모드 jar 에 포함): FFmpeg 가 없을 때(받는 중, 오프라인, 꺼 둠, 지원하지 않는 OS) 대신 쓴다.
   mp4/m4v/mov(H.264 + AAC), m4a, mp3, wav, ogg/oga/opus(Vorbis, Opus), flac 을 재생한다. webm, mkv, avi, ADTS aac 는 FFmpeg 가 있어야 한다.

### 받기와 업데이트

```toml
[media]
ffmpeg = "auto"   # auto(기본): 게임을 켜면 백그라운드에서 받는다 | off: 받지 않고 순수 Java 해독기만 쓴다
```

이 설정은 게임을 다시 켠 뒤 적용된다.

- **받는 곳**: Maven Central(`https://repo1.maven.org`)만. 버전·주소·크기·SHA-256 해시는 모드 안에 고정돼 있어 원격 목록으로 바뀌지 않는다.
  해시나 크기가 다른 파일은 버리고, 리다이렉트는 따라가지 않는다.
- **두는 곳**: `config/better-uiux/natives/ffmpeg-<버전>-<플랫폼>/` 과 `installed.properties`. 네이티브 라이브러리만 풀고 실행 파일은 풀지 않는다.
  `~/.javacpp` 나 시스템 폴더에는 아무것도 쓰지 않는다.
- **플랫폼**: `windows-x86_64`, `linux-x86_64`, `linux-arm64`, `macosx-x86_64`, `macosx-arm64`. 그 밖은 순수 Java 해독기만 쓴다.
- **업데이트**: 모드 업데이트로 고정 FFmpeg 버전이 바뀌면 다음 실행 때 새 버전을 받고 옛 `ffmpeg-*` 폴더를 지운다
  (Windows 는 쓰던 DLL 을 그 실행 중에 지울 수 없어 그다음 실행에 지운다).
- **받는 동안·실패했을 때**: 순수 Java 해독기로 재생한다. FFmpeg 로만 되는 파일은 `poster`(있으면)만 보이고, FFmpeg 가 준비되면 다시 연다.
- **오프라인·멈춤**: 1분 → 2분 → … 최대 30분 간격으로 다시 시도한다. 30초 동안 데이터가 오지 않는 내려받기도 실패로 본다. 전에 받아 둔 버전은 오프라인이어도 그대로 쓴다.
- **이 시스템에서 불러오지 못할 때**: 그 실행에서는 다시 시도하지 않고, 로그에 `- using the pure-Java decoders` 로 끝나는 줄이 남는다.
- **지우기**: 게임을 끈 뒤 `config/better-uiux/natives/` 를 지우면 다음 실행 때 다시 받는다(`ffmpeg = "off"` 면 받지 않는다).

### 보안

- FFmpeg 는 로컬 파일만 연다(`protocol_whitelist=file`: 네트워크·다른 프로토콜 금지). https 파일은 모드가 먼저 받아 검사(핀, 크기, 형식)하고
  캐시 파일로 쓴 뒤 연다.
- 컨테이너는 `mov, mp4, m4a, matroska, webm, avi, ogg, mp3, wav, flac, aac` 만 받는다. 그래서 확장자만 `.mp4` 로 바꾼 이미지 같은 것은 거부된다.
  영상마다 해독 스레드 2개, 크기·길이 상한이 있다.
- JDK 가 `System.load` 에 대해 "restricted method" 경고를 낼 수 있는데, 경고일 뿐이다. 나중 JDK 에서는 실행 인자
  `--enable-native-access=ALL-UNNAMED` 가 필요할 수 있다.

### 라이선스 고지

Better UI/UX 는 Apache License 2.0 이다. 영상/소리 해독에 아래 라이브러리를 쓴다.

| 라이브러리 | 버전 | 라이선스 | 배포 방식 |
|---|---|---|---|
| FFmpeg(bytedeco `ffmpeg` 네이티브, LGPL 빌드 — `-gpl` 아님) | 8.1.2-1.5.14 | LGPL 2.1 이상 | 모드 jar 에 없음. 실행 중 Maven Central 에서 원본 그대로 받는다 |
| bytedeco JavaCPP / JavaCV / FFmpeg Java 바인딩 | 1.5.14 | Apache 2.0 또는 GPLv2 + Classpath 예외 | 모드 jar 에 포함 |
| JCodec | 0.2.5 | BSD 2-Clause(FreeBSD) | 모드 jar 에 포함 |
| JOrbis / JOgg (`org.jcraft:jorbis`) | 0.0.17 | LGPL 2 이상 | 모드 jar 에 포함 |
| jFLAC (`org.jflac:jflac-codec`) | 1.5.2 | LGPL 2.1 | 모드 jar 에 포함 |
| Concentus (`io.github.jaredmdobson:concentus`) | 1.0.2 | BSD 3-Clause | 모드 jar 에 포함 |
| JAAD 포크 (`com.tianscar.javasound:jaad`) | 0.9.4 | Apache 2.0 | `dev.magyul.betteruiux.shaded.jaad` 로 패키지를 옮겨 모드 jar 에 포함(`shaded-jaad`) |

LGPL 라이브러리(FFmpeg, JOrbis, jFLAC)에 대해:

- FFmpeg 네이티브는 고치지 않은 bytedeco 배포본이며, 별도 파일로 내려받아 동적으로 불러온다. 다른 빌드로 바꾸려면
  `config/better-uiux/natives/ffmpeg-<버전>-<플랫폼>/` 의 같은 이름 라이브러리를 바꾸고, `installed.properties` 의 `files`(이름=바이트 크기)를
  새 파일에 맞게 고친다. 맞지 않으면 원래 파일을 다시 받는다.
  소스: <https://ffmpeg.org>, 빌드 스크립트: <https://github.com/bytedeco/javacpp-presets/tree/master/ffmpeg>.
- JOrbis, jFLAC 는 고치지 않은 원본 클래스다. Fabric 빌드는 원래 jar 를 그대로 중첩(`META-INF/jars`)하므로 jar 를 바꿔 넣을 수 있다.
  NeoForge 빌드는 클래스를 모드 jar 에 합쳐 넣는다. 다른 버전을 쓰려면 모드 jar 의 `com/jcraft/` · `org/jflac/` 를 바꾸거나, 이 저장소의
  `neoforge/build.gradle.kts` 에서 의존성 버전을 바꿔 다시 빌드한다(전체 빌드 소스 공개).
- 각 라이브러리의 전체 라이선스 문서는 해당 프로젝트에서 볼 수 있다: JOrbis <http://www.jcraft.com/jorbis/>, jFLAC <https://github.com/nguillaumin/jflac>,
  Concentus <https://github.com/jaredmdobson/concentus>(원본 <https://github.com/lostromb/concentus>), JCodec <https://github.com/jcodec/jcodec>,
  JAAD 포크 <https://github.com/Tianscar/jaadec>, bytedeco <https://github.com/bytedeco>.

### 데모 미디어

`better_uiux:api_demo` 팩의 영상 · 소리 페이지에 미디어 파일 두 개가 들어 있다:

- **"Aurea Carmina"** — Kevin MacLeod(<https://incompetech.com>),
  [크리에이티브 커먼즈 저작자표시 4.0](https://creativecommons.org/licenses/by/4.0/deed.ko). 고치지 않은 원본(`Aurea-Carmina.mp3`).
- **`av-sync-test.mp4`**, **`av-sync-test.webm`** — 이 모드를 위해 FFmpeg 로 만든 소리·영상 맞춤 확인 영상(저장소의 `art/media/make_sync_test.py`). 매 초, 움직이는 네모가
  가운데 선을 지나는 순간 화면이 번쩍이고 삑 소리가 난다. 모드와 같은 라이선스.

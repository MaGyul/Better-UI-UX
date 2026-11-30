# FFmpeg 네이티브와 해독 라이브러리

`<video>` / `<audio>`([hud-and-images.md](hud-and-images.md#영상과-소리-video-audio))는 두 가지 해독기를 쓴다.

1. **FFmpeg**(bytedeco 빌드): 거의 모든 형식(H.264, HEVC, VP8, VP9, AV1, MPEG-4, Theora / AAC, MP3, Opus, Vorbis, FLAC, PCM).
   네이티브 라이브러리라 OS 마다 다르고 커서(약 20~30MB) **모드 jar 에 넣지 않고 처음 실행 때 내려받는다**.
2. **순수 Java 해독기**(모드 jar 에 포함): FFmpeg 가 없을 때(받는 중, 오프라인, 꺼 둠, 지원하지 않는 OS) 쓰는 대체 경로.
   mp4/m4v/mov(H.264 + AAC), m4a, mp3, wav, ogg/oga/opus(Vorbis, Opus), flac. webm, mkv, avi, ADTS aac 는 FFmpeg 가 있어야 한다.

## 받기와 업데이트

- 설정 `config/better-uiux/config.toml`:
  ```toml
  [media]
  ffmpeg = "auto"   # auto(기본): 게임을 켜면 백그라운드에서 받는다 | off: 받지 않고 순수 Java 해독기만 쓴다
  ```
- 받는 곳: **Maven Central(`https://repo1.maven.org`) 만**. 버전·주소·크기·**sha256** 은 모드 안에 고정돼 있고(`FfmpegNatives`), 원격 목록으로 바뀌지 않는다.
  해시나 크기가 다르면 버린다. 리다이렉트는 따라가지 않는다.
- 두는 곳: `config/better-uiux/natives/ffmpeg-<버전>-<플랫폼>/`(네이티브 라이브러리만 풀고 실행 파일은 풀지 않는다) + `installed.properties`.
  `~/.javacpp` 캐시나 시스템 폴더에는 아무것도 쓰지 않는다.
- 업데이트: 모드를 업데이트해 고정 버전이 바뀌면 다음 실행 때 새 버전을 받고, 옛 `ffmpeg-*` 폴더는 지운다(Windows 는 쓰던 DLL 을 그 실행 중에 지울 수 없어 그다음 실행에 지운다).
- 받는 동안·실패했을 때: 순수 Java 해독기로 재생하고, FFmpeg 가 꼭 필요한 파일은 poster(있으면)만 보인다. 준비되면 그런 파일을 다시 연다.
- 오프라인: 1분 → 2분 → … 최대 30분 간격으로 다시 시도한다. 이미 받아 둔 버전은 오프라인이어도 그대로 쓴다.
- 불러오기 자체가 실패하면(이 시스템과 맞지 않음) 그 실행에서는 다시 시도하지 않는다. 로그에 `[better-uiux] ... - using the pure-Java decoders` 가 남는다.
- 지원 플랫폼: `windows-x86_64`, `linux-x86_64`, `linux-arm64`, `macosx-x86_64`, `macosx-arm64`. 그 밖은 순수 Java 만.
- 지우기: 게임을 끈 뒤 `config/better-uiux/natives/` 를 지우면 다음 실행 때 다시 받는다(`off` 면 받지 않는다).

## 보안

- FFmpeg 는 파일만 연다(`protocol_whitelist=file`: 네트워크·다른 프로토콜 금지). 받아 온 https 파일은 모드가 먼저 검사(핀, 크기, 형식)해 캐시 파일로 떨군 뒤 연다.
- 컨테이너는 허용 목록만: `mov,mp4,m4a,matroska,webm,avi,ogg,mp3,wav,flac,aac`(확장자를 바꾼 이미지 등은 거부). 해독 스레드 2개, 크기·길이 상한.
- JDK 가 `System.load` 에 대해 "restricted method" 경고를 낼 수 있다(경고만). 나중 JDK 에서 막히면 실행 인자 `--enable-native-access=ALL-UNNAMED` 가 필요할 수 있다.

## 라이선스 고지

Better UI/UX 는 Apache License 2.0 이다. 영상/소리 해독에 아래 라이브러리를 쓴다.

| 라이브러리 | 버전 | 라이선스 | 배포 방식 |
|---|---|---|---|
| FFmpeg(bytedeco `ffmpeg` 네이티브, LGPL 빌드 — `-gpl` 아님) | 8.1.2-1.5.14 | LGPL 2.1 이상 | 모드 jar 에 없음. 실행 중 Maven Central 에서 원본 그대로 받는다 |
| bytedeco JavaCPP / JavaCV / FFmpeg Java 바인딩 | 1.5.14 | Apache 2.0 또는 GPLv2 + Classpath 예외 | 모드 jar 에 포함 |
| JCodec | 0.2.5 | BSD 2-Clause(FreeBSD) | 모드 jar 에 포함 |
| JOrbis / JOgg (`org.jcraft:jorbis`) | 0.0.17 | LGPL 2 이상 | 모드 jar 에 포함 |
| jFLAC (`org.jflac:jflac-codec`) | 1.5.2 | LGPL 2.1 | 모드 jar 에 포함 |
| Concentus (`io.github.jaredmdobson:concentus`) | 1.0.2 | BSD 3-Clause | 모드 jar 에 포함 |
| JAAD 포크 (`com.tianscar.javasound:jaad`) | 0.9.4 | Apache 2.0 | `dev.magyul.betteruiux.shaded.jaad` 로 패키지를 옮겨 포함(`shaded-jaad`) |

LGPL 라이브러리(FFmpeg, JOrbis, jFLAC)에 대해:

- FFmpeg 네이티브는 고치지 않은 bytedeco 배포본이며, 별도 파일로 내려받아 동적으로 불러온다. 다른 빌드로 바꾸려면 같은 이름의 라이브러리를
  `config/better-uiux/natives/ffmpeg-<버전>-<플랫폼>/` 의 파일과 바꾸고, `installed.properties` 의 `files`(이름=바이트 크기) 를 새 파일에 맞게 고치면 된다(맞지 않으면 원래 파일을 다시 받는다). 소스: <https://ffmpeg.org>, 빌드 스크립트: <https://github.com/bytedeco/javacpp-presets/tree/master/ffmpeg>.
- JOrbis, jFLAC 는 고치지 않은 원본 클래스다. Fabric 빌드는 원래 jar 를 그대로 중첩(`META-INF/jars`)하므로 jar 를 바꿔 넣을 수 있다.
  NeoForge 빌드는 클래스를 모드 jar 에 합쳐 넣는다: 다른 버전으로 바꾸려면 모드 jar 의 `com/jcraft/` · `org/jflac/` 를 교체하거나, 이 저장소에서
  `neoforge/build.gradle.kts` 의 의존성 버전을 바꿔 다시 빌드하면 된다(전체 빌드 소스 공개).
- 각 라이브러리의 전체 라이선스 문서는 해당 프로젝트에서 볼 수 있다: JOrbis <http://www.jcraft.com/jorbis/>, jFLAC <https://github.com/nguillaumin/jflac>,
  Concentus <https://github.com/jaredmdobson/concentus>(원본 <https://github.com/lostromb/concentus>), JCodec <https://github.com/jcodec/jcodec>, JAAD 포크 <https://github.com/Tianscar/jaadec>, bytedeco <https://github.com/bytedeco>.

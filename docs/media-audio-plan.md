# `<audio>` 태그 + `<video>` 소리 + FFmpeg 다형식 지원 계획

## Context
`docs/진행해야될 노트.txt` 9행: "`<video>`가 오디오를 지원하지 않는데 `<audio>`를 추가하면서 video 소리도 지원". 지금의 `<video>`:
- `core/.../render/VideoSource.java`: JCodec 으로 H.264 mp4 영상 트랙만 해독, 소리 없음.
- `backend-mc26/.../render/ExternalVideos.java`: **src 문자열 단위 캐시**(같은 src = 같은 재생), 항상 loop, 2.5초 안 그려지면 멈춤, 동시 3개. 속성은 `src`/크기뿐.

결정 사항(사용자 답변):
- 형식: **FFmpeg(bytedeco `javacv` + `ffmpeg`)** 로 다양한 확장자 지원.
- 배포: 네이티브는 jar 에 넣지 않고 **최초 필요 시 다운로드**, mod 업데이트로 고정 버전이 바뀌면 **자동 업데이트**.
- 기존 `<video>`: 자동·반복 재생 유지, **기본 음소거**.
- 범위: 소리 + 속성 + 스크립트 API/이벤트 + `controls` 컨트롤 바 + `poster` + 원격/서버 번들 확장자 전부.

## 진행 상황
| 단계 | 내용 | 상태 |
|---|---|---|
| 1 | FFmpeg 네이티브 다운로드·검증·해제·로딩 | **완료** (2026-11-15) — Windows 실측 통과, Linux/macOS 는 실제 기기 확인 필요 |
| 2 | 해독 계층(FFmpeg + 순수 Java 대체) + MediaClock | **완료** (2026-11-15) |
| 3 | MediaPlayers / MediaSound / 수명 주기 | **완료** (2026-11-15) — Fabric GameTest, NeoForge 스모크(4단계에서) |
| 4 | `<audio>`, 속성, controls, poster | **완료** (2026-11-16) |
| 5 | 스크립트 API / 이벤트 | **완료** (2026-11-16) |
| 6 | 원격·번들·에디터·문서·데모 | **완료** (2026-11-16) |

1단계 결과 메모:
- 버전 `ffmpeg 8.1.2-1.5.14` / `javacpp·javacv 1.5.14`. 플랫폼 jar 20~30MB(+ javacpp 네이티브 jar), sha256 은 받은 파일로 계산하고 Maven `.sha1` 과 대조함.
- 두 jar 의 네이티브를 **한 폴더에 평평하게** 풀고 `pathsFirst` + `platform.preloadpath/linkpath` 로 불러온다. `~/.javacpp` 캐시에는 아무것도 복사되지 않는다(테스트로 확인). 불러오기 약 2.3초(백그라운드).
- 포함 디코더 확인: H.264, HEVC, VP8, VP9, AV1(libaom/av1), MPEG-4, Theora / AAC, MP3, Opus, Vorbis, FLAC, PCM. 실제 해독 확인: vp9/vp8 webm, av1 mkv, h264 mp4, mpeg4 avi, opus, ogg, flac, mp3, wav, m4a.
- 모드 jar 에는 Java 바인딩만(약 1.3MB). NeoForge 는 `module-info` 를 빼고 합치고, Fabric 은 `include`.
- Windows 에서는 불러온 DLL 을 그 실행 중에 지울 수 없다 → 옛 버전 삭제는 새 버전을 쓰는 다음 실행에서 한다(지금 구현이 그렇게 동작).
- JDK 가 `System.load` 에 대해 "restricted method" 경고를 낸다(지금은 경고만). 나중 JDK 에서 막히면 실행 인자 `--enable-native-access` 가 필요할 수 있다.
- 코드: `core/.../media/{FfmpegNatives,NativeFfmpeg,FfmpegLoader}.java`, `backend-mc26/.../render/MediaNatives.java`, 설정 `[media] ffmpeg = "auto" | "off"`.
- 실제 네이티브 테스트: `./gradlew :core:test --tests '*NativeFfmpegRealTest' -PffmpegJars=<jar 폴더> -PffmpegMedia=<파일,...>`.

2단계 결과 메모:
- 코드: `core/.../media/{MediaDecoder,MediaFormats,FfmpegDecoder,JavaDecoders,JavaAudioTracks,MediaDecoders,MediaClock}.java`, 새 하위 프로젝트 `shaded-jaad`.
- 출력 형식 통일: 영상 `0xAARRGGBB`(가장 긴 변 960 이하), 소리 16비트 스테레오 인터리브(원본 샘플레이트). 패킷은 pts 순으로 섞여 나온다.
- FFmpeg: `protocol_whitelist=file`, `format_whitelist=mov,mp4,m4a,matroska,webm,avi,ogg,mp3,wav,flac,aac`(PNG 를 mp4 로 바꾼 파일도 거부 확인), 스레드 2.
- **계획에서 바뀐 점(순수 Java 대체)**:
  - webm/mkv 는 순수 Java 로 **불가**: JCodec 의 VP8 해독기는 키프레임만 풀고(나머지는 null), MKV 디먹서는 소리 트랙 메타가 없다(EBML 경고도 찍는다). → FFmpeg 필요(`NeedsFfmpegException`).
  - AAC: JCodec 안의 옛 JAAD 는 **PNS** 를 쓰는 AAC(FFmpeg 기본 인코더)를 거의 무음으로 푼다. → `com.tianscar.javasound:jaad:0.9.4`(Apache-2.0)를 `shaded-jaad` 로 패키지를 옮겨 담아 쓴다(JCodec 의 같은 패키지와 충돌 방지). JCodec MP4 디먹서는 AAC 패킷 앞에 ADTS 머리를 붙여 주므로 떼고 넘긴다. FFmpeg 결과와 완전히 같지는 않다(PNS 대역이 약간 더 시끄럽다).
  - 최종 순수 Java 표: mp4/m4v/mov(H.264 + AAC), m4a(AAC), mp3(JCodec), wav(직접 해석), ogg/oga/opus(JOrbis/Concentus, jogg 로 페이지 분리), flac(jFLAC). avi, raw aac(ADTS), webm, mkv 는 FFmpeg 전용.
- 시간 이동: FFmpeg 는 `setTimestamp`, 순수 Java 는 처음부터 다시 열고 앞부분을 버린다(H.264 는 색 변환 없이 `VideoSource.skip()`).
- MediaClock 은 벽시계 기준: MC 스트리밍 소리는 몇 초 앞까지 미리 읽으므로 "읽은 샘플 수"는 재생 위치가 아니다. 소리 시작/이동 때마다 같은 위치에서 다시 시작한다(3단계).
- 픽스처: `core/src/test/resources/media/`(0.5초 440Hz, 64×36 12fps, 합계 132KB). 테스트는 영점 교차로 440Hz 를 확인한다.
- 라이선스: JOrbis LGPL, jFLAC LGPL-2.1, Concentus BSD, JAAD 포크 Apache-2.0, FFmpeg(bytedeco) LGPL. NeoForge 는 클래스를 모드 jar 에 합치므로(LGPL 재링크 조건) 고지 문서에 적을 것.
- 참고: `ScriptHostThreadingTest.renderThreadPaintsWhileTheScriptWritesWithoutErrors` 는 이번 작업과 무관하게 이 PC 에서 간헐적으로 실패한다(비공정 잠금에서 렌더 루프가 스크립트 스레드를 굶김. 1단계 커밋에서도 같은 조건으로 재현됨).

3단계 결과 메모:
- 코드: `backend-mc26/.../render/{MediaSources,MediaPlayer,MediaPlayers,MediaSoundInstance}.java`, 로더별 `FabricMediaSound`/`NeoMediaSound`, core `UiDocument.MediaHost` + `UiPainter.setMediaTexture`.
- 그리기: `<video>` 는 지금처럼 이미지로 그리고(object-fit, 둥근 모서리 그대로) 텍스처 이름만 요소별 `media:<번호>` 로 바꾼다. CSS 배경 영상 등 요소가 아닌 곳은 `ExternalVideos`(src 공유, 무음)가 새 해독기로 맡는다(webm 배경도 됨).
- 소리: MC 스트리밍 소리. **로더마다 훅이 다르다**: Fabric `FabricSoundInstance.getAudioStream(...)`, NeoForge `SoundInstance.getStream(...)` → 공통 추상 클래스 + 로더별 하위 클래스(팩토리). `getOrResolve` 를 덮어써 등록된 소리 이벤트 없이 스트리밍 `Sound` 로 바로 정한다. `canStartSilent=true`.
- MC 는 1초 버퍼 4개를 미리 채운다 → 일시정지/이동/음소거 해제는 소리를 새로 시작한다. 스트림이 끝나도 인스턴스를 멈추지 않는다(미리 채운 꼬리가 잘리므로).
- 기본 카테고리 `ui`: 바닐라는 일시정지 때 `pauseAllExcept(MUSIC, UI)` 라 UI 소리는 계속 난다(대체한 일시정지 화면의 영상이 끊기지 않음).
- 수명: 화면 `removed()`, 문서 교체(핫리로드), HUD 교체/초기화에서 바로 정리 + 1.5초 넘게 안 그려진 문서는 틱마다 정리(안전망). 250ms 마다 `video, audio` 를 찾아 그려지지 않는 `<audio>` 도 재생, 빠진 요소는 정리. 1초 넘게 안 그려진 영상은 해독을 쉬고, 다시 그려지면 지금 위치로 맞춘다.
- 상한: 영상 해독 스레드 3, 소리 4, 미디어 캐시 512MB(`config/better-uiux/cache/media`).
- 게임 테스트 `MediaClientGameTest`(Fabric): 같은 파일 두 영상 따로 재생, `muted="false"` 만 소리, `<audio autoplay loop>` 소리, 음소거 속성 토글, 닫으면 2틱 안에 재생기/소리 0, FFmpeg 준비 후 webm(VP9+Opus) 재생. FFmpeg 를 받는 8초 동안은 순수 Java 로 재생됨(대체 경로 확인). webm 화면의 타임코드(01.583)와 플레이어 위치(1584ms)가 일치.
- 아직: `<audio>` 는 아직 정식 태그가 아니다(4단계: 레이아웃/컨트롤). NeoForge 는 실제 실행 확인 전.

4단계 결과 메모:
- `<audio>`/`<video>` 둘 다 core 내장 위젯 `BuiltinWidgets.MediaControls` 를 갖는다(그리기·입력 모두 core: DrawList 로 단위 테스트, 두 로더가 같은 모양). `controls` 가 없으면 아무것도 그리지 않고 입력도 받지 않는다.
- `<audio>` 는 `controls` 가 없으면 `LayoutBox.visible()` 이 false(자리·간격·그리기·눌림 모두 없음). 있으면 160 × 막대 높이. `<video>` 는 위젯이 있어도 영상 크기(LayoutEngine 예외).
- 컨트롤 바: ▶/❚❚, `0:12 / 1:30`(좁으면 시간 생략), 진행 바(끌기 중에는 미리보기만, 놓을 때 한 번 이동: 소리 재시작 비용), 음소거(휠로 볼륨 0.1 단위). `<video>` 는 아래쪽에 겹치고, 재생 중이면 마우스를 올렸을 때/포커스/끄는 중에만 보인다. 영상 위(막대 밖) 클릭 = 재생/멈춤. 키: Space/Enter, ←/→ 5초, Home/End, `m`, `k`.
- 음소거·볼륨은 **요소 속성**을 바꾼다(재생기는 250ms 마다 속성을 따르므로 컨트롤과 스크립트가 서로 덮어쓰지 않게 한 군데로 모음). 재생/멈춤/이동은 `MediaHost.control`.
- `poster`: 재생 시작 전에는 poster 만, 시작했는데 첫 프레임 전이면 poster 위에 영상(그 그리기 호출이 첫 프레임을 올린다), 프레임이 생기면 영상만. 여는 중에 누른 재생은 준비되면 실행(시계를 미리 돌리지 않음).
- 확인: core `MediaControlsTest`(11), Fabric `MediaClientGameTest` 에 컨트롤/poster 시나리오(멈춘 audio 를 ▶ 로 재생, 진행 바 3/4 클릭 → 2~3초, poster → 클릭 재생 → 영상), NeoForge `./gradlew :neoforge:runSmokeMediaClient`(`NeoMediaSmoke`: NeoForge `getStream` 경로 소리, 막대 클릭으로 멈춤, 닫으면 정리) PASS.
- 아직: 크기를 안 정한 `<video poster>` 는 영상 정보가 오기 전까지 poster 크기가 아니라 0 크기다(HTML 과 다름).

5단계 결과 메모:
- JS(`30-dom.js`, `Element.prototype`): `play()`(Promise, 미디어가 아니거나 실패 상태면 `NotSupportedError` 로 거부), `pause()`, `canPlayType()`, `paused ended readyState duration currentTime(쓰기=이동) error{code,message}`,
  속성 반영 `muted volume loop autoplay controls src poster`(`<video>` 의 muted/loop/autoplay 는 속성이 없으면 true — 예전 동작). 핸들러 속성 `onplay onpause onended ontimeupdate onloadedmetadata oncanplay onseeked onvolumechange`.
- 다리: `ScriptDom.media/mediaError/mediaControl` → `GraalDomBridge` → JS 허용 목록(`00-prelude.js` 의 NAMES 에 더해야 보인다).
- 스레드: 조작은 렌더 스레드로 넘긴다(소리 엔진). 아직 처리되지 않은 play/pause/이동은 `ScriptDom` 이 상태에 미리 덧씌운다(`el.play(); el.paused === false`). 상태 읽기는 백엔드가 프레임마다(그리고 조작 직후) 갱신하는 스냅숏(ConcurrentHashMap).
- 이벤트(버블링 없음): 상태 변화로 낸다 — `loadedmetadata → canplay`, `error`, `play`, `pause`(끝이면 이어서 `ended`), `seeked → timeupdate`, 재생 중 `timeupdate` 250ms, `volumechange`. 프레임 사이 변화도 놓치지 않게 "이벤트를 낸 마지막 상태"를 따로 둔다.
- **찾은 문제와 고침**: 파일이 금방 열리면 `loadedmetadata/canplay` 가 스크립트 init(리스너 달기) 전에 나서 사라졌다(게임에서 재현: init 때 이미 readyState 4). 런타임을 백그라운드에서 준비하는 동안 문서가 아예 ScriptEvents 가 없어서 버려졌다.
  → `ScriptBridge` 가 붙이기 시작할 때 `doc.setScriptsPending(true)`, 그동안(+ init 전) 재생 이벤트를 문서가 최대 256개 모아 두었다가 init 이 끝나면 순서대로 보낸다(브라우저에서 인라인 스크립트가 미디어 이벤트보다 먼저 도는 것과 같은 보장). 붙이지 못하면 버린다.
- 확인: core `ScriptDomMediaTest`(덧씌우기, 준비 중 이벤트 모으기), script-graal `MediaScriptTest`(7), Fabric `MediaClientGameTest` 스크립트 시나리오(`init:4,loadedmetadata,canplay,dur=3,play,timeupdate,seeked,pause`, 2초로 이동, `el.muted` → 속성).

6단계 결과 메모:
- 확장자 표를 `MediaFormats` 하나로: 서버 번들 `Bundle.ALLOWED_EXTENSIONS`(webm mkv avi ogg oga opus mp3 m4a aac wav flac 추가), 에디터 파일 후보(`EditorBackend.MEDIA`), `<video>`/`<audio>` 판정.
- 원격: 영상·소리는 `audio/*`·`video/*`·`application/ogg` 를 서로 받는다(ogg 를 `application/ogg`, 소리만 든 webm 을 `video/webm` 으로 주는 서버가 흔함). 이미지는 그대로 `image/*` 만.
- 에디터: 팔레트 기타 탭에 `audio`(영상 뒤), 템플릿 `<audio src="file:sound.ogg" controls=""/>`, 속성 행 `src controls autoplay loop muted volume category`(+ `<video>` 는 `poster`), 파일 선택 상자.
- 문서: `hud-and-images.md`(영상과 소리 절), `scripting.md`(HTMLMediaElement 절), `server-sync.md`(확장자·https 소리), 새 `media-ffmpeg.md`(받기/업데이트/끄기/보안/라이선스 고지).
- 데모: `/uiux open video` 에 소리 있는 mp4(poster + controls), webm(VP9+Opus), `<audio controls>` ogg. 기본 제공 파일 `demo_av.mp4` `demo.webm` `demo_chime.ogg`(합계 약 270KB, 만든 소리). `api_demo` 에 `media` 페이지(스크립트로 play/pause/currentTime/이벤트).
- 확인: core·script-graal 단위, Fabric `ApiDemoClientGameTest`(media 페이지 버튼) + `MediaClientGameTest.builtinDemo`.

## 설계 개요
```
src ─▶ MediaInput(로컬 파일 경로 / 팩·원격은 캐시 파일로 떨굼)
        └▶ MediaDecoders.open()
              ├ FfmpegDecoder   (네이티브 READY 일 때, 모든 형식)
              └ JavaDecoders    (오프라인/실패 대체: JCodec·JOrbis·Concentus·jFLAC·EBML+VP8, 순수 Java)
MediaPlayer((doc, uid) 단위) = 해독 스레드 + MediaClock + 텍스처 + MediaSound(MC 스트리밍 소리)
```

## 1. FFmpeg 네이티브 설치/업데이트 (core, MC 비의존)
새 `core/.../media/NativeFfmpeg.java`
- **고정 표**: bytedeco ffmpeg 버전 1개 + 플랫폼별(`windows-x86_64`, `linux-x86_64`, `linux-arm64`, `macosx-x86_64`, `macosx-arm64`) Maven Central URL·**sha256**·크기를 mod 안에 하드코딩(빌드 스크립트가 `gradle` 의존성 해시로 생성하는 리소스 `ffmpeg-natives.json`). 원격 매니페스트로 버전을 바꾸지 않는다(임의 코드 실행 방지).
- 다운로드 위치: `config/better-uiux/natives/ffmpeg-<ver>-<platform>/`(jar 다운로드 → sha256 검증 → 네이티브만 압축 해제 → `installed.json` 기록). 호스트 허용 목록: `repo1.maven.org` 만, https, 리다이렉트 금지. `RemoteMedia.JdkTransport` 재사용.
- **업데이트**: 시작 시 `installed.json` 버전 ≠ 고정 버전이면 새 버전 받아 검증 후 교체, 옛 폴더 삭제. 실패하면 옛 버전 유지가 아니라(바인딩 호환 깨짐) 순수 Java 디코더로.
- **오프라인**: 연결 실패(호스트 이름 해석/연결 시간 초과)면 `FAILED(offline)` 로 두고 즉시 순수 Java 디코더 사용(§2). 재시도는 지수 백오프(1분→최대 30분) 또는 다음 게임 실행 때. 이미 설치돼 있으면 오프라인이어도 그대로 쓴다.
- 상태: `DISABLED / MISSING / DOWNLOADING(진행률) / READY / FAILED(사유)`. 처음 미디어가 FFmpeg 전용 형식을 요구할 때(또는 설정 `media.ffmpeg=auto` 로 시작 시) 백그라운드 다운로드. 준비되면 대기 중인 문서에 `requestRelayout`.
- 로딩: 해제한 폴더를 JavaCPP 경로(`org.bytedeco.javacpp.platform.preloadpath`/`linkpath`, `pathsFirst=true`)로 지정 후 `Loader.load(avformat.class)`. **1단계에서 이 로딩 방식을 Windows/Linux/macOS 에서 먼저 시제품으로 확인**(가장 큰 기술 위험).
- 설정: `config` 에 `media.ffmpeg = auto | off`, 처음 다운로드 시 토스트 안내(약 20MB). Modrinth/CurseForge "런타임 다운로드" 규정 확인 후 필요하면 첫 실행 동의 화면으로.
- 의존성: `core/build.gradle.kts` 에 `org.bytedeco:javacv`, `org.bytedeco:ffmpeg`(Java 바인딩만, 분류자 없음) 추가. `fabric`(`include`)/`neoforge`(jar 병합)에도 Java 부분만 포함. 테스트는 `testRuntimeOnly("org.bytedeco:ffmpeg:…:<현재 OS>")`.
- 라이선스: LGPL 빌드(`ffmpeg`, `-gpl` 아님) 사용, 고지 문서 추가.

## 2. 해독 계층 (core)
- 새 `core/.../media/MediaDecoder.java` 인터페이스: `Info(width, height, fps, durationSec, hasVideo, hasAudio, sampleRate, channels)`, `grab()` → `VideoFrame(argb, ptsMs)` 또는 `AudioChunk(short[] pcm16 interleaved, ptsMs)`, `seek(sec)`, `rewind()`, `close()`.
- `FfmpegDecoder`: `FFmpegFrameGrabber`(파일 경로) + `setAudioChannels(2)`, `setSampleFormat(S16)`, `setSampleRate(48000)`, 영상은 `Java2D` 없이 `Frame.image` → ARGB 변환(가장 긴 변 960 축소는 `setImageWidth/Height`). 보안 옵션: `protocol_whitelist=file`, 확장자→허용 demuxer 목록, 해상도/길이/파일 크기 상한, 해독 스레드 수 제한.
- **순수 Java 대체 디코더** (오프라인이라 네이티브를 못 받았거나, 다운로드 실패/`off`/미지원 OS 일 때). jar 에 함께 넣는다(합계 ~1–2MB, 네이티브 없음):
  | 형식 | 라이브러리 | 클래스 |
  |---|---|---|
  | mp4/m4v/mov 영상 H.264 | JCodec 0.2.5 (이미 사용) | 기존 `VideoSource` |
  | mp4/m4a 소리 AAC | JCodec 내장 JAAD | `org.jcodec.codecs.aac.AACDecoder` + `MP4Demuxer.getAudioTracks()` |
  | mp3 | JCodec | `codecs.mpa.Mp3Decoder` |
  | wav | JCodec | `codecs.wav.WavInput` |
  | ogg/oga Vorbis | **JOrbis** (`org.jcraft:jorbis`, LGPL) | `JOrbisDecoder` |
  | opus (ogg) | **Concentus** (`io.github.jaredmdobson:concentus`, BSD) + jogg 로 ogg 페이지 분리 | `OpusDecoder` |
  | flac | **jFLAC** (`org.jflac:jflac-codec`, Apache 2) | `FlacDecoder` |
  | webm/mkv VP8 (+Vorbis/Opus) | **jebml** 계열 순수 Java EBML 디먹서 + JCodec `codecs.vpx.VP8Decoder` | `WebmDecoder` |
  - 순수 Java 로 불가: VP9, AV1, H.265, avi 내부 코덱 대부분 → 이 경우 poster 표시 + "FFmpeg 필요(오프라인)" 로그/툴팁, 온라인이 되면 재시도.
  - 정확한 라이브러리·버전은 1단계에서 Maven Central 가용성·라이선스·jar 크기로 최종 확정(위가 1순위 후보).
  - 각각 `MediaDecoder` 구현으로 감싸 `JavaDecoders` 묶음으로 둔다.
- `MediaDecoders.open(input, kind)`: FFmpeg READY → `FfmpegDecoder`; 아니면 확장자/코덱으로 `JavaDecoders` 선택; 둘 다 불가면 UNSUPPORTED. FFmpeg 사용 중 해독 실패 시에도 Java 디코더로 한 번 재시도.
- 새 `MediaClock.java`: 재생/일시정지/seek/loop 시각(소리 있으면 전달한 샘플 수 기준, 없으면 nanoTime). 영상은 시계보다 늦은 프레임을 **건너뛴다**(소리와 맞추기 위해).
- 지원 확장자(공통 표 `MediaFormats`): 영상 `mp4 m4v mov webm mkv avi`, 소리 `ogg oga opus mp3 m4a aac wav flac`. 실제 코덱(H.264/H.265/VP8/VP9/AV1, Vorbis/Opus/FLAC/AAC/MP3)은 bytedeco LGPL 빌드 포함 여부를 1단계에서 확인해 문서화.

## 3. 재생 엔진 (backend-mc26)
- `ExternalVideos` → **소스 캐시**(src 공유: 바이트/캐시 파일/메타) + 새 **`MediaPlayers`**((문서, 요소 uid) 단위 플레이어). `McGfx`(84/115/137행)에서 `<video>` 요소 그리기는 플레이어 텍스처, CSS `url(x.webm)` 배경은 지금처럼 src 공유·무음·자동 반복.
- 팩 자산(`UiPacks.readAsset`)·원격(`RemoteAccess.fetch`) 바이트는 FFmpeg 가 파일 경로로 읽도록 `cache/media/<sha1>.<ext>` 로 떨군다.
- 새 `render/MediaSound.java`: `AbstractSoundInstance` + `TickableSoundInstance`(볼륨/음소거 매 틱 반영), `getStream` 이 플레이어의 PCM 링 버퍼를 읽는 `AudioStream` 반환, `Attenuation.NONE`, relative. 카테고리 기본 `SoundSource.UI`(속성 `category`). 기존 패턴: `script/module/SoundModule.java`, `viewer/McViewerSounds.java`.
- 수명 주기: 소리는 idle 정지로 안 된다 → `UiApi.fireOpened` 에서 문서 바인딩, `UiScreen.removed()`·`UiContainerScreen.removed()`·문서 교체(`setDocument`, 핫리로드)·`HudManager` 해제 시 `MediaPlayers.stopAll(doc)` 즉시 정지.
- 상한: 동시 영상 3, 동시 소리 4, 파일(영상 128MB/소리 32MB), PCM 은 스트리밍(링 버퍼 ~1초).

## 4. 태그·속성·컨트롤
- `UiWidgets` 에 `audio`; `LayoutEngine`: `audio` 는 `controls` 없으면 자리 차지 안 함, 있으면 기본 160×20. `<video controls>` 는 영상 아래쪽 겹침 바.
- 속성: `src autoplay loop muted volume(0~1) controls poster category`. `<video>` 기본 `autoplay=true loop=true muted=true`(하위 호환), `<audio>` 는 HTML 과 같이 기본 false.
- `controls` 바(`UiPainter` + 입력 처리): 재생/일시정지, 진행 바 클릭/드래그 seek, `0:12 / 1:30`, 음소거 버튼. 바닐라 위젯 스프라이트 재사용.
- `poster`: `ExternalImages` 로 첫 프레임 전/정지 상태에 표시. FFmpeg 준비 중에도 poster 표시.

## 5. 스크립트 API
- `ScriptDom` 에 `mediaCall/mediaGet/mediaSet(uid, …)`(기존 `focus(uid)`/`click(uid)` 처럼 렌더 스레드 위임).
- `ScriptRuntime` 래퍼: `video`/`audio` 요소에 `play()`(Promise) `pause()` `currentTime` `duration` `paused` `ended` `volume` `muted` `loop` `readyState`; 이벤트 `loadedmetadata canplay play pause ended timeupdate(≤4Hz) volumechange seeked error`.
- 선택: `uiux:media` 모듈에 `ffmpegStatus()`(상태/진행률) 및 `ffmpegstatus` 이벤트.

## 6. 원격·서버 번들·에디터·문서
- `RemoteMedia.Kind.AUDIO`(`audio/*`, 16MB), VIDEO 에 `video/webm` 등 그대로 `video/*`.
- `core/.../sync/Bundle.java` `ALLOWED_EXTENSIONS` 와 `ExternalVideos.handles` 확장자 판정을 `MediaFormats` 로 통일.
- 에디터: `EditorController`(55, 2402, 3076행)에 `audio`, `EditorOps` 템플릿 `<audio src="file:sound.ogg" controls/>`, `PropertyModel` 에 새 속성.
- i18n `better_uiux.render.audio.*`, `better_uiux.media.ffmpeg.*`(ko_kr/en_us).
- 문서: `docs/hud-and-images.md`(영상/소리/FFmpeg 절), `docs/server-sync.md`(확장자·형식), `docs/script-modules.md`(미디어 API), 새 `docs/media-ffmpeg.md`(다운로드 위치·업데이트·끄는 법·라이선스). 노트 9행 처리.
- 데모: `assets/better_uiux/ui/video.uiml`(webm+소리, `<audio controls>`), `api_demo` 스크립트 제어 예.

## 단계 순서
1. **시제품**: NativeFfmpeg 다운로드→검증→해제→JavaCPP 로딩을 3개 OS 에서 확인, 포함 코덱 확인. (실패 시 방향 재논의)
2. 해독 계층(`FfmpegDecoder` + 순수 Java `JavaDecoders` 대체 + 선택 로직) + MediaClock + 단위 테스트. Java 라이브러리 버전/라이선스 확정.
3. MediaPlayers/MediaSound/수명 주기 + 하위 호환 `<video>`.
4. `<audio>` 태그, 속성, controls, poster.
5. 스크립트 API/이벤트.
6. 원격/번들/에디터/문서/데모.

## 검증
- 단위(`./gradlew :core:test`): `NativeFfmpegTest`(가짜 전송: 해시 불일치 거부, 버전 바뀌면 교체·옛 폴더 삭제, 허용 호스트 외 거부), `FfmpegDecoderTest`(작은 webm/ogg/flac/mp3 픽스처: 크기·샘플레이트·길이), `JavaDecodersTest`(FFmpeg 없이: aac mp4/mp3/wav/ogg vorbis/opus/flac/webm VP8 픽스처, VP9 는 UNSUPPORTED), `MediaDecodersTest`(FFmpeg 미준비→Java 선택, FFmpeg 실패→Java 재시도), `MediaClockTest`, `VideoTagTest`·`EditorNewTagsTest`·`RemoteMediaTest`(AUDIO)·`SyncProtocolTest`(확장자) 갱신.
- 게임 테스트: `<audio>` 문서 열고 닫기 → 활성 소리 0, 핫리로드 후 중복 재생 없음.
- 수동(오프라인): 네트워크 끊고 네이티브 폴더 지운 채 실행 → ogg/flac/mp3/webm(VP8) 은 Java 로 재생, VP9 webm 은 poster + 안내, 네트워크 복구 후 백오프 재시도로 FFmpeg 전환.
- 수동: 네이티브 폴더 지우고 실행 → 다운로드 토스트 → 준비 전엔 Java 디코더/poster, 준비 후 webm 재생; 고정 버전 바꿔 업데이트 확인; `media.ffmpeg=off` 시 JCodec 만; `/uiux open video` 에서 소리·동기화·음소거·컨트롤 바·ESC 일시정지·MC 볼륨 슬라이더 반영.

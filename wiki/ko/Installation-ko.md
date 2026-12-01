[English](Installation) · **한국어**

# 설치

## 받기

**[GitHub Releases](https://github.com/MaGyul/Better-UI-UX/releases)** 에서 받는다. 릴리스에 든 파일:

| 파일 | 내용 | 필요? |
|---|---|---|
| `better-uiux-fabric-<버전>.jar` 또는 `better-uiux-neoforge-<버전>.jar` | 모드 | 필요 |
| `better-uiux-script-graal-<버전>.jar` | JavaScript 런타임(GraalJS, 약 37MB, 모드 id `better_uiux_script`). 두 로더 모두에서 쓴다. 런타임이 바뀔 때만 올리는 자기 버전을 써서 모드보다 버전이 낮을 수 있다 | 스크립트를 쓰는 팩에만([스크립트](Scripting-ko)) |
| `better-uiux-shader-glsl-<버전>.jar` | 팩 셰이더 애드온(모드 id `better_uiux_shader`, 약 1MB, 두 로더, **AGPL-3.0**). 서버 팩이 셰이더를 쓰면 서버에도 넣는다 | 셰이더를 쓰는 팩에만([셰이더](Shaders-ko)) |
| `better-uiux-<버전>.vsix` | VS Code 확장([VS Code 확장](VS-Code-Extension-ko)) | 팩 제작자만 |
| `better-uiux-core-<버전>.jar`, `better-uiux-api-<버전>.jar` | [Java API](Java-API-ko) 를 쓰는 모드의 컴파일용 jar | 모드 개발자만 |

다른 모드처럼 게임의 `mods/` 폴더에 jar 를 넣는다. 스크립트 런타임이 없으면 문서의 `<script>` 는 경고만 남기고 무시된다.
스크립트가 필요 없는 모드팩은 빼도 된다. 런타임은 스크립트의 메모리 사용을 제한할 수 없으므로, 믿을 수 있는 팩에서만 스크립트를 켜자.

## 필요한 것

| 로더 | 필요 | 선택 |
|---|---|---|
| Fabric | Minecraft 26.3, Fabric Loader 0.20.1+, [Fabric API](https://modrinth.com/mod/fabric-api), Java 25 | [Mod Menu](https://modrinth.com/mod/modmenu) — 모드 목록에 설정 버튼이 생긴다 |
| NeoForge | Minecraft 26.3, NeoForge 26.3.0.101+, Java 25 | — |

클라이언트에는 꼭 설치해야 한다. 서버는 플레이어에게 화면을 보내려 할 때만 필요하다([서버 UI 동기화](Server-Sync-ko)).

## 설정 파일

처음 실행하면 `config/better-uiux/` 가 생긴다.

| 경로 | 내용 |
|---|---|
| `config/better-uiux/config.toml` | 설정. 게임 안에서도 고칠 수 있다: Fabric 은 **Mods → Better UI/UX → 설정 버튼**(Mod Menu 필요), NeoForge 는 **Mods → Better UI/UX → Config**. [설정](Configuration-ko) |
| `config/better-uiux/ui/` | 낱개 화면(`<id>.uiml`). 팩 대신 쓰는 간단한 방식 |
| `config/better-uiux/types/` | 스크립트 편집기용 타입 정의. 게임이 만든다([VS Code 확장](VS-Code-Extension-ko)) |
| `config/better-uiux/natives/` | 내려받은 FFmpeg 라이브러리(아래) |

UI 팩은 `mods/` 옆의 따로 된 폴더 `<게임 폴더>/uiuxpacks/` 에 둔다. [UI 팩](UI-Packs-ko).

몇 가지 기능은 플레이어가 아니라 팩 제작자용이라 **기본이 꺼짐**이다.

```toml
[editor]
enabled = true      # F8 인게임 에디터

[scripting]
enabled = true      # 내 화면의 .uijs 스크립트 실행

[screens]
enabled = true      # 팩으로 바닐라 화면 대체
```

핫리로드(`[hotReload] enabled`)는 기본으로 켜져 있고, 핫리로드(또는 에디터)가 켜져 있는 동안 오류는 [오류 화면](Error-Overlay-ko)에 나온다.
플레이어용 모드팩을 만든다면 핫리로드를 끄자. 그러면 오류 화면도 꺼진다.

## 영상·소리용 FFmpeg

`<video>` 와 `<audio>` 는 FFmpeg 로 거의 모든 형식을 재생한다. FFmpeg 는 OS 마다 다른 네이티브 라이브러리(약 20~30MB)라 **jar 에 넣지 않고**,
처음 실행할 때 백그라운드에서 내려받는다.

- Maven Central 에서만 받고, 버전·크기·SHA-256 은 모드 안에 고정돼 있다. 맞지 않는 파일은 버린다.
- `config/better-uiux/natives/ffmpeg-<버전>-<플랫폼>/` 에 둔다. 시스템 폴더에는 아무것도 쓰지 않는다.
- 지원 플랫폼: Windows x86-64, Linux x86-64·arm64, macOS x86-64·arm64.
- 준비되기 전이나 오프라인일 때, 다른 플랫폼이거나 꺼 두었을 때는 모드에 든 순수 Java 해독기가
  mp4/m4v/mov(H.264 + AAC), m4a, mp3, wav, ogg/opus, flac 을 재생한다. webm, mkv, avi 는 FFmpeg 가 있어야 한다.

아예 받지 않으려면:

```toml
[media]
ffmpeg = "off"
```

다시 받으려면 게임을 끈 뒤 `config/better-uiux/natives/` 를 지운다. 자세한 내용과 라이선스 고지: [이미지·영상·소리](Images-Video-Audio-ko#해독기).

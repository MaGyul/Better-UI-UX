[English](Installation) · **한국어**

# 설치

## 내려받기

**[GitHub Releases](https://github.com/MaGyul/Better-UI-UX/releases)**에서 내려받으세요. 릴리스에는 다음 파일이 들어 있습니다.

| 파일 | 내용 | 필요한 경우 |
|---|---|---|
| `better-uiux-fabric-<version>.jar` 또는 `better-uiux-neoforge-<version>.jar` | 모드 본체 | 항상 |
| `better-uiux-script-graal-<version>.jar` | JavaScript 런타임(GraalJS, 약 37 MB, 모드 id `better_uiux_script`). 두 로더에서 모두 동작합니다. 런타임이 바뀔 때만 버전이 올라가므로 모드보다 버전이 낮을 수 있습니다. | 스크립트를 쓰는 팩만 ([스크립트](Scripting-ko)) |
| `better-uiux-shader-glsl-<version>.jar` | 팩 셰이더 애드온(모드 id `better_uiux_shader`, 약 1 MB, 두 로더 모두, **AGPL-3.0**). 서버가 보낸 팩의 셰이더도 이 애드온으로 그립니다. | 셰이더를 쓰는 팩만 ([셰이더](Shaders-ko)) |
| `better-uiux-<version>.vsix` | VS Code 확장 ([VS Code 확장](VS-Code-Extension-ko)) | 팩 제작자만 |
| `better-uiux-core-<version>.jar`, `better-uiux-api-<version>.jar` | [Java API](Java-API-ko)를 쓰는 모드용 컴파일 타임 jar | 모드 개발자만 |

다른 모드처럼 jar 파일을 게임의 `mods/` 폴더에 넣으면 됩니다. 스크립트 런타임 없이 문서를 열면 `<script>`는 경고와 함께 무시됩니다.
스크립트가 필요 없는 모드팩은 런타임을 빼도 됩니다. 런타임은 스크립트의 메모리 사용량을 제한하지 못하므로, 믿을 수 있는 팩에서만 스크립트를 켜세요.

## 요구 사항

| 로더 | 필요 | 선택 |
|---|---|---|
| Fabric | Minecraft 26.3, Fabric Loader 0.20.1 이상, [Fabric API](https://modrinth.com/mod/fabric-api), Java 25 | [Mod Menu](https://modrinth.com/mod/modmenu) — 모드 목록에 설정 버튼을 추가합니다 |
| NeoForge | Minecraft 26.3, NeoForge 26.3.0.101 이상, Java 25 | — |

모드는 클라이언트에 설치해야 합니다. 서버에는 플레이어에게 화면을 보내려는 경우에만 필요합니다 ([서버 동기화](Server-Sync-ko)).

## 설정 파일

모드를 처음 실행하면 `config/better-uiux/` 폴더가 만들어집니다.

| 경로 | 내용 |
|---|---|
| `config/better-uiux/config.toml` | 설정 파일. 게임 안에서도 고칠 수 있습니다. Fabric은 **Mods → Better UI/UX → 설정 버튼**(Mod Menu 필요), NeoForge는 **Mods → Better UI/UX → Config**. 자세한 내용은 [설정](Configuration-ko)을 보세요. |
| `config/better-uiux/ui/` | 팩 없이 따로 두는 화면(`<id>.uiml`). 팩을 만들기 번거로울 때 간단히 쓰는 방법입니다. |
| `config/better-uiux/types/` | 스크립트 편집기용 타입 정의. 게임이 써 넣습니다 ([VS Code 확장](VS-Code-Extension-ko)). |
| `config/better-uiux/natives/` | 내려받은 FFmpeg 라이브러리 (아래 참고) |

UI 팩은 `mods/` 옆의 별도 폴더 `<game folder>/uiuxpacks/`에 넣습니다. 자세한 내용은 [UI 팩](UI-Packs-ko)을 보세요.

다음 기능은 플레이어가 아니라 팩 제작자를 위한 것이라 **기본값이 꺼짐**입니다.

```toml
[editor]
enabled = true      # F8 in-game editor

[scripting]
enabled = true      # run .uijs scripts in local screens

[screens]
enabled = true      # replace vanilla screens with packs
```

핫 리로드(`[hotReload] enabled`)는 기본으로 켜져 있고, 핫 리로드나 편집기가 켜져 있는 동안에는 오류가 [오류 화면](Error-Overlay-ko)에 표시됩니다.
플레이어용 모드팩을 만든다면 핫 리로드를 끄세요. 그러면 오류 화면도 함께 꺼집니다.

## 영상과 소리를 위한 FFmpeg

`<video>`와 `<audio>`는 FFmpeg로 거의 모든 형식을 재생합니다. FFmpeg는 네이티브 라이브러리(OS마다 약 20~30 MB)라서 **jar에 들어 있지 않고**, 모드를 처음 실행할 때 백그라운드에서 내려받습니다.

- Maven Central에서만 받으며, 버전·크기·SHA-256은 모드 안에 고정되어 있습니다. 하나라도 맞지 않는 파일은 버립니다.
- `config/better-uiux/natives/ffmpeg-<version>-<platform>/`에 저장합니다. 시스템 폴더에는 아무것도 쓰지 않습니다.
- 지원 플랫폼: Windows x86-64, Linux x86-64·arm64, macOS x86-64·arm64.
- 라이브러리가 아직 준비되지 않았거나, 오프라인이거나, 지원하지 않는 플랫폼이거나, 꺼 두었으면 내장 순수 Java 디코더가 mp4/m4v/mov(H.264 + AAC), m4a, mp3, wav, ogg/opus, flac를 재생합니다. webm, mkv, avi에는 FFmpeg가 필요합니다.

내려받지 않으려면:

```toml
[media]
ffmpeg = "off"
```

다시 내려받으려면 게임을 끈 상태에서 `config/better-uiux/natives/`를 지우세요. 자세한 내용과 라이선스 고지는 [이미지·영상·소리](Images-Video-Audio-ko#디코더)에 있습니다.

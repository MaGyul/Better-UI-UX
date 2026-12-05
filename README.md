# Better UI/UX

**English** · [한국어](#한국어)

A Minecraft mod for building game screens like web pages: XML markup (`.uiml`), CSS (`.uicss`) and JavaScript (`.uijs`),
bundled into UI packs, with hot reload and a live in-game editor (F8).

- Declarative screens with ~30 built-in widgets, flex/grid layout and a 3D world viewer
- Real CSS: selectors, variables, `:hover`, transitions, keyframe animations
- Browser-style DOM scripting plus game modules (`require('uiux:…')`)
- Replace vanilla screens, add HUD overlays, play video and sound
- Server-driven screens and packs
- VS Code extension and a Vite-style error overlay

**Minecraft 26.3** · Fabric (Loader 0.20.1+, Fabric API) · NeoForge 26.3.0.101+ · Java 25

- **Download:** [GitHub Releases](https://github.com/MaGyul/Better-UI-UX/releases)
- **Documentation:** [Wiki](https://github.com/MaGyul/Better-UI-UX/wiki) — start with [Quick Start](https://github.com/MaGyul/Better-UI-UX/wiki/Quick-Start)

## Building

```
./gradlew build                     # all modules
./gradlew :fabric:runClient         # Fabric dev client
./gradlew :neoforge:runClient       # NeoForge dev client
```

Requires JDK 25. Tests, code style and pull requests: [CONTRIBUTING.md](CONTRIBUTING.md).

## 한국어

웹 페이지처럼 마인크래프트 화면을 만드는 모드입니다. XML 마크업(`.uiml`), CSS(`.uicss`), JavaScript(`.uijs`)를 UI 팩으로 묶고,
저장하면 바로 반영되며(핫리로드) 게임 안에서 F8 로 직접 고칠 수 있습니다.

- **받기:** [GitHub Releases](https://github.com/MaGyul/Better-UI-UX/releases)
- **문서:** [위키](https://github.com/MaGyul/Better-UI-UX/wiki/Home-ko) — [빠른 시작](https://github.com/MaGyul/Better-UI-UX/wiki/Quick-Start-ko)부터 보세요
- **기여:** [기여 안내](docs/CONTRIBUTING-ko.md)

## License

[Apache License 2.0](LICENSE)

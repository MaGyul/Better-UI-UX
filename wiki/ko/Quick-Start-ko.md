[English](Quick-Start) · **한국어**

# 빠른 시작

10분쯤이면 화면 하나짜리 UI 팩을 만들어 게임에서 열고, 열어 둔 채로 고치고, 마우스로 편집해 볼 수 있다.
모드가 설치돼 있어야 하고([설치](Installation-ko)), 글 편집기가 필요하다([확장](VS-Code-Extension-ko)을 깐 VS Code 가 가장 편하다).

## 팩 폴더 만들기

**UI 팩**은 `manifest.json` 이 든 폴더다. 팩은 `mods/` 옆의 `uiuxpacks/` 에 둔다(없으면 만든다).

```
<게임 폴더>/
  mods/
  uiuxpacks/
    hello/
      manifest.json
      index.uiml
      style.uicss
```

폴더 이름이 팩 id 가 된다. 이 팩은 **`packs:hello`** 다. 이름에는 영문, 숫자, `_`, `-`, `.` 만 쓴다.

## manifest.json

```json
{
  "format": 1,
  "name": "Hello",
  "version": "1.0.0",
  "entry": "index.uiml"
}
```

`format` 은 필수이고 `1` 이어야 한다. `entry` 는 팩 id 만으로 열 때 여는 화면이다(기본이 `index.uiml` 이라 빼도 된다).
모든 키: [UI 팩 → manifest.json](UI-Packs-ko#manifestjson).

## 첫 화면

`index.uiml` — 배치:

```xml
<screen use="dim">
  <link rel="style" href="style.uicss" />

  <panel class="card" anchor="center" width="180" height="80">
    <column gap="6" width="fill" height="fill" align="center">
      <label class="title" text="Hello, Better UI/UX!" />
      <spacer height="fill" />
      <button text="닫기" onClick="close" />
    </column>
  </panel>
</screen>
```

- `<screen use="dim">` 은 뒤의 게임을 어둡게 깔고 덮는 화면이다(`blur`, `none` 도 된다).
- `<panel anchor="center">` 는 창 가운데에 놓이고, `<column>` 은 자식을 세로로 쌓는다.
- `onClick="close"` 는 내장 동작 `close` 를 실행한다. 동작 자리에는 스크립트 함수(`script:함수`)나 서버 동작(`server:buy`)도 쓸 수 있다.

`style.uicss` — 모양:

```css
panel.card {
  background: #202030E0;
  border: 1;
  border-color: #8888FF;
  padding: 8;
}

.title { color: #FFFF55; }
```

단위 없는 숫자는 GUI 픽셀이다. 색은 `#RRGGBB` 또는 `#AARRGGBB`.

## 게임에서 열기

팩은 게임을 시작할 때 찾는다. 게임을 켜 둔 채로 폴더를 만들었다면 채팅창에서:

```
/uiux packs reload
/uiux packs                 불러온 팩 목록
/uiux open packs:hello
```

목록에 `packs:hello` 가 없으면 로그에 까닭이 남는다. 대개 `manifest.json` 이 없거나 형식이 틀린 경우다.

## F8 편집과 핫리로드

**핫리로드.** 화면을 열어 둔 채 `style.uicss` 를 고치고(예: `color: #55FFFF;`) 저장하면 화면이 바로 바뀐다. `index.uiml` 도 마찬가지다.
깨진 내용을 저장하면 [오류 화면](Error-Overlay-ko)이 파일·줄·열을 보여 준다. 고쳐서 다시 저장하면 된다.

**에디터.** `config/better-uiux/config.toml` 에서 켠다.

```toml
[editor]
enabled = true
```

화면을 다시 열고 **F8** 을 누른다(또는 `/uiux edit packs:hello`). 이제:

- 왼쪽 패널의 **버튼** 같은 블록을 화면으로 끌어다 놓고,
- 요소를 끌어 옮기거나 손잡이를 당겨 크기를 바꾸고,
- 오른쪽 패널의 값을 눌러 입력한 뒤 Enter 를 누르고,
- **Ctrl+S** 로 `index.uiml` 에 저장한다(주석과 서식은 그대로). **F8** 로 닫는다.

에디터의 모든 것: [인게임 에디터](In-Game-Editor-ko).

## 명령어

| 명령 | 하는 일 |
|---|---|
| `/uiux open <id>` | 화면 열기: `packs:hello`, `packs:hello/other`, 또는 `demo` 같은 낱개 화면 id |
| `/uiux edit <id>` | 에디터를 켠 채로 화면 열기 |
| `/uiux editor` | 빈 에디터를 열고 그 안에서 화면을 고르거나 만들기 |
| `/uiux packs` / `/uiux packs reload` | 팩 목록 / 팩 다시 찾기 |
| `/uiux errors` | 최근 UI 오류를 오류 화면으로 |
| `/uiux screens` | 지금 화면의 id 와 대체 여부([바닐라 화면 대체](Replacing-Vanilla-Screens-ko)) |
| `/uiux types` | 스크립트 타입 정의 다시 만들기([VS Code 확장](VS-Code-Extension-ko)) |
| `/uiux publish <id>` | 접속한 서버로 화면이나 팩 보내기([서버 UI 동기화](Server-Sync-ko)) |

## 다음으로

- 스크립트로 동작 붙이기: [스크립트](Scripting-ko)
- 태그와 속성 익히기: [UIML 레퍼런스](UIML-Reference-ko), [내장 태그](Built-in-Tags-ko)
- 제대로 꾸미기: [UICSS 레퍼런스](UICSS-Reference-ko)
- 타이틀 화면이나 일시정지 메뉴를 내 팩으로 바꾸기: [바닐라 화면 대체](Replacing-Vanilla-Screens-ko)
- 들어 있는 데모: `/uiux open demo`, `/uiux open better_uiux:api_demo`

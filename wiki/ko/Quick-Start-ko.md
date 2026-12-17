[English](Quick-Start) · **한국어**

# 빠른 시작

10분쯤이면 화면 하나짜리 UI 팩을 만들어 게임에서 열고, 열어 둔 채로 고치고, 마우스로 편집해 볼 수 있습니다.
모드가 설치되어 있어야 하고([설치](Installation-ko)), 텍스트 편집기가 필요합니다([확장](VS-Code-Extension-ko)을 설치한 VS Code가 가장 편합니다).

## 팩 폴더 만들기

**UI 팩**은 `manifest.json`이 들어 있는 폴더입니다. 팩은 `mods/` 옆의 `uiuxpacks/`에 둡니다(없으면 만드세요).

```
<game folder>/
  mods/
  uiuxpacks/
    hello/
      manifest.json
      index.uiml
      style.uicss
```

폴더 이름이 팩 id가 됩니다. 이 팩은 **`packs:hello`**입니다. 이름에는 영문자, 숫자, `_`, `-`, `.`만 쓰세요.

## manifest.json

```json
{
  "format": 1,
  "name": "Hello",
  "version": "1.0.0",
  "entry": "index.uiml"
}
```

`format`은 필수이며 값은 `1`이어야 합니다. `entry`는 팩을 id만으로 열 때 뜨는 화면입니다(기본값이 `index.uiml`이라 생략해도 됩니다).
전체 키 목록은 [UI 팩 → manifest.json](UI-Packs-ko#manifestjson)에 있습니다.

## 첫 화면

`index.uiml` — 레이아웃:

```xml
<screen use="dim">
  <link rel="style" href="style.uicss" />

  <panel class="card" anchor="center" width="180" height="80">
    <column gap="6" width="fill" height="fill" align="center">
      <label class="title" text="Hello, Better UI/UX!" />
      <spacer height="fill" />
      <button text="Close" onClick="close" />
    </column>
  </panel>
</screen>
```

- `<screen use="dim">`은 게임 화면을 어둡게 깔고 그 위에 띄우는 전체 화면입니다(`blur`와 `none`도 쓸 수 있습니다).
- `<panel anchor="center">`는 창 가운데에 놓이고, `<column>`은 자식을 세로로 쌓습니다.
- `onClick="close"`는 내장 액션 `close`를 실행합니다. 액션으로 스크립트(`script:myFunction`)나 서버(`server:buy`)를 부를 수도 있습니다.

`style.uicss` — 스타일:

```css
panel.card {
  background: #202030E0;
  border: 1;
  border-color: #8888FF;
  padding: 8;
}

.title { color: #FFFF55; }
```

단위 없는 숫자는 GUI 픽셀입니다. 색은 `#RRGGBB` 또는 `#AARRGGBB`로 씁니다.

## 게임에서 열기

팩은 게임이 시작될 때 불러옵니다. 폴더를 만들 때 게임이 이미 켜져 있었다면 채팅창에 다음을 입력하세요.

```
/uiux packs reload
/uiux packs                 lists the packs that loaded
/uiux open packs:hello
```

목록에 `packs:hello`가 없으면 로그에 이유가 나옵니다. 대개 `manifest.json`이 없거나 형식이 잘못된 경우입니다.

## 핫 리로드와 F8로 고치기

**핫 리로드.** 화면을 열어 둔 채 `style.uicss`를 바꿔 보세요. 예를 들어 `color: #55FFFF;`로 고쳐 저장하면 화면이 바로 바뀝니다.
`index.uiml`도 마찬가지입니다. 잘못된 내용을 저장하면 [오류 화면](Error-Overlay-ko)에 파일, 줄, 열이 표시됩니다. 고쳐서 다시 저장하면 사라집니다.

**편집기.** `config/better-uiux/config.toml`에서 켭니다.

```toml
[editor]
enabled = true
```

화면을 다시 열고 **F8**을 누르세요(또는 `/uiux edit packs:hello`를 실행하세요). 이제 다음을 할 수 있습니다.

- 왼쪽 패널에서 **버튼** 같은 블록을 화면으로 끌어 놓기
- 요소를 끌어서 옮기고 핸들을 당겨 크기 조절하기
- 오른쪽 패널에서 값을 클릭해 입력하고 Enter 누르기
- **Ctrl+S**로 `index.uiml`에 저장하기(주석과 서식은 그대로 남습니다). **F8**로 닫기

편집기에 대한 자세한 내용은 [게임 내 편집기](In-Game-Editor-ko)를 보세요.

## 명령어

| 명령어 | 하는 일 |
|---|---|
| `/uiux open <id>` | 화면 열기: `packs:hello`, `packs:hello/other`, 또는 `demo` 같은 단독 화면 id |
| `/uiux edit <id>` | 편집기를 켜고 화면 열기 |
| `/uiux editor` | 빈 편집기를 열어 화면을 고르거나 새로 만들기 |
| `/uiux packs` / `/uiux packs reload` | 불러온 팩 목록 / 팩 다시 찾기 |
| `/uiux errors` | 최근 UI 오류를 오류 화면에 표시 |
| `/uiux screens` | 현재 화면의 id와 바닐라 화면 대체 여부 표시 ([바닐라 화면 대체](Replacing-Vanilla-Screens-ko)) |
| `/uiux types` | 스크립트 타입 정의 다시 쓰기 ([VS Code 확장](VS-Code-Extension-ko)) |
| `/uiux publish <id>` | 접속한 서버에 화면이나 팩 보내기 ([서버 동기화](Server-Sync-ko)) |

## 다음으로

- 스크립트로 동작 넣기: [스크립트](Scripting-ko)
- 태그와 속성 익히기: [UIML 레퍼런스](UIML-Reference-ko), [내장 태그](Built-in-Tags-ko)
- 스타일 제대로 꾸미기: [UICSS 레퍼런스](UICSS-Reference-ko)
- 타이틀 화면이나 일시 정지 메뉴를 팩으로 바꾸기: [바닐라 화면 대체](Replacing-Vanilla-Screens-ko)
- 들어 있는 데모 열어 보기: `/uiux open demo`, `/uiux open better_uiux:api_demo`

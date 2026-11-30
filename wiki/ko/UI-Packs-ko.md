[English](UI-Packs) · **한국어**

# UI 팩

화면(`.uiml`)·스타일(`.uicss`)·스크립트(`.uijs`)·이미지·번역을 작은 웹 사이트처럼 폴더 구조로 묶은 것이다.
최상위에 `manifest.json` 이 있는 폴더(또는 zip)가 팩 하나다.

```
shop/
  manifest.json
  index.uiml
  file_test.uiml
  folder_test/
    index.uiml
  assets/
    css/main.uicss
    js/main.uijs
    img/logo.png
  lang/
    en_us.json
    ko_kr.json
```

`lang/<언어>.json` 은 이 팩의 번역 문구다. 문서에서는 `{t:키}`, 스크립트에서는 `i18n.t('키')` 로 쓴다([번역](Translations-ko)).

예전 방식(`config/better-uiux/ui/` 에 하위 폴더 없이 `<id>.uiml` 을 두는 것)도 팩과 함께 그대로 쓸 수 있다.

## 팩 구조와 id

팩마다 `<네임스페이스>:<이름>` 꼴의 id 가 있다. 네임스페이스를 보면 팩이 어디서 왔는지 알 수 있다.

| 방식 | 위치 | 팩 id | 편집 / 핫리로드 |
|---|---|---|---|
| 폴더 | `<게임 폴더>/uiuxpacks/<폴더>/` | `packs:<폴더>` | 된다 |
| zip | `<게임 폴더>/uiuxpacks/<이름>.zip` | `packs:<이름>` | 읽기 전용 |
| 모드 | 모드 리소스의 `uiux/<폴더>/` | `<modid>:<폴더>` | jar 안이면 읽기 전용, 리소스가 폴더인 개발 환경이면 된다 |
| 서버 | 접속한 서버가 보낸 팩([서버 UI 동기화](Server-Sync-ko)) | `server:<폴더>`, 또는 내게 없는 팩의 원래 id | 읽기 전용, 접속 중에만. 서버만 열 수 있다 |

## 팩을 두는 곳

- 어느 방식이든 `manifest.json` 부터 읽는다. 없거나 형식이 틀리면 그 폴더/zip 은 불러오지 않고 로그에 까닭을 남긴다.
- zip 은 `manifest.json` 이 최상위에 있어도 되고, 폴더째 압축해 최상위 폴더 하나 안에 있어도 된다.
- 팩 이름(폴더 이름, zip 은 `.zip` 을 뗀 이름)에는 영문, 숫자, `_`, `-`, `.` 만 쓸 수 있다. 같은 이름의 폴더와 zip 이 있으면 폴더를 쓴다.
- `packs` 와 `server` 는 예약된 네임스페이스라, 모드 id 가 `packs` 나 `server` 인 모드의 팩은 불러오지 않는다.
- 팩은 게임을 시작할 때 찾는다. 실행 중에 넣거나 뺐으면 `/uiux packs reload`. 불러온 팩은 `/uiux packs` 로 본다.

## 화면 열기

```
/uiux open packs:shop                     manifest 의 entry (기본 index.uiml)
/uiux open packs:shop/file_test.uiml      팩 안의 파일
/uiux open packs:shop/file_test           .uiml 은 생략할 수 있다
/uiux open packs:shop/folder_test         폴더면 그 안의 index.uiml
/uiux open mymod:shop/pages/buy.uiml      모드에 든 팩
/uiux edit packs:shop                     에디터로 열기
```

Java: `UiApi.open("packs:shop/pages/buy.uiml")`. `UiApi.onDocumentOpened` 에 넘어오는 문서 id 는 정규화된 형태다
(`packs:shop` → `packs:shop/index`, `packs:shop/folder_test` → `packs:shop/folder_test/index`).

서버는 플레이어에게 팩 화면을 열어 줄 수 있고(`/serverui open <플레이어> packs:shop`), 폴더 팩은 `/uiux publish packs:<팩>` 으로 서버에 발행할 수 있다.
[서버 UI 동기화](Server-Sync-ko).

## manifest.json

```json
{
  "format": 1,
  "name": "Shop UI",
  "version": "1.0.0",
  "description": "상점 화면 모음",
  "entry": "index.uiml",
  "styles": ["assets/css/base.uicss"],
  "hud": ["hud/main.uiml"],
  "dependencies": ["packs:common"]
}
```

| 키 | 뜻 |
|---|---|
| `format` | **필수.** 지금은 `1`. 다르면 팩을 불러오지 않는다 |
| `name` `version` `description` | `/uiux packs` 에 보이는 정보. `name` 과 `description` 에는 `{t:키}` 를 쓸 수 있다 |
| `entry` | `<ns>:<팩>` 만 썼을 때 여는 화면. 기본 `index.uiml` |
| `styles` | 이 팩의 **모든 화면**에 깔리는 스타일시트(팩 루트 기준). 문서의 `<link>`/`<style>` 보다 우선순위가 낮다 |
| `hud` | HUD 로 켤 화면들. `config.toml` 의 `[hud] ids` 와 합쳐진다([HUD](HUD-ko)) |
| `dependencies` | 이 팩이 참조할 수 있는 다른 팩. 없는 팩이 적혀 있으면 경고만 남긴다 |

모르는 키는 무시한다. 값의 형식이 틀리면(문자열 자리에 숫자 등) 그 키만 기본값으로 두고 경고를 남긴다.
바닐라 화면 대체용 키는 [바닐라 화면 대체](Replacing-Vanilla-Screens-ko#manifestjson-에서-정하기)에 있다.

## 팩 안 경로

`<link href>`, `@import`, `<include src>`, `<import src>`, `<script src>`, 이미지·영상 주소(`<image src>`, `url(...)`)에 같은 규칙을 쓴다.

| 형태 | 기준 |
|---|---|
| `main.uicss`, `../assets/css/main.uicss` | **그 참조가 적힌 파일**의 폴더 |
| `/assets/css/main.uicss` | 팩 루트 |
| `packs:common/theme.uicss` | 다른 팩. 자기 팩이거나 `dependencies` 에 적은 팩만 된다 |

- 스타일시트 안의 `url()` 과 `@import` 는 그 시트 기준이고, include 한 조각이나 import 한 컴포넌트 안의 참조는 그 파일 기준이다
  (그 안의 `<import src>` 와 `<style>` 의 `@import` 도). 조각이 직접 적은 파일 참조(`<link href>`, `<script src>`, `<import src>`,
  `<style>` 의 `@import`)는 조각의 팩이 `dependencies` 에 적은 팩도 쓸 수 있다. include 하는 문서가 `${매개변수}` 로 넘긴 값은 언제나
  include 한 (본) 문서와 그 팩의 `dependencies` 기준으로만 풀린다. 그래서 서버 팩이 매개변수로 클라이언트의 로컬 조각에 다른 로컬 파일을 읽게 할 수 없다.
- 팩 밖으로 나가는 경로(`../../x`)와 선언하지 않은 팩 참조는 "찾을 수 없습니다" 경고가 된다.
- 경로에는 영문, 숫자, `_`, `-`, `.`, 공백, `/` 만 쓸 수 있다.

### 이미지와 영상

```xml
<image src="assets/img/logo.png"/>                 <!-- 팩 안의 파일 -->
<panel style="background-image: url('/assets/img/bg.png')"/>
<image src="minecraft:textures/block/dirt.png"/>   <!-- 콜론이 있으면 게임 텍스처 -->
<image src="file:demo.png"/>                       <!-- config/better-uiux/images -->
```

- 팩 안에서는 **상대 경로만** 팩 파일로 본다. `네임스페이스:경로` 는 팩 문서에서도 게임 텍스처다.
- 형식과 상한은 외부 이미지·영상과 같다([이미지·영상·소리](Images-Video-Audio-ko)). 폴더 팩의 이미지는 고치면 다시 불러온다.
- `{바인딩}` 이나 `${매개변수}` 가 든 주소는 팩 경로로 바꾸지 않는다. include 에 이미지 주소를 매개변수로 넘길 때는 `/` 로 시작하는 팩 루트 기준 경로가 안전하다
  (매개변수 값은 include 한 문서 기준으로 풀린다).

## 편집과 핫리로드

- 폴더 팩(과 개발 환경의 모드 팩)은 하위 폴더까지 감시해서 파일이 바뀌면 바로 다시 읽는다. zip/jar 안의 팩은 감시하지 않는다.
  열린 화면은 다른 팩에서 가져온 파일(`dependencies` 팩의 include·컴포넌트·스타일시트)이 바뀌어도 다시 읽는다.
- 에디터는 화면과 `<link>` 스타일시트를 팩 안의 파일에 저장한다. zip/jar 팩도 열어 볼 수는 있지만 저장은 읽기 전용이라 거절된다.
- 에디터의 **File** 메뉴는 같은 팩의 화면을 보여 주고, 새 화면은 팩 루트에 만든다. 빈 에디터(`/uiux editor`)에서는 모든 팩의 화면을 고를 수 있다.
- 이미지 칸의 후보에는 팩 안의 이미지가 `/경로` 로 나온다.

## 팩의 스크립트

`<script src>` 도 위의 경로 규칙을 따른다. 스크립트는 `[scripting] enabled = true` 일 때만 실행되고, 팩이라고 권한이 늘지는 않는다([스크립트](Scripting-ko)).
서버가 연 화면에서는 그 설정 대신 **그 서버의 스크립트를 허용했는지**(접속할 때 뜨는 확인 창)로 정해진다([서버 UI 동기화](Server-Sync-ko#스크립트-동의)).

`<mc-viewer>` 의 `world.loadStructure('이름')` 도 같은 규칙으로 **팩 안의 구조물 파일(`.nbt`)** 을 찾는다: `'hut'`(그 화면의 폴더),
`'/structures/house'`(팩 루트), `'packs:common/structures/tower'`(`dependencies` 에 적은 팩). `.nbt` 는 생략할 수 있다. 팩에 없는 단순한 이름은
`config/better-uiux/structures` 와 기본 제공 구조물에서 찾는다. 서버가 보내는 팩에는 `.nbt` 가 실리지 않는다. [mc-viewer](MC-Viewer-ko).

## 모드에서 팩 넣기

```
src/main/resources/
  uiux/
    shop/
      manifest.json
      index.uiml
```

모드 id 가 `mymod` 면 `mymod:shop` 으로 연다. 한 모드가 팩 여러 개(`uiux/<폴더>` 여러 개)를 가질 수 있다. Fabric 과 NeoForge 모두 된다.
자세한 것은 [Java API](Java-API-ko).

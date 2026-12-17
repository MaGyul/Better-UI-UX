[English](UI-Packs) · **한국어**

# UI 팩

UI 팩은 화면(`.uiml`), 스타일시트(`.uicss`), 스크립트(`.uijs`), 이미지, 번역을 작은 웹사이트처럼 한 폴더 트리에 묶은 것입니다.
루트에 `manifest.json`이 있는 폴더(또는 zip)는 모두 팩입니다.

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

`lang/<language>.json`에는 팩의 번역 문자열이 들어갑니다. 문서에서는 `{t:key}`, 스크립트에서는 `i18n.t('key')`로 씁니다([번역](Translations-ko)).

예전 방식인 `config/better-uiux/ui/` 안의 단독 `<id>.uiml` 파일(하위 폴더 없음)도 팩과 함께 계속 동작합니다.

## 팩 종류와 id

모든 팩에는 `<namespace>:<name>` 형태의 id가 있습니다. 네임스페이스는 팩이 어디서 왔는지 알려 줍니다.

| 종류 | 위치 | 팩 id | 편집 / 핫 리로드 |
|---|---|---|---|
| 폴더 | `<game folder>/uiuxpacks/<folder>/` | `packs:<folder>` | 가능 |
| Zip | `<game folder>/uiuxpacks/<name>.zip` | `packs:<name>` | 읽기 전용 |
| 모드 | 모드 리소스 안의 `uiux/<folder>/` | `<modid>:<folder>` | jar 안에서는 읽기 전용, 리소스가 폴더인 개발 환경에서는 편집 가능 |
| 서버 | 접속한 서버가 보낸 팩 ([서버 동기화](Server-Sync-ko)) | `server:<folder>`, 또는 내게 없는 팩이면 원래 id | 읽기 전용, 접속해 있는 동안만. 서버만 열 수 있음 |

## 팩을 두는 곳

- 어떤 종류든 팩은 `manifest.json`부터 읽습니다. 이 파일이 없거나 형식이 잘못되면 그 폴더나 zip은 불러오지 않고, 로그에 이유를 남깁니다.
- zip은 `manifest.json`이 맨 위에 있어도 되고, 최상위 폴더 하나 안에 있어도 됩니다(폴더째 압축한 경우).
- 팩 이름(폴더 이름, 또는 `.zip`을 뺀 zip 이름)에는 영문자, 숫자, `_`, `-`, `.`만 쓸 수 있습니다. 폴더와 zip의 이름이 같으면 폴더가 이깁니다.
- `packs`와 `server`는 예약된 네임스페이스입니다. 모드 id가 `packs`나 `server`인 모드의 팩은 불러오지 않습니다.
- 팩은 게임이 시작될 때 찾습니다. 게임 실행 중에 팩을 넣거나 뺐다면 `/uiux packs reload`를 쓰세요. `/uiux packs`는 지금 불러온 팩 목록을 보여 줍니다.

## 화면 열기

```
/uiux open packs:shop                     the manifest's entry (index.uiml by default)
/uiux open packs:shop/file_test.uiml      a file in the pack
/uiux open packs:shop/file_test           .uiml can be left out
/uiux open packs:shop/folder_test         a folder opens its index.uiml
/uiux open mymod:shop/pages/buy.uiml      a pack shipped in a mod
/uiux edit packs:shop                     open in the editor
```

Java에서는 `UiApi.open("packs:shop/pages/buy.uiml")`입니다. `UiApi.onDocumentOpened`에 넘어오는 문서 id는 정규화된 형태입니다(`packs:shop` → `packs:shop/index`, `packs:shop/folder_test` → `packs:shop/folder_test/index`).

서버는 플레이어에게 팩 화면을 열어 줄 수 있고(`/serverui open <player> packs:shop`), 폴더 팩은 `/uiux publish packs:<pack>`으로 서버에 게시할 수 있습니다. [서버 동기화](Server-Sync-ko)를 보세요.

## manifest.json

```json
{
  "format": 1,
  "name": "Shop UI",
  "version": "1.0.0",
  "description": "Shop screens",
  "entry": "index.uiml",
  "styles": ["assets/css/base.uicss"],
  "hud": ["hud/main.uiml"],
  "dependencies": ["packs:common"]
}
```

| 키 | 의미 |
|---|---|
| `format` | **필수.** 지금은 `1`입니다. 다른 값이면 팩을 불러오지 않습니다. |
| `name`, `version`, `description` | `/uiux packs`에 표시됩니다. `name`과 `description`에는 `{t:key}`를 쓸 수 있습니다. |
| `entry` | `<ns>:<pack>`만으로 열 때 뜨는 화면. 기본값은 `index.uiml`입니다. |
| `styles` | 팩의 **모든 화면**에 적용할 스타일시트(팩 루트 기준 경로). 문서 자신의 `<link>`, `<style>`보다 우선순위가 낮습니다. |
| `hud` | HUD로 그릴 화면. `config.toml`의 `[hud] ids`와 합쳐집니다([HUD](HUD-ko)). |
| `dependencies` | 이 팩이 참조할 수 있는 다른 팩. 없는 팩이 있으면 경고만 남깁니다. |

모르는 키는 무시합니다. 타입이 틀린 값(문자열 자리에 숫자 등)은 경고를 남기고 그 키의 기본값을 씁니다.
바닐라 화면을 대체하는 키는 [바닐라 화면 대체](Replacing-Vanilla-Screens-ko#manifestjson에서-화면-선택하기)에서 설명합니다.

## 팩 안의 경로

`<link href>`, `@import`, `<include src>`, `<import src>`, `<script src>`, 그리고 이미지나 영상 주소(`<image src>`, `url(...)`)에 모두 같은 규칙이 적용됩니다.

| 형식 | 기준 위치 |
|---|---|
| `main.uicss`, `../assets/css/main.uicss` | **참조를 쓴 파일**이 있는 폴더 |
| `/assets/css/main.uicss` | 팩 루트 |
| `packs:common/theme.uicss` | 다른 팩 — 자기 팩이거나 `dependencies`에 적은 팩만 |

- 스타일시트 안의 `url()`과 `@import`는 그 스타일시트 기준입니다. include한 조각이나 import한 컴포넌트 안의 참조는 그 파일 기준입니다(그 파일의 `<import src>`와 `<style>` 안 `@import`도 마찬가지).
  조각이 직접 쓴 파일 참조(`<link href>`, `<script src>`, `<import src>`, `<style>`의 `@import`)는 조각이 속한 팩의 `dependencies`에 있는 팩도 쓸 수 있습니다.
  반면 포함하는 문서가 `${parameter}`로 넘기는 값은 항상 포함하는 (메인) 문서와 그 팩의 `dependencies` 기준으로만 해석합니다. 그래서 서버 팩이 매개변수를 이용해 클라이언트의 로컬 조각이 다른 로컬 파일을 불러오게 만들 수는 없습니다.
- 팩 밖으로 나가는 경로(`../../x`)나 선언하지 않은 팩을 가리키는 경로는 "찾을 수 없음" 경고가 납니다.
- 경로에는 영문자, 숫자, `_`, `-`, `.`, 공백, `/`를 쓸 수 있습니다.

### 이미지와 영상

```xml
<image src="assets/img/logo.png"/>                 <!-- a file in the pack -->
<panel style="background-image: url('/assets/img/bg.png')"/>
<image src="minecraft:textures/block/dirt.png"/>   <!-- with a colon: a game texture -->
<image src="file:demo.png"/>                       <!-- config/better-uiux/images -->
```

- 팩 안에서 팩 파일을 가리키는 것은 **경로 형식**뿐입니다. `namespace:path`는 팩 문서 안에서도 게임 텍스처를 뜻합니다.
- 형식과 크기 제한은 외부 이미지·영상과 같습니다([이미지·영상·소리](Images-Video-Audio-ko)). 폴더 안의 이미지는 바뀌면 다시 불러옵니다.
- `{binding}`이나 `${parameter}`가 들어간 주소는 팩 경로로 바꿔 쓰지 않습니다. include에 이미지 주소를 매개변수로 넘길 때는 `/`로 시작하는 루트 경로를 쓰는 편이 좋습니다(매개변수 값은 포함하는 문서 기준이기 때문입니다).

## 편집과 핫 리로드

- 폴더 팩(개발 환경의 모드 팩 포함)은 하위 폴더까지 지켜보다가 파일이 바뀌면 바로 다시 불러옵니다. zip이나 jar 안의 팩은 지켜보지 않습니다.
  열린 화면이 다른 팩에서 가져온 파일(`dependencies` 팩의 include, 컴포넌트, 스타일시트)이 바뀌어도 그 화면을 다시 불러옵니다.
- 편집기는 화면과 그 화면의 `<link>` 스타일시트를 팩 안에 다시 저장합니다. zip과 jar 팩도 편집기로 열 수는 있지만 읽기 전용이라 저장은 거부됩니다.
- 편집기의 **File** 메뉴에는 같은 팩의 화면이 나오고, 새 화면은 팩 루트에 만들어집니다. 빈 편집기(`/uiux editor`)에는 모든 팩의 화면이 나옵니다.
- 이미지 입력칸에서는 팩 안의 이미지를 `/path` 형태로 추천합니다.

## 팩 안의 스크립트

`<script src>`도 같은 경로 규칙을 따릅니다. 스크립트는 `[scripting] enabled = true`일 때만 실행되며, 팩 안에 있다고 해서 권한이 더 생기지는 않습니다([스크립트](Scripting-ko)).
서버가 연 화면에서는 대신 **그 서버의 스크립트를 허용했는지**가 기준입니다(접속할 때 뜨는 확인 창 — [서버 동기화](Server-Sync-ko#스크립트-동의) 참고).

`<mc-viewer>`의 `world.loadStructure('name')`도 같은 규칙으로 **팩 안의 구조물 파일(`.nbt`)**을 찾습니다. `'hut'`(화면이 있는 폴더),
`'/structures/house'`(팩 루트), `'packs:common/structures/tower'`(`dependencies`에 있는 팩) 식입니다. `.nbt`는 생략할 수 있습니다. 팩에서 찾지 못한 단순한 이름은
`config/better-uiux/structures`와 내장 구조물에서 찾습니다. 서버가 보낸 팩에는 `.nbt` 파일이 들어 있지 않습니다. [MC Viewer](MC-Viewer-ko)를 보세요.

## 모드에 팩 넣어 배포하기

```
src/main/resources/
  uiux/
    shop/
      manifest.json
      index.uiml
```

모드 id가 `mymod`라면 `mymod:shop`으로 엽니다. 모드 하나에 팩을 여러 개(`uiux/<folder>` 디렉터리 여러 개) 넣을 수 있습니다. Fabric과 NeoForge 모두에서 동작합니다.
자세한 내용은 [Java API](Java-API-ko)에 있습니다.

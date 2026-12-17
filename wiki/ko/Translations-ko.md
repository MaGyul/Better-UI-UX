[English](Translations) · **한국어**

# 번역

플레이어가 보는 글자는 실제 문장 대신 **번역 키**로 적고, 게임의 현재 언어에서 찾아 보여 줍니다.
그 언어에 문자열이 없으면 `en_us` 문자열을 쓰고, 거기에도 없으면 키를 그대로 보여 줍니다.

## 언어 파일

| 무엇 | 위치 |
|---|---|
| UI 팩의 문자열 | 팩 루트의 `manifest.json` 옆 `lang/<language>.json`([UI 팩](UI-Packs-ko)) |
| `config/better-uiux/ui`에 따로 둔 화면의 문자열 | `config/better-uiux/ui/lang/<language>.json` |
| 모드의 문자열 | 여느 마인크래프트 모드처럼 모드 안의 `assets/<namespace>/lang/<language>.json` |

형식은 마인크래프트 lang 파일과 같습니다. 키 → 문자열로 된 평평한 JSON 객체 하나입니다. 파일 이름은 게임의 언어 코드
(`en_us`, `ko_kr`, `ja_jp` 등)입니다.

```json
{
  "shop.title": "Shop",
  "shop.coins": "{coins} coins",
  "shop.bought": "Bought %s × %s"
}
```

- 자리표시자: `%s`(순서대로), `%1$s`(위치 지정), `%%`(퍼센트 기호 그대로). 인수는 스크립트의 `i18n.t`(Java에서는 `I18n.tr`)에서 옵니다.
  인수가 없는 자리표시자는 그대로 둡니다.
- Better UI/UX 자체 문자열(`better_uiux.*`)은 영어와 한국어로 들어 있습니다. 리소스 팩으로 덮어쓰거나
  `assets/better_uiux/lang/<language>.json`으로 새 언어를 추가할 수 있습니다.
- 폴더 팩의 lang 파일을 고치면 그 파일을 쓰는 화면을 다시 읽습니다(핫 리로드).

## 문서에서: {t:key}

`{t:key}`는 `.uiml`에서 글자를 받는 곳이면 어디서나 됩니다: `text`, `title`, `placeholder`, `tooltip`, `options`, 요소 본문, CSS의 `content`.

```xml
<screen>
  <label text="{t:shop.title}" />
  <label text="{t:shop.coins}" />
  <select options="{t:color.red},{t:color.blue}" values="red,blue" value="red" />
  <button text="{t:menu.options}" />
</screen>
```

찾는 순서:

1. 문서가 든 팩(또는 ui 폴더): `lang/<현재 언어>.json`, 그다음 `lang/en_us.json`
2. 게임의 언어 표: 바닐라 키, 다른 모드의 키, 리소스 팩(그래서 `{t:menu.options}`는 게임의 "설정..."이 됩니다)
3. Better UI/UX 자체 문자열
4. 그래도 없으면 키를 보여 줍니다

- 번역을 먼저 하고 `{name}` 바인딩을 채웁니다. 문자열에 값을 넣으려면 문자열 안에 `{name}`을 쓰세요(`"shop.coins": "{coins} coins"`).
  `{t:key}` 자체는 인수를 받지 않습니다. 키에는 문자, 숫자, `_`, `.`, `-`만 쓸 수 있습니다.
- `<include>`한 조각 안의 `{t:key}`는 **포함하는** 문서가 든 팩의 언어 파일에서 찾습니다. `dependencies`에 적은 팩의 언어 파일은
  찾지 않습니다.
- `<select>`에서 `options`는 보이는 이름이고 `values`는 각각의 값입니다. `value` 속성과 `onChange`가 받는 값은 `values`에서 오므로
  언어가 바뀌어도 그대로입니다. `values`가 없으면 이름이 곧 값입니다.
- `manifest.json`의 `name`과 `description`에도 `{t:key}`를 쓸 수 있습니다(`/uiux packs`에서 번역됨).
- 플레이어가 게임 언어를 바꾸면 열린 화면이 바로 새 언어로 다시 그려집니다.

## 스크립트에서: i18n.t

`i18n.t(key, ...args)`는 모든 스크립트에 있는 전역 함수입니다.

```js
document.querySelector('#status').textContent = i18n.t('shop.bought', itemName, count);
```

문서의 `{t:key}`와 같은 순서로 키를 찾고, `%s` 자리표시자를 인수로 채웁니다(최대 16개, 문자열로 바꿈).
모르는 키는 키를 그대로 돌려줍니다. 인수가 필요 없다면 `textContent`에 `'{t:shop.title}'`을 넣어도 문서 글자처럼 번역됩니다.

`uiux:text`의 텍스트(서식 있는 텍스트, 번역 컴포넌트)는 [스크립트 모듈](Script-Modules-ko#uiuxtext)에서 설명합니다.

## 서버 팩

서버가 팩을 보낼 때([서버 동기화](Server-Sync-ko)) 번들에는 `lang` 폴더 바로 아래의 `<language>.json` 파일이 들어갑니다
(`server-ui/lang/ko_kr.json`, `server-ui/<pack>/lang/en_us.json`). `manifest.json` 말고 다른 JSON 파일은 보내지 않습니다.

번역은 언제나 **클라이언트**의 언어로 합니다. 서버가 `StateSet`으로 보내는 값은 완성된 글자라 번역하지 않으므로,
번역이 필요한 글자는 상태 값이 아니라 문서에 `{t:key}`로 적으세요.

## Java에서

모드는 `dev.magyul.betteruiux.core.i18n.I18n`을 씁니다. `I18n.tr(key, args...)`는 현재 언어로 번역하고, `I18n.msg(key, args...)`는 키와 인수를 담아
받는 쪽에서 번역하게 합니다. 서버가 클라이언트에 보내는 메시지(게시 결과, `/serverui` 응답)는 키로 전달되어 클라이언트에서 번역되며,
모드가 없는 클라이언트와 서버 콘솔에는 영어로 나옵니다. 관리자가 `config.toml`에 적은 문자열은 그대로 보냅니다. [Java API](Java-API-ko)를 보세요.

## 알려진 한계

- 문서를 읽는 중에 나온 경고(스타일시트, include, manifest)는 그때의 언어로 만들어집니다. 언어를 바꾼 뒤 새 언어로 보려면 화면을 다시 여세요.
- Java에서 `setText`로 채운 화면 글자(스크립트 허용 확인 창 등)는 화면을 연 때의 언어로 남습니다.
- `<mc-viewer>`의 오류 메시지(`err.message`)는 클라이언트 언어에 따라 다르므로 스크립트에서 비교하지 마세요.
- 새로 만들어진 `config.toml`의 설명 주석은 한국어입니다.

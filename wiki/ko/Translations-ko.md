[English](Translations) · **한국어**

# 번역

사용자에게 보이는 문구는 글자를 직접 적지 않고 **번역 키**로 적고, 게임의 지금 언어로 찾는다.
그 언어에 문구가 없으면 `en_us` 문구를, 거기에도 없으면 키를 그대로 보여 준다.

## 언어 파일

| 무엇 | 위치 |
|---|---|
| UI 팩의 문구 | 팩 루트의 `lang/<언어>.json`(`manifest.json` 옆, [UI 팩](UI-Packs-ko)) |
| `config/better-uiux/ui` 에 둔 낱개 화면의 문구 | `config/better-uiux/ui/lang/<언어>.json` |
| 모드의 문구 | 여느 마인크래프트 모드처럼 모드 안의 `assets/<이름공간>/lang/<언어>.json` |

형식은 마인크래프트 lang 파일과 같다. 키 → 문구인 평평한 JSON 객체 하나다. 파일 이름은 게임의 언어 코드(`en_us`, `ko_kr`, `ja_jp` ...)다.

```json
{
  "shop.title": "상점",
  "shop.coins": "코인 {coins}개",
  "shop.bought": "%s 을(를) %s개 샀다"
}
```

- 자리 표시: `%s`(차례대로), `%1$s`(자리 지정), `%%`(퍼센트 글자). 인자는 스크립트의 `i18n.t`(Java 는 `I18n.tr`)가 넣는다.
  인자가 모자란 자리는 그대로 남는다.
- Better UI/UX 자체의 문구(`better_uiux.*`)는 영어와 한국어가 들어 있다. 리소스팩의 `assets/better_uiux/lang/<언어>.json` 으로 덮어쓰거나
  다른 언어를 더할 수 있다.
- 폴더 팩의 언어 파일을 고치면 그 파일을 쓰는 화면을 다시 읽는다(핫리로드).

## 문서에서: {t:키}

`.uiml` 에서 글자가 들어가는 곳이면 어디든 쓴다: `text`, `title`, `placeholder`, `tooltip`, `options`, 요소 본문, CSS 의 `content`.

```xml
<screen>
  <label text="{t:shop.title}" />
  <label text="{t:shop.coins}" />
  <select options="{t:color.red},{t:color.blue}" values="red,blue" value="red" />
  <button text="{t:menu.options}" />
</screen>
```

찾는 순서:

1. 그 문서가 속한 팩(또는 ui 폴더)의 `lang/<지금 언어>.json`, 그다음 `lang/en_us.json`
2. 게임의 언어 테이블: 바닐라 키, 다른 모드의 키, 리소스팩(그래서 `{t:menu.options}` 는 게임의 "설정..." 문구가 된다)
3. Better UI/UX 자체의 문구
4. 어디에도 없으면 키를 그대로 보여 준다

- 번역을 먼저 하고 그 결과에 `{이름}` 바인딩을 채운다. 문구에 값을 넣으려면 문구 안에 `{이름}` 을 쓴다(`"shop.coins": "코인 {coins}개"`).
  `{t:키}` 자체에는 인자를 줄 수 없다. 키에는 영문자, 숫자, `_`, `.`, `-` 만 쓸 수 있다.
- `<include>` 한 조각 안의 `{t:키}` 는 **include 한 쪽** 문서가 속한 팩의 언어 파일에서 찾는다. `dependencies` 에 적은 팩의 언어 파일은 보지 않는다.
- `<select>` 에서 `options` 는 보여 줄 문구, `values` 는 문구마다의 값이다. `value` 속성과 `onChange` 로 넘어가는 값은 `values` 의 것이라
  언어가 바뀌어도 그대로다. `values` 가 없으면 문구가 곧 값이다.
- `manifest.json` 의 `name`, `description` 에도 `{t:키}` 를 쓸 수 있다(`/uiux packs` 에 번역되어 나온다).
- 게임 언어를 바꾸면 열려 있는 화면도 바로 새 언어로 다시 그려진다.

## 스크립트에서: i18n.t

`i18n.t(키, ...인자)` 는 모든 스크립트에 있는 전역이다.

```js
document.querySelector('#status').textContent = i18n.t('shop.bought', itemName, count);
```

문서의 `{t:키}` 와 같은 순서로 찾고 `%s` 자리에 인자(16개까지, 문자열로 바꿔서)를 넣어 돌려준다. 모르는 키면 키를 그대로 돌려준다.
인자가 필요 없으면 `textContent` 에 `'{t:shop.title}'` 을 그대로 넣어도 문서 글자처럼 번역된다.

서식 있는 글자, 번역 컴포넌트를 다루는 `uiux:text` 는 [스크립트 모듈](Script-Modules-ko#uiuxtext)에 있다.

## 서버가 보내는 팩

서버가 팩을 보낼 때([서버 동기화](Server-Sync-ko)) 번들에는 `lang` 폴더 바로 아래의 `<언어>.json` 이 실린다
(`server-ui/lang/ko_kr.json`, `server-ui/<팩>/lang/en_us.json`). 그 밖의 JSON 은 `manifest.json` 만 실린다.

번역은 언제나 **클라이언트의 언어**로 한다. 서버가 `StateSet` 으로 보낸 값은 이미 완성된 글자라 번역되지 않으므로,
번역이 필요한 문구는 상태 값이 아니라 문서에 `{t:키}` 로 적는다.

## Java 에서

모드는 `dev.magyul.betteruiux.core.i18n.I18n` 을 쓴다. `I18n.tr(키, 인자...)` 는 지금 언어로 번역하고, `I18n.msg(키, 인자...)` 는 키와 인자를 담아
받는 쪽이 번역하게 한다. 서버가 클라이언트에 보내는 문구(발행 결과, `/serverui` 답)는 키로 가서 클라이언트가 번역하고,
모드가 없는 클라이언트와 서버 콘솔에는 영어 문구가 보인다. 관리자가 `config.toml` 에 적은 문구는 그대로 보낸다. 자세한 것은 [Java API](Java-API-ko).

## 알려진 한계

- 문서를 읽을 때 생긴 경고(스타일시트, include, manifest)는 그때의 언어로 만들어진다. 언어를 바꾼 뒤에는 화면을 다시 열어야 새 언어로 보인다.
- 화면이 Java 에서 `setText` 로 채운 문구(스크립트 동의 창 등)는 화면을 연 시점의 언어로 남는다.
- `<mc-viewer>` 의 오류 문구(`err.message`)는 클라이언트 언어에 따라 달라진다. 스크립트에서 문구를 비교하지 말 것.
- 처음 만들어지는 `config.toml` 의 설명 주석은 한국어다.

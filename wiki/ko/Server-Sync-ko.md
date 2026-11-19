[English](Server-Sync) · **한국어**

# 서버 UI 동기화

Better UI/UX 가 있는 서버는 플레이어에게 화면과 UI 팩을 내려보내고, 화면을 열고, 값을 넣어 주고, 버튼 클릭을 받을 수 있다.
이 문서는 서버 관리자와 팩 제작자를 위한 것이다.

- 서버 기능은 이 모드가 **양쪽에 모두** 있을 때만 켜진다. 한쪽에만 있으면 접속과 로컬 기능은 그대로이고 서버 기능만 꺼진다.
- 통신은 `better_uiux:sync` 채널을 쓴다(NeoForge 에서는 optional 채널이라 모드 없는 클라이언트도 접속할 수 있다). 프로토콜 버전(지금 2)이 다르면 서버 기능은 꺼진 채로 둔다.

## 화면·팩 배포

서버의 `config/better-uiux/server-ui/` 에 `*.uiml`, `*.uicss`, 이미지 등을 둔다. 이 폴더가 **번들**이고, 서버가 시작할 때 읽는다.
폴더 안의 파일 하나하나는 평면 화면이다. `server-ui/shop.uiml` 의 id 는 `shop` 이다.

번들은 매니페스트(경로·sha256·크기)로 관리된다. 클라이언트는 **바뀐 파일만** 받아 `config/better-uiux/server-cache/<서버 주소>/files/` 에 두므로 다시 접속할 때 빠르다.

- 넣을 수 있는 형식: `uiml`, `uicss`, `uijs`, `png`, `jpg`, `jpeg`, `gif`, 영상(`mp4`, `m4v`, `mov`, `webm`, `mkv`, `avi`), 소리(`ogg`, `oga`, `opus`, `mp3`, `m4a`, `aac`, `wav`, `flac`).
  json 은 팩의 `manifest.json` 과 언어 파일(`lang/<언어>.json`, [번역](Translations-ko))만 된다. 그 밖의 파일은 서버 로그에 경고를 남기고 건너뛴다.
- 경로에는 `..`, 맨 앞의 `/`, `\`, `:` 를 쓸 수 없다. 경로의 각 부분에는 영문, 숫자, `_`, `-`, `.`, 공백만 쓴다.

### UI 팩

[UI 팩](UI-Packs-ko)도 배포할 수 있다. 팩 안의 상대 경로(스타일, include, 스크립트, **이미지**)가 로컬에서와 똑같이 동작한다.

| 서버에 둔 곳 | 클라이언트에서의 id | 받는 조건 |
|---|---|---|
| `config/better-uiux/server-ui/<폴더>/manifest.json` | `server:<폴더>` | 항상 |
| `config/better-uiux/server-ui/<이름>.zip` | `server:<이름>` (서버가 풀어서 보낸다) | 항상 |
| 서버 게임 폴더의 `uiuxpacks/<폴더 또는 zip>` | `packs:<이름>` (원래 id) | 클라이언트에 그 id 의 팩이 **없을 때만** |
| 서버 모드의 `uiux/<폴더>` | `<modid>:<폴더>` (원래 id) | 클라이언트에 그 id 의 팩이 **없을 때만** |

- `uiuxpacks/` 와 모드 팩은 **팩 id 로만 비교한다.** 클라이언트에 같은 id 의 팩이 있으면 내용이나 버전이 달라도 받지 않고 자기 것을 쓴다.
  서버의 내용으로 맞추고 싶으면 그 팩을 `server-ui/<폴더>/` 에 두면 된다(`server:<폴더>` 는 항상 받는다).
- 이 모드 자신의 팩(`better_uiux:…`)은 배포하지 않는다. 서버 UI 를 쓰는 클라이언트는 이미 가지고 있다.
- `[server] sharePacks = false` 면 `uiuxpacks/` 와 모드 팩을 배포하지 않는다. `server-ui/` 의 팩은 이와 상관없이 배포된다.
- `manifest.json` 이 틀린 팩은 배포하지 않는다(서버 로그를 본다). `server-ui/_packs` 는 예약된 폴더 이름이라 쓸 수 없다.
- 서버가 보낸 팩은 클라이언트에서 **읽기 전용**이고 접속 중에만 쓰인다. `/uiux open` 으로는 열 수 없고 서버만 열 수 있다. manifest 의 `hud` 는 무시한다(서버에 접속한 것만으로 HUD 가 생기지 않는다).
- 서버가 보낸 팩의 `dependencies` 는 같은 서버가 배포한 팩만 가리킬 수 있다.

### 상한

| 상한 | 값 |
|---|---|
| 번들의 파일 수 | 256개 |
| 번들 합계 | 16MB |
| 파일 하나 | 8MB |

`server-ui/` 와 함께 보내는 팩을 합쳐서 센다. 상한을 넘기는 팩은 반쯤 싣지 않고 **통째로 빠지며**, 어느 팩이 빠졌는지 서버 로그에 남는다.
파일은 16KB 조각으로 틱마다 8개씩(플레이어당 초당 약 2.5MB) 보낸다. 큰 미디어는 https 로 두는 편이 낫다([아래](#이미지영상소리)).

## 화면 열기

```
/serverui open <플레이어> <id>                  # 평면 화면: server-ui/<id>.uiml
/serverui open <플레이어> server:shop           # 서버가 보낸 팩의 entry 화면
/serverui open <플레이어> mymod:shop/pages/buy  # 팩 안의 화면(클라이언트가 가진 팩이든 서버가 보낸 팩이든)
/serverui close <플레이어> <id>
/serverui state <플레이어> <키> <값>            # 문서에서 {server.<키>} 로 읽는다
```

- `/serverui` 는 권한 `better_uiux:serverui` 가 있어야 한다(기본 권한 레벨 2, [권한 노드](#권한-노드)).
- `open` 은 화면을 보냈는지 답한다. 그 플레이어에게 서버 UI 기능이 없으면(모드가 없거나 서버 기능이 꺼짐) 그렇다고 알리고 아무것도 열지 않는다.
- id 에는 영문, 숫자, `_ . : - /` 만 쓰고 128자까지다. 팩 화면 id 는 `<ns>:<팩>[/<경로>]` 형식이다([UI 팩](UI-Packs-ko#화면-열기)).
- 클라이언트에 그 팩도 화면도 없으면 열리지 않고, 클라이언트는 화면이 닫혔다고 알린다. 아직 받는 중인 평면 화면은 다 받은 뒤에 열린다.
- 서버가 연 화면의 id 는 서버가 보낸 그대로다. 로컬에서 열 때와 달리 `packs:shop` 이 `packs:shop/index` 로 바뀌지 않는다. 서버는 이 id 로 동작과 닫힘을 추적한다.
- 서버 화면은 [인게임 에디터](In-Game-Editor-ko)로 열 수 없다.

### 화면 닫힘 통지

서버가 연 화면을 플레이어가 닫으면(버튼, Esc, 접속 종료, 서버의 `close`) 클라이언트가 서버에 알린다. 그 뒤로 서버는 그 화면에서 온 동작을 받지 않는다.

### 로컬 파일과 서버 파일

서버 화면과 같은 id 의 로컬 파일(`config/better-uiux/ui/<id>.uiml`)이 있으면 어느 한쪽을 연다.

- **플레이어가 허락하지 않는 한(아래) 플레이어의 파일이 이긴다.** 그래서 플레이어가 서버 화면을 자기 취향대로 꾸밀 수 있다. 서버 값과 서버 동작은 그대로 동작한다.
- UI 팩도 팩 단위로 같다. `server:<팩>` 화면을 열 때 로컬에 `packs:<같은 이름>` 팩이 있고 그 안에 같은 화면이 있으면 로컬 팩의 화면이 열린다.
  서버의 `uiuxpacks/`·모드 팩은 이 규칙과 무관하다. 클라이언트에 같은 id 의 팩이 있으면 항상 자기 것을 쓴다(애초에 받지 않는다).
- 서버는 `[server] policy = "server-first"`(기본) 또는 `"local-first"` 로 자기 의도를 알린다.
- 서버 파일이 이기려면 서버가 server-first 를 요청하고 **동시에** 플레이어가 `[server] allowOverride = true` 로 허락해야 한다. 서버가 혼자서 로컬 파일을 덮을 수는 없다.

## 값과 버튼 동작

`/serverui state`(Java 에서는 `ServerSync.set`)로 플레이어 한 명에게 값을 준다. 문서에서는 `{server.<키>}` 로 읽는다.

```xml
<screen title="상점">
  <label text="코인: {server.coins}"/>
  <for each="server.top" as="p">
    <label text="{p.name}"/>
  </for>
  <button text="구매" onClick="server:shop:buy" arg-item="sword" arg-n="2"/>
</screen>
```

- 정수인 값은 숫자가 되고, 그 밖은 글자가 된다. 아직 받지 않은 값은 빈 문자열로 보인다.
- 값이 JSON 배열·객체 글자(`[...]`, `{...}`)면 경로와 반복에 쓸 수 있다: `{server.top.0.name}`, `<for each="server.top" as="p">`.
  `{server.top}` 자체는 받은 글자 그대로 보인다. [값 바인딩](UIML-Reference-ko#값-바인딩)을 본다.

  ```
  /serverui state Steve top [{"name":"Alex"},{"name":"Sam"}]
  ```
- 값은 플레이어별, 접속별이다. 키는 256개까지, 키 길이는 128자까지(문서에서는 영문, 숫자, `_ . -` 로 된 키만 보인다), 값은 약 4KB 까지다.

### 버튼 동작

`onClick="server:<동작>"` 은 그 동작을 서버에 보낸다. `arg-<이름>` 속성은 모두 인자가 된다. `true`/`false` 는 참/거짓, 정수와 소수는 숫자, 그 밖은 글자다.

서버는 그 동작에 등록된 **스키마**로 인자의 형을 맞춘 뒤 검사한다. 등록되지 않은 동작, 모르는 인자, 빠진 인자, 범위 밖의 값, 열려 있지 않은 화면에서 온 동작은 버리고 위반으로 센다.
동작은 Java 로 등록한다.

```java
ServerSync.core().registerAction("shop:buy",
    ActionSchema.none().with("item", Arg.string(32)).with("n", Arg.integer(1, 64)),
    (playerId, args) -> { ... });
```

인자 형식은 `Arg.string(최대 길이)`, `Arg.integer(최소, 최대)`, `Arg.number(최소, 최대)`, `Arg.bool()` 이고, 각각 `.optional()` 을 붙일 수 있다.
Java 에서는 `ServerSync.open(player, id, params)`, `ServerSync.close(player, id)`, `ServerSync.set(player, key, value)` 로 화면을 열고 닫고 값을 줄 수도 있다. 자세한 것은 [Java API](Java-API-ko).

## 이미지·영상·소리

큰 파일은 번들에 싣지 않는다. sha256 핀을 붙인 https 주소를 쓰고, `server-ui/` 에는 작은 UI 파일만 둔다.

```xml
<image src="https://cdn.example.com/banner.png#sha256=5776cd87...(16진수 64자리)"/>
```

- 클라이언트 설정이 기본값 `[media] remote = "pinned"` 면 핀이 있는 주소만 받고, 받은 파일이 그 해시와 정확히 같아야 한다. `"on"` 은 핀 없는 주소도 받고, `"off"` 는 원격 미디어를 끈다.
- https 와 443 포트만, 도메인 이름만(IP, `localhost`, `.local` 불가) 쓸 수 있고, 사설·루프백 주소는 거부하며, 크기와 시간에 상한이 있다.
- 번들 안의 미디어 파일(png, mp4, ogg …)은 **UI 팩 안에서만**(상대 경로로) 쓸 수 있다. 평면 서버 화면에서는 `file:` 로 쓸 수 없으니 https 를 쓴다.

자세한 것은 [이미지·영상·소리](Images-Video-Audio-ko).

## 보안 규칙

- 클라이언트가 보낸 것은 모두 검사한다(크기·형식·개수). 어긋날 때마다 위반으로 세고, 위반이 10회를 넘으면(60초 동안 위반이 없으면 0으로 돌아간다)
  그 클라이언트의 서버 기능을 끈다. 접속은 유지된다.
- 메시지는 초당 100개(순간 200개)까지다. 버튼 동작은 초당 5개(순간 10개)까지이고, 넘치는 연타는 위반으로 세지 않고 조용히 버린다.
- 서버 화면의 스크립트는 플레이어가 **그 서버의 스크립트를 허용했을 때만** 돈다([스크립트 동의](#스크립트-동의)). READ 모듈만 쓸 수 있고([스크립트 모듈](Script-Modules-ko#권한)), 마인크래프트 명령은 어떤 경우에도 실행할 수 없다.
- 서버 화면은 인게임 에디터로 열 수 없다.
- 클라이언트→서버 패킷은 32KB 이하(로더/바닐라 한도)라서 번들 요청은 나눠 보낸다.

## 스크립트 동의

서버 화면에서 스크립트를 돌리려면 플레이어의 허용이 필요하다. 설정 파일을 고치게 하는 대신, 접속할 때(로그인 뒤 **월드에 들어가기 전**, 서버 리소스 팩 확인과 같은 시점) 확인 창으로 묻는다.

```toml
# 서버의 config/better-uiux/config.toml
[server]
scripts = "off"            # "off"(기본) | "optional" | "required"
scriptsMessage = ""        # 확인 창에 같이 보여 줄 안내(선택, 일반 글자, 256자까지)
requireMod = false         # true 면 이 모드가 없는 클라이언트는 접속할 수 없다
requireModMessage = ""     # 그때 접속 끊김 화면에 보여 줄 문구(선택)
```

| `scripts` | 확인 창 | 거절하면 |
|---|---|---|
| `off` | 뜨지 않는다 | —(플레이어가 `allowScripts = true` 로 두지 않았다면 서버 화면의 스크립트는 돌지 않는다) |
| `optional` | 뜬다 | 접속된다. 그 플레이어에게만 서버 화면의 스크립트가 꺼진다 |
| `required` | 뜬다. 허용이 필수이며 거절하면 접속할 수 없다고 따로 안내한다 | **접속이 끊긴다** |

- 확인 창에는 서버 주소, 스크립트가 할 수 있는 것과 없는 것, 서버의 `scriptsMessage`, 필수/선택 안내, "이 서버에서는 다시 묻지 않기"(기본 켜짐), 허용/거절 버튼이 있다. Esc 는 거절과 같다.
  이 창은 모드 자신의 팩 `better_uiux:consent` 에 든 Better UI/UX 화면이라, 사용자 팩이나 서버가 보낸 팩으로 바꿀 수 없다.
- 2분 안에 답이 없으면 `required` 는 접속을 끊고, `optional` 은 거절로 보고 들여보낸다.
- **선택 기억**: 서버 주소별로 `config/better-uiux/server-consent.toml` 에 저장한다. 기억한 허용이 있으면 창 없이 접속한다.
  `required` 서버의 거절은 기억하지 않는다(기억하면 창도 없이 이유도 모른 채 계속 접속이 끊긴다).
  `/uiux consent` 로 기억한 서버 목록을 보고, `/uiux consent reset [서버]` 로 하나 또는 전부를 지운다.
- **클라이언트 설정** `[server] allowScripts`: `"ask"`(기본, 서버마다 묻는다) / `true`(묻지 않고 항상 허용) / `false`(묻지 않고 항상 거절).
  게임 안 설정 화면의 서버 탭에서도 바꿀 수 있다([설정](Configuration-ko)). `false` 인 채로 `required` 서버에 접속하면 사유와 함께 접속이 끊긴다.
- 스크립트 런타임(better-uiux-script)이 없으면 허용할 수 없다. `optional` 서버에는 스크립트 없이 접속하고, `required` 서버에는 접속할 수 없다.
- 싱글플레이의 본인에게는 묻지 않는다(자기 파일이다). LAN 으로 들어온 사람에게는 묻는다.
- **`requireMod`** 는 `scripts` 와 따로 동작한다. `true` 면 이 모드가 없는(또는 동의 기능이 없는 옛 버전의) 클라이언트는 접속할 수 없다.
  그런 클라이언트에는 확인 창을 띄울 수 없으므로 접속 끊김 화면에 `requireModMessage` 를 보여 준다. `false`(기본)면 그냥 접속되고 서버 UI 만 없다.
- 서버는 클라이언트의 답을 믿는다. 클라이언트가 실제로 스크립트를 돌리는지 서버가 확인할 방법은 없다.

## 설정

키는 모두 `config/better-uiux/config.toml` 의 `[server]` 절에 있다. 자동으로 만들어지는 기본 파일에는 `[server]` 절이 없으니 직접 추가한다.
서버는 시작할 때 이 키들을 읽는다.

| 키 | 쪽 | 기본값 | 뜻 |
|---|---|---|---|
| `scripts` | 서버 | `"off"` | `"off"`, `"optional"`, `"required"`. [스크립트 동의](#스크립트-동의) 참고 |
| `scriptsMessage` | 서버 | `""` | 동의 창에 같이 보여 줄 안내(일반 글자, 256자까지) |
| `requireMod` | 서버 | `false` | Better UI/UX 가 없는 클라이언트의 접속을 막는다 |
| `requireModMessage` | 서버 | `""` | 그런 클라이언트의 접속 끊김 문구(비우면 내장된 영어 문구) |
| `sharePacks` | 서버 | `true` | `uiuxpacks/` 와 모드 팩도 배포한다 |
| `policy` | 서버 | `"server-first"` | 같은 id 의 로컬 파일이 있을 때 서버가 바라는 쪽: `"server-first"` 또는 `"local-first"` |
| `allowScripts` | 클라이언트 | `"ask"` | `"ask"`, `true`, `false`. 서버 화면에서 스크립트를 돌릴지 |
| `allowOverride` | 클라이언트 | `false` | server-first 서버의 파일이 내 로컬 파일을 이기게 허락한다 |

https 미디어는 클라이언트의 `[media] remote`(기본 `"pinned"`)가 정한다([이미지·영상·소리](Images-Video-Audio-ko)). 나머지 키는 [설정](Configuration-ko)에 있다.

## 권한 노드

| 노드 | 용도 | 기본 |
|---|---|---|
| `better_uiux:publish` | 에디터에서 서버로 발행 | 권한 레벨 4 |
| `better_uiux:serverui` | `/serverui` 명령 | 권한 레벨 2 |

- **Fabric**: Fabric API 의 permission-api-v1 을 쓴다. LuckPerms 같은 권한 모드가 이 API 를 제공하므로 따로 라이브러리가 필요 없다. LuckPerms 에서는 노드를 `better_uiux.publish` 로 쓴다.
- **NeoForge**: PermissionAPI 노드로 등록한다. 권한 핸들러가 값을 주지 않으면 기본 레벨로 판단한다.
- 노드 값이 없으면 기본 레벨로 판단한다. 확인 중 오류가 나면 거부한다.
- 콘솔과 명령 블록에는 노드가 없으므로 기본 레벨로 판단한다.

## 에디터에서 발행

권한이 있는 플레이어는 자기 클라이언트에서 서버로 화면을 바로 올릴 수 있다.

- 에디터 도구 모음의 **Pub** 버튼(저장한 뒤 발행, [인게임 에디터](In-Game-Editor-ko)) 또는 클라이언트 명령 `/uiux publish <id>` 를 쓴다. 서버 기능이 켜진 서버에 접속해 있을 때만 된다.
- **평면 화면**(`/uiux publish shop`): `ui/<id>.uiml` 과, 그 문서가 `<include src>`·`<link href>` 로 쓰는 로컬 파일을 올린다. 이미지·영상은 올리지 않으니 https 주소를 쓴다.
- **UI 팩**(`/uiux publish packs:<팩>`, 또는 그 팩의 화면을 편집하면서 Pub): 폴더 팩(`uiuxpacks/<폴더>`)만 된다.
  팩의 **모든 파일**(manifest, uiml/uicss/uijs, 이미지, 영상)이 서버의 `server-ui/<팩>/` 으로 올라가 모두에게 `server:<팩>` 으로 배포된다.
  번들에 넣을 수 없는 형식의 파일은 건너뛰고, 무엇을 뺐는지 채팅으로 알려 준다.
- **상한**: 파일 256개, 합계 16MB, 파일당 8MB(번들의 상한과 같다). 내용은 16KB 조각으로 틱마다 4개씩(초당 약 1.3MB) 보내므로 16MB 면 약 13초 걸린다.
  1MB 가 넘으면 진행률을 채팅에 보여 준다.
  발행한 뒤의 `server-ui/` 가 번들 상한을 넘게 되거나, 파일 목록이 패킷 하나(32KB)에 들어가지 않을 만큼 경로가 많거나 길면 **올리기 전에** 거절된다.
- **권한**: 노드 `better_uiux:publish`(기본 권한 레벨 4). 권한 모드(예: LuckPerms)로 플레이어마다 허용/거부할 수 있고, 값을 주지 않으면 기본 레벨로 판단한다.
  서버는 올리기 시작할 때와 저장할 때 모두 확인하고, 거부는 위반으로 센다.
- 서버는 경로·해시·크기를 다시 검사하고 `server-ui/` 에 원자적으로 저장한 뒤 번들을 갱신한다. 접속 중인 모든 클라이언트는 바뀐 파일만 새로 받는다.
  서버 로그에는 누가 어떤 파일을 발행했는지 남는다.

## 알려진 한계

- 발행은 파일을 추가하거나 덮어쓰기만 한다. 서버 파일 삭제는 직접 해야 한다. 팩에서 지운 파일도 서버에는 남는다.
- `server-ui/` 의 파일을 손으로 고친 것(과 `[server]` 설정)은 서버를 다시 시작해야 적용된다. 에디터 발행만 번들을 바로 갱신한다.
- 번들 안의 미디어 파일은 UI 팩 안에서만 쓸 수 있다. 평면 서버 화면은 https 를 써야 한다.
- 클라이언트에 같은 id 의 팩이 있으면 서버의 `uiuxpacks/`·모드 팩은 받지 않으므로, 버전이 다르면 화면이 서버의 의도와 다르게 보일 수 있다.

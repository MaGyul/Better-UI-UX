[English](Server-Sync) · **한국어**

# 서버 동기화

Better UI/UX가 설치된 서버는 플레이어에게 화면과 UI 팩을 보내고, 열고, 값을 넘기고, 버튼 클릭을 받을 수 있습니다.
이 쪽은 서버 관리자와 팩 제작자를 위한 내용입니다.

- 서버 기능은 모드가 **클라이언트와 서버 양쪽에 모두 있을 때만** 켜집니다. 한쪽에만 있어도 플레이어는 접속할 수 있고 로컬 기능도 그대로 동작하며, 서버 기능만 꺼집니다.
- 통신에는 `better_uiux:sync` 채널을 씁니다(NeoForge에서는 선택 채널이라 모드가 없는 클라이언트도 접속할 수 있습니다). 프로토콜 버전(현재 3)이 다르면 서버 기능은 꺼집니다. 서버와 클라이언트의 모드를 함께 업데이트하세요.

## 화면과 팩 보내기

`*.uiml`, `*.uicss`, 이미지 등을 서버의 `config/better-uiux/server-ui/`에 넣으세요. 이 폴더가 **번들**이며, 서버가 시작할 때 읽습니다.
폴더의 파일 하나하나가 단독 화면입니다. `server-ui/shop.uiml`의 id는 `shop`입니다.

번들은 manifest(경로, sha256, 크기)로 관리합니다. 클라이언트는 **바뀐 파일만** 내려받아
`config/better-uiux/server-cache/<server address>/files/`에 보관하므로 다시 접속할 때 빠릅니다.
서버에 번들이 없으면(`server-ui/`가 비었거나 시작할 때 번들이 거부됨) 클라이언트는 그 서버의 캐시를 비우므로, 예전에 캐시된 화면은 열 수 없습니다.

- 허용하는 형식: `uiml`, `uicss`, `uijs`, `png`, `jpg`, `jpeg`, `gif`, 영상(`mp4`, `m4v`, `mov`, `webm`, `mkv`, `avi`), 소리(`ogg`, `oga`, `opus`, `mp3`, `m4a`, `aac`, `wav`, `flac`).
  JSON은 팩의 `manifest.json`과 언어 파일(`lang/<language>.json`, [번역](Translations-ko))만 됩니다. 다른 파일은 서버 로그에 경고를 남기고 건너뜁니다.
- 경로에는 `..`, 맨 앞의 `/`, `\`, `:`를 쓸 수 없습니다. 각 부분에는 문자, 숫자, `_`, `-`, `.`, 공백을 씁니다.

### UI 팩

[UI 팩](UI-Packs-ko)도 보낼 수 있습니다. 팩 안의 상대 경로(스타일, include, 스크립트, **이미지**)는 로컬에서와 똑같이 동작합니다.

| 서버에 두는 곳 | 클라이언트에서의 id | 보내는 조건 |
|---|---|---|
| `config/better-uiux/server-ui/<folder>/manifest.json` | `server:<folder>` | 항상 |
| `config/better-uiux/server-ui/<name>.zip` | `server:<name>`(서버가 압축을 풂) | 항상 |
| 서버 게임 폴더의 `uiuxpacks/<folder or zip>` | `packs:<name>`(원래 id) | 클라이언트에 같은 id의 팩이 **없을 때만** |
| 서버 모드 안의 `uiux/<folder>` | `<modid>:<folder>`(원래 id) | 클라이언트에 같은 id의 팩이 **없을 때만** |

- `uiuxpacks/`와 모드 팩은 **팩 id로만 비교합니다**. 클라이언트에 같은 id의 팩이 있으면 내용이나 버전이 달라도 자기 것을 씁니다. 서버의 내용을 꼭 쓰게 하려면 팩을 `server-ui/<folder>/`에 넣으세요(`server:<folder>`는 항상 보냅니다).
- 이 모드 자체의 팩(`better_uiux:…`)은 보내지 않습니다. 서버 UI를 쓰는 클라이언트라면 이미 갖고 있기 때문입니다.
- `[server] sharePacks = false`면 `uiuxpacks/`와 모드 팩을 보내지 않습니다. `server-ui/`의 팩은 그래도 보냅니다.
- `manifest.json`이 잘못되었거나 불러올 수 없는(예: 번들 제한에 걸림) 팩은 아예 보내지 않고, 서버 로그에 이유를 남깁니다. 그 팩의 다른 파일도 일반 하위 폴더로 보내지 않습니다. `server-ui/_packs`(와 `_packs.zip`)는 예약된 이름입니다.
- `server-ui/<name>/`과 `server-ui/<name>.zip`이 둘 다 있으면, 폴더가 올바른 팩(올바른 `manifest.json`이 있음)일 때만 폴더가 이깁니다. 아니면 zip을 보내고 폴더의 파일은 뺍니다. 어느 쪽이든 서버 로그에 경고가 남습니다.
- 규칙에 어긋난 파일(경로 형식, 파일당 8 MB, 대소문자만 다른 경로, 번들 제한)은 경고와 함께 그 파일만 뺍니다. 나머지 번들은 그대로 보냅니다.
- 클라이언트에서 서버 팩은 **읽기 전용**이고 접속해 있는 동안만 있습니다. `/uiux open`으로는 열 수 없고 서버만 열 수 있습니다. manifest의 `hud`는 무시합니다(서버에 접속했다고 HUD가 추가되지는 않습니다).
- 서버 팩의 `dependencies`는 같은 서버가 보낸 다른 팩만 가리킬 수 있습니다.

### 제한

| 제한 | 값 |
|---|---|
| 번들의 파일 수 | 256 |
| 번들 전체 | 16 MB |
| 파일 하나 | 8 MB |

`server-ui/`와 공유하는 팩을 합쳐서 셉니다. `server-ui/`에서 규칙에 어긋난 파일(번들에 넣을 수 없는 형식, 8 MB 초과, `CON`, `NUL`, `COM1`, `nul.png` 같은 Windows 장치 이름, 대소문자만 다른 경로, 파일 수나 크기 제한을 넘는 파일)은 **경고와 함께 그 파일만** 뺍니다. 나머지 번들은 그대로 보냅니다. 파일은 경로 순서대로 넣으므로 매번 같은 파일이 남습니다. 제한을 넘는 공유 팩은 **통째로** 빼며(절반만 보내지 않습니다), 서버 로그에 이름을 남깁니다.
파일은 16 KB 조각으로 틱마다 8개씩(플레이어당 약 2.5 MB/s) 보냅니다. 큰 미디어는 https를 쓰세요([아래](#이미지-비디오-및-오디오)).

## 화면 열기

```
/serverui open <player> <id>                  # flat screen: server-ui/<id>.uiml
/serverui open <player> server:shop           # the entry screen of a pack the server sent
/serverui open <player> mymod:shop/pages/buy  # a screen inside a pack (one the client has, or one the server sent)
/serverui close <player> <id>
/serverui state <player> <key> <value>        # read in documents as {server.<key>}
/serverui reload                              # re-read server-ui/, uiuxpacks/, mod packs and [server] settings
```

- `/serverui` 명령어에는 `better_uiux:serverui` 권한이 필요합니다(기본값은 권한 레벨 2. [권한 노드](#권한-노드) 참고).
- `reload`에는 `better_uiux:publish`도 필요합니다(게시와 같음). 접속 중인 클라이언트는 새 파일 목록을 받아 바뀐 것만 내려받습니다.
- `open`, `close`, `state`는 결과를 알려 줍니다. 플레이어가 서버 UI를 쓸 수 없으면(모드가 없거나 서버 기능이 꺼짐) 그렇게 알리고 아무것도 하지 않습니다. `close`는 그 화면이 플레이어에게 열려 있지 않을 때도 알려 줍니다.
- id에는 문자, 숫자, `_ . : - /`를 128자까지 쓸 수 있습니다. 팩 화면 id는 `<ns>:<pack>[/<path>]`입니다([UI 팩](UI-Packs-ko#화면-열기)).
- 클라이언트에 그 팩도 화면도 없으면 아무것도 열리지 않고, 클라이언트는 화면이 닫혔다고 알립니다. 아직 내려받는 중인 단독 화면은 다 받은 뒤에 열립니다.
- id는 서버가 보낸 그대로 둡니다. 로컬에서 열 때와 달리 `packs:shop`이 `packs:shop/index`로 바뀌지 않습니다. 서버는 그 id로 액션과 닫힘을 추적합니다.
- 서버 화면은 [게임 내 편집기](In-Game-Editor-ko)에서 열 수 없습니다.

### 월드에 놓는 표시물

서버는 바닐라 Display 엔티티(`item_display`, `block_display`, `text_display`)에 화면을 붙일 수 있습니다. 화면은 월드에서 엔티티가 있는 자리에 그려지며, 충돌이 없고 클릭할 수 없습니다.

```
/serverui display spawn <id> [<width> <height> [<pos> [<rotation>]]]
/serverui display set <entities> <id> [<width> <height>]
/serverui display clear <entities>
```

- `spawn`은 화면이 붙은 빈 `item_display`를 만듭니다. 위치를 주지 않으면 명령어를 실행한 자리에 놓고, 회전을 주지 않으면 명령어를 실행한 사람 쪽을 봅니다.
- `set`은 이미 있는 Display의 화면을 바꾸고 params는 그대로 둡니다(크기도 새로 주지 않으면 그대로). `clear`는 UI를 떼지만 **엔티티는 남깁니다**. 둘 다 없애려면 `/kill`을 쓰세요.
- 크기는 GUI 픽셀이고 한 변에 16~1024입니다(기본값 160×90). 40픽셀이 1블록입니다. 엔티티의 위치가 화면의 아래쪽 가운데입니다.
- 이 명령어들의 id는 소문자로 쓰며, 네임스페이스가 없는 id는 단독 화면입니다(`shop`은 `server-ui/shop.uiml`).

화면은 엔티티의 `data` 태그에 저장되므로 월드와 함께 저장되고 바닐라 명령어로도 다룰 수 있습니다.

```
/summon item_display ~ ~2 ~ {billboard:"vertical",data:{better_uiux:{ui:"server:shop",width:160,height:90,params:{who:"Alex"}}}}
/data merge entity @e[type=item_display,limit=1,sort=nearest] {data:{better_uiux:{params:{who:"Sam"}}}}
```

- 위치, 회전, `billboard`, `transformation`(보간 포함), `brightness`, `view_range`는 엔티티의 값을 따릅니다. 엔티티의 `width`, `height`와 아이템, 블록, 글자는 바닐라와 똑같이 동작합니다.
- `params`(문자열, 숫자, `true`/`false`)는 문서에서 `{params.<key>}`로 보입니다. 바꾸면 문서를 다시 불러오므로, 자주 바뀌는 것에는 [값](#값과-버튼-액션)(`{server.<key>}`)을 쓰세요. 이 값은 플레이어마다 다르게 줄 수 있습니다.
- `/data`로 바꾼 내용은 1초 안에 나타납니다. 쓸 수 없는 데이터는 무시하고 서버 로그에 이유를 남깁니다.
- 모드가 없는 플레이어에게는 원래 엔티티만 보입니다. 서버가 놓은 표시물은 플레이어가 각자 끌 수 있습니다([`[displays]`](Configuration-ko#displays)).
- 스크립트는 플레이어가 [허락했을 때](#스크립트-동의)만 실행됩니다. 플레이어의 허락이 필요한 셰이더는 이 서버가 연 화면에서 플레이어가 허락할 때까지 비어 있습니다. 표시물이 확인 창을 띄우는 일은 없습니다.
- 플레이어 한 명에게는 한 번에 512개까지 보내고, 클라이언트는 기본으로 가까운 32개를 보여 줍니다. 카메라에서 반 블록보다 가까운 표시물은 그리지 않습니다.

### 화면 닫힘 알림

플레이어가 서버 화면을 닫으면(버튼, Esc, 연결 끊김, 서버의 `close`) 클라이언트가 서버에 알립니다. 그 뒤로 서버는 그 화면에서 오는 액션을 무시합니다.

### 로컬 파일과 서버 파일

로컬 파일이 서버 화면과 id가 같으면(`config/better-uiux/ui/<id>.uiml`) 둘 중 하나가 이깁니다.

- **실제로는 플레이어의 파일이 이깁니다**(플레이어가 따로 허용하지 않는 한, 아래 참고). 그래서 플레이어가 서버 화면의 모양을 바꿀 수 있습니다. 서버 값과 액션은 그대로 동작합니다.
- 팩도 팩 단위로 똑같습니다. `server:<pack>`을 열 때 로컬 `packs:<같은 이름>` 팩에 같은 화면이 있으면 로컬 팩이 열립니다.
  서버의 `uiuxpacks/`와 모드 팩은 해당하지 않습니다. 같은 팩 id를 가진 클라이언트는 언제나 자기 파일을 씁니다(내려받지 않습니다).
- 서버는 `[server] policy = "server-first"`(기본값) 또는 `"local-first"`로 의도를 밝힙니다.
- 서버 파일은 서버가 server-first를 요청하고 **동시에** 플레이어가 `[server] allowOverride = true`로 허용했을 때만 이깁니다. 서버 혼자서는 로컬 파일을 덮어쓸 수 없습니다.

## 값과 버튼 액션

`/serverui state`(Java에서는 `ServerSync.set`)는 플레이어 한 명에게 값을 줍니다. 문서는 그 값을 `{server.<key>}`로 읽습니다.

```xml
<screen title="Shop">
  <label text="Coins: {server.coins}"/>
  <for each="server.top" as="p">
    <label text="{p.name}"/>
  </for>
  <button text="Buy" onClick="server:shop:buy" arg-item="sword" arg-n="2"/>
</screen>
```

- 정수처럼 생긴 값은 숫자가 되고, 나머지는 모두 글자가 됩니다. 아직 받지 않은 값은 빈 문자열로 보입니다.
- JSON 배열이나 객체 형태로 쓴 값(`[...]`, `{...}`)은 경로와 반복에 쓸 수 있습니다: `{server.top.0.name}`, `<for each="server.top" as="p">`.
  `{server.top}` 자체는 원래 글자를 그대로 보여 줍니다. [값 바인딩](UIML-Reference-ko#값-바인딩)을 보세요.

  ```
  /serverui state Steve top [{"name":"Alex"},{"name":"Sam"}]
  ```
- 값은 플레이어별, 연결별입니다. 키는 최대 256개, 키 길이는 128자까지(문서는 문자, 숫자, `_ . -`로 된 키를 알아봄), 값은 약 4 KB까지입니다.

### 버튼 액션

`onClick="server:<action>"`은 그 액션을 서버로 보냅니다. `arg-<name>` 속성은 모두 인수가 됩니다. `true`/`false`는 불리언, 정수와 소수는 숫자, 나머지는 글자입니다.

서버는 등록된 **스키마**로 인수를 변환하고 검사합니다. 등록되지 않은 액션, 모르는 인수, 빠지거나 범위를 벗어난 인수, 그 화면에서 보낸 것이 아닌 액션, 다른 화면 전용으로 등록된 액션은 무시하고 위반으로 셉니다. 액션은 Java로 등록합니다.

```java
ServerSync.registerAction("shop:buy",
    ActionSchema.none().with("item", Arg.string(32)).with("n", Arg.integer(1, 64)),
    Set.of("mymod:shop"),                 // optional: the screens allowed to send it
    (player, uiId, args) -> { ... });     // the ServerPlayer, the sending screen, the checked arguments
```

인수 타입: `Arg.string(maxLen)`, `Arg.integer(min, max)`, `Arg.number(min, max)`, `Arg.bool()`. 각각 `.optional()`을 붙일 수 있습니다.
Java에서는 `ServerSync.open(player, id, params)`, `ServerSync.close(player, id)`, `ServerSync.set(player, key, value)`로 화면을 열고 닫고 값을 줄 수도 있습니다.
`open`의 `params`는 그 화면에서 `{params.key}`로, 스크립트에서는 `screen.params`로 보입니다. [Java API](Java-API-ko)를 보세요.

## 이미지, 비디오 및 오디오

큰 파일은 번들에 넣지 마세요. sha256 고정값을 붙인 https 주소를 쓰고, `server-ui/`에는 작은 UI 파일만 두세요.

```xml
<image src="https://cdn.example.com/banner.png#sha256=5776cd87...(64 hex digits)"/>
```

- 클라이언트 기본값 `[media] remote = "pinned"`에서는 고정값이 있는 주소만 불러오고, 내려받은 파일이 해시와 맞아야 합니다. `"on"`은 고정값 없는 주소도 허용하고, `"off"`는 원격 미디어를 끕니다.
- 443 포트의 https와 호스트 이름만 됩니다(IP 주소, `localhost`, `.local` 불가). 사설·루프백 주소는 거부하며, 크기와 시간 제한이 있습니다.
- 번들 안의 미디어 파일(png, mp4, ogg 등)은 **UI 팩 안에서만**(상대 경로로) 동작합니다. 단독 서버 화면에서는 `file:`로 쓸 수 없으니 https를 쓰세요.

자세한 내용은 [이미지·영상·소리](Images-Video-Audio-ko)를 보세요.

## 보안 규칙

- 클라이언트가 보내는 것은 모두 검사합니다(크기, 형식, 개수). 문제마다 위반 하나로 세고, 위반이 10번 넘으면(60초 동안 위반이 없으면 초기화) 서버는 그 클라이언트의 서버 기능을 끕니다. 연결 자체는 유지됩니다.
- 메시지는 초당 100개(한꺼번에 200개)까지입니다. 버튼 액션은 초당 5개(한꺼번에 10개)까지이며, 넘는 클릭은 조용히 버리고 위반으로 세지 않습니다.
- 번들 파일은 manifest마다 한 번만 보냅니다. 이미 보냈거나 보내려고 대기 중인 파일을 다시 요청해도 아무 일도 없으며, 한 요청에 같은 파일을 두 번 적거나 접속 인사를 다시 보내면 위반으로 셉니다. 클라이언트의 서버 기능이 꺼지면 그 클라이언트에 보내려던 파일은 모두 버립니다.
- 서버 화면의 스크립트는 플레이어가 **이 서버의 스크립트를 허용**했을 때만 실행됩니다([스크립트 허용](#스크립트-동의)). 그 스크립트는 READ 모듈([스크립트 모듈](Script-Modules-ko#권한))만 쓸 수 있고, 마인크래프트 명령어는 절대 실행하지 못합니다.
- 서버 화면은 게임 내 편집기에서 열 수 없습니다.
- 셰이더가 든 팩은 서버에 `shader-glsl` 애드온이 있고 모든 셰이더가 검사를 통과했을 때만 보냅니다. 클라이언트는 다시 검사하며, 반복문이 끝난다고 증명할 수 없는 셰이더는 그리기 전에 서버마다 한 번 물어봅니다([셰이더 → 서버 팩](Shaders-ko#서버-팩)).
- 클라이언트에서 서버로 가는 패킷은 32 KB(로더/바닐라 제한)에 맞아야 하므로 번들 요청은 나눠서 보냅니다.

## 스크립트 동의

서버 화면의 스크립트에는 플레이어의 허락이 필요합니다. 플레이어에게 설정 파일을 고치라고 하는 대신, 클라이언트가 접속하는 동안 확인 창을 띄웁니다(로그인 뒤, **월드에 들어가기 전**, 서버 리소스 팩을 묻는 것과 같은 시점).

```toml
# The server's config/better-uiux/config.toml
[server]
scripts = "off"            # "off" (default) | "optional" | "required"
scriptsMessage = ""        # extra note shown in the prompt (optional, plain text, up to 256 characters)
requireMod = false         # true: clients without this mod cannot join
requireModMessage = ""     # text for their disconnect screen (optional)
```

| `scripts` | 확인 창 | 플레이어가 거부하면 |
|---|---|---|
| `off` | 띄우지 않음 | 해당 없음(서버 화면 스크립트는 `allowScripts = true`여도 모두에게 꺼진 채입니다. 싱글플레이는 상관없음) |
| `optional` | 띄움 | 접속은 되고, 그 플레이어에게만 서버 화면 스크립트가 꺼집니다 |
| `required` | 허용이 필수이며 거부하면 나가야 한다고 알림 | **연결이 끊깁니다** |

- 확인 창에는 서버 주소, 스크립트가 할 수 있는 것과 없는 것, 서버의 `scriptsMessage`, 필수 여부, "이 서버는 다시 묻지 않기" 체크박스(기본 체크), 허용/거부 버튼이 나옵니다. 이 창은 모드 자체 팩의 `better_uiux:consent` 화면이라 사용자 팩이나 서버 팩으로 바꿀 수 없습니다.
- 2분 안에 답하지 않으면 `required`는 연결을 끊고, `optional`은 거부로 보고 입장시킵니다.
- **기억한 선택**은 `config/better-uiux/server-consent.toml`에 서버 주소별로 저장됩니다. 허용을 기억해 두면 확인 창 없이 접속합니다.
  `required` 서버에서의 거부는 기억하지 않습니다(그러면 이유도 모른 채 매번 연결이 끊기기 때문입니다).
  `/uiux consent`는 기억한 서버를 나열하고, `/uiux consent reset [server]`는 하나 또는 전부를 지웁니다.
- **클라이언트 설정** `[server] allowScripts`: `"ask"`(기본값, 서버마다 묻기), `true`(늘 허용하고 묻지 않음), `false`(늘 거부하고 묻지 않음).
  게임 안 설정 화면의 서버 탭에서도 바꿀 수 있습니다([설정](Configuration-ko)). `false`로 `required` 서버에 접속하면 이유와 함께 연결이 끊깁니다.
- **허용은 연결마다입니다.** `allowScripts = true`는 확인 창에 묻지 않고 답할 뿐입니다. 서버 화면의 스크립트는 그 서버가 이번 연결에서 허용을 요청했고 그에 허용했을 때만 실행됩니다.
  답은 새 연결이 시작되거나 연결이 끊기면 초기화되므로, 월드에 들어가기 전에 끊긴 이전 연결의 답이 다른 서버나 다음 연결로 넘어가지 않습니다.
  설정 단계로 되돌려 보내는 서버는 답을 유지합니다.
- 스크립트 런타임(better-uiux-script)이 없으면 허용할 수 없습니다. `optional` 서버에는 스크립트 없이 접속하고, `required` 서버에는 접속할 수 없습니다.
- 싱글플레이에서는 묻지 않습니다(파일이 모두 내 것이므로). LAN 월드에 접속하는 플레이어에게는 묻습니다.
- **`requireMod`**는 스크립트와 따로입니다. `true`면 모드가 없는(또는 허용 기능이 없는 옛 버전의) 클라이언트는 접속할 수 없습니다.
  확인 창을 띄울 수 없으므로 연결 끊김 화면에 `requireModMessage`를 보여 줍니다. `false`(기본값)면 서버 UI 없이 평소처럼 접속합니다.
- 서버는 클라이언트의 답을 믿습니다. 클라이언트가 실제로 스크립트를 실행하는지 확인할 방법은 없습니다.

## 설정

모든 키는 `config/better-uiux/config.toml`의 `[server]`에 있습니다. 처음 만들어진 파일에는 `[server]`가 없으니 직접 추가하세요.
서버는 시작할 때 읽습니다.

| 키 | 쪽 | 기본값 | 의미 |
|---|---|---|---|
| `scripts` | 서버 | `"off"` | `"off"`, `"optional"`, `"required"`. [스크립트 동의](#스크립트-동의) 참고 |
| `scriptsMessage` | 서버 | `""` | 확인 창에 덧붙일 안내(일반 텍스트, 최대 256자) |
| `requireMod` | 서버 | `false` | Better UI/UX가 없는 클라이언트를 거부할지 |
| `requireModMessage` | 서버 | `""` | 그런 클라이언트의 연결 끊김 화면에 보일 글(비우면 내장 영어 문구) |
| `sharePacks` | 서버 | `true` | `uiuxpacks/`와 모드 팩도 보낼지 |
| `policy` | 서버 | `"server-first"` | 로컬 파일과 id가 같을 때 서버가 바라는 우선순위: `"server-first"` 또는 `"local-first"` |
| `allowScripts` | 클라이언트 | `"ask"` | `"ask"`, `true`, `false`. 서버 화면에서 스크립트를 실행할지 |
| `allowOverride` | 클라이언트 | `false` | server-first인 서버 파일이 로컬 파일을 덮어쓰도록 허용할지 |

https 미디어는 클라이언트의 `[media] remote`(기본값 `"pinned"`)가 정합니다. [이미지·영상·소리](Images-Video-Audio-ko)를 보세요. 다른 키는 [설정](Configuration-ko)에 있습니다.

## 권한 노드

| 노드 | 용도 | 기본값 |
|---|---|---|
| `better_uiux:publish` | 편집기에서 서버로 게시 | 권한 레벨 4 |
| `better_uiux:serverui` | `/serverui` 명령어 | 권한 레벨 2 |

- **Fabric**: LuckPerms 같은 권한 모드가 구현하는 Fabric API의 permission-api-v1을 씁니다. 추가 라이브러리는 필요 없습니다. LuckPerms에서는 노드를 `better_uiux.publish`로 적으세요.
- **NeoForge**: PermissionAPI 노드로 등록됩니다. 권한 핸들러가 값을 주지 않으면 기본 레벨이 적용됩니다.
- 노드에 값이 없으면 기본 레벨로 정합니다. 확인 중 오류가 나면 거부합니다.
- 콘솔과 명령 블록에는 노드가 없으므로 기본 레벨로 판단합니다.

## 편집기에서 게시하기

권한이 있는 플레이어는 클라이언트에서 서버로 화면을 바로 올릴 수 있습니다.

- 편집기 도구 막대의 **Pub** 버튼(저장 후 게시, [게임 내 편집기](In-Game-Editor-ko))이나 클라이언트 명령어 `/uiux publish <id>`를 쓰세요. 서버 기능이 켜진 서버에 접속해 있을 때만 됩니다.
- **단일 화면**(`/uiux publish shop`): `ui/<id>.uiml`과 그 화면이 `<include src>`, `<link href>`로 쓰는 로컬 파일을 올립니다. 이미지와 영상은 올리지 않으니 https 주소를 쓰세요.
- **UI 팩**(`/uiux publish packs:<pack>`, 또는 그 팩의 화면을 편집하다 Pub): 폴더 팩(`uiuxpacks/<folder>`)만 됩니다.
  팩의 **모든 파일**(manifest, uiml/uicss/uijs, 이미지, 영상)이 서버의 `server-ui/<pack>/`로 가고, 모두에게 `server:<pack>`으로 보내집니다.
  번들에 넣을 수 없는 형식의 파일은 건너뛰고 채팅에 목록을 보여 줍니다.
- **제한**: 파일 256개, 합계 16 MB, 파일당 8 MB(번들과 같음). 내용은 16 KB 조각으로 틱마다 4개(약 1.3 MB/s)씩 보내므로 16 MB면 13초쯤 걸립니다.
  1 MB가 넘는 업로드는 채팅에 진행 상황을 보여 줍니다.
  `server-ui/`가 번들 제한을 넘게 되거나, 파일 목록이 32 KB 패킷 하나에 들어가지 않으면(파일이 너무 많거나 경로가 너무 긺) **올리기 전에** 거부합니다.
  게시 결과 `manifest.json`이 잘못된 팩이 되는 경우도 저장 전에 거부합니다.
  서버에 이미 있는 파일과 대소문자만 다른 경로, 또는 서버가 그 이름으로 `server-ui/<name>.zip`을 쓰고 있는데 `server-ui/<name>/`에 쓰려는 경우(먼저 zip을 지우거나 이름을 바꾸세요)도 거부합니다.
- **권한**: 노드 `better_uiux:publish`(기본 권한 레벨 4). 권한 모드(예: LuckPerms)로 플레이어마다 허용하거나 막을 수 있고, 값이 없으면 기본 레벨로 정합니다.
  서버는 업로드를 시작할 때와 저장할 때 모두 확인합니다. 거부된 시도는 위반으로 셉니다.
- 서버는 경로, 해시, 크기를 다시 확인하고 `server-ui/`에 원자적으로 저장한 뒤 번들을 갱신하므로, 접속 중인 클라이언트는 바뀐 파일만 내려받습니다.
  서버 로그에는 누가 어떤 파일을 게시했는지 남습니다.

## 알려진 한계

- 게시는 파일을 추가하거나 덮어쓰기만 합니다. 서버 파일 삭제는 직접 해야 합니다. 팩에서 지운 파일은 서버에 그대로 남습니다.
- `server-ui/`를 손으로 고친 내용(과 `[server]` 설정)은 `/serverui reload`나 서버 재시작 뒤에 적용됩니다. 편집기에서 게시하면 번들이 한 번에 갱신됩니다.
- 단독 화면을 게시하면 그 화면과 화면이 포함하거나 링크하는 로컬 `ui/` 파일을 보냅니다. 다른 팩(`packs:…`)을 가리키는 참조는 건너뛰므로, 그 팩은 서버에도 있어야 합니다.
- 번들 안의 미디어 파일은 UI 팩 안에서만 동작합니다. 단독 서버 화면은 https를 써야 합니다.
- 클라이언트에 같은 id의 팩이 있으면 서버의 `uiuxpacks/`나 모드 팩을 내려받지 않으므로, 버전이 다르면 화면이 서버의 의도와 다르게 보일 수 있습니다.

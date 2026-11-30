# 화면 닫힘 애니메이션 계획

> 이 문서가 기준 계획이다. 구현 중 설계가 바뀌면 코드보다 먼저 이 문서를 고친다.

## 배경
원신의 사이드 메뉴처럼 메뉴가 열릴 때(이미 가능: `@keyframes`, `transition`)뿐 아니라 **닫힐 때도** 패널이 미끄러져 사라지게 하고 싶다.
지금은 Esc·`screen.close()`·`game.resume()`·바닐라 "게임으로 돌아가기" 모두 곧바로 `Gui.setScreen(null)` 로 가서 화면이 그 자리에서 사라진다.

## 사용법(목표)
```css
.panel { animation: slide-in 220ms ease-out; }
screen[closing] .panel { animation: slide-out 180ms ease-in forwards; }
```
```xml
<screen close-delay="250ms">  <!-- 선택: 기다릴 시간을 직접 정한다. none/0 이면 끈다 -->
```
- 화면이 게임으로 닫히려 하면 루트(`<screen>`)에 `closing` 속성이 붙는다. 스타일시트는 속성 선택자로 퇴장 모양을 정한다.
- 화면은 그 상태로 남아 있다가, 그때 돌기 시작한(또는 아직 도는) 유한한 전환·`@keyframes`·명령형 애니메이션이 모두 끝나면 실제로 닫힌다.
- 끝난 뒤 원래 모양으로 돌아가지 않게 `@keyframes` 에는 `forwards` 를 쓴다(닫히기 직전 한 프레임은 문서를 그리지 않는다).

## 켜지는 조건
- 문서의 스타일시트 어느 선택자에 `[closing` 이 있거나, 루트에 유효한 `close-delay` 가 있을 때만. 그 밖의 화면은 지금과 똑같이 바로 닫힌다(기존 팩·테스트 영향 없음).
- 무한 반복 애니메이션(`infinite`)과 멈춘(`paused`) 애니메이션은 기다리지 않는다.
- 상한: 자동 2초, `close-delay` 는 5초. 한 프레임도 못 그리면(창 최소화) 상한 + 250ms 뒤 `tick` 이 닫는다.

## 범위
- **일반 화면(`UiScreen`)이 게임으로 닫힐 때만**(`setScreen(null)`, 월드 안, 살아 있는 플레이어). 길목 하나(`Gui.setScreen` HEAD 믹스인, Fabric·NeoForge)에서
  가로채므로 Esc, 문서의 close 동작, `screen.close()/back()`, `game.resume()`, 바닐라 버튼에 묶인 "게임으로 돌아가기" 가 모두 같은 길을 탄다.
- **제외(바로 닫힘)**: 컨테이너 화면(`UiContainerScreen`: 슬롯은 바닐라가 그려 패널과 함께 움직이지 않고, 지연 중 서버 메뉴 상태가 엇갈릴 수 있다),
  다른 화면으로 가기(부모·자식 화면, 서버·다른 모드가 연 화면, 연결 끊기, 사망 화면), 월드 밖.

## 닫히는 동안
- 입력은 막는다(누름·키·글자·스크롤). Esc 를 한 번 더 누르면 바로 닫는다.
- 그동안 들어온 `setScreen(null)`(예: 바닐라 버튼 뒤의 `grabMouse`)은 계속 미룬다. 다른 화면 열기는 그대로 통과하고, 그러면 `removed()` 가 닫힘 상태를 지운다.
- 일시정지 화면이면 실제로 닫힐 때까지 게임은 멈춰 있다.
- 핫리로드는 닫히는 동안 미룬다.
- 실제로 닫을 때는 `Minecraft.schedule` 로 다음 프레임 처음에(그리기 중에 화면을 바꾸지 않게) 커서·제작 칸을 돌려놓고 `setScreen(null)` 을 우회 표시와 함께 다시 부른다.

## 구현
1. **core**: `AnimationEngine.latestEnd(now)`(진행 중인 유한 전환·키프레임·명령형의 가장 늦은 끝 시각), `UiDocument` 의
   `wantsCloseAnimation / beginClosing / cancelClosing / isClosing / closingDone`. 마감 시각은 닫힘 상태로 그린 프레임마다 다시 계산한다.
2. **backend**: `ScreenClosing`(가로채기·끝내기·우회 표시), `UiScreen`(입력 막기, Esc 두 번, `removed` 에서 지우기, 그리기에서 끝내기, `tick` 안전망).
3. **loader**: Fabric `GuiScreenMixin`, NeoForge 새 `GuiScreenMixin` 에 HEAD 취소 주입.
4. **테스트**: core 단위(`CloseAnimationTest`: 조건, 마감 계산, 무한·지연·`close-delay`·상한), Fabric GameTest(`ScreenCloseAnimClientGameTest`:
   Esc → 남아 있다가 닫힘, Esc 두 번 → 바로, 규칙 없는 화면은 바로).
5. **문서**: `uicss-reference.md`, `screen-replace.md`, 위키.

## 참고
- 바닐라 일시정지의 "게임으로 돌아가기" 는 `setScreen(null)` 바로 뒤에 `grabMouse()` 를 부른다. 그래서 애니메이션 동안 커서는 이미 숨고
  마우스는 잡혀 있다. 카메라는 화면이 열려 있는 동안 돌지 않고(`MouseHandler.handleAccumulatedMovement` 가 화면을 본다) 입력은 막혀 있다.

## 진행
- [x] 1 core  - [x] 2 backend  - [x] 3 loader  - [x] 4 테스트(`CloseAnimationTest` 11개, `ScreenCloseAnimClientGameTest`)  - [x] 5 문서
- [x] NeoForge 실제 게임에서 일시정지 열림·닫힘 애니메이션 확인(2026-11-30, 사용자)

## 2단계: 컨테이너 화면의 페이드 인·아웃(2026-11-30)

### 문제
- 슬롯 아이템·호버 강조·든 아이템은 바닐라가 그려 문서의 `opacity` 를 모른다. 칸이 `opacity: 0` 일 때만 슬롯이 화면 밖으로 빠지므로, 페이드 인 때 아이템이 처음부터 불투명하게 튀어나온다.
- 닫힘 애니메이션은 `UiScreen` 만 대상이라 컨테이너 화면은 바로 닫힌다. 미루면 서버 메뉴(열린 상자, 든 아이템)와 어긋날 수 있다는 것이 1단계에서 뺀 이유였다.

### 정한 것
1. **슬롯 아이템은 칸의 불투명도 50% 아래에서 숨긴다**(문서 안 아이템과 같은 규칙: 마인크래프트는 아이템을 반투명하게 그릴 수 없다).
   - 자유 배치: 칸 요소와 조상의 그린 `opacity` 곱이 0.5 미만이면 그 칸의 슬롯을 화면 밖으로 뺀다(누를 수도 없다). 전에는 0 일 때만.
   - 1대1(`vanilla-slots`): 슬롯은 바닐라 자리에 있으므로 GUI 영역의 불투명도로 본다. 보이는 `container-area` 요소들 중 가장 낮은 값, 없으면 루트. 0.5 미만이면 모든 슬롯을 화면 밖으로 뺐다가 다시 올라가면 제자리로.
2. **닫힘: 서버는 바로, 화면만 늦게.** 컨테이너 화면도 `Gui.setScreen(null)` 에서 미룬다. 단 이미 닫기 패킷이 간 경우만:
   클라이언트의 `player.containerMenu` 가 이 화면의 메뉴가 아니거나(Esc·E·문서 close·`screen.close()` 는 `closeContainer()` 로, 서버의 닫기는 `clientSideCloseContainer()` 로 메뉴를 먼저 되돌린다),
   이 화면이 플레이어 인벤토리 화면(메뉴를 되돌리지 않는다, 닫기 패킷은 이미 갔다)일 때. 그 밖의 직접 `setScreen(null)` 은 바로 닫는다.
   - 닫히는 동안: 슬롯·호스트 위젯·든 아이템·툴팁·레시피 책을 그리지 않고 문서만 그린다(서버가 이미 아이템을 돌려놓았으므로 남은 클라이언트 메뉴를 보여 주지 않는다). 입력은 막고 Esc 를 한 번 더 누르면 바로 닫는다.
   - 다른 화면이 열리면(서버가 다른 상자를 연다 등) 그대로 통과하고 `removed()` 가 닫힘 상태를 지운다. 사망·월드 밖은 1단계처럼 바로.
   - 끝나면 1단계의 `ScreenClosing.finishLater` 로 닫는다. `menu.removed`·슬롯 되돌리기는 지금처럼 `removed()` 가 한다.

### 테스트
- GameTest `ScreenCloseAnim` 에 컨테이너: 상자를 대체한 화면에 `screen[closing]` 페이드 아웃 → Esc 뒤에도 화면이 남고 서버 쪽 메뉴는 이미 닫힘 → 애니메이션 뒤 닫힘. 닫히는 동안 슬롯이 화면 밖.
- 페이드 인: 칸의 opacity 가 0.5 아래인 동안 슬롯이 화면 밖, 올라가면 제자리.

### 진행
- [x] 1 슬롯 50%  - [x] 2 닫힘  - [x] 3 테스트(`ScreenCloseAnim` 의 `containerFadesInAndOut`)  - [x] 4 문서(위키 UICSS 참조 닫힘 애니메이션·내장 태그 컨테이너 칸)
- [x] NeoForge 실제 게임 확인(2026-11-30, 사용자: 페이드 인·아웃, 든 아이템, Esc 두 번, 닫힌 뒤 인벤토리)

package dev.magyul.betteruiux.mc26.script.module;

import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.script.api.ModuleArgs;
import dev.magyul.betteruiux.core.script.api.ModuleContext;
import dev.magyul.betteruiux.core.script.api.ScriptModule;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * {@code uiux:inventory} (READ, {@code click}/{@code drop}/{@code close} 는 WRITE): 지금 열린 컨테이너(메뉴). 슬롯 목록과 아이템, 손에 든 아이템,
 * 화로 진행도 같은 값, 슬롯 누르기. 슬롯 클릭은 보통 바닐라가 처리하므로({@code <item-slot>}) 스크립트는 정보 표시와 단축 동작(모두 옮기기 등)에 쓴다.
 * 틱마다 바뀐 슬롯은 이벤트 {@code slot}({index, item}), 손에 든 아이템은 {@code carried}, 진행도는 {@code progress} 로 온다.
 *
 * <p>WRITE 함수(인벤토리를 바꾸거나 닫는 것)는 부른 문서가 지금 화면의 문서({@link dev.magyul.betteruiux.mc26.UiApi#current()}, 대체된 컨테이너 포함)이거나
 * 그 문서가 방금 실제 사용자 입력을 받았을 때({@link dev.magyul.betteruiux.core.doc.UiDocument#hasRecentUserInput()})만 받는다.
 * 사용자 동작 없이 스크립트가 연 화면은 지금 화면이어도 실제 입력이 있어야 한다({@link dev.magyul.betteruiux.mc26.screen.UserActivation}).
 * HUD 스크립트가 사용자 입력 없이 아이템을 버리거나 옮기지 못하게 한다(화면을 하나 열어 그 화면에서 하는 것도. code-issues 8.1-14).
 */
public final class InventoryModule implements ScriptModule {
    static final String NAME = "uiux:inventory";
    /** {@code host.call} 허용 목록. {@code quickMove} 는 래퍼가 {@code click(index, 0, 'quick_move')} 로 바꾸므로 없다(code-issues 6-quickmove). */
    private static final List<String> FUNCTIONS = List.of("menu", "slot", "carried", "progress", "click", "drop", "close");
    /** 인벤토리를 바꾸거나 닫는 함수: WRITE 이고 {@link Session#requireActive} 를 지나야 한다. */
    private static final Set<String> WRITES = Set.of("click", "drop", "close");
    private static final Set<Session> SESSIONS = new CopyOnWriteArraySet<>();

    @Override public String name() { return NAME; }

    @Override public Access access() { return Access.READ; }

    @Override public Access access(String fn) { return WRITES.contains(fn) ? Access.WRITE : Access.READ; }

    @Override public List<String> functions() { return FUNCTIONS; }

    @Override public String wrapper() {
        return """
                'use strict';
                const out = {
                  /** {type, title, containerId, size, slots: [{index, container, containerSlot, active, item}]}. container: player | menu. 메뉴가 없으면 null. */
                  menu() { return host.call('menu'); },
                  /** 슬롯 하나의 아이템(빈 칸이면 null). 항목 모양은 uiux:item 과 같다. */
                  slot(index) { return host.call('slot', index); },
                  /** 커서에 든 아이템(없으면 null). */
                  carried() { return host.call('carried'); },
                  /** 화로류: {lit, burn, fuel}(0~1). 다른 메뉴는 null. */
                  progress() { return host.call('progress'); },
                  /**
                   * 슬롯을 누른다: mode = pickup | quick_move | swap | clone | throw | pickup_all, button = 0(왼쪽)/1(오른쪽) 또는 swap 의 핫바 번호.
                   * click·quickMove·drop·close 는 지금 열린 화면의 문서이거나 방금 사용자가 조작한 문서만 부를 수 있다(입력 없는 HUD 는 NotAllowedError).
                   */
                  click(index, button, mode) { host.call('click', index, button || 0, mode || 'pickup'); },
                  /** Shift+클릭처럼 옮긴다(click 과 같은 규칙). */
                  quickMove(index) { host.call('click', index, 0, 'quick_move'); },
                  /** 슬롯의 아이템을 버린다(all 이면 한 묶음). */
                  drop(index, all) { host.call('drop', index, !!all); },
                  /** 컨테이너를 닫는다(Esc 처럼 서버에서도. 커서·2x2 제작 칸의 아이템은 인벤토리로 돌아간다). */
                  close() { host.call('close'); }
                };
                Object.assign(out, host.events);
                module.exports = Object.freeze(out);
                """;
    }

    /** 클라이언트 틱마다({@link BuiltinModules#tick} 이 부른다. 화면과 상관없이): 바뀐 슬롯/손에 든 아이템/진행도를 알린다. 렌더 스레드에서. */
    static void tickAll() {
        for (Session s : SESSIONS) s.tick();
    }

    @Override
    public ScriptModule.Session open(ModuleContext ctx) {
        Session s = new Session(ctx);
        SESSIONS.add(s);
        return s;
    }

    private static AbstractContainerMenu menu() {
        var p = Minecraft.getInstance().player;
        return p == null ? null : p.containerMenu;
    }

    private static Map<String, Object> progressOf(AbstractContainerMenu m) {
        if (!(m instanceof net.minecraft.world.inventory.AbstractFurnaceMenu f)) return null;
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("lit", f.isLit());
        out.put("burn", (double) f.getBurnProgress());
        out.put("fuel", (double) f.getLitProgress());
        return out;
    }

    private static final class Session implements ScriptModule.Session {
        private final ModuleContext ctx;
        private AbstractContainerMenu watched;
        private final List<ItemStack> last = new ArrayList<>();
        private ItemStack lastCarried = ItemStack.EMPTY;
        private Map<String, Object> lastProgress;

        Session(ModuleContext ctx) { this.ctx = ctx; }

        void tick() {
            AbstractContainerMenu m = menu();
            if (m == null) return;
            if (m != watched) {                                            // 새 메뉴: 지금 상태를 기준으로 삼는다
                watched = m;
                last.clear();
                for (Slot s : m.slots) last.add(s.getItem().copy());
                lastCarried = m.getCarried().copy();
                lastProgress = progressOf(m);
                return;
            }
            for (int i = 0; i < m.slots.size() && i < last.size(); i++) {
                ItemStack now = m.slots.get(i).getItem();
                if (!ItemStack.matches(now, last.get(i))) {
                    last.set(i, now.copy());
                    Map<String, Object> e = new LinkedHashMap<>();
                    e.put("index", i);
                    e.put("item", ItemModule.describe(now));
                    ctx.emit("slot", e);
                }
            }
            if (!ItemStack.matches(m.getCarried(), lastCarried)) {
                lastCarried = m.getCarried().copy();
                Map<String, Object> e = new LinkedHashMap<>();
                e.put("item", ItemModule.describe(lastCarried));
                ctx.emit("carried", e);
            }
            Map<String, Object> p = progressOf(m);
            if (p != null && !p.equals(lastProgress)) {
                lastProgress = p;
                ctx.emit("progress", p);
            }
        }

        private static Slot slot(AbstractContainerMenu m, Object index) {
            if (!(index instanceof Number n) || n.doubleValue() != Math.rint(n.doubleValue()) || n.intValue() < 0 || n.intValue() >= m.slots.size()) {
                throw new IllegalArgumentException(I18n.tr("better_uiux.script.module.inventory.bad_slot", String.valueOf(index)));
            }
            return m.slots.get(n.intValue());
        }

        /**
         * WRITE 함수를 받는지(렌더 스레드에서): 이 문서가 지금 화면의 문서이거나, 방금 실제 사용자 입력을 받았다.
         * 하위 화면({@code openVanilla} 등)을 연 바로 그 클릭의 처리기는 지금 화면이 아니어도 최근 입력으로 통과한다.
         * 입력 없는 HUD(HUD 마우스 키를 누른 채 누른 적이 없다)·문서 없는 세션은 거절한다. 사용자 동작 없이 스크립트가 연 화면(HUD 의 {@code game.openScreen} 등)은
         * 지금 화면이어도 실제 입력이 있어야 한다({@link dev.magyul.betteruiux.mc26.screen.UserActivation}, code-issues 8.1-14).
         */
        private void requireActive(String fn) {
            if (dev.magyul.betteruiux.mc26.screen.UserActivation.allowed(ctx.document())) return;
            throw new dev.magyul.betteruiux.core.script.ScriptDom.DomError("NotAllowedError", I18n.tr("better_uiux.script.module.inventory.not_active", fn));
        }

        private static AbstractContainerMenu requireMenu() {
            AbstractContainerMenu m = menu();
            if (m == null) throw new dev.magyul.betteruiux.core.script.ScriptDom.DomError("InvalidStateError", I18n.tr("better_uiux.script.module.inventory.no_menu"));
            return m;
        }

        @Override
        public Object call(String fn, List<Object> args) {
            Minecraft mc = Minecraft.getInstance();
            return switch (fn) {
                case "menu" -> ctx.onRender(() -> {
                    AbstractContainerMenu m = menu();
                    if (m == null) return null;
                    Map<String, Object> out = new LinkedHashMap<>();
                    String type = m instanceof net.minecraft.world.inventory.InventoryMenu ? "minecraft:inventory" : null;
                    if (type == null) {
                        try {
                            var key = net.minecraft.core.registries.BuiltInRegistries.MENU.getKey(m.getType());
                            type = key == null ? null : key.toString();
                        } catch (RuntimeException e) {
                            type = null;
                        }
                    }
                    out.put("type", type);
                    out.put("title", mc.gui.screen() == null ? "" : mc.gui.screen().getTitle().getString());
                    out.put("containerId", m.containerId);
                    out.put("size", m.slots.size());
                    List<Object> slots = new ArrayList<>();
                    var inv = mc.player.getInventory();
                    for (int i = 0; i < m.slots.size(); i++) {
                        Slot s = m.slots.get(i);
                        Map<String, Object> d = new LinkedHashMap<>();
                        d.put("index", i);
                        d.put("container", s.container == inv ? "player" : "menu");
                        d.put("containerSlot", s.getContainerSlot());
                        d.put("active", s.isActive());
                        d.put("item", ItemModule.describe(s.getItem()));
                        slots.add(d);
                    }
                    out.put("slots", slots);
                    return out;
                });
                case "slot" -> {
                    Object index = ModuleArgs.at(args, 0);
                    yield ctx.onRender(() -> ItemModule.describe(slot(requireMenu(), index).getItem()));
                }
                case "carried" -> ctx.onRender(() -> {
                    AbstractContainerMenu m = menu();
                    return m == null ? null : ItemModule.describe(m.getCarried());
                });
                case "progress" -> ctx.onRender(() -> {
                    AbstractContainerMenu m = menu();
                    return m == null ? null : progressOf(m);
                });
                case "click" -> {
                    Object index = ModuleArgs.at(args, 0);
                    int button = (int) ModuleArgs.num(args, 1, "button");
                    String mode = ModuleArgs.optStr(args, 2, "pickup").toUpperCase(Locale.ROOT);
                    ContainerInput input;
                    try {
                        input = ContainerInput.valueOf(mode);
                    } catch (IllegalArgumentException e) {
                        throw new IllegalArgumentException(I18n.tr("better_uiux.script.module.inventory.bad_mode", mode.toLowerCase(Locale.ROOT)));
                    }
                    if (input == ContainerInput.QUICK_CRAFT) throw new IllegalArgumentException(I18n.tr("better_uiux.script.module.inventory.bad_mode", "quick_craft"));
                    ctx.onRender(() -> {
                        requireActive(fn);
                        AbstractContainerMenu m = requireMenu();
                        Slot s = slot(m, index);
                        mc.gameMode.handleContainerInput(m.containerId, s.index, button, input, mc.player);
                        return null;
                    });
                    yield null;
                }
                case "drop" -> {
                    Object index = ModuleArgs.at(args, 0);
                    boolean all = Boolean.TRUE.equals(ModuleArgs.at(args, 1));
                    ctx.onRender(() -> {
                        requireActive(fn);
                        AbstractContainerMenu m = requireMenu();
                        mc.gameMode.handleContainerInput(m.containerId, slot(m, index).index, all ? 1 : 0, ContainerInput.THROW, mc.player);
                        return null;
                    });
                    yield null;
                }
                case "close" -> {
                    ctx.onRender(() -> {
                        requireActive(fn);
                        if (mc.player != null && mc.player.containerMenu != mc.player.inventoryMenu) mc.player.closeContainer();
                        else dev.magyul.betteruiux.mc26.screen.ScreenClose.toGame(mc);   // 플레이어 인벤토리: 커서·2x2 제작 칸을 돌려놓는다(code-issues 8.5-13)
                        return null;
                    });
                    yield null;
                }
                default -> null;
            };
        }

        @Override
        public void close() { SESSIONS.remove(this); }
    }
}

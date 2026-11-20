package dev.magyul.betteruiux.mc26.script.module;

import dev.magyul.betteruiux.core.i18n.I18n;
import dev.magyul.betteruiux.core.script.api.ModuleArgs;
import dev.magyul.betteruiux.core.script.api.ModuleContext;
import dev.magyul.betteruiux.core.script.api.ScriptModule;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.FaviconTexture;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.LevelSummary;

/**
 * {@code uiux:worlds} (WRITE): 싱글플레이 월드. 목록(아이콘 텍스처 포함), 들어가기, 만들기(바닐라 생성 화면), 이름 바꾸기, 백업, 지우기, 편집(바닐라 화면).
 * 시간이 걸리는 것(목록, 지우기, 백업)은 Promise 다. 지우기는 확인 창을 띄우지 않으므로 화면이 먼저 물어봐야 한다.
 */
public final class WorldsModule implements ScriptModule {
    static final String NAME = "uiux:worlds";
    private static final List<String> FUNCTIONS = List.of("list", "play", "create", "edit", "rename", "backup", "delete");

    @Override public String name() { return NAME; }

    @Override public Access access() { return Access.WRITE; }

    @Override public List<String> functions() { return FUNCTIONS; }

    @Override public String wrapper() {
        return """
                'use strict';
                const out = {
                  /** 월드 목록(Promise): [{id, name, lastPlayed, gameMode, gameModeLabel, hardcore, commands, version, info, locked,
                      compatible, experimental, needsConversion, canEdit, canDelete, icon}]. icon 은 <image src> 에 쓸 텍스처 id(없으면 null). */
                  list() { return host.call('list'); },
                  /** 월드에 들어간다. */
                  play(id) { host.call('play', String(id)); },
                  /** 바닐라 월드 생성 화면을 연다(닫으면 지금 화면으로). */
                  create() { host.call('create'); },
                  /** 바닐라 월드 편집 화면을 연다. */
                  edit(id) { host.call('edit', String(id)); },
                  /** 표시 이름을 바꾼다(Promise). */
                  rename(id, name) { return host.call('rename', String(id), String(name)); },
                  /** 백업을 만든다(Promise: 백업 크기 바이트). */
                  backup(id) { return host.call('backup', String(id)); },
                  /** 월드를 지운다(Promise). 되돌릴 수 없다. */
                  delete(id) { return host.call('delete', String(id)); }
                };
                Object.assign(out, host.events);
                module.exports = Object.freeze(out);
                """;
    }

    @Override
    public ScriptModule.Session open(ModuleContext ctx) {
        Minecraft mc = Minecraft.getInstance();
        Map<String, FaviconTexture> icons = new HashMap<>();
        return new ScriptModule.Session() {
            private String iconOf(LevelSummary s) {
                Path file = s.getIcon();
                if (file == null || !Files.isRegularFile(file)) return null;
                FaviconTexture t = icons.computeIfAbsent(s.getLevelId(), id -> FaviconTexture.forWorld(mc.getTextureManager(), id));
                try {
                    t.upload(com.mojang.blaze3d.platform.NativeImage.read(Files.readAllBytes(file)));
                    return t.textureLocation().toString();
                } catch (Exception e) {
                    t.clear();
                    return null;
                }
            }

            private Map<String, Object> describe(LevelSummary s) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", s.getLevelId());
                m.put("name", s.getLevelName());
                m.put("lastPlayed", (double) s.getLastPlayed());
                m.put("gameMode", s.getGameMode().getName());
                m.put("gameModeLabel", s.getGameMode().getLongDisplayName().getString());
                m.put("hardcore", s.isHardcore());
                m.put("commands", s.hasCommands());
                m.put("version", s.getWorldVersionName().getString());
                m.put("info", s.getInfo().getString());
                m.put("locked", s.isLocked());
                m.put("compatible", s.isCompatible());
                m.put("experimental", s.isExperimental());
                m.put("needsConversion", s.requiresManualConversion());
                m.put("canEdit", s.canEdit());
                m.put("canDelete", s.canDelete());
                m.put("icon", iconOf(s));
                return m;
            }

            private void access(String id, ModuleContext.Async a, IoJob job) {
                Thread t = new Thread(() -> {
                    try (LevelStorageSource.LevelStorageAccess acc = mc.getLevelSource().validateAndCreateAccess(id)) {   // 심볼릭 링크 검사까지(바닐라 월드 목록과 같다)
                        a.resolve(job.run(acc));
                    } catch (Exception e) {
                        a.reject("OperationError", String.valueOf(e.getMessage()));
                    }
                }, "better-uiux-worlds");
                t.setDaemon(true);
                t.start();
            }

            /**
             * 월드 목록에 있는 폴더 이름만 받는다. 바닐라 {@code levelExists}/{@code createAccess} 는 {@code baseDir.resolve(id)} 만 해서
             * {@code ".."} 나 절대 경로로 저장 폴더 밖(게임 폴더 등)을 지우거나 고칠 수 있었다(code-issues 8.1-2).
             */
            private void requireExisting(String id) {
                if (!listed(id)) throw new IllegalArgumentException(I18n.tr("better_uiux.script.module.worlds.unknown", id));
            }

            private boolean listed(String id) {
                if (id == null || id.isBlank() || !id.equals(id.trim()) || id.equals(".") || id.equals("..")
                        || id.indexOf('/') >= 0 || id.indexOf('\\') >= 0 || id.indexOf(':') >= 0 || id.indexOf('\0') >= 0) return false;
                try {
                    for (LevelStorageSource.LevelDirectory d : mc.getLevelSource().findLevelCandidates()) if (d.directoryName().equals(id)) return true;
                } catch (net.minecraft.world.level.storage.LevelStorageException e) {
                    return false;
                }
                return false;
            }

            @Override
            public Object call(String fn, List<Object> args) {
                return switch (fn) {
                    case "list" -> {
                        ModuleContext.Async a = ctx.async();
                        Thread t = new Thread(() -> {
                            try {
                                LevelStorageSource src = mc.getLevelSource();
                                List<LevelSummary> found = src.loadLevelSummaries(src.findLevelCandidates()).join();
                                List<LevelSummary> sorted = new ArrayList<>(found);
                                java.util.Collections.sort(sorted);                       // 바닐라 목록과 같은 순서(최근에 한 것 먼저)
                                a.resolve(ctx.onRender(() -> {
                                    List<Object> out = new ArrayList<>();
                                    for (LevelSummary s : sorted) out.add(describe(s));
                                    return out;
                                }));
                            } catch (Exception e) {
                                a.reject("OperationError", String.valueOf(e.getMessage()));
                            }
                        }, "better-uiux-worlds");
                        t.setDaemon(true);
                        t.start();
                        yield a.marker();
                    }
                    case "play" -> {
                        String id = ModuleArgs.str(args, 0, "id");
                        ctx.onRender(() -> {
                            requireExisting(id);
                            Screen back = mc.gui.screen();
                            mc.createWorldOpenFlows().openWorld(id, () -> mc.gui.setScreen(back));
                            return null;
                        });
                        yield null;
                    }
                    case "create" -> {
                        ctx.onRender(() -> {
                            Screen back = mc.gui.screen();
                            net.minecraft.client.gui.screens.worldselection.CreateWorldScreen.openFresh(mc, () -> mc.gui.setScreen(back));
                            return null;
                        });
                        yield null;
                    }
                    case "edit" -> {
                        String id = ModuleArgs.str(args, 0, "id");
                        ctx.onRender(() -> {
                            requireExisting(id);
                            Screen back = mc.gui.screen();
                            try {
                                LevelStorageSource.LevelStorageAccess acc = mc.getLevelSource().validateAndCreateAccess(id);
                                mc.gui.setScreen(net.minecraft.client.gui.screens.worldselection.EditWorldScreen.create(mc, acc, changed -> {
                                    try {
                                        acc.close();
                                    } catch (java.io.IOException ignored) {
                                        // 이미 닫힘
                                    }
                                    mc.gui.setScreen(back);
                                }));
                            } catch (java.io.IOException | net.minecraft.world.level.validation.ContentValidationException e) {
                                throw new dev.magyul.betteruiux.core.script.ScriptDom.DomError("OperationError", String.valueOf(e.getMessage()));
                            }
                            return null;
                        });
                        yield null;
                    }
                    case "rename" -> {
                        String id = ModuleArgs.str(args, 0, "id");
                        String name = ModuleArgs.str(args, 1, "name").trim();
                        if (name.isEmpty() || name.length() > 128) throw new IllegalArgumentException(I18n.tr("better_uiux.script.module.worlds.bad_name"));
                        requireExisting(id);
                        ModuleContext.Async a = ctx.async();
                        access(id, a, acc -> {
                            acc.renameLevel(name);
                            return true;
                        });
                        yield a.marker();
                    }
                    case "backup" -> {
                        String id = ModuleArgs.str(args, 0, "id");
                        requireExisting(id);
                        ModuleContext.Async a = ctx.async();
                        access(id, a, acc -> (double) acc.makeWorldBackup());
                        yield a.marker();
                    }
                    case "delete" -> {
                        String id = ModuleArgs.str(args, 0, "id");
                        requireExisting(id);
                        ModuleContext.Async a = ctx.async();
                        access(id, a, acc -> {
                            acc.deleteLevel();
                            return true;
                        });
                        yield a.marker();
                    }
                    default -> null;
                };
            }

            @Override
            public void close() {
                ctx.onRenderLater(() -> {
                    icons.values().forEach(FaviconTexture::close);
                    icons.clear();
                });
            }
        };
    }

    private interface IoJob {
        Object run(LevelStorageSource.LevelStorageAccess acc) throws Exception;
    }
}

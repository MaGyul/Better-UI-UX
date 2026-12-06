// @ts-check
'use strict';
const l10n = require('./l10n');
/**
 * 실행 중인 게임과 자동 연결(docs/editor-code-plan.md C3b, D2·D3①). 통신은 bridgeClient.js.
 *
 *  - 2초마다 찾기 폴더를 보고, 작업 영역의 팩과 맞는 게임에 알아서 붙는다(맞는 게임이 없으면 상태 표시줄로 "게임 n개 — 눌러서 연결").
 *  - 게임 상태(월드/타이틀·열린 화면) → 상태 표시줄, 게임 오류·경고 → 문제 패널(출처 "Minecraft"), 스크립트 console → 출력 창 "Better UI/UX: 게임 콘솔".
 *  - 번역 표 → packfiles 의 출처 ①(연결된 게임의 지금 언어). 명령: 게임에서 열기(지금 .uiml), 게임 화면 다시 읽기.
 *  - 끊기면 문제 패널의 게임 항목을 지우고, 찾기 파일이 남아 있으면 다시 붙는다.
 */
const fs = require('fs');
const path = require('path');
const vscode = require('vscode');
const { discover, matchGames, screenIdFor, BridgeClient } = require('./bridgeClient');

/**
 * @param {vscode.ExtensionContext} context
 * @param {() => { root: string }[]} workspacePacks
 * @param {() => void} onLang 번역 표가 바뀌었을 때(packfiles 가 열린 문서를 다시 본다)
 */
function register(context, workspacePacks, onLang) {
  const diags = vscode.languages.createDiagnosticCollection('better-uiux-game');
  const out = vscode.window.createOutputChannel(l10n.t("Better UI/UX: Game Console"));
  const status = vscode.window.createStatusBarItem(vscode.StatusBarAlignment.Left, 49);
  status.command = 'betterUiux.connectGame';
  context.subscriptions.push(diags, out, status);

  /** @type {BridgeClient | null} */
  let client = null;
  /** @type {import('./bridgeClient').GameInfo | null} */
  let game = null;
  /** @type {any} */
  let state = null;
  /** @type {{ locale: string, values: Record<string, string>, en: Record<string, string> } | null} */
  let lang = null;
  /** 사람이 고른 게임(pid): 팩이 맞지 않아도 붙는다. */
  let pinned = 0;
  /** 사람이 끊은 게임(pid): 다시 고르기 전에는 자동으로 붙지 않는다. */
  let dismissed = 0;
  const consoleLines = [];
  let connecting = false;

  function render() {
    if (client && client.connected && game) {
      const s = state || {};
      const where = { title: l10n.t("title"), menu: l10n.t("menu"), world: l10n.t("world"), paused: l10n.t("paused") }[s.state] || s.state || '';
      status.text = `$(plug) Minecraft: ${where}${s.screen ? ' · ' + s.screen : ''}`;
      status.tooltip = l10n.t("Better UI/UX bridge connected (pid {0}, {1})", game.pid, game.gameDir)
        + (s.hotReload === false ? '\n' + l10n.t("Hot reload is off, so saving does not update the game right away") : '') + '\n' + l10n.t("Click to disconnect");
      status.show();
      return;
    }
    const games = discover();
    if (games.length) {
      status.text = `$(debug-disconnect) Minecraft ${games.length}`;
      status.tooltip = l10n.t("{0} running game(s), none using a pack in this workspace. Click to pick one and connect", games.length);
      status.show();
    } else {
      status.hide();
    }
  }

  /** 게임 진단 → 문제 패널. @param {any[]} items */
  function showDiagnostics(items) {
    /** @type {Map<string, vscode.Diagnostic[]>} */
    const byFile = new Map();
    for (const it of items || []) {
      if (!it.absolute || !it.file) continue;                  // 파일을 모르는 것(전역 오류 등)은 출력 창에만
      const line = Math.max(0, (it.line || 1) - 1), col = Math.max(0, (it.column || 1) - 1);
      const d = new vscode.Diagnostic(new vscode.Range(line, col, line, col + 200),
        `${it.message}${it.count > 1 ? ` (×${it.count})` : ''}`, it.severity === 'error' ? vscode.DiagnosticSeverity.Error : vscode.DiagnosticSeverity.Warning);
      d.source = 'Minecraft';
      d.code = it.kind;
      const list = byFile.get(it.file) || [];
      list.push(d);
      byFile.set(it.file, list);
    }
    diags.clear();
    for (const [file, list] of byFile) diags.set(vscode.Uri.file(file), list);
  }

  async function connect(/** @type {import('./bridgeClient').GameInfo} */ g) {
    if (connecting) return;
    connecting = true;
    const c = new BridgeClient(g);
    // 소켓 오류(게임을 강제로 끄면 ECONNRESET 등)는 출력 창에만: 끊김은 'close' 가 정리하고 poll 이 다시 붙는다. 연결 전 오류는 아래 "연결 실패" 가 적는다
    c.on('error', (e) => {
      if (c.welcome) out.appendLine(l10n.t("[bridge] socket error (pid {0}): {1}", g.pid, String(e && e.message)));
    });
    try {
      const w = await c.connect();
      client = c;
      game = g;
      state = w;
      out.appendLine(l10n.t("[bridge] connected: pid {0}, {1}", g.pid, g.gameDir));
      c.on('state', (m) => {
        state = m;
        render();
      });
      c.on('diagnostics', (m) => showDiagnostics(m.items));
      c.on('oversize', (max) => out.appendLine(l10n.t("[bridge] skipped a message longer than {0} characters", max)));
      c.on('console', (m) => {
        const line = `[${m.screen}] ${m.line}`;
        consoleLines.push(line);
        if (consoleLines.length > 500) consoleLines.shift();
        out.appendLine(line);
      });
      c.on('state', () => dom.refresh());
      c.on('reveal', (m) => reveal(m.file, m.line, m.column));
      c.on('close', () => {
        if (client !== c) return;
        client = null;
        game = null;
        state = null;
        lang = null;
        diags.clear();
        out.appendLine(l10n.t("[bridge] disconnected"));
        vscode.commands.executeCommand('setContext', 'betterUiux.connected', false);
        dom.refresh();
        render();
        onLang();
      });
      vscode.commands.executeCommand('setContext', 'betterUiux.connected', true);
      dom.refresh();
      const full = await c.request('state');
      state = full;
      showDiagnostics(full.diagnostics);
      try {
        const l = await c.request('lang');
        lang = { locale: String(l.locale || ''), values: l.values || {}, en: l.en_us || l.values || {} };
        onLang();
      } catch (e) {
        out.appendLine(l10n.t("[bridge] could not get the translation table: {0}", String(e)));
      }
    } catch (e) {
      out.appendLine(l10n.t("[bridge] connection failed (pid {0}): {1}", g.pid, String(e && /** @type {any} */ (e).message)));
      c.close();
    } finally {
      connecting = false;
      render();
    }
  }

  async function poll() {
    if (client && client.connected) {
      if (!fs.existsSync(client.info.file)) client.close();   // 게임이 끝나 찾기 파일이 지워졌다
      return;
    }
    const games = discover();
    const roots = workspacePacks().map((p) => p.root);
    let target = games.find((g) => g.pid === pinned);
    if (!target) {
      const m = matchGames(games, roots).filter((x) => x.game.pid !== dismissed);
      if (m.length) target = m[0].game;
    }
    if (target) await connect(target);
    else {
      render();
      if (games.length && roots.length && !offeredLink) {          // 게임은 도는데 이 팩을 모른다: 한 번만 연결을 제안
        offeredLink = true;
        vscode.window.showInformationMessage(l10n.t("Better UI/UX: the running game doesn't know this pack folder. Link it to the game? (allow it once in the game)"), l10n.t("Link"))
          .then((a) => a && vscode.commands.executeCommand('betterUiux.linkFolder'));
      }
    }
  }
  let offeredLink = false;

  /** 파일의 줄로 간다(게임의 오류 화면에서 위치를 눌렀을 때 등). @param {string} file @param {number} line @param {number} [column] */
  async function reveal(file, line, column) {
    try {
      const l = Math.max(0, (line || 1) - 1), c = Math.max(0, (column || 1) - 1);
      const doc = await vscode.workspace.openTextDocument(vscode.Uri.file(file));
      await vscode.window.showTextDocument(doc, { selection: new vscode.Range(l, c, l, c), preview: false });
    } catch (e) {
      out.appendLine(l10n.t("[bridge] could not open: {0} \u2014 {1}", file, String(e)));
    }
  }

  // ---- 게임 화면의 요소 트리(C3c) ----

  /** @typedef {{ i: number, tag: string, id?: string, class?: string, line?: number, rect: number[], children?: DomNode[] }} DomNode */
  const domChanged = new vscode.EventEmitter();
  /** @type {{ screen: string, file?: string, root?: DomNode } | null} */
  let domCache = null;
  const dom = {
    refresh() {
      domCache = null;
      domChanged.fire(undefined);
    },
    /** @returns {Promise<{ screen: string, file?: string, root?: DomNode } | null>} */
    async load() {
      if (domCache) return domCache;
      if (!client || !client.connected) return null;
      try {
        domCache = await client.request('dom');
      } catch (e) {
        domCache = null;
      }
      return domCache;
    },
  };
  /** @type {vscode.TreeDataProvider<{ node: DomNode, file?: string }>} */
  const domProvider = {
    onDidChangeTreeData: domChanged.event,
    async getChildren(el) {
      if (el) return (el.node.children || []).map((n) => ({ node: n, file: el.file }));
      const d = await dom.load();
      return d && d.root ? [{ node: d.root, file: d.file }] : [];
    },
    getTreeItem(el) {
      const n = el.node;
      const label = n.tag + (n.id ? '#' + n.id : '') + (n.class ? '.' + n.class.trim().split(/\s+/).join('.') : '');
      const item = new vscode.TreeItem(label, n.children && n.children.length ? vscode.TreeItemCollapsibleState.Expanded : vscode.TreeItemCollapsibleState.None);
      item.description = n.rect ? `${n.rect[0]},${n.rect[1]} ${n.rect[2]}×${n.rect[3]}` : '';
      item.tooltip = n.line ? l10n.t("{0} \u2014 line {1}", label, n.line) : label;
      item.command = { title: '', command: 'betterUiux.revealElement', arguments: [el] };
      return item;
    },
  };
  context.subscriptions.push(vscode.window.registerTreeDataProvider('betterUiux.gameDom', domProvider), domChanged);

  const timer = setInterval(() => poll().catch(() => { }), 2000);
  context.subscriptions.push({ dispose: () => clearInterval(timer) }, { dispose: () => client && client.close() });
  poll().catch(() => { });

  context.subscriptions.push(vscode.commands.registerCommand('betterUiux.connectGame', async () => {
    if (client && client.connected) {
      dismissed = client.info.pid;
      pinned = 0;
      client.close();
      return;
    }
    const games = discover();
    if (!games.length) {
      vscode.window.showInformationMessage(l10n.t("Better UI/UX: no running game (see the game's [editor] bridge setting, /uiux bridge)."));
      return;
    }
    const pick = await vscode.window.showQuickPick(games.map((g) => ({ label: `pid ${g.pid}`, description: g.gameDir, detail: g.packs.map((p) => p.id).join(', '), g })));
    if (!pick) return;
    pinned = pick.g.pid;
    dismissed = 0;
    await connect(pick.g);
  }));

  context.subscriptions.push(vscode.commands.registerCommand('betterUiux.openInGame', async (/** @type {vscode.Uri | undefined} */ uri) => {
    const file = uri ? uri.fsPath : vscode.window.activeTextEditor?.document.uri.fsPath;
    if (!client || !client.connected || !game) {
      vscode.window.showWarningMessage(l10n.t("Better UI/UX: not connected to a game."));
      return;
    }
    const id = file ? screenIdFor(file, game.packs) : null;
    if (!id) {
      vscode.window.showWarningMessage(l10n.t("Better UI/UX: this file is not a .uiml in a pack of the connected game."));
      return;
    }
    await client.request('open', { screen: id });
    vscode.window.setStatusBarMessage(l10n.t("Minecraft: opening {0}", id), 3000);
  }));

  context.subscriptions.push(vscode.commands.registerCommand('betterUiux.reloadInGame', async () => {
    if (!client || !client.connected) return;
    const r = await client.request('reload');
    vscode.window.setStatusBarMessage(r.reloaded ? l10n.t("Minecraft: reloaded {0}", r.reloaded) : l10n.t("Minecraft: no UI screen is open"), 3000);
  }));

  context.subscriptions.push(vscode.commands.registerCommand('betterUiux.refreshGameDom', () => dom.refresh()));

  context.subscriptions.push(vscode.commands.registerCommand('betterUiux.revealElement', async (/** @type {{ node: DomNode, file?: string }} */ el) => {
    if (!el || !client || !client.connected) return;
    if (el.node.i >= 0) await client.request('highlight', { index: el.node.i }).catch(() => { });
    if (el.file && el.node.line && el.node.i >= 0) await reveal(el.file, el.node.line);
  }));

  /** 게임 밖 팩 폴더를 게임에 연결(게임 화면에서 사람이 허락해야 한다). @param {string} [rootArg] */
  context.subscriptions.push(vscode.commands.registerCommand('betterUiux.linkFolder', async (rootArg) => {
    if (!client || !client.connected) {
      const games = discover();
      const g = games.length === 1 ? games[0] : games.length ? (await vscode.window.showQuickPick(games.map((x) => ({ label: `pid ${x.pid}`, description: x.gameDir, x })), { placeHolder: l10n.t("Game to connect to") }))?.x : undefined;
      if (!g) {
        vscode.window.showWarningMessage(l10n.t("Better UI/UX: no running game."));
        return;
      }
      pinned = g.pid;
      dismissed = 0;
      await connect(g);
      if (!client || !client.connected) return;
    }
    const known = (game ? game.packs : []).map((p) => path.resolve(p.root).toLowerCase());
    const candidates = workspacePacks().map((p) => p.root).filter((r) => !known.includes(path.resolve(r).toLowerCase()));
    const root = typeof rootArg === 'string' ? rootArg : candidates.length === 1 ? candidates[0]
      : candidates.length ? await vscode.window.showQuickPick(candidates, { placeHolder: l10n.t("Pack folder to link to the game") }) : undefined;
    if (!root) {
      vscode.window.showInformationMessage(l10n.t("Better UI/UX: the game already knows every pack in this workspace."));
      return;
    }
    vscode.window.setStatusBarMessage(l10n.t("Minecraft: allow the link in the game\u2026"), 10000);
    try {
      const r = await client.request('link', { root }, 130_000);
      if (r.linked) {
        vscode.window.showInformationMessage(l10n.t("Better UI/UX: linked as {0}.", r.pack));
        const fresh = discover().find((g) => game && g.pid === game.pid);
        if (fresh && game) game.packs = fresh.packs;
      } else {
        vscode.window.showWarningMessage(l10n.t("Better UI/UX: the game refused the link."));
      }
    } catch (e) {
      vscode.window.showErrorMessage(l10n.t("Better UI/UX: could not link \u2014 {0}", String(/** @type {any} */ (e).message)));
    }
  }));

  // 인자가 없으면 게임이 "연결함"(linked) 으로 알린 팩에서 고른다(code-issues 5-unlink). 전에는 작업 폴더의 가장 깊은 팩을 끊으려 해
  // 연결된 팩이 아니면 "연결된 폴더가 아닙니다" 로 끝났다
  context.subscriptions.push(vscode.commands.registerCommand('betterUiux.unlinkFolder', async (rootArg) => {
    if (!client || !client.connected) return;
    const linked = (game ? game.packs : []).filter((p) => p.linked);
    const root = typeof rootArg === 'string' ? rootArg : linked.length === 1 ? linked[0].root
      : linked.length ? (await vscode.window.showQuickPick(linked.map((p) => ({ label: p.id, description: p.root, root: p.root }))))?.root : undefined;
    if (!root) {
      if (typeof rootArg !== 'string' && !linked.length) vscode.window.showInformationMessage(l10n.t("Better UI/UX: no linked pack folder."));
      return;
    }
    const r = await client.request('unlink', { root });
    vscode.window.setStatusBarMessage(r.unlinked ? l10n.t("Minecraft: unlinked") : l10n.t("Minecraft: not a linked folder"), 4000);
    const fresh = discover().find((g) => game && g.pid === game.pid);
    if (fresh && game) game.packs = fresh.packs;
  }));

  /** 연결된 게임의 열린 화면 스크립트에서 코드 돌리기(게임 config 의 [editor] bridgeEval = true 일 때만). 결과는 출력 창. @param {string} [codeArg] */
  context.subscriptions.push(vscode.commands.registerCommand('betterUiux.evalInGame', async (codeArg) => {
    if (!client || !client.connected) return;
    const code = typeof codeArg === 'string' ? codeArg : await vscode.window.showInputBox({ prompt: l10n.t("Code to run in the open screen's script (the result goes to \"Better UI/UX: Game Console\")") });
    if (!code) return;
    try {
      const r = await client.request('eval', { code });
      out.show(true);
      if (!r.sent) out.appendLine(l10n.t("[bridge] the open screen has no script"));
    } catch (e) {
      vscode.window.showWarningMessage('Better UI/UX: ' + /** @type {any} */ (e).message);
    }
  }));

  return {
    /** 시험용: 요소 트리의 맨 위 항목들. */
    async domRoots() { return domProvider.getChildren(undefined); },
    /** 연결된 게임의 번역 표(그 게임이 이 팩을 쓸 때만). @param {{ root: string }} pack */
    langFor(pack) {
      if (!lang || !game || !client || !client.connected) return null;
      return game.packs.some((p) => path.resolve(p.root).toLowerCase() === path.resolve(pack.root).toLowerCase()
        || path.resolve(pack.root).toLowerCase().startsWith(path.resolve(p.root).toLowerCase() + path.sep)) ? lang : null;
    },
    info() {
      return { connected: !!(client && client.connected), pid: game ? game.pid : 0, state: state ? state.state : null, screen: state ? state.screen : null, consoleLines: consoleLines.slice() };
    },
    poll,
  };
}

module.exports = { register };

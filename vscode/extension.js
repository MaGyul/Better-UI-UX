// @ts-check
'use strict';
/**
 * Better UI/UX VS Code 확장 본체(docs/editor-code-plan.md C2a, D1).
 *
 * 작업 영역에서 UI 팩을 찾고(`manifest.json` 의 `format: 1`, 또는 manifest 없이 `.uiml` 이 있는 폴더 = 기존 `config/better-uiux/ui` 방식),
 * 팩마다 쓸 타입 정의를 고른 뒤 TS 서버 플러그인에 알린다:
 *  1. 팩이 게임 설치 안에 있으면(위로 올라가며 `config/better-uiux/types/` 를 찾는다) 게임이 만든 타입 — 이 게임의 모듈·아이템 id 가 들어 있다
 *  2. 없으면 확장에 든 기준 타입(`types/`, `npm run types` 로 만든다)
 * 플러그인은 jsconfig.json 이 없어도 그 팩의 스크립트에 타입과 검사 설정을 넣는다. 사용자 폴더에는 아무것도 쓰지 않는다.
 */
const fs = require('fs');
const path = require('path');
const vscode = require('vscode');

const PLUGIN = 'uiux-ts-plugin';
/** 이 확장이 이해하는 타입 형식 버전(TypesGenerator.FORMAT). */
const TYPES_FORMAT = 1;
const TYPE_FILES = ['uiux-dom.d.ts', 'uiux-globals.d.ts', 'uiux-modules.d.ts', 'uiux-registry.d.ts'];

/** @typedef {{ root: string, kind: 'pack' | 'legacy', name: string, types: string[], typesFrom: 'game' | 'baseline' | 'none', gameTypesDir?: string }} Pack */

/** @type {Pack[]} */
let packs = [];
/** @type {vscode.StatusBarItem | undefined} */
let status;
/** @type {vscode.OutputChannel | undefined} */
let log;

/** @param {vscode.ExtensionContext} context */
async function activate(context) {
  log = vscode.window.createOutputChannel('Better UI/UX');
  status = vscode.window.createStatusBarItem(vscode.StatusBarAlignment.Left, 50);
  status.command = 'betterUiux.showPacks';
  context.subscriptions.push(log, status);
  context.subscriptions.push(vscode.commands.registerCommand('betterUiux.showPacks', showPacks));
  context.subscriptions.push(vscode.commands.registerCommand('betterUiux.refresh', () => refresh(context)));

  // manifest.json, .uiml 이 생기거나 없어지면, 게임이 타입을 다시 쓰면 다시 찾는다
  let timer;
  const later = () => {
    clearTimeout(timer);
    timer = setTimeout(() => refresh(context), 300);
  };
  for (const glob of ['**/manifest.json', '**/*.uiml', '**/config/better-uiux/types/uiux-modules.d.ts']) {
    const w = vscode.workspace.createFileSystemWatcher(glob);
    w.onDidCreate(later);
    w.onDidDelete(later);
    if (glob.endsWith('.d.ts') || glob.endsWith('manifest.json')) w.onDidChange(later);
    context.subscriptions.push(w);
  }
  context.subscriptions.push(vscode.workspace.onDidChangeWorkspaceFolders(later));
  const links = require('./links').register(context);        // UIML ↔ 스크립트(C2b)
  require('./styles').register(context, packFor);             // .uicss(C2c)
  require('./shaders').register(context);                       // .fsh/.glsl 완성·설명, shader("…") 인자 힌트(F10f)
  require('./xmlTools').register(context);                     // .uiml 의 XML 검사(게임과 같은 규칙)·XML 도구용 변환(F10h)
  /** @type {{ recheckOpen: () => void } | null} */
  let pack = null;
  const live = require('./live').register(context, () => packs, () => pack && pack.recheckOpen());   // 게임 자동 연결(C3b)
  pack = require('./packfiles').register(context, packFor, (p) => live.langFor(p));   // manifest.json, 번역 키(C2d, 번역 출처 ① 은 live)
  await refresh(context);
  pack.recheckOpen();                                          // 팩 목록이 생긴 뒤 열린 문서를 다시 본다
  return { packs: () => packs, refresh: () => refresh(context), checkLinks: () => links.checkAll(), live: () => live.info(), pollLive: () => live.poll(), domRoots: () => live.domRoots() };
}

function deactivate() {}

/** 팩을 다시 찾고 플러그인에 알린다. @param {vscode.ExtensionContext} context */
async function refresh(context) {
  packs = await findPacks(context.extensionPath);
  for (const p of packs) log?.appendLine(`[packs] ${p.kind} ${p.root} → types: ${p.typesFrom}${p.gameTypesDir ? ' (' + p.gameTypesDir + ')' : ''}`);
  await configurePlugin();
  updateStatus();
  return packs;
}

/** @param {string} extensionPath @returns {Promise<Pack[]>} */
async function findPacks(extensionPath) {
  /** @type {Pack[]} */
  const out = [];
  const seen = new Set();
  const manifests = await vscode.workspace.findFiles('**/manifest.json', '**/{node_modules,.git,build}/**', 500);
  for (const uri of manifests) {
    const m = readManifest(uri.fsPath);
    if (!m) continue;
    const root = path.dirname(uri.fsPath);
    if (seen.has(key(root))) continue;
    seen.add(key(root));
    out.push(withTypes({ root, kind: 'pack', name: typeof m.name === 'string' && m.name ? m.name : path.basename(root), types: [], typesFrom: 'none' }, extensionPath));
  }
  const docs = await vscode.workspace.findFiles('**/*.uiml', '**/{node_modules,.git,build}/**', 2000);
  for (const uri of docs) {
    const dir = path.dirname(uri.fsPath);
    if (out.some((p) => inside(dir, p.root))) continue;
    const root = legacyRoot(dir);
    if (seen.has(key(root))) continue;
    seen.add(key(root));
    out.push(withTypes({ root, kind: 'legacy', name: path.basename(root), types: [], typesFrom: 'none' }, extensionPath));
  }
  out.sort((a, b) => b.root.length - a.root.length);            // 안쪽 팩이 먼저 맞게
  return out;
}

/** manifest.json 이 UI 팩의 것이면 그 내용(아니면 null). 다른 프로젝트의 manifest.json 은 format 이 다르다. @param {string} file */
function readManifest(file) {
  try {
    const m = JSON.parse(fs.readFileSync(file, 'utf8'));
    return m && typeof m === 'object' && m.format === 1 ? m : null;
  } catch (e) {
    return null;
  }
}

/** 기존 폴더 방식의 루트: `.../config/better-uiux/ui` 아래면 그 ui 폴더, 아니면 .uiml 이 있는 폴더. @param {string} dir */
function legacyRoot(dir) {
  const parts = dir.split(/[\\/]/);
  for (let i = parts.length - 1; i >= 2; i--) {
    if (parts[i].toLowerCase() === 'ui' && parts[i - 1].toLowerCase() === 'better-uiux' && parts[i - 2].toLowerCase() === 'config') {
      return parts.slice(0, i + 1).join(path.sep);
    }
  }
  return dir;
}

/** 팩에 쓸 타입: 게임이 만든 것(같은 게임 설치 안) → 확장에 든 기준 타입. @param {Pack} p @param {string} extensionPath */
function withTypes(p, extensionPath) {
  const game = findGameTypes(p.root);
  if (game) {
    p.types = TYPE_FILES.map((f) => path.join(game, f));
    p.typesFrom = 'game';
    p.gameTypesDir = game;
    return p;
  }
  const bundled = path.join(extensionPath, 'types');
  if (TYPE_FILES.every((f) => fs.existsSync(path.join(bundled, f)))) {
    p.types = TYPE_FILES.map((f) => path.join(bundled, f));
    p.typesFrom = 'baseline';
  }
  return p;
}

/** 위로 올라가며 `config/better-uiux/types`(또는 `better-uiux/types`)를 찾는다. 형식이 맞지 않으면 건너뛴다. @param {string} start */
function findGameTypes(start) {
  let dir = start;
  for (let i = 0; i < 12; i++) {
    for (const c of [path.join(dir, 'config', 'better-uiux', 'types'), path.join(dir, 'types')]) {
      const modules = path.join(c, 'uiux-modules.d.ts');
      if (c.endsWith(path.join('better-uiux', 'types')) && fs.existsSync(modules) && TYPE_FILES.every((f) => fs.existsSync(path.join(c, f)))) {
        const fmt = typesFormat(modules);
        if (fmt === TYPES_FORMAT) return c;
        log?.appendLine(`[types] ${c}: format ${fmt} (this extension understands ${TYPES_FORMAT}) — using the bundled types instead`);
        if (fmt > TYPES_FORMAT) {
          vscode.window.showWarningMessage(`Better UI/UX: the game's script types are newer (format ${fmt}). Update the VS Code extension.`);
        }
      }
    }
    const up = path.dirname(dir);
    if (up === dir) break;
    dir = up;
  }
  return undefined;
}

/** 머리 줄 `// @uiux-types N` 의 N(없으면 0). @param {string} file */
function typesFormat(file) {
  try {
    const head = fs.readFileSync(file, 'utf8').slice(0, 200);
    const m = /@uiux-types\s+(\d+)/.exec(head);
    return m ? Number(m[1]) : 0;
  } catch (e) {
    return 0;
  }
}

async function configurePlugin() {
  const ts = vscode.extensions.getExtension('vscode.typescript-language-features');
  if (!ts) {
    log?.appendLine('[plugin] TypeScript extension not found');
    return;
  }
  const exports = ts.isActive ? ts.exports : await ts.activate();
  const api = exports && exports.getAPI ? exports.getAPI(0) : undefined;
  if (!api) {
    log?.appendLine('[plugin] TypeScript extension API unavailable');
    return;
  }
  api.configurePlugin(PLUGIN, { roots: packs.filter((p) => p.types.length).map((p) => ({ root: p.root, types: p.types })) });
}

function updateStatus() {
  if (!status) return;
  if (!packs.length) {
    status.hide();
    return;
  }
  const game = packs.filter((p) => p.typesFrom === 'game').length;
  status.text = `$(layers) UI/UX ${packs.length}`;
  status.tooltip = `Better UI/UX: ${packs.length} pack(s) — types from the game: ${game}, bundled: ${packs.length - game}`;
  status.show();
}

async function showPacks() {
  if (!packs.length) {
    vscode.window.showInformationMessage('Better UI/UX: no UI packs in this workspace.');
    return;
  }
  const pick = await vscode.window.showQuickPick(packs.map((p) => ({
    label: p.name,
    description: p.kind === 'pack' ? 'manifest.json' : 'config/better-uiux/ui',
    detail: `${p.root} — types: ${p.typesFrom === 'game' ? 'from the game (' + p.gameTypesDir + ')' : p.typesFrom === 'baseline' ? 'bundled (start the game once for this game\'s ids and mods)' : 'none'}`,
    p,
  })));
  if (pick) vscode.commands.executeCommand('revealInExplorer', vscode.Uri.file(pick.p.root));
}

/** 파일이 든 팩(안쪽 팩이 먼저, 없으면 undefined). @param {string} file */
function packFor(file) {
  return packs.find((p) => inside(file, p.root));
}

/** @param {string} p */
const key = (p) => p.replace(/\\/g, '/').toLowerCase();

/** @param {string} child @param {string} parent */
function inside(child, parent) {
  const c = key(child), p = key(parent);
  return c === p || c.startsWith(p + '/');
}

module.exports = { activate, deactivate, findGameTypes, legacyRoot, readManifest };

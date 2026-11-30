// @ts-check
'use strict';
const l10n = require('./l10n');
/**
 * manifest.json 과 번역 키(docs/editor-code-plan.md C2d, D1·D3). 분석은 packdata.js, 여기는 VS Code 쪽.
 *
 * manifest.json: 팩으로 알아본 폴더의 manifest(format 1)만 검사한다 — 모르는 키, 없는 entry/styles/hud/replaces 파일, 화면 id·팩 참조·foreignWidgets 형식.
 * 파일 값에서 정의로 이동.
 *
 * 번역 키(`{t:키}`, 스크립트의 `i18n.t('키'`·`.translate('키'`): 출처는 ① (C3 의 연결된 게임 — 아직 없음) ② 게임이 만든 스냅샷(`uiux-lang.json`,
 * 팩이 게임 설치 안이면) ③ 팩의 `lang/<언어>.json`. 자동 완성(값 함께), 마우스를 올리면 값, 정의로 이동(팩 언어 파일).
 * 없는 키 경고는 ②가 있을 때만(③만으로는 바닐라·모드 키를 몰라 헛경고가 된다). 팩 언어 파일끼리 빠진 키는 언어 파일에 알린다.
 */
const fs = require('fs');
const path = require('path');
const vscode = require('vscode');
const pd = require('./packdata');

/** @typedef {{ root: string, types: string[], typesFrom: string }} PackLike */

/**
 * @param {vscode.ExtensionContext} context
 * @param {(file: string) => PackLike | undefined} packFor
 * @param {(pack: PackLike) => { locale: string, values: Record<string, string>, en: Record<string, string> } | null} [liveLang] 연결된 게임의 번역 표(C3b)
 */
function register(context, packFor, liveLang = (/** @type {PackLike} */ _p) => /** @type {any} */ (null)) {
  const diags = vscode.languages.createDiagnosticCollection('better-uiux-pack');
  context.subscriptions.push(diags);

  /** 열린 문서의 글, 없으면 디스크. @param {string} file */
  const textOf = (file) => {
    const open = vscode.workspace.textDocuments.find((d) => d.uri.fsPath.toLowerCase() === file.toLowerCase());
    if (open) return open.getText();
    try {
      return fs.readFileSync(file, 'utf8');
    } catch (e) {
      return null;
    }
  };

  /** 팩의 언어 파일들: 언어 → { file, entries }. @param {PackLike} pack */
  function packLang(pack) {
    /** @type {Map<string, { file: string, entries: Map<string, { value: string, start: number, end: number }> }>} */
    const out = new Map();
    const dir = path.join(pack.root, 'lang');
    let names = [];
    try {
      names = fs.readdirSync(dir).filter((f) => /^[a-z]{2,3}_[a-z]{2,3}\.json$/i.test(f));
    } catch (e) {
      return out;
    }
    for (const n of names) {
      const file = path.join(dir, n);
      const text = textOf(file);
      if (text != null) out.set(n.slice(0, -5).toLowerCase(), { file, entries: pd.langEntries(text) });
    }
    return out;
  }

  /** 게임이 만든 번역 스냅샷(팩이 게임 설치 안일 때만). @param {PackLike} pack */
  function snapshot(pack) {
    const live = liveLang(pack);                             // ① 연결된 게임의 지금 번역 표가 먼저
    if (live) return live;
    if (pack.typesFrom !== 'game' || !pack.types.length) return null;
    try {
      const j = JSON.parse(fs.readFileSync(path.join(path.dirname(pack.types[0]), 'uiux-lang.json'), 'utf8'));
      return { locale: String(j.locale || ''), values: j.values || {}, en: j.en_us || j.values || {} };
    } catch (e) {
      return null;
    }
  }

  /** @param {string} file */
  const isScript = (file) => /\.(uijs|js|cjs)$/i.test(file);
  /** @param {string} file @param {PackLike} pack */
  const isManifest = (file, pack) => path.normalize(file).toLowerCase() === path.join(pack.root, 'manifest.json').toLowerCase();
  /** @param {string} file @param {PackLike} pack */
  const isLangFile = (file, pack) => path.normalize(path.dirname(file)).toLowerCase() === path.join(pack.root, 'lang').toLowerCase() && /\.json$/i.test(file);

  /** @param {vscode.TextDocument | string} docOrFile */
  function check(docOrFile) {
    const file = typeof docOrFile === 'string' ? docOrFile : docOrFile.uri.fsPath;
    const pack = packFor(file);
    const uri = vscode.Uri.file(file);
    if (!pack) {
      diags.delete(uri);
      return;
    }
    const text = textOf(file);
    if (text == null) return;
    const at = (/** @type {number} */ s, /** @type {number} */ e) => {
      const a = pos(text, s), b = pos(text, e);
      return new vscode.Range(a, b);
    };
    /** @type {vscode.Diagnostic[]} */
    const out = [];
    if (isManifest(file, pack)) {
      const problems = pd.checkManifest(text, (rel) => fs.existsSync(path.join(pack.root, rel)));
      for (const p of problems || []) out.push(diag(at(p.start, p.end), p.message, p.code, vscode.DiagnosticSeverity.Warning));
    }
    if (isLangFile(file, pack)) {
      const langs = packLang(pack);
      const mine = path.basename(file, '.json').toLowerCase();
      const own = langs.get(mine);
      if (own) {
        for (const [k, e] of own.entries) {
          const missing = [...langs.keys()].filter((l) => l !== mine && !langs.get(l).entries.has(k));
          if (missing.length) out.push(diag(at(e.start, e.end), l10n.t("Key missing from other language files: {0}", missing.map((l) => l + '.json').join(', ')), 'lang-missing-in-locale', vscode.DiagnosticSeverity.Information));
        }
      }
    } else if (/\.uiml$/i.test(file) || isScript(file) || isManifest(file, pack)) {
      const snap = snapshot(pack);
      if (snap) {
        const langs = packLang(pack);
        for (const r of pd.keyRefs(text, isScript(file))) {
          const known = [...langs.values()].some((l) => l.entries.has(r.key)) || r.key in snap.values || r.key in snap.en;
          if (!known) out.push(diag(at(r.start, r.end), l10n.t("Translation key not found in the pack language files or the game ({0}): {1}", snap.locale, r.key), 'unknown-lang-key', vscode.DiagnosticSeverity.Warning));
        }
      }
    }
    diags.set(uri, out);
  }

  const recheckOpen = () => vscode.workspace.textDocuments.forEach((d) => check(d));
  /** @type {Map<string, NodeJS.Timeout>} */
  const timers = new Map();
  const later = (/** @type {vscode.TextDocument} */ doc) => {
    const k = doc.uri.toString();
    clearTimeout(timers.get(k));
    timers.set(k, setTimeout(() => {
      check(doc);
      const pack = packFor(doc.uri.fsPath);
      if (pack && isLangFile(doc.uri.fsPath, pack)) recheckOpen();   // 언어 파일이 바뀌면 키를 쓰는 문서도
    }, 250));
  };
  context.subscriptions.push(vscode.workspace.onDidOpenTextDocument(later));
  context.subscriptions.push(vscode.workspace.onDidChangeTextDocument((e) => later(e.document)));
  context.subscriptions.push(vscode.workspace.onDidCloseTextDocument((d) => diags.delete(d.uri)));
  const w = vscode.workspace.createFileSystemWatcher('**/{lang/*.json,uiux-lang.json,manifest.json}');
  w.onDidChange(recheckOpen);
  w.onDidCreate(recheckOpen);
  w.onDidDelete(recheckOpen);
  context.subscriptions.push(w);

  const SELECTOR = [{ pattern: '**/*.uiml' }, { pattern: '**/*.{uijs,js,cjs}' }, { pattern: '**/manifest.json' }];

  /** 그 자리의 키(문자 위치 안). @param {vscode.TextDocument} doc @param {vscode.Position} p */
  const refAt = (doc, p) => {
    const off = doc.offsetAt(p);
    return pd.keyRefs(doc.getText(), isScript(doc.uri.fsPath)).find((r) => off >= r.start && off <= r.end);
  };

  context.subscriptions.push(vscode.languages.registerCompletionItemProvider(SELECTOR, {
    provideCompletionItems(doc, p) {
      const pack = packFor(doc.uri.fsPath);
      if (!pack) return undefined;
      const prefix = pd.keyPrefix(doc.lineAt(p.line).text.slice(0, p.character), isScript(doc.uri.fsPath));
      if (prefix == null) return undefined;
      const range = new vscode.Range(p.translate(0, -prefix.length), p);
      /** @type {Map<string, string>} */
      const all = new Map();
      for (const [, l] of packLang(pack)) for (const [k, e] of l.entries) if (!all.has(k)) all.set(k, e.value);
      const snap = snapshot(pack);
      if (snap) for (const [k, v] of Object.entries(snap.values)) if (!all.has(k)) all.set(k, String(v));
      return [...all.entries()].map(([k, v]) => {
        const item = new vscode.CompletionItem(k, vscode.CompletionItemKind.Text);
        item.range = range;
        item.detail = v.length > 60 ? v.slice(0, 57) + '…' : v;
        return item;
      });
    },
  }, ':', "'", '"', '.'));

  context.subscriptions.push(vscode.languages.registerHoverProvider(SELECTOR, {
    provideHover(doc, p) {
      const pack = packFor(doc.uri.fsPath);
      const r = pack && refAt(doc, p);
      if (!pack || !r) return undefined;
      const lines = [];
      for (const [locale, l] of packLang(pack)) {
        const e = l.entries.get(r.key);
        if (e) lines.push(l10n.t("Pack `{0}`: {1}", locale, e.value));
      }
      const snap = snapshot(pack);
      if (snap && r.key in snap.values) lines.push(l10n.t("Game `{0}`: {1}", snap.locale, String(snap.values[r.key])));
      if (snap && snap.locale !== 'en_us' && r.key in snap.en) lines.push(l10n.t("Game `en_us`: {0}", String(snap.en[r.key])));
      if (!lines.length) lines.push(snap ? l10n.t("(no translation)") : l10n.t("(not in the pack language files \u2014 vanilla and mod keys show once the game has written its snapshot)"));
      const md = new vscode.MarkdownString(`**${r.key}**\n\n` + lines.join('  \n'));
      return new vscode.Hover(md, new vscode.Range(doc.positionAt(r.start), doc.positionAt(r.end)));
    },
  }));

  context.subscriptions.push(vscode.languages.registerDefinitionProvider(SELECTOR, {
    provideDefinition(doc, p) {
      const pack = packFor(doc.uri.fsPath);
      if (!pack) return undefined;
      const off = doc.offsetAt(p);
      if (isManifest(doc.uri.fsPath, pack)) {
        const f = pd.manifestFiles(doc.getText()).find((x) => off >= x.start && off <= x.end);
        if (f) {
          const target = path.join(pack.root, f.rel);
          if (fs.existsSync(target)) return new vscode.Location(vscode.Uri.file(target), new vscode.Position(0, 0));
        }
      }
      const r = refAt(doc, p);
      if (!r) return undefined;
      const out = [];
      for (const [, l] of packLang(pack)) {
        const e = l.entries.get(r.key);
        const text = e && textOf(l.file);
        if (e && text != null) out.push(new vscode.Location(vscode.Uri.file(l.file), pos(text, e.start)));
      }
      return out;
    },
  }));

  recheckOpen();
  return { check, recheckOpen };
}

/** @param {string} text @param {number} offset */
function pos(text, offset) {
  const before = text.slice(0, offset).split('\n');
  return new vscode.Position(before.length - 1, before[before.length - 1].length);
}

/** @param {vscode.Range} range @param {string} message @param {string} code @param {vscode.DiagnosticSeverity} severity */
function diag(range, message, code, severity) {
  const d = new vscode.Diagnostic(range, message, severity);
  d.source = 'Better UI/UX';
  d.code = code;
  return d;
}

module.exports = { register };

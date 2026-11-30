// @ts-check
'use strict';
const l10n = require('./l10n');
/**
 * UIML ↔ 스크립트 연결(docs/editor-code-plan.md C2b). 분석은 uiml.js, 여기는 VS Code 쪽:
 *  - .uiml: `script:함수` 정의로 이동·자동 완성, 없는 함수와 없는 `<script src>` 파일 경고, `<script src>` 정의로 이동
 *  - .uijs: 그 스크립트를 불러오는 .uiml 어디에도 없는 id 를 `getElementById('x')`/`querySelector('#x')` 로 찾으면 경고
 * 열린 문서는 편집 중인 글을, 아니면 디스크의 글을 쓴다. 바뀌면(입력·저장·파일 생김/지움) 다시 계산한다.
 */
const fs = require('fs');
const path = require('path');
const vscode = require('vscode');
const { parseUiml, functionDefs, idUses, createsId, position, HOOKS } = require('./uiml');

const UIML = { pattern: '**/*.uiml' };
const SCRIPT_EXT = /\.(uijs|js|cjs)$/i;

/** @param {string} p */
const key = (p) => path.normalize(p).toLowerCase();

/** 열린 문서의 글, 없으면 디스크(못 읽으면 null). @param {string} file */
function textOf(file) {
  const open = vscode.workspace.textDocuments.find((d) => key(d.uri.fsPath) === key(file));
  if (open) return open.getText();
  try {
    return fs.readFileSync(file, 'utf8');
  } catch (e) {
    return null;
  }
}

/** `<script src>` 를 파일로(상대 경로만, 문서 폴더 기준). 팩 참조(`ns:pack/x`)는 null. @param {string} uimlFile @param {string} src */
function resolveSrc(uimlFile, src) {
  if (/^[a-z0-9_.-]+:/i.test(src)) return null;
  return path.resolve(path.dirname(uimlFile), src);
}

/** @param {vscode.ExtensionContext} context */
function register(context) {
  const diags = vscode.languages.createDiagnosticCollection('better-uiux');
  context.subscriptions.push(diags);
  /** @type {Map<string, string>} 소문자 경로 → 실제 경로 */
  const uimls = new Map();

  /** 이 .uiml 이 쓰는 스크립트 함수: 이름 → 위치. @param {string} file @param {string} text */
  function scriptFunctions(file, text) {
    const info = parseUiml(text);
    /** @type {Map<string, vscode.Location>} */
    const fns = new Map();
    for (const s of info.srcs) {
      const f = resolveSrc(file, s.src);
      const js = f ? textOf(f) : null;
      if (!f || js == null) continue;
      for (const d of functionDefs(js)) {
        if (!fns.has(d.name)) {
          const p = position(js, d.offset);
          fns.set(d.name, new vscode.Location(vscode.Uri.file(f), new vscode.Position(p.line, p.character)));
        }
      }
    }
    for (const s of info.inline) {
      for (const d of functionDefs(s.text)) {
        if (!fns.has(d.name)) {
          const p = position(text, s.offset + d.offset);
          fns.set(d.name, new vscode.Location(vscode.Uri.file(file), new vscode.Position(p.line, p.character)));
        }
      }
    }
    return { info, fns };
  }

  /** .uiml 하나의 진단. @param {string} file */
  function checkUiml(file) {
    const text = textOf(file);
    if (text == null) {
      diags.delete(vscode.Uri.file(file));
      return;
    }
    const { info, fns } = scriptFunctions(file, text);
    /** @type {vscode.Diagnostic[]} */
    const out = [];
    const range = (/** @type {number} */ s, /** @type {number} */ e) => {
      const a = position(text, s), b = position(text, e);
      return new vscode.Range(a.line, a.character, b.line, b.character);
    };
    for (const s of info.srcs) {
      const f = resolveSrc(file, s.src);
      if (f && !fs.existsSync(f)) out.push(diag(range(s.start, s.end), l10n.t("Script file not found: {0}", s.src), 'missing-script'));
    }
    for (const r of info.refs) {
      if (!fns.has(r.name)) {
        const hasScript = info.srcs.length || info.inline.length;
        out.push(diag(range(r.start, r.end), hasScript ? l10n.t("{0}=\"script:{1}\": this screen's scripts have no function {1}", r.attr, r.name)
          : l10n.t("{0}=\"script:{1}\": this screen has no <script>, so there is no function {1}", r.attr, r.name), 'missing-function'));
      }
    }
    diags.set(vscode.Uri.file(file), out);
  }

  /** 스크립트 하나의 id 진단: 그 스크립트를 불러오는 .uiml 들의 id 합. 불러오는 .uiml 이 없으면 진단하지 않는다. @param {string} file */
  function checkScript(file) {
    const users = [...uimls.values()].filter((u) => {
      const t = textOf(u);
      return t != null && parseUiml(t).srcs.some((s) => {
        const f = resolveSrc(u, s.src);
        return f != null && key(f) === key(file);
      });
    });
    const uri = vscode.Uri.file(file);
    const js = textOf(file);
    if (!users.length || js == null) {
      diags.delete(uri);
      return;
    }
    const ids = new Set();
    for (const u of users) for (const id of parseUiml(textOf(u) || '').ids) ids.add(id);
    /** @type {vscode.Diagnostic[]} */
    const out = [];
    for (const use of idUses(js)) {
      if (ids.has(use.id) || createsId(js, use.id)) continue;
      const a = position(js, use.start), b = position(js, use.end);
      out.push(diag(new vscode.Range(a.line, a.character, b.line, b.character),
        l10n.t("No element with id \"{0}\" in the screens that load this script ({1})", use.id, users.map((u) => path.basename(u)).join(', ')), 'unknown-id'));
    }
    diags.set(uri, out);
  }

  async function checkAll() {
    uimls.clear();
    for (const u of await vscode.workspace.findFiles('**/*.uiml', '**/{node_modules,.git,build}/**', 2000)) uimls.set(key(u.fsPath), u.fsPath);
    for (const f of uimls.values()) checkUiml(f);
    const scripts = new Set();
    for (const u of uimls.values()) {
      const t = textOf(u);
      if (t == null) continue;
      for (const s of parseUiml(t).srcs) {
        const f = resolveSrc(u, s.src);
        if (f && SCRIPT_EXT.test(f)) scripts.add(f);
      }
    }
    for (const s of scripts) checkScript(s);
  }

  /** 문서 하나가 바뀌었을 때: .uiml 이면 그것과 그 스크립트들, 스크립트면 그것과 그것을 쓰는 .uiml 들. @param {string} file */
  function changed(file) {
    if (/\.uiml$/i.test(file)) {
      uimls.set(key(file), file);
      checkUiml(file);
      const t = textOf(file);
      if (t) for (const s of parseUiml(t).srcs) {
        const f = resolveSrc(file, s.src);
        if (f) checkScript(f);
      }
    } else if (SCRIPT_EXT.test(file)) {
      checkScript(file);
      for (const u of uimls.values()) checkUiml(u);
    }
  }

  /** @type {Map<string, NodeJS.Timeout>} */
  const timers = new Map();
  const later = (/** @type {string} */ file) => {
    clearTimeout(timers.get(file));
    timers.set(file, setTimeout(() => changed(file), 300));
  };
  context.subscriptions.push(vscode.workspace.onDidChangeTextDocument((e) => later(e.document.uri.fsPath)));
  context.subscriptions.push(vscode.workspace.onDidOpenTextDocument((d) => later(d.uri.fsPath)));
  const w = vscode.workspace.createFileSystemWatcher('**/*.{uiml,uijs,js,cjs}');
  w.onDidCreate(() => checkAll());
  w.onDidDelete(() => checkAll());
  w.onDidChange((u) => later(u.fsPath));
  context.subscriptions.push(w);

  context.subscriptions.push(vscode.languages.registerDefinitionProvider(UIML, {
    provideDefinition(doc, pos) {
      const text = doc.getText(), off = doc.offsetAt(pos);
      const { info, fns } = scriptFunctions(doc.uri.fsPath, text);
      const ref = info.refs.find((r) => off >= r.start && off <= r.end);
      if (ref) return fns.get(ref.name);
      const src = info.srcs.find((s) => off >= s.start && off <= s.end);
      if (src) {
        const f = resolveSrc(doc.uri.fsPath, src.src);
        if (f && fs.existsSync(f)) return new vscode.Location(vscode.Uri.file(f), new vscode.Position(0, 0));
      }
      return undefined;
    },
  }));

  context.subscriptions.push(vscode.languages.registerCompletionItemProvider(UIML, {
    provideCompletionItems(doc, pos) {
      const before = doc.lineAt(pos.line).text.slice(0, pos.character);
      const m = /\bon[A-Za-z]+\s*=\s*["']\s*script:([\w$]*)$/.exec(before);
      if (!m) return undefined;
      const { fns } = scriptFunctions(doc.uri.fsPath, doc.getText());
      const range = new vscode.Range(pos.line, pos.character - m[1].length, pos.line, pos.character);
      return [...fns.entries()].map(([name, loc]) => {
        const item = new vscode.CompletionItem(name, vscode.CompletionItemKind.Function);
        item.range = range;
        item.detail = path.basename(loc.uri.fsPath) + ':' + (loc.range.start.line + 1);
        return item;
      });
    },
  }, ':'));

  checkAll();
  return { checkAll, diagnostics: diags };
}

/** @param {vscode.Range} range @param {string} message @param {string} code */
function diag(range, message, code) {
  const d = new vscode.Diagnostic(range, message, vscode.DiagnosticSeverity.Warning);
  d.source = 'Better UI/UX';
  d.code = code;
  return d;
}

module.exports = { register, HOOKS };

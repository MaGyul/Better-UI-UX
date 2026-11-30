// @ts-check
'use strict';
const l10n = require('./l10n');
/**
 * .uicss 편집 지원(docs/editor-code-plan.md C2c). 분석은 uicss.js, 여기는 VS Code 쪽:
 *  - 속성·값 자동 완성과 설명(게임의 `uiux-css.json`: 팩이 쓰는 타입 폴더 → 확장에 든 기준), 모르는 속성 경고(`--변수` 는 빼고)
 *  - 색 미리보기/고르기: .uicss 선언 값과 .uiml 속성 값의 `#RGB #RGBA #RRGGBB #RRGGBBAA`(알파가 뒤 — 게임과 같다)
 *  - `var(--x)` 정의로 이동: 같은 파일 → 같은 팩의 다른 .uicss
 */
const fs = require('fs');
const path = require('path');
const vscode = require('vscode');
const css = require('./uicss');

const UICSS = { language: 'uicss' };
const UIML = { pattern: '**/*.uiml' };

/**
 * @param {vscode.ExtensionContext} context
 * @param {(file: string) => { root: string, types: string[] } | undefined} packFor 파일이 든 팩
 */
function register(context, packFor) {
  const diags = vscode.languages.createDiagnosticCollection('better-uiux-css');
  context.subscriptions.push(diags);

  /** @type {Map<string, { mtime: number, props: Map<string, string[]> }>} */
  const cache = new Map();

  /** 이 파일에 맞는 속성 표(이름 → 값 후보). @param {string} file */
  function propsFor(file) {
    const pack = packFor(file);
    const candidates = [];
    if (pack && pack.types.length) candidates.push(path.join(path.dirname(pack.types[0]), 'uiux-css.json'));
    candidates.push(path.join(context.extensionPath, 'types', 'uiux-css.json'));
    for (const f of candidates) {
      try {
        const st = fs.statSync(f);
        const hit = cache.get(f);
        if (hit && hit.mtime === st.mtimeMs) return hit.props;
        const json = JSON.parse(fs.readFileSync(f, 'utf8'));
        const props = new Map(Object.entries(json.properties || {}).map(([k, v]) => [k.toLowerCase(), Array.isArray(v) ? v.map(String) : []]));
        cache.set(f, { mtime: st.mtimeMs, props });
        return props;
      } catch (e) {
        // 다음 후보
      }
    }
    return new Map();
  }

  /** @param {vscode.TextDocument} doc */
  function check(doc) {
    if (doc.languageId !== 'uicss') return;
    const props = propsFor(doc.uri.fsPath);
    if (!props.size) return;
    const text = doc.getText();
    /** @type {vscode.Diagnostic[]} */
    const out = [];
    for (const d of css.declarations(text)) {
      if (d.prop.startsWith('--') || props.has(d.prop.toLowerCase())) continue;
      const near = closest(d.prop.toLowerCase(), [...props.keys()]);
      const diag = new vscode.Diagnostic(new vscode.Range(doc.positionAt(d.propStart), doc.positionAt(d.propEnd)),
        near ? l10n.t("Unknown Better UI/UX property: {0} (did you mean {1}?)", d.prop, near) : l10n.t("Unknown Better UI/UX property: {0}", d.prop), vscode.DiagnosticSeverity.Warning);
      diag.source = 'Better UI/UX';
      diag.code = 'unknown-property';
      out.push(diag);
    }
    diags.set(doc.uri, out);
  }

  /** @type {Map<string, NodeJS.Timeout>} */
  const timers = new Map();
  const later = (/** @type {vscode.TextDocument} */ doc) => {
    if (doc.languageId !== 'uicss') return;
    const k = doc.uri.toString();
    clearTimeout(timers.get(k));
    timers.set(k, setTimeout(() => check(doc), 250));
  };
  context.subscriptions.push(vscode.workspace.onDidOpenTextDocument(later));
  context.subscriptions.push(vscode.workspace.onDidChangeTextDocument((e) => later(e.document)));
  context.subscriptions.push(vscode.workspace.onDidCloseTextDocument((d) => diags.delete(d.uri)));
  vscode.workspace.textDocuments.forEach(later);

  context.subscriptions.push(vscode.languages.registerCompletionItemProvider(UICSS, {
    provideCompletionItems(doc, pos) {
      const ctx = css.completionContext(doc.getText(), doc.offsetAt(pos));
      if (!ctx) return undefined;
      const props = propsFor(doc.uri.fsPath);
      const range = new vscode.Range(pos.translate(0, -ctx.prefix.length), pos);
      if (ctx.kind === 'property') {
        return [...props.keys()].map((p) => {
          const item = new vscode.CompletionItem(p, vscode.CompletionItemKind.Property);
          item.range = range;
          item.insertText = new vscode.SnippetString(p + ': $0;');
          item.command = { title: '', command: 'editor.action.triggerSuggest' };
          return item;
        });
      }
      const values = props.get(ctx.prop.toLowerCase()) || [];
      return values.map((v) => {
        const item = new vscode.CompletionItem(v, /^#/.test(v) ? vscode.CompletionItemKind.Color : vscode.CompletionItemKind.Value);
        item.range = range;
        return item;
      });
    },
  }, ':', ' ', '-'));

  context.subscriptions.push(vscode.languages.registerHoverProvider(UICSS, {
    provideHover(doc, pos) {
      const off = doc.offsetAt(pos);
      const d = css.declarations(doc.getText()).find((x) => off >= x.propStart && off <= x.propEnd);
      if (!d || d.prop.startsWith('--')) return undefined;
      const values = propsFor(doc.uri.fsPath).get(d.prop.toLowerCase());
      if (!values) return undefined;
      const md = new vscode.MarkdownString(`**${d.prop}** — Better UI/UX`);
      if (values.length) md.appendMarkdown('\n\n' + values.slice(0, 24).map((v) => '`' + v + '`').join(' '));
      return new vscode.Hover(md, new vscode.Range(doc.positionAt(d.propStart), doc.positionAt(d.propEnd)));
    },
  }));

  const colorProvider = {
    /** @param {vscode.TextDocument} doc */
    provideDocumentColors(doc) {
      const text = doc.getText();
      const found = doc.languageId === 'uicss' ? css.cssColors(text) : css.uimlColors(text);
      return found.map((c) => new vscode.ColorInformation(new vscode.Range(doc.positionAt(c.start), doc.positionAt(c.end)), new vscode.Color(c.r, c.g, c.b, c.a)));
    },
    /** @param {vscode.Color} color @param {{ range: vscode.Range }} where */
    provideColorPresentations(color, where) {
      const p = new vscode.ColorPresentation(css.formatHex({ r: color.red, g: color.green, b: color.blue, a: color.alpha }));
      p.textEdit = new vscode.TextEdit(where.range, p.label);
      return [p];
    },
  };
  context.subscriptions.push(vscode.languages.registerColorProvider(UICSS, colorProvider));
  context.subscriptions.push(vscode.languages.registerColorProvider(UIML, colorProvider));

  context.subscriptions.push(vscode.languages.registerDefinitionProvider(UICSS, {
    async provideDefinition(doc, pos) {
      const v = css.varAt(doc.getText(), doc.offsetAt(pos));
      if (!v) return undefined;
      const own = css.customPropertyDefs(doc.getText()).filter((d) => d.name === v.name);
      if (own.length) return own.map((d) => new vscode.Location(doc.uri, doc.positionAt(d.start)));
      const pack = packFor(doc.uri.fsPath);
      const base = pack ? vscode.Uri.file(pack.root) : vscode.workspace.getWorkspaceFolder(doc.uri)?.uri;
      if (!base) return undefined;
      const out = [];
      for (const uri of await vscode.workspace.findFiles(new vscode.RelativePattern(base, '**/*.uicss'), '**/node_modules/**', 200)) {
        if (uri.toString() === doc.uri.toString()) continue;
        const text = fs.readFileSync(uri.fsPath, 'utf8');
        for (const d of css.customPropertyDefs(text)) {
          if (d.name !== v.name) continue;
          const p = text.slice(0, d.start).split('\n');
          out.push(new vscode.Location(uri, new vscode.Position(p.length - 1, p[p.length - 1].length)));
        }
      }
      return out;
    },
  }));

  return { check };
}

/** 철자가 가장 가까운 이름(편집 거리 2 이하, 없으면 undefined). @param {string} word @param {string[]} names */
function closest(word, names) {
  let best, bestD = 3;
  for (const n of names) {
    if (Math.abs(n.length - word.length) >= bestD) continue;
    const d = distance(word, n);
    if (d < bestD) {
      bestD = d;
      best = n;
    }
  }
  return best;
}

/** @param {string} a @param {string} b */
function distance(a, b) {
  const row = Array.from({ length: b.length + 1 }, (_, i) => i);
  for (let i = 1; i <= a.length; i++) {
    let prev = row[0];
    row[0] = i;
    for (let j = 1; j <= b.length; j++) {
      const t = row[j];
      row[j] = Math.min(row[j] + 1, row[j - 1] + 1, prev + (a[i - 1] === b[j - 1] ? 0 : 1));
      prev = t;
    }
  }
  return row[b.length];
}

module.exports = { register };

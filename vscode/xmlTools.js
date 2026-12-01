// @ts-check
'use strict';
const l10n = require('./l10n');
/**
 * .uiml 의 XML 검사와 "XML 도구가 받는 꼴로" 바꾸기(docs/code-fix-plan.md F10h, D33). 분석은 uimlXml.js(게임과 같은 규칙), 여기는 VS Code 쪽:
 *  - .uiml 은 언어 `uiml` 로 연다(XML 확장이 엄격한 XML 로 검사하지 않게). 잘 짜임 검사는 게임과 같은 규칙으로 여기서 한다.
 *  - 설정 `betterUiux.uimlAsXml` 을 켜면 .uiml 을 언어 `xml` 로 연다(XSD 자동 완성·검사를 쓰는 사람). 그때는 XML 확장이 검사한다.
 *  - 코드 작업·명령: 인라인 script·style 을 CDATA 로, 식 속성의 `<`·`&` 를 엔티티로(파일 하나, 작업 영역의 모든 .uiml). 게임은 같게 읽는다.
 */
const vscode = require('vscode');
const xml = require('./uimlXml');

/** @param {vscode.TextDocument} doc */
function isUiml(doc) { return /\.uiml$/i.test(doc.uri.fsPath); }

function asXml() { return vscode.workspace.getConfiguration('betterUiux').get('uimlAsXml', false) === true; }

/** @param {vscode.ExtensionContext} context */
function register(context) {
  const diags = vscode.languages.createDiagnosticCollection('better-uiux-xml');
  context.subscriptions.push(diags);

  /** 설정에 맞는 언어로 연다. @param {vscode.TextDocument} doc */
  async function language(doc) {
    if (!isUiml(doc)) return doc;
    const want = asXml() ? 'xml' : 'uiml';
    if (doc.languageId === want || (doc.languageId !== 'xml' && doc.languageId !== 'uiml')) return doc;   // 사용자가 다른 언어로 바꾼 것은 그대로
    try {
      return await vscode.languages.setTextDocumentLanguage(doc, want);
    } catch (e) {
      return doc;
    }
  }

  /** @param {vscode.TextDocument} doc */
  function check(doc) {
    if (!isUiml(doc)) return;
    if (doc.languageId !== 'uiml') {                         // xml 이면 XML 확장이 검사한다(엄격한 규칙): 겹쳐 보이지 않게 비운다
      diags.delete(doc.uri);
      return;
    }
    const text = doc.getText();
    diags.set(doc.uri, xml.check(text).map((p) => {
      const d = new vscode.Diagnostic(new vscode.Range(doc.positionAt(p.offset), doc.positionAt(p.offset + p.length)),
        l10n.t(p.template, ...p.args), vscode.DiagnosticSeverity.Error);
      d.source = 'Better UI/UX';
      d.code = 'uiml-xml';
      return d;
    }));
  }

  /** 문서 전체를 엄격한 XML 로 바꾸는 편집(바꿀 것이 없으면 null). @param {vscode.TextDocument} doc */
  function strictEdit(doc) {
    const text = doc.getText();
    const next = xml.strictify(text);
    if (next === text) return null;
    const edit = new vscode.WorkspaceEdit();
    edit.replace(doc.uri, new vscode.Range(doc.positionAt(0), doc.positionAt(text.length)), next);
    return edit;
  }

  context.subscriptions.push(
    vscode.workspace.onDidOpenTextDocument(async (d) => check(await language(d))),
    vscode.workspace.onDidChangeTextDocument((e) => check(e.document)),
    vscode.workspace.onDidCloseTextDocument((d) => diags.delete(d.uri)),
    vscode.workspace.onDidChangeConfiguration(async (e) => {
      if (!e.affectsConfiguration('betterUiux.uimlAsXml')) return;
      for (const d of vscode.workspace.textDocuments) check(await language(d));
    }),
    vscode.languages.registerCodeActionsProvider([{ language: 'uiml' }, { language: 'xml', pattern: '**/*.uiml' }], {
      provideCodeActions(doc) {
        const edit = strictEdit(doc);
        if (!edit) return [];
        const a = new vscode.CodeAction(l10n.t('Make valid for XML tools (CDATA, &lt; &amp;)'), vscode.CodeActionKind.RefactorRewrite);
        a.edit = edit;
        return [a];
      }
    }, { providedCodeActionKinds: [vscode.CodeActionKind.RefactorRewrite] }),
    vscode.commands.registerCommand('betterUiux.strictXml', async () => {
      const ed = vscode.window.activeTextEditor;
      if (!ed || !isUiml(ed.document)) {
        vscode.window.showWarningMessage(l10n.t('Better UI/UX: open a .uiml file first.'));
        return;
      }
      const edit = strictEdit(ed.document);
      if (!edit) {
        vscode.window.showInformationMessage(l10n.t('Better UI/UX: this file is already valid for XML tools.'));
        return;
      }
      await vscode.workspace.applyEdit(edit);
    }),
    vscode.commands.registerCommand('betterUiux.strictXmlAll', async () => {
      const files = await vscode.workspace.findFiles('**/*.uiml', '**/{node_modules,.git,build}/**', 5000);
      const all = new vscode.WorkspaceEdit();
      let changed = 0;
      for (const f of files) {
        const doc = await vscode.workspace.openTextDocument(f);
        const text = doc.getText();
        const next = xml.strictify(text);
        if (next === text) continue;
        all.replace(f, new vscode.Range(doc.positionAt(0), doc.positionAt(text.length)), next);
        changed++;
      }
      if (changed) await vscode.workspace.applyEdit(all);
      vscode.window.showInformationMessage(l10n.t('Better UI/UX: {0} of {1} .uiml files changed (not saved yet).', changed, files.length));
    })
  );
  (async () => {
    for (const d of vscode.workspace.textDocuments) check(await language(d));
  })();
  return { check: (/** @type {vscode.TextDocument} */ d) => check(d) };
}

module.exports = { register };

// @ts-check
'use strict';
/**
 * 팩 GLSL 셰이더(F10f) — VS Code 연결: .fsh/.glsl 에서 모드가 넣는 값·도우미의 완성과 설명, .uicss·.uiml 의 shader("경로", …) 안에서
 * 그 셰이더의 uniform 순서·타입을 인자 힌트로 보인다(경로는 이미지처럼 그 파일 위치 기준).
 */
const vscode = require('vscode');
const path = require('path');
const fs = require('fs');
const { PROVIDED, uniforms, shaderCallAt, argHint } = require('./glsl');

/** @param {vscode.ExtensionContext} context */
function register(context) {
  const glsl = { language: 'glsl' };
  context.subscriptions.push(vscode.languages.registerCompletionItemProvider(glsl, {
    provideCompletionItems() {
      return PROVIDED.map((p) => {
        const item = new vscode.CompletionItem(p.name, p.kind === 'function' ? vscode.CompletionItemKind.Function : vscode.CompletionItemKind.Variable);
        item.detail = p.detail + ' — Better UI/UX';
        item.documentation = new vscode.MarkdownString(vscode.l10n.t(p.doc));
        if (p.name === 'effect') {
          item.insertText = new vscode.SnippetString('vec4 effect(vec2 uv, vec4 color) {\n\t${1:return color;}\n}');
          item.kind = vscode.CompletionItemKind.Snippet;
        }
        return item;
      });
    },
  }));
  context.subscriptions.push(vscode.languages.registerHoverProvider(glsl, {
    provideHover(doc, pos) {
      const range = doc.getWordRangeAtPosition(pos, /\w+/);
      if (!range) return null;
      const p = PROVIDED.find((x) => x.name === doc.getText(range));
      if (!p) return null;
      return new vscode.Hover(new vscode.MarkdownString().appendCodeblock(p.detail, 'glsl').appendMarkdown(vscode.l10n.t(p.doc)), range);
    },
  }));
  const sig = {
    provideSignatureHelp(/** @type {vscode.TextDocument} */ doc, /** @type {vscode.Position} */ pos) {
      const at = shaderCallAt(doc.getText(), doc.offsetAt(pos));
      if (!at || !at.path || at.path.includes('://') || at.path.includes(':')) return null;
      const file = path.resolve(path.dirname(doc.uri.fsPath), at.path);
      let text;
      try {
        text = fs.readFileSync(file, 'utf8');
      } catch {
        return null;
      }
      const us = uniforms(text);
      if (us.length === 0) return null;
      const label = 'shader("' + at.path + '", ' + us.map((u) => u.type + ' ' + u.name).join(', ') + ')';
      const info = new vscode.SignatureInformation(label, new vscode.MarkdownString(vscode.l10n.t('Arguments go to the shader\'s uniforms in this order.')));
      info.parameters = us.map((u) => new vscode.ParameterInformation(u.type + ' ' + u.name,
          new vscode.MarkdownString(argHint(u.type) + (u.init ? ' — ' + vscode.l10n.t('default {0}', u.init) : ''))));
      const help = new vscode.SignatureHelp();
      help.signatures = [info];
      help.activeSignature = 0;
      help.activeParameter = Math.min(at.arg, us.length - 1);
      return help;
    },
  };
  context.subscriptions.push(vscode.languages.registerSignatureHelpProvider([{ language: 'uicss' }, { language: 'uiml' }], sig, '(', ','));
}

module.exports = { register };

// @ts-check
'use strict';
/**
 * VS Code 안에서 도는 시험(runTest.js 가 띄운다). `.uijs` 가 JavaScript 로 열리고, TS 플러그인 덕분에 jsconfig.json 프로젝트에 들어가
 * 전역 타입·모듈 타입·`.uijs` require 를 아는지 진단과 자동 완성으로 확인한다.
 */
const fs = require('fs');
const path = require('path');
const vscode = require('vscode');

const WORKSPACE = process.env.UIUX_TEST_WORKSPACE || '';
const RESULT = process.env.UIUX_TEST_RESULT || '';

/** 있어야 하는 오류(메시지 일부)와 줄(0부터). */
const EXPECTED = [
  { line: 15, text: "Property 'nope' does not exist on type" },                 // mc.nope()
  { line: 16, text: "Cannot find name 'undefinedVar'" },
  { line: 17, text: "Property 'missing' does not exist on type 'typeof import(" }, // util.uijs 를 실제로 해석했다
  { line: 18, text: "Property 'nope' does not exist on type 'typeof import(\"uiux:player\")'" },
];

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

async function diagnosticsFor(uri, timeoutMs) {
  const end = Date.now() + timeoutMs;
  let last = [];
  while (Date.now() < end) {
    last = vscode.languages.getDiagnostics(uri);
    if (EXPECTED.every((x) => last.some((d) => d.range.start.line === x.line && d.message.includes(x.text)))) return last;
    await sleep(500);
  }
  return last;
}

async function run() {
  const report = { ok: false, checks: [], diagnostics: [] };
  const check = (name, ok, detail) => report.checks.push({ name, ok: !!ok, detail });
  try {
    const shop = vscode.Uri.file(path.join(WORKSPACE, 'shop.uijs'));
    const doc = await vscode.workspace.openTextDocument(shop);
    await vscode.window.showTextDocument(doc);
    check('.uijs 는 javascript 언어로 열린다', doc.languageId === 'javascript', doc.languageId);

    const diags = await diagnosticsFor(shop, 90_000);
    report.diagnostics = diags.map((d) => `${d.range.start.line + 1}: ${d.message}`);
    for (const x of EXPECTED) {
      check(`오류 표시: 줄 ${x.line + 1} "${x.text}"`, diags.some((d) => d.range.start.line === x.line && d.message.includes(x.text)));
    }
    const unexpected = diags.filter((d) => d.severity === vscode.DiagnosticSeverity.Error && !EXPECTED.some((x) => x.line === d.range.start.line));
    check('그 밖의 줄에는 오류가 없다(require ./util.uijs, ./helper, uiux:player, document, mc)', unexpected.length === 0,
      unexpected.map((d) => `${d.range.start.line + 1}: ${d.message}`));

    check('.uijs 에는 "ES 모듈로 바꾸기" 제안이 없다(게임은 require 만 된다)', !diags.some((d) => String(d.code) === '80001'),
      diags.filter((d) => String(d.code) === '80001').map((d) => d.message));

    // 자동 완성: mc. 다음에 command
    const pos = new vscode.Position(7, '  mc.'.length);
    /** @type {vscode.CompletionList} */
    const list = await vscode.commands.executeCommand('vscode.executeCompletionItemProvider', shop, pos);
    const labels = (list ? list.items : []).map((i) => (typeof i.label === 'string' ? i.label : i.label.label));
    check('자동 완성: mc. → command', labels.includes('command'), labels.slice(0, 20));

    // require 한 .uijs 의 정의로 이동
    const defs = await vscode.commands.executeCommand('vscode.executeDefinitionProvider', shop, new vscode.Position(8, '  util.a'.length));
    const targets = (defs || []).map((d) => (d.targetUri || d.uri).fsPath);
    check('정의로 이동: util.add → util.uijs', targets.some((t) => t.toLowerCase().endsWith('util.uijs')), targets);

    report.ok = report.checks.every((c) => c.ok);
  } catch (e) {
    report.checks.push({ name: 'exception', ok: false, detail: String(e && e.stack ? e.stack : e) });
  }
  if (RESULT) fs.writeFileSync(RESULT, JSON.stringify(report, null, 2));
  if (!report.ok) throw new Error('확장 시험 실패: ' + report.checks.filter((c) => !c.ok).map((c) => c.name).join(', '));
}

module.exports = { run };

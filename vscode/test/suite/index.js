// @ts-check
'use strict';
/**
 * VS Code 안에서 도는 시험(runTest.js 가 띄운다). 세 작업 영역 폴더(A jsconfig, B 팩 폴더만, C 게임 설치 안의 팩)의 shop.uijs 마다
 * 일부러 틀린 줄에만 오류가 나는지, 자동 완성·정의로 이동이 되는지 본다. C 는 게임이 만든 타입에만 있는 모듈(testmod:extra)도 알아야 한다.
 */
const fs = require('fs');
const path = require('path');
const vscode = require('vscode');

const RESULT = process.env.UIUX_TEST_RESULT || '';
const FOLDERS = [
  { name: 'A withconfig', dir: process.env.UIUX_TEST_A || '', extra: [] },
  { name: 'B pack', dir: process.env.UIUX_TEST_B || '', extra: [] },
  { name: 'C game', dir: process.env.UIUX_TEST_C || '', extra: [{ line: 21, text: "Property 'nope' does not exist on type 'typeof import(\"testmod:extra\")'" }] },
];

/** 모든 폴더에 공통인, 있어야 하는 오류(메시지 일부)와 줄(0부터). */
const EXPECTED = [
  { line: 15, text: "Property 'nope' does not exist on type" },                 // mc.nope()
  { line: 16, text: "Cannot find name 'undefinedVar'" },
  { line: 17, text: "Property 'missing' does not exist on type 'typeof import(" }, // util.uijs 를 실제로 해석했다
  { line: 18, text: "Property 'nope' does not exist on type 'typeof import(\"uiux:player\")'" },
];

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

/** 값이 생길 때까지 기다린다(없으면 undefined). @template T @param {() => T} fn @param {number} ms @returns {Promise<T | undefined>} */
async function waitFor(fn, ms) {
  const end = Date.now() + ms;
  while (Date.now() < end) {
    const v = fn();
    if (v) return v;
    await sleep(250);
  }
  return undefined;
}

async function diagnosticsFor(uri, expected, timeoutMs) {
  const end = Date.now() + timeoutMs;
  let last = [];
  while (Date.now() < end) {
    last = vscode.languages.getDiagnostics(uri);
    if (expected.every((x) => last.some((d) => d.range.start.line === x.line && d.message.includes(x.text)))) return last;
    await sleep(500);
  }
  return last;
}

async function run() {
  const report = { ok: false, checks: [], diagnostics: {} };
  const check = (name, ok, detail) => report.checks.push({ name, ok: !!ok, detail });
  try {
    const me = vscode.extensions.getExtension('magyul.better-uiux');
    check('확장이 켜진다', !!me);
    const api = me && (me.isActive ? me.exports : await me.activate());
    const packs = api ? api.packs() : [];
    const byDir = (d) => packs.find((p) => p.root.toLowerCase() === d.toLowerCase());
    check('B: manifest.json 팩을 찾고 기준 타입을 쓴다', byDir(FOLDERS[1].dir) && byDir(FOLDERS[1].dir).typesFrom === 'baseline', packs.map((p) => `${p.root} ${p.typesFrom}`));
    check('C: 게임 설치 안의 팩은 게임이 만든 타입을 쓴다', byDir(FOLDERS[2].dir) && byDir(FOLDERS[2].dir).typesFrom === 'game');
    check('A: manifest 없이 .uiml 이 있으면 기존 폴더 방식 팩(타입은 jsconfig 가 넣어 중복되지 않아야 한다)', byDir(FOLDERS[0].dir) && byDir(FOLDERS[0].dir).kind === 'legacy');

    for (const f of FOLDERS) {
      const shop = vscode.Uri.file(path.join(f.dir, 'shop.uijs'));
      const doc = await vscode.workspace.openTextDocument(shop);
      await vscode.window.showTextDocument(doc);
      const expected = EXPECTED.concat(f.extra);
      const diags = await diagnosticsFor(shop, expected, 90_000);
      report.diagnostics[f.name] = diags.map((d) => `${d.range.start.line + 1}: ${d.message}`);
      for (const x of expected) {
        check(`${f.name}: 줄 ${x.line + 1} 오류 "${x.text}"`, diags.some((d) => d.range.start.line === x.line && d.message.includes(x.text)));
      }
      const unexpected = diags.filter((d) => d.severity === vscode.DiagnosticSeverity.Error && !expected.some((x) => x.line === d.range.start.line));
      check(`${f.name}: 그 밖의 줄에는 오류가 없다(중복 선언 없음)`, unexpected.length === 0, unexpected.map((d) => `${d.range.start.line + 1}: ${d.message}`));
      check(`${f.name}: "ES 모듈로 바꾸기" 제안 없음`, !diags.some((d) => String(d.code) === '80001'));

      /** @type {vscode.CompletionList} */
      const list = await vscode.commands.executeCommand('vscode.executeCompletionItemProvider', shop, new vscode.Position(7, '  mc.'.length));
      const labels = (list ? list.items : []).map((i) => (typeof i.label === 'string' ? i.label : i.label.label));
      check(`${f.name}: 자동 완성 mc. → command`, labels.includes('command'));

      const defs = await vscode.commands.executeCommand('vscode.executeDefinitionProvider', shop, new vscode.Position(8, '  util.a'.length));
      const targets = (defs || []).map((d) => (d.targetUri || d.uri).fsPath);
      check(`${f.name}: 정의로 이동 util.add → util.uijs`, targets.some((t) => t.toLowerCase().endsWith('util.uijs')), targets);

      // C2b: UIML ↔ 스크립트
      check(`${f.name}: script:buy 로 불리는 buy 에는 "읽지 않음" 표시가 없다`, !diags.some((d) => d.range.start.line === 6 && d.message.includes("'buy' is declared")),
        diags.filter((d) => d.range.start.line === 6).map((d) => d.message));
      const idWarn = await waitFor(() => vscode.languages.getDiagnostics(shop).find((d) => d.code === 'unknown-id'), 20_000);
      check(`${f.name}: 화면에 없는 id 경고(줄 20 'nosuch')`, idWarn && idWarn.range.start.line === 19 && idWarn.message.includes('nosuch'), idWarn && idWarn.message);
      check(`${f.name}: 화면에 있는 id('buy')는 경고하지 않는다`, !vscode.languages.getDiagnostics(shop).some((d) => d.code === 'unknown-id' && d.range.start.line === 11));

      const index = vscode.Uri.file(path.join(f.dir, 'index.uiml'));
      const idoc = await vscode.workspace.openTextDocument(index);
      await vscode.window.showTextDocument(idoc);
      const missingFn = await waitFor(() => vscode.languages.getDiagnostics(index).find((d) => d.code === 'missing-function'), 20_000);
      check(`${f.name}: .uiml 의 없는 script 함수 경고(nosuchFn)`, missingFn && missingFn.range.start.line === 5 && missingFn.message.includes('nosuchFn'));
      check(`${f.name}: .uiml 의 없는 스크립트 파일 경고(missing.uijs)`, vscode.languages.getDiagnostics(index).some((d) => d.code === 'missing-script' && d.range.start.line === 2));
      check(`${f.name}: 있는 함수(script:buy)는 경고하지 않는다`, !vscode.languages.getDiagnostics(index).some((d) => d.code === 'missing-function' && d.range.start.line === 4));
      const buyCol = idoc.lineAt(4).text.indexOf('script:buy') + 'script:'.length + 1;
      const fnDefs = await vscode.commands.executeCommand('vscode.executeDefinitionProvider', index, new vscode.Position(4, buyCol));
      const fnTarget = (fnDefs || []).map((d) => `${path.basename((d.targetUri || d.uri).fsPath)}:${(d.targetRange || d.range).start.line}`);
      check(`${f.name}: script:buy 정의로 이동 → shop.uijs 7번 줄`, fnTarget.includes('shop.uijs:6'), fnTarget);
      const sellCol = idoc.lineAt(5).text.indexOf('script:') + 'script:'.length;
      /** @type {vscode.CompletionList} */
      const fnList = await vscode.commands.executeCommand('vscode.executeCompletionItemProvider', index, new vscode.Position(5, sellCol));
      const fnLabels = (fnList ? fnList.items : []).map((i) => (typeof i.label === 'string' ? i.label : i.label.label));
      check(`${f.name}: script: 다음 자동 완성에 buy`, fnLabels.includes('buy'), fnLabels.slice(0, 10));
      const uimlColors = await vscode.commands.executeCommand('vscode.executeDocumentColorProvider', index);
      check(`${f.name}: .uiml 속성 색 미리보기(#20304080)`, (uimlColors || []).some((c) => c.range.start.line === 4 && Math.abs(c.color.alpha - 0x80 / 255) < 0.01));

      // C2c: .uicss
      const theme = vscode.Uri.file(path.join(f.dir, 'theme.uicss'));
      const tdoc = await vscode.workspace.openTextDocument(theme);
      await vscode.window.showTextDocument(tdoc);
      check(`${f.name}: .uicss 는 uicss 언어로 열린다`, tdoc.languageId === 'uicss', tdoc.languageId);
      const unknown = await waitFor(() => vscode.languages.getDiagnostics(theme).find((d) => d.code === 'unknown-property'), 20_000);
      check(`${f.name}: 모르는 속성 경고(colr → color?)`, unknown && unknown.range.start.line === 3 && unknown.message.includes('color'), unknown && unknown.message);
      check(`${f.name}: 아는 속성·--변수는 경고하지 않는다`, vscode.languages.getDiagnostics(theme).filter((d) => d.code === 'unknown-property').length === 1);
      /** @type {vscode.CompletionList} */
      const propList = await vscode.commands.executeCommand('vscode.executeCompletionItemProvider', theme, new vscode.Position(2, '  pad'.length));
      const propLabels = (propList ? propList.items : []).map((i) => (typeof i.label === 'string' ? i.label : i.label.label));
      check(`${f.name}: 속성 자동 완성 pad → padding`, propLabels.includes('padding'));
      /** @type {vscode.CompletionList} */
      const valList = await vscode.commands.executeCommand('vscode.executeCompletionItemProvider', theme, new vscode.Position(5, '  overflow: hid'.length));
      const valLabels = (valList ? valList.items : []).map((i) => (typeof i.label === 'string' ? i.label : i.label.label));
      check(`${f.name}: 값 자동 완성 overflow: → hidden, scroll`, valLabels.includes('hidden') && valLabels.includes('scroll'), valLabels.slice(0, 10));
      const cssColorsFound = await vscode.commands.executeCommand('vscode.executeDocumentColorProvider', theme);
      check(`${f.name}: .uicss 색 미리보기(#FF000080, 알파가 뒤)`, (cssColorsFound || []).some((c) => c.range.start.line === 1 && c.color.red === 1 && Math.abs(c.color.alpha - 0x80 / 255) < 0.01));
      const varDefs = await vscode.commands.executeCommand('vscode.executeDefinitionProvider', theme, new vscode.Position(4, tdoc.lineAt(4).text.indexOf('--accent') + 3));
      check(`${f.name}: var(--accent) 정의로 이동 → 2번 줄`, (varDefs || []).some((d) => (d.targetRange || d.range).start.line === 1));
      await vscode.commands.executeCommand('workbench.action.closeAllEditors');
    }
    report.ok = report.checks.every((c) => c.ok);
  } catch (e) {
    report.checks.push({ name: 'exception', ok: false, detail: String(e && e.stack ? e.stack : e) });
  }
  if (RESULT) fs.writeFileSync(RESULT, JSON.stringify(report, null, 2));
  if (!report.ok) throw new Error('확장 시험 실패: ' + report.checks.filter((c) => !c.ok).map((c) => c.name).join(', '));
}

module.exports = { run };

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

      // C2d: 번역 키
      await vscode.window.showTextDocument(idoc);
      const keyCol = idoc.lineAt(6).text.indexOf('{t:sh') + '{t:sh'.length;
      /** @type {vscode.CompletionList} */
      const keyList = await vscode.commands.executeCommand('vscode.executeCompletionItemProvider', index, new vscode.Position(6, keyCol));
      const keyLabels = (keyList ? keyList.items : []).map((i) => (typeof i.label === 'string' ? i.label : i.label.label));
      check(`${f.name}: {t: 자동 완성에 팩 키 shop.title`, keyLabels.includes('shop.title'), keyLabels.slice(0, 10));
      if (f.name.startsWith('C')) check(`${f.name}: {t: 자동 완성에 게임 키 menu.singleplayer`, keyLabels.includes('menu.singleplayer'));
      /** @type {vscode.Hover[]} */
      const hovers = await vscode.commands.executeCommand('vscode.executeHoverProvider', index, new vscode.Position(6, keyCol));
      const hoverText = (hovers || []).map((h) => h.contents.map((c) => (typeof c === 'string' ? c : c.value)).join(' ')).join(' ');
      check(`${f.name}: 키에 마우스 → 팩 번역(Shop, 상점)`, hoverText.includes('Shop') && hoverText.includes('상점'), hoverText.slice(0, 200));
      const keyDefs = await vscode.commands.executeCommand('vscode.executeDefinitionProvider', index, new vscode.Position(6, keyCol));
      check(`${f.name}: 키 정의로 이동 → lang/*.json`, (keyDefs || []).some((d) => /[\\/]lang[\\/](en_us|ko_kr)\.json$/i.test((d.targetUri || d.uri).fsPath)));
      if (f.name.startsWith('C')) {
        const unknownKey = await waitFor(() => vscode.languages.getDiagnostics(index).find((d) => d.code === 'unknown-lang-key'), 20_000);
        check(`${f.name}: 게임 스냅샷이 있으면 없는 키 경고(shop.unknown)`, unknownKey && unknownKey.range.start.line === 7, unknownKey && unknownKey.message);
        check(`${f.name}: 게임에 있는 키(menu.singleplayer)·팩 키는 경고하지 않는다`, vscode.languages.getDiagnostics(index).filter((d) => d.code === 'unknown-lang-key').length === 1);
      } else {
        await sleep(1500);
        check(`${f.name}: 게임 스냅샷이 없으면 없는 키를 경고하지 않는다(바닐라 키를 모른다)`, !vscode.languages.getDiagnostics(index).some((d) => d.code === 'unknown-lang-key'));
      }
      const ko = vscode.Uri.file(path.join(f.dir, 'lang', 'ko_kr.json'));
      await vscode.window.showTextDocument(await vscode.workspace.openTextDocument(ko));
      const onlyKo = await waitFor(() => vscode.languages.getDiagnostics(ko).find((d) => d.code === 'lang-missing-in-locale'), 20_000);
      check(`${f.name}: 다른 언어 파일에 없는 키 알림(shop.only_ko → en_us.json)`, onlyKo && onlyKo.range.start.line === 3 && onlyKo.message.includes('en_us'), onlyKo && onlyKo.message);

      // F10h(D33): .uiml 은 uiml 언어, 게임과 같은 규칙으로 검사(인라인 script·style 의 < 와 && 는 괜찮다), XML 도구용 변환
      if (f.name.startsWith('B')) {
        const lu = vscode.Uri.file(path.join(f.dir, 'lenient.uiml'));
        const ldoc = await vscode.workspace.openTextDocument(lu);
        const led = await vscode.window.showTextDocument(ldoc);
        const lang = await waitFor(() => (led.document.languageId === 'uiml' ? 'uiml' : undefined), 10_000);
        check('F10h: .uiml 은 uiml 언어로 열린다', lang === 'uiml', led.document.languageId);
        await sleep(800);
        const xmlDiags = () => vscode.languages.getDiagnostics(lu).filter((d) => d.code === 'uiml-xml');
        check('F10h: 인라인 script·style 의 < 와 && 는 오류가 아니다', xmlDiags().length === 0, xmlDiags().map((d) => d.message));
        await led.edit((b) => b.insert(led.document.positionAt(led.document.getText().indexOf('<label')), '<label text="a & b"/>'));
        const bad = await waitFor(() => xmlDiags()[0], 10_000);
        check('F10h: 보통 속성의 단독 & 는 오류', bad && led.document.getText(bad.range) === '&', bad && bad.message);
        await vscode.commands.executeCommand('betterUiux.strictXml');
        const strict = led.document.getText();
        check('F10h: XML 도구용 변환은 인라인 script·style 을 CDATA 로', strict.includes('<script><![CDATA[if (1 < 2') && strict.includes('<style><![CDATA[.a'), strict);
        await vscode.commands.executeCommand('workbench.action.files.revert');
      }

      // C2d: manifest.json(B, C 만 있다)
      if (!f.name.startsWith('A')) {
        const man = vscode.Uri.file(path.join(f.dir, 'manifest.json'));
        const mdoc = await vscode.workspace.openTextDocument(man);
        await vscode.window.showTextDocument(mdoc);
        const manDiag = await waitFor(() => {
          const ds = vscode.languages.getDiagnostics(man).filter((d) => String(d.code).startsWith('manifest-'));
          return ds.length >= 2 ? ds : undefined;
        }, 20_000) || [];
        check(`${f.name}: manifest 의 없는 파일(missing.uicss)과 모르는 키(colour) 경고`, manDiag.some((d) => d.code === 'manifest-missing-file' && mdoc.getText(d.range) === 'missing.uicss')
          && manDiag.some((d) => d.code === 'manifest-unknown-key' && mdoc.getText(d.range) === 'colour'), manDiag.map((d) => d.message));
        check(`${f.name}: 있는 파일(theme.uicss, index.uiml)은 경고하지 않는다`, manDiag.length === 2);
        const themeAt = mdoc.positionAt(mdoc.getText().indexOf('theme.uicss') + 2);
        const manDefs = await vscode.commands.executeCommand('vscode.executeDefinitionProvider', man, themeAt);
        check(`${f.name}: manifest 의 styles 값 정의로 이동 → theme.uicss`, (manDefs || []).some((d) => (d.targetUri || d.uri).fsPath.toLowerCase().endsWith('theme.uicss')));
      }
      await vscode.commands.executeCommand('workbench.action.closeAllEditors');
    }
    await liveChecks(api, check);
    report.ok = report.checks.every((c) => c.ok);
  } catch (e) {
    report.checks.push({ name: 'exception', ok: false, detail: String(e && e.stack ? e.stack : e) });
  }
  if (RESULT) fs.writeFileSync(RESULT, JSON.stringify(report, null, 2));
  if (!report.ok) throw new Error('확장 시험 실패: ' + report.checks.filter((c) => !c.ok).map((c) => c.name).join(', '));
}

/**
 * C3b: 가짜 게임(브리지 프로토콜을 말하는 TCP 서버)을 이 프로세스에서 띄우고 찾기 파일을 쓴다 → 확장이 알아서 붙어야 한다.
 * 가짜 게임은 팩 B 를 쓴다고 알린다. console 한 줄과 shop.uijs 3번 줄의 스크립트 오류를 보내고, 번역 표에 menu.singleplayer 를 준다.
 */
async function liveChecks(api, check) {
  const net = require('net');
  const dir = process.env.BETTERUIUX_BRIDGE_DIR || '';
  const B = FOLDERS[1].dir;
  const token = 'test-token-' + Date.now();
  /** @type {string[]} */
  const calls = [];
  /** @type {Set<import('net').Socket>} */
  const sockets = new Set();
  const send = (s, m) => s.write(JSON.stringify(m) + '\n');
  const server = net.createServer((s) => {
    sockets.add(s);
    s.on('close', () => sockets.delete(s));
    let buf = '', authed = false;
    s.setEncoding('utf8');
    s.on('data', (chunk) => {
      buf += chunk;
      let nl;
      while ((nl = buf.indexOf('\n')) >= 0) {
        const m = JSON.parse(buf.slice(0, nl));
        buf = buf.slice(nl + 1);
        if (!authed) {
          if (m.t !== 'hello' || m.token !== token) {
            s.destroy();
            return;
          }
          authed = true;
          send(s, { t: 'welcome', format: 1, state: 'world', screen: 'packs:pack/index', hotReload: true });
          setTimeout(() => {
            send(s, { t: 'console', screen: 'packs:pack/index', line: 'hello from game' });
            send(s, { t: 'diagnostics', items: [{ severity: 'error', kind: 'script', message: 'TypeError: boom', file: path.join(B, 'shop.uijs'), absolute: true, line: 3, column: 1, count: 1 }] });
          }, 300);
          continue;
        }
        calls.push(m.t + (m.screen ? ':' + m.screen : '') + (m.root ? ':' + m.root : '') + (m.index != null ? ':' + m.index : '') + (m.code ? ':' + m.code : ''));
        const domTree = { i: 0, tag: 'screen', line: 1, rect: [0, 0, 320, 240], children: [
          { i: 4, tag: 'button', id: 'buy', line: 5, rect: [10, 10, 60, 20] }] };
        const body = m.t === 'state' ? { state: 'world', screen: 'packs:pack/index', diagnostics: [] }
          : m.t === 'lang' ? { locale: 'ko_kr', values: { 'menu.singleplayer': '싱글플레이' }, en_us: { 'menu.singleplayer': 'Singleplayer' } }
            : m.t === 'reload' ? { reloaded: 'packs:pack/index' } : m.t === 'open' ? { queued: true }
              : m.t === 'dom' ? { screen: 'packs:pack/index', file: path.join(B, 'index.uiml'), root: domTree }
                : m.t === 'link' ? { linked: true, pack: 'packs:extra' } : m.t === 'unlink' ? { unlinked: true }
                  : m.t === 'eval' ? { sent: true } : {};
        send(s, Object.assign({ t: 'reply', id: m.id, ok: true }, body));
        if (m.t === 'eval') send(s, { t: 'console', screen: 'packs:pack/index', line: '⇐ 3' });
      }
    });
  });
  await new Promise((r) => server.listen(0, '127.0.0.1', r));
  const port = /** @type {any} */ (server.address()).port;
  fs.mkdirSync(dir, { recursive: true });
  const discovery = path.join(dir, process.pid + '.json');
  fs.writeFileSync(discovery, JSON.stringify({ format: 1, pid: process.pid, port, token, gameDir: path.dirname(B),
    packs: [{ id: 'packs:pack', kind: 'folder', root: B, writable: true }] }));

  const connected = await waitFor(() => api.live().connected, 15_000);
  check('C3b: 팩이 맞는 실행 중인 게임에 알아서 붙는다', connected, api.live());
  check('C3b: 게임 상태(월드, 열린 화면)를 안다', api.live().state === 'world' && api.live().screen === 'packs:pack/index', api.live());
  const shop = vscode.Uri.file(path.join(B, 'shop.uijs'));
  const boom = await waitFor(() => vscode.languages.getDiagnostics(shop).find((d) => d.source === 'Minecraft' && d.message.includes('boom')), 10_000);
  check('C3b: 게임의 스크립트 오류가 문제 패널에(shop.uijs 3번 줄)', boom && boom.range.start.line === 2 && boom.severity === vscode.DiagnosticSeverity.Error, boom && boom.message);
  check('C3b: 게임 console 줄이 출력 창에', await waitFor(() => api.live().consoleLines.some((l) => l.includes('hello from game')), 5_000));

  const index = vscode.Uri.file(path.join(B, 'index.uiml'));
  await vscode.window.showTextDocument(await vscode.workspace.openTextDocument(index));
  const liveUnknown = await waitFor(() => vscode.languages.getDiagnostics(index).find((d) => d.code === 'unknown-lang-key'), 10_000);
  check('C3b: 연결된 게임의 번역 표로 없는 키 경고(스냅샷 없는 B 에서도)', liveUnknown && liveUnknown.range.start.line === 7, liveUnknown && liveUnknown.message);
  check('C3b: 게임에 있는 키(menu.singleplayer)는 경고하지 않는다', vscode.languages.getDiagnostics(index).filter((d) => d.code === 'unknown-lang-key').length === 1);

  await vscode.commands.executeCommand('betterUiux.openInGame', index);
  await vscode.commands.executeCommand('betterUiux.reloadInGame');
  check('C3b: 게임에서 열기 → open 요청(화면 id packs:pack/index)', await waitFor(() => calls.includes('open:packs:pack/index'), 5_000), calls);
  check('C3b: 게임 화면 다시 읽기 → reload 요청', calls.includes('reload'), calls);

  // C3c: 오류 위치 → 편집기, 요소 트리 → 강조, 폴더 연결, eval
  for (const s of sockets) send(s, { t: 'reveal', file: path.join(B, 'shop.uijs'), line: 5, column: 3 });
  const revealed = await waitFor(() => {
    const e = vscode.window.activeTextEditor;
    return e && e.document.uri.fsPath.toLowerCase() === path.join(B, 'shop.uijs').toLowerCase() && e.selection.active.line === 4 ? e : undefined;
  }, 10_000);
  check('C3c: 게임의 오류 화면에서 누른 위치(shop.uijs 5번 줄)를 편집기가 연다', revealed);
  const roots = await api.domRoots();
  const top = roots && roots[0];
  check('C3c: 게임 화면의 요소 트리(screen > button#buy)', top && top.node.tag === 'screen' && top.node.children[0].id === 'buy', roots);
  await vscode.commands.executeCommand('betterUiux.revealElement', { node: top.node.children[0], file: top.file });
  check('C3c: 요소를 고르면 게임에 강조 요청(소스 번호 4)', await waitFor(() => calls.includes('highlight:4'), 5_000), calls);
  const elemEditor = await waitFor(() => {
    const e = vscode.window.activeTextEditor;
    return e && e.document.uri.fsPath.toLowerCase().endsWith('index.uiml') && e.selection.active.line === 4 ? e : undefined;
  }, 5_000);
  check('C3c: 고른 요소의 .uiml 줄로 간다(5번 줄)', elemEditor);
  const extraRoot = path.join(path.dirname(B), 'extra-pack');
  await vscode.commands.executeCommand('betterUiux.linkFolder', extraRoot);
  check('C3c: 폴더 연결 요청(link + 폴더 경로)', calls.includes('link:' + extraRoot), calls);
  await vscode.commands.executeCommand('betterUiux.evalInGame', '1+2');
  check('C3c: eval 요청과 결과(console ⇐ 3)', calls.includes('eval:1+2') && await waitFor(() => api.live().consoleLines.some((l) => l.includes('⇐ 3')), 5_000), calls);

  fs.rmSync(discovery, { force: true });                          // 게임이 끝났다
  for (const s of sockets) s.destroy();
  server.close();
  const gone = await waitFor(() => !api.live().connected, 10_000);
  check('C3b: 게임이 끝나면 끊기고 게임 오류를 지운다', gone && !vscode.languages.getDiagnostics(shop).some((d) => d.source === 'Minecraft'));
  await vscode.commands.executeCommand('workbench.action.closeAllEditors');
}

module.exports = { run };

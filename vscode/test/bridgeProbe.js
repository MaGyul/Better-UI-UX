// @ts-check
'use strict';
/**
 * 브리지 탐침: 실제 게임(GameTest)이 연 브리지에 확장과 같은 클라이언트(bridgeClient.js)로 붙어 본다.
 *   node vscode/test/bridgeProbe.js <찾기 폴더> [열 화면 id] [연결할 폴더]
 * 순서: hello → state → lang → dom → highlight → eval(1+2, console 로 ⇐ 3) → open → reload → 모르는 요청 → link(게임 화면에서 허락).
 * 결과를 JSON 한 줄로 출력하고, 실패하면 0 이 아닌 코드로 끝난다. GameTest 가 출력을 읽어 확인한다.
 */
const { discover, BridgeClient } = require('../bridgeClient');

const step = (m) => process.stderr.write('[probe] ' + m + '\n');
async function main() {
  const [dir, openId, linkDir] = process.argv.slice(2);
  const games = discover(dir);
  if (games.length !== 1) throw new Error(`게임이 하나가 아닙니다: ${games.length}개 (${dir})`);
  const c = new BridgeClient(games[0]);
  /** @type {string[]} */
  const consoleLines = [];
  c.on('console', (m) => consoleLines.push(String(m.line)));
  const welcome = await c.connect();
  step('welcome');
  const state = await c.request('state');
  const lang = await c.request('lang');

  step('state+lang');
  const dom = await c.request('dom');
  step('dom');
  let nodes = 0, firstChild = -1;
  (function walk(n) {
    if (!n) return;
    nodes++;
    for (const k of n.children || []) {
      if (firstChild < 0 && k.i >= 0) firstChild = k.i;
      walk(k);
    }
  })(dom.root);
  if (firstChild >= 0) await c.request('highlight', { index: firstChild });

  let evalResult = null;
  try {
    const r = await c.request('eval', { code: '1+2' });
    if (r.sent) {
      const end = Date.now() + 5000;
      while (Date.now() < end && !consoleLines.some((l) => l.includes('⇐'))) await new Promise((res) => setTimeout(res, 50));
      evalResult = consoleLines.find((l) => l.includes('⇐')) || 'no output';
    } else evalResult = 'not sent';
  } catch (e) {
    evalResult = 'error: ' + /** @type {any} */ (e).message;
  }

  step('eval ' + evalResult);
  let opened = null;
  if (openId) opened = await c.request('open', { screen: openId });
  const reload = await c.request('reload');
  let bad = null;
  try {
    await c.request('nope');
  } catch (e) {
    bad = String(/** @type {any} */ (e).message);
  }
  step('open/reload/bad');
  let link = null;
  if (linkDir) link = await c.request('link', { root: linkDir }, 130_000);
  step('link ' + JSON.stringify(link));
  c.close();
  const out = {
    ok: true,
    format: welcome.format,
    pid: games[0].pid,
    packs: games[0].packs.map((p) => p.kind + ':' + p.id),
    state: state.state,
    screen: state.screen || null,
    diagnostics: Array.isArray(state.diagnostics) ? state.diagnostics.length : -1,
    locale: lang.locale,
    langSize: Object.keys(lang.values || {}).length,
    hasSingleplayer: typeof (lang.values || {})['menu.singleplayer'] === 'string',
    domScreen: dom.screen,
    domNodes: nodes,
    domFile: dom.file || null,
    highlighted: firstChild,
    evalResult,
    opened: opened && opened.queued,
    reloaded: reload.reloaded,
    unknownRequest: bad,
    linked: link ? link.linked : null,
    linkedId: link ? link.pack : null,
  };
  console.log(JSON.stringify(out));
}

main().catch((e) => {
  console.log(JSON.stringify({ ok: false, error: String(e && e.message ? e.message : e) }));
  process.exit(1);
});

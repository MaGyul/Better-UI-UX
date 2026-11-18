// @ts-check
'use strict';
/**
 * 브리지 탐침: 실제 게임(GameTest)이 연 브리지에 확장과 같은 클라이언트(bridgeClient.js)로 붙어 본다.
 *   node vscode/test/bridgeProbe.js <찾기 폴더> [화면 id]
 * 결과를 JSON 한 줄로 출력하고, 실패하면 0 이 아닌 코드로 끝난다. GameTest 가 출력을 읽어 확인한다.
 */
const { discover, BridgeClient } = require('../bridgeClient');

async function main() {
  const [dir, openId] = process.argv.slice(2);
  const games = discover(dir);
  if (games.length !== 1) throw new Error(`게임이 하나가 아닙니다: ${games.length}개 (${dir})`);
  const c = new BridgeClient(games[0]);
  const welcome = await c.connect();
  const state = await c.request('state');
  const lang = await c.request('lang');
  let opened = null;
  if (openId) opened = await c.request('open', { screen: openId });
  const reload = await c.request('reload');
  let bad = null;
  try {
    await c.request('nope');
  } catch (e) {
    bad = String(/** @type {any} */ (e).message);
  }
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
    opened: opened && opened.queued,
    reloaded: reload.reloaded,
    unknownRequest: bad,
  };
  console.log(JSON.stringify(out));
}

main().catch((e) => {
  console.log(JSON.stringify({ ok: false, error: String(e && e.message ? e.message : e) }));
  process.exit(1);
});

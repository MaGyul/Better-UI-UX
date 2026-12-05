// @ts-check
'use strict';
/** VS Code 없이 도는 단위 시험(uiml.js). `node test/unit.js` — npm test 가 먼저 돌린다. */
const assert = require('assert');
const { parseUiml, functionDefs, idUses, createsId, position, HOOKS } = require('../uiml');

let n = 0;
function test(name, fn) {
  try {
    fn();
    n++;
  } catch (e) {
    console.error('실패:', name, '\n', e && e.message);
    process.exit(1);
  }
}

// F10f: 팩 셰이더(.fsh) — uniform 읽기(선언 순서, 주석 무시), shader("경로", …) 안 인자 위치
const glsl = require('../glsl');
test('glsl: uniform 을 선언 순서대로 읽고 주석은 무시한다', () => {
  const us = glsl.uniforms(['uniform float speed = 1.5; // uniform vec4 fake;', '/* uniform int no; */',
    'uniform vec4 tint, glow = vec4(1.0, 0.5, 0.0, 1.0);', 'uniform sampler2D noise;'].join('\n'));
  assert.deepStrictEqual(us.map((u) => u.name + ':' + u.type), ['speed:float', 'tint:vec4', 'glow:vec4', 'noise:sampler2D']);
  assert.strictEqual(us[0].init, '1.5');
  assert.strictEqual(us[2].init, 'vec4(1.0, 0.5, 0.0, 1.0)');
});
test('glsl: shader("경로", …) 안의 인자 번호', () => {
  const t = '#a { background-image: shader("fx/plasma.fsh", 2, #FF0000); }';
  assert.strictEqual(glsl.shaderCallAt(t, t.indexOf('2,') + 1).arg, 0);
  assert.deepStrictEqual(glsl.shaderCallAt(t, t.indexOf('#FF') + 1), { path: 'fx/plasma.fsh', arg: 1 });
  assert.strictEqual(glsl.shaderCallAt(t, t.indexOf('fx/')), null, '경로 안은 인자가 아니다');
  assert.strictEqual(glsl.shaderCallAt(t, t.length - 1), null, '닫힌 뒤는 아니다');
  const nested = 'shader("a.fsh", calc(1 + 2), url(x.png), ';
  assert.strictEqual(glsl.shaderCallAt(nested, nested.length).arg, 2, '괄호 안 쉼표는 세지 않는다');
});

// F10h: 게임(core UiParserXmlCasesTest)과 같은 표. ok 는 오류가 없고 strictify 가 strict 를 만든다, bad 는 오류가 있다
const xmlCases = JSON.parse(require('fs').readFileSync(require('path').join(__dirname, '..', '..', 'core', 'src', 'test', 'resources', 'uiml-xml-cases.json'), 'utf8'));
const uimlXml = require('../uimlXml');
test('uimlXml: 게임과 같은 표(느슨한 꼴, 엄격한 꼴, 거절)', () => {
  for (const c of xmlCases.ok) {
    assert.deepStrictEqual(uimlXml.check(c.lenient), [], c.name + ' (lenient)');
    assert.deepStrictEqual(uimlXml.check(c.strict), [], c.name + ' (strict)');
    assert.strictEqual(uimlXml.strictify(c.lenient), c.strict, c.name);
    assert.strictEqual(uimlXml.strictify(c.strict), c.strict, c.name + ': 두 번 바꿔도 같다');
  }
  for (const c of xmlCases.bad) assert.ok(uimlXml.check(c.xml).length > 0, c.name);
});

test('uimlXml.check: 문제 위치', () => {
  const xml = '<screen>\n  <label text="a & b"/>\n</screen>';
  const p = uimlXml.check(xml);
  assert.strictEqual(p.length, 1);
  assert.strictEqual(xml[p[0].offset], '&');
  assert.deepStrictEqual(uimlXml.positionAt(xml, p[0].offset), { line: 1, character: 17 });
  const mis = uimlXml.check('<screen><row></column></screen>');
  assert.ok(mis.some((m) => m.message.includes('</column>')), JSON.stringify(mis));
});

test('parseUiml: script src, 인라인, script: 참조, id', () => {
  const xml = `<screen>
  <!-- <script src="commented.uijs"/> onClick="script:ghost" -->
  <script src="shop.uijs"/>
  <script src="{dynamic}"/>
  <script>function inline() {}</script>
  <button id="buy" onClick="script:buy" onChange='script:other'/>
  <label id="{state.x}" text="t"/>
</screen>`;
  const u = parseUiml(xml);
  assert.deepStrictEqual(u.srcs.map((s) => s.src), ['shop.uijs']);
  assert.strictEqual(xml.slice(u.srcs[0].start, u.srcs[0].end), 'shop.uijs');
  assert.strictEqual(u.inline.length, 1);
  assert.strictEqual(u.inline[0].text, 'function inline() {}');
  assert.strictEqual(xml.slice(u.inline[0].offset, u.inline[0].offset + 8), 'function');
  assert.deepStrictEqual(u.refs.map((r) => `${r.attr}:${r.name}`), ['onClick:buy', 'onChange:other']);
  assert.strictEqual(xml.slice(u.refs[0].start, u.refs[0].end), 'buy');
  assert.deepStrictEqual([...u.ids], ['buy'], '바인딩 id 와 주석 속 것은 뺀다');
});

test('functionDefs: 흔한 정의 꼴, 주석·점 접근 제외', () => {
  const js = `// function commented() {}
function buy(e) {}
async function load() {}
const sell = (e) => 1;
let quick = x => x;
var old = function () {};
refund = async () => {};
window.notGlobal = function () {};
/* function block() {} */
const value = 3;
function buy() {}`;
  const defs = functionDefs(js);
  assert.deepStrictEqual(defs.map((d) => d.name), ['buy', 'load', 'sell', 'quick', 'old', 'refund']);
  assert.strictEqual(js.slice(defs[0].offset, defs[0].offset + 3), 'buy');
});

test('idUses: getElementById 와 querySelector(#id)', () => {
  const js = `document.getElementById('buy');
document.querySelector("#total");
document.querySelector('.cls');
document.querySelectorAll('#a-b');
document.getElementById(dynamic);
// document.getElementById('commented');`;
  const uses = idUses(js);
  assert.deepStrictEqual(uses.map((u) => u.id), ['buy', 'total', 'a-b']);
  assert.strictEqual(js.slice(uses[1].start, uses[1].end), 'total');
});

test('createsId: 스크립트가 만드는 id', () => {
  assert.ok(createsId("el.id = 'made';", 'made'));
  assert.ok(createsId('el.setAttribute("id", "made")', 'made'));
  assert.ok(createsId('box.innerHTML = `<label id="made"/>`', 'made'));
  assert.ok(!createsId("getElementById('made')", 'made'));
});

test('position', () => {
  assert.deepStrictEqual(position('ab\ncd', 4), { line: 1, character: 1 });
  assert.deepStrictEqual(position('ab', 0), { line: 0, character: 0 });
});

test('HOOKS 에 onInit', () => assert.ok(HOOKS.includes('onInit')));

const css = require('../uicss');

test('uicss.declarations: 블록·중첩·@media·주석·문자열', () => {
  const text = `/* a { b: c } */
.card { padding: 8; background: #181A24E0 }
.btn {
  color: red;
  &:hover { color: #FFF; }
  content: "a;b";
}
@media (min-gui-scale: 2) { .x { gap: 4 } }
--root-ish: 1;`;
  const d = css.declarations(text);
  assert.deepStrictEqual(d.map((x) => `${x.prop}=${x.value}`), ['padding=8', 'background=#181A24E0', 'color=red', 'color=#FFF', 'content="a;b"', 'gap=4']);
  assert.strictEqual(text.slice(d[1].propStart, d[1].propEnd), 'background');
  assert.strictEqual(text.slice(d[1].valueStart, d[1].valueEnd), '#181A24E0');
});

test('uicss.completionContext', () => {
  const t = '.a {\n  pad';
  assert.deepStrictEqual(css.completionContext(t, t.length), { kind: 'property', prefix: 'pad' });
  const v = '.a { color: re';
  assert.deepStrictEqual(css.completionContext(v, v.length), { kind: 'value', prop: 'color', prefix: 're' });
  assert.strictEqual(css.completionContext('.a', 2), null, '블록 밖');
  const nested = '.a { &:hov';
  assert.strictEqual(css.completionContext(nested, nested.length), null, '중첩 선택자');
  const cm = '.a { /* pad';
  assert.strictEqual(css.completionContext(cm, cm.length), null, '주석 안');
});

test('uicss.colors: 선언 값만, 알파가 뒤', () => {
  const t = '#bad { color: #FF000080; border: 1 solid #0f0 }';
  const cs = css.cssColors(t);
  assert.deepStrictEqual(cs.map((c) => t.slice(c.start, c.end)), ['#FF000080', '#0f0'], '선택자 #bad 는 색이 아니다');
  assert.ok(Math.abs(cs[0].a - 128 / 255) < 1e-9 && cs[0].r === 1 && cs[0].g === 0);
  assert.strictEqual(css.formatHex({ r: 1, g: 0, b: 0, a: 1 }), '#FF0000');
  assert.strictEqual(css.formatHex({ r: 0, g: 1, b: 0, a: 0.5 }), '#00FF0080');
  assert.strictEqual(css.parseHex('#12'), null);
  const x = '<panel background="#181A24E0" style="color: #fff; x: y"/><!-- <a b="#123"/> -->';
  assert.deepStrictEqual(css.uimlColors(x).map((c) => x.slice(c.start, c.end)), ['#181A24E0', '#fff']);
});

test('uicss.var: 정의와 쓰는 곳', () => {
  const t = '.r { --accent: #F00; color: var(--accent); }';
  assert.deepStrictEqual(css.customPropertyDefs(t).map((d) => d.name), ['--accent']);
  const at = css.varAt(t, t.indexOf('var(--') + 6);
  assert.strictEqual(at && at.name, '--accent');
  assert.strictEqual(css.varAt(t, 2), null);
});

const pd = require('../packdata');

test('checkManifest: 모르는 키, 없는 파일, 형식', () => {
  const text = `{
  "format": 1,
  "name": "{t:pack.name}",
  "entry": "index",
  "styles": ["assets/a.uicss", "missing.uicss"],
  "replaces": {"minecraft:title": "title.uiml", "Bad Id": "index.uiml"},
  "dependencies": ["packs:common", "nope"],
  "foreignWidgets": "show",
  "colour": 1
}`;
  const have = new Set(['index.uiml', 'assets/a.uicss', 'title.uiml']);
  const ps = pd.checkManifest(text, (r) => have.has(r));
  assert.deepStrictEqual(ps.map((p) => `${p.code}:${text.slice(p.start, p.end)}`), [
    'manifest-missing-file:missing.uicss', 'manifest-bad-screen:Bad Id', 'manifest-bad-dependency:nope', 'manifest-bad-value:show', 'manifest-unknown-key:colour']);
  assert.strictEqual(pd.checkManifest('{"format": 2}', () => true), null, '다른 형식의 manifest.json 은 건드리지 않는다');
  assert.strictEqual(pd.checkManifest('{"name": "chrome ext"}', () => true), null);
  assert.strictEqual(pd.checkManifest('{ broken', () => true), null);
  assert.deepStrictEqual(pd.manifestFiles(text).map((f) => f.rel), ['index.uiml', 'assets/a.uicss', 'missing.uicss', 'title.uiml', 'index.uiml']);
});

test('keyRefs / keyPrefix', () => {
  const uiml = '<label text="{t:shop.title}"/><select options="{t:a.b},{t:c}"/>';
  assert.deepStrictEqual(pd.keyRefs(uiml, false).map((r) => uiml.slice(r.start, r.end)), ['shop.title', 'a.b', 'c']);
  const js = "i18n.t('shop.title', 3); text.translate(\"menu.x\"); map.has('nope'); el.textContent = '{t:k.v}';";
  assert.deepStrictEqual(pd.keyRefs(js, true).map((r) => r.key).sort(), ['k.v', 'menu.x', 'shop.title']);
  assert.strictEqual(pd.keyPrefix('<label text="{t:sh', false), 'sh');
  assert.strictEqual(pd.keyPrefix("x = i18n.t('me", true), 'me');
  assert.strictEqual(pd.keyPrefix("x = i18n.t('me", false), null);
  assert.strictEqual(pd.keyPrefix('{t:done} more', false), null);
});

test('langEntries', () => {
  const t = '{\n  "a.b": "에이",\n  "c": "씨\\n줄"\n}';
  const e = pd.langEntries(t);
  assert.strictEqual(e.get('a.b').value, '에이');
  assert.strictEqual(e.get('c').value, '씨\n줄');
  assert.strictEqual(t.slice(e.get('c').start, e.get('c').end), 'c');
});

const bc = require('../bridgeClient');
const pathMod = require('path');

test('bridgeClient: matchGames, screenIdFor, discover', () => {
  const root = pathMod.resolve('/games/a');
  const games = [
    { file: '', pid: 1, port: 1, token: 't', gameDir: root, packs: [
      { id: 'ui', kind: 'legacy', root: pathMod.join(root, 'config/better-uiux/ui'), writable: true },
      { id: 'packs:shop', kind: 'folder', root: pathMod.join(root, 'uiuxpacks/shop'), writable: true }] },
    { file: '', pid: 2, port: 2, token: 't', gameDir: '/other', packs: [{ id: 'packs:x', kind: 'folder', root: pathMod.resolve('/other/x'), writable: true }] },
  ];
  const m = bc.matchGames(games, [pathMod.join(root, 'uiuxpacks/shop')]);
  assert.deepStrictEqual(m.map((x) => x.game.pid + ':' + x.packs.map((p) => p.id).join()), ['1:packs:shop']);
  assert.strictEqual(bc.matchGames(games, [pathMod.join(root, 'uiuxpacks')]).length, 1, '팩 여럿이 든 폴더를 열어도');
  assert.strictEqual(bc.matchGames(games, [pathMod.resolve('/elsewhere')]).length, 0);
  assert.strictEqual(bc.screenIdFor(pathMod.join(root, 'uiuxpacks/shop/menus/main.uiml'), games[0].packs), 'packs:shop/menus/main');
  assert.strictEqual(bc.screenIdFor(pathMod.join(root, 'config/better-uiux/ui/demo.uiml'), games[0].packs), 'demo');
  assert.strictEqual(bc.screenIdFor(pathMod.join(root, 'uiuxpacks/shop/a.uicss'), games[0].packs), null);
  assert.deepStrictEqual(bc.discover(pathMod.resolve('/no/such/dir')), []);
  const tmp = require('fs').mkdtempSync(pathMod.join(require('os').tmpdir(), 'uiux-unit-'));
  require('fs').writeFileSync(pathMod.join(tmp, process.pid + '.json'), JSON.stringify({ format: 1, pid: process.pid, port: 5, token: 'x', packs: [] }));
  require('fs').writeFileSync(pathMod.join(tmp, '999999999.json'), JSON.stringify({ format: 1, pid: 999999999, port: 5, token: 'x', packs: [] }));
  require('fs').writeFileSync(pathMod.join(tmp, '7.json'), '{ broken');
  assert.deepStrictEqual(bc.discover(tmp).map((g) => g.pid), [process.pid], '살아 있는 프로세스의, 형식이 맞는 파일만');
});

test('LineSplitter: 상한은 끝나지 않은 줄 하나에만, 넘친 줄은 버리고 끝만 알린다', () => {
  const s = new bc.LineSplitter(16);
  let r = s.push('0123456789\nabcdefghij\nxy');
  assert.deepStrictEqual(r.lines, ['0123456789', 'abcdefghij'], '줄 여럿이 한 덩이로 와도 버퍼 전체가 아니라 줄마다 잰다');
  assert.deepStrictEqual(r.dropped, []);
  r = s.push('z\n');
  assert.deepStrictEqual(r.lines, ['xyz']);
  r = s.push('{"t":"reply","values":"' + 'x'.repeat(30));
  assert.deepStrictEqual(r, { lines: [], dropped: [] });
  r = s.push('x'.repeat(100) + '","ok":true,"id":7}\n{"t":"state"}\n');
  assert.deepStrictEqual(r.lines, ['{"t":"state"}'], '넘친 줄 다음 줄은 그대로 읽는다');
  assert.strictEqual(r.dropped.length, 1);
  assert.ok(r.dropped[0].endsWith('"id":7}'));
  r = s.push('0123456789abcdefg\nok\n');
  assert.deepStrictEqual(r.lines, ['ok'], '한 덩이 안에서 넘친 줄');
  assert.strictEqual(r.dropped.length, 1);
  assert.ok(bc.MAX_LINE >= 32_000_000);
});

/**
 * 가짜 게임 브리지: hello 에 welcome, lang 에 큰 답(id 가 맨 끝), state 에 작은 답.
 * opts.chunk 가 있으면 lang 답을 그 글자씩 잘라 사이를 두고 보낸다(받는 쪽에 'data' 여럿으로 오게). opts.seen 에 받은 요청 수를 센다.
 * @param {any} [onSocket] @param {{ chunk?: number, seen?: Record<string, number> }} [opts] @returns {Promise<import('net').Server>}
 */
function fakeBridge(onSocket, opts = {}) {
  const net = require('net');
  return new Promise((resolve) => {
    const srv = net.createServer((sock) => {
      let buf = '';
      sock.setEncoding('utf8');
      sock.on('error', () => { });
      sock.on('data', (d) => {
        buf += d;
        let nl;
        while ((nl = buf.indexOf('\n')) >= 0) {
          const m = JSON.parse(buf.slice(0, nl));
          buf = buf.slice(nl + 1);
          if (opts.seen) opts.seen[m.t] = (opts.seen[m.t] || 0) + 1;
          if (m.t === 'hello') sock.write('{"t":"welcome","state":"title"}\n');
          else if (m.t === 'lang') {
            const reply = '{"t":"reply","values":{"k":"' + 'x'.repeat(500) + '"},"ok":true,"id":' + m.id + '}\n';
            if (!opts.chunk) sock.write(reply);
            else {
              const parts = [];
              for (let i = 0; i < reply.length; i += opts.chunk) parts.push(reply.slice(i, i + opts.chunk));
              const next = () => {
                if (!parts.length || sock.destroyed) return;
                sock.write(/** @type {string} */ (parts.shift()));
                setTimeout(next, 15);
              };
              next();
            }
          } else sock.write('{"t":"reply","ok":true,"id":' + m.id + '}\n');
        }
      });
      if (onSocket) onSocket(sock);
    });
    srv.on('error', () => { });
    srv.listen(0, '127.0.0.1', () => resolve(srv));
  });
}

async function asyncTests() {
  // 8.6-7: 듣는 쪽 없이 소켓 오류가 나도 던지지 않는다(연결 거절 = ECONNREFUSED)
  const closed = await fakeBridge();
  const port = /** @type {any} */ (closed.address()).port;
  await new Promise((r) => closed.close(r));
  const refused = new bc.BridgeClient({ file: '', pid: 1, port, token: 't', gameDir: '', packs: [] });
  await assert.rejects(refused.connect(2000));
  // 연결 뒤 끊김(ECONNRESET 등): 'error' 를 바로 소켓에서 내도 던지지 않고 'close' 가 온다
  const srv = await fakeBridge();
  const c = new bc.BridgeClient({ file: '', pid: 1, port: /** @type {any} */ (srv.address()).port, token: 't', gameDir: '', packs: [] });
  c.lines = new bc.LineSplitter(200);
  await c.connect(2000);
  n++;
  // 8.6-8: 상한을 넘은 답은 그 요청만 바로 실패, 연결은 그대로
  await assert.rejects(c.request('lang', {}, 2000), /too long/);
  assert.ok(c.connected, '넘친 줄 때문에 끊지 않는다(끊으면 다시 붙어 또 묻는다)');
  assert.strictEqual((await c.request('state', {}, 2000)).ok, true);
  n++;
  const gone = new Promise((r) => c.once('close', r));
  /** @type {any} */ (c.socket).emit('error', Object.assign(new Error('read ECONNRESET'), { code: 'ECONNRESET' }));
  /** @type {any} */ (c.socket).destroy();
  await gone;
  n++;
  await new Promise((r) => srv.close(r));
  await chunkedOversizedReply();
  await oversizedNotice();
}

/** 8.16-7: 답이 아닌 넘친 줄(알림)도 버렸다고 알린다('oversize'), 연결은 그대로. */
async function oversizedNotice() {
  const srv = await fakeBridge((sock) => setTimeout(() => sock.write('{"t":"console","line":"' + 'x'.repeat(500) + '"}\n'), 100));
  const c = new bc.BridgeClient({ file: '', pid: 1, port: /** @type {any} */ (srv.address()).port, token: 't', gameDir: '', packs: [] });
  c.lines = new bc.LineSplitter(200);
  const over = new Promise((r) => c.once('oversize', r));
  await c.connect(2000);
  assert.strictEqual(await over, 200);
  assert.ok(c.connected);
  n++;
  c.close();
  await new Promise((r) => srv.close(r));
}

/** 8.6-8: 넘친 답이 실제 소켓으로 여러 덩이('data' 여럿)에 나뉘어 와도 그 답만 버리고, 다시 붙거나 lang 을 다시 묻지 않는다. */
async function chunkedOversizedReply() {
  /** @type {Record<string, number>} */
  const seen = {};
  let sockets = 0;
  const srv = await fakeBridge(() => sockets++, { chunk: 60, seen });
  const c = new bc.BridgeClient({ file: '', pid: 1, port: /** @type {any} */ (srv.address()).port, token: 't', gameDir: '', packs: [] });
  c.lines = new bc.LineSplitter(200);
  await c.connect(2000);
  let chunks = 0;
  /** @type {any} */ (c.socket).on('data', () => chunks++);
  await assert.rejects(c.request('lang', {}, 3000), /too long/);
  assert.ok(chunks >= 3, `답이 여러 덩이로 와야 한다(${chunks})`);
  assert.ok(!c.lines.skipping && c.lines.buf === '', '넘친 줄이 끝나면 버리기 상태가 풀린다');
  assert.ok(c.connected, '넘친 줄 때문에 끊지 않는다');
  assert.strictEqual((await c.request('state', {}, 2000)).ok, true, '넘친 줄 다음 답은 그대로 읽는다');
  await new Promise((r) => setTimeout(r, 300));
  assert.strictEqual(seen.lang, 1, 'lang 은 한 번만 묻는다(다시 묻는 고리가 없다)');
  assert.strictEqual(seen.hello, 1, '다시 붙지 않는다');
  assert.strictEqual(sockets, 1);
  n++;
  c.close();
  await new Promise((r) => srv.close(r));
}

asyncTests().then(() => console.log(`단위 시험 ${n}개 통과`), (e) => {
  console.error('실패:', e && e.stack);
  process.exit(1);
});

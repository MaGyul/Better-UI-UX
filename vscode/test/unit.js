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

console.log(`단위 시험 ${n}개 통과`);

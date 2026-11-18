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

console.log(`단위 시험 ${n}개 통과`);

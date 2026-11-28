// @ts-check
'use strict';
/**
 * UIML ↔ 스크립트 연결의 순수 분석(vscode 에 의존하지 않아 node 로 시험한다, docs/editor-code-plan.md C2b).
 * 정규식 기반의 가벼운 읽기: XML 을 완전히 파싱하지 않고, 주석은 같은 길이의 공백으로 지운 뒤 찾는다(위치가 그대로 맞게).
 */

/** 게임이 이름으로 부르는 스크립트 훅(전역 함수): 쓰이지 않는다고 표시하지 않는다. */
const HOOKS = ['onInit', 'onTick', 'onBlockClick', 'onBlockHover', 'onEntityClick', 'onEntityHover', 'onMessage'];

/** 주석을 같은 길이의 공백으로(줄바꿈은 남긴다). @param {string} text @param {RegExp} re */
function blank(text, re) {
  return text.replace(re, (m) => m.replace(/[^\n]/g, ' '));
}

/** @typedef {{ name: string, attr: string, start: number, end: number }} ScriptRef  start/end: 함수 이름의 글자 위치 */
/** @typedef {{ src: string, start: number, end: number }} ScriptSrc */
/** @typedef {{ text: string, offset: number }} InlineScript */
/** @typedef {{ srcs: ScriptSrc[], inline: InlineScript[], refs: ScriptRef[], ids: Set<string> }} UimlInfo */

/** .uiml 글에서 스크립트 연결 정보를 읽는다. @param {string} text @returns {UimlInfo} */
function parseUiml(text) {
  const t = blank(text, /<!--[\s\S]*?-->/g);
  /** @type {ScriptSrc[]} */
  const srcs = [];
  /** @type {InlineScript[]} */
  const inline = [];
  /** @type {ScriptRef[]} */
  const refs = [];
  const ids = new Set();
  const tagRe = /<script\b([^>]*?)(\/?)>/gi;
  let m;
  while ((m = tagRe.exec(t))) {
    const attrs = m[1];
    const src = /\bsrc\s*=\s*(["'])(.*?)\1/i.exec(attrs);
    if (src) {
      const start = m.index + '<script'.length + src.index + src[0].indexOf(src[2], src[0].indexOf(src[1]) + 1);
      if (src[2] && !src[2].includes('{') && !src[2].includes('://')) srcs.push({ src: src[2], start, end: start + src[2].length });
    } else if (m[2] !== '/') {
      const bodyStart = m.index + m[0].length;
      const close = t.toLowerCase().indexOf('</script', bodyStart);
      if (close > bodyStart) inline.push({ text: text.slice(bodyStart, close), offset: bodyStart });
    }
  }
  const attrRe = /\b(on[A-Za-z]+)\s*=\s*(["'])\s*script:([A-Za-z_$][\w$]*)/g;
  while ((m = attrRe.exec(t))) {
    const start = m.index + m[0].length - m[3].length;
    refs.push({ name: m[3], attr: m[1], start, end: start + m[3].length });
  }
  const idRe = /\sid\s*=\s*(["'])([^"'{}\s]+)\1/g;
  while ((m = idRe.exec(t))) ids.add(m[2]);
  return { srcs, inline, refs, ids };
}

/** @typedef {{ name: string, offset: number }} FnDef */

/**
 * 스크립트의 함수 정의: `function f(`, `async function f(`, `const|let|var f = …`, `f = function|(…) =>`(맨 앞, 점 없이).
 * 주석·문자열을 엄밀히 가리지는 않는다(위치 찾기·이름 목록용). 주석은 지운다. @param {string} js @returns {FnDef[]}
 */
function functionDefs(js) {
  const t = blank(blank(js, /\/\*[\s\S]*?\*\//g), /\/\/[^\n]*/g);
  /** @type {FnDef[]} */
  const out = [];
  const seen = new Set();
  const re = /(?<![\w$.])(?:(?:async\s+)?function\s*\*?\s*([A-Za-z_$][\w$]*)\s*\(|(?:const|let|var)\s+([A-Za-z_$][\w$]*)\s*=\s*(?:async\b|function\b|\(|[A-Za-z_$][\w$]*\s*=>)|^[ \t]*([A-Za-z_$][\w$]*)\s*=\s*(?:async\b|function\b|\())/gm;
  let m;
  while ((m = re.exec(t))) {
    const name = m[1] || m[2] || m[3];
    if (!name || seen.has(name)) continue;
    seen.add(name);
    out.push({ name, offset: m.index + m[0].indexOf(name) });
  }
  return out;
}

/** @typedef {{ id: string, start: number, end: number }} IdUse */

/** 스크립트에서 고정 id 로 요소를 찾는 곳: `getElementById('x')`, `querySelector('#x')`(단순 #id 만). @param {string} js @returns {IdUse[]} */
function idUses(js) {
  const t = blank(blank(js, /\/\*[\s\S]*?\*\//g), /\/\/[^\n]*/g);
  /** @type {IdUse[]} */
  const out = [];
  const re = /\b(getElementById|querySelector(?:All)?)\s*\(\s*(["'])(#?)([A-Za-z_][\w-]*)\2\s*\)/g;
  let m;
  while ((m = re.exec(t))) {
    const byId = m[1] === 'getElementById';
    if (!byId && m[3] !== '#') continue;
    if (byId && m[3] === '#') continue;
    const start = m.index + m[0].indexOf(m[2]) + 1 + m[3].length;
    out.push({ id: m[4], start, end: start + m[4].length });
  }
  return out;
}

/** 스크립트가 스스로 그 id 를 만드는가(`el.id = 'x'`, `setAttribute('id', 'x')`, UIML 조각 문자열의 `id="x"`): 그러면 경고하지 않는다. @param {string} js @param {string} id */
function createsId(js, id) {
  const q = id.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  return new RegExp(`\\.id\\s*=\\s*["'\`]${q}["'\`]|setAttribute\\(\\s*["']id["']\\s*,\\s*["'\`]${q}["'\`]|\\bid\\s*=\\s*\\\\?["']${q}\\\\?["']`).test(js);
}

/** 글자 위치 → {line, character}(0부터). @param {string} text @param {number} offset */
function position(text, offset) {
  let line = 0, last = -1;
  for (let i = 0; i < offset && i < text.length; i++) {
    if (text.charCodeAt(i) === 10) {
      line++;
      last = i;
    }
  }
  return { line, character: offset - last - 1 };
}

module.exports = { HOOKS, parseUiml, functionDefs, idUses, createsId, position };

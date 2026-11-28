// @ts-check
'use strict';
/**
 * .uicss 의 순수 분석(vscode 에 의존하지 않아 node 로 시험한다, docs/editor-code-plan.md C2c).
 * 작은 스캐너: 주석·문자열을 건너뛰고 중괄호 깊이를 세며, 블록 안의 `속성: 값;` 을 선언으로 읽는다. 중첩 규칙(`&:hover {`), `@media`, `@keyframes` 도 같은 규칙.
 */

/** @typedef {{ prop: string, propStart: number, propEnd: number, valueStart: number, valueEnd: number, value: string }} Decl */

/** 선언들. @param {string} text @returns {Decl[]} */
function declarations(text) {
  /** @type {Decl[]} */
  const out = [];
  let depth = 0, stmt = -1;                 // stmt: 지금 문장의 시작(-1 이면 아직 없음)
  const n = text.length;
  const finish = (/** @type {number} */ end) => {
    if (stmt < 0 || depth === 0) return;
    const s = text.slice(stmt, end);
    const colon = s.indexOf(':');
    if (colon > 0) {
      const raw = s.slice(0, colon);
      const prop = raw.trim();
      if (/^-{0,2}[A-Za-z_][\w-]*$/.test(prop)) {
        const propStart = stmt + raw.indexOf(prop);
        let vs = stmt + colon + 1;
        while (vs < end && /\s/.test(text[vs])) vs++;
        let ve = end;
        while (ve > vs && /\s/.test(text[ve - 1])) ve--;
        out.push({ prop, propStart, propEnd: propStart + prop.length, valueStart: vs, valueEnd: ve, value: text.slice(vs, ve) });
      }
    }
  };
  for (let i = 0; i < n; i++) {
    const c = text[i];
    if (c === '/' && text[i + 1] === '*') {
      const e = text.indexOf('*/', i + 2);
      i = e < 0 ? n : e + 1;
      continue;
    }
    if (c === '"' || c === "'") {
      if (stmt < 0) stmt = i;
      let j = i + 1;
      while (j < n && text[j] !== c && text[j] !== '\n') j += text[j] === '\\' ? 2 : 1;
      i = j;
      continue;
    }
    if (c === '{') {
      depth++;
      stmt = -1;                              // 앞의 문장은 선택자였다
    } else if (c === ';') {
      finish(i);
      stmt = -1;
    } else if (c === '}') {
      finish(i);
      stmt = -1;
      depth = Math.max(0, depth - 1);
    } else if (stmt < 0 && !/\s/.test(c)) {
      stmt = i;
    }
  }
  return out;
}

/**
 * 자동 완성 자리: 블록 안 문장 머리면 `property`(지금 친 앞부분), `속성:` 뒤면 `value`(속성 이름과 친 앞부분), 아니면 null.
 * @param {string} text @param {number} offset
 * @returns {{ kind: 'property', prefix: string } | { kind: 'value', prop: string, prefix: string } | null}
 */
function completionContext(text, offset) {
  let depth = 0, stmt = -1;
  for (let i = 0; i < offset; i++) {
    const c = text[i];
    if (c === '/' && text[i + 1] === '*') {
      const e = text.indexOf('*/', i + 2);
      if (e < 0 || e + 2 > offset) return null;          // 주석 안
      i = e + 1;
      continue;
    }
    if (c === '{') {
      depth++;
      stmt = -1;
    } else if (c === ';') {
      stmt = -1;
    } else if (c === '}') {
      depth = Math.max(0, depth - 1);
      stmt = -1;
    } else if (stmt < 0 && !/\s/.test(c)) {
      stmt = i;
    }
  }
  if (depth === 0) return null;
  const s = stmt < 0 ? '' : text.slice(stmt, offset);
  const colon = s.indexOf(':');
  if (colon < 0) {
    if (/^-{0,2}[\w-]*$/.test(s)) return { kind: 'property', prefix: s };
    return null;                                         // 중첩 선택자(&:hover) 등
  }
  const prop = s.slice(0, colon).trim();
  if (!/^-{0,2}[A-Za-z_][\w-]*$/.test(prop)) return null;
  const rest = s.slice(colon + 1);
  const m = /[\w#.-]*$/.exec(rest);
  return { kind: 'value', prop, prefix: m ? m[0] : '' };
}

/** @typedef {{ start: number, end: number, r: number, g: number, b: number, a: number }} ColorAt */

/** 색 글자 → 0~1 RGBA. `#RGB #RGBA #RRGGBB #RRGGBBAA`(CSS: 알파가 뒤), 아니면 null. @param {string} hex */
function parseHex(hex) {
  const h = hex.replace(/^#/, '');
  if (!/^[0-9a-fA-F]+$/.test(h) || ![3, 4, 6, 8].includes(h.length)) return null;
  const full = h.length <= 4 ? [...h].map((c) => c + c).join('') : h;
  const v = (/** @type {number} */ i) => parseInt(full.slice(i, i + 2), 16) / 255;
  return { r: v(0), g: v(2), b: v(4), a: full.length === 8 ? v(6) : 1 };
}

/** 0~1 RGBA → `#RRGGBB`(불투명) / `#RRGGBBAA`. @param {{r:number,g:number,b:number,a:number}} c */
function formatHex(c) {
  const x = (/** @type {number} */ v) => Math.round(Math.max(0, Math.min(1, v)) * 255).toString(16).padStart(2, '0').toUpperCase();
  return '#' + x(c.r) + x(c.g) + x(c.b) + (c.a >= 1 ? '' : x(c.a));
}

/** .uicss 선언 값 안의 hex 색(선택자 `#id` 는 빼려고 선언 값만 본다). @param {string} text @returns {ColorAt[]} */
function cssColors(text) {
  /** @type {ColorAt[]} */
  const out = [];
  for (const d of declarations(text)) {
    const re = /#[0-9a-fA-F]{3,8}\b/g;
    let m;
    while ((m = re.exec(d.value))) {
      const c = parseHex(m[0]);
      if (c) out.push({ start: d.valueStart + m.index, end: d.valueStart + m.index + m[0].length, ...c });
    }
  }
  return out;
}

/** .uiml 속성 값의 hex 색(`background="#..."`, `style="color: #..."`). 주석 안은 뺀다. @param {string} text @returns {ColorAt[]} */
function uimlColors(text) {
  const t = text.replace(/<!--[\s\S]*?-->/g, (m) => m.replace(/[^\n]/g, ' '));
  /** @type {ColorAt[]} */
  const out = [];
  const attr = /\s[\w:-]+\s*=\s*(["'])([^"']*)\1/g;
  let m;
  while ((m = attr.exec(t))) {
    const vStart = m.index + m[0].length - 1 - m[2].length;
    const re = /(^|[\s:,(])(#[0-9a-fA-F]{3,8})\b/g;
    let c;
    while ((c = re.exec(m[2]))) {
      const col = parseHex(c[2]);
      const s = vStart + c.index + c[1].length;
      if (col) out.push({ start: s, end: s + c[2].length, ...col });
    }
  }
  return out;
}

/** `--x: …` 정의들. @param {string} text @returns {{ name: string, start: number, end: number }[]} */
function customPropertyDefs(text) {
  return declarations(text).filter((d) => d.prop.startsWith('--')).map((d) => ({ name: d.prop, start: d.propStart, end: d.propEnd }));
}

/** 그 자리의 `var(--x)` 이름(없으면 null). @param {string} text @param {number} offset */
function varAt(text, offset) {
  const re = /var\(\s*(--[\w-]+)/g;
  let m;
  while ((m = re.exec(text))) {
    const s = m.index + m[0].length - m[1].length;
    if (offset >= s && offset <= s + m[1].length) return { name: m[1], start: s, end: s + m[1].length };
  }
  return null;
}

module.exports = { declarations, completionContext, parseHex, formatHex, cssColors, uimlColors, customPropertyDefs, varAt };

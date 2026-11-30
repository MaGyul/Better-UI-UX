// @ts-check
'use strict';
/**
 * UIML 의 XML 규칙(docs/code-fix-plan.md F10h). 게임은 XML 보다 조금 느슨하게 읽는다(core `UiParser.escapeLenientXml`):
 *  - 인라인 `<script>`·`<style>` 본문은 CDATA 로 감싼 것처럼 읽는다(날것의 `<`, 단독 `&` 가 된다).
 *  - 식 속성 `test`·`each`·`key` 의 값에는 `<`·단독 `&` 를 그대로 쓸 수 있다.
 * 이 모듈은 vscode 에 의존하지 않는다(node 로 시험한다):
 *  - {@link check}: 게임과 같은 규칙으로 잘 짜였는지 본다(XML 도구가 아니라 게임이 받는지).
 *  - {@link strictify}: XML 도구(XSD 검사, IDE)가 받는 엄격한 XML 로 바꾼다. 게임은 바꾸기 전과 같게 읽는다.
 */

const EXPR_ATTRS = new Set(['test', 'each', 'key']);
const RAW_TAGS = new Set(['script', 'style']);
/** 올바른 엔티티 참조(이름 5개와 숫자). */
const ENTITY = /^&(?:amp|lt|gt|quot|apos|#[0-9]+|#x[0-9a-fA-F]+);/;
/** 단독 `&`(엔티티가 아닌 것). */
const LONE_AMP = /&(?!(?:amp|lt|gt|quot|apos|#[0-9]+|#x[0-9a-fA-F]+);)/g;

/** @param {string} c */
function isNameStart(c) { return /[\p{L}_:]/u.test(c); }

/** @param {string} c */
function isNameChar(c) { return isNameStart(c) || /[\p{Nd}\-.]/u.test(c); }

/** 본문 안 CDATA·주석 속의 끝 태그는 넘어가며 `</name` 의 위치(없으면 글 끝). @param {string} xml @param {number} from @param {string} name */
function rawBodyEnd(xml, from, name) {
  let p = from;
  for (;;) {
    const lt = xml.indexOf('<', p);
    if (lt < 0) return xml.length;
    if (xml.startsWith('<![CDATA[', lt)) { p = pastEnd(xml, lt + 9, ']]>'); continue; }
    if (xml.startsWith('<!--', lt)) { p = pastEnd(xml, lt + 4, '-->'); continue; }
    const after = lt + 2 + name.length;
    if (xml.startsWith('</' + name, lt) && (after >= xml.length || !isNameChar(xml[after]))) return lt;
    p = lt + 1;
  }
}

/** @param {string} xml @param {number} from @param {string} end */
function pastEnd(xml, from, end) {
  const e = xml.indexOf(end, from);
  return e < 0 ? xml.length : e + end.length;
}

/**
 * @typedef {{ offset: number, length: number, message: string, template: string, args: string[] }} XmlProblem
 *   message 는 영어 글, template/args 는 번역용({0} 자리, vscode.l10n.t 에 그대로 넘긴다)
 */

/**
 * 게임이 읽을 수 있는지 본다(잘 짜임만: 태그 짝, 속성 꼴, 엔티티). 문제 위치는 원래 글의 글자 위치다.
 * @param {string} xml
 * @returns {XmlProblem[]}
 */
function check(xml) {
  /** @type {XmlProblem[]} */
  const out = [];
  /** @type {{ name: string, offset: number }[]} */
  const stack = [];
  let roots = 0;
  const n = xml.length;
  let i = 0;
  /** @param {number} at @param {number} len @param {string} template @param {...string} args */
  const bad = (at, len, template, ...args) => {
    if (out.length >= 50) return;
    const message = template.replace(/\{(\d+)\}/g, (m, k) => args[Number(k)] ?? m);
    out.push({ offset: at, length: Math.max(1, len), message, template, args });
  };
  /** 글자 구간의 단독 `&`. @param {number} from @param {number} to */
  const amps = (from, to) => {
    for (let k = xml.indexOf('&', from); k >= 0 && k < to; k = xml.indexOf('&', k + 1)) {
      if (!ENTITY.test(xml.slice(k, k + 12))) bad(k, 1, "'&' must be written as &amp; (or use a valid entity)");
    }
  };
  while (i < n) {
    const lt = xml.indexOf('<', i);
    const textEnd = lt < 0 ? n : lt;
    amps(i, textEnd);
    if (stack.length === 0 && xml.slice(i, textEnd).trim() && roots > 0) bad(i, textEnd - i, 'Text after the root element');
    if (lt < 0) break;
    if (xml.startsWith('<!--', lt)) {
      const e = xml.indexOf('-->', lt + 4);
      if (e < 0) { bad(lt, 4, 'Comment is not closed (-->)'); break; }
      i = e + 3;
      continue;
    }
    if (xml.startsWith('<![CDATA[', lt)) {
      const e = xml.indexOf(']]>', lt + 9);
      if (e < 0) { bad(lt, 9, 'CDATA section is not closed (]]>)'); break; }
      i = e + 3;
      continue;
    }
    if (xml.startsWith('<?', lt)) { i = pastEnd(xml, lt + 2, '?>'); continue; }
    if (xml.startsWith('<!', lt)) { i = pastEnd(xml, lt + 2, '>'); continue; }
    if (xml[lt + 1] === '/') {                                                  // 끝 태그
      let e = lt + 2;
      while (e < n && isNameChar(xml[e])) e++;
      const name = xml.slice(lt + 2, e);
      const gt = xml.indexOf('>', e);
      if (!name || gt < 0 || xml.slice(e, gt).trim()) { bad(lt, Math.max(2, e - lt), 'Malformed end tag'); i = gt < 0 ? n : gt + 1; continue; }
      const top = stack[stack.length - 1];
      if (!top) bad(lt, gt + 1 - lt, '</{0}> has no matching start tag', name);
      else if (top.name !== name) {
        bad(lt, gt + 1 - lt, '</{0}> does not close <{1}>', name, top.name);
        const at = stack.map((s) => s.name).lastIndexOf(name);
        if (at >= 0) stack.length = at;                                         // 짝이 아래에 있으면 거기까지 닫는다(오류가 줄줄이 나지 않게)
      } else stack.pop();
      i = gt + 1;
      continue;
    }
    if (lt + 1 >= n || !isNameStart(xml[lt + 1])) { bad(lt, 1, "'<' must be written as &lt; here"); i = lt + 1; continue; }
    // 시작 태그
    let e = lt + 1;
    while (e < n && isNameChar(xml[e])) e++;
    const name = xml.slice(lt + 1, e);
    /** @type {Set<string>} */
    const seen = new Set();
    let j = e, closed = false, self = false;
    while (j < n) {
      const c = xml[j];
      if (/\s/.test(c)) { j++; continue; }
      if (c === '>') { closed = true; j++; break; }
      if (c === '/' && xml[j + 1] === '>') { closed = self = true; j += 2; break; }
      if (!isNameStart(c)) { bad(j, 1, "Unexpected '{0}' in <{1}>", c, name); j++; continue; }
      let a = j;
      while (j < n && isNameChar(xml[j])) j++;
      const attr = xml.slice(a, j);
      if (seen.has(attr)) bad(a, attr.length, 'Attribute {0} is written twice', attr);
      seen.add(attr);
      while (j < n && /\s/.test(xml[j])) j++;
      if (xml[j] !== '=') { bad(a, attr.length, 'Attribute {0} needs ="value"', attr); continue; }
      j++;
      while (j < n && /\s/.test(xml[j])) j++;
      const q = xml[j];
      if (q !== '"' && q !== "'") { bad(j, 1, 'The value of {0} must be in quotes', attr); continue; }
      const close = xml.indexOf(q, j + 1);
      if (close < 0) { bad(a, j + 1 - a, 'The value of {0} is not closed', attr); j = n; break; }
      if (!EXPR_ATTRS.has(attr)) {                                              // test/each/key 는 게임이 < 와 & 를 받는다
        const lt2 = xml.indexOf('<', j + 1);
        if (lt2 >= 0 && lt2 < close) bad(lt2, 1, "'<' must be written as &lt; in an attribute value");
        amps(j + 1, close);
      }
      j = close + 1;
    }
    if (!closed) { bad(lt, e - lt, '<{0}> is not closed (>)', name); break; }
    if (stack.length === 0) {
      roots++;
      if (roots === 2) bad(lt, e - lt, 'Only one root element is allowed');
    }
    i = j;
    if (self) continue;
    if (RAW_TAGS.has(name)) {                                                   // 인라인 script·style: 게임은 CDATA 처럼 읽는다
      const end = rawBodyEnd(xml, i, name);
      if (end >= n) { bad(lt, e - lt, '<{0}> is not closed', name); break; }
      i = end;
    }
    stack.push({ name, offset: lt });
  }
  for (const s of stack) bad(s.offset, s.name.length + 1, '<{0}> is not closed', s.name);
  return out;
}

/**
 * XML 도구가 받는 엄격한 XML 로: 인라인 script·style 의 날것의 `<`·단독 `&` 는 CDATA 로 감싸고(이미 엔티티나 XML 주석을 쓴 본문은
 * 감싸면 뜻이 바뀌므로 그 글자만 `&lt;`·`&amp;` 로), 식 속성 값의 `<`·단독 `&` 는 `&lt;`·`&amp;` 로 바꾼다. 게임은 바꾸기 전과 같게 읽는다.
 * @param {string} xml
 */
function strictify(xml) {
  let out = '';
  let i = 0;
  const n = xml.length;
  while (i < n) {
    const lt = xml.indexOf('<', i);
    if (lt < 0) { out += xml.slice(i); break; }
    out += xml.slice(i, lt);
    if (xml.startsWith('<!--', lt)) { const e = pastEnd(xml, lt + 4, '-->'); out += xml.slice(lt, e); i = e; continue; }
    if (xml.startsWith('<![CDATA[', lt)) { const e = pastEnd(xml, lt + 9, ']]>'); out += xml.slice(lt, e); i = e; continue; }
    if (xml.startsWith('<?', lt)) { const e = pastEnd(xml, lt + 2, '?>'); out += xml.slice(lt, e); i = e; continue; }
    if (xml.startsWith('<!', lt)) { const e = pastEnd(xml, lt + 2, '>'); out += xml.slice(lt, e); i = e; continue; }
    if (lt + 1 >= n || !isNameStart(xml[lt + 1])) { out += '<'; i = lt + 1; continue; }
    let e = lt + 1;
    while (e < n && isNameChar(xml[e])) e++;
    const name = xml.slice(lt + 1, e);
    const tag = copyStartTag(xml, lt, e);
    out += tag.text;
    i = tag.end;
    const self = tag.text.endsWith('/>');
    if (!self && RAW_TAGS.has(name)) {
      const end = rawBodyEnd(xml, i, name);
      out += rawBody(xml.slice(i, end));
      i = end;
    }
  }
  return out;
}

/** 시작 태그를 옮기며 식 속성 값만 고친다. @param {string} xml @param {number} at @param {number} nameEnd */
function copyStartTag(xml, at, nameEnd) {
  let text = xml.slice(at, nameEnd);
  let i = nameEnd;
  const n = xml.length;
  while (i < n) {
    const c = xml[i];
    if (c === '>') return { text: text + c, end: i + 1 };
    if (c === '"' || c === "'") { const e = pastEnd(xml, i + 1, c); text += xml.slice(i, e); i = e; continue; }
    if (!isNameStart(c)) { text += c; i++; continue; }
    const a = i;
    while (i < n && isNameChar(xml[i])) i++;
    const attr = xml.slice(a, i);
    let j = i;
    while (j < n && /\s/.test(xml[j])) j++;
    if (xml[j] !== '=') { text += xml.slice(a, i); continue; }
    j++;
    while (j < n && /\s/.test(xml[j])) j++;
    const q = xml[j];
    if (q !== '"' && q !== "'") { text += xml.slice(a, j); i = j; continue; }
    const close = xml.indexOf(q, j + 1);
    if (close < 0) return { text: text + xml.slice(a), end: n };
    let body = xml.slice(j + 1, close);
    if (EXPR_ATTRS.has(attr)) body = body.replace(LONE_AMP, '&amp;').replace(/</g, '&lt;');
    text += xml.slice(a, j + 1) + body + q;
    i = close + 1;
  }
  return { text, end: n };
}

/** 인라인 script·style 본문 하나. @param {string} body */
function rawBody(body) {
  if (body.includes('<![CDATA[')) return body;
  const needs = body.includes('<') || LONE_AMP.test(body);
  LONE_AMP.lastIndex = 0;
  if (!needs) return body;
  const entities = /&(?:amp|lt|gt|quot|apos|#[0-9]+|#x[0-9a-fA-F]+);/.test(body);
  if (!entities && !body.includes('<!--')) return '<![CDATA[' + body.split(']]>').join(']]]]><![CDATA[>') + ']]>';
  // 엔티티나 XML 주석이 있다: 감싸면 뜻이 바뀌므로 날것의 글자만 엔티티로(게임의 escapeRawText 와 같다)
  let out = '';
  let i = 0;
  while (i < body.length) {
    const lt = body.indexOf('<', i);
    const chunk = body.slice(i, lt < 0 ? body.length : lt);
    out += chunk.replace(LONE_AMP, '&amp;');
    if (lt < 0) break;
    if (body.startsWith('<!--', lt)) { const e = pastEnd(body, lt + 4, '-->'); out += body.slice(lt, e); i = e; } else { out += '&lt;'; i = lt + 1; }
  }
  return out;
}

/** 글자 위치 → {line, character}(0부터). @param {string} text @param {number} offset */
function positionAt(text, offset) {
  let line = 0, last = 0;
  for (let k = text.indexOf('\n'); k >= 0 && k < offset; k = text.indexOf('\n', k + 1)) { line++; last = k + 1; }
  return { line, character: offset - last };
}

module.exports = { check, strictify, positionAt, EXPR_ATTRS };

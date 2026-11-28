// 데모 페이지 공통: 섹션 제목, "부를 코드" 버튼 + 결과 줄, 실시간 값 줄.
// 버튼에는 실제로 부르는 코드가 그대로 적혀 있고, 누르면 결과(또는 오류)를 JSON 으로 짧게 보여 준다. Promise 를 돌려주는 함수는 기다린다.

/** 요소 하나를 만든다. attrs 의 text 는 text 속성, class 는 class 이름. */
function el(tag, attrs, children) {
  const e = document.createElement(tag);
  for (const k in attrs || {}) e.setAttribute(k, attrs[k]);
  for (const c of children || []) e.append(c);
  return e;
}

/** 값을 짧은 글자로. 너무 길면 자른다. */
function fmt(v) {
  let s;
  try {
    s = v === undefined ? 'undefined' : JSON.stringify(v);
  } catch (e) {
    s = String(v);
  }
  if (s === undefined) s = String(v);
  return s.length > 600 ? s.slice(0, 600) + ' …' : s;
}

/** 섹션 제목(모듈 이름과 설명). */
function section(parent, module, noteKey) {
  parent.append(el('row', {class: 'section'}, [
    el('label', {class: 'module', text: module}),
    el('label', {class: 'note', text: noteKey ? i18n.t(noteKey) : ''})
  ]));
}

const calls = [];

/** 버튼의 onClick(script:demoRun): data-i 번째 데모를 부르고 결과를 보여 준다. */
globalThis.demoRun = async function demoRun() {
  const c = calls[Number(this.dataset.i)];
  if (!c) return;
  c.out.setAttribute('text', '…');
  try {
    const r = await c.fn();
    c.out.classList.remove('error');
    c.out.setAttribute('text', '→ ' + fmt(r));
  } catch (e) {
    c.out.classList.add('error');
    c.out.setAttribute('text', '✗ ' + (e && e.name ? e.name : 'Error') + ': ' + (e && e.message ? e.message : e));
  }
};

/** "코드" 버튼과 결과 줄. fn 은 값(또는 Promise)을 돌려준다. 결과 요소를 돌려준다. */
function call(parent, code, fn) {
  const out = el('label', {class: 'result', text: ''});           // 줄바꿈하는 label(white-space: normal)
  // 버튼 글자는 § 를 서식으로 그리므로, 코드가 그대로 보이게 \u00a7 로 바꿔 적는다
  const btn = el('button', {class: 'code', text: code.split('\u00a7').join('\\u00a7'), onClick: 'script:demoRun', 'data-i': String(calls.length)});
  calls.push({fn, out});
  parent.append(el('column', {class: 'call'}, [btn, out]));
  return out;
}

/** 실시간 값 줄: 이름 + 값(나중에 set 으로 바꾼다). */
function live(parent, name) {
  const value = el('label', {class: 'live', text: '-'});
  parent.append(el('row', {class: 'live-row'}, [el('label', {class: 'live-name', text: name}), value]));
  return {set: (v) => value.setAttribute('text', typeof v === 'string' ? v : fmt(v))};
}

/** 스크립트가 돌면 "스크립트가 꺼져 있다" 안내를 숨긴다. */
function ready() {
  const n = document.getElementById('noscript');
  if (n) n.style.display = 'none';
}

module.exports = {el, fmt, section, call, live, ready};

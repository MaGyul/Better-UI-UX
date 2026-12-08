// 부트스트랩 1: 호스트 다리를 숨기고, 다른 부트스트랩 파일이 함께 쓰는 내부 객체(R)를 만든다.
// 사용자 스크립트보다 먼저 실행된다. 마지막 파일(90-entry.js)이 R 을 전역에서 지운다.
(function () {
  'use strict';
  const B = globalThis.__bridge;            // GraalDomBridge(@Export 메서드만 보인다)
  const G = globalThis.Graal;
  delete globalThis.__bridge;
  delete globalThis.Graal;                  // 버전 정보 외에 쓸 일이 없다(처리 안 된 Promise 거부 핸들러만 먼저 잡아 둔다)
  delete globalThis.load;
  delete globalThis.Java;                   // 호스트 클래스 조회가 막혀 있어 쓸모없다
  delete globalThis.loadWithNewGlobal;

  const R = Object.create(null);
  Object.defineProperty(globalThis, '__uiux', {value: R, configurable: true, enumerable: false, writable: false});
  R.jsonParse = JSON.parse;
  R.jsonStringify = JSON.stringify;

  /** DOM 오류. name 은 SyntaxError, NotFoundError 같은 DOMException 이름이다. */
  class DOMException extends Error {
    constructor(message, name) {
      super(message === undefined ? '' : String(message));
      Object.defineProperty(this, 'name', {value: name === undefined ? 'Error' : String(name), configurable: true, writable: true});
    }
    get code() {
      const codes = {IndexSizeError: 1, HierarchyRequestError: 3, WrongDocumentError: 4, InvalidCharacterError: 5, NoModificationAllowedError: 7,
                     NotFoundError: 8, NotSupportedError: 9, InvalidStateError: 11, SyntaxError: 12, InvalidModificationError: 13,
                     NamespaceError: 14, InvalidAccessError: 15, TypeMismatchError: 17, SecurityError: 18, NetworkError: 19,
                     AbortError: 20, URLMismatchError: 21, QuotaExceededError: 22, TimeoutError: 23, InvalidNodeTypeError: 24, DataCloneError: 25};
      return codes[this.name] || 0;
    }
  }
  Object.defineProperty(globalThis, 'DOMException', {value: DOMException, writable: true, configurable: true});
  R.DOMException = DOMException;

  /** 호스트가 던진 오류(Java 예외) → DOMException / TypeError. */
  function conv(e) {
    if (e == null || typeof e !== 'object') return e;
    let name = null, msg = '';
    try { if (typeof e.domName === 'function') name = String(e.domName()); } catch (x) { /* DOM 오류가 아니다 */ }
    if (name === null) return e;                    // 스크립트 쪽 오류는 그대로
    try { msg = String(e.getMessage()); } catch (x) { msg = String(e.message || ''); }
    if (name === 'TypeError') return new TypeError(msg);
    return new DOMException(msg, name);
  }
  R.conv = conv;

  // 다리의 메서드를 감싼다: 호스트 예외를 JS 오류로 바꾼다.
  const NAMES = ['hasDocument', 'root', 'byId', 'query', 'queryAll', 'matches', 'closest', 'tag', 'parent', 'children', 'sibling', 'isConnected',
    'contains', 'attr', 'flag', 'attrNames', 'setAttr', 'text', 'setText', 'setStyle', 'computed', 'rect', 'viewport', 'create', 'cloneNode',
    'insertBefore', 'remove', 'outerXml', 'innerXml', 'setInnerXml', 'setOuterXml', 'insertAdjacent', 'focused', 'focus', 'blur', 'command',
    'warn', 'translate', 'now', 'requestFrame', 'listen', 'cancel', 'settle', 'click', 'takeMutations', 'observeMutations',
    'storageGet', 'storageHas', 'storageSet', 'storageRemove', 'storageClear', 'storageSize', 'storageKey', 'storageKeys', 'storageBytes',
    'storageLimit', 'storagePersistent', 'worldPresent', 'mcv', 'maxWorkers',
    'siblingNode', 'childNodes', 'nodeType', 'createText', 'data', 'setData',
    'module', 'moduleCwd', 'scriptDir', 'apiRequire', 'apiCall', 'apiRelease',
    'media', 'mediaError', 'mediaControl', 'dataSet', 'dataRemove', 'dataGet', 'dataKeys', 'slotCursorGet', 'slotCursorSet', 'slotSetItem', 'popover', 'toast'];
  const D = Object.create(null);
  for (const n of NAMES) {
    D[n] = function () {
      try {
        return B[n](...arguments);
      } catch (e) {
        throw conv(e);
      }
    };
  }
  R.D = D;

  /** 호스트 배열(ProxyArray) → JS 배열. */
  R.arr = function (p) {
    const out = [];
    if (p == null) return out;
    for (let i = 0; i < p.length; i++) out.push(p[i]);
    return out;
  };

  /** 호스트가 넘긴 값(Map/List 프록시)을 보통 JS 객체/배열로 깊게 복사한다. */
  function plain(v, depth) {
    if (v === null || typeof v !== 'object') return v;
    if ((depth = (depth || 0) + 1) > 32) return null;
    if (Array.isArray(v) || (typeof v.length === 'number' && !Object.keys(v).length)) {
      const out = [];
      for (let i = 0; i < v.length; i++) out.push(plain(v[i], depth));
      return out;
    }
    const out = {};
    for (const k of Object.keys(v)) out[k] = plain(v[k], depth);
    return out;
  }
  R.plain = plain;

  /** 오류를 콘솔 한 줄로. */
  R.describe = function (err) {
    if (err && typeof err === 'object' && err.stack) return String(err.stack);
    return String(err);
  };
  /** 잡히지 않은 오류: 호스트의 오류 화면으로(메시지 + 스택 한 덩어리). 받을 곳이 없으면 콘솔에. */
  function uncaught(prefix, err) {
    let text;
    try { text = prefix + R.describe(err); } catch (x) { text = prefix + '?'; }
    try { if (B.reportError(text)) return; } catch (x) { /* 콘솔로 */ }
    try { console.error(text); } catch (x) { /* 콘솔이 망가져도 계속 */ }
  }
  R.report = function (err) { uncaught('Uncaught ', err); };

  if (G && typeof G.setUnhandledPromiseRejectionHandler === 'function') {
    G.setUnhandledPromiseRejectionHandler(function (reason) { uncaught('Uncaught (in promise) ', reason); });
  }

  /** i18n.t(키, 인자...): 지금 언어의 문구(모르는 키면 키 그대로). */
  const i18n = Object.freeze({
    t: function (key) {
      return D.translate(String(key), Array.prototype.slice.call(arguments, 1).map(String));
    }
  });
  Object.defineProperty(globalThis, 'i18n', {value: i18n, writable: true, configurable: true});

  /** mc.command('say hi'): 플레이어 권한으로 명령을 실행한다(config 의 허용 목록에 있어야 한다). */
  const mc = Object.freeze({
    command: function (line) { D.command(String(line)); }
  });
  Object.defineProperty(globalThis, 'mc', {value: mc, writable: true, configurable: true});

  /** queueMicrotask: 기본 Promise 위에서. */
  Object.defineProperty(globalThis, 'queueMicrotask', {
    value: function queueMicrotask(cb) {
      if (typeof cb !== 'function') throw new TypeError("Failed to execute 'queueMicrotask': parameter 1 is not of type 'Function'.");
      Promise.resolve().then(function () {
        try { cb(); } catch (e) { R.report(e); }
      });
    }, writable: true, configurable: true
  });

  /** structuredClone: JSON 으로 표현할 수 있는 값(그리고 Date, Map, Set, 원시값)까지. */
  function clone(v, seen) {
    if (v === null || typeof v !== 'object') {
      if (typeof v === 'function' || typeof v === 'symbol') throw new DOMException('value could not be cloned', 'DataCloneError');
      return v;
    }
    if (seen.has(v)) return seen.get(v);
    let out;
    if (v instanceof Date) out = new Date(v.getTime());
    else if (v instanceof RegExp) out = new RegExp(v.source, v.flags);
    else if (v instanceof Map) {
      out = new Map();
      seen.set(v, out);
      v.forEach(function (val, key) { out.set(clone(key, seen), clone(val, seen)); });
      return out;
    } else if (v instanceof Set) {
      out = new Set();
      seen.set(v, out);
      v.forEach(function (val) { out.add(clone(val, seen)); });
      return out;
    } else if (Array.isArray(v)) {
      out = [];
      seen.set(v, out);
      for (let i = 0; i < v.length; i++) out[i] = clone(v[i], seen);
      return out;
    } else if (ArrayBuffer.isView(v)) {
      out = v.slice();
    } else {
      const proto = Object.getPrototypeOf(v);
      if (proto !== Object.prototype && proto !== null && !(v instanceof Error)) {
        // 클래스 인스턴스는 보통 객체로(브라우저와 같다)
      }
      out = {};
      seen.set(v, out);
      for (const k of Object.keys(v)) {
        const val = v[k];
        if (typeof val === 'function') throw new DOMException('value could not be cloned', 'DataCloneError');
        out[k] = clone(val, seen);
      }
      return out;
    }
    seen.set(v, out);
    return out;
  }
  Object.defineProperty(globalThis, 'structuredClone', {
    value: function structuredClone(v) { return clone(v, new Map()); }, writable: true, configurable: true
  });
})();

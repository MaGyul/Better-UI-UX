// 부트스트랩 5.5: Worker. GraalJS 의 기본 Worker 를 감싸서
//  - 문서마다 동시에 config 의 scripting.maxWorkers 개(기본 4)까지만 만들고,
//  - 메시지를 브라우저처럼 worker.onmessage / addEventListener('message') 로 전달한다.
// 기본 Worker 의 getMessage() 는 메시지가 올 때까지 막히므로, 워커 쪽 postMessage 가 SharedArrayBuffer 의 카운터를 올리게 하고
// 메인 쪽은 카운터만큼만 getMessage() 를 부른다(막히지 않는다). 메인은 타이머 진입점에서 주기적으로 확인한다.
(function () {
  'use strict';
  const R = globalThis.__uiux;
  const Native = globalThis.Worker;
  if (typeof Native !== 'function') return;
  const POLL_MS = 16;
  const live = new Set();

  // 워커 안에서 먼저 실행되는 코드: postMessage 를 감싸 카운터를 올리고, 첫 메시지(카운터 SAB)를 받아 둔다.
  const WORKER_PRELUDE = `(function () {
    var post = globalThis.postMessage, counter = null, handler = null, queue = [], listeners = [];
    delete globalThis.Graal;
    var nativeRequire = globalThis.require, moduleMsg = __UIUX_MODULE_MSG__;
    if (typeof nativeRequire === 'function') {
      globalThis.require = function require(id) {
        if (typeof id === 'string' && /^[a-z0-9_.-]{1,32}:[a-z0-9_.\\/-]{1,64}$/.test(id)) throw new Error(moduleMsg.replace('%ID%', id));
        return nativeRequire(id);
      };
    }
    globalThis.self = globalThis;
    var outbox = [];                                   // 카운터를 받기 전에 보낸 메시지(시작하자마자 보내는 워커)
    function send(m) { post(m); Atomics.add(counter, 0, 1); }
    globalThis.postMessage = function (m) { if (counter) send(m); else outbox.push(m); };
    function deliver(data) {
      var e = {data: data, type: 'message', target: globalThis};
      if (typeof handler === 'function') { try { handler.call(globalThis, e); } catch (x) { console.error('Uncaught ' + (x && x.stack || x)); } }
      for (var i = 0; i < listeners.length; i++) { try { listeners[i].call(globalThis, e); } catch (x) { console.error('Uncaught ' + (x && x.stack || x)); } }
    }
    function receive(m) {
      var data = m && typeof m === 'object' && 'data' in m ? m.data : m;      // GraalJS 는 {data} 이벤트로 준다
      if (counter === null && data && data.__uiuxCounter) {
        counter = new Int32Array(data.__uiuxCounter);
        var o = outbox; outbox = []; o.forEach(send);
        return;
      }
      if (handler === null && !listeners.length) { queue.push(data); return; }
      deliver(data);
    }
    Object.defineProperty(globalThis, 'onmessage', {
      get: function () { return receive; },
      set: function (f) { handler = f; var q = queue; queue = []; q.forEach(deliver); },
      configurable: true
    });
    globalThis.addEventListener = function (type, fn) {
      if (type === 'message' && typeof fn === 'function') { listeners.push(fn); var q = queue; queue = []; q.forEach(deliver); }
    };
    globalThis.removeEventListener = function (type, fn) {
      if (type === 'message') listeners = listeners.filter(function (l) { return l !== fn; });
    };
  })();
`;

  class Worker extends EventTarget {
    constructor(script, options) {
      super();
      const max = R.D.maxWorkers();
      if (live.size >= max) throw new DOMException('too many workers (max ' + max + ')', 'QuotaExceededError');
      let code;
      if (typeof script === 'function') {
        code = '(' + String(script) + ')();';
      } else {
        const s = String(script);
        const isFile = !(options && options.type === 'string') && /\.(c?js|uijs)$/.test(s);
        code = isFile ? 'require(' + JSON.stringify(s) + ');' : s;
      }
      let msg;
      try { msg = i18n.t('better_uiux.script.module.worker_unavailable', '%ID%'); } catch (e) { msg = 'Built-in modules cannot be used inside a Worker: %ID%'; }
      this._native = new Native(WORKER_PRELUDE.replace('__UIUX_MODULE_MSG__', JSON.stringify(msg)) + code, {type: 'string'});
      this._sab = new SharedArrayBuffer(4);
      this._counter = new Int32Array(this._sab);
      this._taken = 0;
      this._closed = false;
      this.onmessage = null;
      this.onerror = null;
      this._native.postMessage({__uiuxCounter: this._sab});
      live.add(this);
    }
    postMessage(message) {
      if (this._closed) return;
      this._native.postMessage(message);
    }
    terminate() {
      if (this._closed) return;
      this._closed = true;
      live.delete(this);
      try { this._native.terminate(); } catch (e) { /* 이미 끝남 */ }
    }
    /** 쌓인 메시지를 전달한다(막히지 않는다). */
    _pump() {
      if (this._closed) return;
      const ready = Atomics.load(this._counter, 0);
      while (this._taken < ready && !this._closed) {
        this._taken++;
        let data;
        try {
          data = this._native.getMessage();
        } catch (e) {
          R.report(e);
          continue;
        }
        const ev = new MessageEvent('message', {data: data});
        R.trust(ev, 0);
        if (typeof this.onmessage === 'function') {
          try { this.onmessage.call(this, ev); } catch (e) { R.report(e); }
        }
        this.dispatchEvent(ev);
      }
    }
  }

  R.pumpWorkers = function () { for (const w of Array.from(live)) w._pump(); };
  R.workerPollDelay = function () {
    if (!live.size) return -1;
    R.pumpWorkers();
    return live.size ? POLL_MS : -1;
  };
  Object.defineProperty(globalThis, 'Worker', {value: Worker, writable: true, configurable: true});
})();

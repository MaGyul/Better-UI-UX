// 부트스트랩 2: Event / EventTarget / AbortController 와 이벤트 전파(캡처 → 대상 → 버블).
// 기본 동작 취소는 await event.cancel() 이다(true = 막았다). 렌더 스레드는 기다리지 않는다:
// 문서가 기본 동작을 보류해 두고, 리스너(돌려준 Promise 포함)가 끝나면 settle, cancel 이면 버린다.
(function () {
  'use strict';
  const R = globalThis.__uiux, D = R.D;
  const STATE = new WeakMap();               // Event → 내부 상태
  const LISTENERS = new WeakMap();           // EventTarget → Map(종류 → [리스너])
  const MAX_LISTENERS = 1024;
  let passiveWarned = false;

  function st(ev) {
    const s = STATE.get(ev);
    if (!s) throw new TypeError('Illegal invocation');
    return s;
  }

  class Event {
    constructor(type, init) {
      if (arguments.length < 1) throw new TypeError("Failed to construct 'Event': 1 argument required, but only 0 present.");
      init = init || {};
      STATE.set(this, {stop: false, immediate: false, canceled: false, id: 0, passive: false, path: [], dispatching: false,
                       promises: null, trusted: false});
      Object.defineProperties(this, {
        type: {value: String(type), enumerable: true},
        bubbles: {value: !!init.bubbles, enumerable: true},
        cancelable: {value: !!init.cancelable, enumerable: true},
        composed: {value: !!init.composed, enumerable: true},
        timeStamp: {value: D.now(), enumerable: true}
      });
      this.target = null;
      this.currentTarget = null;
      this.eventPhase = 0;
    }
    get isTrusted() { return st(this).trusted; }
    get defaultPrevented() { return st(this).canceled; }
    get srcElement() { return this.target; }
    get returnValue() { return !st(this).canceled; }
    get cancelBubble() { return st(this).stop; }
    set cancelBubble(v) { if (v) st(this).stop = true; }
    stopPropagation() { st(this).stop = true; }
    stopImmediatePropagation() {
      const s = st(this);
      s.stop = true;
      s.immediate = true;
    }
    composedPath() { return st(this).dispatching ? st(this).path.slice() : []; }

    /**
     * 기본 동작을 막는다. 렌더 스레드가 기본 동작을 보류해 둔 동안(리스너가 끝날 때까지, 또는 기한까지) 부르면 막힌다.
     * @returns {Promise<boolean>} 막았으면 true. 이미 실행됐거나 취소할 수 없는 이벤트, passive 리스너 안에서는 false.
     */
    cancel() {
      const s = st(this);
      if (!this.cancelable) return Promise.resolve(false);
      if (s.passive) {
        if (!passiveWarned) {
          passiveWarned = true;
          console.warn('event.cancel() inside a passive listener is ignored');
        }
        return Promise.resolve(false);
      }
      if (s.trusted && s.id > 0) {
        const ok = !!D.cancel(s.id);
        if (ok) s.canceled = true;
        return Promise.resolve(ok);
      }
      s.canceled = true;
      return Promise.resolve(true);
    }

    /** cancel() 과 같지만 결과를 기다리지 않는다(브라우저 코드와의 호환용). */
    preventDefault() { this.cancel(); }

    initEvent(type, bubbles, cancelable) { /* 옛 API: 지원하지 않는다(생성자를 쓴다) */ }
  }
  Event.NONE = 0;
  Event.CAPTURING_PHASE = 1;
  Event.AT_TARGET = 2;
  Event.BUBBLING_PHASE = 3;

  function assignInit(ev, init, defaults) {
    for (const k of Object.keys(defaults)) {
      const v = init && init[k] !== undefined ? init[k] : defaults[k];
      Object.defineProperty(ev, k, {value: v, enumerable: true, configurable: true});
    }
  }

  class CustomEvent extends Event {
    constructor(type, init) {
      super(type, init);
      assignInit(this, init, {detail: null});
    }
  }
  class UIEvent extends Event {
    constructor(type, init) {
      super(type, init);
      assignInit(this, init, {detail: 0, view: null});
    }
  }
  const MOUSE = {screenX: 0, screenY: 0, clientX: 0, clientY: 0, offsetX: 0, offsetY: 0, pageX: 0, pageY: 0, movementX: 0, movementY: 0,
                 button: 0, buttons: 0, shiftKey: false, ctrlKey: false, altKey: false, metaKey: false, relatedTarget: null};
  class MouseEvent extends UIEvent {
    constructor(type, init) {
      super(type, init);
      assignInit(this, init, MOUSE);
      Object.defineProperty(this, 'x', {get: () => this.clientX});
      Object.defineProperty(this, 'y', {get: () => this.clientY});
    }
    getModifierState(k) { return {Shift: this.shiftKey, Control: this.ctrlKey, Alt: this.altKey, Meta: this.metaKey}[k] || false; }
  }
  class PointerEvent extends MouseEvent {
    constructor(type, init) {
      super(type, init);
      assignInit(this, init, {pointerId: 1, width: 1, height: 1, pressure: 0, pointerType: 'mouse', isPrimary: true});
    }
  }
  class WheelEvent extends MouseEvent {
    constructor(type, init) {
      super(type, init);
      assignInit(this, init, {deltaX: 0, deltaY: 0, deltaZ: 0, deltaMode: 0});
    }
  }
  WheelEvent.DOM_DELTA_PIXEL = 0;
  WheelEvent.DOM_DELTA_LINE = 1;
  WheelEvent.DOM_DELTA_PAGE = 2;
  class KeyboardEvent extends UIEvent {
    constructor(type, init) {
      super(type, init);
      assignInit(this, init, {key: '', code: '', location: 0, repeat: false, isComposing: false,
                              shiftKey: false, ctrlKey: false, altKey: false, metaKey: false});
    }
    getModifierState(k) { return {Shift: this.shiftKey, Control: this.ctrlKey, Alt: this.altKey, Meta: this.metaKey}[k] || false; }
  }
  class FocusEvent extends UIEvent {
    constructor(type, init) {
      super(type, init);
      assignInit(this, init, {relatedTarget: null});
    }
  }
  class InputEvent extends UIEvent {
    constructor(type, init) {
      super(type, init);
      assignInit(this, init, {data: null, inputType: '', isComposing: false});
    }
  }
  class StorageEvent extends Event {
    constructor(type, init) {
      super(type, init);
      assignInit(this, init, {key: null, oldValue: null, newValue: null, url: '', storageArea: null});
    }
  }
  class MessageEvent extends Event {
    constructor(type, init) {
      super(type, init);
      assignInit(this, init, {data: null, origin: '', lastEventId: '', source: null, ports: []});
    }
  }
  class ErrorEvent extends Event {
    constructor(type, init) {
      super(type, init);
      assignInit(this, init, {message: '', filename: '', lineno: 0, colno: 0, error: null});
    }
  }

  // ---- EventTarget ----

  function normalizeOptions(opts) {
    if (typeof opts === 'boolean') return {capture: opts, once: false, passive: false, signal: null};
    opts = opts || {};
    return {capture: !!opts.capture, once: !!opts.once, passive: !!opts.passive, signal: opts.signal || null};
  }

  /** 리스너 등록 시 호스트에 알릴 uid(문서 노드/ document / window). 다른 EventTarget 은 null. */
  function hostUid(target) {
    const f = target && target[R.HOST_UID];
    return typeof f === 'function' ? f.call(target) : null;
  }
  R.HOST_UID = Symbol('hostUid');

  class EventTarget {
    addEventListener(type, callback, options) {
      if (callback == null) return;
      if (typeof callback !== 'function' && (typeof callback !== 'object' || typeof callback.handleEvent !== 'function')) {
        throw new TypeError(i18n.t('better_uiux.script.listener_not_function'));
      }
      const o = normalizeOptions(options);
      if (o.signal && o.signal.aborted) return;
      type = String(type);
      let map = LISTENERS.get(this);
      if (!map) LISTENERS.set(this, map = new Map());
      let list = map.get(type);
      if (!list) map.set(type, list = []);
      for (const l of list) if (l.callback === callback && l.capture === o.capture) return;       // 같은 리스너는 한 번만
      if (list.length >= MAX_LISTENERS) throw new DOMException(i18n.t('better_uiux.script.too_many_listeners', MAX_LISTENERS, type), 'QuotaExceededError');
      const entry = {callback: callback, capture: o.capture, once: o.once, passive: o.passive, removed: false};
      list.push(entry);
      const uid = hostUid(this);
      if (uid != null) D.listen(uid, type, o.passive, 1);
      if (o.signal) {
        const self = this;
        o.signal.addEventListener('abort', function () { self.removeEventListener(type, callback, {capture: o.capture}); }, {once: true});
      }
    }
    removeEventListener(type, callback, options) {
      const o = normalizeOptions(options);
      const map = LISTENERS.get(this), list = map && map.get(String(type));
      if (!list) return;
      for (let i = 0; i < list.length; i++) {
        const l = list[i];
        if (l.callback === callback && l.capture === o.capture) {
          l.removed = true;
          list.splice(i, 1);
          const uid = hostUid(this);
          if (uid != null) D.listen(uid, String(type), l.passive, -1);
          return;
        }
      }
    }
    /** 스크립트가 만든 이벤트를 보낸다(isTrusted = false). @returns 취소되지 않았으면 true */
    dispatchEvent(event) {
      if (!(event instanceof Event)) throw new TypeError("Failed to execute 'dispatchEvent': parameter 1 is not of type 'Event'.");
      const s = st(event);
      if (s.dispatching) throw new DOMException('The event is already being dispatched.', 'InvalidStateError');
      dispatch(event, R.pathOf(this));
      return !s.canceled;
    }
  }

  /** 대상의 전파 경로([대상, 부모, ..., document, window]). 문서 노드가 아니면 [대상]. 30-dom.js 가 바꾼다. */
  R.pathOf = function (t) { return [t]; };

  function invoke(target, ev, phase) {
    const map = LISTENERS.get(target);
    const s = st(ev);
    const list = map && map.get(ev.type);
    const handlerProp = target[R.HANDLER_PROPS] && target[R.HANDLER_PROPS][ev.type];
    if ((!list || !list.length) && !(handlerProp && phase !== Event.CAPTURING_PHASE)) return;
    ev.currentTarget = target;
    ev.eventPhase = phase;
    const snapshot = list ? list.slice() : [];
    for (const l of snapshot) {
      if (s.immediate) break;
      if (l.removed) continue;
      if (phase === Event.CAPTURING_PHASE && !l.capture) continue;
      if (phase === Event.BUBBLING_PHASE && l.capture) continue;
      if (l.once) target.removeEventListener(ev.type, l.callback, {capture: l.capture});
      call(target, ev, s, l.callback, l.passive);
    }
    if (handlerProp && !s.immediate && phase !== Event.CAPTURING_PHASE) call(target, ev, s, handlerProp, false);
  }

  function call(target, ev, s, cb, passive) {
    s.passive = passive;
    try {
      const r = typeof cb === 'function' ? cb.call(target, ev) : cb.handleEvent(ev);
      if (r && typeof r.then === 'function') {
        if (s.promises) s.promises.push(r);
        r.then(null, R.report);
      } else if (r === false && typeof cb === 'function' && cb === (target[R.HANDLER_PROPS] || {})[ev.type]) {
        ev.cancel();                                          // onclick = () => false 는 취소(브라우저와 같다)
      }
    } catch (e) {
      R.report(e);
    } finally {
      s.passive = false;
    }
  }
  R.HANDLER_PROPS = Symbol('handlerProps');

  /** 이벤트를 path 를 따라 전달한다(path[0] = 대상). @returns 리스너가 돌려준 Promise 들 */
  function dispatch(ev, path) {
    const s = st(ev);
    s.dispatching = true;
    s.path = path;
    s.promises = [];
    ev.target = path[0];
    try {
      for (let i = path.length - 1; i > 0 && !s.stop; i--) invoke(path[i], ev, Event.CAPTURING_PHASE);
      if (!s.stop) {
        invoke(path[0], ev, Event.AT_TARGET);
      }
      if (ev.bubbles) for (let i = 1; i < path.length && !s.stop; i++) invoke(path[i], ev, Event.BUBBLING_PHASE);
    } finally {
      s.dispatching = false;
      ev.currentTarget = null;
      ev.eventPhase = Event.NONE;
    }
    return s.promises;
  }
  R.dispatch = dispatch;

  /** 렌더 스레드에서 온(신뢰된) 이벤트를 표시한다. */
  R.trust = function (ev, id) {
    const s = st(ev);
    s.trusted = true;
    s.id = id || 0;
  };
  R.canceled = function (ev) { return st(ev).canceled; };
  R.markCanceled = function (ev) { st(ev).canceled = true; };

  // ---- AbortController ----

  class AbortSignal extends EventTarget {
    constructor() {
      super();
      this._aborted = false;
      this._reason = undefined;
      this.onabort = null;
    }
    get aborted() { return this._aborted; }
    get reason() { return this._reason; }
    throwIfAborted() { if (this._aborted) throw this._reason; }
    static abort(reason) {
      const s = new AbortSignal();
      s._aborted = true;
      s._reason = reason === undefined ? new DOMException('signal is aborted without reason', 'AbortError') : reason;
      return s;
    }
    static timeout(ms) {
      const s = new AbortSignal();
      setTimeout(function () { abortSignal(s, new DOMException('signal timed out', 'TimeoutError')); }, ms);
      return s;
    }
  }
  function abortSignal(s, reason) {
    if (s._aborted) return;
    s._aborted = true;
    s._reason = reason === undefined ? new DOMException('signal is aborted without reason', 'AbortError') : reason;
    const ev = new Event('abort');
    if (typeof s.onabort === 'function') {
      try { s.onabort.call(s, ev); } catch (e) { R.report(e); }
    }
    s.dispatchEvent(ev);
  }
  class AbortController {
    constructor() { this.signal = new AbortSignal(); }
    abort(reason) { abortSignal(this.signal, reason); }
  }

  const G = {Event, CustomEvent, UIEvent, MouseEvent, PointerEvent, WheelEvent, KeyboardEvent, FocusEvent, InputEvent, StorageEvent,
             MessageEvent, ErrorEvent, EventTarget, AbortController, AbortSignal};
  for (const k of Object.keys(G)) Object.defineProperty(globalThis, k, {value: G[k], writable: true, configurable: true});
  R.classes = G;
})();

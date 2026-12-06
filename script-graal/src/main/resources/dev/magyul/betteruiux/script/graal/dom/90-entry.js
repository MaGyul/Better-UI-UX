// 부트스트랩 마지막: 호스트가 부르는 진입점(__entry). 런타임이 이 함수를 잡아 두고 전역에서 지운다.
// 모든 진입점은 다음 타이머까지 남은 ms(없으면 -1)를 돌려준다.
(function () {
  'use strict';
  const R = globalThis.__uiux, D = R.D, C = R.classes;
  const ALIAS = {pointerdown: 'mousedown', pointerup: 'mouseup', pointermove: 'mousemove', pointerover: 'mouseover',
                 pointerout: 'mouseout', pointerenter: 'mouseenter', pointerleave: 'mouseleave'};

  function classFor(type) {
    if (type.startsWith('pointer')) return C.PointerEvent;
    if (type.startsWith('mouse') || type === 'click' || type === 'dblclick' || type === 'contextmenu') return C.MouseEvent;
    if (type === 'wheel') return C.WheelEvent;
    if (type === 'keydown' || type === 'keyup') return C.KeyboardEvent;
    if (type === 'focus' || type === 'blur' || type === 'focusin' || type === 'focusout') return C.FocusEvent;
    if (type === 'input' || type === 'beforeinput') return C.InputEvent;
    return C.Event;
  }

  function hostPath(uids) {
    const path = R.arr(uids).map(R.wrap);
    if (path.length && R.uidOf(path[path.length - 1]) === D.root()) path.push(R.document, R.windowTarget);
    return path;
  }

  function fire(type, id, path, fields) {
    const init = Object.assign({}, fields);
    init.bubbles = fields.bubbles !== false;
    init.cancelable = !!fields.cancelable;
    init.composed = true;
    const Cls = type === 'submit' && fields.detail !== undefined ? C.CustomEvent : classFor(type);   // <form> 의 submit: detail = 입력 값(클릭의 detail 은 횟수라 빼고)
    const ev = new Cls(type, init);
    if (type === 'slotclick') slotMethods(ev, path, fields);
    if (type === 'slotdrag') dragMethods(ev, fields);
    for (const k of Object.keys(fields)) {                  // 그 클래스가 모르는 필드(toggle 의 newState 등)는 읽기 전용 속성으로
      if (!(k in ev)) Object.defineProperty(ev, k, {value: fields[k], enumerable: true});
    }
    R.trust(ev, id);
    return R.dispatch(ev, path);
  }

  /** slotdrag(F12b): e.indices(끈 칸 번호의 진짜 배열), e.carried(문서의 가상 커서), e.setCarried(v). 취소하면 나누지 않는다. */
  function dragMethods(ev, fields) {
    const indices = R.arr(fields.indices).map(function (i) { return i | 0; });
    Object.defineProperty(ev, 'indices', {get: function () { return indices.slice(); }, enumerable: true});
    Object.defineProperty(ev, 'carried', {get: function () { return R.document.slotCursor; }, enumerable: true});
    Object.defineProperty(ev, 'setCarried', {value: function (v) { R.document.slotCursor = v === undefined ? null : v; }});
  }

  /**
   * slotclick(F11e): e.item(누른 칸의 값, setItem 뒤에는 새 값), e.carried(문서의 가상 커서), e.setCarried(v), e.setItem(v).
   * setItem 은 items 바인딩이 가리키는 목록의 그 번호를 바꾼다(document.data 를 다시 넣지 않아도 된다).
   */
  function slotMethods(ev, path, fields) {
    const uid = path.length ? R.uidOf(path[0]) : -1;
    let item = fields.item === undefined ? null : fields.item;
    Object.defineProperty(ev, 'item', {get: function () { return item; }, enumerable: true});
    Object.defineProperty(ev, 'carried', {get: function () { return R.document.slotCursor; }, enumerable: true});
    Object.defineProperty(ev, 'setCarried', {value: function (v) { R.document.slotCursor = v === undefined ? null : v; }});
    Object.defineProperty(ev, 'setItem', {value: function (v) {
      if (uid < 0) return false;
      let json = null;
      if (v != null) {
        json = R.jsonStringify(v);
        if (json === undefined) throw new TypeError('setItem: value is not JSON-serializable');
      }
      const ok = D.slotSetItem(uid, fields.index | 0, json);
      if (ok) item = v == null ? null : R.jsonParse(json);
      return ok;
    }});
  }

  /** 렌더 스레드에서 온 DOM 이벤트. */
  function onEvent(type, id, uids, rawFields) {
    const fields = R.plain(rawFields) || {};
    const path = hostPath(uids);
    if (!path.length) {
      if (id > 0) D.settle(id);
      return;
    }
    let promises = fire(type, id, path, fields);
    const alias = ALIAS[type];
    if (alias) promises = promises.concat(fire(alias, id, path, fields));
    if (id > 0) {
      if (!promises.length) D.settle(id);
      else Promise.allSettled(promises).then(function () { D.settle(id); });
    }
  }

  /** onClick="script:fn" 같은 액션: fn.call(요소, 이벤트). */
  function onInline(fn, uid, rawEvent) {
    const f = globalThis[fn];
    if (typeof f !== 'function') return;
    const el = R.wrap(uid);
    const ev = new C.CustomEvent('action', {bubbles: false, cancelable: false, detail: R.plain(rawEvent)});
    R.trust(ev, 0);
    ev.target = el;
    ev.currentTarget = el;
    const r = f.call(el, ev);
    if (r && typeof r.then === 'function') r.then(null, R.report);
  }

  function onStorage(area, key, oldValue, newValue) {
    const ev = new C.StorageEvent('storage', {
      key: key == null ? null : String(key),
      oldValue: R.decodeStored(oldValue),
      newValue: R.decodeStored(newValue),
      storageArea: R.storageAreas[area]
    });
    R.trust(ev, 0);
    R.dispatch(ev, [R.windowTarget]);
  }

  function onInit() {
    if (typeof globalThis.onInit === 'function') globalThis.onInit();
    const ready = new C.Event('DOMContentLoaded', {bubbles: true});
    R.trust(ready, 0);
    R.dispatch(ready, [R.document, R.windowTarget]);
    const load = new C.Event('load');
    R.trust(load, 0);
    R.dispatch(load, [R.windowTarget]);
  }

  const ENTRIES = {
    init: onInit,
    event: onEvent,
    inline: onInline,
    storage: onStorage,
    timers: function () { R.runTimers(); },
    frame: function (now) { R.runFrame(now); },
    mutations: function () { R.deliverMutations(); },
    tick: function (tick, world) {
      if (typeof globalThis.onTick === 'function') globalThis.onTick(tick, world);
      R.mcvEmit('tick', {type: 'tick', tick: tick, world: world});
    },
    mcvCall: function (fn, rawEvent) {
      const event = R.plain(rawEvent);
      const f = globalThis[fn];
      if (typeof f === 'function') f(event);
      const name = R.MCV_EVENTS[fn];
      if (name && event) R.mcvEmit(name, event);
    },
    /** 내장 모듈(require('uiux:...'))이 보낸 이벤트. */
    apiEvent: function (name, type, payload) { R.apiEmit(String(name), String(type), R.plain(payload)); },
    /** 테스트/도구용: 전역 함수를 이름으로 부른다. */
    call: function (fn) {
      const f = globalThis[fn];
      if (typeof f === 'function') return f.apply(globalThis, Array.prototype.slice.call(arguments, 1).map(R.plain));
      return undefined;
    }
  };

  Object.defineProperty(globalThis, '__entry', {
    value: function (name) {
      const e = ENTRIES[name];
      if (!e) throw new Error('unknown entry ' + name);
      let result;
      try {
        result = e.apply(null, Array.prototype.slice.call(arguments, 1));
      } finally {
        R.scheduleImmediates();
        R.scheduleMutations();
      }
      if (name === 'call') return result === undefined ? null : result;
      return R.nextDelay();
    },
    configurable: true
  });
  delete globalThis.__uiux;
})();

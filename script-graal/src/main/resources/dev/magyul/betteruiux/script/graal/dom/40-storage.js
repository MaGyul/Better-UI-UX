// 부트스트랩 5: 영구 저장소(storage = localStorage, globalStorage, worldStorage)와 MutationObserver.
// 저장소는 JS 원시값을 타입 그대로 담는다(브라우저처럼 문자열로 바꾸지 않는다). 객체·함수·symbol 은 TypeError.
(function () {
  'use strict';
  const R = globalThis.__uiux, D = R.D, arr = R.arr;

  function decode(r) {
    if (r == null) return null;
    const tag = r[0], v = r[1];
    switch (tag) {
      case 'u': return undefined;
      case 'n': return null;
      case 'i': return BigInt(v);
      default: return v;
    }
  }
  R.decodeStored = function (r) { return r == null ? null : decode(R.arr(r)); };

  function put(area, key, value) {
    switch (typeof value) {
      case 'string': return D.storageSet(area, key, 's', 0, value, false);
      case 'number': return D.storageSet(area, key, 'd', value, null, false);
      case 'boolean': return D.storageSet(area, key, 'b', 0, null, value);
      case 'bigint': return D.storageSet(area, key, 'i', 0, value.toString(), false);
      case 'undefined': return D.storageSet(area, key, 'u', 0, null, false);
      default:
        if (value === null) return D.storageSet(area, key, 'n', 0, null, false);
        throw new TypeError(i18n.t('better_uiux.script.storage.not_primitive'));
    }
  }

  const PROTO_KEYS = new Set(['getItem', 'setItem', 'removeItem', 'clear', 'key', 'length', 'has', 'keys', 'bytesUsed', 'bytesLimit',
                              'persistent', 'toString', 'constructor']);

  const AREA = new WeakMap();
  class Storage {
    constructor(area) { AREA.set(this, area); }
    get _area() { return AREA.get(this); }
    /** 값(없으면 null). 실제로 null 이 저장된 것과 구별하려면 has() 를 쓴다. */
    getItem(key) { return decode(D.storageGet(this._area, String(key))); }
    setItem(key, value) { put(this._area, String(key), value); }
    removeItem(key) { D.storageRemove(this._area, String(key)); }
    clear() { D.storageClear(this._area); }
    key(i) { const k = D.storageKey(this._area, Number(i) | 0); return k == null ? null : k; }
    get length() { return D.storageSize(this._area); }
    has(key) { return D.storageHas(this._area, String(key)); }
    keys() { return arr(D.storageKeys(this._area)); }
    /** 지금 크기(실제 .uidat 파일 바이트). */
    get bytesUsed() { return D.storageBytes(this._area); }
    /** 크기 한도(config 의 [scripting.storage]). */
    get bytesLimit() { return D.storageLimit(this._area); }
    /** 디스크에 저장되는지(false 면 이 UI 를 닫으면 사라진다). */
    get persistent() { return D.storagePersistent(this._area); }
    toString() { return '[object Storage]'; }
  }

  function storageProxy(area) {
    const target = new Storage(area);
    return new Proxy(target, {
      get: function (t, p, recv) {
        if (typeof p === 'symbol' || PROTO_KEYS.has(p)) {
          const v = Reflect.get(t, p, t);
          return typeof v === 'function' ? v.bind(t) : v;
        }
        return t.has(p) ? t.getItem(p) : undefined;
      },
      set: function (t, p, v) {
        if (typeof p === 'symbol' || PROTO_KEYS.has(p)) return false;
        t.setItem(p, v);
        return true;
      },
      deleteProperty: function (t, p) {
        if (typeof p !== 'symbol') t.removeItem(p);
        return true;
      },
      has: function (t, p) { return typeof p === 'symbol' || PROTO_KEYS.has(p) ? Reflect.has(t, p) : t.has(p); },
      ownKeys: function (t) { return t.keys(); },
      getOwnPropertyDescriptor: function (t, p) {
        if (typeof p === 'symbol' || !t.has(p)) return undefined;
        return {value: t.getItem(p), writable: true, enumerable: true, configurable: true};
      },
      defineProperty: function (t, p, desc) {
        if ('value' in desc) t.setItem(p, desc.value);
        return true;
      }
    });
  }

  const local = storageProxy(0), global = storageProxy(1), world = storageProxy(2);
  R.storageAreas = [local, global, world];
  /** area 의 저장소 객체. 월드 밖이면 worldStorage 는 null(F12a). */
  R.storageArea = function (area) { return area === 2 ? (D.worldPresent() ? world : null) : R.storageAreas[area]; };
  Object.defineProperty(globalThis, 'storage', {value: local, writable: false, configurable: true});
  Object.defineProperty(globalThis, 'localStorage', {value: local, writable: false, configurable: true});
  Object.defineProperty(globalThis, 'globalStorage', {value: global, writable: false, configurable: true});
  // 월드마다 따로(F12a): 월드 밖에서는 null. 월드를 오가면 window 에 storage 이벤트(key === null)
  Object.defineProperty(globalThis, 'worldStorage', {get: function () { return R.storageArea(2); }, configurable: true});
  Object.defineProperty(globalThis, 'Storage', {value: Storage, writable: true, configurable: true});

  // ---- MutationObserver ----
  // 기록은 Java 쪽(문서)이 모은다: 스크립트가 바꾼 것, 위젯 값, 서버 동기화, Java API 모두. 작업이 끝날 때(마이크로태스크) 넘겨받는다.

  const observers = new Set();
  let scheduled = false;

  class MutationRecord {
    constructor(type, target, attributeName, oldValue, added, removed) {
      this.type = type;
      this.target = target;
      this.attributeName = attributeName;
      this.attributeNamespace = null;
      this.oldValue = oldValue;
      this.addedNodes = added;
      this.removedNodes = removed;
      this.previousSibling = null;
      this.nextSibling = null;
    }
  }

  class MutationObserver {
    constructor(callback) {
      if (typeof callback !== 'function') throw new TypeError("Failed to construct 'MutationObserver': parameter 1 is not of type 'Function'.");
      this._cb = callback;
      this._targets = [];                    // [{node, options}]
      this._queue = [];
    }
    observe(target, options) {
      options = Object.assign({}, options || {});
      if (options.attributeOldValue || options.attributeFilter) options.attributes = options.attributes !== false;
      if (options.characterDataOldValue) options.characterData = options.characterData !== false;
      if (!options.childList && !options.attributes && !options.characterData) {
        throw new TypeError("The options object must set at least one of 'attributes', 'characterData', or 'childList' to true.");
      }
      R.uidOf(target);
      const existing = this._targets.find(function (t) { return t.node === target; });
      if (existing) existing.options = options;
      else this._targets.push({node: target, options: options});
      observers.add(this);
      D.observeMutations(true);
    }
    disconnect() {
      this._targets = [];
      this._queue = [];
      observers.delete(this);
      if (!observers.size) D.observeMutations(false);
    }
    takeRecords() {
      deliverPending(false);
      const q = this._queue;
      this._queue = [];
      return q;
    }
  }

  function interested(obs, rec) {
    for (const t of obs._targets) {
      const o = t.options;
      const node = rec.target;
      const inScope = node === t.node || o.subtree && t.node.contains(node);
      if (!inScope) continue;
      if (rec.type === 'attributes') {
        if (!o.attributes) continue;
        if (o.attributeFilter && o.attributeFilter.indexOf(rec.attributeName) < 0) continue;
        return o.attributeOldValue ? rec : new MutationRecord(rec.type, rec.target, rec.attributeName, null, [], []);
      }
      if (rec.type === 'childList' && o.childList) return rec;
      if (rec.type === 'characterData') {
        if (!o.characterData) continue;
        return o.characterDataOldValue ? rec : new MutationRecord(rec.type, rec.target, null, null, [], []);
      }
    }
    return null;
  }

  /** Java 가 모은 기록을 받아 관찰자별 큐에 넣는다. callback 이면 콜백까지 부른다. */
  function deliverPending(callback) {
    if (!observers.size) {
      D.takeMutations();
      return;
    }
    const raw = arr(D.takeMutations());
    for (const r0 of raw) {
      const r = arr(r0);
      const target = R.wrap(r[1]);
      if (!target) continue;
      const rec = new MutationRecord(r[0], target, r[2] == null ? null : r[2], r[3] == null ? null : r[3],
                                     arr(r[4]).map(R.wrap), arr(r[5]).map(R.wrap));
      for (const obs of observers) {
        const x = interested(obs, rec);
        if (x) obs._queue.push(x);
      }
    }
    if (!callback) return;
    for (const obs of Array.from(observers)) {
      if (!obs._queue.length) continue;
      const q = obs._queue;
      obs._queue = [];
      try { obs._cb.call(obs, q, obs); } catch (e) { R.report(e); }
    }
  }

  /** 작업이 끝날 때마다(진입점 끝) 부른다: 관찰자가 있으면 마이크로태스크로 기록을 넘긴다. */
  R.scheduleMutations = function () {
    if (!observers.size || scheduled) return;
    scheduled = true;
    Promise.resolve().then(function () {
      scheduled = false;
      deliverPending(true);
    });
  };
  R.deliverMutations = function () { deliverPending(true); };

  Object.defineProperty(globalThis, 'MutationObserver', {value: MutationObserver, writable: true, configurable: true});
  Object.defineProperty(globalThis, 'MutationRecord', {value: MutationRecord, writable: true, configurable: true});
})();

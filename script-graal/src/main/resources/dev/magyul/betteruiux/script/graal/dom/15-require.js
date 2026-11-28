// 부트스트랩 1.5: require(). 팩 파일(CommonJS)과 내장 모듈(`uiux:player` 같은 `이름공간:이름`)을 불러온다.
// GraalJS 의 기본 require 는 콜론이 든 이름을 받지 못하고 중첩 모듈마다 따로 있어서, 메인 컨텍스트에서는 이 로더로 바꾼다.
// 파일은 호스트가 읽고 컴파일한다(스크립트가 소스를 넘길 수 없다). 경로 규칙은 예전과 같다: 팩 안만, 상대 경로와 node_modules.
// Worker 안은 기본 require 그대로다(내장 모듈 없음, 50-worker.js 참고).
(function () {
  'use strict';
  const R = globalThis.__uiux, D = R.D;
  const MODULE_NAME = /^[a-z0-9_.-]{1,32}:[a-z0-9_./-]{1,64}$/;
  const EXTS = ['.js', '.cjs', '.uijs', '.json'];
  const INDEX = ['index.js', 'index.cjs', 'index.uijs', 'index.json'];
  const MAX_DEPTH = 64, MAX_LISTENERS = 256;
  const files = new Map();                     // 팩 경로 → module
  const builtins = new Map();                  // 모듈 이름 → module
  const listeners = new Map();                 // 모듈 이름 → {이벤트: [함수]}
  const pending = new Map();                   // '모듈 이름#id' → {resolve, reject} (나중에 끝나는 호출)
  let depth = 0;

  function T(key) {
    try { return i18n.t.apply(null, arguments); } catch (e) { return key; }
  }

  function notFound(spec) {
    const e = new Error("Cannot find module '" + spec + "'");
    e.code = 'MODULE_NOT_FOUND';
    return e;
  }

  /** 'a/b' + '../c' → 'a/c'. 루트 밖으로 나가면 null. */
  function join(dir, spec) {
    const out = dir ? dir.split('/') : [];
    for (const seg of spec.split('/')) {
      if (seg === '' || seg === '.') continue;
      if (seg === '..') {
        if (!out.length) return null;
        out.pop();
        continue;
      }
      out.push(seg);
    }
    return out.join('/');
  }

  function dirname(rel) {
    const i = rel.lastIndexOf('/');
    return i < 0 ? '' : rel.substring(0, i);
  }

  /** 팩 파일 하나: {rel, kind, payload}. 이미 불러온 파일이면 {rel} 만. 없으면 null. */
  function probe(rel) {
    if (rel == null || rel === '') return null;
    if (files.has(rel)) return {rel: rel};
    const r = D.module(rel);
    return r == null ? null : {rel: rel, kind: r[0], payload: r[1]};
  }

  function asFile(base) {
    let hit = probe(base);
    if (hit) return hit;
    for (const ext of EXTS) {
      hit = probe(base + ext);
      if (hit) return hit;
    }
    return null;
  }

  function asIndex(base) {
    for (const f of INDEX) {
      const hit = probe(join(base, f));
      if (hit) return hit;
    }
    return null;
  }

  function asDir(base) {
    const pkgPath = join(base, 'package.json');
    const pkg = pkgPath ? D.module(pkgPath) : null;
    if (pkg != null && pkg[0] === 'json') {
      let main = null;
      try { main = JSON.parse(pkg[1]).main; } catch (e) { /* 잘못된 package.json 은 무시하고 index 를 찾는다 */ }
      if (typeof main === 'string' && main) {
        const m = join(base, main);
        const hit = m == null ? null : asFile(m) || asIndex(m);
        if (hit) return hit;
      }
    }
    return asIndex(base);
  }

  function resolveAt(base) {
    if (base == null) return null;
    return asFile(base) || asDir(base);
  }

  function resolve(spec, dir) {
    if (spec === '.' || spec === '..' || spec.startsWith('./') || spec.startsWith('../')) return resolveAt(join(dir, spec));
    if (spec === '' || spec.startsWith('/') || spec.indexOf('\\') >= 0 || spec.indexOf(':') >= 0) return null;
    let d = dir;                                // node_modules: 문서 폴더에서 팩 루트까지 올라가며 찾는다
    for (;;) {
      const hit = resolveAt(join(d, 'node_modules/' + spec));
      if (hit) return hit;
      if (d === '') return null;
      d = dirname(d);
    }
  }

  function load(hit) {
    const cached = files.get(hit.rel);
    if (cached) return cached.exports;
    if (depth >= MAX_DEPTH) throw new RangeError('require() is nested too deeply (' + MAX_DEPTH + ')');
    const dir = dirname(hit.rel);
    const module = {id: '/' + hit.rel, filename: '/' + hit.rel, path: '/' + dir, loaded: false, exports: {}, children: []};
    files.set(hit.rel, module);                 // 순환 참조는 Node 처럼 덜 만든 exports 를 본다
    depth++;
    try {
      if (hit.kind === 'json') module.exports = JSON.parse(hit.payload);
      else hit.payload.call(module.exports, module.exports, makeRequire(dir), module, module.filename, module.path);
      module.loaded = true;
    } catch (e) {
      files.delete(hit.rel);
      throw e;
    } finally {
      depth--;
    }
    return module.exports;
  }

  // ---- 내장 모듈 이벤트 ----

  function emitter(name) {
    function bucket() {
      let b = listeners.get(name);
      if (!b) listeners.set(name, b = Object.create(null));
      return b;
    }
    function add(type, fn) {
      if (typeof fn !== 'function') throw new TypeError(T('better_uiux.script.listener_not_function'));
      type = String(type).toLowerCase();
      const b = bucket(), l = b[type] || (b[type] = []);
      if (l.indexOf(fn) >= 0) return;
      if (l.length >= MAX_LISTENERS) throw new Error(T('better_uiux.script.too_many_listeners', MAX_LISTENERS, type));
      l.push(fn);
    }
    function remove(type, fn) {
      const b = listeners.get(name), l = b && b[String(type).toLowerCase()];
      if (!l) return;
      for (let i = 0; i < l.length; i++) {
        if (l[i] === fn || l[i].__once === fn) {
          l.splice(i, 1);
          return;
        }
      }
    }
    function removeAll(type) {
      if (type == null) listeners.delete(name);
      else if (listeners.has(name)) delete listeners.get(name)[String(type).toLowerCase()];
    }
    function once(type, fn) {
      if (typeof fn !== 'function') throw new TypeError(T('better_uiux.script.listener_not_function'));
      const wrap = function (e) {
        remove(type, wrap);
        return fn.call(this, e);
      };
      wrap.__once = fn;
      add(type, wrap);
    }
    return {on: add, addEventListener: add, off: remove, removeEventListener: remove, once: once,
            removeAllListeners: removeAll, removeAllEventListeners: removeAll};
  }

  /** 호스트 → 스크립트 이벤트. 리스너의 this 는 모듈의 exports. */
  R.apiEmit = function (name, type, payload) {
    if (type === '$async') {                   // 나중에 끝나는 호출의 결과
      const key = name + '#' + (payload && payload.id), p = pending.get(key);
      if (!p) return;
      pending.delete(key);
      if (payload.ok) p.resolve(payload.value);
      else if (payload.name === 'TypeError') p.reject(new TypeError(String(payload.message)));
      else p.reject(new DOMException(String(payload.message), String(payload.name)));
      return;
    }
    const b = listeners.get(name), l = b && b[String(type).toLowerCase()];
    if (!l || !l.length) return;
    const m = builtins.get(name), self = m ? m.exports : undefined;
    for (const fn of l.slice()) {
      try {
        const r = fn.call(self, payload);
        if (r && typeof r.then === 'function') r.then(null, R.report);
      } catch (e) {
        R.report(e);
      }
    }
  };

  function makeHost(name, fns) {
    const ev = emitter(name);
    return Object.freeze(Object.assign({
      name: name,
      functions: Object.freeze(fns.slice()),
      /** host.call('fn', 인자...) → 결과(보통 JS 값으로 복사됨). */
      call: function (fn) {
        const r = R.plain(D.apiCall(name, String(fn), Array.prototype.slice.call(arguments, 1)));
        if (r && typeof r === 'object' && typeof r.$async === 'number' && Object.keys(r).length === 1) {
          return new Promise(function (resolve, reject) { pending.set(name + '#' + r.$async, {resolve: resolve, reject: reject}); });
        }
        return r;
      },
      /** 모듈이 준 핸들을 푼다. */
      release: function (id) { D.apiRelease(name, id | 0); },
      /** exports 에 붙일 이벤트 메서드 묶음. */
      events: Object.freeze(ev)
    }, ev));
  }

  function autoProxy(host, fns) {
    const out = {};
    for (const fn of fns) {
      out[fn] = function () { return host.call.apply(null, [fn].concat(Array.prototype.slice.call(arguments))); };
    }
    Object.assign(out, host.events);
    return Object.freeze(out);
  }

  function builtin(name) {
    const have = builtins.get(name);
    if (have) return have.exports;
    const r = D.apiRequire(name);               // 없으면 NotFoundError, 막혔으면 SecurityError
    const fns = R.arr(r[0]).map(String), wrapper = r[1];
    const module = {id: name, loaded: false, exports: {}};
    builtins.set(name, module);
    try {
      const host = makeHost(name, fns);
      if (wrapper != null) wrapper.call(module.exports, module.exports, makeRequire(''), module, host);
      else module.exports = autoProxy(host, fns);
      module.loaded = true;
    } catch (e) {
      builtins.delete(name);
      throw e;
    }
    return module.exports;
  }

  /**
   * 전역 require 를 부른 문서 스크립트 파일의 폴더(브라우저 모듈처럼 파일 기준). 호출 스택에서 처음 만나는 파일 스크립트를 쓰므로,
   * 처음 실행할 때뿐 아니라 onInit·이벤트 처리 중에 부른 require 도 그 함수가 적힌 파일을 기준으로 한다. 인라인 스크립트면 null.
   */
  function callerDir() {
    const prev = Error.prepareStackTrace;
    try {
      Error.prepareStackTrace = (e, sites) => sites;
      const sites = new Error().stack;
      if (!Array.isArray(sites)) return null;
      for (const site of sites) {
        const file = site && typeof site.getFileName === 'function' ? site.getFileName() : null;
        if (file == null) continue;
        const dir = D.scriptDir(String(file));
        if (dir != null) return String(dir);
      }
    } catch (e) {
      // 스택을 읽지 못하면 문서 폴더
    } finally {
      Error.prepareStackTrace = prev;
    }
    return null;
  }

  /** dir: 팩 루트 기준 폴더(null = 부른 문서 스크립트 파일의 폴더, 인라인이면 문서 폴더). */
  function makeRequire(dir) {
    function here() {
      if (dir !== null) return dir;
      const fromFile = callerDir();
      return fromFile !== null ? fromFile : String(D.moduleCwd());
    }
    function require(spec) {
      if (typeof spec !== 'string') throw new TypeError('The "id" argument must be of type string. Received ' + typeof spec);
      if (MODULE_NAME.test(spec)) return builtin(spec);
      const hit = resolve(spec, here());
      if (!hit) throw notFound(spec);
      return load(hit);
    }
    require.resolve = function (spec) {
      spec = String(spec);
      if (MODULE_NAME.test(spec)) return spec;
      const hit = resolve(spec, here());
      if (!hit) throw notFound(spec);
      return '/' + hit.rel;
    };
    return require;
  }

  delete globalThis.require;
  Object.defineProperty(globalThis, 'require', {value: makeRequire(null), writable: true, configurable: true, enumerable: false});
  R.MODULE_NAME = MODULE_NAME;
})();

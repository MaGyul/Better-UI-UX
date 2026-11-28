// 부트스트랩 3: 타이머(Node timers 와 같은 모양) + requestAnimationFrame.
// 시각은 문서 시계(D.now)를 쓴다. 호스트는 진입점이 돌려준 "다음 타이머까지 남은 ms" 에 맞춰 timers 진입점을 다시 부른다.
(function () {
  'use strict';
  const R = globalThis.__uiux, D = R.D;
  const MAX_TIMERS = 1024;
  const timers = new Map();                 // id → Timeout
  const immediates = [];                    // [Immediate]
  let nextId = 1, seq = 0;

  function checkCallback(cb, name) {
    if (typeof cb !== 'function') throw new TypeError('The "callback" argument of ' + name + ' must be of type function. Received ' + typeof cb);
  }

  function clampDelay(d) {
    d = Number(d);
    if (!(d >= 1 && d <= 2147483647)) d = 1;              // Node 와 같다: 1 미만/NaN/너무 크면 1ms
    return d;
  }

  class Timeout {
    constructor(cb, delay, args, repeat) {
      this._id = nextId++;
      this._cb = cb;
      this._args = args;
      this._delay = clampDelay(delay);
      this._repeat = repeat;
      this._ref = true;
      this._seq = seq++;
      this._due = D.now() + this._delay;
      this._destroyed = false;
    }
    ref() { this._ref = true; return this; }
    unref() { this._ref = false; return this; }
    hasRef() { return this._ref; }
    /** 같은 지연으로 처음부터 다시 센다. */
    refresh() {
      if (!this._destroyed) {
        this._due = D.now() + this._delay;
        this._seq = seq++;
        timers.set(this._id, this);
      }
      return this;
    }
    close() { clearTimer(this); return this; }
    [Symbol.toPrimitive]() { return this._id; }
    [Symbol.dispose]() { clearTimer(this); }
  }

  class Immediate {
    constructor(cb, args) {
      this._cb = cb;
      this._args = args;
      this._ref = true;
      this._cleared = false;
    }
    ref() { this._ref = true; return this; }
    unref() { this._ref = false; return this; }
    hasRef() { return this._ref; }
    [Symbol.dispose]() { this._cleared = true; }
  }

  function add(t) {
    if (timers.size >= MAX_TIMERS) throw new DOMException('too many timers (max ' + MAX_TIMERS + ')', 'QuotaExceededError');
    timers.set(t._id, t);
    return t;
  }

  function clearTimer(t) {
    if (t == null) return;
    if (typeof t === 'object') {
      if (t instanceof Immediate) {
        t._cleared = true;
        return;
      }
      if (!(t instanceof Timeout)) return;
      t._destroyed = true;
      timers.delete(t._id);
      return;
    }
    const id = Number(t);
    const found = timers.get(id);
    if (found) {
      found._destroyed = true;
      timers.delete(id);
    }
  }

  const api = {
    setTimeout: function setTimeout(cb, delay, ...args) {
      checkCallback(cb, 'setTimeout');
      return add(new Timeout(cb, delay, args, false));
    },
    setInterval: function setInterval(cb, delay, ...args) {
      checkCallback(cb, 'setInterval');
      return add(new Timeout(cb, delay, args, true));
    },
    setImmediate: function setImmediate(cb, ...args) {
      checkCallback(cb, 'setImmediate');
      if (immediates.length >= MAX_TIMERS) throw new DOMException('too many immediates', 'QuotaExceededError');
      const im = new Immediate(cb, args);
      immediates.push(im);
      return im;
    },
    clearTimeout: clearTimer,
    clearInterval: clearTimer,
    clearImmediate: function clearImmediate(im) { if (im instanceof Immediate) im._cleared = true; }
  };
  for (const k of Object.keys(api)) Object.defineProperty(globalThis, k, {value: api[k], writable: true, configurable: true});

  function run(cb, self, args) {
    try {
      cb.apply(self, args);
    } catch (e) {
      R.report(e);
    }
  }

  /** 기한이 된 타이머를 순서대로(기한, 등록 순) 실행하고, 이어서 setImmediate 를 실행한다. */
  R.runTimers = function () {
    const now = D.now();
    const due = [];
    for (const t of timers.values()) if (t._due <= now) due.push(t);
    due.sort(function (a, b) { return a._due - b._due || a._seq - b._seq; });
    for (const t of due) {
      if (t._destroyed || timers.get(t._id) !== t || t._due > now) continue;
      if (t._repeat) {
        t._due = Math.max(now, t._due) + t._delay;
        t._seq = seq++;
      } else {
        timers.delete(t._id);
        t._destroyed = true;
      }
      run(t._cb, t, t._args);
    }
    R.runImmediates();
  };

  let immediatesScheduled = false;
  /** setImmediate 는 지금 작업의 마이크로태스크가 끝난 뒤에 돈다(Node 와 같다). */
  R.scheduleImmediates = function () {
    if (!immediates.length || immediatesScheduled) return;
    immediatesScheduled = true;
    Promise.resolve().then(function () {
      immediatesScheduled = false;
      R.runImmediates();
    });
  };

  R.runImmediates = function () {
    const batch = immediates.splice(0, immediates.length);
    for (const im of batch) if (!im._cleared) run(im._cb, im, im._args);
  };

  // ---- requestAnimationFrame ----
  const frames = new Map();
  let frameId = 1;
  Object.defineProperty(globalThis, 'requestAnimationFrame', {
    value: function requestAnimationFrame(cb) {
      checkCallback(cb, 'requestAnimationFrame');
      if (frames.size >= MAX_TIMERS) throw new DOMException('too many animation frames', 'QuotaExceededError');
      const id = frameId++;
      frames.set(id, cb);
      if (frames.size === 1) D.requestFrame(true);
      return id;
    }, writable: true, configurable: true
  });
  Object.defineProperty(globalThis, 'cancelAnimationFrame', {
    value: function cancelAnimationFrame(id) {
      frames.delete(Number(id));
      if (frames.size === 0) D.requestFrame(false);
    }, writable: true, configurable: true
  });
  /** await nextFrame(): 다음 프레임(그린 뒤)까지 기다린다. 값은 그 프레임 시각. */
  Object.defineProperty(globalThis, 'nextFrame', {
    value: function nextFrame() { return new Promise(function (resolve) { requestAnimationFrame(resolve); }); },
    writable: true, configurable: true
  });

  R.runFrame = function (now) {
    const batch = Array.from(frames.entries());
    frames.clear();
    for (const [, cb] of batch) run(cb, globalThis, [now]);
    if (frames.size === 0) D.requestFrame(false);
  };

  /** 다음 타이머까지 남은 ms(없으면 -1). 워커가 있으면 메시지를 가져오려고 짧게 깨운다. */
  R.nextDelay = function () {
    if (immediates.length) return 0;
    let min = Infinity;
    for (const t of timers.values()) if (t._due < min) min = t._due;
    let delay = min === Infinity ? -1 : Math.max(0, min - D.now());
    if (R.workerPollDelay) {
      const w = R.workerPollDelay();
      if (w >= 0 && (delay < 0 || w < delay)) delay = w;
    }
    return delay;
  };
})();

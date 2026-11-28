// 부트스트랩 6: mc-viewer(mcv). 가상 월드를 만들고 조작한다(Java 쪽 McvHost 를 다리로 직접 부른다).
(function () {
  var R = globalThis.__uiux;
  var D = R.D;
  // mcv 요청 하나: 다리를 직접 부른다(JSON 없음). 실패하면 보통 Error 로 던진다.
  function H(req) {
    try {
      return D.mcv(req);
    } catch (e) {
      throw new Error(e && e.message !== undefined ? e.message : String(e));
    }
  }
  // 이 머리말이 던지는 오류 문구의 번역
  function T(key) {
    try { return i18n.t.apply(null, arguments); } catch (e) { return key; }
  }
  function viewerArg(sel) { return sel == null ? null : String(sel); }
  function camera(w, sel) {
    function c(op) { return function () { return H({cmd: 'camera', world: w, viewer: viewerArg(sel), op: op, args: Array.prototype.slice.call(arguments)}); }; }
    return Object.freeze({
      setYaw: c('setYaw'), setPitch: c('setPitch'), setPosition: c('setPosition'), setZoom: c('setZoom'),
      setFov: c('setFov'), setProjection: c('setProjection'), setControls: c('setControls'), setWheelZoom: c('setWheelZoom'),
      setSun: c('setSun'), setFillLight: c('setFillLight'), clearSun: c('clearSun'), get: c('get')
    });
  }
  // ---- 이벤트 리스너(브라우저의 EventTarget 처럼): mcv, 월드, 엔티티가 각각 on/off 를 가진다 ----
  var listeners = {};                                  // 범위('mcv', 'w:1', 'e:1:3') → {이벤트 이름: [함수]}
  var MAX_LISTENERS = 256;
  function emitter(scope) {
    function add(type, fn) {
      if (typeof fn !== 'function') throw new TypeError(T('better_uiux.script.listener_not_function'));
      type = String(type).toLowerCase();
      var s = listeners[scope] || (listeners[scope] = {});
      var l = s[type] || (s[type] = []);
      for (var i = 0; i < l.length; i++) if (l[i] === fn) return;         // 같은 함수는 한 번만(브라우저와 같다)
      if (l.length >= MAX_LISTENERS) throw new Error(T('better_uiux.script.too_many_listeners', MAX_LISTENERS, type));
      l.push(fn);
    }
    function remove(type, fn) {
      var s = listeners[scope], l = s && s[String(type).toLowerCase()];
      if (!l) return;
      for (var i = 0; i < l.length; i++) if (l[i] === fn || l[i].__once === fn) { l.splice(i, 1); return; }
    }
    function removeAll(type) {
      if (type == null) delete listeners[scope];
      else if (listeners[scope]) delete listeners[scope][String(type).toLowerCase()];
    }
    function once(type, fn) {
      if (typeof fn !== 'function') throw new TypeError(T('better_uiux.script.listener_not_function'));
      var wrap = function (e) { remove(type, wrap); return fn.call(this, e); };
      wrap.__once = fn;
      add(type, wrap);
    }
    return {addEventListener: add, on: add, removeEventListener: remove, off: remove,
            removeAllEventListener: removeAll, removeAllEventListeners: removeAll, once: once};
  }
  var flow = null;                                     // 지금 전달 중인 이벤트의 상태(전파 중단, 첫 오류)
  function fire(scope, type, e, target) {
    var s = listeners[scope], l = s && s[type];
    if (!l || !l.length) return;
    l = l.slice();                                     // 리스너가 자신을 지워도 이번 전달은 끝까지 간다
    e.currentTarget = target;
    for (var i = 0; i < l.length && !flow.immediate; i++) {
      try { l[i].call(target, e); } catch (err) { if (!flow.error) flow.error = err; }
    }
  }
  var worldObjects = {}, hoveredEntity = {};
  function worldObject(w) { return worldObjects[w] || (worldObjects[w] = world(w)); }
  /**
   * 이벤트 하나를 전달한다: 맞은 엔티티(있으면) → 그 월드 → mcv 순서(버블링). e.stopPropagation() 으로 바깥 전달을 멈춘다.
   * 엔티티에는 DOM 요소처럼 짧은 이름으로 간다(entityclick → click).
   */
  function emit(type, e) {
    var saved = flow;
    flow = {stopped: false, immediate: false, error: null};
    var state = flow;
    try {
      if (e.type == null) e.type = type;
      e.stopPropagation = function () { state.stopped = true; };
      e.stopImmediatePropagation = function () { state.stopped = true; state.immediate = true; };
      var w = e.world, wobj = typeof w === 'number' && w > 0 ? worldObject(w) : null;
      var id = null;
      if (type === 'entityclick') id = e.entity;
      else if (type !== 'pointerenter' && type !== 'pointerleave' && type !== 'entityhover' && e.hit && e.hit.kind === 'entity') id = e.hit.entity;
      var target = wobj && id != null ? entity(w, id) : wobj;
      e.target = target;
      if (wobj && type === 'entityhover') {              // 엔티티에는 들어옴/나감으로 알린다
        var key = w + ':' + e.viewer, before = hoveredEntity[key], now = e.entity == null ? null : e.entity;
        hoveredEntity[key] = now;
        if (before != null && before !== now) { e.type = 'pointerleave'; fire('e:' + w + ':' + before, 'pointerleave', e, entity(w, before)); }
        if (now != null && before !== now) { e.type = 'pointerenter'; fire('e:' + w + ':' + now, 'pointerenter', e, target = entity(w, now)); }
        e.type = type;
        e.target = now != null ? entity(w, now) : wobj;
      } else if (wobj && id != null) {
        fire('e:' + w + ':' + id, type === 'entityclick' ? 'click' : type, e, target);
      }
      if (wobj && !state.stopped) fire('w:' + w, type, e, wobj);
      if (!state.stopped) fire('mcv', type, e, globalThis.mcv);
      if (state.error) throw state.error;
    } finally {
      flow = saved;
    }
  }
  // 위젯이 부르는 예전 전역 함수 이름 → 이벤트 이름
  var EVENT_NAMES = {onPointerDown: 'pointerdown', onPointerMove: 'pointermove', onPointerUp: 'pointerup', onPointerEnter: 'pointerenter',
                     onPointerLeave: 'pointerleave', onWheel: 'wheel', onBlockClick: 'blockclick', onBlockHover: 'blockhover',
                     onEntityClick: 'entityclick', onEntityHover: 'entityhover'};
  var entityTypes = {};                                // 'w:id' → 종류(스크립트가 소환할 때 기록한다)
  function targetId(other) { return other == null ? null : (typeof other === 'number' ? other : other.id); }
  function entity(w, id) {
    function call(method, args) { return H({cmd: 'entityCall', world: w, entity: id, method: method, args: args}); }
    function get(n) { return H({cmd: 'entityGet', world: w, entity: id, name: n}); }
    var events = emitter('e:' + w + ':' + id);
    // 엔티티에서 바로 쓰는 메서드. 이름이 여기 없으면 필드(customName 등)로 읽고 쓴다.
    var methods = {
      setPosition: function (x, y, z) { return call('setPosition', [x, y, z]); },
      setRotation: function (yaw, pitch) { return call('setRotation', [yaw, pitch]); },
      moveTo: function (x, y, z, ticks) { return call('moveTo', [x, y, z, ticks == null ? 0 : ticks]); },
      walkTo: function (x, y, z, blocksPerSecond) { return call('walkTo', [x, y, z, blocksPerSecond == null ? 2 : blocksPerSecond]); },
      setVelocity: function (x, y, z) { return call('setVelocity', [x, y, z]); },
      pathTo: function (x, y, z, blocksPerSecond) { return call('pathTo', blocksPerSecond == null ? [x, y, z] : [x, y, z, blocksPerSecond]); },
      follow: function (other, blocksPerSecond, distance) { return call('follow', [targetId(other), blocksPerSecond == null ? null : blocksPerSecond, distance == null ? null : distance]); },
      avoid: function (other, distance, blocksPerSecond) { return call('avoid', [targetId(other), blocksPerSecond == null ? null : blocksPerSecond, distance == null ? null : distance]); },
      hurt: function (from, damage) { return call('hurt', [from == null ? null : targetId(from), damage == null ? null : damage]); },
      swing: function (hand) { return call('swing', [hand == null ? 'main' : String(hand)]); },
      addItem: function (item, count) { return call('addItem', [String(item), count == null ? 1 : count]); },
      getItems: function () { return call('getItems', []); },
      ride: function (vehicle) { return call('ride', [vehicle == null ? null : targetId(vehicle)]); },
      dismount: function () { return call('ride', [null]); },
      attack: function (other, blocksPerSecond, reach) { return call('attack', [targetId(other), blocksPerSecond == null ? null : blocksPerSecond, reach == null ? null : reach]); },
      tempt: function (other, item, blocksPerSecond, distance) {
        return call('tempt', [targetId(other), String(item), blocksPerSecond == null ? null : blocksPerSecond, distance == null ? null : distance]);
      },
      breed: function (other) {                               // 같은 종류의 상대와 새끼를 낳는다(새끼 엔티티를 돌려준다)
        var baby = call('breed', [targetId(other)]);
        entityTypes[w + ':' + baby] = entityTypes[w + ':' + id];
        return entity(w, baby);
      },
      stop: function () { return call('stop', []); },
      jump: function () { return call('jump', []); },
      lookAt: function (x, y, z) { return call('lookAt', [x, y, z]); },
      remove: function () { delete listeners['e:' + w + ':' + id]; delete entityTypes[w + ':' + id]; return call('remove', []); },
      mergeNbt: function (snbt) { return call('mergeNbt', [String(snbt)]); },
      getNbt: function () { return call('getNbt', []); },
      toString: function () { return 'Entity#' + id; },
      addEventListener: events.addEventListener, on: events.on, removeEventListener: events.removeEventListener, off: events.off,
      removeAllEventListener: events.removeAllEventListener, removeAllEventListeners: events.removeAllEventListeners, once: events.once,
      toJSON: function () { return {id: id}; }
    };
    if (entityTypes[w + ':' + id] === 'minecraft:mannequin') {      // 마네킹(플레이어 모양)에만 보이는 함수들
      var mq = function (op) { return function () { return call('mannequin', [op].concat(Array.prototype.slice.call(arguments))); }; };
      ['setSkin', 'setPose', 'setMainHand', 'setHiddenLayers', 'setDescription', 'setEquipment', 'setArmPose', 'setSitting', 'setCrouching',
       'setSwimAmount', 'setUsingItem', 'setWalkCycle', 'setHeadRotation', 'swing', 'setSwing', 'setLimb', 'clearLimbs'].forEach(function (n) { methods[n] = mq(n); });
      methods.getMannequin = mq('get');
    }
    return new Proxy(Object.create(null), {
      get: function (_, n) {
        if (typeof n !== 'string') return undefined;
        if (n === 'id') return id;
        if (Object.prototype.hasOwnProperty.call(methods, n)) return methods[n];
        return get(n);
      },
      set: function (_, n, v) {
        n = String(n);
        if (n === 'x' || n === 'y' || n === 'z') {            // entity.x = 3 처럼 한 축만 바꿔도 된다
          var pos = {x: get('x'), y: get('y'), z: get('z')};
          pos[n] = v;
          call('setPosition', [pos.x, pos.y, pos.z]);
        } else if (n === 'yaw' || n === 'pitch') {
          var rot = {yaw: get('yaw'), pitch: get('pitch')};
          rot[n] = v;
          call('setRotation', [rot.yaw, rot.pitch]);
        } else {
          H({cmd: 'entitySet', world: w, entity: id, name: n, value: v});
        }
        return true;
      }
    });
  }
  function world(w) {
    var events = emitter('w:' + w);
    return Object.freeze({
      id: w,
      addEventListener: events.addEventListener, on: events.on, removeEventListener: events.removeEventListener, off: events.off,
      removeAllEventListener: events.removeAllEventListener, removeAllEventListeners: events.removeAllEventListeners, once: events.once,
      size: function () { return H({cmd: 'size', world: w}); },
      setBlock: function (x, y, z, block, nbt) {
        H({cmd: 'setBlock', world: w, x: x, y: y, z: z, block: String(block), nbt: nbt == null ? null : String(nbt)});
      },
      blockEvent: function (x, y, z, id, param) { H({cmd: 'blockEvent', world: w, x: x, y: y, z: z, id: id, param: param == null ? 0 : param}); },
      setOpen: function (x, y, z, open) { H({cmd: 'blockEvent', world: w, x: x, y: y, z: z, id: 1, param: open === false ? 0 : 1}); },
      ringBell: function (x, y, z, dir) {                      // 종을 울린다: dir = 맞은 쪽(down up north south west east, 기본 north)
        var d = {down: 0, up: 1, north: 2, south: 3, west: 4, east: 5}[dir == null ? 'north' : String(dir)];
        if (d === undefined) throw new Error(T('better_uiux.script.bell_direction', 'down up north south west east', dir));
        H({cmd: 'blockEvent', world: w, x: x, y: y, z: z, id: 1, param: d});
      },
      setSun: function (x, y, z) { H({cmd: 'setSun', world: w, x: x, y: y, z: z}); },
      setSunAngle: function (azimuth, elevation) { H({cmd: 'setSunAngle', world: w, azimuth: azimuth, elevation: elevation}); },
      setFillLight: function (x, y, z) { H({cmd: 'setFillLight', world: w, x: x == null ? null : x, y: y, z: z}); },
      clearSun: function () { H({cmd: 'clearSun', world: w}); },
      getSun: function () { return H({cmd: 'getSun', world: w}); },
      shoot: function (type, x, y, z, dx, dz, speed, shooter) {
        var t = String(type).trim().toLowerCase(), dy = null;
        if (Array.isArray(dx)) {                              // 방향을 [dx, dy, dz] 로 줄 수도 있다: shoot(type, x, y, z, [0, 1, 0], speed, shooter)
          shooter = speed; speed = dz; dy = dx[1]; dz = dx[2]; dx = dx[0];
        }
        var p = H({cmd: 'shoot', world: w, type: t, x: x, y: y, z: z, dx: dx, dy: dy, dz: dz, speed: speed == null ? null : speed,
                   shooter: shooter == null ? null : targetId(shooter)});
        entityTypes[w + ':' + p] = t.indexOf(':') < 0 ? 'minecraft:' + t : t;
        return entity(w, p);
      },
      shootArrow: function (x, y, z, dx, dz, speed) {
        var a = H({cmd: 'shootArrow', world: w, x: x, y: y, z: z, dx: dx, dz: dz, speed: speed == null ? null : speed});
        entityTypes[w + ':' + a] = 'minecraft:arrow';
        return entity(w, a);
      },
      dropItem: function (x, y, z, id, count) {
        var e = H({cmd: 'dropItem', world: w, x: x, y: y, z: z, id: String(id), count: count == null ? 1 : count});
        entityTypes[w + ':' + e] = 'minecraft:item';
        return entity(w, e);
      },
      explode: function (x, y, z, power) { H({cmd: 'explode', world: w, x: x, y: y, z: z, power: power == null ? 4 : power}); },
      setShadows: function (on) { H({cmd: 'setShadows', world: w, on: on !== false}); },
      setItems: function (x, y, z, items) { H({cmd: 'setItems', world: w, x: x, y: y, z: z, items: items}); },
      getItems: function (x, y, z) { return H({cmd: 'getItems', world: w, x: x, y: y, z: z}); },
      addItem: function (x, y, z, id, count) { return H({cmd: 'addItem', world: w, x: x, y: y, z: z, id: String(id), count: count == null ? 1 : count}); },
      setRedstone: function (on) { H({cmd: 'setRedstone', world: w, on: on !== false}); },
      setBlockTicks: function (on) { H({cmd: 'setBlockTicks', world: w, on: on !== false}); },
      setRandomTickSpeed: function (speed) { H({cmd: 'setRandomTickSpeed', world: w, speed: speed}); },
      setSimulationSeed: function (seed) { H({cmd: 'setSimulationSeed', world: w, seed: seed}); },
      getPower: function (x, y, z) { return H({cmd: 'getPower', world: w, x: x, y: y, z: z}); },
      interact: function (x, y, z) { return H({cmd: 'interact', world: w, x: x, y: y, z: z}); },
      setFluidFlow: function (on) { H({cmd: 'setFluidFlow', world: w, on: on !== false}); },
      setMuted: function (muted) { H({cmd: 'setMuted', world: w, muted: muted !== false}); },
      setBiome: function (biome) { H({cmd: 'setBiome', world: w, biome: biome == null ? null : String(biome)}); },
      fillBiome: function (x1, y1, z1, x2, y2, z2, biome) { H({cmd: 'fillBiome', world: w, x1: x1, y1: y1, z1: z1, x2: x2, y2: y2, z2: z2, biome: String(biome)}); },
      getBiome: function (x, y, z) { return H({cmd: 'getBiome', world: w, x: x, y: y, z: z}); },
      getBlock: function (x, y, z) { return H({cmd: 'getBlock', world: w, x: x, y: y, z: z}); },
      fill: function (x1, y1, z1, x2, y2, z2, block, nbt) {
        return H({cmd: 'fill', world: w, x1: x1, y1: y1, z1: z1, x2: x2, y2: y2, z2: z2, block: String(block), nbt: nbt == null ? null : String(nbt)});
      },
      setBlocks: function (list) { return H({cmd: 'setBlocks', world: w, blocks: list}); },
      loadStructure: function (name, x, y, z) { return H({cmd: 'loadStructure', world: w, name: String(name), x: x || 0, y: y || 0, z: z || 0}); },
      spawnEntity: function (x, y, z, type, nbt) {
        var id = H({cmd: 'spawnEntity', world: w, x: x, y: y, z: z, type: String(type), nbt: nbt == null ? null : String(nbt)});
        var t = String(type).trim().toLowerCase();
        entityTypes[w + ':' + id] = t.indexOf(':') < 0 ? 'minecraft:' + t : t;      // 종류에 따라 전용 함수가 붙는다(마네킹)
        return entity(w, id);
      },
      attach: function (sel) { H({cmd: 'attach', world: w, viewer: String(sel)}); },
      detach: function (sel) { H({cmd: 'detach', world: w, viewer: String(sel)}); },
      getCamera: function (sel) { return camera(w, sel); },
      project: function (x, y, z, sel) { return H({cmd: 'project', world: w, viewer: viewerArg(sel), x: x, y: y, z: z}); },
      raycast: function (sx, sy, sel) { return H({cmd: 'raycast', world: w, viewer: viewerArg(sel), x: sx, y: sy}); },
      pick: function (sx, sy, planeY, sel) { return H({cmd: 'pick', world: w, viewer: viewerArg(sel), x: sx, y: sy, planeY: planeY == null ? 0 : planeY}); },
      ray: function (sx, sy, sel) { return H({cmd: 'ray', world: w, viewer: viewerArg(sel), x: sx, y: sy}); },
      setViewArea: function (x1, y1, z1, x2, y2, z2) { H({cmd: 'setViewArea', world: w, x1: x1, y1: y1, z1: z1, x2: x2, y2: y2, z2: z2}); },
      clearViewArea: function () { H({cmd: 'clearViewArea', world: w}); },
      setTickRate: function (rate) { H({cmd: 'setTickRate', world: w, rate: rate}); }
    });
  }
  var mcvEvents = emitter('mcv');
  globalThis.mcv = Object.freeze({
    addEventListener: mcvEvents.addEventListener, on: mcvEvents.on, removeEventListener: mcvEvents.removeEventListener, off: mcvEvents.off,
    removeAllEventListener: mcvEvents.removeAllEventListener, removeAllEventListeners: mcvEvents.removeAllEventListeners, once: mcvEvents.once,
    createWorld: function (x, y, z, sel) {
      var created = worldObject(H({cmd: 'createWorld', x: x, y: y, z: z}));
      if (sel != null) created.attach(sel);                    // createWorld(x, y, z, '#view') = 만들고 바로 연결
      return created;
    }
  });
  R.mcvEmit = emit;
  R.MCV_EVENTS = EVENT_NAMES;
})();

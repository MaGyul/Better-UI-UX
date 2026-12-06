// 부트스트랩 4: 문서 DOM(Node / Element / Text / Document / window). 실제 문서는 Java 쪽에 있고, 여기 객체는 uid 로 그것을 가리키는 얇은 껍데기다.
// 읽기와 쓰기는 모두 즉시(동기) 반영된다. 같은 노드는 언제나 같은 객체(===)다.
(function () {
  'use strict';
  const R = globalThis.__uiux, D = R.D, arr = R.arr;
  const UID = Symbol('uid');
  const wrappers = new Map();               // uid → Element / Text
  const EVENT_PROPS = ['click', 'dblclick', 'contextmenu', 'mousedown', 'mouseup', 'mousemove', 'mouseover', 'mouseout', 'mouseenter',
    'mouseleave', 'pointerdown', 'pointerup', 'pointermove', 'pointerover', 'pointerout', 'pointerenter', 'pointerleave', 'wheel',
    'keydown', 'keyup', 'beforeinput', 'focus', 'blur', 'focusin', 'focusout', 'input', 'change', 'submit', 'load', 'storage', 'message', 'error',
    'play', 'pause', 'ended', 'timeupdate', 'loadedmetadata', 'canplay', 'seeked', 'volumechange', 'ratechange'];

  function uidOf(n) {
    if (n == null || n[UID] === undefined) throw new TypeError("parameter is not of type 'Node'.");
    return n[UID];
  }

  function wrap(uid) {
    if (!uid) return null;
    let w = wrappers.get(uid);
    if (!w) {
      let type = 1;
      try { type = D.nodeType(uid); } catch (e) { /* 핸들이 이미 버려졌다: 요소로 둔다 */ }
      w = Object.create(type === 3 ? Text.prototype : Element.prototype);
      Object.defineProperty(w, UID, {value: uid});
      wrappers.set(uid, w);
    }
    return w;
  }
  R.wrap = wrap;
  R.uidOf = uidOf;

  function kebab(name) {
    name = String(name);
    if (name.startsWith('--')) return name;
    if (name === 'cssFloat') return 'float';
    return name.replace(/[A-Z]/g, function (c) { return '-' + c.toLowerCase(); });
  }

  // ---- 컬렉션 ----

  /** 정적 목록(querySelectorAll, childNodes 사본). */
  class NodeList {
    constructor(items) {
      Object.defineProperty(this, '_items', {value: items});
      for (let i = 0; i < items.length; i++) Object.defineProperty(this, i, {value: items[i], enumerable: true});
    }
    get length() { return this._items.length; }
    item(i) { return this._items[i] === undefined ? null : this._items[i]; }
    forEach(cb, self) { this._items.forEach(function (v, i) { cb.call(self, v, i, this); }, this); }
    entries() { return this._items.entries(); }
    keys() { return this._items.keys(); }
    values() { return this._items.values(); }
    [Symbol.iterator]() { return this._items[Symbol.iterator](); }
  }

  /** 볼 때마다 다시 질의하는 목록(children, childNodes, getElementsByClassName). */
  function liveCollection(query, proto) {
    const target = Object.create(proto || HTMLCollection.prototype);
    return new Proxy(target, {
      get: function (t, p) {
        if (p === 'length') return query().length;
        if (p === '_items') return query();
        if (typeof p === 'string' && /^\d+$/.test(p)) {
          const items = query();
          return items[Number(p)];
        }
        if (p === Symbol.iterator) return function () { return query()[Symbol.iterator](); };
        if (p === 'item') return function (i) { const it = query()[i]; return it === undefined ? null : it; };
        if (p === 'namedItem') return function (name) {
          return query().find(function (e) { return e.id === name || e.getAttribute('name') === name; }) || null;
        };
        return Reflect.get(t, p);
      },
      has: function (t, p) {
        if (typeof p === 'string' && /^\d+$/.test(p)) return Number(p) < query().length;
        return Reflect.has(t, p);
      },
      ownKeys: function () { return query().map(function (_, i) { return String(i); }); },
      getOwnPropertyDescriptor: function (t, p) {
        if (typeof p === 'string' && /^\d+$/.test(p)) {
          const v = query()[Number(p)];
          return v === undefined ? undefined : {value: v, enumerable: true, configurable: true, writable: false};
        }
        return undefined;
      }
    });
  }
  class HTMLCollection {}

  /** class 속성의 토큰 목록. */
  class DOMTokenList {
    constructor(el) { Object.defineProperty(this, '_el', {value: el}); }
    _list() {
      const v = this._el.getAttribute('class');
      return v ? v.trim().split(/\s+/).filter(Boolean) : [];
    }
    _write(list) { this._el.setAttribute('class', list.join(' ')); if (!list.length) this._el.removeAttribute('class'); }
    static _check(t) {
      t = String(t);
      if (t === '') throw new DOMException('The token provided must not be empty.', 'SyntaxError');
      if (/\s/.test(t)) throw new DOMException("The token provided ('" + t + "') contains HTML space characters.", 'InvalidCharacterError');
      return t;
    }
    get length() { return this._list().length; }
    get value() { return this._el.getAttribute('class') || ''; }
    set value(v) { this._el.setAttribute('class', String(v)); }
    item(i) { const l = this._list(); return i < l.length ? l[i] : null; }
    contains(t) { return this._list().indexOf(String(t)) >= 0; }
    add(...tokens) {
      const l = this._list();
      let changed = false;
      for (const t of tokens.map(DOMTokenList._check)) if (l.indexOf(t) < 0) { l.push(t); changed = true; }
      if (changed) this._write(l);
    }
    remove(...tokens) {
      tokens = tokens.map(DOMTokenList._check);
      const l = this._list(), next = l.filter(function (t) { return tokens.indexOf(t) < 0; });
      if (next.length !== l.length) this._write(next);
    }
    toggle(t, force) {
      t = DOMTokenList._check(t);
      const has = this.contains(t);
      const on = force === undefined ? !has : !!force;
      if (on && !has) this.add(t);
      if (!on && has) this.remove(t);
      return on;
    }
    replace(a, b) {
      a = DOMTokenList._check(a);
      b = DOMTokenList._check(b);
      const l = this._list(), i = l.indexOf(a);
      if (i < 0) return false;
      l[i] = b;
      this._write(l.filter(function (t, k) { return l.indexOf(t) === k; }));
      return true;
    }
    supports() { return true; }
    forEach(cb, self) { this._list().forEach(function (v, i) { cb.call(self, v, i, this); }, this); }
    entries() { return this._list().entries(); }
    keys() { return this._list().keys(); }
    values() { return this._list().values(); }
    toString() { return this.value; }
    [Symbol.iterator]() { return this._list()[Symbol.iterator](); }
  }

  /** 인라인 스타일(style 속성) 파싱: [[이름, 값], ...]. */
  function parseStyle(text) {
    const out = [];
    if (!text) return out;
    for (const part of String(text).split(';')) {
      const i = part.indexOf(':');
      if (i < 0) continue;
      const name = part.slice(0, i).trim(), value = part.slice(i + 1).trim();
      if (name) out.push([name.startsWith('--') ? name : name.toLowerCase(), value]);
    }
    return out;
  }

  const STYLE_METHODS = {
    setProperty: function (el) {
      return function (name, value, priority) {
        const v = value == null || value === '' ? null : String(value) + (priority === 'important' ? ' !important' : '');
        D.setStyle(uidOf(el), kebab(name), v);
      };
    },
    removeProperty: function (el) {
      return function (name) {
        const n = kebab(name);
        const found = parseStyle(el.getAttribute('style')).find(function (p) { return p[0] === n; });
        D.setStyle(uidOf(el), n, null);
        return found ? found[1] : '';
      };
    },
    getPropertyValue: function (el) {
      return function (name) {
        const n = kebab(name);
        const found = parseStyle(el.getAttribute('style')).find(function (p) { return p[0] === n; });
        return found ? found[1].replace(/\s*!important$/, '') : '';
      };
    },
    getPropertyPriority: function (el) {
      return function (name) {
        const n = kebab(name);
        const found = parseStyle(el.getAttribute('style')).find(function (p) { return p[0] === n; });
        return found && /!important$/.test(found[1]) ? 'important' : '';
      };
    },
    item: function (el) { return function (i) { const l = parseStyle(el.getAttribute('style')); return i < l.length ? l[i][0] : ''; }; }
  };

  function styleProxy(el) {
    return new Proxy(Object.create(null), {
      get: function (t, p) {
        if (typeof p !== 'string') return undefined;
        if (STYLE_METHODS[p]) return STYLE_METHODS[p](el);
        if (p === 'cssText') return el.getAttribute('style') || '';
        if (p === 'length') return parseStyle(el.getAttribute('style')).length;
        if (/^\d+$/.test(p)) return STYLE_METHODS.item(el)(Number(p));
        return STYLE_METHODS.getPropertyValue(el)(p);
      },
      set: function (t, p, v) {
        if (typeof p !== 'string') return false;
        if (p === 'cssText') {
          if (v == null || v === '') el.removeAttribute('style');
          else el.setAttribute('style', String(v));
          return true;
        }
        STYLE_METHODS.setProperty(el)(p, v);
        return true;
      },
      deleteProperty: function (t, p) {
        if (typeof p === 'string') STYLE_METHODS.removeProperty(el)(p);
        return true;
      },
      has: function (t, p) { return typeof p === 'string'; },
      ownKeys: function () { return parseStyle(el.getAttribute('style')).map(function (p) { return p[0]; }); },
      getOwnPropertyDescriptor: function (t, p) {
        const v = STYLE_METHODS.getPropertyValue(el)(p);
        return v === '' ? undefined : {value: v, enumerable: true, configurable: true, writable: true};
      }
    });
  }

  function datasetProxy(el) {
    function attrName(p) { return 'data-' + String(p).replace(/[A-Z]/g, function (c) { return '-' + c.toLowerCase(); }); }
    function propName(a) { return a.slice(5).replace(/-([a-z])/g, function (_, c) { return c.toUpperCase(); }); }
    return new Proxy(Object.create(null), {
      get: function (t, p) {
        if (typeof p !== 'string') return undefined;
        const v = el.getAttribute(attrName(p));
        return v === null ? undefined : v;
      },
      set: function (t, p, v) {
        if (typeof p !== 'string') return false;
        el.setAttribute(attrName(p), String(v));
        return true;
      },
      deleteProperty: function (t, p) {
        if (typeof p === 'string') el.removeAttribute(attrName(p));
        return true;
      },
      has: function (t, p) { return typeof p === 'string' && el.hasAttribute(attrName(p)); },
      ownKeys: function () {
        return el.getAttributeNames().filter(function (a) { return a.startsWith('data-'); }).map(propName);
      },
      getOwnPropertyDescriptor: function (t, p) {
        const v = el.getAttribute(attrName(p));
        return v === null ? undefined : {value: v, enumerable: true, configurable: true, writable: true};
      }
    });
  }

  class DOMRect {
    constructor(x, y, w, h) {
      this.x = x || 0;
      this.y = y || 0;
      this.width = w || 0;
      this.height = h || 0;
    }
    get left() { return Math.min(this.x, this.x + this.width); }
    get top() { return Math.min(this.y, this.y + this.height); }
    get right() { return Math.max(this.x, this.x + this.width); }
    get bottom() { return Math.max(this.y, this.y + this.height); }
    toJSON() { return {x: this.x, y: this.y, width: this.width, height: this.height, top: this.top, left: this.left, right: this.right, bottom: this.bottom}; }
  }

  // ---- Node / Element ----

  const STYLES = new WeakMap(), DATASETS = new WeakMap(), CLASSLISTS = new WeakMap();

  /** 넣을 노드 목록으로 바꾼다: 노드(Element, Text), DocumentFragment(자식들), 그 밖의 값은 문자열로 바꿔 새 텍스트 노드. */
  function toNodes(items) {
    const out = [];
    for (const it of items) {
      if (it instanceof DocumentFragment) {
        out.push(...it._children);
        it._children.length = 0;
      } else if (it != null && typeof it === 'object' && it[UID] !== undefined) {
        out.push(it);
      } else if (it instanceof Node) {
        throw new DOMException(i18n.t('better_uiux.script.dom.bad_child'), 'HierarchyRequestError');
      } else {
        out.push(new Text(String(it)));
      }
    }
    return out;
  }

  /** 노드 uid → 루트까지의 uid(루트가 앞). */
  function chain(uid) {
    const c = [];
    for (let u = uid; u; u = D.parent(u)) c.unshift(u);
    return c;
  }

  /**
   * 문서 노드(요소와 텍스트)가 함께 쓰는 트리 기능. Element 와 CharacterData 의 프로토타입에 복사된다
   * (Document 와 DocumentFragment 는 Java 쪽 노드가 아니어서 따로 구현한다).
   */
  class TreeNode {
    [R.HOST_UID]() { return this[UID]; }
    get ownerDocument() { return document; }
    get parentElement() { return wrap(D.parent(this[UID])); }
    get parentNode() {
      const p = D.parent(this[UID]);
      if (p) return wrap(p);
      return this[UID] === D.root() ? document : null;
    }
    get childNodes() {
      const self = this;
      return liveCollection(function () { return arr(D.childNodes(self[UID])).map(wrap); }, NodeList.prototype);
    }
    get firstChild() { const c = D.childNodes(this[UID]); return c.length ? wrap(c[0]) : null; }
    get lastChild() { const c = D.childNodes(this[UID]); return c.length ? wrap(c[c.length - 1]) : null; }
    get nextSibling() { return wrap(D.siblingNode(this[UID], 1)); }
    get previousSibling() { return wrap(D.siblingNode(this[UID], -1)); }
    get nextElementSibling() { return wrap(D.sibling(this[UID], 1)); }
    get previousElementSibling() { return wrap(D.sibling(this[UID], -1)); }
    get isConnected() { return D.isConnected(this[UID]); }
    hasChildNodes() { return D.childNodes(this[UID]).length > 0; }
    contains(other) { return other != null && other[UID] !== undefined && D.contains(this[UID], other[UID]); }
    getRootNode() {
      if (this.isConnected) return document;
      const c = chain(this[UID]);
      return wrap(c[0]);
    }
    compareDocumentPosition(other) {
      if (other === this) return 0;
      if (other === document) return this.isConnected ? Node.DOCUMENT_POSITION_CONTAINS | Node.DOCUMENT_POSITION_PRECEDING : Node.DOCUMENT_POSITION_DISCONNECTED;
      const a = chain(this[UID]), b = chain(uidOf(other));
      if (a[0] !== b[0]) return Node.DOCUMENT_POSITION_DISCONNECTED | 32 | (a[0] < b[0] ? Node.DOCUMENT_POSITION_FOLLOWING : Node.DOCUMENT_POSITION_PRECEDING);
      let i = 0;
      while (i < a.length && i < b.length && a[i] === b[i]) i++;
      if (i === a.length) return Node.DOCUMENT_POSITION_CONTAINED_BY | Node.DOCUMENT_POSITION_FOLLOWING;
      if (i === b.length) return Node.DOCUMENT_POSITION_CONTAINS | Node.DOCUMENT_POSITION_PRECEDING;
      const kids = arr(D.childNodes(a[i - 1]));
      return kids.indexOf(b[i]) > kids.indexOf(a[i]) ? Node.DOCUMENT_POSITION_FOLLOWING : Node.DOCUMENT_POSITION_PRECEDING;
    }
    isSameNode(other) { return other === this; }
    get textContent() { return D.text(this[UID]); }
    set textContent(v) { D.setText(this[UID], v == null ? '' : String(v)); }

    // 자식 바꾸기(텍스트 노드에서 부르면 HierarchyRequestError)
    appendChild(child) {
      if (child instanceof DocumentFragment) { this.append(child); return child; }
      D.insertBefore(this[UID], uidOf(child), 0);
      return child;
    }
    insertBefore(child, ref) {
      if (child instanceof DocumentFragment) {
        for (const c of toNodes([child])) D.insertBefore(this[UID], uidOf(c), ref == null ? 0 : uidOf(ref));
        return child;
      }
      D.insertBefore(this[UID], uidOf(child), ref == null ? 0 : uidOf(ref));
      return child;
    }
    removeChild(child) {
      if (D.parent(uidOf(child)) !== this[UID]) throw new DOMException(i18n.t('better_uiux.script.dom.not_child'), 'NotFoundError');
      D.remove(uidOf(child));
      return child;
    }
    replaceChild(next, old) {
      if (D.parent(uidOf(old)) !== this[UID]) throw new DOMException(i18n.t('better_uiux.script.dom.not_child'), 'NotFoundError');
      if (next === old) return old;
      this.insertBefore(next, old);
      D.remove(uidOf(old));
      return old;
    }
    cloneNode(deep) { return wrap(D.cloneNode(this[UID], !!deep)); }
    /** 이웃한 텍스트 노드를 하나로 합치고 빈 텍스트 노드를 지운다(자손까지). */
    normalize() {
      let kids = arr(D.childNodes(this[UID])).map(wrap);
      for (let i = 0; i < kids.length; i++) {
        const k = kids[i];
        if (k instanceof Text) {
          let data = k.data, j = i + 1;
          while (j < kids.length && kids[j] instanceof Text) { data += kids[j].data; kids[j].remove(); j++; }
          if (data === '') k.remove();
          else if (data !== k.data) k.data = data;
          i = j - 1;
        } else if (k instanceof Element) {
          k.normalize();
        }
      }
    }

    // ChildNode: 내 앞뒤에 넣기, 바꾸기, 빼기
    before(...items) {
      const p = D.parent(this[UID]);
      if (!p) return;
      for (const n of toNodes(items)) D.insertBefore(p, uidOf(n), this[UID]);
    }
    after(...items) {
      const p = D.parent(this[UID]);
      if (!p) return;
      const nodes = toNodes(items);
      let next = D.siblingNode(this[UID], 1);
      while (next && nodes.some(function (n) { return n[UID] === next; })) next = D.siblingNode(next, 1);
      for (const n of nodes) D.insertBefore(p, uidOf(n), next);
    }
    replaceWith(...items) {
      const p = D.parent(this[UID]);
      if (!p) return;
      const nodes = toNodes(items);
      for (const n of nodes) if (n !== this) D.insertBefore(p, uidOf(n), this[UID]);
      if (nodes.indexOf(this) < 0) D.remove(this[UID]);
    }
    remove() { D.remove(this[UID]); }
  }

  function mixin(target, source) {
    for (const k of Reflect.ownKeys(source.prototype)) {
      if (k === 'constructor' || Object.prototype.hasOwnProperty.call(target.prototype, k)) continue;
      Object.defineProperty(target.prototype, k, Object.getOwnPropertyDescriptor(source.prototype, k));
    }
  }

  class Node extends EventTarget {}
  Node.ELEMENT_NODE = 1;
  Node.TEXT_NODE = 3;
  Node.DOCUMENT_NODE = 9;
  Node.DOCUMENT_FRAGMENT_NODE = 11;
  Node.DOCUMENT_POSITION_DISCONNECTED = 1;
  Node.DOCUMENT_POSITION_PRECEDING = 2;
  Node.DOCUMENT_POSITION_FOLLOWING = 4;
  Node.DOCUMENT_POSITION_CONTAINS = 8;
  Node.DOCUMENT_POSITION_CONTAINED_BY = 16;

  class Element extends Node {
    constructor() {
      super();
      throw new TypeError('Illegal constructor: use document.createElement()');
    }
    get nodeType() { return 1; }
    get tagName() { return D.tag(this[UID]); }
    get nodeName() { return this.tagName; }
    get localName() { return this.tagName; }
    get nodeValue() { return null; }
    set nodeValue(v) { /* 요소는 값이 없다 */ }
    get id() { return this.getAttribute('id') || ''; }
    set id(v) { this.setAttribute('id', String(v)); }
    get className() { return this.getAttribute('class') || ''; }
    set className(v) { this.setAttribute('class', String(v)); }
    get classList() {
      let c = CLASSLISTS.get(this);
      if (!c) CLASSLISTS.set(this, c = new DOMTokenList(this));
      return c;
    }
    set classList(v) { this.setAttribute('class', String(v)); }
    get dataset() {
      let d = DATASETS.get(this);
      if (!d) DATASETS.set(this, d = datasetProxy(this));
      return d;
    }
    get style() {
      let s = STYLES.get(this);
      if (!s) STYLES.set(this, s = styleProxy(this));
      return s;
    }
    set style(v) { this.style.cssText = v; }

    // 속성
    getAttribute(name) {
      const v = D.attr(this[UID], String(name));
      return v == null ? null : v;
    }
    setAttribute(name, value) { D.setAttr(this[UID], String(name), String(value)); }
    removeAttribute(name) { D.setAttr(this[UID], String(name), null); }
    hasAttribute(name) { return this.getAttribute(name) !== null; }
    hasAttributes() { return this.getAttributeNames().length > 0; }
    toggleAttribute(name, force) {
      const has = this.hasAttribute(name);
      const on = force === undefined ? !has : !!force;
      if (on && !has) this.setAttribute(name, '');
      if (!on && has) this.removeAttribute(name);
      return on;
    }
    getAttributeNames() { return arr(D.attrNames(this[UID])); }
    get attributes() {
      const self = this;
      return this.getAttributeNames().map(function (n) { return {name: n, value: self.getAttribute(n), localName: n}; });
    }

    // 글자(textContent 는 TreeNode: text 속성이 있으면 그 값, 없으면 자식 노드의 글자를 이은 것. 쓰면 자식이 텍스트 노드 하나가 된다)
    get innerText() { return this.textContent; }
    set innerText(v) { this.textContent = v; }
    get innerHTML() { return D.innerXml(this[UID]); }
    set innerHTML(v) { D.setInnerXml(this[UID], v == null ? '' : String(v)); }
    get outerHTML() { return D.outerXml(this[UID]); }
    set outerHTML(v) { D.setOuterXml(this[UID], String(v)); }
    insertAdjacentHTML(where, xml) { D.insertAdjacent(this[UID], String(where), String(xml)); }
    // UIML 별칭: 받는 글자는 HTML 이 아니라 UIML(XML) 조각이다. 웹 이름과 같은 함수다.
    get innerUIML() { return this.innerHTML; }
    set innerUIML(v) { this.innerHTML = v; }
    get outerUIML() { return this.outerHTML; }
    set outerUIML(v) { this.outerHTML = v; }
    insertAdjacentUIML(where, xml) { this.insertAdjacentHTML(where, xml); }
    insertAdjacentElement(where, el) {
      const w = String(where).toLowerCase();
      if (w === 'beforebegin') { if (!this.parentNode || this.parentNode === document) return null; this.before(el); }
      else if (w === 'afterbegin') this.prepend(el);
      else if (w === 'beforeend') this.append(el);
      else if (w === 'afterend') { if (!this.parentNode || this.parentNode === document) return null; this.after(el); }
      else throw new DOMException(i18n.t('better_uiux.script.dom.bad_position', where), 'SyntaxError');
      return el;
    }

    // 트리 탐색(나머지는 TreeNode)
    get children() {
      const self = this;
      return liveCollection(function () { return arr(D.children(self[UID])).map(wrap); });
    }
    get childElementCount() { return D.children(this[UID]).length; }
    get firstElementChild() { const c = D.children(this[UID]); return c.length ? wrap(c[0]) : null; }
    get lastElementChild() { const c = D.children(this[UID]); return c.length ? wrap(c[c.length - 1]) : null; }
    isEqualNode(other) { return other instanceof Element && other.outerHTML === this.outerHTML; }

    // 트리 변경(appendChild/insertBefore/before/after ... 는 TreeNode)
    append(...items) { for (const n of toNodes(items)) D.insertBefore(this[UID], uidOf(n), 0); }
    prepend(...items) {
      const nodes = toNodes(items);
      const first = D.childNodes(this[UID]);
      let ref = first.length ? first[0] : 0;
      while (ref && nodes.some(function (n) { return n[UID] === ref; })) ref = D.siblingNode(ref, 1);
      for (const n of nodes) D.insertBefore(this[UID], uidOf(n), ref);
    }
    replaceChildren(...items) {
      const nodes = toNodes(items);
      for (const c of arr(D.childNodes(this[UID]))) if (nodes.indexOf(wrap(c)) < 0) D.remove(c);
      for (const n of nodes) D.insertBefore(this[UID], uidOf(n), 0);
    }

    // 질의
    querySelector(sel) { return wrap(D.query(this[UID], String(sel))); }
    querySelectorAll(sel) { return new NodeList(arr(D.queryAll(this[UID], String(sel))).map(wrap)); }
    matches(sel) { return D.matches(this[UID], String(sel)); }
    webkitMatchesSelector(sel) { return this.matches(sel); }
    closest(sel) { return wrap(D.closest(this[UID], String(sel))); }
    getElementsByClassName(names) {
      const self = this, sel = String(names).trim().split(/\s+/).filter(Boolean).map(function (c) { return '.' + c.replace(/([^\w-])/g, '\\$1'); }).join('');
      return liveCollection(function () { return sel ? arr(D.queryAll(self[UID], sel)).map(wrap) : []; });
    }
    getElementsByTagName(tag) {
      const self = this, t = String(tag);
      return liveCollection(function () { return arr(D.queryAll(self[UID], t)).map(wrap); });
    }

    // 레이아웃(필요하면 그 자리에서 레이아웃한다)
    getBoundingClientRect() {
      const r = D.rect(this[UID]);
      return new DOMRect(r[0], r[1], r[2], r[3]);
    }
    getClientRects() { return [this.getBoundingClientRect()]; }
    get offsetLeft() { return D.rect(this[UID])[0]; }
    get offsetTop() { return D.rect(this[UID])[1]; }
    get offsetWidth() { return D.rect(this[UID])[2]; }
    get offsetHeight() { return D.rect(this[UID])[3]; }
    get clientWidth() { return D.rect(this[UID])[2]; }
    get clientHeight() { return D.rect(this[UID])[3]; }
    get offsetParent() { return this.parentElement; }
    scrollIntoView() { /* 스크롤 컨테이너 연동은 아직 없다 */ }

    // 폼 / 위젯
    get value() { const v = this.getAttribute('value'); return v == null ? '' : v; }
    set value(v) { this.setAttribute('value', v == null ? '' : String(v)); }
    // 위젯·폼과 같은 HTML 식(Java UiNode.flagValue, 결정 D9): 바인딩을 푼 값이 있고 "false"(대소문자·앞뒤 공백 무시)가 아니면 참
    get checked() { return D.flag(this[UID], 'checked'); }
    set checked(v) { this.setAttribute('checked', v ? 'true' : 'false'); }
    get disabled() { return this.getAttribute('enabled') === 'false' || this.hasAttribute('disabled'); }
    set disabled(v) {
      if (v) this.setAttribute('enabled', 'false');
      else { this.removeAttribute('enabled'); this.removeAttribute('disabled'); }
    }
    // 위젯과 같은 HTML 식 읽기(code-issues 8.15-6)
    get readOnly() { return D.flag(this[UID], 'readonly'); }
    set readOnly(v) { if (v) this.setAttribute('readonly', 'true'); else this.removeAttribute('readonly'); }
    get hidden() { return this.style.getPropertyValue('visible') === 'false'; }
    set hidden(v) { this.style.setProperty('visible', v ? 'false' : null); }
    get title() { return this.getAttribute('title') || ''; }
    set title(v) { this.setAttribute('title', String(v)); }
    focus() { D.focus(this[UID]); }
    blur() { D.blur(this[UID]); }
    /** 합성 click(isTrusted = false)을 보내고, 취소되지 않았으면 기본 동작(버튼 onClick, 체크박스 토글)을 한다. */
    showPopover() { D.popover(this[UID], 'show'); }
    hidePopover() { D.popover(this[UID], 'hide'); }
    togglePopover() { D.popover(this[UID], 'toggle'); }
    click() {
      if (this.disabled) return;
      const ev = new MouseEvent('click', {bubbles: true, cancelable: true, composed: true, detail: 1});
      const promises = R.dispatch(ev, R.pathOf(this));
      const self = this;
      if (!promises.length) {
        if (!R.canceled(ev)) D.click(self[UID]);
      } else {
        Promise.allSettled(promises).then(function () { if (!R.canceled(ev)) D.click(self[UID]); });
      }
    }
    toString() { return '[object Element <' + this.tagName + '>]'; }
    get [Symbol.toStringTag]() { return 'Element'; }
  }

  // onclick = fn 같은 속성 핸들러
  for (const name of EVENT_PROPS) {
    Object.defineProperty(Element.prototype, 'on' + name, {
      get: function () { const h = this[R.HANDLER_PROPS]; return h && h[name] || null; },
      set: function (fn) {
        let h = this[R.HANDLER_PROPS];
        if (!h) Object.defineProperty(this, R.HANDLER_PROPS, {value: h = Object.create(null)});
        const had = typeof h[name] === 'function';
        h[name] = typeof fn === 'function' ? fn : null;
        const has = typeof h[name] === 'function';
        const uid = this[R.HOST_UID] ? this[R.HOST_UID]() : null;
        if (uid != null && had !== has) D.listen(uid, name, false, has ? 1 : -1);
      },
      configurable: true
    });
  }

  // ---- <audio> / <video>: HTMLMediaElement 의 일부 ----
  // 재생 상태는 렌더 스레드의 재생기가 갖고 있고, 여기서는 D.media 로 읽는다(재생/멈춤/이동 직후에는 결과가 미리 반영된다).
  // 음소거/볼륨/반복/자동 재생/controls/src/poster 는 요소 속성이다(컨트롤 바와 같은 값을 본다).
  const M_FAILED = 2, M_PLAYING = 3, M_ENDED = 5, M_POS = 6, M_DUR = 7, M_READY_STATE = 10;   // ScriptDom.M_* 와 같은 칸

  function mediaState(el) {
    const a = R.arr(D.media(el[UID]));
    return a[0] === 1 ? a : null;
  }

  function flagAttr(el, name, absentDefault) {
    const v = el.getAttribute(name);
    if (v == null) return absentDefault;
    const s = String(v).trim().toLowerCase();
    return !(s === 'false' || s === '0' || s === 'off' || s === 'no');
  }

  function defineMedia(name, desc) { Object.defineProperty(Element.prototype, name, Object.assign({configurable: true}, desc)); }

  /** 재생한다. 미디어 요소가 아니거나 재생할 수 없으면(형식 미지원, FFmpeg 필요 ...) NotSupportedError 로 거부된다. */
  defineMedia('play', {value: function play() {
    const self = this;
    return new Promise(function (resolve, reject) {
      try {
        const st = mediaState(self);
        if (!st) throw new R.DOMException("The element has no supported sources.", 'NotSupportedError');
        if (st[M_FAILED] === 1) throw new R.DOMException(String(D.mediaError(self[UID]) || 'cannot play'), 'NotSupportedError');
        D.mediaControl(self[UID], 'play', 0);
        resolve(undefined);
      } catch (e) {
        reject(R.conv(e));
      }
    });
  }, writable: true});
  defineMedia('pause', {value: function pause() {
    if (mediaState(this)) D.mediaControl(this[UID], 'pause', 0);
  }, writable: true});
  defineMedia('canPlayType', {value: function canPlayType(type) {
    const t = String(type || '').toLowerCase();
    return /^(audio|video)\/(mp4|webm|ogg|mpeg|mp3|wav|x-wav|flac|x-matroska|quicktime|aac)\b/.test(t) ? 'maybe' : '';
  }, writable: true});
  defineMedia('paused', {get: function () { const s = mediaState(this); return !s || s[M_PLAYING] !== 1; }});
  defineMedia('ended', {get: function () { const s = mediaState(this); return !!s && s[M_ENDED] === 1; }});
  defineMedia('readyState', {get: function () { const s = mediaState(this); return s ? s[M_READY_STATE] : 0; }});
  defineMedia('duration', {get: function () { const s = mediaState(this); return s && s[M_DUR] >= 0 ? s[M_DUR] / 1000 : NaN; }});
  defineMedia('currentTime', {
    get: function () { const s = mediaState(this); return s ? s[M_POS] / 1000 : 0; },
    set: function (v) {
      const n = Number(v);
      if (!isFinite(n)) throw new TypeError("Failed to set the 'currentTime' property: The provided double value is non-finite.");
      if (mediaState(this)) D.mediaControl(this[UID], 'seek', Math.max(0, n) * 1000);
    }
  });
  defineMedia('error', {get: function () {
    const s = mediaState(this);
    if (!s || s[M_FAILED] !== 1) return null;
    return {code: 4, message: String(D.mediaError(this[UID]) || '')};   // MEDIA_ERR_SRC_NOT_SUPPORTED
  }});
  // 음소거/볼륨은 속성이 기준이다(재생기는 다음 찾기 때 따른다): 쓴 값을 바로 읽을 수 있게 속성에서 읽는다
  defineMedia('muted', {
    get: function () { return flagAttr(this, 'muted', this.tagName === 'video'); },
    set: function (v) { this.setAttribute('muted', v ? 'true' : 'false'); }
  });
  defineMedia('volume', {
    get: function () {
      const n = parseFloat(this.getAttribute('volume'));
      return isNaN(n) ? 1 : Math.max(0, Math.min(1, n));
    },
    set: function (v) {
      const n = Number(v);
      if (!(n >= 0 && n <= 1)) throw new R.DOMException("The volume provided (" + v + ") is outside the range [0, 1].", 'IndexSizeError');
      this.setAttribute('volume', String(n));
    }
  });
  // 배속: 0.25~4 로 자른다(재생기와 같다). 음높이 유지는 기본 true(HTML 과 같다). 바뀌면 ratechange
  defineMedia('playbackRate', {
    get: function () {
      const n = parseFloat(this.getAttribute('playbackrate'));
      return isFinite(n) && n > 0 ? Math.max(0.25, Math.min(4, n)) : 1;
    },
    set: function (v) {
      const n = Number(v);
      if (!isFinite(n)) throw new TypeError("Failed to set the 'playbackRate' property: The provided double value is non-finite.");
      if (n <= 0) throw new R.DOMException("The provided playback rate (" + v + ") is not in the supported playback range.", 'NotSupportedError');
      this.setAttribute('playbackrate', String(Math.max(0.25, Math.min(4, n))));
    }
  });
  defineMedia('preservesPitch', {
    get: function () { return flagAttr(this, 'preservespitch', true); },
    set: function (v) { this.setAttribute('preservespitch', v ? 'true' : 'false'); }
  });
  for (const [prop, attr, absent] of [['loop', 'loop', null], ['autoplay', 'autoplay', null], ['controls', 'controls', false]]) {
    defineMedia(prop, {
      get: function () { return flagAttr(this, attr, absent === null ? this.tagName === 'video' : absent); },
      set: function (v) { this.setAttribute(attr, v ? 'true' : 'false'); }
    });
  }
  for (const prop of ['src', 'poster']) {
    defineMedia(prop, {
      get: function () { return this.getAttribute(prop) || ''; },
      set: function (v) { this.setAttribute(prop, String(v)); }
    });
  }

  // ---- 텍스트 노드 ----

  const ALLOW = Symbol('allow');

  /** 글자를 가진 노드(지금은 Text 뿐). 글자는 Java 쪽 문서에 있고, 바꾸면 그 글자를 보여 주는 요소가 다시 레이아웃된다. */
  class CharacterData extends Node {
    constructor(token) {
      super();
      if (token !== ALLOW) throw new TypeError('Illegal constructor');
    }
    get data() { return D.data(this[UID]); }
    set data(v) { D.setData(this[UID], v == null ? '' : String(v)); }
    get nodeValue() { return this.data; }
    set nodeValue(v) { this.data = v; }
    get textContent() { return this.data; }
    set textContent(v) { this.data = v; }
    get length() { return this.data.length; }
    static _offset(o, d) {
      o = Number(o) >>> 0;
      if (o > d.length) throw new DOMException(i18n.t('better_uiux.script.dom.bad_offset', o, d.length), 'IndexSizeError');
      return o;
    }
    substringData(offset, count) {
      const d = this.data, o = CharacterData._offset(offset, d);
      return d.substr(o, Number(count) >>> 0);
    }
    appendData(s) { this.data = this.data + String(s); }
    insertData(offset, s) { this.replaceData(offset, 0, s); }
    deleteData(offset, count) { this.replaceData(offset, count, ''); }
    replaceData(offset, count, s) {
      const d = this.data, o = CharacterData._offset(offset, d);
      this.data = d.slice(0, o) + String(s) + d.slice(o + (Number(count) >>> 0));
    }
    isEqualNode(other) { return other instanceof CharacterData && other.nodeType === this.nodeType && other.data === this.data; }
  }

  class Text extends CharacterData {
    /** new Text('글자') 는 document.createTextNode('글자') 와 같다(문서에 붙지 않은 텍스트 노드). */
    constructor(data) {
      super(ALLOW);
      const uid = D.createText(data === undefined ? '' : String(data));
      Object.defineProperty(this, UID, {value: uid});
      wrappers.set(uid, this);
    }
    get nodeType() { return 3; }
    get nodeName() { return '#text'; }
    /** offset 에서 둘로 나눈다: 뒤쪽이 새 텍스트 노드가 되어 바로 뒤에 들어가고, 그것을 돌려준다. */
    splitText(offset) {
      const d = this.data, o = CharacterData._offset(offset, d);
      const rest = new Text(d.slice(o));
      this.data = d.slice(0, o);
      const p = D.parent(this[UID]);
      if (p) D.insertBefore(p, rest[UID], D.siblingNode(this[UID], 1));
      return rest;
    }
    /** 이웃한 텍스트 노드들까지 이은 글자. */
    get wholeText() {
      let first = this;
      while (first.previousSibling instanceof Text) first = first.previousSibling;
      let s = '';
      for (let n = first; n instanceof Text; n = n.nextSibling) s += n.data;
      return s;
    }
    toString() { return '[object Text]'; }
    get [Symbol.toStringTag]() { return 'Text'; }
  }

  mixin(Element, TreeNode);
  mixin(CharacterData, TreeNode);
  // 텍스트 노드에는 없는 것
  for (const k of ['childNodes', 'firstChild', 'lastChild', 'hasChildNodes', 'appendChild', 'insertBefore', 'removeChild', 'replaceChild', 'normalize']) {
    if (k === 'childNodes') {
      Object.defineProperty(CharacterData.prototype, k, {get: function () { return new NodeList([]); }, configurable: true});
    } else if (k === 'firstChild' || k === 'lastChild') {
      Object.defineProperty(CharacterData.prototype, k, {get: function () { return null; }, configurable: true});
    } else if (k === 'hasChildNodes') {
      Object.defineProperty(CharacterData.prototype, k, {value: function () { return false; }, writable: true, configurable: true});
    } else if (k === 'normalize') {
      Object.defineProperty(CharacterData.prototype, k, {value: function () { }, writable: true, configurable: true});
    }
  }

  /** 문서 밖에서 노드를 모아 두는 곳(JS 에만 있다). 문서에 넣으면 자식들이 옮겨지고 비워진다. */
  class DocumentFragment extends Node {
    constructor() {
      super();
      Object.defineProperty(this, '_children', {value: []});
    }
    get nodeType() { return 11; }
    get nodeName() { return '#document-fragment'; }
    get nodeValue() { return null; }
    get parentNode() { return null; }
    get parentElement() { return null; }
    get isConnected() { return false; }
    get ownerDocument() { return document; }
    get _elements() { return this._children.filter(function (c) { return c instanceof Element; }); }
    get children() { return this._elements; }
    get childNodes() { return new NodeList(this._children.slice()); }
    get firstChild() { return this._children[0] || null; }
    get lastChild() { return this._children[this._children.length - 1] || null; }
    hasChildNodes() { return this._children.length > 0; }
    get childElementCount() { return this._elements.length; }
    get firstElementChild() { return this._elements[0] || null; }
    get lastElementChild() { const e = this._elements; return e[e.length - 1] || null; }
    get textContent() { return this._children.map(function (c) { return c.textContent; }).join(''); }
    set textContent(v) { this._children.length = 0; if (v != null && v !== '') this.append(String(v)); }
    contains(n) { return n === this || this._children.some(function (c) { return c === n || c.contains(n); }); }
    appendChild(n) { this.append(n); return n; }
    insertBefore(n, ref) {
      if (ref == null) return this.appendChild(n);
      const nodes = toNodes([n]);
      for (const x of nodes) { x.remove(); const j = this._children.indexOf(x); if (j >= 0) this._children.splice(j, 1); }
      const i = this._children.indexOf(ref);
      if (i < 0) throw new DOMException(i18n.t('better_uiux.script.dom.not_child'), 'NotFoundError');
      this._children.splice(i, 0, ...nodes);
      return n;
    }
    removeChild(n) {
      const i = this._children.indexOf(n);
      if (i < 0) throw new DOMException(i18n.t('better_uiux.script.dom.not_child'), 'NotFoundError');
      this._children.splice(i, 1);
      return n;
    }
    append(...items) {
      for (const n of toNodes(items)) {
        n.remove();
        const i = this._children.indexOf(n);
        if (i >= 0) this._children.splice(i, 1);
        this._children.push(n);
      }
    }
    prepend(...items) {
      const nodes = toNodes(items);
      for (const n of nodes) { n.remove(); const i = this._children.indexOf(n); if (i >= 0) this._children.splice(i, 1); }
      this._children.unshift(...nodes);
    }
    cloneNode(deep) {
      const f = new DocumentFragment();
      if (deep) for (const c of this._children) f._children.push(c.cloneNode(true));
      return f;
    }
    querySelector(sel) {
      for (const c of this._elements) {
        if (c.matches(sel)) return c;
        const f = c.querySelector(sel);
        if (f) return f;
      }
      return null;
    }
    querySelectorAll(sel) {
      const out = [];
      for (const c of this._elements) {
        if (c.matches(sel)) out.push(c);
        out.push(...c.querySelectorAll(sel)._items);
      }
      return new NodeList(out);
    }
    getElementById(id) { return this.querySelector('#' + String(id).replace(/([^\w-])/g, '\\$1')); }
    replaceChildren(...items) { this._children.length = 0; this.append(...items); }
  }

  // ---- Document / window ----

  class Document extends Node {
    [R.HOST_UID]() { return -1; }
    get nodeType() { return 9; }
    get nodeName() { return '#document'; }
    get documentElement() { return wrap(D.root()); }
    get body() { return this.documentElement; }
    get head() { return null; }
    get readyState() { return 'complete'; }
    get activeElement() { return wrap(D.focused()) || this.documentElement; }
    get children() { const self = this; return liveCollection(function () { return [self.documentElement]; }); }
    get childNodes() { return new NodeList([this.documentElement]); }
    get firstChild() { return this.documentElement; }
    get lastChild() { return this.documentElement; }
    get firstElementChild() { return this.documentElement; }
    get lastElementChild() { return this.documentElement; }
    get childElementCount() { return 1; }
    hasChildNodes() { return true; }
    get parentNode() { return null; }
    get parentElement() { return null; }
    get nodeValue() { return null; }
    get textContent() { return null; }
    set textContent(v) { /* 문서에는 효과가 없다 */ }
    get isConnected() { return true; }
    get ownerDocument() { return null; }
    get defaultView() { return globalThis; }
    getElementById(id) { return wrap(D.byId(String(id))); }
    querySelector(sel) { return wrap(D.query(0, String(sel))); }
    querySelectorAll(sel) { return new NodeList(arr(D.queryAll(0, String(sel))).map(wrap)); }
    getElementsByClassName(names) { return Element.prototype.getElementsByClassName.call(this.documentElement, names); }
    getElementsByTagName(tag) {
      const t = String(tag);
      return liveCollection(function () { return arr(D.queryAll(0, t)).map(wrap); });
    }
    createElement(tag) { return wrap(D.create(String(tag))); }
    createDocumentFragment() { return new DocumentFragment(); }
    createTextNode(data) { return new Text(data === undefined ? 'undefined' : data); }
    createEvent() { return new Event(''); }
    contains(n) { return n === this || n != null && n[UID] !== undefined && n.isConnected; }
    normalize() { this.documentElement.normalize(); }
    hasFocus() { return true; }
    toString() { return '[object Document]'; }
  }
  for (const name of EVENT_PROPS) {
    Object.defineProperty(Document.prototype, 'on' + name, Object.getOwnPropertyDescriptor(Element.prototype, 'on' + name));
  }

  const document = Object.create(Document.prototype);
  Object.defineProperty(globalThis, 'document', {value: document, writable: false, configurable: true});

  // ---- document.slotCursor: items 칸끼리 집고 놓는 문서의 가상 커서(F11e). 게임 인벤토리와 상관없다 ----
  Object.defineProperty(Document.prototype, 'slotCursor', {
    get: function () {
      const json = D.slotCursorGet();
      return json == null ? null : R.jsonParse(json);
    },
    set: function (v) {
      if (v == null) {
        D.slotCursorSet(null);
        return;
      }
      const json = R.jsonStringify(v);
      if (json === undefined) throw new TypeError('document.slotCursor: value is not JSON-serializable');
      D.slotCursorSet(json);
    },
    enumerable: true, configurable: true
  });

  // ---- document.data: 문서의 {이름} 바인딩에 값을 준다 ----
  // 값은 JSON 으로 보내고, 읽을 때는 문서의 지금 값(양방향 바인딩 {=이름} 으로 바뀐 것 포함)의 얼린 복사본을 돌려준다
  // (제자리에서 고쳐도 문서에 반영되지 않으므로 아예 막는다 → 다시 대입한다). 같은 값이면 같은 객체를 돌려준다.
  const DATA_NAME = /^[A-Za-z0-9_.\-]{1,128}$/;
  const dataCache = Object.create(null);
  function dataGet(n) {
    const json = D.dataGet(n);
    if (json == null) {
      delete dataCache[n];
      return undefined;
    }
    const c = dataCache[n];
    if (c !== undefined && c.json === json) return c.value;
    const value = deepFreeze(R.jsonParse(json));
    dataCache[n] = {json: json, value: value};
    return value;
  }
  function deepFreeze(v) {
    if (v !== null && typeof v === 'object' && !Object.isFrozen(v)) {
      Object.freeze(v);
      for (const k of Object.keys(v)) deepFreeze(v[k]);
    }
    return v;
  }
  function dataName(name) {
    const n = String(name);
    if (!DATA_NAME.test(n)) throw new DOMException('invalid data name: ' + n, 'SyntaxError');
    return n;
  }
  function dataSet(name, value) {
    const n = dataName(name);
    if (value === undefined) {
      D.dataRemove(n);
      delete dataCache[n];
      return true;
    }
    const json = R.jsonStringify(value);
    if (json === undefined) throw new TypeError('document.data.' + n + ': value is not JSON-serializable');
    return D.dataSet(n, json);                          // false: 같은 이름의 Java 바인딩(HUD 값 등)이 있어 거부됐다
  }
  const dataApi = Object.freeze({
    set: dataSet,
    get: function (name) { return dataGet(dataName(name)); },
    has: function (name) { return D.dataGet(dataName(name)) != null; },
    delete: function (name) { return dataSet(name, undefined); },
    keys: function () { return arr(D.dataKeys()); }
  });
  const data = new Proxy(Object.create(null), {
    get: function (t, p) {
      if (typeof p !== 'string') return undefined;
      if (Object.prototype.hasOwnProperty.call(dataApi, p)) return dataApi[p];
      return DATA_NAME.test(p) ? dataGet(p) : undefined;
    },
    has: function (t, p) { return typeof p === 'string' && DATA_NAME.test(p) && D.dataGet(p) != null; },
    ownKeys: function () { return arr(D.dataKeys()); },
    getOwnPropertyDescriptor: function (t, p) {
      if (typeof p !== 'string' || !DATA_NAME.test(p)) return undefined;
      const v = dataGet(p);
      return v === undefined ? undefined : {value: v, writable: true, enumerable: true, configurable: true};
    },
    set: function (t, p, v) {
      if (typeof p !== 'string') return false;
      dataSet(p, v);
      return true;
    },
    deleteProperty: function (t, p) {
      if (typeof p === 'string') dataSet(p, undefined);
      return true;
    },
    defineProperty: function () { return false; }
  });
  Object.defineProperty(Document.prototype, 'data', {get: function () { return data; }, configurable: true});
  // document.toast('저장했습니다', {type: 'success', duration: 2000}): 화면 오른쪽 위에 잠깐 뜨는 알림
  Object.defineProperty(Document.prototype, 'toast', {
    value: function toast(text, opts) {
      const o = opts || {};
      D.toast(String(text), o.type == null ? 'info' : String(o.type), o.duration == null ? 0 : Number(o.duration));
    }, writable: true, configurable: true
  });

  // window = globalThis. 리스너는 내부 대상(uid -2)이 받는다.
  const windowTarget = Object.create(EventTarget.prototype);
  windowTarget[R.HOST_UID] = function () { return -2; };
  Object.defineProperty(globalThis, 'window', {value: globalThis, writable: false, configurable: true});
  Object.defineProperty(globalThis, 'self', {value: globalThis, writable: true, configurable: true});
  for (const m of ['addEventListener', 'removeEventListener', 'dispatchEvent']) {
    Object.defineProperty(globalThis, m, {value: EventTarget.prototype[m].bind(windowTarget), writable: true, configurable: true});
  }
  for (const name of EVENT_PROPS) {
    const d = Object.getOwnPropertyDescriptor(Element.prototype, 'on' + name);
    Object.defineProperty(globalThis, 'on' + name, {
      get: function () { return d.get.call(windowTarget); },
      set: function (fn) { d.set.call(windowTarget, fn); },
      configurable: true
    });
  }
  Object.defineProperty(globalThis, 'innerWidth', {get: function () { return D.viewport()[0]; }, configurable: true});
  Object.defineProperty(globalThis, 'innerHeight', {get: function () { return D.viewport()[1]; }, configurable: true});
  Object.defineProperty(globalThis, 'devicePixelRatio', {value: 1, writable: true, configurable: true});
  Object.defineProperty(globalThis, 'getComputedStyle', {
    value: function getComputedStyle(el) {
      const uid = uidOf(el);
      return new Proxy(Object.create(null), {
        get: function (t, p) {
          if (typeof p !== 'string') return undefined;
          if (p === 'getPropertyValue') return function (n) { const v = D.computed(uid, kebab(n)); return v == null ? '' : v; };
          const v = D.computed(uid, kebab(p));
          return v == null ? '' : v;
        },
        set: function () { throw new DOMException('computed style is read-only', 'NoModificationAllowedError'); }
      });
    }, writable: true, configurable: true
  });

  R.windowTarget = windowTarget;
  R.document = document;

  /** 전파 경로: 요소면 [요소, 부모들..., document, window], document 면 [document, window]. */
  R.pathOf = function (t) {
    if (t === document) return [document, windowTarget];
    if (t === windowTarget || t === globalThis) return [windowTarget];
    if (t != null && t[UID] !== undefined) {               // 요소 또는 텍스트 노드
      const path = [];
      for (let u = t[UID]; u; u = D.parent(u)) path.push(wrap(u));
      if (t.isConnected) path.push(document, windowTarget);
      return path;
    }
    return [t];
  };

  const G = {Node, Element, HTMLElement: Element, CharacterData, Text, DocumentFragment, Document, NodeList, HTMLCollection, DOMTokenList, DOMRect};
  for (const k of Object.keys(G)) Object.defineProperty(globalThis, k, {value: G[k], writable: true, configurable: true});
})();

// @ts-check
'use strict';
/**
 * 게임 브리지 클라이언트(docs/editor-code-plan.md C3b, D2). vscode 에 의존하지 않는 순수 Node 라서 확장과 시험 탐침(GameTest 가 띄운다)이 함께 쓴다.
 *
 * 찾기: `~/.better-uiux/bridges/<pid>.json`(또는 환경 변수 BETTERUIUX_BRIDGE_DIR). 살아 있는 프로세스의 것만, 형식이 맞는 것만.
 * 연결: 127.0.0.1:<port> 에 TCP, 첫 줄 `{"t":"hello","token":…,"format":1}` → `welcome`. 그 뒤 JSON 한 줄씩:
 *   알림 state / diagnostics / console, 요청 `{"t":이름,"id":n}` → 답 `{"t":"reply","id":n,"ok":…}`.
 */
const fs = require('fs');
const net = require('net');
const os = require('os');
const path = require('path');
const { EventEmitter } = require('events');

const FORMAT = 1;
/** 한 줄 상한(글자 = UTF-16 단위, 게임의 줄 길이와 같은 단위). 큰 모드팩의 `lang` 답(지금 언어 + en_us 표)도 들어가게 넉넉히. */
const MAX_LINE = 32_000_000;
/** 넘친 줄에서 남겨 두는 끝 부분: 답의 `"id":n}` 이 맨 끝에 온다(BridgeServer.reply). */
const TAIL = 64;

/**
 * 받은 글을 줄로 나눈다. 상한은 아직 끝나지 않은 줄 하나에만 건다(쌓인 버퍼 전체가 아니라).
 * 상한을 넘은 줄은 연결을 끊지 않고 버리고(끊으면 다시 붙어 같은 것을 또 묻는다), 그 줄의 끝 {@link TAIL} 글자만 `dropped` 로 알려 준다.
 */
class LineSplitter {
  /** @param {number} [max] */
  constructor(max = MAX_LINE) {
    this.max = max;
    this.buf = '';
    /** 넘친 줄을 버리는 중(다음 줄바꿈까지). */
    this.skipping = false;
    this.tail = '';
  }

  /** @param {string} chunk @returns {{ lines: string[], dropped: string[] }} */
  push(chunk) {
    /** @type {string[]} */
    const lines = [];
    /** @type {string[]} */
    const dropped = [];
    let from = 0, nl;
    while ((nl = chunk.indexOf('\n', from)) >= 0) {
      const part = chunk.slice(from, nl);
      from = nl + 1;
      if (this.skipping) {
        dropped.push((this.tail + part).slice(-TAIL));
        this.skipping = false;
        this.tail = '';
      } else if (this.buf.length + part.length > this.max) {
        dropped.push((this.buf + part).slice(-TAIL));
        this.buf = '';
      } else {
        lines.push(this.buf + part);
        this.buf = '';
      }
    }
    const rest = chunk.slice(from);
    if (this.skipping) {
      this.tail = (this.tail + rest).slice(-TAIL);
    } else if (this.buf.length + rest.length > this.max) {
      this.skipping = true;
      this.tail = (this.buf + rest).slice(-TAIL);
      this.buf = '';
    } else {
      this.buf += rest;
    }
    return { lines, dropped };
  }
}

/** 찾기 폴더. */
function bridgeDir() {
  const o = process.env.BETTERUIUX_BRIDGE_DIR;
  return o && o.trim() ? o : path.join(os.homedir(), '.better-uiux', 'bridges');
}

/** 프로세스가 살아 있는가(신호 0: 권한이 없어 EPERM 이어도 살아 있는 것). @param {number} pid */
function alive(pid) {
  try {
    process.kill(pid, 0);
    return true;
  } catch (e) {
    return /** @type {any} */ (e).code === 'EPERM';
  }
}

/**
 * @typedef {{ id: string, kind: string, root: string, writable: boolean, linked?: boolean }} GamePack
 * @typedef {{ file: string, pid: number, port: number, token: string, gameDir: string, typesDir?: string, packs: GamePack[] }} GameInfo
 */

/** 실행 중인 게임들. @param {string} [dir] @returns {GameInfo[]} */
function discover(dir = bridgeDir()) {
  /** @type {GameInfo[]} */
  const out = [];
  let names = [];
  try {
    names = fs.readdirSync(dir).filter((n) => /^\d+\.json$/.test(n));
  } catch (e) {
    return out;
  }
  for (const n of names) {
    const file = path.join(dir, n);
    try {
      const j = JSON.parse(fs.readFileSync(file, 'utf8'));
      if (j.format !== FORMAT || typeof j.port !== 'number' || typeof j.token !== 'string' || typeof j.pid !== 'number') continue;
      if (!alive(j.pid)) continue;
      out.push({ file, pid: j.pid, port: j.port, token: j.token, gameDir: String(j.gameDir || ''), typesDir: j.typesDir, packs: Array.isArray(j.packs) ? j.packs : [] });
    } catch (e) {
      // 쓰는 중이거나 깨진 파일
    }
  }
  return out;
}

/** @param {string} p */
const key = (p) => path.resolve(p).replace(/\\/g, '/').replace(/\/+$/, '').toLowerCase();

/** child 가 parent 와 같거나 그 안인가. @param {string} child @param {string} parent */
function inside(child, parent) {
  const c = key(child), p = key(parent);
  return c === p || c.startsWith(p + '/');
}

/**
 * 작업 영역의 팩 루트와 맞는 게임과 그 팩: 게임이 아는 팩 폴더와 같거나, 그 안이거나(팩 하위 폴더를 연 경우), 그것을 품거나(팩 여럿이 든 폴더를 연 경우).
 * @param {GameInfo[]} games @param {string[]} roots @returns {{ game: GameInfo, packs: GamePack[] }[]}
 */
function matchGames(games, roots) {
  const out = [];
  for (const g of games) {
    const packs = g.packs.filter((p) => roots.some((r) => inside(r, p.root) || inside(p.root, r)));
    if (packs.length) out.push({ game: g, packs });
  }
  return out;
}

/**
 * .uiml 파일의 화면 id(게임의 UiSource.idOf 와 같게): 팩이면 `<팩 id>/<팩 안 경로, .uiml 빼고>`, 기존 UI 폴더면 `<경로, .uiml 빼고>`.
 * 파일을 품는 가장 안쪽 팩을 쓴다. 맞는 팩이 없으면 null. @param {string} file @param {GamePack[]} packs
 */
function screenIdFor(file, packs) {
  const hits = packs.filter((p) => inside(file, p.root)).sort((a, b) => b.root.length - a.root.length);
  if (!hits.length || !/\.uiml$/i.test(file)) return null;
  const p = hits[0];
  const rel = path.relative(path.resolve(p.root), path.resolve(file)).replace(/\\/g, '/').replace(/\.uiml$/i, '');
  return p.kind === 'legacy' ? rel : `${p.id}/${rel}`;
}

class BridgeClient extends EventEmitter {
  /** @param {GameInfo} info */
  constructor(info) {
    super();
    this.info = info;
    /** @type {net.Socket | null} */
    this.socket = null;
    /** @type {any} */
    this.welcome = null;
    this.nextId = 1;
    /** @type {Map<number, { resolve: (v: any) => void, reject: (e: Error) => void, timer: NodeJS.Timeout }>} */
    this.pending = new Map();
    this.lines = new LineSplitter();
  }

  /** 연결하고 welcome 을 받는다. @param {number} [timeoutMs] @returns {Promise<any>} */
  connect(timeoutMs = 5000) {
    return new Promise((resolve, reject) => {
      const s = net.connect({ host: '127.0.0.1', port: this.info.port });
      this.socket = s;
      s.setEncoding('utf8');
      const timer = setTimeout(() => {
        reject(new Error('bridge: no welcome'));
        s.destroy();
      }, timeoutMs);
      s.on('connect', () => s.write(JSON.stringify({ t: 'hello', token: this.info.token, format: FORMAT, client: 'vscode' }) + '\n'));
      s.on('data', (chunk) => {
        const { lines, dropped } = this.lines.push(String(chunk));
        for (const t of dropped) {
          // 너무 긴 줄은 버린다. 답이면 그 요청만 실패시킨다(기다리다 시간 초과하지 않게) — 연결은 그대로라 다시 묻는 고리가 없다
          const m = /"id":(\d+)\}\s*$/.exec(t);
          const p = m ? this.pending.get(Number(m[1])) : undefined;
          if (m && p) {
            this.pending.delete(Number(m[1]));
            clearTimeout(p.timer);
            p.reject(new Error(`bridge: reply too long (over ${this.lines.max} chars)`));
          } else if (!m) {
            // 답이 아닌 줄(상태·진단·콘솔 알림)도 버린 것을 알린다(code-issues 8.16-7): 전에는 말없이 사라졌다
            this.emit('oversize', this.lines.max);
          }
        }
        for (const line of lines) {
          let msg;
          try {
            msg = JSON.parse(line);
          } catch (e) {
            continue;
          }
          if (msg.t === 'welcome' && !this.welcome) {
            clearTimeout(timer);
            this.welcome = msg;
            resolve(msg);
            this.emit('welcome', msg);
          } else if (msg.t === 'reply') {
            const p = this.pending.get(msg.id);
            if (p) {
              this.pending.delete(msg.id);
              clearTimeout(p.timer);
              if (msg.ok) p.resolve(msg);
              else p.reject(new Error(String(msg.error || 'bridge request failed')));
            }
          } else if (typeof msg.t === 'string') {
            this.emit(msg.t, msg);
          }
        }
      });
      s.on('error', (e) => {
        clearTimeout(timer);
        if (!this.welcome) reject(e);
        // 듣는 쪽 없는 'error' 는 EventEmitter 가 던진다(확장 호스트의 잡히지 않는 예외). 끊김은 'close' 가 알린다
        if (this.listenerCount('error') > 0) this.emit('error', e);
      });
      s.on('close', () => {
        clearTimeout(timer);
        for (const [, p] of this.pending) {
          clearTimeout(p.timer);
          p.reject(new Error('bridge closed'));
        }
        this.pending.clear();
        if (!this.welcome) reject(new Error('bridge closed before welcome (wrong token?)'));
        this.emit('close');
      });
    });
  }

  /** 요청하고 답을 기다린다. @param {string} type @param {object} [body] @param {number} [timeoutMs] */
  request(type, body = {}, timeoutMs = 15000) {
    return new Promise((resolve, reject) => {
      if (!this.socket || this.socket.destroyed) {
        reject(new Error('bridge not connected'));
        return;
      }
      const id = this.nextId++;
      const timer = setTimeout(() => {
        this.pending.delete(id);
        reject(new Error(`bridge: no reply to ${type}`));
      }, timeoutMs);
      this.pending.set(id, { resolve, reject, timer });
      this.socket.write(JSON.stringify(Object.assign({}, body, { t: type, id })) + '\n');
    });
  }

  get connected() { return !!(this.socket && !this.socket.destroyed && this.welcome); }

  close() {
    if (this.socket) this.socket.destroy();
  }
}

module.exports = { FORMAT, MAX_LINE, LineSplitter, bridgeDir, alive, discover, matchGames, inside, screenIdFor, BridgeClient };

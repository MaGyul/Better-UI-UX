// @ts-check
'use strict';
const l10n = require('./l10n');
/**
 * manifest.json 검사와 번역 키(docs/editor-code-plan.md C2d, D1·D3)의 순수 분석. vscode 에 의존하지 않아 node 로 시험한다.
 */

/** manifest 의 키(PackManifest). `$schema` 는 편집기용으로 허용. */
const MANIFEST_KEYS = ['format', 'name', 'version', 'description', 'entry', 'styles', 'hud', 'dependencies', 'replaces', 'foreignWidgets', '$schema'];
const FOREIGN = ['overlay', 'vanilla', 'hide'];
const SCREEN_ID = /^(?:[a-z0-9_.-]{1,32}:[a-z0-9_./-]{1,96}|class:[A-Za-z_$][A-Za-z0-9_$.]{0,255})$/;
const PACK_REF = /^[a-z0-9_.-]{1,32}:[a-z0-9_.-]{1,64}$/;

/** @typedef {{ start: number, end: number, message: string, code: string, severity?: 'warning' | 'info' }} Problem */
/** @typedef {{ value: string, start: number, end: number }} StrAt  start/end: 따옴표 안 글자 위치 */

/** 위치 계산이 되는 아주 작은 JSON 읽기: 맨 위 객체의 키 → 값(문자열/문자열 배열/문자열 객체)과 위치. 깨진 JSON 이면 null. @param {string} text */
function scanManifest(text) {
  let i = 0;
  const n = text.length;
  const ws = () => {
    while (i < n && /\s/.test(text[i])) i++;
  };
  /** @returns {StrAt | null} */
  const str = () => {
    if (text[i] !== '"') return null;
    const start = i + 1;
    let out = '';
    i++;
    while (i < n && text[i] !== '"') {
      if (text[i] === '\\') {
        const e = text[i + 1];
        out += e === 'n' ? '\n' : e === 't' ? '\t' : e === 'u' ? String.fromCharCode(parseInt(text.slice(i + 2, i + 6), 16)) : e;
        i += e === 'u' ? 6 : 2;
      } else out += text[i++];
    }
    if (i >= n) return null;
    const end = i;
    i++;
    return { value: out, start, end };
  };
  /** @returns {any} */
  const value = () => {
    ws();
    const c = text[i];
    if (c === '"') return str();
    if (c === '[') {
      i++;
      const arr = [];
      ws();
      if (text[i] === ']') {
        i++;
        return { array: arr };
      }
      for (;;) {
        const v = value();
        if (v === undefined) return undefined;
        arr.push(v);
        ws();
        if (text[i] === ',') {
          i++;
          continue;
        }
        if (text[i] === ']') {
          i++;
          return { array: arr };
        }
        return undefined;
      }
    }
    if (c === '{') {
      i++;
      /** @type {{ key: StrAt, value: any }[]} */
      const entries = [];
      ws();
      if (text[i] === '}') {
        i++;
        return { object: entries };
      }
      for (;;) {
        ws();
        const k = str();
        if (!k) return undefined;
        ws();
        if (text[i] !== ':') return undefined;
        i++;
        const v = value();
        if (v === undefined) return undefined;
        entries.push({ key: k, value: v });
        ws();
        if (text[i] === ',') {
          i++;
          continue;
        }
        if (text[i] === '}') {
          i++;
          return { object: entries };
        }
        return undefined;
      }
    }
    const m = /^(-?\d+(?:\.\d+)?(?:[eE][+-]?\d+)?|true|false|null)/.exec(text.slice(i, i + 40));
    if (!m) return undefined;
    const start = i;
    i += m[0].length;
    return { literal: m[0], start, end: i };
  };
  const root = value();
  return root && root.object ? root.object : null;
}

/**
 * manifest.json 문제. 파일이 있는지는 {@code exists(팩 상대 경로)} 로 묻는다.
 * @param {string} text @param {(rel: string) => boolean} exists @returns {Problem[] | null} 팩 manifest 가 아니면(format 이 1 이 아니면) null
 */
function checkManifest(text, exists) {
  const entries = scanManifest(text);
  if (!entries) return null;
  const fmt = entries.find((e) => e.key.value === 'format');
  if (!fmt || !fmt.value.literal || Number(fmt.value.literal) !== 1) return null;
  /** @type {Problem[]} */
  const out = [];
  const file = (/** @type {StrAt} */ s, /** @type {string} */ what, /** @type {string} */ ext) => {
    if (!s || typeof s.value !== 'string') return;
    let rel = s.value.replace(/^\.?\//, '');
    if (ext && !rel.endsWith(ext)) rel += ext;
    if (!exists(rel)) out.push({ start: s.start, end: s.end, message: l10n.t("{0} file not found in the pack: {1}", what, rel), code: 'manifest-missing-file' });
  };
  for (const e of entries) {
    const k = e.key.value, v = e.value;
    if (!MANIFEST_KEYS.includes(k)) {
      out.push({ start: e.key.start, end: e.key.end, message: l10n.t("Unknown manifest.json key: {0} (the game ignores it)", k), code: 'manifest-unknown-key' });
      continue;
    }
    if (k === 'entry') file(v, 'entry', '.uiml');
    if (k === 'styles' || k === 'hud') for (const s of (v.array || [])) file(s, k, '');
    if (k === 'replaces') {
      for (const r of (v.object || [])) {
        if (!SCREEN_ID.test(r.key.value)) out.push({ start: r.key.start, end: r.key.end, message: l10n.t("Not a screen id: {0} (for example minecraft:title, class:package.Class)", r.key.value), code: 'manifest-bad-screen' });
        file(r.value, 'replaces', '');
      }
    }
    if (k === 'dependencies') {
      for (const d of (v.array || [])) {
        if (d && typeof d.value === 'string' && !PACK_REF.test(d.value)) out.push({ start: d.start, end: d.end, message: l10n.t("Not a pack reference: {0} (for example packs:common)", d.value), code: 'manifest-bad-dependency' });
      }
    }
    if (k === 'foreignWidgets' && typeof v.value === 'string' && !FOREIGN.includes(v.value.trim().toLowerCase())) {
      out.push({ start: v.start, end: v.end, message: l10n.t("foreignWidgets must be one of {0}", FOREIGN.join(' | ')), code: 'manifest-bad-value' });
    }
  }
  return out;
}

/** manifest 의 파일 값과 위치(정의로 이동용). @param {string} text @returns {{ rel: string, start: number, end: number }[]} */
function manifestFiles(text) {
  const entries = scanManifest(text) || [];
  const out = [];
  for (const e of entries) {
    const v = e.value;
    const add = (/** @type {StrAt} */ s, /** @type {string} */ ext) => {
      if (s && typeof s.value === 'string') out.push({ rel: s.value.replace(/^\.?\//, '') + (ext && !s.value.endsWith(ext) ? ext : ''), start: s.start, end: s.end });
    };
    if (e.key.value === 'entry') add(v, '.uiml');
    if (e.key.value === 'styles' || e.key.value === 'hud') (v.array || []).forEach((/** @type {StrAt} */ s) => add(s, ''));
    if (e.key.value === 'replaces') (v.object || []).forEach((/** @type {any} */ r) => add(r.value, ''));
  }
  return out;
}

/** @typedef {{ key: string, start: number, end: number }} KeyRef */

/**
 * 번역 키를 쓰는 곳: 어디서나 `{t:키}`, 스크립트(js)면 `i18n.t('키'` 와 `.translate('키'`.
 * @param {string} text @param {boolean} script @returns {KeyRef[]}
 */
function keyRefs(text, script) {
  /** @type {KeyRef[]} */
  const out = [];
  const t = /\{t:([^{}\s]+)\}/g;
  let m;
  while ((m = t.exec(text))) out.push({ key: m[1], start: m.index + 3, end: m.index + 3 + m[1].length });
  if (script) {
    const re = /(?:\bi18n\.t|\.translate)\(\s*(["'])([^"'\n]+)\1/g;
    while ((m = re.exec(text))) {
      const start = m.index + m[0].length - 1 - m[2].length;
      out.push({ key: m[2], start, end: start + m[2].length });
    }
  }
  return out;
}

/** 자동 완성 자리: `{t:` 뒤 또는 (스크립트) `i18n.t('`/`.translate('` 뒤에서 친 앞부분. 아니면 null. @param {string} before 줄의 커서 앞 @param {boolean} script */
function keyPrefix(before, script) {
  const a = /\{t:([^{}\s]*)$/.exec(before);
  if (a) return a[1];
  if (script) {
    const b = /(?:\bi18n\.t|\.translate)\(\s*["']([^"'\n]*)$/.exec(before);
    if (b) return b[1];
  }
  return null;
}

/** 언어 파일(JSON 객체 키 → 문구)의 키와 줄 위치. 깨졌으면 빈 표. @param {string} text @returns {Map<string, { value: string, start: number, end: number }>} */
function langEntries(text) {
  const out = new Map();
  const entries = scanManifest(text);
  if (!entries) return out;
  for (const e of entries) {
    if (typeof e.value.value === 'string' && !out.has(e.key.value)) out.set(e.key.value, { value: e.value.value, start: e.key.start, end: e.key.end });
  }
  return out;
}

module.exports = { MANIFEST_KEYS, scanManifest, checkManifest, manifestFiles, keyRefs, keyPrefix, langEntries };

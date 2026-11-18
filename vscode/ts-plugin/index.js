// @ts-check
'use strict';
/**
 * Better UI/UX TypeScript 서버 플러그인(docs/editor-code-plan.md V0 결과, C1b, C2a).
 *
 * C1b — `.uijs` 를 `.js` 와 똑같이 분석하게 한다:
 *  1. 프로젝트 서비스에 `.uijs`(JS) 확장자를 등록한다. create() 안에서 바로 하면 열린 파일이 추론 프로젝트에 남으므로 다음 틱으로 미룬다.
 *     다른 플러그인이 등록한 확장자는 지우지 않고 합친다.
 *  2. 열리지 않은 `.uijs`(require 대상)도 JS 로 읽게 getScriptKind 를 감싼다.
 *  3. `require('./x.uijs')` 와 확장자 없는 `require('./x')`(게임은 .js → .cjs → .uijs 순)를 실제 `.uijs` 로 해석한다.
 *  4. `.uijs` 에서는 "ES 모듈로 바꾸기" 제안(80001)을 숨긴다(게임 스크립트는 require 만 된다).
 *
 * C2a — jsconfig.json 없이 팩 폴더를 열어도 되게: 확장(extension.js)이 `configurePlugin` 으로 팩 루트와 타입 파일을 알려 주면
 *  5. 그 팩의 파일이 든 프로젝트에 타입 파일을 넣는다(getExternalFiles). 프로젝트에 이미 uiux 타입이 있으면(게임이 만든 jsconfig) 넣지 않는다(중복 선언 방지).
 *  6. jsconfig 가 없는 추론 프로젝트면 컴파일 설정(checkJs, es2024 lib, DOM·@types 빼기)을 덧씌운다.
 */
const path = require('path');

const EXT = '.uijs';
/** 이 이름의 파일이 프로젝트에 있으면 uiux 타입이 이미 들어 있는 것으로 본다. */
const MARKER = 'uiux-dom.d.ts';

/** @typedef {{ root: string, types: string[] }} PackRoot */
/** @type {{ roots: PackRoot[] }} */
let config = { roots: [] };
/** @type {Set<any>} */
const projects = new Set();

/** 비교용 경로: / 구분자, 소문자(Windows·macOS 는 대소문자를 가리지 않는다). @param {string} p */
const norm = (p) => p.replace(/\\/g, '/').replace(/\/+$/, '').toLowerCase();

/** @param {{ typescript: typeof import('typescript/lib/tsserverlibrary') }} mod */
function init(mod) {
  const ts = mod.typescript;

  /** @param {any} ps 프로젝트 서비스 */
  function registerExtension(ps) {
    if (ps.__uiuxRegistered) return;
    ps.__uiuxRegistered = true;
    setTimeout(() => {
      try {
        const current = (ps.hostConfiguration && ps.hostConfiguration.extraFileExtensions) || [];
        if (current.some((/** @type {any} */ e) => e && e.extension === EXT)) return;
        const merged = current.concat([{ extension: EXT, isMixedContent: false, scriptKind: ts.ScriptKind.JS }]);
        ps.setHostConfiguration({ extraFileExtensions: merged });
        ps.logger.info('[uiux] registered ' + EXT + ' as JavaScript (with ' + current.length + ' other extension(s))');
      } catch (e) {
        ps.logger.info('[uiux] could not register ' + EXT + ': ' + e);
      }
    }, 0);
  }

  /** @param {string} f */
  const isUijs = (f) => f.toLowerCase().endsWith(EXT);

  /** @param {string} name @param {string} containing @param {(f: string) => boolean} exists */
  function resolveUijs(name, containing, exists) {
    if (!/^\.\.?(\/|\\|$)/.test(name)) return undefined;
    const base = path.resolve(path.dirname(containing), name);
    const candidates = isUijs(base) ? [base] : [base + EXT, path.join(base, 'index' + EXT)];
    for (const c of candidates) {
      const p = c.split(path.sep).join('/');
      if (exists(p)) return p;
    }
    return undefined;
  }

  /** 프로젝트의 원래 파일 중 하나라도 들어 있는 팩(없으면 undefined). 추론 프로젝트는 열린 파일이 원래 파일이다. @param {any} project */
  function packOf(project) {
    if (!config.roots.length) return undefined;
    let files;
    try {
      files = project.getRootFiles();
    } catch (e) {
      return undefined;
    }
    for (const f of files) {
      const n = norm(String(f));
      for (const r of config.roots) {
        const root = norm(r.root);
        if (n === root || n.startsWith(root + '/')) return r;
      }
    }
    return undefined;
  }

  /** 프로젝트에 이미 uiux 타입이 들어 있는가(게임이 만든 jsconfig 의 include). @param {any} project */
  function hasOwnTypes(project) {
    try {
      return project.getRootFiles().some((/** @type {string} */ f) => f.replace(/\\/g, '/').toLowerCase().endsWith('/' + MARKER));
    } catch (e) {
      return false;
    }
  }

  const isInferred = (/** @type {any} */ project) => project.projectKind === ts.server.ProjectKind.Inferred;

  /** jsconfig 없는 팩 폴더의 컴파일 설정(게임이 만드는 jsconfig.json 과 같게). */
  const PACK_OPTIONS = {
    allowJs: true,
    checkJs: true,
    noEmit: true,
    strict: false,
    // VS Code 의 jsconfig 없는 프로젝트 기본값(js/ts.implicitProjectConfig)은 아래를 따로 켠다: 게임의 jsconfig.json(strict 끔)과 같게 끈다
    strictNullChecks: false,
    strictFunctionTypes: false,
    noImplicitAny: false,
    target: ts.ScriptTarget.ES2024 || ts.ScriptTarget.ESNext,
    module: ts.ModuleKind.CommonJS,
    lib: ['lib.es2024.d.ts', 'lib.esnext.disposable.d.ts'],
    types: [],
  };

  /** "CommonJS 파일을 ES 모듈로 바꿀 수 있다" 제안. */
  const CONVERT_TO_ESM = 80001;
  /** "선언했지만 읽지 않음". UIML 의 `script:함수` 로만 불리는 함수에서는 틀린 표시다. */
  const UNUSED = 6133;
  /** 게임이 이름으로 부르는 훅(links.js/uiml.js 의 HOOKS 와 같다). */
  const HOOKS = ['onInit', 'onTick', 'onBlockClick', 'onBlockHover', 'onEntityClick', 'onEntityHover', 'onMessage'];

  /** 폴더(팩 루트) → { at, names }: 그 아래 .uiml 이 `script:` 로 부르는 이름들(2초 동안 기억). */
  const scriptNamesCache = new Map();

  /** @param {string} file 스크립트 파일 */
  function scriptNames(file) {
    const n = norm(file);
    const pack = config.roots.find((r) => n.startsWith(norm(r.root) + '/'));
    const dir = pack ? pack.root : path.dirname(file);
    const hit = scriptNamesCache.get(dir);
    if (hit && Date.now() - hit.at < 2000) return hit.names;
    const names = new Set(HOOKS);
    try {
      for (const f of ts.sys.readDirectory(dir, ['.uiml'], ['**/node_modules/**'], undefined, 8)) {
        const text = ts.sys.readFile(f) || '';
        const re = /script:([A-Za-z_$][\w$]*)/g;
        let m;
        while ((m = re.exec(text))) names.add(m[1]);
      }
    } catch (e) {
      // 읽지 못하면 훅만
    }
    scriptNamesCache.set(dir, { at: Date.now(), names });
    return names;
  }

  /** @param {any} ls */
  function decorate(ls) {
    const out = Object.create(null);
    for (const k of Object.keys(ls)) out[k] = typeof ls[k] === 'function' ? ls[k].bind(ls) : ls[k];
    out.getSuggestionDiagnostics = (/** @type {string} */ fileName) => {
      const all = ls.getSuggestionDiagnostics(fileName);
      if (!isUijs(fileName)) return all;
      let names;
      return all.filter((/** @type {any} */ d) => {
        if (d.code === CONVERT_TO_ESM) return false;
        if (d.code !== UNUSED || !d.file || d.start == null) return true;
        const name = d.file.text.slice(d.start, d.start + d.length);
        names = names || scriptNames(fileName);
        return !names.has(name);
      });
    };
    return out;
  }

  /** @param {any} cfg */
  function setConfig(cfg) {
    config = { roots: Array.isArray(cfg && cfg.roots) ? cfg.roots.filter((/** @type {any} */ r) => r && typeof r.root === 'string' && Array.isArray(r.types)) : [] };
  }

  return {
    /** @param {any} info */
    create(info) {
      const project = info.project;
      const ps = project.projectService;
      // 플러그인이 올라오기 전에 온 configurePlugin 은 onConfigurationChanged 가 아니라 info.config 로 들어온다
      if (info.config && Array.isArray(info.config.roots)) setConfig(info.config);
      registerExtension(ps);
      projects.add(project);
      const host = info.languageServiceHost;
      if (host.__uiuxPatched) return info.languageService;
      host.__uiuxPatched = true;

      const kind = host.getScriptKind ? host.getScriptKind.bind(host) : undefined;
      host.getScriptKind = (/** @type {string} */ f) => (isUijs(f) ? ts.ScriptKind.JS : kind ? kind(f) : ts.ScriptKind.Unknown);

      const exists = (/** @type {string} */ f) => (host.fileExists ? host.fileExists(f) : ts.sys.fileExists(f));
      const literals = host.resolveModuleNameLiterals ? host.resolveModuleNameLiterals.bind(host) : undefined;
      if (literals) {
        host.resolveModuleNameLiterals = (/** @type {any[]} */ lits, /** @type {string} */ containing, /** @type {any[]} */ ...rest) =>
          literals(lits, containing, ...rest).map((/** @type {any} */ r, /** @type {number} */ i) => {
            if (r && r.resolvedModule) return r;
            const hit = resolveUijs(lits[i].text, containing, exists);
            return hit ? { resolvedModule: { resolvedFileName: hit, extension: ts.Extension.Js, isExternalLibraryImport: false } } : r;
          });
      }

      // 6. jsconfig 없는 팩: 컴파일 설정 덧씌우기
      const settings = host.getCompilationSettings.bind(host);
      host.getCompilationSettings = () => {
        const base = settings();
        return isInferred(project) && packOf(project) ? Object.assign({}, base, PACK_OPTIONS) : base;
      };
      // 5'. 추론 프로젝트는 getExternalFiles 를 프로그램 루트로 쓰지 않는다(구성 프로젝트만) → 루트 목록에 직접 붙인다
      const names = host.getScriptFileNames.bind(host);
      host.getScriptFileNames = () => {
        const base = names();
        if (!isInferred(project)) return base;
        const pack = packOf(project);
        if (!pack || hasOwnTypes(project)) return base;
        return base.concat(pack.types.map((t) => t.replace(/\\/g, '/')));
      };

      ps.logger.info('[uiux] plugin active for ' + project.getProjectName());
      return decorate(info.languageService);
    },

    /** 5. 팩 프로젝트에 타입 파일 넣기. @param {any} project */
    getExternalFiles(project) {
      const pack = packOf(project);
      if (!pack || hasOwnTypes(project)) return [];
      return pack.types;
    },

    /** extension.js 의 configurePlugin. @param {any} cfg */
    onConfigurationChanged(cfg) {
      setConfig(cfg);
      const services = new Set();
      for (const p of projects) {
        try {
          if (p.isClosed && p.isClosed()) {
            projects.delete(p);
            continue;
          }
          services.add(p.projectService);
        } catch (e) {
          projects.delete(p);
        }
      }
      for (const ps of services) {
        ps.logger.info('[uiux] configuration: ' + config.roots.length + ' pack root(s)');
        ps.reloadProjects();                                 // 넣을 타입과 설정이 바뀌었다: 프로젝트를 다시 만든다
      }
    },
  };
}

module.exports = init;

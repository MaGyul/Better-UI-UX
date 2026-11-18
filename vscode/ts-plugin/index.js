// @ts-check
'use strict';
/**
 * Better UI/UX TypeScript 서버 플러그인: `.uijs` 를 `.js` 와 똑같이 분석하게 한다(docs/editor-code-plan.md V0 결과, C1b).
 *
 * tsserver 는 모르는 확장자를 jsconfig.json 의 include 에서 빼 버리고, VS Code 는 extraFileExtensions 를 보내지 않는다. 그래서 세 가지를 한다:
 *  1. 프로젝트 서비스에 `.uijs`(JS) 확장자를 등록한다. 플러그인 create() 안에서 바로 하면 열린 파일이 추론 프로젝트에 남으므로 다음 틱으로 미룬다.
 *     다른 플러그인이 등록한 확장자는 지우지 않고 합친다.
 *  2. 열리지 않은 `.uijs`(require 대상)도 JS 로 읽게 getScriptKind 를 감싼다.
 *  3. `require('./x.uijs')` 와 확장자 없는 `require('./x')`(게임은 .js → .cjs → .uijs 순으로 찾는다)가 실제 `.uijs` 파일을 가리키게 모듈 해석을 감싼다.
 */
const path = require('path');

const EXT = '.uijs';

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

  /**
   * 해석하지 못한 상대 경로 require 를 `.uijs` 파일로.
   * @param {string} name @param {string} containing @param {(f: string) => boolean} exists
   */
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

  /** "CommonJS 파일을 ES 모듈로 바꿀 수 있다" 제안. 게임 스크립트는 require 만 되므로 .uijs 에서는 틀린 조언이다. */
  const CONVERT_TO_ESM = 80001;

  /** 언어 서비스를 감싼다(플러그인은 모든 프로젝트에 붙으므로 .uijs 파일에만 손댄다). @param {any} ls */
  function decorate(ls) {
    const out = Object.create(null);
    for (const k of Object.keys(ls)) out[k] = typeof ls[k] === 'function' ? ls[k].bind(ls) : ls[k];
    out.getSuggestionDiagnostics = (/** @type {string} */ fileName) => {
      const all = ls.getSuggestionDiagnostics(fileName);
      return isUijs(fileName) ? all.filter((/** @type {any} */ d) => d.code !== CONVERT_TO_ESM) : all;
    };
    return out;
  }

  return {
    /** @param {any} info */
    create(info) {
      const project = info.project;
      registerExtension(project.projectService);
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
      project.projectService.logger.info('[uiux] plugin active for ' + project.getProjectName());
      return decorate(info.languageService);
    },
  };
}

module.exports = init;

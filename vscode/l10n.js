// @ts-check
'use strict';
/**
 * 확장의 사용자 글 번역(code-issues 5-vscode-l10n). 글은 영어로 쓰고 {@code vscode.l10n.t} 로 넘긴다: VS Code 표시 언어가 한국어면
 * {@code l10n/bundle.l10n.ko.json} 의 번역이 나온다. 자리는 {@code {0}}, {@code {1}} …. VS Code 밖(단위 시험)에서는 영어에 값만 채운다.
 */
/** @type {any} */
let api = null;
try {
  api = require('vscode').l10n;
} catch {
  api = null;
}

/** @param {string} message @param {...(string | number | boolean)} args */
function t(message, ...args) {
  if (api) return api.t(message, ...args);
  return message.replace(/\{(\d+)\}/g, (m, i) => (Number(i) < args.length ? String(args[Number(i)]) : m));
}

module.exports = { t };

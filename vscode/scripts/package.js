// @ts-check
'use strict';
/**
 * `.vsix` 를 만든다(docs/editor-code-plan.md C2e). 먼저 `npm run types` 로 기준 타입을 types/ 에 둔 뒤(npm run package 가 함께 돌린다):
 *  1. 저장소의 LICENSE 를 확장 폴더로 복사(vsce 가 찾는다, 생성물이라 커밋하지 않는다)
 *  2. 기준 타입이 다 있는지 확인(없으면 팩 폴더만 연 사용자에게 타입이 없다)
 *  3. vsce package → better-uiux-<버전>.vsix
 *  4. 만든 .vsix 안에 TS 플러그인과 타입이 들었는지 확인(npm 의 file: 의존성이 빠지면 .uijs 분석이 통째로 안 된다)
 * 마켓/Open VSX 올리기는 하지 않는다(게시자 계정이 필요한 일이라 사람이 한다).
 */
const fs = require('fs');
const path = require('path');
const { spawnSync } = require('child_process');

const ext = path.resolve(__dirname, '..');
const pkg = JSON.parse(fs.readFileSync(path.join(ext, 'package.json'), 'utf8'));
const out = path.join(ext, `${pkg.name}-${pkg.version}.vsix`);

fs.copyFileSync(path.join(ext, '..', 'LICENSE'), path.join(ext, 'LICENSE'));
for (const f of ['uiux-dom.d.ts', 'uiux-globals.d.ts', 'uiux-modules.d.ts', 'uiux-registry.d.ts', 'uiux-css.json']) {
  if (!fs.existsSync(path.join(ext, 'types', f))) {
    console.error('기준 타입이 없습니다: types/' + f + ' — npm run types');
    process.exit(1);
  }
}

const vsce = path.join(ext, 'node_modules', '@vscode', 'vsce', 'vsce');
const r = spawnSync(process.execPath, [vsce, 'package', '--out', out], { cwd: ext, stdio: 'inherit' });
if (r.status !== 0) process.exit(r.status || 1);

// .vsix(zip) 안의 파일 이름 목록: 중앙 디렉터리를 읽는다(압축 해제 도구 없이)
const zip = fs.readFileSync(out);
const names = [];
let eocd = zip.length - 22;
while (eocd >= 0 && zip.readUInt32LE(eocd) !== 0x06054b50) eocd--;
let p = zip.readUInt32LE(eocd + 16);
const count = zip.readUInt16LE(eocd + 10);
for (let i = 0; i < count; i++) {
  const nameLen = zip.readUInt16LE(p + 28), extraLen = zip.readUInt16LE(p + 30), commentLen = zip.readUInt16LE(p + 32);
  names.push(zip.toString('utf8', p + 46, p + 46 + nameLen));
  p += 46 + nameLen + extraLen + commentLen;
}
const need = ['extension/extension.js', 'extension/node_modules/uiux-ts-plugin/index.js', 'extension/node_modules/uiux-ts-plugin/package.json',
  'extension/types/uiux-modules.d.ts', 'extension/types/uiux-css.json', 'extension/syntaxes/uicss.tmLanguage.json', 'extension/LICENSE.txt'];
const missing = need.filter((n) => !names.includes(n));
const leaked = names.filter((n) => /^extension\/(test|scripts)\/|node_modules\/@vscode\//.test(n));
if (missing.length || leaked.length) {
  console.error('.vsix 내용이 이상합니다.\n  빠짐: ' + missing.join(', ') + '\n  들어가면 안 되는 것: ' + leaked.slice(0, 10).join(', '));
  process.exit(1);
}
console.log(`${path.basename(out)}: 파일 ${names.length}개, ${(zip.length / 1024).toFixed(0)} KB — 플러그인·타입 확인`);

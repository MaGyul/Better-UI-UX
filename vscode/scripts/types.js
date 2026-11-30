// @ts-check
'use strict';
/**
 * 확장에 넣을 기준 타입(게임 없이 만든 것)을 `types/` 에 둔다: 저장소 루트에서 `./gradlew :core:baselineTypes` 를 돌리고
 * `core/build/uiux-types/*.d.ts` 를 복사한다. 게임에 연결되기 전이나 게임 설치 밖의 팩에서 쓰인다(docs/editor-code-plan.md D1).
 *
 *   npm run types              Gradle 을 돌려 새로 만든다
 *   SKIP_GRADLE=1 npm run types  이미 만든 것을 복사만
 */
const fs = require('fs');
const path = require('path');
const { spawnSync } = require('child_process');

const ext = path.resolve(__dirname, '..');
const repo = path.resolve(ext, '..');
const built = path.join(repo, 'core', 'build', 'uiux-types');
const out = path.join(ext, 'types');

if (!process.env.SKIP_GRADLE) {
  // 저장소 루트에서 상대 이름으로 부른다: 전체 경로를 shell(cmd.exe)에 넘기면 경로에 공백이 있을 때 실패했다(code-issues 8.6-10)
  // Windows 는 cmd.exe 에 상대 경로(.\gradlew.bat)로 넘긴다: 현재 폴더를 실행 파일 경로로 보지 않는 설정(NoDefaultCurrentDirectoryInExePath)에서도 찾는다
  const win = process.platform === 'win32';
  const r = win
    ? spawnSync('cmd.exe', ['/d', '/c', '.\\gradlew.bat', ':core:baselineTypes', '-q'], { cwd: repo, stdio: 'inherit' })
    : spawnSync('./gradlew', [':core:baselineTypes', '-q'], { cwd: repo, stdio: 'inherit' });
  if (r.status !== 0) {
    console.error('gradle :core:baselineTypes 실패');
    process.exit(1);
  }
}
fs.mkdirSync(out, { recursive: true });
let n = 0;
for (const f of fs.readdirSync(built)) {
  if (!f.endsWith('.d.ts') && f !== 'uiux-css.json') continue;
  fs.copyFileSync(path.join(built, f), path.join(out, f));
  n++;
}
console.log(`기준 타입 ${n}개 → ${out}`);

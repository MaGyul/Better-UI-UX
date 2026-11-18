// @ts-check
'use strict';
/**
 * 실제 VS Code 로 확장을 시험한다. 임시 폴더에 세 작업 영역 폴더를 만들고(여러 루트 작업 영역) 확장 개발 모드로 VS Code 를 띄워 test/suite 를 실행한다.
 * 사용자 설정·확장과 섞이지 않게 빈 사용자/확장 폴더를 쓴다.
 *
 *  A withconfig — 게임이 만든 jsconfig.json + 타입(C1b 경로). 확장이 타입을 또 넣지 않아야 한다(중복 선언 없음).
 *  B pack       — manifest.json 만 있는 팩 폴더(jsconfig·타입 없음). 확장에 든 기준 타입으로 검사돼야 한다(C2a).
 *  C game       — 게임 설치 안의 팩(game/uiuxpacks/gp) + game/config/better-uiux/types(모드 모듈 testmod:extra 포함). 게임이 만든 타입을 써야 한다.
 *
 *   npm test                         설치된 VS Code(있으면) 또는 내려받은 VS Code 로
 *   VSCODE_PATH=<Code.exe> npm test  이 실행 파일로
 */
const fs = require('fs');
const os = require('os');
const path = require('path');
const { runTests } = require('@vscode/test-electron');

const ext = path.resolve(__dirname, '..');

function installedCode() {
  if (process.env.VSCODE_PATH) return process.env.VSCODE_PATH;
  const candidates = process.platform === 'win32'
    ? [path.join(process.env.LOCALAPPDATA || '', 'Programs', 'Microsoft VS Code', 'Code.exe')]
    : process.platform === 'darwin'
      ? ['/Applications/Visual Studio Code.app/Contents/MacOS/Electron']
      : ['/usr/share/code/code'];
  return candidates.find((c) => fs.existsSync(c));
}

/** 게임이 만드는 것과 같은 jsconfig.json(TypesGenerator.jsconfig). */
const JSCONFIG = `// @uiux-generated 1 — test
{
  "compilerOptions": {
    "target": "es2024",
    "lib": ["es2024", "esnext.disposable"],
    "module": "commonjs",
    "allowJs": true,
    "checkJs": true,
    "noEmit": true,
    "strict": false,
    "types": []
  },
  "include": ["**/*.uijs", "**/*.js", "**/*.cjs", "types/*.d.ts"],
  "exclude": ["node_modules"]
}
`;

/** 팩 manifest: missing.uicss 는 없는 파일, colour 는 모르는 키(경고가 나야 한다). */
const MANIFEST = JSON.stringify({ format: 1, name: '{t:pack.name}', entry: 'index.uiml', styles: ['theme.uicss', 'missing.uicss'], colour: 1 }, null, 2);
/** 게임이 만든 번역 스냅샷(C 만): 바닐라 키 하나. */
const LANG_SNAPSHOT = JSON.stringify({ format: 1, locale: 'ko_kr', values: { 'menu.singleplayer': '싱글플레이' }, en_us: { 'menu.singleplayer': 'Singleplayer' } }, null, 2);

function copyDir(from, to) {
  fs.mkdirSync(to, { recursive: true });
  for (const e of fs.readdirSync(from, { withFileTypes: true })) {
    const a = path.join(from, e.name), b = path.join(to, e.name);
    if (e.isDirectory()) copyDir(a, b);
    else fs.copyFileSync(a, b);
  }
}

async function main() {
  const types = path.join(ext, 'types');
  if (!fs.existsSync(path.join(types, 'uiux-modules.d.ts'))) throw new Error('기준 타입이 없습니다. 먼저 npm run types 를 실행하세요: ' + types);
  const work = fs.mkdtempSync(path.join(os.tmpdir(), 'uiux-vscode-test-'));
  const fixture = path.join(__dirname, 'fixture');

  const a = path.join(work, 'withconfig');                   // A
  copyDir(fixture, a);
  copyDir(types, path.join(a, 'types'));
  fs.writeFileSync(path.join(a, 'jsconfig.json'), JSCONFIG);

  const b = path.join(work, 'pack');                         // B
  copyDir(fixture, b);
  fs.writeFileSync(path.join(b, 'manifest.json'), MANIFEST);

  const game = path.join(work, 'game');                      // C
  const c = path.join(game, 'uiuxpacks', 'gp');
  copyDir(fixture, c);
  fs.writeFileSync(path.join(c, 'manifest.json'), MANIFEST);
  fs.appendFileSync(path.join(c, 'shop.uijs'), "require('testmod:extra').special().toFixed();\nrequire('testmod:extra').nope();        // ERR: 게임 타입에만 있는 모듈\n");
  const gameTypes = path.join(game, 'config', 'better-uiux', 'types');
  copyDir(types, gameTypes);
  fs.appendFileSync(path.join(gameTypes, 'uiux-modules.d.ts'), '\ndeclare module "testmod:extra" {\n    export function special(): number;\n}\n');
  fs.writeFileSync(path.join(gameTypes, 'uiux-lang.json'), LANG_SNAPSHOT);

  const workspaceFile = path.join(work, 'test.code-workspace');
  fs.writeFileSync(workspaceFile, JSON.stringify({ folders: [{ path: a }, { path: b }, { path: c }] }, null, 2));
  const result = path.join(work, 'result.json');
  if (process.env.UIUX_TSLOG) {                              // 디버깅: tsserver 로그를 사용자 폴더의 logs 아래에 남긴다
    fs.mkdirSync(path.join(work, 'user', 'User'), { recursive: true });
    fs.writeFileSync(path.join(work, 'user', 'User', 'settings.json'), JSON.stringify({ 'typescript.tsserver.log': 'verbose' }));
  }

  const code = installedCode();
  console.log('VS Code:', code || '(내려받기)', '\n작업 폴더:', work);
  const extensionsDir = path.join(work, 'extensions');
  // UIUX_VSIX=<파일>: 만든 .vsix 를 빈 확장 폴더에 설치해 그것으로 시험한다(개발 폴더 대신). 개발 경로에는 빈 확장을 둔다.
  const vsix = process.env.UIUX_VSIX || (process.argv.includes('--vsix') ? path.join(ext, `${require('../package.json').name}-${require('../package.json').version}.vsix`) : undefined);
  if (vsix) {
    if (!code) throw new Error('.vsix 시험은 설치된 VS Code 가 필요합니다(VSCODE_PATH)');
    // code.cmd 를 셸로 부르면 공백 든 경로가 깨진다: 안의 실행 파일과 cli.js 를 직접(ELECTRON_RUN_AS_NODE) 부른다
    const dir = path.dirname(code);
    const cliJs = [path.join(dir, 'resources', 'app', 'out', 'cli.js'),
      ...fs.readdirSync(dir).map((d) => path.join(dir, d, 'resources', 'app', 'out', 'cli.js'))].find((f) => fs.existsSync(f));
    if (!cliJs) throw new Error('VS Code 의 cli.js 를 찾지 못했습니다: ' + dir);
    const r = require('child_process').spawnSync(code, [cliJs, '--install-extension', path.resolve(vsix), '--extensions-dir', extensionsDir, '--force'],
      { encoding: 'utf8', env: Object.assign({}, process.env, { ELECTRON_RUN_AS_NODE: '1' }) });
    console.log((r.stdout || '') + (r.stderr || ''));
    if (r.status !== 0) throw new Error('.vsix 설치 실패');
  }
  try {
    await runTests({
      vscodeExecutablePath: code,
      extensionDevelopmentPath: vsix ? path.join(__dirname, 'devstub') : ext,
      extensionTestsPath: path.join(__dirname, 'suite', 'index.js'),
      extensionTestsEnv: { UIUX_TEST_RESULT: result, UIUX_TEST_A: a, UIUX_TEST_B: b, UIUX_TEST_C: c, UIUX_TEST_GAME_TYPES: gameTypes,
        BETTERUIUX_BRIDGE_DIR: path.join(work, 'bridges') },   // 찾기 폴더: 사용자 홈 대신 시험 폴더
      launchArgs: [workspaceFile, ...(vsix ? [] : ['--disable-extensions']), '--skip-welcome', '--skip-release-notes', '--disable-workspace-trust',
        '--user-data-dir', path.join(work, 'user'), '--extensions-dir', extensionsDir],
    });
  } finally {
    if (fs.existsSync(result)) console.log(fs.readFileSync(result, 'utf8'));
  }
}

main().catch((e) => {
  console.error('실패:', e && e.message ? e.message : e);
  process.exit(1);
});

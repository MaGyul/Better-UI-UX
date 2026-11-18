// @ts-check
'use strict';
/**
 * 실제 VS Code 로 확장을 시험한다: 시험 폴더(fixture + 기준 타입 + jsconfig)를 임시 폴더에 만들고, 확장 개발 모드로 VS Code 를 띄워
 * test/suite 를 실행한다. 사용자 설정·확장과 섞이지 않게 빈 사용자/확장 폴더를 쓴다.
 *
 *   npm test                         설치된 VS Code(있으면) 또는 내려받은 VS Code 로
 *   VSCODE_PATH=<Code.exe> npm test  이 실행 파일로
 *
 * 기준 타입은 `./gradlew :core:baselineTypes` 가 만든 core/build/uiux-types 를 쓴다(없으면 먼저 만들라고 알린다).
 */
const fs = require('fs');
const os = require('os');
const path = require('path');
const { runTests } = require('@vscode/test-electron');

const ext = path.resolve(__dirname, '..');
const repo = path.resolve(ext, '..');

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

function copyDir(from, to) {
  fs.mkdirSync(to, { recursive: true });
  for (const e of fs.readdirSync(from, { withFileTypes: true })) {
    const a = path.join(from, e.name), b = path.join(to, e.name);
    if (e.isDirectory()) copyDir(a, b);
    else fs.copyFileSync(a, b);
  }
}

async function main() {
  const types = path.join(repo, 'core', 'build', 'uiux-types');
  if (!fs.existsSync(path.join(types, 'uiux-modules.d.ts'))) {
    throw new Error('기준 타입이 없습니다. 먼저 ./gradlew :core:baselineTypes 를 실행하세요: ' + types);
  }
  const work = fs.mkdtempSync(path.join(os.tmpdir(), 'uiux-vscode-test-'));
  const workspace = path.join(work, 'pack');
  copyDir(path.join(__dirname, 'fixture'), workspace);
  copyDir(types, path.join(workspace, 'types'));
  fs.writeFileSync(path.join(workspace, 'jsconfig.json'), JSCONFIG);
  const result = path.join(work, 'result.json');

  const code = installedCode();
  console.log('VS Code:', code || '(내려받기)', '\n작업 폴더:', workspace);
  try {
    await runTests({
      vscodeExecutablePath: code,
      extensionDevelopmentPath: ext,
      extensionTestsPath: path.join(__dirname, 'suite', 'index.js'),
      extensionTestsEnv: { UIUX_TEST_RESULT: result, UIUX_TEST_WORKSPACE: workspace },
      launchArgs: [workspace, '--disable-extensions', '--skip-welcome', '--skip-release-notes', '--disable-workspace-trust',
        '--user-data-dir', path.join(work, 'user'), '--extensions-dir', path.join(work, 'extensions')],
    });
  } finally {
    if (fs.existsSync(result)) console.log(fs.readFileSync(result, 'utf8'));
  }
}

main().catch((e) => {
  console.error('실패:', e && e.message ? e.message : e);
  process.exit(1);
});

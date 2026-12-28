// 스타일 가이드 E2E(`playwright.config.ts`)가 보는 화면을 개발 모드 번들로 만들고 내준다.
//
//   node scripts/e2e-styleguide.js build          번들만 만든다(`npm run e2e:bundle`, check-all의 준비 단계)
//   node scripts/e2e-styleguide.js serve <포트>   번들을 만든 뒤 `vite preview`로 내준다(E2E의 webServer)
//
// 번들은 개발 서버와 같은 개발 모드다: NODE_ENV=development와 `--mode development`라서 React 개발 빌드, StrictMode,
// `import.meta.env.DEV`가 개발 서버와 같다. 최소화는 끄고 소스맵을 켠다(실패한 추적에서 소스 위치가 보이게). 만든 뒤 React가
// 개발 빌드로 들어갔는지 확인하고, 아니면 실패한다. 개발 서버는 화면을 열 때마다 수백 개 모듈을 하나씩 보내 컨테이너
// 안의 브라우저로 돌리는 E2E가 느려지므로 쓰지 않는다.
//
// 낡은 번들 막기: `serve`는 KASL_E2E_SKIP_BUILD=1일 때만 만들기를 건너뛰고 `build`가 만든 폴더를 내준다. 그때도 번들이
// 지금 소스로 만든 것인지 입력의 해시로 확인하고, 다르면 내주지 않고 실패한다(소스를 고친 뒤 만들지 않고 돌려 낡은 화면으로
// 통과하는 길이 없게). check-all은 준비 단계가 `build`로 한 번 만들고 단계에는 KASL_E2E_SKIP_BUILD=1을 준다: 같은 때에 도는
// 두 E2E가 서로가 만드는 도중의 폴더를 읽지 않게 한다. KASL_E2E_SKIP_BUILD 없이 돌리면 실행마다 자기 폴더(`run-<pid>`)에 만들어
// 내준다: 손으로 돌린 실행이 check-all이 내주는 폴더를 비우거나 다른 실행의 폴더를 덮어쓰지 않게. 끝난 실행의 폴더는 다음
// 실행이 지운다(Playwright가 webServer를 강제로 끝내 스스로 지울 틈이 없다).
import { createHash } from 'node:crypto';
import { existsSync, readdirSync, readFileSync, rmSync, statSync, writeFileSync } from 'node:fs';
import path from 'node:path';

const packageDir = path.resolve(import.meta.dirname, '..');
const configFile = path.join(packageDir, 'styleguide/vite.config.ts');
// 출력 폴더는 저장소 루트의 `build/styleguide-e2e` 아래다. `prepared`는 `build`가 만들고 KASL_E2E_SKIP_BUILD=1인 실행이 읽는다
const bundlesDir = path.resolve(packageDir, '../../../build/styleguide-e2e');
const preparedDir = path.join(bundlesDir, 'prepared');
const stampName = '.e2e-bundle.json';

/** 번들을 바꾸는 입력. 폴더는 아래 파일을 모두 본다(출력 폴더 제외) */
const INPUT_DIRS = ['src', 'styleguide', 'styles', 'assets'];
const INPUT_FILES = [
  'package.json',
  'tsconfig.json',
  '../kasl-config/tsconfig.base.json',
  'scripts/e2e-styleguide.js',
  '../../package-lock.json',
];

/** 입력 파일의 경로와 내용으로 만든 해시. 파일을 더하거나 지워도 바뀐다 */
function inputHash() {
  const files = [];
  const walk = (relative) => {
    const absolute = path.join(packageDir, relative);
    for (const entry of readdirSync(absolute, { withFileTypes: true })) {
      const child = path.join(relative, entry.name);
      if (entry.name === 'node_modules') {
        continue;
      }
      if (entry.isDirectory()) {
        walk(child);
      } else if (entry.isFile()) {
        files.push(child);
      }
    }
  };
  for (const dir of INPUT_DIRS) {
    walk(dir);
  }
  files.push(...INPUT_FILES);
  files.sort();
  const hash = createHash('sha256');
  for (const file of files) {
    const absolute = path.join(packageDir, file);
    hash.update(`${file.split(path.sep).join('/')}\0`);
    hash.update(statSync(absolute).isFile() ? readFileSync(absolute) : Buffer.alloc(0));
    hash.update('\0');
  }
  return hash.digest('hex');
}

/**
 * 번들 안에 React 개발 빌드가 들어갔는지 본다. 최소화를 끈 번들은 모듈마다 원래 경로를 주석으로 남긴다. NODE_ENV가 어긋나면
 * 운영 빌드(`.production.js`)가 들어가 StrictMode의 이중 실행과 경고가 사라진 채 테스트가 돈다
 */
function checkReactDevelopment(outDir) {
  const assets = path.join(outDir, 'assets');
  const code = readdirSync(assets)
    .filter((name) => name.endsWith('.js'))
    .map((name) => readFileSync(path.join(assets, name), 'utf8'))
    .join('\n');
  if (
    !code.includes('react-dom-client.development.js') ||
    code.includes('react-dom-client.production')
  ) {
    console.error(
      `스타일 가이드 E2E 번들에 React 개발 빌드가 들어가지 않았습니다(${outDir}). NODE_ENV=development로 만들어야 합니다`,
    );
    process.exit(1);
  }
}

async function buildBundle(outDir) {
  // Vite와 플러그인이 불러올 때 NODE_ENV를 읽을 수 있으므로 가져오기 전에 정한다
  process.env['NODE_ENV'] = 'development';
  const hash = inputHash();
  const { build } = await import('vite');
  await build({
    configFile,
    mode: 'development',
    logLevel: 'warn',
    build: {
      outDir,
      emptyOutDir: true,
      minify: false,
      cssMinify: false,
      sourcemap: true,
      reportCompressedSize: false,
    },
  });
  checkReactDevelopment(outDir);
  // 다 만든 뒤에만 표시를 쓴다(만들다 끊기면 표시가 없어 KASL_E2E_SKIP_BUILD=1인 실행이 거부한다)
  writeFileSync(
    path.join(outDir, stampName),
    `${JSON.stringify({ mode: 'development', inputs: hash })}\n`,
  );
}

/** KASL_E2E_SKIP_BUILD=1일 때 준비된 번들이 지금 소스로 만든 것인지 본다. 아니면 까닭을 알리고 끝낸다(1) */
function checkPrepared() {
  const remedy =
    '`npm run e2e:bundle -w @isaacwell/kasl`로 만들거나 KASL_E2E_SKIP_BUILD 없이 돌리세요. ' +
    'check-all 도중 소스를 고쳤다면 다시 돌리세요(또는 `npm run e2e:bundle -w @isaacwell/kasl`)';
  const stampFile = path.join(preparedDir, stampName);
  let problem;
  if (!existsSync(stampFile)) {
    problem = '스타일 가이드 E2E 번들이 없습니다';
  } else {
    const stamp = JSON.parse(readFileSync(stampFile, 'utf8'));
    if (stamp.mode !== 'development' || stamp.inputs !== inputHash()) {
      problem = '스타일 가이드 E2E 번들이 지금 소스로 만든 것이 아닙니다';
    }
  }
  if (problem !== undefined) {
    console.error(`KASL_E2E_SKIP_BUILD=1인데 ${problem}. ${remedy}`);
    process.exit(1);
  }
}

/** 끝난 실행(프로세스가 없는 pid)의 `run-<pid>` 폴더를 지운다 */
function removeFinishedRuns() {
  if (!existsSync(bundlesDir)) {
    return;
  }
  for (const name of readdirSync(bundlesDir)) {
    const match = /^run-(\d+)$/.exec(name);
    if (match === null || isRunning(Number(match[1]))) {
      continue;
    }
    rmSync(path.join(bundlesDir, name), { recursive: true, force: true });
  }
}

function isRunning(pid) {
  try {
    process.kill(pid, 0);
    return true;
  } catch (error) {
    // 권한이 없으면(EPERM) 다른 사용자의 살아 있는 프로세스다
    return error.code === 'EPERM';
  }
}

async function serve(port) {
  let outDir;
  if (process.env['KASL_E2E_SKIP_BUILD'] === '1') {
    checkPrepared();
    outDir = preparedDir;
  } else {
    removeFinishedRuns();
    outDir = path.join(bundlesDir, `run-${process.pid}`);
    await buildBundle(outDir);
  }
  const { preview } = await import('vite');
  const server = await preview({
    configFile,
    mode: 'development',
    build: { outDir },
    preview: { port, strictPort: true },
  });
  server.printUrls();
}

const [command, portArgument] = process.argv.slice(2);
if (command === 'build') {
  await buildBundle(preparedDir);
} else if (command === 'serve' && /^\d+$/.test(portArgument ?? '')) {
  await serve(Number(portArgument));
} else {
  console.error('사용법: node scripts/e2e-styleguide.js build | serve <포트>');
  process.exit(2);
}

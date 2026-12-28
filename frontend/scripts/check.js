// `npm run check`: 코어 패키지를 빌드한 뒤 나머지 검사를 메모리에 맞춰 함께 돌린다.
//
//   npm run check                    `build` → 아래 부분을 예산 안에서 함께 → 부분마다 결과와 시간, 하나라도 실패하면 1
//   KASL_CHECK_JOBS=1 npm run check  부분을 하나씩 차례로. N이면 메모리를 보지 않고 N개까지 함께 돌린다(백엔드의
//                                    `KASL_TEST_JVMS`와 같다). 예상 메모리 합이 예산을 넘으면 경고 줄을 찍는다
//
// `build`(코어의 타입 검사, dist, 색 대비)는 먼저 혼자 돈다. 뒤의 부분이 그 결과(dist)를 읽기 때문이다: 단위 테스트는 빌드된
// 패키지로 사이트를 빌드해 보고, 데모 검사와 ESLint는 dist의 타입(`.d.ts`)을 읽는다.
//
// 그 뒤의 부분은 서로의 결과를 읽지 않고 같은 파일을 쓰지 않아 함께 돌 수 있다. 린트 셋(ESLint, Prettier, stylelint)은 읽기만
// 하고, 단위 테스트가 잠시 두는 복사본은 git과 린트가 무시하는 `packages/kasl/build/` 아래에 있다. Vitest의 모듈
// 캐시(`node_modules/.vitest-cache`)는 코어와 데모가 함께 쓰지만, Vitest가 여러 프로세스를 전제로 원자적으로 쓴다.
// 사이트용 API 목록(`list:exports`)은 소스를 읽고 저장소 루트의 `scripts/public-api/frontend.txt`만 쓴다. 부분은 package.json의 스크립트 그대로라 하나씩 따로 돌려도(`npm run lint:eslint` 등) 같다.
//
// 예산 (백엔드 테스트 JVM의 `TestJvms`와 같은 방식): 빌드가 끝난 뒤 이 PC의 쓸 수 있는 메모리를 재고, 남길 몫
// ([RESERVE_MB])을 뺀 만큼을 부분들의 예상 최고 메모리([partMemoryMb])로 나눠 쓴다. 부분은 차례대로, 도는 부분의 예상
// 합에 더해도 예산 안이면 시작하고, 아니면 앞의 것이 끝나기를 기다린다(도는 부분이 없으면 예산을 넘어도 하나는 시작한다).
// 동시에 도는 수는 CPU 수를 넘지 않는다. 메모리가 적은 PC에서는 하나씩 돈다. 쓸 수 있는 메모리는 kasl-devtools의
// `HostResources`와 같은 값이다(리눅스 `MemAvailable`, macOS `vm_stat`의 free + inactive + speculative + purgeable,
// Windows 사용 가능 메모리, 읽지 못하면 전체의 절반). 리눅스에서는 여기에 더해 cgroup의 메모리 한도(컨테이너, systemd
// 단위)도 본다(`process.availableMemory()`). 정한 예산과 그 이유를 한 줄로 알린다.
//
// 중단(Ctrl+C, TERM): 받은 신호를 부분의 프로세스 트리 전체에 보낸다. POSIX는 부분을 자기 프로세스 그룹으로 띄워 그룹에
// 보내고, Windows는 신호가 없어 `taskkill /T /F`로 트리를 끝낸다(npm만 끝내면 그 아래의 ESLint·Vitest가 남는다).
//
// 부분의 출력은 모았다가 그 부분이 끝날 때 통째로 찍는다(여러 부분의 줄이 섞이지 않게). `./kasl-repo build frontend`와
// `./kasl-repo check all`의 frontend 단계도 이 스크립트(`npm run check`)를 부른다.
import { execFileSync, spawn } from 'node:child_process';
import os from 'node:os';
import path from 'node:path';
import { pathToFileURL } from 'node:url';

/** 먼저 혼자 도는 스크립트 */
export const BUILD = 'build';

/** 빌드 뒤에 함께 도는 스크립트. 요약의 순서다 */
export const PARTS = [
  'lint:eslint',
  'lint:prettier',
  'lint:css',
  'test:only',
  'check:demo',
  'list:exports',
];

/**
 * 부분을 동시에 몇 개까지 돌릴지 정하는 환경 변수(백엔드의 `KASL_TEST_JVMS`와 같은 관례: 정한 수 그대로, 메모리는 보지
 * 않는다). 1이면 차례로. `./kasl-repo check all --jobs 1`도 frontend 단계에 1을 준다
 */
export const JOBS_ENV = 'KASL_CHECK_JOBS';

/** 예산을 잴 때 이 PC에 남겨 두는 메모리(MB): OS, 편집기, 이 스크립트와 하위 npm */
export const RESERVE_MB = 1024;

/**
 * 부분의 예상 최고 메모리(MB). 리눅스(CPU 12)에서 부분을 혼자 돌려 잰 프로세스 트리의 RSS 합 최고치를 올림한 값이다.
 * `test:only`는 Vitest가 CPU 수에 맞춰 worker(하나에 약 400MB)를 띄우므로 CPU 수에 비례한다. 모르는 스크립트는 1GB로 본다.
 *
 * @param {string} script
 * @param {number} cpus
 */
export function partMemoryMb(script, cpus) {
  switch (script) {
    case 'lint:eslint':
      return 3800;
    case 'lint:prettier':
      return 800;
    case 'lint:css':
      return 300;
    case 'test:only':
      return 600 + 400 * Math.max(1, cpus - 1);
    case 'check:demo':
      return 2200;
    case 'list:exports':
      return 600;
    default:
      return 1024;
  }
}

/**
 * @typedef {{ jobs: number, memoryMb: number, line: string }} Plan
 *   jobs: 동시에 도는 부분 수의 상한, memoryMb: 도는 부분의 예상 메모리 합의 상한(지정한 값이면 무한)
 */

/**
 * 예산을 정한다. 환경 변수 [JOBS_ENV]가 있으면 그 값이 먼저다(메모리는 보지 않는다). 그 수로 실제 실행 차례를 따라 간
 * 예상 메모리 합의 최대치([peakMemory])가 예산(쓸 수 있는 메모리 − [RESERVE_MB])을 넘으면 알림 줄 앞에
 * 경고 줄을 붙인다: 정한 값은 따르되 메모리가 모자랄 수 있음을 기록에 남긴다.
 *
 * @param {{ cpus: number, availableMb: number, source: string, env: NodeJS.ProcessEnv, needs: number[] }} input
 *   needs: 함께 돌 부분들의 예상 메모리(MB)
 * @returns {Plan}
 */
export function plan({ cpus, availableMb, source, env, needs }) {
  const requested = env[JOBS_ENV];
  const change = `바꾸려면 ${JOBS_ENV}=N, 1이면 차례로`;
  if (requested !== undefined && requested.trim() !== '') {
    const jobs = Number(requested.trim());
    if (!Number.isInteger(jobs) || jobs < 1) {
      throw new Error(`${JOBS_ENV}에는 1 이상의 정수를 지정하세요: ${requested}`);
    }
    const line = `== 함께 도는 부분: ${jobs === 1 ? '하나씩 차례로' : `${jobs}개까지`}(지정한 값 ${JOBS_ENV}=${jobs})`;
    const budgetMb = Math.max(0, availableMb - RESERVE_MB);
    const peak = peakMemory(needs, jobs);
    if (peak <= budgetMb) {
      return { jobs, memoryMb: Number.POSITIVE_INFINITY, line };
    }
    return {
      jobs,
      memoryMb: Number.POSITIVE_INFINITY,
      line:
        `== 경고: ${JOBS_ENV}=${jobs}로 함께 도는 부분의 예상 최대 약 ${peak}MB > 예산 ${budgetMb}MB` +
        `(쓸 수 있는 메모리 ${availableMb}MB(${source}) − 남길 몫 ${RESERVE_MB}MB). 메모리가 모자라면 부분이 느려지거나 ` +
        `거짓으로 실패할 수 있습니다. 지정한 값대로 돌립니다\n${line}`,
    };
  }
  const memoryMb = Math.max(0, availableMb - RESERVE_MB);
  const jobs = Math.max(1, Math.min(cpus, needs.length));
  const total = needs.reduce((sum, need) => sum + need, 0);
  const why = `CPU ${cpus}, 쓸 수 있는 메모리 ${availableMb}MB(${source}) − 남길 몫 ${RESERVE_MB}MB = 예산 ${memoryMb}MB, 모두 함께면 약 ${total}MB`;
  const most = mostTogether(needs, { jobs, memoryMb, line: '' });
  const how =
    most >= needs.length
      ? '모두 함께'
      : most <= 1
        ? '메모리가 적어 하나씩 차례로'
        : `${most}개까지 함께, 넘치는 것은 앞의 것이 끝난 뒤에`;
  return { jobs, memoryMb, line: `== 함께 도는 부분: ${how}(${why}. ${change})` };
}

/**
 * 메모리를 보지 않고 `jobs`개까지 함께 돌릴 때 함께 도는 부분의 예상 메모리 합의 최대치(MB). 실제 실행과 같은 [pick]의
 * 차례를 따라 간다(부분이 시작한 차례로 끝난다고 본다). 정한 수([JOBS_ENV])가 예산을 넘는지 알릴 때 쓴다.
 *
 * @param {number[]} needs
 * @param {number} jobs
 */
export function peakMemory(needs, jobs) {
  const budget = { jobs, memoryMb: Number.POSITIVE_INFINITY, line: '' };
  let waiting = needs.map((_, index) => index);
  /** @type {number[]} */
  const running = [];
  let peak = 0;
  while (waiting.length > 0) {
    const start = pick(
      waiting.map((index) => needs[index]),
      running.map((index) => needs[index]),
      budget,
    ).map((position) => waiting[position]);
    running.push(...start);
    waiting = waiting.filter((index) => !start.includes(index));
    peak = Math.max(
      peak,
      running.reduce((sum, index) => sum + needs[index], 0),
    );
    running.shift();
  }
  return peak;
}

/**
 * 이 예산으로 가장 많이 함께 도는 부분 수(부분이 시작한 차례로 끝난다고 보고 [pick]을 따라 간다). 알림 줄에만 쓴다.
 *
 * @param {number[]} needs
 * @param {Plan} budget
 */
export function mostTogether(needs, budget) {
  let waiting = needs.map((_, index) => index);
  /** @type {number[]} */
  const running = [];
  let most = 0;
  while (waiting.length > 0) {
    const start = pick(
      waiting.map((index) => needs[index]),
      running.map((index) => needs[index]),
      budget,
    ).map((position) => waiting[position]);
    running.push(...start);
    waiting = waiting.filter((index) => !start.includes(index));
    most = Math.max(most, running.length);
    running.shift();
  }
  return most;
}

/**
 * 지금 시작할 부분들(기다리는 차례대로). 도는 부분 수가 상한보다 작고 예상 메모리 합이 예산 안이면 시작한다. 도는 부분이
 * 없으면 예산을 넘어도 맨 앞 하나는 시작한다.
 *
 * @param {number[]} waiting 기다리는 부분의 예상 메모리
 * @param {number[]} running 도는 부분의 예상 메모리
 * @param {Plan} budget
 * @returns {number[]} 시작할 부분의 `waiting` 안 위치
 */
export function pick(waiting, running, budget) {
  let count = running.length;
  let used = running.reduce((sum, need) => sum + need, 0);
  /** @type {number[]} */
  const start = [];
  waiting.forEach((need, index) => {
    if (count >= budget.jobs) return;
    if (count === 0 || used + need <= budget.memoryMb) {
      start.push(index);
      count += 1;
      used += need;
    }
  });
  return start;
}

/**
 * 이 PC의 쓸 수 있는 메모리(MB)와 그 출처. `HostResources`와 같은 값이고, 리눅스에서는 cgroup 한도 안의 남은 메모리가
 * 더 작으면 그것을 쓴다.
 *
 * `process.availableMemory()`(libuv `uv_get_available_memory`)는 cgroup 한도가 있으면 한도 − 쓴 양을, 없으면
 * `os.freemem()`과 같은 값을 준다. 그 값과 `os.freemem()`(`MemAvailable`) 가운데 작은 쪽을 고른다: 한도가
 * PC의 남은 메모리보다 커도 PC의 값을 넘지 않는다.
 * macOS는 libuv가 free 페이지만 세어 너무 작으므로 `vm_stat`을, Windows는 같은 값(사용 가능 메모리)을 쓴다.
 *
 * @param {{ platform?: string, freemem?: () => number, totalmem?: () => number, available?: (() => number) | null, vmStat?: () => string }} [host]
 *   테스트가 바꿔 끼운다. `available: null`은 그 함수가 없는 Node를 흉내 낸다(undefined는 기본값이 들어가 이 PC의 값을 읽는다)
 * @returns {{ availableMb: number, source: string }}
 */
export function availableMemory({
  platform = process.platform,
  freemem = os.freemem,
  totalmem = os.totalmem,
  available = typeof process.availableMemory === 'function'
    ? () => process.availableMemory()
    : null,
  vmStat = () => execFileSync('vm_stat', { encoding: 'utf8' }),
} = {}) {
  const mb = (/** @type {number} */ bytes) => Math.floor(bytes / 1024 / 1024);
  if (platform === 'darwin') {
    try {
      const pages = vmStatAvailableBytes(vmStat());
      if (pages !== undefined) {
        return { availableMb: mb(Math.min(pages, totalmem())), source: 'vm_stat' };
      }
    } catch {
      // 아래의 절반으로
    }
    return { availableMb: mb(totalmem() / 2), source: 'vm_stat을 읽지 못해 전체 메모리의 절반' };
  }
  const free = freemem();
  if (free > 0) {
    // 리눅스는 libuv가 MemAvailable을, Windows는 사용 가능 메모리(ullAvailPhys)를 준다
    const source = platform === 'win32' ? 'Windows 사용 가능 메모리' : 'MemAvailable';
    const bounded = platform === 'linux' && available !== null ? available() : 0;
    if (bounded > 0 && bounded < free) {
      return {
        availableMb: mb(bounded),
        source: `cgroup 한도 안의 남은 메모리, ${source}보다 작음`,
      };
    }
    return { availableMb: mb(free), source };
  }
  return { availableMb: mb(totalmem() / 2), source: '읽지 못해 전체 메모리의 절반' };
}

/**
 * `vm_stat` 출력에서 free + inactive + speculative + purgeable 페이지의 바이트. 읽지 못하면 undefined.
 *
 * @param {string} text
 */
export function vmStatAvailableBytes(text) {
  const size = /page size of (\d+) bytes/.exec(text);
  if (!size) return undefined;
  let pages = 0;
  let free = false;
  for (const match of text.matchAll(/^Pages ([a-z ]+):\s+(\d+)\.?\s*$/gm)) {
    const name = match[1].trim();
    if (['free', 'inactive', 'speculative', 'purgeable'].includes(name)) {
      pages += Number(match[2]);
      free ||= name === 'free';
    }
  }
  return free ? pages * Number(size[1]) : undefined;
}

const SIGNALS = /** @type {const} */ (['SIGINT', 'SIGTERM', 'SIGHUP']);
const SIGNAL_NUMBERS = { SIGHUP: 1, SIGINT: 2, SIGTERM: 15 };

/**
 * 부분의 프로세스 트리 전체를 끝낸다. POSIX는 부분을 자기 프로세스 그룹으로 띄웠으므로([runPart]) 그룹에 신호를 보낸다(npm이
 * 넘기지 못한 손자 프로세스까지 닿는다). Windows는 신호가 없고 `child.kill`은 npm만 끝내므로 `taskkill /T /F`로 트리를
 * 끝낸다. 그룹에 보내지 못하면(이미 끝났거나 그룹이 아니다) 그 프로세스에만 보낸다.
 *
 * @param {import('node:child_process').ChildProcess} child
 * @param {NodeJS.Signals} signal
 * @param {{ platform?: string, run?: (command: string, args: string[], fallback: () => void) => void, killGroup?: (pid: number, signal: NodeJS.Signals) => void }} [host]
 *   테스트가 바꿔 끼운다
 */
export function killTree(
  child,
  signal,
  {
    platform = process.platform,
    run = (command, args, fallback) => {
      // taskkill을 띄우지 못하면 npm만이라도 끝낸다
      spawn(command, args, { stdio: 'ignore', windowsHide: true }).on('error', fallback);
    },
    killGroup = (pid, groupSignal) => process.kill(-pid, groupSignal),
  } = {},
) {
  const pid = child.pid;
  if (pid === undefined) return;
  if (platform === 'win32') {
    run('taskkill', ['/T', '/F', '/PID', String(pid)], () => child.kill(signal));
    return;
  }
  try {
    killGroup(pid, signal);
  } catch {
    child.kill(signal);
  }
}

/**
 * npm 스크립트를 부르는 명령. `npm run`이 이 스크립트를 띄웠으면 그 npm(`npm_execpath`)을 지금 Node로 부른다(셸을
 * 거치지 않아 Windows에서도 같다). 아니면 PATH의 npm을 부른다(Windows는 `npm.cmd`라 셸을 거친다).
 *
 * @param {string} script
 * @param {NodeJS.ProcessEnv} env
 * @param {string} platform
 * @returns {{ command: string, args: string[], shell: boolean }}
 */
export function npmCommand(script, env = process.env, platform = process.platform) {
  const npmCli = env.npm_execpath;
  if (npmCli !== undefined && /\.c?js$/.test(npmCli)) {
    return { command: process.execPath, args: [npmCli, 'run', script], shell: false };
  }
  return { command: 'npm', args: ['run', script], shell: platform === 'win32' };
}

/**
 * @typedef {{ name: string, command: string, args: string[], shell?: boolean, memoryMb?: number }} Part
 * @typedef {{ name: string, code: number, seconds: number, output: string, notRun?: boolean }} Result
 */

/**
 * 부분 하나를 돌린다. `capture`면 표준 출력·오류를 모아 결과에 담고, 아니면 이 프로세스의 것을 그대로 쓴다.
 *
 * @param {Part} part
 * @param {{ cwd: string, env: NodeJS.ProcessEnv, capture: boolean, children: Set<import('node:child_process').ChildProcess> }} options
 * @returns {Promise<Result>}
 */
export function runPart(part, { cwd, env, capture, children }) {
  const started = performance.now();
  return new Promise((resolve) => {
    /** @type {Buffer[]} */
    const chunks = [];
    const child = spawn(part.command, part.args, {
      cwd,
      env,
      shell: part.shell ?? false,
      stdio: capture ? ['ignore', 'pipe', 'pipe'] : 'inherit',
      // POSIX: 자기 프로세스 그룹으로 띄워 중단 때 트리 전체에 신호를 보낸다([killTree]). 터미널의 Ctrl+C는 이 스크립트만
      // 받고 이 스크립트가 넘긴다. Windows의 detached는 새 콘솔을 여는 뜻이라 쓰지 않는다
      detached: process.platform !== 'win32',
    });
    children.add(child);
    child.stdout?.on('data', (chunk) => chunks.push(chunk));
    child.stderr?.on('data', (chunk) => chunks.push(chunk));
    let done = false;
    /** @param {number} code @param {string} extra */
    const finish = (code, extra) => {
      if (done) return;
      done = true;
      children.delete(child);
      resolve({
        name: part.name,
        code,
        seconds: (performance.now() - started) / 1000,
        output: Buffer.concat(chunks).toString('utf8') + extra,
      });
    };
    child.on('error', (error) => finish(1, `\n시작하지 못했습니다: ${error.message}\n`));
    child.on('close', (code, signal) =>
      finish(
        code ?? 128 + (SIGNAL_NUMBERS[/** @type {keyof typeof SIGNAL_NUMBERS} */ (signal)] ?? 9),
        '',
      ),
    );
  });
}

/** @param {number} seconds */
const formatSeconds = (seconds) => `${seconds.toFixed(1)}초`;

/** @param {Result} result */
const verdict = (result) =>
  result.notRun
    ? '돌리지 않음(중단)'
    : result.code === 0
      ? '통과'
      : `실패(종료 코드 ${result.code})`;

/**
 * 부분 하나가 끝났을 때 찍는 글: 머리 줄과 모은 출력.
 *
 * @param {Result} result
 */
export function partReport(result) {
  const head = `──── ${result.name} ${verdict(result)}, ${formatSeconds(result.seconds)} ────`;
  const body =
    result.output.endsWith('\n') || result.output === '' ? result.output : `${result.output}\n`;
  return `\n${head}\n${body}`;
}

/**
 * 끝의 요약: 부분마다 결과와 시간, 실패한 부분의 이름.
 *
 * @param {Result[]} results 요약의 순서대로
 * @param {number} wallSeconds 전체 시간
 * @returns {string[]}
 */
export function summary(results, wallSeconds) {
  const width = Math.max(...results.map((result) => result.name.length));
  const lines = ['', '== npm run check 요약'];
  for (const result of results) {
    lines.push(
      `  ${result.name.padEnd(width)}  ${formatSeconds(result.seconds).padStart(7)}  ${verdict(result)}`,
    );
  }
  const failed = results.filter((result) => result.code !== 0).map((result) => result.name);
  lines.push(`  ${'전체'.padEnd(width - 2)}  ${formatSeconds(wallSeconds).padStart(7)}`);
  lines.push(
    failed.length === 0
      ? 'npm run check 통과'
      : `npm run check 실패: ${failed.join(', ')} (출력은 위의 "──── <부분> 실패" 아래에 있습니다)`,
  );
  return lines;
}

/**
 * 빌드를 돌리고 통과하면 부분들을 예산 안에서 함께 돌린다. 끝난 부분은 바로 `write`로 찍는다.
 *
 * @param {Part} build
 * @param {Part[]} parts
 * @param {{ cwd: string, env: NodeJS.ProcessEnv, write: (text: string) => void, budget: () => Plan, stopped?: () => boolean, children?: Set<import('node:child_process').ChildProcess> }} options
 *   budget: 빌드가 끝난 뒤에 부른다(빌드가 쓰던 메모리가 풀린 뒤에 잰다). stopped가 참이면(중단 신호) 더 시작하지 않는다
 * @returns {Promise<{ results: Result[], code: number }>} 결과(빌드, 그 뒤 부분의 순서)와 종료 코드
 */
export async function runCheck(
  build,
  parts,
  { cwd, env, write, budget, stopped = () => false, children = new Set() },
) {
  const started = performance.now();
  const built = await runPart(build, { cwd, env, capture: false, children });
  if (built.code !== 0) {
    const lines = summary([built], (performance.now() - started) / 1000);
    lines.splice(-1, 1, `npm run check 실패: ${build.name} (뒤의 검사는 돌리지 않았습니다)`);
    write(`${lines.join('\n')}\n`);
    return { results: [built], code: built.code };
  }
  const chosen = budget();
  write(
    `\n${chosen.line}\n== 돌립니다: ${parts.map((part) => part.name).join(', ')} (출력은 끝난 차례로 찍습니다)\n`,
  );
  const need = (/** @type {Part} */ part) => part.memoryMb ?? 0;
  /** @type {(Result | undefined)[]} */
  const results = parts.map(() => undefined);
  /** @type {number[]} */
  let waiting = parts.map((_, index) => index);
  /** @type {Set<number>} */
  const running = new Set();
  await new Promise((resolve) => {
    const next = () => {
      if (stopped()) {
        for (const index of waiting) {
          results[index] = {
            name: parts[index].name,
            code: 1,
            seconds: 0,
            output: '',
            notRun: true,
          };
        }
        waiting = [];
      }
      if (waiting.length === 0 && running.size === 0) {
        resolve(undefined);
        return;
      }
      const start = pick(
        waiting.map((index) => need(parts[index])),
        [...running].map((index) => need(parts[index])),
        chosen,
      ).map((position) => waiting[position]);
      waiting = waiting.filter((index) => !start.includes(index));
      for (const index of start) {
        running.add(index);
        runPart(parts[index], { cwd, env, capture: true, children }).then((result) => {
          results[index] = result;
          running.delete(index);
          write(partReport(result));
          next();
        });
      }
    };
    next();
  });
  const finished = /** @type {Result[]} */ (results);
  const all = [built, ...finished];
  write(`${summary(all, (performance.now() - started) / 1000).join('\n')}\n`);
  return { results: all, code: finished.some((result) => result.code !== 0) ? 1 : 0 };
}

async function main() {
  const cwd = path.resolve(import.meta.dirname, '..');
  const cpus = os.availableParallelism();
  /** @param {string} script @returns {Part} */
  const part = (script) => ({
    name: script,
    ...npmCommand(script),
    memoryMb: partMemoryMb(script, cpus),
  });
  /** @type {Set<import('node:child_process').ChildProcess>} */
  const children = new Set();
  /** @type {string | undefined} */
  let interrupted;
  for (const signal of SIGNALS) {
    process.on(signal, () => {
      // 부분의 트리 전체(npm과 그 아래의 ESLint·Vitest 등)에 보낸다. 다 끝나면 runCheck가 돌아온다
      interrupted ??= signal;
      for (const child of children) killTree(child, signal);
    });
  }
  const parts = PARTS.map(part);
  const { code } = await runCheck(part(BUILD), parts, {
    cwd,
    env: process.env,
    write: (text) => process.stdout.write(text),
    budget: () =>
      plan({
        cpus,
        ...availableMemory(),
        env: process.env,
        needs: parts.map((each) => each.memoryMb ?? 0),
      }),
    stopped: () => interrupted !== undefined,
    children,
  });
  process.exitCode =
    interrupted === undefined
      ? code
      : 128 + SIGNAL_NUMBERS[/** @type {keyof typeof SIGNAL_NUMBERS} */ (interrupted)];
}

if (process.argv[1] !== undefined && import.meta.url === pathToFileURL(process.argv[1]).href) {
  await main();
}

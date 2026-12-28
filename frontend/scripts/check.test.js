// `check.js`(`npm run check`). `npm run test:scripts`(`npm test`·`npm run check`에 들어 있다)로 돈다.
// 부분 대신 Node로 짧은 명령을 띄워 순서·결과·요약을 본다.
import assert from 'node:assert/strict';
import { mkdtemp, readFile, rm } from 'node:fs/promises';
import os from 'node:os';
import path from 'node:path';
import { describe, it } from 'node:test';
import { setTimeout as sleep } from 'node:timers/promises';

import {
  JOBS_ENV,
  RESERVE_MB,
  availableMemory,
  killTree,
  npmCommand,
  partMemoryMb,
  peakMemory,
  pick,
  plan,
  runCheck,
  runPart,
  summary,
  vmStatAvailableBytes,
} from './check.js';

/**
 * 짧은 Node 명령으로 된 부분.
 *
 * @param {string} name
 * @param {string} code
 */
const node = (name, code) => ({ name, command: process.execPath, args: ['-e', code] });

/**
 * 부분에 넘기는 환경 변수. `node --test`는 터미널에서 돌면 테스트 파일 프로세스에 `FORCE_COLOR=1`을 주고, 그것을 물려받은
 * 부분의 `console.log`는 숫자 등에 색 코드를 붙인다. 출력 글자를 맞춰 보는 테스트가 터미널에서만 실패하지 않게 뺀다
 */
const plainEnv = { ...process.env };
delete plainEnv.FORCE_COLOR;

/** 넉넉한 예산: 모두 함께 */
const plenty = { jobs: 99, memoryMb: Number.POSITIVE_INFINITY, line: '== 예산' };

/**
 * @param {Parameters<typeof runCheck>[1]} parts
 * @param {ReturnType<typeof node>} [build]
 * @param {import('./check.js').Plan} [budget]
 */
async function run(parts, build = node('build', ''), budget = plenty) {
  /** @type {string[]} */
  const written = [];
  const outcome = await runCheck(build, parts, {
    cwd: process.cwd(),
    env: plainEnv,
    write: (text) => written.push(text),
    budget: () => budget,
  });
  return { ...outcome, text: written.join('') };
}

describe('runCheck', () => {
  it('모든 부분이 통과하면 0이고 요약에 부분마다 통과를 적는다', async () => {
    const { code, results, text } = await run([
      node('a', 'console.log("에이 출력")'),
      node('b', 'console.error("비 출력")'),
    ]);

    assert.equal(code, 0);
    assert.deepEqual(
      results.map((result) => [result.name, result.code]),
      [
        ['build', 0],
        ['a', 0],
        ['b', 0],
      ],
    );
    assert.match(text, /──── a 통과, [\d.]+초 ────\n에이 출력\n/);
    assert.match(text, /──── b 통과, [\d.]+초 ────\n비 출력\n/);
    assert.match(text, /npm run check 통과\n$/);
  });

  it('하나라도 실패하면 1이고, 나머지는 끝까지 돌며 실패한 부분의 이름을 끝에 적는다', async () => {
    const { code, results, text } = await run([
      node('ok', 'setTimeout(() => console.log("늦게 끝남"), 200)'),
      node('bad', 'console.error("규칙 위반"); process.exit(3)'),
    ]);

    assert.equal(code, 1);
    assert.deepEqual(
      results.map((result) => [result.name, result.code]),
      [
        ['build', 0],
        ['ok', 0],
        ['bad', 3],
      ],
    );
    assert.match(text, /──── bad 실패\(종료 코드 3\), [\d.]+초 ────\n규칙 위반\n/);
    assert.match(text, /늦게 끝남/);
    assert.match(text, /npm run check 실패: bad \(/);
  });

  it('부분은 함께 돈다: 먼저 끝난 부분의 출력을 먼저 찍는다', async () => {
    const { text } = await run([
      node('slow', 'setTimeout(() => console.log("느림"), 400)'),
      node('fast', 'console.log("빠름")'),
    ]);

    assert.ok(text.indexOf('──── fast') < text.indexOf('──── slow'), text);
  });

  it('빌드가 실패하면 부분을 돌리지 않고 빌드의 종료 코드로 끝난다', async () => {
    const { code, results, text } = await run(
      [node('never', 'console.log("돌면 안 됨")')],
      node('build', 'process.exit(2)'),
    );

    assert.equal(code, 2);
    assert.deepEqual(
      results.map((result) => result.name),
      ['build'],
    );
    assert.doesNotMatch(text, /돌면 안 됨/);
    assert.match(text, /npm run check 실패: build \(뒤의 검사는 돌리지 않았습니다\)\n$/);
  });
});

describe('runCheck의 예산', () => {
  it('예산이 하나면 부분을 차례로 돌린다(앞의 것이 끝난 뒤 다음이 시작한다)', async () => {
    const stamp = (name) =>
      node(
        name,
        `console.log("${name}", Date.now()); setTimeout(() => console.log("${name}", Date.now()), 150)`,
      );
    const { code, text } = await run([stamp('a'), stamp('b')], undefined, {
      jobs: 1,
      memoryMb: Number.POSITIVE_INFINITY,
      line: '== 하나씩',
    });

    assert.equal(code, 0);
    const times = (name) =>
      [...text.matchAll(new RegExp(`^${name} (\\d+)$`, 'gm'))].map((match) => Number(match[1]));
    const [, aEnd] = times('a');
    const [bStart] = times('b');
    assert.ok(aEnd <= bStart, text);
    assert.match(text, /^== 하나씩$/m);
  });
});

describe('plan', () => {
  // 부분 여섯의 예상 메모리(실제 부분과 따로, 차례를 고르는 규칙만 본다)
  const needs = [3800, 800, 300, 400, 5000, 2200];
  const total = needs.reduce((sum, need) => sum + need, 0);

  it('메모리가 아주 적으면 하나씩 차례로 돌고, 그 이유를 한 줄로 알린다', () => {
    const budget = plan({ cpus: 8, availableMb: 1500, source: 'MemAvailable', env: {}, needs });

    assert.equal(budget.memoryMb, 1500 - RESERVE_MB);
    assert.deepEqual(pick(needs, [], budget), [0]);
    assert.deepEqual(pick(needs.slice(1), [3800], budget), []);
    assert.match(
      budget.line,
      /== 함께 도는 부분: 메모리가 적어 하나씩 차례로\(CPU 8, 쓸 수 있는 메모리 1500MB\(MemAvailable\)/,
    );
    assert.match(budget.line, /KASL_CHECK_JOBS=N, 1이면 차례로/);
  });

  it('메모리가 적으면(3.7GB) 큰 부분은 혼자 돌고 작은 부분만 함께 돈다', () => {
    const budget = plan({
      cpus: 8,
      availableMb: 3700,
      source: 'Windows 사용 가능 메모리',
      env: {},
      needs,
    });

    assert.deepEqual(pick(needs, [], budget), [0]);
    assert.deepEqual(pick(needs.slice(1), [3800], budget), []);
    // ESLint가 끝난 뒤: 작은 셋(1500MB)만 함께, 단위 테스트(5000MB)는 그 뒤에 혼자
    assert.deepEqual(pick(needs.slice(1), [], budget), [0, 1, 2]);
    assert.match(budget.line, /3개까지 함께/);
  });

  it('메모리가 넉넉하면 모두 함께 시작한다', () => {
    const budget = plan({
      cpus: 12,
      availableMb: total + RESERVE_MB,
      source: 'MemAvailable',
      env: {},
      needs,
    });

    assert.deepEqual(pick(needs, [], budget), [0, 1, 2, 3, 4, 5]);
    assert.match(budget.line, /== 함께 도는 부분: 모두 함께\(/);
  });

  it('메모리가 어중간하면 들어가는 것만 먼저 시작하고 나머지는 앞의 것이 끝난 뒤에', () => {
    const budget = plan({ cpus: 12, availableMb: 8000, source: 'MemAvailable', env: {}, needs });

    // 예산 6976MB: 3800 + 800 + 300 + 400 = 5300, 5000은 넘치고 2200도 넘친다(7500)
    assert.deepEqual(pick(needs, [], budget), [0, 1, 2, 3]);
    assert.match(budget.line, /4개까지 함께, 넘치는 것은 앞의 것이 끝난 뒤에/);
  });

  it('동시에 도는 수는 CPU 수를 넘지 않는다', () => {
    const budget = plan({ cpus: 2, availableMb: 100000, source: 'MemAvailable', env: {}, needs });

    assert.deepEqual(pick(needs, [], budget), [0, 1]);
  });

  it(`환경 변수 ${JOBS_ENV}가 먼저다: 메모리를 보지 않고 그 수까지`, () => {
    const one = plan({
      cpus: 12,
      availableMb: 100000,
      source: 'MemAvailable',
      env: { [JOBS_ENV]: '1' },
      needs,
    });
    const three = plan({
      cpus: 12,
      availableMb: 100,
      source: 'MemAvailable',
      env: { [JOBS_ENV]: '3' },
      needs,
    });

    assert.deepEqual(pick(needs, [], one), [0]);
    assert.equal(one.line, `== 함께 도는 부분: 하나씩 차례로(지정한 값 ${JOBS_ENV}=1)`);
    assert.deepEqual(pick(needs, [], three), [0, 1, 2]);
    // 예산(0MB)을 넘는다: 지정한 값대로 돌리되 경고 줄을 먼저 찍는다. 셋씩 함께 돌 때의 최대는
    // 넷째(400)·다섯째(5000)·여섯째(2200)가 함께인 7600MB다
    assert.match(
      three.line,
      new RegExp(
        `^== 경고: ${JOBS_ENV}=3로 함께 도는 부분의 예상 최대 약 7600MB > 예산 0MB\\(쓸 수 있는 메모리 100MB`,
      ),
    );
    assert.match(
      three.line,
      new RegExp(`\n== 함께 도는 부분: 3개까지\\(지정한 값 ${JOBS_ENV}=3\\)$`),
    );
    assert.throws(
      () => plan({ cpus: 12, availableMb: 100, source: '', env: { [JOBS_ENV]: '0' }, needs }),
      /1 이상의 정수/,
    );
  });

  it(`${JOBS_ENV}=3, 쓸 수 있는 메모리 3000MB: ESLint·Prettier·stylelint가 함께 시작해 예산을 넘으므로 경고한다`, () => {
    const budget = plan({
      cpus: 12,
      availableMb: 3000,
      source: 'MemAvailable',
      env: { [JOBS_ENV]: '3' },
      needs,
    });

    // 처음 함께 시작하는 셋만으로도 3800 + 800 + 300 = 4900MB다
    assert.deepEqual(pick(needs, [], budget), [0, 1, 2]);
    assert.match(
      budget.line,
      new RegExp(`^== 경고: ${JOBS_ENV}=3로 함께 도는 부분의 예상 최대 약 7600MB > 예산 1976MB`),
    );
  });

  it('peakMemory는 정한 수로 실제 실행 차례를 따라 간 예상 메모리 합의 최대치다', () => {
    assert.equal(peakMemory(needs, 1), 5000);
    assert.equal(peakMemory(needs, 2), 7200);
    assert.equal(peakMemory(needs, 3), 7600);
    assert.equal(peakMemory(needs, 20), total);
  });

  it(`${JOBS_ENV}가 메모리 예산 안이거나 부분 수보다 커도 넘치지 않으면 경고하지 않는다`, () => {
    const roomy = plan({
      cpus: 12,
      availableMb: 100000,
      source: 'MemAvailable',
      env: { [JOBS_ENV]: '20' },
      needs,
    });

    assert.equal(roomy.line, `== 함께 도는 부분: 20개까지(지정한 값 ${JOBS_ENV}=20)`);
  });

  it('단위 테스트의 예상 메모리는 CPU 수(Vitest 일꾼 수)에 따라 늘어난다', () => {
    assert.equal(partMemoryMb('test:only', 12), 5000);
    assert.equal(partMemoryMb('test:only', 4), 1800);
    assert.equal(partMemoryMb('lint:eslint', 4), 3800);
  });
});

describe('vmStatAvailableBytes', () => {
  it('free + inactive + speculative + purgeable 페이지를 더한다(macOS)', () => {
    const text = [
      'Mach Virtual Memory Statistics: (page size of 16384 bytes)',
      'Pages free:                               10.',
      'Pages active:                            100.',
      'Pages inactive:                           20.',
      'Pages speculative:                         3.',
      'Pages purgeable:                           2.',
    ].join('\n');

    assert.equal(vmStatAvailableBytes(text), 35 * 16384);
    assert.equal(vmStatAvailableBytes('아무것도 없음'), undefined);
  });
});

describe('summary', () => {
  it('이름을 맞춰 적고 끝에 전체 시간과 결과를 적는다', () => {
    const lines = summary(
      [
        { name: 'build', code: 0, seconds: 28.14, output: '' },
        { name: 'lint:eslint', code: 1, seconds: 51.2, output: '' },
      ],
      80,
    );

    assert.deepEqual(lines, [
      '',
      '== npm run check 요약',
      '  build          28.1초  통과',
      '  lint:eslint    51.2초  실패(종료 코드 1)',
      '  전체           80.0초',
      'npm run check 실패: lint:eslint (출력은 위의 "──── <부분> 실패" 아래에 있습니다)',
    ]);
  });
});

describe('npmCommand', () => {
  it('npm run이 띄웠으면 그 npm을 지금 Node로 부른다(셸 없이)', () => {
    const command = npmCommand('lint:css', { npm_execpath: '/opt/npm/bin/npm-cli.js' }, 'win32');

    assert.deepEqual(command, {
      command: process.execPath,
      args: ['/opt/npm/bin/npm-cli.js', 'run', 'lint:css'],
      shell: false,
    });
  });

  it('직접 띄웠으면 PATH의 npm을 부르고, Windows는 npm.cmd라 셸을 거친다', () => {
    assert.deepEqual(npmCommand('test:only', {}, 'linux'), {
      command: 'npm',
      args: ['run', 'test:only'],
      shell: false,
    });
    assert.equal(npmCommand('test:only', {}, 'win32').shell, true);
  });
});

describe('availableMemory', () => {
  const GB = 1024 * 1024 * 1024;
  const host = {
    freemem: () => 20 * GB,
    totalmem: () => 30 * GB,
  };

  it('리눅스에서 cgroup 한도 안의 남은 메모리가 더 작으면 그것을 쓴다', () => {
    assert.deepEqual(availableMemory({ ...host, platform: 'linux', available: () => 2 * GB }), {
      availableMb: 2048,
      source: 'cgroup 한도 안의 남은 메모리, MemAvailable보다 작음',
    });
  });

  it('한도가 없으면(같은 값) MemAvailable, 함수가 없으면 os.freemem()으로 돌아간다', () => {
    const expected = { availableMb: 20480, source: 'MemAvailable' };
    assert.deepEqual(
      availableMemory({ ...host, platform: 'linux', available: () => 20 * GB }),
      expected,
    );
    assert.deepEqual(availableMemory({ ...host, platform: 'linux', available: null }), expected);
  });

  it('Windows는 cgroup을 보지 않고 사용 가능 메모리를 쓴다', () => {
    assert.deepEqual(availableMemory({ ...host, platform: 'win32', available: () => 1 * GB }), {
      availableMb: 20480,
      source: 'Windows 사용 가능 메모리',
    });
  });

  it('이 PC에서 읽은 값은 0보다 크고 전체 메모리를 넘지 않는다', () => {
    const { availableMb } = availableMemory();
    assert.ok(availableMb > 0);
    assert.ok(availableMb <= os.totalmem() / 1024 / 1024);
  });
});

describe('killTree', () => {
  /** @type {import('node:child_process').ChildProcess} */
  const child = /** @type {any} */ ({
    pid: 4242,
    kill: () => assert.fail('npm만 끝내면 안 됩니다'),
  });

  it('Windows는 taskkill /T /F로 나무 전체를 끝낸다', () => {
    /** @type {[string, string[]][]} */
    const calls = [];
    killTree(child, 'SIGINT', {
      platform: 'win32',
      run: (command, args) => calls.push([command, args]),
    });

    assert.deepEqual(calls, [['taskkill', ['/T', '/F', '/PID', '4242']]]);
  });

  it('Windows에서 taskkill을 띄우지 못하면 npm만이라도 끝낸다', () => {
    /** @type {string[]} */
    const killed = [];
    const npm = /** @type {any} */ ({
      pid: 4242,
      kill: (/** @type {string} */ signal) => killed.push(signal),
    });
    killTree(npm, 'SIGINT', { platform: 'win32', run: (_command, _args, fallback) => fallback() });

    assert.deepEqual(killed, ['SIGINT']);
  });

  it('POSIX는 프로세스 그룹에 신호를 보낸다', () => {
    /** @type {[number, string][]} */
    const calls = [];
    killTree(child, 'SIGTERM', {
      platform: 'linux',
      killGroup: (pid, signal) => calls.push([pid, signal]),
    });

    assert.deepEqual(calls, [[4242, 'SIGTERM']]);
  });

  it(
    'POSIX: 부분이 띄운 손자 프로세스까지 끝난다',
    { skip: process.platform === 'win32' && 'POSIX 프로세스 그룹 테스트' },
    async () => {
      const folder = await mkdtemp(path.join(os.tmpdir(), 'kasl-check-kill-'));
      /** @type {Set<import('node:child_process').ChildProcess>} */
      const children = new Set();
      /** @type {number | undefined} */
      let pid;
      try {
        const pidFile = path.join(folder, 'grandchild.pid');
        // 부분(npm 자리)이 손자(ESLint 자리)를 띄우고 신호를 받아도 넘기지 않는다
        const grandchild = `require('fs').writeFileSync(${JSON.stringify(pidFile)}, String(process.pid)); setInterval(() => {}, 1000)`;
        const code = `require('child_process').spawn(process.execPath, ['-e', ${JSON.stringify(grandchild)}], { stdio: 'ignore' }); process.on('SIGTERM', () => {}); setInterval(() => {}, 1000)`;
        const finished = runPart(
          { name: 'tree', command: process.execPath, args: ['-e', code] },
          { cwd: process.cwd(), env: plainEnv, capture: true, children },
        );
        for (let tries = 0; pid === undefined && tries < 200; tries += 1) {
          pid = Number(await readFile(pidFile, 'utf8').catch(() => '')) || undefined;
          if (pid === undefined) await sleep(50);
        }
        assert.ok(pid !== undefined, '손자 프로세스가 시작하지 않았습니다');

        for (const each of children) killTree(each, 'SIGKILL');
        await finished;

        const alive = () => {
          try {
            process.kill(/** @type {number} */ (pid), 0);
            return true;
          } catch {
            return false;
          }
        };
        for (let tries = 0; alive() && tries < 100; tries += 1) await sleep(50);
        assert.equal(alive(), false, '손자 프로세스가 남았습니다');
      } finally {
        // 테스트가 실패해도 띄운 프로세스를 남기지 않는다
        for (const each of children) killTree(each, 'SIGKILL');
        if (pid !== undefined) {
          try {
            process.kill(pid, 'SIGKILL');
          } catch {
            // 이미 끝났다
          }
        }
        await rm(folder, { recursive: true, force: true });
      }
    },
  );
});

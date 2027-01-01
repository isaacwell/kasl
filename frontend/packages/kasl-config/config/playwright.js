import { readFileSync } from 'node:fs';
import { devices } from '@playwright/test';

/**
 * Firefox의 입력 기록 자동 완성을 끈다. Playwright의 Firefox는 컨텍스트끼리 입력 기록을 나눠 써서, 다른 컨텍스트에서 입력한 값의
 * 자동 완성 목록이 칸 아래에 늦게 뜨고 그 자리의 클릭(`mousedown`)을 가로채 테스트가 간헐적으로 실패한다.
 * 브라우저 컨테이너의 run-server는 `--unsafe`로 띄울 때만 `firefoxUserPrefs`를 브라우저에 넘긴다(없으면 조용히 빠진다).
 * `launchOptions.env`는 늘 버리므로 브라우저의 환경 변수는 컨테이너 쪽에서 준다.
 */
export const FIREFOX_PREFS = { 'browser.formfill.enable': false };

/**
 * trace·스크린샷 기록 설정. 환경 변수 `KASL_E2E_RECORD`로 고른다.
 * - 없음: 실패한 테스트의 trace만 남긴다(`retain-on-failure`, 스크린샷 없음). 손으로 돌릴 때의 기본값이다.
 * - `off`: 아무것도 기록하지 않는다. 첫 실행에서 쓰고, 실패한 테스트가 있으면 저장소의 실행 명령이 그것만 `on`으로 다시 돌린다.
 * - `on`: 모든 테스트의 trace와 실패한 테스트의 스크린샷을 남긴다(실패한 테스트만 다시 돌릴 때).
 *   통과한 테스트는 스크린샷을 찍지 않는다: WebKit에서 Playwright의 스크린샷은 애니메이션을 맞추려고 화면에 `<style>`을 넣고,
 *   사이트의 CSP(`style-src 'self'`)가 그것을 막아 CSP 위반 감시가 앱의 위반으로 센다. 그러면 다시 돌려
 *   통과한 테스트가 실패로 바뀌어 재현된 것으로 잘못 적힌다. 실패한 테스트는 이미 실패라 판정이 바뀌지 않는다.
 * 모르는 값이면 조용히 기본값으로 넘어가지 않고 멈춘다.
 *
 * @returns {{ trace: 'off' | 'on' | 'retain-on-failure', screenshot: 'off' | 'only-on-failure' }}
 */
export function kaslRecording() {
  const record = process.env['KASL_E2E_RECORD'] ?? '';
  switch (record) {
    case '':
      return { trace: 'retain-on-failure', screenshot: 'off' };
    case 'off':
      return { trace: 'off', screenshot: 'off' };
    case 'on':
      return { trace: 'on', screenshot: 'only-on-failure' };
    default:
      throw new Error(`KASL_E2E_RECORD는 off나 on이어야 합니다(받은 값: ${record}).`);
  }
}

/**
 * `KASL_E2E_STACK` 파일(사이트의 `./kasl test e2e`, KASL 저장소의 `./kasl-repo test e2e demo`가 작성한다. `start`로 실행한 서버에는 이 파일이 없다)을 읽어 환경 변수로 옮긴다.
 *
 * @returns {Record<string, string>}
 */
export function readE2eStack() {
  const stackFile = process.env['KASL_E2E_STACK'];
  if (stackFile === undefined) {
    throw new Error(
      'KASL_E2E_STACK이 없습니다. ./kasl test e2e(KASL 저장소는 ./kasl-repo test e2e demo)로 실행하세요.',
    );
  }
  const stack = Object.fromEntries(
    readFileSync(stackFile, 'utf8')
      .split('\n')
      .filter((line) => /^[A-Z0-9_]+=/.test(line))
      .map((line) => [line.slice(0, line.indexOf('=')), line.slice(line.indexOf('=') + 1)]),
  );
  for (const [key, value] of Object.entries(stack)) process.env[key] = value;
  return stack;
}

/**
 * 실제 서버 E2E의 Playwright 설정 (KASL `docs/site-guide/testing.md` "실제 서버 E2E").
 * 사이트의 `playwright.real.config.ts`는 `export default kaslRealE2eConfig();` 한 줄이다.
 *
 * - 서버는 이 설정이 실행하지 않는다. `./kasl test e2e`(KASL 저장소는 `./kasl-repo test e2e demo`)가 실행하고 주소를 `KASL_E2E_STACK` 파일로 알려 준다.
 * - 서버와 DB가 하나라 테스트는 차례로 돈다(`workers: 1`). 다시 시도하지 않는다.
 * - 인증을 우회하지 않는다. `setup` 프로젝트(`e2e/real/first-admin.setup.ts`, `firstAdminSetup()`)가 설정 링크와
 *   가상 인증기로 첫 관리자의 패스키를 등록하고, 다른 테스트는 그 패스키로 실제 로그인 절차를 거친다.
 * - 구성(`KASL_E2E_VARIANT`)이 `alt`면 `e2e/real/alt/`, `guarded`면 `e2e/real/guarded/`, `selling`이면 `e2e/real/selling/`,
 *   `maintenance`면 `e2e/real/maintenance/`, 그 밖에는 `e2e/real/*.spec.ts`.
 * - 브라우저는 `./kasl test e2e`가 실행한 Playwright 컨테이너의 것이다. KASL 저장소의 `./kasl-repo test e2e demo`는 기본이
 *   Chromium 하나이고, `--all-engines`면 세 엔진을 엔진마다 따로 띄운 서버에서 동시에 돌린다. 서버마다 `setup`이 첫 구성에서 첫 관리자를 등록하고, 다음 구성에서는
 *   이미 등록해 건너뛴다. `setup`은 딸린 프로젝트라 명령줄의 파일·`--grep` 거르기가 적용되지 않는다.
 *
 * @param {import('@playwright/test').PlaywrightTestConfig} [overrides] 사이트가 바꿀 설정(얕게 덮어쓴다)
 * @returns {import('@playwright/test').PlaywrightTestConfig}
 */
export function kaslRealE2eConfig(overrides = {}) {
  const stack = readE2eStack();
  const variant = stack['KASL_E2E_VARIANT'];
  const specs =
    variant === 'alt'
      ? /real\/alt\/[^/]+\.spec\.ts$/
      : variant === 'guarded'
        ? /real\/guarded\/[^/]+\.spec\.ts$/
        : variant === 'selling'
          ? /real\/selling\/[^/]+\.spec\.ts$/
          : variant === 'maintenance'
            ? /real\/maintenance\/[^/]+\.spec\.ts$/
            : /real\/[^/]+\.spec\.ts$/;
  return {
    testDir: './e2e/real',
    outputDir: './test-results/real',
    timeout: 60_000,
    // 화면에 나타나는 결과는 실제 서버의 응답이다. CI는 엔진마다 앱과 DB를 함께 실행해 부하가 몰리면 기본값(5초)을 넘을 수 있으므로
    // 누르는 동작(actionTimeout)과 같은 시간을 기다린다. 나타나지 않는 결함은 이 시간이 지나면 똑같이 실패한다
    expect: { timeout: 15_000 },
    retries: 0,
    forbidOnly: true,
    fullyParallel: false,
    workers: 1,
    reporter: [['list']],
    use: {
      baseURL: stack['KASL_E2E_BASE_URL'],
      locale: 'ko-KR',
      ...kaslRecording(),
      // 누를 것이 없으면 테스트 시간이 다 가도록 기다리지 않고 바로 알린다(긴 흐름은 테스트 시간을 따로 늘린다)
      actionTimeout: 15_000,
    },
    projects: [
      {
        name: 'setup',
        use: { ...devices['Desktop Chrome'] },
        testMatch: /first-admin\.setup\.ts$/,
      },
      {
        name: 'chromium',
        use: { ...devices['Desktop Chrome'] },
        testMatch: specs,
        dependencies: ['setup'],
      },
      {
        name: 'firefox',
        use: { ...devices['Desktop Firefox'], launchOptions: { firefoxUserPrefs: FIREFOX_PREFS } },
        testMatch: specs,
        dependencies: ['setup'],
      },
      {
        name: 'webkit',
        use: { ...devices['Desktop Safari'] },
        testMatch: specs,
        dependencies: ['setup'],
      },
    ],
    ...overrides,
  };
}

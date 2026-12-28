import { createRequire } from 'node:module';
import path from 'node:path';
import { defineConfig, devices } from '@playwright/test';
import { kaslRecording } from '@isaacwell/kasl-config/playwright';

/**
 * 데모 사이트의 E2E (화면별 스모크, 키보드 시나리오, axe, 구조 스냅숏, 공개 화면의 화면 밀림).
 * `npm run check`에는 넣지 않고 `npm run e2e`로 따로 돌린다(먼저 `vite build`를 한다).
 *
 * 서버가 둘이다. 둘 다 백엔드 대신 가짜 API를 쓰고, 브라우저(테스트)마다 따로 상태를 가진다.
 * - 관리자 화면(`e2e/*.spec.ts`): 개발 서버. 패스키의 RP ID는 도메인이어야 해서(IP 주소 불가) `localhost`로 연다.
 * - 공개 화면(`e2e/public/*.spec.ts`): **빌드 결과**를 백엔드의 첫 HTML과 같은 방식으로 채워 내주는 미리보기 서버
 *   (`vite preview` + `fakeFirstHtml`). 운영과 같은 CSP 헤더가 붙는다.
 *
 * 엔진은 셋이다. 저장소의 `./kasl-repo test ui demo [--project=…]`로 돌린다: 실행기와 두 서버는 이 기기에서, 브라우저는
 * OS와 관계없이 Playwright 컨테이너 안에서 돈다. 프로젝트를 주지 않으면 Chromium 하나(`chromium`과 `public-chromium`)로 돌리고,
 * `--all-engines`면 세 엔진(엔진마다 `X`와 `public-X`)을 엔진마다 자기 컨테이너로 함께 돌린다. 전체 검사도 엔진마다 작업 하나(`ui-demo-<엔진>`)로 돈다.
 *
 * 포트는 다른 작업과 겹치지 않게 `KASL_DEMO_E2E_PORT`(관리자), `KASL_DEMO_PUBLIC_E2E_PORT`(공개)로 바꿀 수 있다.
 */
const port = Number(process.env['KASL_DEMO_E2E_PORT'] ?? 5351);
const publicPort = Number(process.env['KASL_DEMO_PUBLIC_E2E_PORT'] ?? 5352);
const baseURL = `http://localhost:${port}`;
const publicBaseURL = `http://localhost:${publicPort}`;
// npx를 거치지 않고 Vite를 바로 실행한다(Node 버전이 달라도 npm의 엔진 검사에 걸리지 않게)
const viteBin = path.join(
  path.dirname(createRequire(import.meta.url).resolve('vite/package.json')),
  'bin/vite.js',
);
// 전체 경로와 비교하므로 `/e2e/`부터 적는다. `public/`만 적으면 저장소를 받은 폴더의 이름(`…-public/`)에도 맞는다
const PUBLIC_SPECS = /\/e2e\/public\/.*\.spec\.ts$/;
/** 실제 서버 E2E(`e2e/real/`)는 여기서 돌리지 않는다. 저장소의 `./kasl-repo test e2e demo`가 `playwright.real.config.ts`로 돌린다 */
const REAL_SPECS = /\/e2e\/real\/.*\.(spec|setup)\.ts$/;

/**
 * Firefox의 입력 기록 자동 완성을 끈다. 한 브라우저의 컨텍스트끼리 입력 기록을 나눠 써서, 앞 테스트가 입력한 이메일의 자동 완성
 * 목록이 칸 아래에 늦게 뜨고 그 자리의 클릭(`mousedown`)을 가로챈다 (실제 서버 E2E의 설정 `@isaacwell/kasl-config/playwright`와 같다).
 * 브라우저 컨테이너의 run-server는 `--unsafe`로 띄울 때만 이 값을 브라우저에 넘긴다.
 */
const FIREFOX_PREFS = { 'browser.formfill.enable': false };

export default defineConfig({
  testDir: './e2e',
  timeout: 30_000,
  // 다시 시도하지 않는다. 한 번이라도 실패하면 실패다
  retries: 0,
  forbidOnly: true,
  fullyParallel: true,
  workers: 2,
  reporter: [['list']],
  // 기록(trace·스크린샷)은 KASL_E2E_RECORD로 고른다(첫 실행은 끄고 실패한 테스트만 켜고 다시 돌린다)
  use: { baseURL, locale: 'ko-KR', ...kaslRecording() },
  webServer: [
    {
      command: `"${process.execPath}" "${viteBin}" --port ${port} --strictPort`,
      url: `http://127.0.0.1:${port}/admin/`,
      reuseExistingServer: false,
      // 테스트 도중의 소스 변경이 열린 화면을 다시 불러오지 않게 HMR을 끈다(`vite.config.ts`)
      env: { KASL_DEMO_E2E: '1' },
    },
    {
      command: `"${process.execPath}" "${viteBin}" preview --port ${publicPort} --strictPort`,
      url: `http://127.0.0.1:${publicPort}/robots.txt`,
      reuseExistingServer: false,
    },
  ],
  projects: [
    {
      name: 'chromium',
      use: { ...devices['Desktop Chrome'] },
      testIgnore: [PUBLIC_SPECS, REAL_SPECS],
    },
    {
      name: 'firefox',
      use: { ...devices['Desktop Firefox'], launchOptions: { firefoxUserPrefs: FIREFOX_PREFS } },
      testIgnore: [PUBLIC_SPECS, REAL_SPECS],
    },
    {
      name: 'webkit',
      use: { ...devices['Desktop Safari'] },
      testIgnore: [PUBLIC_SPECS, REAL_SPECS],
    },
    {
      name: 'public-chromium',
      use: { ...devices['Desktop Chrome'], baseURL: publicBaseURL },
      testMatch: PUBLIC_SPECS,
    },
    {
      name: 'public-firefox',
      use: {
        ...devices['Desktop Firefox'],
        baseURL: publicBaseURL,
        launchOptions: { firefoxUserPrefs: FIREFOX_PREFS },
      },
      testMatch: PUBLIC_SPECS,
    },
    {
      name: 'public-webkit',
      use: { ...devices['Desktop Safari'], baseURL: publicBaseURL },
      testMatch: PUBLIC_SPECS,
    },
  ],
});

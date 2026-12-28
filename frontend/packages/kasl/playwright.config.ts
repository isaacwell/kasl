import { defineConfig, devices } from '@playwright/test';
import { kaslRecording } from '@isaacwell/kasl-config/playwright';

/**
 * 스타일 가이드 페이지에 대한 E2E (axe, 키보드 시나리오, 24×24px, 구조 스냅샷).
 * `npm run check`에는 넣지 않고 `npm run e2e`로 따로 돌린다(Gradle 기본 검사가 느려지지 않게).
 *
 * 저장소의 `./kasl-repo test ui core [--project=…]`로 돌린다: 이 설정의 실행기와 미리보기 서버는 이 기기에서, 브라우저(세 엔진)는
 * OS와 관계없이 Playwright 컨테이너 안에서 돈다(`PW_TEST_CONNECT_WS_ENDPOINT`). 프로젝트를 주지 않으면 Chromium 하나로 돌리고,
 * `--all-engines`면 세 엔진을 엔진마다 자기 컨테이너로 함께 돌린다. 전체 검사도 엔진마다 작업 하나(`ui-core-<엔진>`)로 돈다. 같은 때에 도는 실행끼리 포트를 따로 준다.
 *
 * 화면은 개발 서버가 아니라 개발 모드 번들을 `vite preview`로 내준다(`scripts/e2e-styleguide.js`): React 개발 빌드와 가짜 API는
 * 개발 서버와 같고, 화면을 열 때 수백 개 모듈을 하나씩 받지 않는다. webServer가 번들을 먼저 만들고(KASL_E2E_SKIP_BUILD=1이면 지금
 * 소스로 만든 번들인지 확인만 한다) 내주므로 낡은 번들로 통과하는 길이 없다.
 *
 * 포트는 다른 작업과 겹치지 않게 `KASL_E2E_PORT`로 바꿀 수 있다.
 */
const port = Number(process.env['KASL_E2E_PORT'] ?? 5331);
const baseURL = `http://127.0.0.1:${port}`;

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
  webServer: {
    // npx를 거치지 않고 Node로 바로 실행한다(컨테이너의 Node 버전이 달라도 npm의 엔진 검사에 걸리지 않게)
    command: `"${process.execPath}" scripts/e2e-styleguide.js serve ${port}`,
    url: baseURL,
    reuseExistingServer: false,
    // 서버가 뜰 때까지 기다리는 시간(테스트의 제한 시간이 아니다). KASL_E2E_SKIP_BUILD 없이 돌리면 번들 빌드가 이 안에 든다.
    // 보통 몇 초면 끝나지만 느린 PC와 첫 실행을 생각해 넉넉히 둔다
    timeout: 120_000,
  },
  projects: [
    { name: 'chromium', use: { ...devices['Desktop Chrome'] } },
    {
      name: 'firefox',
      use: {
        ...devices['Desktop Firefox'],
        // 입력 기록 자동 완성 목록이 늦게 떠 클릭을 가로채지 않게 끈다(데모의 playwright.config.ts와 같은 설정). 컨테이너의
        // run-server는 --unsafe일 때만 이 값을 브라우저에 넘긴다(BrowserContainer.runArgs). launchOptions.env는 늘 버린다
        launchOptions: { firefoxUserPrefs: { 'browser.formfill.enable': false } },
      },
    },
    { name: 'webkit', use: { ...devices['Desktop Safari'] } },
  ],
});

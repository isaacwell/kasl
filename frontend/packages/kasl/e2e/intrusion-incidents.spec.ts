import { type Locator, type Page, expect, test } from '@playwright/test';
import {
  LOCALHOST,
  expectNoViolations,
  h1,
  openForAxe,
  openLoggedIn,
  present,
  useTheme,
} from './auth-helpers.ts';

/*
 * 침해사고 기록 (`/intrusion-incidents`, 최고관리자 전용 + 재인증): 등록 → 신고 → 이용자 통지 → 피해구제 사항 제출 → 종결, 유출 사고와의
 * 연결 세 길, 접근성.
 * 가짜 서버의 처음 상태(`fake-intrusion-incidents.ts`): 대응 중인 1번(5시간 전에 앎, 장애 3시간, 신고 전)과 종결한 2번.
 * 유출 사고 1번(`fake-privacy-incidents.ts`)은 외부 접근 모름, 침해사고 신고 "아직 안 함"이라 연결할 수 있다.
 */

test.use({ baseURL: LOCALHOST });

const HOUR = 60 * 60 * 1000;
const main = (page: Page) => page.getByRole('main');
const notices = (page: Page) => page.getByRole('region', { name: '알림', exact: true });
const kstLocal = (at: number) => new Date(at + 9 * HOUR).toISOString().slice(0, 16);
const kstDate = (at: number) => kstLocal(at).slice(0, 10);
const clock = (page: Page, id: 'report' | 'notice' | 'relief') =>
  main(page).locator(`[data-kasl-incident-clock="intrusion-${id}"]`);

async function fillDateTime(scope: Locator, name: RegExp, value: string): Promise<void> {
  const group = scope.getByRole('group', { name });
  await group.getByLabel(/^날짜/).fill(value.slice(0, 10));
  await group.getByLabel(/^시각/).fill(value.slice(11));
}

const choose = (scope: Locator, group: RegExp, option: RegExp) =>
  scope.getByRole('radiogroup', { name: group }).getByRole('radio', { name: option }).check();

const TITLE = '관리자 화면 무단 접속';

test('침해사고를 등록하고 신고, 이용자 통지, 피해구제 사항 제출을 기록한 뒤 종결한다', async ({
  page,
}) => {
  const now = Date.now();
  await openLoggedIn(page, '/intrusion-incidents', { reauthenticated: true });
  await expect(h1(page, '침해사고 기록')).toBeVisible();
  await main(page).getByRole('link', { name: '침해사고 등록' }).click();
  await expect(h1(page, '침해사고 등록')).toBeVisible();

  // 빈 폼을 보내면 첫 필수 입력란으로 초점이 간다
  await main(page).getByRole('button', { name: '침해사고 등록' }).click();
  await expect(main(page).getByRole('textbox', { name: /^사고 이름/ })).toBeFocused();
  await main(page)
    .getByRole('textbox', { name: /^사고 이름/ })
    .fill(TITLE);
  await fillDateTime(main(page), /^알게 된 일시/, kstLocal(now - 4 * HOUR));
  await main(page)
    .getByRole('textbox', { name: /^알게 된 경위/ })
    .fill('감사 로그에서 모르는 접속을 확인했습니다.');
  await choose(main(page), /서비스 장애나 기능 중단이 있었나요/, /^없음/);
  await choose(main(page), /이용자 정보에 영향이 있나요/, /^확인 중/);
  await choose(main(page), /^침해사고 신고/, /^아직 안 함/);
  await choose(main(page), /^이용자 통지/, /^아직 안 함/);
  await main(page).getByRole('button', { name: '침해사고 등록' }).click();

  await expect(h1(page, TITLE)).toBeVisible();
  await expect(notices(page)).toContainText('침해사고를 등록했습니다.');
  await expect(clock(page, 'report')).toHaveAttribute('data-state', 'pending');
  const close = main(page).getByRole('region', { name: '종결', exact: true });
  await expect(close).toContainText('종결하기 전에 할 일이 남았습니다');
  await expect(close.getByRole('button', { name: '침해사고 종결' })).toHaveCount(0);

  // 신고와 통지, 조사한 내용
  await main(page).getByRole('button', { name: '기록 수정' }).click();
  for (const [name, value] of [
    [/^발생 일시/, '이틀 전부터로 추정합니다.'],
    [/^원인/, '유출된 비밀번호로 접속했습니다.'],
    [/^피해 내용/, '공지 두 건이 변경되었습니다.'],
    [/^대응 현황/, '계정을 정지하고 글을 되돌렸습니다.'],
    [/^재발 방지 조치/, '패스키만 받도록 변경했습니다.'],
  ] as const) {
    await main(page).getByRole('textbox', { name }).fill(value);
  }
  await choose(main(page), /이용자 정보에 영향이 있나요/, /^없음/);
  await choose(main(page), /^침해사고 신고/, /^신고함/);
  await fillDateTime(main(page), /^신고 일시/, kstLocal(now - 2 * HOUR));
  await choose(main(page), /^이용자 통지/, /^통지함/);
  await fillDateTime(main(page), /^처음 통지한 일시/, kstLocal(now - HOUR));
  await main(page)
    .getByRole('textbox', { name: /^통지 내용/ })
    .fill('홈페이지에 게시했습니다.');
  await choose(main(page), /^피해구제 사항 제출/, /^아직 안 함/);
  await main(page).getByRole('button', { name: '저장', exact: true }).click();
  await expect(notices(page)).toContainText('침해사고 기록을 저장했습니다.');
  await expect(main(page).getByRole('button', { name: '기록 수정' })).toBeFocused();
  await expect(clock(page, 'report')).toHaveAttribute('data-state', 'done');
  await expect(clock(page, 'notice')).toHaveAttribute('data-state', 'done');
  await expect(clock(page, 'relief')).toHaveAttribute('data-state', 'pending');
  await expect(close.getByRole('listitem')).toHaveCount(1);
  await expectNoViolations(page);

  await main(page).getByRole('button', { name: '기록 수정' }).click();
  await choose(main(page), /^피해구제 사항 제출/, /^제출함/);
  await main(page)
    .getByLabel(/^제출한 날짜/)
    .fill(kstDate(now));
  await main(page).getByRole('button', { name: '저장', exact: true }).click();
  await expect(clock(page, 'relief')).toHaveAttribute('data-state', 'done');

  await close.getByRole('button', { name: '침해사고 종결' }).click();
  const confirm = page.getByRole('alertdialog', { name: '침해사고 종결' });
  await expect(confirm).toContainText('3년이 지나면');
  await confirm.getByRole('button', { name: '종결', exact: true }).click();
  await expect(notices(page)).toContainText('침해사고를 종결했습니다.');
  await expect(close.getByRole('button', { name: '종결 취소' })).toBeVisible();
  await expect(main(page).getByRole('button', { name: '기록 수정' })).toHaveCount(0);
});

test.describe('유출 사고와의 연결', () => {
  test('침해사고 기록에서 이어서 기록하면 유출 사고에 침해사고 신고를 다시 묻지 않는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/intrusion-incidents/1', { reauthenticated: true });
    await main(page).getByRole('link', { name: '유출 사고 대응에 이어서 기록' }).click();
    await expect(h1(page, '사고 기록 시작')).toBeVisible();
    await expect(main(page).getByRole('textbox', { name: /^사고 이름/ })).toHaveValue(
      '메인 화면 변조',
    );
    await expect(main(page).getByRole('radiogroup', { name: /^침해사고 신고/ })).toHaveCount(0);
    await main(page).getByRole('radio', { name: '유출', exact: true }).check();
    await fillDateTime(main(page), /^알게 된 일시/, kstLocal(Date.now() - HOUR));
    await main(page).getByRole('checkbox', { name: '관리자', exact: true }).check();
    await choose(main(page), /민감정보·고유식별정보가 들어 있나요/, /^아니요/);
    await main(page).getByRole('button', { name: '사고 기록 시작' }).click();

    await expect(notices(page)).toContainText('사고 기록을 시작했습니다.');
    await expect(main(page).locator('[data-kasl-incident-clock="intrusion"]')).toHaveCount(0);
    // 두 화면을 오가는 링크
    await main(page).getByRole('link', { name: '침해사고 기록 보기' }).click();
    await expect(h1(page, '메인 화면 변조')).toBeVisible();
    await expect(main(page).locator('[data-kasl-intrusion-privacy]')).toContainText(
      '메인 화면 변조',
    );
  });

  test('유출 사고에서 침해사고 기록을 만들면 두 기록이 이어진다', async ({ page }) => {
    await openLoggedIn(page, '/privacy-incidents/1', { reauthenticated: true });
    const title = await page.locator('h1').innerText();
    await main(page).getByRole('link', { name: '침해사고 기록 만들기' }).click();
    await expect(h1(page, '침해사고 등록')).toBeVisible();
    await expect(main(page).getByRole('textbox', { name: /^사고 이름/ })).toHaveValue(title);
    await choose(main(page), /서비스 장애나 기능 중단이 있었나요/, /^없음/);
    await choose(main(page), /^이용자 통지/, /^아직 안 함/);
    await main(page).getByRole('button', { name: '침해사고 등록' }).click();

    await expect(notices(page)).toContainText('침해사고를 등록했습니다.');
    await expect(main(page).locator('[data-kasl-intrusion-privacy]')).toContainText(title);
  });

  test('이미 있는 침해사고 기록과 연결하면 초점이 그 기록의 링크로 간다', async ({ page }) => {
    await openLoggedIn(page, '/privacy-incidents/1', { reauthenticated: true });
    await main(page).getByRole('button', { name: '이미 있는 침해사고 기록과 연결' }).click();
    const dialog = page.getByRole('dialog', { name: '이미 있는 침해사고 기록과 연결' });
    await dialog.getByRole('radio', { name: /메인 화면 변조/ }).check();
    await expectNoViolations(page);
    await dialog.getByRole('button', { name: '연결', exact: true }).click();

    await expect(dialog).toHaveCount(0);
    await expect(main(page).getByRole('link', { name: '침해사고 기록 보기' })).toBeFocused();
    await expect(main(page).locator('[data-kasl-incident-clock="intrusion"]')).toHaveCount(0);
  });
});

test.describe('axe 접근성 검사 (위반 0건): 침해사고', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 목록, 등록의 입력 오류와 경고, 상세와 수정`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/intrusion-incidents', { reauthenticated: true });
      await present(page, 'main table tbody tr');
      await expectNoViolations(page);

      await page.goto('/intrusion-incidents/new');
      await present(page, 'main form');
      await page.locator('main input[name="outage"][value="YES"]').check();
      await page.locator('main input[name="userInfoImpact"][value="UNKNOWN"]').check();
      await page.locator('main input[name="reportStatus"][value="COVERED"]').check();
      await page.locator('main input[name="userNoticeStatus"][value="NOT_REQUIRED"]').check();
      await present(page, 'main [data-kasl-intrusion-not-required]');
      await page.locator('main form button[type="submit"]').click();
      await present(page, 'main [aria-invalid="true"]');
      await expectNoViolations(page);

      await page.goto('/intrusion-incidents/1');
      await present(page, 'main [data-kasl-intrusion-close-blockers]');
      await expectNoViolations(page);
      await page.locator('main button', { hasText: '기록 수정' }).click();
      await page.locator('main input[name="reportStatus"][value="COVERED"]').check();
      await page.locator('main input[name="reliefStatus"][value="NOT_SUBMITTED"]').check();
      await page.locator('main form button[type="submit"]').click();
      await present(page, 'main [aria-invalid="true"]');
      await expectNoViolations(page);
    });
  }

  for (const path of [
    '/intrusion-incidents',
    '/intrusion-incidents/new',
    '/intrusion-incidents/1',
    '/intrusion-incidents/2',
  ]) {
    test(`좁은 화면(320px) ${path}: 페이지 가로 스크롤이 없고 위반이 없다`, async ({ page }) => {
      await page.setViewportSize({ width: 320, height: 800 });
      await openForAxe(page, path, { reauthenticated: true });
      await present(page, 'main table tbody tr, main form, main dl');

      expect(
        await page.evaluate(
          () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
        ),
      ).toBeLessThanOrEqual(0);
      await expectNoViolations(page);
    });
  }
});

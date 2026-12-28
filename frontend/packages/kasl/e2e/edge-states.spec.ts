import { expect, test } from '@playwright/test';
import { expectNoViolations } from './axe.ts';
import { LOCALHOST, liveRegion, openLoggedIn } from './auth-helpers.ts';

/*
 * 경계 상태: 조회가 실패하면 "없음"이 아니라 오류와 [다시 시도]를 보이고, 목록을 다시 불러오는 동안
 * 이전 결과에 "불러오는 중"을 보인다. 응답은 page.route로 바꾸거나 붙잡는다.
 */
test.use({ baseURL: LOCALHOST });

test('대시보드: 할 일과 이번 주 숫자를 불러오지 못하면 오류와 [다시 시도]를 보이고, 다시 시도하면 채운다', async ({
  page,
}) => {
  let fail = true;
  await page.route(/\/api\/admin\/dashboard\/(review-alerts|weekly-counts)$/, async (route) => {
    if (fail) await route.fulfill({ status: 500, json: { status: 500, traceId: 'e2e-trace' } });
    else await route.continue();
  });
  await openLoggedIn(page, '/');

  const todo = page.getByRole('region', { name: '할 일' });
  await expect(todo.getByRole('alert')).toContainText('할 일을 불러오지 못했습니다');
  await expect(todo.getByRole('alert')).toContainText('e2e-trace');
  await expect(page.locator('[data-kasl-summary="todo"]')).toContainText('불러오지 못했습니다');
  await expect(page.locator('[data-kasl-summary="week"]')).toContainText('불러오지 못했습니다');
  await expectNoViolations(page);

  fail = false;
  await todo.getByRole('button', { name: '다시 시도' }).click();
  await expect(todo.getByRole('alert')).toHaveCount(0);
  await expect(page.locator('[data-kasl-summary="todo"] strong')).toHaveText(/건$/);
  await page
    .locator('[data-kasl-summary="week"]')
    .getByRole('button', { name: '다시 시도' })
    .click();
  await expect(page.locator('[data-kasl-summary="week"]')).not.toContainText('불러오지 못했습니다');
});

test('목록: 쪽을 바꾼 뒤 응답이 늦으면 이전 결과에 "불러오는 중"을 보이고, 쪽 이동은 결과가 온 뒤에 알린다', async ({
  page,
}) => {
  await openLoggedIn(page, '/account?tab=history');
  const section = page.getByRole('region', { name: '내 로그인 기록' });
  await section.getByRole('button', { name: '로그인 기록 보기' }).click();
  await page
    .getByRole('dialog', { name: '본인 확인이 필요합니다' })
    .getByRole('button', { name: '패스키로 인증' })
    .click();
  const table = section.getByRole('table');
  await expect(table.getByRole('row')).toHaveCount(21);

  let release = () => {};
  const held = new Promise<void>((resolve) => {
    release = resolve;
  });
  await page.route(/\/api\/admin\/me\/login-history\?page=3/, async (route) => {
    await held;
    await route.continue();
  });
  await section.getByRole('button', { name: '3페이지' }).click();

  await expect(table).toHaveAttribute('aria-busy', 'true');
  await expect(table.locator('caption')).toContainText('불러오는 중');
  await expect(table.getByRole('row')).toHaveCount(21);
  await expect(liveRegion(page)).not.toHaveText('3페이지로 이동했습니다.');

  release();
  await expect(table.getByRole('row')).toHaveCount(6);
  await expect(table).not.toHaveAttribute('aria-busy', 'true');
  await expect(liveRegion(page)).toHaveText('3페이지로 이동했습니다.');
});

test('화면을 그리다 예외가 나면 메뉴를 남기고 한국어 안내를 보인다', async ({ page }) => {
  const errors: string[] = [];
  page.on('pageerror', (error) => errors.push(error.message));
  // 대시보드 숫자 응답을 화면이 예상하지 않은 모양(items 없음)으로 바꿔 그리는 중 예외를 낸다
  await page.route(/\/api\/admin\/dashboard\/weekly-counts$/, async (route) => {
    await route.fulfill({ status: 200, json: { since: '2026-12-14' } });
  });
  await openLoggedIn(page, '/');

  await expect(
    page.getByRole('heading', { level: 1, name: '화면을 표시하지 못했습니다', exact: true }),
  ).toBeVisible();
  await expect(page.getByRole('navigation', { name: '관리자 메뉴' })).toBeVisible();
  await expect(page.getByText('Unexpected Application Error')).toHaveCount(0);
  await expect(page.getByRole('link', { name: '대시보드로 가기' })).toBeVisible();
  await expectNoViolations(page);
});

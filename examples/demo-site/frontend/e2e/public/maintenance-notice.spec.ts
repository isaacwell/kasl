import { type Page, expect, test } from '@playwright/test';
import {
  type Theme,
  expectNoHorizontalScroll,
  expectNoViolations,
  open,
  openForAxe,
  watch,
} from './helpers.ts';

/*
 * 시스템 점검 예정 안내: 관리자가 적은 점검 일정을 시작 72시간 전부터 끝 예정까지 머리글 아래에 보인다.
 * 응답은 첫 HTML에 실려 오므로(`MaintenanceNoticeLayoutData`) 화면이 뜬 뒤 API를 부르지 않는다.
 * 가짜 서버의 `maintenance` 패치: `upcoming`은 하루 뒤 시작, `ongoing`은 한 시간 전 시작, `later`는 열흘 뒤 시작, `ended`는 끝났다.
 */

const notice = (page: Page) => page.getByRole('region', { name: '시스템 점검 안내' });

test.describe('시스템 점검 예정 안내', () => {
  test('안내 기간이면 머리글 아래, 본문 앞에 이름 붙은 영역으로 보이고 API를 따로 부르지 않는다', async ({
    page,
  }) => {
    const problems = watch(page);
    await open(page, '/', { maintenance: 'upcoming' });

    await expect(notice(page)).toBeVisible();
    await expect(notice(page)).toContainText('시스템 점검 예정:');
    await expect(notice(page)).toContainText('까지 사이트를 이용할 수 없습니다.');
    await expect(notice(page).locator('time')).toHaveCount(2);
    await expect(notice(page)).toContainText('점검 내용: 서버 이전');
    // 알림 영역이 아니고 떠 있지 않다: 배치 안에 있어 내용을 덮지 않는다
    await expect(notice(page)).not.toHaveAttribute('aria-live');
    expect(await notice(page).evaluate((element) => getComputedStyle(element).position)).toBe(
      'static',
    );
    const order = await page.evaluate(() => {
      const header = document.querySelector('header');
      const region = document.querySelector('section[data-kasl-maintenance-notice]');
      const main = document.querySelector('main');
      if (header === null || region === null || main === null) return null;
      return {
        afterHeader: Boolean(
          header.compareDocumentPosition(region) & Node.DOCUMENT_POSITION_FOLLOWING,
        ),
        beforeMain: Boolean(
          region.compareDocumentPosition(main) & Node.DOCUMENT_POSITION_FOLLOWING,
        ),
      };
    });
    expect(order).toEqual({ afterHeader: true, beforeMain: true });
    expect(problems.apiCalls.filter((call) => call.includes('maintenance-notice'))).toEqual([]);
    expect(problems.errors).toEqual([]);
  });

  test('시작한 뒤에는 "점검 중"과 끝 예정 시각만 적는다', async ({ page }) => {
    await open(page, '/about', { maintenance: 'ongoing' });

    await expect(notice(page)).toContainText('시스템 점검 중:');
    await expect(notice(page).locator('time')).toHaveCount(1);
  });

  test('영어판은 영어로 적고, 영어로 적은 내용이 없으면 한국어 내용을 대신 보이지 않는다', async ({
    page,
  }) => {
    await open(page, '/en/', { maintenance: 'upcoming' });

    const region = page.getByRole('region', { name: 'System maintenance notice' });
    await expect(region).toContainText('Scheduled system maintenance:');
    await expect(region.locator('time')).toHaveCount(2);
    await expect(region).not.toContainText('서버 이전');
  });

  for (const state of ['none', 'later', 'ended'] as const) {
    test(`안내 기간이 아니면(${state}) 그리지 않는다`, async ({ page }) => {
      await open(page, '/', { maintenance: state });

      await expect(page.locator('main h1')).toBeVisible();
      await expect(page.locator('[data-kasl-maintenance-notice]')).toHaveCount(0);
    });
  }

  test('320px에서 줄을 바꿔 내려오고 가로 스크롤이 없다', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 640 });
    await open(page, '/', { maintenance: 'upcoming' });

    await expect(notice(page)).toBeVisible();
    await expectNoHorizontalScroll(page);
  });
});

test.describe('접근성 검사 (axe): 시스템 점검 예정 안내', () => {
  for (const theme of ['light', 'dark'] satisfies Theme[]) {
    test(`점검 예정 (${theme})`, async ({ page }) => {
      await openForAxe(
        page,
        '/',
        theme,
        { maintenance: 'upcoming' },
        'section[data-kasl-maintenance-notice]',
      );
      await expectNoViolations(page);
    });

    test(`점검 중 (${theme})`, async ({ page }) => {
      await openForAxe(
        page,
        '/about',
        theme,
        { maintenance: 'ongoing' },
        'section[data-kasl-maintenance-notice="ongoing"]',
      );
      await expectNoViolations(page);
    });
  }
});

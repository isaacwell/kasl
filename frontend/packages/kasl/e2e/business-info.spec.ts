import { type Page, expect, test } from '@playwright/test';
import {
  LOCALHOST,
  SAVED_AT,
  actionStatus,
  expectNoViolations,
  failedStatus,
  h1,
  menuLink,
  openForAxe,
  openLoggedIn,
  present,
  useTheme,
  world,
} from './auth-helpers.ts';

/*
 * 사업자 정보 (`/business-info`): 물건이나 유료 서비스를 파는 사이트의 최고관리자가, 방문자에게 표시하는 판매자의 정보를 적는다
 * (전자상거래법 제10조 ①, 제13조 ①). 가짜 서버의 처음 상태는 팔지 않는 사이트다. `selling` 패치로 파는 사이트로 바꾸고,
 * `businessInfo` 패치로 채운다. 공개 화면의 표시는 부품 견본(`/public.html`)과 `test/business-info.test.tsx`가 본다.
 */

test.use({ baseURL: LOCALHOST });

const main = (page: Page) => page.getByRole('main');
const field = (page: Page, name: RegExp) => main(page).getByRole('textbox', { name });

async function noSideScroll(page: Page): Promise<void> {
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
    ),
  ).toBeLessThanOrEqual(0);
}

test.describe('사업자 정보', () => {
  test('팔지 않는 사이트에는 메뉴가 없고 주소로 열어도 화면이 없다', async ({ page }) => {
    await openLoggedIn(page, '/');
    await menuLink(page, '운영 주체의 법적 성격');
    await expect(page.getByRole('link', { name: '사업자 정보' })).toHaveCount(0);
    await expect(page.getByText('거래 기록')).toHaveCount(0);

    await page.goto('/business-info');
    await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
    await expect(h1(page, '사업자 정보')).toHaveCount(0);
  });

  test('메뉴에서 열어 키보드로 모두 입력해 저장하면 표시하고 있다고 알리고, 다시 열어도 남아 있다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/', { selling: true });
    await (await menuLink(page, '사업자 정보')).click();
    await expect(h1(page, '사업자 정보')).toBeVisible();
    await expect(main(page)).toContainText('입력하지 않은 것이 있습니다');
    await expect(main(page)).not.toContainText('KASL');

    await field(page, /^대표자 성명/).focus();
    await page.keyboard.type('김하늘');
    await page.keyboard.press('Tab');
    await page.keyboard.type('서울특별시 중구 세종대로 110');
    await page.keyboard.press('Tab');
    await page.keyboard.press('Tab');
    await page.keyboard.type('02-0000-0000');
    await page.keyboard.press('Tab');
    await page.keyboard.type('help@example.org');
    await page.keyboard.press('Tab');
    await page.keyboard.type('123-45-67891');
    await main(page)
      .getByRole('radio', { name: /^신고했습니다/ })
      .focus();
    await page.keyboard.press('Space');
    await field(page, /^통신판매업 신고번호/).fill('제2026-서울중구-0000호');
    await field(page, /^신고를 받은 기관/).fill('서울특별시 중구청');
    await main(page)
      .getByRole('radio', { name: /^가입 대상이 아닙니다/ })
      .focus();
    await page.keyboard.press('Space');
    await page.keyboard.press('Tab');
    await expect(main(page).getByRole('button', { name: '저장' })).toBeFocused();
    await page.keyboard.press('Enter');

    await expect(actionStatus(page, SAVED_AT)).toBeVisible();
    await expect(main(page)).toContainText('사업자 정보를 모두 입력했고');
    await page.reload();
    await expect(field(page, /^대표자 성명/)).toHaveValue('김하늘');
    await expect(field(page, /^통신판매업 신고번호/)).toHaveValue('제2026-서울중구-0000호');
  });

  test('빠진 칸이 있으면 저장하지 않고 화면의 첫 칸으로 초점을 옮긴다', async ({ page }) => {
    await openLoggedIn(page, '/business-info', { selling: true });

    await main(page).getByRole('button', { name: '저장' }).click();

    await expect(field(page, /^대표자 성명/)).toBeFocused();
    await expect(field(page, /^대표자 성명/)).toHaveAccessibleDescription(
      /꼭 표시해야 하는 정보입니다/,
    );
  });

  test('다른 관리자가 먼저 저장했으면 덮어쓰지 않고, 다시 불러온 뒤 저장할 수 있다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/business-info', { selling: true, businessInfo: 'complete' });
    await field(page, /^전화번호/).fill('02-0000-1111');
    await world(page, { touchBusinessInfo: true });

    await main(page).getByRole('button', { name: '저장' }).click();
    await expect(failedStatus(page, '다른 곳에서 먼저 수정했습니다.')).toBeVisible();
    await main(page).getByRole('button', { name: '최신 내용 다시 불러오기' }).click();

    await expect(field(page, /^대표자 성명/)).toHaveValue('이바다');
    await main(page).getByRole('button', { name: '저장' }).click();
    await expect(actionStatus(page, SAVED_AT)).toBeVisible();
  });

  test('대시보드의 사이트 공개 준비에 사업자 정보 단계가 있고, 채우면 마친 단계로 센다', async ({
    page,
  }) => {
    const launch = page.getByRole('region', { name: '사이트 공개 준비' });
    await openLoggedIn(page, '/', { selling: true });
    await expect(launch).toContainText('9단계 가운데 6단계 완료');
    await expect(launch.getByRole('link', { name: /사업자 정보/ }).first()).toBeVisible();

    await world(page, { businessInfo: 'complete' });
    await page.reload();
    await expect(launch).toContainText('9단계 가운데 7단계 완료');
  });
});

test.describe('axe 접근성 검사 (위반 0건): 사업자 정보', () => {
  for (const theme of ['light', 'dark'] as const) {
    for (const width of [320, 1280]) {
      test(`${theme} 테마, ${width}px: 모든 칸이 보이는 상태`, async ({ page }) => {
        await page.setViewportSize({ width, height: 800 });
        await useTheme(page, theme);
        await openForAxe(page, '/business-info', { selling: true, businessInfo: 'complete' });
        await present(page, 'main form');

        await noSideScroll(page);
        await expectNoViolations(page);
      });
    }
  }
});

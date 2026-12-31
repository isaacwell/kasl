import { type Page, expect, test } from '@playwright/test';
import {
  LOCALHOST,
  expectNoViolations,
  h1,
  menuLink,
  openForAxe,
  openLoggedIn,
  present,
  useTheme,
} from './auth-helpers.ts';

/*
 * 분리 보관한 거래 기록 (`/trade-records`): 물건이나 유료 서비스를 파는 사이트의 최고관리자가 탈퇴한 구매자의 거래 기록을 찾는다
 * (전자상거래법 제6조). 찾는 말 없이는 목록이 없고, 수정과 삭제가 없다.
 */

test.use({ baseURL: LOCALHOST });

const SELLING = { selling: true, reauthenticated: true } as const;
const main = (page: Page) => page.getByRole('main');
const box = (page: Page) => main(page).getByRole('searchbox', { name: /^구매자나 거래 번호/ });

async function noSideScroll(page: Page): Promise<void> {
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
    ),
  ).toBeLessThanOrEqual(0);
}

test.describe('분리 보관한 거래 기록', () => {
  test('팔지 않는 사이트에는 메뉴가 없고 주소로 열어도 화면이 없다', async ({ page }) => {
    await openLoggedIn(page, '/', { reauthenticated: true });
    await menuLink(page, '법적 보류');
    await expect(page.getByRole('link', { name: '분리 보관한 거래 기록' })).toHaveCount(0);

    await page.goto('/trade-records');
    await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
    await expect(h1(page, '분리 보관한 거래 기록')).toHaveCount(0);
  });

  test('메뉴에서 열어 키보드로 찾고, 열면 내용의 제목으로, 닫으면 결과의 제목으로 초점이 간다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/', SELLING);
    await (await menuLink(page, '분리 보관한 거래 기록')).click();
    await expect(h1(page, '분리 보관한 거래 기록')).toBeVisible();
    await expect(main(page).getByRole('table')).toHaveCount(0);
    await expect(main(page)).not.toContainText('KASL');

    await box(page).focus();
    await page.keyboard.type('박바람');
    await page.keyboard.press('Enter');
    const row = main(page).getByRole('row', { name: /ORD-2026-000123/ });
    await expect(row).toBeVisible();
    // 찾는 말은 개인정보라서 주소에 두지 않는다
    expect(page.url()).not.toContain('q=');

    await row.getByRole('button', { name: 'ORD-2026-000123 관리' }).focus();
    await page.keyboard.press('Enter');
    await expect(page.getByRole('menuitem', { name: '기록 열람' })).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(main(page).getByRole('heading', { name: '거래 기록의 내용' })).toBeFocused();
    await expect(main(page)).toContainText('파기 예정일이 되면 시스템이 이 기록을 자동으로 파기');
    await expect(main(page)).toContainText('전자상거래법 시행령 제6조 ① 제2호');
    await expect(main(page).getByRole('button', { name: /수정|삭제/ })).toHaveCount(0);

    await main(page).getByRole('button', { name: '닫기' }).focus();
    await page.keyboard.press('Enter');
    await expect(main(page).getByRole('heading', { name: '검색한 거래 기록' })).toBeFocused();
  });

  test('찾는 말이 짧으면 요청하지 않고 칸에서 알리며, 찾은 기록이 없으면 까닭을 알린다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/trade-records', SELLING);
    await box(page).fill('박');
    await box(page).press('Enter');
    await expect(box(page)).toBeFocused();
    await expect(box(page)).toHaveAccessibleDescription(/2글자 이상/);

    await box(page).fill('없는 사람');
    await box(page).press('Enter');
    await expect(main(page)).toContainText('일치하는 거래 기록이 없습니다');
  });
});

test.describe('이름을 받지 않은 구매자와 같은 거래의 기록', () => {
  test('이름이 없는 기록은 글자로 알리고, 거래 번호가 같은 다른 기록을 열면 초점이 그 내용의 제목으로 간다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/trade-records', SELLING);
    await box(page).fill('ORD-2026-000123');
    await box(page).press('Enter');
    await expect(
      main(page).getByRole('row', { name: /소비자의 불만 또는 분쟁처리에 관한 기록/ }),
    ).toContainText('받지 않음');

    const contract = main(page).getByRole('row', { name: /계약 또는 청약철회/ });
    await contract.getByRole('button', { name: 'ORD-2026-000123 관리' }).click();
    await page.getByRole('menuitem', { name: '기록 열람' }).click();
    await expect(
      main(page).getByRole('heading', { name: '거래 번호가 같은 다른 기록' }),
    ).toBeVisible();
    await main(page)
      .getByRole('button', { name: /^소비자의 불만 또는 분쟁처리에 관한 기록\(.*\) 열람$/ })
      .press('Enter');
    await expect(main(page).getByRole('heading', { name: '거래 기록의 내용' })).toBeFocused();
    await expect(main(page).locator('dl')).toContainText('제6조 ① 제4호');
    await expect(main(page).locator('dl > div').filter({ hasText: '구매자 이름' })).toContainText(
      '보관한 값이 없습니다',
    );
  });
});

test.describe('axe 접근성 검사 (위반 0건): 분리 보관한 거래 기록', () => {
  for (const theme of ['light', 'dark'] as const) {
    for (const width of [320, 1280]) {
      test(`${theme} 테마, ${String(width)}px: 찾은 결과와 연 기록`, async ({ page }) => {
        await page.setViewportSize({ width, height: 800 });
        await useTheme(page, theme);
        await openForAxe(page, '/trade-records', SELLING);
        await box(page).fill('박바람');
        await box(page).press('Enter');
        await main(page).getByRole('button', { name: 'ORD-2026-000123 관리' }).click();
        await page.getByRole('menuitem', { name: '기록 열람' }).click();
        await present(page, 'main dl');

        await noSideScroll(page);
        await expectNoViolations(page);
      });
    }
  }
});

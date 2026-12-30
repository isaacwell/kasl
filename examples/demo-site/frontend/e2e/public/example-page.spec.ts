import { expect, test } from '@playwright/test';
import {
  SITE,
  type Theme,
  expectNoViolations,
  h1,
  main,
  mainNav,
  open,
  openForAxe,
  tabTo,
} from './helpers.ts';

/*
 * 견본 페이지(단일 페이지형)의 공개 화면: 관리자가 고치는 페이지 하나. 언어마다 언어판이 하나씩이다.
 */

test.describe('화면 구조', () => {
  test('페이지', async ({ page }) => {
    await open(page, '/example-page');

    await expect(main(page)).toMatchAriaSnapshot(`
      - article:
        - heading "재단 소개" [level=1]
        - heading "하는 일" [level=2]
        - paragraph
        - img "잔디밭 너머로 보이는 재단 건물"
        - heading "찾아오는 길" [level=2]
        - paragraph
    `);
    // 관리자가 정한 제목이 탭 제목이다
    await expect(page).toHaveTitle(`재단 소개 - ${SITE}`);
  });
});

test('메뉴로 들어오면 제목이 데이터에서 온 제목으로 바뀌고 초점이 그 제목으로 간다', async ({
  page,
}) => {
  await open(page, '/about');

  await tabTo(page, mainNav(page).getByRole('link', { name: '인사말' }));
  await page.keyboard.press('Enter');

  await expect(h1(page, '재단 소개')).toBeFocused();
  await expect(page).toHaveTitle(`재단 소개 - ${SITE}`);
});

test('메뉴에 있는데 아직 저장하지 않은 언어판의 주소는 404이고 준비 중이라고 안내한다', async ({
  page,
}) => {
  const response = await page.goto('/en/example-page');

  expect(response?.status()).toBe(404);
  // 서버가 준 첫 HTML도 화면과 같은 제목이다
  const html = (await response?.text()) ?? '';
  expect(html).toContain('<h1>This page is not ready yet</h1>');
  expect(html).not.toContain('Page not found');
  await expect(h1(page, 'This page is not ready yet')).toBeVisible();

  // 화면 안에서 언어를 바꿔 들어와도 같은 화면이다
  await open(page, '/example-page');
  await page
    .getByRole('navigation', { name: '언어' })
    .getByRole('link', { name: 'English' })
    .click();
  await expect(h1(page, 'This page is not ready yet')).toBeFocused();
});

test.describe('접근성 검사 (axe)', () => {
  for (const theme of ['light', 'dark'] satisfies Theme[]) {
    test(`페이지 (${theme})`, async ({ page }) => {
      await openForAxe(page, '/example-page', theme, {}, 'main [data-kasl-body] img');
      await expectNoViolations(page);
    });
  }
});

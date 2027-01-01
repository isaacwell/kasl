import { type Page, expect, test } from '@playwright/test';
import { expectNoViolations, liveRegion, main, open, openForAxe, tabTo } from './helpers.ts';

/*
 * "도움이 됐나요" 투표: 비회원이 개인정보가 아닌 답을 보낸다. 세는 것은 백엔드의 테스트(`HelpfulVoteTest`)가 본다.
 */

const API = '**/api/public/site/helpful-votes*';
const yes = (page: Page) => main(page).getByRole('button', { name: '도움이 되었습니다' });

test('키보드로 답하면 결과를 글과 화면 낭독기로 알리고, 한 화면에서 두 번 보내지 않는다', async ({
  page,
}) => {
  const bodies: unknown[] = [];
  await page.route(API, async (route) => {
    bodies.push(route.request().postDataJSON());
    await route.fulfill({ json: { helpful: 3 } });
  });
  await open(page, '/about');

  await tabTo(page, yes(page));
  await page.keyboard.press('Enter');

  const done = '답해 주셔서 고맙습니다. 지금까지 도움이 됐다는 답이 3번 있었습니다.';
  await expect(main(page).getByText(done)).toBeVisible();
  await expect(liveRegion(page)).toHaveText(done);
  await expect(yes(page)).toBeFocused();
  await expect(yes(page)).toHaveAttribute('aria-disabled', 'true');
  await page.keyboard.press('Enter');
  expect(bodies).toEqual([{ page: 'ABOUT', helpful: true }]);
});

test('연결이 끊기면 알리고 다시 보낼 수 있다', async ({ page }) => {
  await page.route(API, (route) => route.abort());
  await open(page, '/about');

  await yes(page).click();

  await expect(main(page).getByRole('alert')).toContainText('처리됐는지 확인하지 못했습니다');
  await expect(yes(page)).toHaveAttribute('aria-disabled', 'false');
});

test('접근성 검사(axe)에 걸리는 것이 없다', async ({ page }) => {
  await openForAxe(page, '/about', 'light');

  await expectNoViolations(page);
});

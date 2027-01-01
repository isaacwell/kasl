import { type Page, type Route, expect, test } from '@playwright/test';
import { expectNoViolations, h1, liveRegion, main, open, openForAxe, tabTo } from './helpers.ts';

/*
 * 견적 요청서 만들기: 비회원이 답을 보내고 그 자리에서 파일을 받는다.
 * 파일을 만드는 것은 백엔드의 테스트(`EstimateSheetTest`)가 보고, 여기서는 화면이 응답을 다루는 것을 본다.
 */

const API = '**/api/public/site/estimate-sheets*';
const submit = (page: Page) => main(page).getByRole('button', { name: '파일 만들기' });

async function fill(page: Page): Promise<void> {
  await tabTo(page, main(page).getByLabel(/^프로젝트 이름/));
  await page.keyboard.type('홈페이지 개편');
  await page.keyboard.press('Tab');
  await page.keyboard.press('Space');
  await tabTo(page, main(page).getByLabel(/^요청 사항/));
  await page.keyboard.type('기존 글을 옮겨 주세요.');
}

async function answer(page: Page, reply: (route: Route) => Promise<void>): Promise<void> {
  await page.route(API, reply);
}

test('사이트 소개의 링크로 찾아간다', async ({ page }) => {
  await open(page, '/about');

  await main(page).getByRole('link', { name: '견적 요청서 만들기' }).click();

  await expect(h1(page)).toHaveText('견적 요청서 만들기');
});

test('키보드로 채워 보내면 파일을 받고, 받았다는 것을 글과 화면 낭독기로 알린다', async ({
  page,
}) => {
  const bodies: unknown[] = [];
  await answer(page, async (route) => {
    bodies.push({
      body: route.request().postDataJSON() as unknown,
      token: (route.request().headers()['x-xsrf-token'] ?? '') !== '',
    });
    await route.fulfill({
      contentType: 'text/plain; charset=utf-8',
      headers: {
        'Content-Disposition': `attachment; filename*=UTF-8''${encodeURIComponent('견적 요청서.txt')}`,
      },
      body: '견적 요청서',
    });
  });
  await open(page, '/estimate-sheet');
  await fill(page);
  const download = page.waitForEvent('download');

  await tabTo(page, submit(page));
  await page.keyboard.press('Enter');

  expect((await download).suggestedFilename()).toBe('견적 요청서.txt');
  const done = '견적 요청서.txt 파일을 만들었습니다. 브라우저의 다운로드 목록에서 확인하세요.';
  await expect(main(page).getByText(done)).toBeVisible();
  await expect(liveRegion(page)).toHaveText(done);
  await expect(submit(page)).toBeFocused();
  expect(bodies).toEqual([
    {
      body: { project: '홈페이지 개편', work: 'NEW_SITE', details: '기존 글을 옮겨 주세요.' },
      token: true,
    },
  ]);
});

test('비운 필수 칸으로 초점을 옮기고, 보내지 않는다', async ({ page }) => {
  let sent = 0;
  await answer(page, async (route) => {
    sent += 1;
    await route.abort();
  });
  await open(page, '/estimate-sheet');

  await submit(page).click();

  await expect(main(page).getByLabel(/^프로젝트 이름/)).toBeFocused();
  await expect(main(page).getByText('프로젝트 이름을 입력해 주세요.')).toBeVisible();
  await expect(main(page).getByText('필요한 일을 선택해 주세요.')).toBeVisible();
  expect(sent).toBe(0);
});

test('횟수를 넘으면 언제 다시 할 수 있는지 알리고, 입력한 값은 남는다', async ({ page }) => {
  await answer(page, (route) =>
    route.fulfill({
      status: 429,
      contentType: 'application/problem+json',
      headers: { 'Retry-After': '300' },
      body: JSON.stringify({ status: 429, title: '요청이 너무 많습니다' }),
    }),
  );
  await open(page, '/estimate-sheet');
  await fill(page);

  await submit(page).click();

  await expect(main(page).getByRole('alert')).toContainText('5분쯤 뒤에 다시 시도해 주세요');
  await expect(main(page).getByLabel(/^프로젝트 이름/)).toHaveValue('홈페이지 개편');
});

test('접근성 검사(axe)에 걸리는 것이 없다', async ({ page }) => {
  await openForAxe(page, '/estimate-sheet', 'light');

  await expectNoViolations(page);
});

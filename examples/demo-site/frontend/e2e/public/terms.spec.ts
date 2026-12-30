import { expect, test } from '@playwright/test';
import {
  SITE,
  type Theme,
  expectNoHorizontalScroll,
  expectNoViolations,
  h1,
  main,
  open,
  openForAxe,
  tabTo,
  watch,
} from './helpers.ts';

/*
 * 이용약관의 공개 화면 (`/terms`, `/terms/:version`, `/terms/:version/comparison`). 라우트와 푸터 링크는 신고 모듈이 더한다. 처리방침 화면과 같은 부품이라
 * 목차의 동작은 `privacy.spec.ts`가 본다. 가짜 서버의 처음 상태에는 시행한 이용약관이 없다.
 */

test('시행한 버전이 없으면 404가 아니라 "준비 중"이고, 없는 버전은 404 상태 코드와 404 화면이다', async ({
  page,
}) => {
  const problems = watch(page);
  await open(page, '/about');
  // 푸터의 링크로 들어온다(키보드)
  const link = page.getByRole('contentinfo').getByRole('link', { name: '이용약관' });
  await tabTo(page, link);
  await page.keyboard.press('Enter');
  await expect(h1(page, '이용약관')).toBeFocused();
  await expect(main(page)).toContainText('이용약관을 준비하고 있습니다.');
  expect(problems.errors).toEqual([]);

  const reply = await page.request.get('/terms');
  expect(reply.status()).toBe(200);
  expect(await reply.text()).toContain('이용약관을 준비하고 있습니다.');
  expect((await page.request.get('/terms/1')).status()).toBe(404);
  expect((await page.request.get('/terms/abc')).status()).toBe(404);
  await page.goto('/terms/9');
  await expect(h1(page, '페이지를 찾을 수 없습니다')).toBeVisible();
});

test('시행 중인 약관: 첫 HTML에 서버가 본문과 초기 데이터를 채워, 화면이 API를 다시 부르지 않는다', async ({
  page,
}) => {
  await open(page, '/', { terms: 'current' });
  const html = await (await page.request.get('/terms')).text();
  expect(html).toMatch(new RegExp(`<title>.*이용약관 - ${SITE}</title>`));
  expect(html).toContain('이 약관은 데모문화재단 홈페이지의');

  const problems = watch(page);
  await page.goto('/terms');
  await expect(h1(page, /이용약관$/)).toBeVisible();
  await expect(main(page).getByRole('heading', { level: 2, name: '제1조(목적)' })).toBeVisible();
  // 목차는 본문의 조 제목으로 만든다. 개인정보 요구 링크는 처리방침에만 있다
  await expect(main(page).getByRole('navigation', { name: '목차' }).getByRole('link')).toHaveText([
    '제1조(목적)',
    '제2조(이용 제한)',
  ]);
  await expect(main(page).getByRole('link', { name: /개인정보 열람/ })).toHaveCount(0);
  expect(problems.apiCalls.filter((url) => url.includes('/terms'))).toEqual([]);
  expect(problems.errors).toEqual([]);
});

test('다음 버전이 예고 중이면 시행일을 알리고, 예고 중인 버전과 이전 버전을 볼 수 있다', async ({
  page,
}) => {
  await open(page, '/terms', { terms: 'upcoming' });
  await expect(main(page).getByText(/새 이용약관\(버전 3\)이 시행됩니다\./)).toBeVisible();
  // 불리한 변경이 아니면 그렇게 말하지 않는다. 시행 중인 버전의 번호와 시행일은 제목 아래에 있다
  await expect(main(page)).not.toContainText('불리한 변경이 있습니다');
  await expect(main(page).getByText(/^버전 2 · .+부터 시행$/)).toBeVisible();

  await main(page).getByRole('link', { name: '시행 예정인 약관 보기' }).click();
  await expect(page).toHaveURL(/\/terms\/3$/);
  await expect(h1(page, '시행 예정인 이용약관(버전 3)')).toBeFocused();
  await expect(main(page).getByText(/^아직 시행 전인 이용약관입니다\./)).toBeVisible();

  await main(page).getByRole('link', { name: '지금 시행 중인 이용약관 보기' }).click();
  await expect(page).toHaveURL(/\/terms$/);
  await main(page)
    .getByRole('link', { name: /^버전 1 \(/ })
    .click();
  await expect(h1(page, '이용약관 버전 1')).toBeFocused();
  await expect(main(page).getByText('지금은 적용하지 않는 이전 버전입니다.')).toBeVisible();
});

test('예고한 변경이 회원에게 불리하면 그 사실과 다시 동의를 받는다는 것을 알린다', async ({
  page,
}) => {
  await open(page, '/terms', { terms: 'upcoming-adverse' });
  await expect(main(page)).toContainText(
    '불리한 변경이 있습니다. 시행되면 로그인한 회원에게 다시 동의를 받습니다.',
  );
  await expectNoViolations(page);
});

test('이전 버전과의 비교: 조가 하나 끼어 뒤의 번호가 밀려도 같은 조끼리 짝짓고, 번호만 바뀐 줄을 따로 센다', async ({
  page,
}) => {
  await open(page, '/terms/3', { terms: 'upcoming' });
  await main(page).getByRole('link', { name: '이전 버전과 비교 (버전 2)' }).click();

  await expect(page).toHaveURL(/\/terms\/3\/comparison$/);
  await expect(h1(page, '이용약관 버전 3과 버전 2의 비교')).toBeFocused();
  const rows = main(page).getByRole('table').getByRole('row');
  const renumbered = rows.filter({ hasText: '번호만 바뀜' });
  await expect(renumbered).toHaveCount(1);
  await expect(renumbered).toContainText('제2조(이용 제한)');
  await expect(renumbered).toContainText('제3조(이용 제한)');
  await expect(rows.filter({ hasText: '제2조(용어)' })).toContainText('추가됨');
  await expect(main(page).getByText(/글은 같고 번호만 변경된 곳이 1곳 있습니다\./)).toBeVisible();
  await expect(main(page).getByRole('link', { name: '버전 3 전체 보기' })).toHaveAttribute(
    'href',
    '/terms/3',
  );
});

test('영어 화면: 둘레의 문구는 영어이고 문서는 같다', async ({ page }) => {
  await open(page, '/en/terms', { terms: 'upcoming' });

  await expect(h1(page, /^Terms of Use/)).toBeVisible();
  await expect(main(page).getByRole('heading', { level: 2, name: '제1조(목적)' })).toBeVisible();
  await expect(
    page.getByRole('contentinfo').getByRole('link', { name: 'Terms of Use' }),
  ).toHaveAttribute('href', '/en/terms');
});

test.describe('axe 접근성 검사 (위반 0건): 이용약관', () => {
  for (const theme of ['light', 'dark'] satisfies Theme[]) {
    test(`${theme} 테마: 준비 중, 시행 중인 버전과 예고, 이전 버전, 비교`, async ({ page }) => {
      await openForAxe(page, '/terms', theme, {}, '[data-kasl-preparing]');
      await expectNoViolations(page);

      await openForAxe(page, '/terms', theme, { terms: 'upcoming' });
      await expectNoViolations(page);

      await openForAxe(page, '/terms/1', theme, { terms: 'upcoming' });
      await expectNoViolations(page);

      await openForAxe(page, '/terms/3/comparison', theme, { terms: 'upcoming' }, 'main tbody tr');
      await expectNoViolations(page);
    });
  }

  test('좁은 화면(320px): 가로 스크롤이 없고 위반이 없다', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openForAxe(page, '/terms', 'light', { terms: 'upcoming' });

    await expectNoHorizontalScroll(page);
    await expectNoViolations(page);
  });
});

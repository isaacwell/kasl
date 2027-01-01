import { expect, test } from '@playwright/test';
import { expectNoViolations, h1, main, open, watch, world } from './helpers.ts';

/*
 * 비회원에게 공개하는 회원 글의 견본(회원 이야기) 가운데 글이 없어도 확인할 수 있는 것. 가짜 서버에는 이 기능의 글이 없다: 등록부터 신고, 조치,
 * 의견 제출까지는 실제 서버 E2E(`e2e/real/open-post.spec.ts`)가 확인한다.
 */

test('사이트 소개에서 들어간 목록은 로그인하지 않아도 열리고, 회원 API를 호출하지 않는다', async ({
  page,
}) => {
  const problems = watch(page);
  const memberCalls: string[] = [];
  page.on('request', (request) => {
    if (request.url().includes('/api/member/open-posts')) memberCalls.push(request.url());
  });
  await world(page, { reset: true });
  // 첫 HTML에서 바로 연 화면: 서버가 넣은 초기 데이터를 사용한다
  await open(page, '/open-posts');
  await expect(h1(page, '회원 이야기')).toBeVisible();
  await expect(main(page)).toContainText('아직 등록된 글이 없습니다.');
  await expectNoViolations(page);
  expect(memberCalls).toEqual([]);
  expect(problems.errors).toEqual([]);

  await open(page, '/about');
  await expect(main(page).getByRole('link', { name: '회원 이야기' })).toHaveAttribute(
    'href',
    '/open-posts',
  );
});

test('등록과 내 글은 회원 전용 화면이라 로그인 화면으로 보내고, 없는 글은 404다', async ({
  page,
}) => {
  await world(page, { reset: true });
  for (const path of ['/open-posts/new', '/open-posts/mine', '/open-posts/mine/1/edit']) {
    await page.route('**/api/member/open-posts/**', (route) =>
      route.fulfill({ status: 401, contentType: 'application/problem+json', body: '{}' }),
    );
    await page.goto(path);
    await expect(page).toHaveURL(new RegExp(`/member/login\\?next=${encodeURIComponent(path)}$`));
  }
  expect((await page.request.get('/open-posts/1')).status()).toBe(404);
});

import {
  ADMIN,
  expect,
  h1,
  loginAsAdmin,
  main,
  menuLink,
  nav,
  reauthenticate,
  test,
} from './helpers.ts';

/*
 * 관리자 화면 전체 훑기: 메뉴에 있는 모든 화면과 그 아래의 만들기·하위 화면을 실제 서버로 열어,
 * 화면이 부른 API가 하나도 실패하지 않고(4xx·5xx 없음) 오류 상태가 그려지지 않는지 본다.
 * 가짜 API와 실제 API의 주소·인자·응답 모양이 어긋나면 여기서 걸린다. 화면마다의 동작은 다른 테스트가 본다.
 */

/** 메뉴에 없는 하위 화면(관리자 주소 아래) */
const MORE = [
  '/account',
  '/popup-zone/new',
  '/board-posts/new',
  '/example-posts/new',
  '/example-ordered-items/new',
  '/forms/contact',
  '/accounts/new',
  '/roles/new',
  '/audit-logs/seals',
  '/reviews/access',
  '/reviews/accounts',
  '/reviews/dormant-accounts',
  '/reviews/plan',
  '/reviews/plan/new',
  '/reviews/training',
  '/reviews/training/new',
  '/reviews/records',
];

test('메뉴의 모든 화면과 하위 화면이 실패한 API 호출 없이 열린다', async ({ page, signedIn }) => {
  test.setTimeout(180_000);
  await loginAsAdmin(page, signedIn);
  // 재인증이 필요한 화면들을 위해 먼저 한 번 재인증한다(5분 동안 유효)
  await (await menuLink(page, '계정 관리')).click();
  await reauthenticate(page);
  await expect(h1(page, '계정 관리')).toBeVisible();

  // 접힌 묶음의 링크까지 모두 모은다
  const hrefs = await nav(page)
    .getByRole('link', { includeHidden: true })
    .evaluateAll((links) => links.map((link) => link.getAttribute('href') ?? ''));
  const paths = [...new Set([...hrefs, ...MORE.map((path) => `${ADMIN}${path}`)])];
  expect(paths.length).toBeGreaterThan(25);

  const failed: string[] = [];
  page.on('response', (response) => {
    const url = new URL(response.url());
    if (url.pathname.startsWith('/api/') && response.status() >= 400) {
      failed.push(
        `${String(response.status())} ${response.request().method()} ${url.pathname}${url.search}`,
      );
    }
  });
  for (const path of paths) {
    await page.goto(path);
    await expect(page.getByRole('heading', { level: 1 }), path).toBeVisible();
    await page.waitForLoadState('networkidle');
    await expect(main(page).getByRole('alert'), path).toHaveCount(0);
    await expect(main(page), path).not.toContainText('불러오지 못했습니다');
    await expect(page.getByRole('heading', { level: 1 }), path).not.toHaveText(
      /페이지를 찾을 수 없습니다|접근 권한/,
    );
  }
  expect(failed).toEqual([]);
});

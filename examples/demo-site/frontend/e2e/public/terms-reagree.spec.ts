import { type Page, expect, test } from '@playwright/test';
import {
  type FakeWorldPatch,
  chooseTheme,
  expectNoHorizontalScroll,
  expectNoViolations,
  h1,
  liveRegion,
  main,
  mounted,
  open,
  smallTargets,
  tabTo,
  world,
} from './helpers.ts';

/*
 * 회원에게 불리한 이용약관 변경의 재동의. 가짜 서버의 견본 회원은 버전 1에 동의했고, `terms: 'adverse'`는 불리한 변경인 버전 2가,
 * `adverse-again`은 그 뒤 버전 3도 시행된 상태다. 시행 화면(관리자)은 코어의 `e2e/terms.spec.ts`가 본다.
 */

const banner = (page: Page) => page.getByRole('region', { name: '변경된 이용약관 안내' });
const panel = (page: Page) => main(page).getByRole('region', { name: '이용약관이 변경되었습니다' });
const agree = (page: Page) =>
  panel(page).getByRole('button', { name: '변경된 이용약관에 동의합니다' });

/** 견본 회원으로 로그인한다. `next`를 주면 보던 화면에서 온 로그인이다 */
async function login(page: Page, patch: FakeWorldPatch, next?: string): Promise<void> {
  const query = next === undefined ? '' : `?next=${encodeURIComponent(next)}`;
  await open(page, `/member/login${query}`, patch);
  await main(page)
    .getByLabel(/^이메일/)
    .fill('member@example.com');
  await main(page)
    .getByLabel(/^비밀번호 \(/)
    .fill('Correct-Horse-Battery-1');
  await main(page).getByRole('button', { name: '로그인', exact: true }).click();
  await expect(page).not.toHaveURL(/\/member\/login/);
}

test('로그인하면 보던 화면 대신 내 정보에서 동의를 묻고, 동의하면 결과로 초점이 가고 회원 기능이 돌아온다', async ({
  page,
}) => {
  await login(page, { terms: 'adverse' }, '/member-posts');
  await expect(page).toHaveURL(/\/member\/me$/);
  await expect(h1(page, '내 정보')).toBeFocused();
  await expect(panel(page)).toContainText('부터 새 이용약관(버전 2)이 시행되었습니다.');
  await expect(panel(page)).toContainText(
    '미성년자는 보호자(법정대리인)와 함께 읽고 동의해 주세요.',
  );
  await expect(panel(page)).toContainText('동의하지 않으면 회원 기능을 사용할 수 없습니다.');
  // 동의하는 자리가 이 화면이라 띠는 보이지 않는다
  await expect(banner(page)).toHaveCount(0);
  const opened = page.waitForEvent('popup');
  await panel(page)
    .getByRole('link', { name: /전에 동의한 이용약관\(버전 1\) 보기/ })
    .click();
  const old = await opened;
  await expect(old).toHaveURL(/\/terms\/1$/);
  await expect(h1(old, /이용약관/)).toBeVisible();
  await old.close();

  await tabTo(page, agree(page));
  await page.keyboard.press('Enter');
  const done = main(page).locator('[data-kasl-member-status]');
  await expect(done).toHaveText('이용약관(버전 2)에 동의했습니다.');
  await expect(done).toBeFocused();
  await expect(liveRegion(page)).toContainText('이용약관(버전 2)에 동의했습니다.');
  await expect(panel(page)).toHaveCount(0);
  // 다시 동의한 뒤에도 전에 동의한 버전과 미성년자의 취소 방법을 볼 수 있다
  const previous = main(page).locator('[data-kasl-member-me-terms-previous]');
  await expect(previous).toContainText('전에 동의한 약관: 버전 1(');
  await expect(previous).toContainText('본인이나 보호자가 그 동의를 취소할 수 있습니다.');
  await expectNoViolations(page);

  await page.goto('/member-posts');
  await expect(main(page).getByRole('link', { name: '글 쓰기' })).toBeVisible();
  await expect(banner(page)).toHaveCount(0);
});

test('동의하기 전에는 모든 화면에 띠가 있고, 회원 글은 내 글만 보고 지울 수 있다', async ({
  page,
}) => {
  await login(page, { terms: 'adverse' });
  await page.goto('/about');
  await mounted(page);
  await expect(banner(page)).toContainText(
    '변경된 약관에 동의할 때까지 회원 기능을 사용할 수 없습니다.',
  );

  await page.goto('/member-posts');
  const posts = page.locator('[data-site-member-posts] > li');
  await expect(posts).toHaveCount(1);
  await expect(main(page).getByRole('link', { name: '글 쓰기' })).toHaveCount(0);
  await posts.getByRole('link').click();
  await expect(main(page).getByRole('link', { name: '글 수정' })).toHaveCount(0);
  // 수정과 댓글이 막힌 까닭을 그 자리에서 알리고 동의하는 화면으로 잇는다
  await expect(
    main(page).locator('[data-site-member-post-terms]').getByRole('link'),
  ).toHaveAttribute('href', '/member/me');
  await expect(page.locator('[data-kasl-comments]')).toContainText(
    '변경된 이용약관에 동의하면 댓글을 보고 작성할 수 있습니다.',
  );
  await expect(page.locator('form[data-kasl-comment-form]')).toHaveCount(0);
  await main(page).getByRole('button', { name: '글 삭제' }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: '삭제' }).click();
  await expect(main(page)).toContainText('내가 쓴 글이 없습니다.');

  // 띠의 링크로 동의하는 자리에 간다(키보드)
  await tabTo(page, banner(page).getByRole('link', { name: '변경된 약관 확인하고 동의하기' }));
  await page.keyboard.press('Enter');
  await expect(h1(page, '내 정보')).toBeFocused();
  await expect(agree(page)).toBeVisible();
});

test('동의하기 전에 글 쓰기와 글 수정의 주소를 바로 열면 폼 대신 동의하는 자리를 안내한다', async ({
  page,
}) => {
  await login(page, { terms: 'adverse' });
  for (const [path, title, text] of [
    ['/member-posts/new', '글 쓰기', '바뀐 이용약관에 동의하면 글을 쓸 수 있습니다.'],
    ['/member-posts/1/edit', '글 수정', '바뀐 이용약관에 동의하면 글을 수정할 수 있습니다.'],
  ] as const) {
    await page.goto(path);
    await expect(h1(page, title)).toBeVisible();
    const notice = main(page).locator('[data-site-member-post-terms]');
    await expect(notice).toContainText(text);
    await expect(notice.getByRole('link')).toHaveAttribute('href', '/member/me');
    await expect(main(page).getByLabel(/^제목( \(필수\))?$/)).toHaveCount(0);
    await expectNoViolations(page);
  }
});

test('공개된 글: 동의하기 전의 회원에게 비회원의 댓글 양식 대신 동의하는 자리를 안내한다', async ({
  page,
}) => {
  await login(page, { terms: 'adverse' });
  await page.goto('/example-posts/1');
  await mounted(page);
  const comments = page.locator('[data-kasl-comments]');
  await expect(comments.locator('article').first()).toBeVisible();
  await expect(comments).toContainText(
    '변경된 이용약관에 동의하면 회원으로 댓글을 작성할 수 있습니다.',
  );
  await expect(comments.locator('form[data-kasl-comment-form]')).toHaveCount(0);
  await expect(
    comments.getByRole('link', { name: '변경된 약관 확인하고 동의하기' }),
  ).toHaveAttribute('href', '/member/me');
  await expectNoViolations(page);
});

test('불리한 변경이 시행 예정이면 내 정보에서 시행일과 새 약관의 링크를 미리 알린다', async ({
  page,
}) => {
  await login(page, { terms: 'upcoming-adverse' }, '/member/me');
  const notice = page.locator('[data-kasl-member-terms-upcoming]');
  await expect(notice).toContainText('부터 새 이용약관(버전 3)이 시행됩니다.');
  await expect(notice.getByRole('link', { name: '시행 예정인 약관 보기 (새 창)' })).toHaveAttribute(
    'href',
    '/terms/3',
  );
  await expectNoViolations(page);
});

test('화면을 쓰는 사이 시행되면 막힌 요청에서 띠가 나타나 알리고, 쓰던 글은 남는다', async ({
  page,
}) => {
  await login(page, { terms: 'current' }, '/member-posts/new');
  await expect(h1(page, '글 쓰기')).toBeFocused();
  await expect(banner(page)).toHaveCount(0);
  await main(page)
    .getByLabel(/^제목( \(필수\))?$/)
    .fill('쓰던 글');
  await main(page)
    .getByRole('textbox', { name: '내용', exact: true })
    .fill('약관이 바뀌는 사이에 쓰던 글입니다.');
  await world(page, { terms: 'adverse' });
  await main(page).getByRole('button', { name: '글 등록' }).click();
  await expect(banner(page)).toBeVisible();
  await expect(liveRegion(page)).toContainText('이용약관이 변경되었습니다.');
  // 폼도 권한 탓이 아니라 약관 때문이라고 말한다
  await expect(main(page).getByText(/약관.*글은 등록되지 않았습니다\./)).toBeVisible();
  await expect(main(page).getByRole('textbox', { name: '내용', exact: true })).toHaveText(
    '약관이 바뀌는 사이에 쓰던 글입니다.',
  );
});

test.describe('회원으로 댓글을 쓰는 사이 바뀐 약관에 동의해야 할 때', () => {
  const form = (page: Page) => page.locator('form[data-kasl-comment-form="new"]');
  const body = (page: Page) => form(page).getByRole('textbox', { name: /^댓글 \(/ });
  const register = (page: Page) => form(page).getByRole('button', { name: '댓글 등록' });
  const text = '약관이 바뀌는 사이에 쓰던 댓글입니다.';

  /** 폼의 링크가 여는 새 창에서 동의하고 돌아온다 */
  async function agreeAndReturn(page: Page): Promise<void> {
    const opened = page.waitForEvent('popup');
    await form(page)
      .getByRole('link', { name: /^변경된 약관 확인하고 동의하기/ })
      .click();
    const me = await opened;
    await mounted(me);
    await agree(me).click();
    await expect(main(me).locator('[data-kasl-member-status]')).toContainText('동의했습니다.');
    await me.close();
    // 화면 없는 브라우저는 창을 옮겨도 초점 이벤트를 내지 않는다
    await page.evaluate(() => {
      window.dispatchEvent(new Event('focus'));
    });
  }

  /** 돌아오면 띠와 안내가 바로 사라지고, 쓰던 댓글이 그대로 등록된다 */
  async function expectPosted(page: Page): Promise<void> {
    await expect(banner(page)).toHaveCount(0);
    await expect(form(page).getByRole('alert')).toHaveText('');
    await expect(body(page)).toHaveValue(text);
    await register(page).click();
    await expect(
      page.locator('[data-kasl-comments] article').filter({ hasText: text }),
    ).toContainText('회원');
    await expect(body(page)).toHaveValue('');
  }

  test('등록이 거절되면 그 자리의 링크로 새 창에서 동의하고 돌아와 그대로 등록한다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await login(page, { terms: 'current' }, '/example-posts/1');
    await body(page).fill(text);
    await world(page, { terms: 'adverse' });
    await register(page).click();
    await expect(form(page).getByRole('alert')).toContainText(
      '로그인한 회원이 변경된 이용약관에 아직 동의하지 않아 댓글을 등록하지 못했습니다.',
    );
    await expect(form(page).getByRole('alert')).toContainText(
      '이 화면으로 돌아와 [댓글 등록]을 눌러 주세요.',
    );
    await expect(banner(page)).toBeVisible();
    await expectNoHorizontalScroll(page);
    await expectNoViolations(page);
    await agreeAndReturn(page);
    await expectPosted(page);
  });

  test('로그인이 끝나 새 창에서 다시 로그인했는데 동의해야 하면, 동의하고 돌아와 바로 등록한다', async ({
    page,
  }) => {
    await login(page, { terms: 'current' }, '/example-posts/1');
    await body(page).fill(text);
    const other = await page.context().newPage();
    await other.goto('/member/me');
    await main(other).getByRole('button', { name: '로그아웃', exact: true }).click();
    await expect(form(page).locator('[data-kasl-comment-signed-out]')).toBeVisible();
    await login(other, { terms: 'adverse' });
    await expect(agree(other)).toBeVisible();
    await other.close();
    const blocked = form(page).locator('[data-kasl-comment-blocked]');
    await expect(blocked).toContainText('새 창에서 변경된 이용약관에 동의한 뒤');
    await expect(blocked).not.toContainText('복사해 주세요');
    await expect(register(page)).toHaveAttribute('aria-disabled', 'true');
    await agreeAndReturn(page);
    await expectPosted(page);
  });
});

test('동의를 누르는 사이 새 버전이 시행되면 바뀐 버전으로 다시 묻는다', async ({ page }) => {
  await login(page, { terms: 'adverse' });
  await expect(agree(page)).toBeVisible();
  await world(page, { terms: 'adverse-again' });
  await agree(page).click();
  await expect(panel(page).getByRole('alert')).toContainText(
    '동의하기 전에 이용약관이 다시 변경되었습니다. 버전 3을 확인하고 다시 동의해 주세요.',
  );
  await expect(agree(page)).toBeFocused();
  await agree(page).click();
  await expect(main(page).locator('[data-kasl-member-status]')).toHaveText(
    '이용약관(버전 3)에 동의했습니다.',
  );
});

test.describe('axe 접근성 검사 (위반 0건): 띠와 동의 구역', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마, 좁은 화면(320px)까지`, async ({ page }) => {
      await chooseTheme(page, theme);
      await login(page, { terms: 'adverse' });
      await expect(agree(page)).toBeVisible();
      await expectNoViolations(page);
      await page.setViewportSize({ width: 320, height: 800 });
      await expectNoHorizontalScroll(page);
      expect(await smallTargets(page)).toEqual([]);
      await expectNoViolations(page);

      await page.goto('/about');
      await mounted(page);
      await expect(banner(page)).toBeVisible();
      await expectNoHorizontalScroll(page);
      await expectNoViolations(page);
    });
  }
});

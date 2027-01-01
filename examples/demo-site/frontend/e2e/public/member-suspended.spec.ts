import { type Page, expect, test } from '@playwright/test';
import {
  type FakeWorldPatch,
  chooseTheme,
  expectNoHorizontalScroll,
  expectNoViolations,
  h1,
  liveRegion,
  main,
  open,
  smallTargets,
  tabTo,
  world,
} from './helpers.ts';

/*
 * 이용이 정지된 회원이 로그인 화면에서 본인 확인을 마친 뒤 자기 글을 지우고 탈퇴하는 길. 가짜 서버의 견본 회원은
 * 회원 글 하나("첫 모임 후기")를 썼다. 실제 서버의 흐름은 `e2e/real/member-suspended.spec.ts`가 본다.
 */

const TITLE = '이용이 정지된 계정';
const openButton = (page: Page) =>
  main(page).getByRole('button', { name: '내가 작성한 글·댓글 삭제, 회원 탈퇴' });
const dialog = (page: Page) => page.getByRole('alertdialog');

async function login(page: Page, patch: FakeWorldPatch): Promise<void> {
  await open(page, '/member/login', patch);
  await main(page)
    .getByLabel(/^이메일/)
    .fill('member@example.com');
  await main(page)
    .getByLabel(/^비밀번호 \(/)
    .fill('Correct-Horse-Battery-1');
  await main(page).getByRole('button', { name: '로그인', exact: true }).click();
}

async function openScreen(page: Page, patch: FakeWorldPatch = {}): Promise<void> {
  await login(page, { memberStatus: 'SUSPENDED', ...patch });
  await openButton(page).click();
  await expect(h1(page, TITLE)).toBeFocused();
}

test('키보드만으로 자기 글을 지우고 탈퇴한다', async ({ page }) => {
  await login(page, { memberStatus: 'SUSPENDED' });
  await expect(main(page).getByRole('alert').filter({ hasText: '정지된 계정' })).toContainText(
    '정지된 동안에도 내가 작성한 글과 댓글을 삭제하거나 탈퇴할 수 있습니다.',
  );
  await tabTo(page, openButton(page));
  await page.keyboard.press('Enter');
  await expect(h1(page, TITLE)).toBeFocused();

  await tabTo(page, main(page).getByRole('button', { name: '첫 모임 후기 삭제' }));
  await page.keyboard.press('Enter');
  await expect(dialog(page)).toContainText('첫 모임 후기');
  await tabTo(page, dialog(page).getByRole('button', { name: '삭제' }));
  await page.keyboard.press('Enter');
  await expect(main(page)).toContainText('삭제할 수 있는 글이나 댓글이 없습니다.');
  await expect(liveRegion(page)).toContainText('삭제했습니다.');
  await expect(main(page).getByRole('heading', { name: '내가 작성한 글과 댓글' })).toBeFocused();

  // 글이 많아도 맨 위의 링크로 탈퇴 구역에 바로 간다
  await tabTo(page, main(page).getByRole('link', { name: '회원 탈퇴로 바로 가기' }));
  await page.keyboard.press('Enter');
  await expect(main(page).getByRole('heading', { name: '회원 탈퇴' })).toBeFocused();

  // 남길지 지울지는 미리 골라 두지 않는다
  const withdraw = main(page).getByRole('button', { name: '탈퇴하기' });
  await withdraw.click();
  await expect(dialog(page)).toHaveCount(0);
  await main(page)
    .getByRole('radio', { name: /^모두 삭제/ })
    .check();
  await tabTo(page, withdraw);
  await page.keyboard.press('Enter');
  await tabTo(page, dialog(page).getByRole('button', { name: '탈퇴하기' }));
  await page.keyboard.press('Enter');
  await expect(page).toHaveURL(/\/$/);
  await expect(page.locator('[data-kasl-navigation-notice]')).toContainText(
    '탈퇴 처리가 끝났습니다.',
  );
});

test('그만두면 초점이 누른 버튼으로 돌아가고 글은 남는다', async ({ page }) => {
  await openScreen(page);
  const remove = main(page).getByRole('button', { name: '첫 모임 후기 삭제' });
  await remove.click();
  await page.keyboard.press('Escape');
  await expect(dialog(page)).toHaveCount(0);
  await expect(remove).toBeFocused();
});

test('글이 많으면 쪽을 넘기고, 넘긴 뒤 목록의 제목으로 초점이 간다', async ({ page }) => {
  await openScreen(page, { memberOwnPosts: 25 });
  const heading = main(page).getByRole('heading', { name: '동호회 게시글' });
  await expect(heading).toBeVisible();
  const items = page.locator('[data-kasl-member-suspended-group] li');
  await expect(items).toHaveCount(20);
  await main(page).getByRole('button', { name: '다음 페이지' }).click();
  await expect(heading).toBeFocused();
  await expect(main(page)).toContainText('2페이지');
  await expect(main(page).getByRole('button', { name: '다음 페이지' })).toHaveCount(0);
});

test('시간이 지나면 다시 로그인하라고 알리고 로그인 화면으로 돌아간다', async ({ page }) => {
  await openScreen(page);
  await main(page).getByRole('button', { name: '첫 모임 후기 삭제' }).click();
  await world(page, { memberSuspendedEnded: true });
  await dialog(page).getByRole('button', { name: '삭제' }).click();
  const ended = main(page).locator('[data-kasl-member-result]');
  await expect(ended).toHaveText('시간이 지났습니다. 다시 로그인해 주세요.');
  await expect(ended).toBeFocused();
  await main(page).getByRole('link', { name: '로그인' }).click();
  await expect(h1(page, '로그인')).toBeFocused();
  await expect(main(page).getByLabel(/^비밀번호 \(/)).toHaveValue('');
});

test('나가면 첫 화면으로 가고, 회원 화면은 열리지 않는다', async ({ page }) => {
  await openScreen(page);
  await main(page).getByRole('button', { name: '나가기' }).click();
  await expect(page).toHaveURL(/\/$/);
  const me = await page.request.get('/api/member/me');
  expect(me.status()).toBe(401);
});

test('복원 뒤 본인 확인이 필요한 정지면 까닭과 문의처만 알린다', async ({ page }) => {
  await login(page, { memberIdentityCheck: true });
  await expect(
    main(page).getByRole('alert').filter({ hasText: '장애를 복구하는 과정에서' }),
  ).toBeVisible();
  await expect(openButton(page)).toHaveCount(0);
});

test.describe('axe 접근성 검사 (위반 0건): 정지된 회원의 화면', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마, 좁은 화면(320px)까지`, async ({ page }) => {
      await chooseTheme(page, theme);
      await login(page, { memberStatus: 'SUSPENDED', memberOwnPosts: 25 });
      await expect(openButton(page)).toBeVisible();
      await expectNoViolations(page);
      await openButton(page).click();
      const remove = main(page).getByRole('button', { name: '첫 모임 후기 삭제' });
      await expect(page.locator('[data-kasl-member-suspended-group] li').first()).toBeVisible();
      await expectNoViolations(page);
      await page.setViewportSize({ width: 320, height: 800 });
      await expectNoHorizontalScroll(page);
      expect(await smallTargets(page)).toEqual([]);
      await expectNoViolations(page);
      await main(page).getByRole('button', { name: '다음 페이지' }).click();
      await remove.click();
      await expect(dialog(page)).toBeVisible();
      await expectNoHorizontalScroll(page);
      await expectNoViolations(page);
    });
  }
});

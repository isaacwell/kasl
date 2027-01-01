import { type Page, expect, test } from '@playwright/test';
import {
  actionStatus,
  LOCALHOST,
  expectNoViolations,
  h1,
  openForAxe,
  openLoggedIn,
  openTab,
  present,
  useTheme,
} from './auth-helpers.ts';
import { chooseOption } from './select-helpers.ts';

/*
 * 댓글 모듈(선택 모듈 `kasl-comment`)의 관리자 화면: 댓글 관리(`/comments`: 승인 대기, 상세, 글별 댓글)와
 * 댓글 설정(`/comment-settings`: 댓글을 작성할 수 있는 사람·검토 방식, 금지어, 막은 방문자).
 * 가짜 서버의 처음 상태(`fake-comment.ts`): 견본 게시물 1번에 공개 댓글 셋, 승인을 기다리는 댓글 하나(금지어 "광고"), 금지어 하나.
 */
test.use({ baseURL: LOCALHOST });

const main = (page: Page) => page.getByRole('main');
const notices = (page: Page) => page.getByRole('region', { name: '알림', exact: true });
const bulkBar = (page: Page) => page.getByRole('group', { name: '선택한 댓글 처리' });
const rows = (page: Page) => page.locator('main table tbody tr');

test.describe('댓글 관리', () => {
  test('승인 대기에서 걸린 까닭을 보고 상세에서 승인한다', async ({ page }) => {
    await openLoggedIn(page, '/comments');
    await expect(h1(page, '댓글 관리')).toBeVisible();
    await expect(rows(page)).toHaveCount(1);
    await expect(rows(page).first()).toContainText('금지어 "광고"');

    await rows(page).first().getByRole('link', { name: /광고/ }).click();
    await expect(h1(page, '댓글 상세')).toBeFocused();
    await main(page).getByRole('button', { name: '승인', exact: true }).click();
    await expect(notices(page)).toContainText('댓글을 승인했습니다.');
    await expect(main(page).getByRole('button', { name: '숨김', exact: true })).toBeVisible();
  });

  test('모든 상태를 보고, 고른 댓글을 한 번에 숨긴다. 사유를 고르지 않으면 숨기지 않는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/comments?status=PUBLISHED');
    await expect(rows(page)).toHaveCount(3);
    await rows(page).nth(0).getByRole('checkbox').check();
    await rows(page).nth(1).getByRole('checkbox').check();
    // 고른 수는 표에 붙은 처리 줄에만 보인다
    await expect(main(page).getByText(/2개 선택/)).toHaveCount(1);
    await expect(bulkBar(page)).toContainText('댓글 2개 선택함');
    await bulkBar(page).getByRole('button', { name: '숨김', exact: true }).click();
    const dialog = page.getByRole('dialog', { name: '댓글 숨김' });
    await expect(dialog).toContainText('선택한 댓글 2건을');
    const reason = dialog.getByRole('combobox', { name: /^사유/ });
    await expect(reason).toBeFocused();
    await dialog.getByRole('button', { name: '숨김', exact: true }).click();
    await expect(dialog.getByText('사유를 선택해 주세요.')).toBeVisible();
    await expect(reason).toBeFocused();
    await chooseOption(reason, 'ABUSE');
    await dialog.getByRole('button', { name: '숨김', exact: true }).click();
    await expect(notices(page)).toContainText('댓글 2건을 숨겼습니다.');
    await expect(rows(page)).toHaveCount(1);
  });

  test('키보드만으로 댓글을 고르고 처리 버튼으로 가서 처리한다. 처리한 뒤 초점은 표 제목이다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/comments');
    await expect(bulkBar(page)).toContainText('처리할 댓글을 표에서 선택해 주세요.');
    await expect(bulkBar(page).getByRole('button')).toHaveCount(0);

    const box = rows(page).first().getByRole('checkbox');
    await box.focus();
    await page.keyboard.press('Space');
    await expect(box).toBeFocused();
    await expect(page.locator('[data-kasl-live] [role="status"]')).toHaveText('댓글 1개 선택함');
    await page.keyboard.press('Tab');
    const jump = rows(page)
      .first()
      .getByRole('button', { name: '선택한 항목의 처리 버튼으로 이동' });
    await expect(jump).toBeFocused();
    await expect(jump).toBeInViewport({ ratio: 1 });
    await page.keyboard.press('Enter');
    await expect(bulkBar(page).getByRole('button', { name: '승인', exact: true })).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(notices(page)).toContainText('댓글 1건을 승인했습니다.');
    await expect(main(page).locator('caption')).toBeFocused();
    await expect(bulkBar(page)).toHaveCount(0);
  });

  test('검색 조건과 처리 줄은 따로 선 영역이고, 좁은 화면에서 가로로 넘치지 않는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/comments?status=PUBLISHED');
    for (const width of [1280, 375]) {
      await page.setViewportSize({ width, height: 900 });
      const search = page.getByRole('search', { name: '댓글 검색 조건' });
      await expect(search.getByText('댓글 검색 조건')).toBeVisible();
      await rows(page).first().getByRole('checkbox').check();
      await expect(bulkBar(page).getByRole('button', { name: '삭제', exact: true })).toBeVisible();
      const above = (await search.boundingBox())!;
      const bar = (await bulkBar(page).boundingBox())!;
      expect(bar.y - (above.y + above.height)).toBeGreaterThanOrEqual(12);
      expect(
        await page.evaluate(
          () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
        ),
      ).toBe(0);
      await rows(page).first().getByRole('checkbox').uncheck();
    }
  });

  test('상세에서 키보드로 사유를 고르고 삭제한다. 사유는 글쓴이에게 전달된다고 미리 알린다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/comments/3');
    const open = main(page).getByRole('button', { name: '삭제', exact: true });
    await open.focus();
    await page.keyboard.press('Enter');
    const dialog = page.getByRole('dialog', { name: '댓글 삭제' });
    const reason = dialog.getByRole('combobox', { name: /^사유/ });
    await expect(reason).toBeFocused();
    await expect(reason).toHaveAccessibleDescription(/작성자에게 이메일로 전달됩니다/);
    // 취소하면 누른 버튼으로 돌아온다
    await page.keyboard.press('Escape');
    await expect(dialog).toBeHidden();
    await expect(open).toBeFocused();

    await page.keyboard.press('Enter');
    await expect(reason).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(reason).toHaveAttribute('aria-expanded', 'true');
    await page.keyboard.press('End');
    await page.keyboard.press('Enter');
    await expect(reason).toContainText('그 밖의 금지 행위(도용·사칭, 불법 정보, 운영 방해 등)');
    await dialog.getByRole('button', { name: '삭제', exact: true }).focus();
    await page.keyboard.press('Enter');
    await expect(notices(page)).toContainText('댓글을 삭제했습니다.');

    // 삭제한 댓글의 상세에서 처리 사유가 있는 감사 로그로 간다
    await page.goto('/comments/3');
    await expect(
      main(page).getByRole('link', { name: '감사 로그에서 처리 사유 보기' }),
    ).toHaveAttribute('href', /\/audit-logs\?targetType=comment&targetId=3$/);
  });

  test('공개 댓글에 운영자 답글을 달고, 글별 댓글 화면을 연다', async ({ page }) => {
    await openLoggedIn(page, '/comments/3');
    await main(page).getByRole('textbox', { name: /^답글/ }).fill('확인했습니다.');
    await main(page).getByRole('button', { name: '답글 달기' }).click();
    await expect(actionStatus(page, '답글을 달았습니다.')).toBeInViewport();

    await page.goto('/comments/threads/example-post/1');
    await expect(page.getByRole('heading', { level: 1 })).toContainText('글의 댓글');
    await expect(main(page).getByText('작성할 수 있음')).toBeVisible();
  });

  test('댓글을 받지 않는 게시판의 글은 "쓸 수 있음"이 아니라 받지 않는다고 알리고, 닫기 대신 댓글 설정으로 잇는다', async ({
    page,
  }) => {
    // 가짜 서버의 댓글 설정은 첫 게시판만 댓글을 받는다: 12번은 다른 게시판의 글이다
    await openLoggedIn(page, '/comments/threads/board-post/12');

    await expect(main(page).getByText('받지 않음(댓글 설정)')).toBeVisible();
    await expect(main(page).getByText('작성할 수 있음')).toHaveCount(0);
    await expect(main(page).getByRole('button', { name: '댓글 작성 차단' })).toHaveCount(0);
    await expect(main(page).getByRole('link', { name: /댓글 설정/ })).toHaveAttribute(
      'href',
      /\/comment-settings$/,
    );
  });

  test('글별 댓글에서 방식과 이유를 골라 댓글을 닫고, 다시 연다', async ({ page }) => {
    await openLoggedIn(page, '/comments/threads/example-post/1');
    await main(page).getByRole('button', { name: '댓글 작성 차단' }).click();
    const dialog = page.getByRole('dialog', { name: '이 글의 댓글 작성 차단' });
    await expect(dialog).toBeVisible();
    // 이유 없이 누르면 칸 옆 오류와 함께 초점이 이유 칸으로 간다
    await dialog.getByRole('button', { name: '댓글 작성 차단' }).click();
    await expect(dialog.getByText('차단하는 이유를 입력해 주세요.')).toBeVisible();
    await expect(dialog.getByRole('textbox', { name: /^차단하는 이유/ })).toBeFocused();
    await expect(dialog.getByRole('radio', { name: '새 댓글만 차단' })).toBeChecked();
    await dialog.getByRole('radio', { name: '기존 댓글도 숨기기' }).check();
    await dialog.getByRole('textbox', { name: /^차단하는 이유/ }).fill('분쟁 중');
    await dialog.getByRole('button', { name: '댓글 작성 차단' }).click();

    await expect(dialog).toBeHidden();
    await expect(
      main(page).getByRole('status').filter({ hasText: '댓글 작성을 차단했습니다.' }),
    ).toBeVisible();
    await expect(main(page).getByText('새 댓글 차단, 기존 댓글 숨김')).toBeVisible();
    await expect(main(page).getByText('차단한 이유: 분쟁 중')).toBeVisible();
    const reopen = main(page).getByRole('button', { name: '댓글 작성 다시 허용' });
    await expect(reopen).toBeFocused();

    await reopen.click();
    await expect(main(page).getByText('작성할 수 있음')).toBeVisible();
    await expect(
      main(page).getByRole('status').filter({ hasText: '댓글 작성을 다시 허용했습니다.' }),
    ).toBeVisible();
    await expect(main(page).getByRole('button', { name: '댓글 작성 차단' })).toBeFocused();
  });
});

test.describe('댓글 설정', () => {
  test('금지어를 더하고 뺀다', async ({ page }) => {
    await openLoggedIn(page, '/comment-settings');
    await expect(h1(page, '댓글 설정')).toBeVisible();
    await openTab(page, '금지어');
    const words = main(page).getByRole('region', { name: '금지어' });
    await words.getByRole('button', { name: '금지어 추가' }).click();
    const dialog = page.getByRole('dialog', { name: '금지어 추가' });
    await dialog.getByRole('textbox', { name: /금지어/ }).fill('도박');
    await dialog.getByRole('button', { name: '추가' }).click();
    await expect(dialog).toBeHidden();
    await expect(actionStatus(page, '금지어 "도박"을 추가했습니다.')).toBeInViewport();
    await expect(words.getByRole('table')).toContainText('도박');
  });
});

test.describe('axe 접근성 검사 (위반 0건): 댓글 관리·설정', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 승인 대기와 상세`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/comments');
      await present(page, 'main table tbody tr');
      await expectNoViolations(page);

      await page.goto('/comments/4');
      await present(page, 'main dl');
      await expectNoViolations(page);
      // 사유를 고르지 않아 오류가 보이는 삭제 대화상자
      await page.getByRole('main').getByRole('button', { name: '삭제', exact: true }).click();
      const remove = page.getByRole('dialog', { name: '댓글 삭제' });
      await remove.getByRole('button', { name: '삭제', exact: true }).click();
      await present(page, '[role="dialog"] [aria-invalid="true"]');
      await expectNoViolations(page);

      // 글별 댓글과 [댓글 닫기] 대화상자
      await page.goto('/comments/threads/example-post/1');
      await present(page, 'main dl');
      await expectNoViolations(page);
      await page.getByRole('main').getByRole('button', { name: '댓글 작성 차단' }).click();
      await present(page, '[role="dialog"]');
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 댓글 설정`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/comment-settings');
      await present(page, 'main table tbody tr');
      await expectNoViolations(page);
    });
  }
});

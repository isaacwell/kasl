import { type Locator, type Page, expect, test } from '@playwright/test';
import {
  expectNoHorizontalScroll,
  expectNoViolations,
  h1,
  main,
  mounted,
  open,
  smallTargets,
} from './helpers.ts';

/*
 * 회원이 같은 것을 탭 두 개에서 고친다: 나중에 저장한 탭은 거절되고(409), 입력한 내용은 칸에 남으며,
 * [최신 내용 다시 불러오기]를 누르면 먼저 저장한 내용으로 이어 고친다. 글, 댓글, 내 정보를 본다.
 */

const SAMPLE = { email: 'member@example.com', password: 'Correct-Horse-Battery-1' };
const CONFLICT = /다른 곳에서 먼저 수정했습니다\..*저장되지 않았고 입력란에 그대로 있습니다/;
const RELOADED = '최신 내용을 불러왔습니다. 확인한 뒤 다시 수정해 주세요.';

const reload = (scope: Locator) => scope.getByRole('button', { name: '최신 내용 다시 불러오기' });

/** 같은 회원으로 로그인한 탭 둘에 같은 화면을 연다 */
async function twoTabs(page: Page, path: string): Promise<[Page, Page]> {
  await open(page, `/member/login?next=${encodeURIComponent(path)}`);
  await main(page)
    .getByLabel(/^이메일/)
    .fill(SAMPLE.email);
  await main(page)
    .getByLabel(/^비밀번호 \(/)
    .fill(SAMPLE.password);
  await main(page).getByRole('button', { name: '로그인', exact: true }).click();
  await expect(h1(page)).toBeFocused();
  const other = await page.context().newPage();
  await other.goto(path);
  await mounted(other);
  return [page, other];
}

async function openPostEditor(page: Page): Promise<Locator> {
  await main(page).getByRole('link', { name: '글 수정' }).click();
  await expect(h1(page, '글 수정')).toBeFocused();
  const edit = main(page);
  await expect(edit.getByLabel(/^제목( \(필수\))?$/)).toBeVisible();
  return edit;
}

/** 두 탭에서 1번 글을 고쳐, 둘째 탭이 거절된 상태로 만든다 */
async function conflictedPost(page: Page): Promise<{ tab: Page; edit: Locator }> {
  const [first, second] = await twoTabs(page, '/member-posts/1');
  const early = await openPostEditor(first);
  const late = await openPostEditor(second);
  await early.getByLabel(/^제목( \(필수\))?$/).fill('먼저 저장한 제목');
  await early.getByRole('button', { name: '수정한 내용 저장' }).click();
  await expect(h1(first, '먼저 저장한 제목')).toBeVisible();

  await late.getByLabel(/^제목( \(필수\))?$/).fill('나중에 저장한 제목');
  await late.getByRole('button', { name: '수정한 내용 저장' }).click();
  await expect(late.getByRole('alert').filter({ hasText: CONFLICT })).toBeVisible();
  return { tab: second, edit: late };
}

test('글: 나중 저장은 거절되고 입력한 내용이 남으며, 다시 불러온 뒤에는 저장된다', async ({
  page,
}) => {
  const { tab, edit } = await conflictedPost(page);
  await expect(edit.getByLabel(/^제목( \(필수\))?$/)).toHaveValue('나중에 저장한 제목');

  // 다시 불러오지 못하면 입력한 내용을 그대로 두고 그렇다고 알린다
  const url = '**/api/member/member-posts/1';
  await tab.route(url, (route) => route.fulfill({ status: 503, body: '' }));
  await reload(edit).click();
  await expect(
    edit.getByRole('alert').filter({ hasText: '최신 내용을 불러오지 못했습니다.' }),
  ).toBeVisible();
  await expect(edit.getByLabel(/^제목( \(필수\))?$/)).toHaveValue('나중에 저장한 제목');
  await tab.unroute(url);

  await reload(edit).click();
  const again = main(tab);
  await expect(again.getByLabel(/^제목( \(필수\))?$/)).toHaveValue('먼저 저장한 제목');
  await expect(again.getByLabel(/^제목( \(필수\))?$/)).toBeFocused();
  await expect(reload(again)).toHaveCount(0);
  await expect(main(tab).getByText(RELOADED)).toBeVisible();
  await again.getByLabel(/^제목( \(필수\))?$/).fill('둘을 합친 제목');
  await again.getByRole('button', { name: '수정한 내용 저장' }).click();
  await expect(h1(tab, '둘을 합친 제목')).toBeVisible();
});

test('댓글: 나중 저장은 거절되고 입력한 내용이 남으며, 다시 불러온 뒤에는 저장된다', async ({
  page,
}) => {
  const [first, second] = await twoTabs(page, '/member-posts/5');
  const form = first.locator('form[data-kasl-comment-form="new"]');
  await form.getByRole('textbox', { name: /^댓글 \(/ }).fill('처음 쓴 댓글');
  await form.getByRole('button', { name: '등록' }).click();
  await expect(first.locator('article').filter({ hasText: '처음 쓴 댓글' })).toBeFocused();
  await second.reload();
  await mounted(second);

  const edit = async (tab: Page): Promise<Locator> => {
    await tab
      .locator('article')
      .filter({ hasText: '처음 쓴 댓글' })
      .getByRole('button', { name: /댓글 수정$/ })
      .click();
    return tab.locator('[data-kasl-comment-edit]');
  };
  const early = await edit(first);
  const late = await edit(second);
  await early.getByRole('textbox').fill('먼저 고친 댓글');
  await early.getByRole('button', { name: '수정 내용 저장' }).click();
  await expect(first.locator('article').filter({ hasText: '먼저 고친 댓글' })).toBeFocused();

  await late.getByRole('textbox').fill('나중에 고친 댓글');
  await late.getByRole('button', { name: '수정 내용 저장' }).click();
  await expect(late.getByRole('alert').filter({ hasText: CONFLICT })).toBeVisible();
  await expect(late.getByRole('textbox')).toHaveValue('나중에 고친 댓글');
  await reload(late).click();
  await expect(late.getByRole('textbox')).toHaveValue('먼저 고친 댓글');
  await expect(late.getByRole('textbox')).toBeFocused();
  await expect(late.getByText(RELOADED)).toBeVisible();
  await late.getByRole('textbox').fill('둘을 합친 댓글');
  await late.getByRole('button', { name: '수정 내용 저장' }).click();
  await expect(second.locator('article').filter({ hasText: '둘을 합친 댓글' })).toBeFocused();
});

test('내 정보: 나중에 바꾼 닉네임은 거절되고 입력한 내용이 남으며, 다시 불러온 뒤에는 저장된다', async ({
  page,
}) => {
  const [first, second] = await twoTabs(page, '/member/me');
  const nickname = (tab: Page) => main(tab).getByLabel(/^닉네임/);
  const profile = (tab: Page) =>
    main(tab)
      .locator('form')
      .filter({ has: tab.getByLabel(/^닉네임/) });
  const save = (tab: Page) => profile(tab).locator('button[type="submit"]').click();
  await expect(nickname(second)).toBeVisible();
  // 창으로 돌아올 때 내 정보를 다시 받아도 고치던 값은 그대로다
  await nickname(second).fill('나중 이름');
  await nickname(first).fill('먼저 이름');
  await save(first);
  await expect(main(first)).toContainText('저장했습니다.');

  await save(second);
  await expect(profile(second).getByRole('alert').filter({ hasText: CONFLICT })).toBeVisible();
  await expect(nickname(second)).toHaveValue('나중 이름');
  await reload(profile(second)).click();
  await expect(nickname(second)).toHaveValue('먼저 이름');
  await expect(nickname(second)).toBeFocused();
  await expect(main(second).getByText(RELOADED)).toBeVisible();
  await nickname(second).fill('합친 이름');
  await save(second);
  await expect(reload(profile(second))).toHaveCount(0);
  await second.reload();
  await expect(nickname(second)).toHaveValue('합친 이름');
});

for (const theme of ['light', 'dark'] as const) {
  test(`${theme} 테마: 거절된 글 수정 폼에 axe 위반이 없고, 좁은 화면(320px)에서도 넘치지 않는다`, async ({
    page,
  }) => {
    await page.context().addInitScript((choice) => {
      window.localStorage.setItem('kasl-theme', choice);
    }, theme);
    const { tab } = await conflictedPost(page);
    await expectNoViolations(tab);
    await tab.setViewportSize({ width: 320, height: 800 });
    await expectNoHorizontalScroll(tab);
    expect(await smallTargets(tab)).toEqual([]);
  });
}

import type { Page } from '@playwright/test';
import { chooseOption } from '../select-helpers.ts';
import {
  ADMIN,
  actionStatus,
  expect,
  h1,
  loginAsAdmin,
  main,
  menuLink,
  test,
  unique,
} from './helpers.ts';
import { memberName, signUp } from './member-helpers.ts';

/*
 * 관리 화면이 없는 글(동호회 게시판의 회원 글)을 노출 점검 화면에서 지우는 것을 실제 서버로 본다: 회원이 경고를 보고도 그대로 올린 글을
 * 최고관리자가 숨기고, [처리 정하기]에서 "삭제"를 골라 사유를 적으면 글이 지워지고 점검 목록에서 바로 빠진다.
 * 지우지 않는 길도 본다: 관리자가 [내용 보기]로 글을 읽고(접속기록에 남는다) 숨기면, 글쓴이가 [내가 쓴 글만 보기]에서 찾아 이유를 보고
 * 고친다. 숨긴 글은 다른 회원의 목록과 주소에 나오지 않는다. [문제없음]으로 닫은 글에는 [내용 보기]가 없다.
 * 권한, 처리 중인 신고, 보류, 첨부, 감사 기록은 백엔드 테스트(`MemberPostExposureTest`)가 본다.
 */

/** 형식만 맞춰 지어낸 주민등록번호 */
const RESIDENT = '900101-1234560';

const findings = (page: Page) => main(page).getByRole('table', { name: '개인정보 노출 점검 결과' });

/** 점검 화면을 열고 처리 상태로 거른다 */
async function openFindings(page: Page, status: string): Promise<void> {
  await (await menuLink(page, '개인정보 노출 점검')).click();
  await expect(h1(page, '개인정보 노출 점검')).toBeVisible();
  await chooseOption(main(page).getByRole('combobox', { name: '처리 상태' }), { label: status });
  await main(page)
    .getByRole('search', { name: '개인정보 노출 점검 검색 조건' })
    .getByRole('button', { name: '적용' })
    .click();
}

async function rowAction(page: Page, title: string, action: string): Promise<void> {
  await findings(page)
    .getByRole('button', { name: `${title} 관리` })
    .click();
  await page.getByRole('menuitem', { name: action, exact: true }).click();
}

/** 회원이 경고를 보고도 그대로 올린다. @returns 글의 번호 */
async function writeExposed(author: Page, title: string): Promise<string> {
  await author.goto('/member-posts/new');
  await expect(h1(author, '글 쓰기')).toBeVisible();
  const write = main(author);
  await write.getByLabel(/^제목( \(필수\))?$/).fill(title);
  await write.getByRole('textbox', { name: '내용', exact: true }).fill(`참가자 번호 ${RESIDENT}`);
  await write.getByRole('button', { name: '글 등록' }).click();
  await author.getByRole('button', { name: '그대로 등록' }).click();
  await expect(h1(author, title)).toBeVisible();
  return new URL(author.url()).pathname.split('/').pop() ?? '';
}

/** 처리 전인 글을 숨긴다 */
async function hideFinding(page: Page, title: string): Promise<void> {
  await rowAction(page, title, '숨김');
  await page
    .getByRole('alertdialog', { name: '숨김' })
    .getByRole('button', { name: '숨김' })
    .click();
  await expect(
    actionStatus(page, new RegExp(`"${title}"(?:을|를|을\\(를\\)) 숨겼습니다\\.`)),
  ).toBeVisible();
}

/** [내용 보기]로 연 창의 글을 확인하고 닫는다 */
async function readContent(page: Page, title: string, body: string): Promise<void> {
  await rowAction(page, title, '내용 보기');
  const dialog = page.getByRole('dialog', { name: '글의 내용' });
  await expect(dialog.locator('[data-kasl-exposure-content]')).toContainText(title);
  await expect(dialog.locator('[data-kasl-exposure-content]')).toContainText(body);
  await dialog.getByRole('button', { name: '닫기' }).last().click();
  await expect(dialog).toHaveCount(0);
}

test('관리 화면이 없는 회원 글을 숨긴 뒤 노출 점검 화면에서 사유를 적고 지운다', async ({
  page,
  browser,
  signedIn,
}) => {
  const stamp = `${test.info().project.name.slice(0, 2)}${Date.now().toString(36)}`;
  const title = unique('회원 명단 글');

  // 회원: 경고를 보고도 그대로 올린다
  const author = await signUp(
    browser,
    `exposure-${stamp}@example.org`,
    `노출${stamp}`.slice(0, 20),
  );
  const postId = await writeExposed(author, title);

  // 최고관리자: 숨기고, 처리로 삭제를 고른다
  await loginAsAdmin(page, signedIn);
  await openFindings(page, '처리 전');
  await hideFinding(page, title);

  await openFindings(page, '숨김');
  await rowAction(page, title, '처리 정하기');
  const decide = page.getByRole('dialog', { name: '숨긴 글의 처리 정하기' });
  await decide.getByRole('radio', { name: '삭제' }).check();
  await decide.getByRole('button', { name: '선택한 대로 진행' }).click();
  const remove = page.getByRole('dialog', { name: '숨긴 글 삭제' });
  await expect(remove).toContainText('삭제하면 되돌릴 수 없습니다.');
  // 이 구성은 회원의 이미지 올리기를 쓰지 않으므로 안내가 이미지를 말하지 않는다
  await expect(remove).toContainText('이 글에 달린 댓글도 함께 삭제됩니다.');
  await expect(remove).not.toContainText('이미지');
  await expect(remove).toContainText('삭제하면 작성자에게 이메일로 알립니다.');
  await remove.getByLabel(/^삭제하는 사유/).fill('작성자가 고치지 않음');
  await remove.getByRole('button', { name: '숨긴 글 삭제' }).click();
  await expect(
    actionStatus(page, new RegExp(`"${title}"(?:을|를|을\\(를\\)) 삭제했습니다\\.`)),
  ).toBeVisible();
  await expect(findings(page).getByRole('row', { name: new RegExp(title) })).toHaveCount(0);

  // 글은 작성자에게도 없다
  expect((await author.request.get(`/api/member/member-posts/${postId}`)).status()).toBe(404);
  await author.context().close();
});

test('숨긴 회원 글을 글쓴이가 내가 쓴 글에서 찾아 고치고, 관리자는 내용을 열어 확인한 뒤 다시 공개한다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(120_000);
  const stamp = `${test.info().project.name.slice(0, 2)}${Date.now().toString(36)}`;
  const title = unique('고칠 회원 글');
  const authorNames = memberName('fix', stamp);
  const author = await signUp(browser, authorNames.email, authorNames.nickname);
  const postId = await writeExposed(author, title);
  const otherNames = memberName('other', stamp);
  const other = await signUp(browser, otherNames.email, otherNames.nickname);

  // 관리자: 글을 열어 확인하고 숨긴다
  await loginAsAdmin(page, signedIn);
  await openFindings(page, '처리 전');
  await readContent(page, title, RESIDENT);
  await hideFinding(page, title);

  // 다른 회원: 목록과 주소에는 숨긴 사실만 있고 제목과 글쓴이, 이유는 없다
  await other.goto('/member-posts');
  await expect(h1(other, '동호회 게시판')).toBeVisible();
  await expect(main(other).getByText('숨김 처리된 게시물입니다.').first()).toBeVisible();
  await expect(main(other).getByText(title)).toHaveCount(0);
  await other.goto(`/member-posts/${postId}`);
  await expect(h1(other, '숨김 처리된 게시물입니다')).toBeVisible();
  await expect(main(other)).toContainText('사이트 관리자가 이 게시물을 숨겼습니다.');
  const place = await other.request.get(`/api/member/member-posts/${postId}`);
  expect(place.status()).toBe(200);
  expect(await place.json()).toMatchObject({
    title: null,
    renderedHtml: null,
    authorName: null,
    measure: 'HIDDEN',
    exposureHidden: null,
  });

  // 글쓴이: 내가 쓴 글에서 찾아 이유를 보고 고친다
  await author.goto('/member-posts');
  await expect(h1(author, '동호회 게시판')).toBeVisible();
  await main(author).getByRole('link', { name: '내가 쓴 글만 보기' }).click();
  const own = main(author).getByRole('listitem').filter({ hasText: title });
  await expect(own).toContainText('숨김 처리된 글(수정 필요)');
  await own.getByRole('link', { name: title }).click();
  const reason = author.locator('[data-kasl-exposure-hidden]');
  await expect(reason).toContainText('본문: 주민등록번호 1건');
  await main(author).getByRole('link', { name: '글 수정' }).click();
  await expect(h1(author, '글 수정')).toBeVisible();
  const edit = main(author);
  await edit.getByRole('textbox', { name: '내용', exact: true }).fill('참가자 번호는 지웠습니다.');
  await edit.getByRole('button', { name: '수정한 내용 저장' }).click();
  await expect(reason).toContainText('수정한 글을 관리자가 확인하고 있습니다.');
  await main(author).getByRole('link', { name: '동호회 게시판 목록으로' }).click();
  await main(author).getByRole('link', { name: '내가 쓴 글만 보기' }).click();
  await expect(own).toContainText('숨김 처리된 글(관리자 확인 중)');

  // 관리자: 고친 글을 열어 확인하고 [처리 정하기]의 "수정한 뒤 공개"로 다시 공개한다. 두 번 연 것이 접속기록에 남는다
  await openFindings(page, '작성자가 수정함, 다시 확인 필요');
  await readContent(page, title, '참가자 번호는 지웠습니다.');
  await rowAction(page, title, '처리 정하기');
  const decide = page.getByRole('dialog', { name: '숨긴 글의 처리 정하기' });
  await decide.getByRole('radio', { name: '수정한 뒤 공개' }).check();
  await decide.getByRole('button', { name: '선택한 대로 진행' }).click();
  await expect(
    actionStatus(page, /다시 검사에서 찾은 것이 없어 처리를 마쳤고 목록에서 제외되었습니다\./),
  ).toBeVisible();
  // 처리 전으로 돌아가지 않고 모든 상태에서 빠졌다
  await openFindings(page, '모두');
  await expect(findings(page).getByRole('row', { name: new RegExp(title) })).toHaveCount(0);
  const left = await page.request.get('/api/admin/exposure/findings?size=100');
  expect(left.status()).toBe(200);
  expect(
    ((await left.json()) as { items: { targetType: string; targetId: number }[] }).items.filter(
      (item) => item.targetType === 'member-post' && String(item.targetId) === postId,
    ),
  ).toEqual([]);
  await page.goto(`${ADMIN}/audit-logs?action=personal-data.view`);
  const views = page.getByRole('table', { name: /감사 로그 기록/ }).getByRole('row');
  await expect(views.filter({ hasText: `동호회 게시글 ${postId}번` })).toHaveCount(2);

  // 다시 모두에게 보인다
  await other.goto(`/member-posts/${postId}`);
  await expect(h1(other, title)).toBeVisible();
  await expect(main(other)).toContainText('참가자 번호는 지웠습니다.');
  await other.context().close();
  await author.context().close();
});

test('[문제없음]으로 닫은 회원 글에는 [내용 보기]가 없다', async ({ page, browser, signedIn }) => {
  const stamp = `${test.info().project.name.slice(0, 2)}${Date.now().toString(36)}`;
  const title = unique('문제없는 회원 글');
  const { email, nickname } = memberName('fine', stamp);
  const author = await signUp(browser, email, nickname);
  await writeExposed(author, title);

  await loginAsAdmin(page, signedIn);
  await openFindings(page, '처리 전');
  const row = findings(page).getByRole('row', { name: new RegExp(title) });
  await findings(page)
    .getByRole('button', { name: `${title} 관리` })
    .click();
  await expect(page.getByRole('menuitem')).toHaveText(['내용 보기', '숨김', '문제없음']);
  await page.getByRole('menuitem', { name: '문제없음' }).click();
  const dismiss = page.getByRole('dialog', { name: '문제없음' });
  await dismiss.getByRole('textbox').fill('형식만 맞춘 견본 번호');
  await dismiss.getByRole('button', { name: '문제없음' }).click();
  await expect(row).toHaveCount(0);

  await openFindings(page, '문제없음');
  await expect(row).toBeVisible();
  await expect(row.getByRole('button', { name: `${title} 관리` })).toHaveCount(0);
  await author.context().close();
});

import type { Page } from '@playwright/test';
import {
  ADMIN,
  expect,
  h1,
  loginAsAdmin,
  main,
  menuLink,
  notices,
  reauthenticate,
  test,
  pickFrom,
} from './helpers.ts';
import { PASSWORD, openMeTab, result, section, signUp } from './member-helpers.ts';
import { chooseOption } from '../select-helpers.ts';

/*
 * 법적 보류의 보류 시점 사본을 실제 서버로 본다: 영장 근거의 보류를 걸면 그때의 내용을 따로 보관하고, 그 뒤의 본인 수정·삭제·탈퇴는
 * 평소대로 처리된다(보류가 드러나지 않는다). 최고관리자는 보류 상세의 "보관한 사본"에서 보류를 건 때의 내용을 본다.
 * 신고가 처리 중인 댓글은 작성자가 고치지 못한다(409와 그 이유).
 * 매번 빈 DB에서 시작하지만 세 엔진이 같은 DB를 쓰므로 이름과 번호는 실행·엔진마다 다르게 만든다.
 */

/** 30일 뒤 (한국 날짜). 보류 만료일의 상한(1년) 안이다 */
const inMonth = () =>
  new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Seoul' }).format(
    new Date(Date.now() + 30 * 24 * 60 * 60 * 1000),
  );

const stampOf = () => `${test.info().project.name.slice(0, 2)}${Date.now().toString(36)}`;

/** 동호회 게시판에 글을 쓰고 그 글의 주소와 번호를 돌려준다 */
async function writePost(author: Page, title: string, body: string) {
  await author.goto('/member-posts/new');
  await expect(h1(author, '글 쓰기')).toBeVisible();
  const write = main(author);
  await write.getByLabel(/^제목( \(필수\))?$/).fill(title);
  await write.getByRole('textbox', { name: '내용', exact: true }).fill(body);
  await write.getByRole('button', { name: '글 등록' }).click();
  await expect(h1(author, title)).toBeVisible();
  const path = new URL(author.url()).pathname;
  return { path, id: path.split('/').pop() ?? '' };
}

/**
 * 최고관리자가 법적 보류 화면에서 영장 근거의 보류를 등록한다: 종류를 고르고 말로 찾아 대상을 고른 뒤, 보관할 내용을 확인하고 등록한다.
 * 등록한 대상의 이름("회원 12번")을 돌려준다.
 *
 * @param pick 검색 결과의 표에서 고를 대상의 이름. 번호는 `(…번)`의 숫자로 읽는다
 * @param preview 보관할 내용에 보여야 할 글("회원 1건")
 */
async function registerCourtOrderHold(
  page: Page,
  type: string,
  typeName: string,
  query: string,
  pick: RegExp,
  preview: string,
): Promise<string> {
  await (await menuLink(page, '법적 보류')).click();
  await reauthenticate(page);
  await expect(h1(page, '법적 보류')).toBeVisible();
  await main(page).getByRole('link', { name: '보류 등록' }).click();
  await expect(h1(page, '보류 등록')).toBeVisible();
  const form = main(page);

  await chooseOption(form.getByRole('combobox', { name: /대상의 종류/ }), type);
  await pickFrom(page, form, `${typeName} 찾기`, query, pick);
  const id = await form.locator('[data-kasl-picked]').getAttribute('data-kasl-picked');
  if (id === null) throw new Error('고른 대상의 번호가 없습니다');

  await form.getByRole('textbox', { name: /^사유/ }).fill('E2E: 압수·수색 영장');
  await form.getByRole('radio', { name: '영장·법원 명령' }).check();
  await form.getByRole('textbox', { name: /영장\(명령\) 번호/ }).fill(`E2E-${id}`);
  await form.getByRole('radio', { name: '있음' }).check();
  await form.getByRole('textbox', { name: /보전 범위/ }).fill(`${typeName} ${id}번`);
  await form.getByRole('textbox', { name: /열람·탈퇴 요구의 처리/ }).fill('평소대로 처리');
  await form.getByRole('textbox', { name: /통지 예정 시기/ }).fill('기소 뒤');
  await form.getByRole('checkbox', { name: /보전할 필요가 없어지면 우리에게 알려 달라고/ }).check();
  await form.getByLabel(/만료일/).fill(inMonth());
  await form.getByRole('button', { name: '보관할 내용 확인' }).click();

  // 등록하기 전에 무엇을 따로 보관하는지 보인다
  await expect(form.getByRole('heading', { name: '등록하면 따로 보관할 내용' })).toBeFocused();
  await expect(form.locator('[data-kasl-retention-preview]')).toContainText(preview);
  await form.getByRole('button', { name: '보류 등록' }).click();
  const target = `${typeName} ${id}번`;
  await expect(h1(page, '법적 보류')).toBeVisible();
  await expect(notices(page)).toContainText(`${target}에 보류를 등록했습니다.`);
  return target;
}

/** 최고관리자가 법적 보류 화면에서 그 보류의 상세를 열고 보관한 사본을 연다. 연 사본 구역을 돌려준다 */
async function openSnapshot(page: Page, target: string) {
  await page.goto(`${ADMIN}/retention-holds`);
  await expect(h1(page, '법적 보류')).toBeVisible();
  await main(page).getByRole('link', { name: target, exact: true }).click();
  await expect(h1(page, `${target} 보류`)).toBeVisible();
  const kept = main(page).getByRole('region', { name: '보관한 사본' });
  await kept.getByRole('button', { name: `${target}의 보관한 내용 열기` }).click();
  await expect(kept.getByRole('heading', { name: `${target}의 보관한 내용` })).toBeFocused();
  return kept;
}

test('글에 영장 보류를 건 뒤 작성자가 고치고 지워도 보관한 사본에는 보류를 건 때의 내용이 남고, 보류를 해제하면 사본을 파기한다', async ({
  page,
  browser,
  signedIn,
}) => {
  const stamp = stampOf();
  const title = `보류 글 ${stamp}`;
  const original = `보류를 걸 때의 내용 ${stamp}`;
  const edited = `작성자가 고친 내용 ${stamp}`;

  const author = await signUp(
    browser,
    `hold-post-${stamp}@example.org`,
    `보류글${stamp}`.slice(0, 20),
  );
  const post = await writePost(author, title, original);

  await loginAsAdmin(page, signedIn);
  const target = await registerCourtOrderHold(
    page,
    'member-post',
    '동호회 게시글',
    title,
    new RegExp(`\\(${post.id}번\\)`),
    '동호회 게시글 1건',
  );

  // 작성자: 보류가 걸려 있어도 평소대로 고친다(보류는 드러나지 않는다)
  await author.goto(post.path);
  await expect(h1(author, title)).toBeVisible();
  await main(author).getByRole('link', { name: '글 수정' }).click();
  await expect(h1(author, '글 수정')).toBeVisible();
  const editor = main(author);
  await editor.getByRole('textbox', { name: '내용', exact: true }).fill(edited);
  await editor.getByRole('button', { name: '수정한 내용 저장' }).click();
  await expect(author.locator('[data-kasl-navigation-notice]')).toHaveText('글을 수정했습니다.');
  await expect(author.locator('[data-site-member-post]')).toContainText(edited);

  // 작성자: 평소대로 지운다
  await main(author).getByRole('button', { name: '글 삭제' }).click();
  await author
    .getByRole('alertdialog', { name: '글을 삭제할까요?' })
    .getByRole('button', { name: '삭제', exact: true })
    .click();
  // 결과는 옮겨 간 목록 화면에 보인다(보류가 없을 때와 같은 문구)
  await expect(h1(author, '동호회 게시판')).toBeVisible();
  await expect(author.locator('[data-kasl-navigation-notice]')).toContainText(
    '삭제했습니다. 법령에 따라 보존해야 하는 정보는 따로 보관하고, 보존 기간이 끝나면 파기합니다.',
  );
  expect((await author.request.get(`/api/member/member-posts/${post.id}`)).status()).toBe(404);

  // 최고관리자: 보관한 사본은 보류를 건 때의 내용 그대로다
  const kept = await openSnapshot(page, target);
  await expect(kept).toContainText(title);
  await expect(kept).toContainText(original);
  await expect(kept).not.toContainText(edited);

  // 보류를 해제하면 작성자가 이미 지운 글의 사본도 바로 파기된다. 해제한 기록만 남는다
  await page.goto(`${ADMIN}/retention-holds`);
  await expect(h1(page, '법적 보류')).toBeVisible();
  await main(page)
    .getByRole('button', { name: `${target} 관리` })
    .click();
  await page.getByRole('menuitem', { name: '보류 해제' }).click();
  const release = page.getByRole('dialog', { name: '보류 해제' });
  await release.getByLabel(/^사유/).fill('E2E: 영장 집행이 끝남');
  await release.getByRole('button', { name: '보류 해제' }).click();
  await expect(notices(page)).toContainText(`${target}의 보류를 해제했습니다.`);
  await main(page).getByRole('checkbox', { name: '해제했거나 만료된 보류도 보기' }).check();
  await main(page).getByRole('button', { name: '적용', exact: true }).click();
  await main(page).getByRole('link', { name: target, exact: true }).click();
  await expect(h1(page, `${target} 보류`)).toBeVisible();
  await expect(kept).toContainText('보류가 끝나 보관한 사본을 파기했습니다.');
  await expect(kept.getByRole('button', { name: /열기$/ })).toHaveCount(0);
  await expect(main(page)).not.toContainText(original);

  await author.context().close();
});

test('회원에 영장 보류를 건 뒤 탈퇴해도 같은 이메일로 다시 가입할 수 있고, 보관한 사본은 남는다', async ({
  page,
  browser,
  signedIn,
}) => {
  const stamp = stampOf();
  const email = `hold-member-${stamp}@example.org`;
  const nickname = `보류회원${stamp}`.slice(0, 20);

  const member = await signUp(browser, email, nickname);

  await loginAsAdmin(page, signedIn);
  const target = await registerCourtOrderHold(
    page,
    'member',
    '회원',
    email,
    new RegExp(nickname),
    '회원 1건',
  );

  // 회원: 보류가 걸려 있어도 평소대로 탈퇴한다
  await member.goto('/member/me');
  await expect(h1(member, '내 정보')).toBeVisible();
  await openMeTab(member, '회원 탈퇴');
  const withdraw = section(member, '회원 탈퇴');
  await withdraw.getByRole('radio', { name: '모두 삭제합니다' }).check();
  await withdraw.getByLabel(/^현재 비밀번호/).fill(PASSWORD);
  await withdraw.getByRole('button', { name: '탈퇴하기' }).click();
  await member.getByRole('alertdialog').getByRole('button', { name: '탈퇴하기' }).click();
  await expect(member.locator('[data-kasl-navigation-notice]')).toContainText(
    '탈퇴 처리가 끝났습니다.',
  );
  await member.context().close();

  // 같은 이메일로 다시 가입하고 로그인한다(정말 파기되어 이메일의 유일 제약이 풀렸다)
  const again = await signUp(browser, email, `다시${stamp}`.slice(0, 20));
  await again.context().close();

  // 최고관리자: 보관한 사본에는 보류를 건 때의 회원 정보가 남아 있다
  const kept = await openSnapshot(page, target);
  await expect(kept).toContainText(email);
  await expect(kept).toContainText(nickname);
});

test('신고가 처리 중인 댓글은 작성자가 고치지 못하고 그 이유를 알린다', async ({ browser }) => {
  const stamp = stampOf();
  const authorName = `댓글쓴${stamp}`.slice(0, 20);
  const body = `신고될 댓글 ${stamp}`;

  const author = await signUp(browser, `comment-author-${stamp}@example.org`, authorName);
  const post = await writePost(author, `댓글 받는 글 ${stamp}`, '댓글을 받는 글입니다.');
  const form = author.locator('form[data-kasl-comment-form="new"]');
  await form.getByRole('textbox', { name: /^댓글 \(/ }).fill(body);
  await form.getByRole('button', { name: '등록' }).click();
  // 회원의 댓글은 바로 공개된다: 목록에 작성자의 댓글로 보인다
  await expect(
    author.locator('[data-kasl-comments]').getByRole('article', { name: authorName }),
  ).toContainText(body);

  // 다른 회원: 그 댓글을 신고한다
  const reporter = await signUp(
    browser,
    `comment-reporter-${stamp}@example.org`,
    `신고자${stamp}`.slice(0, 20),
  );
  await reporter.goto(post.path);
  await reporter.getByRole('button', { name: `${authorName}의 댓글 신고` }).click();
  const report = reporter.getByRole('dialog', { name: `${authorName}의 댓글 신고` });
  await report.getByRole('button', { name: '신고하기' }).click();
  await chooseOption(report.getByRole('combobox'), 'SPAM');
  await report.getByRole('button', { name: '신고하기' }).click();
  await expect(result(reporter)).toContainText('신고를 접수했습니다');
  await reporter.context().close();

  // 작성자: 고치려 하면 409이고, 왜 고칠 수 없는지 알린다. 댓글은 그대로다
  await author.reload();
  await author.getByRole('button', { name: `${authorName}의 댓글 수정` }).click();
  // 수정 폼은 그 댓글 바로 아래에 열린다
  const editForm = author
    .locator('[data-kasl-comments] li')
    .filter({ has: author.getByRole('heading', { name: '댓글 수정' }) });
  await editForm.getByRole('textbox', { name: /^댓글 \(/ }).fill(`고친 댓글 ${stamp}`);
  const saving = author.waitForResponse(
    (response) => response.request().method() === 'PUT' && /\/comments\//.test(response.url()),
  );
  await editForm.getByRole('button', { name: '수정 내용 저장' }).click();
  expect((await saving).status()).toBe(409);
  await expect(editForm).toContainText('신고를 처리하는 중인 댓글');
  await expect(editForm).toContainText('수정할 수 없습니다.');

  await author.reload();
  await expect(author.locator('[data-kasl-comments]')).toContainText(body);
  await expect(author.locator('[data-kasl-comments]')).not.toContainText(`고친 댓글 ${stamp}`);
  await author.context().close();
});

import type { Browser, Page } from '@playwright/test';
import { chooseOption, optionsOf } from '../select-helpers.ts';
import { publishExamplePost, writeExamplePost } from './admin-helpers.ts';
import {
  ADMIN,
  actionStatus,
  OUTBOX_WAIT,
  expect,
  h1,
  latestMail,
  loginAsAdmin,
  main,
  menuLink,
  notices,
  pdf,
  reauthDialog,
  reauthenticate,
  test,
  unique,
  openPicker,
} from './helpers.ts';
import { memberName, section, signUp } from './member-helpers.ts';

/*
 * 기관·개인 요청(법에 근거한 게시물 조치)을 실제 서버로 끝까지 본다.
 * - 저작권 게시중단: 등록하면 글이 가려지고 작성자와 권리주장자에게 메일이 간다 → 재개 요구 → 인정(소송으로 멈췄다가 되살림)과
 *   인정하지 않음(다시 요청을 받고, 소송 뒤 삭제).
 * - 긴급차단: 로그인하지 않은 방문자가 보던 댓글이 가려지고, 해제 명령을 적으면 바로 되살아난다.
 * - 후보자의 요청: 이름은 게시자의 메일과 [이름 보기]에만 나오고 목록·상세·신고 기록에는 "후보자"로만 보인다.
 * 재개예정일은 요구받은 날의 7일 뒤부터라 그날 저절로 재개하는 것은 시계를 옮길 수 있는 백엔드 테스트
 * (`ModerationLegalRequestTest`)가 본다. 여기서는 재개 예정까지 보고, 소송이 끝나 되살리는 길로 글이 다시 보이는지 확인한다.
 */

const stampOf = () => `${test.info().project.name.slice(0, 2)}${Date.now().toString(36)}`;

/** 한국 시간으로 오늘에서 며칠 뒤의 날짜(YYYY-MM-DD) */
function koreanDate(days = 0): string {
  return new Date(Date.now() + 9 * 60 * 60 * 1000 + days * 86_400_000).toISOString().slice(0, 10);
}

/** 동호회 게시판에 글을 하나 쓰고 그 글의 주소를 돌려준다 */
async function writeMemberPost(author: Page, title: string, body: string): Promise<string> {
  await author.goto('/member-posts/new');
  await expect(h1(author, '글 쓰기')).toBeVisible();
  const write = main(author);
  await write.getByLabel(/^제목( \(필수\))?$/).fill(title);
  await write.getByRole('textbox', { name: '내용', exact: true }).fill(body);
  await write.getByRole('button', { name: '글 등록' }).click();
  await expect(h1(author, title)).toBeVisible();
  return new URL(author.url()).pathname;
}

/** 근거를 골라 등록 화면을 연다 */
async function openNewRequest(page: Page, basis: string, measure: string): Promise<void> {
  await (await menuLink(page, '기관 요청')).click();
  await expect(h1(page, '기관 요청')).toBeVisible();
  await page.getByRole('link', { name: '기관 요청 등록' }).click();
  await expect(h1(page, '기관 요청 등록')).toBeVisible();
  await chooseOption(page.getByRole('combobox', { name: '근거' }), basis);
  await page.getByRole('radio', { name: measure, exact: true }).check();
}

/** 대상 글을 종류와 제목(내용)으로 찾아 고른다 */
async function pickTarget(page: Page, type: string, query: string): Promise<void> {
  await chooseOption(page.getByRole('combobox', { name: '글 종류' }), { label: type });
  const dialog = await openPicker(page, main(page), `${type} 찾기`);
  await dialog.getByRole('searchbox', { name: '검색어 (필수)' }).fill(query);
  await dialog.getByRole('button', { name: '검색', exact: true }).click();
  await expect(dialog.getByRole('rowheader')).toHaveCount(1);
  await dialog.getByRole('checkbox', { name: /번\) 선택$/ }).check();
  await dialog.getByRole('button', { name: '선택', exact: true }).click();
  await expect(main(page).locator('[data-kasl-picked]')).toHaveCount(1);
}

async function submitRequest(page: Page, title: string): Promise<void> {
  await page.getByRole('button', { name: '등록', exact: true }).click();
  await expect(notices(page)).toContainText('요청을 등록했습니다.');
  await expect(h1(page, title)).toBeVisible();
}

/** 처리 기록을 하나 적는다. 화면은 버전이 바뀌어 새로 그려진다 */
async function record(
  page: Page,
  action: string,
  fill: (form: ReturnType<typeof section>) => Promise<void> = () => Promise.resolve(),
): Promise<void> {
  const form = page.getByRole('dialog', { name: '처리 기록 입력' });
  // 안내의 버튼이 이미 열었으면 그대로 쓴다
  if (!(await form.isVisible())) {
    await main(page).getByRole('button', { name: '처리 기록 입력', exact: true }).click();
  }
  await chooseOption(form.getByRole('combobox', { name: '할 일' }), action);
  await fill(form);
  const saved = page.waitForResponse(
    (response) =>
      response.request().method() === 'POST' && /\/legal-requests\/\d+\//.test(response.url()),
  );
  await form.getByRole('button', { name: '기록', exact: true }).click();
  if (action === 'REMOVE') {
    // 삭제는 되돌릴 수 없어 확인을 거친다
    const confirm = page.getByRole('alertdialog', { name: '게시물 삭제' });
    await expect(confirm.getByRole('button', { name: '취소' })).toBeFocused();
    await confirm.getByRole('button', { name: '게시물 삭제' }).click();
  }
  expect((await saved).status()).toBe(200);
  // 결과는 초점이 가는 "처리 기록" 제목 아래에 남는다
  await expect(actionStatus(page, '기록했습니다.')).toBeInViewport();
  // 대화상자가 닫히고 초점은 방금 적은 처리 기록에 있다
  await expect(page.getByRole('heading', { name: '처리 기록', exact: true })).toBeFocused();
}

const summary = (page: Page) => section(page, '요청 내용');
const events = (page: Page) => main(page).getByRole('region', { name: '처리 기록', exact: true });

/** 다른 회원에게 글이 가려져 보인다(조치한 사실만 보인다) */
async function expectBlocked(reader: Page, path: string, body: string): Promise<void> {
  await reader.goto(path);
  await expect(reader.locator('[data-site-member-post-measure]')).toBeVisible();
  await expect(main(reader)).not.toContainText(body);
}

const CLAIMANT = '나무사진관';

/** 저작권 게시중단을 등록하고(글이 가려진다) 중단 통보를 마친 뒤 재개 요구를 적는다. 요청 화면에서 끝난다 */
async function takedownAndResumeRequest(
  page: Page,
  {
    title,
    work,
    claimantEmail,
    requesterEmail,
  }: { title: string; work: string; claimantEmail: string; requesterEmail: string },
): Promise<void> {
  await openNewRequest(page, 'COPYRIGHT_TAKEDOWN', '복제·전송의 중단');
  await pickTarget(page, '동호회 게시글', title);
  await page.getByRole('textbox', { name: /^저작물/ }).fill(work);
  await page.getByRole('textbox', { name: /^성명\(상호\)/ }).fill(CLAIMANT);
  await page.getByRole('textbox', { name: '전화번호' }).fill('02-0000-0000');
  await page.getByRole('textbox', { name: '이메일' }).fill(claimantEmail);
  await page
    .getByRole('group', { name: /^받은 요청서·명령서/ })
    .locator('input[type="file"]')
    .setInputFiles({ name: '중단요청서.pdf', mimeType: 'application/pdf', buffer: pdf() });
  await submitRequest(page, '권리주장자의 복제·전송 중단 요청');
  await expect(summary(page)).toContainText('중단 통보 확인 전');
  await expect(events(page)).toContainText('게시자에게 알림');
  await expect(events(page)).toContainText('권리주장자에게 알림');

  // 처리 기록은 서버가 적은 코드가 아니라 글로 보인다
  await expect(events(page)).toContainText('이메일 · 1명에게 보냄');
  await expect(events(page)).toContainText('이메일 · 중단 사실 통보');
  await expect(events(page)).not.toContainText(/MAIL|stopped/);

  // 등록하면서 나간 통보와 남은 일을 안내하고, 버튼을 누르면 할 일이 골라진 채 날짜 칸으로 간다
  const guide = main(page).getByRole('region', { name: '중단 통보를 마쳤는지 확인해 주세요' });
  await expect(guide).toContainText('권리주장자에게 통보 이메일을 보냈습니다.');
  await expect(guide).toContainText('게시자 1명에게 통보 이메일과 요청서 사본을 보냈습니다.');
  await guide.getByRole('button', { name: '중단 통보 마침 기록' }).click();
  const receivedOn = page.getByRole('dialog').getByLabel(/^게시자가 통보를 받은 날/);
  await expect(receivedOn).toBeFocused();
  await expect(receivedOn).toHaveValue(koreanDate());

  await record(page, 'NOTICE_DONE');
  await expect(guide).toHaveCount(0);
  await expect(summary(page)).toContainText('재개 요청 기간');
  await record(page, 'RESUME_REQUESTED', async (form) => {
    await form.getByRole('textbox', { name: /^성명\(상호\)/ }).fill('글쓴이');
    await form.getByRole('textbox', { name: '이메일' }).fill(requesterEmail);
  });
  await expect(summary(page)).toContainText('재개 요청 판단');
}

async function memberIn(browser: Browser, label: string): Promise<{ page: Page; email: string }> {
  const { email, nickname } = memberName(label, stampOf());
  return { page: await signUp(browser, email, nickname), email };
}

test('저작권 게시중단: 등록하면 글이 가려지고 작성자에게 메일이 가며, 재개 요구를 인정하거나 인정하지 않은 결과가 글과 메일에 나타난다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(240_000);
  const author = await memberIn(browser, 'copy');
  const reader = await memberIn(browser, 'reader');
  const stamp = stampOf();
  const body = '남의 사진을 붙인 글의 내용입니다.';
  const resumed = { title: `되살릴 사진 글 ${stamp}`, work: `봄 사진집 ${stamp}` };
  const rejected = { title: `삭제할 사진 글 ${stamp}`, work: `가을 사진집 ${stamp}` };
  const resumedPath = await writeMemberPost(author.page, resumed.title, body);
  const rejectedPath = await writeMemberPost(author.page, rejected.title, body);
  await reader.page.goto(resumedPath);
  await expect(main(reader.page)).toContainText(body);
  await loginAsAdmin(page, signedIn);

  // 첫 글: 등록하면 바로 가려지고, 작성자와 권리주장자에게 통보한다
  const claimant = `claimant-${stamp}@example.org`;
  await takedownAndResumeRequest(page, {
    ...resumed,
    claimantEmail: claimant,
    requesterEmail: author.email,
  });
  const requestUrl = page.url();
  await expectBlocked(reader.page, resumedPath, body);

  // 재개 인정: 재개예정일(7일 뒤부터)을 정하면 권리주장자에게 알리고, 그날까지는 가려 둔다
  const resumeOn = koreanDate(7);
  await record(page, 'RESUME_DECISION', async (form) => {
    await form.getByRole('radio', { name: '인정함(재개 예정)' }).check();
    await form.getByRole('textbox', { name: '재개예정일' }).fill(resumeOn);
  });
  await page.reload();
  await expect(summary(page)).toContainText('재개 예정');
  await expectBlocked(reader.page, resumedPath, body);

  // 권리주장자가 소송을 냈다고 알리면 재개하지 않고, 소송이 끝나 되살리면 글이 다시 보인다
  await record(page, 'SUIT_FILED', async (form) => {
    await form.getByRole('textbox', { name: '법원' }).fill('서울중앙지방법원');
    await form.getByRole('textbox', { name: '사건 번호' }).fill('2026가합0000');
  });
  await expect(summary(page)).toContainText('소송 중(재개하지 않음)');
  await record(page, 'RESTORE', async (form) => {
    await form.getByRole('textbox', { name: '메모' }).fill('E2E: 권리주장자가 소송을 거두었다.');
  });
  await page.goto(requestUrl);
  await expect(summary(page)).toContainText('끝남');
  await expect(events(page)).toContainText('다시 공개');
  await reader.page.goto(resumedPath);
  await expect(main(reader.page)).toContainText(body);
  await expect(reader.page.locator('[data-site-member-post-measure]')).toHaveCount(0);

  // 둘째 글: 재개를 인정하지 않으면 이유를 요청자에게 알린다. 나중에 삭제를 고르면 글이 없어진다
  await takedownAndResumeRequest(page, {
    ...rejected,
    claimantEmail: `claimant2-${stamp}@example.org`,
    requesterEmail: author.email,
  });
  const rejectedUrl = page.url();
  const reason = '이용 허락을 받은 자료가 없습니다.';
  await record(page, 'RESUME_DECISION', async (form) => {
    await form.getByRole('radio', { name: '인정하지 않음' }).check();
    await form.getByRole('radio', { name: '알림', exact: true }).check();
    await form.getByRole('textbox', { name: '인정하지 않는 이유' }).fill(reason);
  });
  // 30일이 남아 있어 게시자가 다시 요청할 수 있다: 재개 요청 기간으로 돌아가고 삭제는 고를 수 없다
  await expect(summary(page)).toContainText('재개 요청 기간');
  await expect(main(page)).toContainText('재개를 인정하지 않았지만 재개 요청 기간이');
  await main(page).getByRole('button', { name: '처리 기록 입력', exact: true }).click();
  const form = page.getByRole('dialog', { name: '처리 기록 입력' });
  const todo = form.getByRole('combobox', { name: '할 일' });
  await expect(optionsOf(todo, '재개 요청 받음')).toHaveCount(1);
  await expect(optionsOf(todo, '삭제')).toHaveCount(0);
  await form.getByRole('button', { name: '취소' }).click();
  await expectBlocked(reader.page, rejectedPath, body);

  // 다시 요청을 받아 인정했지만 재개 전에 소송이 들어왔고, 그 결과로 삭제한다
  await record(page, 'RESUME_REQUESTED', async (form) => {
    await form.getByRole('textbox', { name: /^성명\(상호\)/ }).fill('글쓴이');
    await form.getByRole('textbox', { name: '이메일' }).fill(author.email);
  });
  await record(page, 'RESUME_DECISION', async (form) => {
    await form.getByRole('radio', { name: '인정함(재개 예정)' }).check();
    await form.getByRole('textbox', { name: '재개예정일' }).fill(resumeOn);
  });
  await record(page, 'SUIT_FILED', async (form) => {
    await form.getByRole('textbox', { name: '법원' }).fill('서울중앙지방법원');
    await form.getByRole('textbox', { name: '사건 번호' }).fill('2026가합0001');
  });
  await record(page, 'REMOVE');
  await page.reload();
  await expect(summary(page)).toContainText('끝남');
  await expect(events(page)).toContainText('삭제');
  await expectBlocked(reader.page, rejectedPath, body);
  // 작성자도 지워진 글의 내용을 볼 수 없다
  await expectBlocked(author.page, rejectedPath, body);

  // 목록: 처리할 요청에는 없고, 끝난 요청을 고르면 있다
  const inList = (url: string) =>
    page
      .getByRole('table', { name: '기관 요청 목록' })
      .getByRole('row')
      .filter({ has: page.locator(`a[href="${new URL(url).pathname}"]`) });
  await page.goto(`${ADMIN}/legal-requests`);
  await expect(page.getByRole('table', { name: '기관 요청 목록' })).toBeVisible();
  await expect(inList(requestUrl)).toHaveCount(0);
  await expect(inList(rejectedUrl)).toHaveCount(0);
  await page.goto(`${ADMIN}/legal-requests?status=CLOSED`);
  await expect(inList(requestUrl)).toContainText('끝남');
  await expect(inList(rejectedUrl)).toContainText('끝남');

  // 메일은 쌓인 차례로 20초마다 나간다. 마지막에 쌓인 것(인정하지 않은 이유)이 온 뒤에 앞의 것을 함께 본다
  const refusal = await latestMail(author.email, /재개 요청 결과 안내/, OUTBOX_WAIT);
  expect(refusal.text).toContain(reason);
  const stopped = await latestMail(author.email, /복제·전송 중단 통보/);
  expect(stopped.text).toContain(rejected.work);
  expect(stopped.text).toContain(CLAIMANT);
  expect(stopped.text).toContain('중단 요청서의 사본을 본 이메일에 붙였습니다');
  expect(stopped.text).toContain('재개를 요구할 수 있습니다');
  // 어느 글인지 전체 주소로 알린다
  expect(stopped.text).toContain(new URL(rejectedPath, author.page.url()).href);
  const claimantStopped = await latestMail(claimant, /복제·전송 중단 통보/);
  expect(claimantStopped.text).toContain(resumed.work);
  const resumeNotice = await latestMail(claimant, /복제·전송 재개 통보/);
  expect(resumeNotice.text).toContain(resumed.work);

  await author.page.context().close();
  await reader.page.context().close();
});

test('긴급차단: 방문자가 보던 댓글을 바로 가리고 작성자에게 알리며, 해제 명령을 적으면 다시 보인다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(180_000);
  await loginAsAdmin(page, signedIn);
  const postId = await writeExamplePost(page, unique('댓글을 가릴 글'), '댓글을 받는 글입니다.');
  await publishExamplePost(page);
  const author = await memberIn(browser, 'block');
  const comment = unique('차단할 댓글');
  await author.page.goto(`/example-posts/${postId}`);
  const form = author.page.locator('form[data-kasl-comment-form="new"]');
  await form.getByRole('textbox', { name: /^댓글 \(/ }).fill(comment);
  await form.getByRole('button', { name: '등록' }).click();

  // 로그인하지 않은 방문자가 본다. 공개 목록은 브라우저가 30초 동안 다시 쓰므로, 확인할 때마다 처음 온 방문자로 연다
  const seen = async (count: number) => {
    const context = await browser.newContext({ locale: 'ko-KR' });
    const visitor = await context.newPage();
    await visitor.goto(`/example-posts/${postId}`);
    await expect(visitor.locator('[data-kasl-comments=""]:not([aria-busy])')).toBeVisible();
    await expect(visitor.locator('[data-kasl-comments] article').getByText(comment)).toHaveCount(
      count,
    );
    await context.close();
  };
  await seen(1);

  // 법이 게시자 통지를 정하지 않은 근거다: 알릴지와 그 이유를 고르지 않으면 등록하지 않는다
  await openNewRequest(page, 'COPYRIGHT_EMERGENCY', '접속차단');
  await expect(page.getByRole('textbox', { name: '요청한 곳' })).toHaveValue('문화체육관광부장관');
  await pickTarget(page, '댓글', comment);
  const notify = page.getByRole('radiogroup', { name: /게시자에게 알릴지/ });
  await expect(notify.getByRole('radio', { checked: true })).toHaveCount(0);
  await page.getByRole('button', { name: '등록', exact: true }).click();
  await expect(h1(page, '기관 요청 등록')).toBeVisible();
  await expect(notify).toHaveAttribute('aria-invalid', 'true');
  await notify.getByRole('radio', { name: '알림', exact: true }).check();
  await page
    .getByRole('textbox', { name: '그렇게 정한 이유' })
    .fill('E2E: 이의를 제기할 수 있게 알린다.');
  await submitRequest(page, '문화체육관광부장관의 긴급차단 명령');
  await seen(0);
  const mail = await latestMail(author.email, /긴급차단 명령/, OUTBOX_WAIT);
  expect(mail.text).toContain('5일 안에');

  await record(page, 'RELEASE_ORDER');
  await page.reload();
  await expect(summary(page)).toContainText('끝남');
  await expect(events(page)).toContainText('해제 명령');
  await seen(1);

  await author.page.context().close();
});

test('후보자의 요청: 요청한 곳은 "후보자"로만 보이고, 이름은 본인 확인 뒤 [이름 보기]와 게시자의 메일에서만 본다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(120_000);
  const candidate = '○○시장 후보자 홍길동';
  await loginAsAdmin(page, signedIn);
  const author = await memberIn(browser, 'candidate');
  const title = unique('후보자가 요청한 글');
  const path = await writeMemberPost(author.page, title, '선거 이야기를 적은 글입니다.');

  await openNewRequest(page, 'CANDIDATE', '삭제');
  await page.getByRole('textbox', { name: '요청한 곳' }).fill(candidate);
  await page.getByRole('radio', { name: '따름', exact: true }).check();
  await page
    .getByRole('textbox', { name: '따르거나 따르지 않는 이유' })
    .fill('E2E: 요청을 받아들인다.');
  await pickTarget(page, '동호회 게시글', title);
  await submitRequest(page, '후보자의 삭제 요청');

  await expect(summary(page)).toContainText('후보자');
  await expect(main(page)).not.toContainText('홍길동');
  // 따르기로 한 삭제 요청은 등록할 때 글을 지우고 끝난다
  await author.page.goto(path);
  await expect(main(author.page)).not.toContainText('선거 이야기를 적은 글입니다.');
  const mail = await latestMail(
    author.email,
    /후보자의 요청으로 게시물이 삭제되었습니다/,
    OUTBOX_WAIT,
  );
  expect(mail.text).toContain(candidate);

  const name = section(page, '요청한 후보자의 이름');
  await name.getByRole('button', { name: '이름 보기(재인증)' }).click();
  // 로그인한 지 오래되지 않았으면 본인 확인을 다시 묻지 않는다
  await expect(reauthDialog(page).or(name.getByText(candidate))).toBeVisible();
  if (await reauthDialog(page).isVisible()) await reauthenticate(page);
  await expect(name).toContainText(candidate);

  await (await menuLink(page, '기관 요청')).click();
  await expect(h1(page, '기관 요청')).toBeVisible();
  // 목록은 처리 중인 요청만 먼저 보이므로, 이미 끝난 이 요청은 상태를 바꿔 찾는다
  await chooseOption(main(page).getByRole('combobox', { name: '상태' }), { label: '끝남' });
  await main(page).getByRole('button', { name: '적용' }).click();
  await expect(main(page).getByRole('table')).toContainText('후보자');
  await expect(main(page)).not.toContainText('홍길동');
  await author.page.context().close();
});

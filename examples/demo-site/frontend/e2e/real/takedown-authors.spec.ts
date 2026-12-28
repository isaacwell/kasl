import type { Browser, Page } from '@playwright/test';
import { chooseOption } from '../select-helpers.ts';
import {
  OUTBOX_WAIT,
  expect,
  h1,
  latestMail,
  loginAsAdmin,
  main,
  menuLink,
  notices,
  pdf,
  test,
  checkRow,
  openPicker,
} from './helpers.ts';
import { memberName, section, signUp } from './member-helpers.ts';

/*
 * 게시자가 여럿인 저작권 게시중단을 실제 서버로 본다: 한 번 등록하면 게시자마다 요청이 나뉘고, 통보일과 재개 절차가 따로 가며,
 * 한 게시자의 글만 다시 보인다(저작권법 제103조 ③, 시행령 제42조). 한 게시자의 글이 여럿이면 재개를 요구한 글만 남긴다.
 * 재개예정일에 저절로 재개하는 것은 시계를 옮길 수 있는 백엔드 테스트(`ModerationTakedownAuthorsTest`)가 본다. 여기서는 소송이
 * 끝나 되살리는 길로 한쪽 글만 다시 보이는지 확인한다.
 */

const TITLE = '권리주장자의 복제·전송 중단 요청';
const BODY = '남의 사진을 붙인 글의 내용입니다.';

/** 한국 시간으로 오늘에서 며칠 뒤의 날짜(YYYY-MM-DD) */
function koreanDate(days: number): string {
  return new Date(Date.now() + 9 * 60 * 60 * 1000 + days * 86_400_000).toISOString().slice(0, 10);
}

async function memberIn(browser: Browser, label: string, stamp: string) {
  const { email, nickname } = memberName(label, stamp);
  return { page: await signUp(browser, email, nickname), email };
}

/** 동호회 게시판에 글을 하나 쓰고 그 글의 주소를 돌려준다 */
async function writeMemberPost(author: Page, title: string): Promise<string> {
  await author.goto('/member-posts/new');
  await expect(h1(author, '글 쓰기')).toBeVisible();
  const write = main(author);
  await write.getByLabel(/^제목( \(필수\))?$/).fill(title);
  await write.getByRole('textbox', { name: '내용', exact: true }).fill(BODY);
  await write.getByRole('button', { name: '글 등록' }).click();
  await expect(h1(author, title)).toBeVisible();
  return new URL(author.url()).pathname;
}

/** 처리 기록을 하나 적는다. 초점은 방금 적은 처리 기록으로 간다 */
async function record(
  page: Page,
  action: string,
  fill: (form: ReturnType<typeof section>) => Promise<void> = () => Promise.resolve(),
): Promise<void> {
  await main(page).getByRole('button', { name: '처리 기록 입력', exact: true }).click();
  const form = page.getByRole('dialog', { name: '처리 기록 입력' });
  await chooseOption(form.getByRole('combobox', { name: '할 일' }), action);
  await fill(form);
  const saved = page.waitForResponse(
    (response) =>
      response.request().method() === 'POST' && /\/legal-requests\/\d+\//.test(response.url()),
  );
  await form.getByRole('button', { name: '기록', exact: true }).click();
  expect((await saved).status()).toBe(200);
  await expect(page.getByRole('heading', { name: '처리 기록', exact: true })).toBeFocused();
}

const summary = (page: Page) => section(page, '요청 내용');
const together = (page: Page) => section(page, '함께 접수된 요청');
const targets = (page: Page) => main(page).getByRole('region', { name: '대상 글', exact: true });

async function expectShown(reader: Page, path: string, shown: boolean): Promise<void> {
  await reader.goto(path);
  await expect(reader.locator('[data-site-member-post-measure]')).toHaveCount(shown ? 0 : 1);
  if (shown) await expect(main(reader)).toContainText(BODY);
  else await expect(main(reader)).not.toContainText(BODY);
}

test('게시자 둘의 글을 한 번에 중단하면 요청이 나뉘고, 재개를 요구한 글만 다시 보이며 다른 글은 중단된 채 남는다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(240_000);
  const stamp = `${test.info().project.name.slice(0, 2)}${Date.now().toString(36)}`;
  const first = await memberIn(browser, 'authora', stamp);
  const second = await memberIn(browser, 'authorb', stamp);
  const resumed = await writeMemberPost(first.page, `나눔 가 ${stamp}`);
  const kept = await writeMemberPost(first.page, `나눔 나 ${stamp}`);
  const other = await writeMemberPost(second.page, `나눔 다 ${stamp}`);
  await loginAsAdmin(page, signedIn);

  // 등록 한 번으로 세 글을 모두 가리고, 게시자마다 요청을 만든다
  await (await menuLink(page, '기관 요청')).click();
  await page.getByRole('link', { name: '기관 요청 등록' }).click();
  await expect(h1(page, '기관 요청 등록')).toBeVisible();
  await chooseOption(page.getByRole('combobox', { name: '근거' }), 'COPYRIGHT_TAKEDOWN');
  await page.getByRole('radio', { name: '복제·전송의 중단', exact: true }).check();
  await expect(main(page)).toContainText('게시자마다 요청을 따로 등록합니다');
  await chooseOption(page.getByRole('combobox', { name: '글 종류' }), {
    label: '동호회 게시글',
  });
  // 검색어를 바꿔 가며 세 글을 고르고 [선택]을 한 번 누른다
  const dialog = await openPicker(page, main(page), '동호회 게시글 찾기');
  for (const name of ['가', '나', '다']) {
    const title = `나눔 ${name} ${stamp}`;
    await checkRow(dialog, title, new RegExp(title));
  }
  await dialog.getByRole('button', { name: '선택', exact: true }).click();
  await expect(main(page).locator('[data-kasl-picked]')).toHaveCount(3);
  const claimant = `claimant-${stamp}@example.org`;
  await page.getByRole('textbox', { name: /^저작물/ }).fill(`봄 사진집 ${stamp}`);
  await page.getByRole('textbox', { name: /^성명\(상호\)/ }).fill('나무사진관');
  await page.getByRole('textbox', { name: '이메일' }).fill(claimant);
  await page
    .getByRole('group', { name: /^받은 요청서·명령서/ })
    .locator('input[type="file"]')
    .setInputFiles({ name: '중단요청서.pdf', mimeType: 'application/pdf', buffer: pdf() });
  await page.getByRole('button', { name: '등록', exact: true }).click();
  await expect(notices(page)).toContainText(
    '요청 2건으로 나누어 등록하고 글을 모두 숨김 처리했습니다',
  );
  await expect(h1(page, TITLE)).toBeVisible();
  await expect(targets(page)).toContainText(resumed);
  await expect(targets(page)).toContainText(kept);
  await expect(targets(page)).not.toContainText(other);
  await expect(together(page).getByRole('link')).toHaveCount(1);
  const firstUrl = page.url();
  const otherUrl = new URL(
    (await together(page).getByRole('link').getAttribute('href')) ?? '',
    page.url(),
  ).href;
  for (const path of [resumed, kept, other]) await expectShown(second.page, path, false);

  // 한 게시자의 통보 마침은 다른 게시자의 단계에 미치지 않는다
  await record(page, 'NOTICE_DONE');
  await expect(summary(page)).toContainText('재개 요청 기간');
  await expect(together(page)).toContainText('중단 통보 확인 전');

  // 재개를 요구한 글만 남기고 나머지는 새 요청으로 나뉜다
  await record(page, 'RESUME_REQUESTED', async (form) => {
    const requested = form.getByRole('group', { name: /^재개를 요구한 글/ });
    await expect(requested.getByRole('checkbox', { checked: true })).toHaveCount(0);
    await requested.getByRole('checkbox', { name: new RegExp(`${resumed}$`) }).check();
    await form.getByRole('textbox', { name: /^성명\(상호\)/ }).fill('글쓴이');
    await form.getByRole('textbox', { name: '이메일' }).fill(first.email);
  });
  await expect(targets(page)).not.toContainText(kept);
  await expect(together(page).getByRole('link')).toHaveCount(2);

  await record(page, 'RESUME_DECISION', async (form) => {
    await form.getByRole('radio', { name: '인정함(재개 예정)' }).check();
    await form.getByRole('textbox', { name: '재개예정일' }).fill(koreanDate(7));
  });
  await expect(summary(page)).toContainText('재개 예정');
  await record(page, 'SUIT_FILED', async (form) => {
    await form.getByRole('textbox', { name: '법원' }).fill('서울중앙지방법원');
    await form.getByRole('textbox', { name: '사건 번호' }).fill('2026가합0000');
  });
  await record(page, 'RESTORE', async (form) => {
    await form.getByRole('textbox', { name: '메모' }).fill('E2E: 권리주장자가 소송을 거두었다.');
  });
  await expectShown(second.page, resumed, true);
  await expectShown(second.page, kept, false);
  await expectShown(second.page, other, false);

  // 다른 게시자의 요청은 그대로 통보를 기다리고, 받은 요청서는 그 요청에서도 보인다
  await page.goto(otherUrl);
  await expect(summary(page)).toContainText('중단 통보 확인 전');
  await expect(targets(page)).toContainText(other);
  await expect(section(page, '받은 서류')).toContainText('중단요청서.pdf');
  await expect(together(page).locator(`a[href="${new URL(firstUrl).pathname}"]`)).toBeVisible();

  // 게시자에게는 자기 글의 위치만, 권리주장자에게는 한 통에 모든 위치를 알린다
  const toSecond = await latestMail(second.email, /복제·전송 중단 통보/, OUTBOX_WAIT);
  expect(toSecond.text).toContain(new URL(other, page.url()).pathname);
  expect(toSecond.text).not.toMatch(new RegExp(`${resumed}(?!\\d)`));
  const toClaimant = await latestMail(claimant, /복제·전송 중단 통보/, OUTBOX_WAIT);
  for (const path of [resumed, kept, other]) expect(toClaimant.text).toContain(path);

  await first.page.context().close();
  await second.page.context().close();
});

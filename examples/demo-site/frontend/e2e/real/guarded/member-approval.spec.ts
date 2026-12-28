import type { Page } from '@playwright/test';
import {
  actionStatus,
  type ReceivedMail,
  OUTBOX_WAIT,
  expect,
  h1,
  latestMail,
  loginAsAdmin,
  openTab,
  main,
  menuLink,
  notices,
  reauthDialog,
  reauthenticate,
  test,
} from '../helpers.ts';
import { memberLogin, memberName, result, submitSignUp } from '../member-helpers.ts';

/*
 * 가입 승인 방식 (`kasl.member.signup-mode=approval`, 셋째 구성): 신청하면 승인을 기다린다고 알리고, 승인하기 전에는 로그인할 수 없다.
 * 승인과 거절은 메일로 알리고, 거절하면 신청한 정보가 남지 않는다.
 */

const stampOf = () => `${test.info().project.name.slice(0, 2)}${Date.now().toString(36)}`;
const meStatus = async (page: Page) => (await page.request.get('/api/member/me')).status();

/** 로그인 폼의 오류. 화면에는 빈 알림 자리가 함께 있어 글로 고른다 */
const alertWith = (page: Page, text: string) =>
  main(page).getByRole('alert').filter({ hasText: text });

/** 회원 관리에서 닉네임으로 신청을 찾아 연다. 본인 확인은 방금 했으면 묻지 않는다 */
async function openMember(page: Page, nickname: string): Promise<void> {
  await (await menuLink(page, '회원 관리')).click();
  await expect(h1(page, '회원 관리')).toBeVisible();
  await expect(main(page).getByRole('row').filter({ hasText: nickname })).toContainText(
    '승인 대기',
  );
  await main(page).getByRole('link', { name: nickname }).click();
  const title = h1(page, `회원: ${nickname}`);
  await expect(reauthDialog(page).or(title)).toBeVisible();
  if (await reauthDialog(page).isVisible()) await reauthenticate(page);
  await expect(title).toBeVisible();
}

const resultMail = (email: string, subject: RegExp): Promise<ReceivedMail> =>
  latestMail(email, subject, OUTBOX_WAIT);

test('가입을 신청하면 승인을 기다리고, 관리자가 승인하면 메일을 받고 로그인한다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(120_000);
  const { email, nickname } = memberName('apply', stampOf());
  const applicant = await submitSignUp(browser, email, nickname);
  await expect(result(applicant)).toContainText(
    '가입 신청을 받았습니다. 관리자가 승인하면 이메일로 알려 드립니다.',
  );

  // 승인하기 전: 비밀번호가 맞아도 로그인되지 않고, 기다리는 중이라고 알린다
  await memberLogin(applicant, email);
  await expect(alertWith(applicant, '승인을 기다리고 있습니다')).toBeVisible();
  expect(await meStatus(applicant)).toBe(401);
  // 비밀번호가 틀린 사람에게는 신청한 이메일이라는 사실을 알리지 않는다
  await memberLogin(applicant, email, 'Wrong-Password-For-This-1');
  await expect(alertWith(applicant, '로그인하지 못했습니다')).toBeVisible();
  await expect(main(applicant)).not.toContainText('승인을 기다리고 있습니다');

  // 관리자: 할 일에 뜨고, 신청을 열어 승인한다
  await loginAsAdmin(page, signedIn);
  const todo = page.getByRole('region', { name: '할 일', exact: true });
  await expect(todo).toBeVisible();
  const showAll = todo.getByRole('button', { name: /^모두 보기/ });
  if (await showAll.isVisible()) await showAll.click();
  await expect(todo).toContainText('승인을 기다리는 가입 신청이 있습니다');
  await openMember(page, nickname);
  await expect(main(page)).toContainText('가입 신청 정보가 자동으로 삭제됩니다.');
  await openTab(page, '회원 조치');
  await main(page).getByRole('button', { name: '가입 승인' }).click();
  await page
    .getByRole('dialog', { name: '가입 승인' })
    .getByRole('button', { name: '가입 승인' })
    .click();
  await expect(actionStatus(page, `${nickname} 님의 가입을 승인했습니다.`)).toBeInViewport();

  const mail = await resultMail(email, /가입이 승인되었습니다/);
  expect(mail.text).toContain('이제 로그인할 수 있습니다.');
  await memberLogin(applicant, email);
  await expect(h1(applicant, '내 정보')).toBeVisible();
  await expect(main(applicant)).toContainText(`${nickname} 님의 회원 정보입니다.`);
  await applicant.context().close();
});

test('가입을 거절하면 신청 정보가 삭제되었다는 메일이 가고, 로그인할 수 없으며 같은 이메일로 다시 신청할 수 있다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(120_000);
  const { email, nickname } = memberName('reject', stampOf());
  const applicant = await submitSignUp(browser, email, nickname);

  await loginAsAdmin(page, signedIn);
  await openMember(page, nickname);
  await openTab(page, '회원 조치');
  await main(page).getByRole('button', { name: '가입 거절' }).click();
  const dialog = page.getByRole('dialog', { name: '가입 거절' });
  const reason = `E2E 거절 사유 ${stampOf()}`;
  await dialog.getByRole('textbox', { name: /사유/ }).fill(reason);
  await dialog.getByRole('button', { name: '가입 거절' }).click();
  await expect(notices(page)).toContainText('가입을 거절하고 신청 정보를 삭제했습니다.');
  await expect(h1(page, '회원 관리')).toBeVisible();
  await expect(main(page).getByRole('link', { name: nickname })).toHaveCount(0);

  // 메일: 결과와 지운 사실만 알린다. 관리자가 적은 사유는 보내지 않는다
  const mail = await resultMail(email, /가입 신청 결과 안내/);
  expect(mail.text).toContain('가입 신청이 승인되지 않았습니다.');
  expect(mail.text).toContain('모두 삭제했습니다.');
  expect(mail.text).not.toContain(reason);
  await memberLogin(applicant, email);
  await expect(alertWith(applicant, '로그인하지 못했습니다')).toBeVisible();
  expect(await meStatus(applicant)).toBe(401);
  await applicant.context().close();

  // 같은 이메일의 새 신청은 처음 신청처럼 받는다
  const again = await submitSignUp(browser, email, nickname);
  await expect(result(again)).toContainText('가입 신청을 받았습니다.');
  await again.context().close();
});

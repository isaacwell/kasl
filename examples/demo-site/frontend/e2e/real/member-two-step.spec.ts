import type { Page } from '@playwright/test';
import { codeIn, expect, h1, latestMail, mailCount, main, test } from './helpers.ts';
import { PASSWORD, memberLogin, memberName, openMeTab, section, signUp } from './member-helpers.ts';

/*
 * 2단계 로그인을 실제 서버로 끝까지 본다: 내 정보에서 켜기 → 다른 기기의 로그아웃 → 비밀번호와 이메일의 인증 코드로 로그인 →
 * 코드를 확인하고 패스키 등록 → 패스키로 확인하고 이메일 변경 → 새 이메일과 패스키로 로그인 → 끄기. 메일은 개발용 메일 수신(mailpit)에서 꺼낸다. 잠금·만료·동시 요청은 백엔드 통합 테스트가 본다.
 */

const stampOf = () => `${test.info().project.name.slice(0, 2)}${Date.now().toString(36)}`;
const meStatus = async (page: Page) => (await page.request.get('/api/member/me')).status();
const twoStep = (page: Page) => section(page, '2단계 로그인');
const LOGIN_CODE = /로그인 인증 코드/;

/** 메일은 응답 뒤에 따로 나가므로 올 때까지 기다린 인증 코드. 제목이 무엇을 하는 코드인지 알린다 */
async function codeOf(email: string, subject: RegExp): Promise<string> {
  await expect.poll(() => mailCount(email, subject)).toBe(1);
  return codeIn(await latestMail(email, subject));
}

test('2단계 로그인 활성화 → 이메일 코드로 로그인 → 패스키 등록 → 이메일 변경 → 끄기', async ({
  browser,
}) => {
  test.setTimeout(180_000);
  const { email, nickname } = memberName('twostep', stampOf());
  const first = await signUp(browser, email, nickname);
  // 가상 인증기는 켠 뒤에 여는 문서부터 통한다
  await first.context().credentials.install();
  await first.reload();
  await openMeTab(first, '로그인과 보안');

  const otherContext = await browser.newContext({ locale: 'ko-KR' });
  const other = await otherContext.newPage();
  await memberLogin(other, email);
  await expect(h1(other, '내 정보')).toBeVisible();

  await twoStep(first).getByRole('button', { name: '2단계 로그인 활성화' }).click();
  await twoStep(first)
    .getByLabel(/^현재 비밀번호/)
    .fill(PASSWORD);
  await twoStep(first).getByRole('button', { name: '인증 코드 받기' }).click();
  await twoStep(first)
    .getByLabel(/^인증 코드/)
    .fill(await codeOf(email, /2단계 로그인을 활성화하는 인증 코드/));
  await twoStep(first).getByRole('button', { name: '2단계 로그인 활성화' }).click();
  await expect(twoStep(first)).toContainText('상태: 사용 중');
  expect(await meStatus(first)).toBe(200);
  expect(await meStatus(other)).toBe(401);

  // 비밀번호만으로는 로그인되지 않는다. 등록한 패스키가 없으므로 코드를 바로 받는다
  await memberLogin(other, email);
  await expect(h1(other, '한 번 더 확인')).toBeVisible();
  const code = main(other).getByLabel(/^인증 코드/);
  await expect(code).toBeVisible();
  expect(await meStatus(other)).toBe(401);
  await code.fill(codeIn(await latestMail(email, LOGIN_CODE)));
  await main(other).getByRole('button', { name: '확인하고 로그인' }).click();
  await expect(h1(other, '내 정보')).toBeVisible();

  // 켠 회원은 비밀번호에 더해 지금 이메일의 코드를 확인해야 패스키를 등록한다
  const passkeys = section(first, '패스키');
  await passkeys.getByRole('button', { name: '패스키 추가' }).click();
  await passkeys.getByLabel(/^패스키 이름/).fill('집 노트북');
  await passkeys.getByLabel(/^현재 비밀번호/).fill(PASSWORD);
  await passkeys.getByRole('button', { name: '인증 코드 받기' }).click();
  await passkeys.getByLabel(/^인증 코드/).fill(await codeOf(email, /패스키를 등록하는 인증 코드/));
  await passkeys.getByRole('button', { name: '확인하고 계속' }).click();
  await passkeys.getByRole('button', { name: '패스키 등록', exact: true }).click();
  await expect(passkeys.getByRole('listitem')).toContainText('집 노트북');

  // 등록한 패스키로 확인하면 지금 이메일의 코드 없이 이메일을 변경한다. 새 주소의 코드는 늘 확인한다
  const { email: moved } = memberName('twostepnew', stampOf());
  const emailSection = section(first, '이메일 변경');
  await emailSection.getByRole('button', { name: '새 이메일 주소로 변경' }).click();
  await emailSection.getByLabel(/^새 이메일/).fill(moved);
  await emailSection.getByLabel(/^현재 비밀번호/).fill(PASSWORD);
  await emailSection.getByRole('button', { name: '패스키로 확인' }).click();
  await emailSection.getByLabel(/^인증 코드/).fill(await codeOf(moved, /이메일 변경 인증 코드/));
  await emailSection.getByRole('button', { name: '이메일 변경', exact: true }).click();
  await expect(h1(first, '로그인')).toBeVisible();
  expect(await meStatus(other)).toBe(401);

  // 새 이메일로 로그인해도 2단계 로그인은 켜져 있고, 두 번째 확인에서 패스키를 선택할 수 있다
  await memberLogin(first, moved);
  await main(first).getByRole('button', { name: '패스키로 확인' }).click();
  await expect(h1(first, '내 정보')).toBeVisible();

  await openMeTab(first, '로그인과 보안');
  await twoStep(first).getByRole('button', { name: '2단계 로그인 비활성화' }).click();
  await twoStep(first)
    .getByLabel(/^현재 비밀번호/)
    .fill(PASSWORD);
  await twoStep(first).getByRole('button', { name: '패스키로 확인' }).click();
  await expect(twoStep(first)).toContainText('상태: 사용 안 함');
  await main(first).getByRole('button', { name: '로그아웃', exact: true }).click();
  await expect(first).toHaveURL(/\/$/);
  await memberLogin(first, moved);
  await expect(h1(first, '내 정보')).toBeVisible();

  await otherContext.close();
  await first.context().close();
});

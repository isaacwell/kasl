import type { Page } from '@playwright/test';
import { actionStatus, expectNoViolations } from '../helpers.ts';
import {
  codeIn,
  expect,
  h1,
  latestMail,
  loginAsAdmin,
  openTab,
  main,
  reauthenticate,
  test,
  menuLink,
} from './helpers.ts';
import {
  PASSWORD,
  agreeTerms,
  memberLogin,
  memberName,
  result,
  section,
  signUp,
} from './member-helpers.ts';

/*
 * 만 14세 미만의 그 자리 보호자 동의를 실제 서버로 본다: 가입, "만 14세 미만 확인됨" 계정의 되살리기,
 * 만 14세 전 아동의 선택 항목 동의. 보호자의 휴대폰 본인인증은 데모의 개발 환경 전용 테스트용 업체 연동
 * (`DevIdentityVerifier`)과 그 가짜 인증 창(`src/member/dev-identity.tsx`)이 대신한다.
 * 단계마다 axe 검사(위반 0건)를 한다.
 */

const stampOf = () => `${test.info().project.name.slice(0, 2)}${Date.now().toString(36)}`;
// 가입·되살리기는 가입 계약과 개인정보 처리를 따로 체크하고, 선택 항목은 하나만 체크한다
const CONTRACT =
  /^아동의 법정대리인으로서 아동이 이용약관에 따라 회원으로 가입해 이용하는 것에 동의합니다/;
const PRIVACY = /^아동의 법정대리인으로서 아동의 개인정보 처리에 동의합니다/;
const ITEM = /^아동의 법정대리인으로서 동의합니다/;
const CONSENT_BUTTON = '시험용 휴대폰 본인인증으로 동의하기';
const identityWindow = (page: Page) => page.getByRole('dialog', { name: '시험용 휴대폰 본인인증' });

/** 보호자 동의 단계: 확인 문구에 체크하고 테스트용 인증 창에서 고른 사람으로 인증한다 */
async function guardianConsents(
  page: Page,
  person: '성인 보호자' | '미성년자(동의가 거절됩니다)',
  statements: readonly RegExp[] = [CONTRACT, PRIVACY],
) {
  for (const name of statements) {
    const statement = main(page).getByRole('checkbox', { name });
    if (!(await statement.isChecked())) await statement.check();
  }
  await main(page).getByRole('button', { name: CONSENT_BUTTON }).click();
  await expect(identityWindow(page)).toBeVisible();
  await identityWindow(page).getByRole('radio', { name: person }).check();
  await identityWindow(page).getByRole('button', { name: '인증 완료' }).click();
  await expect(identityWindow(page)).toHaveCount(0);
}

test('만 14세 미만 가입: 보호자가 그 자리에서 확인 문구에 체크하고 본인인증해야 아동의 정보를 받고, 만 14세 전의 선택 항목 동의도 보호자와 함께 한다', async ({
  browser,
}) => {
  test.setTimeout(120_000);
  const { email, nickname } = memberName('child', stampOf());
  const context = await browser.newContext({ locale: 'ko-KR' });
  const page = await context.newPage();
  await page.goto('/member/signup');
  await expect(h1(page, '회원 가입')).toBeVisible();
  await main(page).getByRole('radio', { name: '만 14세 미만입니다' }).check();
  await expect(main(page)).toContainText('보호자(부모님 등 법정대리인)가 먼저 동의해야');
  await main(page).getByRole('button', { name: '다음' }).click();

  // 보호자 단계: 아동의 이메일은 아직 묻지 않는다
  await expect(main(page).getByRole('button', { name: CONSENT_BUTTON })).toBeVisible();
  await expect(main(page).getByLabel(/^이메일/)).toHaveCount(0);
  await expectNoViolations(page);
  // 확인 문구에 체크하지 않으면 본인인증을 시작하지 않는다
  await main(page).getByRole('button', { name: CONSENT_BUTTON }).click();
  await expect(main(page).getByText('보호자께서 확인 문구에 직접 체크해 주세요.')).toHaveCount(2);
  await expect(main(page).getByRole('checkbox', { name: CONTRACT })).toBeFocused();
  await expect(identityWindow(page)).toHaveCount(0);
  // 하나만 체크해도 시작하지 않고 빠진 칸으로 간다
  await main(page).getByRole('checkbox', { name: CONTRACT }).check();
  await main(page).getByRole('button', { name: CONSENT_BUTTON }).click();
  await expect(main(page).getByRole('checkbox', { name: PRIVACY })).toBeFocused();
  await expect(identityWindow(page)).toHaveCount(0);

  // 테스트용 인증 창(업체의 인증 창 자리)도 접근성 검사를 받는다
  await main(page).getByRole('checkbox', { name: PRIVACY }).check();
  await main(page).getByRole('button', { name: CONSENT_BUTTON }).click();
  await expect(identityWindow(page)).toBeVisible();
  await expectNoViolations(page);
  await identityWindow(page).getByRole('button', { name: '인증 취소' }).click();
  await expect(identityWindow(page)).toHaveCount(0);

  // 성인이 아니면 동의로 받지 않는다
  await guardianConsents(page, '미성년자(동의가 거절됩니다)');
  await expect(main(page)).toContainText('성인이 아니어서 법정대리인으로 동의할 수 없습니다');
  await expect(main(page).getByLabel(/^이메일/)).toHaveCount(0);

  // 성인 보호자가 동의하면 그제야 이메일을 묻는다
  await guardianConsents(page, '성인 보호자');
  await expect(main(page).getByRole('heading', { name: '이메일' })).toBeFocused();
  await main(page)
    .getByLabel(/^이메일/)
    .fill(email);
  await main(page).getByRole('button', { name: '인증 코드 받기' }).click();
  await main(page)
    .getByLabel(/^인증 코드/)
    .fill(codeIn(await latestMail(email)));
  await main(page).getByRole('button', { name: '확인' }).click();
  await expect(main(page).getByRole('heading', { name: '가입 정보 입력' })).toBeFocused();
  await main(page)
    .getByLabel(/^닉네임/)
    .fill(nickname);
  await main(page)
    .getByLabel(/^비밀번호 \(/)
    .fill(PASSWORD);
  await main(page)
    .getByLabel(/^비밀번호 확인/)
    .fill(PASSWORD);
  await agreeTerms(page);
  await main(page).getByRole('button', { name: '가입하기' }).click();
  await expect(result(page)).toContainText('가입했습니다');

  await memberLogin(page, email);
  await expect(h1(page, '내 정보')).toBeVisible();
  await expect(main(page)).toContainText(/아동 가입: .*보호자\(법정대리인\)가 동의했습니다/);

  // 만 14세 전의 선택 항목 동의: 혼자 동의하지 않고 보호자 동의 단계가 열린다
  const consents = section(page, '동의 관리');
  // 데모에는 민감정보 동의 항목이 없어 철회 안내를 보이지 않는다
  await expect(consents.getByRole('button', { name: /설문 요청.* 동의$/ })).toBeVisible();
  await expect(consents).not.toContainText('민감정보 동의를 철회하면');
  await consents.getByRole('button', { name: /설문 요청.* 동의$/ }).click();
  await expect(main(page).getByRole('button', { name: CONSENT_BUTTON })).toBeVisible();
  await expect(main(page)).toContainText('만 14세가 되기 전에는 보호자가 함께 동의해야 합니다');
  await expectNoViolations(page);
  await guardianConsents(page, '성인 보호자', [ITEM]);
  await expect(consents).toContainText('에 동의함');
  await expect(consents.getByRole('button', { name: /설문 요청.* 동의 철회$/ })).toBeVisible();

  await context.close();
});

test('만 14세 미만 확인됨: 관리자가 표시하면 로그인 화면이 보호자 동의 단계만 보이고, 보호자가 동의하면 다시 로그인해 아동 가입으로 쓴다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(120_000);
  const { email, nickname } = memberName('restore', stampOf());
  const member = await signUp(browser, email, nickname);

  await loginAsAdmin(page, signedIn);
  await (await menuLink(page, '회원 관리')).click();
  await main(page).getByRole('link', { name: nickname }).click();
  await reauthenticate(page);
  await expect(h1(page, `회원: ${nickname}`)).toBeVisible();
  await openTab(page, '회원 조치');
  await main(page).getByRole('button', { name: '만 14세 미만 확인됨' }).click();
  const dialog = page.getByRole('dialog', { name: '만 14세 미만 확인됨' });
  await dialog.getByRole('textbox', { name: /사유/ }).fill('E2E: 보호자의 연락으로 확인');
  await dialog.getByRole('button', { name: '만 14세 미만 확인됨' }).click();
  await expect(
    actionStatus(page, `${nickname} 님을 만 14세 미만으로 표시하고 이용을 중지했습니다.`),
  ).toBeInViewport();
  // 그 회원의 세션은 끝났다
  expect((await member.request.get('/api/member/me')).status()).toBe(401);

  await memberLogin(member, email);
  await expect(main(member)).toContainText('만 14세 미만으로 확인되어 계정 이용이 중지되었습니다');
  await expect(main(member).getByRole('button', { name: CONSENT_BUTTON })).toBeVisible();
  await expectNoViolations(member);
  await guardianConsents(member, '성인 보호자');
  await expect(main(member)).toContainText('보호자의 동의를 받았습니다. 다시 로그인해 주세요.');

  await memberLogin(member, email);
  await expect(h1(member, '내 정보')).toBeVisible();
  await expect(main(member)).toContainText(/아동 가입: .*보호자\(법정대리인\)가 동의했습니다/);

  await member.context().close();
});

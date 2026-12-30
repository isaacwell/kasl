import type { Browser, Page } from '@playwright/test';
import { registerLogLeakMarker } from '@isaacwell/kasl/testing/e2e-real';
import { codeIn, expect, h1, latestMail, main } from './helpers.ts';

/*
 * 회원 모듈(kasl-member)의 실제 서버 E2E가 함께 쓰는 도구: 가입(이메일 → 메일의 인증 코드 → 정보) → 로그인.
 */

/** 테스트용 비밀번호(15자 이상). 실제 계정의 것이 아니다 */
export const PASSWORD = 'Another-Good-Password-2';
export const result = (page: Page) =>
  page.locator('[data-kasl-member-result], [data-kasl-report-result]');
export const memberLink = (page: Page) => page.locator('[data-site-member-link]');
export const section = (page: Page, name: string) => main(page).getByRole('region', { name });

/** 내 정보의 탭을 연다. 처음 여는 탭은 그 구역들의 응답이 모두 온 뒤에 보인다 */
export async function openMeTab(
  page: Page,
  name: '기본 정보와 동의' | '문의와 기록' | '로그인과 보안' | '회원 탈퇴',
): Promise<void> {
  const tab = main(page).getByRole('tab', { name, exact: true });
  await tab.click();
  await expect(tab).toHaveAttribute('aria-selected', 'true');
}

/**
 * 회원이라는 사실이 민감정보인 사이트(운영 주체의 법적 성격 질문 3이 예)이면 가입 정보 단계에 나오는 민감정보 별도 동의(필수)에
 * 체크한다. 그런 사이트이 아니면 칸이 없어 아무것도 하지 않는다
 */
export async function agreeSensitiveMembership(page: Page): Promise<void> {
  const membership = main(page).getByRole('group', {
    name: '민감정보 처리에 대한 별도 동의',
  });
  if ((await membership.count()) > 0) await membership.getByRole('checkbox').check();
}

/** 가입 정보 단계의 이용약관(필수)에 동의한다. 첫 약관은 setup(`first-admin.setup.ts`)이 화면으로 시행했다 */
export async function agreeTerms(page: Page): Promise<void> {
  await main(page)
    .getByRole('checkbox', { name: /^이용약관\(버전 \d+, .+ 시행\)에 동의합니다/ })
    .check();
}

/**
 * 새 브라우저에서 가입 정보까지 채우고 [가입하기]를 누른다(나이 → 이메일 → 메일의 인증 코드 → 정보). 결과는 기다리지 않는다.
 * `extend`면 정보 단계에서 [시간 연장]을 눌러 서버가 확인된 상태를 늘리는지도 본다
 */
export async function sendSignUp(
  browser: Browser,
  email: string,
  nickname: string,
  { extend = false }: { extend?: boolean } = {},
): Promise<Page> {
  // 따로 연 브라우저라 자동 픽스처가 보지 않는다: 비밀번호를 로그 누출 검사의 표시 값으로 직접 알린다
  registerLogLeakMarker(PASSWORD);
  const context = await browser.newContext({ locale: 'ko-KR' });
  const page = await context.newPage();
  await page.goto('/member/signup');
  await expect(h1(page, '회원 가입')).toBeVisible();
  await main(page).getByRole('radio', { name: '만 14세 이상입니다' }).check();
  await main(page).getByRole('button', { name: '다음' }).click();
  await expect(main(page).getByRole('heading', { name: '이메일' })).toBeFocused();
  await main(page)
    .getByLabel(/^이메일/)
    .fill(email);
  await main(page).getByRole('button', { name: '인증 코드 받기' }).click();
  await expect(main(page).getByRole('heading', { name: '인증 코드 입력' })).toBeFocused();
  await expect(main(page)).toContainText(`${email} 주소로 인증 코드를 보냈습니다`);

  // 코드를 맞히기 전에는 계정이 없다: 가입의 마지막 단계는 409다
  const { termsVersion } = (await (
    await page.request.get('/api/member/auth/signup-options')
  ).json()) as { termsVersion: number };
  const early = await page.request.post('/api/member/auth/signup', {
    data: { password: PASSWORD, nickname, ageOver14: true, termsVersion },
    headers: { 'X-XSRF-TOKEN': await csrf(page) },
  });
  expect(early.status()).toBe(409);
  expect(((await early.json()) as { code: string }).code).toBe('verification-required');

  await main(page)
    .getByLabel(/^인증 코드/)
    .fill(codeIn(await latestMail(email)));
  await main(page).getByRole('button', { name: '확인' }).click();
  await expect(main(page).getByRole('heading', { name: '가입 정보 입력' })).toBeFocused();
  if (extend) {
    // 끝 시각과 남은 시간, 연장 방법을 처음부터 글로 보이고 [시간 연장]은 서버에서 늘린다 (KWCAG 6.2.1)
    const time = main(page).locator('[data-kasl-signup-time]');
    await expect(time).toContainText('까지 가입을 마쳐 주세요');
    await expect(time).toContainText('남은 연장 10번');
    const extended = page.waitForResponse(
      (response) => new URL(response.url()).pathname === '/api/member/auth/signup/extend',
    );
    await main(page).getByRole('button', { name: '시간 연장' }).click();
    expect((await extended).status()).toBe(200);
    await expect(time).toContainText('남은 연장 9번');
  }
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
  await agreeSensitiveMembership(page);
  await main(page).getByRole('button', { name: '가입하기' }).click();
  return page;
}

/** 새 브라우저에서 가입 신청을 낸다(`sendSignUp`). 결과 화면에서 끝난다 */
export async function submitSignUp(
  browser: Browser,
  email: string,
  nickname: string,
  options: { extend?: boolean } = {},
): Promise<Page> {
  const page = await sendSignUp(browser, email, nickname, options);
  await expect(result(page)).toBeVisible();
  return page;
}

/** 새 브라우저에서 가입하고 로그인한다(`submitSignUp`) */
export async function signUp(
  browser: Browser,
  email: string,
  nickname: string,
  options: { extend?: boolean } = {},
): Promise<Page> {
  const page = await submitSignUp(browser, email, nickname, options);
  await expect(result(page)).toContainText('가입했습니다. 이제 로그인할 수 있습니다.');

  await main(page).getByRole('link', { name: '로그인' }).click();
  await expect(h1(page, '로그인')).toBeVisible();
  await main(page)
    .getByLabel(/^이메일/)
    .fill(email);
  await main(page)
    .getByLabel(/^비밀번호 \(/)
    .fill(PASSWORD);
  await main(page).getByRole('button', { name: '로그인', exact: true }).click();
  await expect(h1(page, '내 정보')).toBeVisible();
  await expect(main(page)).toContainText(`${nickname} 님의 회원 정보입니다.`);
  await expect(memberLink(page)).toHaveText('내 정보');
  return page;
}

/** 이 브라우저의 CSRF 토큰(쿠키와 같은 값이 응답 헤더로도 온다) */
export async function csrf(page: Page): Promise<string> {
  const response = await page.request.get('/api/public/csrf-token');
  return response.headers()['x-xsrf-token'] ?? '';
}

/** 로그인 화면에서 이메일과 비밀번호로 로그인한다 */
export async function memberLogin(page: Page, email: string, password = PASSWORD): Promise<void> {
  await page.goto('/member/login');
  await expect(h1(page, '로그인')).toBeVisible();
  await main(page)
    .getByLabel(/^이메일/)
    .fill(email);
  await main(page)
    .getByLabel(/^비밀번호 \(/)
    .fill(password);
  await main(page).getByRole('button', { name: '로그인', exact: true }).click();
}

/** 실행마다 다른 회원의 이메일과 닉네임 */
export function memberName(label: string, stamp: string): { email: string; nickname: string } {
  return { email: `${label}-${stamp}@example.org`, nickname: `${label}${stamp}`.slice(0, 20) };
}

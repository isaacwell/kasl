import { type Page, expect, test } from '@playwright/test';
import {
  type FakeWorldPatch,
  chooseTheme,
  expectNoHorizontalScroll,
  expectNoViolations,
  h1,
  mailsTo,
  main,
  open,
  openMeTab,
  smallTargets,
  tabTo,
} from './helpers.ts';

/*
 * 2단계 로그인: 로그인 화면의 두 번째 확인(이메일 인증 코드)과 내 정보에서 켜고 끄기. 견본 회원에게는 등록한 패스키가 없어
 * 로그인하면 코드 단계가 바로 온다. 실제 서버의 흐름과 패스키 확인은 `e2e/real/member-two-step.spec.ts`가 본다.
 */

const MEMBER = { email: 'member@example.com', password: 'Correct-Horse-Battery-1' };
const LOGIN_TITLE = '한 번 더 확인';
const codeHeading = (page: Page) =>
  main(page).getByRole('heading', { name: '이메일 인증 코드 입력' });
const codeField = (page: Page) => main(page).getByLabel(/^인증 코드/);
const section = (page: Page) => main(page).getByRole('region', { name: '2단계 로그인' });

/** 가짜 서버가 견본 회원에게 마지막으로 보낸 메일의 6자리 인증 코드와 지금까지 보낸 메일 수 */
async function mails(page: Page): Promise<{ count: number; code: string }> {
  const mine = await mailsTo(page, MEMBER.email);
  return {
    count: mine.length,
    code: /인증 코드: (\d{6})/.exec(mine.at(-1)?.text ?? '')?.[1] ?? '',
  };
}

async function enterPassword(page: Page, patch: FakeWorldPatch): Promise<void> {
  await open(page, '/member/login', patch);
  await main(page)
    .getByLabel(/^이메일/)
    .fill(MEMBER.email);
  await main(page)
    .getByLabel(/^비밀번호 \(/)
    .fill(MEMBER.password);
  await main(page).getByRole('button', { name: '로그인', exact: true }).click();
}

/** 2단계 로그인을 사용하는 회원으로 비밀번호까지 확인하고 코드 단계에 선다 */
async function login(page: Page): Promise<void> {
  await enterPassword(page, { memberTwoStep: true });
  await expect(codeHeading(page)).toBeFocused();
}

test('비밀번호 뒤에 이메일의 인증 코드를 키보드로 입력하면 로그인된다', async ({ page }) => {
  await login(page);
  await expect(h1(page, LOGIN_TITLE)).toBeVisible();
  // 이메일 주소는 일부를 가려 보인다: 비밀번호만 아는 사람에게 주소를 알리지 않는다
  await expect(main(page)).not.toContainText(MEMBER.email);

  await tabTo(page, codeField(page));
  await page.keyboard.type('000000');
  await page.keyboard.press('Enter');
  await expect(codeField(page)).toHaveAttribute('aria-invalid', 'true');
  await expect(codeField(page)).toBeFocused();

  const { code } = await mails(page);
  await codeField(page).fill(code);
  await page.keyboard.press('Enter');
  await expect(h1(page, '내 정보')).toBeVisible();
});

test('새로 고쳐도 이어지고 메일을 다시 보내지 않으며, 처음부터 다시 로그인할 수 있다', async ({
  page,
}) => {
  await login(page);
  const before = await mails(page);
  await page.reload();
  await expect(codeHeading(page)).toBeVisible();
  expect((await mails(page)).count).toBe(before.count);

  await main(page).getByRole('button', { name: '처음부터 다시 로그인' }).click();
  await expect(h1(page, '로그인')).toBeVisible();
  await expect(main(page).getByLabel(/^비밀번호 \(/)).toHaveValue('');
  await page.reload();
  await expect(h1(page, '로그인')).toBeVisible();
});

test('내 정보에서 비밀번호와 인증 코드를 확인해 켜고 끈다', async ({ page }) => {
  await enterPassword(page, {});
  await expect(h1(page, '내 정보')).toBeVisible();
  await openMeTab(page, '로그인과 보안');
  for (const [button, state] of [
    ['2단계 로그인 활성화', '상태: 사용 중'],
    ['2단계 로그인 비활성화', '상태: 사용 안 함'],
  ] as const) {
    await section(page).getByRole('button', { name: button }).click();
    await section(page)
      .getByLabel(/^현재 비밀번호/)
      .fill(MEMBER.password);
    await section(page).getByRole('button', { name: '인증 코드 받기' }).click();
    await expect(section(page).getByLabel(/^인증 코드/)).toBeVisible();
    const { code } = await mails(page);
    await section(page)
      .getByLabel(/^인증 코드/)
      .fill(code);
    await section(page).getByRole('button', { name: button }).click();
    await expect(section(page)).toContainText(state);
  }
});

test('켠 회원은 지금 이메일의 코드를 확인한 뒤에 새 주소로 이메일을 변경한다', async ({ page }) => {
  await login(page);
  await codeField(page).fill((await mails(page)).code);
  await main(page).getByRole('button', { name: '확인하고 로그인' }).click();
  await expect(h1(page, '내 정보')).toBeVisible();
  await openMeTab(page, '로그인과 보안');
  const email = main(page).getByRole('region', { name: '이메일 변경' });
  await expect(email).toContainText('운영자가 회원 본인인지 확인하고 2단계 로그인을 비활성화하면');
  await email.getByRole('button', { name: '새 이메일 주소로 변경' }).click();
  await email.getByLabel(/^새 이메일/).fill('moved@example.com');
  await email.getByLabel(/^현재 비밀번호/).fill(MEMBER.password);
  await email.getByRole('button', { name: '인증 코드 받기' }).click();
  await expect(email.getByRole('heading', { name: '지금 이메일의 인증 코드 입력' })).toBeFocused();
  await expectNoViolations(page);
  await email.getByLabel(/^인증 코드/).fill((await mails(page)).code);
  await email.getByRole('button', { name: '확인하고 새 이메일로 코드 받기' }).click();
  await expect(email.getByRole('heading', { name: '새 이메일의 인증 코드 입력' })).toBeFocused();
  await expect(email).toContainText('moved@example.com');
});

test('켠 회원은 지금 이메일의 코드를 확인해야 탈퇴되고, 코드 단계를 취소하면 탈퇴하지 않는다', async ({
  page,
}) => {
  await login(page);
  await codeField(page).fill((await mails(page)).code);
  await main(page).getByRole('button', { name: '확인하고 로그인' }).click();
  await expect(h1(page, '내 정보')).toBeVisible();
  await openMeTab(page, '회원 탈퇴');
  const leave = main(page).getByRole('region', { name: '회원 탈퇴' });
  const requestCode = async () => {
    await leave.getByRole('radio', { name: '모두 삭제합니다' }).check();
    await leave.getByLabel(/^현재 비밀번호/).fill(MEMBER.password);
    await leave.getByRole('button', { name: '인증 코드 받기' }).click();
    const dialog = page.getByRole('alertdialog', { name: '정말 탈퇴할까요?' });
    await expectNoViolations(page);
    await dialog.getByRole('button', { name: '인증 코드 받기' }).click();
    await expect(
      leave.getByRole('heading', { name: '인증 코드를 입력하면 탈퇴됩니다' }),
    ).toBeFocused();
  };
  await requestCode();
  await expectNoViolations(page);
  await leave.getByRole('button', { name: '취소' }).click();
  await expect(leave.getByRole('heading', { name: '회원 탈퇴' })).toBeFocused();

  await requestCode();
  await leave.getByLabel(/^인증 코드/).fill((await mails(page)).code);
  await leave.getByRole('button', { name: '탈퇴하기' }).click();
  // 결과는 옮겨 간 홈 화면의 알림에 보인다
  await expect(page.locator('[data-kasl-navigation-notice]')).toContainText(
    '탈퇴 처리가 끝났습니다.',
  );
});

for (const theme of ['light', 'dark'] as const) {
  test(`두 번째 확인과 내 정보의 구역은 자동 검사를 통과한다 (${theme})`, async ({ page }) => {
    await chooseTheme(page, theme);
    await login(page);
    await expectNoViolations(page);
    await codeField(page).fill((await mails(page)).code);
    await main(page).getByRole('button', { name: '확인하고 로그인' }).click();
    await expect(h1(page, '내 정보')).toBeVisible();
    await openMeTab(page, '로그인과 보안');
    await section(page).getByRole('button', { name: '2단계 로그인 비활성화' }).click();
    await expect(section(page).getByLabel(/^현재 비밀번호/)).toBeVisible();
    await expectNoViolations(page);
  });
}

test('좁은 화면에서도 가로로 넘치지 않고 누를 곳이 작지 않다', async ({ page }) => {
  await page.setViewportSize({ width: 320, height: 640 });
  await login(page);
  await expectNoHorizontalScroll(page);
  expect(await smallTargets(page)).toEqual([]);
});

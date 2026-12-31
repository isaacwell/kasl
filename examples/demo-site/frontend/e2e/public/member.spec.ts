import { type Locator, type Page, expect, test } from '@playwright/test';
import {
  type Theme,
  chooseTheme,
  expectNoHorizontalScroll,
  expectNoViolations,
  h1,
  lastMailCode,
  lastMailText,
  liveRegion,
  main,
  open,
  openForAxe,
  openMeTab,
  present,
  smallTargets,
  tabTo,
  watch,
  world,
} from './helpers.ts';
import { chooseOption } from '../select-helpers.ts';

/*
 * 회원 화면 (선택 모듈 `kasl-member`): 가입(이메일 → 인증 코드 → 정보), 로그인, 비밀번호 재설정,
 * 초대 가입, 내 정보(이메일 변경의 인증 코드), 세션 만료 예고. 가짜 서버(`fake-member.ts`)는 메일을 보내지 않고 쌓아 둔다.
 * 견본 회원은 `member@example.com`이다.
 */

const SAMPLE = { email: 'member@example.com', password: 'Correct-Horse-Battery-1' };
const NEW_PASSWORD = 'Another-Good-Password-2';

const result = (page: Page) => page.locator('[data-kasl-member-result]');
/** 일을 마치고 옮겨 간 화면의 결과 안내(머리글 아래) */
const movedNotice = (page: Page) => page.locator('[data-kasl-navigation-notice]');
const memberLink = (page: Page) => page.locator('[data-site-member-link]');
const section = (page: Page, name: string) => main(page).getByRole('region', { name });
const field = (scope: Page | Locator, name: RegExp) => scope.getByLabel(name);

/** 가짜 서버가 마지막으로 보낸 메일에서 링크의 주소(경로와 `#토큰`)를 꺼낸다 */
async function lastMailLink(page: Page, to: string): Promise<string> {
  const link = /https?:\/\/[^/\s]+(\/member\/[a-z-]+#\S+)/.exec(await lastMailText(page, to));
  expect(link, '메일의 링크').not.toBeNull();
  return link?.[1] ?? '';
}

/** 가입의 첫 단계(나이 확인)에서 만 14세 이상을 고르고 이메일 단계로 간다 */
async function chooseAdult(page: Page): Promise<void> {
  await main(page).getByRole('radio', { name: '만 14세 이상입니다' }).check();
  await main(page).getByRole('button', { name: '다음' }).click();
  await expect(main(page).getByRole('heading', { name: '이메일' })).toBeFocused();
}

/** 가입의 앞 단계(만 14세 이상 → 이메일 → 코드)를 마치고 정보 입력 단계에 선다 */
async function verifySignupEmail(page: Page, email: string): Promise<void> {
  await chooseAdult(page);
  await field(main(page), /^이메일/).fill(email);
  await main(page).getByRole('button', { name: '인증 코드 받기' }).click();
  await expect(main(page).getByRole('heading', { name: '인증 코드 입력' })).toBeFocused();
  await field(main(page), /^인증 코드/).fill(await lastMailCode(page, email));
  await main(page).getByRole('button', { name: '확인' }).click();
  await expect(main(page).getByRole('heading', { name: '가입 정보 입력' })).toBeFocused();
}

/** 보호자가 가입에 동의할 때 따로 체크하는 확인 문구: 아동의 가입 계약(이용약관)과 개인정보 처리 */
const GUARDIAN_STATEMENTS = [
  '아동의 법정대리인으로서 아동이 이용약관에 따라 회원으로 가입해 이용하는 것에 동의합니다',
  '아동의 법정대리인으로서 아동의 개인정보 처리에 동의합니다',
];

/** 가입 정보 단계의 이용약관 동의(필수) */
const termsAgreement = (page: Page) =>
  main(page).getByRole('checkbox', { name: /^이용약관\(버전 \d+, .+ 시행\)에 동의합니다/ });

/** 화면을 옮겨 왔으면 제목으로 초점이 간 뒤에 부른다. 그 전에 입력하면 글자가 칸이 아니라 제목으로 간다 */
async function login(page: Page, email = SAMPLE.email, password = SAMPLE.password) {
  await field(main(page), /^이메일/).fill(email);
  await field(main(page), /^비밀번호 \(/).fill(password);
  await main(page).getByRole('button', { name: '로그인', exact: true }).click();
}

async function openLoggedIn(page: Page, patch: Parameters<typeof world>[1] = {}): Promise<void> {
  await open(page, '/member/login', patch);
  await login(page);
  await expect(h1(page, '내 정보')).toBeFocused();
}

test.describe('가입에서 탈퇴까지', () => {
  test('가입: 나이 → 이메일 → 메일의 코드 → 정보 → 로그인 → 내 정보 → 탈퇴', async ({ page }) => {
    const problems = watch(page);
    await open(page, '/member/signup');
    await expect(h1(page, '회원 가입')).toBeVisible();
    await expect(page).toHaveTitle(/^회원 가입/);

    // 키보드만으로 채운다. 1단계: 나이는 처음에 아무것도 고르지 않은 상태이고 두 선택지가 같은 무게다
    await expect(main(page)).toContainText('4단계 가운데 1단계');
    const age = main(page).getByRole('radiogroup', { name: /나이 확인/ });
    await expect(age.getByRole('radio', { checked: true })).toHaveCount(0);
    await tabTo(page, age.getByRole('radio', { name: '만 14세 이상입니다' }));
    await page.keyboard.press('Space');
    await tabTo(page, main(page).getByRole('button', { name: '다음' }));
    await page.keyboard.press('Enter');

    // 2단계: 이메일
    await expect(main(page).getByRole('heading', { name: '이메일' })).toBeFocused();
    await tabTo(page, field(main(page), /^이메일/));
    await page.keyboard.type('new@example.com');
    await tabTo(page, main(page).getByRole('button', { name: '인증 코드 받기' }));
    await page.keyboard.press('Enter');

    // 3단계: 단계의 제목으로 초점이 가고, 코드 칸은 one-time-code 자동 완성과 숫자 자판을 쓴다
    await expect(main(page).getByRole('heading', { name: '인증 코드 입력' })).toBeFocused();
    const code = field(main(page), /^인증 코드/);
    await expect(code).toHaveAttribute('autocomplete', 'one-time-code');
    await expect(code).toHaveAttribute('inputmode', 'numeric');
    await expect(main(page)).toContainText('new@example.com 주소로 인증 코드를 보냈습니다');
    // 가입 여부를 화면에 드러내지 않으므로, 이미 가입된 주소면 무엇이 가는지 늘 알린다
    await expect(main(page)).toContainText(
      '이미 가입된 주소라면 인증 코드 대신 로그인 안내 이메일이 전송됩니다. 메일함을 확인해 주세요.',
    );
    await tabTo(page, code);
    // 틀린 코드는 칸 옆에서 남은 입력 수와 함께 알린다
    const right = await lastMailCode(page, 'new@example.com');
    await page.keyboard.type(right === '000000' ? '111111' : '000000');
    await page.keyboard.press('Enter');
    await expect(code).toHaveAccessibleDescription(
      /인증 코드가 맞지 않습니다. 4번 더 입력할 수 있습니다/,
    );
    // 붙여넣기처럼 공백이 섞여도 숫자만 남긴다
    await code.fill(`${right.slice(0, 3)} ${right.slice(3)}`);
    await expect(code).toHaveValue(right);
    await page.keyboard.press('Enter');

    // 4단계: 확인한 주소로 정보를 받는다. 나이는 첫 단계에서 물었다
    await expect(main(page).getByRole('heading', { name: '가입 정보 입력' })).toBeFocused();
    await expect(main(page)).toContainText('인증한 이메일: new@example.com');
    await tabTo(page, field(main(page), /^닉네임/));
    await page.keyboard.type('새회원');
    // 닉네임 다음 Tab은 비밀번호 레이블 옆의 (?) 버튼, 그다음이 비밀번호 칸이다
    await page.keyboard.press('Tab');
    await expect(
      main(page).getByRole('button', { name: '비밀번호 도움말', exact: true }),
    ).toBeFocused();
    await page.keyboard.press('Tab');
    await expect(field(main(page), /^비밀번호 \(/)).toBeFocused();
    await page.keyboard.type(NEW_PASSWORD);
    // 새 비밀번호는 확인 칸에 한 번 더 적는다. 사이의 [비밀번호 보기]를 지나간다
    await tabTo(page, field(main(page), /^비밀번호 확인/));
    await page.keyboard.type(NEW_PASSWORD);
    await expect(main(page).getByRole('radiogroup', { name: /나이 확인/ })).toHaveCount(0);
    // 이용약관은 새 창으로 열리는 링크 뒤의 필수 체크박스로 동의한다. 미리 체크돼 있지 않다
    await tabTo(page, main(page).getByRole('link', { name: /^이용약관 보기/ }));
    await page.keyboard.press('Tab');
    await expect(termsAgreement(page)).toBeFocused();
    await expect(termsAgreement(page)).not.toBeChecked();
    await page.keyboard.press('Space');
    await tabTo(page, main(page).getByRole('button', { name: '가입하기' }));
    await page.keyboard.press('Enter');

    // 폼이 사라진 자리의 결과 안내로 초점이 간다
    await expect(result(page)).toBeFocused();
    await expect(result(page)).toContainText('가입했습니다. 이제 로그인할 수 있습니다.');

    await main(page).getByRole('link', { name: '로그인' }).click();
    await expect(h1(page, '로그인')).toBeFocused();
    await expect(memberLink(page)).toHaveText('로그인');
    await login(page, 'new@example.com', NEW_PASSWORD);
    await expect(h1(page, '내 정보')).toBeFocused();
    await expect(main(page)).toContainText('새회원 님의 회원 정보입니다.');
    await expect(memberLink(page)).toHaveText('내 정보');

    // 탈퇴: 글의 처리에는 기본값이 없다. 고르지 않으면 보내지 않고 알린다
    await openMeTab(page, '회원 탈퇴');
    const withdraw = section(page, '회원 탈퇴');
    await expect(withdraw.getByRole('radio', { checked: true })).toHaveCount(0);
    await withdraw.getByRole('button', { name: '탈퇴하기' }).click();
    await expect(
      withdraw.getByText('내가 작성한 글과 댓글을 남길지 삭제할지 선택해 주세요.'),
    ).toBeVisible();
    await expect(withdraw.getByRole('radio', { name: /남깁니다/ })).toBeFocused();
    await expect(page.locator('[data-kasl-live]')).toContainText('오류가 2개 있습니다');
    await withdraw.getByRole('radio', { name: '모두 삭제합니다' }).check();
    await field(withdraw, /^현재 비밀번호/).fill(NEW_PASSWORD);
    await withdraw.getByRole('button', { name: '탈퇴하기' }).click();
    // 되돌릴 수 없으므로 고른 것을 다시 보이고 확인받는다(WCAG 3.3.4). 처음 초점은 [취소]라 Enter로는 탈퇴하지 않는다
    const confirm = page.getByRole('alertdialog', { name: '정말 탈퇴할까요?' });
    await expect(confirm).toContainText('되돌릴 수 없습니다');
    await expect(confirm).toContainText('내가 작성한 글과 댓글도 모두 삭제합니다.');
    await expect(confirm.getByRole('button', { name: '취소' })).toBeFocused();
    // [취소]가 앞이고 [탈퇴하기]는 반대쪽 끝에 떨어져 있다(관리자 확인 대화상자와 같다)
    const cancelBox = await confirm.getByRole('button', { name: '취소' }).boundingBox();
    const dangerBox = await confirm.getByRole('button', { name: '탈퇴하기' }).boundingBox();
    expect(cancelBox).not.toBeNull();
    expect(dangerBox).not.toBeNull();
    expect((dangerBox?.x ?? 0) - ((cancelBox?.x ?? 0) + (cancelBox?.width ?? 0))).toBeGreaterThan(
      32,
    );
    await page.keyboard.press('Enter');
    await expect(confirm).toBeHidden();
    await expect(withdraw.getByRole('button', { name: '탈퇴하기' })).toBeFocused();
    await expect(h1(page, '내 정보')).toBeVisible();
    // 비밀번호가 틀리면 확인 창이 닫히고 그 칸에 까닭이 보이며 초점이 간다
    const password = field(withdraw, /^현재 비밀번호/);
    await password.fill('Wrong-Password-Lantern-4');
    await withdraw.getByRole('button', { name: '탈퇴하기' }).click();
    await confirm.getByRole('button', { name: '탈퇴하기' }).click();
    await expect(confirm).toBeHidden();
    await expect(password).toHaveAccessibleDescription(/현재 비밀번호가 맞지 않습니다/);
    await expect(password).toBeFocused();
    await password.fill(NEW_PASSWORD);
    await withdraw.getByRole('button', { name: '탈퇴하기' }).click();
    await confirm.getByRole('button', { name: '탈퇴하기' }).click();

    await expect(page).toHaveURL(/\/$/);
    // 결과는 낭독기에만이 아니라 옮겨 간 홈 화면에도 보인다
    await expect(movedNotice(page)).toBeVisible();
    await expect(movedNotice(page)).toContainText('탈퇴 처리가 끝났습니다.');
    await expect(memberLink(page)).toHaveText('로그인');
    // 탈퇴한 계정으로는 로그인할 수 없다(사유를 가르지 않는 문구)
    await memberLink(page).click();
    await expect(h1(page, '로그인')).toBeFocused();
    await login(page, 'new@example.com', NEW_PASSWORD);
    await expect(
      main(page).getByRole('alert').filter({ hasText: '로그인하지 못했습니다' }),
    ).toBeVisible();
    // 일부러 틀린 코드의 400과 실패한 로그인의 401 말고는 콘솔 오류가 없다(hydration 오류, CSP 위반 포함)
    expect(
      problems.errors.filter((error) => !error.includes('401') && !error.includes('400')),
    ).toEqual([]);
  });

  test('만 14세 미만을 받지 않는 사이트는 첫 단계에서 알리고 아동의 정보를 묻지 않는다', async ({
    page,
  }) => {
    const problems = watch(page);
    await open(page, '/member/signup');
    await main(page).getByRole('radio', { name: '만 14세 미만입니다' }).check();
    await main(page).getByRole('button', { name: '다음' }).click();

    await expect(main(page).getByText('만 14세 미만은 가입할 수 없습니다.')).toBeVisible();
    await expect(field(main(page), /^이메일/)).toHaveCount(0);
    // 이메일 코드 요청도 가입 요청도 보내지 않는다(받을 설정만 읽었다)
    expect(
      problems.apiCalls.filter(
        (url) => url.includes('/api/member/auth/signup') && !url.endsWith('/signup-options'),
      ),
    ).toEqual([]);
  });

  test('법정대리인 동의를 켰어도 서버에 본인인증 업체가 없으면 만 14세 미만 가입을 받지 않는다고 한 번만 알린다', async ({
    page,
  }) => {
    const problems = watch(page);
    // 운영 환경의 데모처럼 서버에 업체 연동이 없다(테스트용 업체 연동은 개발 환경에만 있다)
    await open(page, '/member/signup', { memberUnder14: 'GUARDIAN_CONSENT' });
    await main(page).getByRole('radio', { name: '만 14세 미만입니다' }).check();
    await expect(main(page).locator('[data-kasl-member-under14]')).toContainText(
      '이 사이트는 만 14세 미만의 가입을 받지 않습니다.',
    );
    await main(page).getByRole('button', { name: '다음' }).click();
    await expect(
      main(page).getByText('이 사이트는 만 14세 미만의 가입을 받지 않습니다.'),
    ).toHaveCount(1);
    await expect(field(main(page), /^이메일/)).toHaveCount(0);
    expect(problems.apiCalls).not.toContain('/api/member/auth/guardian/start');
    expect(problems.apiCalls.filter((url) => url.endsWith('/api/member/auth/signup'))).toEqual([]);
  });

  test('서버에 업체가 있으면 데모의 인증 창 함수(verifyIdentity)로 보호자 동의 단계를 보이고, 동의 전에는 이메일을 묻지 않는다', async ({
    page,
  }) => {
    await open(page, '/member/signup', { memberUnder14: 'GUARDIAN_CONSENT', memberIdentity: true });
    await main(page).getByRole('radio', { name: '만 14세 미만입니다' }).check();
    await main(page).getByRole('button', { name: '다음' }).click();
    const [contract, privacy] = GUARDIAN_STATEMENTS.map((name) =>
      main(page).getByRole('checkbox', { name }),
    ) as [Locator, Locator];
    await expect(contract).not.toBeChecked();
    await expect(privacy).not.toBeChecked();
    const verify = main(page).getByRole('button', { name: /휴대폰 본인인증으로 동의하기$/ });
    await expect(verify).toBeVisible();
    await expect(field(main(page), /^이메일/)).toHaveCount(0);

    // 하나만 체크하면 인증 창을 열지 않고 빠진 칸으로 간다
    await contract.focus();
    await page.keyboard.press('Space');
    await tabTo(page, verify);
    await page.keyboard.press('Enter');
    await expect(privacy).toBeFocused();
    await expect(privacy).toHaveAccessibleDescription('보호자께서 확인 문구에 직접 체크해 주세요.');
    await expect(contract).not.toHaveAttribute('aria-invalid', 'true');
    await expect(page.getByRole('dialog')).toHaveCount(0);
    await expectNoViolations(page);
    await page.setViewportSize({ width: 320, height: 900 });
    await expectNoHorizontalScroll(page);
  });

  test('보호자가 인증 창을 취소하면 실패가 아니라 취소했다고 알리고, 초점은 인증 버튼으로 돌아온다', async ({
    page,
  }) => {
    await open(page, '/member/signup', { memberUnder14: 'GUARDIAN_CONSENT', memberIdentity: true });
    await main(page).getByRole('radio', { name: '만 14세 미만입니다' }).check();
    await main(page).getByRole('button', { name: '다음' }).click();
    for (const name of GUARDIAN_STATEMENTS) {
      await main(page).getByRole('checkbox', { name }).check();
    }
    const verify = main(page).getByRole('button', { name: /휴대폰 본인인증으로 동의하기$/ });
    await verify.click();

    await page
      .getByRole('dialog', { name: /휴대폰 본인인증$/ })
      .getByRole('button', { name: '인증 취소' })
      .click();

    await expect(
      main(page).getByRole('status').filter({ hasText: '본인인증을 취소했습니다.' }),
    ).toBeVisible();
    // 실패를 알리는 자리는 늘 있고 비어 있다
    await expect(main(page).getByRole('alert')).toHaveText('');
    await expect(verify).toBeFocused();

    // 업체 이름이 든 긴 버튼도 좁은 화면을 넘지 않는다
    await page.setViewportSize({ width: 320, height: 900 });
    await expectNoHorizontalScroll(page);
  });

  test('만 14세 미만 확인됨: 로그인하면 이용이 멈췄다고 알리고, 보호자 동의를 받을 수 없는 사이트면 삭제 기한을 알린다', async ({
    page,
  }) => {
    await open(page, '/member/login', { memberStatus: 'GUARDIAN_REQUIRED' });
    await login(page);
    const alert = main(page).getByRole('alert').filter({ hasText: '만 14세 미만으로 확인되어' });
    await expect(alert).toBeVisible();
    await expect(alert).toContainText('만 14세 미만 회원을 받지 않아');
    await expect(main(page).locator('[data-kasl-member-guardian-restore]')).toHaveCount(0);
    await expect(memberLink(page)).toHaveText('로그인');
  });

  test('아동 가입 회원: 내 정보에 표시가 있고, "만 14세가 되었습니다"는 한 번 더 확인한 뒤 기록한다', async ({
    page,
  }) => {
    await openLoggedIn(page, { memberChild: true });
    const child = main(page).locator('[data-kasl-member-child]');
    await expect(child).toContainText('아동 가입:');
    await expect(section(page, '동의 관리')).toContainText(
      '만 14세가 되기 전에는 선택 항목에 동의할 때 보호자가 함께',
    );
    const turned = child.getByRole('button', { name: '만 14세가 되었습니다' });
    await turned.focus();
    await page.keyboard.press('Enter');
    const dialog = page.getByRole('alertdialog', { name: '만 14세가 되었나요?' });
    await expect(dialog.getByRole('button', { name: '취소' })).toBeFocused();
    await expect(dialog).toHaveAccessibleDescription(/변경하면 되돌릴 수 없고/);
    // Enter 두 번으로는 바뀌지 않는다
    await page.keyboard.press('Enter');
    await expect(dialog).toBeHidden();
    await expect(turned).toBeFocused();
    await page.keyboard.press('Enter');
    await dialog.getByRole('button', { name: '네, 만 14세가 되었습니다' }).click();
    await expect(child).toContainText('만 14세가 되었다고 알렸습니다');
    // 연 버튼이 사라졌으므로 그 자리의 안내 문단으로 초점이 간다
    await expect(child.getByText(/에 만 14세가 되었다고 알렸습니다/)).toBeFocused();
    await expect(section(page, '동의 관리')).not.toContainText('보호자가 함께');
  });

  test('가입을 받지 않는 사이트와 초대로만 받는 사이트는 폼 대신 안내를 보인다', async ({
    page,
  }) => {
    await open(page, '/member/signup', { memberSignupMode: 'CLOSED' });
    await expect(main(page).getByText('지금은 가입을 받지 않습니다.')).toBeVisible();
    await expect(main(page).getByRole('button', { name: '인증 코드 받기' })).toHaveCount(0);

    await open(page, '/member/signup', { memberSignupMode: 'INVITE' });
    await expect(main(page).getByText(/초대받은 사람만 가입할 수 있습니다/)).toBeVisible();
  });

  test('방문자의 가입을 받지 않는 사이트는 회원 가입 링크를 머리글과 로그인 화면에 보이지 않는다', async ({
    page,
    browser,
  }) => {
    const links = page.locator('a[href*="/member/signup"]');
    await open(page, '/member/login');
    await expect(links).toHaveCount(2);

    for (const memberSignupMode of ['CLOSED', 'INVITE'] as const) {
      const problems = watch(page);
      await open(page, '/member/login', { memberSignupMode });
      await expect(h1(page, '로그인')).toBeVisible();
      await expect(links).toHaveCount(0);
      await expect(main(page).getByText('처음 오셨나요?')).toHaveCount(0);
      await expect(
        page.getByRole('banner').getByRole('link', { name: '로그인', exact: true }),
      ).toBeVisible();
      // 화면에서 옮겨 간 다른 화면과 다른 언어에서도 없다
      await page
        .getByRole('navigation', { name: '언어' })
        .getByRole('link', { name: 'English' })
        .click();
      await expect(h1(page, 'Sign in')).toBeVisible();
      await expect(links).toHaveCount(0);
      expect(problems.errors).toEqual([]);
    }

    // 스크립트가 붙기 전의 첫 HTML(미리 만든 HTML)에는 링크가 있지만 보이지 않는다: 보였다가 사라지지 않는다
    const context = await browser.newContext({
      javaScriptEnabled: false,
      storageState: await page.context().storageState(),
    });
    const still = await context.newPage();
    await still.goto(new URL('/member/login', page.url()).href);
    await expect(still.locator('[data-kasl-signup-entry]')).toHaveCount(2);
    for (const entry of await still.locator('[data-kasl-signup-entry]').all()) {
      await expect(entry).toBeHidden();
    }
    await context.close();
  });

  test('민감정보 칸은 별도 동의가 있어야 보낼 수 있다', async ({ page }) => {
    await open(page, '/member/signup');
    await verifySignupEmail(page, 'sensitive@example.com');
    await field(main(page), /^닉네임/).fill('민감');
    await field(main(page), /^비밀번호 \(/).fill(NEW_PASSWORD);
    await field(main(page), /^비밀번호 확인/).fill(NEW_PASSWORD);
    await termsAgreement(page).check();
    await field(main(page), /^직분/).fill('총무');
    await main(page).getByRole('button', { name: '가입하기' }).click();

    const consent = main(page).getByRole('checkbox', { name: /민감정보\(직분\)의 수집·이용/ });
    await expect(consent).toBeFocused();
    await expect(consent).toHaveAccessibleDescription(/민감정보를 입력하려면 이 동의가 필요합니다/);
    await consent.check();
    await main(page).getByRole('button', { name: '가입하기' }).click();
    await expect(result(page)).toContainText('가입했습니다');
  });

  test('이용약관에 동의하지 않으면 보내지 않고 체크박스로 초점이 간다. 가입하는 사이 새 약관이 시행되면 바뀐 버전으로 다시 동의를 받는다', async ({
    page,
  }) => {
    const problems = watch(page);
    await open(page, '/member/signup', { terms: 'current' });
    await verifySignupEmail(page, 'terms@example.com');
    await field(main(page), /^닉네임/).fill('약관');
    await field(main(page), /^비밀번호 \(/).fill(NEW_PASSWORD);
    await field(main(page), /^비밀번호 확인/).fill(NEW_PASSWORD);
    const submit = main(page).getByRole('button', { name: '가입하기' });
    await submit.click();
    const agree = termsAgreement(page);
    await expect(agree).toBeFocused();
    await expect(agree).toHaveAccessibleDescription(/이용약관에 동의해야 가입할 수 있습니다/);
    expect(problems.apiCalls.filter((url) => url.endsWith('/api/member/auth/signup'))).toEqual([]);

    // 약관은 새 창으로 열려 적은 값이 남는다
    const [terms] = await Promise.all([
      page.waitForEvent('popup'),
      main(page)
        .getByRole('link', { name: /^이용약관 보기/ })
        .click(),
    ]);
    await expect(terms).toHaveURL(/\/terms$/);
    await terms.close();

    await agree.check();
    await expect(agree).toHaveAccessibleName(/버전 1/);
    await world(page, { terms: 'upcoming' });
    await submit.click();
    await expect(agree).toHaveAccessibleName(/버전 2/);
    await expect(agree).toBeFocused();
    await expect(agree).not.toBeChecked();
    await expect(agree).toHaveAccessibleDescription(/이용약관이 방금 변경되었습니다/);
    await expect(field(main(page), /^닉네임/)).toHaveValue('약관');
    await agree.check();
    await submit.click();
    await expect(result(page)).toContainText('가입했습니다');
  });

  test('로그인이 필요한 화면에서 가입하면 가입·로그인을 거쳐 그 화면으로 돌아온다', async ({
    page,
  }) => {
    await open(page, '/member/login?next=%2Fexample-posts');
    await expect(main(page)).toContainText('로그인하면 보던 화면으로 돌아갑니다');
    await main(page).getByRole('link', { name: '회원 가입' }).click();
    await expect(page).toHaveURL(/\/member\/signup\?next=%2Fexample-posts$/);
    await verifySignupEmail(page, 'return@example.com');
    await field(main(page), /^닉네임/).fill('돌아옴');
    await field(main(page), /^비밀번호 \(/).fill(NEW_PASSWORD);
    await field(main(page), /^비밀번호 확인/).fill(NEW_PASSWORD);
    await termsAgreement(page).check();
    await main(page).getByRole('button', { name: '가입하기' }).click();
    await expect(result(page)).toContainText('가입했습니다. 로그인하면 보던 화면으로 돌아갑니다.');
    await main(page).getByRole('link', { name: '로그인' }).click();
    await expect(page).toHaveURL(/\/member\/login\?next=%2Fexample-posts$/);
    await expect(h1(page, '로그인')).toBeFocused();
    await login(page, 'return@example.com', NEW_PASSWORD);
    await expect(page).toHaveURL(/\/example-posts$/);
  });
});

test.describe('비밀번호 칸', () => {
  test('붙여넣기를 막지 않고, 보기 전환이 되며, 규칙과 오류가 칸에 이어져 읽힌다', async ({
    page,
  }) => {
    await open(page, '/member/signup');
    await verifySignupEmail(page, 'paste@example.com');
    const password = field(main(page), /^비밀번호 \(/);
    await expect(password).toHaveAttribute('type', 'password');
    await expect(password).toHaveAttribute('autocomplete', 'new-password');
    await expect(password).toHaveAccessibleDescription(/15~128자.*붙여 넣을 수 있습니다/);

    // 붙여넣기 이벤트를 가로채지 않는다
    const allowed = await password.evaluate((input) =>
      input.dispatchEvent(new Event('paste', { bubbles: true, cancelable: true })),
    );
    expect(allowed).toBe(true);

    const toggle = main(page).getByRole('button', { name: '비밀번호 보기' });
    await expect(toggle).toHaveAttribute('aria-pressed', 'false');
    await password.fill('short');
    await toggle.click();
    await expect(toggle).toHaveAttribute('aria-pressed', 'true');
    await expect(password).toHaveAttribute('type', 'text');
    await expect(password).toHaveValue('short');

    await main(page).getByRole('button', { name: '가입하기' }).click();
    await expect(password).toHaveAttribute('aria-invalid', 'true');
    await expect(password).toHaveAccessibleDescription(
      /비밀번호는 15자 이상이어야 합니다\. 현재 5자입니다\..*15~128자/,
    );
    // 오류가 나도 입력한 값은 그대로다
    await expect(password).toHaveValue('short');

    // 한글을 받지 않는 이유는 레이블 옆 (?) 버튼 바로 아래에 펼친다. 관련 법령 버튼은 공개 화면에 없다
    const more = main(page).getByRole('button', { name: '비밀번호 도움말', exact: true });
    await expect(more).toHaveAttribute('aria-expanded', 'false');
    const panel = page.locator(`[id="${(await more.getAttribute('aria-controls')) ?? ''}"]`);
    await expect(panel).toBeHidden();
    await more.click();
    await expect(more).toHaveAttribute('aria-expanded', 'true');
    await expect(more).toBeFocused();
    await expect(panel).toBeVisible();
    await expect(panel).toContainText('입력기에 따라');
    // 펼친 글은 버튼 바로 아래, 비밀번호 칸보다 위에 있다
    const [button, opened, input] = await Promise.all(
      [more, panel, password].map((each) => each.boundingBox()),
    );
    expect(opened!.y).toBeGreaterThanOrEqual(button!.y + button!.height);
    expect(opened!.y - (button!.y + button!.height)).toBeLessThanOrEqual(12);
    expect(input!.y).toBeGreaterThanOrEqual(opened!.y + opened!.height);
    await expect(main(page).getByRole('button', { name: /관련 법령/ })).toHaveCount(0);
  });
});

test.describe('메일의 링크로 여는 화면', () => {
  test('비밀번호 재설정: 요청 → 링크 → 규칙을 어기면 같은 링크로 다시 → 새 비밀번호로 로그인', async ({
    page,
  }) => {
    await open(page, '/member/reset-password');
    // 메일 링크로 재설정하면 패스키가 모두 해제된다는 것을 미리 알린다. 소셜 로그인을 켜지 않은 사이트라 소셜 계정은 말하지 않는다
    await expect(main(page)).toContainText('이 계정에 등록한 패스키가 모두 해제됩니다');
    await expect(main(page)).not.toContainText('소셜 계정');
    await field(main(page), /^이메일/).fill(SAMPLE.email);
    await main(page).getByRole('button', { name: '재설정 이메일 받기' }).click();
    // 가입된 주소인지는 알려 주지 않는다
    await expect(result(page)).toContainText('가입된 주소라면 재설정 링크를 이메일로 보냈습니다');

    await page.goto(await lastMailLink(page, SAMPLE.email));
    await expect(h1(page, '비밀번호 재설정')).toBeVisible();
    await expect.poll(() => new URL(page.url()).hash).toBe('');
    await expect(page.locator('[data-kasl-member-reset-notice]')).toContainText('모두 해제됩니다');
    await expect(page.locator('[data-kasl-member-reset-until]')).toContainText(
      '까지 사용할 수 있습니다',
    );
    const password = field(main(page), /^새 비밀번호 \(/);
    // 서버만 아는 규칙(유출된 비밀번호)에 걸려도 같은 링크로 다시 보낼 수 있다
    await password.fill('Password123456789');
    await field(main(page), /^새 비밀번호 확인/).fill('Password123456789');
    await main(page).getByRole('button', { name: '비밀번호 변경' }).click();
    await expect(password).toHaveAccessibleDescription(/유출된 적이 있는 비밀번호입니다/);
    await expect(password).toBeFocused();
    await password.fill(NEW_PASSWORD);
    await field(main(page), /^새 비밀번호 확인/).fill(NEW_PASSWORD);
    await main(page).getByRole('button', { name: '비밀번호 변경' }).click();
    await expect(result(page)).toContainText('비밀번호를 변경했습니다');

    await main(page).getByRole('link', { name: '로그인' }).click();
    await expect(h1(page, '로그인')).toBeFocused();
    await login(page, SAMPLE.email, NEW_PASSWORD);
    await expect(h1(page, '내 정보')).toBeFocused();
  });

  test('메일 링크로 재설정하면 등록해 둔 패스키가 해제된다', async ({ page }) => {
    await openLoggedIn(page, { memberPasskey: 'c2VlZC1wYXNza2V5' });
    await openMeTab(page, '로그인과 보안');
    await expect(section(page, '패스키').getByRole('listitem')).toContainText('내 노트북');
    await main(page).getByRole('button', { name: '로그아웃', exact: true }).click();
    await expect(page).toHaveURL(/\/$/);

    await page.goto('/member/reset-password');
    await field(main(page), /^이메일/).fill(SAMPLE.email);
    await main(page).getByRole('button', { name: '재설정 이메일 받기' }).click();
    await expect(result(page)).toBeVisible();
    await page.goto(await lastMailLink(page, SAMPLE.email));
    await field(main(page), /^새 비밀번호 \(/).fill(NEW_PASSWORD);
    await field(main(page), /^새 비밀번호 확인/).fill(NEW_PASSWORD);
    await main(page).getByRole('button', { name: '비밀번호 변경' }).click();
    await expect(result(page)).toContainText('비밀번호를 변경했습니다');

    await main(page).getByRole('link', { name: '로그인' }).click();
    await expect(h1(page, '로그인')).toBeFocused();
    await login(page, SAMPLE.email, NEW_PASSWORD);
    await expect(h1(page, '내 정보')).toBeFocused();
    await openMeTab(page, '로그인과 보안');
    await expect(section(page, '패스키')).toContainText('등록한 패스키가 없습니다.');
  });

  test('쓸 수 없는 링크: 서버가 모르는 토큰이면 알리고, 라우트가 없는 주소는 404다', async ({
    page,
  }) => {
    const gone = await page.goto('/member/verify-email#old-token');
    expect(gone?.status()).toBe(404);

    await page.goto('/member/invite#no-such-token');
    await expect(main(page).getByRole('alert')).toContainText('사용할 수 없는 링크입니다');

    // 재설정 링크는 열 때 먼저 확인한다: 새 비밀번호를 적기 전에 알리고 다시 받는 길을 보인다
    await page.goto('/member/reset-password#no-such-token');
    await expect(main(page).getByRole('alert')).toContainText(
      '기한이 지났거나 이미 사용한 링크입니다',
    );
    await expect(field(main(page), /^새 비밀번호 \(/)).toHaveCount(0);
    await expect(main(page).getByRole('link', { name: '재설정 이메일 다시 받기' })).toBeVisible();
  });

  test('통지 메일의 받지 않기 링크: 열기만 해서는 바뀌지 않고, 버튼을 눌러야 거부되며 다시 받을 수도 있다', async ({
    page,
  }) => {
    await open(page, '/member/login', { memberUsageNotice: true });
    await page.goto('/member/usage-notice#fake-usage-1');
    await expect(h1(page, '개인정보 이용·제공 내역 통지 받기 설정')).toBeVisible();
    await expect(main(page)).toContainText('지금 이 이메일 주소로 통지를 받고 있습니다.');
    // 링크가 누구의 것인지는 보이지 않는다
    await expect(main(page)).not.toContainText(SAMPLE.email);
    // 토큰은 주소에서 지워진다
    expect(new URL(page.url()).hash).toBe('');

    await main(page).getByRole('button', { name: '받지 않기' }).click();
    await expect(main(page).getByRole('status')).toContainText(
      '앞으로 개인정보 이용·제공 내역 통지를 보내지 않습니다.',
    );
    await expect(main(page)).toContainText('지금 이 이메일 주소로는 통지를 받지 않습니다.');
    await main(page).getByRole('button', { name: '다시 받기' }).click();
    await expect(main(page)).toContainText('지금 이 이메일 주소로 통지를 받고 있습니다.');

    await page.goto('/member/usage-notice#forged-link');
    await expect(main(page).getByRole('alert')).toContainText('사용할 수 없는 링크입니다');
    await expect(main(page).getByRole('link', { name: '내 정보로 가기' })).toBeVisible();
    await expect(main(page).getByRole('button')).toHaveCount(0);
  });

  test('초대 가입: 초대받은 이메일을 보이고 가입하면 바로 로그인할 수 있다', async ({ page }) => {
    await open(page, '/member/login', {
      memberSignupMode: 'INVITE',
      memberInvite: 'invited@example.com',
    });
    const link = await lastMailLink(page, 'invited@example.com');
    await page.goto(link);
    await expect(h1(page, '초대 가입')).toBeVisible();
    await expect(main(page)).toContainText('초대받은 이메일: invited@example.com');
    // 새로 고치면 주소에서 지운 토큰이 없다: 쓸 수 없는 링크라고 하지 않고 링크를 다시 눌러 달라고 한다
    await page.reload();
    await expect(main(page).locator('[data-kasl-link-reopen]')).toContainText(
      '받은 이메일의 링크를 다시 눌러 주세요',
    );
    await expect(main(page)).not.toContainText('사용할 수 없는 링크');
    await page.goto(link);
    await expect(main(page)).toContainText('초대받은 이메일: invited@example.com');
    await field(main(page), /^닉네임/).fill('초대회원');
    await field(main(page), /^비밀번호 \(/).fill(NEW_PASSWORD);
    await field(main(page), /^비밀번호 확인/).fill(NEW_PASSWORD);
    await termsAgreement(page).check();
    await main(page).getByRole('radio', { name: '만 14세 이상입니다' }).check();
    await main(page).getByRole('button', { name: '가입하기' }).click();
    await expect(result(page)).toContainText('가입했습니다');

    await main(page).getByRole('link', { name: '로그인' }).click();
    await expect(h1(page, '로그인')).toBeFocused();
    await login(page, 'invited@example.com', NEW_PASSWORD);
    await expect(main(page)).toContainText('초대회원 님의 회원 정보입니다.');
  });
});

test.describe('로그인', () => {
  test('틀리면 사유를 가르지 않는 문구로 알리고, 정지된 계정은 그 까닭을 알린다', async ({
    page,
  }) => {
    await open(page, '/member/login');
    await login(page, SAMPLE.email, 'Wrong-Password-000');
    await expect(
      main(page).getByRole('alert').filter({ hasText: '로그인하지 못했습니다' }),
    ).toBeVisible();
    await login(page, 'nobody@example.com', 'Wrong-Password-000');
    await expect(
      main(page).getByRole('alert').filter({ hasText: '로그인하지 못했습니다' }),
    ).toBeVisible();

    await world(page, { memberStatus: 'SUSPENDED' });
    await login(page);
    await expect(main(page).getByText('이용이 정지된 계정입니다.')).toBeVisible();
  });

  test('빈 칸으로 보내면 첫 오류 칸으로 초점이 가고 오류 수를 알린다', async ({ page }) => {
    await open(page, '/member/login');
    await main(page).getByRole('button', { name: '로그인', exact: true }).click();
    const email = field(main(page), /^이메일/);
    await expect(email).toBeFocused();
    await expect(email).toHaveAccessibleDescription('이메일을 입력해 주세요.');
    await expect(page.locator('[data-kasl-live]')).toContainText('오류가 2개 있습니다');
  });

  test('로그인 유지의 안내는 사이트 설정의 기간을 쓴다', async ({ page }) => {
    await open(page, '/member/login');
    // 가짜 서버의 기간은 14일이다(기본 30일과 다르게 둔다)
    await expect(
      main(page).getByRole('checkbox', { name: '로그인 유지' }),
    ).toHaveAccessibleDescription(/최대 14일 동안/);
  });

  test('사이트가 로그인 유지를 끄면 로그인 화면에 선택이 없다', async ({ page }) => {
    await open(page, '/member/login', { memberKeepLogin: false });
    await expect(main(page).getByRole('button', { name: '로그인', exact: true })).toBeVisible();
    await expect(main(page).getByRole('checkbox', { name: '로그인 유지' })).toHaveCount(0);
  });
});

/** 내 정보의 탭 이름(화면에 보이는 순서) */
const ME_TABS = ['기본 정보와 동의', '문의와 기록', '로그인과 보안', '회원 탈퇴'] as const;

test.describe('내 정보', () => {
  test('탭: 화살표·Home·End로 옮기고 Enter로 열며, 다른 탭에 다녀와도 입력하던 내용이 남고 새로 고치거나 다른 화면에서 뒤로 와도 그 탭이다', async ({
    page,
  }) => {
    const problems = watch(page);
    await openLoggedIn(page);
    const tab = (name: string) => main(page).getByRole('tab', { name, exact: true });
    await expect(main(page).getByRole('tablist', { name: '내 정보' })).toBeVisible();
    const nickname = field(section(page, '기본 정보'), /^닉네임/);
    await nickname.fill('쓰던 이름');

    await tab('기본 정보와 동의').focus();
    await page.keyboard.press('End');
    await expect(tab('회원 탈퇴')).toBeFocused();
    await page.keyboard.press('Home');
    await expect(tab('기본 정보와 동의')).toBeFocused();
    await page.keyboard.press('ArrowRight');
    await page.keyboard.press('ArrowRight');
    await expect(tab('로그인과 보안')).toBeFocused();
    // 옮기기만 해서는 열리지 않는다
    await expect(tab('기본 정보와 동의')).toHaveAttribute('aria-selected', 'true');
    await page.keyboard.press('Enter');
    await expect(tab('로그인과 보안')).toHaveAttribute('aria-selected', 'true');
    await expect(section(page, '비밀번호 변경')).toBeVisible();
    await expect(section(page, '기본 정보')).toHaveCount(0);
    await expect(page).toHaveURL(/\/member\/me\?tab=security$/);
    // 초점은 탭에 남고 Tab은 그 탭의 내용으로 간다
    await expect(tab('로그인과 보안')).toBeFocused();
    await page.keyboard.press('Tab');
    await expect(main(page).getByRole('tabpanel', { name: '로그인과 보안' })).toBeFocused();

    await tab('기본 정보와 동의').click();
    await expect(nickname).toHaveValue('쓰던 이름');
    // 저장하지 않은 입력이 있으면 화면을 떠나기 전에 묻는다. 취소하면 그대로 남는다
    await page.getByRole('banner').getByRole('link').first().click();
    const leaving = page.getByRole('alertdialog');
    await expect(leaving).toContainText('이 화면에서 나가면 입력한 내용이 삭제됩니다');
    await leaving.getByRole('button', { name: '계속 작성' }).click();
    await expect(page).toHaveURL(/\/member\/me/);
    await expect(nickname).toHaveValue('쓰던 이름');
    await tab('로그인과 보안').click();

    await page.reload();
    await expect(tab('로그인과 보안')).toHaveAttribute('aria-selected', 'true');
    await expect(section(page, '비밀번호 변경')).toBeVisible();
    await page.goto('/');
    await page.goBack();
    await expect(tab('로그인과 보안')).toHaveAttribute('aria-selected', 'true');
    await expect(section(page, '비밀번호 변경')).toBeVisible();
    expect(problems.errors).toEqual([]);
  });

  test('로그인 유지 중인 기기를 보인다', async ({ page }) => {
    await openLoggedIn(page);
    await openMeTab(page, '로그인과 보안');
    await expect(main(page).getByRole('heading', { name: '로그인 유지 중인 기기' })).toBeVisible();
  });

  test('사이트가 로그인 유지를 끄면 기기 목록이 없다', async ({ page }) => {
    await openLoggedIn(page, { memberKeepLogin: false });
    await openMeTab(page, '로그인과 보안');
    await expect(main(page).getByRole('heading', { name: '비밀번호 변경' })).toBeVisible();
    await expect(main(page).getByRole('heading', { name: '로그인 유지 중인 기기' })).toHaveCount(0);
  });

  test('내 문의: 로그인해서 낸 문의를 펼치면 질문과 답변이 보이고 다시 누르면 접힌다', async ({
    page,
  }) => {
    await openLoggedIn(page);
    await openMeTab(page, '문의와 기록');
    const section = main(page).getByRole('region', { name: '내 문의' });
    await expect(section).toContainText('답변 완료');

    const toggle = section.getByRole('button', { name: '문의하기 문의와 답변 보기' });
    await expect(toggle).toHaveAttribute('aria-expanded', 'false');
    await tabTo(page, toggle);
    await page.keyboard.press('Enter');

    await expect(
      section.getByRole('button', { name: '문의하기 문의와 답변 접기' }),
    ).toHaveAttribute('aria-expanded', 'true');
    await expect(section.getByText('행사 안내 글의 신청 단추로 신청할 수 있습니다.')).toBeVisible();
    await expect(section.getByText('회원 행사의 신청 방법이 궁금합니다.')).toBeVisible();
    await page.keyboard.press('Enter');
    await expect(section.getByText('행사 안내 글의 신청 단추로 신청할 수 있습니다.')).toBeHidden();
  });

  test('제3자 제공 현황: 처음에는 알릴 기록이 없다고 보인다', async ({ page }) => {
    await openLoggedIn(page);
    await openMeTab(page, '문의와 기록');
    const info = section(page, '내 개인정보를 다른 곳에 제공하거나 추가로 이용한 기록');
    await expect(info).toContainText('알려 드릴 제공 기록이 없습니다.');
    await expect(info).toContainText('알려 드릴 추가 이용 기록이 없습니다.');
    await expect(info.locator('[data-kasl-member-access-notice]')).toHaveCount(0);
  });

  test('제3자 제공 현황: 본인에게 보이기로 고른 제공 기록과 열람 요구에 답변할 때 넣는 안내 문구를 보이고, 제목으로 건너가 읽는다', async ({
    page,
  }) => {
    await openLoggedIn(page, { memberAccessInfo: true });
    await openMeTab(page, '문의와 기록');
    const info = section(page, '내 개인정보를 다른 곳에 제공하거나 추가로 이용한 기록');

    const provisions = info.locator('[data-kasl-member-provisions]');
    await expect(provisions.getByRole('listitem')).toHaveCount(1);
    await expect(provisions.getByRole('listitem')).toContainText(
      '시험경찰서 수사과에 작성한 글 3건과 접속 기록 제공(목적: 범죄 수사, 영장에 따라)',
    );
    // 목적 외 이용은 제3자 제공과 나누어 "수집·이용의 목적" 자리에 보인다
    const uses = info.locator('[data-kasl-member-additional-uses]');
    await expect(uses.getByRole('listitem')).toHaveCount(1);
    await expect(uses.getByRole('listitem')).toContainText(
      '시험시 보건소가 행사 방문 기록을 감염병 역학조사에 이용(공중위생 등 공공의 안전을 위해)',
    );
    // 계속 제공하는 곳은 날짜별 기록 대신 제공한 기간으로 보인다
    const continuous = info.locator('[data-kasl-member-continuous]');
    await expect(continuous.getByRole('listitem')).toHaveCount(1);
    await expect(continuous.getByRole('listitem')).toContainText(
      /부터 지금까지: 시험시 자원봉사센터에 이름, 봉사 시간 제공\(목적: 자원봉사 활동 실적 관리, 수집한 목적의 범위에서 법에 따라\)/,
    );
    await expect(info.getByRole('heading', { name: '제3자 제공 현황' })).toBeVisible();
    await expect(
      info.getByRole('heading', { name: '처음 알린 목적 외로 추가 이용한 내역' }),
    ).toBeVisible();
    await expect(info.locator('[data-kasl-member-access-notice]')).toHaveText(
      '법령에 따라 수사기관 등에 제공한 사실을 알릴 수 없는 경우에는 이 기록에 나오지 않을 수 있습니다.',
    );
    // 제목이 있어 화면 읽기 프로그램의 제목 이동으로 닿는다(입력 칸이 없는 읽기 전용 구역이다)
    await expect(
      info.getByRole('heading', { name: '내 개인정보를 다른 곳에 제공하거나 추가로 이용한 기록' }),
    ).toBeVisible();
    await expect(info.getByRole('button')).toHaveCount(0);
  });

  test('로그인하지 않았으면 로그인으로 가는 안내를 보인다', async ({ page }) => {
    await open(page, '/member/me');
    await expect(main(page).getByText('내 정보를 보려면 로그인해 주세요.')).toBeVisible();
    await expect(main(page).getByRole('link', { name: '로그인' })).toBeVisible();
  });

  test('닉네임 수정, 동의 철회와 다시 동의, 민감정보 칸, 처리방침 재확인', async ({ page }) => {
    await openLoggedIn(page, { memberReconsent: true });

    // 처리방침이 바뀌었으면 다시 확인하게 한다
    const policy = page.locator('[data-kasl-member-policy]');
    await expect(policy).toContainText('개인정보 처리방침이 변경되었습니다');
    await policy.getByRole('button', { name: '변경된 개인정보 처리방침을 확인했습니다' }).click();
    await expect(policy).toHaveCount(0);
    await expect(liveRegion(page)).toContainText('개인정보 처리방침 확인을 기록했습니다.');

    const profile = section(page, '기본 정보');
    await expect(profile).toContainText(SAMPLE.email);
    await field(profile, /^닉네임/).fill('새이름');
    await profile.getByRole('button', { name: '닉네임 저장' }).click();
    await expect(main(page)).toContainText('새이름 님의 회원 정보입니다.');

    const consents = section(page, '동의 관리');
    // 제공받는 자 목록에서 만든 동의 항목은 다섯 사항을 함께 보인다 (개인정보 보호법 제17조 ②)
    const notice = consents.locator('[data-kasl-member-provision-notice]');
    await expect(notice).toContainText('데모손해보험(연락처: 고객지원팀 1588-0000)');
    await expect(notice).toContainText('보험 계약 종료 뒤 5년');
    await expect(notice).toContainText('동의를 거부할 권리와 불이익');
    // 민감정보 동의 항목이 있는 사이트라 철회하면 지워진다는 안내가 보인다
    await expect(consents).toContainText(
      '민감정보 동의를 철회하면 입력해 둔 민감정보가 바로 삭제됩니다.',
    );
    await consents.getByRole('button', { name: '관심 분야 수집·이용 동의 철회' }).click();
    await expect(consents.getByText('관심 분야 수집·이용: 동의하지 않음')).toBeVisible();
    await expect(liveRegion(page)).toContainText('동의를 철회했습니다');

    // 민감정보 칸은 동의한 뒤에만 보이고, 동의를 철회하면 적어 둔 값이 지워진다
    const extra = section(page, '추가 정보');
    await expect(field(extra, /^직분/)).toHaveCount(0);
    await consents
      .getByRole('button', { name: '민감정보(직분) 수집·이용 동의', exact: true })
      .click();
    await field(extra, /^직분/).fill('총무');
    await extra.getByRole('button', { name: '추가 정보 저장' }).click();
    await expect(liveRegion(page)).toContainText('저장했습니다.');
    // 민감정보 동의의 철회는 적어 둔 값을 지우므로 확인 단계를 거친다(WCAG 3.3.4). 취소하면 그대로다
    const withdrawSensitive = consents.getByRole('button', {
      name: '민감정보(직분) 수집·이용 동의 철회',
    });
    await withdrawSensitive.click();
    const confirm = page.getByRole('alertdialog', {
      name: '민감정보(직분) 수집·이용 동의를 철회할까요?',
    });
    await expect(confirm).toContainText('바로 삭제되고 복구할 수 없습니다');
    await confirm.getByRole('button', { name: '취소' }).click();
    await expect(withdrawSensitive).toBeFocused();
    await expect(field(extra, /^직분/)).toHaveValue('총무');
    await withdrawSensitive.click();
    await confirm.getByRole('button', { name: '민감정보(직분) 수집·이용 동의 철회' }).click();
    await expect(field(extra, /^직분/)).toHaveCount(0);
    await consents
      .getByRole('button', { name: '민감정보(직분) 수집·이용 동의', exact: true })
      .click();
    await expect(field(extra, /^직분/)).toHaveValue('');
  });

  test('추가 정보: 형식에 맞는 입력란으로 받고, 틀린 칸은 그 칸의 오류로 알리며, 저장한 값이 다시 보인다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openLoggedIn(page);
    const extra = section(page, '추가 정보');
    const term = field(extra, /^기수/);
    await term.fill('100');
    await extra.getByRole('button', { name: '추가 정보 저장' }).click();
    // 받는 범위는 입력하기 전부터 보이고, 틀리면 칸의 오류로 알리며 초점이 간다
    await expect(term).toBeFocused();
    await expect(term).toHaveAttribute('aria-invalid', 'true');
    await expect(term).toHaveAccessibleDescription(/99/);
    await expectNoHorizontalScroll(page);
    expect(await smallTargets(page)).toEqual([]);
    await expectNoViolations(page);

    await term.fill('12');
    await chooseOption(extra.getByRole('combobox', { name: /^활동 지역/ }), 'BUSAN');
    await field(extra, /^활동을 시작한 날/).fill('2020-03-01');
    await extra.getByRole('checkbox', { name: /^새 회원 안내/ }).check();
    await field(extra, /^소개/).fill('첫 줄\n둘째 줄');
    await extra.getByRole('button', { name: '추가 정보 저장' }).click();
    await expect(liveRegion(page)).toContainText('저장했습니다.');

    await page.reload();
    await expect(field(extra, /^기수/)).toHaveValue('12');
    await expect(extra.getByRole('combobox', { name: /^활동 지역/ })).toContainText('부산');
    await expect(field(extra, /^활동을 시작한 날/)).toHaveValue('2020-03-01');
    await expect(extra.getByRole('checkbox', { name: /^새 회원 안내/ })).toBeChecked();
    await expect(field(extra, /^소개/)).toHaveValue('첫 줄\n둘째 줄');
  });

  test('이메일 변경: 새 주소의 코드를 같은 화면에 넣어야 바뀌고 새 이메일로 다시 로그인한다', async ({
    page,
  }) => {
    await openLoggedIn(page);
    await openMeTab(page, '로그인과 보안');
    const email = section(page, '이메일 변경');
    // 폼은 버튼을 눌러야 펼친다(현재 비밀번호 칸을 늘 펼쳐 두지 않는다)
    await email.getByRole('button', { name: '새 이메일 주소로 변경' }).click();
    await field(email, /^새 이메일/).fill('changed@example.com');
    await field(email, /^현재 비밀번호/).fill('Wrong-Password-000');
    await email.getByRole('button', { name: '인증 코드 받기' }).click();
    await expect(field(email, /^현재 비밀번호/)).toHaveAccessibleDescription(
      '현재 비밀번호가 맞지 않습니다.',
    );
    await field(email, /^현재 비밀번호/).fill(SAMPLE.password);
    await email.getByRole('button', { name: '인증 코드 받기' }).click();
    await expect(email.getByRole('heading', { name: '새 이메일의 인증 코드 입력' })).toBeFocused();
    await expect(email).toContainText('changed@example.com 주소로 인증 코드를 보냈습니다');

    // 코드를 다시 받을 때도 지금 비밀번호를 다시 넣는다: 화면은 비밀번호를 들고 있지 않는다
    await email.getByRole('button', { name: '코드 다시 받기' }).click();
    const password = field(email, /^현재 비밀번호/);
    await expect(password).toBeFocused();
    await expect(password).toHaveValue('');
    await expect(password).toHaveAccessibleDescription(/현재 비밀번호를 다시 입력해 주세요/);
    await expect(field(email, /^새 이메일/)).toHaveValue('changed@example.com');
    await email.getByRole('button', { name: '코드 다시 받기' }).click();
    await expect(password).toBeFocused();
    await expect(password).toHaveAccessibleDescription(/현재 비밀번호를 입력해 주세요/);
    await password.fill(SAMPLE.password);
    await email.getByRole('button', { name: '코드 다시 받기' }).click();
    await expect(email.getByRole('heading', { name: '새 이메일의 인증 코드 입력' })).toBeFocused();
    await expect(page.locator('[data-kasl-live]')).toContainText(
      'changed@example.com 주소로 새 코드를 보냈습니다',
    );

    // [시간 연장]은 경고를 기다리지 않고 언제든 누를 수 있다. 같은 코드의 기한을 서버에서 늘린다
    await email.getByRole('button', { name: '시간 연장' }).click();
    await expect(page.locator('[data-kasl-live]')).toContainText('시간을 연장했습니다.');

    await field(email, /^인증 코드/).fill(await lastMailCode(page, 'changed@example.com'));
    await email.getByRole('button', { name: '이메일 변경' }).click();
    await expect(page.locator('[data-kasl-live]')).toContainText(
      '새 이메일로 다시 로그인해 주세요',
    );
    // 로그인 화면으로 옮기고 그 위에 다시 로그인하라는 안내를 보인다
    await expect(h1(page, '로그인')).toBeVisible();
    await expect(movedNotice(page)).toContainText('새 이메일로 다시 로그인해 주세요');
    await expect(memberLink(page)).toHaveText('로그인');
    await login(page, 'changed@example.com');
    await expect(section(page, '기본 정보')).toContainText('changed@example.com');
  });

  test('비밀번호 변경과 로그아웃', async ({ page }) => {
    await openLoggedIn(page);
    await openMeTab(page, '로그인과 보안');
    const password = section(page, '비밀번호 변경');
    await password.getByRole('button', { name: '새 비밀번호로 변경' }).click();
    await field(password, /^현재 비밀번호/).fill(SAMPLE.password);
    // 지금과 같은 비밀번호는 서버가 거부하고, 까닭이 새 비밀번호 칸에 보인다
    await field(password, /^새 비밀번호 \(/).fill(SAMPLE.password);
    await field(password, /^새 비밀번호 확인/).fill(SAMPLE.password);
    await password.getByRole('button', { name: '비밀번호 변경' }).click();
    await expect(field(password, /^새 비밀번호 \(/)).toHaveAccessibleDescription(
      /지금 사용하는 비밀번호와 같습니다/,
    );
    await field(password, /^새 비밀번호 \(/).fill(NEW_PASSWORD);
    await field(password, /^새 비밀번호 확인/).fill(NEW_PASSWORD);
    await password.getByRole('button', { name: '비밀번호 변경' }).click();
    // 결과는 맨 위가 아니라 누른 구역 안에 보인다
    await expect(password.locator('[data-kasl-member-status]')).toContainText(
      '비밀번호를 변경했습니다',
    );

    await main(page).getByRole('button', { name: '로그아웃', exact: true }).click();
    await expect(page).toHaveURL(/\/$/);
    await expect(movedNotice(page)).toContainText('로그아웃했습니다.');
    // 새로 고치면 지난 결과는 다시 보이지 않는다
    await page.reload();
    await expect(memberLink(page)).toHaveText('로그인');
    await expect(movedNotice(page)).toHaveCount(0);
    await memberLink(page).click();
    // 다른 화면으로 가면 앞 화면의 결과 안내는 사라진다
    await expect(movedNotice(page)).toHaveCount(0);
    await login(page, SAMPLE.email, NEW_PASSWORD);
    await expect(h1(page, '내 정보')).toBeFocused();
  });
});

test.describe('세션 만료 예고 (KWCAG 6.2.1)', () => {
  test('만료 1분 전에 경고 대화상자가 뜨고 [계속 이용] 한 번으로 연장된다', async ({ page }) => {
    await openLoggedIn(page);
    // 마지막 활동이 59분 30초 전인 상황에서 화면을 다시 연다
    await world(page, { memberIdleSeconds: 59 * 60 + 30 });
    await page.reload();

    const warning = page.getByRole('alertdialog', { name: '곧 로그아웃됩니다' });
    await expect(warning).toBeVisible();
    const keep = warning.getByRole('button', { name: '계속 이용' });
    await expect(keep).toBeFocused();
    // Esc로 닫히지 않는다(닫는 것이 연장인지 모호하다)
    await page.keyboard.press('Escape');
    await expect(warning).toBeVisible();
    await page.keyboard.press('Enter');
    await expect(warning).toBeHidden();
    await expect(liveRegion(page)).toContainText('로그인 시간을 연장했습니다.');
  });

  test('로그인하면 머리글에 자동 로그아웃까지 남은 분과 [연장]이 보인다. 알림 영역이 아니다', async ({
    page,
  }) => {
    await openLoggedIn(page);
    const countdown = page.locator('[data-site-member-countdown]');
    await expect(countdown).toContainText(/자동 로그아웃까지 (59|60)분/);
    expect(
      await countdown.evaluate((node) => node.closest('[aria-live], [role="status"]') === null),
    ).toBe(true);

    await countdown.getByRole('button', { name: '연장' }).click();
    await expect(liveRegion(page)).toContainText('로그인 시간을 연장했습니다.');
  });

  test('로그인하지 않은 방문자의 화면은 회원 API를 부르지 않는다', async ({ page }) => {
    const problems = watch(page);
    await open(page, '/about');
    await expect(memberLink(page)).toHaveText('로그인');
    expect(problems.apiCalls.filter((url) => url.startsWith('/api/member/'))).toEqual([]);
    expect(problems.errors).toEqual([]);
  });
});

test.describe('인증 코드의 입력 시간 (KWCAG 6.2.1)', () => {
  test('남은 시간과 연장 방법을 글로 보이고, 만료 1분 전 경고의 [시간 연장]이 같은 코드를 늘린다', async ({
    page,
  }) => {
    // 화면의 시계만 앞으로 돌린다(가짜 서버의 시계는 그대로라 서버의 기한은 지나지 않는다)
    await page.clock.install();
    const problems = watch(page);
    await open(page, '/member/signup');
    await chooseAdult(page);
    await field(main(page), /^이메일/).fill('extend@example.com');
    await main(page).getByRole('button', { name: '인증 코드 받기' }).click();
    await expect(main(page).getByRole('heading', { name: '인증 코드 입력' })).toBeFocused();
    const time = main(page).locator('[data-kasl-member-code-time]');
    await expect(time).toContainText('약 10분 남음');
    await expect(time).toContainText('남은 연장 10번');
    const code = await lastMailCode(page, 'extend@example.com');

    await page.clock.fastForward('09:01');
    const warning = page.getByRole('alertdialog', { name: '인증 코드 입력 시간이 곧 끝납니다' });
    await expect(warning).toBeVisible();
    await expect(warning.getByRole('button', { name: '시간 연장' })).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(warning).toBeHidden();
    await expect(liveRegion(page)).toContainText('시간을 연장했습니다.');
    await expect(time).toContainText('약 10분 남음');
    expect(problems.apiCalls).toContain('/api/member/auth/signup/code/extend');

    // 연장한 코드는 새로 받지 않고 그대로 넣는다
    await field(main(page), /^인증 코드/).fill(code);
    await main(page).getByRole('button', { name: '확인' }).click();
    await expect(main(page).getByRole('heading', { name: '가입 정보 입력' })).toBeFocused();
    expect(problems.errors).toEqual([]);
  });

  test('경고는 [닫기]나 Esc로 닫을 수 있고 닫아도 연장하지 않는다', async ({ page }) => {
    await page.clock.install();
    const problems = watch(page);
    await open(page, '/member/signup');
    await chooseAdult(page);
    await field(main(page), /^이메일/).fill('extend-close@example.com');
    await main(page).getByRole('button', { name: '인증 코드 받기' }).click();
    await expect(main(page).getByRole('heading', { name: '인증 코드 입력' })).toBeFocused();

    await page.clock.fastForward('09:01');
    const warning = page.getByRole('alertdialog', { name: '인증 코드 입력 시간이 곧 끝납니다' });
    await expect(warning).toBeVisible();
    await page.keyboard.press('Escape');
    await expect(warning).toBeHidden();
    expect(problems.apiCalls).not.toContain('/api/member/auth/signup/code/extend');
  });
});

test('가입 정보를 적다가 떠나려 하면 묻고, 취소하면 적은 값이 그대로 있다', async ({ page }) => {
  await open(page, '/member/signup');
  await verifySignupEmail(page, 'leaving@example.com');
  await expect(main(page).locator('[data-kasl-member-keep-open]')).toContainText(
    '이 화면을 닫거나 새로 고치지 마세요',
  );
  const nickname = field(main(page), /^닉네임/);
  await nickname.fill('떠나려던회원');
  // 가입 단계를 시작하면 본문에는 로그인 링크가 없다. 머리글의 링크로 떠난다
  await expect(main(page).getByRole('link', { name: '로그인' })).toHaveCount(0);
  const login = page.getByRole('banner').getByRole('link', { name: '로그인' });

  await login.click();
  const leaving = page.getByRole('alertdialog');
  await expect(leaving).toContainText('이메일 인증부터 다시 해야 합니다');
  await leaving.getByRole('button', { name: '계속 작성' }).click();
  await expect(h1(page, '회원 가입')).toBeVisible();
  await expect(nickname).toHaveValue('떠나려던회원');

  await login.click();
  await leaving.getByRole('button', { name: '나가기' }).click();
  await expect(h1(page, '로그인')).toBeVisible();
});

test('로그인한 채 로그인·가입 화면을 열면 양식 대신 이미 로그인했다고 알린다', async ({ page }) => {
  await openLoggedIn(page);
  for (const path of ['/member/login', '/member/signup']) {
    await page.goto(path);
    await expect(main(page).locator('[data-kasl-member-already]')).toHaveText(
      '이미 로그인했습니다.',
    );
    await expect(main(page).locator('form')).toHaveCount(0);
  }
  await main(page).getByRole('button', { name: '로그아웃', exact: true }).click();
  await expect(result(page)).toBeFocused();
  await expect(result(page)).toHaveText('로그아웃했습니다.');
  await expect(main(page).locator('form')).toBeVisible();
});

test.describe('가입 정보 입력의 시간 (KWCAG 6.2.1)', () => {
  test('남은 시간을 글로 보이고, 1분 전 경고의 [시간 연장]이 서버의 인증 상태를 30분 늘리며 적은 값은 그대로다', async ({
    page,
  }) => {
    await page.clock.install();
    const problems = watch(page);
    await open(page, '/member/signup');
    await chooseAdult(page);
    await field(main(page), /^이메일/).fill('signup-extend@example.com');
    await main(page).getByRole('button', { name: '인증 코드 받기' }).click();
    await expect(main(page).getByRole('heading', { name: '인증 코드 입력' })).toBeFocused();
    await field(main(page), /^인증 코드/).fill(
      await lastMailCode(page, 'signup-extend@example.com'),
    );
    await main(page).getByRole('button', { name: '확인' }).click();
    await expect(main(page).getByRole('heading', { name: '가입 정보 입력' })).toBeFocused();
    const time = main(page).locator('[data-kasl-signup-time]');
    await expect(time).toContainText('가입을 마쳐 주세요(약 30분 남음)');
    await expect(time).toContainText('남은 연장 10번');
    await field(main(page), /^닉네임/).fill('늦은회원');

    await page.clock.fastForward('29:01');
    const warning = page.getByRole('alertdialog', { name: '가입을 마칠 시간이 곧 끝납니다' });
    await expect(warning).toBeVisible();
    await expect(warning.getByRole('button', { name: '시간 연장' })).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(warning).toBeHidden();
    await expect(liveRegion(page)).toContainText('시간을 연장했습니다.');
    await expect(time).toContainText('남은 연장 9번');
    expect(problems.apiCalls).toContain('/api/member/auth/signup/extend');
    await expect(field(main(page), /^닉네임/)).toHaveValue('늦은회원');
    expect(problems.errors).toEqual([]);
  });
});

test.describe('axe 접근성 검사 (위반 0건), 좁은 화면, 누르는 크기', () => {
  for (const theme of ['light', 'dark'] as const satisfies readonly Theme[]) {
    test(`${theme} 테마: 로그인`, async ({ page }) => {
      await openForAxe(page, '/member/login', theme);
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 가입 (오류가 보이는 상태)`, async ({ page }) => {
      await openForAxe(page, '/member/signup', theme, {}, 'main form');
      await page.locator('main form button[type="submit"]').click();
      await present(page, 'main form [aria-invalid="true"]');
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 내 정보`, async ({ page }) => {
      await chooseTheme(page, theme);
      await openLoggedIn(page, { memberReconsent: true });
      for (const name of ME_TABS) {
        await openMeTab(page, name);
        await expect(
          main(page).getByRole('tabpanel', { name }).getByRole('region').first(),
        ).toBeVisible();
        await expectNoViolations(page);
      }
    });

    test(`${theme} 테마: 가입의 인증 코드 단계 (틀린 코드가 보이는 상태)`, async ({ page }) => {
      await openForAxe(page, '/member/signup', theme, {}, 'main form');
      await chooseAdult(page);
      await field(main(page), /^이메일/).fill('axe-code@example.com');
      await main(page).getByRole('button', { name: '인증 코드 받기' }).click();
      await present(page, 'main form [autocomplete="one-time-code"]');
      const right = await lastMailCode(page, 'axe-code@example.com');
      await field(main(page), /^인증 코드/).fill(right === '000000' ? '111111' : '000000');
      await main(page).getByRole('button', { name: '확인' }).click();
      await present(page, 'main form [aria-invalid="true"]');
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 가입의 인증 코드 단계 (입력 시간 경고가 뜬 상태)`, async ({ page }) => {
      await page.clock.install();
      await openForAxe(page, '/member/signup', theme, {}, 'main form');
      await chooseAdult(page);
      await field(main(page), /^이메일/).fill(`axe-warning-${theme}@example.com`);
      await main(page).getByRole('button', { name: '인증 코드 받기' }).click();
      await present(page, 'main form [autocomplete="one-time-code"]');
      await page.clock.fastForward('09:01');
      await expect(page.getByRole('alertdialog')).toBeVisible();
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 가입의 정보 입력 단계`, async ({ page }) => {
      await openForAxe(page, '/member/signup', theme, {}, 'main form');
      await verifySignupEmail(page, `axe-details-${theme}@example.com`);
      // 펼친 보조 도움말((?))까지 본다
      await main(page).getByRole('button', { name: '비밀번호 도움말', exact: true }).click();
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 쓸 수 없는 링크`, async ({ page }) => {
      await openForAxe(page, '/member/invite#no-such-token', theme, {}, 'main [role="alert"]');
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 통지 메일의 받지 않기 링크 화면`, async ({ page }) => {
      await openForAxe(
        page,
        '/member/usage-notice#fake-usage-1',
        theme,
        { memberUsageNotice: true },
        'main [data-kasl-member-usage-notice-link]',
      );
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 만 14세 미만을 받을 수 없다는 안내`, async ({ page }) => {
      await openForAxe(
        page,
        '/member/signup',
        theme,
        { memberUnder14: 'GUARDIAN_CONSENT' },
        'main form',
      );
      await main(page).getByRole('radio', { name: '만 14세 미만입니다' }).check();
      await present(page, 'main [data-kasl-member-under14]');
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 내 정보의 제3자 제공 현황과 안내 문구`, async ({ page }) => {
      await chooseTheme(page, theme);
      await openLoggedIn(page, { memberAccessInfo: true });
      await openMeTab(page, '문의와 기록');
      await present(page, 'main [data-kasl-member-provisions]');
      await present(page, 'main [data-kasl-member-access-notice]');
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 아동 가입 회원의 내 정보`, async ({ page }) => {
      await chooseTheme(page, theme);
      await openLoggedIn(page, { memberChild: true });
      await present(page, 'main [data-kasl-member-child]');
      await expectNoViolations(page);
      await main(page).getByRole('button', { name: '만 14세가 되었습니다' }).click();
      await expect(page.getByRole('alertdialog', { name: '만 14세가 되었나요?' })).toBeVisible();
      await expectNoViolations(page);
    });
  }

  test('좁은 화면(320px): 가입과 내 정보에 가로 스크롤이 없고 누르는 요소가 24px 이상이다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await open(page, '/member/signup');
    await expect(h1(page, '회원 가입')).toBeVisible();
    await expectNoHorizontalScroll(page);
    expect(await smallTargets(page)).toEqual([]);

    await page.goto('/member/login');
    await login(page);
    await expect(h1(page, '내 정보')).toBeFocused();
    for (const name of ME_TABS) {
      await openMeTab(page, name);
      await expect(
        main(page).getByRole('tabpanel', { name }).getByRole('region').first(),
      ).toBeVisible();
      await expectNoHorizontalScroll(page);
      expect(await smallTargets(page)).toEqual([]);
    }
    // 탭은 넘치지 않고 줄을 바꾸며 이름이 잘리지 않는다
    for (const tab of await main(page).getByRole('tab').all()) {
      const box = await tab.boundingBox();
      expect((box?.x ?? 0) + (box?.width ?? 0)).toBeLessThanOrEqual(320);
      expect(await tab.evaluate((node) => node.scrollWidth - node.clientWidth)).toBeLessThanOrEqual(
        0,
      );
    }
  });

  test('좁은 화면(320px)과 대비 테마: 가입의 이용약관 동의가 넘치지 않고, 체크박스를 누를 수 있으며 위반이 없다', async ({
    page,
  }) => {
    await page.emulateMedia({ forcedColors: 'active' });
    await page.setViewportSize({ width: 320, height: 800 });
    await open(page, '/member/signup');
    await verifySignupEmail(page, 'narrow-terms@example.com');
    await expectNoHorizontalScroll(page);
    expect(await smallTargets(page)).toEqual([]);
    await main(page).getByRole('button', { name: '가입하기' }).click();
    await present(page, 'main form [aria-invalid="true"]');
    await expectNoHorizontalScroll(page);
    await expectNoViolations(page);
    await termsAgreement(page).check();
    await expect(termsAgreement(page)).toBeChecked();
  });

  test('좁은 화면(320px): 만 14세 확인 대화상자의 버튼이 화면 안에 있고 가로로 넘치지 않는다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 480 });
    await openLoggedIn(page, { memberChild: true });
    await main(page).getByRole('button', { name: '만 14세가 되었습니다' }).click();
    const dialog = page.getByRole('alertdialog', { name: '만 14세가 되었나요?' });
    await expect(dialog).toBeVisible();
    expect(
      await dialog.evaluate((element) => element.scrollWidth - element.clientWidth),
    ).toBeLessThanOrEqual(0);
    for (const button of await dialog.getByRole('button').all()) {
      await button.focus();
      await expect(button).toBeInViewport({ ratio: 1 });
    }
  });

  test('좁은 화면(320px): 제3자 제공 현황과 안내 문구가 있는 내 정보에 가로 스크롤이 없고 위반이 없다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openLoggedIn(page, { memberAccessInfo: true });
    await openMeTab(page, '문의와 기록');
    await present(page, 'main [data-kasl-member-access-notice]');
    await expectNoHorizontalScroll(page);
    expect(await smallTargets(page)).toEqual([]);
    await expectNoViolations(page);
  });
});

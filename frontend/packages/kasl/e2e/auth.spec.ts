import { expect, test } from '@playwright/test';
import {
  LOCALHOST,
  actionStatus,
  authenticator,
  closeFailure,
  dialogTitled,
  expectNoViolations,
  failedStatus,
  failureDialog,
  h1,
  liveRegion,
  menuLink,
  openLoggedIn,
  openTab,
  tabTo,
  useTheme,
  world,
} from './auth-helpers.ts';
import { textContrast } from './axe.ts';

/**
 * 관리자 인증 화면의 E2E. 백엔드 대신 스타일 가이드 서버(E2E는 개발 모드 번들의 미리보기 서버)의 가짜 API(`styleguide/fake-api.ts`)를 쓰고,
 * 패스키는 Playwright의 가상 인증기(`browserContext.credentials`)가 답한다.
 *
 * WebAuthn의 RP ID는 도메인이어야 해서(IP 주소 불가) `localhost`로 연다.
 */
test.use({ baseURL: LOCALHOST });

test.describe('키보드만으로: 링크 설정 → 로그인 → 패스키 관리 → 로그아웃', () => {
  test('가상 인증기로 처음부터 끝까지 한다', async ({ page, context }) => {
    await authenticator(context);
    await world(page, {
      reset: true,
      loggedIn: false,
      clearPasskeys: true,
      links: [{ token: 'invite-token-1' }],
    });

    // 링크로 설정: 토큰은 주소에서 바로 지워진다
    await page.goto('/setup#invite-token-1');
    await expect(h1(page, '패스키 등록')).toBeVisible();
    expect(new URL(page.url()).hash).toBe('');
    await expect(page.getByText('manager', { exact: true })).toBeVisible();
    const name = page.getByLabel('패스키 이름');
    await tabTo(page, name);
    await page.keyboard.type('내 휴대폰');
    await page.keyboard.press('Enter');

    // 완료: 초점이 결과 제목으로 가고 복구 코드가 한 번 보인다
    const done = page.getByRole('heading', { name: '패스키를 등록했습니다' });
    await expect(done).toBeFocused();
    await expect(page.getByText('FAKE-0000-CODE')).toBeVisible();
    await expect(page.getByText(/패스키를 하나 더 등록하세요/)).toBeVisible();
    expect(await context.credentials.get({ rpId: 'localhost' })).toHaveLength(1);

    // 로그인
    // 복구 코드를 보관했다고 체크해야 넘어간다
    await tabTo(page, page.getByRole('checkbox', { name: '복구 코드를 보관했습니다' }));
    await page.keyboard.press('Space');
    await tabTo(page, page.getByRole('button', { name: '로그인 화면으로' }));
    await page.keyboard.press('Enter');
    await expect(h1(page, '관리자 로그인')).toBeFocused();
    await tabTo(page, page.getByRole('button', { name: '패스키로 로그인' }));
    await page.keyboard.press('Enter');
    await expect(h1(page, '스타일 가이드')).toBeVisible();
    await expect(page).toHaveTitle('대시보드 - 데모문화재단');

    // 내 계정
    // 초점은 본문 제목에 있다. 상단 막대는 그 앞이라 거꾸로 간다
    await tabTo(page, page.getByRole('banner').getByRole('link', { name: '내 계정' }), 'Shift+Tab');
    await page.keyboard.press('Enter');
    await expect(h1(page, '내 계정')).toBeFocused();
    await expect(page.getByText(/패스키가 1개뿐입니다/)).toBeVisible();
    // 패스키는 둘째 탭에 있다. 탭 줄은 Tab 한 번에 들어가고 화살표로 옮긴다
    await tabTo(page, page.getByRole('main').getByRole('tab', { name: '내 정보' }));
    await page.keyboard.press('ArrowRight');
    await expect(page.getByRole('main').getByRole('tab', { name: /^로그인 수단/ })).toHaveAttribute(
      'aria-selected',
      'true',
    );
    const passkeys = page.getByRole('region', { name: '패스키' });
    await expect(passkeys.getByRole('listitem')).toHaveCount(1);
    await expect(passkeys.getByRole('listitem').first()).toContainText('현재 기기');
    // 마지막 패스키는 지우는 버튼을 그리지 않는다
    await expect(passkeys.getByRole('button', { name: /삭제/ })).toHaveCount(0);

    // 이름 변경: 재인증 창이 뜨고, 인증하면 원래 요청이 다시 간다
    await tabTo(page, passkeys.getByRole('button', { name: '내 휴대폰 이름 변경' }));
    await page.keyboard.press('Enter');
    const renameDialog = page.getByRole('dialog', { name: '이름 변경' });
    await expect(renameDialog.getByLabel('패스키 이름')).toBeFocused();
    await page.keyboard.press('ControlOrMeta+A');
    await page.keyboard.type('업무용 휴대폰');
    await page.keyboard.press('Enter');
    const reauth = page.getByRole('dialog', { name: '본인 확인이 필요합니다' });
    await expect(reauth.getByRole('button', { name: '패스키로 인증' })).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(reauth).toBeHidden();
    await expect(passkeys.getByRole('heading', { name: /업무용 휴대폰/ })).toBeVisible();
    await expect(actionStatus(page, '패스키 이름을 변경했습니다: 업무용 휴대폰')).toBeVisible();

    // 로그아웃
    await tabTo(page, page.getByRole('button', { name: '로그아웃', exact: true }), 'Shift+Tab');
    await page.keyboard.press('Enter');
    await expect(h1(page, '관리자 로그인')).toBeVisible();
    await expect(page.getByText('로그아웃했습니다.')).toBeVisible();

    // 로그아웃 뒤 다시 로그인: 낡은 CSRF 토큰은 클라이언트가 새로 받아 다시 보낸다
    await page.getByRole('button', { name: '패스키로 로그인' }).click();
    await expect(h1(page, '스타일 가이드')).toBeVisible();
  });
});

test.describe('복구 코드 복사', () => {
  test('복사하면 클립보드에 코드가 들어가고, 복사했다는 글이 보이고 읽힌다', async ({
    page,
    context,
    browserName,
  }) => {
    // 클립보드 권한을 미리 줄 수 있는 것은 Chromium뿐이다(Firefox·WebKit은 권한 이름을 받지 않는다)
    test.skip(browserName !== 'chromium', '클립보드 권한은 Chromium에서만 미리 줄 수 있습니다');
    await context.grantPermissions(['clipboard-read', 'clipboard-write']);
    await authenticator(context);
    await world(page, {
      reset: true,
      loggedIn: false,
      clearPasskeys: true,
      links: [{ token: 'invite-token-1' }],
    });
    await page.goto('/setup#invite-token-1');
    await page.getByLabel('패스키 이름').fill('내 휴대폰');
    await page.getByRole('button', { name: '패스키 등록' }).click();
    await expect(page.getByText('FAKE-0000-CODE')).toBeVisible();

    // When
    await tabTo(page, page.getByRole('button', { name: '복사', exact: true }));
    await page.keyboard.press('Enter');

    // Then: 버튼 아래에 글로 보이고, 같은 글이 알림 영역으로 읽힌다
    const copied = '복구 코드 10개를 복사했습니다. 안전한 곳에 붙여 넣어 보관해 주세요.';
    const codes = page.getByRole('region', { name: '복구 코드를 지금 보관하세요' });
    await expect(codes.getByText(copied)).toBeVisible();
    await expect(liveRegion(page)).toHaveText(`완료: ${copied}`);
    const clipboard = await page.evaluate(() => navigator.clipboard.readText());
    expect(clipboard.split('\n')).toHaveLength(10);
    expect(clipboard.split('\n')[0]).toBe('FAKE-0000-CODE');
  });
});

test.describe('로그인', () => {
  test('로그인하지 않고 들어오면 로그인 화면으로 가고, 로그인하면 가려던 화면으로 돌아온다', async ({
    page,
    context,
  }) => {
    const credentialId = await authenticator(context, true);
    await world(page, {
      reset: true,
      loggedIn: false,
      passkeys: [{ credentialId, name: '사무실 PC' }],
    });

    await page.goto('/notices');
    await expect(h1(page, '관리자 로그인')).toBeVisible();
    await expect(page).toHaveURL(/\/login$/);
    await page.getByRole('button', { name: '패스키로 로그인' }).click();

    await expect(h1(page, '공지 관리')).toBeVisible();
    await expect(page).toHaveURL(/\/notices$/);
  });

  test('등록되지 않은 패스키(기기에 남은 예전 패스키)면 그 안내와 지우는 법을 펼침으로 보인다', async ({
    page,
    context,
  }) => {
    await authenticator(context, true);
    await world(page, { reset: true, loggedIn: false });

    await page.goto('/login');
    await page.getByRole('button', { name: '패스키로 로그인' }).click();

    await expect(page.getByRole('main').getByRole('alert')).toContainText('로그인하지 못했습니다.');
    const help = page.getByRole('region', { name: '이 화면에 등록되지 않은 패스키입니다' });
    await expect(help).toContainText('사이트에서 삭제한 패스키라면');
    await expect(help.getByRole('listitem')).toHaveCount(0);
    // 펼침은 키보드로 연다(summary는 Enter로 열린다)
    const summary = help.getByText('삭제하는 법 보기');
    await summary.focus();
    await page.keyboard.press('Enter');
    await expect(help.getByRole('listitem')).toHaveCount(5);
    await expect(help.getByRole('listitem').first()).toContainText('localhost');
    await expect(h1(page, '관리자 로그인')).toBeVisible();
  });

  test('등록된 패스키의 실패(일시 중지)는 등록되지 않은 패스키 안내 없이 사유를 구분하지 않는 문구로 거절한다', async ({
    page,
    context,
  }) => {
    const credentialId = await authenticator(context, true);
    await world(page, {
      reset: true,
      loggedIn: false,
      passkeys: [{ credentialId, name: '사무실 PC', suspended: true }],
    });

    await page.goto('/login');
    await page.getByRole('button', { name: '패스키로 로그인' }).click();

    await expect(page.getByRole('main').getByRole('alert')).toContainText('로그인하지 못했습니다.');
    await expect(page.getByRole('region', { name: /등록되지 않은 패스키/ })).toHaveCount(0);
  });

  test('횟수 제한(429)이면 기다릴 시간을 알린다', async ({ page, context }) => {
    await authenticator(context, true);
    await world(page, { reset: true, loggedIn: false, loginRateLimited: 1 });

    await page.goto('/login');
    await page.getByRole('button', { name: '패스키로 로그인' }).click();

    await expect(page.getByRole('main').getByRole('alert')).toContainText(
      '2분 뒤 다시 시도해 주세요.',
    );
  });

  test('쓸 수 없는 설정 링크는 만료·사용됨을 구분하지 않고 안내한다', async ({ page }) => {
    await world(page, { reset: true, loggedIn: false });

    await page.goto('/setup#no-such-token');

    await expect(page.getByText('사용할 수 없는 링크입니다')).toBeVisible();
    expect(new URL(page.url()).hash).toBe('');
  });

  test('이메일이 없는 계정(첫 관리자)은 설정할 때 주소를 함께 받는다', async ({
    page,
    context,
  }) => {
    await authenticator(context);
    await world(page, {
      reset: true,
      loggedIn: false,
      clearPasskeys: true,
      email: null,
      links: [{ token: 'first-admin', emailRequired: true }],
    });

    await page.goto('/setup#first-admin');
    // 첫 관리자의 첫 설정은 초대·재설정과 다른 문구를 쓴다
    await expect(
      page.getByRole('heading', { name: '사이트 첫 설정', level: 1, exact: true }),
    ).toBeVisible();
    await expect(page.getByText(/이 사이트를 관리할 첫 관리자 계정을 만듭니다/)).toBeVisible();
    await expect(page.getByText(/관리자 계정에 초대받았습니다/)).toHaveCount(0);
    await page.getByLabel('패스키 이름').fill('보안 키');
    await page.getByRole('button', { name: '패스키 등록' }).click();
    await expect(page.getByText('이메일 주소를 입력해 주세요.')).toBeVisible();
    await expect(page.getByRole('textbox', { name: /^이메일/ })).toBeFocused();
    // 형식이 틀린 주소는 패스키를 만들기 전에 막는다: 인증기에 쓰지 못할 패스키가 남지 않는다
    await page.getByRole('textbox', { name: /^이메일/ }).fill('first@');
    await expect(page.getByText('이메일 주소를 입력해 주세요.')).toHaveCount(0);
    await page.getByRole('button', { name: '패스키 등록' }).click();
    await expect(page.getByText(/^이메일 주소를 확인해 주세요/)).toBeVisible();
    expect(await context.credentials.get({ rpId: 'localhost' })).toHaveLength(0);
    await page.getByRole('textbox', { name: /^이메일/ }).fill('first@example.org');
    await page.getByRole('button', { name: '패스키 등록' }).click();

    await expect(page.getByRole('heading', { name: '패스키를 등록했습니다' })).toBeVisible();
    await expect(page.getByText('첫 설정을 마쳤습니다.', { exact: false })).toBeVisible();
    await expect(page.getByText(/확인 이메일을 보냈습니다/)).toBeVisible();
    await expect(page.getByText(/최고관리자를 한 명 더 지정해 주세요/)).toBeVisible();
  });
});

test.describe('패스키 관리와 재인증', () => {
  test('패스키를 추가하고 삭제한다', async ({ page, context }) => {
    await openLoggedIn(page, '/account?tab=login', { reauthenticated: true });
    const passkeys = page.getByRole('region', { name: '패스키' });
    await expect(passkeys.getByRole('listitem')).toHaveCount(2);
    // 새 보안 키를 꽂은 상황: 인증기에 이 계정의 패스키가 아직 없다
    for (const credential of await context.credentials.get()) {
      await context.credentials.delete(credential.id);
    }

    // 추가: 이름 입력 → 브라우저의 패스키 만들기 → 목록에 나타난다
    await page.getByRole('button', { name: '이 기기에 패스키 추가' }).click();
    const addDialog = page.getByRole('dialog', { name: '이 기기에 패스키 추가' });
    await addDialog.getByLabel('패스키 이름').fill('보안 키');
    await addDialog.getByRole('button', { name: '패스키 등록' }).click();
    await expect(passkeys.getByRole('listitem')).toHaveCount(3);
    await expect(actionStatus(page, '패스키를 추가했습니다: 보안 키')).toBeVisible();
    expect(await context.credentials.get({ rpId: 'localhost' })).toHaveLength(1);

    // 삭제: 확인 대화상자의 처음 초점은 취소다
    await passkeys.getByRole('button', { name: '내 휴대폰 삭제' }).click();
    const confirm = page.getByRole('alertdialog', { name: '패스키 삭제' });
    await expect(confirm.getByRole('button', { name: '취소' })).toBeFocused();
    await confirm.getByRole('button', { name: '패스키 삭제' }).click();
    await expect(passkeys.getByRole('listitem')).toHaveCount(2);
    await expect(passkeys.getByRole('heading', { name: /내 휴대폰/ })).toHaveCount(0);
  });

  test('재인증한 뒤 원래 요청을 다시 보낸다. 이미 패스키가 있는 기기에는 등록하지 못한다고 알린다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/account?tab=login');

    await page.getByRole('button', { name: '이 기기에 패스키 추가' }).click();
    const addDialog = page.getByRole('dialog', { name: '이 기기에 패스키 추가' });
    await addDialog.getByLabel('패스키 이름').fill('같은 기기');
    const retried = page.waitForResponse(
      (response) =>
        response.url().endsWith('/api/admin/me/passkeys/options') && response.status() === 200,
    );
    await addDialog.getByRole('button', { name: '패스키 등록' }).click();
    await page
      .getByRole('dialog', { name: '본인 확인이 필요합니다' })
      .getByRole('button', { name: '패스키로 인증' })
      .click();

    // 재인증 뒤 같은 요청이 다시 가서 성공했고, 브라우저가 "이미 등록된 기기"라고 거절했다
    await retried;
    await expect(failedStatus(page, '이 기기에는 이미 이 계정의 패스키가 있습니다.')).toBeVisible();
    await expect(page.getByRole('region', { name: '패스키' }).getByRole('listitem')).toHaveCount(2);
  });

  test('일시 중지하고 다시 켠다', async ({ page }) => {
    await openLoggedIn(page, '/account?tab=login', { reauthenticated: true });
    const passkeys = page.getByRole('region', { name: '패스키' });
    const phone = passkeys.getByRole('listitem').filter({ hasText: '내 휴대폰' });

    await phone.getByRole('button', { name: '내 휴대폰 일시 중지', exact: true }).click();
    await page
      .getByRole('alertdialog', { name: '일시 중지' })
      .getByRole('button', { name: '일시 중지' })
      .click();
    // 결과 줄이 나온 뒤에야 다음 작업을 받는다. 배지와 버튼 이름은 그보다 먼저 바뀐다
    await expect(actionStatus(page, '패스키를 일시 중지했습니다: 내 휴대폰')).toBeVisible();
    // 일시 중지와 해제는 같은 버튼이라 초점이 남고, 해제는 묻지 않는다
    const resume = phone.getByRole('button', { name: '내 휴대폰 일시 중지 해제' });
    await expect(resume).toBeFocused();
    await page.keyboard.press('Enter');

    await expect(actionStatus(page, '패스키의 일시 중지를 해제했습니다: 내 휴대폰')).toBeVisible();
    await expect(page.getByRole('alertdialog')).toHaveCount(0);
    await expect(
      phone.getByRole('button', { name: '내 휴대폰 일시 중지', exact: true }),
    ).toBeFocused();
  });

  test('재인증을 취소하면 작업하지 않고 알린다', async ({ page }) => {
    await openLoggedIn(page, '/account?tab=login');
    const passkeys = page.getByRole('region', { name: '패스키' });

    await passkeys.getByRole('button', { name: '내 휴대폰 삭제' }).click();
    await page
      .getByRole('alertdialog', { name: '패스키 삭제' })
      .getByRole('button', { name: '패스키 삭제' })
      .click();
    await page
      .getByRole('dialog', { name: '본인 확인이 필요합니다' })
      .getByRole('button', { name: '취소' })
      .click();

    await expect(failureDialog(page)).toContainText('본인 확인을 하지 않아 작업을 취소했습니다.');
    await closeFailure(page);
    await expect(passkeys.getByRole('listitem')).toHaveCount(2);
  });

  test('재인증에 실패하면 창을 그대로 두고 알린다', async ({ page, context }) => {
    await openLoggedIn(page, '/account?tab=history');
    // 인증기에서 패스키를 빼 재인증이 실패하게 한다
    for (const credential of await context.credentials.get()) {
      await context.credentials.delete(credential.id);
    }

    await page.getByRole('button', { name: '다른 기기에서 모두 로그아웃' }).click();
    await page
      .getByRole('alertdialog', { name: '다른 기기에서 모두 로그아웃' })
      .getByRole('button', { name: '다른 기기에서 모두 로그아웃' })
      .click();
    const reauth = page.getByRole('dialog', { name: '본인 확인이 필요합니다' });
    await reauth.getByRole('button', { name: '패스키로 인증' }).click();

    await expect(reauth.getByRole('alert')).toContainText('인증하지 못했습니다.');
    await expect(reauth).toBeVisible();
  });

  test('다른 세션을 모두 로그아웃한다', async ({ page }) => {
    await openLoggedIn(page, '/account?tab=history');

    await page.getByRole('button', { name: '다른 기기에서 모두 로그아웃' }).click();
    await page
      .getByRole('alertdialog', { name: '다른 기기에서 모두 로그아웃' })
      .getByRole('button', { name: '다른 기기에서 모두 로그아웃' })
      .click();
    await page
      .getByRole('dialog', { name: '본인 확인이 필요합니다' })
      .getByRole('button', { name: '패스키로 인증' })
      .click();

    await expect(actionStatus(page, '다른 기기 2개에서 로그아웃했습니다.')).toBeInViewport();
  });

  test('지금 로그인에 쓴 패스키를 지우면 로그인 화면으로 간다', async ({ page }) => {
    await openLoggedIn(page, '/account?tab=login', { reauthenticated: true });

    await page.getByRole('button', { name: '사무실 PC 삭제' }).click();
    const confirm = page.getByRole('alertdialog', { name: '패스키 삭제' });
    await expect(confirm).toContainText('현재 로그인에 사용한 패스키입니다');
    await confirm.getByRole('button', { name: '패스키 삭제' }).click();

    await expect(h1(page, '관리자 로그인')).toBeVisible();
  });
});

test.describe('권한에 따른 메뉴와 화면', () => {
  test('조회 권한이 없는 메뉴는 보이지 않고 주소로 들어오면 접근 권한 없음이다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/notices', {
      superAdmin: false,
      permissions: ['notice:VIEW', 'notice:UPDATE'],
    });
    const nav = page.getByRole('navigation', { name: '관리자 메뉴' });

    await expect(await menuLink(page, '공지 관리')).toBeVisible();
    await expect(
      nav.getByRole('link', { name: '행사 신청 관리', includeHidden: true }),
    ).toHaveCount(0);

    await page.goto('/events');
    await expect(h1(page, '접근 권한이 없습니다')).toBeVisible();
    await expect(page).toHaveTitle('행사 신청 관리 - 데모문화재단');
  });

  test('없는 주소는 관리자 404 화면이다', async ({ page }) => {
    await openLoggedIn(page, '/no-such-screen');

    await expect(h1(page, '페이지를 찾을 수 없습니다')).toBeVisible();
    await page.getByRole('link', { name: '대시보드로' }).click();
    await expect(h1(page, '스타일 가이드')).toBeFocused();
  });
});

test.describe('세션', () => {
  test('입력 없이 13분이면 예고하고 14분이면 경고한다. 계속 작업 한 번으로 잇는다', async ({
    page,
  }) => {
    await page.clock.install();
    await openLoggedIn(page, '/notices');

    await page.clock.fastForward('13:01');
    await expect(liveRegion(page)).toHaveText('입력이 없어 2분 뒤 자동으로 로그아웃됩니다.');
    await expect(page.getByRole('alertdialog')).toHaveCount(0);

    await page.clock.fastForward('01:00');
    const warning = page.getByRole('alertdialog', { name: '곧 로그아웃됩니다' });
    await expect(warning.getByRole('button', { name: '계속 작업' })).toBeFocused();
    const keepalive = page.waitForResponse(
      (response) => response.url().endsWith('/api/admin/auth/keepalive') && response.ok(),
    );
    await page.keyboard.press('Enter');

    await keepalive;
    await expect(warning).toBeHidden();
    await expect(liveRegion(page)).toHaveText('로그인 시간을 연장했습니다.');
  });

  test('15분이 지나면 로그아웃을 알리고, 그 자리에서 다시 로그인하면 화면이 그대로다', async ({
    page,
  }) => {
    await page.clock.install();
    await openLoggedIn(page, '/notices');

    await page.clock.fastForward('15:01');
    const ended = page.getByRole('alertdialog', { name: '로그아웃되었습니다' });
    await expect(ended).toBeVisible();
    await expect(page).toHaveURL(/\/notices$/);
    await ended.getByRole('button', { name: '패스키로 다시 로그인' }).click();

    await expect(ended).toBeHidden();
    await expect(h1(page, '공지 관리')).toBeVisible();
    await expect(liveRegion(page)).toHaveText(/다시 로그인했습니다/);
  });

  test('로그아웃된 동안 뒤 화면과 열려 있던 대화상자를 숨기고, 다시 로그인하면 입력하던 내용 그대로 보인다', async ({
    page,
  }) => {
    await page.clock.install();
    await openLoggedIn(page, '/account?tab=login');
    await page.getByRole('button', { name: '이 기기에 패스키 추가' }).click();
    const form = page.getByRole('dialog', { name: '이 기기에 패스키 추가' });
    await form.getByLabel('패스키 이름').fill('쓰던 이름');

    await page.clock.fastForward('15:01');
    const ended = page.getByRole('alertdialog', { name: '로그아웃되었습니다' });
    await expect(ended).toBeVisible();
    // 보조기기에도 이 창만 읽힌다
    const title = page.locator('h1');
    const input = page.locator('input').and(page.getByLabel('패스키 이름'));
    await expect(title).toBeHidden();
    await expect(input).toBeHidden();
    await expect(page.getByRole('heading')).toHaveText(['로그아웃되었습니다']);
    await ended.getByRole('button', { name: '패스키로 다시 로그인' }).click();

    await expect(ended).toBeHidden();
    await expect(title).toBeVisible();
    await expect(form.getByLabel('패스키 이름')).toHaveValue('쓰던 이름');
    await expect(form.getByLabel('패스키 이름')).toBeVisible();
  });

  test('최대 유지 시간 10분 전에 알리고 패스키로 이어 간다', async ({ page }) => {
    // 로그인한 지 7시간 51분: 9분 남았다
    await openLoggedIn(page, '/notices', { loginAgoSeconds: 8 * 3600 - 9 * 60 });

    const warning = page.getByRole('alertdialog', { name: '곧 로그인 시간이 끝납니다' });
    await expect(warning).toContainText('9분 뒤 로그아웃됩니다');
    await expect(warning.getByRole('button', { name: '패스키로 다시 로그인' })).toBeFocused();
    await page.keyboard.press('Enter');

    await expect(warning).toBeHidden();
    await expect(h1(page, '공지 관리')).toBeVisible();
  });

  test('서버가 세션을 끝냈으면(401) 로그아웃을 알리고 저절로 이동하지 않는다', async ({ page }) => {
    await openLoggedIn(page, '/account?tab=history');
    await world(page, { endSession: true });

    await page.getByRole('button', { name: '다른 기기에서 모두 로그아웃' }).click();
    await page
      .getByRole('alertdialog', { name: '다른 기기에서 모두 로그아웃' })
      .getByRole('button', { name: '다른 기기에서 모두 로그아웃' })
      .click();

    const ended = page.getByRole('alertdialog', { name: '로그아웃되었습니다' });
    await expect(ended).toBeVisible();
    await expect(page).toHaveURL(/\/account\?tab=history$/);
    await ended.getByRole('button', { name: '로그인 화면으로' }).click();
    await expect(h1(page, '관리자 로그인')).toBeVisible();
  });
});

test.describe('axe 접근성 검사 (위반 0건)', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 로그인 화면 (실패 문구가 보이는 상태)`, async ({ page, context }) => {
      await useTheme(page, theme);
      await authenticator(context, true);
      await world(page, { reset: true, loggedIn: false });
      await page.goto('/login');
      await page.getByRole('button', { name: '패스키로 로그인' }).click();
      await expect(page.getByRole('main').getByRole('alert')).toBeVisible();

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 링크로 설정 (입력 오류)`, async ({ page, context }) => {
      await useTheme(page, theme);
      await authenticator(context);
      await world(page, {
        reset: true,
        loggedIn: false,
        clearPasskeys: true,
        links: [{ token: 'axe-token' }],
      });
      await page.goto('/setup#axe-token');
      await page.getByRole('button', { name: '패스키 등록' }).click();
      await expect(page.getByText('패스키 이름을 입력해 주세요.')).toBeVisible();

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 링크로 설정 (완료, 복구 코드)`, async ({ page, context }) => {
      await useTheme(page, theme);
      await authenticator(context);
      await world(page, {
        reset: true,
        loggedIn: false,
        clearPasskeys: true,
        links: [{ token: 'axe-token' }],
      });
      await page.goto('/setup#axe-token');
      await page.getByLabel('패스키 이름').fill('내 휴대폰');
      await page.getByRole('button', { name: '패스키 등록' }).click();
      await expect(page.getByRole('heading', { name: '패스키를 등록했습니다' })).toBeVisible();

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 쓸 수 없는 링크`, async ({ page }) => {
      await useTheme(page, theme);
      await world(page, { reset: true, loggedIn: false });
      await page.goto('/setup#gone');
      await expect(page.getByText('사용할 수 없는 링크입니다')).toBeVisible();

      await expectNoViolations(page);
    });

    // 상태마다 테스트를 나눈다(실패했을 때 어느 상태인지 바로 보인다)
    test(`${theme} 테마: 내 계정 (이메일 미확인 안내)`, async ({ page }) => {
      await useTheme(page, theme);
      await openLoggedIn(page, '/account', { emailVerified: false });
      await expect(page.getByRole('region', { name: '내 정보' })).toBeVisible();
      await expectNoViolations(page);

      await openTab(page, '로그인 수단');
      await expect(page.getByRole('region', { name: '패스키' }).getByRole('listitem')).toHaveCount(
        2,
      );

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 내 계정의 이름 변경 대화상자`, async ({ page }) => {
      await useTheme(page, theme);
      await openLoggedIn(page, '/account?tab=login');
      await page.getByRole('button', { name: '내 휴대폰 이름 변경' }).click();
      await expect(dialogTitled(page, 'dialog', '이름 변경')).toBeVisible();

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 재인증 창`, async ({ page }) => {
      await useTheme(page, theme);
      await openLoggedIn(page, '/account?tab=login');
      await page.getByRole('button', { name: '내 휴대폰 이름 변경' }).click();
      await page.keyboard.press('Enter');
      await expect(dialogTitled(page, 'dialog', '본인 확인이 필요합니다')).toBeVisible();

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 내 계정의 결과 알림`, async ({ page }) => {
      await useTheme(page, theme);
      await openLoggedIn(page, '/account?tab=login', { reauthenticated: true });
      await page.getByRole('button', { name: '내 휴대폰 이름 변경' }).click();
      await page.keyboard.press('Enter');
      await expect(actionStatus(page, '패스키 이름을 변경했습니다')).toBeVisible();

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 접근 권한 없음`, async ({ page }) => {
      await useTheme(page, theme);
      await openLoggedIn(page, '/events', { superAdmin: false, permissions: ['notice:VIEW'] });
      await expect(h1(page, '접근 권한이 없습니다')).toBeVisible();

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 관리자 404`, async ({ page }) => {
      await useTheme(page, theme);
      await openLoggedIn(page, '/no-such-screen');
      await expect(h1(page, '페이지를 찾을 수 없습니다')).toBeVisible();

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 로그아웃되었습니다 창`, async ({ page }) => {
      await useTheme(page, theme);
      await openLoggedIn(page, '/account?tab=history');
      // 서버가 세션을 끝낸 뒤 화면에서 요청을 보내면 창이 뜬다
      await world(page, { endSession: true });
      await page.getByRole('button', { name: '다른 기기에서 모두 로그아웃' }).click();
      await page.getByRole('button', { name: '다른 기기에서 모두 로그아웃' }).last().click();
      await expect(dialogTitled(page, 'alertdialog', '로그아웃되었습니다')).toBeVisible();

      await expectNoViolations(page);
    });
  }

  test('좁은 화면(320px)에서 로그인과 내 계정에 가로 스크롤이 없다', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openLoggedIn(page, '/account');
    const overflow = () =>
      page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      );

    expect(await overflow()).toBeLessThanOrEqual(0);
    await expectNoViolations(page);

    await page.getByRole('button', { name: '로그아웃', exact: true }).click();
    await expect(h1(page, '관리자 로그인')).toBeVisible();
    expect(await overflow()).toBeLessThanOrEqual(0);
  });
});

test.describe('화면 구조', () => {
  test('로그인 화면', async ({ page }) => {
    await world(page, { reset: true, loggedIn: false });
    await page.goto('/login');

    await expect(page.locator('body')).toMatchAriaSnapshot(`
      - banner:
        - paragraph: 데모문화재단
      - main:
        - heading "관리자 로그인" [level=1]
        - paragraph
        - button "패스키로 로그인"
        - status
        - heading "휴대폰이나 보안 키로 로그인하려면" [level=2]
        - paragraph
        - paragraph: /블루투스가 없는 PC에서는/
        - heading "여러 사람이 사용하는 PC라면" [level=2]
        - list:
          - listitem
          - listitem
        - heading "패스키를 사용할 수 없을 때" [level=2]
        - paragraph
        - link "복구 코드로 로그인"
    `);
  });

  test('내 계정 화면과 상단 막대', async ({ page }) => {
    await openLoggedIn(page, '/account');

    await expect(page.getByRole('banner')).toMatchAriaSnapshot(`
      - paragraph: 데모문화재단
      - text: /자동 로그아웃까지 \\d+분/
      - button "연장"
      - text: 김관리
      - link "내 계정"
      - button "로그아웃"
    `);
    await expect(page.getByRole('main')).toMatchAriaSnapshot(`
      - heading "내 계정" [level=1]
      - paragraph
      - tablist "내 계정 내용":
        - tab "내 정보" [selected]
        - tab "로그인 수단"
        - tab "로그인 기록"
      - tabpanel "내 정보":
        - region "내 정보":
          - heading "내 정보" [level=2]
        - region "이메일 변경":
          - heading "이메일 변경" [level=2]
          - button "이메일 변경"
        - region "화면 모드":
          - heading "화면 모드" [level=2]
    `);
    await openTab(page, '로그인 수단');
    await expect(page.getByRole('tabpanel')).toMatchAriaSnapshot(`
      - tabpanel "로그인 수단":
        - region "패스키":
          - heading "패스키" [level=2]
          - list:
            - listitem:
              - heading /사무실 PC/ [level=3]
            - listitem:
              - heading /내 휴대폰/ [level=3]
          - button "이 기기에 패스키 추가"
        - region "다른 기기 추가":
          - heading "다른 기기 추가" [level=2]
          - button "다른 기기 추가"
        - region "복구 코드":
          - heading "복구 코드" [level=2]
          - button "복구 코드 다시 발급"
    `);
    await openTab(page, '로그인 기록');
    await expect(page.getByRole('tabpanel')).toMatchAriaSnapshot(`
      - tabpanel "로그인 기록":
        - region "내 로그인 기록":
          - heading "내 로그인 기록" [level=2]
          - button "로그인 기록 보기"
        - region "로그인한 기기":
          - heading "로그인한 기기" [level=2]
          - button "다른 기기에서 모두 로그아웃"
    `);
  });
});

test.describe('쓸 수 없는 주 버튼의 글자 대비: 복구 코드 보관 전의 [로그인 화면으로]', () => {
  for (const theme of ['light', 'dark'] as const) {
    for (const more of [false, true]) {
      test(`${theme} 테마${more ? ' · 선명하게' : ''}: 글자 4.5:1 이상`, async ({
        page,
        context,
      }) => {
        await useTheme(page, theme);
        if (more) {
          await page.addInitScript(() => {
            window.localStorage.setItem('kasl-admin-contrast', 'more');
          });
        }
        await authenticator(context);
        await world(page, {
          reset: true,
          loggedIn: false,
          clearPasskeys: true,
          links: [{ token: 'contrast-token' }],
        });
        await page.goto('/setup#contrast-token');
        await page.getByLabel('패스키 이름').fill('내 휴대폰');
        await page.getByRole('button', { name: '패스키 등록' }).click();
        const next = page.getByRole('button', { name: '로그인 화면으로' });
        await expect(next).toHaveAttribute('aria-disabled', 'true');

        // axe의 color-contrast는 쓸 수 없는 요소를 건너뛰므로 직접 잰다
        expect(await textContrast(next)).toBeGreaterThanOrEqual(4.5);
      });
    }
  }
});

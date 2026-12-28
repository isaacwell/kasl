import { expect, test } from '@playwright/test';
import {
  actionStatus,
  LOCALHOST,
  authenticator,
  dialogTitled,
  expectNoViolations,
  h1,
  liveRegion,
  openLoggedIn,
  openMailLink,
  openTab,
  sentMails,
  tabTo,
  useTheme,
  world,
} from './auth-helpers.ts';

/**
 * 내 계정의 나머지 기능(기기 추가, 복구 코드, 이메일 변경, 로그인 기록)과 복구·이메일 확인 화면의 E2E.
 * 메일은 가짜 API가 쌓아 두고, 메일의 링크를 열어 이어 간다(`openMailLink`).
 */
test.use({ baseURL: LOCALHOST });

test.describe('다른 기기 추가', () => {
  test('링크와 QR 코드를 보이고, 새 기기(다른 브라우저)에서 그 링크로 패스키를 등록한다', async ({
    page,
    browser,
  }) => {
    await openLoggedIn(page, '/account?tab=login');
    const section = page.getByRole('region', { name: '다른 기기 추가' });

    // 재인증을 거쳐 링크를 만든다
    await section.getByRole('button', { name: '다른 기기 추가' }).click();
    await page
      .getByRole('dialog', { name: '본인 확인이 필요합니다' })
      .getByRole('button', { name: '패스키로 인증' })
      .click();
    await expect(
      section.getByRole('heading', { name: '새 기기에서 이 주소를 여세요' }),
    ).toBeFocused();

    // QR 코드(svg)와 같은 주소의 글자 링크가 함께 있다 (KWCAG 5.1.1, 심사 기준 1-5)
    const qr = section.getByRole('img', { name: /QR 코드/ });
    await expect(qr).toBeVisible();
    expect(await qr.evaluate((element) => element.tagName.toLowerCase())).toBe('svg');
    const link = section.getByRole('link', { name: /\/device#/ });
    const url = (await link.getAttribute('href')) ?? '';
    expect(url).toMatch(/^http:\/\/localhost:\d+\/device#.+/);
    await expect(section.getByText(/까지, 한 번만 사용할 수 있습니다/)).toBeVisible();

    // 새 기기: 로그인하지 않은 다른 브라우저
    const phone = await browser.newContext({ baseURL: LOCALHOST, locale: 'ko-KR' });
    await authenticator(phone);
    const phonePage = await phone.newPage();
    // 가짜 서버는 처음 온 브라우저를 로그인된 견본 상태로 맞는다. 새 기기는 로그인하지 않은 상태로 시작한다
    await world(phonePage, { reset: true, loggedIn: false });
    await phonePage.goto(url);
    await expect(h1(phonePage, '패스키 등록')).toBeVisible();
    expect(new URL(phonePage.url()).hash).toBe('');
    await expect(phonePage.getByText(/이 기기에 패스키를 하나 더 등록합니다/)).toBeVisible();
    await phonePage.getByLabel('패스키 이름').fill('새 휴대폰');
    await phonePage.getByRole('button', { name: '패스키 등록' }).click();
    await expect(phonePage.getByRole('heading', { name: '패스키를 등록했습니다' })).toBeFocused();
    // 기기 추가는 복구 코드를 새로 주지 않는다
    await expect(phonePage.getByText('FAKE-0000-CODE')).toHaveCount(0);
    expect(await phone.credentials.get({ rpId: 'localhost' })).toHaveLength(1);

    // 처음 기기: 닫으면 목록에 새 패스키가 보인다
    await section.getByRole('button', { name: '닫기' }).click();
    const passkeys = page.getByRole('region', { name: '패스키' });
    await expect(passkeys.getByRole('heading', { name: /새 휴대폰/ })).toBeVisible();
    await expect(section.getByRole('img')).toHaveCount(0);
    await expect(section.getByRole('button', { name: '다른 기기 추가' })).toBeFocused();

    // 새 기기는 아직 로그인하지 않았다. 등록한 패스키로 로그인한다.
    // (가짜 서버는 세션을 하나만 가지므로 처음 기기의 확인을 먼저 했다)
    await phonePage.getByRole('link', { name: '로그인 화면으로' }).click();
    await expect(h1(phonePage, '관리자 로그인')).toBeVisible();
    await phonePage.getByRole('button', { name: '패스키로 로그인' }).click();
    await expect(h1(phonePage, '스타일 가이드')).toBeVisible();

    // 한 번 쓴 링크는 다시 쓸 수 없다
    await phonePage.goto(url);
    await expect(phonePage.getByText(/내 계정에서 링크를 다시 만들어 주세요/)).toBeVisible();
    await phone.close();
  });

  test('10분이 지나면 QR 코드를 감추고 알린다. 1분 전에 한 번 예고한다', async ({ page }) => {
    await page.clock.install();
    await openLoggedIn(page, '/account?tab=login', { reauthenticated: true });
    const section = page.getByRole('region', { name: '다른 기기 추가' });
    await section.getByRole('button', { name: '다른 기기 추가' }).click();
    await expect(section.getByRole('img', { name: /QR 코드/ })).toBeVisible();

    await page.clock.fastForward('09:01');
    await expect(liveRegion(page)).toHaveText(
      '기기 추가 주소를 사용할 수 있는 시간이 1분 남았습니다.',
    );
    await expect(section.getByRole('img', { name: /QR 코드/ })).toBeVisible();
    await page.clock.fastForward('01:00');

    await expect(section.getByText(/기기 추가 주소의 시간이 지났습니다/)).toBeVisible();
    await expect(section.getByRole('img')).toHaveCount(0);
  });
});

test.describe('복구 코드로 로그인', () => {
  test('키보드만으로: 코드 입력 → 메일의 링크 → 새 패스키 등록(새 복구 코드) → 로그인', async ({
    page,
    context,
  }) => {
    // 패스키를 모두 잃은 상황: 인증기가 비어 있다
    await authenticator(context);
    await world(page, {
      reset: true,
      loggedIn: false,
      passkeys: [{ credentialId: 'bG9zdC1rZXk', name: '잃어버린 휴대폰' }],
    });

    await page.goto('/login');
    await tabTo(page, page.getByRole('link', { name: '복구 코드로 로그인' }));
    await page.keyboard.press('Enter');
    await expect(h1(page, '복구 코드로 로그인')).toBeFocused();
    await expect(page.getByText(/XXXX-XXXX-XXXX 형식의 12자리/)).toBeVisible();
    await tabTo(page, page.getByLabel('아이디'));
    await page.keyboard.type('manager');
    await page.keyboard.press('Tab');
    // 붙임표와 대소문자는 가리지 않는다
    await page.keyboard.type('fake 0000 code');
    await page.keyboard.press('Enter');

    await expect(page.getByRole('heading', { name: '이메일을 확인하세요' })).toBeFocused();

    // 메일의 확인 링크를 연다. 그 뒤로도 키보드만 쓴다
    await openMailLink(page, 'manager@example.org', '복구 확인 링크');

    // 링크를 여는 것만으로는 진행하지 않는다
    await expect(h1(page, '복구 코드로 로그인')).toBeVisible();
    expect(new URL(page.url()).hash).toBe('');
    await expect(page.getByText(/새 패스키는 이 브라우저에서 등록하고/)).toBeVisible();
    await expect(page.getByText(/기존 패스키는 모두 무효가 되고/)).toBeVisible();
    await tabTo(page, page.getByRole('button', { name: '복구 계속' }));
    await page.keyboard.press('Enter');
    await expect(page.getByRole('heading', { name: '새 패스키 등록' })).toBeFocused();
    await expect(page.getByText(/까지 등록해야 합니다/)).toBeVisible();
    await tabTo(page, page.getByLabel('패스키 이름'));
    await page.keyboard.type('새 휴대폰');
    await page.keyboard.press('Enter');

    await expect(page.getByRole('heading', { name: '새 패스키를 등록했습니다' })).toBeFocused();
    await expect(page.getByText(/새 패스키로 로그인해 주세요/)).toBeVisible();
    // 기존 패스키와 이전 복구 코드는 무효가 되고, 새 복구 코드가 한 번 보인다
    await expect(page.getByText(/기존 패스키는 모두 무효가 되었습니다/)).toBeVisible();
    const codes = page.getByRole('region', { name: '복구 코드를 지금 보관하세요' });
    await expect(codes.getByRole('listitem')).toHaveCount(10);
    await expect(codes.getByRole('listitem').first()).toHaveText('NEW1-0000-CODE');
    // 복구 코드를 보관했다고 체크해야 넘어간다
    await tabTo(page, page.getByRole('checkbox', { name: '복구 코드를 보관했습니다' }));
    await page.keyboard.press('Space');
    await tabTo(page, page.getByRole('button', { name: '로그인 화면으로' }));
    await page.keyboard.press('Enter');
    // 화면이 바뀌면 초점이 새 제목으로 옮겨진다. 그 전에 Tab을 누르기 시작하면 버튼에 닿은 뒤에 초점이 제목으로 옮겨져
    // Enter가 버튼을 누르지 못한다
    await expect(h1(page, '관리자 로그인')).toBeFocused();
    await tabTo(page, page.getByRole('button', { name: '패스키로 로그인' }));
    await page.keyboard.press('Enter');
    await expect(h1(page, '스타일 가이드')).toBeVisible();

    // 복구 뒤의 세션에 제한이 없다: 기기 추가와 복구 코드 재발급을 바로 할 수 있다
    await page.goto('/account?tab=login');
    await expect(page.getByRole('button', { name: '다른 기기 추가' })).toBeVisible();
    await expect(page.getByRole('button', { name: '복구 코드 다시 발급' })).toBeVisible();
    await expect(page.getByRole('main')).not.toContainText('24시간');
    // 잃어버린 패스키는 무효가 되어 새 패스키만 남고, 복구 코드는 새로 10개다
    const passkeys = page.getByRole('region', { name: '패스키' });
    await expect(passkeys.getByRole('listitem')).toHaveCount(1);
    await expect(passkeys.getByRole('listitem')).toContainText('새 휴대폰');
    await expect(page.getByText('남은 복구 코드는 10개입니다.')).toBeVisible();
  });

  test('코드가 틀려도 같은 화면을 보이고 메일은 가지 않는다', async ({ page }) => {
    await world(page, { reset: true, loggedIn: false });
    await page.goto('/recovery');

    await page.getByLabel('아이디').fill('manager');
    await page.getByLabel('복구 코드').fill('WRNG-0000-CODE');
    await page.getByRole('button', { name: '확인 이메일 받기' }).click();

    await expect(page.getByRole('heading', { name: '이메일을 확인하세요' })).toBeVisible();
    expect(await sentMails(page)).toEqual([]);
  });

  test('메일 장애(503)면 복구를 진행하지 않고 다른 관리자에게 요청하라고 알린다', async ({
    page,
  }) => {
    await world(page, { reset: true, loggedIn: false, mailOutage: true });
    await page.goto('/recovery');

    await page.getByLabel('아이디').fill('manager');
    await page.getByLabel('복구 코드').fill('FAKE-0000-CODE');
    await page.getByRole('button', { name: '확인 이메일 받기' }).click();

    await expect(page.getByRole('main').getByRole('alert')).toContainText(
      '지금은 복구 이메일을 보낼 수 없습니다.',
    );
    await expect(page.getByLabel('복구 코드')).toHaveValue('FAKE-0000-CODE');
  });

  test('5번 틀린 뒤에는(429) 기다릴 시간을 알린다', async ({ page }) => {
    await world(page, { reset: true, loggedIn: false, recoveryFailures: 5 });
    await page.goto('/recovery');

    await page.getByLabel('아이디').fill('manager');
    await page.getByLabel('복구 코드').fill('FAKE-0000-CODE');
    await page.getByRole('button', { name: '확인 이메일 받기' }).click();

    await expect(page.getByRole('main').getByRole('alert')).toContainText(
      '30분 뒤 다시 시도해 주세요.',
    );
  });

  test('쓸 수 없는 확인 링크는 처음부터 다시 하라고 안내한다', async ({ page }) => {
    await world(page, { reset: true, loggedIn: false });
    await page.goto('/recovery#no-such-token');
    expect(new URL(page.url()).hash).toBe('');

    await page.getByRole('button', { name: '복구 계속' }).click();

    await expect(page.getByText('사용할 수 없는 링크입니다')).toBeVisible();
    await expect(page.getByText(/복구 코드 입력부터 다시 해 주세요/)).toBeVisible();
  });

  test('제한 세션: 2분 전 예고, 1분 전 경고에서 키보드로 [시간 연장] (KWCAG 6.2.1)', async ({
    page,
  }) => {
    await page.clock.install();
    await world(page, { reset: true, loggedIn: false });
    await page.goto('/recovery');
    await page.getByLabel('아이디').fill('manager');
    await page.getByLabel('복구 코드').fill('FAKE-0001-CODE');
    await page.getByRole('button', { name: '확인 이메일 받기' }).click();
    await openMailLink(page, 'manager@example.org', '복구 확인 링크');
    await page.getByRole('button', { name: '복구 계속' }).click();
    await expect(page.getByRole('heading', { name: '새 패스키 등록' })).toBeVisible();
    // 시간 제한과 연장 방법은 처음부터 글로 보인다
    await expect(page.getByText(/남은 연장 10번/)).toBeVisible();
    await expect(page.getByRole('button', { name: '시간 연장' })).toBeVisible();

    await page.clock.fastForward('13:00');
    await expect(liveRegion(page)).toHaveText(
      '패스키를 등록할 수 있는 시간이 2분 남았습니다. [시간 연장]으로 늘릴 수 있습니다.',
    );
    await expect(page.getByRole('alertdialog')).toHaveCount(0);

    await page.clock.fastForward('01:00');
    const warning = dialogTitled(page, 'alertdialog', '복구 시간이 곧 끝납니다');
    await expect(warning).toBeVisible();
    await expect(warning.getByRole('button', { name: '시간 연장' })).toBeFocused();
    await page.keyboard.press('Enter');

    await expect(page.getByRole('alertdialog')).toHaveCount(0);
    await expect(liveRegion(page)).toContainText('시간을 연장했습니다.');
    await expect(page.getByText(/남은 연장 9번/)).toBeVisible();
    // 처음 15분이 지나도 이어 갈 수 있다
    await page.clock.fastForward('02:00');
    await expect(page.getByRole('heading', { name: '새 패스키 등록' })).toBeVisible();
    await expect(page.getByText('복구 시간이 지났습니다')).toHaveCount(0);
  });

  test('15분짜리 제한 세션이 끝나면 만료를 알린다', async ({ page, context }) => {
    await authenticator(context);
    await world(page, { reset: true, loggedIn: false });
    await page.goto('/recovery');
    await page.getByLabel('아이디').fill('manager');
    await page.getByLabel('복구 코드').fill('FAKE-0001-CODE');
    await page.getByRole('button', { name: '확인 이메일 받기' }).click();
    await openMailLink(page, 'manager@example.org', '복구 확인 링크');
    await page.getByRole('button', { name: '복구 계속' }).click();
    await expect(page.getByRole('heading', { name: '새 패스키 등록' })).toBeVisible();

    // 서버에서 제한 세션이 끝난 뒤 등록을 시도한다
    await world(page, { expireRecovery: true });
    await page.getByLabel('패스키 이름').fill('늦은 등록');
    await page.getByRole('button', { name: '패스키 등록' }).click();

    await expect(page.getByText('복구 시간이 지났습니다')).toBeVisible();
    await expect(page.getByRole('alertdialog')).toHaveCount(0);
  });
});

test.describe('이메일 변경과 확인', () => {
  test('새 주소로 확인 메일을 보내고, 메일의 링크를 누르면 주소가 바뀐다', async ({ page }) => {
    await openLoggedIn(page, '/account', { reauthenticated: true });
    const info = page.getByRole('region', { name: '내 정보' });
    const section = page.getByRole('region', { name: '이메일 변경' });

    await section.getByRole('button', { name: '이메일 변경' }).click();
    const dialog = dialogTitled(page, 'dialog', '이메일 변경');
    await expect(dialog.getByLabel('새 이메일 주소')).toBeFocused();
    await page.keyboard.type('잘못된 주소');
    await page.keyboard.press('Enter');
    await expect(dialog.getByText(/이메일 주소를 확인해 주세요/)).toBeVisible();
    await dialog.getByLabel('새 이메일 주소').fill('new-manager@example.org');
    await page.keyboard.press('Enter');

    await expect(
      actionStatus(page, 'new-manager@example.org 주소로 확인 이메일을 보냈습니다.'),
    ).toBeInViewport();
    // 확인 전에는 주소가 그대로이고 기다리는 새 주소가 보인다
    await expect(info).toContainText('manager@example.org');
    await expect(info).toContainText('확인 중인 새 주소');
    await expect(section).toContainText('new-manager@example.org 주소의 확인을 기다리고 있습니다.');

    await openMailLink(page, 'new-manager@example.org', '이메일 주소 확인');

    await expect(page.getByRole('heading', { name: '이메일 주소를 확인했습니다' })).toBeFocused();
    expect(new URL(page.url()).hash).toBe('');
    await page.getByRole('link', { name: '내 계정' }).click();
    const updated = page.getByRole('region', { name: '내 정보' });
    await expect(updated).toContainText('new-manager@example.org');
    await expect(updated).toContainText('확인됨');
    await expect(updated).not.toContainText('확인 중인 새 주소');
    await expect(updated).not.toContainText(/(?<!new-)manager@example\.org/);
  });

  test('확인하지 않은 주소에는 확인 메일을 다시 보낼 수 있다', async ({ page }) => {
    await openLoggedIn(page, '/account', { reauthenticated: true, emailVerified: false });

    await page.getByRole('button', { name: '확인 이메일 다시 보내기' }).click();

    await expect(
      actionStatus(page, 'manager@example.org 주소로 확인 이메일을 보냈습니다.'),
    ).toBeInViewport();
  });

  test('확인을 기다리는 새 주소로 확인 메일을 다시 보낸다', async ({ page }) => {
    await openLoggedIn(page, '/account', { reauthenticated: true });
    const section = page.getByRole('region', { name: '이메일 변경' });
    await section.getByRole('button', { name: '이메일 변경' }).click();
    const dialog = dialogTitled(page, 'dialog', '이메일 변경');
    await dialog.getByLabel('새 이메일 주소').fill('next@example.org');
    await dialog.getByRole('button', { name: '확인 이메일 보내기' }).click();
    await expect(section).toContainText('next@example.org 주소의 확인을 기다리고 있습니다.');
    await expect(section).toContainText(
      '다시 보내면 앞서 받은 이메일의 링크는 사용할 수 없습니다.',
    );

    const sent = page.waitForRequest(
      (request) => request.url().endsWith('/api/admin/me/email') && request.method() === 'POST',
    );
    await section.getByRole('button', { name: '확인 이메일 다시 보내기' }).click();

    expect((await sent).postDataJSON()).toEqual({ email: 'next@example.org' });
  });

  test('쓸 수 없는 이메일 확인 링크는 다시 보내라고 안내한다', async ({ page }) => {
    await world(page, { reset: true, loggedIn: false });

    await page.goto('/verify-email#no-such-token');

    await expect(page.getByText(/내 계정에서 확인 이메일을 다시 보내 주세요/)).toBeVisible();
    expect(new URL(page.url()).hash).toBe('');
  });
});

test.describe('복구 코드 재발급', () => {
  test('3개 이하이면 권하고, 확인을 거쳐 새 코드 10개를 한 번만 보인다', async ({ page }) => {
    await openLoggedIn(page, '/account?tab=login', { recoveryCodesRemaining: 2 });
    const section = page.getByRole('region', { name: '복구 코드' });
    await expect(section.getByText('남은 복구 코드는 2개입니다.')).toBeVisible();
    await expect(section.getByText(/남은 복구 코드가 3개 이하입니다/)).toBeVisible();

    await section.getByRole('button', { name: '복구 코드 다시 발급' }).click();
    const confirm = page.getByRole('alertdialog', { name: '복구 코드 다시 발급' });
    await expect(confirm).toContainText(
      '이전에 받은 코드는 남은 것까지 모두 사용할 수 없게 됩니다.',
    );
    await expect(confirm.getByRole('button', { name: '취소' })).toBeFocused();
    await confirm.getByRole('button', { name: '복구 코드 다시 발급' }).click();
    await page
      .getByRole('dialog', { name: '본인 확인이 필요합니다' })
      .getByRole('button', { name: '패스키로 인증' })
      .click();

    await expect(page.getByRole('heading', { name: '새 복구 코드' })).toBeFocused();
    const codes = page.getByRole('region', { name: '복구 코드' });
    await expect(codes.getByRole('listitem')).toHaveCount(10);
    await expect(codes.getByText('NEW1-0000-CODE')).toBeVisible();

    // 인쇄하면 코드와 안내만 나온다
    await page.emulateMedia({ media: 'print' });
    await expect(codes.getByText('NEW1-0009-CODE')).toBeVisible();
    await expect(codes.getByText(/이 화면에서 나가면 다시 볼 수 없습니다/)).toBeVisible();
    await expect(page.getByRole('navigation', { name: '관리자 메뉴' })).toBeHidden();
    await expect(page.getByRole('banner')).toBeHidden();
    await expect(page.getByRole('button', { name: '인쇄' })).toBeHidden();
    await expect(page.getByRole('button', { name: /보관했습니다/ })).toBeHidden();
    await page.emulateMedia({ media: 'screen' });

    await page.getByRole('button', { name: /보관했습니다/ }).click();
    await expect(page.getByText('NEW1-0000-CODE')).toHaveCount(0);
    await expect(
      page.getByRole('region', { name: '복구 코드' }).getByText('남은 복구 코드는 10개입니다.'),
    ).toBeVisible();
    await expect(page.getByText(/남은 복구 코드가 3개 이하입니다/)).toHaveCount(0);
  });
});

test.describe('내 로그인 기록', () => {
  test('재인증을 거쳐 표로 보이고 쪽을 옮긴다', async ({ page }) => {
    await openLoggedIn(page, '/account?tab=history');
    const section = page.getByRole('region', { name: '내 로그인 기록' });

    await section.getByRole('button', { name: '로그인 기록 보기' }).click();
    await page
      .getByRole('dialog', { name: '본인 확인이 필요합니다' })
      .getByRole('button', { name: '패스키로 인증' })
      .click();

    const table = section.getByRole('table');
    await expect(table.getByRole('columnheader')).toHaveText([
      '일시',
      '결과',
      'IP 주소',
      '실패 사유',
    ]);
    await expect(table.getByRole('row')).toHaveCount(21);
    await expect(table.getByText('성공').first()).toBeVisible();
    await expect(table.getByText('기기의 본인 확인(지문·얼굴·PIN)이 없음')).toBeVisible();
    await expect(table.getByRole('cell', { name: '그 밖의 사유', exact: true })).toBeVisible();
    await expect(section.getByText('모두 45건.')).toBeVisible();
    await section.getByRole('button', { name: '3페이지' }).click();

    await expect(table.getByRole('row')).toHaveCount(6);
    await expect(liveRegion(page)).toHaveText('3페이지로 이동했습니다.');
  });
});

test.describe('axe 접근성 검사 (위반 0건): 내 계정의 나머지와 복구', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 기기 추가 링크와 QR 코드`, async ({ page }) => {
      await useTheme(page, theme);
      await openLoggedIn(page, '/account?tab=login', { reauthenticated: true });
      const section = page.getByRole('region', { name: '다른 기기 추가' });
      await section.getByRole('button', { name: '다른 기기 추가' }).click();
      await expect(section.locator('svg[role="img"]')).toBeVisible();

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 새 복구 코드 화면`, async ({ page }) => {
      await useTheme(page, theme);
      await openLoggedIn(page, '/account?tab=login', { reauthenticated: true });
      await page.getByRole('button', { name: '복구 코드 다시 발급' }).click();
      await page.getByRole('button', { name: '복구 코드 다시 발급' }).last().click();
      await expect(page.getByText('NEW1-0000-CODE')).toBeVisible();

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 로그인 기록 표와 이메일 대기 안내`, async ({ page }) => {
      await useTheme(page, theme);
      await openLoggedIn(page, '/account?tab=history', {
        reauthenticated: true,
        recoveryCodesRemaining: 1,
      });
      await page.getByRole('button', { name: '로그인 기록 보기' }).click();
      await expect(page.getByText('모두 45건.')).toBeVisible();

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 이메일 변경 대화상자 (입력 오류)`, async ({ page }) => {
      await useTheme(page, theme);
      await openLoggedIn(page, '/account');
      await page.getByRole('button', { name: '이메일 변경' }).click();
      await page.keyboard.press('Enter');
      await expect(page.getByText('이메일 주소를 입력해 주세요.')).toBeVisible();

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 복구 코드 입력 (입력 오류)`, async ({ page }) => {
      await useTheme(page, theme);
      await world(page, { reset: true, loggedIn: false });
      await page.goto('/recovery');
      await page.getByRole('button', { name: '확인 이메일 받기' }).click();
      await expect(page.getByText('아이디를 입력해 주세요.')).toBeVisible();

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 복구 "이메일을 확인하세요"`, async ({ page }) => {
      await useTheme(page, theme);
      await world(page, { reset: true, loggedIn: false });
      await page.goto('/recovery');
      await page.getByLabel('아이디').fill('manager');
      await page.getByLabel('복구 코드').fill('FAKE-0000-CODE');
      await page.getByRole('button', { name: '확인 이메일 받기' }).click();
      await expect(page.getByText(/10분 동안 사용할 수 있는 확인 링크/)).toBeVisible();

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 복구 확인 링크와 새 패스키 등록`, async ({ page }) => {
      await useTheme(page, theme);
      await world(page, { reset: true, loggedIn: false });
      await page.goto('/recovery');
      await page.getByLabel('아이디').fill('manager');
      await page.getByLabel('복구 코드').fill('FAKE-0000-CODE');
      await page.getByRole('button', { name: '확인 이메일 받기' }).click();
      await openMailLink(page, 'manager@example.org', '복구 확인 링크');
      await page.getByRole('button', { name: '복구 계속' }).click();
      await expect(page.getByText(/까지 등록해야 합니다/)).toBeVisible();
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 복구 시간 경고 대화상자`, async ({ page }) => {
      await useTheme(page, theme);
      await page.clock.install();
      await world(page, { reset: true, loggedIn: false });
      await page.goto('/recovery');
      await page.getByLabel('아이디').fill('manager');
      await page.getByLabel('복구 코드').fill('FAKE-0000-CODE');
      await page.getByRole('button', { name: '확인 이메일 받기' }).click();
      await openMailLink(page, 'manager@example.org', '복구 확인 링크');
      await page.getByRole('button', { name: '복구 계속' }).click();
      await expect(page.getByText(/까지 등록해야 합니다/)).toBeVisible();
      await page.clock.fastForward('14:00');
      await expect(dialogTitled(page, 'alertdialog', '복구 시간이 곧 끝납니다')).toBeVisible();

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 복구 완료 (새 복구 코드)`, async ({ page, context }) => {
      await useTheme(page, theme);
      await authenticator(context);
      await world(page, { reset: true, loggedIn: false });
      await page.goto('/recovery');
      await page.getByLabel('아이디').fill('manager');
      await page.getByLabel('복구 코드').fill('FAKE-0000-CODE');
      await page.getByRole('button', { name: '확인 이메일 받기' }).click();
      await openMailLink(page, 'manager@example.org', '복구 확인 링크');
      await page.getByRole('button', { name: '복구 계속' }).click();
      await page.getByLabel('패스키 이름').fill('새 휴대폰');
      await page.getByRole('button', { name: '패스키 등록' }).click();
      await expect(page.getByRole('heading', { name: '새 패스키를 등록했습니다' })).toBeVisible();
      await expect(page.getByRole('region', { name: '복구 코드를 지금 보관하세요' })).toBeVisible();

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 이메일 확인 결과`, async ({ page }) => {
      await useTheme(page, theme);
      await world(page, { reset: true, loggedIn: false });
      await page.goto('/verify-email#gone');
      await expect(page.getByText(/내 계정에서 확인 이메일을 다시 보내 주세요/)).toBeVisible();

      await expectNoViolations(page);
    });
  }

  test('좁은 화면(320px)에서 QR 코드와 로그인 기록에 가로 스크롤이 없다', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openLoggedIn(page, '/account?tab=login', { reauthenticated: true });
    await page.getByRole('button', { name: '다른 기기 추가' }).click();
    await expect(page.locator('svg[role="img"]')).toBeVisible();
    await openTab(page, '로그인 기록');
    await page.getByRole('button', { name: '로그인 기록 보기' }).click();
    await expect(page.getByText('모두 45건.')).toBeVisible();

    const overflow = await page.evaluate(
      () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
    );
    expect(overflow).toBeLessThanOrEqual(0);
  });
});

test.describe('화면 구조: 복구', () => {
  test('복구 코드 입력 화면', async ({ page }) => {
    await world(page, { reset: true, loggedIn: false });
    await page.goto('/recovery');

    await expect(page.getByRole('main')).toMatchAriaSnapshot(`
      - heading "복구 코드로 로그인" [level=1]
      - paragraph
      - textbox "아이디 (필수)"
      - textbox "복구 코드 (필수)"
      - paragraph
      - button "확인 이메일 받기"
      - status
      - heading "복구 코드가 없을 때" [level=2]
      - paragraph
      - link "로그인 화면으로"
    `);
  });
});

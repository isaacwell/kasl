import type { Page } from '@playwright/test';
import { inviteAdmin } from './admin-helpers.ts';
import {
  actionStatus,
  ADMIN,
  OUTBOX_WAIT,
  expect,
  h1,
  latestMail,
  mailCount,
  linkIn,
  menuLink,
  loginAsAdmin,
  openTab,
  reauthenticate,
  test,
} from './helpers.ts';

/*
 * 관리자 계정의 나머지 흐름을 실제 서버로 끝까지 본다:
 * 다른 기기 추가(QR의 주소를 링크로), 이메일 변경과 확인, 세션 종료, 복구 코드로 복구.
 * 첫 관리자가 아니라 초대해 만든 계정으로 본다(복구하면 그 계정의 기존 패스키와 세션이 모두 무효가 된다).
 */

/** 복구 확인 링크가 든 메일의 제목 */
const RECOVERY_CONFIRM = /복구 코드 확인/;

const liveRegion = (page: Page) => page.locator('[data-kasl-live] [role="status"]');

test('다른 기기 추가 → 새 기기에서 로그인 → 이메일 변경 확인 → 다른 세션 로그아웃', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(120_000);
  await loginAsAdmin(page, signedIn);
  const admin = await inviteAdmin(page, browser, 'device');
  const first = admin.page;

  // 다른 기기 추가: 재인증을 거쳐 한 번만 쓰는 주소를 만든다. QR 코드와 같은 주소가 글자 링크로도 있다
  await first.goto(`${ADMIN}/account?tab=login`);
  const device = first.getByRole('region', { name: '다른 기기 추가' });
  await device.getByRole('button', { name: '다른 기기 추가' }).click();
  await reauthenticate(first);
  await expect(device.getByRole('heading', { name: '새 기기에서 이 주소를 여세요' })).toBeFocused();
  await expect(device.getByRole('img', { name: /QR 코드/ })).toBeVisible();
  const url = (await device.getByRole('link', { name: /\/device#/ }).getAttribute('href')) ?? '';
  expect(url).toMatch(/^http:\/\/localhost:\d+\/.*device#.+/);

  // 새 기기: 로그인하지 않은 다른 브라우저에서 그 주소로 패스키를 하나 더 등록한다
  const phoneContext = await browser.newContext({ locale: 'ko-KR' });
  await phoneContext.credentials.install();
  const phone = await phoneContext.newPage();
  await phone.goto(url);
  await expect(h1(phone, '패스키 등록')).toBeVisible();
  await expect.poll(() => new URL(phone.url()).hash).toBe('');
  await phone.getByLabel('패스키 이름').fill('새 휴대폰');
  await phone.getByRole('button', { name: '패스키 등록' }).click();
  await expect(phone.getByRole('heading', { name: '패스키를 등록했습니다' })).toBeVisible();
  // 기기 추가는 복구 코드를 새로 주지 않는다
  await expect(phone.getByRole('region', { name: '복구 코드를 지금 보관하세요' })).toHaveCount(0);
  // 같은 주소는 다시 쓸 수 없다
  const again = await browser.newContext({ locale: 'ko-KR' });
  const reused = await again.newPage();
  await reused.goto(url);
  await expect(reused.getByRole('main')).toContainText('사용할 수 없는 링크');
  await again.close();

  // 새 기기의 패스키로 로그인한다
  await phone.getByRole('link', { name: '로그인 화면으로' }).click();
  await phone.getByRole('button', { name: '패스키로 로그인' }).click();
  await expect(h1(phone, '대시보드')).toBeVisible();

  // 처음 기기: 목록에 새 패스키가 보인다
  await device.getByRole('button', { name: '닫기' }).click();
  const passkeys = first.getByRole('region', { name: '패스키' });
  await expect(passkeys.getByRole('heading', { name: /새 휴대폰/ })).toBeVisible();
  await expect(passkeys.getByRole('listitem')).toHaveCount(2);

  // 이메일 변경: 새 주소로 간 메일의 링크를 눌러야 바뀐다
  const newEmail = `new-${admin.email}`;
  const info = first.getByRole('region', { name: '내 정보' });
  const change = first.getByRole('region', { name: '이메일 변경' });
  await openTab(first, '내 정보');
  await change.getByRole('button', { name: '이메일 변경' }).click();
  const dialog = first.getByRole('dialog', { name: '이메일 변경' });
  await dialog.getByLabel('새 이메일 주소').fill(newEmail);
  await first.keyboard.press('Enter');
  await expect(
    actionStatus(first, `${newEmail} 주소로 확인 이메일을 보냈습니다.`),
  ).toBeInViewport();
  await expect(info).toContainText(admin.email);
  await expect(info).toContainText('확인 중인 새 주소');
  const verify = linkIn(await latestMail(newEmail));
  expect(verify).toMatch(/verify-email#/);
  // 이 탭은 대시보드에 두고, 메일의 링크는 다른 탭에서 연다. Playwright의 탭은 늘 보이는 상태라 돌아왔다는 신호(visibilitychange)가
  // 없다: 두 창을 나란히 둔 것과 같다. 이 탭은 새로 고치지 않아도 바뀐 주소를 안다
  const waiting = `${newEmail} 주소의 확인을 기다리고 있습니다`;
  await expect(change).toContainText(waiting);
  await (await menuLink(first, '대시보드')).click();
  await expect(h1(first, '대시보드')).toBeVisible();
  const mailTab = await admin.context.newPage();
  const reread = first.waitForResponse((response) => response.url().endsWith('/api/admin/auth/me'));
  await mailTab.goto(verify);
  await expect(mailTab.getByRole('heading', { name: '이메일 주소를 확인했습니다' })).toBeVisible();
  await expect.poll(() => new URL(mailTab.url()).hash).toBe('');
  await reread;
  await mailTab.getByRole('link', { name: '내 계정' }).click();
  await expect(mailTab.getByRole('region', { name: '내 정보' })).toContainText(newEmail);
  await mailTab.close();
  await first.getByRole('link', { name: '내 계정', exact: true }).click();
  await expect(h1(first, '내 계정')).toBeVisible();
  await expect(change).not.toContainText(waiting);
  await expect(info).toContainText(newEmail);
  await expect(info).not.toContainText('확인 중인 새 주소');

  // 다른 세션 모두 로그아웃: 새 기기의 세션이 서버에서 끝나고, 그 화면은 다음 요청에서 로그아웃을 알린다
  await openTab(first, '로그인 기록');
  await first.getByRole('button', { name: '다른 기기에서 모두 로그아웃' }).click();
  const confirm = first.getByRole('alertdialog');
  await confirm.getByRole('button', { name: '다른 기기에서 모두 로그아웃' }).click();
  await expect(actionStatus(first, /다른 기기 \d+개에서 로그아웃했습니다\./)).toBeVisible();
  expect((await phone.request.get('/api/admin/auth/me')).status()).toBe(401);
  expect((await first.request.get('/api/admin/auth/me')).status()).toBe(200);

  await phoneContext.close();
  await admin.context.close();
});

test('세션 종료: 서버에서 세션이 끝나면 알리고, 그 자리에서 패스키로 다시 로그인하면 화면이 그대로다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(120_000);
  await loginAsAdmin(page, signedIn);
  const admin = await inviteAdmin(page, browser, 'session');
  const screen = admin.page;
  // 화면의 타이머가 이 시계로 돌게, 화면을 열기 전에 시계를 건다
  await screen.clock.install();
  await screen.goto(`${ADMIN}/account`);
  await expect(h1(screen, '내 계정')).toBeVisible();

  // 입력 없이 15분(이 브라우저의 시계)이 지나면 화면이 로그아웃을 알린다. 그 자리에서 다시 로그인한다
  await screen.clock.fastForward('15:01');
  const ended = screen.getByRole('alertdialog', { name: '로그아웃되었습니다' });
  await expect(ended).toBeVisible();
  // 서버의 세션도 끝난 상태로 만든다(브라우저의 시계만 옮겨서는 서버의 세션이 살아 있다). 화면이 쥔 CSRF 토큰은 옛 세션의 것이다
  await admin.context.clearCookies({ name: 'KASL-SESSION' });
  const refused: string[] = [];
  screen.on('response', (response) => {
    if (response.status() === 401 && response.url().includes('/auth/login/'))
      refused.push(response.url());
  });
  await ended.getByRole('button', { name: '패스키로 다시 로그인' }).click();
  await expect(ended).toBeHidden();
  expect(refused).toEqual([]);
  await expect(h1(screen, '내 계정')).toBeVisible();
  await expect(liveRegion(screen)).toHaveText(/다시 로그인했습니다/);
  expect((await screen.request.get('/api/admin/auth/me')).status()).toBe(200);

  // 최고관리자가 그 계정을 중지하면 서버의 세션이 끝난다: 그 화면의 다음 요청은 401이다
  await page.reload();
  await expect(h1(page, `계정: ${admin.displayName}`)).toBeVisible();
  await openTab(page, '역할과 정지');
  await page.getByRole('button', { name: '계정 정지' }).click();
  const suspend = page.getByRole('dialog', { name: '계정 정지' });
  await suspend.getByLabel('사유').fill('E2E: 세션 종료 확인');
  await suspend.getByRole('button', { name: '계정 정지' }).click();
  await expect(actionStatus(page, /정지/)).toBeInViewport();
  expect((await screen.request.get('/api/admin/auth/me')).status()).toBe(401);
  // 정지된 계정의 패스키로는 다시 로그인할 수 없다
  await screen.goto(`${ADMIN}/login`);
  await screen.getByRole('button', { name: '패스키로 로그인' }).click();
  await expect(screen.getByRole('main').getByRole('alert')).toContainText('로그인하지 못했습니다.');

  await admin.context.close();
});

test('복구 코드로 복구: 코드 입력 → 메일의 링크 → 새 패스키 등록(기존 패스키 무효, 새 복구 코드) → 로그인', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(120_000);
  await loginAsAdmin(page, signedIn);
  // 옛 패스키가 든 브라우저는 로그인한 채로 둔다: 복구 뒤에 그 세션과 패스키가 무효가 되는지 본다
  const admin = await inviteAdmin(page, browser, 'recover');
  const code = admin.recoveryCodes[0] ?? '';

  // 패스키를 모두 잃은 상황: 인증기가 빈 새 브라우저
  const context = await browser.newContext({ locale: 'ko-KR' });
  await context.credentials.install();
  const entry = await context.newPage();
  await entry.goto(`${ADMIN}/login`);
  await entry.getByRole('link', { name: '복구 코드로 로그인' }).click();
  await expect(h1(entry, '복구 코드로 로그인')).toBeVisible();

  // 틀린 코드도 같은 화면을 보이지만 메일은 가지 않는다(맞는 코드의 메일이 온 뒤에 센다)
  await entry.getByLabel('아이디').fill(admin.username);
  await entry.getByLabel('복구 코드').fill('ZZZZ-0000-ZZZZ');
  await entry.keyboard.press('Enter');
  await expect(entry.getByRole('heading', { name: '이메일을 확인하세요' })).toBeVisible();

  // 맞는 코드: 확인 링크가 메일로 온다. 링크를 여는 것만으로는 진행하지 않는다
  await entry.goto(`${ADMIN}/login`);
  await entry.getByRole('link', { name: '복구 코드로 로그인' }).click();
  await entry.getByLabel('아이디').fill(admin.username);
  await entry.getByLabel('복구 코드').fill(code);
  await entry.keyboard.press('Enter');
  await expect(entry.getByRole('heading', { name: '이메일을 확인하세요' })).toBeVisible();
  const link = linkIn(await latestMail(admin.email, RECOVERY_CONFIRM));
  // 앞서 틀린 코드로도 메일이 갔다면 이것보다 먼저 왔다
  expect(await mailCount(admin.email, RECOVERY_CONFIRM)).toBe(1);
  expect(link).toMatch(/recovery#/);
  // 메일을 기다리던 그 탭에 링크를 붙여 넣으면 주소의 # 뒤만 바뀐다(화면을 새로 받지 않는다). 그때도 토큰을 읽는다
  await entry.goto(link);
  await expect(entry.getByRole('button', { name: '복구 계속' })).toBeVisible();
  await expect.poll(() => new URL(entry.url()).hash).toBe('');
  // 메일의 링크는 새 탭에서 열린다(코드를 넣은 그 브라우저여야 한다)
  const lost = await context.newPage();
  await lost.goto(link);
  await expect(h1(lost, '복구 코드로 로그인')).toBeVisible();
  await expect.poll(() => new URL(lost.url()).hash).toBe('');
  await lost.getByRole('button', { name: '복구 계속' }).click();
  await expect(lost.getByRole('heading', { name: '새 패스키 등록' })).toBeVisible();
  await lost.getByLabel('패스키 이름').fill('새 휴대폰');
  await lost.keyboard.press('Enter');
  await expect(lost.getByRole('heading', { name: '새 패스키를 등록했습니다' })).toBeVisible();
  // 기존 패스키와 이전 복구 코드는 무효가 되고 새 복구 코드 10개가 나온다
  await expect(lost.getByText(/기존 패스키는 모두 무효가 되었습니다/)).toBeVisible();
  const newCodes = await lost
    .getByRole('region', { name: '복구 코드를 지금 보관하세요' })
    .getByRole('listitem')
    .allInnerTexts();
  expect(newCodes).toHaveLength(10);
  expect(newCodes.filter((value) => admin.recoveryCodes.includes(value))).toEqual([]);

  // 옛 패스키로 로그인해 있던 브라우저: 세션이 끝났고 그 패스키로는 다시 로그인할 수 없다
  await admin.page.goto(`${ADMIN}/account`);
  await expect(h1(admin.page, '관리자 로그인')).toBeVisible();
  await admin.page.getByRole('button', { name: '패스키로 로그인' }).click();
  await expect(admin.page.getByRole('main').getByRole('alert')).toContainText(
    '로그인하지 못했습니다.',
  );
  await admin.context.close();

  // 새 패스키로 로그인한다. 복구 뒤의 세션에는 따로 막힌 동작이 없다
  await lost.getByRole('checkbox', { name: '복구 코드를 보관했습니다' }).check();
  await lost.getByRole('button', { name: '로그인 화면으로' }).click();
  await expect(h1(lost, '관리자 로그인')).toBeVisible();
  await lost.getByRole('button', { name: '패스키로 로그인' }).click();
  await expect(h1(lost, '대시보드')).toBeVisible();
  await lost.goto(`${ADMIN}/account?tab=login`);
  await expect(lost.getByRole('button', { name: '다른 기기 추가' })).toBeVisible();
  await expect(lost.getByRole('button', { name: '복구 코드 다시 발급' })).toBeVisible();
  await expect(lost.getByText('남은 복구 코드는 10개입니다.')).toBeVisible();
  // 본인에게 복구 알림 메일이 간다(복구 코드 사용, 기존 패스키 무효)
  await latestMail(admin.email, /복구 코드가 사용/, OUTBOX_WAIT);
  await latestMail(admin.email, /복구로 기존 패스키가 모두 무효/, OUTBOX_WAIT);
  // 쓴 확인 링크는 다시 쓸 수 없다
  const again = await context.newPage();
  await again.goto(link);
  await again.getByRole('button', { name: '복구 계속' }).click();
  await expect(again.getByText(/복구 코드 입력부터 다시 해 주세요/)).toBeVisible();

  await context.close();
});

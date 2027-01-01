import { type Locator, type Page, expect, test } from '@playwright/test';
import {
  LOCALHOST,
  SAVED_AT,
  actionStatus,
  dialogTitled,
  expectNoViolations,
  failedStatus,
  failureDialog,
  h1,
  liveRegion,
  menuLink,
  openForAxe,
  openLoggedIn,
  openTab,
  present,
  tabTo,
  useTheme,
  toLastPolicyStep,
} from './auth-helpers.ts';
import { chooseOption, optionsOf } from './select-helpers.ts';

/**
 * 정기 점검의 E2E: 대시보드의 점검 알림, 접속기록 점검, 정기 권한 점검(점검 날짜 포함), 장기 미사용 계정,
 * 이행 점검, 점검 기록 내보내기 (`styleguide/fake-review.ts`).
 * 권한 점검·장기 미사용 계정·내보내기는 재인증이 필요하다.
 */
test.use({ baseURL: LOCALHOST });

const nav = (page: Page) => page.getByRole('navigation', { name: '관리자 메뉴' });
const notices = (page: Page) => page.getByRole('region', { name: '알림', exact: true });
const main = (page: Page) => page.getByRole('main');
const alerts = (page: Page) => page.getByRole('region', { name: '할 일', exact: true });
const decision = (page: Page, name: string) =>
  page.getByRole('group', { name: `${name} 계정의 결정` });

/** 화면 밖에서(다른 관리자가 한 것처럼) 같은 세션으로 그 계정을 중지한다. 돌려주는 값은 상태 코드 */
async function suspendElsewhere(id: number): Promise<number> {
  const token = await fetch('/api/public/csrf-token');
  const account = (await (await fetch(`/api/admin/accounts/${id}`)).json()) as { version: number };
  const response = await fetch(`/api/admin/accounts/${id}/suspend`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      'X-XSRF-TOKEN': token.headers.get('X-XSRF-TOKEN') ?? '',
    },
    body: JSON.stringify({ reason: '퇴직', version: account.version }),
  });
  return response.status;
}

/** 요소의 보이는 상자. 보이지 않으면 실패한다 */
async function boxOf(locator: Locator) {
  await expect(locator).toBeVisible();
  const box = await locator.boundingBox();
  if (box === null) throw new Error('상자를 잴 수 없습니다');
  return box;
}

/** 사유 입력 대화상자에 사유를 적고 확인한다 */
async function confirmWithReason(page: Page, title: string, reason: string): Promise<void> {
  const dialog = page.getByRole('dialog', { name: title });
  await expect(dialog.getByLabel('사유')).toBeFocused();
  await page.keyboard.type(reason);
  await dialog.getByRole('button', { name: title }).click();
  await expect(dialog).toBeHidden();
}

test.describe('대시보드의 할 일', () => {
  test('필요한 점검을 한 구역에 모아 보인다. 페이지를 열 때 저절로 뜨는 창이 없다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/');

    await expect(alerts(page).getByRole('listitem')).toHaveCount(4);
    await expect(alerts(page)).toContainText('접속기록 점검');
    await expect(alerts(page)).toContainText('장기 미사용 계정 (2건)');
    await expect(alerts(page)).toContainText('기한:');
    await expect(page.getByRole('dialog')).toHaveCount(0);
    await expect(page.getByRole('alertdialog')).toHaveCount(0);
    // 대시보드 안의 목록: 예약 공개 실패, 바뀐 이미지 슬롯
    // 글의 제목을 함께 적는다
    await expect(page.getByRole('region', { name: '예약 공개 실패' }).first()).toContainText(
      '공지 "겨울 행사 안내" (7번)',
    );
    await expect(page.getByRole('region', { name: '이미지 슬롯 변경' })).toContainText('cover');
  });

  test('키보드만으로: [나중에]는 이번 로그인 동안만 숨긴다. 초점이 구역 제목으로 가고 알림 영역이 알린다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/');
    await expect(alerts(page).getByRole('listitem')).toHaveCount(4);

    await tabTo(page, alerts(page).getByRole('button', { name: '접속기록 점검 나중에' }));
    await page.keyboard.press('Enter');

    await expect(alerts(page).getByRole('listitem')).toHaveCount(3);
    await expect(alerts(page).getByRole('heading', { name: '할 일', exact: true })).toBeFocused();
    await expect(liveRegion(page)).toHaveText('접속기록 점검 알림을 이번 로그인 동안 숨겼습니다.');
    await expect(alerts(page)).toContainText('나중에 하기로 한 알림이 1개 있습니다.');
    // 다른 화면에 다녀와도, 새로 고쳐도 숨긴 채다
    await page.reload();
    await expect(alerts(page).getByRole('listitem')).toHaveCount(3);
    // 다시 로그인하면 다시 보인다
    await page.getByRole('button', { name: '로그아웃' }).click();
    await page.getByRole('button', { name: '패스키로 로그인' }).click();
    await expect(alerts(page).getByRole('listitem')).toHaveCount(4);
  });

  test('안내가 늦게 와 본문 위쪽이 늘어도 창을 내린 상태의 메뉴가 움직이지 않는다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 1280, height: 720 });
    // 점검 알림만 붙잡아 다른 안내보다 늦게 오게 한다. 맨 위의 구역이라 먼저 그린 안내 위에 끼게 된다
    let release = () => {};
    const held = new Promise<void>((resolve) => {
      release = resolve;
    });
    await page.route('**/api/admin/dashboard/review-alerts', async (route) => {
      await held;
      await route.continue();
    });
    await openLoggedIn(page, '/');
    // 다른 안내(운영자 정기 작업)는 먼저 와서 보인다
    await expect(page.getByRole('heading', { name: '운영 담당자 정기 작업' })).toBeVisible();
    // 메뉴의 아래쪽 항목을 누르려고 창을 내린 상태: 본문의 제목은 화면 위로 지나갔다
    const navTop = () =>
      nav(page).evaluate(async (element) => {
        await new Promise<void>((resolve) => {
          requestAnimationFrame(() => {
            requestAnimationFrame(() => {
              resolve();
            });
          });
        });
        return element.getBoundingClientRect().top;
      });
    await page.evaluate(() => {
      window.scrollTo(0, 400);
    });
    const before = await navTop();

    release();
    await expect(alerts(page).getByRole('listitem')).toHaveCount(4);

    // 본문의 스크롤 고정은 창을 내린다. 메뉴가 창과 함께 움직이면 누르던 링크가 포인터 밑에서 빠진다(메뉴는 붙어 있다)
    expect(Math.abs((await navTop()) - before)).toBeLessThanOrEqual(1);
  });

  test('[지금 처리]은 그 점검 화면으로 간다', async ({ page }) => {
    await openLoggedIn(page, '/');

    await alerts(page).getByRole('link', { name: '접속기록 점검 지금 처리' }).click();

    await expect(h1(page, '접속기록 점검')).toBeFocused();
    await expect(page).toHaveURL(/\/reviews\/access$/);
  });

  test('최고관리자가 아니면 점검 알림이 없고, 볼 수 있는 메뉴의 예약 공개 실패만 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/', { superAdmin: false, permissions: ['notice:VIEW'] });

    await expect(page.getByRole('region', { name: '예약 공개 실패' })).toContainText(
      '공지 "겨울 행사 안내" (7번)',
    );
    await expect(alerts(page)).toHaveCount(0);
    await expect(page.getByRole('region', { name: '이미지 슬롯 변경' })).toHaveCount(0);
  });
});

test.describe('사이트 공개 준비', () => {
  const launch = (page: Page) => page.getByRole('region', { name: '사이트 공개 준비' });

  test('차례가 있는 목록: 진행 글과 다음 할 일을 보이고, 권장이 아닌 법정 단계는 미룰 수 없다', async ({
    page,
  }) => {
    // 만 14세 미만 가입을 받아 권장 단계(아동용 안내)가 할 일로 남아 있다
    await openLoggedIn(page, '/', { childPrivacy: 'available' });

    const steps = launch(page).getByRole('list').first().getByRole('listitem');
    await expect(steps).toHaveCount(9);
    await expect(launch(page)).toContainText('9단계 가운데 6단계 완료');
    // 다음 할 일은 연락처(가짜 사이트는 처리자 이름만 있다). 글과 aria-current로 알린다
    const contacts = steps.filter({ hasText: '개인정보 처리방침에 기재하는 정보' });
    await expect(contacts).toHaveAttribute('aria-current', 'step');
    await expect(contacts).toContainText('다음 할 일');
    await expect(contacts).toContainText('법정 의무');
    await expect(contacts).toContainText('근거: 개인정보 보호법 제30조 ① 제6호');
    await expect(contacts).toContainText('법이 정한 일이라 연기할 수 없습니다.');
    await expect(contacts.getByRole('button', { name: /나중에 하기/ })).toHaveCount(0);
    // 권장 단계는 미룰 수 있다
    const recommended = steps.filter({ hasText: '아동용 개인정보 안내' });
    await expect(recommended).toContainText('권장');
    await expect(
      recommended.getByRole('button', { name: '아동용 개인정보 안내 나중에 하기' }),
    ).toBeVisible();
    // 공개 준비가 맡은 알림은 할 일에 다시 나오지 않는다
    await expect(alerts(page)).not.toContainText('시행 중인 내부 관리계획이 없습니다');
  });

  test('교육 기록이 없으면 개인정보취급자 교육이 준비 목록의 할 일이고, 기록하면 완료되어 그 뒤에는 할 일의 알림이 맡는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/', { privacyTrainings: 'none' });
    const step = launch(page).getByRole('listitem').filter({ hasText: '개인정보취급자 교육' });
    await expect(step).toContainText('법정 의무');
    await expect(step).toContainText('근거: 개인정보 보호법 제28조 ②');
    await expect(launch(page)).toContainText('8단계 가운데 5단계 완료');
    // 준비 목록이 안내하는 동안은 할 일에 같은 것을 다시 보이지 않는다
    await expect(alerts(page)).toContainText('접속기록 점검');
    await expect(alerts(page)).not.toContainText('개인정보취급자 교육');

    await step.getByRole('link', { name: '개인정보취급자 교육 하러 가기' }).click();
    await expect(h1(page, '교육 기록 추가')).toBeVisible();
    await expect(page).toHaveURL(/\/reviews\/training\/new/);
    await main(page).getByRole('checkbox').first().check();
    await main(page)
      .getByRole('textbox', { name: /^교육 내용/ })
      .fill('개인정보취급자 과정');
    await main(page).getByRole('button', { name: '교육 기록 저장' }).click();
    await expect(notices(page)).toContainText('교육 기록을 저장했습니다.');

    await nav(page).getByRole('link', { name: '대시보드' }).click();
    await expect(launch(page)).toContainText('8단계 가운데 6단계 완료');
    // 아직 교육받지 않은 다른 관리자는 이제 할 일이 알린다
    await expect(alerts(page)).toContainText('개인정보취급자 교육');
  });

  test('[나중에 하기]: 연기한 일로 옮기고 초점은 구역 제목, [다시 할 일로]로 되돌린다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/');

    await launch(page).getByRole('button', { name: '내부 관리계획 나중에 하기' }).click();

    const heading = launch(page).getByRole('heading', { name: '사이트 공개 준비', level: 2 });
    await expect(heading).toBeFocused();
    await expect(liveRegion(page)).toContainText('내부 관리계획을 연기했습니다.');
    const deferred = launch(page).getByRole('heading', { name: '연기한 일', level: 3 });
    await expect(deferred).toBeVisible();
    await expect(launch(page)).toContainText('연기한 일 1건');

    await launch(page).getByRole('button', { name: '내부 관리계획 다시 할 일로' }).click();
    await expect(heading).toBeFocused();
    await expect(deferred).toHaveCount(0);
  });

  test('남은 단계가 내부 관리계획뿐일 때 생략함으로 기록하면 구역이 사라지고 초점은 화면 제목으로 간다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/', { policyReady: 'settings' });
    await launch(page).getByRole('button', { name: '내부 관리계획 생략함으로 기록' }).click();
    const dialog = dialogTitled(page, 'dialog', '내부 관리계획을 생략함으로 기록');
    await dialog.getByRole('radio', { name: '단체' }).check();
    await dialog.getByRole('checkbox', { name: /1만 명 미만입니다/ }).check();
    await dialog.getByRole('button', { name: '생략함으로 기록', exact: true }).click();
    await expect(dialog).toHaveCount(0);
    await expect(launch(page)).toHaveCount(0);
    await expect(page.getByRole('heading', { level: 1 })).toBeFocused();
  });

  test('내부 관리계획 [생략함으로 기록]: 대화상자로 묻고, Esc로 닫으면 여는 버튼으로, 기록하면 구역 제목으로 초점이 간다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/');
    const opener = launch(page).getByRole('button', { name: '내부 관리계획 생략함으로 기록' });
    await opener.click();
    const dialog = dialogTitled(page, 'dialog', '내부 관리계획을 생략함으로 기록');
    await expect(dialog.getByRole('radio', { name: '소상공인' })).toBeFocused();
    await page.keyboard.press('Escape');
    await expect(dialog).toHaveCount(0);
    await expect(opener).toBeFocused();
    // 고른 값이 있으면 [취소]는 먼저 묻는다. 버린 값은 다음에 열 때 남지 않는다
    await opener.click();
    await dialog.getByRole('radio', { name: '단체' }).check();
    await dialog.getByRole('button', { name: '취소' }).click();
    await dialog.getByRole('button', { name: '저장하지 않고 닫기' }).click();
    await expect(opener).toBeFocused();
    await opener.click();
    await expect(dialog.getByRole('radio', { name: '단체' })).not.toBeChecked();

    await dialog.getByRole('radio', { name: '단체' }).check();
    await dialog.getByRole('checkbox', { name: /1만 명 미만입니다/ }).check();
    await dialog.getByRole('button', { name: '생략함으로 기록', exact: true }).click();
    await expect(dialog).toHaveCount(0);
    const heading = launch(page).getByRole('heading', { name: '사이트 공개 준비', level: 2 });
    await expect(heading).toBeFocused();
    // 취소해도 버튼이 사라지므로 초점은 구역 제목이다
    await launch(page)
      .getByRole('button', { name: /생략 기록 취소/ })
      .click();
    await expect(opener).toBeVisible();
    await expect(heading).toBeFocused();
  });

  for (const theme of ['light', 'dark'] as const) {
    test(`내부 관리계획 [생략함으로 기록] 대화상자(320px, ${theme}): 가로로 넘치지 않고 axe 위반이 없다`, async ({
      page,
    }) => {
      await page.setViewportSize({ width: 320, height: 800 });
      await useTheme(page, theme);
      await openForAxe(page, '/');
      await launch(page).getByRole('button', { name: '내부 관리계획 생략함으로 기록' }).click();
      const dialog = dialogTitled(page, 'dialog', '내부 관리계획을 생략함으로 기록');
      await expect(dialog).toBeVisible();
      expect(
        await dialog.evaluate((element) => element.scrollWidth - element.clientWidth),
      ).toBeLessThanOrEqual(0);
      await expectNoViolations(page);
    });
  }

  test('넓은 화면(1280px): [하러 가기]는 단계 이름과 같은 줄에서 이유보다 위에 있고, 그 단계의 이유로 설명된다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 1280, height: 800 });
    await openLoggedIn(page, '/');
    const steps = launch(page).getByRole('list').first().getByRole('listitem');
    const contacts = steps.filter({ hasText: '개인정보 처리방침에 기재하는 정보' });
    await expect(contacts).toHaveAttribute('aria-current', 'step');
    const go = contacts.getByRole('link', { name: '개인정보 처리방침에 기재하는 정보 하러 가기' });
    const title = contacts.locator('p').first();
    const reason = contacts.locator('p').nth(1);
    const goBox = await boxOf(go);
    const titleBox = await boxOf(title);
    const reasonBox = await boxOf(reason);
    // 세로 범위가 겹치면 같은 줄이다
    expect(goBox.y).toBeLessThan(titleBox.y + titleBox.height);
    expect(goBox.y + goBox.height).toBeGreaterThan(titleBox.y);
    expect(goBox.y + goBox.height).toBeLessThanOrEqual(reasonBox.y);
    // 버튼이 이유보다 먼저 읽히므로 첫 조작 요소가 이유를 설명으로 가진다
    const described = await go.evaluate((element) =>
      (element.getAttribute('aria-describedby') ?? '')
        .split(' ')
        .map((id) => document.getElementById(id)?.textContent ?? '')
        .join(' '),
    );
    expect(described).toBe(await reason.textContent());
    expect(described).toContain('처리방침에는 개인정보 보호책임자의 성명');
    // 둘째 조작 요소에는 설명을 겹쳐 잇지 않는다
    const plan = steps.filter({ hasText: '내부 관리계획' });
    await expect(plan.getByRole('link', { name: '내부 관리계획 하러 가기' })).toHaveAttribute(
      'aria-describedby',
      /.+/,
    );
    await expect(
      plan.getByRole('button', { name: '내부 관리계획 나중에 하기' }),
    ).not.toHaveAttribute('aria-describedby');
  });

  test('axe: 공개 준비가 있는 대시보드', async ({ page }) => {
    await openForAxe(page, '/');
    await expect(launch(page).getByRole('listitem').first()).toBeVisible();
    await expectNoViolations(page);
  });
});

test.describe('사이트 공개 준비 따라가기', () => {
  const launch = (page: Page) => page.getByRole('region', { name: '사이트 공개 준비' });
  const trail = (page: Page) => page.getByRole('region', { name: '사이트 공개 준비 따라가기' });
  const officer = (page: Page) => page.getByRole('group', { name: /^개인정보 보호책임자/ });
  const saveContacts = (page: Page) =>
    page.getByRole('button', { name: '개인정보 처리방침에 기재하는 정보 저장' }).click();

  test('[하러 가기] → 들어간 화면 위의 막대 → 저장하면 "마쳤습니다"와 다음 할 일 → 다음 화면, 대시보드로 돌아오면 끝난다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/');
    await launch(page)
      .getByRole('link', { name: '개인정보 처리방침에 기재하는 정보 하러 가기' })
      .click();

    // 들어간 화면 위, 알림 영역 아래에 막대가 있다. 지금 하는 일과 차례를 글로 보인다
    await expect(page).toHaveURL(/\/site-settings\?tab=privacy#kasl-policy-contacts$/);
    await expect(trail(page)).toContainText('사이트 공개 준비 3/8단계');
    await expect(trail(page)).toContainText('지금 하는 일: 개인정보 처리방침에 기재하는 정보');
    await expect(trail(page)).toHaveAttribute('data-kasl-launch-trail', 'following');
    await expect(trail(page).getByRole('link', { name: '다음 할 일' })).toHaveCount(0);

    // 법정 최소만 채워 저장해도 이 단계를 마친다. 다음 할 일은 내부 관리계획이다
    await officer(page).getByRole('textbox', { name: '성명' }).fill('김하늘');
    await officer(page).getByRole('textbox', { name: '전화번호' }).fill('02-0000-0000');
    await saveContacts(page);
    await expect(actionStatus(page, SAVED_AT)).toBeVisible();
    await expect(trail(page)).toHaveAttribute('data-kasl-launch-trail', 'finished');
    await expect(trail(page)).toContainText('개인정보 처리방침에 기재하는 정보를 마쳤습니다.');
    // 바뀐 막대는 한 번 읽힌다(초점은 저장 버튼에 남는다)
    await expect(liveRegion(page)).toContainText(
      '개인정보 처리방침에 기재하는 정보를 마쳤습니다. 다음 할 일: 내부 관리계획으로 가기',
    );
    await expect(
      page.getByRole('button', { name: '개인정보 처리방침에 기재하는 정보 저장' }),
    ).toBeFocused();
    // 더 적으면 좋은 것은 할 일이 아니라 상태 줄이 선택이라고 알린다
    await expect(
      main(page).getByText(
        '필수 항목은 모두 입력했습니다. 담당부서 이름, 이메일까지 입력하면 더 좋습니다(선택).',
      ),
    ).toBeVisible();
    // 저장 버튼 곁의 상태 줄에도 막대와 같은 링크가 있다
    const nextName = '다음 할 일: 내부 관리계획으로 가기';
    const statusNext = main(page).locator(
      '[data-kasl-action-status="done"] ~ [data-kasl-launch-trail-next]',
    );
    await expect(statusNext).toHaveText(nextName);
    const trailNext = trail(page).getByRole('link', { name: nextName });
    const statusLink = statusNext.getByRole('link', { name: nextName });
    expect(await statusLink.getAttribute('href')).toBe(await trailNext.getAttribute('href'));

    // 다음 할 일은 다른 화면이다
    await statusLink.click();
    await expect(h1(page, /^내부 관리계획$/)).toBeVisible();
    await expect(trail(page)).toContainText('사이트 공개 준비 8/8단계');
    await expect(trail(page)).toContainText('지금 하는 일: 내부 관리계획');

    // [준비 목록으로]는 대시보드이고, 대시보드를 열면 따라가기가 끝난다. 마친 단계는 완료다
    await trail(page).getByRole('link', { name: '준비 목록으로' }).click();
    await expect(page).toHaveURL(/:\d+\/$/);
    await expect(launch(page)).toBeVisible();
    await expect(trail(page)).toHaveCount(0);
    await expect(launch(page)).toContainText('8단계 가운데 7단계 완료');
    await page.goto('/policy-documents');
    await expect(h1(page, /^개인정보 처리방침$/)).toBeVisible();
    await expect(trail(page)).toHaveCount(0);
  });

  test('도우미로 시작하면 열거나 임시 저장해서는 마친 것이 아니고, 초안을 만들어 [작성 필요]를 모두 채워야 마친다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/', { policies: 'empty', policyReady: 'all' });
    await launch(page).getByRole('link', { name: '개인정보 처리방침 초안 하러 가기' }).click();
    await page.getByRole('link', { name: '개인정보 처리방침: 초안 작성 도우미로 시작' }).click();
    await expect(h1(page, '개인정보 처리방침 초안 작성 도우미')).toBeVisible();
    await expect(trail(page)).toHaveAttribute('data-kasl-launch-trail', 'following');
    await page.getByRole('button', { name: '임시 저장' }).click();
    await expect(actionStatus(page, /답변을 저장했습니다/)).toBeVisible();
    await expect(trail(page)).toHaveAttribute('data-kasl-launch-trail', 'following');

    await toLastPolicyStep(page);
    await page.getByRole('button', { name: '저장하고 초안 만들기' }).click();
    await expect(h1(page, '개인정보 처리방침 버전 1')).toBeVisible();
    await expect(main(page).getByText(/^\[작성 필요\] \d+곳 남음$/)).toBeVisible();
    await expect(trail(page)).toHaveAttribute('data-kasl-launch-trail', 'following');

    await page.getByRole('textbox', { name: '본문' }).click();
    await page.keyboard.press('ControlOrMeta+A');
    await page.keyboard.type('문의에 답하려고 이름과 이메일을 처리합니다.');
    await page.getByRole('button', { name: '저장', exact: true }).click();
    await expect(trail(page)).toHaveAttribute('data-kasl-launch-trail', 'finished');
    await expect(trail(page)).toContainText('개인정보 처리방침 초안을 마쳤습니다.');
  });

  test('빈 화면으로 시작한 초안은 마친 것이 아니다: 편집기와 도우미에서 막대가 계속 하는 일로 보이고, 답을 넣으면 남은 [작성 필요]를 목록이 센다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/', { policies: 'empty', policyReady: 'all' });
    await launch(page).getByRole('link', { name: '개인정보 처리방침 초안 하러 가기' }).click();
    await page.getByRole('button', { name: '개인정보 처리방침: 빈 화면으로 시작' }).click();
    await expect(h1(page, '개인정보 처리방침 버전 1')).toBeVisible();
    await expect(trail(page)).toContainText('지금 하는 일: 개인정보 처리방침 초안');
    await main(page).getByRole('link', { name: '초안 작성 도우미' }).click();
    await expect(h1(page, '개인정보 처리방침 초안 작성 도우미')).toBeVisible();
    await expect(trail(page)).toHaveAttribute('data-kasl-launch-trail', 'following');
    await expect(trail(page)).not.toContainText('마쳤습니다');

    await toLastPolicyStep(page);
    await page.getByRole('button', { name: '저장하고 초안에 반영' }).click();
    await expect(h1(page, '개인정보 처리방침 버전 1')).toBeVisible();
    await expect(main(page).getByText(/^\[작성 필요\] \d+곳 남음$/)).toBeVisible();
    await expect(trail(page)).toHaveAttribute('data-kasl-launch-trail', 'following');
    await trail(page).getByRole('link', { name: '준비 목록으로' }).click();
    await expect(
      launch(page).getByRole('listitem').filter({ hasText: '개인정보 처리방침 초안' }).first(),
    ).toContainText(/\[작성 필요\] \d+곳 남음/);
  });

  test('[이 안내 닫기]로 끝내고, 따라가지 않을 때는 다른 화면에서 준비 목록을 묻지 않는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/');
    await launch(page).getByRole('link', { name: '내부 관리계획 하러 가기' }).click();
    await expect(trail(page)).toContainText('지금 하는 일: 내부 관리계획');
    await trail(page).getByRole('button', { name: '이 안내 닫기' }).click();
    await expect(trail(page)).toHaveCount(0);
    // 막대와 함께 버튼이 사라지므로 초점은 화면 제목이다
    await expect(h1(page, /^내부 관리계획$/)).toBeFocused();

    const asked: string[] = [];
    page.on('request', (request) => {
      if (request.url().includes('/api/admin/dashboard/launch-checklist'))
        asked.push(request.url());
    });
    await page.reload();
    await expect(h1(page, /^내부 관리계획$/)).toBeVisible();
    await expect(trail(page)).toHaveCount(0);
    expect(asked).toEqual([]);
  });

  for (const theme of ['light', 'dark', 'forced-colors'] as const) {
    test(`axe (${theme}): 따라가는 막대와 마친 막대`, async ({ page }) => {
      if (theme === 'forced-colors') await page.emulateMedia({ forcedColors: 'active' });
      else await useTheme(page, theme);
      await openLoggedIn(page, '/');
      await launch(page)
        .getByRole('link', { name: '개인정보 처리방침에 기재하는 정보 하러 가기' })
        .click();
      await expect(trail(page)).toHaveAttribute('data-kasl-launch-trail', 'following');
      await expectNoViolations(page);

      await officer(page).getByRole('textbox', { name: '성명' }).fill('김하늘');
      await officer(page).getByRole('textbox', { name: '전화번호' }).fill('02-0000-0000');
      await saveContacts(page);
      await expect(trail(page)).toHaveAttribute('data-kasl-launch-trail', 'finished');
      await expectNoViolations(page);
    });
  }

  test('좁은 화면(320px): 공개 준비 구역과 막대에 가로 스크롤이 없고 위반이 없다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    const overflow = () =>
      page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      );
    await openLoggedIn(page, '/');
    await expect(launch(page).getByRole('listitem').first()).toBeVisible();
    expect(await overflow()).toBeLessThanOrEqual(0);
    // 좁으면 버튼 줄이 단계 이름 아래로 내려간다
    const contacts = launch(page)
      .getByRole('list')
      .first()
      .getByRole('listitem')
      .filter({ hasText: '개인정보 처리방침에 기재하는 정보' });
    const titleBox = await boxOf(contacts.locator('p').first());
    const goBox = await boxOf(
      contacts.getByRole('link', { name: '개인정보 처리방침에 기재하는 정보 하러 가기' }),
    );
    expect(goBox.y).toBeGreaterThanOrEqual(titleBox.y + titleBox.height);
    await expectNoViolations(page);

    await launch(page)
      .getByRole('link', { name: '개인정보 처리방침에 기재하는 정보 하러 가기' })
      .click();
    await expect(trail(page)).toBeVisible();
    expect(await overflow()).toBeLessThanOrEqual(0);
    await expectNoViolations(page);
  });
});

test.describe('접속기록 점검', () => {
  test('메뉴 → 점검 → 접속기록 점검: 요약을 보고 의견을 저장하면 알리고 대시보드의 알림이 사라진다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/');
    await (await menuLink(page, '정기 점검')).click();
    await expect(h1(page, '정기 점검')).toBeFocused();
    await main(page).getByRole('link', { name: '접속기록 점검' }).click();
    await expect(h1(page, '접속기록 점검')).toBeFocused();
    await expect(page).toHaveTitle('접속기록 점검 - 데모문화재단');

    const counts = page.getByRole('table', { name: /이상 징후 종류별 건수/ });
    await expect(counts.getByRole('row').filter({ hasText: '근무 시간 외 로그인' })).toContainText(
      '2건',
    );
    await openTab(page, '로그인 이상 징후');
    await expect(page.getByRole('table', { name: '해외 IP' })).toContainText('2001:db8:77::5');
    await openTab(page, '개인정보 처리 이상 징후');
    await expect(page.getByRole('region', { name: '해당하는 기록이 없는 목록' })).toContainText(
      '대량 조회',
    );
    await openTab(page, '요약과 점검 저장');
    await expect(main(page)).toContainText(
      '이 기간의 조치: IP 차단 2건, 권한 변경 1건, 계정 정지 0건',
    );

    // 의견 없이 저장하면 칸 옆에 알리고 초점을 옮긴다
    await page.getByRole('button', { name: '점검 저장' }).click();
    const opinion = page.getByRole('textbox', { name: '의견 (필수)' });
    await expect(opinion).toBeFocused();
    await expect(opinion).toHaveAccessibleDescription(/의견을 입력해 주세요/);
    await page.keyboard.type('근무 시간 외 로그인은 행사 준비로 확인함. 그 밖에 이상 없음.');
    await page.getByRole('checkbox', { name: '서버 접속기록을 운영 보고로 확인했습니다' }).check();
    await page.getByRole('button', { name: '점검 저장' }).click();

    await expect(actionStatus(page, '접속기록 점검을 저장했습니다.')).toBeInViewport();
    // 지난달까지 모두 점검했다: 저장 폼 대신 다음에 점검할 날과 방금 저장한 점검이 보인다
    await expect(opinion).toHaveCount(0);
    await expect(
      main(page).getByRole('heading', { name: '지금 점검할 접속기록이 없습니다' }),
    ).toBeFocused();
    const records = page.getByRole('table', { name: /최근 접속기록 점검/ });
    await expect(records.getByRole('row')).toHaveCount(2);
    await expect(records).toContainText('김관리 (최고관리자)');
    await expect(records).toContainText('그 밖에 이상 없음.');

    await (await menuLink(page, '대시보드')).click();
    await expect(alerts(page).getByRole('listitem')).toHaveCount(3);
    await expect(alerts(page)).not.toContainText('접속기록(관리자가 로그인하고');
  });

  for (const [status, reason] of [
    [409, '현재 상태에서는 할 수 없는 작업입니다.'],
    [500, '서버에서 문제가 생겼습니다.'],
  ] as const) {
    test(`화면 아래에서 저장했는데 서버가 거절하면(${status}) 이유가 버튼 아래 상태 줄에 보이고 창과 초점은 그대로다`, async ({
      page,
    }) => {
      await openLoggedIn(page, '/reviews/access');
      await expect(h1(page, '접속기록 점검')).toBeVisible();
      await page.route('**/api/admin/reviews/access', (route) =>
        route.request().method() === 'POST'
          ? route.fulfill({
              status,
              contentType: 'application/problem+json',
              body: JSON.stringify({ status, title: 'x' }),
            })
          : route.continue(),
      );
      await page.getByRole('textbox', { name: '의견 (필수)' }).fill('이상 없음.');
      await page
        .getByRole('checkbox', { name: '서버 접속기록을 운영 보고로 확인했습니다' })
        .check();
      const save = page.getByRole('button', { name: '점검 저장' });
      // 상태 줄까지 창 안에 들게 둔다(줄이 창 밖일 때만 보일 만큼 움직인다)
      await save.evaluate((element) => {
        element.scrollIntoView({ block: 'center' });
      });
      const before = await page.evaluate(() => window.scrollY);
      await save.click();

      await expect(failedStatus(page, reason)).toBeInViewport();
      await expect(failureDialog(page)).toHaveCount(0);
      await expect(notices(page)).toHaveCount(0);
      await expect(save).toBeFocused();
      expect(await page.evaluate(() => window.scrollY)).toBe(before);
    });
  }

  test('키보드만으로: [이 IP 차단]은 재인증을 거쳐 차단 규칙을 넣고, 닫히면 초점이 버튼으로 돌아온다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/reviews/access?tab=logins');
    const block = page.getByRole('button', { name: '이 IP 차단: 2001:db8:77::5' }).first();

    await tabTo(page, block);
    await page.keyboard.press('Enter');
    const dialog = page.getByRole('dialog', { name: 'IP 차단' });
    await expect(dialog.getByRole('textbox', { name: '사유 (필수)' })).toBeFocused();
    await page.keyboard.type('로그인 실패 반복');
    await dialog.getByRole('button', { name: '이 IP 차단' }).click();
    // 차단은 재인증이 필요하다
    const reauth = page.getByRole('dialog', { name: '본인 확인이 필요합니다' });
    await expect(reauth.getByRole('button', { name: '패스키로 인증' })).toBeFocused();
    await page.keyboard.press('Enter');

    await expect(notices(page)).toContainText('2001:db8:77::5를 차단했습니다.');
    await expect(dialog).toBeHidden();
    await expect(main(page)).toContainText('이 기간의 조치: IP 차단 3건');
    await page.goto('/access-rules');
    await expect(page.getByRole('table', { name: /IP 규칙/ })).toContainText('2001:db8:77::5');
  });

  test('지금 접속한 IP를 차단하려 하면(409) 대화상자에 서버의 글을 보이고 저장하지 않는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/reviews/access?tab=ips', { reauthenticated: true });

    await page.getByRole('button', { name: '이 IP 차단: 203.0.113.10' }).first().click();
    const dialog = page.getByRole('dialog', { name: 'IP 차단' });
    await dialog.getByRole('textbox', { name: '사유 (필수)' }).fill('시험');
    await dialog.getByRole('button', { name: '이 IP 차단' }).click();

    await expect(dialog.getByRole('alert')).toContainText(
      '지금 접속한 IP(203.0.113.10)가 차단되어 관리자 화면에 들어올 수 없게 됩니다. 저장하지 않았습니다.',
    );
    await expect(dialog.getByRole('textbox', { name: '사유 (필수)' })).toHaveValue('시험');
  });

  test('기간을 날짜로 바꾸면 주소에 남고, 끝이 시작보다 앞이면 알린다', async ({ page }) => {
    await openLoggedIn(page, '/reviews/access');
    const form = page.getByRole('search', { name: '점검 기간 변경' });

    // 기본 시작(30일 전)과 같은 날이면 값이 바뀌지 않아 고친 것으로 치지 않는다. 먼저 비운다
    await form.getByLabel('시작 날짜').fill('');
    await form.getByLabel('시작 날짜').fill('2026-11-10');
    await form.getByLabel('끝 날짜').fill('2026-11-01');
    await form.getByRole('button', { name: '적용' }).click();
    await expect(form.getByLabel('끝 날짜')).toBeFocused();
    await expect(page).toHaveURL(/\/reviews\/access$/);

    await form.getByLabel('끝 날짜').fill('2026-11-20');
    await form.getByRole('button', { name: '적용' }).click();
    await expect(page).toHaveURL(/from=2026-11-10&to=2026-11-20$/);
    await expect(main(page)).toContainText('점검 기간: 2026. 11. 10. 오전 12:00부터');
  });
});

test.describe('정기 권한 점검', () => {
  test('키보드만으로: 재인증 → 결정이 빠진 계정을 알림 → 모두 정해 저장 → 결과 표', async ({
    page,
  }) => {
    await openLoggedIn(page, '/reviews');
    await main(page).getByRole('link', { name: '정기 권한 점검' }).click();
    const reauth = page.getByRole('dialog', { name: '본인 확인이 필요합니다' });
    await expect(reauth.getByRole('button', { name: '패스키로 인증' })).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(h1(page, '정기 권한 점검')).toBeVisible();
    await expect(main(page)).toContainText('이미 정지된 계정 1개는 대상이 아닙니다.');
    await expect(page.getByRole('group', { name: /계정의 결정$/ })).toHaveCount(5);

    // 자기 계정은 권한 변경과 중지를 고를 수 없다
    await expect(decision(page, '김관리').getByRole('radio', { name: '정지' })).toBeDisabled();

    // 한 계정만 정하고 저장: 빠진 계정을 그 칸 옆에 알리고 첫 오류로 초점이 간다
    await tabTo(page, decision(page, '김관리').getByRole('radio', { name: '유지' }));
    await page.keyboard.press('Space');
    await decision(page, '김관리').getByRole('textbox', { name: '사유 (필수)' }).focus();
    await page.keyboard.type('최고관리자 유지');
    await page.getByRole('button', { name: '점검 저장' }).click();
    await expect(page.locator('[data-kasl-live] [role="alert"]')).toHaveText(
      /입력한 내용에 오류가 4개 있습니다/,
    );
    await expect(page.getByText('유지, 권한 변경, 정지 가운데 하나를 선택해 주세요.')).toHaveCount(
      4,
    );
    await expect(decision(page, '박행사').getByRole('radio', { name: '유지' })).toBeFocused();

    for (const name of ['박행사', '이글쓴', '한잠김']) {
      await decision(page, name).getByRole('radio', { name: '유지' }).check();
      await decision(page, name).getByRole('textbox', { name: '사유 (필수)' }).fill('업무 계속');
    }
    await decision(page, '정임시').getByRole('radio', { name: '권한 변경' }).check();
    await chooseOption(
      decision(page, '정임시').getByRole('combobox', { name: '변경할 역할 (필수)' }),
      { label: '행사 담당' },
    );
    await decision(page, '정임시')
      .getByRole('textbox', { name: '사유 (필수)' })
      .fill('행사 지원으로 이동');
    await page.getByRole('button', { name: '점검 저장' }).click();

    await expect(notices(page)).toContainText(
      '정기 권한 점검을 저장했습니다. 유지 4개, 권한 변경 1개, 정지 0개.',
    );
    const done = page.getByRole('table', { name: /저장한 계정별 결정/ });
    await expect(done.getByRole('row').filter({ hasText: '정임시' })).toContainText(
      '권한 변경 → 행사 담당',
    );
    // 권한 변경이 계정에 적용됐다
    await page.goto('/accounts/5');
    await expect(main(page)).toContainText('행사 담당');
  });

  test('거부되면(그사이 다른 관리자가 계정을 중지) 아무것도 저장되지 않고 입력이 남는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/reviews/accounts', { reauthenticated: true });
    for (const name of ['김관리', '박행사', '이글쓴', '한잠김']) {
      await decision(page, name).getByRole('radio', { name: '유지' }).check();
      await decision(page, name).getByRole('textbox', { name: '사유 (필수)' }).fill('업무 계속');
    }
    await decision(page, '정임시').getByRole('radio', { name: '권한 변경' }).check();
    await chooseOption(
      decision(page, '정임시').getByRole('combobox', { name: '변경할 역할 (필수)' }),
      { label: '행사 담당' },
    );
    await decision(page, '정임시').getByRole('textbox', { name: '사유 (필수)' }).fill('이동');
    // 그사이 다른 관리자가 이글쓴 계정을 중지했다
    expect(await page.evaluate(suspendElsewhere, 2)).toBe(200);

    await page.getByRole('button', { name: '점검 저장' }).click();

    await expect(main(page).getByRole('alert')).toContainText(
      '없는 계정이거나 정지된 계정이 들어 있습니다. 화면을 새로 고쳐 최신 내용을 확인한 뒤 다시 시도해 주세요.',
    );
    await expect(
      decision(page, '정임시').getByRole('textbox', { name: '사유 (필수)' }),
    ).toHaveValue('이동');
    // 권한 변경이 적용되지 않았다
    const account = await page.request.get('/api/admin/accounts/5');
    expect(((await account.json()) as { roleName: string }).roleName).toBe('콘텐츠 담당자');
  });

  test('점검 날짜: 날짜마다 [월][일]을 고르고(2월은 28일까지), 저장하면 새 날짜가 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/reviews/accounts', { reauthenticated: true });
    await expect(main(page)).toContainText('해마다 3월 1일, 9월 1일에 점검 알림이 표시됩니다.');

    await page.getByRole('button', { name: '점검 날짜 변경' }).click();
    const form = page.getByRole('form', { name: '점검 날짜 변경' });
    await expect(form.getByRole('textbox', { name: /점검 날짜/ })).toHaveCount(0);
    const first = form.getByRole('group', { name: '날짜 1' });
    const second = form.getByRole('group', { name: '날짜 2' });
    await expect(first.getByRole('combobox', { name: '월' })).toBeFocused();
    await chooseOption(first.getByRole('combobox', { name: '월' }), '2');
    await expect(optionsOf(first.getByRole('combobox', { name: '일' }))).toHaveCount(28);
    await chooseOption(first.getByRole('combobox', { name: '월' }), '4');
    await chooseOption(second.getByRole('combobox', { name: '월' }), '10');
    await expectNoViolations(page);

    await form.getByRole('textbox', { name: '사유 (필수)' }).fill('회계 연도에 맞춤');
    await form.getByRole('button', { name: '날짜 저장' }).click();

    await expect(actionStatus(page, '점검 날짜를 저장했습니다.')).toBeInViewport();
    await expect(main(page)).toContainText('해마다 4월 1일, 10월 1일에 점검 알림이 표시됩니다.');
    await expect(main(page)).toContainText('기본 날짜는 3월 1일, 9월 1일입니다.');
  });
});

test.describe('장기 미사용 계정', () => {
  test('키보드만으로: 유지는 사유를 남기고 목록에서 빠진다. 중지하면 계정이 중지된다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/reviews/dormant-accounts', { reauthenticated: true });
    const table = page.getByRole('table', { name: /안내 대상 계정/ });
    await expect(table.getByRole('row')).toHaveCount(3);
    await expect(table.getByRole('row').filter({ hasText: '박행사' })).toContainText('설정 미완료');
    await expect(table.getByRole('row').filter({ hasText: '정임시' })).toContainText('장기 미사용');

    await tabTo(page, table.getByRole('button', { name: '정임시 관리' }));
    await page.keyboard.press('Enter');
    await page.keyboard.press('Enter');
    await confirmWithReason(page, '유지', '휴직 중, 내년 복귀');
    await expect(notices(page)).toContainText('정임시 계정을 유지합니다.');
    await expect(table.getByRole('row')).toHaveCount(2);

    await table.getByRole('button', { name: '박행사 관리' }).click();
    await page.getByRole('menuitem', { name: '계정 정지' }).click();
    await confirmWithReason(page, '계정 정지', '초대 미수락');
    await expect(notices(page)).toContainText('박행사 계정을 정지했습니다.');
    await expect(page.getByText('안내할 계정이 없습니다')).toBeVisible();
    // 목록이 비면 누른 버튼이 사라진다. 초점이 <body>로 떨어지지 않는다
    await expect
      .poll(() => page.evaluate(() => document.activeElement !== document.body))
      .toBe(true);
  });
});

/** 다섯 묶음을 모두 "모두 그렇습니다"로 답한다 */
async function answerAllTrue(page: Page) {
  const groups = main(page).locator('[data-kasl-plan-group]');
  await expect(groups).toHaveCount(5);
  for (const group of await groups.all()) {
    await group.getByRole('radio', { name: '모두 그렇습니다' }).check();
  }
}

test.describe('이행 점검', () => {
  test('잘못 고른 답은 [답변 삭제]로 그 묶음만 되돌린다: 키보드로 눌러도 초점이 첫 선택지로 간다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openLoggedIn(page, '/reviews/plan/new');
    const first = page.getByRole('group', { name: '사람과 권한', exact: true });
    const second = page.getByRole('group', { name: '관리자 화면 접속과 접속기록', exact: true });
    await first.getByRole('radio', { name: '그렇지 않은 것이 있습니다' }).check();
    await first.getByRole('checkbox', { name: /계정 정지와 공동 사용$/ }).check();
    await second.getByRole('radio', { name: '모두 그렇습니다' }).check();
    await expectNoViolations(page);
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(
      320,
    );

    await first.getByRole('button', { name: /^사람과 권한: .+ 답변 삭제$/ }).focus();
    await page.keyboard.press('Enter');

    await expect(first.getByRole('radio').first()).toBeFocused();
    await expect(first.getByRole('radio', { checked: true })).toHaveCount(0);
    await expect(first.getByRole('textbox')).toHaveCount(0);
    await expect(second.getByRole('radio', { name: '모두 그렇습니다' })).toBeChecked();
  });

  test('다섯 묶음만 답한다: 빈 채로 저장하면 빠진 묶음을 한 번에 알리고, 그렇지 않은 것은 고칠 방법과 기한을 받아 저장하면 상세에서 18개 호로 본다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/reviews/plan');
    await main(page).getByRole('link', { name: '이행 점검 시작' }).click();
    await expect(h1(page, '내부 관리계획 이행 점검하기')).toBeFocused();
    await page.getByRole('button', { name: '이행 점검 답변 저장' }).click();
    const errors = main(page).locator('[data-kasl-plan-errors]');
    await expect(errors).toContainText('확인할 입력란이 5개 있습니다');
    const people = page.getByRole('group', { name: '사람과 권한', exact: true });
    await expect(people.getByRole('radio').first()).toBeFocused();
    await errors.getByRole('link', { name: /^서버와 PC의 보안:/ }).click();
    const security = page.getByRole('group', { name: '서버와 PC의 보안', exact: true });
    await expect(security.getByRole('radio').first()).toBeFocused();

    await answerAllTrue(page);
    await people.getByRole('radio', { name: '그렇지 않은 것이 있습니다' }).check();
    await people.getByRole('checkbox', { name: /계정 정지와 공동 사용$/ }).check();
    await people.getByRole('textbox', { name: /^무엇이 다른가요/ }).fill('퇴직자 계정 정지가 늦음');
    await people.getByRole('textbox', { name: /^어떻게 조치할까요/ }).fill('정지 절차 문서화');
    await page.getByRole('button', { name: '이행 점검 답변 저장' }).click();
    const due = people.getByLabel(/^언제까지 조치할까요/);
    await expect(due).toBeFocused();
    await expect(due).toHaveAccessibleDescription(/언제까지 조치할지 선택해 주세요/);
    // 기한은 점검일부터 1년 안: 점검일(오늘) 그대로 둔다
    await due.fill(await page.getByLabel('점검일').inputValue());
    await page.getByRole('button', { name: '이행 점검 답변 저장' }).click();

    await expect(page).toHaveURL(/\/reviews\/plan$/);
    await expect(notices(page)).toContainText('내부 관리계획 이행 점검을 저장했습니다.');
    const records = page.getByRole('table', { name: /지난 이행 점검 최근/ });
    await expect(records.getByRole('row')).toHaveCount(2);
    await expect(records).toContainText('버전 2');
    await expect(records).toContainText('지키고 있음 17 · 미흡 1 · 해당 없음 0');
    await records.getByRole('link', { name: /이행 점검 자세히$/ }).click();

    await expect(page.getByRole('heading', { level: 1 })).toContainText('이행 점검 기록');
    const items = page.getByRole('table', { name: /항목별 결과/ });
    await expect(items.getByRole('row')).toHaveCount(19);
    await expect(items).toContainText('정지 절차 문서화');
    await expectNoViolations(page);
  });

  test('시행 중인 내부 관리계획이 없으면 묻지 않고 할 일을 안내한다', async ({ page }) => {
    await openLoggedIn(page, '/reviews/plan', { internalPlanMissing: true });
    await expect(main(page)).toContainText('시행 중인 내부 관리계획이 없습니다');
    await expect(main(page).getByRole('link', { name: '내부 관리계획으로' })).toBeVisible();
    await expect(page.getByRole('link', { name: '이행 점검 시작' })).toHaveCount(0);
    await expectNoViolations(page);
  });

  test('지난 점검에서 조치하기로 한 것의 조치: 대시보드 알림 → 기한 변경 → 조치 완료(알림이 사라짐) → 완료 취소를 덧붙이고 상세에서 이력을 본다', async ({
    page,
  }) => {
    // 대시보드·세 대화상자·상세를 한 흐름으로 보고 axe를 세 번 돌린다: 기본 제한 시간(30초)으로는 모자랄 수 있다
    test.slow();
    await openLoggedIn(page, '/reviews/plan/new');
    await answerAllTrue(page);
    const rights = page.getByRole('group', { name: '사람과 권한', exact: true });
    await rights.getByRole('radio', { name: '그렇지 않은 것이 있습니다' }).check();
    await rights.getByRole('checkbox', { name: /계정 정지와 공동 사용$/ }).check();
    await rights.getByRole('textbox', { name: /^무엇이 다른가요/ }).fill('퇴직자 계정 말소가 늦음');
    await rights.getByRole('textbox', { name: /^어떻게 조치할까요/ }).fill('말소 절차 문서화');
    const today = await page.getByLabel('점검일').inputValue();
    await rights.getByLabel(/^언제까지 조치할까요/).fill(today);
    await page.getByRole('button', { name: '이행 점검 답변 저장' }).click();
    await expect(page).toHaveURL(/\/reviews\/plan$/);
    await expect(notices(page)).toContainText('내부 관리계획 이행 점검을 저장했습니다.');

    // 기한이 14일 안이면 대시보드의 할 일에 알리고, [지금 처리]가 이 화면으로 데려온다
    await nav(page).getByRole('link', { name: '대시보드' }).click();
    await expect(alerts(page)).toContainText(
      '이행 점검에서 조치하기로 한 것 가운데 1개의 기한이 다가옵니다.',
    );
    await alerts(page)
      .getByRole('link', { name: '이행 점검에서 조치하기로 한 것 지금 처리' })
      .click();
    await expect(h1(page, '내부 관리계획 이행 점검')).toBeFocused();

    const section = page.getByRole('region', { name: '지난 이행 점검에서 조치하기로 한 것' });
    const table = section.getByRole('table');
    await expect(table).toContainText('조치 중(기한');
    // 다음 점검에서는 고쳤는지 다시 묻는다: 그렇다고 답하면 어떻게 고쳤는지를 받는다. 답하다가 뒤로 가면 확인한다
    await main(page).getByRole('link', { name: '이행 점검 시작' }).click();
    await rights.getByRole('radio', { name: '모두 그렇습니다' }).check();
    await expect(rights.getByRole('textbox', { name: /^어떻게 조치했나요/ })).toBeVisible();
    await page.goBack();
    const leave = page.getByRole('alertdialog');
    await expect(leave.getByRole('button', { name: '계속 편집' })).toBeFocused();
    await expect(page).toHaveURL(/\/reviews\/plan\/new$/);
    await leave.getByRole('button', { name: '저장하지 않고 나가기' }).click();
    await expect(page).toHaveURL(/\/reviews\/plan$/);

    // 기한 변경: 새 기한과 사유
    await section.getByRole('button', { name: /^5호 .+: 기한 변경$/ }).click();
    const change = page.getByRole('dialog', { name: '조치 기한 변경' });
    await expect(change.getByLabel(/^새 기한/)).toBeFocused();
    await expect(change).toContainText('말소 절차 문서화');
    await expectNoViolations(page);
    const later = new Date(Date.parse(`${today}T00:00:00Z`) + 30 * 24 * 60 * 60 * 1000)
      .toISOString()
      .slice(0, 10);
    await change.getByLabel(/^새 기한/).fill(later);
    await change.getByRole('textbox', { name: /^사유/ }).fill('담당자 휴직');
    await change.getByRole('button', { name: '기한 변경 기록' }).click();
    await expect(change).toBeHidden();
    await expect(actionStatus(page, '조치 기한을 변경했습니다.')).toBeVisible();
    await expect(section.getByRole('heading', { level: 2 })).toBeFocused();
    await expect(table).toContainText('(처음');

    // 조치 완료: 한 일이 비면 칸 옆에 알린다
    await section.getByRole('button', { name: /^5호 .+: 조치 완료 기록$/ }).click();
    const done = page.getByRole('dialog', { name: '조치 완료 기록' });
    await expect(done.getByLabel(/^완료일/)).toBeFocused();
    await done.getByRole('button', { name: '조치 완료 기록' }).click();
    await expect(done.getByRole('textbox', { name: /^한 일/ })).toBeFocused();
    await expect(done.getByRole('textbox', { name: /^한 일/ })).toHaveAccessibleDescription(
      /한 일을 입력해 주세요/,
    );
    await done.getByRole('textbox', { name: /^한 일/ }).fill('말소 절차를 문서로 정함');
    await done.getByRole('textbox', { name: /^증빙이 있는 곳/ }).fill('총무팀 공유 폴더');
    await done.getByRole('button', { name: '조치 완료 기록' }).click();
    await expect(done).toBeHidden();
    await expect(table).toContainText('조치 완료(');
    // 조치 완료면 대시보드의 알림이 사라진다
    await nav(page).getByRole('link', { name: '대시보드' }).click();
    await expect(alerts(page)).toContainText('접속기록 점검');
    await expect(alerts(page)).not.toContainText('이행 점검에서 조치하기로 한 것');
    await page.goBack();

    // 완료 취소: 사유만
    await section.getByRole('button', { name: /^5호 .+: 완료 취소$/ }).click();
    const reopen = page.getByRole('dialog', { name: '조치 완료 취소' });
    await expect(reopen.getByRole('textbox', { name: /^사유/ })).toBeFocused();
    await page.keyboard.type('증빙 문서가 결재되지 않음');
    await reopen.getByRole('button', { name: '완료 취소 기록' }).click();
    await expect(reopen).toBeHidden();
    await expect(table).toContainText('조치 중(기한');
    await expectNoViolations(page);

    const records = page.getByRole('table', { name: /지난 이행 점검 최근/ });
    await expect(records).toContainText('조치 중 1');
    await records.getByRole('link', { name: /이행 점검 자세히$/ }).click();
    await expect(page.getByRole('heading', { level: 1 })).toContainText('이행 점검 기록');
    const history = page.getByRole('region', { name: '조치하기로 한 것의 조치 기록' });
    const entries = history.getByRole('listitem');
    await expect(entries).toHaveCount(3);
    await expect(entries.nth(0)).toContainText('기한 변경');
    await expect(entries.nth(0)).toContainText('사유: 담당자 휴직');
    await expect(entries.nth(1)).toContainText('한 일: 말소 절차를 문서로 정함');
    await expect(entries.nth(1)).toContainText('증빙이 있는 곳: 총무팀 공유 폴더');
    await expect(entries.nth(2)).toContainText('사유: 증빙 문서가 결재되지 않음');
    await expectNoViolations(page);
  });
});

test.describe('개인정보 이용·제공 내역 통지', () => {
  test('의무가 있다고 답하면 통지 경로가 보이고, 직접 한 통지를 기록하면 지난 통지 기록에 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/');
    await (await menuLink(page, '개인정보 이용·제공 내역 통지')).click();
    await expect(h1(page, '개인정보 이용·제공 내역 통지')).toBeVisible();
    const target = main(page).locator('[data-kasl-usage-notice-target]');
    await expect(target).toContainText('1,240명');
    const section = page.getByRole('region', { name: '정보주체에게 알리기' });
    await expect(section.getByRole('button', { name: /통지 기록 저장$/ })).toHaveCount(0);
    await expect(section.getByRole('link', { name: /통지 보내기/ })).toHaveCount(0);

    const save = target.getByRole('button', { name: /년의 답변 저장$/ });
    await save.click();
    await expect(target.getByRole('radio').first()).toBeFocused();
    await expectNoViolations(page);
    await target.getByRole('radio').nth(1).check();
    await save.click();
    await expect(target.getByRole('table', { name: /지난/ })).toBeVisible();
    await expect(
      section.getByRole('link', { name: '회원에게 이메일로 통지 보내기' }),
    ).toBeVisible();

    await main(page).getByRole('button', { name: '통지 기록 추가' }).click();
    const dialog = page.getByRole('dialog', { name: '직접 한 통지 기록 추가' });
    await expect(dialog.getByLabel(/^통지한 날/)).toBeFocused();
    await dialog.getByRole('button', { name: '이용·제공 내역 통지 기록 저장' }).click();
    const methods = dialog.getByRole('radiogroup', { name: /^통지 방법/ });
    await expect(methods.getByRole('radio').first()).toBeFocused();
    await methods.getByRole('radio', { name: '문자' }).check();
    await dialog.getByRole('textbox', { name: /^알린 사람 수/ }).fill('120');
    await dialog
      .getByRole('textbox', { name: /^내용 요약/ })
      .fill('행사 신청자에게 문자로 이용 내역 확인 방법을 안내');
    await dialog.getByRole('button', { name: '이용·제공 내역 통지 기록 저장' }).click();

    await expect(
      actionStatus(page, '개인정보 이용·제공 내역 통지 기록을 저장했습니다.'),
    ).toBeVisible();
    const records = page.getByRole('table', { name: /지난 통지 기록/ });
    await expect(records.getByRole('row')).toHaveCount(2);
    await expect(records).toContainText('행사 신청자에게 문자로 이용 내역 확인 방법을 안내');
    await expectNoViolations(page);
  });
});

test.describe('운영 담당자 정기 작업', () => {
  test('최고관리자 대시보드에 마지막 실시일과 기록 없음이 표로 보인다', async ({ page }) => {
    await openLoggedIn(page, '/');

    const section = page.getByRole('region', { name: '운영 담당자 정기 작업' });
    // 확인할 것이 없으면 한 줄 상태만 보이고 표는 접혀 있다
    await expect(section).toContainText('모든 작업이 기한 안에 있습니다.');
    await expect(section.getByRole('table')).toBeHidden();
    await section.getByText('작업별 마지막 실시일과 다음 기한').click();
    await expect(section.getByRole('row', { name: /서버 접속기록 점검/ })).toContainText(
      '이상 없음',
    );
    await expect(section.getByRole('row', { name: /복원 연습/ })).toContainText('기록 없음');
  });
});

test.describe('점검 기록 내보내기', () => {
  test('키보드만으로: 사유를 적고 재인증을 거쳐 zip 파일을 받는다. 사유는 쿼리로 간다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/reviews/records');
    await page.getByLabel('시작 날짜').fill('2026-01-01');
    await page.getByLabel('끝 날짜').fill('2026-06-30');
    await page.getByRole('checkbox', { name: '악성프로그램 검사 요약' }).uncheck();

    const requested = page.waitForRequest((request) => request.url().includes('/reviews/export'));
    const download = page.waitForEvent('download');
    await tabTo(page, page.getByRole('button', { name: '다운로드' }));
    await page.keyboard.press('Enter');
    const dialog = page.getByRole('dialog', { name: '다운로드' });
    await expect(dialog.getByLabel('사유')).toBeFocused();
    await page.keyboard.type('월간 운영 보고');
    await page.keyboard.press('Tab');
    await page.keyboard.press('Tab');
    await expect(dialog.getByRole('button', { name: '다운로드' })).toBeFocused();
    await page.keyboard.press('Enter');
    await page
      .getByRole('dialog', { name: '본인 확인이 필요합니다' })
      .getByRole('button', { name: '패스키로 인증' })
      .click();

    expect((await download).suggestedFilename()).toBe('review-records-2026-01-01_2026-06-30.zip');
    const url = new URL((await requested).url());
    expect(url.searchParams.get('reason')).toBe('월간 운영 보고');
    expect(url.searchParams.getAll('kinds')).toEqual([
      'ACCESS_REVIEW',
      'ACCOUNT_REVIEW',
      'PLAN_REVIEW',
      'PRIVACY_TRAINING',
      'USAGE_NOTICE',
      'SCALE_DUTY',
      'DORMANT_KEEP',
      'DESTRUCTION_REGISTER',
      'AUDIT_CHECK',
    ]);
    await expect(notices(page)).toContainText(
      'review-records-2026-01-01_2026-06-30.zip 파일을 다운로드했습니다.',
    );
  });

  test('사유가 비면 받지 않고 대화상자에서 알린다', async ({ page }) => {
    await openLoggedIn(page, '/reviews/records', { reauthenticated: true });

    await page.getByRole('button', { name: '다운로드' }).click();
    const dialog = page.getByRole('dialog', { name: '다운로드' });
    await dialog.getByRole('button', { name: '다운로드' }).click();

    await expect(dialog.getByText(/^사유를 입력해 주세요/)).toBeVisible();
    await expect(dialog.getByLabel('사유')).toBeFocused();
  });
});

test.describe('axe 접근성 검사 (위반 0건): 점검', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 점검 들머리`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/reviews');
      await present(page, 'main ul li a');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 접속기록 점검`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/reviews/access');
      await present(page, 'main table tbody tr');

      await expectNoViolations(page);
      for (const tab of await page.locator('main [role="tab"]').all()) {
        await tab.click();
        await expectNoViolations(page);
      }
    });

    test(`${theme} 테마: IP 차단 대화상자`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/reviews/access?tab=ips');
      await present(page, 'main table tbody tr button');
      await page.locator('main table tbody tr button:visible').first().click();
      await present(page, '[role="dialog"]');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 정기 권한 점검(결정이 빠져 오류가 보이는 상태)`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/reviews/accounts', { reauthenticated: true });
      await present(page, 'main [role="radiogroup"]');
      await page.locator('main form:last-of-type button[type="submit"]').click();
      await present(page, 'main [role="radiogroup"][aria-invalid="true"]');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 장기 미사용 계정`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/reviews/dormant-accounts', { reauthenticated: true });
      await present(page, 'main table tbody tr');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 이행 점검`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/reviews/plan/new');
      await present(page, 'main form fieldset');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 개인정보 이용·제공 내역 통지`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/privacy/usage-notices');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 개인정보취급자 교육 (일정 변경을 연 상태)`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/reviews/training');
      await present(page, 'main table tbody tr');
      await main(page)
        .getByRole('button', { name: /일정 변경/ })
        .last()
        .click();
      await present(page, '[role="dialog"] form [role="radiogroup"]');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 교육 기록 추가 (입력 오류)`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/reviews/training/new');
      await present(page, 'main form fieldset');
      await page.locator('main form:first-of-type button[type="submit"]').first().click();
      await present(page, 'main form [aria-invalid="true"]');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 점검 기록 내보내기`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/reviews/records');
      await present(page, 'main form fieldset');

      await expectNoViolations(page);
    });
  }

  test('좁은 화면(320px): 접속기록 점검, 교육, 권한 점검에 가로 스크롤이 없다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    const overflow = () =>
      page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      );
    await openForAxe(page, '/reviews/access', { reauthenticated: true });
    await present(page, 'main table tbody tr');
    expect(await overflow()).toBeLessThanOrEqual(0);
    for (const tab of await page.locator('main [role="tab"]').all()) {
      await tab.click();
      expect(await overflow()).toBeLessThanOrEqual(0);
    }

    await page.goto('/reviews/training');
    await present(page, 'main table tbody tr');
    expect(await overflow()).toBeLessThanOrEqual(0);

    await page.goto('/reviews/training/new');
    await present(page, 'main form fieldset');
    expect(await overflow()).toBeLessThanOrEqual(0);

    // 묶음의 제목이 길어도 묶음 상자(fieldset)가 화면보다 넓어지지 않는다
    await page.goto('/reviews/plan/new');
    await present(page, 'main form fieldset');
    expect(await overflow()).toBeLessThanOrEqual(0);

    await page.goto('/reviews/accounts');
    await present(page, 'main [role="radiogroup"]');
    expect(await overflow()).toBeLessThanOrEqual(0);
    await expectNoViolations(page);
  });
});

test.describe('개인정보취급자 교육', () => {
  test('키보드만으로: 빈 칸을 알리고, 교육받은 관리자를 선택해 저장하면 지난 교육 기록에 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/reviews/training');
    await tabTo(page, main(page).getByRole('link', { name: '교육 기록 추가' }));
    await page.keyboard.press('Enter');
    await expect(h1(page, '교육 기록 추가')).toBeFocused();
    const form = main(page);
    await tabTo(page, form.getByRole('button', { name: '교육 기록 저장' }));
    await page.keyboard.press('Enter');
    const first = form.getByRole('checkbox').first();
    await expect(first).toBeFocused();
    await expect(first).toHaveAccessibleDescription(/교육받은 관리자를 선택하거나/);
    await page.keyboard.press('Space');
    await expect(first).toBeChecked();
    await tabTo(page, form.getByRole('textbox', { name: /^교육 내용/ }));
    await page.keyboard.type('개인정보취급자 과정, 온라인 강의');
    await tabTo(page, form.getByRole('button', { name: '교육 기록 저장' }));
    await page.keyboard.press('Enter');

    await expect(notices(page)).toContainText('교육 기록을 저장했습니다.');
    const records = page.getByRole('table', { name: '지난 교육 기록' });
    await expect(records.getByRole('row')).toHaveCount(2);
    await expect(records).toContainText('개인정보취급자 과정, 온라인 강의');
  });

  test('교육 기록이 보관 기간이 지나 모두 파기되면 준비 목록으로 되돌아가지 않고, 할 일과 현황이 첫 교육이라고 하지 않는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/', { privacyTrainings: 'purged' });
    const launch = page.getByRole('region', { name: '사이트 공개 준비' });
    await expect(launch).toBeVisible();
    await expect(launch).not.toContainText('개인정보취급자 교육');
    await expect(alerts(page)).toContainText('보관 중인 교육 기록이 없습니다');
    await expect(alerts(page)).not.toContainText('첫 교육');

    await page.goto('/reviews/training');
    const people = page.getByRole('table', { name: '관리자별 교육 현황' });
    const row = people.getByRole('row').nth(1);
    await expect(row).toContainText('보관 중인 교육 기록 없음');
    await expect(row).toContainText('바로 교육 필요');
    await expect(people).not.toContainText('첫 교육');
    await expectNoViolations(page);
  });

  test('새 관리자를 초대하면 할 일에 알림이 뜨고, 교육을 기록하면 사라진다', async ({ page }) => {
    await openLoggedIn(page, '/accounts/new', { reauthenticated: true });
    // 계정을 만들 때 첫 교육의 시기와 기록하는 곳을 알린다
    await expect(main(page)).toContainText('새 관리자는 개인정보를 다루기 전에 첫 교육을');
    await expect(
      main(page).getByRole('link', { name: '개인정보취급자 교육 화면 열기' }),
    ).toHaveAttribute('href', /\/reviews\/training$/);
    await page.getByRole('textbox', { name: /^아이디/ }).fill('new.event');
    await page.getByRole('textbox', { name: '이름 (필수)', exact: true }).fill('이새봄');
    await page.getByLabel('이메일').fill('newbie@example.org');
    await chooseOption(page.getByRole('combobox', { name: '역할' }), { label: '행사 담당' });
    await page.getByLabel('부여 사유').fill('행사 접수 담당');
    await page.getByRole('button', { name: '계정 만들고 초대 이메일 보내기' }).click();
    await expect(notices(page)).toContainText('이새봄 계정을 만들고');

    await nav(page).getByRole('link', { name: '대시보드' }).click();
    await expect(alerts(page)).toContainText('개인정보를 다루는 관리자 1명(이새봄)의 교육 기록이');
    await alerts(page)
      .getByRole('link', { name: /^개인정보취급자 교육.* 지금 처리$/ })
      .click();
    // 할 일의 링크는 등록 화면으로 바로 간다
    await expect(h1(page, '교육 기록 추가')).toBeVisible();
    await expect(main(page)).toContainText('교육을 받아야 하는 관리자가 1명 있습니다');
    const row = page
      .getByRole('table', { name: '관리자별 교육 현황' })
      .getByRole('row')
      .filter({ hasText: '이새봄' });
    await main(page).getByRole('link', { name: '개인정보취급자 교육으로 돌아가기' }).click();
    await expect(row).toContainText('첫 교육 필요');
    await expect(row).toContainText('개인정보를 다루기 전');

    await main(page).getByRole('link', { name: '교육 기록 추가' }).click();
    const form = main(page);
    await form.getByRole('checkbox', { name: /^이새봄/ }).check();
    await form.getByRole('textbox', { name: /^교육 내용/ }).fill('개인정보취급자 과정');
    await form.getByRole('button', { name: '교육 기록 저장' }).click();
    await expect(notices(page)).toContainText('교육 기록을 저장했습니다.');
    await expect(row).toContainText('교육받음');
    await nav(page).getByRole('link', { name: '대시보드' }).click();
    await expect(alerts(page)).toContainText('접속기록 점검');
    await expect(alerts(page)).not.toContainText('개인정보취급자 교육');
  });

  test('교육 일정을 6개월로 바꾸면 관리자별 다음 교육 기한이 바로 앞당겨진다', async ({ page }) => {
    await openLoggedIn(page, '/reviews/training');
    const due = page
      .getByRole('table', { name: '관리자별 교육 현황' })
      .getByRole('row')
      .nth(1)
      .getByRole('cell')
      .nth(2);
    const before = await due.textContent();
    const section = page.getByRole('region', { name: '교육 일정' });
    await section.getByRole('button', { name: '교육 일정 변경' }).click();
    const form = page.getByRole('dialog', { name: '교육 일정 변경' });
    await expectNoViolations(page);
    await form.getByRole('radio', { name: '6개월마다' }).check();
    await form.getByRole('button', { name: '교육 일정 저장' }).click();
    await expect(actionStatus(page, '교육 일정을 저장했습니다.')).toBeVisible();
    await expect(due).not.toHaveText(before ?? '');
    await page.reload();
    await expect(section).toContainText('6개월마다');
  });
});

test.describe('화면 구조: 점검', () => {
  test('점검 들머리', async ({ page }) => {
    await openLoggedIn(page, '/reviews');

    await expect(main(page)).toMatchAriaSnapshot(`
      - heading "정기 점검" [level=1]
      - paragraph
      - list:
        - listitem:
          - link "접속기록 점검"
        - listitem:
          - link "정기 권한 점검"
        - listitem:
          - link "장기 미사용 계정"
        - listitem:
          - link "내부 관리계획 이행 점검"
        - listitem:
          - link "개인정보취급자 교육"
        - listitem:
          - link "점검 기록 내보내기"
    `);
  });

  test('이행 점검', async ({ page }) => {
    await openLoggedIn(page, '/reviews/plan');

    await expect(main(page)).toMatchAriaSnapshot(`
      - navigation "현재 위치"
      - heading "내부 관리계획 이행 점검" [level=1]
      - paragraph
      - link "이행 점검 시작"
      - link "정기 점검으로 돌아가기"
      - paragraph: /보관 중인 이행 점검 기록이 없습니다/
      - region "지난 이행 점검"
    `);

    await main(page).getByRole('link', { name: '이행 점검 시작' }).click();
    await expect(main(page)).toMatchAriaSnapshot(`
      - navigation "현재 위치"
      - heading "내부 관리계획 이행 점검하기" [level=1]
      - link "내부 관리계획 이행 점검으로 돌아가기"
      - paragraph
      - paragraph
      - textbox "점검일"
      - paragraph
      - paragraph: /다른 화면에서 값을 수정한 뒤 누르면/
      - button "값 다시 불러오기"
      - group "사람과 권한"
      - group "관리자 화면 접속과 접속기록"
      - group "다운로드한 파일, 백업, 종이 문서"
      - group "서버와 PC의 보안"
      - group "사고 대응, 개인정보 처리를 맡긴 업체, 계획의 관리"
      - textbox "종합 의견"
      - paragraph
      - paragraph
      - button "이행 점검 답변 저장"
      - status
    `);
  });
});

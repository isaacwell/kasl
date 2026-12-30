import { type Page, expect, test } from '@playwright/test';
import {
  LOCALHOST,
  expectNoViolations,
  h1,
  openForAxe,
  openLoggedIn,
  present,
  useTheme,
  actionStatus,
  openAdd,
} from './auth-helpers.ts';
import { chooseOption } from './select-helpers.ts';

/**
 * 근무 시간 외 판정의 기준(`/reviews/access/work-hours`)의 E2E.
 * 새 기준 저장, 앞으로 적용될 기준 삭제, 계정 제외와 다시 판정은 재인증이 필요하다(`styleguide/fake-work-hours.ts`).
 */
test.use({ baseURL: LOCALHOST });

const main = (page: Page) => page.getByRole('main');

const notices = (page: Page) => page.getByRole('region', { name: '알림', exact: true });

/** [새 기준 추가]를 눌러 새 기준을 추가하는 화면으로 간다 */
async function openForm(page: Page) {
  await main(page).getByRole('link', { name: '새 기준 추가' }).click();
  await expect(h1(page, '새 기준 추가')).toBeVisible();
  await expect(page).toHaveURL(/\/reviews\/access\/work-hours\/new$/);
}

/** 저장하면 근무 시간 화면으로 돌아가 알린다 */
async function expectSaved(page: Page, date: string) {
  await expect(h1(page, '근무 시간 외 판정의 기준')).toBeVisible();
  await expect(notices(page)).toContainText(`${date}부터 적용할 기준을 저장했습니다.`);
}

/** 적용 시작일 칸의 설명(`aria-describedby`가 가리키는 글) */
async function descriptionOf(page: Page) {
  return main(page)
    .getByLabel('적용 시작일')
    .evaluate((input) =>
      (input.getAttribute('aria-describedby') ?? '')
        .split(' ')
        .map((id) => document.getElementById(id)?.textContent ?? '')
        .join(' '),
    );
}

async function passReauth(page: Page) {
  const reauth = page.getByRole('dialog', { name: '본인 확인이 필요합니다' });
  await expect(reauth.getByRole('button', { name: '패스키로 인증' })).toBeFocused();
  await page.keyboard.press('Enter');
}

test.describe('근무 시간 외 판정의 기준', () => {
  test('접속기록 점검에서 연결되고, 판정의 성격과 근거, 지금 기준을 보인다', async ({ page }) => {
    await openLoggedIn(page, '/reviews/access');
    await main(page).getByRole('link', { name: '근무 시간 기준' }).click();
    await expect(h1(page, '근무 시간 외 판정의 기준')).toBeVisible();

    await expect(main(page)).toContainText('법이 정한 위반 기준이 아니라');
    await expect(main(page)).toContainText('출근시간 전, 퇴근시간 후, 새벽시간, 휴무일');
    const current = page.getByRole('table', { name: '지금 기준의 요일별 근무 시간' });
    await expect(current.getByRole('row').filter({ hasText: '월요일' })).toContainText(
      '09:00~18:00',
    );
    await expect(current.getByRole('row').filter({ hasText: '토요일' })).toContainText('쉬는 요일');

    await main(page).getByRole('link', { name: '접속기록 점검으로 돌아가기' }).click();
    await expect(page).toHaveURL(/\/reviews\/access$/);
  });

  test('앞날부터 토요일 근무를 더하면 재인증을 거쳐 적용 예정으로 보이고, 삭제할 수 있다', async ({
    page,
  }) => {
    const nextYear = new Date().getFullYear() + 1;
    await openLoggedIn(page, '/reviews/access/work-hours');
    await openForm(page);
    await main(page).getByLabel('적용 시작일').fill(`${nextYear}-01-04`);
    await main(page).getByLabel('토요일 근무함').check();
    await main(page).getByLabel('토요일 시작').fill('10:00');
    await main(page).getByLabel('토요일 끝').fill('14:00');
    await main(page).getByRole('button', { name: '새 기준 저장' }).click();
    await passReauth(page);

    await expectSaved(page, `${nextYear}. 1. 4.`);
    await expect(main(page).getByLabel('적용 시작일')).toHaveCount(0);
    const history = page.getByRole('table', { name: '근무 시간 기준 변경 이력' });
    const scheduled = history.getByRole('row').filter({ hasText: '적용 예정' });
    await expect(scheduled).toContainText('토 10:00~14:00');

    await scheduled.getByRole('button').click();
    await page.getByRole('menuitem', { name: '삭제' }).click();
    const confirm = page.getByRole('alertdialog', { name: '기준 삭제' });
    await expect(confirm.getByRole('button', { name: '취소' })).toBeFocused();
    await expectNoViolations(page);
    await confirm.getByRole('button', { name: '기준 삭제' }).click();
    await expect(actionStatus(page, '적용할 기준을 삭제했습니다.')).toBeVisible();
    await expect(history.getByRole('row').filter({ hasText: '적용 예정' })).toHaveCount(0);
  });

  test('시작이 끝보다 늦으면 저장하지 않고 그 칸으로 초점을 옮긴다', async ({ page }) => {
    await openLoggedIn(page, '/reviews/access/work-hours');
    await openForm(page);
    await main(page).getByLabel('월요일 끝').fill('08:00');
    await main(page).getByRole('button', { name: '새 기준 저장' }).click();

    const end = main(page).getByLabel('월요일 끝');
    await expect(end).toBeFocused();
    await expect(end).toHaveAttribute('aria-invalid', 'true');
    await expect(main(page)).toContainText('시작은 끝보다 앞이어야 합니다.');
  });

  test('모든 계정의 판정을 끄면 사유를 받고, 접속기록 점검에 꺼진 상태와 다른 이상 징후는 그대로라는 안내가 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/reviews/access/work-hours');
    await openForm(page);
    await main(page).getByLabel('모든 계정을 판정하지 않습니다').check();
    await main(page).getByRole('button', { name: '새 기준 저장' }).click();
    await expect(main(page).getByLabel('판정하지 않는 사유')).toBeFocused();
    await main(page).getByLabel('판정하지 않는 사유').fill('24시간 상담 센터 운영');
    await main(page).getByRole('button', { name: '새 기준 저장' }).click();
    await passReauth(page);
    await expect(main(page)).toContainText('사유: 24시간 상담 센터 운영');

    await page.goto('/reviews/access');
    await expect(main(page)).toContainText(
      '모든 계정의 근무 시간 외 판정이 비활성화되어 있습니다(사유: 24시간 상담 센터 운영)',
    );
    await expect(main(page)).toContainText('반복 실패, 대량 조회, 새 IP');
  });

  test('[새 기준 추가]는 지금 기준의 값으로 채운 화면을 열고, 입력한 뒤 떠나려 하면 묻는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/reviews/access/work-hours');
    await expect(main(page).getByLabel('적용 시작일')).toHaveCount(0);

    await openForm(page);
    // 처음 열면 값은 지금 기준이고 직전 기준 안내가 바로 보인다
    await expect(main(page).getByLabel('월요일 시작')).toHaveValue('09:00');
    expect(await descriptionOf(page)).toContain(
      '이 날짜 직전의 기준: 월~금 09:00~18:00, 토·일 쉼, 휴일 쉼 (지금 기준, 기본값)',
    );

    await main(page).getByLabel('월요일 시작').fill('10:00');
    const back = main(page).getByRole('link', { name: '근무 시간 외 판정의 기준으로 돌아가기' });
    await back.click();
    const leave = page.getByRole('alertdialog', { name: '저장하지 않은 변경이 있습니다' });
    await leave.getByRole('button', { name: '계속 편집' }).click();
    await expect(main(page).getByLabel('월요일 시작')).toHaveValue('10:00');
    await back.click();
    await leave.getByRole('button', { name: '저장하지 않고 나가기' }).click();
    await expect(h1(page, '근무 시간 외 판정의 기준')).toBeVisible();
  });

  test('두 적용 예정 기준 사이에 넣으면 직전 기준과 "전까지만" 안내가 보이고, 직전 기준의 값으로 채울 수 있다', async ({
    page,
  }) => {
    const nextYear = new Date().getFullYear() + 1;
    await openLoggedIn(page, '/reviews/access/work-hours');
    // 적용 예정 둘: 2월 1일부터 토요일 근무, 4월 1일부터 휴일을 따로 보지 않음
    await openForm(page);
    await main(page).getByLabel('적용 시작일').fill(`${nextYear}-02-01`);
    await main(page).getByLabel('토요일 근무함').check();
    await main(page).getByLabel('토요일 시작').fill('10:00');
    await main(page).getByLabel('토요일 끝').fill('14:00');
    await main(page).getByRole('button', { name: '새 기준 저장' }).click();
    await passReauth(page);
    await expectSaved(page, `${nextYear}. 2. 1.`);
    await openForm(page);
    await main(page).getByLabel('적용 시작일').fill(`${nextYear}-04-01`);
    await main(page).getByLabel('휴일(공휴일·자체 휴무일)은 종일 근무 시간 외로 봅니다').uncheck();
    await main(page).getByRole('button', { name: '새 기준 저장' }).click();
    // 본인 확인은 방금 했다
    await expectSaved(page, `${nextYear}. 4. 1.`);

    await openForm(page);
    await main(page).getByLabel('적용 시작일').fill(`${nextYear}-03-02`);
    const described = await descriptionOf(page);
    expect(described).toContain(
      `이 날짜 직전의 기준: 월~금 09:00~18:00, 토 10:00~14:00, 일 쉼, 휴일 쉼 (${nextYear}. 2. 1.부터 적용 예정)`,
    );
    expect(described).toContain(
      `이 기준은 ${nextYear}. 4. 1.에 적용 예정인 기준이 시작되기 전까지만 적용됩니다.`,
    );
    // 날짜만 바꿔서는 입력을 덮어쓰지 않는다
    await expect(main(page).getByLabel('토요일 시작')).toHaveCount(0);
    await main(page).getByRole('button', { name: '직전 기준의 값으로 채우기' }).click();
    await expect(main(page).getByLabel('토요일 시작')).toHaveValue('10:00');

    // 같은 날의 기준이 있으면 저장 전에 알린다
    await main(page).getByLabel('적용 시작일').fill(`${nextYear}-04-01`);
    expect(await descriptionOf(page)).toContain(
      '이 날짜부터 적용하는 기준이 이미 있어 저장할 수 없습니다.',
    );
  });

  test('이력 행의 "이 기준으로 새 기준 추가"는 그 행의 값으로 채운 화면을 연다', async ({
    page,
  }) => {
    const nextYear = new Date().getFullYear() + 1;
    await openLoggedIn(page, '/reviews/access/work-hours');
    await openForm(page);
    await main(page).getByLabel('적용 시작일').fill(`${nextYear}-05-03`);
    await main(page).getByLabel('일요일 근무함').check();
    await main(page).getByLabel('일요일 시작').fill('13:00');
    await main(page).getByLabel('일요일 끝').fill('17:00');
    await main(page).getByRole('button', { name: '새 기준 저장' }).click();
    await passReauth(page);
    await expectSaved(page, `${nextYear}. 5. 3.`);

    const history = page.getByRole('table', { name: '근무 시간 기준 변경 이력' });
    await history
      .getByRole('row')
      .filter({ hasText: '일 13:00~17:00' })
      .getByRole('button')
      .click();
    await page.getByRole('menuitem', { name: '이 기준으로 새 기준 추가' }).click();
    const effectiveOn = main(page).getByLabel('적용 시작일');
    await expect(h1(page, '새 기준 추가')).toBeVisible();
    await expect(main(page).getByLabel('일요일 시작')).toHaveValue('13:00');
    const today = await effectiveOn.getAttribute('min');
    await expect(effectiveOn).toHaveValue(today ?? '');
  });

  test('계정을 사유와 함께 판정에서 제외하고 다시 판정할 수 있다', async ({ page }) => {
    await openLoggedIn(page, '/reviews/access/work-hours');
    // 첫 선택지는 "선택"이다
    const add = await openAdd(page, '판정에서 제외할 계정 추가');
    await expectNoViolations(page);
    await chooseOption(add.getByRole('combobox', { name: /^계정/ }), { index: 1 });
    await add.getByLabel('제외 사유').fill('야간 교대 근무');
    await add.getByRole('button', { name: '판정에서 제외' }).click();
    await passReauth(page);
    await expect(actionStatus(page, '근무 시간 외 판정에서 제외했습니다.')).toBeVisible();

    const table = page.getByRole('table', { name: '판정에서 제외한 계정' });
    const row = table.getByRole('row').filter({ hasText: '야간 교대 근무' });
    await expect(row).toContainText('제외 중');
    await row.getByRole('button').click();
    await page.getByRole('menuitem', { name: '다시 판정' }).click();
    await expect(actionStatus(page, '다시 판정합니다.')).toBeVisible();
    await expect(row).not.toContainText('제외 중');
  });
});

test.describe('axe 접근성 검사 (위반 0건): 근무 시간 기준', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 근무 시간 외 판정의 기준과 새 기준 추가의 입력 오류`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/reviews/access/work-hours');
      await present(page, 'main table tbody tr');
      await expectNoViolations(page);
      await openForm(page);
      await page.locator('#kasl-work-hours-monday-end').fill('08:00');
      await page.locator('main form button[type="submit"]').first().click();
      await present(page, 'main input[aria-invalid="true"]');

      await expectNoViolations(page);
    });
  }

  test('좁은 화면(320px): 근무 시간 기준과 새 기준 추가 화면에 가로 스크롤이 없다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openForAxe(page, '/reviews/access/work-hours');
    await present(page, 'main table tbody tr');
    const overflow = () =>
      page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      );
    expect(await overflow()).toBeLessThanOrEqual(0);
    await openForm(page);
    await present(page, '#kasl-work-hours-effective-on');
    expect(await overflow()).toBeLessThanOrEqual(0);
    await expectNoViolations(page);
  });
});

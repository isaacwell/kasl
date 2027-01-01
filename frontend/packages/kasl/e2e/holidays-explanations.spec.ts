import { type Page, expect, test } from '@playwright/test';
import {
  LOCALHOST,
  expectNoViolations,
  h1,
  openForAxe,
  openLoggedIn,
  present,
  tabTo,
  useTheme,
  actionStatus,
  openAdd,
} from './auth-helpers.ts';
import { chooseOption } from './select-helpers.ts';

/**
 * 근무 시간 외 판정의 휴일(`/reviews/access/holidays`), 받은 소명 요청(`/audit-explanations`),
 * 설명을 기다리는 이미지(`/image-descriptions`)의 E2E.
 * 휴일을 추가하고 삭제하는 것은 재인증이 필요하다(`styleguide/fake-review.ts`).
 */
test.use({ baseURL: LOCALHOST });

const notices = (page: Page) => page.getByRole('region', { name: '알림', exact: true });
const main = (page: Page) => page.getByRole('main');

test.describe('근무 시간 외 판정의 휴일', () => {
  test('하위 화면 머리: 현재 위치와 접속기록 점검으로 돌아가는 링크가 있다', async ({ page }) => {
    await openLoggedIn(page, '/reviews/access/holidays');
    await expect(h1(page, '근무 시간 외 판정의 휴일')).toBeVisible();
    await expect(page.getByRole('navigation', { name: '현재 위치' })).toBeVisible();

    await main(page).getByRole('link', { name: '접속기록 점검으로 돌아가기' }).click();
    await expect(page).toHaveURL(/\/reviews\/access$/);
  });

  test('휴일 추가 대화상자: 종류의 (?)를 펼치면 글은 버튼 바로 아래에 보이고 칸을 가리지 않는다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 1280, height: 900 });
    await openLoggedIn(page, '/reviews/access/holidays');
    const dialog = await openAdd(page, '휴일 추가');
    await expect(dialog.getByLabel('날짜')).toBeFocused();
    const more = dialog.getByRole('button', { name: '종류 도움말' });
    const kind = dialog.getByRole('combobox', { name: /^종류/ });

    await more.click();
    const panel = page.locator(`[id="${(await more.getAttribute('aria-controls')) ?? ''}"]`);
    await expect(panel).toBeVisible();
    const [button, opened] = [(await more.boundingBox())!, (await panel.boundingBox())!];
    expect(opened.y).toBeGreaterThanOrEqual(button.y + button.height);
    expect(opened.y - (button.y + button.height)).toBeLessThanOrEqual(12);
    expect((await kind.boundingBox())!.y).toBeGreaterThanOrEqual(opened.y + opened.height);
    await expectNoViolations(page);
  });

  test('키보드만으로: 빈 칸은 칸 옆에 알리고, 채워 추가하면 재인증을 거쳐 표에 보인다. 삭제하면 표에서 빠진다', async ({
    page,
  }) => {
    // 오늘 이후의 날이어야 삭제할 수 있다: 내년 5월 15일
    const year = new Date().getFullYear() + 1;
    await openLoggedIn(page, '/reviews/access/holidays');
    const opener = main(page).getByRole('button', { name: '휴일 추가' });
    await tabTo(page, opener);
    await page.keyboard.press('Enter');
    const dialog = page.getByRole('dialog', { name: '휴일 추가' });
    const add = dialog.getByRole('button', { name: '휴일 추가' });

    // 빈 채로 누르면 첫 오류 칸(날짜)으로 초점이 간다
    await tabTo(page, add);
    await page.keyboard.press('Enter');
    const date = dialog.getByLabel('날짜');
    await expect(date).toBeFocused();
    await expect(date).toHaveAttribute('aria-invalid', 'true');
    await expect(dialog).toContainText('날짜를 선택해 주세요.');
    await expect(dialog).toContainText('이름을 입력해 주세요.');

    await date.fill(`${year}-05-15`);
    await chooseOption(dialog.getByRole('combobox', { name: /^종류/ }), 'ORGANIZATION');
    await dialog.getByLabel('이름').fill('창립기념일');
    await tabTo(page, add);
    await page.keyboard.press('Enter');
    const reauth = page.getByRole('dialog', { name: '본인 확인이 필요합니다' });
    await expect(reauth.getByRole('button', { name: '패스키로 인증' })).toBeFocused();
    await page.keyboard.press('Enter');

    await expect(
      actionStatus(page, `${year}. 5. 15. 창립기념일을 휴일로 추가했습니다.`),
    ).toBeVisible();
    await expect(dialog).toHaveCount(0);
    await expect(opener).toBeFocused();
    const table = page.getByRole('table', { name: `${year}년 휴일` });
    await expect(table).toContainText('창립기념일');
    await expect(table).toContainText('자체 휴무일');

    await table.getByRole('button', { name: /창립기념일 관리/ }).click();
    await page.getByRole('menuitem', { name: '삭제' }).click();
    // 삭제하기 전에 확인한다. 취소하면 그대로다
    const confirm = page.getByRole('alertdialog', { name: '휴일 삭제' });
    await expect(confirm.getByRole('button', { name: '취소' })).toBeFocused();
    await expectNoViolations(page);
    await page.keyboard.press('Escape');
    await expect(confirm).toHaveCount(0);
    await expect(table.getByRole('button', { name: /창립기념일 관리/ })).toBeFocused();
    await table.getByRole('button', { name: /창립기념일 관리/ }).click();
    await page.getByRole('menuitem', { name: '삭제' }).click();
    await confirm.getByRole('button', { name: '휴일 삭제' }).click();
    await expect(
      actionStatus(page, `${year}. 5. 15. 창립기념일을 휴일에서 삭제했습니다.`),
    ).toBeVisible();
    await expect(table).not.toContainText('창립기념일');
  });

  test('지난 날은 추가한 날에만 삭제할 수 있다고 미리 알리고, 잘못 추가했으면 그날 삭제한다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/reviews/access/holidays');
    // 어제(한국 날짜). 법정 공휴일이면 추가할 수 없어 그 앞의 날을 쓴다
    const table = page.getByRole('table', { name: /년 휴일$/ });
    await expect(table.getByRole('rowheader').first()).toBeVisible();
    const taken = (
      (await (await page.request.get('/api/admin/reviews/holidays')).json()) as {
        holidays: { date: string }[];
      }
    ).holidays.map((holiday) => holiday.date);
    let at = Date.now() + 9 * 3_600_000 - 86_400_000;
    while (taken.includes(new Date(at).toISOString().slice(0, 10))) at -= 86_400_000;
    const past = new Date(at).toISOString().slice(0, 10);

    const dialog = await openAdd(page, '휴일 추가');
    await dialog.getByLabel('날짜').fill(past);
    await expect(dialog.getByText('오늘 안에만 삭제할 수 있습니다.')).toBeVisible();
    await chooseOption(dialog.getByRole('combobox', { name: /^종류/ }), 'ORGANIZATION');
    await dialog.getByLabel('이름').fill('잘못 추가한 날');
    await dialog.getByRole('button', { name: '휴일 추가' }).click();
    await page.getByRole('button', { name: '패스키로 인증' }).click();

    const added = page.getByRole('table', { name: `${past.slice(0, 4)}년 휴일` });
    await added.getByRole('button', { name: /잘못 추가한 날 관리/ }).click();
    await page.getByRole('menuitem', { name: '삭제' }).click();
    await page
      .getByRole('alertdialog', { name: '휴일 삭제' })
      .getByRole('button', { name: '휴일 삭제' })
      .click();
    // 그해의 휴일이 이것뿐이었으면(1월 1일에 추가한 어제) 표도 없어진다
    await expect(added.getByText('잘못 추가한 날')).toHaveCount(0);
  });

  test('자동으로 추가한 법정 공휴일은 삭제 메뉴가 없고 날짜 칸이 줄을 바꾸지 않는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/reviews/access/holidays');
    const table = page.getByRole('table', { name: /년 휴일$/ });
    await expect(table.getByRole('rowheader').first()).toBeVisible();
    await expect(table).toContainText('시스템(자동 추가)');
    await expect(table.getByRole('button')).toHaveCount(0);
    await expect(table.getByRole('rowheader').first()).toHaveCSS('white-space', 'nowrap');
  });

  test('12월의 내년 공휴일 확인: 안내의 [확인함]을 누르면 확인한 사람과 시각이 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/reviews/access/holidays', { holidayCheckDue: true });
    await expect(main(page)).toContainText('공휴일을 확인해 주세요.');
    await main(page).getByRole('button', { name: '확인함' }).click();
    await expect(actionStatus(page, '공휴일을 확인했다고 기록했습니다.')).toBeInViewport();
    await expect(main(page)).toContainText(/공휴일을 확인했습니다\(/);
  });
});

test.describe('받은 소명 요청', () => {
  test('받은 요청이 없으면 빈 상태를 보인다', async ({ page }) => {
    await openLoggedIn(page, '/audit-explanations');
    await expect(h1(page, '소명 요청')).toBeVisible();
    await expect(main(page)).toContainText('받은 소명 요청이 없습니다');
  });

  test('키보드만으로: 빈 소명은 칸 옆에 알리고, 적어 저장하면 요청이 "소명함"이 되고 입력 칸이 없어진다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/audit-explanations', { explanationRequested: true });
    const item = main(page).getByRole('region', { name: /받은 요청\(소명 필요\)/ });
    await expect(item).toContainText('박점검');
    await expect(item).toContainText('근무 시간 외에 한 일입니다.');
    const save = item.getByRole('button', { name: '소명 저장' });

    await tabTo(page, save);
    await page.keyboard.press('Enter');
    const note = item.getByRole('textbox', { name: /소명/ });
    await expect(note).toBeFocused();
    await expect(item).toContainText('소명을 입력해 주세요.');

    await page.keyboard.type('민원 접수 번호 123의 연락처를 확인하려고 열었습니다.');
    await tabTo(page, save);
    await page.keyboard.press('Enter');

    await expect(notices(page)).toContainText('소명을 저장했습니다.');
    const answered = main(page).getByRole('region', { name: /받은 요청\(소명함\)/ });
    await expect(answered).toContainText('민원 접수 번호 123의 연락처를 확인하려고 열었습니다.');
    await expect(answered.getByRole('textbox')).toHaveCount(0);
  });
});

test.describe('설명을 기다리는 이미지', () => {
  test('대시보드의 할 일에서 목록으로 가고, 제목을 누르면 그 글의 편집 화면이 열린다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/', { imageDescriptionsRequested: true });
    const link = page.getByRole('link', { name: '설명을 기다리는 이미지 지금 처리' }).first();
    await link.click();
    await expect(h1(page, '설명을 기다리는 이미지')).toBeVisible();
    const table = page.getByRole('table', { name: '설명을 기다리는 이미지' });
    await expect(table.getByRole('row')).toHaveCount(3);
    await expect(table.getByRole('row').nth(2)).toContainText('팝업존');

    await table.getByRole('link', { name: '시설 이용 시간 변경' }).click();
    await expect(page).toHaveURL(/\/board-posts\/3$/);
    await expect(page.getByRole('textbox', { name: /^제목/ })).toHaveValue('시설 이용 시간 변경');
  });

  test('수정 권한이 있는 종류의 글만 보이고, 권한이 없으면 빈 상태다', async ({ page }) => {
    await openLoggedIn(page, '/image-descriptions', {
      imageDescriptionsRequested: true,
      superAdmin: false,
      permissions: ['board:VIEW', 'board:UPDATE', 'popup-zone:VIEW'],
    });
    const table = page.getByRole('table', { name: '설명을 기다리는 이미지' });
    await expect(table).toContainText('시설 이용 시간 변경');
    await expect(table).not.toContainText('팝업존');
  });

  test('기다리는 이미지가 없으면 빈 상태를 보인다', async ({ page }) => {
    await openLoggedIn(page, '/image-descriptions');
    await expect(main(page)).toContainText('설명을 기다리는 이미지가 없습니다.');
  });
});

test.describe('axe 접근성 검사 (위반 0건): 휴일과 소명 요청', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 근무 시간 외 판정의 휴일(오류가 보이는 상태)`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/reviews/access/holidays');
      await present(page, 'main table tbody tr');
      await expectNoViolations(page);
      await openAdd(page, '휴일 추가');
      await page.locator('[role="dialog"] button[type="submit"]').click();
      await present(page, '[role="dialog"] input[aria-invalid="true"]');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 설명을 기다리는 이미지`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/image-descriptions', { imageDescriptionsRequested: true });
      await present(page, 'main table tbody tr');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 받은 소명 요청`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/audit-explanations', { explanationRequested: true });
      await present(page, 'main form textarea');

      await expectNoViolations(page);
    });
  }

  for (const [name, path] of [
    ['휴일 화면', '/reviews/access/holidays'],
    ['설명을 기다리는 이미지', '/image-descriptions'],
  ] as const) {
    test(`좁은 화면(320px): ${name}에 가로 스크롤이 없다`, async ({ page }) => {
      await page.setViewportSize({ width: 320, height: 800 });
      await openForAxe(page, path, { imageDescriptionsRequested: true });
      await present(page, 'main table tbody tr');
      const overflow = await page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      );
      expect(overflow).toBeLessThanOrEqual(0);
      await expectNoViolations(page);
    });
  }
});

import { type Page, expect, test } from '@playwright/test';
import {
  LOCALHOST,
  actionStatus,
  expectNoViolations,
  h1,
  menuLink,
  openForAxe,
  openLoggedIn,
  present,
  tabTo,
  useTheme,
  openAdd,
} from './auth-helpers.ts';
import { chooseOption } from './select-helpers.ts';

/**
 * IP 접근 제어(`/access-rules`, 최고관리자 전용 + 재인증)의 E2E.
 * 가짜 API의 처음 상태: 지금 접속한 IP는 203.0.113.10, 규칙 3개(차단, 예외 허용, 만료된 차단), "국내만" 사용
 * (`styleguide/fake-review.ts`).
 */
test.use({ baseURL: LOCALHOST });

const nav = (page: Page) => page.getByRole('navigation', { name: '관리자 메뉴' });
const notices = (page: Page) => page.getByRole('region', { name: '알림', exact: true });
const rules = (page: Page) => page.getByRole('table', { name: /IP 규칙/ });
const state = (page: Page) => page.getByRole('region', { name: '현재 상태' });
const opener = (page: Page) => page.getByRole('main').getByRole('button', { name: '규칙 추가' });
/** [규칙 추가]로 연 대화상자 */
const add = (page: Page) => page.getByRole('dialog', { name: '규칙 추가' });

async function confirmWithReason(page: Page, title: string, reason: string): Promise<void> {
  const dialog = page.getByRole('dialog', { name: title });
  await expect(dialog.getByLabel('사유')).toBeFocused();
  await page.keyboard.type(reason);
  await dialog.getByRole('button', { name: title }).click();
  await expect(dialog).toBeHidden();
}

test.describe('IP 접근 제어', () => {
  test('메뉴로 들어가면 재인증을 거쳐 지금 상태와 규칙 목록이 보인다', async ({ page }) => {
    await openLoggedIn(page, '/');

    await (await menuLink(page, 'IP 접근 제어')).click();
    const reauth = page.getByRole('dialog', { name: '본인 확인이 필요합니다' });
    await expect(reauth.getByRole('button', { name: '패스키로 인증' })).toBeFocused();
    await page.keyboard.press('Enter');

    await expect(h1(page, 'IP 접근 제어')).toBeVisible();
    await expect(page).toHaveTitle('IP 접근 제어 - 데모문화재단');
    await expect(state(page)).toContainText('203.0.113.10 (국내)');
    await expect(state(page).getByText('사용', { exact: true })).toBeVisible();
    // 만료된 규칙은 기본으로 보이지 않는다
    await expect(rules(page).getByRole('row')).toHaveCount(3);
    await expect(rules(page).getByRole('row').nth(1)).toContainText('198.51.100.77');
    await expect(rules(page).getByRole('row').nth(1)).toContainText('차단');
    await expect(rules(page).getByRole('row').nth(2)).toContainText('예외 허용');
  });

  test('키보드만으로: 만료된 규칙까지 보고 종류로 거른다. [적용]을 눌러야 바뀐다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/access-rules', { reauthenticated: true });
    await expect(rules(page).getByRole('row')).toHaveCount(3);

    const expired = page.getByRole('checkbox', { name: '만료된 규칙도 보기' });
    await tabTo(page, expired);
    await page.keyboard.press('Space');
    await expect(rules(page).getByRole('row')).toHaveCount(3);
    await page.keyboard.press('Tab');
    await expect(page.getByRole('button', { name: '적용' })).toBeFocused();
    await page.keyboard.press('Enter');

    await expect(page).toHaveURL(/\/access-rules\?expired=1$/);
    await expect(rules(page).getByRole('row')).toHaveCount(4);
    await expect(rules(page).getByRole('row').filter({ hasText: '198.51.100.0/28' })).toContainText(
      '만료됨',
    );
  });

  test('키보드만으로: 대화상자에서 차단 규칙을 추가한다. 닫히고 결과를 알리며 초점이 [규칙 추가]로 돌아온다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/access-rules', { reauthenticated: true });
    const range = add(page).getByRole('textbox', { name: 'IP 주소나 대역 (필수)' });

    await tabTo(page, opener(page));
    await page.keyboard.press('Enter');
    await expect(add(page).getByRole('combobox', { name: '종류' })).toBeFocused();
    await tabTo(page, range);
    await page.keyboard.type('2001:DB8:99::/48');
    await add(page).getByRole('textbox', { name: '사유 (필수)' }).focus();
    await page.keyboard.type('공격 시도');
    // [저장 전 미리 보기] 다음이 버튼 줄의 [취소]와 [규칙 추가]다
    await page.keyboard.press('Tab');
    await expect(add(page).getByRole('button', { name: '저장 전 미리 보기' })).toBeFocused();
    await page.keyboard.press('Tab');
    await expect(add(page).getByRole('button', { name: '취소' })).toBeFocused();
    await page.keyboard.press('Tab');
    await expect(add(page).getByRole('button', { name: '규칙 추가' })).toBeFocused();
    await page.keyboard.press('Enter');

    // 대역은 서버가 표준 표기로 바꿔 돌려준다
    await expect(actionStatus(page, '차단 규칙 2001:db8:99::/48을 추가했습니다.')).toBeVisible();
    // 위쪽 알림 영역에는 같은 글을 내지 않는다(두 번 읽히지 않게)
    await expect(page.getByText(/2001:db8:99::\/48을 추가했습니다/)).toHaveCount(1);
    await expect(add(page)).toHaveCount(0);
    await expect(opener(page)).toBeFocused();
    await expect(rules(page).getByRole('row').nth(1)).toContainText('2001:db8:99::/48');
  });

  test('만료일을 정한 규칙은 목록에 그 날짜까지라고 보인다. 만료되는 다음 날 자정을 적지 않는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/access-rules', { reauthenticated: true });
    await openAdd(page, '규칙 추가');
    await add(page).getByRole('textbox', { name: 'IP 주소나 대역 (필수)' }).fill('192.0.2.44');
    await add(page).getByRole('radio', { name: '만료일 정함' }).check();
    await add(page).getByLabel('만료일').last().fill('2099-01-05');
    await add(page).getByRole('textbox', { name: '사유 (필수)' }).fill('공격 시도');
    await add(page).getByRole('button', { name: '규칙 추가' }).click();
    await expect(add(page)).toHaveCount(0);

    const added = rules(page).getByRole('row').filter({ hasText: '192.0.2.44' });
    await expect(added).toContainText('2099. 1. 5.까지');
    await expect(added).not.toContainText('2099. 1. 6.');
  });

  for (const width of [1280, 320]) {
    test(`입력한 내용이 있으면 닫기 전에 묻고, 저장하지 않고 닫으면 연 버튼으로 돌아온다(${width}px)`, async ({
      page,
    }) => {
      await page.setViewportSize({ width, height: 800 });
      await openLoggedIn(page, '/access-rules', { reauthenticated: true });
      // 아무것도 입력하지 않았으면 Esc로 바로 닫힌다
      await openAdd(page, '규칙 추가');
      await expectNoViolations(page);
      await page.keyboard.press('Escape');
      await expect(add(page)).toHaveCount(0);
      await expect(opener(page)).toBeFocused();

      await openAdd(page, '규칙 추가');
      const range = add(page).getByRole('textbox', { name: 'IP 주소나 대역 (필수)' });
      await range.fill('198.51.100.0/24');
      await page.keyboard.press('Escape');
      const keep = add(page).getByRole('button', { name: '계속 입력' });
      await expect(keep).toBeFocused();
      await expect(keep).toBeInViewport();
      await expect(
        add(page).getByText('저장하지 않은 내용이 있습니다. 닫으면 입력한 내용이 사라집니다.'),
      ).toBeInViewport();
      await expectNoViolations(page);
      await keep.press('Enter');
      await expect(range).toBeFocused();
      await expect(range).toHaveValue('198.51.100.0/24');

      await add(page).getByRole('button', { name: '취소' }).click();
      await add(page).getByRole('button', { name: '저장하지 않고 닫기' }).click();
      await expect(add(page)).toHaveCount(0);
      await expect(opener(page)).toBeFocused();
    });
  }

  test('저장 전 미리 보기: 지금 접속한 IP가 막히는지 저장하지 않고 알려 주고 초점을 결과로 옮긴다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/access-rules', { reauthenticated: true });
    const range = add(page).getByRole('textbox', { name: 'IP 주소나 대역 (필수)' });
    const preview = add(page).locator('[data-kasl-access-preview]');
    // 목록이 다 온 뒤에 센다(머리글 줄과 규칙 2개). 화면이 뜨자마자 세면 목록을 받기 전의 0을 셀 수 있다
    await expect(rules(page).getByRole('row')).toHaveCount(3);

    await openAdd(page, '규칙 추가');
    await range.fill('203.0.113.0/24');
    await add(page).getByRole('button', { name: '저장 전 미리 보기' }).click();
    await expect(preview).toContainText('현재 접속한 IP(203.0.113.10)가 차단됩니다');
    await expect(preview).toBeFocused();
    // 입력을 바꾸면 앞의 결과는 감춘다
    await range.fill('198.51.100.0/24');
    await expect(preview).toBeEmpty();
    await add(page).getByRole('button', { name: '저장 전 미리 보기' }).click();
    await expect(preview).toContainText('관리자 화면에 들어올 수 있습니다');

    // 미리 보기는 저장하지 않는다
    await expect(rules(page).getByRole('row')).toHaveCount(3);
  });

  test('지금 접속한 IP가 막히는 규칙은 저장되지 않고(409) 서버의 글을 대화상자 안에 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/access-rules', { reauthenticated: true });

    await openAdd(page, '규칙 추가');
    await add(page).getByRole('textbox', { name: 'IP 주소나 대역 (필수)' }).fill('203.0.113.0/24');
    await add(page).getByRole('textbox', { name: '사유 (필수)' }).fill('시험');
    await add(page).getByRole('button', { name: '규칙 추가' }).click();

    await expect(
      add(page).getByText(
        '지금 접속한 IP(203.0.113.10)가 차단되어 관리자 화면에 들어올 수 없게 됩니다. 저장하지 않았습니다.',
      ),
    ).toBeVisible();
    await expect(rules(page).getByRole('row')).toHaveCount(3);
    await expect(add(page).getByRole('textbox', { name: 'IP 주소나 대역 (필수)' })).toHaveValue(
      '203.0.113.0/24',
    );
  });

  test('입력 오류: 예외 허용의 만료일, 사유, 서버가 거부한 주소 표기를 칸 옆에 알리고 초점을 옮긴다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/access-rules', { reauthenticated: true });
    const range = add(page).getByRole('textbox', { name: 'IP 주소나 대역 (필수)' });

    await openAdd(page, '규칙 추가');
    await chooseOption(add(page).getByRole('combobox', { name: '종류' }), { label: '예외 허용' });
    // 적용 범위는 차단에만 있다
    await expect(add(page).getByRole('combobox', { name: '적용 범위' })).toHaveCount(0);
    await range.fill('example');
    await add(page).getByRole('button', { name: '규칙 추가' }).click();
    const until = add(page).getByLabel('만료일');
    await expect(until).toBeFocused();
    await expect(until).toHaveAccessibleDescription(/예외 허용의 만료일을 입력해 주세요/);

    await until.fill('2099-12-31');
    await add(page).getByRole('button', { name: '규칙 추가' }).click();
    await expect(add(page).getByRole('textbox', { name: '사유 (필수)' })).toBeFocused();

    await page.keyboard.type('출장');
    await add(page).getByRole('button', { name: '규칙 추가' }).click();
    await expect(range).toBeFocused();
    await expect(range).toHaveAccessibleDescription(
      /IP 주소나 대역\(CIDR\)의 표기가 맞지 않습니다/,
    );
    await expect(range).toHaveValue('example');
  });

  test('키보드만으로: 규칙을 사유와 함께 삭제한다. 목록에서 빠지고 초점이 목록 제목으로 간다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/access-rules', { reauthenticated: true });

    await tabTo(page, rules(page).getByRole('button', { name: '차단 198.51.100.77 관리' }));
    await page.keyboard.press('Enter');
    await page.keyboard.press('Enter');
    const dialog = page.getByRole('dialog', { name: '규칙 삭제' });
    await expect(dialog).toHaveAccessibleDescription('차단 규칙 198.51.100.77을 삭제합니다.');
    await confirmWithReason(page, '규칙 삭제', '오탐으로 확인');

    await expect(notices(page)).toContainText('198.51.100.77 규칙을 삭제했습니다.');
    await expect(rules(page).getByRole('row')).toHaveCount(2);
    await expect(rules(page).locator('caption')).toBeFocused();
  });

  test('"국내만"을 사유와 함께 끄고 켠다', async ({ page }) => {
    await openLoggedIn(page, '/access-rules', { reauthenticated: true });

    await state(page).getByRole('button', { name: '국내 IP만 허용 해제' }).click();
    await confirmWithReason(page, '국내 IP만 허용 해제', '해외 행사 기간');
    await expect(notices(page)).toContainText('"관리자 접속은 국내 IP만"을 비활성화했습니다.');
    await expect(state(page).getByText('사용하지 않음', { exact: true })).toBeVisible();

    await state(page).getByRole('button', { name: '국내 IP만 허용', exact: true }).click();
    await confirmWithReason(page, '국내 IP만 허용', '행사 종료');
    await expect(state(page).getByText('사용', { exact: true })).toBeVisible();
  });

  test('국내 IP 목록을 쓸 수 없으면 "국내만"이 적용되지 않는다고 경고한다', async ({ page }) => {
    await openLoggedIn(page, '/access-rules', { reauthenticated: true, krListUnavailable: true });

    await expect(state(page)).toContainText('"국내만" 규칙이 적용되지 않고 있습니다');
    await expect(state(page)).toContainText('목록 파일이 없습니다.');
    await expect(state(page)).toContainText('203.0.113.10 (국내인지 확인할 수 없음)');
  });

  test('규칙이 없으면 표 안에서 다음 할 일을 알린다', async ({ page }) => {
    await openLoggedIn(page, '/access-rules', { reauthenticated: true, accessRules: 'empty' });

    await expect(rules(page)).toContainText(
      '규칙이 없습니다. 위의 [규칙 추가]에서 추가할 수 있습니다.',
    );
    await expect(opener(page)).toBeVisible();
  });

  test('최고관리자가 아니면 메뉴가 없고 주소로 들어와도 접근 권한 없음이다', async ({ page }) => {
    await openLoggedIn(page, '/access-rules', { superAdmin: false, permissions: ['notice:VIEW'] });

    await expect(h1(page, '접근 권한이 없습니다')).toBeVisible();
    await expect(
      nav(page).getByRole('link', { name: 'IP 접근 제어', includeHidden: true }),
    ).toHaveCount(0);
  });
});

test.describe('axe 접근성 검사 (위반 0건): IP 접근 제어', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 상태, 목록`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/access-rules', { reauthenticated: true });
      await present(page, 'main table tbody tr');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 적용되지 않는 "국내만" 경고와 입력 오류`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/access-rules', { reauthenticated: true, krListUnavailable: true });
      await present(page, 'main table tbody tr');
      await expectNoViolations(page);
      await openAdd(page, '규칙 추가');
      await page.locator('[role="dialog"] button[type="submit"]').click();
      await present(page, '[role="dialog"] [aria-invalid="true"]');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 규칙 삭제 사유 대화상자`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/access-rules', { reauthenticated: true });
      await present(page, 'main table tbody tr');
      await page.locator('main table tbody tr:first-child button').click();
      await page.locator('[role="menuitem"]').first().click();
      await present(page, '[role="dialog"]');

      await expectNoViolations(page);
    });
  }

  test('좁은 화면(320px): 페이지 가로 스크롤이 없고 위반이 없다', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openForAxe(page, '/access-rules', { reauthenticated: true });
    await present(page, 'main table tbody tr');

    expect(
      await page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      ),
    ).toBeLessThanOrEqual(0);
    await expectNoViolations(page);
  });
});

test.describe('화면 구조: IP 접근 제어', () => {
  test('화면', async ({ page }) => {
    await openLoggedIn(page, '/access-rules', { reauthenticated: true });
    await expect(rules(page).getByRole('row')).toHaveCount(3);

    await expect(page.getByRole('main')).toMatchAriaSnapshot(`
      - heading "IP 접근 제어" [level=1]
      - paragraph
      - region "현재 상태":
        - heading "현재 상태" [level=2]
        - definition:
          - button "국내 IP만 허용 해제"
      - region "규칙 목록":
        - heading "규칙 목록" [level=2]
        - button "규칙 추가"
        - search:
          - combobox "종류"
          - checkbox "만료된 규칙도 보기"
          - button "적용"
        - table:
          - rowgroup:
            - row:
              - columnheader "IP 주소나 대역"
              - columnheader "종류"
              - columnheader "적용 범위"
              - columnheader "만료"
              - columnheader "사유"
              - columnheader "추가한 시각"
              - columnheader "관리"
      - status
    `);

    const dialog = await openAdd(page, '규칙 추가');
    await expect(dialog).toMatchAriaSnapshot(`
      - heading "규칙 추가" [level=2]
      - button "닫기"
      - combobox "종류"
      - textbox "IP 주소나 대역 (필수)"
      - combobox "적용 범위"
      - radiogroup "적용 기간":
        - radio "삭제할 때까지 적용" [checked]
        - radio "만료일 정함"
      - textbox "사유 (필수)"
      - button "저장 전 미리 보기"
      - status
      - button "취소"
      - button "규칙 추가"
    `);
  });
});

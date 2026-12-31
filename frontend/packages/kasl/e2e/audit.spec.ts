import { type Page, expect, test } from '@playwright/test';
import {
  LOCALHOST,
  dialogTitled,
  expectNoViolations,
  h1,
  liveRegion,
  openForAxe,
  openLoggedIn,
  present,
  tabTo,
  useTheme,
  menuLink,
} from './auth-helpers.ts';
import { searchBox } from './picker-helpers.ts';
import { expectNoViolationsInThemes, textContrast } from './axe.ts';
import { chooseOption, expectChosen, optionsOf } from './select-helpers.ts';

/**
 * 감사 로그 조회(`/audit-logs`)와 봉인(`/audit-logs/seals`)의 E2E.
 * 가짜 API의 처음 상태: 기록 69건(매일 봉인 검증의 실행 기록 한 행 포함). 그 가운데 "개인정보 목록 조회" 세 줄은 같은 사람이 5분 안에 넘겨 본 것이라
 * 화면에서 한 줄로 묶인다 (`styleguide/fake-review.ts`).
 */
test.use({ baseURL: LOCALHOST });

const nav = (page: Page) => page.getByRole('navigation', { name: '관리자 메뉴' });
const notices = (page: Page) => page.getByRole('region', { name: '알림', exact: true });
const table = (page: Page) => page.getByRole('table', { name: /감사 로그 기록/ });
const filters = (page: Page) => page.getByRole('search', { name: '조회 조건' });

test.describe('감사 로그', () => {
  test('메뉴로 들어가면 최신 순으로 보이고, 넘겨 본 목록 조회는 한 줄로 묶인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/');

    await (await menuLink(page, '감사 로그')).click();

    await expect(h1(page, '감사 로그')).toBeFocused();
    await expect(page).toHaveTitle('감사 로그 - 데모문화재단');
    await expect(table(page)).toContainText('모두 69건');
    // 50건 가운데 세 줄이 한 줄로 묶여 48줄 + 머리 줄
    await expect(table(page).getByRole('row')).toHaveCount(49);
    await expect(table(page).getByRole('row').nth(1)).toContainText('로그인');
    const grouped = table(page).getByRole('row').filter({ hasText: '개인정보 목록 조회' });
    await expect(grouped).toHaveCount(1);
    // 코드 대신 이름: 횟수는 "(N회)", 정보주체는 종류 이름과 수, 일시 칸에는 KST를 붙이지 않는다
    await expect(grouped).toContainText('(3회)');
    await expect(grouped).toContainText('양식 제출 6건');
    await expect(grouped).not.toContainText('personal-data.list');
    await expect(grouped).not.toContainText('KST');
    await expect(table(page).getByRole('columnheader', { name: '일시' })).toBeVisible();
    await expect(table(page).getByRole('row').nth(1)).toContainText('김관리 · 관리자');
    // 사유와 IP 주소는 표에 두지 않고 [자세히]에서 본다
    const roleChange = table(page).getByRole('row').filter({ hasText: '역할 변경' });
    await expect(roleChange).not.toContainText('담당 업무 변경');
    await expect(table(page)).not.toContainText('IP 주소');
  });

  test('키보드만으로: 자세한 조건을 펼쳐 조건을 넣어 조회하고 지운다. 조건은 주소에 남는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/audit-logs');

    // 기본은 기간·작업 종류·이름 검색만 보이고 나머지는 접혀 있다
    await expect(filters(page).getByRole('combobox', { name: '행위자 종류' })).toBeHidden();
    await tabTo(page, filters(page).getByText('자세한 조건', { exact: true }));
    await page.keyboard.press('Enter');
    await tabTo(page, filters(page).getByRole('combobox', { name: '행위자 종류' }));
    await chooseOption(filters(page).getByRole('combobox', { name: '행위자 종류' }), {
      label: '관리자',
    });
    // 관리자는 번호 대신 계정 목록에서 고른다. 이름 글 칸은 사라진다
    await expect(filters(page).getByRole('textbox', { name: '행위자 이름' })).toHaveCount(0);
    await tabTo(page, filters(page).getByRole('combobox', { name: '관리자', exact: true }));
    await chooseOption(filters(page).getByRole('combobox', { name: '관리자', exact: true }), {
      label: '이글쓴 (admin2)',
    });
    await filters(page).getByRole('textbox', { name: 'IP 주소' }).focus();
    await page.keyboard.type('198.51.100.24');
    // 정보주체는 번호 대신 대화상자에서 찾아서 고른다: 종류(폼 제출) → 검색어 → 결과 표의 라디오 → [선택]
    const subject = filters(page).getByRole('group', { name: '정보주체', exact: true });
    await tabTo(page, subject.getByRole('button', { name: '정보주체 찾기' }));
    await page.keyboard.press('Enter');
    const dialog = page.getByRole('dialog', { name: '정보주체 찾기' });
    await tabTo(page, dialog.getByRole('combobox', { name: '찾을 종류' }));
    await page.keyboard.press('ArrowDown');
    await page.keyboard.press('ArrowDown');
    await page.keyboard.press('Enter');
    await tabTo(page, searchBox(dialog));
    await page.keyboard.type('sample12@');
    // 검색 칸의 Enter는 조회가 아니라 찾기다
    await page.keyboard.press('Enter');
    await tabTo(page, dialog.getByRole('radio', { name: '문의하기 · 김민지 선택' }));
    await page.keyboard.press('Space');
    await tabTo(page, dialog.getByRole('button', { name: '선택', exact: true }));
    await page.keyboard.press('Enter');
    await expect(subject.getByRole('button', { name: '문의하기 · 김민지 제거' })).toBeVisible();
    // 입력하는 동안에는 바뀌지 않는다
    await expect(table(page)).toContainText('모두 69건');
    await tabTo(page, filters(page).getByRole('button', { name: '적용' }));
    await page.keyboard.press('Enter');

    await expect(page).toHaveURL(
      /actorType=ADMIN&actorId=2&ip=198\.51\.100\.24&subjectRef=form-submission%3A12$/,
    );
    await expect(table(page).getByRole('row')).toHaveCount(2);
    await expect(table(page)).toContainText('개인정보 상세 열람');
    // 다시 열어도 같은 조건이다
    await page.reload();
    await expect(filters(page).getByRole('textbox', { name: 'IP 주소' })).toHaveValue(
      '198.51.100.24',
    );
    await expect(table(page).getByRole('row')).toHaveCount(2);

    await page.getByRole('link', { name: '조건 초기화' }).click();
    await expect(page).toHaveURL(/\/audit-logs$/);
    await expect(table(page)).toContainText('모두 69건');
  });

  test('키보드만으로: 주소로 들어온 대상 번호는 이름을 다시 보이고, 대상은 이름·제목으로 찾아 바꿔 고른다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/audit-logs?targetType=notice&targetId=99');
    const target = filters(page).getByRole('group', { name: /^대상\(/ });
    await expect(target.getByText('공지 99 (테스트) (99번)')).toBeVisible();
    await expect(table(page)).toContainText('모두 1건');
    // 찾을 수 있는 종류에서는 대상 이름·제목 글 칸 대신 찾기를 쓴다
    await expect(filters(page).getByRole('textbox', { name: '대상 이름·제목' })).toHaveCount(0);

    await tabTo(page, target.getByRole('button', { name: / 찾기$/ }));
    await page.keyboard.press('Enter');
    const dialog = page.getByRole('dialog', { name: / 찾기$/ });
    // 이미 고른 대상이 선택된 채로 보인다
    await expect(dialog.getByRole('radio', { name: '공지 99 (테스트) (99번) 선택' })).toBeChecked();
    await expect(searchBox(dialog)).toBeFocused();
    await page.keyboard.type('공지 98');
    // 검색 칸의 Enter는 조회가 아니라 찾기다
    await page.keyboard.press('Enter');
    await tabTo(page, dialog.getByRole('radio', { name: '공지 98 (테스트) (98번) 선택' }));
    await page.keyboard.press('Space');
    await tabTo(page, dialog.getByRole('button', { name: '선택', exact: true }));
    await page.keyboard.press('Enter');
    await expect(table(page)).toContainText('모두 1건');
    await tabTo(page, filters(page).getByRole('button', { name: '적용' }));
    await page.keyboard.press('Enter');

    await expect(page).toHaveURL(/targetType=notice&targetId=98$/);
    await expect(table(page)).toContainText('공지 98 (테스트)');
  });

  test('재인증이 필요한 종류는 찾기 대화상자 위에 본인 확인 창이 뜨고, 인증하면 이어서 결과가 나온다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/audit-logs?targetType=notice&targetId=99');
    // 가짜 서버의 공지 찾기를 재인증이 필요한 종류처럼 답하게 한다
    let reauthenticated = false;
    await page.route('**/api/admin/auth/reauth/verify*', async (route) => {
      reauthenticated = true;
      await route.continue();
    });
    await page.route('**/api/admin/audit-logs/targets/notice?*', async (route) => {
      if (reauthenticated) {
        await route.continue();
        return;
      }
      await route.fulfill({
        status: 403,
        contentType: 'application/problem+json',
        body: JSON.stringify({ status: 403, code: 'reauth-required', detail: '재인증 필요' }),
      });
    });
    const target = filters(page).getByRole('group', { name: /^대상\(/ });
    await target.getByRole('button', { name: / 찾기$/ }).click();
    const dialog = page.getByRole('dialog', { name: / 찾기$/ });
    await searchBox(dialog).fill('공지 98');
    await page.keyboard.press('Enter');

    const reauth = page.getByRole('dialog', { name: '본인 확인이 필요합니다' });
    await expect(reauth.getByRole('button', { name: '패스키로 인증' })).toBeFocused();
    await page.keyboard.press('Enter');

    await expect(reauth).toBeHidden();
    await expect(dialog.getByRole('radio', { name: '공지 98 (테스트) (98번) 선택' })).toBeVisible();
  });

  test('조건을 지우고 화면이 다 바뀌기 전에 다른 조건을 골라 조회해도 고른 조건만 남는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/audit-logs?ip=198.51.100.24');
    await expect(filters(page).getByRole('textbox', { name: 'IP 주소' })).toHaveValue(
      '198.51.100.24',
    );

    // 주소가 바뀌는 화면은 전환으로 그려진다. 지운 화면을 기다리지 않고 바로 고른다
    await page.getByRole('link', { name: '조건 초기화' }).click();
    await chooseOption(filters(page).getByRole('combobox', { name: '작업 종류' }), 'auth.login');
    await filters(page).getByRole('button', { name: '적용' }).click();

    await expect(page).toHaveURL(/\/audit-logs\?action=auth\.login$/);
    await filters(page).getByText('자세한 조건', { exact: true }).click();
    await expect(filters(page).getByRole('textbox', { name: 'IP 주소' })).toHaveValue('');
  });

  test('조건에 맞는 기록이 없으면 다음 할 일을 알린다', async ({ page }) => {
    await openLoggedIn(page, '/audit-logs?ip=192.0.2.1');

    await expect(page.getByText('조건에 맞는 기록이 없습니다')).toBeVisible();
    await expect(page.getByText('기간을 넓히거나 조건을 줄여 다시 조회해 주세요.')).toBeVisible();
  });

  test('끝 날짜가 시작 날짜보다 앞이면 조회하지 않고 칸 옆에 알리며 초점을 옮긴다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/audit-logs');

    await filters(page).getByLabel('시작 날짜').fill('2026-11-10');
    await filters(page).getByLabel('끝 날짜').fill('2026-11-01');
    await filters(page).getByRole('button', { name: '적용' }).click();

    await expect(filters(page).getByLabel('끝 날짜')).toBeFocused();
    await expect(filters(page).getByLabel('끝 날짜')).toHaveAccessibleDescription(
      /끝 날짜는 시작 날짜와 같거나 뒤여야 합니다/,
    );
    await expect(page).toHaveURL(/\/audit-logs$/);
  });

  test('키보드만으로: [자세히]로 기록의 나머지를 보고 닫으면 초점이 동작 버튼으로 돌아온다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/audit-logs?action=auth.account.role-change');
    const actions = table(page).getByRole('button', { name: /^역할 변경 #\d+ 관리$/ });

    await tabTo(page, actions);
    await page.keyboard.press('Enter');
    await page.keyboard.press('Enter');
    const dialog = page.getByRole('dialog', { name: '기록 자세히 보기' });
    await expect(dialog).toContainText('Mozilla/5.0 (X11; Linux x86_64) Sample/1.0');
    // 상세 값은 이름표 목록이고 경로는 이름 옆에 원래 코드를 작게 둔다
    await expect(dialog).toContainText('변경 전');
    await expect(dialog).toContainText('행사 담당');
    await expect(dialog).toContainText('관리자 화면 (UI)');
    await expect(dialog).toContainText('관리자 · 이글쓴');
    await page.keyboard.press('Escape');

    await expect(dialog).toBeHidden();
    await expect(actions).toBeFocused();
  });

  test('쪽을 넘기면 조건은 그대로이고 알림 영역이 알린다', async ({ page }) => {
    await openLoggedIn(page, '/audit-logs?actorType=ADMIN');

    await page.getByRole('button', { name: '다음 페이지' }).click();

    await expect(page).toHaveURL(/actorType=ADMIN&page=2$/);
    await expect(liveRegion(page)).toHaveText('2페이지로 이동했습니다.');
  });

  for (const more of [false, true]) {
    test(`첫 쪽의 [이전 페이지]는 쓸 수 없어도 평소 모양대로 테두리·바탕이 없다${more ? ', 선명하게에서는 점선 테두리' : ''}`, async ({
      page,
    }) => {
      if (more) {
        await page.addInitScript(() => {
          window.localStorage.setItem('kasl-admin-contrast', 'more');
        });
      }
      await openLoggedIn(page, '/audit-logs?actorType=ADMIN');
      const previous = page.getByRole('button', { name: '이전 페이지' });
      await expect(previous).toHaveAttribute('aria-disabled', 'true');
      await previous.hover();

      const style = await previous.evaluate((element) => {
        const s = getComputedStyle(element);
        return {
          border: s.borderTopColor,
          borderStyle: s.borderTopStyle,
          background: s.backgroundColor,
          overlay: s.backgroundImage,
        };
      });
      expect(style.background).toBe('rgba(0, 0, 0, 0)');
      // 쪽 이동의 마우스 바탕(반투명 겹침)도 쓸 수 없으면 없다
      expect(style.overlay).toBe('none');
      if (more) {
        expect(style.borderStyle).toBe('dashed');
        expect(style.border).not.toBe('rgba(0, 0, 0, 0)');
      } else {
        expect(style.border).toBe('rgba(0, 0, 0, 0)');
      }
      expect(await textContrast(previous)).toBeGreaterThanOrEqual(4.5);
    });
  }

  test('매일 봉인 검증은 실행마다 한 행이고 검증한 범위와 "모두 이상 없음"을 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/audit-logs?action=audit.seal.verify');

    await expect(table(page).getByRole('row')).toHaveCount(2);
    const line = table(page).getByRole('row').nth(1);
    await expect(line).toContainText('감사 로그 일일 기록 1 ~ 3번');
    await expect(line).toContainText('3개 모두 이상 없음');
    await expect(line).toContainText('자동 처리(감사 로그 위·변조 매일 검증)');
  });

  test('기록이 변경된 봉인이 있으면 실행 기록 행에 위험 배지로 보이고, 키보드로 연 [자세히]에 범위·결과별 수·봉인 번호가 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/audit-logs?action=audit.seal.verify', { sealMismatch: 2 });
    const line = table(page).getByRole('row').nth(1);
    await expect(line.locator('[data-kasl-audit-seal-result]')).toHaveText(
      '일일 기록 1개가 변경됨(2번)',
    );
    await expect(line).not.toContainText('모두 이상 없음');

    await tabTo(
      page,
      table(page).getByRole('button', { name: /^감사 로그 위·변조 검증 #\d+ 관리$/ }),
    );
    await page.keyboard.press('Enter');
    await page.getByRole('menuitem', { name: '자세히' }).click();

    const dialog = dialogTitled(page, 'dialog', '기록 자세히 보기');
    await expect(dialog).toContainText('일일 기록 1개가 변경됨(2번)');
    await expect(dialog).toContainText('처음 일일 기록 번호');
    await expect(dialog).toContainText('이상 없음 2, 기록이 변경됨 1');
    await expect(dialog).toContainText('내용이 변경된 일일 기록 번호');
  });

  test('최고관리자가 아니면 메뉴가 없고 주소로 들어와도 접근 권한 없음이다', async ({ page }) => {
    await openLoggedIn(page, '/audit-logs', { superAdmin: false, permissions: ['notice:VIEW'] });

    await expect(h1(page, '접근 권한이 없습니다')).toBeVisible();
    await expect(
      nav(page).getByRole('link', { name: '감사 로그', includeHidden: true }),
    ).toHaveCount(0);
  });
});

test.describe('감사 로그 위·변조 검증', () => {
  test('봉인을 검증하면 결과를 글자와 알림으로 알린다. 변경된 기록은 "기록이 변경됨"이다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/audit-logs', { sealMismatch: 2 });
    // 봉인 화면으로 가는 길은 목록 위의 봉인 상태 상자다
    await page.getByRole('link', { name: '위·변조 검증 결과 보기' }).click();
    await expect(h1(page, '감사 로그 위·변조 검증')).toBeFocused();
    const seals = page.getByRole('table', { name: /일일 기록 목록/ });
    await expect(seals.getByRole('row')).toHaveCount(4);

    await tabTo(page, page.getByRole('button', { name: '일일 기록 3번 검증' }));
    await page.keyboard.press('Enter');
    await expect(notices(page)).toContainText('일일 기록 3번을 검증했습니다. 결과: 이상 없음');
    await expect(page.getByRole('button', { name: '일일 기록 3번 검증' })).toBeFocused();
    // 이상이 없으면 알림 자리도 없다
    await expect(page.getByRole('main').getByRole('alert')).toHaveCount(0);

    await page.getByRole('button', { name: '일일 기록 2번 검증' }).click();
    await expect(seals.getByRole('row').filter({ hasText: '일일 기록 2번' })).toContainText(
      '기록이 변경됨',
    );
    await expect(liveRegion(page)).toHaveText('일일 기록 2번을 검증했습니다. 결과: 기록이 변경됨');
    // 바뀐 기록이 있으면 바로 할 일을 화면에서 알린다
    await expect(
      page.getByRole('alert').filter({ hasText: '감사 로그의 위·변조가 의심됩니다' }),
    ).toBeVisible();
  });

  test('[전체 봉인 검증]은 서버가 뒤에서 진행하고, 화면은 진행을 보인 뒤 결과와 날짜를 "검증 결과" 열에 쓴다. 새로 고쳐도 남고 감사 로그의 봉인 상자가 경고한다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/audit-logs', { sealMismatch: 2 });
    const box = page.locator('[data-kasl-audit-seal-box]');
    await expect(box).toContainText('일일 기록 3개');
    await expect(box).toContainText('아직 검증한 기록이 없습니다.');
    await expect(box).not.toHaveAttribute('role', 'alert');
    await box.getByRole('link', { name: '위·변조 검증 결과 보기' }).click();

    const seals = page.getByRole('table', { name: /일일 기록 목록/ });
    await expect(seals.getByRole('row').filter({ hasText: '일일 기록 1번' })).toContainText(
      '아직 검증하지 않음',
    );
    const all = page.getByRole('button', { name: '전체 검증' });
    await expect(all).toHaveAccessibleDescription(/서버가 진행하므로/);
    await tabTo(page, all);
    await page.keyboard.press('Enter');

    await expect(notices(page)).toContainText('전체 검증을 시작했습니다.');
    // 진행 중에는 진행 막대와 "n개 가운데 m개"가 보이고, 다시 시작할 수 없는 이유가 버튼에 이어진다
    await expect(page.locator('[data-kasl-seal-check-progress] progress')).toBeVisible();
    await expect(page.locator('[data-kasl-seal-check-progress]')).toContainText(
      /일일 기록 3개 가운데 \d개를 검증했습니다/,
    );
    await expect(all).toHaveAttribute('aria-disabled', 'true');
    await expect(all).toHaveAccessibleDescription(/진행 중인 검증이 끝나면/);

    await expect(notices(page)).toContainText('전체 검증을 마쳤습니다.');
    await expect(page.locator('[data-kasl-seal-check-progress]')).toHaveCount(0);
    const row1 = seals.getByRole('row').filter({ hasText: '일일 기록 1번' });
    await expect(row1).toContainText('이상 없음');
    await expect(row1).toContainText(/검증$/);
    await expect(seals.getByRole('row').filter({ hasText: '일일 기록 2번' })).toContainText(
      '기록이 변경됨',
    );
    await expect(
      page.getByRole('alert').filter({ hasText: '감사 로그의 위·변조가 의심됩니다' }),
    ).toBeVisible();

    // 결과는 서버 기록이라 새로 고쳐도 남는다
    await page.reload();
    await expect(h1(page, '감사 로그 위·변조 검증')).toBeVisible();
    await expect(seals.getByRole('row').filter({ hasText: '일일 기록 2번' })).toContainText(
      '기록이 변경됨',
    );
    await expect(seals.getByRole('row').filter({ hasText: '일일 기록 3번' })).toContainText(
      '이상 없음',
    );

    // 감사 로그로 돌아가면 봉인 상자가 위험 경고가 되고 마지막 검증 날짜를 보인다
    await page.getByRole('link', { name: '감사 로그로 돌아가기' }).click();
    await expect(box).toHaveAttribute('role', 'alert');
    await expect(box).toContainText('일일 기록 2번의 내용이 저장할 때와 다릅니다');
    await expect(box).toContainText('마지막 검증:');
    await page.reload();
    await expect(box).toHaveAttribute('role', 'alert');
  });
});

test.describe('axe 접근성 검사 (위반 0건): 감사 로그', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 목록`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/audit-logs');
      await present(page, 'main table tbody tr');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 조건에 맞는 기록이 없는 상태`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/audit-logs?ip=192.0.2.1');
      await present(page, 'main a[href$="/audit-logs"]');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 자세히 대화상자`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/audit-logs?action=auth.account.role-change');
      await present(page, 'main table tbody tr');
      await page.locator('main table tbody tr:first-child button').click();
      await page.locator('[role="menuitem"]').first().click();
      await present(page, '[role="dialog"]');

      await expect(dialogTitled(page, 'dialog', '기록 자세히 보기')).toHaveCount(1);
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 행위자·대상을 찾아 고르는 조건`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/audit-logs?actorType=ADMIN&actorId=2&targetType=notice&targetId=99');
      await present(page, 'main [data-kasl-picked]');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 일일 기록 목록`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/audit-logs/seals');
      await present(page, 'main table tbody tr');

      await expectNoViolations(page);
    });
  }

  test('조건 없는 첫 쪽(50행)에서 확인 결과를 입력한 자세히 대화상자: 두 테마', async ({
    page,
  }) => {
    await openForAxe(page, '/audit-logs');
    await present(page, 'main table tbody tr:nth-child(40)');
    await page
      .locator('main table tbody tr')
      .filter({ hasText: '로그인' })
      .first()
      .locator('button')
      .click();
    await page.locator('[role="menuitem"]').first().click();
    await present(page, '[role="dialog"] input[name="kasl-audit-check-verdict"]');
    const dialog = page.locator('[role="dialog"]');
    await dialog.locator('input[name="kasl-audit-check-verdict"]').first().check();
    await dialog.locator('textarea').first().fill('담당자에게 확인했습니다.');
    await dialog.locator('input[type="checkbox"]').first().check();

    await expectNoViolationsInThemes(page);
  });

  for (const [name, path, ready] of [
    ['목록', '/audit-logs', 'main table tbody tr'],
    [
      '행위자·대상을 찾아 고르는 조건',
      '/audit-logs?actorType=MEMBER&targetType=notice&targetId=99',
      'main [data-kasl-picked]',
    ],
  ] as const) {
    test(`좁은 화면(320px) ${name}: 페이지 가로 스크롤이 없고 위반이 없다`, async ({ page }) => {
      await page.setViewportSize({ width: 320, height: 800 });
      await openForAxe(page, path);
      await present(page, ready);

      expect(
        await page.evaluate(
          () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
        ),
      ).toBeLessThanOrEqual(0);
      await expectNoViolations(page);
    });
  }
});

test.describe('쓸 수 없는 주 버튼의 글자 대비: 전체 봉인 검증이 진행 중일 때', () => {
  for (const theme of ['light', 'dark'] as const) {
    for (const more of [false, true]) {
      test(`${theme} 테마${more ? ' · 선명하게' : ''}: 글자 4.5:1 이상, axe 위반 없음`, async ({
        page,
      }) => {
        await useTheme(page, theme);
        if (more) {
          await page.addInitScript(() => {
            window.localStorage.setItem('kasl-admin-contrast', 'more');
          });
        }
        await openLoggedIn(page, '/audit-logs/seals');
        const all = page.getByRole('button', { name: '전체 검증' });
        await all.click();
        await expect(page.locator('[data-kasl-seal-check-progress] progress')).toBeVisible();
        await expect(all).toHaveAttribute('aria-disabled', 'true');

        // 쓸 수 없게 바뀔 때 색을 서서히 바꾸지 않는다: 바뀌는 동안 글자가 바탕에 묻힌다
        expect(await all.evaluate((element) => getComputedStyle(element).transitionProperty)).toBe(
          'none',
        );
        // axe의 color-contrast는 쓸 수 없는 요소를 건너뛰므로 직접 잰다
        expect(await textContrast(all)).toBeGreaterThanOrEqual(4.5);
        await expectNoViolations(page);
      });
    }
  }
});

test.describe('주 버튼이 다시 쓸 수 있게 될 때의 글자 대비: 전체 봉인 검증이 끝난 직후', () => {
  for (const theme of ['light', 'dark'] as const) {
    for (const more of [false, true]) {
      test(`${theme} 테마${more ? ' · 선명하게' : ''}: 색 전환 없이 바로 4.5:1 이상`, async ({
        page,
      }) => {
        await useTheme(page, theme);
        if (more) {
          await page.addInitScript(() => {
            window.localStorage.setItem('kasl-admin-contrast', 'more');
          });
        }
        await openLoggedIn(page, '/audit-logs/seals');
        const all = page.getByRole('button', { name: '전체 검증' });
        await all.click();
        await expect(all).toHaveAttribute('aria-disabled', 'true');

        // aria-disabled가 풀리는 순간을 화면 안에서 잡고, 다음 화면 갱신 두 번 뒤(전환이 있었다면 섞이는 중)의 상태를 본다.
        // 애니메이션이 끝나기를 기다리지 않는다
        const settled = await all.evaluate(
          (element) =>
            new Promise<{ colorTransition: boolean; animations: number }>((resolve) => {
              const frame = () =>
                new Promise<void>((done) => {
                  requestAnimationFrame(() => {
                    done();
                  });
                });
              // 전환이 없으면 계산된 값은 기본값 `all 0s`다(쓸 수 없는 동안에만 `transition-none`).
              // 길이가 0보다 긴 전환이 하나라도 있으면 색이 서서히 바뀐다
              const transitions = (style: CSSStyleDeclaration) =>
                style.transitionProperty !== 'none' &&
                style.transitionDuration.split(',').some((value) => Number.parseFloat(value) > 0);
              const measure = async () => {
                await frame();
                await frame();
                resolve({
                  colorTransition: transitions(getComputedStyle(element)),
                  animations: element.getAnimations().length,
                });
              };
              if (element.getAttribute('aria-disabled') !== 'true') {
                void measure();
                return;
              }
              const observer = new MutationObserver(() => {
                if (element.getAttribute('aria-disabled') === 'true') return;
                observer.disconnect();
                void measure();
              });
              observer.observe(element, { attributes: true, attributeFilter: ['aria-disabled'] });
            }),
        );
        expect(settled).toEqual({ colorTransition: false, animations: 0 });
        // 진행 중인 애니메이션이 없으므로 textContrast도 기다리지 않고 지금 색으로 잰다
        expect(await textContrast(all)).toBeGreaterThanOrEqual(4.5);
      });
    }
  }
});

test.describe('필터의 선택지', () => {
  test('작업 종류와 대상 종류는 지금 기록에 나온 값에서 고르고 [적용]을 눌러야 적용된다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/audit-logs');
    const form = page.getByRole('search', { name: '조회 조건' });
    const action = form.getByRole('combobox', { name: '작업 종류' });

    await expect(optionsOf(action, '로그인')).toHaveCount(1);
    await expectChosen(action, '');
    await chooseOption(action, 'auth.login');
    await expect(page).not.toHaveURL(/action=/);
    await form.getByRole('button', { name: '적용' }).click();

    await expect(page).toHaveURL(/action=auth\.login/);
    await expect(table(page).getByRole('row').nth(1)).toContainText('로그인');
    await expectChosen(action, 'auth.login');
  });
});

test.describe('화면 구조: 감사 로그', () => {
  test('목록', async ({ page }) => {
    await openLoggedIn(page, '/audit-logs?ip=198.51.100.77');
    await expect(table(page).getByRole('row')).toHaveCount(2);

    await expect(page.getByRole('main')).toMatchAriaSnapshot(`
      - heading "감사 로그" [level=1]
      - paragraph
      - heading "감사 로그 위·변조 검증" [level=2]
      - paragraph
      - paragraph
      - link "위·변조 검증 결과 보기"
      - search "조회 조건":
        - textbox "시작 날짜"
        - textbox "끝 날짜"
        - paragraph
        - combobox "작업 종류"
        - searchbox "이름 검색"
        - paragraph
        - group:
          - combobox "행위자 종류"
          - textbox "행위자 이름"
          - paragraph
          - textbox "IP 주소"
          - paragraph
          - combobox "대상 종류"
          - textbox "대상 이름·제목"
          - paragraph
          - group "정보주체":
            - paragraph
            - button "정보주체 찾기"
        - button "적용"
        - link "조건 초기화"
    `);
    // 표는 넘칠 때만 상자가 region이 되므로 글꼴·브라우저에 따라 main 바로 아래가 아닐 수 있다. 표만 따로 본다
    await expect(table(page)).toMatchAriaSnapshot(`
      - table:
        - rowgroup:
          - row:
            - columnheader "일시"
            - columnheader "작업"
            - columnheader "행위자"
            - columnheader "대상"
            - columnheader "정보주체"
            - columnheader "관리"
    `);
  });
});

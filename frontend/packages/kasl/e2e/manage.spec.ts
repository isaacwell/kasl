import { type Page, expect, test } from '@playwright/test';
import {
  actionStatus,
  LOCALHOST,
  closeFailure,
  dialogTitled,
  expandMenuGroups,
  expectNoViolations,
  failureDialog,
  h1,
  liveRegion,
  menuLink,
  openLoggedIn,
  openMailLink,
  openTab,
  tabTo,
  useTheme,
} from './auth-helpers.ts';
import {
  expectForcedStateMark,
  expectNoForcedStateMark,
  expectNormalFill,
} from './forced-colors.ts';
import { chooseOption } from './select-helpers.ts';

/**
 * 계정 관리와 역할·권한 편집(최고관리자 전용)의 E2E.
 * 계정·역할 API는 조회부터 재인증이 필요해 화면에 들어갈 때 재인증 창이 낀다.
 */
test.use({ baseURL: LOCALHOST });

const notices = (page: Page) => page.getByRole('region', { name: '알림', exact: true });
const nav = (page: Page) => page.getByRole('navigation', { name: '관리자 메뉴' });

/** 사유 입력 대화상자에 사유를 적고 확인한다 */
async function confirmWithReason(page: Page, title: string, reason: string): Promise<void> {
  const dialog = page.getByRole('dialog', { name: title });
  await expect(dialog.getByLabel('사유')).toBeFocused();
  await dialog.getByLabel('사유').fill(reason);
  await dialog.getByRole('button', { name: title }).click();
  await expect(dialog).toBeHidden();
}

test.describe('계정 관리', () => {
  test('메뉴로 들어가면 재인증을 거쳐 목록이 보인다', async ({ page }) => {
    await openLoggedIn(page, '/');

    await (await menuLink(page, '계정 관리')).click();
    const reauth = page.getByRole('dialog', { name: '본인 확인이 필요합니다' });
    await expect(reauth.getByRole('button', { name: '패스키로 인증' })).toBeFocused();
    await page.keyboard.press('Enter');

    await expect(h1(page, '계정 관리')).toBeVisible();
    await expect(page).toHaveTitle('계정 관리 - 데모문화재단');
    // 관리자의 이름·이메일도 개인정보라 개인정보 화면의 공통 안내가 보인다
    await expect(page.locator('main [data-kasl-personal-data-notice]')).toContainText(
      '개인정보가 표시되는 화면입니다. 업무에 필요할 때만 열어 주세요. 누가 언제 열람했는지 감사 로그에 남습니다.',
    );
    const table = page.getByRole('table');
    await expect(table.getByRole('row')).toHaveCount(7);
    const row = (name: string) => table.getByRole('row').filter({ hasText: name });
    await expect(row('이글쓴')).toContainText('활성');
    await expect(row('박행사')).toContainText('초대 대기');
    await expect(row('박행사')).toContainText('발송 실패');
    await expect(row('최퇴직')).toContainText('정지');
    await expect(row('정임시')).toContainText('사용 기한 지남');
    await expect(row('한잠김')).toContainText('잠김');
  });

  test('초대 → 메일의 링크 → 초대받은 사람이 패스키를 등록한다', async ({ page, context }) => {
    await openLoggedIn(page, '/accounts', { reauthenticated: true });

    // 계정 만들기: 부여 사유가 필수다
    await page.getByRole('link', { name: '계정 만들기' }).click();
    await expect(h1(page, '계정 만들기')).toBeFocused();
    await expect(page.getByText(/한 사람에게 한 계정만 만듭니다/)).toBeVisible();
    await page.getByLabel('아이디').fill('newbie');
    await page.getByRole('textbox', { name: '이름 (필수)', exact: true }).fill('새 직원');
    await page.getByLabel('이메일').fill('newbie@example.org');
    await chooseOption(page.getByRole('combobox', { name: '역할' }), { label: '콘텐츠 담당자' });
    await page.getByRole('button', { name: '계정 만들고 초대 이메일 보내기' }).click();
    await expect(page.getByText(/사유를 입력해 주세요/)).toBeVisible();
    await expect(page.getByLabel('부여 사유')).toBeFocused();
    await page.keyboard.type('홍보팀 입사');
    await page.getByRole('button', { name: '계정 만들고 초대 이메일 보내기' }).click();

    await expect(h1(page, '계정: 새 직원')).toBeVisible();
    await expect(notices(page)).toContainText(
      '새 직원 계정을 만들고 newbie@example.org 주소로 초대 이메일을 보냈습니다.',
    );
    await expect(page.getByRole('region', { name: '계정 정보' })).toContainText('초대 대기');

    // 초대받은 사람의 기기: 인증기가 비어 있다
    for (const credential of await context.credentials.get()) {
      await context.credentials.delete(credential.id);
    }
    await openMailLink(page, 'newbie@example.org', '관리자 계정 초대');

    await expect(h1(page, '패스키 등록')).toBeVisible();
    expect(new URL(page.url()).hash).toBe('');
    await expect(page.getByText('newbie', { exact: true })).toBeVisible();
    await expect(page.getByText(/관리자 계정에 초대받았습니다/)).toBeVisible();
    await page.getByLabel('패스키 이름').fill('내 휴대폰');
    await page.getByRole('button', { name: '패스키 등록' }).click();
    await expect(page.getByRole('heading', { name: '패스키를 등록했습니다' })).toBeFocused();
    await expect(page.getByText('FAKE-0000-CODE')).toBeVisible();
  });

  test('중지하고 재개한다. 사유 입력 대화상자를 거친다', async ({ page }) => {
    await openLoggedIn(page, '/accounts/2?tab=access', { reauthenticated: true });
    await expect(h1(page, '계정: 이글쓴')).toBeVisible();

    await page.getByRole('button', { name: '계정 정지' }).click();
    const dialog = page.getByRole('dialog', { name: '계정 정지' });
    await expect(dialog).toContainText('모든 기기에서 로그아웃되고 다시 로그인할 수 없습니다.');
    // 사유가 없으면 진행하지 않는다
    await dialog.getByRole('button', { name: '계정 정지' }).click();
    await expect(dialog.getByText(/사유를 입력해 주세요/)).toBeVisible();
    await confirmWithReason(page, '계정 정지', '퇴직');

    await expect(actionStatus(page, '이글쓴 계정을 정지했습니다.')).toBeInViewport();
    await openTab(page, '계정 정보');
    await expect(page.getByRole('region', { name: '계정 정보' })).toContainText('정지');
    await openTab(page, '역할과 정지');
    await page.getByRole('button', { name: '계정 정지 해제' }).click();
    await confirmWithReason(page, '계정 정지 해제', '복직');

    await expect(actionStatus(page, '이글쓴 계정의 정지를 해제했습니다.')).toBeInViewport();
    await expect(page.getByRole('button', { name: '계정 정지' })).toBeVisible();
  });

  test('역할을 바꾼다', async ({ page }) => {
    await openLoggedIn(page, '/accounts/2?tab=access', { reauthenticated: true });

    await chooseOption(page.getByRole('combobox', { name: '역할' }), { label: '행사 담당' });
    await page.getByRole('button', { name: '역할 변경' }).click();
    await expect(page.getByRole('dialog', { name: '역할 변경' })).toContainText(
      '모든 기기에서 로그아웃되고',
    );
    await confirmWithReason(page, '역할 변경', '담당 업무 변경');

    await expect(
      actionStatus(page, '이글쓴 계정의 역할을 변경했습니다: 행사 담당'),
    ).toBeInViewport();
    await openTab(page, '계정 정보');
    await expect(page.getByRole('region', { name: '계정 정보' })).toContainText('행사 담당');
  });

  test('이름을 고쳐 저장하면 새 이름의 결과가 누른 버튼 가까이에 보인다', async ({ page }) => {
    await openLoggedIn(page, '/accounts/2', { reauthenticated: true });

    const form = page.getByRole('region', { name: '정보 수정' });
    await form.getByRole('textbox', { name: /이름/ }).fill('이작가');
    await form.getByRole('button', { name: '수정 내용 저장' }).click();
    await confirmWithReason(page, '계정 정보 수정', '개명');
    await expect(actionStatus(page, '이작가 계정의 정보를 저장했습니다.')).toBeInViewport();
    await expect(h1(page, '계정: 이작가')).toBeVisible();
  });

  test('다른 관리자가 먼저 고쳤으면(409) 알리고 최신 내용을 다시 불러온다', async ({ page }) => {
    await openLoggedIn(page, '/accounts/2?tab=access', { reauthenticated: true });
    await expect(h1(page, '계정: 이글쓴')).toBeVisible();
    await page.request.post('/__fake/world', { data: { touchAccount: 2 } });
    // 다시 불러오기를 늦춘다. "다시 불러왔습니다"는 다 불러온 뒤에 알려야 한다. 먼저 알리면 그 사이에 연 대화상자가
    // 다시 불러온 내용으로 화면을 새로 그릴 때 닫힌다
    await page.route('**/api/admin/accounts/2', async (route) => {
      if (route.request().method() === 'GET') await new Promise((done) => setTimeout(done, 500));
      await route.fallback();
    });

    await page.getByRole('button', { name: '계정 정지' }).click();
    await confirmWithReason(page, '계정 정지', '퇴직');

    await expect(failureDialog(page)).toContainText('다른 곳에서 먼저 수정했습니다.');
    await expect(failureDialog(page)).toContainText('최신 내용을 다시 불러왔습니다.');
    await closeFailure(page);
    // 다시 불러온 버전으로 다시 하면 된다
    await page.getByRole('button', { name: '계정 정지' }).click();
    await confirmWithReason(page, '계정 정지', '퇴직');
    await expect(actionStatus(page, '이글쓴 계정을 정지했습니다.')).toBeInViewport();
  });

  test('발송에 실패한 초대는 목록에서 바로 다시 보낸다', async ({ page }) => {
    await openLoggedIn(page, '/accounts', { reauthenticated: true });
    const row = page.getByRole('table').getByRole('row').filter({ hasText: '박행사' });
    await expect(row).toContainText('발송 실패');

    await row.getByRole('button', { name: '박행사 초대 이메일 다시 보내기' }).click();
    await confirmWithReason(page, '초대 이메일 다시 보내기', '메일 서버 복구 뒤 재발송');

    await expect(notices(page)).toContainText('박행사 계정에 초대 이메일을 다시 보냈습니다.');
    await expect(row).toContainText('보냄');
    await expect(row.getByRole('button', { name: /다시 보내기/ })).toHaveCount(0);
  });

  test('재설정 링크 발급은 미리 경고하고, 발급하면 초대 대기로 돌아간다', async ({ page }) => {
    await openLoggedIn(page, '/accounts/2?tab=login', { reauthenticated: true });
    await expect(
      page.getByText(/ 즉시 이 계정의 패스키와 복구 코드가 모두 무효가 되고/),
    ).toBeVisible();

    await page.getByRole('button', { name: '재설정 링크 발급' }).click();
    await confirmWithReason(page, '재설정 링크 발급', '기기 분실');

    await expect(actionStatus(page, '재설정 링크를 이메일로 보냈습니다.')).toBeInViewport();
    await openTab(page, '계정 정보');
    const info = page.getByRole('region', { name: '계정 정보' });
    await expect(info).toContainText('초대 대기');
    await expect(info).toContainText('0개');
  });

  test('자기 계정은 중지·역할 변경·재설정 링크 버튼이 없고 이유를 적는다', async ({ page }) => {
    await openLoggedIn(page, '/accounts/1?tab=access', { reauthenticated: true });

    await expect(h1(page, '계정: 김관리')).toBeVisible();
    await expect(
      page.getByText(/스스로 권한을 높이는 것을 방지하기 위해 자기 역할은 변경할 수 없습니다/),
    ).toBeVisible();
    await expect(page.getByText(/자기 계정은 정지할 수 없습니다/)).toBeVisible();
    await expect(page.getByRole('button', { name: '계정 정지' })).toHaveCount(0);
    await openTab(page, '로그인 링크와 로그인 상태');
    await expect(
      page.getByText('자기 계정의 패스키와 복구 코드는 내 계정에서 관리합니다.'),
    ).toBeVisible();
    await expect(page.getByRole('button', { name: '재설정 링크 발급' })).toHaveCount(0);
    // 최고관리자 계정에는 사용 기한도 묻지 않는다
    await openTab(page, '계정 정보');
    await expect(
      page.getByText('최고관리자 계정에는 사용 기한을 설정하지 않습니다.'),
    ).toBeVisible();
    await expect(page.getByRole('radio', { name: '기한 정함' })).toHaveCount(0);
  });

  test('검색하고 쪽을 옮긴다', async ({ page }) => {
    await openLoggedIn(page, '/accounts', { reauthenticated: true, extraAccounts: 20 });
    const table = page.getByRole('table');
    await expect(table.getByRole('row')).toHaveCount(21);

    await page.getByRole('button', { name: '2페이지' }).click();
    await expect(table.getByRole('row')).toHaveCount(7);
    await expect(page).toHaveURL(/\/accounts\?page=2$/);
    await page.getByLabel(/계정 검색/).fill('행사');
    await page.keyboard.press('Enter');

    await expect(table.getByRole('row')).toHaveCount(2);
    await expect(table).toContainText('박행사');
    await expect(page).toHaveURL(/\/accounts\?q=/);
  });

  test('Windows 대비 테마(forced-colors)에서 목록 표의 지금 쪽과 고른 표시 개수는 채우지 않고 Highlight 테두리와 굵은 글자로 보인다', async ({
    page,
  }) => {
    await page.emulateMedia({ forcedColors: 'active' });
    await openLoggedIn(page, '/accounts?page=2', {
      reauthenticated: true,
      extraAccounts: 20,
    });
    const pages = page.getByRole('navigation', { name: '페이지 이동' });
    const currentPage = pages.getByRole('button', { name: '현재 페이지, 2페이지' });
    const sizes = page.getByRole('group', { name: '표시 개수' });
    const chosenSize = sizes.getByRole('button', { name: '20개' });
    await expect(currentPage).toHaveAttribute('aria-current', 'page');
    await expect(chosenSize).toHaveAttribute('aria-pressed', 'true');

    await expectForcedStateMark(currentPage, { weight: 700 });
    await expectForcedStateMark(chosenSize, { weight: 700 });
    // 지금 쪽이 아닌 번호와 고르지 않은 개수에는 그 테두리가 없다
    await expectNoForcedStateMark(pages.getByRole('button', { name: '1페이지', exact: true }));
    await expectNoForcedStateMark(sizes.getByRole('button', { name: '50개' }));

    // 평소 모양(대표 색 채움)은 그대로다
    await page.emulateMedia({ forcedColors: 'none' });
    await expectNormalFill(currentPage);
    await expectNormalFill(chosenSize);
  });

  test('표시 개수를 고르면 1쪽으로 돌아가 주소에 남고, 검색해도 남는다', async ({ page }) => {
    await openLoggedIn(page, '/accounts?page=2', {
      reauthenticated: true,
      extraAccounts: 20,
    });
    const table = page.getByRole('table');
    await expect(table.getByRole('row')).toHaveCount(7);
    const sizes = page.getByRole('group', { name: '표시 개수' });
    await expect(sizes.getByRole('button', { name: '20개' })).toHaveAttribute(
      'aria-pressed',
      'true',
    );

    await tabTo(page, sizes.getByRole('button', { name: '50개' }));
    await page.keyboard.press('Enter');
    await expect(page).toHaveURL(/\/accounts\?size=50$/);
    await expect(table.getByRole('row')).toHaveCount(27);
    await expect(liveRegion(page)).toHaveText('50개씩 표시합니다.');
    await expect(sizes.getByRole('button', { name: '50개' })).toBeFocused();
    await expect(sizes.getByRole('button', { name: '50개' })).toHaveAttribute(
      'aria-pressed',
      'true',
    );
    // 한 쪽에 모두 들어가면 쪽 이동은 없다
    await expect(page.getByRole('navigation', { name: '페이지 이동' })).toHaveCount(0);

    await page.getByLabel(/계정 검색/).fill('행사');
    await page.keyboard.press('Enter');
    await expect(page).toHaveURL(/\/accounts\?q=.+&size=50$/);
    await expect(table.getByRole('row')).toHaveCount(2);
  });

  test('최고관리자가 아니면 메뉴가 없고 주소로 들어와도 접근 권한 없음이다', async ({ page }) => {
    await openLoggedIn(page, '/accounts', { superAdmin: false, permissions: ['notice:VIEW'] });

    await expect(h1(page, '접근 권한이 없습니다')).toBeVisible();
    await expect(
      nav(page).getByRole('link', { name: '계정 관리', includeHidden: true }),
    ).toHaveCount(0);
    await expect(
      nav(page).getByRole('link', { name: '역할과 권한', includeHidden: true }),
    ).toHaveCount(0);
  });
});

test.describe('역할과 권한', () => {
  test('목록: 고정 역할, 쓰는 계정 수, 역할에 배정되지 않은 메뉴 안내', async ({ page }) => {
    await openLoggedIn(page, '/roles', { reauthenticated: true });
    const table = page.getByRole('table');
    const row = (name: string) => table.getByRole('row').filter({ hasText: name });

    await expect(row('최고관리자')).toContainText('고정 역할');
    await expect(row('최고관리자')).toContainText('모든 권한');
    await expect(row('콘텐츠 담당자')).toContainText('4개 계정');
    await expect(row('행사 담당')).toContainText('없어진 메뉴의 권한 있음');
    await expect(
      page.getByText(
        /최고관리자만 사용할 수 있습니다: 팝업존, 정보주체 요구, 개인정보 노출 점검, 게시판, 게시판 설정, 회원 관리, 신고 처리, 댓글 관리, 댓글 설정, 옛 주소 연결, 문의 관리/,
      ),
    ).toBeVisible();
  });

  test('배정되지 않은 메뉴를 "최고관리자 전용"으로 표시하면 알림에서 빠지고, 풀면 다시 나온다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/roles', { reauthenticated: true });
    const unassigned = page.getByRole('region', { name: '역할에 배정되지 않은 메뉴' });
    await expect(unassigned).toContainText(/역할에 권한을 주고, 최고관리자만 사용할 메뉴면/);

    await unassigned.getByRole('button', { name: '팝업존: 최고관리자 전용으로 표시' }).click();
    const markDialog = page.getByRole('dialog', { name: '팝업존: 최고관리자 전용으로 표시' });
    await expect(markDialog.getByLabel('사유')).toBeFocused();
    await markDialog.getByLabel('사유').fill('팝업존은 최고관리자가 직접 관리');
    await markDialog.getByRole('button', { name: '표시', exact: true }).click();
    await expect(markDialog).toBeHidden();

    await expect(unassigned).not.toContainText('팝업존');
    const marked = page.getByRole('region', { name: '최고관리자 전용 메뉴' });
    await expect(marked).toContainText('팝업존');

    // 대시보드의 알림에서도 빠진다
    await (await menuLink(page, '대시보드')).click();
    // 역할과 권한 화면에도 같은 이름의 영역이 있으므로 대시보드가 그려진 뒤에 본다
    await expect(nav(page).getByRole('link', { name: '대시보드' })).toHaveAttribute(
      'aria-current',
      'page',
    );
    await expect(page.getByRole('region', { name: '역할에 배정되지 않은 메뉴' })).not.toContainText(
      '팝업존',
    );

    await (await menuLink(page, '역할과 권한')).click();
    await marked.getByRole('button', { name: '팝업존: 표시 해제' }).click();
    const unmarkDialog = page.getByRole('dialog', { name: '팝업존: 표시 해제' });
    await unmarkDialog.getByLabel('사유').fill('다른 관리자도 맡게 됨');
    await unmarkDialog.getByRole('button', { name: '표시 해제', exact: true }).click();
    await expect(unmarkDialog).toBeHidden();
    await expect(unassigned).toContainText('팝업존');
    await expect(marked).toHaveCount(0);
  });

  test('키보드만으로 역할을 만든다: 권한 표를 화살표 키로 옮기며 고른다', async ({ page }) => {
    await openLoggedIn(page, '/roles', { reauthenticated: true });
    await tabTo(page, page.getByRole('link', { name: '역할 만들기' }));
    await page.keyboard.press('Enter');
    await expect(h1(page, '역할 만들기')).toBeFocused();

    await tabTo(page, page.getByLabel('역할 이름'));
    await page.keyboard.type('문의 담당');
    await page.keyboard.press('Tab');
    await page.keyboard.type('문의에 답하는 사람');

    // 표의 첫 칸(모든 메뉴의 조회)으로 들어가 화살표로 옮긴다
    const box = (name: string) => page.getByRole('checkbox', { name, exact: true });
    await tabTo(page, box('모든 메뉴의 조회'));
    await page.keyboard.press('ArrowDown');
    await expect(box('팝업존, 조회')).toBeFocused();
    // 행은 왼쪽 메뉴와 같은 업무 묶음·순서다. 콘텐츠 묶음(팝업존, 게시판, 댓글 관리, 공지 관리, 행사 신청 관리)을 지나 소통·접수 묶음으로 간다
    await page.keyboard.press('ArrowDown');
    await expect(box('게시판, 조회')).toBeFocused();
    await page.keyboard.press('ArrowDown');
    await expect(box('댓글 관리, 조회')).toBeFocused();
    await page.keyboard.press('ArrowDown');
    await expect(box('공지 관리, 조회')).toBeFocused();
    await page.keyboard.press('Space');
    await expect(box('공지 관리, 조회')).toBeChecked();
    await page.keyboard.press('ArrowDown');
    await expect(box('행사 신청 관리, 조회')).toBeFocused();
    await page.keyboard.press('ArrowDown');
    await expect(box('회원 관리, 조회')).toBeFocused();
    await page.keyboard.press('ArrowDown');
    await expect(box('신고 처리, 조회')).toBeFocused();
    await page.keyboard.press('ArrowDown');
    await expect(box('문의 관리, 조회')).toBeFocused();
    await page.keyboard.press('Space');
    // 문의 관리는 등록·수정·삭제를 쓰지 않는다. 오른쪽 화살표는 빈칸을 건너 다운로드로 간다
    await page.keyboard.press('ArrowRight');
    await expect(box('문의 관리, 다운로드')).toBeFocused();
    await page.keyboard.press('Space');
    await page.keyboard.press('Home');
    // 모든 동작 칸은 메뉴 이름 바로 다음, 조회 앞에 있다
    await expect(box('문의 관리의 모든 동작')).toBeFocused();
    await expect(box('문의 관리의 모든 동작')).toBeChecked();
    await page.keyboard.press('End');
    await expect(box('문의 관리, 다운로드')).toBeFocused();
    await expect(page.getByText('선택한 권한: 3개')).toBeVisible();
    // 일부만 고른 열은 중간 상태다
    expect(
      await box('모든 메뉴의 조회').evaluate(
        (element) => (element as HTMLInputElement).indeterminate,
      ),
    ).toBe(true);

    await tabTo(page, page.getByRole('button', { name: '역할 만들기' }));
    await page.keyboard.press('Enter');
    const reason = page.getByRole('dialog', { name: '역할 만들기' });
    await expect(reason.getByLabel('사유')).toBeFocused();
    await page.keyboard.type('문의 답변 업무 분리');
    await page.keyboard.press('Tab');
    await page.keyboard.press('Tab');
    await expect(reason.getByRole('button', { name: '역할 만들기' })).toBeFocused();
    await page.keyboard.press('Enter');

    await expect(h1(page, '역할과 권한')).toBeVisible();
    await expect(notices(page)).toContainText('문의 담당 역할을 만들었습니다.');
    const created = page.getByRole('table').getByRole('row').filter({ hasText: '문의 담당' });
    await expect(created).toContainText('3개');
    await expect(created).toContainText('0개 계정');
    // 문의 관리에 권한을 준 역할이 생겼다
    // 폼마다 생기는 메뉴(폼 접수: 문의하기, 폼 접수: 홈페이지 의견, 폼 접수: 세미나 참가 신청)는 아직 어느 역할에도 없다
    await expect(
      page.getByText(
        /최고관리자만 사용할 수 있습니다: 팝업존, 정보주체 요구, 개인정보 노출 점검, 게시판, 게시판 설정, 회원 관리, 신고 처리, 댓글 관리, 댓글 설정, 옛 주소 연결, 폼 접수: 문의하기, 폼 접수: 홈페이지 의견, 폼 접수: 세미나 참가 신청\./,
      ),
    ).toBeVisible();
  });

  test('권한을 바꿔 저장하면 세션이 끝난다고 알리고 사유를 받는다. 모든 동작·모든 메뉴 선택', async ({
    page,
  }) => {
    await openLoggedIn(page, '/roles/2', { reauthenticated: true });
    await expect(h1(page, '역할: 콘텐츠 담당자')).toBeVisible();
    await expect(page.getByText(/계정 4개가 모든 기기에서 로그아웃됩니다/)).toBeVisible();
    const box = (name: string) => page.getByRole('checkbox', { name, exact: true });
    await expect(box('공지 관리, 수정')).toBeChecked();
    await expect(box('공지 관리의 모든 동작')).toBeChecked();
    // 메뉴가 쓰지 않는 동작의 칸은 없다
    await expect(box('공지 관리, 다운로드')).toHaveCount(0);

    await box('행사 신청 관리의 모든 동작').check();
    await expect(box('행사 신청 관리, 다운로드')).toBeChecked();
    // 일부만 켜진 모든 메뉴 칸은 누르면 모두 켜지고, 한 번 더 누르면 모두 꺼진다
    await box('모든 메뉴의 삭제').click();
    await expect(box('팝업존, 삭제')).toBeChecked();
    await box('모든 메뉴의 삭제').click();
    await expect(box('공지 관리, 삭제')).not.toBeChecked();
    // 삭제를 켤 때 함께 켜진 조회는 삭제를 꺼도 남는다. 이제 다른 권한이 없으니 끌 수 있다
    await expect(box('팝업존, 조회')).toBeChecked();
    await box('팝업존, 조회').uncheck();
    // 다른 권한이 켜져 있는 메뉴의 조회는 눌러도 꺼지지 않고, 까닭을 칸의 설명으로 읽는다
    await expect(box('공지 관리, 조회')).toHaveAccessibleDescription(
      '등록·수정·삭제·다운로드 권한에는 조회가 함께 필요합니다.',
    );
    // 클릭이 막히는지 보므로 Playwright의 활성 검사를 거치지 않고 키보드로 누른다
    await box('공지 관리, 조회').focus();
    await page.keyboard.press('Space');
    await expect(box('공지 관리, 조회')).toBeChecked();
    // 공지·행사의 7개와, 삭제를 켤 때 함께 켜진 다른 메뉴 7개의 조회(팝업존은 위에서 껐다)
    await expect(page.getByText('선택한 권한: 14개')).toBeVisible();
    await page.getByRole('button', { name: '역할 저장' }).click();
    await expect(page.getByRole('dialog', { name: '역할 저장' })).toContainText(
      '계정 4개가 모두 로그아웃됩니다',
    );
    await confirmWithReason(page, '역할 저장', '행사 업무 추가');

    await expect(
      actionStatus(
        page,
        '콘텐츠 담당자 역할을 저장했습니다. 이 역할을 가진 계정 4개가 로그아웃되었습니다.',
      ),
    ).toBeInViewport();
    await expect(box('행사 신청 관리, 다운로드')).toBeChecked();
  });

  test('없어진 메뉴의 남은 권한을 보이고 정리한다', async ({ page }) => {
    await openLoggedIn(page, '/roles/3', { reauthenticated: true });
    await expect(page.getByText(/sermon:VIEW, sermon:UPDATE/)).toBeVisible();

    await page.getByRole('button', { name: '남은 권한 정리' }).click();
    await confirmWithReason(page, '남은 권한 정리', '없어진 메뉴 정리');

    await expect(actionStatus(page, '행사 담당 역할의 남은 권한을 정리했습니다.')).toBeInViewport();
    await expect(page.getByText(/sermon:VIEW/)).toHaveCount(0);
  });

  test('쓰는 계정이 있으면 지울 수 없다고 알리고, 없으면 사유를 받아 지운다', async ({ page }) => {
    await openLoggedIn(page, '/roles/2', { reauthenticated: true });
    await expect(page.getByText(/계정이 4개 있어 삭제할 수 없습니다/)).toBeVisible();
    await expect(page.getByRole('button', { name: '역할 삭제' })).toHaveCount(0);

    await page.goto('/roles/4');
    await page.getByRole('button', { name: '역할 삭제' }).click();
    await confirmWithReason(page, '역할 삭제', '쓰지 않는 역할');

    await expect(h1(page, '역할과 권한')).toBeVisible();
    await expect(notices(page)).toContainText('빈 역할 역할을 삭제했습니다.');
    await expect(
      page.getByRole('table').getByRole('row').filter({ hasText: '빈 역할' }),
    ).toHaveCount(0);
  });

  test('최고관리자 역할은 읽기 전용이고 최고관리자 전용 기능을 따로 보인다', async ({ page }) => {
    await openLoggedIn(page, '/roles/1', { reauthenticated: true });

    await expect(h1(page, '역할: 최고관리자')).toBeVisible();
    await expect(page.getByText('모든 메뉴의 모든 권한을 가집니다.')).toBeVisible();
    const exclusive = page.getByRole('region', { name: '최고관리자 전용 기능' });
    await expect(exclusive.getByRole('listitem')).toHaveText([
      '계정 관리',
      '역할과 권한',
      '감사 로그',
      '정기 점검',
      'IP 접근 제어',
      '영구 삭제',
      '개인정보 처리방침',
      '내부 관리계획',
      '사이트 설정',
      '버전 정보',
      '법적 보류',
      '시스템 점검 예정 안내',
      '운영 주체의 법적 성격',
      '웹 접근성 인증마크',
      '유출 사고 대응',
      '침해사고 기록',
      '제공 기록·대장',
      '개인정보 이용·제공 내역 통지',
      // 서버의 목록에 없는 최고관리자 메뉴(회원·신고 모듈이 있는 사이트만)
      '이용약관',
    ]);
    await expect(page.getByRole('checkbox')).toHaveCount(0);
  });
});

test.describe('대시보드의 안내', () => {
  test('패스키 1개, 이메일 미확인, 역할에 배정되지 않은 메뉴를 모아 보인다', async ({ page }) => {
    await openLoggedIn(page, '/', { reauthenticated: true, emailVerified: false });
    await page.request.post('/__fake/world', {
      data: { passkeys: [{ credentialId: 'b25seS1rZXk', name: '하나뿐인 키' }] },
    });
    await page.reload();

    await expect(page.getByText(/패스키가 1개뿐입니다/)).toBeVisible();
    await expect(page.getByText(/이메일 주소를 아직 확인하지 않았습니다/)).toBeVisible();
    const unassigned = page.getByRole('region', { name: '역할에 배정되지 않은 메뉴' });
    await expect(unassigned).toContainText('옛 주소 연결, 문의 관리');
    await unassigned.getByRole('link', { name: '역할과 권한' }).click();
    await expect(h1(page, '역할과 권한')).toBeFocused();
  });

  test('재인증하지 않았어도 재인증 창 없이 역할에 배정되지 않은 메뉴 안내가 보인다', async ({
    page,
  }) => {
    // 대시보드용 API(`/api/admin/dashboard/unassigned-menus`)는 재인증을 요구하지 않는다
    await openLoggedIn(page, '/');

    await expect(h1(page, '스타일 가이드')).toBeVisible();
    await expect(page.getByRole('region', { name: '역할에 배정되지 않은 메뉴' })).toContainText(
      '옛 주소 연결, 문의 관리',
    );
    await expect(page.getByRole('dialog')).toHaveCount(0);
  });

  test('최고관리자가 아니면 역할에 배정되지 않은 메뉴 안내가 없다', async ({ page }) => {
    await openLoggedIn(page, '/', { superAdmin: false, permissions: ['notice:VIEW'] });

    await expect(h1(page, '스타일 가이드')).toBeVisible();
    await expect(page.getByRole('region', { name: '역할에 배정되지 않은 메뉴' })).toHaveCount(0);
  });
});

test.describe('axe 접근성 검사 (위반 0건): 계정·역할 관리', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 계정 목록`, async ({ page }) => {
      await useTheme(page, theme);
      await openLoggedIn(page, '/accounts', { reauthenticated: true });
      await expect(page.getByText('모두 6명.')).toBeVisible();

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 계정 만들기 (입력 오류)`, async ({ page }) => {
      await useTheme(page, theme);
      await openLoggedIn(page, '/accounts/new', { reauthenticated: true });
      await page.getByRole('button', { name: '계정 만들고 초대 이메일 보내기' }).click();
      await expect(page.getByText('역할을 선택해 주세요.')).toBeVisible();

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 계정 상세`, async ({ page }) => {
      await useTheme(page, theme);
      await openLoggedIn(page, '/accounts/3', { reauthenticated: true });
      await expect(h1(page, '계정: 박행사')).toBeVisible();

      await expectNoViolations(page);
      for (const tab of ['역할과 정지', '로그인 링크와 로그인 상태']) {
        await openTab(page, tab);
        await expectNoViolations(page);
      }
    });

    test(`${theme} 테마: 계정 상세의 사유 입력 대화상자 (오류)`, async ({ page }) => {
      await useTheme(page, theme);
      await openLoggedIn(page, '/accounts/2?tab=login', { reauthenticated: true });
      await page.getByRole('button', { name: '재설정 링크 발급' }).click();
      await expect(dialogTitled(page, 'dialog', '재설정 링크 발급')).toBeVisible();
      await page.getByRole('button', { name: '재설정 링크 발급' }).last().click();
      await expect(page.getByText(/사유를 입력해 주세요/)).toBeVisible();

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 역할 목록 (안내 포함)`, async ({ page }) => {
      await useTheme(page, theme);
      await openLoggedIn(page, '/roles', { reauthenticated: true });
      await expect(page.getByText(/최고관리자만 사용할 수 있습니다/)).toBeVisible();

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 역할 편집 (권한 표, 없어진 메뉴 안내)`, async ({ page }) => {
      await useTheme(page, theme);
      await openLoggedIn(page, '/roles/3', { reauthenticated: true });
      await expect(page.getByText('선택한 권한: 3개')).toBeVisible();

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 최고관리자 역할`, async ({ page }) => {
      await useTheme(page, theme);
      await openLoggedIn(page, '/roles/1', { reauthenticated: true });
      await expect(page.getByText('모든 메뉴의 모든 권한을 가집니다.')).toBeVisible();

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 대시보드의 안내`, async ({ page }) => {
      await useTheme(page, theme);
      // 대시보드를 바로 연다
      await openLoggedIn(page, '/', { reauthenticated: true, emailVerified: false });
      await expect(page.getByText(/최고관리자만 사용할 수 있습니다/)).toBeVisible();

      await expectNoViolations(page);
    });
  }

  test('좁은 화면(320px): 계정 목록·상세와 역할 편집에 페이지 가로 스크롤이 없다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    const overflow = () =>
      page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      );
    await openLoggedIn(page, '/accounts', { reauthenticated: true });
    await expect(page.getByText('모두 6명.')).toBeVisible();
    expect(await overflow()).toBeLessThanOrEqual(0);

    await page.goto('/accounts/2');
    await expect(h1(page, '계정: 이글쓴')).toBeVisible();
    expect(await overflow()).toBeLessThanOrEqual(0);

    // 권한 표는 표 안에서만 가로로 움직인다
    await page.goto('/roles/2');
    await expect(page.getByText('선택한 권한: 4개')).toBeVisible();
    expect(await overflow()).toBeLessThanOrEqual(0);
    await expectNoViolations(page);
  });
});

test.describe('화면 구조: 계정·역할 관리', () => {
  test('메뉴: 업무 묶음과 개발 도구 묶음', async ({ page }) => {
    await openLoggedIn(page, '/notices');
    // 메뉴는 지금 화면이 든 묶음만 펼친다. 전체 이름·순서를 보려고 모두 편다
    await expandMenuGroups(page);

    await expect(nav(page)).toMatchAriaSnapshot(`
      - navigation "관리자 메뉴":
        - list:
          - listitem:
            - link "대시보드"
        - heading "콘텐츠" [level=2]
        - list:
          - listitem:
            - link "팝업존"
          - listitem:
            - link "게시판"
          - listitem:
            - link "댓글 관리"
          - listitem:
            - link "공지 관리"
          - listitem:
            - link "행사 신청 관리"
          - listitem:
            - link "휴지통"
        - heading "소통·접수" [level=2]
        - list:
          - listitem:
            - link "회원 관리"
          - listitem:
            - link "신고 처리"
          - listitem:
            - link "기관 요청"
          - listitem:
            - link "폼 접수"
        - heading "개인정보" [level=2]
        - list:
          - listitem:
            - link "정보주체 요구"
          - listitem:
            - link "개인정보 노출 점검"
          - listitem:
            - link "유출 사고 대응"
          - listitem:
            - link "제공 기록·대장"
          - listitem:
            - link "개인정보 처리방침"
          - listitem:
            - link "내부 관리계획"
          - listitem:
            - link "법적 보류"
        - heading "보안·점검" [level=2]
        - list:
          - listitem:
            - link "계정 관리"
          - listitem:
            - link "역할과 권한"
          - listitem:
            - link "감사 로그"
          - listitem:
            - link "정기 점검"
          - listitem:
            - link "IP 접근 제어"
        - heading "설정" [level=2]
        - list:
          - listitem:
            - link "게시판 설정"
          - listitem:
            - link "댓글 설정"
          - listitem:
            - link "옛 주소 연결"
          - listitem:
            - link "사이트 설정"
          - listitem:
            - link "시스템 점검 예정 안내"
          - listitem:
            - link "운영 주체의 법적 성격"
          - listitem:
            - link "웹 접근성 인증마크"
          - listitem:
            - link "버전 정보"
        - heading "사이트 기능" [level=2]
        - list:
          - listitem:
            - link "본문 에디터"
          - listitem:
            - link "콘텐츠 부품"
          - listitem:
            - link "기본 UI 부품"
    `);
  });

  test('메뉴 배치: 1024px(64rem) 이상이면 본문 왼쪽에 펼쳐지고, 그 아래에서는 [메뉴] 버튼으로 본문 위에서 연다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 1024, height: 800 });
    await openLoggedIn(page, '/notices');
    const toggle = nav(page).getByRole('button', { name: '메뉴', exact: true });
    const dashboard = nav(page).getByRole('link', { name: '대시보드' });
    const main = page.getByRole('main');
    await expect(toggle).toBeHidden();
    await expect(dashboard).toBeVisible();
    const wideNav = await nav(page).boundingBox();
    const wideMain = await main.boundingBox();
    expect(wideNav).not.toBeNull();
    expect(wideMain).not.toBeNull();
    if (wideNav === null || wideMain === null) return;
    expect(wideMain.x).toBeGreaterThanOrEqual(wideNav.x + wideNav.width);

    for (const width of [1000, 768]) {
      await page.setViewportSize({ width, height: 800 });
      await expect(toggle).toBeVisible();
      await expect(toggle).toHaveAttribute('aria-expanded', 'false');
      await expect(dashboard).toBeHidden();
      const narrowNav = await nav(page).boundingBox();
      const narrowMain = await main.boundingBox();
      expect(narrowNav).not.toBeNull();
      expect(narrowMain).not.toBeNull();
      if (narrowNav === null || narrowMain === null) return;
      // 메뉴 상자는 본문 위에 있고, 본문은 창 폭을 거의 다 쓴다
      expect(narrowMain.y).toBeGreaterThanOrEqual(narrowNav.y + narrowNav.height);
      expect(narrowMain.width).toBeGreaterThan(width - 40);
      await toggle.click();
      await expect(toggle).toHaveAttribute('aria-expanded', 'true');
      await expect(dashboard).toBeVisible();
      await toggle.click();
      await expect(dashboard).toBeHidden();
    }
  });

  test('계정 목록', async ({ page }) => {
    await openLoggedIn(page, '/accounts', { reauthenticated: true });
    await expect(page.getByText('모두 6명.')).toBeVisible();

    await expect(page.getByRole('main')).toMatchAriaSnapshot(`
      - heading "계정 관리" [level=1]
      - paragraph
      - link "계정 만들기"
      - search:
        - searchbox "계정 검색 (아이디, 이름, 이메일)"
        - button "검색"
      - table:
        - rowgroup:
          - row:
            - columnheader "이름과 아이디"
            - columnheader "상태"
            - columnheader "역할"
            - columnheader "마지막 로그인"
            - columnheader "패스키"
            - columnheader "초대 이메일"
            - columnheader "관리"
      - status
    `);
  });

  test('계정 상세', async ({ page }) => {
    await openLoggedIn(page, '/accounts/3', { reauthenticated: true });
    await expect(h1(page, '계정: 박행사')).toBeVisible();

    await expect(page.getByRole('main')).toMatchAriaSnapshot(`
      - navigation "현재 위치"
      - heading /^계정/ [level=1]
      - paragraph
      - link "계정 관리로 돌아가기"
      - text: /개인정보가 표시되는 화면입니다/
      - tablist "계정 상세 내용":
        - tab "계정 정보" [selected]
        - tab "역할과 정지"
        - tab "로그인 링크와 로그인 상태"
      - tabpanel "계정 정보":
        - region "계정 정보":
          - heading "계정 정보" [level=2]
        - region "정보 수정":
          - heading "정보 수정" [level=2]
          - textbox "이름 (필수)"
          - textbox "이메일 (필수)"
          - radiogroup "사용 기한":
            - radio "제한 없음" [checked]
            - radio "기한 정함"
          - button "수정 내용 저장"
      - status
    `);
    await openTab(page, '역할과 정지');
    await expect(page.getByRole('tabpanel')).toMatchAriaSnapshot(`
      - tabpanel "역할과 정지":
        - region "역할 변경":
          - heading "역할 변경" [level=2]
          - combobox "역할"
          - button "역할 변경"
        - region "정지와 정지 해제":
          - heading "정지와 정지 해제" [level=2]
          - button "계정 정지"
    `);
    await openTab(page, '로그인 링크와 로그인 상태');
    await expect(page.getByRole('tabpanel')).toMatchAriaSnapshot(`
      - tabpanel "로그인 링크와 로그인 상태":
        - region "초대·재설정 링크와 로그인 상태":
          - heading "초대·재설정 링크와 로그인 상태" [level=2]
          - button "초대 이메일 다시 보내기"
          - button "보낸 링크 취소"
          - button "모든 기기에서 로그아웃"
          - button "재설정 링크 발급"
    `);
  });

  test('역할 편집', async ({ page }) => {
    await openLoggedIn(page, '/roles/4', { reauthenticated: true });
    await expect(h1(page, '역할: 빈 역할')).toBeVisible();

    await expect(page.getByRole('main')).toMatchAriaSnapshot(`
      - navigation "현재 위치"
      - heading /^역할/ [level=1]
      - paragraph
      - link "역할과 권한으로 돌아가기"
      - textbox "역할 이름 (필수)"
      - textbox "설명"
      - region "메뉴별 권한":
        - heading "메뉴별 권한" [level=2]
        - table:
          - rowgroup:
            - row:
              - columnheader "메뉴"
              - columnheader "모든 동작"
              - columnheader "조회"
              - columnheader "등록"
              - columnheader "수정"
              - columnheader "삭제"
              - columnheader "다운로드"
          - rowgroup:
            - row:
              - rowheader "모든 메뉴"
              - cell "모든 메뉴의 조회":
                - checkbox "모든 메뉴의 조회"
              - cell "모든 메뉴의 등록":
                - checkbox "모든 메뉴의 등록"
              - cell "모든 메뉴의 수정":
                - checkbox "모든 메뉴의 수정"
              - cell "모든 메뉴의 삭제":
                - checkbox "모든 메뉴의 삭제"
              - cell "모든 메뉴의 다운로드":
                - checkbox "모든 메뉴의 다운로드"
          - rowgroup:
            - row:
              - rowheader "콘텐츠"
            - row:
              - rowheader /팝업존/
              - cell "팝업존의 모든 동작":
                - checkbox "팝업존의 모든 동작"
              - cell "팝업존, 조회":
                - checkbox "팝업존, 조회"
              - cell "팝업존, 등록":
                - checkbox "팝업존, 등록"
              - cell "팝업존, 수정":
                - checkbox "팝업존, 수정"
              - cell "팝업존, 삭제":
                - checkbox "팝업존, 삭제"
              - cell "사용 안 함"
      - button "역할 저장"
      - link "취소"
      - status
      - region "역할 삭제":
        - heading "역할 삭제" [level=2]
        - button "역할 삭제"
    `);
  });

  test('권한 표: 행 제목과 열 제목이 칸에 연결되어 있다', async ({ page }) => {
    await openLoggedIn(page, '/roles/2', { reauthenticated: true });
    const table = page.getByRole('table');
    await expect(table.getByRole('columnheader')).toHaveText([
      '메뉴',
      '모든 동작',
      '조회',
      '등록',
      '수정',
      '삭제',
      '다운로드',
    ]);

    // 칸이 속한 행의 제목(th scope="row")과 열의 제목(th scope="col")
    const headers = await page
      .getByRole('checkbox', { name: '행사 신청 관리, 수정', exact: true })
      .evaluate((element) => {
        const cell = element.closest('td');
        const row = cell?.parentElement as HTMLTableRowElement;
        const head = element.closest('table')?.tHead?.rows[0]?.cells[cell?.cellIndex ?? 0];
        return {
          row: row.cells[0]?.getAttribute('scope'),
          rowText: row.cells[0]?.textContent,
          column: head?.getAttribute('scope'),
          columnText: head?.textContent,
        };
      });
    expect(headers.row).toBe('row');
    expect(headers.rowText).toContain('행사 신청 관리');
    expect(headers.rowText).toContain('개인정보 처리');
    // 표시의 뜻과 "최소한으로 주라"는 안내가 표 위에 있다 (안전성 확보조치 기준 제5조 ①)
    await expect(page.getByText(/"개인정보 처리" 표시가 붙은 메뉴는.+최소한으로/)).toBeVisible();
    expect(headers.column).toBe('col');
    expect(headers.columnText).toBe('수정');
    await expect(liveRegion(page)).toHaveCount(1);
  });
});

import { type Locator, type Page, expect, test } from '@playwright/test';
import {
  actionStatus,
  LOCALHOST,
  SAVED_AT,
  closeFailure,
  expectNoViolations,
  failureDialog,
  h1,
  openForAxe,
  openLoggedIn,
  sentMails,
  present,
  tabTo,
  useTheme,
  world,
  openAdd,
} from './auth-helpers.ts';
import { writeNoticeThenOpen } from './incident-notice-helpers.ts';
import { searchBox } from './picker-helpers.ts';
import { chooseOption } from './select-helpers.ts';

/*
 * 회원 모듈(선택 모듈 `kasl-member`)의 관리자 화면: 회원 관리(`/members`), 초대(`/members/invites`),
 * 유출 사고의 회원 메일 통지(`/privacy-incidents/:id/member-notices`). 그리고 신고 모듈(`kasl-moderation`)의 신고 처리(`/reports`).
 * 가짜 서버의 처음 상태(`fake-member.ts`): 회원 5명(활성 3, 승인 대기 1, 정지 1), 신고 4건, 초대 1건.
 * 회원 메일 통지의 대상과 사고는 코어의 가짜(`fake-privacy-incidents.ts`)가 맡는다: 사고 1번, 회원 5명(이메일 미확인 2명).
 * 이메일을 가린 목록·집계·초대 목록과 신고 말고는 재인증이 필요하다.
 */
test.use({ baseURL: LOCALHOST });

const main = (page: Page) => page.getByRole('main');
const nav = (page: Page) => page.getByRole('navigation', { name: '관리자 메뉴' });
const notices = (page: Page) => page.getByRole('region', { name: '알림', exact: true });
const rows = (page: Page) => page.locator('main table tbody tr');
/** 요소의 화면 위 상자. 없으면 실패한다 */
async function box(locator: Locator) {
  const found = await locator.boundingBox();
  expect(found).not.toBeNull();
  return found!;
}
const middle = (rect: { y: number; height: number }) => rect.y + rect.height / 2;

async function reauthenticate(page: Page): Promise<void> {
  const reauth = page.getByRole('dialog', { name: '본인 확인이 필요합니다' });
  await expect(reauth.getByRole('button', { name: '패스키로 인증' })).toBeFocused();
  await page.keyboard.press('Enter');
  await expect(reauth).toBeHidden();
}

test.describe('회원 관리', () => {
  test('목록은 이메일을 가리고, 상세는 재인증을 거쳐 열리며 열람이 감사 로그에 남는다고 알린다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/members');

    await expect(nav(page).getByRole('link', { name: '회원 관리' })).toHaveAttribute(
      'aria-current',
      'page',
    );
    await expect(rows(page)).toHaveCount(5);
    await expect(main(page).getByText('me***@example.com')).toBeVisible();
    await expect(main(page).getByText('member@example.com')).toHaveCount(0);
    const counts = main(page).getByRole('region', { name: '회원 수' });
    await expect(counts).toContainText('전체5명');
    await expect(counts).toContainText('승인 대기1명');

    // 필터는 고르는 것만으로 바뀌지 않는다 (KWCAG 7.2.1)
    await chooseOption(page.getByRole('combobox', { name: '상태' }), { label: '승인 대기' });
    await expect(rows(page)).toHaveCount(5);
    await page.getByRole('button', { name: '적용' }).click();
    await expect(rows(page)).toHaveCount(1);
    await expect(page).toHaveURL(/status=APPROVAL_PENDING/);

    await main(page).getByRole('link', { name: '이대기' }).click();
    await reauthenticate(page);
    await expect(h1(page, '회원: 이대기')).toBeVisible();
    await expect(main(page).getByText(/누가 언제 열람했는지 감사 로그에 남습니다/)).toBeVisible();
    await expect(main(page).getByText('lee.wait@example.com')).toBeVisible();
    const extra = main(page).getByRole('region', { name: '부가 정보' });
    await expect(extra).toContainText('직분');
    await expect(extra.getByText('민감정보')).toBeVisible();
  });

  test('필터 줄: 설명 글이 붙은 칸과 없는 칸이 한 줄에 있어도 입력칸과 버튼이 같은 높이에 선다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/members');
    const filter = page.getByRole('search', { name: '회원 검색 조건' });
    const status = await box(filter.getByRole('combobox', { name: '상태' }));
    const search = await box(filter.getByRole('searchbox', { name: '검색어' }));
    const apply = await box(filter.getByRole('button', { name: '적용' }));
    // 검색어 칸 아래에만 설명 글이 있다
    await expect(filter.getByText('닉네임의 일부나 이메일 주소 전체를 입력합니다.')).toBeVisible();
    // 입력칸과 버튼의 위가 맞는다(WebKit은 선택 칸의 기본 높이가 몇 px 달라 높이는 비교하지 않는다)
    expect(Math.abs(status.y - search.y)).toBeLessThan(1);
    expect(Math.abs(apply.y - search.y)).toBeLessThan(1);
    // 칸은 같은 줄(넓은 화면)에 왼쪽부터 놓인다
    expect(search.x).toBeGreaterThan(status.x + status.width);
    expect(apply.x).toBeGreaterThan(search.x + search.width);

    // 체크박스도 첫 줄이 입력칸의 가운데에 선다(신고 처리. 레이블은 두 줄로 넘어갈 수 있다)
    await openLoggedIn(page, '/reports');
    const reports = page.getByRole('search');
    const reportStatus = await box(reports.getByRole('combobox', { name: '상태' }));
    const held = await box(
      reports.getByRole('checkbox', { name: '삭제 요청으로 내용을 보존 중인 신고만' }),
    );
    const overdue = await box(
      reports.getByRole('checkbox', { name: '결과 통지 기한을 넘긴 신고만' }),
    );
    const reportApply = await box(reports.getByRole('button', { name: '적용' }));
    // 입력칸 높이(40px)의 가운데
    expect(Math.abs(middle(held) - (reportStatus.y + 20))).toBeLessThan(1);
    // 두 번째 체크박스는 같은 칸에서 첫 체크박스 아래에 선다(칸이 늘어 [적용]이 밀리지 않게)
    expect(overdue.y).toBeGreaterThan(held.y + held.height - 1);
    expect(Math.abs(overdue.x - held.x)).toBeLessThan(1);
    expect(Math.abs(reportApply.y - reportStatus.y)).toBeLessThan(1);
  });

  test('키보드로 가입을 승인한다: 대화상자의 처음 초점, 결과 알림', async ({ page }) => {
    await openLoggedIn(page, '/members/2?tab=actions', { reauthenticated: true });
    await expect(h1(page, '회원: 이대기')).toBeVisible();

    await tabTo(page, main(page).getByRole('button', { name: '가입 승인' }));
    await page.keyboard.press('Enter');
    const dialog = page.getByRole('dialog', { name: '가입 승인' });
    await expect(dialog).toContainText('이대기 님의 가입을 승인합니다');
    await tabTo(page, dialog.getByRole('button', { name: '가입 승인' }));
    await page.keyboard.press('Enter');

    await expect(actionStatus(page, '이대기 님의 가입을 승인했습니다.')).toBeInViewport();
    await expect(main(page).getByRole('button', { name: '이용 정지' })).toBeVisible();
    await expect(main(page).getByRole('button', { name: '가입 승인' })).toHaveCount(0);
  });

  test('아동 가입 회원의 상세는 보호자의 요청·이의를 받는 순서를 안내한다. 안내의 [이용 정지]·[강제 탈퇴]에 키보드로 닿는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/members/1', { reauthenticated: true, memberChild: true });
    const guide = main(page).locator('[data-kasl-member-guardian-requests]');

    await expect(guide).toContainText('보호자(법정대리인)가 요청하거나 이의를 제기하면');
    await expect(guide).toContainText('받은 날부터 10일 안에 처리하고');
    await expect(guide).toContainText('먼저 요청한 사람이 이 회원의 보호자인지 확인합니다');
    await expect(guide).toContainText('"회원 조치" 탭의 [이용 정지]로 바로 중지하고');
    await tabTo(page, main(page).getByRole('tab', { name: '회원 정보' }));
    await page.keyboard.press('End');
    await expect(main(page).getByRole('tab', { name: '회원 조치' })).toBeFocused();
    await tabTo(page, main(page).getByRole('button', { name: '이용 정지' }));
    await tabTo(page, main(page).getByRole('button', { name: '강제 탈퇴' }));
  });

  test('사이트가 더한 구역: 회원 정보 탭의 끝에 있고, 키보드로 저장하면 구역 안의 줄이 결과를 알리며 초점은 버튼에 남는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/members/2', { reauthenticated: true });
    const section = main(page).getByRole('region', { name: '후원 등급' });
    await expect(section.getByRole('heading', { level: 2, name: '후원 등급' })).toBeVisible();
    await expect(
      main(page).getByRole('tabpanel').getByRole('heading', { level: 2 }).last(),
    ).toHaveText('후원 등급');

    await chooseOption(section.getByRole('combobox', { name: '후원 등급' }), { label: '후원' });
    await expect(section.getByText('저장하지 않은 변경이 있습니다')).toBeVisible();
    const save = section.getByRole('button', { name: '등급 저장' });
    await save.focus();
    await page.keyboard.press('Enter');
    await expect(section.getByRole('status')).toHaveText(SAVED_AT);
    await expect(section.getByRole('status')).toBeInViewport();
    await expect(save).toBeFocused();
  });

  test('아동 가입이 아닌 회원의 상세에는 보호자 요청 안내가 없다', async ({ page }) => {
    await openLoggedIn(page, '/members/2', { reauthenticated: true });
    await expect(main(page).locator('[data-kasl-member-guardian-requests]')).toHaveCount(0);
  });

  test('정지는 사유가 없으면 보내지 않고 칸으로 초점을 돌린다. 정지하면 해제 버튼이 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/members/1?tab=actions', { reauthenticated: true });

    await main(page).getByRole('button', { name: '이용 정지' }).click();
    const dialog = page.getByRole('dialog', { name: '이용 정지' });
    const reason = dialog.getByRole('textbox', { name: /^사유/ });
    await expect(reason).toBeFocused();
    // 묻는 이유: 나중의 다툼과 해제 판단에 쓴다. 늘 보이는 도움말에는 무엇을 적는지, 이유는 칸의 (?)에 있다
    await expect(reason).toHaveAccessibleDescription(/사실\(언제, 무엇을 했는지\)/);
    await dialog.getByRole('button', { name: /^사유.* 도움말$/ }).click();
    await expect(dialog.getByText(/다툼이 생겼을 때.+정지 해제를 결정할 때/)).toBeVisible();
    await dialog.getByRole('button', { name: '이용 정지' }).click();
    await expect(reason).toHaveAttribute('aria-invalid', 'true');
    await expect(reason).toBeFocused();
    await page.keyboard.type('이용 수칙 위반');
    // 회원에게 알릴 사유도 필수다: 이의를 내는 방법과 함께 이메일로 간다
    await dialog.getByRole('button', { name: '이용 정지' }).click();
    const memberNotice = dialog.getByRole('textbox', { name: /^회원에게 알릴 사유/ });
    await expect(memberNotice).toBeFocused();
    await expect(memberNotice).toHaveAccessibleDescription(
      /회원의 이메일로 전달됩니다.*신고한 사람 등 다른 사람의 개인정보는 입력하지 않습니다/,
    );
    await page.keyboard.type('이용약관 제10조를 어겼습니다.');
    await dialog.getByRole('button', { name: '이용 정지' }).click();

    await expect(actionStatus(page, '김회원 님의 이용을 정지했습니다.')).toBeInViewport();
    await expect(main(page).getByRole('button', { name: '정지 해제' })).toBeVisible();
    const list = (await (await page.request.get('/api/admin/members?status=SUSPENDED')).json()) as {
      totalItems: number;
    };
    expect(list.totalItems).toBe(2);

    // 정지 중인 상세: 이의의 결과를 알리는 방법과 사유를 보는 곳. 해제하면 회원에게 이메일이 간다고 미리 알린다
    const guide = main(page).locator('[data-kasl-suspended-guide]');
    await expect(guide).toContainText('이의를 받아들이지 않으면');
    await expect(
      guide.getByRole('link', { name: '감사 로그에서 정지한 사유 보기' }),
    ).toHaveAttribute('href', /\/audit-logs\?.*targetId=1&action=member\.suspend$/);
    await main(page).getByRole('button', { name: '정지 해제' }).click();
    await expect(page.getByRole('dialog', { name: '정지 해제' })).toContainText(
      '다시 로그인할 수 있다는 이메일이 회원에게 전달됩니다',
    );
  });

  test('정지 대화상자에 사유를 쓰다 뒤로 가면 묻고, [계속 편집]을 누르면 쓰던 칸으로 돌아온다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/members', { reauthenticated: true });
    await main(page)
      .getByRole('link', { name: /김회원/ })
      .click();
    await main(page).getByRole('tab', { name: '회원 조치' }).click();
    await main(page).getByRole('button', { name: '이용 정지' }).click();
    const dialog = page.getByRole('dialog', { name: '이용 정지' });
    const reason = dialog.getByRole('textbox', { name: /^사유/ });
    await expect(reason).toBeFocused();
    await page.keyboard.type('이용 수칙 위반');

    await page.goBack();
    const asked = page.getByRole('alertdialog', { name: '저장하지 않은 변경이 있습니다' });
    await expect(asked.getByRole('button', { name: '계속 편집' })).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(asked).toBeHidden();
    await expect(reason).toBeFocused();
    await expect(reason).toHaveValue('이용 수칙 위반');

    await page.goBack();
    await asked.getByRole('button', { name: '저장하지 않고 나가기' }).click();
    await expect(h1(page, '회원 관리')).toBeVisible();
    await expect(dialog).toBeHidden();
  });

  test('이용·제공 내역 통지: 전화로 받은 거부를 받은 방법·날과 함께 키보드로 적고, 다시 받기로 되돌린다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/members/1?tab=consents', {
      reauthenticated: true,
      memberUsageNotice: true,
    });
    const section = main(page).getByRole('region', { name: '개인정보 이용·제공 내역 통지' });
    await expect(section).toContainText('받는 중');

    await section.getByRole('button', { name: '받은 거부 기록' }).click();
    const dialog = page.getByRole('dialog', { name: '받은 거부 기록' });
    // 묻는 이유를 대화상자의 설명으로 읽는다
    await expect(dialog).toHaveAccessibleDescription(
      /정보주체가 거부 의사를 표시한 방법과 날을 기록해 둡니다/,
    );
    const methods = dialog.getByRole('radiogroup', { name: /^받은 방법/ });
    await dialog.getByRole('button', { name: '받은 거부 기록' }).click();
    await expect(methods.getByRole('radio').first()).toBeFocused();
    await expect(dialog).toContainText('받은 방법을 선택해 주세요.');
    // 설명에 신분증의 번호를 적으면 그 칸에 까닭을 알린다
    await methods.getByRole('radio', { name: '기타' }).check();
    const note = dialog.getByRole('textbox', { name: /^방법 설명/ });
    await expect(note).toHaveAccessibleDescription(/주민등록번호 등 신분증이나 증명서의 번호/);
    await note.fill('신분증 900101-1234560 확인');
    await dialog.getByRole('button', { name: '받은 거부 기록' }).click();
    await expect(dialog).toContainText('번호를 삭제하고 방법만 입력해 주세요.');
    await expect(note).toBeFocused();
    await expect(note).toHaveAttribute('aria-invalid', 'true');
    await note.fill('');
    await methods.getByRole('radio', { name: '전화' }).focus();
    await page.keyboard.press('Space');
    await expect(methods.getByRole('radio', { name: '전화' })).toBeChecked();
    await dialog.getByRole('button', { name: '받은 거부 기록' }).click();

    await expect(actionStatus(page, '통지 거부를 기록했습니다.')).toBeInViewport();
    await expect(section).toContainText('전화로 받아 관리자가 기록함');
    await expect(section.getByRole('button', { name: '다시 받겠다는 뜻 기록' })).toBeFocused();

    await page.keyboard.press('Enter');
    const accept = page.getByRole('dialog', { name: '다시 받겠다는 뜻 기록' });
    await accept.getByRole('radio', { name: '서면' }).check();
    await accept.getByRole('button', { name: '다시 받겠다는 뜻 기록' }).click();
    await expect(actionStatus(page, '다시 받겠다는 뜻을 기록했습니다.')).toBeInViewport();
    await expect(section).toContainText('받는 중');
  });

  test('이용·제공 내역 통지 대상이 아닌 사이트에서는 회원 상세에 통지 구역이 없다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/members/1?tab=consents', { reauthenticated: true });
    await expect(main(page).getByRole('region', { name: '선택 항목 동의' })).toBeVisible();
    await expect(
      main(page).getByRole('region', { name: '개인정보 이용·제공 내역 통지' }),
    ).toHaveCount(0);
  });

  test('만 14세 미만 확인됨: 사유를 받아 표시하면 이용이 멈추고 기한이 보이며, 기한 안에 되돌릴 수 있다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/members/1?tab=actions', { reauthenticated: true });

    await main(page).getByRole('button', { name: '만 14세 미만 확인됨' }).click();
    const dialog = page.getByRole('dialog', { name: '만 14세 미만 확인됨' });
    await expect(dialog).toContainText('보호자 동의의 기한과 방법을 알립니다');
    // 되돌리기 어려운 일이라 처음 초점은 취소에 있다
    await expect(dialog.getByRole('button', { name: '취소' })).toBeFocused();
    await dialog.getByRole('textbox', { name: /사유/ }).fill('보호자의 연락으로 확인');
    await dialog.getByRole('button', { name: '만 14세 미만 확인됨' }).click();

    await expect(
      actionStatus(page, '김회원 님을 만 14세 미만으로 표시하고 이용을 중지했습니다.'),
    ).toBeInViewport();
    await expect(main(page)).toContainText('보호자 동의 필요');
    await expect(main(page)).toContainText(
      '만 14세 미만 확인됨: 이용을 중지하고 보호자의 동의를 기다립니다',
    );
    await expect(main(page).getByRole('button', { name: '이용 정지' })).toHaveCount(0);

    await main(page).getByRole('button', { name: '만 14세 미만 표시 되돌리기' }).click();
    const revert = page.getByRole('dialog', { name: '만 14세 미만 표시 되돌리기' });
    await revert.getByRole('textbox', { name: /사유/ }).fill('만 14세 이상으로 확인');
    await revert.getByRole('button', { name: '만 14세 미만 표시 되돌리기' }).click();
    await expect(
      actionStatus(page, '김회원 님의 만 14세 미만 표시를 되돌렸습니다.'),
    ).toBeInViewport();
    await expect(main(page).getByRole('button', { name: '이용 정지' })).toBeVisible();
  });

  test('약관 재동의 취소: 키보드로 요청한 사람과 확인한 방법을 넣어 전에 동의한 버전으로 되돌린다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/members/1?tab=actions', {
      reauthenticated: true,
      terms: 'adverse',
      memberTermsReagreed: [2],
    });
    await expect(main(page).locator('[data-kasl-member-terms-previous]')).toContainText('버전 1');
    const button = main(page).getByRole('button', { name: '약관 재동의 취소', exact: true });
    // 언제 쓰는지를 버튼의 설명으로 읽는다
    await expect(button).toHaveAccessibleDescription(
      /미성년 회원이 보호자\(법정대리인\)의 동의 없이.*가입 자체를 취소하겠다는 요청은 \[강제 탈퇴\]/,
    );
    await tabTo(page, button);
    await page.keyboard.press('Enter');
    const dialog = page.getByRole('dialog', { name: '약관 재동의 취소' });
    await expect(dialog).toHaveAccessibleDescription(
      /버전 2에 한 동의를 취소하고, 전에 동의한 버전 1\(.*회원의 이메일로 전달됩니다/,
    );
    const self = dialog.getByRole('radio', { name: '회원 본인' });
    await expect(self).toBeFocused();
    await expect(self).not.toBeChecked();

    // 빈 채로 보내면 첫 칸부터 알린다
    const submit = dialog.getByRole('button', { name: '약관 재동의 취소', exact: true });
    await submit.click();
    await expect(dialog).toContainText('취소를 요청한 사람을 선택해 주세요.');
    await expect(self).toBeFocused();
    await page.keyboard.press('ArrowDown');
    await expect(dialog.getByRole('radio', { name: /^보호자/ })).toBeChecked();
    await submit.click();
    const verification = dialog.getByRole('textbox', { name: /^확인한 방법/ });
    await expect(verification).toBeFocused();
    await expect(verification).toHaveAttribute('aria-invalid', 'true');
    // 무엇을 적지 않는지 칸의 설명으로 읽고, 번호를 적으면 서버가 거절한 까닭이 그 칸에 붙는다
    await expect(verification).toHaveAccessibleDescription(
      /주민등록번호 등 그 안의 번호와 이름, 연락처는 입력하지 않습니다/,
    );
    await page.keyboard.type('신분증 900101-1234560 확인');
    await submit.click();
    await expect(dialog).toContainText('번호를 삭제하고 방법만 입력해 주세요.');
    await expect(verification).toBeFocused();
    await expect(verification).toHaveAttribute('aria-invalid', 'true');
    await verification.fill('');
    await page.keyboard.type('등록된 전화번호로 전화해 보호자임을 확인함');
    await tabTo(page, submit);
    await page.keyboard.press('Enter');

    await expect(
      actionStatus(page, '김회원 님의 약관 재동의를 취소하고 전에 동의한 버전 1로 되돌렸습니다.'),
    ).toBeInViewport();
    await expect(button).toHaveCount(0);
    await expect(main(page).getByRole('heading', { name: '조치' })).toBeFocused();
    await expect(main(page).locator('[data-kasl-member-terms-previous]')).toHaveCount(0);
  });

  test('약관 재동의 취소: 여러 번 다시 동의했으면 키보드로 취소할 것을 고르고, 앞의 것을 고르면 뒤의 것도 함께 취소된다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/members/1?tab=actions', {
      reauthenticated: true,
      terms: 'adverse-again',
      memberTermsReagreed: [2, 3],
    });
    const previous = main(page).locator('[data-kasl-member-terms-previous]');
    await expect(previous).toContainText(/버전 2\(.+\), 버전 1\(.+\)/);
    await main(page).getByRole('button', { name: '약관 재동의 취소', exact: true }).click();
    const dialog = page.getByRole('dialog', { name: '약관 재동의 취소' });
    const latest = dialog.getByRole('radio', { name: /^버전 3/ });
    await expect(latest).toBeFocused();
    await expect(latest).not.toBeChecked();
    const submit = dialog.getByRole('button', { name: '약관 재동의 취소', exact: true });
    await submit.click();
    await expect(dialog).toContainText('취소할 재동의를 선택해 주세요.');
    await expect(latest).toBeFocused();
    await page.keyboard.press('ArrowDown');
    const earlier = dialog.getByRole('radio', { name: /^버전 2/ });
    await expect(earlier).toBeChecked();
    await expect(earlier).toHaveAccessibleDescription(
      /버전 3에 한 동의도 함께 취소하고, 버전 1\(.+ 동의\)로 되돌립니다\./,
    );
    await dialog.getByRole('radio', { name: '회원 본인' }).check();
    await dialog.getByRole('textbox', { name: /^확인한 방법/ }).fill('가입한 이메일로 확인함');
    await submit.click();

    await expect(
      actionStatus(page, '김회원 님의 약관 재동의를 취소하고 전에 동의한 버전 1로 되돌렸습니다.'),
    ).toBeInViewport();
    await expect(previous).toHaveCount(0);
  });

  test('2단계 로그인 비활성화: 키보드로 본인을 확인한 방법과 사유를 넣어 끈다. 빈 칸과 신분증의 번호는 칸 옆에서 알린다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/members/1?tab=actions', {
      reauthenticated: true,
      memberTwoStep: true,
    });
    const button = main(page).getByRole('button', { name: '2단계 로그인 비활성화', exact: true });
    await expect(button).toHaveAccessibleDescription(
      /로그인하지 못하는 경우에만 관리자가 비활성화합니다/,
    );
    await tabTo(page, button);
    await page.keyboard.press('Enter');
    const dialog = page.getByRole('dialog', { name: '2단계 로그인 비활성화' });
    await expect(dialog).toHaveAccessibleDescription(/다른 사람의 요청을 받고 비활성화하면/);
    const verification = dialog.getByRole('textbox', {
      name: /^관리자가 회원 본인을 확인한 방법/,
    });
    const reason = dialog.getByRole('textbox', { name: /^비활성화하는 사유/ });
    await expect(verification).toBeFocused();

    const submit = dialog.getByRole('button', { name: '2단계 로그인 비활성화', exact: true });
    await submit.click();
    await expect(verification).toBeFocused();
    await expect(verification).toHaveAttribute('aria-invalid', 'true');
    await expect(reason).toHaveAttribute('aria-invalid', 'true');
    await page.keyboard.type('신분증 900101-1234560 확인');
    await reason.fill('이메일 계정을 해지함');
    await submit.click();
    await expect(verification).toBeFocused();
    await expect(verification).toHaveAttribute('aria-invalid', 'true');
    await verification.fill('방문한 회원의 신분증을 보고 확인함');
    await tabTo(page, submit);
    await page.keyboard.press('Enter');

    await expect(
      actionStatus(
        page,
        '김회원 님의 2단계 로그인을 비활성화했습니다. 회원에게 이메일로 알렸습니다.',
      ),
    ).toBeInViewport();
    await expect(button).toHaveCount(0);
    await expect(main(page).getByRole('heading', { name: '조치' })).toBeFocused();
  });

  test('다른 사람이 먼저 바꿨으면(409) 알리고 최신 내용을 다시 불러온다', async ({ page }) => {
    await openLoggedIn(page, '/members/2?tab=actions', { reauthenticated: true });
    await expect(h1(page, '회원: 이대기')).toBeVisible();
    await world(page, { touchMember: 2 });

    await main(page).getByRole('button', { name: '가입 승인' }).click();
    await page
      .getByRole('dialog', { name: '가입 승인' })
      .getByRole('button', { name: '가입 승인' })
      .click();

    await expect(failureDialog(page)).toContainText('다른 곳에서 먼저 수정했습니다');
    await closeFailure(page);
    // 다시 불러오기가 끝나 최신 내용이 그려질 때까지 작업 버튼은 쓸 수 없다. 다시 불러온 버전으로는 승인된다
    const approve = main(page).getByRole('button', { name: '가입 승인' });
    await expect(approve).toBeEnabled();
    await approve.click();
    await page
      .getByRole('dialog', { name: '가입 승인' })
      .getByRole('button', { name: '가입 승인' })
      .click();
    await expect(actionStatus(page, '이대기 님의 가입을 승인했습니다.')).toBeInViewport();
  });

  test('강제 탈퇴: 글의 처리에는 기본 선택이 없고, 끝나면 목록으로 돌아가 결과를 알린다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/members/3?tab=actions', { reauthenticated: true });

    await main(page).getByRole('button', { name: '강제 탈퇴' }).click();
    const dialog = page.getByRole('dialog', { name: '강제 탈퇴' });
    // 되돌릴 수 없는 일: 처음 초점은 취소다
    await expect(dialog.getByRole('button', { name: '취소' })).toBeFocused();
    // 초점이 버튼에 있어도 처음부터 읽게 맨 위에서 열린다: 버튼 줄은 대화상자 아래쪽에 고정되어 있다
    await expect(dialog.getByRole('heading', { name: '강제 탈퇴' })).toBeInViewport();
    expect(await dialog.evaluate((panel) => panel.scrollTop)).toBe(0);
    await expect(dialog.getByRole('button', { name: '강제 탈퇴' })).toBeInViewport();
    await expect(dialog.getByRole('radio', { checked: true })).toHaveCount(0);
    // 키보드로 옮긴 칸은 고정된 버튼 줄에 가리지 않는다
    const notice = dialog.getByRole('textbox', { name: /^회원에게 알릴 사유/ });
    await tabTo(page, notice);
    const field = await box(notice);
    const actions = await box(dialog.getByRole('button', { name: '취소' }));
    expect(field.y + field.height).toBeLessThanOrEqual(actions.y);
    // 정지한 지 3일: 의견을 받는 기간이 지나기 전이라 기다리지 않는 사유를 묻는다
    await expect(dialog.locator('[data-kasl-member-termination]')).toContainText(
      /정지했습니다\. 3일이 지났습니다\..*30일 동안 회원의 의견을 받은 뒤에/,
    );
    await dialog
      .getByRole('textbox', { name: /^기간이 지나기 전에 처리하는 사유/ })
      .fill('회원이 탈퇴를 요청함');
    await dialog.getByRole('textbox', { name: /^사유/ }).fill('본인 요청');
    await dialog
      .getByRole('textbox', { name: /^회원에게 알릴 사유/ })
      .fill('요청하신 대로 탈퇴 처리했습니다.');
    await dialog.getByRole('button', { name: '강제 탈퇴' }).click();
    await expect(
      dialog.getByText('이 회원이 작성한 글과 댓글을 남길지 삭제할지 선택해 주세요.'),
    ).toBeVisible();
    await expect(dialog.getByRole('radio', { name: /남깁니다/ })).toBeFocused();
    await dialog.getByRole('radio', { name: /모두 삭제합니다/ }).check();
    await dialog.getByRole('button', { name: '강제 탈퇴' }).click();

    await expect(h1(page, '회원 관리')).toBeVisible();
    await expect(notices(page)).toContainText('박정지 님을 탈퇴시키고 계정 정보를 삭제했습니다.');
    await expect(rows(page)).toHaveCount(4);
  });

  test('초대: 가입 방식이 초대인 사이트에서 메일을 보내고, 취소하면 목록에서 빠진다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/members/invites', {
      reauthenticated: true,
      memberSignupMode: 'INVITE',
    });
    await expect(rows(page)).toHaveCount(1);

    const dialog = await openAdd(page, '초대 보내기');
    await expect(dialog.getByRole('textbox', { name: /이메일/ })).toBeFocused();
    await dialog.getByRole('textbox', { name: /이메일/ }).fill('new.guest@example.com');
    await dialog.getByRole('button', { name: '초대 이메일 보내기' }).click();
    await expect(
      actionStatus(page, 'new.guest@example.com으로 초대 이메일을 보냈습니다.'),
    ).toBeInViewport();
    await expect(dialog).toHaveCount(0);
    await expect(main(page).getByRole('button', { name: '초대 보내기' })).toBeFocused();
    await expect(rows(page)).toHaveCount(2);
    // 목록에는 가린 주소만 보인다
    await expect(main(page).getByText('ne***@example.com')).toBeVisible();
    expect((await sentMails(page)).at(-1)?.to).toBe('new.guest@example.com');

    await main(page).getByRole('button', { name: 'ne***@example.com 관리' }).click();
    await page.getByRole('menuitem', { name: '초대 취소' }).click();
    await page
      .getByRole('alertdialog', { name: '초대 취소' })
      .getByRole('button', { name: '초대 취소' })
      .click();
    await expect(notices(page)).toContainText('ne***@example.com의 초대를 취소했습니다.');
    await expect(rows(page)).toHaveCount(1);
  });

  test('가입 방식이 초대가 아니면 [초대 보내기] 대신 까닭과 변경할 곳을 알리고, 이미 보낸 초대는 그대로 관리한다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/members/invites', { reauthenticated: true });

    await expect(main(page).getByText(/가입 방식은 초대가 아니어서/)).toBeVisible();
    await expect(main(page).getByRole('textbox', { name: /이메일/ })).toHaveCount(0);
    await expect(main(page).getByRole('button', { name: '초대 보내기' })).toHaveCount(0);
    await expect(rows(page)).toHaveCount(1);
  });

  test('메일 발송 한도 초기화: 키보드로 주소와 사유를 넣고 재인증을 거쳐 보내면 결과를 알린다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/members');
    const opener = main(page).getByRole('button', { name: '이메일 발송 한도 초기화' });
    await tabTo(page, opener);
    await page.keyboard.press('Enter');
    const reset = page.getByRole('dialog', { name: '이메일 발송 한도 초기화' });
    await tabTo(page, reset.getByRole('textbox', { name: /^이메일/ }));
    await page.keyboard.type('try@example.com');
    await tabTo(page, reset.getByRole('button', { name: '이 주소의 발송 한도 초기화' }));
    await page.keyboard.press('Enter');
    // 사유가 없으면 보내지 않고 그 칸으로 초점을 돌린다
    await expect(reset.getByLabel(/^사유/)).toBeFocused();
    await expect(reset.getByLabel(/^사유/)).toHaveAccessibleDescription(/사유를 입력해 주세요/);
    await page.keyboard.type('전화로 본인 확인');
    await tabTo(page, reset.getByRole('button', { name: '이 주소의 발송 한도 초기화' }));
    await page.keyboard.press('Enter');
    await reauthenticate(page);
    await expect(
      actionStatus(page, 'try@example.com의 이메일 발송 한도를 초기화했습니다.'),
    ).toBeInViewport();
    await expect(reset).toHaveCount(0);
    await expect(opener).toBeFocused();
  });

  test('권한: 조회만 있으면 조치와 초대 보내기가 없고, 회원 메일 통지를 열 수 없다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/members/1', {
      reauthenticated: true,
      superAdmin: false,
      permissions: ['members:VIEW'],
    });
    await expect(h1(page, '회원: 김회원')).toBeVisible();

    await expect(main(page).getByRole('tab')).toHaveText(['회원 정보', '동의 내역']);
    // 사이트가 더한 구역은 그 구역의 메뉴를 조회할 권한이 없으면 그리지 않는다
    await expect(main(page).getByRole('region', { name: '후원 등급' })).toHaveCount(0);
    await expect(main(page).getByRole('region', { name: '조치', includeHidden: true })).toHaveCount(
      0,
    );
    await expect(
      nav(page).getByRole('link', { name: '신고 처리', includeHidden: true }),
    ).toHaveCount(0);
    await page.goto('/privacy-incidents/1/member-notices');
    await expect(h1(page, '접근 권한이 없습니다')).toBeVisible();
  });
});

test.describe('신고 처리', () => {
  test('목록: 바로 차단한 신고와 기간이 끝난 임시조치를 글로 알리고 상태로 거른다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/reports');

    await expect(rows(page)).toHaveCount(5);
    const urgent = rows(page).filter({ hasText: '회원 글 3번' });
    await expect(urgent).toContainText('불법촬영물');
    await expect(urgent).toContainText('바로 숨김 처리');
    // 불법촬영물 등 신고의 제목은 언제나 숨기고 까닭을 보인다
    await expect(urgent).toContainText('제목 숨김(불법촬영물 등으로 신고된 적이 있는 게시물');
    await expect(rows(page).filter({ hasText: '회원 글 4번' })).toContainText('임시조치 기간 종료');
    // 신고한 사람은 회원·비회원의 구분만 보인다
    await expect(rows(page).filter({ hasText: '회원 글 2번' })).toContainText('회원');

    await chooseOption(page.getByRole('combobox', { name: '상태' }), { label: '접수됨' });
    await page.getByRole('button', { name: '적용' }).click();
    await expect(rows(page)).toHaveCount(1);
  });

  test('키보드로 임시조치한다: 기간 칸이 나타나고, 틀린 값은 칸 옆에서 알린다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/reports');
    await main(page).getByRole('link', { name: '회원 글 2번' }).click();
    await expect(h1(page, '신고: 회원 글 2번')).toBeFocused();

    await tabTo(page, main(page).getByRole('button', { name: '조치 입력' }));
    await page.keyboard.press('Enter');
    const form = page.getByRole('dialog', { name: '조치' });
    await expect(form.getByRole('radio').first()).toBeFocused();
    await page.keyboard.press('Space');
    await expect(form.getByRole('radio', { name: /^임시조치/ })).toBeChecked();
    const days = form.getByRole('textbox', { name: /임시조치 기간/ });
    await days.fill('31');
    await form
      .getByRole('textbox', { name: /처리 사유/ })
      .fill('권리침해인지 확인하는 동안 가립니다.');
    await form.getByRole('button', { name: '조치 저장' }).click();
    await expect(days).toHaveAccessibleDescription(/1부터 30까지의 숫자로/);
    await expect(days).toBeFocused();
    await days.fill('14');
    await tabTo(page, form.getByRole('button', { name: '조치 저장' }));
    await page.keyboard.press('Enter');

    await expect(
      actionStatus(page, '임시조치했습니다. 글이 숨김 처리되었습니다.'),
    ).toBeInViewport();
    await expect(main(page).getByRole('region', { name: '처리 기록' })).toContainText('김관리');
    await expect(page.getByRole('heading', { name: '처리 기록', exact: true })).toBeFocused();
    await expect(
      main(page).getByText('글을 숨김 처리한 사실을 작성자에게 이메일로 알렸습니다.'),
    ).toBeVisible();
    // 막은 글은 풀거나, 기간을 다시 정하거나, 지울 수 있다
    await main(page).getByRole('button', { name: '조치 입력' }).click();
    await expect(form.getByRole('radio', { name: /^임시조치 해제/ })).toBeVisible();
    const post = (await (await page.request.get('/api/admin/reports/1')).json()) as {
      status: string;
      measureUntil: string | null;
    };
    expect(post.status).toBe('BLOCKED');
    expect(post.measureUntil).not.toBeNull();
  });

  test('다른 사람이 먼저 처리했으면(409) 쓰던 사유를 남기고 알린다. [최신 내용 다시 불러오기]를 누를 때만 비운다. 끝난 신고에는 조치 폼이 없다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/reports/1');
    await world(page, { touchReport: 1 });

    await main(page).getByRole('button', { name: '조치 입력' }).click();
    const form = page.getByRole('dialog', { name: '조치' });
    await form.getByRole('radio', { name: /^조치하지 않음/ }).check();
    await form.getByRole('textbox', { name: /처리 사유/ }).fill('문제없음');
    await form.getByRole('button', { name: '조치 저장' }).click();
    await expect(form).toContainText('다른 곳에서 먼저 수정했습니다');
    const reason = form.getByRole('textbox', { name: /처리 사유/ });
    await expect(reason).toHaveValue('문제없음');
    const reload = form.getByRole('button', { name: '최신 내용 다시 불러오기' });
    await reload.click();
    await expect(reload).toHaveCount(0);
    await expect(reason).toHaveValue('');
    await expect(form.getByRole('radio').first()).toBeFocused();

    await page.goto('/reports/4');
    await expect(main(page).getByText('처리가 끝난 신고입니다')).toBeVisible();
    await expect(main(page).getByRole('region', { name: '조치' })).toHaveCount(0);
  });

  test('신고된 글의 본문을 글자로 미리 보이고, 불법촬영물 등 신고는 [내용 보기]를 눌러야 서버에 묻는다', async ({
    page,
  }) => {
    const previews: string[] = [];
    page.on('request', (request) => {
      if (/\/api\/admin\/reports\/\d+\/preview$/.test(request.url())) previews.push(request.url());
    });
    await openLoggedIn(page, '/reports/1');

    const shown = main(page).getByRole('region', { name: '신고된 글의 내용' });
    await expect(shown.getByRole('heading', { name: '신고된 글의 내용' })).toBeVisible();
    await expect(shown).toContainText('봄 나들이 사진의 내용입니다.');
    // 이미지는 그리지 않고 이름과 종류만 링크로 둔다
    await expect(shown.getByRole('link', { name: /^이미지: 봄 나들이 사진 사진/ })).toBeVisible();
    await expect(shown.getByRole('img')).toHaveCount(0);

    await page.goto('/reports/2');
    const folded = main(page).getByRole('region', { name: '신고된 글의 내용' });
    await expect(folded).toContainText('불법촬영물 등 신고라 내용을 접어 두었습니다');
    const open = folded.getByRole('button', { name: '내용 보기' });
    await expect(open).toHaveAttribute('aria-expanded', 'false');
    await expect(folded).not.toContainText('가려진 글의 내용입니다.');
    expect(previews.filter((url) => url.endsWith('/reports/2/preview'))).toHaveLength(0);

    await open.click();
    await expect(open).toHaveAttribute('aria-expanded', 'true');
    await expect(open).toBeFocused();
    await expect(folded).toContainText('가려진 글의 내용입니다.');
    expect(previews.filter((url) => url.endsWith('/reports/2/preview'))).toHaveLength(1);
  });

  test('같은 이미지를 쓰는 다른 글을 글로 보이고, 삭제할 때 함께 격리되는지를 신고 종류에 따라 알린다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/reports/1');

    const same = main(page).getByRole('region', { name: '같은 이미지를 사용하는 다른 글' });
    await expect(same).toContainText('다른 글 1곳에 있습니다.');
    await expect(same.getByRole('listitem')).toHaveText(['공지 7번']);
    await expect(same).toContainText('이 신고를 삭제로 처리해도 위 글의 이미지는 그대로 남습니다.');

    await page.goto('/reports/2');
    const illegal = main(page).getByRole('region', { name: '같은 이미지를 사용하는 다른 글' });
    await expect(illegal).toContainText('삭제로 처리하면 위 글의 같은 이미지도 함께 격리되어');
    await expect(illegal).not.toContainText('그대로 남습니다');
  });

  test('보류가 걸려 있던 글도 신고 삭제는 평소대로 "삭제함"이고, 신고 내용·같은 이미지를 쓰는 글·처리 기록만 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/reports/5');

    await expect(main(page).getByText('삭제함').first()).toBeVisible();
    // 끝난 삭제라 조치하거나 보관한 파일을 여는 구역은 없다
    await expect(main(page).getByRole('heading', { level: 2 })).toHaveText([
      '신고 내용',
      '같은 이미지를 사용하는 다른 글',
      '처리 기록',
    ]);
  });

  test('삭제와 임시조치의 도움말에 선택 기준을 나란히 보이고, 불법촬영물등 신고의 삭제에는 기준을 붙이지 않는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/reports/1');
    await main(page).getByRole('button', { name: '조치 입력' }).click();
    const form = page.getByRole('dialog', { name: '조치' });
    await expect(form.getByRole('radio', { name: /^삭제/ })).toHaveAccessibleDescription(
      '글을 삭제합니다. 삭제한 글은 복구할 수 없습니다. 불법이거나 다른 사람의 권리를 침해한 것이 명백할 때 사용합니다. 작성자와 신고한 사람에게 이메일로 알립니다.',
    );
    await expect(form.getByRole('radio', { name: /^임시조치/ })).toHaveAccessibleDescription(
      /판단하기 어렵거나 다툼이 예상될 때 사용합니다/,
    );

    // 확인 창은 복구할 수 없다는 사실만 알린다
    await form.getByRole('radio', { name: /^삭제/ }).check();
    await form.getByRole('textbox', { name: /처리 사유/ }).fill('권리 침해가 명백함');
    await form.getByRole('button', { name: '조치 저장' }).click();
    const confirm = page.getByRole('alertdialog', { name: '게시물 삭제' });
    await expect(confirm).toHaveAccessibleDescription(
      '신고된 게시물을 삭제합니다. 삭제한 게시물은 복구할 수 없습니다.',
    );
    await confirm.getByRole('button', { name: '취소' }).click();

    // 입력한 것이 있으므로 새 주소로 갈 때 브라우저가 묻는다
    page.once('dialog', (leave) => void leave.accept());
    await page.goto('/reports/2');
    await main(page).getByRole('button', { name: '조치 입력' }).click();
    await expect(form.getByRole('radio', { name: /^삭제/ })).toHaveAccessibleDescription(
      '글을 삭제합니다. 삭제한 글은 복구할 수 없습니다. 작성자에게 이메일로 알립니다.',
    );
  });

  test('아청법 신고의무 기관: 성착취물 신고를 삭제하면 수사기관 신고 기록을 꼭 받는다. 빈 칸은 칸 옆에서 알리고 초점을 옮긴다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/reports/2', { legal: 'child-protection', memberCseReport: true });
    await main(page).getByRole('button', { name: '조치 입력' }).click();
    const form = page.getByRole('dialog', { name: '조치' });
    await expect(form.getByRole('group', { name: '수사기관 신고 기록' })).toHaveCount(0);

    // 키보드로 "삭제"를 고르면 수사기관 신고 기록 칸이 나타난다. 아무것도 고르지 않은 무리에서는 Tab이 첫 단추
    // ("삭제")에 머물 뿐 고르지 않으므로 Space로 고른다. 화살표는 쓰지 않는다: 끝에서 처음으로 돌아가는지가
    // 브라우저마다 다르다(WebKit은 마지막 단추에서 멈춘다)
    const remove = form.getByRole('radio', { name: /^삭제/ });
    await tabTo(page, remove);
    await page.keyboard.press('Space');
    await expect(remove).toBeChecked();
    const investigator = form.getByRole('group', { name: '수사기관 신고 기록' });
    await expect(investigator).toBeVisible();
    await form.getByRole('textbox', { name: /처리 사유/ }).fill('성착취물로 확인해 지웁니다.');
    await form.getByRole('button', { name: '조치 저장' }).click();

    // 신고한 날은 오늘이 채워져 있어 신고한 기관부터 묻는다. 날을 비우면 날부터 묻는다
    const date = investigator.getByLabel(/수사기관에 신고한 날/);
    await expect(investigator.getByRole('textbox', { name: /신고한 수사기관/ })).toBeFocused();
    await expect(date).not.toHaveValue('');
    await date.fill('');
    await form.getByRole('button', { name: '조치 저장' }).click();
    await expect(date).toBeFocused();
    await expect(date).toHaveAccessibleDescription(/오늘이거나 그 전의 날로/);
    await date.fill('2026-11-30');
    await form.getByRole('button', { name: '조치 저장' }).click();
    const agency = investigator.getByRole('textbox', { name: /신고한 수사기관/ });
    await expect(agency).toBeFocused();
    await expect(agency).toHaveAccessibleDescription(/신고한 수사기관을 입력해 주세요/);
    await page.keyboard.type('시험경찰서 여성청소년수사팀');
    await page.keyboard.press('Tab');
    await expect(investigator.getByRole('textbox', { name: /접수번호/ })).toBeFocused();
    await page.keyboard.type('2026-123');
    await tabTo(page, form.getByRole('button', { name: '조치 저장' }));
    await page.keyboard.press('Enter');
    // 삭제는 되돌릴 수 없어 확인을 거친다: 첫 초점이 [취소]라 Enter를 두 번 눌러도 지워지지 않고 버튼으로 돌아온다
    const confirm = page.getByRole('alertdialog', { name: '게시물 삭제' });
    await expect(confirm.getByRole('button', { name: '취소' })).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(confirm).toBeHidden();
    await expect(form.getByRole('button', { name: '조치 저장' })).toBeFocused();
    await page.keyboard.press('Enter');
    await confirm.getByRole('button', { name: '게시물 삭제' }).press('Enter');

    await expect(actionStatus(page, '게시물을 삭제했습니다.')).toBeInViewport();
    await expect(page.getByRole('heading', { name: '처리 기록', exact: true })).toBeFocused();
    await expect(main(page).getByRole('region', { name: '처리 기록' })).toContainText(
      '시험경찰서 여성청소년수사팀에 신고함(접수번호 2026-123)',
    );
  });

  test('키보드만으로: 기관·개인 요청의 게시물은 번호 대신 종류를 고르고 제목으로 찾아 고른다. 고르지 않고 등록하면 찾기 버튼으로 초점을 옮긴다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/reports/agency');
    await expect(main(page).getByRole('textbox', { name: /게시물 번호/ })).toHaveCount(0);
    await tabTo(page, main(page).getByRole('combobox', { name: /^글 종류/ }));
    await chooseOption(main(page).getByRole('combobox', { name: /^글 종류/ }), 'member-post');
    const post = main(page).getByRole('group', { name: /^게시물/ });
    await main(page).getByRole('button', { name: '등록하고 숨김 처리하기' }).click();
    const opener = post.getByRole('button', { name: '회원 글 찾기' });
    await expect(opener).toBeFocused();
    await expect(opener).toHaveAccessibleDescription(/게시물을 찾아 선택해 주세요/);

    await page.keyboard.press('Enter');
    const dialog = page.getByRole('dialog', { name: '회원 글 찾기' });
    await expect(searchBox(dialog)).toBeFocused();
    await page.keyboard.type('회원 글 7');
    // 검색 칸의 Enter는 등록이 아니라 찾기다
    await page.keyboard.press('Enter');
    await tabTo(page, dialog.getByRole('radio', { name: '견본 회원 글 7 (7번) 선택' }));
    await page.keyboard.press('Space');
    await expectNoViolations(page);
    await tabTo(page, dialog.getByRole('button', { name: '선택', exact: true }));
    await page.keyboard.press('Enter');
    await expect(opener).toBeFocused();
    await expect(post.getByRole('button', { name: '견본 회원 글 7 (7번) 제거' })).toBeVisible();
    await expect(page).toHaveURL(/\/reports\/agency$/);
    await expectNoViolations(page);

    // 좁은 화면에서도 가로 스크롤이 없다
    await page.setViewportSize({ width: 320, height: 800 });
    expect(
      await page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      ),
    ).toBeLessThanOrEqual(0);
  });

  test('신고 처리 권한만 있는 관리자는 조회만 있으면 조치 폼이 없다', async ({ page }) => {
    await openLoggedIn(page, '/reports/1', { superAdmin: false, permissions: ['reports:VIEW'] });

    await expect(h1(page, '신고: 회원 글 2번')).toBeVisible();
    await expect(main(page).getByRole('region', { name: '조치' })).toHaveCount(0);
    await expect(
      nav(page).getByRole('link', { name: '회원 관리', includeHidden: true }),
    ).toHaveCount(0);
  });
});

test.describe('유출 사고의 회원 메일 통지', () => {
  const PATH = '/privacy-incidents/1/member-notices';

  /** 통지문을 작성해 두고 회원 메일 통지를 열어 모든 회원을 고른다 */
  async function openWritten(page: Page): Promise<void> {
    await openLoggedIn(page, '/privacy-incidents/1', { reauthenticated: true });
    await writeNoticeThenOpen(page, 1, PATH);
    await main(page)
      .getByRole('radio', { name: /^모든 회원/ })
      .check();
  }

  test('사고 상세의 링크로 들어오고, 받는 사람 수와 이메일 확인은 대상 수와 게시 안내, 나갈 이메일을 보이며 초점을 결과로 옮긴다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/privacy-incidents/1', { reauthenticated: true });
    // 통지문이 없으면 메일 경로로 갈 수 없고 까닭이 버튼에 이어진다
    await expect(
      main(page).getByRole('button', { name: '회원에게 이메일' }),
    ).toHaveAccessibleDescription(/통지문을 작성한 뒤에 보낼 수 있습니다/);
    await writeNoticeThenOpen(page, 1, '/privacy-incidents/1');
    await main(page).getByRole('link', { name: '회원에게 이메일' }).click();
    await expect(h1(page, '회원에게 이메일 통지')).toBeVisible();

    // 누구에게 보낼지 고르지 않으면 묻지 않는다
    await main(page).getByRole('button', { name: '받는 사람 수와 이메일 확인' }).click();
    await expect(main(page).getByText('누구에게 보낼지 선택해 주세요.')).toBeVisible();
    await main(page)
      .getByRole('radio', { name: /^모든 회원/ })
      .check();
    await main(page).getByRole('button', { name: '받는 사람 수와 이메일 확인' }).click();

    const preview = main(page).getByRole('group', { name: '받는 사람 수' });
    await expect(preview).toContainText('받는 사람은 5명입니다.');
    await expect(preview).toBeFocused();
    await expect(preview).toContainText('30일 이상 게시하고');
    await expect(preview.getByRole('region', { name: '받는 사람이 보는 이메일' })).toContainText(
      '유출된 개인정보 항목은 이름, 이메일 주소 총 2개 항목입니다.',
    );

    // 조건으로 고르기: 상태 하나
    await main(page)
      .getByRole('radio', { name: /^조건으로 선택/ })
      .check();
    await expect(preview).not.toContainText('5명');
    await main(page).getByRole('checkbox', { name: '정지' }).check();
    await main(page).getByRole('button', { name: '받는 사람 수와 이메일 확인' }).click();
    await expect(preview).toContainText('받는 사람은 1명입니다.');
  });

  test('보내기는 확인 대화상자에서 대상 수를 다시 보이고, 확인 칸을 체크해야 나간 뒤 사고로 돌아간다', async ({
    page,
  }) => {
    await openWritten(page);

    await main(page).getByRole('button', { name: '통지 보내기' }).click();
    const confirm = page.getByRole('alertdialog', { name: '유출 통지 보내기' });
    await expect(confirm).toContainText('회원 5명에게 유출 통지의 이메일을 전송합니다.');
    await expect(confirm.getByRole('group', { name: '전송되는 이메일' })).toContainText(
      '이름, 이메일 주소',
    );
    await expect(confirm).toContainText('전송한 이메일은 되돌릴 수 없습니다.');
    // 처음 초점은 취소다. Enter를 잘못 눌러도 나가지 않는다
    await expect(confirm.getByRole('button', { name: '취소' })).toBeFocused();
    await confirm.getByRole('button', { name: '5명에게 전송' }).click();
    await expect(confirm.getByText('보내려면 위 내용을 확인하고 체크해 주세요.')).toBeVisible();
    await expect(confirm.getByRole('checkbox')).toBeFocused();

    await page.keyboard.press('Space');
    await confirm.getByRole('button', { name: '5명에게 전송' }).click();
    await expect(h1(page, '문의 게시판 첨부파일 공개 설정 오류')).toBeVisible();
    await expect(notices(page)).toContainText('5명에게 보낼 이메일의 전송을 시작했습니다.');
    const sent = main(page).getByRole('region', { name: '통지', exact: true });
    await expect(sent.locator('tbody tr')).toHaveCount(1);
    await expect(sent).toContainText('회원에게 이메일');
  });

  test('취소하면 보내지 않고 고른 대상이 그대로 남는다', async ({ page }) => {
    await openWritten(page);

    await main(page).getByRole('button', { name: '통지 보내기' }).click();
    const confirm = page.getByRole('alertdialog', { name: '유출 통지 보내기' });
    await expect(confirm.getByRole('button', { name: '취소' })).toBeFocused();
    await page.keyboard.press('Enter');

    await expect(confirm).toBeHidden();
    await expect(main(page).getByRole('button', { name: '통지 보내기' })).toBeFocused();
    await expect(main(page).getByRole('radio', { name: /^모든 회원/ })).toBeChecked();
  });

  test('통지문을 수정하러 갔다 온 뒤에는 고친 이메일을 보인다', async ({ page }) => {
    await openWritten(page);
    await main(page).getByRole('link', { name: '통지문 수정' }).click();
    // 선택한 받는 사람은 남지 않으므로 떠나기 전에 묻는다
    await page
      .getByRole('alertdialog', { name: '저장하지 않은 변경이 있습니다' })
      .getByRole('button', { name: '저장하지 않고 나가기' })
      .click();
    await main(page).getByRole('textbox', { name: '맺음말' }).fill('거듭 사과드립니다.');
    await main(page).getByRole('button', { name: '저장', exact: true }).click();
    await expect(notices(page)).toContainText('통지문을 저장했습니다.');

    await page.goto(PATH);
    await main(page)
      .getByRole('radio', { name: /^모든 회원/ })
      .check();
    await main(page).getByRole('button', { name: '받는 사람 수와 이메일 확인' }).click();
    await expect(main(page).getByRole('region', { name: '받는 사람이 보는 이메일' })).toContainText(
      '거듭 사과드립니다.',
    );
  });
});

test.describe('회원에게 이용·제공 내역 통지', () => {
  test('입력한 내용으로 나갈 이메일을 보이고, 확인 대화상자에서 같은 이메일을 확인해야 나간다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/privacy/usage-notices/member-mail', { reauthenticated: true });
    await expect(h1(page, '회원에게 이용·제공 내역 통지')).toBeVisible();
    await expect(main(page)).toContainText('회원이 받을 이메일이 여기에 표시됩니다');
    await main(page)
      .getByRole('textbox', { name: /^개인정보를 제공받은 제3자/ })
      .fill('시험기관: 행사 운영, 이름');
    await main(page)
      .getByRole('radiogroup', { name: /이메일에 내 정보 링크 추가/ })
      .getByRole('radio', { name: /^추가함/ })
      .check();
    const mail = main(page).getByRole('region', { name: '받는 사람이 보는 이메일' });
    await expect(mail).toContainText('시험기관: 행사 운영, 이름');
    await expect(mail).toContainText('내 정보 보기');
    await expectNoViolations(page);

    await main(page).getByRole('button', { name: '통지 보내기' }).click();
    const confirm = page.getByRole('alertdialog', { name: '통지 보내기' });
    await expect(confirm.getByRole('button', { name: '취소' })).toBeFocused();
    await expect(confirm.getByRole('group', { name: '전송되는 이메일' })).toContainText(
      '시험기관: 행사 운영, 이름',
    );
    await expectNoViolations(page);
    await confirm.getByRole('checkbox').check();
    await confirm.getByRole('button', { name: /에게 보내기$/ }).click();
    await expect(notices(page)).toContainText(
      '개인정보 이용·제공 내역 통지 이메일의 전송을 시작했습니다.',
    );
  });

  test('이미 보낸 통지를 다시 보내려 하면 언제 몇 명에게 보냈는지 화면과 확인 대화상자에 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/privacy/usage-notices/member-mail', { reauthenticated: true });
    const fill = async (target: Page) => {
      await main(target)
        .getByRole('textbox', { name: /^개인정보를 제공받은 제3자/ })
        .fill('제공하지 않았습니다.');
      await main(target)
        .getByRole('radiogroup', { name: /이메일에 내 정보 링크 추가/ })
        .getByRole('radio', { name: /^추가하지 않음/ })
        .check();
      await main(target).getByRole('button', { name: '통지 보내기' }).click();
    };
    await expect(main(page)).toContainText('회원에게 이메일로 통지를 보낸 적이 없습니다.');
    await fill(page);
    const confirm = page.getByRole('alertdialog', { name: '통지 보내기' });
    await confirm.getByRole('checkbox').check();
    await confirm.getByRole('button', { name: /에게 보내기$/ }).click();
    await expect(notices(page)).toContainText(
      '개인정보 이용·제공 내역 통지 이메일의 전송을 시작했습니다.',
    );
    // 알림은 옮기기 직전에 뜬다. 옮긴 뒤에 돌아와야 뒤로 가기가 이동을 취소하지 않는다
    await expect(page).toHaveURL(/\/privacy\/usage-notices$/);

    // 보낸 뒤 돌아와 다시 보내려 하면 앞서 보낸 통지를 보인다
    await page.goBack();
    await expect(main(page)).toContainText(/마지막 통지는 .+ 이메일로 보냈습니다\./);
    await fill(page);
    await expect(confirm).toContainText('이미 보냈습니다');
    await expect(
      confirm.getByRole('checkbox', { name: /^앞서 보낸 통지와 이메일의 내용/ }),
    ).toBeVisible();
    await expectNoViolations(page);
  });
});

test.describe('점검 알림의 바로 가기', () => {
  test('승인 대기와 신고 알림에서 [지금 처리]로 그 화면에 간다', async ({ page }) => {
    await openLoggedIn(page, '/', { memberAlerts: true });

    const alerts = main(page).getByRole('region', { name: '할 일', exact: true });
    // 앞의 5건만 보이고 법정 기한 알림이 먼저 오므로 모두 펴서 찾는다
    await alerts.getByRole('button', { name: /^모두 보기/ }).click();
    await expect(alerts).toContainText('승인을 기다리는 가입 신청이 있습니다');
    await alerts.getByRole('link', { name: /숨김 처리된 뒤 판단을 기다리는 신고/ }).click();
    await expect(h1(page, '신고 처리')).toBeFocused();

    await page.goBack();
    const alertsAgain = main(page).getByRole('region', { name: '할 일', exact: true });
    await alertsAgain.getByRole('button', { name: /^모두 보기/ }).click();
    await alertsAgain.getByRole('link', { name: /가입 승인 대기/ }).click();
    await expect(h1(page, '회원 관리')).toBeFocused();
  });
});

test.describe('axe 접근성 검사 (위반 0건): 회원 관리·신고·회원 메일 통지', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 회원 목록`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/members');
      await present(page, 'main table tbody tr');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 회원 상세와 강제 탈퇴 대화상자의 오류`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/members/2', { reauthenticated: true });
      await present(page, 'main dl');
      await expectNoViolations(page);

      await page.locator('main [role="tab"]').last().click();
      await expectNoViolations(page);
      await page.locator('main button', { hasText: '강제 탈퇴' }).click();
      await present(page, '[role="dialog"] form');
      await page.locator('[role="dialog"] button[type="submit"]').click();
      await present(page, '[role="dialog"] [aria-invalid="true"]');
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 회원 상세의 약관 재동의 취소 대화상자와 오류, 좁은 화면(320px)까지`, async ({
      page,
    }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/members/1?tab=actions', {
        reauthenticated: true,
        terms: 'adverse-again',
        memberTermsReagreed: [2, 3],
      });
      await present(page, 'main [data-kasl-member-terms-cancel]');
      await expectNoViolations(page);
      await page.setViewportSize({ width: 320, height: 800 });
      const overflow = () =>
        page.evaluate(
          () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
        );
      expect(await overflow()).toBeLessThanOrEqual(0);

      await page.locator('main [data-kasl-member-terms-cancel] > button').click();
      await present(page, '[role="dialog"] input[name="termsCancelVersion"]');
      await page.locator('[role="dialog"] button[type="submit"]').click();
      await present(page, '[role="dialog"] [aria-invalid="true"]');
      expect(await overflow()).toBeLessThanOrEqual(0);
      expect(
        await page
          .locator('[role="dialog"]')
          .evaluate((element) => element.scrollWidth - element.clientWidth),
      ).toBeLessThanOrEqual(0);
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 회원 상세의 2단계 로그인 비활성화 대화상자와 오류`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/members/1?tab=actions', {
        reauthenticated: true,
        memberTwoStep: true,
      });
      await present(page, 'main [data-kasl-member-two-step]');
      await expectNoViolations(page);
      await page.locator('main [data-kasl-member-two-step] > button').click();
      await present(page, '[role="dialog"] textarea');
      await page.locator('[role="dialog"] button[type="submit"]').click();
      await present(page, '[role="dialog"] [aria-invalid="true"]');
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 회원 상세의 통지 거부 대리 입력 대화상자와 오류`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/members/1?tab=consents', {
        reauthenticated: true,
        memberUsageNotice: true,
      });
      await present(page, 'main [data-kasl-member-usage-notice]');
      await expectNoViolations(page);

      await page.locator('main button', { hasText: '받은 거부 기록' }).click();
      await present(page, '[role="dialog"] form');
      await page.locator('[role="dialog"] button[type="submit"]').click();
      await present(page, '[role="dialog"] [aria-invalid="true"]');
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 초대`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/members/invites');
      await present(page, 'main table tbody tr');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 신고 목록, 신고 상세와 입력 오류`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/reports');
      await present(page, 'main table tbody tr');
      await expectNoViolations(page);

      await page.goto('/reports/1');
      await main(page).getByRole('button', { name: '조치 입력' }).click();
      await present(page, '[role="dialog"] form');
      await page.locator('[role="dialog"] input[type="radio"]').first().check();
      await page.locator('[role="dialog"] button[type="submit"]').click();
      await present(page, '[role="dialog"] [aria-invalid="true"]');
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 회원 메일 통지의 미리 보기와 확인 대화상자`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/privacy-incidents/1', { reauthenticated: true });
      await writeNoticeThenOpen(page, 1, '/privacy-incidents/1/member-notices');
      await present(page, 'main form');
      await page.locator('main input[name="memberNoticeScope"]').nth(1).check();
      await page.locator('main form button', { hasText: '받는 사람 수와 이메일 확인' }).click();
      await present(page, 'main #kasl-breach-target-error');
      await expectNoViolations(page);

      await page.locator('main input[name="memberNoticeScope"]').first().check();
      await page.locator('main form button', { hasText: '통지 보내기' }).click();
      await present(page, '[role="alertdialog"] input[type="checkbox"]');
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 성착취물 신고의 수사기관 신고 기록과 입력 오류`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/reports/2', { legal: 'child-protection', memberCseReport: true });
      await main(page).getByRole('button', { name: '조치 입력' }).click();
      await present(page, '[role="dialog"] form');
      await page.locator('[role="dialog"] input[value="REMOVE"]').check();
      await present(page, '[role="dialog"] [data-kasl-report-investigator]');
      await expectNoViolations(page);

      await page.locator('[role="dialog"] button[type="submit"]').click();
      await present(page, '[role="dialog"] [data-kasl-report-investigator] [aria-invalid="true"]');
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 아동 가입 회원 상세의 보호자 요청 안내`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/members/1', { reauthenticated: true, memberChild: true });
      await present(page, 'main [data-kasl-member-guardian-requests]');
      await expectNoViolations(page);
    });
  }

  for (const [path, patch] of [
    ['/members/1', { memberChild: true }],
    ['/reports/2', { legal: 'child-protection', memberCseReport: true }],
  ] as const) {
    test(`좁은 화면(320px) ${path}: 보호자 요청 안내·수사기관 신고 기록에 가로 스크롤이 없고 위반이 없다`, async ({
      page,
    }) => {
      await page.setViewportSize({ width: 320, height: 800 });
      await openForAxe(page, path, { reauthenticated: true, ...patch });
      if (path === '/reports/2') {
        await main(page).getByRole('button', { name: '조치 입력' }).click();
        await present(page, '[role="dialog"] form');
        await page.locator('[role="dialog"] input[value="REMOVE"]').check();
        await page.locator('[role="dialog"] button[type="submit"]').click();
        await present(
          page,
          '[role="dialog"] [data-kasl-report-investigator] [aria-invalid="true"]',
        );
      } else {
        await present(page, 'main [data-kasl-member-guardian-requests]');
      }

      expect(
        await page.evaluate(
          () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
        ),
      ).toBeLessThanOrEqual(0);
      await expectNoViolations(page);
    });
  }

  for (const path of [
    '/members',
    '/members/2',
    '/members/invites',
    '/reports',
    '/reports/1',
    '/privacy-incidents/1/member-notices',
  ]) {
    test(`좁은 화면(320px) ${path}: 페이지 가로 스크롤이 없고 위반이 없다`, async ({ page }) => {
      await page.setViewportSize({ width: 320, height: 800 });
      await openForAxe(page, path, { reauthenticated: true });
      await present(page, 'main table tbody tr, main form, main dl');

      expect(
        await page.evaluate(
          () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
        ),
      ).toBeLessThanOrEqual(0);
      await expectNoViolations(page);
    });
  }
});

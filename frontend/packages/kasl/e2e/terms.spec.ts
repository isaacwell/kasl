import { type Page, expect, test } from '@playwright/test';
import {
  LOCALHOST,
  SAVED_AT,
  actionStatus,
  confirmPolicy,
  dialogTitled,
  expectNoViolations,
  h1,
  openForAxe,
  openLoggedIn,
  present,
  useTheme,
} from './auth-helpers.ts';

/*
 * 이용약관의 관리자 화면 (`/terms-documents`). 편집·시행·비교는 처리방침과 같은 화면이라(`site.spec.ts`) 여기서는 약관에서 다른
 * 것만 본다: 메뉴와 주소, 도우미의 질문과 안내, 빈 화면으로 시작, 확인 목록, 공개 준비와의 연결.
 */

// 재인증(패스키)을 거친다. WebAuthn의 RP ID는 도메인이어야 해서 `localhost`로 연다
test.use({ baseURL: LOCALHOST });

const main = (page: Page) => page.getByRole('main');
const nav = (page: Page) => page.getByRole('navigation', { name: '관리자 메뉴' });
const launch = (page: Page) => page.getByRole('region', { name: '사이트 공개 준비' });
const trail = (page: Page) => page.getByRole('region', { name: '사이트 공개 준비 따라가기' });
const todayInKorea = () =>
  new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Seoul' }).format(new Date());

test('공개 준비에서 들어가 첫 약관을 쓰고, 확인 목록을 모두 표시해 시행한다', async ({ page }) => {
  await openLoggedIn(page, '/', { terms: 'needed', reauthenticated: true });
  await launch(page).getByRole('link', { name: '이용약관 초안 하러 가기' }).click();
  await expect(h1(page, '이용약관')).toBeFocused();
  await expect(trail(page)).toContainText('지금 하는 일: 이용약관 초안');

  // 도우미로 시작하는 것이 주 버튼이지만 빈 화면으로도 시작할 수 있다
  await expect(main(page).getByRole('link', { name: /초안 작성 도우미로 시작/ })).toBeVisible();
  await main(page).getByRole('button', { name: '이용약관: 빈 화면으로 시작' }).click();
  await expect(page).toHaveURL(/\/terms-documents\/\d+$/);
  await expect(h1(page, '이용약관 버전 1')).toBeFocused();
  await expect(main(page)).toContainText('본문이 비어 있습니다. [초안 작성 도우미]로 질문에 답해');
  await expect(nav(page).getByRole('link', { name: '이용약관' })).toHaveAttribute(
    'aria-current',
    'page',
  );
  await page.getByRole('textbox', { name: '본문' }).click();
  await page.keyboard.type('이 약관은 홈페이지의 이용 조건과 절차를 정합니다.');
  await page.getByRole('button', { name: '저장', exact: true }).click();
  await expect(actionStatus(page, SAVED_AT)).toBeVisible();
  await expect(trail(page)).toContainText('이용약관 초안을 마쳤습니다.');

  // 시행은 목록에서 들어가는 화면에서 한다
  await main(page).getByRole('link', { name: '문서 목록으로' }).click();
  await main(page).getByRole('link', { name: '이용약관 버전 1 시행' }).click();
  await expect(h1(page, '이용약관 버전 1 시행')).toBeFocused();
  await expect(page).toHaveURL(/\/terms-documents\/\d+\/enforce$/);
  await expect(page.getByRole('textbox', { name: '시행일' })).toHaveValue(todayInKorea());
  // 확인하지 않은 것이 있으면 시행하지 않고 그 질문으로 간다
  const questions = main(page).locator('[data-kasl-policy-question]');
  await expect(questions.first()).toBeVisible();
  await page.getByRole('button', { name: '시행', exact: true }).click();
  await expect(questions.first().getByRole('checkbox')).toBeFocused();
  await confirmPolicy(page);
  await page.getByRole('button', { name: '시행', exact: true }).click();

  await expect(page.getByRole('region', { name: '알림', exact: true })).toContainText(
    '이용약관 버전 1을 시행하고 홈페이지에 공개했습니다.',
  );
  await expect(h1(page, '이용약관')).toBeVisible();
  const row = main(page).getByRole('row').filter({ hasText: '이용약관 버전 1' });
  await expect(row.getByRole('link')).toBeFocused();
  await expect(row).toContainText('시행 중');
  await row.getByRole('link', { name: '이용약관 버전 1' }).click();
  await expect(main(page).getByRole('region', { name: '시행할 때 확인한 것' })).toContainText(
    '시스템이 확인한 것 4개',
  );
});

test('도우미: 질문에 답해 첫 초안을 만들고, 답을 바꿔 바뀐 항목만 골라 넣는다. 화면은 모두 이용약관 메뉴 아래에 있다', async ({
  page,
}) => {
  await openLoggedIn(page, '/terms-documents', { terms: 'needed', policyReady: 'settings' });
  await main(page).getByRole('link', { name: '이용약관: 초안 작성 도우미로 시작' }).click();
  await expect(h1(page, '이용약관 초안 작성 도우미')).toBeFocused();
  await expect(page).toHaveURL(/\/terms-documents\/questions$/);
  await expect(nav(page).getByRole('link', { name: '이용약관' })).toHaveAttribute(
    'aria-current',
    'page',
  );
  await expect(main(page)).toContainText('이 초안은 공정거래위원회의 표준약관이 아닙니다.');

  // 어느 쪽도 미리 고르지 않는다. 답하지 않으면 초안을 만들지 않고 빠진 항목을 알린다
  const disallow = page.getByRole('radio', { name: '허용하지 않음' });
  const allow = page.getByRole('radio', { name: '허용함' });
  await expect(disallow).not.toBeChecked();
  await expect(allow).not.toBeChecked();
  await page.getByRole('button', { name: '저장하고 초안 만들기' }).click();
  await page
    .getByRole('button', { name: 'AI·자동 프로그램에 의한 가입과 이용: 답하러 가기' })
    .click();
  await expect(disallow).toBeFocused();
  await disallow.check();
  await page.getByRole('button', { name: '저장하고 초안 만들기' }).click();
  await expect(h1(page, '이용약관 버전 1')).toBeVisible();
  await expect(page).toHaveURL(/\/terms-documents\/\d+$/);
  const body = page.getByRole('textbox', { name: '본문' });
  await expect(body).toContainText('자동 프로그램으로 가입할 수 없습니다.');
  await expect(body).toContainText('윤정호 02-0000-0000');

  await main(page).getByRole('link', { name: '초안 작성 도우미' }).click();
  await expect(page).toHaveURL(/\/terms-documents\/questions\?draft=\d+$/);
  await allow.check();
  await page.getByRole('button', { name: '저장하고 초안에 반영' }).click();
  await page.getByRole('radio', { name: /^변경되는 항목만/ }).check();
  await page.getByRole('dialog').getByRole('button', { name: '다음' }).click();
  await expect(page).toHaveURL(/\/terms-documents\/\d+\/sections$/);
  await main(page)
    .getByRole('link', { name: /편집기로 돌아가기/ })
    .first()
    .click();
  await expect(page).toHaveURL(/\/terms-documents\/\d+$/);
});

test('비회원 댓글을 켠 뒤의 새 버전: 막혔다고 알리고, 새 조를 넣을 자리에 보이며, 넣지 않으면 시행 화면이 그 제목을 묻는다', async ({
  page,
}) => {
  const blocked = main(page).locator('[data-kasl-guest-comments-blocked]');
  const article = '제18조(비회원이 쓴 댓글)';
  await openForAxe(page, '/terms-documents', { terms: 'guests-uncovered', reauthenticated: true });
  await expect(blocked).toContainText('지금은 비회원 댓글을 받지 않습니다.');
  await expectNoViolations(page);
  for (const path of ['/comments', '/comment-settings']) {
    await page.goto(path);
    await expect(blocked).toContainText('지금은 비회원 댓글을 받지 않습니다.');
    await expectNoViolations(page);
  }
  await blocked.getByRole('link', { name: '이용약관으로 가기' }).click();
  await expect(h1(page, '이용약관')).toBeFocused();

  // 시행 화면은 빠진 조의 제목을 알리고, 확인하지 않으면 시행하지 않는다
  await main(page)
    .getByRole('button', { name: /새 버전 만들기/ })
    .click();
  await expect(h1(page, '이용약관 버전 2')).toBeFocused();
  await main(page).getByRole('link', { name: '문서 목록으로' }).click();
  await main(page).getByRole('link', { name: '이용약관 버전 2 시행' }).click();
  await expect(h1(page, '이용약관 버전 2 시행')).toBeFocused();
  const missing = main(page).locator('[data-kasl-policy-question="guest-section"]');
  await expect(missing.getByRole('heading')).toHaveText(article);
  await expect(missing).toContainText('비회원의 댓글을 받기 시작합니다');
  await page.getByRole('button', { name: '시행', exact: true }).click();
  const check = missing.getByRole('checkbox', { name: /^비회원이 작성한 댓글에 적용하는 내용을/ });
  await expect(check).toHaveAttribute('aria-invalid', 'true');
  await expectNoViolations(page);

  // 고친 적 없는 조는 직접 수정한 항목이 아니고, 새 조는 끝에 넣을 항목으로 있다
  await missing.getByRole('link', { name: /변경되는 항목만 선택해 반영$/ }).click();
  await expect(h1(page, '변경되는 항목만 선택해 반영')).toBeFocused();
  await expect(main(page)).toContainText(`초안에 없는 항목이 1개 있습니다: ${article}.`);
  await expect(main(page).getByText('직접 수정한 항목', { exact: true })).toHaveCount(0);
  const last = main(page).locator('[data-kasl-policy-section]').last();
  await expect(last).toHaveAttribute('data-kasl-policy-section', article);
  await expectNoViolations(page);
  await last.getByRole('button', { name: `${article}: 이 항목 추가` }).click();
  const dialog = dialogTitled(page, 'alertdialog', '이 항목 추가');
  await expect(dialog.getByRole('table')).toContainText('회원이 아닌 방문자가 쓴 댓글에도');
  await expectNoViolations(page);
  await dialog.getByRole('button', { name: '추가', exact: true }).click();
  await expect(last).toContainText(`"${article}" 항목을 추가했습니다`);
  await expect(last.locator('[tabindex="-1"]')).toBeFocused();

  await main(page)
    .getByRole('link', { name: /편집기로 돌아가기/ })
    .last()
    .click();
  await expect(page.getByRole('textbox', { name: '본문' })).toContainText(article);
  await main(page).getByRole('link', { name: '문서 목록으로' }).click();
  await main(page).getByRole('link', { name: '이용약관 버전 2 시행' }).click();
  await expect(main(page).getByRole('checkbox', { name: /^본문을 읽었고/ })).toBeVisible();
  await expect(missing).toHaveCount(0);
});

test('새 버전: 회원에게 불리한 변경인지 먼저 묻고, "예"면 30일 뒤보다 이른 시행일을 막고 예약한 것을 알린다', async ({
  page,
}) => {
  await openLoggedIn(page, '/terms-documents', { terms: 'current', reauthenticated: true });
  await main(page)
    .getByRole('button', { name: /새 버전 만들기/ })
    .click();
  await expect(h1(page, '이용약관 버전 2')).toBeFocused();
  await main(page).getByRole('link', { name: '문서 목록으로' }).click();
  await main(page).getByRole('link', { name: '이용약관 버전 2 시행' }).click();
  await expect(h1(page, '이용약관 버전 2 시행')).toBeFocused();
  const question = main(page).getByRole('radiogroup', {
    name: /^회원에게 불리한 변경이 있습니까/,
  });
  const date = page.getByRole('textbox', { name: '시행일' });
  await expect(date).toHaveValue('');
  await confirmPolicy(page);
  // 답하지 않으면 시행하지 않고 질문으로 간다
  await page.getByRole('button', { name: '시행', exact: true }).click();
  await expect(question.getByRole('radio').first()).toBeFocused();
  await expect(main(page).getByText('회원에게 불리한 변경이 있는지 선택해 주세요.')).toBeVisible();

  const after = (days: number) =>
    new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Seoul' }).format(
      Date.now() + days * 86_400_000,
    );
  await question.getByRole('radio', { name: /^아니요/ }).check();
  await expect(date).toHaveValue(after(7));
  await question.getByRole('radio', { name: /^예/ }).check();
  await expect(date).toHaveValue(after(30));
  // 30일 뒤보다 이른 날은 사유로도 넘길 수 없다
  await date.fill(after(29));
  await expect(page.getByRole('textbox', { name: '권장보다 이르게 시행하는 사유' })).toHaveCount(0);
  await page.getByRole('button', { name: '시행 예약', exact: true }).click();
  await expect(date).toBeFocused();
  await expect(date).toHaveAccessibleDescription(
    /회원에게 불리한 변경은 시행일 30일 전부터 이용약관 화면에 예고해야 합니다/,
  );
  await date.fill(after(30));
  await page.setViewportSize({ width: 320, height: 800 });
  await expectNoViolations(page);
  await page.setViewportSize({ width: 1280, height: 800 });
  await page.getByRole('button', { name: '시행 예약', exact: true }).click();
  await expect(page.getByRole('region', { name: '알림', exact: true })).toContainText(
    '그날까지 이용약관 화면에 변경 예고가 표시됩니다.',
  );
  await expect(main(page).getByRole('row').filter({ hasText: '이용약관 버전 2' })).toContainText(
    '시행 예정',
  );
});

test('회원도 게시물도 없이 파는 사이트: 약관이 필요한 까닭을 알리고, 청약철회 기간만 물어 구매자용 초안을 만든다', async ({
  page,
}) => {
  await openLoggedIn(page, '/', {
    terms: 'needed',
    termsAudience: 'BUYERS',
    selling: true,
    reauthenticated: true,
  });
  await expect(launch(page)).toContainText('이용약관을 처음 화면에서 볼 수 있게 해야 합니다.');
  await page.goto('/terms-documents');
  await expect(main(page)).toContainText('사이트에서 상품을 구매하는 조건을 정한 이용약관을');
  await expectNoViolations(page);
  await main(page)
    .getByRole('link', { name: /초안 작성 도우미로 시작/ })
    .click();
  await expect(main(page)).toContainText('다음은 이 초안이 다루지 않습니다');
  await expect(main(page)).toContainText('배송하는 물건, 디지털 콘텐츠, 용역·이용권');
  await page.getByRole('radio', { name: '더 길게' }).check();
  await page.getByRole('textbox', { name: /^청약철회를 할 수 있는 기간/ }).fill('14');
  // 물건을 팔아 처음 배송비를 누가 부담하는지도 묻는다
  await page.getByRole('radio', { name: /^구매자에게 돌려주지 않습니다/ }).check();
  await expectNoViolations(page);
  await page.getByRole('button', { name: '저장하고 초안 만들기' }).click();
  await expect(h1(page, '이용약관 버전 1')).toBeVisible();
  const body = page.getByRole('textbox', { name: '본문' });
  await expect(body).toContainText('문서를 받은 날부터 14일 안에');
  await expect(body).toContainText('배송비를 운영자가 환급하지 않습니다');
  await expect(body).toContainText('shop@example.org');
});

test('회원 없이 비회원 댓글만 받는 사이트: 무엇이 열리는지 알리고, 도우미와 시행 화면은 비회원의 게시물에 관한 것만 묻는다', async ({
  page,
}) => {
  const guests = {
    terms: 'needed',
    termsAudience: 'GUESTS',
    reauthenticated: true,
    policyReady: 'settings',
  } as const;
  await openLoggedIn(page, '/', guests);
  await expect(launch(page)).toContainText('이용약관을 시행해야 비회원 댓글을 받습니다.');
  // 이 사이트의 약관에는 비회원 댓글의 조항이 따로 없다: 시행하라고만 알린다
  for (const path of ['/comments', '/comment-settings', '/terms-documents']) {
    await page.goto(path);
    const blocked = main(page).locator('[data-kasl-guest-comments-blocked]');
    await expect(blocked).toContainText('이용약관을 시행하면 받습니다.');
    await expect(blocked).not.toContainText('조항');
  }
  await page.goto('/');
  await launch(page).getByRole('link', { name: '이용약관 초안 하러 가기' }).click();
  await expect(main(page)).toContainText('이용약관을 시행해야 비회원 댓글을 받습니다.');

  await main(page)
    .getByRole('link', { name: /초안 작성 도우미로 시작/ })
    .click();
  await expect(main(page)).toContainText('이 초안의 게시물에 관한 조항은 가입하지 않은 방문자가');
  await expect(main(page).getByRole('radio')).toHaveCount(0);
  await expect(main(page).getByRole('textbox')).toHaveCount(0);
  await expectNoViolations(page);
  await page.getByRole('button', { name: '저장하고 초안 만들기' }).click();
  await expect(h1(page, '이용약관 버전 1')).toBeVisible();
  await expect(page.getByRole('textbox', { name: '본문' })).toContainText('윤정호 02-0000-0000');

  await main(page).getByRole('link', { name: '문서 목록으로' }).click();
  await main(page).getByRole('link', { name: '이용약관 버전 1 시행' }).click();
  await expect(h1(page, '이용약관 버전 1 시행')).toBeFocused();
  // 도우미가 만든 그대로이므로 시스템이 모두 확인하고 본문 확인만 받는다
  await expect(main(page)).toContainText(
    '시스템이 필수 항목 2개가 본문에 있는지 모두 확인했습니다.',
  );
  await confirmPolicy(page);
  await page.setViewportSize({ width: 320, height: 800 });
  await expectNoViolations(page);
  await page.setViewportSize({ width: 1280, height: 800 });
  await page.getByRole('button', { name: '시행', exact: true }).click();
  await expect(page.getByRole('region', { name: '알림', exact: true })).toContainText(
    '개인정보 처리방침도 시행 중이면 비회원 댓글을 받습니다.',
  );
});

test('목록과 비교: 버전과 상태를 보이고, 비교 화면에서 같은 메뉴의 문서로 돌아온다', async ({
  page,
}) => {
  await openLoggedIn(page, '/terms-documents', { terms: 'upcoming' });
  const rows = main(page).getByRole('row');
  await expect(rows).toHaveCount(4);
  await expect(rows.filter({ hasText: '이용약관 버전 2' })).toContainText('시행 중');
  await expect(rows.filter({ hasText: '이용약관 버전 3' })).toContainText('시행 예정');

  await main(page).getByRole('link', { name: '이용약관 버전 2' }).click();
  await expect(h1(page, '이용약관 버전 2')).toBeVisible();
  await main(page).getByRole('link', { name: /비교/ }).click();
  await expect(page).toHaveURL(/\/terms-documents\/\d+\/comparison$/);
  await expect(main(page).getByRole('table')).toBeVisible();
  await main(page)
    .getByRole('link', { name: /돌아가기|문서로/ })
    .click();
  await expect(page).toHaveURL(/\/terms-documents\/\d+$/);
});

test('처리방침 화면에는 이용약관이 없고, 최고관리자가 아니면 이용약관 메뉴와 화면이 없다', async ({
  page,
}) => {
  await openLoggedIn(page, '/policy-documents', { terms: 'current' });
  await expect(main(page).locator('[data-kasl-policy-kind="PRIVACY_POLICY"]')).toBeVisible();
  await expect(main(page).locator('[data-kasl-policy-kind="TERMS"]')).toHaveCount(0);

  await openLoggedIn(page, '/terms-documents', {
    superAdmin: false,
    permissions: ['redirect:VIEW'],
  });
  await expect(h1(page, '접근 권한이 없습니다')).toBeVisible();
  await expect(nav(page).getByRole('link', { name: '이용약관', includeHidden: true })).toHaveCount(
    0,
  );
});

test.describe('axe 접근성 검사 (위반 0건): 이용약관 관리 화면', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 목록, 시행 화면의 막힘과 확인할 것의 오류, 시행 중인 버전`, async ({
      page,
    }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/terms-documents', { terms: 'upcoming' });
      await present(page, '[data-kasl-policy-kind="TERMS"] table tbody tr');
      await expectNoViolations(page);

      await main(page).getByRole('link', { name: '이용약관 버전 2' }).click();
      await expect(h1(page, '이용약관 버전 2')).toBeVisible();
      await expectNoViolations(page);

      await openForAxe(page, '/terms-documents', { terms: 'needed' });
      await main(page).getByRole('button', { name: '이용약관: 빈 화면으로 시작' }).click();
      await present(page, '.kasl-editor-content');
      await main(page)
        .getByRole('link', { name: '문서 목록으로' })
        .or(nav(page).getByRole('link', { name: '이용약관' }))
        .first()
        .click();
      await present(page, '[data-kasl-policy-draft-actions]');
      await expectNoViolations(page);
      await main(page).getByRole('link', { name: '이용약관 버전 1 시행' }).click();
      await present(page, '[data-kasl-policy-enforce-blocked]');
      await expectNoViolations(page);

      await openForAxe(page, '/terms-documents', { terms: 'current' });
      await main(page)
        .getByRole('button', { name: /새 버전 만들기/ })
        .click();
      await main(page).getByRole('link', { name: '문서 목록으로' }).click();
      await main(page).getByRole('link', { name: '이용약관 버전 2 시행' }).click();
      await present(page, '[data-kasl-policy-questions-to-check]');
      await page.getByRole('button', { name: '시행', exact: true }).click();
      await expect(main(page).getByText('확인하고 표시해 주세요.').first()).toBeVisible();
      await expectNoViolations(page);
    });
  }

  test('좁은 화면(320px): 목록과 초안에 페이지 가로 스크롤이 없고 위반이 없다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    const sideScroll = () =>
      page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      );
    await openForAxe(page, '/terms-documents', { terms: 'upcoming' });
    await present(page, '[data-kasl-policy-kind="TERMS"] table tbody tr');
    expect(await sideScroll()).toBeLessThanOrEqual(0);
    await expectNoViolations(page);

    // 상태 이름이 카드보다 길면 그 안에서 줄을 바꾼다
    await openForAxe(page, '/terms-documents', { terms: 'adverse', termsAudience: 'BOTH' });
    await present(page, '[data-kasl-policy-kind="TERMS"] table tbody tr');
    await expect(main(page).getByText('회원이나 비회원에게 불리한 변경').first()).toBeVisible();
    expect(await sideScroll()).toBeLessThanOrEqual(0);

    await openForAxe(page, '/terms-documents', { terms: 'needed' });
    await main(page).getByRole('button', { name: '이용약관: 빈 화면으로 시작' }).click();
    await present(page, '.kasl-editor-content');
    expect(await sideScroll()).toBeLessThanOrEqual(0);
    await expectNoViolations(page);
  });
});

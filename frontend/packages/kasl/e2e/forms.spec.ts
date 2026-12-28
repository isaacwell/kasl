import { type Page, expect, test } from '@playwright/test';
import {
  actionStatus,
  failedStatus,
  LOCALHOST,
  expectNoViolations,
  h1,
  liveRegion,
  menuLink,
  openForAxe,
  openLoggedIn,
  present,
  tabTo,
  useTheme,
} from './auth-helpers.ts';
import { chooseOption, expectChosen, optionsOf } from './select-helpers.ts';

/**
 * 폼 접수 관리(`/forms` → `/forms/:key` → `/forms/:key/:id`)의 E2E.
 * 가짜 API의 처음 상태: 문의 폼(`contact`, 개인정보 처리)에 24건, 의견 폼(`feedback`)에 1건 (`styleguide/fake-features.ts`).
 */
test.use({ baseURL: LOCALHOST });

const notices = (page: Page) => page.getByRole('region', { name: '알림', exact: true });
const nav = (page: Page) => page.getByRole('navigation', { name: '관리자 메뉴' });
const main = (page: Page) => page.getByRole('main');
const submissions = (page: Page) => page.getByRole('table', { name: /접수 목록/ });

test.describe('폼 접수', () => {
  test('메뉴 → 폼 목록 → 접수 목록 → 상세로 들어간다. 이동마다 제목이 바뀌고 초점이 h1로 간다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/');

    await (await menuLink(page, '폼 접수')).click();
    await expect(h1(page, '폼 접수')).toBeFocused();
    await expect(page).toHaveTitle('폼 접수 - 데모문화재단');
    const forms = page.getByRole('table', { name: /공개 폼/ });
    const contact = forms.getByRole('row').filter({ hasText: '문의하기' });
    await expect(contact).toContainText('개인정보 처리');
    await expect(contact).toContainText('1년');
    await expect(forms.getByRole('row').filter({ hasText: '홈페이지 의견' })).not.toContainText(
      '개인정보 처리',
    );

    await forms.getByRole('link', { name: '문의하기' }).click();
    await expect(h1(page, '문의하기 접수')).toBeFocused();
    await expect(page).toHaveTitle('접수 목록 - 데모문화재단');
    await expect(main(page)).toContainText(
      '개인정보가 보이는 화면입니다. 업무에 필요할 때만 열어 주세요. 누가 언제 열람했는지 감사 로그에 남습니다.',
    );
    await expect(submissions(page)).toContainText('모두 24건');
    await expect(submissions(page).getByRole('row')).toHaveCount(21);
    // 목록에는 폼 정의가 고른 항목(문의 종류·제목)만 있고 이름·연락처·본문은 없다
    await expect(submissions(page)).not.toContainText('김민지');
    await expect(submissions(page)).not.toContainText('sample1@example.org');

    await submissions(page).getByRole('link', { name: '접수 1번', exact: true }).click();
    await expect(h1(page, '문의하기 접수 1번')).toBeFocused();
    await expect(page).toHaveTitle('접수 상세 - 데모문화재단');
    const values = page.getByRole('region', { name: '제출 내용' });
    await expect(values).toContainText('sample1@example.org');
    // 비워 둔 선택 항목(전화번호)은 빈칸이 아니라 글로 보인다
    await expect(values).toContainText('입력하지 않음');
    // 선택 항목은 목록과 같게 선택지의 글로 보인다(저장값 facility가 아니다)
    await expect(values).toContainText('제휴·협력');
    await expect(values).not.toContainText('partnership');
    await expect(page.getByRole('region', { name: '접수 기록' })).toContainText(
      '[수집·이용 동의] 항목: 이름, 이메일, 전화번호',
    );
  });

  test('키보드만으로: 상태로 걸러 보고 쪽을 넘긴다. 초점은 그대로이고 알림 영역이 알린다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/forms/contact');

    await tabTo(page, page.getByRole('button', { name: '다음 페이지' }));
    await page.keyboard.press('Enter');
    await expect(page).toHaveURL(/\/forms\/contact\?page=2$/);
    await expect(liveRegion(page)).toHaveText('2페이지로 이동했습니다.');
    await expect(submissions(page).getByRole('row')).toHaveCount(5);

    const filter = page.getByRole('combobox', { name: '처리 상태' });
    await filter.focus();
    await chooseOption(filter, { label: '종료' });
    // 고르기만 해서는 바뀌지 않는다
    await expect(page).toHaveURL(/page=2$/);
    await page.keyboard.press('Tab');
    await expect(page.getByRole('button', { name: '적용' })).toBeFocused();
    await page.keyboard.press('Enter');

    await expect(page).toHaveURL(/\/forms\/contact\?status=CLOSED$/);
    await expect(submissions(page).getByRole('row')).toHaveCount(7);
    await expect(submissions(page).getByRole('row').filter({ hasText: '종료' })).toHaveCount(6);
  });

  test('목록에는 문의 종류·제목이 보이고, 개인정보로 보이는 제목은 가린다. 관리자가 상세에서 목록의 제목을 가린다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/forms/contact');
    const headers = submissions(page).getByRole('columnheader');
    await expect(headers).toHaveText([
      '접수',
      '문의 종류',
      '제목',
      '처리 상태',
      '접수 시각',
      '처리 시각',
      '파기 예정일',
    ]);
    const row = (id: number) =>
      submissions(page)
        .getByRole('row')
        .filter({ has: page.getByRole('rowheader', { name: `접수 ${id}번`, exact: true }) });
    await expect(row(1)).toContainText('제휴·협력');
    await expect(row(1)).toContainText('강의실 대여 문의 1');
    // 3번의 제목에는 전화번호가 있다: 값 대신 까닭을 글로 알린다
    await expect(row(3)).toContainText('가린 제목 (개인정보로 보이는 내용이 있음)');
    await expect(submissions(page)).not.toContainText('010-0000-0000');

    // 상세에서 키보드로 목록의 제목을 가린다. 원문은 상세에 그대로 있다
    await row(1).getByRole('link', { name: '접수 1번', exact: true }).click();
    await expect(h1(page, '문의하기 접수 1번')).toBeFocused();
    const listSection = page.getByRole('region', { name: '목록에서 가리기' });
    await expect(listSection).toContainText('지금 접수 목록에 제목이 보입니다.');
    const hide = listSection.getByRole('button', { name: '목록에서 제목 가리기' });
    await tabTo(page, hide);
    await page.keyboard.press('Enter');
    await expect(actionStatus(page, '접수 1번의 제목을 목록에서 가렸습니다.')).toBeInViewport();
    await expect(listSection).toContainText('지금 접수 목록에서 제목을 가리고 있습니다.');
    await expect(
      listSection.getByRole('button', { name: '목록에 제목 다시 보이기' }),
    ).toBeVisible();
    await expect(page.getByRole('region', { name: '제출 내용' })).toContainText(
      '강의실 대여 문의 1',
    );

    await page.getByRole('link', { name: '문의하기 접수로 돌아가기' }).click();
    await expect(row(1)).toContainText('가린 제목 (관리자가 가림)');
    await expect(row(1)).not.toContainText('강의실 대여 문의 1');
  });

  test('키보드만으로: 처리 상태를 바꾼다. 결과를 알리고 접수 기록이 바뀐다', async ({ page }) => {
    await openLoggedIn(page, '/forms/contact/1');
    const record = page.getByRole('region', { name: '접수 기록' });
    await expect(record).toContainText('아직 처리하지 않음');

    const status = page.getByRole('combobox', { name: '처리 상태' });
    await tabTo(page, status);
    await chooseOption(status, { label: '처리 중' });
    await page.keyboard.press('Tab');
    await expect(page.getByRole('button', { name: '상태 변경' })).toBeFocused();
    await page.keyboard.press('Enter');

    await expect(
      actionStatus(page, '접수 1번의 처리 상태를 "처리 중"으로 변경했습니다.'),
    ).toBeInViewport();
    await expect(record).toContainText('처리 중');
    await expect(record).toContainText('김관리 (나)');
    // 같은 상태로는 다시 보내지 않는다
    await expect(page.getByRole('button', { name: '상태 변경' })).toHaveAttribute(
      'aria-disabled',
      'true',
    );
  });

  test('키보드만으로: 답변을 등록하면 "답변 완료"가 되고, 고칠 때는 다시 알리기를 고른다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/forms/contact/1');
    const reply = page.getByRole('region', { name: '답변' });
    await expect(reply).toContainText('7일 동안 열 수 있는 링크만');
    // 답변 없이는 "답변 완료"를 고를 수 없다
    await expect(
      optionsOf(page.getByRole('combobox', { name: '처리 상태' }), '답변 완료'),
    ).toHaveCount(0);

    const body = reply.getByRole('textbox', { name: /답변 내용/ });
    await tabTo(page, body);
    await page.keyboard.type('다음 주 화요일 오전에 강좌가 열립니다.');
    await page.keyboard.press('Tab');
    await expect(reply.getByRole('button', { name: '답변 등록' })).toBeFocused();
    await page.keyboard.press('Enter');

    await expect(
      actionStatus(page, '접수 1번에 답변을 등록하고 문의자에게 알렸습니다.'),
    ).toBeInViewport();
    await expect(page.getByRole('region', { name: '접수 기록' })).toContainText('답변 완료');
    await expect(reply).toContainText('답변한 시각');

    const notifyAgain = reply.getByRole('checkbox', { name: '문의자에게 다시 알리기' });
    await expect(notifyAgain).not.toBeChecked();
    await body.fill('다음 주 화요일 오전 10시에 강좌가 열립니다.');
    await reply.getByRole('button', { name: '답변 수정' }).click();
    await expect(
      actionStatus(page, '접수 1번의 답변을 수정했습니다. 문의자에게 다시 알리지 않았습니다.'),
    ).toBeInViewport();
    await expect(reply).toContainText('마지막으로 수정한 시각');
  });

  test('다른 관리자가 먼저 상태를 바꿨으면(409) 쓰던 답변과 고른 상태를 남기고 알린다. [최신 내용 다시 불러오기]를 누를 때만 다시 채운다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/forms/contact/1');
    const answer = page.getByRole('region', { name: '답변', exact: true }).getByRole('textbox');
    await answer.fill('쓰던 답변입니다.');
    await chooseOption(page.getByRole('combobox', { name: '처리 상태' }), { label: '종료' });
    await page.request.post('/__fake/world', { data: { touchSubmission: 1 } });

    await page.getByRole('button', { name: '상태 변경' }).click();

    await expect(failedStatus(page, '다른 곳에서 먼저 수정했습니다.')).toBeInViewport();
    await expectChosen(page.getByRole('combobox', { name: '처리 상태' }), 'CLOSED');
    await expect(answer).toHaveValue('쓰던 답변입니다.');

    await page.getByRole('button', { name: '최신 내용 다시 불러오기' }).click();
    await expectChosen(page.getByRole('combobox', { name: '처리 상태' }), 'RECEIVED');
    await expect(answer).toHaveValue('');
  });

  test('파기: 까닭을 기본값 없이 고르고 기타면 까닭을 적는다. 파기하면 목록으로 돌아가 알리고 초점이 h1에 있다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/forms/feedback/25');

    await tabTo(page, page.getByRole('button', { name: '파기' }));
    await page.keyboard.press('Enter');
    const dialog = page.getByRole('dialog', { name: '파기' });
    await expect(dialog).toHaveAccessibleDescription(
      '접수 25번을 파기합니다. 제출 내용이 바로 삭제되며 되돌릴 수 없습니다.',
    );
    const causes = dialog.getByRole('radiogroup', { name: /파기 사유/ });
    await expect(causes.getByRole('radio', { checked: true })).toHaveCount(0);
    await expect(dialog).toContainText('파기 기록');
    await page.keyboard.press('Escape');
    await expect(dialog).toBeHidden();
    await expect(page.getByRole('button', { name: '파기' })).toBeFocused();

    await page.keyboard.press('Enter');
    await dialog.getByRole('button', { name: '파기', exact: true }).click();
    await expect(dialog.getByText('파기 사유를 선택해 주세요.')).toBeVisible();
    await causes.getByRole('radio', { name: /^기타/ }).check();
    await dialog.getByRole('button', { name: '파기', exact: true }).click();
    const reason = dialog.getByRole('textbox', { name: /사유/ });
    await expect(reason).toBeFocused();
    await reason.fill('담당자 착오로 받은 중복 접수');
    await dialog.getByRole('button', { name: '파기', exact: true }).click();

    await expect(h1(page, '홈페이지 의견 접수')).toBeFocused();
    await expect(notices(page)).toContainText('접수 25번을 파기했습니다.');
    await expect(page.getByText('아직 접수된 내용이 없습니다')).toBeVisible();
    // 지운 접수의 주소로 가면 없다고 알린다
    await page.goto('/forms/feedback/25');
    await expect(h1(page, '접수를 찾을 수 없습니다')).toBeVisible();
  });

  test('권한: 볼 수 있는 폼만 목록에 오고, 수정·삭제 권한이 없으면 동작을 그리지 않는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/forms', {
      superAdmin: false,
      permissions: ['form-contact:VIEW'],
    });

    await expect(nav(page).getByRole('link', { name: '폼 접수' })).toBeVisible();
    const forms = page.getByRole('table', { name: /공개 폼/ });
    await expect(forms.getByRole('row')).toHaveCount(2);
    await expect(forms).not.toContainText('홈페이지 의견');

    await page.goto('/forms/contact/1');
    await expect(h1(page, '문의하기 접수 1번')).toBeVisible();
    await expect(page.getByRole('button', { name: '상태 변경' })).toHaveCount(0);
    await expect(page.getByRole('button', { name: '파기' })).toHaveCount(0);
    // 권한이 없는 폼의 주소
    await page.goto('/forms/feedback');
    await expect(h1(page, '접근 권한이 없습니다')).toBeVisible();
  });

  test('폼 권한이 하나도 없으면 메뉴가 없고 주소로 들어와도 접근 권한 없음이다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/forms', { superAdmin: false, permissions: ['notice:VIEW'] });

    await expect(h1(page, '접근 권한이 없습니다')).toBeVisible();
    await expect(nav(page).getByRole('link', { name: '폼 접수', includeHidden: true })).toHaveCount(
      0,
    );
  });

  test('접수가 없으면 빈 상태를 보인다', async ({ page }) => {
    await openLoggedIn(page, '/forms/contact', { submissions: 'empty' });

    await expect(page.getByText('아직 접수된 내용이 없습니다')).toBeVisible();
    await expect(page.getByRole('table')).toHaveCount(0);
  });
});

// axe 검사는 `openForAxe`로 열고 페이지 안의 조건(`present`)으로 기다린다
test.describe('axe 접근성 검사 (위반 0건): 폼 접수', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 폼 목록`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/forms');
      await present(page, 'main table tbody tr');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 접수 목록`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/forms/contact');
      await present(page, 'main table tbody tr');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 접수 상세`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/forms/contact/3');
      await present(page, 'main dl');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 파기 확인 대화상자`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/forms/contact/3');
      await present(page, 'main dl');
      await page.locator('main section:last-of-type button').click();
      await present(page, '[role="dialog"] form');
      await page.locator('[role="dialog"] button[type="submit"]').click();
      await present(page, '[role="dialog"] [aria-invalid="true"]');

      await expectNoViolations(page);
    });
  }

  test('좁은 화면(320px): 접수 목록과 상세에 가로 스크롤이 없고 위반이 없다', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    const overflow = () =>
      page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      );
    await openForAxe(page, '/forms/contact');
    await present(page, 'main table tbody tr');
    expect(await overflow()).toBeLessThanOrEqual(0);
    await expectNoViolations(page);

    await page.goto('/forms/contact/3');
    await present(page, 'main dl');
    expect(await overflow()).toBeLessThanOrEqual(0);

    // 답변을 등록한 상세: 등록한 답변과 결과 글이 더해져도 넘치지 않는다
    await page.goto('/forms/contact/1');
    const reply = page.getByRole('region', { name: '답변', exact: true });
    await reply.getByRole('textbox', { name: /^답변 내용/ }).fill('평일 오후에 빌릴 수 있습니다.');
    await reply.getByRole('button', { name: '답변 등록', exact: true }).click();
    await expect(actionStatus(page, '접수 1번에 답변을 등록')).toBeInViewport();
    expect(await overflow()).toBeLessThanOrEqual(0);
    await expectNoViolations(page);
  });
});

test.describe('화면 구조: 폼 접수', () => {
  test('접수 목록', async ({ page }) => {
    await openLoggedIn(page, '/forms/contact');
    await expect(submissions(page).getByRole('row')).toHaveCount(21);

    await expect(main(page)).toMatchAriaSnapshot(`
      - navigation "현재 위치"
      - heading "문의하기 접수" [level=1]
      - paragraph
      - link "폼 접수로 돌아가기"
      - text: /개인정보가 보이는 화면입니다/
      - search:
        - combobox "처리 상태"
        - button "적용"
      - table:
        - rowgroup:
          - row:
            - columnheader "접수"
            - columnheader "처리 상태"
            - columnheader "접수 시각"
            - columnheader "처리 시각"
            - columnheader "파기 예정일"
    `);
  });

  test('접수 상세', async ({ page }) => {
    await openLoggedIn(page, '/forms/contact/1');

    await expect(main(page)).toMatchAriaSnapshot(`
      - navigation "현재 위치"
      - heading "문의하기 접수 1번" [level=1]
      - link "문의하기 접수로 돌아가기"
      - text: /개인정보가 보이는 화면입니다/
      - region "제출 내용":
        - heading "제출 내용" [level=2]
      - region "접수 기록":
        - heading "접수 기록" [level=2]
      - region "처리 상태 변경":
        - heading "처리 상태 변경" [level=2]
        - combobox "처리 상태"
        - button "상태 변경"
      - region "파기":
        - heading "파기" [level=2]
        - paragraph
        - button "파기"
      - status
    `);
  });
});

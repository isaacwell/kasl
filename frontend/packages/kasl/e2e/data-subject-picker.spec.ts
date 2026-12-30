import { type Locator, type Page, expect, test } from '@playwright/test';
import {
  LOCALHOST,
  expectNoViolations,
  h1,
  openForAxe,
  openLoggedIn,
  present,
  tabTo,
  useTheme,
} from './auth-helpers.ts';
import { writeNoticeThenOpen } from './incident-notice-helpers.ts';
import { checkRow, openPicker, searchBox } from './picker-helpers.ts';
import { chooseOption } from './select-helpers.ts';

/*
 * 정보주체 찾기 부품: 견본 화면(`/data-subject-picker`)과 이 부품을 쓰는 세 화면(정보주체 요구의 정보주체 기록,
 * 회원 유출 통지의 보낼 회원, 감사 로그의 정보주체 필터). 가짜 서버(`styleguide/fake-data-subjects.ts`)는 회원 관리·폼 접수·
 * 댓글의 가짜 상태를 그대로 찾는다: 회원 1번 "김회원"(member@example.com) 등 다섯 명, 문의하기 제출 24건, 비회원 댓글.
 * 견본의 처음 값은 회원 1번과 파기된 회원 99번이다.
 */

test.use({ baseURL: LOCALHOST });

const main = (page: Page) => page.getByRole('main');
const notices = (page: Page) => page.getByRole('region', { name: '알림', exact: true });
const GUIDE = '/data-subject-picker';
const picker = (page: Page, name: string) => main(page).getByRole('group', { name, exact: true });
const statusOf = (dialog: Locator) => dialog.locator('[data-kasl-picker-status]');

test.describe('정보주체 찾기 부품', () => {
  test('키보드만으로: 대화상자에서 찾아 체크하고 [선택]으로 넣고, [제거]로 제외한다', async ({
    page,
  }) => {
    await openLoggedIn(page, GUIDE, { reauthenticated: true });
    const many = picker(page, '제공한 사람');
    // 저장된 참조는 이름을 다시 보이고, 파기된 것은 "파기됨"이다
    await expect(many.getByRole('button', { name: '김회원 제거' })).toBeVisible();
    await expect(many.getByRole('button', { name: '회원 99번 제거' })).toBeVisible();
    await expect(many.getByRole('listitem').filter({ hasText: '회원 99번' })).toContainText(
      '파기됨',
    );
    const opener = many.getByRole('button', { name: '정보주체 찾기' });
    await tabTo(page, opener);
    await page.keyboard.press('Enter');
    const dialog = page.getByRole('dialog', { name: '정보주체 찾기' });
    await expect(searchBox(dialog)).toBeFocused();
    await expect(statusOf(dialog)).toHaveText(
      '검색어를 입력하고 [검색]을 누르면 결과가 표로 표시됩니다.',
    );
    // 이미 고른 사람이 선택된 채로 보인다
    await expect(dialog.getByRole('checkbox', { name: '김회원 선택' })).toBeChecked();

    await page.keyboard.type('example.com');
    await page.keyboard.press('Enter');
    await expect(statusOf(dialog)).toHaveText('5건을 찾았습니다.');
    await expect(page).toHaveURL(new RegExp(`${GUIDE}$`));
    const results = dialog.getByRole('table', { name: /회원 검색 결과/ });
    await expect(results.getByRole('checkbox', { name: '김회원 선택' })).toBeChecked();
    await expect(results).toContainText('me***@example.com');
    await expect(results).not.toContainText('member@example.com');

    await tabTo(page, results.getByRole('checkbox', { name: '이대기 선택' }));
    await page.keyboard.press('Space');
    // [선택]을 누르기 전에는 폼의 값이 그대로다
    await expect(page.locator('[data-kasl-picked]')).toHaveCount(2);
    await tabTo(page, dialog.getByRole('button', { name: '선택', exact: true }));
    await page.keyboard.press('Enter');
    await expect(opener).toBeFocused();
    const list = many.getByRole('list', { name: '선택한 사람 3명' });
    await expect(list.getByRole('listitem')).toHaveCount(3);

    await list.getByRole('button', { name: '김회원 제거' }).focus();
    await page.keyboard.press('Enter');
    // 제거하면 초점이 다음 사람의 [제거] 버튼으로 간다
    await expect(many.getByRole('button', { name: '회원 99번 제거' })).toBeFocused();
    await expect(many.getByRole('list', { name: '선택한 사람 2명' })).toBeVisible();

    // 결과가 없으면 탈퇴 회원은 찾을 수 없다고 알린다(제공 대장 자리는 넘긴 자료를 적는 곳도)
    await openPicker(page, many, '정보주체 찾기');
    await searchBox(dialog).fill('없는 사람');
    await page.keyboard.press('Enter');
    await expect(statusOf(dialog)).toHaveText(
      /^검색 결과가 없습니다\. 탈퇴해 파기된 회원은 찾을 수 없습니다\. 탈퇴한 회원에게 넘긴 자료가 보류와 관련 있으면/,
    );
  });

  test('한 사람만 고르는 자리는 라디오이고, 종류를 바꿔 폼 제출도 찾는다', async ({ page }) => {
    await openLoggedIn(page, GUIDE, { reauthenticated: true });
    const one = picker(page, '한 사람만 고르기');
    const dialog = await openPicker(page, one, '정보주체 찾기');
    const kind = dialog.getByRole('combobox', { name: '찾을 종류' });
    await tabTo(page, kind);
    // 고르기만 하는 칸: 아래 화살표로 열고(지금 값 회원) 한 번 더 내려 Enter로 고른다
    await page.keyboard.press('ArrowDown');
    await page.keyboard.press('ArrowDown');
    await page.keyboard.press('Enter');
    await expect(kind).toHaveText(/폼 접수/);
    await checkRow(dialog, 'sample12@', '문의하기 · 김민지');
    await expect(statusOf(dialog)).toHaveText('1건을 찾았습니다.');
    await expect(dialog.getByRole('radio')).toHaveCount(1);
    await dialog.getByRole('button', { name: '선택', exact: true }).click();
    await expect(one.getByRole('button', { name: '문의하기 · 김민지 제거' })).toBeVisible();
  });

  test('묶음 조건: 종류의 칸을 그리고, 기준일이 있어야 인원을 미리 본다', async ({ page }) => {
    await openLoggedIn(page, GUIDE, { reauthenticated: true });
    await main(page).getByRole('radio', { name: '회원' }).check();
    const group = main(page).getByRole('group', { name: '회원 묶음 조건' });
    await expect(group.getByRole('combobox', { name: '상태' })).toBeVisible();
    await group.getByRole('button', { name: '인원 미리 보기' }).click();
    await expect(group.getByText('명단 기준일을 입력해 주세요.')).toBeVisible();
    const asOf = group.getByLabel('명단 기준일 (필수)');
    await expect(asOf).toBeFocused();
    // 기준일은 오늘(한국 날짜): 가짜 회원 다섯 명이 모두 그 전에 가입했다
    const today = new Date(Date.now() + 9 * 3_600_000).toISOString().slice(0, 10);
    await asOf.fill(today);
    await group.getByRole('button', { name: '인원 미리 보기' }).click();
    await expect(group.getByRole('status')).toHaveText(`회원 전체, ${today} 기준: 5명`);
  });
});

test.describe('번호 대신 찾아서 고르는 세 화면', () => {
  test('정보주체 요구: 요구한 사람의 기록을 종류마다 찾아 여럿 고르면 상세에 이름이 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/privacy-requests/new');
    const form = main(page);
    const today = await form.getByLabel(/^받은 날/).getAttribute('max');
    await form.getByLabel(/^받은 날/).fill(today ?? '');
    await form.getByRole('radio', { name: '이메일' }).check();
    await form.getByRole('checkbox', { name: '열람(제35조)' }).check();
    await form.getByRole('radio', { name: '본인' }).check();
    await form.getByRole('textbox', { name: /무엇을 요구했는지/ }).fill('문의 내용의 열람');
    const subjects = picker(page, '이 요구의 정보주체 기록');
    const dialog = await openPicker(page, subjects, '정보주체 찾기');
    await checkRow(dialog, 'park.stop', '박정지');
    // 같은 사람의 폼 제출도 함께 고른다(요구의 정보주체 기록은 모든 종류). 종류를 바꿔도 앞에 고른 회원이 남는다
    await dialog.getByRole('combobox', { name: '찾을 종류' }).click();
    await page.getByRole('option', { name: '폼 접수' }).click();
    await checkRow(dialog, 'sample12@', '문의하기 · 김민지');
    await dialog.getByRole('button', { name: '선택', exact: true }).click();
    await expect(subjects.getByRole('button', { name: /제거$/ })).toHaveCount(2);
    await form.getByRole('button', { name: '접수' }).click();
    await expect(notices(page)).toContainText('요구를 접수했습니다.');
    await expect(page.getByRole('heading', { level: 1, name: /\(4번\)$/ })).toBeVisible();
    await expect(main(page).locator('[data-kasl-data-subject-name]')).toHaveText([
      /^박정지 \(회원 \d+번\)$/,
      '문의하기 · 김민지',
    ]);
    // 폼 제출의 이름도 그 제출의 상세로 가는 링크이고, 거기서 이 요구로 돌아올 수 있다
    await main(page).getByRole('link', { name: '문의하기 · 김민지' }).click();
    await expect(page).toHaveURL(/\/forms\/contact\/\d+\?privacyRequest=4$/);
    await page.locator('[data-kasl-privacy-request-return]').getByRole('link').click();
    await expect(page.getByRole('heading', { level: 1, name: /\(4번\)$/ })).toBeVisible();
  });

  test('회원 유출 통지: 회원을 찾아 고르면 고른 수로 미리 본다', async ({ page }) => {
    await openLoggedIn(page, '/privacy-incidents/1', { reauthenticated: true });
    await writeNoticeThenOpen(page, 1, '/privacy-incidents/1/member-notices');
    await expect(h1(page, '회원에게 이메일 통지')).toBeVisible();
    await main(page)
      .getByRole('radio', { name: /^회원을 찾아 선택/ })
      .check();
    await main(page).getByRole('button', { name: '받는 사람 수와 이메일 확인' }).click();
    const members = main(page).getByRole('group', { name: /^보낼 회원/ });
    await expect(members.getByText('보낼 회원을 한 명 이상 찾아서 선택해 주세요.')).toBeVisible();
    await expect(members.getByRole('button', { name: '회원 찾기' })).toBeFocused();
    const dialog = await openPicker(page, members, '회원 찾기');
    await checkRow(dialog, 'example.com', '김회원');
    await dialog.getByRole('checkbox', { name: '이대기 선택' }).check();
    await dialog.getByRole('button', { name: '선택', exact: true }).click();
    await main(page).getByRole('button', { name: '받는 사람 수와 이메일 확인' }).click();
    await expect(main(page).getByRole('group', { name: '받는 사람 수' })).toContainText(
      '받는 사람은 2명입니다.',
    );
  });

  test('감사 로그: 정보주체를 찾아 고르면 그 사람의 기록만 보이고 주소에 참조가 남는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/audit-logs');
    const filters = page.getByRole('search', { name: '조회 조건' });
    await filters.getByText('자세한 조건', { exact: true }).click();
    const subject = picker(page, '정보주체');
    const dialog = await openPicker(page, subject, '정보주체 찾기');
    await dialog.getByRole('combobox', { name: '찾을 종류' }).click();
    await page.getByRole('option', { name: '폼 접수' }).click();
    await checkRow(dialog, 'sample12@', '문의하기 · 김민지');
    await dialog.getByRole('button', { name: '선택', exact: true }).click();
    await filters.getByRole('button', { name: '적용' }).click();
    await expect(page).toHaveURL(/subjectRef=form-submission%3A12$/);
    const table = page.getByRole('table', { name: /감사 로그 기록/ });
    await expect(table.getByRole('row')).toHaveCount(2);
    await expect(table).toContainText('개인정보 상세 열람');
    // 다시 열면 고른 사람의 이름이 보인다
    await page.reload();
    await expect(
      picker(page, '정보주체').getByRole('button', { name: '문의하기 · 김민지 제거' }),
    ).toBeVisible();
  });
});

test.describe('검색 결과가 많을 때', () => {
  const targets = (page: Page) => main(page).getByRole('group', { name: /^대상 글/ });

  /** 여러 글을 고르는 자리(기관 요청의 대상 글). 가짜 서버에 회원 글이 60건 있다 */
  async function openTargets(page: Page) {
    await openLoggedIn(page, '/legal-requests/new');
    await chooseOption(main(page).getByRole('combobox', { name: /^글 종류/ }), 'member-post');
    return openPicker(page, targets(page), '회원 글 찾기');
  }

  test('페이지를 옮기고 한 페이지의 행 수를 바꿔도 고른 글이 남고, 모두 폼에 들어간다', async ({
    page,
  }) => {
    const dialog = await openTargets(page);
    await checkRow(dialog, '견본', '견본 회원 글 60 (60번)');
    await expect(statusOf(dialog)).toHaveText('60건을 찾았습니다.');
    const table = dialog.getByRole('table');
    await expect(table.getByRole('rowheader')).toHaveCount(20);
    await expect(
      table.getByRole('link', { name: '견본 회원 글 60 (60번) 열기 (새 창)' }),
    ).toHaveAttribute('href', '/community/60');

    await dialog.getByRole('button', { name: /3/, exact: false }).first().click();
    await dialog.getByRole('checkbox', { name: '견본 회원 글 1 (1번) 선택' }).check();
    await dialog.getByRole('button', { name: '50개', exact: true }).click();
    await expect(table.getByRole('rowheader')).toHaveCount(50);
    await expect(
      dialog.getByRole('checkbox', { name: '견본 회원 글 60 (60번) 선택' }),
    ).toBeChecked();
    await expect(dialog.locator('[data-kasl-picker-count]')).toContainText('2건 선택함');
    await expectNoViolations(page);

    await dialog.getByRole('button', { name: '선택', exact: true }).click();
    await expect(targets(page).getByRole('listitem')).toHaveCount(2);

    // [취소]와 Esc는 고른 것을 바꾸지 않는다. 선택을 변경했으면 닫기 전에 묻는다
    await openPicker(page, targets(page), '회원 글 찾기');
    await dialog.getByRole('checkbox', { name: '견본 회원 글 1 (1번) 선택' }).uncheck();
    await page.keyboard.press('Escape');
    await expect(dialog.getByRole('button', { name: '계속 입력' })).toBeFocused();
    await expectNoViolations(page);
    await dialog.getByRole('button', { name: '저장하지 않고 닫기' }).click();
    await expect(dialog).toHaveCount(0);
    await expect(targets(page).getByRole('listitem')).toHaveCount(2);
    await expect(targets(page).getByRole('button', { name: '회원 글 찾기' })).toBeFocused();
  });

  // 1280×720 창을 200%로 확대한 크기다
  test('200% 확대(640×360): 카드로 길게 쌓인 결과의 위쪽에서 골라도 [선택]이 바로 보이고, 초점이 간 행을 가리지 않는다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 640, height: 360 });
    const dialog = await openTargets(page);
    await checkRow(dialog, '견본', '견본 회원 글 60 (60번)');
    const confirm = dialog.getByRole('button', { name: '선택', exact: true });
    await expect(confirm).toBeInViewport({ ratio: 1 });
    const boxes = await dialog.getByRole('checkbox', { name: /^견본 회원 글 .* 선택$/ }).all();
    for (const box of boxes.slice(0, 5)) {
      await tabTo(page, box);
      await expect(box).toBeInViewport({ ratio: 1 });
      const hidden = await box.evaluate((element) => {
        const { left, top, width, height } = element.getBoundingClientRect();
        const shown = document.elementFromPoint(left + width / 2, top + height / 2);
        return shown === null || shown.closest('[data-kasl-picker-dialog]') === null;
      });
      expect(hidden).toBe(false);
    }
    await confirm.click();
    await expect(targets(page).getByRole('listitem')).toHaveCount(1);
  });

  // 320px는 1280px 창을 400%로 확대한 폭이다. 낮은 창은 확대한 화면의 높이다
  for (const height of [800, 256]) {
    test(`좁은 화면(320×${String(height)}): 표가 카드로 바뀌어 넘치지 않고, 끝의 [선택]까지 간다`, async ({
      page,
    }) => {
      await page.setViewportSize({ width: 320, height });
      const dialog = await openTargets(page);
      await checkRow(dialog, '견본', '견본 회원 글 60 (60번)');
      const overflow = await dialog.evaluate((panel) => panel.scrollWidth - panel.clientWidth);
      expect(overflow).toBeLessThanOrEqual(0);
      expect(
        await page.evaluate(
          () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
        ),
      ).toBeLessThanOrEqual(0);
      await expectNoViolations(page);
      const last = dialog.getByRole('checkbox', { name: '견본 회원 글 41 (41번) 선택' });
      await last.focus();
      await page.keyboard.press('Space');
      await expect(last).toBeChecked();
      await expect(last).toBeInViewport();
      await dialog.getByRole('button', { name: '선택', exact: true }).click();
      await expect(targets(page).getByRole('listitem')).toHaveCount(2);
    });
  }
});

test.describe('axe 접근성 검사 (위반 0건): 정보주체 찾기 부품', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 결과·고른 사람·파기됨·한도 밖 안내, 묶음 조건`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, GUIDE, { reauthenticated: true });
      await present(page, '[data-kasl-picked="member:99"]');
      const dialog = await openPicker(page, picker(page, '제공한 사람'), '정보주체 찾기');
      await checkRow(dialog, 'example.com', '이대기');
      await expectNoViolations(page);
      await page.keyboard.press('Escape');
      await dialog.getByRole('button', { name: '저장하지 않고 닫기' }).click();
      await main(page).getByRole('radio', { name: '회원' }).check();
      await present(page, '[data-kasl-data-subject-group]');
      await expectNoViolations(page);
    });
  }

  test('좁은 화면(320px): 가로 스크롤이 없고 위반이 없다', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openForAxe(page, GUIDE, { reauthenticated: true });
    await present(page, '[data-kasl-picked="member:99"]');
    const dialog = await openPicker(page, picker(page, '제공한 사람'), '정보주체 찾기');
    await checkRow(dialog, 'example.com', '이대기');
    expect(
      await page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      ),
    ).toBeLessThanOrEqual(0);
    await expectNoViolations(page);
  });
});

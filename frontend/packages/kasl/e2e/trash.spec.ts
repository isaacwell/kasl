import { type Page, expect, test } from '@playwright/test';
import {
  LOCALHOST,
  closeFailure,
  expandMenuGroups,
  expectNoViolations,
  failureDialog,
  h1,
  liveRegion,
  menuLink,
  openForAxe,
  openLoggedIn,
  present,
  tabTo,
  useTheme,
} from './auth-helpers.ts';
import { chooseOption, optionsOf } from './select-helpers.ts';

/**
 * 휴지통 화면(`/trash`)의 E2E. 가짜 API의 처음 상태에는 휴지통에 3건이 있다
 * (견본 게시물 5·12번, 견본 정렬 항목 5번. `styleguide/fake-content.ts`).
 */
test.use({ baseURL: LOCALHOST });

const POST_5 = '누리집 개편 설명회 5';
const POST_12 = '봄 공개 강좌 12';
const ITEM_5 = '판촉물 제작 (종료한 사업)';

const notices = (page: Page) => page.getByRole('region', { name: '알림', exact: true });
const nav = (page: Page) => page.getByRole('navigation', { name: '관리자 메뉴' });
const table = (page: Page) => page.getByRole('table', { name: /휴지통의 글/ });
const rows = (page: Page) => table(page).getByRole('row');
const row = (page: Page, title: string) => rows(page).filter({ hasText: title });
const actions = (page: Page, title: string) =>
  table(page).getByRole('button', { name: `${title} 관리` });

/** 키보드로 행 동작 메뉴를 열어 그 항목을 고른다 */
async function chooseAction(page: Page, title: string, action: string): Promise<void> {
  await tabTo(page, actions(page, title));
  await page.keyboard.press('Enter');
  const menu = page.getByRole('menu', { name: `${title} 관리` });
  const item = menu.getByRole('menuitem', { name: action });
  for (let step = 0; step < 5; step += 1) {
    if (await item.evaluate((element) => element === document.activeElement)) break;
    await page.keyboard.press('ArrowDown');
  }
  await expect(item).toBeFocused();
  await page.keyboard.press('Enter');
}

/** 화면 밖에서(다른 관리자가 한 것처럼) 같은 세션으로 요청을 보낸다. 돌려주는 값은 상태 코드 */
async function restoreElsewhere(url: string): Promise<number> {
  const token = await fetch('/api/public/csrf-token');
  const response = await fetch(url, {
    method: 'POST',
    headers: { 'X-XSRF-TOKEN': token.headers.get('X-XSRF-TOKEN') ?? '' },
  });
  return response.status;
}

/** 초점이 문서 어딘가에 남아 있다(사라진 요소와 함께 `<body>`로 떨어지지 않았다) */
async function expectFocusKept(page: Page): Promise<void> {
  await expect
    .poll(() =>
      page.evaluate(() => {
        const active = document.activeElement;
        return active !== null && active !== document.body && active.isConnected;
      }),
    )
    .toBe(true);
}

test.describe('휴지통', () => {
  test('메뉴로 들어가면 삭제한 글이 최근 것부터 보인다', async ({ page }) => {
    await openLoggedIn(page, '/');

    await (await menuLink(page, '휴지통')).click();

    await expect(h1(page, '휴지통')).toBeFocused();
    await expect(page).toHaveTitle('휴지통 - 데모문화재단');
    await expect(nav(page).getByRole('link', { name: '휴지통' })).toHaveAttribute(
      'aria-current',
      'page',
    );
    await expect(rows(page)).toHaveCount(4);
    await expect(rows(page).nth(1)).toContainText(POST_5);
    await expect(rows(page).nth(2)).toContainText(ITEM_5);
    await expect(rows(page).nth(3)).toContainText(POST_12);
    await expect(row(page, POST_5)).toContainText('행사 안내');
    await expect(row(page, POST_5)).toContainText('김관리 (나)');
    await expect(row(page, ITEM_5)).toContainText('사업 분야');
    await expect(table(page)).toContainText('모두 3건. 최근에 삭제한 글부터 표시됩니다.');
  });

  test('언어 열에 언어 이름을 글자로 보이고, 언어 필터는 [적용] 뒤에 그 언어의 글만 보인다(언어가 없는 종류는 남는다)', async ({
    page,
  }) => {
    await openLoggedIn(page, '/trash');
    await expect(rows(page)).toHaveCount(4);
    await expect(row(page, POST_5)).toContainText('한국어');

    const filter = page.getByRole('combobox', { name: '언어' });
    await chooseOption(filter, { label: '한국어' });
    await expect(rows(page)).toHaveCount(4);
    await page.getByRole('button', { name: '적용' }).click();

    await expect(page).toHaveURL(/\/trash\?locale=ko$/);
    await expect(rows(page)).toHaveCount(4);
    // 언어가 없는 종류는 어느 언어의 화면에나 보이는 글이라 언어로 걸러도 남는다
    await expect(row(page, ITEM_5)).toHaveCount(1);
    // 제목은 그 글의 언어로 표시한다 (WCAG 3.1.2)
    await expect(row(page, POST_5).locator('[lang="ko"]')).toHaveText(POST_5);

    await chooseOption(filter, { label: '영어' });
    await page.getByRole('button', { name: '적용' }).click();
    await expect(page).toHaveURL(/\/trash\?locale=en$/);
    await expect(rows(page)).toHaveCount(2);
    await expect(row(page, ITEM_5)).toHaveCount(1);
  });

  test('키보드만으로: 종류를 걸러 보고 글을 복구한다. 다시 공개되지 않는다고 알리고 초점이 남는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/trash');
    await expect(rows(page)).toHaveCount(4);

    // 종류 필터: 고르기만 해서는 바뀌지 않고 [적용]을 눌러야 바뀐다
    const filter = page.getByRole('combobox', { name: '종류' });
    await tabTo(page, filter);
    await chooseOption(filter, 'example-post');
    await expect(rows(page)).toHaveCount(4);
    // 사이트 언어가 둘이라 종류 다음에 언어 칸이 있다
    await page.keyboard.press('Tab');
    await expect(page.getByRole('combobox', { name: '언어' })).toBeFocused();
    await page.keyboard.press('Tab');
    await expect(page.getByRole('button', { name: '적용' })).toBeFocused();
    await page.keyboard.press('Enter');

    await expect(page).toHaveURL(/\/trash\?type=example-post$/);
    await expect(rows(page)).toHaveCount(3);
    await expect(row(page, ITEM_5)).toHaveCount(0);

    await chooseAction(page, POST_12, '복구');
    // 복구해도 공개되지 않는 글이라 묻지 않고 바로 복구한다
    await expect(page.getByRole('alertdialog')).toHaveCount(0);
    await expect(notices(page)).toContainText(
      `"${POST_12}"를 복구했습니다. 아직 공개되지 않은 상태입니다.`,
    );
    await expect(row(page, POST_12)).toHaveCount(0);
    await expect(rows(page)).toHaveCount(2);
    await expect(table(page).locator('caption')).toBeFocused();
    // 복구한 글은 내려간 상태(숨김) 그대로 돌아온다
    const restored = await page.request.get('/api/admin/example-posts/12');
    expect(((await restored.json()) as { status: string }).status).toBe('HIDDEN');
  });

  test('확인 대화상자에서 취소하면 아무것도 바뀌지 않고 초점이 동작 버튼으로 돌아온다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/trash');

    // 복구하면 방문자에게 바로 다시 보이는 종류는 묻는다
    await chooseAction(page, ITEM_5, '복구');
    const dialog = page.getByRole('alertdialog', { name: '복구' });
    await expect(dialog.getByRole('button', { name: '취소' })).toBeFocused();
    await page.keyboard.press('Escape');

    await expect(dialog).toBeHidden();
    await expect(actions(page, ITEM_5)).toBeFocused();
    await expect(rows(page)).toHaveCount(4);
  });

  test('같은 고유값의 글이 이미 있어 복구할 수 없으면(409) 서버의 안내를 보이고 목록은 그대로다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/trash', { restoreConflict: true });

    await chooseAction(page, POST_5, '복구');
    await expect(failureDialog(page)).toContainText(
      '글 주소처럼 겹치면 안 되는 값을 다른 글이 이미 사용하고 있어 복구할 수 없습니다.',
    );
    await closeFailure(page);
    await expect(page.getByRole('alertdialog')).toHaveCount(0);
    await expect(rows(page)).toHaveCount(4);
    await expect(row(page, POST_5)).toHaveCount(1);
    await expect(actions(page, POST_5)).toBeFocused();
  });

  test('종류 필터에는 서버가 준 종류가 글 수와 함께 나온다(글이 없는 종류 포함)', async ({
    page,
  }) => {
    await openLoggedIn(page, '/trash');

    await expect(optionsOf(page.getByRole('combobox', { name: '종류' }))).toHaveText([
      '전체',
      '행사 안내 (2건)',
      '사업 분야 (1건)',
      '팝업존 공지 (0건)',
      '게시글 (0건)',
    ]);
    // 삭제한 사람은 서버가 준 이름으로 보인다(나는 "(나)")
    await expect(row(page, POST_5)).toContainText('김관리 (나)');
  });

  test('같은 주소 이름의 글이 그사이 생겼으면(409 slug-conflict) 새 주소 이름을 받아 복구한다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/trash', { restoreSlugConflict: 'renewal' });

    await chooseAction(page, POST_5, '복구');

    const dialog = page.getByRole('dialog', { name: '글 주소를 변경해 복구' });
    const input = dialog.getByRole('textbox', { name: '복구할 글 주소(영문)' });
    await expect(dialog).toContainText('사용하던 글 주소(renewal)를 다른 글이 사용하고 있어');
    await expect(input).toBeFocused();
    // 형식이 틀리면 보내지 않고 칸 옆에 알린다
    await page.keyboard.type('Renewal 2');
    await page.keyboard.press('Enter');
    await expect(input).toHaveAccessibleDescription(/글 주소는 영문 소문자와 숫자/);
    await expect(input).toHaveAttribute('aria-invalid', 'true');
    // 새 이름도 겹치면 다시 받는다
    await input.fill('taken-name');
    await page.keyboard.press('Enter');
    await expect(input).toHaveAccessibleDescription(/taken-name도 다른 글이 사용하고 있습니다/);
    await expect(input).toBeFocused();

    await input.fill('renewal-2');
    await page.keyboard.press('Enter');
    await expect(dialog).toBeHidden();
    await expect(notices(page)).toContainText(
      `"${POST_5}"를 글 주소 renewal-2로 복구했습니다. 아직 공개되지 않은 상태입니다.`,
    );
    await expect(row(page, POST_5)).toHaveCount(0);
    await expect(table(page).locator('caption')).toBeFocused();
  });

  test('새 주소 이름 입력을 닫으면(Esc) 글은 휴지통에 그대로 있다', async ({ page }) => {
    await openLoggedIn(page, '/trash', { restoreSlugConflict: 'renewal' });

    await chooseAction(page, POST_5, '복구');
    await expect(page.getByRole('dialog', { name: '글 주소를 변경해 복구' })).toBeVisible();
    await page.keyboard.press('Escape');

    await expect(page.getByRole('dialog')).toHaveCount(0);
    await expect(row(page, POST_5)).toHaveCount(1);
    await expectFocusKept(page);
  });

  test('영구 삭제: 되돌릴 수 없다고 알리는 위험 확인을 거치고 목록에서 빠진다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/trash');

    await chooseAction(page, ITEM_5, '영구 삭제');
    const dialog = page.getByRole('alertdialog', { name: '영구 삭제' });
    await expect(dialog).toHaveAccessibleDescription(
      `"${ITEM_5}"을 영구 삭제합니다. 연결된 파일도 함께 삭제되며 되돌릴 수 없습니다. 이미 본 사람의 브라우저에는 이미지가 최대 1일 더 남을 수 있습니다.`,
    );
    // 처음 초점은 취소다. Enter를 잘못 눌러 지워지지 않는다
    await expect(dialog.getByRole('button', { name: '취소' })).toBeFocused();
    await page.keyboard.press('Tab');
    await expect(dialog.getByRole('button', { name: '영구 삭제' })).toBeFocused();
    await page.keyboard.press('Enter');

    await expect(dialog).toBeHidden();
    await expect(notices(page)).toContainText(`"${ITEM_5}"을 영구 삭제했습니다.`);
    await expect(rows(page)).toHaveCount(3);
    await expect(row(page, ITEM_5)).toHaveCount(0);
    await expect(table(page).locator('caption')).toBeFocused();
  });

  test('마지막 글을 복구하면 빈 상태가 되고 초점이 본문으로 간다', async ({ page }) => {
    await openLoggedIn(page, '/trash?type=example-ordered');
    await expect(rows(page)).toHaveCount(2);

    await chooseAction(page, ITEM_5, '복구');
    await page
      .getByRole('alertdialog', { name: '복구' })
      .getByRole('button', { name: '복구' })
      .click();

    await expect(page.getByText('휴지통에 "사업 분야" 종류의 글이 없습니다')).toBeVisible();
    await expect(table(page)).toHaveCount(0);
    await expect(page.getByRole('main')).toBeFocused();
    await page.getByRole('link', { name: '전체 종류 보기' }).click();
    await expect(rows(page)).toHaveCount(3);
    await expect(page).toHaveURL(/\/trash$/);
  });

  test('다른 관리자가 먼저 복구한 글이면 알리고 목록을 다시 불러온다', async ({ page }) => {
    await openLoggedIn(page, '/trash');
    await expect(row(page, POST_5)).toHaveCount(1);
    // 그사이 다른 관리자가 복구했다
    expect(await page.evaluate(restoreElsewhere, '/api/admin/trash/example-post/5/restore')).toBe(
      204,
    );

    await chooseAction(page, POST_5, '복구');

    await expect(failureDialog(page)).toContainText(
      `"${POST_5}"는 이미 복구되었거나 삭제되어 휴지통에 없습니다. 목록을 다시 불러왔습니다.`,
    );
    await expect(rows(page)).toHaveCount(3);
  });

  test('최고관리자가 아니면 삭제 권한이 있는 종류만 보이고 영구 삭제가 없다', async ({ page }) => {
    await openLoggedIn(page, '/trash', {
      superAdmin: false,
      permissions: ['example-post:DELETE'],
    });

    await expect(h1(page, '휴지통')).toBeVisible();
    await expect(rows(page)).toHaveCount(3);
    await expect(row(page, ITEM_5)).toHaveCount(0);
    await actions(page, POST_5).focus();
    await page.keyboard.press('Enter');
    const menu = page.getByRole('menu', { name: `${POST_5} 관리` });
    await expect(menu.getByRole('menuitem')).toHaveText(['복구']);
  });

  test('삭제 권한이 하나도 없으면 주소로 열어도 휴지통이 비어 있고 메뉴에는 없다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/trash', { superAdmin: false, permissions: ['notice:VIEW'] });

    await expect(h1(page, '휴지통')).toBeVisible();
    await expect(page.getByText('휴지통이 비어 있습니다')).toBeVisible();
    await expect(nav(page).getByRole('link').first()).toBeVisible();
    await expect(nav(page).getByRole('link', { name: '휴지통' })).toHaveCount(0);
  });

  test('빈 상태: 무엇이 여기로 오는지 알린다', async ({ page }) => {
    await openLoggedIn(page, '/trash', { content: 'empty' });

    await expect(page.getByText('휴지통이 비어 있습니다')).toBeVisible();
    await expect(
      page.getByText('글을 삭제하면 여기로 이동되고, 보관 기간 동안 복구할 수 있습니다.'),
    ).toBeVisible();
    await expect(page.getByRole('table')).toHaveCount(0);
    await expect(page.getByRole('combobox', { name: '종류' })).toHaveCount(0);
  });

  test('처리 결과는 알림 구역과 aria-live로 전해진다', async ({ page }) => {
    await openLoggedIn(page, '/trash');

    await chooseAction(page, POST_5, '복구');

    await expect(liveRegion(page)).toHaveText(/복구했습니다\. 아직 공개되지 않은 상태입니다\./);
  });
});

/*
 * axe 검사는 `openForAxe`로 열고 페이지 안의 조건(`present`)으로 기다린다.
 * 상태마다 테스트를 나누고 주소로 바로 연다.
 */
test.describe('axe 접근성 검사 (위반 0건): 휴지통', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 목록`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/trash');
      await present(page, 'main table tbody tr');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 빈 상태`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/trash', { content: 'empty' });
      await page.waitForFunction(
        () =>
          document.querySelector('main')?.textContent.includes('휴지통이 비어 있습니다') === true,
      );

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 종류로 걸렀는데 글이 없는 상태`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/trash?type=example-ordered', { content: 'empty' });
      await present(page, 'main a[href$="/trash"]');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 새 주소 이름으로 복구 대화상자와 입력 오류`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/trash', { restoreSlugConflict: 'renewal' });
      await present(page, 'main table tbody tr');
      await page.locator('main table tbody tr:first-child button').click();
      await page.locator('[role="menuitem"]').first().click();
      await present(page, '[role="dialog"] input');
      await page.locator('[role="dialog"] button[type="submit"]').click();
      await present(page, '[role="dialog"] [aria-invalid="true"]');

      await expectNoViolations(page);
    });

    // 행 동작 메뉴의 항목은 복구, 영구 삭제 순서다
    for (const [index, action] of ['복구', '영구 삭제'].entries()) {
      test(`${theme} 테마: ${action} 확인 대화상자`, async ({ page }) => {
        await useTheme(page, theme);
        await openForAxe(page, '/trash');
        await present(page, 'main table tbody tr');
        // 복구를 묻는 것은 방문자에게 바로 다시 보이는 종류뿐이다
        await page.locator('main table tbody tr', { hasText: ITEM_5 }).locator('button').click();
        await page.locator('[role="menuitem"]').nth(index).click();
        await present(page, '[role="alertdialog"]');

        await expectNoViolations(page);
      });
    }
  }

  test('좁은 화면(320px): 페이지 가로 스크롤이 없고 위반이 없다', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openForAxe(page, '/trash');
    await present(page, 'main table tbody tr');

    expect(
      await page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      ),
    ).toBeLessThanOrEqual(0);
    await expectNoViolations(page);
  });
});

test.describe('화면 구조: 휴지통', () => {
  test('메뉴: 휴지통은 콘텐츠 묶음의 끝(사이트 기능의 글 다음)이다', async ({ page }) => {
    await openLoggedIn(page, '/trash');
    await expandMenuGroups(page);

    await expect(nav(page).getByRole('link')).toHaveText([
      '대시보드',
      '팝업존',
      '게시판',
      '댓글 관리',
      '공지 관리',
      '행사 신청 관리',
      '휴지통',
      '회원 관리',
      '신고 처리',
      '기관 요청',
      '폼 접수',
      '정보주체 요구',
      '개인정보 노출 점검',
      '유출 사고 대응',
      '침해사고 기록',
      '제공 기록·대장',
      '개인정보 이용·제공 내역 통지',
      '개인정보 처리방침',
      '내부 관리계획',
      '이용약관',
      '법적 보류',
      '계정 관리',
      '역할과 권한',
      '감사 로그',
      '정기 점검',
      'IP 접근 제어',
      '게시판 설정',
      '댓글 설정',
      '옛 주소 연결',
      '사이트 설정',
      '시스템 점검 예정 안내',
      '운영 주체의 법적 성격',
      '웹 접근성 인증마크',
      '버전 정보',
      '본문 에디터',
      '콘텐츠 부품',
      '기본 UI 부품',
    ]);
  });

  test('목록', async ({ page }) => {
    await openLoggedIn(page, '/trash');
    await expect(rows(page)).toHaveCount(4);

    await expect(page.getByRole('main')).toMatchAriaSnapshot(`
      - heading "휴지통" [level=1]
      - paragraph
      - search:
        - combobox "종류"
        - combobox "언어"
        - button "적용"
      - table:
        - rowgroup:
          - row:
            - columnheader "제목"
            - columnheader "종류"
            - columnheader "언어"
            - columnheader "삭제한 사람"
            - columnheader "삭제 시각"
            - columnheader "영구 삭제 예정일"
            - columnheader "관리"
      - status
    `);
  });

  test('빈 상태', async ({ page }) => {
    await openLoggedIn(page, '/trash', { content: 'empty' });
    await expect(page.getByText('휴지통이 비어 있습니다')).toBeVisible();

    await expect(page.getByRole('main')).toMatchAriaSnapshot(`
      - heading "휴지통" [level=1]
      - paragraph
      - paragraph: 휴지통이 비어 있습니다
      - paragraph
      - status
    `);
  });
});

import { type Page, expect, test } from '@playwright/test';
import {
  LOCALHOST,
  actionStatus,
  dialogTitled,
  expectNoViolations,
  failedStatus,
  h1,
  menuLink,
  openForAxe,
  openLoggedIn,
  present,
  useTheme,
  world,
} from './auth-helpers.ts';

/*
 * 시스템 점검 예정 안내 (`/maintenance-notice`): 최고관리자가 다가오는 점검 하나의 시작·끝 예정 시각(한국 시간)과 내용을 적으면
 * 관리자 화면의 머리글 아래에 안내가 보인다(공개 화면의 안내는 데모 사이트의 E2E가 본다).
 * 가짜 서버의 처음 상태: 일정이 없다. `maintenance` 패치로 일정을 넣는다(`upcoming`은 하루 뒤, `later`는 열흘 뒤 시작).
 */

test.use({ baseURL: LOCALHOST });

const main = (page: Page) => page.getByRole('main');
const notices = (page: Page) => page.getByRole('region', { name: '알림', exact: true });
const nav = (page: Page) => page.getByRole('navigation', { name: '관리자 메뉴' });
const banner = (page: Page) => page.getByRole('region', { name: '시스템 점검 안내' });

/** 지금부터 며칠 뒤의 한국 날짜 (`YYYY-MM-DD`) */
function kstDate(days: number): string {
  return new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Seoul' }).format(
    new Date(Date.now() + days * 24 * 60 * 60 * 1000),
  );
}

async function noSideScroll(page: Page): Promise<void> {
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
    ),
  ).toBeLessThanOrEqual(0);
}

test.describe('시스템 점검 예정 안내', () => {
  test('화면 구조: 메뉴에서 열고, 일정이 없으면 적는 폼만 있다', async ({ page }) => {
    await openLoggedIn(page, '/');
    await (await menuLink(page, '시스템 점검 예정 안내')).click();

    await expect(h1(page, '시스템 점검 예정 안내')).toBeVisible();
    await expect(main(page).getByText('등록한 시스템 점검 일정이 없습니다.')).toBeVisible();
    await expect(main(page).getByRole('region', { name: '일정 등록' })).toMatchAriaSnapshot(`
      - heading "일정 등록" [level=2]
      - group "점검 기간":
        - textbox "시작 날짜 (필수)"
        - textbox "시작 시각 (필수)"
        - textbox "끝 예정 날짜 (필수)"
        - textbox "끝 예정 시각 (필수)"
      - group "내용":
        - paragraph: /방문자에게 그대로 표시되는 짧은 설명/
        - textbox "내용(한국어)"
        - textbox "내용(영어)"
      - paragraph:
        - strong: 저장해도 사이트가 점검 모드로 변경되지 않습니다.
        - text: 점검 시각이 되면 운영 담당자가 서버에서 점검 모드를 활성화해야 합니다.
      - button "저장"
    `);
    // 안내는 알림 영역이 아니라 저장 단추의 설명이다: 단추에 초점이 가면 함께 읽힌다
    const save = main(page).getByRole('button', { name: '저장' });
    await expect(save).toHaveAccessibleDescription(
      '저장해도 사이트가 점검 모드로 변경되지 않습니다. 점검 시각이 되면 운영 담당자가 서버에서 점검 모드를 활성화해야 합니다.',
    );
    await expect(main(page).getByRole('alert')).toHaveCount(0);
    await expect(banner(page)).toHaveCount(0);
  });

  test('일정을 적으면 알리고, 시작 72시간 전 안이면 머리글 아래에 안내가 바로 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/maintenance-notice');
    const tomorrow = kstDate(1);

    await page.getByLabel('시작 날짜').fill(tomorrow);
    await page.getByLabel('시작 시각').fill('02:00');
    await page.getByLabel('끝 예정 날짜').fill(tomorrow);
    await page.getByLabel('끝 예정 시각').fill('04:00');
    await page.getByRole('textbox', { name: '내용(한국어)' }).fill('서버 운영체제 업데이트');
    await page.getByRole('button', { name: '저장' }).click();

    await expect(
      actionStatus(
        page,
        '시스템 점검 일정을 저장했습니다. 운영 담당자에게 점검 일정을 알려 주세요.',
      ),
    ).toBeVisible();
    await expect(main(page).getByRole('heading', { name: '일정 수정' })).toBeVisible();
    await expect(main(page).getByText('안내 중')).toBeVisible();
    await expect(banner(page)).toContainText('시스템 점검 예정:');
    await expect(banner(page)).toContainText('서버 운영체제 업데이트');
    // 알림 영역이 아니다: 화면을 열 때마다 읽어 주지 않는다
    await expect(banner(page)).not.toHaveAttribute('aria-live');
  });

  test('끝 예정이 시작보다 앞이면 보내지 않고 그 칸으로 초점을 옮긴다', async ({ page }) => {
    await openLoggedIn(page, '/maintenance-notice');
    const tomorrow = kstDate(1);

    await page.getByLabel('시작 날짜').fill(tomorrow);
    await page.getByLabel('시작 시각').fill('04:00');
    await page.getByLabel('끝 예정 날짜').fill(tomorrow);
    await page.getByLabel('끝 예정 시각').fill('02:00');
    await page.getByRole('button', { name: '저장' }).click();

    const ends = page.getByLabel('끝 예정 날짜');
    await expect(ends).toHaveAccessibleDescription(/끝 예정 시각은 시작 시각보다 뒤여야 합니다/);
    await expect(ends).toBeFocused();
    await expect(ends).toHaveAttribute('aria-invalid', 'true');
  });

  test('안내 전인 일정은 머리글 아래에 없고, 지우면 확인을 거쳐 초점이 본문으로 간다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/maintenance-notice', { maintenance: 'later' });
    await expect(main(page).getByText('안내 전')).toBeVisible();
    // 미리 보기는 이름 붙은 영역이 아니다: 영역으로 보이는 안내가 없다
    await expect(main(page).locator('[data-kasl-maintenance-notice]')).toHaveCount(1);
    await expect(banner(page)).toHaveCount(0);

    await main(page).getByRole('button', { name: '일정 삭제' }).click();
    const dialog = dialogTitled(page, 'alertdialog', '일정 삭제');
    await expect(dialog.getByRole('button', { name: '취소' })).toBeFocused();
    await dialog.getByRole('button', { name: '일정 삭제' }).click();

    await expect(notices(page)).toContainText('시스템 점검 일정을 삭제했습니다.');
    await expect(main(page).getByText('등록한 시스템 점검 일정이 없습니다.')).toBeVisible();
    await expect(main(page)).toBeFocused();
  });

  test('다른 관리자가 먼저 고쳤으면 덮어쓰지 않고 쓰던 내용을 남긴다. [최신 내용 다시 불러오기]를 누를 때만 다시 채운다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/maintenance-notice', { maintenance: 'upcoming' });
    await expect(page.getByRole('textbox', { name: '내용(한국어)' })).toHaveValue('서버 이전');
    await world(page, { touchMaintenance: true });

    await page.getByRole('textbox', { name: '내용(한국어)' }).fill('덮어쓰려는 내용');
    await page.getByRole('button', { name: '저장' }).click();

    await expect(failedStatus(page, /다른 곳에서 먼저 수정했습니다\./)).toBeVisible();
    await expect(page.getByRole('textbox', { name: '내용(한국어)' })).toHaveValue(
      '덮어쓰려는 내용',
    );
    await page.getByRole('button', { name: '최신 내용 다시 불러오기' }).click();
    await expect(page.getByRole('textbox', { name: '내용(한국어)' })).toHaveValue('서버 이전');
  });

  test('최고관리자가 아니면 메뉴에 없고 주소로 들어와도 접근 권한 없음이다', async ({ page }) => {
    await openLoggedIn(page, '/maintenance-notice', {
      superAdmin: false,
      permissions: ['redirect:VIEW'],
      maintenance: 'upcoming',
    });

    await expect(h1(page, '접근 권한이 없습니다')).toBeVisible();
    await expect(
      nav(page).getByRole('link', { name: '시스템 점검 예정 안내', includeHidden: true }),
    ).toHaveCount(0);
    // 안내는 모든 관리자에게 보인다
    await expect(banner(page)).toContainText('서버 이전');
  });
});

test.describe('axe 접근성 검사 (위반 0건): 시스템 점검 예정 안내', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 안내 중인 일정과 머리글 아래의 안내, 입력 오류`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/maintenance-notice', { maintenance: 'upcoming' });
      await present(page, 'main dl');
      await present(page, 'section[data-kasl-maintenance-notice]');
      await present(page, 'main [data-kasl-maintenance-save-notice]');
      await page.locator('main input[type="date"]').first().fill('');
      await page.locator('main button[type="submit"]').click();
      await present(page, 'main [aria-invalid="true"]');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 점검 중인 안내`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/', { maintenance: 'ongoing' });
      await present(page, 'section[data-kasl-maintenance-notice="ongoing"]');

      await expectNoViolations(page);
    });
  }

  test('좁은 화면(320px): 페이지 가로 스크롤이 없고 위반이 없다', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openForAxe(page, '/maintenance-notice', { maintenance: 'upcoming' });
    await present(page, 'main dl');
    await present(page, 'section[data-kasl-maintenance-notice]');
    await present(page, 'main [data-kasl-maintenance-save-notice]');

    await noSideScroll(page);
    await expectNoViolations(page);
  });
});

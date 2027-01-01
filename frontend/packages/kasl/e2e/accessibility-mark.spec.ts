import { type Page, expect, test } from '@playwright/test';
import {
  LOCALHOST,
  SAVED_AT,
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
import { png } from './file-fixtures.ts';

/*
 * 웹 접근성 인증마크 (`/accessibility-mark`): 최고관리자가 인증기관에서 받은 마크 파일과 인증기관·인증일·만료일·인증 범위를 적는다
 * (공개 화면의 푸터는 데모 사이트의 E2E가 본다). 가짜 서버의 처음 상태: 마크가 없다. `accessibilityMark` 패치로 넣는다
 * (`shown`은 공개 중, `expiring`은 30일 뒤 만료, `expired`는 어제 만료).
 */

test.use({ baseURL: LOCALHOST });

const main = (page: Page) => page.getByRole('main');
const notices = (page: Page) => page.getByRole('region', { name: '알림', exact: true });
const nav = (page: Page) => page.getByRole('navigation', { name: '관리자 메뉴' });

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

test.describe('웹 접근성 인증마크', () => {
  test('화면 구조: 메뉴에서 열면 법의 안내와 마크를 옮겨 적는 안내, 칸마다의 설명이 있고, 인증기관은 비워 예만 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/');
    await (await menuLink(page, '웹 접근성 인증마크')).click();

    await expect(h1(page, '웹 접근성 인증마크')).toBeVisible();
    await expect(
      main(page).getByText('인증을 받은 사이트만 마크를 붙일 수 있습니다'),
    ).toBeVisible();
    await expect(
      main(page).getByText(/마크 이미지 아래쪽에는 인증기관과 유효기간이 적혀 있습니다/),
    ).toBeVisible();
    const certifier = page.getByRole('textbox', { name: /^인증기관/ });
    // 지정 기관이 여럿이고 이름이 바뀌므로 채워 두지 않는다
    await expect(certifier).toHaveValue('');
    // 칸 안의 흐린 안내 글은 쓰지 않는다: 화면 낭독기가 읽지 않기도 하고, 입력하면 사라지고, 대비가 낮다
    await expect(certifier).not.toHaveAttribute('placeholder');
    // 예시와 왜 묻는지는 보이는 설명 글에 있고, 칸의 설명으로 함께 읽힌다
    await expect(certifier).toHaveAccessibleDescription(
      /마크에 적힌 이름 그대로 입력합니다\(예: 한국정보접근성인증평가원\)/,
    );
    await expect(main(page).getByText(/\(예: 한국정보접근성인증평가원\)/)).toBeVisible();
    await expect(page.getByLabel(/^인증일/).and(page.locator('input'))).toHaveAccessibleDescription(
      /1년 뒤의 전날/,
    );
    await expect(page.getByLabel(/^만료일/).and(page.locator('input'))).toHaveAccessibleDescription(
      /1년을 넘을 수 없고/,
    );
    await expect(page.getByRole('textbox', { name: /^인증 범위/ })).toHaveAccessibleDescription(
      /.+/,
    );
  });

  test('마크 파일과 인증 정보를 적으면 저장하고, 만료일은 인증일의 1년 뒤 전날로 채운다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/accessibility-mark');
    const today = kstDate(0);

    await page.locator('[data-kasl-image-slot-field] input[type="file"]').setInputFiles({
      name: 'wa-mark.png',
      mimeType: 'image/png',
      buffer: png(240, 100),
    });
    await expect(page.getByText(/wa-mark\.png, 가로 240px/)).toBeVisible();
    await page.getByRole('textbox', { name: /^인증기관/ }).fill('한국정보접근성인증평가원');
    await page
      .getByLabel(/^인증일/)
      .and(page.locator('input'))
      .fill(today);
    // 1월 1일에 인증받으면 만료일은 같은 해의 12월 31일이다
    const [year = 0, month = 0, day = 0] = today.split('-').map(Number);
    const expires = new Date(Date.UTC(year + 1, month - 1, day - 1)).toISOString().slice(0, 10);
    await expect(page.getByLabel(/^만료일/).and(page.locator('input'))).toHaveValue(expires);
    await page.getByRole('textbox', { name: /^인증 범위/ }).fill('https://www.example.or.kr');
    await page.getByRole('button', { name: '저장' }).click();

    await expect(actionStatus(page, SAVED_AT)).toBeVisible();
    await expect(main(page).getByRole('heading', { name: '인증 정보 수정' })).toBeVisible();
    await expect(main(page).getByText('공개 중', { exact: true })).toBeVisible();
    await expect(
      main(page).getByText(
        /^웹 접근성 품질인증 마크 \(인증기관 한국정보접근성인증평가원, 유효기간 /,
      ),
    ).toBeVisible();
  });

  test('만료일이 인증일보다 앞이면 보내지 않고 그 칸으로 초점을 옮긴다', async ({ page }) => {
    await openLoggedIn(page, '/accessibility-mark', { accessibilityMark: 'shown' });
    const certifiedOn = await page
      .getByLabel(/^인증일/)
      .and(page.locator('input'))
      .inputValue();
    const expiresOn = page.getByLabel(/^만료일/).and(page.locator('input'));

    await expiresOn.fill(certifiedOn);
    await page.getByRole('button', { name: '저장' }).click();

    await expect(expiresOn).toHaveAccessibleDescription(/만료일은 인증일보다 뒤여야 합니다/);
    await expect(expiresOn).toBeFocused();
    await expect(expiresOn).toHaveAttribute('aria-invalid', 'true');
  });

  test('만료가 다가오면 갱신을 알리고, 만료되면 "만료됨"으로 남는다', async ({ page }) => {
    await openLoggedIn(page, '/accessibility-mark', { accessibilityMark: 'expiring' });
    await expect(main(page).getByText('만료 임박', { exact: true })).toBeVisible();

    await world(page, { accessibilityMark: 'expired' });
    await page.reload();
    await expect(main(page).getByText('만료됨', { exact: true })).toBeVisible();
  });

  test('지우면 확인을 거쳐 초점이 본문으로 간다', async ({ page }) => {
    await openLoggedIn(page, '/accessibility-mark', { accessibilityMark: 'expired' });

    await main(page).getByRole('button', { name: '인증 정보 삭제' }).click();
    const dialog = dialogTitled(page, 'alertdialog', '인증 정보 삭제');
    await expect(dialog.getByRole('button', { name: '취소' })).toBeFocused();
    await dialog.getByRole('button', { name: '인증 정보 삭제' }).click();

    await expect(notices(page)).toContainText('인증 정보를 삭제했습니다.');
    await expect(main(page).getByRole('heading', { name: '인증 정보 입력' })).toBeVisible();
    await expect(main(page)).toBeFocused();
  });

  test('다른 관리자가 먼저 고쳤으면 덮어쓰지 않고 쓰던 내용을 남긴다. [최신 내용 다시 불러오기]를 누를 때만 다시 채운다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/accessibility-mark', { accessibilityMark: 'shown' });
    const scope = page.getByRole('textbox', { name: /^인증 범위/ });
    await expect(scope).toHaveValue('https://www.example.or.kr (국문 사이트 전체)');
    await world(page, { touchAccessibilityMark: true });

    await scope.fill('덮어쓰려는 범위');
    await page.getByRole('button', { name: '저장' }).click();

    await expect(failedStatus(page, /다른 곳에서 먼저 수정했습니다\./)).toBeVisible();
    await expect(scope).toHaveValue('덮어쓰려는 범위');
    await page.getByRole('button', { name: '최신 내용 다시 불러오기' }).click();
    await expect(scope).toHaveValue('https://www.example.or.kr (국문 사이트 전체)');
  });

  test('최고관리자가 아니면 메뉴에 없고 주소로 들어와도 접근 권한 없음이다', async ({ page }) => {
    await openLoggedIn(page, '/accessibility-mark', {
      superAdmin: false,
      permissions: ['redirect:VIEW'],
    });

    await expect(h1(page, '접근 권한이 없습니다')).toBeVisible();
    await expect(
      nav(page).getByRole('link', { name: '웹 접근성 인증마크', includeHidden: true }),
    ).toHaveCount(0);
  });
});

test.describe('axe 접근성 검사 (위반 0건): 웹 접근성 인증마크', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 만료 임박인 인증과 입력 오류`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/accessibility-mark', { accessibilityMark: 'expiring' });
      await present(page, 'main dl');
      await page.locator('main input[type="date"]').first().fill('');
      await page.locator('main button[type="submit"]').click();
      await present(page, 'main [aria-invalid="true"]');

      await expectNoViolations(page);
    });
  }

  test('좁은 화면(320px): 페이지 가로 스크롤이 없고 위반이 없다', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openForAxe(page, '/accessibility-mark', { accessibilityMark: 'expired' });
    await present(page, 'main dl');

    await noSideScroll(page);
    await expectNoViolations(page);
  });
});

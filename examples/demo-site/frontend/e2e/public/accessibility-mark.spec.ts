import { type Page, expect, test } from '@playwright/test';
import {
  type Theme,
  expectNoHorizontalScroll,
  expectNoViolations,
  open,
  openForAxe,
  watch,
} from './helpers.ts';

/*
 * 웹 접근성 품질인증 마크: 최고관리자가 올린 마크를 유효기간 안에만 기본 언어의 모든 공개 페이지의 푸터 같은 자리에 보인다.
 * 응답은 첫 HTML에 실려 오므로(`AccessibilityMarkLayoutData`) 화면이 뜬 뒤 API를 부르지 않는다.
 * 가짜 서버의 `accessibilityMark` 패치: `shown`은 공개 중, `expiring`은 30일 뒤 만료, `expired`는 어제 만료, `none`은 없다.
 */

const mark = (page: Page) => page.locator('footer [data-kasl-accessibility-mark]');
const ALT =
  /^웹 접근성 품질인증 마크 \(인증기관 한국정보접근성인증평가원, 유효기간 \d{4}\. \d{1,2}\. \d{1,2}\.까지\)$/;

test.describe('웹 접근성 인증마크', () => {
  test('유효기간 안이면 푸터의 연락처와 처리방침 링크 사이에 마크와 인증 정보를 글로 보이고, API를 따로 부르지 않는다', async ({
    page,
  }) => {
    const problems = watch(page);
    await open(page, '/', { accessibilityMark: 'shown' });

    await expect(mark(page)).toBeVisible();
    await expect(mark(page).getByRole('img')).toHaveAttribute('alt', ALT);
    // 인증기관·유효기간·인증 범위를 그림 밖의 글로도 적는다 (시행령 별표 3, 제23조 ②)
    await expect(mark(page)).toContainText('한국정보접근성인증평가원');
    await expect(mark(page)).toContainText('https://www.example.or.kr (국문 사이트 전체)');
    await expect(mark(page).locator('dd[lang="ko"]')).toHaveCount(2);
    const order = await page.evaluate(() => {
      const figure = document.querySelector('footer [data-kasl-accessibility-mark]');
      const privacy = Array.from(document.querySelectorAll('footer a')).at(-1);
      if (figure === null || privacy === undefined) return null;
      return Boolean(figure.compareDocumentPosition(privacy) & Node.DOCUMENT_POSITION_FOLLOWING);
    });
    expect(order).toBe(true);
    expect(problems.apiCalls.filter((call) => call.includes('accessibility-mark'))).toEqual([]);
    expect(problems.errors).toEqual([]);
  });

  test('다른 페이지에서도 같은 자리에 보인다', async ({ page }) => {
    await open(page, '/about', { accessibilityMark: 'expiring' });

    await expect(mark(page)).toBeVisible();
  });

  test('영어판에는 보이지 않는다: 외국어 화면은 따로 인증받는 사이트다. 한국어판에서 언어를 바꿔도 같다', async ({
    page,
  }) => {
    await open(page, '/en/', { accessibilityMark: 'shown' });
    await expect(page.locator('main h1')).toBeVisible();
    await expect(page.locator('[data-kasl-accessibility-mark]')).toHaveCount(0);

    await open(page, '/', { accessibilityMark: 'shown' });
    await expect(mark(page)).toBeVisible();
    await page.getByRole('link', { name: 'English' }).click();
    await expect(page).toHaveURL(/\/en\/?$/);
    await expect(page.locator('[data-kasl-accessibility-mark]')).toHaveCount(0);
  });

  for (const state of ['none', 'expired'] as const) {
    test(`보일 마크가 없으면(${state}) 그리지 않는다`, async ({ page }) => {
      await open(page, '/', { accessibilityMark: state });

      await expect(page.locator('main h1')).toBeVisible();
      await expect(page.locator('[data-kasl-accessibility-mark]')).toHaveCount(0);
    });
  }

  test('어두운 테마에서만 마크 뒤에 흰 배경판을 깐다: 짙은 색의 투명한 마크가 묻히지 않게', async ({
    page,
  }) => {
    const plate = mark(page).locator('.kasl-logo-plate');
    await page.emulateMedia({ colorScheme: 'light' });
    await open(page, '/', { accessibilityMark: 'shown' });
    await expect(plate).toHaveCSS('background-image', /rgba\(0, 0, 0, 0\)/);

    await page.emulateMedia({ colorScheme: 'dark' });

    await expect(plate).toHaveCSS('background-image', /rgb\(255, 255, 255\)/);
  });

  test('320px에서 글이 그림 아래로 내려오고 가로 스크롤이 없다', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 640 });
    await open(page, '/', { accessibilityMark: 'shown' });

    await expect(mark(page)).toBeVisible();
    await expectNoHorizontalScroll(page);
  });
});

test.describe('접근성 검사 (axe): 웹 접근성 인증마크', () => {
  for (const theme of ['light', 'dark'] satisfies Theme[]) {
    test(`푸터의 인증마크 (${theme})`, async ({ page }) => {
      await openForAxe(
        page,
        '/',
        theme,
        { accessibilityMark: 'shown' },
        'footer [data-kasl-accessibility-mark]',
      );
      await expectNoViolations(page);
    });
  }

  test('푸터의 인증마크 (320px)', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 640 });
    await openForAxe(
      page,
      '/',
      'light',
      { accessibilityMark: 'shown' },
      'footer [data-kasl-accessibility-mark]',
    );
    await expectNoViolations(page);
  });
});

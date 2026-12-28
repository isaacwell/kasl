import { type Locator, type Page, expect, test } from '@playwright/test';
import { LOCALHOST, openLoggedIn, useTheme, world } from './auth-helpers.ts';
import { darkTransparentLogo } from './file-fixtures.ts';

/*
 * 어두운 테마의 로고: 짙은 색의 투명 PNG 로고가 어두운 바탕에 묻히지 않게 로고 뒤에 밝은 배경판(`kasl-logo-plate`)을 깐다.
 * 밝은 테마에서는 배경판이 없고 로고의 자리도 같다.
 */

test.use({ baseURL: LOCALHOST });

const LOGO_URL = '/api/public/images/dark-logo.png';
const LOGO = darkTransparentLogo(160, 40);

/** 서버가 관리자 HTML에 넣는 로고 메타를 넣고, 로고 파일을 준다 */
async function serveLogo(page: Page): Promise<void> {
  await page.route(`**${LOGO_URL}`, (route) =>
    route.fulfill({ contentType: 'image/png', body: LOGO }),
  );
  await page.addInitScript((url) => {
    const meta = (name: string, content: string) => {
      const element = document.createElement('meta');
      element.name = name;
      element.content = content;
      return element;
    };
    // 문서를 읽기 시작할 때는 <head>가 없으므로 생긴 뒤에 넣는다
    new MutationObserver((_, observer) => {
      const head = document.querySelector('head');
      if (head === null) return;
      observer.disconnect();
      head.append(meta('kasl-admin-logo', url), meta('kasl-admin-logo-alt', '데모문화재단 로고'));
    }).observe(document, { childList: true, subtree: true });
  }, LOGO_URL);
}

const brandLogo = (page: Page) => page.locator('[data-kasl-admin-logo]');
const plateOf = (image: Locator) =>
  image.locator('xpath=ancestor-or-self::*[contains(@class, "kasl-logo-plate")][1]');

/** 로고의 투명한 곳에 보이는 색(가운데 투명 줄의 한 점)을 화면 캡처에서 읽는다 */
async function colorBehind(page: Page, image: Locator): Promise<number[]> {
  await expect(image).toHaveJSProperty('complete', true);
  const box = await image.boundingBox();
  if (box === null) throw new Error('로고가 보이지 않습니다.');
  // 160px 그림의 90~100px은 투명한 줄이다
  const shot = await page.screenshot({
    clip: { x: box.x + (box.width * 95) / 160, y: box.y + box.height / 2, width: 1, height: 1 },
  });
  return page.evaluate(async (base64) => {
    const bytes = Uint8Array.from(atob(base64), (char) => char.charCodeAt(0));
    const bitmap = await createImageBitmap(new Blob([bytes], { type: 'image/png' }));
    const context = new OffscreenCanvas(1, 1).getContext('2d');
    if (context === null) throw new Error('canvas');
    context.drawImage(bitmap, 0, 0);
    return [...context.getImageData(0, 0, 1, 1).data].slice(0, 3);
  }, shot.toString('base64'));
}

const WHITE = [255, 255, 255];

test.describe('어두운 테마의 로고', () => {
  for (const { screen, open } of [
    { screen: '머리글', open: (page: Page) => openLoggedIn(page, '/') },
    {
      screen: '로그인 화면',
      open: async (page: Page) => {
        await world(page, { reset: true, loggedIn: false });
        await page.goto('/login');
      },
    },
  ]) {
    test(`${screen}: 어두운 테마에서만 흰 배경판을 깔고 자리는 그대로다`, async ({ page }) => {
      await serveLogo(page);
      await page.emulateMedia({ colorScheme: 'light' });
      await open(page);
      await expect(brandLogo(page)).toBeVisible();
      await expect(plateOf(brandLogo(page))).toHaveCSS('background-image', /rgba\(0, 0, 0, 0\)/);
      const light = await brandLogo(page).boundingBox();

      await page.emulateMedia({ colorScheme: 'dark' });

      expect(await colorBehind(page, brandLogo(page))).toEqual(WHITE);
      await expect(plateOf(brandLogo(page))).toHaveCSS('background-image', /rgb\(255, 255, 255\)/);
      expect(await brandLogo(page).boundingBox()).toEqual(light);
    });
  }

  test('Windows 대비 테마: 바탕이 어두우면 흰 배경판이 남고, 밝으면 없다', async ({ page }) => {
    await serveLogo(page);
    await page.emulateMedia({ forcedColors: 'active', colorScheme: 'dark' });
    await openLoggedIn(page, '/');
    await expect(brandLogo(page)).toBeVisible();

    expect(await colorBehind(page, brandLogo(page))).toEqual(WHITE);

    await page.emulateMedia({ forcedColors: 'active', colorScheme: 'light' });
    await expect(plateOf(brandLogo(page))).toHaveCSS('background-image', /rgba\(0, 0, 0, 0\)/);
  });

  test('사이트 설정의 로고 미리보기에도 흰 배경판을 깐다', async ({ page }) => {
    await useTheme(page, 'dark');
    await openLoggedIn(page, '/site-settings');
    const section = page.getByRole('region', { name: '사이트 로고' });

    await section.locator('input[type="file"]').setInputFiles({
      name: 'dark-logo.png',
      mimeType: 'image/png',
      buffer: LOGO,
    });

    const preview = section.locator('[data-kasl-image] img');
    await expect(preview).toBeVisible();
    await expect(preview).toHaveCSS('background-image', /rgb\(255, 255, 255\)/);
  });

  test('웹 접근성 인증마크를 올리는 칸의 미리보기에도 흰 배경판을 깐다', async ({ page }) => {
    await useTheme(page, 'dark');
    await openLoggedIn(page, '/accessibility-mark');

    await page.locator('[data-kasl-image-slot-field] input[type="file"]').setInputFiles({
      name: 'wa-mark.png',
      mimeType: 'image/png',
      buffer: LOGO,
    });

    const preview = page.locator('[data-kasl-image-slot-field] [data-kasl-image] img');
    await expect(preview).toBeVisible();
    await expect(preview).toHaveCSS('background-image', /rgb\(255, 255, 255\)/);
  });
});

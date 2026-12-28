import type { Page } from '@playwright/test';
import { ADMIN, expect, h1, test } from './helpers.ts';

/*
 * 첫 HTML: 실제 서버가 프론트 빌드 산출물의 HTML 템플릿을 채워 내보낸 HTML을 본다.
 * 글이 있어야 하는 주소(상세, 게시판, /privacy)는 그 글을 만드는 흐름의 테스트가 함께 본다.
 */

/** 화면이 부른 API의 경로(쿼리 포함). 초기 데이터가 있으면 비어 있어야 한다 */
function apiCalls(page: Page): string[] {
  const calls: string[] = [];
  page.on('request', (request) => {
    const url = new URL(request.url());
    if (url.pathname.startsWith('/api/')) calls.push(`${request.method()} ${url.pathname}`);
  });
  return calls;
}

/** React가 서버 본문을 이어받았다(서버 본문 표시가 사라지거나 프리렌더 위에 붙었다) */
async function mounted(page: Page): Promise<void> {
  await expect(page.locator('html')).not.toHaveClass(/kasl-wait/);
  await expect(page.locator('#root [data-kasl-ssr]')).toHaveCount(0);
}

const PAGES = [
  { path: '/', heading: '홈', lang: 'ko', prerender: true },
  { path: '/about', heading: '사이트 소개', lang: 'ko', prerender: true },
  { path: '/contact', heading: '문의하기', lang: 'ko', prerender: true },
  // 방문자 AI의 안내 페이지(프리렌더). AI를 켜지 않은 기본 구성에서는 레이아웃의 방문자 AI가 상태를 묻지 않는다
  { path: '/assistant', heading: 'AI 안내', lang: 'ko', prerender: true },
  { path: '/example-posts', heading: '행사 안내', lang: 'ko', prerender: false },
  { path: '/example-ordered', heading: '사업 분야', lang: 'ko', prerender: false },
  { path: '/en/about', heading: 'About this site', lang: 'en', prerender: true },
  { path: '/en/assistant', heading: 'AI guide', lang: 'en', prerender: true },
  { path: '/en/example-posts', heading: 'Events', lang: 'en', prerender: false },
] as const;

test.describe('서버가 채운 HTML', () => {
  for (const { path, heading, lang, prerender } of PAGES) {
    test(`${path}: 제목·언어·canonical·사이트 이름이 채워져 오고 보안 헤더가 붙는다`, async ({
      request,
      baseURL,
    }) => {
      const response = await request.get(path);
      expect(response.status()).toBe(200);
      const headers = response.headers();
      const html = await response.text();

      expect(html).toContain(`<html lang="${lang}"`);
      expect(html).toMatch(new RegExp(`<title>${heading}( - [^<]+)?</title>`));
      expect(html).toContain(
        `<link rel="canonical" href="${baseURL ?? ''}${path === '/' ? '/' : path}"`,
      );
      expect(html).toMatch(/<meta name="kasl-site-name" content="[^"]*"/);
      expect(html).toContain(`>${heading}</h1>`);
      expect(html).toContain(prerender ? 'data-kasl-render="prerender"' : 'data-kasl-ssr');
      // 자리 표시가 남지 않는다
      expect(html).not.toContain('<!--kasl:');

      // 캐시와 쿠키
      expect(headers['cache-control']).toBe('no-cache');
      expect(headers['etag']).toBeTruthy();
      expect(headers['set-cookie']).toBeUndefined();
      // 보안 헤더
      const csp = headers['content-security-policy'] ?? '';
      expect(csp).toContain("default-src 'self'");
      expect(csp).toMatch(/script-src 'self' 'sha256-[^']+'/);
      expect(csp).not.toContain("'unsafe-eval'");
      expect(csp).toContain("frame-ancestors 'none'");
      expect(headers['x-content-type-options']).toBe('nosniff');
      expect(headers['x-frame-options']).toBe('DENY');
      expect(headers['referrer-policy']).toBe('strict-origin-when-cross-origin');
      expect(headers['permissions-policy']).toContain('camera=()');
    });

    test(`${path}: 화면이 이어받을 때 API를 다시 부르지 않고 오류가 없다`, async ({ page }) => {
      const calls = apiCalls(page);
      await page.goto(path);
      await mounted(page);

      await expect(h1(page, heading)).toBeVisible();
      await expect(page.locator('head title')).toHaveCount(1);
      await page.waitForLoadState('networkidle');
      // 초기 데이터를 그대로 썼다. 하이드레이션 오류와 CSP 위반은 `problems` 감시가 본다
      expect(calls).toEqual([]);
    });
  }

  test('같은 ETag로 다시 물으면 304다', async ({ request }) => {
    const first = await request.get('/about');
    const etag = first.headers()['etag'] ?? '';
    const second = await request.get('/about', { headers: { 'If-None-Match': etag } });
    expect(second.status()).toBe(304);
  });

  test('없는 주소는 404 상태 코드에 같은 HTML 템플릿으로 온다', async ({ page }) => {
    const response = await page.goto('/no-such-page');
    expect(response?.status()).toBe(404);
    expect(response?.headers()['cache-control']).toBe('no-store');
    const html = (await response?.text()) ?? '';
    expect(html).toContain('<meta name="robots" content="noindex"');
    expect(html).toMatch(/<meta name="kasl-site-name" content="[^"]*"/);

    await mounted(page);
    await expect(h1(page, '페이지를 찾을 수 없습니다')).toBeVisible();
    await page.getByRole('main').getByRole('link', { name: '첫 화면으로' }).click();
    await expect(h1(page, '홈')).toBeVisible();
  });

  test('끝에 빗금이 붙은 주소는 301로 옮긴다', async ({ request }) => {
    const response = await request.get('/about/', { maxRedirects: 0 });
    expect(response.status()).toBe(301);
    expect(response.headers()['location']).toBe('/about');
  });

  test('HTML 템플릿은 정적 파일로 내주지 않고, 번들 파일은 오래 캐시한다', async ({ request }) => {
    for (const path of ['/index.html', '/admin.html']) {
      const response = await request.get(path);
      expect(response.status(), path).toBe(404);
      expect(await response.text(), path).not.toContain('<!--kasl:');
    }
    const html = await (await request.get('/')).text();
    const script = /src="(\/assets\/[^"]+\.js)"/.exec(html)?.[1] ?? '';
    const asset = await request.get(script);
    expect(asset.status()).toBe(200);
    expect(asset.headers()['cache-control']).toContain('immutable');
  });

  test('robots.txt와 sitemap.xml: 개발 환경은 색인을 받지 않고, 관리자 주소가 드러나지 않는다', async ({
    request,
  }) => {
    const robots = await (await request.get('/robots.txt')).text();
    expect(robots).toContain('Disallow: /');
    expect(robots).not.toContain(ADMIN);
    const sitemap = await request.get('/sitemap.xml');
    expect(sitemap.status()).toBe(200);
    expect(await sitemap.text()).not.toContain(ADMIN);
  });
});

test.describe('라우트마다 제공하는 언어', () => {
  test('한국어로만 제공하는 페이지: 영어 주소는 302로 한국어 주소에 보내고, sitemap과 hreflang에 영어판이 없다', async ({
    request,
    baseURL,
  }) => {
    const redirected = await request.get('/en/history', { maxRedirects: 0 });
    expect([redirected.status(), redirected.headers()['location']]).toEqual([
      302,
      '/history?unavailable=en',
    ]);

    const html = await (await request.get('/history')).text();
    expect(html).toContain('<html lang="ko"');
    expect(html).not.toContain('hreflang');

    const sitemap = await (await request.get('/sitemap.xml')).text();
    expect(sitemap).toContain(`<loc>${baseURL ?? ''}/history</loc>`);
    expect(sitemap).not.toContain('/en/history');
  });

  test('옮겨 온 화면은 요청한 언어로 안내하고, 영어 메뉴에는 그 페이지가 없다', async ({
    page,
  }) => {
    await page.goto('/en/history');
    await expect(h1(page, '연혁')).toBeVisible();
    const notice = page.locator('[data-site-locale-notice] p');
    await expect(notice).toHaveText('This page is only available in Korean');
    await expect(notice).toHaveAttribute('lang', 'en');

    await page.goto('/en');
    await expect(
      page.getByRole('navigation', { name: 'Main menu' }).getByRole('link', { name: 'History' }),
    ).toHaveCount(0);
  });
});

test.describe('JavaScript 없이', () => {
  test.use({ javaScriptEnabled: false });

  test('고정 페이지와 목록이 보이고 링크로 이동할 수 있다', async ({ page }) => {
    await page.goto('/en/about');
    await expect(page.locator('h1')).toHaveText('About this site');
    await expect(page.locator('html')).toHaveAttribute('lang', 'en');

    await page.locator('nav a', { hasText: 'Events' }).first().click();
    await expect(page.locator('[data-kasl-ssr] h1')).toHaveText('Events');
    await expect(page.locator('[data-kasl-ssr] h1')).toBeVisible();
  });
});

test.describe('관리자 HTML 템플릿', () => {
  test('관리자 주소: 관리자 번들이 관리자 주소 메타로 뜨고 로그인 화면으로 간다', async ({
    page,
  }) => {
    const response = await page.goto(ADMIN);
    const headers = response?.headers() ?? {};
    expect(headers['cache-control']).toBe('no-store');
    expect(headers['x-robots-tag']).toContain('noindex');
    await expect(page.locator('meta[name="kasl-admin-base"]')).toHaveAttribute('content', ADMIN);

    await expect(h1(page, '관리자 로그인')).toBeVisible();
    await expect(page).toHaveURL(new RegExp(`${ADMIN}/login`));
  });

  test('공개 화면의 번들과 HTML에 관리자 주소가 없다', async ({ request }) => {
    const html = await (await request.get('/')).text();
    expect(html).not.toContain(ADMIN);
    expect((await request.get('/admin')).status()).toBe(404);
  });
});

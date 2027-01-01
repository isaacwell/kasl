import { type Page, expect, test } from '@playwright/test';
import {
  SITE,
  boxOf,
  h1,
  layoutShift,
  main,
  measureShift,
  mounted,
  open,
  watch,
  world,
} from './helpers.ts';

/*
 * 첫 HTML에서 넘어온 화면: 서버가 넣은 본문과 초기 데이터 위에서 React가 깜빡임·화면 밀림 없이 이어지는지,
 * 운영의 CSP에서 막히는 것이 없는지 본다. 서버 쪽 규칙은 가짜 서버가 백엔드(`FirstHtml`)와 같은 방식으로 따라 한다.
 */

/** 화면 밀림 점수의 기준. Core Web Vitals의 "좋음"(0.1)보다 엄하게 잡는다 */
const CLS_LIMIT = 0.02;

/** 데이터 페이지: 서버가 초기 데이터를 넣는다. `ready`는 내용이 그려졌음을 알리는 요소 */
const SERVER_PAGES = [
  { path: '/example-posts', title: `행사 안내 - ${SITE}`, heading: '행사 안내' },
  { path: '/example-posts/24', title: `봄 행사 안내 - ${SITE}`, heading: '봄 행사 안내' },
  { path: '/example-ordered', title: `사업 분야 - ${SITE}`, heading: '사업 분야' },
  { path: '/example-page', title: `재단 소개 - ${SITE}`, heading: '재단 소개' },
] as const;

/** 고정 페이지: 빌드할 때 만든 HTML 위에 이어 붙는다 */
const PRERENDERED_PAGES = [
  { path: '/', title: `홈 - ${SITE}`, heading: '홈' },
  { path: '/about', title: `사이트 소개 - ${SITE}`, heading: '사이트 소개' },
  { path: '/contact', title: `문의하기 - ${SITE}`, heading: '문의하기' },
  {
    path: '/privacy-request',
    title: `개인정보 열람·정정·삭제·처리정지 요구 - ${SITE}`,
    heading: '개인정보 열람·정정·삭제·처리정지 요구',
  },
] as const;

/**
 * 화면이 뜬 뒤에 부르는 내용: 댓글은 첫 HTML에 넣지 않고 본문 뒤에 붙는다.
 * 값은 그 내용이 다 그려졌음을 알리는 선택자다
 */
const LATE_CONTENT: Partial<Record<string, string>> = {
  '/example-posts/24': '[data-kasl-comments]:not([data-kasl-comments="loading"])',
};

/** 글 상세의 본문 뒤 댓글이 부르는 API(댓글 목록, 작성 표) */
const isCommentApi = (url: string) => url.startsWith('/api/public/comments');

test.describe('데이터 페이지: 초기 데이터로 바로 그린다', () => {
  for (const { path, title, heading } of SERVER_PAGES) {
    test(`${path}: API를 다시 부르지 않고, 제목이 서버가 낸 것과 같고, CSP 위반이 없다`, async ({
      page,
    }) => {
      const problems = watch(page);
      await world(page, { reset: true });
      const response = await page.goto(path);
      // 서버가 낸 제목(React가 뜨기 전의 HTML)
      const served = /<title>([^<]*)<\/title>/.exec((await response?.text()) ?? '')?.[1];
      await mounted(page);

      await expect(h1(page, heading)).toBeVisible();
      expect(served).toBe(title);
      await expect(page).toHaveTitle(title);
      // 제목 태그는 하나뿐이다
      await expect(page.locator('head title')).toHaveCount(1);
      // 첫 진입에서는 초점을 옮기지 않는다
      await expect(h1(page, heading)).not.toBeFocused();
      // 초기 데이터를 그대로 썼다: 공개 API를 부르지 않았다. 댓글은 첫 HTML에 넣지 않아 화면이 부른다
      expect(problems.apiCalls.filter((url) => !isCommentApi(url))).toEqual([]);
      // hydration 오류, CSP 위반, 예외가 없다
      expect(problems.errors).toEqual([]);
    });
  }

  test('2쪽: 제목에 쪽 번호가 붙고 서버가 낸 제목과 같다', async ({ page }) => {
    const problems = watch(page);
    await world(page, { reset: true, extraPublishedPosts: 30 });
    const response = await page.goto('/example-posts?page=2');
    const served = /<title>([^<]*)<\/title>/.exec((await response?.text()) ?? '')?.[1];
    await mounted(page);

    expect(served).toBe(`행사 안내 2페이지 - ${SITE}`);
    await expect(page).toHaveTitle(`행사 안내 2페이지 - ${SITE}`);
    expect(problems.apiCalls).toEqual([]);
    expect(problems.errors).toEqual([]);
  });

  test('영어판: 초기 데이터의 주소에 언어가 붙어 있고 화면이 같은 주소를 쓴다', async ({
    page,
  }) => {
    const problems = watch(page);
    await world(page, { reset: true });
    await page.goto('/en/example-posts/20');
    await mounted(page);

    await expect(h1(page, 'Year-end open house')).toBeVisible();
    await expect(page).toHaveTitle('Year-end open house - KASL Demo');
    expect(problems.apiCalls.filter((url) => !isCommentApi(url))).toEqual([]);
    expect(problems.errors).toEqual([]);
  });
});

test.describe('고정 페이지: 미리 만든 HTML 위에 이어 붙는다', () => {
  for (const { path, title, heading } of PRERENDERED_PAGES) {
    test(`${path}: hydration 오류와 CSP 위반이 없고 제목이 같다`, async ({ page }) => {
      const problems = watch(page);
      await world(page, { reset: true });
      const response = await page.goto(path);
      const html = (await response?.text()) ?? '';
      await mounted(page);

      // 서버가 준 HTML에 이미 화면이 들어 있다(검색엔진이 읽는다)
      expect(html).toContain('data-kasl-render="prerender"');
      // 긴 제목에는 줄을 바꿀 자리(`<wbr>`)가 있다
      expect(html.replaceAll('<wbr/>', '')).toContain(`>${heading}</h1>`);
      await expect(h1(page, heading)).toBeVisible();
      await expect(page).toHaveTitle(title);
      await expect(page.locator('head title')).toHaveCount(1);
      // 섞인 페이지의 DB 부분도 초기 데이터로 그린다
      expect(problems.apiCalls).toEqual([]);
      expect(problems.errors).toEqual([]);
    });
  }
});

test.describe('화면 밀림', () => {
  const VIEWPORTS = [
    { name: 'PC', width: 1280, height: 800 },
    { name: '휴대폰', width: 390, height: 780 },
  ] as const;

  for (const viewport of VIEWPORTS) {
    for (const { path } of [...SERVER_PAGES, ...PRERENDERED_PAGES]) {
      test(`${path} (${viewport.name}): 화면이 뜬 뒤 내용이 밀리지 않는다`, async ({ page }) => {
        await page.setViewportSize({ width: viewport.width, height: viewport.height });
        await measureShift(page);
        await world(page, { reset: true });
        await page.goto(path);
        await mounted(page);
        const before = await boxOf(page, 'main h1');
        const late = LATE_CONTENT[path];
        if (late !== undefined) {
          // 늦게 오는 댓글은 첫 화면 밖(본문 뒤)에서 시작해 보이는 자리를 밀지 않는다. 댓글 응답이 언제 오는지에 따라
          // 아래 푸터의 첫 자리가 달라지므로(부하가 크면 화면이 뜬 뒤에 온다), 댓글까지 그려진 자리를 기준으로 삼는다
          await page.locator(late).waitFor();
          expect((await boxOf(page, late))?.top).toBeGreaterThanOrEqual(viewport.height);
        }
        const footerBefore = await boxOf(page, 'footer');

        // 이미지와 늦게 오는 내용까지 다 그려질 때까지 기다린다
        await page.waitForLoadState('networkidle');
        await page.evaluate(
          () =>
            new Promise((resolve) => {
              requestAnimationFrame(() => requestAnimationFrame(resolve));
            }),
        );

        // 제목과 푸터의 자리가 그대로다(엔진과 관계없이 본다)
        expect(await boxOf(page, 'main h1')).toEqual(before);
        expect(await boxOf(page, 'footer')).toEqual(footerBefore);
        // 브라우저가 잰 레이아웃 이동 점수 (지원하는 엔진에서만 값이 쌓인다)
        const shift = await layoutShift(page);
        expect(shift.cls).toBeLessThan(CLS_LIMIT);
      });
    }
  }

  test('팝업존: 공지가 넘어가도 아래 내용이 밀리지 않는다', async ({ page }) => {
    await measureShift(page);
    await open(page, '/');
    const next = page.getByRole('button', { name: '다음', exact: true });
    await expect(next).toBeVisible();
    const before = await boxOf(page, 'main > section > h2');

    await next.click();
    await next.click();

    expect(await boxOf(page, 'main > section > h2')).toEqual(before);
  });

  test('팝업존: 공지가 없으면 같은 자리에 대신할 내용을 보인다', async ({ page }) => {
    await open(page, '/');
    const withNotices = await boxOf(page, 'main > section > h2');

    await open(page, '/', { popupZone: 'empty' });

    await expect(main(page).getByText('어서 오세요')).toBeVisible();
    await expect(page.getByRole('heading', { name: '알림' })).toHaveCount(0);
    expect(await boxOf(page, 'main > section > h2')).toEqual(withNotices);
  });
});

/*
 * 미리 만든 HTML에 폼이 들어 있는 화면은 회원 로그인이다. 느린 연결에서는 스크립트가 오기 전에 입력하고 보낼 수 있다:
 * 그때 브라우저가 폼을 직접 보내면 비밀번호가 주소(방문 기록, 서버 로그)에 실린다.
 */
test.describe('스크립트가 준비되기 전의 로그인', () => {
  const EMAIL = 'member@example.com';
  const PASSWORD = 'Correct-Horse-Battery-1';
  const email = (page: Page) => main(page).locator('input[name="email"]');
  const password = (page: Page) => main(page).locator('input[name="password"]');
  const keepLogin = (page: Page) => main(page).locator('input[name="keepLogin"]');
  const submit = (page: Page) => main(page).getByRole('button', { name: '로그인', exact: true });

  /**
   * 스크립트의 응답을 붙잡아 둔 채 로그인 화면을 연다. 돌려준 `release`를 부르면 스크립트가 온다.
   * `submits`는 폼이 보내지려 한 수, `visits`는 화면을 옮긴 요청이다
   */
  async function openHeld(page: Page) {
    let release = () => {};
    const gate = new Promise<void>((resolve) => {
      release = resolve;
    });
    const visits: string[] = [];
    page.on('request', (request) => {
      if (!request.isNavigationRequest()) return;
      const url = new URL(request.url());
      visits.push(`${request.method()} ${url.pathname}${url.search}`);
    });
    await page.addInitScript(() => {
      const state = window as unknown as { __submits: number };
      state.__submits = 0;
      window.addEventListener(
        'submit',
        () => {
          state.__submits += 1;
        },
        true,
      );
    });
    await world(page, { reset: true });
    await page.route('**/assets/*.js', async (route) => {
      await gate;
      await route.continue();
    });
    await page.goto('/member/login', { waitUntil: 'commit' });
    await expect(submit(page)).toBeVisible();
    const submits = () =>
      page.evaluate(() => (window as unknown as { __submits: number }).__submits);
    return { release, visits, submits };
  }

  /** 막혀 있어도 마우스로 그 자리를 누른다(`click()`은 누를 수 있을 때까지 기다린다) */
  async function pressAt(page: Page) {
    const box = await submit(page).boundingBox();
    if (box === null) throw new Error('[로그인] 버튼이 보이지 않습니다');
    await page.mouse.click(box.x + box.width / 2, box.y + box.height / 2);
  }

  test('Enter와 클릭으로 보내지지 않고, 준비되면 입력한 값·초점·커서가 남아 그대로 로그인된다', async ({
    page,
  }) => {
    const problems = watch(page);
    const { release, visits, submits } = await openHeld(page);
    await expect(submit(page)).toBeDisabled();
    await keepLogin(page).check();
    await email(page).fill(EMAIL);
    await password(page).focus();
    // 가운데 한 글자를 빼고 입력한 뒤 그 자리에 커서를 둔다. 준비된 뒤 이어서 입력한다
    await page.keyboard.type(PASSWORD.replace('H', ''));
    for (let index = 0; index < 'orse-Battery-1'.length; index += 1) {
      await page.keyboard.press('ArrowLeft');
    }

    await page.keyboard.press('Enter');
    await pressAt(page);
    await password(page).evaluate((element: HTMLInputElement) => {
      const at = 'Correct-'.length;
      element.focus();
      element.setSelectionRange(at, at);
    });
    expect(await submits()).toBe(0);
    const before = await boxOf(page, 'main form button[type="submit"]');

    release();
    await expect(submit(page)).toBeEnabled();

    await expect(email(page)).toHaveValue(EMAIL);
    await expect(keepLogin(page)).toBeChecked();
    await expect(password(page)).toBeFocused();
    expect(await boxOf(page, 'main form button[type="submit"]')).toEqual(before);
    expect(visits).toEqual(['GET /member/login']);
    expect(new URL(page.url()).search).toBe('');

    await page.keyboard.type('H');
    await expect(password(page)).toHaveValue(PASSWORD);
    const login = page.waitForRequest('**/api/member/auth/login');
    await page.keyboard.press('Enter');
    expect((await login).postDataJSON()).toEqual({
      email: EMAIL,
      password: PASSWORD,
      keepLogin: true,
    });
    await expect(h1(page, '내 정보')).toBeVisible();
    expect(problems.errors).toEqual([]);
  });

  test('입력하는 도중에 준비되어도 글자가 빠지지 않는다', async ({ page }) => {
    const { release } = await openHeld(page);
    await email(page).focus();
    await page.keyboard.type(EMAIL.slice(0, 5));
    release();
    await page.keyboard.type(EMAIL.slice(5));

    await expect(submit(page)).toBeEnabled();
    await expect(email(page)).toHaveValue(EMAIL);
  });

  test('새로 고친 뒤에도 준비되기 전에는 보낼 수 없다', async ({ page }) => {
    const { release } = await openHeld(page);
    release();
    await expect(submit(page)).toBeEnabled();
    await page.unroute('**/assets/*.js');
    await page.route('**/assets/*.js', () => undefined);

    // Firefox는 새로 고칠 때 앞 화면의 버튼 상태를 되살린다
    await page.reload({ waitUntil: 'commit' });
    await expect(submit(page)).toBeVisible();
    await expect(submit(page)).toBeDisabled();
  });

  test('막은 것이 풀려 브라우저가 직접 보내도 주소에는 값이 없다', async ({ page }) => {
    await openHeld(page);
    await email(page).fill(EMAIL);
    await password(page).fill(PASSWORD);
    await submit(page).evaluate((button) => {
      button.removeAttribute('disabled');
    });
    const sent = page.waitForRequest(
      (request) => request.isNavigationRequest() && request.method() === 'POST',
    );
    await password(page).press('Enter');

    expect(new URL((await sent).url()).search).toBe('');
    await expect(page).toHaveURL(/\/member\/login$/);
  });
});

test.describe('JavaScript 없이', () => {
  test.use({ javaScriptEnabled: false });

  test('데이터 페이지: 서버 본문이 그대로 보인다(숨기지 않는다)', async ({ page }) => {
    await page.goto('/example-posts/24');

    await expect(page.locator('[data-kasl-ssr] h1')).toHaveText('봄 행사 안내');
    await expect(page.locator('[data-kasl-ssr] h1')).toBeVisible();
    await expect(page.locator('[data-kasl-ssr] time')).toBeVisible();
    await expect(page.locator('[data-kasl-ssr]')).toContainText('올해 봄 행사는');
    // 행사 날짜와 장소도 이름과 함께 있다
    await expect(page.locator('[data-kasl-ssr]')).toContainText(
      '행사 날짜: 2026. 4. 8. ~ 2026. 4. 9.',
    );
    await expect(page.locator('[data-kasl-ssr]')).toContainText('장소: 대강당과 앞마당');
  });

  test('목록: 글마다 링크가 있다(봇이 따라간다)', async ({ page }) => {
    await page.goto('/example-posts');

    await expect(page.locator('[data-kasl-ssr] a', { hasText: '봄 행사 안내' })).toHaveAttribute(
      'href',
      '/example-posts/24',
    );
  });

  test('고정 페이지: 미리 만든 화면이 보이고 링크로 이동할 수 있다', async ({ page }) => {
    await page.goto('/en/about');

    await expect(page.locator('h1')).toHaveText('About this site');
    await expect(page.locator('html')).toHaveAttribute('lang', 'en');
    await page.locator('nav a', { hasText: 'Events' }).click();
    await expect(page.locator('[data-kasl-ssr] h1')).toHaveText('Events');
  });
});

test.describe('스크립트를 받지 못했을 때', () => {
  test('서버 본문을 기다리지 않고 바로 보인다', async ({ page }) => {
    await page.route('**/assets/*.js', (route) => route.abort());
    await page.goto('/example-posts/24');

    await expect(page.locator('[data-kasl-ssr] h1')).toBeVisible();
    await expect(page.locator('html')).not.toHaveClass(/kasl-wait/);
  });
});

test.describe('HTML 템플릿과 관리자 화면', () => {
  test('HTML 템플릿(index.html, admin.html)은 정적 파일로 내주지 않는다', async ({ page }) => {
    for (const path of ['/index.html', '/admin.html']) {
      const response = await page.request.get(path);
      expect(response.status(), path).toBe(404);
      expect(await response.text(), path).not.toContain('<!--kasl:');
    }
  });

  test('관리자 주소: 빌드한 관리자 번들이 관리자 주소 메타로 뜬다', async ({ page }) => {
    const problems = watch(page);
    await world(page, { reset: true });
    const response = await page.goto('/admin');

    expect(response?.headers()['cache-control']).toBe('no-store');
    await expect(page.locator('meta[name="kasl-admin-base"]')).toHaveAttribute('content', '/admin');
    await expect(
      page.getByRole('heading', { level: 1, name: '대시보드', exact: true }),
    ).toBeVisible();
    await expect(page.getByRole('navigation', { name: '관리자 메뉴' })).toBeVisible();
    expect(problems.errors).toEqual([]);
  });
});

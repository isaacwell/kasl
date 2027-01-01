import { type Locator, type Page, expect, test } from '@playwright/test';
import {
  SITE,
  type Theme,
  expectNoHorizontalScroll,
  expectNoViolations,
  h1,
  liveRegion,
  main,
  mainNav,
  open,
  openForAxe,
  smallTargets,
  tabTo,
  watch,
} from './helpers.ts';
import {
  TEXT_SPACING_CSS,
  clippedTextIn,
  focusWalk,
} from '../../../../../frontend/packages/kasl/e2e/page-checks.ts';

/*
 * 사이트 디자인 층(`src/ui/`): 배치, 건너뛰기 링크, 주 메뉴, 언어 전환, 테마 전환, 404, 고정 페이지.
 */

/**
 * 화면에 그려진 글자와 그 바탕의 대비. 대비 테마에서는 브라우저가 글자 뒤에 Canvas 색의 바탕을 더하고, 이 바탕은 계산된 스타일에
 * 나오지 않는다. 그래서 화면을 찍어 글자 자리의 바탕(가장 많은 색)과 가장 대비가 큰 색을 비교한다.
 */
async function drawnTextContrast(page: Page, target: Locator): Promise<number> {
  const clip = await target.evaluate((element) => {
    const range = document.createRange();
    range.selectNodeContents(element);
    const { x, y, width, height } = range.getBoundingClientRect();
    return { x, y, width, height };
  });
  const image = (await page.screenshot({ clip })).toString('base64');
  // 공개 화면의 CSP가 닿지 않는 빈 페이지에서 그림을 읽는다
  const reader = await page.context().newPage();
  const contrast = await reader.evaluate(async (source) => {
    const picture = new Image();
    picture.src = `data:image/png;base64,${source}`;
    await picture.decode();
    const canvas = document.createElement('canvas');
    canvas.width = picture.width;
    canvas.height = picture.height;
    const context = canvas.getContext('2d');
    if (context === null) throw new Error('canvas');
    context.drawImage(picture, 0, 0);
    const { data } = context.getImageData(0, 0, canvas.width, canvas.height);
    const channel = (value: number) => {
      const c = value / 255;
      return c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4;
    };
    const counts = new Map<number, number>();
    for (let i = 0; i < data.length; i += 4) {
      const [r = 0, g = 0, b = 0] = data.subarray(i, i + 3);
      const luminance = 0.2126 * channel(r) + 0.7152 * channel(g) + 0.0722 * channel(b);
      counts.set(luminance, (counts.get(luminance) ?? 0) + 1);
    }
    const [ground = 0] = [...counts].sort((a, b) => b[1] - a[1])[0] ?? [];
    return Math.max(
      ...[...counts.keys()].map(
        (each) => (Math.max(each, ground) + 0.05) / (Math.min(each, ground) + 0.05),
      ),
    );
  }, image);
  await reader.close();
  return contrast;
}

test.describe('화면 구조', () => {
  test('인쇄: 머리글의 메뉴와 버튼을 빼고, 어둡게 보던 방문자도 밝은 바탕으로 찍는다', async ({
    page,
  }) => {
    await open(page, '/privacy');
    const background = () => page.evaluate(() => getComputedStyle(document.body).backgroundColor);
    const light = await background();
    await page.evaluate(() => {
      document.documentElement.setAttribute('data-theme', 'dark');
    });
    expect(await background()).not.toBe(light);

    await page.emulateMedia({ media: 'print' });
    expect(await background()).toBe(light);
    await expect(mainNav(page)).toBeHidden();
    await expect(page.getByRole('button', { name: /^화면 모드/ })).toBeHidden();
    await expect(page.getByRole('banner').getByText('KASL 데모')).toBeVisible();
    await expect(h1(page)).toBeVisible();
  });

  test('첫 화면: 머리글, 주 메뉴, 본문, 푸터의 순서와 이름', async ({ page }) => {
    await open(page, '/', { popupZone: 'empty' });

    await expect(page.locator('body')).toMatchAriaSnapshot(`
      - link "본문 바로가기"
      - banner:
        - link "KASL 데모"
        - navigation "주 메뉴":
          - list:
            - listitem:
              - link "인사말"
            - listitem:
              - link "연혁"
            - listitem:
              - link "사업 분야"
            - listitem:
              - link "행사 안내"
            - listitem:
              - link "공지사항"
            - listitem:
              - link "보도자료"
            - listitem:
              - link "자료실"
            - listitem:
              - link "동호회 게시판"
            - listitem:
              - link "문의하기"
            - listitem:
              - link "사이트 소개"
        - navigation "언어":
          - list:
            - listitem:
              - link "한국어"
            - listitem:
              - link "English"
        - button "화면 모드"
      - main:
        - heading "홈" [level=1]
        - paragraph
        - paragraph
        - paragraph
        - region "둘러보기":
          - heading "둘러보기" [level=2]
          - list
      - contentinfo:
        - paragraph
        - paragraph
        - paragraph
        - paragraph:
          - link "저작권 보호 안내"
          - link "이용약관"
          - link "온라인 문의하기"
          - link "사이트맵"
          - link "개인정보 처리방침"
    `);
  });

  test('고정 페이지 (소개)', async ({ page }) => {
    await open(page, '/about');

    await expect(main(page)).toMatchAriaSnapshot(`
      - article:
        - heading "사이트 소개" [level=1]
        - paragraph
        - heading "이 사이트는" [level=2]
        - paragraph
        - heading "화면이 만들어지는 방식" [level=2]
        - list
    `);
    await expect(page).toHaveTitle(`사이트 소개 - ${SITE}`);
  });
});

test.describe('건너뛰기 링크 (KWCAG 6.4.1)', () => {
  test('맨 앞에 있고, 누르면 초점이 본문으로 간다', async ({ page }) => {
    await open(page, '/about');

    await page.keyboard.press('Tab');
    const skip = page.getByRole('link', { name: '본문 바로가기' });
    await expect(skip).toBeFocused();
    // 평소에는 화면 밖에 있다가 초점을 받으면 보인다
    await expect(skip).toBeInViewport();
    await page.keyboard.press('Enter');

    await expect(main(page)).toBeFocused();
    // 다음 Tab은 머리글이 아니라 본문의 첫 링크로 간다
    await page.keyboard.press('Tab');
    await expect(main(page).getByRole('link').first()).toBeFocused();
  });

  for (const colorScheme of ['light', 'dark'] as const) {
    test(`Windows 대비 테마(${colorScheme})에서도 글자가 바탕과 구분되고 테두리가 있다`, async ({
      page,
    }) => {
      await page.emulateMedia({ forcedColors: 'active', colorScheme });
      await open(page, '/about');
      await page.keyboard.press('Tab');
      const skip = page.getByRole('link', { name: '본문 바로가기' });
      await expect(skip).toBeInViewport({ ratio: 1 });

      expect(await drawnTextContrast(page, skip)).toBeGreaterThanOrEqual(4.5);
      // 바탕이 화면과 같은 색이므로 테두리가 머리글과의 경계를 보인다
      await expect(skip).toHaveCSS('border-top-style', 'solid');
      await expect(skip).toHaveCSS('border-top-width', '2px');
    });
  }
});

test.describe('페이지 이동 (키보드만으로)', () => {
  test('주 메뉴로 이동하면 제목이 바뀌고 초점이 새 페이지의 제목으로 간다', async ({ page }) => {
    const problems = watch(page);
    await open(page, '/');
    await expect(page).toHaveTitle(`홈 - ${SITE}`);

    await tabTo(page, mainNav(page).getByRole('link', { name: '사이트 소개' }));
    await page.keyboard.press('Enter');

    await expect(h1(page, '사이트 소개')).toBeFocused();
    await expect(page).toHaveTitle(`사이트 소개 - ${SITE}`);
    // 지금 위치는 색이 아니라 aria-current(굵기·밑줄)로 알린다
    await expect(mainNav(page).getByRole('link', { name: '사이트 소개' })).toHaveAttribute(
      'aria-current',
      'page',
    );
    // 화면 안 이동이라 문서를 다시 받지 않는다
    expect(problems.errors).toEqual([]);

    // 좌우 화살표로 메뉴 안을 옮긴다 (APG). 끝에서 오른쪽은 처음으로 돈다
    await tabTo(page, mainNav(page).getByRole('link', { name: '사이트 소개' }), 'Shift+Tab');
    await page.keyboard.press('ArrowRight');
    await expect(mainNav(page).getByRole('link', { name: '인사말' })).toBeFocused();
    await page.keyboard.press('ArrowLeft');
    await expect(mainNav(page).getByRole('link', { name: '사이트 소개' })).toBeFocused();
    await page.keyboard.press('ArrowLeft');
    await expect(mainNav(page).getByRole('link', { name: '문의하기' })).toBeFocused();
    await page.keyboard.press('Home');
    await page.keyboard.press('ArrowRight');
    await page.keyboard.press('ArrowRight');
    await page.keyboard.press('ArrowRight');
    await expect(mainNav(page).getByRole('link', { name: '행사 안내' })).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(h1(page, '행사 안내')).toBeFocused();
    await expect(page).toHaveTitle(`행사 안내 - ${SITE}`);
  });

  test('뒤로 가기: 제목이 돌아오고 초점이 그 페이지의 제목으로 간다', async ({ page }) => {
    await open(page, '/about');
    await tabTo(page, mainNav(page).getByRole('link', { name: '사업 분야' }));
    await page.keyboard.press('Enter');
    await expect(h1(page, '사업 분야')).toBeFocused();

    await page.goBack();

    await expect(h1(page, '사이트 소개')).toBeFocused();
    await expect(page).toHaveTitle(`사이트 소개 - ${SITE}`);
  });
});

test.describe('언어 전환', () => {
  test('같은 주소의 영어판으로 가고 문서의 언어와 제목이 바뀐다', async ({ page }) => {
    await open(page, '/about');
    const switcher = page.getByRole('navigation', { name: '언어' });
    await expect(switcher.getByRole('link', { name: '한국어' })).toHaveAttribute(
      'aria-current',
      'true',
    );
    // 언어 이름은 그 언어의 말로 적고 lang으로 알린다
    await expect(switcher.getByRole('link', { name: 'English' })).toHaveAttribute('lang', 'en');

    await tabTo(page, switcher.getByRole('link', { name: 'English' }));
    await page.keyboard.press('Enter');

    await expect(page).toHaveURL(/\/en\/about$/);
    await expect(h1(page, 'About this site')).toBeFocused();
    await expect(page.locator('html')).toHaveAttribute('lang', 'en');
    await expect(page).toHaveTitle('About this site - KASL Demo');
    await expect(page.getByRole('banner').getByRole('link', { name: 'KASL Demo' })).toBeVisible();
    await expect(page.getByRole('navigation', { name: 'Main menu' })).toBeVisible();
  });

  test('언어를 바꾸면 관리자가 정한 그 언어의 사이트 이름이 머리글·바닥글과 제목에 나온다', async ({
    page,
  }) => {
    // 관리자가 빌드에 든 이름과 다른 영어 이름을 정한 사이트
    await page.route('**/about', async (route) => {
      const response = await route.fetch();
      const html = await response.text();
      const named = html.replace(
        '<meta name="kasl-site-name-en" content="KASL Demo"',
        '<meta name="kasl-site-name-en" content="Sky Association"',
      );
      expect(named).not.toBe(html);
      await route.fulfill({ response, body: named });
    });
    await open(page, '/about');
    await expect(page).toHaveTitle('사이트 소개 - KASL 데모');

    await page
      .getByRole('navigation', { name: '언어' })
      .getByRole('link', { name: 'English' })
      .click();
    await expect(page).toHaveTitle('About this site - Sky Association');
    await expect(
      page.getByRole('banner').getByRole('link', { name: 'Sky Association' }),
    ).toBeVisible();
    await expect(
      page.getByRole('contentinfo').getByText('Sky Association', { exact: true }),
    ).toBeVisible();
  });

  test('영어판을 주소로 바로 열면 서버가 그 언어로 낸 HTML 위에 이어 붙는다', async ({ page }) => {
    const problems = watch(page);
    await open(page, '/en');

    await expect(page.locator('html')).toHaveAttribute('lang', 'en');
    await expect(h1(page, 'Home')).toBeVisible();
    await expect(page).toHaveTitle('Home - KASL Demo');
    // 영어 화면의 링크는 영어판의 주소다
    await expect(
      page
        .getByRole('navigation', { name: 'Main menu' })
        .getByRole('link', { name: 'About this site' }),
    ).toHaveAttribute('href', '/en/about');
    expect(problems.errors).toEqual([]);
  });

  test('글 상세에서는 그 언어의 첫 화면으로 간다', async ({ page }) => {
    await open(page, '/example-posts/24');

    await expect(
      page.getByRole('navigation', { name: '언어' }).getByRole('link', { name: 'English' }),
    ).toHaveAttribute('href', '/en');
  });
});

test.describe('라우트마다 제공하는 언어', () => {
  test('한국어로만 제공하는 페이지의 영어 주소는 한국어 화면으로 옮기고 영어로 안내한다', async ({
    page,
  }) => {
    const problems = watch(page);
    await open(page, '/en/history');

    await expect(page).toHaveURL(/\/history\?unavailable=en$/);
    await expect(h1(page, '연혁')).toBeVisible();
    await expect(page.locator('html')).toHaveAttribute('lang', 'ko');
    // 이름 있는 영역이라 화면 낭독기로 찾아갈 수 있다
    await expect(page.getByRole('region', { name: '제공 언어 안내' })).toBeVisible();
    const notice = page.locator('[data-site-locale-notice] p');
    await expect(notice).toHaveText('This page is only available in Korean');
    await expect(notice).toHaveAttribute('lang', 'en');
    expect(problems.errors).toEqual([]);
  });

  test('영어 화면의 메뉴에는 한국어로만 제공하는 페이지가 없다', async ({ page }) => {
    await open(page, '/en');

    const menu = page.getByRole('navigation', { name: 'Main menu' });
    await expect(menu.getByRole('link', { name: 'About this site' })).toBeVisible();
    await expect(menu.getByRole('link', { name: 'History' })).toHaveCount(0);
  });

  test('한국어 화면에서 영어로 바꾸면 영어 첫 화면이 아니라 안내와 함께 한국어 화면에 남는다', async ({
    page,
  }) => {
    await open(page, '/history');
    await expect(page.locator('[data-site-locale-notice]')).toHaveCount(0);

    await page
      .getByRole('navigation', { name: '언어' })
      .getByRole('link', { name: 'English' })
      .click();

    await expect(page).toHaveURL(/\/history\?unavailable=en$/);
    await expect(page.locator('[data-site-locale-notice] p')).toHaveText(
      'This page is only available in Korean',
    );
  });
});

test.describe('화면 모드 메뉴', () => {
  const menuButton = (page: Page) =>
    page.getByRole('banner').getByRole('button', { name: '화면 모드' });

  test('색 테마를 고르면 바로 적용되고 다음 방문에도 남는다', async ({ page }) => {
    await open(page, '/about');
    await menuButton(page).click();
    await expect(page.getByRole('menuitemradio', { name: '기기 설정' })).toHaveAttribute(
      'aria-checked',
      'true',
    );

    await page.getByRole('menuitemradio', { name: '어둡게' }).click();

    await expect(page.locator('html')).toHaveAttribute('data-theme', 'dark');
    await expect(liveRegion(page)).toHaveText('화면 모드를 변경했습니다: 어둡게');

    // 다음 방문: <head>의 인라인 스크립트가 화면이 그려지기 전에 적용한다
    await page.reload();
    await expect(page.locator('html')).toHaveAttribute('data-theme', 'dark');
    await menuButton(page).click();
    await expect(page.getByRole('menuitemradio', { name: '어둡게' })).toHaveAttribute(
      'aria-checked',
      'true',
    );

    await page.getByRole('menuitemradio', { name: '기기 설정' }).click();
    await expect(page.locator('html')).not.toHaveAttribute('data-theme');
  });

  test('"선명하게"를 키보드로 켜면 보조 글자가 진해지고 다음 방문에도 남는다. 끄면 기기 설정을 따른다', async ({
    page,
  }) => {
    await open(page, '/example-posts');
    const muted = page.locator('main time').first();
    const before = await muted.evaluate((element) => getComputedStyle(element).color);

    await tabTo(page, menuButton(page));
    await page.keyboard.press('Enter');
    const item = page.getByRole('menuitemcheckbox', { name: '선명하게' });
    await expect(item).toHaveAttribute('aria-checked', 'false');
    await item.focus();
    await page.keyboard.press('Enter');

    await expect(page.locator('html')).toHaveAttribute('data-contrast', 'more');
    await expect(liveRegion(page)).toHaveText('선명하게 보기를 활성화했습니다.');
    await expect
      .poll(() => muted.evaluate((element) => getComputedStyle(element).color))
      .not.toBe(before);

    await page.reload();
    await expect(page.locator('html')).toHaveAttribute('data-contrast', 'more');
    await menuButton(page).click();
    await page.getByRole('menuitemcheckbox', { name: '선명하게' }).click();
    await expect(page.locator('html')).not.toHaveAttribute('data-contrast');
    await expect(liveRegion(page)).toHaveText('선명하게 보기를 비활성화했습니다.');
  });
});

test.describe('없는 주소', () => {
  test('주소로 바로 열면 404 상태 코드이고, 화면에 제목과 첫 화면 링크가 있다', async ({
    page,
  }) => {
    const response = await page.goto('/no-such-page');

    expect(response?.status()).toBe(404);
    await expect(h1(page, '페이지를 찾을 수 없습니다')).toBeVisible();
    await expect(page).toHaveTitle(`페이지를 찾을 수 없습니다 - ${SITE}`);
    await expect(main(page).getByRole('link', { name: '첫 화면으로 가기' })).toHaveAttribute(
      'href',
      '/',
    );
  });

  test('화면 안에서 옮겨 오면 서버에서 한 번만 새로 열고, 서버가 404로 답하면 그 화면을 보인다', async ({
    page,
  }) => {
    await open(page, '/about');
    const statuses: number[] = [];
    page.on('response', (response) => {
      if (new URL(response.url()).pathname === '/no-such-page') statuses.push(response.status());
    });
    // 본문의 옛 링크를 화면 안 이동으로 연 것과 같다
    await page.evaluate(() => {
      window.history.pushState({}, '', '/no-such-page');
      window.dispatchEvent(new PopStateEvent('popstate', { state: {} }));
    });

    await expect(h1(page, '페이지를 찾을 수 없습니다')).toBeVisible();
    await expect(page.locator('html')).toHaveAttribute('data-kasl-ready');
    await page.waitForLoadState('networkidle');
    expect(statuses).toEqual([404]);
  });

  test('영어 주소의 없는 페이지는 영어로 보인다', async ({ page }) => {
    const response = await page.goto('/en/no-such-page');

    expect(response?.status()).toBe(404);
    await expect(h1(page, 'Page not found')).toBeVisible();
    await expect(main(page).getByRole('link', { name: 'Go to the home page' })).toHaveAttribute(
      'href',
      '/en',
    );
  });

  test('끝에 빗금이 붙은 주소는 빗금 없는 주소로 옮겨진다', async ({ page }) => {
    await page.goto('/about/');

    await expect(page).toHaveURL(/\/about$/);
    await expect(h1(page, '사이트 소개')).toBeVisible();
  });
});

test.describe('좁은 화면에서 접는 메뉴', () => {
  const toggle = (page: Page) =>
    page.getByRole('banner').getByRole('button', { name: '메뉴', exact: true });
  const contrast = (page: Page) => page.getByRole('banner').getByRole('button', { name: /화면/ });
  const siteLink = (page: Page) => page.getByRole('banner').getByRole('link').first();

  test('머리글이 한 줄이고, 버튼을 누르면 메뉴·언어·화면 모드가 그 아래에 보인다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 360, height: 740 });
    await open(page, '/about');
    const nameBox = await siteLink(page).boundingBox();
    const buttonBox = await toggle(page).boundingBox();
    if (nameBox === null || buttonBox === null) throw new Error('머리글이 보이지 않습니다.');
    // 이름과 버튼의 가운데 높이가 같고, 머리글이 그 한 줄뿐이다
    expect(
      Math.abs(nameBox.y + nameBox.height / 2 - (buttonBox.y + buttonBox.height / 2)),
    ).toBeLessThan(2);
    expect((await page.getByRole('banner').boundingBox())?.height).toBeLessThan(90);
    await expect(mainNav(page)).toBeHidden();
    await expect(contrast(page)).toBeHidden();

    await tabTo(page, toggle(page));
    await page.keyboard.press('Enter');
    await expect(toggle(page)).toHaveAttribute('aria-expanded', 'true');
    await expect(mainNav(page)).toBeVisible();
    await expect(page.getByRole('banner').getByRole('link', { name: 'English' })).toBeVisible();
    await expect(contrast(page)).toBeVisible();
    await expectNoHorizontalScroll(page);
    await expectNoViolations(page);

    // Esc로 접으면 버튼으로 돌아간다
    await page.keyboard.press('Tab');
    await page.keyboard.press('Escape');
    await expect(mainNav(page)).toBeHidden();
    await expect(toggle(page)).toBeFocused();
  });

  test('다른 페이지로 옮기면 접히고, 지금 페이지의 링크를 누르면 초점이 버튼으로 간다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 360, height: 740 });
    await open(page, '/about');
    await toggle(page).click();
    await mainNav(page).getByRole('link', { name: '행사 안내', exact: true }).click();
    await expect(h1(page, '행사 안내')).toBeFocused();
    await expect(mainNav(page)).toBeHidden();

    await toggle(page).click();
    await mainNav(page).getByRole('link', { name: '행사 안내', exact: true }).click();
    await expect(mainNav(page)).toBeHidden();
    await expect(toggle(page)).toBeFocused();
  });

  test('넓은 화면에는 버튼이 없고 메뉴와 화면 모드가 그대로 보인다', async ({ page }) => {
    await page.setViewportSize({ width: 1280, height: 800 });
    await open(page, '/about');
    await expect(toggle(page)).toBeHidden();
    await expect(mainNav(page)).toBeVisible();
    await expect(contrast(page)).toBeVisible();
  });

  test('스크립트 파일을 받지 못해도 버튼을 누르면 메뉴가 펼쳐지고 링크로 갈 수 있다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 360, height: 740 });
    await open(page, '/about');
    await page.route(/\.js(\?|$)/, (route) => route.abort());
    await page.reload();
    await expect(page.locator('html')).not.toHaveAttribute('data-kasl-ready');
    await expect(mainNav(page)).toBeHidden();
    await toggle(page).focus();
    await page.keyboard.press('Enter');
    await expect(mainNav(page)).toBeVisible();
    await expect(toggle(page)).toHaveAttribute('aria-expanded', 'true');
    await tabTo(page, mainNav(page).getByRole('link', { name: '행사 안내', exact: true }));
    await page.keyboard.press('Enter');
    await expect(page).toHaveURL(/\/example-posts$/);
  });
});

test.describe('좁은 화면과 누르는 크기', () => {
  for (const path of ['/', '/about', '/example-posts', '/contact', '/site-map']) {
    test(`${path}: 320px에서 가로 스크롤이 없다`, async ({ page }) => {
      await page.setViewportSize({ width: 320, height: 640 });
      await open(page, path);

      await expectNoHorizontalScroll(page);
    });
  }

  test('누르는 요소는 24×24px 이상이다 (KWCAG 6.1.3)', async ({ page }) => {
    for (const path of [
      '/',
      '/example-posts',
      '/example-posts/1',
      '/example-posts/tags',
      '/example-ordered',
      '/boards/notice/4',
      '/contact',
      '/privacy',
      '/privacy-request',
      '/terms',
      '/site-map',
    ]) {
      await open(page, path);
      await expect(page.locator('main h1')).toBeVisible();
      expect(await smallTargets(page), path).toEqual([]);
    }
  });
});

test.describe('접근성 검사 (axe)', () => {
  for (const theme of ['light', 'dark'] satisfies Theme[]) {
    test(`첫 화면 (${theme})`, async ({ page }) => {
      await openForAxe(page, '/', theme, {}, '[data-site-popup-slot] h2');
      await expectNoViolations(page);
    });

    test(`고정 페이지 (${theme})`, async ({ page }) => {
      await openForAxe(page, '/about', theme);
      await expectNoViolations(page);
    });

    test(`사이트맵 (${theme})`, async ({ page }) => {
      await openForAxe(page, '/site-map', theme);
      await expectNoViolations(page);
    });

    test(`없는 주소 (${theme})`, async ({ page }) => {
      await openForAxe(page, '/no-such-page', theme);
      await expectNoViolations(page);
    });

    test(`선명하게 고른 목록 (${theme})`, async ({ page }) => {
      await page.addInitScript(() => {
        window.localStorage.setItem('kasl-contrast', 'more');
      });
      await openForAxe(page, '/example-posts', theme);
      await expect(page.locator('html')).toHaveAttribute('data-contrast', 'more');
      await expectNoViolations(page);
    });
  }
});

/** 글자 간격·초점 가림을 보는 공개 화면: 배치 전체(머리글, 메뉴, 본문, 푸터)와 데모의 주요 화면 */
const SPACING_PAGES = [
  '/',
  '/about',
  '/example-posts',
  '/example-posts/24',
  '/example-ordered',
  '/contact',
  '/site-map',
  '/privacy',
  '/terms',
];

test.describe('글자 간격을 늘려도 잘리거나 넘치는 글이 없다 (WCAG 1.4.12)', () => {
  // 간격 스타일을 넣는다(사용자 스타일시트·북마클릿 흉내). 공개 화면의 CSP는 인라인 스타일을 막으므로 이 검사에서만 건너뛴다
  test.use({ bypassCSP: true });
  for (const width of [1280, 320]) {
    test(`화면 폭 ${String(width)}px`, async ({ page }) => {
      await page.setViewportSize({ width, height: 800 });
      const found: string[] = [];
      for (const path of SPACING_PAGES) {
        await open(page, path);
        await page.addStyleTag({ content: TEXT_SPACING_CSS });
        found.push(...(await clippedTextIn(page, 'body')).map((line) => `${path} ${line}`));
      }
      expect(found).toEqual([]);
    });
  }
});

test.describe('움직임 줄이기', () => {
  test.use({ reducedMotion: 'reduce' });

  test('전환을 정하지 않은 속성은 변경한 값이 바로 적용되고, 정한 전환은 하지 않는다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 1280, height: 720 });
    await open(page, '/privacy');
    const result = await page.evaluate(() => {
      const target = [...document.querySelectorAll('main h2')].at(2);
      const link = document.querySelector('nav a');
      if (target === undefined || link === null) throw new Error('제목이나 메뉴가 없습니다');
      // 전환이 생기면 여백을 변경한 직후의 스크롤이 이전 여백으로 옮긴다(Firefox)
      document.documentElement.style.scrollPaddingBlockStart = '300px';
      target.scrollIntoView();
      const top = Math.round(target.getBoundingClientRect().top);
      return { top, transition: getComputedStyle(link).transitionProperty };
    });
    expect(result).toEqual({ top: 300, transition: 'none' });
  });
});

test.describe('머리글 고정', () => {
  const headerTop = (page: Page) =>
    page.getByRole('banner').evaluate((header) => Math.round(header.getBoundingClientRect().top));
  const scrollDown = (page: Page) =>
    page.evaluate(() => {
      window.scrollTo({ top: 400, behavior: 'instant' });
      return window.scrollY;
    });

  /** 본문에서 초점을 받은 요소가 머리글에 가리는지. 초점이 본문 밖이면 null */
  const placeOfFocus = (page: Page) =>
    page.evaluate(() => {
      const element = document.activeElement;
      const header = document.querySelector('header');
      if (element === null || header === null || element.closest('main') === null) return null;
      const box = element.getBoundingClientRect();
      return {
        name: element.getAttribute('name') ?? element.textContent.slice(0, 30),
        hidden: box.top < header.getBoundingClientRect().bottom - 1,
      };
    });

  test('넓고 높은 창에서는 스크롤해도 위에 남고, 인쇄에서는 고정하지 않는다', async ({ page }) => {
    await page.setViewportSize({ width: 1280, height: 720 });
    await open(page, '/privacy');
    expect(await scrollDown(page)).toBe(400);
    expect(await headerTop(page)).toBe(0);

    await page.emulateMedia({ media: 'print' });
    await expect(page.getByRole('banner')).not.toHaveCSS('position', 'sticky');
  });

  for (const [name, width, height] of [
    ['좁은', 800, 900],
    ['낮은', 1280, 500],
  ] as const) {
    test(`${name} 창에서는 본문과 함께 올라간다`, async ({ page }) => {
      await page.setViewportSize({ width, height });
      await open(page, '/privacy');
      expect(await scrollDown(page)).toBe(400);
      expect(await headerTop(page)).toBe(-400);
    });
  }

  test('본문 안의 #주소로 옮긴 자리가 머리글에 가리지 않는다', async ({ page }) => {
    await page.setViewportSize({ width: 1280, height: 720 });
    await open(page, '/privacy');
    const gap = await page.evaluate(() => {
      const target = [...document.querySelectorAll('main h2')].at(2);
      if (target === undefined) throw new Error('제목이 없습니다');
      target.scrollIntoView();
      const header = document.querySelector('header')?.getBoundingClientRect().bottom ?? 0;
      return target.getBoundingClientRect().top - header;
    });
    expect(gap).toBeGreaterThanOrEqual(0);
  });

  test('Tab과 Shift+Tab으로 지나는 요소가 고정한 머리글에 가리지 않는다 (WCAG 2.4.11)', async ({
    page,
  }) => {
    test.slow();
    await page.setViewportSize({ width: 1280, height: 720 });
    for (const path of ['/example-posts', '/contact', '/privacy']) {
      await open(page, path);
      const walk = await focusWalk(page, 300);
      expect(walk.finished, path).toBe(true);
      expect(walk.problems, path).toEqual([]);
      // 거꾸로 올라오면 초점이 창의 위쪽 끝에 놓인다
      await page.evaluate(() => {
        window.scrollTo({ top: document.body.scrollHeight, behavior: 'instant' });
      });
      await page.getByRole('contentinfo').getByRole('link').last().focus();
      for (;;) {
        await page.keyboard.press('Shift+Tab');
        const place = await placeOfFocus(page);
        if (place === null) {
          const inFooter = await page.evaluate(
            () => document.activeElement?.closest('footer') !== null,
          );
          if (inFooter) continue;
          break;
        }
        // WebKit은 입력 칸으로 옮긴 초점의 자리를 조금 뒤에 맞춘다
        await expect
          .poll(async () => (await placeOfFocus(page))?.hidden, {
            message: `${path}: ${place.name}`,
          })
          .toBe(false);
      }
    }
  });
});

test.describe('Tab으로 지나는 요소마다 초점 표시가 있고 가려지지 않는다 (6.1.2, WCAG 2.4.11)', () => {
  for (const width of [1280, 320]) {
    test(`화면 폭 ${String(width)}px`, async ({ page }) => {
      // 화면 여럿을 Tab 한 번에 한 요소씩 지난다
      test.slow();
      // 창 높이를 낮춰 스크롤이 생기게 한다: 초점을 받은 요소가 창 밖이나 다른 요소 밑에 남지 않는지 본다
      await page.setViewportSize({ width, height: 500 });
      const found: string[] = [];
      for (const path of SPACING_PAGES) {
        await open(page, path);
        const walk = await focusWalk(page, 300);
        expect(
          walk.finished,
          `${path}: Tab ${String(walk.steps)}번 안에 화면 끝까지 가지 못했습니다`,
        ).toBe(true);
        found.push(...walk.problems.map((problem) => `${path} ${problem}`));
      }
      expect(found).toEqual([]);
    });
  }
});

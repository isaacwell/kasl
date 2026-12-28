import { expect, test } from '@playwright/test';
import {
  SITE,
  type Theme,
  expectNoHorizontalScroll,
  expectNoViolations,
  h1,
  main,
  open,
  openForAxe,
  tabTo,
  watch,
  world,
} from './helpers.ts';

/*
 * 개인정보 처리방침의 공개 화면 (`/privacy`, `/privacy/:version`, `/privacy/:version/comparison`)과 아동용 개인정보 안내(`/privacy/children`). 코어가 주소와 화면의 동작을 내놓고 사이트는 모양만 넘긴다.
 * 가짜 서버의 처음 상태: 이전 버전(제1판) 하나와 시행 중인 버전(제2판) 하나.
 */

test.describe('시행 중인 처리방침', () => {
  test('첫 HTML에 서버가 본문과 초기 데이터를 채워, 화면이 API를 다시 부르지 않는다', async ({
    page,
  }) => {
    const reply = await page.request.get('/privacy');
    const html = await reply.text();
    expect(reply.status()).toBe(200);
    // 제목에는 그 버전을 만들 때의 처리자 이름이 붙는다
    expect(html).toContain(`<title>예시문화재단 개인정보 처리방침 - ${SITE}</title>`);
    expect(html).toContain('<div data-kasl-ssr><h1>예시문화재단 개인정보 처리방침</h1>');
    expect(html).toContain('<a href="/privacy/1">이전 제1판 (');

    const problems = watch(page);
    await open(page, '/privacy');
    await expect(h1(page, '예시문화재단 개인정보 처리방침')).toBeVisible();
    await expect(page).toHaveTitle(`예시문화재단 개인정보 처리방침 - ${SITE}`);
    expect(problems.apiCalls.filter((url) => url.includes('privacy-policy'))).toEqual([]);
    expect(problems.errors).toEqual([]);
  });

  test('화면 구조: 제목, 시행일, 목차, 본문, 이전 버전의 목록', async ({ page }) => {
    await open(page, '/privacy');

    await expect(main(page)).toMatchAriaSnapshot(`
      - article:
        - heading "예시문화재단 개인정보 처리방침" [level=1]
        - paragraph:
          - time
        - paragraph:
          - link "이전 버전과 비교 (제1판)":
            - /url: /privacy/2/comparison
        - paragraph:
          - link "개인정보 열람·정정·삭제·처리정지 요구하기"
        - navigation "목차":
          - group:
            - text: 목차
            - list:
              - listitem:
                - link "처리 목적":
                  - /url: "#sec-처리-목적"
              - listitem:
                - link "처리·보유 기간":
                  - /url: "#sec-처리-보유-기간"
              - listitem:
                - link "처리 항목":
                  - /url: "#sec-처리-항목"
              - listitem:
                - link "보호책임자":
                  - /url: "#sec-보호책임자"
        - heading "처리 목적" [level=2]
        - paragraph
        - heading "처리·보유 기간" [level=2]
        - paragraph
        - heading "처리 항목" [level=2]
        - list
        - heading "보호책임자" [level=2]
        - paragraph
        - navigation "이전 개인정보 처리방침":
          - heading "이전 개인정보 처리방침" [level=2]
          - list:
            - listitem:
              - link /이전 제1판/
    `);
    await expect(main(page).getByText(/1년 보관한 뒤 파기합니다/)).toBeVisible();
  });

  test('푸터의 처리방침 링크로 들어오고(키보드), 이전 버전으로 갔다가 시행 중인 버전으로 돌아온다', async ({
    page,
  }) => {
    await open(page, '/about');

    const link = page.getByRole('contentinfo').getByRole('link', { name: '개인정보 처리방침' });
    await tabTo(page, link);
    await page.keyboard.press('Enter');
    await expect(h1(page, '예시문화재단 개인정보 처리방침')).toBeFocused();

    await main(page)
      .getByRole('link', { name: /이전 제1판/ })
      .click();
    await expect(page).toHaveURL(/\/privacy\/1$/);
    await expect(h1(page, '개인정보 처리방침 (제1판)')).toBeFocused();
    await expect(page).toHaveTitle(`개인정보 처리방침 (제1판) - ${SITE}`);
    await expect(main(page).getByText('현재는 적용하지 않는 이전 버전입니다.')).toBeVisible();
    await expect(main(page).getByText(/6개월 보관한 뒤 파기합니다/)).toBeVisible();

    await main(page).getByRole('link', { name: '현재 시행 중인 개인정보 처리방침 보기' }).click();
    await expect(page).toHaveURL(/\/privacy$/);
    await expect(h1(page, '예시문화재단 개인정보 처리방침')).toBeFocused();
  });

  test('자동 목차: 키보드로 목차 링크를 누르면 주소의 조각이 바뀌고 그 제목으로 스크롤해 초점이 간다', async ({
    page,
  }) => {
    await open(page, '/privacy');
    const toc = main(page).getByRole('navigation', { name: '목차' });
    const heading = main(page).getByRole('heading', { level: 2, name: '보호책임자' });

    await tabTo(page, toc.getByRole('link', { name: '보호책임자' }));
    await page.keyboard.press('Enter');

    await expect(page).toHaveURL(/\/privacy#sec-%EB%B3%B4%ED%98%B8%EC%B1%85%EC%9E%84%EC%9E%90$/);
    await expect(heading).toBeFocused();
    await expect(heading).toBeInViewport();
    // 다음 Tab은 그 제목 뒤에서 이어진다: 제목은 Tab 순서에 남지 않는다
    await page.keyboard.press('Tab');
    await expect(heading).not.toHaveAttribute('tabindex');
    await expect(main(page).getByRole('link', { name: /이전 제1판/ })).toBeFocused();
  });

  test('자동 목차: 뒤로 가기로 목차를 누르기 전의 주소로 돌아온다', async ({ page }) => {
    await open(page, '/privacy');
    await main(page).getByRole('link', { name: '처리 항목' }).click();
    await expect(main(page).getByRole('heading', { level: 2, name: '처리 항목' })).toBeFocused();

    await page.goBack();

    await expect(page).toHaveURL(/\/privacy$/);
    await expect(h1(page, '예시문화재단 개인정보 처리방침')).toBeVisible();
  });

  test('자동 목차: 처음부터 조각이 붙은 주소로 열면 그 제목으로 간다', async ({ page }) => {
    await open(page, '/privacy#sec-보호책임자');

    const heading = main(page).getByRole('heading', { level: 2, name: '보호책임자' });
    await expect(heading).toBeFocused();
    await expect(heading).toBeInViewport();
  });

  test('자동 목차: 접기 단추(이름표)로 접고 펼친다. 처음에는 펼쳐져 있다', async ({ page }) => {
    await open(page, '/privacy');
    const toc = main(page).getByRole('navigation', { name: '목차' });
    const link = toc.getByRole('link', { name: '처리 목적' });
    await expect(link).toBeVisible();

    await toc.getByText('목차', { exact: true }).click();
    await expect(link).toBeHidden();
    await toc.getByText('목차', { exact: true }).click();
    await expect(link).toBeVisible();
  });

  test('자동 목차: 인쇄할 때는 목차를 빼고 본문만 찍는다', async ({ page }) => {
    await open(page, '/privacy');
    await page.emulateMedia({ media: 'print' });

    await expect(main(page).getByRole('navigation', { name: '목차' })).toBeHidden();
    await expect(main(page).getByRole('heading', { level: 2, name: '처리 목적' })).toBeVisible();
  });

  test('다음 버전이 예고 중이면 알리고 그 버전을 볼 수 있다', async ({ page }) => {
    await open(page, '/privacy', { policies: 'scheduled' });

    await expect(
      main(page).getByText(/이 처리방침은 곧 변경됩니다\. 중요한 내용이 변경됩니다\./),
    ).toBeVisible();
    await main(page)
      .getByRole('link', { name: /시행 예정인 제3판/ })
      .click();

    await expect(h1(page, '개인정보 처리방침 (제3판, 시행 예정)')).toBeFocused();
    await expect(main(page).getByText(/아직 시행하지 않은 버전입니다/)).toBeVisible();
    await expect(main(page).getByText(/2년 보관한 뒤 파기합니다/)).toBeVisible();
  });

  test('영어 화면: 둘레의 문구는 영어이고 문서는 같다', async ({ page }) => {
    await open(page, '/en/privacy');

    await expect(h1(page, 'Privacy Policy of 예시문화재단')).toBeVisible();
    await expect(page).toHaveTitle('Privacy Policy of 예시문화재단 - KASL Demo');
    await expect(main(page).getByRole('link', { name: /^Previous version 1/ })).toHaveAttribute(
      'href',
      '/en/privacy/1',
    );
    await expect(main(page).getByText(/1년 보관한 뒤 파기합니다/)).toBeVisible();
    // 목차의 이름도 둘레의 문구라 영어이고, 항목은 문서의 제목 그대로다
    await expect(
      main(page)
        .getByRole('navigation', { name: 'Contents' })
        .getByRole('link', { name: '처리 목적' }),
    ).toHaveAttribute('href', '#sec-처리-목적');
  });

  test('시행 중인 처리방침이 없으면 404가 아니라 "준비 중"이고, 없는 버전은 404 상태 코드와 404 화면이다', async ({
    page,
  }) => {
    await open(page, '/', { policies: 'empty' });
    // 푸터와 가입·문의·댓글 양식이 이 주소로 링크하므로 404로 보내지 않는다(아동용 안내와 같은 방식)
    expect((await page.request.get('/privacy')).status()).toBe(200);
    expect((await page.request.get('/privacy/9')).status()).toBe(404);
    expect((await page.request.get('/privacy/abc')).status()).toBe(404);

    await page.goto('/privacy');
    await expect(h1(page, '개인정보 처리방침')).toBeVisible();
    await expect(main(page)).toContainText('개인정보 처리방침을 준비하고 있습니다.');
    await page.goto('/privacy/9');
    await expect(h1(page, '페이지를 찾을 수 없습니다')).toBeVisible();
  });
});

test.describe('이전 버전과의 비교 (/privacy/:version/comparison)', () => {
  test('시행 중인 처리방침의 링크로 들어와 달라진 줄을 보고, 비교한 두 버전으로 갈 수 있다', async ({
    page,
  }) => {
    await open(page, '/privacy');
    const link = main(page).getByRole('link', { name: '이전 버전과 비교 (제1판)' });
    await tabTo(page, link);
    await page.keyboard.press('Enter');

    await expect(page).toHaveURL(/\/privacy\/2\/comparison$/);
    const title = '개인정보 처리방침 제2판과 제1판의 비교';
    await expect(h1(page, title)).toBeFocused();
    await expect(page).toHaveTitle(`${title} - ${SITE}`);
    await expect(main(page).getByText('달라진 곳이 1곳 있습니다.')).toBeVisible();
    const rows = main(page).getByRole('table').getByRole('row');
    await expect(rows).toHaveCount(2);
    await expect(rows.nth(0).getByRole('columnheader')).toHaveText([
      '구분',
      '변경 전 (제1판)',
      '변경 후 (제2판)',
    ]);
    // 바뀐 부분은 색이 아니라 취소선과 밑줄, 그리고 `del`·`ins`로 표시한다
    await expect(rows.nth(1)).toContainText('바뀜');
    const removed = rows.nth(1).getByRole('deletion');
    const inserted = rows.nth(1).getByRole('insertion');
    await expect(removed).toHaveText('6개월');
    await expect(inserted).toHaveText('1년');
    await expect(removed).toHaveCSS('text-decoration-line', 'line-through');
    await expect(inserted).toHaveCSS('text-decoration-line', 'underline');

    await main(page).getByRole('checkbox', { name: '달라지지 않은 부분도 보기' }).check();
    await expect(rows.filter({ hasText: '같음' }).first()).toBeVisible();

    await expect(
      main(page).getByRole('link', { name: '제2판 전체 보기', exact: true }),
    ).toHaveAttribute('href', '/privacy');
    await main(page).getByRole('link', { name: '제1판 전체 보기', exact: true }).click();
    await expect(h1(page, '개인정보 처리방침 (제1판)')).toBeFocused();
    // 첫 버전에는 비교할 앞선 버전이 없다
    await expect(main(page).getByRole('link', { name: /이전 버전과 비교/ })).toHaveCount(0);
  });

  test('첫 HTML에 두 버전의 링크와 초기 데이터가 있어 API를 다시 부르지 않는다', async ({
    page,
  }) => {
    await open(page, '/');
    const reply = await page.request.get('/privacy/2/comparison');
    const html = await reply.text();
    expect(reply.status()).toBe(200);
    expect(html).toContain('<div data-kasl-ssr><h1>개인정보 처리방침 제2판과 제1판의 비교</h1>');
    expect(html).toContain('href="/privacy/1"');

    const problems = watch(page);
    await page.goto('/privacy/2/comparison');
    await expect(main(page).getByRole('table')).toBeVisible();
    expect(problems.apiCalls.filter((url) => url.includes('privacy-policy'))).toEqual([]);
    expect(problems.errors).toEqual([]);
  });

  test('비교 화면의 코드는 그 화면을 열 때 받는다', async ({ page }) => {
    const scripts: string[] = [];
    page.on('request', (request) => scripts.push(request.url()));
    const comparison = () => scripts.filter((url) => /PolicyComparison|policy-diff/.test(url));
    await open(page, '/privacy');
    await expect(h1(page, '예시문화재단 개인정보 처리방침')).toBeVisible();
    expect(comparison()).toEqual([]);

    await main(page).getByRole('link', { name: '이전 버전과 비교 (제1판)' }).click();
    await expect(main(page).getByRole('table')).toBeVisible();
    expect(comparison()).not.toEqual([]);
  });

  test('시행 예정인 버전은 시행 중인 버전과 비교한다', async ({ page }) => {
    await open(page, '/privacy/3', { policies: 'scheduled' });
    await main(page).getByRole('link', { name: '이전 버전과 비교 (제2판)' }).click();

    await expect(h1(page, '개인정보 처리방침 제3판과 제2판의 비교')).toBeFocused();
    await expect(main(page).getByRole('table')).toHaveAccessibleName(/시행 예정/);
    await expect(main(page).getByRole('insertion').first()).toBeVisible();
  });

  test('첫 버전, 없는 버전, 시행하지 않은 초안의 비교는 404 상태 코드와 404 화면이다', async ({
    page,
  }) => {
    await open(page, '/', { policies: 'draft' });
    for (const version of ['1', '3', '9', 'abc']) {
      expect((await page.request.get(`/privacy/${version}/comparison`)).status()).toBe(404);
    }
    await page.goto('/privacy/3/comparison');
    await expect(h1(page, '페이지를 찾을 수 없습니다')).toBeVisible();
  });

  test('영어 화면: 둘레의 문구는 영어이고, 문서의 글에는 한국어 표시가 붙는다', async ({
    page,
  }) => {
    await open(page, '/en/privacy/2/comparison');

    await expect(h1(page, 'Privacy Policy: version 2 compared with version 1')).toBeVisible();
    await expect(main(page).getByRole('row').nth(1)).toContainText('Changed');
    await expect(main(page).locator('td [lang="ko"]').first()).toContainText('6개월');
  });

  test('좁은 화면(320px): 변경 전과 변경 후를 위아래로 쌓고 칸마다 어느 쪽인지 적는다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openForAxe(page, '/privacy/2/comparison', 'light', {}, 'main tbody tr');

    const cells = main(page).locator('tbody tr').first().getByRole('cell');
    await expect(cells).toHaveCount(3);
    await expect(cells.nth(1)).toContainText('변경 전 (제1판)');
    await expect(cells.nth(2)).toContainText('변경 후 (제2판)');
    await expect(cells.nth(1).getByText('변경 전 (제1판)')).toBeVisible();
    await expect(cells.nth(2).getByText('변경 후 (제2판)')).toBeVisible();
    const before = await cells.nth(1).boundingBox();
    const after = await cells.nth(2).boundingBox();
    if (before === null || after === null) throw new Error('비교표의 칸이 보이지 않습니다.');
    expect(after.y).toBeGreaterThanOrEqual(before.y + before.height);
    expect(before.width).toBeGreaterThan(200);
    await expectNoHorizontalScroll(page);
    await expectNoViolations(page);
  });

  for (const theme of ['light', 'dark'] as Theme[]) {
    test(`${theme} 테마: axe 위반 0건`, async ({ page }) => {
      await openForAxe(page, '/privacy/2/comparison', theme, {}, 'main tbody tr');
      await expectNoViolations(page);
    });
  }
});

test.describe('자동 목차: JS 없이', () => {
  test.use({ javaScriptEnabled: false });

  test('첫 HTML의 목차 링크로 그 제목까지 간다(:target)', async ({ page }) => {
    await world(page, { reset: true });
    await page.goto('/privacy');
    const toc = page.getByRole('navigation', { name: '목차' });
    await expect(toc.getByRole('link')).toHaveCount(4);

    await toc.getByRole('link', { name: '보호책임자' }).click();

    await expect(page).toHaveURL(/#sec-/);
    const heading = page.getByRole('heading', { level: 2, name: '보호책임자' });
    await expect(heading).toBeInViewport();
    expect(await heading.evaluate((element) => element.matches(':target'))).toBe(true);
  });
});

test.describe('아동용 개인정보 안내 (/privacy/children)', () => {
  // 가짜 서버의 처음 상태는 만 14세 미만 가입을 켜지 않는다. 상황 패치로 켠 사이트를 본다
  test('켠 사이트: 첫 HTML에 본문과 초기 데이터를 채우고, 처리방침으로 가는 링크를 둔다', async ({
    page,
  }) => {
    await open(page, '/', { childPrivacy: 'current' });
    const reply = await page.request.get('/privacy/children');
    const html = await reply.text();
    expect(reply.status()).toBe(200);
    expect(html).toContain(`<title>아동용 개인정보 안내 - ${SITE}</title>`);
    expect(html).toContain('<div data-kasl-ssr><h1>아동용 개인정보 안내</h1>');

    const problems = watch(page);
    await page.goto('/privacy/children');
    await expect(h1(page, '아동용 개인정보 안내')).toBeVisible();
    await expect(main(page).getByRole('heading', { level: 2 }).first()).toHaveText(
      '내 정보는 무엇에 이용되나요?',
    );
    // 서문 다음의 목차
    await main(page)
      .getByRole('navigation', { name: '목차' })
      .getByRole('link', { name: '도움이 필요하면 어디에 물어보나요?' })
      .click();
    await expect(
      main(page).getByRole('heading', { level: 2, name: '도움이 필요하면 어디에 물어보나요?' }),
    ).toBeFocused();
    await expect(main(page).getByRole('link', { name: '개인정보 처리방침 보기' })).toHaveAttribute(
      'href',
      '/privacy',
    );
    expect(problems.apiCalls.filter((url) => url.includes('child-privacy'))).toEqual([]);
    expect(problems.errors).toEqual([]);
  });

  test('켰지만 시행한 버전이 없으면 준비 중과 처리방침 링크를 보인다', async ({ page }) => {
    await open(page, '/privacy/children', { childPrivacy: 'available' });

    await expect(h1(page, '아동용 개인정보 안내')).toBeVisible();
    await expect(main(page)).toContainText('아동용 개인정보 안내를 준비하고 있습니다.');
    await main(page).getByRole('link', { name: '개인정보 처리방침 보기' }).click();
    await expect(h1(page, '예시문화재단 개인정보 처리방침')).toBeVisible();
  });

  test('켜지 않은 사이트는 404다', async ({ page }) => {
    await open(page, '/');
    const reply = await page.request.get('/privacy/children');
    expect(reply.status()).toBe(404);
  });

  for (const theme of ['light', 'dark'] as Theme[]) {
    test(`${theme} 테마: axe 위반 0건(본문과 준비 중)`, async ({ page }) => {
      await openForAxe(page, '/privacy/children', theme, { childPrivacy: 'current' });
      await expectNoViolations(page);

      await openForAxe(page, '/privacy/children', theme, { childPrivacy: 'available' });
      await expectNoViolations(page);
    });
  }
});

test.describe('axe 접근성 검사 (위반 0건): 처리방침', () => {
  for (const theme of ['light', 'dark'] as Theme[]) {
    test(`${theme} 테마: 준비 중, 시행 중인 버전과 예고`, async ({ page }) => {
      await openForAxe(page, '/privacy', theme, { policies: 'empty' }, '[data-kasl-preparing]');
      await expectNoViolations(page);

      await openForAxe(page, '/privacy', theme, { policies: 'scheduled' });

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 이전 버전`, async ({ page }) => {
      await openForAxe(page, '/privacy/1', theme);

      await expectNoViolations(page);
    });
  }

  test('좁은 화면(320px): 가로 스크롤이 없고 위반이 없다(목차를 펼친 채와 접은 채)', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openForAxe(page, '/privacy', 'light', { policies: 'scheduled' });

    await expectNoHorizontalScroll(page);
    await expectNoViolations(page);

    await page.locator('[data-kasl-toc] summary').click();
    await expectNoHorizontalScroll(page);
    await expectNoViolations(page);
  });

  test('좁은 화면(320px): 열이 많은 표는 칸이 한두 글자 폭으로 줄지 않고 자기 상자 안에서만 가로로 스크롤한다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    const row = (tag: string, cells: string[]) =>
      `<tr>${cells.map((cell) => `<${tag}>${cell}</${tag}>`).join('')}</tr>`;
    await page.route('**/api/public/privacy-policy', async (route) => {
      const reply = await route.fetch();
      const policy = (await reply.json()) as { renderedHtml: string };
      policy.renderedHtml += `<table><caption>처리하는 개인정보</caption>${row('th', ['법적 근거', '처리 목적', '처리 항목', '보유 기간'])}${row('td', ['정보주체의 동의', '문의 응대', '이름, 전자우편 주소', '문의를 받은 날부터 1년'])}</table>`;
      await route.fulfill({ response: reply, json: policy });
    });
    await open(page, '/about');
    await page.getByRole('contentinfo').getByRole('link', { name: '개인정보 처리방침' }).click();

    const box = main(page).getByRole('region', { name: '처리하는 개인정보' });
    await expect(box).toHaveAttribute('tabindex', '0');
    const cells = await box
      .locator('th, td')
      .evaluateAll((all) =>
        all.map(
          (cell) =>
            cell.getBoundingClientRect().width / Number.parseFloat(getComputedStyle(cell).fontSize),
        ),
      );
    expect(Math.min(...cells)).toBeGreaterThanOrEqual(6);
    await expectNoHorizontalScroll(page);
    await expectNoViolations(page);
  });

  test('목차로 옮긴 제목에 초점이 있을 때도 위반이 없다', async ({ page }) => {
    await openForAxe(page, '/privacy#sec-처리-항목', 'light');

    await expect(page.getByRole('heading', { level: 2, name: '처리 항목' })).toBeFocused();
    await expectNoViolations(page);
  });
});

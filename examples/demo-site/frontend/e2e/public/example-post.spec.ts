import { type Page, expect, test } from '@playwright/test';
import {
  SITE,
  type Theme,
  expectNoViolations,
  h1,
  liveRegion,
  main,
  mainNav,
  open,
  openForAxe,
  tabTo,
  watch,
} from './helpers.ts';

/*
 * 견본 게시물(게시물형)의 공개 화면: 목록(쪽 나눔, 검색)과 상세.
 * 처음 상태의 공개 글은 15건이다(임시·예약·숨김·휴지통·다른 언어의 글은 보이지 않는다).
 */

const pagination = (page: Page) => page.getByRole('navigation', { name: '페이지 이동' });
const searchBox = (page: Page) => page.getByRole('searchbox', { name: '제목으로 검색' });

test.describe('화면 구조', () => {
  test('목록', async ({ page }) => {
    await open(page, '/example-posts', { extraPublishedPosts: 30 });

    await expect(main(page)).toMatchAriaSnapshot(`
      - heading "행사 안내" [level=1]
      - search "행사 안내 검색":
        - text: 제목으로 검색
        - searchbox "제목으로 검색"
        - button "검색"
      - paragraph: 모두 45건
      - list
      - navigation "페이지 이동":
        - list:
          - listitem:
            - link "이전 페이지" [disabled]
          - listitem:
            - link "현재 페이지, 1페이지"
          - listitem:
            - link "2페이지"
          - listitem:
            - link "3페이지"
          - listitem:
            - link "다음 페이지"
    `);
  });

  test('상세', async ({ page }) => {
    await open(page, '/example-posts/22');

    await expect(main(page)).toMatchAriaSnapshot(`
      - article:
        - heading "2026년 사업 설명회" [level=1]
        - paragraph:
          - text: 게시일
          - time
        - term: 행사 날짜
        - definition:
          - time: 2026. 3. 5.
        - term: 장소
        - definition: 대강당
        - paragraph
        - region "첨부 파일":
          - heading "첨부 파일" [level=2]
          - list:
            - listitem:
              - link "2026년 사업 계획서.pdf"
            - listitem:
              - link "참가 신청서.hwpx"
      - paragraph:
        - link "행사 안내 목록으로"
    `);
  });
});

test.describe('목록', () => {
  test('공개된 글만, 최근에 게시한 것부터 보인다', async ({ page }) => {
    await open(page, '/example-posts');
    const items = main(page).getByRole('list').first().getByRole('listitem');

    await expect(items).toHaveCount(15);
    await expect(items.first().getByRole('link')).toHaveText('봄 행사 안내');
    // 임시 글, 예약 글, 영어 글은 없다
    await expect(main(page).getByText('가을 체험 행사 초안')).toHaveCount(0);
    await expect(main(page).getByText('여름 공개 강좌')).toHaveCount(0);
    await expect(main(page).getByText('Year-end open house')).toHaveCount(0);
    // 쪽이 하나면 쪽 이동을 그리지 않는다
    await expect(pagination(page)).toHaveCount(0);
  });

  test('글마다 행사 날짜와 장소가 이름과 함께 있다. 여러 날의 행사는 시작일과 종료일을 함께 적는다', async ({
    page,
  }) => {
    await open(page, '/example-posts');
    const items = main(page).getByRole('list').first().getByRole('listitem');

    const twoDays = items.filter({ hasText: '봄 행사 안내' });
    await expect(twoDays.getByRole('term')).toHaveText(['행사 날짜', '장소']);
    await expect(twoDays.getByRole('definition')).toHaveText([
      '2026. 4. 8. ~ 2026. 4. 9.',
      '대강당과 앞마당',
    ]);
    // 하루 행사는 날짜가 하나다
    const oneDay = items.filter({ hasText: '2026년 사업 설명회' });
    await expect(oneDay.getByRole('definition')).toHaveText(['2026. 3. 5.', '대강당']);
  });

  test('쪽 이동(키보드): 주소와 제목이 바뀌고, 목록의 처음으로 옮기고, 결과를 알린다', async ({
    page,
  }) => {
    const problems = watch(page);
    await open(page, '/example-posts', { extraPublishedPosts: 30 });

    const second = pagination(page).getByRole('link', { name: '2페이지', exact: true });
    await tabTo(page, second);
    await page.keyboard.press('Enter');

    await expect(page).toHaveURL(/\/example-posts\?page=2$/);
    // 쪽마다 제목이 다르다 (KWCAG 6.4.2)
    await expect(page).toHaveTitle(`행사 안내 2페이지 - ${SITE}`);
    await expect(
      pagination(page).getByRole('link', { name: '현재 페이지, 2페이지' }),
    ).toHaveAttribute('aria-current', 'page');
    // 쪽 번호는 목록의 끝에 있다: 새 쪽을 처음부터 보도록 스크롤과 초점을 목록의 처음으로 옮긴다
    const total = main(page).getByText('모두 45건');
    await expect(total).toBeFocused();
    await expect(total).toBeInViewport({ ratio: 1 });
    await expect(liveRegion(page)).toHaveText('행사 안내 45건 가운데 2페이지입니다.');
    await expect(main(page).getByRole('link', { name: '지난 행사 6', exact: true })).toBeVisible();
    // 2쪽은 API를 한 번 부른다(주소에 size를 적지 않는다)
    expect(problems.apiCalls).toEqual(['/api/public/example-posts?page=2']);

    // 뒤로 가면 1쪽이고 제목도 돌아온다
    await page.goBack();
    await expect(page).toHaveTitle(`행사 안내 - ${SITE}`);
    await expect(
      pagination(page).getByRole('link', { name: '현재 페이지, 1페이지' }),
    ).toBeVisible();
  });

  test('끝 쪽의 "다음 페이지"는 사라지지 않고 쓸 수 없는 상태로 남는다', async ({ page }) => {
    await open(page, '/example-posts?page=3', { extraPublishedPosts: 30 });

    await expect(pagination(page).getByRole('link', { name: '다음 페이지' })).toHaveAttribute(
      'aria-disabled',
      'true',
    );
    await expect(page).toHaveTitle(`행사 안내 3페이지 - ${SITE}`);
  });

  test('검색(키보드): 주소에 검색어가 남고 결과 수를 알린다', async ({ page }) => {
    await open(page, '/example-posts');

    await tabTo(page, searchBox(page));
    await page.keyboard.type('강좌');
    await page.keyboard.press('Enter');

    await expect(page).toHaveURL(/\/example-posts\?q=/);
    await expect(main(page).getByText('"강좌" 검색 결과 1건')).toBeVisible();
    await expect(liveRegion(page)).toHaveText('"강좌" 검색 결과 1건 가운데 1페이지입니다.');
    // 검색어마다 제목이 다르다
    await expect(page).toHaveTitle(`'강좌' 검색 결과 - 행사 안내 - ${SITE}`);
    await expect(main(page).getByRole('link', { name: '봄 공개 강좌 2' })).toBeVisible();
    // 초점은 검색 칸에 그대로다
    await expect(searchBox(page)).toBeFocused();

    // 맞는 글이 없을 때
    await searchBox(page).fill('없는낱말');
    await page.keyboard.press('Enter');
    await expect(
      main(page).getByText('검색 결과가 없습니다. 다른 검색어로 검색해 보세요.'),
    ).toBeVisible();

    // 검색어를 지우고 찾으면 전체 목록이다
    await searchBox(page).fill('');
    await page.keyboard.press('Enter');
    await expect(page).toHaveURL(/\/example-posts$/);
    await expect(main(page).getByText('모두 15건')).toBeVisible();
  });

  test('두 번 검색하고 [뒤로]를 누르면 검색 칸도 앞서 검색한 말로 돌아온다', async ({ page }) => {
    await open(page, '/example-posts');
    await searchBox(page).fill('강좌');
    await page.keyboard.press('Enter');
    await expect(main(page).getByText('"강좌" 검색 결과 1건')).toBeVisible();
    await searchBox(page).fill('없는낱말');
    await page.keyboard.press('Enter');
    await expect(main(page).getByText('검색 결과가 없습니다.', { exact: false })).toBeVisible();

    await page.goBack();
    await expect(main(page).getByText('"강좌" 검색 결과 1건')).toBeVisible();
    await expect(searchBox(page)).toHaveValue('강좌');
    await page.goBack();
    await expect(main(page).getByText('모두 15건')).toBeVisible();
    await expect(searchBox(page)).toHaveValue('');
  });

  test('마지막보다 큰 페이지 번호로 열면 없는 페이지라고 알리고 첫 페이지로 가는 링크를 준다', async ({
    page,
  }) => {
    await open(page, '/example-posts?page=99');
    await expect(main(page).getByText('없는 페이지입니다.')).toBeVisible();
    await main(page).getByRole('link', { name: '첫 페이지로' }).click();
    await expect(page).toHaveURL(/\/example-posts$/);
    await expect(main(page).getByText('모두 15건')).toBeVisible();
    await expect(main(page).getByText('없는 페이지입니다.')).toHaveCount(0);
  });

  test('검색한 주소를 바로 열면 서버가 넣은 결과로 그린다', async ({ page }) => {
    const problems = watch(page);
    const response = await page.request.get('/example-posts?q=%EA%B0%95%EC%A2%8C');
    // 서버의 첫 HTML도 같은 제목이고 색인하지 않는다
    const html = await response.text();
    expect(html).toContain(`<title>&#39;강좌&#39; 검색 결과 - 행사 안내 - ${SITE}</title>`);
    expect(html).toContain('<meta name="robots" content="noindex, follow" />');
    await open(page, '/example-posts?q=%EA%B0%95%EC%A2%8C');
    await expect(page).toHaveTitle(`'강좌' 검색 결과 - 행사 안내 - ${SITE}`);

    await expect(searchBox(page)).toHaveValue('강좌');
    await expect(main(page).getByText('"강좌" 검색 결과 1건')).toBeVisible();
    expect(problems.apiCalls).toEqual([]);
    expect(problems.errors).toEqual([]);
  });
});

test.describe('상세', () => {
  test('목록에서 글로 가면 제목이 글 제목이 되고 초점이 그 제목으로 간다', async ({ page }) => {
    await open(page, '/example-posts');

    await tabTo(page, main(page).getByRole('link', { name: '봄 행사 안내' }));
    await page.keyboard.press('Enter');

    await expect(h1(page, '봄 행사 안내')).toBeFocused();
    await expect(page).toHaveTitle(`봄 행사 안내 - ${SITE}`);
    await expect(page).toHaveURL(/\/example-posts\/24$/);
    // 상세에서도 메뉴의 자리는 견본 게시물이다
    await expect(mainNav(page).getByRole('link', { name: '행사 안내' })).toHaveAttribute(
      'aria-current',
      'page',
    );

    // 본문: 이미지에는 대체 텍스트와 크기가 있고, 표에는 제목이, 새 창 링크에는 알림이 있다
    const image = main(page).getByRole('img', { name: '봄 행사 포스터: 잔디밭에 선 세 사람과 해' });
    await expect(image).toHaveAttribute('width', '1440');
    await expect(image).toHaveAttribute('height', '960');
    await expect(main(page).getByRole('table', { name: /행사 일정/ })).toBeVisible();
    await expect(
      main(page).getByRole('link', { name: '행사 안내 페이지 (새 창)' }),
    ).toHaveAttribute('target', '_blank');

    await tabTo(page, main(page).getByRole('link', { name: '행사 안내 목록으로' }));
    await page.keyboard.press('Enter');
    await expect(h1(page, '행사 안내')).toBeFocused();
  });

  test('공개가 아닌 글의 주소는 404다 (주소로 바로 열 때와 화면 안에서 갈 때 모두)', async ({
    page,
  }) => {
    // 26번은 임시 글이다
    const response = await page.goto('/example-posts/26');
    expect(response?.status()).toBe(404);
    await expect(h1(page, '페이지를 찾을 수 없습니다')).toBeVisible();

    // 화면 안에서 없는 글로 가도 같은 화면이다
    await open(page, '/example-posts');
    await page.evaluate(() => {
      window.history.pushState({}, '', '/example-posts/9999');
      window.dispatchEvent(new PopStateEvent('popstate'));
    });
    await expect(h1(page, '페이지를 찾을 수 없습니다')).toBeVisible();
  });

  test('영어판 목록과 상세', async ({ page }) => {
    await open(page, '/en/example-posts');

    await expect(h1(page, 'Events')).toBeVisible();
    await expect(main(page).getByText('1 post', { exact: true })).toBeVisible();
    await main(page).getByRole('link', { name: 'Year-end open house' }).click();
    await expect(h1(page, 'Year-end open house')).toBeFocused();
    await expect(page).toHaveURL(/\/en\/example-posts\/20$/);
    await expect(main(page).getByRole('term')).toHaveText(['Event dates', 'Venue']);
    await expect(main(page).getByRole('definition')).toHaveText([
      'Dec 30, 2026 to Dec 31, 2026',
      'Main hall',
    ]);
    // 한국어 글은 영어 주소로 열리지 않는다
    const response = await page.goto('/en/example-posts/24');
    expect(response?.status()).toBe(404);
  });
});

test.describe('방문자의 시간대', () => {
  // 시각이 없는 날짜를 방문자의 시간대로 바꾸면 하루가 밀린다
  test.use({ timezoneId: 'America/Los_Angeles' });

  test('한국보다 늦은 시간대에서도 행사 날짜가 그대로다', async ({ page }) => {
    await open(page, '/example-posts/24');
    await expect(main(page).getByRole('definition').first()).toHaveText(
      '2026. 4. 8. ~ 2026. 4. 9.',
    );
  });
});

test.describe('접근성 검사 (axe)', () => {
  for (const theme of ['light', 'dark'] satisfies Theme[]) {
    test(`목록 (${theme})`, async ({ page }) => {
      await openForAxe(page, '/example-posts', theme, { extraPublishedPosts: 30 });
      await expectNoViolations(page);
    });

    test(`상세: 본문에 이미지, 표, 동영상, 글자 색 (${theme})`, async ({ page }) => {
      await openForAxe(page, '/example-posts/24', theme, {}, 'main [data-kasl-body] table');
      await expectNoViolations(page);
    });

    test(`상세: 첨부 파일 (${theme})`, async ({ page }) => {
      await openForAxe(page, '/example-posts/22', theme);
      await expectNoViolations(page);
    });
  }
});

test.describe('태그', () => {
  test('상세의 태그 링크로 태그별 목록에 가고, 태그 목록에서 다른 태그로 간다', async ({
    page,
  }) => {
    await open(page, '/example-posts/tags');
    await expect(h1(page, '행사 안내 태그')).toBeVisible();
    // 태그마다 글 수를 링크 글자에 함께 읽는다
    const tagLink = main(page).getByRole('link', { name: /^행사 \(글 \d+건\)$/ });
    await expect(tagLink).toBeVisible();
    await tagLink.click();
    await expect(h1(page, '태그: 행사')).toBeVisible();
    await expect(page).toHaveTitle(/^태그: 행사/);
    const firstPost = main(page).getByRole('list').first().getByRole('link').first();
    const title = (await firstPost.textContent()) ?? '';
    await firstPost.click();
    await expect(h1(page, title)).toBeVisible();
    // 상세의 태그 목록: 보이는 "태그"가 목록의 이름이다
    await expect(
      main(page).getByRole('list', { name: '태그' }).getByRole('link', { name: '행사' }),
    ).toBeVisible();
  });

  test('공개 글에 붙지 않은 태그의 태그별 목록은 404 화면이다', async ({ page }) => {
    await open(page, '/example-posts/tags/없는태그');
    await expect(h1(page, '페이지를 찾을 수 없습니다')).toBeVisible();
  });

  for (const theme of ['light', 'dark'] satisfies Theme[]) {
    test(`태그 목록과 태그별 목록에 접근성 위반이 없다 (${theme})`, async ({ page }) => {
      await openForAxe(page, '/example-posts/tags', theme);
      await expectNoViolations(page);
      await openForAxe(page, `/example-posts/tags/${encodeURIComponent('행사')}`, theme);
      await expectNoViolations(page);
    });
  }
});

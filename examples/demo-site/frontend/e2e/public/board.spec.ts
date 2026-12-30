import { type Page, expect, test } from '@playwright/test';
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

/*
 * 기본 게시판(선택 모듈 `kasl-board`)의 공개 화면: 목록(`/boards/:slug`: 분류, 검색, 쪽 나눔)과 상세(`/boards/:slug/:id`).
 * 처음 상태의 공지사항에는 공개된 한국어 글이 5건 있다(고정 1건. 임시·예약·영어 글은 보이지 않는다).
 */

const categories = (page: Page) => page.getByRole('navigation', { name: '분류' });
const pagination = (page: Page) => page.getByRole('navigation', { name: '페이지 이동' });
const posts = (page: Page) =>
  main(page)
    .locator('ul')
    .filter({ has: page.locator('time') });

test.describe('목록', () => {
  test('첫 HTML에 서버가 글 목록과 초기 데이터 둘을 채워, 화면이 API를 다시 부르지 않는다', async ({
    page,
  }) => {
    const html = await (await page.request.get('/boards/notice')).text();
    expect(html).toContain(`<title>공지사항 - ${SITE}</title>`);
    expect(html).toContain('<div data-kasl-ssr><h1>공지사항</h1>');
    expect(html).toContain('<a href="/boards/notice/4">이용 수칙 안내</a>');

    const problems = watch(page);
    await open(page, '/boards/notice');
    await expect(h1(page, '공지사항')).toBeVisible();
    await expect(page).toHaveTitle(`공지사항 - ${SITE}`);
    expect(problems.apiCalls.filter((url) => url.includes('board'))).toEqual([]);
    expect(problems.errors).toEqual([]);
  });

  test('화면 구조', async ({ page }) => {
    await open(page, '/boards/notice');

    await expect(main(page)).toMatchAriaSnapshot(`
      - heading "공지사항" [level=1]
      - paragraph: 재단의 새 소식과 안내를 올립니다.
      - navigation "분류":
        - list:
          - listitem:
            - link "전체"
          - listitem:
            - link "안내"
          - listitem:
            - link "행사"
      - search "공지사항 검색":
        - text: 제목과 내용으로 검색
        - searchbox "제목과 내용으로 검색"
        - button "검색"
      - paragraph: 모두 5건
      - list
    `);
    // 주 메뉴의 지금 위치로 보인다
    await expect(mainNav(page).getByRole('link', { name: '공지사항' })).toHaveAttribute(
      'aria-current',
      'page',
    );
  });

  test('고정 글이 맨 위에 "[공지]"와 함께 오고, 그다음은 최근에 게시한 글부터다', async ({
    page,
  }) => {
    await open(page, '/boards/notice');
    const items = posts(page).getByRole('listitem');

    await expect(items).toHaveCount(5);
    await expect(items.first()).toContainText('[공지] 안내 이용 수칙 안내');
    await expect(items.nth(1).getByRole('link')).toHaveText('분류 없는 공지');
    await expect(main(page).getByText('여름 강좌 일정')).toHaveCount(0);
    await expect(main(page).getByText('Opening hours')).toHaveCount(0);
    await expect(pagination(page)).toHaveCount(0);
  });

  test('분류를 고르면(키보드) 주소가 바뀌고 초점은 그대로이며 결과를 알린다', async ({ page }) => {
    await open(page, '/boards/notice');

    await tabTo(page, categories(page).getByRole('link', { name: '행사' }));
    await page.keyboard.press('Enter');

    await expect(page).toHaveURL(/\/boards\/notice\?category=2$/);
    await expect(categories(page).getByRole('link', { name: '행사' })).toHaveAttribute(
      'aria-current',
      'true',
    );
    await expect(categories(page).getByRole('link', { name: '행사' })).toBeFocused();
    await expect(posts(page).getByRole('listitem')).toHaveCount(1);
    await expect(liveRegion(page)).toHaveText('모두 1건 가운데 1페이지입니다.');
    await expect(h1(page, '공지사항')).not.toBeFocused();
  });

  test('검색과 쪽 이동: 주소에 남고, 검색하면 1쪽부터 다시 본다', async ({ page }) => {
    await open(page, '/boards/notice', { extraBoardPosts: 30 });

    await expect(main(page).getByText('모두 35건')).toBeVisible();
    await pagination(page).getByRole('link', { name: '2페이지', exact: true }).click();
    await expect(page).toHaveURL(/\/boards\/notice\?page=2$/);
    await expect(liveRegion(page)).toHaveText('모두 35건 가운데 2페이지입니다.');
    // 새 쪽을 처음부터 보도록 목록의 처음으로 옮긴다
    await expect(main(page).getByText('모두 35건')).toBeFocused();
    await expect(main(page).getByText('모두 35건')).toBeInViewport({ ratio: 1 });
    // 쪽이 다른 목록은 제목도 다르다
    await expect(page).toHaveTitle(`공지사항 2페이지 - ${SITE}`);

    await page.getByRole('searchbox', { name: '제목과 내용으로 검색' }).fill('지난 공지 1');
    await page.getByRole('searchbox', { name: '제목과 내용으로 검색' }).press('Enter');
    await expect(page).toHaveURL(/\/boards\/notice\?q=/);
    await expect(main(page).getByText(/"지난 공지 1" 검색 결과 11건/)).toBeVisible();
  });

  test('두 번 검색하고 [뒤로]를 누르면 검색 칸도 앞서 검색한 말로 돌아온다', async ({ page }) => {
    await open(page, '/boards/notice', { extraBoardPosts: 30 });
    const box = page.getByRole('searchbox', { name: '제목과 내용으로 검색' });
    await box.fill('지난 공지 1');
    await box.press('Enter');
    await expect(main(page).getByText(/"지난 공지 1" 검색 결과/)).toBeVisible();
    await box.fill('지난 공지 2');
    await box.press('Enter');
    await expect(main(page).getByText(/"지난 공지 2" 검색 결과/)).toBeVisible();

    await page.goBack();
    await expect(main(page).getByText(/"지난 공지 1" 검색 결과/)).toBeVisible();
    await expect(box).toHaveValue('지난 공지 1');
  });

  test('마지막보다 큰 페이지 번호로 열면 없는 페이지라고 알리고 첫 페이지로 가는 링크를 준다', async ({
    page,
  }) => {
    await open(page, '/boards/notice?page=99');
    await expect(main(page).getByText('없는 페이지입니다.')).toBeVisible();
    await main(page).getByRole('link', { name: '첫 페이지로' }).click();
    await expect(page).toHaveURL(/\/boards\/notice$/);
    await expect(main(page).getByText('없는 페이지입니다.')).toHaveCount(0);
  });

  test('2쪽: 주소에 자리 값이 있는 목록도 제목에 쪽 번호가 붙고 서버가 낸 제목과 같다', async ({
    page,
  }) => {
    const problems = watch(page);
    await open(page, '/boards/notice?page=2', { extraBoardPosts: 30 });
    const served = /<title>([^<]*)<\/title>/.exec(
      await (await page.request.get('/boards/notice?page=2')).text(),
    )?.[1];

    expect(served).toBe(`공지사항 2페이지 - ${SITE}`);
    await expect(page).toHaveTitle(`공지사항 2페이지 - ${SITE}`);
    expect(problems.apiCalls.filter((url) => url.includes('board'))).toEqual([]);
    expect(problems.errors).toEqual([]);
  });

  test('없는 게시판은 404 상태 코드와 404 화면이다', async ({ page }) => {
    expect((await page.request.get('/boards/nothing')).status()).toBe(404);

    await open(page, '/boards/nothing');
    await expect(h1(page, '페이지를 찾을 수 없습니다')).toBeVisible();
  });
});

test.describe('상세', () => {
  test('목록에서 글로 가면 제목으로 초점이 가고, 목록으로 돌아온다', async ({ page }) => {
    await open(page, '/boards/notice');

    await main(page).getByRole('link', { name: '이용 수칙 안내' }).click();
    await expect(page).toHaveURL(/\/boards\/notice\/4$/);
    await expect(h1(page, '이용 수칙 안내')).toBeFocused();
    await expect(page).toHaveTitle(`이용 수칙 안내 - ${SITE}`);
    await expect(main(page).getByText('이용 수칙 안내의 본문입니다.')).toBeVisible();

    await main(page).getByRole('link', { name: '공지사항 목록으로' }).click();
    await expect(h1(page, '공지사항')).toBeFocused();
  });

  test('첨부 파일을 이름과 크기로 보인다', async ({ page }) => {
    await open(page, '/boards/library/12');

    const attachments = main(page).getByRole('region', { name: '첨부 파일' });
    await expect(attachments.getByRole('link', { name: '참가 신청서.hwpx' })).toBeVisible();
    await expect(attachments).toContainText('KB');
  });

  test('다른 게시판의 주소, 공개가 아닌 글, 없는 글은 404다', async ({ page }) => {
    // 4번 글은 공지사항의 글이다
    expect((await page.request.get('/boards/press/4')).status()).toBe(404);
    // 5번은 임시 글, 10번은 숨긴 글이다
    expect((await page.request.get('/boards/notice/5')).status()).toBe(404);
    expect((await page.request.get('/boards/press/10')).status()).toBe(404);
    expect((await page.request.get('/boards/notice/999')).status()).toBe(404);
    expect((await page.request.get('/boards/notice/4')).status()).toBe(200);
  });

  test('영어 화면에는 영어 글만 보이고 링크에 언어 접두어가 붙는다', async ({ page }) => {
    await open(page, '/en/boards/notice');

    await expect(posts(page).getByRole('listitem')).toHaveCount(1);
    await expect(main(page).getByRole('link', { name: 'Opening hours' })).toHaveAttribute(
      'href',
      '/en/boards/notice/8',
    );
    await expect(main(page).getByText('1 in total')).toBeVisible();
  });

  test('영어 화면에는 게시판·분류의 영어 이름이 보이고, 영어 설명·분류 이름이 없으면 한국어 글에 lang="ko"를 붙인다', async ({
    page,
  }) => {
    // 첫 HTML의 제목도 영어 이름이다
    expect(await (await page.request.get('/en/boards/notice')).text()).toContain(
      '<title>Notices - ',
    );
    await open(page, '/en/boards/notice');
    await expect(h1(page, 'Notices')).toBeVisible();
    await expect(h1(page, 'Notices').locator('[lang]')).toHaveCount(0);
    await expect(main(page).getByText('News and announcements from us.')).not.toHaveAttribute(
      'lang',
    );
    const links = page.getByRole('navigation', { name: 'Categories' }).getByRole('link');
    await expect(links).toHaveText(['All', 'Information', 'Events']);

    // 이름만 영어가 있는 게시판: 설명은 한국어로 대체되고 lang="ko"가 붙는다
    await open(page, '/en/boards/library');
    await expect(h1(page, 'Resources')).toBeVisible();
    await expect(main(page).getByText('서식과 자료를 내려받을 수 있습니다.')).toHaveAttribute(
      'lang',
      'ko',
    );
    await expect(
      page.getByRole('navigation', { name: 'Categories' }).getByRole('link', { name: '서식' }),
    ).toHaveAttribute('lang', 'ko');
  });

  test('영어 화면의 첫 HTML과 상세의 "목록으로" 링크는 영어 게시판 이름이고 lang을 붙이지 않는다', async ({
    page,
  }) => {
    for (const [slug, name] of [
      ['notice', 'Notices'],
      ['press', 'Press releases'],
      ['library', 'Resources'],
    ]) {
      expect(await (await page.request.get(`/en/boards/${slug}`)).text()).toContain(
        `<div data-kasl-ssr><h1>${name}</h1>`,
      );
    }

    await open(page, '/en/boards/notice/8');
    await expect(
      main(page).getByRole('link', { name: 'Back to Notices' }).locator('[lang]'),
    ).toHaveCount(0);
  });
});

test.describe('게시판이 여럿일 때', () => {
  test('주 메뉴에서 게시판마다 들어가고, 글과 분류, 검색 결과가 섞이지 않는다', async ({
    page,
  }) => {
    await open(page, '/boards/notice');
    await expect(categories(page).getByRole('link')).toHaveText(['전체', '안내', '행사']);

    await mainNav(page).getByRole('link', { name: '보도자료' }).click();
    await expect(h1(page, '보도자료')).toBeFocused();
    await expect(page).toHaveURL(/\/boards\/press$/);
    await expect(posts(page).getByRole('listitem')).toHaveCount(2);
    await expect(categories(page)).toHaveCount(0);

    await mainNav(page).getByRole('link', { name: '자료실' }).click();
    await expect(h1(page, '자료실')).toBeFocused();
    await expect(posts(page).getByRole('listitem')).toHaveCount(1);
    await expect(categories(page).getByRole('link')).toHaveText(['전체', '서식']);
    // 공지사항에 있는 글의 제목으로 찾아도 이 게시판에서는 나오지 않는다
    await page.getByRole('searchbox', { name: '제목과 내용으로 검색' }).fill('이용 수칙');
    await page.getByRole('searchbox', { name: '제목과 내용으로 검색' }).press('Enter');
    await expect(page).toHaveURL(/\/boards\/library\?q=/);
    await expect(main(page).getByRole('link', { name: '이용 수칙 안내' })).toHaveCount(0);
  });
});

test.describe('axe 접근성 검사 (위반 0건): 게시판', () => {
  for (const theme of ['light', 'dark'] as Theme[]) {
    test(`${theme} 테마: 목록(분류, 쪽 나눔)`, async ({ page }) => {
      await openForAxe(page, '/boards/notice?category=1', theme, { extraBoardPosts: 30 });

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 상세(첨부 파일)`, async ({ page }) => {
      await openForAxe(page, '/boards/library/12', theme);

      await expectNoViolations(page);
    });
  }

  test('좁은 화면(320px): 가로 스크롤이 없고, 누르는 요소가 24px 이상이며, 위반이 없다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openForAxe(page, '/boards/notice', 'light', { extraBoardPosts: 30 });

    await expectNoHorizontalScroll(page);
    expect(await smallTargets(page)).toEqual([]);
    await expectNoViolations(page);
  });
});

test.describe('첫 화면의 최근 공지사항', () => {
  const notices = (page: Page) => main(page).getByRole('region', { name: '공지사항' });

  test('첫 HTML의 초기 데이터로 보여 API를 부르지 않고, 글과 게시판으로 이어진다', async ({
    page,
  }) => {
    const problems = watch(page);
    await open(page, '/');

    await expect(notices(page).getByRole('listitem')).toHaveCount(5);
    await expect(notices(page).getByRole('listitem').first()).toContainText('이용 수칙 안내');
    expect(problems.apiCalls.filter((url) => url.includes('board'))).toEqual([]);
    expect(problems.errors).toEqual([]);

    await expect(notices(page).getByRole('link', { name: '공지사항 모두 보기' })).toHaveAttribute(
      'href',
      '/boards/notice',
    );
    await notices(page).getByRole('link', { name: '이용 수칙 안내' }).click();
    await expect(h1(page, '이용 수칙 안내')).toBeVisible();
  });

  for (const theme of ['light', 'dark'] as const) {
    test(`접근성 검사(axe)에 걸리는 것이 없다 (${theme})`, async ({ page }) => {
      await openForAxe(page, '/', theme);

      await expectNoViolations(page);
    });
  }
});

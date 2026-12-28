import { type Page, expect, test } from '@playwright/test';
import {
  LOCALHOST,
  expectNoViolations,
  h1,
  openForAxe,
  openLoggedIn,
  present,
  tabTo,
  useTheme,
} from './auth-helpers.ts';
import { TEXT_SPACING_CSS, clippedTextIn, focusWalk } from './page-checks.ts';

/*
 * 코어 화면 전체에 대한 WCAG 추가 기준 검사: 글자 간격(1.4.12), 초점 가림(2.4.11), 여러 방법(2.4.5, 전체 메뉴).
 * 부품 목록 한 화면의 같은 검사는 `components.spec.ts`가 한다. 여기서는 그 부품이 배치(머리글·메뉴·본문)와 함께 놓인 화면을 본다.
 */

test.use({ baseURL: LOCALHOST });

const nav = (page: Page) => page.getByRole('navigation', { name: '관리자 메뉴' });
const main = (page: Page) => page.getByRole('main');

/** 검사할 화면. `ready`의 요소가 생기면 다 그려진 것으로 본다 */
interface Screen {
  name: string;
  path: string;
  ready: string;
}

const SCREENS: readonly Screen[] = [
  // 스타일 가이드(대시보드 자리): 관리자 화면의 부품을 모두 펼쳐 놓은 화면
  { name: '스타일 가이드', path: '/', ready: 'main h2' },
  // 콘텐츠 부품: 편집 폼, 공개 상태, 목록 틀, 순서 저장
  { name: '콘텐츠 부품', path: '/content?post=26', ready: '.kasl-editor-content' },
  // 본문 출력본(미리 보기): 표, 이미지 내용 펼침, 동영상 틀
  { name: '미리 보기', path: '/content/preview/26', ready: 'main h1' },
  { name: '전체 메뉴', path: '/all-menus', ready: 'main h2' },
];

test.describe('글자 간격을 늘려도 잘리거나 넘치는 글이 없다 (WCAG 1.4.12)', () => {
  for (const screen of SCREENS) {
    for (const width of [1280, 320]) {
      test(`${screen.name} (화면 폭 ${String(width)}px)`, async ({ page }) => {
        await page.setViewportSize({ width, height: 900 });
        await openLoggedIn(page, screen.path);
        await present(page, screen.ready);
        await page.addStyleTag({ content: TEXT_SPACING_CSS });

        expect(await clippedTextIn(page, 'body', 'data-section')).toEqual([]);
      });
    }
  }
});

test.describe('Tab으로 지나는 요소마다 초점 표시가 있고 가려지지 않는다 (6.1.2, WCAG 2.4.11)', () => {
  for (const screen of SCREENS) {
    for (const width of [1280, 320]) {
      test(`${screen.name} (화면 폭 ${String(width)}px)`, async ({ page }) => {
        // 화면 전체를 Tab 한 번에 한 요소씩 지난다(한 걸음에 브라우저 왕복 셋). 스타일 가이드는 요소가 많다
        test.slow();
        // 창 높이를 낮춰 스크롤이 생기게 한다: 넓은 화면의 메뉴는 창 위쪽에 붙어(sticky) 있어 본문을 덮지 않는지 본다
        await page.setViewportSize({ width, height: 600 });
        await openLoggedIn(page, screen.path);
        await present(page, screen.ready);

        const walk = await focusWalk(page, 600);
        expect(walk.finished, `Tab ${String(walk.steps)}번 안에 화면을 다 지나지 못했습니다`).toBe(
          true,
        );
        expect(walk.steps).toBeGreaterThan(3);
        expect(walk.problems).toEqual([]);
      });
    }
  }
});

test.describe('전체 메뉴 (WCAG 2.4.5 여러 방법)', () => {
  test('머리글의 [전체 메뉴]로 가면 묶음마다 모든 메뉴가 펼쳐 있고, 메뉴에서 접힌 묶음도 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/content');
    // 메뉴는 지금 화면이 든 묶음만 편다. 이 화면은 메뉴 밖이라 묶음이 모두 접혀 있다
    await expect(nav(page).getByRole('button', { name: '콘텐츠' })).toHaveAttribute(
      'aria-expanded',
      'false',
    );
    await expect(nav(page).getByRole('link', { name: '휴지통' })).toBeHidden();

    // 처음부터 Tab으로 간다: 건너뛰기 링크 다음이 머리글이다
    await page.reload();
    await expect(h1(page, '콘텐츠 부품')).toBeVisible();
    await tabTo(page, page.getByRole('banner').getByRole('link', { name: '전체 메뉴' }));
    await page.keyboard.press('Enter');

    await expect(h1(page, '전체 메뉴')).toBeFocused();
    await expect(page).toHaveTitle(/^전체 메뉴 - /);
    const contents = main(page).getByRole('region', { name: '콘텐츠' });
    await expect(contents.getByRole('link', { name: '휴지통' })).toBeVisible();
    // 메뉴에 있는 링크(접힌 묶음의 것 포함)는 모두 여기에도 있다(같은 목록)
    const inMenu = await nav(page).getByRole('link').allTextContents();
    const allInMenu = await nav(page).getByRole('link', { includeHidden: true }).allTextContents();
    expect(allInMenu.length).toBeGreaterThan(inMenu.length);
    for (const name of allInMenu) {
      await expect(main(page).getByRole('link', { name, exact: true }).first()).toBeVisible();
    }

    await contents.getByRole('link', { name: '휴지통' }).click();
    await expect(h1(page, '휴지통')).toBeFocused();
  });

  test('화면 구조: 제목, 대시보드, 묶음마다 이름 있는 구역과 목록', async ({ page }) => {
    await openLoggedIn(page, '/all-menus');

    await expect(main(page)).toMatchAriaSnapshot(`
      - heading "전체 메뉴" [level=1]
      - paragraph
      - paragraph:
        - link "대시보드"
      - region "콘텐츠":
        - heading "콘텐츠" [level=2]
        - list
      - region "소통·접수":
        - heading "소통·접수" [level=2]
        - list
      - region "개인정보":
        - heading "개인정보" [level=2]
        - list
      - region "보안·점검":
        - heading "보안·점검" [level=2]
        - list
      - region "설정":
        - heading "설정" [level=2]
        - list
      - region "사이트 기능":
        - heading "사이트 기능" [level=2]
        - list
    `);
  });

  test('권한으로 거른다: 볼 수 없는 메뉴는 메뉴에도 전체 메뉴에도 없다', async ({ page }) => {
    await openLoggedIn(page, '/all-menus', {
      superAdmin: false,
      permissions: ['popup-zone:VIEW', 'notice:VIEW'],
    });

    await expect(main(page).getByRole('link', { name: '팝업존' })).toBeVisible();
    await expect(main(page).getByRole('link', { name: '공지 관리' })).toBeVisible();
    for (const name of ['계정 관리', '사이트 설정', '옛 주소 연결', '행사 신청 관리']) {
      await expect(main(page).getByRole('link', { name })).toHaveCount(0);
      await expect(nav(page).getByRole('link', { name, includeHidden: true })).toHaveCount(0);
    }
    await expect(main(page).getByRole('region', { name: '보안·점검' })).toHaveCount(0);
  });

  for (const theme of ['light', 'dark'] as const) {
    test(`axe 위반이 없다 (${theme} 테마)`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/all-menus');
      await present(page, 'main h2');
      await expectNoViolations(page);
    });
  }

  test('좁은 화면(320px): 메뉴를 펴지 않아도 머리글의 링크로 가고, 가로 스크롤이 없다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openLoggedIn(page, '/content');
    await expect(nav(page).getByRole('link', { name: '휴지통' })).toBeHidden();
    await page.getByRole('banner').getByRole('link', { name: '전체 메뉴' }).click();
    await expect(h1(page, '전체 메뉴')).toBeVisible();
    await expect(main(page).getByRole('link', { name: '휴지통' })).toBeVisible();
    expect(
      await page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      ),
    ).toBeLessThanOrEqual(0);
  });
});

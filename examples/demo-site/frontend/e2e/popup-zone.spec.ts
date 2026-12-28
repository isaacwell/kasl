import { type Page, expect, test } from '@playwright/test';
import {
  ADMIN,
  expectNoViolations,
  h1,
  liveRegion,
  main,
  notices,
  openForAxe,
  openLoggedIn,
  server,
  tabTo,
  menuLink,
} from './helpers.ts';
import { chooseOption, optionsOf } from './select-helpers.ts';

/**
 * 데모 사이트 관리자 화면의 팝업존 관리 (`/popup-zone`, 코어 화면). 사이트는 언어 목록(`siteConfig.i18n.locales`)만 넘긴다.
 * 만들기 → 순서 바꾸기 → 휴지통으로 → 휴지통에서 복구까지를 키보드로 한다.
 * 공개 화면에 보이는 것은 `e2e/public/popup-zone.spec.ts`가 본다(서버가 다르다).
 */
interface Item {
  id: number;
  title: string;
  locale: string;
  placement: string;
  startsAt: string;
}

const items = (page: Page) => server<Item[]>(page, '/api/admin/popup-zone-items');
const row = (page: Page, title: string) =>
  main(page).getByRole('listitem').filter({ hasText: title });

test.describe('팝업존 관리', () => {
  test('메뉴의 콘텐츠 묶음에서 들어가면 공지가 순서대로 보인다', async ({ page }) => {
    await openLoggedIn(page, '/');

    await (await menuLink(page, '팝업존')).click();

    await expect(h1(page, '팝업존')).toBeFocused();
    await expect(page).toHaveTitle('팝업존 - KASL 데모');
    await expect(main(page).getByRole('list', { name: '팝업존 공지 순서' })).toBeVisible();
    await expect(row(page, '봄 행사 안내').getByText('게시 중')).toBeVisible();
    await expect(row(page, '가을 음악회 예고').getByText('게시 예정')).toBeVisible();
  });

  test('키보드만으로: 새 공지를 만들고(언어는 사이트의 언어 가운데 고른다) 맨 위로 올린다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/popup-zone');
    await tabTo(page, main(page).getByRole('link', { name: '새 공지' }));
    await page.keyboard.press('Enter');
    await expect(h1(page, '새 공지')).toBeFocused();
    // 사이트 설정의 언어(ko, en)만 고를 수 있다
    await expect(optionsOf(page.getByRole('combobox', { name: /^언어/ }))).toHaveCount(2);

    await tabTo(page, page.getByRole('textbox', { name: /^제목/ }));
    await page.keyboard.type('신년 음악회 안내');
    // 제목 바로 다음에 내용 칸이 온다
    await tabTo(page, page.getByRole('textbox', { name: '내용', exact: true }));
    await page.keyboard.type('1월 둘째 주 토요일에 신년 음악회를 엽니다.');
    await chooseOption(page.getByRole('combobox', { name: /^위치/ }), 'TOP');
    await page.getByRole('textbox', { name: /^시작 날짜/ }).fill('2026-01-05');
    await page.getByRole('textbox', { name: /^시작 시각/ }).fill('09:00');
    await tabTo(page, page.getByRole('button', { name: '저장', exact: true }));
    await page.keyboard.press('Enter');

    await expect(h1(page, '팝업존')).toBeFocused();
    await expect(notices(page)).toContainText('"신년 음악회 안내" 공지를 저장했습니다.');
    const saved = (await items(page)).at(-1);
    expect(saved).toMatchObject({
      title: '신년 음악회 안내',
      locale: 'ko',
      placement: 'TOP',
      // 한국 시간 09:00 → UTC 00:00
      startsAt: '2026-01-05T00:00:00.000Z',
    });

    // 새 공지는 맨 끝에 놓인다. 위로 한 칸 올리면 바로 저장된다
    const up = page.getByRole('button', { name: '신년 음악회 안내 위로' });
    await tabTo(page, up);
    await page.keyboard.press('Enter');
    await expect(liveRegion(page)).toHaveText('신년 음악회 안내: 7개 중 6번째로 옮겼습니다.');
    await expect(up).toBeFocused();
    await expect.poll(async () => (await items(page)).at(-2)?.title).toBe('신년 음악회 안내');
  });

  test('키보드만으로: 휴지통으로 옮긴 공지가 휴지통 화면에 보이고, 복구하면 목록으로 돌아온다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/popup-zone');
    const title = '지난 겨울 휴관 안내';

    await tabTo(page, page.getByRole('button', { name: `${title} 휴지통으로` }));
    await page.keyboard.press('Enter');
    const dialog = page
      .getByRole('alertdialog')
      .filter({ has: page.getByRole('heading', { name: '휴지통으로 옮기기', exact: true }) });
    await expect(dialog.getByRole('button', { name: '취소' })).toBeFocused();
    await page.keyboard.press('Tab');
    await page.keyboard.press('Enter');
    await expect(notices(page)).toContainText(`"${title}" 공지를 휴지통으로 옮겼습니다.`);
    await expect(row(page, title)).toHaveCount(0);

    await (await menuLink(page, '휴지통')).click();
    await expect(h1(page, '휴지통')).toBeFocused();
    const trash = page.getByRole('table', { name: /휴지통의 글/ });
    const trashed = trash.getByRole('row').filter({ hasText: title });
    await expect(trashed).toContainText('팝업존 공지');
    await tabTo(page, trash.getByRole('button', { name: `${title} 관리` }));
    await page.keyboard.press('Enter');
    await page.keyboard.press('Enter');
    const restore = page.getByRole('alertdialog', { name: '복구' });
    await expect(restore.getByRole('button', { name: '취소' })).toBeFocused();
    await page.keyboard.press('Tab');
    await page.keyboard.press('Enter');
    await expect(notices(page)).toContainText(`"${title}"를 복구했습니다.`);
    await expect(trashed).toHaveCount(0);

    await (await menuLink(page, '팝업존')).click();
    await expect(h1(page, '팝업존')).toBeFocused();
    // 복구한 공지는 게시 기간이 그대로라 "게시 종료"로 돌아온다
    await expect(row(page, title).getByText('게시 종료')).toBeVisible();
  });

  test('글자가 있는 이미지(포스터)는 이미지 내용을 글로 꼭 받는다 (WCAG 1.4.5)', async ({
    page,
  }) => {
    await openLoggedIn(page, '/popup-zone/1');
    await expect(h1(page, '팝업존 공지 편집')).toBeVisible();
    const hasText = page.getByRole('checkbox', { name: '이미지에 글자나 도표가 있음' });
    await expect(hasText).toBeChecked();
    const poster = page.getByRole('textbox', { name: /^이미지 내용을 글로 입력/ });
    await expect(poster).toHaveValue(/4월 12일/);

    await poster.fill('');
    await tabTo(page, page.getByRole('button', { name: '저장', exact: true }));
    await page.keyboard.press('Enter');

    await expect(poster).toBeFocused();
    await expect(main(page)).toContainText('이미지 내용을 글로 입력해 주세요.');
    // 체크를 풀면 칸이 사라진다. "내용"은 늘 카드의 짧은 글이다
    await hasText.uncheck();
    await expect(poster).toHaveCount(0);
    await expect(page.getByRole('textbox', { name: '내용', exact: true })).toBeVisible();
  });

  test('팝업존의 삭제 권한이 없으면 휴지통에 팝업존 공지가 보이지 않는다', async ({ page }) => {
    await openLoggedIn(page, '/popup-zone');
    await page.getByRole('button', { name: '지난 겨울 휴관 안내 휴지통으로' }).click();
    await page.getByRole('alertdialog').getByRole('button', { name: '휴지통으로 옮기기' }).click();
    await expect(row(page, '지난 겨울 휴관 안내')).toHaveCount(0);
    await page.request.post('/__fake/world', {
      data: { superAdmin: false, permissions: ['popup-zone:VIEW', 'example-post:DELETE'] },
    });

    await page.goto(`${ADMIN}/trash`);

    await expect(h1(page, '휴지통')).toBeVisible();
    await expect(page.getByRole('table', { name: /휴지통의 글/ })).not.toContainText(
      '지난 겨울 휴관 안내',
    );
  });
});

test.describe('axe 접근성 검사 (위반 0건): 팝업존 관리', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 목록`, async ({ page }) => {
      await openForAxe(page, '/popup-zone', 'main li button', theme);

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 새 공지`, async ({ page }) => {
      await openForAxe(page, '/popup-zone/new', 'main form [role="combobox"]', theme);

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 포스터 공지 편집`, async ({ page }) => {
      await openForAxe(
        page,
        '/popup-zone/1',
        'main form [role="checkbox"], main form input[type="checkbox"]',
        theme,
      );

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 휴지통의 팝업존 공지`, async ({ page }) => {
      await openForAxe(page, '/popup-zone', 'main li button', theme);
      // 화면을 거치지 않고 공지 하나를 휴지통으로 옮긴 뒤 휴지통을 주소로 바로 연다
      const status = await page.evaluate(async () => {
        const token = await fetch('/api/public/csrf-token');
        const response = await fetch('/api/admin/popup-zone-items/5', {
          method: 'DELETE',
          headers: { 'X-XSRF-TOKEN': token.headers.get('X-XSRF-TOKEN') ?? '' },
        });
        return response.status;
      });
      expect(status).toBe(204);
      await page.goto(`${ADMIN}/trash?type=popup-zone`);
      await page.waitForFunction(() => document.querySelector('main table tbody tr') !== null);

      await expectNoViolations(page);
    });
  }
});

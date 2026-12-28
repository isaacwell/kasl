import { type Page, expect, test } from '@playwright/test';
import {
  type Theme,
  dialogTitled,
  expectNoViolations,
  h1,
  liveRegion,
  openForAxe,
  openLoggedIn,
  present,
  tabTo,
  useTheme,
} from './auth-helpers.ts';
import { chooseOption } from './select-helpers.ts';

/*
 * 팝업존 관리 화면 (`/popup-zone`): 공지의 목록·순서, 만들기·편집(게시 기간은 한국 시간), 휴지통으로.
 * 가짜 서버의 처음 상태에는 공지가 6건 있다(게시 중 4건, 예정 1건, 종료 1건).
 */

const LIST = '/api/admin/popup-zone-items';

interface Item {
  id: number;
  title: string;
  state: string;
  startsAt: string;
  endsAt: string | null;
  placement: string;
  locale: string;
  href: string | null;
  newWindow: boolean;
}

const items = async (page: Page) => (await (await page.request.get(LIST)).json()) as Item[];
const main = (page: Page) => page.getByRole('main');
const notices = (page: Page) => page.getByRole('region', { name: '알림', exact: true });
const row = (page: Page, title: string) =>
  main(page).getByRole('listitem').filter({ hasText: title });

test.describe('화면 구조', () => {
  test('목록', async ({ page }) => {
    await openLoggedIn(page, '/popup-zone');

    await expect(main(page)).toMatchAriaSnapshot(`
      - heading "팝업존" [level=1]
      - paragraph
      - link "새 공지"
      - search "팝업존 공지 검색 조건":
        - combobox "언어"
        - button "적용"
      - paragraph
      - list "팝업존 공지 순서":
        - listitem:
          - strong: 봄 행사 안내
          - link "봄 행사 안내 편집"
          - button "봄 행사 안내 휴지통으로"
          - button "봄 행사 안내 위로" [disabled]
          - button "봄 행사 안내 아래로"
    `);
    // 메뉴의 콘텐츠 묶음 맨 앞에 있다
    await expect(page.getByRole('navigation', { name: '관리자 메뉴' })).toMatchAriaSnapshot(`
      - list:
        - listitem:
          - link "대시보드"
      - heading "콘텐츠" [level=2]
      - list:
        - listitem:
          - link "팝업존"
    `);
  });

  test('새 공지', async ({ page }) => {
    await openLoggedIn(page, '/popup-zone/new');

    await expect(main(page)).toMatchAriaSnapshot(`
      - heading "새 공지" [level=1]
      - paragraph
      - textbox "제목 (필수)"
      - textbox "내용"
      - group "이미지"
      - radiogroup "카드 링크":
        - radio "링크 없음(누를 수 없는 카드)" [checked]
        - radio "링크 있음"
      - region "게시 위치와 기간":
        - heading "게시 위치와 기간" [level=2]
        - combobox "위치 (필수)"
        - combobox "언어 (필수)"
        - group "게시 기간":
          - textbox "시작 날짜 (필수)"
          - textbox "시작 시각 (필수)"
          - radiogroup "게시 끝":
            - radio "내릴 때까지 게시" [checked]
            - radio "종료 일시 지정"
      - button "저장"
      - link "목록으로"
    `);
  });
});

test.describe('목록', () => {
  test('게시 상태를 글자로 보인다: 게시 중, 게시 예정, 게시 종료', async ({ page }) => {
    await openLoggedIn(page, '/popup-zone');

    await expect(row(page, '봄 행사 안내').getByText('게시 중')).toBeVisible();
    await expect(row(page, '가을 음악회 예고').getByText('게시 예정')).toBeVisible();
    await expect(row(page, '지난 겨울 휴관 안내').getByText('게시 종료')).toBeVisible();
    // 기간은 한국 시간으로 적는다
    await expect(row(page, '여름 강좌 접수 안내')).toContainText(/\d부터 \(내릴 때까지\)/);
    await expect(row(page, 'Opening hours')).toContainText('위치: 본문 안 · 언어: 영어');
  });

  test('언어 필터를 적용하면 그 언어의 공지만 보이고, 그동안은 순서를 바꿀 수 없다고 알린다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/popup-zone');
    await expect(main(page).getByRole('button', { name: '봄 행사 안내 위로' })).toBeVisible();

    await chooseOption(main(page).getByRole('combobox', { name: '언어' }), { label: '영어' });
    await main(page).getByRole('button', { name: '적용' }).click();

    await expect(page).toHaveURL(/\/popup-zone\?locale=en$/);
    await expect(main(page).getByRole('listitem')).toHaveCount(1);
    await expect(row(page, 'Opening hours')).toBeVisible();
    await expect(main(page).getByRole('button', { name: /위로$/ })).toHaveCount(0);
    await expect(main(page)).toContainText(
      '언어 필터를 적용한 목록에서는 순서를 변경할 수 없습니다.',
    );
  });

  test('좁은 화면(320px): 언어 필터가 있어도 페이지 가로 스크롤이 없다', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openLoggedIn(page, '/popup-zone');
    await expect(main(page).getByRole('combobox', { name: '언어' })).toBeVisible();

    expect(
      await page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      ),
    ).toBeLessThanOrEqual(0);
  });

  test('키보드로 순서를 바꾸면 바로 저장한다', async ({ page }) => {
    await openLoggedIn(page, '/popup-zone');

    await tabTo(page, page.getByRole('button', { name: '여름 강좌 접수 안내 위로' }));
    await page.keyboard.press('Enter');

    await expect(liveRegion(page)).toHaveText('여름 강좌 접수 안내: 6개 중 1번째로 옮겼습니다.');
    await expect
      .poll(async () => (await items(page)).map((item) => item.id).slice(0, 2))
      .toEqual([2, 1]);
    // 옮긴 뒤에도 초점이 그 공지의 버튼에 있다
    await expect(page.getByRole('button', { name: '여름 강좌 접수 안내 위로' })).toBeFocused();
  });

  test('휴지통으로: 확인한 뒤 목록에서 빠진다', async ({ page }) => {
    await openLoggedIn(page, '/popup-zone');

    await tabTo(page, page.getByRole('button', { name: '지난 겨울 휴관 안내 휴지통으로' }));
    await page.keyboard.press('Enter');
    const dialog = dialogTitled(page, 'alertdialog', '휴지통으로 옮기기');
    await expect(dialog).toBeVisible();
    await dialog.getByRole('button', { name: '휴지통으로 옮기기' }).press('Enter');

    await expect(notices(page)).toContainText(
      '"지난 겨울 휴관 안내" 공지를 휴지통으로 옮겼습니다.',
    );
    await expect(row(page, '지난 겨울 휴관 안내')).toHaveCount(0);
    expect((await items(page)).some((item) => item.title === '지난 겨울 휴관 안내')).toBe(false);
    // 지운 공지는 휴지통에 "팝업존 공지" 종류로 들어간다
    const trash = (await (await page.request.get('/api/admin/trash?type=popup-zone')).json()) as {
      items: { typeLabel: string; title: string }[];
    };
    expect(trash.items).toMatchObject([{ typeLabel: '팝업존 공지', title: '지난 겨울 휴관 안내' }]);
  });

  test('공지가 없을 때', async ({ page }) => {
    await openLoggedIn(page, '/popup-zone', { popupZone: 'empty' });

    await expect(main(page).getByText('아직 공지가 없습니다.')).toBeVisible();
  });

  test('조회 권한만 있으면 바꾸는 동작이 보이지 않는다', async ({ page }) => {
    await openLoggedIn(page, '/popup-zone', {
      superAdmin: false,
      permissions: ['popup-zone:VIEW'],
    });

    await expect(main(page).getByRole('link', { name: '새 공지' })).toHaveCount(0);
    await expect(main(page).getByRole('button', { name: /휴지통으로$/ })).toHaveCount(0);
    await expect(main(page).getByRole('button', { name: /위로$/ })).toHaveCount(0);
    await expect(main(page).getByRole('link', { name: '봄 행사 안내 편집' })).toBeVisible();
  });
});

test.describe('만들기와 편집', () => {
  test('새 공지를 만든다: 게시 기간은 한국 시간으로 저장된다', async ({ page }) => {
    await openLoggedIn(page, '/popup-zone');
    await tabTo(page, main(page).getByRole('link', { name: '새 공지' }));
    await page.keyboard.press('Enter');
    await expect(h1(page, '새 공지')).toBeFocused();

    await tabTo(page, page.getByRole('textbox', { name: /^제목/ }));
    await page.keyboard.type('겨울 강좌 안내');
    // 제목 바로 다음에 내용 칸이 온다
    await tabTo(page, page.getByRole('textbox', { name: '내용', exact: true }));
    await page.keyboard.type('겨울 강좌 접수를 시작합니다.');
    // 링크와 끝은 "없음"이 기본이다: 정하는 쪽을 고르면 칸이 나온다
    await page.getByRole('radio', { name: '링크 있음' }).check();
    await page.getByRole('textbox', { name: /^링크 주소/ }).fill('https://example.org/winter');
    await tabTo(page, page.getByRole('checkbox', { name: '새 창으로 열기' }));
    await page.keyboard.press('Space');
    await chooseOption(page.getByRole('combobox', { name: /^위치/ }), 'TOP');
    await chooseOption(page.getByRole('combobox', { name: /^언어/ }), 'en');
    await page.getByRole('textbox', { name: /^시작 날짜/ }).fill('2026-01-05');
    await page.getByRole('textbox', { name: /^시작 시각/ }).fill('09:00');
    await page.getByRole('radio', { name: '종료 일시 지정' }).check();
    await expect(page.getByRole('textbox', { name: /^끝나는 시각/ })).toHaveValue('23:59');
    await page.getByRole('textbox', { name: /^끝나는 날짜/ }).fill('2099-12-31');
    await page.getByRole('textbox', { name: /^끝나는 시각/ }).fill('18:30');
    await tabTo(page, page.getByRole('button', { name: '저장', exact: true }));
    await page.keyboard.press('Enter');

    // 목록으로 돌아가 알린다
    await expect(h1(page, '팝업존')).toBeFocused();
    await expect(notices(page)).toContainText('"겨울 강좌 안내" 공지를 저장했습니다.');
    await expect(row(page, '겨울 강좌 안내').getByText('게시 중')).toBeVisible();
    const saved = (await items(page)).find((item) => item.title === '겨울 강좌 안내');
    expect(saved).toMatchObject({
      placement: 'TOP',
      locale: 'en',
      href: 'https://example.org/winter',
      newWindow: true,
      // 한국 시간 09:00 → UTC 00:00, 한국 시간 18:30 → UTC 09:30
      startsAt: '2026-01-05T00:00:00.000Z',
      endsAt: '2099-12-31T09:30:00.000Z',
    });
  });

  test('포스터의 내용은 이미지 칸에서 한 번만 받는다: 비우면 그 칸으로 초점이 가고, 체크를 풀면 짧은 글만 저장한다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/popup-zone/1');
    const hasText = page.getByRole('checkbox', { name: /글자/ });
    await expect(hasText).toHaveCount(1);
    await expect(hasText).toBeChecked();
    const content = page.getByRole('textbox', { name: /^이미지 내용을 글로 입력/ });
    await expect(content).toHaveValue(/4월 12일/);

    await content.fill('');
    await tabTo(page, page.getByRole('button', { name: '저장', exact: true }));
    await page.keyboard.press('Enter');
    await expect(content).toBeFocused();
    await expect(content).toHaveAccessibleDescription(/이미지 내용을 글로 입력해 주세요\./);

    // 체크를 풀어도 적은 글을 말없이 버리지 않는다
    await content.fill('4월 12일 잔디 광장');
    await tabTo(page, hasText, 'Shift+Tab');
    await page.keyboard.press('Space');
    await expect(content).toHaveCount(0);
    await expect(main(page)).toContainText('입력한 이미지 내용은 저장되지 않습니다.');
    await page.keyboard.press('Space');
    await expect(content).toHaveValue('4월 12일 잔디 광장');
    await page.keyboard.press('Space');
    await page.getByRole('button', { name: '저장', exact: true }).click();
    await expect(h1(page, '팝업존')).toBeVisible();
    const saved = (await (await page.request.get(`${LIST}/1`)).json()) as {
      image: { longDescription: string };
    };
    expect(saved.image.longDescription).toBe('');
  });

  test('비우고 저장하면 칸 옆에 고칠 방법이 나오고 첫 오류 칸으로 초점이 간다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/popup-zone/new');
    // 시작은 오늘 0시로 채워 둔다. 지워서 오류를 본다
    await expect(page.getByRole('textbox', { name: /^시작 시각/ })).toHaveValue('00:00');
    await page.getByRole('textbox', { name: /^시작 날짜/ }).fill('');

    await tabTo(page, page.getByRole('button', { name: '저장', exact: true }));
    await page.keyboard.press('Enter');

    const title = page.getByRole('textbox', { name: /^제목/ });
    await expect(title).toBeFocused();
    await expect(title).toHaveAccessibleDescription(/제목을 입력해 주세요\./);
    await expect(page.getByRole('textbox', { name: /^시작 날짜/ })).toHaveAccessibleDescription(
      '게시를 시작할 날짜를 입력해 주세요.',
    );
  });

  test('편집: 저장된 기간이 한국 시간으로 채워지고, 끝을 정하면 예정 공지의 기간이 바뀐다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/popup-zone');
    await main(page).getByRole('link', { name: '시설 점검 안내 편집' }).click();
    await expect(h1(page, '팝업존 공지 편집')).toBeFocused();

    await expect(page.getByRole('textbox', { name: /^제목/ })).toHaveValue('시설 점검 안내');
    await expect(page.getByRole('radio', { name: '내릴 때까지 게시' })).toBeChecked();
    // 언어는 만든 뒤에 바꿀 수 없다
    await expect(main(page).getByText('언어: 한국어')).toBeVisible();

    // 끝을 지난 때로 정하면 종료된 공지가 된다
    await page.getByRole('textbox', { name: /^시작 날짜/ }).fill('2020-01-01');
    await page.getByRole('textbox', { name: /^시작 시각/ }).fill('00:00');
    await page.getByRole('radio', { name: '종료 일시 지정' }).check();
    await page.getByRole('textbox', { name: /^끝나는 날짜/ }).fill('2020-01-31');
    await page.getByRole('textbox', { name: /^끝나는 시각/ }).fill('00:00');
    await page.getByRole('button', { name: '저장', exact: true }).click();

    await expect(h1(page, '팝업존')).toBeFocused();
    await expect(row(page, '시설 점검 안내').getByText('게시 종료')).toBeVisible();
    // 방문자에게는 더 보이지 않는다
    const cards = (await (await page.request.get('/api/public/popup-zone')).json()) as Item[];
    expect(cards.some((card) => card.title === '시설 점검 안내')).toBe(false);
  });

  test('다른 관리자가 먼저 고쳤으면 덮어쓰지 않고 알린다', async ({ page }) => {
    await openLoggedIn(page, '/popup-zone/2');
    await page.getByRole('textbox', { name: /^제목/ }).fill('내가 고친 제목');
    await page.request.post('/__fake/world', { data: { touchPopupItem: 2 } });

    await page.getByRole('button', { name: '저장', exact: true }).click();

    await expect(
      main(page)
        .getByText(/다른 곳에서 먼저 수정했습니다/)
        .first(),
    ).toBeVisible();
    await expect(page.getByRole('textbox', { name: /^제목/ })).toHaveValue('내가 고친 제목');
  });
});

test.describe('접근성 검사 (axe)', () => {
  for (const theme of ['light', 'dark'] satisfies Theme[]) {
    test(`목록 (${theme})`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/popup-zone');
      await present(page, 'main ol li');
      await expectNoViolations(page);
    });

    test(`편집 폼 (${theme})`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/popup-zone/1');
      await present(page, 'main form input[type="date"]');
      await expectNoViolations(page);
    });

    test(`이미지 내용이 비어 오류가 보이는 편집 폼 (${theme})`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/popup-zone/1');
      await present(page, 'main [data-kasl-image-slot-field] textarea');
      await page.locator('main [data-kasl-image-slot-field] textarea').fill('');
      await page.locator('main form button[type="submit"]').click();
      await present(page, 'main [data-kasl-image-slot-field] textarea[aria-invalid="true"]');
      await expectNoViolations(page);
    });

    test(`오류가 보이는 새 공지 폼 (${theme})`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/popup-zone/new');
      await present(page, 'main form button[type="submit"]');
      // 링크를 고르고 주소를 비워 두면 제목과 함께 오류가 둘 보인다
      await page.getByRole('radio', { name: '링크 있음' }).check();
      await page.locator('main form button[type="submit"]').click();
      await page.waitForFunction(
        () => document.querySelectorAll('main form [aria-invalid="true"]').length >= 2,
      );
      await expectNoViolations(page);
    });
  }

  test('좁은 화면(320px) 편집 폼: 한 줄 칸이 세로로 쌓이고 가로 스크롤이 없다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openForAxe(page, '/popup-zone/1');
    await present(page, 'main form input[type="date"]');
    const date = await page.getByLabel(/^시작 날짜/).boundingBox();
    const time = await page.getByLabel(/^시작 시각/).boundingBox();
    expect(date).not.toBeNull();
    expect(time).not.toBeNull();
    if (date === null || time === null) return;
    expect(time.y).toBeGreaterThan(date.y + date.height);
    expect(
      await page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      ),
    ).toBeLessThanOrEqual(0);
    await expectNoViolations(page);
  });

  test('넓은 화면 편집 폼: 시작 날짜와 시각이 한 줄이고 짧은 폭이다', async ({ page }) => {
    await openLoggedIn(page, '/popup-zone/1');
    const date = await page.getByLabel(/^시작 날짜/).boundingBox();
    const time = await page.getByLabel(/^시작 시각/).boundingBox();
    expect(date).not.toBeNull();
    expect(time).not.toBeNull();
    if (date === null || time === null) return;
    expect(Math.abs(time.y - date.y)).toBeLessThan(2);
    expect(time.x).toBeGreaterThan(date.x + date.width);
    // sm: 12rem(192px)을 넘지 않는다
    expect(date.width).toBeLessThanOrEqual(192);
  });
});

import { type Page, expect, test } from '@playwright/test';
import {
  type FakeWorldPatch,
  type Theme,
  expectNoViolations,
  h1,
  liveRegion,
  main,
  nav,
  notices,
  openForAxe,
  openLoggedIn,
  png,
  press,
  server,
  tabTo,
  world,
} from './helpers.ts';

/*
 * 견본 정렬 목록(정렬 목록형)의 관리자 화면: 목록 겸 순서 바꾸기, 만들기·편집(이름, 설명, 이미지 자리).
 */

const ITEMS = '/api/admin/example-ordered-items';

interface Item {
  id: number;
  name: string;
  description: string;
  image: { fileId: string; altState: string; alt: string } | null;
  version: number;
}

const orderList = (page: Page) => page.getByRole('list', { name: '사업 순서' });
const nameField = (page: Page) => page.getByRole('textbox', { name: /^이름/ });
const saveButton = (page: Page) => page.getByRole('button', { name: '저장', exact: true });
const imageField = (page: Page) => page.locator('[data-kasl-image-slot-field]');
const serverNames = async (page: Page) =>
  (await server<Item[]>(page, ITEMS)).map((item) => item.name);

/** 편집 화면을 연다. 이미지 자리 칸이 슬롯 정의를 읽어 그려질 때까지 기다린다 */
async function openEdit(page: Page, id: number | 'new'): Promise<void> {
  await openLoggedIn(page, `/example-ordered-items/${id}`);
  await expect(imageField(page)).toBeVisible();
}

test.describe('화면 구조', () => {
  test('목록', async ({ page }) => {
    await openLoggedIn(page, '/example-ordered-items');
    await expect(orderList(page)).toBeVisible();

    await expect(main(page)).toMatchAriaSnapshot(`
      - heading "사업 분야" [level=1]
      - paragraph
      - link "새 항목"
      - list "사업 순서":
        - listitem:
          - strong: 기업 교육
          - link "기업 교육 편집"
          - button "기업 교육 휴지통으로"
          - button "기업 교육 위로"
          - button "기업 교육 아래로"
      - status
    `);
  });

  test('편집', async ({ page }) => {
    await openEdit(page, 2);

    await expect(main(page)).toMatchAriaSnapshot(`
      - heading "사업 편집" [level=1]
      - paragraph
      - textbox "이름 (필수)"
      - textbox "설명"
      - group "이미지":
        - button "이미지 파일 선택"
      - button "저장"
      - link "목록으로"
    `);
  });
});

test.describe('목록과 순서', () => {
  test('좁은 화면(320px): 이름과 설명이 한 글자씩 접히지 않고 가로 스크롤이 없다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openLoggedIn(page, '/example-ordered-items');
    const texts = orderList(page).locator('span:has(> strong)');
    await expect(texts).toHaveCount(4);
    await page.evaluate(() => document.fonts.ready.then(() => undefined));

    // 편집 링크·버튼과 한 줄에 서느라 글 칸이 눌리면 한 글자씩 접힌다. 자리가 모자라면 링크·버튼이 다음 줄로 간다
    const widths = await texts.evaluateAll((elements) =>
      elements.map((element) => element.getBoundingClientRect().width),
    );
    for (const width of widths) expect(width).toBeGreaterThanOrEqual(128);
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(
      320,
    );
  });

  test('스모크: 항목이 순서대로 보이고 자리가 글자로 보인다', async ({ page }) => {
    await openLoggedIn(page, '/example-ordered-items');
    const rows = orderList(page).getByRole('listitem');

    await expect(page).toHaveTitle('사업 분야 - KASL 데모');
    await expect(rows).toHaveCount(4);
    await expect(rows.nth(0)).toContainText('기업 교육');
    await expect(rows.nth(0)).toContainText('기업 임직원을 위한 맞춤 교육 과정을 운영합니다.');
    await expect(rows.nth(0)).toContainText('1 / 4');
    await expect(rows.nth(3)).toContainText('인쇄물 제작');
  });

  test('키보드만으로: 옮기면 화면의 순서가 바로 바뀌고 서버에 저장된다. 초점은 누른 버튼에 남는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/example-ordered-items');
    const rows = orderList(page).getByRole('listitem');
    const down = orderList(page).getByRole('button', { name: '기업 교육 아래로' });

    await press(page, down);
    await page.keyboard.press('Enter');

    await expect(rows.nth(2)).toContainText('기업 교육');
    await expect(down).toBeFocused();
    await expect(liveRegion(page)).toHaveText(/기업 교육: 4개 중 3번째로 이동했습니다/);
    await expect
      .poll(() => serverNames(page))
      .toEqual(['경영 자문', '행사 대행', '기업 교육', '인쇄물 제작']);
    // 저장이 끝난 뒤에도 화면의 순서와 초점이 그대로다
    await expect(main(page).getByRole('status').last()).toHaveText('');
    await expect(rows.nth(2)).toContainText('기업 교육');
    await expect(down).toBeFocused();
  });

  test('그사이 다른 관리자가 항목을 지웠으면 순서를 저장하지 못했다고 알리고 목록을 다시 불러온다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/example-ordered-items');
    const rows = orderList(page).getByRole('listitem');
    await expect(rows).toHaveCount(4);
    await world(page, { trashOrderedItem: 4 });

    await press(page, orderList(page).getByRole('button', { name: '기업 교육 아래로' }));

    const dialog = page.getByRole('alertdialog', {
      name: '순서를 저장하지 못해 원래 순서로 되돌렸습니다.',
    });
    await expect(dialog).toContainText('목록을 다시 불러왔으니 확인한 뒤 다시 이동해 주세요.');
    await dialog.getByRole('button', { name: '닫기' }).click();
    await expect(dialog).toHaveCount(0);
    await expect(rows).toHaveCount(3);
    await expect(rows.nth(0)).toContainText('기업 교육');
  });

  test('키보드만으로: 휴지통으로 옮기면 목록에서 빠지고 초점을 잃지 않는다. 옮긴 항목은 코어의 휴지통에 있다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/example-ordered-items');

    await press(page, orderList(page).getByRole('button', { name: '경영 자문 휴지통으로' }));
    const dialog = page.getByRole('alertdialog', { name: '휴지통으로 이동' });
    await expect(dialog.getByRole('button', { name: '취소' })).toBeFocused();
    await page.keyboard.press('Tab');
    await page.keyboard.press('Enter');

    await expect(notices(page)).toContainText('"경영 자문" 항목을 휴지통으로 옮겼습니다.');
    await expect(orderList(page).getByRole('listitem')).toHaveCount(3);
    await expect(orderList(page)).toBeFocused();

    await press(page, nav(page).getByRole('link', { name: '휴지통' }), 'Shift+Tab');
    await expect(h1(page, '휴지통')).toBeFocused();
    await expect(
      page.getByRole('table').getByRole('row').filter({ hasText: '경영 자문' }),
    ).toContainText('사업 분야');
  });

  test('항목이 없으면 빈 상태와 [새 항목]을 보인다', async ({ page }) => {
    await openLoggedIn(page, '/example-ordered-items', { content: 'empty' });

    await expect(main(page)).toContainText('아직 항목이 없습니다.');
    await expect(main(page).getByRole('link', { name: '새 항목' })).toHaveCount(2);
    await expect(orderList(page)).toHaveCount(0);
  });

  test('권한: 조회만 할 수 있으면 옮기는 버튼·[새 항목]·[휴지통으로]가 없다', async ({ page }) => {
    await openLoggedIn(page, '/example-ordered-items', {
      superAdmin: false,
      permissions: ['example-ordered:VIEW'],
    });

    await expect(orderList(page).getByRole('listitem')).toHaveCount(4);
    await expect(page.getByRole('button', { name: '기업 교육 아래로' })).toHaveCount(0);
    await expect(page.getByRole('button', { name: '기업 교육 휴지통으로' })).toHaveCount(0);
    await expect(page.getByRole('link', { name: '새 항목' })).toHaveCount(0);
  });
});

test.describe('만들기와 편집', () => {
  test('키보드만으로: 새 항목을 만들면 목록의 맨 끝에 놓이고 알린다', async ({ page }) => {
    await openLoggedIn(page, '/example-ordered-items');

    await press(page, page.getByRole('link', { name: '새 항목' }));
    await expect(h1(page, '새 항목')).toBeFocused();
    await tabTo(page, nameField(page));
    await page.keyboard.type('자료실');
    await page.keyboard.press('Tab');
    await page.keyboard.type('기록과 자료를 모읍니다.');
    await press(page, saveButton(page));

    await expect(h1(page, '사업 분야')).toBeFocused();
    await expect(notices(page)).toContainText('"자료실" 항목을 저장했습니다.');
    const rows = orderList(page).getByRole('listitem');
    await expect(rows).toHaveCount(5);
    await expect(rows.nth(4)).toContainText('자료실');
    await expect(rows.nth(4)).toContainText('기록과 자료를 모읍니다.');
  });

  test('이름이 비면 저장하지 않고 칸 옆에 이유를 보이며 초점을 그 칸으로 옮긴다', async ({
    page,
  }) => {
    await openEdit(page, 'new');

    await press(page, saveButton(page));

    await expect(nameField(page)).toBeFocused();
    await expect(nameField(page)).toHaveAccessibleDescription(/이름을 입력해 주세요\./);
    expect(await serverNames(page)).toHaveLength(4);
  });

  test('이미지 자리: 이미지를 올리고 설명을 정해야 저장되고, 저장한 이미지는 다시 열어도 붙어 있다', async ({
    page,
  }) => {
    await openEdit(page, 2);
    const field = imageField(page);
    await expect(field).toContainText(/권장 크기/);

    await field.locator('input[type="file"]').setInputFiles({
      name: 'office.png',
      mimeType: 'image/png',
      buffer: png(200, 100),
    });
    await expect(field.getByText(/office\.png, 가로 200px, 세로 100px/)).toBeVisible();

    // 설명 상태를 고르지 않으면 저장하지 않는다
    await press(page, saveButton(page));
    await expect(field.getByRole('radiogroup', { name: /이미지 설명/ })).toHaveAttribute(
      'aria-invalid',
      'true',
    );
    expect((await server<Item>(page, `${ITEMS}/2`)).image).toBeNull();

    // 저장하면 바로 공개되는 기능이라 "설명 요청"은 저장할 수 없다: 선택지에 없다
    await expect(
      field.getByRole('radiogroup', { name: /이미지 설명/ }).getByRole('radio'),
    ).toHaveCount(2);
    await expect(field.getByRole('radio', { name: '설명 요청' })).toHaveCount(0);

    // 키보드로 "대체 텍스트 입력"을 고르고 대체 텍스트를 쓴다
    await field.getByRole('radio', { name: '장식용 이미지' }).focus();
    await page.keyboard.press('Space');
    await page.keyboard.press('ArrowUp');
    await expect(field.getByRole('radio', { name: '대체 텍스트 입력' })).toBeChecked();
    await tabTo(page, field.getByRole('textbox', { name: /^대체 텍스트/ }));
    await page.keyboard.type('책상이 줄지어 놓인 사무실');
    await press(page, saveButton(page));

    await expect(h1(page, '사업 분야')).toBeFocused();
    await expect(notices(page)).toContainText('"경영 자문" 항목을 저장했습니다.');
    const saved = await server<Item>(page, `${ITEMS}/2`);
    expect(saved.image).toMatchObject({ altState: 'DESCRIBED', alt: '책상이 줄지어 놓인 사무실' });

    await press(page, orderList(page).getByRole('link', { name: '경영 자문 편집' }));
    await expect(h1(page, '사업 편집')).toBeFocused();
    await expect(imageField(page).getByRole('textbox', { name: /^대체 텍스트/ })).toHaveValue(
      '책상이 줄지어 놓인 사무실',
    );
    await expect(imageField(page).locator('img')).toHaveJSProperty('naturalWidth', 200);
  });

  test('키보드만으로: 이미지가 있는 항목의 이름을 고쳐 저장해도 이미지와 설명이 그대로다', async ({
    page,
  }) => {
    await openEdit(page, 1);
    const before = await server<Item>(page, `${ITEMS}/1`);
    await expect(imageField(page).getByRole('textbox', { name: /^대체 텍스트/ })).toHaveValue(
      '회의실에서 교육을 듣는 직원들',
    );

    await tabTo(page, nameField(page));
    await page.keyboard.press('ArrowRight');
    await page.keyboard.type(' (2026)');
    await press(page, saveButton(page));

    await expect(h1(page, '사업 분야')).toBeFocused();
    const saved = await server<Item>(page, `${ITEMS}/1`);
    expect(saved.name).toBe('기업 교육 (2026)');
    expect(saved.image).toEqual(before.image);
    expect(saved.version).toBe(before.version + 1);
  });

  test('다른 관리자가 먼저 수정했으면(409) 입력을 그대로 두고, [최신 내용 다시 불러오기]를 누른 뒤에 저장된다', async ({
    page,
  }) => {
    await openEdit(page, 2);

    await tabTo(page, nameField(page));
    await page.keyboard.press('ArrowRight');
    await page.keyboard.type(' (내 수정)');
    await world(page, { touchOrderedItem: 2 });
    await press(page, saveButton(page));

    const reload = page.getByRole('button', { name: '최신 내용 다시 불러오기' });
    await expect(main(page)).toContainText('다른 곳에서 먼저 수정했습니다.');
    await expect(nameField(page)).toHaveValue('경영 자문 (내 수정)');
    expect((await server<Item>(page, `${ITEMS}/2`)).name).toBe('경영 자문');

    await press(page, reload, 'Shift+Tab');

    await expect(reload).toHaveCount(0);
    await expect(nameField(page)).toHaveValue('경영 자문');
    await expect(main(page)).toBeFocused();

    await tabTo(page, nameField(page));
    await page.keyboard.press('ArrowRight');
    await page.keyboard.type(' 주말');
    await press(page, saveButton(page));
    await expect(h1(page, '사업 분야')).toBeFocused();
    expect((await server<Item>(page, `${ITEMS}/2`)).name).toBe('경영 자문 주말');
  });

  test('나가기 경고: 저장하지 않은 변경이 있으면 [취소]로 나갈 때 묻는다', async ({ page }) => {
    await openEdit(page, 2);
    await tabTo(page, nameField(page));
    await page.keyboard.type('고치는 중');

    await press(page, page.getByRole('link', { name: '목록으로' }));

    const dialog = page.getByRole('alertdialog', { name: '저장하지 않은 변경이 있습니다' });
    await expect(dialog.getByRole('button', { name: '계속 편집' })).toBeFocused();
    await press(page, dialog.getByRole('button', { name: '저장하지 않고 나가기' }));
    await expect(h1(page, '사업 분야')).toBeFocused();
    expect((await server<Item>(page, `${ITEMS}/2`)).name).toBe('경영 자문');
  });
});

test.describe('접근성 (axe)', () => {
  // 검사할 화면마다 주소로 바로 열고 CSS 선택자로만 기다린다(`helpers.ts`의 `openForAxe`)
  const IMAGE_FIELD = '[data-kasl-image-slot-field]';
  const SCREENS: [name: string, path: string, ready: string, patch?: FakeWorldPatch][] = [
    ['목록', '/example-ordered-items', '[data-reorder-id]'],
    ['빈 목록', '/example-ordered-items', 'main h1', { content: 'empty' }],
    ['만들기', '/example-ordered-items/new', IMAGE_FIELD],
    ['편집: 이미지가 있는 항목', '/example-ordered-items/1', `${IMAGE_FIELD} img`],
  ];
  for (const theme of ['light', 'dark'] satisfies Theme[]) {
    for (const [name, path, ready, patch] of SCREENS) {
      test(`${name} (${theme})`, async ({ page }) => {
        await openForAxe(page, path, ready, theme, patch);
        await expectNoViolations(page);
      });
    }
  }
});

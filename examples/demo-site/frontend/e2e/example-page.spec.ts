import { type Page, expect, test } from '@playwright/test';
import {
  END_OF_DOCUMENT,
  type Theme,
  editorArea,
  expectNoViolations,
  h1,
  main,
  openForAxe,
  openLoggedIn,
  press,
  server,
  tabTo,
  world,
  actionStatus,
} from './helpers.ts';

/*
 * 견본 페이지(단일 페이지형)의 관리자 화면: 언어판을 탭으로 골라 제목과 본문을 고친다. 저장하면 바로 공개된다.
 */

const PAGE = '/api/admin/example-page';

interface PageView {
  locale: string;
  title: string;
  body: { html: string };
  version: number | null;
}

const titleField = (page: Page) => page.getByRole('textbox', { name: /^제목/ });
const saveButton = (page: Page) => page.getByRole('button', { name: '저장', exact: true });
const tab = (page: Page, name: string) => page.getByRole('tab', { name });
const UNSAVED = '영어 페이지는 아직 저장한 적이 없습니다.';

/** 그 언어판을 주소로 연다. 에디터 번들을 불러와 편집 영역이 보일 때까지 기다린다 */
async function openPage(page: Page, locale = 'ko'): Promise<void> {
  await openLoggedIn(page, locale === 'ko' ? '/example-page' : `/example-page?locale=${locale}`);
  await expect(editorArea(page)).toBeVisible();
}

test.describe('화면 구조', () => {
  test('편집', async ({ page }) => {
    await openPage(page);

    await expect(main(page)).toMatchAriaSnapshot(`
      - heading "인사말" [level=1]
      - paragraph
      - tablist "번역본":
        - tab "한국어" [selected]
        - tab "영어"
      - tabpanel "한국어":
        - textbox "제목 (필수)"
        - group "본문 (필수)":
          - group "본문 편집기":
            - toolbar "본문 서식 도구"
            - textbox "본문"
        - button "저장"
        - link "대시보드로"
    `);
  });
});

test.describe('언어판 편집', () => {
  test('스모크: 기본 언어판이 채워져 있고, 저장하면 바로 공개된다는 안내가 있다', async ({
    page,
  }) => {
    await openPage(page);

    await expect(page).toHaveTitle('인사말 - KASL 데모');
    await expect(tab(page, '한국어')).toHaveAttribute('aria-selected', 'true');
    await expect(titleField(page)).toHaveValue('기관 소개');
    await expect(titleField(page)).toHaveAttribute('lang', 'ko');
    await expect(editorArea(page)).toContainText('지역 주민을 위한 강좌와 행사를 엽니다.');
    await expect(main(page)).toContainText('저장하면 바로 방문자에게 공개됩니다.');
    await expect(main(page)).toContainText(/마지막 저장 일시: .*\d/);
  });

  test('키보드만으로: 탭에서 영어판을 고르면 저장한 적이 없다고 알리고, 써서 저장하면 그 언어판이 만들어진다', async ({
    page,
  }) => {
    await openPage(page);

    // 화살표는 초점만 옮긴다. Enter를 눌러야 그 언어판을 불러온다
    await tabTo(page, tab(page, '한국어'));
    await page.keyboard.press('ArrowRight');
    await expect(tab(page, '영어')).toBeFocused();
    await expect(tab(page, '한국어')).toHaveAttribute('aria-selected', 'true');
    await page.keyboard.press('Enter');

    await expect(tab(page, '영어')).toHaveAttribute('aria-selected', 'true');
    await expect(tab(page, '영어')).toBeFocused();
    await expect(page).toHaveURL(/[?&]locale=en$/);
    await expect(main(page)).toContainText(UNSAVED);
    await expect(titleField(page)).toHaveValue('');
    await expect(titleField(page)).toHaveAttribute('lang', 'en');
    expect((await server<PageView>(page, `${PAGE}?locale=en`)).version).toBeNull();

    await expect(editorArea(page)).toBeVisible();
    await tabTo(page, titleField(page));
    await page.keyboard.type('About us');
    await tabTo(page, editorArea(page));
    await page.keyboard.type('We run classes and events.');
    await press(page, saveButton(page));

    await expect(
      actionStatus(page, /에 영어 페이지를 저장했습니다\. 방문자에게 바로 보입니다\.$/),
    ).toBeVisible();
    await expect(main(page)).not.toContainText(UNSAVED);
    await expect(saveButton(page)).toBeFocused();
    const saved = await server<PageView>(page, `${PAGE}?locale=en`);
    expect(saved).toMatchObject({ locale: 'en', title: 'About us', version: 0 });
    expect(saved.body.html).toBe('<p>We run classes and events.</p>');
    // 한국어판은 그대로다
    expect((await server<PageView>(page, `${PAGE}?locale=ko`)).title).toBe('기관 소개');

    // 저장한 언어판을 한 번 더 고쳐 저장한다(서버가 준 새 버전으로 보낸다)
    await tabTo(page, titleField(page), 'Shift+Tab');
    await page.keyboard.press('ArrowRight');
    await page.keyboard.type(' (KASL)');
    await press(page, saveButton(page));
    await expect
      .poll(async () => (await server<PageView>(page, `${PAGE}?locale=en`)).title)
      .toBe('About us (KASL)');
  });

  test('키보드만으로: 저장하지 않은 변경이 있으면 언어판을 바꾸기 전에 묻는다', async ({
    page,
  }) => {
    await openPage(page);
    await tabTo(page, titleField(page));
    await page.keyboard.press('ArrowRight');
    await page.keyboard.type(' (수정)');

    await tabTo(page, tab(page, '한국어'), 'Shift+Tab');
    await page.keyboard.press('ArrowRight');
    await page.keyboard.press('Enter');

    const dialog = page.getByRole('alertdialog', { name: '저장하지 않은 변경이 있습니다' });
    await expect(dialog).toHaveAccessibleDescription(
      /한국어 페이지에 저장하지 않은 변경이 있습니다/,
    );
    await expect(dialog.getByRole('button', { name: '계속 편집' })).toBeFocused();
    await page.keyboard.press('Enter');

    await expect(dialog).toBeHidden();
    await expect(tab(page, '한국어')).toHaveAttribute('aria-selected', 'true');
    await expect(titleField(page)).toHaveValue('기관 소개 (수정)');

    await tabTo(page, tab(page, '한국어'), 'Shift+Tab');
    await page.keyboard.press('ArrowRight');
    await page.keyboard.press('Enter');
    await press(page, dialog.getByRole('button', { name: '저장하지 않고 이동' }));

    await expect(tab(page, '영어')).toHaveAttribute('aria-selected', 'true');
    await expect(main(page)).toContainText(UNSAVED);
    expect((await server<PageView>(page, `${PAGE}?locale=ko`)).title).toBe('기관 소개');
  });

  test('키보드만으로: 본문을 고쳐 저장하면 서버에 저장되고 나가기 경고가 풀린다', async ({
    page,
  }) => {
    await openPage(page);
    const before = await server<PageView>(page, `${PAGE}?locale=ko`);

    await tabTo(page, editorArea(page));
    await page.keyboard.press(END_OF_DOCUMENT);
    await page.keyboard.press('Enter');
    await page.keyboard.type('문의는 사무국으로 해 주세요.');
    await press(page, saveButton(page));

    await expect(actionStatus(page, /에 한국어 페이지를 저장했습니다\./)).toBeVisible();
    const saved = await server<PageView>(page, `${PAGE}?locale=ko`);
    expect(saved.body.html).toBe(`${before.body.html}<p>문의는 사무국으로 해 주세요.</p>`);
    expect(saved.version).toBe((before.version ?? 0) + 1);

    // 저장했으므로 묻지 않고 떠난다
    await press(page, page.getByRole('link', { name: '대시보드로' }));
    await expect(h1(page, '대시보드')).toBeFocused();
  });

  test('다른 관리자가 먼저 저장했으면(409) 입력을 그대로 두고, [최신 내용 다시 불러오기]를 누른 뒤에 저장된다', async ({
    page,
  }) => {
    await openPage(page);

    await tabTo(page, titleField(page));
    await page.keyboard.press('ArrowRight');
    await page.keyboard.type(' (내 수정)');
    await world(page, { touchPage: 'ko' });
    await press(page, saveButton(page));

    const reload = page.getByRole('button', { name: '최신 내용 다시 불러오기' });
    await expect(main(page)).toContainText('다른 곳에서 먼저 수정했습니다.');
    await expect(titleField(page)).toHaveValue('기관 소개 (내 수정)');
    expect((await server<PageView>(page, `${PAGE}?locale=ko`)).title).toBe('기관 소개');

    await press(page, reload, 'Shift+Tab');

    await expect(reload).toHaveCount(0);
    await expect(titleField(page)).toHaveValue('기관 소개');
    await expect(main(page)).toBeFocused();

    await tabTo(page, titleField(page));
    await page.keyboard.press('ArrowRight');
    await page.keyboard.type(' 2');
    await press(page, saveButton(page));
    await expect(actionStatus(page, /에 한국어 페이지를 저장했습니다\./)).toBeVisible();
    expect((await server<PageView>(page, `${PAGE}?locale=ko`)).title).toBe('기관 소개 2');
  });

  test('처음 저장하려는 언어판을 다른 관리자가 먼저 만들었으면(409) 덮어쓰지 않는다', async ({
    page,
  }) => {
    await openPage(page, 'en');
    await expect(main(page)).toContainText(UNSAVED);

    await tabTo(page, titleField(page));
    await page.keyboard.type('About us');
    await tabTo(page, editorArea(page));
    await page.keyboard.type('Hello.');
    await world(page, { touchPage: 'en' });
    await press(page, saveButton(page));

    await expect(main(page)).toContainText('다른 곳에서 먼저 수정했습니다.');
    expect((await server<PageView>(page, `${PAGE}?locale=en`)).title).toBe(
      '다른 관리자가 먼저 저장한 페이지',
    );
  });

  test('권한: 조회만 할 수 있으면 저장 버튼을 쓸 수 없고 이유를 글로 적는다', async ({ page }) => {
    await openLoggedIn(page, '/example-page', {
      superAdmin: false,
      permissions: ['example-page:VIEW'],
    });

    await expect(titleField(page)).toHaveValue('기관 소개');
    await expect(saveButton(page)).toHaveAttribute('aria-disabled', 'true');
    await expect(main(page)).toContainText('수정 권한이 없어 저장할 수 없습니다.');
  });
});

test.describe('접근성 (axe)', () => {
  // 검사할 화면마다 주소로 바로 열고 CSS 선택자로만 기다린다(`helpers.ts`의 `openForAxe`)
  const SCREENS: [name: string, path: string, ready: string][] = [
    ['저장된 언어판', '/example-page', '.kasl-editor-content figure'],
    ['아직 저장한 적이 없는 언어판', '/example-page?locale=en', '.kasl-editor-content'],
  ];
  for (const theme of ['light', 'dark'] satisfies Theme[]) {
    for (const [name, path, ready] of SCREENS) {
      test(`${name} (${theme})`, async ({ page }) => {
        await openForAxe(page, path, ready, theme);
        await expectNoViolations(page);
      });
    }
  }
});

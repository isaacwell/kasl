import { type Page, expect, test } from '@playwright/test';
import {
  expectNoViolations,
  h1,
  openForAxe,
  openLoggedIn,
  present,
  tabTo,
  useTheme,
} from './auth-helpers.ts';
import { expectChosen } from './select-helpers.ts';

/*
 * 번역 묶음과 "번역 만들기" (코어). AI 모듈 없이도 동작한다.
 * 가짜 서버의 언어는 한국어(기본)와 영어다. 게시판의 글 3번("시설 이용 시간 변경")은 한국어 글이고 번역이 없다.
 * AI 번역 초안은 `ai.spec.ts`가 본다.
 */

const main = (page: Page) => page.getByRole('main');
const notices = (page: Page) => page.getByRole('region', { name: '알림', exact: true });
const versions = (page: Page) => page.getByRole('region', { name: '번역본' });
const editorArea = (page: Page) => page.getByRole('textbox', { name: '본문', exact: true });

interface Overview {
  groupId: string | null;
  translatable: boolean;
  locales: {
    locale: string;
    source: boolean;
    entry: { id: number; title: string; status: string; aiAssist: string | null } | null;
  }[];
}
const overview = async (page: Page, id: number) =>
  (await (await page.request.get(`/api/admin/translations/board-post/${id}`)).json()) as Overview;

test.describe('번역본', () => {
  test('편집 화면에 언어마다 언어판이 있는지와 공개 상태가 글자로 보인다', async ({ page }) => {
    await openLoggedIn(page, '/board-posts/3');

    await expect(versions(page)).toMatchAriaSnapshot(`
      - heading "번역본" [level=2]
      - paragraph
      - list:
        - listitem:
          - strong: 한국어
          - text: 시설 이용 시간 변경 (이 글) 공개
        - listitem:
          - strong: 영어
          - text: 없음
          - link "영어 번역 만들기"
    `);
  });

  test('글을 만들 권한이 없으면 [번역 만들기]가 없다', async ({ page }) => {
    await openLoggedIn(page, '/board-posts/3', {
      superAdmin: false,
      permissions: ['board:VIEW', 'board:UPDATE'],
    });

    await expect(versions(page).getByText('없음')).toBeVisible();
    await expect(versions(page).getByRole('link')).toHaveCount(0);
  });

  test('새 글에는 언어판 구역이 없다(저장한 뒤에 생긴다)', async ({ page }) => {
    await openLoggedIn(page, '/board-posts/new');

    await expect(editorArea(page)).toBeVisible();
    await expect(versions(page)).toHaveCount(0);
  });
});

test.describe('번역 만들기', () => {
  test('키보드로 들어가 원문으로 채워진 폼을 고쳐 저장하면 같은 묶음의 임시 글이 된다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/board-posts/3');
    await tabTo(page, versions(page).getByRole('link', { name: '영어 번역 만들기' }));
    await page.keyboard.press('Enter');

    await expect(h1(page, '번역 만들기')).toBeFocused();
    await expect(page).toHaveTitle(/^번역 만들기/);
    // 번역할 언어는 주소에서 미리 골라져 있고, 제목과 본문은 원문으로 채워져 있다
    await expectChosen(page.getByRole('combobox', { name: /^번역할 언어/ }), 'en');
    const title = page.getByRole('textbox', { name: /^제목/ });
    await expect(title).toHaveValue('시설 이용 시간 변경');
    await expect(title).toHaveAttribute('lang', 'en');
    await expect(editorArea(page)).toContainText('시설 이용 시간 변경의 본문입니다.');
    // 원문은 참고로 펼쳐 볼 수 있다(서버가 그린 출력본)
    await page.getByText('원문 보기 (한국어)').click();
    await expect(page.locator('[data-kasl-original] [lang="ko"]')).toContainText(
      '문의: office@example.org',
    );
    // AI 모듈을 켜지 않은 사이트: AI 번역 초안이 없다
    await expect(page.locator('[data-kasl-ai-translate]')).toHaveCount(0);

    await title.fill('Opening hours have changed');
    await editorArea(page).click();
    await page.keyboard.press('ControlOrMeta+a');
    await page.keyboard.type('We open at ten from next month.');
    await page.getByRole('button', { name: '번역 글 만들기' }).click();

    // 새 글의 편집 화면으로 간다. 새 글은 임시다
    await expect(h1(page, '게시글 편집')).toBeVisible();
    await expect(notices(page)).toContainText('영어 번역을 임시 저장 글로 만들었습니다.');
    await expect(page.getByRole('textbox', { name: /^제목/ })).toHaveValue(
      'Opening hours have changed',
    );
    const after = await overview(page, 3);
    const english = after.locales.find((slot) => slot.locale === 'en')?.entry;
    expect(after.groupId).not.toBeNull();
    expect(english).toMatchObject({
      title: 'Opening hours have changed',
      status: 'DRAFT',
      aiAssist: null,
    });
    expect(page.url()).toContain(`/board-posts/${english?.id}`);
    // 모두 번역했으므로 원문과 같은 부분이 없다
    await expect(versions(page)).not.toContainText('원문과 같은 부분이 있습니다');
    // 새 글의 언어판 구역에서 원문으로 돌아갈 수 있다
    await expect(versions(page).getByRole('listitem').nth(1)).toHaveText(
      /영어\s*Opening hours have changed\s*\(이 글\)\s*임시/,
    );
    await versions(page).getByRole('link', { name: '시설 이용 시간 변경' }).click();
    await expect(page).toHaveURL(/\/board-posts\/3$/);
    await expect(
      versions(page).getByRole('link', { name: 'Opening hours have changed' }),
    ).toBeVisible();
    await expect(versions(page).getByRole('link', { name: /번역 만들기/ })).toHaveCount(0);
  });

  test('제목을 비우면 칸 옆에 오류를 보이고 초점을 옮긴다. 본문의 검사 오류도 서버의 것 그대로 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/translations/board-post/3/new?locale=en');
    const title = page.getByRole('textbox', { name: /^제목/ });

    await title.fill('');
    await page.getByRole('button', { name: '번역 글 만들기' }).click();

    await expect(title).toBeFocused();
    // 칸 설명에는 공용 글자 수 표시의 한도 안내가 앞에 오고 오류가 뒤따른다. 오류가 설명에 들어 있는지만 본다
    await expect(title).toHaveAccessibleDescription(/제목을 입력해 주세요\./);
    expect((await overview(page, 3)).locales[1]?.entry).toBeNull();
  });

  test('모든 언어판이 있으면 만들 것이 없다고 알린다', async ({ page }) => {
    await openLoggedIn(page, '/board-posts/3');
    const created = await page.request.post('/api/admin/translations/board-post/3/drafts', {
      data: { locale: 'en' },
      headers: { 'X-XSRF-TOKEN': await csrf(page) },
    });
    expect(created.status()).toBe(201);
    // 본문을 보내지 않으면 원문을 복사한다
    expect(((await created.json()) as { title: string }).title).toBe('시설 이용 시간 변경');

    await page.goto('/translations/board-post/3/new');
    await expect(main(page).getByText('만들 번역본이 없습니다')).toBeVisible();
    await expect(page.getByRole('button', { name: '번역 글 만들기' })).toHaveCount(0);
  });

  test('원문을 그대로 복사한 번역 글은 어느 부분이 원문과 같은지 알린다', async ({ page }) => {
    await openLoggedIn(page, '/board-posts/3');
    const created = await page.request.post('/api/admin/translations/board-post/3/drafts', {
      data: { locale: 'en' },
      headers: { 'X-XSRF-TOKEN': await csrf(page) },
    });
    const { id } = (await created.json()) as { id: number };

    await page.goto(`/board-posts/${id}`);
    await expect(versions(page)).toContainText(
      '원문과 같은 부분이 있습니다: 제목, 본문. 번역했는지 확인해 주세요.',
    );
    await expectNoViolations(page);
    // 원문에는 알리지 않는다
    await page.goto('/board-posts/3');
    await expect(versions(page).getByRole('link', { name: '시설 이용 시간 변경' })).toBeVisible();
    await expect(versions(page)).not.toContainText('원문과 같은 부분이 있습니다');
  });

  test('없는 글이면 원문을 찾을 수 없다고 알린다', async ({ page }) => {
    await openLoggedIn(page, '/translations/board-post/9999/new');

    await expect(h1(page, '번역 만들기')).toBeVisible();
    await expect(main(page).getByText('원문을 찾을 수 없습니다')).toBeVisible();
  });
});

/** 쓰기 요청에 실을 CSRF 토큰을 받는다 */
async function csrf(page: Page): Promise<string> {
  const response = await page.request.get('/api/public/csrf-token');
  return response.headers()['x-xsrf-token'] ?? '';
}

test.describe('axe 접근성 검사 (위반 0건): 번역', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 언어판 구역이 있는 편집 화면`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/board-posts/3');
      await present(page, '[data-kasl-translations] li a');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 번역 만들기와 입력 오류`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/translations/board-post/3/new?locale=en');
      await present(page, '.kasl-editor-content');
      await page.locator('[data-kasl-original] summary').click();
      await page.locator('main form input[type="text"], main form input:not([type])').fill('');
      await page.locator('main form button[type="submit"]').click();
      await present(page, 'main [aria-invalid="true"]');

      await expectNoViolations(page);
    });
  }

  test('좁은 화면(320px) 번역 만들기: 페이지 가로 스크롤이 없고 위반이 없다', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openForAxe(page, '/translations/board-post/3/new?locale=en');
    await present(page, '.kasl-editor-content');

    expect(
      await page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      ),
    ).toBeLessThanOrEqual(0);
    await expectNoViolations(page);
  });
});

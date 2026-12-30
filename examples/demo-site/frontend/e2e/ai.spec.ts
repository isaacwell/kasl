import { type Page, expect, test } from '@playwright/test';
import {
  editorArea,
  expectNoViolations,
  h1,
  liveRegion,
  main,
  notices,
  openForAxe,
  openLoggedIn,
  press,
  server,
  SAVED_AT,
  actionStatus,
  menuLink,
} from './helpers.ts';

/*
 * 번역 만들기(코어)와 AI 모듈(선택 모듈 `kasl-ai`)을 견본 게시물에 이은 화면.
 * 데모는 AI 모듈을 얹어 두고 **꺼 둔다**: 가짜 서버의 처음 상태가 그렇다. 켠 상황은 `{ ai: 'on' }`으로 만든다.
 * 부품 하나하나의 동작(개인정보 확인, 실패 안내, 챗봇, 사용량)은 코어의 E2E가 본다.
 */

const POSTS = '/api/admin/example-posts';
const ON = { ai: 'on' } as const;
const header = (page: Page) => page.getByRole('banner');
const versions = (page: Page) => page.getByRole('region', { name: '번역본' });
const assist = (page: Page) => page.getByRole('region', { name: 'AI 작성 보조' });
const suggestion = (page: Page) => page.locator('[data-kasl-ai-suggestion]');
const titleField = (page: Page) => page.getByRole('textbox', { name: /^제목/ });

interface Post {
  title: string;
  locale: string;
  status: string;
  aiAssist: string | null;
  body: { html: string };
}

test.describe('AI가 꺼진 기본 상태', () => {
  test('편집 화면과 번역 만들기, 상단 막대에 AI 버튼이 하나도 없다', async ({ page }) => {
    await openLoggedIn(page, '/example-posts/22');
    await expect(editorArea(page)).toBeVisible();
    // AI 상태를 묻는 요청이 끝난 뒤에 본다
    await page.waitForLoadState('networkidle');

    await expect(page.locator('[data-kasl-ai-writing]')).toHaveCount(0);
    await expect(header(page).getByRole('link', { name: /^AI/ })).toHaveCount(0);
    await expect(header(page).getByRole('button', { name: /^AI/ })).toHaveCount(0);
    await expect(page.getByRole('complementary')).toHaveCount(0);
    await expect(main(page).getByRole('button', { name: /AI|요약|다듬기|초안/ })).toHaveCount(0);
    // 번역 만들기는 AI 없이도 있다
    await expect(versions(page).getByRole('link', { name: '영어 번역 만들기' })).toBeVisible();

    await versions(page).getByRole('link', { name: '영어 번역 만들기' }).click();
    await expect(h1(page, '번역 만들기')).toBeFocused();
    await expect(editorArea(page)).toBeVisible();
    await page.waitForLoadState('networkidle');
    await expect(page.locator('[data-kasl-ai-translate]')).toHaveCount(0);
    await expect(main(page).getByRole('button', { name: /AI/ })).toHaveCount(0);
  });
});

test.describe('번역 만들기', () => {
  test('원문으로 채워진 폼을 키보드로 저장하면 영어 임시 글의 편집 화면으로 간다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/translations/example-post/22/new?locale=en');
    await expect(editorArea(page)).toBeVisible();
    await expect(titleField(page)).toHaveValue('2026년 사업 설명회');

    await titleField(page).fill('Plan for 2026');
    await press(page, page.getByRole('button', { name: '번역 글 만들기' }));

    await expect(h1(page, '행사 안내 편집')).toBeVisible();
    await expect(notices(page)).toContainText('영어 번역을 임시 저장 글로 만들었습니다.');
    const id = Number(/\/example-posts\/(\d+)$/.exec(page.url())?.[1]);
    expect(await server<Post>(page, `${POSTS}/${id}`)).toMatchObject({
      title: 'Plan for 2026',
      locale: 'en',
      status: 'DRAFT',
      aiAssist: null,
    });
    // 새 글에서 원문으로 돌아갈 수 있다
    await expect(versions(page).getByRole('link', { name: '2026년 사업 설명회' })).toBeVisible();
  });
});

test.describe('AI를 활성화한 사이트', () => {
  test('AI 번역 초안을 폼에 넣어 저장한 글은 편집 화면과 목록에 "AI 번역"으로 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/translations/example-post/22/new?locale=en', ON);
    await expect(editorArea(page)).toBeVisible();

    await page.getByRole('button', { name: '영어 번역 초안 만들기' }).click();
    await expect(liveRegion(page)).toHaveText('영어 번역 초안이 준비되었습니다.');
    await expect(suggestion(page)).toContainText('AI가 만든 내용');
    await suggestion(page).getByRole('button', { name: '폼에 입력' }).click();
    await expect(titleField(page)).toHaveValue('[en] 2026년 사업 설명회');

    const sent = page.waitForRequest((request) => request.url().endsWith('/drafts'));
    await page.getByRole('button', { name: '번역 글 만들기' }).click();
    expect((await sent).postDataJSON()).toMatchObject({ locale: 'en', aiTranslated: true });

    await expect(h1(page, '행사 안내 편집')).toBeVisible();
    await expect(main(page).getByText('AI 번역', { exact: true }).first()).toBeVisible();
    await page.getByRole('link', { name: '목록으로' }).click();
    await expect(
      page.getByRole('row', { name: /\[en\] 2026년 사업 설명회/ }).getByText('AI 번역'),
    ).toBeVisible();
  });

  test('작성 보조의 제안을 적용해 저장하면 요청에 aiAssist: WRITING이 실리고 목록에 표시된다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/example-posts/22', ON);
    await expect(editorArea(page)).toBeVisible();

    await assist(page).getByRole('button', { name: '다듬기' }).click();
    await expect(suggestion(page)).toContainText(
      '(다듬음) 2026년 사업 계획서와 참가 신청서를 첨부합니다.',
    );
    // 적용하기 전에는 본문이 그대로다
    await expect(editorArea(page)).not.toContainText('(다듬음)');
    await suggestion(page).getByRole('button', { name: '본문을 이 내용으로 변경' }).click();
    await expect(editorArea(page)).toContainText('(다듬음) 2026년 사업 계획서와');

    const saved = page.waitForRequest(
      (request) => request.method() === 'PUT' && request.url().endsWith(`${POSTS}/22`),
    );
    await page.getByRole('button', { name: '저장', exact: true }).click();
    expect((await saved).postDataJSON()).toMatchObject({ aiAssist: 'WRITING' });
    await expect(actionStatus(page, SAVED_AT)).toBeVisible();
    expect((await server<Post>(page, `${POSTS}/22`)).aiAssist).toBe('WRITING');

    await page.getByRole('link', { name: '목록으로' }).click();
    await expect(
      page.getByRole('row', { name: /2026년 사업 설명회/ }).getByText('AI 작성 보조'),
    ).toBeVisible();
  });

  test('머리글의 [AI 도우미]는 곁 패널을 열고, 메뉴를 옮겨도 남는다. AI 사용량은 메뉴의 설정 묶음에 있다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/example-posts', ON);

    await header(page).getByRole('button', { name: 'AI 도우미' }).click();
    const panel = page.getByRole('complementary', { name: 'AI 도우미' });
    await expect(panel.getByRole('textbox', { name: /^질문/ })).toBeFocused();
    await (await menuLink(page, 'AI 사용량')).click();
    await expect(h1(page, 'AI 사용량')).toBeFocused();
    await expect(main(page).getByRole('table', { name: /작업별 사용량/ })).toBeVisible();
    await expect(panel).toBeVisible();
  });
});

test.describe('axe 접근성 검사 (위반 0건): 번역과 AI', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 언어판과 작성 보조의 제안이 있는 편집 화면`, async ({ page }) => {
      await openForAxe(page, '/example-posts/22', '.kasl-editor-content', theme, ON);
      await page.locator('[data-kasl-ai-writing] button').nth(2).click();
      await page.waitForFunction(
        () => document.querySelector('[data-kasl-ai-suggestion]') !== null,
      );

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 번역 만들기와 AI 번역 초안`, async ({ page }) => {
      await openForAxe(
        page,
        '/translations/example-post/22/new?locale=en',
        '.kasl-editor-content',
        theme,
        ON,
      );
      await page.locator('[data-kasl-ai-translate] button').click();
      await page.waitForFunction(
        () => document.querySelector('[data-kasl-ai-suggestion]') !== null,
      );

      await expectNoViolations(page);
    });
  }
});

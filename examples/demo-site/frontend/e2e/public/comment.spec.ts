import { type Locator, type Page, expect, test } from '@playwright/test';
import {
  type Theme,
  boxOf,
  chooseTheme,
  expectNoHorizontalScroll,
  expectNoViolations,
  h1,
  lastMailCode,
  lastMailText,
  layoutShift,
  liveRegion,
  mailsTo,
  main,
  mainNav,
  measureShift,
  mounted,
  open,
  openMeTab,
  present,
  smallTargets,
  watch,
  world,
} from './helpers.ts';
import { chooseOption } from '../select-helpers.ts';

/*
 * 댓글 (선택 모듈 `kasl-comment`): 견본 게시물 상세의 본문 뒤에 온다. 댓글은 첫 HTML에 넣지 않고 화면이 부른다.
 * 가짜 서버(`fake-comment.ts`)의 처음 상태: 견본 게시물 1번에 공개 댓글 셋(비회원 댓글 하나에 운영자 답글, 회원 댓글 하나),
 * 승인을 기다리는 댓글 하나. 비회원 댓글은 승인 뒤 공개, 회원 댓글은 바로 공개다. 견본 댓글의 비밀번호는 `guest-pass`다.
 */

const POST = '/example-posts/1';
const MEMBER = { email: 'member@example.com', password: 'Correct-Horse-Battery-1' };

/** 메일의 링크로 여는 화면 */
const LINK_PAGES = [
  '/comment-delete',
  '/comment-email-remove',
  '/comment-notice-off',
  '/comment-post-notice-off',
];

const comments = (page: Page) => page.locator('[data-kasl-comments]');
const article = (page: Page, name: string) =>
  comments(page)
    .locator('article')
    .filter({ has: page.getByText(name, { exact: true }) });
const writeForm = (page: Page) => page.locator('form[data-kasl-comment-form="new"]');
const field = (scope: Page | Locator, name: RegExp) => scope.getByLabel(name);
/** 비회원이 등록 버튼을 누르면 열리는 대화상자 */
const guestDialog = (page: Page) =>
  page.getByRole('dialog', { name: /^비회원으로 (댓글|답글) 등록$/ });

async function openPost(page: Page, patch: Parameters<typeof open>[2] = {}): Promise<void> {
  await open(page, POST, patch);
  await present(page, '[data-kasl-comments] article');
}

/** 댓글을 적고 등록 버튼을 눌러 비회원의 대화상자를 연다. 대화상자를 돌려준다 */
async function openGuest(form: Locator, body: string): Promise<Locator> {
  await form.getByRole('textbox', { name: /^댓글 \(/ }).fill(body);
  await form.getByRole('button', { name: /^(댓글|답글) 등록$/ }).click();
  const dialog = guestDialog(form.page());
  await expect(dialog).toBeVisible();
  return dialog;
}

/** 댓글을 적고 비회원의 대화상자를 열어 닉네임과 비밀번호를 채운다. 등록은 하지 않는다 */
async function fillGuest(form: Locator, nickname: string, body: string): Promise<Locator> {
  const dialog = await openGuest(form, body);
  await field(dialog, /^닉네임/).fill(nickname);
  await field(dialog, /^비밀번호 \(/).fill('my-comment-pass-1');
  await field(dialog, /^비밀번호 확인/).fill('my-comment-pass-1');
  return dialog;
}

/** 대화상자의 [등록] */
const register = (dialog: Locator) => dialog.getByRole('button', { name: '등록', exact: true });

/** 가짜 서버가 그 주소로 마지막으로 보낸 메일의 링크(경로와 `#토큰`) */
async function lastMailLink(page: Page, to: string, path: string): Promise<string> {
  const link = new RegExp(`https?://[^/\\s]+(${path}#\\S+)`).exec(await lastMailText(page, to));
  expect(link, '이메일의 링크').not.toBeNull();
  return link?.[1] ?? '';
}

/** 이메일을 적고 등록하면 나오는 코드 단계 */
const codeHeading = (page: Page) =>
  guestDialog(page).getByRole('heading', { level: 3, name: '이메일 인증' });
const codeField = (page: Page) => field(guestDialog(page), /^인증 코드/);

/** 이메일 칸을 펼쳐 주소와 동의를 넣는다 */
async function fillEmail(scope: Locator, email: string): Promise<void> {
  await scope.getByRole('button', { name: '이메일로 연락받기' }).click();
  await field(scope, /^이메일 \(선택\)/).fill(email);
  await field(scope, /^이메일 수집·이용에 동의합니다/).check();
}

test.describe('구조와 첫 HTML', () => {
  test('댓글은 첫 HTML에 없고, 화면이 section > h2 + ol > li > article 구조로 그린다', async ({
    page,
  }) => {
    const problems = watch(page);
    await world(page, { reset: true });
    const html = await (await page.request.get(POST)).text();
    expect(html).not.toContain('지나가던 방문자');

    await openPost(page);
    await expect(comments(page).getByRole('heading', { level: 2 })).toHaveText('댓글 3개');
    // 답글은 원 댓글의 li 안의 ol에 있다(한 단계)
    const reply = comments(page).locator(':scope > ol > li > ol > li > article');
    await expect(reply).toHaveCount(1);
    await expect(reply).toContainText('운영자');
    await expect(reply).toContainText('관리자');
    // 링크는 nofollow ugc로 그린다
    const link = article(page, '지나가던 방문자').getByRole('link', {
      name: 'https://example.org/schedule',
    });
    await expect(link).toHaveAttribute('rel', /nofollow ugc/);
    // 승인을 기다리는 남의 댓글은 보이지 않는다
    await expect(comments(page).getByText('광고봇')).toHaveCount(0);
    expect(problems.errors).toEqual([]);
  });
});

test('비회원 대화상자: 1280×900에서 내리지 않아도 [등록]이 모두 보인다', async ({ page }) => {
  await page.setViewportSize({ width: 1280, height: 900 });
  await world(page, { reset: true });
  await openPost(page);
  const dialog = await openGuest(writeForm(page), '안내 잘 봤습니다.');
  await expect(dialog.getByRole('button', { name: /등록$/ })).toBeInViewport({ ratio: 1 });
});

/**
 * 댓글 목록 응답을 테스트가 풀 때까지 붙잡는다(작성 표·대상 범위는 그대로 보낸다). 늦게 오는 응답을 시간에 기대지 않고 재현한다
 */
async function holdCommentList(page: Page): Promise<() => void> {
  let release = () => {};
  const gate = new Promise<void>((resolve) => {
    release = resolve;
  });
  await page.route(
    (url) => url.pathname === '/api/public/comments' || url.pathname === '/api/member/comments',
    async (route) => {
      await gate;
      await route.continue();
    },
  );
  return release;
}

test.describe('화면 밀림', () => {
  const VIEWPORTS = [
    { name: 'PC', width: 1280, height: 720 },
    { name: '휴대폰', width: 390, height: 780 },
  ] as const;
  const CASES = [
    { name: '댓글이 있는 짧은 글', path: POST, patch: {} },
    { name: '댓글이 없는 짧은 글', path: '/example-posts/2', patch: {} },
    {
      name: '댓글을 숨긴 짧은 글(응답이 짧다)',
      path: POST,
      patch: { commentClosed: { type: 'example-post', id: 1, mode: 'HIDE_ALL' } },
    },
  ] as const;
  /** 푸터는 사이트의 바닥글이다(댓글 안의 article > footer가 아니다) */
  const FOOTER = 'footer:not(main footer)';

  for (const viewport of VIEWPORTS) {
    for (const { name, path, patch } of CASES) {
      test(`${name} (${viewport.name}): 댓글이 늦게 와도 보이는 자리가 밀리지 않고, 기다리는 동안 자리가 바쁨으로 표시된다`, async ({
        page,
      }) => {
        const problems = watch(page);
        await page.setViewportSize({ width: viewport.width, height: viewport.height });
        await measureShift(page);
        const release = await holdCommentList(page);
        await open(page, path, patch);
        // 응답을 붙잡은 동안: 댓글 자리가 제목과 불러오는 중 문단으로 먼저 서고 바쁨으로 표시된다
        const section = comments(page);
        await expect(section).toHaveAttribute('aria-busy', 'true');
        await expect(section.getByRole('heading', { level: 2, name: '댓글' })).toBeVisible();
        await expect(section).toContainText('댓글을 불러오는 중입니다.');
        // 알림 영역으로 읽히지 않는다(바쁨 표시만)
        await expect(liveRegion(page)).not.toContainText('불러오는');
        const titleBefore = await boxOf(page, 'main h1');
        const sectionBefore = await boxOf(page, '[data-kasl-comments]');
        const footerBefore = await boxOf(page, FOOTER);
        // 자리를 첫 화면의 아래 끝까지 잡아 푸터가 처음부터 첫 화면 밖에 있다
        expect(footerBefore?.top).toBeGreaterThanOrEqual(viewport.height);
        const shiftBefore = await layoutShift(page);

        release();
        await present(page, '[data-kasl-comments]:not([data-kasl-comments="loading"])');
        await expect(section).not.toHaveAttribute('aria-busy');
        await page.evaluate(
          () =>
            new Promise((resolve) => {
              requestAnimationFrame(() => requestAnimationFrame(resolve));
            }),
        );

        // 제목과 댓글 자리는 그대로이고, 푸터는 올라오지 않는다(내용이 자리보다 길면 첫 화면 밖에서 내려갈 뿐이다)
        expect(await boxOf(page, 'main h1')).toEqual(titleBefore);
        expect((await boxOf(page, '[data-kasl-comments]'))?.top).toBe(sectionBefore?.top);
        const footerAfter = await boxOf(page, FOOTER);
        expect(footerAfter?.top).toBeGreaterThanOrEqual(footerBefore?.top ?? Infinity);
        // 브라우저가 잰 레이아웃 이동 점수가 늘지 않는다(지원하는 엔진에서만 값이 쌓인다)
        expect((await layoutShift(page)).cls - shiftBefore.cls).toBeLessThan(0.001);
        expect(problems.errors).toEqual([]);
      });
    }
  }

  test('댓글을 숨긴 글은 응답이 짧아도 잡은 자리를 그대로 두어 푸터가 올라오지 않는다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 1280, height: 720 });
    const release = await holdCommentList(page);
    await open(page, POST, { commentClosed: { type: 'example-post', id: 1, mode: 'HIDE_ALL' } });
    await expect(comments(page)).toHaveAttribute('aria-busy', 'true');
    const footerBefore = await boxOf(page, FOOTER);

    release();
    await present(page, '[data-kasl-comments="hidden"]');

    expect(await boxOf(page, FOOTER)).toEqual(footerBefore);
  });
});

test.describe('비회원 댓글', () => {
  test('승인 뒤 공개: 쓰고 나면 폼 위의 상태 문단으로 초점이 가고, 쓴 탭에서만 "확인 중인 내 댓글"로 보여 비밀번호로 고치고 지운다', async ({
    page,
  }) => {
    await openPost(page);
    const form = writeForm(page);
    // 글 아래에는 댓글 칸과 등록 버튼만 있고, 빈 글은 대화상자를 열기 전에 알린다
    const body = form.getByRole('textbox', { name: /^댓글 \(/ });
    await expect(form.getByRole('textbox')).toHaveCount(1);
    await form.getByRole('button', { name: '댓글 등록' }).click();
    await expect(body).toBeFocused();
    await expect(form).toContainText('댓글은 1자부터 1000자까지 입력해 주세요.');
    await expect(guestDialog(page)).toHaveCount(0);

    // 대화상자는 닉네임 칸으로 초점이 가고, 비우고 보내면 칸 옆에 오류를 보이고 첫 오류 칸으로 옮긴다
    const dialog = await openGuest(form, '안내 잘 봤습니다.');
    await expect(field(dialog, /^닉네임/)).toBeFocused();
    await register(dialog).click();
    await expect(field(dialog, /^닉네임/)).toBeFocused();
    await expect(field(dialog, /^닉네임/)).toHaveAttribute('aria-invalid', 'true');
    await expect(dialog).toContainText('닉네임을 입력해 주세요.');
    // 이메일과 동의는 [이메일로 연락받기]를 누르기 전에는 보이지 않는다(늘 보이는 칸 셋)
    await expect(dialog.getByRole('textbox', { name: /^이메일/ })).toHaveCount(0);

    // Esc로 닫으면 연 버튼으로 돌아가고 댓글이 남는다
    await page.keyboard.press('Escape');
    await expect(dialog).toHaveCount(0);
    await expect(form.getByRole('button', { name: '댓글 등록' })).toBeFocused();
    await expect(body).toHaveValue('안내 잘 봤습니다.');

    await register(await fillGuest(form, '새 방문자', '안내 잘 봤습니다.')).click();
    await expect(
      form.getByText(/^댓글을 등록했습니다\. 관리자가 확인한 뒤 다른 사람에게 공개됩니다\./),
    ).toBeFocused();
    await expect(
      form.getByText(/^댓글을 등록했습니다\. 관리자가 확인한 뒤 다른 사람에게 공개됩니다\./),
    ).toContainText("'확인 중인 내 댓글'");
    const mine = article(page, '새 방문자');
    await expect(mine).toContainText('안내 잘 봤습니다.');
    await expect(mine).toContainText('확인 중인 내 댓글');
    await expect(mine.getByText(/^이 댓글은 지금 브라우저 탭에서만 표시됩니다\./)).toBeVisible();

    // 새로 고쳐도 이 탭에는 남는다
    await page.reload();
    await present(page, '[data-kasl-comments] article');
    await expect(mine).toContainText('안내 잘 봤습니다.');

    // 작성할 때 정한 비밀번호로 고친다: 대기 그대로이고 결과를 글로 보인다
    await mine.getByRole('button', { name: '새 방문자의 댓글 수정' }).click();
    const edit = page.locator('[data-kasl-comment-edit]');
    await field(edit, /^댓글을 작성할 때 정한 비밀번호/).fill('my-comment-pass-1');
    await edit.getByRole('textbox', { name: /^댓글 \(/ }).fill('고친 대기 댓글');
    await edit.getByRole('button', { name: '수정 내용 저장' }).click();
    await expect(comments(page).locator('[data-kasl-comment-result]')).toHaveText(
      '수정한 댓글은 다시 확인한 뒤 공개됩니다.',
    );
    await expect(mine).toContainText('고친 대기 댓글');
    await expect(mine).toContainText('확인 중인 내 댓글');

    // 지운다
    await mine.getByRole('button', { name: '새 방문자의 댓글 삭제' }).click();
    const remove = page.locator('[data-kasl-comment-delete]');
    await field(remove, /^댓글을 작성할 때 정한 비밀번호/).fill('my-comment-pass-1');
    await remove.getByRole('button', { name: '삭제', exact: true }).click();
    await expect(comments(page).locator('[data-kasl-comment-result]')).toBeVisible();
    await expect(comments(page).getByText('고친 대기 댓글')).toHaveCount(0);
    await page.reload();
    await present(page, '[data-kasl-comments] article');
    await expect(comments(page).getByText('고친 대기 댓글')).toHaveCount(0);
  });

  test('관리자가 승인하지 않고 숨긴 댓글은 쓴 탭에서 "확인 중"이 아니라 숨겼다고 보이고 비밀번호로 지운다', async ({
    page,
  }) => {
    await openPost(page);
    await register(await fillGuest(writeForm(page), '숨길 방문자', '숨길 댓글')).click();
    const mine = article(page, '숨길 방문자');
    await expect(mine).toContainText('확인 중인 내 댓글');
    const id = Number(((await mine.getAttribute('id')) ?? '').replace('comment-', ''));
    await world(page, { commentHandled: { id, status: 'HIDDEN' } });

    await page.reload();
    await present(page, '[data-kasl-comments] article');
    await expect(mine).toContainText('관리자가 숨긴 내 댓글');
    await expect(mine).toContainText('숨길 댓글');
    await expect(mine).not.toContainText('확인 중인 내 댓글');
    await expect(mine.getByRole('button', { name: '숨길 방문자의 댓글 수정' })).toHaveCount(0);
    await expectNoViolations(page);

    await mine.getByRole('button', { name: '숨길 방문자의 댓글 삭제' }).click();
    const remove = page.locator('[data-kasl-comment-delete]');
    await field(remove, /^댓글을 작성할 때 정한 비밀번호/).fill('my-comment-pass-1');
    await remove.getByRole('button', { name: '삭제', exact: true }).click();
    await expect(comments(page).locator('[data-kasl-comment-result]')).toBeVisible();
    await expect(comments(page).getByText('숨길 댓글')).toHaveCount(0);
  });

  test('다른 쪽에 공개된 댓글은 링크로 찾아가고, 승인 없이 삭제된 댓글은 쓴 탭에서도 사라진다', async ({
    page,
  }) => {
    await openPost(page, { extraComments: { type: 'example-post', id: 1, count: 20 } });
    const write = async (nickname: string, body: string) => {
      await register(await fillGuest(writeForm(page), nickname, body)).click();
      const mine = article(page, nickname);
      await expect(mine).toContainText('확인 중인 내 댓글');
      return Number(((await mine.getAttribute('id')) ?? '').replace('comment-', ''));
    };
    const approved = await write('승인될 방문자', '승인될 댓글');
    const deleted = await write('삭제될 방문자', '삭제될 댓글');
    await world(page, { commentHandled: { id: approved, status: 'PUBLISHED' } });
    await world(page, { commentHandled: { id: deleted, status: 'DELETED' } });

    await page.reload();
    await present(page, '[data-kasl-comments] article');
    await expect(comments(page).getByText('확인 중이던 내 댓글이 공개되었습니다.')).toBeVisible();
    await expect(comments(page).getByText('확인 중인 내 댓글')).toHaveCount(0);
    await expect(comments(page).getByText('승인될 댓글')).toHaveCount(0);
    await expect(comments(page).getByText('삭제될 댓글')).toHaveCount(0);

    await comments(page)
      .getByRole('link', { name: /등록한 내 댓글로 이동$/ })
      .click();
    await expect(page.locator(`#comment-${approved}`)).toBeFocused();
    await expect(page.locator(`#comment-${approved}`)).toContainText('승인될 댓글');
    await expect(comments(page).locator('[data-kasl-comment-elsewhere]')).toHaveCount(0);
  });

  test('다른 탭에서는 승인 대기 비회원 댓글이 보이지 않는다', async ({ page, context }) => {
    await openPost(page);
    const form = writeForm(page);
    await register(await fillGuest(form, '탭 방문자', '이 탭에서만 보이는 댓글')).click();
    await expect(article(page, '탭 방문자')).toBeVisible();

    const other = await context.newPage();
    await openPost(other);
    await expect(comments(other).getByText('이 탭에서만 보이는 댓글')).toHaveCount(0);
    await other.close();
  });

  test('바로 공개면 새 댓글로 초점이 가고, 통지용 이메일로 받은 삭제 확인 링크로 지운다', async ({
    page,
  }) => {
    await openPost(page, { commentGuestReview: 'IMMEDIATE' });
    const form = writeForm(page);
    const dialog = await fillGuest(form, '메일 남긴 방문자', '이메일을 남기는 댓글');
    // 이메일을 적으면 수집·이용 동의가 있어야 한다
    await dialog.getByRole('button', { name: '이메일로 연락받기' }).click();
    await expect(field(dialog, /^이메일 \(선택\)/)).toBeFocused();
    await field(dialog, /^이메일 \(선택\)/).fill('guest@example.com');
    await register(dialog).click();
    await expect(field(dialog, /^이메일 수집·이용에 동의합니다/)).toBeFocused();
    await field(dialog, /^이메일 수집·이용에 동의합니다/).check();
    await register(dialog).click();

    // 메일로 받은 코드를 넣어야 등록된다. 단계가 바뀌면 그 제목으로 초점이 간다
    await expect(codeHeading(page)).toBeFocused();
    await expect(guestDialog(page)).toContainText(
      'guest@example.com 주소로 인증 코드를 보냈습니다',
    );
    await expect(article(page, '메일 남긴 방문자')).toHaveCount(0);
    await codeField(page).fill(await lastMailCode(page, 'guest@example.com'));
    await guestDialog(page).getByRole('button', { name: '인증하고 등록' }).click();

    const written = article(page, '메일 남긴 방문자');
    await expect(written).toBeFocused();
    // 이메일을 남겼으므로 안내 메일을 함께 알리고, 제목 아래에 글로도 남긴다
    await expect(liveRegion(page)).toHaveText(
      /^댓글을 등록했습니다\. 남기신 이메일 주소로 안내 이메일을 보냅니다\./,
    );
    await expect(comments(page).locator('[data-kasl-comment-result]')).toContainText(
      '주소를 삭제하는 링크가 들어 있습니다.',
    );

    await written.getByRole('button', { name: '메일 남긴 방문자의 댓글 삭제' }).click();
    const remove = page.locator('[data-kasl-comment-delete]');
    await remove.getByRole('button', { name: '비밀번호를 잊으셨나요?' }).click();
    await field(remove, /^댓글을 작성할 때 남긴 이메일/).fill('guest@example.com');
    await remove.getByRole('button', { name: '삭제 확인 링크 받기' }).click();
    await expect(remove.getByRole('status')).toContainText('삭제 확인 링크를 보냈습니다');

    await page.goto(await lastMailLink(page, 'guest@example.com', '/comment-delete'));
    await expect(h1(page, '댓글 삭제')).toBeVisible();
    // 토큰은 주소에서 지운다
    await expect(page).toHaveURL(/\/comment-delete$/);
    await main(page).getByRole('button', { name: '이 댓글 삭제' }).click();
    await expect(
      main(page).getByText(
        '삭제했습니다. 법령에 따라 보존해야 하는 정보는 따로 보관하고, 보존 기간이 끝나면 파기합니다.',
      ),
    ).toBeVisible();

    await page.goto(POST);
    await present(page, '[data-kasl-comments] article');
    await expect(comments(page).getByText('이메일을 남기는 댓글')).toHaveCount(0);
  });

  test('답글 알림: 인증한 이메일로 첫 답글부터 알리고, 안내 이메일의 링크로 끄고 주소를 지운다(키보드)', async ({
    page,
  }) => {
    const GUEST = 'reply-guest@example.com';
    const reply = async (name: string) => {
      await page.goto(POST);
      await present(page, '[data-kasl-comments] article');
      await comments(page).getByRole('button', { name: '알림 받는 방문자의 댓글에 답글' }).click();
      const form = page.locator('form[data-kasl-comment-form="reply"]');
      await register(await fillGuest(form, name, `${name}의 답글`)).click();
      await expect(article(page, name)).toBeFocused();
    };
    const mailCount = async () => (await mailsTo(page, GUEST)).length;
    const press = async (name: string) => {
      const button = main(page).getByRole('button', { name, exact: true });
      await button.focus();
      await page.keyboard.press('Enter');
    };

    await openPost(page, { commentGuestReview: 'IMMEDIATE' });
    const form = writeForm(page);
    const dialog = await fillGuest(form, '알림 받는 방문자', '답글을 기다리는 댓글');
    await dialog.getByRole('button', { name: '이메일로 연락받기' }).click();
    // 이메일 없이 알림만 고르면 이메일 칸으로 돌아와 까닭을 알린다
    await field(dialog, /^답글이 달리면 이 이메일로/).check();
    await register(dialog).click();
    await expect(field(dialog, /^이메일 \(선택\)/)).toBeFocused();
    await expect(field(dialog, /^이메일 \(선택\)/)).toHaveAccessibleDescription(
      /답글 알림을 받으려면 이메일을 입력해 주세요/,
    );
    await field(dialog, /^이메일 \(선택\)/).fill(GUEST);
    await field(dialog, /^이메일 수집·이용에 동의합니다/).check();
    await register(dialog).click();
    await expect(codeHeading(page)).toBeFocused();
    await codeField(page).focus();
    await page.keyboard.type(await lastMailCode(page, GUEST));
    await page.keyboard.press('Enter');
    await expect(article(page, '알림 받는 방문자')).toBeFocused();
    // 등록 안내 메일에 주소를 지우는 링크와 알림을 끄는 링크가 있다
    const removal = await lastMailLink(page, GUEST, '/comment-email-remove');
    const noticeOff = await lastMailLink(page, GUEST, '/comment-notice-off');
    expect(await mailCount()).toBe(2);

    await reply('첫 답변자');
    expect(await mailCount()).toBe(3);
    expect(await lastMailText(page, GUEST)).toContain('답글 1개가 새로 달렸습니다');

    await page.goto(noticeOff);
    await press('이 댓글의 답글 알림 끄기');
    await expect(main(page).getByText(/이 댓글의 답글 알림을 껐습니다/)).toBeFocused();
    await reply('둘째 답변자');
    expect(await mailCount()).toBe(3);

    await page.goto(removal);
    await expect(h1(page, '이메일 주소 삭제')).toBeVisible();
    await press('이 주소 삭제');
    await expect(main(page).getByText(/이메일 주소를 삭제했습니다/)).toBeFocused();
    // 댓글은 그대로 남는다
    await page.goto(POST);
    await expect(article(page, '알림 받는 방문자')).toBeVisible();
  });

  test('코드 단계: 틀린 코드와 다시 받은 뒤의 앞 코드는 칸 옆에 알리고, 공백이 든 코드를 붙여 넣어도 받으며, 같은 주소로 다시 쓰면 코드를 묻지 않는다', async ({
    page,
  }) => {
    const GUEST = 'code-guest@example.com';
    await openPost(page, { commentGuestReview: 'IMMEDIATE' });
    const form = writeForm(page);
    const dialog = await fillGuest(form, '코드 방문자', '코드를 넣는 댓글');
    await fillEmail(dialog, GUEST);
    await register(dialog).click();
    await expect(codeHeading(page)).toBeFocused();
    const first = await lastMailCode(page, GUEST);
    const submit = guestDialog(page).getByRole('button', { name: '인증하고 등록' });
    const other = (code: string) => (code === '000000' ? '111111' : '000000');

    await codeField(page).fill(other(first));
    await submit.click();
    await expect(codeField(page)).toBeFocused();
    await expect(codeField(page)).toHaveAccessibleDescription(/4번 더 입력할 수 있습니다/);

    await guestDialog(page).getByRole('button', { name: '코드 다시 받기' }).click();
    await expect(
      guestDialog(page).getByRole('status').filter({ hasText: '새 코드를 보냈습니다' }),
    ).toBeVisible();
    const second = await lastMailCode(page, GUEST);

    // 새 코드를 받으면 앞 코드는 사용할 수 없다(우연히 같은 숫자가 나오면 볼 것이 없다)
    if (first !== second) {
      await codeField(page).fill(first);
      await submit.click();
      await expect(codeField(page)).toHaveAccessibleDescription(/4번 더 입력할 수 있습니다/);
    }

    // 붙여넣기를 막지 않고 공백을 지운다
    const pasteAllowed = await codeField(page).evaluate((element) =>
      element.dispatchEvent(new ClipboardEvent('paste', { bubbles: true, cancelable: true })),
    );
    expect(pasteAllowed).toBe(true);
    await codeField(page).fill(`${second.slice(0, 3)} ${second.slice(3)}`);
    await expect(codeField(page)).toHaveValue(second);
    await submit.click();
    await expect(article(page, '코드 방문자')).toBeFocused();

    // 같은 브라우저, 같은 주소로 답글을 쓴다: 코드 단계 없이 등록되고 까닭을 적는다
    await comments(page).getByRole('button', { name: '코드 방문자의 댓글에 답글' }).click();
    const reply = page.locator('form[data-kasl-comment-form="reply"]');
    const again = await fillGuest(reply, '이어 쓰는 방문자', '이어 쓰는 답글');
    // 이 화면에서 적은 이메일은 채워져 있다. 동의는 댓글마다 새로 받는다
    await expect(field(again, /^이메일 \(선택\)/)).toHaveValue(GUEST);
    await field(again, /^이메일 수집·이용에 동의합니다/).check();
    await register(again).click();
    await expect(article(page, '이어 쓰는 방문자')).toBeFocused();
    await expect(comments(page).locator('[data-kasl-comment-result]')).toContainText(
      '인증 코드를 다시 묻지 않았습니다.',
    );
  });

  test('[이전 단계로 돌아가기]는 쓴 내용을 그대로 두고 이메일 칸으로 돌아가며, 이메일을 비우면 인증 없이 등록된다', async ({
    page,
  }) => {
    await openPost(page, { commentGuestReview: 'IMMEDIATE' });
    const form = writeForm(page);
    const dialog = await fillGuest(form, '돌아온 방문자', '이메일 없이 남길 댓글');
    await fillEmail(dialog, 'back@example.com');
    await register(dialog).click();
    await expect(codeHeading(page)).toBeFocused();
    await expect(field(dialog, /^닉네임/)).toBeHidden();

    await guestDialog(page).getByRole('button', { name: '이전 단계로 돌아가기' }).click();

    const email = field(dialog, /^이메일 \(선택\)/);
    await expect(email).toBeFocused();
    await expect(email).toHaveValue('back@example.com');
    await expect(field(dialog, /^닉네임/)).toHaveValue('돌아온 방문자');
    await expect(field(dialog, /^비밀번호 \(/)).toHaveValue('my-comment-pass-1');
    await expect(form.getByRole('textbox', { name: /^댓글 \(/ })).toHaveValue(
      '이메일 없이 남길 댓글',
    );
    await email.fill('');
    await register(dialog).click();
    await expect(article(page, '돌아온 방문자')).toBeFocused();
    await expect(liveRegion(page)).toHaveText('댓글을 등록했습니다.');
  });

  test('답글 폼에서도 이메일을 적으면 그 자리에서 코드를 넣어 등록하고, 쓰던 새 댓글 폼은 그대로다', async ({
    page,
  }) => {
    const GUEST = 'reply-code@example.com';
    await openPost(page, { commentGuestReview: 'IMMEDIATE' });
    await writeForm(page)
      .getByRole('textbox', { name: /^댓글 \(/ })
      .fill('쓰던 댓글');
    await comments(page).getByRole('button', { name: '지나가던 방문자의 댓글에 답글' }).click();
    const reply = page.locator('form[data-kasl-comment-form="reply"]');
    const dialog = await fillGuest(reply, '답글 방문자', '코드로 인증하는 답글');
    await fillEmail(dialog, GUEST);
    await register(dialog).click();
    await expect(codeHeading(page)).toBeFocused();
    await codeField(page).fill(await lastMailCode(page, GUEST));
    await guestDialog(page).getByRole('button', { name: '인증하고 등록' }).click();
    await expect(article(page, '답글 방문자')).toBeFocused();
    await expect(writeForm(page).getByRole('textbox', { name: /^댓글 \(/ })).toHaveValue(
      '쓰던 댓글',
    );
  });

  test('코드의 시간이 끝나 갈 때의 경고는 대화상자 위에 겹쳐 뜨고, Esc는 경고만 닫으며, 시간을 연장할 수 있다', async ({
    page,
  }) => {
    // 45초 남은 코드를 이어 쓰는 것으로 답한다: 여는 즉시 1분 전 경고가 뜬다
    await page.route('**/api/public/comments/email-code', async (route) => {
      const response = await route.fetch();
      const state = (await response.json()) as Record<string, unknown>;
      await route.fulfill({ response, json: { ...state, sent: false, expiresInSeconds: 45 } });
    });
    await openPost(page);
    const dialog = await fillGuest(writeForm(page), '느린 방문자', '천천히 쓰는 댓글');
    await fillEmail(dialog, 'slow@example.com');
    await register(dialog).click();
    const warning = page.getByRole('alertdialog');
    await expect(warning.getByRole('button', { name: '시간 연장' })).toBeFocused();
    await expectNoViolations(page);
    await page.keyboard.press('Escape');
    await expect(warning).toHaveCount(0);
    await expect(codeHeading(page)).toBeVisible();
    await expect(codeHeading(page)).toBeFocused();

    await dialog.getByRole('button', { name: '시간 연장' }).click();
    await expect(liveRegion(page)).toContainText('시간을 연장했습니다');
    await expect(warning).toHaveCount(0);

    // 닫으면 화면이 다시 스크롤된다
    await page.keyboard.press('Escape');
    await expect(dialog).toHaveCount(0);
    await expect(page.locator('body')).not.toHaveCSS('overflow-y', 'hidden');
  });

  test('코드 단계에서 다른 화면으로 가려 하면 쓴 댓글이 지워진다고 묻고, 계속 작성하면 그대로 남는다', async ({
    page,
  }) => {
    // 목록에서 들어온다: 뒤로 가기가 화면 안의 이동이다
    await open(page, '/example-posts');
    await main(page).locator(`a[href="${POST}"]`).first().click();
    await present(page, '[data-kasl-comments] article');
    const form = writeForm(page);
    const dialog = await fillGuest(form, '떠나는 방문자', '아직 등록하지 않은 댓글');
    await fillEmail(dialog, 'leave@example.com');
    await register(dialog).click();
    await expect(codeHeading(page)).toBeFocused();
    // 배경의 링크는 누를 수 없으므로 뒤로 간다
    await page.evaluate(() => {
      history.back();
    });

    const leaving = page.getByRole('alertdialog');
    await expect(leaving).toContainText(
      '아직 등록하지 않은 댓글이 있습니다. 이 화면에서 나가면 댓글 입력란에 작성한 내용이 삭제됩니다.',
    );
    await leaving.getByRole('button', { name: '계속 작성' }).click();
    await expect(leaving).toHaveCount(0);
    await expect(codeHeading(page)).toBeVisible();
    await expect(page).toHaveURL(new RegExp(`${POST}$`));
  });

  test('쓰던 댓글과 답글이 있으면 뒤로 가기에서 한 번 묻는다. 비어 있거나 등록한 뒤에는 묻지 않는다', async ({
    page,
  }) => {
    const back = () =>
      page.evaluate(() => {
        history.back();
      });
    const enter = async () => {
      await main(page).locator(`a[href="${POST}"]`).first().click();
      await present(page, '[data-kasl-comments] article');
    };
    const leaving = page.getByRole('alertdialog');
    await open(page, '/example-posts', { commentGuestReview: 'IMMEDIATE' });
    await enter();
    await back();
    await expect(page).toHaveURL(/\/example-posts$/);

    await enter();
    const body = writeForm(page).getByRole('textbox', { name: /^댓글 \(/ });
    await body.fill('쓰던 댓글');
    await comments(page).getByRole('button', { name: '지나가던 방문자의 댓글에 답글' }).click();
    const reply = page
      .locator('form[data-kasl-comment-form="reply"]')
      .getByRole('textbox', { name: /^댓글 \(/ });
    await reply.fill('쓰던 답글');
    await back();
    await expect(leaving).toHaveCount(1);
    await expect(leaving).toContainText('댓글 입력란에 작성한 내용이 삭제됩니다.');
    await expectNoViolations(page);
    await page.keyboard.press('Escape');
    await expect(leaving).toHaveCount(0);
    await expect(reply).toBeFocused();
    await expect(reply).toHaveValue('쓰던 답글');
    await expect(body).toHaveValue('쓰던 댓글');

    // 답글 폼만 닫는다: 쓰던 답글이 있으므로 먼저 묻는다
    await page.keyboard.press('Escape');
    await leaving.getByRole('button', { name: '삭제하고 닫기' }).click();
    await register(await fillGuest(writeForm(page), '떠나는 방문자', '등록할 댓글')).click();
    await expect(article(page, '떠나는 방문자')).toBeFocused();
    await back();
    await expect(page).toHaveURL(/\/example-posts$/);
    await expect(leaving).toHaveCount(0);
  });

  test('고치던 댓글이 있으면 떠나기 전에 묻고, 처음 글로 되돌리면 묻지 않는다', async ({
    page,
  }) => {
    await openPost(page);
    await article(page, '지나가던 방문자')
      .getByRole('button', { name: '지나가던 방문자의 댓글 수정' })
      .click();
    const edited = page
      .locator('[data-kasl-comment-edit]')
      .getByRole('textbox', { name: /^댓글 \(/ });
    const original = await edited.inputValue();
    await edited.fill('고치던 글');
    const menu = mainNav(page).getByRole('link', { name: '인사말' });
    await menu.click();
    const leaving = page.getByRole('alertdialog');
    await expect(leaving).toContainText('아직 저장하지 않은 댓글 수정이 있습니다.');
    await leaving.getByRole('button', { name: '계속 작성' }).click();
    await expect(edited).toHaveValue('고치던 글');

    await edited.fill(original);
    await menu.click();
    await expect(h1(page, '재단 소개')).toBeFocused();
  });

  test('비밀번호로 고치고 지운다. 틀린 비밀번호는 글로 알린다', async ({ page }) => {
    await openPost(page);
    const first = article(page, '지나가던 방문자');
    const editButton = first.getByRole('button', { name: '지나가던 방문자의 댓글 수정' });
    await editButton.click();
    await expect(editButton).toHaveAttribute('aria-expanded', 'true');
    const edit = page.locator('[data-kasl-comment-edit]');
    await field(edit, /^댓글을 작성할 때 정한 비밀번호/).fill('wrong-pass');
    await edit.getByRole('textbox', { name: /^댓글 \(/ }).fill('고친 댓글입니다.');
    await edit.getByRole('button', { name: '수정 내용 저장' }).click();
    await expect(edit.getByRole('alert')).toContainText('비밀번호가 맞지 않습니다');

    await field(edit, /^댓글을 작성할 때 정한 비밀번호/).fill('guest-pass');
    await edit.getByRole('button', { name: '수정 내용 저장' }).click();
    await expect(liveRegion(page)).toHaveText('댓글을 수정했습니다.');
    // 결과는 낭독기만이 아니라 화면에도 보인다
    await expect(comments(page).locator('[data-kasl-comment-result]')).toHaveText(
      '댓글을 수정했습니다.',
    );
    await expect(first).toContainText('고친 댓글입니다.');
    await expect(first).toContainText('수정됨');

    // 삭제 폼이 열리면 비밀번호 칸으로, 취소하면 [삭제]로 초점이 간다
    const deleteButton = first.getByRole('button', { name: '지나가던 방문자의 댓글 삭제' });
    await deleteButton.click();
    const remove = page.locator('[data-kasl-comment-delete]');
    await expect(field(remove, /^댓글을 작성할 때 정한 비밀번호/)).toBeFocused();
    await remove.getByRole('button', { name: '취소' }).click();
    await expect(deleteButton).toBeFocused();
    await deleteButton.click();
    await field(remove, /^댓글을 작성할 때 정한 비밀번호/).fill('guest-pass');
    await remove.getByRole('button', { name: '삭제', exact: true }).click();
    await expect(liveRegion(page)).toHaveText(
      '삭제했습니다. 법령에 따라 보존해야 하는 정보는 따로 보관하고, 보존 기간이 끝나면 파기합니다.',
    );
    await expect(comments(page).locator('[data-kasl-comment-result]')).toHaveText(
      '삭제했습니다. 법령에 따라 보존해야 하는 정보는 따로 보관하고, 보존 기간이 끝나면 파기합니다.',
    );
    await expect(comments(page).locator('[data-kasl-comment-result]')).toBeVisible();
    // 답글이 있어 자리만 남는다
    await expect(comments(page).getByText('삭제된 댓글입니다.')).toBeVisible();
  });

  test('보내는 동안과 거절된 뒤에도 초점이 문서 맨 위로 떨어지지 않는다', async ({ page }) => {
    // 보내는 동안의 화면을 볼 수 있게 응답을 붙잡아 둔다
    let release = () => {};
    let answer = Promise.resolve();
    const holdNext = () => {
      answer = new Promise((resolve) => {
        release = resolve;
      });
    };
    await page.route(/\/api\/public\/comments\/\d+\/(edit|delete-link)$/, async (route) => {
      await answer;
      await route.continue();
    });
    await openPost(page);
    const first = article(page, '지나가던 방문자');
    await first.getByRole('button', { name: '지나가던 방문자의 댓글 수정' }).click();
    const edit = page.locator('[data-kasl-comment-edit]');
    const password = field(edit, /^댓글을 작성할 때 정한 비밀번호/);
    const save = edit.getByRole('button', { name: '수정 내용 저장' });
    await password.fill('wrong-pass');
    await edit.getByRole('textbox', { name: /^댓글 \(/ }).fill('고친 댓글입니다.');

    holdNext();
    await save.focus();
    await page.keyboard.press('Enter');
    await expect(save).toHaveAttribute('aria-disabled', 'true');
    await expect(save).toBeFocused();
    release();
    await expect(edit.getByRole('alert')).toContainText('비밀번호가 맞지 않습니다');
    await expect(edit.locator(':focus')).toHaveCount(1);
    await edit.getByRole('button', { name: '취소' }).click();
    await page.getByRole('alertdialog').getByRole('button', { name: '삭제하고 닫기' }).click();

    await first.getByRole('button', { name: '지나가던 방문자의 댓글 삭제' }).click();
    const remove = page.locator('[data-kasl-comment-delete]');
    await remove.getByRole('button', { name: '비밀번호를 잊으셨나요?' }).click();
    await expect(
      remove.getByRole('link', { name: '개인정보 열람·삭제 요구하기 (새 창)' }),
    ).toHaveAttribute('href', '/privacy-request');
    await field(remove, /^댓글을 작성할 때 남긴 이메일/).fill('guest@example.com');
    const send = remove.getByRole('button', { name: '삭제 확인 링크 받기' });
    holdNext();
    await send.focus();
    await page.keyboard.press('Enter');
    await expect(send).toHaveAttribute('aria-disabled', 'true');
    await expect(send).toBeFocused();
    release();
    await expect(remove.getByRole('status')).toContainText('삭제 확인 링크를 보냈습니다');
    await expect(page.locator('body')).not.toBeFocused();
  });

  test('두 탭에서 같은 댓글을 고치다 먼저 저장한 쪽이 승인 대기가 되어도, 나중 탭의 수정 폼과 입력한 글이 남는다', async ({
    page,
    context,
  }) => {
    await openPost(page);
    const other = await context.newPage();
    await other.goto(POST);
    await present(other, '[data-kasl-comments] article');
    const write = async (tab: Page, body: string) => {
      await article(tab, '지나가던 방문자')
        .getByRole('button', { name: '지나가던 방문자의 댓글 수정' })
        .click();
      const edit = tab.locator('[data-kasl-comment-edit]');
      await field(edit, /^댓글을 작성할 때 정한 비밀번호/).fill('guest-pass');
      await edit.getByRole('textbox', { name: /^댓글 \(/ }).fill(body);
      return edit;
    };
    const early = await write(page, '광고 보러 오세요');
    const late = await write(other, '오래 쓴 글입니다.');
    await early.getByRole('button', { name: '수정 내용 저장' }).click();
    await expect(comments(page).locator('[data-kasl-comment-result]')).toBeVisible();

    await late.getByRole('button', { name: '수정 내용 저장' }).click();
    const reload = late.getByRole('button', { name: '최신 내용 다시 불러오기' });
    await expect(late.getByRole('alert')).toContainText('다른 곳에서 먼저 수정했습니다');
    await expect(other.locator('body')).not.toBeFocused();
    await reload.click();

    // 목록에서 사라졌어도 폼, 까닭, 쓰던 글이 남는다
    const body = late.getByRole('textbox', { name: /^댓글 \(/ });
    await expect(late.getByRole('alert')).toContainText(
      '지금은 목록에 표시되지 않고 이 탭에서는 저장할 수 없습니다',
    );
    await expect(body).toHaveValue('오래 쓴 글입니다.');
    await expect(body).toBeFocused();
    await expect(reload).toHaveCount(0);
    await expect(late.getByRole('button', { name: '수정 내용 저장' })).toHaveAttribute(
      'aria-disabled',
      'true',
    );
    await expectNoViolations(other);

    await late.getByRole('button', { name: '취소' }).click();
    await other.getByRole('alertdialog').getByRole('button', { name: '삭제하고 닫기' }).click();
    await expect(late).toHaveCount(0);
    await expect(comments(other).getByText('오래 쓴 글입니다.')).toHaveCount(0);
    await expect(other.locator('body')).not.toBeFocused();
    await other.close();
  });

  test('개인정보로 보이는 글을 등록하면 대화상자를 닫고 댓글 칸에서 경고하며, [그대로 보내기]를 눌러야 승인 대기로 받는다', async ({
    page,
  }) => {
    await openPost(page, { commentGuestReview: 'IMMEDIATE' });
    const form = writeForm(page);
    const dialog = await fillGuest(form, '전화 남기는 사람', '010-1234-5678로 연락 주세요');
    await register(dialog).click();
    // 고칠 수 있는 댓글 칸으로 초점이 가고, 경고가 그 칸의 설명으로 함께 읽힌다
    const body = form.getByRole('textbox', { name: /^댓글 \(/ });
    await expect(body).toBeFocused();
    await expect(body).toHaveAccessibleDescription(/개인정보로 보이는 글이 있습니다\(전화번호\)/);
    await expect(dialog).toHaveCount(0);
    await expectNoViolations(page);

    // 고치려고 다시 열면 적은 값이 남아 있다
    await form.getByRole('button', { name: '댓글 등록' }).click();
    await expect(field(dialog, /^닉네임/)).toHaveValue('전화 남기는 사람');
    await register(dialog).click();
    await expect(body).toBeFocused();

    await page.keyboard.press('Tab');
    await expect(form.getByRole('button', { name: '그대로 보내기' })).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(form.getByText('관리자가 확인한 뒤 다른 사람에게 공개됩니다.')).toBeFocused();
    await expect(dialog).toHaveCount(0);
  });

  test('공개된 댓글을 고칠 때도 개인정보 경고를 보이고, [그대로 저장]을 눌러야 승인 대기로 저장한다', async ({
    page,
  }) => {
    await openPost(page);
    const first = article(page, '지나가던 방문자');
    await first.getByRole('button', { name: '지나가던 방문자의 댓글 수정' }).click();
    const edit = page.locator('[data-kasl-comment-edit]');
    await field(edit, /^댓글을 작성할 때 정한 비밀번호/).fill('guest-pass');
    await edit.getByRole('textbox', { name: /^댓글 \(/ }).fill('연락은 010-1234-5678로 주세요.');
    await edit.getByRole('button', { name: '수정 내용 저장' }).click();

    // 첫 작성과 같은 경고: 무엇이 걸렸는지와 저장하면 승인 대기가 된다는 것을 초점을 받아 바로 읽고, 아직 저장하지 않았다
    const warning = edit.locator('[data-kasl-comment-personal]');
    const message = warning.getByText(/^개인정보로 보이는 글이 있습니다\(전화번호\)/);
    await expect(message).toBeFocused();
    await expect(message).toContainText(
      '승인 대기가 되어 관리자가 확인할 때까지 다른 사람에게 표시되지 않습니다',
    );
    // 다음 Tab이 확인 버튼이다
    await page.keyboard.press('Tab');
    await expect(warning.getByRole('button', { name: '그대로 저장' })).toBeFocused();
    await expect(first).not.toContainText('010-1234-5678');
    await expectNoViolations(page);

    await page.keyboard.press('Enter');
    await expect(liveRegion(page)).toHaveText('수정한 댓글은 다시 확인한 뒤 공개됩니다.');
    await expect(edit).toHaveCount(0);
  });

  test('[답글]은 그 댓글 바로 뒤에 폼을 펼치고, Esc로 닫으면 [답글]로 돌아간다', async ({
    page,
  }) => {
    await openPost(page);
    const button = comments(page).getByRole('button', { name: '김회원의 댓글에 답글' });
    await button.click();
    const form = page.locator('form[data-kasl-comment-form="reply"]');
    await expect(form.getByRole('textbox', { name: /^댓글 \(/ })).toBeFocused();
    await page.keyboard.press('Escape');
    await expect(form).toHaveCount(0);
    await expect(button).toBeFocused();
  });

  test('쓰던 답글의 폼을 닫으려 하면 묻는다. 계속 작성하면 커서 자리까지 그대로이고, 지우면 하려던 일이 이어진다(키보드)', async ({
    page,
    browserName,
  }) => {
    await openPost(page);
    const button = (name: string) => comments(page).getByRole('button', { name });
    const mine = button('김회원의 댓글에 답글');
    const other = button('지나가던 방문자의 댓글에 답글');
    const form = page.locator('form[data-kasl-comment-form="reply"]');
    const reply = form.getByRole('textbox', { name: /^댓글 \(/ });
    const asked = page.getByRole('alertdialog');
    await mine.focus();
    await page.keyboard.press('Enter');
    await expect(reply).toBeFocused();
    await page.keyboard.type('reply draft');
    await page.keyboard.press('ArrowLeft');
    await page.keyboard.press('ArrowLeft');

    // Esc로 닫으려 하면 묻고, Enter면 [계속 작성]이다
    await page.keyboard.press('Escape');
    await expect(asked).toContainText(
      '아직 등록하지 않은 답글이 있습니다. 답글 작성을 닫으면 답글 입력란에 작성한 내용이 삭제됩니다.',
    );
    await expect(asked.getByRole('button', { name: '계속 작성' })).toBeFocused();
    await expectNoViolations(page);
    await page.keyboard.press('Enter');
    await expect(asked).toHaveCount(0);
    await expect(reply).toBeFocused();
    await page.keyboard.type('-');
    await expect(reply).toHaveValue('reply dra-ft');

    // 신고하고 돌아와도 답글은 그대로다
    await button('김회원의 댓글 신고').click();
    await page.keyboard.press('Escape');
    await expect(button('김회원의 댓글 신고')).toBeFocused();
    await expect(reply).toHaveValue('reply dra-ft');

    // 다른 댓글의 [답글]: 지우기로 하면 그 폼이 바로 열린다
    await other.focus();
    await page.keyboard.press('Enter');
    await page.keyboard.press('Tab');
    await expect(asked.getByRole('button', { name: '삭제하고 닫기' })).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(asked).toHaveCount(0);
    await expect(other).toHaveAttribute('aria-expanded', 'true');
    await expect(mine).toHaveAttribute('aria-expanded', 'false');
    await expect(reply).toBeFocused();
    await expect(reply).toHaveValue('');

    // 조합 중의 Esc는 입력기의 것이다. 조합을 흉내 내는 길은 Chromium에만 있다
    if (browserName === 'chromium') {
      const cdp = await page.context().newCDPSession(page);
      await cdp.send('Input.imeSetComposition', { text: '한', selectionStart: 1, selectionEnd: 1 });
      await cdp.send('Input.dispatchKeyEvent', {
        type: 'rawKeyDown',
        key: 'Escape',
        code: 'Escape',
        windowsVirtualKeyCode: 229,
      });
      await expect(asked).toHaveCount(0);
      await cdp.send('Input.insertText', { text: '한' });
      await expect(reply).toHaveValue('한');
    } else {
      await reply.fill('한');
    }

    await form.getByRole('button', { name: '취소' }).click();
    await asked.getByRole('button', { name: '삭제하고 닫기' }).click();
    await expect(form).toHaveCount(0);
    await expect(other).toBeFocused();
  });

  test('비회원 대화상자에서 한글을 조합하는 중의 Esc는 대화상자를 닫지 않는다', async ({
    page,
    browserName,
  }) => {
    await openPost(page);
    const dialog = await openGuest(writeForm(page), '댓글입니다.');
    const nickname = field(dialog, /^닉네임/);
    await nickname.focus();
    // 엔진마다 조합 중의 키를 알리는 값이 다르다: 표준(isComposing)과 Safari가 조합을 끝낸 뒤 보내는 값(keyCode 229)
    for (const init of [{ isComposing: true }, { keyCode: 229 }]) {
      await nickname.dispatchEvent('keydown', {
        key: 'Escape',
        bubbles: true,
        cancelable: true,
        ...init,
      });
      await expect(dialog).toBeVisible();
    }
    if (browserName === 'chromium') {
      const cdp = await page.context().newCDPSession(page);
      await cdp.send('Input.imeSetComposition', { text: '홍', selectionStart: 1, selectionEnd: 1 });
      await cdp.send('Input.dispatchKeyEvent', {
        type: 'rawKeyDown',
        key: 'Escape',
        code: 'Escape',
        windowsVirtualKeyCode: 229,
      });
      await expect(dialog).toBeVisible();
      await cdp.send('Input.insertText', { text: '홍' });
      await expect(nickname).toHaveValue('홍');
    }
    await page.keyboard.press('Escape');
    await expect(dialog).toHaveCount(0);
  });

  test('금지어가 든 댓글은 바로 공개여도 승인 대기로 간다', async ({ page }) => {
    await openPost(page, { commentGuestReview: 'IMMEDIATE' });
    const form = writeForm(page);
    await register(await fillGuest(form, '광고하는 사람', '광고 보러 오세요')).click();
    await expect(form.getByText('관리자가 확인한 뒤 다른 사람에게 공개됩니다.')).toBeFocused();
  });

  test('댓글을 신고한다', async ({ page }) => {
    await openPost(page);
    const open = comments(page).getByRole('button', { name: '김회원의 댓글 신고' });
    await open.click();
    const report = page.getByRole('dialog', { name: '김회원의 댓글 신고' });
    await chooseOption(report.getByRole('combobox'), 'SPAM');
    await report.getByRole('button', { name: '신고하기' }).click();
    await expect(page.locator('[data-kasl-report-result]')).toContainText('신고를 접수했습니다');
    // [닫기]는 결과 안내 상자에서 떨어져 있다
    const result = await page.locator('[data-kasl-report-result]').boundingBox();
    const close = await report.getByRole('button', { name: '닫기' }).boundingBox();
    expect((close?.y ?? 0) - (result?.y ?? 0) - (result?.height ?? 0)).toBeGreaterThanOrEqual(8);
    await report.getByRole('button', { name: '닫기' }).click();
    await expect(report).toHaveCount(0);
    await expect(open).toBeFocused();
  });

  for (const theme of ['light', 'dark'] as const) {
    test(`국외 이전 안내(${theme}): 비회원의 권리침해 신고에 안내가 보여도 320px에서 넘치지 않고, 이메일 칸부터 키보드로 [신고하기]까지 간다`, async ({
      page,
    }) => {
      await chooseTheme(page, theme);
      await page.setViewportSize({ width: 320, height: 800 });
      await openPost(page, { reportTransfers: true });
      await comments(page).getByRole('button', { name: '김회원의 댓글 신고' }).click();
      const report = page.getByRole('dialog', { name: '김회원의 댓글 신고' });
      const notice = report.locator('[data-kasl-form-transfer]');
      await expect(notice).toHaveCount(0);
      await chooseOption(report.getByRole('combobox'), 'RIGHTS_INFRINGEMENT');
      await expect(notice).toContainText(
        '신고하신 분이 입력한 정보를 아래의 해외 업체에 보냅니다.',
      );
      await expect(notice.getByRole('heading', { level: 3 })).toHaveText(
        '개인정보의 국외 이전 안내',
      );
      // 동의는 이메일의 수집·이용 하나만 받는다
      await expect(report.getByRole('checkbox')).toHaveCount(1);
      await expectNoHorizontalScroll(page);
      expect(await smallTargets(page)).toEqual([]);
      await expectNoViolations(page);

      const email = report.getByRole('textbox', { name: /이메일/ });
      await email.fill('reporter@example.com');
      await page.keyboard.press('Tab');
      await expect(report.getByRole('checkbox')).toBeFocused();
      await page.keyboard.press('Space');
      await page.keyboard.press('Tab');
      await expect(report.getByRole('button', { name: '취소' })).toBeFocused();
      await page.keyboard.press('Tab');
      const submit = report.getByRole('button', { name: '신고하기' });
      await expect(submit).toBeFocused();
      await expect(submit).toBeInViewport();
      await page.keyboard.press('Enter');
      await expect(page.locator('[data-kasl-report-result]')).toContainText('신고를 접수했습니다');
    });
  }

  for (const theme of ['light', 'dark'] as const) {
    test(`정식 신고서의 안내(${theme}): 수집·이용과 국외 이전의 항목 이름이 값과 굵기로 구분되고, 320px에서 넘치지 않는다`, async ({
      page,
    }) => {
      await chooseTheme(page, theme);
      await page.setViewportSize({ width: 320, height: 800 });
      await openPost(page, { reportTransfers: true });
      await comments(page).getByRole('button', { name: '김회원의 댓글 신고' }).click();
      const report = page.getByRole('dialog', { name: '김회원의 댓글 신고' });
      await chooseOption(report.getByRole('combobox'), 'ILLEGAL_FILMING');
      await report.getByRole('checkbox', { name: /^허위영상물: 얼굴/ }).check();
      await report.getByRole('button', { name: '신고하기' }).click();
      await present(page, '[data-kasl-report-formal]');
      const notice = report.locator('[data-kasl-form-transfer]');
      await expect(notice).toContainText('이 신고서에 입력한 성명, 휴대폰 번호');
      // 동의는 신고서의 수집·이용 하나만 받는다
      await expect(report.getByRole('checkbox')).toHaveCount(1);
      const weights = (tag: 'dt' | 'dd') =>
        report
          .locator(tag)
          .evaluateAll((items) => [
            ...new Set(items.map((item) => getComputedStyle(item).fontWeight)),
          ]);
      expect(await weights('dt')).toEqual(['600']);
      expect(await weights('dd')).toEqual(['400']);
      await expectNoHorizontalScroll(page);
      await expectNoViolations(page);
    });
  }

  test('불법촬영물로 신고한 댓글은 새로 고치지 않아도 자리 문구로 바뀌고, 닫으면 그 자리가 초점을 받는다', async ({
    page,
  }) => {
    await openPost(page);
    await comments(page).getByRole('button', { name: '김회원의 댓글 신고' }).click();
    const report = page.getByRole('dialog', { name: '김회원의 댓글 신고' });
    await chooseOption(report.getByRole('combobox'), 'ILLEGAL_FILMING');
    await report.getByRole('checkbox', { name: /^허위영상물: 얼굴/ }).check();
    await report.getByRole('button', { name: '신고하기' }).click();
    const placeholder = comments(page).getByText(
      '사이트 운영자가 확인하는 동안 숨김 처리된 댓글입니다.',
      {
        exact: true,
      },
    );
    await expect(placeholder).toBeVisible();
    await report.getByRole('button', { name: '남기지 않고 닫기' }).click();
    await expect(report).toHaveCount(0);
    await expect(placeholder).toBeFocused();
  });
});

test.describe('댓글을 가리키는 링크', () => {
  test('메일과 내 댓글의 링크로 열면 그 댓글이 화면에 보이고 초점을 받는다', async ({ page }) => {
    // 글과 앞의 댓글에 가려 스크롤하지 않으면 보이지 않는 크기
    await page.setViewportSize({ width: 390, height: 500 });
    await openPost(page);
    const target = article(page, '김회원');
    await expect(target).not.toBeInViewport();
    const id = await target.getAttribute('id');
    expect(id).toMatch(/^comment-\d+$/);

    await page.goto('/about');
    await mounted(page);
    await page.goto(`${POST}#${id ?? ''}`);
    await expect(target).toBeFocused();
    await expect(target).toBeInViewport();
    await expectNoViolations(page);
  });

  test('지워졌거나 볼 수 없는 댓글이면 댓글 제목으로 가서 까닭을 알린다', async ({ page }) => {
    await open(page, `${POST}#comment-99999`);
    await expect(comments(page).getByRole('heading', { level: 2 })).toBeFocused();
    await expect(page.locator('[data-kasl-comment-linked="missing"]')).toContainText(
      '링크가 가리키는 댓글을 찾을 수 없습니다.',
    );
    await expect(liveRegion(page)).toContainText('링크가 가리키는 댓글을 찾을 수 없습니다.');
    await expectNoViolations(page);
  });

  test('회원만 쓰는 글의 로그인 안내를 누르면 로그인하고 보던 글의 그 댓글로 돌아온다', async ({
    page,
  }) => {
    // 이 글의 댓글을 회원만 쓰게 한 사이트의 응답
    await page.route(
      (url) => url.pathname === '/api/public/comments',
      async (route) => {
        const response = await route.fetch();
        const body = (await response.json()) as { policy: Record<string, unknown> };
        await route.fulfill({
          response,
          json: { ...body, policy: { ...body.policy, audience: 'MEMBERS' } },
        });
      },
    );
    await openPost(page);
    const id = (await article(page, '김회원').getAttribute('id')) ?? '';
    await page.goto('/about');
    await mounted(page);
    await page.goto(`${POST}#${id}`);
    await expect(article(page, '김회원')).toBeFocused();

    await comments(page).getByRole('link', { name: '로그인' }).click();
    await expect(main(page).getByText(/^로그인하면 보던 화면으로 돌아갑니다\.$/)).toBeVisible();
    await expect(main(page).getByRole('heading', { level: 1 })).toBeFocused();
    await field(main(page), /^이메일/).fill(MEMBER.email);
    await field(main(page), /^비밀번호 \(/).fill(MEMBER.password);
    await main(page).getByRole('button', { name: '로그인', exact: true }).click();
    await expect(page).toHaveURL(new RegExp(`${POST}#${id}$`));
    await expect(article(page, '김회원')).toBeFocused();
  });

  test('로그인이 필요한 글이면 로그인하고 그 댓글로 돌아온다', async ({ page }) => {
    await open(page, `/member/login?next=${encodeURIComponent('/member-posts/5')}`);
    await field(main(page), /^이메일/).fill(MEMBER.email);
    await field(main(page), /^비밀번호 \(/).fill(MEMBER.password);
    await main(page).getByRole('button', { name: '로그인', exact: true }).click();
    await expect(page).toHaveURL(/\/member-posts\/5$/);
    await writeForm(page)
      .getByRole('textbox', { name: /^댓글 \(/ })
      .fill('돌아올 댓글');
    await writeForm(page).getByRole('button', { name: '등록' }).click();
    const own = comments(page).locator('article').filter({ hasText: '돌아올 댓글' });
    await expect(own).toBeFocused();
    const id = (await own.getAttribute('id')) ?? '';

    await page.goto('/member/me');
    await mounted(page);
    await main(page).getByRole('button', { name: '로그아웃', exact: true }).click();
    await expect(main(page).getByRole('button', { name: '로그아웃', exact: true })).toHaveCount(0);
    await page.goto(`/member-posts/5#${id}`);
    await expect(page).toHaveURL(/\/member\/login\?next=/);
    await field(main(page), /^이메일/).fill(MEMBER.email);
    await field(main(page), /^비밀번호 \(/).fill(MEMBER.password);
    await main(page).getByRole('button', { name: '로그인', exact: true }).click();
    await expect(page).toHaveURL(new RegExp(`/member-posts/5#${id}$`));
    await expect(own).toBeFocused();
    await expect(own).toBeInViewport();
  });
});

test.describe('관리자가 닫은 글', () => {
  test('새 댓글만 막은 글은 댓글을 그대로 보이고, 폼 대신 관리자가 막았다는 안내를 보인다', async ({
    page,
  }) => {
    await openPost(page, { commentClosed: { type: 'example-post', id: 1, mode: 'NEW_ONLY' } });
    await expect(article(page, '지나가던 방문자')).toBeVisible();
    await expect(
      comments(page).getByText(
        '관리자가 이 글에 댓글을 작성할 수 없도록 설정했습니다. 이미 달린 댓글은 그대로 볼 수 있습니다.',
      ),
    ).toBeVisible();
    await expect(writeForm(page)).toHaveCount(0);
    await expect(comments(page).getByRole('button', { name: /답글$/ })).toHaveCount(0);
    await expectNoViolations(page);
  });

  test('기존 댓글도 숨긴 글은 목록 없이 숨겼다는 안내만 보이고, 좁은 화면에서도 밀리지 않는다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await open(page, POST, { commentClosed: { type: 'example-post', id: 1, mode: 'HIDE_ALL' } });
    await present(page, '[data-kasl-comments="hidden"]');
    await expect(
      comments(page).getByText(
        '관리자가 이 글의 댓글을 숨기고, 댓글을 작성할 수 없도록 설정했습니다.',
      ),
    ).toBeVisible();
    await expect(comments(page).locator('article')).toHaveCount(0);
    await expect(writeForm(page)).toHaveCount(0);
    await expectNoHorizontalScroll(page);
    await expectNoViolations(page);
  });

  test('새 댓글을 쓰는 사이 관리자가 닫거나 숨기면 쓴 글과 커서 자리가 남고 까닭을 알리며, 다시 열면 이어서 등록한다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    let policy: Record<string, unknown> = {};
    await page.route(
      (url) => url.pathname === '/api/public/comments',
      async (route) => {
        const response = await route.fetch();
        const body = (await response.json()) as { policy: Record<string, unknown> };
        await route.fulfill({
          response,
          json: { ...body, policy: { ...body.policy, ...policy } },
        });
      },
    );
    await openPost(page);
    const body = writeForm(page).getByRole('textbox', { name: /^댓글 \(/ });
    await body.fill('쓰던 댓글');
    await body.press('ArrowLeft');
    const caret = () => body.evaluate((area: HTMLTextAreaElement) => area.selectionStart);
    const before = await caret();
    // 다른 창에 다녀오면 목록을 새로 받는다
    const comeBack = async () => {
      const answered = page.waitForResponse(
        (response) => new URL(response.url()).pathname === '/api/public/comments',
      );
      await page.evaluate(() => {
        window.dispatchEvent(new Event('visibilitychange'));
      });
      await answered;
    };
    const alert = page.locator('[data-kasl-comment-blocked]');

    for (const [closedMode, reason] of [
      ['NEW_ONLY', '관리자가 이 글에 댓글을 작성할 수 없도록 설정했습니다.'],
      ['HIDE_ALL', '관리자가 이 글의 댓글을 숨기고, 댓글을 작성할 수 없도록 설정했습니다.'],
    ] as const) {
      policy = { closed: true, closedMode };
      await comeBack();
      await expect(alert).toContainText(reason);
      await expect(alert).toContainText('필요한 내용을 복사해 주세요.');
      await expect(body).toHaveValue('쓰던 댓글');
      await expect(body).toBeFocused();
      expect(await caret()).toBe(before);
      await expectNoHorizontalScroll(page);
      await expectNoViolations(page);
    }

    policy = {};
    await comeBack();
    await expect(alert).toHaveCount(0);
    await expect(body).toBeFocused();
    await expect(body).toHaveValue('쓰던 댓글');
    await writeForm(page).getByRole('button', { name: '댓글 등록' }).click();
    await expect(guestDialog(page)).toBeVisible();
  });

  for (const kind of ['답글', '수정'] as const) {
    test(`${kind}을 쓰는 사이 관리자가 기존 댓글도 숨기면 어느 댓글의 것인지와 함께 쓴 글과 초점이 남고, 다시 열면 이어서 쓴다`, async ({
      page,
    }) => {
      await page.setViewportSize({ width: 320, height: 800 });
      let hidden = false;
      await page.route(
        (url) => url.pathname === '/api/public/comments',
        async (route) => {
          const response = await route.fetch();
          const body = (await response.json()) as { policy: Record<string, unknown> };
          await route.fulfill({
            response,
            json: hidden
              ? {
                  ...body,
                  items: [],
                  total: 0,
                  policy: { ...body.policy, closed: true, closedMode: 'HIDE_ALL' },
                }
              : body,
          });
        },
      );
      const comeBack = async () => {
        const answered = page.waitForResponse(
          (response) => new URL(response.url()).pathname === '/api/public/comments',
        );
        await page.evaluate(() => {
          window.dispatchEvent(new Event('visibilitychange'));
        });
        await answered;
      };
      await openPost(page);
      const name =
        kind === '답글' ? '지나가던 방문자의 댓글에 답글' : '지나가던 방문자의 댓글 수정';
      await comments(page).getByRole('button', { name }).click();
      const form = page.locator(
        kind === '답글' ? 'form[data-kasl-comment-form="reply"]' : 'form[data-kasl-comment-edit]',
      );
      const box = form.getByRole('textbox', { name: /^댓글 \(/ });
      await box.fill('쓰던 글입니다.');
      await box.press('ArrowLeft');
      const caret = () => box.evaluate((area: HTMLTextAreaElement) => area.selectionStart);
      const before = await caret();

      hidden = true;
      await comeBack();
      const note = comments(page).locator('[data-kasl-comment-unlisted]');
      await expect(note).toContainText('그 댓글은 지금 표시되지 않습니다.');
      if (kind === '답글') {
        await expect(note).toContainText('지나가던 방문자의 댓글(');
        await expect(form.getByRole('alert')).toContainText(
          '관리자가 이 글의 댓글을 숨기고, 댓글을 작성할 수 없도록 설정했습니다.',
        );
        await expect(form.getByRole('alert')).toContainText('필요한 내용을 복사해 주세요.');
      } else {
        await expect(note).toContainText('지금도 저장할 수 있습니다.');
      }
      await expect(comments(page).locator('article')).toHaveCount(0);
      await expect(box).toHaveValue('쓰던 글입니다.');
      await expect(box).toBeFocused();
      expect(await caret()).toBe(before);
      await expectNoHorizontalScroll(page);
      await expectNoViolations(page);

      hidden = false;
      await comeBack();
      await expect(note).toHaveCount(0);
      await expect(comments(page).locator('article').first()).toBeVisible();
      await expect(box).toHaveValue('쓰던 글입니다.');
      await expect(box).toBeFocused();
      expect(await caret()).toBe(before);
    });
  }

  test('비회원이 비밀번호로 연 가린 댓글을 고치는 사이 관리자가 기존 댓글도 숨기면 고친 글과 초점이 남고, 본문은 보이지 않는다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    let hidden = false;
    await page.route(
      (url) => url.pathname === '/api/public/comments',
      async (route) => {
        const response = await route.fetch();
        const body = (await response.json()) as {
          items: Record<string, unknown>[];
          policy: Record<string, unknown>;
        };
        await route.fulfill({
          response,
          json: hidden
            ? {
                ...body,
                items: [],
                total: 0,
                policy: { ...body.policy, closed: true, closedMode: 'HIDE_ALL' },
              }
            : {
                ...body,
                items: body.items.map((item, index) =>
                  index === 0
                    ? {
                        ...item,
                        state: 'HIDDEN',
                        body: null,
                        author: { kind: 'GUEST', name: null },
                      }
                    : item,
                ),
              },
        });
      },
    );
    await page.route(/\/api\/public\/comments\/\d+\/own$/, (route) =>
      route.fulfill({
        json: {
          id: 1,
          body: '가려진 본문',
          state: 'HIDDEN',
          version: 1,
          exposureHidden: { found: [], authorEditedAt: null },
        },
      }),
    );
    const comeBack = async () => {
      const answered = page.waitForResponse(
        (response) => new URL(response.url()).pathname === '/api/public/comments',
      );
      await page.evaluate(() => {
        window.dispatchEvent(new Event('visibilitychange'));
      });
      await answered;
    };
    await openPost(page);
    const opener = comments(page).getByRole('button', {
      name: '내가 작성한 댓글이면 비밀번호로 열기',
    });
    await opener.click();
    const place = comments(page).locator('[data-kasl-comment-guest-hidden]');
    await field(place, /비밀번호/).fill('guest-pass');
    await place.getByRole('button', { name: '열기', exact: true }).click();
    const box = page.locator('form[data-kasl-comment-edit]').getByRole('textbox', {
      name: /^댓글 \(/,
    });
    await box.fill('고치던 글입니다.');
    await expect(place).toContainText('가려진 본문');

    hidden = true;
    await comeBack();
    const note = comments(page).locator('[data-kasl-comment-unlisted]');
    await expect(note).toContainText('지금도 저장할 수 있습니다.');
    await expect(place).not.toContainText('가려진 본문');
    await expect(opener).toHaveCount(0);
    await expect(box).toHaveValue('고치던 글입니다.');
    await expect(box).toBeFocused();
    await expectNoHorizontalScroll(page);
    await expectNoViolations(page);

    hidden = false;
    await comeBack();
    await expect(note).toHaveCount(0);
    await expect(opener).toBeVisible();
    await expect(box).toHaveValue('고치던 글입니다.');
    await expect(box).toBeFocused();
  });

  test('비회원이 쓰는 사이 회원만 쓰는 글이 되면 거절된 자리에서 새 창으로 로그인하고 돌아와 그대로 등록한다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    let membersOnly = false;
    await page.route(
      (url) => url.pathname === '/api/public/comments',
      async (route) => {
        if (membersOnly && route.request().method() === 'POST') {
          await route.fulfill({
            status: 403,
            contentType: 'application/problem+json',
            json: {
              status: 403,
              code: 'comment-audience',
              detail: '이 글에는 회원만 댓글을 작성할 수 있습니다. 로그인해 주세요.',
            },
          });
          return;
        }
        const response = await route.fetch();
        const body = (await response.json()) as { policy: Record<string, unknown> };
        await route.fulfill({
          response,
          json: membersOnly ? { ...body, policy: { ...body.policy, audience: 'MEMBERS' } } : body,
        });
      },
    );
    await openPost(page);
    const text = '비회원이 쓰던 댓글입니다.';
    const dialog = await fillGuest(writeForm(page), '지나가던 손님', text);
    membersOnly = true;
    await register(dialog).click();
    await expect(dialog).toHaveCount(0);
    const blocked = writeForm(page).locator('[data-kasl-comment-blocked]');
    await expect(blocked).toContainText('이 글에는 회원만 댓글을 작성할 수 있습니다.');
    await expect(blocked).toContainText('이 화면으로 돌아와 [댓글 등록]을 눌러 주세요.');
    const body = writeForm(page).getByRole('textbox', { name: /^댓글 \(/ });
    await expect(body).toHaveValue(text);
    await expect(body).toBeFocused();
    await expectNoHorizontalScroll(page);
    await expectNoViolations(page);

    const opened = page.waitForEvent('popup');
    await blocked.getByRole('link', { name: /^로그인/ }).click();
    const login = await opened;
    await mounted(login);
    await field(main(login), /^이메일/).fill(MEMBER.email);
    await field(main(login), /^비밀번호 \(/).fill(MEMBER.password);
    await main(login).getByRole('button', { name: '로그인', exact: true }).click();
    await expect(h1(login)).not.toHaveText('로그인');
    await login.close();
    await expect(blocked).toHaveCount(0);
    await expect(body).toHaveValue(text);
    await writeForm(page).getByRole('button', { name: '댓글 등록' }).click();
    await expect(comments(page).locator('article').filter({ hasText: text })).toContainText('회원');
  });
});

test.describe('다시 로그인한 회원이 누구인지 확인하지 못한 동안', () => {
  /** 회원의 댓글 목록에 어떻게 답할지: 그대로, 붙잡아 둠, 500, 다른 회원의 목록 */
  type Mode = 'pass' | 'hold' | 'fail' | 'other';

  async function loginAndOpen(page: Page) {
    const state: { mode: Mode; release: () => void } = { mode: 'pass', release: () => undefined };
    await page.route(
      (url) => url.pathname === '/api/member/comments',
      async (route) => {
        if (route.request().method() !== 'GET') return route.fallback();
        if (state.mode === 'hold') {
          await new Promise<void>((resolve) => {
            state.release = resolve;
          });
        }
        if (state.mode === 'fail') {
          return route.fulfill({
            status: 500,
            contentType: 'application/problem+json',
            body: '{}',
          });
        }
        const response = await route.fetch();
        const body = (await response.json()) as { viewerId: number };
        return route.fulfill({
          response,
          json: state.mode === 'other' ? { ...body, viewerId: body.viewerId + 1 } : body,
        });
      },
    );
    await open(page, `/member/login?next=${encodeURIComponent(POST)}`);
    await field(main(page), /^이메일/).fill(MEMBER.email);
    await field(main(page), /^비밀번호 \(/).fill(MEMBER.password);
    await main(page).getByRole('button', { name: '로그인', exact: true }).click();
    await expect(page).toHaveURL(new RegExp(`${POST}$`));
    await present(page, '[data-kasl-comments] article');
    await expect(field(writeForm(page), /^닉네임/)).toHaveCount(0);
    return state;
  }

  /** 다른 탭에서 로그아웃하거나 로그인한 것을 이 탭이 안다 */
  async function hint(page: Page, present: boolean): Promise<void> {
    await page.evaluate((signedIn) => {
      if (signedIn) localStorage.setItem('kasl-member', '1');
      else localStorage.removeItem('kasl-member');
      window.dispatchEvent(new StorageEvent('storage', { key: 'kasl-member' }));
    }, present);
  }

  const concealed = (page: Page) => page.locator('[data-kasl-comment-concealed]');
  const newBox = (page: Page) => page.locator('form[data-kasl-comment-form="new"] textarea');
  const replyBox = (page: Page) => page.locator('form[data-kasl-comment-form="reply"] textarea');

  async function writeBoth(page: Page): Promise<void> {
    await newBox(page).fill('앞 회원이 쓰던 새 댓글');
    await comments(page).getByRole('button', { name: '지나가던 방문자의 댓글에 답글' }).click();
    await replyBox(page).fill('앞 회원이 쓰던 답글');
  }

  test('응답이 늦는 동안 새 댓글과 답글을 가리고, 같은 회원이면 글과 초점이 돌아온다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    const state = await loginAndOpen(page);
    await writeBoth(page);
    await hint(page, false);
    await expect(page.locator('[data-kasl-comment-signed-out]')).toHaveCount(2);

    state.mode = 'hold';
    await hint(page, true);
    await expect(newBox(page)).toBeHidden();
    await expect(replyBox(page)).toBeHidden();
    await expect(concealed(page)).toHaveCount(2);
    await expect(concealed(page).first()).toContainText('작성한 회원인지 확인하는 중입니다.');
    await expect(liveRegion(page)).toContainText('작성한 회원인지 확인하는 중입니다.');
    await expect(newBox(page)).toBeHidden();
    await expectNoHorizontalScroll(page);
    await expectNoViolations(page);

    state.mode = 'pass';
    state.release();
    await expect(replyBox(page)).toBeVisible();
    await expect(replyBox(page)).toHaveValue('앞 회원이 쓰던 답글');
    await expect(replyBox(page)).toBeFocused();
    await expect(newBox(page)).toHaveValue('앞 회원이 쓰던 새 댓글');
    await expect(concealed(page)).toHaveCount(0);
  });

  test('목록이 500이어도 가린 채로 두고, [다시 확인하기]에서 다른 회원이면 지운다', async ({
    page,
  }) => {
    const state = await loginAndOpen(page);
    await writeBoth(page);
    await hint(page, false);
    await expect(page.locator('[data-kasl-comment-signed-out]')).toHaveCount(2);
    state.mode = 'fail';
    await hint(page, true);
    await expect(concealed(page).first()).toContainText('작성한 회원인지 확인하지 못했습니다.');
    await expect(newBox(page)).toBeHidden();
    await expect(replyBox(page)).toBeHidden();
    await expectNoViolations(page);

    state.mode = 'other';
    await page.getByRole('button', { name: '다시 확인하기' }).first().click();
    await expect(comments(page).locator('[data-kasl-comment-result]')).toContainText(
      '앞서 로그인한 회원이 이 화면에서 작성하던 내용을 삭제했습니다.',
    );
    await expect(newBox(page)).toHaveValue('');
    await expect(replyBox(page)).toHaveCount(0);
  });

  for (const [name, next] of [
    ['같은 회원이면 이어서 적는다', 'pass'],
    ['다른 회원이면 지운다', 'other'],
  ] as const) {
    test(`적던 신고와 누구의 댓글인지도 가리고, ${name}`, async ({ page }) => {
      const state = await loginAndOpen(page);
      await comments(page).getByRole('button', { name: '지나가던 방문자의 댓글 신고' }).click();
      const dialog = page.getByRole('dialog');
      const detail = dialog.locator('textarea');
      await detail.fill('앞 회원이 적던 신고');
      await hint(page, false);
      await expect(page.locator('[data-site-member-link]').first()).toHaveText('로그인');
      state.mode = 'fail';
      await hint(page, true);
      await expect(detail).toBeHidden();
      await expect(dialog).not.toContainText('지나가던 방문자');
      await expect(concealed(page)).toContainText('작성한 회원인지 확인하지 못했습니다.');
      await expect(dialog.getByRole('button', { name: '닫기' })).toBeVisible();
      await expect(dialog).toBeFocused();
      await expectNoViolations(page);

      state.mode = next;
      await dialog.getByRole('button', { name: '다시 확인하기' }).click();
      if (next === 'pass') {
        await expect(detail).toBeVisible();
        await expect(detail).toHaveValue('앞 회원이 적던 신고');
        await expect(detail).toBeFocused();
        await expect(dialog).toContainText('지나가던 방문자의 댓글 신고');
      } else {
        await expect(dialog).toHaveCount(0);
        await expect(comments(page).locator('[data-kasl-comment-result]')).toContainText(
          '작성하던 내용을 삭제했습니다.',
        );
      }
    });
  }

  test('회원만 보는 글에서 답글을 쓰는 사이 로그인이 끝나도 답글이 남고, 다시 로그인하면 이어서 쓴다', async ({
    page,
  }) => {
    await open(page, `/member/login?next=${encodeURIComponent('/member-posts/5')}`);
    await field(main(page), /^이메일/).fill(MEMBER.email);
    await field(main(page), /^비밀번호 \(/).fill(MEMBER.password);
    await main(page).getByRole('button', { name: '로그인', exact: true }).click();
    await expect(page).toHaveURL(/\/member-posts\/5$/);
    await newBox(page).fill('답글을 받을 댓글');
    await writeForm(page).getByRole('button', { name: '등록' }).click();
    await expect(
      comments(page).locator('article').filter({ hasText: '답글을 받을 댓글' }),
    ).toBeFocused();
    await comments(page)
      .getByRole('button', { name: /댓글에 답글$/ })
      .first()
      .click();
    await replyBox(page).fill('쓰던 답글');
    let ended = true;
    await page.route(
      (url) => url.pathname === '/api/member/comments',
      (route) =>
        ended
          ? route.fulfill({
              status: 401,
              contentType: 'application/problem+json',
              json: { status: 401, code: 'unauthorized', detail: '로그인이 필요합니다.' },
            })
          : route.fallback(),
    );
    await page.evaluate(() => {
      window.dispatchEvent(new Event('visibilitychange'));
    });
    await expect(comments(page).locator('[data-kasl-comment-unlisted]')).toContainText(
      '작성하던 답글입니다.',
    );
    await expect(comments(page)).toHaveAttribute('data-kasl-comments', 'login');
    await expect(comments(page).locator('article')).toHaveCount(0);
    await expect(replyBox(page)).toHaveValue('쓰던 답글');
    await expect(replyBox(page)).toBeFocused();
    await expectNoViolations(page);

    ended = false;
    await hint(page, true);
    await expect(comments(page).locator('[data-kasl-comment-unlisted]')).toHaveCount(0);
    await expect(replyBox(page)).toHaveValue('쓰던 답글');
    await expect(replyBox(page)).toBeFocused();
  });
});

test.describe('회원 댓글과 답글 알림', () => {
  test('로그인한 회원은 닉네임·비밀번호 없이 쓰고 바로 공개된다', async ({ page }) => {
    await open(page, `/member/login?next=${encodeURIComponent(POST)}`);
    await field(main(page), /^이메일/).fill(MEMBER.email);
    await field(main(page), /^비밀번호 \(/).fill(MEMBER.password);
    await main(page).getByRole('button', { name: '로그인', exact: true }).click();
    await expect(page).toHaveURL(new RegExp(`${POST}$`));
    await present(page, '[data-kasl-comments] article');

    const form = writeForm(page);
    await expect(field(form, /^닉네임/)).toHaveCount(0);
    await form.getByRole('textbox', { name: /^댓글 \(/ }).fill('회원이 쓴 새 댓글');
    await form.getByRole('button', { name: '댓글 등록' }).click();
    await expect(guestDialog(page)).toHaveCount(0);
    await expect(liveRegion(page)).toHaveText('댓글을 등록했습니다.');
    await expect(
      comments(page).locator('article').filter({ hasText: '회원이 쓴 새 댓글' }),
    ).toBeVisible();

    // 쓰는 사이 세션이 끝나 401이면 쓴 글을 남기고 두 길을 알리며, 머리글도 로그인하지 않은 상태가 된다. 320px에서도 넘치지 않는다
    const url = '**/api/member/comments';
    await page.route(url, (route) =>
      route.request().method() === 'POST'
        ? route.fulfill({
            status: 401,
            contentType: 'application/problem+json',
            json: { status: 401, code: 'unauthorized', detail: '로그인이 필요합니다.' },
          })
        : route.fallback(),
    );
    const size = page.viewportSize();
    await page.setViewportSize({ width: 320, height: 800 });
    const area = form.getByRole('textbox', { name: /^댓글 \(/ });
    await area.fill('세션이 끝난 뒤에 등록하는 댓글');
    await form.getByRole('button', { name: '댓글 등록' }).click();
    const ended = form.locator('[data-kasl-comment-signed-out]');
    await expect(ended).toContainText('비회원으로 등록하려면 아래 [댓글 등록]을');
    await expect(area).toHaveValue('세션이 끝난 뒤에 등록하는 댓글');
    await expectNoHorizontalScroll(page);
    await expectNoViolations(page);
    if (size !== null) await page.setViewportSize(size);
    await expect(page.locator('[data-site-member-link]').first()).toHaveText('로그인');
    await expect(page.locator('[data-site-member-countdown]')).toHaveCount(0);
    await page.unroute(url);
    // 새 창에서 다시 로그인하고 돌아오면 이어서 회원으로 등록한다
    await page.evaluate(() => {
      localStorage.setItem('kasl-member', '1');
      window.dispatchEvent(new StorageEvent('storage', { key: 'kasl-member' }));
    });
    await expect(ended).toHaveCount(0);
    await form.getByRole('button', { name: '댓글 등록' }).click();
    // 쓰던 칸에도 같은 글이 있으므로 등록된 댓글을 찾는다. 등록이 끝나면 초점이 그 댓글로 간다: 그 뒤에 다음 일을 해야 초점을 빼앗기지 않는다
    const posted = comments(page)
      .locator('article')
      .filter({ hasText: '세션이 끝난 뒤에 등록하는 댓글' });
    await expect(posted).toBeVisible();
    await expect(posted).toBeFocused();

    // 이 댓글의 답글 알림만 키보드로 끄고 켠다. 초점은 버튼에 남고 글자가 상태를 말한다
    const own = comments(page).locator('article').filter({ hasText: '회원이 쓴 새 댓글' });
    const notice = own.locator('[data-kasl-comment-notice]');
    await expect(notice).toHaveText('김회원의 댓글 답글 알림 끄기');
    await notice.focus();
    await page.keyboard.press('Enter');
    await expect(notice).toHaveText('김회원의 댓글 답글 알림 켜기');
    await expect(notice).toBeFocused();
    await expect(liveRegion(page)).toHaveText('이 댓글의 답글 알림을 껐습니다.');
    // 결과가 그 댓글 안에도 보인다
    await expect(own.locator('[data-kasl-comment-notice-result]')).toHaveText(
      '이 댓글의 답글 알림을 껐습니다.',
    );
    await page.keyboard.press('Enter');
    await expect(notice).toHaveText('김회원의 댓글 답글 알림 끄기');

    // 내 정보에서 글과 댓글의 알림을 모두 끈다
    await page.goto('/member/me');
    await mounted(page);
    await openMeTab(page, '문의와 기록');
    const settings = page.locator('[data-kasl-comment-settings]');
    const toggle = settings.getByRole('checkbox', { name: /답글이 달리면 이메일로 알려 주기$/ });
    await expect(toggle).toBeChecked();
    await toggle.uncheck();
    await expect(liveRegion(page)).toHaveText('댓글 알림 설정을 저장했습니다.');
    await expect(settings.getByText('댓글 알림 설정을 저장했습니다.')).toBeVisible();
    await expect(toggle).not.toBeChecked();

    // 저장하지 못하면 체크가 되돌아가고 까닭이 그 자리에 보인다
    await page.route('**/api/member/comments/settings', (route) =>
      route.request().method() === 'PUT'
        ? route.fulfill({ status: 500, contentType: 'application/problem+json', body: '{}' })
        : route.continue(),
    );
    // check()는 누른 뒤 체크가 켜졌는지 확인하는데, 실패 응답이 빠르면 그 사이에 이미 되돌아가 있다(WebKit에서 실패).
    // 사용자처럼 누르기만 하고 결과(알림, 되돌아간 체크)를 본다
    await toggle.click();
    await expect(settings.getByRole('alert')).toHaveText(
      '처리하지 못했습니다. 잠시 뒤에 다시 시도해 주세요.',
    );
    await expect(settings.getByRole('alert')).toBeInViewport();
    await expect(toggle).not.toBeChecked();
    await page.unroute('**/api/member/comments/settings');

    // 모두 꺼 두었으면 댓글에는 버튼 대신 그 사실을 적는다
    await page.goto(POST);
    await expect(comments(page).locator('[data-kasl-comment-post-notice]')).toContainText(
      '내 정보에서 댓글 알림을 꺼 두어',
    );
    await expect(comments(page).locator('[data-kasl-comment-notice]')).toHaveCount(0);
  });

  test('내 댓글에 답글이 달리면 메일이 오고, 이메일의 링크로 그 댓글의 알림을 끈다', async ({
    page,
  }) => {
    await openPost(page, { commentGuestReview: 'IMMEDIATE' });
    await comments(page).getByRole('button', { name: '김회원의 댓글에 답글' }).click();
    const reply = page.locator('form[data-kasl-comment-form="reply"]');
    await register(await fillGuest(reply, '답하는 방문자', '회원님 댓글에 답합니다.')).click();
    await expect(liveRegion(page)).toHaveText('댓글을 등록했습니다.');

    await page.goto(await lastMailLink(page, MEMBER.email, '/comment-notice-off'));
    await expect(h1(page, '답글 알림 끄기')).toBeVisible();
    await main(page).getByRole('button', { name: '이 댓글의 답글 알림 끄기' }).click();
    await expect(main(page).getByText(/이 댓글의 답글 알림을 껐습니다/)).toBeVisible();
  });
});

test.describe('axe 접근성 검사 (위반 0건), 좁은 화면, 누르는 크기: 댓글', () => {
  for (const theme of ['light', 'dark'] as const satisfies readonly Theme[]) {
    test(`${theme} 테마: 댓글 목록, 쓰기 폼의 오류, 펼친 고치기 폼`, async ({ page }) => {
      await chooseTheme(page, theme);
      await openPost(page);
      await writeForm(page).getByRole('button', { name: '댓글 등록' }).click();
      await present(page, 'form[data-kasl-comment-form="new"] [aria-invalid="true"]');
      await expectNoViolations(page);
      // 비회원의 대화상자와 칸의 오류
      const dialog = await openGuest(writeForm(page), '코드 단계를 보는 댓글');
      await expectNoViolations(page);
      await register(dialog).click();
      await present(page, '[role="dialog"] [aria-invalid="true"]');
      await expectNoViolations(page);
      // 펼친 이메일·동의 칸
      await dialog.getByRole('button', { name: '이메일로 연락받기' }).click();
      await present(page, '[role="dialog"] input[type="email"]');
      await expectNoViolations(page);
      // 이메일의 인증 코드 단계와 틀린 코드의 오류
      await field(dialog, /^닉네임/).fill('검사 방문자');
      await field(dialog, /^비밀번호 \(/).fill('my-comment-pass-1');
      await field(dialog, /^비밀번호 확인/).fill('my-comment-pass-1');
      await field(dialog, /^이메일 \(선택\)/).fill('axe@example.com');
      await field(dialog, /^이메일 수집·이용에 동의합니다/).check();
      await register(dialog).click();
      await expect(codeHeading(page)).toBeFocused();
      await expectNoViolations(page);
      await guestDialog(page).getByRole('button', { name: '인증하고 등록' }).click();
      await expect(codeField(page)).toHaveAttribute('aria-invalid', 'true');
      await expectNoViolations(page);
      await guestDialog(page).getByRole('button', { name: '이전 단계로 돌아가기' }).click();
      await dialog.getByRole('button', { name: '취소' }).click();

      await article(page, '지나가던 방문자')
        .getByRole('button', { name: '지나가던 방문자의 댓글 수정' })
        .click();
      await present(page, '[data-kasl-comment-edit]');
      await expectNoViolations(page);
    });
  }

  test('좁은 화면에서 가로로 밀리지 않고, 댓글의 버튼은 누르기에 충분히 크다', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openPost(page);
    await expectNoHorizontalScroll(page);
    expect((await smallTargets(page)).filter((name) => name.includes('댓글'))).toEqual([]);
  });

  test('이메일의 인증 코드 단계도 320px 폭에서 가로로 밀리지 않고, 버튼 줄이 접혀 폼 밖으로 나가지 않는다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openPost(page);
    const form = writeForm(page);
    const dialog = await fillGuest(form, '좁은 화면', '좁은 화면에서 쓰는 댓글');
    await fillEmail(dialog, 'narrow@example.com');
    await register(dialog).click();
    await expect(codeHeading(page)).toBeFocused();
    // 아래의 [등록]까지 스크롤했어도 다음 단계는 제목부터 보인다
    await expect(dialog.getByRole('heading', { level: 2 })).toBeInViewport({ ratio: 1 });
    await expect(codeHeading(page)).toBeInViewport({ ratio: 1 });
    await expectNoHorizontalScroll(page);
    const names = ['시간 연장', '인증하고 등록', '코드 다시 받기', '이전 단계로 돌아가기'];
    const small = await smallTargets(page);
    const section = await boxOf(page, '[role="dialog"]');
    for (const name of names) {
      const box = await dialog.getByRole('button', { name, exact: true }).boundingBox();
      expect((box?.x ?? Infinity) + (box?.width ?? 0), name).toBeLessThanOrEqual(
        (section?.left ?? 0) + (section?.width ?? 0) + 0.5,
      );
      expect(
        small.filter((target) => target.includes(name)),
        name,
      ).toEqual([]);
    }
  });

  test('이메일의 링크로 여는 삭제·알림 끄기 화면은 다른 페이지와 제목 모양이 같고 위에 선이 없다', async ({
    page,
  }) => {
    const titleStyle = async (path: string) => {
      await open(page, path);
      return h1(page).evaluate((title) => {
        const { fontSize, fontWeight, lineHeight } = getComputedStyle(title);
        return { fontSize, fontWeight, lineHeight };
      });
    };
    const other = await titleStyle('/privacy-request');
    for (const path of LINK_PAGES) {
      expect(await titleStyle(path), path).toEqual(other);
      await expect(page.locator('[data-kasl-comment-link]')).toHaveCSS('border-top-width', '0px');
    }
  });

  test('이메일의 링크로 여는 화면은 접근성 위반이 없고 320px 폭에서 가로로 밀리지 않는다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    for (const path of LINK_PAGES) {
      await page.goto('/privacy-request');
      await page.goto(`${path}#sample-token`);
      await present(page, '[data-kasl-comment-link] button');
      await expectNoViolations(page);
      await expectNoHorizontalScroll(page);
    }
  });

  // 화면 키보드가 올라온 휴대폰(320×256은 1280×1024를 400%로 확대한 크기이기도 하다)과 글자를 두 배로 키운 화면
  for (const { name, height, fontSize } of [
    { name: '낮은 화면(320×256)', height: 256, fontSize: '100%' },
    { name: '글자를 두 배로 키운 좁은 화면', height: 800, fontSize: '200%' },
  ]) {
    test(`${name}에서도 비회원의 대화상자가 화면 안에서 스크롤되고, 모든 칸과 버튼에 Tab으로 닿으며 가로로 밀리지 않는다`, async ({
      page,
    }) => {
      await page.setViewportSize({ width: 320, height });
      await openPost(page);
      await page.evaluate((size) => {
        document.documentElement.style.fontSize = size;
      }, fontSize);
      const dialog = await openGuest(writeForm(page), '좁은 화면에서 쓰는 댓글');
      await dialog.getByRole('button', { name: '이메일로 연락받기' }).click();
      const sizes = await dialog.evaluate((panel) => {
        const { top, bottom } = panel.getBoundingClientRect();
        return {
          top,
          bottom,
          screen: window.innerHeight,
          scrollWidth: panel.scrollWidth,
          clientWidth: panel.clientWidth,
          scrolls: panel.scrollHeight > panel.clientHeight,
        };
      });
      expect(sizes.top).toBeGreaterThanOrEqual(0);
      expect(sizes.bottom).toBeLessThanOrEqual(sizes.screen);
      expect(sizes.scrollWidth).toBeLessThanOrEqual(sizes.clientWidth);
      expect(sizes.scrolls).toBe(true);
      await expectNoHorizontalScroll(page);

      await field(dialog, /^닉네임/).focus();
      const stops: string[] = [];
      for (let index = 0; index < 12; index += 1) {
        await expect(page.locator(':focus')).toBeInViewport({ ratio: 0.5 });
        stops.push(
          await page.evaluate(() => {
            const element = document.activeElement as HTMLInputElement;
            return element.name || element.textContent.trim();
          }),
        );
        await page.keyboard.press('Tab');
        if (await field(dialog, /^닉네임/).evaluate((input) => input === document.activeElement)) {
          break;
        }
      }
      expect(stops).toEqual([
        'nickname',
        'password',
        'passwordConfirm',
        'email',
        'emailConsent',
        'replyNotice',
        expect.stringContaining('이용약관 보기'),
        expect.stringContaining('개인정보 처리방침'),
        '취소',
        '등록',
      ]);
    });
  }
});

test.describe('경계 상태', () => {
  test('댓글 목록을 서버 오류로 읽지 못하면 구역을 숨기지 않고 알리며, [다시 시도]로 다시 부른다', async ({
    page,
  }) => {
    let fail = true;
    await page.route(
      (url) => url.pathname === '/api/public/comments',
      async (route) => {
        if (fail) await route.fulfill({ status: 500, json: { status: 500 } });
        else await route.continue();
      },
    );
    await open(page, POST);

    const section = page.locator('[data-kasl-comments="failed"]');
    await expect(section.getByRole('alert')).toContainText('댓글을 불러오지 못했습니다');
    await expectNoViolations(page);
    fail = false;
    await section.getByRole('button', { name: '다시 시도' }).click();
    await expect(comments(page).locator('article').first()).toBeVisible();
    await expect(page.locator('[data-kasl-comments="failed"]')).toHaveCount(0);
  });

  test('한국어가 아닌 화면에서도 공백 없는 긴 주소·이름이 휴대폰 폭을 넘지 않는다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 390, height: 800 });
    await page.route(
      (url) => url.pathname === '/api/public/comments',
      async (route) => {
        const response = await route.fetch();
        const json = (await response.json()) as {
          items: { body: string | null; author: { name: string | null } }[];
        };
        const first = json.items[0];
        if (first !== undefined) {
          first.body = `https://example.org/${'long-path-segment'.repeat(10)}`;
          first.author.name = 'A'.repeat(60);
        }
        await route.fulfill({ response, json });
      },
    );
    await openPost(page);
    // 영어판처럼 문서 언어를 바꾼다: 한국어 규칙(:lang(ko))이 걸리지 않을 때도 줄을 바꾸는지 본다
    await page.evaluate(() => {
      document.documentElement.lang = 'en';
    });
    await expectNoHorizontalScroll(page);
  });
});

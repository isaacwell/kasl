import { type Locator, type Page, expect, test } from '@playwright/test';
import { png } from '../helpers.ts';
import {
  type FakeWorldPatch,
  type Theme,
  chooseTheme,
  expectNoHorizontalScroll,
  expectNoViolations,
  h1,
  lastMailText,
  liveRegion,
  mailsTo,
  main,
  mainNav,
  mounted,
  open,
  openMeTab,
  present,
  smallTargets,
  tabTo,
  watch,
  world,
} from './helpers.ts';
import { chooseOption } from '../select-helpers.ts';

/*
 * 회원만 보는 글의 견본 (`/member-posts`와 글 쓰기 `/new`, 글 하나 `/:id`, 글 수정 `/:id/edit`)과 그 화면이 쓰는 회원 모듈의 부품:
 * 401이면 로그인 화면으로 보내기, 신고 부품, 회원의 본문 편집기와 이미지, 선택 패스키, 본인인증 상태.
 * 가짜 서버(`fake-member-more.ts`)의 처음 상태: 글 7건(가린 글 2, 지운 글 1, 탈퇴한 회원의 글 1), 견본 회원의 글은 1번이다.
 */

const SAMPLE = { email: 'member@example.com', password: 'Correct-Horse-Battery-1' };
/** 지어낸 주민등록번호 (개인정보 노출 경고) */
const RESIDENT = '900101-1234560';

const field = (scope: Page | Locator, name: RegExp) => scope.getByLabel(name);
/** 본문 편집기의 편집 영역. 편집기는 화면을 연 뒤에 불러온다 */
const body = (scope: Page | Locator) => scope.getByRole('textbox', { name: '내용', exact: true });
const editorTools = (page: Page) => main(page).getByRole('toolbar');
const posts = (page: Page) => page.locator('[data-site-member-posts] > li');
const result = (page: Page) => page.locator('[data-kasl-member-result], [data-kasl-report-result]');
const section = (page: Page, name: string | RegExp) => main(page).getByRole('region', { name });

async function login(page: Page, email = SAMPLE.email): Promise<void> {
  await field(main(page), /^이메일/).fill(email);
  await field(main(page), /^비밀번호 \(/).fill(SAMPLE.password);
  await main(page).getByRole('button', { name: '로그인', exact: true }).click();
}

/** 로그인한 회원으로 그 화면을 연다(로그인 화면을 거쳐 돌아온다) */
async function openAsMember(page: Page, path: string, patch: FakeWorldPatch = {}): Promise<void> {
  await open(page, `/member/login?next=${encodeURIComponent(path)}`, patch);
  await login(page);
  await expect(page).toHaveURL(new RegExp(`${path.replace(/[?]/g, '\\?')}$`));
  await expect(h1(page)).toBeFocused();
}

test.describe('회원만 보는 글', () => {
  test('로그인하지 않았으면 로그인 화면으로 보내고, 로그인하면 보던 화면으로 돌아온다', async ({
    page,
  }) => {
    const problems = watch(page);
    await world(page, { reset: true });
    // 첫 HTML에는 글의 내용이 없다(서버가 빈 HTML 템플릿만 내준다)
    const html = await (await page.request.get('/member-posts')).text();
    expect(html).not.toContain('첫 모임 후기');
    expect(html).toContain('<title>동호회 게시판 - KASL 데모</title>');

    await page.goto('/member-posts');
    await expect(h1(page, '로그인')).toBeFocused();
    await expect(page).toHaveURL(/\/member\/login\?next=%2Fmember-posts$/);
    await expect(main(page)).toContainText('로그인이 필요한 화면입니다.');
    await login(page);

    await expect(h1(page, '동호회 게시판')).toBeFocused();
    await expect(page).toHaveURL(/\/member-posts$/);
    await expect(posts(page)).toHaveCount(7);
    // 로그인 전의 401 말고는 콘솔 오류가 없다(로그인 화면의 hydration 오류 포함)
    expect(problems.errors.filter((error) => !error.includes('401'))).toEqual([]);
  });

  test('주 메뉴에서 들어가고, 가린 글·지운 글은 자리만 남기고 조치한 사실을 보인다', async ({
    page,
  }) => {
    await openAsMember(page, '/');
    await mainNav(page).getByRole('link', { name: '동호회 게시판' }).click();
    await expect(h1(page, '동호회 게시판')).toBeFocused();

    await expect(main(page)).toContainText('모두 7건.');
    const measures = page.locator('[data-site-member-post-measure]');
    await expect(measures.filter({ hasText: '숨김 처리된 게시물입니다.' })).toHaveCount(2);
    await expect(measures.filter({ hasText: '삭제된 게시물입니다' })).toHaveCount(1);
    // 조치한 글은 제목도 링크도 없다
    await expect(main(page).getByText('숨김 처리된 글')).toHaveCount(0);
    await expect(posts(page).filter({ hasText: '탈퇴한 회원이 남긴 글' })).toContainText(
      '탈퇴한 회원',
    );
    await expect(posts(page).filter({ hasText: '첫 모임 후기' })).toContainText('내 글');

    await page.goto('/member-posts/3');
    await expect(h1(page, '숨김 처리된 게시물입니다')).toBeVisible();
    await expect(main(page)).toContainText(
      '사이트 운영자가 확인하는 동안 이 게시물이 숨김 처리되었습니다.',
    );
    await expect(main(page)).not.toContainText('다른 사람이');
    await expect(page.locator('[data-kasl-report]')).toHaveCount(0);

    // 글쓴이에게는 다른 사람이 볼 수 없다는 것과 이의를 알릴 곳을 보인다
    await page.route('**/api/member/member-posts/1', async (route) => {
      const response = await route.fetch();
      const post = (await response.json()) as Record<string, unknown>;
      await route.fulfill({
        response,
        json: { ...post, title: null, renderedHtml: null, measure: 'BLOCKED' },
      });
    });
    await page.goto('/member-posts/1');
    await expect(h1(page, '숨김 처리된 게시물입니다')).toBeVisible();
    await expect(main(page)).toContainText(
      '사이트 운영자가 확인하는 동안 다른 사람이 이 게시물을 볼 수 없게 숨김 처리되었습니다.',
    );
    await expect(page.locator('[data-site-member-post-objection]')).toBeVisible();
  });

  test('가린 내 글은 목록에 제목과 가려진 사실이 함께 보이고, 상세에서 이의를 알릴 곳을 안내한다', async ({
    page,
  }) => {
    await openAsMember(page, '/member-posts', { memberPostBlocked: 1 });

    const own = posts(page).filter({ hasText: '내 글' });
    await expect(own).toContainText('첫 모임 후기');
    await expect(own).toContainText('숨김 처리된 게시물입니다.');
    // 다른 회원의 가린 글은 제목이 없다
    await expect(main(page).getByText('임시조치된 글')).toHaveCount(0);

    await own.getByRole('link', { name: '첫 모임 후기' }).click();
    await expect(h1(page, '숨김 처리된 게시물입니다')).toBeFocused();
    await expect(page.locator('[data-site-member-post-objection]')).toBeVisible();
  });

  test('남의 글을 신고한다: 불법촬영물 신고는 접수하면서 글이 바로 가려진다', async ({ page }) => {
    await openAsMember(page, '/member-posts/5');
    await expect(h1(page, '모임 장소 안내')).toBeVisible();
    await expect(main(page).getByRole('button', { name: '글 삭제' })).toHaveCount(0);

    // 신고는 대화상자로 한다(댓글 신고와 같다). 키보드로 열면 첫 칸이 초점을 받고, 적은 것이 없으면 Esc로 바로 닫힌다
    const open = main(page).getByRole('button', { name: '이 글 신고', exact: true });
    const report = page.getByRole('dialog', { name: '이 글 신고하기' });
    await expect(page.locator('[data-kasl-report]')).toHaveCount(0);
    await open.press('Enter');
    await expect(report.getByRole('combobox')).toBeFocused();
    await page.keyboard.press('Escape');
    await expect(report).toHaveCount(0);
    await expect(open).toBeFocused();
    await open.press('Enter');
    await report.getByRole('button', { name: '신고하기' }).click();
    await expect(report.getByRole('combobox')).toBeFocused();
    await chooseOption(report.getByRole('combobox'), 'ILLEGAL_FILMING');
    // 세부 사유(별지 서식의 다섯 칸)를 하나 이상 고른다
    await report
      .getByRole('checkbox', {
        name: /^불법촬영물: 성적 욕망이나 수치심을 일으킬 수 있는 몸을 찍히는/,
      })
      .check();
    await report.getByRole('button', { name: '신고하기' }).click();
    await expect(result(page)).toBeFocused();
    await expect(result(page)).toContainText('신고를 접수했습니다');
    // 접수 직후에만 정식 신고서를 이어서 받는다. 남기지 않고 닫아도 신고는 그대로다.
    // 뒤의 글은 다시 읽어 새로 고치지 않아도 임시조치 안내로 바뀐다
    await expect(page.locator('[data-site-member-post-measure]')).toBeVisible();
    const formalTitle = report.getByRole('heading', { name: '정식 신고·삭제요청서 (선택)' });
    await expect(formalTitle).toBeVisible();
    // 접수 안내 상자와 다음 단계의 제목이 붙어 보이지 않는다
    const noticeBox = await result(page).boundingBox();
    const titleBox = await formalTitle.boundingBox();
    expect(titleBox!.y - (noticeBox!.y + noticeBox!.height)).toBeGreaterThanOrEqual(24);
    // Esc는 다시 낼 수 없다고 먼저 묻는다
    await page.keyboard.press('Escape');
    const leaving = page.getByRole('alertdialog');
    await expect(leaving).toContainText('다시 제출할 수 없습니다');
    await expect(leaving.getByRole('button', { name: '계속 작성' })).toBeFocused();
    await expectNoViolations(page);
    // 한 번 더 누른 Esc는 묻는 대화상자만 닫는다
    await page.keyboard.press('Escape');
    await expect(leaving).toHaveCount(0);
    await expect(report).toBeVisible();
    await report.getByRole('button', { name: '남기지 않고 닫기' }).click();
    await expect(report).toHaveCount(0);
    // 신고 버튼이 글과 함께 사라져 새 제목이 초점을 받는다
    await expect(h1(page, '숨김 처리된 게시물입니다')).toBeFocused();

    await main(page).getByRole('link', { name: '동호회 게시판 목록으로' }).click();
    await expect(h1(page, '동호회 게시판')).toBeFocused();
    await expect(main(page).getByText('모임 장소 안내')).toHaveCount(0);
    await expect(
      page
        .locator('[data-site-member-post-measure]')
        .filter({ hasText: '숨김 처리된 게시물입니다.' }),
    ).toHaveCount(3);
  });

  test('개인정보 노출로 가려진 내 글을 "내가 쓴 글만 보기"에서 찾아 이유를 보고 고치러 간다', async ({
    page,
  }) => {
    await openAsMember(page, '/member-posts', { memberPostHidden: true });
    await expect(posts(page).filter({ hasText: '첫 모임 후기' })).toContainText(
      '숨김 처리된 글(수정 필요)',
    );

    await main(page).getByRole('link', { name: '내가 쓴 글만 보기' }).click();
    await expect(page).toHaveURL(/\/member-posts\?mine=1$/);
    const own = posts(page).filter({ hasText: '첫 모임 후기' });
    await expect(own).toContainText('숨김 처리된 글(수정 필요)');
    await expect(main(page).getByRole('link', { name: '모든 글 보기' })).toBeVisible();
    await expectNoViolations(page);

    // 가린 글의 댓글은 닫혀 있어(서버가 404) 부르지 않고 자리도 두지 않는다
    const commentCalls: string[] = [];
    page.on('request', (request) => {
      const { pathname } = new URL(request.url());
      if (pathname === '/api/member/comments') commentCalls.push(request.url());
    });
    await own.getByRole('link').click();
    await expect(h1(page, '첫 모임 후기')).toBeFocused();
    await expect(main(page)).toContainText('주민등록번호');
    await expect(main(page).getByRole('link', { name: '글 수정' })).toBeVisible();
    await expect(main(page).getByRole('heading', { name: /^댓글/ })).toHaveCount(0);
    // 가리지 않은 글로 옮기면 댓글을 부른다: 위에서 부르지 않은 것이 화면이 아직 오지 않아서가 아니다
    await page.goto('/member-posts/5');
    await expect(main(page).getByRole('heading', { name: '댓글 0개' })).toBeVisible();
    // 댓글의 제목은 조회하기 전에 먼저 보인다
    await expect
      .poll(() => commentCalls.filter((url) => url.includes('id=5')).length)
      .toBeGreaterThan(0);
    expect(commentCalls.filter((url) => !url.includes('id=5'))).toEqual([]);
  });

  test('관리자가 개인정보 노출로 숨긴 다른 회원의 글은 자리에 숨긴 사실만 보이고 제목, 글쓴이, 이유는 보이지 않는다', async ({
    page,
  }) => {
    await openAsMember(page, '/member-posts', { memberPostHidden: 5 });
    await expect(main(page).getByText('모임 장소 안내')).toHaveCount(0);
    // 신고로 임시조치한 글의 자리와 같은 문구다. 글쓴이가 오지 않아도 탈퇴한 회원의 글이라고 하지 않는다
    const place = posts(page).filter({ hasText: '숨김 처리된 게시물입니다.' });
    await expect(place).toHaveCount(3);
    await expect(place.filter({ hasText: '탈퇴한 회원' })).toHaveCount(0);
    await expectNoViolations(page);

    await page.goto('/member-posts/5');
    await expect(h1(page, '숨김 처리된 게시물입니다')).toBeVisible();
    await expect(page.locator('[data-site-member-post-measure]')).toHaveText(
      '사이트 관리자가 이 게시물을 숨겼습니다.',
    );
    await expect(main(page)).not.toContainText(/모임 장소 안내|개인정보|주민등록번호|신고/);
    await expect(page.locator('[data-kasl-comments]')).toHaveCount(0);
    await expectNoViolations(page);
  });

  test('동호회 게시판에 댓글을 쓰고 본다. 비회원은 그 댓글을 어느 주소로도 못 얻는다', async ({
    page,
    playwright,
    baseURL,
  }) => {
    await openAsMember(page, '/member-posts/5');
    await expect(h1(page, '모임 장소 안내')).toBeVisible();

    const comments = page.locator('[data-kasl-comments]');
    await expect(comments.getByRole('heading', { name: '댓글 0개' })).toBeVisible();
    // 로그인한 회원은 쓸 수 있으므로 "회원만 쓸 수 있다"는 안내를 보이지 않는다
    await expect(comments).not.toContainText('회원만 댓글을 작성할 수 있습니다.');
    // 회원만 보는 글에는 비회원 칸(닉네임·비밀번호)이 없다
    const form = comments.locator('form[data-kasl-comment-form="new"]');
    await expect(field(form, /^닉네임/)).toHaveCount(0);
    await form.getByRole('textbox', { name: /^댓글 \(/ }).fill('회원끼리만 보는 댓글입니다');
    await form.getByRole('button', { name: '등록' }).click();
    const written = comments.locator('article').filter({ hasText: '회원끼리만 보는 댓글입니다' });
    await expect(written).toBeFocused();
    await expect(written).toContainText('회원');

    // 로그인하지 않은 방문자: 공개 주소는 없는 글과 같은 404, 회원 영역은 401
    const guest = await playwright.request.newContext({ ...(baseURL ? { baseURL } : {}) });
    const query = 'type=member-post&id=5';
    const publicList = await guest.get(`/api/public/comments?${query}`);
    const missing = await guest.get('/api/public/comments?type=member-post&id=987654');
    const formToken = await guest.get(`/api/public/comments/form-token?${query}`);
    const memberList = await guest.get(`/api/member/comments?${query}`);
    expect([
      publicList.status(),
      missing.status(),
      formToken.status(),
      memberList.status(),
    ]).toEqual([404, 404, 404, 401]);
    expect(await publicList.text()).not.toContain('회원끼리만 보는 댓글입니다');
    await guest.dispose();
    // 로그인한 회원도 공개 주소로는 못 얻는다(공개 캐시에 실릴 길이 없다)
    expect((await page.request.get(`/api/public/comments?${query}`)).status()).toBe(404);
  });

  test('내 글에 댓글이 달리면 메일로 알리고, 글 화면에서 키보드로 끄고 켜며, 이메일의 링크로도 끈다', async ({
    page,
  }) => {
    // 다른 회원이 견본 회원의 글(1번)에 댓글을 쓴다
    await open(page, `/member/login?next=${encodeURIComponent('/member-posts/1')}`);
    await login(page, 'choi.new@example.com');
    const comments = page.locator('[data-kasl-comments]');
    const line = comments.locator('[data-kasl-comment-post-notice]');
    const form = comments.locator('form[data-kasl-comment-form="new"]');
    await form.getByRole('textbox', { name: /^댓글 \(/ }).fill('글 잘 읽었습니다');
    await form.getByRole('button', { name: '등록' }).click();
    await expect(comments.locator('article').filter({ hasText: '글 잘 읽었습니다' })).toBeFocused();
    // 글쓴이가 아닌 회원에게는 글의 알림 줄이 없다
    await expect(line).toHaveCount(0);
    expect(await mailsTo(page, SAMPLE.email)).toHaveLength(1);
    const text = await lastMailText(page, SAMPLE.email);
    const offLink = /(\/comment-post-notice-off#\S+)/.exec(text)?.[1] ?? '';
    expect(text).not.toContain('글 잘 읽었습니다');

    // 글쓴이: 상태 문장과 버튼
    await page.goto('/member/me');
    await mounted(page);
    await main(page).getByRole('button', { name: '로그아웃', exact: true }).click();
    await page.goto(`/member/login?next=${encodeURIComponent('/member-posts/1')}`);
    await mounted(page);
    await login(page);
    const button = line.getByRole('button');
    await expect(line).toContainText('내가 작성한 글입니다. 새 댓글이 등록되면 이메일로');
    await tabTo(page, button);
    await page.keyboard.press('Enter');
    await expect(button).toHaveText('이 글의 댓글 알림 켜기');
    await expect(button).toBeFocused();
    await expect(liveRegion(page)).toHaveText('이 글의 댓글 알림을 껐습니다.');
    await expectNoViolations(page);
    await page.keyboard.press('Enter');
    await expect(button).toHaveText('이 글의 댓글 알림 끄기');

    // 메일의 링크로 끈다
    await page.goto(offLink);
    await expect(h1(page, '댓글 알림 끄기')).toBeVisible();
    await main(page).getByRole('button', { name: '이 글의 댓글 알림 끄기' }).click();
    await expect(main(page).getByText(/이 글의 댓글 알림을 껐습니다/)).toBeFocused();
    await page.goto('/member-posts/1');
    await expect(button).toHaveText('이 글의 댓글 알림 켜기');
  });

  test('글 아래의 내 댓글을 키보드로 지운다: Enter 두 번으로는 지워지지 않고, 지우면 초점이 댓글 자리에 남는다', async ({
    page,
  }) => {
    await openAsMember(page, '/member-posts/5');
    const comments = page.locator('[data-kasl-comments]');
    const form = comments.locator('form[data-kasl-comment-form="new"]');
    await form.getByRole('textbox', { name: /^댓글 \(/ }).fill('여기서 지울 댓글입니다');
    await form.getByRole('button', { name: '등록' }).click();
    const own = comments.locator('article').filter({ hasText: '여기서 지울 댓글입니다' });
    await expect(own).toBeFocused();

    const remove = own.getByRole('button', { name: /댓글 삭제$/ });
    await tabTo(page, remove);
    await page.keyboard.press('Enter');
    const dialog = page.getByRole('alertdialog', { name: '댓글을 삭제할까요?' });
    await expect(dialog.getByRole('button')).toHaveText(['취소', '삭제']);
    await expect(dialog.getByRole('button', { name: '취소' })).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(dialog).toBeHidden();
    await expect(remove).toBeFocused();
    await expect(own).toBeVisible();

    await page.keyboard.press('Enter');
    await page.keyboard.press('Tab');
    await expect(dialog.getByRole('button', { name: '삭제', exact: true })).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(comments.locator('[data-kasl-comment-result]')).toContainText('삭제했습니다.');
    await expect(own).toHaveCount(0);
    expect(
      await page.evaluate(() => document.activeElement?.closest('[data-kasl-comments]') !== null),
    ).toBe(true);
  });

  test('내 정보의 "내가 작성한 댓글"에서 내 댓글을 보고 키보드로 지운다', async ({ page }) => {
    const problems = watch(page);
    await openAsMember(page, '/member-posts/5');
    const form = page.locator('[data-kasl-comments] form[data-kasl-comment-form="new"]');
    await form.getByRole('textbox', { name: /^댓글 \(/ }).fill('내 목록에서 지울 댓글입니다');
    await form.getByRole('button', { name: '등록' }).click();
    await expect(
      page
        .locator('[data-kasl-comments] article')
        .filter({ hasText: '내 목록에서 지울 댓글입니다' }),
    ).toBeFocused();

    await page.goto('/member/me');
    await mounted(page);
    await openMeTab(page, '문의와 기록');
    const mine = section(page, /^내가 작성한 댓글/);
    const item = mine.locator('[data-kasl-comment-mine-item]').filter({
      hasText: '내 목록에서 지울 댓글입니다',
    });
    // 글의 제목이 그 글로 가는 링크이고 상태를 글자로 보인다
    await expect(item.getByRole('link', { name: '모임 장소 안내' })).toHaveAttribute(
      'href',
      /\/member-posts\/5#comment-\d+$/,
    );
    await expect(item).toContainText('공개');

    const remove = item.getByRole('button', { name: /에 작성한 댓글 삭제$/ });
    await tabTo(page, remove);
    await page.keyboard.press('Enter');
    const dialog = page.getByRole('alertdialog', { name: '댓글을 삭제할까요?' });
    await expect(dialog).toBeVisible();
    // 처음 초점은 앞에 있는 [취소]다(위험한 [삭제]는 반대쪽 끝)
    await expect(dialog.getByRole('button', { name: '취소' })).toBeFocused();

    // 지우지 못하면 대화상자를 그대로 두고 까닭을 그 안에 보인다
    await page.route('**/api/member/comments/*', (route) =>
      route.request().method() === 'DELETE'
        ? route.fulfill({ status: 500, contentType: 'application/problem+json', body: '{}' })
        : route.continue(),
    );
    await dialog.getByRole('button', { name: '삭제', exact: true }).click();
    await expect(dialog.getByRole('alert')).toHaveText(
      '처리하지 못했습니다. 잠시 뒤에 다시 시도해 주세요.',
    );
    await expect(dialog.getByRole('alert')).toBeInViewport();
    await page.unroute('**/api/member/comments/*');

    await dialog.getByRole('button', { name: '삭제', exact: true }).focus();
    await page.keyboard.press('Enter');

    await expect(liveRegion(page)).toContainText(
      '삭제했습니다. 법령에 따라 보존해야 하는 정보는 따로 보관하고, 보존 기간이 끝나면 파기합니다.',
    );
    // 낭독기만이 아니라 화면에도 남는다
    await expect(mine.locator('[data-kasl-comment-result]')).toHaveText(
      '삭제했습니다. 법령에 따라 보존해야 하는 정보는 따로 보관하고, 보존 기간이 끝나면 파기합니다.',
    );
    await expect(mine.getByRole('heading', { name: /^내가 작성한 댓글/ })).toBeFocused();
    await expect(mine.getByText('내 목록에서 지울 댓글입니다')).toHaveCount(0);
    // 글에서도 사라졌다
    await page.goto('/member-posts/5');
    await mounted(page);
    // 불러오는 중 자리가 아니라 받은 목록을 본다
    await expect(page.locator('[data-kasl-comments=""] h2')).toBeVisible();
    await expect(page.locator('[data-kasl-comments]')).not.toContainText(
      '내 목록에서 지울 댓글입니다',
    );
    // 일부러 500으로 바꾼 삭제 한 번의 콘솔 오류만 있다
    expect(problems.errors.filter((error) => !error.includes('500'))).toEqual([]);
  });

  test('서버가 이 폼에 없는 칸의 오류를 주면 그 까닭을 폼 끝에 보인다', async ({ page }) => {
    await openAsMember(page, '/member-posts/new');
    const reason = '글의 분류를 선택해 주세요.';
    await page.route('**/api/member/member-posts', async (route) => {
      if (route.request().method() !== 'POST') return route.continue();
      await route.fulfill({
        status: 400,
        contentType: 'application/problem+json',
        json: {
          status: 400,
          code: 'validation',
          errors: [{ field: 'category', code: 'required', message: reason }],
        },
      });
    });
    const write = main(page);
    await field(write, /^제목( \(필수\))?$/).fill('분류가 없는 글');
    await body(write).fill('본문입니다.');
    await write.getByRole('button', { name: '글 등록' }).click();
    await expect(write.getByRole('alert')).toContainText(reason);
  });

  test('키보드로 글을 쓰고 지운다: 빈 칸의 오류, 올린 뒤의 초점, 삭제 확인', async ({ page }) => {
    const problems = watch(page);
    await openAsMember(page, '/member-posts');
    // 목록에는 입력란이 없고 [글 쓰기]가 글 쓰기 화면으로 간다
    await expect(main(page).getByRole('textbox')).toHaveCount(0);
    await tabTo(page, main(page).getByRole('link', { name: '글 쓰기' }));
    await page.keyboard.press('Enter');
    await expect(page).toHaveURL(/\/member-posts\/new$/);
    await expect(h1(page, '글 쓰기')).toBeFocused();
    // 관리자와 같은 편집기다. 회원 업로드를 켜지 않은 사이트에는 이미지 버튼이 없다
    await expect(body(main(page))).toBeVisible();
    await expect(editorTools(page).getByRole('button', { name: '표 추가' })).toHaveCount(1);
    await expect(
      editorTools(page).getByRole('button', { name: '이미지', exact: true }),
    ).toHaveCount(0);

    const write = main(page);
    // 글을 쓰기 전에 불법촬영물 게시는 처벌 대상이라는 안내를 보인다
    await expect(write.locator('[data-kasl-illegal-filming-notice]')).toContainText('처벌받을 수');
    await tabTo(page, write.getByRole('button', { name: '글 등록' }));
    await page.keyboard.press('Enter');
    await expect(field(write, /^제목( \(필수\))?$/)).toBeFocused();
    await expect(field(write, /^제목( \(필수\))?$/)).toHaveAccessibleDescription(
      '제목을 입력해 주세요.',
    );
    await expect(page.locator('[data-kasl-live]')).toContainText('오류가 2개 있습니다');
    // 비어 있는 본문의 이유도 그 칸에 함께 보인다
    await expect(write.locator('[data-kasl-member-body]')).toContainText(
      '내용 입력란이 비어 있습니다. 내용을 입력해 주세요.',
    );
    await page.keyboard.type('겨울 모임 안내');
    // 제목만 쓰고 등록하면 본문으로 초점이 가고 까닭을 읽어 준다
    await page.keyboard.press('Enter');
    await expect(body(write)).toBeFocused();
    await expect(page.locator('[data-kasl-live] [role="alert"]')).toContainText(
      '내용 입력란이 비어 있습니다.',
    );
    // 도구 모음은 탭 정지 하나다: 제목 → 도구 모음 → 편집 영역. 편집 영역에서는 Alt+F10으로 간다
    await field(write, /^제목( \(필수\))?$/).focus();
    await page.keyboard.press('Tab');
    await expect(editorTools(page).locator(':focus')).toHaveCount(1);
    await page.keyboard.press('Tab');
    await expect(body(write)).toBeFocused();
    await page.keyboard.type('12월 모임을 ');
    await page.keyboard.press('ControlOrMeta+B');
    await page.keyboard.type('엽니다.');
    await tabTo(page, write.getByRole('button', { name: '글 등록' }));
    await page.keyboard.press('Enter');

    await expect(h1(page, '겨울 모임 안내')).toBeFocused();
    await expect(liveRegion(page)).toContainText('글을 등록했습니다.');
    // 결과는 옮겨 간 화면의 안내 자리에도 보인다
    await expect(page.locator('[data-kasl-navigation-notice]')).toHaveText('글을 등록했습니다.');
    await expect(page.locator('[data-site-member-post]')).toContainText('12월 모임을 엽니다.');
    await expect(page.locator('[data-site-member-post] strong')).toHaveText('엽니다.');
    await expect(page.locator('[data-site-member-post]')).toContainText('김회원');
    // 내 글에는 신고 부품 대신 삭제가 있다
    await expect(page.locator('[data-kasl-report]')).toHaveCount(0);
    await expect(main(page).getByRole('button', { name: '이 글 신고', exact: true })).toHaveCount(
      0,
    );

    // 글쓴이는 글 수정 화면에서 제목과 내용을 고친다: 저장하면 글로 돌아가고 결과와 "수정됨"이 보인다
    await expect(page.locator('[data-site-member-post]')).not.toContainText('수정됨');
    await tabTo(page, main(page).getByRole('link', { name: '글 수정' }));
    await page.keyboard.press('Enter');
    await expect(page).toHaveURL(/\/member-posts\/\d+\/edit$/);
    await expect(h1(page, '글 수정')).toBeFocused();
    const edit = main(page);
    await expect(field(edit, /^제목( \(필수\))?$/)).toHaveValue('겨울 모임 안내');
    await field(edit, /^제목( \(필수\))?$/).fill('');
    await edit.getByRole('button', { name: '수정한 내용 저장' }).click();
    await expect(field(edit, /^제목( \(필수\))?$/)).toBeFocused();
    await expect(field(edit, /^제목( \(필수\))?$/)).toHaveAccessibleDescription(
      '제목을 입력해 주세요.',
    );
    await page.keyboard.type('겨울 모임 안내 (장소 변경)');
    await edit.getByRole('button', { name: '수정한 내용 저장' }).click();
    await expect(h1(page, '겨울 모임 안내 (장소 변경)')).toBeFocused();
    await expect(liveRegion(page)).toContainText('글을 수정했습니다.');
    await expect(page.locator('[data-kasl-navigation-notice]')).toHaveText('글을 수정했습니다.');
    await expect(page.locator('[data-site-member-post]')).toContainText('수정됨');
    // 고친 것이 없으면 [취소]는 묻지 않고 글로 돌아간다
    await main(page).getByRole('link', { name: '글 수정' }).click();
    await expect(field(edit, /^제목( \(필수\))?$/)).toBeVisible();
    await main(page).getByRole('link', { name: '취소' }).click();
    await expect(h1(page, '겨울 모임 안내 (장소 변경)')).toBeFocused();

    const deletes: string[] = [];
    page.on('request', (request) => {
      if (request.method() === 'DELETE') deletes.push(new URL(request.url()).pathname);
    });
    const remove = main(page).getByRole('button', { name: '글 삭제' });
    await tabTo(page, remove);
    await page.keyboard.press('Enter');
    const dialog = page.getByRole('alertdialog', { name: '글을 삭제할까요?' });
    await expect(dialog.getByRole('button', { name: '취소' })).toBeFocused();
    await expect(dialog).toHaveAccessibleDescription(
      '달린 댓글도 함께 지워지고 되돌릴 수 없습니다.',
    );
    // Enter를 두 번 눌러도 지워지지 않는다: 처음 초점이 [취소]라 닫히고 [글 삭제]로 돌아온다
    await page.keyboard.press('Enter');
    await expect(dialog).toBeHidden();
    await expect(remove).toBeFocused();
    await expect(h1(page, '겨울 모임 안내 (장소 변경)')).toBeVisible();
    expect(deletes).toEqual([]);

    // 지우지 못하면 대화상자를 열어 둔 채 까닭을 그 안에 보인다. 응답을 기다리는 동안 두 번 눌러도 요청은 한 번이다
    let answer: () => void = () => undefined;
    const held = new Promise<void>((resolve) => {
      answer = resolve;
    });
    await page.route('**/api/member/member-posts/*', async (route) => {
      if (route.request().method() !== 'DELETE') return route.continue();
      await held;
      return route.fulfill({
        status: 500,
        contentType: 'application/problem+json',
        body: '{}',
      });
    });
    await page.keyboard.press('Enter');
    await page.keyboard.press('Tab');
    const confirm = dialog.getByRole('button', { name: '삭제', exact: true });
    await expect(confirm).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(confirm).toHaveAttribute('aria-disabled', 'true');
    await page.keyboard.press('Enter');
    await page.keyboard.press('Escape');
    await expect(dialog).toBeVisible();
    answer();
    await expect(dialog.getByRole('alert')).toHaveText(
      '글을 삭제하지 못했습니다. 잠시 뒤에 다시 시도해 주세요.',
    );
    expect(deletes).toHaveLength(1);
    await expect(confirm).toBeFocused();
    await page.unroute('**/api/member/member-posts/*');
    await page.keyboard.press('Enter');

    await expect(h1(page, '동호회 게시판')).toBeFocused();
    await expect(liveRegion(page)).toContainText(
      '삭제했습니다. 법령에 따라 보존해야 하는 정보는 따로 보관하고, 보존 기간이 끝나면 파기합니다.',
    );
    await expect(page.locator('[data-kasl-navigation-notice]')).toContainText(
      '삭제했습니다. 법령에 따라 보존해야 하는 정보는 따로 보관하고, 보존 기간이 끝나면 파기합니다.',
    );
    await expect(main(page).getByText(/^겨울 모임 안내/)).toHaveCount(0);
    // 일부러 500으로 바꾼 삭제 한 번의 콘솔 오류만 있다
    expect(problems.errors.filter((error) => !error.includes('500'))).toEqual([]);
  });

  test('글에 주민등록번호로 보이는 값이 있으면 올리기 전에 경고한다: [수정]은 본문으로, [그대로 등록]이면 올린다', async ({
    page,
  }) => {
    const problems = watch(page);
    await openAsMember(page, '/member-posts/new');
    const write = main(page);
    await field(write, /^제목( \(필수\))?$/).fill('봉사 신청');
    // 형식만 맞춰 지어낸 번호다
    await body(write).fill(`신청자 주민등록번호 ${RESIDENT}`);
    await tabTo(page, write.getByRole('button', { name: '글 등록' }));
    await page.keyboard.press('Enter');

    // 경고 글에 초점이 가고, 값 자체는 다시 보이지 않는다. 다음 Tab은 [수정]이다
    const warning = write.locator('[data-kasl-exposure-warning]');
    await expect(warning.getByText('개인정보가 들어 있는 것 같습니다')).toBeFocused();
    await expect(warning).toContainText('본문: 주민등록번호 1건');
    await expect(warning).not.toContainText(RESIDENT);
    await page.keyboard.press('Tab');
    await expect(write.getByRole('button', { name: '수정' })).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(warning).toHaveCount(0);
    await expect(body(write)).toBeFocused();
    await expect(h1(page, '글 쓰기')).toBeVisible();

    await tabTo(page, write.getByRole('button', { name: '글 등록' }));
    await page.keyboard.press('Enter');
    await expect(warning).toBeVisible();
    await write.getByRole('button', { name: '그대로 등록' }).click();
    await expect(h1(page, '봉사 신청')).toBeFocused();
    await expect(liveRegion(page)).toContainText('글을 등록했습니다.');
    // 경고는 422 응답이라 브라우저가 자원 오류로 적는다(그 밖의 오류는 없어야 한다)
    expect(problems.errors.filter((error) => !error.includes('422'))).toEqual([]);
  });

  test('경고를 보고 아직 올리지 않은 글은 창을 새로 고칠 때 브라우저가 묻는다. 올린 뒤에는 묻지 않는다', async ({
    page,
  }) => {
    await openAsMember(page, '/member-posts/new');
    const write = main(page);
    await field(write, /^제목( \(필수\))?$/).fill('봉사 신청');
    await body(write).fill(`신청자 주민등록번호 ${RESIDENT}`);
    await write.getByRole('button', { name: '글 등록' }).click();
    const warning = write.locator('[data-kasl-exposure-warning]');
    await expect(warning).toBeVisible();

    const asked: string[] = [];
    page.on('dialog', (dialog) => {
      asked.push(dialog.type());
      void dialog.dismiss();
    });
    // 머무르겠다고 답하면 이동이 끊긴다
    await page.reload({ timeout: 2_000 }).catch(() => undefined);
    expect(asked).toEqual(['beforeunload']);
    await expect(body(write)).toHaveText(`신청자 주민등록번호 ${RESIDENT}`);

    await write.getByRole('button', { name: '그대로 등록' }).click();
    await expect(h1(page, '봉사 신청')).toBeFocused();
    await page.reload();
    expect(asked).toEqual(['beforeunload']);
  });

  test('고치는 사이 글이 임시조치되면 쓰던 글을 남기고 더 저장할 수 없는 까닭을 보인다. 취소하면 조치한 사실을 보이는 글로 간다', async ({
    page,
  }) => {
    await openAsMember(page, '/member-posts/1');
    await main(page).getByRole('link', { name: '글 수정' }).click();
    const edit = main(page);
    await field(edit, /^제목( \(필수\))?$/).fill('조치되기 전에 고친 제목');
    await body(edit).fill('조치되기 전에 고친 내용');
    let locked = false;
    let puts = 0;
    await page.route('**/api/member/member-posts/1', async (route) => {
      if (route.request().method() === 'PUT') {
        locked = true;
        puts += 1;
        await route.fulfill({
          status: 409,
          contentType: 'application/problem+json',
          json: {
            status: 409,
            code: 'member-post-locked',
            detail: '조치된 글은 고칠 수 없습니다.',
          },
        });
        return;
      }
      const response = await route.fetch();
      const post = (await response.json()) as Record<string, unknown>;
      await route.fulfill({
        response,
        json: locked ? { ...post, title: '', renderedHtml: '', measure: 'BLOCKED' } : post,
      });
    });
    await edit.getByRole('button', { name: '수정한 내용 저장' }).focus();
    await page.keyboard.press('Enter');
    // 무엇이 바뀌었는지는 폼의 알림이 말하고, 쓰던 글은 복사할 수 있게 남는다
    await expect(edit.getByRole('alert').filter({ hasText: /\S/ })).toHaveText(
      '조치된 글은 고칠 수 없습니다. 더 저장할 수는 없지만, 입력한 내용은 입력란에 그대로 있으니 필요한 내용을 복사해 주세요.',
    );
    await expect(field(edit, /^제목( \(필수\))?$/)).toHaveValue('조치되기 전에 고친 제목');
    await expect(body(edit)).toHaveText('조치되기 전에 고친 내용');
    const save = edit.getByRole('button', { name: '수정한 내용 저장' });
    await expect(save).toBeFocused();
    await expect(save).toHaveAttribute('aria-disabled', 'true');
    await page.keyboard.press('Enter');
    expect(puts).toBe(1);

    // 저장하지 않은 내용이 있으니 떠나기 전에 묻고, 떠나면 글 화면이 조치한 사실을 보인다
    await edit.getByRole('link', { name: '취소' }).click();
    const leaving = page.getByRole('alertdialog');
    await expect(leaving).toContainText(
      '수정한 내용을 저장하지 않았습니다. 이 화면에서 나가면 입력한 내용이 삭제됩니다. 나가시겠습니까?',
    );
    await leaving.getByRole('button', { name: '나가기' }).click();
    await expect(h1(page, '숨김 처리된 게시물입니다')).toBeFocused();
    // 글쓴이에게는 이의를 알릴 곳을 함께 보인다. 신고의 사유는 말하지 않는다
    const notice = page.locator('[data-site-member-post-objection]');
    await expect(notice).toContainText('조치에 이의가 있으면 이용약관에 기재된 문의처로');
    await expect(notice.getByRole('link', { name: '이용약관 보기' })).toHaveAttribute(
      'href',
      '/terms',
    );
    // 조치된 글의 수정 주소를 바로 열어도 폼 대신 조치한 사실을 보인다
    await page.goto('/member-posts/1/edit');
    await expect(h1(page, '숨김 처리된 게시물입니다')).toBeVisible();
    await expect(field(main(page), /^제목( \(필수\))?$/)).toHaveCount(0);
  });

  test('저장하기 전에 뒤에서 다시 받은 글이 조치되어 있어도 쓰던 글을 남기고 저장을 막는다', async ({
    page,
  }) => {
    await openAsMember(page, '/member-posts/1');
    await main(page).getByRole('link', { name: '글 수정' }).click();
    const edit = main(page);
    await field(edit, /^제목( \(필수\))?$/).fill('조치되기 전에 고친 제목');
    await page.route('**/api/member/member-posts/1', async (route) => {
      const response = await route.fetch();
      const post = (await response.json()) as Record<string, unknown>;
      await route.fulfill({
        response,
        json: { ...post, title: null, renderedHtml: null, measure: 'BLOCKED' },
      });
    });
    // 다른 탭에 다녀오면 글을 다시 받는다
    await page.evaluate(() => {
      document.dispatchEvent(new Event('visibilitychange', { bubbles: true }));
    });
    await expect(field(edit, /^제목( \(필수\))?$/)).toHaveValue('조치되기 전에 고친 제목');
    await expect(edit.getByRole('alert').filter({ hasText: /\S/ })).toContainText(
      '고치는 사이 이 글이 조치되어 수정할 수 없습니다.',
    );
    await expect(edit.getByRole('button', { name: '수정한 내용 저장' })).toHaveAttribute(
      'aria-disabled',
      'true',
    );
  });

  test('"직접 확인할 내용"은 관리자 화면과 같은 꺾쇠로 펼침을 나타내고, 펼치면 꺾쇠가 돌아간다', async ({
    page,
  }) => {
    await openAsMember(page, '/member-posts/new');
    // 편집기가 다 그려지기 전에는 요약이 초점을 받지 못한다
    await expect(body(main(page))).toBeVisible();
    const summary = main(page).locator('[data-kasl-manual-checks] summary');
    const mark = () =>
      summary.evaluate((element) => {
        const after = getComputedStyle(element, '::after');
        return {
          marker: getComputedStyle(element).listStyleType,
          line: after.borderRightWidth,
          rotate: after.rotate,
        };
      });

    await expect.poll(mark).toEqual({ marker: 'none', line: '2px', rotate: '-45deg' });
    await summary.focus();
    await page.keyboard.press('Enter');
    await expect.poll(mark).toEqual({ marker: 'none', line: '2px', rotate: '45deg' });
  });

  for (const width of [320, 390, 768, 1280]) {
    test(`편집기를 불러온 뒤에도 아래의 버튼이 밀리지 않는다 (${String(width)}px)`, async ({
      page,
    }) => {
      await page.setViewportSize({ width, height: 900 });
      let release: () => void = () => undefined;
      const held = new Promise<void>((resolve) => {
        release = resolve;
      });
      await page.route('**/api/member/editor', async (route) => {
        await held;
        await route.continue();
      });
      await openAsMember(page, '/member-posts/new');
      await expect(main(page).getByText('편집기를 불러오는 중입니다.')).toBeVisible();
      const top = async () => {
        const box = await main(page).getByRole('link', { name: '취소' }).boundingBox();
        return (box?.y ?? 0) + (await page.evaluate(() => window.scrollY));
      };
      const before = await top();
      release();
      await expect(body(main(page))).toBeVisible();
      // 글꼴에 따라 줄이 한 번 더 접힐 수 있어 한 줄 높이까지 본다
      await expect.poll(async () => Math.abs((await top()) - before)).toBeLessThanOrEqual(32);
    });
  }

  test('쓰던 글이 있으면 화면을 떠나기 전에 묻는다: 머무르면 그대로 남고, 떠나면 목록으로 간다', async ({
    page,
  }) => {
    await openAsMember(page, '/member-posts/new');
    const leaving = page.getByRole('alertdialog');
    // 편집기는 화면이 보인 뒤에 온다. 온 뒤에 누른다
    await expect(body(main(page))).toBeVisible();
    // 쓴 것이 없으면 묻지 않는다
    await main(page).getByRole('link', { name: '취소' }).click();
    await expect(h1(page, '동호회 게시판')).toBeFocused();
    await expect(leaving).toHaveCount(0);

    await main(page).getByRole('link', { name: '글 쓰기' }).click();
    await body(main(page)).fill('쓰던 내용');
    await main(page).getByRole('link', { name: '취소' }).click();
    await expect(leaving).toContainText(
      '작성한 글을 등록하지 않았습니다. 이 화면에서 나가면 입력한 내용이 삭제됩니다. 나가시겠습니까?',
    );
    await expect(leaving.getByRole('button', { name: '계속 작성' })).toBeFocused();
    await page.keyboard.press('Escape');
    await expect(leaving).toHaveCount(0);
    await expect(main(page).getByRole('link', { name: '취소' })).toBeFocused();
    await expect(h1(page, '글 쓰기')).toBeVisible();
    await expect(body(main(page))).toHaveText('쓰던 내용');

    // 뒤로 가기도 묻는다
    await page.evaluate(() => {
      history.back();
    });
    await leaving.getByRole('button', { name: '나가기' }).click();
    await expect(h1(page, '동호회 게시판')).toBeFocused();
  });

  test('로그인하지 않고 글 쓰기의 주소를 열면 로그인한 뒤 그 화면으로 돌아온다', async ({
    page,
  }) => {
    await world(page, { reset: true });
    await page.goto('/member-posts/new');
    await expect(h1(page, '로그인')).toBeFocused();
    await expect(page).toHaveURL(/\/member\/login\?next=%2Fmember-posts%2Fnew$/);
    await login(page);
    await expect(h1(page, '글 쓰기')).toBeFocused();
    await expect(field(main(page), /^제목( \(필수\))?$/)).toBeVisible();
    // 남의 글의 수정 주소는 없는 화면이다
    await page.goto('/member-posts/5/edit');
    await expect(h1(page, '페이지를 찾을 수 없습니다')).toBeVisible();
  });

  test('쪽을 넘기면 주소가 바뀌고 그 쪽의 글이 보인다', async ({ page }) => {
    await openAsMember(page, '/member-posts', { extraMemberPosts: 20 });

    await expect(main(page)).toContainText('모두 27건.');
    await expect(posts(page)).toHaveCount(20);
    await main(page).getByRole('link', { name: '2페이지' }).click();
    await expect(page).toHaveURL(/\/member-posts\?page=2$/);
    await expect(posts(page)).toHaveCount(7);
    // 목록의 자리를 따로 주지 않은 화면은 페이지의 제목으로 옮긴다
    await expect(h1(page)).toBeFocused();
    await expect(h1(page)).toBeInViewport({ ratio: 1 });
  });

  test('세션이 끝난 뒤에 열면 다시 로그인 화면으로 간다', async ({ page }) => {
    await openAsMember(page, '/member-posts');
    await world(page, { memberIdleSeconds: 61 * 60 });

    await page.goto('/member-posts/1');
    await expect(h1(page, '로그인')).toBeVisible();
    await expect(page).toHaveURL(/next=%2Fmember-posts%2F1$/);
  });
});

test.describe('회원의 본문 편집기', () => {
  const picture = (name: string) => ({ name, mimeType: 'image/png', buffer: png(800, 600) });

  /** 도구 모음의 [이미지]로 대화상자를 연다 */
  async function openImageDialog(page: Page): Promise<Locator> {
    await editorTools(page).getByRole('button', { name: '이미지', exact: true }).click();
    const dialog = page.getByRole('dialog', { name: '이미지 추가' });
    await expect(dialog).toBeVisible();
    return dialog;
  }

  test('이미지를 올려 본문에 넣는다: 대체 텍스트나 장식용 선택이 꼭 있어야 하고, 이미지 속 글도 옮겨 쓴다. "설명 요청"은 없다', async ({
    page,
  }) => {
    await openAsMember(page, '/member-posts/new', { memberUpload: true });
    const write = main(page);
    await field(write, /^제목( \(필수\))?$/).fill('봄 소풍');
    await body(write).fill('사진을 올립니다.');
    const dialog = await openImageDialog(page);
    await dialog.locator('input[type="file"]').setInputFiles(picture('picnic.png'));
    await expect(dialog.getByText(/picnic\.png, 가로/)).toBeVisible();
    await dialog.getByRole('button', { name: '추가' }).click();
    const state = dialog.getByRole('radiogroup', { name: /이미지 설명/ });
    await expect(state).toHaveAttribute('aria-invalid', 'true');
    await expect(state.getByRole('radio')).toHaveCount(2);
    await dialog.getByLabel('대체 텍스트 입력').check();
    await dialog.getByRole('textbox', { name: /^대체 텍스트/ }).fill('공원에 모인 회원들');
    await dialog.getByRole('checkbox', { name: '이미지에 글자나 도표가 있음' }).check();
    await dialog
      .getByRole('textbox', { name: /^이미지 내용을 글로 입력/ })
      .fill('봄 소풍. 4월 5일 오전 10시.');
    await dialog.getByRole('button', { name: '추가' }).click();
    await expect(dialog).toBeHidden();
    await expect(body(write)).toBeFocused();

    await write.getByRole('button', { name: '글 등록' }).click();
    await expect(h1(page, '봄 소풍')).toBeFocused();
    const post = page.locator('[data-site-member-post]');
    await expect(post.getByRole('img', { name: '공원에 모인 회원들' })).toBeVisible();
    await post.getByText('이미지 내용 글로 보기').click();
    await expect(post).toContainText('봄 소풍. 4월 5일 오전 10시.');

    // 고치는 화면에도 넣은 이미지와 설명이 그대로 있다
    await main(page).getByRole('link', { name: '글 수정' }).click();
    await expect(
      body(main(page)).getByRole('img', { name: '이미지, 설명: 공원에 모인 회원들' }),
    ).toBeVisible();
  });

  test('총 용량을 넘으면 올리지 않고 까닭과 할 일을 알린다', async ({ page }) => {
    await openAsMember(page, '/member-posts/new', { memberUpload: 'full' });
    const dialog = await openImageDialog(page);
    await dialog.locator('input[type="file"]').setInputFiles(picture('big.png'));
    await expect(
      dialog.getByText(/회원 한 사람이 업로드할 수 있는 이미지의 총 용량을 넘었습니다/).first(),
    ).toBeVisible();
  });

  test('편집기와 제목은 본문 영역의 너비를 모두 쓰고, 글이 길어도 도구 모음이 창 안에 보인다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 1440, height: 900 });
    await openAsMember(page, '/member-posts/new');
    const write = main(page);
    await expect(body(write)).toBeVisible();
    const form = write.locator('form:has(.kasl-editor-frame)');
    const area = await write.locator('.kasl-editor-frame').boundingBox();
    // 폼은 놓인 자리(사이트 배치의 본문 폭)를 모두 쓴다
    const place = await write.evaluate((element) => {
      const style = getComputedStyle(element);
      return element.clientWidth - parseFloat(style.paddingLeft) - parseFloat(style.paddingRight);
    });
    expect(Math.abs((area?.width ?? 0) - place)).toBeLessThanOrEqual(1);
    expect((await form.boundingBox())?.width).toBeCloseTo(area?.width ?? 0, 0);
    expect((await field(write, /^제목( \(필수\))?$/).boundingBox())?.width).toBeCloseTo(
      area?.width ?? 0,
      0,
    );

    await body(write).click();
    for (let line = 0; line < 30; line += 1) {
      await page.keyboard.type(`${String(line + 1)}번째 줄`);
      await page.keyboard.press('Enter');
    }
    await expect(editorTools(page)).toBeInViewport({ ratio: 1 });
    await expect(body(write).getByText('30번째 줄')).toBeInViewport({ ratio: 1 });
  });

  test('단계를 건너뛴 제목은 누구를 위한 안내인지 적어 보이기만 하고 등록을 막지 않는다', async ({
    page,
  }) => {
    await openAsMember(page, '/member-posts/new');
    const write = main(page);
    await field(write, /^제목( \(필수\))?$/).fill('제목이 있는 글');
    await body(write).focus();
    await page.keyboard.type('본문입니다.');
    await page.keyboard.press('Enter');
    // 소제목 단축키: 대제목과 중제목을 건너뛴다
    await page.keyboard.press('ControlOrMeta+Alt+4');
    await page.keyboard.type('작은 제목');
    const issues = write.locator('[data-kasl-issues]');
    await expect(issues.getByRole('listitem').first()).toContainText('안내');
    await expect(issues).not.toContainText('오류(저장 불가)');
    await write.getByRole('button', { name: '글 등록' }).click();
    await expect(h1(page, '제목이 있는 글')).toBeFocused();
  });

  test('글을 쓰다 자동으로 로그아웃되면 [로그인]은 떠날지 묻지 않고, 로그인한 뒤 쓰던 화면에서 제목과 본문을 복구한다', async ({
    page,
  }) => {
    await page.clock.install();
    await openAsMember(page, '/member-posts/new');
    await main(page).getByRole('textbox', { name: /^제목/ }).fill('쓰던 제목');
    await body(main(page)).fill('자동으로 로그아웃되기 전에 쓰던 글');
    await world(page, { memberIdleSeconds: 61 * 60 });
    await page.clock.fastForward('01:01:00');
    const expired = page.getByRole('alertdialog');
    await expired.getByRole('button', { name: '로그인' }).click();
    await expect(h1(page, '로그인')).toBeFocused();
    await expect(page).toHaveURL(/\/member\/login\?next=%2Fmember-posts%2Fnew$/);
    // 나가기 확인은 뜨지 않는다
    await expect(page.getByRole('alertdialog')).toHaveCount(0);

    await login(page);
    await expect(h1(page, '글 쓰기')).toBeFocused();
    const draft = main(page).locator('[data-kasl-body-draft]');
    await expect(draft).toContainText('저장하지 않은 작성 내용이 있습니다');
    await draft.getByRole('button', { name: '복구' }).click();
    await expect(body(main(page))).toHaveText('자동으로 로그아웃되기 전에 쓰던 글');
    await expect(main(page).getByRole('textbox', { name: /^제목/ })).toHaveValue('쓰던 제목');
  });
});

test.describe('선택 패스키', () => {
  test('비밀번호를 다시 넣어 패스키를 등록하고, 로그아웃한 뒤 패스키로 로그인한다', async ({
    page,
  }) => {
    await page.context().credentials.install();
    await openAsMember(page, '/member/me');

    await openMeTab(page, '로그인과 보안');
    const passkeys = section(page, '패스키');
    await expect(passkeys).toContainText('등록한 패스키가 없습니다.');
    // 등록 폼은 [패스키 추가]를 눌러야 펼친다. 지금 비밀번호 없이는 등록을 시작하지 않는다
    await passkeys.getByRole('button', { name: '패스키 추가' }).click();
    await passkeys.getByRole('button', { name: '패스키 등록' }).click();
    await expect(field(passkeys, /^현재 비밀번호/)).toBeFocused();
    await field(passkeys, /^패스키 이름/).fill('집 노트북');
    await field(passkeys, /^현재 비밀번호/).fill(SAMPLE.password);
    await passkeys.getByRole('button', { name: '패스키 등록' }).click();

    await expect(liveRegion(page)).toContainText('패스키를 등록했습니다.');
    await expect(passkeys.getByRole('listitem')).toContainText('집 노트북');
    await expect(field(passkeys, /^현재 비밀번호/)).toHaveValue('');

    await main(page).getByRole('button', { name: '로그아웃', exact: true }).click();
    await expect(page).toHaveURL(/\/$/);
    await page.goto('/member/login');
    await main(page).getByRole('button', { name: '패스키로 로그인' }).click();
    await expect(h1(page, '내 정보')).toBeFocused();

    // 지워도 비밀번호 로그인은 그대로다
    // 지운 패스키는 되살릴 수 없으므로 확인 단계를 거친다(WCAG 3.3.4)
    await openMeTab(page, '로그인과 보안');
    await section(page, '패스키').getByRole('button', { name: '집 노트북 삭제' }).click();
    const confirm = page.getByRole('alertdialog', { name: '집 노트북 패스키를 삭제할까요?' });
    await expect(confirm.getByRole('button', { name: '취소' })).toBeFocused();
    await confirm.getByRole('button', { name: '집 노트북 삭제' }).click();
    await expect(liveRegion(page)).toContainText('집 노트북 패스키를 삭제했습니다.');
    await expect(section(page, '패스키')).toContainText('등록한 패스키가 없습니다.');
    // 연 버튼(지운 줄)이 사라졌으므로 초점은 구역 제목으로 간다
    await expect(section(page, '패스키').getByRole('heading', { name: '패스키' })).toBeFocused();
  });

  test('등록되지 않은 패스키로는 로그인하지 못하고 사유를 가르지 않는 문구로 알린다', async ({
    page,
  }) => {
    await page.context().credentials.create('localhost');
    await page.context().credentials.install();
    await open(page, '/member/login');

    await main(page).getByRole('button', { name: '패스키로 로그인' }).click();

    // 이메일·비밀번호를 탓하지 않는 문구다(패스키로 시도했다)
    await expect(
      main(page).getByRole('alert').filter({ hasText: '등록하거나 연결해 둔 수단인지 확인하고' }),
    ).toBeVisible();
    await expect(h1(page, '로그인')).toBeVisible();
  });
});

test.describe('소셜 로그인', () => {
  // 소셜 버튼은 "<제공자>로 로그인"이다(조사는 제공자 이름에 따라 고른다). 같은 형식의 [패스키로 로그인]은 뺀다
  const socialButtons = (page: Page) =>
    main(page).getByRole('button', { name: /^(?!패스키로 로그인$)\S+(으)?로 로그인$/ });

  // 돌아오는 화면의 라우트는 회원 화면에 늘 들어 있다. 소셜 버튼은 백엔드에 제공자를 등록한 사이트에서만 보인다
  test('제공자를 등록하지 않은 사이트에는 소셜 버튼이 없고, 돌아오는 주소는 404다', async ({
    page,
  }) => {
    await open(page, '/member/login');
    await expect(main(page).getByRole('button', { name: '로그인', exact: true })).toBeVisible();
    await expect(socialButtons(page)).toHaveCount(0);
    expect((await page.request.get('/member/social/callback/unknown')).status()).toBe(404);
  });

  test('제공자를 등록한 사이트: 연결해 둔 소셜 계정으로 로그인하면 돌아오는 화면을 거쳐 내 정보로 간다', async ({
    page,
  }) => {
    await open(page, '/member/login', { memberSocial: true, memberSocialLinked: true });
    await expect(socialButtons(page)).toHaveCount(1);
    await socialButtons(page).click();
    await expect(h1(page, '내 정보')).toBeVisible();
  });
});

test.describe('내 정보의 동호회 게시판 알림', () => {
  test('바꾸면 바로 저장되고 결과가 구역에 남는다. 저장하지 못하면 되돌아가고 이유가 그 자리에 보인다', async ({
    page,
  }) => {
    await openAsMember(page, '/member/me');
    await openMeTab(page, '문의와 기록');
    const region = section(page, '동호회 게시판 알림');
    const toggle = region.getByRole('checkbox', { name: /새 글이 등록되면 이메일로 알려 주기$/ });
    await expect(toggle).not.toBeChecked();
    await toggle.focus();
    await page.keyboard.press('Space');
    await expect(liveRegion(page)).toHaveText(
      '새 글이 등록되면 회원님의 이메일로 알려 드리겠습니다.',
    );
    await expect(region).toContainText('새 글이 등록되면 회원님의 이메일로 알려 드리겠습니다.');
    await expect(toggle).toBeChecked();
    await expect(toggle).toBeFocused();
    await expectNoViolations(page);

    await page.route('**/api/member/member-posts/notice', (route) =>
      route.request().method() === 'PUT'
        ? route.fulfill({ status: 500, contentType: 'application/problem+json', body: '{}' })
        : route.continue(),
    );
    await toggle.click();
    await expect(region.getByRole('alert')).toHaveText(
      '알림 설정을 저장하지 못했습니다. 잠시 뒤에 다시 선택해 주세요.',
    );
    await expect(toggle).toBeChecked();
    await page.unroute('**/api/member/member-posts/notice');

    await page.setViewportSize({ width: 320, height: 800 });
    await expectNoHorizontalScroll(page);
    expect(await smallTargets(page)).toEqual([]);
  });
});

test.describe('본인인증', () => {
  test('업체를 등록한 사이트의 내 정보에 본인인증 상태가 보인다', async ({ page }) => {
    await openAsMember(page, '/member/me', { memberIdentity: true });
    await openMeTab(page, '로그인과 보안');
    await expect(section(page, '본인인증')).toContainText('아직 본인인증을 하지 않았습니다.');
  });

  test('업체를 등록하지 않은 사이트에는 본인인증 구역이 없다', async ({ page }) => {
    await openAsMember(page, '/member/me');
    await openMeTab(page, '로그인과 보안');
    await expect(section(page, '패스키')).toBeVisible();
    await expect(section(page, '본인인증')).toHaveCount(0);
    await expect(section(page, '소셜 계정 연결')).toHaveCount(0);
  });
});

test.describe('axe 접근성 검사 (위반 0건), 좁은 화면, 누르는 크기: 동호회 게시판', () => {
  async function openForAxeAsMember(
    page: Page,
    path: string,
    theme: Theme,
    patch: FakeWorldPatch = {},
  ): Promise<void> {
    await chooseTheme(page, theme);
    await openAsMember(page, path, patch);
  }

  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 동호회 게시판 목록, 글 쓰기(편집기와 이미지 대화상자, 오류가 보이는 상태)`, async ({
      page,
    }) => {
      await openForAxeAsMember(page, '/member-posts', theme, { memberUpload: true });
      await present(page, '[data-site-member-posts]');
      await expectNoViolations(page);
      await main(page).getByRole('link', { name: '글 쓰기' }).click();
      await expect(body(main(page))).toBeVisible();
      await main(page).getByRole('button', { name: '글 등록' }).click();
      await present(page, 'main [aria-invalid="true"]');
      await expectNoViolations(page);
      await editorTools(page).getByRole('button', { name: '이미지', exact: true }).click();
      await expect(page.getByRole('dialog', { name: '이미지 추가' })).toBeVisible();
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 글 쓰기의 개인정보 노출 경고`, async ({ page }) => {
      await openForAxeAsMember(page, '/member-posts/new', theme);
      const write = main(page);
      await field(write, /^제목( \(필수\))?$/).fill('봉사 신청');
      await body(write).fill(`신청자 ${RESIDENT}`);
      await write.getByRole('button', { name: '글 등록' }).click();
      await present(page, '[data-kasl-exposure-warning]');
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 내 글 수정(오류가 보이는 상태)`, async ({ page }) => {
      await openForAxeAsMember(page, '/member-posts/1', theme);
      await main(page).getByRole('link', { name: '글 수정' }).click();
      const edit = main(page);
      await body(edit).fill('');
      await edit.getByRole('button', { name: '수정한 내용 저장' }).click();
      await expect(edit.locator('[data-kasl-member-body]')).toContainText(
        '내용 입력란이 비어 있습니다.',
      );
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 내 글 삭제 확인 대화상자`, async ({ page }) => {
      await chooseTheme(page, theme);
      await openAsMember(page, '/member-posts/1');
      await main(page).getByRole('button', { name: '글 삭제' }).click();
      await expect(page.getByRole('alertdialog', { name: '글을 삭제할까요?' })).toBeVisible();
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 동호회 게시판 상세(신고 부품)와 가린 글`, async ({ page }) => {
      await openForAxeAsMember(page, '/member-posts/5', theme);
      await main(page).getByRole('button', { name: '이 글 신고', exact: true }).click();
      await present(page, '[data-kasl-report]');
      await expectNoViolations(page);
      const report = page.getByRole('dialog', { name: '이 글 신고하기' });
      await chooseOption(report.getByRole('combobox'), 'ILLEGAL_FILMING');
      await report.getByRole('checkbox', { name: /^아동·청소년성착취물/ }).check();
      await report.getByRole('button', { name: '신고하기' }).click();
      await present(page, '[data-kasl-report-formal]');
      await expectNoViolations(page);
      page.once('dialog', (confirm) => void confirm.accept());

      await page.goto('/member-posts/3');
      await present(page, '[data-site-member-post-measure]');
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 내 정보(패스키·본인인증 구역)와 패스키 버튼이 있는 로그인`, async ({
      page,
    }) => {
      await page.context().credentials.install();
      await openForAxeAsMember(page, '/member/me', theme, { memberIdentity: true });
      await openMeTab(page, '로그인과 보안');
      await present(page, '[data-kasl-member-identity]');
      await expectNoViolations(page);
      // 버튼으로 펼치는 폼과 (?) 설명도 펼친 상태로 본다
      for (const name of [
        '새 이메일 주소로 변경',
        '새 비밀번호로 변경',
        '패스키 추가',
        '패스키 도움말',
      ]) {
        await main(page).getByRole('button', { name, exact: true }).click();
      }
      await expectNoViolations(page);

      await main(page).getByRole('button', { name: '로그아웃', exact: true }).click();
      await expect(page).toHaveURL(/\/$/);
      await page.goto('/member/login?next=%2Fmember-posts');
      await present(page, '[data-kasl-member-login-extras] button');
      await expectNoViolations(page);
      await main(page)
        .getByRole('button', { name: '휴대폰의 패스키로 PC에서 로그인하기 도움말' })
        .click();
      await expect(main(page)).toContainText('블루투스가 없는 PC에서는');
      await expectNoViolations(page);
    });
  }

  test('좁은 화면(320px): 동호회 게시판 목록·글 쓰기·글 수정·상세에 가로 스크롤이 없고 누르는 요소가 24px 이상이다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openAsMember(page, '/member-posts', { memberUpload: true });
    await present(page, '[data-site-member-posts]');
    await expectNoHorizontalScroll(page);
    expect(await smallTargets(page)).toEqual([]);

    for (const path of ['/member-posts/new', '/member-posts/1/edit']) {
      await page.goto(path);
      await expect(body(main(page))).toBeVisible();
      await expectNoHorizontalScroll(page);
      expect(await smallTargets(page)).toEqual([]);
    }

    await page.goto('/member-posts/5');
    await main(page).getByRole('button', { name: '이 글 신고', exact: true }).click();
    await present(page, '[data-kasl-report]');
    await expectNoHorizontalScroll(page);
    expect(await smallTargets(page)).toEqual([]);

    // 정식 신고서는 같은 대화상자의 다음 단계다: 제목부터 보이고, 버튼까지 스크롤해 갈 수 있다
    const report = page.getByRole('dialog', { name: '이 글 신고하기' });
    await chooseOption(report.getByRole('combobox'), 'ILLEGAL_FILMING');
    await report.getByRole('checkbox', { name: /^아동·청소년성착취물/ }).check();
    await report.getByRole('button', { name: '신고하기' }).click();
    await present(page, '[data-kasl-report-formal]');
    await expect(report.getByRole('heading', { name: '이 글 신고하기' })).toBeInViewport();
    await expectNoHorizontalScroll(page);
    expect(await smallTargets(page)).toEqual([]);
    const submit = report.getByRole('button', { name: '정식 신고서 제출' });
    await submit.scrollIntoViewIfNeeded();
    await expect(submit).toBeInViewport();
  });
});

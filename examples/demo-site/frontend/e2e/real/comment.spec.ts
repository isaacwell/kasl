import { fillEvent } from './admin-helpers.ts';
import type { Locator, Page } from '@playwright/test';
import {
  codeIn,
  ADMIN,
  editorArea,
  expect,
  h1,
  linkIn,
  latestMail,
  loginAsAdmin,
  main,
  notices,
  publishPanel,
  statusLine,
  test,
  unique,
  menuLink,
} from './helpers.ts';
import { chooseOption } from '../select-helpers.ts';

/*
 * 댓글(선택 모듈 `kasl-comment`)을 실제 서버로 본다: 관리자가 견본 게시물을 공개 → 비회원이 댓글을 쓴다(승인 뒤 공개) →
 * 관리자가 승인 대기에서 승인 → 공개 화면에 보인다 → 비회원이 삭제 확인 링크로 지운다.
 * 이메일을 적은 비회원은 메일로 받은 인증 코드를 넣어야 등록되고, 같은 브라우저에서 같은 주소로 다시 쓰면 코드를 묻지 않는다.
 * 관리자가 사유를 골라 지운 댓글은 글쓴이에게 메일로 알린다. 답글 알림 메일은 한 시간을 묶어 보내므로 여기서 기다리지 않는다(백엔드 통합 테스트).
 * 비밀번호는 Argon2로, 이메일은 암호화해 저장되고 메일은 실제 발송 대기(개발용 메일 수신은 mailpit)를 거친다.
 */

const comments = (page: Page) => page.locator('[data-kasl-comments]');
/** 목록 응답을 그린 댓글 구역(불러오는 중이면 `loading`, 쪽을 바꾸는 중이면 `aria-busy`) */
const loadedComments = (page: Page) => page.locator('[data-kasl-comments=""]:not([aria-busy])');

async function publishPost(page: Page, title: string): Promise<string> {
  await (await menuLink(page, '행사 안내', { exact: true })).click();
  await page.getByRole('link', { name: '새 글' }).click();
  await expect(h1(page, '새 글')).toBeVisible();
  await page.getByRole('textbox', { name: /^제목/ }).fill(title);
  await fillEvent(page);
  await editorArea(page).click();
  await page.keyboard.type('댓글을 받는 글입니다.');
  await page.getByRole('button', { name: '저장', exact: true }).click();
  await expect(h1(page, '행사 안내 편집')).toBeVisible();
  await publishPanel(page).getByRole('button', { name: '공개', exact: true }).click();
  await expect(statusLine(page)).toHaveText(/공개\s*게시 시각/);
  const id = /\/example-posts\/(\d+)$/.exec(new URL(page.url()).pathname)?.[1];
  if (id === undefined) throw new Error(`편집 화면이 아닙니다: ${page.url()}`);
  return id;
}

/** 비회원의 대화상자를 돌려준다. 댓글을 적고 [댓글 등록]을 누르면 열린다 */
const guestDialog = (page: Page) => page.getByRole('dialog', { name: '비회원으로 댓글 등록' });

/** 비회원으로 이메일을 남기고 댓글을 등록한다(답글 알림도 받는다). 화면을 새로 연 뒤에 부른다: 앞서 적은 이메일이 남아 있으면 이메일 칸이 이미 펼쳐져 있다 */
async function writeAsGuest(
  form: Locator,
  nickname: string,
  body: string,
  email: string,
): Promise<void> {
  await form.getByRole('textbox', { name: /^댓글 \(/ }).fill(body);
  await form.getByRole('button', { name: '댓글 등록' }).click();
  const dialog = guestDialog(form.page());
  await dialog.getByLabel(/^닉네임/).fill(nickname);
  await dialog.getByLabel(/^비밀번호 \(/).fill('guest-comment-pass-1');
  await dialog.getByLabel(/^비밀번호 확인/).fill('guest-comment-pass-1');
  await dialog.getByRole('button', { name: '이메일로 연락받기' }).click();
  await dialog.getByLabel(/^이메일 \(선택\)/).fill(email);
  await dialog.getByLabel(/^이메일 수집·이용에 동의합니다/).check();
  await dialog.getByLabel(/^답글이 달리면 이 이메일로/).check();
  await dialog.getByRole('button', { name: '등록', exact: true }).click();
}

test('비회원 댓글: 승인 뒤 공개 → 관리자 승인 → 공개 → 삭제 확인 링크로 지우기', async ({
  page,
  browser,
  signedIn,
}) => {
  const title = unique('댓글 글');
  const nickname = unique('손님').slice(0, 20);
  const email = `${unique('guest').replace(/[^a-z0-9-]/gi, '')}@example.com`;
  const body = unique('실제 서버에 남기는 댓글');
  await loginAsAdmin(page, signedIn);
  const id = await publishPost(page, title);

  // 방문자: 로그인하지 않은 새 브라우저
  const visitorContext = await browser.newContext({ locale: 'ko-KR' });
  const visitor = await visitorContext.newPage();
  await visitor.goto(`/example-posts/${id}`);
  await expect(h1(visitor, title)).toBeVisible();
  const form = visitor.locator('form[data-kasl-comment-form="new"]');
  await expect(form).toBeVisible();
  // 최소 작성 시간(3초) 안에 보내면 승인 대기의 까닭("너무 빨리 작성함")이 하나 더 붙을 뿐이다(비회원은 어차피 승인 뒤 공개)
  await writeAsGuest(form, nickname, body, email);
  // 이메일을 적었으므로 메일로 받은 코드를 넣어야 등록된다
  await expect(guestDialog(visitor).getByRole('heading', { name: '이메일 인증' })).toBeFocused();
  const codeMail = await latestMail(email, /댓글 이메일 인증 코드/, 45_000);
  expect(codeMail.text).not.toContain(body);
  await guestDialog(visitor)
    .getByLabel(/^인증 코드/)
    .fill(codeIn(codeMail));
  await guestDialog(visitor).getByRole('button', { name: '인증하고 등록' }).click();
  await expect(form.getByText('관리자가 확인한 뒤 다른 사람에게 공개됩니다.')).toBeFocused();
  // 공개 전에도 쓴 탭에는 "확인 중인 내 댓글"로 보인다. 서버가 준 번호로 고치고 지울 수 있다
  const pendingMine = comments(visitor)
    .locator('article')
    .filter({ has: visitor.locator('[data-kasl-comment-local]') });
  await expect(pendingMine).toContainText(body);
  await expect(pendingMine).toContainText('확인 중인 내 댓글');

  // 관리자: 승인 대기에서 승인
  await page.goto(`${ADMIN}/comments`);
  await expect(h1(page, '댓글 관리')).toBeVisible();
  const row = main(page).locator('tbody tr').filter({ hasText: body });
  await row.getByRole('link').first().click();
  await expect(h1(page, '댓글 상세')).toBeVisible();
  await main(page).getByRole('button', { name: '승인', exact: true }).click();
  await expect(notices(page)).toContainText('댓글을 승인했습니다.');

  // 공개 화면에 보인다(목록 응답은 30초 공개 캐시라 늦게 보일 수 있다).
  // 다시 불러온 뒤 목록 응답이 그려질 때까지 기다리고 센다: 그리기 전(불러오는 중)에 세면 응답에 댓글이 있어도 0이다.
  // PC가 느리면 되풀이할 때마다 그리기 전에 세어 끝까지 0일 수 있다
  await expect
    .poll(
      async () => {
        await visitor.reload();
        await expect(loadedComments(visitor)).toBeVisible();
        // 이 탭의 "확인 중인 내 댓글"이 아니라 공개 목록의 댓글로 센다
        return comments(visitor)
          .locator('article')
          .filter({ hasNot: visitor.locator('[data-kasl-comment-local]') })
          .getByText(body)
          .count();
      },
      { timeout: 45_000, intervals: [1_000, 5_000] },
    )
    .toBe(1);

  // 답글 알림 메일과 "내가 작성한 댓글"이 싣는 것과 같은 링크로 열면 그 댓글이 화면에 보이고 초점을 받는다
  const published = comments(visitor)
    .locator('article')
    .filter({ hasNot: visitor.locator('[data-kasl-comment-local]'), hasText: body });
  const anchor = (await published.getAttribute('id')) ?? '';
  expect(anchor).toMatch(/^comment-\d+$/);
  await visitor.goto('/');
  await visitor.goto(`/example-posts/${id}#${anchor}`);
  await expect(visitor.locator(`#${anchor}`)).toContainText(body);
  await expect(visitor.locator(`#${anchor}`)).toBeFocused();
  await expect(visitor.locator(`#${anchor}`)).toBeInViewport();

  // 등록하면 주소를 지우는 링크와 답글 알림을 끄는 링크가 든 안내 메일이 온다
  const saved = await latestMail(email, /댓글에 이메일 주소를 남겼습니다/, 45_000);
  expect(saved.text).toContain('/comment-email-remove#');
  expect(saved.text).toContain('/comment-notice-off#');
  expect(saved.text).not.toContain(body);

  // 비밀번호를 잊었다: 통지용 이메일로 삭제 확인 링크를 받아 지운다
  await comments(visitor)
    .getByRole('button', { name: `${nickname}의 댓글 삭제` })
    .click();
  const remove = visitor.locator('[data-kasl-comment-delete]');
  await remove.getByRole('button', { name: '비밀번호를 잊으셨나요?' }).click();
  await remove.getByLabel(/^댓글을 작성할 때 남긴 이메일/).fill(email);
  await remove.getByRole('button', { name: '삭제 확인 링크 받기' }).click();
  await expect(remove.getByRole('status')).toContainText('삭제 확인 링크를 보냈습니다');
  const mail = await latestMail(email, /댓글 삭제/, 45_000);
  await visitor.goto(linkIn(mail));
  await expect(h1(visitor, '댓글 삭제')).toBeVisible();
  await main(visitor).getByRole('button', { name: '이 댓글 삭제' }).click();
  await expect(
    main(visitor).getByText(
      '삭제했습니다. 법령에 따라 보존해야 하는 정보는 따로 보관하고, 보존 기간이 끝나면 파기합니다.',
    ),
  ).toBeVisible();

  // 관리자가 사유를 골라 지우면 글쓴이에게 사실과 이유가 메일로 간다(댓글의 내용은 싣지 않는다)
  const second = unique('관리자가 지울 댓글');
  await visitor.goto(`/example-posts/${id}`);
  await expect(form).toBeVisible();
  await writeAsGuest(form, nickname, second, email);
  // 조금 전에 이 브라우저에서 인증한 주소라 코드 단계 없이 등록된다
  await expect(form.getByText('관리자가 확인한 뒤 다른 사람에게 공개됩니다.')).toBeFocused();
  await page.goto(`${ADMIN}/comments`);
  await main(page)
    .locator('tbody tr')
    .filter({ hasText: second })
    .getByRole('link')
    .first()
    .click();
  await expect(h1(page, '댓글 상세')).toBeVisible();
  await main(page).getByRole('button', { name: '삭제', exact: true }).click();
  const dialog = page.getByRole('dialog', { name: '댓글 삭제' });
  await chooseOption(dialog.getByRole('combobox', { name: /^사유/ }), 'OFF_TOPIC');
  await dialog.getByRole('button', { name: '삭제', exact: true }).click();
  await expect(notices(page)).toContainText('댓글을 삭제했습니다.');
  const deleted = await latestMail(email, /댓글이 삭제되었습니다/, 45_000);
  expect(deleted.text).toContain('사유: 글의 주제와 무관');
  expect(deleted.text).not.toContain(second);

  await visitorContext.close();
});

test('비회원 댓글: 관리자가 승인하지 않고 숨기면 쓴 탭에 확인 중이 아니라 숨겼다고 보인다', async ({
  page,
  browser,
  signedIn,
}) => {
  const title = unique('숨길 댓글 글');
  const nickname = unique('손님').slice(0, 20);
  const body = unique('관리자가 숨길 댓글');
  await loginAsAdmin(page, signedIn);
  const id = await publishPost(page, title);

  const visitorContext = await browser.newContext({ locale: 'ko-KR' });
  const visitor = await visitorContext.newPage();
  await visitor.goto(`/example-posts/${id}`);
  const form = visitor.locator('form[data-kasl-comment-form="new"]');
  await form.getByRole('textbox', { name: /^댓글 \(/ }).fill(body);
  await form.getByRole('button', { name: '댓글 등록' }).click();
  const dialog = guestDialog(visitor);
  await dialog.getByLabel(/^닉네임/).fill(nickname);
  await dialog.getByLabel(/^비밀번호 \(/).fill('guest-comment-pass-1');
  await dialog.getByLabel(/^비밀번호 확인/).fill('guest-comment-pass-1');
  await dialog.getByRole('button', { name: '등록', exact: true }).click();
  const mine = comments(visitor)
    .locator('article')
    .filter({ has: visitor.locator('[data-kasl-comment-local]') });
  await expect(mine).toContainText('확인 중인 내 댓글');

  // 관리자: 승인하지 않고 바로 숨긴다
  await page.goto(`${ADMIN}/comments`);
  await main(page).locator('tbody tr').filter({ hasText: body }).getByRole('link').first().click();
  await expect(h1(page, '댓글 상세')).toBeVisible();
  await main(page).getByRole('button', { name: '숨김', exact: true }).click();
  const hide = page.getByRole('dialog', { name: '댓글 숨김' });
  await chooseOption(hide.getByRole('combobox', { name: /^사유/ }), 'OFF_TOPIC');
  await hide.getByRole('button', { name: '숨김', exact: true }).click();
  await expect(notices(page)).toContainText('댓글을 숨겼습니다.');

  // 쓴 탭을 새로 고친다
  await visitor.reload();
  await expect(loadedComments(visitor)).toBeVisible();
  await expect(mine).toContainText('관리자가 숨긴 내 댓글');
  await expect(mine).toContainText(body);
  await expect(mine).not.toContainText('확인 중인 내 댓글');

  await visitorContext.close();
});

import type { Page, Request, Response } from '@playwright/test';
import { expect, h1, main, test } from './helpers.ts';
import { memberLink, memberName, signUp } from './member-helpers.ts';

/*
 * 오래 쉰 회원의 첫 저장을 실제 서버로 본다: CSRF 토큰이 든 서블릿 세션(15분)은 회원 로그인(60분)보다 먼저 끝난다. 그때 글, 댓글,
 * [연장]의 첫 요청은 서버가 403으로 거부하고, 화면이 토큰을 새로 받아 다시 보내 한 번 누른 것으로 끝난다. 회원 로그인까지 끝났으면
 * 로그인이 끝났다고 알린다.
 * 기다리는 대신 그 세션의 쿠키를 지우고 화면의 시계를 옮겨 같은 상태를 만든다. 서버의 시계는 옮기지 않는다.
 */

const stampOf = () => `${test.info().project.name.slice(0, 2)}${Date.now().toString(36)}`;
const countdown = (page: Page) => page.locator('[data-site-member-countdown]');

/** 지금부터 이 화면이 보내는 회원 API의 쓰기와 그 응답 코드("POST 주소 코드") */
function memberWrites(page: Page): string[] {
  const writes: string[] = [];
  page.on('response', (response) => {
    const { pathname } = new URL(response.url());
    const method = response.request().method();
    if (method !== 'GET' && pathname.startsWith('/api/member/')) {
      writes.push(`${method} ${pathname} ${String(response.status())}`);
    }
  });
  return writes;
}

const KEEPALIVE = '/api/member/me/keepalive';

/**
 * 1분 넘게 지나게 해 간격 때문에 미뤄 둔 활동 신호를 보내고, 더 보낼 것이 없을 때까지 되풀이한다. 스크롤처럼 늦게 온 활동이 있으면 신호가 한 번
 * 더 남는데, 그것이 세션을 끝낸 뒤에 나가면 누르기도 전에 토큰을 새로 받는다
 */
async function flushSignals(page: Page): Promise<void> {
  let sent = 0;
  let answered = 0;
  const onRequest = (request: Request) => {
    if (new URL(request.url()).pathname === KEEPALIVE) sent += 1;
  };
  const onResponse = (response: Response) => {
    if (new URL(response.url()).pathname === KEEPALIVE) answered += 1;
  };
  page.on('request', onRequest);
  page.on('response', onResponse);
  await expect(async () => {
    const before = sent;
    await page.clock.fastForward('01:01');
    // 뒤에 보낸 요청이 끝났으면 앞서 나간 신호도 여기까지 알려졌다
    await page.evaluate(() => fetch('/robots.txt').then((response) => response.text()));
    await expect.poll(() => answered).toBe(sent);
    expect(sent).toBe(before);
  }).toPass();
  page.off('request', onRequest);
  page.off('response', onResponse);
}

/**
 * 16분 쉰 상태로 만든다. 마지막 입력의 활동 신호(1분 간격)를 먼저 보내 두어, 쉰 뒤의 첫 누름이 실제처럼 활동 신호도 함께 보내게 한다.
 * 내 정보를 받기 전의 입력은 활동으로 세지 않으므로 남은 시간이 보인 뒤에 키를 한 번 누른다. `cookies`는 그 사이 끝난 세션의 쿠키다
 */
async function rest(page: Page, cookies: RegExp): Promise<void> {
  await expect(countdown(page)).toBeVisible();
  const signal = page.waitForResponse((response) => new URL(response.url()).pathname === KEEPALIVE);
  await page.keyboard.press('Shift');
  await page.clock.fastForward('01:01');
  expect((await signal).status()).toBe(200);
  await expect(countdown(page)).toContainText('60분');
  await flushSignals(page);
  await page.context().clearCookies({ name: cookies });
  // 신호가 없던 마지막 1분에 더한다
  await page.clock.fastForward('15:00');
  await expect(countdown(page)).toContainText('44분');
}

/** 서블릿 세션(관리자 로그인과 CSRF 토큰)의 쿠키 */
const SERVLET_SESSION = /KASL-SESSION$/;
/** 서블릿 세션과 회원 로그인의 쿠키 */
const ALL_SESSIONS = /KASL-(?:SESSION|MEMBER)$/;

/**
 * 끝난 세션으로 보낸 쓰기가 거부된 뒤 이어졌는지 본다: 403은 있고 401은 없다. 누르면 활동 신호와 저장이 함께 나가고, 신호가 먼저
 * 토큰을 새로 받으면 저장은 거부되지 않을 수도 있어 어느 요청의 403인지는 정하지 않는다
 */
function expectRenewed(writes: readonly string[]): void {
  expect(writes.some((write) => write.endsWith(' 403'))).toBe(true);
  expect(writes.filter((write) => write.endsWith(' 401'))).toEqual([]);
}

/** `saved`의 저장이 한 번만 되었는지도 본다 */
function expectRenewedOnce(writes: readonly string[], saved: string): void {
  expectRenewed(writes);
  expect(writes.filter((write) => write === saved)).toHaveLength(1);
}

async function fillPost(page: Page, title: string): Promise<void> {
  await page.goto('/member-posts/new');
  await expect(h1(page, '글 쓰기')).toBeVisible();
  const write = main(page);
  await write.getByLabel(/^제목( \(필수\))?$/).fill(title);
  await write
    .getByRole('textbox', { name: '내용', exact: true })
    .fill('쉬었다가 등록하는 글입니다.');
}

test('오래 쉰 회원의 글, 댓글, [연장]은 한 번 눌러 끝나고 글과 댓글은 하나씩만 저장된다', async ({
  browser,
}) => {
  const { email, nickname } = memberName('idle', stampOf());
  const member = await signUp(browser, email, nickname);
  await member.clock.install();
  const writes = memberWrites(member);
  const title = `쉰 뒤의 글 ${nickname}`;

  // 글
  await fillPost(member, title);
  await rest(member, SERVLET_SESSION);
  writes.length = 0;
  await main(member).getByRole('button', { name: '글 등록' }).click();
  await expect(h1(member, title)).toBeVisible();
  expectRenewedOnce(writes, 'POST /api/member/member-posts 201');

  // 댓글
  const comments = member.locator('[data-kasl-comments]');
  const form = comments.locator('form[data-kasl-comment-form="new"]');
  await form.getByRole('textbox', { name: /^댓글 \(/ }).fill('쉰 뒤의 댓글입니다.');
  await rest(member, SERVLET_SESSION);
  writes.length = 0;
  await form.getByRole('button', { name: '등록' }).click();
  await expect(comments.locator('article')).toContainText('쉰 뒤의 댓글입니다.');
  expectRenewedOnce(writes, 'POST /api/member/comments 201');

  // [연장]
  await rest(member, SERVLET_SESSION);
  writes.length = 0;
  await countdown(member).getByRole('button', { name: '연장' }).click();
  await expect(countdown(member)).toContainText('60분');
  await expect.poll(() => writes).toContain('POST /api/member/me/keepalive 200');
  expectRenewed(writes);

  // 다시 불러와도 글과 댓글은 하나씩이다
  await member.reload();
  await expect(comments.locator('article')).toHaveCount(1);
  await member.goto('/member-posts?mine=1');
  await expect(main(member).getByRole('link', { name: title })).toHaveCount(1);
  await expect(main(member)).toContainText('모두 1건.');
  await member.context().close();
});

test('회원 로그인까지 끝났으면 저장하지 않고 로그인이 끝났다고 알리며 쓴 글을 남긴다', async ({
  browser,
}) => {
  const { email, nickname } = memberName('ended', stampOf());
  const member = await signUp(browser, email, nickname);
  await member.clock.install();
  const title = `로그인이 끝난 글 ${nickname}`;
  await fillPost(member, title);
  await rest(member, ALL_SESSIONS);
  const writes = memberWrites(member);
  const write = main(member);
  await write.getByRole('button', { name: '글 등록' }).click();
  const ended = write.getByRole('alert').filter({ hasText: '로그인이 끝나 저장하지 않았습니다.' });
  await expect(ended).toContainText('작성한 내용은 이 화면에 남아 있습니다.');
  await expect(ended.getByRole('link', { name: /^로그인/ })).toHaveAttribute('target', '_blank');
  // 머리글도 로그인하지 않은 상태가 된다
  await expect(memberLink(member)).toHaveText('로그인');
  await expect(countdown(member)).toHaveCount(0);
  await expect(write.getByLabel(/^제목( \(필수\))?$/)).toHaveValue(title);
  expect(writes).toContain('POST /api/member/member-posts 401');
  expect(writes.filter((line) => / 20\d$/.test(line))).toEqual([]);
  await member.context().close();
});

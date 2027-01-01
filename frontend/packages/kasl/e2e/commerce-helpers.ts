import { type Page, expect } from '@playwright/test';
import { expectNoViolationsInThemes } from './axe.ts';
import { TEXT_SPACING_CSS, clippedTextIn, focusWalk } from './page-checks.ts';

/* 주문 화면(구매자·관리자)의 E2E가 함께 사용하는 도구. 주문 API의 응답은 테스트가 정한다 */

export interface Reply {
  status?: number;
  body: unknown;
}
export type Replies = Record<string, Reply | ((body: unknown) => Reply)>;
export interface Sent {
  key: string;
  body: unknown;
}

/** `prefix`로 시작하는 API를 가로채 `METHOD 주소` 또는 주소의 물음표 앞이 같은 응답을 준다. 보낸 요청을 모아 반환한다 */
export async function stubApi(page: Page, prefix: string, replies: Replies): Promise<Sent[]> {
  const sent: Sent[] = [];
  await page.route(`**${prefix}/**`, async (route) => {
    const request = route.request();
    const url = new URL(request.url());
    const key = `${request.method()} ${url.pathname}`;
    const body: unknown = request.postData() === null ? null : request.postDataJSON();
    sent.push({ key, body });
    const found = replies[key];
    const reply = typeof found === 'function' ? found(body) : found;
    const status = reply?.status ?? (reply === undefined ? 404 : 200);
    await route.fulfill({
      status,
      contentType: status >= 400 ? 'application/problem+json' : 'application/json',
      body: JSON.stringify(reply?.body ?? { status, code: 'not-found' }),
    });
  });
  return sent;
}

export async function expectNoSideScroll(page: Page): Promise<void> {
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
    ),
  ).toBeLessThanOrEqual(0);
}

/**
 * 한 화면을 세 폭에서 확인한다: 넓은 화면, 1280px 창을 200%로 확대한 폭(640px), 휴대폰이자 400%로 확대한 폭(320px). 폭마다 페이지의 가로
 * 스크롤이 없고, Tab으로 지나는 요소에 초점 표시가 있고 가려지지 않으며, 글자 간격을 늘려도 잘리지 않아야 한다. 밝은 테마와 어두운 테마의 axe도
 * 확인한다.
 */
export async function expectAccessible(page: Page, open: () => Promise<void>): Promise<void> {
  for (const [width, height] of [
    [1280, 800],
    [640, 400],
    [320, 640],
  ] as const) {
    await page.setViewportSize({ width, height });
    await open();
    await expectNoSideScroll(page);
    const walk = await focusWalk(page, 600);
    expect(walk.finished, `폭 ${String(width)}px`).toBe(true);
    expect(walk.problems, `폭 ${String(width)}px`).toEqual([]);
    await expectNoViolationsInThemes(page);
    await page.addStyleTag({ content: TEXT_SPACING_CSS });
    expect(await clippedTextIn(page, 'main', 'data-section'), `폭 ${String(width)}px`).toEqual([]);
  }
}

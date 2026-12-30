import { type Locator, type Page, expect, test } from '@playwright/test';
import { h1, openLoggedIn } from './auth-helpers.ts';
import { type TiptapLike, editorArea, toolbar } from './editor-helpers.ts';

/*
 * 관리자 화면의 머리글을 창 위쪽에 고정하는 것: 스크롤해도 보이고, 메뉴·곁 패널은 그 아래에 붙고, 초점과 주소의 # 이동이
 * 머리글에 가리지 않는다(WCAG 2.4.11). 좁은 화면과 확대해 낮아진 창에서는 고정하지 않는다.
 * 화면을 Tab으로 모두 지나며 가린 요소가 없는지는 `page-a11y.spec.ts`가 본다.
 */

const header = (page: Page) => page.getByRole('banner');
const nav = (page: Page) => page.getByRole('navigation', { name: '관리자 메뉴' });

/** 상자의 위 끝과 아래 끝(창 기준) */
async function edges(locator: Locator): Promise<{ top: number; bottom: number }> {
  return locator.evaluate((element) => {
    const { top, bottom } = element.getBoundingClientRect();
    return { top, bottom };
  });
}

const scrollTo = (page: Page, top: number) =>
  page.evaluate((y) => {
    window.scrollTo({ top: y, behavior: 'instant' });
  }, top);

test('넓은 창: 스크롤해도 머리글이 제자리에 보이고, 메뉴는 그 아래에 붙어 창 안에 들며, 내용은 머리글 뒤로 지나간다', async ({
  page,
}) => {
  await page.setViewportSize({ width: 1280, height: 800 });
  await openLoggedIn(page, '/');
  await expect(page.locator('main h2:visible').first()).toBeVisible();
  const before = await edges(header(page));
  const navBefore = await edges(nav(page));

  await scrollTo(page, 1500);
  await expect.poll(() => page.evaluate(() => window.scrollY)).toBeGreaterThan(1000);
  expect(await edges(header(page))).toEqual(before);
  await expect(async () => {
    const { top, bottom } = await edges(nav(page));
    expect(top).toBeCloseTo(navBefore.top, 0);
    expect(bottom).toBeLessThanOrEqual(800);
  }).toPass({ timeout: 5000 });
  // 머리글의 위와 옆 틈에도 지나가는 내용이 비치지 않는다
  const covered = await page.evaluate((bottom) => {
    const inHeader = (x: number, y: number) =>
      document.elementFromPoint(x, y)?.closest('[data-kasl-admin-header]') !== null;
    const right = document.documentElement.clientWidth - 2;
    return [
      [2, 2],
      [right, 2],
      [right / 2, 2],
      [2, bottom - 2],
      [right, bottom - 2],
      [right / 2, bottom + 4],
    ].every(([x, y]) => inHeader(x ?? 0, y ?? 0));
  }, before.bottom);
  expect(covered).toBe(true);
});

for (const [name, size] of [
  ['좁은 화면', { width: 800, height: 900 }],
  ['확대해 낮아진 창', { width: 1100, height: 480 }],
] as const) {
  test(`${name}에서는 머리글을 고정하지 않고 페이지와 함께 스크롤한다`, async ({ page }) => {
    await page.setViewportSize(size);
    await openLoggedIn(page, '/');
    await expect(page.locator('main h2:visible').first()).toBeVisible();
    await scrollTo(page, 1500);
    await expect.poll(async () => (await edges(header(page))).bottom).toBeLessThan(0);
    expect(
      await page.evaluate(() => getComputedStyle(document.documentElement).scrollPaddingTop),
    ).toBe('auto');
  });
}

test('뒤로 Tab을 눌러 위로 올라갈 때 초점을 받은 요소가 머리글에 가리지 않는다', async ({
  page,
}) => {
  await page.setViewportSize({ width: 1280, height: 700 });
  await openLoggedIn(page, '/');
  await expect(page.locator('main h2:visible').first()).toBeVisible();
  // 본문의 마지막 조작 요소부터 거꾸로 간다: 다음 요소는 창 위쪽에서 나타난다
  await page.evaluate(() => {
    const all = [
      ...document.querySelectorAll<HTMLElement>('main button, main input, main a[href]'),
    ];
    all
      .filter((element) => element.checkVisibility() && !element.matches(':disabled'))
      .at(-1)
      ?.focus();
  });
  const hidden: string[] = [];
  for (let step = 0; step < 60; step += 1) {
    await page.keyboard.press('Shift+Tab');
    const found = await page.evaluate(async () => {
      await new Promise((resolve) => {
        requestAnimationFrame(() => requestAnimationFrame(resolve));
      });
      const element = document.activeElement;
      if (element === null || element.closest('main') === null || element.matches('main')) {
        return '';
      }
      const edge = document.querySelector('header')?.getBoundingClientRect().bottom ?? 0;
      const { top, height } = element.getBoundingClientRect();
      return top < edge && height < window.innerHeight - edge
        ? element.outerHTML.slice(0, 120)
        : '';
    });
    if (found !== '') hidden.push(found);
  }
  expect(hidden).toEqual([]);
});

test('주소의 # 이동으로 간 구역의 제목이 머리글 아래에 보인다', async ({ page }) => {
  await page.setViewportSize({ width: 1280, height: 800 });
  await openLoggedIn(page, '/');
  const target = page.locator('main h2[id]').nth(3);
  await expect(target).toBeVisible();
  await target.evaluate((element) => {
    location.hash = `#${element.id}`;
  });
  await expect(async () => {
    const { top } = await edges(target);
    const { bottom } = await edges(header(page));
    expect(top).toBeGreaterThanOrEqual(bottom);
    expect(top).toBeLessThan(bottom + 60);
  }).toPass({ timeout: 5000 });
});

test('긴 본문을 편집할 때 편집기의 도구 모음과 커서가 머리글과 창 끝 사이에 함께 보인다', async ({
  page,
}) => {
  await page.setViewportSize({ width: 1280, height: 800 });
  await openLoggedIn(page, '/board-posts/4');
  await expect(editorArea(page)).toBeVisible();
  await editorArea(page).evaluate((element) => {
    const html = Array.from({ length: 60 }, (_, index) => `<p>${String(index + 1)}번째</p>`);
    (element as unknown as { editor: TiptapLike }).editor.commands.setContent(html.join(''));
  });
  await editorArea(page).click();
  // 도구 모음이 머리글 밑으로 들어가게 내린 뒤 글을 이어 쓴다
  const top = await toolbar(page).evaluate(
    (element) => element.getBoundingClientRect().top + window.scrollY,
  );
  await scrollTo(page, top - 20);
  await page.keyboard.press('ControlOrMeta+End');
  await page.keyboard.type('끝');
  await expect(async () => {
    const tools = await edges(toolbar(page));
    const area = await edges(editorArea(page));
    expect(tools.top).toBeGreaterThanOrEqual((await edges(header(page))).bottom);
    expect(area.bottom).toBeLessThanOrEqual(800);
  }).toPass({ timeout: 5000 });
});

test('머리글의 메뉴는 본문의 표 머리와 메뉴 위에 펴진다', async ({ page }) => {
  await page.setViewportSize({ width: 1280, height: 800 });
  await openLoggedIn(page, '/');
  await expect(h1(page, /./)).toBeVisible();
  await scrollTo(page, 1200);
  const button = header(page).locator('button[aria-haspopup]').last();
  await button.click();
  const popup = header(page).locator('[role="menu"], [role="dialog"], [data-kasl-menu]').first();
  await expect(popup).toBeVisible();
  const onTop = await popup.evaluate((element) => {
    const { left, top, width, height } = element.getBoundingClientRect();
    const hit = document.elementFromPoint(left + width / 2, top + height - 6);
    return hit !== null && element.contains(hit);
  });
  expect(onTop).toBe(true);
});

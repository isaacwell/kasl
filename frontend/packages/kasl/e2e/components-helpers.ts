import { type Locator, type Page, expect } from '@playwright/test';
import { clippedTextIn } from './page-checks.ts';

export { TEXT_SPACING_CSS, focusProblem } from './page-checks.ts';

/** 부품 목록을 어느 토큰으로 볼지: 관리자 화면(`/components`)과 공개 토큰 견본(`/public.html`) */
export type TokenSet = 'admin' | 'public';
export const TOKEN_SETS: readonly TokenSet[] = ['admin', 'public'];

const PATH: Record<TokenSet, string> = { admin: '/components', public: '/public.html' };
const STORAGE_KEY: Record<TokenSet, string> = { admin: 'kasl-admin-theme', public: 'kasl-theme' };

/**
 * 기본 UI 부품 목록을 연다. 테마는 저장된 선택으로 정한다(운영에서는 <head>의 인라인 스크립트가 같은 키를 읽는다).
 * Windows 대비 테마를 흉내 낼 때는 열기 전에 `page.emulateMedia({ forcedColors: 'active' })`를 부른다.
 */
export async function openCatalogue(
  page: Page,
  tokens: TokenSet,
  theme: 'light' | 'dark' = 'light',
): Promise<void> {
  await page.addInitScript(
    ([key, choice]) => {
      window.localStorage.setItem(key, choice);
    },
    [STORAGE_KEY[tokens], theme] as const,
  );
  await page.goto(PATH[tokens]);
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
  await expect(page.locator('[data-pattern]').first()).toBeVisible();
}

/** 부품 하나의 견본 구역 (`styleguide/components/registry.ts`의 id) */
export function pattern(page: Page, id: string): Locator {
  return page.locator(`[data-pattern="${id}"]`);
}

/** 구역 제목에 초점을 두어 다음 Tab이 그 구역의 첫 조작 요소로 가게 한다 */
export async function focusPatternStart(page: Page, id: string): Promise<void> {
  await pattern(page, id)
    .locator('h2')
    .evaluate((heading) => {
      heading.tabIndex = -1;
      heading.focus();
    });
}

/** 누르는 요소와 조작 요소 (2.5.8 크기 검사의 대상). 패턴 부품이 쓰는 역할을 모두 넣는다 */
export const INTERACTIVE_SELECTOR = [
  'a[href]',
  'button',
  'input:not([type="hidden"])',
  'select',
  'textarea',
  'summary',
  '[role="button"]',
  '[role="link"]',
  '[role="tab"]',
  '[role="menuitem"]',
  '[role="menuitemcheckbox"]',
  '[role="menuitemradio"]',
  '[role="option"]',
  '[role="switch"]',
  '[role="checkbox"]',
  '[role="radio"]',
  '[role="slider"]',
  '[role="spinbutton"]',
  '[role="treeitem"]',
  '[role="gridcell"][tabindex]',
  '[role="combobox"]',
  '[role="separator"][tabindex]',
].join(', ');

/**
 * 부품 목록 안에서 24×24px보다 작은 조작 요소를 찾는다 (WCAG 2.5.8, KWCAG 6.1.3. PC에서도, 간격 예외 없이).
 * 문장 속 링크(`data-inline-link`)만 뺀다.
 */
export async function smallTargets(page: Page): Promise<string[]> {
  return page.evaluate((selector) => {
    return [...document.querySelectorAll<HTMLElement>(`[data-pattern] :is(${selector})`)]
      .filter((element) => element.checkVisibility({ visibilityProperty: true }))
      .filter((element) => !element.hasAttribute('data-inline-link'))
      .map((element) => ({ element, box: element.getBoundingClientRect() }))
      .filter(({ box }) => box.width < 24 || box.height < 24)
      .map(
        ({ element, box }) =>
          `${element.closest('[data-pattern]')?.getAttribute('data-pattern') ?? ''}: ${element.tagName.toLowerCase()} "${(element.getAttribute('aria-label') ?? element.textContent).trim().slice(0, 30)}" ${String(Math.round(box.width))}×${String(Math.round(box.height))}`,
      );
  }, INTERACTIVE_SELECTOR);
}

/** 부품 목록 안에서 넘친 글을 숨기는(잘리는) 요소를 찾는다. 글자 간격을 늘린 뒤에 부른다 */
export async function clippedText(page: Page): Promise<string[]> {
  return clippedTextIn(page, '[data-pattern]');
}

/**
 * 문서 방향을 바꾸고 그 화살표의 그려진 회전·뒤집기를 읽는다 (열림은 LTR·RTL 모두 ⌄).
 * 전환 효과를 꺼 바뀌는 도중의 값을 읽지 않는다(움직임 줄이기 흉내는 Firefox에서 늦게 적용되기도 한다).
 */
export async function chevronTransform(
  page: Page,
  icon: Locator,
  dir: 'ltr' | 'rtl',
): Promise<{ rotate: string; scale: string }> {
  await page.addStyleTag({ content: '* { transition: none !important; }' });
  await page.evaluate((value) => {
    document.documentElement.dir = value;
  }, dir);
  return icon.evaluate((element) => {
    const style = getComputedStyle(element);
    return { rotate: style.rotate, scale: style.scale };
  });
}

import { type Page, expect } from '@playwright/test';
import { type FakeWorldPatch, type Theme, world } from '../helpers.ts';

/**
 * 공개 화면 E2E가 함께 쓰는 도구. 빌드 결과를 백엔드의 첫 HTML과 같은 방식으로 내주는 미리보기 서버에서 돈다
 * (`playwright.config.ts`). 가짜 서버의 상태는 브라우저(테스트)마다 따로다.
 */

export {
  expectNoViolations,
  lastMailCode,
  lastMailText,
  mailsTo,
  tabTo,
  world,
} from '../helpers.ts';
export type { FakeWorldPatch, Theme };

/** 사이트 이름(가짜 서버의 설정 값). 탭 제목 뒤에 붙는다 */
export const SITE = 'KASL 데모';

/**
 * 그 화면의 제목(1단계). 글자로 준 이름은 전체가 같아야 한다: 일부만 맞아도 되면 목록의 제목 "팝업존"이 떠나온 편집 화면의
 * "팝업존 공지 편집"에도 맞아, 저장이 끝나기 전에 다음 줄로 넘어간다. 일부만 볼 때는 정규식을 준다
 */
export const h1 = (page: Page, name?: string | RegExp) =>
  page.getByRole('heading', { level: 1, ...(name === undefined ? {} : { name, exact: true }) });
export const mainNav = (page: Page) => page.getByRole('navigation', { name: '주 메뉴' });
export const main = (page: Page) => page.getByRole('main');
/** 화면 낭독기 알림 영역 (`announce`) */
export const liveRegion = (page: Page) => page.locator('[data-kasl-live] [role="status"]');

/** 내 정보의 탭을 연다. 처음 여는 탭은 그 구역들의 응답이 모두 온 뒤에 보인다 */
export async function openMeTab(
  page: Page,
  name: '기본 정보와 동의' | '문의와 기록' | '로그인과 보안' | '회원 탈퇴',
): Promise<void> {
  const tab = main(page).getByRole('tab', { name, exact: true });
  await tab.click();
  await expect(tab).toHaveAttribute('aria-selected', 'true');
}

/** 페이지에서 생긴 문제를 모은 것 */
export interface Problems {
  /** 콘솔 오류와 처리하지 않은 예외(hydration 오류, CSP 위반 포함) */
  errors: string[];
  /** 화면이 뜬 뒤 부른 공개 API의 주소 */
  apiCalls: string[];
}

/**
 * 콘솔 오류, 예외, 공개 API 호출을 모은다. 화면을 열기 전에 부른다.
 * hydration이 어긋나면 코어가 `[kasl] hydration 오류`를, CSP가 무엇을 막으면 브라우저가 오류를 콘솔에 남긴다.
 */
export function watch(page: Page): Problems {
  const problems: Problems = { errors: [], apiCalls: [] };
  page.on('console', (message) => {
    if (message.type() === 'error') problems.errors.push(message.text());
  });
  page.on('pageerror', (error) => {
    problems.errors.push(String(error));
  });
  page.on('request', (request) => {
    const url = new URL(request.url());
    if (url.pathname.startsWith('/api/')) problems.apiCalls.push(`${url.pathname}${url.search}`);
  });
  return problems;
}

/** 공개 화면의 테마를 고른다(화면을 열기 전에 부른다). 방문자가 전환 버튼으로 고른 것과 같은 값이 저장된다 */
export async function chooseTheme(page: Page, theme: Theme): Promise<void> {
  await page.addInitScript((choice) => {
    window.localStorage.setItem('kasl-theme', choice);
  }, theme);
}

/** 그 선택자의 요소가 생길 때까지 페이지 안에서 기다린다 */
export async function present(page: Page, selector: string): Promise<void> {
  await page.waitForFunction((target) => document.querySelector(target) !== null, selector);
}

/** React가 화면을 그렸는지: 서버 본문(`data-kasl-ssr`)이 사라졌거나 프리렌더 위에 이어 붙었다 */
export async function mounted(page: Page): Promise<void> {
  await page.waitForFunction(
    () =>
      !document.documentElement.classList.contains('kasl-wait') &&
      document.querySelector('[data-kasl-ssr]') === null &&
      document.querySelector('main h1') !== null,
  );
}

/**
 * axe로 검사할 공개 화면을 주소로 바로 연다. 로케이터로 되풀이해 기다리지 않고 페이지 안의 조건으로만 기다린다
 * (`../helpers.ts`의 `openForAxe`와 같다).
 *
 * @param ready 화면이 다 그려졌음을 알리는 CSS 선택자. 기본은 본문의 `<h1>`
 */
export async function openForAxe(
  page: Page,
  path: string,
  theme: Theme,
  patch: FakeWorldPatch = {},
  ready = 'main h1',
): Promise<void> {
  await chooseTheme(page, theme);
  await world(page, { reset: true, ...patch });
  await page.goto(path);
  await mounted(page);
  await present(page, ready);
}

/** 공개 화면을 연다. 가짜 서버를 처음 상태로 되돌린 뒤 상황을 적용한다 */
export async function open(page: Page, path: string, patch: FakeWorldPatch = {}): Promise<void> {
  await world(page, { reset: true, ...patch });
  await page.goto(path);
  await mounted(page);
}

/**
 * 화면 밀림을 재기 시작한다(화면을 열기 전에 부른다).
 * - 레이아웃 이동 점수(CLS): 브라우저가 재 주는 값을 모은다(Chromium만 지원한다. 지원하지 않는 엔진에서는 0으로 남는다).
 * - 그래서 엔진과 관계없이 `boxOf`로 주요 요소의 자리가 그대로인지도 함께 본다.
 */
export async function measureShift(page: Page): Promise<void> {
  await page.addInitScript(() => {
    const state = { cls: 0, supported: false };
    (window as unknown as { __kaslShift: typeof state }).__kaslShift = state;
    if (!PerformanceObserver.supportedEntryTypes.includes('layout-shift')) return;
    state.supported = true;
    new PerformanceObserver((list) => {
      for (const entry of list.getEntries() as unknown as {
        value: number;
        hadRecentInput: boolean;
      }[]) {
        if (!entry.hadRecentInput) state.cls += entry.value;
      }
    }).observe({ type: 'layout-shift', buffered: true });
  });
}

/** 지금까지의 레이아웃 이동 점수 */
export async function layoutShift(page: Page): Promise<{ cls: number; supported: boolean }> {
  return page.evaluate(
    () => (window as unknown as { __kaslShift: { cls: number; supported: boolean } }).__kaslShift,
  );
}

/** 요소의 자리(문서 기준). 화면이 가라앉기 전과 뒤에 같아야 밀리지 않은 것이다 */
export async function boxOf(page: Page, selector: string) {
  return page.evaluate((target) => {
    const element = document.querySelector(target);
    if (element === null) return null;
    const rect = element.getBoundingClientRect();
    return {
      top: Math.round(rect.top + window.scrollY),
      left: Math.round(rect.left),
      width: Math.round(rect.width),
      height: Math.round(rect.height),
    };
  }, selector);
}

/** 가로 스크롤이 없는지(문서의 폭이 화면 폭을 넘지 않는다) */
export async function expectNoHorizontalScroll(page: Page): Promise<void> {
  const overflow = await page.evaluate(
    () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
  );
  expect(overflow).toBeLessThanOrEqual(0);
}

/**
 * 누르는 요소가 24×24px 이상인지 본다 (KWCAG 6.1.3). 글 안의 링크(문장 속에 놓인 것)는 WCAG 2.5.8의 예외(inline)라 뺀다.
 * 심사지침에는 이 예외가 없으므로 문장 속 링크의 크기는 사람이 본다.
 *
 * @returns 기준에 못 미치는 요소의 설명. 없으면 빈 배열
 */
export async function smallTargets(page: Page): Promise<string[]> {
  return page.evaluate(() => {
    const found: string[] = [];
    const controls = document.querySelectorAll<HTMLElement>(
      'a[href], button, select, input:not([type="hidden"]), textarea, [role="link"]',
    );
    for (const element of controls) {
      if (element.closest('[aria-hidden="true"], [data-kasl-body], [data-kasl-skip-link]'))
        continue;
      const rect = element.getBoundingClientRect();
      if (rect.width === 0 && rect.height === 0) continue;
      // 문장 속의 링크: 부모가 글이고 링크가 줄 안에 놓여 있다. 부모의 글이 이 링크뿐이면("목록으로") 문장 속이 아니다
      const inline =
        element.tagName === 'A' &&
        getComputedStyle(element).display === 'inline' &&
        element.parentElement !== null &&
        element.parentElement.textContent.trim() !== element.textContent.trim() &&
        ['P', 'LI', 'SPAN', 'H2', 'H3', 'ADDRESS'].includes(element.parentElement.tagName);
      if (inline) continue;
      // 체크박스는 붙어 있는 레이블까지가 누르는 영역이다
      const label =
        element instanceof HTMLInputElement && element.type === 'checkbox'
          ? element.labels?.[0]
          : undefined;
      const width = rect.width + (label === undefined ? 0 : label.getBoundingClientRect().width);
      if (width < 24 || rect.height < 24) {
        found.push(
          `${element.tagName.toLowerCase()} "${element.textContent.trim().slice(0, 30)}" ${Math.round(rect.width)}×${Math.round(rect.height)}`,
        );
      }
    }
    return found;
  });
}

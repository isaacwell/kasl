import { AxeBuilder } from '@axe-core/playwright';
import { type Page, expect } from '@playwright/test';

/**
 * `@isaacwell/kasl/testing/axe`: E2E가 함께 쓰는 axe 접근성 검사. 코어·데모의 화면 E2E와 사이트의 실제 서버 E2E가 같은 기준을 쓴다.
 * 사이트는 `expectNoViolationsInThemes(page)`를 부른다. 화면을 열어 `<h1>`이 보인 뒤에 부르고, 검사할 상태(열린 대화상자, 오류가 난 폼)마다
 * 다시 부른다. `@axe-core/playwright`가 있어야 하므로 `testing/e2e-real`과 진입점을 나눈다.
 */

/** 화면이 이만큼(ms) 바뀌지 않으면 가라앉은 것으로 본다 */
const QUIET = 200;
/** 계속 바뀌는 화면(자동 넘김 등)은 이만큼(ms)만 기다리고 검사한다 */
const QUIET_LIMIT = 4000;
/** 애니메이션이 끝날 시각을 이만큼(ms) 넘겨도 끝나지 않으면 실패시킨다. 부하가 큰 PC에서 화면 갱신이 몇 초씩 밀리는 것보다 길게 둔다 */
const SETTLE_MARGIN = 10_000;

/**
 * 화면(DOM)이 가라앉을 때까지 기다린다.
 *
 * axe가 도는 동안 늦게 온 응답이 화면을 더 그리면(메뉴 항목이 늦게 나타나는 것 등) 검사 결과가 실행마다 달라질 수 있다.
 * 무엇을 기다려야 하는지 화면마다 따로 적지 않도록, 바뀜이 멈춘 것을 직접 본다.
 */
export async function waitForQuietDom(page: Page): Promise<void> {
  await page.evaluate(
    ({ quiet, limit }) =>
      new Promise<void>((resolve) => {
        let timer = setTimeout(done, quiet);
        const observer = new MutationObserver(() => {
          clearTimeout(timer);
          timer = setTimeout(done, quiet);
        });
        const giveUp = setTimeout(done, limit);
        function done() {
          clearTimeout(timer);
          clearTimeout(giveUp);
          observer.disconnect();
          resolve();
        }
        observer.observe(document.documentElement, {
          subtree: true,
          childList: true,
          attributes: true,
          characterData: true,
        });
      }),
    { quiet: QUIET, limit: QUIET_LIMIT },
  );
  await waitForSettledAnimations(page);
}

/**
 * 색이 바뀌는 중(보조 버튼에서 마우스가 떠날 때의 transition-colors 등)이면 끝난 뒤의 색을 재게 기다린다.
 * 기다리지 않는 것은 다음과 같다. 기다려도 끝나지 않거나, 검사할 색이 바뀌지 않는다.
 * - 끝이 없는 것(로딩 표시), 멈춘 것, 시간이 아니라 스크롤을 따라 움직이는 것
 * - 닫힌 `<details>`의 내용처럼 브라우저가 그리지 않는 요소의 것. Firefox는 그리지 않는 요소의 전환을 시작하지 않아(`pending`,
 *   `currentTime` 0) `finished`가 영원히 오지 않는다. 테마를 바꾸면 접힌 곳의 버튼에도 전환이 생기므로, 접힌 검색 조건이 있는
 *   화면은 늘 여기서 멈췄다. axe도 그리지 않는 요소의 색은 재지 않는다
 *
 * 그 밖에 끝나지 않는 것이 있으면 남은 시간에 `SETTLE_MARGIN`을 더한 만큼만 기다리고 **실패시킨다**. 바뀌는 중의 색으로 재면 위반이
 * 있다 없다 하므로, 검사를 계속하면 결과를 믿을 수 없다. 상한이 없으면 테스트의 제한 시간까지 멈춰 있고 이유도 남지 않는다.
 *
 * 끝나기를 기다린 뒤에도 **화면 갱신 한 번**(`requestAnimationFrame`)을 더 기다린다. WebKit은 애니메이션의 진행은 실제 시간으로 계산하지만
 * 계산된 스타일(`getComputedStyle`)에는 마지막 화면 갱신 때의 값을 둔다. 부하가 큰 PC에서는 화면 갱신이 몇 초씩 밀려, 150ms 전환이 이미
 * `finished`인데 색은 바뀌는 중간 값일 수 있다(axe가 그 값으로 재면 색 대비 위반이 된다). 이때 `finished` 상태의 전환은 아직
 * `getAnimations()`에 남아 있으므로, 끝난 것이 하나라도 있으면 갱신을 기다린다. 화면 갱신은 애니메이션을 끝난 값으로 반영한 뒤에
 * `requestAnimationFrame`을 부른다(HTML 표준의 화면 갱신 순서).
 */
async function waitForSettledAnimations(page: Page): Promise<void> {
  const problem = await page.evaluate(async (margin) => {
    const within = async (work: Promise<unknown>, ms: number): Promise<boolean> => {
      let timer: ReturnType<typeof setTimeout> | undefined;
      const late = new Promise<boolean>((resolve) => {
        timer = setTimeout(resolve, ms, false);
      });
      const done = await Promise.race([work.then(() => true), late]);
      clearTimeout(timer);
      return done;
    };
    const endOf = (animation: Animation) => Number(animation.effect?.getComputedTiming().endTime);
    const animations = document.getAnimations().filter((animation) => {
      const target = animation.effect instanceof KeyframeEffect ? animation.effect.target : null;
      return target === null || target.checkVisibility();
    });
    const running = animations.filter(
      (animation) =>
        animation.playState === 'running' &&
        animation.playbackRate !== 0 &&
        animation.timeline instanceof DocumentTimeline &&
        endOf(animation) !== Infinity,
    );
    if (
      running.length === 0 &&
      !animations.some((animation) => animation.playState === 'finished')
    ) {
      return null;
    }
    const pending = new Set(running);
    const left = running.map((animation) => {
      const current = Number(animation.currentTime ?? 0);
      const distance = animation.playbackRate > 0 ? endOf(animation) - current : current;
      return distance / Math.abs(animation.playbackRate);
    });
    const settled = await within(
      Promise.all(
        running.map((animation) =>
          animation.finished
            .catch(() => undefined)
            .then(() => {
              pending.delete(animation);
            }),
        ),
      ),
      Math.max(0, ...left) + margin,
    );
    const visibility = `visibilityState: ${document.visibilityState}`;
    if (!settled) {
      const lines = [...pending].slice(0, 10).map((animation) => {
        const target = animation.effect instanceof KeyframeEffect ? animation.effect.target : null;
        const name =
          animation instanceof CSSTransition
            ? animation.transitionProperty
            : animation instanceof CSSAnimation
              ? animation.animationName
              : animation.id;
        const element =
          target === null
            ? '대상 없음'
            : `<${target.localName}> "${(target.textContent || '').trim().slice(0, 40)}"`;
        return (
          `  ${animation.constructor.name} ${name}: ${element}, playState: ${animation.playState}, ` +
          `pending: ${String(animation.pending)}, currentTime: ${String(animation.currentTime)}/${String(endOf(animation))}`
        );
      });
      return [
        `애니메이션이 끝나지 않아 접근성 검사를 시작하지 못했습니다(${String(pending.size)}개, ${visibility}).`,
        '색이 바뀌는 중에 검사하면 결과가 실행마다 달라집니다. 계속 반복하는 애니메이션이면 검사 전에 멈추세요.',
        ...lines,
      ].join('\n');
    }
    const painted = await within(
      new Promise<void>((resolve) =>
        requestAnimationFrame(() => {
          resolve();
        }),
      ),
      margin,
    );
    return painted
      ? null
      : `화면이 갱신되지 않아 접근성 검사를 시작하지 못했습니다(${visibility}). 다른 탭이 앞에 있으면 page.bringToFront()를 먼저 호출하세요.`;
  }, SETTLE_MARGIN);
  if (problem !== null) throw new Error(problem);
}

/**
 * 요소를 직접 가리키는 ARIA 속성(`ariaLabelledByElements` 등)을 axe가 도는 동안만 페이지에서 가린다(Firefox 전용).
 *
 * Playwright의 Firefox 빌드(1.65.1, firefox-1572)는 **같은 요소의 `ariaLabelledByElements`를 두 자바스크립트 세계에서
 * 읽으면 내용 프로세스가 죽는다**(signal 11, "Page crashed"). Playwright는 `getByRole(…, { name })`의 이름을 격리된 세계에서
 * 이 속성으로 계산하고, axe는 페이지 세계에서 같은 속성을 읽는다. 그래서 이름으로 요소를 찾은 뒤 axe를 돌리면 죽는다.
 * 앱도 axe도 없는 최소 재현(빈 문서에 `<section aria-labelledby>` → 이름으로 찾기 → `page.evaluate`로 속성 읽기)이
 * 6번에 6번 죽고, 속성을 가리면 죽지 않는다. 끄는 Firefox 설정은 없다(자세한 기록은 코어의 `e2e/auth-helpers.ts`).
 *
 * 속성을 가리면 axe는 `aria-labelledby` 같은 HTML 속성의 id로 같은 요소를 찾는다. 제품 코드는 요소를 직접 가리키는
 * 속성을 쓰지 않으므로(쓰게 되면 이 방식을 다시 봐야 한다) 검사 결과는 같다. Chromium과 WebKit은 가리지 않는다.
 */
async function withoutElementReflection<T>(page: Page, run: () => Promise<T>): Promise<T> {
  if (page.context().browser()?.browserType().name() !== 'firefox') return run();
  const KEY = '__kaslHiddenAriaReflection';
  type Stash = Record<string, Record<string, PropertyDescriptor> | undefined>;
  const hide = (key: string) => {
    const hidden: Record<string, PropertyDescriptor> = {};
    for (const name of Object.getOwnPropertyNames(Element.prototype)) {
      if (!/^aria[A-Za-z]+Elements?$/.test(name)) continue;
      const descriptor = Object.getOwnPropertyDescriptor(Element.prototype, name);
      if (descriptor === undefined) continue;
      hidden[name] = descriptor;
      Reflect.deleteProperty(Element.prototype, name);
    }
    (window as unknown as Stash)[key] = hidden;
  };
  const restore = (key: string) => {
    const hidden = (window as unknown as Stash)[key];
    if (hidden === undefined) return;
    for (const [name, descriptor] of Object.entries(hidden)) {
      Object.defineProperty(Element.prototype, name, descriptor);
    }
    Reflect.deleteProperty(window, key);
  };
  for (const frame of page.frames()) await frame.evaluate(hide, KEY);
  try {
    return await run();
  } finally {
    for (const frame of page.frames()) await frame.evaluate(restore, KEY);
  }
}

/**
 * axe의 기본 실행에서 꺼진 규칙 중 KASL의 기준에 걸리는 것을 켠다 (`docs/a11y-axe-kwcag.md` "기본 실행").
 * - `target-size`: WCAG 2.5.8(KWCAG 6.1.3). KASL의 24×24px 검사가 더 엄격하지만 그 검사가 없는 화면도 이것으로 본다
 * - `duplicate-id`, `duplicate-id-active`: WCAG 2.2에서 없어진 4.1.1이라 기본으로 꺼졌지만 KWCAG 8.1.1은 같은 `id`를 금지한다
 */
export const AXE_EXTRA_RULES = {
  'target-size': { enabled: true },
  'duplicate-id': { enabled: true },
  'duplicate-id-active': { enabled: true },
};

/**
 * axe를 돌려 결과를 받는다. **모든 axe 실행은 이 함수를 거친다**(Firefox가 죽지 않게 하는 처리가 여기에만 있다).
 * 화면이 가라앉은 뒤에 돌린다.
 */
export async function runAxe(page: Page): Promise<Awaited<ReturnType<AxeBuilder['analyze']>>> {
  await waitForQuietDom(page);
  return withoutElementReflection(page, () =>
    new AxeBuilder({ page }).options({ rules: AXE_EXTRA_RULES }).analyze(),
  );
}

/** axe 검사: 지금 보이는 테마에서 위반이 하나도 없어야 한다. `message`는 실패했을 때 앞에 보일 글이다. */
export async function expectNoViolations(page: Page, message?: string): Promise<void> {
  const results = await runAxe(page);
  const summary = results.violations.map(
    (violation) =>
      `${violation.id}: ${violation.help}\n${violation.nodes
        .map((node) => `  ${node.target.join(' ')}`)
        .join('\n')}`,
  );
  expect(summary, message).toEqual([]);
}

/**
 * axe 검사를 화면이 제공하는 테마마다 한다. 밝은 테마만 있는 화면은 한 번, 기기 설정을 따라 두 테마를 쓰는 화면(관리자 화면,
 * `kasl.theme.dark`를 켠 사이트의 공개 화면)은 밝게·어둡게 두 번이다. 사이트의 설정을 따로 읽지 않고 화면에 적용된 `color-scheme`을 본다.
 * 화면을 다시 열지 않으므로 열어 둔 대화상자나 입력한 값이 그대로다. 끝나면 밝은 테마로 돌려놓는다(Playwright의 기본값).
 */
export async function expectNoViolationsInThemes(page: Page): Promise<void> {
  const schemes = await page.evaluate(() =>
    getComputedStyle(document.documentElement).colorScheme.split(' '),
  );
  if (!schemes.includes('light') || !schemes.includes('dark')) {
    await expectNoViolations(page);
    return;
  }
  await page.emulateMedia({ colorScheme: 'light' });
  await expectNoViolations(page, '밝은 테마의 axe 위반');
  await page.emulateMedia({ colorScheme: 'dark' });
  try {
    await expectNoViolations(page, '어두운 테마의 axe 위반');
  } finally {
    await page.emulateMedia({ colorScheme: 'light' });
  }
}

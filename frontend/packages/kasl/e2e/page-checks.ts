import type { Page } from '@playwright/test';

/*
 * 화면 전체에 쓰는 접근성 검사 도구: 글자 간격(WCAG 1.4.12)과 초점 표시·가림(6.1.2, WCAG 2.4.11).
 * 부품 목록(`components-helpers.ts`), 코어 화면(`page-a11y.spec.ts`), 데모 공개 화면
 * (`examples/demo-site/frontend/e2e/public/layout.spec.ts`)이 함께 쓴다.
 * 데모가 이 파일을 경로로 가져오므로 실행 중에 불러오는 모듈을 두지 않는다(타입만 가져온다. `@playwright/test`를 두 벌 불러오면 실행기가 멈춘다).
 */

/** WCAG 1.4.12 글자 간격: 줄 간격 1.5배, 문단 뒤 2배, 글자 간격 0.12배, 단어 간격 0.16배 */
export const TEXT_SPACING_CSS = `
  * { line-height: 1.5 !important; letter-spacing: 0.12em !important; word-spacing: 0.16em !important; }
  p { margin-bottom: 2em !important; }
`;

/**
 * `root` 안에서 글자 간격을 늘린 뒤 글이 잘리거나 넘치는 요소를 찾는다. `TEXT_SPACING_CSS`를 넣은 뒤에 부른다.
 *
 * - 잘림: 넘친 내용을 숨기는(`overflow: hidden`·`clip`) 요소의 내용이 상자보다 크다
 * - 넘침: 글을 직접 담은 블록 요소가 높이·폭을 고정해 글이 상자 밖으로 나간다(`overflow: visible`이라 옆 요소와 겹친다).
 *   글줄보다 높은 버튼을 글줄 가운데에 맞춰 버튼의 빈 자리만 상자 밖으로 나간 것(도움말 문단의 (?))은 넘침이 아니다
 *
 * 각 줄은 `<가장 가까운 이름표>: <태그>.<클래스>`다. 이름표는 `label` 속성을 가진 조상(부품 목록의 `data-pattern` 등)의 값이다.
 */
export async function clippedTextIn(
  page: Page,
  root: string,
  label = 'data-pattern',
): Promise<string[]> {
  return page.evaluate(
    ([rootSelector, labelAttribute]) => {
      const hides = (value: string) => value === 'hidden' || value === 'clip';
      const ownText = (element: HTMLElement) =>
        [...element.childNodes].some(
          (node) => node.nodeType === Node.TEXT_NODE && (node.textContent ?? '').trim() !== '',
        );
      /** 요소 안의 글자가 그 요소의 상자 밖에 그려졌는지 */
      const textOutside = (element: HTMLElement) => {
        const box = element.getBoundingClientRect();
        const texts = document.createTreeWalker(element, NodeFilter.SHOW_TEXT);
        const range = document.createRange();
        while (texts.nextNode() !== null) {
          range.selectNodeContents(texts.currentNode);
          for (const line of range.getClientRects()) {
            if (
              line.top < box.top - 1 ||
              line.bottom > box.bottom + 1 ||
              line.left < box.left - 1 ||
              line.right > box.right + 1
            ) {
              return true;
            }
          }
        }
        return false;
      };
      return (
        [...document.querySelectorAll<HTMLElement>(`${rootSelector} *`)]
          .filter((element) => element.checkVisibility({ visibilityProperty: true }))
          // 화면 낭독기에만 읽히는 숨김 글(1px 상자)은 일부러 잘라 둔 것이다
          .filter((element) => element.offsetWidth > 1 && element.offsetHeight > 1)
          // 초점을 받기 전까지 화면 밖에 숨긴 것(건너뛰기 링크의 `sr-only`: 1px 폭에 잘라 둔다)도 같다
          .filter((element) => !element.closest('.sr-only'))
          .filter((element) => {
            const style = getComputedStyle(element);
            const clipped =
              (hides(style.overflowX) && element.scrollWidth > element.clientWidth + 1) ||
              (hides(style.overflowY) && element.scrollHeight > element.clientHeight + 1);
            if (clipped) return true;
            // 넘침: 글을 직접 담은 블록·플렉스 상자만 본다(줄 안 요소는 상자 크기가 글을 따라간다)
            if (style.display === 'inline' || !ownText(element)) return false;
            const overflows =
              (style.overflowY === 'visible' && element.scrollHeight > element.clientHeight + 1) ||
              (style.overflowX === 'visible' &&
                style.whiteSpace !== 'nowrap' &&
                element.scrollWidth > element.clientWidth + 1);
            return overflows && textOutside(element);
          })
          .map(
            (element) =>
              `${element.closest(`[${labelAttribute}]`)?.getAttribute(labelAttribute) ?? ''}: ${element.tagName.toLowerCase()}.${element.className}`,
          )
      );
    },
    [root, label] as const,
  );
}

/**
 * 지금 초점을 받은 요소를 확인한다: 초점 표시가 있고(2px 이상 실선 또는 부품이 그린 네 변 2px 안쪽 선·알약 둘레, 6.1.2), 화면 안에 있으며
 * 다른 요소에 완전히 덮이지 않았다(WCAG 2.4.11). 문제가 없으면 null.
 *
 * 화면을 한 번 그린 뒤에 잰다. WebKit은 글 입력란(`<input type="text">`, combobox·spinbutton)에 초점이 오면
 * 그 자리에서가 아니라 다음 렌더링 때 커서가 보이도록 스크롤한다. 그 전에 재면 아직 화면 밖이다
 * (Chromium·Firefox는 초점을 옮길 때 바로 스크롤한다).
 */
export async function focusProblem(page: Page): Promise<string | null> {
  return page.evaluate(async () => {
    await new Promise<void>((resolve) => {
      requestAnimationFrame(() => {
        requestAnimationFrame(() => {
          resolve();
        });
      });
    });
    const element = document.activeElement;
    if (!(element instanceof HTMLElement) || element === document.body) return null;
    const label =
      element.getAttribute('aria-label') ??
      (element instanceof HTMLInputElement ? element.labels?.[0]?.textContent : null) ??
      element.textContent;
    const name = `${element.tagName.toLowerCase()} "${label.trim().slice(0, 30)}"`;
    const style = getComputedStyle(element);
    /** 2px 이상 실선이고 투명하지 않은 outline */
    const outlined = (value: CSSStyleDeclaration) =>
      value.outlineStyle !== 'none' &&
      Number.parseFloat(value.outlineWidth) >= 2 &&
      value.outlineColor !== 'transparent' &&
      !/^rgba\(.*,\s*0\)$|\/\s*0\)$/.test(value.outlineColor);
    /**
     * 초점 선을 그림자로 그린 것: 퍼짐이 2px 이상(입력란의 네 변 선, 알약 손잡이의 둘레), 또는 2px 이상의 안쪽 선이 둘 이상(표의 행의
     * 위아래 선). 안쪽 선 하나는 세지 않는다: 입력란이 초점이 없을 때도 그리는 아래 선이다
     */
    const ringShadow = (shadow: string) => {
      if (shadow === 'none') return false;
      const shadows = shadow.split(/,(?![^(]*\))/).map((one) => ({
        inset: one.includes('inset'),
        lengths: [...one.matchAll(/(-?\d+(?:\.\d+)?)px/g)].map((match) =>
          Math.abs(Number(match[1])),
        ),
      }));
      return (
        shadows.some(({ lengths }) => (lengths[3] ?? 0) >= 2) ||
        shadows.filter(({ inset, lengths }) => inset && lengths.some((length) => length >= 2))
          .length >= 2
      );
    };
    /*
     * 초점 표시가 그 요소의 outline이 아닌 부품: 입력란은 네 변 선(안쪽 그림자), 스핀 버튼·태그 칩은 감싼 상자,
     * 범위 슬라이더는 알약(::before), 편집기는 틀의 네 변(::after). 슬라이더 손잡이(::-webkit-slider-thumb 등)는
     * 계산 스타일로 읽을 수 없어 그 초점 규칙(`kasl-range`)이 걸렸는지만 본다(`slider.spec.ts`가 규칙을 따로 본다)
     */
    const drawnElsewhere = (): boolean => {
      // Chromium의 날짜 입력은 마지막 Tab에서 초점이 달력 아이콘으로 간다. 입력란은 `:focus`가 아니게 되고 아이콘의 테두리를 브라우저가
      // 그린다. 그 테두리는 계산 스타일로 읽을 수 없다
      if (element.matches('input[type="date"]:focus-within') && !element.matches(':focus')) {
        return true;
      }
      if (ringShadow(style.boxShadow)) return true;
      if (ringShadow(getComputedStyle(element, '::before').boxShadow)) return true;
      if (element.matches('input.kasl-range:focus-visible')) return true;
      const frame = element.closest('.kasl-editor-frame');
      if (
        frame !== null &&
        Number.parseFloat(getComputedStyle(frame, '::after').borderBottomWidth) >= 2
      ) {
        return true;
      }
      let parent = element.parentElement;
      for (let depth = 0; parent !== null && depth < 2; depth += 1) {
        const around = getComputedStyle(parent);
        if (outlined(around) || ringShadow(around.boxShadow)) return true;
        parent = parent.parentElement;
      }
      return false;
    };
    // 활성 항목을 aria-activedescendant로 보이는 부품은 초점을 쥔 요소가 아니라 활성 항목에 표시를 그린다
    const virtual = element.hasAttribute('aria-activedescendant');
    if (!virtual && !outlined(style) && !drawnElsewhere()) {
      return `${name}: 초점 표시가 없다 (${style.outlineStyle} ${style.outlineWidth} ${style.outlineColor})`;
    }
    const box = element.getBoundingClientRect();
    const x = Math.min(Math.max(box.left + box.width / 2, 0), window.innerWidth - 1);
    const y = Math.min(Math.max(box.top + box.height / 2, 0), window.innerHeight - 1);
    if (box.bottom < 0 || box.top > window.innerHeight) return `${name}: 화면 밖에 있다`;
    const top = document.elementFromPoint(x, y);
    if (top !== null && top !== element && !element.contains(top) && !top.contains(element)) {
      return `${name}: 다른 요소(${top.tagName.toLowerCase()})에 덮였다`;
    }
    return null;
  });
}

/**
 * 화면의 처음부터 Tab을 눌러 가며 초점을 받는 요소마다 `focusProblem`을 본다. 초점이 문서의 처음으로 돌아오거나
 * (`body`로 빠지거나 처음 지난 요소로 돌아오면) 멈춘다. 틀(`iframe`) 안으로 들어가면 그 안은 보지 않고 다음으로 간다.
 *
 * @returns 문제 목록과 지난 요소 수. `limit`에 닿으면 `finished`가 거짓이다(뒤쪽을 못 본 것이므로 실패로 둔다)
 */
export async function focusWalk(
  page: Page,
  limit = 400,
): Promise<{ problems: string[]; steps: number; finished: boolean }> {
  await page.evaluate(() => {
    if (document.activeElement instanceof HTMLElement) document.activeElement.blur();
    window.getSelection()?.removeAllRanges();
  });
  const problems: string[] = [];
  let first: string | null = null;
  for (let step = 0; step < limit; step += 1) {
    await page.keyboard.press('Tab');
    // 지난 요소를 가리키는 표식. 같은 요소로 돌아오면 한 바퀴를 돈 것이다
    const mark = await page.evaluate((index) => {
      const element = document.activeElement;
      if (!(element instanceof HTMLElement) || element === document.body) return null;
      if (!element.hasAttribute('data-kasl-focus-walk')) {
        element.setAttribute('data-kasl-focus-walk', String(index));
      }
      return element.getAttribute('data-kasl-focus-walk');
    }, step);
    if (mark === null || mark === first) return { problems, steps: step, finished: true };
    first ??= mark;
    const inFrame = await page.evaluate(() => document.activeElement instanceof HTMLIFrameElement);
    if (inFrame) continue;
    const problem = await focusProblem(page);
    if (problem !== null) problems.push(problem);
  }
  return { problems, steps: limit, finished: false };
}

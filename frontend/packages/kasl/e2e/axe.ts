import type { Locator } from '@playwright/test';

// axe 실행은 사이트·데모와 함께 쓰는 진입점(`@isaacwell/kasl/testing/axe`)의 것이다
export { expectNoViolations, expectNoViolationsInThemes } from '../src/testing/axe.ts';

/**
 * 요소 글자와 그 뒤 바탕의 대비(WCAG 상대 휘도 비). axe의 color-contrast는 쓸 수 없는 요소(`disabled`,
 * `aria-disabled="true"`)를 검사하지 않으므로, 쓸 수 없는 버튼도 4.5:1을 지키는지 이것으로 잰다.
 * 바탕은 요소부터 위로 올라가며 처음 만나는 불투명한 바탕색이다. 색이 바뀌는 중이면 끝난 뒤의 값을 잰다.
 */
export async function textContrast(target: Locator): Promise<number> {
  // 끝난 뒤에도 화면 갱신 한 번을 기다린다: WebKit은 그때 끝난 값을 계산된 스타일에 반영한다(`waitForSettledAnimations`)
  await target.evaluate(async (element) => {
    const animations = element.getAnimations();
    if (animations.length === 0) return;
    await Promise.all(animations.map((animation) => animation.finished));
    await new Promise<void>((resolve) =>
      requestAnimationFrame(() => {
        resolve();
      }),
    );
  });
  return target.evaluate((element) => {
    const parse = (value: string): number[] => {
      const match = /rgba?\(([^)]+)\)/.exec(value);
      return match === null
        ? [0, 0, 0, 0]
        : match[1]!
            .split(/[ ,/]+/)
            .filter(Boolean)
            .map(Number);
    };
    const luminance = ([r, g, b]: number[]): number => {
      const channel = (value: number) => {
        const c = value / 255;
        return c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4;
      };
      return 0.2126 * channel(r!) + 0.7152 * channel(g!) + 0.0722 * channel(b!);
    };
    let node: Element | null = element;
    let background = [255, 255, 255];
    while (node !== null) {
      const color = parse(getComputedStyle(node).backgroundColor);
      if ((color[3] ?? 1) > 0.99) {
        background = color;
        break;
      }
      node = node.parentElement;
    }
    const text = luminance(parse(getComputedStyle(element).color));
    const back = luminance(background);
    return (Math.max(text, back) + 0.05) / (Math.min(text, back) + 0.05);
  });
}

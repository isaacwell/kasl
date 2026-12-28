import { type Locator, expect } from '@playwright/test';

/*
 * Windows 대비 테마(forced-colors)의 상태 표시 검사. 지금 위치·누름·고름을 채움(Highlight 바탕 + HighlightText 글자)으로
 * 보이면 글자 대비가 팔레트에 달리고 글자 뒤 backplate가 Canvas로 깔리는 엔진도 있어, 채우지 않고 글자는 CanvasText,
 * 표시는 2px Highlight 테두리로 그린다. 부르기 전에 `page.emulateMedia({ forcedColors: 'active' })`로 연다.
 */

/** 상태 표시를 그리는 상자. 요소 자신이거나, 칸 안쪽에 따로 그리는 의사 요소(`::before`)다 */
export type MarkBox = 'self' | '::before';

/**
 * 상태가 켜진 요소가 채우지 않은 바탕, CanvasText 글자, 2px Highlight 실선 테두리로 보이는지 본다.
 * `weight`를 주면 글자 굵기도 그 이상인지 본다(굵기로도 구별하는 부품).
 */
export async function expectForcedStateMark(
  target: Locator,
  { box = 'self', weight }: { box?: MarkBox; weight?: number } = {},
): Promise<void> {
  const style = await target.evaluate((element, pseudo) => {
    const system = (name: string) => {
      const probe = document.createElement('span');
      probe.style.color = name;
      document.body.append(probe);
      const value = getComputedStyle(probe).color;
      probe.remove();
      return value;
    };
    const computed = getComputedStyle(element);
    const mark = pseudo === 'self' ? computed : getComputedStyle(element, pseudo);
    return {
      color: computed.color,
      canvasText: system('CanvasText'),
      highlight: system('Highlight'),
      background: computed.backgroundColor,
      markBackground: mark.backgroundColor,
      markDisplay: mark.display,
      borderStyle: mark.borderTopStyle,
      borderWidth: mark.borderTopWidth,
      borderColor: mark.borderTopColor,
      weight: Number(computed.fontWeight),
    };
  }, box);

  // 바탕을 채우지 않는다(투명): Highlight 위의 HighlightText는 팔레트에 따라 대비가 모자란다
  expect(style.background).toMatch(/^rgba\(\d+, \d+, \d+, 0\)$/);
  expect(style.markBackground).toMatch(/^rgba\(\d+, \d+, \d+, 0\)$/);
  expect(style.markDisplay).not.toBe('none');
  expect(style.color).toBe(style.canvasText);
  expect(style.borderStyle).toBe('solid');
  expect(style.borderWidth).toBe('2px');
  expect(style.borderColor).toBe(style.highlight);
  if (weight !== undefined) expect(style.weight).toBeGreaterThanOrEqual(weight);
}

/** 상태가 꺼진 같은 종류의 요소에는 그 Highlight 테두리가 없다(표시가 켜진 것에만 있어야 구별된다) */
export async function expectNoForcedStateMark(
  target: Locator,
  { box = 'self' }: { box?: MarkBox } = {},
): Promise<void> {
  const style = await target.evaluate((element, pseudo) => {
    const probe = document.createElement('span');
    probe.style.color = 'Highlight';
    document.body.append(probe);
    const highlight = getComputedStyle(probe).color;
    probe.remove();
    const mark = pseudo === 'self' ? getComputedStyle(element) : getComputedStyle(element, pseudo);
    return {
      highlight,
      display: mark.display,
      content: mark.content,
      borderWidth: mark.borderTopWidth,
      borderStyle: mark.borderTopStyle,
      borderColor: mark.borderTopColor,
    };
  }, box);
  const drawn =
    style.display !== 'none' &&
    (box === 'self' || style.content !== 'none') &&
    style.borderStyle !== 'none' &&
    style.borderWidth !== '0px' &&
    style.borderColor === style.highlight;
  expect(drawn).toBe(false);
}

/** 평소(대비 테마가 아닐 때)에는 채움이 그대로다: 대비 테마의 모양만 바꾸고 평소 모양은 바꾸지 않는다 */
export async function expectNormalFill(
  target: Locator,
  { box = 'self' }: { box?: MarkBox } = {},
): Promise<void> {
  const background = await target.evaluate(
    (element, pseudo) =>
      (pseudo === 'self' ? getComputedStyle(element) : getComputedStyle(element, pseudo))
        .backgroundColor,
    box,
  );
  expect(background).not.toMatch(/^rgba\(\d+, \d+, \d+, 0\)$/);
}
